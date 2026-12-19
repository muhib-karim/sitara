package app.sitara.music.core.player

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioProfile
import android.media.MediaDataSource
import android.media.audiofx.AudioEffect
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.PlayerMessage
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import androidx.media3.session.SessionToken
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.evictionPlan
import app.sitara.music.core.model.harmonicCompatibility
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.localUri
import app.sitara.music.core.model.localUriOf
import app.sitara.music.core.player.automix.AutomixPlanner
import app.sitara.music.core.player.automix.MAX_SYNC_CORRECTION
import app.sitara.music.core.player.automix.MediaCodecRegionDecoder
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.core.player.automix.Transition
import app.sitara.music.core.player.automix.automixGains
import app.sitara.music.core.player.automix.beatSyncCorrection
import app.sitara.music.core.player.automix.fft
import app.sitara.music.core.player.automix.residualMatchDb
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.api.StreamUnavailableException
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.InterruptedIOException
import java.io.OutputStream
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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
import kotlin.random.Random
import kotlin.time.AbstractLongTimeSource
import kotlin.time.Duration.Companion.minutes
import kotlin.time.DurationUnit
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

internal const val PLAY_COUNTS_AFTER_MS = 30_000L
internal const val QUEUE_SAVE_DEBOUNCE_MS = 1_000L
internal const val QUEUE_SAVE_INTERVAL_MS = 15_000L
object ElapsedRealtimeTimeSource : AbstractLongTimeSource(DurationUnit.MILLISECONDS) { override fun read() = SystemClock.elapsedRealtime() }

// --- Stream Resolution & Health ---
object StreamPolicy { const val TRACK_SCHEME = "sitara"; fun mayLoad(scheme: String?) = scheme == TRACK_SCHEME || scheme == "https"; fun mayStream(url: String) = url.startsWith("https://") }
@OptIn(UnstableApi::class)
class StreamUriResolver(private val resolver: StreamResolver, private val trackFor: (String) -> Track?) : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri; if (!StreamPolicy.mayLoad(uri.scheme)) throw IOException("Refusing to load ${uri.scheme} URIs")
        if (uri.scheme != StreamPolicy.TRACK_SCHEME) return dataSpec
        val id = uri.lastPathSegment ?: throw IOException("No track id in $uri"); val track = trackFor(id) ?: throw IOException("Track $id is not in the queue"); track.localUri?.let { return dataSpec.withUri(Uri.parse(it)) }
        val stream = try { runBlocking { resolver.resolve(track) } } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException("Resolving $id was interrupted").apply { initCause(e) } } catch (e: CancellationException) { throw InterruptedIOException("Resolving $id was cancelled").apply { initCause(e) } } catch (e: Exception) { throw IOException("Could not resolve a stream for $id", e) }
        if (!StreamPolicy.mayStream(stream.url)) throw IOException("Stream for $id is not https"); return dataSpec.withUri(Uri.parse(stream.url))
    }
    companion object { fun uriFor(trackId: String): Uri = Uri.Builder().scheme(StreamPolicy.TRACK_SCHEME).authority("track").appendPath(trackId).build() }
}
enum class ResolverFailureKind { TIMEOUT, NETWORK, UNAVAILABLE, UNKNOWN }
data class ResolverStats(val resolverId: String, val attempts: Long = 0, val successes: Long = 0, val failures: Long = 0, val cacheHits: Long = 0, val averageLatencyMs: Long = 0, val lastFailureKind: ResolverFailureKind? = null) { val successRate get() = if (attempts == 0L) 1.0 else successes.toDouble() / attempts.toDouble() }
data class ResolverHealthSnapshot(val resolvers: Map<String, ResolverStats> = emptyMap()) {
    val totalCacheHits get() = resolvers.values.sumOf { it.cacheHits }; val totalAttempts get() = resolvers.values.sumOf { it.attempts }
    val totalSuccesses get() = resolvers.values.sumOf { it.successes }; val totalFailures get() = resolvers.values.sumOf { it.failures }; operator fun get(resolverId: String) = resolvers[resolverId]
}
class ResolverHealthTracker(private val latencyWindowSize: Int = DEFAULT_LATENCY_WINDOW) {
    init { require(latencyWindowSize > 0) { "latencyWindowSize must be positive: $latencyWindowSize" } }
    private class MutableMetrics(w: Int) {
        var attempts = 0L; var successes = 0L; var failures = 0L; var cacheHits = 0L; var lastFailureKind: ResolverFailureKind? = null
        private val win = LongArray(w); private var count = 0; private var cursor = 0; private var sum = 0L
        fun recLat(ms: Long) { val c = ms.coerceAtLeast(0L); if (count < win.size) count++ else sum -= win[cursor]; win[cursor] = c; sum += c; cursor = (cursor + 1) % win.size }
        fun toStats(id: String) = ResolverStats(id, attempts, successes, failures, cacheHits, if (count == 0) 0L else sum / count, lastFailureKind)
    }
    private val lock = Any(); private val metrics = LinkedHashMap<String, MutableMetrics>(); private val _snapshot = MutableStateFlow(ResolverHealthSnapshot()); val snapshot: StateFlow<ResolverHealthSnapshot> = _snapshot.asStateFlow()
    fun recordSuccess(resolverId: String, latencyMs: Long) = update(resolverId) { attempts++; successes++; recLat(latencyMs) }
    fun recordFailure(resolverId: String, latencyMs: Long, kind: ResolverFailureKind) = update(resolverId) { attempts++; failures++; lastFailureKind = kind; recLat(latencyMs) }
    fun recordFailure(resolverId: String, latencyMs: Long, error: Throwable) = recordFailure(resolverId, latencyMs, classifyFailure(error))
    fun recordCacheHit(resolverId: String) = update(resolverId) { cacheHits++ }; fun reset() = synchronized(lock) { metrics.clear(); _snapshot.value = ResolverHealthSnapshot() }
    private inline fun update(id: String, block: MutableMetrics.() -> Unit) = synchronized(lock) { metrics.getOrPut(id) { MutableMetrics(latencyWindowSize) }.block(); _snapshot.value = ResolverHealthSnapshot(metrics.mapValuesTo(LinkedHashMap(metrics.size)) { (k, m) -> m.toStats(k) }) }
    companion object { const val DEFAULT_LATENCY_WINDOW = 20; fun classifyFailure(error: Throwable) = when (error) { is SocketTimeoutException, is TimeoutCancellationException -> ResolverFailureKind.TIMEOUT; is StreamUnavailableException -> ResolverFailureKind.UNAVAILABLE; is IOException -> ResolverFailureKind.NETWORK; else -> ResolverFailureKind.UNKNOWN } }
}
class PrefetchingStreamResolver(private val upstream: StreamResolver, private val scope: CoroutineScope, private val timeSource: TimeSource, private val healthTracker: ResolverHealthTracker? = null) : StreamResolver {
    override val id get() = upstream.id
    private class CachedStream(val stream: ResolvedStream, val resolvedAt: TimeMark) { val fresh get() = resolvedAt.elapsedNow() < MAX_AGE }
    private class InFlight(val trackId: String, val startedAt: TimeMark, val deferred: CompletableDeferred<ResolvedStream>, val job: Job, var isPrefetch: Boolean, var waiters: Int = 0) { val fresh get() = startedAt.elapsedNow() < MAX_AGE; val alive get() = !job.isCompleted && !job.isCancelled }
    private val lock = Any(); private val cache = LinkedHashMap<String, CachedStream>(10, 0.75f, true); private val inFlight = HashMap<String, InFlight>()
    fun prepare(track: Track) { if (!track.isLocal) prepareAhead(listOf(track)) }
    fun prepareAhead(tracks: List<Track>) {
        val targets = tracks.asSequence().filterNot { it.isLocal }.distinctBy { it.id }.take(MAX_PREFETCH).toList()
        val ids = targets.mapTo(HashSet(targets.size)) { it.id }; val cancel = ArrayList<Job>(); val start = ArrayList<Job>()
        synchronized(lock) {
            inFlight.entries.removeIf { (id, e) -> (e.isPrefetch && e.waiters == 0 && id !in ids).also { if (it) cancel += e.job } }
            for (t in targets) { if (getCachedLocked(t.id) != null) continue; val e = inFlight[t.id]; if (e != null && e.alive && e.fresh) continue; if (e != null && e.alive && e.waiters == 0) cancel += e.job; start += createInFlightLocked(t, true, 0).job }
        }; cancel.forEach(Job::cancel); start.forEach(Job::start)
    }
    override suspend fun resolve(track: Track): ResolvedStream {
        while (true) {
            var toStart: Job? = null; var joined: InFlight? = null
            val cached = synchronized(lock) { getCachedLocked(track.id) ?: run { val e = inFlight[track.id]; if (e != null && e.alive && e.fresh) { e.isPrefetch = false; e.waiters++; joined = e } else createInFlightLocked(track, false, 1).also { joined = it; toStart = it.job }; null } }
            if (cached != null) { healthTracker?.recordCacheHit(upstream.id); return cached }
            toStart?.start(); val entry = checkNotNull(joined)
            try { return entry.deferred.await() } catch (_: CancellationException) { currentCoroutineContext().ensureActive() } finally { synchronized(lock) { entry.waiters = (entry.waiters - 1).coerceAtLeast(0); if (entry.waiters == 0 && !entry.isPrefetch && entry.alive && !entry.deferred.isCompleted) { if (inFlight[track.id] === entry) inFlight.remove(track.id); entry.job } else null }?.cancel() }
        }
    }
    private fun getCachedLocked(id: String) = cache[id]?.let { if (it.fresh) it.stream else { cache.remove(id); null } }
    private fun createInFlightLocked(track: Track, isPrefetch: Boolean, waiters: Int): InFlight {
        val deferred = CompletableDeferred<ResolvedStream>(); lateinit var entry: InFlight
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val t0 = timeSource.markNow()
            try { val res = upstream.resolve(track); val done = timeSource.markNow(); healthTracker?.recordSuccess(upstream.id, t0.elapsedNow().inWholeMilliseconds); synchronized(lock) { if (!track.isLocal) { cache[track.id] = CachedStream(res, done); while (cache.size > CACHE_CAPACITY) cache.remove(cache.entries.iterator().next().key) }; if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.complete(res) } catch (e: CancellationException) { synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.cancel(e); throw e } catch (e: Exception) { healthTracker?.recordFailure(upstream.id, t0.elapsedNow().inWholeMilliseconds, e); synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.completeExceptionally(e) }
        }; return InFlight(track.id, timeSource.markNow(), deferred, job, isPrefetch, waiters).also { entry = it; inFlight[track.id] = it }
    }
    companion object { val MAX_AGE = 30.minutes; const val CACHE_CAPACITY = 8; const val MAX_PREFETCH = 2 }
}

