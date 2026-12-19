package app.sitara.music.source.api

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class FallbackStreamResolverTest {
    private val track = Track("t1", "Title", "Artist", "Album", 1000, Artwork(listOf(0)))
    private val other = track.copy(id = "t2")
    private val calls = mutableListOf<String>()
    private fun resolver(id: String, url: String?, servesOnly: Set<String>? = null, works: () -> Boolean = { true }) = object : StreamResolver {
        override val id = id
        override suspend fun resolve(track: Track): ResolvedStream { calls += "$id:${track.id}"; if (url == null || !works() || (servesOnly != null && track.id !in servesOnly)) error("$id down"); return ResolvedStream(url, "audio/webm", 128) }
    }

    @Test fun `falls back to the next resolver when the first fails`() = runBlocking { assertEquals("https://b", FallbackStreamResolver(listOf(resolver("a", null), resolver("b", "https://b"))).resolve(track).url) }
    @Test fun `tries resolvers in the given order and stops at the first success`() = runBlocking { FallbackStreamResolver(listOf(resolver("a", null), resolver("b", "https://b"), resolver("c", "https://c"))).resolve(track); assertEquals(listOf("a:t1", "b:t1"), calls) }
    @Test fun `asks the resolver that last worked for a song first`() = runBlocking { val chain = FallbackStreamResolver(listOf(resolver("a", null), resolver("b", "https://b"))); chain.resolve(track); calls.clear(); assertEquals("https://b", chain.resolve(track).url); assertEquals(listOf("b:t1"), calls) }
    @Test fun `remembers the winner per song, not for every song`() = runBlocking { val chain = FallbackStreamResolver(listOf(resolver("a", "https://a", servesOnly = setOf("t2")), resolver("b", "https://b"))); chain.resolve(track); calls.clear(); assertEquals("https://a", chain.resolve(other).url); assertEquals(listOf("a:t2"), calls) }
    @Test fun `falls back through the rest in order when the remembered resolver stops working`() = runBlocking {
        var bWorks = true; val chain = FallbackStreamResolver(listOf(resolver("a", null), resolver("b", "https://b") { bWorks }, resolver("c", "https://c")))
        chain.resolve(track); bWorks = false; calls.clear(); assertEquals("https://c", chain.resolve(track).url); assertEquals(listOf("b:t1", "a:t1", "c:t1"), calls)
    }
    @Test fun `reports every failure when all resolvers fail`() { assertEquals(2, assertThrows<StreamUnavailableException> { runBlocking { FallbackStreamResolver(listOf(resolver("a", null), resolver("b", null))).resolve(track) } }.causes.size) }
}
