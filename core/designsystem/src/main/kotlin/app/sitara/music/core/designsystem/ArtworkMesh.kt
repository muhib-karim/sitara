package app.sitara.music.core.designsystem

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

/** C2-continuous quintic smoothstep (`6t⁵ - 15t⁴ + 10t³`), clamped to `[0f, 1f]`. */
fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

/** Standard Rec.709 perceptual luma in `[0f, 1f]` from packed ARGB. */
fun rec709Luma(argb: Int): Float {
    val r = ((argb shr 16) and 0xFF) / 255f
    val g = ((argb shr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

/** Rec.709 soft-knee luma cap: compresses luma above `0.44` via `0.44 + (luma - 0.44) * 0.28`. */
fun softKneeLuma(luma: Float): Float =
    if (luma > LUMA_KNEE) LUMA_KNEE + (luma - LUMA_KNEE) * LUMA_KNEE_SLOPE else luma

/** Applies [softKneeLuma] uniformly across RGB channels so hue stays intact while glare is tamed. */
fun applySoftKneeLumaCap(argb: Int): Int {
    val luma = rec709Luma(argb)
    if (luma <= LUMA_KNEE || luma <= 1e-5f) return argb or OPAQUE_MASK
    val scale = softKneeLuma(luma) / luma
    val r = (((argb shr 16) and 0xFF) * scale + 0.5f).toInt().coerceIn(0, 255)
    val g = (((argb shr 8) and 0xFF) * scale + 0.5f).toInt().coerceIn(0, 255)
    val b = ((argb and 0xFF) * scale + 0.5f).toInt().coerceIn(0, 255)
    return OPAQUE_MASK or (r shl 16) or (g shl 8) or b
}

/** Shortest circular angular distance in degrees `[0f, 180f]` between two hues. */
fun hueDistanceDegrees(h1: Float, h2: Float): Float {
    val a = ((h1 % 360f) + 360f) % 360f
    val b = ((h2 % 360f) + 360f) % 360f
    val diff = abs(a - b)
    return min(diff, 360f - diff)
}

/** True when [argb] is achromatic (`S < 0.12` or near-zero chroma), protecting greys from warm/maroon drift. */
internal fun isAchromaticColor(argb: Int): Boolean {
    val r = (argb shr 16) and 0xFF
    val g = (argb shr 8) and 0xFF
    val b = argb and 0xFF
    val chroma = (max(r, max(g, b)) - min(r, min(g, b))) / 255f
    if (chroma < ACHROMATIC_CHROMA_THRESHOLD) return true
    val (_, s, _) = ArtworkPalette.toHsl(argb)
    return s < ACHROMATIC_SAT_THRESHOLD
}

/**
 * Anti-muddy mesh color refinement:
 * - Achromatic guard (`S < 0.12`): locks saturation to `0f` so grey/white/charcoal covers stay pure neutral.
 * - Chromatic boost (`1.18x..1.35x`): lifts muted hues smoothly via [smootherStep] so backdrops stay luminous.
 * - Rec.709 soft-knee luma cap (`> 0.44`): prevents neon/white covers from washing out text or controls.
 */
fun refineMeshColor(argb: Int): Int {
    if (isAchromaticColor(argb)) {
        val cappedLuma = softKneeLuma(rec709Luma(argb)).coerceIn(0.12f, MAX_CAPPED_LUMA)
        return ArtworkPalette.fromHsl(0f, 0f, cappedLuma)
    }
    val (h, s, l) = ArtworkPalette.toHsl(argb)
    val t = smootherStep(((s - ACHROMATIC_SAT_THRESHOLD) / 0.70f).coerceIn(0f, 1f))
    val boost = SAT_BOOST_MAX - t * (SAT_BOOST_MAX - SAT_BOOST_MIN)
    val boostedS = (s * boost).coerceIn(0.24f, 0.94f)
    val balancedL = l.coerceIn(0.20f, 0.56f)
    return applySoftKneeLumaCap(ArtworkPalette.fromHsl(h, boostedS, balancedL))
}

/**
 * Four-slot anti-muddy chromatic palette extracted via proportion-preserving smoothstep coarse mesh
 * quantization with `ΔH >= 15°` hue deduplication and Rec.709 soft-knee luma capping.
 */
data class MeshPalette(
    val primary: Int,
    val secondary: Int,
    val tertiary: Int,
    val quaternary: Int,
    val isAchromatic: Boolean,
) {
    val slots: List<Int>
        get() = listOf(primary, secondary, tertiary, quaternary)

    companion object {
        private val DEFAULT_PALETTE = MeshPalette(
            primary = 0xFF1F2436.toInt(),
            secondary = 0xFF33264A.toInt(),
            tertiary = 0xFF1B3A4B.toInt(),
            quaternary = 0xFF2B2230.toInt(),
            isAchromatic = false,
        )

        /**
         * Proportion-preserving smoothstep coarse mesh extraction from raw ARGB [pixels] (e.g. a cover's
         * 12×12 thumbnail). Pixels accumulate in 24 hue bins (15° each) plus an achromatic bin weighted by
         * a smoothstep spatial kernel, preventing complementary covers from averaging into grey mud.
         */
        fun fromPixels(pixels: IntArray, width: Int = 0, height: Int = 0): MeshPalette {
            if (pixels.isEmpty()) return DEFAULT_PALETTE
            val gridW: Int
            val gridH: Int
            if (width > 0 && height > 0 && width * height <= pixels.size) {
                gridW = width
                gridH = height
            } else {
                val side = sqrt(pixels.size.toDouble()).toInt()
                if (side * side == pixels.size && side > 1) {
                    gridW = side
                    gridH = side
                } else {
                    gridW = pixels.size
                    gridH = 1
                }
            }

            val binWeight = FloatArray(HUE_BINS)
            val binR = FloatArray(HUE_BINS)
            val binG = FloatArray(HUE_BINS)
            val binB = FloatArray(HUE_BINS)
            val binSat = FloatArray(HUE_BINS)

            var achromaticWeight = 0f
            var achromaticLumaSum = 0f
            val halfW = max((gridW - 1) * 0.5f, 1f)
            val halfH = max((gridH - 1) * 0.5f, 1f)
            val count = min(gridW * gridH, pixels.size)

            for (idx in 0 until count) {
                val argb = pixels[idx] or OPAQUE_MASK
                val x = idx % gridW
                val y = idx / gridW
                val nx = if (gridW > 1) (x - halfW) / halfW else 0f
                val ny = if (gridH > 1) (y - halfH) / halfH else 0f
                val radialDist = min(hypot(nx.toDouble(), ny.toDouble()).toFloat() / SQRT_TWO, 1f)
                // Smoothstep spatial kernel preserves edge proportions while gently favouring cover mass.
                val w = 0.80f + 0.20f * smootherStep(1f - radialDist)

                if (isAchromaticColor(argb)) {
                    achromaticWeight += w
                    achromaticLumaSum += rec709Luma(argb) * w
                } else {
                    val (h, s, _) = ArtworkPalette.toHsl(argb)
                    val bin = (((h % 360f) + 360f) % 360f / BIN_DEGREES).toInt().coerceIn(0, HUE_BINS - 1)
                    binWeight[bin] += w
                    binR[bin] += ((argb shr 16) and 0xFF) * w
                    binG[bin] += ((argb shr 8) and 0xFF) * w
                    binB[bin] += (argb and 0xFF) * w
                    binSat[bin] += s * w
                }
            }

            var chromaticWeight = 0f
            for (i in 0 until HUE_BINS) chromaticWeight += binWeight[i]
            val totalWeight = achromaticWeight + chromaticWeight
            if (totalWeight <= 1e-4f || chromaticWeight / totalWeight < ACHROMATIC_COVERAGE_THRESHOLD) {
                val meanLuma = if (achromaticWeight > 1e-4f) achromaticLumaSum / achromaticWeight else 0.22f
                return buildAchromaticPalette(meanLuma)
            }

            val buckets = ArrayList<MeshBucket>(HUE_BINS)
            for (i in 0 until HUE_BINS) {
                val w = binWeight[i]
                if (w <= 0f) continue
                val meanR = (binR[i] / w + 0.5f).toInt().coerceIn(0, 255)
                val meanG = (binG[i] / w + 0.5f).toInt().coerceIn(0, 255)
                val meanB = (binB[i] / w + 0.5f).toInt().coerceIn(0, 255)
                val meanArgb = OPAQUE_MASK or (meanR shl 16) or (meanG shl 8) or meanB
                if (isAchromaticColor(meanArgb)) continue
                val refined = refineMeshColor(meanArgb)
                val refinedHue = ArtworkPalette.toHsl(refined).first
                val meanSat = (binSat[i] / w).coerceIn(0f, 1f)
                val salience = w * (0.55f + 0.45f * smootherStep(meanSat))
                buckets += MeshBucket(refined = refined, hue = refinedHue, weight = w, salience = salience)
            }

            if (buckets.isEmpty()) {
                val meanLuma = if (achromaticWeight > 1e-4f) achromaticLumaSum / achromaticWeight else 0.22f
                return buildAchromaticPalette(meanLuma)
            }

            // Dominant area proportion always claims slot 0; subsequent slots balance area and vibrancy.
            val primaryBucket = buckets.maxBy { it.weight }
            val selected = ArrayList<Int>(4)
            val selectedHues = ArrayList<Float>(4)
            selected += primaryBucket.refined
            selectedHues += primaryBucket.hue

            val remaining = buckets
                .filter { it !== primaryBucket }
                .sortedByDescending { it.salience }

            for (candidate in remaining) {
                if (selected.size >= 4) break
                if (selectedHues.all { hueDistanceDegrees(candidate.hue, it) >= MIN_HUE_SEPARATION_DEG }) {
                    selected += candidate.refined
                    selectedHues += candidate.hue
                }
            }

            return completeChromaticPalette(selected, selectedHues)
        }

        /** Extracts a 4-slot anti-muddy [MeshPalette] directly from an ordered list of ARGB [colors]. */
        fun fromColors(colors: List<Int>): MeshPalette {
            if (colors.isEmpty()) return DEFAULT_PALETTE
            val chromatic = colors.filterNot(::isAchromaticColor)
            if (chromatic.isEmpty()) {
                val meanLuma = colors.map(::rec709Luma).average().toFloat()
                return buildAchromaticPalette(meanLuma)
            }

            val selected = ArrayList<Int>(4)
            val selectedHues = ArrayList<Float>(4)
            for (raw in chromatic) {
                if (selected.size >= 4) break
                val refined = refineMeshColor(raw)
                val hue = ArtworkPalette.toHsl(refined).first
                if (selectedHues.all { hueDistanceDegrees(hue, it) >= MIN_HUE_SEPARATION_DEG }) {
                    selected += refined
                    selectedHues += hue
                }
            }

            return completeChromaticPalette(selected, selectedHues)
        }

        /** Extracts the live 4-slot [MeshPalette] from [look]'s thumbnail pixels when decoded, or [artwork] + [theme]. */
        fun fromArtwork(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme): MeshPalette {
            if (look != null) {
                val w = look.thumbnail.width
                val h = look.thumbnail.height
                if (w > 0 && h > 0) {
                    val pixels = runCatching {
                        IntArray(w * h).also { buffer -> look.thumbnail.readPixels(buffer) }
                    }.getOrNull()
                    if (pixels != null && pixels.isNotEmpty()) {
                        return fromPixels(pixels, w, h)
                    }
                }
                val combined = look.colors.swatches + artwork.colors + listOf(theme.backdropTop, theme.accent)
                return fromColors(combined)
            }
            return fromColors(artwork.colors + listOf(theme.backdropTop, theme.accent))
        }

        private fun buildAchromaticPalette(meanLuma: Float): MeshPalette {
            val base = softKneeLuma(meanLuma).coerceIn(0.16f, 0.36f)
            return MeshPalette(
                primary = ArtworkPalette.fromHsl(0f, 0f, base),
                secondary = ArtworkPalette.fromHsl(0f, 0f, (base * 0.72f).coerceIn(0.11f, 0.26f)),
                tertiary = ArtworkPalette.fromHsl(0f, 0f, (base * 1.28f).coerceIn(0.24f, 0.44f)),
                quaternary = ArtworkPalette.fromHsl(0f, 0f, (base * 0.56f).coerceIn(0.09f, 0.20f)),
                isAchromatic = true,
            )
        }

        private fun completeChromaticPalette(selected: MutableList<Int>, selectedHues: MutableList<Float>): MeshPalette {
            val seed = selected.first()
            val (seedH, seedS, seedL) = ArtworkPalette.toHsl(seed)
            val offsets = listOf(
                Triple(28f, 0.96f, 1.12f),
                Triple(-32f, 0.90f, 0.84f),
                Triple(56f, 0.86f, 1.04f),
                Triple(-58f, 0.88f, 0.92f),
                Triple(92f, 0.82f, 1.00f),
                Triple(-92f, 0.84f, 0.88f),
                Triple(135f, 0.80f, 0.96f),
            )
            for ((deg, satMul, lumMul) in offsets) {
                if (selected.size >= 4) break
                val nextH = ((seedH + deg) % 360f + 360f) % 360f
                val nextS = (seedS * satMul).coerceIn(0.28f, 0.92f)
                val nextL = (seedL * lumMul).coerceIn(0.22f, 0.54f)
                val candidate = applySoftKneeLumaCap(ArtworkPalette.fromHsl(nextH, nextS, nextL))
                val actualHue = ArtworkPalette.toHsl(candidate).first
                if (selectedHues.all { hueDistanceDegrees(actualHue, it) >= MIN_HUE_SEPARATION_DEG }) {
                    selected += candidate
                    selectedHues += actualHue
                }
            }
            while (selected.size < 4) {
                selected += seed
            }
            return MeshPalette(
                primary = selected[0],
                secondary = selected[1],
                tertiary = selected[2],
                quaternary = selected[3],
                isAchromatic = false,
            )
        }
    }
}

/**
 * Multi-node atmospheric artwork mesh canvas replacing expensive live 72dp GPU blur:
 * - Softly upscales `look?.thumbnail` (bilinear mipmap filtering, zero blur cost) when available.
 * - Renders 4 irrational-ratio orbiting Gaussian pools built with C2 [smootherStep] radial stops.
 * - Sweeps a delicate feathered luminous ribbon across the mid-upper field.
 * - Breathes gently with [LocalAudioEnergy] strictly inside the draw phase (zero recompositions).
 */
@Composable
fun ArtworkMeshCanvas(
    artwork: Artwork,
    look: CoverLook?,
    theme: ArtworkTheme,
    isPlaying: Boolean,
    reduced: Boolean,
    modifier: Modifier = Modifier,
) {
    val palette = remember(artwork, look, theme) { MeshPalette.fromArtwork(artwork, look, theme) }
    val c0 = animateArtworkColor(palette.primary, "mesh primary")
    val c1 = animateArtworkColor(palette.secondary, "mesh secondary")
    val c2 = animateArtworkColor(palette.tertiary, "mesh tertiary")
    val c3 = animateArtworkColor(palette.quaternary, "mesh quaternary")
    val audioEnergy = LocalAudioEnergy.current
    val thumbnail = look?.thumbnail

    val transition = if (isPlaying && !reduced) rememberInfiniteTransition(label = "artworkMeshFlow") else null
    // Mutually coprime durations yield irrational-like non-repeating flow with 100% seamless 2*PI wraps.
    val phase0State = transition?.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(POOL_PERIOD_0_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "meshPhase0",
    )
    val phase1State = transition?.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(POOL_PERIOD_1_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "meshPhase1",
    )
    val phase2State = transition?.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(POOL_PERIOD_2_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "meshPhase2",
    )
    val phase3State = transition?.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(tween(POOL_PERIOD_3_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "meshPhase3",
    )

    Box(
        modifier.drawWithCache {
            val w = size.width
            val h = size.height
            val maxDim = size.maxDimension.coerceAtLeast(1f)

            val baseWash = Brush.linearGradient(
                0.00f to c0.copy(alpha = 0.88f),
                0.48f to c1.copy(alpha = 0.72f),
                1.00f to c3.copy(alpha = 0.92f),
                start = Offset.Zero,
                end = Offset(w, h),
            )

            val r0 = maxDim * 0.78f
            val r1 = maxDim * 0.72f
            val r2 = maxDim * 0.62f
            val r3 = maxDim * 0.64f

            val pool0 = smootherStepRadialBrush(c0, peakAlpha = 0.78f, radius = r0)
            val pool1 = smootherStepRadialBrush(c1, peakAlpha = 0.68f, radius = r1)
            val pool2 = smootherStepRadialBrush(c2, peakAlpha = 0.56f, radius = r2)
            val pool3 = smootherStepRadialBrush(c3, peakAlpha = 0.54f, radius = r3)

            val ribbonBrush = Brush.linearGradient(
                0.00f to Color.Transparent,
                0.22f to c2.copy(alpha = 0.24f),
                0.55f to c1.copy(alpha = 0.28f),
                0.82f to c0.copy(alpha = 0.16f),
                1.00f to Color.Transparent,
                start = Offset(0f, h * 0.24f),
                end = Offset(w, h * 0.68f),
            )
            val ribbonWide = Stroke(width = maxDim * 0.17f, cap = StrokeCap.Round)
            val ribbonMid = Stroke(width = maxDim * 0.085f, cap = StrokeCap.Round)
            val ribbonCore = Stroke(width = maxDim * 0.032f, cap = StrokeCap.Round)
            val ribbonPath = Path()

            // Overscan thumbnail bounds to conceal bilinear border clamping.
            val overscanW = (w * 1.18f).roundToInt().coerceAtLeast(1)
            val overscanH = (h * 1.18f).roundToInt().coerceAtLeast(1)
            val overscanOffset = IntOffset(
                ((w - overscanW) * 0.5f).roundToInt(),
                ((h - overscanH) * 0.5f).roundToInt(),
            )
            val overscanSize = IntSize(overscanW, overscanH)

            onDrawBehind {
                val p0 = phase0State?.value ?: REST_PHASE_0
                val p1 = phase1State?.value ?: REST_PHASE_1
                val p2 = phase2State?.value ?: REST_PHASE_2
                val p3 = phase3State?.value ?: REST_PHASE_3
                val energy = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
                val breath = 1f + energy * 0.08f

                drawRect(baseWash)

                if (thumbnail != null && w >= 1f && h >= 1f) {
                    drawImage(
                        image = thumbnail,
                        dstOffset = overscanOffset,
                        dstSize = overscanSize,
                        alpha = 0.42f,
                        filterQuality = FilterQuality.Medium,
                    )
                }

                val x0 = w * (0.24f + 0.14f * cos(p0))
                val y0 = h * (0.24f + 0.10f * sin(p0))
                val x1 = w * (0.76f + 0.13f * cos(p1 + 1.2f))
                val y1 = h * (0.64f + 0.12f * sin(p1))
                val x2 = w * (0.78f + 0.12f * sin(p2))
                val y2 = h * (0.20f + 0.11f * cos(p2))
                val x3 = w * (0.22f + 0.13f * sin(p3 + 0.7f))
                val y3 = h * (0.76f + 0.10f * cos(p3))

                translate(x0, y0) {
                    drawCircle(brush = pool0, radius = r0 * breath, center = Offset.Zero)
                }
                translate(x1, y1) {
                    drawCircle(brush = pool1, radius = r1 * (1f + energy * 0.06f), center = Offset.Zero)
                }
                translate(x2, y2) {
                    drawCircle(brush = pool2, radius = r2 * (1f + energy * 0.09f), center = Offset.Zero)
                }
                translate(x3, y3) {
                    drawCircle(brush = pool3, radius = r3 * (1f + energy * 0.05f), center = Offset.Zero)
                }

                // Subtle flowing luminous atmospheric ribbon (reused Path, zero allocations; 2*PI-periodic).
                val waveShift = sin(p0 + p2) * h * 0.055f
                val waveLift = cos(p1) * h * 0.045f
                ribbonPath.reset()
                ribbonPath.moveTo(-w * 0.12f, h * 0.40f + waveShift)
                ribbonPath.cubicTo(
                    w * 0.28f,
                    h * 0.18f - waveLift,
                    w * 0.66f,
                    h * 0.62f + waveLift,
                    w * 1.12f,
                    h * 0.34f - waveShift,
                )
                val ribbonBoost = (1f + energy * 0.32f).coerceAtMost(1.35f)
                drawPath(path = ribbonPath, brush = ribbonBrush, alpha = 0.42f * ribbonBoost, style = ribbonWide)
                drawPath(path = ribbonPath, brush = ribbonBrush, alpha = 0.52f * ribbonBoost, style = ribbonMid)
                drawPath(path = ribbonPath, brush = ribbonBrush, alpha = 0.34f * ribbonBoost, style = ribbonCore)
            }
        },
    )
}

/**
 * Multi-ring C2 [smootherStep] colored ambient elevation bloom behind floating album sleeves.
 * Uses exact SrcOver cumulative-transmittance algebra so the halo matches [alpha] at the sleeve edge
 * and feathers imperceptibly without Mach banding or hardware BlurMaskFilter artifacts.
 */
fun Modifier.artworkChromaticGlow(
    color: Color,
    cornerRadius: Dp = SitaraRadius.Artwork,
    alpha: Float = 0.48f,
): Modifier = drawWithCache {
    val peakAlpha = alpha.coerceIn(0f, 1f)
    val baseCornerPx = cornerRadius.toPx()
    val maxSpreadPx = 28.dp.toPx()
    val rings = ArrayList<GlowRing>(GLOW_RING_COUNT)

    var prevCumulative = 0f
    for (i in GLOW_RING_COUNT - 1 downTo 0) {
        val u = i.toFloat() / GLOW_RING_COUNT
        val targetCumulative = peakAlpha * (1f - smootherStep(u))
        val stepAlpha = ((targetCumulative - prevCumulative) / (1f - prevCumulative).coerceAtLeast(1e-4f))
            .coerceIn(0f, 1f)
        prevCumulative = targetCumulative
        val spread = maxSpreadPx * ((i + 1).toFloat() / GLOW_RING_COUNT)
        val yShift = spread * 0.28f
        val ringCorner = baseCornerPx + spread * 0.62f
        rings += GlowRing(
            color = color.copy(alpha = stepAlpha),
            topLeft = Offset(-spread, -spread * 0.62f + yShift),
            size = Size(size.width + spread * 2f, size.height + spread * 1.62f),
            cornerRadius = CornerRadius(ringCorner, ringCorner),
        )
    }

    onDrawBehind {
        if (peakAlpha <= 0.001f || size.width < 1f || size.height < 1f) return@onDrawBehind
        for (ring in rings) {
            drawRoundRect(
                color = ring.color,
                topLeft = ring.topLeft,
                size = ring.size,
                cornerRadius = ring.cornerRadius,
            )
        }
    }
}

private class MeshBucket(
    val refined: Int,
    val hue: Float,
    val weight: Float,
    val salience: Float,
)

private class GlowRing(
    val color: Color,
    val topLeft: Offset,
    val size: Size,
    val cornerRadius: CornerRadius,
)

private fun smootherStepRadialBrush(color: Color, peakAlpha: Float, radius: Float): Brush {
    val stops = Array(RADIAL_STOP_COUNT) { idx ->
        val t = idx.toFloat() / (RADIAL_STOP_COUNT - 1)
        t to color.copy(alpha = peakAlpha * (1f - smootherStep(t)))
    }
    return Brush.radialGradient(
        *stops,
        center = Offset.Zero,
        radius = radius.coerceAtLeast(1f),
    )
}

private const val OPAQUE_MASK = 0xFF000000.toInt()
private const val LUMA_KNEE = 0.44f
private const val LUMA_KNEE_SLOPE = 0.28f
private const val MAX_CAPPED_LUMA = LUMA_KNEE + (1f - LUMA_KNEE) * LUMA_KNEE_SLOPE
private const val ACHROMATIC_SAT_THRESHOLD = 0.12f
private const val ACHROMATIC_CHROMA_THRESHOLD = 0.04f
private const val ACHROMATIC_COVERAGE_THRESHOLD = 0.12f
private const val SAT_BOOST_MIN = 1.18f
private const val SAT_BOOST_MAX = 1.35f
private const val MIN_HUE_SEPARATION_DEG = 15f
private const val HUE_BINS = 24
private const val BIN_DEGREES = 360f / HUE_BINS
private const val SQRT_TWO = 1.4142135f
private const val RADIAL_STOP_COUNT = 9
private const val GLOW_RING_COUNT = 12
private const val TWO_PI = (2.0 * PI).toFloat()
private const val POOL_PERIOD_0_MS = 17_300
private const val POOL_PERIOD_1_MS = 23_900
private const val POOL_PERIOD_2_MS = 31_100
private const val POOL_PERIOD_3_MS = 41_900
private const val REST_PHASE_0 = 0.55f
private const val REST_PHASE_1 = 2.15f
private const val REST_PHASE_2 = 1.10f
private const val REST_PHASE_3 = 4.20f
