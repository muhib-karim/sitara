package app.sitara.music.core.designsystem

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.OklchPalette
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.SurfaceTone

object SitaraSpacing { val Gutter = 20.dp; val Section = 28.dp; val DockBottom = 12.dp; val NavigationHeight = 54.dp; val MiniPlayerHeight = 54.dp; val TouchTarget = 48.dp }
object SitaraRadius { val Cover = 8.dp; val Tile = 14.dp; val Artwork = 20.dp; val Dock = 20.dp }

object SitaraMotion {
    const val FADE_MEDIUM_MS = 250; const val FADE_LONG_MS = 400; const val LYRIC_FOCUS_MS = 220
    fun <T> smooth(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 380f)
    fun <T> fade(durationMs: Int = FADE_MEDIUM_MS): FiniteAnimationSpec<T> = tween(durationMs, easing = CubicBezierEasing(0.2f, 0f, 0f, 1f))
    fun <T> orReduced(reduced: Boolean, spec: FiniteAnimationSpec<T>): FiniteAnimationSpec<T> = if (reduced) snap() else spec
}

val Inter = FontFamily(Font(R.font.inter_regular, FontWeight.Normal), Font(R.font.inter_medium, FontWeight.Medium), Font(R.font.inter_semibold, FontWeight.SemiBold), Font(R.font.inter_bold, FontWeight.Bold))
val InterDisplay = FontFamily(Font(R.font.inter_display_bold, FontWeight.Bold), Font(R.font.inter_display_extrabold, FontWeight.ExtraBold))
private fun display(size: Int, line: Int, track: Float, w: FontWeight = FontWeight.ExtraBold) = TextStyle(fontFamily = InterDisplay, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = track.sp)
private fun body(size: Int, line: Int, w: FontWeight = FontWeight.Normal, track: Float = 0f) = TextStyle(fontFamily = Inter, fontSize = size.sp, lineHeight = line.sp, fontWeight = w, letterSpacing = track.sp)
val LyricStyle = display(31, 37, -0.35f)
val SectionStyle = display(20, 26, -0.3f, FontWeight.Bold)
val TabularMonoStyle = body(12, 16, FontWeight.SemiBold, 0.3f).copy(fontFeatureSettings = "tnum")
val SitaraTypography = Typography(
    displayLarge = display(44, 50, -0.5f), displayMedium = display(38, 44, -0.45f), displaySmall = display(34, 40, -0.4f),
    headlineLarge = display(30, 36, -0.35f), headlineMedium = display(26, 32, -0.3f), headlineSmall = display(22, 28, -0.3f, FontWeight.Bold),
    titleLarge = display(21, 26, -0.25f, FontWeight.Bold), titleMedium = body(16, 22, FontWeight.SemiBold, -0.15f), titleSmall = body(14, 20, FontWeight.SemiBold),
    bodyLarge = body(16, 24), bodyMedium = body(15, 22), bodySmall = body(13, 18, FontWeight.Medium),
    labelLarge = body(13, 18, FontWeight.SemiBold), labelMedium = body(12, 16, FontWeight.SemiBold, 0.2f), labelSmall = body(11, 14, FontWeight.SemiBold, 0.2f),
)

object SitaraColors {
    val Obsidian = Color(0xFF08080A); val ObsidianSurface = Color(0xFF111114); val ObsidianElevated = Color(0xFF18181C)
    val ObsidianHover = Color(0xFF222228); val ObsidianHairline = Color(0xFF232329)
    val Alabaster = Color(0xFFF6F5F2); val AlabasterSurface = Color(0xFFFFFFFF); val AlabasterElevated = Color(0xFFFFFFFF); val AlabasterHairline = Color(0xFFE5E3DD)
    val Saffron = Color(0xFFF2A93B); val SaffronInk = Color(0xFFB45309); val PureEmerald = Color(0xFF2DD4BF); val DspGold = Color(0xFFF2A93B)
    val Stage = Color(0xFF08080A); val StageContent = Color.White; val StageSecondary = Color(0xFFC2C5D0)
}

