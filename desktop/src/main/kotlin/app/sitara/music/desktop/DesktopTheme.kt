package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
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
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserSettings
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

object DesktopColors {
    val Obsidian = Color(0xFF0E0F12)
    val ObsidianRail = Color(0xFF131417)
    val PureBlack = Color(0xFF000000)
    val GlassSurface = Color(0xFF181A1F)
    val GlassElevated = Color(0xFF1F2229)
    val Hairline = Color(0xFF2B2E36)
    val Alabaster = Color(0xFFFBF9F5)
    val AlabasterSurface = Color(0xFFFFFFFF)
    val AlabasterRail = Color(0xFFF3F1EC)
    val AlabasterHairline = Color(0xFFE5E2DA)
    val IvoryPrimary = Color(0xFFF5F5F7)
    val CarbonInk = Color(0xFF111113)
    val StarlightCream = Color(0xFFFFF8DF)
    val StarlightGold = Color(0xFFF6CA70)
    val StarlightBronze = Color(0xFFB86B0A)
    val StarlightGoldInk = Color(0xFFA86416)
    val PureEmerald = Color(0xFF22C58B)
    val PureEmeraldInk = Color(0xFF15803D)
    val SlateNeutral = Color(0xFF94A3B8)
    val Crimson = Color(0xFFFA2D48)
    val CrimsonBright = Color(0xFFFB4D63)
    val Saffron = StarlightGold
    val SaffronInk = StarlightGoldInk
    val StageSecondary = Color(0xFFC6C6D2)
}

internal val PillShape = RoundedCornerShape(999.dp)
internal val TabularNumStyle = TextStyle(fontFeatureSettings = "tnum")
internal val StudioEasing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
internal fun <T> studioTween(rm: Boolean, ms: Int = 160) = tween<T>(if (rm) 0 else ms, easing = StudioEasing)

