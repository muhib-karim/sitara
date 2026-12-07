package app.sitara.music.core.common

import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class InstantCatalogueCacheTest {
    @Test
    fun `fresh cache hit returns instantaneously without calling loader again`() = runBlocking {
        val clock = TestTimeSource()
        val cache = InstantCatalogueCache<String, String>(timeSource = clock)
        val loads = AtomicInteger(0)

        val first = cache.getOrLoad("home") {
            loads.incrementAndGet()
            "shelf-v1"
        }
        val second = cache.getOrLoad("home") {
            loads.incrementAndGet()
            "shelf-v2"
        }

        assertEquals("shelf-v1", first)
        assertEquals("shelf-v1", second)
        assertEquals("shelf-v1", cache.peek("home"))
        assertEquals(1, loads.get())
        assertEquals(CacheStats(hits = 1, misses = 1, coalesced = 0, staleFallbacks = 0, size = 1), cache.stats)
    }

    @Test
    fun `LRU eviction drops least recently used entry while preserving recently accessed keys`() = runBlocking {
        val clock = TestTimeSource()
        val cache = InstantCatalogueCache<String, Int>(maxEntries = 3, timeSource = clock)

        cache.put("a", 1)
        cache.put("b", 2)
        cache.put("c", 3)

        // Touching "a" promotes it to most-recently-used so "b" becomes the eviction candidate.
        assertEquals(1, cache.getOrLoad("a") { 99 })
        cache.put("d", 4)

        assertEquals(1, cache.peek("a"))
        assertNull(cache.peek("b"))
        assertEquals(3, cache.peek("c"))
        assertEquals(4, cache.peek("d"))
        assertEquals(3, cache.stats.size)
    }

    @Test
    fun `TTL expiration refreshes past freshTtl and purges past staleTtl`() = runBlocking {
        val clock = TestTimeSource()
        val cache = InstantCatalogueCache<String, String>(
            freshTtl = 5.minutes,
            staleTtl = 30.minutes,
            timeSource = clock,
        )
        val loads = AtomicInteger(0)

        assertEquals("v1", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" })

        clock += 4.minutes
        assertEquals("v1", cache.peek("chart"))
        assertEquals("v1", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" })
        assertEquals(1, loads.get())

        // Past freshTtl (6 min) but still within staleTtl (30 min): peek returns null, getOrLoad refreshes.
        clock += 2.minutes
        assertNull(cache.peek("chart"))
        assertEquals("v2", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" })
        assertEquals(2, loads.get())
        assertEquals("v2", cache.peek("chart"))

        // Past staleTtl (31 min): entry is completely expired.
        clock += 31.minutes
        assertNull(cache.peek("chart"))
        assertEquals(0, cache.stats.size)
    }

    @Test
    fun `falls back to stale entry when reload fails within staleTtl and throws once expired`() = runBlocking {
        val clock = TestTimeSource()
        val cache = InstantCatalogueCache<String, String>(
            freshTtl = 5.minutes,
            staleTtl = 30.minutes,
            timeSource = clock,
        )

        cache.put("artist:1", "cached-artist")

        // Stale window (12 min): failing loader returns stale value gracefully.
        clock += 12.minutes
        val fallback = cache.getOrLoad("artist:1") { throw IllegalStateException("offline") }
        assertEquals("cached-artist", fallback)
        assertEquals(1L, cache.stats.staleFallbacks)

        // Past staleTtl (32 min total): stale fallback is no longer valid and error propagates.
        clock += 20.minutes
        assertThrows<IllegalStateException> {
            runBlocking {
                cache.getOrLoad("artist:1") { throw IllegalStateException("still offline") }
            }
        }
        assertEquals(0, cache.stats.size)
    }

    @Test
    fun `concurrent single-flight coalescing executes loader once across all awaiters`() = runBlocking {
        val clock = TestTimeSource()
        val cache = InstantCatalogueCache<String, String>(timeSource = clock)
        val loaderCalls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<String>()
        val callerCount = 16

        val tasks = List(callerCount) {
            async(Dispatchers.Default) {
                cache.getOrLoad("trending") {
                    loaderCalls.incrementAndGet()
                    started.complete(Unit)
                    gate.await()
                }
            }
        }

        withTimeout(5.seconds) {
            started.await()
            while (cache.stats.coalesced < (callerCount - 1).toLong()) {
                yield()
            }
        }
        gate.complete("top-50")

        val results = tasks.awaitAll()
        assertTrue(results.all { it == "top-50" })
        assertEquals(1, loaderCalls.get())
        assertEquals(1L, cache.stats.misses)
        assertEquals((callerCount - 1).toLong(), cache.stats.coalesced)
    }

    @Test
    fun `cancelling one coalesced awaiter does not disrupt remaining awaiters`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource())
        val loaderCalls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<String>()

        val first = async(Dispatchers.Default) {
            cache.getOrLoad("album:42") {
                loaderCalls.incrementAndGet()
                started.complete(Unit)
                gate.await()
            }
        }
        withTimeout(5.seconds) { started.await() }

        val second = async(Dispatchers.Default) {
            cache.getOrLoad("album:42") {
                loaderCalls.incrementAndGet()
                "should-not-run"
            }
        }

        withTimeout(5.seconds) {
            while (cache.stats.coalesced < 1L) {
                yield()
            }
        }

        // Cancelling the initiating awaiter leaves the shared flight running for the second awaiter.
        first.cancelAndJoin()
        gate.complete("loaded-album")

        assertEquals("loaded-album", second.await())
        assertEquals(1, loaderCalls.get())
        assertEquals("loaded-album", cache.peek("album:42"))
    }

    @Test
    fun `cancelling every awaiter cancels the underlying loader cleanly`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource())
        val loaderCalls = AtomicInteger(0)
        val started = CompletableDeferred<Unit>()
        val loaderCancelled = CompletableDeferred<Unit>()
        val neverCompletes = CompletableDeferred<String>()

        val first = async(Dispatchers.Default) {
            cache.getOrLoad("radio:7") {
                loaderCalls.incrementAndGet()
                started.complete(Unit)
                try {
                    neverCompletes.await()
                } catch (e: CancellationException) {
                    loaderCancelled.complete(Unit)
                    throw e
                }
            }
        }
        withTimeout(5.seconds) { started.await() }

        val second = async(Dispatchers.Default) {
            cache.getOrLoad("radio:7") {
                loaderCalls.incrementAndGet()
                "unused"
            }
        }

        withTimeout(5.seconds) {
            while (cache.stats.coalesced < 1L) {
                yield()
            }
        }

        first.cancelAndJoin()
        assertFalse(loaderCancelled.isCompleted)

        second.cancelAndJoin()
        withTimeout(5.seconds) {
            loaderCancelled.await()
        }

        // Subsequent request starts a clean new flight.
        val recovered = cache.getOrLoad("radio:7") {
            loaderCalls.incrementAndGet()
            "fresh-radio"
        }
        assertEquals("fresh-radio", recovered)
        assertEquals(2, loaderCalls.get())
    }

    @Test
    fun `invalidate and clear evict entries and block stale in-flight repopulation`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource())
        cache.put("a", "1")
        cache.put("b", "2")

        cache.invalidate("a")
        assertNull(cache.peek("a"))
        assertEquals("2", cache.peek("b"))

        cache.clear()
        assertNull(cache.peek("b"))
        assertEquals(0, cache.stats.size)

        // Invalidate during an in-flight load: the old load must not poison the cache.
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<String>()
        val inFlightLoad = async(Dispatchers.Default) {
            cache.getOrLoad("playlist:9") {
                started.complete(Unit)
                gate.await()
            }
        }
        withTimeout(5.seconds) { started.await() }
        cache.invalidate("playlist:9")
        gate.complete("pre-edit-data")

        assertEquals("pre-edit-data", inFlightLoad.await())
        assertNull(cache.peek("playlist:9"))
        assertEquals("post-edit-data", cache.getOrLoad("playlist:9") { "post-edit-data" })
    }

    @Test
    fun `rejects invalid capacity and TTL arguments`() {
        assertThrows<IllegalArgumentException> { InstantCatalogueCache<String, String>(maxEntries = 0) }
        assertThrows<IllegalArgumentException> { InstantCatalogueCache<String, String>(freshTtl = (-1).seconds) }
        assertThrows<IllegalArgumentException> {
            InstantCatalogueCache<String, String>(freshTtl = 10.minutes, staleTtl = 5.minutes)
        }
    }
}
