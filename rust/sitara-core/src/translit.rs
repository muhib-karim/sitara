/// Zero-copy-input 6-script offline transliterator for Bangla, Devanagari (Hindi),
/// Urdu/Perso-Arabic, Japanese Kana, Korean Hangul, and Cyrillic.

#[inline] fn is_bangla(c: char) -> bool { ('\u{0980}'..='\u{09FF}').contains(&c) }
#[inline] fn is_deva(c: char) -> bool { ('\u{0900}'..='\u{097F}').contains(&c) }
#[inline] fn is_arabic(c: char) -> bool { ('\u{0600}'..='\u{06FF}').contains(&c) }
#[inline] fn is_kana(c: char) -> bool { ('\u{3040}'..='\u{30FF}').contains(&c) }
#[inline] fn is_hangul(c: char) -> bool { ('\u{AC00}'..='\u{D7A3}').contains(&c) || ('\u{3131}'..='\u{3163}').contains(&c) }
#[inline] fn is_cyrillic(c: char) -> bool { ('\u{0400}'..='\u{04FF}').contains(&c) }

#[inline]
pub fn has_transliterable_script(input: &str) -> bool {
    if input.is_ascii() {
        return false;
    }
    input.chars().any(|c| is_bangla(c) || is_deva(c) || is_arabic(c) || is_kana(c) || is_hangul(c) || is_cyrillic(c))
}

#[inline]
pub fn is_rtl_text(input: &str) -> bool {
    if input.is_ascii() {
        return false;
    }
    input.chars().any(|c| ('\u{0590}'..='\u{05FF}').contains(&c) || ('\u{0600}'..='\u{06FF}').contains(&c))
}

#[inline]
fn next_at(s: &str, idx: usize) -> Option<(char, usize)> {
    let ch = s.get(idx..)?.chars().next()?;
    Some((ch, idx + ch.len_utf8()))
}

#[inline]
fn peek_at(s: &str, idx: usize) -> Option<char> {
    s.get(idx..)?.chars().next()
}

#[inline]
fn table_lookup(c: char, base: u32, tbl: &'static [&'static str]) -> Option<&'static str> {
    let idx = (c as u32).checked_sub(base)? as usize;
    tbl.get(idx).copied().filter(|s| !s.is_empty())
}

#[inline]
fn is_latin_vowel(c: char) -> bool {
    matches!(c, 'a' | 'e' | 'i' | 'o' | 'u')
}

/// Transliterates supported non-Latin scripts to Latin/Roman text.
/// Returns an empty `String` when `input` contains no transliterable script.
pub fn transliterate_text(input: &str) -> String {
    if input.is_empty() || input.is_ascii() || !has_transliterable_script(input) {
        return String::new();
    }
    let mut out = String::with_capacity(input.len() + input.len() / 2);
    let mut i = 0usize;
    while let Some((ch, next_i)) = next_at(input, i) {
        i = if is_bangla(ch) { indic_run(input, i, &mut out, true) }
            else if is_deva(ch) { indic_run(input, i, &mut out, false) }
            else if is_arabic(ch) { arabic_run(input, i, &mut out) }
            else if is_kana(ch) { kana_run(input, i, &mut out) }
            else if is_hangul(ch) { hangul_run(input, i, &mut out) }
            else if is_cyrillic(ch) { cyrillic_run(input, i, &mut out) }
            else { out.push(ch); next_i };
    }
    out
}

// --- Bangla & Devanagari unified syllabic tables + engine ---

const BN_VOWEL: [&str; 16] = ["o", "a", "i", "i", "u", "u", "ri", "", "", "", "e", "oi", "", "", "o", "ou"];
const BN_VSIGN: [&str; 15] = ["a", "i", "i", "u", "u", "ri", "ri", "", "", "e", "oi", "", "", "o", "ou"];
const BN_CONS: [&str; 37] = [
    "k", "kh", "g", "gh", "ng", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th",
    "d", "dh", "n", "", "p", "ph", "b", "bh", "m", "j", "r", "", "l", "", "", "", "sh", "sh", "s", "h",
];

