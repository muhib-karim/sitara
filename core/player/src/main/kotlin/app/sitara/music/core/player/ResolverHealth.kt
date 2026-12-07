package app.sitara.music.core.player

import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Coarse classification of the most recent upstream stream-resolution failure. */
enum class ResolverFailureKind {
    TIMEOUT,
    NETWORK,
    UNAVAILABLE,
    UNKNOWN,
}

/** Immutable health and latency metrics for a single stream resolver. */
data class ResolverStats(
    val resolverId: String,
    val attempts: Long = 0,
    val successes: Long = 0,
    val failures: Long = 0,
    val cacheHits: Long = 0,
    val averageLatencyMs: Long = 0,
    val lastFailureKind: ResolverFailureKind? = null,
) {
    /** Ratio of successful upstream lookups to total attempts (`1.0` when no attempts yet). */
    val successRate: Double
        get() = if (attempts == 0L) 1.0 else successes.toDouble() / attempts.toDouble()
}

/** Immutable point-in-time health snapshot across all tracked stream resolvers. */
data class ResolverHealthSnapshot(
    val resolvers: Map<String, ResolverStats> = emptyMap(),
) {
    val totalCacheHits: Long get() = resolvers.values.sumOf { it.cacheHits }
    val totalAttempts: Long get() = resolvers.values.sumOf { it.attempts }
    val totalSuccesses: Long get() = resolvers.values.sumOf { it.successes }
    val totalFailures: Long get() = resolvers.values.sumOf { it.failures }

    operator fun get(resolverId: String): ResolverStats? = resolvers[resolverId]
}

/**
 * Thread-safe tracker for per-resolver attempts, successes, failures, cache hits,
 * rolling average latency, and last failure kind. Publishes immutable
 * [ResolverHealthSnapshot] updates through [snapshot].
 */
class ResolverHealthTracker(
    private val latencyWindowSize: Int = DEFAULT_LATENCY_WINDOW,
) {
    init {
        require(latencyWindowSize > 0) { "latencyWindowSize must be positive: $latencyWindowSize" }
    }

    private class MutableResolverMetrics(windowSize: Int) {
        var attempts: Long = 0
        var successes: Long = 0
        var failures: Long = 0
        var cacheHits: Long = 0
        var lastFailureKind: ResolverFailureKind? = null
        private val window = LongArray(windowSize)
        private var windowCount = 0
        private var windowCursor = 0
        private var windowSum = 0L

        fun recordLatency(latencyMs: Long) {
            val clamped = latencyMs.coerceAtLeast(0L)
            if (windowCount < window.size) {
                window[windowCursor] = clamped
                windowSum += clamped
                windowCount++
            } else {
                windowSum -= window[windowCursor]
                window[windowCursor] = clamped
                windowSum += clamped
            }
            windowCursor = (windowCursor + 1) % window.size
        }

        fun toStats(resolverId: String): ResolverStats = ResolverStats(
            resolverId = resolverId,
            attempts = attempts,
            successes = successes,
            failures = failures,
            cacheHits = cacheHits,
            averageLatencyMs = if (windowCount == 0) 0L else windowSum / windowCount,
            lastFailureKind = lastFailureKind,
        )
    }

    private val lock = Any()
    private val metrics = LinkedHashMap<String, MutableResolverMetrics>()
    private val _snapshot = MutableStateFlow(ResolverHealthSnapshot())
    val snapshot: StateFlow<ResolverHealthSnapshot> = _snapshot.asStateFlow()

    fun recordSuccess(resolverId: String, latencyMs: Long) {
        synchronized(lock) {
            val m = metrics.getOrPut(resolverId) { MutableResolverMetrics(latencyWindowSize) }
            m.attempts++
            m.successes++
            m.recordLatency(latencyMs)
            publishLocked()
        }
    }

    fun recordFailure(resolverId: String, latencyMs: Long, kind: ResolverFailureKind) {
        synchronized(lock) {
            val m = metrics.getOrPut(resolverId) { MutableResolverMetrics(latencyWindowSize) }
            m.attempts++
            m.failures++
            m.lastFailureKind = kind
            m.recordLatency(latencyMs)
            publishLocked()
        }
    }

    fun recordFailure(resolverId: String, latencyMs: Long, error: Throwable) {
        recordFailure(resolverId, latencyMs, classifyFailure(error))
    }

    fun recordCacheHit(resolverId: String) {
        synchronized(lock) {
            val m = metrics.getOrPut(resolverId) { MutableResolverMetrics(latencyWindowSize) }
            m.cacheHits++
            publishLocked()
        }
    }

    fun reset() {
        synchronized(lock) {
            metrics.clear()
            _snapshot.value = ResolverHealthSnapshot()
        }
    }

    private fun publishLocked() {
        val copy = LinkedHashMap<String, ResolverStats>(metrics.size)
        for ((id, m) in metrics) {
            copy[id] = m.toStats(id)
        }
        _snapshot.value = ResolverHealthSnapshot(copy)
    }

    companion object {
        const val DEFAULT_LATENCY_WINDOW = 20

        fun classifyFailure(error: Throwable): ResolverFailureKind = when (error) {
            is SocketTimeoutException, is TimeoutCancellationException -> ResolverFailureKind.TIMEOUT
            is StreamUnavailableException -> ResolverFailureKind.UNAVAILABLE
            is IOException -> ResolverFailureKind.NETWORK
            else -> ResolverFailureKind.UNKNOWN
        }
    }
}
