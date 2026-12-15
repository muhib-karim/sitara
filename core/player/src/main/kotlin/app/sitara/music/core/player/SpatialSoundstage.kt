package app.sitara.music.core.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

class SpatialSoundstage {
    private var configuredRate = 0; private var configuredWarmth = -1f
    private var hpB0 = 1.0; private var hpA1 = 0.0
    private var hp1X1 = 0.0; private var hp1Y1 = 0.0; private var hp2X1 = 0.0; private var hp2Y1 = 0.0
    private val lowShelf = StereoBiquad(); private val highShelf = StereoBiquad(); private var hsActive = false

    fun reset() { hp1X1 = 0.0; hp1Y1 = 0.0; hp2X1 = 0.0; hp2Y1 = 0.0; lowShelf.reset(); highShelf.reset() }

    fun processStereo(samples: FloatArray, frameCount: Int, sampleRate: Int, width: Float, bassWarmth: Float) = processFrames(
        frameCount, samples.size / 2, sampleRate, width, bassWarmth,
        read = { i -> samples[i].let { if (it.isFinite()) it.toDouble() else 0.0 } },
        write = { i, v -> samples[i] = softLimit(v).toFloat() },
    )

    fun processStereoPcm16(samples: ShortArray, frameCount: Int, sampleRate: Int, width: Float, bassWarmth: Float) = processFrames(
        frameCount, samples.size / 2, sampleRate, width, bassWarmth,
        read = { samples[it] / 32_768.0 },
        write = { i, v -> samples[i] = (softLimit(v) * 32_768.0).roundToInt().coerceIn(-32_768, 32_767).toShort() },
    )

    private inline fun processFrames(frameCount: Int, maxFrames: Int, sampleRate: Int, width: Float, bassWarmth: Float, read: (Int) -> Double, write: (Int, Double) -> Unit) {
        if (frameCount <= 0 || sampleRate <= 0) return
        val w = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f
        val warmth = if (bassWarmth.isFinite()) bassWarmth.coerceIn(0f, 1f) else 0f
        val frames = min(frameCount, maxFrames)
        if ((w == 0f && warmth == 0f) || frames <= 0) return
        ensureConfigured(sampleRate, warmth)
        val lockDepth = if (w > 0f) min(1.0, w * 4.0) else 0.0; val sideGain = 1.0 + w * 0.80
        for (f in 0 until frames) {
            val idx = f * 2; var l = read(idx); var r = read(idx + 1)
            if (w > 0f) {
                val mid = 0.5 * (l + r); val side = 0.5 * (l - r)
                val hp1 = hpB0 * (side - hp1X1) + hpA1 * hp1Y1; hp1X1 = side; hp1Y1 = hp1
                val hp2 = hpB0 * (hp1 - hp2X1) + hpA1 * hp2Y1; hp2X1 = hp1; hp2Y1 = hp2
                val ws = (side + lockDepth * (hp2 - side)) * sideGain
                l = mid + ws; r = mid - ws
            }
            if (warmth > 0f) {
                l = lowShelf.processL(l); r = lowShelf.processR(r)
                if (hsActive) { l = highShelf.processL(l); r = highShelf.processR(r) }
            }
            write(idx, l); write(idx + 1, r)
        }
    }

    private fun ensureConfigured(sampleRate: Int, warmth: Float) {
        if (sampleRate != configuredRate) {
            reset(); configuredRate = sampleRate
            val k = tan(PI * min(120.0, sampleRate * 0.45) / sampleRate)
            hpB0 = 1.0 / (1.0 + k); hpA1 = (1.0 - k) / (1.0 + k); configuredWarmth = -1f
        }
        if (warmth != configuredWarmth) {
            configuredWarmth = warmth
            if (warmth == 0f) {
                lowShelf.reset(); highShelf.reset(); hsActive = false
            } else {
                lowShelf.designShelf(sampleRate, min(85.0, sampleRate * 0.45), warmth * 4.5, false)
                hsActive = 10_000.0 < sampleRate * 0.45
                if (hsActive) highShelf.designShelf(sampleRate, 10_000.0, warmth * 2.5, true)
            }
        }
    }

    internal fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = abs(x)
        if (ax <= 0.891) return x
        val lim = 0.891 + (0.999 - 0.891) * tanh((ax - 0.891) / (0.999 - 0.891))
        return if (x >= 0.0) lim else -lim
    }

    private class StereoBiquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
        private var lx1 = 0.0; private var lx2 = 0.0; private var ly1 = 0.0; private var ly2 = 0.0
        private var rx1 = 0.0; private var rx2 = 0.0; private var ry1 = 0.0; private var ry2 = 0.0

        fun reset() { lx1 = 0.0; lx2 = 0.0; ly1 = 0.0; ly2 = 0.0; rx1 = 0.0; rx2 = 0.0; ry1 = 0.0; ry2 = 0.0 }

        fun processL(x: Double) = (b0 * x + b1 * lx1 + b2 * lx2 - a1 * ly1 - a2 * ly2).also { lx2 = lx1; lx1 = x; ly2 = ly1; ly1 = it }

        fun processR(x: Double) = (b0 * x + b1 * rx1 + b2 * rx2 - a1 * ry1 - a2 * ry2).also { rx2 = rx1; rx1 = x; ry2 = ry1; ry1 = it }

        fun designShelf(sampleRate: Int, freq: Double, gainDb: Double, high: Boolean) {
            val a = 10.0.pow(gainDb / 40.0); val w0 = 2.0 * PI * freq / sampleRate; val cosW0 = cos(w0)
            val twoSqrtAAlpha = sqrt(2.0 * a) * sin(w0); val ap1 = a + 1.0; val am1 = a - 1.0; val s = if (high) -1.0 else 1.0
            val a0 = ap1 + s * am1 * cosW0 + twoSqrtAAlpha
            b0 = (a * (ap1 - s * am1 * cosW0 + twoSqrtAAlpha)) / a0; b1 = (2.0 * s * a * (am1 - s * ap1 * cosW0)) / a0
            b2 = (a * (ap1 - s * am1 * cosW0 - twoSqrtAAlpha)) / a0; a1 = (-2.0 * s * (am1 + s * ap1 * cosW0)) / a0
            a2 = (ap1 + s * am1 * cosW0 - twoSqrtAAlpha) / a0
        }
    }
}