const DV_VOWEL: [&str; 16] = ["a", "aa", "i", "i", "u", "u", "ri", "", "e", "e", "e", "ai", "o", "o", "o", "au"];
const DV_VSIGN: [&str; 15] = ["a", "i", "i", "u", "u", "ri", "ri", "e", "e", "e", "ai", "o", "o", "o", "au"];
const DV_CONS: [&str; 37] = [
    "k", "kh", "g", "gh", "ng", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th",
    "d", "dh", "n", "n", "p", "ph", "b", "bh", "m", "y", "r", "r", "l", "l", "l", "v", "sh", "sh", "s", "h",
];
const DV_CONS_EXT: [&str; 8] = ["q", "kh", "gh", "z", "r", "rh", "f", "y"];

#[inline]
fn bn_cons(c: char) -> Option<&'static str> {
    table_lookup(c, 0x0995, &BN_CONS).or(match c {
        '\u{09DC}' | '\u{09F0}' => Some("r"),
        '\u{09DD}' => Some("rh"),
        '\u{09DF}' => Some("y"),
        '\u{09F1}' => Some("w"),
        _ => None,
    })
}

#[inline]
fn deva_cons(c: char) -> Option<&'static str> {
    table_lookup(c, 0x0915, &DV_CONS).or_else(|| table_lookup(c, 0x0958, &DV_CONS_EXT))
}

#[inline]
fn is_indic_word(c: char, is_bn: bool) -> bool {
    if is_bn {
        is_bangla(c) && !('\u{09E6}'..='\u{09EF}').contains(&c) && c != '\u{09F7}' && c != '\u{09FB}'
    } else {
        is_deva(c) && !('\u{0964}'..='\u{096F}').contains(&c)
    }
}

fn drop_hindi_schwa(text: &str, pos: usize) -> bool {
    let Some((c1, mut a)) = next_at(text, pos) else { return false };
    if deva_cons(c1).is_none() {
        return false;
    }
    if let Some(('\u{093C}', after_n)) = next_at(text, a) {
        a = after_n;
    }
    let Some((ca, after_ca)) = next_at(text, a) else { return false };
    if ca == '\u{094D}' {
        return false;
    }
    if table_lookup(ca, 0x093E, &DV_VSIGN).is_some() {
        return true;
    }
    if deva_cons(ca).is_some() {
        let mut b = after_ca;
        if let Some(('\u{093C}', after_nb)) = next_at(text, b) {
            b = after_nb;
        }
        return peek_at(text, b).map_or(true, |c| !is_indic_word(c, false));
    }
    false
}

#[inline]
fn match_indic_conjunct(
    text: &str,
    ch: char,
    next_i: usize,
    is_bn: bool,
    at_start: bool,
    after_conj: bool,
) -> Option<(char, usize, &'static str)> {
    let vir = if is_bn { '\u{09CD}' } else { '\u{094D}' };
    let (c, after_vir) = next_at(text, next_i)?;
    if c != vir {
        return None;
    }
    let (c2, after_c2) = next_at(text, after_vir)?;
    if is_bn && !after_conj && ch == '\u{0995}' && c2 == '\u{09B7}' {
        return Some((c2, after_c2, if at_start { "kh" } else { "kkh" }));
    }
    if ch == (if is_bn && !after_conj { '\u{099C}' } else if !is_bn { '\u{091C}' } else { '\0' }) && c2 == (if is_bn { '\u{099E}' } else { '\u{091E}' }) {
        return Some((c2, after_c2, "gy"));
    }
    None
}

