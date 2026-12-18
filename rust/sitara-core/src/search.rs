/// Fast Unicode-safe fuzzy library search over track title, artist, and album.
/// Uses a flat Compressed Sparse Row (CSR) 3-gram inverted index + 64-bit ASCII bitmask
/// prefilter inside `LibraryIndex` for sub-100us queries across 10k-100k+ track libraries.

use std::cell::RefCell;

#[derive(Clone, Debug, PartialEq)]
pub struct SearchHit {
    pub index: usize,
    pub score: f32,
}

#[derive(Default)]
pub struct SearchScratch {
    q_norm: String,
    candidates: Vec<u32>,
    candidates_tmp: Vec<u32>,
    hits: Vec<SearchHit>,
    seen_words: Vec<u64>,
    seen_dirty: Vec<usize>,
}

impl SearchScratch {
    pub fn new() -> Self {
        Self::default()
    }
}

thread_local! {
    static TLS_SEARCH_SCRATCH: RefCell<SearchScratch> = RefCell::new(SearchScratch::new());
}

#[derive(Clone, Debug)]
pub struct TrackMeta<'a> {
    pub title: &'a str,
    pub artist: &'a str,
    pub album: &'a str,
}

/// Pre-normalized in-memory track index combining:
/// 1) Tier-1 flat CSR 3-gram inverted posting arrays + open-addressed lookup table
/// 2) Tier-2 contiguous 64-bit ASCII character bitmask array + single UTF-8 arena
#[derive(Default)]
pub struct LibraryIndex {
    text_arena: String,
    field_offs: Vec<u32>,
    char_masks: Vec<u64>,
    tri_hash: Vec<u32>,
    tri_keys: Vec<u32>,
    tri_offsets: Vec<u32>,
    tri_postings: Vec<u32>,
}

#[inline]
pub(crate) fn scale_hit_score(score: f32) -> u32 {
    if score <= 0.0 {
        0
    } else {
        ((score.clamp(0.0, 1.0) * 20_000.0).round() as u32).clamp(1, 20_000)
    }
}

#[inline]
fn char_bitmask(s: &str) -> u64 {
    let mut mask = 0u64;
    for b in s.bytes() {
        let bit = match b {
            b'a'..=b'z' => (b - b'a') as u32,
            b'0'..=b'9' => 26 + (b - b'0') as u32,
            b' ' => 36,
            _ => continue,
        };
        mask |= 1u64 << bit;
    }
    mask
}

#[inline(always)]
fn pack_trigram(b0: u8, b1: u8, b2: u8) -> u32 {
    ((b0 as u32) << 16) | ((b1 as u32) << 8) | (b2 as u32)
}

#[inline(always)]
fn tri_hash_slot(key: u32, mask: usize) -> usize {
    ((key.wrapping_mul(0x9E37_79B9) ^ (key >> 11)) as usize) & mask
}

fn rehash_trigrams(tri_hash: &mut Vec<u32>, tri_keys: &[u32]) {
    let new_cap = (tri_hash.len() * 2).max(64);
    tri_hash.clear();
    tri_hash.resize(new_cap, 0);
    let mask = new_cap - 1;
    for (idx, &key) in tri_keys.iter().enumerate() {
        let mut h = tri_hash_slot(key, mask);
        while tri_hash[h] != 0 {
            h = (h + 1) & mask;
        }
        tri_hash[h] = (idx as u32) + 1;
    }
}

#[inline]
fn lookup_slot(tri_hash: &[u32], tri_keys: &[u32], mask: usize, key: u32) -> Option<usize> {
    let mut h = tri_hash_slot(key, mask);
    loop {
        let ent = tri_hash[h];
        if ent == 0 {
            return None;
        }
        let idx = (ent - 1) as usize;
        if tri_keys[idx] == key {
            return Some(idx);
        }
        h = (h + 1) & mask;
    }
}

