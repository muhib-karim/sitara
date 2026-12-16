/// Zero-copy-input 6-script offline transliterator for Bangla, Devanagari (Hindi),
/// Urdu/Perso-Arabic, Japanese Kana, Korean Hangul, and Cyrillic.

#[inline]
fn is_bangla(c: char) -> bool {
    ('\u{0980}'..='\u{09FF}').contains(&c)
}

#[inline]
fn is_deva(c: char) -> bool {
    ('\u{0900}'..='\u{097F}').contains(&c)
}

#[inline]
fn is_arabic(c: char) -> bool {
    ('\u{0600}'..='\u{06FF}').contains(&c)
}

#[inline]
fn is_kana(c: char) -> bool {
    ('\u{3040}'..='\u{309F}').contains(&c) || ('\u{30A0}'..='\u{30FF}').contains(&c)
}

#[inline]
fn is_hangul(c: char) -> bool {
    ('\u{AC00}'..='\u{D7A3}').contains(&c) || ('\u{3131}'..='\u{3163}').contains(&c)
}

#[inline]
fn is_cyrillic(c: char) -> bool {
    ('\u{0400}'..='\u{04FF}').contains(&c)
}

#[inline]
pub fn has_transliterable_script(input: &str) -> bool {
    input
        .chars()
        .any(|c| is_bangla(c) || is_deva(c) || is_arabic(c) || is_kana(c) || is_hangul(c) || is_cyrillic(c))
}

#[inline]
pub fn is_rtl_text(input: &str) -> bool {
    input
        .chars()
        .any(|c| ('\u{0600}'..='\u{06FF}').contains(&c) || ('\u{0590}'..='\u{05FF}').contains(&c))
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
fn is_latin_vowel(c: char) -> bool {
    matches!(c, 'a' | 'e' | 'i' | 'o' | 'u')
}

/// Transliterates supported non-Latin scripts to Latin/Roman text.
/// Returns an empty `String` when `input` contains no transliterable script.
pub fn transliterate_text(input: &str) -> String {
    if input.is_empty() || !has_transliterable_script(input) {
        return String::new();
    }
    let mut out = String::with_capacity(input.len() + input.len() / 2);
    let mut i = 0usize;
    while let Some((ch, next_i)) = next_at(input, i) {
        i = if is_bangla(ch) {
            bangla_run(input, i, &mut out)
        } else if is_deva(ch) {
            deva_run(input, i, &mut out)
        } else if is_arabic(ch) {
            arabic_run(input, i, &mut out)
        } else if is_kana(ch) {
            kana_run(input, i, &mut out)
        } else if is_hangul(ch) {
            hangul_run(input, i, &mut out)
        } else if is_cyrillic(ch) {
            cyrillic_run(input, i, &mut out)
        } else {
            out.push(ch);
            next_i
        };
    }
    out
}

// --- Bangla ---

#[inline]
fn bangla_ind_vowel(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0985}' | '\u{0993}' => "o",
        '\u{0986}' => "a",
        '\u{0987}' | '\u{0988}' => "i",
        '\u{0989}' | '\u{098A}' => "u",
        '\u{098B}' => "ri",
        '\u{098F}' => "e",
        '\u{0990}' => "oi",
        '\u{0994}' => "ou",
        _ => return None,
    })
}

#[inline]
fn bangla_vowel_sign(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{09BE}' => "a",
        '\u{09BF}' | '\u{09C0}' => "i",
        '\u{09C1}' | '\u{09C2}' => "u",
        '\u{09C3}' | '\u{09C4}' => "ri",
        '\u{09C7}' => "e",
        '\u{09C8}' => "oi",
        '\u{09CB}' => "o",
        '\u{09CC}' => "ou",
        _ => return None,
    })
}

#[inline]
fn bangla_consonant(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0995}' => "k",
        '\u{0996}' => "kh",
        '\u{0997}' => "g",
        '\u{0998}' => "gh",
        '\u{0999}' => "ng",
        '\u{099A}' => "ch",
        '\u{099B}' => "chh",
        '\u{099C}' | '\u{09AF}' => "j",
        '\u{099D}' => "jh",
        '\u{099E}' | '\u{09A3}' | '\u{09A8}' => "n",
        '\u{099F}' | '\u{09A4}' => "t",
        '\u{09A0}' | '\u{09A5}' => "th",
        '\u{09A1}' | '\u{09A6}' => "d",
        '\u{09A2}' | '\u{09A7}' => "dh",
        '\u{09AA}' => "p",
        '\u{09AB}' => "ph",
        '\u{09AC}' => "b",
        '\u{09AD}' => "bh",
        '\u{09AE}' => "m",
        '\u{09B0}' | '\u{09DC}' | '\u{09F0}' => "r",
        '\u{09B2}' => "l",
        '\u{09B6}' | '\u{09B7}' => "sh",
        '\u{09B8}' => "s",
        '\u{09B9}' => "h",
        '\u{09DD}' => "rh",
        '\u{09DF}' => "y",
        '\u{09F1}' => "w",
        _ => return None,
    })
}

#[inline]
fn is_bangla_word(c: char) -> bool {
    is_bangla(c) && !('\u{09E6}'..='\u{09EF}').contains(&c) && c != '\u{09F7}' && c != '\u{09FB}'
}

