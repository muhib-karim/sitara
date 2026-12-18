package app.sitara.music.core.player

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.os.Bundle
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaLibraryInfo
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.core.player.automix.AutomixPlanner
import app.sitara.music.core.player.automix.Transition
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.nio.file.Files
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.createTempDirectory
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrossfaderTest {
    private val scope = TestScope()
    private val main = mockk<ExoPlayer>(relaxed = true)
    private val tail = mockk<ExoPlayer>(relaxed = true)
    private fun item(id: String) = MediaItem.Builder().setMediaId(id).setUri("sitara://track/$id").build()
    private val a = item("a")
    private val b = item("b")
    private val c = item("c")
    private val tracks = mapOf("a" to testTrack("a", "Out", album = "First album", durationMs = 240_000), "b" to testTrack("b", "In", album = "Second album", durationMs = 200_000))
    private val beats = mutableMapOf<String, SongBeats>()
    private val mainVolumes = mutableListOf<Float>()
    private val tailParameters = mutableListOf<PlaybackParameters>()
    private val blends = mutableListOf<Transition?>()
    private val target = slot<PlayerMessage.Target>()
    private var position = 0L
    private var tailPosition = 0L
    private var advanceTransport = false
    private var mainAnchorAt = 0L
    private var tailAnchorAt = 0L
    private var incomingDelayMs = 0L
    private var alignmentSeekDelayMs = 0L
    private val alignmentSeekDelays = mutableListOf<Long>()
    private var mainReadyAt = 0L
    private var currentItem = a
    private var tailSpeed = 1f
    private lateinit var crossfader: Crossfader
    @Before fun setUp() {
        every { main.volume = capture(mainVolumes) } just runs
        every { tail.playbackParameters = capture(tailParameters) } answers { if (advanceTransport) { tailPosition = tail.currentPosition; tailAnchorAt = scope.testScheduler.currentTime; tailSpeed = firstArg<PlaybackParameters>().speed } }
        every { main.currentPosition } answers { position + if (advanceTransport) (scope.testScheduler.currentTime - mainAnchorAt).coerceAtLeast(0) else 0 }
        every { main.currentMediaItem } answers { currentItem }; every { main.duration } returns 240_000; every { main.isPlaying } returns true
        every { main.playbackState } answers { if (scope.testScheduler.currentTime >= mainReadyAt) Player.STATE_READY else Player.STATE_BUFFERING }
        every { main.nextMediaItemIndex } answers { if (currentItem == a) 1 else C.INDEX_UNSET }; every { main.currentMediaItemIndex } answers { if (currentItem == a) 0 else 1 }
        every { main.getMediaItemAt(1) } returns b; every { main.repeatMode } returns Player.REPEAT_MODE_OFF
        every { main.pauseAtEndOfMediaItems } returns false; every { main.playbackParameters } returns PlaybackParameters.DEFAULT
        val msg = mockk<PlayerMessage>(relaxed = true)
        every { main.createMessage(capture(target)) } returns msg; every { msg.setLooper(any()) } returns msg
        every { msg.setPosition(any<Int>(), any<Long>()) } returns msg; every { msg.setDeleteAfterDelivery(any()) } returns msg; every { msg.send() } returns msg
        every { main.seekTo(1, any<Long>()) } answers {
            val changed = currentItem != b; currentItem = b; position = secondArg()
            mainReadyAt = scope.testScheduler.currentTime + when {
                changed -> incomingDelayMs
                alignmentSeekDelays.isNotEmpty() -> alignmentSeekDelays.removeAt(0)
                else -> alignmentSeekDelayMs
            }
            mainAnchorAt = mainReadyAt; val info = Player.PositionInfo(null, 1, b, null, 1, position, position, -1, -1)
            crossfader.onPositionDiscontinuity(info, info, Player.DISCONTINUITY_REASON_SEEK); if (changed) crossfader.onMediaItemTransition(b, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        }
        every { tail.playbackState } returns Player.STATE_READY; every { tail.isPlaying } returns true
        every { tail.currentPosition } answers { tailPosition + if (advanceTransport) ((scope.testScheduler.currentTime - tailAnchorAt) * tailSpeed).toLong() else 0 }
        every { tail.play() } answers { tailAnchorAt = scope.testScheduler.currentTime }
        every { tail.seekTo(any<Long>()) } answers { tailPosition = firstArg(); tailAnchorAt = scope.testScheduler.currentTime }
        crossfader = Crossfader(main, tail, scope, trackOf = { tracks[it.mediaId] }, beatsOf = { beats[it] }, now = { scope.testScheduler.currentTime }, onBlend = { blends += it }) {}
    }
    private fun withBeats() { beats["a"] = SongBeats("a", outro = RegionBeats(BeatGrid(124.0, 210_321, 0.8f), -10f, 210_000, 239_000)); beats["b"] = SongBeats("b", intro = RegionBeats(BeatGrid(126.0, 1_480, 0.8f), -12f, 1_450, 30_000)) }
    private fun equalTempoBeats() { withBeats(); beats["a"] = beats.getValue("a").copy(outro = beats.getValue("a").outro!!.copy(grid = BeatGrid(126.0, 210_321, 0.8f))) }
    private val plan get() = AutomixPlanner.plan(beats["a"], 240_000, beats["b"], 6_000)
    private fun playTo(atMs: Long) { position = atMs; crossfader.onIsPlayingChanged(true); scope.runCurrent() }
    private fun blendFor(ms: Long, fadeAtMs: Long) { position = fadeAtMs; mainAnchorAt = scope.testScheduler.currentTime; tailPosition = fadeAtMs; target.captured.handleMessage(0, null); scope.advanceTimeBy(ms); scope.runCurrent() }
    private fun assertNothingLeftBehind() { assertEquals(1f, mainVolumes.last()); assertEquals(PlaybackParameters.DEFAULT, tailParameters.last()); verify { tail.stop() }; assertNull(blends.last()) }
    private fun midBlend() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); blendFor(2_000, plan.fadeAtMs); tailPosition = plan.fadeAtMs + plan.windowMs / 2; scope.advanceTimeBy(100); scope.runCurrent(); assertTrue("the incoming song is not yet at full volume", mainVolumes.last() < 1f) }
    private fun captureBeatPhaseErrors(errors: MutableList<Double>) {
        every { main.volume = capture(mainVolumes) } answers {
            if (firstArg<Float>() > 0f && currentItem == b && blends.lastOrNull()?.onBeat == true) {
                val d = abs(beats.getValue("a").outro!!.grid!!.beatPhase(tail.currentPosition.toDouble()) - beats.getValue("b").intro!!.grid!!.beatPhase(main.currentPosition.toDouble()))
                errors += minOf(d, 1 - d)
            }
        }
    }
    @Test fun `an automix blend is armed for the planned bar line and the next song starts on its own`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); verify { tail.setMediaItem(a, plan.fadeAtMs) }; blendFor(500, plan.fadeAtMs); verify { main.seekTo(1, 1_480) }; assertEquals(PlaybackParameters(126f / 124f, 1f), tailParameters.last()); assertTrue(blends.last()!!.onBeat) }
    @Test fun `automix without beats falls back to a six second crossfade even with crossfade off`() { crossfader.automix = true; playTo(229_000); verify { tail.setMediaItem(a, 234_000) }; blendFor(500, 234_000); verify { main.seekTo(1, 0) } }
    @Test fun `with automix off and crossfade at four seconds the blend is at the end, as before`() { withBeats(); crossfader.windowMs = 4_000; playTo(230_000); verify { tail.setMediaItem(a, 236_000) }; blendFor(500, 236_000); verify { main.seekTo(1, 0) } }
    @Test fun `pausing mid-blend leaves no attenuation or stretch behind`() { midBlend(); crossfader.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST); assertNothingLeftBehind() }
    @Test fun `seeking mid-blend leaves no attenuation or stretch behind`() { midBlend(); val p = Player.PositionInfo(null, 1, c, null, 1, 30_000, 30_000, -1, -1); crossfader.onPositionDiscontinuity(p, p, Player.DISCONTINUITY_REASON_SEEK); assertNothingLeftBehind() }
    @Test fun `skipping mid-blend leaves no attenuation or stretch behind`() { midBlend(); crossfader.onMediaItemTransition(c, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK); assertNothingLeftBehind() }
    @Test fun `an interruption mid-blend leaves no attenuation or stretch behind`() { midBlend(); crossfader.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS); assertNothingLeftBehind() }
    @Test fun `turning automix off mid-blend leaves no attenuation or stretch behind`() { midBlend(); crossfader.automix = false; assertNothingLeftBehind() }
    @Test fun `a blend that runs to its end leaves the next song at full volume`() { midBlend(); tailPosition = plan.fadeAtMs + plan.windowMs; scope.advanceTimeBy(100); scope.runCurrent(); assertNothingLeftBehind() }
    @Test fun `when the next song runs ahead of the beat the outgoing one is hurried, a little`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); blendFor(100, plan.fadeAtMs); val base = 126f / 124f; position = 1_480 + (60_000 / 126.0 * 0.1).toLong(); tailPosition = plan.fadeAtMs; scope.advanceTimeBy(400); scope.runCurrent(); val s = tailParameters.last().speed; assertTrue("speed $s", s > base && s <= base * 1.03f) }
    @Test fun `a queue edit before the blend drops the prepared tail so the next plan follows the new queue`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); crossfader.onTimelineChanged(mockk<Timeline>(relaxed = true), Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED); verify { tail.stop() }; assertEquals(1f, mainVolumes.last()) }
    @Test fun `a same incoming item user seek cancels after the internal seek`() { midBlend(); val p = Player.PositionInfo(null, 1, b, null, 1, 30_000, 30_000, -1, -1); crossfader.onPositionDiscontinuity(p, p, Player.DISCONTINUITY_REASON_SEEK); assertNothingLeftBehind() }
    @Test fun `a queue edit during the blend cancels it`() { midBlend(); crossfader.onTimelineChanged(mockk<Timeline>(relaxed = true), Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED); assertNothingLeftBehind() }
    @Test fun `a playback speed or pitch change cancels the blend`() { midBlend(); crossfader.onPlaybackParametersChanged(PlaybackParameters(1.2f, 0.9f)); assertNothingLeftBehind() }
    @Test fun `an incoming song still buffering leaves the outgoing source audible`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); every { main.playbackState } returns Player.STATE_BUFFERING; val tv = mutableListOf<Float>(); every { tail.volume = capture(tv) } just runs; blendFor(2_000, plan.fadeAtMs); tailPosition = plan.fadeAtMs + plan.windowMs / 2; scope.advanceTimeBy(100); scope.runCurrent(); assertEquals(1f, tv.last()); assertEquals(0f, mainVolumes.last()) }
    @Test fun `equal tempos still correct phase drift`() { withBeats(); beats["b"] = beats.getValue("b").copy(intro = beats.getValue("b").intro!!.copy(grid = BeatGrid(124.0, 1_480, 0.8f))); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); blendFor(100, plan.fadeAtMs); position = 1_528; tailPosition = plan.fadeAtMs; scope.advanceTimeBy(400); scope.runCurrent(); assertTrue(tailParameters.last().speed > 1f) }
    @Test fun `advancing transports align after incoming preparation before it becomes audible`() { withBeats(); advanceTransport = true; incomingDelayMs = 600; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val e = mutableListOf<Double>(); captureBeatPhaseErrors(e); blendFor(2_000, plan.fadeAtMs); assertTrue("an audible beat blend occurred", e.isNotEmpty()); assertTrue("first audible phase error was ${e.first()} beats", e.first() < 0.06) }
    @Test fun `repeat seek buffering is compensated before a real advancing beat overlap`() { equalTempoBeats(); advanceTransport = true; incomingDelayMs = 600; alignmentSeekDelayMs = 120; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val e = mutableListOf<Double>(); captureBeatPhaseErrors(e); blendFor(8_000, plan.fadeAtMs); assertTrue("delayed alignment seeks must still permit a measured beat overlap", e.isNotEmpty()); assertTrue("audible phase error was ${e.maxOrNull()} beats", e.all { it < 0.06 }); assertTrue(blends.filterNotNull().first().incomingStartMs <= AutomixPlanner.MAX_INTRO_SKIP_MS) }
    @Test fun `variable repeat seek preparation still aligns the advancing clocks`() { equalTempoBeats(); advanceTransport = true; incomingDelayMs = 600; alignmentSeekDelays += listOf(160L, 260L, 120L); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val e = mutableListOf<Double>(); captureBeatPhaseErrors(e); blendFor(10_000, plan.fadeAtMs); assertTrue("variable preparation must produce a measured beat overlap", e.isNotEmpty()); assertTrue("audible phase error was ${e.maxOrNull()}", e.all { it < 0.06 }); assertTrue(blends.filterNotNull().all { it.incomingStartMs <= AutomixPlanner.MAX_INTRO_SKIP_MS }) }
    @Test fun `outgoing buffering at the boundary cannot publish a beat claim or retain attenuation`() { equalTempoBeats(); advanceTransport = true; incomingDelayMs = 600; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val nb = plan.fadeAtMs + beats.getValue("a").outro!!.grid!!.barMs.toLong(); every { tail.playbackState } answers { if (tail.currentPosition >= nb) Player.STATE_BUFFERING else Player.STATE_READY }; every { tail.isPlaying } answers { tail.currentPosition < nb }; blendFor(2_500, plan.fadeAtMs); assertTrue("buffering outgoing transport must not advertise alignment", blends.none { it?.onBeat == true }); assertEquals(1f, mainVolumes.last(), 0f) }
    @Test fun `ready overlap begins with a fresh envelope and plays its advertised whole bars`() {
        equalTempoBeats(); advanceTransport = true; incomingDelayMs = 600; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000)
        val aud = mutableListOf<Triple<Long, Float, Long>>(); every { main.volume = capture(mainVolumes) } answers { if (currentItem == b && firstArg<Float>() > 0f) aud += Triple(scope.testScheduler.currentTime, firstArg(), tail.currentPosition) }
        blendFor(20_000, plan.fadeAtMs); val actual = blends.filterNotNull().first(); assertTrue("first incoming gain ${aud.first().second}", aud.first().second < 0.02f)
        val g = checkNotNull(actual.outgoingGrid); val barOff = (actual.fadeAtMs - g.downbeatMs) % g.barMs
        assertTrue("fade begins on an outgoing downbeat", minOf(barOff, g.barMs - barOff) < 2); assertTrue("first audible frame follows that downbeat", abs(aud.first().third - actual.fadeAtMs) <= 35)
        assertTrue("advertised window still fits at actual fade start", actual.fadeAtMs + actual.windowMs <= 239_000); assertTrue("full audible window", aud.first { it.second >= 1f }.first - aud.first().first >= actual.windowMs - 60)
    }
    @Test fun `long incoming preparation starts softly without skipping ten seconds of its intro`() {
        equalTempoBeats(); advanceTransport = true; incomingDelayMs = 10_000; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000)
        val aud = mutableListOf<Pair<Float, Long>>(); every { main.volume = capture(mainVolumes) } answers { if (currentItem == b && firstArg<Float>() > 0f) aud += firstArg<Float>() to main.currentPosition }
        blendFor(11_000, plan.fadeAtMs); assertTrue("first incoming gain ${aud.first().first}", aud.first().first < 0.02f)
        assertTrue("incoming intro remains within allowed skip", aud.first().second <= AutomixPlanner.MAX_INTRO_SKIP_MS); blends.filterNotNull().forEach { assertTrue(it.fadeAtMs + it.windowMs <= 239_000) }
    }
    @Test fun `preparation beyond the old fade window never advertises an expired beat blend`() { equalTempoBeats(); advanceTransport = true; incomingDelayMs = plan.windowMs + 1_000; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); blendFor(incomingDelayMs + 500, plan.fadeAtMs); assertTrue("expired planned bars cannot be advertised", blends.filterNotNull().isEmpty()) }
    @Test fun `plain crossfade does not charge preparation time to its envelope`() { advanceTransport = true; incomingDelayMs = 1_500; crossfader.windowMs = 4_000; playTo(230_000); val aud = mutableListOf<Float>(); every { main.volume = capture(mainVolumes) } answers { if (currentItem == b && firstArg<Float>() > 0f) aud += firstArg<Float>() }; blendFor(2_000, 236_000); assertTrue("first incoming gain ${aud.first()}", aud.first() < 0.02f) }
    @Test fun `a rebuffered incoming transport is aligned or loses its beat claim before becoming audible`() {
        equalTempoBeats(); advanceTransport = true; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); blendFor(2_500, plan.fadeAtMs); assertTrue(blends.last()!!.onBeat)
        position = main.currentPosition; mainReadyAt = scope.testScheduler.currentTime + 200; mainAnchorAt = mainReadyAt; val res = mutableListOf<Pair<Float, Boolean>>()
        every { main.volume = capture(mainVolumes) } answers { if (firstArg<Float>() > 0f) { val c = blends.lastOrNull(); val d = if (c == null) 0.0 else abs(c.outgoingGrid!!.beatPhase(tail.currentPosition.toDouble()) - c.incomingGrid!!.beatPhase(main.currentPosition.toDouble())); res += firstArg<Float>() to (c == null || minOf(d, 1 - d) < 0.06) } }
        scope.advanceTimeBy(350); scope.runCurrent(); assertTrue("resumed overlap occurred", res.isNotEmpty()); assertTrue("first resumed frame cannot claim a mismatched beat", res.first().second); assertTrue("resumed envelope begins softly", res.first().first < 0.02f)
    }
    @Test fun `incompatible tempos never claim phase locked transport`() {
        withBeats(); beats["a"] = beats.getValue("a").copy(outro = beats.getValue("a").outro!!.copy(grid = BeatGrid(140.0, 210_321, 0.8f))); beats["b"] = beats.getValue("b").copy(intro = beats.getValue("b").intro!!.copy(grid = BeatGrid(100.0, 1_480, 0.8f)))
        advanceTransport = true; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val e = mutableListOf<Double>()
        every { main.volume = capture(mainVolumes) } answers { val c = blends.lastOrNull(); if (currentItem == b && firstArg<Float>() > 0f && c != null) { val d = abs(c.outgoingGrid!!.beatPhase(tail.currentPosition.toDouble()) - c.incomingGrid!!.beatPhase(main.currentPosition.toDouble())); e += minOf(d, 1 - d) } }
        blendFor(3_000, plan.fadeAtMs); assertTrue("an advertised transport must stay phase aligned: ${e.maxOrNull()}", e.all { it < 0.06 }); assertTrue("incompatible beat phases must use ordinary crossfade", blends.filterNotNull().isEmpty())
    }
    @Test fun `late transport message aligns the duplicate tail before handover`() { withBeats(); advanceTransport = true; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); position = plan.fadeAtMs + 180; mainAnchorAt = scope.testScheduler.currentTime; tailPosition = plan.fadeAtMs; target.captured.handleMessage(0, null); scope.advanceTimeBy(60); scope.runCurrent(); assertTrue("duplicate source positions must agree during handover", abs(main.currentPosition - tail.currentPosition) <= 30) }
    @Test fun `even a seek to the same incoming position is user owned after internal callback`() { midBlend(); val h = Player.PositionInfo(null, 1, b, null, 1, plan.incomingStartMs, plan.incomingStartMs, -1, -1); crossfader.onPositionDiscontinuity(h, h, Player.DISCONTINUITY_REASON_SEEK); assertNothingLeftBehind() }
    @Test fun `release stops the watcher before releasing its player`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); crossfader.release(); val v = mainVolumes.size; scope.advanceTimeBy(1_000); scope.runCurrent(); assertEquals(v, mainVolumes.size) }
    @Test fun `buffering during an audible blend restores its outgoing source`() { midBlend(); val tv = mutableListOf<Float>(); every { tail.volume = capture(tv) } just runs; every { main.playbackState } returns Player.STATE_BUFFERING; scope.advanceTimeBy(100); scope.runCurrent(); assertEquals(1f, tv.last()); assertEquals(0f, mainVolumes.last()) }
    @Test fun `a sleep fade scales both sides of a blend and cancelling keeps the fade`() {
        val sleep = SleepGain(); crossfader = Crossfader(main, tail, scope, trackOf = { tracks[it.mediaId] }, beatsOf = { beats[it] }, now = { scope.testScheduler.currentTime }, sleepGain = sleep) {}
        val tv = mutableListOf<Float>(); every { tail.volume = capture(tv) } just runs; midBlend(); val mb = mainVolumes.last(); val tb = tv.last(); assertTrue("both songs are audible mid-blend", mb > 0f && tb > 0f)
        sleep.set(0.5f); assertEquals("the outgoing side is halved", mb / 2f, mainVolumes.last(), 0.01f); assertEquals("the incoming side is halved", tb / 2f, tv.last(), 0.01f)
        crossfader.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST); assertEquals("cancelling restores the sleep-adjusted volume, not full volume", 0.5f, mainVolumes.last(), 0.01f)
        verify { tail.stop() }; sleep.reset(); assertEquals(1f, mainVolumes.last(), 0f)
    }
    @Test fun `a cancelled scheduled callback cannot restart a transition`() { withBeats(); crossfader.automix = true; playTo(plan.fadeAtMs - 5_000); val stale = target.captured; crossfader.stop(); stale.handleMessage(0, null); scope.advanceTimeBy(500); scope.runCurrent(); verify(exactly = 0) { tail.play() }; verify(exactly = 0) { main.seekTo(any<Int>(), any<Long>()) } }
    @Test fun `shuffle and repeat changes cancel a transition`() { midBlend(); crossfader.onShuffleModeEnabledChanged(true); assertNothingLeftBehind() }
    @Test fun `an incoming audio track startup stall never enters beat blend early`() {
        equalTempoBeats(); advanceTransport = true; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000)
        every { tail.play() } answers { tailAnchorAt = scope.testScheduler.currentTime + 78L }
        every { tail.currentPosition } answers { tailPosition + ((scope.testScheduler.currentTime - tailAnchorAt).coerceAtLeast(0) * tailSpeed).toLong() }
        every { main.currentPosition } answers { position + (scope.testScheduler.currentTime - mainAnchorAt - if (currentItem == b) 100L else 0L).coerceAtLeast(0) }
        val e = mutableListOf<Double>(); captureBeatPhaseErrors(e); blendFor(8_000, plan.fadeAtMs)
        assertTrue("an audible beat blend occurred after warmup", e.isNotEmpty()); assertTrue("audible phase error was ${e.maxOrNull()} beats", e.all { it < 0.06 })
    }
    @Test fun `an alignment seek uses the current incoming item and compensates startup stall`() {
        equalTempoBeats(); advanceTransport = true; incomingDelayMs = 60L; alignmentSeekDelayMs = 60L; crossfader.automix = true; playTo(plan.fadeAtMs - 5_000)
        every { main.currentPosition } answers { position + (scope.testScheduler.currentTime - mainAnchorAt - if (currentItem == b) 140L else 0L).coerceAtLeast(0) }
        val e = mutableListOf<Double>(); captureBeatPhaseErrors(e); blendFor(8_000, plan.fadeAtMs)
        assertTrue("an audible beat blend occurred after alignment seek", e.isNotEmpty()); assertTrue("audible phase error was ${e.maxOrNull()} beats", e.all { it < 0.06 })
    }
}

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Media3PlayerPortTest {
    private val player = mockk<ExoPlayer>(relaxed = true)
    private val port = Media3PlayerPort(player)
    private val loader = Executors.newSingleThreadExecutor()
    private val entries = (1..2).map { QueueEntry(it.toLong(), t(it)) }
    @After fun closeLoader() { loader.shutdownNow() }
    private fun assertLoaderSees(expected: List<QueueEntry>) { for (e in expected) assertEquals(e.track, loader.submit<Track?> { port.track(e.track.id) }.get(5, TimeUnit.SECONDS)) }
    private fun observeReads(entries: List<QueueEntry>, onRead: () -> Unit): List<QueueEntry> = object : AbstractList<QueueEntry>() {
        override val size: Int get() = entries.size
        override fun get(index: Int): QueueEntry { onRead(); return entries[index] }
    }
    @Test fun `shuffle never hides a queued track from a concurrent loader`() { port.setQueue(entries, 0, false); every { player.currentMediaItemIndex } returns 0; every { player.mediaItemCount } returns 2; var lookups = 0; val r = observeReads(entries.reversed()) { assertLoaderSees(entries); lookups++ }; port.reorder(r, 1); assertTrue("Lookup must overlap reorder", lookups > 0); assertLoaderSees(entries) }
    @Test fun `queue replacement publishes complete track membership atomically`() { port.setQueue(entries, 0, false); val rep = entries.map { it.copy(track = it.track.copy(title = "Updated")) }; var reads = 0; val obs = observeReads(rep) { if (reads < rep.size) assertLoaderSees(entries) else assertLoaderSees(rep); reads++ }; port.setQueue(obs, 0, false); assertTrue("Lookup must overlap replacement", reads >= rep.size); assertLoaderSees(rep) }
    @Test fun `inserted tracks are known before the player can load them`() { port.setQueue(entries, 0, false); val added = listOf(QueueEntry(3, t(3))); every { player.addMediaItems(any(), any<List<MediaItem>>()) } answers { assertLoaderSees(entries + added) }; port.insert(1, added); verify { player.addMediaItems(1, match<List<MediaItem>> { items -> items.map { it.mediaId } == listOf("3") }) }; assertLoaderSees(entries + added) }
    @Test fun `the sleep fade is written to the player's volume and clamped`() { port.setSleepGain(0.25f); verify { player.volume = 0.25f }; port.setSleepGain(4f); verify { player.volume = 1f }; port.setSleepGain(-1f); verify { player.volume = 0f } }
    @Test fun `items carry the title, artist and cover the notification and lock screen show`() {
        val cover = QueueEntry(7, testTrack("t7", "Song 7", "Artist 7", "Album 7", 1_000, Artwork(listOf(0), "https://i.example.org/cover.jpg")))
        port.setQueue(listOf(cover) + entries.take(1), 0, false)
        verify { player.setMediaItems(match<List<MediaItem>> { items -> val f = items[0].mediaMetadata; f.title == "Song 7" && f.artist == "Artist 7" && f.albumTitle == "Album 7" && f.artworkUri.toString() == "https://i.example.org/cover.jpg" && items[1].mediaMetadata.artworkUri == null }, 0, 0L) }
    }
}

