package app.sitara.music.feature.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.RepeatMode

@Composable
internal fun PlayerControls(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    onTuning: (() -> Unit)? = null,
    onSleepTimer: (() -> Unit)? = null,
    onQueue: (() -> Unit)? = null,
    onSignalPath: (() -> Unit)? = null,
    compact: Boolean = false,
) = Column(modifier) {
    val signal = if (compact) null else onSignalPath
    if (state.waveformScrubber) WaveformScrubber(state, actions, signal) else Scrubber(state, actions, signal, compact)
    if (state.failed) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_playback_failed), color = SitaraColors.StageContent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            PillButton(stringResource(R.string.player_try_again), actions::retryPlayback)
            PillButton(stringResource(R.string.player_skip), actions::next, primary = false)
        }
    }
    val (mainIcon, mainLabelRes) = when {
        state.failed -> SitaraIcons.Retry to R.string.player_try_again
        state.isPlaying -> SitaraIcons.Pause to R.string.player_pause
        else -> SitaraIcons.Play to R.string.player_play
    }
    val mainLabel = stringResource(mainLabelRes)
    Row(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 8.dp, bottom = if (compact) 2.dp else 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        val sideBtn = if (compact) 48.dp else 56.dp
        val sideIcon = if (compact) 28.dp else 32.dp
        IconButton(actions::previous, Modifier.size(sideBtn).tactilePressScale(0.86f)) { Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(sideIcon)) }
        Box(
            Modifier.size(if (compact) 56.dp else 72.dp).tactilePressScale(0.86f).clip(CircleShape).clickable(role = Role.Button, onClick = actions::togglePlay).semantics { contentDescription = mainLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(mainIcon, null, tint = Color.White, modifier = Modifier.size(if (compact) 36.dp else 44.dp)) }
        IconButton(actions::next, Modifier.size(sideBtn).tactilePressScale(0.86f)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(sideIcon)) }
    }
    if (!compact) {
        val shuffleState = stringResource(if (state.shuffled) R.string.player_state_on else R.string.player_state_off)
        val repeatState = stringResource(
            when (state.repeatMode) {
                RepeatMode.OFF -> R.string.player_repeat_off
                RepeatMode.ALL -> R.string.player_repeat_all
                RepeatMode.ONE -> R.string.player_repeat_one
            },
        )
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UtilityIconButton(SitaraIcons.Shuffle, stringResource(R.string.player_shuffle), state.shuffled, actions::toggleShuffle, Modifier.semantics { stateDescription = shuffleState })
            if (onTuning != null) TuningButton(state.tuning, onTuning)
            if (onSignalPath != null) {
                UtilityIconButton(SitaraIcons.SignalPath, stringResource(R.string.player_signal_path), state.pureBypass || state.equaliser.enabled, onSignalPath, Modifier.testTag("signal-path-button"))
            } else if (onQueue != null) {
                UtilityIconButton(SitaraIcons.Queue, stringResource(R.string.player_open_queue), false, onQueue)
            }
            if (onSleepTimer != null) SleepTimerButton(state.sleepTimer, onSleepTimer)
            Box(contentAlignment = Alignment.Center) {
                UtilityIconButton(SitaraIcons.Repeat, stringResource(R.string.player_repeat), state.repeatMode != RepeatMode.OFF, actions::cycleRepeat, Modifier.semantics { stateDescription = repeatState })
                if (state.repeatMode == RepeatMode.ONE) Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clearAndSetSemantics {})
            }
        }
    }
}

@Composable
private fun UtilityIconButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) =
    IconButton(onClick, modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(0.88f)) {
        Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else SitaraColors.StageSecondary, modifier = Modifier.size(20.dp))
    }

@Composable
internal fun transparentSliderColors() = SliderDefaults.colors(
    thumbColor = Color.Transparent, activeTrackColor = Color.Transparent, inactiveTrackColor = Color.Transparent,
    activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
    disabledThumbColor = Color.Transparent, disabledActiveTrackColor = Color.Transparent, disabledInactiveTrackColor = Color.Transparent,
)

