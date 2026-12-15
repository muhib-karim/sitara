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

data class CacheStats(val hits: Long, val misses: Long, val coalesced: Long, val staleFallbacks: Long, val size: Int)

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

    private class CacheEntry<V : Any>(val value: V, val storedAt: TimeMark)
    private class InFlight<V : Any>(val deferred: CompletableDeferred<V>, val job: Job, var waiters: Int, var invalidated: Boolean = false)

    private val lock = Any()
    private val cache = LinkedHashMap<K, CacheEntry<V>>(minOf(maxEntries + 1, 64), 0.75f, true)
    private val inFlight = HashMap<K, InFlight<V>>()
    private var hits = 0L; private var misses = 0L; private var coalesced = 0L; private var staleFallbacks = 0L

    val stats: CacheStats get() = synchronized(lock) {
        cache.entries.removeIf { it.value.storedAt.elapsedNow() >= staleTtl }
        CacheStats(hits, misses, coalesced, staleFallbacks, cache.size)
    }

    suspend fun getOrLoad(key: K, loader: suspend () -> V): V {
        val callerContext = currentCoroutineContext().apply { ensureActive() }
        var jobToStart: Job? = null; var flight: InFlight<V>? = null
        val freshHit = synchronized(lock) {
            cache[key]?.let { e ->
                val age = e.storedAt.elapsedNow()
                if (age < freshTtl) { hits++; return@synchronized e.value }
                if (age >= staleTtl) cache.remove(key)
            }
            val active = inFlight[key]
            if (active != null && !active.invalidated && !active.deferred.isCompleted) {
                active.waiters++; coalesced++; flight = active
            } else {
                misses++
                createInFlightLocked(key, callerContext, loader).also { flight = it; jobToStart = it.job }
            }
            null
        }
        if (freshHit != null) return freshHit
        val joined = requireNotNull(flight)
        try {
            jobToStart?.start()
            return joined.deferred.await()
        } catch (e: CancellationException) {
            currentCoroutineContext().ensureActive()
            return findStaleFallback(key) ?: throw e
        } catch (t: Throwable) {
            return findStaleFallback(key) ?: throw t
        } finally {
            releaseWaiter(key, joined)
        }
    }

    fun peek(key: K): V? = synchronized(lock) {
        val entry = cache[key] ?: return@synchronized null
        val age = entry.storedAt.elapsedNow()
        when { age < freshTtl -> entry.value; age >= staleTtl -> { cache.remove(key); null }; else -> null }
    }

    fun put(key: K, value: V) { val now = timeSource.markNow(); synchronized(lock) { inFlight.remove(key)?.invalidated = true; putLocked(key, CacheEntry(value, now)) } }

    fun invalidate(key: K) = synchronized(lock) { cache.remove(key); inFlight.remove(key)?.invalidated = true }

    fun clear() = synchronized(lock) { cache.clear(); inFlight.values.forEach { it.invalidated = true }; inFlight.clear() }

    private fun createInFlightLocked(key: K, callerContext: CoroutineContext, loader: suspend () -> V): InFlight<V> {
        val deferred = CompletableDeferred<V>(); lateinit var entry: InFlight<V>
        val job = CoroutineScope(callerContext.minusKey(Job)).launch(start = CoroutineStart.LAZY) {
            try {
                val loaded = loader(); val storedAt = timeSource.markNow()
                synchronized(lock) { if (!entry.invalidated) { putLocked(key, CacheEntry(loaded, storedAt)); if (inFlight[key] === entry) inFlight.remove(key) } }
                deferred.complete(loaded)
            } catch (e: CancellationException) {
                synchronized(lock) { if (inFlight[key] === entry) inFlight.remove(key) }
                if (!isActive) { deferred.cancel(e); throw e } else deferred.completeExceptionally(e)
            } catch (t: Throwable) {
                synchronized(lock) { if (inFlight[key] === entry) inFlight.remove(key) }
                deferred.completeExceptionally(t)
            }
        }
        return InFlight(deferred, job, 1).also { entry = it; inFlight[key] = it }
    }

    private fun findStaleFallback(key: K): V? = synchronized(lock) {
        val entry = cache[key] ?: return@synchronized null
        if (entry.storedAt.elapsedNow() < staleTtl) { staleFallbacks++; entry.value } else { cache.remove(key); null }
    }

    private fun releaseWaiter(key: K, flight: InFlight<V>) {
        synchronized(lock) {
            flight.waiters = (flight.waiters - 1).coerceAtLeast(0)
            if (flight.waiters == 0 && !flight.deferred.isCompleted) {
                flight.invalidated = true; if (inFlight[key] === flight) inFlight.remove(key); flight.job
            } else {
                null
            }
        }?.cancel()
    }

    private fun putLocked(key: K, entry: CacheEntry<V>) {
        cache[key] = entry
        while (cache.size > maxEntries) cache.remove(cache.entries.iterator().next().key)
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 128
        val DEFAULT_FRESH_TTL: Duration = 5.minutes
        val DEFAULT_STALE_TTL: Duration = 30.minutes
    }
}
