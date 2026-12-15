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
    let mut raw_entries: Vec<(i64, String)> = Vec::new();

    // First pass: check for [offset:...] anywhere (matches LrcParser.kt)
    for line in raw_text.lines() {
        let trimmed = line.trim();
        if let Some(off) = parse_offset_tag(trimmed) {
            offset_ms = off;
            break;
        }
    }

    for line in raw_text.lines() {
        let trimmed = line.trim();
        if trimmed.is_empty() {
            continue;
        }
        if parse_offset_tag(trimmed).is_some() {
            continue;
        }
        let mut stamps: Vec<i64> = Vec::new();
        let mut rest = trimmed;
        while rest.starts_with('[') {
            if let Some(close) = rest.find(']') {
                let inside = &rest[1..close];
                if let Some(ms) = parse_lrc_clock_ms(inside) {
                    stamps.push((ms - offset_ms).max(0));
                    rest = &rest[close + 1..];
                    continue;
                }
            }
            break;
        }
        if stamps.is_empty() {
            continue;
        }
        let body = rest.trim();
        if body.is_empty() {
            continue;
        }
        for ts in stamps {
            raw_entries.push((ts, body.to_string()));
        }
    }

    if raw_entries.is_empty() {
        return Vec::new();
    }

    raw_entries.sort_by_key(|(ts, _)| *ts);
    let len = raw_entries.len();
    let mut out = Vec::with_capacity(len);
    for i in 0..len {
        let (start_ms, ref body) = raw_entries[i];
        let next_start = if i + 1 < len {
            raw_entries[i + 1].0
        } else {
            track_duration_ms.unwrap_or(start_ms + LAST_LINE_FALLBACK_MS)
        };
        let end_ms = next_start.max(start_ms);
        out.push(build_lrc_line(start_ms, end_ms, body, offset_ms));
    }
    out
}