fn indic_run(text: &str, start: usize, out: &mut String, is_bn: bool) -> usize {
    let (virama, nukta, d_base) = if is_bn { ('\u{09CD}', '\u{09BC}', 0x09E6u32) } else { ('\u{094D}', '\u{093C}', 0x0966u32) };
    let mut i = start;
    let (mut at_start, mut after_conj, mut prev_vowel, mut after_visarga) = (true, false, false, false);
    let mut prev_cons = '\0';

    while let Some((ch, next_i)) = next_at(text, i) {
        if !(if is_bn { is_bangla(ch) } else { is_deva(ch) }) {
            break;
        }
        if (ch as u32).wrapping_sub(d_base) < 10 {
            out.push((b'0' + (ch as u32 - d_base) as u8) as char);
            (at_start, after_conj, prev_vowel, after_visarga) = (false, false, false, false);
            i = next_i;
            continue;
        }
        if !is_bn && matches!(ch, '\u{0964}' | '\u{0965}') {
            out.push('.');
            (at_start, after_conj, prev_vowel, after_visarga) = (true, false, false, false);
            i = next_i;
            continue;
        }
        if !is_bn && ch == '\u{093D}' {
            out.push('\'');
            i = next_i;
            continue;
        }

        let special = if is_bn {
            match ch { '\u{0982}' => Some("ng"), '\u{0983}' => Some("h"), '\u{0981}' => Some("n"), '\u{09CE}' => Some("t"), _ => None }
        } else {
            match ch {
                '\u{0950}' => Some("om"),
                '\u{0902}' => Some(if matches!(peek_at(text, next_i), Some('\u{092A}'..='\u{092E}')) { "m" } else { "n" }),
                '\u{0901}' => Some("n"),
                '\u{0903}' => Some("h"),
                _ => None,
            }
        };
        if let Some(s) = special {
            out.push_str(s);
            (at_start, after_conj, prev_vowel, after_visarga) = (false, false, false, is_bn && ch == '\u{0983}');
            i = next_i;
            continue;
        }

        let vowel = if is_bn {
            table_lookup(ch, 0x0985, &BN_VOWEL).or_else(|| table_lookup(ch, 0x09BE, &BN_VSIGN))
        } else {
            table_lookup(ch, 0x0905, &DV_VOWEL).or_else(|| table_lookup(ch, 0x093E, &DV_VSIGN))
        };
        if let Some(v) = vowel {
            out.push_str(v);
            (at_start, after_conj, prev_vowel, after_visarga) = (false, false, !is_bn, false);
            i = next_i;
            continue;
        }

        let cons_opt = if is_bn { bn_cons(ch) } else { deva_cons(ch) };
        if let Some(cons_str) = cons_opt {
            let (eff, mut pos, only_letter, keep_final_o, conj_ctx) =
                if let Some((c2, after_c2, out_s)) = match_indic_conjunct(text, ch, next_i, is_bn, at_start, after_conj) {
                    out.push_str(out_s);
                    (c2, after_c2, false, true, true)
                } else {
                    let mut p = next_i;
                    let eff = if let Some((nc, after_n)) = next_at(text, p) {
                        if nc == nukta {
                            p = after_n;
                            if is_bn {
                                match ch { '\u{09A1}' => '\u{09DC}', '\u{09A2}' => '\u{09DD}', '\u{09AF}' => '\u{09DF}', _ => ch }
                            } else {
                                match ch {
                                    '\u{0915}' => '\u{0958}', '\u{0916}' => '\u{0959}', '\u{0917}' => '\u{095A}', '\u{091C}' => '\u{095B}',
                                    '\u{0921}' => '\u{095C}', '\u{0922}' => '\u{095D}', '\u{092B}' => '\u{095E}', '\u{092F}' => '\u{095F}',
                                    _ => ch,
                                }
                            }
                        } else { ch }
                    } else { ch };
                    if is_bn && after_conj && eff == '\u{09AF}' {
                        out.push('y');
                    } else if is_bn && after_conj && eff == '\u{09AC}' && !matches!(prev_cons, '\u{09AE}' | '\u{09AC}' | '\u{09A6}') {
                        out.push('w');
                    } else {
                        let mapped = if is_bn { bn_cons(eff) } else { deva_cons(eff) };
                        out.push_str(mapped.unwrap_or(cons_str));
                    }
                    let only_l = is_bn && at_start && peek_at(text, p).map_or(true, |c| !is_indic_word(c, true));
                    let keep_o = is_bn && (after_conj || after_visarga || eff == '\u{09B9}');
                    (eff, p, only_l, keep_o, after_conj)
                };

            let (mut suppressed, mut em_v) = (false, false);
            if let Some((nxt, after_nxt)) = next_at(text, pos) {
                let vs = if is_bn { table_lookup(nxt, 0x09BE, &BN_VSIGN) } else { table_lookup(nxt, 0x093E, &DV_VSIGN) };
                if nxt == virama {
                    pos = after_nxt;
                    suppressed = true;
                } else if is_bn && nxt == '\u{09C7}' && matches!(peek_at(text, after_nxt), Some('\u{09BE}' | '\u{09D7}')) {
                    let Some((sv, after_sv)) = next_at(text, after_nxt) else { break };
                    out.push_str(if sv == '\u{09BE}' { "o" } else { "ou" });
                    pos = after_sv;
                } else if let Some(s) = vs {
                    out.push_str(s);
                    pos = after_nxt;
                    em_v = true;
                } else if is_bn {
                    let is_mod = matches!(nxt, '\u{0982}' | '\u{0981}' | '\u{0983}');
                    if is_mod || is_indic_word(nxt, true) || only_letter || conj_ctx || keep_final_o {
                        out.push('o');
                    }
                } else if matches!(nxt, '\u{0902}' | '\u{0901}' | '\u{0903}') {
                    out.push('a');
                    em_v = true;
                } else if !is_indic_word(nxt, false) {
                    em_v = at_start || (conj_ctx && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}'));
                    if em_v { out.push('a'); }
                } else if at_start || conj_ctx || !prev_vowel || !drop_hindi_schwa(text, pos) {
                    out.push('a');
                    em_v = true;
                }
            } else if is_bn {
                if only_letter || conj_ctx || keep_final_o { out.push('o'); }
            } else {
                em_v = at_start || (conj_ctx && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}'));
                if em_v { out.push('a'); }
            }

            i = pos;
            (at_start, after_conj, prev_cons, prev_vowel, after_visarga) = (false, suppressed, eff, em_v, false);
            continue;
        }

        i = next_i;
        if ch != virama && ch != nukta {
            out.push(ch);
            (at_start, after_conj, prev_vowel, after_visarga) = (true, false, false, false);
        }
    }
    i
}

