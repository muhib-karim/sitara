package app.sitara.music.core.player.automix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import app.sitara.music.core.player.Equaliser
import app.sitara.music.core.player.LoudnessLeveller
import app.sitara.music.core.player.SoundAudioProcessor
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ProcessedLevelMatchTest {
    private data class Played(val rmsDb: Float, val gainDb: Float)

    private fun play(rawDb: Float, normalize: Boolean, trimDb: Int): Played {
        val leveller = LoudnessLeveller().apply { enabled = normalize }
        val equaliser = Equaliser().apply { this.trimDb = trimDb }
        val processor = SoundAudioProcessor(leveller, equaliser)
        processor.configure(AudioProcessor.AudioFormat(48000, 1, C.ENCODING_PCM_FLOAT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        var pcm = FloatArray(0)
        repeat(1500) { block ->
            pcm = FloatArray(960) { frame -> (sqrt(2.0) * 10.0.pow(rawDb / 20.0) * sin(2 * PI * 440 * (block * 960 + frame) / 48000)).toFloat() }
            val input = ByteBuffer.allocateDirect(pcm.size * 4).order(ByteOrder.nativeOrder())
            pcm.forEach(input::putFloat)
            input.flip()
            processor.queueInput(input)
            val output = processor.output.order(ByteOrder.nativeOrder())
            pcm = FloatArray(output.remaining() / 4) { output.float }
        }
        return Played((10 * log10(pcm.sumOf { it.toDouble() * it } / pcm.size)).toFloat(), processor.outputGainDb)
    }

    @Test fun `normalized tones match their residual output levels instead of raw loudness`() {
        val outgoing = play(-8f, normalize = true, trimDb = 0)
        val incoming = play(-14f, normalize = true, trimDb = 0)
        assertEquals(0f, outgoing.rmsDb - incoming.rmsDb, 0.1f)
        assertEquals(outgoing.rmsDb - incoming.rmsDb, residualMatchDb(6f, outgoing.gainDb, incoming.gainDb), 0.1f)
    }

    @Test fun `opposing trim follows processed PCM and can reverse which side is louder`() {
        val outgoing = play(-8f, normalize = true, trimDb = -3)
        val incoming = play(-14f, normalize = true, trimDb = 2)
        assertEquals(-5f, outgoing.rmsDb - incoming.rmsDb, 0.1f)
        assertEquals(-5f, residualMatchDb(6f, outgoing.gainDb, incoming.gainDb), 0.1f)
    }

    @Test fun `six dB cap applies after gain adjustments not before them`() {
        assertEquals(1f, residualMatchDb(20f, -19f, 0f), 0.01f)
        assertEquals(6f, residualMatchDb(20f, 0f, 0f), 0.01f)
        assertEquals(-6f, residualMatchDb(-20f, 0f, 0f), 0.01f)
    }
}
