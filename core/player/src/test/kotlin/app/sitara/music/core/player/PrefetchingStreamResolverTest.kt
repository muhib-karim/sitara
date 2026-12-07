package app.sitara.music.core.player

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import java.net.SocketTimeoutException
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetchingStreamResolverTest {
    private fun t(n: Int) = Track("t$n", "Song $n", "Artist", "Album", 1_000, Artwork(listOf(0)))
    private fun stream(id: String) = ResolvedStream("https://example.com/$id", "audio/webm", 160)
    private val asked = mutableListOf<String>()

    private fun TestScope.prefetching(
        healthTracker: ResolverHealthTracker? = null,
        resolve: suspend (Track) -> ResolvedStream = { stream(it.id) },
    ) = PrefetchingStreamResolver(
        upstream = object : StreamResolver {
            override val id = "test"

            override suspend fun resolve(track: Track): ResolvedStream {
                asked += track.id
                return resolve(track)
            }
        },
        scope = backgroundScope,
        timeSource = object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
            override fun read(): Long = testScheduler.currentTime
        },
        healthTracker = healthTracker,
    )

    @Test
    fun `a prepared song is handed over without asking the source again`() = runTest {
        val streams = prefetching()
        streams.prepare(t(1))
        streams.prepare(t(1))
        runCurrent()

        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(listOf("t1"), asked)
    }

    @Test
    fun `a song on the phone is never looked up ahead`() = runTest {
        val streams = prefetching()
        streams.prepare(t(1).copy(id = localTrackId("content://media/external/audio/media/7")))
        runCurrent()

        assertEquals(emptyList<String>(), asked)
    }

    @Test
    fun `a load that arrives while the song is still being prepared waits for it`() = runTest {
        val slow = CompletableDeferred<ResolvedStream>()
        val streams = prefetching { slow.await() }
        streams.prepare(t(1))
        runCurrent()

        val load = async { streams.resolve(t(1)) }
        runCurrent()
        assertFalse(load.isCompleted)
        slow.complete(stream("t1"))

        assertEquals(stream("t1"), load.await())
        assertEquals(listOf("t1"), asked)
    }

    @Test
    fun `preparing another song cancels the first lookup`() = runTest {
        var cancelled = false
        val streams = prefetching { track ->
            if (track.id == "t1" && asked.size == 1) {
                try {
                    awaitCancellation()
                } finally {
                    cancelled = true
                }
            }
            stream(track.id)
        }
        streams.prepare(t(1))
        runCurrent()
        streams.prepare(t(2))
        runCurrent()

        assertTrue(cancelled)
        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(stream("t2"), streams.resolve(t(2)))
        assertEquals(listOf("t1", "t2", "t1"), asked)
    }

    @Test
    fun `a failed preparation is looked up again when the song loads`() = runTest {
        val streams = prefetching { track ->
            if (asked.size == 1) throw IOException("offline for a moment")
            stream(track.id)
        }
        streams.prepare(t(1))
        runCurrent()

        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(listOf("t1", "t1"), asked)
    }

    @Test
    fun `a stream prepared long ago is looked up again, since its address may have expired`() = runTest {
        val streams = prefetching()
        streams.prepare(t(1))
        runCurrent()
        advanceTimeBy(PrefetchingStreamResolver.MAX_AGE.inWholeMilliseconds + 1)

        streams.resolve(t(1))
        assertEquals(listOf("t1", "t1"), asked)

        // Immediately after resolve, the fresh result stays cached.
        streams.prepare(t(1))
        runCurrent()
        assertEquals(listOf("t1", "t1"), asked)

        // Once the freshly cached entry also expires, prepare looks it up again.
        advanceTimeBy(PrefetchingStreamResolver.MAX_AGE.inWholeMilliseconds + 1)
        streams.prepare(t(1))
        runCurrent()
        assertEquals("an expired preparation is redone", listOf("t1", "t1", "t1"), asked)
    }

    @Test
    fun `prepareAhead concurrently prefetches up to two non-local tracks and skips local ones`() = runTest {
        val gates = mapOf(
            "t1" to CompletableDeferred<ResolvedStream>(),
            "t2" to CompletableDeferred<ResolvedStream>(),
        )
        val streams = prefetching { track ->
            gates[track.id]?.await() ?: stream(track.id)
        }
        val local = t(99).copy(id = localTrackId("content://media/external/audio/media/99"))

        streams.prepareAhead(listOf(local, t(1), t(1), t(2), t(3), t(4)))
        runCurrent()

        // Both t1 and t2 are launched concurrently; local, duplicate t1, t3, and t4 are skipped.
        assertEquals(listOf("t1", "t2"), asked)

        gates.getValue("t1").complete(stream("t1"))
        gates.getValue("t2").complete(stream("t2"))
        runCurrent()

        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(stream("t2"), streams.resolve(t(2)))
        assertEquals(listOf("t1", "t2"), asked)
    }

    @Test
    fun `bounded LRU cache retains 8 recently resolved tracks and evicts the least recently used`() = runTest {
        val streams = prefetching()

        // Resolve t1..t8 (fills LRU cache to capacity 8).
        for (i in 1..8) {
            assertEquals(stream("t$i"), streams.resolve(t(i)))
        }
        assertEquals(8, asked.size)

        // Back-skipping to t1 hits the LRU cache and promotes t1 to most-recently-used.
        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(8, asked.size)

        // Resolving t9 evicts t2 (now the least-recently-used), while keeping t1 and t3..t9.
        assertEquals(stream("t9"), streams.resolve(t(9)))
        assertEquals(9, asked.size)

        assertEquals(stream("t1"), streams.resolve(t(1)))
        assertEquals(9, asked.size) // t1 was kept!

        assertEquals(stream("t2"), streams.resolve(t(2)))
        assertEquals(10, asked.size) // t2 had been evicted and was resolved again!
    }

    @Test
    fun `deduplicates concurrent in-flight resolve calls for the same track id`() = runTest {
        val gate = CompletableDeferred<ResolvedStream>()
        val streams = prefetching { gate.await() }

        val first = async { streams.resolve(t(1)) }
        val second = async { streams.resolve(t(1)) }
        val third = async { streams.resolve(t(1)) }
        runCurrent()

        assertEquals(listOf("t1"), asked)
        gate.complete(stream("t1"))

        val results = awaitAll(first, second, third)
        assertEquals(listOf(stream("t1"), stream("t1"), stream("t1")), results)
        assertEquals(listOf("t1"), asked)
    }

    @Test
    fun `prepareAhead does not cancel an active foreground resolve`() = runTest {
        val gate = CompletableDeferred<ResolvedStream>()
        val streams = prefetching { track ->
            if (track.id == "t1") gate.await() else stream(track.id)
        }

        val load = async { streams.resolve(t(1)) }
        runCurrent()

        streams.prepareAhead(listOf(t(2), t(3)))
        runCurrent()
        assertFalse(load.isCompleted)

        gate.complete(stream("t1"))
        assertEquals(stream("t1"), load.await())
        assertEquals(listOf("t1", "t2", "t3"), asked)
    }

    @Test
    fun `records cache hits, rolling latency, successes and failures in ResolverHealthTracker`() = runTest {
        val tracker = ResolverHealthTracker(latencyWindowSize = 2)
        var call = 0
        val streams = prefetching(healthTracker = tracker) { track ->
            call++
            when (call) {
                1 -> {
                    delay(100)
                    stream(track.id)
                }
                2 -> {
                    delay(200)
                    throw SocketTimeoutException("slow upstream")
                }
                else -> {
                    delay(300)
                    stream(track.id)
                }
            }
        }

        // First resolve succeeds in 100ms.
        assertEquals(stream("t1"), streams.resolve(t(1)))
        // Second resolve for t1 hits cache.
        assertEquals(stream("t1"), streams.resolve(t(1)))
        // Resolve t2 fails with timeout in 200ms.
        try {
            streams.resolve(t(2))
            fail("Expected SocketTimeoutException")
        } catch (_: SocketTimeoutException) {
            // expected
        }
        // Retry t2 succeeds in 300ms (rolling window of size 2 now holds [200, 300] -> avg 250ms).
        assertEquals(stream("t2"), streams.resolve(t(2)))

        val stats = checkNotNull(tracker.snapshot.value["test"])
        assertEquals(3L, stats.attempts)
        assertEquals(2L, stats.successes)
        assertEquals(1L, stats.failures)
        assertEquals(1L, stats.cacheHits)
        assertEquals(250L, stats.averageLatencyMs)
        assertEquals(ResolverFailureKind.TIMEOUT, stats.lastFailureKind)
        assertEquals(2.0 / 3.0, stats.successRate, 0.0001)
    }

    @Test
    fun `ResolverHealthTracker classifies failure kinds and resets cleanly`() {
        val tracker = ResolverHealthTracker()
        assertNull(tracker.snapshot.value["yt"])

        tracker.recordFailure("yt", 50, SocketTimeoutException())
        assertEquals(ResolverFailureKind.TIMEOUT, tracker.snapshot.value["yt"]?.lastFailureKind)

        tracker.recordFailure("yt", 50, IOException("no route"))
        assertEquals(ResolverFailureKind.NETWORK, tracker.snapshot.value["yt"]?.lastFailureKind)

        tracker.recordFailure("yt", 50, StreamUnavailableException("t1", emptyList()))
        assertEquals(ResolverFailureKind.UNAVAILABLE, tracker.snapshot.value["yt"]?.lastFailureKind)

        tracker.recordFailure("yt", 50, IllegalStateException("bug"))
        assertEquals(ResolverFailureKind.UNKNOWN, tracker.snapshot.value["yt"]?.lastFailureKind)

        tracker.recordCacheHit("yt")
        assertEquals(1L, tracker.snapshot.value.totalCacheHits)
        assertEquals(4L, tracker.snapshot.value.totalFailures)

        tracker.reset()
        assertTrue(tracker.snapshot.value.resolvers.isEmpty())
    }
}
