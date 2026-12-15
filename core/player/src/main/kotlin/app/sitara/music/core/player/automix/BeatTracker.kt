package app.sitara.music.core.player.automix

import app.sitara.music.core.model.BeatGrid
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

data class RegionAnalysis(val grid: BeatGrid?, val beatsMs: List<Long>, val loudnessDb: Float, val firstSoundMs: Long, val lastSoundMs: Long)

object BeatTracker {
    const val MIN_CONFIDENCE = 0.35f
    private const val FFT = 512
    private const val HOP = 128
    private const val SILENCE_DB = -55.0

    fun analyse(samples: FloatArray, sampleRate: Int, startMs: Long = 0): RegionAnalysis {
        val frames = (samples.size - FFT) / HOP + 1
        val nothing = RegionAnalysis(null, emptyList(), SILENCE_DB.toFloat(), startMs, startMs)
        if (frames < 8) return nothing
        val fps = sampleRate.toDouble() / HOP
        fun frameMs(f: Double) = startMs + ((f * HOP + FFT / 2) * 1_000.0 / sampleRate).roundToInt()
        val spectra = Spectra(samples, frames, sampleRate); val rmsDb = spectra.rmsDb; val peakDb = rmsDb.max()
        if (peakDb < SILENCE_DB) return nothing
        val floor = max(SILENCE_DB, peakDb - 35.0)
        val first = rmsDb.indexOfFirst { it >= floor }; val last = rmsDb.indexOfLast { it >= floor }
        val loudness = gatedLoudness(rmsDb)
        val firstMs = frameMs(first.toDouble()) - FFT / 2 * 1_000L / sampleRate
        val lastMs = frameMs(last.toDouble()) + FFT / 2 * 1_000L / sampleRate
        val onset = detrend(spectra.flux, (fps * 0.5).roundToInt())
        for (i in 0 until first) onset[i] = 0f
        val sd = sqrt(onset.map { it.toDouble() * it }.average())
        if (sd < 1e-9) return RegionAnalysis(null, emptyList(), loudness, firstMs, lastMs)
        for (i in onset.indices) onset[i] = (onset[i] / sd).toFloat()
        val (period, periodicity) = tempoPeriod(onset, fps)
        val beats = trackBeats(onset, period, first)
        if (beats.size < 4) return RegionAnalysis(null, beats.map { frameMs(it.toDouble()) }, loudness, firstMs, lastMs)
        val meanI = (beats.size - 1) / 2.0; val meanB = beats.average(); var sxy = 0.0; var sxx = 0.0
        beats.forEachIndexed { i, b -> sxy += (i - meanI) * (b - meanB); sxx += (i - meanI) * (i - meanI) }
        val p = sxy / sxx; val a = meanB - p * meanI
        val low = detrend(spectra.lowFlux, (fps * 0.5).roundToInt())
        val phase = (0 until 4).maxBy { k -> beats.indices.filter { it % 4 == k }.sumOf { peakAround(low, beats[it], 2).toDouble() } }
        val conf = (periodicity * (sd / 20.0).coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f)
        return RegionAnalysis(BeatGrid(60.0 * fps / p, frameMs(a + phase * p), conf), beats.map { frameMs(it.toDouble()) }, loudness, firstMs, lastMs)
    }