/** The real service, ExoPlayer and media session on Robolectric; streams never resolve, so nothing plays or touches the network. Media item metadata is covered by [Media3PlayerPortTest]. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = PlaybackServiceTest.TestApp::class)
class PlaybackServiceTest {
    @OptIn(UnstableApi::class)
    class TestApp : Application(), PlaybackDependencies {
        var saved: SavedQueue? = null
        val saves = mutableListOf<SavedQueue>()
        override val streamResolver = object : StreamResolver { override val id = "offline"; override suspend fun resolve(track: Track): ResolvedStream = throw IOException("No streams in tests") }
        override val downloadCache: Cache by lazy { SimpleCache(createTempDirectory().toFile(), NoOpCacheEvictor(), StandaloneDatabaseProvider(this)) }
        override val playbackSettings = MutableStateFlow(SitaraSettings())
        var sponsorBlockSource: SponsorBlockSource? = null
        override val sponsorBlock: SponsorBlockSource? get() = sponsorBlockSource
        val trims = MutableStateFlow(mapOf<String, Int>())
        override fun onListened(listen: Listen) = Unit
        override fun onPlayStarted(track: Track) = Unit
        override fun songGainDb(trackId: String) = trims.map { it[trackId] ?: 0 }
        val liked = MutableStateFlow(setOf<String>())
        override fun isLiked(trackId: String) = liked.map { trackId in it }
        override fun setLiked(track: Track, liked: Boolean) { this.liked.value = if (liked) this.liked.value + track.id else this.liked.value - track.id }
        override suspend fun savedQueue() = saved
        override fun saveQueue(queue: SavedQueue) { saves += queue }
        var likedTracks = emptyList<Track>()
        override val libraryContent = object : LibraryContent {
            override suspend fun recentlyPlayed() = emptyList<Track>()
            override suspend fun likedSongs() = likedTracks
            override suspend fun downloadedSongs() = emptyList<Track>()
            override suspend fun playlists() = emptyList<PlaylistSummary>()
            override suspend fun playlistSongs(id: Long) = emptyList<Track>()
            override suspend fun savedAlbums() = emptyList<Album>()
            override suspend fun savedArtists() = emptyList<Artist>()
            override suspend fun albumSongs(id: String): List<Track> = throw IOException("offline")
            override suspend fun artistSongs(id: String): List<Track> = throw IOException("offline")
            override suspend fun searchSongs(query: String): List<Track> = throw IOException("offline")
        }
    }
    private val songs = (1..3).map { testTrack("id$it", "Song $it", "Artist $it", durationMs = 200_000, artwork = Artwork(listOf(0), "https://i.example.org/$it.jpg")) }
    private fun car() = MediaSession.ControllerInfo.createTestOnlyControllerInfo("com.google.android.projection.gearhead", 0, 10_456, MediaLibraryInfo.VERSION_INT, 0, false, Bundle.EMPTY, true)
    private fun idleUntil(advanceMs: Long = 0, done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < deadline) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(advanceMs)); Thread.sleep(10) }
        assertTrue("timed out", done())
    }
    private fun installSystemEqualiser(app: Application) { shadowOf(app.packageManager).addResolveInfoForIntent(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.example.equaliser"; name = "Panel" } }) }
    private inline fun withService(setup: (TestApp) -> Unit = {}, idle: Boolean = true, block: (TestApp, PlaybackService) -> Unit): TestApp {
        val app = RuntimeEnvironment.getApplication() as TestApp; setup(app); val controller = Robolectric.buildService(PlaybackService::class.java).create()
        if (idle) shadowOf(Looper.getMainLooper()).idle()
        try { block(app, controller.get()) } finally { controller.destroy() }
        return app
    }
    @Test fun `a new service puts the saved queue back paused and saves it when it ends`() {
        val app = withService({ it.saved = SavedQueue(songs, 1, 30_000, RepeatMode.ALL) }) { a, _ ->
            val e = checkNotNull(PlaybackEngineRegistry.engine.value); val q = e.state.value.queue
            assertEquals(songs, q.items); assertEquals(songs[1], q.current); assertEquals(RepeatMode.ALL, q.repeatMode); assertFalse(e.state.value.isPlaying); assertEquals("restored at the saved position", a.saved, e.savedQueue())
        }
        assertEquals(app.saved, app.saves.last())
    }
    @Test fun `normalisation, skip silence, crossfade and automix follow the settings while the service runs`() {
        withService({ it.playbackSettings.value = SitaraSettings(crossfadeSeconds = 6, normalisation = false, targetLufs = -16f, skipSilence = true, automix = true) }) { app, s ->
            assertEquals(6_000L, s.crossfader.windowMs); assertTrue("automix plans the blends", s.crossfader.automix); assertFalse(s.leveller.enabled); assertEquals(-16f, s.leveller.targetLufs, 0f)
            assertTrue("silence skipping is in the audio chain", s.player.skipSilenceEnabled); assertTrue("and in the crossfade tail's", s.tail.skipSilenceEnabled)
            app.playbackSettings.value = SitaraSettings(); shadowOf(Looper.getMainLooper()).idle()
            assertEquals("crossfade off by default", 0L, s.crossfader.windowMs); assertFalse("automix off by default", s.crossfader.automix)
            assertTrue("normalisation on by default", s.leveller.enabled); assertFalse("skip silence off by default", s.player.skipSilenceEnabled); assertFalse(s.tail.skipSilenceEnabled)
        }
    }
    @Test fun `the equaliser in both players follows the settings while the service runs`() {
        val rock = EqualiserSettings().withPreset(EqualiserPreset.ROCK)
        withService({ it.playbackSettings.value = SitaraSettings(equaliser = rock) }) { app, s ->
            assertEquals(rock, s.equaliser.settings); assertEquals(rock, s.tailEqualiser.settings)
            val custom = rock.withBand(0, -3); app.playbackSettings.value = SitaraSettings(equaliser = custom); shadowOf(Looper.getMainLooper()).idle()
            assertEquals(custom, s.equaliser.settings); assertEquals(custom, s.tailEqualiser.settings)
        }
    }
    @Test fun `the notification's like, shuffle and repeat buttons show their state and change it`() {
        withService({ it.saved = SavedQueue(songs, 1, 0, RepeatMode.OFF); it.liked.value = setOf("id2") }) { app, s ->
            fun icons() = checkNotNull(s.session).mediaButtonPreferences.map { it.icon }
            assertEquals(listOf(CommandButton.ICON_HEART_FILLED, CommandButton.ICON_SHUFFLE_OFF, CommandButton.ICON_REPEAT_OFF), icons())
            assertTrue(s.onSessionAction(SessionActions.LIKE)); assertTrue(s.onSessionAction(SessionActions.SHUFFLE)); assertTrue(s.onSessionAction(SessionActions.REPEAT)); shadowOf(Looper.getMainLooper()).idle()
            assertEquals("the heart unlikes the song that plays", emptySet<String>(), app.liked.value)
            val q = checkNotNull(PlaybackEngineRegistry.engine.value).state.value.queue; assertTrue(q.shuffled); assertEquals(RepeatMode.ALL, q.repeatMode)
            assertEquals(listOf(CommandButton.ICON_HEART_UNFILLED, CommandButton.ICON_SHUFFLE_ON, CommandButton.ICON_REPEAT_ALL), icons())
            s.onSessionAction(SessionActions.REPEAT); shadowOf(Looper.getMainLooper()).idle(); assertEquals(CommandButton.ICON_REPEAT_ONE, icons().last()); assertFalse("no other commands", s.onSessionAction("com.example.ERASE"))
        }
    }
    @Test fun `with nothing queued the heart does nothing`() { withService { app, s -> assertFalse(s.onSessionAction(SessionActions.LIKE)); assertEquals(emptySet<String>(), app.liked.value) } }
    @Test fun `the car may browse, pick songs, like and shuffle, but the queue is still the app's`() {
        withService { _, s ->
            val r = s.callback.onConnect(checkNotNull(s.session), car()); assertTrue(r.isAccepted)
            assertTrue(r.availableSessionCommands.contains(SessionCommand.COMMAND_CODE_LIBRARY_GET_CHILDREN)); assertTrue(r.availableSessionCommands.contains(SessionCommand.COMMAND_CODE_LIBRARY_SEARCH))
            assertTrue(r.availableSessionCommands.contains(SessionCommand(SessionActions.LIKE, Bundle.EMPTY))); assertTrue(r.availableSessionCommands.contains(SessionCommand(SessionActions.SHUFFLE, Bundle.EMPTY)))
            assertTrue(r.availablePlayerCommands.contains(Player.COMMAND_SET_MEDIA_ITEM)); assertTrue(r.availablePlayerCommands.contains(Player.COMMAND_PLAY_PAUSE)); assertFalse(r.availablePlayerCommands.contains(Player.COMMAND_CHANGE_MEDIA_ITEMS))
        }
    }
    @Test fun `the car lists liked songs as playable items with their artist and cover`() {
        withService({ it.likedTracks = songs }) { _, s ->
            val sess = checkNotNull(s.session); val f = s.callback.onGetChildren(sess, car(), BrowseId.Liked.mediaId, 0, 2, null); idleUntil { f.isDone }
            val items = checkNotNull(f.get().value); assertEquals("the first page", listOf(BrowseId.Song(BrowseId.Liked, "id1").mediaId, BrowseId.Song(BrowseId.Liked, "id2").mediaId), items.map { it.mediaId })
            val m = items[0].mediaMetadata; assertEquals("Song 1", m.title.toString()); assertEquals("Artist 1", m.artist.toString()); assertEquals("https://i.example.org/1.jpg", m.artworkUri.toString()); assertEquals(true, m.isPlayable); assertEquals(false, m.isBrowsable)
            val unk = s.callback.onGetChildren(sess, car(), "nowhere", 0, 10, null); idleUntil { unk.isDone }; assertEquals(SessionError.ERROR_BAD_VALUE, unk.get().resultCode)
        }
    }
    @Test fun `the car lays out playlists, albums and artists as a grid and songs as a list`() {
        withService { _, s ->
            val sess = checkNotNull(s.session); assertEquals(MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, checkNotNull(s.callback.onGetLibraryRoot(sess, car(), null).get().params).extras.getInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE))
            val lib = s.callback.onGetChildren(sess, car(), BrowseId.Library.mediaId, 0, 10, null); idleUntil { lib.isDone }
            checkNotNull(lib.get().value).forEach { assertEquals(it.mediaId, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM, it.mediaMetadata.extras?.getInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE)) }
            val tabs = s.callback.onGetChildren(sess, car(), BrowseId.Root.mediaId, 0, 10, null); idleUntil { tabs.isDone }
            assertEquals(MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, checkNotNull(tabs.get().value).first { it.mediaId == BrowseId.Liked.mediaId }.mediaMetadata.extras?.getInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE))
        }
    }
    @Test fun `a song that could not be played tells the car and the lock screen so in words, and they can still try again or skip`() {
        withService({ it.saved = SavedQueue(songs, 0, 0, RepeatMode.OFF) }) { _, s ->
            val shown = checkNotNull(s.session).player; checkNotNull(PlaybackEngineRegistry.engine.value).togglePlay(); idleUntil(100) { shown.playerError != null }
            assertEquals("Couldn’t play this song. Try again, skip it, or play a download.", shown.playerError?.message); assertEquals(s.player.playerError?.errorCode, shown.playerError?.errorCode)
            assertTrue(shown.isCommandAvailable(Player.COMMAND_PLAY_PAUSE)); assertTrue(shown.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
        }
    }
    @Test fun `a song picked in the car plays its list from that song`() {
        withService({ it.likedTracks = songs }) { _, s ->
            val picked = MediaItem.Builder().setMediaId(BrowseId.Song(BrowseId.Liked, "id2").mediaId).build()
            val f = s.callback.onSetMediaItems(checkNotNull(s.session), car(), mutableListOf(picked), C.INDEX_UNSET, C.TIME_UNSET); idleUntil { f.isDone }
            val q = checkNotNull(PlaybackEngineRegistry.engine.value).state.value.queue; assertEquals(songs, q.items); assertEquals(songs[1], q.current)
            val back = f.get(); assertEquals("the session is handed the engine's own playlist", q.entries.map { it.uid.toString() }, back.mediaItems.map { it.mediaId }); assertEquals(1, back.startIndex)
        }
    }
    @Test fun `with the device's equaliser chosen, the built-in one stays flat and both players share its audio session`() {
        val rock = EqualiserSettings(useSystem = true).withPreset(EqualiserPreset.ROCK)
        withService({ installSystemEqualiser(it); it.playbackSettings.value = SitaraSettings(equaliser = rock) }, idle = false) { app, s ->
            idleUntil { s.player.audioSessionId != 0 && s.tail.audioSessionId == s.player.audioSessionId }
            assertTrue(s.equaliser.settings.isFlat); assertTrue(s.tailEqualiser.settings.isFlat); assertEquals(s.player.audioSessionId, PlaybackEngineRegistry.audioSessionId)
            app.playbackSettings.value = SitaraSettings(equaliser = rock.copy(useSystem = false)); shadowOf(Looper.getMainLooper()).idle(); assertEquals("switching back hands the sound to the built-in one", rock.copy(useSystem = false), s.equaliser.settings)
        }
        assertEquals(0, PlaybackEngineRegistry.audioSessionId)
    }
    @Test fun `without a device equaliser the built-in one keeps the sound and no session is announced`() {
        val rock = EqualiserSettings(useSystem = true).withPreset(EqualiserPreset.ROCK)
        val app = withService({ it.playbackSettings.value = SitaraSettings(equaliser = rock) }, idle = false) { _, s -> idleUntil { s.player.audioSessionId != 0 }; assertEquals(rock, s.equaliser.settings); assertNotEquals(0, s.player.audioSessionId) }
        val ann = shadowOf(app).broadcastIntents.map { it.action }; assertFalse(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION in ann); assertFalse(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION in ann)
    }
    @Test fun `the current song's trim is applied and follows changes to it`() {
        withService({ it.saved = SavedQueue(songs, 1, 0, RepeatMode.OFF); it.trims.value = mapOf("id2" to -4, "id3" to 5) }) { app, s ->
            assertEquals(-4, s.equaliser.trimDb); app.trims.value = mapOf("id2" to 2); shadowOf(Looper.getMainLooper()).idle(); assertEquals(2, s.equaliser.trimDb)
            checkNotNull(PlaybackEngineRegistry.engine.value).next(); shadowOf(Looper.getMainLooper()).idle(); assertEquals("the next song has no trim", 0, s.equaliser.trimDb)
        }
    }
    @Test fun `detectAudioHardwareRoute prioritizes USB DAC, wired, bluetooth, then speaker`() {
        fun ctx(vararg types: Int): Context { val am = mockk<AudioManager> { every { getDevices(AudioManager.GET_DEVICES_OUTPUTS) } returns types.map { t -> mockk<AudioDeviceInfo> { every { type } returns t } }.toTypedArray() }; return mockk { every { getSystemService(AudioManager::class.java) } returns am } }
        assertEquals(AudioOutputRoute.USB_DAC, detectAudioHardwareRoute(ctx(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_USB_DEVICE)).first)
        assertEquals(AudioOutputRoute.WIRED_HEADPHONES, detectAudioHardwareRoute(ctx(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_WIRED_HEADPHONES)).first)
        assertEquals(AudioOutputRoute.BLUETOOTH_AAC, detectAudioHardwareRoute(ctx(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)).first)
        assertEquals(AudioOutputRoute.SPEAKER, detectAudioHardwareRoute(ctx(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)).first)
    }
    @Test fun `sponsorBlock segments load for current track and clear when disabled`() {
        val exp = listOf(SponsorSegment(5_000L, 12_000L, SponsorCategory.SPONSOR))
        withService({ it.saved = SavedQueue(songs, 0, 0, RepeatMode.OFF); it.sponsorBlockSource = SponsorBlockSource { id -> if (id == "id1") exp else emptyList() }; it.playbackSettings.value = SitaraSettings(sponsorBlockEnabled = true) }, idle = false) { app, _ ->
            val e = checkNotNull(PlaybackEngineRegistry.engine.value); idleUntil { e.sponsorSegments.value == exp }
            app.playbackSettings.value = SitaraSettings(sponsorBlockEnabled = false); idleUntil { e.sponsorSegments.value.isEmpty() }
        }
    }
}

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StreamUriResolverTest {
    private val tracks = (1..2).map(::t)
    private fun resolver(load: suspend (Track) -> ResolvedStream) = StreamUriResolver(object : StreamResolver { override val id = "controlled"; override suspend fun resolve(track: Track) = load(track) }, trackFor = { id -> tracks.find { it.id == id } })
    private fun spec(id: String) = DataSpec.Builder().setUri(StreamUriResolver.uriFor(id)).setPosition(128).setLength(256).build()
    private fun stream(id: String) = ResolvedStream("https://example.com/$id", "audio/mpeg", 128)
    @Test fun `overlapping resolutions finishing out of order keep their own request`() {
        val started = CountDownLatch(1); val slowStream = CompletableDeferred<ResolvedStream>()
        val r = resolver { track -> if (track.id == "t1") { started.countDown(); slowStream.await() } else stream("t2") }
        val loader = Executors.newSingleThreadExecutor()
        try {
            val slow = loader.submit<DataSpec> { r.resolveDataSpec(spec("t1")) }; assertTrue(started.await(5, TimeUnit.SECONDS))
            val fast = r.resolveDataSpec(spec("t2")); assertEquals("https://example.com/t2", fast.uri.toString()); assertEquals(128L, fast.position); assertEquals(256L, fast.length); assertFalse(slow.isDone)
            slowStream.complete(stream("t1")); val late = slow.get(5, TimeUnit.SECONDS); assertEquals("https://example.com/t1", late.uri.toString()); assertEquals(128L, late.position); assertEquals(256L, late.length); assertEquals("https://example.com/t2", fast.uri.toString())
        } finally { slowStream.cancel(); loader.shutdownNow() }
    }
    @Test fun `loader interruption is reported as cancellation and a later request still resolves`() {
        val started = CountDownLatch(1); val res = CompletableFuture<Pair<Throwable?, Boolean>>()
        val r = resolver { track -> if (track.id == "t1") { started.countDown(); awaitCancellation() } else stream("t2") }
        val loader = Thread { res.complete(runCatching { r.resolveDataSpec(spec("t1")) }.exceptionOrNull() to Thread.currentThread().isInterrupted) }.apply { start() }
        try {
            assertTrue(started.await(5, TimeUnit.SECONDS)); loader.interrupt(); val (failure, intr) = res.get(5, TimeUnit.SECONDS)
            assertTrue("Loader cancellation must be an InterruptedIOException", failure is InterruptedIOException); assertTrue(failure?.cause is InterruptedException)
            assertTrue("Loader interrupt status must be preserved", intr); assertEquals("https://example.com/t2", r.resolveDataSpec(spec("t2")).uri.toString())
        } finally { loader.interrupt(); loader.join(5_000) }
    }
    @Test fun `a song on the phone plays from its content uri without a lookup`() {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/primary%3AMusic%2F01%20Song.mp3"; val local = testTrack(localTrackId(uri), "Song")
        val r = StreamUriResolver(object : StreamResolver { override val id = "never"; override suspend fun resolve(track: Track): ResolvedStream = error("a song on the phone needs no lookup") }, trackFor = { id -> local.takeIf { it.id == id } })
        val resolved = r.resolveDataSpec(spec(local.id)); assertEquals(uri, resolved.uri.toString()); assertEquals(128L, resolved.position); assertEquals(256L, resolved.length)
    }
    @Test fun `a song on the phone that is not in the queue is refused`() { assertThrows(IOException::class.java) { resolver { stream(it.id) }.resolveDataSpec(spec(localTrackId("content://media/external/audio/media/9"))) } }
    @Test fun `coroutine cancellation preserves its cause`() { val c = CancellationException("Request cancelled"); val f = assertThrows(InterruptedIOException::class.java) { resolver { throw c }.resolveDataSpec(spec("t1")) }; assertEquals(c, f.cause) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WholeDownloadTest {
    private val folder: File = Files.createTempDirectory("downloads").toFile()
    private val cache = SimpleCache(folder, NoOpCacheEvictor(), StandaloneDatabaseProvider(RuntimeEnvironment.getApplication()))
    private val song = ByteArray(300_000) { (it * 31 % 256).toByte() }
    @After fun tearDown() { cache.release(); folder.deleteRecursively() }
    private fun store(id: String, bytes: ByteArray, length: Long = C.LENGTH_UNSET.toLong()) { val k = StreamUriResolver.uriFor(id).toString(); CacheWriter(CacheDataSource(cache, ByteArrayDataSource(bytes)), DataSpec.Builder().setUri(k).setKey(k).setLength(length).build(), null, null).cache() }
    @Test fun `a whole download reads back byte for byte`() { store("song1", song); assertArrayEquals(song, readWholeDownload(cache, "song1")) }
    @Test fun `a download cut short gives nothing`() { store("song2", song); val k = StreamUriResolver.uriFor("song2").toString(); cache.getCachedSpans(k).maxBy { it.position }.let(cache::removeSpan); assertNull(readWholeDownload(cache, "song2")) }
    @Test fun `a partly fetched download gives nothing`() { store("song3", song, 100_000); assertNull(readWholeDownload(cache, "song3")) }
    @Test fun `a whole download reads by ranges for the extractor, and a partial one gives no source`() {
        store("song4", song); val s = cachedDownloadSource(cache, "song4")!!; assertEquals(song.size.toLong(), s.size)
        val p = ByteArray(1_000); assertEquals(1_000, s.readAt(150_000, p, 0, 1_000)); assertArrayEquals(song.copyOfRange(150_000, 151_000), p); assertEquals(-1, s.readAt(song.size.toLong(), p, 0, 10))
        store("song5", song, 100_000); assertNull(cachedDownloadSource(cache, "song5"))
    }
    @Test fun `a song never downloaded gives nothing`() { assertNull(readWholeDownload(cache, "missing")) }
}
