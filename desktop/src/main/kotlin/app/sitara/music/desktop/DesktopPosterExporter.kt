package app.sitara.music.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.Track
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Color4f
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.Gradient
import org.jetbrains.skia.Image
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint
import org.jetbrains.skia.PaintMode
import org.jetbrains.skia.PaintStrokeCap
import org.jetbrains.skia.PathBuilder
import org.jetbrains.skia.RRect
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Shader
import org.jetbrains.skia.Surface
import org.jetbrains.skia.paragraph.Alignment
import org.jetbrains.skia.paragraph.FontCollection
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.TextStyle

enum class PosterAspect(val label: String, val width: Int, val height: Int) {
    PORTRAIT_4_5("4:5", 1080, 1350),
    STORY_9_16("9:16", 1080, 1920),
}

enum class LyricsPosterStyle(val label: String, val tagline: String) {
    LIQUID_GLASS("Liquid Glass", "Frosted refractive card over aurora"),
    VINYL("Vinyl", "Spun studio LP sleeve with grooves"),
    EDITORIAL("Editorial Poster", "Swiss gallery archival typography"),
    NEON_MESH("Neon Mesh", "Chromatic aurora with luminous glow"),
}

data class LyricsPosterRequest(
    val track: Track, val lines: List<String>, val transliterations: List<String?> = emptyList(),
    val style: LyricsPosterStyle = LyricsPosterStyle.LIQUID_GLASS, val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5,
    val includeTransliteration: Boolean = true,
)

data class TasteDnaCardRequest(
    val dna: SonicDna, val stats: ListeningStats, val rangeLabel: String,
    val accentArgb: Int = 0xFFFA2D48.toInt(), val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5,
)

/** Pure-Skia deterministic high-DPI PNG exporter for Sitara Desktop. */
object DesktopPosterExporter {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private val fontCollection: FontCollection by lazy { FontCollection().apply { setDefaultFontManager(FontMgr.default) } }

    fun renderLyricsPosterPng(request: LyricsPosterRequest): ByteArray = renderLyricsPosterImage(request).encodePng("lyrics poster")
    fun renderLyricsPosterPreview(request: LyricsPosterRequest): ImageBitmap = renderLyricsPosterImage(request).use(Image::toComposeImageBitmap)
    fun renderTasteDnaPng(request: TasteDnaCardRequest): ByteArray = renderTasteDnaImage(request).encodePng("Taste DNA")
    fun renderTasteDnaPreview(request: TasteDnaCardRequest): ImageBitmap = renderTasteDnaImage(request).use(Image::toComposeImageBitmap)

