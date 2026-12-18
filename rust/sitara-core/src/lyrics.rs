#[cfg(feature = "wasm")]
use serde::Serialize;

#[derive(Clone, Debug, PartialEq)]
#[cfg_attr(feature = "wasm", derive(Serialize))]
pub struct LyricWord {
    pub text: String,
    pub start_ms: i64,
    pub end_ms: i64,
}

#[derive(Clone, Debug, PartialEq)]
#[cfg_attr(feature = "wasm", derive(Serialize))]
pub struct LyricLine {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub voice: String,
    pub background_text: Option<String>,
    pub words: Vec<LyricWord>,
}

const LAST_LINE_FALLBACK_MS: i64 = 4_000;

/// Linear-time LRC + enhanced word-timed LRC (`<mm:ss.xx>`) parser.
/// Handles multi-timestamp chorus lines, `[offset:±ms]`, and millisecond/centisecond fractions.
pub fn parse_lrc(raw_text: &str, track_duration_ms: Option<i64>) -> Vec<LyricLine> {
    let mut offset_ms: i64 = 0;
    for line in raw_text.lines() {
        if let Some(off) = parse_offset_tag(line.trim().as_bytes()) {
            offset_ms = off;
            break;
        }
    }

    let mut raw_entries: Vec<(i64, &str)> = Vec::new();
    let mut stamps: Vec<i64> = Vec::new();
    for line in raw_text.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() || parse_offset_tag(trimmed.as_bytes()).is_some() {
            continue;
        }
        stamps.clear();
        let mut rest = trimmed;
        while let Some(after_open) = rest.strip_prefix('[') {
            if let Some(close) = after_open.find(']') {
                if let Some(ms) = parse_lrc_clock_ms(&after_open.as_bytes()[..close]) {
                    stamps.push((ms - offset_ms).max(0));
                    rest = &after_open[close + 1..];
                    continue;
                }
            }
            break;
        }
        if stamps.is_empty() {
            continue;
        }
        let body = rest.trim();
        if !body.is_empty() {
            for &ts in &stamps {
                raw_entries.push((ts, body));
            }
        }
    }

    if raw_entries.is_empty() {
        return Vec::new();
    }
    raw_entries.sort_by_key(|&(ts, _)| ts);

    let len = raw_entries.len();
    let mut out = Vec::with_capacity(len);
    for i in 0..len {
        let (start_ms, body) = raw_entries[i];
        let next_start = if i + 1 < len {
            raw_entries[i + 1].0
        } else {
            track_duration_ms.unwrap_or(start_ms + LAST_LINE_FALLBACK_MS)
        };
        out.push(build_lrc_line(start_ms, next_start.max(start_ms), body, offset_ms));
    }
    out
}

fn build_lrc_line(start_ms: i64, end_ms: i64, body: &str, offset_ms: i64) -> LyricLine {
    let bytes = body.as_bytes();
    let mut tags: Vec<(usize, usize, i64)> = Vec::new();
    let mut i = 0;
    if bytes.contains(&b'<') {
        while i < bytes.len() {
            if bytes[i] == b'<' {
                if let Some(rel) = bytes[i + 1..].iter().position(|&b| b == b'>') {
                    let close = i + 1 + rel;
                    if let Some(ms) = parse_lrc_clock_ms(&bytes[i + 1..close]) {
                        tags.push((i, close + 1, (ms - offset_ms).max(0)));
                        i = close + 1;
                        continue;
                    }
                }
            }
            i += 1;
        }
    }

    if tags.is_empty() {
        return LyricLine {
            start_ms,
            end_ms,
            text: collapse_spaces(body),
            voice: "lead".to_string(),
            background_text: None,
            words: Vec::new(),
        };
    }

    let mut words = Vec::with_capacity(tags.len() + 1);
    let mut full_text = String::with_capacity(body.len());
    let lead = &body[..tags[0].0];
    if !lead.is_empty() {
        full_text.push_str(lead);
        words.push(LyricWord {
            text: lead.to_string(),
            start_ms,
            end_ms: tags[0].2.max(start_ms),
        });
    }
    for idx in 0..tags.len() {
        let (_, tag_end, w_start) = tags[idx];
        let (text_end, w_end) = if idx + 1 < tags.len() {
            (tags[idx + 1].0, tags[idx + 1].2)
        } else {
            (body.len(), end_ms)
        };
        let seg = &body[tag_end..text_end];
        if !seg.is_empty() {
            full_text.push_str(seg);
            words.push(LyricWord {
                text: seg.to_string(),
                start_ms: w_start,
                end_ms: w_end.max(w_start),
            });
        }
    }

    LyricLine {
        start_ms,
        end_ms,
        text: collapse_spaces(&full_text),
        voice: "lead".to_string(),
        background_text: None,
        words,
    }
}

