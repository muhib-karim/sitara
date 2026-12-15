package app.sitara.music.core.common

import java.text.Normalizer

data class ScoredMatch<T>(val item: T, val score: Int)

object FuzzySearch {
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val ascii = text.all { it.code < 0x80 }
        val src = if (ascii) text else Normalizer.normalize(text, Normalizer.Form.NFD)
        val out = StringBuilder(src.length)
        var pendingSpace = false
        for (ch in src) {
            if (ch in '\u0300'..'\u036F' || ch in '\u1AB0'..'\u1AFF' || ch in '\u1DC0'..'\u1DFF' || ch in '\u20D0'..'\u20FF' || ch in '\uFE20'..'\uFE2F') continue
            if (ch.isWhitespace()) {
                if (out.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) { out.append(' '); pendingSpace = false }
                out.append(ch.lowercaseChar())
            }
        }
        return out.toString().let { if (ascii) it else Normalizer.normalize(it, Normalizer.Form.NFC) }
    }

    fun score(query: String, candidate: String): Int {
        val nq = normalize(query).ifEmpty { return 0 }
        val nc = normalize(candidate).ifEmpty { return 0 }
        return scoreNormalized(nq, nc, splitTokens(nq))
    }

    fun <T> rank(query: String, items: Iterable<T>, limit: Int = 50, fields: (T) -> List<String>): List<ScoredMatch<T>> {
        if (limit <= 0) return emptyList()
        val nq = normalize(query).ifEmpty { return emptyList() }
        val tokens = splitTokens(nq)
        val matches = ArrayList<ScoredMatch<T>>()
        for (item in items) {
            val rawFields = fields(item).ifEmpty { continue }
            var best = 0
            val normFields = if (tokens.size > 1 && rawFields.size > 1) ArrayList<String>(rawFields.size) else null
            for (idx in rawFields.indices) {
                val nf = normalize(rawFields[idx]).ifEmpty { continue }
                normFields?.add(nf)
                val s = scoreNormalized(nq, nf, tokens) * if (idx == 0) 2 else 1
                if (s > best) best = s
            }
            if (best == 0 && normFields != null && normFields.size > 1) best = scoreNormalized(nq, normFields.joinToString(" "), tokens)
            if (best > 0) matches.add(ScoredMatch(item, best))
        }
        matches.sortWith(compareByDescending<ScoredMatch<T>> { it.score })
        return if (matches.size > limit) matches.subList(0, limit).toList() else matches
    }

    private fun scoreNormalized(nq: String, nc: String, tokens: List<String>): Int {
        if (nc == nq) return 10_000
        if (nc.startsWith(nq)) return (8_000 + (nq.length * 900) / nc.length).coerceIn(8_000, 9_999)
        val wb = wordBoundaryIndex(nc, nq)
        if (wb >= 0) {
            val end = wb + nq.length
            val bonus = if (end == nc.length || !nc[end].isLetterOrDigit()) 350 else 0
            return (6_000 + bonus + (nq.length * 400) / nc.length + (200 - wb * 6).coerceAtLeast(0)).coerceIn(6_000, 7_999)
        }
        val sub = nc.indexOf(nq)
        if (sub >= 0) return (4_000 + (nq.length * 600) / nc.length + (300 - sub * 8).coerceAtLeast(0)).coerceIn(4_000, 5_999)
        if (tokens.size > 1) scoreMultiToken(tokens, nc).let { if (it > 0) return it }
        return scoreSubsequence(nq, nc)
    }

    private fun scoreMultiToken(tokens: List<String>, nc: String): Int {
        var total = 0; var prevPos = -1; var inOrder = true
        for (t in tokens) {
            val (pos, q) = bestToken(nc, t) ?: return 0
            total += q; if (pos < prevPos) inOrder = false; prevPos = pos
        }
        return (2_000 + total / tokens.size + if (inOrder) 350 else 0).coerceIn(2_000, 3_999)
    }

    private fun bestToken(nc: String, token: String): Pair<Int, Int>? {
        if (nc.startsWith(token)) return 0 to if (token.length == nc.length || !nc[token.length].isLetterOrDigit()) 1_500 else 1_300
        val wb = wordBoundaryIndex(nc, token)
        if (wb >= 0) return wb to if (wb + token.length == nc.length || !nc[wb + token.length].isLetterOrDigit()) 1_350 else 1_100
        return nc.indexOf(token).takeIf { it >= 0 }?.let { it to 750 }
    }

    private fun scoreSubsequence(nq: String, nc: String): Int {
        var qLen = 0; var first = '\u0000'
        for (c in nq) if (c != ' ') { if (qLen == 0) first = c; qLen++ }
        if (qLen == 0 || qLen > nc.length) return 0
        var best = 0; var from = 0; var starts = 0
        while (starts < 8 && from <= nc.length - qLen) {
            val sp = nc.indexOf(first, from)
            if (sp < 0) break
            val score = scoreSubseqFrom(nq, nc, sp, qLen)
            if (score == 0) break
            if (score > best) best = score
            from = sp + 1; starts++
        }
        return best
    }

    private fun scoreSubseqFrom(nq: String, nc: String, startPos: Int, qLen: Int): Int {
        var ci = startPos; var prev = -1; var first = -1; var last = -1; var consec = 0; var bounds = 0
        for (qc in nq) {
            if (qc == ' ') continue
            val f = nc.indexOf(qc, ci)
            if (f < 0) return 0
            if (first < 0) first = f
            if (prev >= 0 && f == prev + 1) consec++
            if (f == 0 || !nc[f - 1].isLetterOrDigit()) bounds++
            prev = f; last = f; ci = f + 1
        }
        val span = last - first + 1; val gap = (span - qLen).coerceAtLeast(0)
        val penalty = (gap * 20).coerceAtMost(900) + ((gap - 45).coerceAtLeast(0) * 2).coerceAtMost(150)
        return (600 + (qLen * 500) / span + (consec * 350) / qLen + (bounds * 300) / qLen - penalty - (first * 5).coerceAtMost(120)).coerceIn(1, 1_999)
    }

    private fun wordBoundaryIndex(nc: String, needle: String): Int {
        var idx = nc.indexOf(needle); var best = -1
        while (idx >= 0) {
            if (idx > 0 && !nc[idx - 1].isLetterOrDigit()) {
                val end = idx + needle.length
                if (end == nc.length || !nc[end].isLetterOrDigit()) return idx
                if (best < 0) best = idx
            }
            idx = nc.indexOf(needle, idx + 1)
        }
        return best
    }

    private fun splitTokens(s: String) = if (' ' !in s) listOf(s) else s.split(' ').filter(String::isNotEmpty)
}