    fun savePng(pngBytes: ByteArray, prefix: String, targetDir: Path = defaultExportDir()): Path {
        Files.createDirectories(targetDir)
        val safe = prefix.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(36).ifBlank { "sitara-export" }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US).withZone(ZoneId.systemDefault()).format(Instant.now())
        return targetDir.resolve("sitara-$safe-$stamp.png").also { Files.write(it, pngBytes) }
    }

    fun defaultExportDir(userHome: String = System.getProperty("user.home").orEmpty()): Path = Paths.get(userHome, "Pictures", "Sitara")

    private fun renderLyricsPosterImage(req: LyricsPosterRequest): Image = renderSurface(req.aspect) { c, w, h ->
        val pal = extractPalette(req.track.artwork)
        val lines = req.lines.filter(String::isNotBlank).take(4).ifEmpty { listOf("Sitara, light the dark") }
        when (req.style) {
            LyricsPosterStyle.LIQUID_GLASS -> drawLiquidGlassPoster(c, w, h, req, lines, pal)
            LyricsPosterStyle.VINYL -> drawVinylPoster(c, w, h, req, lines, pal)
            LyricsPosterStyle.EDITORIAL -> drawEditorialPoster(c, w, h, req, lines, pal)
            LyricsPosterStyle.NEON_MESH -> drawNeonMeshPoster(c, w, h, req, lines, pal)
        }
    }

    private fun renderTasteDnaImage(req: TasteDnaCardRequest): Image = renderSurface(req.aspect) { c, w, h -> drawTasteDnaCard(c, w, h, req) }

    private inline fun renderSurface(aspect: PosterAspect, draw: (Canvas, Float, Float) -> Unit): Image =
        Surface.makeRasterN32Premul(aspect.width, aspect.height).use { s -> draw(s.canvas, aspect.width.toFloat(), aspect.height.toFloat()); s.makeImageSnapshot() }

    private fun Image.encodePng(label: String): ByteArray = use { (encodeToData(EncodedImageFormat.PNG) ?: error("Skia failed to encode $label PNG")).use { it.bytes } }

    // --- 4 Lyrics Poster Recipes ---

    private fun drawLiquidGlassPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        drawAtmosphericMeshBackdrop(c, w, h, pal, 1.0f)
        val m = 84f; val vPad = if (h > 1500f) 170f else 108f; val cardW = w - m * 2f; val cardH = h - vPad * 2f
        val card = rrect(m, vPad, cardW, cardH, 52f)
        c.drawBlurRRectShadow(rrect(m, vPad + 22f, cardW, cardH, 52f), 42f, 0.50f)
        c.fillRRect(card, shader = linearShader(m, vPad, m + cardW, vPad + cardH, intArrayOf(0xFF1A1B26.toInt().alpha(0.72f), 0xFF0E1019.toInt().alpha(0.80f))))
        c.clipped(card) { fillLinear(m, vPad, m, vPad + cardH * 0.42f, intArrayOf(WHITE.alpha(0.16f), 0), rect(m, vPad, cardW, cardH * 0.42f)) }
        c.strokeRRect(card, 2.4f, shader = linearShader(m, vPad, m + cardW, vPad + cardH, intArrayOf(WHITE.alpha(0.48f), WHITE.alpha(0.10f), pal.accent.alpha(0.42f)), floatArrayOf(0f, 0.48f, 1f)))

        val ix = m + 68f; val iw = cardW - 136f; val hy = vPad + 68f
        drawTrackBanner(c, req.track, pal, ix, hy, iw, 112f, 24f, 36f, 24f, 0xFFFAFBFD.toInt(), 0xFFD5D7E4.toInt().alpha(0.85f), 30f, 14f, 66f)
        c.drawHairline(ix, hy + 156f, ix + iw, hy + 156f, WHITE.alpha(0.14f))
        drawLyricStack(c, lines, req, ix, hy + 216f, iw, vPad + cardH - 136f, sized(lines.size, 56f, 48f, 42f), WHITE, 26f, lerpArgb(0xFFFFCF9E.toInt(), pal.accent, 0.35f).alpha(0.92f))
        drawBrandColophon(c, ix, vPad + cardH - 86f, iw, 36f, pal.accent, "SITARA · LIQUID GLASS", 22f, WHITE.alpha(0.72f))
    }

    private fun drawVinylPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        val full = rect(0f, 0f, w, h)
        c.fillLinear(0f, 0f, w, h, intArrayOf(0xFF131116.toInt(), 0xFF0A090D.toInt(), 0xFF161018.toInt()), full, floatArrayOf(0f, 0.55f, 1f))
        c.fillRadial(w * 0.56f, h * 0.30f, w * 0.62f, intArrayOf(pal.primary.alpha(0.42f), pal.accent.alpha(0.14f), 0), full, floatArrayOf(0f, 0.50f, 1f))

        val sz = 370f; val sx = 128f; val sy = if (h > 1500f) 196f else 112f
        val vx = sx + sz + 92f; val vy = sy + sz * 0.50f; val vr = sz * 0.48f
        c.fillCircle(vx + 8f, vy + 14f, vr, color = BLACK.alpha(0.72f), blur = 28f)
        c.fillCircle(vx, vy, vr, shader = radialShader(vx, vy, vr, intArrayOf(0xFF1E1E24.toInt(), 0xFF0B0B0F.toInt(), 0xFF16161C.toInt(), 0xFF070709.toInt()), floatArrayOf(0f, 0.45f, 0.80f, 1f)))
        c.drawStrokeCircles(vx, vy, (1..15).map { r -> Triple(vr * (0.40f + r * 0.037f), 1.2f, WHITE.alpha(if (r % 3 == 0) 0.11f else 0.045f)) })
        withPaint {
            it.mode = PaintMode.STROKE; it.strokeWidth = 28f; it.color = WHITE.alpha(0.055f); it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 18f)
            c.drawLine(vx - vr * 0.65f, vy - vr * 0.65f, vx + vr * 0.65f, vy + vr * 0.65f, it)
        }
        c.fillCircle(vx, vy, vr * 0.34f, shader = linearShader(vx - 64f, vy - 64f, vx + 64f, vy + 64f, intArrayOf(pal.primary, pal.accent)))
        drawSitaraStar(c, vx, vy, 44f, WHITE)
        c.fillCircle(vx, vy, 10f, color = 0xFF0A090D.toInt())

        c.drawBlurRRectShadow(rrect(sx + 6f, sy + 18f, sz, sz, 22f), 32f, 0.65f)
        drawProceduralCover(c, sx, sy, sz, 22f, req.track.artwork, pal)

        val bx = 112f; val bw = w - 224f; val fy = h - 178f
        drawLyricStack(c, lines, req, bx, sy + sz + 84f, bw, h - 190f, sized(lines.size, 56f, 48f, 42f), 0xFFFBF8F2.toInt(), 25f, lerpArgb(0xFFF6D5A8.toInt(), pal.accent, 0.30f).alpha(0.88f), 1.25f, -0.6f)
        c.drawHairline(bx, fy, bx + bw, fy, WHITE.alpha(0.16f))
        drawParagraph(c, "${req.track.title} — ${req.track.artist}", bx, fy + 26f, bw - 180f, 28f, WHITE, FontStyle.BOLD)
        drawParagraph(c, "SIDE A · 48 KHZ · SITARA VINYL EDITION", bx, fy + 72f, bw, 19f, pal.accent.alpha(0.92f), FontStyle.BOLD, letterSpacing = 2.6f)
    }

    private fun drawEditorialPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        c.fillLinear(0f, 0f, 0f, h, intArrayOf(lerpArgb(0xFFF6F2EA.toInt(), pal.primary, 0.08f), lerpArgb(0xFFEBE4D7.toInt(), pal.secondary, 0.10f)), rect(0f, 0f, w, h))
        val ink = 0xFF141318.toInt(); val accentInk = darkenForPaper(pal.accent)
        val pad = 68f; val ix = pad + 48f; val iw = w - ix * 2f; val mastY = pad + 36f; val bandTop = h - pad - 188f

        withPaint { it.mode = PaintMode.STROKE; it.strokeWidth = 2.2f; it.color = ink.alpha(0.85f); c.drawRect(rect(pad, pad, w - pad * 2f, h - pad * 2f), it) }
        drawBrandColophon(c, ix, mastY, iw, 32f, accentInk, "SITARA ARCHIVE · EDITORIAL", 21f, ink)
        c.drawHairline(pad, mastY + 56f, w - pad, mastY + 56f, ink.alpha(0.25f))
        drawParagraph(c, "“", ix - 10f, mastY + 76f, 120f, 132f, accentInk.alpha(0.88f), FontStyle.BOLD, 0.9f)
        drawLyricStack(c, lines, req, ix, mastY + 196f, iw, h - pad - 200f, sized(lines.size, 64f, 54f, 46f), ink, 27f, accentInk, 1.18f, -1.2f)

        c.drawHairline(pad, bandTop, w - pad, bandTop, ink.alpha(0.25f))
        drawProceduralCover(c, ix, bandTop + 34f, 118f, 14f, req.track.artwork, pal)
        drawParagraph(c, req.track.title.uppercase(Locale.US), ix + 148f, bandTop + 42f, iw - 148f, 32f, ink, FontStyle.BOLD, letterSpacing = 0.8f)
        drawParagraph(c, "${req.track.artist}  /  ${req.track.album}", ix + 148f, bandTop + 92f, iw - 148f, 23f, 0xFF5A5660.toInt())
        drawParagraph(c, "NO. 03 · 32-BIT FLOAT STUDIO PRESS", ix + 148f, bandTop + 130f, iw - 148f, 17f, accentInk, FontStyle.BOLD, letterSpacing = 2.0f)
    }

    private fun drawNeonMeshPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        drawAtmosphericMeshBackdrop(c, w, h, pal, 1.42f)
        val cx = w * 0.5f; val pad = 74f; val ix = pad + 64f; val iw = w - ix * 2f; val py = h - pad - 156f
        c.drawStrokeCircles(cx, h * 0.44f, listOf(Triple(w * 0.38f, 2f, pal.accent.alpha(0.30f)), Triple(w * 0.50f, 2f, WHITE.alpha(0.12f))))

        val frame = rrect(pad, pad, w - pad * 2f, h - pad * 2f, 44f)
        c.strokeRRect(frame, 10f, shader = linearShader(pad, pad, w - pad, h - pad, intArrayOf(pal.accent, pal.secondary, pal.primary)), blur = 18f)
        c.strokeRRect(frame, 2.5f, shader = linearShader(pad, pad, w - pad, h - pad, intArrayOf(WHITE, pal.accent, pal.secondary)))

        drawSitaraStar(c, cx, pad + 92f, 52f, pal.accent)
        drawParagraph(c, "SITARA · NEON MESH", ix, pad + 132f, iw, 20f, WHITE.alpha(0.78f), FontStyle.BOLD, letterSpacing = 4.0f, alignment = Alignment.CENTER)
        drawLyricStack(c, lines, req, ix, if (h > 1500f) 410f else 310f, iw, h - pad - 180f, sized(lines.size, 60f, 50f, 44f), WHITE, 26f, lerpArgb(WHITE, pal.secondary, 0.42f), letterSpacing = -0.5f, alignment = Alignment.CENTER)

        val pill = rrect(ix, py, iw, 108f, 28f)
        c.fillRRect(pill, color = 0xFF0A0B14.toInt().alpha(0.72f))
        c.strokeRRect(pill, 1.5f, color = pal.accent.alpha(0.55f))
        drawTrackBanner(c, req.track, pal, ix + 18f, py + 18f, iw - 38f, 72f, 16f, 28f, 20f, WHITE, 0xFFD0D4E6.toInt().alpha(0.86f), 20f, 4f, 42f)
    }

    // --- Zero-Cloud Taste DNA / Sonic Aura Replay Card ---

    private fun drawTasteDnaCard(c: Canvas, w: Float, h: Float, req: TasteDnaCardRequest) {
        val seedColors = req.stats.topArtists.firstOrNull()?.artwork?.colors?.takeIf { it.isNotEmpty() } ?: listOf(req.accentArgb, 0xFF6C5CE7.toInt(), 0xFF00CEC9.toInt())
        val pal = extractPalette(Artwork(seedColors))
        drawAtmosphericMeshBackdrop(c, w, h, pal, 1.15f)

        val pad = 72f; val iw = w - pad * 2f; val ax = w * 0.5f; val ay = if (h > 1500f) 460f else 362f; val ar = 162f
        drawBrandColophon(c, pad, pad, 516f, 38f, pal.accent, "SITARA · SONIC DNA", 24f, WHITE)
        drawPillTag(c, req.rangeLabel.uppercase(Locale.US), w - pad, pad, WHITE.alpha(0.14f), WHITE.alpha(0.30f), WHITE)

        c.fillCircle(ax, ay, ar * 1.6f, shader = radialShader(ax, ay, ar * 1.6f, intArrayOf(pal.accent.alpha(0.52f), pal.secondary.alpha(0.24f), 0), floatArrayOf(0f, 0.55f, 1f)))
        c.drawStrokeCircles(ax, ay, listOf(0.55f to 0.45f, 0.82f to 0.32f, 1.08f to 0.20f, 1.32f to 0.12f).mapIndexed { i, (m, a) -> Triple(ar * m, if (i == 0) 3.2f else 1.8f, (if (i % 2 == 0) pal.accent else WHITE).alpha(a)) })
        val maxH = req.stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        withPaint { p ->
            p.mode = PaintMode.STROKE; p.strokeWidth = 5f; p.strokeCap = PaintStrokeCap.ROUND
            req.stats.listenedByHour.forEachIndexed { hr, ms ->
                val f = (ms.toFloat() / maxH).coerceIn(0.08f, 1f); val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0
                val r0 = ar * 0.86f; val r1 = r0 + ar * (0.12f + f * 0.44f)
                p.color = lerpArgb(pal.accent, pal.secondary, hr / 24f).alpha(0.35f + f * 0.65f)
                c.drawLine(ax + (cos(ang) * r0).toFloat(), ay + (sin(ang) * r0).toFloat(), ax + (cos(ang) * r1).toFloat(), ay + (sin(ang) * r1).toFloat(), p)
            }
        }
        drawSitaraStar(c, ax, ay, 76f, WHITE)

        val titleY = ay + ar + 54f; val tilesY = titleY + 144f; val tileW = (iw - 44f) / 3f; val podY = tilesY + 166f
        drawParagraph(c, req.dna.archetype, pad, titleY, iw, 62f, WHITE, FontStyle.BOLD, letterSpacing = -1.2f, alignment = Alignment.CENTER)
        drawParagraph(c, "${req.dna.chronotype} · Peak ${req.dna.peakHourLabel} · ${req.dna.soundSignature}", pad, titleY + 80f, iw, 26f, 0xFFE0E2EE.toInt().alpha(0.88f), alignment = Alignment.CENTER)

        listOf("LISTENING TIME" to formatListening(req.stats.listenedMs), "TOTAL PLAYS" to req.stats.plays.toString(), "DIVERSITY" to "${req.dna.diversityScore}/100").forEachIndexed { i, (lbl, v) ->
            val tx = pad + i * (tileW + 22f)
            drawGlassTile(c, tx, tilesY, tileW, 132f, 24f, pal.accent)
            drawParagraph(c, lbl, tx + 24f, tilesY + 24f, tileW - 48f, 16f, 0xFFC8CAD8.toInt().alpha(0.82f), FontStyle.BOLD, letterSpacing = 1.6f)
            drawParagraph(c, v, tx + 24f, tilesY + 58f, tileW - 48f, 38f, WHITE, FontStyle.BOLD)
        }

        drawGlassTile(c, pad, podY, iw, if (h > 1500f) 420f else 284f, 30f, pal.secondary)
        drawParagraph(c, "TOP ARTISTS · LOYALTY ${req.dna.topArtistSharePct}%", pad + 32f, podY + 26f, iw - 64f, 18f, pal.accent.alpha(0.96f), FontStyle.BOLD, letterSpacing = 2.0f)
        val topArtists = req.stats.topArtists.take(if (h > 1500f) 5 else 3)
        if (topArtists.isEmpty()) {
            drawParagraph(c, "Listen to songs locally to build your zero-cloud Sonic DNA.", pad + 32f, podY + 92f, iw - 64f, 24f, 0xFFD5D7E4.toInt().alpha(0.78f))
        } else {
            topArtists.forEachIndexed { idx, artist ->
                val rowY = podY + 72f + idx * 66f
                c.fillCircle(pad + 54f, rowY + 22f, 18f, color = artist.artwork.colors.firstOrNull() ?: pal.accent)
                drawParagraph(c, "${idx + 1}.  ${artist.name}", pad + 92f, rowY + 4f, iw - 280f, 28f, WHITE, FontStyle.BOLD)
                drawParagraph(c, "${artist.plays} plays", pad + iw - 190f, rowY + 8f, 158f, 22f, 0xFFD5D7E4.toInt().alpha(0.84f), alignment = Alignment.RIGHT)
            }
        }
        drawParagraph(c, "ZERO-CLOUD · COMPUTED 100% LOCALLY ON SITARA DESKTOP", pad, h - 78f, iw, 18f, WHITE.alpha(0.62f), FontStyle.BOLD, letterSpacing = 2.4f, alignment = Alignment.CENTER)
    }

    // --- Shared Skia Drawing Primitives ---

    private data class PosterPalette(val base: Int, val primary: Int, val secondary: Int, val accent: Int, val tertiary: Int)

    private fun sized(count: Int, le2: Float, eq3: Float, ge4: Float): Float = when { count <= 2 -> le2; count == 3 -> eq3; else -> ge4 }
    private fun rect(x: Float, y: Float, w: Float, h: Float) = Rect.makeXYWH(x, y, w, h)
    private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float) = RRect.makeXYWH(x, y, w, h, r, r)

    private fun extractPalette(artwork: Artwork): PosterPalette {
        val raw = artwork.colors
        val primary = raw.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: raw.firstOrNull() ?: 0xFFFA2D48.toInt()
        val secondary = raw.getOrNull(1)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: DesktopArtworkPalette.companionColor(primary, true, 42f)
        val tertiary = raw.getOrNull(2)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: DesktopArtworkPalette.companionColor(primary, true, -54f)
        return PosterPalette(0xFF0A0A12.toInt(), primary, secondary, DesktopArtworkPalette.themeFrom(raw, true).accent, tertiary)
    }

    private fun drawTrackBanner(
        c: Canvas, track: Track, pal: PosterPalette, x: Float, y: Float, maxW: Float, artSize: Float, radius: Float,
        titleSize: Float, subSize: Float, titleColor: Int, subColor: Int, gap: Float, titleDy: Float, subDy: Float,
    ) {
        drawProceduralCover(c, x, y, artSize, radius, track.artwork, pal)
        val tx = x + artSize + gap; val tw = maxW - artSize - gap
        drawParagraph(c, track.title, tx, y + titleDy, tw, titleSize, titleColor, FontStyle.BOLD, 1.15f)
        drawParagraph(c, "${track.artist} · ${track.album}", tx, y + subDy, tw, subSize, subColor)
    }

    private fun drawBrandColophon(c: Canvas, x: Float, y: Float, maxW: Float, starSize: Float, starColor: Int, text: String, fontSize: Float, textColor: Int) {
        drawSitaraStar(c, x + starSize * 0.55f, y + starSize * 0.52f, starSize, starColor)
        drawParagraph(c, text, x + starSize + 16f, y + 4f, maxW - starSize - 16f, fontSize, textColor, FontStyle.BOLD, letterSpacing = 3.2f)
    }

    private fun drawLyricStack(
        c: Canvas, lines: List<String>, req: LyricsPosterRequest, x: Float, startY: Float, maxW: Float, maxY: Float,
        lyricSize: Float, lyricColor: Int, translitSize: Float, translitColor: Int,
        lineHeight: Float = 1.24f, letterSpacing: Float = -0.8f, alignment: Alignment = Alignment.LEFT,
    ) {
        var y = startY
        lines.forEachIndexed { idx, line ->
            if (y >= maxY) return@forEachIndexed
            y += drawParagraph(c, line, x, y, maxW, lyricSize, lyricColor, FontStyle.BOLD, lineHeight, letterSpacing, alignment) + 14f
            val tr = if (req.includeTransliteration) req.transliterations.getOrNull(idx) else null
            y += if (!tr.isNullOrBlank() && y < maxY) drawParagraph(c, tr, x, y, maxW, translitSize, translitColor, FontStyle.ITALIC, 1.28f, 0f, alignment) + 28f else 22f
        }
    }

    private fun drawAtmosphericMeshBackdrop(c: Canvas, w: Float, h: Float, pal: PosterPalette, neonBoost: Float) {
        val full = rect(0f, 0f, w, h)
        DesktopShaders.buildAtmosphericSkiaShader(w, h, 1.15f, 0.42f, true, neonBoost, Color(pal.base), Color(pal.primary), Color(pal.secondary), Color(pal.accent), Color(pal.tertiary))?.let { sksl ->
            withPaint(aa = false) { it.shader = sksl; c.drawRect(full, it) }; sksl.close(); return
        }
        withPaint(aa = false) { it.color = pal.base; c.drawRect(full, it) }
        listOf(
            Triple(w * 0.20f to h * 0.18f, w * 0.78f, pal.primary.alpha((0.52f * neonBoost).coerceAtMost(0.82f))),
            Triple(w * 0.84f to h * 0.26f, w * 0.72f, pal.secondary.alpha((0.44f * neonBoost).coerceAtMost(0.76f))),
            Triple(w * 0.46f to h * 0.88f, w * 0.70f, pal.accent.alpha((0.38f * neonBoost).coerceAtMost(0.70f))),
            Triple(w * 0.86f to h * 0.80f, w * 0.66f, pal.tertiary.alpha((0.40f * neonBoost).coerceAtMost(0.72f))),
        ).forEach { (pt, r, col) -> c.fillCircle(pt.first, pt.second, r, shader = radialShader(pt.first, pt.second, r, intArrayOf(col, col.alpha(0.18f), 0), floatArrayOf(0f, 0.55f, 1f)), aa = false) }
    }

    private fun drawGlassTile(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, accent: Int) {
        val rr = rrect(x, y, w, h, r)
        c.fillRRect(rr, color = 0xFF141622.toInt().alpha(0.70f))
        c.strokeRRect(rr, 1.8f, shader = linearShader(x, y, x + w, y + h, intArrayOf(WHITE.alpha(0.36f), WHITE.alpha(0.08f), accent.alpha(0.32f)), floatArrayOf(0f, 0.5f, 1f)))
    }

    private fun drawPillTag(c: Canvas, text: String, rightX: Float, topY: Float, bg: Int, border: Int, fg: Int) {
        val pw = (text.length * 14f + 52f).coerceIn(136f, 280f); val x = rightX - pw; val rr = rrect(x, topY, pw, 46f, 23f)
        c.fillRRect(rr, color = bg); c.strokeRRect(rr, 1.5f, color = border)
        drawParagraph(c, text, x, topY + 11f, pw, 18f, fg, FontStyle.BOLD, letterSpacing = 1.8f, alignment = Alignment.CENTER)
    }

    private fun drawProceduralCover(c: Canvas, x: Float, y: Float, size: Float, r: Float, artwork: Artwork, pal: PosterPalette) {
        val rr = rrect(x, y, size, size, r); val box = rect(x, y, size, size)
        val colors = artwork.colors.takeIf { it.size >= 2 }?.toIntArray() ?: intArrayOf(pal.primary, pal.secondary, 0xFF10111A.toInt())
        c.clipped(rr) {
            fillLinear(x, y, x + size, y + size, colors, box)
            fillRadial(x + size * 0.28f, y + size * 0.24f, size * 0.72f, intArrayOf(WHITE.alpha(0.28f), 0), box)
            drawStrokeCircles(x + size * 0.74f, y + size * 0.74f, listOf(Triple(size * 0.34f, (size * 0.018f).coerceAtLeast(1.5f), WHITE.alpha(0.16f))))
            drawSitaraStar(this, x + size * 0.5f, y + size * 0.5f, size * 0.42f, WHITE.alpha(0.26f))
        }
        c.strokeRRect(rr, 1.8f, color = WHITE.alpha(0.30f))
    }

    private fun skiaGradient(colors: IntArray, pos: FloatArray? = null) = Gradient(Gradient.Colors(colors.map(::Color4f).toTypedArray(), pos, FilterTileMode.CLAMP, null), Gradient.Interpolation())
    private fun linearShader(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, pos: FloatArray? = null) = Shader.makeLinearGradient(x0, y0, x1, y1, skiaGradient(colors, pos))
    private fun radialShader(x: Float, y: Float, r: Float, colors: IntArray, pos: FloatArray? = null) = Shader.makeRadialGradient(x, y, r, skiaGradient(colors, pos))
    private inline fun withPaint(aa: Boolean = true, block: (Paint) -> Unit) = Paint().use { it.isAntiAlias = aa; block(it) }
    private inline fun Canvas.clipped(rr: RRect, block: Canvas.() -> Unit) { save(); clipRRect(rr, true); block(); restore() }
    private fun Canvas.fillLinear(x0: Float, y0: Float, x1: Float, y1: Float, colors: IntArray, r: Rect, pos: FloatArray? = null) = withPaint { it.shader = linearShader(x0, y0, x1, y1, colors, pos); drawRect(r, it) }
    private fun Canvas.fillRadial(x: Float, y: Float, rad: Float, colors: IntArray, r: Rect, pos: FloatArray? = null) = withPaint { it.shader = radialShader(x, y, rad, colors, pos); drawRect(r, it) }
    private fun Canvas.fillRRect(rr: RRect, color: Int? = null, shader: Shader? = null) = withPaint { if (color != null) it.color = color; if (shader != null) it.shader = shader; drawRRect(rr, it) }
    private fun Canvas.fillCircle(cx: Float, cy: Float, r: Float, color: Int? = null, shader: Shader? = null, blur: Float = 0f, aa: Boolean = true) = withPaint(aa) {
        if (color != null) it.color = color; if (shader != null) it.shader = shader
        if (blur > 0f) it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur)
        drawCircle(cx, cy, r, it)
    }
    private fun Canvas.drawBlurRRectShadow(rr: RRect, blur: Float, alpha: Float) = withPaint { it.color = BLACK.alpha(alpha); it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur); drawRRect(rr, it) }
    private fun Canvas.drawStrokeCircles(cx: Float, cy: Float, rings: List<Triple<Float, Float, Int>>) = withPaint { p ->
        p.mode = PaintMode.STROKE; rings.forEach { (r, sw, col) -> p.strokeWidth = sw; p.color = col; drawCircle(cx, cy, r, p) }
    }
    private fun Canvas.strokeRRect(rr: RRect, width: Float, color: Int? = null, shader: Shader? = null, blur: Float = 0f) = withPaint {
        it.mode = PaintMode.STROKE; it.strokeWidth = width
        if (color != null) it.color = color; if (shader != null) it.shader = shader
        if (blur > 0f) it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur)
        drawRRect(rr, it)
    }
    private fun Canvas.drawHairline(x0: Float, y0: Float, x1: Float, y1: Float, color: Int) = withPaint(aa = false) { it.color = color; it.strokeWidth = 1.5f; drawLine(x0, y0, x1, y1, it) }

    private fun drawSitaraStar(c: Canvas, cx: Float, cy: Float, size: Float, colorArgb: Int) {
        val ox = cx - size / 2f; val oy = cy - size / 2f
        fun m(v: Float, o: Float) = o + ((v - 22f) / 64f) * size
        withPaint { paint ->
            paint.color = colorArgb
            SITARA_STAR_RAYS.forEach { pts ->
                PathBuilder().use { b ->
                    b.moveTo(m(pts[0], ox), m(pts[1], oy))
                    for (i in 2 until pts.size step 2) b.lineTo(m(pts[i], ox), m(pts[i + 1], oy))
                    b.lineTo(m(pts[0], ox), m(pts[1], oy)); b.detach().use { c.drawPath(it, paint) }
                }
            }
        }
    }

    private fun drawParagraph(
        c: Canvas, text: String, x: Float, y: Float, maxWidth: Float, fontSize: Float, color: Int,
        fontStyle: FontStyle = FontStyle.NORMAL, lineHeight: Float = 1.2f, letterSpacing: Float = 0f, alignment: Alignment = Alignment.LEFT,
    ): Float {
        val style = ParagraphStyle().apply {
            this.alignment = alignment
            textStyle = TextStyle().apply { this.color = color; this.fontSize = fontSize; this.fontStyle = fontStyle; this.height = lineHeight; this.letterSpacing = letterSpacing }
        }
        return ParagraphBuilder(style, fontCollection).use { b -> b.addText(text); b.build().also { it.layout(maxWidth.coerceAtLeast(1f)) } }.use { it.paint(c, x, y); it.height }
    }

    private fun Int.alpha(a: Float): Int = ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or (this and 0x00FFFFFF)
    private fun lerpArgb(a: Int, b: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        fun ch(s: Int) = (((a ushr s) and 0xFF) + (((b ushr s) and 0xFF) - ((a ushr s) and 0xFF)) * t).toInt().coerceIn(0, 255)
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
    private fun darkenForPaper(argb: Int): Int = DesktopArtworkPalette.toHsl(argb).let { (h, s, l) -> DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.45f, 0.85f), min(l, 0.36f)) }
}
