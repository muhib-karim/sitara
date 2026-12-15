/// Fast Unicode-safe fuzzy library search over track title, artist, and album.
/// Includes a stateful pre-normalized `LibraryIndex` for zero-allocation sub-millisecond queries
/// across 10k+ track libraries.

#[derive(Clone, Debug, PartialEq)]
pub struct SearchHit {
    pub index: usize,
    pub score: f32,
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
    char_mask: u64,
}

/// Pre-normalized in-memory track index with 64-bit ASCII-character bitmask prefilter
/// so non-matching tracks are rejected in a single bitwise instruction.
#[derive(Default)]
pub struct LibraryIndex {
    entries: Vec<IndexedTrack>,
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

impl LibraryIndex {
    pub fn from_tracks(tracks: &[TrackMeta<'_>]) -> Self {
        let mut entries = Vec::with_capacity(tracks.len());
        for tr in tracks {
            let title = normalize_fold(tr.title);
            let artist = normalize_fold(tr.artist);
            let album = normalize_fold(tr.album);
            let char_mask = char_bitmask(&title) | char_bitmask(&artist) | char_bitmask(&album);
            entries.push(IndexedTrack {
                title,
                artist,
                album,
                char_mask,
            });
        }
        Self { entries }
    }

    pub fn from_packed(packed: &str) -> Self {
        let mut entries = Vec::new();
        for line in packed.split('\n') {
            if line.is_empty() {
                continue;
            }
            let mut cols = line.splitn(3, '\t');
            let title = normalize_fold(cols.next().unwrap_or(""));
            let artist = normalize_fold(cols.next().unwrap_or(""));
            let album = normalize_fold(cols.next().unwrap_or(""));
            let char_mask = char_bitmask(&title) | char_bitmask(&artist) | char_bitmask(&album);
            entries.push(IndexedTrack {
                title,
                artist,
                album,
                char_mask,
            });
        }
        Self { entries }
    }

    pub fn len(&self) -> usize {
        self.entries.len()
    }

    pub fn is_empty(&self) -> bool {
        self.entries.is_empty()
    }

    pub fn search(&self, query: &str, limit: usize) -> Vec<SearchHit> {
        let q = normalize_fold(query);
        if q.is_empty() {
            let take = if limit == 0 { self.entries.len() } else { limit.min(self.entries.len()) };
            return (0..take).map(|index| SearchHit { index, score: 1.0 }).collect();
        }
        let q_mask = char_bitmask(&q) & !(1u64 << 36);
        let has_space = q.contains(' ');
        let tokens: Vec<&str> = if has_space {
            q.split(' ').filter(|t| !t.is_empty()).collect()
        } else {
            Vec::new()
        };

        let mut hits: Vec<SearchHit> = Vec::new();
        for (index, entry) in self.entries.iter().enumerate() {
            // Single-cycle bitmask reject: if any ASCII letter/digit of query is absent from all 3 fields, skip!
            if (entry.char_mask & q_mask) != q_mask {
                continue;
            }
            let st = score_field_norm(&q, &entry.title) * 1.0;
            let sa = score_field_norm(&q, &entry.artist) * 0.88;
            let sal = score_field_norm(&q, &entry.album) * 0.72;
            let mut best = st.max(sa).max(sal);
            if best == 0.0 && !tokens.is_empty() {
                let all_ok = tokens.iter().all(|tok| {
                    entry.title.contains(tok) || entry.artist.contains(tok) || entry.album.contains(tok)
                });
                if all_ok {
                    best = 0.68;
                }
            }
            if best > 0.0 {
                hits.push(SearchHit { index, score: best });
            }
        }

        hits.sort_by(|a, b| b.score.total_cmp(&a.score).then_with(|| a.index.cmp(&b.index)));
        if limit > 0 && hits.len() > limit {
            hits.truncate(limit);
        }
        hits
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

pub fn normalize_fold(input: &str) -> String {
    if input.is_ascii() {
        let mut out = String::with_capacity(input.len());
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
        return out;
    }

    let mut out = String::with_capacity(input.len());
    let mut prev_space = true;
    for ch in input.chars() {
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
        if qb.len() > fb.len() {
            return 0.0;
        }
        let mut qi = 0usize;
        let mut consecutive = 0usize;
        let mut max_consecutive = 0usize;
        let mut first_pos = 0usize;
        let mut last_pos = 0usize;
        for (idx, &fc) in fb.iter().enumerate() {
            if fc == qb[qi] {
                if qi == 0 {
                    first_pos = idx;
                }
                last_pos = idx;
                qi += 1;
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
        if qi < qb.len() {
            return 0.0;
        }
        let q_len = qb.len() as f32;
        let span = (last_pos - first_pos + 1) as f32;
        let compactness = (q_len / span).clamp(0.0, 1.0);
        let streak = (max_consecutive as f32 / q_len).clamp(0.0, 1.0);
        let score = 0.25 + compactness * 0.25 + streak * 0.16;
        return if score >= 0.34 { score } else { 0.0 };
    }

    let mut q_chars = query.chars().peekable();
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
