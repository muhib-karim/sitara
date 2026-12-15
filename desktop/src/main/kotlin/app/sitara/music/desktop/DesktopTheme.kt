package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone
import java.io.ByteArrayInputStream
import java.nio.file.Path as NioPath
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object DesktopColors {
    val Obsidian = Color(0xFF0A0A10); val PureBlack = Color(0xFF000000)
    val GlassSurface = Color(0xFF14151D); val GlassElevated = Color(0xFF1D1F2A); val Hairline = Color(0xFF2A2B36)
    val Crimson = Color(0xFFFA2D48); val CrimsonBright = Color(0xFFFB4D63); val CrimsonInk = Color(0xFFC41835)
    val Saffron = Color(0xFFFF9F1C); val SaffronInk = Color(0xFF9A4D00)
    val StageSecondary = Color(0xFFC6C6D2); val Success = Color(0xFF4ADE80); val Warning = Color(0xFFFBBF24)
}

internal val PillShape = RoundedCornerShape(999.dp)
internal val SITARA_STAR_RAYS = listOf(
    floatArrayOf(54f, 25f, 62f, 46f, 64.95f, 47.12f, 36.65f, 58.44f, 25f, 54f, 46f, 46f),
    floatArrayOf(71.35f, 49.56f, 83f, 54f, 62f, 62f, 54f, 83f, 46f, 62f, 43.05f, 60.88f),
)

@Immutable
data class DesktopArtworkTheme(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int)

/** Pure-JVM ARGB colour mathematics matching Sitara's WCAG AA contrast contract. */
object DesktopArtworkPalette {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NEAR_BLACK = 0xFF08080C.toInt()
    private const val BLACK = 0xFF000000.toInt()

    fun themeFrom(colors: List<Int>, dark: Boolean): DesktopArtworkTheme {
        val safe = colors.ifEmpty { listOf(0xFFFA2D48.toInt()) }
        val seed = safe.first().takeIf { chroma(it) >= 0.08f } ?: safe.maxBy(::chroma)
        val (h, rawS, _) = toHsl(seed)
        val s = if (chroma(seed) < 0.08f) 0f else rawS.coerceIn(0.30f, 0.68f)
        val aSeed = safe.getOrNull(1)?.takeIf { chroma(it) >= 0.08f }
        val aH = aSeed?.let { toHsl(it).first } ?: h
        val aS = when { aSeed != null -> toHsl(aSeed).second.coerceIn(0.48f, 0.92f); s == 0f -> 0f; else -> s.coerceIn(0.48f, 0.92f) }
        val top = fromHsl(h, (s * if (dark) 0.78f else 0.56f).coerceAtMost(if (dark) 0.66f else 0.55f), if (dark) 0.28f else 0.88f)
        val bottom = fromHsl(h, (s * if (dark) 0.52f else 0.30f).coerceAtMost(if (dark) 0.46f else 0.30f), if (dark) 0.07f else 0.965f)
        var aL = if (dark) 0.66f else 0.42f; var accent = fromHsl(aH, aS, aL); var onAccent = bestOn(accent)
        while ((contrast(accent, onAccent) < 4.5 || contrast(accent, top) < 4.5) && aL in 0.05f..0.95f) {
            aL += if (dark) 0.03f else -0.03f; accent = fromHsl(aH, aS, aL); onAccent = bestOn(accent)
        }
        return DesktopArtworkTheme(accent, onAccent, top, bottom, if (dark) WHITE else NEAR_BLACK)
    }

    fun companionColor(argb: Int, dark: Boolean, hueShiftDeg: Float = 36f): Int = toHsl(argb).let { (h, s, _) ->
        fromHsl((h + hueShiftDeg + 360f) % 360f, if (chroma(argb) < 0.08f) 0.24f else s.coerceIn(0.38f, 0.74f), if (dark) 0.34f else 0.80f)
    }