private val SitaraDark = darkColorScheme(
    primary = Color(0xFFF5F5F7), onPrimary = Color(0xFF08080A), primaryContainer = Color(0xFF24242A), onPrimaryContainer = Color(0xFFF5F5F7),
    secondary = Color(0xFFD8D9DF), onSecondary = Color(0xFF08080A), secondaryContainer = Color(0xFF222228), onSecondaryContainer = Color.White,
    tertiary = Color(0xFFF5F5F7), onTertiary = Color(0xFF08080A), tertiaryContainer = Color(0xFF24242A), onTertiaryContainer = Color(0xFFF5F5F7),
    background = SitaraColors.Obsidian, onBackground = Color.White, surface = SitaraColors.ObsidianSurface, onSurface = Color.White,
    surfaceVariant = SitaraColors.ObsidianElevated, onSurfaceVariant = Color(0xFFA6A9B6), surfaceTint = Color.Transparent,
    surfaceDim = SitaraColors.Obsidian, surfaceBright = SitaraColors.ObsidianHover, surfaceContainerLowest = SitaraColors.Obsidian,
    surfaceContainerLow = SitaraColors.ObsidianSurface, surfaceContainer = SitaraColors.ObsidianElevated, surfaceContainerHigh = SitaraColors.ObsidianElevated, surfaceContainerHighest = SitaraColors.ObsidianHover,
    outline = Color(0xFF7D8291), outlineVariant = SitaraColors.ObsidianHairline, inverseSurface = SitaraColors.Alabaster, inverseOnSurface = Color(0xFF111113), inversePrimary = Color(0xFF111113),
)

private val SitaraLight = lightColorScheme(
    primary = Color(0xFF111113), onPrimary = Color.White, primaryContainer = Color(0xFFEAE8E3), onPrimaryContainer = Color(0xFF111113),
    secondary = Color(0xFF45464D), onSecondary = Color.White, secondaryContainer = Color(0xFFEAE8E3), onSecondaryContainer = Color(0xFF111113),
    tertiary = Color(0xFF111113), onTertiary = Color.White, tertiaryContainer = Color(0xFFEAE8E3), onTertiaryContainer = Color(0xFF111113),
    background = SitaraColors.Alabaster, onBackground = Color(0xFF111113), surface = SitaraColors.AlabasterSurface, onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFF5F4F0), onSurfaceVariant = Color(0xFF5A5B63), surfaceTint = Color.Transparent,
    surfaceDim = Color(0xFFEAE8E3), surfaceBright = SitaraColors.AlabasterElevated, surfaceContainerLowest = SitaraColors.AlabasterElevated,
    surfaceContainerLow = Color(0xFFFAF9F7), surfaceContainer = SitaraColors.Alabaster, surfaceContainerHigh = SitaraColors.AlabasterElevated, surfaceContainerHighest = Color(0xFFF5F4F0),
    outline = Color(0xFF72737A), outlineVariant = SitaraColors.AlabasterHairline, inverseSurface = SitaraColors.ObsidianElevated, inverseOnSurface = Color.White, inversePrimary = Color(0xFFF5F5F7),
)

private val ACCENT_TONES = mapOf(
    AccentColor.SAFFRON to (SitaraColors.Saffron to SitaraColors.SaffronInk), AccentColor.ROSE to (Color(0xFFFF7A9C) to Color(0xFFB0204E)),
    AccentColor.VIOLET to (Color(0xFFB79CFF) to Color(0xFF6B3FD4)), AccentColor.BLUE to (Color(0xFF6EB4FF) to Color(0xFF1F5FBF)),
    AccentColor.TEAL to (Color(0xFF3FD6C2) to Color(0xFF006B60)), AccentColor.GREEN to (Color(0xFF7FD66B) to Color(0xFF2A6E1F)),
)
private val SURFACE_TINTS = mapOf(SurfaceTone.WARM to Color(0xFF8A5A2B), SurfaceTone.COOL to Color(0xFF2B5F8A), SurfaceTone.INK to Color(0xFF3D2B8A), SurfaceTone.GREEN to Color(0xFF2B6B3E))

fun accentTone(accent: AccentColor, dark: Boolean): Color? = ACCENT_TONES[accent]?.let { if (dark) it.first else it.second }
fun surfaceTint(tone: SurfaceTone): Color? = SURFACE_TINTS[tone]

