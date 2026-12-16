package app.sitara.music.core.common

import java.text.Normalizer

data class ScoredMatch<T>(val item: T, val score: Int)

object FuzzySearch {
    private val COMBINING = Regex("[\\u0300-\\u036F\\u1AB0-\\u1AFF\\u1DC0-\\u1DFF\\u20D0-\\u20FF\\uFE20-\\uFE2F]")
    private val SPACES = Regex("\\s+")

    fun normalize(text: String): String {
        if (text.isEmpty()) return ""; val ascii = text.all { it.code < 0x80 }
        val collapsed = (if (ascii) text else COMBINING.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "")).trim().replace(SPACES, " ").lowercase()
        return if (ascii) collapsed else Normalizer.normalize(collapsed, Normalizer.Form.NFC)
    }

    fun score(query: String, candidate: String): Int =
        normalize(query).ifEmpty { null }?.let { nq -> normalize(candidate).ifEmpty { null }?.let { nc -> scoreNorm(nq, nc, tokens(nq)) } } ?: 0

    fun <T> rank(query: String, items: Iterable<T>, limit: Int = 50, fields: (T) -> List<String>): List<ScoredMatch<T>> {
        if (limit <= 0) return emptyList(); val nq = normalize(query).ifEmpty { return emptyList() }; val toks = tokens(nq)
        return items.mapNotNull { item ->
            val raw = fields(item).ifEmpty { return@mapNotNull null }; val norm = raw.map(::normalize)
            var best = norm.withIndex().maxOf { (i, nf) -> if (nf.isEmpty()) 0 else scoreNorm(nq, nf, toks) * if (i == 0) 2 else 1 }
            if (best == 0 && toks.size > 1 && norm.count { it.isNotEmpty() } > 1) best = scoreNorm(nq, norm.filter { it.isNotEmpty() }.joinToString(" "), toks)
            if (best > 0) ScoredMatch(item, best) else null
        }.sortedByDescending { it.score }.let { if (it.size > limit) it.subList(0, limit) else it }
    }

    private fun scoreNorm(nq: String, nc: String, toks: List<String>): Int {
        if (nc == nq) return 10_000
        if (nc.startsWith(nq)) return (8_000 + (nq.length * 900) / nc.length).coerceIn(8_000, 9_999)
        wordBoundary(nc, nq).takeIf { it >= 0 }?.let { wb ->
            val bonus = if (wb + nq.length == nc.length || !nc[wb + nq.length].isLetterOrDigit()) 350 else 0
            return (6_000 + bonus + (nq.length * 400) / nc.length + (200 - wb * 6).coerceAtLeast(0)).coerceIn(6_000, 7_999)
        }
        nc.indexOf(nq).takeIf { it >= 0 }?.let { return (4_000 + (nq.length * 600) / nc.length + (300 - it * 8).coerceAtLeast(0)).coerceIn(4_000, 5_999) }
        if (toks.size > 1) scoreTokens(toks, nc).let { if (it > 0) return it }
        return scoreSubseq(nq, nc)
    }

    private fun scoreTokens(toks: List<String>, nc: String): Int {
        var total = 0; var prev = -1; var ordered = true
        for (t in toks) { val (pos, q) = bestToken(nc, t) ?: return 0; total += q; if (pos < prev) ordered = false; prev = pos }
        return (2_000 + total / toks.size + if (ordered) 350 else 0).coerceIn(2_000, 3_999)
    }

    private fun bestToken(nc: String, tok: String): Pair<Int, Int>? {
        fun fullWord(at: Int) = at + tok.length == nc.length || !nc[at + tok.length].isLetterOrDigit()
        if (nc.startsWith(tok)) return 0 to if (fullWord(0)) 1_500 else 1_300
        wordBoundary(nc, tok).takeIf { it >= 0 }?.let { return it to if (fullWord(it)) 1_350 else 1_100 }
        return nc.indexOf(tok).takeIf { it >= 0 }?.let { it to 750 }
    }

    private fun scoreSubseq(nq: String, nc: String): Int {
        val compact = nq.filter { it != ' ' }; val qLen = compact.length; if (qLen == 0 || qLen > nc.length) return 0
        var best = 0; var from = 0; var starts = 0
        while (starts++ < 8 && from <= nc.length - qLen) {
            val sp = nc.indexOf(compact[0], from).takeIf { it >= 0 } ?: break
            var ci = sp; var prev = -1; var first = -1; var last = -1; var consec = 0; var bounds = 0
            for (qc in compact) {
                val f = nc.indexOf(qc, ci); if (f < 0) { first = -1; break }
                if (first < 0) first = f; if (prev >= 0 && f == prev + 1) consec++; if (f == 0 || !nc[f - 1].isLetterOrDigit()) bounds++; prev = f; last = f; ci = f + 1
            }
            if (first < 0) break; val span = last - first + 1; val gap = (span - qLen).coerceAtLeast(0)
            val pen = (gap * 20).coerceAtMost(900) + ((gap - 45).coerceAtLeast(0) * 2).coerceAtMost(150)
            best = maxOf(best, (600 + (qLen * 500) / span + (consec * 350) / qLen + (bounds * 300) / qLen - pen - (first * 5).coerceAtMost(120)).coerceIn(1, 1_999)); from = sp + 1
        }
        return best
    }

    private fun wordBoundary(nc: String, needle: String): Int {
        var idx = nc.indexOf(needle); var best = -1
        while (idx >= 0) {
            if (idx > 0 && !nc[idx - 1].isLetterOrDigit()) {
                if (idx + needle.length == nc.length || !nc[idx + needle.length].isLetterOrDigit()) return idx
                if (best < 0) best = idx
            }
            idx = nc.indexOf(needle, idx + 1)
        }
        return best
    }

    private fun tokens(s: String) = if (' ' !in s) listOf(s) else s.split(' ').filter(String::isNotEmpty)
}