fn intersect_sorted_into(a: &[u32], b: &[u32], out: &mut Vec<u32>) {
    out.clear();
    let (small, large) = if a.len() <= b.len() { (a, b) } else { (b, a) };
    if small.is_empty() {
        return;
    }
    out.reserve(small.len());
    if small.len() * 8 < large.len() {
        let mut lo = 0usize;
        for &val in small {
            if lo >= large.len() {
                break;
            }
            match large[lo..].binary_search(&val) {
                Ok(rel) => {
                    out.push(val);
                    lo += rel + 1;
                }
                Err(ins) => lo += ins,
            }
        }
    } else {
        let (mut i, mut j) = (0usize, 0usize);
        while i < small.len() && j < large.len() {
            let (x, y) = (small[i], large[j]);
            if x == y {
                out.push(x);
                i += 1;
                j += 1;
            } else if x < y {
                i += 1;
            } else {
                j += 1;
            }
        }
    }
}

#[inline]
fn push_posting<'a>(selected: &mut [&'a [u32]; 4], selected_len: &mut usize, slice: &'a [u32]) {
    if *selected_len < 4 {
        selected[*selected_len] = slice;
        *selected_len += 1;
    } else {
        let mut worst_idx = 0usize;
        for k in 1..4 {
            if selected[k].len() > selected[worst_idx].len() {
                worst_idx = k;
            }
        }
        if slice.len() < selected[worst_idx].len() {
            selected[worst_idx] = slice;
        }
    }
}

#[inline]
fn for_each_trigram(arena: &[u8], offs: &[u32], n: usize, mut f: impl FnMut(u32, u32)) {
    for doc_idx in 0..n {
        let (doc_id, base) = (doc_idx as u32, doc_idx * 3);
        for fld in 0..3 {
            for w in arena[offs[base + fld] as usize..offs[base + fld + 1] as usize].windows(3) {
                if w[0] != b' ' && w[1] != b' ' && w[2] != b' ' {
                    f(doc_id, pack_trigram(w[0], w[1], w[2]));
                }
            }
        }
    }
}

enum CandidateSlice<'a> {
    None,
    Empty,
    Borrowed(&'a [u32]),
    Scratch,
}

impl LibraryIndex {
    fn build_from_iter<'a>(
        approx: usize,
        iter: impl Iterator<Item = (&'a str, &'a str, &'a str)>,
    ) -> Self {
        let approx = approx.max(1);
        let mut text_arena = String::with_capacity(approx.saturating_mul(48));
        let mut field_offs = Vec::with_capacity(approx.saturating_mul(3) + 1);
        let mut char_masks = Vec::with_capacity(approx);
        field_offs.push(0);

        for (t, a, al) in iter {
            let s0 = text_arena.len();
            normalize_fold_append(t, &mut text_arena);
            let s1 = text_arena.len();
            field_offs.push(s1 as u32);
            normalize_fold_append(a, &mut text_arena);
            let s2 = text_arena.len();
            field_offs.push(s2 as u32);
            normalize_fold_append(al, &mut text_arena);
            let s3 = text_arena.len();
            field_offs.push(s3 as u32);
            char_masks.push(
                char_bitmask(&text_arena[s0..s1])
                    | char_bitmask(&text_arena[s1..s2])
                    | char_bitmask(&text_arena[s2..s3]),
            );
        }

        let n = char_masks.len();
        if n == 0 {
            return Self::default();
        }

        let init_cap = (n * 4).next_power_of_two().clamp(64, 131_072);
        let mut tri_hash = vec![0u32; init_cap];
        let mut tri_keys: Vec<u32> = Vec::with_capacity(n.min(16_384));
        let mut tri_counts: Vec<u32> = Vec::with_capacity(n.min(16_384));
        let mut last_doc: Vec<u32> = Vec::with_capacity(n.min(16_384));
        let arena_bytes = text_arena.as_bytes();

        for_each_trigram(arena_bytes, &field_offs, n, |doc_id, key| {
            if (tri_keys.len() + 1) * 5 >= tri_hash.len() * 3 {
                rehash_trigrams(&mut tri_hash, &tri_keys);
            }
            let mask = tri_hash.len() - 1;
            let mut h = tri_hash_slot(key, mask);
            let slot = loop {
                let ent = tri_hash[h];
                if ent == 0 {
                    let idx = tri_keys.len();
                    tri_keys.push(key);
                    tri_counts.push(0);
                    last_doc.push(u32::MAX);
                    tri_hash[h] = (idx as u32) + 1;
                    break idx;
                }
                let idx = (ent - 1) as usize;
                if tri_keys[idx] == key { break idx; }
                h = (h + 1) & mask;
            };
            if last_doc[slot] != doc_id {
                last_doc[slot] = doc_id;
                tri_counts[slot] += 1;
            }
        });

        let num_tris = tri_keys.len();
        let mut tri_offsets = Vec::with_capacity(num_tris + 1);
        let mut total = 0u32;
        for &cnt in &tri_counts {
            tri_offsets.push(total);
            total += cnt;
        }
        tri_offsets.push(total);

        let mut tri_postings = vec![0u32; total as usize];
        let mut cursor = tri_offsets[..num_tris].to_vec();
        last_doc.fill(u32::MAX);
        let hash_mask = tri_hash.len() - 1;

        for_each_trigram(arena_bytes, &field_offs, n, |doc_id, key| {
            if let Some(slot) = lookup_slot(&tri_hash, &tri_keys, hash_mask, key) {
                if last_doc[slot] != doc_id {
                    last_doc[slot] = doc_id;
                    let pos = cursor[slot] as usize;
                    tri_postings[pos] = doc_id;
                    cursor[slot] = (pos + 1) as u32;
                }
            }
        });

        Self { text_arena, field_offs, char_masks, tri_hash, tri_keys, tri_offsets, tri_postings }
    }