fun desktopAccentTone(accent: AccentColor, dark: Boolean): Color? = when (accent) {
    AccentColor.SAFFRON -> if (dark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk
    AccentColor.ROSE -> Color(if (dark) 0xFFFF7A9C else 0xFFB0204E)
    AccentColor.VIOLET -> Color(if (dark) 0xFFB79CFF else 0xFF6B3FD4)
    AccentColor.BLUE -> Color(if (dark) 0xFF6EB4FF else 0xFF1F5FBF)
    AccentColor.TEAL -> Color(if (dark) 0xFF22C58B else 0xFF006B60)
    AccentColor.GREEN -> Color(if (dark) 0xFF7FD66B else 0xFF2A6E1F)
    AccentColor.ARTWORK -> null
}

fun desktopSurfaceTint(tone: SurfaceTone): Color? = when (tone) {
    SurfaceTone.NEUTRAL -> null
    SurfaceTone.WARM -> Color(0xFF8A5A2B)
    SurfaceTone.COOL -> Color(0xFF2B5F8A)
    SurfaceTone.INK -> Color(0xFF3D2B8A)
    SurfaceTone.GREEN -> Color(0xFF2B6B3E)
}

fun palettePreviewSwatch(palette: Palette, dark: Boolean): Pair<Color, Color> {
    if (palette == Palette.SITARA) {
        return (if (dark) DesktopColors.GlassSurface else DesktopColors.AlabasterSurface) to
            (if (dark) DesktopColors.IvoryPrimary else DesktopColors.CarbonInk)
    }
    val accent = desktopAccentTone(palette.accent, dark) ?: DesktopColors.StarlightGold
    val base = desktopSurfaceTint(palette.tone)?.let { t ->
        OklchPalette.srgbToOklch(t.toArgb()).let { ok ->
            Color(OklchPalette.oklchToSrgb(if (dark) Oklch(0.16f, ok.c.coerceAtMost(0.06f), ok.h) else Oklch(0.93f, ok.c.coerceAtMost(0.03f), ok.h)))
        }
    } ?: if (dark) DesktopColors.GlassSurface else DesktopColors.AlabasterSurface
    return base to accent
}

@Immutable
data class DesktopChromeTokens(
    val isDark: Boolean,
    val isPureBlack: Boolean,
    val material: SurfaceMaterial,
    val ambientIntensity: Float,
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
    val stageAccent: Color,
    val meshPrimary: Color,
    val meshSecondary: Color,
    val meshTertiary: Color,
    val glassTint: Color = cardSurface,
    val glassSpecularTop: Color = Color.White.copy(alpha = 0.24f),
    val activeGlassFill: Color = Color.White.copy(alpha = 0.10f),
    val primaryControl: Color = if (isDark) DesktopColors.IvoryPrimary else DesktopColors.CarbonInk,
    val onPrimaryControl: Color = if (isDark) DesktopColors.Obsidian else Color.White,
    val signalGold: Color = if (isDark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk,
    val pureColor: Color = if (isDark) DesktopColors.PureEmerald else DesktopColors.PureEmeraldInk,
    val structuralHairline: Color = if (isDark) DesktopColors.Hairline else DesktopColors.AlabasterHairline,
    val stageBg: Color = canvasBg,
)

internal fun DesktopChromeTokens.subtleFill(darkAlpha: Float = 0.06f, lightAlpha: Float = 0.72f) =
    if (isDark) Color.White.copy(alpha = darkAlpha) else Color.Black.copy(alpha = (lightAlpha * 0.07f).coerceIn(0.03f, 0.10f))

private fun tintedTriad(tint: Color, dark: Boolean) = OklchPalette.srgbToOklch(tint.toArgb()).let { ok ->
    val c = ok.c.coerceAtMost(if (dark) 0.018f else 0.012f)
    val l = if (dark) floatArrayOf(0.165f, 0.215f, 0.250f) else floatArrayOf(0.978f, 0.996f, 0.955f)
    Triple(
        Color(OklchPalette.oklchToSrgb(l[0], c, ok.h)),
        Color(OklchPalette.oklchToSrgb(l[1], c, ok.h)),
        Color(OklchPalette.oklchToSrgb(l[2], c, ok.h)),
    )
}

fun buildDesktopThemeTokens(settings: SitaraSettings, nowPlaying: Artwork?, dark: Boolean): Pair<ColorScheme, DesktopChromeTokens> {
    val okArt = nowPlaying?.let { SitaraNativeCore.extractOklchPalette(it.colors.toIntArray(), dark) }
    val okStage = nowPlaying?.let { SitaraNativeCore.extractOklchPalette(it.colors.toIntArray(), true) }
    val tint = desktopSurfaceTint(settings.surfaceTone) ?: okArt?.takeIf { settings.artworkColorsAcrossApp }?.let { Color(it.backdropTop) }
    val pb = dark && (settings.pureBlack || settings.surfaceMaterial == SurfaceMaterial.PURE_OLED)
    val minMat = settings.surfaceMaterial == SurfaceMaterial.STUDIO_MINIMAL
    val (bg, base, elev) = when {
        pb -> Triple(DesktopColors.PureBlack, Color(0xFF070709), Color(0xFF111114))
        tint != null -> tintedTriad(tint, dark)
        dark -> Triple(DesktopColors.Obsidian, DesktopColors.GlassSurface, DesktopColors.GlassElevated)
        else -> Triple(DesktopColors.Alabaster, DesktopColors.AlabasterSurface, DesktopColors.AlabasterRail)
    }
    val surf = if (pb || tint == null) base else base.copy(alpha = if (dark) (if (minMat) 0.94f else 0.88f) else 0.94f)
    val cardE = if (pb || tint == null) elev else elev.copy(alpha = if (dark) (if (minMat) 0.96f else 0.92f) else 0.96f)
    val structHair = when {
        pb -> Color.White.copy(alpha = 0.11f)
        dark -> DesktopColors.Hairline
        else -> DesktopColors.AlabasterHairline
    }
    val neutralPrimary = if (dark) DesktopColors.IvoryPrimary else DesktopColors.CarbonInk
    val rawAcc = when {
        settings.accent == AccentColor.ARTWORK -> okArt?.let { Color(it.accent) } ?: neutralPrimary
        settings.accent == AccentColor.SAFFRON && settings.surfaceTone == SurfaceTone.NEUTRAL -> neutralPrimary
        else -> desktopAccentTone(settings.accent, dark) ?: neutralPrimary
    }
    val readArgb = OklchPalette.readableAccent(rawAcc.toArgb(), listOf(bg, base, elev).map(Color::toArgb), dark)
    val acc = Color(readArgb)
    val onAcc = Color(OklchPalette.inkOn(readArgb))
    val tPri = if (dark) DesktopColors.IvoryPrimary else DesktopColors.CarbonInk
    val tSec = if (dark) Color(0xFFA8AAB4) else Color(0xFF5A5C66)
    val tMut = if (dark) Color(0xFF8C8E98) else Color(0xFF6E707A)
    val mesh = okArt?.mesh ?: okStage?.mesh ?: intArrayOf(0xFF131417.toInt(), 0xFF181A1F.toInt(), 0xFF101116.toInt(), 0xFF0E0F12.toInt())
    fun mc(i: Int, fb: Color): Color {
        if (pb) return DesktopColors.PureBlack
        val rawMesh = Color(mesh.getOrElse(i) { fb.toArgb() })
        return if (dark) lerp(DesktopColors.GlassSurface, rawMesh, 0.36f) else lerp(DesktopColors.AlabasterSurface, rawMesh, 0.28f)
    }
    val railBg = when { pb -> Color(0xFF070709); dark -> DesktopColors.ObsidianRail; else -> DesktopColors.AlabasterRail }
    val panelBg = when { pb -> Color(0xFF070709); dark -> DesktopColors.ObsidianRail; else -> DesktopColors.AlabasterSurface }
    val dockBg = when { pb -> Color(0xFF070709); dark -> DesktopColors.ObsidianRail; else -> DesktopColors.AlabasterSurface }
    val stageBg = when { pb -> DesktopColors.PureBlack; tint != null -> bg.copy(alpha = if (dark) (if (minMat) 0.96f else 0.86f) else 0.92f); else -> bg }
    val scheme = if (dark) {
        darkColorScheme(acc, onAcc, background = bg, onBackground = tPri, surface = surf, onSurface = tPri, surfaceVariant = cardE, onSurfaceVariant = tSec, outlineVariant = structHair, surfaceTint = Color.Transparent)
    } else {
        lightColorScheme(acc, onAcc, background = bg, onBackground = tPri, surface = surf, onSurface = tPri, surfaceVariant = cardE, onSurfaceVariant = tSec, outlineVariant = structHair, surfaceTint = Color.Transparent)
    }
    return scheme to DesktopChromeTokens(
        isDark = dark,
        isPureBlack = pb,
        material = settings.surfaceMaterial,
        ambientIntensity = settings.ambientIntensity.coerceIn(0.35f, 1.40f),
        canvasBg = bg,
        sidebarGlass = railBg,
        panelGlass = panelBg,
        dockGlass = dockBg,
        cardSurface = surf,
        cardElevated = cardE,
        hairline = structHair,
        highlightHairline = Color.White.copy(alpha = if (pb) {
            0.14f
        } else if (dark) {
            0.18f
        } else {
            0.85f
        }),
        accent = acc,
        onAccent = onAcc,
        accentSoft = acc.copy(alpha = if (dark) 0.14f else 0.10f),
        textPrimary = tPri,
        textSecondary = tSec,
        textMuted = tMut,
        stageAccent = okStage?.let { Color(it.accent) } ?: DesktopColors.StarlightGold,
        meshPrimary = mc(0, DesktopColors.GlassSurface),
        meshSecondary = mc(1, DesktopColors.GlassElevated),
        meshTertiary = mc(2, DesktopColors.Obsidian),
        glassTint = surf,
        glassSpecularTop = Color.White.copy(alpha = if (pb) {
            0.10f
        } else if (dark) {
            0.14f
        } else {
            0.85f
        }),
        activeGlassFill = if (dark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f),
        primaryControl = neutralPrimary,
        onPrimaryControl = if (dark) DesktopColors.Obsidian else Color.White,
        signalGold = if (dark) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk,
        pureColor = if (dark) DesktopColors.PureEmerald else DesktopColors.PureEmeraldInk,
        structuralHairline = structHair,
        stageBg = stageBg,
    )
}

private fun st(w: FontWeight, sz: Float, lh: Float, ls: Float = 0f) =
    TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = w, fontSize = sz.sp, lineHeight = lh.sp, letterSpacing = ls.sp)

val DesktopTypography = Typography(
    displaySmall = st(FontWeight.ExtraBold, 32f, 38f, -0.8f),
    headlineMedium = st(FontWeight.ExtraBold, 26f, 32f, -0.6f),
    titleLarge = st(FontWeight.Bold, 20f, 26f, -0.4f),
    titleMedium = st(FontWeight.SemiBold, 15f, 20f, -0.2f),
    bodyLarge = st(FontWeight.Normal, 14f, 20f),
    bodyMedium = st(FontWeight.Medium, 12.5f, 17f),
    labelMedium = st(FontWeight.SemiBold, 11.5f, 15f, 0.2f),
)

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
    val isBengali: Boolean,
    val navHome: String, val navSearch: String, val navLibrary: String, val navPlaylists: String, val navEqualizer: String, val navSettings: String,
    val commandTrigger: String, val quickPicks: String, val featuredAlbums: String, val curatedPlaylists: String, val moods: String, val recentlyPlayed: String,
    val searchPlaceholder: String, val recentSearches: String, val likedSongs: String, val savedAlbums: String, val artists: String, val yourPlaylists: String,
    val listeningStats: String, val backupExport: String, val backupImport: String, val lyricsTab: String, val queueTab: String, val visualizerTab: String,
    val shuffle: String, val dedupe: String, val saveAsPlaylist: String, val equalizerTitle: String, val preamp: String, val reset: String,
    val settingsTitle: String, val appearance: String, val palettes: String, val playbackAudio: String, val language: String, val shortcuts: String,
    val transliteration: String, val playAll: String, val createPlaylist: String, val surfaceMaterial: String, val ambientGlow: String,
    val vocalCut: String, val crossfeed: String, val loopAb: String, val harmonic: String,
    val quickAccess: String, val quickLiked: String, val quickLocal: String, val quickStats: String, val quickTvMode: String,
    val emptySidebarPlaylists: String, val playlistNameHint: String, val savePlaylist: String,
    val syncingShelves: String, val tracksReadySuffix: String, val quickPicksSub: String, val heroNowPlaying: String, val heroFeaturedTrack: String,
    val actionPlay: String, val actionPause: String, val actionCinema: String, val actionLike: String,
    val actionPrevious: String, val actionNext: String, val actionRepeat: String, val actionMute: String, val actionTogglePanel: String,
    val studioTitle: String, val selectTrackHint: String,
    val onLabel: String, val offLabel: String, val pureLabel: String,
    val themeMode: String, val themeModeSub: String, val themeDark: String, val themeLight: String, val themeSystem: String,
    val surfaceMaterialSub: String, val ambientGlowSub: String,
    val dynamicArtwork: String, val dynamicArtworkSub: String, val reducedMotion: String, val reducedMotionSub: String,
    val streamingQuality: String, val streamingQualitySub: String, val pureBypassTitle: String, val pureBypassSub: String,
    val automixTitle: String, val automixSub: String, val crossfadeTitle: String, val crossfadeSubSuffix: String,
    val transliterationSub: String, val sponsorBlockTitle: String, val sponsorBlockSub: String,
    val discordRpcTitle: String, val discordRpcSub: String,
    val languageAndBackup: String, val languageSub: String, val backupTitle: String, val backupSub: String,
    val keySpace: String, val keyEsc: String,
    val shortcutPlayPause: String, val shortcutCommandPalette: String, val shortcutTvMode: String, val shortcutSeek: String,
    val shortcutLyrics: String, val shortcutUpNext: String, val shortcutEqualizer: String, val shortcutCinema: String,
    val shortcutShuffle: String, val shortcutRepeat: String, val shortcutMute: String, val shortcutDismiss: String,
) {
    fun resolverLabel(status: ResolverStatus): String = if (!isBengali) {
        status.label
    } else {
        when (status) {
            ResolverStatus.CONNECTING -> "সংযুক্ত হচ্ছে…"
            ResolverStatus.LIVE_YOUTUBE -> "YouTube Music লাইভ"
            ResolverStatus.OFFLINE_DEMO -> "অফলাইন স্টুডিও ক্যাটালগ"
        }
    }

    fun backendLabel(kind: AudioBackendKind): String = if (!isBengali) {
        kind.label
    } else {
        when (kind) {
            AudioBackendKind.FFPLAY -> "FFplay নেটিভ"
            AudioBackendKind.MPV -> "MPV নেটিভ"
            AudioBackendKind.VLC -> "VLC নেটিভ"
            AudioBackendKind.SIMULATION -> "স্টুডিও ক্লক"
        }
    }

    fun materialLabel(m: SurfaceMaterial): String = if (!isBengali) {
        m.label
    } else {
        when (m) {
            SurfaceMaterial.LIQUID_GLASS -> "লিকুইড গ্লাস"
            SurfaceMaterial.STUDIO_MINIMAL -> "স্টুডিও মিনিমাল"
            SurfaceMaterial.PURE_OLED -> "পিওর OLED"
        }
    }

    fun paletteLabel(p: Palette): String = if (!isBengali) {
        p.label
    } else {
        when (p) {
            Palette.SITARA -> "সিতারা"
            Palette.SAFFRON_DUSK -> "জাফরান গোধূলি"
            Palette.LOTUS -> "পদ্ম"
            Palette.INDIGO_INK -> "নীল কালি"
            Palette.HARBOUR -> "বন্দর"
            Palette.MONSOON -> "বর্ষা"
            Palette.TEA_GARDEN -> "চা বাগান"
        }
    }

    fun audioQualityLabel(q: AudioQuality): String = if (!isBengali) {
        q.label
    } else {
        when (q) {
            AudioQuality.AUTO -> "স্বয়ংক্রিয়"
            AudioQuality.HIGH -> "উচ্চ"
            AudioQuality.NORMAL -> "স্বাভাবিক"
            AudioQuality.DATA_SAVER -> "ডেটা সাশ্রয়"
        }
    }
}

