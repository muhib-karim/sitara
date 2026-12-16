package app.sitara.music.source.lyrics

import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsWord
import kotlin.math.roundToLong

object LrcParser {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]"""); private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE); private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(text: String, trackDurationMs: Long? = null): Lyrics {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L; val raw = mutableListOf<Pair<Long, String>>(); val plain = mutableListOf<String>()
        for (rawLine in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            val stamps = mutableListOf<Long>(); var rest = rawLine
            while (true) { val m = lineTag.find(rest)?.takeIf { it.range.first == 0 } ?: break; stamps += toMs(m.groupValues) - offset; rest = rest.substring(m.range.last + 1) }
            when { stamps.isNotEmpty() -> stamps.forEach { raw += it.coerceAtLeast(0) to rest.trim() }; !metaTag.matches(rawLine) -> plain += rawLine }
        }
        if (raw.isEmpty()) return Lyrics(plain.map { LyricsLine(0, 0, it) }, synced = false)
        val sorted = raw.sortedBy { it.first }
        return Lyrics(sorted.mapIndexed { i, (start, body) -> buildLine(start, (sorted.getOrNull(i + 1)?.first ?: (trackDurationMs ?: (start + 4_000L))).coerceAtLeast(start), body, offset) }, synced = true)
    }

    private fun buildLine(start: Long, end: Long, body: String, offset: Long): LyricsLine {
        val marks = wordTag.findAll(body).toList(); if (marks.isEmpty()) return LyricsLine(start, end, body)
        val spans = mutableListOf<Pair<String, Long>>(); val ends = mutableListOf<Long>(); val times = marks.map { (toMs(it.groupValues) - offset).coerceAtLeast(0) }
        val lead = body.substring(0, marks.first().range.first); if (lead.isNotEmpty()) { spans += lead to start; ends += times.first() }
        marks.forEachIndexed { i, m -> val t = body.substring(m.range.last + 1, marks.getOrNull(i + 1)?.range?.first ?: body.length); if (t.isNotEmpty()) { spans += t to times[i]; ends += times.getOrNull(i + 1) ?: end } }
        val words = spans.mapIndexed { i, (t, ws) -> LyricsWord(t, ws, ends[i].coerceAtLeast(ws)) }; return LyricsLine(start, end, words.joinToString("") { it.text }, words)
    }

    private fun toMs(g: List<String>) = g[1].toLong() * 60_000 + g[2].toLong() * 1_000 + when (g[3].length) { 0 -> 0L; 1 -> g[3].toLong() * 100; 2 -> g[3].toLong() * 10; else -> g[3].toLong() }
}

/** Pure-Kotlin Apple Music / W3C TTML timed-text parser (line/word timing, duet agents, x-bg vocals). */
object TtmlParser {
    private val PARAGRAPH = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPAN = Regex("<span\\b([^>]*)>(.*?)</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG = Regex("<[^>]+>"); private val ATTR = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*"([^"]*)""""); private val SPACES = Regex("\\s+")

    fun parse(xml: String, source: String? = null, matched: LyricsSong? = null): Lyrics? {
        if (!xml.contains("<p", true)) return null; val lines = mutableListOf<LyricsLine>(); var leadAgent: String? = null
        for (p in PARAGRAPH.findAll(xml)) {
            val attrs = ATTR.findAll(p.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2] }; val body = p.groupValues[2]
            val agent = attrs["ttm:agent"]?.trim()?.takeIf { it.isNotEmpty() }; if (agent != null && leadAgent == null) leadAgent = agent
            val voice = when { attrs["ttm:role"].equals("x-bg", true) -> LyricVoice.BACKGROUND; agent != null && leadAgent != null && agent != leadAgent -> LyricVoice.OPPOSITE; else -> LyricVoice.LEAD }
            val words = mutableListOf<LyricsWord>(); val mainParts = mutableListOf<String>(); val bgParts = mutableListOf<String>(); var cursor = 0
            for (s in SPAN.findAll(body)) {
                val sa = ATTR.findAll(s.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                val st = dec(TAG.replace(s.groupValues[2], "")).trim(); if (st.isEmpty()) continue
                if (sa["ttm:role"].equals("x-bg", true)) {
                    bgParts += st.trim('(', ')').trim()
                } else {
                    if (' ' in dec(TAG.replace(body.substring(cursor, s.range.first), "")) && mainParts.isNotEmpty() && !mainParts.last().endsWith(' ')) mainParts += " "
                    parseTimestampMs(sa["begin"])?.let { ws -> words += LyricsWord(st, ws, parseTimestampMs(sa["end"])?.coerceAtLeast(ws) ?: (ws + 250L)) }
                    mainParts += st
                }
                cursor = s.range.last + 1
            }
            val mainText = (if (mainParts.isNotEmpty()) mainParts.joinToString(" ") else dec(TAG.replace(body, ""))).trim().replace(SPACES, " ")
            val bgText = bgParts.joinToString(" ").trim().takeIf { it.isNotEmpty() }; if (mainText.isEmpty() && bgText == null) continue
            val startMs = parseTimestampMs(attrs["begin"]) ?: words.firstOrNull()?.startMs ?: continue
            val endMs = (parseTimestampMs(attrs["end"]) ?: words.lastOrNull()?.endMs ?: (startMs + 3_000L)).coerceAtLeast(startMs)
            lines += LyricsLine(startMs, endMs, mainText.ifEmpty { bgText.orEmpty() }, words, if (mainText.isEmpty() && bgText != null) LyricVoice.BACKGROUND else voice, if (mainText.isEmpty()) null else bgText)
        }
        return if (lines.isEmpty()) null else Lyrics(lines.sortedBy { it.startMs }, synced = true, source = source, matched = matched)
    }

    internal fun parseTimestampMs(raw: String?): Long? {
        val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (t.endsWith("ms", true)) return t.dropLast(2).toDoubleOrNull()?.roundToLong()?.coerceAtLeast(0L)
        if (t.endsWith("s", true)) return t.dropLast(1).toDoubleOrNull()?.let { (it * 1_000.0).roundToLong().coerceAtLeast(0L) }
        val p = t.split(':'); val s = p.last().toDoubleOrNull() ?: return null
        val total = when (p.size) { 1 -> s; 2 -> (p[0].toLongOrNull() ?: return null) * 60.0 + s; 3 -> (p[0].toLongOrNull() ?: return null) * 3_600.0 + (p[1].toLongOrNull() ?: return null) * 60.0 + s; else -> return null }
        return (total * 1_000.0).roundToLong().coerceAtLeast(0L)
    }
    private fun dec(t: String) = t.replace("&amp;", "&").replace("&apos;", "'").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
}

