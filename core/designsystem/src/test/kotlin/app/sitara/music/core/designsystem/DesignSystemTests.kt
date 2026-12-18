package app.sitara.music.core.designsystem

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.IntRect
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.SurfaceTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val dsGold = 0xFFF5C451.toInt()
private val dsGrey = 0xFF808080.toInt()
private val dsIndigo = 0xFF1E1B4B.toInt()
private val dsNavy = 0xFF1A2340.toInt()
private fun hueOf(argb: Int) = ArtworkPalette.toHsl(argb).first

class AmbientOrbitalCanvasTest {
    @Test fun `companion colour shifts hue for chromatic artwork and warms neutral covers`() {
        val chromatic = ArtworkPalette.themeFrom(listOf(0xFF1F4E8C.toInt(), 0xFF3E8CFF.toInt()), dark = true)
        val diff = ((hueOf(ambientCompanionColor(chromatic)) - hueOf(chromatic.accent)) + 360f) % 360f
        assertTrue("companion hue shifts forward from accent ($diff°)", diff in 30f..46f); assertEquals(0xFFFF9F1C.toInt(), ambientCompanionColor(ArtworkPalette.themeFrom(listOf(0xFF444444.toInt()), dark = true)))
    }
    @Test fun `orbit position stays on the circle across quadrants`() {
        val (x0, y0) = ambientOrbitPosition(0f, 100f); assertEquals(100f, x0, 0.01f); assertEquals(0f, y0, 0.01f)
        val (x90, y90) = ambientOrbitPosition(90f, 100f); assertEquals(0f, x90, 0.01f); assertEquals(100f, y90, 0.01f)
        val (x360, y360) = ambientOrbitPosition(360f, 100f); assertEquals(100f, x360, 0.01f); assertEquals(0f, y360, 0.01f)
    }
}