private val EnglishStrings = DesktopStrings(
    isBengali = false,
    navHome = "Home", navSearch = "Search", navLibrary = "Library", navPlaylists = "Playlists", navEqualizer = "Equalizer", navSettings = "Settings",
    commandTrigger = "Search · ⌘K", quickPicks = "Quick picks", featuredAlbums = "Featured albums", curatedPlaylists = "Curated playlists", moods = "Moods & focus", recentlyPlayed = "Recently played",
    searchPlaceholder = "Search songs, albums, artists, or paste a YouTube link…", recentSearches = "Recent searches", likedSongs = "Liked songs", savedAlbums = "Saved albums", artists = "Artists", yourPlaylists = "Your playlists",
    listeningStats = "Listening stats", backupExport = "Export Sitara backup", backupImport = "Import Sitara backup", lyricsTab = "Lyrics", queueTab = "Up next", visualizerTab = "Orbit",
    shuffle = "Shuffle", dedupe = "Dedupe", saveAsPlaylist = "Save queue", equalizerTitle = "Equalizer", preamp = "Preamp", reset = "Reset",
    settingsTitle = "Settings", appearance = "Appearance", palettes = "Sitara palettes", playbackAudio = "Audio & playback", language = "Language", shortcuts = "Keyboard shortcuts",
    transliteration = "Romanized transliteration", playAll = "Play all", createPlaylist = "New playlist", surfaceMaterial = "Surface material", ambientGlow = "Ambient shader glow",
    vocalCut = "Vocal reduction", crossfeed = "Crossfeed", loopAb = "A–B loop", harmonic = "Harmonic",
    quickAccess = "Quick access", quickLiked = "Liked", quickLocal = "Local", quickStats = "Stats", quickTvMode = "TV Mode",
    emptySidebarPlaylists = "Tap + to create a playlist or save any queue.", playlistNameHint = "Playlist name…", savePlaylist = "Save playlist",
    syncingShelves = "Syncing live shelves…", tracksReadySuffix = "tracks ready", quickPicksSub = "Curated selections & recent plays", heroNowPlaying = "Now playing", heroFeaturedTrack = "Featured track",
    actionPlay = "Play", actionPause = "Pause", actionCinema = "Cinema", actionLike = "Like",
    actionPrevious = "Previous", actionNext = "Next", actionRepeat = "Repeat", actionMute = "Mute", actionTogglePanel = "Toggle Context Panel",
    studioTitle = "Sitara Studio", selectTrackHint = "Select any track to listen",
    onLabel = "On", offLabel = "Off", pureLabel = "Pure",
    themeMode = "Theme mode", themeModeSub = "Carbon Studio dark, Archival light, or system", themeDark = "Dark", themeLight = "Light", themeSystem = "System",
    surfaceMaterialSub = "Liquid Glass, Studio Minimal, or Pure OLED", ambientGlowSub = "Atmospheric backdrop wash depth",
    dynamicArtwork = "Dynamic artwork surfaces", dynamicArtworkSub = "Subtly tint studio backdrop from playing cover", reducedMotion = "Reduced motion", reducedMotionSub = "Snaps colour washes and panel transitions",
    streamingQuality = "Streaming audio quality", streamingQualitySub = "YouTube Music stream resolution", pureBypassTitle = "Pure Bypass · Direct Signal Path", pureBypassSub = "Bypasses Sitara lavfi EQ, Sing, Crossfeed & AutoMix",
    automixTitle = "Automix", automixSub = "Tempo, Camelot key, and loudness-matched transitions", crossfadeTitle = "Crossfade", crossfadeSubSuffix = "s overlap between songs",
    transliterationSub = "Offline Romanized reading beneath non-Latin lyrics", sponsorBlockTitle = "SponsorBlock auto-skip", sponsorBlockSub = "Automatically skip intro, outro, and sponsor intervals",
    discordRpcTitle = "Discord Rich Presence", discordRpcSub = "Publish active track telemetry to local Discord IPC",
    languageAndBackup = "Language & backup", languageSub = "Updates interface labels immediately", backupTitle = "Sitara Android-compatible JSON backup", backupSub = "Export or restore likes, playlists, history, and settings",
    keySpace = "Space", keyEsc = "Esc",
    shortcutPlayPause = "Play / Pause", shortcutCommandPalette = "Command palette", shortcutTvMode = "10-foot TV mode", shortcutSeek = "Seek ±5s",
    shortcutLyrics = "Lyrics panel", shortcutUpNext = "Up next", shortcutEqualizer = "Equalizer", shortcutCinema = "Cinema",
    shortcutShuffle = "Shuffle", shortcutRepeat = "Repeat", shortcutMute = "Mute", shortcutDismiss = "Dismiss",
)

private val BengaliStrings = DesktopStrings(
    isBengali = true,
    navHome = "হোম", navSearch = "খুঁজুন", navLibrary = "লাইব্রেরি", navPlaylists = "প্লেলিস্ট", navEqualizer = "ইকুয়ালাইজার", navSettings = "সেটিংস",
    commandTrigger = "খুঁজুন · ⌘K", quickPicks = "দ্রুত পছন্দ", featuredAlbums = "নির্বাচিত অ্যালবাম", curatedPlaylists = "নির্বাচিত প্লেলিস্ট", moods = "মুড ও ফোকাস", recentlyPlayed = "সম্প্রতি শোনা",
    searchPlaceholder = "গান, অ্যালবাম, শিল্পী খুঁজুন বা YouTube লিংক দিন…", recentSearches = "সাম্প্রতিক অনুসন্ধান", likedSongs = "পছন্দের গান", savedAlbums = "সংরক্ষিত অ্যালবাম", artists = "শিল্পী", yourPlaylists = "আপনার প্লেলিস্ট",
    listeningStats = "শোনার পরিসংখ্যান", backupExport = "ব্যাকআপ এক্সপোর্ট", backupImport = "ব্যাকআপ ইমপোর্ট", lyricsTab = "লিরিকস", queueTab = "এরপর বাজবে", visualizerTab = "অরবিট",
    shuffle = "শাফল", dedupe = "ডুপ্লিকেট সরান", saveAsPlaylist = "কিউ সেভ করুন", equalizerTitle = "ইকুয়ালাইজার", preamp = "প্রি-অ্যাম্প", reset = "রিসেট",
    settingsTitle = "সেটিংস", appearance = "চেহারা", palettes = "Sitara প্যালেট", playbackAudio = "অডিও ও প্লেব্যাক", language = "ভাষা", shortcuts = "কীবোর্ড শর্টকাট",
    transliteration = "রোমানাইজড উচ্চারণ", playAll = "সব বাজান", createPlaylist = "নতুন প্লেলিস্ট", surfaceMaterial = "সারফেস মেটেরিয়াল", ambientGlow = "অ্যাম্বিয়েন্ট উজ্জ্বলতা",
    vocalCut = "ভোকাল কাট", crossfeed = "ক্রসফিড", loopAb = "A–B প্র্যাকটিস লুপ", harmonic = "হারমোনিক",
    quickAccess = "দ্রুত প্রবেশ", quickLiked = "পছন্দ", quickLocal = "লোকাল", quickStats = "পরিসংখ্যান", quickTvMode = "টিভি মোড",
    emptySidebarPlaylists = "প্লেলিস্ট তৈরি করতে + চাপুন বা কিউ সেভ করুন।", playlistNameHint = "প্লেলিস্টের নাম…", savePlaylist = "প্লেলিস্ট সেভ করুন",
    syncingShelves = "লাইভ তালিকা সিঙ্ক হচ্ছে…", tracksReadySuffix = "টি গান প্রস্তুত", quickPicksSub = "নির্বাচিত গান ও সাম্প্রতিক প্লে", heroNowPlaying = "এখন চলছে", heroFeaturedTrack = "নির্বাচিত গান",
    actionPlay = "বাজান", actionPause = "বিরতি", actionCinema = "সিনেমা", actionLike = "পছন্দ",
    actionPrevious = "আগের গান", actionNext = "পরের গান", actionRepeat = "রিপিট", actionMute = "নিঃশব্দ", actionTogglePanel = "পাশের প্যানেল টগল",
    studioTitle = "Sitara স্টুডিও", selectTrackHint = "শুনতে যেকোনো গান বেছে নিন",
    onLabel = "চালু", offLabel = "বন্ধ", pureLabel = "পিওর",
    themeMode = "থিম মোড", themeModeSub = "ডার্ক কার্বন, আর্কাইভাল লাইট, অথবা সিস্টেম", themeDark = "ডার্ক", themeLight = "লাইট", themeSystem = "সিস্টেম",
    surfaceMaterialSub = "লিকুইড গ্লাস, স্টুডিও মিনিমাল বা পিওর OLED", ambientGlowSub = "অ্যাম্বিয়েন্ট ব্যাকড্রপ গভীরতা",
    dynamicArtwork = "ডায়নামিক অ্যালবাম রঙ", dynamicArtworkSub = "চলমান কভারের রঙে স্টুডিও পটভূমি সাজান", reducedMotion = "কমানো অ্যানিমেশন", reducedMotionSub = "রঙ ও প্যানেল পরিবর্তন দ্রুত করুন",
    streamingQuality = "স্ট্রিমিং অডিও মান", streamingQualitySub = "YouTube স্ট্রিম রেজোলিউশন", pureBypassTitle = "পিওর বাইপাস · সরাসরি সিগন্যাল পথ", pureBypassSub = "Sitara lavfi ইকিউ, ভোকাল কাট ও ক্রসফিড বাইপাস করে",
    automixTitle = "অটোমিক্স", automixSub = "টেম্পো ও Camelot কী মিলিয়ে মসৃণ রূপান্তর", crossfadeTitle = "ক্রসফেড", crossfadeSubSuffix = " সেকেন্ড ওভারল্যাপ",
    transliterationSub = "গানের নিচে অফলাইন রোমানাইজড উচ্চারণ", sponsorBlockTitle = "SponsorBlock স্বয়ংক্রিয় স্কিপ", sponsorBlockSub = "ইন্ট্রো, আউট্রো ও স্পনসর অংশ স্বয়ংক্রিয়ভাবে এড়িয়ে যান",
    discordRpcTitle = "Discord রিচ প্রেজেন্স", discordRpcSub = "লোকাল Discord IPC-তে চলমান গানের তথ্য দেখান",
    languageAndBackup = "ভাষা ও ব্যাকআপ", languageSub = "অ্যাপের লেখা তাৎক্ষণিকভাবে পরিবর্তন করে", backupTitle = "Sitara JSON ব্যাকআপ", backupSub = "পছন্দ, প্লেলিস্ট, ইতিহাস ও সেটিংস এক্সপোর্ট বা রিস্টোর করুন",
    keySpace = "স্পেস", keyEsc = "ইএসসি",
    shortcutPlayPause = "বাজান / বিরতি", shortcutCommandPalette = "কমান্ড প্যালেট", shortcutTvMode = "১০-ফুট টিভি মোড", shortcutSeek = "±৫ সেকেন্ড এগোন/পিছোন",
    shortcutLyrics = "লিরিকস প্যানেল", shortcutUpNext = "এরপর বাজবে", shortcutEqualizer = "ইকুয়ালাইজার", shortcutCinema = "সিনেমা মোড",
    shortcutShuffle = "শাফল", shortcutRepeat = "রিপিট", shortcutMute = "নিঃশব্দ", shortcutDismiss = "বন্ধ করুন",
)

