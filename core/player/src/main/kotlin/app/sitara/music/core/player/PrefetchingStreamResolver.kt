package app.sitara.music.core.player

import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

class PrefetchingStreamResolver(
    private val upstream: StreamResolver,
    private val scope: CoroutineScope,
    private val timeSource: TimeSource,
    private val healthTracker: ResolverHealthTracker? = null,
) : StreamResolver {
    override val id: String get() = upstream.id

    private class CachedStream(val stream: ResolvedStream, val resolvedAt: TimeMark) {
        val fresh get() = resolvedAt.elapsedNow() < MAX_AGE
    }

    private class InFlight(
        val trackId: String, val startedAt: TimeMark, val deferred: CompletableDeferred<ResolvedStream>,
        val job: Job, var isPrefetch: Boolean, var waiters: Int = 0,
    ) {
        val fresh get() = startedAt.elapsedNow() < MAX_AGE
        val alive get() = !job.isCompleted && !job.isCancelled
    }

    private val lock = Any()
    private val cache = LinkedHashMap<String, CachedStream>(CACHE_CAPACITY + 2, 0.75f, true)
    private val inFlight = HashMap<String, InFlight>()

    fun prepare(track: Track) { if (!track.isLocal) prepareAhead(listOf(track)) }

    fun prepareAhead(tracks: List<Track>) {
        val targets = tracks.asSequence().filterNot { it.isLocal }.distinctBy { it.id }.take(MAX_PREFETCH).toList()
        val targetIds = targets.mapTo(HashSet(targets.size)) { it.id }
        val toCancel = ArrayList<Job>(); val toStart = ArrayList<Job>()
        synchronized(lock) {
            inFlight.entries.removeIf { (id, e) -> (e.isPrefetch && e.waiters == 0 && id !in targetIds).also { if (it) toCancel.add(e.job) } }
            for (t in targets) {
                if (getCachedLocked(t.id) != null) continue
                val existing = inFlight[t.id]
                if (existing != null && existing.alive && existing.fresh) continue
                if (existing != null && existing.alive && existing.waiters == 0) toCancel.add(existing.job)
                toStart.add(createInFlightLocked(t, isPrefetch = true, initialWaiters = 0).job)
            }
        }
        toCancel.forEach(Job::cancel); toStart.forEach(Job::start)
    }

    override suspend fun resolve(track: Track): ResolvedStream {
        while (true) {
            var jobToStart: Job? = null; var joined: InFlight? = null
            val cached = synchronized(lock) {
                getCachedLocked(track.id) ?: run {
                    val existing = inFlight[track.id]
                    if (existing != null && existing.alive && existing.fresh) {
                        existing.isPrefetch = false; existing.waiters++; joined = existing
                    } else {
                        createInFlightLocked(track, false, 1).also { joined = it; jobToStart = it.job }
                    }
                    null
                }
            }
            if (cached != null) { healthTracker?.recordCacheHit(upstream.id); return cached }
            jobToStart?.start()
            val entry = checkNotNull(joined)
            try {
                return entry.deferred.await()
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
            } finally {
                synchronized(lock) {
                    entry.waiters = (entry.waiters - 1).coerceAtLeast(0)
                    if (entry.waiters == 0 && !entry.isPrefetch && entry.alive && !entry.deferred.isCompleted) {
                        if (inFlight[track.id] === entry) inFlight.remove(track.id); entry.job
                    } else {
                        null
                    }
                }?.cancel()
            }
        }
    }

    private fun getCachedLocked(trackId: String): ResolvedStream? =
        cache[trackId]?.let { if (it.fresh) it.stream else { cache.remove(trackId); null } }

    private fun createInFlightLocked(track: Track, isPrefetch: Boolean, initialWaiters: Int): InFlight {
        val deferred = CompletableDeferred<ResolvedStream>(); lateinit var entry: InFlight
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val t0 = timeSource.markNow()
            try {
                val resolved = upstream.resolve(track); val done = timeSource.markNow()
                healthTracker?.recordSuccess(upstream.id, t0.elapsedNow().inWholeMilliseconds)
                synchronized(lock) {
                    if (!track.isLocal) {
                        cache[track.id] = CachedStream(resolved, done)
                        while (cache.size > CACHE_CAPACITY) cache.remove(cache.entries.iterator().next().key)
                    }
                    if (inFlight[track.id] === entry) inFlight.remove(track.id)
                }
                deferred.complete(resolved)
            } catch (e: CancellationException) {
                synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }
                deferred.cancel(e); throw e
            } catch (e: Exception) {
                healthTracker?.recordFailure(upstream.id, t0.elapsedNow().inWholeMilliseconds, e)
                synchronized(lock) { if (inFlight[track.id] === entry) inFlight.remove(track.id) }
                deferred.completeExceptionally(e)
            }
        }
        return InFlight(track.id, timeSource.markNow(), deferred, job, isPrefetch, initialWaiters).also { entry = it; inFlight[track.id] = it }
    }

    companion object {
        val MAX_AGE = 30.minutes
        const val CACHE_CAPACITY = 8
        const val MAX_PREFETCH = 2
    }
}