// --- Urdu / Perso-Arabic ---

#[inline] fn is_ar_diac(c: char) -> bool { ('\u{064B}'..='\u{065F}').contains(&c) || c == '\u{0670}' }
#[inline] fn is_ar_vowel_next(c: char) -> bool { matches!(c, '\u{0627}' | '\u{0622}' | '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{06D2}') }
#[inline] fn is_ar_letter(c: char) -> bool {
    is_arabic(c) && !is_ar_diac(c) && !('\u{0660}'..='\u{0669}').contains(&c) && !('\u{06F0}'..='\u{06F9}').contains(&c)
        && !matches!(c, '\u{0640}' | '\u{060C}' | '\u{061B}' | '\u{061F}' | '\u{06D4}')
}

#[inline]
fn ar_diac_vowel(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{064E}' | '\u{0670}' => "a", '\u{0650}' => "i", '\u{064F}' => "u",
        '\u{064B}' => "an", '\u{064D}' => "in", '\u{064C}' => "un",
        _ => return None,
    })
}

#[inline]
fn ar_consonant(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0628}' => "b", '\u{067E}' => "p", '\u{062A}' | '\u{0679}' | '\u{0637}' => "t",
        '\u{062B}' | '\u{0633}' | '\u{0635}' => "s", '\u{062C}' => "j", '\u{0686}' => "ch",
        '\u{062D}' | '\u{06BE}' => "h", '\u{062E}' => "kh", '\u{062F}' | '\u{0688}' => "d",
        '\u{0630}' | '\u{0632}' | '\u{0636}' | '\u{0638}' => "z", '\u{0631}' | '\u{0691}' => "r",
        '\u{0698}' => "zh", '\u{0634}' => "sh", '\u{063A}' => "gh", '\u{0641}' => "f",
        '\u{0642}' => "q", '\u{0643}' | '\u{06A9}' => "k", '\u{06AF}' => "g",
        '\u{0644}' => "l", '\u{0645}' => "m", '\u{0646}' | '\u{06BA}' => "n",
        _ => return None,
    })
}

#[inline]
fn skip_ar_diac(text: &str, mut from: usize) -> usize {
    while let Some((c, nxt)) = next_at(text, from) {
        if !is_ar_diac(c) { break; }
        from = nxt;
    }
    from
}

