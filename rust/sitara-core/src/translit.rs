/// Zero-copy-input 6-script offline transliterator for Bangla, Devanagari, Urdu/Arabic, Kana, Hangul, and Cyrillic.

#[inline] fn is_bangla(c: char) -> bool { ('\u{0980}'..='\u{09FF}').contains(&c) }
#[inline] fn is_deva(c: char) -> bool { ('\u{0900}'..='\u{097F}').contains(&c) }
#[inline] fn is_arabic(c: char) -> bool { ('\u{0600}'..='\u{06FF}').contains(&c) }
#[inline] fn is_kana(c: char) -> bool { ('\u{3040}'..='\u{30FF}').contains(&c) }
#[inline] fn is_hangul(c: char) -> bool { ('\u{AC00}'..='\u{D7A3}').contains(&c) || ('\u{3131}'..='\u{3163}').contains(&c) }
#[inline] fn is_cyrillic(c: char) -> bool { ('\u{0400}'..='\u{04FF}').contains(&c) }
#[inline] fn next_at(s: &str, idx: usize) -> Option<(char, usize)> { let ch = s.get(idx..)?.chars().next()?; Some((ch, idx + ch.len_utf8())) }
#[inline] fn peek_at(s: &str, idx: usize) -> Option<char> { s.get(idx..)?.chars().next() }
#[inline] fn table_lookup(c: char, base: u32, tbl: &'static [&'static str]) -> Option<&'static str> { tbl.get((c as u32).checked_sub(base)? as usize).copied().filter(|s| !s.is_empty()) }
#[inline] fn is_latin_vowel(c: char) -> bool { matches!(c, 'a' | 'e' | 'i' | 'o' | 'u') }

#[inline]
pub fn has_transliterable_script(input: &str) -> bool {
    !input.is_ascii() && input.chars().any(|c| is_bangla(c) || is_deva(c) || is_arabic(c) || is_kana(c) || is_hangul(c) || is_cyrillic(c))
}

#[inline]
pub fn is_rtl_text(input: &str) -> bool {
    !input.is_ascii() && input.chars().any(|c| ('\u{0590}'..='\u{05FF}').contains(&c) || is_arabic(c))
}

pub fn transliterate_text(input: &str) -> String {
    if !has_transliterable_script(input) { return String::new(); }
    let (mut out, mut i) = (String::with_capacity(input.len() + input.len() / 2), 0usize);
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

const BN_VOWEL: [&str; 16] = ["o", "a", "i", "i", "u", "u", "ri", "", "", "", "e", "oi", "", "", "o", "ou"];
const BN_VSIGN: [&str; 15] = ["a", "i", "i", "u", "u", "ri", "ri", "", "", "e", "oi", "", "", "o", "ou"];
const BN_CONS: [&str; 37] = ["k", "kh", "g", "gh", "ng", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th", "d", "dh", "n", "", "p", "ph", "b", "bh", "m", "j", "r", "", "l", "", "", "", "sh", "sh", "s", "h"];
const DV_VOWEL: [&str; 16] = ["a", "aa", "i", "i", "u", "u", "ri", "", "e", "e", "e", "ai", "o", "o", "o", "au"];
const DV_VSIGN: [&str; 15] = ["a", "i", "i", "u", "u", "ri", "ri", "e", "e", "e", "ai", "o", "o", "o", "au"];
const DV_CONS: [&str; 37] = ["k", "kh", "g", "gh", "ng", "ch", "chh", "j", "jh", "n", "t", "th", "d", "dh", "n", "t", "th", "d", "dh", "n", "n", "p", "ph", "b", "bh", "m", "y", "r", "r", "l", "l", "l", "v", "sh", "sh", "s", "h"];
const DV_CONS_EXT: [&str; 8] = ["q", "kh", "gh", "z", "r", "rh", "f", "y"];

#[inline] fn bn_cons(c: char) -> Option<&'static str> {
    table_lookup(c, 0x0995, &BN_CONS).or(match c { '\u{09DC}' | '\u{09F0}' => Some("r"), '\u{09DD}' => Some("rh"), '\u{09DF}' => Some("y"), '\u{09F1}' => Some("w"), _ => None })
}
#[inline] fn deva_cons(c: char) -> Option<&'static str> { table_lookup(c, 0x0915, &DV_CONS).or_else(|| table_lookup(c, 0x0958, &DV_CONS_EXT)) }
#[inline] fn is_indic_word(c: char, is_bn: bool) -> bool {
    if is_bn { is_bangla(c) && !('\u{09E6}'..='\u{09EF}').contains(&c) && c != '\u{09F7}' && c != '\u{09FB}' }
    else { is_deva(c) && !('\u{0964}'..='\u{096F}').contains(&c) }
}

