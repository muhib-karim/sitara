package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord

data class KaraokeSweep(val sungEnd: Int, val activeStart: Int, val activeEnd: Int, val activeProgress: Float)

object LyricsCursor {
    fun offsetPosition(positionMs: Long, offsetMs: Long): Long = (positionMs - offsetMs).coerceAtLeast(0)

    fun seekPosition(startMs: Long, offsetMs: Long): Long = (startMs + offsetMs).coerceAtLeast(0)

    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        var lo = 0
        var hi = lines.lastIndex
        var found = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].startMs <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1
        }
        return found
    }

    fun activeLineIndex(lyrics: Lyrics, positionMs: Long): Int = if (lyrics.synced) activeLineIndex(lyrics.lines, positionMs) else -1

    fun sweep(line: LyricsLine, positionMs: Long, offsetMs: Long): KaraokeSweep = sweep(line, offsetPosition(positionMs, offsetMs))

    fun activeWordIndex(line: LyricsLine, positionMs: Long, offsetMs: Long): Int = activeWordIndex(line, offsetPosition(positionMs, offsetMs))

    fun wordProgress(word: LyricsWord, positionMs: Long, offsetMs: Long): Float = wordProgress(word, offsetPosition(positionMs, offsetMs))

    fun sweep(line: LyricsLine, positionMs: Long): KaraokeSweep {
        var offset = 0
        for (word in line.words) {
            val end = offset + word.text.length
            if (positionMs < word.endMs) {
                val progress = if (positionMs < word.startMs) 0f else wordProgress(word, positionMs)
                return KaraokeSweep(offset, offset, if (progress > 0f) end else offset, progress)
            }
            offset = end
        }
        return KaraokeSweep(offset, offset, offset, 0f)
    }

    fun activeWordIndex(line: LyricsLine, positionMs: Long): Int {
        val firstAfter = line.words.indexOfFirst { it.startMs > positionMs }
        return if (firstAfter < 0) line.words.lastIndex else firstAfter - 1
    }

    fun wordProgress(word: LyricsWord, positionMs: Long): Float =
        ((positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
}
