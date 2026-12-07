package app.sitara.music.core.player

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpatialSoundstageTest {
    private val sampleRate = 48_000

    private fun stereoTone(
        hz: Double,
        leftAmp: Double,
        rightAmp: Double,
        frames: Int = sampleRate / 2,
        rate: Int = sampleRate,
    ): FloatArray {
        val out = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val wave = sin(2.0 * PI * hz * f / rate)
            out[f * 2] = (leftAmp * wave).toFloat()
            out[f * 2 + 1] = (rightAmp * wave).toFloat()
        }
        return out
    }

    private fun sideRms(samples: FloatArray, fromFrame: Int): Double {
        val totalFrames = samples.size / 2
        var sumSq = 0.0
        var count = 0
        for (f in fromFrame until totalFrames) {
            val side = 0.5 * (samples[f * 2] - samples[f * 2 + 1])
            sumSq += side * side
            count++
        }
        return sqrt(sumSq / count)
    }

    private fun monoRms(samples: FloatArray, fromFrame: Int): Double {
        val totalFrames = samples.size / 2
        var sumSq = 0.0
        var count = 0
        for (f in fromFrame until totalFrames) {
            val mid = 0.5 * (samples[f * 2] + samples[f * 2 + 1])
            sumSq += mid * mid
            count++
        }
        return sqrt(sumSq / count)
    }

    @Test
    fun `zero width and zero warmth pass float and pcm16 stereo through bit for bit`() {
        val random = Random(42)
        val floatInput = FloatArray(4_096 * 2) { random.nextFloat() * 2f - 1f }
        val floatOut = floatInput.copyOf()
        val stage = SpatialSoundstage()

        stage.processStereo(floatOut, frameCount = 4_096, sampleRate = sampleRate, width = 0f, bassWarmth = 0f)
        assertArrayEquals(floatInput, floatOut, 0f)

        val pcmInput = ShortArray(2_048 * 2) { (random.nextInt(65_536) - 32_768).toShort() }
        val pcmOut = pcmInput.copyOf()
        stage.processStereoPcm16(pcmOut, frameCount = 2_048, sampleRate = sampleRate, width = 0f, bassWarmth = 0f)
        assertArrayEquals(pcmInput, pcmOut)
    }

    @Test
    fun `mono input stays strictly mono at any width and warmth`() {
        val frames = sampleRate / 4
        val monoInput = stereoTone(hz = 440.0, leftAmp = 0.35, rightAmp = 0.35, frames = frames)

        for (width in listOf(0f, 0.5f, 1f)) {
            for (warmth in listOf(0f, 0.5f, 1f)) {
                val out = monoInput.copyOf()
                SpatialSoundstage().processStereo(out, frames, sampleRate, width = width, bassWarmth = warmth)
                for (f in 0 until frames) {
                    assertEquals(
                        "channels diverged at frame $f (width=$width, warmth=$warmth)",
                        out[f * 2],
                        out[f * 2 + 1],
                        1e-6f,
                    )
                }
            }
        }
    }

    @Test
    fun `stereo side energy widens smoothly and monotonically with width`() {
        val frames = sampleRate / 2
        val settled = frames / 2
        val input = stereoTone(hz = 1_500.0, leftAmp = 0.30, rightAmp = 0.05, frames = frames)
        val baseSide = sideRms(input, settled)

        val measuredSides = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { width ->
            val out = input.copyOf()
            SpatialSoundstage().processStereo(out, frames, sampleRate, width = width, bassWarmth = 0f)
            sideRms(out, settled)
        }

        assertEquals(baseSide, measuredSides[0], 1e-6)
        for (i in 1 until measuredSides.size) {
            assertTrue(
                "expected side energy to rise monotonically: ${measuredSides[i - 1]} -> ${measuredSides[i]}",
                measuredSides[i] > measuredSides[i - 1],
            )
        }
        assertTrue("full width should significantly widen mid-band side", measuredSides.last() > baseSide * 1.6)
    }

    @Test
    fun `low frequency side content below 80 Hz is mono-locked while high frequencies widen`() {
        val frames = sampleRate
        val settled = frames / 2
        val subBassStereo = stereoTone(hz = 60.0, leftAmp = 0.35, rightAmp = -0.35, frames = frames)
        val inputBassSide = sideRms(subBassStereo, settled)

        val subBassHalfWidth = subBassStereo.copyOf()
        SpatialSoundstage().processStereo(subBassHalfWidth, frames, sampleRate, width = 0.5f, bassWarmth = 0f)
        val outBassSideHalf = sideRms(subBassHalfWidth, settled)

        val subBassFullWidth = subBassStereo.copyOf()
        SpatialSoundstage().processStereo(subBassFullWidth, frames, sampleRate, width = 1f, bassWarmth = 0f)
        val outBassSideFull = sideRms(subBassFullWidth, settled)

        assertTrue("60 Hz side at width=0.5 ($outBassSideHalf) should be strongly attenuated vs $inputBassSide", outBassSideHalf < inputBassSide * 0.40)
        assertTrue("60 Hz side at width=1.0 ($outBassSideFull) should stay mono-locked below input $inputBassSide", outBassSideFull < inputBassSide * 0.50)

        val highStereo = stereoTone(hz = 2_000.0, leftAmp = 0.30, rightAmp = -0.30, frames = frames)
        val inputHighSide = sideRms(highStereo, settled)
        val highOut = highStereo.copyOf()
        SpatialSoundstage().processStereo(highOut, frames, sampleRate, width = 1f, bassWarmth = 0f)
        val outHighSide = sideRms(highOut, settled)
        assertTrue("2 kHz side ($outHighSide) should widen above input ($inputHighSide)", outHighSide > inputHighSide * 1.65)
    }

    @Test
    fun `Fletcher-Munson warmth boosts bass and air presence without muddying vocals`() {
        val frames = sampleRate
        val settled = frames / 2

        fun gainDbAt(hz: Double): Double {
            val input = stereoTone(hz = hz, leftAmp = 0.15, rightAmp = 0.15, frames = frames)
            val out = input.copyOf()
            SpatialSoundstage().processStereo(out, frames, sampleRate, width = 0f, bassWarmth = 1f)
            return 20.0 * log10(monoRms(out, settled) / monoRms(input, settled))
        }

        val bassDb = gainDbAt(55.0)
        val vocalDb = gainDbAt(1_000.0)
        val airDb = gainDbAt(14_000.0)

        assertTrue("expected noticeable low-shelf warmth at 55 Hz, got $bassDb dB", bassDb > 2.5)
        assertTrue("expected vocal clarity around 1 kHz (near 0 dB), got $vocalDb dB", abs(vocalDb) < 0.35)
        assertTrue("expected gentle air presence at 14 kHz, got $airDb dB", airDb > 1.2)
    }

    @Test
    fun `soft-knee analog limiter keeps extreme amplitudes under 1_0 without NaN or Inf`() {
        val frames = 2_048
        val extreme = FloatArray(frames * 2) { i ->
            when (i % 6) {
                0 -> 25f
                1 -> -25f
                2 -> 1_000f
                3 -> -1_000f
                4 -> Float.NaN
                else -> Float.POSITIVE_INFINITY
            }
        }
        val stage = SpatialSoundstage()
        stage.processStereo(extreme, frames, sampleRate, width = 1f, bassWarmth = 1f)

        for (i in extreme.indices) {
            val s = extreme[i]
            assertTrue("sample $i must be finite, was $s", s.isFinite())
            assertTrue("sample $i must stay strictly below 1.0, was $s", abs(s) < 1f)
        }

        // Verify linear transparency below -1.0 dBFS (0.891) and smooth compression above it.
        assertEquals(0.5, stage.softLimit(0.5), 1e-9)
        assertEquals(-0.89, stage.softLimit(-0.89), 1e-9)
        assertTrue(stage.softLimit(2.0) in 0.891..0.999)
        assertTrue(stage.softLimit(100.0) < 1.0)
    }

    @Test
    fun `reset clears internal filter state cleanly with no ringing tail`() {
        val stage = SpatialSoundstage()
        val loud = stereoTone(hz = 70.0, leftAmp = 0.8, rightAmp = -0.8, frames = 2_048)
        stage.processStereo(loud, frameCount = 2_048, sampleRate = sampleRate, width = 1f, bassWarmth = 1f)

        stage.reset()

        val silence = FloatArray(512 * 2)
        stage.processStereo(silence, frameCount = 512, sampleRate = sampleRate, width = 1f, bassWarmth = 1f)
        assertTrue("silence after reset must remain exact zero", silence.all { it == 0f })
    }

    @Test
    fun `low sample rate disables high-shelf near Nyquist without instability`() {
        val lowRate = 16_000
        val frames = lowRate / 2
        val input = stereoTone(hz = 500.0, leftAmp = 0.4, rightAmp = 0.2, frames = frames, rate = lowRate)
        SpatialSoundstage().processStereo(input, frames, sampleRate = lowRate, width = 0.8f, bassWarmth = 1f)

        assertTrue(input.all { it.isFinite() && abs(it) < 1f })
    }
}