/// Linear-time W3C / Apple Music TTML timed-text parser supporting `<p>`, `<span begin/end>`,
/// duet alignment (`ttm:agent`), background vocals (`ttm:role="x-bg"`), and XML entity decoding.
pub fn parse_ttml(xml: &str) -> Vec<LyricLine> {
    let mut lines: Vec<LyricLine> = Vec::new();
    let mut lead_agent: Option<&str> = None;
    let mut pos = 0usize;
    let (mut span_buf, mut main_buf, mut bg_buf) = (String::new(), String::new(), String::new());

    while let Some((attrs, body)) = next_tag_block(xml, b"<p", b"</p>", &mut pos) {
        let p_begin = extract_attr(attrs, b"begin").and_then(parse_ttml_timestamp_ms);
        let p_end = extract_attr(attrs, b"end").and_then(parse_ttml_timestamp_ms);
        let agent = extract_attr(attrs, b"ttm:agent").map(str::trim).filter(|s| !s.is_empty());
        if let Some(a) = agent {
            if lead_agent.is_none() {
                lead_agent = Some(a);
            }
        }
        let is_bg_p = extract_attr(attrs, b"ttm:role").is_some_and(|r| r.eq_ignore_ascii_case("x-bg"));
        let voice = if is_bg_p {
            "background"
        } else if let (Some(a), Some(lead)) = (agent, lead_agent) {
            if a != lead { "opposite" } else { "lead" }
        } else {
            "lead"
        };

        let mut words: Vec<LyricWord> = Vec::new();
        main_buf.clear();
        bg_buf.clear();
        let mut has_main_span = false;
        let mut s_pos = 0usize;

        while let Some((s_attrs, s_body)) = next_tag_block(body, b"<span", b"</span>", &mut s_pos) {
            span_buf.clear();
            push_strip_and_decode_xml(s_body, &mut span_buf);
            let span_text = span_buf.trim();
            if span_text.is_empty() {
                continue;
            }
            if extract_attr(s_attrs, b"ttm:role").is_some_and(|r| r.eq_ignore_ascii_case("x-bg")) {
                let cleaned = span_text.trim_matches(|c| c == '(' || c == ')').trim();
                if !cleaned.is_empty() {
                    if !bg_buf.is_empty() {
                        bg_buf.push(' ');
                    }
                    bg_buf.push_str(cleaned);
                }
            } else {
                if let Some(w_start) = extract_attr(s_attrs, b"begin").and_then(parse_ttml_timestamp_ms) {
                    let w_end = extract_attr(s_attrs, b"end")
                        .and_then(parse_ttml_timestamp_ms)
                        .map_or(w_start + 250, |e| e.max(w_start));
                    words.push(LyricWord {
                        text: span_text.to_string(),
                        start_ms: w_start,
                        end_ms: w_end,
                    });
                }
                if has_main_span {
                    main_buf.push(' ');
                }
                main_buf.push_str(span_text);
                has_main_span = true;
            }
        }

        let main_text = if has_main_span {
            collapse_spaces(&main_buf)
        } else {
            span_buf.clear();
            push_strip_and_decode_xml(body, &mut span_buf);
            collapse_spaces(&span_buf)
        };
        let bg_text = if bg_buf.is_empty() { None } else { Some(collapse_spaces(&bg_buf)) };

        if main_text.is_empty() && bg_text.is_none() {
            continue;
        }
        let Some(start_ms) = p_begin.or_else(|| words.first().map(|w| w.start_ms)) else {
            continue;
        };
        let end_ms = p_end
            .or_else(|| words.last().map(|w| w.end_ms))
            .unwrap_or(start_ms + 3_000)
            .max(start_ms);

        let (final_text, final_voice, final_bg) = if main_text.is_empty() {
            (bg_text.unwrap_or_default(), "background".to_string(), None)
        } else {
            (main_text, voice.to_string(), bg_text)
        };

        lines.push(LyricLine {
            start_ms,
            end_ms,
            text: final_text,
            voice: final_voice,
            background_text: final_bg,
            words,
        });
    }

    lines.sort_by_key(|l| l.start_ms);
    lines
}

/// O(log N) binary search for the last line whose `start_ms <= position_ms`.
/// Returns `-1` when `starts_ms` is empty or `position_ms < starts_ms[0]`.
#[inline]
pub fn find_active_line_index(starts_ms: &[i64], position_ms: i64) -> i32 {
    starts_ms.partition_point(|&t| t <= position_ms) as i32 - 1
}

