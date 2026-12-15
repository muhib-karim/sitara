package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.log10
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class SoundAudioProcessor(
    private val leveller: LoudnessLeveller,
    private val equaliser: Equaliser,
    private val spatial: SpatialSoundstage? = null,
    private val spectrumTap: AudioSpectrumTap? = null,
) : BaseAudioProcessor() {
    @Volatile var outputGainDb = 0f
        private set
    @Volatile var spatialWidth = 0f
    @Volatile var bassWarmth = 0f
    @Volatile var pureBypass = false
    @Volatile var lastSampleRateHz = 48_000
        private set
    @Volatile var lastChannelCount = 2
        private set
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
            val readOnly = inputBuffer.duplicate()
            for (i in 0 until count) samples[i] = if (isFloat) readOnly.getFloat() else readOnly.getShort() / 32_768f
            spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
            outputGainDb = 0f
            output.put(inputBuffer).flip()
            return
        }
        var inputEnergy = 0.0
        for (i in 0 until count) {
            val s = if (isFloat) inputBuffer.getFloat() else inputBuffer.getShort() / 32_768f
            samples[i] = s
            inputEnergy += s.toDouble() * s
        }
        leveller.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        equaliser.process(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        if (spatialActive) spatial?.processStereo(samples, count / 2, inputAudioFormat.sampleRate, width, warmth)
        if (tapActive) spectrumTap?.feedFloat(samples, count, inputAudioFormat.channelCount, inputAudioFormat.sampleRate)
        var outputEnergy = 0.0
        for (i in 0 until count) {
            val s = samples[i]
            outputEnergy += s.toDouble() * s
            if (isFloat) output.putFloat(s) else output.putShort((s * 32_768f).roundToInt().coerceIn(-32_768, 32_767).toShort())
        }
        if (inputEnergy > count * 1e-10 && outputEnergy > 0) outputGainDb = (10 * log10(outputEnergy / inputEnergy)).toFloat()
        output.flip()
    }
}