fun stringsFor(language: DesktopLanguage) = if (language == DesktopLanguage.BENGALI) BengaliStrings else EnglishStrings
val LocalDesktopStrings = staticCompositionLocalOf { EnglishStrings }

@Composable
fun SitaraDesktopTheme(settings: SitaraSettings, nowPlaying: Artwork?, language: DesktopLanguage = DesktopLanguage.ENGLISH, content: @Composable () -> Unit) {
    val dark = when (settings.darkMode) {
        DarkMode.SYSTEM -> isSystemInDarkTheme()
        DarkMode.LIGHT -> false
        DarkMode.DARK -> true
    }
    val (scheme, raw) = remember(settings, nowPlaying, dark) { buildDesktopThemeTokens(settings, nowPlaying, dark) }
    @Composable fun anim(c: Color, ms: Int, lbl: String) = animateColorAsState(c, studioTween(settings.reducedMotion, ms), label = lbl).value
    val acc = anim(raw.accent, 220, "accent")
    val chrome = raw.copy(
        accent = acc,
        accentSoft = acc.copy(alpha = if (dark) 0.14f else 0.10f),
        stageAccent = anim(raw.stageAccent, 220, "stageAccent"),
        meshPrimary = anim(raw.meshPrimary, 360, "meshPrimary"),
        meshSecondary = anim(raw.meshSecondary, 360, "meshSecondary"),
        meshTertiary = anim(raw.meshTertiary, 360, "meshTertiary"),
    )
    CompositionLocalProvider(LocalDesktopChrome provides chrome, LocalDesktopStrings provides stringsFor(language), LocalDesktopReducedMotion provides settings.reducedMotion) {
        MaterialTheme(scheme.copy(primary = acc, tertiary = acc), Shapes(), DesktopTypography, content)
    }
}

@Composable internal fun rememberLoopPhase(durationMs: Int, active: Boolean, fallback: Float): Float =
    if (LocalDesktopReducedMotion.current || !active) fallback else rememberInfiniteTransition(label = "loopPhase").animateFloat(0f, 1f, infiniteRepeatable(tween(durationMs, easing = LinearEasing), AnimationRepeatMode.Restart), label = "loopPhaseVal").value

@Composable
fun rememberArtworkBitmap(url: String?, fallbackIndex: Int = 1): ImageBitmap? {
    val isRemote = url != null && (url.startsWith("http://", true) || url.startsWith("https://", true))
    var b by remember(url, fallbackIndex) { mutableStateOf(if (isRemote) DesktopArtworkCache.peek(url) else DesktopArtworkCache.loadBundledBitmap(url, fallbackIndex)) }
    LaunchedEffect(url, fallbackIndex) { if (isRemote && b == null) b = DesktopArtworkCache.load(url, fallbackIndex) }
    return b
}

@Composable
fun AtmosphericArtworkMesh(artwork: Artwork?, isPlaying: Boolean, reducedMotion: Boolean, modifier: Modifier = Modifier, intensity: Float? = null, audioEnergy: Float = 0f) {
    val c = LocalDesktopChrome.current
    if (c.isPureBlack) { Box(modifier.background(DesktopColors.PureBlack)); return }
    val fallbackIdx = remember(artwork?.imageUrl, artwork?.colors) {
        DesktopArtworkCache.fnvIndex(artwork?.imageUrl ?: artwork?.colors?.joinToString().orEmpty())
    }
    val cover = rememberArtworkBitmap(artwork?.imageUrl, fallbackIdx)
    val phase = if (reducedMotion || !isPlaying) 0.85f else rememberInfiniteTransition(label = "liquidMesh").animateFloat(0f, 2f * PI.toFloat(), infiniteRepeatable(tween(24_000, easing = LinearEasing), AnimationRepeatMode.Restart), label = "meshPhase").value
    val boost = (intensity ?: c.ambientIntensity).coerceIn(0.35f, 2.20f)
    Box(modifier.background(c.canvasBg)) {
        SkslAtmosphericMeshCanvas(c.canvasBg, c.meshPrimary, c.meshSecondary, c.stageAccent, c.meshTertiary, phase, if (isPlaying) audioEnergy else 0f, c.isDark, boost, Modifier.fillMaxSize())
        cover?.let {
            Image(
                it,
                null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = 1.38f; scaleY = 1.38f
                    alpha = (if (c.isDark) 0.08f else 0.05f) * boost.coerceAtMost(1.2f)
                }.blur(84.dp, BlurredEdgeTreatment.Unbounded),
            )
        }
    }
}

/** Canonical flat geometric Sitara acoustic resonance mark (viewBox 0..108, safe zone 25..83). */
@Composable
fun SitaraLogoMark(modifier: Modifier = Modifier, color: Color = DesktopColors.IvoryPrimary, showOrbitRing: Boolean = false) = Canvas(modifier) {
    val s = min(size.width, size.height); val cx = size.width / 2f; val cy = size.height / 2f; val scale = s / 58f
    val rOut = 28.5f * scale; val rIn = 19.0f * scale; val rCore = 8.0f * scale
    val outRect = Rect(cx - rOut, cy - rOut, cx + rOut, cy + rOut)
    val inRect = Rect(cx - rIn, cy - rIn, cx + rIn, cy + rIn)
    val arc1 = Path().apply { arcTo(outRect, 160f, 148f, true); arcTo(inRect, 308f, -148f, false); close() }
    val arc2 = Path().apply { arcTo(outRect, -20f, 148f, true); arcTo(inRect, 128f, -148f, false); close() }
    drawPath(arc1, SolidColor(color)); drawPath(arc2, SolidColor(color)); drawCircle(color = color, radius = rCore, center = Offset(cx, cy))
}