// --- DSP, Crossfade & Signal Path ---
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
    @Volatile var enabled = true; @Volatile var targetLufs = SitaraSettings.DEFAULT_TARGET_LUFS; var gainDb = 0f; private set; private var meanSquare = -1.0
    val isUnity get() = !enabled && gainDb == 0f
    fun startFrom(other: LoudnessLeveller) { gainDb = other.gainDb; meanSquare = other.meanSquare }
    fun process(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (count == 0 || isUnity) return; val sec = count.toDouble() / channels / sampleRate
        var sum = 0.0; var peak = 0f; for (i in 0 until count) { val s = samples[i]; sum += s * s; peak = max(peak, abs(s)) }
        val bm = sum / count; if (bm > 1e-5) meanSquare = if (meanSquare < 0) bm else meanSquare + (bm - meanSquare) * (1 - exp(-sec / 3.0))
        val wanted = if (!enabled || meanSquare < 0) 0f else Loudness.gainDb((10 * log10(meanSquare)).toFloat(), targetLufs).coerceAtLeast(-15f)
        val step = (wanted - gainDb).coerceIn((-3.0 * sec).toFloat(), (1.0 * sec).toFloat())
        val ceil = if (peak > 0f) max(0f, Loudness.PEAK_CEILING_DB - 20 * log10(peak)) else Float.MAX_VALUE
        val next = min(gainDb + step, ceil); val from = Loudness.dbToLinear(min(gainDb, ceil)); val to = Loudness.dbToLinear(next); val frames = count / channels
        for (f in 0 until frames) { val g = from + (to - from) * (f + 1) / frames; for (c in 0 until channels) samples[f * channels + c] *= g }; gainDb = next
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
                val w = if (target.enabled && EqualiserSettings.BAND_CENTRES_HZ[b] < 0.45 * sampleRate) target.bandsDb[b].toDouble() else 0.0
                if (gainDb[b] != w) { gainDb[b] = if (abs(w - gainDb[b]) <= step) w else gainDb[b] + step * if (w > gainDb[b]) 1 else -1; design(b); running[b] = true } else if (w == 0.0 && running[b] && (b * channels until (b + 1) * channels).all { val m = it * 4; abs(memory[m] - memory[m + 2]) + abs(memory[m + 1] - memory[m + 3]) < 1e-7 }) { running[b] = false; memory.fill(0.0, b * channels * 4, (b + 1) * channels * 4) }
            }
            val lf = 10.0.pow(levelDb / 20); val wt = trimDb + (if (target.enabled) target.preampDb.toDouble() else 0.0)
            levelDb = if (abs(wt - levelDb) <= step) wt else levelDb + step * if (wt > levelDb) 1 else -1; val lt = 10.0.pow(levelDb / 20)
            for (f in start until end) { val lvl = lf + (lt - lf) * (f - start + 1) / (end - start); var peak = 0.0; for (c in 0 until channels) { var x = samples[f * channels + c] * lvl; for (b in 0 until BANDS) if (running[b]) x = filter(b, c, x); frame[c] = x; peak = max(peak, abs(x)) }; if (peak * limiterGain > 0.99) limiterGain = 0.99 / peak; for (c in 0 until channels) samples[f * channels + c] = (frame[c] * limiterGain).toFloat(); limiterGain = min(1.0, limiterGain * limiterRelease) }
            start = end
        }
    }
    private fun configure(sr: Int, ch: Int) { sampleRate = sr; channels = ch; memory = DoubleArray(BANDS * ch * 4); frame = DoubleArray(ch); limiterGain = 1.0; limiterRelease = 10.0.pow(40.0 / 20 / sr); for (b in 0 until BANDS) if (running[b]) design(b) }
    private fun design(b: Int) { val a = 10.0.pow(gainDb[b] / 40); val w0 = 2 * PI * EqualiserSettings.BAND_CENTRES_HZ[b] / sampleRate; val al = sin(w0) / (2 * Q); val a0 = 1 + al / a; val k = b * 5; coeffs[k] = (1 + al * a) / a0; coeffs[k + 1] = -2 * cos(w0) / a0; coeffs[k + 2] = (1 - al * a) / a0; coeffs[k + 3] = coeffs[k + 1]; coeffs[k + 4] = (1 - al / a) / a0 }
    private fun filter(b: Int, c: Int, x: Double): Double { val m = (b * channels + c) * 4; val k = b * 5; val y = coeffs[k] * x + coeffs[k + 1] * memory[m] + coeffs[k + 2] * memory[m + 1] - coeffs[k + 3] * memory[m + 2] - coeffs[k + 4] * memory[m + 3]; memory[m + 1] = memory[m]; memory[m] = x; memory[m + 3] = memory[m + 2]; memory[m + 2] = y; return y }
    private companion object { const val BANDS = EqualiserSettings.BAND_COUNT; val Q = 1 / (2 * sinh(ln(2.0) / 2)) }
}
class SpatialSoundstage {
    private var configuredRate = 0; private var configuredWarmth = -1f; private var hpB0 = 1.0; private var hpA1 = 0.0; private var hp1X1 = 0.0; private var hp1Y1 = 0.0; private var hp2X1 = 0.0; private var hp2Y1 = 0.0
    private val lowShelf = StereoBiquad(); private val highShelf = StereoBiquad(); private var hsActive = false
    private var vcLp1 = 0.0; private var vcLp2 = 0.0; private var vcAlpha = 0.0; private var cfAlpha = 0.0; private var cfLpL = 0.0; private var cfLpR = 0.0; private var cfBufL = DoubleArray(0); private var cfBufR = DoubleArray(0); private var cfIdx = 0
    fun reset() { hp1X1 = 0.0; hp1Y1 = 0.0; hp2X1 = 0.0; hp2Y1 = 0.0; vcLp1 = 0.0; vcLp2 = 0.0; cfLpL = 0.0; cfLpR = 0.0; cfBufL.fill(0.0); cfBufR.fill(0.0); cfIdx = 0; lowShelf.reset(); highShelf.reset() }
    fun processStereo(samples: FloatArray, frameCount: Int, sampleRate: Int, width: Float, bassWarmth: Float, vocalCut: Float = 0f, crossfeedStrength: Float = 0f) {
        val w = width.unit(); val wm = bassWarmth.unit(); val vc = vocalCut.unit(); val cf = crossfeedStrength.unit()
        if (w == 0f && wm == 0f && (vc > 0f || cf > 0f) && SitaraNativeCore.processSingAndCrossfeed(samples, frameCount, sampleRate, vc, cf)) return
        processFrames(frameCount, samples.size / 2, sampleRate, w, wm, vc, cf, { samples[it].let { v -> if (v.isFinite()) v.toDouble() else 0.0 } }) { i, v -> samples[i] = softLimit(v).toFloat() }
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
            if (cf > 0f && cfBufL.isNotEmpty()) { val dl = cfBufL[cfIdx]; val dr = cfBufR[cfIdx]; cfBufL[cfIdx] = l; cfBufR[cfIdx] = r; cfIdx = (cfIdx + 1) % cfBufL.size; cfLpL += cfAlpha * (dl - cfLpL); cfLpR += cfAlpha * (dr - cfLpR); l = (1.0 - bleed) * l + bleed * cfLpR; r = (1.0 - bleed) * r + bleed * cfLpL }
            if (warmth > 0f) { l = lowShelf.processL(l); r = lowShelf.processR(r); if (hsActive) { l = highShelf.processL(l); r = highShelf.processR(r) } }
            write(idx, l); write(idx + 1, r)
        }
    }
    private fun ensureConfigured(sr: Int, warmth: Float) {
        if (sr != configuredRate) { reset(); configuredRate = sr; val k = tan(PI * min(120.0, sr * 0.45) / sr); hpB0 = 1.0 / (1.0 + k); hpA1 = (1.0 - k) / (1.0 + k); vcAlpha = 1.0 - exp(-2.0 * PI * min(200.0, sr * 0.45) / sr); cfAlpha = 1.0 - exp(-2.0 * PI * min(700.0, sr * 0.45) / sr); val d = max(1, (sr * 0.00028).roundToInt()); cfBufL = DoubleArray(d); cfBufR = DoubleArray(d); cfIdx = 0; configuredWarmth = -1f }
        if (warmth != configuredWarmth) { configuredWarmth = warmth; if (warmth == 0f) { lowShelf.reset(); highShelf.reset(); hsActive = false } else { lowShelf.designShelf(sr, min(85.0, sr * 0.45), warmth * 4.5, false); hsActive = 10_000.0 < sr * 0.45; if (hsActive) highShelf.designShelf(sr, 10_000.0, warmth * 2.5, true) } }
    }
    internal fun softLimit(x: Double): Double { if (!x.isFinite()) return 0.0; val ax = abs(x); if (ax <= 0.891) return x; val lim = 0.891 + (0.999 - 0.891) * tanh((ax - 0.891) / (0.999 - 0.891)); return if (x >= 0.0) lim else -lim }
    private fun Float.unit() = if (isFinite()) coerceIn(0f, 1f) else 0f
    private class StereoBiquad {
        private var b0 = 1.0; private var b1 = 0.0; private var b2 = 0.0; private var a1 = 0.0; private var a2 = 0.0
        private var lx1 = 0.0; private var lx2 = 0.0; private var ly1 = 0.0; private var ly2 = 0.0; private var rx1 = 0.0; private var rx2 = 0.0; private var ry1 = 0.0; private var ry2 = 0.0
        fun reset() { lx1 = 0.0; lx2 = 0.0; ly1 = 0.0; ly2 = 0.0; rx1 = 0.0; rx2 = 0.0; ry1 = 0.0; ry2 = 0.0 }
        fun processL(x: Double) = (b0 * x + b1 * lx1 + b2 * lx2 - a1 * ly1 - a2 * ly2).also { lx2 = lx1; lx1 = x; ly2 = ly1; ly1 = it }
        fun processR(x: Double) = (b0 * x + b1 * rx1 + b2 * rx2 - a1 * ry1 - a2 * ry2).also { rx2 = rx1; rx1 = x; ry2 = ry1; ry1 = it }
        fun designShelf(sr: Int, freq: Double, gainDb: Double, high: Boolean) { val a = 10.0.pow(gainDb / 40.0); val w0 = 2.0 * PI * freq / sr; val c = cos(w0); val sa = sqrt(2.0 * a) * sin(w0); val ap1 = a + 1.0; val am1 = a - 1.0; val s = if (high) -1.0 else 1.0; val a0 = ap1 + s * am1 * c + sa; b0 = (a * (ap1 - s * am1 * c + sa)) / a0; b1 = (2.0 * s * a * (am1 - s * ap1 * c)) / a0; b2 = (a * (ap1 - s * am1 * c - sa)) / a0; a1 = (-2.0 * s * (am1 + s * ap1 * c)) / a0; a2 = (ap1 + s * am1 * c - sa) / a0 }
    }
}
data class SpectrumFrame(val bands: List<Float>, val bass: Float, val mid: Float, val treble: Float, val rms: Float) { companion object { fun silent(bandCount: Int) = SpectrumFrame(List(bandCount) { 0f }, 0f, 0f, 0f, 0f) } }
class AudioSpectrumTap(val bandCount: Int = DEFAULT_BAND_COUNT, private val minEmitIntervalMs: Long = 0L, private val nowMs: () -> Long = System::currentTimeMillis) {
    init { require(bandCount > 0) { "bandCount must be positive: $bandCount" } }
    private val lock = Any(); private val _spectrum = MutableStateFlow(SpectrumFrame.silent(bandCount)); private var lastEmitMs = 0L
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
            if (sampleRate != configuredRate) { configuredRate = sampleRate; val maxHz = min(16_000.0, sampleRate * 0.48).coerceAtLeast(41.0); val minHz = min(40.0, maxHz * 0.5); val ratio = maxHz / minHz; val maxBin = FFT_SIZE / 2; for (b in 0 until bandCount) { val lo = max(1, floor(minHz * ratio.pow(b.toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt()).coerceAtMost(maxBin); bandStartBin[b] = lo; bandEndBin[b] = max(lo, min(maxBin, ceil(minHz * ratio.pow((b + 1).toDouble() / bandCount) * FFT_SIZE / sampleRate).toInt())) } }
            var analyzed = false; for (f in 0 until frames) { var mono = 0f; val base = f * channels; for (c in 0 until channels) mono += read(base + c); ringBuffer[writePos++] = mono * invCh; if (writePos == FFT_SIZE) { analyzeWindow(sampleRate); writePos = 0; analyzed = true } }
            if (analyzed) { val now = if (minEmitIntervalMs > 0L) nowMs() else 0L; if (minEmitIntervalMs <= 0L || lastEmitMs == 0L || now - lastEmitMs >= minEmitIntervalMs) { if (minEmitIntervalMs > 0L) lastEmitMs = if (now == 0L) 1L else now; SpectrumFrame(List(bandCount) { smoothedBands[it] }, smoothedBass, smoothedMid, smoothedTreble, smoothedRms) } else null } else null
        }?.let { _spectrum.value = it }
    }
    fun reset() { synchronized(lock) { ringBuffer.fill(0f); writePos = 0; lastEmitMs = 0L; smoothedBands.fill(0f); smoothedBass = 0f; smoothedMid = 0f; smoothedTreble = 0f; smoothedRms = 0f }; _spectrum.value = SpectrumFrame.silent(bandCount) }
    private fun analyzeWindow(sampleRate: Int) {
        if (SitaraNativeCore.isNativeActive) { val native = runCatching { SitaraNativeCore.analyzeSpectrum(ringBuffer, FFT_SIZE, 1, sampleRate, bandCount) }.getOrNull(); if (native != null && native.size >= bandCount + 4 && native.all { it.isFinite() }) { for (b in 0 until bandCount) smoothedBands[b] = native[b].coerceIn(0f, 1f); smoothedBass = native[bandCount].coerceIn(0f, 1f); smoothedMid = native[bandCount + 1].coerceIn(0f, 1f); smoothedTreble = native[bandCount + 2].coerceIn(0f, 1f); smoothedRms = native[bandCount + 3].coerceIn(0f, 1f); return } }
        var sumSq = 0.0; for (i in 0 until FFT_SIZE) { val s = ringBuffer[i]; sumSq += s.toDouble() * s.toDouble(); fftRe[i] = s * hannWindow[i]; fftIm[i] = 0f }; fft(fftRe, fftIm); val scale = 4f / FFT_SIZE; for (k in 0..FFT_SIZE / 2) magnitudes[k] = sqrt(fftRe[k] * fftRe[k] + fftIm[k] * fftIm[k]) * scale
        var bSq = 0.0; var bN = 0; var mSq = 0.0; var mN = 0; var tSq = 0.0; var tN = 0
        for (b in 0 until bandCount) {
            var peak = 0f; for (k in bandStartBin[b]..bandEndBin[b]) if (magnitudes[k] > peak) peak = magnitudes[k]
            val target = if (!peak.isFinite() || peak <= 1e-3f) 0f else ((20.0 * log10(peak.toDouble()) + 60.0) / 60.0).toFloat().coerceIn(0f, 1f)
            smoothedBands[b] = smooth(smoothedBands[b], target); val sq = target.toDouble() * target.toDouble()
            when { bandCount == 1 -> { bSq += sq; bN++; mSq += sq; mN++; tSq += sq; tN++ }; bandCount == 2 -> { if (b == 0) { bSq += sq; bN++ } else { tSq += sq; tN++ }; mSq += sq; mN++ }; b < bassEnd -> { bSq += sq; bN++ }; b < midEnd -> { mSq += sq; mN++ }; else -> { tSq += sq; tN++ } }
        }
        smoothedBass = smooth(smoothedBass, if (bN > 0) sqrt(bSq / bN).toFloat() else 0f); smoothedMid = smooth(smoothedMid, if (mN > 0) sqrt(mSq / mN).toFloat() else 0f); smoothedTreble = smooth(smoothedTreble, if (tN > 0) sqrt(tSq / tN).toFloat() else 0f); smoothedRms = smooth(smoothedRms, sqrt(sumSq / FFT_SIZE).toFloat().coerceIn(0f, 1f))
    }
    private fun smooth(cur: Float, target: Float) = (if (target.isFinite()) target.coerceIn(0f, 1f) else 0f).let { s -> (cur + (if (s >= cur) 0.65f else 0.22f) * (s - cur)).let { if (it < 1e-5f) 0f else it.coerceIn(0f, 1f) } }
    companion object { const val DEFAULT_BAND_COUNT = 24; const val FFT_SIZE = 256 }
}
internal class SystemEqualiserSession(private val announce: (Boolean, Int) -> Unit) {
    private var openSession = NO_SESSION; fun update(wanted: Boolean, sessionId: Int) { val next = if (wanted) sessionId else NO_SESSION; if (next == openSession) return; if (openSession != NO_SESSION) announce(false, openSession); if (next != NO_SESSION) announce(true, next); openSession = next }; fun close() = update(false, NO_SESSION); companion object { const val NO_SESSION = 0 }
}
fun Context.hasSystemEqualiser() = packageManager.queryIntentActivities(Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL), 0).isNotEmpty()
fun systemEqualiserPanel(context: Context, sessionId: Int): Intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName).putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
@OptIn(UnstableApi::class)
class SoundAudioProcessor(private val leveller: LoudnessLeveller, private val equaliser: Equaliser, private val spatial: SpatialSoundstage? = null, private val spectrumTap: AudioSpectrumTap? = null) : BaseAudioProcessor() {
    @Volatile var outputGainDb = 0f; private set; @Volatile var spatialWidth = 0f; @Volatile var bassWarmth = 0f; @Volatile var vocalCut = 0f; @Volatile var crossfeedStrength = 0f; @Volatile var pureBypass = false
    @Volatile var lastSampleRateHz = 48_000; private set; @Volatile var lastChannelCount = 2; private set; @Volatile var lastIsFloat = false; private set
    private var samples = FloatArray(0); private val bandsDb = FloatArray(EqualiserSettings.BAND_COUNT)
    override fun onConfigure(f: AudioProcessor.AudioFormat) = when (f.encoding) { C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> f.also { lastSampleRateHz = it.sampleRate.takeIf { r -> r > 0 } ?: 48_000; lastChannelCount = it.channelCount.takeIf { c -> c > 0 } ?: 2; lastIsFloat = it.encoding == C.ENCODING_PCM_FLOAT }; else -> AudioProcessor.AudioFormat.NOT_SET }
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) { outputGainDb = 0f; equaliser.reset(); spatial?.reset(); spectrumTap?.reset() }
    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining(); if (size == 0) return; val output = replaceOutputBuffer(size); val bypass = pureBypass
        val w = if (bypass || spatial == null) 0f else spatialWidth; val b = if (bypass || spatial == null) 0f else bassWarmth; val vc = if (bypass || spatial == null) 0f else vocalCut; val cf = if (bypass || spatial == null) 0f else crossfeedStrength
        val spatialActive = spatial != null && inputAudioFormat.channelCount == 2 && (w > 0f || b > 0f || vc > 0f || cf > 0f); val tapActive = spectrumTap?.hasSubscribers == true
        if ((bypass || (leveller.isUnity && equaliser.isUnity && !spatialActive)) && !tapActive) { outputGainDb = 0f; output.put(inputBuffer).flip(); return }
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT; val count = size / (if (isFloat) 4 else 2); if (samples.size < count) samples = FloatArray(count)
        if (bypass) { val ro = inputBuffer.duplicate(); for (i in 0 until count) samples[i] = if (isFloat) ro.getFloat() else ro.getShort() / 32_768f; spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate); outputGainDb = 0f; output.put(inputBuffer).flip(); return }
        var inE = 0.0; for (i in 0 until count) { val s = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f; samples[i] = s; inE += s.toDouble() * s }
        leveller.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        val eqSet = equaliser.settings; val trim = equaliser.trimDb; val eqActive = eqSet.enabled || trim != 0
        for (i in 0 until EqualiserSettings.BAND_COUNT) bandsDb[i] = if (eqSet.enabled) eqSet.bandsDb[i].toFloat() else 0f
        val preampDb = (if (eqSet.enabled) eqSet.preampDb else 0).toFloat() + trim.toFloat()
        val usedNative = inputAudioFormat.channelCount == 2 && SitaraNativeCore.isNativeActive && runCatching { SitaraNativeCore.processStudioChain(samples, count / 2, inputAudioFormat.sampleRate, bandsDb, preampDb, w, b, vc, cf, eqActive) }.getOrDefault(false)
        if (!usedNative) { equaliser.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate); if (spatialActive) spatial?.processStereo(samples, count / 2, inputAudioFormat.sampleRate, w, b, vc, cf) }
        if (tapActive) spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        var outE = 0.0; for (i in 0 until count) { val s = samples[i]; outE += s.toDouble() * s; if (isFloat) output.putFloat(s) else output.putShort((s * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort()) }
        if (inE > count * 1e-10 && outE > 0) outputGainDb = (10 * log10(outE / inE)).toFloat(); output.flip()
    }
}
object AudioSignalPathBuilder {
    private val LOSSLESS_CODECS = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")
    fun build(stream: StreamFormat?, settings: SitaraSettings, sampleRateHz: Int = 48_000, channelCount: Int = 2, isFloat: Boolean = true, outputGainDb: Float = 0f, isLocal: Boolean = false, bluetoothOutput: Boolean = false, camelotKey: String? = null, nativeEngine: String? = null, outputRoute: AudioOutputRoute? = null, bitExactHardware: Boolean = false): AudioSignalPath {
        val rate = sampleRateHz.takeIf { it > 0 } ?: 48_000; val ch = channelCount.takeIf { it > 0 } ?: 2
        val rateKhz = if (rate % 1_000 == 0) "${rate / 1_000} kHz" else String.format(Locale.US, "%.1f kHz", rate / 1_000.0)
        val bitLabel = if (isFloat) "32-bit float" else "16-bit PCM"; val chLabel = when (ch) { 1 -> "Mono"; 2 -> "Stereo"; else -> "${ch}ch" }
        val codec = stream?.codec?.uppercase(Locale.ROOT); val bitrate = stream?.bitrateKbps ?: 0
        val lossless = isLocal && codec in LOSSLESS_CODECS; val origin = if (isLocal) "Local file" else "Direct stream"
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
        val er = outputRoute ?: if (bluetoothOutput) AudioOutputRoute.BLUETOOTH_AAC else null
        val isBt = bluetoothOutput || er == AudioOutputRoute.BLUETOOTH_LDAC || er == AudioOutputRoute.BLUETOOTH_APTX || er == AudioOutputRoute.BLUETOOTH_AAC
        val usbDirect = !isBt && er == AudioOutputRoute.USB_DAC && isLocal && (lossless || bitExactHardware)
        val hwBitExact = bitExactHardware && isLocal && !isBt && (er == AudioOutputRoute.USB_DAC || er == AudioOutputRoute.WIRED_HEADPHONES || er == null)
        val pureBypass = settings.pureBypass; val dspActive = !pureBypass && badges.isNotEmpty()
        val dspNode = SignalNode(SignalNodeKind.DSP, "Sitara Studio DSP", when { pureBypass -> "Pure bypass active — zero-copy passthrough"; dspActive -> "${badges.size} stage${if (badges.size == 1) "" else "s"} active"; else -> "Unity gain — bit-exact passthrough" }, when { pureBypass -> SignalNodeStatus.BYPASSED; dspActive -> SignalNodeStatus.ENHANCED; else -> SignalNodeStatus.PURE }, if (pureBypass) listOf("Bypassed") else badges)
        val outDetail = when {
            er == AudioOutputRoute.BLUETOOTH_LDAC -> "Bluetooth LDAC transport (lossy wireless link)"; er == AudioOutputRoute.BLUETOOTH_APTX -> "Bluetooth aptX transport (lossy wireless link)"
            isBt -> "Bluetooth A2DP transport (lossy wireless link)"; usbDirect -> "USB DAC · Direct PCM"; er == AudioOutputRoute.USB_DAC -> "USB DAC · $rateKhz system mixer"
            er == AudioOutputRoute.WIRED_HEADPHONES -> if (pureBypass) "Wired headphones · Direct PCM output" else "Wired headphones · $rateKhz system mixer"
            er == AudioOutputRoute.SPEAKER -> if (pureBypass) "Device speaker · Direct PCM output" else "Device speaker · $rateKhz system mixer"
            pureBypass -> "Android AudioTrack · Direct PCM output"; else -> "Android AudioTrack · $rateKhz system mixer"
        }
        val (verdict, reason) = when {
            isBt -> BitExactVerdict.LOSSY_TRANSPORT to when (er) { AudioOutputRoute.BLUETOOTH_LDAC -> "Bluetooth LDAC wireless transport re-encodes audio before reaching your headphones."; AudioOutputRoute.BLUETOOTH_APTX -> "Bluetooth aptX wireless transport re-encodes audio before reaching your headphones."; else -> "Bluetooth wireless transport re-encodes audio before reaching your headphones." }
            dspActive -> BitExactVerdict.DSP_ACTIVE to "Shaped cleanly in 32-bit float by ${badges.first()}."
            pureBypass || (usbDirect && hwBitExact) -> BitExactVerdict.PURE_PASSTHROUGH to if (usbDirect) "USB DAC Direct PCM engaged — zero-copy lossless hardware handoff." else "Pure Bypass engaged — Sitara DSP skipped with zero-copy PCM handoff."
            else -> BitExactVerdict.OS_RESAMPLED to "Unity Sitara DSP; handed cleanly to the system AudioTrack mixer."
        }
        return AudioSignalPath(
            nodes = listOf(SignalNode(SignalNodeKind.SOURCE, "Source Stream", srcDetail, if (lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED), SignalNode(SignalNodeKind.DECODER, "Audio Decoder", decDetail, SignalNodeStatus.PURE), SignalNode(SignalNodeKind.FORMAT, "PCM Pipeline", "$rateKhz · $bitLabel · $chLabel", if (rate == 48_000 || lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED), dspNode, SignalNode(SignalNodeKind.OUTPUT, "Output Sink", outDetail, if (!isBt && (pureBypass || (usbDirect && !dspActive))) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED)),
            verdict = verdict, verdictReason = reason, pureBypass = pureBypass, outputGainDb = if (pureBypass) 0f else outputGainDb, sampleRateHz = rate, channelCount = ch, bitDepthLabel = bitLabel, camelotKey = camelotKey, nativeEngine = nativeEngine, outputRoute = er, bitExactHardware = hwBitExact,
        )
    }
}

// --- Queue, Sleep Timer, DJ & PlaybackEngine ---
data class QueueEntry(val uid: Long, val track: Track, val fromRadio: Boolean = false)
data class DedupeResult(val queue: QueueState, val removed: List<QueueEntry>) { val removedCount get() = removed.size }
data class QueueState(val entries: List<QueueEntry> = emptyList(), val currentIndex: Int = -1, val repeatMode: RepeatMode = RepeatMode.OFF, val shuffled: Boolean = false, val originalOrder: List<QueueEntry> = emptyList(), val ended: Boolean = false, val nextUid: Long = 0) {
    val items: List<Track> get() = entries.map { it.track }; val currentEntry get() = entries.getOrNull(currentIndex); val current get() = currentEntry?.track
    val upNext get() = if (currentIndex < 0) items else items.drop(currentIndex + 1); val hasNext get() = repeatMode != RepeatMode.OFF || currentIndex < entries.lastIndex
    val followingEntry get() = when { currentIndex < 0 || ended || repeatMode == RepeatMode.ONE -> null; currentIndex < entries.lastIndex -> entries[currentIndex + 1]; repeatMode == RepeatMode.ALL && entries.size > 1 -> entries[0]; else -> null }
    val upNextFromRadio get() = entries.drop(currentIndex + 1).takeLastWhile { it.fromRadio }.size
    val runningOut get() = currentIndex >= 0 && repeatMode == RepeatMode.OFF && currentIndex >= entries.lastIndex - 1
    fun setQueue(tracks: List<Track>, startIndex: Int = 0) = QueueState(tracks.mapIndexed { i, t -> QueueEntry(nextUid + i, t) }, if (tracks.isEmpty()) -1 else startIndex.coerceIn(0, tracks.lastIndex), repeatMode, nextUid = nextUid + tracks.size)
    fun add(track: Track, fromRadio: Boolean = false): QueueState {
        val e = QueueEntry(nextUid, track, fromRadio); val at = if (fromRadio) entries.size else entries.size - upNextFromRadio
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(if (fromRadio) size else size - takeLastWhile { it.fromRadio }.size, e) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(at, e) }, currentIndex = if (currentIndex < 0) at else currentIndex, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }
    fun addNext(track: Track): QueueState {
        if (currentIndex < 0) return add(track); val e = QueueEntry(nextUid, track)
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(indexOfFirst { it.uid == currentEntry?.uid } + 1, e) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, e) }, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }
    fun playNext(tracks: List<Track>) = tracks.asReversed().fold(this) { q, t -> q.addNext(t) }.copy(ended = ended)
    fun moveUpNext(from: Int, to: Int) = if (from !in upNext.indices || to !in upNext.indices) this else move(currentIndex + 1 + from, currentIndex + 1 + to)
    fun removeUpNext(index: Int) = if (index !in upNext.indices) this else remove(currentIndex + 1 + index)
    fun shuffleUpNext(random: Random = Random.Default): QueueState {
        if (currentIndex < 0) return this; val radio = upNextFromRadio; val os = currentIndex + 1; val oe = entries.size - radio; if (oe - os < 2 && radio < 2) return this
        return copy(entries = entries.take(os) + entries.subList(os, oe).shuffled(random) + entries.takeLast(radio).shuffled(random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    }
    fun reorderUpNext(orderedTracks: List<Track>): QueueState {
        if (currentIndex < 0 || orderedTracks.size < 2) return this; val upcoming = entries.drop(currentIndex + 1); if (upcoming.size < 2) return this
        val buckets = HashMap<String, ArrayDeque<QueueEntry>>(upcoming.size); for (e in upcoming) buckets.getOrPut(e.track.id) { ArrayDeque() }.addLast(e)
        val reordered = ArrayList<QueueEntry>(upcoming.size); for (t in orderedTracks) buckets[t.id]?.removeFirstOrNull()?.let(reordered::add)
        for (e in upcoming) if (buckets[e.track.id]?.removeFirstOrNull() != null) reordered.add(e); return if (reordered == upcoming) this else copy(entries = entries.take(currentIndex + 1) + reordered)
    }
    fun dedupeUpNext(): DedupeResult {
        if (currentIndex < 0) return DedupeResult(this, emptyList()); val seen = HashSet<String>(); val kept = ArrayList<QueueEntry>(entries.size); val rem = ArrayList<QueueEntry>()
        entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else rem += e }; if (rem.isEmpty()) return DedupeResult(this, emptyList())
        val gone = rem.mapTo(HashSet()) { it.uid }; return DedupeResult(copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in gone }), rem)
    }
    fun reinsertUpNext(index: Int, entry: QueueEntry) = if (currentIndex < 0 || entries.any { it.uid == entry.uid }) this else copy(entries = entries.toMutableList().apply { add((currentIndex + 1 + index).coerceIn(currentIndex + 1, entries.size), entry) }, originalOrder = if (shuffled) originalOrder + entry else originalOrder, ended = false)
    fun move(from: Int, to: Int): QueueState { if (from !in entries.indices || to !in entries.indices || from == to) return this; val ni = when { currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1; from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex }; return copy(entries = entries.toMutableList().apply { add(to, removeAt(from)) }, currentIndex = ni) }
    fun remove(index: Int): QueueState { if (index !in entries.indices) return this; val rem = entries[index]; val list = entries.toMutableList().apply { removeAt(index) }; val ni = when { list.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(list.lastIndex); else -> currentIndex }; return copy(entries = list, currentIndex = ni, originalOrder = originalOrder.filter { it.uid != rem.uid }) }
    fun withRepeat(mode: RepeatMode) = copy(repeatMode = mode)
    fun toggleShuffle(random: Random = Random.Default): QueueState { val now = currentEntry; return if (shuffled) copy(entries = originalOrder, currentIndex = originalOrder.indexOfFirst { it.uid == now?.uid }, shuffled = false, originalOrder = emptyList()) else { val (r, o) = entries.filterIndexed { i, _ -> i != currentIndex }.partition { it.fromRadio }; copy(entries = listOfNotNull(now) + o.shuffled(random) + r.shuffled(random), currentIndex = if (now == null) -1 else 0, shuffled = true, originalOrder = entries) } }
    fun next() = when { entries.isEmpty() -> this; repeatMode == RepeatMode.ONE -> copy(ended = false); else -> skipNext() }
    fun skipNext() = when { entries.isEmpty() -> this; currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1, ended = false); repeatMode == RepeatMode.OFF -> copy(ended = true); else -> copy(currentIndex = 0, ended = false) }
    fun previous() = when { entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1, ended = false); repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex, ended = false); else -> copy(currentIndex = 0, ended = false) }
    fun skipTo(index: Int) = if (index in entries.indices) copy(currentIndex = index, ended = false) else this
    fun select(uid: Long) = entries.indexOfFirst { it.uid == uid }.let { if (it < 0) this else copy(currentIndex = it, ended = false) }
}
fun QueueState.toSaved(positionMs: Long): SavedQueue? = currentEntry?.let {
    val unshuffled = if (shuffled) { val pos = HashMap<Long, Int>(entries.size * 2); entries.forEachIndexed { idx, e -> pos[e.uid] = idx }; originalOrder.map { o -> pos[o.uid] ?: -1 } } else null
    SavedQueue(items, currentIndex, if (ended) 0 else positionMs.coerceAtLeast(0), repeatMode, unshuffled)
}
fun SavedQueue.toQueueState(): QueueState? {
    if (currentIndex !in tracks.indices) return null; val entries = tracks.mapIndexed { i, t -> QueueEntry(i.toLong(), t) }
    val order = unshuffledOrder?.takeIf { it.sorted() == tracks.indices.toList() }; return QueueState(entries, currentIndex, repeatMode, order != null, order?.map(entries::get).orEmpty(), nextUid = entries.size.toLong())
}
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal suspend fun keepSaving(engine: PlaybackEngine, save: (SavedQueue) -> Unit) {
    val playing = engine.state.map { it.isPlaying }.distinctUntilChanged()
    merge(engine.state.map { it.queue }.distinctUntilChanged().debounce(QUEUE_SAVE_DEBOUNCE_MS), playing.filter { !it }, playing.transformLatest { while (it) { delay(QUEUE_SAVE_INTERVAL_MS); emit(Unit) } }).collect { engine.checkpointListening(); engine.savedQueue()?.let(save) }
}
class EngineGate { private var engine: PlaybackEngine? = null; private val pending = ArrayDeque<(PlaybackEngine) -> Unit>(); fun run(action: (PlaybackEngine) -> Unit) { engine?.let(action) ?: pending.addLast(action) }; fun attach(engine: PlaybackEngine?) { this.engine = engine; if (engine != null) while (pending.isNotEmpty()) pending.removeFirst()(engine) } }
internal class ListeningTracker(private val ts: TimeSource, private val wallClock: () -> Long, private val onListen: (Listen) -> Unit, private val onStart: (Track) -> Unit = {}) {
    private var entry: QueueEntry? = null; private var startedAtMs: Long? = null; private var heardMs = 0L; private var playingSince: TimeMark? = null; private var reportedMs = 0L
    fun update(current: QueueEntry?, playing: Boolean) { if (current?.uid != entry?.uid) { finish(); entry = current }; val since = playingSince; val cur = entry; if (playing && since == null && cur != null) { if (startedAtMs == null) { startedAtMs = wallClock(); onStart(cur.track) }; playingSince = ts.markNow() } else if (!playing && since != null) { heardMs += since.elapsedNow().inWholeMilliseconds; playingSince = null; checkpoint() } }
    fun startOver(uid: Long) { val cur = entry?.takeIf { it.uid == uid } ?: return; finish(); entry = cur }
    fun checkpoint() { val t = entry?.track ?: return; val st = startedAtMs ?: return; val h = heardMs + (playingSince?.elapsedNow()?.inWholeMilliseconds ?: 0); val need = if (t.durationMs > 0) minOf(PLAY_COUNTS_AFTER_MS, t.durationMs / 2) else PLAY_COUNTS_AFTER_MS; if (h >= need && h != reportedMs) { reportedMs = h; onListen(Listen(t, st, h)) } }
    private fun finish() { playingSince?.let { heardMs += it.elapsedNow().inWholeMilliseconds }; playingSince = null; checkpoint(); entry = null; startedAtMs = null; heardMs = 0; reportedMs = 0 }
}
sealed interface SleepTimerState { data object Off : SleepTimerState; data class Counting(val remainingMs: Long) : SleepTimerState; data object EndOfTrack : SleepTimerState }
class SleepGain { var value: Float = 1f; private set; private val outputs = mutableListOf<(Float) -> Unit>(); internal fun attach(output: (Float) -> Unit) { outputs += output; output(value) }; fun set(gain: Float) { value = gain.coerceIn(0f, 1f); outputs.forEach { it(value) } }; fun reset() = set(1f) }
internal class PlayerGain(private val sleepGain: SleepGain, private val apply: (Float) -> Unit) { private var env = 1f; val volume get() = env * sleepGain.value; init { sleepGain.attach { apply(volume) } }; fun setEnvelope(gain: Float) { env = gain.coerceIn(0f, 1f); apply(volume) } }
class SleepTimer(private val scope: CoroutineScope, private val timeSource: TimeSource, private val onFade: (Float) -> Unit = {}, private val onExpire: () -> Unit) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off); val state: StateFlow<SleepTimerState> = _state.asStateFlow(); private var job: Job? = null; private var deadline: TimeMark? = null
    private fun remainingMs(): Long = -(deadline ?: return 0L).elapsedNow().inWholeMilliseconds
    fun start(minutes: Int) {
        require(minutes > 0); job?.cancel(); deadline = timeSource.markNow() + minutes.minutes; onFade(1f); _state.value = SleepTimerState.Counting(remainingMs())
        job = scope.launch {
            var shown = -1L; while (true) { val r = remainingMs(); if (r <= 0) break; val w = ((r + 999) / 1_000) * 1_000; if (w != shown) { shown = w; _state.value = SleepTimerState.Counting(w) }; if (r <= FADE_MS) { onFade(fadeGain(r)); delay(minOf(50L, r)) } else { val s = r % 1_000L; delay(minOf(if (s == 0L) 1_000L else s, r - FADE_MS)) } }
            onFade(0f); deadline = null; job = null; _state.value = SleepTimerState.Off; onExpire()
        }
    }
    fun extend(minutes: Int) { require(minutes > 0); deadline = (deadline ?: return) + minutes.minutes; onFade(1f); _state.value = SleepTimerState.Counting(remainingMs() / 1_000L * 1_000L) }
    fun startEndOfTrack() = stopTo(SleepTimerState.EndOfTrack); fun onTrackEnded() = (_state.value == SleepTimerState.EndOfTrack).also { if (it) { _state.value = SleepTimerState.Off; onExpire() } }; fun cancel() = stopTo(SleepTimerState.Off)
    private fun stopTo(next: SleepTimerState) { job?.cancel(); job = null; deadline = null; onFade(1f); _state.value = next }
    companion object { const val FADE_MS = 8_000L; fun fadeGain(rem: Long, fadeMs: Long = FADE_MS) = if (fadeMs <= 0) (if (rem <= 0) 0f else 1f) else (rem.toFloat() / fadeMs).coerceIn(0f, 1f) }
}
data class TrackTempo(val track: Track, val bpm: Float?)
object SmartQueueDj {
    private val SQRT_2 = sqrt(2.0).toFloat()
    private class Known(val idx: Int, val track: Track, val bpm: Float, val key: String? = null)
    fun tempoDistance(a: Float, b: Float) = if (!a.isFinite() || !b.isFinite() || a <= 0f || b <= 0f) Float.POSITIVE_INFINITY else min(max(a, b) - min(a, b), abs(max(a, b) - 2f * min(a, b)) / SQRT_2)
    fun smoothOrder(current: TrackTempo, upcoming: List<TrackTempo>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.track }; val known = ArrayList<Known>(); val unknown = ArrayList<Track>()
        upcoming.forEachIndexed { i, it -> val b = it.bpm.valid(); if (b != null) known += Known(i, it.track, b) else unknown += it.track }
        if (known.isEmpty()) return upcoming.map { it.track }; val rem = ArrayList(known); val ord = ArrayList<Known>(known.size); val cur = current.bpm.valid(); var anc = cur ?: rem.removeAt(0).also(ord::add).bpm
        while (rem.isNotEmpty()) {
            var bi = 0; var bd = tempoDistance(anc, rem[0].bpm); var ba = abs(anc - rem[0].bpm); var bo = rem[0].idx
            for (i in 1 until rem.size) { val c = rem[i]; val d = tempoDistance(anc, c.bpm); val a = abs(anc - c.bpm); if (d < bd || (d == bd && (a < ba || (a == ba && c.idx < bo)))) { bi = i; bd = d; ba = a; bo = c.idx } }
            anc = rem.removeAt(bi).also(ord::add).bpm
        }
        if (unknown.isEmpty()) return ord.map { it.track }
        val slots = buildList { if (cur != null) tempoDistance(cur, ord[0].bpm).takeIf { it >= 8f }?.let { add(0 to it) }; for (i in 1 until ord.size) tempoDistance(ord[i - 1].bpm, ord[i].bpm).takeIf { it >= 8f }?.let { add(i to it) } }.sortedWith(compareByDescending<Pair<Int, Float>> { it.second }.thenBy { it.first })
        val br = min(unknown.size, slots.size); val by = (0 until br).associate { slots[it].first to unknown[it] }
        return buildList(upcoming.size) { ord.forEachIndexed { i, it -> by[i]?.let(::add); add(it.track) }; for (k in br until unknown.size) add(unknown[k]) }
    }
    fun harmonicOrder(current: TrackTempo, currentKey: String?, upcoming: List<Pair<TrackTempo, String?>>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.first.track }; val rem = upcoming.mapIndexedTo(ArrayList(upcoming.size)) { i, (t, k) -> Known(i, t.track, t.bpm.valid() ?: -1f, k) }
        val ord = ArrayList<Track>(upcoming.size); var ab = current.bpm.valid(); var ak = currentKey
        while (rem.isNotEmpty()) {
            var bi = 0; var bp = penalty(ak, rem[0].key); var bd = rem[0].bpm.takeIf { x -> x > 0f }?.let { b -> ab?.let { a -> tempoDistance(a, b) } } ?: 500f; var bo = rem[0].idx
            for (i in 1 until rem.size) { val c = rem[i]; val p = penalty(ak, c.key); val d = c.bpm.takeIf { x -> x > 0f }?.let { b -> ab?.let { a -> tempoDistance(a, b) } } ?: 500f; if (p < bp || (p == bp && (d < bd || (d == bd && c.idx < bo)))) { bi = i; bp = p; bd = d; bo = c.idx } }
            val ch = rem.removeAt(bi); ord += ch.track; ab = ch.bpm.takeIf { it > 0f } ?: ab; ak = ch.key ?: ak
        }; return ord
    }
    fun averageTransitionJumpBpm(seq: List<TrackTempo>): Float { if (seq.size < 2) return 0f; var tot = 0.0; var cnt = 0; for (i in 0 until seq.lastIndex) { val a = seq[i].bpm.valid(); val b = seq[i + 1].bpm.valid(); if (a != null && b != null) { tot += tempoDistance(a, b); cnt++ } }; return if (cnt == 0) 0f else (tot / cnt).toFloat() }
    private fun penalty(a: String?, b: String?) = if (a.isNullOrBlank() || b.isNullOrBlank()) 4 else when (harmonicCompatibility(a, b)) { "Perfect Match" -> 0; "Relative Key" -> 1; "Energy Boost" -> 2; else -> 3 }
    private fun Float?.valid() = this?.takeIf { it.isFinite() && it > 0f }
}
data class PlaybackSnapshot(val queue: QueueState = QueueState(), val isPlaying: Boolean = false, val positionMs: Long = 0, val durationMs: Long = 0, val tuning: PlaybackTuning = PlaybackTuning(), val failedUid: Long? = null, val queueRestored: Boolean = false) { val failed get() = failedUid != null && failedUid == queue.currentEntry?.uid }
private data class DedupeUndo(val queue: QueueState, val positionMs: Long, val removedUids: Set<Long>)
class PlaybackEngine(private val port: PlayerPort, scope: CoroutineScope, timeSource: TimeSource, onListen: (Listen) -> Unit = {}, onPlayStart: (Track) -> Unit = {}, private val prepareAhead: (Track) -> Unit = {}) {
    private val _state = MutableStateFlow(PlaybackSnapshot()); val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()
    private val _loopRange = MutableStateFlow<LoopRange?>(null); val loopRange: StateFlow<LoopRange?> = _loopRange.asStateFlow()
    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList()); val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()
    private val sleepTimer = SleepTimer(scope, timeSource, onExpire = { port.pause(); port.setSleepGain(1f) }, onFade = port::setSleepGain)
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimer.state; private val queue get() = _state.value.queue
    private val listening = ListeningTracker(timeSource, System::currentTimeMillis, onListen, onPlayStart)
    private var preparedUid: Long? = null; private var removed: Pair<Int, QueueEntry>? = null; private var dedupeUndo: DedupeUndo? = null; private var smartOrderUndo: Pair<Long, List<QueueEntry>>? = null; private var pendingLoopA: Long? = null
    private var sponsorEntryUid: Long? = null; private var sponsorTrackId: String? = null; private val skippedSponsorSegments = HashSet<SponsorSegment>()
    fun play(tracks: List<Track>, index: Int) { removed = null; dedupeUndo = null; clearLoop(); clearSponsorState(); val n = queue.setQueue(tracks, index); publish(n); if (n.currentIndex >= 0) port.setQueue(n.entries, n.currentIndex, true) }
    fun shuffle(tracks: List<Track>, random: Random = Random.Default) { if (tracks.isEmpty()) return; removed = null; dedupeUndo = null; clearLoop(); clearSponsorState(); val n = queue.setQueue(tracks, random.nextInt(tracks.size)).toggleShuffle(random); publish(n); port.setQueue(n.entries, n.currentIndex, true) }
    fun append(tracks: List<Track>, fromRadio: Boolean = false) { val q = queue; if (tracks.isEmpty() || q.currentEntry == null) return; val at = if (fromRadio) q.entries.size else q.entries.size - q.upNextFromRadio; val n = tracks.fold(q) { a, t -> a.add(t, fromRadio) }.copy(ended = q.ended); publish(n); port.insert(at, n.entries.subList(at, at + tracks.size)) }
    fun addToQueue(tracks: List<Track>) = if (queue.currentEntry == null) play(tracks, 0) else append(tracks)
    fun playNext(tracks: List<Track>) { val q = queue; if (q.currentEntry == null) return play(tracks, 0); if (tracks.isEmpty()) return; val n = q.playNext(tracks); publish(n); port.insert(q.currentIndex + 1, n.entries.subList(q.currentIndex + 1, q.currentIndex + 1 + tracks.size)) }
    fun moveUpNext(from: Int, to: Int) { val q = queue; val n = q.moveUpNext(from, to); if (n !== q) { publish(n); port.move(q.currentIndex + 1 + from, q.currentIndex + 1 + to) } }
    fun removeUpNext(index: Int) { val q = queue; val n = q.removeUpNext(index); if (n !== q) { removed = index to q.entries[q.currentIndex + 1 + index]; publish(n); port.remove(q.currentIndex + 1 + index) } }
    fun undoRemoveUpNext() { val (i, e) = removed ?: return; removed = null; val n = queue.reinsertUpNext(i, e); if (n !== queue) { publish(n); port.insert(n.entries.indexOfFirst { it.uid == e.uid }, listOf(e)) } }
    fun shuffleUpNext(random: Random = Random.Default) { val n = queue.shuffleUpNext(random); if (n != queue) { smartOrderUndo = null; publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex) } }
    fun reorderUpNext(orderedTracks: List<Track>): Boolean { val b = queue; val uid = b.currentEntry?.uid ?: return false; val n = b.reorderUpNext(orderedTracks); if (n === b || n == b) return false; smartOrderUndo = uid to b.entries.drop(b.currentIndex + 1); publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex); return true }
    fun undoReorderUpNext(): Boolean { val (uid, prior) = smartOrderUndo ?: return false; smartOrderUndo = null; val now = queue; if (now.currentEntry?.uid != uid || now.entries.drop(now.currentIndex + 1).map { it.uid }.toSet() != prior.map { it.uid }.toSet()) return false; val r = now.copy(entries = now.entries.take(now.currentIndex + 1) + prior); publish(r); if (r.currentIndex >= 0) port.reorder(r.entries, r.currentIndex); return true }
    fun dedupeUpNext(): Int { val b = queue; val r = b.dedupeUpNext(); if (r.removed.isEmpty()) return 0; val p = port.positionMs; dedupeUndo = DedupeUndo(b, p, r.removed.mapTo(HashSet()) { it.uid }); removed = null; replaceQueueAt(r.queue, p, port.isPlaying); return r.removedCount }
    fun undoDedupeUpNext(): Boolean { val u = dedupeUndo ?: return false; dedupeUndo = null; val now = queue; if (now.currentEntry?.uid != u.queue.currentEntry?.uid || now.entries.map { it.uid } != u.queue.entries.map { it.uid }.filterNot { it in u.removedUids }) return false; replaceQueueAt(u.queue, u.positionMs, port.isPlaying); return true }
    fun restore(saved: SavedQueue) { if (queue.currentEntry != null) return; removed = null; dedupeUndo = null; clearSponsorState(); val r = saved.toQueueState() ?: return; port.setRepeatMode(r.repeatMode); replaceQueueAt(r, saved.positionMs, false) }
    private fun replaceQueueAt(n: QueueState, posMs: Long, play: Boolean) { publish(n); port.setQueue(n.entries, n.currentIndex, play); port.seekToItem(n.currentIndex, posMs); refresh() }
    fun markQueueRestored() = _state.update { it.copy(queueRestored = true) }; fun savedQueue() = queue.toSaved(port.positionMs)
    fun togglePlay() { val q = queue; if (q.currentEntry == null) return; if (_state.value.failed) return retry(); when { q.ended -> { clearSponsorState(q.entries[q.currentIndex].uid); listening.startOver(q.entries[q.currentIndex].uid); publish(q.copy(ended = false)); port.seekToItem(q.currentIndex, 0); port.play() }; port.isPlaying -> port.pause(); else -> port.play() }; refresh() }
    fun retry() { if (queue.currentEntry != null) { _state.update { it.copy(failedUid = null) }; port.play(); refresh() } }
    fun next() = moveTo(queue.skipNext()); fun previous() { if (port.positionMs > 3_000L) seekTo(0) else moveTo(queue.previous()); refresh() }
    fun playUpNext(i: Int) = moveTo(queue.skipTo(queue.currentIndex + 1 + i)); fun seekTo(ms: Long) { publish(queue.copy(ended = false)); port.seekTo(ms); refresh() }
    fun toggleShuffle(random: Random = Random.Default) { val n = queue.toggleShuffle(random); publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex) }
    fun cycleRepeat() { val m = when (queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }; publish(queue.withRepeat(m)); port.setRepeatMode(m) }
    fun setSpeed(speed: Float) = tune(_state.value.tuning.withSpeed(speed)); fun setPitch(semitones: Int) = tune(_state.value.tuning.withSemitones(semitones)); fun resetTuning() = tune(PlaybackTuning())
    fun setLoopRange(range: LoopRange?) { pendingLoopA = null; _loopRange.value = range }
    fun markLoopA() { val a = port.positionMs.coerceAtLeast(0L); pendingLoopA = a; _loopRange.value = _loopRange.value?.takeIf { it.endMs > a }?.let { LoopRange(a, it.endMs) } }
    fun markLoopB() { val b = port.positionMs.coerceAtLeast(0L); val a = pendingLoopA ?: _loopRange.value?.startMs ?: 0L; if (b > a) { _loopRange.value = LoopRange(a, b); pendingLoopA = null } }
    fun clearLoop() { pendingLoopA = null; _loopRange.value = null }
    fun startSleepTimer(minutes: Int) { port.setPauseAtEndOfItem(false); sleepTimer.start(minutes); prepareFollowing() }; fun extendSleepTimer(minutes: Int) = sleepTimer.extend(minutes)
    fun sleepAtEndOfTrack() { sleepTimer.startEndOfTrack(); port.setPauseAtEndOfItem(true); prepareFollowing() }; fun cancelSleepTimer() { sleepTimer.cancel(); port.setPauseAtEndOfItem(false); prepareFollowing() }
    fun onItemTransition(uid: Long) { clearLoop(); clearSponsorState(uid); listening.startOver(uid); publish(queue.select(uid)); refresh() }
    fun onPlaybackStateChanged(ended: Boolean) { publish(queue.copy(ended = ended)); refresh() }; fun onPlayerError() { _state.update { it.copy(failedUid = queue.currentEntry?.uid) }; refresh() }
    fun onPausedAtEndOfItem() { if (sleepTimer.onTrackEnded()) port.setPauseAtEndOfItem(false); refresh() }; fun checkpointListening() = listening.checkpoint()
    fun setSponsorSegments(trackId: String?, segments: List<SponsorSegment>) {
        val cur = queue.currentEntry; if ((trackId != null && cur?.track?.id != trackId) || (cur == null && segments.isNotEmpty())) return
        val valid = segments.asSequence().filter { it.startMs >= 0L && it.endMs > it.startMs }.sortedBy { it.startMs }.distinct().toList()
        if (sponsorEntryUid != cur?.uid || sponsorTrackId != trackId) skippedSponsorSegments.clear()
        sponsorEntryUid = cur?.uid; sponsorTrackId = cur?.track?.id; _sponsorSegments.value = valid
    }
    fun checkSponsorSkip(positionMs: Long): Long? {
        val cur = queue.currentEntry ?: return null; if (sponsorEntryUid != cur.uid || _sponsorSegments.value.isEmpty() || positionMs < 0L) return null
        var probe = positionMs; var target: Long? = null
        while (true) { val hit = _sponsorSegments.value.firstOrNull { it !in skippedSponsorSegments && probe >= it.startMs && probe < it.endMs } ?: break; skippedSponsorSegments += hit; target = hit.endMs; probe = hit.endMs }
        return target
    }
    private fun syncLoopAndSponsors(posMs: Long) {
        if (sponsorEntryUid != null && sponsorEntryUid != queue.currentEntry?.uid) clearSponsorState()
        if (!port.isPlaying) return; val pos = posMs.coerceAtLeast(0L); val loop = _loopRange.value
        if (loop != null && pos >= loop.endMs) port.seekTo(loop.startMs) else checkSponsorSkip(pos)?.let { port.seekTo(if (loop != null && it >= loop.endMs) loop.startMs else it) }
    }
    fun onProgress(positionMs: Long) { syncLoopAndSponsors(positionMs); _state.update { it.copy(positionMs = port.positionMs.coerceAtLeast(0L)) } }
    fun refresh() {
        syncLoopAndSponsors(port.positionMs)
        _state.update { it.copy(isPlaying = port.isPlaying, positionMs = port.positionMs.coerceAtLeast(0), durationMs = port.durationMs.takeIf { d -> d > 0 } ?: (it.queue.current?.durationMs ?: 0), failedUid = it.failedUid.takeUnless { port.isPlaying }) }
        listening.update(queue.currentEntry, port.isPlaying); prepareFollowing()
    }
    private fun clearSponsorState(keepUid: Long? = null) { skippedSponsorSegments.clear(); if (keepUid == null || sponsorEntryUid != keepUid) { sponsorEntryUid = null; sponsorTrackId = null; _sponsorSegments.value = emptyList() } }
    private fun prepareFollowing() { if (!port.isPlaying) return; val f = queue.followingEntry.takeUnless { sleepTimer.state.value == SleepTimerState.EndOfTrack }; if (f?.uid == preparedUid) return; preparedUid = f?.uid; f?.let { prepareAhead(it.track) } }
    private fun moveTo(next: QueueState) { clearLoop(); clearSponsorState(next.currentEntry?.uid); publish(next); if (next.currentIndex < 0) return; if (next.ended) port.pause() else { port.seekToItem(next.currentIndex, 0); port.play() }; refresh() }
    private fun tune(tuning: PlaybackTuning) { _state.update { it.copy(tuning = tuning) }; port.setTuning(tuning) }; private fun publish(next: QueueState) { _state.update { it.copy(queue = next) }; prepareFollowing() }
}
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerController(private val context: Context, private val scope: CoroutineScope) {
    private val gate = EngineGate(); private var controllerFuture: ListenableFuture<MediaController>? = null; private var ticker: Job? = null
    val state: StateFlow<PlaybackSnapshot> = PlaybackEngineRegistry.engine.flatMapLatest { it?.state ?: flowOf(PlaybackSnapshot()) }.stateIn(scope, SharingStarted.Eagerly, PlaybackSnapshot())
    val sleepTimerState: StateFlow<SleepTimerState> = PlaybackEngineRegistry.engine.flatMapLatest { it?.sleepTimerState ?: flowOf(SleepTimerState.Off) }.stateIn(scope, SharingStarted.Eagerly, SleepTimerState.Off)
    val loopRange: StateFlow<LoopRange?> = PlaybackEngineRegistry.engine.flatMapLatest { it?.loopRange ?: flowOf(null) }.stateIn(scope, SharingStarted.Eagerly, null)
    val sponsorSegments: StateFlow<List<SponsorSegment>> = PlaybackEngineRegistry.engine.flatMapLatest { it?.sponsorSegments ?: flowOf(emptyList()) }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val audioSessionId get() = PlaybackEngineRegistry.audioSessionId; val spectrum get() = PlaybackEngineRegistry.spectrum
    init { scope.launch { PlaybackEngineRegistry.engine.collect(gate::attach) } }
    fun connect() {
        if (controllerFuture != null) return
        controllerFuture = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync().also { f -> f.addListener({ runCatching { f.get() } }, ContextCompat.getMainExecutor(context)) }
        ticker = scope.launch { while (isActive) { if (state.value.isPlaying) gate.run { it.refresh() }; delay(250L) } }
    }
    fun release() { ticker?.cancel(); ticker = null; controllerFuture?.let(MediaController::releaseFuture); controllerFuture = null }
    fun play(tracks: List<Track>, index: Int) = gate.run { it.play(tracks, index) }; fun shuffle(tracks: List<Track>) = gate.run { it.shuffle(tracks) }
    fun appendRadio(tracks: List<Track>) = gate.run { it.append(tracks, true) }; fun addToQueue(tracks: List<Track>) = gate.run { it.addToQueue(tracks) }
    fun playNext(tracks: List<Track>) = gate.run { it.playNext(tracks) }; fun moveUpNext(from: Int, to: Int) = gate.run { it.moveUpNext(from, to) }
    fun removeUpNext(index: Int) = gate.run { it.removeUpNext(index) }; fun undoRemoveUpNext() = gate.run { it.undoRemoveUpNext() }
    fun shuffleUpNext() = gate.run { it.shuffleUpNext() }; fun reorderUpNext(orderedTracks: List<Track>) = gate.run { it.reorderUpNext(orderedTracks) }
    fun undoReorderUpNext() = gate.run { it.undoReorderUpNext() }; fun dedupeUpNext() = gate.run { it.dedupeUpNext() }; fun undoDedupeUpNext() = gate.run { it.undoDedupeUpNext() }
    fun togglePlay() = gate.run { it.togglePlay() }; fun retry() = gate.run { it.retry() }; fun next() = gate.run { it.next() }; fun previous() = gate.run { it.previous() }
    fun seekTo(positionMs: Long) = gate.run { it.seekTo(positionMs) }; fun toggleShuffle() = gate.run { it.toggleShuffle() }; fun cycleRepeat() = gate.run { it.cycleRepeat() }
    fun playUpNext(upNextIndex: Int) = gate.run { it.playUpNext(upNextIndex) }; fun setSpeed(speed: Float) = gate.run { it.setSpeed(speed) }; fun setPitch(semitones: Int) = gate.run { it.setPitch(semitones) }
    fun resetTuning() = gate.run { it.resetTuning() }; fun setLoopRange(range: LoopRange?) = gate.run { it.setLoopRange(range) }; fun markLoopA() = gate.run { it.markLoopA() }
    fun markLoopB() = gate.run { it.markLoopB() }; fun clearLoop() = gate.run { it.clearLoop() }; fun startSleepTimer(minutes: Int) = gate.run { it.startSleepTimer(minutes) }
    fun extendSleepTimer(minutes: Int) = gate.run { it.extendSleepTimer(minutes) }; fun sleepAtEndOfTrack() = gate.run { it.sleepAtEndOfTrack() }; fun cancelSleepTimer() = gate.run { it.cancelSleepTimer() }
    fun setSponsorSegments(trackId: String?, segments: List<SponsorSegment>) = gate.run { it.setSponsorSegments(trackId, segments) }
}