fn bangla_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    let mut at_start = true;
    let mut after_conj = false;
    let mut prev_cons = '\0';
    let mut after_visarga = false;

    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_bangla(ch) {
            break;
        }
        if ('\u{09E6}'..='\u{09EF}').contains(&ch) {
            out.push((b'0' + (ch as u32 - 0x09E6) as u8) as char);
            at_start = false;
            after_conj = false;
            after_visarga = false;
            i = next_i;
            continue;
        }
        let simple = match ch {
            '\u{0982}' => Some("ng"),
            '\u{0983}' => Some("h"),
            '\u{0981}' => Some("n"),
            '\u{09CE}' => Some("t"),
            _ => bangla_ind_vowel(ch).or_else(|| bangla_vowel_sign(ch)),
        };
        if let Some(s) = simple {
            out.push_str(s);
            at_start = false;
            after_conj = false;
            after_visarga = ch == '\u{0983}';
            i = next_i;
            continue;
        }
        if let Some(cons_str) = bangla_consonant(ch) {
            let (eff, mut pos, only_letter, keep_final_o, conj_ctx) =
                if !after_conj && (ch == '\u{0995}' || ch == '\u{099C}') {
                    if let Some((vir, after_vir)) = next_at(text, next_i) {
                        if vir == '\u{09CD}' {
                            if let Some((c2, after_c2)) = next_at(text, after_vir) {
                                if ch == '\u{0995}' && c2 == '\u{09B7}' {
                                    out.push_str(if at_start { "kh" } else { "kkh" });
                                    (c2, after_c2, false, true, true)
                                } else if ch == '\u{099C}' && c2 == '\u{099E}' {
                                    out.push_str("gy");
                                    (c2, after_c2, false, true, true)
                                } else {
                                    emit_bangla_cons(
                                        text,
                                        ch,
                                        cons_str,
                                        next_i,
                                        at_start,
                                        after_conj,
                                        prev_cons,
                                        after_visarga,
                                        out,
                                    )
                                }
                            } else {
                                emit_bangla_cons(
                                    text,
                                    ch,
                                    cons_str,
                                    next_i,
                                    at_start,
                                    after_conj,
                                    prev_cons,
                                    after_visarga,
                                    out,
                                )
                            }
                        } else {
                            emit_bangla_cons(
                                text,
                                ch,
                                cons_str,
                                next_i,
                                at_start,
                                after_conj,
                                prev_cons,
                                after_visarga,
                                out,
                            )
                        }
                    } else {
                        emit_bangla_cons(
                            text,
                            ch,
                            cons_str,
                            next_i,
                            at_start,
                            after_conj,
                            prev_cons,
                            after_visarga,
                            out,
                        )
                    }
                } else {
                    emit_bangla_cons(
                        text,
                        ch,
                        cons_str,
                        next_i,
                        at_start,
                        after_conj,
                        prev_cons,
                        after_visarga,
                        out,
                    )
                };

            let mut suppressed = false;
            if let Some((nxt, after_nxt)) = next_at(text, pos) {
                if nxt == '\u{09CD}' {
                    pos = after_nxt;
                    suppressed = true;
                } else if nxt == '\u{09C7}'
                    && matches!(peek_at(text, after_nxt), Some('\u{09BE}' | '\u{09D7}'))
                {
                    let (sv, after_sv) = if let Some(pair) = next_at(text, after_nxt) {
                        pair
                    } else {
                        break;
                    };
                    out.push_str(if sv == '\u{09BE}' { "o" } else { "ou" });
                    pos = after_sv;
                } else if let Some(vs) = bangla_vowel_sign(nxt) {
                    out.push_str(vs);
                    pos = after_nxt;
                } else {
                    let is_mod = matches!(nxt, '\u{0982}' | '\u{0981}' | '\u{0983}');
                    if is_mod || is_bangla_word(nxt) || only_letter || conj_ctx || keep_final_o {
                        out.push('o');
                    }
                }
            } else if only_letter || conj_ctx || keep_final_o {
                out.push('o');
            }

            i = pos;
            at_start = false;
            after_conj = suppressed;
            prev_cons = eff;
            after_visarga = false;
            continue;
        }
        if ch == '\u{09CD}' || ch == '\u{09BC}' {
            i = next_i;
        } else {
            out.push(ch);
            at_start = true;
            after_conj = false;
            after_visarga = false;
            i = next_i;
        }
    }
    i
}

#[allow(clippy::too_many_arguments)]
#[inline]
fn emit_bangla_cons(
    text: &str,
    ch: char,
    cons_str: &'static str,
    mut pos: usize,
    at_start: bool,
    after_conj: bool,
    prev_cons: char,
    after_visarga: bool,
    out: &mut String,
) -> (char, usize, bool, bool, bool) {
    let eff = if let Some(('\u{09BC}', after_nukta)) = next_at(text, pos) {
        pos = after_nukta;
        match ch {
            '\u{09A1}' => '\u{09DC}',
            '\u{09A2}' => '\u{09DD}',
            '\u{09AF}' => '\u{09DF}',
            _ => ch,
        }
    } else {
        ch
    };
    if after_conj && eff == '\u{09AF}' {
        out.push('y');
    } else if after_conj && eff == '\u{09AC}' && !matches!(prev_cons, '\u{09AE}' | '\u{09AC}' | '\u{09A6}') {
        out.push('w');
    } else {
        out.push_str(bangla_consonant(eff).unwrap_or(cons_str));
    }
    let only_letter = at_start && peek_at(text, pos).map_or(true, |c| !is_bangla_word(c));
    let keep_final_o = after_conj || after_visarga || eff == '\u{09B9}';
    (eff, pos, only_letter, keep_final_o, after_conj)
}