object DesktopArtworkCache {
    private const val MAX_ENTRIES = 72
    private const val COVER_COUNT = 10
    private val COVER_NAME_REGEX = Regex("""(?:^|/)cover_(0[1-9]|10)\.jpg$""", RegexOption.IGNORE_CASE)
    private val client = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).build()
    private val cache: MutableMap<String, ImageBitmap?> = Collections.synchronizedMap(object : LinkedHashMap<String, ImageBitmap?>(MAX_ENTRIES, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap?>?) = size > MAX_ENTRIES })
    private val bytesCache: MutableMap<String, ByteArray?> = Collections.synchronizedMap(object : LinkedHashMap<String, ByteArray?>(COVER_COUNT * 2, 0.75f, true) { override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ByteArray?>?) = size > COVER_COUNT * 2 })

    fun fnvIndex(seed: String): Int {
        var h = 0x811c9dcfL
        for (ch in seed) h = ((h xor ch.code.toLong()) * 16777619L) and 0xFFFFFFFFL
        return (h % COVER_COUNT.toLong()).toInt() + 1
    }

    fun bundledCoverResource(url: String?, fallbackIndex: Int = 0): String {
        val clean = url?.trim().orEmpty()
        COVER_NAME_REGEX.find(clean)?.let { return "/covers/cover_${it.groupValues[1]}.jpg" }
        val idx = when {
            clean.startsWith("sample:cover/", ignoreCase = true) -> fnvIndex(clean)
            fallbackIndex > 0 -> ((fallbackIndex - 1) % COVER_COUNT) + 1
            clean.isNotEmpty() -> fnvIndex(clean)
            else -> 1
        }
        return "/covers/cover_%02d.jpg".format(Locale.US, idx)
    }

    fun loadBundledBytes(url: String?, fallbackIndex: Int = 0): ByteArray? {
        val path = bundledCoverResource(url, fallbackIndex)
        synchronized(bytesCache) { if (bytesCache.containsKey(path)) return bytesCache[path] }
        val bytes = runCatching {
            val cl = Thread.currentThread().contextClassLoader
            (DesktopArtworkCache::class.java.getResourceAsStream(path) ?: cl?.getResourceAsStream(path.removePrefix("/")))?.use { it.readBytes() }
        }.getOrNull()
        synchronized(bytesCache) { bytesCache[path] = bytes }
        return bytes
    }

    fun loadBundledBitmap(url: String?, fallbackIndex: Int = 0): ImageBitmap? {
        val path = bundledCoverResource(url, fallbackIndex)
        synchronized(cache) { if (cache.containsKey(path)) return cache[path] }
        val bmp = loadBundledBytes(url, fallbackIndex)?.let { runCatching { ImageIO.read(ByteArrayInputStream(it))?.toComposeImageBitmap() }.getOrNull() }
        synchronized(cache) { cache[path] = bmp }
        return bmp
    }

    fun peek(url: String): ImageBitmap? =
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) loadBundledBitmap(url, 0) else synchronized(cache) { cache[url] }

    suspend fun load(url: String, fallbackIndex: Int = 0): ImageBitmap? {
        if (!url.startsWith("http://", true) && !url.startsWith("https://", true)) return loadBundledBitmap(url, fallbackIndex)
        synchronized(cache) { if (cache.containsKey(url)) return cache[url] }
        val remote = withContext(Dispatchers.IO) {
            runCatching {
                client.newCall(Request.Builder().url(url).header("User-Agent", "SitaraDesktop/7.0").build()).execute().use {
                    if (it.isSuccessful) ImageIO.read(ByteArrayInputStream(it.body.bytes()))?.toComposeImageBitmap() else null
                }
            }.getOrNull()
        }
        val resolved = remote ?: loadBundledBitmap(null, fallbackIndex.coerceAtLeast(fnvIndex(url)))
        synchronized(cache) { cache[url] = resolved }
        return resolved
    }
}

internal fun editorialStyleIndex(artwork: Artwork, seedHint: String? = null): Int =
    abs((seedHint?.hashCode() ?: 0) xor artwork.colors.fold(0x811C9DC5.toInt()) { acc, col -> (acc * 16777619) xor col }) % 12

@Composable
fun DesktopArtworkSurface(artwork: Artwork, cornerRadius: Dp, modifier: Modifier = Modifier, showStarEmblem: Boolean = false, coverSeed: String? = null, showBorder: Boolean = true) {
    val c = LocalDesktopChrome.current
    val fallbackIdx = remember(artwork.imageUrl, artwork.colors, coverSeed) {
        DesktopArtworkCache.fnvIndex(artwork.imageUrl ?: coverSeed ?: artwork.colors.joinToString())
    }
    val bmp = rememberArtworkBitmap(artwork.imageUrl, fallbackIdx)
    val shape = RoundedCornerShape(cornerRadius)
    val c0 = remember(artwork.colors) { artwork.colors.firstOrNull()?.let(::Color) ?: DesktopColors.GlassElevated }
    val c2 = remember(artwork.colors) { artwork.colors.getOrNull(2)?.let(::Color) ?: DesktopColors.Obsidian }
    Box(modifier.clip(shape).background(Brush.linearGradient(listOf(c2, c0, DesktopColors.Obsidian)))) {
        if (bmp != null) {
            Image(bmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                SitaraLogoMark(Modifier.fillMaxSize(0.32f), DesktopColors.IvoryPrimary.copy(alpha = 0.65f))
            }
        }
        if (showBorder) Box(Modifier.fillMaxSize().border(1.dp, c.structuralHairline, shape))
    }
}

@Composable
fun NowPlayingArtworkCard(artwork: Artwork, size: Dp, cornerRadius: Dp, isPlaying: Boolean, modifier: Modifier = Modifier, audioEnergy: Float = 0f, pausedScale: Float = 0.94f, coverSeed: String? = null, shadowElevation: Dp = 0.dp) {
    val rm = LocalDesktopReducedMotion.current
    val sc by animateFloatAsState(if (isPlaying) 1.0f else pausedScale, studioTween(rm, 180), label = "nowScale")
    Box(modifier, contentAlignment = Alignment.Center) {
        DesktopArtworkSurface(artwork, cornerRadius, Modifier.size(size).graphicsLayer { scaleX = sc; scaleY = sc }, coverSeed = coverSeed, showBorder = true)
    }
}

@Composable
private fun LiquidGlassCapsuleTrack(fraction: Float, onChange: (Float) -> Unit, onCommit: ((Float) -> Unit)? = null, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark, restingHeight: Dp = 4.dp, activeHeight: Dp = 6.dp, showPlayheadDot: Boolean = false) {
    val rm = LocalDesktopReducedMotion.current
    val lc by rememberUpdatedState(onChange); val lcm by rememberUpdatedState(onCommit)
    var dragging by remember { mutableStateOf(false) }; var dragF by remember { mutableFloatStateOf(fraction) }; var wPx by remember { mutableFloatStateOf(1f) }
    val (interaction, hovered) = rememberHoverState(); val active = hovered || dragging
    val display = (if (dragging && onCommit != null) dragF else fraction).coerceIn(0f, 1f)
    val barH by animateDpAsState(if (active) activeHeight else restingHeight, studioTween(rm, 150), label = "capsuleH")
    val trackCol = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.12f)
    val fillCol = if (darkSurface) DesktopColors.IvoryPrimary.copy(alpha = if (active) 1f else 0.90f) else DesktopColors.CarbonInk.copy(alpha = if (active) 0.96f else 0.86f)
    val dotCol = if (darkSurface) DesktopColors.StarlightGold else DesktopColors.StarlightGoldInk
    fun frac(x: Float) = (x / wPx).coerceIn(0f, 1f)
    Box(
        modifier.height(22.dp).hoverable(interaction).pointerHoverIcon(PointerIcon.Hand)
            .onSizeChanged { wPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) { detectTapGestures { (lcm ?: lc)(frac(it.x)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { dragging = true; dragF = frac(it.x); if (lcm == null) lc(dragF) },
                    onHorizontalDrag = { ch, _ -> ch.consume(); dragF = frac(ch.position.x); if (lcm == null) lc(dragF) },
                    onDragEnd = { lcm?.invoke(dragF); dragging = false },
                    onDragCancel = { dragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f); val h = barH.toPx().coerceAtLeast(2f); val top = (size.height - h) / 2f
            val r = CornerRadius(h / 2f, h / 2f); val fw = (w * display).coerceIn(0f, w)
            drawRoundRect(trackCol, Offset(0f, top), Size(w, h), r)
            val cw = if (fw > 0.5f) fw.coerceIn(min(h, w), w) else 0f
            if (cw > 0f) {
                drawRoundRect(fillCol, Offset(0f, top), Size(cw, h), r)
            }
            if (showPlayheadDot) {
                val dotR = (if (active) 5.dp else 3.5.dp).toPx()
                drawCircle(dotCol, dotR, Offset(cw.coerceIn(dotR, w - dotR), size.height / 2f))
            }
        }
    }
}

@Composable
fun LiquidGlassScrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark) =
    durationMs.coerceAtLeast(1L).let { d -> LiquidGlassCapsuleTrack((positionMs.toFloat() / d).coerceIn(0f, 1f), {}, { onSeek((it * d).toLong()) }, modifier, darkSurface, showPlayheadDot = true) }

@Composable
fun LiquidGlassCapsuleSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark, restingHeight: Dp = 4.dp, activeHeight: Dp = 6.dp, showThumb: Boolean = true) =
    LiquidGlassCapsuleTrack(value, onValueChange, null, modifier, darkSurface, restingHeight, activeHeight, showPlayheadDot = showThumb)

@Composable
fun BorderlessTransportButton(icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = Color.White, iconSize: Dp = 20.dp, touchSize: Dp = 38.dp, activeDotColor: Color? = null, badgeText: String? = null) {
    val rm = LocalDesktopReducedMotion.current; val interaction = remember { MutableInteractionSource() }; val hovered by interaction.collectIsHoveredAsState(); val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(when { pressed -> 0.94f; hovered -> 1.06f; else -> 1f }, studioTween(rm, 140), label = "btnScale")
    val halo by animateFloatAsState(when { pressed -> 0.12f; hovered -> 0.07f; else -> 0f }, studioTween(rm, 130), label = "btnHalo")
    Box(modifier.size(touchSize).clip(CircleShape).background(tint.copy(alpha = halo)).hoverable(interaction).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = if (hovered) tint.copy(alpha = 1f) else tint, modifier = Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale })
        if (badgeText != null) Text(badgeText, color = tint, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
        if (activeDotColor != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(activeDotColor))
    }
}

@Composable
fun WhisperSpectrumBarStrip(spectrum: FloatArray, accent: Color, secondaryAccent: Color, isPlaying: Boolean, modifier: Modifier = Modifier) = Canvas(modifier) {
    val count = spectrum.size.coerceAtLeast(1); val slot = size.width.coerceAtLeast(1f) / count; val barW = (slot * 0.42f).coerceIn(2f, 4f)
    for (i in 0 until count) {
        val amp = if (isPlaying) spectrum[i].coerceIn(0.06f, 1f) else 0.08f
        val bh = (size.height * amp).coerceAtLeast(2f); val x = i * slot + (slot - barW) / 2f; val y = size.height - bh
        drawRoundRect(lerp(accent, secondaryAccent, i.toFloat() / count).copy(alpha = 0.25f + amp * 0.45f), Offset(x, y), Size(barW, bh), CornerRadius(barW / 2f))
    }
}