    fun chroma(c: Int): Float = ((max((c shr 16) and 0xFF, max((c shr 8) and 0xFF, c and 0xFF)) - min((c shr 16) and 0xFF, min((c shr 8) and 0xFF, c and 0xFF))) / 255f)
    fun inkOn(block: Int): Int = if (contrast(block, WHITE) >= contrast(block, BLACK)) WHITE else BLACK
    private fun bestOn(color: Int): Int = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK
    fun relativeLuminance(argb: Int): Double {
        fun ch(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }
    fun contrast(a: Int, b: Int): Double = relativeLuminance(a).let { la -> relativeLuminance(b).let { lb -> (max(la, lb) + 0.05) / (min(la, lb) + 0.05) } }

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f; val g = ((argb shr 8) and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l)
        val d = mx - mn
        val h = when (mx) { r -> (g - b) / d + if (g < b) 6f else 0f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f
        return Triple(h, if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2 * l - 1f)) * s; val hp = ((h % 360f) + 360f) % 360f / 60f; val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when { hp < 1 -> Triple(c, x, 0f); hp < 2 -> Triple(x, c, 0f); hp < 3 -> Triple(0f, c, x); hp < 4 -> Triple(0f, x, c); hp < 5 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        val m = l - c / 2f
        fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}

fun desktopAccentTone(accent: AccentColor, dark: Boolean): Color? = when (accent) {
    AccentColor.SAFFRON -> if (dark) DesktopColors.Saffron else DesktopColors.SaffronInk
    AccentColor.ROSE -> Color(if (dark) 0xFFFF7A9C else 0xFFB0204E)
    AccentColor.VIOLET -> Color(if (dark) 0xFFB79CFF else 0xFF6B3FD4)
    AccentColor.BLUE -> Color(if (dark) 0xFF6EB4FF else 0xFF1F5FBF)
    AccentColor.TEAL -> Color(if (dark) 0xFF3FD6C2 else 0xFF006B60)
    AccentColor.GREEN -> Color(if (dark) 0xFF7FD66B else 0xFF2A6E1F)
    AccentColor.ARTWORK -> null
}

fun desktopSurfaceTint(tone: SurfaceTone): Color? = when (tone) {
    SurfaceTone.NEUTRAL -> null; SurfaceTone.WARM -> Color(0xFF8A5A2B); SurfaceTone.COOL -> Color(0xFF2B5F8A)
    SurfaceTone.INK -> Color(0xFF3D2B8A); SurfaceTone.GREEN -> Color(0xFF2B6B3E)
}

fun palettePreviewSwatch(palette: Palette, dark: Boolean): Pair<Color, Color> {
    if (palette == Palette.SITARA) return (if (dark) Color(0xFF1A1219) else Color(0xFFF6F1F3)) to (if (dark) DesktopColors.CrimsonBright else DesktopColors.CrimsonInk)
    val accent = desktopAccentTone(palette.accent, dark) ?: DesktopColors.CrimsonBright
    val base = desktopSurfaceTint(palette.tone)?.let { t ->
        DesktopArtworkPalette.toHsl(t.toArgb()).let { (h, s, _) -> Color(DesktopArtworkPalette.fromHsl(h, s.coerceAtMost(0.40f), if (dark) 0.14f else 0.91f)) }
    } ?: if (dark) DesktopColors.GlassSurface else Color(0xFFECECE8)
    return base to accent
}

@Immutable
data class DesktopChromeTokens(
    val isDark: Boolean, val isPureBlack: Boolean, val canvasBg: Color, val sidebarGlass: Color,
    val panelGlass: Color, val dockGlass: Color, val cardSurface: Color, val cardElevated: Color,
    val hairline: Color, val highlightHairline: Color, val accent: Color, val onAccent: Color,
    val accentSoft: Color, val textPrimary: Color, val textSecondary: Color, val textMuted: Color,
    val stageTop: Color, val stageBottom: Color, val stageAccent: Color,
    val meshPrimary: Color = stageTop, val meshSecondary: Color = stageAccent, val meshTertiary: Color = stageBottom,
    val glassTint: Color = cardSurface, val glassSpecularTop: Color = Color.White.copy(alpha = 0.26f),
    val glassSpecularMid: Color = Color.White.copy(alpha = 0.06f), val glassSpecularBottom: Color = Color.White.copy(alpha = 0.14f),
    val activeGlassFill: Color = Color.White.copy(alpha = 0.13f),
)

internal fun DesktopChromeTokens.subtleFill(darkAlpha: Float = 0.07f, lightAlpha: Float = 0.72f): Color =
    if (isDark) Color.White.copy(alpha = darkAlpha) else activeGlassFill.copy(alpha = lightAlpha)

private val BaseDarkScheme = darkColorScheme(
    primary = DesktopColors.CrimsonBright, onPrimary = Color.White, primaryContainer = Color(0xFF3E101C), onPrimaryContainer = Color(0xFFFFD5DC),
    secondary = Color(0xFFDCDCE4), onSecondary = Color.Black, secondaryContainer = Color(0xFF262733), onSecondaryContainer = Color.White,
    tertiary = DesktopColors.Crimson, onTertiary = Color.White, background = DesktopColors.Obsidian, onBackground = Color.White,
    surface = DesktopColors.GlassSurface, onSurface = Color.White, surfaceVariant = DesktopColors.GlassElevated,
    onSurfaceVariant = Color(0xFFB2B3C2), surfaceTint = Color.Transparent, outline = Color(0xFF6B6C7D), outlineVariant = DesktopColors.Hairline,
)

private val BaseLightScheme = lightColorScheme(
    primary = DesktopColors.CrimsonInk, onPrimary = Color.White, primaryContainer = Color(0xFFFFD9E0), onPrimaryContainer = Color(0xFF440916),
    secondary = Color(0xFF454540), onSecondary = Color.White, secondaryContainer = Color(0xFFE4E4E9), onSecondaryContainer = Color(0xFF161619),
    tertiary = DesktopColors.CrimsonInk, onTertiary = Color.White, background = Color(0xFFF6F6FA), onBackground = Color(0xFF141418),
    surface = Color(0xFFF3F3F7), onSurface = Color(0xFF141418), surfaceVariant = Color(0xFFE9E9EF),
    onSurfaceVariant = Color(0xFF5D5D66), surfaceTint = Color.Transparent, outline = Color(0xFF777780), outlineVariant = Color(0xFFC8C8D2),
)

private fun readableDesktopAccent(accent: Int, surfaces: List<Int>, dark: Boolean): Int {
    val (h, s, start) = DesktopArtworkPalette.toHsl(accent)
    var l = start; var tone = accent
    while (surfaces.any { DesktopArtworkPalette.contrast(tone, it) < 4.5 } && l in 0f..1f) {
        l += if (dark) 0.02f else -0.02f; tone = DesktopArtworkPalette.fromHsl(h, s, l.coerceIn(0f, 1f))
    }
    return tone
}

fun buildDesktopThemeTokens(settings: SitaraSettings, nowPlaying: Artwork?, dark: Boolean): Pair<ColorScheme, DesktopChromeTokens> {
    val stageArt = nowPlaying?.let { DesktopArtworkPalette.themeFrom(it.colors, dark = true) }
    val adaptArt = nowPlaying?.let { DesktopArtworkPalette.themeFrom(it.colors, dark = dark) }
    val tint = adaptArt?.takeIf { settings.artworkColorsAcrossApp }?.let { Color(it.backdropTop) } ?: desktopSurfaceTint(settings.surfaceTone)
    val pureBlack = dark && settings.pureBlack
    fun glass(pb: Color, src: Color, dA: Float, lA: Float) = if (pureBlack) pb else src.copy(alpha = if (dark) dA else lA)
    fun tri(pb: Float, d: Float, l: Float) = when { pureBlack -> pb; dark -> d; else -> l }

    val (canvasBg, baseTone, elevTone) = when {
        pureBlack -> Triple(DesktopColors.PureBlack, Color(0xFF0C0C11), Color(0xFF15151E))
        tint != null -> {
            val (h, rawS, _) = DesktopArtworkPalette.toHsl(tint.toArgb())
            val s = rawS.coerceAtMost(if (dark) 0.38f else 0.36f)
            fun t(l: Float) = Color(DesktopArtworkPalette.fromHsl(h, s, l))
            if (dark) Triple(t(0.038f), t(0.065f), t(0.115f)) else Triple(t(0.970f), t(0.955f), t(0.985f))
        }
        dark -> Triple(DesktopColors.Obsidian, Color(0xFF11121A), Color(0xFF1B1D29))
        else -> Triple(Color(0xFFF5F5F9), Color(0xFFF4F4F8), Color.White)
    }

    val cardBase = if (dark) baseTone else elevTone
    val cardSurface = glass(baseTone, cardBase, 0.46f, 0.64f)
    val cardElevated = glass(elevTone, elevTone, 0.56f, 0.84f)
    val hairline = if (dark) Color.White.copy(alpha = if (tint != null && !pureBlack) 0.10f else 0.09f) else Color.Black.copy(alpha = 0.08f)
    val isDefaultChrome = settings.accent == AccentColor.SAFFRON && settings.surfaceTone == SurfaceTone.NEUTRAL
    val defaultCrimson = if (dark) DesktopColors.CrimsonBright else DesktopColors.CrimsonInk
    val rawAccent = when { settings.accent == AccentColor.ARTWORK -> adaptArt?.let { Color(it.accent) } ?: defaultCrimson; isDefaultChrome -> defaultCrimson; else -> desktopAccentTone(settings.accent, dark) ?: defaultCrimson }
    val readableArgb = readableDesktopAccent(rawAccent.toArgb(), listOf(canvasBg, baseTone, elevTone).map(Color::toArgb), dark)
    val accent = Color(readableArgb); val onAccent = Color(DesktopArtworkPalette.inkOn(readableArgb))
    val textPrimary = if (dark) Color(0xFFFAFBFD) else Color(0xFF141418); val textSecondary = if (dark) Color(0xFFB5B7C6) else Color(0xFF565762)

    val stageTop = when {
        pureBlack -> DesktopColors.PureBlack; stageArt != null -> Color(stageArt.backdropTop)
        tint != null -> DesktopArtworkPalette.toHsl(tint.toArgb()).let { (h, s, _) -> Color(DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.40f, 0.65f), 0.24f)) }
        else -> Color(0xFF34101D)
    }
    val stageBottom = if (pureBlack) DesktopColors.PureBlack else stageArt?.let { Color(it.backdropBottom) } ?: DesktopColors.Obsidian
    val stageAccent = stageArt?.let { Color(it.accent) } ?: if (isDefaultChrome) DesktopColors.CrimsonBright else accent
    val pal = nowPlaying?.colors.orEmpty()
    val seed1 = pal.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: pal.firstOrNull() ?: tint?.toArgb() ?: (if (isDefaultChrome) DesktopColors.Crimson else accent).toArgb()
    val seed2 = pal.getOrNull(1)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: DesktopArtworkPalette.companionColor(seed1, dark, 38f)
    val seed3 = pal.getOrNull(2)?.takeIf { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: DesktopArtworkPalette.companionColor(seed1, dark, -48f)
    fun meshNode(argb: Int, dL: Float, lL: Float): Color {
        if (pureBlack) return DesktopColors.PureBlack
        val (h, s, _) = DesktopArtworkPalette.toHsl(argb)
        return Color(DesktopArtworkPalette.fromHsl(h, if (DesktopArtworkPalette.chroma(argb) < 0.08f) 0.28f else s.coerceIn(0.45f, 0.85f), if (dark) dL else lL))
    }

    val scheme = (if (dark) BaseDarkScheme else BaseLightScheme).copy(
        primary = accent, onPrimary = onAccent, tertiary = accent, onTertiary = onAccent,
        background = canvasBg, onBackground = textPrimary, surface = cardSurface, onSurface = textPrimary,
        surfaceVariant = cardElevated, onSurfaceVariant = textSecondary, outlineVariant = hairline,
    )
    val chrome = DesktopChromeTokens(
        dark, pureBlack, canvasBg, glass(Color(0xE8050508), baseTone, 0.48f, 0.68f), glass(Color(0xE8060609), baseTone, 0.46f, 0.66f),
        glass(Color(0xF00B0B10), elevTone, 0.54f, 0.78f), cardSurface, cardElevated, hairline, Color.White.copy(alpha = tri(0.14f, 0.22f, 0.85f)),
        accent, onAccent, accent.copy(alpha = if (dark) 0.16f else 0.13f), textPrimary, textSecondary, if (dark) Color(0xFF7B7D8F) else Color(0xFF81828F),
        stageTop, stageBottom, stageAccent, meshNode(seed1, 0.42f, 0.78f), meshNode(seed2, 0.36f, 0.80f), meshNode(seed3, 0.30f, 0.83f),
        glass(Color(0xDC0A0A0F), cardBase, 0.50f, 0.70f), Color.White.copy(alpha = tri(0.14f, 0.26f, 0.88f)),
        if (dark) Color.White.copy(alpha = if (pureBlack) 0.04f else 0.06f) else Color.Black.copy(alpha = 0.06f),
        Color.White.copy(alpha = tri(0.08f, 0.14f, 0.52f)), if (dark) Color.White.copy(alpha = if (pureBlack) 0.10f else 0.13f) else Color.Black.copy(alpha = 0.07f),
    )
    return scheme to chrome
}

private fun desktopStyle(w: FontWeight, sz: TextUnit, lh: TextUnit, ls: TextUnit = 0.sp) = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = w, fontSize = sz, lineHeight = lh, letterSpacing = ls)

