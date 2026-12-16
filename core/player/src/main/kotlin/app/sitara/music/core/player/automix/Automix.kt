package app.sitara.music.core.player.automix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localUri
import app.sitara.music.core.player.Crossfade
import app.sitara.music.core.player.Loudness
import app.sitara.music.core.player.cachedDownloadSource
import app.sitara.music.source.api.StreamResolver
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.nio.ByteOrder
import java.util.concurrent.TimeUnit
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RegionAnalysis(val grid: BeatGrid?, val beatsMs: List<Long>, val loudnessDb: Float, val firstSoundMs: Long, val lastSoundMs: Long)

object BeatTracker {
    const val MIN_CONFIDENCE = 0.35f; private const val FFT = 512; private const val HOP = 128; private const val SILENCE_DB = -55.0
    fun analyse(samples: FloatArray, sampleRate: Int, startMs: Long = 0): RegionAnalysis {
        val frames = (samples.size - FFT) / HOP + 1; if (frames < 8) return RegionAnalysis(null, emptyList(), SILENCE_DB.toFloat(), startMs, startMs)
        val fps = sampleRate.toDouble() / HOP; fun frameMs(f: Double) = startMs + ((f * HOP + FFT / 2) * 1_000.0 / sampleRate).roundToInt()
        val flux = FloatArray(frames); val lowFlux = FloatArray(frames); val rmsDb = FloatArray(frames)
        val win = FloatArray(FFT) { (0.5 - 0.5 * cos(2 * PI * it / FFT)).toFloat() }; val lowBins = max(2, (200.0 * FFT / sampleRate).toInt()); val re = FloatArray(FFT); val im = FloatArray(FFT)
        var prev = FloatArray(FFT / 2 + 1); var cur = FloatArray(FFT / 2 + 1)
        for (f in 0 until frames) {
            val off = f * HOP; var energy = 0.0; for (i in 0 until FFT) { val s = samples[off + i]; energy += s * s; re[i] = s * win[i]; im[i] = 0f }
            rmsDb[f] = (10 * log10((energy / FFT).coerceAtLeast(1e-12))).toFloat(); fft(re, im); var all = 0f; var lows = 0f
            for (k in 0..FFT / 2) { cur[k] = ln(1f + 100f * sqrt(re[k] * re[k] + im[k] * im[k])); val rise = cur[k] - prev[k]; if (rise > 0 && f > 0) { all += rise; if (k in 1..lowBins) lows += rise } }
            flux[f] = all; lowFlux[f] = lows; prev = cur.also { cur = prev }
        }
        val peakDb = rmsDb.max(); if (peakDb < SILENCE_DB) return RegionAnalysis(null, emptyList(), SILENCE_DB.toFloat(), startMs, startMs)
        val floor = max(SILENCE_DB, peakDb - 35.0); val first = rmsDb.indexOfFirst { it >= floor }; val last = rmsDb.indexOfLast { it >= floor }
        val loudness = gatedLoudness(rmsDb); val firstMs = frameMs(first.toDouble()) - FFT / 2 * 1_000L / sampleRate; val lastMs = frameMs(last.toDouble()) + FFT / 2 * 1_000L / sampleRate
        val onset = detrend(flux, (fps * 0.5).roundToInt()); for (i in 0 until first) onset[i] = 0f
        val sd = sqrt(onset.map { it.toDouble() * it }.average()); if (sd < 1e-9) return RegionAnalysis(null, emptyList(), loudness, firstMs, lastMs)
        for (i in onset.indices) onset[i] = (onset[i] / sd).toFloat()
        val (period, periodicity) = tempoPeriod(onset, fps); val beats = trackBeats(onset, period, first); if (beats.size < 4) return RegionAnalysis(null, beats.map { frameMs(it.toDouble()) }, loudness, firstMs, lastMs)
        val meanI = (beats.size - 1) / 2.0; val meanB = beats.average(); var sxy = 0.0; var sxx = 0.0
        beats.forEachIndexed { i, b -> sxy += (i - meanI) * (b - meanB); sxx += (i - meanI) * (i - meanI) }; val p = sxy / sxx; val a = meanB - p * meanI; val low = detrend(lowFlux, (fps * 0.5).roundToInt())
        val phase = (0 until 4).maxBy { k -> beats.indices.filter { it % 4 == k }.sumOf { (max(0, beats[it] - 2)..min(low.lastIndex, beats[it] + 2)).maxOf { j -> low[j] }.toDouble() } }
        return RegionAnalysis(BeatGrid(60.0 * fps / p, frameMs(a + phase * p), (periodicity * (sd / 20.0).coerceIn(0.0, 1.0)).toFloat().coerceIn(0f, 1f)), beats.map { frameMs(it.toDouble()) }, loudness, firstMs, lastMs)
    }
    private fun tempoPeriod(onset: FloatArray, fps: Double): Pair<Double, Double> {
        val minLag = (fps * 60 / 190.0).toInt(); val maxLag = min(onset.size / 2, (fps * 60 / 60.0).toInt() + 1)
        val ac = DoubleArray(maxLag + 2) { lag -> var s = 0.0; for (t in 0 until onset.size - lag) s += onset[t] * onset[t + lag]; s / (onset.size - lag) }
        var best = minLag; var bestScore = Double.NEGATIVE_INFINITY
        for (lag in minLag..maxLag) { val sc = ac[lag] * exp(-0.5 * log2(60 * fps / lag / 120.0).let { it * it }); if (sc > bestScore && ac[lag] >= ac[lag - 1] && ac[lag] >= ac[lag + 1]) { bestScore = sc; best = lag } }
        val (y0, y1, y2) = Triple(ac[best - 1], ac[best], ac[best + 1]); val denom = y0 - 2 * y1 + y2
        return (best + if (denom != 0.0) (0.5 * (y0 - y2) / denom).coerceIn(-0.5, 0.5) else 0.0) to (y1 / ac[0])
    }
    private fun trackBeats(onset: FloatArray, period: Double, from: Int): List<Int> {
        val n = onset.size; val score = DoubleArray(n); val back = IntArray(n) { -1 }; val earliest = (2 * period).roundToInt(); val latest = max(1, (period / 2).roundToInt())
        for (t in from until n) {
            var bp = -1; var bv = 0.0; for (tau in max(from, t - earliest)..t - latest) { val v = score[tau] - 100.0 * ln((t - tau) / period).let { it * it }; if (bp < 0 || v > bv) { bv = v; bp = tau } }
            val take = bp >= 0 && bv > 0; score[t] = onset[t] + if (take) bv else 0.0; back[t] = if (take) bp else -1
        }
        var t = (max(from, n - period.roundToInt()) until n).maxByOrNull { score[it] } ?: return emptyList(); return buildList { while (t >= 0) { add(t); t = back[t] } }.reversed()
    }
    private fun gatedLoudness(rmsDb: FloatArray): Float {
        val meanDb: (List<Float>) -> Double = { vs -> 10 * log10(vs.map { 10.0.pow(it / 10.0) }.average().coerceAtLeast(1e-12)) }
        val all = rmsDb.toList(); val plain = meanDb(all); return meanDb(all.filter { it >= plain - 20 }.ifEmpty { all }).toFloat()
    }
    private fun detrend(values: FloatArray, radius: Int): FloatArray { val pre = DoubleArray(values.size + 1); for (i in values.indices) pre[i + 1] = pre[i] + values[i]; return FloatArray(values.size) { i -> val lo = max(0, i - radius); val hi = min(values.size, i + radius + 1); max(0.0, values[i] - (pre[hi] - pre[lo]) / (hi - lo)).toFloat() } }
}