data class KaraokeSweep(val sungEnd: Int, val activeStart: Int, val activeEnd: Int, val activeProgress: Float)

object LyricsCursor {
    fun offsetPosition(positionMs: Long, offsetMs: Long): Long = (positionMs - offsetMs).coerceAtLeast(0)
    fun seekPosition(startMs: Long, offsetMs: Long): Long = (startMs + offsetMs).coerceAtLeast(0)
    fun activeLineIndex(lyrics: Lyrics, positionMs: Long): Int = if (lyrics.synced) activeLineIndex(lyrics.lines, positionMs) else -1
    fun sweep(line: LyricsLine, positionMs: Long, offsetMs: Long): KaraokeSweep = sweep(line, offsetPosition(positionMs, offsetMs))
    fun activeWordIndex(line: LyricsLine, positionMs: Long, offsetMs: Long): Int = activeWordIndex(line, offsetPosition(positionMs, offsetMs))
    fun wordProgress(word: LyricsWord, positionMs: Long, offsetMs: Long): Float = wordProgress(word, offsetPosition(positionMs, offsetMs))
    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        var lo = 0; var hi = lines.lastIndex; var found = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (lines[mid].startMs <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1 }
        return found
    }
    fun sweep(line: LyricsLine, positionMs: Long): KaraokeSweep {
        var off = 0; for (w in line.words) { val end = off + w.text.length; if (positionMs < w.endMs) { val p = if (positionMs < w.startMs) 0f else wordProgress(w, positionMs); return KaraokeSweep(off, off, if (p > 0f) end else off, p) }; off = end }
        return KaraokeSweep(off, off, off, 0f)
    }
    fun activeWordIndex(line: LyricsLine, positionMs: Long): Int = line.words.indexOfFirst { it.startMs > positionMs }.let { if (it < 0) line.words.lastIndex else it - 1 }
    fun wordProgress(word: LyricsWord, positionMs: Long): Float = ((positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
}
