package app.sitara.music.desktop

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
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

/** Original Sitara Desktop Skia SkSL shaders and optical Liquid Glass helpers. */
object DesktopShaders {
    /** 4-Node Flowing Atmospheric Artwork Mesh + Sweeping Luminous Ribbon + Rec.709 Soft-Knee Luma Cap. */
    const val ATMOSPHERIC_MESH_SKSL: String = """
        uniform float2 iResolution; uniform float iTime; uniform float iEnergy; uniform float iDark; uniform float iIntensity;
        uniform float4 uBase; uniform float4 uC1; uniform float4 uC2; uniform float4 uC3; uniform float4 uC4;
        float smootherStep(float e0, float e1, float x) { float t = clamp((x - e0) / (e1 - e0), 0.0, 1.0); return t * t * t * (t * (t * 6.0 - 15.0) + 10.0); }
        float radialPool(float2 p, float2 c, float r) { return 1.0 - smootherStep(0.0, 1.0, length(p - c) / max(r, 0.001)); }
        half4 main(float2 fragCoord) {
            float2 res = max(iResolution, float2(1.0, 1.0));
            float2 uv = fragCoord / res;
            float aspect = res.x / res.y;
            float2 p = float2((uv.x - 0.5) * aspect + 0.5, uv.y);
            float t = iTime, pulse = 1.0 + clamp(iEnergy, 0.0, 1.0) * 0.14, amp = clamp(iIntensity, 0.55, 1.55);
            float2 n1 = float2((0.18 + 0.055 * cos(t * 0.71) - 0.5) * aspect + 0.5, 0.19 + 0.045 * sin(t * 0.63));
            float2 n2 = float2((0.82 + 0.050 * sin(t * 0.57) - 0.5) * aspect + 0.5, 0.25 + 0.055 * cos(t * 0.49));
            float2 n3 = float2((0.48 + 0.060 * cos(t * 0.43 + 1.3) - 0.5) * aspect + 0.5, 0.89 + 0.040 * sin(t * 0.53 + 1.1));
            float2 n4 = float2((0.85 + 0.045 * cos(t * 0.37 + 2.5) - 0.5) * aspect + 0.5, 0.78 + 0.048 * sin(t * 0.41 + 2.2));
            float s = mix(0.24, 0.54, iDark) * amp;
            float3 col = uBase.rgb;
            col = mix(col, uC1.rgb, clamp(radialPool(p, n1, 0.78 * pulse) * s, 0.0, 0.85));
            col = mix(col, uC2.rgb, clamp(radialPool(p, n2, 0.72 * pulse) * s * 0.88, 0.0, 0.82));
            col = mix(col, uC3.rgb, clamp(radialPool(p, n3, 0.66 * pulse) * s * 0.72, 0.0, 0.74));
            col = mix(col, uC4.rgb, clamp(radialPool(p, n4, 0.68 * pulse) * s * 0.78, 0.0, 0.78));
            float rd = uv.y - (0.52 + 0.13 * sin(uv.x * 3.1 + t * 0.58) + 0.055 * cos(uv.x * 5.7 - t * 0.42));
            col += mix(uC2.rgb, uC3.rgb, clamp(uv.x, 0.0, 1.0)) * ((exp(-(rd * rd) / (0.016 * pulse)) * 0.18 + exp(-(rd * rd) / (0.075 * pulse)) * 0.07) * amp * mix(0.42, 1.0, iDark));
            col = mix(col, col * (1.0 - mix(0.08, 0.30, smootherStep(0.0, 1.0, uv.y))), iDark);
            float luma = dot(col, float3(0.2126, 0.7152, 0.0722)), knee = mix(0.94, 0.34, iDark);
            if (luma > knee) { float ex = luma - knee; col *= (knee + (ex / (1.0 + ex * 3.2)) * mix(0.06, 0.14, iDark)) / max(luma, 0.0001); }
            col += (fract(sin(dot(fragCoord, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
            return half4(clamp(col, 0.0, 1.0), 1.0);
        }
    """