class ArtworkMeshTest {
    @Test fun `smootherStep matches 6t5 - 15t4 + 10t3 and clamps cleanly`() {
        assertEquals(0f, smootherStep(-1f), 1e-6f); assertEquals(0f, smootherStep(0f), 1e-6f); assertEquals(0.103515625f, smootherStep(0.25f), 1e-6f); assertEquals(0.5f, smootherStep(0.5f), 1e-6f)
        assertEquals(0.896484375f, smootherStep(0.75f), 1e-6f); assertEquals(1f, smootherStep(1f), 1e-6f); assertEquals(1f, smootherStep(2.5f), 1e-6f)
        assertTrue(smootherStep(0.05f) < 0.002f); assertTrue(smootherStep(0.95f) > 0.998f)
        var prev = 0f; for (step in 1..99) { val t = step / 100f; val v = smootherStep(t); assertTrue("monotonic at $t", v > prev); assertEquals("symmetric at $t", 1f, v + smootherStep(1f - t), 1e-5f); prev = v }
    }
    @Test fun `Rec 709 soft-knee luma cap preserves dark tones and compresses highlights above 0_44`() {
        assertEquals(0f, rec709Luma(0xFF000000.toInt()), 1e-4f); assertEquals(1f, rec709Luma(0xFFFFFFFF.toInt()), 1e-4f)
        assertEquals(0.2126f, rec709Luma(0xFFFF0000.toInt()), 1e-4f); assertEquals(0.7152f, rec709Luma(0xFF00FF00.toInt()), 1e-4f); assertEquals(0.0722f, rec709Luma(0xFF0000FF.toInt()), 1e-4f)
        assertEquals(0.20f, softKneeLuma(0.20f), 1e-6f); assertEquals(0.44f, softKneeLuma(0.44f), 1e-6f); assertEquals(0.5408f, softKneeLuma(0.80f), 1e-5f); assertEquals(0.5968f, softKneeLuma(1.00f), 1e-5f)
        assertEquals(dsNavy, applySoftKneeLumaCap(dsNavy)); val cappedWhite = applySoftKneeLumaCap(0xFFFFFFFF.toInt())
        assertEquals(0.5968f, rec709Luma(cappedWhite), 0.006f); assertEquals(0f, ArtworkPalette.saturation(cappedWhite), 0.001f)
        for (bright in listOf(0xFFFFFF00.toInt(), 0xFF00FFFF.toInt())) { val capped = applySoftKneeLumaCap(bright); assertEquals(0.44f + (rec709Luma(bright) - 0.44f) * 0.28f, rec709Luma(capped), 0.008f); assertEquals(hueOf(bright), hueOf(capped), 2f) }
    }
    @Test fun `achromatic grey guard protects low-saturation greys from brown or maroon drift`() {
        for (grey in listOf(0xFF141414.toInt(), 0xFF555555.toInt(), dsGrey, 0xFFCCCCCC.toInt(), 0xFFFFFFFF.toInt(), 0xFF8C7E7B.toInt(), 0xFF747D88.toInt())) {
            assertTrue("expected achromatic: ${Integer.toHexString(grey)}", ArtworkPalette.saturation(grey) < 0.12f)
            val refined = refineMeshColor(grey); assertEquals("neutral saturation for ${Integer.toHexString(grey)}", 0f, ArtworkPalette.saturation(refined), 0.001f); assertTrue(rec709Luma(refined) <= 0.605f)
        }
        val pixelPalette = MeshPalette.fromPixels(IntArray(12 * 12) { idx -> if (idx % 2 == 0) 0xFF8C7E7B.toInt() else 0xFF747D88.toInt() }, width = 12, height = 12)
        assertTrue(pixelPalette.isAchromatic); for (slot in pixelPalette.slots) { assertEquals(0f, ArtworkPalette.saturation(slot), 0.001f); assertTrue(rec709Luma(slot) <= 0.605f) }
        val colorPalette = MeshPalette.fromColors(listOf(dsGrey, 0xFF8C7E7B.toInt(), 0xFFFFFFFF.toInt())); assertTrue(colorPalette.isAchromatic); for (slot in colorPalette.slots) assertEquals(0f, ArtworkPalette.saturation(slot), 0.001f)
    }
    @Test fun `chromatic muted tones receive anti-muddy saturation boost`() {
        val mutedTeal = 0xFF456D73.toInt(); val rawSat = ArtworkPalette.saturation(mutedTeal); assertTrue(rawSat >= 0.12f)
        val refined = refineMeshColor(mutedTeal); val refinedSat = ArtworkPalette.saturation(refined)
        assertTrue("expected boosted saturation ($refinedSat > $rawSat)", refinedSat >= rawSat * 1.15f); assertTrue("expected bounded saturation ($refinedSat <= 0.94)", refinedSat <= 0.94f); assertTrue(rec709Luma(refined) <= 0.605f)
    }
    @Test fun `4-slot hue deduplication enforces 15 degree separation including wrap-around`() {
        assertEquals(20f, hueDistanceDegrees(10f, 30f), 1e-4f); assertEquals(10f, hueDistanceDegrees(355f, 5f), 1e-4f); assertEquals(10f, hueDistanceDegrees(5f, 355f), 1e-4f); assertEquals(180f, hueDistanceDegrees(0f, 180f), 1e-4f)
        val palette = MeshPalette.fromColors(listOf(ArtworkPalette.fromHsl(356f, 0.75f, 0.40f), ArtworkPalette.fromHsl(4f, 0.78f, 0.42f), ArtworkPalette.fromHsl(215f, 0.70f, 0.38f), ArtworkPalette.fromHsl(223f, 0.72f, 0.40f), ArtworkPalette.fromHsl(145f, 0.68f, 0.36f), ArtworkPalette.fromHsl(42f, 0.80f, 0.45f)))
        assertFalse(palette.isAchromatic); assertAllSlotsSeparated(palette)
        val singleHue = MeshPalette.fromColors(listOf(ArtworkPalette.fromHsl(210f, 0.65f, 0.35f))); assertFalse(singleHue.isAchromatic); assertAllSlotsSeparated(singleHue)
    }
    @Test fun `proportion-preserving coarse mesh keeps dominant hue primary and separates all 4 slots`() {
        val royalBlue = ArtworkPalette.fromHsl(225f, 0.72f, 0.34f); val crimson = ArtworkPalette.fromHsl(350f, 0.78f, 0.40f); val emerald = ArtworkPalette.fromHsl(148f, 0.66f, 0.34f); val saffron = ArtworkPalette.fromHsl(38f, 0.85f, 0.48f)
        val pixels = IntArray(12 * 12) { idx -> when { idx < 84 -> royalBlue; idx < 120 -> crimson; idx < 134 -> emerald; else -> saffron } }
        val palette = MeshPalette.fromPixels(pixels, width = 12, height = 12); assertFalse(palette.isAchromatic); assertTrue("dominant royal blue should lead primary slot", hueDistanceDegrees(hueOf(palette.primary), 225f) <= 10f)
        assertAllSlotsSeparated(palette); for (slot in palette.slots) assertTrue("soft-knee cap respected", rec709Luma(slot) <= 0.605f)
    }
    private fun assertAllSlotsSeparated(palette: MeshPalette) {
        val hues = palette.slots.map { hueOf(it) }; assertEquals(4, hues.size)
        for (i in hues.indices) for (j in i + 1 until hues.size) { val delta = hueDistanceDegrees(hues[i], hues[j]); assertTrue("slots $i (${hues[i]}°) and $j (${hues[j]}°) too close ($delta°)", delta >= 15f) }
    }
}