@Immutable data class GlassTabItem<T>(val value: T, val label: String, val icon: ImageVector? = null)

@Composable
fun <T> DesktopGlassSegmentedTabs(items: List<GlassTabItem<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 36.dp) {
    if (items.isEmpty()) return
    val c = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current
    val idx = items.indexOfFirst { it.value == selected }.coerceAtLeast(0); val n = items.size.toFloat()
    val st by animateFloatAsState(idx / n, studioTween(rm, 180), label = "glassLensS")
    val en by animateFloatAsState((idx + 1) / n, studioTween(rm, 180), label = "glassLensE")
    Box(modifier.fillMaxWidth().height(height).studioSurface(10.dp, c.subtleFill(0.05f, 0.72f), c.structuralHairline).padding(3.dp)) {
        Row(
            Modifier.fillMaxWidth().height(height - 6.dp).drawBehind {
                val l = minOf(st, en).coerceIn(0f, 1f); val r = maxOf(st, en).coerceIn(l, 1f)
                val fill = if (c.isDark) Color.White.copy(alpha = 0.12f) else Color.White
                drawRoundRect(fill, Offset(l * size.width, 0f), Size(((r - l) * size.width).coerceAtLeast(3.dp.toPx()), size.height), CornerRadius(8.dp.toPx()))
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val sel = item.value == selected
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(8.dp)).clickable(remember { MutableInteractionSource() }, null) { onSelect(item.value) }.pointerHoverIcon(PointerIcon.Hand),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item.icon?.let { ic -> Icon(ic, item.label, tint = if (sel) c.textPrimary else c.textSecondary, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }
                    Text(item.label, color = if (sel) c.textPrimary else c.textSecondary, fontSize = 11.5.sp, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium)
                }
            }
        }
    }
}

@Composable
internal fun SignalTelemetryPill(state: DesktopUiState, onClick: () -> Unit, forceDark: Boolean = false, compact: Boolean = false, modifier: Modifier = Modifier) {
    val c = LocalDesktopChrome.current
    val sp = state.signalPath
    val pure = state.settings.pureBypass || sp.verdict == BitExactVerdict.PURE_PASSTHROUGH
    val dotCol = if (pure) (if (forceDark) DesktopColors.PureEmerald else c.pureColor) else (if (forceDark) DesktopColors.StarlightGold else c.signalGold)
    val badge = if (pure) "Pure" else sp.compactBadge
    val label = "${sp.sampleRateHz / 1000} kHz · 32-bit · $badge"
    val bg = if (forceDark) Color.White.copy(alpha = 0.08f) else c.subtleFill(0.05f, 0.72f)
    val border = if (forceDark) Color.White.copy(alpha = 0.14f) else c.structuralHairline
    val textCol = if (forceDark) Color.White.copy(alpha = 0.84f) else c.textSecondary
    Row(
        modifier.clip(PillShape).background(bg).border(1.dp, border, PillShape).clickableHand(onClick = onClick)
            .padding(horizontal = if (compact) 8.dp else 10.dp, vertical = if (compact) 3.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(Modifier.size(5.dp).clip(CircleShape).background(dotCol))
        Text(label, color = textCol, fontSize = if (compact) 10.5.sp else 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, style = TabularNumStyle, maxLines = 1)
    }
}

@Composable
internal fun EqualizerCurveCanvas(effBands: List<Int>, preampDb: Int, spectrum: FloatArray, active: Boolean, pureBypass: Boolean, consoleBg: Color, modifier: Modifier = Modifier) {
    val c = LocalDesktopChrome.current
    Canvas(modifier) {
        val w = size.width.coerceAtLeast(1f); val h = size.height.coerceAtLeast(1f); val mid = h / 2f
        listOf(0.06f, 0.28f, 0.5f, 0.72f, 0.94f).forEachIndexed { i, f ->
            drawLine(c.structuralHairline.copy(alpha = if (i == 2) 0.9f else 0.45f), Offset(0f, h * f), Offset(w, h * f), if (i == 2) 1.2f else 0.75f)
        }
        for (i in 0 until EqualiserSettings.BAND_COUNT) {
            val x = ((i + 0.5f) / EqualiserSettings.BAND_COUNT) * w
            drawLine(c.structuralHairline.copy(alpha = 0.45f), Offset(x, 0f), Offset(x, h), 0.75f)
        }
        if (spectrum.isNotEmpty()) {
            val slot = w / spectrum.size; val bw = (slot * 0.44f).coerceAtLeast(2f)
            val barCol = if (c.isDark) Color.White.copy(alpha = 0.08f) else Color.Black.copy(alpha = 0.06f)
            spectrum.forEachIndexed { i, e ->
                val bh = h * 0.44f * e.coerceIn(0.04f, 1f)
                drawRoundRect(barCol, Offset(i * slot + (slot - bw) / 2f, h - bh), Size(bw, bh), CornerRadius(2f))
            }
        }
        val pts = effBands.mapIndexed { i, db ->
            val eff = if (active && !pureBypass) (db + preampDb * 0.35f).coerceIn(-12f, 12f) else 0f
            Offset(((i + 0.5f) / EqualiserSettings.BAND_COUNT) * w, mid - (eff / 12f) * (h * 0.42f))
        }
        val curve = Path().apply {
            moveTo(0f, pts.first().y)
            lineTo(pts.first().x, pts.first().y)
            for (i in 0 until pts.lastIndex) {
                val cx = (pts[i].x + pts[i + 1].x) / 2f
                cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
            }
            lineTo(w, pts.last().y)
        }
        val strokeCol = when {
            pureBypass -> c.pureColor
            active -> c.signalGold
            else -> c.textMuted
        }
        val fillCol = if (active || pureBypass) strokeCol.copy(alpha = if (c.isDark) 0.14f else 0.10f) else Color.Transparent
        drawPath(Path().apply { addPath(curve); lineTo(w, h); lineTo(0f, h); close() }, Brush.verticalGradient(listOf(fillCol, Color.Transparent)))
        drawPath(curve, strokeCol, style = Stroke(2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val peakIdx = effBands.indices.maxByOrNull { abs(effBands[it]) } ?: -1
        pts.forEachIndexed { i, pt ->
            val isPeak = active && !pureBypass && i == peakIdx && effBands[i] != 0
            drawCircle(if (isPeak) strokeCol else strokeCol.copy(alpha = 0.85f), if (isPeak) 4.8f else 3.4f, pt)
            drawCircle(consoleBg, 1.7f, pt)
        }
    }
}

internal fun Modifier.studioSurface(radius: Dp = 12.dp, bg: Color, borderColor: Color? = null, borderWidth: Dp = 1.dp): Modifier =
    RoundedCornerShape(radius).let { s -> clip(s).background(bg).then(if (borderColor != null) border(borderWidth, borderColor, s) else Modifier) }

internal fun Modifier.edgeFade(vertical: Boolean, startStop: Float = 0.05f, endStop: Float = 0.90f): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val stops = arrayOf(0f to Color.Transparent, startStop to Color.Black, endStop to Color.Black, 1f to Color.Transparent)
        drawRect(if (vertical) Brush.verticalGradient(*stops) else Brush.horizontalGradient(*stops), blendMode = BlendMode.DstIn)
    }

internal fun Modifier.clickableHand(enabled: Boolean = true, onClick: () -> Unit) = clickable(enabled = enabled, onClick = onClick).pointerHoverIcon(if (enabled) PointerIcon.Hand else PointerIcon.Default)
internal fun formatLyricsOffset(ms: Long) = if (ms == 0L) "0.0s" else String.format(Locale.US, "%+.1fs", ms / 1_000.0)
internal fun formatCountdown(seconds: Int) = "${seconds / 60}:${"%02d".format(seconds % 60)}"
internal fun CoroutineScope.exportPngWithBanner(c: DesktopController, ok: String, err: String, export: () -> NioPath) { launch { withContext(Dispatchers.IO) { runCatching(export) }.onSuccess { c.notifyBanner("$ok: ${it.fileName}") }.onFailure { c.notifyBanner("$err: ${it.message ?: "error"}") } } }
@Composable internal fun rememberHoverState() = remember { MutableInteractionSource() }.let { it to it.collectIsHoveredAsState().value }
@Composable internal fun SpaceBetweenRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, content = content)
@Composable internal fun HairlineDivider(modifier: Modifier = Modifier) = Box(modifier.fillMaxWidth().height(1.dp).background(LocalDesktopChrome.current.structuralHairline))
@Composable internal fun VerticalHairline(modifier: Modifier = Modifier) = Box(modifier.fillMaxHeight().width(1.dp).background(LocalDesktopChrome.current.structuralHairline))
@Composable internal fun OverlineLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalDesktopChrome.current.textMuted) = Text(text, color = color, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
@Composable internal fun SingleLineText(text: String, color: Color, size: Float, weight: FontWeight = FontWeight.Normal, modifier: Modifier = Modifier) = Text(text, color = color, fontSize = size.sp, fontWeight = weight, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
@Composable internal fun StageScrollColumn(spacing: Dp = 20.dp, verticalPadding: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = verticalPadding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable internal fun HorizontalScrollRow(spacing: Dp = 10.dp, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically, content = content)
@Composable internal fun VerticalScrollCol(modifier: Modifier = Modifier, spacing: Dp = 4.dp, content: @Composable ColumnScope.() -> Unit) = Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@OptIn(ExperimentalLayoutApi::class) @Composable internal fun FlowTagWrap(spacing: Dp = 8.dp, centerV: Boolean = false, content: @Composable () -> Unit) = FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(spacing), verticalArrangement = Arrangement.spacedBy(spacing), itemVerticalAlignment = if (centerV) Alignment.CenterVertically else Alignment.Top, content = { content() })
@Composable internal fun SlideRightPanelVisibility(visible: Boolean, content: @Composable () -> Unit) = AnimatedVisibility(visible, enter = expandHorizontally(studioTween(LocalDesktopReducedMotion.current, 200)) + fadeIn(studioTween(LocalDesktopReducedMotion.current, 180)), exit = shrinkHorizontally(studioTween(LocalDesktopReducedMotion.current, 160)) + fadeOut(studioTween(LocalDesktopReducedMotion.current, 140))) { content() }
@Composable internal fun FadeVisibility(visible: Boolean, durationIn: Int = 180, durationOut: Int = 220, modifier: Modifier = Modifier, content: @Composable () -> Unit) = AnimatedVisibility(visible, modifier, enter = fadeIn(studioTween(LocalDesktopReducedMotion.current, durationIn)), exit = fadeOut(studioTween(LocalDesktopReducedMotion.current, durationOut))) { content() }
@Composable internal fun FadeScaleVisibility(visible: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) = AnimatedVisibility(visible, modifier, enter = fadeIn(studioTween(LocalDesktopReducedMotion.current, 200)) + scaleIn(initialScale = 0.98f, animationSpec = studioTween(LocalDesktopReducedMotion.current, 200)), exit = fadeOut(studioTween(LocalDesktopReducedMotion.current, 160)) + scaleOut(targetScale = 0.98f, animationSpec = studioTween(LocalDesktopReducedMotion.current, 160))) { content() }
@Composable internal fun StageSection(title: String, subtitle: String? = null, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(spacing)) { SectionHeader(title, subtitle); content() }
@Composable internal fun StageTitle(text: String, size: Float = 28f, letterSpacing: Float = -0.6f) = Text(text, color = LocalDesktopChrome.current.textPrimary, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = letterSpacing.sp)
@Composable internal fun GlassCard(modifier: Modifier = Modifier, cornerRadius: Dp = 14.dp, padding: Dp = 16.dp, spacing: Dp = 12.dp, tint: Color = LocalDesktopChrome.current.cardSurface, content: @Composable ColumnScope.() -> Unit) = Column(modifier.fillMaxWidth().studioSurface(cornerRadius, tint, LocalDesktopChrome.current.structuralHairline).padding(padding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable internal fun <T> TwoColumnGrid(items: List<T>, rowSpacing: Dp = 10.dp, colSpacing: Dp = 12.dp, cell: @Composable (T, Modifier) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(rowSpacing)) { items.chunked(2).forEach { pair -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(colSpacing)) { pair.forEach { cell(it, Modifier.weight(1f)) }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } } }
@Composable internal fun <T> ChipStrip(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, scrollable: Boolean = false, spacing: Dp = 8.dp, onSelect: (T) -> Unit) = Row(if (scrollable) Modifier.horizontalScroll(rememberScrollState()) else Modifier, horizontalArrangement = Arrangement.spacedBy(spacing), verticalAlignment = Alignment.CenterVertically) { items.forEach { StudioChip(label(it), selected(it)) { onSelect(it) } } }

@Composable
internal fun GlassTextInput(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, fontSize: Float = 14f, fontWeight: FontWeight = FontWeight.Normal, focusRequester: FocusRequester? = null, onSubmit: (() -> Unit)? = null) {
    val c = LocalDesktopChrome.current
    Box(modifier) {
        if (value.isEmpty()) Text(placeholder, color = c.textMuted, fontSize = fontSize.sp)
        BasicTextField(
            value, onValueChange, singleLine = true,
            textStyle = TextStyle(color = c.textPrimary, fontSize = fontSize.sp, fontWeight = fontWeight),
            cursorBrush = SolidColor(c.primaryControl),
            modifier = Modifier.fillMaxWidth()
                .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                .then(if (onSubmit != null) Modifier.onPreviewKeyEvent { ev -> if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) { onSubmit(); true } else false } else Modifier),
        )
    }
}

@Composable
internal fun GlassModalShell(visible: Boolean, onDismiss: () -> Unit, maxWidth: Dp, scrimAlpha: Float = 0.78f, darkTintAlpha: Float = 0.96f, lightTintAlpha: Float = 0.98f, cornerRadius: Dp = 20.dp, accentHighlight: Color? = null, maxHeight: Dp = Dp.Unspecified, alignment: Alignment = Alignment.Center, outerModifier: Modifier = Modifier.padding(24.dp), cardModifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val c = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current
    AnimatedVisibility(visible, enter = fadeIn(studioTween(rm, 160)) + scaleIn(initialScale = 0.97f, animationSpec = studioTween(rm, 180)), exit = fadeOut(studioTween(rm, 120)) + scaleOut(targetScale = 0.98f, animationSpec = studioTween(rm, 120))) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrimAlpha)).clickable(remember { MutableInteractionSource() }, null, onClick = onDismiss), contentAlignment = alignment) {
            val modalBg = if (c.isDark) DesktopColors.GlassSurface.copy(alpha = if (c.isPureBlack) 0.99f else darkTintAlpha) else Color.White.copy(alpha = lightTintAlpha)
            Box(
                outerModifier.widthIn(max = maxWidth).fillMaxWidth()
                    .then(if (maxHeight != Dp.Unspecified) Modifier.heightIn(max = maxHeight) else Modifier)
                    .studioSurface(cornerRadius, modalBg, accentHighlight?.copy(alpha = 0.35f) ?: c.structuralHairline)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .then(cardModifier),
                content = content,
            )
        }
    }
}