fn drop_hindi_schwa(text: &str, pos: usize) -> bool {
    let Some((c1, mut a)) = next_at(text, pos) else { return false };
    if deva_cons(c1).is_none() { return false; }
    if let Some(('\u{093C}', an)) = next_at(text, a) { a = an; }
    let Some((ca, after_ca)) = next_at(text, a) else { return false };
    if ca == '\u{094D}' { return false; }
    if table_lookup(ca, 0x093E, &DV_VSIGN).is_some() { return true; }
    if deva_cons(ca).is_some() {
        let b = if let Some(('\u{093C}', nb)) = next_at(text, after_ca) { nb } else { after_ca };
        return peek_at(text, b).map_or(true, |c| !is_indic_word(c, false));
    }
    false
}

fn indic_run(text: &str, start: usize, out: &mut String, is_bn: bool) -> usize {
    let (virama, nukta, d_base) = if is_bn { ('\u{09CD}', '\u{09BC}', 0x09E6u32) } else { ('\u{094D}', '\u{093C}', 0x0966u32) };
    let (mut i, mut at_start, mut after_conj, mut prev_vowel, mut after_visarga, mut prev_cons) = (start, true, false, false, false, '\0');

    while let Some((ch, next_i)) = next_at(text, i) {
        if !(if is_bn { is_bangla(ch) } else { is_deva(ch) }) { break; }
        if (ch as u32).wrapping_sub(d_base) < 10 {
            out.push((b'0' + (ch as u32 - d_base) as u8) as char);
            (at_start, after_conj, prev_vowel, after_visarga) = (false, false, false, false);
            i = next_i; continue;
        }
        if !is_bn && matches!(ch, '\u{0964}' | '\u{0965}') {
            out.push('.'); (at_start, after_conj, prev_vowel, after_visarga) = (true, false, false, false); i = next_i; continue;
        }
        if !is_bn && ch == '\u{093D}' { out.push('\''); i = next_i; continue; }

        let special = if is_bn {
            match ch { '\u{0982}' => Some("ng"), '\u{0983}' => Some("h"), '\u{0981}' => Some("n"), '\u{09CE}' => Some("t"), _ => None }
        } else {
            match ch {
                '\u{0950}' => Some("om"),
                '\u{0902}' => Some(if matches!(peek_at(text, next_i), Some('\u{092A}'..='\u{092E}')) { "m" } else { "n" }),
                '\u{0901}' => Some("n"), '\u{0903}' => Some("h"), _ => None,
            }
        };
        if let Some(s) = special {
            out.push_str(s);
            (at_start, after_conj, prev_vowel, after_visarga) = (false, false, false, is_bn && ch == '\u{0983}');
            i = next_i; continue;
        }

        let vowel = if is_bn { table_lookup(ch, 0x0985, &BN_VOWEL).or_else(|| table_lookup(ch, 0x09BE, &BN_VSIGN)) }
            else { table_lookup(ch, 0x0905, &DV_VOWEL).or_else(|| table_lookup(ch, 0x093E, &DV_VSIGN)) };
        if let Some(v) = vowel {
            out.push_str(v); (at_start, after_conj, prev_vowel, after_visarga) = (false, false, !is_bn, false); i = next_i; continue;
        }

        if let Some(cons_str) = if is_bn { bn_cons(ch) } else { deva_cons(ch) } {
            let conjunct = next_at(text, next_i).filter(|&(c, _)| c == virama).and_then(|(_, av)| next_at(text, av)).and_then(|(c2, ac2)| {
                if is_bn && !after_conj && ch == '\u{0995}' && c2 == '\u{09B7}' { Some((c2, ac2, if at_start { "kh" } else { "kkh" })) }
                else if ch == (if is_bn && !after_conj { '\u{099C}' } else if !is_bn { '\u{091C}' } else { '\0' }) && c2 == (if is_bn { '\u{099E}' } else { '\u{091E}' }) { Some((c2, ac2, "gy")) }
                else { None }
            });
            let (eff, mut pos, only_letter, keep_final_o, conj_ctx) = if let Some((c2, ac2, os)) = conjunct {
                out.push_str(os); (c2, ac2, false, true, true)
            } else {
                let (mut p, mut eff) = (next_i, ch);
                if let Some((nc, an)) = next_at(text, p) {
                    if nc == nukta {
                        p = an;
                        eff = if is_bn { match ch { '\u{09A1}' => '\u{09DC}', '\u{09A2}' => '\u{09DD}', '\u{09AF}' => '\u{09DF}', _ => ch } }
                            else { match ch { '\u{0915}' => '\u{0958}', '\u{0916}' => '\u{0959}', '\u{0917}' => '\u{095A}', '\u{091C}' => '\u{095B}', '\u{0921}' => '\u{095C}', '\u{0922}' => '\u{095D}', '\u{092B}' => '\u{095E}', '\u{092F}' => '\u{095F}', _ => ch } };
                    }
                }
                if is_bn && after_conj && eff == '\u{09AF}' { out.push('y'); }
                else if is_bn && after_conj && eff == '\u{09AC}' && !matches!(prev_cons, '\u{09AE}' | '\u{09AC}' | '\u{09A6}') { out.push('w'); }
                else { out.push_str((if is_bn { bn_cons(eff) } else { deva_cons(eff) }).unwrap_or(cons_str)); }
                (eff, p, is_bn && at_start && peek_at(text, p).map_or(true, |c| !is_indic_word(c, true)), is_bn && (after_conj || after_visarga || eff == '\u{09B9}'), after_conj)
            };

            let (mut suppressed, mut em_v) = (false, false);
            if let Some((nxt, after_nxt)) = next_at(text, pos) {
                let vs = if is_bn { table_lookup(nxt, 0x09BE, &BN_VSIGN) } else { table_lookup(nxt, 0x093E, &DV_VSIGN) };
                if nxt == virama { pos = after_nxt; suppressed = true; }
                else if is_bn && nxt == '\u{09C7}' && matches!(peek_at(text, after_nxt), Some('\u{09BE}' | '\u{09D7}')) {
                    let Some((sv, after_sv)) = next_at(text, after_nxt) else { break };
                    out.push_str(if sv == '\u{09BE}' { "o" } else { "ou" }); pos = after_sv;
                } else if let Some(s) = vs { out.push_str(s); pos = after_nxt; em_v = true; }
                else if is_bn {
                    if matches!(nxt, '\u{0982}' | '\u{0981}' | '\u{0983}') || is_indic_word(nxt, true) || only_letter || conj_ctx || keep_final_o { out.push('o'); }
                } else if matches!(nxt, '\u{0902}' | '\u{0901}' | '\u{0903}') { out.push('a'); em_v = true; }
                else if !is_indic_word(nxt, false) { em_v = at_start || (conj_ctx && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}')); if em_v { out.push('a'); } }
                else if at_start || conj_ctx || !prev_vowel || !drop_hindi_schwa(text, pos) { out.push('a'); em_v = true; }
            } else if is_bn {
                if only_letter || conj_ctx || keep_final_o { out.push('o'); }
            } else {
                em_v = at_start || (conj_ctx && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}'));
                if em_v { out.push('a'); }
            }
            i = pos; (at_start, after_conj, prev_cons, prev_vowel, after_visarga) = (false, suppressed, eff, em_v, false); continue;
        }
        i = next_i;
        if ch != virama && ch != nukta { out.push(ch); (at_start, after_conj, prev_vowel, after_visarga) = (true, false, false, false); }
    }
    i
}

#[inline] fn is_ar_diac(c: char) -> bool { ('\u{064B}'..='\u{065F}').contains(&c) || c == '\u{0670}' }
#[inline] fn is_ar_vowel_next(c: char) -> bool { matches!(c, '\u{0627}' | '\u{0622}' | '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{06D2}') }
#[inline] fn is_ar_letter(c: char) -> bool { is_arabic(c) && !is_ar_diac(c) && !('\u{0660}'..='\u{0669}').contains(&c) && !('\u{06F0}'..='\u{06F9}').contains(&c) && !matches!(c, '\u{0640}' | '\u{060C}' | '\u{061B}' | '\u{061F}' | '\u{06D4}') }
#[inline] fn ar_diac_vowel(c: char) -> Option<&'static str> { Some(match c { '\u{064E}' | '\u{0670}' => "a", '\u{0650}' => "i", '\u{064F}' => "u", '\u{064B}' => "an", '\u{064D}' => "in", '\u{064C}' => "un", _ => return None }) }
#[inline] fn ar_consonant(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0628}' => "b", '\u{067E}' => "p", '\u{062A}' | '\u{0679}' | '\u{0637}' => "t", '\u{062B}' | '\u{0633}' | '\u{0635}' => "s",
        '\u{062C}' => "j", '\u{0686}' => "ch", '\u{062D}' | '\u{06BE}' => "h", '\u{062E}' => "kh", '\u{062F}' | '\u{0688}' => "d",
        '\u{0630}' | '\u{0632}' | '\u{0636}' | '\u{0638}' => "z", '\u{0631}' | '\u{0691}' => "r", '\u{0698}' => "zh", '\u{0634}' => "sh",
        '\u{063A}' => "gh", '\u{0641}' => "f", '\u{0642}' => "q", '\u{0643}' | '\u{06A9}' => "k", '\u{06AF}' => "g", '\u{0644}' => "l", '\u{0645}' => "m", '\u{0646}' | '\u{06BA}' => "n",
        _ => return None,
    })
}
#[inline] fn skip_ar_diac(text: &str, mut from: usize) -> usize { while let Some((c, nxt)) = next_at(text, from) { if !is_ar_diac(c) { break; } from = nxt; } from }

