package app.sitara.music.core.player.automix

import android.media.MediaDataSource
import android.media.MediaExtractor
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.DefaultContentMetadata
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import com.sun.net.httpserver.HttpServer
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.unmockkAll
import java.io.IOException
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RemoteAnalysisReadTest {
    private val bytes = ByteArray(400_000) { (it % 251).toByte() }
    private lateinit var server: HttpServer
    private var status = 206
    private var wrongOffset = false
    private val requested = mutableListOf<String>()
    private var inspect: (MediaDataSource) -> Unit = {}
    private var captured: MediaDataSource? = null

    @Before fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/audio") { exchange ->
            val range = exchange.requestHeaders.getFirst("Range") ?: "bytes=0-${bytes.lastIndex}"
            requested += range
            val (start, requestedEnd) = range.removePrefix("bytes=").split('-').map(String::toInt)
            val end = minOf(requestedEnd, bytes.lastIndex)
            exchange.responseHeaders.add("Content-Range", "bytes ${if (wrongOffset) start + 1 else start}-$end/${bytes.size}")
            exchange.sendResponseHeaders(status, (end - start + 1).toLong())
            exchange.responseBody.use { it.write(bytes, start, end - start + 1) }
        }
        server.start()
        mockkConstructor(MediaExtractor::class)
        every { anyConstructed<MediaExtractor>().trackCount } returns 0
        every { anyConstructed<MediaExtractor>().setDataSource(any<MediaDataSource>()) } answers {
            captured = firstArg()
            inspect(firstArg())
        }
        every { anyConstructed<MediaExtractor>().setDataSource(any<String>(), any()) } answers {}
        every { anyConstructed<MediaExtractor>().release() } answers {}
    }

    @After fun tearDown() { server.stop(0); unmockkAll() }

    private fun decode() = runBlocking {
        val cache = mockk<Cache>()
        every { cache.getContentMetadata(any()) } returns DefaultContentMetadata.EMPTY
        val streams = mockk<StreamResolver>()
        coEvery { streams.resolve(any()) } returns ResolvedStream("http://127.0.0.1:${server.address.port}/audio", "audio/ogg", 128)
        val decoder = MediaCodecRegionDecoder(RuntimeEnvironment.getApplication(), streams, cache)
        decoder.decode(Track("remote", "Remote", "Artist", "", 34_000, Artwork(listOf(0))), SongSide.OUTRO)
    }

    @Test fun `remote extraction uses bounded byte ranges and preserves seek offsets`() {
        inspect = { source ->
            val buffer = ByteArray(16)
            assertEquals(16, source.readAt(123_456, buffer, 0, 16))
            assertArrayEquals(bytes.copyOfRange(123_456, 123_472), buffer)
            assertEquals(bytes.size.toLong(), source.size)
        }
        decode()
        assertNotNull("extractor must use our bounded source", captured)
        assertTrue(requested.contains("bytes=123456-123471"))
        assertThrows(IOException::class.java) { captured!!.readAt(0, ByteArray(1), 0, 1) }
    }

    @Test fun `a server ignoring ranges cannot download an unbounded full stream`() {
        status = 200
        inspect = { it.readAt(100, ByteArray(16), 0, 16) }
        assertThrows(IOException::class.java) { decode() }
        assertNotNull(captured)
    }

    @Test fun `a server returning a different byte offset is rejected`() {
        wrongOffset = true
        inspect = { it.readAt(100, ByteArray(16), 0, 16) }
        assertThrows(IOException::class.java) { decode() }
    }

    @Test fun `oversized extractor reads are limited to sixty four KiB`() {
        inspect = { source -> assertEquals(65_536, source.readAt(0, ByteArray(200_000), 0, 200_000)) }
        decode()
        assertNotNull(captured)
        assertTrue(requested.contains("bytes=0-65535"))
    }
}
