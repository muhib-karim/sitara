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

/**
 * Studio-grade, zero-allocation real-time stereo PCM DSP stage combining:
 * 1. **Mid/Side Stereo Widening** (`width` in `0f..1f`) with **120 Hz Bass Mono-Lock** (cascaded
 *    1st-order high-pass filtering on the Side channel so sub-bass and kick drums remain tight and
 *    phase-coherent in the center while mids and highs open up).
 * 2. **Fletcher-Munson Acoustic Warmth** (`bassWarmth` in `0f..1f`): gentle 85 Hz low-shelf warmth
 *    and 10 kHz air-presence high-shelf that preserve vocal clarity around 1 kHz.
 * 3. **True-Peak Soft-Knee Analog Limiter**: C1-continuous `tanh` soft saturation above `-1.0 dBFS`
 *    (`0.891f`), guaranteeing widened and boosted peaks never clip harshly or exceed `1.0f`.
 *
 * All filter coefficients and delay lines live in primitive fields so [processStereo] and
 * [processStereoPcm16] perform zero heap allocations on the audio thread.
 */
class SpatialSoundstage {
    private var configuredSampleRate = 0
    private var configuredWarmth = -1f

    // 1st-order 120 Hz bilinear high-pass coefficients (cascaded twice on the Side channel).
    private var sideHpB0 = 1.0
    private var sideHpA1 = 0.0
    private var sideHp1X1 = 0.0
    private var sideHp1Y1 = 0.0
    private var sideHp2X1 = 0.0
    private var sideHp2Y1 = 0.0

    // Low-shelf (~85 Hz) RBJ biquad coefficients and Direct Form I delay states (L / R).
    private var lsB0 = 1.0
    private var lsB1 = 0.0
    private var lsB2 = 0.0
    private var lsA1 = 0.0
    private var lsA2 = 0.0
    private var lsLx1 = 0.0
    private var lsLx2 = 0.0
    private var lsLy1 = 0.0
    private var lsLy2 = 0.0
    private var lsRx1 = 0.0
    private var lsRx2 = 0.0
    private var lsRy1 = 0.0
    private var lsRy2 = 0.0

    // High-shelf (~10 kHz) RBJ biquad coefficients and Direct Form I delay states (L / R).
    private var hsActive = false
    private var hsB0 = 1.0
    private var hsB1 = 0.0
    private var hsB2 = 0.0
    private var hsA1 = 0.0
    private var hsA2 = 0.0
    private var hsLx1 = 0.0
    private var hsLx2 = 0.0
    private var hsLy1 = 0.0
    private var hsLy2 = 0.0
    private var hsRx1 = 0.0
    private var hsRx2 = 0.0
    private var hsRy1 = 0.0
    private var hsRy2 = 0.0

    /** Clears all internal filter states cleanly on track change or seek. */
    fun reset() {
        sideHp1X1 = 0.0
        sideHp1Y1 = 0.0
        sideHp2X1 = 0.0
        sideHp2Y1 = 0.0
        resetWarmthStates()
    }

    /**
     * Processes [frameCount] interleaved stereo float frames in place with zero heap allocations.
     * Passing `width = 0f` and `bassWarmth = 0f` is a bit-exact passthrough.
     */
    fun processStereo(
        samples: FloatArray,
        frameCount: Int,
        sampleRate: Int,
        width: Float,
        bassWarmth: Float,
    ) {
        if (frameCount <= 0 || sampleRate <= 0) return
        val w = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f
        val warmth = if (bassWarmth.isFinite()) bassWarmth.coerceIn(0f, 1f) else 0f
        if (w == 0f && warmth == 0f) return

        val frames = min(frameCount, samples.size / 2)
        if (frames <= 0) return

        ensureConfigured(sampleRate, warmth)

        val applyWidth = w > 0f
        val applyWarmth = warmth > 0f
        val lockDepth = if (applyWidth) min(1.0, w * MONO_LOCK_RAMP) else 0.0
        val sideGain = 1.0 + w * MAX_SIDE_BOOST

        for (frame in 0 until frames) {
            val idx = frame * 2
            val rawL = samples[idx]
            val rawR = samples[idx + 1]
            var left = if (rawL.isFinite()) rawL.toDouble() else 0.0
            var right = if (rawR.isFinite()) rawR.toDouble() else 0.0

            if (applyWidth) {
                val mid = 0.5 * (left + right)
                val side = 0.5 * (left - right)

                val hp1 = sideHpB0 * (side - sideHp1X1) + sideHpA1 * sideHp1Y1
                sideHp1X1 = side
                sideHp1Y1 = hp1

                val hp2 = sideHpB0 * (hp1 - sideHp2X1) + sideHpA1 * sideHp2Y1
                sideHp2X1 = hp1
                sideHp2Y1 = hp2

                val monoLockedSide = side + lockDepth * (hp2 - side)
                val widenedSide = monoLockedSide * sideGain
                left = mid + widenedSide
                right = mid - widenedSide
            }

            if (applyWarmth) {
                val lsL = lsB0 * left + lsB1 * lsLx1 + lsB2 * lsLx2 - lsA1 * lsLy1 - lsA2 * lsLy2
                lsLx2 = lsLx1
                lsLx1 = left
                lsLy2 = lsLy1
                lsLy1 = lsL
                left = lsL

                val lsR = lsB0 * right + lsB1 * lsRx1 + lsB2 * lsRx2 - lsA1 * lsRy1 - lsA2 * lsRy2
                lsRx2 = lsRx1
                lsRx1 = right
                lsRy2 = lsRy1
                lsRy1 = lsR
                right = lsR

                if (hsActive) {
                    val hsL = hsB0 * left + hsB1 * hsLx1 + hsB2 * hsLx2 - hsA1 * hsLy1 - hsA2 * hsLy2
                    hsLx2 = hsLx1
                    hsLx1 = left
                    hsLy2 = hsLy1
                    hsLy1 = hsL
                    left = hsL

                    val hsR = hsB0 * right + hsB1 * hsRx1 + hsB2 * hsRx2 - hsA1 * hsRy1 - hsA2 * hsRy2
                    hsRx2 = hsRx1
                    hsRx1 = right
                    hsRy2 = hsRy1
                    hsRy1 = hsR
                    right = hsR
                }
            }

            samples[idx] = softLimit(left).toFloat()
            samples[idx + 1] = softLimit(right).toFloat()
        }
    }