    pub fn from_tracks(tracks: &[TrackMeta<'_>]) -> Self {
        Self::build_from_iter(tracks.len(), tracks.iter().map(|t| (t.title, t.artist, t.album)))
    }

    pub fn from_packed(packed: &str) -> Self {
        let approx = packed.bytes().filter(|&b| b == b'\n').count() + 1;
        Self::build_from_iter(
            approx,
            packed.split('\n').filter(|l| !l.is_empty()).map(|line| {
                let mut cols = line.splitn(3, '\t');
                (cols.next().unwrap_or(""), cols.next().unwrap_or(""), cols.next().unwrap_or(""))
            }),
        )
    }

    /// Parses `\x1E`-separated records with `\x1F`-separated fields (`title\x1Fartist\x1Falbum`).
    pub fn from_packed_records(packed: &str) -> Self {
        let trimmed = packed.strip_suffix('\x1E').unwrap_or(packed);
        if trimmed.is_empty() {
            return Self::default();
        }
        let approx = trimmed.bytes().filter(|&b| b == 0x1E).count() + 1;
        Self::build_from_iter(
            approx,
            trimmed.split('\x1E').map(|rec| {
                let mut cols = rec.splitn(3, '\x1F');
                (cols.next().unwrap_or(""), cols.next().unwrap_or(""), cols.next().unwrap_or(""))
            }),
        )
    }

    pub fn len(&self) -> usize {
        self.char_masks.len()
    }

    pub fn is_empty(&self) -> bool {
        self.char_masks.is_empty()
    }

    #[inline]
    fn get_postings(&self, key: u32) -> Option<&[u32]> {
        if self.tri_hash.is_empty() {
            return None;
        }
        let slot = lookup_slot(&self.tri_hash, &self.tri_keys, self.tri_hash.len() - 1, key)?;
        let s = self.tri_offsets[slot] as usize;
        let e = self.tri_offsets[slot + 1] as usize;
        Some(&self.tri_postings[s..e])
    }

    #[inline]
    fn score_entry(&self, index: usize, q: &str, tokens: &[&str]) -> f32 {
        let b = index * 3;
        let (o0, o1, o2, o3) = (
            self.field_offs[b] as usize,
            self.field_offs[b + 1] as usize,
            self.field_offs[b + 2] as usize,
            self.field_offs[b + 3] as usize,
        );
        score_fields_norm(
            q,
            &self.text_arena[o0..o1],
            &self.text_arena[o1..o2],
            &self.text_arena[o2..o3],
            tokens,
        )
    }

    fn select_trigram_candidates_into<'a>(
        &'a self,
        q: &str,
        tokens: &[&str],
        scratch_cands: &mut Vec<u32>,
        scratch_tmp: &mut Vec<u32>,
    ) -> CandidateSlice<'a> {
        let iter_tokens: &[&str] = if tokens.is_empty() { &[q] } else { tokens };
        let mut selected: [&'a [u32]; 4] = [&[]; 4];
        let mut selected_len = 0usize;
        let mut has_trigram_token = false;

        for &tok in iter_tokens {
            let bytes = tok.as_bytes();
            if bytes.len() < 3 {
                continue;
            }
            has_trigram_token = true;
            let (mut best, mut second): (Option<&'a [u32]>, Option<&'a [u32]>) = (None, None);
            for w in bytes.windows(3) {
                let Some(slice) = self.get_postings(pack_trigram(w[0], w[1], w[2])) else {
                    scratch_cands.clear();
                    return CandidateSlice::Empty;
                };
                if best.map_or(true, |b| slice.len() < b.len()) {
                    second = best;
                    best = Some(slice);
                } else if second.map_or(true, |s| slice.len() < s.len())
                    && best.map_or(true, |b| !std::ptr::eq(b, slice))
                {
                    second = Some(slice);
                }
            }
            if let Some(b) = best {
                push_posting(&mut selected, &mut selected_len, b);
            }
            if iter_tokens.len() == 1 {
                if let Some(s) = second {
                    push_posting(&mut selected, &mut selected_len, s);
                }
            }
        }

        if !has_trigram_token || selected_len == 0 {
            return CandidateSlice::None;
        }
        selected[..selected_len].sort_by_key(|p| p.len());
        if selected_len == 1 {
            return CandidateSlice::Borrowed(selected[0]);
        }
        intersect_sorted_into(selected[0], selected[1], scratch_cands);
        for &list in &selected[2..selected_len] {
            if scratch_cands.is_empty() {
                break;
            }
            intersect_sorted_into(scratch_cands, list, scratch_tmp);
            std::mem::swap(scratch_cands, scratch_tmp);
        }
        CandidateSlice::Scratch
    }

