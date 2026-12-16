package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.Oklch
import app.sitara.music.core.common.OklchPalette
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.SurfaceTone
import java.io.ByteArrayInputStream
import java.nio.file.Path as NioPath
import java.util.Collections
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object DesktopColors {
    val Obsidian = Color(0xFF090A0D); val PureBlack = Color(0xFF000000); val GlassSurface = Color(0xFF111318)
    val GlassElevated = Color(0xFF181B22); val Hairline = Color(0xFF252832); val Alabaster = Color(0xFFFAF9F7)
    val AlabasterSurface = Color(0xFFF2F1EE); val StarlightCream = Color(0xFFFFF8DF); val StarlightGold = Color(0xFFF5B841); val StarlightBronze = Color(0xFFB86B0A); val StarlightGoldInk = Color(0xFF9A5600)
    val PureEmerald = Color(0xFF2DD4BF); val SlateNeutral = Color(0xFF94A3B8)
    val Crimson = Color(0xFFFA2D48); val CrimsonBright = Color(0xFFFB4D63)
    val Saffron = StarlightGold; val SaffronInk = StarlightGoldInk; val StageSecondary = Color(0xFFC6C6D2)
}

internal val PillShape = RoundedCornerShape(999.dp)
internal val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")
internal val SITARA_STAR_RAYS = listOf(floatArrayOf(54f, 25f, 62f, 46f, 64.95f, 47.12f, 36.65f, 58.44f, 25f, 54f, 46f, 46f), floatArrayOf(71.35f, 49.56f, 83f, 54f, 62f, 62f, 54f, 83f, 46f, 62f, 43.05f, 60.88f))

