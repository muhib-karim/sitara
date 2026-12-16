package app.sitara.music.core.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.automix.fft
import java.nio.ByteBuffer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CrossfadeCurve { LINEAR, EQUAL_POWER }
object Crossfade {
    const val PREPARE_LEAD_MS = 10_000L
    fun gains(progress: Float, curve: CrossfadeCurve = CrossfadeCurve.EQUAL_POWER) = progress.coerceIn(0f, 1f).let { p -> if (curve == CrossfadeCurve.LINEAR) (1f - p) to p else cos(p * PI / 2).toFloat() to sin(p * PI / 2).toFloat() }
    fun progress(positionMs: Long, durationMs: Long, windowMs: Long) = if (windowMs <= 0 || durationMs <= 0) 0f else ((positionMs - (durationMs - min(windowMs, durationMs))).toFloat() / min(windowMs, durationMs)).coerceIn(0f, 1f)
    fun shouldOverlap(windowMs: Long, current: Track, next: Track?, durationMs: Long, repeatOne: Boolean, pauseAtEnd: Boolean) = windowMs > 0 && next != null && !repeatOne && !pauseAtEnd && durationMs >= 2 * windowMs && !(current.album.isNotBlank() && current.album == next.album)
    fun prepareAtMs(durationMs: Long, windowMs: Long) = (durationMs - windowMs - PREPARE_LEAD_MS).coerceAtLeast(0)
}

object Loudness {
    const val MAX_BOOST_DB = 6f; const val PEAK_CEILING_DB = -1f
    fun gainDb(measuredLufs: Float, targetLufs: Float = -14f, truePeakDb: Float? = null) = min(targetLufs - measuredLufs, MAX_BOOST_DB).let { g -> if (truePeakDb == null) g else min(g, PEAK_CEILING_DB - truePeakDb) }
    fun dbToLinear(db: Float) = 10.0.pow(db / 20.0).toFloat()
}

class LoudnessLeveller {
    @Volatile var enabled = true; @Volatile var targetLufs = SitaraSettings.DEFAULT_TARGET_LUFS
    var gainDb = 0f; private set; private var meanSquare = -1.0
    val isUnity get() = !enabled && gainDb == 0f
    fun startFrom(other: LoudnessLeveller) { gainDb = other.gainDb; meanSquare = other.meanSquare }
    fun process(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (count == 0 || isUnity) return; val seconds = count.toDouble() / channels / sampleRate
        var sum = 0.0; var peak = 0f; for (i in 0 until count) { val s = samples[i]; sum += s * s; peak = max(peak, abs(s)) }
        val blockMs = sum / count; if (blockMs > 1e-5) meanSquare = if (meanSquare < 0) blockMs else meanSquare + (blockMs - meanSquare) * (1 - exp(-seconds / 3.0))
        val wanted = if (!enabled || meanSquare < 0) 0f else Loudness.gainDb((10 * log10(meanSquare)).toFloat(), targetLufs).coerceAtLeast(-15f)
        val step = (wanted - gainDb).coerceIn((-3.0 * seconds).toFloat(), (1.0 * seconds).toFloat())
        val ceiling = if (peak > 0f) max(0f, Loudness.PEAK_CEILING_DB - 20 * log10(peak)) else Float.MAX_VALUE
        val next = min(gainDb + step, ceiling); val from = Loudness.dbToLinear(min(gainDb, ceiling)); val to = Loudness.dbToLinear(next); val frames = count / channels
        for (frame in 0 until frames) { val g = from + (to - from) * (frame + 1) / frames; for (c in 0 until channels) samples[frame * channels + c] *= g }
        gainDb = next
    }
}

