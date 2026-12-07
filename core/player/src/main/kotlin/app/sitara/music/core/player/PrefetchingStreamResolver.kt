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

/**
 * Prefetches upcoming non-local streams ahead of playback and retains a bounded, thread-safe
 * LRU cache (capacity [CACHE_CAPACITY], TTL [MAX_AGE]) of recently resolved streams so gapless
 * transitions, Up Next jumps, and back-skips resolve in sub-millisecond time.
 *
 * Concurrent lookups for the same [Track.id] share a single in-flight upstream call so rapid
 * taps never query the source twice. Optional [healthTracker] receives cache-hit, latency,
 * success, and failure telemetry without changing the signature for existing callers.
 */
class PrefetchingStreamResolver(
    private val upstream: StreamResolver,
    private val scope: CoroutineScope,
    private val timeSource: TimeSource,
    private val healthTracker: ResolverHealthTracker? = null,
) : StreamResolver {
    override val id: String get() = upstream.id

    private class CachedStream(
        val stream: ResolvedStream,
        val resolvedAt: TimeMark,
    ) {
        val fresh: Boolean get() = resolvedAt.elapsedNow() < MAX_AGE
    }

    private class InFlight(
        val trackId: String,
        val startedAt: TimeMark,
        val deferred: CompletableDeferred<ResolvedStream>,
        val job: Job,
        var isPrefetch: Boolean,
        var waiters: Int = 0,
    ) {
        val fresh: Boolean get() = startedAt.elapsedNow() < MAX_AGE
        val alive: Boolean get() = !job.isCompleted && !job.isCancelled
    }

    // Access-ordered LinkedHashMap implements O(1) LRU eviction; guarded by [lock].
    private val lock = Any()
    private val cache = LinkedHashMap<String, CachedStream>(CACHE_CAPACITY + 2, 0.75f, true)
    private val inFlight = HashMap<String, InFlight>()

    /** Prefetches a single upcoming [track], cancelling any other unawaited in-flight prefetch. */
    fun prepare(track: Track) {
        if (track.isLocal) return
        prepareAhead(listOf(track))
    }

    /**
     * Concurrently prefetches up to [MAX_PREFETCH] upcoming non-local [tracks].
     *
     * Tracks already fresh in the LRU cache or already being looked up are reused without
     * duplicate upstream requests. Unawaited in-flight prefetches outside the new window
     * are cancelled, while already-resolved entries remain in the LRU cache.
     */
    fun prepareAhead(tracks: List<Track>) {
        val targets = tracks
            .asSequence()
            .filterNot { it.isLocal }
            .distinctBy { it.id }
            .take(MAX_PREFETCH)
            .toList()
        val targetIds = targets.mapTo(HashSet(targets.size)) { it.id }
        val toCancel = ArrayList<Job>()
        val toStart = ArrayList<Job>()

        synchronized(lock) {
            val iterator = inFlight.entries.iterator()
            while (iterator.hasNext()) {
                val (trackId, entry) = iterator.next()
                if (entry.isPrefetch && entry.waiters == 0 && trackId !in targetIds) {
                    toCancel.add(entry.job)
                    iterator.remove()
                }
            }
            for (track in targets) {
                if (getCachedLocked(track.id) != null) continue
                val existing = inFlight[track.id]
                if (existing != null && existing.alive && existing.fresh) continue
                if (existing != null && existing.alive && existing.waiters == 0) {
                    toCancel.add(existing.job)
                }
                val created = createInFlightLocked(track, isPrefetch = true, initialWaiters = 0)
                toStart.add(created.job)
            }
        }

        toCancel.forEach { it.cancel() }
        toStart.forEach { it.start() }
    }

    override suspend fun resolve(track: Track): ResolvedStream {
        while (true) {
            var jobToStart: Job? = null
            var joined: InFlight? = null
            val cached = synchronized(lock) {
                getCachedLocked(track.id) ?: run {
                    val existing = inFlight[track.id]
                    if (existing != null && existing.alive && existing.fresh) {
                        existing.isPrefetch = false
                        existing.waiters++
                        joined = existing
                    } else {
                        val created = createInFlightLocked(track, isPrefetch = false, initialWaiters = 1)
                        joined = created
                        jobToStart = created.job
                    }
                    null
                }
            }

            if (cached != null) {
                healthTracker?.recordCacheHit(upstream.id)
                return cached
            }

            jobToStart?.start()
            val entry = checkNotNull(joined)
            try {
                return entry.deferred.await()
            } catch (e: CancellationException) {
                // If our caller is still active, only an older prefetch was cancelled; retry cleanly.
                currentCoroutineContext().ensureActive()
            } finally {
                var cancelOrphan: Job? = null
                synchronized(lock) {
                    entry.waiters = (entry.waiters - 1).coerceAtLeast(0)
                    if (entry.waiters == 0 && !entry.isPrefetch && entry.alive && !entry.deferred.isCompleted) {
                        cancelOrphan = entry.job
                        if (inFlight[track.id] === entry) inFlight.remove(track.id)
                    }
                }
                cancelOrphan?.cancel()
            }
        }
    }

    private fun getCachedLocked(trackId: String): ResolvedStream? {
        val entry = cache[trackId] ?: return null
        if (!entry.fresh) {
            cache.remove(trackId)
            return null
        }
        return entry.stream
    }

    private fun putCacheLocked(trackId: String, entry: CachedStream) {
        cache[trackId] = entry
        while (cache.size > CACHE_CAPACITY) {
            val eldestKey = cache.entries.iterator().next().key
            cache.remove(eldestKey)
        }
    }

    private fun createInFlightLocked(track: Track, isPrefetch: Boolean, initialWaiters: Int): InFlight {
        val deferred = CompletableDeferred<ResolvedStream>()
        val startedAt = timeSource.markNow()
        lateinit var entry: InFlight
        val job = scope.launch(start = CoroutineStart.LAZY) {
            val lookupStart = timeSource.markNow()
            try {
                val resolved = upstream.resolve(track)
                val elapsedMs = lookupStart.elapsedNow().inWholeMilliseconds
                val completedAt = timeSource.markNow()
                healthTracker?.recordSuccess(upstream.id, elapsedMs)
                synchronized(lock) {
                    if (!track.isLocal) {
                        putCacheLocked(track.id, CachedStream(resolved, completedAt))
                    }
                    if (inFlight[track.id] === entry) inFlight.remove(track.id)
                }
                deferred.complete(resolved)
            } catch (e: CancellationException) {
                synchronized(lock) {
                    if (inFlight[track.id] === entry) inFlight.remove(track.id)
                }
                deferred.cancel(e)
                throw e
            } catch (e: Exception) {
                val elapsedMs = lookupStart.elapsedNow().inWholeMilliseconds
                healthTracker?.recordFailure(upstream.id, elapsedMs, e)
                synchronized(lock) {
                    if (inFlight[track.id] === entry) inFlight.remove(track.id)
                }
                deferred.completeExceptionally(e)
            }
        }
        entry = InFlight(
            trackId = track.id,
            startedAt = startedAt,
            deferred = deferred,
            job = job,
            isPrefetch = isPrefetch,
            waiters = initialWaiters,
        )
        inFlight[track.id] = entry
        return entry
    }

    companion object {
        val MAX_AGE = 30.minutes
        const val CACHE_CAPACITY = 8
        const val MAX_PREFETCH = 2
    }
}
