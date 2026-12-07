package app.sitara.music.desktop

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone
import java.io.ByteArrayInputStream
import java.util.Collections
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Core Liquid Glass & Star & Orbit palette constants for Sitara Desktop. */
object DesktopColors {
    val Obsidian = Color(0xFF0A0A10)
    val PureBlack = Color(0xFF000000)
    val GlassSurface = Color(0xFF14151D)
    val GlassDeep = Color(0xFF0E0F16)
    val GlassElevated = Color(0xFF1D1F2A)
    val Hairline = Color(0xFF2A2B36)
    val Crimson = Color(0xFFFA2D48)
    val CrimsonBright = Color(0xFFFB4D63)
    val CrimsonInk = Color(0xFFC41835)
    val Saffron = Color(0xFFFF9F1C)
    val SaffronInk = Color(0xFF9A4D00)
    val Stage = Color(0xFF09090F)
    val StageContent = Color.White
    val StageSecondary = Color(0xFFC6C6D2)
    val Success = Color(0xFF4ADE80)
    val Warning = Color(0xFFFBBF24)
    val Danger = Color(0xFFF87171)
}

/** Derived colours extracted purely from [Artwork.colors] without platform dependencies. */
@Immutable
data class DesktopArtworkTheme(
    val accent: Int,
    val onAccent: Int,
    val backdropTop: Int,
    val backdropBottom: Int,
    val content: Int,
)

/** Pure-JVM ARGB colour mathematics matching Sitara's WCAG AA contrast contract. */
object DesktopArtworkPalette {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NEAR_BLACK = 0xFF08080C.toInt()
    private const val BLACK = 0xFF000000.toInt()

    fun themeFrom(colors: List<Int>, dark: Boolean): DesktopArtworkTheme {
        val safeColors = colors.ifEmpty { listOf(0xFFFA2D48.toInt()) }
        val dominant = safeColors.first()
        val seed = if (chroma(dominant) >= 0.08f) dominant else safeColors.maxBy { chroma(it) }
        val (h, rawS, _) = toHsl(seed)
        val s = if (chroma(seed) < 0.08f) 0f else rawS.coerceIn(0.30f, 0.68f)
        val accentSeed = safeColors.getOrNull(1)?.takeIf { chroma(it) >= 0.08f }
        val accentH = if (accentSeed == null) h else toHsl(accentSeed).first
        val accentS = when {
            accentSeed != null -> toHsl(accentSeed).second.coerceIn(0.48f, 0.92f)
            s == 0f -> 0f
            else -> s.coerceIn(0.48f, 0.92f)
        }
        val top = if (dark) {
            fromHsl(h, (s * 0.78f).coerceAtMost(0.66f), 0.28f)
        } else {
            fromHsl(h, (s * 0.56f).coerceAtMost(0.55f), 0.88f)
        }
        val bottom = if (dark) {
            fromHsl(h, (s * 0.52f).coerceAtMost(0.46f), 0.07f)
        } else {
            fromHsl(h, (s * 0.30f).coerceAtMost(0.30f), 0.965f)
        }
        var accentL = if (dark) 0.66f else 0.42f
        var accent = fromHsl(accentH, accentS, accentL)
        var onAccent = bestOn(accent)
        while ((contrast(accent, onAccent) < 4.5 || contrast(accent, top) < 4.5) && accentL in 0.05f..0.95f) {
            accentL += if (dark) 0.03f else -0.03f
            accent = fromHsl(accentH, accentS, accentL)
            onAccent = bestOn(accent)
        }
        return DesktopArtworkTheme(
            accent = accent,
            onAccent = onAccent,
            backdropTop = top,
            backdropBottom = bottom,
            content = if (dark) WHITE else NEAR_BLACK,
        )
    }

    /** Produces an analogous companion atmospheric hue for multi-node radial mesh depth. */
    fun companionColor(argb: Int, dark: Boolean, hueShiftDeg: Float = 36f): Int {
        val (h, rawS, _) = toHsl(argb)
        val s = if (chroma(argb) < 0.08f) 0.24f else rawS.coerceIn(0.38f, 0.74f)
        val l = if (dark) 0.34f else 0.80f
        return fromHsl((h + hueShiftDeg + 360f) % 360f, s, l)
    }

    fun chroma(color: Int): Float {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (max(r, max(g, b)) - min(r, min(g, b))) / 255f
    }

    fun inkOn(block: Int): Int = if (contrast(block, WHITE) >= contrast(block, BLACK)) WHITE else BLACK

    private fun bestOn(color: Int): Int = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK

    fun relativeLuminance(argb: Int): Double {
        fun channel(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel((argb shr 16) and 0xFF) +
            0.7152 * channel((argb shr 8) and 0xFF) +
            0.0722 * channel(argb and 0xFF)
    }

    fun contrast(a: Int, b: Int): Double {
        val la = relativeLuminance(a)
        val lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f
        val g = ((argb shr 8) and 0xFF) / 255f
        val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l)
        val d = mx - mn
        val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) {
            r -> ((g - b) / d + (if (g < b) 6f else 0f))
            g -> ((b - r) / d + 2f)
            else -> ((r - g) / d + 4f)
        } * 60f
        return Triple(h, s, l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2 * l - 1f)) * s
        val hp = ((h % 360f) + 360f) % 360f / 60f
        val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when {
            hp < 1 -> Triple(c, x, 0f)
            hp < 2 -> Triple(x, c, 0f)
            hp < 3 -> Triple(0f, c, x)
            hp < 4 -> Triple(0f, x, c)
            hp < 5 -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        val m = l - c / 2f
        fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}

/** Accent colour per [AccentColor] tuned for AA contrast on dark and light desktop surfaces. */
fun desktopAccentTone(accent: AccentColor, dark: Boolean): Color? = when (accent) {
    AccentColor.SAFFRON -> if (dark) DesktopColors.Saffron else DesktopColors.SaffronInk
    AccentColor.ROSE -> Color(if (dark) 0xFFFF7A9C else 0xFFB0204E)
    AccentColor.VIOLET -> Color(if (dark) 0xFFB79CFF else 0xFF6B3FD4)
    AccentColor.BLUE -> Color(if (dark) 0xFF6EB4FF else 0xFF1F5FBF)
    AccentColor.TEAL -> Color(if (dark) 0xFF3FD6C2 else 0xFF006B60)
    AccentColor.GREEN -> Color(if (dark) 0xFF7FD66B else 0xFF2A6E1F)
    AccentColor.ARTWORK -> null
}

/** Surface tone tint for all 5 Sitara [SurfaceTone] presets. */
fun desktopSurfaceTint(tone: SurfaceTone): Color? = when (tone) {
    SurfaceTone.NEUTRAL -> null
    SurfaceTone.WARM -> Color(0xFF8A5A2B)
    SurfaceTone.COOL -> Color(0xFF2B5F8A)
    SurfaceTone.INK -> Color(0xFF3D2B8A)
    SurfaceTone.GREEN -> Color(0xFF2B6B3E)
}

/** Dual-tone swatch preview for a [Palette] in Settings. */
fun palettePreviewSwatch(palette: Palette, dark: Boolean): Pair<Color, Color> {
    if (palette == Palette.SITARA) {
        val base = if (dark) Color(0xFF1A1219) else Color(0xFFF6F1F3)
        val accent = if (dark) DesktopColors.CrimsonBright else DesktopColors.CrimsonInk
        return base to accent
    }
    val accent = desktopAccentTone(palette.accent, dark) ?: DesktopColors.CrimsonBright
    val tint = desktopSurfaceTint(palette.tone)
    val base = if (tint != null) {
        val (h, rawS, _) = DesktopArtworkPalette.toHsl(tint.toArgb())
        Color(DesktopArtworkPalette.fromHsl(h, rawS.coerceAtMost(0.40f), if (dark) 0.14f else 0.91f))
    } else {
        if (dark) DesktopColors.GlassSurface else Color(0xFFECECE8)
    }
    return base to accent
}