#[inline]
fn find_ci(haystack: &[u8], needle_lower: &[u8]) -> Option<usize> {
    if needle_lower.is_empty() || haystack.len() < needle_lower.len() {
        return None;
    }
    let first = needle_lower[0];
    let n = needle_lower.len();
    for i in 0..=haystack.len() - n {
        if haystack[i].eq_ignore_ascii_case(&first) && haystack[i..i + n].eq_ignore_ascii_case(needle_lower) {
            return Some(i);
        }
    }
    None
}

fn next_tag_block<'a>(
    src: &'a str,
    open_lower: &[u8],
    close_lower: &[u8],
    pos: &mut usize,
) -> Option<(&'a str, &'a str)> {
    let bytes = src.as_bytes();
    while let Some(rel) = find_ci(&bytes[*pos..], open_lower) {
        let after = *pos + rel + open_lower.len();
        if after < bytes.len() && bytes[after] != b'>' && !bytes[after].is_ascii_whitespace() {
            *pos = after;
            continue;
        }
        let rel_gt = bytes[after..].iter().position(|&b| b == b'>')?;
        let attrs = &src[after..after + rel_gt];
        let body_start = after + rel_gt + 1;
        let rel_close = find_ci(&bytes[body_start..], close_lower)?;
        let body = &src[body_start..body_start + rel_close];
        *pos = body_start + rel_close + close_lower.len();
        return Some((attrs, body));
    }
    None
}

#[inline]
fn trim_ascii_bytes(mut b: &[u8]) -> &[u8] {
    while let Some((&first, rest)) = b.split_first() {
        if !first.is_ascii_whitespace() { break; }
        b = rest;
    }
    while let Some((&last, rest)) = b.split_last() {
        if !last.is_ascii_whitespace() { break; }
        b = rest;
    }
    b
}

#[inline]
fn parse_uint_digits(b: &[u8], max_len: usize) -> Option<i64> {
    if b.is_empty() || b.len() > max_len {
        return None;
    }
    let mut acc = 0i64;
    for &d in b {
        if !d.is_ascii_digit() {
            return None;
        }
        acc = acc * 10 + (d - b'0') as i64;
    }
    Some(acc)
}

fn parse_offset_tag(trimmed: &[u8]) -> Option<i64> {
    if trimmed.len() < 2 || trimmed[0] != b'[' || trimmed[trimmed.len() - 1] != b']' {
        return None;
    }
    let inner = &trimmed[1..trimmed.len() - 1];
    let colon = inner.iter().position(|&b| b == b':')?;
    if !trim_ascii_bytes(&inner[..colon]).eq_ignore_ascii_case(b"offset") {
        return None;
    }
    std::str::from_utf8(trim_ascii_bytes(&inner[colon + 1..])).ok()?.parse::<i64>().ok()
}

fn parse_lrc_clock_ms(b: &[u8]) -> Option<i64> {
    let colon = b.iter().position(|&c| c == b':')?;
    let mins = parse_uint_digits(&b[..colon], 3)?;
    let rest = &b[colon + 1..];
    let (sec_b, frac_b) = match rest.iter().position(|&c| c == b'.' || c == b':') {
        Some(idx) => (&rest[..idx], Some(&rest[idx + 1..])),
        None => (rest, None),
    };
    let secs = parse_uint_digits(sec_b, 2)?;
    let millis = match frac_b {
        None => 0,
        Some(f) => {
            let raw = parse_uint_digits(f, 3)?;
            match f.len() { 1 => raw * 100, 2 => raw * 10, _ => raw }
        }
    };
    Some(mins * 60_000 + secs * 1_000 + millis)
}

#[inline]
fn parse_secs_ms(raw: &str) -> Option<i64> {
    let b = raw.as_bytes();
    if !b.is_empty() && b.iter().all(|&c| c.is_ascii_digit() || c == b'.') {
        if let Some(dot) = b.iter().position(|&c| c == b'.') {
            let (int_b, frac_b) = (&b[..dot], &b[dot + 1..]);
            if !int_b.is_empty() && int_b.len() <= 7 && frac_b.len() <= 6 && !frac_b.contains(&b'.') {
                if let Some(whole) = parse_uint_digits(int_b, 7) {
                    let mut ms = whole * 1_000;
                    for (idx, &d) in frac_b.iter().take(3).enumerate() {
                        ms += ((d - b'0') as i64) * [100, 10, 1][idx];
                    }
                    if frac_b.get(3).is_some_and(|&d| d >= b'5') {
                        ms += 1;
                    }
                    return Some(ms);
                }
            }
        } else if let Some(whole) = parse_uint_digits(b, 7) {
            return Some(whole * 1_000);
        }
    }
    let secs: f64 = raw.parse().ok()?;
    Some(((secs * 1_000.0).round() as i64).max(0))
}

