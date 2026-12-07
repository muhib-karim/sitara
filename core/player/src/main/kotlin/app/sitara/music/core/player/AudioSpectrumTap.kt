package app.sitara.music.core.player

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Immutable real-time spectrum snapshot emitted by [AudioSpectrumTap].
 * Every energy value is normalized to `0f..1f`.
 */
data class SpectrumFrame(
    val bands: List<Float>,
    val bass: Float,
    val mid: Float,
    val treble: Float,
    val rms: Float,
) {
    companion object {
        fun silent(bandCount: Int): SpectrumFrame = SpectrumFrame(
            bands = List(bandCount) { 0f },
            bass = 0f,
            mid = 0f,
            treble = 0f,
            rms = 0f,
        )
    }
}

/**
 * Zero-permission real-time PCM audio spectrum analyzer for Sitara's Ambient Orbital Canvas and
 * visualizers — operates directly on decoded PCM buffers with zero `RECORD_AUDIO` permission.
 *
 * Uses a zero-allocation 256-point Radix-2 Cooley-Tukey FFT with Hann windowing and precomputed
 * bit-reversal and twiddle lookup tables, maps FFT bins logarithmically across [bandCount]
 * perceptual bands (40 Hz – 16 kHz), and applies exponential attack/release ballistics
 * (attack `0.65f`, release `0.22f`) normalized to `0f..1f`.
 */
