package app.sitara.music.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import app.sitara.music.core.common.OklchPalette
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.Artwork
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.map.Mapper
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size as CoilSize
import coil3.size.pxOrElse
import coil3.toBitmap
import coil3.transform.Transformation
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.withContext

data class ArtworkTheme(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int)
data class CoverColors(val swatches: List<Int>, val brightest: Int)

object ArtworkPalette {
    private const val WHITE = 0xFFFFFFFF.toInt(); private const val NEAR_BLACK = 0xFF080808.toInt(); private const val BLACK = 0xFF000000.toInt()
    fun themeFrom(colors: List<Int>, dark: Boolean): ArtworkTheme {
        require(colors.isNotEmpty())
        val seed = colors.first().let { if (OklchPalette.chroma(it) >= 0.08f) it else colors.maxBy(OklchPalette::chroma) }
        val (h, rawS, _) = toHsl(seed); val s = if (OklchPalette.chroma(seed) < 0.08f) 0f else rawS.coerceIn(0.25f, 0.60f)
        val aSeed = colors.getOrNull(1)?.takeIf { OklchPalette.chroma(it) >= 0.08f }; val aH = aSeed?.let { toHsl(it).first } ?: h
        val aS = when { aSeed != null -> toHsl(aSeed).second.coerceIn(0.45f, 0.9f); s == 0f -> 0f; else -> s.coerceIn(0.45f, 0.9f) }
        val top = fromHsl(h, (s * (if (dark) 0.7f else 0.6f)).coerceAtMost(if (dark) 0.6f else 0.55f), if (dark) 0.26f else 0.86f)
        val bottom = fromHsl(h, (s * (if (dark) 0.5f else 0.3f)).coerceAtMost(if (dark) 0.4f else 0.3f), if (dark) 0.07f else 0.96f)
        var accentL = if (dark) 0.68f else 0.42f; var accent = fromHsl(aH, aS, accentL); var onAccent = bestOn(accent)
        while ((contrast(accent, onAccent) < 4.5 || contrast(accent, top) < 4.5) && accentL in 0.05f..0.95f) { accentL += if (dark) 0.03f else -0.03f; accent = fromHsl(aH, aS, accentL); onAccent = bestOn(accent) }
        return ArtworkTheme(accent, onAccent, top, bottom, if (dark) WHITE else NEAR_BLACK)
    }
    fun oklchMeshColors(colors: List<Int>, dark: Boolean = true): List<Int> = SitaraNativeCore.extractOklchPalette(colors.toIntArray(), dark).mesh.toList()
    fun coverTheme(artwork: Artwork, cover: CoverColors?, dark: Boolean): ArtworkTheme = themeFrom(cover?.swatches?.takeIf { it.isNotEmpty() } ?: artwork.colors, dark)
    fun stageScrim(brightest: Int, theme: ArtworkTheme, text: Int): Float { var s = ArtworkScrim.Floor; while (s < 1f && contrast(text, stageBrightest(brightest, theme, s)) < 4.5) s += 0.02f; return s.coerceAtMost(1f) }
    fun stageBrightest(brightest: Int, theme: ArtworkTheme, scrim: Float): Int = over(theme.accent, ArtworkScrim.Glow, over(BLACK, scrim, over(theme.backdropTop, ArtworkScrim.Wash, brightest)))
    private fun over(top: Int, alpha: Float, bottom: Int): Int {
        val ch = { sh: Int -> ((((top shr sh) and 0xFF) * alpha + ((bottom shr sh) and 0xFF) * (1f - alpha)) + 0.5f).toInt().coerceIn(0, 255) }
        return OPAQUE_MASK or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
    private fun bestOn(color: Int) = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK
    fun inkOn(block: Int): Int = OklchPalette.inkOn(block); fun relativeLuminance(argb: Int): Double = OklchPalette.relativeLuminance(argb)
    fun contrast(a: Int, b: Int): Double = OklchPalette.contrast(a, b); fun saturation(argb: Int): Float = toHsl(argb).second
    fun lightness(argb: Int): Float = toHsl(argb).third; fun toHsl(argb: Int) = OklchPalette.toHsl(argb); fun fromHsl(h: Float, s: Float, l: Float) = OklchPalette.fromHsl(h, s, l)
}

object ArtworkScrim { const val Wash = 0.34f; const val Glow = 0.22f; const val Floor = 0.28f; const val Bottom = 0.74f; const val InactiveLyric = 0.78f }

@Composable
fun ArtworkBackdrop(artwork: Artwork, modifier: Modifier = Modifier, look: CoverLook? = rememberCoverLook(artwork), theme: ArtworkTheme = rememberArtworkTheme(artwork, look = look), ambientCanvas: Boolean = false, isPlaying: Boolean = false, showOrbitalRing: Boolean = true, dark: Boolean = true) {
    val reduced = LocalReducedMotion.current; val intensity = LocalAmbientIntensity.current.coerceIn(0f, 1.5f)
    Box(modifier.background(if (dark) SitaraColors.Obsidian else SitaraColors.Alabaster)) {
        if (!LocalArtworkWash.current) return@Box
        val wash = animateArtworkColor(theme.backdropTop, "wash"); val glow = animateArtworkColor(theme.accent, "glow")
        if (!dark) {
            Box(Modifier.fillMaxSize().drawWithCache {
                val sheen = Brush.radialGradient(listOf(glow.copy((0.16f * intensity).coerceAtMost(0.22f)), Color.Transparent), Offset(size.width * 0.50f, size.height * 0.24f), size.maxDimension * 0.62f)
                val paperScrim = Brush.verticalGradient(0f to SitaraColors.Alabaster.copy(0.66f), 0.50f to SitaraColors.Alabaster.copy(0.86f), 1f to SitaraColors.Alabaster)
                onDrawBehind { drawRect(sheen); drawRect(paperScrim) }
            })
            return@Box
        }
        val scrim = animateFloatAsState(remember(look, theme) { ArtworkPalette.stageScrim(look?.colors?.brightest ?: theme.backdropTop, theme, SitaraColors.StageSecondary.toArgb()) }, SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = "scrim").value
        ArtworkMeshCanvas(artwork, look, theme, isPlaying, reduced, Modifier.fillMaxSize().graphicsLayer { alpha = 0.22f })
        if (ambientCanvas && intensity > 0.02f) AmbientOrbitalCanvas(theme, isPlaying, Modifier.fillMaxSize().graphicsLayer { alpha = 0.20f }, showOrbitalRing)
        Box(Modifier.fillMaxSize().drawWithCache {
            val shade = Brush.verticalGradient(0f to SitaraColors.Obsidian.copy(maxOf(scrim, 0.74f)), 0.48f to SitaraColors.Obsidian.copy(maxOf(scrim, 0.85f)), 0.80f to SitaraColors.Obsidian.copy(0.92f), 1f to SitaraColors.Obsidian.copy(0.96f))
            val sheen = Brush.radialGradient(listOf(glow.copy((ArtworkScrim.Glow * 0.35f * intensity).coerceAtMost(0.10f)), Color.Transparent), Offset(size.width * 0.50f, size.height * 0.28f), size.maxDimension * 0.62f)
            onDrawBehind { drawRect(wash.copy(ArtworkScrim.Wash * 0.08f * intensity)); drawRect(shade); drawRect(sheen) }
        })
    }
}

fun smootherStep(t: Float): Float = t.coerceIn(0f, 1f).let { x -> x * x * x * (x * (x * 6f - 15f) + 10f) }
fun rec709Luma(argb: Int): Float = 0.2126f * (((argb shr 16) and 0xFF) / 255f) + 0.7152f * (((argb shr 8) and 0xFF) / 255f) + 0.0722f * ((argb and 0xFF) / 255f)
fun softKneeLuma(luma: Float): Float = if (luma > 0.44f) 0.44f + (luma - 0.44f) * 0.28f else luma
fun applySoftKneeLumaCap(argb: Int): Int {
    val luma = rec709Luma(argb); if (luma <= 0.44f || luma <= 1e-5f) return argb or OPAQUE_MASK; val s = softKneeLuma(luma) / luma
    return OPAQUE_MASK or ((((argb shr 16) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((((argb shr 8) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 8) or ((argb and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255)
}
fun hueDistanceDegrees(h1: Float, h2: Float): Float = abs((((h1 % 360f) + 360f) % 360f) - (((h2 % 360f) + 360f) % 360f)).let { min(it, 360f - it) }
internal fun isAchromaticColor(argb: Int): Boolean = OklchPalette.chroma(argb) < 0.04f || OklchPalette.toHsl(argb).second < 0.12f
fun refineMeshColor(argb: Int): Int {
    if (isAchromaticColor(argb)) return OklchPalette.fromHsl(0f, 0f, softKneeLuma(rec709Luma(argb)).coerceIn(0.12f, MAX_CAPPED_LUMA))
    val (h, s, l) = OklchPalette.toHsl(argb); val boost = 1.35f - smootherStep(((s - 0.12f) / 0.70f).coerceIn(0f, 1f)) * (1.35f - 1.18f)
    return applySoftKneeLumaCap(OklchPalette.fromHsl(h, (s * boost).coerceIn(0.24f, 0.94f), l.coerceIn(0.20f, 0.56f)))
}
fun clampMeshSlotOklch(argb: Int): Int {
    val ok = OklchPalette.srgbToOklch(argb)
    val c = if (ok.c < 0.02f) 0f else (ok.c * 1.4f).coerceIn(0.07f, 0.16f)
    return OklchPalette.oklchToSrgb(ok.l.coerceIn(0.13f, 0.27f), c, ok.h)
}

data class MeshPalette(val primary: Int, val secondary: Int, val tertiary: Int, val quaternary: Int, val isAchromatic: Boolean) {
    val slots: List<Int> get() = listOf(primary, secondary, tertiary, quaternary)
    companion object {
        private val DEFAULT_PALETTE = MeshPalette(0xFF1A1816.toInt(), 0xFF221E1A.toInt(), 0xFF16161A.toInt(), 0xFF121214.toInt(), true)
        private val FILL_OFFSETS = listOf(Triple(28f, 0.96f, 1.12f), Triple(-32f, 0.90f, 0.84f), Triple(56f, 0.86f, 1.04f), Triple(-58f, 0.88f, 0.92f), Triple(92f, 0.82f, 1.00f), Triple(-92f, 0.84f, 0.88f), Triple(135f, 0.80f, 0.96f))
        fun fromPixels(pixels: IntArray, width: Int = 0, height: Int = 0): MeshPalette {
            if (pixels.isEmpty()) return DEFAULT_PALETTE
            val (gw, gh) = if (width > 0 && height > 0 && width * height <= pixels.size) width to height else sqrt(pixels.size.toDouble()).toInt().let { if (it * it == pixels.size && it > 1) it to it else pixels.size to 1 }
            val binW = FloatArray(24); val binR = FloatArray(24); val binG = FloatArray(24); val binB = FloatArray(24); val binSat = FloatArray(24)
            var achromW = 0f; var achromLuma = 0f; val halfW = max((gw - 1) * 0.5f, 1f); val halfH = max((gh - 1) * 0.5f, 1f)
            for (idx in 0 until min(gw * gh, pixels.size)) {
                val argb = pixels[idx] or OPAQUE_MASK; val nx = if (gw > 1) (idx % gw - halfW) / halfW else 0f; val ny = if (gh > 1) (idx / gw - halfH) / halfH else 0f
                val w = 0.80f + 0.20f * smootherStep(1f - min(hypot(nx.toDouble(), ny.toDouble()).toFloat() / 1.4142135f, 1f))
                if (isAchromaticColor(argb)) { achromW += w; achromLuma += rec709Luma(argb) * w } else {
                    val (h, s, _) = OklchPalette.toHsl(argb); val bin = (((h % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)
                    binW[bin] += w; binR[bin] += ((argb shr 16) and 0xFF) * w; binG[bin] += ((argb shr 8) and 0xFF) * w; binB[bin] += (argb and 0xFF) * w; binSat[bin] += s * w
                }
            }
            val chromW = binW.sum(); val totalW = achromW + chromW; val fallback = if (achromW > 1e-4f) achromLuma / achromW else 0.22f
            if (totalW <= 1e-4f || chromW / totalW < 0.12f) return buildAchromaticPalette(fallback)
            val buckets = (0 until 24).mapNotNull { i ->
                val w = binW[i].takeIf { it > 0f } ?: return@mapNotNull null
                val mean = OPAQUE_MASK or ((binR[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((binG[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 8) or (binB[i] / w + 0.5f).toInt().coerceIn(0, 255)
                if (isAchromaticColor(mean)) null else refineMeshColor(mean).let { r -> Triple(r, w, w * (0.55f + 0.45f * smootherStep((binSat[i] / w).coerceIn(0f, 1f)))) }
            }
            val primary = buckets.maxByOrNull { it.second } ?: return buildAchromaticPalette(fallback)
            return completeChromaticPalette((listOf(primary) + buckets.filter { it !== primary }.sortedByDescending { it.third }).map { it.first to OklchPalette.toHsl(it.first).first })
        }
        fun fromColors(colors: List<Int>): MeshPalette {
            if (colors.isEmpty()) return DEFAULT_PALETTE; val chromatic = colors.filterNot(::isAchromaticColor)
            if (chromatic.isEmpty()) return buildAchromaticPalette(colors.map(::rec709Luma).average().toFloat())
            return completeChromaticPalette(chromatic.map { val r = refineMeshColor(it); r to OklchPalette.toHsl(r).first })
        }
        fun fromArtwork(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme): MeshPalette {
            if (look != null) {
                val w = look.thumbnail.width; val h = look.thumbnail.height
                if (w > 0 && h > 0) runCatching { IntArray(w * h).also(look.thumbnail::readPixels) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return fromPixels(it, w, h) }
                return fromColors(look.colors.swatches + artwork.colors + listOf(theme.backdropTop, theme.accent))
            }
            return fromColors(artwork.colors + listOf(theme.backdropTop, theme.accent))
        }
        private fun buildAchromaticPalette(meanLuma: Float) = softKneeLuma(meanLuma).coerceIn(0.16f, 0.36f).let { b ->
            MeshPalette(OklchPalette.fromHsl(0f, 0f, b), OklchPalette.fromHsl(0f, 0f, (b * 0.72f).coerceIn(0.11f, 0.26f)), OklchPalette.fromHsl(0f, 0f, (b * 1.28f).coerceIn(0.24f, 0.44f)), OklchPalette.fromHsl(0f, 0f, (b * 0.56f).coerceIn(0.09f, 0.20f)), true)
        }
        private fun completeChromaticPalette(candidates: List<Pair<Int, Float>>): MeshPalette {
            val selected = ArrayList<Int>(4); val hues = ArrayList<Float>(4)
            for ((c, h) in candidates) { if (selected.size >= 4) break; if (hues.all { hueDistanceDegrees(h, it) >= 15f }) { selected += c; hues += h } }
            val seed = selected.first(); val (sh, ss, sl) = OklchPalette.toHsl(seed)
            for ((deg, satMul, lumMul) in FILL_OFFSETS) { if (selected.size >= 4) break; val c = applySoftKneeLumaCap(OklchPalette.fromHsl(((sh + deg) % 360f + 360f) % 360f, (ss * satMul).coerceIn(0.28f, 0.92f), (sl * lumMul).coerceIn(0.22f, 0.54f))); val h = OklchPalette.toHsl(c).first; if (hues.all { hueDistanceDegrees(h, it) >= 15f }) { selected += c; hues += h } }
            while (selected.size < 4) selected += seed; return MeshPalette(selected[0], selected[1], selected[2], selected[3], false)
        }
    }
}

@Composable private fun InfiniteTransition.meshPhase(ms: Int, label: String) = animateFloat(0f, TWO_PI, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label)

@Composable
fun ArtworkMeshCanvas(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme, isPlaying: Boolean, reduced: Boolean, modifier: Modifier = Modifier) {
    val palette = remember(artwork, look, theme) { MeshPalette.fromArtwork(artwork, look, theme) }; val intensity = LocalAmbientIntensity.current.coerceIn(0f, 1.5f)
    val cs = palette.slots.mapIndexed { i, argb -> animateArtworkColor(clampMeshSlotOklch(argb), "m$i") }
    val grain = remember { ShaderBrush(BitmapShader(grainNoiseTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)) }
    val audioEnergy = LocalAudioEnergy.current; val thumb = look?.thumbnail; val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "meshFlow") else null
    val ps = listOf(17_300, 23_900, 31_100, 41_900).mapIndexed { i, ms -> tr?.meshPhase(ms, "mP$i") }
    Box(modifier.drawWithCache {
        val w = size.width; val h = size.height; val maxD = size.maxDimension.coerceAtLeast(1f)
        val baseWash = Brush.linearGradient(0f to cs[0].copy(0.90f), 0.48f to cs[1].copy(0.76f), 1f to cs[3].copy(0.92f), start = Offset.Zero, end = Offset(w, h))
        val pools = listOf(0.78f to maxD * 0.78f, 0.68f to maxD * 0.72f, 0.56f to maxD * 0.62f, 0.54f to maxD * 0.64f).mapIndexed { i, (a, r) -> smootherStepRadialBrush(cs[i], a * intensity, r) to r }
        val ribbonBrush = Brush.linearGradient(0f to Color.Transparent, 0.22f to cs[2].copy(0.24f), 0.55f to cs[1].copy(0.28f), 0.82f to cs[0].copy(0.16f), 1f to Color.Transparent, start = Offset(0f, h * 0.24f), end = Offset(w, h * 0.68f))
        val strokes = listOf(0.40f to Stroke(maxD * 0.17f, cap = StrokeCap.Round), 0.50f to Stroke(maxD * 0.085f, cap = StrokeCap.Round), 0.32f to Stroke(maxD * 0.032f, cap = StrokeCap.Round))
        val path = Path(); val ow = (w * 1.18f).roundToInt().coerceAtLeast(1); val oh = (h * 1.18f).roundToInt().coerceAtLeast(1)
        val osOff = IntOffset(((w - ow) * 0.5f).roundToInt(), ((h - oh) * 0.5f).roundToInt()); val osSz = IntSize(ow, oh)
        onDrawBehind {
            val p0 = ps[0]?.value ?: 0.55f; val p1 = ps[1]?.value ?: 2.15f; val p2 = ps[2]?.value ?: 1.10f; val p3 = ps[3]?.value ?: 4.20f
            val e = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f; drawRect(baseWash)
            if (thumb != null && w >= 1f && h >= 1f && intensity > 0.05f) drawImage(thumb, dstOffset = osOff, dstSize = osSz, alpha = (0.36f * intensity).coerceAtMost(0.45f), filterQuality = FilterQuality.Medium)
            listOf(Triple(0.24f + 0.14f * cos(p0), 0.24f + 0.10f * sin(p0), 0.08f), Triple(0.76f + 0.13f * cos(p1 + 1.2f), 0.64f + 0.12f * sin(p1), 0.06f), Triple(0.78f + 0.12f * sin(p2), 0.20f + 0.11f * cos(p2), 0.09f), Triple(0.22f + 0.13f * sin(p3 + 0.7f), 0.76f + 0.10f * cos(p3), 0.05f)).forEachIndexed { idx, (fx, fy, amp) -> translate(w * fx, h * fy) { drawCircle(pools[idx].first, pools[idx].second * (1f + e * amp), Offset.Zero) } }
            val ws = sin(p0 + p2) * h * 0.055f; val wl = cos(p1) * h * 0.045f; path.reset(); path.moveTo(-w * 0.12f, h * 0.40f + ws); path.cubicTo(w * 0.28f, h * 0.18f - wl, w * 0.66f, h * 0.62f + wl, w * 1.12f, h * 0.34f - ws)
            val boost = ((1f + e * 0.32f) * intensity).coerceAtMost(1.35f); strokes.forEach { (a, s) -> drawPath(path, ribbonBrush, alpha = a * boost, style = s) }; drawRect(grain, alpha = 0.015f)
        }
    })
}

@Composable
fun AmbientOrbitalCanvas(theme: ArtworkTheme, isPlaying: Boolean, modifier: Modifier = Modifier, showOrbitalRing: Boolean = true) {
    if (!LocalArtworkWash.current) return
    val reduced = LocalReducedMotion.current; val audioEnergy = LocalAudioEnergy.current
    val accent = animateArtworkColor(theme.accent, "orbAccent"); val companion = animateArtworkColor(remember(theme) { ambientCompanionColor(theme) }, "orbComp")
    val starlight = remember(accent) { lerp(SitaraColors.Saffron, accent, 0.25f) }; val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "orbital") else null
    val orbitDeg = tr?.animateFloat(0f, 360f, infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart), "orbitDeg"); val drift = tr?.meshPhase(18_000, "drift")
    Box(modifier.drawWithCache {
        val minD = size.minDimension; val maxD = size.maxDimension; val cx = size.width * 0.5f; val cy = size.height * 0.36f; val r1 = maxD * 0.56f; val r2 = maxD * 0.48f
        val bloom1 = Brush.radialGradient(listOf(accent.copy(0.46f), accent.copy(0.16f), Color.Transparent), Offset.Zero, r1); val bloom2 = Brush.radialGradient(listOf(companion.copy(0.40f), companion.copy(0.12f), Color.Transparent), Offset.Zero, r2)
        val orbitR = minD * 0.43f; val glowR = 24.dp.toPx(); val sr = 6.dp.toPx(); val si = sr * 0.24f
        val starPath = Path().apply { moveTo(0f, -sr); quadraticTo(si, -si, sr, 0f); quadraticTo(si, si, 0f, sr); quadraticTo(-si, si, -sr, 0f); quadraticTo(-si, -si, 0f, -sr); close() }
        val starGlow = Brush.radialGradient(listOf(starlight.copy(0.76f), starlight.copy(0.20f), Color.Transparent), Offset.Zero, glowR); val ringStroke = Stroke(0.9.dp.toPx()); val arcStroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round); val dx = size.width * 0.16f; val dy = size.height * 0.10f
        onDrawBehind {
            val deg = orbitDeg?.value ?: -42f; val ph = drift?.value ?: 0.65f; val pulse = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
            translate(cx - size.width * 0.12f + cos(ph) * dx, cy - size.height * 0.06f + sin(ph * 2f) * dy) { drawCircle(bloom1, r1 * (1f + pulse * 0.07f), Offset.Zero) }
            translate(cx + size.width * 0.16f - cos(ph) * dx, size.height * 0.64f + sin(ph) * dy) { drawCircle(bloom2, r2 * (1f + pulse * 0.05f), Offset.Zero) }
            if (showOrbitalRing) {
                translate(cx, cy) {
                    drawCircle(Color.White.copy(0.10f), minD * 0.33f, Offset.Zero, style = ringStroke); drawCircle(accent.copy(0.18f), minD * 0.53f, Offset.Zero, style = ringStroke)
                    drawArc(starlight.copy(0.40f), deg - 64f, 64f, false, Offset(-orbitR, -orbitR), Size(orbitR * 2f, orbitR * 2f), style = arcStroke)
                    val (sx, sy) = ambientOrbitPosition(deg, orbitR); translate(sx, sy) { drawCircle(starGlow, glowR * (1f + pulse * 0.20f), Offset.Zero); drawPath(starPath, Color.White.copy(0.80f)) }
                }
            }
        }
    })
}

internal fun ambientCompanionColor(theme: ArtworkTheme): Int = OklchPalette.toHsl(theme.accent).let { (h, s, _) -> if (s < 0.08f) 0xFFFF9F1C.toInt() else OklchPalette.fromHsl((h + 38f) % 360f, s.coerceIn(0.45f, 0.85f), 0.56f) }
internal fun ambientOrbitPosition(angleDeg: Float, radius: Float): Pair<Float, Float> = (angleDeg * (PI / 180.0).toFloat()).let { (cos(it) * radius) to (sin(it) * radius) }

fun Modifier.artworkChromaticGlow(color: Color, cornerRadius: Dp = SitaraRadius.Artwork, alpha: Float = 0.56f): Modifier = drawWithCache {
    val peak = alpha.coerceIn(0f, 1f); val baseCorner = cornerRadius.toPx(); val maxSpread = 32.dp.toPx(); var prevCum = 0f
    val rings = (11 downTo 0).map { i -> val t = peak * (1f - smootherStep(i / 12f)); val s = ((t - prevCum) / (1f - prevCum).coerceAtLeast(1e-4f)).coerceIn(0f, 1f); prevCum = t; val spread = maxSpread * ((i + 1) / 12f); Triple(color.copy(s), Offset(-spread, -spread * 0.56f + spread * 0.34f), Size(size.width + spread * 2f, size.height + spread * 1.66f) to CornerRadius(baseCorner + spread * 0.62f)) }
    onDrawBehind { if (peak > 0.001f && size.width >= 1f && size.height >= 1f) rings.forEach { (c, tl, sc) -> drawRoundRect(c, tl, sc.first, sc.second) } }
}

private val COVER_BUCKETS = intArrayOf(120, 240, 544, 1080); private val RESIZABLE_HOST = Regex("^https://[^/]+\\.(googleusercontent|ggpht)\\.com/"); private val VIDEO_THUMBNAIL = Regex("^https://i\\d*\\.ytimg\\.com/vi(_webp)?/")
fun coverUrlOf(artwork: Artwork): String? = artwork.imageUrl?.takeIf { it.isNotBlank() }
fun sizedCoverUrl(url: String, px: Int): String = if (!RESIZABLE_HOST.containsMatchIn(url)) url else { val s = if (px <= 0) 544 else COVER_BUCKETS.firstOrNull { it >= px } ?: COVER_BUCKETS.last(); url.replace(Regex("=w\\d+-h\\d+"), "=w$s-h$s").replace(Regex("=s\\d+(?=-|$)"), "=s$s") }
fun needsSquareCrop(url: String): Boolean = VIDEO_THUMBNAIL.containsMatchIn(url)
fun videoThumbnailSquare(width: Int, height: Int): IntRect = minOf(height, width * 9 / 16).coerceAtLeast(1).let { s -> IntRect((width - s) / 2, (height - s) / 2, (width - s) / 2 + s, (height - s) / 2 + s) }
fun sitaraImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context).components { add(CoverMapper) }.build()
private val CoverMapper = Mapper<Artwork, String> { artwork, options -> coverUrlOf(artwork)?.let { sizedCoverUrl(it, maxOf(options.size.width.pxOrElse { 0 }, options.size.height.pxOrElse { 0 })) } }
private object VideoThumbnailCrop : Transformation() { override val cacheKey = "app.sitara.videoThumbnailSquare"; override suspend fun transform(input: Bitmap, size: CoilSize) = videoThumbnailSquare(input.width, input.height).let { Bitmap.createBitmap(input, it.left, it.top, it.width, it.height) } }
internal fun coverRequest(context: Context, artwork: Artwork, crossfade: Boolean): ImageRequest? = coverUrlOf(artwork)?.let { url -> ImageRequest.Builder(context).data(artwork).crossfade(crossfade).apply { if (needsSquareCrop(url)) transformations(VideoThumbnailCrop) }.build() }
class CoverLook(val colors: CoverColors, val thumbnail: ImageBitmap); class CoverArt(val bitmap: Bitmap, val colors: CoverColors)
internal fun coverColorsOf(bitmap: Bitmap): CoverColors {
    val grid = Bitmap.createScaledBitmap(bitmap, 8, 8, true); val brightest = IntArray(64).also { grid.getPixels(it, 0, 8, 0, 0, 8, 8) }.maxBy { ArtworkPalette.relativeLuminance(it) } or OPAQUE_MASK
    val p = Palette.from(bitmap).generate(); val dom = p.dominantSwatch ?: return CoverColors(listOf(brightest), brightest)
    return CoverColors(listOf(dom.rgb, (p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: dom).rgb), brightest)
}
internal fun paletteRequest(context: Context, artwork: Artwork): ImageRequest? = coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(128)?.allowHardware(false)?.build()
private val coverLooks = LruCache<Artwork, CoverLook>(32)
private suspend fun <T> decodeCover(context: Context, request: ImageRequest?, transform: (Bitmap) -> T): T? { val req = request ?: return null; val loader = SingletonImageLoader.get(context); val result = loader.execute(req) as? SuccessResult ?: return null; return withContext(loader.defaults.decoderCoroutineContext) { transform(result.image.toBitmap()) } }
private suspend fun loadCoverLook(context: Context, artwork: Artwork): CoverLook? = coverLooks[artwork] ?: decodeCover(context, paletteRequest(context, artwork)) { bmp -> CoverLook(coverColorsOf(bmp), Bitmap.createScaledBitmap(bmp, 12, 12, true).asImageBitmap()) }?.also { coverLooks.put(artwork, it) }
suspend fun loadCoverArt(context: Context, artwork: Artwork, px: Int): CoverArt? = decodeCover(context, coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(px)?.allowHardware(false)?.build()) { CoverArt(it, coverColorsOf(it)) }
@Composable fun rememberCoverLook(artwork: Artwork): CoverLook? = LocalContext.current.let { ctx -> produceState(coverLooks[artwork], artwork) { value = loadCoverLook(ctx, artwork) }.value }
@Composable fun rememberArtworkTheme(artwork: Artwork, dark: Boolean = true, look: CoverLook? = rememberCoverLook(artwork)): ArtworkTheme = remember(artwork, look, dark) { ArtworkPalette.coverTheme(artwork, look?.colors, dark) }
@Composable fun animateArtworkColor(argb: Int, label: String): Color = animateColorAsState(Color(argb), SitaraMotion.orReduced(LocalReducedMotion.current, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = label).value

@Composable
fun ArtworkImage(artwork: Artwork, modifier: Modifier = Modifier, cornerRadius: Dp = 12.dp, square: Boolean = true) {
    val context = LocalContext.current; val reduced = LocalReducedMotion.current; val request = remember(artwork, reduced) { coverRequest(context, artwork, crossfade = !reduced) }
    val sized = if (square) modifier.aspectRatio(1f) else modifier
    Box(sized.clip(RoundedCornerShape(cornerRadius))) { GeneratedCover(artwork, Modifier.matchParentSize()); if (request != null) AsyncImage(request, contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
}

@Composable
private fun GeneratedCover(artwork: Artwork, modifier: Modifier) {
    val colors = remember(artwork) { artwork.colors.map(::Color).let { if (it.size == 1) it + it else it } }; val seed = remember(artwork) { abs(artwork.colors.fold(17) { acc, c -> acc * 31 + c }) }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val d = size.minDimension; val stroke = d * 0.010f; val c = Offset(w * 0.5f, h * 0.5f); val r = d * 0.36f
        drawRect(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(w, h)))
        drawRect(Brush.radialGradient(listOf(Color.White.copy(0.24f), Color.Transparent), Offset(w * 0.22f, h * 0.20f), d * 0.85f))
        when (seed % 6) {
            0 -> { drawCircle(Color.White.copy(0.10f), r, c); drawCircle(Color.White.copy(0.24f), r, c, style = Stroke(stroke)); drawCircle(Color.White.copy(0.16f), r * 0.56f, c, style = Stroke(stroke)); drawCircle(Color.Black.copy(0.28f), r * 0.16f, c) }
            1 -> { drawArc(Color.White.copy(0.20f), (seed % 4) * 90f, 180f, true, Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f)); drawLine(Color.White.copy(0.16f), Offset(w * 0.14f, h * 0.82f), Offset(w * 0.86f, h * 0.18f), stroke) }
            2 -> { val inset = d * 0.16f; drawRect(Color.White.copy(0.18f), Offset(inset, inset), Size(w - inset * 2f, h - inset * 2f), style = Stroke(stroke)); drawCircle(Color.White.copy(0.22f), d * 0.18f, c, style = Stroke(stroke * 1.4f)) }
            3 -> { (1..4).forEach { i -> drawCircle(Color.White.copy(0.18f / i + 0.08f), d * 0.11f * i, Offset(w * 0.35f, h * 0.62f), style = Stroke(stroke)) } }
            4 -> { drawRect(Color.White.copy(0.12f), Offset(w * 0.38f, h * 0.14f), Size(w * 0.24f, h * 0.72f)); drawCircle(Color.White.copy(0.28f), d * 0.12f, Offset(w * 0.5f, h * 0.34f)) }
            else -> { for (k in 0..3) { val y = h * (0.30f + k * 0.14f); drawLine(Color.White.copy(0.22f - k * 0.04f), Offset(w * 0.12f, y), Offset(w * 0.88f, y - d * 0.10f), stroke * 1.6f, StrokeCap.Round) } }
        }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(0.12f), Color.Transparent, Color.Black.copy(0.26f))))
    }
}

private fun smootherStepRadialBrush(color: Color, peakAlpha: Float, radius: Float): Brush = Brush.radialGradient(*Array(9) { idx -> (idx / 8f).let { t -> t to color.copy(peakAlpha.coerceIn(0f, 1f) * (1f - smootherStep(t))) } }, center = Offset.Zero, radius = radius.coerceAtLeast(1f))
private fun grainNoiseTile(): Bitmap { val size = 64; val px = IntArray(size * size); var state = 0x13572468; for (i in px.indices) { state = state * 1664525 + 1013904223; val v = (state ushr 24) and 0xFF; px[i] = OPAQUE_MASK or (v shl 16) or (v shl 8) or v }; return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888) }
private const val OPAQUE_MASK = 0xFF000000.toInt(); private const val MAX_CAPPED_LUMA = 0.44f + (1f - 0.44f) * 0.28f; private const val TWO_PI = (2.0 * PI).toFloat()
