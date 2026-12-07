package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics

/**
 * Offline, zero-dependency phonetic Romanization engine for non-Latin lyrics.
 *
 * Converts Bangla, Devanagari (Hindi), Perso-Arabic (Urdu), Japanese Hiragana/Katakana,
 * Korean Hangul, and Cyrillic runs into singable Latin text while preserving existing
 * Latin words, digits, whitespace, and punctuation. Stateless and thread-safe.
 */
object LyricsTransliterator {
    /**
     * Returns true when [text] contains at least one character from a supported
     * non-Latin script (Bangla, Devanagari, Urdu/Arabic, Hiragana/Katakana,
     * Korean Hangul, or Cyrillic).
     */
    fun hasTransliterableScript(text: String): Boolean {
        for (i in text.indices) {
            if (isTransliterableChar(text[i])) return true
        }
        return false
    }

    /**
     * Transliterates supported non-Latin script runs in [text] into singable Latin text.
     * Returns `null` when [text] contains no transliterable script (e.g. pure Latin or blank lines).
     */
    fun transliterateLine(text: String): String? {
        if (!hasTransliterableScript(text)) return null
        val out = StringBuilder(text.length + text.length / 2)
        var i = 0
        val len = text.length
        while (i < len) {
            val ch = text[i]
            when {
                isBangla(ch) -> i = transliterateBanglaRun(text, i, out)
                isDevanagari(ch) -> i = transliterateDevanagariRun(text, i, out)
                isArabic(ch) -> i = transliterateArabicRun(text, i, out)
                isKana(ch) -> i = transliterateKanaRun(text, i, out)
                isHangul(ch) -> i = transliterateHangulRun(text, i, out)
                isCyrillic(ch) -> i = transliterateCyrillicRun(text, i, out)
                else -> {
                    out.append(ch)
                    i++
                }
            }
        }
        return out.toString()
    }

    /** Transliterates every line of [lyrics] in order without mutating or caching state. */
    fun transliterate(lyrics: Lyrics): List<String?> = lyrics.lines.map { transliterateLine(it.text) }

    // --- Script detection ---

    private fun isTransliterableChar(ch: Char): Boolean =
        isBangla(ch) || isDevanagari(ch) || isArabic(ch) || isKana(ch) || isHangul(ch) || isCyrillic(ch)

    private fun isBangla(ch: Char): Boolean = ch in '\u0980'..'\u09FF'

    private fun isDevanagari(ch: Char): Boolean = ch in '\u0900'..'\u097F'

    private fun isArabic(ch: Char): Boolean = ch in '\u0600'..'\u06FF'

    private fun isKana(ch: Char): Boolean = ch in '\u3040'..'\u309F' || ch in '\u30A0'..'\u30FF'

    private fun isHangul(ch: Char): Boolean = ch in '\uAC00'..'\uD7A3' || ch in '\u3131'..'\u3163'

    private fun isCyrillic(ch: Char): Boolean = ch in '\u0400'..'\u04FF'

    // --- Bangla (U+0980..U+09FF) ---

    private const val BANGLA_NUKTA = '\u09BC'
    private const val BANGLA_HASANTA = '\u09CD'
    private const val BANGLA_CHANDRABINDU = '\u0981'
    private const val BANGLA_ANUSVARA = '\u0982'
    private const val BANGLA_VISARGA = '\u0983'

    private fun transliterateBanglaRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        var atWordStart = true
        var afterConjunct = false
        var prevConsonant = '\u0000'
        var afterVisarga = false