fn arabic_run(text: &str, start: usize, out: &mut String) -> usize {
    let (mut i, mut word_len, mut word_count, mut last_was_vowel) = (start, 0usize, 0usize, false);
    let (mut last_cons, mut prev) = ("", '\0');

    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_arabic(ch) { break; }
        if ch == '\u{0640}' { i = next_i; continue; }
        let punct = match ch {
            '\u{060C}' => Some(','), '\u{061B}' => Some(';'), '\u{061F}' => Some('?'), '\u{06D4}' => Some('.'),
            '\u{0660}'..='\u{0669}' => Some((b'0' + (ch as u32 - 0x0660) as u8) as char),
            '\u{06F0}'..='\u{06F9}' => Some((b'0' + (ch as u32 - 0x06F0) as u8) as char),
            _ => None,
        };
        if let Some(p) = punct {
            out.push(p);
            (word_count, word_len, last_was_vowel, last_cons, prev, i) = (0, 0, false, "", ch, next_i);
            continue;
        }
        if is_ar_diac(ch) {
            if let Some(dv) = ar_diac_vowel(ch) {
                out.push_str(dv);
                last_was_vowel = true;
            } else if ch == '\u{0651}' && !last_cons.is_empty() {
                out.push_str(last_cons);
            }
            prev = ch;
            i = next_i;
            continue;
        }

        let at_start = word_count == 0;
        if at_start {
            let mut k = i;
            word_len = 0;
            while let Some((kc, nk)) = next_at(text, k) {
                if !is_arabic(kc) || (!is_ar_letter(kc) && !is_ar_diac(kc) && kc != '\u{0640}') { break; }
                if is_ar_letter(kc) { word_len += 1; }
                k = nk;
            }
        }

        let next_pos = skip_ar_diac(text, next_i);
        let next_l = peek_at(text, next_pos).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
        let at_end = next_l == '\0';
        let next_dir = peek_at(text, next_i).unwrap_or('\0');

        let (mut is_v, mut is_c) = (false, false);
        let mut owned_char = [0u8; 4];
        let mapped: &str = if let Some(cs) = ar_consonant(ch) {
            is_c = true; cs
        } else {
            let ar_v = match ch {
                '\u{0622}' => Some("aa"), '\u{0623}' | '\u{0671}' => Some("a"),
                '\u{0625}' | '\u{0626}' => Some("i"), '\u{06D2}' | '\u{06C2}' => Some("e"),
                '\u{0624}' => Some("o"), _ => None,
            };
            if let Some(vs) = ar_v {
                is_v = true; vs
            } else if ch == '\u{0627}' {
                if at_start && ar_diac_vowel(next_dir).is_some() { "" } else { is_v = true; "a" }
            } else if ch == '\u{0639}' {
                if ar_diac_vowel(next_dir).is_some() || is_ar_vowel_next(next_l) { "" } else { is_v = true; "a" }
            } else if ch == '\u{0648}' {
                if at_start || is_ar_vowel_next(next_l) { is_c = true; "w" } else { is_v = true; "o" }
            } else if matches!(ch, '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}') {
                if at_end && word_len >= 3 && prev != '\u{0627}' && prev != '\u{0622}' { is_v = true; "a" } else { is_c = true; "h" }
            } else if matches!(ch, '\u{06CC}' | '\u{064A}' | '\u{0649}') {
                if at_start || is_ar_vowel_next(next_l) { is_c = true; "y" } else { is_v = true; "i" }
            } else if ch == '\u{0621}' {
                ""
            } else {
                ch.encode_utf8(&mut owned_char)
            }
        };

        let redundant = is_v
            && ((ch == '\u{0648}' && prev == '\u{064F}')
                || (matches!(ch, '\u{06CC}' | '\u{064A}') && prev == '\u{0650}')
                || (ch == '\u{0627}' && prev == '\u{064E}'));
        if !redundant { out.push_str(mapped); }
        if is_c {
            last_cons = match ch {
                '\u{0648}' => "w", '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}' => "h",
                '\u{06CC}' | '\u{064A}' | '\u{0649}' => "y", _ => ar_consonant(ch).unwrap_or(""),
            };
        } else if is_v {
            last_cons = "";
        }

        let (mut j, mut saw_diac, mut saw_v_diac, mut saw_shadda) = (next_i, false, false, false);
        while let Some((dc, nd)) = next_at(text, j) {
            if !is_ar_diac(dc) { break; }
            saw_diac = true;
            if dc == '\u{0651}' { saw_shadda = true; }
            prev = dc;
            j = nd;
        }
        if saw_shadda && !last_cons.is_empty() { out.push_str(last_cons); }
        let mut k = next_i;
        while k < j {
            let Some((dc, nk)) = next_at(text, k) else { break };
            if dc != '\u{0651}' {
                if let Some(dv) = ar_diac_vowel(dc) {
                    out.push_str(dv);
                    saw_v_diac = true;
                }
            }
            k = nk;
        }

        if is_c && !saw_diac && !at_end && next_l != '\u{06BE}' {
            let after_idx = if next_l != '\0' { skip_ar_diac(text, next_pos + next_l.len_utf8()) } else { text.len() };
            let after_l = peek_at(text, after_idx).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
            let next_is_v = match next_l {
                '\u{0627}' | '\u{0622}' | '\u{0623}' | '\u{0625}' | '\u{0671}' | '\u{06D2}' | '\u{0624}' | '\u{0626}' | '\u{06C2}' => true,
                '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{0649}' => !is_ar_vowel_next(after_l),
                '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}' => after_l == '\0' && word_len >= 3,
                _ => false,
            };
            let next_glide = matches!(next_l, '\u{06CC}' | '\u{064A}') && is_ar_vowel_next(after_l);
            if !next_is_v && !next_glide && !(ch == '\u{062E}' && next_l == '\u{0648}') && (at_start || !last_was_vowel) {
                out.push('a');
                last_was_vowel = true;
            } else {
                last_was_vowel = false;
            }
        } else {
            last_was_vowel = is_v || saw_v_diac;
        }
        if !saw_diac { prev = ch; }
        word_count += 1;
        i = j;
    }
    i
}