internal fun fft(re: FloatArray, im: FloatArray) {
    val n = re.size; var j = 0; for (i in 1 until n) { var bit = n shr 1; while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }; j = j or bit; if (i < j) { re[i] = re[j].also { re[j] = re[i] }; im[i] = im[j].also { im[j] = im[i] } } }
    var len = 2; while (len <= n) {
        val angle = -2 * PI / len; val wRe = cos(angle).toFloat(); val wIm = sin(angle).toFloat(); var start = 0
        while (start < n) { var cRe = 1f; var cIm = 0f; for (k in 0 until len / 2) { val a = start + k; val b = a + len / 2; val tRe = re[b] * cRe - im[b] * cIm; val tIm = re[b] * cIm + im[b] * cRe; re[b] = re[a] - tRe; im[b] = im[a] - tIm; re[a] += tRe; im[a] += tIm; val nr = cRe * wRe - cIm * wIm; cIm = cRe * wIm + cIm * wRe; cRe = nr }; start += len }
        len = len shl 1
    }
}

fun downsampleForAnalysis(mono: FloatArray, sampleRate: Int): Pair<FloatArray, Int> {
    val factor = max(1, sampleRate / 11_025); if (factor == 1) return mono to sampleRate
    return FloatArray(mono.size / factor) { i -> var s = 0f; for (k in 0 until factor) s += mono[i * factor + k]; s / factor } to sampleRate / factor
}

