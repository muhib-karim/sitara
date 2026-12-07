package app.sitara.music.core.common

import kotlin.coroutines.CoroutineContext
import kotlin.time.Duration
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
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Snapshot of [InstantCatalogueCache] activity and current occupancy. */
data class CacheStats(
    val hits: Long,
    val misses: Long,
    val coalesced: Long,
    val staleFallbacks: Long,
    val size: Int,
)

/**
 * Thread-safe, coroutine-native single-flight LRU cache with stale-while-revalidate fallback.
 *
 * - Fresh hits (age strictly below [freshTtl]) return immediately in O(1) without invoking `loader`.
 * - Concurrent callers requesting the same missing or stale key share a single in-flight `loader`;
 *   cancelling one awaiter never disrupts other awaiters, while cancelling all awaiters cancels the
 *   underlying `loader` cleanly.
 * - If a reload fails while a stale entry (age between [freshTtl] and [staleTtl]) is still held,
 *   callers gracefully receive the stale entry instead of surfacing a transient error.
 */
class InstantCatalogueCache<K : Any, V : Any>(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val freshTtl: Duration = DEFAULT_FRESH_TTL,
    private val staleTtl: Duration = DEFAULT_STALE_TTL,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive: $maxEntries" }
        require(freshTtl >= Duration.ZERO) { "freshTtl must not be negative: $freshTtl" }
        require(staleTtl >= freshTtl) { "staleTtl ($staleTtl) must be >= freshTtl ($freshTtl)" }
    }

    private class CacheEntry<V : Any>(
        val value: V,
        val storedAt: TimeMark,
    )

    private class InFlight<V : Any>(
        val deferred: CompletableDeferred<V>,
        val job: Job,
        var waiters: Int,
        var invalidated: Boolean = false,
    )

    private val lock = Any()

    // Access-ordered LinkedHashMap provides O(1) lookups and O(1) LRU eviction.
    private val cache = LinkedHashMap<K, CacheEntry<V>>(minOf(maxEntries + 1, 64), 0.75f, true)
    private val inFlight = HashMap<K, InFlight<V>>()

    private var hits = 0L
    private var misses = 0L
    private var coalesced = 0L
    private var staleFallbacks = 0L

    /** Live snapshot of cache statistics and entry count (excluding fully expired entries). */
    val stats: CacheStats
        get() = synchronized(lock) {
            pruneExpiredLocked()
            CacheStats(
                hits = hits,
                misses = misses,
                coalesced = coalesced,
                staleFallbacks = staleFallbacks,
                size = cache.size,
            )
        }

    /**
     * Returns the fresh cached value for [key] in O(1), or loads it via [loader] with single-flight
     * deduplication. Falls back to a stale entry (within [staleTtl]) if [loader] fails.
     */
    suspend fun getOrLoad(key: K, loader: suspend () -> V): V {
        currentCoroutineContext().ensureActive()
        val callerContext = currentCoroutineContext()
        var jobToStart: Job? = null
        var flight: InFlight<V>? = null

        val freshHit = synchronized(lock) {
            val existing = cache[key]
            if (existing != null) {
                val age = existing.storedAt.elapsedNow()
                if (age < freshTtl) {
                    hits++
                    return@synchronized existing.value
                }
                if (age >= staleTtl) {
                    cache.remove(key)
                }
            }

            val active = inFlight[key]
            if (active != null && !active.invalidated && !active.deferred.isCompleted) {
                active.waiters++
                coalesced++
                flight = active
            } else {
                misses++
                val created = createInFlightLocked(key, callerContext, loader)
                flight = created
                jobToStart = created.job
            }
            null
        }

        if (freshHit != null) return freshHit

        val joined = requireNotNull(flight)
        try {
            jobToStart?.start()
            return joined.deferred.await()
        } catch (e: CancellationException) {
            // If this caller was cancelled, propagate cancellation without falling back to stale data.
            currentCoroutineContext().ensureActive()
            val fallback = findStaleFallback(key)
            if (fallback != null) return fallback
            throw e
        } catch (t: Throwable) {
            val fallback = findStaleFallback(key)
            if (fallback != null) return fallback
            throw t
        } finally {
            releaseWaiter(key, joined)
        }
    }

    /** Returns the cached value for [key] if present and fresh, or `null` otherwise. */
    fun peek(key: K): V? = synchronized(lock) {
        val entry = cache[key] ?: return@synchronized null
        val age = entry.storedAt.elapsedNow()
        when {
            age < freshTtl -> entry.value
            age >= staleTtl -> {
                cache.remove(key)
                null
            }
            else -> null
        }
    }

    /** Stores [value] under [key] as freshly populated, evicting the least-recently-used entry if full. */
    fun put(key: K, value: V) {
        val now = timeSource.markNow()
        synchronized(lock) {
            inFlight.remove(key)?.invalidated = true
            putLocked(key, CacheEntry(value, now))
        }
    }

    /** Removes [key] from the cache and detaches any in-flight load so it cannot repopulate stale data. */
    fun invalidate(key: K) {
        synchronized(lock) {
            cache.remove(key)
            inFlight.remove(key)?.invalidated = true
        }
    }

    /** Removes all cached entries and detaches all in-flight loads. */
    fun clear() {
        synchronized(lock) {
            cache.clear()
            for (flight in inFlight.values) {
                flight.invalidated = true
            }
            inFlight.clear()
        }
    }

    private fun createInFlightLocked(
        key: K,
        callerContext: CoroutineContext,
        loader: suspend () -> V,
    ): InFlight<V> {
        val deferred = CompletableDeferred<V>()
        val flightScope = CoroutineScope(callerContext.minusKey(Job))
        lateinit var entry: InFlight<V>
        val job = flightScope.launch(start = CoroutineStart.LAZY) {
            try {
                val loaded = loader()
                val storedAt = timeSource.markNow()
                synchronized(lock) {
                    if (!entry.invalidated) {
                        putLocked(key, CacheEntry(loaded, storedAt))
                        if (inFlight[key] === entry) inFlight.remove(key)
                    }
                }
                deferred.complete(loaded)
            } catch (e: CancellationException) {
                synchronized(lock) {
                    if (inFlight[key] === entry) inFlight.remove(key)
                }
                if (!isActive) {
                    deferred.cancel(e)
                    throw e
                } else {
                    deferred.completeExceptionally(e)
                }
            } catch (t: Throwable) {
                synchronized(lock) {
                    if (inFlight[key] === entry) inFlight.remove(key)
                }
                deferred.completeExceptionally(t)
            }
        }
        entry = InFlight(deferred = deferred, job = job, waiters = 1)
        inFlight[key] = entry
        return entry
    }

    private fun findStaleFallback(key: K): V? = synchronized(lock) {
        val entry = cache[key] ?: return@synchronized null
        val age = entry.storedAt.elapsedNow()
        if (age < staleTtl) {
            staleFallbacks++
            entry.value
        } else {
            cache.remove(key)
            null
        }
    }

    private fun releaseWaiter(key: K, flight: InFlight<V>) {
        var jobToCancel: Job? = null
        synchronized(lock) {
            flight.waiters = (flight.waiters - 1).coerceAtLeast(0)
            if (flight.waiters == 0 && !flight.deferred.isCompleted) {
                flight.invalidated = true
                if (inFlight[key] === flight) inFlight.remove(key)
                jobToCancel = flight.job
            }
        }
        jobToCancel?.cancel()
    }

    private fun putLocked(key: K, entry: CacheEntry<V>) {
        cache[key] = entry
        while (cache.size > maxEntries) {
            val eldestKey = cache.entries.iterator().next().key
            cache.remove(eldestKey)
        }
    }

    private fun pruneExpiredLocked() {
        val iterator = cache.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next().value
            if (entry.storedAt.elapsedNow() >= staleTtl) {
                iterator.remove()
            }
        }
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 128
        val DEFAULT_FRESH_TTL: Duration = 5.minutes
        val DEFAULT_STALE_TTL: Duration = 30.minutes
    }
}