fn arabic_run(text: &str, start: usize, out: &mut String) -> usize {
    let (mut i, mut word_len, mut word_count, mut last_was_vowel, mut last_cons, mut prev) = (start, 0usize, 0usize, false, "", '\0');
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_arabic(ch) { break; }
        if ch == '\u{0640}' { i = next_i; continue; }
        let punct = match ch { '\u{060C}' => Some(','), '\u{061B}' => Some(';'), '\u{061F}' => Some('?'), '\u{06D4}' => Some('.'), '\u{0660}'..='\u{0669}' => Some((b'0' + (ch as u32 - 0x0660) as u8) as char), '\u{06F0}'..='\u{06F9}' => Some((b'0' + (ch as u32 - 0x06F0) as u8) as char), _ => None };
        if let Some(p) = punct { out.push(p); (word_count, word_len, last_was_vowel, last_cons, prev, i) = (0, 0, false, "", ch, next_i); continue; }
        if is_ar_diac(ch) {
            if let Some(dv) = ar_diac_vowel(ch) { out.push_str(dv); last_was_vowel = true; } else if ch == '\u{0651}' && !last_cons.is_empty() { out.push_str(last_cons); }
            prev = ch; i = next_i; continue;
        }
        let at_start = word_count == 0;
        if at_start {
            let mut k = i; word_len = 0;
            while let Some((kc, nk)) = next_at(text, k) { if !is_arabic(kc) || (!is_ar_letter(kc) && !is_ar_diac(kc) && kc != '\u{0640}') { break; } if is_ar_letter(kc) { word_len += 1; } k = nk; }
        }
        let next_pos = skip_ar_diac(text, next_i);
        let next_l = peek_at(text, next_pos).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
        let (at_end, next_dir) = (next_l == '\0', peek_at(text, next_i).unwrap_or('\0'));
        let (mut is_v, mut is_c, mut owned) = (false, false, [0u8; 4]);
        let mapped: &str = if let Some(cs) = ar_consonant(ch) { is_c = true; cs }
            else if let Some(vs) = match ch { '\u{0622}' => Some("aa"), '\u{0623}' | '\u{0671}' => Some("a"), '\u{0625}' | '\u{0626}' => Some("i"), '\u{06D2}' | '\u{06C2}' => Some("e"), '\u{0624}' => Some("o"), _ => None } { is_v = true; vs }
            else if ch == '\u{0627}' { if at_start && ar_diac_vowel(next_dir).is_some() { "" } else { is_v = true; "a" } }
            else if ch == '\u{0639}' { if ar_diac_vowel(next_dir).is_some() || is_ar_vowel_next(next_l) { "" } else { is_v = true; "a" } }
            else if ch == '\u{0648}' { if at_start || is_ar_vowel_next(next_l) { is_c = true; "w" } else { is_v = true; "o" } }
            else if matches!(ch, '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}') { if at_end && word_len >= 3 && prev != '\u{0627}' && prev != '\u{0622}' { is_v = true; "a" } else { is_c = true; "h" } }
            else if matches!(ch, '\u{06CC}' | '\u{064A}' | '\u{0649}') { if at_start || is_ar_vowel_next(next_l) { is_c = true; "y" } else { is_v = true; "i" } }
            else if ch == '\u{0621}' { "" } else { ch.encode_utf8(&mut owned) };

        if !(is_v && ((ch == '\u{0648}' && prev == '\u{064F}') || (matches!(ch, '\u{06CC}' | '\u{064A}') && prev == '\u{0650}') || (ch == '\u{0627}' && prev == '\u{064E}'))) { out.push_str(mapped); }
        last_cons = if is_c { match ch { '\u{0648}' => "w", '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}' => "h", '\u{06CC}' | '\u{064A}' | '\u{0649}' => "y", _ => ar_consonant(ch).unwrap_or("") } } else if is_v { "" } else { last_cons };

        let (mut j, mut saw_diac, mut saw_v_diac, mut saw_shadda) = (next_i, false, false, false);
        while let Some((dc, nd)) = next_at(text, j) { if !is_ar_diac(dc) { break; } saw_diac = true; if dc == '\u{0651}' { saw_shadda = true; } prev = dc; j = nd; }
        if saw_shadda && !last_cons.is_empty() { out.push_str(last_cons); }
        let mut k = next_i;
        while k < j { let Some((dc, nk)) = next_at(text, k) else { break }; if dc != '\u{0651}' { if let Some(dv) = ar_diac_vowel(dc) { out.push_str(dv); saw_v_diac = true; } } k = nk; }

        last_was_vowel = if is_c && !saw_diac && !at_end && next_l != '\u{06BE}' {
            let after_idx = if next_l != '\0' { skip_ar_diac(text, next_pos + next_l.len_utf8()) } else { text.len() };
            let after_l = peek_at(text, after_idx).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
            let next_is_v = match next_l { '\u{0627}' | '\u{0622}' | '\u{0623}' | '\u{0625}' | '\u{0671}' | '\u{06D2}' | '\u{0624}' | '\u{0626}' | '\u{06C2}' => true, '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{0649}' => !is_ar_vowel_next(after_l), '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}' => after_l == '\0' && word_len >= 3, _ => false };
            let next_glide = matches!(next_l, '\u{06CC}' | '\u{064A}') && is_ar_vowel_next(after_l);
            if !next_is_v && !next_glide && !(ch == '\u{062E}' && next_l == '\u{0648}') && (at_start || !last_was_vowel) { out.push('a'); true } else { false }
        } else { is_v || saw_v_diac };
        if !saw_diac { prev = ch; }
        word_count += 1; i = j;
    }
    i
}

