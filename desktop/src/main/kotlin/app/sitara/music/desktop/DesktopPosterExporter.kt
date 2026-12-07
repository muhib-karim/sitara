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
import org.jetbrains.skia.paragraph.Paragraph
import org.jetbrains.skia.paragraph.ParagraphBuilder
import org.jetbrains.skia.paragraph.ParagraphStyle
import org.jetbrains.skia.paragraph.TextStyle

/** Output aspect ratios for high-DPI Sitara Desktop exports. */
enum class PosterAspect(val label: String, val width: Int, val height: Int) {
    PORTRAIT_4_5("4:5", 1080, 1350),
    STORY_9_16("9:16", 1080, 1920),
}

/** Four signature visual themes for Sitara Desktop Lyrics Poster exports. */
enum class LyricsPosterStyle(val label: String, val tagline: String) {
    LIQUID_GLASS("Liquid Glass", "Frosted refractive card over aurora"),
    VINYL("Vinyl", "Spun studio LP sleeve with grooves"),
    EDITORIAL("Editorial Poster", "Swiss gallery archival typography"),
    NEON_MESH("Neon Mesh", "Chromatic aurora with luminous glow"),
}

/** Deterministic render spec for a high-DPI lyrics poster PNG. */
data class LyricsPosterRequest(
    val track: Track,
    val lines: List<String>,
    val transliterations: List<String?> = emptyList(),
    val style: LyricsPosterStyle = LyricsPosterStyle.LIQUID_GLASS,
    val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5,
    val includeTransliteration: Boolean = true,
)

/** Deterministic render spec for a zero-cloud Sonic DNA / Taste Aura replay PNG card. */
data class TasteDnaCardRequest(
    val dna: SonicDna,
    val stats: ListeningStats,
    val rangeLabel: String,
    val accentArgb: Int = 0xFFFA2D48.toInt(),
    val aspect: PosterAspect = PosterAspect.PORTRAIT_4_5,
)

/**
 * Pure-Skia deterministic high-DPI PNG exporter for Sitara Desktop.
 *
 * Uses [Surface.makeRasterN32Premul] directly so rendering works with zero UI-thread coupling,
 * in headless CI/Colab pipelines, and inside JUnit tests, while supporting multi-script Unicode
 * shaping (English, Bengali, Devanagari, Arabic, CJK) via Skia's [FontCollection].
 */
object DesktopPosterExporter {
    private val fontCollection: FontCollection by lazy {
        FontCollection().apply {
            setDefaultFontManager(FontMgr.default)
        }
    }

    /** Renders a crisp `1080×1350` (`4:5`) or `1080×1920` (`9:16`) Lyrics Poster PNG byte array. */
    fun renderLyricsPosterPng(request: LyricsPosterRequest): ByteArray {
        val image = renderLyricsPosterImage(request)
        try {
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Skia failed to encode lyrics poster PNG")
            return data.use { it.bytes }
        } finally {
            image.close()
        }
    }

    /** Renders a Compose [ImageBitmap] preview of [request] for live modal previews. */
    fun renderLyricsPosterPreview(request: LyricsPosterRequest): ImageBitmap {
        val image = renderLyricsPosterImage(request)
        return try {
            image.toComposeImageBitmap()
        } finally {
            image.close()
        }
    }

    /** Renders a crisp Zero-Cloud Taste DNA / Sonic Aura Replay Card PNG byte array. */
    fun renderTasteDnaPng(request: TasteDnaCardRequest): ByteArray {
        val image = renderTasteDnaImage(request)
        try {
            val data = image.encodeToData(EncodedImageFormat.PNG)
                ?: error("Skia failed to encode Taste DNA PNG")
            return data.use { it.bytes }
        } finally {
            image.close()
        }
    }

    /** Renders a Compose [ImageBitmap] preview of [request]. */
    fun renderTasteDnaPreview(request: TasteDnaCardRequest): ImageBitmap {
        val image = renderTasteDnaImage(request)
        return try {
            image.toComposeImageBitmap()
        } finally {
            image.close()
        }
    }