    pub fn search_with_scratch<'a>(
        &self,
        query: &str,
        limit: usize,
        scratch: &'a mut SearchScratch,
    ) -> &'a [SearchHit] {
        normalize_fold_into(query, &mut scratch.q_norm);
        scratch.hits.clear();
        let total = self.len();
        if scratch.q_norm.is_empty() {
            let take = if limit == 0 { total } else { limit.min(total) };
            scratch.hits.extend((0..take).map(|index| SearchHit { index, score: 1.0 }));
            return scratch.hits.as_slice();
        }

        let SearchScratch { q_norm, candidates, candidates_tmp, hits, seen_words, seen_dirty } = scratch;
        let q = q_norm.as_str();
        let q_mask = char_bitmask(q) & !(1u64 << 36);
        let mut tok_stack = [""; 16];
        let mut tok_count = 0usize;
        let mut tok_heap: Vec<&str> = Vec::new();
        if q.contains(' ') {
            for t in q.split(' ').filter(|s| !s.is_empty()) {
                if tok_heap.is_empty() && tok_count < tok_stack.len() {
                    tok_stack[tok_count] = t;
                    tok_count += 1;
                } else {
                    if tok_heap.is_empty() {
                        tok_heap.extend_from_slice(&tok_stack);
                    }
                    tok_heap.push(t);
                }
            }
        }
        let tokens: &[&str] = if tok_heap.is_empty() { &tok_stack[..tok_count] } else { &tok_heap };

        let needed_words = (total + 63) >> 6;
        if seen_words.len() < needed_words {
            seen_words.resize(needed_words, 0);
        }
        for w in seen_dirty.drain(..) {
            if w < seen_words.len() {
                seen_words[w] = 0;
            }
        }

        let cand_state = self.select_trigram_candidates_into(q, tokens, candidates, candidates_tmp);
        let has_trigram_cands = !matches!(cand_state, CandidateSlice::None);
        let cand_slice: &[u32] = match cand_state {
            CandidateSlice::None | CandidateSlice::Empty => &[],
            CandidateSlice::Borrowed(s) => s,
            CandidateSlice::Scratch => candidates.as_slice(),
        };

        if !cand_slice.is_empty() {
            hits.reserve(cand_slice.len().min(64));
            for &idx_u32 in cand_slice {
                let index = idx_u32 as usize;
                let (word, bit) = (index >> 6, 1u64 << (index & 63));
                let cur = seen_words[word];
                if (cur & bit) != 0 {
                    continue;
                }
                if cur == 0 {
                    seen_dirty.push(word);
                }
                seen_words[word] = cur | bit;
                if (self.char_masks[index] & q_mask) == q_mask {
                    let best = self.score_entry(index, q, tokens);
                    if best > 0.0 {
                        hits.push(SearchHit { index, score: best });
                    }
                }
            }
        }

        if !has_trigram_cands || hits.is_empty() {
            for (index, &mask) in self.char_masks.iter().enumerate() {
                if (mask & q_mask) != q_mask {
                    continue;
                }
                if has_trigram_cands && (seen_words[index >> 6] & (1u64 << (index & 63))) != 0 {
                    continue;
                }
                let best = self.score_entry(index, q, tokens);
                if best > 0.0 {
                    hits.push(SearchHit { index, score: best });
                }
            }
        }

        let cmp = |a: &SearchHit, b: &SearchHit| b.score.total_cmp(&a.score).then_with(|| a.index.cmp(&b.index));
        if limit > 0 && hits.len() > limit {
            hits.select_nth_unstable_by(limit, cmp);
            hits.truncate(limit);
        }
        hits.sort_unstable_by(cmp);
        hits.as_slice()
    }

    pub fn search(&self, query: &str, limit: usize) -> Vec<SearchHit> {
        TLS_SEARCH_SCRATCH.with(|cell| {
            if let Ok(mut scratch) = cell.try_borrow_mut() {
                self.search_with_scratch(query, limit, &mut scratch).to_vec()
            } else {
                let mut fallback = SearchScratch::new();
                self.search_with_scratch(query, limit, &mut fallback).to_vec()
            }
        })
    }
}