class Equaliser {
    @Volatile var settings = EqualiserSettings(); @Volatile var trimDb = 0
    private var sampleRate = 0; private var channels = 0; private val gainDb = DoubleArray(BANDS); private val running = BooleanArray(BANDS)
    private var levelDb = 0.0; private val coeffs = DoubleArray(BANDS * 5); private var memory = DoubleArray(0); private var frame = DoubleArray(0)
    private var limiterGain = 1.0; private var limiterRelease = 1.0
    val isUnity get() = settings.isFlat && trimDb == 0 && levelDb == 0.0 && limiterGain == 1.0 && running.none { it }
    fun reset() { memory.fill(0.0); limiterGain = 1.0 }
    fun process(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (sampleRate != this.sampleRate || channels != this.channels) configure(sampleRate, channels); if (count == 0 || isUnity) return
        val target = settings; val step = 240.0 * 32 / sampleRate; val frames = count / channels; var start = 0
        while (start < frames) {
            val end = min(frames, start + 32)
            for (b in 0 until BANDS) {
                val wanted = if (target.enabled && EqualiserSettings.BAND_CENTRES_HZ[b] < 0.45 * sampleRate) target.bandsDb[b].toDouble() else 0.0
                if (gainDb[b] != wanted) { gainDb[b] = if (abs(wanted - gainDb[b]) <= step) wanted else gainDb[b] + step * if (wanted > gainDb[b]) 1 else -1; design(b); running[b] = true } else if (wanted == 0.0 && running[b] && (b * channels until (b + 1) * channels).all { val m = it * 4; abs(memory[m] - memory[m + 2]) + abs(memory[m + 1] - memory[m + 3]) < 1e-7 }) { running[b] = false; memory.fill(0.0, b * channels * 4, (b + 1) * channels * 4) }
            }
            val levelFrom = 10.0.pow(levelDb / 20); val wt = trimDb + (if (target.enabled) target.preampDb.toDouble() else 0.0)
            levelDb = if (abs(wt - levelDb) <= step) wt else levelDb + step * if (wt > levelDb) 1 else -1; val levelTo = 10.0.pow(levelDb / 20)
            for (f in start until end) {
                val level = levelFrom + (levelTo - levelFrom) * (f - start + 1) / (end - start); var peak = 0.0
                for (c in 0 until channels) { var x = samples[f * channels + c] * level; for (b in 0 until BANDS) if (running[b]) x = filter(b, c, x); frame[c] = x; peak = max(peak, abs(x)) }
                if (peak * limiterGain > 0.99) limiterGain = 0.99 / peak; for (c in 0 until channels) samples[f * channels + c] = (frame[c] * limiterGain).toFloat()
                limiterGain = min(1.0, limiterGain * limiterRelease)
            }
            start = end
        }
    }
    private fun configure(sampleRate: Int, channels: Int) { this.sampleRate = sampleRate; this.channels = channels; memory = DoubleArray(BANDS * channels * 4); frame = DoubleArray(channels); limiterGain = 1.0; limiterRelease = 10.0.pow(40.0 / 20 / sampleRate); for (b in 0 until BANDS) if (running[b]) design(b) }
    private fun design(b: Int) { val a = 10.0.pow(gainDb[b] / 40); val w0 = 2 * PI * EqualiserSettings.BAND_CENTRES_HZ[b] / sampleRate; val alpha = sin(w0) / (2 * Q); val a0 = 1 + alpha / a; val k = b * 5; coeffs[k] = (1 + alpha * a) / a0; coeffs[k + 1] = -2 * cos(w0) / a0; coeffs[k + 2] = (1 - alpha * a) / a0; coeffs[k + 3] = coeffs[k + 1]; coeffs[k + 4] = (1 - alpha / a) / a0 }
    private fun filter(b: Int, c: Int, x: Double): Double { val m = (b * channels + c) * 4; val k = b * 5; val y = coeffs[k] * x + coeffs[k + 1] * memory[m] + coeffs[k + 2] * memory[m + 1] - coeffs[k + 3] * memory[m + 2] - coeffs[k + 4] * memory[m + 3]; memory[m + 1] = memory[m]; memory[m] = x; memory[m + 3] = memory[m + 2]; memory[m + 2] = y; return y }
    private companion object { const val BANDS = EqualiserSettings.BAND_COUNT; val Q = 1 / (2 * sinh(ln(2.0) / 2)) }
}

class SpatialSoundstage {
    private var configuredRate = 0; private var configuredWarmth = -1f
    private var hpB0 = 1.0; private var hpA1 = 0.0; private var hp1X1 = 0.0; private var hp1Y1 = 0.0; private var hp2X1 = 0.0; private var hp2Y1 = 0.0
    private val lowShelf = StereoBiquad(); private val highShelf = StereoBiquad(); private var hsActive = false
    private var vcLp1 = 0.0; private var vcLp2 = 0.0; private var vcAlpha = 0.0; private var cfAlpha = 0.0
    private var cfLpL = 0.0; private var cfLpR = 0.0; private var cfBufL = DoubleArray(0); private var cfBufR = DoubleArray(0); private var cfIdx = 0