val DesktopTypography = Typography(
    displaySmall = desktopStyle(FontWeight.ExtraBold, 32.sp, 38.sp, (-0.8).sp), headlineMedium = desktopStyle(FontWeight.ExtraBold, 26.sp, 32.sp, (-0.6).sp),
    titleLarge = desktopStyle(FontWeight.Bold, 20.sp, 26.sp, (-0.4).sp), titleMedium = desktopStyle(FontWeight.SemiBold, 15.sp, 20.sp, (-0.2).sp),
    bodyLarge = desktopStyle(FontWeight.Normal, 14.sp, 20.sp), bodyMedium = desktopStyle(FontWeight.Medium, 12.5.sp, 17.sp),
    labelMedium = desktopStyle(FontWeight.SemiBold, 11.5.sp, 15.sp, 0.2.sp),
)

val LocalDesktopChrome = staticCompositionLocalOf { buildDesktopThemeTokens(SitaraSettings(darkMode = DarkMode.DARK), null, true).second }
val LocalDesktopReducedMotion = staticCompositionLocalOf { false }

enum class DesktopLanguage(val code: String, val nativeLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা"),
    ;

    companion object {
        fun fromCode(code: String?): DesktopLanguage = entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: ENGLISH
    }
}

@Immutable
data class DesktopStrings(
    val navHome: String, val navSearch: String, val navLibrary: String, val navPlaylists: String,
    val navEqualizer: String, val navSettings: String, val commandTrigger: String, val quickPicks: String,
    val featuredAlbums: String, val curatedPlaylists: String, val moods: String, val recentlyPlayed: String,
    val searchPlaceholder: String, val recentSearches: String, val likedSongs: String, val savedAlbums: String,
    val artists: String, val yourPlaylists: String, val listeningStats: String, val backupExport: String,
    val backupImport: String, val lyricsTab: String, val queueTab: String, val visualizerTab: String,
    val shuffle: String, val dedupe: String, val saveAsPlaylist: String, val equalizerTitle: String,
    val preamp: String, val reset: String, val settingsTitle: String, val appearance: String,
    val palettes: String, val playbackAudio: String, val language: String, val shortcuts: String,
    val transliteration: String, val playAll: String, val createPlaylist: String,
)

