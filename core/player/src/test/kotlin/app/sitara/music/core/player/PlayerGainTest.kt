package app.sitara.music.core.player

import org.junit.Assert.assertEquals
import org.junit.Test

/** The sleep fade and a crossfade envelope multiply instead of overwriting one another. */
class PlayerGainTest {
    @Test
    fun `a player volume is its envelope times the shared sleep gain`() {
        val sleep = SleepGain()
        val applied = mutableListOf<Float>()
        val gain = PlayerGain(sleep) { applied += it }

        gain.setEnvelope(0.75f)
        sleep.set(0.5f)

        assertEquals(0.375f, applied.last(), 0.000_1f)
        assertEquals(0.375f, gain.volume, 0.000_1f)
        sleep.reset()
        assertEquals("resetting the timer restores the whole envelope", 0.75f, applied.last(), 0.000_1f)
    }

    @Test
    fun `both gains are clamped to silence and full volume`() {
        val sleep = SleepGain()
        val applied = mutableListOf<Float>()
        val gain = PlayerGain(sleep) { applied += it }

        sleep.set(2f)
        assertEquals(1f, sleep.value, 0f)
        gain.setEnvelope(2f)
        assertEquals(1f, applied.last(), 0f)
        sleep.set(-1f)
        assertEquals(0f, sleep.value, 0f)
        assertEquals(0f, applied.last(), 0f)
        gain.setEnvelope(-1f)
        assertEquals(0f, gain.volume, 0f)
    }

    @Test
    fun `a new output starts at the shared gain`() {
        val sleep = SleepGain()
        sleep.set(0.25f)
        val applied = mutableListOf<Float>()

        PlayerGain(sleep) { applied += it }

        assertEquals(listOf(0.25f), applied)
    }
}