fun desktopAccentTone(accent: AccentColor, dark: Boolean): Color? = when (accent) {
    AccentColor.SAFFRON -> if (dark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk
    AccentColor.ROSE -> Color(if (dark) 0xFFFF7A9C else 0xFFB0204E); AccentColor.VIOLET -> Color(if (dark) 0xFFB79CFF else 0xFF6B3FD4)
    AccentColor.BLUE -> Color(if (dark) 0xFF6EB4FF else 0xFF1F5FBF); AccentColor.TEAL -> Color(if (dark) 0xFF2DD4BF else 0xFF006B60)
    AccentColor.GREEN -> Color(if (dark) 0xFF7FD66B else 0xFF2A6E1F); AccentColor.ARTWORK -> null
}

fun desktopSurfaceTint(tone: SurfaceTone): Color? = when (tone) { SurfaceTone.NEUTRAL -> null; SurfaceTone.WARM -> Color(0xFF8A5A2B); SurfaceTone.COOL -> Color(0xFF2B5F8A); SurfaceTone.INK -> Color(0xFF3D2B8A); SurfaceTone.GREEN -> Color(0xFF2B6B3E) }

fun palettePreviewSwatch(palette: Palette, dark: Boolean): Pair<Color, Color> {
    if (palette == Palette.SITARA) return (if (dark) Color(0xFF16130D) else DesktopColors.AlabasterSurface) to (if (dark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk)
    val accent = desktopAccentTone(palette.accent, dark) ?: DesktopColors.StarlightGold
    val base = desktopSurfaceTint(palette.tone)?.let { t -> OklchPalette.srgbToOklch(t.toArgb()).let { ok -> Color(OklchPalette.oklchToSrgb(if (dark) Oklch(0.18f, ok.c.coerceAtMost(0.08f), ok.h) else Oklch(0.93f, ok.c.coerceAtMost(0.04f), ok.h))) } } ?: if (dark) DesktopColors.GlassSurface else DesktopColors.AlabasterSurface
    return base to accent
}

@Immutable
data class DesktopChromeTokens(
    val isDark: Boolean, val isPureBlack: Boolean, val material: SurfaceMaterial, val ambientIntensity: Float,
    val canvasBg: Color, val sidebarGlass: Color, val panelGlass: Color, val dockGlass: Color,
    val cardSurface: Color, val cardElevated: Color, val hairline: Color, val highlightHairline: Color,
    val accent: Color, val onAccent: Color, val accentSoft: Color, val textPrimary: Color, val textSecondary: Color, val textMuted: Color,
    val stageAccent: Color, val meshPrimary: Color, val meshSecondary: Color, val meshTertiary: Color,
    val glassTint: Color = cardSurface, val glassSpecularTop: Color = Color.White.copy(alpha = 0.24f), val activeGlassFill: Color = Color.White.copy(alpha = 0.12f),
)

internal fun DesktopChromeTokens.subtleFill(darkAlpha: Float = 0.07f, lightAlpha: Float = 0.72f) = if (isDark) Color.White.copy(alpha = darkAlpha) else Color.Black.copy(alpha = (lightAlpha * 0.08f).coerceIn(0.03f, 0.12f))
private fun tintedTriad(tint: Color, dark: Boolean) = OklchPalette.srgbToOklch(tint.toArgb()).let { ok -> val c = ok.c.coerceAtMost(if (dark) 0.06f else 0.03f); val l = if (dark) floatArrayOf(0.11f, 0.15f, 0.20f) else floatArrayOf(0.97f, 0.95f, 0.985f); Triple(Color(OklchPalette.oklchToSrgb(l[0], c, ok.h)), Color(OklchPalette.oklchToSrgb(l[1], c, ok.h)), Color(OklchPalette.oklchToSrgb(l[2], c, ok.h))) }

fun buildDesktopThemeTokens(settings: SitaraSettings, nowPlaying: Artwork?, dark: Boolean): Pair<ColorScheme, DesktopChromeTokens> {
    val okArt = nowPlaying?.let { SitaraNativeCore.extractOklchPalette(it.colors.toIntArray(), dark) }; val okStage = nowPlaying?.let { SitaraNativeCore.extractOklchPalette(it.colors.toIntArray(), true) }
    val tint = okArt?.takeIf { settings.artworkColorsAcrossApp }?.let { Color(it.backdropTop) } ?: desktopSurfaceTint(settings.surfaceTone)
    val pb = dark && (settings.pureBlack || settings.surfaceMaterial == SurfaceMaterial.PURE_OLED); val minMat = settings.surfaceMaterial == SurfaceMaterial.STUDIO_MINIMAL
    fun tri(p: Float, d: Float, l: Float) = when { pb -> p; dark -> d; else -> l }
    val (bg, base, elev) = when { pb -> Triple(DesktopColors.PureBlack, Color(0xFF060709), Color(0xFF101218)); tint != null -> tintedTriad(tint, dark); dark -> Triple(DesktopColors.Obsidian, DesktopColors.GlassSurface, DesktopColors.GlassElevated); else -> Triple(DesktopColors.Alabaster, DesktopColors.AlabasterSurface, Color.White) }
    val surf = if (pb) base else base.copy(alpha = tri(0.96f, if (minMat) 0.90f else 0.56f, 0.78f))
    val cardE = if (pb) elev else elev.copy(alpha = tri(0.98f, if (minMat) 0.94f else 0.68f, 0.90f))
    val hair = if (dark) Color.White.copy(alpha = if (pb) 0.11f else 0.09f) else Color.Black.copy(alpha = 0.09f)
    val sov = if (dark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk
    val rawAcc = when { settings.accent == AccentColor.ARTWORK -> okArt?.let { Color(it.accent) } ?: sov; settings.accent == AccentColor.SAFFRON && settings.surfaceTone == SurfaceTone.NEUTRAL -> sov; else -> desktopAccentTone(settings.accent, dark) ?: sov }
    val readArgb = OklchPalette.readableAccent(rawAcc.toArgb(), listOf(bg, base, elev).map(Color::toArgb), dark)
    val acc = Color(readArgb); val onAcc = Color(OklchPalette.inkOn(readArgb)); val tPri = if (dark) Color(0xFFF7F7F8) else Color(0xFF141418); val tSec = if (dark) Color(0xFFB5B7C2) else Color(0xFF565762)
    val mesh = okArt?.mesh ?: okStage?.mesh ?: intArrayOf(0xFF1D2D58.toInt(), 0xFF4A3516.toInt(), 0xFF281736.toInt(), 0xFF0E111D.toInt())
    fun mc(i: Int, fb: Color) = if (pb) DesktopColors.PureBlack else Color(mesh.getOrElse(i) { fb.toArgb() })
    val baseScheme = if (dark) darkColorScheme(acc, onAcc, background = bg, onBackground = tPri, surface = surf, onSurface = tPri, surfaceVariant = cardE, onSurfaceVariant = tSec, outlineVariant = hair, surfaceTint = Color.Transparent) else lightColorScheme(acc, onAcc, background = bg, onBackground = tPri, surface = surf, onSurface = tPri, surfaceVariant = cardE, onSurfaceVariant = tSec, outlineVariant = hair, surfaceTint = Color.Transparent)
    return baseScheme to DesktopChromeTokens(dark, pb, settings.surfaceMaterial, settings.ambientIntensity.coerceIn(0.35f, 1.40f), bg, base.copy(alpha = tri(0.96f, if (minMat) 0.92f else 0.56f, 0.80f)), base.copy(alpha = tri(0.96f, if (minMat) 0.92f else 0.54f, 0.78f)), elev.copy(alpha = tri(0.96f, if (minMat) 0.95f else 0.68f, 0.88f)), surf, cardE, hair, Color.White.copy(alpha = tri(0.14f, 0.24f, 0.85f)), acc, onAcc, acc.copy(alpha = if (dark) 0.16f else 0.13f), tPri, tSec, if (dark) Color(0xFF7B7E8E) else Color(0xFF787A85), okStage?.let { Color(it.accent) } ?: acc, mc(0, DesktopColors.GlassSurface), mc(1, acc), mc(2, DesktopColors.GlassElevated), surf, Color.White.copy(alpha = tri(0.12f, 0.24f, 0.88f)), if (dark) Color.White.copy(alpha = if (pb) 0.10f else 0.12f) else Color.Black.copy(alpha = 0.07f))
}

private fun st(w: FontWeight, sz: Float, lh: Float, ls: Float = 0f) = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = w, fontSize = sz.sp, lineHeight = lh.sp, letterSpacing = ls.sp)
val DesktopTypography = Typography(displaySmall = st(FontWeight.ExtraBold, 32f, 38f, -0.8f), headlineMedium = st(FontWeight.ExtraBold, 26f, 32f, -0.6f), titleLarge = st(FontWeight.Bold, 20f, 26f, -0.4f), titleMedium = st(FontWeight.SemiBold, 15f, 20f, -0.2f), bodyLarge = st(FontWeight.Normal, 14f, 20f), bodyMedium = st(FontWeight.Medium, 12.5f, 17f), labelMedium = st(FontWeight.SemiBold, 11.5f, 15f, 0.2f))
val LocalDesktopChrome = staticCompositionLocalOf { buildDesktopThemeTokens(SitaraSettings(darkMode = DarkMode.DARK), null, true).second }
val LocalDesktopReducedMotion = staticCompositionLocalOf { false }

enum class DesktopLanguage(val code: String, val nativeLabel: String) {
    ENGLISH("en", "English"),
    BENGALI("bn", "বাংলা"),
    ;

    companion object { fun fromCode(code: String?) = entries.firstOrNull { it.code.equals(code, true) } ?: ENGLISH }
}

@Immutable
data class DesktopStrings(
    val navHome: String, val navSearch: String, val navLibrary: String, val navPlaylists: String, val navEqualizer: String, val navSettings: String,
    val commandTrigger: String, val quickPicks: String, val featuredAlbums: String, val curatedPlaylists: String, val moods: String, val recentlyPlayed: String,
    val searchPlaceholder: String, val recentSearches: String, val likedSongs: String, val savedAlbums: String, val artists: String, val yourPlaylists: String,
    val listeningStats: String, val backupExport: String, val backupImport: String, val lyricsTab: String, val queueTab: String, val visualizerTab: String,
    val shuffle: String, val dedupe: String, val saveAsPlaylist: String, val equalizerTitle: String, val preamp: String, val reset: String,
    val settingsTitle: String, val appearance: String, val palettes: String, val playbackAudio: String, val language: String, val shortcuts: String,
    val transliteration: String, val playAll: String, val createPlaylist: String, val surfaceMaterial: String, val ambientGlow: String,
    val vocalCut: String, val crossfeed: String, val loopAb: String, val harmonic: String,
)

private val EnglishStrings = DesktopStrings("Home", "Search", "Library", "Playlists", "Equalizer", "Settings", "Search · ⌘K", "Quick picks", "Featured albums", "Curated playlists", "Moods & focus", "Recently played", "Search songs, albums, artists, or paste a YouTube link…", "Recent searches", "Liked songs", "Saved albums", "Artists", "Your playlists", "Listening stats", "Export Sitara backup", "Import Sitara backup", "Lyrics", "Up next", "Orbit", "Shuffle", "Dedupe", "Save queue", "10-Band Studio Equalizer", "Preamp", "Reset flat", "Settings", "Appearance", "Sitara palettes", "Audio & playback", "Language", "Keyboard shortcuts", "Romanized transliteration", "Play all", "New playlist", "Surface material", "Ambient shader glow", "Sitara Sing · Vocal cut", "Bauer Crossfeed", "A–B Practice Loop", "Harmonic")
private val BengaliStrings = DesktopStrings("হোম", "খুঁজুন", "লাইব্রেরি", "প্লেলিস্ট", "ইকুয়ালাইজার", "সেটিংস", "খুঁজুন · ⌘K", "দ্রুত পছন্দ", "নির্বাচিত অ্যালবাম", "নির্বাচিত প্লেলিস্ট", "মুড ও ফোকাস", "সম্প্রতি শোনা", "গান, অ্যালবাম, শিল্পী খুঁজুন বা YouTube লিংক দিন…", "সাম্প্রতিক অনুসন্ধান", "পছন্দের গান", "সংরক্ষিত অ্যালবাম", "শিল্পী", "আপনার প্লেলিস্ট", "শোনার পরিসংখ্যান", "ব্যাকআপ এক্সপোর্ট", "ব্যাকআপ ইমপোর্ট", "লিরিকস", "এরপর বাজবে", "অরবিট", "শাফল", "ডুপ্লিকেট সরান", "কিউ সেভ করুন", "১০-ব্যান্ড স্টুডিও ইকুয়ালাইজার", "প্রি-অ্যাম্প", "ফ্ল্যাট রিসেট", "সেটিংস", "চেহারা", "Sitara প্যালেট", "অডিও ও প্লেব্যাক", "ভাষা", "কীবোর্ড শর্টকাট", "রোমানাইজড উচ্চারণ", "সব বাজান", "নতুন প্লেলিস্ট", "সারফেস মেটেরিয়াল", "অ্যাম্বিয়েন্ট উজ্জ্বলতা", "সিতারা সিং · ভোকাল কাট", "বাউয়ার ক্রসফিড", "A–B প্র্যাকটিস লুপ", "হারমোনিক")
fun stringsFor(language: DesktopLanguage) = if (language == DesktopLanguage.BENGALI) BengaliStrings else EnglishStrings
val LocalDesktopStrings = staticCompositionLocalOf { EnglishStrings }

@Composable
fun SitaraDesktopTheme(settings: SitaraSettings, nowPlaying: Artwork?, language: DesktopLanguage = DesktopLanguage.ENGLISH, content: @Composable () -> Unit) {
    val dark = when (settings.darkMode) { DarkMode.SYSTEM -> isSystemInDarkTheme(); DarkMode.LIGHT -> false; DarkMode.DARK -> true }
    val (scheme, raw) = remember(settings, nowPlaying, dark) { buildDesktopThemeTokens(settings, nowPlaying, dark) }
    @Composable fun anim(c: Color, ms: Int, lbl: String) = animateColorAsState(c, tween(if (settings.reducedMotion) 0 else ms), label = lbl).value
    val acc = anim(raw.accent, 320, "accent")
    val chrome = raw.copy(accent = acc, accentSoft = acc.copy(alpha = if (dark) 0.16f else 0.13f), stageAccent = anim(raw.stageAccent, 320, "stageAccent"), meshPrimary = anim(raw.meshPrimary, 560, "meshPrimary"), meshSecondary = anim(raw.meshSecondary, 560, "meshSecondary"), meshTertiary = anim(raw.meshTertiary, 560, "meshTertiary"))
    CompositionLocalProvider(LocalDesktopChrome provides chrome, LocalDesktopStrings provides stringsFor(language), LocalDesktopReducedMotion provides settings.reducedMotion) { MaterialTheme(scheme.copy(primary = acc, tertiary = acc), Shapes(), DesktopTypography, content) }
}

@Composable
fun Modifier.liquidGlass(shape: Shape = RoundedCornerShape(18.dp), tint: Color = LocalDesktopChrome.current.glassTint, tintAlpha: Float? = null, borderWidth: Dp = 0.5.dp, accentHighlight: Color? = null, showSheen: Boolean = true): Modifier {
    val c = LocalDesktopChrome.current; val glass = c.material == SurfaceMaterial.LIQUID_GLASS; val active = showSheen && glass && !c.isPureBlack
    val rim = when { accentHighlight != null -> Brush.verticalGradient(0f to accentHighlight.copy(alpha = 0.52f), 0.35f to Color.White.copy(alpha = if (c.isDark) 0.18f else 0.55f), 1f to accentHighlight.copy(alpha = 0.18f)); glass && !c.isPureBlack -> Brush.verticalGradient(0f to Color.White.copy(alpha = if (c.isDark) 0.24f else 0.85f), 0.22f to Color.White.copy(alpha = if (c.isDark) 0.08f else 0.24f), 1f to c.hairline); else -> SolidColor(c.hairline) }
    return clip(shape).background(if (tintAlpha != null) tint.copy(alpha = tintAlpha) else tint).drawWithCache {
        val sa = when { !active -> 0f; c.isDark -> 0.08f; else -> 0.42f }
        val sheen = Brush.verticalGradient(0f to Color.White.copy(alpha = sa), 0.24f to Color.Transparent)
        val topSpec = Brush.horizontalGradient(0f to Color.Transparent, 0.2f to Color.White.copy(alpha = if (c.isDark) 0.26f else 0.82f), 0.8f to Color.White.copy(alpha = if (c.isDark) 0.18f else 0.65f), 1f to Color.Transparent)
        onDrawBehind { if (sa > 0f) { drawRect(sheen); drawLine(topSpec, Offset(0f, 0.5f), Offset(size.width, 0.5f), 0.6.dp.toPx()) } }
    }.border(borderWidth, rim, shape)
}

@Composable
fun LiquidGlass(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(18.dp), tint: Color = LocalDesktopChrome.current.glassTint, tintAlpha: Float? = null, borderWidth: Dp = 0.5.dp, accentHighlight: Color? = null, showSheen: Boolean = true, vibrancySigmaPx: Float = 24f, contentAlignment: Alignment = Alignment.TopStart, content: @Composable BoxScope.() -> Unit) {
    val c = LocalDesktopChrome.current
    Box(modifier.liquidGlass(shape, tint, tintAlpha, borderWidth, accentHighlight, showSheen), contentAlignment = contentAlignment) {
        if (showSheen && c.material == SurfaceMaterial.LIQUID_GLASS && !c.isPureBlack && vibrancySigmaPx > 0f) OpticalGlassBackdropPlate(tint, accentHighlight ?: c.meshPrimary, c.meshSecondary, c.isDark, c.isPureBlack, vibrancySigmaPx, Modifier.matchParentSize())
        content()
    }
}

@Composable internal fun rememberLoopPhase(durationMs: Int, active: Boolean, fallback: Float): Float = if (LocalDesktopReducedMotion.current || !active) fallback else rememberInfiniteTransition(label = "loopPhase").animateFloat(0f, 1f, infiniteRepeatable(tween(durationMs, easing = LinearEasing), AnimationRepeatMode.Restart), label = "loopPhaseVal").value
@Composable private fun rememberArtworkBitmap(url: String?): ImageBitmap? { var b by remember(url) { mutableStateOf(url?.let(DesktopArtworkCache::peek)) }; LaunchedEffect(url) { if (url != null && b == null) b = DesktopArtworkCache.load(url) }; return b }

@Composable
fun AtmosphericArtworkMesh(artwork: Artwork?, isPlaying: Boolean, reducedMotion: Boolean, modifier: Modifier = Modifier, intensity: Float? = null, audioEnergy: Float = 0f) {
    val c = LocalDesktopChrome.current; if (c.isPureBlack) { Box(modifier.background(DesktopColors.PureBlack)); return }
    val cover = rememberArtworkBitmap(artwork?.imageUrl); val phase = if (reducedMotion) 0.85f else rememberInfiniteTransition(label = "liquidMesh").animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(if (isPlaying) 24_000 else 38_000, easing = LinearEasing), AnimationRepeatMode.Restart), label = "meshPhase").value
    val boost = (intensity ?: c.ambientIntensity).coerceIn(0.35f, 2.20f)
    Box(modifier.background(c.canvasBg)) {
        SkslAtmosphericMeshCanvas(c.canvasBg, c.meshPrimary, c.meshSecondary, c.stageAccent, c.meshTertiary, phase, if (isPlaying) audioEnergy else 0f, c.isDark, boost, Modifier.fillMaxSize())
        cover?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.38f; scaleY = 1.38f; alpha = (if (c.isDark) 0.09f else 0.06f) * boost.coerceAtMost(1.2f) }.blur(84.dp, BlurredEdgeTreatment.Unbounded)) }
    }
}