private val EnglishStrings = DesktopStrings(
    "Home", "Search", "Library", "Playlists", "Equalizer", "Settings", "Search", "Quick picks", "Featured albums", "Curated playlists", "Moods & focus", "Recently played",
    "Search songs, albums, artists, or paste a YouTube link…", "Recent searches", "Liked songs", "Saved albums", "Artists", "Your playlists", "Listening stats",
    "Export Sitara backup", "Import Sitara backup", "Lyrics", "Up next", "Orbit", "Shuffle", "Dedupe", "Save queue", "10-Band Studio Equalizer", "Preamp", "Reset flat",
    "Settings", "Appearance", "Sitara palettes", "Audio & playback", "Language", "Keyboard shortcuts", "Romanized transliteration", "Play all", "New playlist",
)

private val BengaliStrings = DesktopStrings(
    "হোম", "খুঁজুন", "লাইব্রেরি", "প্লেলিস্ট", "ইকুয়ালাইজার", "সেটিংস", "খুঁজুন", "দ্রুত পছন্দ", "নির্বাচিত অ্যালবাম", "নির্বাচিত প্লেলিস্ট", "মুড ও ফোকাস", "সম্প্রতি শোনা",
    "গান, অ্যালবাম, শিল্পী খুঁজুন বা YouTube লিংক দিন…", "সাম্প্রতিক অনুসন্ধান", "পছন্দের গান", "সংরক্ষিত অ্যালবাম", "শিল্পী", "আপনার প্লেলিস্ট", "শোনার পরিসংখ্যান",
    "ব্যাকআপ এক্সপোর্ট", "ব্যাকআপ ইমপোর্ট", "লিরিকস", "এরপর বাজবে", "অরবিট", "শাফল", "ডুপ্লিকেট সরান", "কিউ সেভ করুন", "১০-ব্যান্ড স্টুডিও ইকুয়ালাইজার", "প্রি-অ্যাম্প", "ফ্ল্যাট রিসেট",
    "সেটিংস", "চেহারা", "Sitara প্যালেট", "অডিও ও প্লেব্যাক", "ভাষা", "কীবোর্ড শর্টকাট", "রোমানাইজড উচ্চারণ", "সব বাজান", "নতুন প্লেলিস্ট",
)

fun stringsFor(language: DesktopLanguage): DesktopStrings = if (language == DesktopLanguage.BENGALI) BengaliStrings else EnglishStrings
val LocalDesktopStrings = staticCompositionLocalOf { EnglishStrings }

@Composable
fun SitaraDesktopTheme(settings: SitaraSettings, nowPlaying: Artwork?, language: DesktopLanguage = DesktopLanguage.ENGLISH, content: @Composable () -> Unit) {
    val dark = when (settings.darkMode) { DarkMode.SYSTEM -> isSystemInDarkTheme(); DarkMode.LIGHT -> false; DarkMode.DARK -> true }
    val (scheme, raw) = remember(settings, nowPlaying, dark) { buildDesktopThemeTokens(settings, nowPlaying, dark) }
    @Composable fun anim(c: Color, ms: Int, lbl: String) = animateColorAsState(c, tween(if (settings.reducedMotion) 0 else ms), label = lbl).value
    val accent = anim(raw.accent, 320, "accent")
    val chrome = raw.copy(
        accent = accent, accentSoft = accent.copy(alpha = if (dark) 0.16f else 0.13f),
        stageTop = anim(raw.stageTop, 560, "stageTop"), stageBottom = anim(raw.stageBottom, 560, "stageBottom"), stageAccent = anim(raw.stageAccent, 320, "stageAccent"),
        meshPrimary = anim(raw.meshPrimary, 560, "meshPrimary"), meshSecondary = anim(raw.meshSecondary, 560, "meshSecondary"), meshTertiary = anim(raw.meshTertiary, 560, "meshTertiary"),
    )
    CompositionLocalProvider(LocalDesktopChrome provides chrome, LocalDesktopStrings provides stringsFor(language), LocalDesktopReducedMotion provides settings.reducedMotion) {
        MaterialTheme(scheme.copy(primary = accent, tertiary = accent), Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(12.dp), RoundedCornerShape(18.dp), RoundedCornerShape(24.dp), RoundedCornerShape(28.dp)), DesktopTypography, content)
    }
}

@Composable
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(18.dp), tint: Color = LocalDesktopChrome.current.glassTint, tintAlpha: Float? = null,
    borderWidth: Dp = 0.85.dp, accentHighlight: Color? = null, showSheen: Boolean = true,
): Modifier {
    val chrome = LocalDesktopChrome.current
    val rim = if (accentHighlight != null) {
        Brush.linearGradient(0f to accentHighlight.copy(alpha = if (chrome.isDark) 0.56f else 0.58f), 0.28f to Color.White.copy(alpha = if (chrome.isDark) 0.22f else 0.72f), 0.62f to chrome.glassSpecularMid, 1f to accentHighlight.copy(alpha = if (chrome.isDark) 0.28f else 0.30f))
    } else {
        Brush.linearGradient(0f to chrome.glassSpecularTop.copy(alpha = (chrome.glassSpecularTop.alpha * 1.18f).coerceAtMost(0.95f)), 0.30f to chrome.glassSpecularMid, 0.72f to chrome.glassSpecularMid, 1f to chrome.glassSpecularBottom.copy(alpha = (chrome.glassSpecularBottom.alpha * 1.15f).coerceAtMost(0.85f)))
    }
    val active = showSheen && !chrome.isPureBlack
    val sheenTop = when { !active -> 0f; chrome.isDark -> 0.11f; else -> 0.52f }
    val causticBot = when { !active -> 0f; chrome.isDark -> 0.045f; else -> 0.18f }
    val cornerA = when { !active -> 0f; chrome.isDark -> 0.095f; else -> 0.12f }
    val refrac = accentHighlight ?: chrome.stageAccent
    return clip(shape).background(if (tintAlpha != null) tint.copy(alpha = tintAlpha) else tint).drawWithCache {
        val topSheen = Brush.verticalGradient(0f to Color.White.copy(alpha = sheenTop), 0.28f to Color.White.copy(alpha = sheenTop * 0.25f), 0.76f to Color.Transparent, 1f to Color.White.copy(alpha = causticBot))
        val corner = Brush.radialGradient(listOf(refrac.copy(alpha = cornerA), Color.Transparent), Offset(size.width * 0.14f, 0f), (max(size.width, size.height) * 0.65f).coerceAtLeast(1f))
        val edge = Brush.horizontalGradient(0f to Color.Transparent, 0.24f to Color.White.copy(alpha = if (chrome.isDark) 0.24f else 0.72f), 0.76f to Color.White.copy(alpha = if (chrome.isDark) 0.16f else 0.58f), 1f to Color.Transparent)
        onDrawBehind { if (sheenTop > 0f) { drawRect(topSheen); drawRect(corner); drawLine(edge, Offset(0f, 0.75f), Offset(size.width, 0.75f), 1.1f) } }
    }.border(borderWidth, rim, shape)
}

