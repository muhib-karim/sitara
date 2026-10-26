package app.sitara.music.core.player.automix

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import java.nio.ByteBuffer
import kotlinx.coroutines.CancellationException
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MediaCodecRegionDecoderTest {
    private val extractor = mockk<MediaExtractor>(relaxed = true)
    private val codec = mockk<MediaCodec>(relaxed = true)
    private var clock = 0L

    @Before fun setUp() {
        mockkStatic(MediaCodec::class)
        mockkStatic(SystemClock::class)
        every { SystemClock.elapsedRealtime() } answers { clock }
        val format = MediaFormat.createAudioFormat("audio/raw", 8_000, 1)
        every { extractor.trackCount } returns 1
        every { extractor.getTrackFormat(0) } returns format
        every { MediaCodec.createDecoderByType("audio/raw") } returns codec
        every { codec.dequeueInputBuffer(any()) } returns -1
        every { codec.dequeueOutputBuffer(any(), any()) } answers {
            clock += 20
            check(clock < 100_000) { "decoder polled past deadline" }
            MediaCodec.INFO_TRY_AGAIN_LATER
        }
    }

    @After fun tearDown() {
        Thread.interrupted()
        unmockkAll()
    }

    @Test fun `a stalled codec stops within three seconds and releases its resources`() {
        assertNull(decodeSide(extractor, SongSide.INTRO, 34_000))
        assertTrue("stall deadline $clock ms", clock <= 3_000)
        verify(exactly = 1) { codec.stop() }
        verify(exactly = 1) { codec.release() }
    }

    @Test fun `interruption exits promptly and releases an already started codec`() {
        var polls = 0
        every { codec.dequeueOutputBuffer(any(), any()) } answers {
            check(++polls < 1_000) { "decoder ignored interruption" }
            Thread.currentThread().interrupt()
            MediaCodec.INFO_TRY_AGAIN_LATER
        }
        assertThrows(CancellationException::class.java) { decodeSide(extractor, SongSide.OUTRO, 34_000) }
        verify(exactly = 1) { codec.release() }
    }

    @Test fun `a failing output buffer is returned before the codec is released`() {
        every { codec.dequeueOutputBuffer(any(), any()) } answers {
            firstArg<MediaCodec.BufferInfo>().apply { offset = 0; size = 8; presentationTimeUs = 0 }
            0
        }
        every { codec.getOutputBuffer(0) } returns ByteBuffer.allocate(1)
        assertThrows(IllegalArgumentException::class.java) { decodeSide(extractor, SongSide.INTRO, 34_000) }
        verify(exactly = 1) { codec.releaseOutputBuffer(0, false) }
        verify(exactly = 1) { codec.release() }
    }
    @Test fun `a codec reporting endless progress still reaches the total deadline`() {
        every { codec.outputFormat } returns MediaFormat.createAudioFormat("audio/raw", 8_000, 1)
        every { codec.dequeueOutputBuffer(any(), any()) } answers {
            clock += 20
            check(clock < 100_000) { "decoder polled past total deadline" }
            MediaCodec.INFO_OUTPUT_FORMAT_CHANGED
        }
        assertNull(decodeSide(extractor, SongSide.INTRO, 34_000))
        assertTrue("total deadline $clock ms", clock <= 10_000)
        verify(exactly = 1) { codec.release() }
    }
}