#[rustfmt::skip]
const KANA_SINGLE: [&str; 86] = [
    "a","a","i","i","u","u","e","e","o","o","ka","ga","ki","gi","ku","gu","ke","ge","ko","go","sa","za","shi","ji","su","zu","se","ze","so","zo",
    "ta","da","chi","ji","","tsu","zu","te","de","to","do","na","ni","nu","ne","no","ha","ba","pa","hi","bi","pi","fu","bu","pu","he","be","pe","ho","bo","po",
    "ma","mi","mu","me","mo","ya","ya","yu","yu","yo","yo","ra","ri","ru","re","ro","wa","wa","wi","we","o","n","vu","ka","ke",
];
const KANA_YOON: [(char, &str, &str, &str); 12] = [('\u{304D}', "kya", "kyu", "kyo"), ('\u{3057}', "sha", "shu", "sho"), ('\u{3061}', "cha", "chu", "cho"), ('\u{306B}', "nya", "nyu", "nyo"), ('\u{3072}', "hya", "hyu", "hyo"), ('\u{307F}', "mya", "myu", "myo"), ('\u{308A}', "rya", "ryu", "ryo"), ('\u{304E}', "gya", "gyu", "gyo"), ('\u{3058}', "ja", "ju", "jo"), ('\u{3062}', "ja", "ju", "jo"), ('\u{3073}', "bya", "byu", "byo"), ('\u{3074}', "pya", "pyu", "pyo")];
const KANA_SMALL_V: [(char, &str, &str, &str, &str); 3] = [('\u{3075}', "fa", "fi", "fe", "fo"), ('\u{3064}', "tsa", "tsi", "tse", "tso"), ('\u{3094}', "va", "vi", "ve", "vo")];
#[inline] fn to_hira(c: char) -> char { if ('\u{30A1}'..='\u{30F6}').contains(&c) { char::from_u32(c as u32 - 0x60).unwrap_or(c) } else { c } }