@Composable
fun LiquidGlass(
    modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(18.dp), tint: Color = LocalDesktopChrome.current.glassTint,
    tintAlpha: Float? = null, borderWidth: Dp = 0.85.dp, accentHighlight: Color? = null, showSheen: Boolean = true,
    vibrancySigmaPx: Float = 24f, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(modifier.liquidGlass(shape, tint, tintAlpha, borderWidth, accentHighlight, showSheen), contentAlignment = contentAlignment) {
        if (showSheen && !chrome.isPureBlack && vibrancySigmaPx > 0f) {
            OpticalGlassBackdropPlate(tint, accentHighlight ?: chrome.meshPrimary, chrome.meshSecondary, chrome.isDark, chrome.isPureBlack, vibrancySigmaPx, Modifier.matchParentSize())
        }
        content()
    }
}

@Composable
private fun rememberArtworkBitmap(url: String?): ImageBitmap? {
    var bitmap by remember(url) { mutableStateOf(url?.let(DesktopArtworkCache::peek)) }
    LaunchedEffect(url) { if (url != null && bitmap == null) bitmap = DesktopArtworkCache.load(url) }
    return bitmap
}

@Composable
fun AtmosphericArtworkMesh(artwork: Artwork?, isPlaying: Boolean, reducedMotion: Boolean, modifier: Modifier = Modifier, intensity: Float = 1f, audioEnergy: Float = 0f) {
    val chrome = LocalDesktopChrome.current
    if (chrome.isPureBlack) { Box(modifier.background(DesktopColors.PureBlack)); return }
    val cover = rememberArtworkBitmap(artwork?.imageUrl)
    val phase = if (reducedMotion) 0.85f else rememberInfiniteTransition(label = "liquidMesh").animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(if (isPlaying) 24_000 else 38_000, easing = LinearEasing), AnimationRepeatMode.Restart), label = "meshPhase").value
    val boost = intensity.coerceIn(0.65f, 1.45f)
    Box(modifier.background(chrome.canvasBg)) {
        SkslAtmosphericMeshCanvas(chrome.canvasBg, chrome.meshPrimary, chrome.meshSecondary, chrome.stageAccent, chrome.meshTertiary, phase, if (isPlaying) audioEnergy else 0f, chrome.isDark, boost, Modifier.fillMaxSize())
        cover?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.38f; scaleY = 1.38f; alpha = (if (chrome.isDark) 0.14f else 0.09f) * boost.coerceAtMost(1.25f) }.blur(84.dp, BlurredEdgeTreatment.Unbounded)) }
    }
}

@Composable
fun SitaraLogoMark(modifier: Modifier = Modifier, color: Color = DesktopColors.CrimsonBright, showOrbitRing: Boolean = false) = Canvas(modifier) {
    val s = min(size.width, size.height); val ox = (size.width - s) / 2f; val oy = (size.height - s) / 2f
    fun m(v: Float, o: Float) = o + ((v - 22f) / 64f) * s
    if (showOrbitRing) {
        drawCircle(color.copy(alpha = 0.24f), s * 0.48f, Offset(size.width / 2f, size.height / 2f), style = Stroke((s * 0.032f).coerceAtLeast(1f)))
        drawCircle(color, (s * 0.055f).coerceAtLeast(1.8f), Offset(size.width / 2f + s * 0.34f, size.height / 2f - s * 0.34f))
    }
    SITARA_STAR_RAYS.forEach { pts ->
        drawPath(Path().apply { moveTo(m(pts[0], ox), m(pts[1], oy)); for (i in 2 until pts.size step 2) lineTo(m(pts[i], ox), m(pts[i + 1], oy)); close() }, color)
    }
}

object DesktopArtworkCache {
    private const val MAX_ENTRIES = 72
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
    private val cache: MutableMap<String, ImageBitmap?> = Collections.synchronizedMap(
        object : LinkedHashMap<String, ImageBitmap?>(MAX_ENTRIES, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?) = size > MAX_ENTRIES },
    )
    fun peek(url: String): ImageBitmap? = synchronized(cache) { cache[url] }
    suspend fun load(url: String): ImageBitmap? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        synchronized(cache) { if (cache.containsKey(url)) return cache[url] }
        return withContext(Dispatchers.IO) {
            runCatching { client.newCall(Request.Builder().url(url).header("User-Agent", "SitaraDesktop/3.0").build()).execute().use { if (it.isSuccessful) ImageIO.read(ByteArrayInputStream(it.body.bytes()))?.toComposeImageBitmap() else null } }.getOrNull()
        }.also { synchronized(cache) { cache[url] = it } }
    }
}

