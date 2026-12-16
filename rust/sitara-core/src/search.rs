/// Fast Unicode-safe fuzzy library search over track title, artist, and album.
/// Uses a 2-tier 3-gram inverted index + 64-bit ASCII bitmask prefilter inside `LibraryIndex`
/// for sub-100us queries across 10k-100k+ track libraries.

use std::cell::RefCell;
use std::collections::HashMap;
use std::hash::{BuildHasherDefault, Hasher};

#[derive(Clone, Debug, PartialEq)]
pub struct SearchHit {
    pub index: usize,
    pub score: f32,
}

#[derive(Default)]
pub struct SearchScratch {
    q_norm: String,
    candidates: Vec<u32>,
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

#[derive(Clone, Debug)]
struct IndexedTrack {
    title: String,
    artist: String,
    album: String,
}

/// Fast non-cryptographic FxHash-style hasher for 3-byte trigram keys (zero external deps).
#[derive(Default)]
pub struct FxHasher {
    state: u64,
}

impl Hasher for FxHasher {
    #[inline]
    fn finish(&self) -> u64 {
        self.state
    }

    #[inline]
    fn write(&mut self, bytes: &[u8]) {
        let mut h = self.state;
        for &b in bytes {
            h = h.rotate_left(5) ^ (b as u64);
            h = h.wrapping_mul(0x517c_c1b7_2722_0a95);
        }
        self.state = h;
    }