// --- Devanagari / Hindi ---

#[inline]
fn deva_ind_vowel(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0905}' => "a",
        '\u{0906}' => "aa",
        '\u{0907}' | '\u{0908}' => "i",
        '\u{0909}' | '\u{090A}' => "u",
        '\u{090B}' => "ri",
        '\u{090D}'..='\u{090F}' => "e",
        '\u{0910}' => "ai",
        '\u{0911}'..='\u{0913}' => "o",
        '\u{0914}' => "au",
        _ => return None,
    })
}

#[inline]
fn deva_vowel_sign(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{093E}' => "a",
        '\u{093F}' | '\u{0940}' => "i",
        '\u{0941}' | '\u{0942}' => "u",
        '\u{0943}' | '\u{0944}' => "ri",
        '\u{0945}'..='\u{0947}' => "e",
        '\u{0948}' => "ai",
        '\u{0949}'..='\u{094B}' => "o",
        '\u{094C}' => "au",
        _ => return None,
    })
}

#[inline]
fn deva_consonant(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0915}' => "k",
        '\u{0916}' | '\u{0959}' => "kh",
        '\u{0917}' => "g",
        '\u{0918}' | '\u{095A}' => "gh",
        '\u{0919}' => "ng",
        '\u{091A}' => "ch",
        '\u{091B}' => "chh",
        '\u{091C}' => "j",
        '\u{091D}' => "jh",
        '\u{091E}' | '\u{0923}' | '\u{0928}' | '\u{0929}' => "n",
        '\u{091F}' | '\u{0924}' => "t",
        '\u{0920}' | '\u{0925}' => "th",
        '\u{0921}' | '\u{0926}' => "d",
        '\u{0922}' | '\u{0927}' => "dh",
        '\u{092A}' => "p",
        '\u{092B}' => "ph",
        '\u{092C}' => "b",
        '\u{092D}' => "bh",
        '\u{092E}' => "m",
        '\u{092F}' | '\u{095F}' => "y",
        '\u{0930}' | '\u{0931}' | '\u{095C}' => "r",
        '\u{0932}' | '\u{0933}' | '\u{0934}' => "l",
        '\u{0935}' => "v",
        '\u{0936}' | '\u{0937}' => "sh",
        '\u{0938}' => "s",
        '\u{0939}' => "h",
        '\u{0958}' => "q",
        '\u{095B}' => "z",
        '\u{095D}' => "rh",
        '\u{095E}' => "f",
        _ => return None,
    })
}

#[inline]
fn deva_nukta(c: char) -> char {
    match c {
        '\u{0915}' => '\u{0958}',
        '\u{0916}' => '\u{0959}',
        '\u{0917}' => '\u{095A}',
        '\u{091C}' => '\u{095B}',
        '\u{0921}' => '\u{095C}',
        '\u{0922}' => '\u{095D}',
        '\u{092B}' => '\u{095E}',
        '\u{092F}' => '\u{095F}',
        _ => c,
    }
}

#[inline]
fn is_deva_word(c: char) -> bool {
    is_deva(c) && !('\u{0964}'..='\u{096F}').contains(&c)
}

fn drop_hindi_schwa(text: &str, pos: usize) -> bool {
    let Some((c1, mut a)) = next_at(text, pos) else {
        return false;
    };
    if deva_consonant(c1).is_none() {
        return false;
    }
    if let Some(('\u{093C}', after_n)) = next_at(text, a) {
        a = after_n;
    }
    let Some((ca, after_ca)) = next_at(text, a) else {
        return false;
    };
    if ca == '\u{094D}' {
        return false;
    }
    if deva_vowel_sign(ca).is_some() {
        return true;
    }
    if deva_consonant(ca).is_some() {
        let mut b = after_ca;
        if let Some(('\u{093C}', after_nb)) = next_at(text, b) {
            b = after_nb;
        }
        return peek_at(text, b).map_or(true, |c| !is_deva_word(c));
    }
    false
}