@Composable internal fun GlassCloseButton(contentDescription: String, onClick: () -> Unit) = with(LocalDesktopChrome.current) { Box(Modifier.size(32.dp).clip(CircleShape).background(subtleFill(0.08f, 0.7f)).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(DesktopIcons.Close, contentDescription, tint = textSecondary, modifier = Modifier.size(15.dp)) } }
@Composable internal fun KeycapBadge(text: String, accentText: Boolean = false, bg: Color = LocalDesktopChrome.current.activeGlassFill) = with(LocalDesktopChrome.current) { Box(Modifier.studioSurface(6.dp, bg, structuralHairline, 0.5.dp).padding(horizontal = 7.dp, vertical = 2.5.dp)) { Text(text, color = if (accentText) textPrimary else textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) } }
@Composable internal fun SmallIconAction(icon: ImageVector, tint: Color, onClick: () -> Unit) { val (i, h) = rememberHoverState(); Box(Modifier.size(30.dp).clip(CircleShape).background(if (h) tint.copy(alpha = 0.10f) else Color.Transparent).hoverable(i).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp)) } }
@Composable internal fun SectionHeader(title: String, subtitle: String? = null) = with(LocalDesktopChrome.current) { Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(title, color = textPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp); if (subtitle != null) Text(subtitle, color = textMuted, fontSize = 12.sp) } }

@Composable
internal fun StudioPill(label: String, active: Boolean, forceDark: Boolean = false, compact: Boolean = false, icon: ImageVector? = null, dotColor: Color? = null, bordered: Boolean = false, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    val bg = when {
        active && forceDark -> DesktopColors.IvoryPrimary
        active -> primaryControl
        forceDark -> Color.White.copy(alpha = 0.10f)
        else -> subtleFill(0.06f, 0.65f)
    }
    val fg = when {
        active && forceDark -> DesktopColors.Obsidian
        active -> onPrimaryControl
        forceDark -> Color.White.copy(alpha = 0.84f)
        compact -> textSecondary
        else -> textPrimary
    }
    val hPad = when { icon != null -> 16.dp; compact -> 11.dp; else -> 13.dp }
    val vPad = when { icon != null -> 8.dp; compact -> 5.dp; else -> 6.dp }
    Row(
        Modifier.clip(PillShape).background(bg).then(if (bordered && !active) Modifier.border(1.dp, structuralHairline, PillShape) else Modifier)
            .clickableHand(onClick = onClick).padding(horizontal = hPad, vertical = vPad),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (icon != null) 7.dp else 6.dp),
    ) {
        dotColor?.let { Box(Modifier.size(6.dp).clip(CircleShape).background(it)) }
        icon?.let { Icon(it, null, tint = fg, modifier = Modifier.size(14.dp)) }
        Text(label, color = fg, fontSize = (if (icon != null) {
            12.5f
        } else if (compact) {
            11f
        } else {
            12f
        }).sp, fontWeight = if (active || icon != null) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
    }
}

