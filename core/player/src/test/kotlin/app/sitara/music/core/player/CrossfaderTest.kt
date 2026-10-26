package app.sitara.music.core.player

import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.automix.AutomixPlanner
import app.sitara.music.core.player.automix.Transition
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import io.mockk.verify
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The crossfader's blends over mocked players and virtual time: where it hands over, and that a cancelled blend leaves nothing behind. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CrossfaderTest {
    private val scope = TestScope()
    private val main = mockk<ExoPlayer>(relaxed = true)
    private val tail = mockk<ExoPlayer>(relaxed = true)
    private val a = MediaItem.Builder().setMediaId("a").setUri("sitara://track/a").build()
    private val b = MediaItem.Builder().setMediaId("b").setUri("sitara://track/b").build()
    private val c = MediaItem.Builder().setMediaId("c").setUri("sitara://track/c").build()
    private val tracks = mapOf(
        "a" to Track("a", "Out", "Artist", "First album", 240_000, Artwork(listOf(0))),
        "b" to Track("b", "In", "Artist", "Second album", 200_000, Artwork(listOf(0))),
    )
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

    @Before
    fun setUp() {
        every { main.volume = capture(mainVolumes) } just runs
        every { tail.playbackParameters = capture(tailParameters) } answers {
            if (advanceTransport) {
                tailPosition = tail.currentPosition
                tailAnchorAt = scope.testScheduler.currentTime
                tailSpeed = firstArg<PlaybackParameters>().speed
            }
        }
        every { main.currentPosition } answers { position + if (advanceTransport) (scope.testScheduler.currentTime - mainAnchorAt).coerceAtLeast(0) else 0 }
        every { main.currentMediaItem } answers { currentItem }
        every { main.duration } returns 240_000
        every { main.isPlaying } returns true
        every { main.playbackState } answers { if (scope.testScheduler.currentTime >= mainReadyAt) Player.STATE_READY else Player.STATE_BUFFERING }
        every { main.nextMediaItemIndex } returns 1
        every { main.currentMediaItemIndex } answers { if (currentItem == a) 0 else 1 }
        every { main.getMediaItemAt(1) } returns b
        every { main.repeatMode } returns Player.REPEAT_MODE_OFF
        every { main.pauseAtEndOfMediaItems } returns false
        every { main.playbackParameters } returns PlaybackParameters.DEFAULT
        val message = mockk<PlayerMessage>(relaxed = true)
        every { main.createMessage(capture(target)) } returns message
        every { message.setLooper(any()) } returns message
        every { message.setPosition(any<Int>(), any<Long>()) } returns message
        every { message.setDeleteAfterDelivery(any()) } returns message
        every { message.send() } returns message
        // The main player moves to the next song where it is asked to.
        every { main.seekTo(1, any<Long>()) } answers {
            val changed = currentItem != b
            currentItem = b
            position = secondArg()
            mainReadyAt = scope.testScheduler.currentTime + if (changed) {
                incomingDelayMs
            } else if (alignmentSeekDelays.isNotEmpty()) {
                alignmentSeekDelays.removeAt(0)
            } else {
                alignmentSeekDelayMs
            }
            mainAnchorAt = mainReadyAt
            val info = Player.PositionInfo(null, 1, b, null, 1, position, position, -1, -1)
            crossfader.onPositionDiscontinuity(info, info, Player.DISCONTINUITY_REASON_SEEK)
            if (changed) crossfader.onMediaItemTransition(b, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        }
        every { tail.playbackState } returns Player.STATE_READY
        every { tail.isPlaying } returns true
        every { tail.currentPosition } answers { tailPosition + if (advanceTransport) ((scope.testScheduler.currentTime - tailAnchorAt) * tailSpeed).toLong() else 0 }
        every { tail.play() } answers { tailAnchorAt = scope.testScheduler.currentTime }
        every { tail.seekTo(any<Long>()) } answers { tailPosition = firstArg(); tailAnchorAt = scope.testScheduler.currentTime }
        crossfader = Crossfader(
            main, tail, scope, trackOf = { tracks[it.mediaId] }, beatsOf = { beats[it] }, now = { scope.testScheduler.currentTime },
            onBlend = { blends += it },
        ) {}
    }

    private fun withBeats() {
        beats["a"] = SongBeats("a", outro = RegionBeats(BeatGrid(124.0, 210_321, 0.8f), -10f, 210_000, 239_000))
        beats["b"] = SongBeats("b", intro = RegionBeats(BeatGrid(126.0, 1_480, 0.8f), -12f, 1_450, 30_000))
    }

    private val plan get() = AutomixPlanner.plan(beats["a"], 240_000, beats["b"], 6_000)

    /** Plays up to [atMs] with the watch running, so the tail is armed when it should be. */
    private fun playTo(atMs: Long) {
        position = atMs
        crossfader.onIsPlayingChanged(true)
        scope.runCurrent()
    }

    /** The fade point's message arrives and the blend runs for [ms] of virtual time. */
    private fun blendFor(ms: Long, fadeAtMs: Long) {
        position = fadeAtMs
        mainAnchorAt = scope.testScheduler.currentTime
        tailPosition = fadeAtMs
        target.captured.handleMessage(0, null)
        scope.advanceTimeBy(ms)
        scope.runCurrent()
    }

    @Test
    fun `an automix blend is armed for the planned bar line and the next song starts on its own`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)

        verify { tail.setMediaItem(a, plan.fadeAtMs) }
        blendFor(500, plan.fadeAtMs)

        verify { main.seekTo(1, 1_480) }
        assertEquals(PlaybackParameters(126f / 124f, 1f), tailParameters.last())
        assertTrue(blends.last()!!.onBeat)
    }

    @Test
    fun `automix without beats falls back to a six second crossfade even with crossfade off`() {
        crossfader.automix = true
        playTo(240_000 - 6_000 - 5_000)

        verify { tail.setMediaItem(a, 234_000) }
        blendFor(500, 234_000)
        verify { main.seekTo(1, 0) }
    }

    @Test
    fun `with automix off and crossfade at four seconds the blend is at the end, as before`() {
        withBeats()
        crossfader.windowMs = 4_000
        playTo(230_000)

        verify { tail.setMediaItem(a, 236_000) }
        blendFor(500, 236_000)
        verify { main.seekTo(1, 0) }
    }

    private fun assertNothingLeftBehind() {
        assertEquals(1f, mainVolumes.last())
        assertEquals(PlaybackParameters.DEFAULT, tailParameters.last())
        verify { tail.stop() }
        assertNull(blends.last())
    }

    private fun midBlend() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        blendFor(2_000, plan.fadeAtMs)
        tailPosition = plan.fadeAtMs + plan.windowMs / 2
        scope.advanceTimeBy(100)
        scope.runCurrent()
        assertTrue("the incoming song is not yet at full volume", mainVolumes.last() < 1f)
    }

    @Test
    fun `pausing mid-blend leaves no attenuation or stretch behind`() {
        midBlend()
        crossfader.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertNothingLeftBehind()
    }

    @Test
    fun `seeking mid-blend leaves no attenuation or stretch behind`() {
        midBlend()
        val elsewhere = Player.PositionInfo(null, 1, c, null, 1, 30_000, 30_000, -1, -1)
        crossfader.onPositionDiscontinuity(elsewhere, elsewhere, Player.DISCONTINUITY_REASON_SEEK)
        assertNothingLeftBehind()
    }

    @Test
    fun `skipping mid-blend leaves no attenuation or stretch behind`() {
        midBlend()
        crossfader.onMediaItemTransition(c, Player.MEDIA_ITEM_TRANSITION_REASON_SEEK)
        assertNothingLeftBehind()
    }

    @Test
    fun `an interruption mid-blend leaves no attenuation or stretch behind`() {
        midBlend()
        crossfader.onPlaybackSuppressionReasonChanged(Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS)
        assertNothingLeftBehind()
    }

    @Test
    fun `turning automix off mid-blend leaves no attenuation or stretch behind`() {
        midBlend()
        crossfader.automix = false
        assertNothingLeftBehind()
    }

    @Test
    fun `a blend that runs to its end leaves the next song at full volume`() {
        midBlend()
        tailPosition = plan.fadeAtMs + plan.windowMs
        scope.advanceTimeBy(100)
        scope.runCurrent()
        assertNothingLeftBehind()
    }

    @Test
    fun `when the next song runs ahead of the beat the outgoing one is hurried, a little`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        blendFor(100, plan.fadeAtMs)
        val base = 126f / 124f
        position = 1_480 + (60_000 / 126.0 * 0.1).toLong() // a tenth of a beat ahead
        tailPosition = plan.fadeAtMs
        scope.advanceTimeBy(400)
        scope.runCurrent()
        val speed = tailParameters.last().speed
        assertTrue("speed $speed", speed > base && speed <= base * 1.03f)
    }

    @Test
    fun `a queue edit before the blend drops the prepared tail so the next plan follows the new queue`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        crossfader.onTimelineChanged(mockk<Timeline>(relaxed = true), Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
        verify { tail.stop() }
        assertEquals(1f, mainVolumes.last())
    }
    @Test
    fun `a same incoming item user seek cancels after the internal seek`() {
        midBlend()
        val incoming = Player.PositionInfo(null, 1, b, null, 1, 30_000, 30_000, -1, -1)
        crossfader.onPositionDiscontinuity(incoming, incoming, Player.DISCONTINUITY_REASON_SEEK)
        assertNothingLeftBehind()
    }

    @Test
    fun `a queue edit during the blend cancels it`() {
        midBlend()
        crossfader.onTimelineChanged(mockk<Timeline>(relaxed = true), Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED)
        assertNothingLeftBehind()
    }

    @Test
    fun `a playback speed or pitch change cancels the blend`() {
        midBlend()
        crossfader.onPlaybackParametersChanged(PlaybackParameters(1.2f, 0.9f))
        assertNothingLeftBehind()
    }

    @Test
    fun `an incoming song still buffering leaves the outgoing source audible`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        every { main.playbackState } returns Player.STATE_BUFFERING
        val tailVolumes = mutableListOf<Float>()
        every { tail.volume = capture(tailVolumes) } just runs
        blendFor(2_000, plan.fadeAtMs)
        tailPosition = plan.fadeAtMs + plan.windowMs / 2
        scope.advanceTimeBy(100)
        scope.runCurrent()
        assertEquals(1f, tailVolumes.last())
        assertEquals(0f, mainVolumes.last())
    }

    @Test
    fun `equal tempos still correct phase drift`() {
        withBeats()
        beats["b"] = beats.getValue("b").copy(intro = beats.getValue("b").intro!!.copy(grid = BeatGrid(124.0, 1_480, 0.8f)))
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        blendFor(100, plan.fadeAtMs)
        position = 1_528
        tailPosition = plan.fadeAtMs
        scope.advanceTimeBy(400)
        scope.runCurrent()
        assertTrue(tailParameters.last().speed > 1f)
    }

    @Test
    fun `advancing transports align after incoming preparation before it becomes audible`() {
        withBeats()
        advanceTransport = true
        incomingDelayMs = 600
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val errors = mutableListOf<Double>()
        every { main.volume = capture(mainVolumes) } answers {
            if (firstArg<Float>() > 0f && currentItem == b && blends.lastOrNull()?.onBeat == true) {
                val outPhase = beats.getValue("a").outro!!.grid!!.beatPhase(tail.currentPosition.toDouble())
                val inPhase = beats.getValue("b").intro!!.grid!!.beatPhase(main.currentPosition.toDouble())
                val difference = kotlin.math.abs(outPhase - inPhase)
                errors += minOf(difference, 1 - difference)
            }
        }
        blendFor(2_000, plan.fadeAtMs)
        assertTrue("an audible beat blend occurred", errors.isNotEmpty())
        assertTrue("first audible phase error was ${errors.first()} beats", errors.first() < 0.06)
    }

    private fun equalTempoBeats() {
        withBeats()
        beats["a"] = beats.getValue("a").copy(outro = beats.getValue("a").outro!!.copy(grid = BeatGrid(126.0, 210_321, 0.8f)))
    }

    @Test
    fun `repeat seek buffering is compensated before a real advancing beat overlap`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = 600
        alignmentSeekDelayMs = 120
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val errors = mutableListOf<Double>()
        every { main.volume = capture(mainVolumes) } answers {
            if (firstArg<Float>() > 0f && currentItem == b && blends.lastOrNull()?.onBeat == true) {
                val outPhase = beats.getValue("a").outro!!.grid!!.beatPhase(tail.currentPosition.toDouble())
                val inPhase = beats.getValue("b").intro!!.grid!!.beatPhase(main.currentPosition.toDouble())
                val delta = kotlin.math.abs(outPhase - inPhase)
                errors += minOf(delta, 1 - delta)
            }
        }
        blendFor(8_000, plan.fadeAtMs)
        assertTrue("delayed alignment seeks must still permit a measured beat overlap", errors.isNotEmpty())
        assertTrue("audible phase error was ${errors.maxOrNull()} beats", errors.all { it < 0.06 })
        assertTrue(blends.filterNotNull().first().incomingStartMs <= AutomixPlanner.MAX_INTRO_SKIP_MS)
    }

    @Test
    fun `variable repeat seek preparation still aligns the advancing clocks`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = 600
        alignmentSeekDelays += listOf(160L, 260L, 120L)
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val errors = mutableListOf<Double>()
        every { main.volume = capture(mainVolumes) } answers {
            if (firstArg<Float>() > 0f && currentItem == b && blends.lastOrNull()?.onBeat == true) {
                val delta = kotlin.math.abs(beats.getValue("a").outro!!.grid!!.beatPhase(tail.currentPosition.toDouble()) - beats.getValue("b").intro!!.grid!!.beatPhase(main.currentPosition.toDouble()))
                errors += minOf(delta, 1 - delta)
            }
        }
        blendFor(10_000, plan.fadeAtMs)
        assertTrue("variable preparation must produce a measured beat overlap", errors.isNotEmpty())
        assertTrue("audible phase error was ${errors.maxOrNull()}", errors.all { it < 0.06 })
        assertTrue(blends.filterNotNull().all { it.incomingStartMs <= AutomixPlanner.MAX_INTRO_SKIP_MS })
    }

    @Test
    fun `outgoing buffering at the boundary cannot publish a beat claim or retain attenuation`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = 600
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val nextBoundary = plan.fadeAtMs + beats.getValue("a").outro!!.grid!!.barMs.toLong()
        every { tail.playbackState } answers { if (tail.currentPosition >= nextBoundary) Player.STATE_BUFFERING else Player.STATE_READY }
        every { tail.isPlaying } answers { tail.currentPosition < nextBoundary }
        blendFor(2_500, plan.fadeAtMs)
        assertTrue("buffering outgoing transport must not advertise alignment", blends.none { it?.onBeat == true })
        assertEquals(1f, mainVolumes.last(), 0f)
    }

    @Test
    fun `ready overlap begins with a fresh envelope and plays its advertised whole bars`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = 600
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val audible = mutableListOf<Triple<Long, Float, Long>>()
        every { main.volume = capture(mainVolumes) } answers {
            if (currentItem == b && firstArg<Float>() > 0f) audible += Triple(scope.testScheduler.currentTime, firstArg(), tail.currentPosition)
        }
        blendFor(20_000, plan.fadeAtMs)
        val actual = blends.filterNotNull().first()
        assertTrue("first incoming gain ${audible.first().second}", audible.first().second < 0.02f)
        val outGrid = checkNotNull(actual.outgoingGrid)
        val barOffset = (actual.fadeAtMs - outGrid.downbeatMs) % outGrid.barMs
        assertTrue("fade begins on an outgoing downbeat", minOf(barOffset, outGrid.barMs - barOffset) < 2)
        assertTrue("first audible frame follows that downbeat", kotlin.math.abs(audible.first().third - actual.fadeAtMs) <= 35)
        assertTrue("advertised window still fits at actual fade start", actual.fadeAtMs + actual.windowMs <= 239_000)
        assertTrue("full audible window", audible.first { it.second >= 1f }.first - audible.first().first >= actual.windowMs - 60)
    }

    @Test
    fun `long incoming preparation starts softly without skipping ten seconds of its intro`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = 10_000
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val audible = mutableListOf<Pair<Float, Long>>()
        every { main.volume = capture(mainVolumes) } answers {
            if (currentItem == b && firstArg<Float>() > 0f) audible += firstArg<Float>() to main.currentPosition
        }
        blendFor(11_000, plan.fadeAtMs)
        assertTrue("first incoming gain ${audible.first().first}", audible.first().first < 0.02f)
        assertTrue("incoming intro remains within allowed skip", audible.first().second <= AutomixPlanner.MAX_INTRO_SKIP_MS)
        blends.filterNotNull().forEach { assertTrue(it.fadeAtMs + it.windowMs <= 239_000) }
    }

    @Test
    fun `preparation beyond the old fade window never advertises an expired beat blend`() {
        equalTempoBeats()
        advanceTransport = true
        incomingDelayMs = plan.windowMs + 1_000
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        blendFor(incomingDelayMs + 500, plan.fadeAtMs)
        assertTrue("expired planned bars cannot be advertised", blends.filterNotNull().isEmpty())
    }

    @Test
    fun `plain crossfade does not charge preparation time to its envelope`() {
        advanceTransport = true
        incomingDelayMs = 1_500
        crossfader.windowMs = 4_000
        playTo(230_000)
        val audible = mutableListOf<Float>()
        every { main.volume = capture(mainVolumes) } answers {
            if (currentItem == b && firstArg<Float>() > 0f) audible += firstArg<Float>()
        }
        blendFor(2_000, 236_000)
        assertTrue("first incoming gain ${audible.first()}", audible.first() < 0.02f)
    }

    @Test
    fun `a rebuffered incoming transport is aligned or loses its beat claim before becoming audible`() {
        equalTempoBeats()
        advanceTransport = true
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        blendFor(2_500, plan.fadeAtMs)
        assertTrue(blends.last()!!.onBeat)
        position = main.currentPosition
        mainReadyAt = scope.testScheduler.currentTime + 200
        mainAnchorAt = mainReadyAt
        val resumed = mutableListOf<Pair<Float, Boolean>>()
        every { main.volume = capture(mainVolumes) } answers {
            if (firstArg<Float>() > 0f) {
                val claim = blends.lastOrNull()
                val difference = if (claim == null) 0.0 else kotlin.math.abs(claim.outgoingGrid!!.beatPhase(tail.currentPosition.toDouble()) - claim.incomingGrid!!.beatPhase(main.currentPosition.toDouble()))
                resumed += firstArg<Float>() to (claim == null || minOf(difference, 1 - difference) < 0.06)
            }
        }
        scope.advanceTimeBy(350)
        scope.runCurrent()
        assertTrue("resumed overlap occurred", resumed.isNotEmpty())
        assertTrue("first resumed frame cannot claim a mismatched beat", resumed.first().second)
        assertTrue("resumed envelope begins softly", resumed.first().first < 0.02f)
    }

    @Test
    fun `incompatible tempos never claim phase locked transport`() {
        withBeats()
        beats["a"] = beats.getValue("a").copy(outro = beats.getValue("a").outro!!.copy(grid = BeatGrid(140.0, 210_321, 0.8f)))
        beats["b"] = beats.getValue("b").copy(intro = beats.getValue("b").intro!!.copy(grid = BeatGrid(100.0, 1_480, 0.8f)))
        advanceTransport = true
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val claimedPhaseErrors = mutableListOf<Double>()
        every { main.volume = capture(mainVolumes) } answers {
            val claim = blends.lastOrNull()
            if (currentItem == b && firstArg<Float>() > 0f && claim != null) {
                val difference = kotlin.math.abs(claim.outgoingGrid!!.beatPhase(tail.currentPosition.toDouble()) - claim.incomingGrid!!.beatPhase(main.currentPosition.toDouble()))
                claimedPhaseErrors += minOf(difference, 1 - difference)
            }
        }
        blendFor(3_000, plan.fadeAtMs)
        assertTrue("an advertised transport must stay phase aligned: ${claimedPhaseErrors.maxOrNull()}", claimedPhaseErrors.all { it < 0.06 })
        assertTrue("incompatible beat phases must use ordinary crossfade", blends.filterNotNull().isEmpty())
    }

    @Test
    fun `late transport message aligns the duplicate tail before handover`() {
        withBeats()
        advanceTransport = true
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        position = plan.fadeAtMs + 180
        mainAnchorAt = scope.testScheduler.currentTime
        tailPosition = plan.fadeAtMs
        target.captured.handleMessage(0, null)
        scope.advanceTimeBy(60)
        scope.runCurrent()
        assertTrue("duplicate source positions must agree during handover", kotlin.math.abs(main.currentPosition - tail.currentPosition) <= 30)
    }

    @Test
    fun `even a seek to the same incoming position is user owned after internal callback`() {
        midBlend()
        val here = Player.PositionInfo(null, 1, b, null, 1, plan.incomingStartMs, plan.incomingStartMs, -1, -1)
        crossfader.onPositionDiscontinuity(here, here, Player.DISCONTINUITY_REASON_SEEK)
        assertNothingLeftBehind()
    }

    @Test
    fun `release stops the watcher before releasing its player`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        crossfader.release()
        val volumes = mainVolumes.size
        scope.advanceTimeBy(1_000)
        scope.runCurrent()
        assertEquals(volumes, mainVolumes.size)
    }

    @Test
    fun `buffering during an audible blend restores its outgoing source`() {
        midBlend()
        val tailVolumes = mutableListOf<Float>()
        every { tail.volume = capture(tailVolumes) } just runs
        every { main.playbackState } returns Player.STATE_BUFFERING
        scope.advanceTimeBy(100)
        scope.runCurrent()
        assertEquals(1f, tailVolumes.last())
        assertEquals(0f, mainVolumes.last())
    }

    @Test
    fun `a sleep fade scales both sides of a blend and cancelling keeps the fade`() {
        val sleep = SleepGain()
        crossfader = Crossfader(
            main, tail, scope,
            trackOf = { tracks[it.mediaId] }, beatsOf = { beats[it] }, now = { scope.testScheduler.currentTime },
            sleepGain = sleep,
        ) {}
        val tailVolumes = mutableListOf<Float>()
        every { tail.volume = capture(tailVolumes) } just runs
        midBlend()
        val mainBefore = mainVolumes.last()
        val tailBefore = tailVolumes.last()
        assertTrue("both songs are audible mid-blend", mainBefore > 0f && tailBefore > 0f)

        sleep.set(0.5f)

        assertEquals("the outgoing side is halved", mainBefore / 2f, mainVolumes.last(), 0.01f)
        assertEquals("the incoming side is halved", tailBefore / 2f, tailVolumes.last(), 0.01f)
        crossfader.onPlayWhenReadyChanged(false, Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
        assertEquals("cancelling restores the sleep-adjusted volume, not full volume", 0.5f, mainVolumes.last(), 0.01f)
        verify { tail.stop() }
        sleep.reset()
        assertEquals(1f, mainVolumes.last(), 0f)
    }

    @Test
    fun `a cancelled scheduled callback cannot restart a transition`() {
        withBeats()
        crossfader.automix = true
        playTo(plan.fadeAtMs - 5_000)
        val stale = target.captured
        crossfader.stop()
        stale.handleMessage(0, null)
        scope.advanceTimeBy(500)
        scope.runCurrent()
        verify(exactly = 0) { tail.play() }
        verify(exactly = 0) { main.seekTo(any<Int>(), any<Long>()) }
    }

    @Test
    fun `shuffle and repeat changes cancel a transition`() {
        midBlend()
        crossfader.onShuffleModeEnabledChanged(true)
        assertNothingLeftBehind()
    }
}
