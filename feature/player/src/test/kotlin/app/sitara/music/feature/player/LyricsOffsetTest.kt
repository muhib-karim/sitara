package app.sitara.music.feature.player

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.source.lyrics.LrcParser
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
        compose.setContent {
            SitaraTheme(SitaraSettings(reducedMotion = true)) {
                LyricsSourceList(
                    state = PlayerUiState(lyrics = LyricsState.Found(lyrics), lyricsOffsetMs = offset),
                    onChoose = {},
                    onOffsetChange = { offset = it; changes += it },
                )
            }
        }
    }

    private fun value() = compose.onNodeWithTag("lyrics_offset_value")

    @Test
    fun halfSecondButtonsMoveBackAndForwardAndReset() {
        render()
        compose.onNodeWithText("Timing").assertExists()
        value().assertTextEquals("0.0 s")

        compose.onNodeWithTag("lyrics_offset_earlier").performClick()
        value().assertTextEquals("-0.5 s")

        compose.onNodeWithTag("lyrics_offset_later").performClick()
        compose.onNodeWithTag("lyrics_offset_later").performClick()
        value().assertTextEquals("+0.5 s")

        compose.onNodeWithTag("lyrics_offset_reset").performClick()
        value().assertTextEquals("0.0 s")
        assertEquals(listOf(-500L, 0L, 500L, 0L), changes)
    }

    @Test
    fun theOffsetStopsAtFiveSecondsForward() {
        render(startMs = 5_000)
        compose.onNodeWithTag("lyrics_offset_later").performClick()
        value().assertTextEquals("+5.0 s")
        assertEquals(listOf(5_000L), changes)
    }

    @Test
    fun theOffsetStopsAtFiveSecondsBack() {
        render(startMs = -5_000)
        compose.onNodeWithTag("lyrics_offset_earlier").performClick()
        value().assertTextEquals("-5.0 s")
        assertEquals(listOf(-5_000L), changes)
    }

    @Test
    fun plainLyricsHaveNoTimingControls() {
        render(lyrics = synced.copy(synced = false))
        compose.onNodeWithText("Timing").assertDoesNotExist()
        compose.onNodeWithTag("lyrics_offset_reset").assertDoesNotExist()
    }

    @Test
    fun theOffsetReadsAsSignedTenthsOfASecond() {
        assertEquals("0.0 s", offsetLabel(0))
        assertEquals("+1.0 s", offsetLabel(1_000))
        assertEquals("-0.5 s", offsetLabel(-500))
    }
}
