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

data class SpectrumFrame(val bands: List<Float>, val bass: Float, val mid: Float, val treble: Float, val rms: Float) {
    companion object {
        fun silent(bandCount: Int): SpectrumFrame = SpectrumFrame(List(bandCount) { 0f }, 0f, 0f, 0f, 0f)
    }
}

class AudioSpectrumTap(val bandCount: Int = DEFAULT_BAND_COUNT) {
    init { require(bandCount > 0) { "bandCount must be positive: $bandCount" } }

    private val lock = Any()
    private val _spectrum = MutableStateFlow(SpectrumFrame.silent(bandCount))
    val spectrum: StateFlow<SpectrumFrame> = _spectrum.asStateFlow()
    val hasSubscribers: Boolean get() = _spectrum.subscriptionCount.value > 0

    private val ringBuffer = FloatArray(FFT_SIZE)
    private var writePos = 0
    private val hannWindow = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / FFT_SIZE)).toFloat() }
    private val bitReversed = IntArray(FFT_SIZE) { v -> var x = v; var r = 0; repeat(8) { r = (r shl 1) or (x and 1); x = x ushr 1 }; r }
    private val twiddleRe = FloatArray(FFT_SIZE / 2) { cos(-2.0 * PI * it / FFT_SIZE).toFloat() }
    private val twiddleIm = FloatArray(FFT_SIZE / 2) { sin(-2.0 * PI * it / FFT_SIZE).toFloat() }
    private val fftRe = FloatArray(FFT_SIZE); private val fftIm = FloatArray(FFT_SIZE); private val magnitudes = FloatArray(FFT_SIZE / 2 + 1)
    private var configuredRate = 0
    private val bandStartBin = IntArray(bandCount); private val bandEndBin = IntArray(bandCount); private val smoothedBands = FloatArray(bandCount)
    private var smoothedBass = 0f; private var smoothedMid = 0f; private var smoothedTreble = 0f; private var smoothedRms = 0f
    private val bassEnd = if (bandCount >= 3) (bandCount * 0.30f).roundToInt().coerceIn(1, bandCount - 2) else 1
    private val midEnd = if (bandCount >= 3) (bandCount * 0.70f).roundToInt().coerceIn(bassEnd + 1, bandCount - 1) else bandCount

    fun feedPcm16(samples: ShortArray, count: Int, channels: Int, sampleRate: Int) =
        feedSamples(count, samples.size, channels, sampleRate) { samples[it] * (1f / 32_768f) }

    fun feedFloat(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) =
        feedSamples(count, samples.size, channels, sampleRate) { samples[it].let { s -> if (s.isFinite()) s else 0f } }

    private inline fun feedSamples(count: Int, maxSize: Int, channels: Int, sampleRate: Int, read: (Int) -> Float) {
        if (count <= 0 || channels <= 0 || sampleRate <= 0) return
        val frames = min(count, maxSize) / channels
        if (frames <= 0) return
        val invCh = 1f / channels
        synchronized(lock) {
            ensureConfigured(sampleRate)
            var analyzed = false
            for (f in 0 until frames) {
                var mono = 0f; val base = f * channels
                for (c in 0 until channels) mono += read(base + c)
                ringBuffer[writePos++] = mono * invCh
                if (writePos == FFT_SIZE) { analyzeWindow(); writePos = 0; analyzed = true }
            }
            if (analyzed) SpectrumFrame(List(bandCount) { smoothedBands[it] }, smoothedBass, smoothedMid, smoothedTreble, smoothedRms) else null
        }?.let { _spectrum.value = it }
    }

    fun reset() {
        val silent = SpectrumFrame.silent(bandCount)
        synchronized(lock) { ringBuffer.fill(0f); writePos = 0; smoothedBands.fill(0f); smoothedBass = 0f; smoothedMid = 0f; smoothedTreble = 0f; smoothedRms = 0f }
        _spectrum.value = silent
    }

    private fun ensureConfigured(sampleRate: Int) {
        if (sampleRate == configuredRate) return
        configuredRate = sampleRate
        val maxHz = min(16_000.0, sampleRate * 0.48).coerceAtLeast(41.0); val minHz = min(40.0, maxHz * 0.5)
        val ratio = maxHz / minHz; val maxBin = FFT_SIZE / 2
        for (b in 0 until bandCount) {
            val lo = max(1, floor(minHz * ratio.pow(b.toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt()).coerceAtMost(maxBin)
            bandStartBin[b] = lo
            bandEndBin[b] = max(lo, min(maxBin, ceil(minHz * ratio.pow((b + 1).toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt()))
        }
    }

    private fun analyzeWindow() {
        var sumSq = 0.0
        for (i in 0 until FFT_SIZE) {
            val s = ringBuffer[i]; sumSq += s.toDouble() * s.toDouble()
            val dst = bitReversed[i]; fftRe[dst] = s * hannWindow[i]; fftIm[dst] = 0f
        }
        var half = 1; var step = FFT_SIZE shr 1
        while (half < FFT_SIZE) {
            val size = half shl 1; var start = 0
            while (start < FFT_SIZE) {
                var tw = 0
                for (k in 0 until half) {
                    val a = start + k; val b = a + half; val wRe = twiddleRe[tw]; val wIm = twiddleIm[tw]
                    val tRe = fftRe[b] * wRe - fftIm[b] * wIm; val tIm = fftRe[b] * wIm + fftIm[b] * wRe
                    fftRe[b] = fftRe[a] - tRe; fftIm[b] = fftIm[a] - tIm; fftRe[a] += tRe; fftIm[a] += tIm; tw += step
                }
                start += size
            }
            half = size; step = step shr 1
        }
        val scale = 4f / FFT_SIZE
        for (k in 0..FFT_SIZE / 2) magnitudes[k] = sqrt(fftRe[k] * fftRe[k] + fftIm[k] * fftIm[k]) * scale
        var bassSq = 0.0; var bassN = 0; var midSq = 0.0; var midN = 0; var trebleSq = 0.0; var trebleN = 0
        for (b in 0 until bandCount) {
            var peak = 0f
            for (k in bandStartBin[b]..bandEndBin[b]) if (magnitudes[k] > peak) peak = magnitudes[k]
            val target = if (!peak.isFinite() || peak <= 1e-3f) 0f else ((20.0 * log10(peak.toDouble()) + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
            smoothedBands[b] = smooth(smoothedBands[b], target)
            val sq = target.toDouble() * target.toDouble()
            when {
                bandCount == 1 -> { bassSq += sq; bassN++; midSq += sq; midN++; trebleSq += sq; trebleN++ }
                bandCount == 2 -> { if (b == 0) { bassSq += sq; bassN++ } else { trebleSq += sq; trebleN++ }; midSq += sq; midN++ }
                b < bassEnd -> { bassSq += sq; bassN++ }
                b < midEnd -> { midSq += sq; midN++ }
                else -> { trebleSq += sq; trebleN++ }
            }
        }
        smoothedBass = smooth(smoothedBass, if (bassN > 0) sqrt(bassSq / bassN).toFloat() else 0f)
        smoothedMid = smooth(smoothedMid, if (midN > 0) sqrt(midSq / midN).toFloat() else 0f)
        smoothedTreble = smooth(smoothedTreble, if (trebleN > 0) sqrt(trebleSq / trebleN).toFloat() else 0f)
        smoothedRms = smooth(smoothedRms, sqrt(sumSq / FFT_SIZE).toFloat().coerceIn(0f, 1f))
    }

    private fun smooth(current: Float, target: Float): Float {
        val safe = if (target.isFinite()) target.coerceIn(0f, 1f) else 0f
        val next = current + (if (safe >= current) 0.65f else 0.22f) * (safe - current)
        return if (next < 1e-5f) 0f else next.coerceIn(0f, 1f)
    }

    companion object {
        const val DEFAULT_BAND_COUNT = 24
        const val FFT_SIZE = 256
    }
}
