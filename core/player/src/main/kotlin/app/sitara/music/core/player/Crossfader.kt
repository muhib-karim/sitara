package app.sitara.music.core.player

import android.os.Looper
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.automix.AutomixPlanner
import app.sitara.music.core.player.automix.MAX_SYNC_CORRECTION
import app.sitara.music.core.player.automix.Transition
import app.sitara.music.core.player.automix.automixGains
import app.sitara.music.core.player.automix.beatSyncCorrection
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Overlaps the end of one song with the start of the next. Shortly before the blend, a second player ([tail]) loads
 * the playing song at the fade point. When [main] gets there, the tail takes over the song (a short hand-over while
 * both play the same audio), [main] moves on to the next song at zero volume, and the two fade across, timed by the
 * tail's own position. [main] keeps the session, the queue and the saved position, so system controls, queue edits and
 * restore work as without crossfade. Pausing, seeking, skipping, a queue change before the blend or an interruption
 * such as a call ends a blend at once and puts [main] back at full volume. Main thread only.
 *
 * With [automix] on, each blend follows an [AutomixPlanner] plan from [beatsOf]: it starts on a bar line and lasts
 * whole bars, the next song joins on an intro bar line, the outgoing song is stretched to the incoming tempo and
 * nudged onto its beat while both play, and the louder side is brought down; without beats it is a plain crossfade of
 * [windowMs] (or [AUTOMIX_FALLBACK_MS] when crossfade is off).
 */
