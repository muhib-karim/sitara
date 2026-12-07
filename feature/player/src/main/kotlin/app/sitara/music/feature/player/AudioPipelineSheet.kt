package app.sitara.music.feature.player

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeStatus
import java.util.Locale

private val PureEmerald = Color(0xFF34D399)
private val MixerSky = Color(0xFF60A5FA)
private val LossyAmber = Color(0xFFFBBF24)

/**
 * Live 5-node Photon Audio Signal-Path sheet: transparent end-to-end telemetry from source stream
 * through decoder, PCM pipeline, Sitara Studio DSP, and hardware output sink, with 1-tap Pure Bypass.
 */
@Composable
fun AudioPipelineSheet(
    path: AudioSignalPath,
    onTogglePureBypass: () -> Unit,
    onOpenEqualiser: () -> Unit,
    onDismiss: () -> Unit,
) {
    SitaraSheet(onDismiss) { close ->
        AudioPipelineContent(
            path = path,
            onTogglePureBypass = onTogglePureBypass,
            onOpenEqualiser = { close(onOpenEqualiser) },
        )
    }
}

/** Content of [AudioPipelineSheet], exposed for standalone previews and screenshot tests. */
@Composable
fun AudioPipelineContent(
    path: AudioSignalPath,
    onTogglePureBypass: () -> Unit,
    onOpenEqualiser: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    val photonProgress = if (reduced) {
        -1f
    } else {
        val transition = rememberInfiniteTransition(label = "signal photon")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "photon progress",
        )
        value
    }
    val verdictColor = verdictColor(path.verdict)

    Column(
        modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = SitaraSpacing.Gutter)
            .padding(bottom = 20.dp)
            .testTag("audio-pipeline-sheet"),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(SitaraIcons.SignalPath, contentDescription = null, tint = verdictColor, modifier = Modifier.size(22.dp))
            Text(
                stringResource(R.string.player_signal_path),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            HeadroomPill(path.outputGainDb)
        }

        VerdictBanner(path, verdictColor)

        PureBypassCard(
            enabled = path.pureBypass,
            onToggle = onTogglePureBypass,
        )

        Column(Modifier.fillMaxWidth()) {
            path.nodes.forEachIndexed { index, node ->
                SignalNodeRow(
                    node = node,
                    index = index,
                    total = path.nodes.size,
                    photonProgress = photonProgress,
                    photonColor = verdictColor,
                )
            }
        }

        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PillButton(
                label = stringResource(R.string.player_open_equaliser),
                onClick = onOpenEqualiser,
                modifier = Modifier.fillMaxWidth().tactilePressScale(pressedScale = 0.98f),
            )
        }
    }
}

