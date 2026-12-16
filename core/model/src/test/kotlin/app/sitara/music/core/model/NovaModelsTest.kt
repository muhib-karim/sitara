package app.sitara.music.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class NovaModelsTest {
    @Test
    fun `loop range validates bounds and rejects empty or negative ranges`() {
        val loop = LoopRange(1_500L, 4_500L)
        assertEquals(1_500L, loop.startMs)
        assertEquals(4_500L, loop.endMs)
        assertThrows(IllegalArgumentException::class.java) { LoopRange(-1L, 1_000L) }
        assertThrows(IllegalArgumentException::class.java) { LoopRange(500L, 500L) }
        assertThrows(IllegalArgumentException::class.java) { LoopRange(900L, 400L) }
    }

    @Test
    fun `harmonic compatibility follows camelot wheel rules including wrap around`() {
        assertEquals("Perfect Match", harmonicCompatibility("8A", "8a"))
        assertEquals("Energy Boost", harmonicCompatibility("8A", "9A"))
        assertEquals("Energy Boost", harmonicCompatibility("12A", "1A"))
        assertEquals("Energy Boost", harmonicCompatibility("1B", "12B"))
        assertEquals("Relative Key", harmonicCompatibility("8A", "8B"))
        assertEquals("Smooth Blend", harmonicCompatibility("8A", "3B"))
        assertEquals("Smooth Blend", harmonicCompatibility("invalid", "8A"))
    }

    @Test
    fun `nova enums and settings defaults preserve backwards compatibility`() {
        val defaults = SitaraSettings()
        assertEquals(SurfaceMaterial.LIQUID_GLASS, defaults.surfaceMaterial)
        assertEquals(0.75f, defaults.ambientIntensity)
        assertEquals(0f, defaults.vocalCut)
        assertEquals(CrossfeedMode.OFF, defaults.crossfeed)
        assertEquals(listOf("Off", "Natural", "Studio Monitor", "Open-Back"), CrossfeedMode.entries.map { it.label })
        assertEquals(listOf("Liquid Glass", "Studio Minimal", "Pure OLED"), SurfaceMaterial.entries.map { it.label })
    }
}
