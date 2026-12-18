package app.sitara.music.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.testing.unit.GlanceAppWidgetUnitTest
import androidx.glance.appwidget.testing.unit.assertHasRunCallbackClickAction
import androidx.glance.appwidget.testing.unit.assertHasSendBroadcastClickAction
import androidx.glance.appwidget.testing.unit.runGlanceAppWidgetUnitTest
import androidx.glance.testing.unit.hasContentDescription
import androidx.glance.testing.unit.hasStartActivityClickAction
import androidx.glance.testing.unit.hasText
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.MainActivity
import app.sitara.music.core.designsystem.ArtworkPalette
import app.sitara.music.core.designsystem.CoverColors
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.PlaybackSnapshot
import app.sitara.music.core.player.QueueState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private fun widgetSong(n: Int) = Track("id$n", "Song $n", "Artist $n", "Album", 200_000, Artwork(listOf(0xFF336699.toInt())))

/** What the widget draws and what each control does, as TalkBack and a tap reach them. */
@RunWith(RobolectricTestRunner::class)
class WidgetContentTest {
    private val song = widgetSong(1); private val colors = widgetColors(song.artwork, cover = null)
    private fun GlanceAppWidgetUnitTest.show(state: WidgetState, tall: Boolean) { setContext(ApplicationProvider.getApplicationContext()); setAppWidgetSize(if (tall) DpSize(300.dp, 140.dp) else DpSize(300.dp, 64.dp)); provideComposable { SitaraWidgetContent(state, cover = null, colors = colors) } }

