package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class AudioSignalPathTest {
    @Test
    fun `pure bypass skips eq and spatial dsp bit for bit`() {
        val leveller = LoudnessLeveller().apply { enabled = true; targetLufs = -18f }
        val equaliser = Equaliser().apply { settings = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST) }
        val spatial = SpatialSoundstage()
        val processor = SoundAudioProcessor(leveller, equaliser, spatial).apply {
            spatialWidth = 0.8f
            bassWarmth = 0.7f
            pureBypass = true
        }
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        processor.configure(format)
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)

        val frameCount = 256
        val input = ByteBuffer.allocateDirect(frameCount * 2 * 4).order(ByteOrder.nativeOrder())
        val expected = FloatArray(frameCount * 2)
        for (i in 0 until frameCount) {
            val l = (sin(2.0 * PI * 440.0 * i / 48_000.0) * 0.4).toFloat()
            val r = (sin(2.0 * PI * 660.0 * i / 48_000.0) * 0.3).toFloat()
            expected[i * 2] = l
            expected[i * 2 + 1] = r
            input.putFloat(l).putFloat(r)
        }
        input.flip()

        processor.queueInput(input)
        val out = processor.getOutput()
        for (i in expected.indices) {
            assertEquals(expected[i], out.getFloat(), 0f)
        }
        assertEquals(0f, processor.outputGainDb, 0f)
        assertEquals(48_000, processor.lastSampleRateHz)
        assertTrue(processor.lastIsFloat)
    }

    @Test
    fun `signal path builder reports honest dsp, pure bypass, and bluetooth verdicts`() {
        val eqSettings = SitaraSettings(
            normalisation = true,
            equaliser = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST).withSpatialWidth(0.5f),
            pureBypass = false,
        )
        val dspPath = AudioSignalPathBuilder.build(
            stream = StreamFormat("OPUS", 160),
            settings = eqSettings,
            sampleRateHz = 48_000,
            channelCount = 2,
            isFloat = true,
            outputGainDb = -1.2f,
        )
        assertEquals(5, dspPath.nodes.size)
        assertEquals(BitExactVerdict.DSP_ACTIVE, dspPath.verdict)
        assertEquals("DSP", dspPath.compactBadge)
        val dspNode = dspPath.nodes.first { it.kind == SignalNodeKind.DSP }
        assertTrue(dspNode.activeBadges.contains("10-Band EQ"))
        assertTrue(dspNode.activeBadges.any { it.startsWith("Spatial") })

        val purePath = AudioSignalPathBuilder.build(
            stream = StreamFormat("FLAC", 960),
            settings = eqSettings.copy(pureBypass = true),
            sampleRateHz = 96_000,
            channelCount = 2,
            isFloat = true,
            outputGainDb = -1.2f,
            isLocal = true,
        )
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, purePath.verdict)
        assertEquals("PURE", purePath.compactBadge)
        assertEquals(0f, purePath.outputGainDb, 0f)
        assertEquals(SignalNodeStatus.BYPASSED, purePath.nodes.first { it.kind == SignalNodeKind.DSP }.status)

        val btPath = AudioSignalPathBuilder.build(
            stream = StreamFormat("FLAC", 960),
            settings = eqSettings.copy(pureBypass = true),
            bluetoothOutput = true,
        )
        assertEquals(BitExactVerdict.LOSSY_TRANSPORT, btPath.verdict)

        val usbDacLocalPath = AudioSignalPathBuilder.build(
            stream = StreamFormat("FLAC", 1411),
            settings = SitaraSettings(normalisation = false, pureBypass = false),
            sampleRateHz = 96_000,
            channelCount = 2,
            isFloat = true,
            isLocal = true,
            outputRoute = AudioOutputRoute.USB_DAC,
            bitExactHardware = true,
        )
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, usbDacLocalPath.verdict)
        assertEquals(AudioOutputRoute.USB_DAC, usbDacLocalPath.outputRoute)
        assertTrue(usbDacLocalPath.bitExactHardware)
        val usbOutNode = usbDacLocalPath.nodes.first { it.kind == SignalNodeKind.OUTPUT }
        assertEquals("USB DAC · Direct PCM", usbOutNode.detail)
        assertEquals(SignalNodeStatus.PURE, usbOutNode.status)

        val ytOverUsbDac = AudioSignalPathBuilder.build(
            stream = StreamFormat("OPUS", 160),
            settings = SitaraSettings(normalisation = false, pureBypass = true),
            sampleRateHz = 48_000,
            isLocal = false,
            outputRoute = AudioOutputRoute.USB_DAC,
            bitExactHardware = true,
        )
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, ytOverUsbDac.verdict)
        assertEquals(SignalNodeStatus.PROCESSED, ytOverUsbDac.nodes.first { it.kind == SignalNodeKind.SOURCE }.status)
        assertTrue(!ytOverUsbDac.nodes.first { it.kind == SignalNodeKind.OUTPUT }.detail.contains("Direct PCM"))
        assertTrue(!ytOverUsbDac.bitExactHardware)

        val ldacPath = AudioSignalPathBuilder.build(
            stream = StreamFormat("FLAC", 960),
            settings = SitaraSettings(normalisation = false, pureBypass = true),
            isLocal = true,
            outputRoute = AudioOutputRoute.BLUETOOTH_LDAC,
            bitExactHardware = true,
        )
        assertEquals(BitExactVerdict.LOSSY_TRANSPORT, ldacPath.verdict)
        assertEquals(AudioOutputRoute.BLUETOOTH_LDAC, ldacPath.outputRoute)
        assertTrue(ldacPath.nodes.first { it.kind == SignalNodeKind.OUTPUT }.detail.contains("LDAC"))
        assertTrue(!ldacPath.bitExactHardware)
    }
}