        while (i < len && isBangla(text[i])) {
            val ch = text[i]
            when {
                ch in '\u09E6'..'\u09EF' -> {
                    out.append(('0'.code + (ch.code - 0x09E6)).toChar())
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                ch == BANGLA_ANUSVARA -> {
                    out.append("ng")
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                ch == BANGLA_VISARGA -> {
                    out.append("h")
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = true
                    i++
                }
                ch == BANGLA_CHANDRABINDU -> {
                    out.append("n")
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                ch == '\u09CE' -> {
                    // Khanda ta has no inherent vowel.
                    out.append("t")
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                banglaIndependentVowel(ch) != null -> {
                    out.append(banglaIndependentVowel(ch))
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                banglaConsonant(ch) != null -> {
                    // Check special two-consonant conjuncts: ক্ষ (k+hasanta+sh) and জ্ঞ (j+hasanta+n).
                    if (!afterConjunct && i + 2 < len && text[i + 1] == BANGLA_HASANTA) {
                        val second = text[i + 2]
                        if (ch == '\u0995' && second == '\u09B7') {
                            out.append(if (atWordStart) "kh" else "kkh")
                            i += 3
                            val (nextIdx, suppressed) = consumeBanglaPostConsonant(
                                text = text,
                                pos = i,
                                out = out,
                                isOnlyLetter = false,
                                afterConjunct = true,
                                keepFinalO = true,
                            )
                            i = nextIdx
                            atWordStart = false
                            afterConjunct = suppressed
                            prevConsonant = second
                            afterVisarga = false
                            continue
                        }
                        if (ch == '\u099C' && second == '\u099E') {
                            out.append("gy")
                            i += 3
                            val (nextIdx, suppressed) = consumeBanglaPostConsonant(
                                text = text,
                                pos = i,
                                out = out,
                                isOnlyLetter = false,
                                afterConjunct = true,
                                keepFinalO = true,
                            )
                            i = nextIdx
                            atWordStart = false
                            afterConjunct = suppressed
                            prevConsonant = second
                            afterVisarga = false
                            continue
                        }
                    }

                    var effective = ch
                    i++
                    if (i < len && text[i] == BANGLA_NUKTA) {
                        effective = when (ch) {
                            '\u09A1' -> '\u09DC' // ড + nukta -> ড়
                            '\u09A2' -> '\u09DD' // ঢ + nukta -> ঢ়
                            '\u09AF' -> '\u09DF' // য + nukta -> য়
                            else -> ch
                        }
                        i++
                    }

                    val stem = when {
                        afterConjunct && effective == '\u09AF' -> "y" // Ja-phola
                        afterConjunct && effective == '\u09AC' && prevConsonant !in BANGLA_LABIAL_OR_DENTAL_B -> "w" // Ba-phola
                        else -> banglaConsonant(effective) ?: ""
                    }
                    out.append(stem)

                    val isWordEnd = i >= len || !isBanglaWordChar(text[i])
                    val isOnlyLetter = atWordStart && isWordEnd
                    val keepFinalO = afterConjunct || afterVisarga || effective == '\u09B9'
                    val (nextIdx, suppressed) = consumeBanglaPostConsonant(
                        text = text,
                        pos = i,
                        out = out,
                        isOnlyLetter = isOnlyLetter,
                        afterConjunct = afterConjunct,
                        keepFinalO = keepFinalO,
                    )
                    i = nextIdx
                    atWordStart = false
                    afterConjunct = suppressed
                    prevConsonant = effective
                    afterVisarga = false
                }
                banglaVowelSign(ch) != null -> {
                    out.append(banglaVowelSign(ch))
                    atWordStart = false
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
                ch == BANGLA_HASANTA || ch == BANGLA_NUKTA -> {
                    i++
                }
                else -> {
                    out.append(ch)
                    atWordStart = true
                    afterConjunct = false
                    afterVisarga = false
                    i++
                }
            }
        }
        return i
    }

    private fun consumeBanglaPostConsonant(
        text: String,
        pos: Int,
        out: StringBuilder,
        isOnlyLetter: Boolean,
        afterConjunct: Boolean,
        keepFinalO: Boolean,
    ): Pair<Int, Boolean> {
        val len = text.length
        if (pos < len && text[pos] == BANGLA_HASANTA) {
            return (pos + 1) to true
        }
        if (pos < len) {
            val next = text[pos]
            // Handle decomposed two-part vowel signs: ে + া = ো, ে + ৗ = ৌ.
            if (next == '\u09C7' && pos + 1 < len) {
                if (text[pos + 1] == '\u09BE') {
                    out.append("o")
                    return (pos + 2) to false
                }
                if (text[pos + 1] == '\u09D7') {
                    out.append("ou")
                    return (pos + 2) to false
                }
            }
            val sign = banglaVowelSign(next)
            if (sign != null) {
                out.append(sign)
                return (pos + 1) to false
            }
        }
        // No explicit vowel sign and no hasanta: decide whether inherent 'o' is pronounced.
        val followedByModifier = pos < len && (text[pos] == BANGLA_ANUSVARA || text[pos] == BANGLA_CHANDRABINDU || text[pos] == BANGLA_VISARGA)
        val isWordEnd = pos >= len || !isBanglaWordChar(text[pos])
        if (followedByModifier || !isWordEnd || isOnlyLetter || afterConjunct || keepFinalO) {
            out.append('o')
        }
        return pos to false
    }

    private fun isBanglaWordChar(ch: Char): Boolean =
        isBangla(ch) && ch !in '\u09E6'..'\u09EF' && ch != '\u09F7' && ch != '\u09FB'

    private val BANGLA_LABIAL_OR_DENTAL_B = setOf('\u09AE', '\u09AC', '\u09A6') // ম, ব, দ

    private fun banglaIndependentVowel(ch: Char): String? = when (ch) {
        '\u0985' -> "o" // অ
        '\u0986' -> "a" // আ
        '\u0987' -> "i" // ই
        '\u0988' -> "i" // ঈ
        '\u0989' -> "u" // উ
        '\u098A' -> "u" // ঊ
        '\u098B' -> "ri" // ঋ
        '\u098F' -> "e" // এ
        '\u0990' -> "oi" // ঐ
        '\u0993' -> "o" // ও
        '\u0994' -> "ou" // ঔ
        else -> null
    }

    private fun banglaConsonant(ch: Char): String? = when (ch) {
        '\u0995' -> "k" // ক
        '\u0996' -> "kh" // খ
        '\u0997' -> "g" // গ
        '\u0998' -> "gh" // ঘ
        '\u0999' -> "ng" // ঙ
        '\u099A' -> "ch" // চ
        '\u099B' -> "chh" // ছ
        '\u099C' -> "j" // জ
        '\u099D' -> "jh" // ঝ
        '\u099E' -> "n" // ঞ
        '\u099F' -> "t" // ট
        '\u09A0' -> "th" // ঠ
        '\u09A1' -> "d" // ড
        '\u09A2' -> "dh" // ঢ
        '\u09A3' -> "n" // ণ
        '\u09A4' -> "t" // ত
        '\u09A5' -> "th" // থ
        '\u09A6' -> "d" // দ
        '\u09A7' -> "dh" // ধ
        '\u09A8' -> "n" // ন
        '\u09AA' -> "p" // প
        '\u09AB' -> "ph" // ফ
        '\u09AC' -> "b" // ব
        '\u09AD' -> "bh" // ভ
        '\u09AE' -> "m" // ম
        '\u09AF' -> "j" // য
        '\u09B0' -> "r" // র
        '\u09B2' -> "l" // ল
        '\u09B6' -> "sh" // শ
        '\u09B7' -> "sh" // ষ
        '\u09B8' -> "s" // স
        '\u09B9' -> "h" // হ
        '\u09DC' -> "r" // ড়
        '\u09DD' -> "rh" // ঢ়
        '\u09DF' -> "y" // য়
        '\u09F0' -> "r" // ৰ
        '\u09F1' -> "w" // ৱ
        else -> null
    }

    private fun banglaVowelSign(ch: Char): String? = when (ch) {
        '\u09BE' -> "a" // া
        '\u09BF' -> "i" // ি
        '\u09C0' -> "i" // ী
        '\u09C1' -> "u" // ু
        '\u09C2' -> "u" // ূ
        '\u09C3' -> "ri" // ৃ
        '\u09C4' -> "ri" // ৄ
        '\u09C7' -> "e" // ে
        '\u09C8' -> "oi" // ৈ
        '\u09CB' -> "o" // ো
        '\u09CC' -> "ou" // ৌ
        else -> null
    }

    // --- Devanagari / Hindi (U+0900..U+097F) ---

    private const val DEVA_CHANDRABINDU = '\u0901'
    private const val DEVA_ANUSVARA = '\u0902'
    private const val DEVA_VISARGA = '\u0903'
    private const val DEVA_NUKTA = '\u093C'
    private const val DEVA_HALANT = '\u094D'

    private fun transliterateDevanagariRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        var atWordStart = true
        var afterConjunct = false
        var prevHadVowel = false

        while (i < len && isDevanagari(text[i])) {
            val ch = text[i]
            when {
                ch == '\u0964' || ch == '\u0965' -> {
                    out.append('.')
                    atWordStart = true
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                ch in '\u0966'..'\u096F' -> {
                    out.append(('0'.code + (ch.code - 0x0966)).toChar())
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                ch == '\u0950' -> {
                    out.append("om")
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                ch == '\u093D' -> {
                    out.append('\'')
                    i++
                }
                ch == DEVA_ANUSVARA -> {
                    val nextChar = if (i + 1 < len) text[i + 1] else '\u0000'
                    out.append(if (nextChar in DEVA_LABIALS) "m" else "n")
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                ch == DEVA_CHANDRABINDU -> {
                    out.append("n")
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                ch == DEVA_VISARGA -> {
                    out.append("h")
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
                devaIndependentVowel(ch) != null -> {
                    out.append(devaIndependentVowel(ch))
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = true
                    i++
                }
                devaConsonant(ch) != null -> {
                    // Special conjunct ज्ञ (ज + ् + ञ) -> "gy".
                    if (ch == '\u091C' && i + 2 < len && text[i + 1] == DEVA_HALANT && text[i + 2] == '\u091E') {
                        out.append("gy")
                        i += 3
                        val (nextIdx, suppressed, emittedVowel) = consumeDevaPostConsonant(
                            text = text,
                            pos = i,
                            out = out,
                            consonant = '\u091E',
                            atWordStart = atWordStart,
                            afterConjunct = true,
                            prevHadVowel = prevHadVowel,
                        )
                        i = nextIdx
                        atWordStart = false
                        afterConjunct = suppressed
                        prevHadVowel = emittedVowel
                        continue
                    }

                    var effective = ch
                    i++
                    if (i < len && text[i] == DEVA_NUKTA) {
                        effective = applyDevaNukta(ch)
                        i++
                    }

                    out.append(devaConsonant(effective) ?: "")
                    val (nextIdx, suppressed, emittedVowel) = consumeDevaPostConsonant(
                        text = text,
                        pos = i,
                        out = out,
                        consonant = effective,
                        atWordStart = atWordStart,
                        afterConjunct = afterConjunct,
                        prevHadVowel = prevHadVowel,
                    )
                    i = nextIdx
                    atWordStart = false
                    afterConjunct = suppressed
                    prevHadVowel = emittedVowel
                }
                devaVowelSign(ch) != null -> {
                    out.append(devaVowelSign(ch))
                    atWordStart = false
                    afterConjunct = false
                    prevHadVowel = true
                    i++
                }
                ch == DEVA_HALANT || ch == DEVA_NUKTA -> {
                    i++
                }
                else -> {
                    out.append(ch)
                    atWordStart = true
                    afterConjunct = false
                    prevHadVowel = false
                    i++
                }
            }
        }
        return i
    }

    private data class DevaStep(val nextIndex: Int, val suppressed: Boolean, val emittedVowel: Boolean)

    private fun consumeDevaPostConsonant(
        text: String,
        pos: Int,
        out: StringBuilder,
        consonant: Char,
        atWordStart: Boolean,
        afterConjunct: Boolean,
        prevHadVowel: Boolean,
    ): DevaStep {
        val len = text.length
        if (pos < len && text[pos] == DEVA_HALANT) {
            return DevaStep(pos + 1, suppressed = true, emittedVowel = false)
        }
        if (pos < len) {
            val sign = devaVowelSign(text[pos])
            if (sign != null) {
                out.append(sign)
                return DevaStep(pos + 1, suppressed = false, emittedVowel = true)
            }
        }

        val followedByModifier = pos < len && (text[pos] == DEVA_ANUSVARA || text[pos] == DEVA_CHANDRABINDU || text[pos] == DEVA_VISARGA)
        if (followedByModifier) {
            out.append('a')
            return DevaStep(pos, suppressed = false, emittedVowel = true)
        }

        val isWordEnd = pos >= len || !isDevaWordChar(text[pos])
        if (isWordEnd) {
            val keepFinalA = atWordStart || (afterConjunct && consonant in DEVA_FINAL_CONJUNCT_GLIDES)
            if (keepFinalA) {
                out.append('a')
                return DevaStep(pos, suppressed = false, emittedVowel = true)
            }
            return DevaStep(pos, suppressed = false, emittedVowel = false)
        }

        // Medial schwa deletion: drop 'a' in V C _ C V (when not first, not after conjunct,
        // previous syllable had a vowel, and next consonant is not followed by halant and will carry a vowel).
        if (!atWordStart && !afterConjunct && prevHadVowel && shouldDropHindiMedialSchwa(text, pos)) {
            return DevaStep(pos, suppressed = false, emittedVowel = false)
        }

        out.append('a')
        return DevaStep(pos, suppressed = false, emittedVowel = true)
    }

    private fun shouldDropHindiMedialSchwa(text: String, nextPos: Int): Boolean {
        val len = text.length
        if (nextPos >= len || devaConsonant(text[nextPos]) == null) return false
        var afterNext = nextPos + 1
        if (afterNext < len && text[afterNext] == DEVA_NUKTA) afterNext++
        if (afterNext < len && text[afterNext] == DEVA_HALANT) return false
        if (afterNext < len && devaVowelSign(text[afterNext]) != null) return true
        // Also drop when next consonant is the penultimate bare consonant before a word-final bare consonant (e.g. धड़कन -> dharkan).
        if (afterNext < len && devaConsonant(text[afterNext]) != null) {
            var afterSecond = afterNext + 1
            if (afterSecond < len && text[afterSecond] == DEVA_NUKTA) afterSecond++
            if (afterSecond >= len || !isDevaWordChar(text[afterSecond])) {
                return true
            }
        }
        return false
    }

    private fun isDevaWordChar(ch: Char): Boolean =
        isDevanagari(ch) && ch !in '\u0964'..'\u096F'

    private val DEVA_LABIALS = setOf('\u092A', '\u092B', '\u092C', '\u092D', '\u092E') // प, फ, ब, भ, म
    private val DEVA_FINAL_CONJUNCT_GLIDES = setOf('\u092F', '\u0930', '\u0932', '\u0935') // य, र, ल, व

    private fun applyDevaNukta(ch: Char): Char = when (ch) {
        '\u0915' -> '\u0958' // क़
        '\u0916' -> '\u0959' // ख़
        '\u0917' -> '\u095A' // ग़
        '\u091C' -> '\u095B' // ज़
        '\u0921' -> '\u095C' // ड़
        '\u0922' -> '\u095D' // ढ़
        '\u092B' -> '\u095E' // फ़
        '\u092F' -> '\u095F' // य़
        else -> ch
    }

    private fun devaIndependentVowel(ch: Char): String? = when (ch) {
        '\u0905' -> "a" // अ
        '\u0906' -> "aa" // आ
        '\u0907' -> "i" // इ
        '\u0908' -> "i" // ई
        '\u0909' -> "u" // उ
        '\u090A' -> "u" // ऊ
        '\u090B' -> "ri" // ऋ
        '\u090D', '\u090E', '\u090F' -> "e" // ऍ, ऎ, ए
        '\u0910' -> "ai" // ऐ
        '\u0911', '\u0912', '\u0913' -> "o" // ऑ, ऒ, ओ
        '\u0914' -> "au" // औ
        else -> null
    }

    private fun devaConsonant(ch: Char): String? = when (ch) {
        '\u0915' -> "k" // क
        '\u0916' -> "kh" // ख
        '\u0917' -> "g" // ग
        '\u0918' -> "gh" // घ
        '\u0919' -> "ng" // ङ
        '\u091A' -> "ch" // च
        '\u091B' -> "chh" // छ
        '\u091C' -> "j" // ज
        '\u091D' -> "jh" // झ
        '\u091E' -> "n" // ञ
        '\u091F' -> "t" // ट
        '\u0920' -> "th" // ठ
        '\u0921' -> "d" // ड
        '\u0922' -> "dh" // ढ
        '\u0923' -> "n" // ण
        '\u0924' -> "t" // त
        '\u0925' -> "th" // थ
        '\u0926' -> "d" // द
        '\u0927' -> "dh" // ध
        '\u0928', '\u0929' -> "n" // न, ऩ
        '\u092A' -> "p" // प
        '\u092B' -> "ph" // फ
        '\u092C' -> "b" // ब
        '\u092D' -> "bh" // भ
        '\u092E' -> "m" // म
        '\u092F', '\u095F' -> "y" // य, य़
        '\u0930', '\u0931' -> "r" // र, ऱ
        '\u0932', '\u0933', '\u0934' -> "l" // ल, ळ, ऴ
        '\u0935' -> "v" // व
        '\u0936' -> "sh" // श
        '\u0937' -> "sh" // ष
        '\u0938' -> "s" // स
        '\u0939' -> "h" // ह
        '\u0958' -> "q" // क़
        '\u0959' -> "kh" // ख़
        '\u095A' -> "gh" // ग़
        '\u095B' -> "z" // ज़
        '\u095C' -> "r" // ड़
        '\u095D' -> "rh" // ढ़
        '\u095E' -> "f" // फ़
        else -> null
    }

    private fun devaVowelSign(ch: Char): String? = when (ch) {
        '\u093E' -> "a" // ा
        '\u093F' -> "i" // ि
        '\u0940' -> "i" // ी
        '\u0941' -> "u" // ु
        '\u0942' -> "u" // ू
        '\u0943', '\u0944' -> "ri" // ृ, ॄ
        '\u0945', '\u0946', '\u0947' -> "e" // ॅ, ॆ, े
        '\u0948' -> "ai" // ै
        '\u0949', '\u094A', '\u094B' -> "o" // ॉ, ॊ, ो
        '\u094C' -> "au" // ौ
        else -> null
    }

    // --- Urdu / Perso-Arabic (U+0600..U+06FF) ---

    private const val ARABIC_FATHATAN = '\u064B'
    private const val ARABIC_DAMMATAN = '\u064C'
    private const val ARABIC_KASRATAN = '\u064D'
    private const val ARABIC_FATHA = '\u064E'
    private const val ARABIC_DAMMA = '\u064F'
    private const val ARABIC_KASRA = '\u0650'
    private const val ARABIC_SHADDA = '\u0651'
    private const val ARABIC_SUKUN = '\u0652'
    private const val ARABIC_SUPERSCRIPT_ALEF = '\u0670'
    private const val URDU_DOACHASHMEE_HEH = '\u06BE'

    private fun transliterateArabicRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        var currentWordLength = 0
        var wordLetterCount = 0
        var lastEmittedWasVowel = false
        var lastConsonantUnit = ""
        var prevChar = '\u0000'

        while (i < len && isArabic(text[i])) {
            val ch = text[i]
            when {
                ch == '\u0640' -> {
                    // Tatweel / kashida: visual elongation only.
                    i++
                }
                ch == '\u060C' -> {
                    out.append(',')
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                ch == '\u061B' -> {
                    out.append(';')
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                ch == '\u061F' -> {
                    out.append('?')
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                ch == '\u06D4' -> {
                    out.append('.')
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                ch in '\u0660'..'\u0669' -> {
                    out.append(('0'.code + (ch.code - 0x0660)).toChar())
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                ch in '\u06F0'..'\u06F9' -> {
                    out.append(('0'.code + (ch.code - 0x06F0)).toChar())
                    wordLetterCount = 0
                    currentWordLength = 0
                    lastEmittedWasVowel = false
                    lastConsonantUnit = ""
                    prevChar = ch
                    i++
                }
                isArabicDiacritic(ch) -> {
                    val emitted = emitArabicDiacritic(ch, lastConsonantUnit, out)
                    if (emitted) lastEmittedWasVowel = true
                    prevChar = ch
                    i++
                }
                else -> {
                    val atWordStart = wordLetterCount == 0
                    if (atWordStart) currentWordLength = countArabicWordLetters(text, i)
                    val nextLetterPos = nextArabicNonDiacriticIndex(text, i + 1)
                    val nextLetter = if (nextLetterPos < len && isArabicLetter(text[nextLetterPos])) text[nextLetterPos] else '\u0000'
                    val isWordEnd = nextLetter == '\u0000'

                    val (mapped, isVowel, isConsonant) = mapArabicLetter(
                        ch = ch,
                        atWordStart = atWordStart,
                        isWordEnd = isWordEnd,
                        prevChar = prevChar,
                        nextLetter = nextLetter,
                        nextDirect = if (i + 1 < len) text[i + 1] else '\u0000',
                        wordLength = currentWordLength,
                    )

                    // Avoid doubling vowel when preceded by matching short diacritic (e.g. ُ + و -> u, ِ + ی -> i).
                    if (!isRedundantLongVowel(ch, prevChar, isVowel)) {
                        out.append(mapped)
                    }

                    if (isConsonant) {
                        lastConsonantUnit = mapped
                    } else if (isVowel) {
                        lastConsonantUnit = ""
                    }

                    // Consume any immediately following diacritics on this letter, always applying shadda before vowel harakat.
                    var j = i + 1
                    var sawExplicitDiacritic = false
                    var sawVowelDiacritic = false
                    var sawShadda = false
                    val diacriticsStart = j
                    while (j < len && isArabicDiacritic(text[j])) {
                        sawExplicitDiacritic = true
                        if (text[j] == ARABIC_SHADDA) sawShadda = true
                        prevChar = text[j]
                        j++
                    }
                    if (sawShadda) {
                        emitArabicDiacritic(ARABIC_SHADDA, lastConsonantUnit, out)
                    }
                    for (k in diacriticsStart until j) {
                        if (text[k] != ARABIC_SHADDA && emitArabicDiacritic(text[k], lastConsonantUnit, out)) {
                            sawVowelDiacritic = true
                        }
                    }

                    // Gentle default 'a' insertion for unvocalized Urdu/Arabic consonants so lyrics stay singable.
                    if (isConsonant && !sawExplicitDiacritic && !isWordEnd && nextLetter != URDU_DOACHASHMEE_HEH) {
                        val nextAfter = nextArabicLetterAfter(text, nextLetterPos)
                        val nextIsVowelLetter = isArabicActingAsVowel(
                            ch = nextLetter,
                            nextAfter = nextAfter,
                            isWordEnd = nextAfter == '\u0000',
                            wordLength = currentWordLength,
                        )
                        val nextIsYaaGlide = (nextLetter == '\u06CC' || nextLetter == '\u064A') && nextAfter in ARABIC_VOWEL_FOLLOWERS
                        val nextIsKhwabWaw = ch == '\u062E' && nextLetter == '\u0648'
                        if (!nextIsVowelLetter && !nextIsYaaGlide && !nextIsKhwabWaw) {
                            val shouldInsertShortA = atWordStart || !lastEmittedWasVowel
                            if (shouldInsertShortA) {
                                out.append('a')
                                lastEmittedWasVowel = true
                            } else {
                                lastEmittedWasVowel = false
                            }
                        } else {
                            lastEmittedWasVowel = false
                        }
                    } else {
                        lastEmittedWasVowel = isVowel || sawVowelDiacritic
                    }

                    if (!sawExplicitDiacritic) {
                        prevChar = ch
                    }
                    wordLetterCount++
                    i = j
                }
            }
        }
        return i
    }

    private data class ArabicMapped(val text: String, val isVowel: Boolean, val isConsonant: Boolean)

    private fun mapArabicLetter(
        ch: Char,
        atWordStart: Boolean,
        isWordEnd: Boolean,
        prevChar: Char,
        nextLetter: Char,
        nextDirect: Char,
        wordLength: Int,
    ): ArabicMapped = when (ch) {
        '\u0622' -> ArabicMapped("aa", isVowel = true, isConsonant = false) // آ
        '\u0623', '\u0671' -> ArabicMapped("a", isVowel = true, isConsonant = false) // أ, ٱ
        '\u0625' -> ArabicMapped("i", isVowel = true, isConsonant = false) // إ
        '\u0627' -> {
            // Word-initial alef carries the following harakat if present (e.g. اُردو -> urdu).
            if (atWordStart && isArabicVowelDiacritic(nextDirect)) {
                ArabicMapped("", isVowel = false, isConsonant = false)
            } else {
                ArabicMapped("a", isVowel = true, isConsonant = false)
            }
        }
        '\u0628' -> ArabicMapped("b", isVowel = false, isConsonant = true) // ب
        '\u067E' -> ArabicMapped("p", isVowel = false, isConsonant = true) // پ (Urdu)
        '\u062A', '\u0679' -> ArabicMapped("t", isVowel = false, isConsonant = true) // ت, ٹ (Urdu)
        '\u062B' -> ArabicMapped("s", isVowel = false, isConsonant = true) // ث
        '\u062C' -> ArabicMapped("j", isVowel = false, isConsonant = true) // ج
        '\u0686' -> ArabicMapped("ch", isVowel = false, isConsonant = true) // چ (Urdu)
        '\u062D' -> ArabicMapped("h", isVowel = false, isConsonant = true) // ح
        '\u062E' -> ArabicMapped("kh", isVowel = false, isConsonant = true) // خ
        '\u062F', '\u0688' -> ArabicMapped("d", isVowel = false, isConsonant = true) // د, ڈ (Urdu)
        '\u0630' -> ArabicMapped("z", isVowel = false, isConsonant = true) // ذ
        '\u0631', '\u0691' -> ArabicMapped("r", isVowel = false, isConsonant = true) // ر, ڑ (Urdu)
        '\u0632' -> ArabicMapped("z", isVowel = false, isConsonant = true) // ز
        '\u0698' -> ArabicMapped("zh", isVowel = false, isConsonant = true) // ژ (Urdu)
        '\u0633', '\u0635' -> ArabicMapped("s", isVowel = false, isConsonant = true) // س, ص
        '\u0634' -> ArabicMapped("sh", isVowel = false, isConsonant = true) // ش
        '\u0636', '\u0638' -> ArabicMapped("z", isVowel = false, isConsonant = true) // ض, ظ
        '\u0637' -> ArabicMapped("t", isVowel = false, isConsonant = true) // ط
        '\u0639' -> {
            // Ain: silent when adjacent to vowel/diacritic, otherwise 'a'.
            if (isArabicVowelDiacritic(nextDirect) || nextLetter in ARABIC_VOWEL_FOLLOWERS) {
                ArabicMapped("", isVowel = false, isConsonant = false)
            } else {
                ArabicMapped("a", isVowel = true, isConsonant = false)
            }
        }
        '\u063A' -> ArabicMapped("gh", isVowel = false, isConsonant = true) // غ
        '\u0641' -> ArabicMapped("f", isVowel = false, isConsonant = true) // ف
        '\u0642' -> ArabicMapped("q", isVowel = false, isConsonant = true) // ق
        '\u0643', '\u06A9' -> ArabicMapped("k", isVowel = false, isConsonant = true) // ك, ک (Urdu)
        '\u06AF' -> ArabicMapped("g", isVowel = false, isConsonant = true) // گ (Urdu)
        '\u0644' -> ArabicMapped("l", isVowel = false, isConsonant = true) // ل
        '\u0645' -> ArabicMapped("m", isVowel = false, isConsonant = true) // م
        '\u0646', '\u06BA' -> ArabicMapped("n", isVowel = false, isConsonant = true) // ن, ں (Urdu noon ghunna)
        '\u0648' -> {
            // Waw: 'w' word-initially or before a long vowel (e.g. آواز -> aawaz, ہوا -> hawa); 'o'/'u' otherwise.
            val asConsonant = atWordStart || nextLetter in ARABIC_VOWEL_FOLLOWERS
            if (asConsonant) {
                ArabicMapped("w", isVowel = false, isConsonant = true)
            } else {
                ArabicMapped("o", isVowel = true, isConsonant = false)
            }
        }
        '\u0647', '\u06C1', '\u0629', '\u06C3' -> {
            // Urdu chhoti he (ہ): word-final after a consonant in 3+ letter words reads as 'a' (ستارہ -> sitara).
            val readsAsFinalA = isWordEnd && wordLength >= 3 && prevChar != '\u0627' && prevChar != '\u0622'
            if (readsAsFinalA) {
                ArabicMapped("a", isVowel = true, isConsonant = false)
            } else {
                ArabicMapped("h", isVowel = false, isConsonant = true)
            }
        }
        URDU_DOACHASHMEE_HEH -> ArabicMapped("h", isVowel = false, isConsonant = true) // ھ (Urdu aspiration)
        '\u06CC', '\u064A', '\u0649' -> {
            val asConsonant = atWordStart || nextLetter in ARABIC_VOWEL_FOLLOWERS
            if (asConsonant) {
                ArabicMapped("y", isVowel = false, isConsonant = true)
            } else {
                ArabicMapped("i", isVowel = true, isConsonant = false)
            }
        }
        '\u06D2' -> ArabicMapped("e", isVowel = true, isConsonant = false) // ے (Urdu bari ye)
        '\u0624' -> ArabicMapped("o", isVowel = true, isConsonant = false) // ؤ
        '\u0626' -> ArabicMapped("i", isVowel = true, isConsonant = false) // ئ
        '\u06C2' -> ArabicMapped("e", isVowel = true, isConsonant = false) // ۂ
        '\u0621' -> ArabicMapped("", isVowel = false, isConsonant = false) // ء
        else -> ArabicMapped(ch.toString(), isVowel = false, isConsonant = false)
    }

    private fun emitArabicDiacritic(ch: Char, lastConsonantUnit: String, out: StringBuilder): Boolean = when (ch) {
        ARABIC_FATHA, ARABIC_SUPERSCRIPT_ALEF -> {
            out.append('a')
            true
        }
        ARABIC_KASRA -> {
            out.append('i')
            true
        }
        ARABIC_DAMMA -> {
            out.append('u')
            true
        }
        ARABIC_FATHATAN -> {
            out.append("an")
            true
        }
        ARABIC_KASRATAN -> {
            out.append("in")
            true
        }
        ARABIC_DAMMATAN -> {
            out.append("un")
            true
        }
        ARABIC_SHADDA -> {
            if (lastConsonantUnit.isNotEmpty()) out.append(lastConsonantUnit)
            false
        }
        ARABIC_SUKUN -> false
        else -> false
    }

    private fun isRedundantLongVowel(ch: Char, prevChar: Char, isVowel: Boolean): Boolean {
        if (!isVowel) return false
        return when (ch) {
            '\u0648' -> prevChar == ARABIC_DAMMA
            '\u06CC', '\u064A' -> prevChar == ARABIC_KASRA
            '\u0627' -> prevChar == ARABIC_FATHA
            else -> false
        }
    }

    private fun isArabicDiacritic(ch: Char): Boolean =
        ch in '\u064B'..'\u065F' || ch == ARABIC_SUPERSCRIPT_ALEF

    private fun isArabicVowelDiacritic(ch: Char): Boolean = when (ch) {
        ARABIC_FATHA, ARABIC_KASRA, ARABIC_DAMMA, ARABIC_FATHATAN, ARABIC_KASRATAN, ARABIC_DAMMATAN, ARABIC_SUPERSCRIPT_ALEF -> true
        else -> false
    }

    private fun isArabicLetter(ch: Char): Boolean {
        if (!isArabic(ch) || isArabicDiacritic(ch)) return false
        if (ch in '\u0660'..'\u0669' || ch in '\u06F0'..'\u06F9') return false
        return ch != '\u0640' && ch != '\u060C' && ch != '\u061B' && ch != '\u061F' && ch != '\u06D4'
    }

    private fun isArabicActingAsVowel(ch: Char, nextAfter: Char, isWordEnd: Boolean, wordLength: Int): Boolean = when (ch) {
        '\u0627', '\u0622', '\u0623', '\u0625', '\u0671', '\u06D2', '\u0624', '\u0626', '\u06C2' -> true
        '\u0648', '\u06CC', '\u064A', '\u0649' -> nextAfter !in ARABIC_VOWEL_FOLLOWERS
        '\u0647', '\u06C1', '\u0629', '\u06C3' -> isWordEnd && wordLength >= 3
        else -> false
    }

    private fun nextArabicNonDiacriticIndex(text: String, from: Int): Int {
        var idx = from
        while (idx < text.length && isArabicDiacritic(text[idx])) idx++
        return idx
    }

    private fun nextArabicLetterAfter(text: String, pos: Int): Char {
        if (pos >= text.length) return '\u0000'
        val idx = nextArabicNonDiacriticIndex(text, pos + 1)
        return if (idx < text.length && isArabicLetter(text[idx])) text[idx] else '\u0000'
    }

    private fun countArabicWordLetters(text: String, wordStart: Int): Int {
        var count = 0
        var idx = wordStart
        while (idx < text.length && isArabic(text[idx])) {
            val ch = text[idx]
            if (isArabicLetter(ch)) {
                count++
            } else if (!isArabicDiacritic(ch) && ch != '\u0640') {
                break
            }
            idx++
        }
        return count
    }

    private val ARABIC_VOWEL_FOLLOWERS = setOf('\u0627', '\u0622', '\u0648', '\u06CC', '\u064A', '\u06D2')

    // --- Japanese Hiragana (U+3040..U+309F) & Katakana (U+30A0..U+30FF) ---

    private fun transliterateKanaRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        while (i < len && isKana(text[i])) {
            val ch = text[i]
            when (ch) {
                '\u30FB' -> {
                    // Katakana middle dot.
                    out.append(' ')
                    i++
                }
                '\u30FC' -> {
                    // Prolonged sound mark (chōonpu): repeat preceding vowel.
                    val last = if (out.isNotEmpty()) out[out.length - 1] else '\u0000'
                    if (last == 'a' || last == 'i' || last == 'u' || last == 'e' || last == 'o') {
                        out.append(last)
                    } else {
                        out.append('-')
                    }
                    i++
                }
                '\u3063', '\u30C3' -> {
                    // Small tsu (っ / ッ): geminate next syllable's initial consonant.
                    val nextRoman = if (i + 1 < len && isKana(text[i + 1])) peekKanaSyllable(text, i + 1) else null
                    if (nextRoman != null && nextRoman.isNotEmpty()) {
                        when {
                            nextRoman.startsWith("ch") -> out.append('t') // Hepburn: っち -> tchi, っちゃ -> tcha
                            nextRoman[0] !in LATIN_VOWELS -> out.append(nextRoman[0])
                        }
                    }
                    i++
                }
                else -> {
                    val h1 = toHiragana(ch)
                    // Check two-character digraph (yōon / modern loanword digraphs).
                    if (i + 1 < len && isKana(text[i + 1])) {
                        val h2 = toHiragana(text[i + 1])
                        val digraph = kanaDigraph(h1, h2)
                        if (digraph != null) {
                            out.append(digraph)
                            i += 2
                            continue
                        }
                    }
                    // Syllabic 'n' (ん / ン) gets an apostrophe before a vowel or 'y' to avoid ambiguity.
                    if (h1 == '\u3093') {
                        out.append('n')
                        val nextRoman = if (i + 1 < len && isKana(text[i + 1])) peekKanaSyllable(text, i + 1) else null
                        if (nextRoman != null && nextRoman.isNotEmpty() && (nextRoman[0] in LATIN_VOWELS || nextRoman[0] == 'y')) {
                            out.append('\'')
                        }
                        i++
                        continue
                    }
                    val single = kanaSingle(h1)
                    if (single != null) {
                        out.append(single)
                    } else {
                        out.append(ch)
                    }
                    i++
                }
            }
        }
        return i
    }

    private fun peekKanaSyllable(text: String, index: Int): String? {
        val ch = text[index]
        if (ch == '\u3063' || ch == '\u30C3' || ch == '\u30FC' || ch == '\u30FB') return null
        val h1 = toHiragana(ch)
        if (index + 1 < text.length && isKana(text[index + 1])) {
            val digraph = kanaDigraph(h1, toHiragana(text[index + 1]))
            if (digraph != null) return digraph
        }
        return kanaSingle(h1)
    }

    private fun toHiragana(ch: Char): Char =
        if (ch in '\u30A1'..'\u30F6') (ch.code - 0x60).toChar() else ch

    private fun kanaDigraph(h1: Char, h2: Char): String? = when ((h1.code shl 16) or h2.code) {
        0x304D3083 -> "kya" // きゃ
        0x304D3085 -> "kyu" // きゅ
        0x304D3087 -> "kyo" // きょ
        0x30573083 -> "sha" // しゃ
        0x30573085 -> "shu" // しゅ
        0x30573087 -> "sho" // しょ
        0x30573047 -> "she" // しぇ
        0x30613083 -> "cha" // ちゃ
        0x30613085 -> "chu" // ちゅ
        0x30613087 -> "cho" // ちょ
        0x30613047 -> "che" // ちぇ
        0x306B3083 -> "nya" // にゃ
        0x306B3085 -> "nyu" // にゅ
        0x306B3087 -> "nyo" // にょ
        0x30723083 -> "hya" // ひゃ
        0x30723085 -> "hyu" // ひゅ
        0x30723087 -> "hyo" // ひょ
        0x307F3083 -> "mya" // みゃ
        0x307F3085 -> "myu" // みゅ
        0x307F3087 -> "myo" // みょ
        0x308A3083 -> "rya" // りゃ
        0x308A3085 -> "ryu" // りゅ
        0x308A3087 -> "ryo" // りょ
        0x304E3083 -> "gya" // ぎゃ
        0x304E3085 -> "gyu" // ぎゅ
        0x304E3087 -> "gyo" // ぎょ
        0x30583083 -> "ja" // じゃ
        0x30583085 -> "ju" // じゅ
        0x30583087 -> "jo" // じょ
        0x30583047 -> "je" // じぇ
        0x30623083 -> "ja" // ぢゃ
        0x30623085 -> "ju" // ぢゅ
        0x30623087 -> "jo" // ぢょ
        0x30733083 -> "bya" // びゃ
        0x30733085 -> "byu" // びゅ
        0x30733087 -> "byo" // びょ
        0x30743083 -> "pya" // ぴゃ
        0x30743085 -> "pyu" // ぴゅ
        0x30743087 -> "pyo" // ぴょ
        0x30753041 -> "fa" // ふぁ
        0x30753043 -> "fi" // ふぃ
        0x30753047 -> "fe" // ふぇ
        0x30753049 -> "fo" // ふぉ
        0x30663043 -> "ti" // てぃ
        0x30663085 -> "tyu" // てゅ
        0x30673043 -> "di" // でぃ
        0x30673085 -> "dyu" // でゅ
        0x30683045 -> "tu" // とぅ
        0x30693045 -> "du" // どぅ
        0x30463043 -> "wi" // うぃ
        0x30463047 -> "we" // うぇ
        0x30463049 -> "wo" // うぉ
        0x30643041 -> "tsa" // つぁ
        0x30643043 -> "tsi" // つぃ
        0x30643047 -> "tse" // つぇ
        0x30643049 -> "tso" // つぉ
        0x30943041 -> "va" // ゔぁ
        0x30943043 -> "vi" // ゔぃ
        0x30943047 -> "ve" // ゔぇ
        0x30943049 -> "vo" // ゔぉ
        else -> null
    }

    private fun kanaSingle(h: Char): String? = when (h) {
        '\u3042', '\u3041' -> "a"
        '\u3044', '\u3043' -> "i"
        '\u3046', '\u3045' -> "u"
        '\u3048', '\u3047' -> "e"
        '\u304A', '\u3049' -> "o"
        '\u304B', '\u3095' -> "ka"
        '\u304D' -> "ki"
        '\u304F' -> "ku"
        '\u3051', '\u3096' -> "ke"
        '\u3053' -> "ko"
        '\u3055' -> "sa"
        '\u3057' -> "shi"
        '\u3059' -> "su"
        '\u305B' -> "se"
        '\u305D' -> "so"
        '\u305F' -> "ta"
        '\u3061' -> "chi"
        '\u3064' -> "tsu"
        '\u3066' -> "te"
        '\u3068' -> "to"
        '\u306A' -> "na"
        '\u306B' -> "ni"
        '\u306C' -> "nu"
        '\u306D' -> "ne"
        '\u306E' -> "no"
        '\u306F' -> "ha"
        '\u3072' -> "hi"
        '\u3075' -> "fu"
        '\u3078' -> "he"
        '\u307B' -> "ho"
        '\u307E' -> "ma"
        '\u307F' -> "mi"
        '\u3080' -> "mu"
        '\u3081' -> "me"
        '\u3082' -> "mo"
        '\u3084', '\u3083' -> "ya"
        '\u3086', '\u3085' -> "yu"
        '\u3088', '\u3087' -> "yo"
        '\u3089' -> "ra"
        '\u308A' -> "ri"
        '\u308B' -> "ru"
        '\u308C' -> "re"
        '\u308D' -> "ro"
        '\u308F', '\u308E' -> "wa"
        '\u3090' -> "wi"
        '\u3091' -> "we"
        '\u3092' -> "o"
        '\u3093' -> "n"
        '\u304C' -> "ga"
        '\u304E' -> "gi"
        '\u3050' -> "gu"
        '\u3052' -> "ge"
        '\u3054' -> "go"
        '\u3056' -> "za"
        '\u3058' -> "ji"
        '\u305A' -> "zu"
        '\u305C' -> "ze"
        '\u305E' -> "zo"
        '\u3060' -> "da"
        '\u3062' -> "ji"
        '\u3065' -> "zu"
        '\u3067' -> "de"
        '\u3069' -> "do"
        '\u3070' -> "ba"
        '\u3073' -> "bi"
        '\u3076' -> "bu"
        '\u3079' -> "be"
        '\u307C' -> "bo"
        '\u3071' -> "pa"
        '\u3074' -> "pi"
        '\u3077' -> "pu"
        '\u307A' -> "pe"
        '\u307D' -> "po"
        '\u3094' -> "vu"
        else -> null
    }

    // --- Korean Hangul (U+AC00..U+D7A3) ---

    private const val HANGUL_BASE = 0xAC00
    private const val HANGUL_N_COUNT = 588 // 21 medials * 28 finals
    private const val HANGUL_T_COUNT = 28

    private val HANGUL_INITIALS = arrayOf(
        "g", "kk", "n", "d", "tt", "r", "m", "b", "pp",
        "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h",
    )

    private val HANGUL_MEDIALS = arrayOf(
        "a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae",
        "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i",
    )

    private val HANGUL_FINALS = arrayOf(
        "", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l",
        "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t",
    )

    // Liaison sound when a final consonant precedes silent initial ㅇ (index 11).
    private val HANGUL_FINAL_LIAISON = arrayOf(
        "", "g", "kk", "ks", "n", "nj", "n", "d", "r", "lg", "lm", "lb", "ls", "lt",
        "lp", "r", "m", "b", "ps", "s", "ss", "ng", "j", "ch", "k", "t", "p", "",
    )

    private fun transliterateHangulRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        var prevFinal = 0

        while (i < len && isHangul(text[i])) {
            val ch = text[i]
            if (ch in '\uAC00'..'\uD7A3') {
                val offset = ch.code - HANGUL_BASE
                val lIndex = offset / HANGUL_N_COUNT
                val vIndex = (offset % HANGUL_N_COUNT) / HANGUL_T_COUNT
                val tIndex = offset % HANGUL_T_COUNT

                // Apply natural Revised Romanization boundary adjustments (ㄹ+ㄹ -> ll).
                val initial = if (prevFinal == 8 && lIndex == 5) "l" else HANGUL_INITIALS[lIndex]
                out.append(initial)
                out.append(HANGUL_MEDIALS[vIndex])

                val nextCh = if (i + 1 < len) text[i + 1] else '\u0000'
                val nextInitial = if (nextCh in '\uAC00'..'\uD7A3') (nextCh.code - HANGUL_BASE) / HANGUL_N_COUNT else -1
                val finalRoman = when {
                    tIndex == 0 -> ""
                    nextInitial == 11 -> HANGUL_FINAL_LIAISON[tIndex] // Liaison into vowel-initial syllable
                    tIndex == 17 && (nextInitial == 2 || nextInitial == 6) -> "m" // ㅂ + ㄴ/ㅁ -> mn/mm (합니다 -> hamnida)
                    tIndex == 1 && (nextInitial == 2 || nextInitial == 6) -> "ng" // ㄱ + ㄴ/ㅁ -> ngn/ngm
                    tIndex == 4 && nextInitial == 5 -> "l" // ㄴ + ㄹ -> ll
                    else -> HANGUL_FINALS[tIndex]
                }
                out.append(finalRoman)
                prevFinal = tIndex
            } else {
                out.append(hangulCompatJamo(ch))
                prevFinal = 0
            }
            i++
        }
        return i
    }

    private fun hangulCompatJamo(ch: Char): String = when (ch) {
        '\u3131' -> "k"
        '\u3132' -> "kk"
        '\u3134' -> "n"
        '\u3137' -> "d"
        '\u3139' -> "r"
        '\u3141' -> "m"
        '\u3142' -> "b"
        '\u3145' -> "s"
        '\u3147' -> ""
        '\u3148' -> "j"
        '\u314A' -> "ch"
        '\u314B' -> "k"
        '\u314C' -> "t"
        '\u314D' -> "p"
        '\u314E' -> "h"
        '\u314F' -> "a"
        '\u3153' -> "eo"
        '\u3157' -> "o"
        '\u315C' -> "u"
        '\u3160' -> "yu"
        '\u3161' -> "eu"
        '\u3163' -> "i"
        else -> ch.toString()
    }

    // --- Cyrillic (U+0400..U+04FF) ---

    private fun transliterateCyrillicRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start
        val len = text.length
        while (i < len && isCyrillic(text[i])) {
            val ch = text[i]
            val prev = if (i > 0) text[i - 1] else '\u0000'
            val next = if (i + 1 < len) text[i + 1] else '\u0000'
            val lower = ch.lowercaseChar()
            val isUpper = ch != lower
            val afterVowelOrSign = !isCyrillic(prev) || prev.lowercaseChar() in CYRILLIC_IOTATING_PREDECESSORS
            val base = cyrillicLower(lower, afterVowelOrSign)
            if (base != null) {
                if (!isUpper || base.isEmpty()) {
                    out.append(base)
                } else {
                    val allCapsWord = (isCyrillic(next) && next.isUpperCase()) || (!isCyrillic(next) && isCyrillic(prev) && prev.isUpperCase())
                    if (allCapsWord) {
                        out.append(base.uppercase())
                    } else {
                        out.append(base[0].uppercaseChar())
                        if (base.length > 1) out.append(base, 1, base.length)
                    }
                }
            } else {
                out.append(ch)
            }
            i++
        }
        return i
    }

    private val CYRILLIC_IOTATING_PREDECESSORS = setOf(
        'а', 'е', 'ё', 'и', 'о', 'у', 'ы', 'э', 'ю', 'я', 'ь', 'ъ', 'і', 'ї', 'є',
    )

    private fun cyrillicLower(ch: Char, iotateE: Boolean): String? = when (ch) {
        'а' -> "a"
        'б' -> "b"
        'в' -> "v"
        'г' -> "g"
        'д' -> "d"
        'е' -> if (iotateE) "ye" else "e"
        'ё' -> "yo"
        'ж' -> "zh"
        'з' -> "z"
        'и' -> "i"
        'й' -> "y"
        'к' -> "k"
        'л' -> "l"
        'м' -> "m"
        'н' -> "n"
        'о' -> "o"
        'п' -> "p"
        'р' -> "r"
        'с' -> "s"
        'т' -> "t"
        'у' -> "u"
        'ф' -> "f"
        'х' -> "kh"
        'ц' -> "ts"
        'ч' -> "ch"
        'ш' -> "sh"
        'щ' -> "shch"
        'ъ' -> ""
        'ы' -> "y"
        'ь' -> ""
        'э' -> "e"
        'ю' -> "yu"
        'я' -> "ya"
        // Ukrainian, Belarusian, and South Slavic Cyrillic extensions
        'і' -> "i"
        'ї' -> "yi"
        'є' -> "ye"
        'ґ' -> "g"
        'ў' -> "w"
        'ђ' -> "dj"
        'ј' -> "j"
        'љ' -> "lj"
        'њ' -> "nj"
        'ћ' -> "c"
        'џ' -> "dz"
        'ѓ' -> "gj"
        'ќ' -> "kj"
        'ѕ' -> "dz"
        else -> null
    }

    private val LATIN_VOWELS = setOf('a', 'e', 'i', 'o', 'u')
}