fn build_lrc_line(start_ms: i64, end_ms: i64, body: &str, offset_ms: i64) -> LyricLine {
    let bytes = body.as_bytes();
    let mut tags: Vec<(usize, usize, i64)> = Vec::new();
    let mut i = 0;
    while i < bytes.len() {
        if bytes[i] == b'<' {
            if let Some(rel_close) = body[i + 1..].find('>') {
                let close = i + 1 + rel_close;
                let inside = &body[i + 1..close];
                if let Some(ms) = parse_lrc_clock_ms(inside) {
                    tags.push((i, close + 1, (ms - offset_ms).max(0)));
                    i = close + 1;
                    continue;
                }
            }
        }
        i += 1;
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

    let mut words: Vec<LyricWord> = Vec::with_capacity(tags.len() + 1);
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
        let text_end = if idx + 1 < tags.len() {
            tags[idx + 1].0
        } else {
            body.len()
        };
        let seg = &body[tag_end..text_end];
        if !seg.is_empty() {
            let w_end = if idx + 1 < tags.len() {
                tags[idx + 1].2
            } else {
                end_ms
            };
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
    let lower = xml.to_ascii_lowercase();
    if !lower.contains("<p") {
        return Vec::new();
    }

    let mut lines: Vec<LyricLine> = Vec::new();
    let mut lead_agent: Option<String> = None;
    let mut pos = 0usize;

    while let Some(rel_p) = lower[pos..].find("<p") {
        let p_start = pos + rel_p;
        let after_tag = p_start + 2;
        if after_tag < lower.len() {
            let next_ch = lower.as_bytes()[after_tag];
            if next_ch != b'>' && !next_ch.is_ascii_whitespace() {
                pos = after_tag;
                continue;
            }
        }
        let Some(rel_gt) = xml[after_tag..].find('>') else {
            break;
        };
        let attrs_str = &xml[after_tag..after_tag + rel_gt];
        let body_start = after_tag + rel_gt + 1;
        let Some(rel_close) = lower[body_start..].find("</p>") else {
            break;
        };
        let body = &xml[body_start..body_start + rel_close];
        pos = body_start + rel_close + 4;

        let p_begin = extract_attr(attrs_str, "begin").and_then(parse_ttml_timestamp_ms);
        let p_end = extract_attr(attrs_str, "end").and_then(parse_ttml_timestamp_ms);
        let agent = extract_attr(attrs_str, "ttm:agent")
            .map(str::trim)
            .filter(|s| !s.is_empty());
        if let Some(a) = agent {
            if lead_agent.is_none() {
                lead_agent = Some(a.to_string());
            }
        }
        let is_bg_p = extract_attr(attrs_str, "ttm:role")
            .is_some_and(|r| r.eq_ignore_ascii_case("x-bg"));
        let voice = if is_bg_p {
            "background"
        } else if let (Some(a), Some(ref lead)) = (agent, &lead_agent) {
            if a != lead { "opposite" } else { "lead" }
        } else {
            "lead"
        };

        let mut words: Vec<LyricWord> = Vec::new();
        let mut main_parts: Vec<String> = Vec::new();
        let mut bg_parts: Vec<String> = Vec::new();

        let body_lower = body.to_ascii_lowercase();
        let mut s_pos = 0usize;
        while let Some(rel_s) = body_lower[s_pos..].find("<span") {
            let sp_start = s_pos + rel_s;
            let after_s = sp_start + 5;
            if after_s < body_lower.len() {
                let nc = body_lower.as_bytes()[after_s];
                if nc != b'>' && !nc.is_ascii_whitespace() {
                    s_pos = after_s;
                    continue;
                }
            }
            let Some(rel_sgt) = body[after_s..].find('>') else {
                break;
            };
            let s_attrs = &body[after_s..after_s + rel_sgt];
            let s_body_start = after_s + rel_sgt + 1;
            let Some(rel_sclose) = body_lower[s_body_start..].find("</span>") else {
                break;
            };
            let s_body = &body[s_body_start..s_body_start + rel_sclose];
            s_pos = s_body_start + rel_sclose + 7;

            let span_text = decode_xml_entities(&strip_xml_tags(s_body)).trim().to_string();
            if span_text.is_empty() {
                continue;
            }
            let is_bg = extract_attr(s_attrs, "ttm:role")
                .is_some_and(|r| r.eq_ignore_ascii_case("x-bg"));
            if is_bg {
                let cleaned = span_text.trim_matches(|c| c == '(' || c == ')').trim();
                if !cleaned.is_empty() {
                    bg_parts.push(cleaned.to_string());
                }
            } else {
                if let Some(w_start) = extract_attr(s_attrs, "begin").and_then(parse_ttml_timestamp_ms) {
                    let w_end = extract_attr(s_attrs, "end")
                        .and_then(parse_ttml_timestamp_ms)
                        .map(|e| e.max(w_start))
                        .unwrap_or(w_start + 250);
                    words.push(LyricWord {
                        text: span_text.clone(),
                        start_ms: w_start,
                        end_ms: w_end,
                    });
                }
                main_parts.push(span_text);
            }
        }

        let main_text = if !main_parts.is_empty() {
            collapse_spaces(&main_parts.join(" "))
        } else {
            collapse_spaces(&decode_xml_entities(&strip_xml_tags(body)))
        };
        let bg_text = if bg_parts.is_empty() {
            None
        } else {
            Some(collapse_spaces(&bg_parts.join(" ")))
        };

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
    if starts_ms.is_empty() {
        return -1;
    }
    let mut lo: usize = 0;
    let mut hi: usize = starts_ms.len();
    while lo < hi {
        let mid = lo + ((hi - lo) >> 1);
        if starts_ms[mid] <= position_ms {
            lo = mid + 1;
        } else {
            hi = mid;
        }
    }
    if lo == 0 {
        -1
    } else {
        (lo - 1) as i32
    }
}

fn parse_offset_tag(trimmed: &str) -> Option<i64> {
    if !trimmed.starts_with('[') || !trimmed.ends_with(']') {
        return None;
    }
    let inner = &trimmed[1..trimmed.len() - 1];
    let (k, v) = inner.split_once(':')?;
    if k.trim().eq_ignore_ascii_case("offset") {
        v.trim().parse::<i64>().ok()
    } else {
        None
    }
}

fn parse_lrc_clock_ms(s: &str) -> Option<i64> {
    let (min_str, rest) = s.split_once(':')?;
    if min_str.is_empty() || min_str.len() > 3 || !min_str.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    let (sec_str, frac_str) = match rest.find(['.', ':']) {
        Some(idx) => (&rest[..idx], Some(&rest[idx + 1..])),
        None => (rest, None),
    };
    if sec_str.is_empty() || sec_str.len() > 2 || !sec_str.bytes().all(|b| b.is_ascii_digit()) {
        return None;
    }
    let mins = min_str.parse::<i64>().ok()?;
    let secs = sec_str.parse::<i64>().ok()?;
    let millis = match frac_str {
        None => 0i64,
        Some(f) => {
            if f.is_empty() || f.len() > 3 || !f.bytes().all(|b| b.is_ascii_digit()) {
                return None;
            }
            let raw = f.parse::<i64>().ok()?;
            match f.len() {
                1 => raw * 100,
                2 => raw * 10,
                _ => raw,
            }
        }
    };
    Some(mins * 60_000 + secs * 1_000 + millis)
}

pub fn parse_ttml_timestamp_ms(raw: &str) -> Option<i64> {
    let text = raw.trim();
    if text.is_empty() {
        return None;
    }
    if text.len() > 2 && text[text.len() - 2..].eq_ignore_ascii_case("ms") {
        let v: f64 = text[..text.len() - 2].trim().parse().ok()?;
        return Some((v.round() as i64).max(0));
    }
    if text.len() > 1 && text.as_bytes()[text.len() - 1].eq_ignore_ascii_case(&b's') {
        let v: f64 = text[..text.len() - 1].trim().parse().ok()?;
        return Some(((v * 1_000.0).round() as i64).max(0));
    }
    let mut parts = text.split(':');
    let p0 = parts.next()?;
    let p1 = parts.next();
    let p2 = parts.next();
    if parts.next().is_some() {
        return None;
    }
    match (p1, p2) {
        (None, None) => {
            let secs: f64 = p0.parse().ok()?;
            Some(((secs * 1_000.0).round() as i64).max(0))
        }
        (Some(s), None) => {
            let mins: i64 = p0.parse().ok()?;
            let secs: f64 = s.parse().ok()?;
            Some((((mins as f64 * 60.0 + secs) * 1_000.0).round() as i64).max(0))
        }
        (Some(m), Some(s)) => {
            let hrs: i64 = p0.parse().ok()?;
            let mins: i64 = m.parse().ok()?;
            let secs: f64 = s.parse().ok()?;
            Some((((hrs as f64 * 3_600.0 + mins as f64 * 60.0 + secs) * 1_000.0).round() as i64).max(0))
        }
        (None, Some(_)) => None,
    }
}

fn extract_attr<'a>(attrs: &'a str, target: &str) -> Option<&'a str> {
    let bytes = attrs.as_bytes();
    let mut i = 0;
    while i < bytes.len() {
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        let key_start = i;
        while i < bytes.len() && bytes[i] != b'=' && !bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        let key = &attrs[key_start..i];
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i >= bytes.len() || bytes[i] != b'=' {
            while i < bytes.len() && !bytes[i].is_ascii_whitespace() {
                i += 1;
            }
            continue;
        }
        i += 1;
        while i < bytes.len() && bytes[i].is_ascii_whitespace() {
            i += 1;
        }
        if i >= bytes.len() {
            break;
        }
        let quote = bytes[i];
        if quote == b'"' || quote == b'\'' {
            i += 1;
            let val_start = i;
            while i < bytes.len() && bytes[i] != quote {
                i += 1;
            }
            let val = &attrs[val_start..i];
            if i < bytes.len() {
                i += 1;
            }
            if key.eq_ignore_ascii_case(target) {
                return Some(val);
            }
        }
    }
    None
}

fn strip_xml_tags(s: &str) -> String {
    let mut out = String::with_capacity(s.len());
    let mut in_tag = false;
    for ch in s.chars() {
        match ch {
            '<' => in_tag = true,
            '>' => in_tag = false,
            _ if !in_tag => out.push(ch),
            _ => {}
        }
    }
    out
}

fn decode_xml_entities(s: &str) -> String {
    if !s.contains('&') {
        return s.to_string();
    }
    s.replace("&amp;", "&")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&quot;", "\"")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
}

fn collapse_spaces(s: &str) -> String {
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