    /** Saves encoded PNG bytes into `~/Pictures/Sitara/<sanitized-name>.png` (or [targetDir]). */
    fun savePng(
        pngBytes: ByteArray,
        prefix: String,
        targetDir: Path = defaultExportDir(),
    ): Path {
        Files.createDirectories(targetDir)
        val safePrefix = prefix
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
            .ifBlank { "sitara-export" }
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.US)
            .withZone(ZoneId.systemDefault())
            .format(Instant.now())
        val out = targetDir.resolve("sitara-$safePrefix-$stamp.png")
        Files.write(out, pngBytes)
        return out
    }

    /** Default user Pictures export directory (`~/Pictures/Sitara`). */
    fun defaultExportDir(userHome: String = System.getProperty("user.home").orEmpty()): Path =
        Paths.get(userHome, "Pictures", "Sitara")

    private fun renderLyricsPosterImage(request: LyricsPosterRequest): Image {
        val w = request.aspect.width
        val h = request.aspect.height
        val surface = Surface.makeRasterN32Premul(w, h)
        try {
            val canvas = surface.canvas
            val palette = extractPalette(request.track.artwork)
            val safeLines = request.lines.filter { it.isNotBlank() }.take(4).ifEmpty {
                listOf("Sitara, light the dark")
            }
            when (request.style) {
                LyricsPosterStyle.LIQUID_GLASS -> drawLiquidGlassPoster(canvas, w.toFloat(), h.toFloat(), request, safeLines, palette)
                LyricsPosterStyle.VINYL -> drawVinylPoster(canvas, w.toFloat(), h.toFloat(), request, safeLines, palette)
                LyricsPosterStyle.EDITORIAL -> drawEditorialPoster(canvas, w.toFloat(), h.toFloat(), request, safeLines, palette)
                LyricsPosterStyle.NEON_MESH -> drawNeonMeshPoster(canvas, w.toFloat(), h.toFloat(), request, safeLines, palette)
            }
            return surface.makeImageSnapshot()
        } finally {
            surface.close()
        }
    }

    private fun renderTasteDnaImage(request: TasteDnaCardRequest): Image {
        val w = request.aspect.width
        val h = request.aspect.height
        val surface = Surface.makeRasterN32Premul(w, h)
        try {
            val canvas = surface.canvas
            drawTasteDnaCard(canvas, w.toFloat(), h.toFloat(), request)
            return surface.makeImageSnapshot()
        } finally {
            surface.close()
        }
    }

    // -------------------------------------------------------------------------
    // Style 1: Liquid Glass Poster
    // -------------------------------------------------------------------------

    private fun drawLiquidGlassPoster(
        canvas: Canvas,
        w: Float,
        h: Float,
        request: LyricsPosterRequest,
        lines: List<String>,
        palette: PosterPalette,
    ) {
        drawAtmosphericMeshBackdrop(canvas, w, h, palette, dark = true, neonBoost = 1.0f)

        val margin = 84f
        val topPad = if (h > 1500f) 170f else 108f
        val bottomPad = if (h > 1500f) 170f else 108f
        val cardW = w - margin * 2f
        val cardH = h - topPad - bottomPad
        val cardRect = RRect.makeXYWH(margin, topPad, cardW, cardH, 52f, 52f)

        // Deep ambient contact shadow under the glass plate.
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = argbWithAlpha(0xFF000000.toInt(), 0.50f)
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 42f)
            canvas.drawRRect(RRect.makeXYWH(margin, topPad + 22f, cardW, cardH, 52f, 52f), p)
        }

        // Translucent frosted glass body.
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeLinearGradient(
                x0 = margin,
                y0 = topPad,
                x1 = margin + cardW,
                y1 = topPad + cardH,
                gradient = skiaGradient(
                    intArrayOf(
                        argbWithAlpha(0xFF1A1B26.toInt(), 0.72f),
                        argbWithAlpha(0xFF0E1019.toInt(), 0.80f),
                    ),
                ),
            )
            canvas.drawRRect(cardRect, p)
        }

        // Top specular glass sheen wash.
        canvas.save()
        canvas.clipRRect(cardRect, true)
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeLinearGradient(
                x0 = margin,
                y0 = topPad,
                x1 = margin,
                y1 = topPad + cardH * 0.42f,
                gradient = skiaGradient(
                    intArrayOf(
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.16f),
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.0f),
                    ),
                ),
            )
            canvas.drawRect(Rect.makeXYWH(margin, topPad, cardW, cardH * 0.42f), p)
        }
        canvas.restore()

        // Directional Fresnel specular rim.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 2.4f
            p.shader = Shader.makeLinearGradient(
                x0 = margin,
                y0 = topPad,
                x1 = margin + cardW,
                y1 = topPad + cardH,
                gradient = skiaGradient(
                    intArrayOf(
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.48f),
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.10f),
                        argbWithAlpha(palette.accent, 0.42f),
                    ),
                    floatArrayOf(0f, 0.48f, 1f),
                ),
            )
            canvas.drawRRect(cardRect, p)
        }

        val innerX = margin + 68f
        val innerW = cardW - 136f

        // Header: rounded artwork tile + track title & artist.
        val artSize = 112f
        val headerY = topPad + 68f
        drawProceduralCover(canvas, innerX, headerY, artSize, 24f, request.track.artwork, palette)
        drawParagraph(
            canvas = canvas,
            text = request.track.title,
            x = innerX + artSize + 30f,
            y = headerY + 14f,
            maxWidth = innerW - artSize - 30f,
            fontSize = 36f,
            color = 0xFFFAFBFD.toInt(),
            fontStyle = FontStyle.BOLD,
            lineHeight = 1.15f,
        )
        drawParagraph(
            canvas = canvas,
            text = "${request.track.artist} · ${request.track.album}",
            x = innerX + artSize + 30f,
            y = headerY + 66f,
            maxWidth = innerW - artSize - 30f,
            fontSize = 24f,
            color = argbWithAlpha(0xFFD5D7E4.toInt(), 0.85f),
            fontStyle = FontStyle.NORMAL,
            lineHeight = 1.2f,
        )

        // Hairline divider.
        val divY = headerY + artSize + 44f
        Paint().use { p ->
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.14f)
            p.strokeWidth = 1.5f
            canvas.drawLine(innerX, divY, innerX + innerW, divY, p)
        }

        // Editorial lyric lines with optional warm transliteration subtitles.
        val lyricSize = when {
            lines.size <= 2 -> 56f
            lines.size == 3 -> 48f
            else -> 42f
        }
        val translitColor = lerpArgb(0xFFFFCF9E.toInt(), palette.accent, 0.35f)
        var cursorY = divY + 60f
        val maxBodyY = topPad + cardH - 136f
        lines.forEachIndexed { idx, line ->
            if (cursorY >= maxBodyY) return@forEachIndexed
            val drawnH = drawParagraph(
                canvas = canvas,
                text = line,
                x = innerX,
                y = cursorY,
                maxWidth = innerW,
                fontSize = lyricSize,
                color = 0xFFFFFFFF.toInt(),
                fontStyle = FontStyle.BOLD,
                lineHeight = 1.24f,
                letterSpacing = -0.8f,
            )
            cursorY += drawnH + 14f
            val translit = if (request.includeTransliteration) request.transliterations.getOrNull(idx) else null
            if (!translit.isNullOrBlank() && cursorY < maxBodyY) {
                val trH = drawParagraph(
                    canvas = canvas,
                    text = translit,
                    x = innerX,
                    y = cursorY,
                    maxWidth = innerW,
                    fontSize = 26f,
                    color = argbWithAlpha(translitColor, 0.92f),
                    fontStyle = FontStyle.ITALIC,
                    lineHeight = 1.28f,
                )
                cursorY += trH + 28f
            } else {
                cursorY += 22f
            }
        }

        // Footer Sitara brand colophon.
        val footerY = topPad + cardH - 86f
        drawSitaraStar(canvas, innerX + 20f, footerY + 18f, 36f, palette.accent)
        drawParagraph(
            canvas = canvas,
            text = "SITARA · LIQUID GLASS",
            x = innerX + 52f,
            y = footerY + 4f,
            maxWidth = innerW - 52f,
            fontSize = 22f,
            color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.72f),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 3.2f,
        )
    }

    // -------------------------------------------------------------------------
    // Style 2: Vinyl Studio Poster
    // -------------------------------------------------------------------------

    private fun drawVinylPoster(
        canvas: Canvas,
        w: Float,
        h: Float,
        request: LyricsPosterRequest,
        lines: List<String>,
        palette: PosterPalette,
    ) {
        // Warm obsidian turntable studio gradient.
        Paint().use { p ->
            p.shader = Shader.makeLinearGradient(
                0f,
                0f,
                w,
                h,
                skiaGradient(
                    intArrayOf(0xFF131116.toInt(), 0xFF0A090D.toInt(), 0xFF161018.toInt()),
                    floatArrayOf(0f, 0.55f, 1f),
                ),
            )
            canvas.drawRect(Rect.makeXYWH(0f, 0f, w, h), p)
        }

        // Soft warm accent spotlight behind the LP.
        Paint().use { p ->
            p.shader = Shader.makeRadialGradient(
                x = w * 0.56f,
                y = h * 0.30f,
                radius = w * 0.62f,
                gradient = skiaGradient(
                    intArrayOf(
                        argbWithAlpha(palette.primary, 0.42f),
                        argbWithAlpha(palette.accent, 0.14f),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 0.50f, 1f),
                ),
            )
            canvas.drawRect(Rect.makeXYWH(0f, 0f, w, h), p)
        }

        val sleeveSize = 370f
        val sleeveX = 128f
        val sleeveY = if (h > 1500f) 196f else 112f
        val vinylCenterX = sleeveX + sleeveSize + 92f
        val vinylCenterY = sleeveY + sleeveSize * 0.50f
        val vinylRadius = sleeveSize * 0.48f

        // Vinyl LP outer shadow.
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = argbWithAlpha(0xFF000000.toInt(), 0.72f)
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 28f)
            canvas.drawCircle(vinylCenterX + 8f, vinylCenterY + 14f, vinylRadius, p)
        }

        // Vinyl LP dark satin disc.
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeRadialGradient(
                x = vinylCenterX,
                y = vinylCenterY,
                radius = vinylRadius,
                gradient = skiaGradient(
                    intArrayOf(0xFF1E1E24.toInt(), 0xFF0B0B0F.toInt(), 0xFF16161C.toInt(), 0xFF070709.toInt()),
                    floatArrayOf(0f, 0.45f, 0.80f, 1f),
                ),
            )
            canvas.drawCircle(vinylCenterX, vinylCenterY, vinylRadius, p)
        }

        // Concentric analog vinyl micro-grooves.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 1.2f
            for (r in 1..15) {
                val grooveR = vinylRadius * (0.40f + r * 0.037f)
                p.color = argbWithAlpha(0xFFFFFFFF.toInt(), if (r % 3 == 0) 0.11f else 0.045f)
                canvas.drawCircle(vinylCenterX, vinylCenterY, grooveR, p)
            }
        }

        // Diagonal specular vinyl sheen reflection.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 28f
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.055f)
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 18f)
            canvas.drawLine(
                vinylCenterX - vinylRadius * 0.65f,
                vinylCenterY - vinylRadius * 0.65f,
                vinylCenterX + vinylRadius * 0.65f,
                vinylCenterY + vinylRadius * 0.65f,
                p,
            )
        }

        // Center colored LP label + spindle hole.
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeLinearGradient(
                vinylCenterX - 64f,
                vinylCenterY - 64f,
                vinylCenterX + 64f,
                vinylCenterY + 64f,
                skiaGradient(intArrayOf(palette.primary, palette.accent)),
            )
            canvas.drawCircle(vinylCenterX, vinylCenterY, vinylRadius * 0.34f, p)
        }
        drawSitaraStar(canvas, vinylCenterX, vinylCenterY, 44f, 0xFFFFFFFF.toInt())
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = 0xFF0A090D.toInt()
            canvas.drawCircle(vinylCenterX, vinylCenterY, 10f, p)
        }

        // Square tactile album sleeve resting over left edge of the vinyl.
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = argbWithAlpha(0xFF000000.toInt(), 0.65f)
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 32f)
            canvas.drawRRect(RRect.makeXYWH(sleeveX + 6f, sleeveY + 18f, sleeveSize, sleeveSize, 22f, 22f), p)
        }
        drawProceduralCover(canvas, sleeveX, sleeveY, sleeveSize, 22f, request.track.artwork, palette)

        // Lyric block below the LP sleeve.
        val bodyX = 112f
        val bodyW = w - 224f
        var cursorY = sleeveY + sleeveSize + 84f
        val lyricSize = when {
            lines.size <= 2 -> 56f
            lines.size == 3 -> 48f
            else -> 42f
        }
        val translitColor = lerpArgb(0xFFF6D5A8.toInt(), palette.accent, 0.30f)

        lines.forEachIndexed { idx, line ->
            val drawnH = drawParagraph(
                canvas = canvas,
                text = line,
                x = bodyX,
                y = cursorY,
                maxWidth = bodyW,
                fontSize = lyricSize,
                color = 0xFFFBF8F2.toInt(),
                fontStyle = FontStyle.BOLD,
                lineHeight = 1.25f,
                letterSpacing = -0.6f,
            )
            cursorY += drawnH + 12f
            val translit = if (request.includeTransliteration) request.transliterations.getOrNull(idx) else null
            if (!translit.isNullOrBlank()) {
                val trH = drawParagraph(
                    canvas = canvas,
                    text = translit,
                    x = bodyX,
                    y = cursorY,
                    maxWidth = bodyW,
                    fontSize = 25f,
                    color = argbWithAlpha(translitColor, 0.88f),
                    fontStyle = FontStyle.ITALIC,
                    lineHeight = 1.28f,
                )
                cursorY += trH + 26f
            } else {
                cursorY += 20f
            }
        }

        // Footer record metadata strip.
        val footerTop = h - 178f
        Paint().use { p ->
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.16f)
            p.strokeWidth = 1.5f
            canvas.drawLine(bodyX, footerTop, bodyX + bodyW, footerTop, p)
        }
        drawParagraph(
            canvas = canvas,
            text = "${request.track.title} — ${request.track.artist}",
            x = bodyX,
            y = footerTop + 26f,
            maxWidth = bodyW - 180f,
            fontSize = 28f,
            color = 0xFFFFFFFF.toInt(),
            fontStyle = FontStyle.BOLD,
        )
        drawParagraph(
            canvas = canvas,
            text = "SIDE A · 48 KHZ · SITARA VINYL EDITION",
            x = bodyX,
            y = footerTop + 72f,
            maxWidth = bodyW,
            fontSize = 19f,
            color = argbWithAlpha(palette.accent, 0.92f),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 2.6f,
        )
    }

    // -------------------------------------------------------------------------
    // Style 3: Editorial Swiss Gallery Poster
    // -------------------------------------------------------------------------

    private fun drawEditorialPoster(
        canvas: Canvas,
        w: Float,
        h: Float,
        request: LyricsPosterRequest,
        lines: List<String>,
        palette: PosterPalette,
    ) {
        // Archival warm stone gallery stock with subtle artwork tint.
        val stockTop = lerpArgb(0xFFF6F2EA.toInt(), palette.primary, 0.08f)
        val stockBottom = lerpArgb(0xFFEBE4D7.toInt(), palette.secondary, 0.10f)
        Paint().use { p ->
            p.shader = Shader.makeLinearGradient(0f, 0f, 0f, h, skiaGradient(intArrayOf(stockTop, stockBottom)))
            canvas.drawRect(Rect.makeXYWH(0f, 0f, w, h), p)
        }

        val ink = 0xFF141318.toInt()
        val mutedInk = 0xFF5A5660.toInt()
        val accentInk = darkenForPaper(palette.accent)
        val framePad = 68f
        val innerX = framePad + 48f
        val innerW = w - (framePad + 48f) * 2f

        // Crisp architectural museum frame.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 2.2f
            p.color = argbWithAlpha(ink, 0.85f)
            canvas.drawRect(Rect.makeXYWH(framePad, framePad, w - framePad * 2f, h - framePad * 2f), p)
        }

        // Masthead row.
        val mastY = framePad + 36f
        drawSitaraStar(canvas, innerX + 18f, mastY + 18f, 32f, accentInk)
        drawParagraph(
            canvas = canvas,
            text = "SITARA ARCHIVE · EDITORIAL",
            x = innerX + 48f,
            y = mastY + 5f,
            maxWidth = innerW - 48f,
            fontSize = 21f,
            color = ink,
            fontStyle = FontStyle.BOLD,
            letterSpacing = 3.2f,
        )
        Paint().use { p ->
            p.color = argbWithAlpha(ink, 0.25f)
            p.strokeWidth = 1.5f
            canvas.drawLine(framePad, mastY + 56f, w - framePad, mastY + 56f, p)
        }

        // Oversized editorial quote glyph.
        drawParagraph(
            canvas = canvas,
            text = "“",
            x = innerX - 10f,
            y = mastY + 76f,
            maxWidth = 120f,
            fontSize = 132f,
            color = argbWithAlpha(accentInk, 0.88f),
            fontStyle = FontStyle.BOLD,
            lineHeight = 0.9f,
        )

        // Bold high-contrast lyrics stack.
        var cursorY = mastY + 196f
        val lyricSize = when {
            lines.size <= 2 -> 64f
            lines.size == 3 -> 54f
            else -> 46f
        }
        lines.forEachIndexed { idx, line ->
            val drawnH = drawParagraph(
                canvas = canvas,
                text = line,
                x = innerX,
                y = cursorY,
                maxWidth = innerW,
                fontSize = lyricSize,
                color = ink,
                fontStyle = FontStyle.BOLD,
                lineHeight = 1.18f,
                letterSpacing = -1.2f,
            )
            cursorY += drawnH + 14f
            val translit = if (request.includeTransliteration) request.transliterations.getOrNull(idx) else null
            if (!translit.isNullOrBlank()) {
                val trH = drawParagraph(
                    canvas = canvas,
                    text = translit,
                    x = innerX,
                    y = cursorY,
                    maxWidth = innerW,
                    fontSize = 27f,
                    color = accentInk,
                    fontStyle = FontStyle.ITALIC,
                    lineHeight = 1.28f,
                )
                cursorY += trH + 30f
            } else {
                cursorY += 24f
            }
        }

        // Bottom Swiss metadata band with color plate & album art.
        val bandTop = h - framePad - 188f
        Paint().use { p ->
            p.color = argbWithAlpha(ink, 0.25f)
            p.strokeWidth = 1.5f
            canvas.drawLine(framePad, bandTop, w - framePad, bandTop, p)
        }
        drawProceduralCover(canvas, innerX, bandTop + 34f, 118f, 14f, request.track.artwork, palette)
        drawParagraph(
            canvas = canvas,
            text = request.track.title.uppercase(Locale.US),
            x = innerX + 148f,
            y = bandTop + 42f,
            maxWidth = innerW - 148f,
            fontSize = 32f,
            color = ink,
            fontStyle = FontStyle.BOLD,
            letterSpacing = 0.8f,
        )
        drawParagraph(
            canvas = canvas,
            text = "${request.track.artist}  /  ${request.track.album}",
            x = innerX + 148f,
            y = bandTop + 92f,
            maxWidth = innerW - 148f,
            fontSize = 23f,
            color = mutedInk,
            fontStyle = FontStyle.NORMAL,
        )
        drawParagraph(
            canvas = canvas,
            text = "NO. 03 · 32-BIT FLOAT STUDIO PRESS",
            x = innerX + 148f,
            y = bandTop + 130f,
            maxWidth = innerW - 148f,
            fontSize = 17f,
            color = accentInk,
            fontStyle = FontStyle.BOLD,
            letterSpacing = 2.0f,
        )
    }

    // -------------------------------------------------------------------------
    // Style 4: Neon Mesh Poster
    // -------------------------------------------------------------------------

    private fun drawNeonMeshPoster(
        canvas: Canvas,
        w: Float,
        h: Float,
        request: LyricsPosterRequest,
        lines: List<String>,
        palette: PosterPalette,
    ) {
        // Deep cyber midnight void + hyper-saturated neon aurora pools.
        drawAtmosphericMeshBackdrop(canvas, w, h, palette, dark = true, neonBoost = 1.42f)

        // Luminous orbital rings behind the neon stage.
        val cx = w * 0.5f
        val cy = h * 0.44f
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 2f
            p.color = argbWithAlpha(palette.accent, 0.30f)
            canvas.drawCircle(cx, cy, w * 0.38f, p)
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.12f)
            canvas.drawCircle(cx, cy, w * 0.50f, p)
        }

        val pad = 74f
        val frameRect = RRect.makeXYWH(pad, pad, w - pad * 2f, h - pad * 2f, 44f, 44f)

        // Outer neon bloom border.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 10f
            p.maskFilter = MaskFilter.makeBlur(FilterBlurMode.NORMAL, 18f)
            p.shader = Shader.makeLinearGradient(
                pad,
                pad,
                w - pad,
                h - pad,
                skiaGradient(intArrayOf(palette.accent, palette.secondary, palette.primary)),
            )
            canvas.drawRRect(frameRect, p)
        }
        // Crisp inner neon filament.
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 2.5f
            p.shader = Shader.makeLinearGradient(
                pad,
                pad,
                w - pad,
                h - pad,
                skiaGradient(intArrayOf(0xFFFFFFFF.toInt(), palette.accent, palette.secondary)),
            )
            canvas.drawRRect(frameRect, p)
        }

        val innerX = pad + 64f
        val innerW = w - innerX * 2f

        // Centered Star & Orbit header badge.
        drawSitaraStar(canvas, cx, pad + 92f, 52f, palette.accent)
        drawParagraph(
            canvas = canvas,
            text = "SITARA · NEON MESH",
            x = innerX,
            y = pad + 132f,
            maxWidth = innerW,
            fontSize = 20f,
            color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.78f),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 4.0f,
            alignment = Alignment.CENTER,
        )

        // Centered glowing kinetic lyrics.
        var cursorY = if (h > 1500f) 410f else 310f
        val lyricSize = when {
            lines.size <= 2 -> 60f
            lines.size == 3 -> 50f
            else -> 44f
        }
        val neonTint = lerpArgb(0xFFFFFFFF.toInt(), palette.secondary, 0.42f)
        lines.forEachIndexed { idx, line ->
            val drawnH = drawParagraph(
                canvas = canvas,
                text = line,
                x = innerX,
                y = cursorY,
                maxWidth = innerW,
                fontSize = lyricSize,
                color = 0xFFFFFFFF.toInt(),
                fontStyle = FontStyle.BOLD,
                lineHeight = 1.24f,
                letterSpacing = -0.5f,
                alignment = Alignment.CENTER,
            )
            cursorY += drawnH + 12f
            val translit = if (request.includeTransliteration) request.transliterations.getOrNull(idx) else null
            if (!translit.isNullOrBlank()) {
                val trH = drawParagraph(
                    canvas = canvas,
                    text = translit,
                    x = innerX,
                    y = cursorY,
                    maxWidth = innerW,
                    fontSize = 26f,
                    color = neonTint,
                    fontStyle = FontStyle.ITALIC,
                    lineHeight = 1.28f,
                    alignment = Alignment.CENTER,
                )
                cursorY += trH + 28f
            } else {
                cursorY += 22f
            }
        }

        // Bottom track capsule.
        val pillY = h - pad - 156f
        val pillRect = RRect.makeXYWH(innerX, pillY, innerW, 108f, 28f, 28f)
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = argbWithAlpha(0xFF0A0B14.toInt(), 0.72f)
            canvas.drawRRect(pillRect, p)
        }
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 1.5f
            p.color = argbWithAlpha(palette.accent, 0.55f)
            canvas.drawRRect(pillRect, p)
        }
        drawProceduralCover(canvas, innerX + 18f, pillY + 18f, 72f, 16f, request.track.artwork, palette)
        drawParagraph(
            canvas = canvas,
            text = request.track.title,
            x = innerX + 110f,
            y = pillY + 22f,
            maxWidth = innerW - 130f,
            fontSize = 28f,
            color = 0xFFFFFFFF.toInt(),
            fontStyle = FontStyle.BOLD,
        )
        drawParagraph(
            canvas = canvas,
            text = "${request.track.artist} · ${request.track.album}",
            x = innerX + 110f,
            y = pillY + 60f,
            maxWidth = innerW - 130f,
            fontSize = 20f,
            color = argbWithAlpha(0xFFD0D4E6.toInt(), 0.86f),
        )
    }

    // -------------------------------------------------------------------------
    // Zero-Cloud Taste DNA / Sonic Aura Replay Card
    // -------------------------------------------------------------------------

    private fun drawTasteDnaCard(
        canvas: Canvas,
        w: Float,
        h: Float,
        request: TasteDnaCardRequest,
    ) {
        val seedColors = request.stats.topArtists.firstOrNull()?.artwork?.colors
            ?.takeIf { it.isNotEmpty() }
            ?: listOf(request.accentArgb, 0xFF6C5CE7.toInt(), 0xFF00CEC9.toInt())
        val palette = extractPalette(Artwork(seedColors))
        drawAtmosphericMeshBackdrop(canvas, w, h, palette, dark = true, neonBoost = 1.15f)

        val pad = 72f
        val innerW = w - pad * 2f

        // Header brand & range badge.
        drawSitaraStar(canvas, pad + 20f, pad + 20f, 38f, palette.accent)
        drawParagraph(
            canvas = canvas,
            text = "SITARA · SONIC DNA",
            x = pad + 56f,
            y = pad + 5f,
            maxWidth = 460f,
            fontSize = 24f,
            color = 0xFFFFFFFF.toInt(),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 3.2f,
        )
        drawPillTag(
            canvas = canvas,
            text = request.rangeLabel.uppercase(Locale.US),
            rightX = w - pad,
            topY = pad,
            bgArgb = argbWithAlpha(0xFFFFFFFF.toInt(), 0.14f),
            borderArgb = argbWithAlpha(0xFFFFFFFF.toInt(), 0.30f),
            textArgb = 0xFFFFFFFF.toInt(),
        )

        // Glowing Sonic Aura Mandala centerpiece.
        val auraCx = w * 0.5f
        val auraCy = if (h > 1500f) 460f else 362f
        val auraR = 162f
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeRadialGradient(
                auraCx,
                auraCy,
                auraR * 1.6f,
                skiaGradient(
                    intArrayOf(
                        argbWithAlpha(palette.accent, 0.52f),
                        argbWithAlpha(palette.secondary, 0.24f),
                        0x00000000,
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                ),
            )
            canvas.drawCircle(auraCx, auraCy, auraR * 1.6f, p)
        }
        listOf(0.55f to 0.45f, 0.82f to 0.32f, 1.08f to 0.20f, 1.32f to 0.12f).forEachIndexed { idx, (mult, alpha) ->
            Paint().use { p ->
                p.isAntiAlias = true
                p.mode = PaintMode.STROKE
                p.strokeWidth = if (idx == 0) 3.2f else 1.8f
                p.color = argbWithAlpha(if (idx % 2 == 0) palette.accent else 0xFFFFFFFF.toInt(), alpha)
                canvas.drawCircle(auraCx, auraCy, auraR * mult, p)
            }
        }
        // Orbital frequency petals driven by 24h listening histogram.
        val maxHour = request.stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 5f
            p.strokeCap = PaintStrokeCap.ROUND
            request.stats.listenedByHour.forEachIndexed { hour, ms ->
                val frac = (ms.toFloat() / maxHour.toFloat()).coerceIn(0.08f, 1f)
                val angle = (hour / 24.0) * 2.0 * PI - PI / 2.0
                val r0 = auraR * 0.86f
                val r1 = r0 + auraR * (0.12f + frac * 0.44f)
                p.color = argbWithAlpha(lerpArgb(palette.accent, palette.secondary, hour / 24f), 0.35f + frac * 0.65f)
                canvas.drawLine(
                    auraCx + (cos(angle) * r0).toFloat(),
                    auraCy + (sin(angle) * r0).toFloat(),
                    auraCx + (cos(angle) * r1).toFloat(),
                    auraCy + (sin(angle) * r1).toFloat(),
                    p,
                )
            }
        }
        drawSitaraStar(canvas, auraCx, auraCy, 76f, 0xFFFFFFFF.toInt())

        // Archetype headline + Chronotype / Sound Signature subtitle.
        val titleY = auraCy + auraR + 54f
        drawParagraph(
            canvas = canvas,
            text = request.dna.archetype,
            x = pad,
            y = titleY,
            maxWidth = innerW,
            fontSize = 62f,
            color = 0xFFFFFFFF.toInt(),
            fontStyle = FontStyle.BOLD,
            letterSpacing = -1.2f,
            alignment = Alignment.CENTER,
        )
        drawParagraph(
            canvas = canvas,
            text = "${request.dna.chronotype} · Peak ${request.dna.peakHourLabel} · ${request.dna.soundSignature}",
            x = pad,
            y = titleY + 80f,
            maxWidth = innerW,
            fontSize = 26f,
            color = argbWithAlpha(0xFFE0E2EE.toInt(), 0.88f),
            alignment = Alignment.CENTER,
        )

        // 3 Liquid Glass Metric Tiles.
        val tilesY = titleY + 144f
        val gap = 22f
        val tileW = (innerW - gap * 2f) / 3f
        val tileH = 132f
        val metrics = listOf(
            "LISTENING TIME" to formatListening(request.stats.listenedMs),
            "TOTAL PLAYS" to request.stats.plays.toString(),
            "DIVERSITY" to "${request.dna.diversityScore}/100",
        )
        metrics.forEachIndexed { i, (label, value) ->
            val tx = pad + i * (tileW + gap)
            drawGlassTile(canvas, tx, tilesY, tileW, tileH, 24f, palette.accent)
            drawParagraph(
                canvas = canvas,
                text = label,
                x = tx + 24f,
                y = tilesY + 24f,
                maxWidth = tileW - 48f,
                fontSize = 16f,
                color = argbWithAlpha(0xFFC8CAD8.toInt(), 0.82f),
                fontStyle = FontStyle.BOLD,
                letterSpacing = 1.6f,
            )
            drawParagraph(
                canvas = canvas,
                text = value,
                x = tx + 24f,
                y = tilesY + 58f,
                maxWidth = tileW - 48f,
                fontSize = 38f,
                color = 0xFFFFFFFF.toInt(),
                fontStyle = FontStyle.BOLD,
            )
        }

        // Top Artists podium glass panel.
        val podiumY = tilesY + tileH + 34f
        val podiumH = if (h > 1500f) 420f else 284f
        drawGlassTile(canvas, pad, podiumY, innerW, podiumH, 30f, palette.secondary)
        drawParagraph(
            canvas = canvas,
            text = "TOP ARTISTS · LOYALTY ${request.dna.topArtistSharePct}%",
            x = pad + 32f,
            y = podiumY + 26f,
            maxWidth = innerW - 64f,
            fontSize = 18f,
            color = argbWithAlpha(palette.accent, 0.96f),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 2.0f,
        )
        val topArtists = request.stats.topArtists.take(if (h > 1500f) 5 else 3)
        var rowY = podiumY + 72f
        if (topArtists.isEmpty()) {
            drawParagraph(
                canvas = canvas,
                text = "Listen to songs locally to build your zero-cloud Sonic DNA.",
                x = pad + 32f,
                y = rowY + 20f,
                maxWidth = innerW - 64f,
                fontSize = 24f,
                color = argbWithAlpha(0xFFD5D7E4.toInt(), 0.78f),
            )
        } else {
            topArtists.forEachIndexed { idx, artist ->
                val swatchColor = artist.artwork.colors.firstOrNull() ?: palette.accent
                Paint().use { p ->
                    p.isAntiAlias = true
                    p.color = swatchColor
                    canvas.drawCircle(pad + 54f, rowY + 22f, 18f, p)
                }
                drawParagraph(
                    canvas = canvas,
                    text = "${idx + 1}.  ${artist.name}",
                    x = pad + 92f,
                    y = rowY + 4f,
                    maxWidth = innerW - 280f,
                    fontSize = 28f,
                    color = 0xFFFFFFFF.toInt(),
                    fontStyle = FontStyle.BOLD,
                )
                drawParagraph(
                    canvas = canvas,
                    text = "${artist.plays} plays",
                    x = pad + innerW - 190f,
                    y = rowY + 8f,
                    maxWidth = 158f,
                    fontSize = 22f,
                    color = argbWithAlpha(0xFFD5D7E4.toInt(), 0.84f),
                    alignment = Alignment.RIGHT,
                )
                rowY += 66f
            }
        }

        // Footer privacy guarantee.
        drawParagraph(
            canvas = canvas,
            text = "ZERO-CLOUD · COMPUTED 100% LOCALLY ON SITARA DESKTOP",
            x = pad,
            y = h - 78f,
            maxWidth = innerW,
            fontSize = 18f,
            color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.62f),
            fontStyle = FontStyle.BOLD,
            letterSpacing = 2.4f,
            alignment = Alignment.CENTER,
        )
    }

    // -------------------------------------------------------------------------
    // Shared Skia Drawing Helpers
    // -------------------------------------------------------------------------

    private data class PosterPalette(
        val base: Int,
        val primary: Int,
        val secondary: Int,
        val accent: Int,
        val tertiary: Int,
    )

    private fun extractPalette(artwork: Artwork): PosterPalette {
        val raw = artwork.colors
        val primary = raw.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f }
            ?: raw.firstOrNull()
            ?: 0xFFFA2D48.toInt()
        val secondary = raw.getOrNull(1)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f }
            ?: DesktopArtworkPalette.companionColor(primary, dark = true, hueShiftDeg = 42f)
        val tertiary = raw.getOrNull(2)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f }
            ?: DesktopArtworkPalette.companionColor(primary, dark = true, hueShiftDeg = -54f)
        val theme = DesktopArtworkPalette.themeFrom(raw, dark = true)
        return PosterPalette(
            base = 0xFF0A0A12.toInt(),
            primary = primary,
            secondary = secondary,
            accent = theme.accent,
            tertiary = tertiary,
        )
    }

    private fun drawAtmosphericMeshBackdrop(
        canvas: Canvas,
        w: Float,
        h: Float,
        palette: PosterPalette,
        dark: Boolean,
        neonBoost: Float,
    ) {
        // Attempt real SkSL shader first; seamlessly fall back to smooth multi-stop Skia radial pools.
        val skslShader = DesktopShaders.buildAtmosphericSkiaShader(
            width = w,
            height = h,
            timeSec = 1.15f,
            energy = 0.42f,
            dark = dark,
            intensity = neonBoost,
            base = Color(palette.base),
            c1 = Color(palette.primary),
            c2 = Color(palette.secondary),
            c3 = Color(palette.accent),
            c4 = Color(palette.tertiary),
        )
        if (skslShader != null) {
            Paint().use { p ->
                p.shader = skslShader
                canvas.drawRect(Rect.makeXYWH(0f, 0f, w, h), p)
            }
            skslShader.close()
            return
        }

        // Pure Skia fallback mesh.
        Paint().use { p ->
            p.color = palette.base
            canvas.drawRect(Rect.makeXYWH(0f, 0f, w, h), p)
        }
        val pools = listOf(
            Triple(w * 0.20f to h * 0.18f, w * 0.78f, argbWithAlpha(palette.primary, (0.52f * neonBoost).coerceAtMost(0.82f))),
            Triple(w * 0.84f to h * 0.26f, w * 0.72f, argbWithAlpha(palette.secondary, (0.44f * neonBoost).coerceAtMost(0.76f))),
            Triple(w * 0.46f to h * 0.88f, w * 0.70f, argbWithAlpha(palette.accent, (0.38f * neonBoost).coerceAtMost(0.70f))),
            Triple(w * 0.86f to h * 0.80f, w * 0.66f, argbWithAlpha(palette.tertiary, (0.40f * neonBoost).coerceAtMost(0.72f))),
        )
        pools.forEach { (center, radius, color) ->
            Paint().use { p ->
                p.shader = Shader.makeRadialGradient(
                    x = center.first,
                    y = center.second,
                    radius = radius,
                    gradient = skiaGradient(
                        intArrayOf(color, argbWithAlpha(color, 0.18f), 0x00000000),
                        floatArrayOf(0f, 0.55f, 1f),
                    ),
                )
                canvas.drawCircle(center.first, center.second, radius, p)
            }
        }
    }

    private fun drawGlassTile(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        radius: Float,
        accentArgb: Int,
    ) {
        val rect = RRect.makeXYWH(x, y, w, h, radius, radius)
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = argbWithAlpha(0xFF141622.toInt(), 0.70f)
            canvas.drawRRect(rect, p)
        }
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 1.8f
            p.shader = Shader.makeLinearGradient(
                x,
                y,
                x + w,
                y + h,
                skiaGradient(
                    intArrayOf(
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.36f),
                        argbWithAlpha(0xFFFFFFFF.toInt(), 0.08f),
                        argbWithAlpha(accentArgb, 0.32f),
                    ),
                    floatArrayOf(0f, 0.5f, 1f),
                ),
            )
            canvas.drawRRect(rect, p)
        }
    }

    private fun drawPillTag(
        canvas: Canvas,
        text: String,
        rightX: Float,
        topY: Float,
        bgArgb: Int,
        borderArgb: Int,
        textArgb: Int,
    ) {
        val pillW = (text.length * 14f + 52f).coerceIn(136f, 280f)
        val pillH = 46f
        val x = rightX - pillW
        val rr = RRect.makeXYWH(x, topY, pillW, pillH, 23f, 23f)
        Paint().use { p ->
            p.isAntiAlias = true
            p.color = bgArgb
            canvas.drawRRect(rr, p)
        }
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 1.5f
            p.color = borderArgb
            canvas.drawRRect(rr, p)
        }
        drawParagraph(
            canvas = canvas,
            text = text,
            x = x,
            y = topY + 11f,
            maxWidth = pillW,
            fontSize = 18f,
            color = textArgb,
            fontStyle = FontStyle.BOLD,
            letterSpacing = 1.8f,
            alignment = Alignment.CENTER,
        )
    }

    private fun drawProceduralCover(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        radius: Float,
        artwork: Artwork,
        palette: PosterPalette,
    ) {
        val rr = RRect.makeXYWH(x, y, size, size, radius, radius)
        val colors = artwork.colors.takeIf { it.size >= 2 }?.toIntArray()
            ?: intArrayOf(palette.primary, palette.secondary, 0xFF10111A.toInt())

        canvas.save()
        canvas.clipRRect(rr, true)
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeLinearGradient(x, y, x + size, y + size, skiaGradient(colors))
            canvas.drawRect(Rect.makeXYWH(x, y, size, size), p)
        }
        Paint().use { p ->
            p.isAntiAlias = true
            p.shader = Shader.makeRadialGradient(
                x + size * 0.28f,
                y + size * 0.24f,
                size * 0.72f,
                skiaGradient(intArrayOf(argbWithAlpha(0xFFFFFFFF.toInt(), 0.28f), 0x00000000)),
            )
            canvas.drawRect(Rect.makeXYWH(x, y, size, size), p)
        }
        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = (size * 0.018f).coerceAtLeast(1.5f)
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.16f)
            canvas.drawCircle(x + size * 0.74f, y + size * 0.74f, size * 0.34f, p)
        }
        drawSitaraStar(canvas, x + size * 0.5f, y + size * 0.5f, size * 0.42f, argbWithAlpha(0xFFFFFFFF.toInt(), 0.26f))
        canvas.restore()

        Paint().use { p ->
            p.isAntiAlias = true
            p.mode = PaintMode.STROKE
            p.strokeWidth = 1.8f
            p.color = argbWithAlpha(0xFFFFFFFF.toInt(), 0.30f)
            canvas.drawRRect(rr, p)
        }
    }

    private fun skiaGradient(colors: IntArray, positions: FloatArray? = null): Gradient =
        Gradient(
            Gradient.Colors(
                colors = colors.map(::Color4f).toTypedArray(),
                positions = positions,
                tileMode = FilterTileMode.CLAMP,
                colorSpace = null,
            ),
            Gradient.Interpolation(),
        )

    /** Draws Sitara's canonical split four-point star emblem onto a Skia [Canvas]. */
    private fun drawSitaraStar(canvas: Canvas, cx: Float, cy: Float, size: Float, colorArgb: Int) {
        val ox = cx - size / 2f
        val oy = cy - size / 2f
        fun px(v: Float): Float = ox + ((v - 22f) / 64f) * size
        fun py(v: Float): Float = oy + ((v - 22f) / 64f) * size

        Paint().use { paint ->
            paint.isAntiAlias = true
            paint.color = colorArgb
            PathBuilder().use { builder ->
                builder.moveTo(px(54.00f), py(25.00f))
                builder.lineTo(px(62.00f), py(46.00f))
                builder.lineTo(px(64.95f), py(47.12f))
                builder.lineTo(px(36.65f), py(58.44f))
                builder.lineTo(px(25.00f), py(54.00f))
                builder.lineTo(px(46.00f), py(46.00f))
                builder.lineTo(px(54.00f), py(25.00f))
                builder.detach().use { upper -> canvas.drawPath(upper, paint) }
            }
            PathBuilder().use { builder ->
                builder.moveTo(px(71.35f), py(49.56f))
                builder.lineTo(px(83.00f), py(54.00f))
                builder.lineTo(px(62.00f), py(62.00f))
                builder.lineTo(px(54.00f), py(83.00f))
                builder.lineTo(px(46.00f), py(62.00f))
                builder.lineTo(px(43.05f), py(60.88f))
                builder.lineTo(px(71.35f), py(49.56f))
                builder.detach().use { lower -> canvas.drawPath(lower, paint) }
            }
        }
    }

    private fun drawParagraph(
        canvas: Canvas,
        text: String,
        x: Float,
        y: Float,
        maxWidth: Float,
        fontSize: Float,
        color: Int,
        fontStyle: FontStyle = FontStyle.NORMAL,
        lineHeight: Float = 1.2f,
        letterSpacing: Float = 0f,
        alignment: Alignment = Alignment.LEFT,
    ): Float {
        val paragraph: Paragraph = buildParagraph(
            text = text,
            maxWidth = maxWidth,
            fontSize = fontSize,
            color = color,
            fontStyle = fontStyle,
            lineHeight = lineHeight,
            letterSpacing = letterSpacing,
            alignment = alignment,
        )
        return try {
            paragraph.paint(canvas, x, y)
            paragraph.height
        } finally {
            paragraph.close()
        }
    }

    private fun buildParagraph(
        text: String,
        maxWidth: Float,
        fontSize: Float,
        color: Int,
        fontStyle: FontStyle,
        lineHeight: Float,
        letterSpacing: Float,
        alignment: Alignment,
    ): Paragraph {
        val style = ParagraphStyle().apply {
            this.alignment = alignment
            textStyle = TextStyle().apply {
                this.color = color
                this.fontSize = fontSize
                this.fontStyle = fontStyle
                this.height = lineHeight
                this.letterSpacing = letterSpacing
            }
        }
        val builder = ParagraphBuilder(style, fontCollection)
        return try {
            builder.addText(text)
            builder.build().also { it.layout(maxWidth.coerceAtLeast(1f)) }
        } finally {
            builder.close()
        }
    }

    private fun argbWithAlpha(argb: Int, alpha: Float): Int {
        val a = (alpha.coerceIn(0f, 1f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (a shl 24) or (argb and 0x00FFFFFF)
    }

    private fun lerpArgb(a: Int, b: Int, fraction: Float): Int {
        val t = fraction.coerceIn(0f, 1f)
        val aa = (a ushr 24) and 0xFF
        val ar = (a ushr 16) and 0xFF
        val ag = (a ushr 8) and 0xFF
        val ab = a and 0xFF
        val ba = (b ushr 24) and 0xFF
        val br = (b ushr 16) and 0xFF
        val bg = (b ushr 8) and 0xFF
        val bb = b and 0xFF
        val oa = (aa + (ba - aa) * t).toInt().coerceIn(0, 255)
        val or = (ar + (br - ar) * t).toInt().coerceIn(0, 255)
        val og = (ag + (bg - ag) * t).toInt().coerceIn(0, 255)
        val ob = (ab + (bb - ab) * t).toInt().coerceIn(0, 255)
        return (oa shl 24) or (or shl 16) or (og shl 8) or ob
    }

    private fun darkenForPaper(argb: Int): Int {
        val (h, s, l) = DesktopArtworkPalette.toHsl(argb)
        return DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.45f, 0.85f), min(l, 0.36f))
    }
}
