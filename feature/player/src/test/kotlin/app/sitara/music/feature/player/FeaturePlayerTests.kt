package app.sitara.music.feature.player

import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LrcParser
import app.sitara.music.source.lyrics.LyricsCursor
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class KaraokeSweepTest {
    private val line = LyricsLine(1_000, 4_000, "Sitara light the dark", words = listOf(LyricsWord("Sitara ", 1_000, 1_800), LyricsWord("light ", 1_800, 2_600), LyricsWord("the ", 2_600, 3_200), LyricsWord("dark", 3_200, 4_000)))

    @Test fun `mid-word sweep produces sung, illuminated active, and dimmed unsung spans`() {
        val styled = buildKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs = 2_200, offsetMs = 0L), Color.White, Color(0xFFFF9F1C))
        assertEquals(line.text, styled.text); assertEquals(3, styled.spanStyles.size)
        val sung = styled.spanStyles[0]; assertEquals(0, sung.start); assertEquals(7, sung.end); assertEquals(Color.White, sung.item.color)
        val active = styled.spanStyles[1]; assertEquals(7, active.start); assertEquals(13, active.end); assertTrue("active alpha interpolates smoothly", active.item.color.alpha in 0.80f..0.85f)
        val unsung = styled.spanStyles[2]; assertEquals(13, unsung.start); assertEquals(line.text.length, unsung.end); assertEquals(0.50f, unsung.item.color.alpha, 0.01f)
    }
    @Test fun `completed line renders fully in crisp content colour`() { val styled = buildKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs = 4_500, offsetMs = 0L), Color.White, Color(0xFFFF9F1C)); assertEquals(1, styled.spanStyles.size); assertEquals(0, styled.spanStyles[0].start); assertEquals(line.text.length, styled.spanStyles[0].end); assertEquals(Color.White, styled.spanStyles[0].item.color) }
    @Test fun `out-of-bounds sweep values clamp safely without crashing`() { val styled = buildKaraokeLine("Hi", KaraokeSweep(sungEnd = -5, activeStart = 999, activeEnd = 2000, activeProgress = 2.5f), Color.White, Color(0xFFFF9F1C)); assertEquals("Hi", styled.text); assertTrue(styled.spanStyles.all { it.start in 0..2 && it.end in it.start..2 }) }
}

/** Lines picked for a share card stay one run of one to five lines; a tap moves its nearer end. */
class LyricSelectionTest {
    @Test fun aTapBelowReachesDownToTheTappedLine() = assertEquals(3..6, extendSelection(3..4, 6))
    @Test fun aTapAboveReachesUpToTheTappedLine() = assertEquals(1..4, extendSelection(3..4, 1))
    @Test fun aFarTapKeepsFiveLinesEndingAtTheTappedOne() { assertEquals(6..10, extendSelection(3..4, 10)); assertEquals(1..5, extendSelection(8..9, 1)) }
    @Test fun aTapOnAnEndLetsThatLineGo() { assertEquals(4..6, extendSelection(3..6, 3)); assertEquals(3..5, extendSelection(3..6, 6)) }
    @Test fun aTapInsideEndsTheRunThere() = assertEquals(3..4, extendSelection(3..6, 4))
    @Test fun theLastLineLeftStaysPicked() = assertEquals(5..5, extendSelection(5..5, 5))
}