    private fun tempoPeriod(onset: FloatArray, fps: Double): Pair<Double, Double> {
        val minLag = (fps * 60 / 190.0).toInt(); val maxLag = min(onset.size / 2, (fps * 60 / 60.0).toInt() + 1)
        val ac = DoubleArray(maxLag + 2) { lag ->
            var s = 0.0; for (t in 0 until onset.size - lag) s += onset[t] * onset[t + lag]; s / (onset.size - lag)
        }
        var best = minLag; var bestScore = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) {
            val score = ac[lag] * exp(-0.5 * log2(60 * fps / lag / 120.0).let { it * it })
            if (score > bestScore && ac[lag] >= ac[lag - 1] && ac[lag] >= ac[lag + 1]) { bestScore = score; best = lag }
        }
        val (y0, y1, y2) = Triple(ac[best - 1], ac[best], ac[best + 1]); val denom = y0 - 2 * y1 + y2
        val shift = if (denom != 0.0) (0.5 * (y0 - y2) / denom).coerceIn(-0.5, 0.5) else 0.0
        return (best + shift) to (y1 / ac[0])
    }

    private fun trackBeats(onset: FloatArray, period: Double, from: Int): List<Int> {
        val n = onset.size; val score = DoubleArray(n); val back = IntArray(n) { -1 }
        val earliest = (2 * period).roundToInt(); val latest = max(1, (period / 2).roundToInt())
        for (t in from until n) {
            var bestPrev = -1; var bestVal = 0.0
            for (tau in max(from, t - earliest)..t - latest) {
                val v = score[tau] - 100.0 * ln((t - tau) / period).let { it * it }
                if (bestPrev < 0 || v > bestVal) { bestVal = v; bestPrev = tau }
            }
            val take = bestPrev >= 0 && bestVal > 0
            score[t] = onset[t] + if (take) bestVal else 0.0; back[t] = if (take) bestPrev else -1
        }
        var t = (max(from, n - period.roundToInt()) until n).maxByOrNull { score[it] } ?: return emptyList()
        return buildList { while (t >= 0) { add(t); t = back[t] } }.reversed()
    }

    private fun gatedLoudness(rmsDb: FloatArray): Float {
        fun meanDb(vs: List<Float>) = 10 * log10(vs.map { 10.0.pow(it / 10.0) }.average().coerceAtLeast(1e-12))
        val all = rmsDb.toList(); val plain = meanDb(all)
        return meanDb(all.filter { it >= plain - 20 }.ifEmpty { all }).toFloat()
    }

    private fun detrend(values: FloatArray, radius: Int): FloatArray {
        val prefix = DoubleArray(values.size + 1)
        for (i in values.indices) prefix[i + 1] = prefix[i] + values[i]
        return FloatArray(values.size) { i ->
            val lo = max(0, i - radius); val hi = min(values.size, i + radius + 1)
            max(0.0, values[i] - (prefix[hi] - prefix[lo]) / (hi - lo)).toFloat()
        }
    }

    private fun peakAround(values: FloatArray, at: Int, radius: Int): Float =
        (max(0, at - radius)..min(values.size - 1, at + radius)).fold(0f) { acc, i -> max(acc, values[i]) }

    private class Spectra(samples: FloatArray, frames: Int, sampleRate: Int) {
        val flux = FloatArray(frames); val lowFlux = FloatArray(frames); val rmsDb = FloatArray(frames)

        init {
            val win = FloatArray(FFT) { (0.5 - 0.5 * cos(2 * PI * it / FFT)).toFloat() }
            val lowBins = max(2, (200.0 * FFT / sampleRate).toInt())
            val re = FloatArray(FFT); val im = FloatArray(FFT)
            var prev = FloatArray(FFT / 2 + 1); var cur = FloatArray(FFT / 2 + 1)
            for (f in 0 until frames) {
                val off = f * HOP; var energy = 0.0
                for (i in 0 until FFT) { val s = samples[off + i]; energy += s * s; re[i] = s * win[i]; im[i] = 0f }
                rmsDb[f] = (10 * log10((energy / FFT).coerceAtLeast(1e-12))).toFloat()
                fft(re, im)
                var all = 0f; var lows = 0f
                for (k in 0..FFT / 2) {
                    cur[k] = ln(1f + 100f * sqrt(re[k] * re[k] + im[k] * im[k]))
                    val rise = cur[k] - prev[k]
                    if (rise > 0 && f > 0) { all += rise; if (k in 1..lowBins) lows += rise }
                }
                flux[f] = all; lowFlux[f] = lows; prev = cur.also { cur = prev }
            }
        }
    }
}

internal fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size; var j = 0
    for (i in 1 until n) {
        var bit = n shr 1; while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }; j = j or bit
        if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } }
    }
    var len = 2
    while (len <= n) {
        val angle = -2 * PI / len; val wRe = cos(angle).toFloat(); val wIm = sin(angle).toFloat()
        var start = 0
        while (start < n) {
            var cRe = 1f; var cIm = 0f
            for (k in 0 until len / 2) {
                val a = start + k; val b = a + len / 2
                val tRe = re[b] * cRe - im[b] * cIm; val tIm = re[b] * cIm + im[b] * cRe
                re[b] = re[a] - tRe; im[b] = im[a] - tIm; re[a] += tRe; im[a] += tIm
                val nextRe = cRe * wRe - cIm * wIm; cIm = cRe * wIm + cIm * wRe; cRe = nextRe
            }
            start += len
        }
        len = len shl 1
    }
}

fun downsampleForAnalysis(mono: FloatArray, sampleRate: Int): Pair<FloatArray, Int> {
    val factor = max(1, sampleRate / 11_025)
    if (factor == 1) return mono to sampleRate
    return FloatArray(mono.size / factor) { i -> var s = 0f; for (k in 0 until factor) s += mono[i * factor + k]; s / factor } to sampleRate / factor
}
