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

/**
 * Optical Liquid Glass AGSL shader (Android 13 / API 33+):
 * - Rounded-rectangle signed distance field (`sdRoundedRect`) with analytical C1 gradient normal.
 * - Quarter-circle meniscus edge refraction via Snell's law inside bevel thickness `bezelWidth`.
 * - Corner-weighted 7-tap energy-conserving spectral chromatic dispersion peaking softly at corners.
 * - Directional Fresnel specular highlight with opposing bottom-right internal caustic bounce.
 */
internal const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float cornerRadius;
uniform float bezelWidth;
uniform float refractionStrength;
uniform float ior;
uniform float aberration;
uniform float specularIntensity;
uniform float specularFalloff;
uniform float2 lightDir;

float sdRoundedRect(float2 p, float2 halfSize, float r) {
    float2 b = max(halfSize - float2(r), float2(0.0));
    float2 q = abs(p) - b;
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float2 gradRoundedRect(float2 p, float2 halfSize, float r) {
    float2 b = max(halfSize - float2(r), float2(0.0));
    float2 q = abs(p) - b;
    float2 s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    if (q.x > 0.0 && q.y > 0.0) {
        float len = max(length(q), 0.0001);
        return s * (q / len);
    }
    return q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y);
}

float4 sampleClamped(float2 pos) {
    float2 maxCoord = max(resolution - float2(0.5), float2(0.5));
    return float4(content.eval(clamp(pos, float2(0.5), maxCoord)));
}