    private val meshEffect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(ATMOSPHERIC_MESH_SKSL) }.getOrNull() }
    private val blurEffectCache = ConcurrentHashMap<Int, RenderEffect>()
    val isSkslAvailable: Boolean get() = meshEffect != null

    fun buildAtmosphericSkiaShader(
        width: Float, height: Float, timeSec: Float, energy: Float, dark: Boolean, intensity: Float,
        base: Color, c1: Color, c2: Color, c3: Color, c4: Color,
    ): org.jetbrains.skia.Shader? = meshEffect?.let { effect ->
        runCatching {
            RuntimeShaderBuilder(effect).apply {
                uniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
                uniform("iTime", timeSec); uniform("iEnergy", energy.coerceIn(0f, 1f))
                uniform("iDark", if (dark) 1f else 0f); uniform("iIntensity", intensity.coerceIn(0.55f, 1.55f))
                listOf("uBase" to base, "uC1" to c1, "uC2" to c2, "uC3" to c3, "uC4" to c4).forEach { (k, c) -> uniform(k, c.red, c.green, c.blue, c.alpha) }
            }.makeShader()
        }.getOrNull()
    }

    fun buildAtmosphericShaderBrush(
        width: Float, height: Float, timeSec: Float, energy: Float, dark: Boolean, intensity: Float,
        base: Color, c1: Color, c2: Color, c3: Color, c4: Color,
    ): ShaderBrush? = buildAtmosphericSkiaShader(width, height, timeSec, energy, dark, intensity, base, c1, c2, c3, c4)
        ?.let { runCatching { ShaderBrush(it.asComposeShader()) }.getOrNull() }

    fun skiaBlurRenderEffect(sigmaPx: Float): RenderEffect? {
        val q = sigmaPx.coerceIn(1f, 96f).roundToInt()
        return blurEffectCache[q] ?: runCatching {
            ImageFilter.makeBlur(q.toFloat(), q.toFloat(), FilterTileMode.CLAMP).asComposeRenderEffect().also { blurEffectCache[q] = it }
        }.getOrNull()
    }
}

@Composable
fun SkslAtmosphericMeshCanvas(
    baseColor: Color, primaryColor: Color, secondaryColor: Color, accentColor: Color, tertiaryColor: Color,
    phase: Float, audioEnergy: Float, dark: Boolean, intensity: Float, modifier: Modifier = Modifier,
) = Canvas(modifier) {
    val brush = DesktopShaders.buildAtmosphericShaderBrush(
        size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f), phase, audioEnergy, dark, intensity,
        baseColor, primaryColor, secondaryColor, accentColor, tertiaryColor,
    )
    if (brush != null) drawRect(brush) else drawAtmosphericMeshFallback(baseColor, primaryColor, secondaryColor, accentColor, tertiaryColor, phase, audioEnergy, dark, intensity)
}

internal fun DrawScope.drawAtmosphericMeshFallback(
    baseColor: Color, primaryColor: Color, secondaryColor: Color, accentColor: Color, tertiaryColor: Color,
    phase: Float, audioEnergy: Float, dark: Boolean, intensity: Float,
) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val maxDim = max(w, h).coerceAtLeast(1f)
    val boost = intensity.coerceIn(0.65f, 1.45f)
    val pulse = 1f + audioEnergy.coerceIn(0f, 1f) * 0.12f
    drawRect(baseColor)
    fun pool(cx: Float, cy: Float, rFrac: Float, color: Color, darkA: Float, lightA: Float) {
        val c = Offset(cx, cy)
        val r = maxDim * rFrac * pulse
        val a0 = ((if (dark) darkA else lightA) * boost).coerceIn(0f, 0.78f)
        drawCircle(Brush.radialGradient(0f to color.copy(alpha = a0), 0.38f to color.copy(alpha = (a0 * 0.62f).coerceIn(0f, 0.65f)), 0.72f to color.copy(alpha = (a0 * 0.22f).coerceIn(0f, 0.45f)), 1f to Color.Transparent, center = c, radius = r), r, c)
    }
    pool(w * (0.18f + 0.05f * cos(phase * 0.71f)), h * (0.19f + 0.04f * sin(phase * 0.63f)), 0.64f, primaryColor, 0.44f, 0.24f)
    pool(w * (0.81f + 0.045f * sin(phase * 0.57f)), h * (0.25f + 0.05f * cos(phase * 0.49f)), 0.58f, secondaryColor, 0.36f, 0.20f)
    pool(w * (0.48f + 0.05f * cos(phase * 0.43f + 1.3f)), h * (0.89f + 0.035f * sin(phase * 0.53f + 1.1f)), 0.50f, accentColor, 0.28f, 0.16f)
    pool(w * (0.85f + 0.04f * cos(phase * 0.37f + 2.5f)), h * (0.78f + 0.04f * sin(phase * 0.41f + 2.2f)), 0.54f, tertiaryColor, 0.34f, 0.18f)
    val ribbon = Path().apply {
        moveTo(-w * 0.08f, h * (0.56f + 0.08f * sin(phase * 0.58f)))
        cubicTo(w * 0.30f, h * (0.42f + 0.09f * cos(phase * 0.42f)), w * 0.66f, h * (0.62f + 0.07f * sin(phase * 0.52f + 1.2f)), w * 1.08f, h * (0.48f + 0.08f * cos(phase * 0.46f + 2.0f)))
    }
    val amp = boost.coerceAtMost(1.25f)
    drawPath(ribbon, Brush.horizontalGradient(listOf(Color.Transparent, secondaryColor.copy(alpha = (if (dark) 0.14f else 0.09f) * amp), accentColor.copy(alpha = (if (dark) 0.16f else 0.10f) * amp), Color.Transparent)), style = Stroke((h * 0.14f).coerceIn(48f, 160f), cap = StrokeCap.Round))
    if (dark) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.08f), 0.55f to Color.Black.copy(alpha = 0.18f), 1f to Color.Black.copy(alpha = 0.34f)))
}