/** Liquid Glass studio desktop chrome tokens exposed via [LocalDesktopChrome]. */
@Immutable
data class DesktopChromeTokens(
    val isDark: Boolean,
    val isPureBlack: Boolean,
    val canvasBg: Color,
    val sidebarGlass: Color,
    val panelGlass: Color,
    val dockGlass: Color,
    val cardSurface: Color,
    val cardElevated: Color,
    val hairline: Color,
    val highlightHairline: Color,
    val accent: Color,
    val onAccent: Color,
    val accentSoft: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val stageTop: Color,
    val stageBottom: Color,
    val stageAccent: Color,
    val meshPrimary: Color = stageTop,
    val meshSecondary: Color = stageAccent,
    val meshTertiary: Color = stageBottom,
    val glassTint: Color = cardSurface,
    val glassSpecularTop: Color = Color.White.copy(alpha = 0.26f),
    val glassSpecularMid: Color = Color.White.copy(alpha = 0.06f),
    val glassSpecularBottom: Color = Color.White.copy(alpha = 0.14f),
    val activeGlassFill: Color = Color.White.copy(alpha = 0.13f),
)

private val BaseDarkScheme = darkColorScheme(
    primary = DesktopColors.CrimsonBright,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF3E101C),
    onPrimaryContainer = Color(0xFFFFD5DC),
    secondary = Color(0xFFDCDCE4),
    onSecondary = Color.Black,
    secondaryContainer = Color(0xFF262733),
    onSecondaryContainer = Color.White,
    tertiary = DesktopColors.Crimson,
    onTertiary = Color.White,
    background = DesktopColors.Obsidian,
    onBackground = Color.White,
    surface = DesktopColors.GlassSurface,
    onSurface = Color.White,
    surfaceVariant = DesktopColors.GlassElevated,
    onSurfaceVariant = Color(0xFFB2B3C2),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF6B6C7D),
    outlineVariant = DesktopColors.Hairline,
)

private val BaseLightScheme = lightColorScheme(
    primary = DesktopColors.CrimsonInk,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF440916),
    secondary = Color(0xFF454540),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE4E4E9),
    onSecondaryContainer = Color(0xFF161619),
    tertiary = DesktopColors.CrimsonInk,
    onTertiary = Color.White,
    background = Color(0xFFF6F6FA),
    onBackground = Color(0xFF141418),
    surface = Color(0xFFF3F3F7),
    onSurface = Color(0xFF141418),
    surfaceVariant = Color(0xFFE9E9EF),
    onSurfaceVariant = Color(0xFF5D5D66),
    surfaceTint = Color.Transparent,
    outline = Color(0xFF777780),
    outlineVariant = Color(0xFFC8C8D2),
)

private fun readableDesktopAccent(accent: Int, surfaces: List<Int>, dark: Boolean): Int {
    val (h, s, start) = DesktopArtworkPalette.toHsl(accent)
    var l = start
    var tone = accent
    while (surfaces.any { DesktopArtworkPalette.contrast(tone, it) < 4.5 } && l in 0f..1f) {
        l += if (dark) 0.02f else -0.02f
        tone = DesktopArtworkPalette.fromHsl(h, s, l.coerceIn(0f, 1f))
    }
    return tone
}