/** The source sheet's Timing controls move synced lyrics only, in half seconds, and stop at five seconds either way. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LyricsOffsetTest {
    @get:Rule val compose = createComposeRule()
    private val synced = LrcParser.parse("[00:01.00]first\n[00:05.00]second\n[00:09.00]third", trackDurationMs = 12_000).copy(source = "LRCLIB")
    private var offset by mutableLongStateOf(0L)
    private val changes = mutableListOf<Long>()
    private fun render(lyrics: Lyrics = synced, startMs: Long = 0L) {
        offset = startMs
        compose.setContent { SitaraTheme(SitaraSettings(reducedMotion = true)) { LyricsSourceList(state = PlayerUiState(lyrics = LyricsState.Found(lyrics), lyricsOffsetMs = offset), onChoose = {}, onOffsetChange = { offset = it; changes += it }) } }
    }
    private fun value() = compose.onNodeWithTag("lyrics_offset_value")

    @Test fun halfSecondButtonsMoveBackAndForwardAndReset() {
        render(); compose.onNodeWithText("Timing").assertExists(); value().assertTextEquals("0.0 s")
        compose.onNodeWithTag("lyrics_offset_earlier").performClick(); value().assertTextEquals("-0.5 s")
        compose.onNodeWithTag("lyrics_offset_later").performClick(); compose.onNodeWithTag("lyrics_offset_later").performClick(); value().assertTextEquals("+0.5 s")
        compose.onNodeWithTag("lyrics_offset_reset").performClick(); value().assertTextEquals("0.0 s"); assertEquals(listOf(-500L, 0L, 500L, 0L), changes)
    }
    @Test fun theOffsetStopsAtFiveSecondsForward() { render(startMs = 5_000); compose.onNodeWithTag("lyrics_offset_later").performClick(); value().assertTextEquals("+5.0 s"); assertEquals(listOf(5_000L), changes) }
    @Test fun theOffsetStopsAtFiveSecondsBack() { render(startMs = -5_000); compose.onNodeWithTag("lyrics_offset_earlier").performClick(); value().assertTextEquals("-5.0 s"); assertEquals(listOf(-5_000L), changes) }
    @Test fun plainLyricsHaveNoTimingControls() { render(lyrics = synced.copy(synced = false)); compose.onNodeWithText("Timing").assertDoesNotExist(); compose.onNodeWithTag("lyrics_offset_reset").assertDoesNotExist() }
    @Test fun theOffsetReadsAsSignedTenthsOfASecond() { assertEquals("0.0 s", offsetLabel(0)); assertEquals("+1.0 s", offsetLabel(1_000)); assertEquals("-0.5 s", offsetLabel(-500)) }
}

@Suppress("DEPRECATION")
class SystemBarAppearanceTest {
    @Test fun `opening dark player clears dark icons without changing layout flags`() { val layout = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN; val light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; assertEquals(layout, systemBarFlags(layout or light, darkIcons = false)); assertEquals(layout or light, systemBarFlags(layout, darkIcons = true)) }
}

/** A lyric line reads right to left when its first letter with a direction does: Urdu and Arabic, not Bangla or Hindi. */
class TextDirectionTest {
    @Test fun urduAndArabicReadRightToLeft() { assertTrue(isRightToLeft("ہزاروں خواہشیں ایسی کہ ہر خواہش پہ دم نکلے")); assertTrue(isRightToLeft("«حبيبي» 2024")) }
    @Test fun banglaHindiAndLatinReadLeftToRight() { assertFalse(isRightToLeft("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি।")); assertFalse(isRightToLeft("पोथी पढ़ि पढ़ि जग मुआ, पंडित भया न कोय।")); assertFalse(isRightToLeft("(1, 2) Paper lanterns")) }
    @Test fun aLineWithNoLettersReadsLeftToRight() = assertFalse(isRightToLeft("… 123 …"))
}

class WaveformScrubberTest {
    @Test fun `waveform has 48 deterministic bars within musical bounds`() { val first = waveformBars("track-saffron-01"); assertArrayEquals(first, waveformBars("track-saffron-01"), 0f); assertTrue(first.size == WAVEFORM_BARS); first.forEach { a -> assertTrue("amplitude finite", a.isFinite()); assertTrue("amplitude in bounds ($a)", a in 0.18f..1.0f) } }
    @Test fun `different tracks produce distinct smooth harmonic profiles`() { val a = waveformBars("track-alpha"); val b = waveformBars("track-beta"); assertFalse("distinct tracks should differ", a.contentEquals(b)); val maxStep = (1 until a.size).maxOf { i -> abs(a[i] - a[i - 1]) }; assertTrue("adjacent bars stay smooth ($maxStep)", maxStep < 0.65f) }
    @Test fun `null and blank track ids still yield a valid waveform`() { val fromNull = waveformBars(null); assertArrayEquals(fromNull, waveformBars("   "), 0f); assertTrue(fromNull.size == WAVEFORM_BARS) }
}
