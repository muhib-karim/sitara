package app.sitara.music.core.common

import java.text.Normalizer

/** A ranked search result pairing the matched [item] with its positive relevance [score]. */
data class ScoredMatch<T>(
    val item: T,
    val score: Int,
)

/**
 * Allocation-light, sub-millisecond fuzzy search and ranking engine for local libraries,
 * playlists, queues, and cached catalogues.
 *
 * Scoring tiers are strictly ordered so higher-confidence matches always outrank weaker ones:
 * exact match > prefix > word-boundary match > contiguous substring > multi-token match >
 * ordered subsequence with gap penalty.
 */
object FuzzySearch {
    private const val SCORE_EXACT = 10_000
    private const val SCORE_PREFIX_BASE = 8_000
    private const val SCORE_WORD_BOUNDARY_BASE = 6_000
    private const val SCORE_SUBSTRING_BASE = 4_000
    private const val SCORE_MULTI_TOKEN_BASE = 2_000
    private const val SCORE_SUBSEQUENCE_MAX = 1_999
    private const val MAX_SUBSEQUENCE_STARTS = 8

    private const val PRIMARY_FIELD_WEIGHT = 2
    private const val SECONDARY_FIELD_WEIGHT = 1

    /**
     * Normalizes [text] for accent- and case-insensitive matching: strips Latin combining
     * diacritics via Unicode NFD (while preserving non-Latin script vowel marks such as
     * Bangla/Devanagari matras), lowercases, and collapses runs of whitespace to single spaces.
     */
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""
        val ascii = isAllAscii(text)
        val source = if (ascii) text else Normalizer.normalize(text, Normalizer.Form.NFD)
        val out = StringBuilder(source.length)
        var pendingSpace = false
        for (i in source.indices) {
            val ch = source[i]
            if (isLatinCombiningDiacritic(ch)) continue
            if (ch.isWhitespace()) {
                if (out.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) {
                    out.append(' ')
                    pendingSpace = false
                }
                out.append(ch.lowercaseChar())
            }
        }
        val result = out.toString()
        return if (ascii) result else Normalizer.normalize(result, Normalizer.Form.NFC)
    }

    /**
     * Computes a relevance score for [query] against [candidate], or `0` when there is no match.
     *
     * Higher scores indicate closer matches across strictly ordered tiers:
     * exact > prefix > word-boundary > contiguous substring > multi-token > ordered subsequence.
     */
    fun score(query: String, candidate: String): Int {
        val nq = normalize(query)
        if (nq.isEmpty()) return 0
        val nc = normalize(candidate)
        if (nc.isEmpty()) return 0
        return scoreNormalized(nq, nc, splitTokens(nq))
    }

    /**
     * Ranks [items] matching [query] across their extracted [fields], returning at most [limit]
     * results sorted by descending score with stable tie-breaking (input order preserved on ties).
     *
     * The primary field (index `0`, e.g. track title) is weighted 2x over secondary fields
     * (artist, album, etc.). Multi-token queries that span multiple fields (e.g. `"artist title"`)
     * are also matched cleanly.
     */
    fun <T> rank(
        query: String,
        items: Iterable<T>,
        limit: Int = 50,
        fields: (T) -> List<String>,
    ): List<ScoredMatch<T>> {
        if (limit <= 0) return emptyList()
        val nq = normalize(query)
        if (nq.isEmpty()) return emptyList()
        val tokens = splitTokens(nq)
        val matches = ArrayList<ScoredMatch<T>>()

        for (item in items) {
            val rawFields = fields(item)
            if (rawFields.isEmpty()) continue
            var bestScore = 0
            var normalizedFields: ArrayList<String>? = null
            val needCombined = tokens.size > 1 && rawFields.size > 1
            if (needCombined) normalizedFields = ArrayList(rawFields.size)

            for (idx in rawFields.indices) {
                val nf = normalize(rawFields[idx])
                if (normalizedFields != null && nf.isNotEmpty()) {
                    normalizedFields.add(nf)
                }
                if (nf.isEmpty()) continue
                val fieldScore = scoreNormalized(nq, nf, tokens)
                if (fieldScore > 0) {
                    val weight = if (idx == 0) PRIMARY_FIELD_WEIGHT else SECONDARY_FIELD_WEIGHT
                    val weighted = fieldScore * weight
                    if (weighted > bestScore) bestScore = weighted
                }
            }

            // Cross-field match for multi-token queries (e.g. "coldplay yellow" across title + artist).
            if (bestScore == 0 && normalizedFields != null && normalizedFields.size > 1) {
                val combined = joinWithSpaces(normalizedFields)
                val crossScore = scoreNormalized(nq, combined, tokens) * SECONDARY_FIELD_WEIGHT
                if (crossScore > bestScore) bestScore = crossScore
            }

            if (bestScore > 0) {
                matches.add(ScoredMatch(item, bestScore))
            }
        }

        // Kotlin's sortWith delegates to Java's TimSort, which is guaranteed stable.
        matches.sortWith(compareByDescending<ScoredMatch<T>> { it.score })
        return if (matches.size > limit) matches.subList(0, limit).toList() else matches
    }

    private fun scoreNormalized(nq: String, nc: String, tokens: List<String>): Int {
        // Tier 1: Exact match.
        if (nc == nq) return SCORE_EXACT

        // Tier 2: Prefix match.
        if (nc.startsWith(nq)) {
            val coverage = (nq.length * 900) / nc.length
            return (SCORE_PREFIX_BASE + coverage).coerceIn(SCORE_PREFIX_BASE, SCORE_EXACT - 1)
        }

        // Tier 3 & 4: Contiguous occurrence (word-boundary preferred over mid-word substring).
        val bestWordBoundary = findBestWordBoundaryIndex(nc, nq)
        if (bestWordBoundary >= 0) {
            val end = bestWordBoundary + nq.length
            val fullWordBonus = if (end == nc.length || isWordSeparator(nc[end])) 350 else 0
            val coverage = (nq.length * 400) / nc.length
            val positionBonus = (200 - bestWordBoundary * 6).coerceAtLeast(0)
            return (SCORE_WORD_BOUNDARY_BASE + fullWordBonus + coverage + positionBonus)
                .coerceIn(SCORE_WORD_BOUNDARY_BASE, SCORE_PREFIX_BASE - 1)
        }

        val substringIdx = nc.indexOf(nq)
        if (substringIdx >= 0) {
            val coverage = (nq.length * 600) / nc.length
            val positionBonus = (300 - substringIdx * 8).coerceAtLeast(0)
            return (SCORE_SUBSTRING_BASE + coverage + positionBonus)
                .coerceIn(SCORE_SUBSTRING_BASE, SCORE_WORD_BOUNDARY_BASE - 1)
        }

        // Tier 5: Multi-token match (every space-separated query token matches inside candidate).
        if (tokens.size > 1) {
            val multiScore = scoreMultiToken(tokens, nc)
            if (multiScore > 0) return multiScore
        }

        // Tier 6: Ordered subsequence match with gap penalty.
        return scoreSubsequence(nq, nc)
    }

    private fun scoreMultiToken(tokens: List<String>, nc: String): Int {
        var totalQuality = 0
        var prevPos = -1
        var inOrder = true
        for (token in tokens) {
            val match = bestTokenOccurrence(nc, token) ?: return 0
            totalQuality += match.quality
            if (match.position < prevPos) inOrder = false
            prevPos = match.position
        }
        val avgQuality = totalQuality / tokens.size // 0..1500
        val orderBonus = if (inOrder) 350 else 0
        return (SCORE_MULTI_TOKEN_BASE + avgQuality + orderBonus)
            .coerceIn(SCORE_MULTI_TOKEN_BASE, SCORE_SUBSTRING_BASE - 1)
    }

    private data class TokenHit(val position: Int, val quality: Int)

    private fun bestTokenOccurrence(nc: String, token: String): TokenHit? {
        if (nc.startsWith(token)) {
            val fullWord = token.length == nc.length || isWordSeparator(nc[token.length])
            return TokenHit(0, if (fullWord) 1_500 else 1_300)
        }
        val boundaryIdx = findBestWordBoundaryIndex(nc, token)
        if (boundaryIdx >= 0) {
            val end = boundaryIdx + token.length
            val fullWord = end == nc.length || isWordSeparator(nc[end])
            return TokenHit(boundaryIdx, if (fullWord) 1_350 else 1_100)
        }
        val subIdx = nc.indexOf(token)
        if (subIdx >= 0) {
            return TokenHit(subIdx, 750)
        }
        return null
    }

    private fun scoreSubsequence(nq: String, nc: String): Int {
        // Strip spaces from query for ordered subsequence matching.
        var queryNonSpaceLen = 0
        var firstQueryChar = '\u0000'
        for (i in nq.indices) {
            val c = nq[i]
            if (c != ' ') {
                if (queryNonSpaceLen == 0) firstQueryChar = c
                queryNonSpaceLen++
            }
        }
        if (queryNonSpaceLen == 0 || queryNonSpaceLen > nc.length) return 0

        // Try alignments from up to MAX_SUBSEQUENCE_STARTS occurrences of the first query character
        // so we pick the tightest / highest-scoring match (e.g. a compact word later in the string).
        var best = 0
        var searchFrom = 0
        var startsTried = 0
        while (startsTried < MAX_SUBSEQUENCE_STARTS && searchFrom <= nc.length - queryNonSpaceLen) {
            val startPos = nc.indexOf(firstQueryChar, searchFrom)
            if (startPos < 0) break
            val score = scoreSubsequenceFrom(nq, nc, startPos, queryNonSpaceLen)
            if (score == 0) break // no subsequence exists from here or any later start
            if (score > best) best = score
            searchFrom = startPos + 1
            startsTried++
        }
        return best
    }

    private fun scoreSubsequenceFrom(nq: String, nc: String, startPos: Int, queryLen: Int): Int {
        var ci = startPos
        var prevPos = -1
        var firstPos = -1
        var lastPos = -1
        var consecutive = 0
        var wordBoundaries = 0

        for (qi in nq.indices) {
            val qc = nq[qi]
            if (qc == ' ') continue
            val found = nc.indexOf(qc, ci)
            if (found < 0) return 0
            if (firstPos < 0) firstPos = found
            if (prevPos >= 0 && found == prevPos + 1) consecutive++
            if (found == 0 || isWordSeparator(nc[found - 1])) wordBoundaries++
            prevPos = found
            lastPos = found
            ci = found + 1
        }

        val span = lastPos - firstPos + 1
        val totalGap = (span - queryLen).coerceAtLeast(0)
        val densityBonus = (queryLen * 500) / span
        val consecutiveBonus = (consecutive * 350) / queryLen
        val boundaryBonus = (wordBoundaries * 300) / queryLen
        val gapPenalty = (totalGap * 20).coerceAtMost(900) + ((totalGap - 45).coerceAtLeast(0) * 2).coerceAtMost(150)
        val leadPenalty = (firstPos * 5).coerceAtMost(120)
        val raw = 600 + densityBonus + consecutiveBonus + boundaryBonus - gapPenalty - leadPenalty
        return raw.coerceIn(1, SCORE_SUBSEQUENCE_MAX)
    }

    private fun findBestWordBoundaryIndex(nc: String, needle: String): Int {
        var idx = nc.indexOf(needle)
        var bestBoundary = -1
        while (idx >= 0) {
            if (idx > 0 && isWordSeparator(nc[idx - 1])) {
                val end = idx + needle.length
                val isFullWord = end == nc.length || isWordSeparator(nc[end])
                if (isFullWord) return idx // Earliest full-word match is strictly best.
                if (bestBoundary < 0) bestBoundary = idx
            }
            idx = nc.indexOf(needle, idx + 1)
        }
        return bestBoundary
    }

    private fun splitTokens(normalized: String): List<String> {
        if (' ' !in normalized) return listOf(normalized)
        val tokens = ArrayList<String>(4)
        var start = 0
        for (i in normalized.indices) {
            if (normalized[i] == ' ') {
                if (i > start) tokens.add(normalized.substring(start, i))
                start = i + 1
            }
        }
        if (start < normalized.length) tokens.add(normalized.substring(start))
        return tokens
    }

    private fun joinWithSpaces(parts: List<String>): String {
        var total = parts.size - 1
        for (i in parts.indices) total += parts[i].length
        val sb = StringBuilder(total)
        for (i in parts.indices) {
            if (i > 0) sb.append(' ')
            sb.append(parts[i])
        }
        return sb.toString()
    }

    private fun isAllAscii(text: String): Boolean {
        for (i in text.indices) {
            if (text[i].code >= 0x80) return false
        }
        return true
    }

    private fun isLatinCombiningDiacritic(ch: Char): Boolean =
        ch in '\u0300'..'\u036F' || ch in '\u1AB0'..'\u1AFF' || ch in '\u1DC0'..'\u1DFF' || ch in '\u20D0'..'\u20FF' || ch in '\uFE20'..'\uFE2F'

    private fun isWordSeparator(ch: Char): Boolean = !ch.isLetterOrDigit()
}