fn deva_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    let mut at_start = true;
    let mut after_conj = false;
    let mut prev_vowel = false;

    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_deva(ch) {
            break;
        }
        if ch == '\u{0964}' || ch == '\u{0965}' {
            out.push('.');
            at_start = true;
            after_conj = false;
            prev_vowel = false;
            i = next_i;
            continue;
        }
        if ch == '\u{093D}' {
            out.push('\'');
            i = next_i;
            continue;
        }
        if ('\u{0966}'..='\u{096F}').contains(&ch)
            || matches!(ch, '\u{0950}' | '\u{0902}' | '\u{0901}' | '\u{0903}')
        {
            match ch {
                '\u{0966}'..='\u{096F}' => out.push((b'0' + (ch as u32 - 0x0966) as u8) as char),
                '\u{0950}' => out.push_str("om"),
                '\u{0902}' => {
                    let is_labial = matches!(
                        peek_at(text, next_i),
                        Some('\u{092A}'..='\u{092E}')
                    );
                    out.push(if is_labial { 'm' } else { 'n' });
                }
                '\u{0901}' => out.push('n'),
                _ => out.push('h'),
            }
            at_start = false;
            after_conj = false;
            prev_vowel = false;
            i = next_i;
            continue;
        }
        if let Some(v) = deva_ind_vowel(ch).or_else(|| deva_vowel_sign(ch)) {
            out.push_str(v);
            at_start = false;
            after_conj = false;
            prev_vowel = true;
            i = next_i;
            continue;
        }
        if let Some(cons_str) = deva_consonant(ch) {
            let (eff, is_gy, mut pos) = if ch == '\u{091C}' {
                if let Some(('\u{094D}', after_v)) = next_at(text, next_i) {
                    if let Some(('\u{091E}', after_ny)) = next_at(text, after_v) {
                        out.push_str("gy");
                        ('\u{091E}', true, after_ny)
                    } else {
                        let (e, p) = emit_deva_cons(text, ch, cons_str, next_i, out);
                        (e, false, p)
                    }
                } else {
                    let (e, p) = emit_deva_cons(text, ch, cons_str, next_i, out);
                    (e, false, p)
                }
            } else {
                let (e, p) = emit_deva_cons(text, ch, cons_str, next_i, out);
                (e, false, p)
            };

            let conj = is_gy || after_conj;
            let mut sup = false;
            let mut em_v = false;
            if let Some((nxt, after_nxt)) = next_at(text, pos) {
                if nxt == '\u{094D}' {
                    pos = after_nxt;
                    sup = true;
                } else if let Some(vs) = deva_vowel_sign(nxt) {
                    out.push_str(vs);
                    pos = after_nxt;
                    em_v = true;
                } else if matches!(nxt, '\u{0902}' | '\u{0901}' | '\u{0903}') {
                    out.push('a');
                    em_v = true;
                } else if !is_deva_word(nxt) {
                    em_v = at_start || (conj && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}'));
                    if em_v {
                        out.push('a');
                    }
                } else if !at_start && !conj && prev_vowel && drop_hindi_schwa(text, pos) {
                    // Schwa deleted cleanly
                } else {
                    out.push('a');
                    em_v = true;
                }
            } else {
                em_v = at_start || (conj && matches!(eff, '\u{092F}' | '\u{0930}' | '\u{0932}' | '\u{0935}'));
                if em_v {
                    out.push('a');
                }
            }
            i = pos;
            at_start = false;
            after_conj = sup;
            prev_vowel = em_v;
            continue;
        }
        if ch == '\u{094D}' || ch == '\u{093C}' {
            i = next_i;
        } else {
            out.push(ch);
            at_start = true;
            after_conj = false;
            prev_vowel = false;
            i = next_i;
        }
    }
    i
}

#[inline]
fn emit_deva_cons(
    text: &str,
    ch: char,
    cons_str: &'static str,
    mut pos: usize,
    out: &mut String,
) -> (char, usize) {
    let eff = if let Some(('\u{093C}', after_n)) = next_at(text, pos) {
        pos = after_n;
        deva_nukta(ch)
    } else {
        ch
    };
    out.push_str(deva_consonant(eff).unwrap_or(cons_str));
    (eff, pos)
}

// --- Urdu / Perso-Arabic ---

#[inline]
fn is_ar_diac(c: char) -> bool {
    ('\u{064B}'..='\u{065F}').contains(&c) || c == '\u{0670}'
}

#[inline]
fn is_ar_letter(c: char) -> bool {
    is_arabic(c)
        && !is_ar_diac(c)
        && !('\u{0660}'..='\u{0669}').contains(&c)
        && !('\u{06F0}'..='\u{06F9}').contains(&c)
        && !matches!(c, '\u{0640}' | '\u{060C}' | '\u{061B}' | '\u{061F}' | '\u{06D4}')
}

#[inline]
fn is_ar_vowel_next(c: char) -> bool {
    matches!(c, '\u{0627}' | '\u{0622}' | '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{06D2}')
}

#[inline]
fn ar_diac_vowel(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{064E}' | '\u{0670}' => "a",
        '\u{0650}' => "i",
        '\u{064F}' => "u",
        '\u{064B}' => "an",
        '\u{064D}' => "in",
        '\u{064C}' => "un",
        _ => return None,
    })
}

#[inline]
fn ar_vowel(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0622}' => "aa",
        '\u{0623}' | '\u{0671}' => "a",
        '\u{0625}' | '\u{0626}' => "i",
        '\u{06D2}' | '\u{06C2}' => "e",
        '\u{0624}' => "o",
        _ => return None,
    })
}