// --- Crossfader & AutoMix Engine ---
@OptIn(UnstableApi::class)
internal class Crossfader(
    private val main: ExoPlayer, private val tail: ExoPlayer, private val scope: CoroutineScope, private val trackOf: (MediaItem) -> Track?,
    private val beatsOf: (String) -> app.sitara.music.core.model.SongBeats? = { null }, private val now: () -> Long = SystemClock::elapsedRealtime, private val onBlend: (Transition?) -> Unit = {},
    private val processedMatchDb: (Float) -> Float = { it.coerceIn(-AutomixPlanner.MAX_MATCH_DB, AutomixPlanner.MAX_MATCH_DB) },
    sleepGain: SleepGain = SleepGain(), sharedMainGain: PlayerGain? = null, private val onTailPrepare: () -> Unit,
) : Player.Listener {
    private val mainGain = sharedMainGain ?: PlayerGain(sleepGain) { main.volume = it }; private val tailGain = PlayerGain(sleepGain) { tail.volume = it }
    var windowMs = 0L; set(v) { if (field != v) { field = v; stop() } }; var automix = false; set(v) { if (field != v) { field = v; stop() } }
    private var armedFor: MediaItem? = null; private var armedPlan: Transition? = null; private var startMessage: PlayerMessage? = null
    private var watching: Job? = null; private var fading: Job? = null; private var handedTo: MediaItem? = null; private var expectedSeek: Pair<MediaItem, Long>? = null; private var expectedTransition: MediaItem? = null; private var generation = 0L
    private enum class Phase { IDLE, PREPARING, HANDOVER, WAITING_FOR_INCOMING, BLENDING }; private var phase = Phase.IDLE
    private val effectiveWindowMs get() = if (windowMs == 0L && automix) AUTOMIX_FALLBACK_MS else windowMs
    init { main.addListener(this) }
    override fun onIsPlayingChanged(isPlaying: Boolean) { if (isPlaying && watching == null) watching = scope.launch { while (isActive) { arm(); delay(500L) } } else if (!isPlaying) { watching?.cancel(); watching = null } }
    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) { if (!playWhenReady) stop() }
    override fun onPlaybackSuppressionReasonChanged(reason: Int) { if (reason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) stop() }
    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { if (mediaItem != null && mediaItem == expectedTransition) expectedTransition = null else stop() }
    override fun onPositionDiscontinuity(o: Player.PositionInfo, n: Player.PositionInfo, r: Int) { if (r == Player.DISCONTINUITY_REASON_SEEK) expectedSeek.also { expectedSeek = null }?.let { if (n.mediaItem != it.first || n.positionMs != it.second) stop() } ?: stop() }
    override fun onTimelineChanged(timeline: Timeline, reason: Int) { if (reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED && phase != Phase.IDLE) stop() }
    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) = stop(); override fun onRepeatModeChanged(repeatMode: Int) = stop(); override fun onPlaybackParametersChanged(params: PlaybackParameters) { if (phase != Phase.IDLE) stop() }
    fun stop() {
        generation++; phase = Phase.IDLE; expectedSeek = null; expectedTransition = null; startMessage?.cancel(); startMessage = null; fading?.cancel(); fading = null
        val active = armedFor != null || handedTo != null; armedFor = null; armedPlan = null; handedTo = null; tail.stop(); tail.clearMediaItems(); tail.playbackParameters = main.playbackParameters; mainGain.setEnvelope(1f); if (active) onBlend(null)
    }
    fun release() { watching?.cancel(); watching = null; stop(); main.removeListener(this); tail.release() }
    private fun arm() {
        val w = effectiveWindowMs; val item = main.currentMediaItem; if (w == 0L || item == null || fading != null || item == armedFor) return
        val dur = main.duration.takeIf { it != C.TIME_UNSET } ?: return; val pos = main.currentPosition; val next = nextItem() ?: return; if (!overlapsNext(item, next, dur, w)) return
        val plan = if (!automix) Transition((dur - w).coerceAtLeast(0), w.coerceAtMost(dur), 0, 1f, 0f, false) else trackOf(item)?.let { c -> trackOf(next)?.let { n -> AutomixPlanner.plan(beatsOf(c.id), dur, beatsOf(n.id), w) } } ?: Transition((dur - w).coerceAtLeast(0), w.coerceAtMost(dur), 0, 1f, 0f, false)
        if (pos < (plan.fadeAtMs - Crossfade.PREPARE_LEAD_MS).coerceAtLeast(0) || pos >= plan.fadeAtMs) return
        stop(); armedFor = item; phase = Phase.PREPARING; armedPlan = plan; onTailPrepare(); tail.playbackParameters = main.playbackParameters; tail.setMediaItem(item, plan.fadeAtMs); tailGain.setEnvelope(0f); tail.prepare()
        val gen = generation; startMessage = main.createMessage { _, _ -> if (generation == gen && armedFor == item && phase == Phase.PREPARING) handOver(item, dur, plan) }.setLooper(Looper.getMainLooper()).setPosition(main.currentMediaItemIndex, plan.fadeAtMs).setDeleteAfterDelivery(true).send()
    }
    private fun nextItem() = main.nextMediaItemIndex.takeIf { it != C.INDEX_UNSET && it != main.currentMediaItemIndex }?.let(main::getMediaItemAt)
    private fun overlapsNext(item: MediaItem, next: MediaItem, dur: Long, w: Long) = trackOf(item)?.let { Crossfade.shouldOverlap(w, it, trackOf(next), dur, main.repeatMode == Player.REPEAT_MODE_ONE, main.pauseAtEndOfMediaItems) } == true
    private fun handOver(item: MediaItem, durationMs: Long, plan: Transition) {
        startMessage = null; val next = nextItem(); if (main.currentMediaItem != item || !main.isPlaying || tail.playbackState != Player.STATE_READY || next == null || !overlapsNext(item, next, durationMs, effectiveWindowMs)) { stop(); return }
        val session = main.playbackParameters; val activeGen = generation; phase = Phase.HANDOVER; if (abs(tail.currentPosition - main.currentPosition) > 25L) tail.seekTo(main.currentPosition); val tailStart = tail.currentPosition; tail.play()
        fading = scope.launch {
            fun abort() { fading = null; stop() }; val startBy = now() + 1_000L; while (!tail.isPlaying) { if (now() > startBy) { abort(); return@launch }; delay(30L) }; if (abs(tail.currentPosition - main.currentPosition) > 25L) { abort(); return@launch }
            val hs = now(); while (true) { val sh = ((now() - hs) / 80f).coerceIn(0f, 1f); tailGain.setEnvelope(sh); mainGain.setEnvelope(1f - sh); if (sh >= 1f) break; delay(30L) }
            handedTo = next; phase = Phase.WAITING_FOR_INCOMING; expectedSeek = next to plan.incomingStartMs; expectedTransition = next; main.seekTo(main.nextMediaItemIndex, plan.incomingStartMs)
            var baseSpeed = session.speed * plan.tailSpeed; if (plan.tailSpeed != 1f) tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch)
            fun tailDown() = tail.playbackState != Player.STATE_READY || !tail.isPlaying
            suspend fun awaitIncoming(dl: Long): Boolean { while (main.playbackState != Player.STATE_READY || !main.isPlaying) { if (activeGen != generation || tailDown() || now() > dl) return false; tailGain.setEnvelope(1f); mainGain.setEnvelope(0f); delay(30L) }; return activeGen == generation && !tailDown() && now() <= dl }
            if (!awaitIncoming(now() + ((durationMs - tail.currentPosition).coerceAtLeast(0) / baseSpeed).toLong() + 2_000L)) { abort(); return@launch }
            val advancing = tail.currentPosition > tailStart; var warmLag = 0L
            if (plan.onBeat && advancing) {
                val m0 = main.currentPosition; val t0 = tail.currentPosition; val warmBy = now() + 400L
                while (main.currentPosition - m0 < 20L && now() < warmBy && activeGen == generation && !tailDown() && main.playbackState == Player.STATE_READY && main.isPlaying) { delay(20L) }
                warmLag = (((tail.currentPosition - t0) / plan.tailSpeed).toLong() - (main.currentPosition - m0)).coerceIn(0L, 400L)
            }
            val outEnd = minOf(durationMs, trackOf(item)?.id?.let(beatsOf)?.outro?.lastSoundMs ?: durationMs); var beatPlan: Transition? = null; val alignBy = now() + 10_000L; var attempts = 0; var alignSpeed = baseSpeed; var rej = 0L
            while (plan.onBeat && attempts++ < 3 && now() <= alignBy) {
                val cand = readyPlan(plan, outEnd, rej, advancing) ?: break
                val rawTarget = cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()
                if (attempts == 1 && abs(main.currentPosition - rawTarget) > 25L) {
                    val targetPos = (rawTarget + warmLag).coerceIn(0, AutomixPlanner.MAX_INTRO_SKIP_MS)
                    expectedSeek = next to targetPos; main.seekTo(main.currentMediaItemIndex, targetPos); if (!awaitIncoming(alignBy)) break
                }
                while (tail.currentPosition < cand.fadeAtMs && now() <= alignBy && !tailDown() && main.playbackState == Player.STATE_READY && main.isPlaying) {
                    val outL = (cand.fadeAtMs - tail.currentPosition) / plan.tailSpeed; val inL = cand.incomingStartMs - main.currentPosition; val corr = if (inL > 0) (outL / inL - 1).toDouble().coerceIn(-MAX_SYNC_CORRECTION, MAX_SYNC_CORRECTION) else MAX_SYNC_CORRECTION
                    val target = baseSpeed * (1 + corr).toFloat(); if (abs(target - alignSpeed) > alignSpeed * 0.002f) { alignSpeed = target; tail.playbackParameters = PlaybackParameters(alignSpeed, session.pitch) }
                    delay(minOf(30L, ((cand.fadeAtMs - tail.currentPosition) / alignSpeed).toLong().coerceAtLeast(1)))
                }
                val exp = cand.incomingStartMs + ((tail.currentPosition - cand.fadeAtMs) / plan.tailSpeed).toLong()
                if (main.playbackState == Player.STATE_READY && main.isPlaying && !tailDown() && abs(tail.currentPosition - cand.fadeAtMs) <= 25L && abs(main.currentPosition - exp) <= 25L) { beatPlan = cand; break }; rej = cand.fadeAtMs
            }
            tail.playbackParameters = PlaybackParameters(baseSpeed, session.pitch); if (tailDown()) { abort(); return@launch }; phase = Phase.BLENDING; onBlend(beatPlan)
            var fadeStart = beatPlan?.fadeAtMs ?: tail.currentPosition; var fadeWindow = beatPlan?.windowMs ?: minOf(if (plan.onBeat) AUTOMIX_FALLBACK_MS else plan.windowMs, durationMs - fadeStart)
            if (fadeWindow <= 0) { abort(); return@launch }; if (beatPlan == null) { baseSpeed = session.speed; tail.playbackParameters = session }
            var endBy = now() + (fadeWindow / baseSpeed).toLong() + 2_000L; var lastSync = now(); var speed = baseSpeed; var buf = false
            while (true) {
                if (main.playbackState != Player.STATE_READY || !main.isPlaying) { if (!buf) { buf = true; beatPlan = null; onBlend(null); baseSpeed = session.speed; speed = baseSpeed; tail.playbackParameters = session }; tailGain.setEnvelope(1f); mainGain.setEnvelope(0f); if (tailDown() || now() > endBy) break; delay(30L); continue }
                if (buf) { buf = false; fadeStart = tail.currentPosition; fadeWindow = minOf(AUTOMIX_FALLBACK_MS, durationMs - fadeStart); if (fadeWindow <= 0) break; endBy = now() + (fadeWindow / baseSpeed).toLong() + 2_000L }
                val p = ((tail.currentPosition - fadeStart).toFloat() / fadeWindow).coerceIn(0f, 1f); val (out, inc) = if (automix) automixGains(p, processedMatchDb(plan.rawMatchDb)) else Crossfade.gains(p); tailGain.setEnvelope(out); mainGain.setEnvelope(inc)
                val og = beatPlan?.outgoingGrid; val ig = beatPlan?.incomingGrid
                if (og != null && ig != null && now() - lastSync >= 250L) {
                    lastSync = now(); val mult = listOf(1.0, 2.0, 0.5).minBy { abs(ig.bpm * it / og.bpm - plan.tailSpeed) }
                    val inPh = ig.beatPhase(main.currentPosition.toDouble()).let { if (mult == 2.0) (it * 2) % 1.0 else it }; val outPh = og.beatPhase(tail.currentPosition.toDouble()).let { if (mult == 0.5) (it * 2) % 1.0 else it }
                    val target = baseSpeed * (1 + beatSyncCorrection(inPh, outPh)).toFloat(); if (abs(target - speed) > speed * 0.002f) { speed = target; tail.playbackParameters = PlaybackParameters(speed, session.pitch) }
                }; if (inc >= 1f || tailDown() || now() > endBy) break; delay(30L)
            }; abort()
        }
    }
    private fun readyPlan(plan: Transition, outEnd: Long, rej: Long, advancing: Boolean): Transition? {
        val og = plan.outgoingGrid ?: return null; val ig = plan.incomingGrid ?: return null; val floor = tail.currentPosition + if (advancing) 500L else -25L; val fadeAtMs = og.downbeatAtOrAfter(maxOf(floor, rej + 1))
        val bars = listOf(8, 4, 16).firstOrNull { val w = (it * og.barMs).toLong(); w in AutomixPlanner.MIN_WINDOW_MS..AutomixPlanner.MAX_WINDOW_MS && fadeAtMs + w <= outEnd } ?: return null
        val until = ((fadeAtMs - tail.currentPosition).coerceAtLeast(0) / plan.tailSpeed).toLong(); val proj = main.currentPosition + until
        val inStart = listOf(ig.downbeatAtOrBefore(proj), ig.downbeatAtOrAfter(proj)).filter { it >= maxOf(plan.incomingStartMs, until) && it <= AutomixPlanner.MAX_INTRO_SKIP_MS }.minByOrNull { abs(it - proj) } ?: return null
        return plan.copy(fadeAtMs = fadeAtMs, windowMs = (bars * og.barMs).toLong(), incomingStartMs = inStart, bars = bars)
    }
    companion object { const val AUTOMIX_FALLBACK_MS = 6_000L }
}