class ArtworkPaletteTest {
    @Test fun `chromatic dominant swatch wins over a louder secondary swatch`() { val dominant = 0xFF567C82.toInt(); assertEquals(hueOf(dominant), hueOf(ArtworkPalette.themeFrom(listOf(dominant, 0xFFFF0000.toInt()), true).backdropTop), 3f) }
    @Test fun `grey artwork remains neutral and vivid artwork is restrained`() { assertEquals(0f, ArtworkPalette.saturation(ArtworkPalette.themeFrom(listOf(dsGrey), true).backdropTop), 0.01f); assertTrue(ArtworkPalette.saturation(ArtworkPalette.themeFrom(listOf(0xFFFF0000.toInt()), true).backdropTop) <= 0.61f) }
    @Test fun `ink on any colour block is black or white, whichever reads at 4_5 to 1 or better`() {
        (0 until 360 step 10).forEach { hue -> listOf(0.1f, 0.3f, 0.45f, 0.5f, 0.55f, 0.7f, 0.9f).forEach { lightness ->
            val block = ArtworkPalette.fromHsl(hue.toFloat(), 0.7f, lightness); val ink = ArtworkPalette.inkOn(block)
            assertTrue(ink == 0xFF000000.toInt() || ink == 0xFFFFFFFF.toInt()); assertTrue("hue $hue at $lightness: ${ArtworkPalette.contrast(block, ink)}", ArtworkPalette.contrast(block, ink) >= 4.5)
        } }
        assertEquals(0xFF000000.toInt(), ArtworkPalette.inkOn(0xFF777777.toInt()))
    }
    @Test fun `hsl round trips`() { for (c in listOf(dsGold, dsGrey, dsIndigo, 0xFFFF0000.toInt(), 0xFF00FF00.toInt())) { val (h, s, l) = ArtworkPalette.toHsl(c); assertEquals(c, ArtworkPalette.fromHsl(h, s, l)) } }
    @Test fun `picks the saturated colour as the accent hue`() = assertEquals(hueOf(dsGold), hueOf(ArtworkPalette.themeFrom(listOf(dsGrey, dsGold), dark = true).accent), 3f)
    @Test fun `dark theme backdrop is dark and content is readable`() {
        for (colors in listOf(listOf(dsGold), listOf(dsIndigo), listOf(dsGrey), listOf(0xFFFFFFFF.toInt()))) {
            val dark = ArtworkPalette.themeFrom(colors, dark = true); assertTrue(ArtworkPalette.contrast(dark.content, dark.backdropBottom) >= 4.5); assertTrue(ArtworkPalette.contrast(dark.content, dark.backdropTop) >= 4.5)
            val light = ArtworkPalette.themeFrom(colors, dark = false); assertTrue(ArtworkPalette.contrast(light.content, light.backdropBottom) >= 4.5); assertTrue(ArtworkPalette.contrast(light.content, light.backdropTop) >= 4.5)
        }
    }
    @Test fun `text on the accent meets AA contrast`() { for (c in listOf(dsGold, dsIndigo, dsGrey, 0xFF00CEC9.toInt(), 0xFFFF6B9A.toInt())) for (dark in listOf(true, false)) { val t = ArtworkPalette.themeFrom(listOf(c), dark); assertTrue("accent ${Integer.toHexString(t.accent)}", ArtworkPalette.contrast(t.accent, t.onAccent) >= 4.5) } }
    @Test fun `the accent reads as text on the stage backdrop for any cover colour`() {
        val sweep = (0 until 360 step 15).flatMap { h -> listOf(0.3f, 0.7f, 1f).flatMap { s -> listOf(0.2f, 0.5f, 0.8f).map { l -> ArtworkPalette.fromHsl(h.toFloat(), s, l) } } }
        val fixtures = listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF777777.toInt(), 0xFFFFE000.toInt(), 0xFF2040FF.toInt())
        for (c in sweep + fixtures) for (dark in listOf(true, false)) { val t = ArtworkPalette.themeFrom(listOf(c), dark); val label = "${Integer.toHexString(c)} dark=$dark accent ${Integer.toHexString(t.accent)}"; assertTrue(label, ArtworkPalette.contrast(t.accent, t.backdropTop) >= 4.5); assertTrue(label, ArtworkPalette.contrast(t.accent, t.backdropBottom) >= 4.5); assertTrue(label, ArtworkPalette.contrast(t.accent, t.onAccent) >= 4.5) }
    }
    @Test fun `mid grey fails AA with both text colours, so the accent is moved off it`() {
        val midGrey = 0xFF777777.toInt(); assertTrue(ArtworkPalette.contrast(midGrey, 0xFFFFFFFF.toInt()) < 4.5); assertTrue(ArtworkPalette.contrast(midGrey, 0xFF080808.toInt()) < 4.5)
        for (dark in listOf(true, false)) { val t = ArtworkPalette.themeFrom(listOf(midGrey), dark); assertTrue(ArtworkPalette.contrast(t.accent, t.onAccent) >= 4.5) }
    }
    @Test fun `the stage takes its colours from the cover once it has loaded`() {
        val artwork = Artwork(listOf(dsIndigo), imageUrl = "https://lh3.googleusercontent.com/c=w544-h544"); val cover = CoverColors(listOf(dsGold, dsGrey), brightest = dsGold)
        assertEquals(ArtworkPalette.themeFrom(listOf(dsGold, dsGrey), dark = true), ArtworkPalette.coverTheme(artwork, cover, dark = true)); assertEquals(ArtworkPalette.themeFrom(listOf(dsGold, dsGrey), dark = false), ArtworkPalette.coverTheme(artwork, cover, dark = false))
    }
    @Test fun `a cover that cannot load keeps the artwork's own colours`() {
        val artwork = Artwork(listOf(dsIndigo, dsGold), imageUrl = "https://lh3.googleusercontent.com/c=w544-h544"); val fallback = ArtworkPalette.themeFrom(listOf(dsIndigo, dsGold), dark = true)
        assertEquals(fallback, ArtworkPalette.coverTheme(artwork, null, dark = true)); assertEquals(fallback, ArtworkPalette.coverTheme(artwork, CoverColors(emptyList(), brightest = dsGold), dark = true))
    }
    @Test fun `the accent takes the vibrant swatch's hue while the wash keeps the dominant one`() {
        val teal = 0xFF2E6F73.toInt(); val red = 0xFFE0303A.toInt()
        for (dark in listOf(true, false)) { val theme = ArtworkPalette.themeFrom(listOf(teal, red), dark); assertEquals(hueOf(teal), hueOf(theme.backdropTop), 3f); assertEquals(hueOf(red), hueOf(theme.accent), 3f) }
    }
    @Test fun `a grey second swatch leaves the accent on the cover's own hue`() { val teal = 0xFF2E6F73.toInt(); assertEquals(hueOf(teal), hueOf(ArtworkPalette.themeFrom(listOf(teal, dsGrey), dark = true).accent), 3f) }
    @Test fun `contrast of black and white is 21`() = assertEquals(21.0, ArtworkPalette.contrast(0xFF000000.toInt(), 0xFFFFFFFF.toInt()), 0.01)
}