@Composable
fun DesktopArtworkSurface(artwork: Artwork, cornerRadius: Dp, modifier: Modifier = Modifier, showStarEmblem: Boolean = true) {
    val chrome = LocalDesktopChrome.current; val bitmap = rememberArtworkBitmap(artwork.imageUrl)
    val shape = RoundedCornerShape(cornerRadius)
    val paletteColors = remember(artwork.colors) {
        val raw = artwork.colors.map(::Color)
        when { raw.isEmpty() -> listOf(DesktopColors.GlassElevated, DesktopColors.Obsidian); raw.size == 1 -> listOf(raw[0], raw[0].copy(alpha = 0.55f), DesktopColors.Obsidian); else -> raw }
    }
    val rim = Brush.verticalGradient(0f to Color.White.copy(alpha = if (chrome.isDark) 0.28f else 0.72f), 0.38f to Color.White.copy(alpha = if (chrome.isDark) 0.06f else 0.16f), 0.78f to Color.White.copy(alpha = if (chrome.isDark) 0.06f else 0.14f), 1f to Color.White.copy(alpha = if (chrome.isDark) 0.15f else 0.36f))
    Box(modifier.clip(shape).background(Brush.linearGradient(paletteColors))) {
        if (bitmap != null) {
            Image(bitmap, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.24f), Color.Transparent), Offset(size.width * 0.28f, size.height * 0.24f), (size.maxDimension * 0.72f).coerceAtLeast(1f)))
                drawCircle(Color.White.copy(alpha = 0.14f), (size.minDimension * 0.36f).coerceAtLeast(1f), Offset(size.width * 0.76f, size.height * 0.74f), style = Stroke((size.minDimension * 0.018f).coerceAtLeast(1f)))
            }
            if (showStarEmblem) SitaraLogoMark(Modifier.align(Alignment.Center).fillMaxSize(0.42f), Color.White.copy(alpha = 0.20f))
        }
        Box(Modifier.fillMaxSize().border(0.75.dp, rim, shape))
    }
}

@Composable
fun NowPlayingArtworkCard(artwork: Artwork, size: Dp, cornerRadius: Dp, isPlaying: Boolean, modifier: Modifier = Modifier, audioEnergy: Float = 0f, pausedScale: Float = 0.92f) {
    val chrome = LocalDesktopChrome.current; val reducedMotion = LocalDesktopReducedMotion.current
    val rawGlow = remember(artwork.colors, chrome.stageAccent) {
        (artwork.colors.firstOrNull { DesktopArtworkPalette.chroma(it) >= 0.08f } ?: artwork.colors.firstOrNull())?.let {
            DesktopArtworkPalette.toHsl(it).let { (h, s, _) -> Color(DesktopArtworkPalette.fromHsl(h, s.coerceIn(0.48f, 0.88f), 0.54f)) }
        } ?: chrome.stageAccent
    }
    val glowColor by animateColorAsState(rawGlow, tween(if (reducedMotion) 0 else 460), label = "nowPlayingGlow")
    val playScale by animateFloatAsState(if (isPlaying) 1.0f else pausedScale, if (reducedMotion) tween(0) else spring(0.72f, Spring.StiffnessMediumLow), label = "nowPlayingScale")
    val pulse = if (isPlaying && !reducedMotion) audioEnergy.coerceIn(0f, 1f) else 0f
    val shape = RoundedCornerShape(cornerRadius)
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!chrome.isPureBlack) {
            val glowBlur = (size * 0.22f).coerceIn(10.dp, 46.dp); val drop = (size * 0.08f).coerceIn(3.dp, 20.dp)
            Box(Modifier.offset(y = drop).size(size * 0.94f).graphicsLayer { val s = playScale * (1f + pulse * 0.045f); scaleX = s; scaleY = s; alpha = if (isPlaying) 0.56f + pulse * 0.16f else 0.28f }.blur(glowBlur, BlurredEdgeTreatment.Unbounded).background(glowColor, shape))
            Box(Modifier.offset(y = drop * 0.75f).size(size * 0.92f).graphicsLayer { scaleX = playScale; scaleY = playScale; alpha = if (isPlaying) 0.44f else 0.26f }.blur((glowBlur * 0.55f).coerceAtLeast(6.dp), BlurredEdgeTreatment.Unbounded).background(Color.Black, shape))
        }
        DesktopArtworkSurface(artwork, cornerRadius, Modifier.size(size).graphicsLayer { scaleX = playScale; scaleY = playScale })
    }
}

// --- Shared Liquid Glass Primitives & Formatters ---

internal fun Modifier.clickableHand(enabled: Boolean = true, onClick: () -> Unit): Modifier = clickable(enabled = enabled, onClick = onClick).pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
internal fun formatLyricsOffset(ms: Long): String = if (ms == 0L) "0.0s" else String.format(Locale.US, "%+.1fs", ms / 1_000.0)
internal fun formatCountdown(seconds: Int): String = "${seconds / 60}:${"%02d".format(seconds % 60)}"
internal fun CoroutineScope.exportPngWithBanner(controller: DesktopController, okPrefix: String, errPrefix: String, export: () -> NioPath) {
    launch { withContext(Dispatchers.IO) { runCatching(export) }.onSuccess { controller.notifyBanner("$okPrefix: ${it.fileName}") }.onFailure { controller.notifyBanner("$errPrefix: ${it.message ?: "error"}") } }
}

@Composable internal fun rememberHoverState(): Pair<MutableInteractionSource, Boolean> = remember { MutableInteractionSource() }.let { it to it.collectIsHoveredAsState().value }
@Composable internal fun SpaceBetweenRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content)
@Composable internal fun HairlineDivider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(0.5.dp).background(LocalDesktopChrome.current.hairline))
@Composable internal fun OverlineLabel(text: String, color: Color = LocalDesktopChrome.current.textMuted) = Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
@Composable internal fun SingleLineText(text: String, color: Color, size: Float, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) = Text(text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
@Composable internal fun GlassCard(modifier: Modifier = Modifier, cornerRadius: Dp = 20.dp, padding: Dp = 16.dp, spacing: Dp = 12.dp, tint: Color = LocalDesktopChrome.current.cardSurface, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(cornerRadius), tint = tint).padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable internal fun <T> TwoColumnGrid(items: List<T>, rowSpacing: Dp = 10.dp, colSpacing: Dp = 12.dp, cell: @Composable (T, Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(rowSpacing)) {
    items.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(colSpacing)) { pair.forEach { cell(it, Modifier.weight(1f)) }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } }
}
@Composable internal fun <T> ChipStrip(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, scrollable: Boolean = false, spacing: Dp = 8.dp, onSelect: (T) -> Unit) =
    Row(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier, horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { items.forEach { item -> StudioChip(label(item), selected(item)) { onSelect(item) } } }

@Composable
internal fun GlassTextInput(
    value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier,
    fontSize: Float = 14f, fontWeight: FontWeight = FontWeight.Normal, focusRequester: FocusRequester? = null, onSubmit: (() -> Unit)? = null,
) {
    val chrome = LocalDesktopChrome.current
    Box(modifier) {
        if (value.isEmpty()) Text(placeholder, color = chrome.textMuted, fontSize = fontSize.sp)
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = true,
            textStyle = TextStyle(color = chrome.textPrimary, fontSize = fontSize.sp, fontWeight = fontWeight), cursorBrush = SolidColor(chrome.accent),
            modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (onSubmit != null) Modifier.onPreviewKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) { onSubmit(); true } else false } else Modifier),
        )
    }
}