@Composable
fun SitaraLogoMark(modifier: Modifier = Modifier, color: Color = DesktopColors.StarlightGold, showOrbitRing: Boolean = false) = Canvas(modifier) {
    val s = min(size.width, size.height); val ox = (size.width - s) / 2f; val oy = (size.height - s) / 2f; fun m(v: Float, o: Float) = o + ((v - 22f) / 64f) * s
    val fillBrush = if (color == DesktopColors.StarlightGold) {
        Brush.linearGradient(
            listOf(DesktopColors.StarlightCream, DesktopColors.StarlightGold, DesktopColors.StarlightBronze),
            start = Offset(ox, oy),
            end = Offset(ox + s, oy + s),
        )
    } else {
        SolidColor(color)
    }
    if (showOrbitRing) { drawCircle(color.copy(alpha = 0.28f), s * 0.48f, Offset(size.width / 2f, size.height / 2f), style = Stroke((s * 0.032f).coerceAtLeast(1f))); drawCircle(DesktopColors.StarlightCream, (s * 0.055f).coerceAtLeast(1.8f), Offset(size.width / 2f + s * 0.34f, size.height / 2f - s * 0.34f)) }
    SITARA_STAR_RAYS.forEach { pts -> drawPath(Path().apply { moveTo(m(pts[0], ox), m(pts[1], oy)); for (i in 2 until pts.size step 2) lineTo(m(pts[i], ox), m(pts[i + 1], oy)); close() }, fillBrush) }
}