// --- Japanese Kana ---

#[rustfmt::skip]
const KANA_SINGLE: [&str; 86] = [
    "a", "a", "i", "i", "u", "u", "e", "e", "o", "o",
    "ka", "ga", "ki", "gi", "ku", "gu", "ke", "ge", "ko", "go",
    "sa", "za", "shi", "ji", "su", "zu", "se", "ze", "so", "zo",
    "ta", "da", "chi", "ji", "", "tsu", "zu", "te", "de", "to", "do",
    "na", "ni", "nu", "ne", "no",
    "ha", "ba", "pa", "hi", "bi", "pi", "fu", "bu", "pu", "he", "be", "pe", "ho", "bo", "po",
    "ma", "mi", "mu", "me", "mo",
    "ya", "ya", "yu", "yu", "yo", "yo",
    "ra", "ri", "ru", "re", "ro",
    "wa", "wa", "wi", "we", "o", "n", "vu", "ka", "ke",
];

const KANA_YOON: [(char, &str, &str, &str); 12] = [
    ('\u{304D}', "kya", "kyu", "kyo"), ('\u{3057}', "sha", "shu", "sho"),
    ('\u{3061}', "cha", "chu", "cho"), ('\u{306B}', "nya", "nyu", "nyo"),
    ('\u{3072}', "hya", "hyu", "hyo"), ('\u{307F}', "mya", "myu", "myo"),
    ('\u{308A}', "rya", "ryu", "ryo"), ('\u{304E}', "gya", "gyu", "gyo"),
    ('\u{3058}', "ja", "ju", "jo"),    ('\u{3062}', "ja", "ju", "jo"),
    ('\u{3073}', "bya", "byu", "byo"), ('\u{3074}', "pya", "pyu", "pyo"),
];

const KANA_SMALL_V: [(char, &str, &str, &str, &str); 3] = [
    ('\u{3075}', "fa", "fi", "fe", "fo"),
    ('\u{3064}', "tsa", "tsi", "tse", "tso"),
    ('\u{3094}', "va", "vi", "ve", "vo"),
];

#[inline]
fn to_hira(c: char) -> char {
    if ('\u{30A1}'..='\u{30F6}').contains(&c) { char::from_u32(c as u32 - 0x60).unwrap_or(c) } else { c }
}

