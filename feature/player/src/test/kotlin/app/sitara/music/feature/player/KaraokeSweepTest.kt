package app.sitara.music.feature.player

import androidx.compose.ui.graphics.Color
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCursor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KaraokeSweepTest {
    private val line = LyricsLine(
        startMs = 1_000,
        endMs = 4_000,
        text = "Sitara light the dark",
        words = listOf(
            LyricsWord("Sitara ", 1_000, 1_800),
            LyricsWord("light ", 1_800, 2_600),
            LyricsWord("the ", 2_600, 3_200),
            LyricsWord("dark", 3_200, 4_000),
        ),
    )

    @Test
    fun `mid-word sweep produces sung, illuminated active, and dimmed unsung spans`() {
        val sweep = LyricsCursor.sweep(line, positionMs = 2_200, offsetMs = 0L)
        val styled = buildKaraokeLine(line.text, sweep, Color.White, Color(0xFFFF9F1C))
        assertEquals(line.text, styled.text)
        assertEquals(3, styled.spanStyles.size)

        val sung = styled.spanStyles[0]
        assertEquals(0, sung.start)
        assertEquals(7, sung.end)
        assertEquals(Color.White, sung.item.color)

        val active = styled.spanStyles[1]
        assertEquals(7, active.start)
        assertEquals(13, active.end)
        assertTrue("active alpha interpolates smoothly", active.item.color.alpha in 0.80f..0.85f)

        val unsung = styled.spanStyles[2]
        assertEquals(13, unsung.start)
        assertEquals(line.text.length, unsung.end)
        assertEquals(0.50f, unsung.item.color.alpha, 0.01f)
    }

    @Test
    fun `completed line renders fully in crisp content colour`() {
        val sweep = LyricsCursor.sweep(line, positionMs = 4_500, offsetMs = 0L)
        val styled = buildKaraokeLine(line.text, sweep, Color.White, Color(0xFFFF9F1C))
        assertEquals(1, styled.spanStyles.size)
        assertEquals(0, styled.spanStyles[0].start)
        assertEquals(line.text.length, styled.spanStyles[0].end)
        assertEquals(Color.White, styled.spanStyles[0].item.color)
    }

    @Test
    fun `out-of-bounds sweep values clamp safely without crashing`() {
        val bogus = KaraokeSweep(sungEnd = -5, activeStart = 999, activeEnd = 2000, activeProgress = 2.5f)
        val styled = buildKaraokeLine("Hi", bogus, Color.White, Color(0xFFFF9F1C))
        assertEquals("Hi", styled.text)
        assertTrue(styled.spanStyles.all { it.start in 0..2 && it.end in it.start..2 })
    }
}
