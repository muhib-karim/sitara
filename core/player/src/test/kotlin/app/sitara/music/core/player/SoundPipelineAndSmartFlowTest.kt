package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class SoundPipelineAndSmartFlowTest {
    @Test
    fun `sound processor feeds spectrum tap only when subscribed and applies spatial width`() = runTest {
        val leveller = LoudnessLeveller().apply { enabled = false }
        val equaliser = Equaliser()
        val spatial = SpatialSoundstage()
        val tap = AudioSpectrumTap()
        val processor = SoundAudioProcessor(leveller, equaliser, spatial, tap)

        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        processor.configure(format)
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        assertFalse(tap.hasSubscribers)
        val input = stereoToneBuffer(frames = 512, sampleRate = 48_000, freqHz = 440.0)
        processor.queueInput(input)
        assertEquals(0f, tap.spectrum.value.rms, 1e-6f)

        val collector = tap.spectrum.launchIn(backgroundScope)
        testScheduler.runCurrent()
        assertTrue(tap.hasSubscribers)

        processor.spatialWidth = 0.7f
        processor.bassWarmth = 0.4f
        processor.queueInput(stereoToneBuffer(frames = 512, sampleRate = 48_000, freqHz = 440.0))
        val out = processor.getOutput()
        assertTrue(out.remaining() > 0)
        assertTrue(tap.spectrum.value.rms > 0.05f)
        collector.cancel()
    }

    @Test
    fun `queue state reorders upcoming tracks by SmartQueueDj while preserving current track and uids`() {
        val t0 = track("t0")
        val t1 = track("t1")
        val t2 = track("t2")
        val t3 = track("t3")
        val initial = QueueState().setQueue(listOf(t0, t1, t2, t3), startIndex = 0)
        val originalUids = initial.entries.associate { it.track.id to it.uid }

        val ordered = SmartQueueDj.smoothOrder(
            current = TrackTempo(t0, 120f),
            upcoming = listOf(TrackTempo(t1, 165f), TrackTempo(t2, 122f), TrackTempo(t3, 126f)),
        )
        assertEquals(listOf("t2", "t3", "t1"), ordered.map { it.id })

        val next = initial.reorderUpNext(ordered)
        assertEquals("t0", next.current?.id)
        assertEquals(listOf("t2", "t3", "t1"), next.upNext.map { it.id })
        assertEquals(originalUids, next.entries.associate { it.track.id to it.uid })
    }

    private fun track(id: String) = Track(
        id = id,
        title = "Song $id",
        artist = "Artist",
        album = "Album",
        durationMs = 180_000L,
        artwork = Artwork(listOf(0xFF1A1A2E.toInt())),
    )

    private fun stereoToneBuffer(frames: Int, sampleRate: Int, freqHz: Double): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 2 * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val l = (0.5 * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
            val r = (0.2 * sin(2.0 * PI * freqHz * i / sampleRate)).toFloat()
            buf.putFloat(l)
            buf.putFloat(r)
        }
        buf.flip()
        return buf
    }
}