    @Test fun `the tall widget names every control, and each one acts`() = runGlanceAppWidgetUnitTest { show(WidgetState.NowPlaying(song, playing = true, liked = false, failed = false, positionMs = 50_000, durationMs = 200_000), tall = true); onNode(hasText("Song 1")).assertExists(); onNode(hasText("Artist 1")).assertExists(); onNode(hasContentDescription("Previous song")).assertHasRunCallbackClickAction<SkipPrevious>(); onNode(hasContentDescription("Pause")).assertHasRunCallbackClickAction<TogglePlayback>(); onNode(hasContentDescription("Next song")).assertHasRunCallbackClickAction<SkipNext>(); onNode(hasContentDescription("Like")).assertHasRunCallbackClickAction<ToggleLike>(); onNode(hasStartActivityClickAction<MainActivity>(actionParametersOf(OpenPlayer to true))).assertExists() }
    @Test fun `a liked, paused song offers to play and to unlike`() = runGlanceAppWidgetUnitTest { show(WidgetState.NowPlaying(song, playing = false, liked = true, failed = false, positionMs = 0, durationMs = 200_000), tall = true); onNode(hasContentDescription("Play")).assertHasRunCallbackClickAction<TogglePlayback>(); onNode(hasContentDescription("Remove from liked songs")).assertHasRunCallbackClickAction<ToggleLike>() }
    @Test fun `the one-row widget keeps the transport and leaves the heart to the tall one`() = runGlanceAppWidgetUnitTest { show(WidgetState.NowPlaying(song, playing = true, liked = false, failed = false, positionMs = 0, durationMs = 200_000), tall = false); onNode(hasContentDescription("Pause")).assertHasRunCallbackClickAction<TogglePlayback>(); onNode(hasContentDescription("Next song")).assertExists(); onNode(hasContentDescription("Like")).assertDoesNotExist() }
    @Test fun `a song that could not be played says so and offers to try again`() = runGlanceAppWidgetUnitTest { show(WidgetState.NowPlaying(song, playing = false, liked = false, failed = true, positionMs = 0, durationMs = 200_000), tall = true); onNode(hasText("Couldn’t play this song")).assertExists(); onNode(hasContentDescription("Try again")).assertHasRunCallbackClickAction<TogglePlayback>() }
    @Test fun `idle with a saved queue, Play something resumes it`() = runGlanceAppWidgetUnitTest { show(WidgetState.Idle(canResume = true), tall = true); onNode(hasText("Play something")).assertHasSendBroadcastClickAction(resumeIntent(ApplicationProvider.getApplicationContext())) }
    @Test fun `idle with nothing to resume, Play something opens Home`() = runGlanceAppWidgetUnitTest { show(WidgetState.Idle(canResume = false), tall = false); onNode(hasText("Play something")).assertExists(); onNode(hasStartActivityClickAction<MainActivity>()).assertExists(); onNode(hasContentDescription("Pause")).assertDoesNotExist() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class WidgetStateTest {
    private val songs = (1..2).map(::widgetSong); private val queue = QueueState().setQueue(songs)
    private fun snapshot(playing: Boolean = true, positionMs: Long = 50_000, durationMs: Long = 200_000, failed: Boolean = false) = PlaybackSnapshot(queue, playing, positionMs, durationMs, failedUid = queue.currentEntry!!.uid.takeIf { failed })

    @Test fun `with nothing loaded the widget is idle and says whether there is a queue to resume`() { assertEquals(WidgetState.Idle(canResume = true), widgetState(null, liked = false, canResume = true)); assertEquals(WidgetState.Idle(canResume = false), widgetState(PlaybackSnapshot(), liked = false, canResume = false)) }
    @Test fun `a playing song shows as playing with how far it has got`() { assertEquals(WidgetState.NowPlaying(songs[0], playing = true, liked = true, failed = false, positionMs = 50_000, durationMs = 200_000), widgetState(snapshot(), liked = true, canResume = false)); assertEquals(0.25f, (widgetState(snapshot(), liked = true, canResume = false) as WidgetState.NowPlaying).progress) }
    @Test fun `a paused song shows as paused`() { val state = widgetState(snapshot(playing = false), liked = false, canResume = true) as WidgetState.NowPlaying; assertEquals(false, state.playing); assertEquals(songs[0], state.track) }
    @Test fun `a song that could not be played shows as failed`() = assertTrue((widgetState(snapshot(playing = false, failed = true), liked = false, canResume = false) as WidgetState.NowPlaying).failed)
    @Test fun `progress stays between the start and the end, and is zero while the length is unknown`() { assertEquals(0f, (widgetState(snapshot(durationMs = 0), false, false) as WidgetState.NowPlaying).progress); assertEquals(1f, (widgetState(snapshot(positionMs = 300_000), false, false) as WidgetState.NowPlaying).progress) }
    @Test fun `the widget redraws when what it shows changes, moves its progress every 15 s while playing, and never while paused`() = runTest {
        val states = MutableStateFlow(widgetState(snapshot(playing = false), liked = false, canResume = false)); var refreshes = 0; val refresh = { refreshes++; val now = states.value as WidgetState.NowPlaying; states.value = now.copy(positionMs = now.positionMs + 15_000) }
        val shown = mutableListOf<WidgetState>(); val job = launch { shownWidgetStates(states, refresh).collect { shown += it } }; runCurrent(); assertEquals(1, shown.size)
        advanceTimeBy(10 * 60_000); states.value = widgetState(snapshot(playing = false, positionMs = 55_000), liked = false, canResume = false); runCurrent(); assertEquals("paused: no ticks, and a few seconds' move draws nothing", 1, shown.size); assertEquals(0, refreshes)
        states.value = widgetState(snapshot(playing = true), liked = false, canResume = false); runCurrent(); assertEquals(2, shown.size); advanceTimeBy(15_001); assertEquals(1, refreshes); assertEquals("the progress line moves after 15 s of playing", 3, shown.size); assertEquals(65_000L, (shown.last() as WidgetState.NowPlaying).positionMs)
        states.value = (states.value as WidgetState.NowPlaying).copy(liked = true); runCurrent(); assertEquals("liking the song redraws at once", 4, shown.size); states.value = (states.value as WidgetState.NowPlaying).copy(playing = false); runCurrent(); val drawn = shown.size; advanceTimeBy(10 * 60_000); assertEquals("pausing stops the ticks", drawn, shown.size); assertEquals(1, refreshes); job.cancel()
    }
    @Test fun `cover colours give text, buttons and the progress line contrast on the widget's background`() { listOf(0xFFF2A33A, 0xFF3B6FD8, 0xFFFFFFFF, 0xFF000000, 0xFF777777, 0xFFE53935, 0xFF2E7D32, 0xFFFFEB3B).map { it.toInt() }.forEach { main -> listOf(null, CoverColors(listOf(main, 0xFF00BCD4.toInt()), main)).forEach { cover -> val colors = widgetColors(Artwork(listOf(main)), cover); assertTrue("text on ${main.toString(16)}", ArtworkPalette.contrast(colors.content, colors.background) >= 4.5); assertTrue("play icon on ${main.toString(16)}", ArtworkPalette.contrast(colors.onAccent, colors.accent) >= 4.5); assertTrue("play button against the background on ${main.toString(16)}", ArtworkPalette.contrast(colors.accent, colors.background) >= 3.0) } } }
}