    /**
     * Processes [frameCount] interleaved 16-bit stereo PCM frames in place with zero heap allocations.
     * Passing `width = 0f` and `bassWarmth = 0f` is a bit-exact passthrough.
     */
    fun processStereoPcm16(
        samples: ShortArray,
        frameCount: Int,
        sampleRate: Int,
        width: Float,
        bassWarmth: Float,
    ) {
        if (frameCount <= 0 || sampleRate <= 0) return
        val w = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f
        val warmth = if (bassWarmth.isFinite()) bassWarmth.coerceIn(0f, 1f) else 0f
        if (w == 0f && warmth == 0f) return

        val frames = min(frameCount, samples.size / 2)
        if (frames <= 0) return

        ensureConfigured(sampleRate, warmth)

        val applyWidth = w > 0f
        val applyWarmth = warmth > 0f
        val lockDepth = if (applyWidth) min(1.0, w * MONO_LOCK_RAMP) else 0.0
        val sideGain = 1.0 + w * MAX_SIDE_BOOST

        for (frame in 0 until frames) {
            val idx = frame * 2
            var left = samples[idx] / PCM16_SCALE
            var right = samples[idx + 1] / PCM16_SCALE

            if (applyWidth) {
                val mid = 0.5 * (left + right)
                val side = 0.5 * (left - right)

                val hp1 = sideHpB0 * (side - sideHp1X1) + sideHpA1 * sideHp1Y1
                sideHp1X1 = side
                sideHp1Y1 = hp1

                val hp2 = sideHpB0 * (hp1 - sideHp2X1) + sideHpA1 * sideHp2Y1
                sideHp2X1 = hp1
                sideHp2Y1 = hp2

                val monoLockedSide = side + lockDepth * (hp2 - side)
                val widenedSide = monoLockedSide * sideGain
                left = mid + widenedSide
                right = mid - widenedSide
            }

            if (applyWarmth) {
                val lsL = lsB0 * left + lsB1 * lsLx1 + lsB2 * lsLx2 - lsA1 * lsLy1 - lsA2 * lsLy2
                lsLx2 = lsLx1
                lsLx1 = left
                lsLy2 = lsLy1
                lsLy1 = lsL
                left = lsL

                val lsR = lsB0 * right + lsB1 * lsRx1 + lsB2 * lsRx2 - lsA1 * lsRy1 - lsA2 * lsRy2
                lsRx2 = lsRx1
                lsRx1 = right
                lsRy2 = lsRy1
                lsRy1 = lsR
                right = lsR

                if (hsActive) {
                    val hsL = hsB0 * left + hsB1 * hsLx1 + hsB2 * hsLx2 - hsA1 * hsLy1 - hsA2 * hsLy2
                    hsLx2 = hsLx1
                    hsLx1 = left
                    hsLy2 = hsLy1
                    hsLy1 = hsL
                    left = hsL

                    val hsR = hsB0 * right + hsB1 * hsRx1 + hsB2 * hsRx2 - hsA1 * hsRy1 - hsA2 * hsRy2
                    hsRx2 = hsRx1
                    hsRx1 = right
                    hsRy2 = hsRy1
                    hsRy1 = hsR
                    right = hsR
                }
            }

            samples[idx] = (softLimit(left) * PCM16_SCALE).roundToInt().coerceIn(-32_768, 32_767).toShort()
            samples[idx + 1] = (softLimit(right) * PCM16_SCALE).roundToInt().coerceIn(-32_768, 32_767).toShort()
        }
    }