pub fn parse_ttml_timestamp_ms(raw: &str) -> Option<i64> {
    let text = raw.trim();
    if text.is_empty() {
        return None;
    }
    let b = text.as_bytes();
    if b.len() > 2 && b[b.len() - 2..].eq_ignore_ascii_case(b"ms") {
        let v: f64 = text[..text.len() - 2].trim().parse().ok()?;
        return Some((v.round() as i64).max(0));
    }
    if b.len() > 1 && b[b.len() - 1].eq_ignore_ascii_case(&b's') {
        return parse_secs_ms(text[..text.len() - 1].trim());
    }
    let mut parts = text.split(':');
    let (p0, p1, p2) = (parts.next()?, parts.next(), parts.next());
    if parts.next().is_some() {
        return None;
    }
    match (p1, p2) {
        (None, None) => parse_secs_ms(p0),
        (Some(s), None) => {
            let mins = p0.parse::<i64>().ok()?;
            Some((mins * 60_000 + parse_secs_ms(s)?).max(0))
        }
        (Some(m), Some(s)) => {
            let hrs = p0.parse::<i64>().ok()?;
            let mins = m.parse::<i64>().ok()?;
            Some((hrs * 3_600_000 + mins * 60_000 + parse_secs_ms(s)?).max(0))
        }
        (None, Some(_)) => None,
    }
}

fn extract_attr<'a>(attrs: &'a str, target: &[u8]) -> Option<&'a str> {
    let bytes = attrs.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        let key_start = i;
        while i < bytes.len() && bytes[i] != b'=' && !bytes[i].is_ascii_whitespace() { i += 1; }
        let key = &bytes[key_start..i];
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        if i >= bytes.len() || bytes[i] != b'=' {
            while i < bytes.len() && !bytes[i].is_ascii_whitespace() { i += 1; }
            continue;
        }
        i += 1;
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        if i >= bytes.len() { break; }
        let quote = bytes[i];
        if quote == b'"' || quote == b'\'' {
            i += 1;
            let val_start = i;
            while i < bytes.len() && bytes[i] != quote { i += 1; }
            let val = &attrs[val_start..i];
            if i < bytes.len() { i += 1; }
            if key.eq_ignore_ascii_case(target) {
                return Some(val);
            }
        }
    }
    None
}

fn push_strip_and_decode_xml(raw: &str, out: &mut String) {
    let bytes = raw.as_bytes();
    let (mut i, mut in_tag) = (0usize, false);
    while i < bytes.len() {
        if in_tag {
            if let Some(rel) = bytes[i..].iter().position(|&b| b == b'>') {
                in_tag = false;
                i += rel + 1;
            } else {
                break;
            }
        } else {
            let start = i;
            while i < bytes.len() && bytes[i] != b'<' && bytes[i] != b'&' {
                i += 1;
            }
            if i > start {
                out.push_str(&raw[start..i]);
            }
            if i >= bytes.len() {
                break;
            }
            if bytes[i] == b'<' {
                in_tag = true;
                i += 1;
            } else {
                let tail = &bytes[i..];
                let (ch, skip) = if tail.starts_with(b"&amp;") { ('&', 5) }
                    else if tail.starts_with(b"&apos;") { ('\'', 6) }
                    else if tail.starts_with(b"&#39;") { ('\'', 5) }
                    else if tail.starts_with(b"&quot;") { ('"', 6) }
                    else if tail.starts_with(b"&lt;") { ('<', 4) }
                    else if tail.starts_with(b"&gt;") { ('>', 4) }
                    else { ('&', 1) };
                out.push(ch);
                i += skip;
            }
        }
    }
}

fn collapse_spaces(s: &str) -> String {
    if s.is_ascii()
        && !s.starts_with(' ')
        && !s.ends_with(' ')
        && !s.contains("  ")
        && s.as_bytes().iter().all(|&b| b >= 0x20 && b != 0x7F)
    {
        return s.to_owned();
    }
    let mut out = String::with_capacity(s.len());
    let mut prev_ws = true;
    for ch in s.chars() {
        if ch.is_whitespace() {
            if !prev_ws {
                out.push(' ');
                prev_ws = true;
            }
        } else {
            out.push(ch);
            prev_ws = false;
        }
    }
    if out.ends_with(' ') {
        out.pop();
    }
    out
}