@Composable internal fun StudioChip(label: String, selected: Boolean, compact: Boolean = false, onClick: () -> Unit) = StudioPill(label, selected, compact = compact, onClick = onClick)
@Composable internal fun StudioPillButton(label: String, icon: ImageVector, primary: Boolean, onClick: () -> Unit) = StudioPill(label, primary, icon = icon, bordered = !primary, onClick = onClick)
@Composable internal fun StudioTogglePill(label: String, checked: Boolean, onToggle: () -> Unit) = with(LocalDesktopChrome.current) {
    val dot = when {
        (label == "Pure" || label == "PURE" || label == "পিওর") && checked -> pureColor
        checked -> signalGold
        else -> textMuted
    }
    StudioPill(label, checked, compact = true, dotColor = dot, bordered = !checked, onClick = onToggle)
}

@Composable internal fun EmptyStageHint(message: String) = with(LocalDesktopChrome.current) {
    Box(Modifier.fillMaxWidth().studioSurface(14.dp, cardSurface, structuralHairline).padding(24.dp), contentAlignment = Alignment.Center) { Text(message, color = textSecondary, fontSize = 13.sp) }
}

object DesktopIcons {
    private fun ic(name: String, d: String, fill: Boolean = false) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply { val n = addPathNodes(d); if (fill) addPath(n, fill = SolidColor(Color.Black)) else addPath(n, stroke = SolidColor(Color.Black), strokeLineWidth = 1.9f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) }.build()
    private const val HEART = "M12 20 C8 17 3 13 3 8 C3 3 9 2 12 7 C15 2 21 3 21 8 C21 13 16 17 12 20 Z"
    val Play = ic("play", "M7.4 4.9 C7.4 3.8 8.6 3.1 9.6 3.7 L19.6 10.8 C20.5 11.4 20.5 12.6 19.6 13.2 L9.6 20.3 C8.6 20.9 7.4 20.2 7.4 19.1 Z", true)
    val Pause = ic("pause", "M6.2 5.2 C6.2 4.2 7 3.6 8 3.6 L8.8 3.6 C9.8 3.6 10.6 4.2 10.6 5.2 L10.6 18.8 C10.6 19.8 9.8 20.4 8.8 20.4 L8 20.4 C7 20.4 6.2 19.8 6.2 18.8 Z M13.4 5.2 C13.4 4.2 14.2 3.6 15.2 3.6 L16 3.6 C17 3.6 17.8 4.2 17.8 5.2 L17.8 18.8 C17.8 19.8 17 20.4 16 20.4 L15.2 20.4 C14.2 20.4 13.4 19.8 13.4 18.8 Z", true)
    val Next = ic("next", "M3.6 6.4 C3.6 5.4 4.7 4.8 5.6 5.4 L12.2 10.8 C12.9 11.4 12.9 12.6 12.2 13.2 L5.6 18.6 C4.7 19.2 3.6 18.6 3.6 17.6 Z M12.4 6.4 C12.4 5.4 13.5 4.8 14.4 5.4 L20.6 10.8 C21.3 11.4 21.3 12.6 20.6 13.2 L14.4 18.6 C13.5 19.2 12.4 18.6 12.4 17.6 Z", true)
    val Previous = ic("previous", "M20.4 6.4 C20.4 5.4 19.3 4.8 18.4 5.4 L11.8 10.8 C11.1 11.4 11.1 12.6 11.8 13.2 L18.4 18.6 C19.3 19.2 20.4 18.6 20.4 17.6 Z M11.6 6.4 C11.6 5.4 10.5 4.8 9.6 5.4 L3.4 10.8 C2.7 11.4 2.7 12.6 3.4 13.2 L9.6 18.6 C10.5 19.2 11.6 18.6 11.6 17.6 Z", true)
    val Home = ic("home", "M4 10.5 L12 4 L20 10.5 L20 20 L4 20 Z M10 20 L10 14 L14 14 L14 20")
    val Search = ic("search", "M17 10.5 A6.5 6.5 0 1 1 4 10.5 A6.5 6.5 0 1 1 17 10.5 M15.5 15.5 L20.5 20.5")
    val Library = ic("library", "M5 4 L5 20 M9.5 4 L9.5 20 M14 5 L19.5 19")
    val Playlists = ic("playlists", "M4 6 L15 6 M4 11.5 L15 11.5 M4 17 L10 17 M15 14 L20 17 L15 20 Z")
    val Equaliser = ic("equaliser", "M6 4 L6 12 M6 16 L6 20 M4 12 L8 12 L8 16 L4 16 Z M12 4 L12 6 M12 10 L12 20 M10 6 L14 6 L14 10 L10 10 Z M18 4 L18 14 M18 18 L18 20 M16 14 L20 14 L20 18 L16 18 Z")
    val Settings = ic("settings", "M15 12 A3 3 0 1 1 9 12 A3 3 0 1 1 15 12 M12 3 L12 5.5 M12 18.5 L12 21 M3 12 L5.5 12 M18.5 12 L21 12 M5.6 5.6 L7.4 7.4 M16.6 16.6 L18.4 18.4 M5.6 18.4 L7.4 16.6 M16.6 7.4 L18.4 5.6")
    val Shuffle = ic("shuffle", "M3 7 L7 7 C12 7 12 17 17 17 L21 17 M3 17 L7 17 C12 17 12 7 17 7 L21 7 M18.5 4.5 L21 7 L18.5 9.5 M18.5 14.5 L21 17 L18.5 19.5")
    val Repeat = ic("repeat", "M4 11 L4 9 C4 7.5 5 6.5 6.5 6.5 L19 6.5 M16.5 4 L19 6.5 L16.5 9 M20 13 L20 15 C20 16.5 19 17.5 17.5 17.5 L5 17.5 M7.5 15 L5 17.5 L7.5 20")
    val Lyrics = ic("lyrics", "M4 6 L20 6 M4 11 L16 11 M4 16 L12 16 M18 14 L18 19")
    val Queue = ic("queue", "M4 6 L14 6 M4 11 L14 11 M4 16 L10 16 M16 12 L21 15.5 L16 19 Z")
    val Visualizer = ic("visualizer", "M4 14 L4 10 M8 18 L8 6 M12 20 L12 4 M16 17 L16 7 M20 14 L20 10")
    val Heart = ic("heart", HEART)
    val HeartFilled = ic("heart_filled", HEART, true)
    val Volume = ic("volume", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 8.5 A5 5 0 0 1 16 15.5")
    val VolumeMute = ic("volume_mute", "M4 9.5 L7.5 9.5 L12 5.5 L12 18.5 L7.5 14.5 L4 14.5 Z M16 9 L20.5 15 M20.5 9 L16 15")
    val Fullscreen = ic("fullscreen", "M4 9 L4 4 L9 4 M15 4 L20 4 L20 9 M20 15 L20 20 L15 20 M9 20 L4 20 L4 15")
    val Collapse = ic("collapse", "M9 4 L9 9 L4 9 M20 9 L15 9 L15 4 M15 20 L15 15 L20 15 M4 15 L9 15 L9 20")
    val Add = ic("add", "M12 5 L12 19 M5 12 L19 12")
    val Close = ic("close", "M6 6 L18 18 M18 6 L6 18")
    val Check = ic("check", "M5 12.5 L10 17.5 L19 7")
    val Delete = ic("delete", "M4 7 L20 7 M10 4 L14 4 M6.5 7 L7.5 20 L16.5 20 L17.5 7")
    val Radio = ic("radio", "M14 12 A2 2 0 1 1 10 12 A2 2 0 1 1 14 12 M7.5 7.5 A6.4 6.4 0 0 0 7.5 16.5 M16.5 7.5 A6.4 6.4 0 0 1 16.5 16.5")
    val Timer = ic("timer", "M19 13 A7 7 0 1 1 5 13 A7 7 0 1 1 19 13 M12 13 L12 9 M10 3 L14 3")
    val PanelRight = ic("panel_right", "M4 5 L20 5 L20 19 L4 19 Z M14.5 5 L14.5 19")
    val Export = ic("export", "M12 15 L12 4 M8 8 L12 4 L16 8 M5 15 L5 19.5 L19 19.5 L19 15")
    val Import = ic("import", "M12 4 L12 15 M8 11 L12 15 L16 11 M5 15 L5 19.5 L19 19.5 L19 15")
    val ArrowUp = ic("arrow_up", "M12 18 L12 6 M7 11 L12 6 L17 11")
    val SignalPath = ic("signal_path", "M3 12 L6.5 12 L9 6 L12.5 18 L15.5 9 L17.5 12 L21 12")
    val Mix = ic("mix", "M3.5 16.5 C8.5 16.5 10 7.5 15 7.5 L20.5 7.5 M3.5 7.5 C8.5 7.5 10 16.5 15 16.5 L20.5 16.5")
    val Dna = ic("dna", "M7 3.5 C7 9 17 15 17 20.5 M17 3.5 C17 9 7 15 7 20.5 M8.5 7.5 L15.5 7.5 M8.5 16.5 L15.5 16.5")
    val Tv = ic("tv", "M3 6 L21 6 L21 17 L3 17 Z M8 20 L16 20 M12 17 L12 20")
    val More = ic("more", "M6.5 12 A1.5 1.5 0 1 1 3.5 12 A1.5 1.5 0 1 1 6.5 12 M13.5 12 A1.5 1.5 0 1 1 10.5 12 A1.5 1.5 0 1 1 13.5 12 M20.5 12 A1.5 1.5 0 1 1 17.5 12 A1.5 1.5 0 1 1 20.5 12", true)
}
