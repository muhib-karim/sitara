package app.sitara.music.core.player

import app.sitara.music.core.model.Track
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

enum class CrossfadeCurve { LINEAR, EQUAL_POWER }

object Crossfade {
    const val PREPARE_LEAD_MS = 10_000L

    fun gains(progress: Float, curve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f)
        return when (curve) {
            CrossfadeCurve.LINEAR -> (1f - p) to p
            CrossfadeCurve.EQUAL_POWER -> cos(p * PI / 2).toFloat() to sin(p * PI / 2).toFloat()
        }
    }

    fun progress(positionMs: Long, durationMs: Long, windowMs: Long): Float {
        if (windowMs <= 0 || durationMs <= 0) return 0f
        val window = min(windowMs, durationMs)
        return ((positionMs - (durationMs - window)).toFloat() / window).coerceIn(0f, 1f)
    }

    fun shouldOverlap(windowMs: Long, current: Track, next: Track?, durationMs: Long, repeatOne: Boolean, pauseAtEnd: Boolean): Boolean =
        windowMs > 0 && next != null && !repeatOne && !pauseAtEnd && durationMs >= 2 * windowMs &&
            !(current.album.isNotBlank() && current.album == next.album)

    fun prepareAtMs(durationMs: Long, windowMs: Long): Long = (durationMs - windowMs - PREPARE_LEAD_MS).coerceAtLeast(0)
}

object Loudness {
    const val MAX_BOOST_DB = 6f
    const val PEAK_CEILING_DB = -1f

    fun gainDb(measuredLufs: Float, targetLufs: Float = -14f, truePeakDb: Float? = null): Float {
        val gain = min(targetLufs - measuredLufs, MAX_BOOST_DB)
        return if (truePeakDb == null) gain else min(gain, PEAK_CEILING_DB - truePeakDb)
    }

    fun dbToLinear(db: Float): Float = 10.0.pow(db / 20.0).toFloat()
}