/** Builds Sitara Desktop's [ColorScheme] and Liquid Glass [DesktopChromeTokens] for active settings and artwork. */
fun buildDesktopThemeTokens(
    settings: SitaraSettings,
    nowPlaying: Artwork?,
    dark: Boolean,
): Pair<ColorScheme, DesktopChromeTokens> {
    val stageArtwork = nowPlaying?.let { DesktopArtworkPalette.themeFrom(it.colors, dark = true) }
    val adaptiveArtwork = nowPlaying?.let { DesktopArtworkPalette.themeFrom(it.colors, dark = dark) }

    val tint = adaptiveArtwork?.takeIf { settings.artworkColorsAcrossApp }?.let { Color(it.backdropTop) }
        ?: desktopSurfaceTint(settings.surfaceTone)

    val pureBlack = dark && settings.pureBlack
    val canvasBg: Color
    val sidebarGlass: Color
    val panelGlass: Color
    val dockGlass: Color
    val cardSurface: Color
    val cardElevated: Color
    val glassTint: Color
    val hairline: Color
    val highlightHairline: Color
    val solidSurfacesForContrast: List<Int>

    if (dark) {
        if (pureBlack) {
            canvasBg = DesktopColors.PureBlack
            sidebarGlass = Color(0xE8050508)
            panelGlass = Color(0xE8060609)
            dockGlass = Color(0xF00B0B10)
            cardSurface = Color(0xFF0C0C11)
            cardElevated = Color(0xFF15151E)
            glassTint = Color(0xDC0A0A0F)
            hairline = Color.White.copy(alpha = 0.09f)
            highlightHairline = Color.White.copy(alpha = 0.14f)
            solidSurfacesForContrast = listOf(canvasBg.toArgb(), cardSurface.toArgb(), cardElevated.toArgb())
        } else if (tint != null) {
            val (h, rawS, _) = DesktopArtworkPalette.toHsl(tint.toArgb())
            val s = rawS.coerceAtMost(0.38f)
            fun tone(l: Float) = Color(DesktopArtworkPalette.fromHsl(h, s, l))
            val baseDark = tone(0.065f)
            val elevDark = tone(0.115f)
            canvasBg = tone(0.038f)
            sidebarGlass = baseDark.copy(alpha = 0.48f)
            panelGlass = baseDark.copy(alpha = 0.46f)
            dockGlass = elevDark.copy(alpha = 0.54f)
            cardSurface = baseDark.copy(alpha = 0.46f)
            cardElevated = elevDark.copy(alpha = 0.56f)
            glassTint = baseDark.copy(alpha = 0.50f)
            hairline = Color.White.copy(alpha = 0.10f)
            highlightHairline = Color.White.copy(alpha = 0.22f)
            solidSurfacesForContrast = listOf(canvasBg.toArgb(), baseDark.toArgb(), elevDark.toArgb())
        } else {
            val neutralGlass = Color(0xFF11121A)
            val neutralElev = Color(0xFF1B1D29)
            canvasBg = DesktopColors.Obsidian
            sidebarGlass = neutralGlass.copy(alpha = 0.48f)
            panelGlass = neutralGlass.copy(alpha = 0.46f)
            dockGlass = neutralElev.copy(alpha = 0.54f)
            cardSurface = neutralGlass.copy(alpha = 0.46f)
            cardElevated = neutralElev.copy(alpha = 0.56f)
            glassTint = neutralGlass.copy(alpha = 0.50f)
            hairline = Color.White.copy(alpha = 0.09f)
            highlightHairline = Color.White.copy(alpha = 0.22f)
            solidSurfacesForContrast = listOf(canvasBg.toArgb(), neutralGlass.toArgb(), neutralElev.toArgb())
        }
    } else if (tint != null) {
        val (h, rawS, _) = DesktopArtworkPalette.toHsl(tint.toArgb())
        val s = rawS.coerceAtMost(0.36f)
        fun tone(l: Float) = Color(DesktopArtworkPalette.fromHsl(h, s, l))
        val baseLight = tone(0.955f)
        val elevLight = tone(0.985f)
        canvasBg = tone(0.970f)
        sidebarGlass = baseLight.copy(alpha = 0.68f)
        panelGlass = baseLight.copy(alpha = 0.66f)
        dockGlass = elevLight.copy(alpha = 0.78f)
        cardSurface = elevLight.copy(alpha = 0.64f)
        cardElevated = elevLight.copy(alpha = 0.84f)
        glassTint = elevLight.copy(alpha = 0.70f)
        hairline = Color.Black.copy(alpha = 0.08f)
        highlightHairline = Color.White.copy(alpha = 0.85f)
        solidSurfacesForContrast = listOf(canvasBg.toArgb(), baseLight.toArgb(), elevLight.toArgb())
    } else {
        val baseLight = Color(0xFFF4F4F8)
        val elevLight = Color(0xFFFFFFFF)
        canvasBg = Color(0xFFF5F5F9)
        sidebarGlass = baseLight.copy(alpha = 0.68f)
        panelGlass = baseLight.copy(alpha = 0.66f)
        dockGlass = elevLight.copy(alpha = 0.78f)
        cardSurface = elevLight.copy(alpha = 0.64f)
        cardElevated = elevLight.copy(alpha = 0.84f)
        glassTint = elevLight.copy(alpha = 0.70f)
        hairline = Color.Black.copy(alpha = 0.08f)
        highlightHairline = Color.White.copy(alpha = 0.85f)
        solidSurfacesForContrast = listOf(canvasBg.toArgb(), baseLight.toArgb(), elevLight.toArgb())
    }

    val isDefaultStudioChrome = settings.accent == AccentColor.SAFFRON && settings.surfaceTone == SurfaceTone.NEUTRAL
    val defaultCrimson = if (dark) DesktopColors.CrimsonBright else DesktopColors.CrimsonInk
    val rawAccent = when {
        settings.accent == AccentColor.ARTWORK && adaptiveArtwork != null -> Color(adaptiveArtwork.accent)
        settings.accent == AccentColor.ARTWORK -> defaultCrimson
        isDefaultStudioChrome -> defaultCrimson
        else -> desktopAccentTone(settings.accent, dark) ?: defaultCrimson
    }
    val readableAccentArgb = readableDesktopAccent(
        accent = rawAccent.toArgb(),
        surfaces = solidSurfacesForContrast,
        dark = dark,
    )
    val accent = Color(readableAccentArgb)
    val onAccent = Color(DesktopArtworkPalette.inkOn(readableAccentArgb))

    val textPrimary = if (dark) Color(0xFFFAFBFD) else Color(0xFF141418)
    val textSecondary = if (dark) Color(0xFFB5B7C6) else Color(0xFF565762)
    val textMuted = if (dark) Color(0xFF7B7D8F) else Color(0xFF81828F)

    val stageTop = if (pureBlack) {
        DesktopColors.PureBlack
    } else {
        stageArtwork?.let { Color(it.backdropTop) }
            ?: tint?.let {
                val (h, s, _) = DesktopArtworkPalette.toHsl(it.toArgb())
                Color(DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.40f, 0.65f), 0.24f))
            }
            ?: Color(0xFF34101D)
    }
    val stageBottom = if (pureBlack) {
        DesktopColors.PureBlack
    } else {
        stageArtwork?.let { Color(it.backdropBottom) } ?: DesktopColors.Obsidian
    }
    val stageAccent = stageArtwork?.let { Color(it.accent) }
        ?: if (isDefaultStudioChrome) DesktopColors.CrimsonBright else accent

    // Multi-node atmospheric artwork mesh colours (respecting active artwork, palette tone, and AMOLED).
    val artworkPalette = nowPlaying?.colors.orEmpty()
    val primarySeedArgb = artworkPalette.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f }
        ?: artworkPalette.firstOrNull()
        ?: tint?.toArgb()
        ?: if (isDefaultStudioChrome) DesktopColors.Crimson.toArgb() else accent.toArgb()
    val secondarySeedArgb = artworkPalette.getOrNull(1)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f }
        ?: DesktopArtworkPalette.companionColor(primarySeedArgb, dark = dark, hueShiftDeg = 38f)
    val tertiarySeedArgb = artworkPalette.getOrNull(2)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f }
        ?: DesktopArtworkPalette.companionColor(primarySeedArgb, dark = dark, hueShiftDeg = -48f)

    fun atmosphericNode(argb: Int, darkLightness: Float, lightLightness: Float): Color {
        if (pureBlack) return DesktopColors.PureBlack
        val (h, rawS, _) = DesktopArtworkPalette.toHsl(argb)
        val s = if (DesktopArtworkPalette.chroma(argb) < 0.08f) 0.28f else rawS.coerceIn(0.45f, 0.85f)
        val l = if (dark) darkLightness else lightLightness
        return Color(DesktopArtworkPalette.fromHsl(h, s, l))
    }

    val meshPrimary = atmosphericNode(primarySeedArgb, darkLightness = 0.42f, lightLightness = 0.78f)
    val meshSecondary = atmosphericNode(secondarySeedArgb, darkLightness = 0.36f, lightLightness = 0.80f)
    val meshTertiary = atmosphericNode(tertiarySeedArgb, darkLightness = 0.30f, lightLightness = 0.83f)

    val specularTop = when {
        pureBlack -> Color.White.copy(alpha = 0.14f)
        dark -> Color.White.copy(alpha = 0.26f)
        else -> Color.White.copy(alpha = 0.88f)
    }
    val specularMid = when {
        pureBlack -> Color.White.copy(alpha = 0.04f)
        dark -> Color.White.copy(alpha = 0.06f)
        else -> Color.Black.copy(alpha = 0.06f)
    }
    val specularBottom = when {
        pureBlack -> Color.White.copy(alpha = 0.08f)
        dark -> Color.White.copy(alpha = 0.14f)
        else -> Color.White.copy(alpha = 0.52f)
    }
    val activeGlassFill = if (dark) {
        Color.White.copy(alpha = if (pureBlack) 0.10f else 0.13f)
    } else {
        Color.Black.copy(alpha = 0.07f)
    }

    val scheme = (if (dark) BaseDarkScheme else BaseLightScheme).copy(
        primary = accent,
        onPrimary = onAccent,
        tertiary = accent,
        onTertiary = onAccent,
        background = canvasBg,
        onBackground = textPrimary,
        surface = cardSurface,
        onSurface = textPrimary,
        surfaceVariant = cardElevated,
        onSurfaceVariant = textSecondary,
        outlineVariant = hairline,
    )

    val chrome = DesktopChromeTokens(
        isDark = dark,
        isPureBlack = pureBlack,
        canvasBg = canvasBg,
        sidebarGlass = sidebarGlass,
        panelGlass = panelGlass,
        dockGlass = dockGlass,
        cardSurface = cardSurface,
        cardElevated = cardElevated,
        hairline = hairline,
        highlightHairline = highlightHairline,
        accent = accent,
        onAccent = onAccent,
        accentSoft = accent.copy(alpha = if (dark) 0.16f else 0.13f),
        textPrimary = textPrimary,
        textSecondary = textSecondary,
        textMuted = textMuted,
        stageTop = stageTop,
        stageBottom = stageBottom,
        stageAccent = stageAccent,
        meshPrimary = meshPrimary,
        meshSecondary = meshSecondary,
        meshTertiary = meshTertiary,
        glassTint = glassTint,
        glassSpecularTop = specularTop,
        glassSpecularMid = specularMid,
        glassSpecularBottom = specularBottom,
        activeGlassFill = activeGlassFill,
    )
    return scheme to chrome
}

val DesktopTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.8).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.6).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.4).sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.2).sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.5.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.2.sp,
    ),
)

val LocalDesktopChrome = staticCompositionLocalOf {
    buildDesktopThemeTokens(SitaraSettings(darkMode = DarkMode.DARK), nowPlaying = null, dark = true).second
}

val LocalDesktopReducedMotion = staticCompositionLocalOf { false }

