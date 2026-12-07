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
) {
    Column(modifier) {
        // The scrubber stays where it is on a failed song, still, so the screen keeps its shape and its times.
        if (state.waveformScrubber) {
            WaveformScrubber(state, actions, onSignalPath = if (compact) null else onSignalPath)
        } else {
            Scrubber(state, actions, onSignalPath = if (compact) null else onSignalPath, compact = compact)
        }
        if (state.failed) PlaybackFailed(actions)

        // Apple Music / BitChord signature: three spacious, borderless pure-white transport glyphs with tactile squash.
        val (mainIcon, mainLabelRes) = when {
            state.failed -> SitaraIcons.Retry to R.string.player_try_again
            state.isPlaying -> SitaraIcons.Pause to R.string.player_pause
            else -> SitaraIcons.Play to R.string.player_play
        }
        val mainLabel = stringResource(mainLabelRes)
        Row(
            Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 8.dp, bottom = if (compact) 2.dp else 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = actions::previous,
                modifier = Modifier.size(if (compact) 48.dp else 56.dp).tactilePressScale(pressedScale = 0.86f),
            ) {
                Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(if (compact) 28.dp else 32.dp))
            }
            Box(
                Modifier
                    .size(if (compact) 56.dp else 72.dp)
                    .tactilePressScale(pressedScale = 0.86f)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = actions::togglePlay)
                    .semantics { contentDescription = mainLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(mainIcon, null, tint = Color.White, modifier = Modifier.size(if (compact) 36.dp else 44.dp))
            }
            IconButton(
                onClick = actions::next,
                modifier = Modifier.size(if (compact) 48.dp else 56.dp).tactilePressScale(pressedScale = 0.86f),
            ) {
                Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(if (compact) 28.dp else 32.dp))
            }
        }

        if (!compact) {
            // Whisper-quiet borderless bottom utility bar: Shuffle, Speed, Signal Path, Sleep Timer, Repeat.
            val shuffleState = stringResource(if (state.shuffled) R.string.player_state_on else R.string.player_state_off)
            val repeatState = stringResource(
                when (state.repeatMode) {
                    RepeatMode.OFF -> R.string.player_repeat_off
                    RepeatMode.ALL -> R.string.player_repeat_all
                    RepeatMode.ONE -> R.string.player_repeat_one
                },
            )
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = actions::toggleShuffle,
                    modifier = Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(pressedScale = 0.88f).semantics { stateDescription = shuffleState },
                ) {
                    Icon(
                        SitaraIcons.Shuffle,
                        contentDescription = stringResource(R.string.player_shuffle),
                        tint = if (state.shuffled) MaterialTheme.colorScheme.primary else SitaraColors.StageSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                if (onTuning != null) TuningButton(state.tuning, onTuning)
                if (onSignalPath != null) {
                    val signalActive = state.pureBypass || state.equaliser.enabled
                    IconButton(
                        onClick = onSignalPath,
                        modifier = Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(pressedScale = 0.88f).testTag("signal-path-button"),
                    ) {
                        Icon(
                            SitaraIcons.SignalPath,
                            contentDescription = stringResource(R.string.player_signal_path),
                            tint = if (signalActive) MaterialTheme.colorScheme.primary else SitaraColors.StageSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                } else if (onQueue != null) {
                    IconButton(onClick = onQueue, modifier = Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(pressedScale = 0.88f)) {
                        Icon(
                            SitaraIcons.Queue,
                            contentDescription = stringResource(R.string.player_open_queue),
                            tint = SitaraColors.StageSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (onSleepTimer != null) SleepTimerButton(state.sleepTimer, onSleepTimer)
                Box(contentAlignment = Alignment.Center) {
                    IconButton(
                        onClick = actions::cycleRepeat,
                        modifier = Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(pressedScale = 0.88f).semantics { stateDescription = repeatState },
                    ) {
                        Icon(
                            SitaraIcons.Repeat,
                            contentDescription = stringResource(R.string.player_repeat),
                            tint = if (state.repeatMode == RepeatMode.OFF) SitaraColors.StageSecondary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    // The button already says "Repeat, one"; the figure is for the eye.
                    if (state.repeatMode == RepeatMode.ONE) Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clearAndSetSemantics {})
                }
            }
        }
    }
}

/** One row under the still scrubber, as tall as its buttons; on the Playing page the cover gives up the room, so the transport row stays put. */
@Composable
private fun PlaybackFailed(actions: PlayerActions) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.player_playback_failed), color = SitaraColors.StageContent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        PillButton(stringResource(R.string.player_try_again), actions::retryPlayback)
        PillButton(stringResource(R.string.player_skip), actions::next, primary = false)
    }
}

@Composable
private fun Scrubber(
    state: PlayerUiState,
    actions: PlayerActions,
    onSignalPath: (() -> Unit)? = null,
    compact: Boolean = false,
) {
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
    // Thumb-less Liquid Glass capsule scrubber: 5 dp translucent track springing to 10 dp luminous bar on drag.
    val thickness by animateDpAsState(
        targetValue = if (dragging) 10.dp else 5.dp,
        animationSpec = SitaraMotion.orReduced(reduced, spring(dampingRatio = 0.62f, stiffness = 420f)),
        label = "scrubber thickness",
    )
    val height = if (compact) 30.dp else 32.dp
    Box(Modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 6.dp.toPx()
            val start = if (rtl) size.width - inset else inset
            val end = if (rtl) inset else size.width - inset
            val center = size.height / 2f
            val thumb = start + (end - start) * value
            val trackPx = thickness.toPx()
            drawLine(Color.White.copy(alpha = 0.22f), Offset(start, center), Offset(end, center), trackPx, StrokeCap.Round)
            if (value > 0f) {
                val fillBrush = Brush.horizontalGradient(
                    colors = if (dragging) listOf(Color.White.copy(alpha = 0.90f), Color.White) else listOf(Color.White.copy(alpha = 0.84f), Color.White.copy(alpha = 0.96f)),
                    startX = minOf(start, thumb),
                    endX = maxOf(start, thumb).coerceAtLeast(minOf(start, thumb) + 1f),
                )
                drawLine(fillBrush, Offset(start, center), Offset(thumb, center), trackPx, StrokeCap.Round)
            }
            if (seekable && dragging) {
                val haloRadius = trackPx * 1.9f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accent.copy(alpha = 0.45f), Color.White.copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(thumb, center),
                        radius = haloRadius,
                    ),
                    radius = haloRadius,
                    center = Offset(thumb, center),
                )
                drawCircle(Color.White, trackPx * 0.68f, Offset(thumb, center))
            }
        }
        // Use the stable overload for touch, keyboard, RTL and accessibility behavior.
        // Transparent colours keep the semantics visible to TalkBack (layer alpha=0 would not).
        Slider(
            value = value,
            onValueChange = { dragging = true; dragValue = it },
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
            modifier = Modifier.fillMaxWidth().height(height).semantics { contentDescription = seekLabel },
        )
    }
    ScrubberTimes(state, value, duration, onSignalPath = onSignalPath)
}