object DesktopArtworkCache {
    private const val MAX_ENTRIES = 72
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
    private val cache: MutableMap<String, ImageBitmap?> = Collections.synchronizedMap(object : LinkedHashMap<String, ImageBitmap?>(MAX_ENTRIES, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?) = size > MAX_ENTRIES })
    fun peek(url: String): ImageBitmap? = synchronized(cache) { cache[url] }
    suspend fun load(url: String): ImageBitmap? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null; synchronized(cache) { if (cache.containsKey(url)) return cache[url] }
        return withContext(Dispatchers.IO) { runCatching { client.newCall(Request.Builder().url(url).header("User-Agent", "SitaraDesktop/4.0").build()).execute().use { if (it.isSuccessful) ImageIO.read(ByteArrayInputStream(it.body.bytes()))?.toComposeImageBitmap() else null } }.getOrNull() }.also { synchronized(cache) { cache[url] = it } }
    }
}

internal fun editorialStyleIndex(artwork: Artwork, seedHint: String? = null): Int {
    val h = (seedHint?.hashCode() ?: 0) xor artwork.colors.fold(0x811C9DC5.toInt()) { acc, col -> (acc * 16777619) xor col }
    return (abs(h) % 12)
}

@Composable
fun DesktopArtworkSurface(artwork: Artwork, cornerRadius: Dp, modifier: Modifier = Modifier, showStarEmblem: Boolean = true, coverSeed: String? = null) {
    val c = LocalDesktopChrome.current; val bmp = rememberArtworkBitmap(artwork.imageUrl); val shape = RoundedCornerShape(cornerRadius)
    val c0 = remember(artwork.colors) { artwork.colors.firstOrNull()?.let(::Color) ?: DesktopColors.GlassElevated }
    val sec = remember(artwork.colors) { artwork.colors.getOrNull(1)?.let(::Color) ?: DesktopColors.StarlightGold }
    val c2 = remember(artwork.colors, sec) { artwork.colors.getOrNull(2)?.let(::Color) ?: sec.copy(alpha = 0.45f) }
    val cols = remember(c0, c2) { listOf(c2, c0, DesktopColors.Obsidian) }
    val styleIdx = remember(artwork.colors, coverSeed) { editorialStyleIndex(artwork, coverSeed) }
    Box(modifier.clip(shape).background(Brush.linearGradient(cols))) {
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val m = size.minDimension; val ctr = Offset(w / 2f, h / 2f)
                when (styleIdx) {
                    0 -> {
                        drawCircle(Brush.radialGradient(listOf(sec.copy(alpha = 0.38f), Color.Transparent), Offset(w * 0.68f, h * 0.30f), (m * 0.62f).coerceAtLeast(1f)))
                        drawOval(sec.copy(alpha = 0.56f), Offset(w * 0.14f, h * 0.34f), Size(w * 0.72f, h * 0.32f), style = Stroke((m * 0.018f).coerceAtLeast(1f)))
                        drawCircle(DesktopColors.StarlightCream.copy(alpha = 0.90f), (m * 0.065f).coerceAtLeast(2f), Offset(w * 0.76f, h * 0.36f))
                    }
                    1 -> {
                        drawRect(Color.White.copy(alpha = 0.08f), Offset(w * 0.08f, h * 0.08f), Size(w * 0.52f, h * 0.84f))
                        val vc = Offset(w * 0.66f, h * 0.50f); val vr = (m * 0.37f).coerceAtLeast(2f)
                        drawCircle(Color(0xFF0B0C10), vr, vc)
                        listOf(0.55f, 0.72f, 0.88f).forEach { r -> drawCircle(Color.White.copy(alpha = 0.12f), vr * r, vc, style = Stroke((m * 0.008f).coerceAtLeast(0.8f))) }
                        drawCircle(sec, vr * 0.34f, vc); drawCircle(DesktopColors.Obsidian, vr * 0.09f, vc)
                    }
                    2 -> {
                        drawCircle(sec, (m * 0.28f).coerceAtLeast(2f), Offset(w * 0.34f, h * 0.36f))
                        drawPath(Path().apply { moveTo(0f, h * 0.66f); lineTo(w, h * 0.38f); lineTo(w, h); lineTo(0f, h); close() }, DesktopColors.Obsidian)
                        drawLine(Color.White.copy(alpha = 0.34f), Offset(w * 0.08f, h * 0.63f), Offset(w * 0.92f, h * 0.40f), (m * 0.012f).coerceAtLeast(1f))
                    }
                    3 -> {
                        for (row in 0..4) {
                            val y0 = h * (0.30f + row * 0.12f)
                            val wave = Path().apply {
                                moveTo(0f, y0)
                                for (step in 1..10) {
                                    val px = (step / 10f) * w
                                    val py = y0 + sin(step * 0.75 + row * 0.9).toFloat() * h * 0.055f
                                    lineTo(px, py)
                                }
                                lineTo(w, h); lineTo(0f, h); close()
                            }
                            drawPath(wave, (if (row % 2 == 0) sec else c0).copy(alpha = 0.18f + row * 0.08f))
                        }
                    }
                    4 -> {
                        for (i in 0..3) {
                            val rx = w * (0.14f + i * 0.16f); val ry = h * (0.10f + (i % 2) * 0.06f)
                            drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.30f), sec.copy(alpha = 0.38f), Color.Transparent)), Offset(rx, ry), Size(w * 0.22f, h * 0.78f))
                            drawRect(Color.White.copy(alpha = 0.26f), Offset(rx, ry), Size(w * 0.22f, h * 0.78f), style = Stroke((m * 0.008f).coerceAtLeast(0.8f)))
                        }
                    }
                    5 -> {
                        drawArc(Brush.verticalGradient(listOf(DesktopColors.StarlightCream, sec)), 180f, 180f, true, Offset(w * 0.20f, h * 0.26f), Size(w * 0.60f, h * 0.60f))
                        drawRect(DesktopColors.Obsidian.copy(alpha = 0.92f), Offset(0f, h * 0.56f), Size(w, h * 0.44f))
                        for (i in 0..4) { val rw = w * (0.58f - i * 0.09f); drawRect(sec.copy(alpha = 0.52f - i * 0.08f), Offset((w - rw) / 2f, h * (0.61f + i * 0.06f)), Size(rw, (m * 0.018f).coerceAtLeast(1.5f))) }
                    }
                    6 -> {
                        val sw = (m * 0.008f).coerceAtLeast(0.8f)
                        drawRect(Color.White.copy(alpha = 0.22f), Offset(w * 0.10f, h * 0.10f), Size(w * 0.80f, h * 0.80f), style = Stroke(sw))
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(w * 0.10f, h * 0.44f), Offset(w * 0.90f, h * 0.44f), sw)
                        drawLine(Color.White.copy(alpha = 0.22f), Offset(w * 0.52f, h * 0.10f), Offset(w * 0.52f, h * 0.90f), sw)
                        drawRect(sec, Offset(w * 0.14f, h * 0.48f), Size(w * 0.34f, h * 0.36f))
                        drawCircle(Color.White.copy(alpha = 0.88f), (m * 0.09f).coerceAtLeast(2f), Offset(w * 0.72f, h * 0.27f))
                    }
                    7 -> {
                        val ox = w * 0.44f; val oy = h * 0.54f
                        for (i in 1..4) drawCircle(if (i == 3) sec else Color.White.copy(alpha = 0.24f), (m * (0.08f + i * 0.08f)).coerceAtLeast(2f), Offset(ox, oy), style = Stroke((m * if (i == 3) 0.022f else 0.01f).coerceAtLeast(1f)))
                        drawCircle(sec, (m * 0.068f).coerceAtLeast(2f), Offset(w * 0.74f, h * 0.28f))
                    }
                    8 -> {
                        listOf(0.10f to 0.18f, 0.34f to 0.14f, 0.54f to 0.20f, 0.80f to 0.10f).forEachIndexed { idx, (fx, fw) ->
                            drawRect((if (idx == 2) sec else Color.White.copy(alpha = 0.18f)), Offset(w * fx, h * 0.12f), Size(w * fw, h * 0.76f))
                        }
                    }
                    9 -> {
                        drawCircle(Brush.radialGradient(listOf(sec.copy(alpha = 0.75f), c0.copy(alpha = 0.35f), Color.Transparent), ctr, (m * 0.44f).coerceAtLeast(2f)), (m * 0.42f).coerceAtLeast(2f), ctr)
                        drawCircle(Color.White.copy(alpha = 0.28f), (m * 0.26f).coerceAtLeast(2f), ctr, style = Stroke((m * 0.025f).coerceAtLeast(1f)))
                        drawCircle(DesktopColors.Obsidian, (m * 0.13f).coerceAtLeast(2f), ctr)
                    }
                    10 -> {
                        val path = Path().apply { moveTo(0f, h * 0.72f); cubicTo(w * 0.30f, h * 0.18f, w * 0.68f, h * 0.86f, w, h * 0.28f) }
                        drawPath(path, sec, style = Stroke((m * 0.045f).coerceAtLeast(2f), cap = StrokeCap.Round))
                        drawPath(path, Color.White.copy(alpha = 0.50f), style = Stroke((m * 0.012f).coerceAtLeast(1f), cap = StrokeCap.Round))
                        drawCircle(Color.White.copy(alpha = 0.85f), (m * 0.055f).coerceAtLeast(2f), Offset(w * 0.26f, h * 0.26f))
                    }
                    else -> {
                        drawRect(sec.copy(alpha = 0.85f), Offset(w * 0.14f, h * 0.22f), Size(w * 0.48f, h * 0.08f))
                        drawRect(Color.White.copy(alpha = 0.70f), Offset(w * 0.14f, h * 0.35f), Size(w * 0.32f, h * 0.05f))
                        drawCircle(sec.copy(alpha = 0.36f), (m * 0.22f).coerceAtLeast(2f), Offset(w * 0.68f, h * 0.68f))
                        drawCircle(Color.White.copy(alpha = 0.85f), (m * 0.08f).coerceAtLeast(2f), Offset(w * 0.68f, h * 0.68f))
                    }
                }
            }
            if (showStarEmblem && styleIdx == 0) SitaraLogoMark(Modifier.align(Alignment.Center).fillMaxSize(0.28f), DesktopColors.StarlightGold)
        }
        Box(Modifier.fillMaxSize().border(0.6.dp, Brush.verticalGradient(0f to Color.White.copy(alpha = if (c.isDark) 0.22f else 0.64f), 1f to Color.White.copy(alpha = 0.05f)), shape))
    }
}