@Composable
private fun HeadroomPill(gainDb: Float) {
    val label = formatGainDb(gainDb)
    val contentColor = MaterialTheme.colorScheme.onSurface
    Box(
        Modifier
            .clip(CircleShape)
            .background(contentColor.copy(alpha = 0.08f))
            .border(0.75.dp, contentColor.copy(alpha = 0.16f), CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(
            text = stringResource(R.string.player_signal_headroom, label),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerdictBanner(path: AudioSignalPath, accent: Color) {
    val verdictTitle = stringResource(
        when (path.verdict) {
            BitExactVerdict.PURE_PASSTHROUGH -> R.string.player_verdict_pure
            BitExactVerdict.DSP_ACTIVE -> R.string.player_verdict_dsp
            BitExactVerdict.OS_RESAMPLED -> R.string.player_verdict_os_mixer
            BitExactVerdict.LOSSY_TRANSPORT -> R.string.player_verdict_bluetooth
        },
    )
    val rateLabel = formatSampleRate(path.sampleRateHz)
    val channelLabel = when (path.channelCount) {
        1 -> stringResource(R.string.player_channels_mono)
        2 -> stringResource(R.string.player_channels_stereo)
        else -> stringResource(R.string.player_channels_multi, path.channelCount)
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = 0.10f))
            .border(0.75.dp, accent.copy(alpha = 0.34f), RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
            Text(
                verdictTitle,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = accent,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "$rateLabel · ${path.bitDepthLabel} · $channelLabel",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            text = path.verdictReason,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PureBypassCard(enabled: Boolean, onToggle: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val rimColor = if (enabled) PureEmerald.copy(alpha = 0.45f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val cardTint = if (enabled) PureEmerald.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceContainerHigh
    GlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .tactilePressScale(pressedScale = 0.98f)
            .border(0.75.dp, rimColor, shape)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = { onToggle() })
            .testTag("pure-bypass-toggle"),
        shape = shape,
        tint = cardTint,
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.player_pure_bypass_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    stringResource(if (enabled) R.string.player_pure_bypass_on else R.string.player_pure_bypass_off),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (enabled) PureEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = PureEmerald,
                    checkedThumbColor = Color.Black,
                ),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignalNodeRow(
    node: SignalNode,
    index: Int,
    total: Int,
    photonProgress: Float,
    photonColor: Color,
) {
    val statusColor = nodeStatusColor(node.status)
    val lineColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    val statusLabel = stringResource(
        when (node.status) {
            SignalNodeStatus.PURE -> R.string.player_node_status_pure
            SignalNodeStatus.ENHANCED -> R.string.player_node_status_enhanced
            SignalNodeStatus.PROCESSED -> R.string.player_node_status_processed
            SignalNodeStatus.BYPASSED -> R.string.player_node_status_bypassed
        },
    )
    Box(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                val cx = 16.dp.toPx()
                val cy = 22.dp.toPx().coerceAtMost(size.height / 2f)
                val strokePx = 2.dp.toPx()
                val ringRadius = 7.dp.toPx()
                if (index > 0) {
                    drawLine(lineColor, Offset(cx, 0f), Offset(cx, (cy - ringRadius - 2.dp.toPx()).coerceAtLeast(0f)), strokePx, StrokeCap.Round)
                }
                if (index < total - 1) {
                    drawLine(lineColor, Offset(cx, (cy + ringRadius + 2.dp.toPx()).coerceAtMost(size.height)), Offset(cx, size.height), strokePx, StrokeCap.Round)
                }
                // Travelling photon gliding down the vertical bus across all 5 stages.
                if (photonProgress >= 0f && total > 0) {
                    val localT = photonProgress * total - index
                    if (localT in 0f..1f) {
                        val py = size.height * localT
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(photonColor.copy(alpha = 0.85f), photonColor.copy(alpha = 0f)),
                                center = Offset(cx, py),
                                radius = 10.dp.toPx(),
                            ),
                            radius = 10.dp.toPx(),
                            center = Offset(cx, py),
                        )
                        drawCircle(Color.White, radius = 2.6.dp.toPx(), center = Offset(cx, py))
                    }
                }
                drawCircle(statusColor.copy(alpha = 0.18f), radius = ringRadius + 4.dp.toPx(), center = Offset(cx, cy))
                drawCircle(statusColor, radius = ringRadius, center = Offset(cx, cy), style = Stroke(width = 1.75.dp.toPx()))
                drawCircle(statusColor, radius = 3.dp.toPx(), center = Offset(cx, cy))
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 38.dp, top = 8.dp, bottom = if (index < total - 1) 12.dp else 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = node.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(statusColor.copy(alpha = 0.14f))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = statusLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = statusColor,
                        maxLines = 1,
                    )
                }
            }
            Text(
                text = node.detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (node.activeBadges.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(top = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    node.activeBadges.forEach { badge ->
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(statusColor.copy(alpha = 0.12f))
                                .border(0.75.dp, statusColor.copy(alpha = 0.30f), CircleShape)
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun verdictColor(verdict: BitExactVerdict): Color = when (verdict) {
    BitExactVerdict.PURE_PASSTHROUGH -> PureEmerald
    BitExactVerdict.DSP_ACTIVE -> MaterialTheme.colorScheme.primary
    BitExactVerdict.OS_RESAMPLED -> MixerSky
    BitExactVerdict.LOSSY_TRANSPORT -> LossyAmber
}

@Composable
private fun nodeStatusColor(status: SignalNodeStatus): Color = when (status) {
    SignalNodeStatus.PURE -> PureEmerald
    SignalNodeStatus.ENHANCED -> MaterialTheme.colorScheme.primary
    SignalNodeStatus.PROCESSED -> MixerSky
    SignalNodeStatus.BYPASSED -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
}

internal fun formatSampleRate(hz: Int): String = if (hz % 1_000 == 0) {
    "${hz / 1_000} kHz"
} else {
    String.format(Locale.US, "%.1f kHz", hz / 1_000.0)
}

private fun formatGainDb(gainDb: Float): String {
    val safe = if (gainDb > -0.05f && gainDb < 0.05f) 0f else gainDb
    return if (safe >= 0f) {
        String.format(Locale.US, "+%.1f dB", safe)
    } else {
        String.format(Locale.US, "−%.1f dB", -safe)
    }
}