#[inline]
fn ar_consonant(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{0628}' => "b",
        '\u{067E}' => "p",
        '\u{062A}' | '\u{0679}' | '\u{0637}' => "t",
        '\u{062B}' | '\u{0633}' | '\u{0635}' => "s",
        '\u{062C}' => "j",
        '\u{0686}' => "ch",
        '\u{062D}' | '\u{06BE}' => "h",
        '\u{062E}' => "kh",
        '\u{062F}' | '\u{0688}' => "d",
        '\u{0630}' | '\u{0632}' | '\u{0636}' | '\u{0638}' => "z",
        '\u{0631}' | '\u{0691}' => "r",
        '\u{0698}' => "zh",
        '\u{0634}' => "sh",
        '\u{063A}' => "gh",
        '\u{0641}' => "f",
        '\u{0642}' => "q",
        '\u{0643}' | '\u{06A9}' => "k",
        '\u{06AF}' => "g",
        '\u{0644}' => "l",
        '\u{0645}' => "m",
        '\u{0646}' | '\u{06BA}' => "n",
        _ => return None,
    })
}

#[inline]
fn skip_ar_diac(text: &str, mut from: usize) -> usize {
    while let Some((c, nxt)) = next_at(text, from) {
        if !is_ar_diac(c) {
            break;
        }
        from = nxt;
    }
    from
}

fn arabic_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    let mut word_len = 0usize;
    let mut word_count = 0usize;
    let mut last_was_vowel = false;
    let mut last_cons: &'static str = "";
    let mut prev = '\0';

    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_arabic(ch) {
            break;
        }
        let punct = match ch {
            '\u{060C}' => Some(','),
            '\u{061B}' => Some(';'),
            '\u{061F}' => Some('?'),
            '\u{06D4}' => Some('.'),
            '\u{0660}'..='\u{0669}' => Some((b'0' + (ch as u32 - 0x0660) as u8) as char),
            '\u{06F0}'..='\u{06F9}' => Some((b'0' + (ch as u32 - 0x06F0) as u8) as char),
            _ => None,
        };
        if ch == '\u{0640}' {
            i = next_i;
            continue;
        }
        if let Some(p) = punct {
            out.push(p);
            word_count = 0;
            word_len = 0;
            last_was_vowel = false;
            last_cons = "";
            prev = ch;
            i = next_i;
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
                if !is_arabic(kc) {
                    break;
                }
                if is_ar_letter(kc) {
                    word_len += 1;
                } else if !is_ar_diac(kc) && kc != '\u{0640}' {
                    break;
                }
                k = nk;
            }
        }

        let next_pos = skip_ar_diac(text, next_i);
        let next_l = peek_at(text, next_pos).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
        let at_end = next_l == '\0';
        let next_dir = peek_at(text, next_i).unwrap_or('\0');

        let mut is_v = false;
        let mut is_c = false;
        let mut owned_char = [0u8; 4];
        let mapped: &str = if let Some(cs) = ar_consonant(ch) {
            is_c = true;
            cs
        } else if let Some(vs) = ar_vowel(ch) {
            is_v = true;
            vs
        } else if ch == '\u{0627}' {
            if at_start && ar_diac_vowel(next_dir).is_some() {
                ""
            } else {
                is_v = true;
                "a"
            }
        } else if ch == '\u{0639}' {
            if ar_diac_vowel(next_dir).is_some() || is_ar_vowel_next(next_l) {
                ""
            } else {
                is_v = true;
                "a"
            }
        } else if ch == '\u{0648}' {
            if at_start || is_ar_vowel_next(next_l) {
                is_c = true;
                "w"
            } else {
                is_v = true;
                "o"
            }
        } else if matches!(ch, '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}') {
            if at_end && word_len >= 3 && prev != '\u{0627}' && prev != '\u{0622}' {
                is_v = true;
                "a"
            } else {
                is_c = true;
                "h"
            }
        } else if matches!(ch, '\u{06CC}' | '\u{064A}' | '\u{0649}') {
            if at_start || is_ar_vowel_next(next_l) {
                is_c = true;
                "y"
            } else {
                is_v = true;
                "i"
            }
        } else if ch == '\u{0621}' {
            ""
        } else {
            ch.encode_utf8(&mut owned_char)
        };

        let redundant = is_v
            && ((ch == '\u{0648}' && prev == '\u{064F}')
                || ((ch == '\u{06CC}' || ch == '\u{064A}') && prev == '\u{0650}')
                || (ch == '\u{0627}' && prev == '\u{064E}'));
        if !redundant {
            out.push_str(mapped);
        }
        if is_c {
            last_cons = if let Some(cs) = ar_consonant(ch) {
                cs
            } else if ch == '\u{0648}' {
                "w"
            } else if matches!(ch, '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}') {
                "h"
            } else if matches!(ch, '\u{06CC}' | '\u{064A}' | '\u{0649}') {
                "y"
            } else {
                ""
            };
        } else if is_v {
            last_cons = "";
        }

        let mut j = next_i;
        let mut saw_diac = false;
        let mut saw_v_diac = false;
        let mut saw_shadda = false;
        while let Some((dc, nd)) = next_at(text, j) {
            if !is_ar_diac(dc) {
                break;
            }
            saw_diac = true;
            if dc == '\u{0651}' {
                saw_shadda = true;
            }
            prev = dc;
            j = nd;
        }
        if saw_shadda && !last_cons.is_empty() {
            out.push_str(last_cons);
        }
        let mut k = next_i;
        while k < j {
            let Some((dc, nk)) = next_at(text, k) else {
                break;
            };
            if dc != '\u{0651}' {
                if let Some(dv) = ar_diac_vowel(dc) {
                    out.push_str(dv);
                    saw_v_diac = true;
                }
            }
            k = nk;
        }

        if is_c && !saw_diac && !at_end && next_l != '\u{06BE}' {
            let after_idx = if next_l != '\0' {
                skip_ar_diac(text, next_pos + next_l.len_utf8())
            } else {
                text.len()
            };
            let after_l = peek_at(text, after_idx).filter(|&c| is_ar_letter(c)).unwrap_or('\0');
            let next_is_v = match next_l {
                '\u{0627}' | '\u{0622}' | '\u{0623}' | '\u{0625}' | '\u{0671}' | '\u{06D2}'
                | '\u{0624}' | '\u{0626}' | '\u{06C2}' => true,
                '\u{0648}' | '\u{06CC}' | '\u{064A}' | '\u{0649}' => !is_ar_vowel_next(after_l),
                '\u{0647}' | '\u{06C1}' | '\u{0629}' | '\u{06C3}' => after_l == '\0' && word_len >= 3,
                _ => false,
            };
            let next_glide = (next_l == '\u{06CC}' || next_l == '\u{064A}') && is_ar_vowel_next(after_l);
            if !next_is_v && !next_glide && !(ch == '\u{062E}' && next_l == '\u{0648}') && (at_start || !last_was_vowel) {
                out.push('a');
                last_was_vowel = true;
            } else {
                last_was_vowel = false;
            }
        } else {
            last_was_vowel = is_v || saw_v_diac;
        }

        if !saw_diac {
            prev = ch;
        }
        word_count += 1;
        i = j;
    }
    i
}