@Composable
internal fun GlassModalShell(
    visible: Boolean, onDismiss: () -> Unit, maxWidth: Dp, scrimAlpha: Float = 0.78f, darkTintAlpha: Float = 0.95f,
    lightTintAlpha: Float = 0.94f, cornerRadius: Dp = 26.dp, accentHighlight: Color? = null, maxHeight: Dp = Dp.Unspecified,
    alignment: Alignment = Alignment.Center, outerModifier: Modifier = Modifier.padding(24.dp), cardModifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    AnimatedVisibility(visible, enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)), exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.97f, animationSpec = tween(130))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)).clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss), contentAlignment = alignment) {
            LiquidGlass(
                modifier = outerModifier.widthIn(max = maxWidth).fillMaxWidth().then(if (maxHeight != Dp.Unspecified) Modifier.heightIn(max = maxHeight) else Modifier).clickable(remember { MutableInteractionSource() }, indication = null) {}.then(cardModifier),
                shape = RoundedCornerShape(cornerRadius),
                tint = if (chrome.isDark) Color(0xFF0E1019).copy(alpha = if (chrome.isPureBlack) 0.98f else darkTintAlpha) else Color.White.copy(alpha = lightTintAlpha),
                accentHighlight = accentHighlight, content = content,
            )
        }
    }
}

@Composable internal fun GlassCloseButton(contentDescription: String, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    Box(Modifier.size(34.dp).clip(CircleShape).background(activeGlassFill).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(DesktopIcons.Close, contentDescription, tint = textSecondary, modifier = Modifier.size(16.dp)) }
}
@Composable internal fun KeycapBadge(text: String, accentText: Boolean = false, bg: Color = LocalDesktopChrome.current.activeGlassFill) = with(LocalDesktopChrome.current) {
    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).border(0.5.dp, hairline, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.5.dp)) {
        Text(text, color = if (accentText) accent else textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
    }
}
@Composable internal fun SmallIconAction(icon: ImageVector, tint: Color, onClick: () -> Unit) {
    val (interaction, hovered) = rememberHoverState()
    Box(Modifier.size(30.dp).clip(CircleShape).background(if (hovered) tint.copy(alpha = 0.10f) else Color.Transparent).hoverable(interaction).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp)) }
}
@Composable internal fun SectionHeader(title: String, subtitle: String? = null) = with(LocalDesktopChrome.current) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp)
        if (subtitle != null) Text(subtitle, color = textMuted, fontSize = 12.sp)
    }
}
@Composable private fun Modifier.pillSurface(filled: Boolean, inactiveTint: Color): Modifier =
    if (filled) clip(PillShape).background(LocalDesktopChrome.current.accent).border(0.75.dp, Color.White.copy(alpha = 0.24f), PillShape) else liquidGlass(PillShape, tint = inactiveTint, showSheen = false)