    fun reset() { hp1X1 = 0.0; hp1Y1 = 0.0; hp2X1 = 0.0; hp2Y1 = 0.0; vcLp1 = 0.0; vcLp2 = 0.0; cfLpL = 0.0; cfLpR = 0.0; cfBufL.fill(0.0); cfBufR.fill(0.0); cfIdx = 0; lowShelf.reset(); highShelf.reset() }
    fun processStereo(samples: FloatArray, frameCount: Int, sampleRate: Int, width: Float, bassWarmth: Float, vocalCut: Float = 0f, crossfeedStrength: Float = 0f) {
        val w = width.unit(); val warmth = bassWarmth.unit(); val vc = vocalCut.unit(); val cf = crossfeedStrength.unit()
        if (w == 0f && warmth == 0f && (vc > 0f || cf > 0f) && SitaraNativeCore.processSingAndCrossfeed(samples, frameCount, sampleRate, vc, cf)) return
        processFrames(frameCount, samples.size / 2, sampleRate, w, warmth, vc, cf, { samples[it].let { v -> if (v.isFinite()) v.toDouble() else 0.0 } }) { i, v -> samples[i] = softLimit(v).toFloat() }
    }
    fun processStereoPcm16(samples: ShortArray, frameCount: Int, sampleRate: Int, width: Float, bassWarmth: Float, vocalCut: Float = 0f, crossfeedStrength: Float = 0f) =
        processFrames(frameCount, samples.size / 2, sampleRate, width.unit(), bassWarmth.unit(), vocalCut.unit(), crossfeedStrength.unit(), { samples[it] / 32_768.0 }) { i, v -> samples[i] = (softLimit(v) * 32_768.0).roundToInt().coerceIn(-32_768, 32_767).toShort() }

    private inline fun processFrames(frameCount: Int, maxFrames: Int, sampleRate: Int, w: Float, warmth: Float, vc: Float, cf: Float, read: (Int) -> Double, write: (Int, Double) -> Unit) {
        val frames = min(frameCount, maxFrames); if (frames <= 0 || sampleRate <= 0 || (w == 0f && warmth == 0f && vc == 0f && cf == 0f)) return
        ensureConfigured(sampleRate, warmth); val lockDepth = if (w > 0f) min(1.0, w * 4.0) else 0.0; val sideGain = 1.0 + w * 0.80; val bleed = cf * 0.5
        for (f in 0 until frames) {
            val idx = f * 2; var l = read(idx); var r = read(idx + 1)
            if (w > 0f || vc > 0f) {
                var mid = 0.5 * (l + r); var side = 0.5 * (l - r)
                if (w > 0f) { val hp1 = hpB0 * (side - hp1X1) + hpA1 * hp1Y1; hp1X1 = side; hp1Y1 = hp1; val hp2 = hpB0 * (hp1 - hp2X1) + hpA1 * hp2Y1; hp2X1 = hp1; hp2Y1 = hp2; side = (side + lockDepth * (hp2 - side)) * sideGain }
                if (vc > 0f) { vcLp1 += vcAlpha * (mid - vcLp1); vcLp2 += vcAlpha * (vcLp1 - vcLp2); mid = vcLp2 + (mid - vcLp2) * (1.0 - vc * 0.95) }
                l = mid + side; r = mid - side
            }
            if (cf > 0f && cfBufL.isNotEmpty()) {
                val dl = cfBufL[cfIdx]; val dr = cfBufR[cfIdx]; cfBufL[cfIdx] = l; cfBufR[cfIdx] = r; cfIdx = (cfIdx + 1) % cfBufL.size
                cfLpL += cfAlpha * (dl - cfLpL); cfLpR += cfAlpha * (dr - cfLpR); l = (1.0 - bleed) * l + bleed * cfLpR; r = (1.0 - bleed) * r + bleed * cfLpL
            }
            if (warmth > 0f) { l = lowShelf.processL(l); r = lowShelf.processR(r); if (hsActive) { l = highShelf.processL(l); r = highShelf.processR(r) } }
            write(idx, l); write(idx + 1, r)
        }
    }
    private fun ensureConfigured(sampleRate: Int, warmth: Float) {
        if (sampleRate != configuredRate) {
            reset(); configuredRate = sampleRate; val k = tan(PI * min(120.0, sampleRate * 0.45) / sampleRate); hpB0 = 1.0 / (1.0 + k); hpA1 = (1.0 - k) / (1.0 + k)
            vcAlpha = 1.0 - exp(-2.0 * PI * min(200.0, sampleRate * 0.45) / sampleRate); cfAlpha = 1.0 - exp(-2.0 * PI * min(700.0, sampleRate * 0.45) / sampleRate)
            val delay = max(1, (sampleRate * 0.00028).roundToInt()); cfBufL = DoubleArray(delay); cfBufR = DoubleArray(delay); cfIdx = 0; configuredWarmth = -1f
        }
        if (warmth != configuredWarmth) {
            configuredWarmth = warmth
            if (warmth == 0f) { lowShelf.reset(); highShelf.reset(); hsActive = false } else { lowShelf.designShelf(sampleRate, min(85.0, sampleRate * 0.45), warmth * 4.5, false); hsActive = 10_000.0 < sampleRate * 0.45; if (hsActive) highShelf.designShelf(sampleRate, 10_000.0, warmth * 2.5, true) }
        }
    }
    internal fun softLimit(x: Double): Double { if (!x.isFinite()) return 0.0; val ax = abs(x); if (ax <= 0.891) return x; val lim = 0.891 + (0.999 - 0.891) * tanh((ax - 0.891) / (0.999 - 0.891)); return if (x >= 0.0) lim else -lim }
    private fun Float.unit() = if (isFinite()) coerceIn(0f, 1f) else 0f
    private class StereoBiquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
        private var lx1 = 0.0; private var lx2 = 0.0; private var ly1 = 0.0; private var ly2 = 0.0; private var rx1 = 0.0; private var rx2 = 0.0; private var ry1 = 0.0; private var ry2 = 0.0
        fun reset() { lx1 = 0.0; lx2 = 0.0; ly1 = 0.0; ly2 = 0.0; rx1 = 0.0; rx2 = 0.0; ry1 = 0.0; ry2 = 0.0 }
        fun processL(x: Double) = (b0 * x + b1 * lx1 + b2 * lx2 - a1 * ly1 - a2 * ly2).also { lx2 = lx1; lx1 = x; ly2 = ly1; ly1 = it }
        fun processR(x: Double) = (b0 * x + b1 * rx1 + b2 * rx2 - a1 * ry1 - a2 * ry2).also { rx2 = rx1; rx1 = x; ry2 = ry1; ry1 = it }
        fun designShelf(sampleRate: Int, freq: Double, gainDb: Double, high: Boolean) {
            val a = 10.0.pow(gainDb / 40.0); val w0 = 2.0 * PI * freq / sampleRate; val cosW0 = cos(w0); val sa = sqrt(2.0 * a) * sin(w0); val ap1 = a + 1.0; val am1 = a - 1.0; val s = if (high) -1.0 else 1.0
            val a0 = ap1 + s * am1 * cosW0 + sa; b0 = (a * (ap1 - s * am1 * cosW0 + sa)) / a0; b1 = (2.0 * s * a * (am1 - s * ap1 * cosW0)) / a0; b2 = (a * (ap1 - s * am1 * cosW0 - sa)) / a0; a1 = (-2.0 * s * (am1 + s * ap1 * cosW0)) / a0; a2 = (ap1 + s * am1 * cosW0 - sa) / a0
        }
    }
}

