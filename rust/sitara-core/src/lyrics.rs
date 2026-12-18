#[derive(Clone, Debug, PartialEq)]
pub struct LyricWord {
    pub text: String,
    pub start_ms: i64,
    pub end_ms: i64,
}

#[derive(Clone, Debug, PartialEq)]
pub struct LyricLine {
    pub start_ms: i64,
    pub end_ms: i64,
    pub text: String,
    pub voice: &'static str,
    pub background_text: Option<String>,
    pub words: Vec<LyricWord>,
}

const LAST_LINE_FALLBACK_MS: i64 = 4_000;

fn parse_lrc_entries(raw_text: &str) -> (i64, Vec<(i64, &str)>) {
    let mut offset_ms = 0i64;
    let mut seen_offset = false;
    let mut raw_entries: Vec<(i64, &str)> = Vec::new();
    let mut stamps: Vec<i64> = Vec::new();
    for line in raw_text.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }
        if let Some(off) = parse_offset_tag(trimmed.as_bytes()) {
            if !seen_offset {
                offset_ms = off;
                seen_offset = true;
            }
            continue;
        }
        stamps.clear();
        let mut rest = trimmed;
        while let Some(after_open) = rest.strip_prefix('[') {
            if let Some(close) = after_open.find(']') {
                if let Some(ms) = parse_lrc_clock_ms(&after_open.as_bytes()[..close]) {
                    stamps.push(ms);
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
    if offset_ms != 0 {
        for (ts, _) in &mut raw_entries {
            *ts = (*ts - offset_ms).max(0);
        }
    }
    raw_entries.sort_by_key(|&(ts, _)| ts);
    (offset_ms, raw_entries)
}

pub fn parse_lrc(raw_text: &str, track_duration_ms: Option<i64>) -> Vec<LyricLine> {
    let (offset_ms, raw_entries) = parse_lrc_entries(raw_text);
    let len = raw_entries.len();
    let mut out = Vec::with_capacity(len);
    for i in 0..len {
        let (start_ms, body) = raw_entries[i];
        let next_start = if i + 1 < len { raw_entries[i + 1].0 } else { track_duration_ms.unwrap_or(start_ms + LAST_LINE_FALLBACK_MS) };
        out.push(build_lrc_line(start_ms, next_start.max(start_ms), body, offset_ms));
    }
    out
}

pub fn parse_lrc_packed(raw_text: &str, track_duration_ms: Option<i64>) -> String {
    let (_, raw_entries) = parse_lrc_entries(raw_text);
    let len = raw_entries.len();
    if len == 0 {
        return String::new();
    }
    let mut out = String::with_capacity(len * 48);
    let mut tmp = String::new();
    for i in 0..len {
        let (start_ms, body) = raw_entries[i];
        let end_ms = (if i + 1 < len { raw_entries[i + 1].0 } else { track_duration_ms.unwrap_or(start_ms + LAST_LINE_FALLBACK_MS) }).max(start_ms);
        if i > 0 { out.push('\n'); }
        push_i64_str(&mut out, start_ms);
        out.push('\t');
        push_i64_str(&mut out, end_ms);
        out.push_str("\tlead\t");
        tmp.clear();
        strip_lrc_word_tags(body, &mut tmp);
        push_clean_collapsed(&tmp, &mut out);
    }
    out
}

fn strip_lrc_word_tags(body: &str, out: &mut String) {
    let bytes = body.as_bytes();
    if !bytes.contains(&b'<') {
        out.push_str(body);
        return;
    }
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'<' {
            if let Some(rel) = bytes[i + 1..].iter().position(|&b| b == b'>') {
                let close = i + 1 + rel;
                if parse_lrc_clock_ms(&bytes[i + 1..close]).is_some() {
                    i = close + 1;
                    continue;
                }
            }
        }
        let next = bytes[i + 1..].iter().position(|&b| b == b'<').map_or(bytes.len(), |r| i + 1 + r);
        out.push_str(&body[i..next]);
        i = next;
    }
}

fn build_lrc_line(start_ms: i64, end_ms: i64, body: &str, offset_ms: i64) -> LyricLine {
    let bytes = body.as_bytes();
    let mut tags: Vec<(usize, usize, i64)> = Vec::new();
    let mut i = 0;
    while i < bytes.len() {
        let Some(rel_lt) = bytes[i..].iter().position(|&b| b == b'<') else { break };
        i += rel_lt;
        if let Some(rel) = bytes[i + 1..].iter().position(|&b| b == b'>') {
            let close = i + 1 + rel;
            if let Some(ms) = parse_lrc_clock_ms(&bytes[i + 1..close]) {
                tags.push((i, close + 1, (ms - offset_ms).max(0)));
                i = close + 1;
                continue;
            }
        }
        i += 1;
    }
    if tags.is_empty() {
        return LyricLine { start_ms, end_ms, text: collapse_spaces(body), voice: "lead", background_text: None, words: Vec::new() };
    }
    let mut words = Vec::with_capacity(tags.len() + 1);
    let mut full_text = String::with_capacity(body.len());
    let lead = &body[..tags[0].0];
    if !lead.is_empty() {
        full_text.push_str(lead);
        words.push(LyricWord { text: lead.to_string(), start_ms, end_ms: tags[0].2.max(start_ms) });
    }
    for idx in 0..tags.len() {
        let (_, tag_end, w_start) = tags[idx];
        let (text_end, w_end) = if idx + 1 < tags.len() { (tags[idx + 1].0, tags[idx + 1].2) } else { (body.len(), end_ms) };
        let seg = &body[tag_end..text_end];
        if !seg.is_empty() {
            full_text.push_str(seg);
            words.push(LyricWord { text: seg.to_string(), start_ms: w_start, end_ms: w_end.max(w_start) });
        }
    }
    LyricLine { start_ms, end_ms, text: collapse_spaces(&full_text), voice: "lead", background_text: None, words }
}

pub fn parse_ttml(xml: &str) -> Vec<LyricLine> {
    parse_ttml_inner(xml, true)
}

pub fn parse_ttml_packed(xml: &str) -> String {
    let lines = parse_ttml_inner(xml, false);
    if lines.is_empty() {
        return String::new();
    }
    let mut out = String::with_capacity(lines.len() * 48);
    for (i, l) in lines.iter().enumerate() {
        if i > 0 { out.push('\n'); }
        push_i64_str(&mut out, l.start_ms);
        out.push('\t');
        push_i64_str(&mut out, l.end_ms);
        out.push('\t');
        out.push_str(l.voice);
        out.push('\t');
        for ch in l.text.chars() {
            out.push(if matches!(ch, '\t' | '\n' | '\r') { ' ' } else { ch });
        }
    }
    out
}

fn parse_ttml_inner(xml: &str, collect_words: bool) -> Vec<LyricLine> {
    let mut lines: Vec<LyricLine> = Vec::new();
    let mut lead_agent: Option<&str> = None;
    let mut pos = 0usize;
    let (mut span_buf, mut main_buf, mut bg_buf) = (String::new(), String::new(), String::new());

    while let Some((attrs, body)) = next_tag_block(xml, b"<p", b"</p>", &mut pos) {
        let p_begin = extract_attr(attrs, b"begin").and_then(parse_ttml_timestamp_ms);
        let p_end = extract_attr(attrs, b"end").and_then(parse_ttml_timestamp_ms);
        let agent = extract_attr(attrs, b"ttm:agent").map(str::trim).filter(|s| !s.is_empty());
        if let Some(a) = agent {
            lead_agent.get_or_insert(a);
        }
        let voice = if extract_attr(attrs, b"ttm:role").is_some_and(|r| r.eq_ignore_ascii_case("x-bg")) {
            "background"
        } else if let (Some(a), Some(lead)) = (agent, lead_agent) {
            if a != lead { "opposite" } else { "lead" }
        } else {
            "lead"
        };

        let mut words: Vec<LyricWord> = Vec::new();
        main_buf.clear();
        bg_buf.clear();
        let (mut has_main_span, mut first_w_start, mut last_w_end, mut s_pos) = (false, None, None, 0usize);

        while let Some((s_attrs, s_body)) = next_tag_block(body, b"<span", b"</span>", &mut s_pos) {
            span_buf.clear();
            push_strip_and_decode_xml(s_body, &mut span_buf);
            let span_text = span_buf.trim();
            if span_text.is_empty() { continue; }
            if extract_attr(s_attrs, b"ttm:role").is_some_and(|r| r.eq_ignore_ascii_case("x-bg")) {
                let cleaned = span_text.trim_matches(|c| c == '(' || c == ')').trim();
                if !cleaned.is_empty() {
                    if !bg_buf.is_empty() { bg_buf.push(' '); }
                    bg_buf.push_str(cleaned);
                }
            } else {
                if let Some(w_start) = extract_attr(s_attrs, b"begin").and_then(parse_ttml_timestamp_ms) {
                    let w_end = extract_attr(s_attrs, b"end").and_then(parse_ttml_timestamp_ms).map_or(w_start + 250, |e| e.max(w_start));
                    first_w_start.get_or_insert(w_start);
                    last_w_end = Some(w_end);
                    if collect_words {
                        words.push(LyricWord { text: span_text.to_string(), start_ms: w_start, end_ms: w_end });
                    }
                }
                if has_main_span { main_buf.push(' '); }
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
        let bg_text = if collect_words && !bg_buf.is_empty() { Some(collapse_spaces(&bg_buf)) } else { None };
        if main_text.is_empty() && bg_text.is_none() { continue; }
        let Some(start_ms) = p_begin.or(first_w_start) else { continue };
        let end_ms = p_end.or(last_w_end).unwrap_or(start_ms + 3_000).max(start_ms);

        let (text, voice, background_text) = if main_text.is_empty() {
            (bg_text.unwrap_or_default(), "background", None)
        } else {
            (main_text, voice, bg_text)
        };
        lines.push(LyricLine { start_ms, end_ms, text, voice, background_text, words });
    }

    lines.sort_by_key(|l| l.start_ms);
    lines
}

#[inline]
pub fn find_active_line_index(starts_ms: &[i64], position_ms: i64) -> i32 {
    starts_ms.partition_point(|&t| t <= position_ms) as i32 - 1
}

#[inline]
fn find_tag_ci(haystack: &[u8], tag_lower: &[u8]) -> Option<usize> {
    let n = tag_lower.len();
    if n == 0 || haystack.len() < n {
        return None;
    }
    let mut off = 0usize;
    while off + n <= haystack.len() {
        let rel = haystack[off..].iter().position(|&b| b == b'<')?;
        let idx = off + rel;
        if idx + n <= haystack.len() && haystack[idx..idx + n].eq_ignore_ascii_case(tag_lower) {
            return Some(idx);
        }
        off = idx + 1;
    }
    None
}

fn next_tag_block<'a>(src: &'a str, open_lower: &[u8], close_lower: &[u8], pos: &mut usize) -> Option<(&'a str, &'a str)> {
    let bytes = src.as_bytes();
    while let Some(rel) = find_tag_ci(&bytes[*pos..], open_lower) {
        let after = *pos + rel + open_lower.len();
        if after < bytes.len() && bytes[after] != b'>' && !bytes[after].is_ascii_whitespace() {
            *pos = after;
            continue;
        }
        let rel_gt = bytes[after..].iter().position(|&b| b == b'>')?;
        let attrs = &src[after..after + rel_gt];
        let body_start = after + rel_gt + 1;
        let rel_close = find_tag_ci(&bytes[body_start..], close_lower)?;
        let body = &src[body_start..body_start + rel_close];
        *pos = body_start + rel_close + close_lower.len();
        return Some((attrs, body));
    }
    None
}

#[inline]
fn trim_ascii_bytes(mut b: &[u8]) -> &[u8] {
    while let Some((&f, r)) = b.split_first() { if !f.is_ascii_whitespace() { break; } b = r; }
    while let Some((&l, r)) = b.split_last() { if !l.is_ascii_whitespace() { break; } b = r; }
    b
}

#[inline]
fn parse_uint_digits(b: &[u8], max_len: usize) -> Option<i64> {
    if b.is_empty() || b.len() > max_len { return None; }
    let mut acc = 0i64;
    for &d in b { if !d.is_ascii_digit() { return None; } acc = acc * 10 + (d - b'0') as i64; }
    Some(acc)
}

fn parse_offset_tag(trimmed: &[u8]) -> Option<i64> {
    let inner = trimmed.strip_prefix(b"[")?.strip_suffix(b"]")?;
    let colon = inner.iter().position(|&b| b == b':')?;
    if !trim_ascii_bytes(&inner[..colon]).eq_ignore_ascii_case(b"offset") { return None; }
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
        Some(f) => parse_uint_digits(f, 3)? * match f.len() { 1 => 100, 2 => 10, _ => 1 },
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
                    if frac_b.get(3).is_some_and(|&d| d >= b'5') { ms += 1; }
                    return Some(ms);
                }
            }
        } else if let Some(whole) = parse_uint_digits(b, 7) {
            return Some(whole * 1_000);
        }
    }
    Some(((raw.parse::<f64>().ok()? * 1_000.0).round() as i64).max(0))
}