fn kana_digraph(h1: char, h2: char) -> Option<&'static str> {
    if let Some(col) = match h2 { '\u{3083}' => Some(0), '\u{3085}' => Some(1), '\u{3087}' => Some(2), _ => None } {
        for &(k, a, u, o) in &KANA_YOON { if k == h1 { return Some([a, u, o][col]); } }
    }
    if let Some(col) = match h2 { '\u{3041}' => Some(0), '\u{3043}' => Some(1), '\u{3047}' => Some(2), '\u{3049}' => Some(3), _ => None } {
        for &(k, a, i, e, o) in &KANA_SMALL_V { if k == h1 { return Some([a, i, e, o][col]); } }
    }
    Some(match (h1, h2) {
        ('\u{3057}', '\u{3047}') => "she", ('\u{3061}', '\u{3047}') => "che", ('\u{3058}', '\u{3047}') => "je",
        ('\u{3046}', '\u{3043}') => "wi", ('\u{3046}', '\u{3047}') => "we", ('\u{3046}', '\u{3049}') => "wo",
        ('\u{3066}', '\u{3043}') => "ti", ('\u{3066}', '\u{3085}') => "tyu", ('\u{3067}', '\u{3043}') => "di", ('\u{3067}', '\u{3085}') => "dyu", ('\u{3068}', '\u{3045}') => "tu", ('\u{3069}', '\u{3045}') => "du", _ => return None,
    })
}