@OptIn(UnstableApi::class)
internal class Crossfader(
    private val main: ExoPlayer,
    private val tail: ExoPlayer,
    private val scope: CoroutineScope,
    private val trackOf: (MediaItem) -> Track?,
    private val beatsOf: (String) -> SongBeats? = { null },
    private val now: () -> Long = SystemClock::elapsedRealtime,
    /** The blend being played, or null; for the player screen. */
    private val onBlend: (Transition?) -> Unit = {},
    private val processedMatchDb: (Float) -> Float = { it.coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB) },
    /** Shared with the playback port; every envelope is multiplied by its sleep fade. */
    private val sleepGain: SleepGain = SleepGain(),
    /** Production passes the port's gain so exactly one object writes the main player's volume. */
    sharedMainGain: PlayerGain? = null,
    /** Called just before the tail loads, so it can match the main player's loudness. */
    private val onTailPrepare: () -> Unit,
) : Player.Listener {
    private val mainGain = sharedMainGain ?: PlayerGain(sleepGain) { main.volume = it }
    private val tailGain = PlayerGain(sleepGain) { tail.volume = it }

    var windowMs = 0L
        set(value) {
            if (field == value) return
            field = value
            stop()
        }

    var automix = false
        set(value) {
            if (field == value) return
            field = value
            stop()
        }

    // The main player's item the tail is loaded for, the plan for it, and the message that starts the fade there.
    private var armedFor: MediaItem? = null
    private var armedPlan: Transition? = null
    private var startMessage: PlayerMessage? = null
    private var watching: Job? = null
    private var fading: Job? = null

    // The item the hand-over seeks the main player to; its transition is ours, not the listener's.
    private var handedTo: MediaItem? = null
    private var expectedSeek: Pair<MediaItem, Long>? = null
    private var expectedTransition: MediaItem? = null
    private var generation = 0L
    private enum class Phase { IDLE, PREPARING, HANDOVER, WAITING_FOR_INCOMING, BLENDING }
    private var phase = Phase.IDLE

    private val effectiveWindowMs get() = if (windowMs == 0L && automix) AUTOMIX_FALLBACK_MS else windowMs

    init {
        main.addListener(this)
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying && watching == null) {
            watching = scope.launch {
                while (isActive) {
                    arm()
                    delay(WATCH_INTERVAL_MS)
                }
            }
        } else if (!isPlaying) {
            watching?.cancel()
            watching = null
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) stop()
    }

    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
        if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) stop()
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        if (mediaItem != null && mediaItem == expectedTransition) {
            expectedTransition = null
        } else {
            stop()
        }
    }

    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        val expected = expectedSeek
        expectedSeek = null // exactly one callback may belong to our seek
        if (expected == null || newPosition.mediaItem != expected.first || newPosition.positionMs != expected.second) stop()
    }

    override fun onTimelineChanged(timeline: Timeline, reason: Int) {
        if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && phase != Phase.IDLE) stop()
    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = stop()

    override fun onRepeatModeChanged(repeatMode: Int) = stop()

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        if (phase != Phase.IDLE) stop()
    }

    /** Ends any fade or prepared tail and puts the main player back at full volume. */
    fun stop() {
        generation++
        phase = Phase.IDLE
        expectedSeek = null
        expectedTransition = null
        startMessage?.cancel()
        startMessage = null
        fading?.cancel()
        fading = null
        val wasActive = armedFor != null || handedTo != null
        armedFor = null
        armedPlan = null
        handedTo = null
        tail.stop()
        tail.clearMediaItems()
        // A stretched tail goes back to the session's speed, so nothing of a blend outlives it.
        tail.playbackParameters = main.playbackParameters
        mainGain.setEnvelope(1f)
        if (wasActive) onBlend(null)
    }

    fun release() {
        watching?.cancel()
        watching = null
        stop()
        main.removeListener(this)
        tail.release()
    }

    /** Loads the playing song's tail once playback nears its fade, and schedules the fade. */
    private fun arm() {
        val window = effectiveWindowMs
        if (window == 0L) return
        val item = main.currentMediaItem ?: return
        if (fading != null || item == armedFor) return
        val durationMs = main.duration.takeIf { it != C.TIME_UNSET } ?: return
        val positionMs = main.currentPosition
        val next = nextItem() ?: return
        if (!overlapsNext(item, next, durationMs, window)) return
        val plan = planFor(item, next, durationMs, window)
        if (positionMs < (plan.fadeAtMs - Crossfade.PREPARE_LEAD_MS).coerceAtLeast(0) || positionMs >= plan.fadeAtMs) return
        stop()
        armedFor = item
        phase = Phase.PREPARING
        armedPlan = plan
        onTailPrepare()
        tail.playbackParameters = main.playbackParameters
        tail.setMediaItem(item, plan.fadeAtMs)
        tailGain.setEnvelope(0f)
        tail.prepare()
        val scheduledGeneration = generation
        startMessage = main.createMessage { _, _ ->
            if (generation == scheduledGeneration && armedFor == item && phase == Phase.PREPARING) handOver(item, durationMs, plan)
        }
            .setLooper(Looper.getMainLooper())
            .setPosition(main.currentMediaItemIndex, plan.fadeAtMs)
            .setDeleteAfterDelivery(true)
            .send()
    }

    private fun planFor(item: MediaItem, next: MediaItem, durationMs: Long, window: Long): Transition {
        val plain = Transition((durationMs - window).coerceAtLeast(0), window.coerceAtMost(durationMs), 0, 1f, 0f, onBeat = false)
        if (!automix) return plain
        val current = trackOf(item) ?: return plain
        val following = trackOf(next) ?: return plain
        return AutomixPlanner.plan(beatsOf(current.id), durationMs, beatsOf(following.id), window)
    }

    private fun nextItem(): MediaItem? {
        val nextIndex = main.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET || nextIndex == main.currentMediaItemIndex) return null
        return main.getMediaItemAt(nextIndex)
    }

    private fun overlapsNext(item: MediaItem, next: MediaItem, durationMs: Long, window: Long): Boolean {
        val current = trackOf(item) ?: return false
        return Crossfade.shouldOverlap(
            window, current, trackOf(next), durationMs,
            repeatOne = main.repeatMode == Player.REPEAT_MODE_ONE, pauseAtEnd = main.pauseAtEndOfMediaItems,
        )
    }

    /** At the fade point: if the tail is ready and the queue still calls for a fade, the tail takes over and the songs fade across. */
    private fun handOver(item: MediaItem, durationMs: Long, plan: Transition) {
        startMessage = null
        val next = nextItem()
        if (main.currentMediaItem != item || !main.isPlaying || tail.playbackState != Player.STATE_READY || next == null ||
            !overlapsNext(item, next, durationMs, effectiveWindowMs)
        ) {
            // Too late or no longer wanted: the songs meet gapless instead.
            stop()
            return
        }
        val session = main.playbackParameters
        val activeGeneration = generation
        phase = Phase.HANDOVER
        // Delivery can be late. Start the duplicate at the source's actual position, not the scheduled one.
        if (abs(tail.currentPosition - main.currentPosition) > POSITION_TOLERANCE_MS) tail.seekTo(main.currentPosition)
        tail.play()
        fading = scope.launch {
            val startBy = now() + TAIL_START_TIMEOUT_MS
            while (!tail.isPlaying) {
                if (now() > startBy) {
                    fading = null
                    stop()
                    return@launch
                }
                delay(FRAME_MS)
            }
            if (abs(tail.currentPosition - main.currentPosition) > POSITION_TOLERANCE_MS) {
                fading = null
                stop() // main is still the audible source; an unaligned duplicate must not take over
                return@launch
            }
            // Both play the same audio for a moment, a few milliseconds apart, so the switch has no gap.
            val handOverStart = now()
            while (true) {
                val share = ((now() - handOverStart).toFloat() / HAND_OVER_MS).coerceIn(0f, 1f)
                tailGain.setEnvelope(share)
                mainGain.setEnvelope(1f - share)
                if (share >= 1f) break
                delay(FRAME_MS)
            }
            handedTo = next
            phase = Phase.WAITING_FOR_INCOMING
            expectedSeek = next to plan.incomingStartMs
            expectedTransition = next
            main.seekTo(main.nextMediaItemIndex, plan.incomingStartMs)
            var baseSpeed = session.speed * plan.tailSpeed
            if (plan.tailSpeed != 1f) tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            fun tailUnavailable() = tail.playbackState != Player.STATE_READY || !tail.isPlaying
            suspend fun awaitIncoming(deadline: Long): Boolean {
                while (main.playbackState != Player.STATE_READY || !main.isPlaying) {
                    if (activeGeneration != generation || tailUnavailable() || now() > deadline) return false
                    tailGain.setEnvelope(1f)
                    mainGain.setEnvelope(0f)
                    delay(FRAME_MS)
                }
                return activeGeneration == generation && !tailUnavailable() && now() <= deadline
            }
            // Preparation belongs to neither gain envelope. Keep the outgoing source audible while
            // the incoming transport loads, bounded by the outgoing source's remaining playing time.
            val incomingBy = now() + ((durationMs - tail.currentPosition).coerceAtLeast(0) / baseSpeed).toLong() + FADE_GRACE_MS
            if (!awaitIncoming(incomingBy)) {
                fading = null
                stop()
                return@launch
            }
            val outgoingEndMs = minOf(durationMs, trackOf(item)?.id?.let(beatsOf)?.outro?.lastSoundMs ?: durationMs)
            var beatPlan: Transition? = null
            val alignBy = now() + ALIGN_TIMEOUT_MS
            var attempts = 0
            var alignmentSpeed = baseSpeed
            var rejectedBoundaryMs = 0L
            while (plan.onBeat && attempts++ < 3 && now() <= alignBy) {
                val candidate = readyPlan(plan, outgoingEndMs, rejectedBoundaryMs) ?: break
                // Seek to a bounded intro position that will reach the selected incoming downbeat
                // at the new outgoing boundary, rather than skipping all muted preparation time.
                val targetPosition = (candidate.incomingStartMs + ((tail.currentPosition - candidate.fadeAtMs) / plan.tailSpeed).toLong())
                    .coerceIn(0, AutomixPlanner.MAX_INTRO_SKIP_MS)
                if (attempts == 1 && abs(main.currentPosition - targetPosition) > POSITION_TOLERANCE_MS) {
                    expectedSeek = next to targetPosition
                    main.seekTo(main.currentMediaItemIndex, targetPosition)
                    if (!awaitIncoming(alignBy)) break
                }
                while (tail.currentPosition < candidate.fadeAtMs && now() <= alignBy && !tailUnavailable() &&
                    main.playbackState == Player.STATE_READY && main.isPlaying
                ) {
                    // Seek latency is variable. Once ready, let the muted incoming clock advance
                    // and steer the outgoing clock toward the same bar instead of seeking again.
                    val outgoingLeft = (candidate.fadeAtMs - tail.currentPosition) / plan.tailSpeed
                    val incomingLeft = candidate.incomingStartMs - main.currentPosition
                    val correction = if (incomingLeft > 0) {
                        (outgoingLeft / incomingLeft - 1).toDouble().coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION)
                    } else {
                        MAX_SYNC_CORRECTION
                    }
                    val targetSpeed = baseSpeed * (1 + correction).toFloat()
                    if (abs(targetSpeed - alignmentSpeed) > alignmentSpeed * 0.002f) {
                        alignmentSpeed = targetSpeed
                        tail.playbackParameters = PlaybackParameters(alignmentSpeed, session.pitch)
                    }
                    val untilBoundary = ((candidate.fadeAtMs - tail.currentPosition) / alignmentSpeed).toLong()
                    delay(minOf(FRAME_MS, untilBoundary.coerceAtLeast(1)))
                }
                val expectedPosition = candidate.incomingStartMs + ((tail.currentPosition - candidate.fadeAtMs) / plan.tailSpeed).toLong()
                if (main.playbackState == Player.STATE_READY && main.isPlaying && !tailUnavailable() &&
                    abs(tail.currentPosition - candidate.fadeAtMs) <= POSITION_TOLERANCE_MS &&
                    abs(main.currentPosition - expectedPosition) <= POSITION_TOLERANCE_MS
                ) {
                    beatPlan = candidate
                    break
                }
                rejectedBoundaryMs = candidate.fadeAtMs
            }
            tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            if (tailUnavailable()) {
                fading = null
                stop() // The ready incoming source must not remain attenuated after the outgoing stalls.
                return@launch
            }
            phase = Phase.BLENDING
            onBlend(beatPlan)
            var fadeStart = beatPlan?.fadeAtMs ?: tail.currentPosition
            var fadeWindow = beatPlan?.windowMs ?: minOf(if (plan.onBeat) AUTOMIX_FALLBACK_MS else plan.windowMs, durationMs - fadeStart)
            if (fadeWindow <= 0) {
                fading = null
                stop()
                return@launch
            }
            if (beatPlan == null) {
                baseSpeed = session.speed
                tail.playbackParameters = session
            }
            // The window starts when both transports are ready, and is always capped to the
            // outgoing source. No muted preparation time is charged to an audible crossfade.
            var endBy = now() + (fadeWindow / baseSpeed).toLong() + FADE_GRACE_MS
            var lastSync = now()
            var speed = baseSpeed
            var buffering = false
            while (true) {
                if (main.playbackState != Player.STATE_READY || !main.isPlaying) {
                    if (!buffering) {
                        buffering = true
                        beatPlan = null
                        onBlend(null)
                        baseSpeed = session.speed
                        speed = baseSpeed
                        tail.playbackParameters = session
                    }
                    tailGain.setEnvelope(1f)
                    mainGain.setEnvelope(0f)
                    if (tailUnavailable() || now() > endBy) break
                    delay(FRAME_MS)
                    continue
                }
                if (buffering) {
                    // The incoming transport stopped while the outgoing kept moving. Resume with
                    // a fresh plain envelope and no beat claim, never with stale phase or gain.
                    buffering = false
                    fadeStart = tail.currentPosition
                    fadeWindow = minOf(AUTOMIX_FALLBACK_MS, durationMs - fadeStart)
                    if (fadeWindow <= 0) break
                    endBy = now() + (fadeWindow / baseSpeed).toLong() + FADE_GRACE_MS
                }
                val progress = ((tail.currentPosition - fadeStart).toFloat() / fadeWindow).coerceIn(0f, 1f)
                val (out, incoming) = if (automix) automixGains(progress, processedMatchDb(plan.rawMatchDb)) else Crossfade.gains(progress)
                tailGain.setEnvelope(out)
                mainGain.setEnvelope(incoming)
                val outGrid = beatPlan?.outgoingGrid
                val inGrid = beatPlan?.incomingGrid
                if (outGrid != null && inGrid != null && now() - lastSync >= SYNC_INTERVAL_MS) {
                    lastSync = now()
                    val multiple = listOf(1.0, 2.0, 0.5).minBy { abs(inGrid.bpm * it / outGrid.bpm - plan.tailSpeed) }
                    val inPhase = inGrid.beatPhase(main.currentPosition.toDouble()).let { if (multiple == 2.0) (it * 2) % 1.0 else it }
                    val outPhase = outGrid.beatPhase(tail.currentPosition.toDouble()).let { if (multiple == 0.5) (it * 2) % 1.0 else it }
                    val target = baseSpeed * (1 + beatSyncCorrection(inPhase, outPhase)).toFloat()
                    if (abs(target - speed) > speed * 0.002f) {
                        speed = target
                        tail.playbackParameters = PlaybackParameters(speed, session.pitch)
                    }
                }
                if (incoming >= 1f || tailUnavailable() || now() > endBy) break
                delay(FRAME_MS)
            }
            fading = null
            stop()
        }
    }

    /** A full supported bar window that still fits after actual preparation, starting at a fresh downbeat. */
    private fun readyPlan(plan: Transition, outgoingEndMs: Long, rejectedBoundaryMs: Long): Transition? {
        val outGrid = plan.outgoingGrid ?: return null
        val inGrid = plan.incomingGrid ?: return null
        val fadeAtMs = outGrid.downbeatAtOrAfter(maxOf(tail.currentPosition - POSITION_TOLERANCE_MS, rejectedBoundaryMs + 1))
        val bars = listOf(8, 4, 16).firstOrNull {
            val window = (it * outGrid.barMs).toLong()
            window in AutomixPlanner.MIN_WINDOW_MS..AutomixPlanner.MAX_WINDOW_MS && fadeAtMs + window <= outgoingEndMs
        } ?: return null
        val untilBoundary = ((fadeAtMs - tail.currentPosition).coerceAtLeast(0) / plan.tailSpeed).toLong()
        val projectedIncoming = main.currentPosition + untilBoundary
        val incomingStart = listOf(inGrid.downbeatAtOrBefore(projectedIncoming), inGrid.downbeatAtOrAfter(projectedIncoming))
            .filter { it >= maxOf(plan.incomingStartMs, untilBoundary) && it <= AutomixPlanner.MAX_INTRO_SKIP_MS }
            .minByOrNull { abs(it - projectedIncoming) } ?: return null
        return plan.copy(fadeAtMs = fadeAtMs, windowMs = (bars * outGrid.barMs).toLong(), incomingStartMs = incomingStart, bars = bars)
    }

    companion object {
        /** An automix blend without beats to go by, when crossfade itself is off. */
        const val AUTOMIX_FALLBACK_MS = 6_000L
        private const val WATCH_INTERVAL_MS = 500L
        private const val TAIL_START_TIMEOUT_MS = 1_000L
        private const val ALIGN_TIMEOUT_MS = 10_000L
        private const val HAND_OVER_MS = 80L
        private const val FRAME_MS = 30L
        private const val POSITION_TOLERANCE_MS = 25L
        private const val FADE_GRACE_MS = 2_000L
        private const val SYNC_INTERVAL_MS = 250L
    }
}
