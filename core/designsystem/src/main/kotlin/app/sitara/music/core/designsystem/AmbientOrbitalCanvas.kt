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

@Composable
fun AmbientOrbitalCanvas(theme: ArtworkTheme, isPlaying: Boolean, modifier: Modifier = Modifier) {
    if (!LocalArtworkWash.current) return
    val reduced = LocalReducedMotion.current; val audioEnergy = LocalAudioEnergy.current
    val accent = animateArtworkColor(theme.accent, "ambient accent")
    val companion = animateArtworkColor(remember(theme) { ambientCompanionColor(theme) }, "ambient companion")
    val starlight = remember(accent) { lerp(SitaraColors.Saffron, accent, 0.25f) }
    val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "ambient orbital") else null
    val orbitDeg = tr?.animateFloat(0f, 360f, infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart), "orbit angle")
    val driftPhase = tr?.animateFloat(0f, (2.0 * PI).toFloat(), infiniteRepeatable(tween(18_000, easing = LinearEasing), RepeatMode.Restart), "aurora drift")
    Box(
        modifier.drawWithCache {
            val minD = size.minDimension; val maxD = size.maxDimension
            val cx = size.width * 0.5f; val cy = size.height * 0.36f
            val r1 = maxD * 0.56f; val r2 = maxD * 0.48f
            val bloom1 = Brush.radialGradient(listOf(accent.copy(alpha = 0.46f), accent.copy(alpha = 0.16f), Color.Transparent), Offset.Zero, r1)
            val bloom2 = Brush.radialGradient(listOf(companion.copy(alpha = 0.40f), companion.copy(alpha = 0.12f), Color.Transparent), Offset.Zero, r2)
            val innerR = minD * 0.33f; val orbitR = minD * 0.43f; val outerR = minD * 0.53f
            val ringStroke = Stroke(0.9.dp.toPx()); val arcStroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round)
            val innerC = Color.White.copy(alpha = 0.12f); val outerC = accent.copy(alpha = 0.20f); val arcC = starlight.copy(alpha = 0.44f)
            val arcTL = Offset(-orbitR, -orbitR); val arcSz = Size(orbitR * 2f, orbitR * 2f)
            val glowR = 26.dp.toPx()
            val starGlow = Brush.radialGradient(listOf(starlight.copy(alpha = 0.90f), starlight.copy(alpha = 0.28f), Color.Transparent), Offset.Zero, glowR)
            val sr = 6.5.dp.toPx(); val si = sr * 0.24f
            val starPath = Path().apply {
                moveTo(0f, -sr); quadraticTo(si, -si, sr, 0f); quadraticTo(si, si, 0f, sr)
                quadraticTo(-si, si, -sr, 0f); quadraticTo(-si, -si, 0f, -sr); close()
            }
            val coreC = Color.White.copy(alpha = 0.95f); val dx = size.width * 0.16f; val dy = size.height * 0.10f
            onDrawBehind {
                val deg = orbitDeg?.value ?: -42f; val ph = driftPhase?.value ?: 0.65f
                val pulse = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
                translate(cx - size.width * 0.12f + cos(ph) * dx, cy - size.height * 0.06f + sin(ph * 2f) * dy) { drawCircle(bloom1, r1 * (1f + pulse * 0.07f), Offset.Zero) }
                translate(cx + size.width * 0.16f - cos(ph) * dx, size.height * 0.64f + sin(ph) * dy) { drawCircle(bloom2, r2 * (1f + pulse * 0.05f), Offset.Zero) }
                translate(cx, cy) {
                    drawCircle(innerC, innerR, Offset.Zero, style = ringStroke)
                    drawCircle(outerC, outerR, Offset.Zero, style = ringStroke)
                    drawArc(arcC, deg - 64f, 64f, false, arcTL, arcSz, style = arcStroke)
                    val (sx, sy) = ambientOrbitPosition(deg, orbitR)
                    translate(sx, sy) { drawCircle(starGlow, glowR * (1f + pulse * 0.20f), Offset.Zero); drawPath(starPath, coreC) }
                }
            }
        },
    )
}

internal fun ambientCompanionColor(theme: ArtworkTheme): Int = ArtworkPalette.toHsl(theme.accent).let { (h, s, _) ->
    if (s < 0.08f) 0xFFFF9F1C.toInt() else ArtworkPalette.fromHsl((h + 38f) % 360f, s.coerceIn(0.45f, 0.85f), 0.56f)
}

internal fun ambientOrbitPosition(angleDeg: Float, radius: Float): Pair<Float, Float> =
    (angleDeg * (PI / 180.0).toFloat()).let { (cos(it) * radius) to (sin(it) * radius) }