// --- Downloads ---
interface DownloadDependencies { val songDownloads: SongDownloads }
@OptIn(UnstableApi::class)
class SitaraDownloadService : DownloadService(2, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, "downloads", R.string.downloads_channel_name, 0) {
    private val notifications by lazy { DownloadNotificationHelper(this, "downloads") }
    private val openApp by lazy { packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) } }
    override fun getDownloadManager(): DownloadManager = (application as DownloadDependencies).songDownloads.manager
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: List<Download>, notMetRequirements: Int): Notification = notifications.buildProgressNotification(this, R.drawable.ic_download_notification, openApp, null, downloads, notMetRequirements)
}
@OptIn(UnstableApi::class) internal fun downloadState(state: Int, notMet: Int) = when (state) { Download.STATE_COMPLETED -> DownloadState.DOWNLOADED; Download.STATE_FAILED -> DownloadState.FAILED; Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING; else -> when { (notMet and Requirements.NETWORK_UNMETERED) != 0 -> DownloadState.WAITING_FOR_WIFI; (notMet and Requirements.NETWORK) != 0 -> DownloadState.WAITING_FOR_NETWORK; else -> DownloadState.WAITING } }
internal fun downloadPercent(pct: Float) = if (pct < 0) null else pct.toInt().coerceIn(0, 100)
internal object DownloadedTrack {
    fun encode(track: Track) = ByteArrayOutputStream().also { bytes -> DataOutputStream(bytes).use { o -> o.writeByte(1); o.writeUTF(track.id); o.writeUTF(track.title); o.writeUTF(track.artist); o.writeUTF(track.album); o.writeLong(track.durationMs); o.writeInt(track.artwork.colors.size); track.artwork.colors.forEach(o::writeInt); o.writeOpt(track.artwork.imageUrl); o.writeBoolean(track.explicit); o.writeOpt(track.artistId) } }.toByteArray()
    fun decode(data: ByteArray): Track? = try { DataInputStream(ByteArrayInputStream(data)).use { i -> if (i.readByte().toInt() != 1) return null; val id = i.readUTF(); val t = i.readUTF(); val a = i.readUTF(); val al = i.readUTF(); val d = i.readLong(); val c = i.readInt(); if (c !in 1..16) return null; Track(id, t, a, al, d, Artwork(List(c) { i.readInt() }, i.readOpt()), explicit = i.readBoolean(), artistId = i.readOpt()) } } catch (_: IOException) { null }
    private fun DataOutputStream.writeOpt(v: String?) { writeBoolean(v != null); if (v != null) writeUTF(v) }; private fun DataInputStream.readOpt() = if (readBoolean()) readUTF() else null
}
@OptIn(UnstableApi::class) fun readWholeDownload(cache: Cache, trackId: String): ByteArray? { val k = StreamUriResolver.uriFor(trackId).toString(); val l = wholeLength(cache, k)?.takeIf { it <= 160L * 1024 * 1024 } ?: return null; return ByteArray(l.toInt()).let { b -> b.takeIf { readCached(cache, k, 0, b, 0, b.size) == b.size } } }
@OptIn(UnstableApi::class) fun cachedDownloadSource(cache: Cache, trackId: String): MediaDataSource? { val k = StreamUriResolver.uriFor(trackId).toString(); val l = wholeLength(cache, k) ?: return null; return object : MediaDataSource() { override fun readAt(pos: Long, buf: ByteArray, off: Int, sz: Int) = if (pos >= l) -1 else readCached(cache, k, pos, buf, off, minOf(sz.toLong(), l - pos).toInt()); override fun getSize() = l; override fun close() = Unit } }
@OptIn(UnstableApi::class) private fun wholeLength(cache: Cache, key: String) = ContentMetadata.getContentLength(cache.getContentMetadata(key)).takeIf { it > 0 && cache.isCached(key, 0, it) }
@OptIn(UnstableApi::class) private fun readCached(cache: Cache, key: String, pos: Long, into: ByteArray, off: Int, sz: Int): Int { val src = CacheDataSource(cache, null, CacheDataSource.FLAG_BLOCK_ON_CACHE); return try { src.open(DataSpec.Builder().setUri(key).setKey(key).setPosition(pos).setLength(sz.toLong()).build()); var d = 0; while (d < sz) { val r = src.read(into, off + d, sz - d); if (r == C.RESULT_END_OF_INPUT) break; d += r }; d } finally { src.close() } }
@OptIn(UnstableApi::class)
class SongDownloads(private val context: Context, resolver: StreamResolver, private val scope: CoroutineScope, wifiOnly: Flow<Boolean>) {
    private val database = StandaloneDatabaseProvider(context); val cache: Cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), database)
    val manager: DownloadManager = DownloadManager(context, database, cache, ResolvingDataSource.Factory(DefaultDataSource.Factory(context), StreamUriResolver(resolver, ::storedTrack)), Executor(Runnable::run)).apply { requirements = reqFor(true) }
    private val _songs = MutableStateFlow<List<SongDownload>>(emptyList()); val songs: StateFlow<List<SongDownload>> = _songs.asStateFlow(); private var downloads = emptyMap<String, Download>(); private var progressJob: Job? = null
    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(m: DownloadManager) { scope.launch { val s = withContext(Dispatchers.IO) { m.downloadIndex.getDownloads().use { c -> buildMap { while (c.moveToNext()) put(c.download.request.id, c.download) } } }; update(s + downloads) } }
            override fun onDownloadChanged(m: DownloadManager, d: Download, ex: Exception?) = update(downloads + (d.request.id to d)); override fun onDownloadRemoved(m: DownloadManager, d: Download) = update(downloads - d.request.id)
            override fun onRequirementsStateChanged(m: DownloadManager, r: Requirements, notMet: Int) = publish()
        }); scope.launch { wifiOnly.collect { manager.requirements = reqFor(it) } }
    }
    fun download(tracks: List<Track>) = tracks.forEach { t -> DownloadService.sendAddDownload(context, SitaraDownloadService::class.java, DownloadRequest.Builder(t.id, StreamUriResolver.uriFor(t.id)).setData(DownloadedTrack.encode(t)).build(), false) }
    fun remove(trackId: String) = DownloadService.sendRemoveDownload(context, SitaraDownloadService::class.java, trackId, false); fun removeAll() = DownloadService.sendRemoveAllDownloads(context, SitaraDownloadService::class.java, false)
    suspend fun enforceCap(capBytes: Long?, protectedTrackId: String?) { val p = evictionPlan(_songs.value, capBytes, protectedTrackId); if (!p.isNoop) { p.removeIds.forEach(::remove); update(downloads - p.removeIds.toSet()) } }
    suspend fun downloaded(): List<Track> = withContext(Dispatchers.IO) { manager.downloadIndex.getDownloads(Download.STATE_COMPLETED).use { c -> buildList { while (c.moveToNext()) add(c.download) } } }.sortedByDescending { it.startTimeMs }.mapNotNull { DownloadedTrack.decode(it.request.data) }
    suspend fun readWhole(trackId: String) = withContext(Dispatchers.IO) { readWholeDownload(cache, trackId) }; fun resumeUnfinished() = DownloadService.start(context, SitaraDownloadService::class.java)
    private fun update(next: Map<String, Download>) { downloads = next; publish(); val active = next.values.any { it.state == Download.STATE_DOWNLOADING }; if (active && progressJob == null) progressJob = scope.launch { while (true) { delay(1_000L); downloads = downloads + manager.currentDownloads.associateBy { it.request.id }; publish() } } else if (!active) { progressJob?.cancel(); progressJob = null } }
    private fun publish() { val nm = manager.notMetRequirements; _songs.value = downloads.values.filter { it.state != Download.STATE_REMOVING }.sortedByDescending { it.startTimeMs }.mapNotNull { d -> DownloadedTrack.decode(d.request.data)?.let { SongDownload(it, downloadState(d.state, nm), downloadPercent(d.percentDownloaded), d.bytesDownloaded, d.startTimeMs) } } }
    private fun storedTrack(id: String) = manager.downloadIndex.getDownload(id)?.request?.data?.let(DownloadedTrack::decode); private fun reqFor(w: Boolean) = Requirements(if (w) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
}