class AudioSpectrumTap(
    val bandCount: Int = DEFAULT_BAND_COUNT,
) {
    init {
        require(bandCount > 0) { "bandCount must be positive: $bandCount" }
    }

    private val lock = Any()
    private val _spectrum = MutableStateFlow(SpectrumFrame.silent(bandCount))

    /** Latest immutable spectrum snapshot safe to collect on any thread or Compose UI. */
    val spectrum: StateFlow<SpectrumFrame> = _spectrum.asStateFlow()

    /** True only while at least one UI surface is actively collecting [spectrum], keeping background CPU at zero. */
    val hasSubscribers: Boolean get() = _spectrum.subscriptionCount.value > 0

    // Pre-allocated FFT and DSP working buffers (zero heap allocations inside analysis).
    private val ringBuffer = FloatArray(FFT_SIZE)
    private var writePos = 0
    private val hannWindow = FloatArray(FFT_SIZE) { i ->
        (0.5 - 0.5 * cos(2.0 * PI * i / FFT_SIZE)).toFloat()
    }
    private val bitReversed = IntArray(FFT_SIZE) { i -> reverseBits(i, FFT_LOG2) }
    private val twiddleRe = FloatArray(FFT_SIZE / 2) { k ->
        cos(-2.0 * PI * k / FFT_SIZE).toFloat()
    }
    private val twiddleIm = FloatArray(FFT_SIZE / 2) { k ->
        sin(-2.0 * PI * k / FFT_SIZE).toFloat()
    }
    private val fftRe = FloatArray(FFT_SIZE)
    private val fftIm = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(FFT_SIZE / 2 + 1)

    private var configuredSampleRate = 0
    private val bandStartBin = IntArray(bandCount)
    private val bandEndBin = IntArray(bandCount)
    private val smoothedBands = FloatArray(bandCount)

    private var smoothedBass = 0f
    private var smoothedMid = 0f
    private var smoothedTreble = 0f
    private var smoothedRms = 0f

    private val bassEnd: Int = if (bandCount >= 3) {
        (bandCount * BASS_BAND_SHARE).roundToInt().coerceIn(1, bandCount - 2)
    } else {
        1
    }
    private val midEnd: Int = if (bandCount >= 3) {
        (bandCount * MID_END_SHARE).roundToInt().coerceIn(bassEnd + 1, bandCount - 1)
    } else {
        bandCount
    }

    /** Feeds [count] interleaved 16-bit PCM samples (`channels` per frame) at [sampleRate] Hz. */
    fun feedPcm16(samples: ShortArray, count: Int, channels: Int, sampleRate: Int) {
        if (count <= 0 || channels <= 0 || sampleRate <= 0) return
        val safeCount = min(count, samples.size)
        val frames = safeCount / channels
        if (frames <= 0) return

        val invChannels = 1f / channels
        var frameToPublish: SpectrumFrame? = null
        synchronized(lock) {
            ensureConfigured(sampleRate)
            var analyzed = false
            for (f in 0 until frames) {
                val base = f * channels
                var mono = 0f
                for (c in 0 until channels) {
                    mono += samples[base + c] * INV_PCM16_SCALE
                }
                ringBuffer[writePos++] = mono * invChannels
                if (writePos == FFT_SIZE) {
                    analyzeWindow()
                    writePos = 0
                    analyzed = true
                }
            }
            if (analyzed) {
                frameToPublish = snapshotLocked()
            }
        }
        frameToPublish?.let { _spectrum.value = it }
    }

    /** Feeds [count] interleaved float PCM samples (`channels` per frame) at [sampleRate] Hz. */
    fun feedFloat(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (count <= 0 || channels <= 0 || sampleRate <= 0) return
        val safeCount = min(count, samples.size)
        val frames = safeCount / channels
        if (frames <= 0) return

        val invChannels = 1f / channels
        var frameToPublish: SpectrumFrame? = null
        synchronized(lock) {
            ensureConfigured(sampleRate)
            var analyzed = false
            for (f in 0 until frames) {
                val base = f * channels
                var mono = 0f
                for (c in 0 until channels) {
                    val s = samples[base + c]
                    if (s.isFinite()) mono += s
                }
                ringBuffer[writePos++] = mono * invChannels
                if (writePos == FFT_SIZE) {
                    analyzeWindow()
                    writePos = 0
                    analyzed = true
                }
            }
            if (analyzed) {
                frameToPublish = snapshotLocked()
            }
        }
        frameToPublish?.let { _spectrum.value = it }
    }

    /** Resets accumulation buffers, smoothed ballistics, and emits a silent [SpectrumFrame]. */
    fun reset() {
        val silent = SpectrumFrame.silent(bandCount)
        synchronized(lock) {
            ringBuffer.fill(0f)
            writePos = 0
            smoothedBands.fill(0f)
            smoothedBass = 0f
            smoothedMid = 0f
            smoothedTreble = 0f
            smoothedRms = 0f
        }
        _spectrum.value = silent
    }

    private fun ensureConfigured(sampleRate: Int) {
        if (sampleRate == configuredSampleRate) return
        configuredSampleRate = sampleRate
        val nyquist = sampleRate * 0.5
        val maxHz = min(MAX_HZ, nyquist * 0.96).coerceAtLeast(MIN_HZ + 1.0)
        val minHz = min(MIN_HZ, maxHz * 0.5)
        val ratio = maxHz / minHz
        val maxBin = FFT_SIZE / 2

        for (b in 0 until bandCount) {
            val fLo = minHz * ratio.pow(b.toDouble() / bandCount)
            val fHi = minHz * ratio.pow((b + 1).toDouble() / bandCount)
            val lo = max(1, floor(fLo * FFT_SIZE / sampleRate).toInt()).coerceAtMost(maxBin)
            val hi = max(lo, min(maxBin, ceil(fHi * FFT_SIZE / sampleRate).toInt()))
            bandStartBin[b] = lo
            bandEndBin[b] = hi
        }
    }

    private fun analyzeWindow() {
        var sumSq = 0.0
        for (i in 0 until FFT_SIZE) {
            val s = ringBuffer[i]
            sumSq += s.toDouble() * s.toDouble()
            val dst = bitReversed[i]
            fftRe[dst] = s * hannWindow[i]
            fftIm[dst] = 0f
        }

        // In-place 256-point Radix-2 Cooley-Tukey DIT FFT using precomputed twiddle factors.
        var halfSize = 1
        var step = FFT_SIZE shr 1
        while (halfSize < FFT_SIZE) {
            val size = halfSize shl 1
            var start = 0
            while (start < FFT_SIZE) {
                var twiddleIndex = 0
                for (k in 0 until halfSize) {
                    val a = start + k
                    val b = a + halfSize
                    val wRe = twiddleRe[twiddleIndex]
                    val wIm = twiddleIm[twiddleIndex]
                    val tRe = fftRe[b] * wRe - fftIm[b] * wIm
                    val tIm = fftRe[b] * wIm + fftIm[b] * wRe
                    fftRe[b] = fftRe[a] - tRe
                    fftIm[b] = fftIm[a] - tIm
                    fftRe[a] += tRe
                    fftIm[a] += tIm
                    twiddleIndex += step
                }
                start += size
            }
            halfSize = size
            step = step shr 1
        }

        val half = FFT_SIZE / 2
        for (k in 0..half) {
            val re = fftRe[k]
            val im = fftIm[k]
            magnitudes[k] = sqrt(re * re + im * im) * MAGNITUDE_SCALE
        }

        var bassSumSq = 0.0
        var bassCount = 0
        var midSumSq = 0.0
        var midCount = 0
        var trebleSumSq = 0.0
        var trebleCount = 0

        for (b in 0 until bandCount) {
            var peak = 0f
            val lo = bandStartBin[b]
            val hi = bandEndBin[b]
            for (k in lo..hi) {
                val m = magnitudes[k]
                if (m > peak) peak = m
            }
            val target = magnitudeToUnit(peak)
            smoothedBands[b] = smooth(smoothedBands[b], target)

            val sq = target.toDouble() * target.toDouble()
            when {
                bandCount == 1 -> {
                    bassSumSq += sq
                    bassCount++
                    midSumSq += sq
                    midCount++
                    trebleSumSq += sq
                    trebleCount++
                }
                bandCount == 2 -> {
                    if (b == 0) {
                        bassSumSq += sq
                        bassCount++
                    } else {
                        trebleSumSq += sq
                        trebleCount++
                    }
                    midSumSq += sq
                    midCount++
                }
                b < bassEnd -> {
                    bassSumSq += sq
                    bassCount++
                }
                b < midEnd -> {
                    midSumSq += sq
                    midCount++
                }
                else -> {
                    trebleSumSq += sq
                    trebleCount++
                }
            }
        }

        val targetBass = if (bassCount > 0) sqrt(bassSumSq / bassCount).toFloat() else 0f
        val targetMid = if (midCount > 0) sqrt(midSumSq / midCount).toFloat() else 0f
        val targetTreble = if (trebleCount > 0) sqrt(trebleSumSq / trebleCount).toFloat() else 0f
        val targetRms = sqrt(sumSq / FFT_SIZE).toFloat().coerceIn(0f, 1f)

        smoothedBass = smooth(smoothedBass, targetBass)
        smoothedMid = smooth(smoothedMid, targetMid)
        smoothedTreble = smooth(smoothedTreble, targetTreble)
        smoothedRms = smooth(smoothedRms, targetRms)
    }

    private fun magnitudeToUnit(magnitude: Float): Float {
        if (!magnitude.isFinite() || magnitude <= NOISE_FLOOR_LINEAR) return 0f
        val db = 20.0 * log10(magnitude.toDouble())
        return ((db - NOISE_FLOOR_DB) / -NOISE_FLOOR_DB).toFloat().coerceIn(0f, 1f)
    }

    private fun smooth(current: Float, target: Float): Float {
        val safeTarget = if (target.isFinite()) target.coerceIn(0f, 1f) else 0f
        val coeff = if (safeTarget >= current) ATTACK else RELEASE
        val next = current + coeff * (safeTarget - current)
        return if (next < SILENCE_SNAP) 0f else next.coerceIn(0f, 1f)
    }

    private fun snapshotLocked(): SpectrumFrame = SpectrumFrame(
        bands = List(bandCount) { smoothedBands[it] },
        bass = smoothedBass,
        mid = smoothedMid,
        treble = smoothedTreble,
        rms = smoothedRms,
    )

    companion object {
        const val DEFAULT_BAND_COUNT = 24
        const val FFT_SIZE = 256
        private const val FFT_LOG2 = 8
        private const val MIN_HZ = 40.0
        private const val MAX_HZ = 16_000.0
        private const val BASS_BAND_SHARE = 0.30f
        private const val MID_END_SHARE = 0.70f
        private const val ATTACK = 0.65f
        private const val RELEASE = 0.22f
        private const val NOISE_FLOOR_DB = -60.0
        private const val NOISE_FLOOR_LINEAR = 1e-3f
        private const val SILENCE_SNAP = 1e-5f
        private const val MAGNITUDE_SCALE = 4f / FFT_SIZE
        private const val INV_PCM16_SCALE = 1f / 32_768f

        private fun reverseBits(value: Int, bits: Int): Int {
            var v = value
            var result = 0
            for (i in 0 until bits) {
                result = (result shl 1) or (v and 1)
                v = v ushr 1
            }
            return result
        }
    }
}