@Composable
internal fun ScrubberTimes(
    state: PlayerUiState,
    value: Float,
    duration: Long,
    onSignalPath: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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
                    val badge = if (hasStream) path?.compactBadge else null
                    val dotColor = if (path != null) verdictColor(path.verdict) else MaterialTheme.colorScheme.primary
                    val isPure = path?.verdict == BitExactVerdict.PURE_PASSTHROUGH || state.pureBypass
                    val description = when {
                        hasStream -> stringResource(R.string.player_streaming_description, codec, format.bitrateKbps)
                        onSignalPath != null -> stringResource(R.string.player_signal_path_pill_description, label)
                        else -> label
                    }
                    SignalPathGlassPill(
                        label = label,
                        badge = badge,
                        dotColor = dotColor,
                        highlighted = isPure,
                        description = description,
                        onClick = onSignalPath,
                    )
                }
                else -> Spacer(Modifier.height(1.dp))
            }
        }

        Text(if (duration > 0) "−${formatDuration(remainingMs)}" else formatDuration(duration), color = SitaraColors.StageSecondary, style = timeStyle)
    }
}

@Composable
private fun SignalPathGlassPill(
    label: String,
    badge: String?,
    dotColor: Color,
    highlighted: Boolean,
    description: String,
    onClick: (() -> Unit)?,
) {
    val rim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (highlighted) 0.36f else 0.24f),
        1f to Color.White.copy(alpha = 0.10f),
    )
    val fill = if (highlighted) dotColor.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.10f)
    val outerModifier = if (onClick != null) {
        Modifier
            .defaultMinSize(minWidth = SitaraSpacing.TouchTarget, minHeight = SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 0.94f)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description }
            .testTag("signal-path-pill")
    } else {
        Modifier.semantics { contentDescription = description }
    }
    Box(outerModifier, contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(fill)
                .border(0.75.dp, rim, CircleShape)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(dotColor))
            Text(
                text = label,
                color = Color.White.copy(alpha = 0.92f),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (badge != null) {
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(dotColor.copy(alpha = 0.22f))
                        .padding(horizontal = 5.dp, vertical = 1.dp),
                ) {
                    Text(
                        text = badge,
                        color = Color.White.copy(alpha = 0.94f),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                    )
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
        val transition = rememberInfiniteTransition(label = "mix pulse")
        val value by transition.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 700, easing = LinearEasing),
                repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
            ),
            label = "mix dot alpha",
        )
        value
    }
    val blendDescription = stringResource(R.string.player_automix_description, blend.fromBpm, blend.toBpm, blend.bars)
    val rim = Brush.verticalGradient(0f to accent.copy(alpha = 0.48f), 1f to Color.White.copy(alpha = 0.16f))
    Row(
        Modifier
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.18f))
            .border(0.75.dp, rim, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .semantics {
                contentDescription = blendDescription
                liveRegion = LiveRegionMode.Polite
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(accent.copy(alpha = pulseAlpha)))
        Text(
            stringResource(R.string.player_automix_readout, blend.fromBpm, blend.toBpm, blend.bars),
            color = Color.White.copy(alpha = 0.94f),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