    private fun ensureConfigured(sampleRate: Int, warmth: Float) {
        if (sampleRate != configuredSampleRate) {
            reset()
            configuredSampleRate = sampleRate
            designSideHighPass(sampleRate)
            configuredWarmth = -1f
        }
        if (warmth != configuredWarmth) {
            configuredWarmth = warmth
            if (warmth == 0f) {
                resetWarmthStates()
                hsActive = false
            } else {
                designLowShelf(sampleRate, warmth * MAX_LOW_SHELF_DB)
                designHighShelf(sampleRate, warmth * MAX_HIGH_SHELF_DB)
            }
        }
    }

    private fun resetWarmthStates() {
        lsLx1 = 0.0
        lsLx2 = 0.0
        lsLy1 = 0.0
        lsLy2 = 0.0
        lsRx1 = 0.0
        lsRx2 = 0.0
        lsRy1 = 0.0
        lsRy2 = 0.0
        hsLx1 = 0.0
        hsLx2 = 0.0
        hsLy1 = 0.0
        hsLy2 = 0.0
        hsRx1 = 0.0
        hsRx2 = 0.0
        hsRy1 = 0.0
        hsRy2 = 0.0
    }

    private fun designSideHighPass(sampleRate: Int) {
        val cutoff = min(BASS_MONO_LOCK_HZ, sampleRate * MAX_CUTOFF_RATIO)
        val k = tan(PI * cutoff / sampleRate)
        sideHpB0 = 1.0 / (1.0 + k)
        sideHpA1 = (1.0 - k) / (1.0 + k)
    }

    // RBJ Audio EQ Cookbook low-shelf with S = 1 (maximally flat Butterworth shelf).
    private fun designLowShelf(sampleRate: Int, gainDb: Double) {
        val freq = min(LOW_SHELF_HZ, sampleRate * MAX_CUTOFF_RATIO)
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val twoSqrtAAlpha = sqrt(2.0 * a) * sinW0
        val aPlus1 = a + 1.0
        val aMinus1 = a - 1.0

        val a0 = aPlus1 + aMinus1 * cosW0 + twoSqrtAAlpha
        lsB0 = (a * (aPlus1 - aMinus1 * cosW0 + twoSqrtAAlpha)) / a0
        lsB1 = (2.0 * a * (aMinus1 - aPlus1 * cosW0)) / a0
        lsB2 = (a * (aPlus1 - aMinus1 * cosW0 - twoSqrtAAlpha)) / a0
        lsA1 = (-2.0 * (aMinus1 + aPlus1 * cosW0)) / a0
        lsA2 = (aPlus1 + aMinus1 * cosW0 - twoSqrtAAlpha) / a0
    }

    // RBJ Audio EQ Cookbook high-shelf with S = 1; bypassed when near/above Nyquist.
    private fun designHighShelf(sampleRate: Int, gainDb: Double) {
        if (HIGH_SHELF_HZ >= sampleRate * MAX_CUTOFF_RATIO) {
            hsActive = false
            return
        }
        hsActive = true
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * HIGH_SHELF_HZ / sampleRate
        val cosW0 = cos(w0)
        val sinW0 = sin(w0)
        val twoSqrtAAlpha = sqrt(2.0 * a) * sinW0
        val aPlus1 = a + 1.0
        val aMinus1 = a - 1.0

        val a0 = aPlus1 - aMinus1 * cosW0 + twoSqrtAAlpha
        hsB0 = (a * (aPlus1 + aMinus1 * cosW0 + twoSqrtAAlpha)) / a0
        hsB1 = (-2.0 * a * (aMinus1 + aPlus1 * cosW0)) / a0
        hsB2 = (a * (aPlus1 + aMinus1 * cosW0 - twoSqrtAAlpha)) / a0
        hsA1 = (2.0 * (aMinus1 - aPlus1 * cosW0)) / a0
        hsA2 = (aPlus1 - aMinus1 * cosW0 - twoSqrtAAlpha) / a0
    }

    internal fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = abs(x)
        if (ax <= LIMITER_THRESHOLD) return x
        val limited = LIMITER_THRESHOLD + LIMITER_HEADROOM * tanh((ax - LIMITER_THRESHOLD) / LIMITER_HEADROOM)
        return if (x >= 0.0) limited else -limited
    }

    private companion object {
        const val BASS_MONO_LOCK_HZ = 120.0
        const val LOW_SHELF_HZ = 85.0
        const val HIGH_SHELF_HZ = 10_000.0
        const val MAX_CUTOFF_RATIO = 0.45
        const val MAX_SIDE_BOOST = 0.80
        const val MONO_LOCK_RAMP = 4.0
        const val MAX_LOW_SHELF_DB = 4.5
        const val MAX_HIGH_SHELF_DB = 2.5
        const val LIMITER_THRESHOLD = 0.891 // -1.0 dBFS
        const val LIMITER_CEILING = 0.999
        const val LIMITER_HEADROOM = LIMITER_CEILING - LIMITER_THRESHOLD
        const val PCM16_SCALE = 32_768.0
    }
}