/** Supported desktop interface languages. */
enum class DesktopLanguage(val code: String, val nativeLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা"),
    ;

    companion object {
        fun fromCode(code: String?): DesktopLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

/** UI strings supporting English and Bengali (matching Sitara Android's `values-bn`). */
@Immutable
data class DesktopStrings(
    val navHome: String,
    val navSearch: String,
    val navLibrary: String,
    val navPlaylists: String,
    val navEqualizer: String,
    val navSettings: String,
    val commandTrigger: String,
    val quickPicks: String,
    val featuredAlbums: String,
    val curatedPlaylists: String,
    val moods: String,
    val recentlyPlayed: String,
    val searchPlaceholder: String,
    val recentSearches: String,
    val likedSongs: String,
    val savedAlbums: String,
    val artists: String,
    val yourPlaylists: String,
    val listeningStats: String,
    val backupExport: String,
    val backupImport: String,
    val lyricsTab: String,
    val queueTab: String,
    val visualizerTab: String,
    val upNext: String,
    val shuffle: String,
    val dedupe: String,
    val saveAsPlaylist: String,
    val equalizerTitle: String,
    val preamp: String,
    val reset: String,
    val settingsTitle: String,
    val appearance: String,
    val palettes: String,
    val playbackAudio: String,
    val language: String,
    val shortcuts: String,
    val transliteration: String,
    val cinemaStage: String,
    val playAll: String,
    val startRadio: String,
    val createPlaylist: String,
)

private val EnglishStrings = DesktopStrings(
    navHome = "Home",
    navSearch = "Search",
    navLibrary = "Library",
    navPlaylists = "Playlists",
    navEqualizer = "Equalizer",
    navSettings = "Settings",
    commandTrigger = "Search",
    quickPicks = "Quick picks",
    featuredAlbums = "Featured albums",
    curatedPlaylists = "Curated playlists",
    moods = "Moods & focus",
    recentlyPlayed = "Recently played",
    searchPlaceholder = "Search songs, albums, artists, or paste a YouTube link…",
    recentSearches = "Recent searches",
    likedSongs = "Liked songs",
    savedAlbums = "Saved albums",
    artists = "Artists",
    yourPlaylists = "Your playlists",
    listeningStats = "Listening stats",
    backupExport = "Export Sitara backup",
    backupImport = "Import Sitara backup",
    lyricsTab = "Lyrics",
    queueTab = "Up next",
    visualizerTab = "Orbit",
    upNext = "Up next",
    shuffle = "Shuffle",
    dedupe = "Dedupe",
    saveAsPlaylist = "Save queue",
    equalizerTitle = "10-Band Studio Equalizer",
    preamp = "Preamp",
    reset = "Reset flat",
    settingsTitle = "Settings",
    appearance = "Appearance",
    palettes = "Sitara palettes",
    playbackAudio = "Audio & playback",
    language = "Language",
    shortcuts = "Keyboard shortcuts",
    transliteration = "Romanized transliteration",
    cinemaStage = "Cinema stage",
    playAll = "Play all",
    startRadio = "Start radio",
    createPlaylist = "New playlist",
)

private val BengaliStrings = DesktopStrings(
    navHome = "হোম",
    navSearch = "খুঁজুন",
    navLibrary = "লাইব্রেরি",
    navPlaylists = "প্লেলিস্ট",
    navEqualizer = "ইকুয়ালাইজার",
    navSettings = "সেটিংস",
    commandTrigger = "খুঁজুন",
    quickPicks = "দ্রুত পছন্দ",
    featuredAlbums = "নির্বাচিত অ্যালবাম",
    curatedPlaylists = "নির্বাচিত প্লেলিস্ট",
    moods = "মুড ও ফোকাস",
    recentlyPlayed = "সম্প্রতি শোনা",
    searchPlaceholder = "গান, অ্যালবাম, শিল্পী খুঁজুন বা YouTube লিংক দিন…",
    recentSearches = "সাম্প্রতিক অনুসন্ধান",
    likedSongs = "পছন্দের গান",
    savedAlbums = "সংরক্ষিত অ্যালবাম",
    artists = "শিল্পী",
    yourPlaylists = "আপনার প্লেলিস্ট",
    listeningStats = "শোনার পরিসংখ্যান",
    backupExport = "ব্যাকআপ এক্সপোর্ট",
    backupImport = "ব্যাকআপ ইমপোর্ট",
    lyricsTab = "লিরিকস",
    queueTab = "এরপর বাজবে",
    visualizerTab = "অরবিট",
    upNext = "এরপর বাজবে",
    shuffle = "শাফল",
    dedupe = "ডুপ্লিকেট সরান",
    saveAsPlaylist = "কিউ সেভ করুন",
    equalizerTitle = "১০-ব্যান্ড স্টুডিও ইকুয়ালাইজার",
    preamp = "প্রি-অ্যাম্প",
    reset = "ফ্ল্যাট রিসেট",
    settingsTitle = "সেটিংস",
    appearance = "চেহারা",
    palettes = "Sitara প্যালেট",
    playbackAudio = "অডিও ও প্লেব্যাক",
    language = "ভাষা",
    shortcuts = "কীবোর্ড শর্টকাট",
    transliteration = "রোমানাইজড উচ্চারণ",
    cinemaStage = "সিনেমা স্টেজ",
    playAll = "সব বাজান",
    startRadio = "রেডিও শুরু করুন",
    createPlaylist = "নতুন প্লেলিস্ট",
)

fun stringsFor(language: DesktopLanguage): DesktopStrings = when (language) {
    DesktopLanguage.ENGLISH -> EnglishStrings
    DesktopLanguage.BENGALI -> BengaliStrings
}

val LocalDesktopStrings = staticCompositionLocalOf { EnglishStrings }

/** Root Liquid Glass Compose Desktop theme wrapper. */
@Composable
fun SitaraDesktopTheme(
    settings: SitaraSettings,
    nowPlaying: Artwork?,
    language: DesktopLanguage = DesktopLanguage.ENGLISH,
    content: @Composable () -> Unit,
) {
    val dark = when (settings.darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val (scheme, rawChrome) = remember(settings, nowPlaying, dark) {
        buildDesktopThemeTokens(settings, nowPlaying, dark)
    }
    val animSpec = tween<Color>(durationMillis = if (settings.reducedMotion) 0 else 320)
    val meshSpec = tween<Color>(durationMillis = if (settings.reducedMotion) 0 else 560)
    val animatedAccent by animateColorAsState(rawChrome.accent, animSpec, label = "accent")
    val animatedStageTop by animateColorAsState(rawChrome.stageTop, meshSpec, label = "stageTop")
    val animatedStageBottom by animateColorAsState(rawChrome.stageBottom, meshSpec, label = "stageBottom")
    val animatedStageAccent by animateColorAsState(rawChrome.stageAccent, animSpec, label = "stageAccent")
    val animatedMeshPrimary by animateColorAsState(rawChrome.meshPrimary, meshSpec, label = "meshPrimary")
    val animatedMeshSecondary by animateColorAsState(rawChrome.meshSecondary, meshSpec, label = "meshSecondary")
    val animatedMeshTertiary by animateColorAsState(rawChrome.meshTertiary, meshSpec, label = "meshTertiary")

    val animatedChrome = rawChrome.copy(
        accent = animatedAccent,
        accentSoft = animatedAccent.copy(alpha = if (dark) 0.16f else 0.13f),
        stageTop = animatedStageTop,
        stageBottom = animatedStageBottom,
        stageAccent = animatedStageAccent,
        meshPrimary = animatedMeshPrimary,
        meshSecondary = animatedMeshSecondary,
        meshTertiary = animatedMeshTertiary,
    )

    CompositionLocalProvider(
        LocalDesktopChrome provides animatedChrome,
        LocalDesktopStrings provides stringsFor(language),
        LocalDesktopReducedMotion provides settings.reducedMotion,
    ) {
        MaterialTheme(
            colorScheme = scheme.copy(primary = animatedAccent, tertiary = animatedAccent),
            typography = DesktopTypography,
            shapes = Shapes(
                extraSmall = RoundedCornerShape(8.dp),
                small = RoundedCornerShape(12.dp),
                medium = RoundedCornerShape(18.dp),
                large = RoundedCornerShape(24.dp),
                extraLarge = RoundedCornerShape(28.dp),
            ),
            content = content,
        )
    }
}

/**
 * Apple Music / iOS 26 Liquid Glass surface modifier:
 * translucent tint (`0.46f..0.54f` in dark mode) paired with a `0.75.dp` directional vertical
 * specular border (`0.26f` top -> `0.06f` mid -> `0.14f` bottom caustic) and soft internal refraction sheen.
 */
@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(18.dp),
    tint: Color = LocalDesktopChrome.current.glassTint,
    tintAlpha: Float? = null,
    borderWidth: Dp = 0.75.dp,
    accentHighlight: Color? = null,
    showSheen: Boolean = true,
): Modifier {
    val chrome = LocalDesktopChrome.current
    val resolvedTint = if (tintAlpha != null) tint.copy(alpha = tintAlpha) else tint
    val specularRim = if (accentHighlight != null) {
        Brush.verticalGradient(
            0.0f to accentHighlight.copy(alpha = if (chrome.isDark) 0.44f else 0.50f),
            0.40f to chrome.glassSpecularMid,
            0.78f to chrome.glassSpecularMid,
            1.0f to accentHighlight.copy(alpha = if (chrome.isDark) 0.20f else 0.24f),
        )
    } else {
        Brush.verticalGradient(
            0.0f to chrome.glassSpecularTop,
            0.38f to chrome.glassSpecularMid,
            0.76f to chrome.glassSpecularMid,
            1.0f to chrome.glassSpecularBottom,
        )
    }
    val sheenTopAlpha = when {
        !showSheen || chrome.isPureBlack -> 0f
        chrome.isDark -> 0.085f
        else -> 0.45f
    }
    val causticBottomAlpha = when {
        !showSheen || chrome.isPureBlack -> 0f
        chrome.isDark -> 0.032f
        else -> 0.14f
    }
    return this
        .clip(shape)
        .background(resolvedTint)
        .drawWithCache {
            val topSheen = Brush.verticalGradient(
                0.0f to Color.White.copy(alpha = sheenTopAlpha),
                0.38f to Color.Transparent,
                0.86f to Color.Transparent,
                1.0f to Color.White.copy(alpha = causticBottomAlpha),
            )
            onDrawBehind {
                if (sheenTopAlpha > 0f) {
                    drawRect(topSheen)
                }
            }
        }
        .border(borderWidth, specularRim, shape)
}

/**
 * Floating Apple Music / iOS 26 Liquid Glass container with translucent fill, directional vertical
 * specular rim (`0.75.dp`), and delicate optical refraction sheen.
 */
@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    tint: Color = LocalDesktopChrome.current.glassTint,
    tintAlpha: Float? = null,
    borderWidth: Dp = 0.75.dp,
    accentHighlight: Color? = null,
    showSheen: Boolean = true,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.liquidGlass(
            shape = shape,
            tint = tint,
            tintAlpha = tintAlpha,
            borderWidth = borderWidth,
            accentHighlight = accentHighlight,
            showSheen = showSheen,
        ),
        contentAlignment = contentAlignment,
        content = content,
    )
}