#[inline]
fn fold_char(ch: char) -> char {
    match ch {
        'A'..='Z' => (ch as u8 + 32) as char,
        'À'..='Å' | 'à'..='å' => 'a',
        'Ç' | 'ç' => 'c',
        'È'..='Ë' | 'è'..='ë' => 'e',
        'Ì'..='Ï' | 'ì'..='ï' => 'i',
        'Ñ' | 'ñ' => 'n',
        'Ò'..='Ö' | 'Ø' | 'ò'..='ö' | 'ø' => 'o',
        'Ù'..='Ü' | 'ù'..='ü' => 'u',
        'Ý' | 'ý' | 'ÿ' => 'y',
        _ => ch,
    }
}

fn normalize_fold_append(input: &str, out: &mut String) {
    let start = out.len();
    out.reserve(input.len());
    let mut prev_space = true;
    if input.is_ascii() {
        for &b in input.as_bytes() {
            if b.is_ascii_whitespace() {
                if !prev_space {
                    out.push(' ');
                    prev_space = true;
                }
            } else {
                out.push(b.to_ascii_lowercase() as char);
                prev_space = false;
            }
        }
    } else {
        for ch in input.chars() {
            if ('\u{0300}'..='\u{036F}').contains(&ch) {
                continue;
            }
            if ch.is_whitespace() {
                if !prev_space {
                    out.push(' ');
                    prev_space = true;
                }
            } else {
                for lc in fold_char(ch).to_lowercase() {
                    out.push(lc);
                }
                prev_space = false;
            }
        }
    }
    if out.len() > start && out.ends_with(' ') {
        out.pop();
    }
}

pub fn normalize_fold_into(input: &str, out: &mut String) {
    out.clear();
    normalize_fold_append(input, out);
}

pub fn normalize_fold(input: &str) -> String {
    let mut out = String::new();
    normalize_fold_append(input, &mut out);
    out
}

