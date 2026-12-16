package app.sitara.music.core.player

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.localUri
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import java.io.InterruptedIOException
import java.net.SocketTimeoutException
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

object StreamPolicy {
    const val TRACK_SCHEME = "sitara"
    fun mayLoad(scheme: String?) = scheme == TRACK_SCHEME || scheme == "https"
    fun mayStream(url: String) = url.startsWith("https://")
}

@OptIn(UnstableApi::class)
class StreamUriResolver(private val resolver: StreamResolver, private val trackFor: (String) -> Track?) : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri; if (!StreamPolicy.mayLoad(uri.scheme)) throw IOException("Refusing to load ${uri.scheme} URIs")
        if (uri.scheme != StreamPolicy.TRACK_SCHEME) return dataSpec
        val id = uri.lastPathSegment ?: throw IOException("No track id in $uri")
        val track = trackFor(id) ?: throw IOException("Track $id is not in the queue"); track.localUri?.let { return dataSpec.withUri(Uri.parse(it)) }
        val stream = try { runBlocking { resolver.resolve(track) } } catch (e: InterruptedException) { Thread.currentThread().interrupt(); throw InterruptedIOException("Resolving $id was interrupted").apply { initCause(e) } } catch (e: CancellationException) { throw InterruptedIOException("Resolving $id was cancelled").apply { initCause(e) } } catch (e: Exception) { throw IOException("Could not resolve a stream for $id", e) }
        if (!StreamPolicy.mayStream(stream.url)) throw IOException("Stream for $id is not https"); return dataSpec.withUri(Uri.parse(stream.url))
    }
    companion object { fun uriFor(trackId: String): Uri = Uri.Builder().scheme(StreamPolicy.TRACK_SCHEME).authority("track").appendPath(trackId).build() }
}

enum class ResolverFailureKind { TIMEOUT, NETWORK, UNAVAILABLE, UNKNOWN }
data class ResolverStats(val resolverId: String, val attempts: Long = 0, val successes: Long = 0, val failures: Long = 0, val cacheHits: Long = 0, val averageLatencyMs: Long = 0, val lastFailureKind: ResolverFailureKind? = null) {
    val successRate get() = if (attempts == 0L) 1.0 else successes.toDouble() / attempts.toDouble()
}
data class ResolverHealthSnapshot(val resolvers: Map<String, ResolverStats> = emptyMap()) {
    val totalCacheHits get() = resolvers.values.sumOf { it.cacheHits }; val totalAttempts get() = resolvers.values.sumOf { it.attempts }
    val totalSuccesses get() = resolvers.values.sumOf { it.successes }; val totalFailures get() = resolvers.values.sumOf { it.failures }
    operator fun get(resolverId: String) = resolvers[resolverId]
}

class ResolverHealthTracker(private val latencyWindowSize: Int = DEFAULT_LATENCY_WINDOW) {
    init { require(latencyWindowSize > 0) { "latencyWindowSize must be positive: $latencyWindowSize" } }
    private class MutableMetrics(windowSize: Int) {
        var attempts = 0L; var successes = 0L; var failures = 0L; var cacheHits = 0L; var lastFailureKind: ResolverFailureKind? = null
        private val win = LongArray(windowSize); private var count = 0; private var cursor = 0; private var sum = 0L
        fun recLat(ms: Long) { val c = ms.coerceAtLeast(0L); if (count < win.size) count++ else sum -= win[cursor]; win[cursor] = c; sum += c; cursor = (cursor + 1) % win.size }
        fun toStats(id: String) = ResolverStats(id, attempts, successes, failures, cacheHits, if (count == 0) 0L else sum / count, lastFailureKind)
    }
    private val lock = Any(); private val metrics = LinkedHashMap<String, MutableMetrics>()
    private val _snapshot = MutableStateFlow(ResolverHealthSnapshot()); val snapshot: StateFlow<ResolverHealthSnapshot> = _snapshot.asStateFlow()
    fun recordSuccess(resolverId: String, latencyMs: Long) = update(resolverId) { attempts++; successes++; recLat(latencyMs) }
    fun recordFailure(resolverId: String, latencyMs: Long, kind: ResolverFailureKind) = update(resolverId) { attempts++; failures++; lastFailureKind = kind; recLat(latencyMs) }
    fun recordFailure(resolverId: String, latencyMs: Long, error: Throwable) = recordFailure(resolverId, latencyMs, classifyFailure(error))
    fun recordCacheHit(resolverId: String) = update(resolverId) { cacheHits++ }
    fun reset() = synchronized(lock) { metrics.clear(); _snapshot.value = ResolverHealthSnapshot() }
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
        }
        cancel.forEach(Job::cancel); start.forEach(Job::start)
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
            try {
                val res = upstream.resolve(track); val done = timeSource.markNow(); healthTracker?.recordSuccess(upstream.id, t0.elapsedNow().inWholeMilliseconds)
                synchronized(lock) { if (!track.isLocal) { cache[track.id] = CachedStream(res, done); while (cache.size > CACHE_CAPACITY) cache.remove(cache.entries.iterator().next().key) }; if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.complete(res)
            } catch (e: CancellationException) { synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.cancel(e); throw e } catch (e: Exception) { healthTracker?.recordFailure(upstream.id, t0.elapsedNow().inWholeMilliseconds, e); synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }; deferred.completeExceptionally(e) }
        }
        return InFlight(track.id, timeSource.markNow(), deferred, job, isPrefetch, waiters).also { entry = it; inFlight[track.id] = it }
    }
    companion object { val MAX_AGE = 30.minutes; const val CACHE_CAPACITY = 8; const val MAX_PREFETCH = 2 }
}
