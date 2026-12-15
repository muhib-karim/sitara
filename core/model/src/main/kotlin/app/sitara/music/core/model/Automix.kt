package app.sitara.music.core.model

import kotlin.math.ceil
import kotlin.math.floor

data class BeatGrid(val bpm: Double, val downbeatMs: Long, val confidence: Float) {
    val beatMs: Double get() = 60_000.0 / bpm
    val barMs: Double get() = 4 * beatMs

    fun downbeatAtOrAfter(ms: Long): Long = (downbeatMs + ceil((ms - downbeatMs) / barMs - EPSILON) * barMs).toLong()
    fun downbeatAtOrBefore(ms: Long): Long = (downbeatMs + floor((ms - downbeatMs) / barMs + EPSILON) * barMs).toLong()
    fun beatPhase(ms: Double): Double = ((ms - downbeatMs) / beatMs).let { it - floor(it) }

    private companion object {
        const val EPSILON = 1e-6
    }
}

data class SongBeats(val trackId: String, val intro: RegionBeats? = null, val outro: RegionBeats? = null)
data class RegionBeats(val grid: BeatGrid?, val loudnessDb: Float, val firstSoundMs: Long, val lastSoundMs: Long)
data class AutomixBlend(val fromBpm: Int, val toBpm: Int, val bars: Int)
