package app.sitara.music.core.designsystem

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sitara.music.core.model.Artwork
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

fun smootherStep(t: Float): Float = t.coerceIn(0f, 1f).let { x -> x * x * x * (x * (x * 6f - 15f) + 10f) }

fun rec709Luma(argb: Int): Float =
    0.2126f * (((argb shr 16) and 0xFF) / 255f) + 0.7152f * (((argb shr 8) and 0xFF) / 255f) + 0.0722f * ((argb and 0xFF) / 255f)

fun softKneeLuma(luma: Float): Float = if (luma > 0.44f) 0.44f + (luma - 0.44f) * 0.28f else luma

fun applySoftKneeLumaCap(argb: Int): Int {
    val luma = rec709Luma(argb)
    if (luma <= 0.44f || luma <= 1e-5f) return argb or OPAQUE_MASK
    val s = softKneeLuma(luma) / luma
    return OPAQUE_MASK or ((((argb shr 16) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 16) or
        ((((argb shr 8) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 8) or ((argb and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255)
}

fun hueDistanceDegrees(h1: Float, h2: Float): Float =
    abs((((h1 % 360f) + 360f) % 360f) - (((h2 % 360f) + 360f) % 360f)).let { min(it, 360f - it) }

internal fun isAchromaticColor(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF; val g = (argb shr 8) and 0xFF; val b = argb and 0xFF
    return (max(r, max(g, b)) - min(r, min(g, b))) / 255f < 0.04f || ArtworkPalette.toHsl(argb).second < 0.12f
}

fun refineMeshColor(argb: Int): Int {
    if (isAchromaticColor(argb)) return ArtworkPalette.fromHsl(0f, 0f, softKneeLuma(rec709Luma(argb)).coerceIn(0.12f, MAX_CAPPED_LUMA))
    val (h, s, l) = ArtworkPalette.toHsl(argb)
    val boost = 1.35f - smootherStep(((s - 0.12f) / 0.70f).coerceIn(0f, 1f)) * (1.35f - 1.18f)
    return applySoftKneeLumaCap(ArtworkPalette.fromHsl(h, (s * boost).coerceIn(0.24f, 0.94f), l.coerceIn(0.20f, 0.56f)))
}

data class MeshPalette(val primary: Int, val secondary: Int, val tertiary: Int, val quaternary: Int, val isAchromatic: Boolean) {
    val slots: List<Int> get() = listOf(primary, secondary, tertiary, quaternary)

    companion object {
        private val DEFAULT_PALETTE = MeshPalette(0xFF1F2436.toInt(), 0xFF33264A.toInt(), 0xFF1B3A4B.toInt(), 0xFF2B2230.toInt(), false)
        private val FILL_OFFSETS = listOf(
            Triple(28f, 0.96f, 1.12f), Triple(-32f, 0.90f, 0.84f), Triple(56f, 0.86f, 1.04f),
            Triple(-58f, 0.88f, 0.92f), Triple(92f, 0.82f, 1.00f), Triple(-92f, 0.84f, 0.88f), Triple(135f, 0.80f, 0.96f),
        )

        fun fromPixels(pixels: IntArray, width: Int = 0, height: Int = 0): MeshPalette {
            if (pixels.isEmpty()) return DEFAULT_PALETTE
            val (gridW, gridH) = if (width > 0 && height > 0 && width * height <= pixels.size) {
                width to height
            } else {
                sqrt(pixels.size.toDouble()).toInt().let { if (it * it == pixels.size && it > 1) it to it else pixels.size to 1 }
            }
            val binW = FloatArray(24); val binR = FloatArray(24); val binG = FloatArray(24); val binB = FloatArray(24); val binSat = FloatArray(24)
            var achromW = 0f; var achromLuma = 0f
            val halfW = max((gridW - 1) * 0.5f, 1f); val halfH = max((gridH - 1) * 0.5f, 1f)
            for (idx in 0 until min(gridW * gridH, pixels.size)) {
                val argb = pixels[idx] or OPAQUE_MASK
                val nx = if (gridW > 1) (idx % gridW - halfW) / halfW else 0f
                val ny = if (gridH > 1) (idx / gridW - halfH) / halfH else 0f
                val w = 0.80f + 0.20f * smootherStep(1f - min(hypot(nx.toDouble(), ny.toDouble()).toFloat() / 1.4142135f, 1f))
                if (isAchromaticColor(argb)) {
                    achromW += w; achromLuma += rec709Luma(argb) * w
                } else {
                    val (h, s, _) = ArtworkPalette.toHsl(argb)
                    val bin = (((h % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23)
                    binW[bin] += w; binR[bin] += ((argb shr 16) and 0xFF) * w; binG[bin] += ((argb shr 8) and 0xFF) * w
                    binB[bin] += (argb and 0xFF) * w; binSat[bin] += s * w
                }
            }
            val chromW = binW.sum(); val totalW = achromW + chromW
            val fallbackLuma = if (achromW > 1e-4f) achromLuma / achromW else 0.22f
            if (totalW <= 1e-4f || chromW / totalW < 0.12f) return buildAchromaticPalette(fallbackLuma)
            val buckets = (0 until 24).mapNotNull { i ->
                val w = binW[i].takeIf { it > 0f } ?: return@mapNotNull null
                val mean = OPAQUE_MASK or ((binR[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 16) or
                    ((binG[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 8) or (binB[i] / w + 0.5f).toInt().coerceIn(0, 255)
                if (isAchromaticColor(mean)) return@mapNotNull null
                val refined = refineMeshColor(mean)
                MeshBucket(refined, ArtworkPalette.toHsl(refined).first, w, w * (0.55f + 0.45f * smootherStep((binSat[i] / w).coerceIn(0f, 1f))))
            }
            if (buckets.isEmpty()) return buildAchromaticPalette(fallbackLuma)
            val primary = buckets.maxBy { it.weight }
            val selected = mutableListOf(primary.refined); val hues = mutableListOf(primary.hue)
            for (c in buckets.filter { it !== primary }.sortedByDescending { it.salience }) {
                if (selected.size >= 4) break
                if (hues.all { hueDistanceDegrees(c.hue, it) >= 15f }) { selected += c.refined; hues += c.hue }
            }
            return completeChromaticPalette(selected, hues)
        }

        fun fromColors(colors: List<Int>): MeshPalette {
            if (colors.isEmpty()) return DEFAULT_PALETTE
            val chromatic = colors.filterNot(::isAchromaticColor)
            if (chromatic.isEmpty()) return buildAchromaticPalette(colors.map(::rec709Luma).average().toFloat())
            val selected = ArrayList<Int>(4); val hues = ArrayList<Float>(4)
            for (raw in chromatic) {
                if (selected.size >= 4) break
                val refined = refineMeshColor(raw); val hue = ArtworkPalette.toHsl(refined).first
                if (hues.all { hueDistanceDegrees(hue, it) >= 15f }) { selected += refined; hues += hue }
            }
            return completeChromaticPalette(selected, hues)
        }

        fun fromArtwork(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme): MeshPalette {
            if (look != null) {
                val w = look.thumbnail.width; val h = look.thumbnail.height
                if (w > 0 && h > 0) runCatching { IntArray(w * h).also(look.thumbnail::readPixels) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return fromPixels(it, w, h) }
                return fromColors(look.colors.swatches + artwork.colors + listOf(theme.backdropTop, theme.accent))
            }
            return fromColors(artwork.colors + listOf(theme.backdropTop, theme.accent))
        }

        private fun buildAchromaticPalette(meanLuma: Float): MeshPalette {
            val base = softKneeLuma(meanLuma).coerceIn(0.16f, 0.36f)
            return MeshPalette(
                ArtworkPalette.fromHsl(0f, 0f, base), ArtworkPalette.fromHsl(0f, 0f, (base * 0.72f).coerceIn(0.11f, 0.26f)),
                ArtworkPalette.fromHsl(0f, 0f, (base * 1.28f).coerceIn(0.24f, 0.44f)), ArtworkPalette.fromHsl(0f, 0f, (base * 0.56f).coerceIn(0.09f, 0.20f)),
                isAchromatic = true,
            )
        }

        private fun completeChromaticPalette(selected: MutableList<Int>, hues: MutableList<Float>): MeshPalette {
            val seed = selected.first()
            val (seedH, seedS, seedL) = ArtworkPalette.toHsl(seed)
            for ((deg, satMul, lumMul) in FILL_OFFSETS) {
                if (selected.size >= 4) break
                val c = applySoftKneeLumaCap(ArtworkPalette.fromHsl(((seedH + deg) % 360f + 360f) % 360f, (seedS * satMul).coerceIn(0.28f, 0.92f), (seedL * lumMul).coerceIn(0.22f, 0.54f)))
                val h = ArtworkPalette.toHsl(c).first
                if (hues.all { hueDistanceDegrees(h, it) >= 15f }) { selected += c; hues += h }
            }
            while (selected.size < 4) selected += seed
            return MeshPalette(selected[0], selected[1], selected[2], selected[3], isAchromatic = false)
        }
    }
}

@Composable
private fun InfiniteTransition.meshPhase(periodMs: Int, label: String) =
    animateFloat(0f, TWO_PI, infiniteRepeatable(tween(periodMs, easing = LinearEasing), RepeatMode.Restart), label)

@Composable
fun ArtworkMeshCanvas(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme, isPlaying: Boolean, reduced: Boolean, modifier: Modifier = Modifier) {
    val palette = remember(artwork, look, theme) { MeshPalette.fromArtwork(artwork, look, theme) }
    val c0 = animateArtworkColor(palette.primary, "mesh primary"); val c1 = animateArtworkColor(palette.secondary, "mesh secondary")
    val c2 = animateArtworkColor(palette.tertiary, "mesh tertiary"); val c3 = animateArtworkColor(palette.quaternary, "mesh quaternary")
    val audioEnergy = LocalAudioEnergy.current; val thumbnail = look?.thumbnail
    val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "artworkMeshFlow") else null
    val p0State = tr?.meshPhase(17_300, "meshPhase0"); val p1State = tr?.meshPhase(23_900, "meshPhase1")
    val p2State = tr?.meshPhase(31_100, "meshPhase2"); val p3State = tr?.meshPhase(41_900, "meshPhase3")
    Box(
        modifier.drawWithCache {
            val w = size.width; val h = size.height; val maxDim = size.maxDimension.coerceAtLeast(1f)
            val baseWash = Brush.linearGradient(0f to c0.copy(alpha = 0.88f), 0.48f to c1.copy(alpha = 0.72f), 1f to c3.copy(alpha = 0.92f), start = Offset.Zero, end = Offset(w, h))
            val r0 = maxDim * 0.78f; val r1 = maxDim * 0.72f; val r2 = maxDim * 0.62f; val r3 = maxDim * 0.64f
            val pool0 = smootherStepRadialBrush(c0, 0.78f, r0); val pool1 = smootherStepRadialBrush(c1, 0.68f, r1)
            val pool2 = smootherStepRadialBrush(c2, 0.56f, r2); val pool3 = smootherStepRadialBrush(c3, 0.54f, r3)
            val ribbonBrush = Brush.linearGradient(
                0f to Color.Transparent, 0.22f to c2.copy(alpha = 0.24f), 0.55f to c1.copy(alpha = 0.28f), 0.82f to c0.copy(alpha = 0.16f), 1f to Color.Transparent,
                start = Offset(0f, h * 0.24f), end = Offset(w, h * 0.68f),
            )
            val ribbonWide = Stroke(maxDim * 0.17f, cap = StrokeCap.Round); val ribbonMid = Stroke(maxDim * 0.085f, cap = StrokeCap.Round); val ribbonCore = Stroke(maxDim * 0.032f, cap = StrokeCap.Round)
            val ribbonPath = Path()
            val ow = (w * 1.18f).roundToInt().coerceAtLeast(1); val oh = (h * 1.18f).roundToInt().coerceAtLeast(1)
            val overscanOffset = IntOffset(((w - ow) * 0.5f).roundToInt(), ((h - oh) * 0.5f).roundToInt()); val overscanSize = IntSize(ow, oh)
            onDrawBehind {
                val p0 = p0State?.value ?: 0.55f; val p1 = p1State?.value ?: 2.15f; val p2 = p2State?.value ?: 1.10f; val p3 = p3State?.value ?: 4.20f
                val energy = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
                drawRect(baseWash)
                if (thumbnail != null && w >= 1f && h >= 1f) drawImage(thumbnail, dstOffset = overscanOffset, dstSize = overscanSize, alpha = 0.42f, filterQuality = FilterQuality.Medium)
                translate(w * (0.24f + 0.14f * cos(p0)), h * (0.24f + 0.10f * sin(p0))) { drawCircle(pool0, r0 * (1f + energy * 0.08f), Offset.Zero) }
                translate(w * (0.76f + 0.13f * cos(p1 + 1.2f)), h * (0.64f + 0.12f * sin(p1))) { drawCircle(pool1, r1 * (1f + energy * 0.06f), Offset.Zero) }
                translate(w * (0.78f + 0.12f * sin(p2)), h * (0.20f + 0.11f * cos(p2))) { drawCircle(pool2, r2 * (1f + energy * 0.09f), Offset.Zero) }
                translate(w * (0.22f + 0.13f * sin(p3 + 0.7f)), h * (0.76f + 0.10f * cos(p3))) { drawCircle(pool3, r3 * (1f + energy * 0.05f), Offset.Zero) }
                val waveShift = sin(p0 + p2) * h * 0.055f; val waveLift = cos(p1) * h * 0.045f
                ribbonPath.reset()
                ribbonPath.moveTo(-w * 0.12f, h * 0.40f + waveShift)
                ribbonPath.cubicTo(w * 0.28f, h * 0.18f - waveLift, w * 0.66f, h * 0.62f + waveLift, w * 1.12f, h * 0.34f - waveShift)
                val boost = (1f + energy * 0.32f).coerceAtMost(1.35f)
                drawPath(ribbonPath, ribbonBrush, alpha = 0.42f * boost, style = ribbonWide)
                drawPath(ribbonPath, ribbonBrush, alpha = 0.52f * boost, style = ribbonMid)
                drawPath(ribbonPath, ribbonBrush, alpha = 0.34f * boost, style = ribbonCore)
            }
        },
    )
}

fun Modifier.artworkChromaticGlow(color: Color, cornerRadius: Dp = SitaraRadius.Artwork, alpha: Float = 0.48f): Modifier = drawWithCache {
    val peakAlpha = alpha.coerceIn(0f, 1f); val baseCornerPx = cornerRadius.toPx(); val maxSpreadPx = 28.dp.toPx()
    var prevCum = 0f
    val rings = (11 downTo 0).map { i ->
        val target = peakAlpha * (1f - smootherStep(i / 12f))
        val step = ((target - prevCum) / (1f - prevCum).coerceAtLeast(1e-4f)).coerceIn(0f, 1f)
        prevCum = target
        val spread = maxSpreadPx * ((i + 1) / 12f); val rc = baseCornerPx + spread * 0.62f
        GlowRing(color.copy(alpha = step), Offset(-spread, -spread * 0.62f + spread * 0.28f), Size(size.width + spread * 2f, size.height + spread * 1.62f), CornerRadius(rc, rc))
    }
    onDrawBehind {
        if (peakAlpha <= 0.001f || size.width < 1f || size.height < 1f) return@onDrawBehind
        for (ring in rings) drawRoundRect(ring.color, ring.topLeft, ring.size, ring.cornerRadius)
    }
}

private class MeshBucket(val refined: Int, val hue: Float, val weight: Float, val salience: Float)
private class GlowRing(val color: Color, val topLeft: Offset, val size: Size, val cornerRadius: CornerRadius)

private fun smootherStepRadialBrush(color: Color, peakAlpha: Float, radius: Float): Brush = Brush.radialGradient(
    *Array(9) { idx -> (idx / 8f).let { t -> t to color.copy(alpha = peakAlpha * (1f - smootherStep(t))) } },
    center = Offset.Zero, radius = radius.coerceAtLeast(1f),
)

private const val OPAQUE_MASK = 0xFF000000.toInt()
private const val MAX_CAPPED_LUMA = 0.44f + (1f - 0.44f) * 0.28f
private const val TWO_PI = (2.0 * PI).toFloat()
