package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord

object LrcParser {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")
    private const val LAST_LINE_FALLBACK_MS = 4_000L

    fun parse(text: String, trackDurationMs: Long? = null): Lyrics {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val raw = mutableListOf<Pair<Long, String>>()
        val plain = mutableListOf<String>()
        for (rawLine in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            val stamps = mutableListOf<Long>()
            var rest = rawLine
            while (true) {
                val m = lineTag.find(rest)?.takeIf { it.range.first == 0 } ?: break
                stamps += toMs(m.groupValues) - offset
                rest = rest.substring(m.range.last + 1)
            }
            when {
                stamps.isNotEmpty() -> stamps.forEach { raw += it.coerceAtLeast(0) to rest.trim() }
                !metaTag.matches(rawLine) -> plain += rawLine
            }
        }
        if (raw.isEmpty()) return Lyrics(plain.map { LyricsLine(0, 0, it) }, synced = false)
        val sorted = raw.sortedBy { it.first }
        val lines = sorted.mapIndexed { i, (start, body) ->
            val end = sorted.getOrNull(i + 1)?.first ?: (trackDurationMs ?: (start + LAST_LINE_FALLBACK_MS))
            buildLine(start, end.coerceAtLeast(start), body, offset)
        }
        return Lyrics(lines, synced = true)
    }

    private fun buildLine(start: Long, end: Long, body: String, offset: Long): LyricsLine {
        val marks = wordTag.findAll(body).toList()
        if (marks.isEmpty()) return LyricsLine(start, end, body)
        val spans = mutableListOf<Pair<String, Long>>()
        val ends = mutableListOf<Long>()
        val tagTimes = marks.map { (toMs(it.groupValues) - offset).coerceAtLeast(0) }
        val lead = body.substring(0, marks.first().range.first)
        if (lead.isNotEmpty()) { spans += lead to start; ends += tagTimes.first() }
        marks.forEachIndexed { i, m ->
            val text = body.substring(m.range.last + 1, marks.getOrNull(i + 1)?.range?.first ?: body.length)
            if (text.isNotEmpty()) { spans += text to tagTimes[i]; ends += tagTimes.getOrNull(i + 1) ?: end }
        }
        val words = spans.mapIndexed { i, (text, wStart) -> LyricsWord(text, wStart, ends[i].coerceAtLeast(wStart)) }
        return LyricsLine(start, end, words.joinToString("") { it.text }, words)
    }

    private fun toMs(groups: List<String>): Long {
        val f = groups[3]
        val millis = when (f.length) {
            0 -> 0L
            1 -> f.toLong() * 100
            2 -> f.toLong() * 10
            else -> f.toLong()
        }
        return groups[1].toLong() * 60_000 + groups[2].toLong() * 1_000 + millis
    }
}