@Composable
private fun Scrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null, compact: Boolean = false) {
    var dragging by remember(state.track?.id) { mutableStateOf(false) }
    var dragValue by remember(state.track?.id) { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(0)
    val value = when {
        dragging -> dragValue
        duration > 0 -> (state.positionMs.toFloat() / duration).coerceIn(0f, 1f)
        else -> 0f
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val seekable = duration > 0 && !state.failed
    val seekLabel = stringResource(R.string.player_seek)
    val reduced = LocalReducedMotion.current
    val accent = MaterialTheme.colorScheme.primary
    val thickness by animateDpAsState(if (dragging) 10.dp else 5.dp, SitaraMotion.orReduced(reduced, spring(0.62f, 420f)), label = "scrubber thickness")
    val height = if (compact) 30.dp else 32.dp
    Box(Modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 6.dp.toPx()
            val start = if (rtl) size.width - inset else inset
            val end = if (rtl) inset else size.width - inset
            val center = size.height / 2f
            val thumb = start + (end - start) * value
            val trackPx = thickness.toPx()
            drawLine(Color.White.copy(0.22f), Offset(start, center), Offset(end, center), trackPx, StrokeCap.Round)
            if (value > 0f) {
                val fillColors = if (dragging) listOf(Color.White.copy(0.90f), Color.White) else listOf(Color.White.copy(0.84f), Color.White.copy(0.96f))
                drawLine(Brush.horizontalGradient(fillColors, minOf(start, thumb), maxOf(start, thumb).coerceAtLeast(minOf(start, thumb) + 1f)), Offset(start, center), Offset(thumb, center), trackPx, StrokeCap.Round)
            }
            if (seekable && dragging) {
                val halo = trackPx * 1.9f
                drawCircle(Brush.radialGradient(listOf(accent.copy(0.45f), Color.White.copy(0.18f), Color.Transparent), Offset(thumb, center), halo), halo, Offset(thumb, center))
                drawCircle(Color.White, trackPx * 0.68f, Offset(thumb, center))
            }
        }
        Slider(
            value, { dragging = true; dragValue = it }, Modifier.fillMaxWidth().height(height).semantics { contentDescription = seekLabel }, enabled = seekable,
            onValueChangeFinished = { if (dragging && duration > 0) actions.seekTo((dragValue * duration).toLong()); dragging = false }, colors = transparentSliderColors(),
        )
    }
    ScrubberTimes(state, value, duration, onSignalPath)
}

@Composable
internal fun ScrubberTimes(state: PlayerUiState, value: Float, duration: Long, onSignalPath: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val elapsedMs = (value * duration).toLong()
    val remainingMs = (duration - elapsedMs).coerceAtLeast(0L)
    val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
    Text(formatDuration(elapsedMs), color = SitaraColors.StageSecondary, style = timeStyle)
    val format = state.stream
    val codec = format?.codec
    val blend = state.blend
    val path = state.signalPath
    Box(Modifier.weight(1f).padding(horizontal = 8.dp), contentAlignment = Alignment.Center) {
        when {
            blend != null -> MixTransitionPill(blend)
            path != null || (format != null && codec != null && format.bitrateKbps > 0) -> {
                val hasStream = format != null && codec != null && format.bitrateKbps > 0
                val label = when {
                    hasStream -> stringResource(R.string.player_stream_format, codec, format.bitrateKbps)
                    path != null -> "${path.compactBadge} · ${formatSampleRate(path.sampleRateHz)}"
                    else -> ""
                }
                val description = when {
                    hasStream -> stringResource(R.string.player_streaming_description, codec, format.bitrateKbps)
                    onSignalPath != null -> stringResource(R.string.player_signal_path_pill_description, label)
                    else -> label
                }
                SignalPathGlassPill(
                    label, if (hasStream) path?.compactBadge else null,
                    if (path != null) verdictColor(path.verdict) else MaterialTheme.colorScheme.primary,
                    path?.verdict == BitExactVerdict.PURE_PASSTHROUGH || state.pureBypass, description, onSignalPath,
                )
            }
            else -> Spacer(Modifier.height(1.dp))
        }
    }
    Text(if (duration > 0) "−${formatDuration(remainingMs)}" else formatDuration(duration), color = SitaraColors.StageSecondary, style = timeStyle)
}

@Composable
private fun SignalPathGlassPill(label: String, badge: String?, dotColor: Color, highlighted: Boolean, description: String, onClick: (() -> Unit)?) {
    val rim = Brush.verticalGradient(0f to Color.White.copy(if (highlighted) 0.36f else 0.24f), 1f to Color.White.copy(0.10f))
    val fill = if (highlighted) dotColor.copy(0.18f) else Color.White.copy(0.10f)
    val outer = if (onClick != null) {
        Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.94f).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description }.testTag("signal-path-pill")
    } else {
        Modifier.semantics { contentDescription = description }
    }
    Box(outer, contentAlignment = Alignment.Center) {
        Row(Modifier.clip(CircleShape).background(fill).border(0.75.dp, rim, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(dotColor))
            Text(label, color = Color.White.copy(0.92f), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (badge != null) {
                Box(Modifier.clip(CircleShape).background(dotColor.copy(0.22f)).padding(horizontal = 5.dp, vertical = 1.dp)) {
                    Text(badge, color = Color.White.copy(0.94f), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun MixTransitionPill(blend: AutomixBlend) {
    val reduced = LocalReducedMotion.current
    val accent = MaterialTheme.colorScheme.primary
    val pulseAlpha = if (reduced) {
        1f
    } else {
        rememberInfiniteTransition(label = "mix pulse").animateFloat(
            0.45f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), androidx.compose.animation.core.RepeatMode.Reverse), label = "mix dot alpha",
        ).value
    }
    val blendDesc = stringResource(R.string.player_automix_description, blend.fromBpm, blend.toBpm, blend.bars)
    val rim = Brush.verticalGradient(0f to accent.copy(0.48f), 1f to Color.White.copy(0.16f))
    Row(
        Modifier.clip(CircleShape).background(accent.copy(0.18f)).border(0.75.dp, rim, CircleShape).padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics { contentDescription = blendDesc; liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent.copy(pulseAlpha)))
        Text(
            stringResource(R.string.player_automix_readout, blend.fromBpm, blend.toBpm, blend.bars),
            color = Color.White.copy(0.94f), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}