@Composable
fun NowPlayingArtworkCard(artwork: Artwork, size: Dp, cornerRadius: Dp, isPlaying: Boolean, modifier: Modifier = Modifier, audioEnergy: Float = 0f, pausedScale: Float = 0.92f, coverSeed: String? = null) {
    val c = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current
    val glow by animateColorAsState(remember(artwork.colors) { Color(SitaraNativeCore.extractOklchPalette(artwork.colors.toIntArray(), true).accent) }, tween(if (rm) 0 else 460), label = "nowGlow")
    val sc by animateFloatAsState(if (isPlaying) 1.0f else pausedScale, if (rm) tween(0) else spring(0.72f, Spring.StiffnessMediumLow), label = "nowScale")
    val pulse = if (isPlaying && !rm) audioEnergy.coerceIn(0f, 1f) else 0f
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!c.isPureBlack && size >= 80.dp) RadialGlowDisc(glow, if (isPlaying) 0.34f + pulse * 0.14f else 0.18f, Modifier.size(size * 1.28f).graphicsLayer { val s = sc * (1f + pulse * 0.04f); scaleX = s; scaleY = s })
        DesktopArtworkSurface(artwork, cornerRadius, Modifier.size(size).graphicsLayer { scaleX = sc; scaleY = sc }, coverSeed = coverSeed)
    }
}

@Composable
private fun LiquidGlassCapsuleTrack(fraction: Float, onChange: (Float) -> Unit, onCommit: ((Float) -> Unit)? = null, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark, restingHeight: Dp = 4.dp, activeHeight: Dp = 7.dp, glow: Boolean = false) {
    val rm = LocalDesktopReducedMotion.current; val lc by rememberUpdatedState(onChange); val lcm by rememberUpdatedState(onCommit)
    var dragging by remember { mutableStateOf(false) }; var dragF by remember { mutableFloatStateOf(fraction) }; var wPx by remember { mutableFloatStateOf(1f) }
    val (interaction, hovered) = rememberHoverState(); val active = hovered || dragging; val display = (if (dragging && onCommit != null) dragF else fraction).coerceIn(0f, 1f)
    val barH by animateDpAsState(if (active) activeHeight else restingHeight, if (rm) tween(0) else spring(0.72f, Spring.StiffnessMedium), label = "capsuleH")
    val trackCol = if (darkSurface) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f); val fillCol = if (darkSurface) Color.White.copy(alpha = if (active) 1f else 0.88f) else Color(0xFF141418).copy(alpha = if (active) 0.96f else 0.84f)
    fun frac(x: Float) = (x / wPx).coerceIn(0f, 1f)
    Box(modifier.height(22.dp).hoverable(interaction).pointerHoverIcon(PointerIcon.Hand).onSizeChanged { wPx = it.width.coerceAtLeast(1).toFloat() }.pointerInput(Unit) { detectTapGestures { (lcm ?: lc)(frac(it.x)) } }.pointerInput(Unit) { detectHorizontalDragGestures(onDragStart = { dragging = true; dragF = frac(it.x); if (lcm == null) lc(dragF) }, onHorizontalDrag = { ch, _ -> ch.consume(); dragF = frac(ch.position.x); if (lcm == null) lc(dragF) }, onDragEnd = { lcm?.invoke(dragF); dragging = false }, onDragCancel = { dragging = false }) }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { val w = size.width.coerceAtLeast(1f); val h = barH.toPx().coerceAtLeast(2f); val top = (size.height - h) / 2f; val r = CornerRadius(h / 2f, h / 2f); val fw = (w * display).coerceIn(0f, w); drawRoundRect(trackCol, Offset(0f, top), Size(w, h), r); if (fw > 0.5f) { val cw = fw.coerceIn(min(h, w), w); if (glow && active) { val gp = 3.dp.toPx(); drawRoundRect(fillCol.copy(alpha = 0.25f), Offset(0f, top - gp * 0.45f), Size(cw, h + gp * 0.9f), CornerRadius((h + gp) / 2f)) }; drawRoundRect(fillCol, Offset(0f, top), Size(cw, h), r) } }
    }
}