interface SongBeatsStore { suspend fun get(trackId: String): SongBeats?; suspend fun put(beats: SongBeats) }
enum class SongSide { INTRO, OUTRO }; class Pcm(val samples: FloatArray, val sampleRate: Int, val startMs: Long)
fun interface RegionDecoder { suspend fun decode(track: Track, side: SongSide): Pcm? }
class AnalysisDeferredException : Exception("analysis deferred"); const val REGION_MS = 30_000L

class SongAnalyser(private val scope: CoroutineScope, private val store: SongBeatsStore?, private val decoder: RegionDecoder, private val work: CoroutineDispatcher = Dispatchers.Default) {
    var enabled = false; set(v) { if (field != v) { field = v; if (!v) { jobs.values.forEach(Job::cancel); jobs.clear() } } }
    private val known = object : LinkedHashMap<String, SongBeats>(16, 0.75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, SongBeats>?) = size > 64 }
    private val failed = mutableSetOf<Pair<String, SongSide>>(); private val jobs = mutableMapOf<Pair<String, SongSide>, Job>(); private val oneAtATime = Mutex()
    fun beatsOf(trackId: String) = known[trackId]
    fun follow(current: Track?, next: Track?) { if (!enabled) return; val w = listOfNotNull(current?.let { it to SongSide.OUTRO }, next?.let { it to SongSide.INTRO }); val keys = w.mapTo(HashSet()) { (t, s) -> t.id to s }; jobs.keys.filter { it !in keys }.forEach { jobs.remove(it)?.cancel() }; w.forEach { (t, s) -> ask(t, s) } }
    private fun ask(track: Track, side: SongSide) {
        val key = track.id to side; if (key in jobs || key in failed || known[track.id]?.has(side) == true) return
        val job = scope.launch(start = CoroutineStart.LAZY) { try { oneAtATime.withLock { val beats = try { findOrAnalyse(track, side) } catch (e: CancellationException) { throw e } catch (_: AnalysisDeferredException) { return@withLock } catch (_: Exception) { null }; currentCoroutineContext().ensureActive(); if (beats?.has(side) == true) known[track.id] = merge(known[track.id], beats) else failed.add(key) } } finally { if (jobs[key] === currentCoroutineContext()[Job]) jobs.remove(key) } }
        jobs[key] = job; job.start()
    }
    private suspend fun findOrAnalyse(track: Track, side: SongSide): SongBeats? {
        val stored = store?.get(track.id); if (stored?.has(side) == true) return stored
        val region = withContext(work) { val pcm = decoder.decode(track, side) ?: return@withContext null; currentCoroutineContext().ensureActive(); val (s, r) = downsampleForAnalysis(pcm.samples, pcm.sampleRate); BeatTracker.analyse(s, r, pcm.startMs).let { RegionBeats(it.grid, it.loudnessDb, it.firstSoundMs, it.lastSoundMs) } } ?: return stored
        val found = if (side == SongSide.INTRO) SongBeats(track.id, intro = region) else SongBeats(track.id, outro = region); currentCoroutineContext().ensureActive(); store?.put(found); return merge(stored, found)
    }
    private fun SongBeats.has(side: SongSide) = if (side == SongSide.INTRO) intro != null else outro != null
    private fun merge(old: SongBeats?, new: SongBeats) = SongBeats(new.trackId, new.intro ?: old?.intro, new.outro ?: old?.outro)
    companion object { const val VERSION = 1 }
}

@OptIn(UnstableApi::class)
class MediaCodecRegionDecoder(private val context: Context, private val streams: StreamResolver, private val cache: Cache, private val streamsAllowed: () -> Boolean = { true }) : RegionDecoder {
    override suspend fun decode(track: Track, side: SongSide): Pcm? {
        val local = track.localUri; val download = if (local == null) cachedDownloadSource(cache, track.id) else null
        if (local == null && download == null && !streamsAllowed()) throw AnalysisDeferredException()
        val url = if (local == null && download == null) streams.resolve(track).url else null
        return runInterruptible(Dispatchers.IO) { val ex = MediaExtractor(); val src = download ?: url?.let { RemoteAnalysisSource(it, streamsAllowed) }; try { if (local != null) ex.setDataSource(context, Uri.parse(local), null) else ex.setDataSource(checkNotNull(src)); decodeSide(ex, side, track.durationMs) } finally { try { ex.release() } finally { src?.close() } } }
    }
}

