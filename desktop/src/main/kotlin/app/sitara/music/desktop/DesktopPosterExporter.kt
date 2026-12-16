package app.sitara.music.desktop

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import app.sitara.music.core.common.Oklch
import app.sitara.music.core.common.OklchPalette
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

enum class PosterAspect(val label: String, val width: Int, val height: Int) { PORTRAIT_4_5("4:5", 1080, 1350), STORY_9_16("9:16", 1080, 1920) }
enum class LyricsPosterStyle(val label: String, val tagline: String) { LIQUID_GLASS("Liquid Glass", "Frosted refractive card over aurora"), VINYL("Vinyl", "Spun studio LP sleeve with grooves"), EDITORIAL("Editorial Poster", "Swiss gallery archival typography"), NEON_MESH("Neon Mesh", "Chromatic aurora with luminous glow") }
data class LyricsPosterRequest(val track: Track, val lines: List<String>, val transliterations: List<String?> = emptyList(), val style: LyricsPosterStyle = LyricsPosterStyle.LIQUID_GLASS, val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5, val includeTransliteration: Boolean = true)
data class TasteDnaCardRequest(val dna: SonicDna, val stats: ListeningStats, val rangeLabel: String, val accentArgb: Int = 0xFFF5B841.toInt(), val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5)

object DesktopPosterExporter {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()
    private const val STARLIGHT_CREAM = 0xFFFFF8DF.toInt()
    private const val STARLIGHT_GOLD = 0xFFF5B841.toInt()
    private const val STARLIGHT_BRONZE = 0xFFB86B0A.toInt()
    private val fontCollection: FontCollection by lazy { FontCollection().apply { setDefaultFontManager(FontMgr.default) } }

