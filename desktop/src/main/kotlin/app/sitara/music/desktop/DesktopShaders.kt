package app.sitara.music.desktop

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Original Sitara Desktop Skia SkSL shaders and optical Liquid Glass helpers.
 *
 * All native SkSL compilation and Skia [ImageFilter] construction is guarded with [runCatching] so
 * headless JVMs, software rasterizers, and unit tests degrade gracefully with zero crashes.
 */
object DesktopShaders {
    /**
     * 4-Node Flowing Atmospheric Artwork Mesh + Sweeping Luminous Ribbon + Rec.709 Soft-Knee Luma Cap.
     *
     * Features:
     * - Aspect-corrected harmonic Lissajous drift across 4 artwork-extracted color pools.
     * - Beat-reactive radius breathing driven by [iEnergy].
     * - Organic dual-frequency luminous silk ribbon flowing diagonally behind glass panes.
     * - Perceptual Rec.709 soft-knee luminance clamp keeping white editorial typography WCAG-safe.
     * - Sub-LSB triangular dithering eliminating 8-bit color banding across dark obsidian gradients.
     */
    const val ATMOSPHERIC_MESH_SKSL: String = """
        uniform float2 iResolution;
        uniform float iTime;
        uniform float iEnergy;
        uniform float iDark;
        uniform float iIntensity;
        uniform float4 uBase;
        uniform float4 uC1;
        uniform float4 uC2;
        uniform float4 uC3;
        uniform float4 uC4;

        float smootherStep(float edge0, float edge1, float x) {
            float t = clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
            return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
        }

        float radialPool(float2 p, float2 center, float radius) {
            float d = length(p - center) / max(radius, 0.001);
            return 1.0 - smootherStep(0.0, 1.0, d);
        }

        half4 main(float2 fragCoord) {
            float2 res = max(iResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float aspect = res.x / res.y;
            float2 p = float2((uv.x - 0.5) * aspect + 0.5, uv.y);

            float t = iTime;
            float pulse = 1.0 + clamp(iEnergy, 0.0, 1.0) * 0.14;
            float amp = clamp(iIntensity, 0.55, 1.55);

            // 4 drifting artwork-derived atmospheric pools on non-repeating harmonic orbits.
            float2 n1 = float2((0.18 + 0.055 * cos(t * 0.71) - 0.5) * aspect + 0.5, 0.19 + 0.045 * sin(t * 0.63));
            float2 n2 = float2((0.82 + 0.050 * sin(t * 0.57) - 0.5) * aspect + 0.5, 0.25 + 0.055 * cos(t * 0.49));
            float2 n3 = float2((0.48 + 0.060 * cos(t * 0.43 + 1.3) - 0.5) * aspect + 0.5, 0.89 + 0.040 * sin(t * 0.53 + 1.1));
            float2 n4 = float2((0.85 + 0.045 * cos(t * 0.37 + 2.5) - 0.5) * aspect + 0.5, 0.78 + 0.048 * sin(t * 0.41 + 2.2));

            float w1 = radialPool(p, n1, 0.78 * pulse);
            float w2 = radialPool(p, n2, 0.72 * pulse);
            float w3 = radialPool(p, n3, 0.66 * pulse);
            float w4 = radialPool(p, n4, 0.68 * pulse);

            float darkStrength = mix(0.24, 0.54, iDark) * amp;
            float3 col = uBase.rgb;
            col = mix(col, uC1.rgb, clamp(w1 * darkStrength, 0.0, 0.85));
            col = mix(col, uC2.rgb, clamp(w2 * darkStrength * 0.88, 0.0, 0.82));
            col = mix(col, uC3.rgb, clamp(w3 * darkStrength * 0.72, 0.0, 0.74));
            col = mix(col, uC4.rgb, clamp(w4 * darkStrength * 0.78, 0.0, 0.78));

            // Sweeping luminous silk ribbon gliding gently across the viewport.
            float wave = 0.52 + 0.13 * sin(uv.x * 3.1 + t * 0.58) + 0.055 * cos(uv.x * 5.7 - t * 0.42);
            float ribbonDist = uv.y - wave;
            float ribbonCore = exp(-(ribbonDist * ribbonDist) / (0.016 * pulse));
            float ribbonHalo = exp(-(ribbonDist * ribbonDist) / (0.075 * pulse));
            float ribbonGain = (ribbonCore * 0.18 + ribbonHalo * 0.07) * amp * mix(0.42, 1.0, iDark);
            float3 ribbonTint = mix(uC2.rgb, uC3.rgb, clamp(uv.x, 0.0, 1.0));
            col += ribbonTint * ribbonGain;

            // Gentle vertical vignette anchoring bottom dock and top typography in dark mode.
            float darkVeil = mix(0.08, 0.30, smootherStep(0.0, 1.0, uv.y));
            col = mix(col, col * (1.0 - darkVeil), iDark);

            // Rec.709 perceptual soft-knee luminance cap (protects white lyrics & glass contrast).
            float luma = dot(col, float3(0.2126, 0.7152, 0.0722));
            float knee = mix(0.94, 0.34, iDark);
            if (luma > knee) {
                float excess = luma - knee;
                float compressed = knee + (excess / (1.0 + excess * 3.2)) * mix(0.06, 0.14, iDark);
                col *= compressed / max(luma, 0.0001);
            }

            // Triangular sub-LSB film dither to eliminate 8-bit dark gradient banding.
            float n = fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453);
            col += (n - 0.5) / 255.0;

            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    private val meshEffect: RuntimeEffect? by lazy {
        runCatching { RuntimeEffect.makeForShader(ATMOSPHERIC_MESH_SKSL) }.getOrNull()
    }

    private val blurEffectCache = ConcurrentHashMap<Int, RenderEffect>()

    /** Returns whether the native Skia SkSL atmospheric mesh shader compiled cleanly on this JVM. */
    val isSkslAvailable: Boolean get() = meshEffect != null

    /**
     * Builds a real Skia [org.jetbrains.skia.Shader] from [ATMOSPHERIC_MESH_SKSL], returning null if
     * SkSL compilation is unavailable on the current platform.
     */
    fun buildAtmosphericSkiaShader(
        width: Float,
        height: Float,
        timeSec: Float,
        energy: Float,
        dark: Boolean,
        intensity: Float,
        base: Color,
        c1: Color,
        c2: Color,
        c3: Color,
        c4: Color,
    ): org.jetbrains.skia.Shader? {
        val effect = meshEffect ?: return null
        return runCatching {
            val builder = RuntimeShaderBuilder(effect)
            builder.uniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
            builder.uniform("iTime", timeSec)
            builder.uniform("iEnergy", energy.coerceIn(0f, 1f))
            builder.uniform("iDark", if (dark) 1f else 0f)
            builder.uniform("iIntensity", intensity.coerceIn(0.55f, 1.55f))
            builder.uniform("uBase", base.red, base.green, base.blue, base.alpha)
            builder.uniform("uC1", c1.red, c1.green, c1.blue, c1.alpha)
            builder.uniform("uC2", c2.red, c2.green, c2.blue, c2.alpha)
            builder.uniform("uC3", c3.red, c3.green, c3.blue, c3.alpha)
            builder.uniform("uC4", c4.red, c4.green, c4.blue, c4.alpha)
            builder.makeShader()
        }.getOrNull()
    }

    /** Builds a Compose [ShaderBrush] backed by our compiled SkSL [RuntimeEffect], or null on fallback. */
    fun buildAtmosphericShaderBrush(
        width: Float,
        height: Float,
        timeSec: Float,
        energy: Float,
        dark: Boolean,
        intensity: Float,
        base: Color,
        c1: Color,
        c2: Color,
        c3: Color,
        c4: Color,
    ): ShaderBrush? {
        val skiaShader = buildAtmosphericSkiaShader(
            width = width,
            height = height,
            timeSec = timeSec,
            energy = energy,
            dark = dark,
            intensity = intensity,
            base = base,
            c1 = c1,
            c2 = c2,
            c3 = c3,
            c4 = c4,
        ) ?: return null
        return runCatching { ShaderBrush(skiaShader.asComposeShader()) }.getOrNull()
    }

    /**
     * Returns a cached real Skia Gaussian blur [RenderEffect] built via [ImageFilter.makeBlur]
     * for optical Liquid Glass backdrop vibrancy plates and diffused glows.
     */
    fun skiaBlurRenderEffect(sigmaPx: Float): RenderEffect? {
        val quantized = sigmaPx.coerceIn(1f, 96f).roundToInt()
        blurEffectCache[quantized]?.let { return it }
        return runCatching {
            val effect = ImageFilter.makeBlur(
                quantized.toFloat(),
                quantized.toFloat(),
                FilterTileMode.CLAMP,
            ).asComposeRenderEffect()
            blurEffectCache[quantized] = effect
            effect
        }.getOrNull()
    }
}

/**
 * Full-bleed SkSL Flowing Atmospheric Artwork Mesh + Sweeping Luminous Ribbon Canvas with automatic
 * smootherStep Canvas radial pool fallback whenever SkSL compilation is unavailable.
 */
@Composable
fun SkslAtmosphericMeshCanvas(
    baseColor: Color,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    tertiaryColor: Color,
    phase: Float,
    audioEnergy: Float,
    dark: Boolean,
    intensity: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val shaderBrush = DesktopShaders.buildAtmosphericShaderBrush(
            width = w,
            height = h,
            timeSec = phase,
            energy = audioEnergy,
            dark = dark,
            intensity = intensity,
            base = baseColor,
            c1 = primaryColor,
            c2 = secondaryColor,
            c3 = accentColor,
            c4 = tertiaryColor,
        )
        if (shaderBrush != null) {
            drawRect(brush = shaderBrush)
        } else {
            drawAtmosphericMeshFallback(
                baseColor = baseColor,
                primaryColor = primaryColor,
                secondaryColor = secondaryColor,
                accentColor = accentColor,
                tertiaryColor = tertiaryColor,
                phase = phase,
                audioEnergy = audioEnergy,
                dark = dark,
                intensity = intensity,
            )
        }
    }
}

/** Smooth Canvas radial-pool + luminous Bezier ribbon fallback matching the SkSL atmospheric mesh. */
internal fun DrawScope.drawAtmosphericMeshFallback(
    baseColor: Color,
    primaryColor: Color,
    secondaryColor: Color,
    accentColor: Color,
    tertiaryColor: Color,
    phase: Float,
    audioEnergy: Float,
    dark: Boolean,
    intensity: Float,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val maxDim = max(w, h).coerceAtLeast(1f)
    val scaleBoost = intensity.coerceIn(0.65f, 1.45f)
    val pulse = 1f + audioEnergy.coerceIn(0f, 1f) * 0.12f

    drawRect(color = baseColor)

    fun drawSmoothPool(center: Offset, radius: Float, color: Color, peakAlpha: Float) {
        val a0 = peakAlpha.coerceIn(0f, 0.78f)
        val a1 = (a0 * 0.62f).coerceIn(0f, 0.65f)
        val a2 = (a0 * 0.22f).coerceIn(0f, 0.45f)
        drawCircle(
            brush = Brush.radialGradient(
                0.0f to color.copy(alpha = a0),
                0.38f to color.copy(alpha = a1),
                0.72f to color.copy(alpha = a2),
                1.0f to Color.Transparent,
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
    }

    drawSmoothPool(
        center = Offset(w * (0.18f + 0.05f * cos(phase * 0.71f)), h * (0.19f + 0.04f * sin(phase * 0.63f))),
        radius = maxDim * 0.64f * pulse,
        color = primaryColor,
        peakAlpha = (if (dark) 0.44f else 0.24f) * scaleBoost,
    )
    drawSmoothPool(
        center = Offset(w * (0.81f + 0.045f * sin(phase * 0.57f)), h * (0.25f + 0.05f * cos(phase * 0.49f))),
        radius = maxDim * 0.58f * pulse,
        color = secondaryColor,
        peakAlpha = (if (dark) 0.36f else 0.20f) * scaleBoost,
    )
    drawSmoothPool(
        center = Offset(w * (0.48f + 0.05f * cos(phase * 0.43f + 1.3f)), h * (0.89f + 0.035f * sin(phase * 0.53f + 1.1f))),
        radius = maxDim * 0.50f * pulse,
        color = accentColor,
        peakAlpha = (if (dark) 0.28f else 0.16f) * scaleBoost,
    )
    drawSmoothPool(
        center = Offset(w * (0.85f + 0.04f * cos(phase * 0.37f + 2.5f)), h * (0.78f + 0.04f * sin(phase * 0.41f + 2.2f))),
        radius = maxDim * 0.54f * pulse,
        color = tertiaryColor,
        peakAlpha = (if (dark) 0.34f else 0.18f) * scaleBoost,
    )

    // Sweeping luminous silk ribbon.
    val ribbonPath = Path().apply {
        val y0 = h * (0.56f + 0.08f * sin(phase * 0.58f))
        val y1 = h * (0.42f + 0.09f * cos(phase * 0.42f))
        val y2 = h * (0.62f + 0.07f * sin(phase * 0.52f + 1.2f))
        val y3 = h * (0.48f + 0.08f * cos(phase * 0.46f + 2.0f))
        moveTo(-w * 0.08f, y0)
        cubicTo(w * 0.30f, y1, w * 0.66f, y2, w * 1.08f, y3)
    }
    drawPath(
        path = ribbonPath,
        brush = Brush.horizontalGradient(
            listOf(
                Color.Transparent,
                secondaryColor.copy(alpha = (if (dark) 0.14f else 0.09f) * scaleBoost.coerceAtMost(1.25f)),
                accentColor.copy(alpha = (if (dark) 0.16f else 0.10f) * scaleBoost.coerceAtMost(1.25f)),
                Color.Transparent,
            ),
        ),
        style = Stroke(width = (h * 0.14f).coerceIn(48f, 160f), cap = StrokeCap.Round),
    )

    // Velvety dark Rec.709-safe contrast veil.
    if (dark) {
        drawRect(
            brush = Brush.verticalGradient(
                0.0f to Color.Black.copy(alpha = 0.08f),
                0.55f to Color.Black.copy(alpha = 0.18f),
                1.0f to Color.Black.copy(alpha = 0.34f),
            ),
        )
    }
}

/**
 * Behind-content frosted optical vibrancy plate using real Skia [ImageFilter.makeBlur] so sidebars,
 * docks, and modals get genuine macOS vibrancy refraction while keeping foreground text razor-sharp.
 */
@Composable
fun OpticalGlassBackdropPlate(
    tint: Color,
    meshPrimary: Color,
    meshSecondary: Color,
    isDark: Boolean,
    isPureBlack: Boolean,
    blurSigmaPx: Float = 26f,
    modifier: Modifier = Modifier,
) {
    if (isPureBlack) return
    val blurEffect = remember(blurSigmaPx) { DesktopShaders.skiaBlurRenderEffect(blurSigmaPx) }
    Canvas(
        modifier = modifier.graphicsLayer {
            if (blurEffect != null) {
                renderEffect = blurEffect
            }
        },
    ) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val radius = (max(w, h) * 0.65f).coerceAtLeast(1f)
        // Soft atmospheric bleed captured through the frosted pane.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    meshPrimary.copy(alpha = if (isDark) 0.18f else 0.12f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.18f, h * 0.12f),
                radius = radius,
            ),
            radius = radius,
            center = Offset(w * 0.18f, h * 0.12f),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    meshSecondary.copy(alpha = if (isDark) 0.14f else 0.10f),
                    Color.Transparent,
                ),
                center = Offset(w * 0.86f, h * 0.90f),
                radius = radius * 0.9f,
            ),
            radius = radius * 0.9f,
            center = Offset(w * 0.86f, h * 0.90f),
        )
        // Subtle frosted base reflection.
        drawRect(color = tint.copy(alpha = if (isDark) 0.22f else 0.26f))
    }
}

/** Item definition for [DesktopGlassSegmentedTabs]. */
@Immutable
data class GlassTabItem<T>(
    val value: T,
    val label: String,
    val icon: ImageVector? = null,
)

/**
 * Travelling Desktop Liquid Glass Tab Lens with dual-edge spring offset/stretch physics.
 * The leading edge moves with higher stiffness than the trailing edge, giving a fluid optical
 * stretch as the specular glass capsule glides across `Lyrics | Up next | Orbit` tabs.
 */
@Composable
fun <T> DesktopGlassSegmentedTabs(
    items: List<GlassTabItem<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
) {
    if (items.isEmpty()) return
    val chrome = LocalDesktopChrome.current
    val reducedMotion = LocalDesktopReducedMotion.current
    val density = LocalDensity.current
    val selectedIndex = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val count = items.size

    var containerWidthPx by remember { mutableFloatStateOf(0f) }
    val targetStart = selectedIndex.toFloat() / count.toFloat()
    val targetEnd = (selectedIndex + 1).toFloat() / count.toFloat()

    // Dual-stiffness springs produce genuine elastic stretch as the glass lens travels.
    val animatedStart by animateFloatAsState(
        targetValue = targetStart,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)
        },
        label = "glassLensStart",
    )
    val animatedEnd by animateFloatAsState(
        targetValue = targetEnd,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMedium)
        },
        label = "glassLensEnd",
    )

    val outerShape = RoundedCornerShape(14.dp)
    val lensShape = RoundedCornerShape(11.dp)
    val paddingPx = with(density) { 3.dp.toPx() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .liquidGlass(
                shape = outerShape,
                tint = if (chrome.isDark) Color(0xFF0E101A).copy(alpha = 0.56f) else chrome.activeGlassFill.copy(alpha = 0.70f),
                showSheen = false,
            )
            .padding(3.dp)
            .onSizeChanged { containerWidthPx = it.width.toFloat() },
    ) {
        // Travelling optical glass lens pill with directional Fresnel specular rim.
        if (containerWidthPx > 0f) {
            val leftFrac = minOf(animatedStart, animatedEnd).coerceIn(0f, 1f)
            val rightFrac = maxOf(animatedStart, animatedEnd).coerceIn(leftFrac, 1f)
            val lensX = (leftFrac * containerWidthPx).roundToInt()
            val lensWidthDp = with(density) { ((rightFrac - leftFrac) * containerWidthPx).coerceAtLeast(paddingPx).toDp() }

            Box(
                modifier = Modifier
                    .offset { IntOffset(lensX, 0) }
                    .width(lensWidthDp)
                    .height(height - 6.dp)
                    .clip(lensShape)
                    .background(
                        Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = if (chrome.isDark) 0.20f else 0.94f),
                            0.45f to if (chrome.isDark) Color.White.copy(alpha = 0.13f) else chrome.activeGlassFill.copy(alpha = 0.88f),
                            1.0f to chrome.accent.copy(alpha = if (chrome.isDark) 0.18f else 0.10f),
                        ),
                    )
                    .border(
                        width = 0.8.dp,
                        brush = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = if (chrome.isDark) 0.42f else 0.95f),
                            0.45f to chrome.glassSpecularMid,
                            1.0f to chrome.accent.copy(alpha = if (chrome.isDark) 0.34f else 0.28f),
                        ),
                        shape = lensShape,
                    ),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(height - 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSelected = item.value == selected
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(lensShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { onSelect(item.value) },
                        )
                        .pointerHoverIcon(PointerIcon.Hand),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.icon != null) {
                        Icon(
                            imageVector = item.icon,
                            contentDescription = item.label,
                            tint = if (isSelected) chrome.accent else chrome.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(5.dp))
                    }
                    Text(
                        text = item.label,
                        color = if (isSelected) chrome.textPrimary else chrome.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