/**
 * Full-window multi-node radial artwork-derived atmospheric glow spanning behind all translucent
 * Liquid Glass surfaces. Suppresses washes cleanly when Pure Black AMOLED mode is enabled.
 */
@Composable
fun AtmosphericArtworkMesh(
    artwork: Artwork?,
    isPlaying: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
) {
    val chrome = LocalDesktopChrome.current
    if (chrome.isPureBlack) {
        Box(modifier = modifier.background(DesktopColors.PureBlack))
        return
    }

    val url = artwork?.imageUrl
    var coverBitmap by remember(url) { mutableStateOf(url?.let(DesktopArtworkCache::peek)) }
    LaunchedEffect(url) {
        if (url != null && coverBitmap == null) {
            coverBitmap = DesktopArtworkCache.load(url)
        }
    }

    val driftPhase = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "liquidMesh")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = if (isPlaying) 24_000 else 38_000, easing = LinearEasing),
                repeatMode = AnimationRepeatMode.Restart,
            ),
            label = "meshPhase",
        )
        phase
    }

    val scaleBoost = intensity.coerceIn(0.65f, 1.45f)
    Box(modifier = modifier.background(chrome.canvasBg)) {
        // Optional ultra-soft blurred cover aura underneath the radial mesh when remote cover is loaded.
        val loaded = coverBitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = 1.38f
                        scaleY = 1.38f
                        alpha = (if (chrome.isDark) 0.16f else 0.10f) * scaleBoost.coerceAtMost(1.25f)
                    }
                    .blur(84.dp, BlurredEdgeTreatment.Unbounded),
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f)
            val h = size.height.coerceAtLeast(1f)
            val maxDim = max(w, h).coerceAtLeast(1f)
            val dark = chrome.isDark

            // Subtle atmospheric gradient wash grounding the mesh.
            drawRect(
                brush = Brush.verticalGradient(
                    colors = if (dark) {
                        listOf(
                            chrome.stageTop.copy(alpha = (0.46f * scaleBoost).coerceAtMost(0.76f)),
                            chrome.canvasBg.copy(alpha = 0.62f),
                            chrome.stageBottom.copy(alpha = 0.84f),
                        )
                    } else {
                        listOf(
                            chrome.meshPrimary.copy(alpha = 0.16f),
                            chrome.canvasBg.copy(alpha = 0.45f),
                            chrome.meshTertiary.copy(alpha = 0.14f),
                        )
                    },
                ),
            )

            // Node 1: Upper-left hero artwork bloom behind sidebar and header.
            val orb1 = Offset(
                x = w * (0.17f + 0.045f * cos(driftPhase)),
                y = h * (0.18f + 0.04f * sin(driftPhase)),
            )
            val r1 = maxDim * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        chrome.meshPrimary.copy(alpha = (if (dark) 0.44f else 0.24f) * scaleBoost.coerceAtMost(1.2f)),
                        chrome.meshPrimary.copy(alpha = (if (dark) 0.18f else 0.09f) * scaleBoost.coerceAtMost(1.2f)),
                        Color.Transparent,
                    ),
                    center = orb1,
                    radius = r1,
                ),
                radius = r1,
                center = orb1,
            )

            // Node 2: Upper-right companion bloom behind editorial lyrics & right drawer.
            val orb2 = Offset(
                x = w * (0.80f + 0.04f * sin(driftPhase * 0.85f)),
                y = h * (0.26f + 0.05f * cos(driftPhase * 0.85f)),
            )
            val r2 = maxDim * 0.56f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        chrome.meshSecondary.copy(alpha = (if (dark) 0.36f else 0.20f) * scaleBoost.coerceAtMost(1.2f)),
                        chrome.meshSecondary.copy(alpha = (if (dark) 0.14f else 0.07f) * scaleBoost.coerceAtMost(1.2f)),
                        Color.Transparent,
                    ),
                    center = orb2,
                    radius = r2,
                ),
                radius = r2,
                center = orb2,
            )

            // Node 3: Lower-center luminous bloom refracting directly through the floating glass transport dock.
            val orb3 = Offset(
                x = w * (0.48f + 0.05f * cos(driftPhase * 0.7f + 1.2f)),
                y = h * (0.90f + 0.035f * sin(driftPhase * 0.7f + 1.2f)),
            )
            val r3 = maxDim * 0.48f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        chrome.stageAccent.copy(alpha = (if (dark) 0.26f else 0.16f) * scaleBoost.coerceAtMost(1.2f)),
                        chrome.stageAccent.copy(alpha = (if (dark) 0.09f else 0.05f) * scaleBoost.coerceAtMost(1.2f)),
                        Color.Transparent,
                    ),
                    center = orb3,
                    radius = r3,
                ),
                radius = r3,
                center = orb3,
            )

            // Node 4: Lower-right deep tertiary anchor.
            val orb4 = Offset(
                x = w * (0.86f + 0.035f * cos(driftPhase * 0.6f + 2.4f)),
                y = h * (0.80f + 0.04f * sin(driftPhase * 0.6f + 2.4f)),
            )
            val r4 = maxDim * 0.52f
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        chrome.meshTertiary.copy(alpha = (if (dark) 0.34f else 0.18f) * scaleBoost.coerceAtMost(1.2f)),
                        chrome.meshTertiary.copy(alpha = (if (dark) 0.12f else 0.06f) * scaleBoost.coerceAtMost(1.2f)),
                        Color.Transparent,
                    ),
                    center = orb4,
                    radius = r4,
                ),
                radius = r4,
                center = orb4,
            )

            // Velvety contrast veil anchoring editorial typography without flattening the radial glows.
            if (dark) {
                drawRect(
                    brush = Brush.verticalGradient(
                        0.0f to Color.Black.copy(alpha = 0.10f),
                        0.55f to Color.Black.copy(alpha = 0.20f),
                        1.0f to Color.Black.copy(alpha = 0.38f),
                    ),
                )
            }
        }
    }
}

/**
 * Sitara's geometric split four-point star mark, drawn directly from the canonical launcher silhouette
 * (two offset rays separated by a diagonal channel), with an optional delicate orbit ring.
 */