half4 main(float2 fragCoord) {
    if (resolution.x < 2.0 || resolution.y < 2.0) {
        return content.eval(fragCoord);
    }
    float2 halfSize = resolution * 0.5;
    float2 p = fragCoord - halfSize;
    float minHalf = min(halfSize.x, halfSize.y);
    float r = clamp(cornerRadius, 0.0, minHalf);
    float sd = sdRoundedRect(p, halfSize, r);
    if (sd > 0.0) {
        return content.eval(fragCoord);
    }

    float h = clamp(bezelWidth, 1.0, minHalf);
    float distIn = -sd;
    if (distIn >= h) {
        return content.eval(fragCoord);
    }

    float t = clamp(1.0 - distIn / h, 0.0, 1.0);
    float2 normal2D = gradRoundedRect(p, halfSize, r);

    // Quarter-circle meniscus profile normal & Snell refraction into the lens.
    float sinTheta = t;
    float cosTheta = sqrt(max(1.0 - t * t, 0.04));
    float3 normal3D = normalize(float3(normal2D * sinTheta, cosTheta));
    float eta = 1.0 / max(ior, 1.01);
    float3 refractedRay = refract(float3(0.0, 0.0, -1.0), normal3D, eta);
    float2 baseOffset = (refractedRay.xy / max(-refractedRay.z, 0.25)) * h * refractionStrength;

    // Corner-weighted 7-tap spectral chromatic dispersion peaking softly at rounded corners.
    float hx = max(halfSize.x, 1.0);
    float hy = max(halfSize.y, 1.0);
    float cornerFactor = clamp(abs((p.x * p.y) / (hx * hy)), 0.0, 1.0);
    float disp = aberration * cornerFactor;

    float4 refracted;
    if (disp > 0.002) {
        float2 dispVec = baseOffset * (disp * 1.45) - normal2D * (disp * h * 0.14 * t);
        float4 s0 = sampleClamped(fragCoord + baseOffset - dispVec);
        float4 s1 = sampleClamped(fragCoord + baseOffset - dispVec * 0.6667);
        float4 s2 = sampleClamped(fragCoord + baseOffset - dispVec * 0.3333);
        float4 s3 = sampleClamped(fragCoord + baseOffset);
        float4 s4 = sampleClamped(fragCoord + baseOffset + dispVec * 0.3333);
        float4 s5 = sampleClamped(fragCoord + baseOffset + dispVec * 0.6667);
        float4 s6 = sampleClamped(fragCoord + baseOffset + dispVec);

        float red = s0.r * 0.36 + s1.r * 0.34 + s2.r * 0.22 + s3.r * 0.08;
        float green = s1.g * 0.08 + s2.g * 0.24 + s3.g * 0.36 + s4.g * 0.24 + s5.g * 0.08;
        float blue = s3.b * 0.08 + s4.b * 0.22 + s5.b * 0.34 + s6.b * 0.36;
        float alpha = s0.a * 0.12 + s1.a * 0.14 + s2.a * 0.1533 + s3.a * 0.1734 + s4.a * 0.1533 + s5.a * 0.14 + s6.a * 0.12;
        refracted = float4(red, green, blue, alpha);
    } else {
        refracted = sampleClamped(fragCoord + baseOffset);
    }

    // Directional Fresnel specular highlight (top-left key + subtle bottom-right caustic).
    float rawDot = dot(normal2D, lightDir);
    float absDot = abs(rawDot);
    float dirSpec = absDot > 0.0001 ? pow(absDot, specularFalloff) : 0.0;
    float sideBias = rawDot >= 0.0 ? 1.0 : 0.45;
    float fresnel = t * t * (0.28 + 0.72 * t);
    float rimGlow = smoothstep(-2.0, -0.25, sd) * 0.55;
    float specAlpha = clamp(dirSpec * sideBias * (fresnel + rimGlow) * specularIntensity, 0.0, 0.52);

    float3 outRgb = float3(specAlpha) + refracted.rgb * (1.0 - specAlpha);
    float outA = specAlpha + refracted.a * (1.0 - specAlpha);
    return half4(outRgb, outA);
}
"""

/**
 * Safe cached AGSL Liquid Glass [RenderEffect] for Android 13+ (API 33+).
 * Guarded by both SDK level and `runCatching` so pre-33 devices and JVM Robolectric / Papyrus
 * runners smoothly fall back to the Canvas/Haze specular renderer without crashing.
 */
@Composable
fun rememberLiquidGlassRenderEffect(
    size: Size,
    cornerRadiusPx: Float,
    bezelWidthPx: Float = 28f,
    refractionStrength: Float = 0.40f,
    ior: Float = 1.48f,
    aberration: Float = 0.24f,
    specularIntensity: Float = 0.36f,
    specularFalloff: Float = 2.6f,
    lightDirX: Float = -0.62f,
    lightDirY: Float = -0.78f,
): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
    if (size.width < 2f || size.height < 2f) return null
    return rememberLiquidGlassRenderEffectApi33(
        size = size,
        cornerRadiusPx = cornerRadiusPx,
        bezelWidthPx = bezelWidthPx,
        refractionStrength = refractionStrength,
        ior = ior,
        aberration = aberration,
        specularIntensity = specularIntensity,
        specularFalloff = specularFalloff,
        lightDirX = lightDirX,
        lightDirY = lightDirY,
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun rememberLiquidGlassRenderEffectApi33(
    size: Size,
    cornerRadiusPx: Float,
    bezelWidthPx: Float,
    refractionStrength: Float,
    ior: Float,
    aberration: Float,
    specularIntensity: Float,
    specularFalloff: Float,
    lightDirX: Float,
    lightDirY: Float,
): RenderEffect? {
    val shader = remember {
        runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull()
    } ?: return null

    return remember(
        shader,
        size,
        cornerRadiusPx,
        bezelWidthPx,
        refractionStrength,
        ior,
        aberration,
        specularIntensity,
        specularFalloff,
        lightDirX,
        lightDirY,
    ) {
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
            AndroidRenderEffect
                .createRuntimeShaderEffect(shader, "content")
                .asComposeRenderEffect()
        }.getOrNull()
    }
}

/**
 * Tactile spring-driven glass press bloom: subtly lifts scale on touch-down and rebounds crisply on
 * release. Reads the animated scale strictly in the draw phase (`graphicsLayer`) so animations cause
 * zero recompositions, and observes pointer down/up on [PointerEventPass.Initial] without consuming
 * events so downstream `clickable` / `selectable` / scroll gestures work unaltered.
 */
fun Modifier.tactilePressScale(
    pressedScale: Float = 1.04f,
    enabled: Boolean = true,
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed = interactionSource.collectIsPressedAsState().value
    val scaleState = animateFloatAsState(
        targetValue = if (enabled && pressed && !reduced) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.62f,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tactilePressScale",
    )

    this
        .pointerInput(enabled, interactionSource) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
                val down = awaitFirstDown(
                    requireUnconsumed = false,
                    pass = PointerEventPass.Initial,
                )
                val press = PressInteraction.Press(down.position)
                interactionSource.tryEmit(press)
                var releasedCleanly = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.none { it.pressed }) {
                        releasedCleanly = event.changes.none { it.isConsumed }
                        break
                    }
                }
                interactionSource.tryEmit(
                    if (releasedCleanly) PressInteraction.Release(press) else PressInteraction.Cancel(press),
                )
            }
        }
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
}

/**
 * Floating Liquid Glass capsule housing a spring-animated translucent specular selection lens that
 * glides smoothly across tabs with subtle elastic stretch during travel (zero hard alpha snapping),
 * preserving `Role.Tab` accessibility semantics for every tab.
 */
@Composable
fun TravellingGlassPillRow(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    haze: HazeState? = LocalGlassHaze.current,
    tint: Color = Color.Black.copy(alpha = 0.24f),
    activeTextColor: Color = Color.White,
    inactiveTextColor: Color = SitaraColors.StageSecondary,
) {
    if (labels.isEmpty()) return
    val reduced = LocalReducedMotion.current
    val safeSelected = selectedIndex.coerceIn(0, labels.lastIndex)
    val lensPositionState = animateFloatAsState(
        targetValue = safeSelected.toFloat(),
        animationSpec = SitaraMotion.orReduced(
            reduced,
            spring(
                dampingRatio = 0.72f,
                stiffness = 420f,
            ),
        ),
        label = "travellingGlassPillPosition",
    )

    GlassSurface(
        modifier = modifier,
        haze = haze,
        shape = CircleShape,
        tint = tint,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(3.dp)
                .drawWithCache {
                    val strokePx = 0.85.dp.toPx()
                    val count = labels.size.coerceAtLeast(1)
                    onDrawBehind {
                        val slotWidth = size.width / count
                        val pos = lensPositionState.value.coerceIn(0f, (count - 1).toFloat())
                        val frac = pos - floor(pos)
                        val midTravel = sin(frac * PI.toFloat())
                        val distanceFactor = abs(safeSelected.toFloat() - pos).coerceAtMost(1f)
                        val stretch = if (reduced) 0f else (midTravel * 0.14f + distanceFactor * 0.06f).coerceAtMost(0.18f)

                        val lensWidth = (slotWidth * (1f + stretch)).coerceAtMost(size.width)
                        val lensHeight = (size.height * (1f - stretch * 0.14f)).coerceAtLeast(1f)
                        val centerRaw = (pos + 0.5f) * slotWidth
                        val centerX = if (layoutDirection == LayoutDirection.Rtl) size.width - centerRaw else centerRaw
                        val left = (centerX - lensWidth * 0.5f).coerceIn(0f, (size.width - lensWidth).coerceAtLeast(0f))
                        val top = (size.height - lensHeight) * 0.5f
                        val radius = lensHeight * 0.5f
                        val corner = CornerRadius(radius, radius)

                        val lensFill = Brush.verticalGradient(
                            0.0f to Color.White.copy(alpha = 0.28f),
                            0.45f to Color.White.copy(alpha = 0.15f),
                            1.0f to Color.White.copy(alpha = 0.21f),
                            startY = top,
                            endY = top + lensHeight,
                        )
                        val lensRim = Brush.linearGradient(
                            0.0f to Color.White.copy(alpha = 0.52f),
                            0.38f to Color.White.copy(alpha = 0.16f),
                            0.75f to Color.White.copy(alpha = 0.08f),
                            1.0f to Color.White.copy(alpha = 0.30f),
                            start = Offset(left, top),
                            end = Offset(left + lensWidth, top + lensHeight),
                        )

                        drawRoundRect(
                            brush = lensFill,
                            topLeft = Offset(left, top),
                            size = Size(lensWidth, lensHeight),
                            cornerRadius = corner,
                        )
                        drawRoundRect(
                            brush = lensRim,
                            topLeft = Offset(left + strokePx * 0.5f, top + strokePx * 0.5f),
                            size = Size(
                                (lensWidth - strokePx).coerceAtLeast(1f),
                                (lensHeight - strokePx).coerceAtLeast(1f),
                            ),
                            cornerRadius = corner,
                            style = Stroke(width = strokePx),
                        )
                    }
                },
        ) {
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { index, label ->
                    val selected = index == safeSelected
                    val textColor = animateColorAsState(
                        targetValue = if (selected) activeTextColor else inactiveTextColor,
                        animationSpec = SitaraMotion.orReduced(reduced, SitaraMotion.fade(180)),
                        label = "travellingGlassPillText",
                    ).value
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 34.dp)
                            .clip(CircleShape)
                            .tactilePressScale(pressedScale = 1.03f)
                            .selectable(
                                selected = selected,
                                role = Role.Tab,
                                onClick = { onSelect(index) },
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            color = textColor,
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
