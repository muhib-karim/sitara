package app.sitara.music.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkMeshTest {
    @Test
    fun `smootherStep matches 6t5 - 15t4 + 10t3 and clamps cleanly`() {
        assertEquals(0f, smootherStep(-1f), 1e-6f)
        assertEquals(0f, smootherStep(0f), 1e-6f)
        assertEquals(0.103515625f, smootherStep(0.25f), 1e-6f)
        assertEquals(0.5f, smootherStep(0.5f), 1e-6f)
        assertEquals(0.896484375f, smootherStep(0.75f), 1e-6f)
        assertEquals(1f, smootherStep(1f), 1e-6f)
        assertEquals(1f, smootherStep(2.5f), 1e-6f)

        // Flat zero-derivative ends prevent radial gradient Mach banding.
        assertTrue(smootherStep(0.05f) < 0.002f)
        assertTrue(smootherStep(0.95f) > 0.998f)

        var prev = 0f
        for (step in 1..99) {
            val t = step / 100f
            val v = smootherStep(t)
            assertTrue("monotonic at $t", v > prev)
            assertEquals("symmetric at $t", 1f, v + smootherStep(1f - t), 1e-5f)
            prev = v
        }
    }

    @Test
    fun `Rec 709 soft-knee luma cap preserves dark tones and compresses highlights above 0_44`() {
        assertEquals(0f, rec709Luma(0xFF000000.toInt()), 1e-4f)
        assertEquals(1f, rec709Luma(0xFFFFFFFF.toInt()), 1e-4f)
        assertEquals(0.2126f, rec709Luma(0xFFFF0000.toInt()), 1e-4f)
        assertEquals(0.7152f, rec709Luma(0xFF00FF00.toInt()), 1e-4f)
        assertEquals(0.0722f, rec709Luma(0xFF0000FF.toInt()), 1e-4f)

        assertEquals(0.20f, softKneeLuma(0.20f), 1e-6f)
        assertEquals(0.44f, softKneeLuma(0.44f), 1e-6f)
        assertEquals(0.5408f, softKneeLuma(0.80f), 1e-5f)
        assertEquals(0.5968f, softKneeLuma(1.00f), 1e-5f)

        // Dark color below knee passes through untouched.
        val navy = 0xFF1A2340.toInt()
        assertEquals(navy, applySoftKneeLumaCap(navy))

        // Pure white compresses to ~0.5968 while staying purely achromatic.
        val cappedWhite = applySoftKneeLumaCap(0xFFFFFFFF.toInt())
        assertEquals(0.5968f, rec709Luma(cappedWhite), 0.006f)
        assertEquals(0f, ArtworkPalette.saturation(cappedWhite), 0.001f)

        // Neon yellow and cyan compress softly without hue shift.
        for (bright in listOf(0xFFFFFF00.toInt(), 0xFF00FFFF.toInt())) {
            val rawLuma = rec709Luma(bright)
            val expectedLuma = 0.44f + (rawLuma - 0.44f) * 0.28f
            val capped = applySoftKneeLumaCap(bright)
            assertEquals(expectedLuma, rec709Luma(capped), 0.008f)
            assertEquals(
                ArtworkPalette.toHsl(bright).first,
                ArtworkPalette.toHsl(capped).first,
                2f,
            )
        }
    }

    @Test
    fun `achromatic grey guard protects low-saturation greys from brown or maroon drift`() {
        val pureGreys = listOf(
            0xFF141414.toInt(),
            0xFF555555.toInt(),
            0xFF808080.toInt(),
            0xFFCCCCCC.toInt(),
            0xFFFFFFFF.toInt(),
        )
        // Warm and cool near-greys with S < 0.12 that naive saturation boosts turn muddy brown/slate.
        val noisyGreys = listOf(
            0xFF8C7E7B.toInt(),
            0xFF747D88.toInt(),
        )

        for (grey in pureGreys + noisyGreys) {
            assertTrue("expected achromatic: ${Integer.toHexString(grey)}", ArtworkPalette.saturation(grey) < 0.12f)
            val refined = refineMeshColor(grey)
            assertEquals("neutral saturation for ${Integer.toHexString(grey)}", 0f, ArtworkPalette.saturation(refined), 0.001f)
            assertTrue(rec709Luma(refined) <= 0.605f)
        }

        val grid = IntArray(12 * 12) { idx ->
            if (idx % 2 == 0) 0xFF8C7E7B.toInt() else 0xFF747D88.toInt()
        }
        val pixelPalette = MeshPalette.fromPixels(grid, width = 12, height = 12)
        assertTrue(pixelPalette.isAchromatic)
        for (slot in pixelPalette.slots) {
            assertEquals(0f, ArtworkPalette.saturation(slot), 0.001f)
            assertTrue(rec709Luma(slot) <= 0.605f)
        }

        val colorPalette = MeshPalette.fromColors(listOf(0xFF808080.toInt(), 0xFF8C7E7B.toInt(), 0xFFFFFFFF.toInt()))
        assertTrue(colorPalette.isAchromatic)
        for (slot in colorPalette.slots) {
            assertEquals(0f, ArtworkPalette.saturation(slot), 0.001f)
        }
    }

    @Test
    fun `chromatic muted tones receive anti-muddy saturation boost`() {
        val mutedTeal = 0xFF456D73.toInt()
        val rawSat = ArtworkPalette.saturation(mutedTeal)
        assertTrue(rawSat >= 0.12f)
        val refined = refineMeshColor(mutedTeal)
        val refinedSat = ArtworkPalette.saturation(refined)
        assertTrue("expected boosted saturation ($refinedSat > $rawSat)", refinedSat >= rawSat * 1.15f)
        assertTrue("expected bounded saturation ($refinedSat <= 0.94)", refinedSat <= 0.94f)
        assertTrue(rec709Luma(refined) <= 0.605f)
    }

    @Test
    fun `4-slot hue deduplication enforces 15 degree separation including wrap-around`() {
        assertEquals(20f, hueDistanceDegrees(10f, 30f), 1e-4f)
        assertEquals(10f, hueDistanceDegrees(355f, 5f), 1e-4f)
        assertEquals(10f, hueDistanceDegrees(5f, 355f), 1e-4f)
        assertEquals(180f, hueDistanceDegrees(0f, 180f), 1e-4f)

        val redWrapA = ArtworkPalette.fromHsl(356f, 0.75f, 0.40f)
        val redWrapB = ArtworkPalette.fromHsl(4f, 0.78f, 0.42f) // 8° from redWrapA across 0°/360°
        val blueA = ArtworkPalette.fromHsl(215f, 0.70f, 0.38f)
        val blueB = ArtworkPalette.fromHsl(223f, 0.72f, 0.40f) // 8° from blueA
        val emerald = ArtworkPalette.fromHsl(145f, 0.68f, 0.36f)
        val amber = ArtworkPalette.fromHsl(42f, 0.80f, 0.45f)

        val palette = MeshPalette.fromColors(listOf(redWrapA, redWrapB, blueA, blueB, emerald, amber))
        assertFalse(palette.isAchromatic)
        assertAllSlotsSeparated(palette)

        // Single-hue cover synthesizes 4 harmonious chromatic slots all >= 15° apart.
        val singleHue = MeshPalette.fromColors(listOf(ArtworkPalette.fromHsl(210f, 0.65f, 0.35f)))
        assertFalse(singleHue.isAchromatic)
        assertAllSlotsSeparated(singleHue)
    }

    @Test
    fun `proportion-preserving coarse mesh keeps dominant hue primary and separates all 4 slots`() {
        val royalBlue = ArtworkPalette.fromHsl(225f, 0.72f, 0.34f)
        val crimson = ArtworkPalette.fromHsl(350f, 0.78f, 0.40f)
        val emerald = ArtworkPalette.fromHsl(148f, 0.66f, 0.34f)
        val saffron = ArtworkPalette.fromHsl(38f, 0.85f, 0.48f)

        val pixels = IntArray(12 * 12) { idx ->
            when {
                idx < 84 -> royalBlue // 58% dominant proportion
                idx < 120 -> crimson // 25% secondary proportion
                idx < 134 -> emerald // 10% accent
                else -> saffron // 7% highlight
            }
        }

        val palette = MeshPalette.fromPixels(pixels, width = 12, height = 12)
        assertFalse(palette.isAchromatic)
        assertTrue(
            "dominant royal blue should lead primary slot",
            hueDistanceDegrees(ArtworkPalette.toHsl(palette.primary).first, 225f) <= 10f,
        )
        assertAllSlotsSeparated(palette)
        for (slot in palette.slots) {
            assertTrue("soft-knee cap respected", rec709Luma(slot) <= 0.605f)
        }
    }

    private fun assertAllSlotsSeparated(palette: MeshPalette) {
        val hues = palette.slots.map { ArtworkPalette.toHsl(it).first }
        assertEquals(4, hues.size)
        for (i in hues.indices) {
            for (j in i + 1 until hues.size) {
                val delta = hueDistanceDegrees(hues[i], hues[j])
                assertTrue("slots $i (${hues[i]}°) and $j (${hues[j]}°) too close ($delta°)", delta >= 15f)
            }
        }
    }
}
