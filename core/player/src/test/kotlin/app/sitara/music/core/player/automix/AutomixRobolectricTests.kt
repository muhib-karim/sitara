package app.sitara.music.core.player.automix

import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.DefaultContentMetadata
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.Equaliser
import app.sitara.music.core.player.LoudnessLeveller
import app.sitara.music.core.player.SoundAudioProcessor
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import com.sun.net.httpserver.HttpServer
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.io.IOException
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
class MediaCodecRegionDecoderTest {
    private val extractor = mockk<MediaExtractor>(relaxed = true)
    private val codec = mockk<MediaCodec>(relaxed = true)
    private var clock = 0L
    @Before fun setUp() {
        mockkStatic(MediaCodec::class); mockkStatic(SystemClock::class); every { SystemClock.elapsedRealtime() } answers { clock }
        every { extractor.trackCount } returns 1; every { extractor.getTrackFormat(0) } returns MediaFormat.createAudioFormat("audio/raw", 8_000, 1)
        every { MediaCodec.createDecoderByType("audio/raw") } returns codec; every { codec.dequeueInputBuffer(any()) } returns -1
        every { codec.dequeueOutputBuffer(any(), any()) } answers { clock += 20; check(clock < 100_000) { "decoder polled past deadline" }; MediaCodec.INFO_TRY_AGAIN_LATER }
    }
    @After fun tearDown() { Thread.interrupted(); unmockkAll() }
    @Test fun `a stalled codec stops within three seconds and releases its resources`() { assertNull(decodeSide(extractor, SongSide.INTRO, 34_000)); assertTrue("stall deadline $clock ms", clock <= 3_000); verify(exactly = 1) { codec.stop() }; verify(exactly = 1) { codec.release() } }
    @Test fun `interruption exits promptly and releases an already started codec`() { var polls = 0; every { codec.dequeueOutputBuffer(any(), any()) } answers { check(++polls < 1_000) { "decoder ignored interruption" }; Thread.currentThread().interrupt(); MediaCodec.INFO_TRY_AGAIN_LATER }; assertThrows(CancellationException::class.java) { decodeSide(extractor, SongSide.OUTRO, 34_000) }; verify(exactly = 1) { codec.release() } }
    @Test fun `a failing output buffer is returned before the codec is released`() { every { codec.dequeueOutputBuffer(any(), any()) } answers { firstArg<MediaCodec.BufferInfo>().apply { offset = 0; size = 8; presentationTimeUs = 0 }; 0 }; every { codec.getOutputBuffer(0) } returns ByteBuffer.allocate(1); assertThrows(IllegalArgumentException::class.java) { decodeSide(extractor, SongSide.INTRO, 34_000) }; verify(exactly = 1) { codec.releaseOutputBuffer(0, false) }; verify(exactly = 1) { codec.release() } }
    @Test fun `a codec reporting endless progress still reaches the total deadline`() { every { codec.outputFormat } returns MediaFormat.createAudioFormat("audio/raw", 8_000, 1); every { codec.dequeueOutputBuffer(any(), any()) } answers { clock += 20; check(clock < 100_000) { "decoder polled past total deadline" }; MediaCodec.INFO_OUTPUT_FORMAT_CHANGED }; assertNull(decodeSide(extractor, SongSide.INTRO, 34_000)); assertTrue("total deadline $clock ms", clock <= 10_000); verify(exactly = 1) { codec.release() } }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProcessedLevelMatchTest {
    private data class Played(val rmsDb: Float, val gainDb: Float)
    private fun play(rawDb: Float, normalize: Boolean, trimDb: Int): Played {
        val processor = SoundAudioProcessor(LoudnessLeveller().apply { enabled = normalize }, Equaliser().apply { this.trimDb = trimDb })
        processor.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT)); processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        var pcm = FloatArray(0)
        repeat(1500) { block ->
            pcm = FloatArray(960) { frame -> (sqrt(2.0) * 10.0.pow(rawDb / 20.0) * sin(2 * PI * 440 * (block * 960 + frame) / 48000)).toFloat() }
            val input = ByteBuffer.allocateDirect(pcm.size * 4).order(ByteOrder.nativeOrder())
            pcm.forEach(input::putFloat); input.flip(); processor.queueInput(input)
            val output = processor.output.order(ByteOrder.nativeOrder()); pcm = FloatArray(output.remaining() / 4) { output.float }
        }
        return Played((10 * log10(pcm.sumOf { it.toDouble() * it } / pcm.size)).toFloat(), processor.outputGainDb)
    }
    @Test fun `normalized tones match their residual output levels instead of raw loudness`() { val o = play(-8f, true, 0); val i = play(-14f, true, 0); assertEquals(0f, o.rmsDb - i.rmsDb, 0.1f); assertEquals(o.rmsDb - i.rmsDb, residualMatchDb(6f, o.gainDb, i.gainDb), 0.1f) }
    @Test fun `opposing trim follows processed PCM and can reverse which side is louder`() { val o = play(-8f, true, -3); val i = play(-14f, true, 2); assertEquals(-5f, o.rmsDb - i.rmsDb, 0.1f); assertEquals(-5f, residualMatchDb(6f, o.gainDb, i.gainDb), 0.1f) }
    @Test fun `six dB cap applies after gain adjustments not before them`() { assertEquals(1f, residualMatchDb(20f, -19f, 0f), 0.01f); assertEquals(6f, residualMatchDb(20f, 0f, 0f), 0.01f); assertEquals(-6f, residualMatchDb(-20f, 0f, 0f), 0.01f) }
}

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
        server.createContext("/audio") { ex ->
            val range = ex.requestHeaders.getFirst("Range") ?: "bytes=0-${bytes.lastIndex}"; requested += range
            val (start, reqEnd) = range.removePrefix("bytes=").split('-').map(String::toInt); val end = minOf(reqEnd, bytes.lastIndex)
            ex.responseHeaders.add("Content-Range", "bytes ${if (wrongOffset) start + 1 else start}-$end/${bytes.size}")
            ex.sendResponseHeaders(status, (end - start + 1).toLong()); ex.responseBody.use { it.write(bytes, start, end - start + 1) }
        }
        server.start(); mockkConstructor(MediaExtractor::class)
        every { anyConstructed<MediaExtractor>().trackCount } returns 0
        every { anyConstructed<MediaExtractor>().setDataSource(any<MediaDataSource>()) } answers { captured = firstArg(); inspect(firstArg()) }
        every { anyConstructed<MediaExtractor>().setDataSource(any<String>(), any()) } answers {}; every { anyConstructed<MediaExtractor>().release() } answers {}
    }
    @After fun tearDown() { server.stop(0); unmockkAll() }
    private fun decode() = runBlocking {
        val cache = mockk<Cache>().apply { every { getContentMetadata(any()) } returns DefaultContentMetadata.EMPTY }
        val streams = mockk<StreamResolver>().apply { coEvery { resolve(any()) } returns ResolvedStream("http://127.0.0.1:${server.address.port}/audio", "audio/ogg", 128) }
        MediaCodecRegionDecoder(RuntimeEnvironment.getApplication(), streams, cache).decode(Track("remote", "Remote", "Artist", "", 34_000, Artwork(listOf(0))), SongSide.OUTRO)
    }
    @Test fun `remote extraction uses bounded byte ranges and preserves seek offsets`() {
        inspect = { s -> val buf = ByteArray(16); assertEquals(16, s.readAt(123_456, buf, 0, 16)); assertArrayEquals(bytes.copyOfRange(123_456, 123_472), buf); assertEquals(bytes.size.toLong(), s.size) }
        decode(); assertNotNull("extractor must use our bounded source", captured); assertTrue(requested.contains("bytes=123456-123471")); assertThrows(IOException::class.java) { captured!!.readAt(0, ByteArray(1), 0, 1) }
    }
    @Test fun `a server ignoring ranges cannot download an unbounded full stream`() { status = 200; inspect = { it.readAt(100, ByteArray(16), 0, 16) }; assertThrows(IOException::class.java) { decode() }; assertNotNull(captured) }
    @Test fun `a server returning a different byte offset is rejected`() { wrongOffset = true; inspect = { it.readAt(100, ByteArray(16), 0, 16) }; assertThrows(IOException::class.java) { decode() } }
    @Test fun `oversized extractor reads are limited to sixty four KiB`() { inspect = { s -> assertEquals(65_536, s.readAt(0, ByteArray(200_000), 0, 200_000)) }; decode(); assertNotNull(captured); assertTrue(requested.contains("bytes=0-65535")) }
}
