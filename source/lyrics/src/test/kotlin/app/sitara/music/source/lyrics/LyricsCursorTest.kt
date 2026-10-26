package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LyricsCursorTest {
    private val lyrics = LrcParser.parse(
        "[00:01.00]<00:01.00>one <00:02.00>two\n[00:03.00]three\n[00:06.00]four",
        trackDurationMs = 8_000,
    )

    @Test
    fun `no active line before the first timestamp`() {
        assertEquals(-1, LyricsCursor.activeLineIndex(lyrics.lines, 500))
    }

    @Test
    fun `finds the active line by binary search`() {
        assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, 1_000))
        assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, 2_999))
        assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000))
        assertEquals(2, LyricsCursor.activeLineIndex(lyrics.lines, 7_999))
    }

    @Test
    fun `at one and a half times speed each line starts on its media time, sooner by the clock`() {
        // The player reports media time, which runs 1.5 ms per clock ms at 1.5x; the screen samples it every 250 ms.
        val samples = (0L..6_000L step 250).map { clockMs -> clockMs to clockMs * 3 / 2 }
        val shownAt = lyrics.lines.indices.map { line ->
            samples.first { (_, mediaMs) -> LyricsCursor.activeLineIndex(lyrics.lines, mediaMs) == line }.first
        }
        assertEquals(listOf(750L, 2_000L, 4_000L), shownAt, "lines at 1 s, 3 s and 6 s of the song")
    }

    @Test
    fun `reports word progress inside a line`() {
        val line = lyrics.lines[0]
        assertEquals(0f, LyricsCursor.wordProgress(line.words[0], 1_000))
        assertEquals(0.5f, LyricsCursor.wordProgress(line.words[0], 1_500))
        assertEquals(1f, LyricsCursor.wordProgress(line.words[0], 2_500))
        assertEquals(1, LyricsCursor.activeWordIndex(line, 2_100))
    }

    @Test
    fun `plain lyrics never have an active line`() {
        val plain = Lyrics(listOf(LyricsLine(0, 0, "just"), LyricsLine(0, 0, "words")), synced = false)
        assertEquals(-1, LyricsCursor.activeLineIndex(plain, 99_000))
        assertEquals(0, LyricsCursor.activeLineIndex(lyrics, 1_000))
    }

    @Test
    fun `a positive offset activates the previous line at a boundary`() {
        assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000))
        assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, 0)))
        assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, 500)))
        assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(6_000, 500)))
    }

    @Test
    fun `a negative offset activates the next line at a boundary`() {
        assertEquals(-1, LyricsCursor.activeLineIndex(lyrics.lines, 500))
        assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(500, -500)))
        assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000))
        assertEquals(2, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, -3_000)))
    }

    @Test
    fun `the offset never moves the song before its start`() {
        assertEquals(0, LyricsCursor.offsetPosition(200, 5_000))
        assertEquals(0, LyricsCursor.seekPosition(1_000, -5_000))
    }

    @Test
    fun `a tapped line seeks to the inverse of its offset`() {
        assertEquals(3_500, LyricsCursor.seekPosition(3_000, 500))
        assertEquals(2_500, LyricsCursor.seekPosition(3_000, -500))
        for (offset in listOf(-500L, 0L, 500L)) {
            val seek = LyricsCursor.seekPosition(3_000, offset)
            assertEquals(3_000, LyricsCursor.offsetPosition(seek, offset), "offset $offset round trips")
        }
    }

    @Test
    fun `karaoke and word lookups share the lyric offset`() {
        val line = lyrics.lines[0]
        assertEquals(0.5f, LyricsCursor.wordProgress(line.words[0], 1_000, -500))
        assertEquals(1, LyricsCursor.activeWordIndex(line, 1_750, -500))
        val karaoke = LrcParser.parse("[00:01.00]Oh <00:01.50>Hel<00:02.00>lo <00:02.50>world\n[00:04.00]Next").lines.first()
        assertEquals(KaraokeSweep(sungEnd = 3, activeStart = 3, activeEnd = 6, activeProgress = 0.5f), LyricsCursor.sweep(karaoke, 1_250, -500))
    }

    @Test
    fun `karaoke sweep reports character offsets for sung and active spans`() {
        val line = LrcParser.parse("[00:01.00]Oh <00:01.50>Hel<00:02.00>lo <00:02.50>world\n[00:04.00]Next").lines.first()
        assertEquals(KaraokeSweep(sungEnd = 0, activeStart = 0, activeEnd = 0, activeProgress = 0f), LyricsCursor.sweep(line, 500))
        assertEquals(KaraokeSweep(sungEnd = 3, activeStart = 3, activeEnd = 6, activeProgress = 0.5f), LyricsCursor.sweep(line, 1_750))
        val done = LyricsCursor.sweep(line, 9_000)
        assertEquals(line.text.length, done.sungEnd)
        assertEquals(done.activeStart, done.activeEnd)
    }
}
