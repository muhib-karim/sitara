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
    private val main: ExoPlayer, private val tail: ExoPlayer, private val scope: CoroutineScope, private val trackOf: (MediaItem) -> Track?,
    private val beatsOf: (String) -> SongBeats? = { null }, private val now: () -> Long = SystemClock::elapsedRealtime, private val onBlend: (Transition?) -> Unit = {},
    private val processedMatchDb: (Float) -> Float = { it.coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB) },
    private val sleepGain: SleepGain = SleepGain(), sharedMainGain: PlayerGain? = null, private val onTailPrepare: () -> Unit,
) : Player.Listener {
    private val mainGain = sharedMainGain ?: PlayerGain(sleepGain) { main.volume = it }; private val tailGain = PlayerGain(sleepGain) { tail.volume = it }
    var windowMs = 0L; set(v) { if (field != v) { field = v; stop() } }; var automix = false; set(v) { if (field != v) { field = v; stop() } }
    private var armedFor: MediaItem? = null; private var armedPlan: Transition? = null; private var startMessage: PlayerMessage? = null
    private var watching: Job? = null; private var fading: Job? = null; private var handedTo: MediaItem? = null
    private var expectedSeek: Pair<MediaItem, Long>? = null; private var expectedTransition: MediaItem? = null; private var generation = 0L
    private enum class Phase { IDLE, PREPARING, HANDOVER, WAITING_FOR_INCOMING, BLENDING }; private var phase = Phase.IDLE
    private val effectiveWindowMs get() = if (windowMs == 0L && automix) AUTOMIX_FALLBACK_MS else windowMs

    init { main.addListener(this) }
    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying && watching == null) watching = scope.launch { while (isActive) { arm(); delay(500L) } } else if (!isPlaying) { watching?.cancel(); watching = null } }
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) stop() }
    override fun onPlaybackSuppressionReasonChanged(reason: Int) { if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) stop() }
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { if (mediaItem != null && mediaItem == expectedTransition) expectedTransition = null else stop() }
    override fun onPositionDiscontinuity(oldPos: Player.PositionInfo, newPos: Player.PositionInfo, reason: Int) { if (reason == Player.DISCONTINUITY_REASON_SEEK) expectedSeek.also { expectedSeek = null }?.let { if (newPos.mediaItem != it.first || newPos.positionMs != it.second) stop() } ?: stop() }
    override fun onTimelineChanged(timeline: Timeline, reason: Int) { if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && phase != Phase.IDLE) stop() }
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = stop(); override fun onRepeatModeChanged(repeatMode: Int) = stop()
    override fun onPlaybackParametersChanged(params: PlaybackParameters) { if (phase != Phase.IDLE) stop() }

    fun stop() {
        generation++; phase = Phase.IDLE; expectedSeek = null; expectedTransition = null; startMessage?.cancel(); startMessage = null; fading?.cancel(); fading = null
        val active = armedFor != null || handedTo != null; armedFor = null; armedPlan = null; handedTo = null
        tail.stop(); tail.clearMediaItems(); tail.playbackParameters = main.playbackParameters; mainGain.setEnvelope(1f); if (active) onBlend(null)
    }
    fun release() { watching?.cancel(); watching = null; stop(); main.removeListener(this); tail.release() }

    private fun arm() {
        val w = effectiveWindowMs; val item = main.currentMediaItem; if (w == 0L || item == null || fading != null || item == armedFor) return
        val dur = main.duration.takeIf { it != C.TIME_UNSET } ?: return; val pos = main.currentPosition; val next = nextItem() ?: return; if (!overlapsNext(item, next, dur, w)) return
        val plan = if (!automix) Transition((dur - w).coerceAtLeast(0), w.coerceAtMost(dur), 0, 1f, 0f, false) else trackOf(item)?.let { c -> trackOf(next)?.let { n -> AutomixPlanner.plan(beatsOf(c.id), dur, beatsOf(n.id), w) } } ?: Transition((dur - w).coerceAtLeast(0), w.coerceAtMost(dur), 0, 1f, 0f, false)
        if (pos < (plan.fadeAtMs - Crossfade.PREPARE_LEAD_MS).coerceAtLeast(0) || pos >= plan.fadeAtMs) return
        stop(); armedFor = item; phase = Phase.PREPARING; armedPlan = plan; onTailPrepare(); tail.playbackParameters = main.playbackParameters; tail.setMediaItem(item, plan.fadeAtMs); tailGain.setEnvelope(0f); tail.prepare()
        val gen = generation; startMessage = main.createMessage { _, _ -> if (generation == gen && armedFor == item && phase == Phase.PREPARING) handOver(item, dur, plan) }.setLooper(Looper.getMainLooper()).setPosition(main.currentMediaItemIndex, plan.fadeAtMs).setDeleteAfterDelivery(true).send()
    }
    private fun nextItem() = main.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET && it != main.currentMediaItemIndex }?.let(main::getMediaItemAt)
    private fun overlapsNext(item: MediaItem, next: MediaItem, dur: Long, w: Long) = trackOf(item)?.let { Crossfade.shouldOverlap(w, it, trackOf(next), dur, main.repeatMode == Player.REPEAT_MODE_ONE, main.pauseAtEndOfMediaItems) } == true

    private fun handOver(item: MediaItem, durationMs: Long, plan: Transition) {
        startMessage = null; val next = nextItem()
        if (main.currentMediaItem != item || !main.isPlaying || tail.playbackState != Player.STATE_READY || next == null || !overlapsNext(item, next, durationMs, effectiveWindowMs)) { stop(); return }
        val session = main.playbackParameters; val activeGen = generation; phase = Phase.HANDOVER
        if (abs(tail.currentPosition - main.currentPosition) > 25L) tail.seekTo(main.currentPosition); tail.play()
        fading = scope.launch {
            fun abort() { fading = null; stop() }; val startBy = now() + 1_000L
            while (!tail.isPlaying) { if (now() > startBy) { abort(); return@launch }; delay(30L) }
            if (abs(tail.currentPosition - main.currentPosition) > 25L) { abort(); return@launch }
            val hs = now(); while (true) { val sh = ((now() - hs) / 80f).coerceIn(0f, 1f); tailGain.setEnvelope(sh); mainGain.setEnvelope(1f - sh); if (sh >= 1f) break; delay(30L) }
            handedTo = next; phase = Phase.WAITING_FOR_INCOMING; expectedSeek = next to plan.incomingStartMs; expectedTransition = next; main.seekTo(main.nextMediaItemIndex, plan.incomingStartMs)
            var baseSpeed = session.speed * plan.tailSpeed; if (plan.tailSpeed != 1f) tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            fun tailDown() = tail.playbackState != Player.STATE_READY || !tail.isPlaying
            suspend fun awaitIncoming(dl: Long): Boolean { while (main.playbackState != Player.STATE_READY || !main.isPlaying) { if (activeGen != generation || tailDown() || now() > dl) return false; tailGain.setEnvelope(1f); mainGain.setEnvelope(0f); delay(30L) }; return activeGen == generation && !tailDown() && now() <= dl }
            if (!awaitIncoming(now() + ((durationMs - tail.currentPosition).coerceAtLeast(0) / baseSpeed).toLong() + 2_000L)) { abort(); return@launch }
            val outEnd = minOf(durationMs, trackOf(item)?.id?.let(beatsOf)?.outro?.lastSoundMs ?: durationMs); var beatPlan: Transition? = null; val alignBy = now() + 10_000L; var attempts = 0; var alignSpeed = baseSpeed; var rej = 0L
            while (plan.onBeat && attempts++ < 3 && now() <= alignBy) {
                val cand = readyPlan(plan, outEnd, rej) ?: break; val targetPos = (cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()).coerceIn(0, AutomixPlanner.MAX_INTRO_SKIP_MS)
                if (attempts == 1 && abs(main.currentPosition - targetPos) > 25L) { expectedSeek = next to targetPos; main.seekTo(main.nextMediaItemIndex, targetPos); if (!awaitIncoming(alignBy)) break }
                while (tail.currentPosition < cand.fadeAtMs && now() <= alignBy && !tailDown() && main.playbackState == Player.STATE_READY && main.isPlaying) {
                    val outL = (cand.fadeAtMs - tail.currentPosition) / plan.tailSpeed; val inL = cand.incomingStartMs - main.currentPosition; val corr = if (inL > 0) (outL / inL - 1).toDouble().coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION) else MAX_SYNC_CORRECTION
                    val target = baseSpeed * (1 + corr).toFloat(); if (abs(target - alignSpeed) > alignSpeed * 0.002f) { alignSpeed = target; tail.playbackParameters = PlaybackParameters(alignSpeed, session.pitch) }
                    delay(minOf(30L, ((cand.fadeAtMs - tail.currentPosition) / alignSpeed).toLong().coerceAtLeast(1)))
                }
                val exp = cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()
                if (main.playbackState == Player.STATE_READY && main.isPlaying && !tailDown() && abs(tail.currentPosition - cand.fadeAtMs) <= 25L && abs(main.currentPosition - exp) <= 25L) { beatPlan = cand; break }; rej = cand.fadeAtMs
            }
            tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch); if (tailDown()) { abort(); return@launch }; phase = Phase.BLENDING; onBlend(beatPlan)
            var fadeStart = beatPlan?.fadeAtMs ?: tail.currentPosition; var fadeWindow = beatPlan?.windowMs ?: minOf(if (plan.onBeat) AUTOMIX_FALLBACK_MS else plan.windowMs, durationMs - fadeStart)
            if (fadeWindow <= 0) { abort(); return@launch }; if (beatPlan == null) { baseSpeed = session.speed; tail.playbackParameters = session }
            var endBy = now() + (fadeWindow / baseSpeed).toLong() + 2_000L; var lastSync = now(); var speed = baseSpeed; var buf = false
            while (true) {
                if (main.playbackState != Player.STATE_READY || !main.isPlaying) { if (!buf) { buf = true; beatPlan = null; onBlend(null); baseSpeed = session.speed; speed = baseSpeed; tail.playbackParameters = session }; tailGain.setEnvelope(1f); mainGain.setEnvelope(0f); if (tailDown() || now() > endBy) break; delay(30L); continue }
                if (buf) { buf = false; fadeStart = tail.currentPosition; fadeWindow = minOf(AUTOMIX_FALLBACK_MS, durationMs - fadeStart); if (fadeWindow <= 0) break; endBy = now() + (fadeWindow / baseSpeed).toLong() + 2_000L }
                val p = ((tail.currentPosition - fadeStart).toFloat() / fadeWindow).coerceIn(0f, 1f); val (out, inc) = if (automix) automixGains(p, processedMatchDb(plan.rawMatchDb)) else Crossfade.gains(p); tailGain.setEnvelope(out); mainGain.setEnvelope(inc)
                val og = beatPlan?.outgoingGrid; val ig = beatPlan?.incomingGrid
                if (og != null && ig != null && now() - lastSync >= 250L) {
                    lastSync = now(); val mult = listOf(1.0, 2.0, 0.5).minBy { abs(ig.bpm * it / og.bpm - plan.tailSpeed) }
                    val inPh = ig.beatPhase(main.currentPosition.toDouble()).let { if (mult == 2.0) (it * 2) % 1.0 else it }; val outPh = og.beatPhase(tail.currentPosition.toDouble()).let { if (mult == 0.5) (it * 2) % 1.0 else it }
                    val target = baseSpeed * (1 + beatSyncCorrection(inPh, outPh)).toFloat(); if (abs(target - speed) > speed * 0.002f) { speed = target; tail.playbackParameters = PlaybackParameters(speed, session.pitch) }
                }
                if (inc >= 1f || tailDown() || now() > endBy) break; delay(30L)
            }
            abort()
        }
    }

    private fun readyPlan(plan: Transition, outEnd: Long, rej: Long): Transition? {
        val og = plan.outgoingGrid ?: return null; val ig = plan.incomingGrid ?: return null; val fadeAtMs = og.downbeatAtOrAfter(maxOf(tail.currentPosition - 25L, rej + 1))
        val bars = listOf(8, 4, 16).firstOrNull { val w = (it * og.barMs).toLong(); w in AutomixPlanner.MIN_WINDOW_MS..AutomixPlanner.MAX_WINDOW_MS && fadeAtMs + w <= outEnd } ?: return null
        val until = ((fadeAtMs - tail.currentPosition).coerceAtLeast(0) / plan.tailSpeed).toLong(); val proj = main.currentPosition + until
        val inStart = listOf(ig.downbeatAtOrBefore(proj), ig.downbeatAtOrAfter(proj)).filter { it >= maxOf(plan.incomingStartMs, until) && it <= AutomixPlanner.MAX_INTRO_SKIP_MS }.minByOrNull { abs(it - proj) } ?: return null
        return plan.copy(fadeAtMs = fadeAtMs, windowMs = (bars * og.barMs).toLong(), incomingStartMs = inStart, bars = bars)
    }
    companion object { const val AUTOMIX_FALLBACK_MS = 6_000L }
}