// --- Japanese Kana ---

#[inline]
fn to_hira(c: char) -> char {
    if ('\u{30A1}'..='\u{30F6}').contains(&c) {
        char::from_u32(c as u32 - 0x60).unwrap_or(c)
    } else {
        c
    }
}

#[inline]
fn kana_digraph(h1: char, h2: char) -> Option<&'static str> {
    Some(match (h1, h2) {
        ('\u{304D}', '\u{3083}') => "kya",
        ('\u{304D}', '\u{3085}') => "kyu",
        ('\u{304D}', '\u{3087}') => "kyo",
        ('\u{3057}', '\u{3083}') => "sha",
        ('\u{3057}', '\u{3085}') => "shu",
        ('\u{3057}', '\u{3087}') => "sho",
        ('\u{3061}', '\u{3083}') => "cha",
        ('\u{3061}', '\u{3085}') => "chu",
        ('\u{3061}', '\u{3087}') => "cho",
        ('\u{306B}', '\u{3083}') => "nya",
        ('\u{306B}', '\u{3085}') => "nyu",
        ('\u{306B}', '\u{3087}') => "nyo",
        ('\u{3072}', '\u{3083}') => "hya",
        ('\u{3072}', '\u{3085}') => "hyu",
        ('\u{3072}', '\u{3087}') => "hyo",
        ('\u{307F}', '\u{3083}') => "mya",
        ('\u{307F}', '\u{3085}') => "myu",
        ('\u{307F}', '\u{3087}') => "myo",
        ('\u{308A}', '\u{3083}') => "rya",
        ('\u{308A}', '\u{3085}') => "ryu",
        ('\u{308A}', '\u{3087}') => "ryo",
        ('\u{304E}', '\u{3083}') => "gya",
        ('\u{304E}', '\u{3085}') => "gyu",
        ('\u{304E}', '\u{3087}') => "gyo",
        ('\u{3058}', '\u{3083}') | ('\u{3062}', '\u{3083}') => "ja",
        ('\u{3058}', '\u{3085}') | ('\u{3062}', '\u{3085}') => "ju",
        ('\u{3058}', '\u{3087}') | ('\u{3062}', '\u{3087}') => "jo",
        ('\u{3073}', '\u{3083}') => "bya",
        ('\u{3073}', '\u{3085}') => "byu",
        ('\u{3073}', '\u{3087}') => "byo",
        ('\u{3074}', '\u{3083}') => "pya",
        ('\u{3074}', '\u{3085}') => "pyu",
        ('\u{3074}', '\u{3087}') => "pyo",
        ('\u{3075}', '\u{3041}') => "fa",
        ('\u{3075}', '\u{3043}') => "fi",
        ('\u{3075}', '\u{3047}') => "fe",
        ('\u{3075}', '\u{3049}') => "fo",
        ('\u{3064}', '\u{3041}') => "tsa",
        ('\u{3064}', '\u{3043}') => "tsi",
        ('\u{3064}', '\u{3047}') => "tse",
        ('\u{3064}', '\u{3049}') => "tso",
        ('\u{3094}', '\u{3041}') => "va",
        ('\u{3094}', '\u{3043}') => "vi",
        ('\u{3094}', '\u{3047}') => "ve",
        ('\u{3094}', '\u{3049}') => "vo",
        ('\u{3057}', '\u{3047}') => "she",
        ('\u{3061}', '\u{3047}') => "che",
        ('\u{3058}', '\u{3047}') => "je",
        ('\u{3046}', '\u{3043}') => "wi",
        ('\u{3046}', '\u{3047}') => "we",
        ('\u{3046}', '\u{3049}') => "wo",
        ('\u{3066}', '\u{3043}') => "ti",
        ('\u{3066}', '\u{3085}') => "tyu",
        ('\u{3067}', '\u{3043}') => "di",
        ('\u{3067}', '\u{3085}') => "dyu",
        ('\u{3068}', '\u{3045}') => "tu",
        ('\u{3069}', '\u{3045}') => "du",
        _ => return None,
    })
}

