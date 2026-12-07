package app.sitara.music.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AmbientOrbitalCanvasTest {
    @Test
    fun `companion colour shifts hue for chromatic artwork and warms neutral covers`() {
        val chromatic = ArtworkPalette.themeFrom(listOf(0xFF1F4E8C.toInt(), 0xFF3E8CFF.toInt()), dark = true)
        val companion = ambientCompanionColor(chromatic)
        val accentHue = ArtworkPalette.toHsl(chromatic.accent).first
        val companionHue = ArtworkPalette.toHsl(companion).first
        val diff = ((companionHue - accentHue) + 360f) % 360f
        assertTrue("companion hue shifts forward from accent ($diff°)", diff in 30f..46f)

        val neutral = ArtworkPalette.themeFrom(listOf(0xFF444444.toInt()), dark = true)
        assertEquals(0xFFFF9F1C.toInt(), ambientCompanionColor(neutral))
    }

    @Test
    fun `orbit position stays on the circle across quadrants`() {
        val (x0, y0) = ambientOrbitPosition(0f, 100f)
        assertEquals(100f, x0, 0.01f)
        assertEquals(0f, y0, 0.01f)

        val (x90, y90) = ambientOrbitPosition(90f, 100f)
        assertEquals(0f, x90, 0.01f)
        assertEquals(100f, y90, 0.01f)

        val (x360, y360) = ambientOrbitPosition(360f, 100f)
        assertEquals(100f, x360, 0.01f)
        assertEquals(0f, y360, 0.01f)
    }
}