#[inline]
fn subseq_score<T: Copy + Eq>(
    mut q_iter: impl Iterator<Item = T>,
    f_iter: impl Iterator<Item = T>,
    space: T,
) -> f32 {
    let Some(mut cur_q) = q_iter.find(|&c| c != space) else {
        return 0.0;
    };
    let (mut matched, mut streak, mut max_streak, mut first_pos, mut last_pos) = (0usize, 0usize, 0usize, 0usize, 0usize);
    let mut done = false;
    for (idx, fc) in f_iter.enumerate() {
        if fc == cur_q {
            if matched == 0 {
                first_pos = idx;
            }
            last_pos = idx;
            matched += 1;
            streak += 1;
            if streak > max_streak {
                max_streak = streak;
            }
            match q_iter.find(|&c| c != space) {
                Some(nq) => cur_q = nq,
                None => {
                    done = true;
                    break;
                }
            }
        } else {
            streak = 0;
        }
    }
    if !done || matched == 0 {
        return 0.0;
    }
    let q_len = matched as f32;
    let compactness = (q_len / (last_pos - first_pos + 1) as f32).clamp(0.0, 1.0);
    let streak_r = (max_streak as f32 / q_len).clamp(0.0, 1.0);
    let score = 0.25 + compactness * 0.25 + streak_r * 0.16;
    if score >= 0.34 { score } else { 0.0 }
}

/// Score a normalized query against a normalized field (0.0 = no match, higher = better).
pub fn score_field_norm(query: &str, field: &str) -> f32 {
    if query.is_empty() || field.is_empty() {
        return 0.0;
    }
    if field == query {
        return 1.0;
    }
    if field.starts_with(query) {
        return 0.92;
    }
    if let Some(pos) = field.find(query) {
        let is_word_boundary = pos == 0
            || matches!(
                field[..pos].chars().next_back(),
                Some(c) if c.is_whitespace() || matches!(c, '-' | '_' | '(' | '/' | '·')
            );
        let base = if is_word_boundary { 0.84 } else { 0.72 };
        return (base - (pos as f32 * 0.002).min(0.12)).max(0.55);
    }
    if query.contains(' ') {
        let (mut matched, mut total) = (0usize, 0usize);
        for tok in query.split(' ').filter(|s| !s.is_empty()) {
            total += 1;
            if field.contains(tok) {
                matched += 1;
            }
        }
        if total > 0 && matched == total {
            return 0.76;
        }
    }
    if query.is_ascii() && field.is_ascii() {
        subseq_score(query.bytes(), field.bytes(), b' ')
    } else {
        subseq_score(query.chars(), field.chars(), ' ')
    }
}

#[inline]
fn score_fields_norm(q_norm: &str, title: &str, artist: &str, album: &str, tokens: &[&str]) -> f32 {
    let best = score_field_norm(q_norm, title)
        .max(score_field_norm(q_norm, artist) * 0.88)
        .max(score_field_norm(q_norm, album) * 0.72);
    if best > 0.0 {
        return best;
    }
    if !tokens.is_empty() {
        if tokens.iter().all(|tok| title.contains(tok) || artist.contains(tok) || album.contains(tok)) {
            return 0.68;
        }
    } else if q_norm.contains(' ') {
        let (mut count, mut all_ok) = (0usize, true);
        for tok in q_norm.split(' ').filter(|s| !s.is_empty()) {
            count += 1;
            if !title.contains(tok) && !artist.contains(tok) && !album.contains(tok) {
                all_ok = false;
                break;
            }
        }
        if count > 0 && all_ok {
            return 0.68;
        }
    }
    0.0
}

pub fn score_track(query_norm: &str, title: &str, artist: &str, album: &str) -> f32 {
    if query_norm.is_empty() {
        return 1.0;
    }
    let (t, a, al) = (normalize_fold(title), normalize_fold(artist), normalize_fold(album));
    score_fields_norm(query_norm, &t, &a, &al, &[])
}

pub fn search_library(query: &str, tracks: &[TrackMeta<'_>], limit: usize) -> Vec<SearchHit> {
    LibraryIndex::from_tracks(tracks).search(query, limit)
}