pub fn parse_ttml_timestamp_ms(raw: &str) -> Option<i64> {
    let text = raw.trim();
    if text.is_empty() { return None; }
    let b = text.as_bytes();
    if b.len() > 2 && b[b.len() - 2..].eq_ignore_ascii_case(b"ms") {
        return Some((text[..text.len() - 2].trim().parse::<f64>().ok()?.round() as i64).max(0));
    }
    if b.len() > 1 && b[b.len() - 1].eq_ignore_ascii_case(&b's') {
        return parse_secs_ms(text[..text.len() - 1].trim());
    }
    let mut parts = text.split(':');
    let (p0, p1, p2) = (parts.next()?, parts.next(), parts.next());
    if parts.next().is_some() { return None; }
    match (p1, p2) {
        (None, None) => parse_secs_ms(p0),
        (Some(s), None) => Some((p0.parse::<i64>().ok()? * 60_000 + parse_secs_ms(s)?).max(0)),
        (Some(m), Some(s)) => Some((p0.parse::<i64>().ok()? * 3_600_000 + m.parse::<i64>().ok()? * 60_000 + parse_secs_ms(s)?).max(0)),
        (None, Some(_)) => None,
    }
}

fn extract_attr<'a>(attrs: &'a str, target: &[u8]) -> Option<&'a str> {
    let (bytes, mut i) = (attrs.as_bytes(), 0);
    while i < bytes.len() {
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        let ks = i;
        while i < bytes.len() && bytes[i] != b'=' && !bytes[i].is_ascii_whitespace() { i += 1; }
        let key = &bytes[ks..i];
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        if i >= bytes.len() || bytes[i] != b'=' {
            while i < bytes.len() && !bytes[i].is_ascii_whitespace() { i += 1; }
            continue;
        }
        i += 1;
        while i < bytes.len() && bytes[i].is_ascii_whitespace() { i += 1; }
        if i >= bytes.len() { break; }
        let q = bytes[i];
        if q == b'"' || q == b'\'' {
            i += 1;
            let vs = i;
            while i < bytes.len() && bytes[i] != q { i += 1; }
            let val = &attrs[vs..i];
            if i < bytes.len() { i += 1; }
            if key.eq_ignore_ascii_case(target) { return Some(val); }
        }
    }
    None
}