fun decodeSide(extractor: MediaExtractor, side: SongSide, fallbackDurationMs: Long): Pcm? {
    val idx = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
    extractor.selectTrack(idx); val fmt = extractor.getTrackFormat(idx); val mime = fmt.getString(MediaFormat.KEY_MIME) ?: return null
    val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else fallbackDurationMs * 1_000
    val startUs = if (side == SongSide.INTRO) 0L else max(0L, durUs - REGION_MS * 1_000); val endUs = startUs + REGION_MS * 1_000
    if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE); var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var isFloat = false
    val codec = MediaCodec.createDecoderByType(mime); var data = FloatArray(1 shl 16); var size = 0; var firstUs = -1L; val started = SystemClock.elapsedRealtime(); var lastProg = started
    try {
        codec.configure(fmt, null, null, 0); codec.start(); val info = MediaCodec.BufferInfo(); var done = false
        while (true) {
            if (Thread.currentThread().isInterrupted) throw CancellationException("Audio analysis interrupted")
            val now = SystemClock.elapsedRealtime(); if (now - started >= 10_000L || now - lastProg >= 3_000L) return null
            if (!done) { val slot = codec.dequeueInputBuffer(10_000L); if (slot >= 0) { lastProg = SystemClock.elapsedRealtime(); val buf = codec.getInputBuffer(slot) ?: break; val sz = extractor.readSampleData(buf, 0); if (sz < 0 || extractor.sampleTime > endUs) { codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); done = true } else { codec.queueInputBuffer(slot, 0, sz, extractor.sampleTime, 0); extractor.advance() } } }
            val out = codec.dequeueOutputBuffer(info, 10_000L)
            when {
                out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> codec.outputFormat.let { f -> lastProg = SystemClock.elapsedRealtime(); rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT); isFloat = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT }
                out >= 0 -> {
                    lastProg = SystemClock.elapsedRealtime()
                    try { codec.getOutputBuffer(out)?.takeIf { info.size > 0 }?.let { buf -> buf.position(info.offset).limit(info.offset + info.size); buf.order(ByteOrder.nativeOrder()); val frames = info.size / ((if (isFloat) 4 else 2) * ch); for (f in 0 until frames) { val us = info.presentationTimeUs + f * 1_000_000L / rate; var sum = 0f; for (c in 0 until ch) sum += if (isFloat) buf.float else buf.short / 32_768f; if (us in startUs until endUs) { if (firstUs < 0) firstUs = us; if (size == data.size) data = data.copyOf(size * 2); data[size++] = sum / ch } } } } finally { codec.releaseOutputBuffer(out, false) }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
    } finally { runCatching { codec.stop() }; codec.release() }
    return if (size < rate) null else Pcm(data.copyOf(size), rate, firstUs / 1_000)
}

internal class RemoteAnalysisSource(private val url: String, private val allowed: () -> Boolean) : MediaDataSource() {
    private var closed = false; private var length = -1L; private var transferred = 0L; private val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed || System.nanoTime() >= deadline || transferred >= 16L * 1024 * 1024) throw IOException("Analysis read limit")
        if (Thread.currentThread().isInterrupted) throw CancellationException(); if (!allowed()) throw AnalysisDeferredException()
        require(position >= 0 && offset >= 0 && size >= 0 && offset <= buffer.size - size); if (size == 0) return 0; if (length >= 0 && position >= length) return -1
        val count = minOf(size.toLong(), 65_536L, 16L * 1024 * 1024 - transferred).toInt(); if (position > Long.MAX_VALUE - count) throw IOException()
        val conn = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 2_000; conn.readTimeout = 2_000; conn.setRequestProperty("Range", "bytes=$position-${position + count - 1}"); conn.setRequestProperty("Accept-Encoding", "identity")
            if (conn.responseCode != HttpURLConnection.HTTP_PARTIAL) throw IOException()
            val (s, e, tot) = (RANGE.matchEntire(conn.getHeaderField("Content-Range").orEmpty()) ?: throw IOException()).destructured
            val from = s.toLongOrNull() ?: throw IOException(); val to = e.toLongOrNull() ?: throw IOException(); val full = tot.toLongOrNull() ?: throw IOException()
            if (from != position || to < from || to >= position + count || full <= to || (length >= 0 && length != full)) throw IOException()
            length = full; val wanted = (to - from + 1).toInt(); var done = 0
            conn.inputStream.use { input -> while (done < wanted) { if (Thread.currentThread().isInterrupted) throw CancellationException(); if (System.nanoTime() >= deadline) throw IOException(); val r = input.read(buffer, offset + done, wanted - done); if (r < 0) throw IOException(); done += r; transferred += r } }
            return done
        } finally { conn.disconnect() }
    }
    override fun getSize(): Long { if (length < 0) readAt(0, ByteArray(1), 0, 1); return length }
    override fun close() { closed = true }
    private companion object { val RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)") }
}