@Composable
fun SitaraLogoMark(
    modifier: Modifier = Modifier,
    color: Color = DesktopColors.CrimsonBright,
    showOrbitRing: Boolean = false,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val s = min(w, h)
        val ox = (w - s) / 2f
        val oy = (h - s) / 2f

        // Map canonical coordinates from [22..86] inside the 108x108 icon grid into [0..s].
        fun px(v: Float): Float = ox + ((v - 22f) / 64f) * s
        fun py(v: Float): Float = oy + ((v - 22f) / 64f) * s

        if (showOrbitRing) {
            drawCircle(
                color = color.copy(alpha = 0.24f),
                radius = s * 0.48f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = (s * 0.032f).coerceAtLeast(1f)),
            )
            drawCircle(
                color = color,
                radius = (s * 0.055f).coerceAtLeast(1.8f),
                center = Offset(w / 2f + s * 0.34f, h / 2f - s * 0.34f),
            )
        }

        val upperLeftRay = Path().apply {
            moveTo(px(54.00f), py(25.00f))
            lineTo(px(62.00f), py(46.00f))
            lineTo(px(64.95f), py(47.12f))
            lineTo(px(36.65f), py(58.44f))
            lineTo(px(25.00f), py(54.00f))
            lineTo(px(46.00f), py(46.00f))
            close()
        }

        val lowerRightRay = Path().apply {
            moveTo(px(71.35f), py(49.56f))
            lineTo(px(83.00f), py(54.00f))
            lineTo(px(62.00f), py(62.00f))
            lineTo(px(54.00f), py(83.00f))
            lineTo(px(46.00f), py(62.00f))
            lineTo(px(43.05f), py(60.88f))
            close()
        }

        drawPath(upperLeftRay, color = color)
        drawPath(lowerRightRay, color = color)
    }
}

/** Lightweight OkHttp + ImageIO LRU artwork cache for remote covers on Desktop JVM. */
object DesktopArtworkCache {
    private const val MAX_ENTRIES = 72
    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val cache: MutableMap<String, ImageBitmap?> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap?>(MAX_ENTRIES, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?): Boolean =
                size > MAX_ENTRIES
        },
    )

    fun peek(url: String): ImageBitmap? = synchronized(cache) { cache[url] }

    suspend fun load(url: String): ImageBitmap? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        synchronized(cache) {
            if (cache.containsKey(url)) return cache[url]
        }
        val decoded = withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "SitaraDesktop/2.0")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val bytes = response.body.bytes()
                    ImageIO.read(ByteArrayInputStream(bytes))?.toComposeImageBitmap()
                }
            }.getOrNull()
        }
        synchronized(cache) {
            cache[url] = decoded
        }
        return decoded
    }
}

/** Renders artwork from remote URL when available, or Sitara's procedural colour-gradient canvas with Liquid Glass sleeve rim. */
@Composable
fun DesktopArtworkSurface(
    artwork: Artwork,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    showStarEmblem: Boolean = true,
) {
    val chrome = LocalDesktopChrome.current
    val url = artwork.imageUrl
    var bitmap by remember(url) { mutableStateOf(url?.let(DesktopArtworkCache::peek)) }

    LaunchedEffect(url) {
        if (url != null && bitmap == null) {
            bitmap = DesktopArtworkCache.load(url)
        }
    }

    val shape = RoundedCornerShape(cornerRadius)
    val paletteColors = remember(artwork.colors) {
        val raw = artwork.colors.map(::Color)
        when {
            raw.isEmpty() -> listOf(DesktopColors.GlassElevated, DesktopColors.Obsidian)
            raw.size == 1 -> listOf(raw[0], raw[0].copy(alpha = 0.55f), DesktopColors.Obsidian)
            else -> raw
        }
    }
    val sleeveRim = Brush.verticalGradient(
        0.0f to Color.White.copy(alpha = if (chrome.isDark) 0.28f else 0.72f),
        0.38f to Color.White.copy(alpha = if (chrome.isDark) 0.06f else 0.16f),
        0.78f to Color.White.copy(alpha = if (chrome.isDark) 0.06f else 0.14f),
        1.0f to Color.White.copy(alpha = if (chrome.isDark) 0.15f else 0.36f),
    )

    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(paletteColors)),
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val r = (size.maxDimension * 0.72f).coerceAtLeast(1f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.28f, size.height * 0.24f),
                        radius = r,
                    ),
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = (size.minDimension * 0.36f).coerceAtLeast(1f),
                    center = Offset(size.width * 0.76f, size.height * 0.74f),
                    style = Stroke(width = (size.minDimension * 0.018f).coerceAtLeast(1f)),
                )
            }
            if (showStarEmblem) {
                SitaraLogoMark(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxSize(0.42f),
                    color = Color.White.copy(alpha = 0.20f),
                )
            }
        }
        // Subtle 0.75.dp directional vertical specular Liquid Glass sleeve rim overlay.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(0.75.dp, sleeveRim, shape),
        )
    }
}

/**
 * Apple Music Now Playing artwork sleeve with deep artwork-colored ambient glow shadow,
 * `0.75.dp` specular Liquid Glass sleeve rim, and smooth spring scale-down on pause (`0.92f` -> `1.0f`).
 */
@Composable
fun NowPlayingArtworkCard(
    artwork: Artwork,
    size: Dp,
    cornerRadius: Dp,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    audioEnergy: Float = 0f,
    pausedScale: Float = 0.92f,
) {
    val chrome = LocalDesktopChrome.current
    val reducedMotion = LocalDesktopReducedMotion.current
    val rawGlow = remember(artwork.colors, chrome.stageAccent) {
        val seed = artwork.colors.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f }
            ?: artwork.colors.firstOrNull()
        if (seed != null) {
            val (h, s, _) = DesktopArtworkPalette.toHsl(seed)
            Color(DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.48f, 0.88f), 0.54f))
        } else {
            chrome.stageAccent
        }
    }
    val glowColor by animateColorAsState(
        targetValue = rawGlow,
        animationSpec = tween(if (reducedMotion) 0 else 460),
        label = "nowPlayingGlow",
    )
    val playScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else pausedScale,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "nowPlayingScale",
    )
    val pulse = if (isPlaying && !reducedMotion) audioEnergy.coerceIn(0f, 1f) else 0f
    val sleeveShape = RoundedCornerShape(cornerRadius)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center,
    ) {
        if (!chrome.isPureBlack) {
            val glowBlur = (size * 0.22f).coerceIn(10.dp, 46.dp)
            val shadowDrop = (size * 0.08f).coerceIn(3.dp, 20.dp)
            // Deep artwork-colored ambient glow shadow radiating beneath the floating sleeve.
            Box(
                modifier = Modifier
                    .offset(y = shadowDrop)
                    .size(size * 0.94f)
                    .graphicsLayer {
                        val s = playScale * (1f + pulse * 0.045f)
                        scaleX = s
                        scaleY = s
                        alpha = if (isPlaying) 0.56f + pulse * 0.16f else 0.28f
                    }
                    .blur(glowBlur, BlurredEdgeTreatment.Unbounded)
                    .background(glowColor, sleeveShape),
            )
            // Soft dark contact drop shadow anchoring physical glass elevation.
            Box(
                modifier = Modifier
                    .offset(y = shadowDrop * 0.75f)
                    .size(size * 0.92f)
                    .graphicsLayer {
                        scaleX = playScale
                        scaleY = playScale
                        alpha = if (isPlaying) 0.44f else 0.26f
                    }
                    .blur((glowBlur * 0.55f).coerceAtLeast(6.dp), BlurredEdgeTreatment.Unbounded)
                    .background(Color.Black, sleeveShape),
            )
        }

        DesktopArtworkSurface(
            artwork = artwork,
            cornerRadius = cornerRadius,
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                },
        )
    }
}