@Composable
fun OpticalGlassBackdropPlate(
    tint: Color, meshPrimary: Color, meshSecondary: Color, isDark: Boolean, isPureBlack: Boolean,
    blurSigmaPx: Float = 26f, modifier: Modifier = Modifier,
) {
    if (isPureBlack) return
    val blur = remember(blurSigmaPx) { DesktopShaders.skiaBlurRenderEffect(blurSigmaPx) }
    Canvas(modifier.graphicsLayer { if (blur != null) renderEffect = blur }) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val r = (max(w, h) * 0.65f).coerceAtLeast(1f)
        fun bleed(cx: Float, cy: Float, rad: Float, c: Color, a: Float) = Offset(cx, cy).let { pt -> drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), pt, rad), rad, pt) }
        bleed(w * 0.18f, h * 0.12f, r, meshPrimary, if (isDark) 0.18f else 0.12f)
        bleed(w * 0.86f, h * 0.90f, r * 0.9f, meshSecondary, if (isDark) 0.14f else 0.10f)
        drawRect(tint.copy(alpha = if (isDark) 0.22f else 0.26f))
    }
}

@Immutable
data class GlassTabItem<T>(val value: T, val label: String, val icon: ImageVector? = null)

@Composable
fun <T> DesktopGlassSegmentedTabs(items: List<GlassTabItem<T>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier, height: Dp = 38.dp) {
    if (items.isEmpty()) return
    val chrome = LocalDesktopChrome.current
    val reducedMotion = LocalDesktopReducedMotion.current
    val idx = items.indexOfFirst { it.value == selected }.coerceAtLeast(0)
    val count = items.size.toFloat()
    val start by animateFloatAsState(idx / count, if (reducedMotion) tween(0) else spring(0.72f, Spring.StiffnessMediumLow), label = "glassLensStart")
    val end by animateFloatAsState((idx + 1) / count, if (reducedMotion) tween(0) else spring(0.66f, Spring.StiffnessMedium), label = "glassLensEnd")
    val lensShape = RoundedCornerShape(11.dp)
    val innerH = height - 6.dp

    Box(
        modifier.fillMaxWidth().height(height)
            .liquidGlass(RoundedCornerShape(14.dp), if (chrome.isDark) Color(0xFF0E101A).copy(alpha = 0.56f) else chrome.activeGlassFill.copy(alpha = 0.70f), showSheen = false)
            .padding(3.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().height(innerH).drawBehind {
                val l = minOf(start, end).coerceIn(0f, 1f)
                val r = maxOf(start, end).coerceIn(l, 1f)
                val x = l * size.width
                val w = ((r - l) * size.width).coerceAtLeast(3.dp.toPx())
                val cr = CornerRadius(11.dp.toPx())
                val topLeft = Offset(x, 0f)
                val pillSize = Size(w, size.height)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        0f to Color.White.copy(alpha = if (chrome.isDark) 0.20f else 0.94f),
                        0.45f to if (chrome.isDark) Color.White.copy(alpha = 0.13f) else chrome.activeGlassFill.copy(alpha = 0.88f),
                        1f to chrome.accent.copy(alpha = if (chrome.isDark) 0.18f else 0.10f),
                        startY = 0f,
                        endY = size.height,
                    ),
                    topLeft = topLeft,
                    size = pillSize,
                    cornerRadius = cr,
                )
                drawRoundRect(
                    brush = Brush.linearGradient(
                        0f to Color.White.copy(alpha = if (chrome.isDark) 0.42f else 0.95f),
                        0.45f to chrome.glassSpecularMid,
                        1f to chrome.accent.copy(alpha = if (chrome.isDark) 0.34f else 0.28f),
                        start = topLeft,
                        end = Offset(x + w, size.height),
                    ),
                    topLeft = topLeft,
                    size = pillSize,
                    cornerRadius = cr,
                    style = Stroke(0.8.dp.toPx()),
                )
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { item ->
                val isSel = item.value == selected
                Row(
                    Modifier.weight(1f).fillMaxHeight().clip(lensShape)
                        .clickable(remember { MutableInteractionSource() }, indication = null) { onSelect(item.value) }
                        .pointerHoverIcon(PointerIcon.Hand),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item.icon?.let { Icon(it, item.label, tint = if (isSel) chrome.accent else chrome.textSecondary, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(5.dp)) }
                    Text(item.label, color = if (isSel) chrome.textPrimary else chrome.textSecondary, fontSize = 11.5.sp, fontWeight = if (isSel) FontWeight.Bold else FontWeight.SemiBold)
                }
            }
        }
    }
}
