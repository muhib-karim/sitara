package app.sitara.music.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asComposeShader
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import org.jetbrains.skia.FilterTileMode
import org.jetbrains.skia.ImageFilter
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

object DesktopShaders {
    const val ATMOSPHERIC_MESH_SKSL: String = """
        uniform float2 iResolution; uniform float iTime; uniform float iEnergy; uniform float iDark; uniform float iIntensity;
        uniform float4 uBase; uniform float4 uC1; uniform float4 uC2; uniform float4 uC3; uniform float4 uC4;
        float smootherStep(float e0, float e1, float x) { float t = clamp((x - e0) / (e1 - e0), 0.0, 1.0); return t * t * t * (t * (t * 6.0 - 15.0) + 10.0); }
        float radialPool(float2 p, float2 c, float r) { return 1.0 - smootherStep(0.0, 1.0, length(p - c) / max(r, 0.001)); }
        half4 main(float2 fragCoord) {
            float2 res = max(iResolution, float2(1.0, 1.0)), uv = fragCoord / res; float aspect = res.x / res.y;
            float2 p = float2((uv.x - 0.5) * aspect + 0.5, uv.y); float t = iTime, pulse = 1.0 + clamp(iEnergy, 0.0, 1.0) * 0.14, amp = clamp(iIntensity, 0.35, 2.20);
            float2 n1 = float2((0.18 + 0.048 * cos(t * 0.67) - 0.5) * aspect + 0.5, 0.20 + 0.040 * sin(t * 0.59));
            float2 n2 = float2((0.82 + 0.045 * sin(t * 0.53) - 0.5) * aspect + 0.5, 0.26 + 0.048 * cos(t * 0.47));
            float2 n3 = float2((0.46 + 0.052 * cos(t * 0.41 + 1.3) - 0.5) * aspect + 0.5, 0.88 + 0.036 * sin(t * 0.51 + 1.1));
            float2 n4 = float2((0.84 + 0.040 * cos(t * 0.37 + 2.5) - 0.5) * aspect + 0.5, 0.77 + 0.042 * sin(t * 0.43 + 2.2));
            float s = mix(0.16, 0.40, iDark) * amp; float3 col = uBase.rgb;
            col = mix(col, uC1.rgb, clamp(radialPool(p, n1, 0.84 * pulse) * s, 0.0, 0.68));
            col = mix(col, uC2.rgb, clamp(radialPool(p, n2, 0.78 * pulse) * s * 0.90, 0.0, 0.64));
            col = mix(col, uC3.rgb, clamp(radialPool(p, n3, 0.72 * pulse) * s * 0.80, 0.0, 0.58));
            col = mix(col, uC4.rgb, clamp(radialPool(p, n4, 0.74 * pulse) * s * 0.84, 0.0, 0.60));
            float rd = uv.y - (0.52 + 0.11 * sin(uv.x * 3.1 + t * 0.52) + 0.05 * cos(uv.x * 5.3 - t * 0.38));
            col += mix(uC2.rgb, uC3.rgb, clamp(uv.x, 0.0, 1.0)) * ((exp(-(rd * rd) / (0.020 * pulse)) * 0.11 + exp(-(rd * rd) / (0.085 * pulse)) * 0.045) * amp * mix(0.28, 0.82, iDark));
            col = mix(col, col * (1.0 - mix(0.06, 0.22, smootherStep(0.0, 1.0, uv.y))), iDark);
            float cinBoost = clamp((amp - 1.15) * 0.9, 0.0, 1.0);
            float luma = dot(col, float3(0.2126, 0.7152, 0.0722)), knee = mix(0.95, mix(0.145, 0.235, cinBoost), iDark), ceilL = mix(1.0, mix(0.205, 0.34, cinBoost), iDark);
            if (luma > knee) { float ex = luma - knee, span = max(ceilL - knee, 0.01); col *= (knee + span * (ex / (ex + span * 1.35))) / max(luma, 0.0001); }
            float grain = (fract(sin(dot(fragCoord + fract(t) * 19.0, float2(12.9898, 78.233))) * 43758.5453) - 0.5) / 192.0;
            return half4(clamp(col + grain, 0.0, 1.0), 1.0);
        }
    """

    private val meshEffect: RuntimeEffect? by lazy { runCatching { RuntimeEffect.makeForShader(ATMOSPHERIC_MESH_SKSL) }.getOrNull() }
    private val blurCache = ConcurrentHashMap<Int, RenderEffect>()