fn kana_digraph(h1: char, h2: char) -> Option<&'static str> {
    if let Some(col) = match h2 { '\u{3083}' => Some(0), '\u{3085}' => Some(1), '\u{3087}' => Some(2), _ => None } {
        for &(k, a, u, o) in &KANA_YOON {
            if k == h1 { return Some([a, u, o][col]); }
        }
    }
    if let Some(col) = match h2 { '\u{3041}' => Some(0), '\u{3043}' => Some(1), '\u{3047}' => Some(2), '\u{3049}' => Some(3), _ => None } {
        for &(k, a, i, e, o) in &KANA_SMALL_V {
            if k == h1 { return Some([a, i, e, o][col]); }
        }
    }
    Some(match (h1, h2) {
        ('\u{3057}', '\u{3047}') => "she", ('\u{3061}', '\u{3047}') => "che", ('\u{3058}', '\u{3047}') => "je",
        ('\u{3046}', '\u{3043}') => "wi",  ('\u{3046}', '\u{3047}') => "we",  ('\u{3046}', '\u{3049}') => "wo",
        ('\u{3066}', '\u{3043}') => "ti",  ('\u{3066}', '\u{3085}') => "tyu",
        ('\u{3067}', '\u{3043}') => "di",  ('\u{3067}', '\u{3085}') => "dyu",
        ('\u{3068}', '\u{3045}') => "tu",  ('\u{3069}', '\u{3045}') => "du",
        _ => return None,
    })
}

fn peek_kana_romaji(text: &str, idx: usize) -> Option<&'static str> {
    let (c, next_i) = next_at(text, idx)?;
    if !is_kana(c) || matches!(c, '\u{3063}' | '\u{30C3}' | '\u{30FC}' | '\u{30FB}') {
        return None;
    }
    let h1 = to_hira(c);
    if let Some(c2) = peek_at(text, next_i).filter(|&x| is_kana(x)) {
        if let Some(di) = kana_digraph(h1, to_hira(c2)) {
            return Some(di);
        }
    }
    table_lookup(h1, 0x3041, &KANA_SINGLE)
}

fn kana_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_kana(ch) { break; }
        match ch {
            '\u{30FB}' => { out.push(' '); i = next_i; }
            '\u{30FC}' => {
                let last = out.chars().next_back().unwrap_or('\0');
                out.push(if is_latin_vowel(last) { last } else { '-' });
                i = next_i;
            }
            '\u{3063}' | '\u{30C3}' => {
                if let Some(nr) = peek_kana_romaji(text, next_i) {
                    if nr.starts_with("ch") {
                        out.push('t');
                    } else if let Some(fc) = nr.chars().next().filter(|&c| !is_latin_vowel(c)) {
                        out.push(fc);
                    }
                }
                i = next_i;
            }
            _ => {
                let h1 = to_hira(ch);
                if let Some((c2, after_c2)) = next_at(text, next_i) {
                    if is_kana(c2) {
                        if let Some(di) = kana_digraph(h1, to_hira(c2)) {
                            out.push_str(di);
                            i = after_c2;
                            continue;
                        }
                    }
                }
                if h1 == '\u{3093}' {
                    out.push('n');
                    if let Some(fc) = peek_kana_romaji(text, next_i).and_then(|s| s.chars().next()) {
                        if is_latin_vowel(fc) || fc == 'y' { out.push('\''); }
                    }
                } else if let Some(s) = table_lookup(h1, 0x3041, &KANA_SINGLE) {
                    out.push_str(s);
                } else {
                    out.push(ch);
                }
                i = next_i;
            }
        }
    }
    i
}

// --- Korean Hangul ---

const H_INIT: [&str; 19] = ["g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"];
const H_MED: [&str; 21] = ["a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"];
const H_FIN: [&str; 28] = ["", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"];
const H_LIAISON: [&str; 28] = ["", "g", "kk", "ks", "n", "nj", "n", "d", "r", "lg", "lm", "lb", "ls", "lt", "lp", "r", "m", "b", "ps", "s", "ss", "ng", "j", "ch", "k", "t", "p", ""];

#[inline]
fn hangul_jamo(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{3131}' | '\u{314B}' => "k", '\u{3132}' => "kk", '\u{3134}' => "n", '\u{3137}' => "d",
        '\u{3139}' => "r", '\u{3141}' => "m", '\u{3142}' => "b", '\u{3145}' => "s", '\u{3147}' => "",
        '\u{3148}' => "j", '\u{314A}' => "ch", '\u{314C}' => "t", '\u{314D}' => "p", '\u{314E}' => "h",
        '\u{314F}' => "a", '\u{3153}' => "eo", '\u{3157}' => "o", '\u{315C}' => "u",
        '\u{3160}' => "yu", '\u{3161}' => "eu", '\u{3163}' => "i", _ => return None,
    })
}

