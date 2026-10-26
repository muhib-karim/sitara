package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.log10
import kotlin.math.roundToInt

/**
 * Sitara's sound in ExoPlayer's audio pipeline: [leveller] evens out loudness, then [equaliser] shapes it. Runs on
 * 16-bit or float PCM; other encodings pass by untouched.
 */
@OptIn(UnstableApi::class)
class SoundAudioProcessor(private val leveller: LoudnessLeveller, private val equaliser: Equaliser) : BaseAudioProcessor() {
    /** Most recent non-silent block's total gain, including normalization, trim and limiting. */
    @Volatile var outputGainDb = 0f
        private set

    private var samples = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat = when (inputAudioFormat.encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
        else -> AudioProcessor.AudioFormat.NOT_SET
    }

    // A seek or a new stream: the equaliser's filters must not ring with audio from before it.
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        outputGainDb = 0f
        equaliser.reset()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        if (leveller.isUnity && equaliser.isUnity) {
            outputGainDb = 0f
            output.put(inputBuffer).flip()
            return
        }
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val count = size / (if (isFloat) 4 else 2)
        if (samples.size < count) samples = FloatArray(count)
        var inputEnergy = 0.0
        for (i in 0 until count) {
            samples[i] = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f
            inputEnergy += samples[i].toDouble() * samples[i]
        }
        leveller.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        equaliser.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        var outputEnergy = 0.0
        for (i in 0 until count) {
            outputEnergy += samples[i].toDouble() * samples[i]
            if (isFloat) output.putFloat(samples[i]) else output.putShort((samples[i] * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        if (inputEnergy > count * 1e-10 && outputEnergy > 0) outputGainDb = (10 * log10(outputEnergy / inputEnergy)).toFloat()
        output.flip()
    }
}
