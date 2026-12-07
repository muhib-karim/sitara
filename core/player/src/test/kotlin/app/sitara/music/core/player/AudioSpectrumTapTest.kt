package app.sitara.music.core.player

import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioSpectrumTapTest {
    private val sampleRate = 48_000

    private fun sineFloat(hz: Double, amplitude: Float, frames: Int, channels: Int = 2): FloatArray {
        val samples = FloatArray(frames * channels)
        for (f in 0 until frames) {
            val v = (amplitude * sin(2.0 * PI * hz * f / sampleRate)).toFloat()
            for (c in 0 until channels) {
                samples[f * channels + c] = v
            }
        }
        return samples
    }

    private fun sinePcm16(hz: Double, amplitude: Float, frames: Int, channels: Int = 2): ShortArray {
        val samples = ShortArray(frames * channels)
        for (f in 0 until frames) {
            val v = (amplitude * sin(2.0 * PI * hz * f / sampleRate) * 32_767.0)
                .roundToInt()
                .coerceIn(-32_768, 32_767)
                .toShort()
            for (c in 0 until channels) {
                samples[f * channels + c] = v
            }
        }
        return samples
    }

    private fun assertFrameBounded(frame: SpectrumFrame, expectedBands: Int = AudioSpectrumTap.DEFAULT_BAND_COUNT) {
        assertEquals(expectedBands, frame.bands.size)
        for ((idx, value) in frame.bands.withIndex()) {
            assertTrue("band[$idx] must be finite and in 0..1, was $value", value.isFinite() && value in 0f..1f)
        }
        assertTrue("bass must be in 0..1, was ${frame.bass}", frame.bass.isFinite() && frame.bass in 0f..1f)
        assertTrue("mid must be in 0..1, was ${frame.mid}", frame.mid.isFinite() && frame.mid in 0f..1f)
        assertTrue("treble must be in 0..1, was ${frame.treble}", frame.treble.isFinite() && frame.treble in 0f..1f)
        assertTrue("rms must be in 0..1, was ${frame.rms}", frame.rms.isFinite() && frame.rms in 0f..1f)
    }

    @Test
    fun `silence produces exact zero RMS, bands, bass, mid, and treble`() {
        val tap = AudioSpectrumTap()
        val floatSilence = FloatArray(1_024 * 2)
        tap.feedFloat(floatSilence, floatSilence.size, channels = 2, sampleRate = sampleRate)

        val floatFrame = tap.spectrum.value
        assertFrameBounded(floatFrame)
        assertEquals(0f, floatFrame.rms, 0f)
        assertEquals(0f, floatFrame.bass, 0f)
        assertEquals(0f, floatFrame.mid, 0f)
        assertEquals(0f, floatFrame.treble, 0f)
        assertTrue(floatFrame.bands.all { it == 0f })

        val pcmSilence = ShortArray(1_024 * 2)
        tap.feedPcm16(pcmSilence, pcmSilence.size, channels = 2, sampleRate = sampleRate)
        val pcmFrame = tap.spectrum.value
        assertEquals(0f, pcmFrame.rms, 0f)
        assertTrue(pcmFrame.bands.all { it == 0f })
    }

    @Test
    fun `pure 100 Hz sine wave excites bass far above treble for float and pcm16`() {
        val floatTap = AudioSpectrumTap()
        val lowFloat = sineFloat(hz = 100.0, amplitude = 0.8f, frames = 2_048, channels = 2)
        floatTap.feedFloat(lowFloat, lowFloat.size, channels = 2, sampleRate = sampleRate)

        val frame = floatTap.spectrum.value
        assertFrameBounded(frame)
        assertTrue("100 Hz bass (${frame.bass}) must exceed treble (${frame.treble})", frame.bass > frame.treble + 0.4f)
        assertTrue("100 Hz bass (${frame.bass}) must be strongly excited", frame.bass > 0.5f)
        assertTrue("100 Hz rms (${frame.rms}) must be positive", frame.rms > 0.4f)

        val pcmTap = AudioSpectrumTap()
        val lowPcm = sinePcm16(hz = 100.0, amplitude = 0.8f, frames = 2_048, channels = 2)
        pcmTap.feedPcm16(lowPcm, lowPcm.size, channels = 2, sampleRate = sampleRate)
        val pcmFrame = pcmTap.spectrum.value
        assertFrameBounded(pcmFrame)
        assertTrue("PCM16 100 Hz bass (${pcmFrame.bass}) must exceed treble (${pcmFrame.treble})", pcmFrame.bass > pcmFrame.treble + 0.4f)
    }

    @Test
    fun `pure 6000 Hz sine wave excites treble far above bass`() {
        val tap = AudioSpectrumTap()
        val highTone = sineFloat(hz = 6_000.0, amplitude = 0.8f, frames = 2_048, channels = 2)
        tap.feedFloat(highTone, highTone.size, channels = 2, sampleRate = sampleRate)

        val frame = tap.spectrum.value
        assertFrameBounded(frame)
        assertTrue("6000 Hz treble (${frame.treble}) must exceed bass (${frame.bass})", frame.treble > frame.bass + 0.25f)
        assertTrue("6000 Hz bass (${frame.bass}) should remain near zero", frame.bass < 0.05f)
        assertTrue("6000 Hz rms (${frame.rms}) must be positive", frame.rms > 0.4f)
    }

    @Test
    fun `pure 1000 Hz sine wave excites mid above bass and treble`() {
        val tap = AudioSpectrumTap()
        val midTone = sineFloat(hz = 1_000.0, amplitude = 0.8f, frames = 2_048, channels = 1)
        tap.feedFloat(midTone, midTone.size, channels = 1, sampleRate = sampleRate)

        val frame = tap.spectrum.value
        assertFrameBounded(frame)
        assertTrue("1000 Hz mid (${frame.mid}) should exceed bass (${frame.bass})", frame.mid > frame.bass)
        assertTrue("1000 Hz mid (${frame.mid}) should exceed treble (${frame.treble})", frame.mid > frame.treble)
    }

    @Test
    fun `attack rises rapidly and release decays smoothly on silence`() {
        val tap = AudioSpectrumTap()
        val burst = sineFloat(hz = 1_000.0, amplitude = 0.9f, frames = AudioSpectrumTap.FFT_SIZE, channels = 1)
        tap.feedFloat(burst, burst.size, channels = 1, sampleRate = sampleRate)
        val afterOneWindow = tap.spectrum.value
        assertTrue("fast attack should lift rms immediately, was ${afterOneWindow.rms}", afterOneWindow.rms > 0.35f)

        val silence = FloatArray(AudioSpectrumTap.FFT_SIZE)
        tap.feedFloat(silence, silence.size, channels = 1, sampleRate = sampleRate)
        val decay1 = tap.spectrum.value.rms
        tap.feedFloat(silence, silence.size, channels = 1, sampleRate = sampleRate)
        val decay2 = tap.spectrum.value.rms

        assertTrue("release should decay smoothly, not snap to zero ($decay1)", decay1 in 0.05f..afterOneWindow.rms)
        assertTrue("second decay step ($decay2) should be strictly below first ($decay1)", decay2 < decay1)
    }

    @Test
    fun `extreme amplitudes and non-finite samples stay bounded in 0 to 1 with no NaN or Inf`() {
        val tap = AudioSpectrumTap()
        val dirty = FloatArray(1_024 * 2) { i ->
            when (i % 5) {
                0 -> 500f
                1 -> -500f
                2 -> Float.NaN
                3 -> Float.POSITIVE_INFINITY
                else -> Float.NEGATIVE_INFINITY
            }
        }
        tap.feedFloat(dirty, dirty.size, channels = 2, sampleRate = sampleRate)
        assertFrameBounded(tap.spectrum.value)
    }

    @Test
    fun `reset clears internal buffers and publishes silent frame`() {
        val tap = AudioSpectrumTap()
        val tone = sineFloat(hz = 200.0, amplitude = 0.9f, frames = 1_024, channels = 2)
        tap.feedFloat(tone, tone.size, channels = 2, sampleRate = sampleRate)
        assertTrue(tap.spectrum.value.rms > 0f)

        tap.reset()

        val afterReset = tap.spectrum.value
        assertFrameBounded(afterReset)
        assertEquals(0f, afterReset.rms, 0f)
        assertEquals(0f, afterReset.bass, 0f)
        assertEquals(0f, afterReset.mid, 0f)
        assertEquals(0f, afterReset.treble, 0f)
        assertTrue(afterReset.bands.all { it == 0f })
    }

    @Test
    fun `accumulates partial chunks across calls and supports custom band counts`() {
        val tap = AudioSpectrumTap(bandCount = 12)
        val tone = sineFloat(hz = 6_000.0, amplitude = 0.8f, frames = 512, channels = 1)

        // Feed 64 samples at a time (< 256 FFT size).
        var offset = 0
        while (offset < tone.size) {
            val chunk = tone.copyOfRange(offset, offset + 64)
            tap.feedFloat(chunk, chunk.size, channels = 1, sampleRate = sampleRate)
            offset += 64
        }

        val frame = tap.spectrum.value
        assertFrameBounded(frame, expectedBands = 12)
        assertTrue("partial-chunk accumulation should detect 6 kHz treble", frame.treble > frame.bass)

        // Edge-case small band counts never crash.
        for (bands in listOf(1, 2)) {
            val small = AudioSpectrumTap(bandCount = bands)
            small.feedFloat(tone, tone.size, channels = 1, sampleRate = sampleRate)
            assertFrameBounded(small.spectrum.value, expectedBands = bands)
        }
    }
}
