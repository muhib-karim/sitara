package app.sitara.music.core.player

import app.sitara.music.core.model.EqualiserSettings
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh

class Equaliser {
    @Volatile var settings = EqualiserSettings()
    @Volatile var trimDb = 0

    private var sampleRate = 0; private var channels = 0
    private val gainDb = DoubleArray(BANDS); private val running = BooleanArray(BANDS)
    private var levelDb = 0.0; private val coeffs = DoubleArray(BANDS * 5)
    private var memory = DoubleArray(0); private var frame = DoubleArray(0)
    private var limiterGain = 1.0; private var limiterRelease = 1.0

    val isUnity: Boolean get() = settings.isFlat && trimDb == 0 && levelDb == 0.0 && limiterGain == 1.0 && running.none { it }

    fun reset() { memory.fill(0.0); limiterGain = 1.0 }

    fun process(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (sampleRate != this.sampleRate || channels != this.channels) configure(sampleRate, channels)
        if (count == 0 || isUnity) return
        val target = settings; val step = 240.0 * 32 / sampleRate; val frames = count / channels; var start = 0
        while (start < frames) {
            val end = min(frames, start + 32)
            for (b in 0 until BANDS) {
                val wanted = if (target.enabled && EqualiserSettings.BAND_CENTRES_HZ[b] < 0.45 * sampleRate) target.bandsDb[b].toDouble() else 0.0
                if (gainDb[b] != wanted) {
                    gainDb[b] = approach(gainDb[b], wanted, step); design(b); running[b] = true
                } else if (wanted == 0.0 && running[b] && caughtUp(b)) {
                    running[b] = false; memory.fill(0.0, b * channels * 4, (b + 1) * channels * 4)
                }
            }
            val levelFrom = 10.0.pow(levelDb / 20)
            levelDb = approach(levelDb, trimDb + (if (target.enabled) target.preampDb.toDouble() else 0.0), step)
            val levelTo = 10.0.pow(levelDb / 20)
            for (f in start until end) {
                val level = levelFrom + (levelTo - levelFrom) * (f - start + 1) / (end - start)
                var peak = 0.0
                for (c in 0 until channels) {
                    var x = samples[f * channels + c] * level
                    for (b in 0 until BANDS) if (running[b]) x = filter(b, c, x)
                    frame[c] = x; peak = max(peak, abs(x))
                }
                if (peak * limiterGain > 0.99) limiterGain = 0.99 / peak
                for (c in 0 until channels) samples[f * channels + c] = (frame[c] * limiterGain).toFloat()
                limiterGain = min(1.0, limiterGain * limiterRelease)
            }
            start = end
        }
    }

    private fun configure(sampleRate: Int, channels: Int) {
        this.sampleRate = sampleRate; this.channels = channels
        memory = DoubleArray(BANDS * channels * 4); frame = DoubleArray(channels)
        limiterGain = 1.0; limiterRelease = 10.0.pow(40.0 / 20 / sampleRate)
        for (b in 0 until BANDS) if (running[b]) design(b)
    }

    private fun caughtUp(b: Int) = (b * channels until (b + 1) * channels).all {
        val m = it * 4; abs(memory[m] - memory[m + 2]) + abs(memory[m + 1] - memory[m + 3]) < 1e-7
    }

    private fun design(b: Int) {
        val a = 10.0.pow(gainDb[b] / 40); val w0 = 2 * PI * EqualiserSettings.BAND_CENTRES_HZ[b] / sampleRate
        val alpha = sin(w0) / (2 * Q); val a0 = 1 + alpha / a; val k = b * 5
        coeffs[k] = (1 + alpha * a) / a0; coeffs[k + 1] = -2 * cos(w0) / a0; coeffs[k + 2] = (1 - alpha * a) / a0
        coeffs[k + 3] = coeffs[k + 1]; coeffs[k + 4] = (1 - alpha / a) / a0
    }

    private fun filter(b: Int, c: Int, x: Double): Double {
        val m = (b * channels + c) * 4; val k = b * 5
        val y = coeffs[k] * x + coeffs[k + 1] * memory[m] + coeffs[k + 2] * memory[m + 1] - coeffs[k + 3] * memory[m + 2] - coeffs[k + 4] * memory[m + 3]
        memory[m + 1] = memory[m]; memory[m] = x; memory[m + 3] = memory[m + 2]; memory[m + 2] = y
        return y
    }

    private fun approach(from: Double, to: Double, step: Double) = if (abs(to - from) <= step) to else from + step * if (to > from) 1 else -1

    private companion object {
        const val BANDS = EqualiserSettings.BAND_COUNT
        val Q = 1 / (2 * sinh(ln(2.0) / 2))
    }
}
