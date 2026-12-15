package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics

object LyricsTransliterator {
    fun hasTransliterableScript(text: String): Boolean = text.any { isBangla(it) || isDeva(it) || isArabic(it) || isKana(it) || isHangul(it) || isCyrillic(it) }

    fun transliterateLine(text: String): String? {
        if (!hasTransliterableScript(text)) return null
        val out = StringBuilder(text.length + text.length / 2)
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            i = when {
                isBangla(ch) -> banglaRun(text, i, out)
                isDeva(ch) -> devaRun(text, i, out)
                isArabic(ch) -> arabicRun(text, i, out)
                isKana(ch) -> kanaRun(text, i, out)
                isHangul(ch) -> hangulRun(text, i, out)
                isCyrillic(ch) -> cyrillicRun(text, i, out)
                else -> { out.append(ch); i + 1 }
            }
        }
        return out.toString()
    }

    fun transliterate(lyrics: Lyrics): List<String?> = lyrics.lines.map { transliterateLine(it.text) }

    private fun isBangla(c: Char) = c in '\u0980'..'\u09FF'
    private fun isDeva(c: Char) = c in '\u0900'..'\u097F'
    private fun isArabic(c: Char) = c in '\u0600'..'\u06FF'
    private fun isKana(c: Char) = c in '\u3040'..'\u309F' || c in '\u30A0'..'\u30FF'
    private fun isHangul(c: Char) = c in '\uAC00'..'\uD7A3' || c in '\u3131'..'\u3163'
    private fun isCyrillic(c: Char) = c in '\u0400'..'\u04FF'

    private fun charMap(spec: String): Map<Char, String> = buildMap {
        for (entry in spec.split(' ')) {
            val eq = entry.indexOf('=')
            val v = entry.substring(eq + 1)
            for (k in 0 until eq) put(entry[k], v)
        }
    }

    private val LATIN_VOWELS = setOf('a', 'e', 'i', 'o', 'u')

    // --- Bangla ---
    private val BANGLA_LABIAL_OR_DENTAL_B = setOf('\u09AE', '\u09AC', '\u09A6')
    private val BANGLA_IND_VOWELS = charMap("\u0985\u0993=o \u0986=a \u0987\u0988=i \u0989\u098A=u \u098B=ri \u098F=e \u0990=oi \u0994=ou")
    private val BANGLA_CONSONANTS = charMap(
        "\u0995=k \u0996=kh \u0997=g \u0998=gh \u0999=ng \u099A=ch \u099B=chh \u099C\u09AF=j \u099D=jh \u099E\u09A3\u09A8=n " +
            "\u099F\u09A4=t \u09A0\u09A5=th \u09A1\u09A6=d \u09A2\u09A7=dh \u09AA=p \u09AB=ph \u09AC=b \u09AD=bh \u09AE=m " +
            "\u09B0\u09DC\u09F0=r \u09B2=l \u09B6\u09B7=sh \u09B8=s \u09B9=h \u09DD=rh \u09DF=y \u09F1=w",
    )
    private val BANGLA_VOWEL_SIGNS = charMap("\u09BE=a \u09BF\u09C0=i \u09C1\u09C2=u \u09C3\u09C4=ri \u09C7=e \u09C8=oi \u09CB=o \u09CC=ou")
    private fun isBanglaWord(c: Char) = isBangla(c) && c !in '\u09E6'..'\u09EF' && c != '\u09F7' && c != '\u09FB'

    private fun banglaRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length
        var atStart = true; var afterConj = false; var prevCons = '\u0000'; var afterVisarga = false
        while (i < len && isBangla(text[i])) {
            val ch = text[i]
            val simple = when {
                ch in '\u09E6'..'\u09EF' -> ('0'.code + (ch.code - 0x09E6)).toChar().toString()
                ch == '\u0982' -> "ng"
                ch == '\u0983' -> "h"
                ch == '\u0981' -> "n"
                ch == '\u09CE' -> "t"
                else -> BANGLA_IND_VOWELS[ch] ?: BANGLA_VOWEL_SIGNS[ch]
            }
            when {
                simple != null -> { out.append(simple); atStart = false; afterConj = false; afterVisarga = ch == '\u0983'; i++ }
                ch in BANGLA_CONSONANTS -> {
                    val isKkh = !afterConj && i + 2 < len && text[i + 1] == '\u09CD' && ch == '\u0995' && text[i + 2] == '\u09B7'
                    val isGy = !afterConj && i + 2 < len && text[i + 1] == '\u09CD' && ch == '\u099C' && text[i + 2] == '\u099E'
                    val eff: Char; var pos: Int; val onlyLetter: Boolean; val keepFinalO: Boolean; val conjCtx: Boolean
                    if (isKkh || isGy) {
                        out.append(if (isKkh) (if (atStart) "kh" else "kkh") else "gy")
                        eff = text[i + 2]; pos = i + 3; onlyLetter = false; keepFinalO = true; conjCtx = true
                    } else {
                        i++
                        eff = if (i < len && text[i] == '\u09BC') {
                            i++
                            when (ch) { '\u09A1' -> '\u09DC'; '\u09A2' -> '\u09DD'; '\u09AF' -> '\u09DF'; else -> ch }
                        } else {
                            ch
                        }
                        out.append(
                            when {
                                afterConj && eff == '\u09AF' -> "y"
                                afterConj && eff == '\u09AC' && prevCons !in BANGLA_LABIAL_OR_DENTAL_B -> "w"
                                else -> BANGLA_CONSONANTS[eff].orEmpty()
                            },
                        )
                        pos = i; onlyLetter = atStart && (i >= len || !isBanglaWord(text[i]))
                        keepFinalO = afterConj || afterVisarga || eff == '\u09B9'; conjCtx = afterConj
                    }
                    var suppressed = false
                    val next = if (pos < len) text[pos] else '\u0000'
                    when {
                        next == '\u09CD' -> { pos++; suppressed = true }
                        next == '\u09C7' && pos + 1 < len && (text[pos + 1] == '\u09BE' || text[pos + 1] == '\u09D7') -> {
                            out.append(if (text[pos + 1] == '\u09BE') "o" else "ou"); pos += 2
                        }
                        next in BANGLA_VOWEL_SIGNS -> { out.append(BANGLA_VOWEL_SIGNS[next]); pos++ }
                        else -> {
                            val mod = next == '\u0982' || next == '\u0981' || next == '\u0983'
                            if (mod || (pos < len && isBanglaWord(next)) || onlyLetter || conjCtx || keepFinalO) out.append('o')
                        }
                    }
                    i = pos; atStart = false; afterConj = suppressed; prevCons = eff; afterVisarga = false
                }
                ch == '\u09CD' || ch == '\u09BC' -> i++
                else -> { out.append(ch); atStart = true; afterConj = false; afterVisarga = false; i++ }
            }
        }
        return i
    }

    // --- Devanagari / Hindi ---
    private val DEVA_LABIALS = setOf('\u092A', '\u092B', '\u092C', '\u092D', '\u092E')
    private val DEVA_GLIDES = setOf('\u092F', '\u0930', '\u0932', '\u0935')
    private val DEVA_NUKTA = mapOf(
        '\u0915' to '\u0958', '\u0916' to '\u0959', '\u0917' to '\u095A', '\u091C' to '\u095B',
        '\u0921' to '\u095C', '\u0922' to '\u095D', '\u092B' to '\u095E', '\u092F' to '\u095F',
    )
    private val DEVA_IND_VOWELS = charMap("\u0905=a \u0906=aa \u0907\u0908=i \u0909\u090A=u \u090B=ri \u090D\u090E\u090F=e \u0910=ai \u0911\u0912\u0913=o \u0914=au")
    private val DEVA_CONSONANTS = charMap(
        "\u0915=k \u0916\u0959=kh \u0917=g \u0918\u095A=gh \u0919=ng \u091A=ch \u091B=chh \u091C=j \u091D=jh \u091E\u0923\u0928\u0929=n " +
            "\u091F\u0924=t \u0920\u0925=th \u0921\u0926=d \u0922\u0927=dh \u092A=p \u092B=ph \u092C=b \u092D=bh \u092E=m " +
            "\u092F\u095F=y \u0930\u0931\u095C=r \u0932\u0933\u0934=l \u0935=v \u0936\u0937=sh \u0938=s \u0939=h \u0958=q \u095B=z \u095D=rh \u095E=f",
    )
    private val DEVA_VOWEL_SIGNS = charMap("\u093E=a \u093F\u0940=i \u0941\u0942=u \u0943\u0944=ri \u0945\u0946\u0947=e \u0948=ai \u0949\u094A\u094B=o \u094C=au")
    private fun isDevaWord(c: Char) = isDeva(c) && c !in '\u0964'..'\u096F'

    private fun devaRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length
        var atStart = true; var afterConj = false; var prevVowel = false
        while (i < len && isDeva(text[i])) {
            val ch = text[i]
            val vowel = DEVA_IND_VOWELS[ch] ?: DEVA_VOWEL_SIGNS[ch]
            when {
                ch == '\u0964' || ch == '\u0965' -> { out.append('.'); atStart = true; afterConj = false; prevVowel = false; i++ }
                ch == '\u093D' -> { out.append('\''); i++ }
                ch in '\u0966'..'\u096F' || ch == '\u0950' || ch == '\u0902' || ch == '\u0901' || ch == '\u0903' -> {
                    out.append(
                        when {
                            ch in '\u0966'..'\u096F' -> ('0'.code + (ch.code - 0x0966)).toChar().toString()
                            ch == '\u0950' -> "om"
                            ch == '\u0902' -> if (i + 1 < len && text[i + 1] in DEVA_LABIALS) "m" else "n"
                            ch == '\u0901' -> "n"
                            else -> "h"
                        },
                    )
                    atStart = false; afterConj = false; prevVowel = false; i++
                }
                vowel != null -> { out.append(vowel); atStart = false; afterConj = false; prevVowel = true; i++ }
                ch in DEVA_CONSONANTS -> {
                    val isGy = ch == '\u091C' && i + 2 < len && text[i + 1] == '\u094D' && text[i + 2] == '\u091E'
                    val eff = if (isGy) {
                        out.append("gy"); i += 3; '\u091E'
                    } else {
                        i++
                        (if (i < len && text[i] == '\u093C') (DEVA_NUKTA[ch] ?: ch).also { i++ } else ch).also { out.append(DEVA_CONSONANTS[it].orEmpty()) }
                    }
                    val conj = isGy || afterConj
                    val next = if (i < len) text[i] else '\u0000'
                    var sup = false; var emV = false
                    when {
                        next == '\u094D' -> { i++; sup = true }
                        next in DEVA_VOWEL_SIGNS -> { out.append(DEVA_VOWEL_SIGNS[next]); i++; emV = true }
                        next == '\u0902' || next == '\u0901' || next == '\u0903' -> { out.append('a'); emV = true }
                        i >= len || !isDevaWord(next) -> { emV = atStart || (conj && eff in DEVA_GLIDES); if (emV) out.append('a') }
                        !atStart && !conj && prevVowel && dropHindiSchwa(text, i) -> Unit
                        else -> { out.append('a'); emV = true }
                    }
                    atStart = false; afterConj = sup; prevVowel = emV
                }
                ch == '\u094D' || ch == '\u093C' -> i++
                else -> { out.append(ch); atStart = true; afterConj = false; prevVowel = false; i++ }
            }
        }
        return i
    }

    private fun dropHindiSchwa(text: String, pos: Int): Boolean {
        val len = text.length
        if (pos >= len || text[pos] !in DEVA_CONSONANTS) return false
        var a = pos + 1
        if (a < len && text[a] == '\u093C') a++
        if (a >= len || text[a] == '\u094D') return false
        if (text[a] in DEVA_VOWEL_SIGNS) return true
        if (text[a] in DEVA_CONSONANTS) {
            var b = a + 1
            if (b < len && text[b] == '\u093C') b++
            return b >= len || !isDevaWord(text[b])
        }
        return false
    }

    // --- Urdu / Perso-Arabic ---
    private val ARABIC_VOWEL_NEXT = setOf('\u0627', '\u0622', '\u0648', '\u06CC', '\u064A', '\u06D2')
    private val ARABIC_DIAC_VOWELS = charMap("\u064E\u0670=a \u0650=i \u064F=u \u064B=an \u064D=in \u064C=un")
    private val ARABIC_VOWELS = charMap("\u0622=aa \u0623\u0671=a \u0625\u0626=i \u06D2\u06C2=e \u0624=o")
    private val ARABIC_CONSONANTS = charMap(
        "\u0628=b \u067E=p \u062A\u0679\u0637=t \u062B\u0633\u0635=s \u062C=j \u0686=ch \u062D\u06BE=h \u062E=kh " +
            "\u062F\u0688=d \u0630\u0632\u0636\u0638=z \u0631\u0691=r \u0698=zh \u0634=sh \u063A=gh \u0641=f \u0642=q " +
            "\u0643\u06A9=k \u06AF=g \u0644=l \u0645=m \u0646\u06BA=n",
    )
    private fun isArDiac(c: Char) = c in '\u064B'..'\u065F' || c == '\u0670'
    private fun isArLetter(c: Char) = isArabic(c) && !isArDiac(c) && c !in '\u0660'..'\u0669' && c !in '\u06F0'..'\u06F9' &&
        c != '\u0640' && c != '\u060C' && c != '\u061B' && c != '\u061F' && c != '\u06D4'

    private fun arabicRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length
        var wordLen = 0; var wordCount = 0; var lastWasVowel = false; var lastCons = ""; var prev = '\u0000'
        fun skipDiac(from: Int): Int { var k = from; while (k < len && isArDiac(text[k])) k++; return k }
        fun emitDiac(c: Char): Boolean {
            ARABIC_DIAC_VOWELS[c]?.let { out.append(it); return true }
            if (c == '\u0651' && lastCons.isNotEmpty()) out.append(lastCons)
            return false
        }
        while (i < len && isArabic(text[i])) {
            val ch = text[i]
            val punct = when {
                ch == '\u060C' -> ','
                ch == '\u061B' -> ';'
                ch == '\u061F' -> '?'
                ch == '\u06D4' -> '.'
                ch in '\u0660'..'\u0669' -> ('0'.code + (ch.code - 0x0660)).toChar()
                ch in '\u06F0'..'\u06F9' -> ('0'.code + (ch.code - 0x06F0)).toChar()
                else -> '\u0000'
            }
            when {
                ch == '\u0640' -> i++
                punct != '\u0000' -> { out.append(punct); wordCount = 0; wordLen = 0; lastWasVowel = false; lastCons = ""; prev = ch; i++ }
                isArDiac(ch) -> { if (emitDiac(ch)) lastWasVowel = true; prev = ch; i++ }
                else -> {
                    val atStart = wordCount == 0
                    if (atStart) {
                        var k = i; wordLen = 0
                        while (k < len && isArabic(text[k])) {
                            when { isArLetter(text[k]) -> wordLen++; !isArDiac(text[k]) && text[k] != '\u0640' -> break }
                            k++
                        }
                    }
                    val nextPos = skipDiac(i + 1)
                    val nextL = if (nextPos < len && isArLetter(text[nextPos])) text[nextPos] else '\u0000'
                    val atEnd = nextL == '\u0000'
                    val nextDir = if (i + 1 < len) text[i + 1] else '\u0000'
                    val mapped: String; var isV = false; var isC = false
                    when {
                        ch in ARABIC_CONSONANTS -> { mapped = ARABIC_CONSONANTS[ch]!!; isC = true }
                        ch in ARABIC_VOWELS -> { mapped = ARABIC_VOWELS[ch]!!; isV = true }
                        ch == '\u0627' -> if (atStart && nextDir in ARABIC_DIAC_VOWELS) mapped = "" else { mapped = "a"; isV = true }
                        ch == '\u0639' -> if (nextDir in ARABIC_DIAC_VOWELS || nextL in ARABIC_VOWEL_NEXT) mapped = "" else { mapped = "a"; isV = true }
                        ch == '\u0648' -> if (atStart || nextL in ARABIC_VOWEL_NEXT) { mapped = "w"; isC = true } else { mapped = "o"; isV = true }
                        ch == '\u0647' || ch == '\u06C1' || ch == '\u0629' || ch == '\u06C3' ->
                            if (atEnd && wordLen >= 3 && prev != '\u0627' && prev != '\u0622') { mapped = "a"; isV = true } else { mapped = "h"; isC = true }
                        ch == '\u06CC' || ch == '\u064A' || ch == '\u0649' ->
                            if (atStart || nextL in ARABIC_VOWEL_NEXT) { mapped = "y"; isC = true } else { mapped = "i"; isV = true }
                        ch == '\u0621' -> mapped = ""
                        else -> mapped = ch.toString()
                    }
                    val redundant = isV && ((ch == '\u0648' && prev == '\u064F') || ((ch == '\u06CC' || ch == '\u064A') && prev == '\u0650') || (ch == '\u0627' && prev == '\u064E'))
                    if (!redundant) out.append(mapped)
                    when { isC -> lastCons = mapped; isV -> lastCons = "" }
                    var j = i + 1; var sawDiac = false; var sawVDiac = false; var sawShadda = false
                    while (j < len && isArDiac(text[j])) { sawDiac = true; if (text[j] == '\u0651') sawShadda = true; prev = text[j++]; }
                    if (sawShadda) emitDiac('\u0651')
                    for (k in i + 1 until j) if (text[k] != '\u0651' && emitDiac(text[k])) sawVDiac = true
                    if (isC && !sawDiac && !atEnd && nextL != '\u06BE') {
                        val afterIdx = if (nextPos < len) skipDiac(nextPos + 1) else len
                        val afterL = if (afterIdx < len && isArLetter(text[afterIdx])) text[afterIdx] else '\u0000'
                        val nextIsV = when (nextL) {
                            '\u0627', '\u0622', '\u0623', '\u0625', '\u0671', '\u06D2', '\u0624', '\u0626', '\u06C2' -> true
                            '\u0648', '\u06CC', '\u064A', '\u0649' -> afterL !in ARABIC_VOWEL_NEXT
                            '\u0647', '\u06C1', '\u0629', '\u06C3' -> afterL == '\u0000' && wordLen >= 3
                            else -> false
                        }
                        val nextGlide = (nextL == '\u06CC' || nextL == '\u064A') && afterL in ARABIC_VOWEL_NEXT
                        if (!nextIsV && !nextGlide && !(ch == '\u062E' && nextL == '\u0648') && (atStart || !lastWasVowel)) {
                            out.append('a'); lastWasVowel = true
                        } else {
                            lastWasVowel = false
                        }
                    } else {
                        lastWasVowel = isV || sawVDiac
                    }
                    if (!sawDiac) prev = ch
                    wordCount++; i = j
                }
            }
        }
        return i
    }

    // --- Japanese Kana ---
    private val KANA_DIGRAPHS: Map<Int, String> = buildMap {
        fun add(c1: Char, c2: Char, v: String) = put((c1.code shl 16) or c2.code, v)
        for ((c, s) in charMap("\u304D=ky \u3057=sh \u3061=ch \u306B=ny \u3072=hy \u307F=my \u308A=ry \u304E=gy \u3058\u3062=j \u3073=by \u3074=py")) {
            add(c, '\u3083', "${s}a"); add(c, '\u3085', "${s}u"); add(c, '\u3087', "${s}o")
        }
        for ((c, s) in charMap("\u3075=f \u3064=ts \u3094=v")) {
            add(c, '\u3041', "${s}a"); add(c, '\u3043', "${s}i"); add(c, '\u3047', "${s}e"); add(c, '\u3049', "${s}o")
        }
        for (e in "\u3057\u3047=she \u3061\u3047=che \u3058\u3047=je \u3046\u3043=wi \u3046\u3047=we \u3046\u3049=wo \u3066\u3043=ti \u3066\u3085=tyu \u3067\u3043=di \u3067\u3085=dyu \u3068\u3045=tu \u3069\u3045=du".split(' ')) {
            add(e[0], e[1], e.substring(3))
        }
    }
    private val KANA_SINGLES = charMap(
        "\u3042\u3041=a \u3044\u3043=i \u3046\u3045=u \u3048\u3047=e \u304A\u3049\u3092=o \u304B\u3095=ka \u304D=ki \u304F=ku \u3051\u3096=ke \u3053=ko " +
            "\u3055=sa \u3057=shi \u3059=su \u305B=se \u305D=so \u305F=ta \u3061=chi \u3064=tsu \u3066=te \u3068=to \u306A=na \u306B=ni \u306C=nu \u306D=ne \u306E=no " +
            "\u306F=ha \u3072=hi \u3075=fu \u3078=he \u307B=ho \u307E=ma \u307F=mi \u3080=mu \u3081=me \u3082=mo \u3084\u3083=ya \u3086\u3085=yu \u3088\u3087=yo " +
            "\u3089=ra \u308A=ri \u308B=ru \u308C=re \u308D=ro \u308F\u308E=wa \u3090=wi \u3091=we \u3093=n \u304C=ga \u304E=gi \u3050=gu \u3052=ge \u3054=go " +
            "\u3056=za \u3058\u3062=ji \u305A\u3065=zu \u305C=ze \u305E=zo \u3060=da \u3067=de \u3069=do \u3070=ba \u3073=bi \u3076=bu \u3079=be \u307C=bo " +
            "\u3071=pa \u3074=pi \u3077=pu \u307A=pe \u307D=po \u3094=vu",
    )
    private fun toHira(c: Char) = if (c in '\u30A1'..'\u30F6') (c.code - 0x60).toChar() else c

    private fun kanaRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length
        fun peek(idx: Int): String? {
            if (idx >= len || !isKana(text[idx])) return null
            val c = text[idx]
            if (c == '\u3063' || c == '\u30C3' || c == '\u30FC' || c == '\u30FB') return null
            val h1 = toHira(c)
            if (idx + 1 < len && isKana(text[idx + 1])) KANA_DIGRAPHS[(h1.code shl 16) or toHira(text[idx + 1]).code]?.let { return it }
            return KANA_SINGLES[h1]
        }
        while (i < len && isKana(text[i])) {
            val ch = text[i]
            when (ch) {
                '\u30FB' -> { out.append(' '); i++ }
                '\u30FC' -> { val last = out.lastOrNull() ?: '\u0000'; out.append(if (last in LATIN_VOWELS) last else '-'); i++ }
                '\u3063', '\u30C3' -> {
                    val nr = peek(i + 1)
                    if (!nr.isNullOrEmpty()) when { nr.startsWith("ch") -> out.append('t'); nr[0] !in LATIN_VOWELS -> out.append(nr[0]) }
                    i++
                }
                else -> {
                    val h1 = toHira(ch)
                    if (i + 1 < len && isKana(text[i + 1])) KANA_DIGRAPHS[(h1.code shl 16) or toHira(text[i + 1]).code]?.let { out.append(it); i += 2; continue }
                    if (h1 == '\u3093') {
                        out.append('n')
                        peek(i + 1)?.firstOrNull()?.let { if (it in LATIN_VOWELS || it == 'y') out.append('\'') }
                        i++; continue
                    }
                    out.append(KANA_SINGLES[h1] ?: ch.toString()); i++
                }
            }
        }
        return i
    }

    // --- Korean Hangul ---
    private val H_INIT = arrayOf("g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h")
    private val H_MED = arrayOf("a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i")
    private val H_FIN = arrayOf("", "k", "k", "k", "n", "n", "n", "t", "l", "k", "m", "l", "l", "l", "p", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t")
    private val H_LIAISON = arrayOf("", "g", "kk", "ks", "n", "nj", "n", "d", "r", "lg", "lm", "lb", "ls", "lt", "lp", "r", "m", "b", "ps", "s", "ss", "ng", "j", "ch", "k", "t", "p", "")
    private val H_JAMO = charMap(
        "\u3131\u314B=k \u3132=kk \u3134=n \u3137=d \u3139=r \u3141=m \u3142=b \u3145=s \u3147= \u3148=j \u314A=ch " +
            "\u314C=t \u314D=p \u314E=h \u314F=a \u3153=eo \u3157=o \u315C=u \u3160=yu \u3161=eu \u3163=i",
    )

    private fun hangulRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length; var prevFinal = 0
        while (i < len && isHangul(text[i])) {
            val ch = text[i]
            if (ch in '\uAC00'..'\uD7A3') {
                val off = ch.code - 0xAC00; val l = off / 588; val v = (off % 588) / 28; val t = off % 28
                out.append(if (prevFinal == 8 && l == 5) "l" else H_INIT[l]).append(H_MED[v])
                val next = if (i + 1 < len) text[i + 1] else '\u0000'
                val nextL = if (next in '\uAC00'..'\uD7A3') (next.code - 0xAC00) / 588 else -1
                out.append(
                    when {
                        t == 0 -> ""
                        nextL == 11 -> H_LIAISON[t]
                        t == 17 && (nextL == 2 || nextL == 6) -> "m"
                        t == 1 && (nextL == 2 || nextL == 6) -> "ng"
                        t == 4 && nextL == 5 -> "l"
                        else -> H_FIN[t]
                    },
                )
                prevFinal = t
            } else {
                out.append(H_JAMO[ch] ?: ch.toString()); prevFinal = 0
            }
            i++
        }
        return i
    }

    // --- Cyrillic ---
    private val CYR_IOTATE = setOf('а', 'е', 'ё', 'и', 'о', 'у', 'ы', 'э', 'ю', 'я', 'ь', 'ъ', 'і', 'ї', 'є')
    private val CYR_LOWER = charMap(
        "а=a б=b в=v гґ=g д=d ё=yo ж=zh з=z иі=i йы=y к=k л=l м=m н=n о=o п=p р=r с=s т=t у=u ф=f х=kh ц=ts ч=ch " +
            "ш=sh щ=shch ъь= э=e ю=yu я=ya ї=yi є=ye ў=w ђ=dj ј=j љ=lj њ=nj ћ=c џѕ=dz ѓ=gj ќ=kj",
    )

    private fun cyrillicRun(text: String, start: Int, out: StringBuilder): Int {
        var i = start; val len = text.length
        while (i < len && isCyrillic(text[i])) {
            val ch = text[i]; val prev = if (i > 0) text[i - 1] else '\u0000'; val next = if (i + 1 < len) text[i + 1] else '\u0000'
            val lo = ch.lowercaseChar()
            val base = if (lo == 'е') (if (!isCyrillic(prev) || prev.lowercaseChar() in CYR_IOTATE) "ye" else "e") else CYR_LOWER[lo]
            when {
                base == null -> out.append(ch)
                ch == lo || base.isEmpty() -> out.append(base)
                (isCyrillic(next) && next.isUpperCase()) || (!isCyrillic(next) && isCyrillic(prev) && prev.isUpperCase()) -> out.append(base.uppercase())
                else -> { out.append(base[0].uppercaseChar()); if (base.length > 1) out.append(base, 1, base.length) }
            }
            i++
        }
        return i
    }
}
