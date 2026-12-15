package app.sitara.music.feature.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraMotion
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

internal const val WAVEFORM_BARS = 48
private const val TWO_PI = (2.0 * PI).toFloat()
private const val MIN_BAR_AMPLITUDE = 0.18f
private const val MAX_BAR_AMPLITUDE = 1.0f

@Composable
internal fun WaveformScrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null) {
    val trackId = state.track?.id
    var dragging by remember(trackId) { mutableStateOf(false) }
    var dragValue by remember(trackId) { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(0)
    val value = when {
        dragging -> dragValue
        duration > 0 -> (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val bars = remember(trackId) { waveformBars(trackId) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val played = MaterialTheme.colorScheme.primary
    val playheadColor = remember(played) { lerp(played, Color.White, 0.45f) }
    val unplayed = Color.White.copy(alpha = 0.24f)
    val seekable = duration > 0 && !state.failed
    val seekLabel = stringResource(R.string.player_seek)
    val reduced = LocalReducedMotion.current
    val audioEnergy = LocalAudioEnergy.current
    val dragScale by animateFloatAsState(if (dragging) 1.24f else 1f, SitaraMotion.orReduced(reduced, SitaraMotion.smooth()), label = "waveform drag scale")
    var totalWidthPx by remember { mutableFloatStateOf(1f) }
    Box(Modifier.fillMaxWidth().height(48.dp).onSizeChanged { totalWidthPx = it.width.toFloat().coerceAtLeast(1f) }.testTag("waveform-scrubber")) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 10.dp.toPx()
            val span = (size.width - inset * 2f).coerceAtLeast(1f)
            val step = if (bars.size > 1) span / (bars.size - 1) else span
            val strokeWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val centerY = size.height / 2f
            val maxHalfHeight = (size.height * 0.36f).coerceAtLeast(strokeWidth)
            val activePos = value * bars.lastIndex.coerceAtLeast(1)
            val activeIndex = activePos.roundToInt().coerceIn(0, bars.lastIndex)
            val liveBoost = if (state.isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) * 0.20f else 0f
            for (i in bars.indices) {
                val fraction = if (bars.size > 1) i.toFloat() / bars.lastIndex else 0f
                val x = if (rtl) size.width - inset - fraction * span else inset + fraction * span
                val distance = abs(i - activePos)
                val pulse = if (distance < 2.6f) 1f + (dragScale - 1f + liveBoost) * (1f - distance / 2.6f) else 1f
                val halfHeight = (bars[i] * maxHalfHeight * pulse).coerceIn(strokeWidth * 0.5f, size.height * 0.46f)
                val color = when {
                    seekable && i == activeIndex && value > 0f -> playheadColor
                    fraction <= value && value > 0f -> played
                    else -> unplayed
                }
                drawLine(color, Offset(x, centerY - halfHeight), Offset(x, centerY + halfHeight), if (seekable && i == activeIndex && dragging) strokeWidth * 1.18f else strokeWidth, StrokeCap.Round)
            }
        }
        if (dragging && duration > 0) {
            val density = LocalDensity.current
            val pillHalfPx = with(density) { 36.dp.toPx() }
            val insetPx = with(density) { 10.dp.toPx() }
            val rawX = insetPx + (totalWidthPx - insetPx * 2f) * (if (rtl) 1f - value else value)
            val clampedX = (rawX - pillHalfPx).coerceIn(0f, (totalWidthPx - pillHalfPx * 2f).coerceAtLeast(0f))
            val yOffsetPx = with(density) { (-34).dp.roundToPx() }
            Box(Modifier.align(Alignment.TopStart).offset { IntOffset(clampedX.roundToInt(), yOffsetPx) }) {
                GlassSurface(shape = CircleShape, tint = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(formatDuration((value * duration).toLong()), color = SitaraColors.StageContent, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
                }
            }
        }
        Slider(
            value, { dragging = true; dragValue = it }, Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp).semantics { contentDescription = seekLabel }, enabled = seekable,
            onValueChangeFinished = { if (dragging && duration > 0) actions.seekTo((dragValue * duration).toLong()); dragging = false }, colors = transparentSliderColors(),
        )
    }
    ScrubberTimes(state, value, duration, onSignalPath)
}

internal fun waveformBars(trackId: String?, count: Int = WAVEFORM_BARS): FloatArray {
    require(count > 0) { "waveform bar count must be positive: $count" }
    val seed = fnv1a64(trackId.orEmpty().ifBlank { "sitara-default" })
    fun unit(shift: Int) = ((seed ushr shift) and 0xFFFFL).toFloat() / 65535f
    val (p1, p2, p3, p4) = floatArrayOf(unit(0) * TWO_PI, unit(16) * TWO_PI, unit(32) * TWO_PI, unit(48) * TWO_PI)
    val (f1, f2, f3) = floatArrayOf(2.2f + unit(8) * 1.4f, 5.0f + unit(24) * 2.4f, 9.5f + unit(40) * 3.0f)
    val raw = FloatArray(count) { i ->
        val t = if (count > 1) i.toFloat() / (count - 1) else 0.5f
        val arc = 0.58f + 0.42f * sin(t * PI.toFloat())
        val phrase = 0.72f + 0.28f * sin(t * 1.6f * TWO_PI + p4)
        arc * phrase * (0.48f * (0.5f + 0.5f * sin(t * f1 * TWO_PI + p1)) + 0.34f * (0.5f + 0.5f * sin(t * f2 * TWO_PI + p2)) + 0.18f * (0.5f + 0.5f * cos(t * f3 * TWO_PI + p3)))
    }
    val smooth = FloatArray(count) { i -> 0.22f * raw[(i - 1).coerceAtLeast(0)] + 0.56f * raw[i] + 0.22f * raw[(i + 1).coerceAtMost(count - 1)] }
    val minVal = smooth.min()
    val range = (smooth.max() - minVal).coerceAtLeast(0.001f)
    return FloatArray(count) { (MIN_BAR_AMPLITUDE + (smooth[it] - minVal) / range * (MAX_BAR_AMPLITUDE - MIN_BAR_AMPLITUDE)).coerceIn(MIN_BAR_AMPLITUDE, MAX_BAR_AMPLITUDE) }
}

private fun fnv1a64(text: String): Long {
    var hash = -3750763034362895579L
    for (ch in text) hash = (hash xor ch.code.toLong()) * 1099511628211L
    return hash
}
