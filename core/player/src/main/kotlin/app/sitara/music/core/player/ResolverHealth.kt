package app.sitara.music.core.player

import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ResolverFailureKind { TIMEOUT, NETWORK, UNAVAILABLE, UNKNOWN }

data class ResolverStats(
    val resolverId: String,
    val attempts: Long = 0,
    val successes: Long = 0,
    val failures: Long = 0,
    val cacheHits: Long = 0,
    val averageLatencyMs: Long = 0,
    val lastFailureKind: ResolverFailureKind? = null,
) {
    val successRate: Double get() = if (attempts == 0L) 1.0 else successes.toDouble() / attempts.toDouble()
}

data class ResolverHealthSnapshot(val resolvers: Map<String, ResolverStats> = emptyMap()) {
    val totalCacheHits: Long get() = resolvers.values.sumOf { it.cacheHits }
    val totalAttempts: Long get() = resolvers.values.sumOf { it.attempts }
    val totalSuccesses: Long get() = resolvers.values.sumOf { it.successes }
    val totalFailures: Long get() = resolvers.values.sumOf { it.failures }

    operator fun get(resolverId: String): ResolverStats? = resolvers[resolverId]
}

class ResolverHealthTracker(private val latencyWindowSize: Int = DEFAULT_LATENCY_WINDOW) {
    init {
        require(latencyWindowSize > 0) { "latencyWindowSize must be positive: $latencyWindowSize" }
    }

    private class MutableResolverMetrics(windowSize: Int) {
        var attempts = 0L
        var successes = 0L
        var failures = 0L
        var cacheHits = 0L
        var lastFailureKind: ResolverFailureKind? = null
        private val window = LongArray(windowSize)
        private var windowCount = 0
        private var windowCursor = 0
        private var windowSum = 0L

        fun recordLatency(latencyMs: Long) {
            val clamped = latencyMs.coerceAtLeast(0L)
            if (windowCount < window.size) windowCount++ else windowSum -= window[windowCursor]
            window[windowCursor] = clamped
            windowSum += clamped
            windowCursor = (windowCursor + 1) % window.size
        }

        fun toStats(resolverId: String) = ResolverStats(
            resolverId, attempts, successes, failures, cacheHits,
            if (windowCount == 0) 0L else windowSum / windowCount, lastFailureKind,
        )
    }

    private val lock = Any()
    private val metrics = LinkedHashMap<String, MutableResolverMetrics>()
    private val _snapshot = MutableStateFlow(ResolverHealthSnapshot())
    val snapshot: StateFlow<ResolverHealthSnapshot> = _snapshot.asStateFlow()

    fun recordSuccess(resolverId: String, latencyMs: Long) = update(resolverId) { attempts++; successes++; recordLatency(latencyMs) }

    fun recordFailure(resolverId: String, latencyMs: Long, kind: ResolverFailureKind) =
        update(resolverId) { attempts++; failures++; lastFailureKind = kind; recordLatency(latencyMs) }

    fun recordFailure(resolverId: String, latencyMs: Long, error: Throwable) = recordFailure(resolverId, latencyMs, classifyFailure(error))

    fun recordCacheHit(resolverId: String) = update(resolverId) { cacheHits++ }

    fun reset() = synchronized(lock) { metrics.clear(); _snapshot.value = ResolverHealthSnapshot() }

    private inline fun update(resolverId: String, block: MutableResolverMetrics.() -> Unit) = synchronized(lock) {
        metrics.getOrPut(resolverId) { MutableResolverMetrics(latencyWindowSize) }.block()
        _snapshot.value = ResolverHealthSnapshot(metrics.mapValuesTo(LinkedHashMap(metrics.size)) { (id, m) -> m.toStats(id) })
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