data class SpectrumFrame(val bands: List<Float>, val bass: Float, val mid: Float, val treble: Float, val rms: Float) { companion object { fun silent(bandCount: Int) = SpectrumFrame(List(bandCount) { 0f }, 0f, 0f, 0f, 0f) } }

class AudioSpectrumTap(val bandCount: Int = DEFAULT_BAND_COUNT) {
    init { require(bandCount > 0) { "bandCount must be positive: $bandCount" } }
    private val lock = Any(); private val _spectrum = MutableStateFlow(SpectrumFrame.silent(bandCount))
    val spectrum: StateFlow<SpectrumFrame> = _spectrum.asStateFlow(); val hasSubscribers get() = _spectrum.subscriptionCount.value > 0
    private val ringBuffer = FloatArray(FFT_SIZE); private var writePos = 0
    private val hannWindow = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2.0 * PI * it / FFT_SIZE)).toFloat() }
    private val fftRe = FloatArray(FFT_SIZE); private val fftIm = FloatArray(FFT_SIZE); private val magnitudes = FloatArray(FFT_SIZE / 2 + 1)
    private var configuredRate = 0; private val bandStartBin = IntArray(bandCount); private val bandEndBin = IntArray(bandCount)
    private val smoothedBands = FloatArray(bandCount); private var smoothedBass = 0f; private var smoothedMid = 0f; private var smoothedTreble = 0f; private var smoothedRms = 0f
    private val bassEnd = if (bandCount >= 3) (bandCount * 0.30f).roundToInt().coerceIn(1, bandCount - 2) else 1
    private val midEnd = if (bandCount >= 3) (bandCount * 0.70f).roundToInt().coerceIn(bassEnd + 1, bandCount - 1) else bandCount

    fun feedPcm16(samples: ShortArray, count: Int, channels: Int, sampleRate: Int) = feedSamples(count, samples.size, channels, sampleRate) { samples[it] * (1f / 32_768f) }
    fun feedFloat(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) = feedSamples(count, samples.size, channels, sampleRate) { samples[it].let { s -> if (s.isFinite()) s else 0f } }
    private inline fun feedSamples(count: Int, maxSize: Int, channels: Int, sampleRate: Int, read: (Int) -> Float) {
        if (count <= 0 || channels <= 0 || sampleRate <= 0) return; val frames = min(count, maxSize) / channels; if (frames <= 0) return; val invCh = 1f / channels
        synchronized(lock) {
            if (sampleRate != configuredRate) {
                configuredRate = sampleRate; val maxHz = min(16_000.0, sampleRate * 0.48).coerceAtLeast(41.0); val minHz = min(40.0, maxHz * 0.5); val ratio = maxHz / minHz; val maxBin = FFT_SIZE / 2
                for (b in 0 until bandCount) { val lo = max(1, floor(minHz * ratio.pow(b.toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt()).coerceAtMost(maxBin); bandStartBin[b] = lo; bandEndBin[b] = max(lo, min(maxBin, ceil(minHz * ratio.pow((b + 1).toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt())) }
            }
            var analyzed = false
            for (f in 0 until frames) { var mono = 0f; val base = f * channels; for (c in 0 until channels) mono += read(base + c); ringBuffer[writePos++] = mono * invCh; if (writePos == FFT_SIZE) { analyzeWindow(sampleRate); writePos = 0; analyzed = true } }
            if (analyzed) SpectrumFrame(List(bandCount) { smoothedBands[it] }, smoothedBass, smoothedMid, smoothedTreble, smoothedRms) else null
        }?.let { _spectrum.value = it }
    }
    fun reset() { synchronized(lock) { ringBuffer.fill(0f); writePos = 0; smoothedBands.fill(0f); smoothedBass = 0f; smoothedMid = 0f; smoothedTreble = 0f; smoothedRms = 0f }; _spectrum.value = SpectrumFrame.silent(bandCount) }
    private fun analyzeWindow(sampleRate: Int) {
        if (SitaraNativeCore.isNativeActive) {
            val native = runCatching {
                SitaraNativeCore.analyzeSpectrum(ringBuffer, FFT_SIZE, 1, sampleRate, bandCount)
            }.getOrNull()
            if (native != null && native.size >= bandCount + 4 && native.all { it.isFinite() }) {
                for (b in 0 until bandCount) smoothedBands[b] = native[b].coerceIn(0f, 1f)
                smoothedBass = native[bandCount].coerceIn(0f, 1f)
                smoothedMid = native[bandCount + 1].coerceIn(0f, 1f)
                smoothedTreble = native[bandCount + 2].coerceIn(0f, 1f)
                smoothedRms = native[bandCount + 3].coerceIn(0f, 1f)
                return
            }
        }
        var sumSq = 0.0; for (i in 0 until FFT_SIZE) { val s = ringBuffer[i]; sumSq += s.toDouble() * s.toDouble(); fftRe[i] = s * hannWindow[i]; fftIm[i] = 0f }
        fft(fftRe, fftIm); val scale = 4f / FFT_SIZE; for (k in 0..FFT_SIZE / 2) magnitudes[k] = sqrt(fftRe[k] * fftRe[k] + fftIm[k] * fftIm[k]) * scale
        var bassSq = 0.0; var bassN = 0; var midSq = 0.0; var midN = 0; var trebleSq = 0.0; var trebleN = 0
        for (b in 0 until bandCount) {
            var peak = 0f; for (k in bandStartBin[b]..bandEndBin[b]) if (magnitudes[k] > peak) peak = magnitudes[k]
            val target = if (!peak.isFinite() || peak <= 1e-3f) 0f else ((20.0 * log10(peak.toDouble()) + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
            smoothedBands[b] = smooth(smoothedBands[b], target); val sq = target.toDouble() * target.toDouble()
            when { bandCount == 1 -> { bassSq += sq; bassN++; midSq += sq; midN++; trebleSq += sq; trebleN++ }; bandCount == 2 -> { if (b == 0) { bassSq += sq; bassN++ } else { trebleSq += sq; trebleN++ }; midSq += sq; midN++ }; b < bassEnd -> { bassSq += sq; bassN++ }; b < midEnd -> { midSq += sq; midN++ }; else -> { trebleSq += sq; trebleN++ } }
        }
        smoothedBass = smooth(smoothedBass, if (bassN > 0) sqrt(bassSq / bassN).toFloat() else 0f); smoothedMid = smooth(smoothedMid, if (midN > 0) sqrt(midSq / midN).toFloat() else 0f)
        smoothedTreble = smooth(smoothedTreble, if (trebleN > 0) sqrt(trebleSq / trebleN).toFloat() else 0f); smoothedRms = smooth(smoothedRms, sqrt(sumSq / FFT_SIZE).toFloat().coerceIn(0f, 1f))
    }
    private fun smooth(cur: Float, target: Float) = (if (target.isFinite()) target.coerceIn(0f, 1f) else 0f).let { s -> (cur + (if (s >= cur) 0.65f else 0.22f) * (s - cur)).let { if (it < 1e-5f) 0f else it.coerceIn(0f, 1f) } }
    companion object { const val DEFAULT_BAND_COUNT = 24; const val FFT_SIZE = 256 }
}

internal class SystemEqualiserSession(private val announce: (Boolean, Int) -> Unit) {
    private var openSession = NO_SESSION
    fun update(wanted: Boolean, sessionId: Int) { val next = if (wanted) sessionId else NO_SESSION; if (next == openSession) return; if (openSession != NO_SESSION) announce(false, openSession); if (next != NO_SESSION) announce(true, next); openSession = next }
    fun close() = update(false, NO_SESSION)
    companion object { const val NO_SESSION = 0 }
}

fun Context.hasSystemEqualiser() = packageManager.queryIntentActivities(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), 0).isNotEmpty()
fun systemEqualiserPanel(context: Context, sessionId: Int): Intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName).putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)

@OptIn(UnstableApi::class)
class SoundAudioProcessor(private val leveller: LoudnessLeveller, private val equaliser: Equaliser, private val spatial: SpatialSoundstage? = null, private val spectrumTap: AudioSpectrumTap? = null) : BaseAudioProcessor() {
    @Volatile var outputGainDb = 0f; private set; @Volatile var spatialWidth = 0f; @Volatile var bassWarmth = 0f; @Volatile var vocalCut = 0f; @Volatile var crossfeedStrength = 0f; @Volatile var pureBypass = false
    @Volatile var lastSampleRateHz = 48_000; private set; @Volatile var lastChannelCount = 2; private set; @Volatile var lastIsFloat = false; private set
    private var samples = FloatArray(0)
    private val bandsDb = FloatArray(EqualiserSettings.BAND_COUNT)
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat) = when (inputAudioFormat.encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat.also { lastSampleRateHz = it.sampleRate.takeIf { r -> r > 0 } ?: 48_000; lastChannelCount = it.channelCount.takeIf { c -> c > 0 } ?: 2; lastIsFloat = it.encoding == C.ENCODING_PCM_FLOAT }
        else -> AudioProcessor.AudioFormat.NOT_SET
    }
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) { outputGainDb = 0f; equaliser.reset(); spatial?.reset(); spectrumTap?.reset() }
    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining(); if (size == 0) return; val output = replaceOutputBuffer(size); val bypass = pureBypass
        val w = if (bypass || spatial == null) 0f else spatialWidth
        val b = if (bypass || spatial == null) 0f else bassWarmth
        val vc = if (bypass || spatial == null) 0f else vocalCut
        val cf = if (bypass || spatial == null) 0f else crossfeedStrength
        val spatialActive = spatial != null && inputAudioFormat.channelCount == 2 && (w > 0f || b > 0f || vc > 0f || cf > 0f); val tapActive = spectrumTap?.hasSubscribers == true
        if ((bypass || (leveller.isUnity && equaliser.isUnity && !spatialActive)) && !tapActive) { outputGainDb = 0f; output.put(inputBuffer).flip(); return }
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT; val count = size / (if (isFloat) 4 else 2); if (samples.size < count) samples = FloatArray(count)
        if (bypass) { val ro = inputBuffer.duplicate(); for (i in 0 until count) samples[i] = if (isFloat) ro.getFloat() else ro.getShort() / 32_768f; spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate); outputGainDb = 0f; output.put(inputBuffer).flip(); return }
        var inE = 0.0; for (i in 0 until count) { val s = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f; samples[i] = s; inE += s.toDouble() * s }
        leveller.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        val eqSet = equaliser.settings
        val trim = equaliser.trimDb
        val eqActive = eqSet.enabled || trim != 0
        for (i in 0 until EqualiserSettings.BAND_COUNT) bandsDb[i] = if (eqSet.enabled) eqSet.bandsDb[i].toFloat() else 0f
        val preampDb = (if (eqSet.enabled) eqSet.preampDb else 0).toFloat() + trim.toFloat()
        val usedNative = isFloat &&
            inputAudioFormat.channelCount == 2 &&
            SitaraNativeCore.isNativeActive &&
            runCatching {
                SitaraNativeCore.processStudioChain(
                    samples = samples,
                    frameCount = count / 2,
                    sampleRate = inputAudioFormat.sampleRate,
                    bandsDb = bandsDb,
                    preampDb = preampDb,
                    spatialWidth = w,
                    bassWarmth = b,
                    vocalCut = vc,
                    crossfeedStrength = cf,
                    eqEnabled = eqActive,
                )
            }.getOrDefault(false)
        if (!usedNative) {
            equaliser.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
            if (spatialActive) spatial?.processStereo(samples, count / 2, inputAudioFormat.sampleRate, w, b, vc, cf)
        }
        if (tapActive) spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        var outE = 0.0; for (i in 0 until count) { val s = samples[i]; outE += s.toDouble() * s; if (isFloat) output.putFloat(s) else output.putShort((s * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort()) }
        if (inE > count * 1e-10 && outE > 0) outputGainDb = (10 * log10(outE / inE)).toFloat()
        output.flip()
    }
}