/** Sitara Desktop's geometric 24dp vector icon library (zero stock Material icon dependency). */
object DesktopIcons {
    private fun icon(
        name: String,
        filled: Boolean = true,
        strokeWidth: Float = 1.9f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        if (filled) {
            path(fill = SolidColor(Color.Black), pathBuilder = block)
        } else {
            path(
                stroke = SolidColor(Color.Black),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }
    }.build()

    val Play = icon("play") {
        moveTo(7.4f, 4.9f)
        curveTo(7.4f, 3.8f, 8.6f, 3.1f, 9.6f, 3.7f)
        lineTo(19.6f, 10.8f)
        curveTo(20.5f, 11.4f, 20.5f, 12.6f, 19.6f, 13.2f)
        lineTo(9.6f, 20.3f)
        curveTo(8.6f, 20.9f, 7.4f, 20.2f, 7.4f, 19.1f)
        close()
    }

    val Pause = icon("pause") {
        moveTo(6.2f, 5.2f)
        curveTo(6.2f, 4.2f, 7.0f, 3.6f, 8.0f, 3.6f)
        lineTo(8.8f, 3.6f)
        curveTo(9.8f, 3.6f, 10.6f, 4.2f, 10.6f, 5.2f)
        lineTo(10.6f, 18.8f)
        curveTo(10.6f, 19.8f, 9.8f, 20.4f, 8.8f, 20.4f)
        lineTo(8.0f, 20.4f)
        curveTo(7.0f, 20.4f, 6.2f, 19.8f, 6.2f, 18.8f)
        close()
        moveTo(13.4f, 5.2f)
        curveTo(13.4f, 4.2f, 14.2f, 3.6f, 15.2f, 3.6f)
        lineTo(16.0f, 3.6f)
        curveTo(17.0f, 3.6f, 17.8f, 4.2f, 17.8f, 5.2f)
        lineTo(17.8f, 18.8f)
        curveTo(17.8f, 19.8f, 17.0f, 20.4f, 16.0f, 20.4f)
        lineTo(15.2f, 20.4f)
        curveTo(14.2f, 20.4f, 13.4f, 19.8f, 13.4f, 18.8f)
        close()
    }

    val Next = icon("next") {
        moveTo(3.6f, 6.4f)
        curveTo(3.6f, 5.4f, 4.7f, 4.8f, 5.6f, 5.4f)
        lineTo(12.2f, 10.8f)
        curveTo(12.9f, 11.4f, 12.9f, 12.6f, 12.2f, 13.2f)
        lineTo(5.6f, 18.6f)
        curveTo(4.7f, 19.2f, 3.6f, 18.6f, 3.6f, 17.6f)
        close()
        moveTo(12.4f, 6.4f)
        curveTo(12.4f, 5.4f, 13.5f, 4.8f, 14.4f, 5.4f)
        lineTo(20.6f, 10.8f)
        curveTo(21.3f, 11.4f, 21.3f, 12.6f, 20.6f, 13.2f)
        lineTo(14.4f, 18.6f)
        curveTo(13.5f, 19.2f, 12.4f, 18.6f, 12.4f, 17.6f)
        close()
    }

    val Previous = icon("previous") {
        moveTo(20.4f, 6.4f)
        curveTo(20.4f, 5.4f, 19.3f, 4.8f, 18.4f, 5.4f)
        lineTo(11.8f, 10.8f)
        curveTo(11.1f, 11.4f, 11.1f, 12.6f, 11.8f, 13.2f)
        lineTo(18.4f, 18.6f)
        curveTo(19.3f, 19.2f, 20.4f, 18.6f, 20.4f, 17.6f)
        close()
        moveTo(11.6f, 6.4f)
        curveTo(11.6f, 5.4f, 10.5f, 4.8f, 9.6f, 5.4f)
        lineTo(3.4f, 10.8f)
        curveTo(2.7f, 11.4f, 2.7f, 12.6f, 3.4f, 13.2f)
        lineTo(9.6f, 18.6f)
        curveTo(10.5f, 19.2f, 11.6f, 18.6f, 11.6f, 17.6f)
        close()
    }

    val Home = icon("home", filled = false) {
        moveTo(4f, 10.5f)
        lineTo(12f, 4f)
        lineTo(20f, 10.5f)
        lineTo(20f, 20f)
        lineTo(4f, 20f)
        close()
        moveTo(10f, 20f)
        lineTo(10f, 14f)
        lineTo(14f, 14f)
        lineTo(14f, 20f)
    }

    val Search = icon("search", filled = false) {
        moveTo(17f, 10.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 4f, 10.5f)
        arcTo(6.5f, 6.5f, 0f, true, true, 17f, 10.5f)
        moveTo(15.5f, 15.5f)
        lineTo(20.5f, 20.5f)
    }

    val Library = icon("library", filled = false) {
        moveTo(5f, 4f)
        lineTo(5f, 20f)
        moveTo(9.5f, 4f)
        lineTo(9.5f, 20f)
        moveTo(14f, 5f)
        lineTo(19.5f, 19f)
    }

    val Playlists = icon("playlists", filled = false) {
        moveTo(4f, 6f)
        lineTo(15f, 6f)
        moveTo(4f, 11.5f)
        lineTo(15f, 11.5f)
        moveTo(4f, 17f)
        lineTo(10f, 17f)
        moveTo(15f, 14f)
        lineTo(20f, 17f)
        lineTo(15f, 20f)
        close()
    }

    val Equaliser = icon("equaliser", filled = false) {
        for ((x, knob) in listOf(6f to 14f, 12f to 8f, 18f to 16f)) {
            moveTo(x, 4f)
            lineTo(x, knob - 2f)
            moveTo(x, knob + 2f)
            lineTo(x, 20f)
            moveTo(x - 2f, knob - 2f)
            lineTo(x + 2f, knob - 2f)
            lineTo(x + 2f, knob + 2f)
            lineTo(x - 2f, knob + 2f)
            close()
        }
    }

    val Settings = icon("settings", filled = false) {
        moveTo(15f, 12f)
        arcTo(3f, 3f, 0f, true, true, 9f, 12f)
        arcTo(3f, 3f, 0f, true, true, 15f, 12f)
        moveTo(12f, 3f)
        lineTo(12f, 5.5f)
        moveTo(12f, 18.5f)
        lineTo(12f, 21f)
        moveTo(3f, 12f)
        lineTo(5.5f, 12f)
        moveTo(18.5f, 12f)
        lineTo(21f, 12f)
        moveTo(5.6f, 5.6f)
        lineTo(7.4f, 7.4f)
        moveTo(16.6f, 16.6f)
        lineTo(18.4f, 18.4f)
        moveTo(5.6f, 18.4f)
        lineTo(7.4f, 16.6f)
        moveTo(16.6f, 7.4f)
        lineTo(18.4f, 5.6f)
    }

    val Shuffle = icon("shuffle", filled = false) {
        moveTo(3f, 7f)
        lineTo(7f, 7f)
        curveTo(12f, 7f, 12f, 17f, 17f, 17f)
        lineTo(21f, 17f)
        moveTo(3f, 17f)
        lineTo(7f, 17f)
        curveTo(12f, 17f, 12f, 7f, 17f, 7f)
        lineTo(21f, 7f)
        moveTo(18.5f, 4.5f)
        lineTo(21f, 7f)
        lineTo(18.5f, 9.5f)
        moveTo(18.5f, 14.5f)
        lineTo(21f, 17f)
        lineTo(18.5f, 19.5f)
    }

    val Repeat = icon("repeat", filled = false) {
        moveTo(4f, 11f)
        lineTo(4f, 9f)
        curveTo(4f, 7.5f, 5f, 6.5f, 6.5f, 6.5f)
        lineTo(19f, 6.5f)
        moveTo(16.5f, 4f)
        lineTo(19f, 6.5f)
        lineTo(16.5f, 9f)
        moveTo(20f, 13f)
        lineTo(20f, 15f)
        curveTo(20f, 16.5f, 19f, 17.5f, 17.5f, 17.5f)
        lineTo(5f, 17.5f)
        moveTo(7.5f, 15f)
        lineTo(5f, 17.5f)
        lineTo(7.5f, 20f)
    }

    val Lyrics = icon("lyrics", filled = false) {
        moveTo(4f, 6f)
        lineTo(20f, 6f)
        moveTo(4f, 11f)
        lineTo(16f, 11f)
        moveTo(4f, 16f)
        lineTo(12f, 16f)
        moveTo(18f, 14f)
        lineTo(18f, 19f)
    }

    val Queue = icon("queue", filled = false) {
        moveTo(4f, 6f)
        lineTo(14f, 6f)
        moveTo(4f, 11f)
        lineTo(14f, 11f)
        moveTo(4f, 16f)
        lineTo(10f, 16f)
        moveTo(16f, 12f)
        lineTo(21f, 15.5f)
        lineTo(16f, 19f)
        close()
    }

    val Visualizer = icon("visualizer", filled = false) {
        moveTo(4f, 14f)
        lineTo(4f, 10f)
        moveTo(8f, 18f)
        lineTo(8f, 6f)
        moveTo(12f, 20f)
        lineTo(12f, 4f)
        moveTo(16f, 17f)
        lineTo(16f, 7f)
        moveTo(20f, 14f)
        lineTo(20f, 10f)
    }

    private val heartPath: PathBuilder.() -> Unit = {
        moveTo(12f, 20f)
        curveTo(8f, 17f, 3f, 13f, 3f, 8f)
        curveTo(3f, 3f, 9f, 2f, 12f, 7f)
        curveTo(15f, 2f, 21f, 3f, 21f, 8f)
        curveTo(21f, 13f, 16f, 17f, 12f, 20f)
        close()
    }

    val Heart = icon("heart", filled = false, block = heartPath)
    val HeartFilled = icon("heart_filled", block = heartPath)

    val Volume = icon("volume", filled = false) {
        moveTo(4f, 9.5f)
        lineTo(7.5f, 9.5f)
        lineTo(12f, 5.5f)
        lineTo(12f, 18.5f)
        lineTo(7.5f, 14.5f)
        lineTo(4f, 14.5f)
        close()
        moveTo(16f, 8.5f)
        arcTo(5f, 5f, 0f, false, true, 16f, 15.5f)
    }

    val VolumeMute = icon("volume_mute", filled = false) {
        moveTo(4f, 9.5f)
        lineTo(7.5f, 9.5f)
        lineTo(12f, 5.5f)
        lineTo(12f, 18.5f)
        lineTo(7.5f, 14.5f)
        lineTo(4f, 14.5f)
        close()
        moveTo(16f, 9f)
        lineTo(20.5f, 15f)
        moveTo(20.5f, 9f)
        lineTo(16f, 15f)
    }

    val Fullscreen = icon("fullscreen", filled = false) {
        moveTo(4f, 9f)
        lineTo(4f, 4f)
        lineTo(9f, 4f)
        moveTo(15f, 4f)
        lineTo(20f, 4f)
        lineTo(20f, 9f)
        moveTo(20f, 15f)
        lineTo(20f, 20f)
        lineTo(15f, 20f)
        moveTo(9f, 20f)
        lineTo(4f, 20f)
        lineTo(4f, 15f)
    }

    val Collapse = icon("collapse", filled = false) {
        moveTo(9f, 4f)
        lineTo(9f, 9f)
        lineTo(4f, 9f)
        moveTo(20f, 9f)
        lineTo(15f, 9f)
        lineTo(15f, 4f)
        moveTo(15f, 20f)
        lineTo(15f, 15f)
        lineTo(20f, 15f)
        moveTo(4f, 15f)
        lineTo(9f, 15f)
        lineTo(9f, 20f)
    }

    val Command = icon("command", filled = false) {
        moveTo(18f, 6f)
        arcTo(2f, 2f, 0f, true, false, 16f, 8f)
        lineTo(8f, 8f)
        arcTo(2f, 2f, 0f, true, false, 10f, 6f)
        lineTo(10f, 18f)
        arcTo(2f, 2f, 0f, true, false, 8f, 16f)
        lineTo(16f, 16f)
        arcTo(2f, 2f, 0f, true, false, 14f, 18f)
        lineTo(14f, 6f)
    }

    val Add = icon("add", filled = false) {
        moveTo(12f, 5f)
        lineTo(12f, 19f)
        moveTo(5f, 12f)
        lineTo(19f, 12f)
    }

    val Minus = icon("minus", filled = false) {
        moveTo(5f, 12f)
        lineTo(19f, 12f)
    }

    val Close = icon("close", filled = false) {
        moveTo(6f, 6f)
        lineTo(18f, 18f)
        moveTo(18f, 6f)
        lineTo(6f, 18f)
    }

    val Check = icon("check", filled = false) {
        moveTo(5f, 12.5f)
        lineTo(10f, 17.5f)
        lineTo(19f, 7f)
    }

    val Delete = icon("delete", filled = false) {
        moveTo(4f, 7f)
        lineTo(20f, 7f)
        moveTo(10f, 4f)
        lineTo(14f, 4f)
        moveTo(6.5f, 7f)
        lineTo(7.5f, 20f)
        lineTo(16.5f, 20f)
        lineTo(17.5f, 7f)
    }

    val Radio = icon("radio", filled = false) {
        moveTo(14f, 12f)
        arcTo(2f, 2f, 0f, true, true, 10f, 12f)
        arcTo(2f, 2f, 0f, true, true, 14f, 12f)
        moveTo(7.5f, 7.5f)
        arcTo(6.4f, 6.4f, 0f, false, false, 7.5f, 16.5f)
        moveTo(16.5f, 7.5f)
        arcTo(6.4f, 6.4f, 0f, false, true, 16.5f, 16.5f)
        moveTo(4.5f, 4.5f)
        arcTo(10.6f, 10.6f, 0f, false, false, 4.5f, 19.5f)
        moveTo(19.5f, 4.5f)
        arcTo(10.6f, 10.6f, 0f, false, true, 19.5f, 19.5f)
    }

    val Timer = icon("timer", filled = false) {
        moveTo(19f, 13f)
        arcTo(7f, 7f, 0f, true, true, 5f, 13f)
        arcTo(7f, 7f, 0f, true, true, 19f, 13f)
        moveTo(12f, 13f)
        lineTo(12f, 9f)
        moveTo(10f, 3f)
        lineTo(14f, 3f)
    }

    val Globe = icon("globe", filled = false) {
        moveTo(21f, 12f)
        arcTo(9f, 9f, 0f, true, true, 3f, 12f)
        arcTo(9f, 9f, 0f, true, true, 21f, 12f)
        moveTo(3.5f, 12f)
        lineTo(20.5f, 12f)
        moveTo(12f, 3f)
        curveTo(15f, 6f, 15f, 18f, 12f, 21f)
        moveTo(12f, 3f)
        curveTo(9f, 6f, 9f, 18f, 12f, 21f)
    }

    val PanelRight = icon("panel_right", filled = false) {
        moveTo(4f, 5f)
        lineTo(20f, 5f)
        lineTo(20f, 19f)
        lineTo(4f, 19f)
        close()
        moveTo(14.5f, 5f)
        lineTo(14.5f, 19f)
    }

    val Sparkle = icon("sparkle") {
        moveTo(12f, 2f)
        curveTo(12.8f, 8f, 16f, 11.2f, 22f, 12f)
        curveTo(16f, 12.8f, 12.8f, 16f, 12f, 22f)
        curveTo(11.2f, 16f, 8f, 12.8f, 2f, 12f)
        curveTo(8f, 11.2f, 11.2f, 8f, 12f, 2f)
        close()
    }

    val Export = icon("export", filled = false) {
        moveTo(12f, 15f)
        lineTo(12f, 4f)
        moveTo(8f, 8f)
        lineTo(12f, 4f)
        lineTo(16f, 8f)
        moveTo(5f, 15f)
        lineTo(5f, 19.5f)
        lineTo(19f, 19.5f)
        lineTo(19f, 15f)
    }

    val Import = icon("import", filled = false) {
        moveTo(12f, 4f)
        lineTo(12f, 15f)
        moveTo(8f, 11f)
        lineTo(12f, 15f)
        lineTo(16f, 11f)
        moveTo(5f, 15f)
        lineTo(5f, 19.5f)
        lineTo(19f, 19.5f)
        lineTo(19f, 15f)
    }

    val ArrowUp = icon("arrow_up", filled = false) {
        moveTo(12f, 18f)
        lineTo(12f, 6f)
        moveTo(7f, 11f)
        lineTo(12f, 6f)
        lineTo(17f, 11f)
    }

    val ArrowDown = icon("arrow_down", filled = false) {
        moveTo(12f, 6f)
        lineTo(12f, 18f)
        moveTo(7f, 13f)
        lineTo(12f, 18f)
        lineTo(17f, 13f)
    }

    val Refresh = icon("refresh", filled = false) {
        moveTo(12f, 5f)
        arcTo(7f, 7f, 0f, true, false, 17.5f, 7.6f)
        moveTo(9.5f, 2.5f)
        lineTo(12f, 5f)
        lineTo(9.5f, 7.5f)
    }
}
