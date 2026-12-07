package app.sitara.music.feature.player

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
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
import app.sitara.music.core.model.RepeatMode

@Composable
internal fun PlayerControls(
    state: PlayerUiState,
    actions: PlayerActions,
    modifier: Modifier = Modifier,
    onTuning: (() -> Unit)? = null,
    onSleepTimer: (() -> Unit)? = null,
    onQueue: (() -> Unit)? = null,
) {
    Column(modifier) {
        // The scrubber stays where it is on a failed song, still, so the screen keeps its shape and its times.
        if (state.waveformScrubber) WaveformScrubber(state, actions) else Scrubber(state, actions)
        if (state.failed) PlaybackFailed(actions)

        // Apple Music / BitChord signature: three spacious, borderless pure-white transport glyphs.
        val (mainIcon, mainLabelRes) = when {
            state.failed -> SitaraIcons.Retry to R.string.player_try_again
            state.isPlaying -> SitaraIcons.Pause to R.string.player_pause
            else -> SitaraIcons.Play to R.string.player_play
        }
        val mainLabel = stringResource(mainLabelRes)
        Row(
            Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = actions::previous, modifier = Modifier.size(56.dp)) {
                Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(32.dp))
            }
            Box(
                Modifier.size(72.dp).clip(CircleShape).clickable(role = Role.Button, onClick = actions::togglePlay)
                    .semantics { contentDescription = mainLabel },
                contentAlignment = Alignment.Center,
            ) {
                Icon(mainIcon, null, tint = Color.White, modifier = Modifier.size(44.dp))
            }
            IconButton(onClick = actions::next, modifier = Modifier.size(56.dp)) {
                Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }

        // Whisper-quiet borderless bottom utility bar: Shuffle, Speed, Queue, Sleep Timer, Repeat.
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
                modifier = Modifier.size(SitaraSpacing.TouchTarget).semantics { stateDescription = shuffleState },
            ) {
                Icon(
                    SitaraIcons.Shuffle,
                    contentDescription = stringResource(R.string.player_shuffle),
                    tint = if (state.shuffled) MaterialTheme.colorScheme.primary else SitaraColors.StageSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            if (onTuning != null) TuningButton(state.tuning, onTuning)
            if (onQueue != null) {
                IconButton(onClick = onQueue, modifier = Modifier.size(SitaraSpacing.TouchTarget)) {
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
                    modifier = Modifier.size(SitaraSpacing.TouchTarget).semantics { stateDescription = repeatState },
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
private fun Scrubber(state: PlayerUiState, actions: PlayerActions) {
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
    // Sleek Apple Music Liquid Glass capsule bar: 5 dp translucent track expanding to 9 dp luminous white on drag.
    val thickness by animateDpAsState(if (dragging) 9.dp else 5.dp, SitaraMotion.orReduced(LocalReducedMotion.current, SitaraMotion.smooth()), label = "scrubber thickness")
    Box(Modifier.fillMaxWidth().height(40.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val inset = 6.dp.toPx()
            val start = if (rtl) size.width - inset else inset
            val end = if (rtl) inset else size.width - inset
            val center = size.height / 2f
            val thumb = start + (end - start) * value
            drawLine(Color.White.copy(alpha = 0.22f), Offset(start, center), Offset(end, center), thickness.toPx(), StrokeCap.Round)
            if (value > 0f) {
                drawLine(Color.White.copy(alpha = if (dragging) 1f else 0.92f), Offset(start, center), Offset(thumb, center), thickness.toPx(), StrokeCap.Round)
            }
            if (seekable && dragging) {
                drawCircle(Color.White.copy(alpha = 0.28f), thickness.toPx() * 1.45f, Offset(thumb, center))
                drawCircle(Color.White, thickness.toPx() * 0.72f, Offset(thumb, center))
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
            modifier = Modifier.fillMaxWidth().height(40.dp).semantics { contentDescription = seekLabel },
        )
    }
    ScrubberTimes(state, value, duration)
}

@Composable
internal fun ScrubberTimes(state: PlayerUiState, value: Float, duration: Long) {
    Row(Modifier.fillMaxWidth()) {
        val elapsedMs = (value * duration).toLong()
        val remainingMs = (duration - elapsedMs).coerceAtLeast(0L)
        val timeStyle = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
        Text(formatDuration(elapsedMs), color = SitaraColors.StageSecondary, style = timeStyle)
        // What the song streams in, between the times; absent while unknown (before its stream is looked up, or played from a download).
        val format = state.stream
        val codec = format?.codec
        val blend = state.blend
        if (blend != null) {
            // During an automix blend the readout says what is being matched.
            val blendDescription = stringResource(R.string.player_automix_description, blend.fromBpm, blend.toBpm, blend.bars)
            Text(
                stringResource(R.string.player_automix_readout, blend.fromBpm, blend.toBpm, blend.bars), color = SitaraColors.StageSecondary,
                style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics {
                    contentDescription = blendDescription
                    liveRegion = LiveRegionMode.Polite
                },
            )
        } else if (format != null && codec != null && format.bitrateKbps > 0) {
            // The same condition as StreamFormat.label: a codec and a known bitrate.
            val streamDescription = stringResource(R.string.player_streaming_description, codec, format.bitrateKbps)
            Text(
                stringResource(R.string.player_stream_format, codec, format.bitrateKbps), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics { contentDescription = streamDescription },
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        Text(if (duration > 0) "−${formatDuration(remainingMs)}" else formatDuration(duration), color = SitaraColors.StageSecondary, style = timeStyle)
    }
}