@Composable fun LiquidGlassScrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark) = durationMs.coerceAtLeast(1L).let { d -> LiquidGlassCapsuleTrack((positionMs.toFloat() / d).coerceIn(0f, 1f), {}, { onSeek((it * d).toLong()) }, modifier, darkSurface, glow = true) }
@Composable fun LiquidGlassCapsuleSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark, restingHeight: Dp = 4.dp, activeHeight: Dp = 7.dp) = LiquidGlassCapsuleTrack(value, onValueChange, null, modifier, darkSurface, restingHeight, activeHeight)

@Composable
fun BorderlessTransportButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White, iconSize: Dp = 20.dp, touchSize: Dp = 38.dp, activeDotColor: Color? = null, badgeText: String? = null) {
    val rm = LocalDesktopReducedMotion.current; val interaction = remember { MutableInteractionSource() }; val hovered by interaction.collectIsHoveredAsState(); val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(when { pressed -> 0.86f; hovered -> 1.13f; else -> 1f }, if (rm) tween(0) else spring(0.58f, Spring.StiffnessMedium), label = "btnScale")
    val halo by animateFloatAsState(when { pressed -> 0.14f; hovered -> 0.08f; else -> 0f }, tween(if (rm) 0 else 130), label = "btnHalo")
    Box(modifier.size(touchSize).clip(CircleShape).background(tint.copy(alpha = halo)).hoverable(interaction).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = if (hovered) tint.copy(alpha = 1f) else tint, modifier = Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale })
        if (badgeText != null) Text(badgeText, color = tint, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
        if (activeDotColor != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(activeDotColor))
    }
}

@Composable
fun WhisperSpectrumBarStrip(spectrum: FloatArray, accent: Color, secondaryAccent: Color, isPlaying: Boolean, modifier: Modifier = Modifier) = Canvas(modifier) {
    val count = spectrum.size.coerceAtLeast(1); val slot = size.width.coerceAtLeast(1f) / count; val barW = (slot * 0.44f).coerceIn(2f, 4.5f)
    for (i in 0 until count) { val amp = if (isPlaying) spectrum[i].coerceIn(0.06f, 1f) else 0.08f; val bh = (size.height * amp).coerceAtLeast(2f); val x = i * slot + (slot - barW) / 2f; val y = size.height - bh; val c = lerp(accent, secondaryAccent, i.toFloat() / count); drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = 0.72f * amp + 0.14f), c.copy(alpha = 0.18f)), y, size.height), Offset(x, y), Size(barW, bh), CornerRadius(barW / 2f)) }
}

@Immutable data class GlassTabItem<T>(val value: T, val label: String, val icon: ImageVector? = null)

@Composable
fun <T> DesktopGlassSegmentedTabs(items: List<GlassTabItem<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 38.dp) {
    if (items.isEmpty()) return
    val c = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current; val idx = items.indexOfFirst { it.value == selected }.coerceAtLeast(0); val n = items.size.toFloat()
    val st by animateFloatAsState(idx / n, if (rm) tween(0) else spring(0.72f, Spring.StiffnessMediumLow), label = "glassLensS")
    val en by animateFloatAsState((idx + 1) / n, if (rm) tween(0) else spring(0.66f, Spring.StiffnessMedium), label = "glassLensE")
    Box(modifier.fillMaxWidth().height(height).liquidGlass(RoundedCornerShape(14.dp), c.cardSurface, showSheen = false).padding(3.dp)) {
        Row(
            Modifier.fillMaxWidth().height(height - 6.dp).drawBehind { val l = minOf(st, en).coerceIn(0f, 1f); val r = maxOf(st, en).coerceIn(l, 1f); val x = l * size.width; val w = ((r - l) * size.width).coerceAtLeast(3.dp.toPx()); val cr = CornerRadius(11.dp.toPx()); val tl = Offset(x, 0f); val sz = Size(w, size.height); drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = if (c.isDark) 0.16f else 0.94f), 1f to c.accent.copy(alpha = if (c.isDark) 0.14f else 0.08f), startY = 0f, endY = size.height), tl, sz, cr); drawRoundRect(Brush.linearGradient(0f to Color.White.copy(alpha = if (c.isDark) 0.28f else 0.90f), 1f to c.accent.copy(alpha = 0.26f), start = tl, end = Offset(x + w, size.height)), tl, sz, cr, style = Stroke(0.7.dp.toPx())) },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { it -> val sel = it.value == selected; Row(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(11.dp)).clickable(remember { MutableInteractionSource() }, null) { onSelect(it.value) }.pointerHoverIcon(PointerIcon.Hand), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) { it.icon?.let { ic -> Icon(ic, it.label, tint = if (sel) c.accent else c.textSecondary, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }; Text(it.label, color = if (sel) c.textPrimary else c.textSecondary, fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold) } }
        }
    }
}