fun sitaraColorScheme(dark: Boolean, pureBlack: Boolean = false, accent: Color? = null, tint: Color? = null): ColorScheme {
    var scheme = if (dark) SitaraDark else SitaraLight
    if (tint != null) scheme = scheme.tinted(tint, dark)
    if (dark && pureBlack) scheme = scheme.copy(background = Color.Black, surface = Color.Black, surfaceContainer = Color.Black)
    val chosen = if (dark && accent == SitaraColors.Saffron && tint == surfaceTint(SurfaceTone.WARM)) Color(0xFFFF981A) else accent
    if (chosen != null) {
        val surfaces = scheme.run { listOf(background, surface, surfaceContainerLow, surfaceContainer, surfaceContainerHigh, surfaceContainerHighest) }.map { it.toArgb() }
        val primary = OklchPalette.readableAccent(chosen.toArgb(), surfaces, dark)
        val ink = Color(OklchPalette.inkOn(primary))
        scheme = scheme.copy(primary = Color(primary), onPrimary = ink, tertiary = Color(primary), onTertiary = ink)
    }
    return scheme
}

private fun ColorScheme.tinted(tint: Color, dark: Boolean): ColorScheme {
    val (h, rawS, _) = OklchPalette.toHsl(tint.toArgb()); val s = rawS.coerceAtMost(if (dark) 0.35f else 0.40f)
    fun t(l: Float) = Color(OklchPalette.fromHsl(h, s, l))
    return if (dark) {
        copy(background = t(0.03f), surface = t(0.07f), surfaceVariant = t(0.13f), surfaceDim = t(0.03f), surfaceBright = t(0.17f), surfaceContainerLowest = t(0.03f), surfaceContainerLow = t(0.07f), surfaceContainer = t(0.09f), surfaceContainerHigh = t(0.13f), surfaceContainerHighest = t(0.17f))
    } else {
        copy(background = t(0.985f), surface = t(0.965f), surfaceVariant = t(0.93f), surfaceDim = t(0.905f), surfaceBright = t(0.985f), surfaceContainerLowest = t(0.985f), surfaceContainerLow = t(0.975f), surfaceContainer = t(0.955f), surfaceContainerHigh = t(0.93f), surfaceContainerHighest = t(0.905f))
    }
}

val LocalArtworkWash = staticCompositionLocalOf { true }
val LocalReducedMotion = staticCompositionLocalOf { false }
val LocalAudioEnergy = compositionLocalOf<() -> Float> { { 0f } }
val LocalSurfaceMaterial = staticCompositionLocalOf { SurfaceMaterial.LIQUID_GLASS }
val LocalAmbientIntensity = staticCompositionLocalOf { 0.75f }

@Composable
fun SitaraTheme(settings: SitaraSettings = SitaraSettings(), nowPlaying: Artwork? = null, dark: Boolean = when (settings.darkMode) { DarkMode.SYSTEM -> isSystemInDarkTheme(); DarkMode.LIGHT -> false; DarkMode.DARK -> true }, content: @Composable () -> Unit) {
    val cover = nowPlaying?.takeIf { settings.accent == AccentColor.ARTWORK || settings.artworkColorsAcrossApp }?.let { rememberArtworkTheme(it, dark) }
    val wallpaper = if (settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) LocalContext.current.let { if (dark) dynamicDarkColorScheme(it) else dynamicLightColorScheme(it) }.primary else null
    val accent = wallpaper ?: when {
        settings.accent == AccentColor.ARTWORK -> cover?.let { Color(it.accent) }
        settings.accent == AccentColor.SAFFRON && settings.surfaceTone == SurfaceTone.NEUTRAL -> null
        else -> accentTone(settings.accent, dark)
    }
    val tint = cover?.takeIf { settings.artworkColorsAcrossApp }?.let { Color(it.backdropTop) } ?: surfaceTint(settings.surfaceTone)
    CompositionLocalProvider(LocalReducedMotion provides settings.reducedMotion, LocalArtworkWash provides !settings.pureBlack, LocalSurfaceMaterial provides settings.surfaceMaterial, LocalAmbientIntensity provides settings.ambientIntensity) {
        MaterialTheme(sitaraColorScheme(dark, settings.pureBlack || settings.surfaceMaterial == SurfaceMaterial.PURE_OLED, accent, tint), Shapes(RoundedCornerShape(8.dp), RoundedCornerShape(14.dp), RoundedCornerShape(20.dp), RoundedCornerShape(20.dp), RoundedCornerShape(20.dp)), SitaraTypography, content)
    }
}