#[inline]
fn kana_single(h: char) -> Option<&'static str> {
    Some(match h {
        '\u{3042}' | '\u{3041}' => "a",
        '\u{3044}' | '\u{3043}' => "i",
        '\u{3046}' | '\u{3045}' => "u",
        '\u{3048}' | '\u{3047}' => "e",
        '\u{304A}' | '\u{3049}' | '\u{3092}' => "o",
        '\u{304B}' | '\u{3095}' => "ka",
        '\u{304D}' => "ki",
        '\u{304F}' => "ku",
        '\u{3051}' | '\u{3096}' => "ke",
        '\u{3053}' => "ko",
        '\u{3055}' => "sa",
        '\u{3057}' => "shi",
        '\u{3059}' => "su",
        '\u{305B}' => "se",
        '\u{305D}' => "so",
        '\u{305F}' => "ta",
        '\u{3061}' => "chi",
        '\u{3064}' => "tsu",
        '\u{3066}' => "te",
        '\u{3068}' => "to",
        '\u{306A}' => "na",
        '\u{306B}' => "ni",
        '\u{306C}' => "nu",
        '\u{306D}' => "ne",
        '\u{306E}' => "no",
        '\u{306F}' => "ha",
        '\u{3072}' => "hi",
        '\u{3075}' => "fu",
        '\u{3078}' => "he",
        '\u{307B}' => "ho",
        '\u{307E}' => "ma",
        '\u{307F}' => "mi",
        '\u{3080}' => "mu",
        '\u{3081}' => "me",
        '\u{3082}' => "mo",
        '\u{3084}' | '\u{3083}' => "ya",
        '\u{3086}' | '\u{3085}' => "yu",
        '\u{3088}' | '\u{3087}' => "yo",
        '\u{3089}' => "ra",
        '\u{308A}' => "ri",
        '\u{308B}' => "ru",
        '\u{308C}' => "re",
        '\u{308D}' => "ro",
        '\u{308F}' | '\u{308E}' => "wa",
        '\u{3090}' => "wi",
        '\u{3091}' => "we",
        '\u{3093}' => "n",
        '\u{304C}' => "ga",
        '\u{304E}' => "gi",
        '\u{3050}' => "gu",
        '\u{3052}' => "ge",
        '\u{3054}' => "go",
        '\u{3056}' => "za",
        '\u{3058}' | '\u{3062}' => "ji",
        '\u{305A}' | '\u{3065}' => "zu",
        '\u{305C}' => "ze",
        '\u{305E}' => "zo",
        '\u{3060}' => "da",
        '\u{3067}' => "de",
        '\u{3069}' => "do",
        '\u{3070}' => "ba",
        '\u{3073}' => "bi",
        '\u{3076}' => "bu",
        '\u{3079}' => "be",
        '\u{307C}' => "bo",
        '\u{3071}' => "pa",
        '\u{3074}' => "pi",
        '\u{3077}' => "pu",
        '\u{307A}' => "pe",
        '\u{307D}' => "po",
        '\u{3094}' => "vu",
        _ => return None,
    })
}

fn peek_kana_romaji(text: &str, idx: usize) -> Option<&'static str> {
    let (c, next_i) = next_at(text, idx)?;
    if !is_kana(c) || matches!(c, '\u{3063}' | '\u{30C3}' | '\u{30FC}' | '\u{30FB}') {
        return None;
    }
    let h1 = to_hira(c);
    if let Some(c2) = peek_at(text, next_i) {
        if is_kana(c2) {
            if let Some(di) = kana_digraph(h1, to_hira(c2)) {
                return Some(di);
            }
        }
    }
    kana_single(h1)
}