fn push_strip_and_decode_xml(raw: &str, out: &mut String) {
    let (bytes, mut i, mut in_tag) = (raw.as_bytes(), 0usize, false);
    while i < bytes.len() {
        if in_tag {
            let Some(rel) = bytes[i..].iter().position(|&b| b == b'>') else { break };
            in_tag = false;
            i += rel + 1;
        } else {
            let start = i;
            while i < bytes.len() && bytes[i] != b'<' && bytes[i] != b'&' { i += 1; }
            if i > start { out.push_str(&raw[start..i]); }
            if i >= bytes.len() { break; }
            if bytes[i] == b'<' {
                in_tag = true;
                i += 1;
            } else {
                let t = &bytes[i..];
                let (ch, skip) = if t.starts_with(b"&amp;") { ('&', 5) }
                    else if t.starts_with(b"&apos;") { ('\'', 6) }
                    else if t.starts_with(b"&#39;") { ('\'', 5) }
                    else if t.starts_with(b"&quot;") { ('"', 6) }
                    else if t.starts_with(b"&lt;") { ('<', 4) }
                    else if t.starts_with(b"&gt;") { ('>', 4) }
                    else { ('&', 1) };
                out.push(ch);
                i += skip;
            }
        }
    }
}

#[inline]
fn push_i64_str(out: &mut String, v: i64) {
    let mut buf = [0u8; 21];
    let neg = v < 0;
    let mut n = v.unsigned_abs();
    let mut idx = buf.len();
    loop {
        idx -= 1;
        buf[idx] = b'0' + (n % 10) as u8;
        n /= 10;
        if n == 0 { break; }
    }
    if neg { idx -= 1; buf[idx] = b'-'; }
    out.push_str(unsafe { std::str::from_utf8_unchecked(&buf[idx..]) });
}

fn push_clean_collapsed(s: &str, out: &mut String) {
    let start = out.len();
    let mut prev_ws = true;
    for ch in s.chars() {
        if ch.is_whitespace() {
            if !prev_ws { out.push(' '); prev_ws = true; }
        } else {
            out.push(ch);
            prev_ws = false;
        }
    }
    if out.len() > start && out.ends_with(' ') { out.pop(); }
}

fn collapse_spaces(s: &str) -> String {
    if s.is_ascii() && !s.starts_with(' ') && !s.ends_with(' ') && !s.contains("  ") && s.bytes().all(|b| b >= 0x20 && b != 0x7F) {
        return s.to_owned();
    }
    let mut out = String::with_capacity(s.len());
    push_clean_collapsed(s, &mut out);
    out
}
