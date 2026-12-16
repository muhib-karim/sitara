package app.sitara.music.core.common

import kotlin.math.PI
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OklchPaletteAndNativeTest {
    @Test
    fun `readable accent guarantees wcag aa contrast across dark, white, black and mid gray`() {
        val seeds = listOf(0xFFF5C451.toInt(), 0xFFFA2D48.toInt(), 0xFF1E1B4B.toInt(), 0xFFFFFFFF.toInt(), 0xFF777777.toInt())
        val backgrounds = listOf(0xFF101016.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF777777.toInt())
        for (seed in seeds) {
            for (bg in backgrounds) {
                val dark = OklchPalette.relativeLuminance(bg) < 0.25
                val accent = OklchPalette.readableAccent(seed, bg, dark)
                assertTrue(OklchPalette.contrast(accent, bg) >= 4.5, "Expected AA contrast for $seed on $bg")
            }
        }
        assertEquals(0xFF000000.toInt(), OklchPalette.inkOn(0xFF777777.toInt()))
    }

    @Test
    fun `ambient dark and light clamps bound lightness and zero out neutral chroma`() {
        val brightNeon = Oklch(0.95f, 0.30f, 140f)
        val darkClamped = OklchPalette.clampAmbientDark(brightNeon)
        assertTrue(darkClamped.l in 0.11f..0.21f)
        assertTrue(darkClamped.c in 0.05f..0.11f)

        val neutral = Oklch(0.50f, 0.01f, 90f)
        assertEquals(0f, OklchPalette.clampAmbientDark(neutral).c)
        assertEquals(0f, OklchPalette.clampAmbientLight(neutral).c)

        val lightClamped = OklchPalette.clampAmbientLight(Oklch(0.20f, 0.28f, 20f))
        assertTrue(lightClamped.l in 0.92f..0.97f)
        assertTrue(lightClamped.c in 0.015f..0.04f)
    }

    @Test
    fun `themeFrom produces contrasting ink and clamped mesh colors`() {
        val dark = OklchPalette.themeFrom(listOf(0xFF6C5CE7.toInt(), 0xFFFF6B9A.toInt()), dark = true)
        val light = OklchPalette.themeFrom(emptyList(), dark = false)
        assertEquals(4, dark.mesh.size)
        assertTrue(OklchPalette.contrast(dark.accent, dark.onAccent) >= 4.5)
        assertTrue(OklchPalette.contrast(light.accent, light.onAccent) >= 4.5)
        assertTrue(OklchPalette.srgbToOklch(dark.backdropTop).l <= 0.22f)
    }

    @Test
    fun `native core fallback operates safely without throwing`() {
        assertTrue(SitaraNativeCore.backendLabel == "Rust Native SIMD" || SitaraNativeCore.backendLabel == "JVM Engine")
        assertTrue(SitaraNativeCore.searchScore("star", "Starlit Avenue", "Lumen Drift", "") > 0.7f)
        assertNull(SitaraNativeCore.detectCamelotAndBpm(FloatArray(100), 48_000))
        val rate = 8_000
        val pulse = FloatArray(rate * 2) { i ->
            val env = if ((i % (rate / 2)) < 200) 0.8f else 0.05f
            env * sin(2.0 * PI * 440.0 * i / rate).toFloat()
        }
        assertNotNull(SitaraNativeCore.detectCamelotAndBpm(pulse, rate))
    }
}