internal fun Modifier.clickableHand(enabled: Boolean = true, onClick: () -> Unit) = clickable(enabled = enabled, onClick = onClick).pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
internal fun formatLyricsOffset(ms: Long) = if (ms == 0L) "0.0s" else String.format(Locale.US, "%+.1fs", ms / 1_000.0)
internal fun formatCountdown(seconds: Int) = "${seconds / 60}:${"%02d".format(seconds % 60)}"
internal fun CoroutineScope.exportPngWithBanner(c: DesktopController, ok: String, err: String, export: () -> NioPath) { launch { withContext(Dispatchers.IO) { runCatching(export) }.onSuccess { c.notifyBanner("$ok: ${it.fileName}") }.onFailure { c.notifyBanner("$err: ${it.message ?: "error"}") } } }
@Composable internal fun rememberHoverState() = remember { MutableInteractionSource() }.let { it to it.collectIsHoveredAsState().value }
@Composable internal fun SpaceBetweenRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content)
@Composable internal fun HairlineDivider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(0.5.dp).background(LocalDesktopChrome.current.hairline))
@Composable internal fun OverlineLabel(text: String, color: Color = LocalDesktopChrome.current.textMuted) = Text(text, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
@Composable internal fun SingleLineText(text: String, color: Color, size: Float, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) = Text(text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
@Composable internal fun StageScrollColumn(spacing: Dp = 20.dp, verticalPadding: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = verticalPadding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable internal fun HorizontalScrollRow(spacing: Dp = 10.dp, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically, content = content)
@Composable internal fun VerticalScrollCol(modifier: Modifier = Modifier, spacing: Dp = 4.dp, content: @Composable ColumnScope.() -> Unit) = Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@OptIn(ExperimentalLayoutApi::class) @Composable internal fun FlowTagWrap(spacing: Dp = 8.dp, centerV: Boolean = false, content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing), verticalArrangement = Arrangement.spacedBy(spacing), itemVerticalAlignment = if (centerV) Alignment.CenterVertically else Alignment.Top, content = { content() })
@Composable internal fun SlideRightPanelVisibility(visible: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(visible, enter = expandHorizontally(tween(220)) + fadeIn(tween(180)), exit = shrinkHorizontally(tween(180)) + fadeOut(tween(140))) { content() }
@Composable internal fun FadeVisibility(visible: Boolean, durationIn: Int = 180, durationOut: Int = 220, modifier: Modifier = Modifier, content: @Composable () -> Unit) = AnimatedVisibility(visible, modifier, enter = fadeIn(tween(durationIn)), exit = fadeOut(tween(durationOut))) { content() }
@Composable internal fun FadeScaleVisibility(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) = AnimatedVisibility(visible, modifier, enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(280)), exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180))) { content() }
@Composable internal fun RadialGlowDisc(color: Color, alpha: Float, modifier: Modifier = Modifier) = Canvas(modifier) { drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent)), size.minDimension * 0.48f) }
@Composable internal fun StageSection(title: String, subtitle: String? = null, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(spacing)) { SectionHeader(title, subtitle); content() }
@Composable internal fun StageTitle(text: String, size: Float = 28f, letterSpacing: Float = -0.6f) = Text(text, color = LocalDesktopChrome.current.textPrimary, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = letterSpacing.sp)
@Composable internal fun GlassCard(modifier: Modifier = Modifier, cornerRadius: Dp = 20.dp, padding: Dp = 16.dp, spacing: Dp = 12.dp, tint: Color = LocalDesktopChrome.current.cardSurface, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(cornerRadius), tint = tint).padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable internal fun <T> TwoColumnGrid(items: List<T>, rowSpacing: Dp = 10.dp, colSpacing: Dp = 12.dp, cell: @Composable (T, Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(rowSpacing)) { items.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(colSpacing)) { pair.forEach { cell(it, Modifier.weight(1f)) }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } } }
@Composable internal fun <T> ChipStrip(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, scrollable: Boolean = false, spacing: Dp = 8.dp, onSelect: (T) -> Unit) = Row(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier, horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { items.forEach { StudioChip(label(it), selected(it)) { onSelect(it) } } }

@Composable
internal fun GlassTextInput(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, fontSize: Float = 14f, fontWeight: FontWeight = FontWeight.Normal, focusRequester: FocusRequester? = null, onSubmit: (() -> Unit)? = null) {
    val c = LocalDesktopChrome.current
    Box(modifier) { if (value.isEmpty()) Text(placeholder, color = c.textMuted, fontSize = fontSize.sp); BasicTextField(value, onValueChange, singleLine = true, textStyle = TextStyle(color = c.textPrimary, fontSize = fontSize.sp, fontWeight = fontWeight), cursorBrush = SolidColor(c.accent), modifier = Modifier.fillMaxWidth().then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier).then(if (onSubmit != null) Modifier.onPreviewKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) { onSubmit(); true } else false } else Modifier)) }
}

@Composable
internal fun GlassModalShell(visible: Boolean, onDismiss: () -> Unit, maxWidth: Dp, scrimAlpha: Float = 0.78f, darkTintAlpha: Float = 0.94f, lightTintAlpha: Float = 0.96f, cornerRadius: Dp = 26.dp, accentHighlight: Color? = null, maxHeight: Dp = Dp.Unspecified, alignment: Alignment = Alignment.Center, outerModifier: Modifier = Modifier.padding(24.dp), cardModifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = LocalDesktopChrome.current
    AnimatedVisibility(visible, enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)), exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.97f, animationSpec = tween(130))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss), contentAlignment = alignment) { LiquidGlass(outerModifier.widthIn(max = maxWidth).fillMaxWidth().then(if (maxHeight != Dp.Unspecified) Modifier.heightIn(max = maxHeight) else Modifier).clickable(remember { MutableInteractionSource() }, null) {}.then(cardModifier), RoundedCornerShape(cornerRadius), if (c.isDark) DesktopColors.GlassSurface.copy(alpha = if (c.isPureBlack) 0.98f else darkTintAlpha) else Color.White.copy(alpha = lightTintAlpha), accentHighlight = accentHighlight, content = content) }
    }
}