object AudioSignalPathBuilder {
    private val LOSSLESS_CODECS = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")
    fun build(
        stream: StreamFormat?, settings: SitaraSettings, sampleRateHz: Int = 48_000, channelCount: Int = 2, isFloat: Boolean = true,
        outputGainDb: Float = 0f, isLocal: Boolean = false, bluetoothOutput: Boolean = false, camelotKey: String? = null, nativeEngine: String? = null,
        outputRoute: AudioOutputRoute? = null, bitExactHardware: Boolean = false,
    ): AudioSignalPath {
        val rate = sampleRateHz.takeIf { it > 0 } ?: 48_000; val ch = channelCount.takeIf { it > 0 } ?: 2
        val rateKhz = if (rate % 1_000 == 0) "${rate / 1_000} kHz" else String.format(Locale.US, "%.1f kHz", rate / 1_000.0)
        val bitLabel = if (isFloat) "32-bit float" else "16-bit PCM"; val chLabel = when (ch) { 1 -> "Mono"; 2 -> "Stereo"; else -> "${ch}ch" }
        val codec = stream?.codec?.uppercase(Locale.ROOT); val bitrate = stream?.bitrateKbps ?: 0
        val lossless = isLocal && codec in LOSSLESS_CODECS
        val origin = if (isLocal) "Local file" else "Direct stream"
        val srcDetail = when { codec != null && bitrate > 0 -> "$codec · $bitrate kbps · $origin"; codec != null -> "$codec · $origin"; isLocal -> "Local audio file"; else -> "Adaptive network stream" }
        val decDetail = when (codec) { "OPUS" -> "Media3 Opus / libopus float decoder"; "FLAC" -> "Media3 lossless FLAC decoder"; "AAC", "MP4A" -> "Media3 AAC hardware/software decoder"; else -> "Media3 native audio decoder" }
        val badges = buildList {
            if (settings.normalisation) add("ReplayGain ${settings.targetLufs.toInt()} LUFS")
            if (settings.equaliser.enabled && !settings.equaliser.isFlat) {
                if (settings.equaliser.bandsDb.any { it != 0 } || settings.equaliser.preampDb != 0) add("10-Band EQ")
                if (settings.equaliser.spatialWidth > 0f) add("Spatial ${(settings.equaliser.spatialWidth * 100).toInt()}%")
                if (settings.equaliser.bassWarmth > 0f) add("Warmth ${(settings.equaliser.bassWarmth * 100).toInt()}%")
            }
            if (settings.vocalCut > 0f) add("Vocal Sing ${(settings.vocalCut * 100).toInt()}%")
            if (settings.crossfeed != CrossfeedMode.OFF) add("Crossfeed ${settings.crossfeed.label}")
            when { settings.automix -> add("AutoMix DJ"); settings.crossfadeSeconds > 0 -> add("Crossfade ${settings.crossfadeSeconds}s") }
            if (settings.skipSilence) add("Skip silence")
        }
        val effectiveRoute = outputRoute ?: if (bluetoothOutput) AudioOutputRoute.BLUETOOTH_AAC else null
        val isBluetooth = bluetoothOutput || effectiveRoute == AudioOutputRoute.BLUETOOTH_LDAC || effectiveRoute == AudioOutputRoute.BLUETOOTH_APTX || effectiveRoute == AudioOutputRoute.BLUETOOTH_AAC
        val usbDirectPcm = !isBluetooth && effectiveRoute == AudioOutputRoute.USB_DAC && isLocal && (lossless || bitExactHardware)
        val hardwareBitExact = bitExactHardware && isLocal && !isBluetooth && (effectiveRoute == AudioOutputRoute.USB_DAC || effectiveRoute == AudioOutputRoute.WIRED_HEADPHONES || effectiveRoute == null)
        val pureBypass = settings.pureBypass; val dspActive = !pureBypass && badges.isNotEmpty()
        val dspNode = SignalNode(SignalNodeKind.DSP, "Sitara Studio DSP", when { pureBypass -> "Pure bypass active — zero-copy passthrough"; dspActive -> "${badges.size} stage${if (badges.size == 1) "" else "s"} active"; else -> "Unity gain — bit-exact passthrough" }, when { pureBypass -> SignalNodeStatus.BYPASSED; dspActive -> SignalNodeStatus.ENHANCED; else -> SignalNodeStatus.PURE }, if (pureBypass) listOf("Bypassed") else badges)
        val outDetail = when {
            effectiveRoute == AudioOutputRoute.BLUETOOTH_LDAC -> "Bluetooth LDAC transport (lossy wireless link)"
            effectiveRoute == AudioOutputRoute.BLUETOOTH_APTX -> "Bluetooth aptX transport (lossy wireless link)"
            isBluetooth -> "Bluetooth A2DP transport (lossy wireless link)"
            usbDirectPcm -> "USB DAC · Direct PCM"
            effectiveRoute == AudioOutputRoute.USB_DAC -> "USB DAC · $rateKhz system mixer"
            effectiveRoute == AudioOutputRoute.WIRED_HEADPHONES -> if (pureBypass) "Wired headphones · Direct PCM output" else "Wired headphones · $rateKhz system mixer"
            effectiveRoute == AudioOutputRoute.SPEAKER -> if (pureBypass) "Device speaker · Direct PCM output" else "Device speaker · $rateKhz system mixer"
            pureBypass -> "Android AudioTrack · Direct PCM output"
            else -> "Android AudioTrack · $rateKhz system mixer"
        }
        val (verdict, reason) = when {
            isBluetooth -> BitExactVerdict.LOSSY_TRANSPORT to when (effectiveRoute) {
                AudioOutputRoute.BLUETOOTH_LDAC -> "Bluetooth LDAC wireless transport re-encodes audio before reaching your headphones."
                AudioOutputRoute.BLUETOOTH_APTX -> "Bluetooth aptX wireless transport re-encodes audio before reaching your headphones."
                else -> "Bluetooth wireless transport re-encodes audio before reaching your headphones."
            }
            dspActive -> BitExactVerdict.DSP_ACTIVE to "Shaped cleanly in 32-bit float by ${badges.first()}."
            pureBypass || (usbDirectPcm && hardwareBitExact) -> BitExactVerdict.PURE_PASSTHROUGH to when {
                usbDirectPcm -> "USB DAC Direct PCM engaged — zero-copy lossless hardware handoff."
                else -> "Pure Bypass engaged — Sitara DSP skipped with zero-copy PCM handoff."
            }
            else -> BitExactVerdict.OS_RESAMPLED to "Unity Sitara DSP; handed cleanly to the system AudioTrack mixer."
        }
        val outputPure = !isBluetooth && (pureBypass || (usbDirectPcm && !dspActive))
        return AudioSignalPath(
            nodes = listOf(
                SignalNode(SignalNodeKind.SOURCE, "Source Stream", srcDetail, if (lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED),
                SignalNode(SignalNodeKind.DECODER, "Audio Decoder", decDetail, SignalNodeStatus.PURE),
                SignalNode(SignalNodeKind.FORMAT, "PCM Pipeline", "$rateKhz · $bitLabel · $chLabel", if (rate == 48_000 || lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED),
                dspNode,
                SignalNode(SignalNodeKind.OUTPUT, "Output Sink", outDetail, if (outputPure) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED),
            ),
            verdict = verdict,
            verdictReason = reason,
            pureBypass = pureBypass,
            outputGainDb = if (pureBypass) 0f else outputGainDb,
            sampleRateHz = rate,
            channelCount = ch,
            bitDepthLabel = bitLabel,
            camelotKey = camelotKey,
            nativeEngine = nativeEngine,
            outputRoute = effectiveRoute,
            bitExactHardware = hardwareBitExact,
        )
    }
}
