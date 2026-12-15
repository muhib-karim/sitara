package app.sitara.music.core.player.automix

import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.player.Crossfade
import app.sitara.music.core.player.Loudness
import kotlin.math.abs
import kotlin.math.floor

data class Transition(
    val fadeAtMs: Long,
    val windowMs: Long,
    val incomingStartMs: Long,
    val tailSpeed: Float,
    val matchDb: Float,
    val onBeat: Boolean,
    val bars: Int = 0,
    val outgoingGrid: BeatGrid? = null,
    val incomingGrid: BeatGrid? = null,
    val rawMatchDb: Float = matchDb,
)

object AutomixPlanner {
    const val MIN_WINDOW_MS = 6_000L
    const val MAX_WINDOW_MS = 16_000L
    const val UNMATCHED_WINDOW_MS = 8_000L
    const val MAX_INTRO_SKIP_MS = 8_000L
    const val MAX_STRETCH = 0.08
    const val MAX_MATCH_DB = 6f
    private const val ONSET_SLACK_MS = 30L

    fun plan(outgoing: SongBeats?, outDurationMs: Long, incoming: SongBeats?, fallbackWindowMs: Long): Transition {
        val outro = outgoing?.outro
        val intro = incoming?.intro
        val rawMatchDb = if (outro != null && intro != null) outro.loudnessDb - intro.loudnessDb else 0f
        val matchDb = rawMatchDb.coerceIn(-MAX_MATCH_DB, MAX_MATCH_DB)
        val fallback = Transition(
            (outDurationMs - fallbackWindowMs).coerceAtLeast(0), fallbackWindowMs.coerceAtMost(outDurationMs),
            0, 1f, matchDb, onBeat = false, rawMatchDb = rawMatchDb,
        )
        val outGrid = outro?.grid?.takeIf { it.confidence >= BeatTracker.MIN_CONFIDENCE } ?: return fallback
        val inGrid = intro?.grid?.takeIf { it.confidence >= BeatTracker.MIN_CONFIDENCE } ?: return fallback
        val stretch = listOf(1.0, 2.0, 0.5).map { inGrid.bpm * it / outGrid.bpm }.minBy { abs(it - 1) }
        if (abs(stretch - 1) > MAX_STRETCH) return fallback
        val bars = listOf(8, 4, 16).firstOrNull { (it * outGrid.barMs).toLong() in MIN_WINDOW_MS..MAX_WINDOW_MS } ?: return fallback
        val windowMs = (bars * outGrid.barMs).toLong()
        val fadeAtMs = outGrid.downbeatAtOrBefore(minOf(outro.lastSoundMs, outDurationMs) - windowMs)
        if (fadeAtMs <= 0 || fadeAtMs + windowMs > outDurationMs) return fallback
        val start = inGrid.downbeatAtOrAfter((intro.firstSoundMs - ONSET_SLACK_MS).coerceAtLeast(0))
            .let { if (it > MAX_INTRO_SKIP_MS) inGrid.downbeatAtOrAfter(0) else it }
        return Transition(
            fadeAtMs, windowMs, if (start > MAX_INTRO_SKIP_MS) 0 else start, stretch.toFloat(), matchDb, onBeat = true,
            bars = bars, outgoingGrid = outGrid, incomingGrid = inGrid, rawMatchDb = rawMatchDb,
        )
    }
}

fun automixGains(progress: Float, matchDb: Float): Pair<Float, Float> {
    val p = progress.coerceIn(0f, 1f)
    val (out, incoming) = Crossfade.gains(p)
    return if (matchDb >= 0f) {
        val share = (p / 0.5f).coerceAtMost(1f)
        out * Loudness.dbToLinear(-matchDb * share * share * (3 - 2 * share)) to incoming
    } else {
        out to incoming * Loudness.dbToLinear(matchDb * (1 - p))
    }
}

fun beatSyncCorrection(incomingPhase: Double, outgoingPhase: Double): Double {
    var error = incomingPhase - outgoingPhase
    error -= floor(error + 0.5)
    return (error * SYNC_GAIN).coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION)
}

const val MAX_SYNC_CORRECTION = 0.03
private const val SYNC_GAIN = 0.2

internal fun residualMatchDb(rawDifferenceDb: Float, outgoingGainDb: Float, incomingGainDb: Float): Float =
    (rawDifferenceDb + outgoingGainDb - incomingGainDb).coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB)
