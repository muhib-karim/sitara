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

@OptIn(UnstableApi::class)
internal class Crossfader(
    private val main: ExoPlayer,
    private val tail: ExoPlayer,
    private val scope: CoroutineScope,
    private val trackOf: (MediaItem) -> Track?,
    private val beatsOf: (String) -> SongBeats? = { null },
    private val now: () -> Long = SystemClock::elapsedRealtime,
    private val onBlend: (Transition?) -> Unit = {},
    private val processedMatchDb: (Float) -> Float = { it.coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB) },
    private val sleepGain: SleepGain = SleepGain(),
    sharedMainGain: PlayerGain? = null,
    private val onTailPrepare: () -> Unit,
) : Player.Listener {
    private val mainGain = sharedMainGain ?: PlayerGain(sleepGain) { main.volume = it }
    private val tailGain = PlayerGain(sleepGain) { tail.volume = it }
    var windowMs = 0L
        set(value) { if (field != value) { field = value; stop() } }
    var automix = false
        set(value) { if (field != value) { field = value; stop() } }
    private var armedFor: MediaItem? = null
    private var armedPlan: Transition? = null
    private var startMessage: PlayerMessage? = null
    private var watching: Job? = null
    private var fading: Job? = null
    private var handedTo: MediaItem? = null
    private var expectedSeek: Pair<MediaItem, Long>? = null
    private var expectedTransition: MediaItem? = null
    private var generation = 0L
    private enum class Phase { IDLE, PREPARING, HANDOVER, WAITING_FOR_INCOMING, BLENDING }
    private var phase = Phase.IDLE
    private val effectiveWindowMs get() = if (windowMs == 0L && automix) AUTOMIX_FALLBACK_MS else windowMs

    init { main.addListener(this) }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        if (isPlaying && watching == null) {
            watching = scope.launch { while (isActive) { arm(); delay(500L) } }
        } else if (!isPlaying) {
            watching?.cancel(); watching = null
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) stop() }
    override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) { if (playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) stop() }
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { if (mediaItem != null && mediaItem == expectedTransition) expectedTransition = null else stop() }
    override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
        if (reason != Player.DISCONTINUITY_REASON_SEEK) return
        val exp = expectedSeek; expectedSeek = null
        if (exp == null || newPosition.mediaItem != exp.first || newPosition.positionMs != exp.second) stop()
    }
    override fun onTimelineChanged(timeline: Timeline, reason: Int) { if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && phase != Phase.IDLE) stop() }
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = stop()
    override fun onRepeatModeChanged(repeatMode: Int) = stop()
    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) { if (phase != Phase.IDLE) stop() }

    fun stop() {
        generation++; phase = Phase.IDLE; expectedSeek = null; expectedTransition = null
        startMessage?.cancel(); startMessage = null; fading?.cancel(); fading = null
        val wasActive = armedFor != null || handedTo != null
        armedFor = null; armedPlan = null; handedTo = null
        tail.stop(); tail.clearMediaItems(); tail.playbackParameters = main.playbackParameters
        mainGain.setEnvelope(1f)
        if (wasActive) onBlend(null)
    }

    fun release() { watching?.cancel(); watching = null; stop(); main.removeListener(this); tail.release() }

    private fun arm() {
        val window = effectiveWindowMs; val item = main.currentMediaItem
        if (window == 0L || item == null || fading != null || item == armedFor) return
        val durationMs = main.duration.takeIf { it != C.TIME_UNSET } ?: return
        val positionMs = main.currentPosition; val next = nextItem() ?: return
        if (!overlapsNext(item, next, durationMs, window)) return
        val plan = planFor(item, next, durationMs, window)
        if (positionMs < (plan.fadeAtMs - Crossfade.PREPARE_LEAD_MS).coerceAtLeast(0) || positionMs >= plan.fadeAtMs) return
        stop(); armedFor = item; phase = Phase.PREPARING; armedPlan = plan
        onTailPrepare()
        tail.playbackParameters = main.playbackParameters; tail.setMediaItem(item, plan.fadeAtMs)
        tailGain.setEnvelope(0f); tail.prepare()
        val gen = generation
        startMessage = main.createMessage { _, _ -> if (generation == gen && armedFor == item && phase == Phase.PREPARING) handOver(item, durationMs, plan) }
            .setLooper(Looper.getMainLooper()).setPosition(main.currentMediaItemIndex, plan.fadeAtMs).setDeleteAfterDelivery(true).send()
    }

    private fun planFor(item: MediaItem, next: MediaItem, durationMs: Long, window: Long): Transition {
        val plain = Transition((durationMs - window).coerceAtLeast(0), window.coerceAtMost(durationMs), 0, 1f, 0f, onBeat = false)
        if (!automix) return plain
        val current = trackOf(item) ?: return plain; val following = trackOf(next) ?: return plain
        return AutomixPlanner.plan(beatsOf(current.id), durationMs, beatsOf(following.id), window)
    }

    private fun nextItem(): MediaItem? = main.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET && it != main.currentMediaItemIndex }?.let(main::getMediaItemAt)

    private fun overlapsNext(item: MediaItem, next: MediaItem, durationMs: Long, window: Long) =
        trackOf(item)?.let { Crossfade.shouldOverlap(window, it, trackOf(next), durationMs, main.repeatMode == Player.REPEAT_MODE_ONE, main.pauseAtEndOfMediaItems) } == true

    private fun handOver(item: MediaItem, durationMs: Long, plan: Transition) {
        startMessage = null
        val next = nextItem()
        if (main.currentMediaItem != item || !main.isPlaying || tail.playbackState != Player.STATE_READY || next == null || !overlapsNext(item, next, durationMs, effectiveWindowMs)) {
            stop(); return
        }
        val session = main.playbackParameters; val activeGen = generation; phase = Phase.HANDOVER
        if (abs(tail.currentPosition - main.currentPosition) > TOLERANCE_MS) tail.seekTo(main.currentPosition)
        tail.play()
        fading = scope.launch {
            fun abort() { fading = null; stop() }
            val startBy = now() + 1_000L
            while (!tail.isPlaying) { if (now() > startBy) { abort(); return@launch }; delay(FRAME_MS) }
            if (abs(tail.currentPosition - main.currentPosition) > TOLERANCE_MS) { abort(); return@launch }
            val handStart = now()
            while (true) {
                val share = ((now() - handStart) / 80f).coerceIn(0f, 1f)
                tailGain.setEnvelope(share); mainGain.setEnvelope(1f - share)
                if (share >= 1f) break
                delay(FRAME_MS)
            }
            handedTo = next; phase = Phase.WAITING_FOR_INCOMING
            expectedSeek = next to plan.incomingStartMs; expectedTransition = next
            main.seekTo(main.nextMediaItemIndex, plan.incomingStartMs)
            var baseSpeed = session.speed * plan.tailSpeed
            if (plan.tailSpeed != 1f) tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            fun tailDown() = tail.playbackState != Player.STATE_READY || !tail.isPlaying
            suspend fun awaitIncoming(deadline: Long): Boolean {
                while (main.playbackState != Player.STATE_READY || !main.isPlaying) {
                    if (activeGen != generation || tailDown() || now() > deadline) return false
                    tailGain.setEnvelope(1f); mainGain.setEnvelope(0f); delay(FRAME_MS)
                }
                return activeGen == generation && !tailDown() && now() <= deadline
            }
            if (!awaitIncoming(now() + ((durationMs - tail.currentPosition).coerceAtLeast(0) / baseSpeed).toLong() + GRACE_MS)) { abort(); return@launch }
            val outgoingEndMs = minOf(durationMs, trackOf(item)?.id?.let(beatsOf)?.outro?.lastSoundMs ?: durationMs)
            var beatPlan: Transition? = null; val alignBy = now() + 10_000L; var attempts = 0; var alignSpeed = baseSpeed; var rejectedMs = 0L
            while (plan.onBeat && attempts++ < 3 && now() <= alignBy) {
                val cand = readyPlan(plan, outgoingEndMs, rejectedMs) ?: break
                val targetPos = (cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()).coerceIn(0, AutomixPlanner.MAX_INTRO_SKIP_MS)
                if (attempts == 1 && abs(main.currentPosition - targetPos) > TOLERANCE_MS) {
                    expectedSeek = next to targetPos; main.seekTo(main.currentMediaItemIndex, targetPos)
                    if (!awaitIncoming(alignBy)) break
                }
                while (tail.currentPosition < cand.fadeAtMs && now() <= alignBy && !tailDown() && main.playbackState == Player.STATE_READY && main.isPlaying) {
                    val outLeft = (cand.fadeAtMs - tail.currentPosition) / plan.tailSpeed; val inLeft = cand.incomingStartMs - main.currentPosition
                    val corr = if (inLeft > 0) (outLeft / inLeft - 1).toDouble().coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION) else MAX_SYNC_CORRECTION
                    val target = baseSpeed * (1 + corr).toFloat()
                    if (abs(target - alignSpeed) > alignSpeed * 0.002f) { alignSpeed = target; tail.playbackParameters = PlaybackParameters(alignSpeed, session.pitch) }
                    delay(minOf(FRAME_MS, ((cand.fadeAtMs - tail.currentPosition) / alignSpeed).toLong().coerceAtLeast(1)))
                }
                val expPos = cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()
                if (main.playbackState == Player.STATE_READY && main.isPlaying && !tailDown() && abs(tail.currentPosition - cand.fadeAtMs) <= TOLERANCE_MS && abs(main.currentPosition - expPos) <= TOLERANCE_MS) {
                    beatPlan = cand; break
                }
                rejectedMs = cand.fadeAtMs
            }
            tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            if (tailDown()) { abort(); return@launch }
            phase = Phase.BLENDING; onBlend(beatPlan)
            var fadeStart = beatPlan?.fadeAtMs ?: tail.currentPosition
            var fadeWindow = beatPlan?.windowMs ?: minOf(if (plan.onBeat) AUTOMIX_FALLBACK_MS else plan.windowMs, durationMs - fadeStart)
            if (fadeWindow <= 0) { abort(); return@launch }
            if (beatPlan == null) { baseSpeed = session.speed; tail.playbackParameters = session }
            var endBy = now() + (fadeWindow / baseSpeed).toLong() + GRACE_MS; var lastSync = now(); var speed = baseSpeed; var buffering = false
            while (true) {
                if (main.playbackState != Player.STATE_READY || !main.isPlaying) {
                    if (!buffering) { buffering = true; beatPlan = null; onBlend(null); baseSpeed = session.speed; speed = baseSpeed; tail.playbackParameters = session }
                    tailGain.setEnvelope(1f); mainGain.setEnvelope(0f)
                    if (tailDown() || now() > endBy) break
                    delay(FRAME_MS); continue
                }
                if (buffering) {
                    buffering = false; fadeStart = tail.currentPosition; fadeWindow = minOf(AUTOMIX_FALLBACK_MS, durationMs - fadeStart)
                    if (fadeWindow <= 0) break
                    endBy = now() + (fadeWindow / baseSpeed).toLong() + GRACE_MS
                }
                val progress = ((tail.currentPosition - fadeStart).toFloat() / fadeWindow).coerceIn(0f, 1f)
                val (out, incoming) = if (automix) automixGains(progress, processedMatchDb(plan.rawMatchDb)) else Crossfade.gains(progress)
                tailGain.setEnvelope(out); mainGain.setEnvelope(incoming)
                val outGrid = beatPlan?.outgoingGrid; val inGrid = beatPlan?.incomingGrid
                if (outGrid != null && inGrid != null && now() - lastSync >= 250L) {
                    lastSync = now()
                    val mult = listOf(1.0, 2.0, 0.5).minBy { abs(inGrid.bpm * it / outGrid.bpm - plan.tailSpeed) }
                    val inPh = inGrid.beatPhase(main.currentPosition.toDouble()).let { if (mult == 2.0) (it * 2) % 1.0 else it }
                    val outPh = outGrid.beatPhase(tail.currentPosition.toDouble()).let { if (mult == 0.5) (it * 2) % 1.0 else it }
                    val target = baseSpeed * (1 + beatSyncCorrection(inPh, outPh)).toFloat()
                    if (abs(target - speed) > speed * 0.002f) { speed = target; tail.playbackParameters = PlaybackParameters(speed, session.pitch) }
                }
                if (incoming >= 1f || tailDown() || now() > endBy) break
                delay(FRAME_MS)
            }
            abort()
        }
    }

    private fun readyPlan(plan: Transition, outgoingEndMs: Long, rejectedBoundaryMs: Long): Transition? {
        val outGrid = plan.outgoingGrid ?: return null; val inGrid = plan.incomingGrid ?: return null
        val fadeAtMs = outGrid.downbeatAtOrAfter(maxOf(tail.currentPosition - TOLERANCE_MS, rejectedBoundaryMs + 1))
        val bars = listOf(8, 4, 16).firstOrNull {
            val w = (it * outGrid.barMs).toLong()
            w in AutomixPlanner.MIN_WINDOW_MS..AutomixPlanner.MAX_WINDOW_MS && fadeAtMs + w <= outgoingEndMs
        } ?: return null
        val until = ((fadeAtMs - tail.currentPosition).coerceAtLeast(0) / plan.tailSpeed).toLong()
        val projected = main.currentPosition + until
        val inStart = listOf(inGrid.downbeatAtOrBefore(projected), inGrid.downbeatAtOrAfter(projected))
            .filter { it >= maxOf(plan.incomingStartMs, until) && it <= AutomixPlanner.MAX_INTRO_SKIP_MS }
            .minByOrNull { abs(it - projected) } ?: return null
        return plan.copy(fadeAtMs = fadeAtMs, windowMs = (bars * outGrid.barMs).toLong(), incomingStartMs = inStart, bars = bars)
    }

    companion object {
        const val AUTOMIX_FALLBACK_MS = 6_000L
        private const val FRAME_MS = 30L
        private const val TOLERANCE_MS = 25L
        private const val GRACE_MS = 2_000L
    }
}
