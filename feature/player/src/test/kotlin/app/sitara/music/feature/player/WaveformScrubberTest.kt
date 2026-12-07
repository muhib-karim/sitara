package app.sitara.music.feature.player

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WaveformScrubberTest {
    @Test
    fun `waveform has 48 deterministic bars within musical bounds`() {
        val first = waveformBars("track-saffron-01")
        val second = waveformBars("track-saffron-01")
        assertArrayEquals(first, second, 0f)
        assertTrue(first.size == WAVEFORM_BARS)
        first.forEach { amplitude ->
            assertTrue("amplitude finite", amplitude.isFinite())
            assertTrue("amplitude in bounds ($amplitude)", amplitude in 0.18f..1.0f)
        }
    }

    @Test
    fun `different tracks produce distinct smooth harmonic profiles`() {
        val a = waveformBars("track-alpha")
        val b = waveformBars("track-beta")
        assertFalse("distinct tracks should differ", a.contentEquals(b))

        val maxStep = (1 until a.size).maxOf { i -> abs(a[i] - a[i - 1]) }
        assertTrue("adjacent bars stay smooth ($maxStep)", maxStep < 0.65f)
    }

    @Test
    fun `null and blank track ids still yield a valid waveform`() {
        val fromNull = waveformBars(null)
        val fromBlank = waveformBars("   ")
        assertArrayEquals(fromNull, fromBlank, 0f)
        assertTrue(fromNull.size == WAVEFORM_BARS)
    }
}
