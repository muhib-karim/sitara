package app.sitara.music.source.lyrics

import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsWord
import kotlin.math.roundToLong

/** Pure-Kotlin Apple Music / W3C TTML timed-text parser (line/word timing, duet agents, x-bg vocals). */
object TtmlParser {
    private val PARAGRAPH = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPAN = Regex("<span\\b([^>]*)>(.*?)</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG = Regex("<[^>]+>")
    private val ATTR = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*"([^"]*)"""")
    private val SPACES = Regex("\\s+")

    fun parse(xml: String, source: String? = null, matched: LyricsSong? = null): Lyrics? {
        if (!xml.contains("<p", ignoreCase = true)) return null
        val lines = mutableListOf<LyricsLine>()
        var leadAgent: String? = null
        for (pMatch in PARAGRAPH.findAll(xml)) {
            val attrs = parseAttrs(pMatch.groupValues[1])
            val body = pMatch.groupValues[2]
            val pBegin = parseTimestampMs(attrs["begin"])
            val pEnd = parseTimestampMs(attrs["end"])
            val agent = attrs["ttm:agent"]?.trim()?.takeIf { it.isNotEmpty() }
            if (agent != null && leadAgent == null) leadAgent = agent
            val voice = when {
                attrs["ttm:role"].equals("x-bg", ignoreCase = true) -> LyricVoice.BACKGROUND
                agent != null && leadAgent != null && agent != leadAgent -> LyricVoice.OPPOSITE
                else -> LyricVoice.LEAD
            }
            val words = mutableListOf<LyricsWord>()
            val mainParts = mutableListOf<String>()
            val bgParts = mutableListOf<String>()
            var cursor = 0
            for (span in SPAN.findAll(body)) {
                val spanAttrs = parseAttrs(span.groupValues[1])
                val spanText = decodeEntities(TAG.replace(span.groupValues[2], "")).trim()
                if (spanText.isEmpty()) continue
                if (spanAttrs["ttm:role"].equals("x-bg", ignoreCase = true)) {
                    bgParts += spanText.trim('(', ')').trim()
                } else {
                    val before = decodeEntities(TAG.replace(body.substring(cursor, span.range.first), ""))
                    if (' ' in before && mainParts.isNotEmpty() && !mainParts.last().endsWith(' ')) mainParts += " "
                    parseTimestampMs(spanAttrs["begin"])?.let { wStart ->
                        val wEnd = parseTimestampMs(spanAttrs["end"])?.coerceAtLeast(wStart) ?: (wStart + 250L)
                        words += LyricsWord(spanText, wStart, wEnd)
                    }
                    mainParts += spanText
                }
                cursor = span.range.last + 1
            }
            val mainText = collapseSpaces(if (mainParts.isNotEmpty()) mainParts.joinToString(" ") else decodeEntities(TAG.replace(body, "")))
            val bgText = bgParts.joinToString(" ").trim().takeIf { it.isNotEmpty() }
            if (mainText.isEmpty() && bgText == null) continue
            val startMs = pBegin ?: words.firstOrNull()?.startMs ?: continue
            val endMs = (pEnd ?: words.lastOrNull()?.endMs ?: (startMs + 3_000L)).coerceAtLeast(startMs)
            lines += LyricsLine(
                startMs = startMs,
                endMs = endMs,
                text = mainText.ifEmpty { bgText.orEmpty() },
                words = words,
                voice = if (mainText.isEmpty() && bgText != null) LyricVoice.BACKGROUND else voice,
                backgroundText = if (mainText.isEmpty()) null else bgText,
            )
        }
        return if (lines.isEmpty()) null else Lyrics(lines.sortedBy { it.startMs }, synced = true, source = source, matched = matched)
    }

    internal fun parseTimestampMs(raw: String?): Long? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (text.endsWith("ms", ignoreCase = true)) return text.dropLast(2).toDoubleOrNull()?.roundToLong()?.coerceAtLeast(0L)
        if (text.endsWith("s", ignoreCase = true)) {
            return text.dropLast(1).toDoubleOrNull()?.let { (it * 1_000.0).roundToLong().coerceAtLeast(0L) }
        }
        val parts = text.split(':')
        val secs = parts.last().toDoubleOrNull() ?: return null
        val totalSecs = when (parts.size) {
            1 -> secs
            2 -> (parts[0].toLongOrNull() ?: return null) * 60.0 + secs
            3 -> (parts[0].toLongOrNull() ?: return null) * 3_600.0 + (parts[1].toLongOrNull() ?: return null) * 60.0 + secs
            else -> return null
        }
        return (totalSecs * 1_000.0).roundToLong().coerceAtLeast(0L)
    }

    private fun parseAttrs(raw: String): Map<String, String> =
        ATTR.findAll(raw).associate { it.groupValues[1].lowercase() to it.groupValues[2] }

    private fun decodeEntities(text: String): String = text
        .replace("&amp;", "&").replace("&apos;", "'").replace("&#39;", "'")
        .replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")

    private fun collapseSpaces(text: String): String = text.trim().replace(SPACES, " ")
}