    fun buildAtmosphericSkiaShader(width: Float, height: Float, timeSec: Float, energy: Float, dark: Boolean, intensity: Float, base: Color, c1: Color, c2: Color, c3: Color, c4: Color): org.jetbrains.skia.Shader? =
        meshEffect?.let { ef -> runCatching { RuntimeShaderBuilder(ef).apply { uniform("iResolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f)); uniform("iTime", timeSec); uniform("iEnergy", energy.coerceIn(0f, 1f)); uniform("iDark", if (dark) 1f else 0f); uniform("iIntensity", intensity.coerceIn(0.35f, 2.20f)); listOf("uBase" to base, "uC1" to c1, "uC2" to c2, "uC3" to c3, "uC4" to c4).forEach { (k, c) -> uniform(k, c.red, c.green, c.blue, c.alpha) } }.makeShader() }.getOrNull() }

    fun buildAtmosphericShaderBrush(width: Float, height: Float, timeSec: Float, energy: Float, dark: Boolean, intensity: Float, base: Color, c1: Color, c2: Color, c3: Color, c4: Color): ShaderBrush? =
        buildAtmosphericSkiaShader(width, height, timeSec, energy, dark, intensity, base, c1, c2, c3, c4)?.let { runCatching { ShaderBrush(it.asComposeShader()) }.getOrNull() }

    fun skiaBlurRenderEffect(sigmaPx: Float): RenderEffect? = sigmaPx.coerceIn(1f, 96f).roundToInt().let { q -> blurCache[q] ?: runCatching { ImageFilter.makeBlur(q.toFloat(), q.toFloat(), FilterTileMode.CLAMP).asComposeRenderEffect().also { blurCache[q] = it } }.getOrNull() }
}

@Composable
fun SkslAtmosphericMeshCanvas(baseColor: Color, primaryColor: Color, secondaryColor: Color, accentColor: Color, tertiaryColor: Color, phase: Float, audioEnergy: Float, dark: Boolean, intensity: Float, modifier: Modifier = Modifier) = Canvas(modifier) {
    DesktopShaders.buildAtmosphericShaderBrush(size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f), phase, audioEnergy, dark, intensity, baseColor, primaryColor, secondaryColor, accentColor, tertiaryColor)?.let { drawRect(it); return@Canvas }
    drawAtmosphericMeshFallback(baseColor, primaryColor, secondaryColor, accentColor, tertiaryColor, phase, audioEnergy, dark, intensity)
}

internal fun DrawScope.drawAtmosphericMeshFallback(baseColor: Color, primaryColor: Color, secondaryColor: Color, accentColor: Color, tertiaryColor: Color, phase: Float, audioEnergy: Float, dark: Boolean, intensity: Float) {
    val w = size.width.coerceAtLeast(1f); val h = size.height.coerceAtLeast(1f); val m = max(w, h); val boost = intensity.coerceIn(0.35f, 2.20f); val pulse = 1f + audioEnergy.coerceIn(0f, 1f) * 0.12f
    drawRect(baseColor)
    val blobs = listOf(Triple(Offset(w * (0.18f + 0.05f * cos(phase * 0.67f)), h * (0.20f + 0.04f * sin(phase * 0.59f))), 0.68f, primaryColor to 0.24f), Triple(Offset(w * (0.82f + 0.045f * sin(phase * 0.53f)), h * (0.26f + 0.05f * cos(phase * 0.47f))), 0.62f, secondaryColor to 0.20f), Triple(Offset(w * (0.46f + 0.05f * cos(phase * 0.41f + 1.3f)), h * (0.88f + 0.035f * sin(phase * 0.51f + 1.1f))), 0.56f, accentColor to 0.16f), Triple(Offset(w * (0.84f + 0.04f * cos(phase * 0.37f + 2.5f)), h * (0.77f + 0.04f * sin(phase * 0.43f + 2.2f))), 0.58f, tertiaryColor to 0.18f))
    blobs.forEach { (pt, rf, ca) -> val r = m * rf * pulse; val a = ((if (dark) ca.second else ca.second * 0.45f) * boost).coerceIn(0f, 0.64f); drawCircle(Brush.radialGradient(0f to ca.first.copy(alpha = a), 0.5f to ca.first.copy(alpha = a * 0.4f), 1f to Color.Transparent, center = pt, radius = r), r, pt) }
    if (dark) drawRect(Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.14f), 1f to Color.Black.copy(alpha = 0.34f)))
}

@Composable
fun OpticalGlassBackdropPlate(tint: Color, meshPrimary: Color, meshSecondary: Color, isDark: Boolean, isPureBlack: Boolean, blurSigmaPx: Float = 26f, modifier: Modifier = Modifier) {
    if (isPureBlack) return
    val blur = remember(blurSigmaPx) { DesktopShaders.skiaBlurRenderEffect(blurSigmaPx) }
    Canvas(modifier.graphicsLayer { if (blur != null) renderEffect = blur }) {
        val r = (max(size.width, size.height) * 0.65f).coerceAtLeast(1f)
        fun bleed(fx: Float, fy: Float, rad: Float, c: Color, a: Float) = Offset(size.width * fx, size.height * fy).let { pt -> drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a), Color.Transparent), pt, rad), rad, pt) }
        bleed(0.18f, 0.12f, r, meshPrimary, if (isDark) 0.14f else 0.10f); bleed(0.86f, 0.90f, r * 0.9f, meshSecondary, if (isDark) 0.10f else 0.08f); drawRect(tint.copy(alpha = if (isDark) 0.20f else 0.24f))
    }
}