fn peek_kana_romaji(text: &str, idx: usize) -> Option<&'static str> {
    let (c, next_i) = next_at(text, idx)?;
    if !is_kana(c) || matches!(c, '\u{3063}' | '\u{30C3}' | '\u{30FC}' | '\u{30FB}') { return None; }
    let h1 = to_hira(c);
    if let Some(c2) = peek_at(text, next_i).filter(|&x| is_kana(x)) { if let Some(di) = kana_digraph(h1, to_hira(c2)) { return Some(di); } }
    table_lookup(h1, 0x3041, &KANA_SINGLE)
}

fn kana_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_kana(ch) { break; }
        match ch {
            '\u{30FB}' => { out.push(' '); i = next_i; }
            '\u{30FC}' => { let l = out.chars().next_back().unwrap_or('\0'); out.push(if is_latin_vowel(l) { l } else { '-' }); i = next_i; }
            '\u{3063}' | '\u{30C3}' => {
                if let Some(nr) = peek_kana_romaji(text, next_i) {
                    if nr.starts_with("ch") { out.push('t'); } else if let Some(fc) = nr.chars().next().filter(|&c| !is_latin_vowel(c)) { out.push(fc); }
                }
                i = next_i;
            }
            _ => {
                let h1 = to_hira(ch);
                if let Some((c2, after_c2)) = next_at(text, next_i) {
                    if is_kana(c2) { if let Some(di) = kana_digraph(h1, to_hira(c2)) { out.push_str(di); i = after_c2; continue; } }
                }
                if h1 == '\u{3093}' {
                    out.push('n');
                    if let Some(fc) = peek_kana_romaji(text, next_i).and_then(|s| s.chars().next()) { if is_latin_vowel(fc) || fc == 'y' { out.push('\''); } }
                } else if let Some(s) = table_lookup(h1, 0x3041, &KANA_SINGLE) { out.push_str(s); } else { out.push(ch); }
                i = next_i;
            }
        }
    }
    i
}