fn hangul_run(text: &str, start: usize, out: &mut String) -> usize {
    let (mut i, mut prev_final) = (start, 0usize);
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_hangul(ch) { break; }
        if ('\u{AC00}'..='\u{D7A3}').contains(&ch) {
            let off = ch as usize - 0xAC00;
            let (l, v, t) = (off / 588, (off % 588) / 28, off % 28);
            out.push_str(if prev_final == 8 && l == 5 { "l" } else { H_INIT[l] });
            out.push_str(H_MED[v]);
            let next_l = peek_at(text, next_i).filter(|c| ('\u{AC00}'..='\u{D7A3}').contains(c)).map(|c| (c as usize - 0xAC00) / 588);
            out.push_str(if t == 0 { "" } else if next_l == Some(11) { H_LIAISON[t] } else if t == 17 && matches!(next_l, Some(2 | 6)) { "m" } else if t == 1 && matches!(next_l, Some(2 | 6)) { "ng" } else if t == 4 && next_l == Some(5) { "l" } else { H_FIN[t] });
            prev_final = t;
        } else {
            if let Some(j) = hangul_jamo(ch) { out.push_str(j); } else { out.push(ch); }
            prev_final = 0;
        }
        i = next_i;
    }
    i
}

// --- Cyrillic ---

const CYR_BASE: [&str; 32] = [
    "a", "b", "v", "g", "d", "e", "zh", "z", "i", "y", "k", "l", "m", "n", "o", "p",
    "r", "s", "t", "u", "f", "kh", "ts", "ch", "sh", "shch", "", "y", "", "e", "yu", "ya",
];

#[inline]
fn cyr_lower_map(c: char) -> Option<&'static str> {
    if ('\u{0430}'..='\u{044F}').contains(&c) {
        return Some(CYR_BASE[c as usize - 0x0430]);
    }
    Some(match c {
        'ё' => "yo", 'ґ' => "g", 'і' => "i", 'ї' => "yi", 'є' => "ye", 'ў' => "w", 'ђ' => "dj",
        'ј' => "j", 'љ' => "lj", 'њ' => "nj", 'ћ' => "c", 'џ' | 'ѕ' => "dz", 'ѓ' => "gj", 'ќ' => "kj",
        _ => return None,
    })
}

fn cyrillic_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    let mut prev = text.get(..start).and_then(|s| s.chars().next_back()).unwrap_or('\0');
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_cyrillic(ch) { break; }
        let next = peek_at(text, next_i).unwrap_or('\0');
        let lo = ch.to_lowercase().next().unwrap_or(ch);
        let base = if lo == 'е' {
            let prev_lo = prev.to_lowercase().next().unwrap_or(prev);
            let iotate = !is_cyrillic(prev)
                || matches!(prev_lo, 'а' | 'е' | 'ё' | 'и' | 'о' | 'у' | 'ы' | 'э' | 'ю' | 'я' | 'ь' | 'ъ' | 'і' | 'ї' | 'є');
            Some(if iotate { "ye" } else { "e" })
        } else {
            cyr_lower_map(lo)
        };
        match base {
            None => out.push(ch),
            Some("") => {}
            Some(b) if ch == lo => out.push_str(b),
            Some(b) => {
                let all_caps = (is_cyrillic(next) && next.is_uppercase())
                    || (!is_cyrillic(next) && is_cyrillic(prev) && prev.is_uppercase());
                if all_caps {
                    for &byte in b.as_bytes() { out.push(byte.to_ascii_uppercase() as char); }
                } else {
                    out.push(b.as_bytes()[0].to_ascii_uppercase() as char);
                    out.push_str(&b[1..]);
                }
            }
        }
        prev = ch;
        i = next_i;
    }
    i
}