    fun renderLyricsPosterPng(request: LyricsPosterRequest) = renderLyricsImage(request).encodePng("lyrics poster"); fun renderLyricsPosterPreview(request: LyricsPosterRequest): ImageBitmap = renderLyricsImage(request).use(Image::toComposeImageBitmap)
    fun renderTasteDnaPng(request: TasteDnaCardRequest) = renderSurface(request.aspect) { c, w, h -> drawTasteDnaCard(c, w, h, request) }.encodePng("Taste DNA"); fun renderTasteDnaPreview(request: TasteDnaCardRequest): ImageBitmap = renderSurface(request.aspect) { c, w, h -> drawTasteDnaCard(c, w, h, request) }.use(Image::toComposeImageBitmap)
    fun defaultExportDir(userHome: String = System.getProperty("user.home").orEmpty()): Path = Paths.get(userHome, "Pictures", "Sitara")
    fun savePng(pngBytes: ByteArray, prefix: String, targetDir: Path = defaultExportDir()): Path { Files.createDirectories(targetDir); val safe = prefix.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(36).ifBlank { "sitara-export" }; val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US).withZone(ZoneId.systemDefault()).format(Instant.now()); return targetDir.resolve("sitara-$safe-$stamp.png").also { Files.write(it, pngBytes) } }
    private fun renderLyricsImage(req: LyricsPosterRequest) = renderSurface(req.aspect) { c, w, h -> extractPalette(req.track.artwork).let { p -> req.lines.filter(String::isNotBlank).take(4).ifEmpty { listOf("Sitara, light the dark") }.let { l -> when (req.style) { LyricsPosterStyle.LIQUID_GLASS -> drawLiquidGlassPoster(c, w, h, req, l, p); LyricsPosterStyle.VINYL -> drawVinylPoster(c, w, h, req, l, p); LyricsPosterStyle.EDITORIAL -> drawEditorialPoster(c, w, h, req, l, p); LyricsPosterStyle.NEON_MESH -> drawNeonMeshPoster(c, w, h, req, l, p) } } } }

    private inline fun renderSurface(aspect: PosterAspect, draw: (Canvas, Float, Float) -> Unit) = Surface.makeRasterN32Premul(aspect.width, aspect.height).use { s -> draw(s.canvas, aspect.width.toFloat(), aspect.height.toFloat()); s.makeImageSnapshot() }
    private fun Image.encodePng(label: String) = use { (encodeToData(EncodedImageFormat.PNG) ?: error("Skia failed to encode $label PNG")).use { it.bytes } }

    private fun drawLiquidGlassPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        drawMesh(c, w, h, pal, 1.15f); drawGrain(c, w, h, WHITE.alpha(0.030f))
        val m = 72f; val vp = if (h > 1500f) 118f else 84f; val cw = w - m * 2f; val ch = h - vp * 2f; val card = rrect(m, vp, cw, ch, 52f)
        withPaint { it.color = BLACK.alpha(0.52f); it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 42f); c.drawRRect(rrect(m, vp + 22f, cw, ch, 52f), it) }
        withPaint { it.shader = lin(m, vp, m + cw, vp + ch, intArrayOf(0xFF171A24.toInt().alpha(0.76f), 0xFF0C0D12.toInt().alpha(0.86f))); c.drawRRect(card, it) }
        c.save(); c.clipRRect(card, true); withPaint { it.shader = lin(m, vp, m, vp + ch * 0.42f, intArrayOf(WHITE.alpha(0.16f), 0)); c.drawRect(rect(m, vp, cw, ch * 0.42f), it) }; c.restore()
        c.strokeRRect(card, 2.2f, shader = lin(m, vp, m + cw, vp + ch, intArrayOf(WHITE.alpha(0.46f), WHITE.alpha(0.10f), STARLIGHT_GOLD.alpha(0.38f)), floatArrayOf(0f, 0.48f, 1f)))
        val ix = m + 64f; val iw = cw - 128f; val hy = vp + 64f
        drawTrackBanner(c, req.track, pal, ix, hy, iw, 120f, 24f, 38f, 25f, 0xFFFAFBFD.toInt(), 0xFFD5D7E4.toInt().alpha(0.86f), 30f, 16f, 70f)
        c.hairline(ix, hy + 162f, ix + iw, hy + 162f, WHITE.alpha(0.15f))
        val quoteTop = hy + 206f; val quoteBot = vp + ch - 134f
        drawLyricStack(c, lines, req, ix, quoteTop, iw, quoteBot, sized(lines.size, 76f, 64f, 52f), WHITE, 28f, lerpArgb(0xFFF6D5A8.toInt(), pal.accent, 0.32f).alpha(0.92f), 1.18f, -1.2f, verticalCenter = true)
        drawColophon(c, ix, vp + ch - 88f, iw, 40f, STARLIGHT_GOLD, "SITARA v5.0 · LIQUID GLASS", 22f, WHITE.alpha(0.76f))
    }

    private fun drawVinylPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        val full = rect(0f, 0f, w, h); withPaint { it.shader = lin(0f, 0f, w, h, intArrayOf(0xFF121116.toInt(), 0xFF090A0D.toInt(), 0xFF151218.toInt()), floatArrayOf(0f, 0.55f, 1f)); c.drawRect(full, it) }
        withPaint { it.shader = rad(w * 0.56f, h * 0.30f, w * 0.68f, intArrayOf(pal.primary.alpha(0.42f), pal.accent.alpha(0.18f), 0), floatArrayOf(0f, 0.52f, 1f)); c.drawRect(full, it) }
        drawGrain(c, w, h, WHITE.alpha(0.028f))
        val sz = 360f; val sx = 114f; val sy = if (h > 1500f) 144f else 92f; val vx = sx + sz + 88f; val vy = sy + sz * 0.50f; val vr = sz * 0.48f
        c.fillCircle(vx + 8f, vy + 14f, vr, BLACK.alpha(0.72f), blur = 28f); c.fillCircle(vx, vy, vr, shader = rad(vx, vy, vr, intArrayOf(0xFF1E1E24.toInt(), 0xFF0B0B0F.toInt(), 0xFF16161C.toInt(), 0xFF070709.toInt()), floatArrayOf(0f, 0.45f, 0.80f, 1f)))
        c.drawRings(vx, vy, (1..15).map { r -> Triple(vr * (0.40f + r * 0.037f), 1.2f, WHITE.alpha(if (r % 3 == 0) 0.11f else 0.045f)) })
        c.fillCircle(vx, vy, vr * 0.34f, shader = lin(vx - 64f, vy - 64f, vx + 64f, vy + 64f, intArrayOf(pal.primary, pal.accent))); drawStar(c, vx, vy, 44f, STARLIGHT_GOLD); c.fillCircle(vx, vy, 10f, 0xFF090A0D.toInt())
        withPaint { it.color = BLACK.alpha(0.65f); it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 32f); c.drawRRect(rrect(sx + 6f, sy + 18f, sz, sz, 20f), it) }; drawCover(c, sx, sy, sz, 20f, req.track, pal)
        val bx = 96f; val bw = w - 192f; val fy = h - 166f
        drawLyricStack(c, lines, req, bx, sy + sz + 64f, bw, fy - 42f, sized(lines.size, 74f, 62f, 52f), 0xFFFBF8F2.toInt(), 28f, lerpArgb(0xFFF6D5A8.toInt(), pal.accent, 0.30f).alpha(0.90f), 1.18f, -1.0f, verticalCenter = true)
        c.hairline(bx, fy, bx + bw, fy, WHITE.alpha(0.16f)); drawPara(c, "${req.track.title} — ${req.track.artist}", bx, fy + 24f, bw - 140f, 28f, WHITE, FontStyle.BOLD); drawPara(c, "SIDE A · 48 KHZ · SITARA VINYL EDITION", bx, fy + 70f, bw - 140f, 19f, STARLIGHT_GOLD.alpha(0.94f), FontStyle.BOLD, letterSpacing = 2.4f); drawStar(c, bx + bw - 22f, fy + 56f, 44f, STARLIGHT_GOLD)
    }

    private fun drawEditorialPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        withPaint { it.shader = lin(0f, 0f, 0f, h, intArrayOf(lerpArgb(0xFFF6F2EA.toInt(), pal.primary, 0.05f), lerpArgb(0xFFE7DFD0.toInt(), pal.secondary, 0.08f))); c.drawRect(rect(0f, 0f, w, h), it) }
        drawGrain(c, w, h, 0xFF1E1910.toInt().alpha(0.036f))
        val ink = 0xFF141418.toInt(); val acc = darkenForPaper(pal.accent); val pad = 64f; val ix = pad + 44f; val iw = w - ix * 2f; val mastY = pad + 34f; val bandTop = h - pad - 188f
        withPaint { it.mode = PaintMode.STROKE; it.strokeWidth = 2.2f; it.color = ink.alpha(0.85f); c.drawRect(rect(pad, pad, w - pad * 2f, h - pad * 2f), it) }
        drawColophon(c, ix, mastY, iw, 34f, STARLIGHT_GOLD, "SITARA ARCHIVE · EDITORIAL", 21f, ink); c.hairline(pad, mastY + 58f, w - pad, mastY + 58f, ink.alpha(0.25f))
        drawPara(c, "“", ix - 10f, mastY + 66f, 120f, 136f, acc.alpha(0.82f), FontStyle.BOLD, 0.9f)
        drawLyricStack(c, lines, req, ix, mastY + 178f, iw, bandTop - 36f, sized(lines.size, 82f, 68f, 56f), ink, 29f, acc, 1.15f, -1.4f, verticalCenter = true)
        c.hairline(pad, bandTop, w - pad, bandTop, ink.alpha(0.25f)); drawCover(c, ix, bandTop + 34f, 122f, 14f, req.track, pal)
        drawPara(c, req.track.title.uppercase(Locale.US), ix + 150f, bandTop + 42f, iw - 150f, 32f, ink, FontStyle.BOLD, letterSpacing = 0.8f)
        drawPara(c, "${req.track.artist}  /  ${req.track.album}", ix + 150f, bandTop + 92f, iw - 150f, 23f, 0xFF5A5660.toInt()); drawPara(c, "NO. 05 · 32-BIT FLOAT STUDIO PRESS", ix + 150f, bandTop + 130f, iw - 150f, 17f, acc, FontStyle.BOLD, letterSpacing = 2.0f)
    }

    private fun drawNeonMeshPoster(c: Canvas, w: Float, h: Float, req: LyricsPosterRequest, lines: List<String>, pal: PosterPalette) {
        drawMesh(c, w, h, pal, 1.35f); drawGrain(c, w, h, WHITE.alpha(0.032f))
        val cx = w * 0.5f; val pad = 70f; val ix = pad + 56f; val iw = w - ix * 2f; val py = h - pad - 154f; val frame = rrect(pad, pad, w - pad * 2f, h - pad * 2f, 44f)
        c.drawRings(cx, h * 0.44f, listOf(Triple(w * 0.38f, 2f, pal.accent.alpha(0.32f)), Triple(w * 0.50f, 2f, WHITE.alpha(0.12f))))
        c.strokeRRect(frame, 10f, shader = lin(pad, pad, w - pad, h - pad, intArrayOf(pal.accent, pal.secondary, pal.primary)), blur = 18f); c.strokeRRect(frame, 2.2f, shader = lin(pad, pad, w - pad, h - pad, intArrayOf(WHITE, STARLIGHT_GOLD, pal.secondary)))
        drawStar(c, cx, pad + 84f, 54f, STARLIGHT_GOLD); drawPara(c, "SITARA v5.0 · NEON MESH", ix, pad + 126f, iw, 20f, WHITE.alpha(0.82f), FontStyle.BOLD, letterSpacing = 4.0f, alignment = Alignment.CENTER)
        drawLyricStack(c, lines, req, ix, pad + 186f, iw, py - 42f, sized(lines.size, 78f, 64f, 54f), WHITE, 28f, lerpArgb(WHITE, pal.secondary, 0.42f), 1.18f, -0.8f, alignment = Alignment.CENTER, verticalCenter = true)
        val pill = rrect(ix, py, iw, 112f, 28f); withPaint { it.color = 0xFF090A0D.toInt().alpha(0.76f); c.drawRRect(pill, it) }; c.strokeRRect(pill, 1.5f, color = STARLIGHT_GOLD.alpha(0.52f))
        drawTrackBanner(c, req.track, pal, ix + 18f, py + 18f, iw - 38f, 76f, 16f, 28f, 20f, WHITE, 0xFFD0D4E6.toInt().alpha(0.86f), 20f, 4f, 42f)
    }

    private fun drawTasteDnaCard(c: Canvas, w: Float, h: Float, req: TasteDnaCardRequest) {
        val seed = req.stats.topArtists.firstOrNull()?.artwork?.colors?.takeIf { it.isNotEmpty() } ?: listOf(req.accentArgb, 0xFF2DD4BF.toInt(), 0xFF1F2A44.toInt())
        val pal = extractPalette(Artwork(seed)); drawMesh(c, w, h, pal, 1.05f); val pad = 72f; val iw = w - pad * 2f; val ax = w * 0.5f; val ay = if (h > 1500f) 460f else 362f; val ar = 162f
        drawColophon(c, pad, pad, 516f, 38f, STARLIGHT_GOLD, "SITARA v5.0 · SONIC DNA", 24f, WHITE)
        req.rangeLabel.uppercase(Locale.US).let { txt -> val pw = (txt.length * 14f + 52f).coerceIn(136f, 280f); val rr = rrect(w - pad - pw, pad, pw, 46f, 23f); withPaint { it.color = WHITE.alpha(0.12f); c.drawRRect(rr, it) }; c.strokeRRect(rr, 1.5f, WHITE.alpha(0.28f)); drawPara(c, txt, w - pad - pw, pad + 11f, pw, 18f, WHITE, FontStyle.BOLD, letterSpacing = 1.8f, alignment = Alignment.CENTER) }
        c.fillCircle(ax, ay, ar * 1.55f, shader = rad(ax, ay, ar * 1.55f, intArrayOf(pal.accent.alpha(0.45f), pal.secondary.alpha(0.20f), 0), floatArrayOf(0f, 0.55f, 1f)))
        c.drawRings(ax, ay, listOf(0.55f to 0.45f, 0.82f to 0.30f, 1.08f to 0.18f, 1.32f to 0.10f).mapIndexed { i, (m, a) -> Triple(ar * m, if (i == 0) 3.0f else 1.6f, (if (i % 2 == 0) pal.accent else WHITE).alpha(a)) })
        val maxH = req.stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        withPaint { p -> p.mode = PaintMode.STROKE; p.strokeWidth = 5f; p.strokeCap = PaintStrokeCap.ROUND; req.stats.listenedByHour.forEachIndexed { hr, ms -> val f = (ms.toFloat() / maxH).coerceIn(0.08f, 1f); val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0; val r0 = ar * 0.86f; val r1 = r0 + ar * (0.12f + f * 0.44f); p.color = lerpArgb(pal.accent, pal.secondary, hr / 24f).alpha(0.35f + f * 0.65f); c.drawLine(ax + (cos(ang) * r0).toFloat(), ay + (sin(ang) * r0).toFloat(), ax + (cos(ang) * r1).toFloat(), ay + (sin(ang) * r1).toFloat(), p) } }
        drawStar(c, ax, ay, 76f, STARLIGHT_GOLD); val ty = ay + ar + 54f; val kpiY = ty + 144f; val tw = (iw - 44f) / 3f; val podY = kpiY + 166f
        drawPara(c, req.dna.archetype, pad, ty, iw, 62f, WHITE, FontStyle.BOLD, letterSpacing = -1.2f, alignment = Alignment.CENTER); drawPara(c, "${req.dna.chronotype} · Peak ${req.dna.peakHourLabel} · ${req.dna.soundSignature}", pad, ty + 80f, iw, 26f, 0xFFE0E2EE.toInt().alpha(0.88f), alignment = Alignment.CENTER)
        listOf("LISTENING TIME" to formatListening(req.stats.listenedMs), "TOTAL PLAYS" to req.stats.plays.toString(), "DIVERSITY" to "${req.dna.diversityScore}/100").forEachIndexed { i, (lbl, v) -> val tx = pad + i * (tw + 22f); drawGlassTile(c, tx, kpiY, tw, 132f, 24f, pal.accent); drawPara(c, lbl, tx + 24f, kpiY + 24f, tw - 48f, 16f, 0xFFC8CAD8.toInt().alpha(0.82f), FontStyle.BOLD, letterSpacing = 1.6f); drawPara(c, v, tx + 24f, kpiY + 58f, tw - 48f, 38f, WHITE, FontStyle.BOLD) }
        drawGlassTile(c, pad, podY, iw, if (h > 1500f) 420f else 284f, 30f, pal.secondary); drawPara(c, "TOP ARTISTS · LOYALTY ${req.dna.topArtistSharePct}%", pad + 32f, podY + 26f, iw - 64f, 18f, pal.accent.alpha(0.96f), FontStyle.BOLD, letterSpacing = 2.0f)
        val top = req.stats.topArtists.take(if (h > 1500f) 5 else 3)
        if (top.isEmpty()) drawPara(c, "Listen to songs locally to build your zero-cloud Sonic DNA.", pad + 32f, podY + 92f, iw - 64f, 24f, 0xFFD5D7E4.toInt().alpha(0.78f)) else top.forEachIndexed { idx, a -> val rowY = podY + 72f + idx * 66f; c.fillCircle(pad + 54f, rowY + 22f, 18f, a.artwork.colors.firstOrNull() ?: pal.accent); drawPara(c, "${idx + 1}.  ${a.name}", pad + 92f, rowY + 4f, iw - 280f, 28f, WHITE, FontStyle.BOLD); drawPara(c, "${a.plays} plays", pad + iw - 190f, rowY + 8f, 158f, 22f, 0xFFD5D7E4.toInt().alpha(0.84f), alignment = Alignment.RIGHT) }
        drawPara(c, "ZERO-CLOUD · COMPUTED 100% LOCALLY ON SITARA DESKTOP", pad, h - 78f, iw, 18f, WHITE.alpha(0.62f), FontStyle.BOLD, letterSpacing = 2.4f, alignment = Alignment.CENTER)
    }

    private data class PosterPalette(val base: Int, val primary: Int, val secondary: Int, val accent: Int, val tertiary: Int)
    private fun sized(count: Int, le2: Float, eq3: Float, ge4: Float) = when { count <= 2 -> le2; count == 3 -> eq3; else -> ge4 }
    private fun rect(x: Float, y: Float, w: Float, h: Float) = Rect.makeXYWH(x, y, w, h); private fun rrect(x: Float, y: Float, w: Float, h: Float, r: Float) = RRect.makeXYWH(x, y, w, h, r, r)

    private fun extractPalette(artwork: Artwork): PosterPalette {
        val raw = artwork.colors; val ok = OklchPalette.themeFrom(raw, dark = true); val primary = raw.firstOrNull { OklchPalette.chroma(it) >= 0.08f } ?: raw.firstOrNull() ?: 0xFFF5B841.toInt(); val pOk = OklchPalette.srgbToOklch(primary)
        fun shift(i: Int, lo: Float, hi: Float, dh: Float) = raw.getOrNull(i)?.takeIf { OklchPalette.chroma(it) >= 0.08f } ?: OklchPalette.oklchToSrgb(Oklch(pOk.l.coerceIn(lo, hi), pOk.c.coerceAtLeast(0.08f), (pOk.h + dh) % 360f))
        return PosterPalette(0xFF090A0D.toInt(), primary, shift(1, 0.45f, 0.75f, 42f), ok.accent, shift(2, 0.42f, 0.70f, 306f))
    }

    private fun drawTrackBanner(c: Canvas, t: Track, pal: PosterPalette, x: Float, y: Float, maxW: Float, artSz: Float, r: Float, tSz: Float, sSz: Float, tCol: Int, sCol: Int, gap: Float, tDy: Float, sDy: Float) { drawCover(c, x, y, artSz, r, t, pal); val tx = x + artSz + gap; val tw = maxW - artSz - gap; drawPara(c, t.title, tx, y + tDy, tw, tSz, tCol, FontStyle.BOLD, 1.15f); drawPara(c, "${t.artist} · ${t.album}", tx, y + sDy, tw, sSz, sCol) }
    private fun drawColophon(c: Canvas, x: Float, y: Float, maxW: Float, starSz: Float, starCol: Int, text: String, fontSz: Float, textCol: Int) { drawStar(c, x + starSz * 0.55f, y + starSz * 0.52f, starSz, starCol); drawPara(c, text, x + starSz + 16f, y + 4f, maxW - starSz - 16f, fontSz, textCol, FontStyle.BOLD, letterSpacing = 3.2f) }
    private fun drawLyricStack(c: Canvas, lines: List<String>, req: LyricsPosterRequest, x: Float, startY: Float, maxW: Float, maxY: Float, lSz: Float, lCol: Int, tSz: Float, tCol: Int, lh: Float = 1.24f, ls: Float = -0.8f, alignment: Alignment = Alignment.LEFT, verticalCenter: Boolean = false) {
        val availH = (maxY - startY).coerceAtLeast(100f)
        val built = lines.mapIndexed { i, l ->
            val pMain = ParagraphBuilder(ParagraphStyle().apply { this.alignment = alignment; textStyle = TextStyle().apply { color = lCol; fontSize = lSz; fontStyle = FontStyle.BOLD; height = lh; letterSpacing = ls } }, fontCollection).use { b -> b.addText(l); b.build().also { it.layout(maxW.coerceAtLeast(1f)) } }
            val tr = if (req.includeTransliteration) req.transliterations.getOrNull(i) else null
            val pTr = if (!tr.isNullOrBlank()) ParagraphBuilder(ParagraphStyle().apply { this.alignment = alignment; textStyle = TextStyle().apply { color = tCol; fontSize = tSz; fontStyle = FontStyle.ITALIC; height = 1.25f } }, fontCollection).use { b -> b.addText(tr); b.build().also { it.layout(maxW.coerceAtLeast(1f)) } } else null
            Triple(pMain, pTr, pMain.height + (pTr?.let { it.height + 10f } ?: 0f) + 26f)
        }
        val totalH = built.sumOf { it.third.toDouble() }.toFloat()
        var y = if (verticalCenter) startY + ((availH - totalH) * 0.42f).coerceAtLeast(0f) else startY
        built.forEach { (pMain, pTr, _) ->
            if (y < maxY) { pMain.paint(c, x, y); y += pMain.height + 10f; if (pTr != null && y < maxY) { pTr.paint(c, x, y); y += pTr.height + 24f } else y += 16f }
            pMain.close(); pTr?.close()
        }
    }
    private fun drawMesh(c: Canvas, w: Float, h: Float, pal: PosterPalette, boost: Float) { val full = rect(0f, 0f, w, h); DesktopShaders.buildAtmosphericSkiaShader(w, h, 1.15f, 0.42f, true, boost, Color(pal.base), Color(pal.primary), Color(pal.secondary), Color(pal.accent), Color(pal.tertiary))?.let { sk -> withPaint(false) { it.shader = sk; c.drawRect(full, it) }; sk.close(); return }; withPaint(false) { it.color = pal.base; c.drawRect(full, it) }; listOf(Triple(w * 0.20f to h * 0.18f, w * 0.78f, pal.primary.alpha((0.46f * boost).coerceAtMost(0.75f))), Triple(w * 0.84f to h * 0.26f, w * 0.72f, pal.secondary.alpha((0.40f * boost).coerceAtMost(0.70f))), Triple(w * 0.46f to h * 0.88f, w * 0.70f, pal.accent.alpha((0.34f * boost).coerceAtMost(0.64f)))).forEach { (pt, r, col) -> c.fillCircle(pt.first, pt.second, r, shader = rad(pt.first, pt.second, r, intArrayOf(col, col.alpha(0.16f), 0), floatArrayOf(0f, 0.55f, 1f)), aa = false) } }
    private fun drawGrain(c: Canvas, w: Float, h: Float, col: Int) = withPaint(false) { p -> p.color = col; for (i in 0 until 620) { val gx = ((i * 197 + 31) % w.toInt()).toFloat(); val gy = ((i * 419 + 73) % h.toInt()).toFloat(); c.drawRect(rect(gx, gy, 2f, 2f), p) } }
    private fun drawGlassTile(c: Canvas, x: Float, y: Float, w: Float, h: Float, r: Float, accent: Int) = rrect(x, y, w, h, r).let { rr -> withPaint { it.color = 0xFF111318.toInt().alpha(0.74f); c.drawRRect(rr, it) }; c.strokeRRect(rr, 1.8f, shader = lin(x, y, x + w, y + h, intArrayOf(WHITE.alpha(0.36f), WHITE.alpha(0.08f), accent.alpha(0.32f)), floatArrayOf(0f, 0.5f, 1f))) }
    private fun drawCover(c: Canvas, x: Float, y: Float, size: Float, r: Float, track: Track, pal: PosterPalette) = drawCover(c, x, y, size, r, track.artwork, pal, track.id)
    private fun drawCover(c: Canvas, x: Float, y: Float, size: Float, r: Float, artwork: Artwork, pal: PosterPalette, coverSeed: String? = null) {
        val rr = rrect(x, y, size, size, r); val box = rect(x, y, size, size); val c1 = artwork.colors.getOrElse(0) { pal.primary }; val c3 = artwork.colors.getOrElse(2) { pal.secondary }; val sec = artwork.colors.getOrElse(1) { STARLIGHT_GOLD }
        val style = editorialStyleIndex(artwork, coverSeed)
        c.save(); c.clipRRect(rr, true); withPaint { it.shader = lin(x, y, x + size, y + size, intArrayOf(c3, c1, 0xFF090A0D.toInt())); c.drawRect(box, it) }
        when (style) {
            0 -> { c.fillCircle(x + size * 0.68f, y + size * 0.30f, size * 0.56f, shader = rad(x + size * 0.68f, y + size * 0.30f, size * 0.56f, intArrayOf(sec.alpha(0.40f), 0))); drawStar(c, x + size * 0.50f, y + size * 0.50f, size * 0.30f, STARLIGHT_GOLD) }
            1 -> { withPaint { it.color = WHITE.alpha(0.10f); c.drawRect(rect(x + size * 0.08f, y + size * 0.08f, size * 0.52f, size * 0.84f), it) }; val vc = x + size * 0.66f; val vy = y + size * 0.50f; val vr = size * 0.36f; c.fillCircle(vc, vy, vr, 0xFF0B0C10.toInt()); c.drawRings(vc, vy, listOf(Triple(vr * 0.66f, 1.5f, WHITE.alpha(0.14f)))); c.fillCircle(vc, vy, vr * 0.34f, sec); c.fillCircle(vc, vy, vr * 0.09f, 0xFF090A0D.toInt()) }
            2 -> { c.fillCircle(x + size * 0.34f, y + size * 0.36f, size * 0.28f, sec); withPaint { it.color = 0xFF090A0D.toInt(); PathBuilder().use { b -> b.moveTo(x, y + size * 0.66f); b.lineTo(x + size, y + size * 0.38f); b.lineTo(x + size, y + size); b.lineTo(x, y + size); b.close(); b.detach().use { p -> c.drawPath(p, it) } } } }
            3, 4, 5 -> { c.fillCircle(x + size * 0.50f, y + size * 0.52f, size * 0.30f, sec.alpha(0.82f)); withPaint { it.color = 0xFF090A0D.toInt().alpha(0.88f); c.drawRect(rect(x, y + size * 0.56f, size, size * 0.44f), it) } }
            6, 8, 11 -> { withPaint { it.color = sec; c.drawRect(rect(x + size * 0.14f, y + size * 0.48f, size * 0.34f, size * 0.36f), it) }; c.fillCircle(x + size * 0.72f, y + size * 0.27f, size * 0.10f, WHITE.alpha(0.88f)) }
            else -> { c.drawRings(x + size * 0.46f, y + size * 0.54f, listOf(Triple(size * 0.18f, 2.2f, WHITE.alpha(0.28f)), Triple(size * 0.30f, 3.0f, sec))); c.fillCircle(x + size * 0.76f, y + size * 0.26f, size * 0.07f, sec) }
        }
        c.restore(); c.strokeRRect(rr, 1.4f, color = WHITE.alpha(0.24f))
    }

    private fun grad(colors: IntArray, pos: FloatArray? = null) = Gradient(Gradient.Colors(colors.map(::Color4f).toTypedArray(), pos, FilterTileMode.CLAMP, null), Gradient.Interpolation())
    private fun lin(x0: Float, y0: Float, x1: Float, y1: Float, c: IntArray, p: FloatArray? = null) = Shader.makeLinearGradient(x0, y0, x1, y1, grad(c, p))
    private fun rad(x: Float, y: Float, r: Float, c: IntArray, p: FloatArray? = null) = Shader.makeRadialGradient(x, y, r, grad(c, p))
    private inline fun withPaint(aa: Boolean = true, block: (Paint) -> Unit) = Paint().use { it.isAntiAlias = aa; block(it) }
    private fun Canvas.fillCircle(cx: Float, cy: Float, r: Float, color: Int? = null, shader: Shader? = null, blur: Float = 0f, aa: Boolean = true) = withPaint(aa) { if (color != null) it.color = color; if (shader != null) it.shader = shader; if (blur > 0f) it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur); drawCircle(cx, cy, r, it) }
    private fun Canvas.drawRings(cx: Float, cy: Float, rings: List<Triple<Float, Float, Int>>) = withPaint { p -> p.mode = PaintMode.STROKE; rings.forEach { (r, sw, col) -> p.strokeWidth = sw; p.color = col; drawCircle(cx, cy, r, p) } }
    private fun Canvas.strokeRRect(rr: RRect, w: Float, color: Int? = null, shader: Shader? = null, blur: Float = 0f) = withPaint { it.mode = PaintMode.STROKE; it.strokeWidth = w; if (color != null) it.color = color; if (shader != null) it.shader = shader; if (blur > 0f) it.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, blur); drawRRect(rr, it) }
    private fun Canvas.hairline(x0: Float, y0: Float, x1: Float, y1: Float, color: Int) = withPaint(false) { it.color = color; it.strokeWidth = 1.5f; drawLine(x0, y0, x1, y1, it) }
    private fun mapStar(v: Float, o: Float, sz: Float) = o + ((v - 22f) / 64f) * sz
    private fun drawStar(c: Canvas, cx: Float, cy: Float, sz: Float, col: Int) {
        val ox = cx - sz / 2f; val oy = cy - sz / 2f
        withPaint { p ->
            if (col == STARLIGHT_GOLD) p.shader = lin(ox, oy, ox + sz, oy + sz, intArrayOf(STARLIGHT_CREAM, STARLIGHT_GOLD, STARLIGHT_BRONZE), floatArrayOf(0f, 0.55f, 1f)) else p.color = col
            SITARA_STAR_RAYS.forEach { pts -> PathBuilder().use { b -> b.moveTo(mapStar(pts[0], ox, sz), mapStar(pts[1], oy, sz)); for (i in 2 until pts.size step 2) b.lineTo(mapStar(pts[i], ox, sz), mapStar(pts[i + 1], oy, sz)); b.lineTo(mapStar(pts[0], ox, sz), mapStar(pts[1], oy, sz)); b.detach().use { c.drawPath(it, p) } } }
        }
    }
    private fun drawPara(c: Canvas, text: String, x: Float, y: Float, maxW: Float, fontSize: Float, color: Int, fontStyle: FontStyle = FontStyle.NORMAL, lineHeight: Float = 1.2f, letterSpacing: Float = 0f, alignment: Alignment = Alignment.LEFT) = ParagraphBuilder(ParagraphStyle().apply { this.alignment = alignment; textStyle = TextStyle().apply { this.color = color; this.fontSize = fontSize; this.fontStyle = fontStyle; this.height = lineHeight; this.letterSpacing = letterSpacing } }, fontCollection).use { b -> b.addText(text); b.build().also { it.layout(maxW.coerceAtLeast(1f)) } }.use { it.paint(c, x, y); it.height }
    private fun Int.alpha(a: Float) = ((a.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255) shl 24) or (this and 0x00FFFFFF)
    private fun chArgb(a: Int, b: Int, t: Float, s: Int) = (((a ushr s) and 0xFF) + (((b ushr s) and 0xFF) - ((a ushr s) and 0xFF)) * t).toInt().coerceIn(0, 255)
    private fun lerpArgb(a: Int, b: Int, fraction: Float) = fraction.coerceIn(0f, 1f).let { t -> (chArgb(a, b, t, 24) shl 24) or (chArgb(a, b, t, 16) shl 16) or (chArgb(a, b, t, 8) shl 8) or chArgb(a, b, t, 0) }
    private fun darkenForPaper(argb: Int) = OklchPalette.toHsl(argb).let { (h, s, l) -> OklchPalette.fromHsl(h, s.coerceIn(0.45f, 0.85f), min(l, 0.34f)) }
}
