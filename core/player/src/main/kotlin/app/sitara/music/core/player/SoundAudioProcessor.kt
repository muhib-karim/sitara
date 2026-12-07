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
 * Sitara's sound in ExoPlayer's audio pipeline: [leveller] evens out loudness, [equaliser] shapes ten bands,
 * [spatial] opens the stereo stage with 120 Hz bass mono-lock and warm soft limiting, and [spectrumTap] feeds
 * live UI visualizers without any microphone permission. Runs on 16-bit or float PCM; other encodings pass untouched.
 */
@OptIn(UnstableApi::class)
class SoundAudioProcessor(
    private val leveller: LoudnessLeveller,
    private val equaliser: Equaliser,
    private val spatial: SpatialSoundstage? = null,
    private val spectrumTap: AudioSpectrumTap? = null,
) : BaseAudioProcessor() {
    /** Most recent non-silent block's total gain, including normalization, trim and limiting. */
    @Volatile var outputGainDb = 0f
        private set

    /** Live stereo widening depth (`0f..1f`); 0 bypasses spatial widening with zero overhead. */
    @Volatile var spatialWidth = 0f

    /** Live Fletcher-Munson analog warmth depth (`0f..1f`); 0 bypasses shelving with zero overhead. */
    @Volatile var bassWarmth = 0f

    /** 1-tap Pure / Bit-Exact DSP bypass: skips leveller, equaliser, and spatial DSP completely. */
    @Volatile var pureBypass = false

    /** Most recently configured input sample rate in Hz. */
    @Volatile var lastSampleRateHz = 48_000
        private set

    /** Most recently configured input channel count. */
    @Volatile var lastChannelCount = 2
        private set

    /** Whether the configured PCM pipeline is 32-bit float (`true`) or 16-bit integer (`false`). */
    @Volatile var lastIsFloat = false
        private set

    private var samples = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat = when (inputAudioFormat.encoding) {
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> {
            lastSampleRateHz = inputAudioFormat.sampleRate.takeIf { it > 0 } ?: 48_000
            lastChannelCount = inputAudioFormat.channelCount.takeIf { it > 0 } ?: 2
            lastIsFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
            inputAudioFormat
        }
        else -> AudioProcessor.AudioFormat.NOT_SET
    }

    // A seek or a new stream: the equaliser and spatial filters must not ring with audio from before it.
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        outputGainDb = 0f
        equaliser.reset()
        spatial?.reset()
        spectrumTap?.reset()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        val output = replaceOutputBuffer(size)
        val bypass = pureBypass
        val width = if (bypass) 0f else spatialWidth
        val warmth = if (bypass) 0f else bassWarmth
        val spatialActive = spatial != null && inputAudioFormat.channelCount == 2 && (width > 0f || warmth > 0f)
        val tapActive = spectrumTap?.hasSubscribers == true
        if ((bypass || (leveller.isUnity && equaliser.isUnity && !spatialActive)) && !tapActive) {
            outputGainDb = 0f
            output.put(inputBuffer).flip()
            return
        }
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val count = size / (if (isFloat) 4 else 2)
        if (samples.size < count) samples = FloatArray(count)
        if (bypass) {
            // Pure bypass with active UI visualizer: pass PCM straight through bit-for-bit while tapping read-only copy.
            val readOnly = inputBuffer.duplicate()
            for (i in 0 until count) {
                samples[i] = if (isFloat) readOnly.getFloat() else readOnly.getShort() / 32_768f
            }
            spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
            outputGainDb = 0f
            output.put(inputBuffer).flip()
            return
        }
        var inputEnergy = 0.0
        for (i in 0 until count) {
            samples[i] = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f
            inputEnergy += samples[i].toDouble() * samples[i]
        }
        leveller.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        equaliser.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        if (spatialActive) {
            spatial?.processStereo(samples, count / 2, inputAudioFormat.sampleRate, width, warmth)
        }
        if (tapActive) {
            spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        }
        var outputEnergy = 0.0
        for (i in 0 until count) {
            outputEnergy += samples[i].toDouble() * samples[i]
            if (isFloat) output.putFloat(samples[i]) else output.putShort((samples[i] * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        if (inputEnergy > count * 1e-10 && outputEnergy > 0) outputGainDb = (10 * log10(outputEnergy / inputEnergy)).toFloat()
        output.flip()
    }
}
