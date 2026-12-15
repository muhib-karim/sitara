package app.sitara.music.core.designsystem

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

internal const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution, lightDir;
uniform float cornerRadius, bezelWidth, refractionStrength, ior, aberration, specularIntensity, specularFalloff;
float sdRoundedRect(float2 p, float2 hs, float r) { float2 q = abs(p) - max(hs - float2(r), float2(0.0)); return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r; }
float2 gradRoundedRect(float2 p, float2 hs, float r) {
    float2 q = abs(p) - max(hs - float2(r), float2(0.0)), s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    return (q.x > 0.0 && q.y > 0.0) ? s * (q / max(length(q), 0.0001)) : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y));
}
float4 sampleClamped(float2 pos) { return float4(content.eval(clamp(pos, float2(0.5), max(resolution - float2(0.5), float2(0.5))))); }
half4 main(float2 fragCoord) {
    if (resolution.x < 2.0 || resolution.y < 2.0) return content.eval(fragCoord);
    float2 hs = resolution * 0.5, p = fragCoord - hs;
    float minHalf = min(hs.x, hs.y), r = clamp(cornerRadius, 0.0, minHalf), sd = sdRoundedRect(p, hs, r);
    if (sd > 0.0) return content.eval(fragCoord);
    float h = clamp(bezelWidth, 1.0, minHalf), distIn = -sd;
    if (distIn >= h) return content.eval(fragCoord);
    float t = clamp(1.0 - distIn / h, 0.0, 1.0);
    float2 n2 = gradRoundedRect(p, hs, r);
    float3 n3 = normalize(float3(n2 * t, sqrt(max(1.0 - t * t, 0.04)))), rr = refract(float3(0.0, 0.0, -1.0), n3, 1.0 / max(ior, 1.01));
    float2 baseOffset = (rr.xy / max(-rr.z, 0.25)) * h * refractionStrength;
    float disp = aberration * clamp(abs((p.x * p.y) / (max(hs.x, 1.0) * max(hs.y, 1.0))), 0.0, 1.0);
    float4 refracted;
    if (disp > 0.002) {
        float2 dv = baseOffset * (disp * 1.45) - n2 * (disp * h * 0.14 * t);
        float4 s0 = sampleClamped(fragCoord + baseOffset - dv), s1 = sampleClamped(fragCoord + baseOffset - dv * 0.6667), s2 = sampleClamped(fragCoord + baseOffset - dv * 0.3333), s3 = sampleClamped(fragCoord + baseOffset);
        float4 s4 = sampleClamped(fragCoord + baseOffset + dv * 0.3333), s5 = sampleClamped(fragCoord + baseOffset + dv * 0.6667), s6 = sampleClamped(fragCoord + baseOffset + dv);
        refracted = float4(s0.r * 0.36 + s1.r * 0.34 + s2.r * 0.22 + s3.r * 0.08, s1.g * 0.08 + s2.g * 0.24 + s3.g * 0.36 + s4.g * 0.24 + s5.g * 0.08, s3.b * 0.08 + s4.b * 0.22 + s5.b * 0.34 + s6.b * 0.36, s0.a * 0.12 + s1.a * 0.14 + s2.a * 0.1533 + s3.a * 0.1734 + s4.a * 0.1533 + s5.a * 0.14 + s6.a * 0.12);
    } else { refracted = sampleClamped(fragCoord + baseOffset); }
    float rawDot = dot(n2, lightDir), absDot = abs(rawDot), dirSpec = absDot > 0.0001 ? pow(absDot, specularFalloff) : 0.0;
    float specAlpha = clamp(dirSpec * (rawDot >= 0.0 ? 1.0 : 0.45) * (t * t * (0.28 + 0.72 * t) + smoothstep(-2.0, -0.25, sd) * 0.55) * specularIntensity, 0.0, 0.52);
    return half4(float3(specAlpha) + refracted.rgb * (1.0 - specAlpha), specAlpha + refracted.a * (1.0 - specAlpha));
}
"""

@Composable
fun rememberLiquidGlassRenderEffect(
    size: Size, cornerRadiusPx: Float, bezelWidthPx: Float = 28f, refractionStrength: Float = 0.40f,
    ior: Float = 1.48f, aberration: Float = 0.24f, specularIntensity: Float = 0.36f, specularFalloff: Float = 2.6f,
    lightDirX: Float = -0.62f, lightDirY: Float = -0.78f,
): RenderEffect? = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || size.width < 2f || size.height < 2f) {
    null
} else {
    rememberLiquidGlassRenderEffectApi33(size, cornerRadiusPx, bezelWidthPx, refractionStrength, ior, aberration, specularIntensity, specularFalloff, lightDirX, lightDirY)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun rememberLiquidGlassRenderEffectApi33(
    size: Size, cornerRadiusPx: Float, bezelWidthPx: Float, refractionStrength: Float, ior: Float,
    aberration: Float, specularIntensity: Float, specularFalloff: Float, lightDirX: Float, lightDirY: Float,
): RenderEffect? {
    val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() } ?: return null
    return remember(shader, size, cornerRadiusPx, bezelWidthPx, refractionStrength, ior, aberration, specularIntensity, specularFalloff, lightDirX, lightDirY) {
        runCatching {
            shader.setFloatUniform("resolution", size.width, size.height)
            shader.setFloatUniform("cornerRadius", cornerRadiusPx.coerceAtLeast(0f))
            shader.setFloatUniform("bezelWidth", bezelWidthPx.coerceAtLeast(1f))
            shader.setFloatUniform("refractionStrength", refractionStrength.coerceAtLeast(0f))
            shader.setFloatUniform("ior", ior.coerceAtLeast(1.01f))
            shader.setFloatUniform("aberration", aberration.coerceAtLeast(0f))
            shader.setFloatUniform("specularIntensity", specularIntensity.coerceIn(0f, 1f))
            shader.setFloatUniform("specularFalloff", specularFalloff.coerceAtLeast(0.5f))
            val len = hypot(lightDirX.toDouble(), lightDirY.toDouble()).toFloat().coerceAtLeast(1e-4f)
            shader.setFloatUniform("lightDir", lightDirX / len, lightDirY / len)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull()
    }
}

fun Modifier.tactilePressScale(pressedScale: Float = 1.04f, enabled: Boolean = true): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val scaleState = animateFloatAsState(
        if (enabled && interactionSource.collectIsPressedAsState().value && !reduced) pressedScale else 1f,
        spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), label = "tactilePressScale",
    )
    pointerInput(enabled, interactionSource) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val press = PressInteraction.Press(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position)
            interactionSource.tryEmit(press)
            var clean = false
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.none { it.pressed }) { clean = event.changes.none { it.isConsumed }; break }
            }
            interactionSource.tryEmit(if (clean) PressInteraction.Release(press) else PressInteraction.Cancel(press))
        }
    }.graphicsLayer { val s = scaleState.value; scaleX = s; scaleY = s }
}

@Composable
fun TravellingGlassPillRow(
    labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier,
    haze: HazeState? = LocalGlassHaze.current, tint: Color = Color.Black.copy(alpha = 0.24f),
    activeTextColor: Color = Color.White, inactiveTextColor: Color = SitaraColors.StageSecondary,
) {
    if (labels.isEmpty()) return
    val reduced = LocalReducedMotion.current; val safeSelected = selectedIndex.coerceIn(0, labels.lastIndex)
    val lensPos = animateFloatAsState(safeSelected.toFloat(), SitaraMotion.orReduced(reduced, spring(dampingRatio = 0.72f, stiffness = 420f)), label = "travellingGlassPillPosition")
    GlassSurface(modifier = modifier, haze = haze, shape = CircleShape, tint = tint) {
        Box(
            Modifier.fillMaxWidth().padding(3.dp).drawWithCache {
                val strokePx = 0.85.dp.toPx(); val count = labels.size.coerceAtLeast(1)
                onDrawBehind {
                    val slotW = size.width / count; val pos = lensPos.value.coerceIn(0f, (count - 1).toFloat())
                    val stretch = if (reduced) 0f else (sin((pos - floor(pos)) * PI.toFloat()) * 0.14f + abs(safeSelected - pos).coerceAtMost(1f) * 0.06f).coerceAtMost(0.18f)
                    val lw = (slotW * (1f + stretch)).coerceAtMost(size.width); val lh = (size.height * (1f - stretch * 0.14f)).coerceAtLeast(1f)
                    val cx = ((pos + 0.5f) * slotW).let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                    val left = (cx - lw * 0.5f).coerceIn(0f, (size.width - lw).coerceAtLeast(0f)); val top = (size.height - lh) * 0.5f
                    val corner = CornerRadius(lh * 0.5f, lh * 0.5f)
                    drawRoundRect(Brush.verticalGradient(0f to Color.White.copy(alpha = 0.28f), 0.45f to Color.White.copy(alpha = 0.15f), 1f to Color.White.copy(alpha = 0.21f), startY = top, endY = top + lh), Offset(left, top), Size(lw, lh), corner)
                    drawRoundRect(
                        Brush.linearGradient(0f to Color.White.copy(alpha = 0.52f), 0.38f to Color.White.copy(alpha = 0.16f), 0.75f to Color.White.copy(alpha = 0.08f), 1f to Color.White.copy(alpha = 0.30f), start = Offset(left, top), end = Offset(left + lw, top + lh)),
                        Offset(left + strokePx * 0.5f, top + strokePx * 0.5f), Size((lw - strokePx).coerceAtLeast(1f), (lh - strokePx).coerceAtLeast(1f)), corner, style = Stroke(strokePx),
                    )
                }
            },
        ) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, label ->
                    val sel = i == safeSelected
                    val color = animateColorAsState(if (sel) activeTextColor else inactiveTextColor, SitaraMotion.orReduced(reduced, SitaraMotion.fade(180)), label = "travellingGlassPillText").value
                    Box(
                        Modifier.weight(1f).heightIn(min = 34.dp).clip(CircleShape).tactilePressScale(1.03f).selectable(sel, role = Role.Tab) { onSelect(i) }.padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = color, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