// --- Sitara Connect LAN Remote & Jam ---
data class ConnectQueueItem(val index: Int, val title: String, val artist: String, val durationMs: Long = 0L)
data class ConnectState(val trackTitle: String? = null, val artist: String? = null, val album: String? = null, val positionMs: Long = 0L, val durationMs: Long = 0L, val isPlaying: Boolean = false, val shuffled: Boolean = false, val repeatMode: String = "OFF", val liked: Boolean = false, val upNext: List<ConnectQueueItem> = emptyList(), val activeLyricLine: String? = null, val artworkUrl: String? = null, val guestsCount: Int = 0)
data class ConnectQueueAddRequest(val query: String, val title: String? = null, val artist: String? = null, val guest: String? = null)
data class ConnectServerStatus(val running: Boolean = false, val host: String? = null, val port: Int = -1, val pin: String? = null) { val url get() = if (running && host != null && port > 0) "http://$host:$port" else null }
fun interface ConnectStateProvider { fun currentState(): ConnectState }
fun interface ConnectCommandHandler { fun onCommand(command: ConnectCommand) }
fun interface ConnectQueueAddHandler { fun onAddToQueue(request: ConnectQueueAddRequest): Boolean }
sealed interface ConnectCommand { data object TogglePlay : ConnectCommand; data object Next : ConnectCommand; data object Previous : ConnectCommand; data object ToggleShuffle : ConnectCommand; data object CycleRepeat : ConnectCommand; data object ToggleLike : ConnectCommand; data class Seek(val positionMs: Long) : ConnectCommand; data class PlayQueueIndex(val index: Int) : ConnectCommand }
class SitaraConnectServer(private val stateProvider: ConnectStateProvider, private val commandHandler: ConnectCommandHandler, private val bindAddress: InetAddress = InetAddress.getLoopbackAddress(), private val port: Int = DEFAULT_PORT, pin: String? = null, private val queueAddHandler: ConnectQueueAddHandler? = null, private val clock: () -> Long = System::currentTimeMillis) : AutoCloseable {
    val pin: String = pin?.also { require(it.length == PIN_LENGTH && it.all { c -> c in '0'..'9' }) { "PIN must be $PIN_LENGTH digits" } } ?: generatePin()
    private val pinBytes = this.pin.toByteArray(); private val lock = Any(); private val running = AtomicBoolean(false); private val activeSockets = ConcurrentHashMap.newKeySet<Socket>(); private val jamGuests = ConcurrentHashMap<String, Long>()
    @Volatile private var serverSocket: ServerSocket? = null; private var acceptThread: Thread? = null; private var workers: ExecutorService? = null
    private val _status = MutableStateFlow(ConnectServerStatus()); val status: StateFlow<ConnectServerStatus> = _status.asStateFlow()
    val boundPort get() = serverSocket?.takeIf { !it.isClosed }?.localPort ?: -1; val isRunning get() = running.get()
    fun start() = synchronized(lock) {
        if (running.get()) return; val socket = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(bindAddress, port), 16) }; val ids = AtomicInteger(1)
        val pool = ThreadPoolExecutor(2, 8, 30L, TimeUnit.SECONDS, ArrayBlockingQueue(32)) { Thread(it, "sitara-connect-${ids.getAndIncrement()}").apply { isDaemon = true } }
        serverSocket = socket; workers = pool; running.set(true); _status.value = ConnectServerStatus(true, if (bindAddress.isAnyLocalAddress) localIpv4Address() ?: bindAddress.hostAddress else bindAddress.hostAddress, socket.localPort, pin)
        acceptThread = Thread({ acceptLoop(socket, pool) }, "sitara-connect-accept").apply { isDaemon = true; start() }
    }
    fun stop() { val (s, t, p) = synchronized(lock) { if (!running.getAndSet(false) && serverSocket == null) return; Triple(serverSocket, acceptThread, workers).also { serverSocket = null; acceptThread = null; workers = null; _status.value = ConnectServerStatus() } }; runCatching { s?.close() }; activeSockets.forEach { runCatching { it.close() } }; activeSockets.clear(); jamGuests.clear(); p?.shutdownNow(); runCatching { t?.join(2_000L) }; runCatching { p?.awaitTermination(2_000L, TimeUnit.MILLISECONDS) } }
    override fun close() = stop()
    private fun acceptLoop(server: ServerSocket, pool: ExecutorService) { while (running.get() && !server.isClosed) { val client = try { server.accept() } catch (_: SocketException) { break } catch (_: IOException) { if (!running.get()) break else continue }; if (!running.get()) { runCatching { client.close() }; break }; activeSockets += client; try { pool.execute { handleClient(client) } } catch (_: RejectedExecutionException) { activeSockets -= client; runCatching { writeJson(client.getOutputStream(), 503, "Service Unavailable", """{"error":"server_busy"}""") }; runCatching { client.close() } } } }
    private fun handleClient(socket: Socket) {
        try {
            socket.soTimeout = 5_000; val inp = socket.getInputStream(); val out = socket.getOutputStream()
            when (val p = parseReq(inp) ?: return) {
                is Parse.Err -> { writeJson(out, p.st, p.rsn, """{"error":"${esc(p.code)}"}"""); runCatching { socket.shutdownOutput() }; runCatching { val s = ByteArray(1024); var r = 65_536; while (r > 0 && inp.available() > 0) { val n = inp.read(s, 0, minOf(s.size, r)); if (n <= 0) break; r -= n } } }
                is Parse.Req -> { route(p, socket.inetAddress?.hostAddress ?: "guest", out); runCatching { socket.shutdownOutput() } }
            }
        } catch (_: IOException) {} finally { activeSockets -= socket; runCatching { socket.close() } }
    }
    private fun route(r: Parse.Req, host: String, out: OutputStream) = when (r.path) {
        "/" -> if (r.method != "GET") err405(out, "GET") else writeResp(out, 200, "OK", "text/html; charset=utf-8", REMOTE_HTML, "Content-Security-Policy" to REMOTE_CSP)
        "/api/health" -> if (r.method != "GET") err405(out, "GET") else ok(out, """{"app":"sitara","protocol":1}""")
        "/api/state" -> if (r.method != "GET") {
            err405(out, "GET")
        } else if (!authed(r.h)) {
            err401(out)
        } else {
            runSafeJson(out) { stateJson(stateProvider.currentState()) }
        }
        "/api/jam" -> if (r.method != "GET") {
            err405(out, "GET")
        } else if (!authed(r.h)) {
            err401(out)
        } else {
            runSafeJson(out) { val now = clock(); val gk = r.h["x-sitara-guest"]?.trim()?.takeIf { it.isNotEmpty() }?.let { "guest:${it.lowercase(Locale.ROOT)}" } ?: "ip:$host"; jamGuests[gk] = now; jamGuests.entries.removeIf { now - it.value > GUEST_TTL_MS }; stateProvider.currentState().let { jamJson(it, now, maxOf(it.guestsCount, jamGuests.size)) } }
        }
        "/api/command" -> if (r.method != "POST") {
            err405(out, "POST")
        } else if (!authed(r.h)) {
            err401(out)
        } else {
            cmdOf(r.body)?.let { c -> runSafeJson(out) { commandHandler.onCommand(c); """{"ok":true}""" } } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_command"}""")
        }
        "/api/queue/add" -> if (r.method != "POST") {
            err405(out, "POST")
        } else if (!authed(r.h)) {
            err401(out)
        } else {
            queueAddOf(r.body)?.let { req -> val h = queueAddHandler; if (h == null) writeJson(out, 501, "Not Implemented", """{"error":"queue_add_unavailable"}""") else runCatching { h.onAddToQueue(req) }.fold({ acc -> if (acc) { req.guest?.let { g -> jamGuests["guest:${g.lowercase(Locale.ROOT)}"] = clock() }; ok(out, """{"ok":true,"query":"${esc(req.query)}"}""") } else writeJson(out, 422, "Unprocessable Content", """{"error":"queue_add_rejected"}""") }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") }) } ?: writeJson(out, 400, "Bad Request", """{"error":"invalid_queue_request"}""")
        }
        else -> writeJson(out, 404, "Not Found", """{"error":"not_found"}""")
    }
    private fun authed(h: Map<String, String>) = h["x-sitara-pin"]?.let { MessageDigest.isEqual(pinBytes, it.toByteArray()) } == true
    private fun ok(out: OutputStream, j: String) = writeJson(out, 200, "OK", j); private fun err401(out: OutputStream) = writeJson(out, 401, "Unauthorized", """{"error":"unauthorized"}""")
    private fun err405(out: OutputStream, allow: String) = writeJson(out, 405, "Method Not Allowed", """{"error":"method_not_allowed"}""", "Allow" to allow)
    private fun runSafeJson(out: OutputStream, block: () -> String) = runCatching(block).fold({ ok(out, it) }, { writeJson(out, 500, "Internal Server Error", """{"error":"internal_error"}""") })
    private fun writeJson(out: OutputStream, st: Int, r: String, b: String, extra: Pair<String, String>? = null) = writeResp(out, st, r, "application/json; charset=utf-8", b, extra)
    private fun writeResp(out: OutputStream, st: Int, rsn: String, ct: String, body: String, extra: Pair<String, String>? = null) { val bytes = body.toByteArray(); out.write(("HTTP/1.1 $st $rsn\r\nContent-Type: $ct\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nX-Frame-Options: DENY\r\nReferrer-Policy: no-referrer\r\n" + (extra?.let { "${it.first}: ${it.second}\r\n" } ?: "") + "\r\n").toByteArray(Charsets.US_ASCII)); out.write(bytes); out.flush() }
    private sealed interface Parse { class Req(val method: String, val path: String, val h: Map<String, String>, val body: ByteArray) : Parse; class Err(val st: Int, val rsn: String, val code: String) : Parse }
    private fun bad(c: String) = Parse.Err(400, "Bad Request", c)
    private fun parseReq(input: InputStream): Parse? {
        val hb = readHdr(input) ?: return null; if (hb.size > 8192) return Parse.Err(431, "Request Header Fields Too Large", "headers_too_large")
        val lines = hb.toString(Charsets.ISO_8859_1).split("\r\n"); val p = lines.firstOrNull()?.takeIf { it.isNotEmpty() }?.split(' ') ?: return bad("malformed_request_line")
        if (p.size != 3) return bad("malformed_request_line"); val (m, t, v) = p
        if (m.isEmpty() || !m.all { it in 'A'..'Z' }) return bad("invalid_method"); if (!t.startsWith("/") || t.any { it.code < 0x20 || it.code == 0x7F }) return bad("invalid_target"); if (v != "HTTP/1.1" && v != "HTTP/1.0") return bad("unsupported_http_version")
        val h = HashMap<String, String>(); var clSeen = false; var cl = 0
        for (i in 1 until lines.size) { val l = lines[i].ifEmpty { continue }; val col = l.indexOf(':').takeIf { it > 0 } ?: return bad("malformed_header"); val k = l.substring(0, col).trim().lowercase(Locale.ROOT); if (k.isEmpty() || k.any { it.code <= 0x20 }) return bad("malformed_header_name"); val vs = l.substring(col + 1).trim(); when (k) { "transfer-encoding" -> return bad("unsupported_transfer_encoding"); "content-length" -> { if (clSeen) return bad("duplicate_content_length"); clSeen = true; cl = vs.toIntOrNull()?.takeIf { it >= 0 } ?: return bad("invalid_content_length"); if (cl > MAX_BODY_BYTES) return Parse.Err(413, "Payload Too Large", "payload_too_large") }; else -> h[k] = vs } }
        val body = if (cl > 0) try { ByteArray(cl).also { b -> var o = 0; while (o < cl) { val n = input.read(b, o, cl - o); if (n < 0) throw EOFException(); o += n } } } catch (_: EOFException) { return bad("truncated_body") } else ByteArray(0)
        return Parse.Req(m, t.substringBefore('?'), h, body)
    }
    private fun readHdr(input: InputStream): ByteArray? { val out = ByteArrayOutputStream(512); var st = 0; while (true) { val b = input.read(); if (b < 0) return if (out.size() == 0) null else out.toByteArray(); out.write(b); if (out.size() > 8192) return out.toByteArray(); st = when { st == 0 && b == 13 -> 1; st == 1 && b == 10 -> 2; st == 2 && b == 13 -> 3; st == 3 && b == 10 -> return out.toByteArray().copyOf(out.size() - 4); b == 13 -> 1; else -> 0 } } }
    private fun StringBuilder.fld(k: String, v: String?) { append("\"$k\":"); if (v == null) append("null") else append('"').append(esc(v)).append('"') }
    private fun StringBuilder.appendUpNext(s: ConnectState) = s.upNext.forEachIndexed { i, it -> if (i > 0) append(','); append("{\"index\":${it.index},"); fld("title", it.title); append(','); fld("artist", it.artist); append(",\"durationMs\":${it.durationMs.coerceAtLeast(0L)}}") }
    private fun stateJson(s: ConnectState) = buildString(512) { append('{'); fld("title", s.trackTitle); append(','); fld("artist", s.artist); append(','); fld("album", s.album); append(",\"positionMs\":${s.positionMs.coerceAtLeast(0L)},\"durationMs\":${s.durationMs.coerceAtLeast(0L)},\"isPlaying\":${s.isPlaying},\"shuffled\":${s.shuffled},"); fld("repeatMode", s.repeatMode); append(",\"liked\":${s.liked},\"upNext\":["); appendUpNext(s); append("],"); fld("activeLyricLine", s.activeLyricLine); append(','); fld("artworkUrl", s.artworkUrl); append('}') }
    private fun jamJson(s: ConnectState, nowMs: Long, guestsCount: Int) = buildString(512) { append("{\"jamProtocol\":2,\"serverEpochMs\":$nowMs,\"positionMs\":${s.positionMs.coerceAtLeast(0L)},\"durationMs\":${s.durationMs.coerceAtLeast(0L)},\"isPlaying\":${s.isPlaying},"); fld("trackTitle", s.trackTitle); append(','); fld("artist", s.artist); append(','); fld("album", s.album); append(','); fld("activeLyricLine", s.activeLyricLine); append(','); fld("artworkUrl", s.artworkUrl); append(",\"guestsCount\":${guestsCount.coerceAtLeast(0)},\"upNext\":["); appendUpNext(s); append("]}") }
    private fun queueAddOf(body: ByteArray): ConnectQueueAddRequest? { val o = body.takeIf { it.isNotEmpty() }?.let { parseObj(it.toString(Charsets.UTF_8)) } ?: return null; val t = (o["title"] as? String)?.trim()?.takeIf { it.isNotEmpty() }; val a = (o["artist"] as? String)?.trim()?.takeIf { it.isNotEmpty() }; val g = (o["guest"] as? String)?.trim()?.takeIf { it.isNotEmpty() }; val q = (o["query"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: listOfNotNull(a, t).joinToString(" ").trim().takeIf { it.isNotEmpty() } ?: return null; return ConnectQueueAddRequest(q, t, a, g) }
    private fun esc(s: String) = buildString(s.length + 8) { for (c in s) when (c) { '\\' -> append("\\\\"); '"' -> append("\\\""); '\b' -> append("\\b"); '\u000C' -> append("\\f"); '\n' -> append("\\n"); '\r' -> append("\\r"); '\t' -> append("\\t"); else -> if (c.code < 0x20) append(String.format(Locale.ROOT, "\\u%04x", c.code)) else append(c) } }
    private fun cmdOf(body: ByteArray): ConnectCommand? { val o = body.takeIf { it.isNotEmpty() }?.let { parseObj(it.toString(Charsets.UTF_8)) } ?: return null; return when (o["command"] as? String) { "toggle_play" -> ConnectCommand.TogglePlay; "next" -> ConnectCommand.Next; "previous" -> ConnectCommand.Previous; "toggle_shuffle" -> ConnectCommand.ToggleShuffle; "cycle_repeat" -> ConnectCommand.CycleRepeat; "toggle_like" -> ConnectCommand.ToggleLike; "seek" -> (o["positionMs"] as? Long)?.takeIf { it >= 0L }?.let(ConnectCommand::Seek); "play_queue_index" -> (o["index"] as? Long)?.takeIf { it in 0L..Int.MAX_VALUE }?.let { ConnectCommand.PlayQueueIndex(it.toInt()) }; else -> null } }
    private fun parseObj(src: String): Map<String, Any?>? {
        fun ws(s: Int): Int { var k = s; while (k < src.length && src[k] in " \t\r\n") k++; return k }
        fun str(s: Int): Pair<String, Int>? { if (s >= src.length || src[s] != '"') return null; val sb = StringBuilder(); var i = s + 1; while (i < src.length) when (val c = src[i]) { '"' -> return sb.toString() to (i + 1); '\\' -> { if (++i >= src.length) return null; when (val e = src[i]) { '"', '\\', '/' -> sb.append(e); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t'); 'u' -> { if (i + 4 >= src.length) return null; sb.append((src.substring(i + 1, i + 5).toIntOrNull(16) ?: return null).toChar()); i += 4 }; else -> return null }; i++ }; else -> if (c.code < 0x20) return null else { sb.append(c); i++ } }; return null }
        fun scalar(s: Int): Pair<Any?, Int>? = src.getOrNull(s)?.let { when (it) { '"' -> str(s); 't' -> if (src.startsWith("true", s)) true to (s + 4) else null; 'f' -> if (src.startsWith("false", s)) false to (s + 5) else null; 'n' -> if (src.startsWith("null", s)) null to (s + 4) else null; '-', in '0'..'9' -> { var i = if (it == '-') s + 1 else s; val d0 = i; while (i < src.length && src[i] in '0'..'9') i++; if (i == d0 || (i - d0 > 1 && src[d0] == '0') || (i < src.length && src[i] in ".eE")) return null; (src.substring(s, i).toLongOrNull() ?: return null) to i }; else -> null } }
        var i = ws(0); if (i >= src.length || src[i] != '{') return null; i = ws(i + 1); val res = LinkedHashMap<String, Any?>(); if (i < src.length && src[i] == '}') return if (ws(i + 1) == src.length) res else null
        while (true) { val (k, ak) = str(i) ?: return null; i = ws(ak); if (i >= src.length || src[i] != ':') return null; val (v, av) = scalar(ws(i + 1)) ?: return null; res[k] = v; i = ws(av); if (i >= src.length) return null; when (src[i]) { ',' -> i = ws(i + 1); '}' -> return if (ws(i + 1) == src.length) res else null; else -> return null } }
    }
    companion object {
        const val DEFAULT_PORT = 8742; const val PIN_LENGTH = 6; const val MAX_BODY_BYTES = 4096; const val PIN_HEADER = "X-Sitara-Pin"; private const val GUEST_TTL_MS = 120_000L
        private const val REMOTE_CSP = "default-src 'none'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; img-src https: http: data:;"; private val SECURE_RANDOM = SecureRandom()
        fun generatePin() = String.format(Locale.ROOT, "%06d", SECURE_RANDOM.nextInt(1_000_000))
        fun localIpv4Address() = runCatching { NetworkInterface.getNetworkInterfaces()?.asSequence()?.filter { it.isUp && !it.isLoopback }?.flatMap { it.inetAddresses.asSequence() }?.firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }?.hostAddress }.getOrNull()
        private const val REMOTE_HTML = "<!doctype html><html><head><meta charset=utf-8><meta name=viewport content='width=device-width,initial-scale=1'><title>Sitara Connect</title><style>" +
            ":root{color-scheme:dark}*{box-sizing:border-box}body{margin:0;min-height:100vh;background:radial-gradient(circle at 20% 10%,rgba(245,184,65,.18),transparent 42%),radial-gradient(circle at 85% 25%,rgba(124,92,255,.16),transparent 46%),#090a0d;color:#f5f2ec;font-family:-apple-system,BlinkMacSystemFont,system-ui,sans-serif;padding:18px;display:flex;justify-content:center}" +
            ".shell{width:100%;max-width:680px}.hdr{display:flex;align-items:center;justify-content:space-between;margin:4px 0 14px}.brand{font-weight:700;font-size:1.15rem;letter-spacing:-.02em}" +
            ".pill{display:inline-flex;align-items:center;gap:6px;padding:6px 12px;border-radius:999px;background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.12);backdrop-filter:blur(18px);font-size:.8rem;color:#f5d58a}" +
            ".dot{width:7px;height:7px;border-radius:50%;background:#34d399;box-shadow:0 0 8px #34d399}.card{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.12);border-radius:22px;padding:20px;margin:12px 0;backdrop-filter:blur(26px);box-shadow:0 18px 40px rgba(0,0,0,.4)}" +
            ".hidden{display:none!important}.row{display:flex;gap:10px;align-items:center;flex-wrap:wrap}.now{display:flex;gap:16px;align-items:center}.art{width:72px;height:72px;border-radius:14px;object-fit:cover;background:rgba(255,255,255,.08);flex-shrink:0}" +
            ".meta{min-width:0;flex:1}.meta h3{margin:0 0 4px;font-size:1.15rem;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}.meta p{margin:0;color:rgba(245,242,236,.68);font-size:.9rem}" +
            ".lyric{margin:14px 0 6px;padding:10px 14px;border-radius:14px;background:rgba(245,184,65,.11);border:1px solid rgba(245,184,65,.24);color:#fde6b0;font-size:.95rem;text-align:center}" +
            ".times{display:flex;justify-content:space-between;font-size:.78rem;color:rgba(245,242,236,.58);margin:4px 0 12px}" +
            "input[type=range]{width:100%;accent-color:#f5b841}input[type=text],input[type=password]{background:rgba(255,255,255,.07);color:#f5f2ec;border:1px solid rgba(255,255,255,.14);border-radius:12px;padding:10px 12px;font-size:.95rem;outline:none;flex:1;min-width:120px}" +
            "button{background:rgba(255,255,255,.09);color:#f5f2ec;border:1px solid rgba(255,255,255,.14);border-radius:13px;padding:10px 14px;cursor:pointer;font-weight:600;transition:transform .12s}.pri{background:#f5b841;color:#110d04;border:none;font-weight:700}" +
            ".ctrls{display:grid;grid-template-columns:repeat(6,1fr);gap:8px;margin-top:8px}.qlist{list-style:none;padding:0;margin:10px 0 0;display:flex;flex-direction:column;gap:6px}.qlist li{padding:10px 12px;border-radius:12px;background:rgba(255,255,255,.04);border:1px solid rgba(255,255,255,.08);cursor:pointer;display:flex;justify-content:space-between;gap:8px;font-size:.9rem}" +
            ".muted{color:rgba(245,242,236,.55);font-size:.82rem}</style></head><body><div class=shell><div class=hdr><span class=brand>Sitara Connect</span><span id=jamBadge class='pill hidden'><span class=dot></span><span id=jamStatus>Jam v2</span></span></div>" +
            "<div id=pinGate class=card><div class=row><input id=pinInput type=password maxlength=6 placeholder='6-digit PIN'><button id=unlockBtn class=pri>Join Jam</button></div><div id=pinErr class=muted style='margin-top:8px'></div></div>" +
            "<div id=remote class=hidden><div class=card><div class=now><img id=artImg class='art hidden' alt=''><div class=meta><h3 id=trackTitle>Nothing playing</h3><p id=trackSub></p></div></div>" +
            "<div id=lyricBanner class='lyric hidden'></div><input id=scrubber type=range min=0 max=1000 value=0><div class=times><span id=posTxt>0:00</span><span id=durTxt>0:00</span></div>" +
            "<div class=ctrls><button id=shuffleBtn>Shuf</button><button id=prevBtn>Prev</button><button id=playBtn class=pri>Play</button><button id=nextBtn>Next</button><button id=repeatBtn>Rep</button><button id=likeBtn>Like</button></div></div>" +
            "<div class=card><div class=muted style='margin-bottom:8px'>Add Song to Jam</div><div class=row><input id=jamGuest type=text maxlength=40 placeholder='Your name'><input id=jamQuery type=text maxlength=180 placeholder='Song or artist...'><button id=jamAddBtn class=pri>Add</button></div><div id=jamMsg class=muted style='margin-top:8px'></div></div>" +
            "<div class=card><div class=muted>Up Next</div><ul id=queueList class=qlist></ul></div></div></div>" +
            "<script>var $=function(i){return document.getElementById(i)},pin=sessionStorage.getItem('sitara_pin')||'',jam={pos:0,dur:0,playing:false,at:0};function fmt(ms){var s=Math.max(0,Math.floor(ms/1000)),m=Math.floor(s/60);return m+':'+(s%60<10?'0':'')+(s%60)}function hdrs(){var g=$('jamGuest')?$('jamGuest').value.trim():'';var h={'Content-Type':'application/json','X-Sitara-Pin':pin};if(g)h['X-Sitara-Guest']=g;return h}function cmd(p){fetch('/api/command',{method:'POST',headers:hdrs(),body:JSON.stringify(p)}).then(function(r){if(r.ok)load()})}function load(){fetch('/api/state',{headers:{'X-Sitara-Pin':pin}}).then(function(r){if(r.status===401){$('pinErr').textContent='Invalid PIN';return null}if(r.ok)return r.json()}).then(function(d){if(!d)return;sessionStorage.setItem('sitara_pin',pin);$('pinErr').textContent='';$('pinGate').classList.add('hidden');$('remote').classList.remove('hidden');$('jamBadge').classList.remove('hidden');render(d.title,d.artist,d.album,d.positionMs,d.durationMs,d.isPlaying,d.activeLyricLine,d.artworkUrl,d.upNext);syncJam()})}" +
            "function syncJam(){fetch('/api/jam',{headers:hdrs()}).then(function(r){if(r.ok)return r.json()}).then(function(j){if(!j)return;jam={pos:j.positionMs||0,dur:j.durationMs||0,playing:!!j.isPlaying,at:Date.now()};$('jamStatus').textContent='Jam v'+j.jamProtocol+' · '+(j.guestsCount||1)+' synced';render(j.trackTitle,j.artist,j.album,j.positionMs,j.durationMs,j.isPlaying,j.activeLyricLine,j.artworkUrl,j.upNext)})}" +
            "function render(title,artist,album,pos,dur,playing,lyric,art,upNext){$('trackTitle').textContent=title||'Nothing playing';$('trackSub').textContent=[artist,album].filter(Boolean).join(' - ');$('playBtn').textContent=playing?'Pause':'Play';if(art){$('artImg').src=art;$('artImg').classList.remove('hidden')}else{$('artImg').classList.add('hidden')}if(lyric){$('lyricBanner').textContent=lyric;$('lyricBanner').classList.remove('hidden')}else{$('lyricBanner').classList.add('hidden')}$('scrubber').max=Math.max(1,dur||0);$('scrubber').value=pos||0;$('posTxt').textContent=fmt(pos||0);$('durTxt').textContent=fmt(dur||0);var ql=$('queueList');ql.textContent='';(upNext||[]).forEach(function(it){var li=document.createElement('li');var left=document.createElement('span');left.textContent=it.title+' - '+it.artist;var right=document.createElement('span');right.className='muted';right.textContent=fmt(it.durationMs||0);li.appendChild(left);li.appendChild(right);li.onclick=function(){cmd({command:'play_queue_index',index:it.index})};ql.appendChild(li)})}" +
            "$('unlockBtn').onclick=function(){pin=$('pinInput').value.trim();load()};$('jamAddBtn').onclick=function(){var q=$('jamQuery').value.trim();if(!q)return;fetch('/api/queue/add',{method:'POST',headers:hdrs(),body:JSON.stringify({query:q,guest:$('jamGuest').value.trim()})}).then(function(r){$('jamMsg').textContent=r.ok?'Added to Jam queue':'Could not add song';if(r.ok){$('jamQuery').value='';syncJam()}})};" +
            "[['playBtn','toggle_play'],['prevBtn','previous'],['nextBtn','next'],['shuffleBtn','toggle_shuffle'],['repeatBtn','cycle_repeat'],['likeBtn','toggle_like']].forEach(function(x){$(x[0]).onclick=function(){cmd({command:x[1]})}});$('scrubber').onchange=function(){cmd({command:'seek',positionMs:Math.round(Number(this.value))})};setInterval(function(){if(pin.length===6&&!$('remote').classList.contains('hidden'))syncJam()},4000);if(pin.length===6)load();</script></body></html>"
    }
}

// --- Media3 Service & Session ---
interface PlayerPort { val isPlaying: Boolean; val positionMs: Long; val durationMs: Long; fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean); fun reorder(entries: List<QueueEntry>, index: Int); fun insert(index: Int, entries: List<QueueEntry>); fun move(from: Int, to: Int); fun remove(index: Int); fun seekToItem(index: Int, positionMs: Long); fun seekTo(positionMs: Long); fun play(); fun pause(); fun setRepeatMode(mode: RepeatMode); fun setPauseAtEndOfItem(enabled: Boolean); fun setTuning(tuning: PlaybackTuning); fun setSleepGain(gain: Float) {} }
@OptIn(UnstableApi::class)
class Media3PlayerPort(private val player: ExoPlayer) : PlayerPort {
    internal val sleepGain = SleepGain(); internal val gain = PlayerGain(sleepGain) { player.volume = it }; @Volatile private var tracks: Map<String, Track> = emptyMap(); fun track(id: String) = tracks[id]
    override val isPlaying get() = player.isPlaying; override val positionMs get() = player.currentPosition; override val durationMs get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0
    override fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean) { tracks = entries.associate { it.track.id to it.track }; player.setMediaItems(entries.map(::toItem), index, 0); player.prepare(); player.playWhenReady = play }
    override fun reorder(entries: List<QueueEntry>, index: Int) { val cur = player.currentMediaItemIndex; val cnt = player.mediaItemCount; if (cur + 1 < cnt) player.removeMediaItems(cur + 1, cnt); if (cur > 0) player.removeMediaItems(0, cur); player.addMediaItems(0, entries.take(index).map(::toItem)); player.addMediaItems(entries.drop(index + 1).map(::toItem)) }
    override fun insert(index: Int, entries: List<QueueEntry>) { tracks = tracks + entries.associate { it.track.id to it.track }; player.addMediaItems(index, entries.map(::toItem)) }
    override fun move(from: Int, to: Int) = player.moveMediaItem(from, to); override fun remove(index: Int) = player.removeMediaItem(index); override fun seekToItem(index: Int, positionMs: Long) = player.seekTo(index, positionMs); override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    override fun play() { if (player.playbackState == Player.STATE_IDLE) player.prepare(); player.play() }; override fun pause() = player.pause()
    override fun setRepeatMode(mode: RepeatMode) { player.repeatMode = when (mode) { RepeatMode.OFF -> Player.REPEAT_MODE_OFF; RepeatMode.ALL -> Player.REPEAT_MODE_ALL; RepeatMode.ONE -> Player.REPEAT_MODE_ONE } }
    override fun setPauseAtEndOfItem(enabled: Boolean) { player.pauseAtEndOfMediaItems = enabled }; override fun setTuning(tuning: PlaybackTuning) { player.playbackParameters = PlaybackParameters(tuning.speed, tuning.pitch) }; override fun setSleepGain(gain: Float) = sleepGain.set(gain)
    private fun toItem(e: QueueEntry) = MediaItem.Builder().setMediaId(e.uid.toString()).setUri(StreamUriResolver.uriFor(e.track.id)).setMediaMetadata(MediaMetadata.Builder().setTitle(e.track.title).setArtist(e.track.artist).setAlbumTitle(e.track.album).setArtworkUri(e.track.artwork.imageUrl?.toUri()).build()).build()
}
@OptIn(UnstableApi::class)
internal class WordedErrors(player: Player, private val songFailed: () -> String = { "Couldn’t play this song. Try again, skip it, or play a download." }) : ForwardingSimpleBasePlayer(player) {
    private var worded: Pair<PlaybackException, PlaybackException>? = null
    override fun getState(): State { val st = super.getState(); val err = st.playerError ?: return st; val shown = worded?.takeIf { it.first === err }?.second ?: PlaybackException(songFailed(), err, err.errorCode).also { worded = err to it }; return st.buildUpon().setPlayerError(shown).build() }
}
data class ControllerIdentity(val packageName: String, val uid: Int, val isTrusted: Boolean, val isMediaNotification: Boolean, val isCar: Boolean)
enum class ControllerAccess { FULL, BROWSE, PLAYBACK_ONLY, REJECT }
object ControllerPolicy {
    val PLAYBACK_COMMANDS: Set<Int> = setOf(Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA, Player.COMMAND_GET_AUDIO_ATTRIBUTES, Player.COMMAND_RELEASE)
    val BROWSE_COMMANDS: Set<Int> = PLAYBACK_COMMANDS + Player.COMMAND_SET_MEDIA_ITEM
    fun access(c: ControllerIdentity, ownUid: Int) = when { c.isCar -> ControllerAccess.BROWSE; c.isMediaNotification -> ControllerAccess.PLAYBACK_ONLY; c.uid == ownUid -> ControllerAccess.FULL; c.isTrusted || c.uid in 0 until 10_000 -> ControllerAccess.PLAYBACK_ONLY; else -> ControllerAccess.REJECT }
}
@OptIn(UnstableApi::class)
internal object SessionActions {
    const val LIKE = "app.sitara.music.action.LIKE"; const val SHUFFLE = "app.sitara.music.action.SHUFFLE"; const val REPEAT = "app.sitara.music.action.REPEAT"
    val commands: SessionCommands = SessionCommands.Builder().apply { listOf(LIKE, SHUFFLE, REPEAT).forEach { add(SessionCommand(it, Bundle.EMPTY)) } }.build()
    fun buttons(c: Context, liked: Boolean, shuffled: Boolean, repeat: RepeatMode) = listOf(
        btn(LIKE, if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED, c.getString(if (liked) R.string.player_service_unlike else R.string.player_service_like)),
        btn(SHUFFLE, if (shuffled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF, c.getString(if (shuffled) R.string.player_service_shuffle_off else R.string.player_service_shuffle)),
        when (repeat) { RepeatMode.OFF -> btn(REPEAT, CommandButton.ICON_REPEAT_OFF, c.getString(R.string.player_service_repeat_all)); RepeatMode.ALL -> btn(REPEAT, CommandButton.ICON_REPEAT_ALL, c.getString(R.string.player_service_repeat_one)); RepeatMode.ONE -> btn(REPEAT, CommandButton.ICON_REPEAT_ONE, c.getString(R.string.player_service_repeat_off)) },
    )
    private fun btn(a: String, i: Int, n: String) = CommandButton.Builder(i).setDisplayName(n).setSessionCommand(SessionCommand(a, Bundle.EMPTY)).build()
}
sealed interface BrowseId {
    val mediaId: String; sealed interface SongList : BrowseId
    data object Root : BrowseId { override val mediaId = "root" }; data object Recent : SongList { override val mediaId = "recent" }; data object Liked : SongList { override val mediaId = "liked" }; data object Downloads : SongList { override val mediaId = "downloads" }
    data object Library : BrowseId { override val mediaId = "library" }; data object Playlists : BrowseId { override val mediaId = "playlists" }; data object Albums : BrowseId { override val mediaId = "albums" }; data object Artists : BrowseId { override val mediaId = "artists" }
    data class Playlist(val id: Long) : SongList { override val mediaId get() = "playlist/$id" }; data class Album(val id: String) : SongList { override val mediaId get() = "album/${esc(id)}" }; data class Artist(val id: String) : SongList { override val mediaId get() = "artist/${esc(id)}" }
    data class Search(val query: String) : SongList { override val mediaId get() = "search/${esc(query)}" }; data class Song(val parent: SongList, val trackId: String) : BrowseId { override val mediaId get() = "song/${esc(parent.mediaId)}/${esc(trackId)}" }
    companion object {
        private val fixed = listOf(Root, Recent, Liked, Downloads, Library, Playlists, Albums, Artists).associateBy { it.mediaId }
        fun parse(mediaId: String): BrowseId? {
            fixed[mediaId]?.let { return it }; val p = mediaId.split('/'); val v = p.getOrNull(1)?.let(::unesc)?.takeIf { it.isNotEmpty() } ?: return null
            return when { p.size == 2 && p[0] == "playlist" -> v.toLongOrNull()?.let(::Playlist); p.size == 2 && p[0] == "album" -> Album(v); p.size == 2 && p[0] == "artist" -> Artist(v); p.size == 2 && p[0] == "search" -> Search(v); p.size == 3 && p[0] == "song" -> (parse(v) as? SongList)?.let { pr -> unesc(p[2])?.takeIf { it.isNotEmpty() }?.let { Song(pr, it) } }; else -> null }
        }
        private fun esc(s: String) = URLEncoder.encode(s, "UTF-8"); private fun unesc(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrNull()
    }
}
data class BrowseNode(val id: BrowseId, val title: String, val subtitle: String? = null, val artworkUrl: String? = null) { val playable get() = id is BrowseId.Song }
interface LibraryContent { suspend fun recentlyPlayed(): List<Track>; suspend fun likedSongs(): List<Track>; suspend fun downloadedSongs(): List<Track>; suspend fun playlists(): List<PlaylistSummary>; suspend fun playlistSongs(id: Long): List<Track>; suspend fun savedAlbums(): List<Album>; suspend fun savedArtists(): List<Artist>; suspend fun albumSongs(id: String): List<Track>; suspend fun artistSongs(id: String): List<Track>; suspend fun searchSongs(query: String): List<Track> }
interface BrowseLabels { val recentlyPlayed get() = "Recently played"; val likedSongs get() = "Liked songs"; val downloads get() = "Downloads"; val downloadsSubtitle get() = "Play with no connection"; val library get() = "Library"; val playlists get() = "Playlists"; val albums get() = "Albums"; val artists get() = "Artists"; fun songCount(count: Int) = if (count == 1) "1 song" else "$count songs"; companion object { val English: BrowseLabels = object : BrowseLabels {} } }
internal class ResourceBrowseLabels(private val c: Context) : BrowseLabels {
    override val recentlyPlayed get() = c.getString(R.string.player_service_recently_played); override val likedSongs get() = c.getString(R.string.player_service_liked_songs); override val downloads get() = c.getString(R.string.player_service_downloads); override val downloadsSubtitle get() = c.getString(R.string.player_service_downloads_subtitle); override val library get() = c.getString(R.string.player_service_library); override val playlists get() = c.getString(R.string.player_service_playlists); override val albums get() = c.getString(R.string.player_service_albums); override val artists get() = c.getString(R.string.player_service_artists); override fun songCount(count: Int) = c.resources.getQuantityString(R.plurals.player_service_song_count, count, count)
}
class LibraryBrowser(private val content: LibraryContent, private val labels: BrowseLabels = BrowseLabels.English) {
    private var lastList: Pair<BrowseId.SongList, List<Track>>? = null; val root = BrowseNode(BrowseId.Root, "Sitara")
    suspend fun children(parent: BrowseId): List<BrowseNode>? = when (parent) {
        BrowseId.Root -> listOf(BrowseNode(BrowseId.Recent, labels.recentlyPlayed), BrowseNode(BrowseId.Liked, labels.likedSongs), BrowseNode(BrowseId.Downloads, labels.downloads, labels.downloadsSubtitle), BrowseNode(BrowseId.Library, labels.library))
        BrowseId.Library -> listOf(BrowseNode(BrowseId.Playlists, labels.playlists), BrowseNode(BrowseId.Albums, labels.albums), BrowseNode(BrowseId.Artists, labels.artists))
        BrowseId.Playlists -> content.playlists().map { BrowseNode(BrowseId.Playlist(it.id), it.name, labels.songCount(it.songCount), it.artwork?.imageUrl) }; BrowseId.Albums -> content.savedAlbums().map { BrowseNode(BrowseId.Album(it.id), it.title, it.artist, it.artwork.imageUrl) }
        BrowseId.Artists -> content.savedArtists().map { BrowseNode(BrowseId.Artist(it.id), it.name, artworkUrl = it.artwork.imageUrl) }; is BrowseId.SongList -> songs(parent, parent is BrowseId.Search).map { BrowseNode(BrowseId.Song(parent, it.id), it.title, it.artist, it.artwork.imageUrl) }; is BrowseId.Song -> null
    }
    suspend fun item(id: BrowseId): BrowseNode? { val p = when (id) { BrowseId.Root -> return root; BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, BrowseId.Library -> BrowseId.Root; BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists -> BrowseId.Library; is BrowseId.Playlist -> BrowseId.Playlists; is BrowseId.Album -> BrowseId.Albums; is BrowseId.Artist -> BrowseId.Artists; is BrowseId.Search -> return BrowseNode(id, id.query); is BrowseId.Song -> id.parent }; return children(p)?.firstOrNull { it.id == id } }
    suspend fun queueFor(song: BrowseId.Song): Pair<List<Track>, Int>? { val p = song.parent; val reused = songs(p, p is BrowseId.Album || p is BrowseId.Artist || p is BrowseId.Search); val tracks = if (reused.any { it.id == song.trackId }) reused else songs(p, false); return tracks.indexOfFirst { it.id == song.trackId }.takeIf { it >= 0 }?.let { tracks to it } }
    suspend fun search(query: String) = children(BrowseId.Search(query.trim())).orEmpty(); suspend fun voiceQueue(query: String) = if (query.isBlank()) content.likedSongs() else songs(BrowseId.Search(query.trim()), false)
    private suspend fun songs(list: BrowseId.SongList, reuse: Boolean): List<Track> { if (reuse) lastList?.let { (id, tracks) -> if (id == list) return tracks }; val tracks = when (list) { BrowseId.Recent -> content.recentlyPlayed(); BrowseId.Liked -> content.likedSongs(); BrowseId.Downloads -> content.downloadedSongs(); is BrowseId.Playlist -> content.playlistSongs(list.id); is BrowseId.Album -> content.albumSongs(list.id); is BrowseId.Artist -> content.artistSongs(list.id); is BrowseId.Search -> if (list.query.isBlank()) emptyList() else try { content.searchSongs(list.query) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() } }; lastList = list to tracks; return tracks }
}
@OptIn(UnstableApi::class)
internal fun BrowseNode.toMediaItem(): MediaItem = MediaItem.Builder().setMediaId(id.mediaId).setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setArtist(subtitle).setArtworkUri(artworkUrl?.toUri()).setIsPlayable(playable).setIsBrowsable(!playable)
        .setMediaType(when (id) { BrowseId.Root, BrowseId.Library -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED; BrowseId.Playlists -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS; BrowseId.Albums -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS; BrowseId.Artists -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS; BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, is BrowseId.Playlist, is BrowseId.Search -> MediaMetadata.MEDIA_TYPE_PLAYLIST; is BrowseId.Album -> MediaMetadata.MEDIA_TYPE_ALBUM; is BrowseId.Artist -> MediaMetadata.MEDIA_TYPE_ARTIST; is BrowseId.Song -> MediaMetadata.MEDIA_TYPE_MUSIC })
        .setExtras(when (id) { BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists -> bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM); is BrowseId.SongList -> bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM); else -> null }).build(),
).build()

object PlaybackEngineRegistry {
    private val _engine = MutableStateFlow<PlaybackEngine?>(null); val engine: StateFlow<PlaybackEngine?> = _engine.asStateFlow()
    private val _blend = MutableStateFlow<AutomixBlend?>(null); val blend: StateFlow<AutomixBlend?> = _blend.asStateFlow()
    internal val spectrumTap = AudioSpectrumTap(minEmitIntervalMs = 33L); val spectrum: StateFlow<SpectrumFrame> get() = spectrumTap.spectrum
    private val _signalPath = MutableStateFlow<AudioSignalPath?>(null); val signalPath: StateFlow<AudioSignalPath?> = _signalPath.asStateFlow(); @Volatile var audioSessionId = SystemEqualiserSession.NO_SESSION; internal set
    internal fun attach(e: PlaybackEngine) { _engine.value = e }; internal fun detach(e: PlaybackEngine) { _engine.compareAndSet(e, null) }; internal fun showBlend(b: AutomixBlend?) { _blend.value = b }; internal fun updateSignalPath(p: AudioSignalPath?) { _signalPath.value = p }
}
interface PlaybackDependencies {
    val streamResolver: StreamResolver; val downloadCache: Cache; val playbackSettings: Flow<SitaraSettings>; val libraryContent: LibraryContent
    val songBeats: SongBeatsStore? get() = null; val sponsorBlock: SponsorBlockSource? get() = null
    fun onListened(listen: Listen); fun onPlayStarted(track: Track); fun songGainDb(trackId: String): Flow<Int>
    fun isLiked(trackId: String): Flow<Boolean>; fun setLiked(track: Track, liked: Boolean); suspend fun savedQueue(): SavedQueue?; fun saveQueue(queue: SavedQueue)
}

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main); internal var session: MediaLibrarySession? = null; private set; internal val callback = SessionCallback()
    private lateinit var libraryBrowser: LibraryBrowser; private var engine: PlaybackEngine? = null; private var currentLiked = false; private lateinit var dependencies: PlaybackDependencies
    internal val leveller = LoudnessLeveller(); private val tailLeveller = LoudnessLeveller(); internal val equaliser = Equaliser(); internal val tailEqualiser = Equaliser()
    private val soundProcessor = SoundAudioProcessor(leveller, equaliser, SpatialSoundstage(), PlaybackEngineRegistry.spectrumTap); private val tailSoundProcessor = SoundAudioProcessor(tailLeveller, tailEqualiser, SpatialSoundstage())
    private var equaliserChoice = EqualiserSettings(); private var latestSettings = SitaraSettings(); private var systemEqualiserAvailable = false
    private val audioRouteRevision = MutableStateFlow(0); private var audioManager: AudioManager? = null
    private val deviceCallback = object : AudioDeviceCallback() { override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>?) { audioRouteRevision.value++ }; override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>?) { audioRouteRevision.value++ } }
    private val systemEqualiser = SystemEqualiserSession { open, sid -> sendBroadcast(Intent(if (open) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sid).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName).putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)) }
    internal lateinit var crossfader: Crossfader; private lateinit var analyser: SongAnalyser; internal lateinit var player: ExoPlayer; internal lateinit var tail: ExoPlayer
    override fun onCreate() {
        super.onCreate(); val deps = application as PlaybackDependencies; dependencies = deps; libraryBrowser = LibraryBrowser(deps.libraryContent, ResourceBrowseLabels(this))
        val streams = PrefetchingStreamResolver(deps.streamResolver, scope, ElapsedRealtimeTimeSource); lateinit var port: Media3PlayerPort
        val mediaSources = DefaultMediaSourceFactory(CacheDataSource.Factory().setCache(deps.downloadCache).setUpstreamDataSourceFactory(ResolvingDataSource.Factory(DefaultDataSource.Factory(this), StreamUriResolver(streams) { port.track(it) })).setCacheWriteDataSinkFactory(null))
        val music = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        fun buildPlayer(proc: SoundAudioProcessor, focus: Boolean) = ExoPlayer.Builder(this).setMediaSourceFactory(mediaSources).setRenderersFactory(SoundRenderersFactory(this, proc)).setAudioAttributes(music, focus).apply { if (focus) setHandleAudioBecomingNoisy(true) }.build()
        player = buildPlayer(soundProcessor, true); tail = buildPlayer(tailSoundProcessor, false); systemEqualiserAvailable = hasSystemEqualiser(); player.addListener(EqualiserListener()); port = Media3PlayerPort(player)
        val conn = getSystemService(ConnectivityManager::class.java); analyser = SongAnalyser(scope, deps.songBeats, MediaCodecRegionDecoder(this, streams, deps.downloadCache) { conn?.isActiveNetworkMetered == false })
        crossfader = Crossfader(player, tail, scope, { it.localConfiguration?.uri?.lastPathSegment?.let(port::track) }, analyser::beatsOf, onBlend = { p -> PlaybackEngineRegistry.showBlend(p?.outgoingGrid?.let { o -> p.incomingGrid?.let { AutomixBlend(o.bpm.roundToInt(), it.bpm.roundToInt(), p.bars) } }) }, processedMatchDb = { residualMatchDb(it, tailSoundProcessor.outputGainDb, soundProcessor.outputGainDb) }, sleepGain = port.sleepGain, sharedMainGain = port.gain) { tailLeveller.startFrom(leveller); tailEqualiser.trimDb = equaliser.trimDb }
        val eng = PlaybackEngine(port, scope, ElapsedRealtimeTimeSource, deps::onListened, deps::onPlayStarted) { track -> if (!deps.downloadCache.holdsWhole(StreamUriResolver.uriFor(track.id).toString())) streams.prepare(track) }
        player.addListener(EngineListener(eng)); engine = eng; session = MediaLibrarySession.Builder(this, WordedErrors(player) { getString(R.string.player_service_song_failed) }, callback).build()
        audioManager = runCatching { getSystemService(AudioManager::class.java) }.getOrNull()?.also { runCatching { it.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper())) } }
        PlaybackEngineRegistry.attach(eng); observe(eng, deps)
    }
    private fun observe(engine: PlaybackEngine, deps: PlaybackDependencies) {
        scope.launch { restoreSavedQueue(engine); engine.markQueueRestored(); keepSaving(engine, deps::saveQueue) }
        val curId = engine.state.map { it.queue.current?.id }.distinctUntilChanged()
        scope.launch { curId.flatMapLatest { it?.let(deps::songGainDb) ?: flowOf(0) }.catch { emit(0) }.collect { equaliser.trimDb = it } }
        scope.launch { combine(curId.flatMapLatest { it?.let(deps::isLiked) ?: flowOf(false) }.catch { emit(false) }, engine.state.map { it.queue.shuffled to it.queue.repeatMode }.distinctUntilChanged()) { l, (s, r) -> Triple(l, s, r) }.distinctUntilChanged().collect { (l, s, r) -> currentLiked = l; session?.setMediaButtonPreferences(SessionActions.buttons(this@PlaybackService, l, s, r)) } }
        scope.launch { combine(engine.state.map { it.queue.current to it.queue.upNext.firstOrNull() }.distinctUntilChanged(), deps.playbackSettings.map { it.automix }) { s, on -> s to on }.collect { (s, on) -> analyser.enabled = on; analyser.follow(s.first, s.second) } }
        scope.launch {
            combine(curId, deps.playbackSettings.map { it.sponsorBlockEnabled }.distinctUntilChanged()) { id, enabled -> id to enabled }.distinctUntilChanged().collectLatest { (id, en) ->
                val src = deps.sponsorBlock; engine.setSponsorSegments(id, if (!en || src == null || id == null || localUriOf(id) != null) emptyList() else try { withContext(Dispatchers.IO) { src.segments(id) } } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() })
            }
        }
        scope.launch { combine(engine.state.map { it.isPlaying }.distinctUntilChanged(), engine.sponsorSegments.map { it.isNotEmpty() }.distinctUntilChanged()) { p, h -> p && h }.distinctUntilChanged().collectLatest { active -> while (active) { engine.onProgress(player.currentPosition); delay(250L) } } }
        scope.launch {
            combine(deps.playbackSettings, curId, audioRouteRevision) { s, _, _ -> s }.collect { s ->
                latestSettings = s; listOf(soundProcessor, tailSoundProcessor).forEach { it.pureBypass = s.pureBypass; it.vocalCut = s.vocalCut.coerceIn(0f, 1f); it.crossfeedStrength = s.crossfeed.strength }
                listOf(leveller, tailLeveller).forEach { it.enabled = s.normalisation && !s.pureBypass; it.targetLufs = s.targetLufs }
                equaliserChoice = s.equaliser; routeEqualiser(); crossfader.windowMs = s.crossfadeSeconds * 1_000L; crossfader.automix = s.automix
                val skip = s.skipSilence && !s.pureBypass; player.skipSilenceEnabled = skip; tail.skipSilenceEnabled = skip
                val (route, bitExact) = detectAudioHardwareRoute(this@PlaybackService, soundProcessor.lastSampleRateHz, soundProcessor.lastChannelCount, soundProcessor.lastIsFloat)
                PlaybackEngineRegistry.updateSignalPath(AudioSignalPathBuilder.build(null, s, soundProcessor.lastSampleRateHz, soundProcessor.lastChannelCount, soundProcessor.lastIsFloat, soundProcessor.outputGainDb, engine.state.value.queue.current?.isLocal == true, nativeEngine = SitaraNativeCore.backendLabel, outputRoute = route, bitExactHardware = bitExact))
            }
        }
    }
    private fun routeEqualiser() {
        val bIn = equaliserChoice.builtIn(systemEqualiserAvailable); equaliser.settings = bIn; tailEqualiser.settings = bIn
        val w = if (bIn.enabled) bIn.spatialWidth else 0f; val b = if (bIn.enabled) bIn.bassWarmth else 0f; listOf(soundProcessor, tailSoundProcessor).forEach { it.spatialWidth = w; it.bassWarmth = b }
        systemEqualiser.update(equaliserChoice.systemActive(systemEqualiserAvailable) && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING), player.audioSessionId)
    }
    internal fun onSessionAction(action: String): Boolean { val eng = engine ?: return false; when (action) { SessionActions.LIKE -> dependencies.setLiked(eng.state.value.queue.current ?: return false, !currentLiked); SessionActions.SHUFFLE -> eng.toggleShuffle(); SessionActions.REPEAT -> eng.cycleRepeat(); else -> return false }; return true }
    private suspend fun restoreSavedQueue(e: PlaybackEngine) { try { dependencies.savedQueue() } catch (c: CancellationException) { throw c } catch (_: Exception) { null }?.let(e::restore) }
    private fun Cache.holdsWhole(k: String) = ContentMetadata.getContentLength(getContentMetadata(k)).let { it > 0 && isCached(k, 0, it) }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(rootIntent: Intent?) { val p = session?.player; if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf() }
    override fun onDestroy() { runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }; audioManager = null; engine?.checkpointListening(); engine?.savedQueue()?.let(dependencies::saveQueue); engine?.let(PlaybackEngineRegistry::detach); engine = null; scope.cancel(); systemEqualiser.close(); PlaybackEngineRegistry.audioSessionId = SystemEqualiserSession.NO_SESSION; PlaybackEngineRegistry.updateSignalPath(null); crossfader.release(); player.release(); session?.release(); session = null; super.onDestroy() }
    private class SoundRenderersFactory(c: Context, private val proc: SoundAudioProcessor) : DefaultRenderersFactory(c) { override fun buildAudioSink(c: Context, f: Boolean, p: Boolean): AudioSink = DefaultAudioSink.Builder(c).setEnableFloatOutput(f).setEnableAudioOutputPlaybackParameters(p).setAudioProcessors(arrayOf(proc)).build() }
    private inner class EqualiserListener : Player.Listener { override fun onPlaybackStateChanged(s: Int) = routeEqualiser(); override fun onAudioSessionIdChanged(sid: Int) { tail.audioSessionId = sid; PlaybackEngineRegistry.audioSessionId = sid; routeEqualiser() } }
    private class EngineListener(private val e: PlaybackEngine) : Player.Listener { override fun onMediaItemTransition(m: MediaItem?, r: Int) { m?.mediaId?.toLongOrNull()?.let(e::onItemTransition) }; override fun onPlaybackStateChanged(s: Int) = e.onPlaybackStateChanged(s == Player.STATE_ENDED); override fun onIsPlayingChanged(p: Boolean) = e.refresh(); override fun onPlayerError(err: PlaybackException) = e.onPlayerError(); override fun onPlayWhenReadyChanged(p: Boolean, r: Int) { if (r == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) e.onPausedAtEndOfItem() } }
    private fun <T : Any> lib(req: suspend () -> LibraryResult<T>) = SettableFuture.create<LibraryResult<T>>().also { res -> scope.launch { res.set(try { req() } catch (e: CancellationException) { res.cancel(false); throw e } catch (_: Exception) { LibraryResult.ofError(SessionError(SessionError.ERROR_IO, getString(R.string.player_service_catalogue_unreachable))) }) } }
    internal inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, ctrl: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            when (ControllerPolicy.access(ControllerIdentity(ctrl.packageName, ctrl.uid, ctrl.isTrusted, session.isMediaNotificationController(ctrl), session.isAutoCompanionController(ctrl) || session.isAutomotiveController(ctrl)), Process.myUid())) {
                ControllerAccess.FULL -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                ControllerAccess.PLAYBACK_ONLY -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.PLAYBACK_COMMANDS.toIntArray()).build()).setAvailableSessionCommands(SessionActions.commands).build()
                ControllerAccess.BROWSE -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.BROWSE_COMMANDS.toIntArray()).build()).setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(SessionActions.commands.commands).build()).build()
                ControllerAccess.REJECT -> MediaSession.ConnectionResult.reject()
            }
        override fun onPlaybackResumption(ms: MediaSession, ctrl: MediaSession.ControllerInfo, forPlay: Boolean) = SettableFuture.create<MediaItemsWithStartPosition>().also { res -> scope.launch { engine?.let { restoreSavedQueue(it) }; if (player.mediaItemCount == 0) res.setException(IllegalStateException("No saved queue to resume")) else res.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, player.currentPosition)) } }
        override fun onCustomCommand(s: MediaSession, c: MediaSession.ControllerInfo, cmd: SessionCommand, a: Bundle) = Futures.immediateFuture(SessionResult(if (onSessionAction(cmd.customAction)) SessionResult.RESULT_SUCCESS else SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        override fun onGetLibraryRoot(s: MediaLibrarySession, b: MediaSession.ControllerInfo, p: LibraryParams?) = Futures.immediateFuture(LibraryResult.ofItem(libraryBrowser.root.toMediaItem(), LibraryParams.Builder().setExtras(bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)).build()))
        override fun onGetItem(s: MediaLibrarySession, b: MediaSession.ControllerInfo, id: String) = lib { BrowseId.parse(id)?.let { libraryBrowser.item(it) }?.let { LibraryResult.ofItem(it.toMediaItem(), null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }
        override fun onGetChildren(s: MediaLibrarySession, b: MediaSession.ControllerInfo, pid: String, pg: Int, ps: Int, p: LibraryParams?) = lib { BrowseId.parse(pid)?.let { libraryBrowser.children(it) }?.let { LibraryResult.ofItemList(it.page(pg, ps).map(BrowseNode::toMediaItem), p) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }
        override fun onSearch(s: MediaLibrarySession, b: MediaSession.ControllerInfo, q: String, p: LibraryParams?) = lib { s.notifySearchResultChanged(b, q, libraryBrowser.search(q).size, p); LibraryResult.ofVoid() }
        override fun onGetSearchResult(s: MediaLibrarySession, b: MediaSession.ControllerInfo, q: String, pg: Int, ps: Int, p: LibraryParams?) = lib { LibraryResult.ofItemList(libraryBrowser.search(q).page(pg, ps).map(BrowseNode::toMediaItem), p) }
        override fun onSetMediaItems(ms: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>, si: Int, sp: Long) = SettableFuture.create<MediaItemsWithStartPosition>().also { res -> scope.launch { val picked = items.firstOrNull(); val q = try { picked?.let { if (it.mediaId.isEmpty() && it.requestMetadata.searchQuery != null) libraryBrowser.voiceQueue(it.requestMetadata.searchQuery!!).takeIf { v -> v.isNotEmpty() }?.let { v -> v to 0 } else (BrowseId.parse(it.mediaId) as? BrowseId.Song)?.let { s -> libraryBrowser.queueFor(s) } } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }; val active = engine; if (q == null || active == null) res.setException(IllegalArgumentException("Nothing to play for ${picked?.mediaId}")) else { active.play(q.first, q.second); res.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, C.TIME_UNSET)) } } }
        override fun onAddMediaItems(ms: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFailedFuture(UnsupportedOperationException("Sitara does not accept external media items"))
    }
}

internal fun detectAudioHardwareRoute(context: Context, sampleRateHz: Int = 48_000, channelCount: Int = 2, isFloat: Boolean = true): Pair<AudioOutputRoute?, Boolean> {
    val am = runCatching { context.getSystemService(AudioManager::class.java) }.getOrNull() ?: return null to false
    val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()?.toList().orEmpty(); if (devices.isEmpty()) return null to false
    val usb = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY }
    val wired = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_LINE_ANALOG || it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL || it.type == AudioDeviceInfo.TYPE_AUX_LINE }
    val bt = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER)) }
    val spk = devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE }
    val route = when { usb != null -> AudioOutputRoute.USB_DAC; wired != null -> AudioOutputRoute.WIRED_HEADPHONES; bt != null -> AudioOutputRoute.BLUETOOTH_AAC; spk != null -> AudioOutputRoute.SPEAKER; else -> null }
    return route to hasDirectPcmCapability(am, route, usb, sampleRateHz, channelCount, isFloat)
}
private fun hasDirectPcmCapability(am: AudioManager, route: AudioOutputRoute?, usb: AudioDeviceInfo?, sr: Int, ch: Int, isFloat: Boolean): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || (route != AudioOutputRoute.USB_DAC && route != AudioOutputRoute.WIRED_HEADPHONES)) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && usb != null && runCatching { am.getSupportedMixerAttributes(usb).any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT } }.getOrDefault(false)) return true
    val attrs = android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
    val direct = runCatching { AudioManager.getDirectPlaybackSupport(android.media.AudioFormat.Builder().setSampleRate(sr.coerceIn(8_000, 384_000)).setChannelMask(if (ch == 1) android.media.AudioFormat.CHANNEL_OUT_MONO else android.media.AudioFormat.CHANNEL_OUT_STEREO).setEncoding(if (isFloat) android.media.AudioFormat.ENCODING_PCM_FLOAT else android.media.AudioFormat.ENCODING_PCM_16BIT).build(), attrs) != AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED }.getOrDefault(false)
    if (direct) return true
    return runCatching { am.getDirectProfilesForAttributes(attrs).any { it.encapsulationType == AudioProfile.AUDIO_ENCAPSULATION_TYPE_NONE && (it.format == android.media.AudioFormat.ENCODING_PCM_16BIT || it.format == android.media.AudioFormat.ENCODING_PCM_FLOAT || it.format == android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED || it.format == android.media.AudioFormat.ENCODING_PCM_32BIT) } }.getOrDefault(false)
}
internal fun <T> List<T>.page(page: Int, pageSize: Int): List<T> = (page.toLong() * pageSize).let { s -> if (s >= size) emptyList() else subList(s.toInt(), minOf(size.toLong(), s + pageSize).toInt()) }