@Composable internal fun GlassCloseButton(contentDescription: String, onClick: () -> Unit) = with(LocalDesktopChrome.current) { Box(Modifier.size(34.dp).clip(CircleShape).background(activeGlassFill).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(DesktopIcons.Close, contentDescription, tint = textSecondary, modifier = Modifier.size(16.dp)) } }
@Composable internal fun KeycapBadge(text: String, accentText: Boolean = false, bg: Color = LocalDesktopChrome.current.activeGlassFill) = with(LocalDesktopChrome.current) { Box(Modifier.clip(RoundedCornerShape(6.dp)).background(bg).border(0.5.dp, hairline, RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 2.5.dp)) { Text(text, color = if (accentText) accent else textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) } }
@Composable internal fun SmallIconAction(icon: ImageVector, tint: Color, onClick: () -> Unit) { val (i, h) = rememberHoverState(); Box(Modifier.size(30.dp).clip(CircleShape).background(if (h) tint.copy(alpha = 0.10f) else Color.Transparent).hoverable(i).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp)) } }
@Composable internal fun SectionHeader(title: String, subtitle: String? = null) = with(LocalDesktopChrome.current) { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp); if (subtitle != null) Text(subtitle, color = textMuted, fontSize = 12.sp) } }
@Composable private fun Modifier.pillSurface(filled: Boolean, inactiveTint: Color) = if (filled) clip(PillShape).background(LocalDesktopChrome.current.accent).border(0.6.dp, Color.White.copy(alpha = 0.22f), PillShape) else liquidGlass(PillShape, tint = inactiveTint, showSheen = false)
@Composable internal fun StudioChip(label: String, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) = with(LocalDesktopChrome.current) { val tint = when { selected && compact -> accent.copy(alpha = 0.22f); selected -> activeGlassFill; compact -> subtleFill(0.07f, 0.65f); else -> cardSurface }; Box(Modifier.liquidGlass(PillShape, tint = tint, accentHighlight = if (selected) accent else null, showSheen = false).clickableHand(onClick = onClick).padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 5.dp else 6.dp)) { Text(label, color = when { selected -> accent; compact -> textSecondary; else -> textPrimary }, fontSize = if (compact) 11.sp else 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) } }
@Composable internal fun StudioPillButton(label: String, icon: ImageVector, primary: Boolean, onClick: () -> Unit) = with(LocalDesktopChrome.current) { val fg = if (primary) onAccent else textPrimary; Row(Modifier.pillSurface(primary, cardElevated).clickableHand(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Icon(icon, null, tint = fg, modifier = Modifier.size(14.dp)); Text(label, color = fg, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
@Composable internal fun StudioTogglePill(label: String, checked: Boolean, onToggle: () -> Unit) = with(LocalDesktopChrome.current) { Row(Modifier.pillSurface(checked, cardSurface).clickableHand(onClick = onToggle).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(7.dp).clip(CircleShape).background(if (checked) onAccent else textMuted)); Text(label, color = if (checked) onAccent else textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false) } }
@Composable internal fun EmptyStageHint(message: String) = with(LocalDesktopChrome.current) { Box(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), tint = cardSurface).padding(24.dp), contentAlignment = Alignment.Center) { Text(message, color = textSecondary, fontSize = 13.sp) } }

object DesktopIcons {
    private fun ic(name: String, d: String, fill: Boolean = false) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply { val n = addPathNodes(d); if (fill) addPath(n, fill = SolidColor(Color.Black)) else addPath(n, stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }.build()
    private const val HEART = "M12 20 C8 17 3 13 3 8 C3 3 9 2 12 7 C15 2 21 3 21 8 C21 13 16 17 12 20 Z"
    val Play = ic("play", "M7.4 4.9 C7.4 3.8 8.6 3.1 9.6 3.7 L19.6 10.8 C20.5 11.4 20.5 12.6 19.6 13.2 L9.6 20.3 C8.6 20.9 7.4 20.2 7.4 19.1 Z", true); val Pause = ic("pause", "M6.2 5.2 C6.2 4.2 7 3.6 8 3.6 L8.8 3.6 C9.8 3.6 10.6 4.2 10.6 5.2 L10.6 18.8 C10.6 19.8 9.8 20.4 8.8 20.4 L8 20.4 C7 20.4 6.2 19.8 6.2 18.8 Z M13.4 5.2 C13.4 4.2 14.2 3.6 15.2 3.6 L16 3.6 C17 3.6 17.8 4.2 17.8 5.2 L17.8 18.8 C17.8 19.8 17 20.4 16 20.4 L15.2 20.4 C14.2 20.4 13.4 19.8 13.4 18.8 Z", true)
    val Next = ic("next", "M3.6 6.4 C3.6 5.4 4.7 4.8 5.6 5.4 L12.2 10.8 C12.9 11.4 12.9 12.6 12.2 13.2 L5.6 18.6 C4.7 19.2 3.6 18.6 3.6 17.6 Z M12.4 6.4 C12.4 5.4 13.5 4.8 14.4 5.4 L20.6 10.8 C21.3 11.4 21.3 12.6 20.6 13.2 L14.4 18.6 C13.5 19.2 12.4 18.6 12.4 17.6 Z", true); val Previous = ic("previous", "M20.4 6.4 C20.4 5.4 19.3 4.8 18.4 5.4 L11.8 10.8 C11.1 11.4 11.1 12.6 11.8 13.2 L18.4 18.6 C19.3 19.2 20.4 18.6 20.4 17.6 Z M11.6 6.4 C11.6 5.4 10.5 4.8 9.6 5.4 L3.4 10.8 C2.7 11.4 2.7 12.6 3.4 13.2 L9.6 18.6 C10.5 19.2 11.6 18.6 11.6 17.6 Z", true)
    val Home = ic("home", "M4 10.5 L12 4 L20 10.5 L20 20 L4 20 Z M10 20 L10 14 L14 14 L14 20"); val Search = ic("search", "M17 10.5 A6.5 6.5 0 1 1 4 10.5 A6.5 6.5 0 1 1 17 10.5 M15.5 15.5 L20.5 20.5"); val Library = ic("library", "M5 4 L5 20 M9.5 4 L9.5 20 M14 5 L19.5 19"); val Playlists = ic("playlists", "M4 6 L15 6 M4 11.5 L15 11.5 M4 17 L10 17 M15 14 L20 17 L15 20 Z")
    val Equaliser = ic("equaliser", "M6 4 L6 12 M6 16 L6 20 M4 12 L8 12 L8 16 L4 16 Z M12 4 L12 6 M12 10 L12 20 M10 6 L14 6 L14 10 L10 10 Z M18 4 L18 14 M18 18 L18 20 M16 14 L20 14 L20 18 L16 18 Z"); val Settings = ic("settings", "M15 12 A3 3 0 1 1 9 12 A3 3 0 1 1 15 12 M12 3 L12 5.5 M12 18.5 L12 21 M3 12 L5.5 12 M18.5 12 L21 12 M5.6 5.6 L7.4 7.4 M16.6 16.6 L18.4 18.4 M5.6 18.4 L7.4 16.6 M16.6 7.4 L18.4 5.6")
    val Shuffle = ic("shuffle", "M3 7 L7 7 C12 7 12 17 17 17 L21 17 M3 17 L7 17 C12 17 12 7 17 7 L21 7 M18.5 4.5 L21 7 L18.5 9.5 M18.5 14.5 L21 17 L18.5 19.5"); val Repeat = ic("repeat", "M4 11 L4 9 C4 7.5 5 6.5 6.5 6.5 L19 6.5 M16.5 4 L19 6.5 L16.5 9 M20 13 L20 15 C20 16.5 19 17.5 17.5 17.5 L5 17.5 M7.5 15 L5 17.5 L7.5 20")
    val Lyrics = ic("lyrics", "M4 6 L20 6 M4 11 L16 11 M4 16 L12 16 M18 14 L18 19"); val Queue = ic("queue", "M4 6 L14 6 M4 11 L14 11 M4 16 L10 16 M16 12 L21 15.5 L16 19 Z"); val Visualizer = ic("visualizer", "M4 14 L4 10 M8 18 L8 6 M12 20 L12 4 M16 17 L16 7 M20 14 L20 10"); val Heart = ic("heart", HEART); val HeartFilled = ic("heart_filled", HEART, true)
    val Volume = ic("volume", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 8.5 A5 5 0 0 1 16 15.5"); val VolumeMute = ic("volume_mute", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 9 L20.5 15 M20.5 9 L16 15"); val Fullscreen = ic("fullscreen", "M4 9 L4 4 L9 4 M15 4 L20 4 L20 9 M20 15 L20 20 L15 20 M9 20 L4 20 L4 15"); val Collapse = ic("collapse", "M9 4 L9 9 L4 9 M20 9 L15 9 L15 4 M15 20 L15 15 L20 15 M4 15 L9 15 L9 20")
    val Add = ic("add", "M12 5 L12 19 M5 12 L19 12"); val Close = ic("close", "M6 6 L18 18 M18 6 L6 18"); val Check = ic("check", "M5 12.5 L10 17.5 L19 7"); val Delete = ic("delete", "M4 7 L20 7 M10 4 L14 4 M6.5 7 L7.5 20 L16.5 20 L17.5 7"); val Radio = ic("radio", "M14 12 A2 2 0 1 1 10 12 A2 2 0 1 1 14 12 M7.5 7.5 A6.4 6.4 0 0 0 7.5 16.5 M16.5 7.5 A6.4 6.4 0 0 1 16.5 16.5")
    val Timer = ic("timer", "M19 13 A7 7 0 1 1 5 13 A7 7 0 1 1 19 13 M12 13 L12 9 M10 3 L14 3"); val PanelRight = ic("panel_right", "M4 5 L20 5 L20 19 L4 19 Z M14.5 5 L14.5 19"); val Export = ic("export", "M12 15 L12 4 M8 8 L12 4 L16 8 M5 15 L5 19.5 L19 19.5 L19 15"); val Import = ic("import", "M12 4 L12 15 M8 11 L12 15 L16 11 M5 15 L5 19.5 L19 19.5 L19 15")
    val ArrowUp = ic("arrow_up", "M12 18 L12 6 M7 11 L12 6 L17 11"); val SignalPath = ic("signal_path", "M3 12 L6.5 12 L9 6 L12.5 18 L15.5 9 L17.5 12 L21 12"); val Mix = ic("mix", "M3.5 16.5 C8.5 16.5 10 7.5 15 7.5 L20.5 7.5 M3.5 7.5 C8.5 7.5 10 16.5 15 16.5 L20.5 16.5"); val Dna = ic("dna", "M7 3.5 C7 9 17 15 17 20.5 M17 3.5 C17 9 7 15 7 20.5 M8.5 7.5 L15.5 7.5 M8.5 16.5 L15.5 16.5")
    val More = ic("more", "M6.5 12 A1.5 1.5 0 1 1 3.5 12 A1.5 1.5 0 1 1 6.5 12 M13.5 12 A1.5 1.5 0 1 1 10.5 12 A1.5 1.5 0 1 1 13.5 12 M20.5 12 A1.5 1.5 0 1 1 17.5 12 A1.5 1.5 0 1 1 20.5 12", true)
}