    #[inline]
    fn write_u32(&mut self, i: u32) {
        self.state = (self.state.rotate_left(5) ^ (i as u64)).wrapping_mul(0x517c_c1b7_2722_0a95);
    }
}

type FxBuildHasher = BuildHasherDefault<FxHasher>;

/// Pre-normalized in-memory track index combining:
/// 1) Tier-1 3-gram inverted posting lists (`HashMap<[u8; 3], Vec<u32>>`)
/// 2) Tier-2 contiguous 64-bit ASCII character bitmask array (`Vec<u64>`)
#[derive(Default)]
pub struct LibraryIndex {
    entries: Vec<IndexedTrack>,
    char_masks: Vec<u64>,
    trigrams: HashMap<[u8; 3], Vec<u32>, FxBuildHasher>,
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

#[inline]
fn index_field_trigrams(
    trigrams: &mut HashMap<[u8; 3], Vec<u32>, FxBuildHasher>,
    field: &str,
    track_id: u32,
) {
    let bytes = field.as_bytes();
    if bytes.len() < 3 {
        return;
    }
    for w in bytes.windows(3) {
        if w[0] == b' ' || w[1] == b' ' || w[2] == b' ' {
            continue;
        }
        let key = [w[0], w[1], w[2]];
        let list = trigrams.entry(key).or_default();
        if list.last().copied() != Some(track_id) {
            list.push(track_id);
        }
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
                Err(ins) => {
                    lo += ins;
                }
            }
        }
    } else {
        let mut i = 0usize;
        let mut j = 0usize;
        while i < small.len() && j < large.len() {
            let x = small[i];
            let y = large[j];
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

fn intersect_in_place(acc: &mut Vec<u32>, other: &[u32]) {
    if acc.is_empty() || other.is_empty() {
        acc.clear();
        return;
    }
    let mut write = 0usize;
    if acc.len() * 8 < other.len() {
        let mut lo = 0usize;
        for read in 0..acc.len() {
            if lo >= other.len() {
                break;
            }
            let val = acc[read];
            match other[lo..].binary_search(&val) {
                Ok(rel) => {
                    acc[write] = val;
                    write += 1;
                    lo += rel + 1;
                }
                Err(ins) => {
                    lo += ins;
                }
            }
        }
    } else {
        let mut i = 0usize;
        let mut j = 0usize;
        while i < acc.len() && j < other.len() {
            let x = acc[i];
            let y = other[j];
            if x == y {
                acc[write] = x;
                write += 1;
                i += 1;
                j += 1;
            } else if x < y {
                i += 1;
            } else {
                j += 1;
            }
        }
    }
    acc.truncate(write);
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

impl LibraryIndex {
    pub fn from_tracks(tracks: &[TrackMeta<'_>]) -> Self {
        let n = tracks.len();
        let mut entries = Vec::with_capacity(n);
        let mut char_masks = Vec::with_capacity(n);
        let mut trigrams: HashMap<[u8; 3], Vec<u32>, FxBuildHasher> =
            HashMap::with_capacity_and_hasher((n * 3).min(65_536), FxBuildHasher::default());

        for (idx, tr) in tracks.iter().enumerate() {
            let title = normalize_fold(tr.title);
            let artist = normalize_fold(tr.artist);
            let album = normalize_fold(tr.album);
            let mask = char_bitmask(&title) | char_bitmask(&artist) | char_bitmask(&album);
            let id = idx as u32;
            index_field_trigrams(&mut trigrams, &title, id);
            index_field_trigrams(&mut trigrams, &artist, id);
            index_field_trigrams(&mut trigrams, &album, id);
            char_masks.push(mask);
            entries.push(IndexedTrack { title, artist, album });
        }
        Self {
            entries,
            char_masks,
            trigrams,
        }
    }

    pub fn from_packed(packed: &str) -> Self {
        let approx = packed.bytes().filter(|&b| b == b'\n').count() + 1;
        let mut entries = Vec::with_capacity(approx);
        let mut char_masks = Vec::with_capacity(approx);
        let mut trigrams: HashMap<[u8; 3], Vec<u32>, FxBuildHasher> =
            HashMap::with_capacity_and_hasher((approx * 3).min(65_536), FxBuildHasher::default());

        for line in packed.split('\n') {
            if line.is_empty() {
                continue;
            }
            let mut cols = line.splitn(3, '\t');
            let title = normalize_fold(cols.next().unwrap_or(""));
            let artist = normalize_fold(cols.next().unwrap_or(""));
            let album = normalize_fold(cols.next().unwrap_or(""));
            let mask = char_bitmask(&title) | char_bitmask(&artist) | char_bitmask(&album);
            let id = entries.len() as u32;
            index_field_trigrams(&mut trigrams, &title, id);
            index_field_trigrams(&mut trigrams, &artist, id);
            index_field_trigrams(&mut trigrams, &album, id);
            char_masks.push(mask);
            entries.push(IndexedTrack { title, artist, album });
        }
        Self {
            entries,
            char_masks,
            trigrams,
        }
    }

    /// Parses `\x1E`-separated records with `\x1F`-separated fields (`title\x1Fartist\x1Falbum`).
    pub fn from_packed_records(packed: &str) -> Self {
        let trimmed = packed.strip_suffix('\x1E').unwrap_or(packed);
        if trimmed.is_empty() {
            return Self::default();
        }
        let approx = trimmed.bytes().filter(|&b| b == 0x1E).count() + 1;
        let mut entries = Vec::with_capacity(approx);
        let mut char_masks = Vec::with_capacity(approx);
        let mut trigrams: HashMap<[u8; 3], Vec<u32>, FxBuildHasher> =
            HashMap::with_capacity_and_hasher((approx * 3).min(65_536), FxBuildHasher::default());

        for rec in trimmed.split('\x1E') {
            let mut cols = rec.splitn(3, '\x1F');
            let title = normalize_fold(cols.next().unwrap_or(""));
            let artist = normalize_fold(cols.next().unwrap_or(""));
            let album = normalize_fold(cols.next().unwrap_or(""));
            let mask = char_bitmask(&title) | char_bitmask(&artist) | char_bitmask(&album);
            let id = entries.len() as u32;
            index_field_trigrams(&mut trigrams, &title, id);
            index_field_trigrams(&mut trigrams, &artist, id);
            index_field_trigrams(&mut trigrams, &album, id);
            char_masks.push(mask);
            entries.push(IndexedTrack { title, artist, album });
        }
        Self {
            entries,
            char_masks,
            trigrams,
        }
    }

    pub fn len(&self) -> usize {
        self.entries.len()
    }

    pub fn is_empty(&self) -> bool {
        self.entries.is_empty()
    }

    #[inline]
    fn score_entry(&self, index: usize, q: &str, tokens: &[&str]) -> f32 {
        let entry = &self.entries[index];
        let st = score_field_norm(q, &entry.title);
        let sa = score_field_norm(q, &entry.artist) * 0.88;
        let sal = score_field_norm(q, &entry.album) * 0.72;
        let mut best = st.max(sa).max(sal);
        if best == 0.0 && !tokens.is_empty() {
            let all_ok = tokens.iter().all(|tok| {
                entry.title.contains(tok) || entry.artist.contains(tok) || entry.album.contains(tok)
            });
            if all_ok {
                best = 0.68;
            }
        }
        best
    }

    fn select_trigram_candidates_into<'a>(
        &'a self,
        q: &str,
        tokens: &[&str],
        scratch_cands: &mut Vec<u32>,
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
            let mut best_for_tok: Option<&'a [u32]> = None;
            let mut second_for_tok: Option<&'a [u32]> = None;
            for w in bytes.windows(3) {
                let key = [w[0], w[1], w[2]];
                let Some(postings) = self.trigrams.get(&key) else {
                    // Token trigram absent from index -> contiguous token match impossible.
                    scratch_cands.clear();
                    return CandidateSlice::Empty;
                };
                let slice = postings.as_slice();
                if best_for_tok.map_or(true, |b| slice.len() < b.len()) {
                    second_for_tok = best_for_tok;
                    best_for_tok = Some(slice);
                } else if second_for_tok.map_or(true, |s| slice.len() < s.len())
                    && best_for_tok.map_or(true, |b| !std::ptr::eq(b, slice))
                {
                    second_for_tok = Some(slice);
                }
            }
            if let Some(b) = best_for_tok {
                push_posting(&mut selected, &mut selected_len, b);
            }
            if iter_tokens.len() == 1 {
                if let Some(s) = second_for_tok {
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
        for list in &selected[2..selected_len] {
            if scratch_cands.is_empty() {
                break;
            }
            intersect_in_place(scratch_cands, list);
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
        if scratch.q_norm.is_empty() {
            let take = if limit == 0 {
                self.entries.len()
            } else {
                limit.min(self.entries.len())
            };
            scratch.hits.extend((0..take).map(|index| SearchHit { index, score: 1.0 }));
        } else {
            let SearchScratch {
                q_norm,
                candidates,
                hits,
                seen_words,
                seen_dirty,
            } = scratch;

            let q = q_norm.as_str();
            let q_mask = char_bitmask(q) & !(1u64 << 36);
            let mut tok_stack = [""; 16];
            let mut tok_count = 0usize;
            let mut tok_heap: Vec<&str> = Vec::new();
            if q.contains(' ') {
                for t in q.split(' ') {
                    if t.is_empty() {
                        continue;
                    }
                    if tok_heap.is_empty() {
                        if tok_count < tok_stack.len() {
                            tok_stack[tok_count] = t;
                            tok_count += 1;
                        } else {
                            tok_heap.extend_from_slice(&tok_stack);
                            tok_heap.push(t);
                        }
                    } else {
                        tok_heap.push(t);
                    }
                }
            }
            let tokens: &[&str] = if tok_heap.is_empty() {
                &tok_stack[..tok_count]
            } else {
                tok_heap.as_slice()
            };

            let needed_words = (self.entries.len() + 63) >> 6;
            if seen_words.len() < needed_words {
                seen_words.resize(needed_words, 0);
            }
            for w in seen_dirty.drain(..) {
                if w < seen_words.len() {
                    seen_words[w] = 0;
                }
            }

            let cand_state = self.select_trigram_candidates_into(q, tokens, candidates);
            let has_trigram_cands = !matches!(cand_state, CandidateSlice::None);
            let cand_slice: &[u32] = match cand_state {
                CandidateSlice::None | CandidateSlice::Empty => &[],
                CandidateSlice::Borrowed(slice) => slice,
                CandidateSlice::Scratch => candidates.as_slice(),
            };

            if !cand_slice.is_empty() {
                hits.reserve(cand_slice.len().min(64));
                for &idx_u32 in cand_slice {
                    let index = idx_u32 as usize;
                    let word = index >> 6;
                    let bit = 1u64 << (index & 63);
                    let cur = seen_words[word];
                    if (cur & bit) != 0 {
                        continue;
                    }
                    if cur == 0 {
                        seen_dirty.push(word);
                    }
                    seen_words[word] = cur | bit;

                    if (self.char_masks[index] & q_mask) != q_mask {
                        continue;
                    }
                    let best = self.score_entry(index, q, tokens);
                    if best > 0.0 {
                        hits.push(SearchHit { index, score: best });
                    }
                }
            }

            // Fallback to contiguous char_mask scan for 1-2 char queries or subsequence-only queries.
            if !has_trigram_cands || hits.is_empty() {
                for (index, &mask) in self.char_masks.iter().enumerate() {
                    if (mask & q_mask) != q_mask {
                        continue;
                    }
                    if has_trigram_cands {
                        let word = index >> 6;
                        let bit = 1u64 << (index & 63);
                        if (seen_words[word] & bit) != 0 {
                            continue;
                        }
                    }
                    let best = self.score_entry(index, q, tokens);
                    if best > 0.0 {
                        hits.push(SearchHit { index, score: best });
                    }
                }
            }

            if limit > 0 && hits.len() > limit {
                hits.select_nth_unstable_by(limit, |a, b| {
                    b.score.total_cmp(&a.score).then_with(|| a.index.cmp(&b.index))
                });
                hits.truncate(limit);
            }
            hits.sort_by(|a, b| b.score.total_cmp(&a.score).then_with(|| a.index.cmp(&b.index)));
        }
        scratch.hits.as_slice()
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

enum CandidateSlice<'a> {
    None,
    Empty,
    Borrowed(&'a [u32]),
    Scratch,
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

pub fn normalize_fold_into(input: &str, out: &mut String) {
    out.clear();
    if input.is_ascii() {
        out.reserve(input.len());
        let mut prev_space = true;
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
        if out.ends_with(' ') {
            out.pop();
        }
        return;
    }

    out.reserve(input.len());
    let mut prev_space = true;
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
    if out.ends_with(' ') {
        out.pop();
    }
}

pub fn normalize_fold(input: &str) -> String {
    let mut out = String::new();
    normalize_fold_into(input, &mut out);
    out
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
        let pos_penalty = (pos as f32 * 0.002).min(0.12);
        return (base - pos_penalty).max(0.55);
    }

    if query.contains(' ') {
        let mut matched_tokens = 0usize;
        let mut total_tokens = 0usize;
        for tok in query.split(' ') {
            if tok.is_empty() {
                continue;
            }
            total_tokens += 1;
            if field.contains(tok) {
                matched_tokens += 1;
            }
        }
        if total_tokens > 0 && matched_tokens == total_tokens {
            return 0.76;
        }
    }

    // Fast ASCII byte-level subsequence scan when both sides are ASCII
    if query.is_ascii() && field.is_ascii() {
        let qb = query.as_bytes();
        let fb = field.as_bytes();
        let mut qi = 0usize;
        while qi < qb.len() && qb[qi] == b' ' {
            qi += 1;
        }
        if qi == qb.len() {
            return 0.0;
        }
        let mut matched = 0usize;
        let mut consecutive = 0usize;
        let mut max_consecutive = 0usize;
        let mut first_pos = 0usize;
        let mut last_pos = 0usize;
        for (idx, &fc) in fb.iter().enumerate() {
            if fc == qb[qi] {
                if matched == 0 {
                    first_pos = idx;
                }
                last_pos = idx;
                matched += 1;
                qi += 1;
                while qi < qb.len() && qb[qi] == b' ' {
                    qi += 1;
                }
                consecutive += 1;
                if consecutive > max_consecutive {
                    max_consecutive = consecutive;
                }
                if qi == qb.len() {
                    break;
                }
            } else {
                consecutive = 0;
            }
        }
        if qi < qb.len() || matched == 0 {
            return 0.0;
        }
        let q_len = matched as f32;
        let span = (last_pos - first_pos + 1) as f32;
        let compactness = (q_len / span).clamp(0.0, 1.0);
        let streak = (max_consecutive as f32 / q_len).clamp(0.0, 1.0);
        let score = 0.25 + compactness * 0.25 + streak * 0.16;
        return if score >= 0.34 { score } else { 0.0 };
    }

    let mut q_chars = query.chars().peekable();
    while matches!(q_chars.peek(), Some(&' ')) {
        q_chars.next();
    }
    let mut matched = 0usize;
    let mut consecutive = 0usize;
    let mut max_consecutive = 0usize;
    let mut first_pos = None;
    let mut last_pos = 0usize;

    for (idx, fc) in field.chars().enumerate() {
        if let Some(&qc) = q_chars.peek() {
            if fc == qc {
                if first_pos.is_none() {
                    first_pos = Some(idx);
                }
                last_pos = idx;
                q_chars.next();
                while matches!(q_chars.peek(), Some(&' ')) {
                    q_chars.next();
                }
                matched += 1;
                consecutive += 1;
                if consecutive > max_consecutive {
                    max_consecutive = consecutive;
                }
            } else {
                consecutive = 0;
            }
        } else {
            break;
        }
    }

    if q_chars.peek().is_some() || matched == 0 {
        return 0.0;
    }

    let q_len = matched as f32;
    let span = (last_pos - first_pos.unwrap_or(0) + 1) as f32;
    let compactness = (q_len / span).clamp(0.0, 1.0);
    let streak = (max_consecutive as f32 / q_len).clamp(0.0, 1.0);
    let score = 0.25 + compactness * 0.25 + streak * 0.16;
    if score >= 0.34 { score } else { 0.0 }
}

pub fn score_track(query_norm: &str, title: &str, artist: &str, album: &str) -> f32 {
    if query_norm.is_empty() {
        return 1.0;
    }
    let t = normalize_fold(title);
    let a = normalize_fold(artist);
    let al = normalize_fold(album);

    let st = score_field_norm(query_norm, &t) * 1.0;
    let sa = score_field_norm(query_norm, &a) * 0.88;
    let sal = score_field_norm(query_norm, &al) * 0.72;
    let best = st.max(sa).max(sal);
    if best > 0.0 {
        return best;
    }

    if query_norm.contains(' ') {
        let mut all_ok = true;
        let mut count = 0usize;
        for tok in query_norm.split(' ') {
            if tok.is_empty() {
                continue;
            }
            count += 1;
            if !t.contains(tok) && !a.contains(tok) && !al.contains(tok) {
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

pub fn search_library(query: &str, tracks: &[TrackMeta<'_>], limit: usize) -> Vec<SearchHit> {
    let idx = LibraryIndex::from_tracks(tracks);
    idx.search(query, limit)
}
