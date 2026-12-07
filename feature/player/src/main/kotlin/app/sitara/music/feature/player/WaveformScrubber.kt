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
import androidx.compose.material3.SliderDefaults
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

/**
 * Tactile harmonic waveform scrubber for Now Playing: 48 smooth, deterministic amplitude bars derived from
 * the playing track's id, illuminated in the artwork accent up to the playhead, with a floating glass time
 * readout pill while dragging and full TalkBack / keyboard / RTL parity via the transparent [Slider] overlay.
 */
@Composable
internal fun WaveformScrubber(
    state: PlayerUiState,
    actions: PlayerActions,
    onSignalPath: (() -> Unit)? = null,
) {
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
    val dragScale by animateFloatAsState(
        targetValue = if (dragging) 1.24f else 1f,
        animationSpec = SitaraMotion.orReduced(reduced, SitaraMotion.smooth()),
        label = "waveform drag scale",
    )

    var totalWidthPx by remember { mutableFloatStateOf(1f) }
    Box(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .onSizeChanged { totalWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .testTag("waveform-scrubber"),
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 10.dp.toPx()
            val span = (size.width - inset * 2f).coerceAtLeast(1f)
            val step = if (bars.size > 1) span / (bars.size - 1) else span
            val strokeWidth = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val centerY = size.height / 2f
            val maxHalfHeight = (size.height * 0.36f).coerceAtLeast(strokeWidth)
            val activePos = value * (bars.lastIndex).coerceAtLeast(1)
            val activeIndex = activePos.roundToInt().coerceIn(0, bars.lastIndex)
            val liveBoost = if (state.isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) * 0.20f else 0f

            for (i in bars.indices) {
                val fraction = if (bars.size > 1) i.toFloat() / bars.lastIndex else 0f
                val x = if (rtl) size.width - inset - fraction * span else inset + fraction * span
                val distance = abs(i - activePos)
                val pulse = if (distance < 2.6f) {
                    val influence = 1f - (distance / 2.6f)
                    1f + (dragScale - 1f + liveBoost) * influence
                } else {
                    1f
                }
                val halfHeight = (bars[i] * maxHalfHeight * pulse).coerceIn(strokeWidth * 0.5f, size.height * 0.46f)
                val color = when {
                    seekable && i == activeIndex && value > 0f -> playheadColor
                    fraction <= value && value > 0f -> played
                    else -> unplayed
                }
                drawLine(
                    color = color,
                    start = Offset(x, centerY - halfHeight),
                    end = Offset(x, centerY + halfHeight),
                    strokeWidth = if (seekable && i == activeIndex && dragging) strokeWidth * 1.18f else strokeWidth,
                    cap = StrokeCap.Round,
                )
            }
        }

        if (dragging && duration > 0) {
            val density = LocalDensity.current
            val pillHalfPx = with(density) { 36.dp.toPx() }
            val insetPx = with(density) { 10.dp.toPx() }
            val visualFraction = if (rtl) 1f - value else value
            val rawX = insetPx + (totalWidthPx - insetPx * 2f) * visualFraction
            val clampedX = (rawX - pillHalfPx).coerceIn(0f, (totalWidthPx - pillHalfPx * 2f).coerceAtLeast(0f))
            val yOffsetPx = with(density) { (-34).dp.roundToPx() }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset { IntOffset(clampedX.roundToInt(), yOffsetPx) },
            ) {
                GlassSurface(shape = CircleShape, tint = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(
                        text = formatDuration((value * duration).toLong()),
                        color = SitaraColors.StageContent,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
            }
        }

        // Same transparent Slider overlay as Scrubber for identical touch, keyboard, RTL and TalkBack behavior.
        Slider(
            value = value,
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                if (dragging && duration > 0) actions.seekTo((dragValue * duration).toLong())
                dragging = false
            },
            enabled = seekable,
            colors = SliderDefaults.colors(
                thumbColor = Color.Transparent,
                activeTrackColor = Color.Transparent,
                inactiveTrackColor = Color.Transparent,
                disabledThumbColor = Color.Transparent,
                disabledActiveTrackColor = Color.Transparent,
                disabledInactiveTrackColor = Color.Transparent,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp).semantics { contentDescription = seekLabel },
        )
    }
    ScrubberTimes(state, value, duration, onSignalPath = onSignalPath)
}

/**
 * Generates [count] deterministic, musically phrased bar amplitudes in `[0.18f, 1.0f]` from [trackId].
 * Uses layered low-frequency harmonics + a gentle song-arc envelope + 3-tap smoothing so bars always flow
 * smoothly like an audio envelope instead of jagged random spikes.
 */
internal fun waveformBars(trackId: String?, count: Int = WAVEFORM_BARS): FloatArray {
    require(count > 0) { "waveform bar count must be positive: $count" }
    val seed = fnv1a64(trackId.orEmpty().ifBlank { "sitara-default" })
    fun unit(shift: Int): Float = (((seed ushr shift) and 0xFFFFL).toFloat() / 65535f)

    val phase1 = unit(0) * TWO_PI
    val phase2 = unit(16) * TWO_PI
    val phase3 = unit(32) * TWO_PI
    val phase4 = unit(48) * TWO_PI
    val freq1 = 2.2f + unit(8) * 1.4f
    val freq2 = 5.0f + unit(24) * 2.4f
    val freq3 = 9.5f + unit(40) * 3.0f

    val raw = FloatArray(count) { i ->
        val t = if (count > 1) i.toFloat() / (count - 1) else 0.5f
        // Song-structure arc: gentle intro/outro taper with fuller chorus body in the middle.
        val arc = 0.58f + 0.42f * sin(t * PI.toFloat())
        val h1 = 0.50f + 0.50f * sin(t * freq1 * TWO_PI + phase1)
        val h2 = 0.50f + 0.50f * sin(t * freq2 * TWO_PI + phase2)
        val h3 = 0.50f + 0.50f * cos(t * freq3 * TWO_PI + phase3)
        val phrase = 0.72f + 0.28f * sin(t * 1.6f * TWO_PI + phase4)
        arc * phrase * (0.48f * h1 + 0.34f * h2 + 0.18f * h3)
    }

    // 3-tap smoothing prevents abrupt jumps between adjacent bars.
    val smooth = FloatArray(count) { i ->
        val prev = raw[(i - 1).coerceAtLeast(0)]
        val curr = raw[i]
        val next = raw[(i + 1).coerceAtMost(count - 1)]
        0.22f * prev + 0.56f * curr + 0.22f * next
    }

    var minVal = Float.POSITIVE_INFINITY
    var maxVal = Float.NEGATIVE_INFINITY
    for (v in smooth) {
        if (v < minVal) minVal = v
        if (v > maxVal) maxVal = v
    }
    val range = (maxVal - minVal).coerceAtLeast(0.001f)
    return FloatArray(count) { i ->
        val normalized = (smooth[i] - minVal) / range
        (MIN_BAR_AMPLITUDE + normalized * (MAX_BAR_AMPLITUDE - MIN_BAR_AMPLITUDE)).coerceIn(MIN_BAR_AMPLITUDE, MAX_BAR_AMPLITUDE)
    }
}

private fun fnv1a64(text: String): Long {
    var hash = -3750763034362895579L // 0xcbf29ce484222325
    for (ch in text) {
        hash = hash xor ch.code.toLong()
        hash *= 1099511628211L // 0x100000001b3
    }
    return hash
}

private const val TWO_PI = (2.0 * PI).toFloat()
private const val MIN_BAR_AMPLITUDE = 0.18f
private const val MAX_BAR_AMPLITUDE = 1.0f
