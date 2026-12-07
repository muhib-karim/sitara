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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Living Star & Orbit backdrop behind Now Playing and Lyrics: two slowly drifting artwork-derived radial
 * aurora blooms, concentric orbital hairlines, and a golden starlight node gliding along the orbit path.
 *
 * The animation loop only runs while [isPlaying] is true and reduced motion / AMOLED wash-off are inactive.
 * All brushes, strokes and paths are allocated once inside [drawWithCache] so draw frames allocate nothing.
 */
@Composable
fun AmbientOrbitalCanvas(
    theme: ArtworkTheme,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) {
    if (!LocalArtworkWash.current) return
    val reduced = LocalReducedMotion.current
    val audioEnergy = LocalAudioEnergy.current
    val accent = animateArtworkColor(theme.accent, "ambient accent")
    val companionArgb = remember(theme) { ambientCompanionColor(theme) }
    val companion = animateArtworkColor(companionArgb, "ambient companion")
    val starlight = remember(accent) { lerp(SitaraColors.Saffron, accent, 0.25f) }

    val transition = if (isPlaying && !reduced) rememberInfiniteTransition(label = "ambient orbital") else null
    val orbitDegState = transition?.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = ORBIT_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "orbit angle",
    )
    val driftPhaseState = transition?.animateFloat(
        initialValue = 0f,
        targetValue = TWO_PI,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = AURORA_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aurora drift",
    )

    Box(
        modifier.drawWithCache {
            val minDim = size.minDimension
            val maxDim = size.maxDimension
            val centerX = size.width * 0.5f
            val centerY = size.height * 0.36f

            val primaryRadius = maxDim * 0.56f
            val secondaryRadius = maxDim * 0.48f
            val primaryBloom = Brush.radialGradient(
                colors = listOf(accent.copy(alpha = 0.46f), accent.copy(alpha = 0.16f), Color.Transparent),
                center = Offset.Zero,
                radius = primaryRadius,
            )
            val secondaryBloom = Brush.radialGradient(
                colors = listOf(companion.copy(alpha = 0.40f), companion.copy(alpha = 0.12f), Color.Transparent),
                center = Offset.Zero,
                radius = secondaryRadius,
            )

            val innerRingRadius = minDim * 0.33f
            val orbitRadius = minDim * 0.43f
            val outerRingRadius = minDim * 0.53f
            val ringStroke = Stroke(width = 0.9.dp.toPx())
            val arcStroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            val innerRingColor = Color.White.copy(alpha = 0.12f)
            val outerRingColor = accent.copy(alpha = 0.20f)
            val arcColor = starlight.copy(alpha = 0.44f)
            val arcTopLeft = Offset(-orbitRadius, -orbitRadius)
            val arcSize = Size(orbitRadius * 2f, orbitRadius * 2f)

            val starGlowRadius = 26.dp.toPx()
            val starGlow = Brush.radialGradient(
                colors = listOf(starlight.copy(alpha = 0.90f), starlight.copy(alpha = 0.28f), Color.Transparent),
                center = Offset.Zero,
                radius = starGlowRadius,
            )
            val starRadius = 6.5.dp.toPx()
            val starInner = starRadius * 0.24f
            val starPath = Path().apply {
                moveTo(0f, -starRadius)
                quadraticTo(starInner, -starInner, starRadius, 0f)
                quadraticTo(starInner, starInner, 0f, starRadius)
                quadraticTo(-starInner, starInner, -starRadius, 0f)
                quadraticTo(-starInner, -starInner, 0f, -starRadius)
                close()
            }
            val starCoreColor = Color.White.copy(alpha = 0.95f)
            val driftX = size.width * 0.16f
            val driftY = size.height * 0.10f

            onDrawBehind {
                val deg = orbitDegState?.value ?: REST_ORBIT_DEG
                val phase = driftPhaseState?.value ?: REST_DRIFT_PHASE
                val pulse = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f

                // Periodic Lissajous paths wrap seamlessly at 2*PI with no jump on restart.
                val primaryX = centerX - size.width * 0.12f + cos(phase) * driftX
                val primaryY = centerY - size.height * 0.06f + sin(phase * 2f) * driftY
                val secondaryX = centerX + size.width * 0.16f - cos(phase) * driftX
                val secondaryY = size.height * 0.64f + sin(phase) * driftY

                translate(primaryX, primaryY) {
                    drawCircle(brush = primaryBloom, radius = primaryRadius * (1f + pulse * 0.07f), center = Offset.Zero)
                }
                translate(secondaryX, secondaryY) {
                    drawCircle(brush = secondaryBloom, radius = secondaryRadius * (1f + pulse * 0.05f), center = Offset.Zero)
                }

                translate(centerX, centerY) {
                    drawCircle(color = innerRingColor, radius = innerRingRadius, center = Offset.Zero, style = ringStroke)
                    drawCircle(color = outerRingColor, radius = outerRingRadius, center = Offset.Zero, style = ringStroke)
                    drawArc(
                        color = arcColor,
                        startAngle = deg - ORBIT_TRAIL_DEG,
                        sweepAngle = ORBIT_TRAIL_DEG,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = arcStroke,
                    )
                    val rad = deg * DEG_TO_RAD
                    val starX = cos(rad) * orbitRadius
                    val starY = sin(rad) * orbitRadius
                    translate(starX, starY) {
                        drawCircle(brush = starGlow, radius = starGlowRadius * (1f + pulse * 0.20f), center = Offset.Zero)
                        drawPath(path = starPath, color = starCoreColor)
                    }
                }
            }
        },
    )
}

/** Analogous companion hue shifted +38° from [theme]'s accent, or warm saffron when the cover is neutral grey. */
internal fun ambientCompanionColor(theme: ArtworkTheme): Int {
    val (h, s, _) = ArtworkPalette.toHsl(theme.accent)
    if (s < 0.08f) return SAFFRON_ARGB
    return ArtworkPalette.fromHsl((h + 38f) % 360f, s.coerceIn(0.45f, 0.85f), 0.56f)
}

/** Orbital coordinates for a starlight node at [angleDeg] along a ring of [radius]. */
internal fun ambientOrbitPosition(angleDeg: Float, radius: Float): Pair<Float, Float> {
    val rad = angleDeg * DEG_TO_RAD
    return (cos(rad) * radius) to (sin(rad) * radius)
}

private const val ORBIT_DURATION_MS = 28_000
private const val AURORA_DURATION_MS = 18_000
private const val REST_ORBIT_DEG = -42f
private const val REST_DRIFT_PHASE = 0.65f
private const val ORBIT_TRAIL_DEG = 64f
private const val TWO_PI = (2.0 * PI).toFloat()
private const val DEG_TO_RAD = (PI / 180.0).toFloat()
private const val SAFFRON_ARGB = 0xFFFF9F1C.toInt()