data class Transition(val fadeAtMs: Long, val windowMs: Long, val incomingStartMs: Long, val tailSpeed: Float, val matchDb: Float, val onBeat: Boolean, val bars: Int = 0, val outgoingGrid: BeatGrid? = null, val incomingGrid: BeatGrid? = null, val rawMatchDb: Float = matchDb)

object AutomixPlanner {
    const val MIN_WINDOW_MS = 6_000L; const val MAX_WINDOW_MS = 16_000L; const val UNMATCHED_WINDOW_MS = 8_000L; const val MAX_INTRO_SKIP_MS = 8_000L; const val MAX_STRETCH = 0.08; const val MAX_MATCH_DB = 6f
    fun plan(outgoing: SongBeats?, outDurationMs: Long, incoming: SongBeats?, fallbackWindowMs: Long): Transition {
        val outro = outgoing?.outro; val intro = incoming?.intro; val rawMatchDb = if (outro != null && intro != null) outro.loudnessDb - intro.loudnessDb else 0f; val matchDb = rawMatchDb.coerceIn(-MAX_MATCH_DB, MAX_MATCH_DB)
        val fallback = Transition((outDurationMs - fallbackWindowMs).coerceAtLeast(0), fallbackWindowMs.coerceAtMost(outDurationMs), 0, 1f, matchDb, onBeat = false, rawMatchDb = rawMatchDb)
        val outGrid = outro?.grid?.takeIf { it.confidence >= BeatTracker.MIN_CONFIDENCE } ?: return fallback; val inGrid = intro?.grid?.takeIf { it.confidence >= BeatTracker.MIN_CONFIDENCE } ?: return fallback
        val stretch = listOf(1.0, 2.0, 0.5).map { inGrid.bpm * it / outGrid.bpm }.minBy { abs(it - 1) }; if (abs(stretch - 1) > MAX_STRETCH) return fallback
        val bars = listOf(8, 4, 16).firstOrNull { (it * outGrid.barMs).toLong() in MIN_WINDOW_MS..MAX_WINDOW_MS } ?: return fallback
        val windowMs = (bars * outGrid.barMs).toLong(); val fadeAtMs = outGrid.downbeatAtOrBefore(minOf(outro.lastSoundMs, outDurationMs) - windowMs); if (fadeAtMs <= 0 || fadeAtMs + windowMs > outDurationMs) return fallback
        val start = inGrid.downbeatAtOrAfter((intro.firstSoundMs - 30L).coerceAtLeast(0)).let { if (it > MAX_INTRO_SKIP_MS) inGrid.downbeatAtOrAfter(0) else it }
        return Transition(fadeAtMs, windowMs, if (start > MAX_INTRO_SKIP_MS) 0 else start, stretch.toFloat(), matchDb, onBeat = true, bars = bars, outgoingGrid = outGrid, incomingGrid = inGrid, rawMatchDb = rawMatchDb)
    }
}

fun automixGains(progress: Float, matchDb: Float): Pair<Float, Float> {
    val p = progress.coerceIn(0f, 1f); val (out, incoming) = Crossfade.gains(p)
    return if (matchDb >= 0f) { val s = (p / 0.5f).coerceAtMost(1f); out * Loudness.dbToLinear(-matchDb * s * s * (3 - 2 * s)) to incoming } else out to incoming * Loudness.dbToLinear(matchDb * (1 - p))
}
fun beatSyncCorrection(incomingPhase: Double, outgoingPhase: Double): Double { var error = incomingPhase - outgoingPhase; error -= floor(error + 0.5); return (error * 0.2).coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION) }
const val MAX_SYNC_CORRECTION = 0.03
internal fun residualMatchDb(rawDifferenceDb: Float, outgoingGainDb: Float, incomingGainDb: Float) = (rawDifferenceDb + outgoingGainDb - incomingGainDb).coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB)