const H_INIT: [&str; 19] = ["g","kk","n","d","tt","r","m","b","pp","s","ss","","j","jj","ch","k","t","p","h"];
const H_MED: [&str; 21] = ["a","ae","ya","yae","eo","e","yeo","ye","o","wa","wae","oe","yo","u","wo","we","wi","yu","eu","ui","i"];
const H_FIN: [&str; 28] = ["","k","k","k","n","n","n","t","l","k","m","l","l","l","p","l","m","p","p","t","t","ng","t","t","k","t","p","t"];
const H_LIAISON: [&str; 28] = ["","g","kk","ks","n","nj","n","d","r","lg","lm","lb","ls","lt","lp","r","m","b","ps","s","ss","ng","j","ch","k","t","p",""];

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
            let jamo = match ch { '\u{3131}' | '\u{314B}' => Some("k"), '\u{3132}' => Some("kk"), '\u{3134}' => Some("n"), '\u{3137}' => Some("d"), '\u{3139}' => Some("r"), '\u{3141}' => Some("m"), '\u{3142}' => Some("b"), '\u{3145}' => Some("s"), '\u{3147}' => Some(""), '\u{3148}' => Some("j"), '\u{314A}' => Some("ch"), '\u{314C}' => Some("t"), '\u{314D}' => Some("p"), '\u{314E}' => Some("h"), '\u{314F}' => Some("a"), '\u{3153}' => Some("eo"), '\u{3157}' => Some("o"), '\u{315C}' => Some("u"), '\u{3160}' => Some("yu"), '\u{3161}' => Some("eu"), '\u{3163}' => Some("i"), _ => None };
            if let Some(j) = jamo { out.push_str(j); } else { out.push(ch); }
            prev_final = 0;
        }
        i = next_i;
    }
    i
}

const CYR_BASE: [&str; 32] = ["a","b","v","g","d","e","zh","z","i","y","k","l","m","n","o","p","r","s","t","u","f","kh","ts","ch","sh","shch","","y","","e","yu","ya"];

fn cyrillic_run(text: &str, start: usize, out: &mut String) -> usize {
    let (mut i, mut prev) = (start, text.get(..start).and_then(|s| s.chars().next_back()).unwrap_or('\0'));
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_cyrillic(ch) { break; }
        let (next, lo) = (peek_at(text, next_i).unwrap_or('\0'), ch.to_lowercase().next().unwrap_or(ch));
        let base = if lo == 'е' {
            let plo = prev.to_lowercase().next().unwrap_or(prev);
            Some(if !is_cyrillic(prev) || matches!(plo, 'а'|'е'|'ё'|'и'|'о'|'у'|'ы'|'э'|'ю'|'я'|'ь'|'ъ'|'і'|'ї'|'є') { "ye" } else { "e" })
        } else if ('\u{0430}'..='\u{044F}').contains(&lo) { Some(CYR_BASE[lo as usize - 0x0430]) }
        else { match lo { 'ё'=>Some("yo"),'ґ'=>Some("g"),'і'=>Some("i"),'ї'=>Some("yi"),'є'=>Some("ye"),'ў'=>Some("w"),'ђ'=>Some("dj"),'ј'=>Some("j"),'љ'=>Some("lj"),'њ'=>Some("nj"),'ћ'=>Some("c"),'џ'|'ѕ'=>Some("dz"),'ѓ'=>Some("gj"),'ќ'=>Some("kj"), _=>None } };
        match base {
            None => out.push(ch),
            Some("") => {}
            Some(b) if ch == lo => out.push_str(b),
            Some(b) => if (is_cyrillic(next) && next.is_uppercase()) || (!is_cyrillic(next) && is_cyrillic(prev) && prev.is_uppercase()) {
                for &byte in b.as_bytes() { out.push(byte.to_ascii_uppercase() as char); }
            } else {
                out.push(b.as_bytes()[0].to_ascii_uppercase() as char); out.push_str(&b[1..]);
            }
        }
        prev = ch; i = next_i;
    }
    i
}
