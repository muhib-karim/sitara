package app.sitara.music.core.common

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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

    @Test
    fun `bundledNativeSpec maps all supported OS and arch combinations`() {
        assertEquals("/native/linux-x86_64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "amd64"))
        assertEquals("/native/linux-x86_64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "x86_64"))
        assertEquals("/native/linux-aarch64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "aarch64"))
        assertEquals("/native/macos-aarch64/libsitara_core.dylib" to ".dylib", SitaraNativeCore.bundledNativeSpec("Mac OS X", "aarch64"))
        assertEquals("/native/macos-x86_64/libsitara_core.dylib" to ".dylib", SitaraNativeCore.bundledNativeSpec("Darwin", "x86_64"))
        assertEquals("/native/windows-x86_64/sitara_core.dll" to ".dll", SitaraNativeCore.bundledNativeSpec("Windows 11", "amd64"))
        assertNull(SitaraNativeCore.bundledNativeSpec("Solaris", "sparc"))
    }

    @Test
    fun `v5 native wrappers validate bounds and operate safely regardless of native availability`() {
        assertEquals(0L, SitaraNativeCore.createLibraryIndex(ByteArray(0)))
        assertEquals(0, SitaraNativeCore.queryLibraryIndex(0L, "star", 10).size)
        assertFalse(SitaraNativeCore.freeLibraryIndex(0L))
        assertFalse(SitaraNativeCore.processStudioChain(FloatArray(8), 0, 48_000, FloatArray(10), 0f, 0f, 0f, 0f, 0f, false))
        assertNull(SitaraNativeCore.analyzeSpectrum(FloatArray(8), 0, 2, 48_000, 24))

        val payload = "Track A\u001FArtist A\u001FAlbum A\u001EStarlight Orbit\u001FSitara\u001FAPEX".toByteArray(Charsets.UTF_8)
        val handle = SitaraNativeCore.createLibraryIndex(payload)
        val stereo = FloatArray(512 * 2) { i ->
            0.4f * sin(2.0 * PI * 440.0 * (i / 2) / 48_000.0).toFloat()
        }
        val bands = FloatArray(10).apply { this[5] = 3f }
        val processed = SitaraNativeCore.processStudioChain(stereo, 512, 48_000, bands, -3f, 0.25f, 0.2f, 0.4f, 0.3f, true)
        val spectrum = SitaraNativeCore.analyzeSpectrum(stereo, 512, 2, 48_000, 24)

        if (SitaraNativeCore.isNativeActive) {
            assertTrue(handle >= 1L)
            val hits = SitaraNativeCore.queryLibraryIndex(handle, "starlight orbit", 10)
            assertEquals(2, hits.size)
            assertEquals(1, hits[0])
            assertTrue(hits[1] in 15_000..20_000)
            assertTrue(SitaraNativeCore.freeLibraryIndex(handle))
            assertFalse(SitaraNativeCore.freeLibraryIndex(handle))
            assertTrue(processed)
            assertTrue(stereo.all { it.isFinite() && abs(it) <= 0.999f })
            assertNotNull(spectrum)
            assertEquals(28, spectrum!!.size)
        } else {
            assertEquals(0L, handle)
            assertFalse(processed)
            assertNull(spectrum)
        }
    }
}