/** Cover colours read from bitmaps drawn here, the way a decoded cover reaches the stage. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class CoverColorsTest {
    private val saffron = 0xFFFF9F1C.toInt()
    private fun cover(background: Int, draw: Canvas.(Paint) -> Unit = {}): Bitmap = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888).also { bitmap -> Canvas(bitmap).apply { drawColor(background); draw(Paint()) } }

    @Test fun `a mostly navy cover with a saffron detail washes navy and accents saffron`() {
        val colors = coverColorsOf(cover(dsNavy) { paint -> paint.color = saffron; drawRect(80f, 80f, 120f, 120f, paint) })
        assertEquals(hueOf(dsNavy), hueOf(colors.swatches[0]), 8f); assertEquals(hueOf(saffron), hueOf(colors.swatches[1]), 8f)
        val theme = ArtworkPalette.themeFrom(colors.swatches, dark = true); assertEquals(hueOf(dsNavy), hueOf(theme.backdropTop), 8f); assertEquals(hueOf(saffron), hueOf(theme.accent), 8f)
    }
    @Test fun `a grey cover keeps a neutral accent`() { val colors = coverColorsOf(cover(0xFF6E6E6E.toInt()) { paint -> paint.color = 0xFF9A9A9A.toInt(); drawCircle(64f, 64f, 30f, paint) }); assertEquals(0f, ArtworkPalette.saturation(ArtworkPalette.themeFrom(colors.swatches, dark = true).accent), 0.01f) }
    @Test fun `the brightest colour is what a large white area blurs to`() = assertTrue(ArtworkPalette.relativeLuminance(coverColorsOf(cover(dsNavy) { paint -> paint.color = 0xFFFFFFFF.toInt(); drawRect(0f, 0f, 64f, 64f, paint) }).brightest) > 0.9)
    @Test fun `an all-white cover, which the palette filters out, still has colours`() { val colors = coverColorsOf(cover(0xFFFFFFFF.toInt())); assertTrue(colors.swatches.isNotEmpty()); assertTrue(ArtworkPalette.relativeLuminance(colors.brightest) > 0.9) }
}

class CoverUrlsTest {
    private val albumCover = "https://lh3.googleusercontent.com/cover=w544-h544-l90-rj"
    private val avatar = "https://yt3.ggpht.com/avatar=s544-c-k-c0x00ffffff-no-rj"
    private val videoThumbnail = "https://i.ytimg.com/vi/x7kGuhlXmFI/hqdefault.jpg?sqp=a"

    @Test fun `a list row asks for the smallest bucket that covers it`() = assertEquals("https://lh3.googleusercontent.com/cover=w240-h240-l90-rj", sizedCoverUrl(albumCover, 144))
    @Test fun `an exact bucket is not rounded up`() = assertEquals("https://lh3.googleusercontent.com/cover=w120-h120-l90-rj", sizedCoverUrl(albumCover, 120))
    @Test fun `now playing is capped at the largest bucket`() = assertEquals("https://lh3.googleusercontent.com/cover=w1080-h1080-l90-rj", sizedCoverUrl(albumCover, 4000))
    @Test fun `an unknown slot size asks for the default cover size`() = assertEquals(albumCover, sizedCoverUrl(albumCover, 0))
    @Test fun `artist avatars resize through their single side parameter`() = assertEquals("https://yt3.ggpht.com/avatar=s240-c-k-c0x00ffffff-no-rj", sizedCoverUrl(avatar, 200))
    @Test fun `video thumbnails and other hosts are fetched as they are`() { assertEquals(videoThumbnail, sizedCoverUrl(videoThumbnail, 144)); assertEquals("https://example.org/a=w100-h100", sizedCoverUrl("https://example.org/a=w100-h100", 144)) }
    @Test fun `only video thumbnails are cropped`() { assertTrue(needsSquareCrop(videoThumbnail)); assertTrue(needsSquareCrop("https://i9.ytimg.com/vi_webp/x/maxresdefault.webp")); assertFalse(needsSquareCrop(albumCover)); assertFalse(needsSquareCrop(avatar)) }
    @Test fun `a 16 by 9 thumbnail keeps its full height, centred`() { assertEquals(IntRect(280, 0, 1000, 720), videoThumbnailSquare(1280, 720)); assertEquals(IntRect(70, 0, 250, 180), videoThumbnailSquare(320, 180)) }
    @Test fun `a 4 by 3 thumbnail drops its letterbox bars`() = assertEquals(IntRect(105, 45, 375, 315), videoThumbnailSquare(480, 360))
    @Test fun `artwork without a usable url has no cover to load`() { assertNull(coverUrlOf(Artwork(listOf(0xFF6C5CE7.toInt())))); assertNull(coverUrlOf(Artwork(listOf(0xFF6C5CE7.toInt()), imageUrl = " "))); assertEquals(albumCover, coverUrlOf(Artwork(listOf(0xFF6C5CE7.toInt()), imageUrl = albumCover))) }
}

class ReorderTest {
    @Test fun `a drag lands on the nearest whole row inside the list`() { assertEquals(2, reorderTarget(from = 2, offset = 20f, rowHeight = 64f, count = 5)); assertEquals(3, reorderTarget(from = 2, offset = 40f, rowHeight = 64f, count = 5)); assertEquals(0, reorderTarget(from = 2, offset = -100f, rowHeight = 64f, count = 5)); assertEquals(4, reorderTarget(from = 2, offset = 900f, rowHeight = 64f, count = 5)) }
    @Test fun `an unmeasured row stays where it is`() = assertEquals(2, reorderTarget(from = 2, offset = 300f, rowHeight = 0f, count = 5))
    @Test fun `a drag ticks once for each row it passes, and not past the ends`() {
        var ticks = 0; val state = ReorderState(onStep = { ticks++ }).apply { rowHeight = 64f }; state.start(index = 1, count = 4); state.drag(20f); assertEquals("inside its own row", 0, ticks)
        state.drag(30f); assertEquals("over the next row", 1, ticks); state.drag(64f); assertEquals(2, ticks); state.drag(500f); assertEquals("the last row is as far as it goes", 2, ticks); state.drag(-550f); assertEquals("back over the row after its own", 3, ticks); assertEquals(1 to 2, state.finish())
    }
    @Test fun `rows between the start and the target step aside toward the start`() { assertEquals(listOf(0, -1, -1, 0, 0), (0..4).map { reorderShift(it, from = 0, target = 2) }); assertEquals(listOf(0, 1, 1, 0, 0), (0..4).map { reorderShift(it, from = 3, target = 1) }) }
}

class ThemeContractTest {
    private fun contrast(a: Color, b: Color) = ArtworkPalette.contrast(a.toArgb(), b.toArgb())
    private fun assertReadable(scheme: ColorScheme, label: String) {
        for (surface in scheme.run { listOf(background, surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest) }) {
            assertTrue("$label: primary on $surface", contrast(scheme.primary, surface) >= 4.5); assertTrue("$label: text on $surface", contrast(scheme.onSurface, surface) >= 4.5); assertTrue("$label: secondary text on $surface", contrast(scheme.onSurfaceVariant, surface) >= 4.5)
        }
        assertTrue("$label: ink on primary", contrast(scheme.onPrimary, scheme.primary) >= 4.5)
    }
    private val coverSweep = (0 until 360 step 30).flatMap { h -> listOf(0.4f, 1f).flatMap { sat -> listOf(0.15f, 0.5f, 0.85f).map { l -> ArtworkPalette.fromHsl(h.toFloat(), sat, l) } } } + listOf(0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFE000.toInt(), 0xFF777777.toInt())

    @Test fun `brand chrome has neutral bases and readable foregrounds`() { for (dark in listOf(true, false)) { val base = sitaraColorScheme(dark); assertEquals(if (dark) SitaraColors.Obsidian else SitaraColors.Alabaster, base.background); assertReadable(base, "brand dark=$dark") } }
    @Test fun `every palette reads at AA in light, dark and pure black`() { for (palette in Palette.entries) for (dark in listOf(true, false)) for (pureBlack in listOf(false, true)) assertReadable(sitaraColorScheme(dark, pureBlack, accent = accentTone(palette.accent, dark), tint = surfaceTint(palette.tone)), "$palette dark=$dark black=$pureBlack") }
    @Test fun `a toned palette really tints the surfaces, and neutral leaves them alone`() { for (dark in listOf(true, false)) { assertEquals(sitaraColorScheme(dark).surfaceContainerHigh, sitaraColorScheme(dark, tint = surfaceTint(SurfaceTone.NEUTRAL)).surfaceContainerHigh); for (tone in SurfaceTone.entries - SurfaceTone.NEUTRAL) assertNotEquals("$tone dark=$dark", sitaraColorScheme(dark).surfaceContainerHigh, sitaraColorScheme(dark, tint = surfaceTint(tone)).surfaceContainerHigh) } }
    @Test fun `every swatch is its own tuned tone and reads at AA on light, dark and pure black`() {
        for (accent in AccentColor.entries) for (dark in listOf(true, false)) { val tone = accentTone(accent, dark) ?: continue; for (pureBlack in listOf(false, true)) { val scheme = sitaraColorScheme(dark, pureBlack, accent = tone); assertEquals("$accent dark=$dark", tone, scheme.primary); assertReadable(scheme, "$accent dark=$dark black=$pureBlack") } }
        assertEquals(null, accentTone(AccentColor.ARTWORK, dark = true))
    }
    @Test fun `carbon primary is warm ivory in dark and obsidian ink in light, with saffron preserved as an accent`() { assertEquals(Color(0xFFF5F5F7), sitaraColorScheme(true).primary); assertEquals(Color(0xFF111113), sitaraColorScheme(false).primary); assertEquals(SitaraColors.Saffron, accentTone(AccentColor.SAFFRON, dark = true)); assertEquals(SitaraColors.SaffronInk, accentTone(AccentColor.SAFFRON, dark = false)) }
    @Test fun `any wallpaper or cover accent is walked to AA on light and dark`() { for (seed in coverSweep) for (dark in listOf(true, false)) assertReadable(sitaraColorScheme(dark, accent = Color(seed)), "accent ${Integer.toHexString(seed)} dark=$dark") }
    @Test fun `artwork tinted surfaces keep every text colour readable`() { for (tint in coverSweep) for (dark in listOf(true, false)) for (accent in listOf(Color(tint), accentTone(AccentColor.SAFFRON, dark)!!)) assertReadable(sitaraColorScheme(dark, accent = accent, tint = Color(tint)), "tint ${Integer.toHexString(tint)} dark=$dark") }
    @Test fun `a coloured cover tints the surfaces, a grey one leaves them neutral`() { val red = Color(0xFFC62828); assertNotEquals(sitaraColorScheme(true).surfaceContainer, sitaraColorScheme(true, tint = red).surfaceContainer); val tinted = sitaraColorScheme(false, tint = red).surfaceContainerHigh; assertTrue("red tint reads warm", tinted.red > tinted.blue); val grey = sitaraColorScheme(true, tint = Color(0xFF777777)).surfaceContainerHigh; assertEquals(grey.red, grey.blue, 0.01f) }
    @Test fun `pure black turns dark surfaces black and leaves the light theme alone`() { val black = sitaraColorScheme(dark = true, pureBlack = true); assertEquals(Color.Black, black.background); assertEquals(Color.Black, black.surface); assertEquals(Color.Black, black.surfaceContainer); assertEquals(sitaraColorScheme(dark = false), sitaraColorScheme(dark = false, pureBlack = true)); assertEquals(Color.Black, sitaraColorScheme(dark = true, pureBlack = true, tint = Color(0xFFC62828)).surfaceContainer) }
    @Test fun `stage text and lyrics stay readable over any cover, even a white one`() {
        for (cover in coverSweep) {
            val theme = ArtworkPalette.themeFrom(listOf(cover), dark = true); val scrim = ArtworkPalette.stageScrim(cover, theme, SitaraColors.StageSecondary.toArgb())
            val backdrop = Color(ArtworkPalette.stageBrightest(cover, theme, scrim)); val label = "cover ${Integer.toHexString(cover)} scrim $scrim"; val inactive = Color.White.copy(alpha = ArtworkScrim.InactiveLyric).compositeOver(backdrop)
            assertTrue(label, ArtworkPalette.contrast(SitaraColors.StageContent.toArgb(), backdrop.toArgb()) >= 4.5); assertTrue(label, ArtworkPalette.contrast(SitaraColors.StageSecondary.toArgb(), backdrop.toArgb()) >= 4.5); assertTrue(label, ArtworkPalette.contrast(inactive.toArgb(), backdrop.toArgb()) >= 4.5)
        }
    }
    @Test fun `a dark cover keeps the lightest scrim, so its colour shows, and a white one gets a heavier one`() { val white = 0xFFFFFFFF.toInt(); val text = SitaraColors.StageSecondary.toArgb(); assertEquals(ArtworkScrim.Floor, ArtworkPalette.stageScrim(dsNavy, ArtworkPalette.themeFrom(listOf(dsNavy), dark = true), text), 0.001f); assertTrue(ArtworkPalette.stageScrim(white, ArtworkPalette.themeFrom(listOf(white), dark = true), text) > ArtworkScrim.Floor + 0.2f) }
}