fn kana_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_kana(ch) {
            break;
        }
        match ch {
            '\u{30FB}' => {
                out.push(' ');
                i = next_i;
            }
            '\u{30FC}' => {
                let last = out.chars().next_back().unwrap_or('\0');
                out.push(if is_latin_vowel(last) { last } else { '-' });
                i = next_i;
            }
            '\u{3063}' | '\u{30C3}' => {
                if let Some(nr) = peek_kana_romaji(text, next_i) {
                    if nr.starts_with("ch") {
                        out.push('t');
                    } else if let Some(fc) = nr.chars().next() {
                        if !is_latin_vowel(fc) {
                            out.push(fc);
                        }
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
                    if let Some(nr) = peek_kana_romaji(text, next_i) {
                        if let Some(fc) = nr.chars().next() {
                            if is_latin_vowel(fc) || fc == 'y' {
                                out.push('\'');
                            }
                        }
                    }
                    i = next_i;
                    continue;
                }
                if let Some(s) = kana_single(h1) {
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

const H_INIT: [&str; 19] = [
    "g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h",
];
const H_MED: [&str; 21] = [
    "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we",
    "wi", "yu", "eu", "ui", "i",
];
const H_FIN: [&str; 28] = [
    "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p",
    "t", "t", "ng", "t", "t", "k", "t", "p", "t",
];
const H_LIAISON: [&str; 28] = [
    "", "g", "kk", "ks", "n", "nj", "n", "d", "r", "lg", "lm", "lb", "ls", "lt", "lp", "r", "m",
    "b", "ps", "s", "ss", "ng", "j", "ch", "k", "t", "p", "",
];

#[inline]
fn hangul_jamo(c: char) -> Option<&'static str> {
    Some(match c {
        '\u{3131}' | '\u{314B}' => "k",
        '\u{3132}' => "kk",
        '\u{3134}' => "n",
        '\u{3137}' => "d",
        '\u{3139}' => "r",
        '\u{3141}' => "m",
        '\u{3142}' => "b",
        '\u{3145}' => "s",
        '\u{3147}' => "",
        '\u{3148}' => "j",
        '\u{314A}' => "ch",
        '\u{314C}' => "t",
        '\u{314D}' => "p",
        '\u{314E}' => "h",
        '\u{314F}' => "a",
        '\u{3153}' => "eo",
        '\u{3157}' => "o",
        '\u{315C}' => "u",
        '\u{3160}' => "yu",
        '\u{3161}' => "eu",
        '\u{3163}' => "i",
        _ => return None,
    })
}

fn hangul_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    let mut prev_final = 0usize;
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_hangul(ch) {
            break;
        }
        if ('\u{AC00}'..='\u{D7A3}').contains(&ch) {
            let off = ch as usize - 0xAC00;
            let l = off / 588;
            let v = (off % 588) / 28;
            let t = off % 28;
            out.push_str(if prev_final == 8 && l == 5 { "l" } else { H_INIT[l] });
            out.push_str(H_MED[v]);

            let next_l = peek_at(text, next_i)
                .filter(|c| ('\u{AC00}'..='\u{D7A3}').contains(c))
                .map(|c| (c as usize - 0xAC00) / 588);
            let tail = if t == 0 {
                ""
            } else if next_l == Some(11) {
                H_LIAISON[t]
            } else if t == 17 && matches!(next_l, Some(2 | 6)) {
                "m"
            } else if t == 1 && matches!(next_l, Some(2 | 6)) {
                "ng"
            } else if t == 4 && next_l == Some(5) {
                "l"
            } else {
                H_FIN[t]
            };
            out.push_str(tail);
            prev_final = t;
        } else {
            if let Some(j) = hangul_jamo(ch) {
                out.push_str(j);
            } else {
                out.push(ch);
            }
            prev_final = 0;
        }
        i = next_i;
    }
    i
}

// --- Cyrillic ---

#[inline]
fn is_cyr_iotate(c: char) -> bool {
    matches!(
        c,
        'а' | 'е' | 'ё' | 'и' | 'о' | 'у' | 'ы' | 'э' | 'ю' | 'я' | 'ь' | 'ъ' | 'і' | 'ї' | 'є'
    )
}

#[inline]
fn cyr_lower_map(c: char) -> Option<&'static str> {
    Some(match c {
        'а' => "a",
        'б' => "b",
        'в' => "v",
        'г' | 'ґ' => "g",
        'д' => "d",
        'ё' => "yo",
        'ж' => "zh",
        'з' => "z",
        'и' | 'і' => "i",
        'й' | 'ы' => "y",
        'к' => "k",
        'л' => "l",
        'м' => "m",
        'н' => "n",
        'о' => "o",
        'п' => "p",
        'р' => "r",
        'с' => "s",
        'т' => "t",
        'у' => "u",
        'ф' => "f",
        'х' => "kh",
        'ц' => "ts",
        'ч' => "ch",
        'ш' => "sh",
        'щ' => "shch",
        'ъ' | 'ь' => "",
        'э' => "e",
        'ю' => "yu",
        'я' => "ya",
        'ї' => "yi",
        'є' => "ye",
        'ў' => "w",
        'ђ' => "dj",
        'ј' => "j",
        'љ' => "lj",
        'њ' => "nj",
        'ћ' => "c",
        'џ' | 'ѕ' => "dz",
        'ѓ' => "gj",
        'ќ' => "kj",
        _ => return None,
    })
}

fn cyrillic_run(text: &str, start: usize, out: &mut String) -> usize {
    let mut i = start;
    while let Some((ch, next_i)) = next_at(text, i) {
        if !is_cyrillic(ch) {
            break;
        }
        let prev = text.get(..i).and_then(|s| s.chars().next_back()).unwrap_or('\0');
        let next = peek_at(text, next_i).unwrap_or('\0');
        let lo = ch.to_lowercase().next().unwrap_or(ch);
        let base = if lo == 'е' {
            let prev_lo = prev.to_lowercase().next().unwrap_or(prev);
            if !is_cyrillic(prev) || is_cyr_iotate(prev_lo) {
                Some("ye")
            } else {
                Some("e")
            }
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
                    for uc in b.chars().flat_map(char::to_uppercase) {
                        out.push(uc);
                    }
                } else {
                    let mut chars = b.chars();
                    if let Some(first) = chars.next() {
                        for uc in first.to_uppercase() {
                            out.push(uc);
                        }
                        out.push_str(chars.as_str());
                    }
                }
            }
        }
        i = next_i;
    }
    i
}