@Composable internal fun StudioChip(label: String, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    val tint = when { selected && compact -> accent.copy(alpha = 0.22f); selected -> activeGlassFill; compact -> subtleFill(0.07f, 0.65f); else -> cardSurface }
    Box(Modifier.liquidGlass(PillShape, tint = tint, accentHighlight = if (selected) accent else null, showSheen = false).clickableHand(onClick = onClick).padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 5.dp else 6.dp)) {
        Text(label, color = when { selected -> accent; compact -> textSecondary; else -> textPrimary }, fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
@Composable internal fun StudioPillButton(label: String, icon: ImageVector, primary: Boolean, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    val fg = if (primary) onAccent else textPrimary
    Row(Modifier.pillSurface(primary, cardElevated).clickableHand(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp)); Text(label, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}
@Composable internal fun StudioTogglePill(label: String, checked: Boolean, onToggle: () -> Unit) = with(LocalDesktopChrome.current) {
    Row(Modifier.pillSurface(checked, cardSurface).clickableHand(onClick = onToggle).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (checked) onAccent else textMuted))
        Text(label, color = if (checked) onAccent else textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}
@Composable internal fun EmptyStageHint(message: String) = with(LocalDesktopChrome.current) {
    Box(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), tint = cardSurface).padding(24.dp), contentAlignment = Alignment.Center) { Text(message, color = textSecondary, fontSize = 13.sp) }
}

/** Sitara Desktop's geometric 24dp vector icon library (zero stock Material icon dependency). */
object DesktopIcons {
    private fun svgIcon(name: String, d: String, filled: Boolean = false): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
        val nodes = addPathNodes(d)
        if (filled) addPath(nodes, fill = SolidColor(Color.Black)) else addPath(nodes, stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
    }.build()
    private const val HEART_PATH = "M12 20 C8 17 3 13 3 8 C3 3 9 2 12 7 C15 2 21 3 21 8 C21 13 16 17 12 20 Z"
    val Play = svgIcon("play", "M7.4 4.9 C7.4 3.8 8.6 3.1 9.6 3.7 L19.6 10.8 C20.5 11.4 20.5 12.6 19.6 13.2 L9.6 20.3 C8.6 20.9 7.4 20.2 7.4 19.1 Z", true)
    val Pause = svgIcon("pause", "M6.2 5.2 C6.2 4.2 7 3.6 8 3.6 L8.8 3.6 C9.8 3.6 10.6 4.2 10.6 5.2 L10.6 18.8 C10.6 19.8 9.8 20.4 8.8 20.4 L8 20.4 C7 20.4 6.2 19.8 6.2 18.8 Z M13.4 5.2 C13.4 4.2 14.2 3.6 15.2 3.6 L16 3.6 C17 3.6 17.8 4.2 17.8 5.2 L17.8 18.8 C17.8 19.8 17 20.4 16 20.4 L15.2 20.4 C14.2 20.4 13.4 19.8 13.4 18.8 Z", true)
    val Next = svgIcon("next", "M3.6 6.4 C3.6 5.4 4.7 4.8 5.6 5.4 L12.2 10.8 C12.9 11.4 12.9 12.6 12.2 13.2 L5.6 18.6 C4.7 19.2 3.6 18.6 3.6 17.6 Z M12.4 6.4 C12.4 5.4 13.5 4.8 14.4 5.4 L20.6 10.8 C21.3 11.4 21.3 12.6 20.6 13.2 L14.4 18.6 C13.5 19.2 12.4 18.6 12.4 17.6 Z", true)
    val Previous = svgIcon("previous", "M20.4 6.4 C20.4 5.4 19.3 4.8 18.4 5.4 L11.8 10.8 C11.1 11.4 11.1 12.6 11.8 13.2 L18.4 18.6 C19.3 19.2 20.4 18.6 20.4 17.6 Z M11.6 6.4 C11.6 5.4 10.5 4.8 9.6 5.4 L3.4 10.8 C2.7 11.4 2.7 12.6 3.4 13.2 L9.6 18.6 C10.5 19.2 11.6 18.6 11.6 17.6 Z", true)
    val Home = svgIcon("home", "M4 10.5 L12 4 L20 10.5 L20 20 L4 20 Z M10 20 L10 14 L14 14 L14 20")
    val Search = svgIcon("search", "M17 10.5 A6.5 6.5 0 1 1 4 10.5 A6.5 6.5 0 1 1 17 10.5 M15.5 15.5 L20.5 20.5")
    val Library = svgIcon("library", "M5 4 L5 20 M9.5 4 L9.5 20 M14 5 L19.5 19")
    val Playlists = svgIcon("playlists", "M4 6 L15 6 M4 11.5 L15 11.5 M4 17 L10 17 M15 14 L20 17 L15 20 Z")
    val Equaliser = svgIcon("equaliser", "M6 4 L6 12 M6 16 L6 20 M4 12 L8 12 L8 16 L4 16 Z M12 4 L12 6 M12 10 L12 20 M10 6 L14 6 L14 10 L10 10 Z M18 4 L18 14 M18 18 L18 20 M16 14 L20 14 L20 18 L16 18 Z")
    val Settings = svgIcon("settings", "M15 12 A3 3 0 1 1 9 12 A3 3 0 1 1 15 12 M12 3 L12 5.5 M12 18.5 L12 21 M3 12 L5.5 12 M18.5 12 L21 12 M5.6 5.6 L7.4 7.4 M16.6 16.6 L18.4 18.4 M5.6 18.4 L7.4 16.6 M16.6 7.4 L18.4 5.6")
    val Shuffle = svgIcon("shuffle", "M3 7 L7 7 C12 7 12 17 17 17 L21 17 M3 17 L7 17 C12 17 12 7 17 7 L21 7 M18.5 4.5 L21 7 L18.5 9.5 M18.5 14.5 L21 17 L18.5 19.5")
    val Repeat = svgIcon("repeat", "M4 11 L4 9 C4 7.5 5 6.5 6.5 6.5 L19 6.5 M16.5 4 L19 6.5 L16.5 9 M20 13 L20 15 C20 16.5 19 17.5 17.5 17.5 L5 17.5 M7.5 15 L5 17.5 L7.5 20")
    val Lyrics = svgIcon("lyrics", "M4 6 L20 6 M4 11 L16 11 M4 16 L12 16 M18 14 L18 19")
    val Queue = svgIcon("queue", "M4 6 L14 6 M4 11 L14 11 M4 16 L10 16 M16 12 L21 15.5 L16 19 Z")
    val Visualizer = svgIcon("visualizer", "M4 14 L4 10 M8 18 L8 6 M12 20 L12 4 M16 17 L16 7 M20 14 L20 10")
    val Heart = svgIcon("heart", HEART_PATH)
    val HeartFilled = svgIcon("heart_filled", HEART_PATH, true)
    val Volume = svgIcon("volume", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 8.5 A5 5 0 0 1 16 15.5")
    val VolumeMute = svgIcon("volume_mute", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 9 L20.5 15 M20.5 9 L16 15")
    val Fullscreen = svgIcon("fullscreen", "M4 9 L4 4 L9 4 M15 4 L20 4 L20 9 M20 15 L20 20 L15 20 M9 20 L4 20 L4 15")
    val Collapse = svgIcon("collapse", "M9 4 L9 9 L4 9 M20 9 L15 9 L15 4 M15 20 L15 15 L20 15 M4 15 L9 15 L9 20")
    val Add = svgIcon("add", "M12 5 L12 19 M5 12 L19 12")
    val Close = svgIcon("close", "M6 6 L18 18 M18 6 L6 18")
    val Check = svgIcon("check", "M5 12.5 L10 17.5 L19 7")
    val Delete = svgIcon("delete", "M4 7 L20 7 M10 4 L14 4 M6.5 7 L7.5 20 L16.5 20 L17.5 7")
    val Radio = svgIcon("radio", "M14 12 A2 2 0 1 1 10 12 A2 2 0 1 1 14 12 M7.5 7.5 A6.4 6.4 0 0 0 7.5 16.5 M16.5 7.5 A6.4 6.4 0 0 1 16.5 16.5 M4.5 4.5 A10.6 10.6 0 0 0 4.5 19.5 M19.5 4.5 A10.6 10.6 0 0 1 19.5 19.5")
    val Timer = svgIcon("timer", "M19 13 A7 7 0 1 1 5 13 A7 7 0 1 1 19 13 M12 13 L12 9 M10 3 L14 3")
    val PanelRight = svgIcon("panel_right", "M4 5 L20 5 L20 19 L4 19 Z M14.5 5 L14.5 19")
    val Export = svgIcon("export", "M12 15 L12 4 M8 8 L12 4 L16 8 M5 15 L5 19.5 L19 19.5 L19 15")
    val Import = svgIcon("import", "M12 4 L12 15 M8 11 L12 15 L16 11 M5 15 L5 19.5 L19 19.5 L19 15")
    val ArrowUp = svgIcon("arrow_up", "M12 18 L12 6 M7 11 L12 6 L17 11")
    val SignalPath = svgIcon("signal_path", "M3 12 L6.5 12 L9 6 L12.5 18 L15.5 9 L17.5 12 L21 12")
    val Bolt = svgIcon("bolt", "M13 2.5 L5.5 13.2 L11.5 13.2 L10.5 21.5 L18.5 10.8 L12.5 10.8 Z")
    val Mix = svgIcon("mix", "M3.5 16.5 C8.5 16.5 10 7.5 15 7.5 L20.5 7.5 M3.5 7.5 C8.5 7.5 10 16.5 15 16.5 L20.5 16.5")
    val Dna = svgIcon("dna", "M7 3.5 C7 9 17 15 17 20.5 M17 3.5 C17 9 7 15 7 20.5 M8.5 7.5 L15.5 7.5 M8.5 16.5 L15.5 16.5")
}
