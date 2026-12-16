package app.sitara.music.feature.player

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.ReorderState
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraSwitch
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

internal const val WAVEFORM_BARS = 48
private const val TWO_PI = (2.0 * PI).toFloat()

@Suppress("DEPRECATION") internal fun systemBarFlags(flags: Int, darkIcons: Boolean): Int =
    (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).let { m -> if (darkIcons) flags or m else flags and m.inv() }

@Suppress("DEPRECATION") @Composable internal fun PlayerSystemBars(expanded: Boolean) {
    val view = LocalView.current; val dark = !expanded && MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(view, dark) {
        val decor = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window?.decorView
        val orig = decor?.systemUiVisibility ?: 0; if (!view.isInEditMode && decor != null) decor.systemUiVisibility = systemBarFlags(orig, dark)
        onDispose { if (!view.isInEditMode && decor != null) (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).let { m -> decor.systemUiVisibility = (decor.systemUiVisibility and m.inv()) or (orig and m) } }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable fun PlayerSheet(
    state: PlayerUiState, actions: PlayerActions, bottomReserved: Dp, modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false, expandRequests: Flow<Unit> = emptyFlow(), collapseRequests: Flow<Unit> = emptyFlow(),
    initialPage: Int = 0, haze: HazeState? = null, folded: Boolean = false, wide: Boolean = false,
    navigation: @Composable (accent: Color, folded: Boolean) -> Unit = { _, _ -> }, onDockHeightChanged: (Dp) -> Unit = {},
    onArtist: (artistId: String) -> Unit = {}, onAddToPlaylist: (Track) -> Unit = {}, onSaveQueue: (List<Track>) -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }; val reduced = LocalReducedMotion.current
    val currentActions by rememberUpdatedState(actions); val density = LocalDensity.current; val track = state.track; val open = expanded && track != null; PlayerSystemBars(open)
    var backProgress by remember { mutableFloatStateOf(0f) }; val backScope = rememberCoroutineScope(); var returning by remember { mutableStateOf<Job?>(null) }
    PredictiveBackHandler(enabled = open) { events -> returning?.cancel(); try { events.collect { backProgress = it.progress }; expanded = false } catch (e: CancellationException) { if (reduced) backProgress = 0f else returning = backScope.launch { Animatable(backProgress).animateTo(0f, SitaraMotion.smooth()) { backProgress = value } }; throw e } }
    LaunchedEffect(open) { if (open) backProgress = 0f }; LaunchedEffect(expandRequests) { expandRequests.collect { expanded = true } }; LaunchedEffect(collapseRequests) { collapseRequests.collect { expanded = false } }
    SharedTransitionLayout(modifier.fillMaxSize()) {
        AnimatedContent(open, transitionSpec = { (if (reduced) snap<Float>() else SitaraMotion.fade<Float>()).let { fadeIn(it) togetherWith fadeOut(it) } }, label = "playerExpand") { full ->
            val coverMod = track?.let { Modifier.sharedElement(rememberSharedContentState("cover-${it.id}"), this, boundsTransform = { _, _ -> SitaraMotion.orReduced(reduced, SitaraMotion.smooth()) }) } ?: Modifier
            if (full && track != null) {
                FullPlayer(state, actions, { expanded = false }, initialPage, coverMod, { expanded = false; onArtist(it) }, { onAddToPlaylist(track) }, onSaveQueue, Modifier.graphicsLayer { val p = backProgress; if (reduced) alpha = 1f - 0.4f * p else { scaleX = 1f - 0.1f * p; scaleY = 1f - 0.1f * p; translationY = 96.dp.toPx() * p; shape = RoundedCornerShape((SitaraRadius.Artwork.toPx() * p).coerceAtLeast(0f)); clip = p > 0f } }.testTag("full-player"))
            } else {
                Box(Modifier.fillMaxSize()) {
                    val wash = LocalArtworkWash.current; val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
                    val accent = if (track != null && wash) animateArtworkColor(rememberArtworkTheme(track.artwork, dark).accent, "dock accent") else c.primary
                    fun tint(dw: Float, lw: Float, da: Float): Color = (if (dark) SitaraColors.ObsidianSurface else SitaraColors.AlabasterElevated).let { b -> if (track != null && wash) accent.copy(if (dark) dw else lw).compositeOver(b) else b }.let { t -> if (dark) t.copy(da) else t }
                    val navBottomPadding = (bottomReserved - SitaraSpacing.DockBottom).coerceAtLeast(0.dp)
                    val dockTint = tint(0.03f, 0.02f, 0.98f); val navTint = tint(0.03f, 0.02f, 0.97f)
                    val liftPx = remember(track?.id) { Animatable(0f) }; val maxLiftPx = with(density) { 28.dp.toPx() }; val scope = rememberCoroutineScope()
                    val resetLift = { scope.launch { if (reduced) liftPx.snapTo(0f) else liftPx.animateTo(0f, SitaraMotion.smooth()) } }
                    val dockMeasure = Modifier.testTag("playback-dock").onSizeChanged { onDockHeightChanged(with(density) { it.height.toDp() }) }
                    val liftLayer = Modifier.graphicsLayer { val l = liftPx.value; translationY = l; val s = 1f + 0.015f * (-l / maxLiftPx.coerceAtLeast(1f)).coerceIn(0f, 1f); scaleX = s; scaleY = s }
                    val mini: @Composable (Modifier) -> Unit = { p -> if (track != null) MiniPlayer(state, actions, coverMod, if (wide) false else folded, p.tactilePressScale(1.015f).pointerInput(track.id) { var dx = 0f; var dy = 0f; detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragCancel = { resetLift() }, onDragEnd = { val th = 48.dp.toPx(); when { abs(dx) > th && abs(dx) > abs(dy) -> { resetLift(); if (dx < 0) currentActions.next() else currentActions.previous() }; dy < -th -> { scope.launch { liftPx.snapTo(0f) }; expanded = true }; else -> resetLift() } }) { ch, d -> ch.consume(); dx += d.x; dy += d.y; if (!reduced && dy < 0f && abs(dy) > abs(dx) * 0.5f) { val pull = -dy; scope.launch { liftPx.snapTo(-maxLiftPx * pull / (pull + maxLiftPx * 2f)) } } } }) { expanded = true } }
                    val resize = SitaraMotion.orReduced<IntSize>(reduced, SitaraMotion.smooth())
                    val dockShape = RoundedCornerShape(22.dp)
                    val railHairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
                    when {
                        wide -> {
                            Box(
                                Modifier.align(Alignment.CenterStart).fillMaxHeight().width(84.dp)
                                    .drawBehind {
                                        drawRect(if (dark) SitaraColors.ObsidianSurface.copy(0.96f) else SitaraColors.AlabasterSurface.copy(0.96f))
                                        val x = if (layoutDirection == LayoutDirection.Rtl) 0f else size.width
                                        drawLine(railHairline, Offset(x, 0f), Offset(x, size.height), 0.5.dp.toPx())
                                    }
                                    .statusBarsPadding().navigationBarsPadding()
                                    .testTag("navigation-rail"),
                            ) { navigation(accent, false) }
                            if (track != null) GlassSurface(Modifier.align(Alignment.BottomEnd).padding(end = SitaraSpacing.Gutter, bottom = bottomReserved).widthIn(300.dp, 380.dp).then(liftLayer).animateContentSize(resize), haze = haze, shape = RoundedCornerShape(16.dp), tint = dockTint, elevated = true) { mini(dockMeasure) }
                        }
                        folded && track != null -> {
                            Box(dockMeasure.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).padding(bottom = navBottomPadding)) {
                                GlassSurface(Modifier.fillMaxWidth().graphicsLayer { translationY = liftPx.value }.animateContentSize(resize), haze = haze, shape = dockShape, tint = dockTint, elevated = true) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { navigation(accent, true); mini(Modifier.weight(1f)) }
                                }
                            }
                        }
                        else -> {
                            Box(dockMeasure.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).padding(bottom = navBottomPadding)) {
                                GlassSurface(Modifier.fillMaxWidth().animateContentSize(resize), haze = haze, shape = dockShape, tint = dockTint, elevated = true) {
                                    Column(Modifier.fillMaxWidth()) {
                                        if (track != null) {
                                            Box(Modifier.fillMaxWidth().then(liftLayer)) { mini(Modifier) }
                                            HorizontalDivider(thickness = 0.5.dp, color = railHairline)
                                        }
                                        navigation(accent, false)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun MiniPlayer(state: PlayerUiState, actions: PlayerActions, artworkModifier: Modifier, folded: Boolean, modifier: Modifier, onExpand: () -> Unit) {
    val track = state.track ?: return; val c = MaterialTheme.colorScheme; val ink = c.onSurface; val h = SitaraSpacing.MiniPlayerHeight * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val openPlayer = stringResource(R.string.player_open_player); val next = stringResource(R.string.player_next_track); val prev = stringResource(R.string.player_previous_track)
    Column(modifier.fillMaxWidth().height(h)) {
        Row(Modifier.weight(1f).padding(start = 10.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onExpand).semantics { contentDescription = openPlayer; customActions = listOf(CustomAccessibilityAction(next) { actions.next(); true }, CustomAccessibilityAction(prev) { actions.previous(); true }) }, verticalAlignment = Alignment.CenterVertically) {
                ArtworkImage(track.artwork, artworkModifier.size(if (folded) 36.dp else 40.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) { Text(track.title, color = ink, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis); if (!folded || state.failed) Text(if (state.failed) stringResource(R.string.player_playback_failed) else track.artist, color = c.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            }
            if (state.failed) {
                IconButton(actions::retryPlayback, Modifier.size(48.dp)) { Icon(SitaraIcons.Retry, stringResource(R.string.player_try_again), tint = ink) }
                IconButton(actions::next, Modifier.size(48.dp)) { Icon(SitaraIcons.Next, stringResource(R.string.player_skip_to_next), tint = ink) }
            } else {
                IconButton(actions::togglePlay, Modifier.size(48.dp)) { Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play), tint = ink) }
                if (!folded) IconButton(actions::next, Modifier.size(48.dp)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = ink.copy(0.84f), modifier = Modifier.size(20.dp)) }
            }
        }
        val f = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.5.dp).clip(CircleShape).background(if (c.background.luminance() < 0.5f) Color.White.copy(0.08f) else ink.copy(0.08f))) { Box(Modifier.fillMaxWidth(f).height(1.5.dp).clip(CircleShape).background(c.primary)) }
    }
}

@Composable internal fun PlayerControls(state: PlayerUiState, actions: PlayerActions, modifier: Modifier = Modifier, onTuning: (() -> Unit)? = null, onSleepTimer: (() -> Unit)? = null, onQueue: (() -> Unit)? = null, onSignalPath: (() -> Unit)? = null, compact: Boolean = false) = Column(modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val signal = if (compact) null else onSignalPath; if (state.waveformScrubber) WaveformScrubber(state, actions, signal) else Scrubber(state, actions, signal, compact)
    if (state.failed) Row(Modifier.fillMaxWidth().padding(top = 4.dp).semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.player_playback_failed), color = ink, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.player_try_again), actions::retryPlayback); PillButton(stringResource(R.string.player_skip), actions::next, primary = false) }
    val (mainIcon, mainRes) = when { state.failed -> SitaraIcons.Retry to R.string.player_try_again; state.isPlaying -> SitaraIcons.Pause to R.string.player_pause; else -> SitaraIcons.Play to R.string.player_play }; val mainLabel = stringResource(mainRes)
    Row(Modifier.fillMaxWidth().padding(top = if (compact) 4.dp else 8.dp, bottom = if (compact) 2.dp else 4.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        val sb = if (compact) 48.dp else 56.dp; val si = if (compact) 28.dp else 32.dp
        IconButton(actions::previous, Modifier.size(sb).tactilePressScale(0.86f)) { Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = ink, modifier = Modifier.size(si)) }
        Box(Modifier.size(if (compact) 56.dp else 72.dp).tactilePressScale(0.86f).clip(CircleShape).clickable(role = Role.Button, onClick = actions::togglePlay).semantics { contentDescription = mainLabel }, Alignment.Center) { Icon(mainIcon, null, tint = ink, modifier = Modifier.size(if (compact) 36.dp else 44.dp)) }
        IconButton(actions::next, Modifier.size(sb).tactilePressScale(0.86f)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = ink, modifier = Modifier.size(si)) }
    }
    if (!compact) {
        val shuf = stringResource(if (state.shuffled) R.string.player_state_on else R.string.player_state_off)
        val rep = stringResource(when (state.repeatMode) { RepeatMode.OFF -> R.string.player_repeat_off; RepeatMode.ALL -> R.string.player_repeat_all; RepeatMode.ONE -> R.string.player_repeat_one })
        Row(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            UtilityIconButton(SitaraIcons.Shuffle, stringResource(R.string.player_shuffle), state.shuffled, actions::toggleShuffle, Modifier.semantics { stateDescription = shuf })
            if (onTuning != null) TuningButton(state.tuning, onTuning, activeExtra = state.vocalCut > 0f || state.loopRange != null)
            if (onSignalPath != null) {
                UtilityIconButton(SitaraIcons.SignalPath, stringResource(R.string.player_signal_path), state.pureBypass || state.equaliser.enabled || state.crossfeed != CrossfeedMode.OFF || state.vocalCut > 0f, onSignalPath, Modifier.testTag("signal-path-button"))
            } else if (onQueue != null) {
                UtilityIconButton(SitaraIcons.Queue, stringResource(R.string.player_open_queue), false, onQueue)
            }
            if (onSleepTimer != null) SleepTimerButton(state.sleepTimer, onSleepTimer)
            Box(contentAlignment = Alignment.Center) { UtilityIconButton(SitaraIcons.Repeat, stringResource(R.string.player_repeat), state.repeatMode != RepeatMode.OFF, actions::cycleRepeat, Modifier.semantics { stateDescription = rep }); if (state.repeatMode == RepeatMode.ONE) Text("1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clearAndSetSemantics {}) }
        }
    }
}

@Composable private fun UtilityIconButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) =
    IconButton(onClick, modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(0.88f)) { Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }

@Composable internal fun TuningButton(tuning: PlaybackTuning, onClick: () -> Unit, activeExtra: Boolean = false) {
    val n = stringResource(R.string.player_speed_and_pitch); val d = stringResource(R.string.player_tuning_state, speedLabel(tuning.speed), pitchLabel(tuning.semitones))
    Box(Modifier.size(SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = n; stateDescription = d }, Alignment.Center) { Text(speedLabel(tuning.speed), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = if (tuning.isDefault && !activeExtra) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary, maxLines = 1, modifier = Modifier.clearAndSetSemantics {}) }
}

@Composable internal fun SleepTimerButton(status: SleepTimerStatus, onClick: () -> Unit) = status.describe().let { d -> IconButton(onClick, Modifier.size(SitaraSpacing.TouchTarget).semantics { stateDescription = d }) { Icon(SitaraIcons.Timer, stringResource(R.string.player_sleep_timer), tint = if (status == SleepTimerStatus.Off) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp)) } }
@Composable internal fun SleepTimerStatus.describe() = when (this) { SleepTimerStatus.Off -> stringResource(R.string.player_state_off); SleepTimerStatus.EndOfTrack -> stringResource(R.string.player_sleep_end_of_song); is SleepTimerStatus.Counting -> stringResource(R.string.player_sleep_pauses_in, formatDuration(remainingMs)) }
@Composable internal fun minutesLabel(m: Int) = when { m < 60 -> stringResource(R.string.player_minutes, m); m % 60 == 0 -> stringResource(R.string.player_hours, m / 60); else -> stringResource(R.string.player_hours_minutes, m / 60, m % 60) }
@Composable internal fun transparentSliderColors() = SliderDefaults.colors(Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent, Color.Transparent)
private fun lerpX(a: Float, b: Float, f: Float) = a + (b - a) * f

private fun DrawScope.drawLoopMarkers(loop: LoopRange?, duration: Long, startX: Float, endX: Float, height: Float) {
    if (loop == null || duration <= 0) return
    val aX = lerpX(startX, endX, (loop.startMs.toFloat() / duration).coerceIn(0f, 1f)); val bX = lerpX(startX, endX, (loop.endMs.toFloat() / duration).coerceIn(0f, 1f))
    if (abs(bX - aX) > 2f) drawRect(SitaraColors.DspGold.copy(0.20f), Offset(minOf(aX, bX), 0f), Size(abs(bX - aX), height))
    drawLine(SitaraColors.DspGold, Offset(aX, 2.dp.toPx()), Offset(aX, height - 2.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round); drawLine(SitaraColors.DspGold, Offset(bX, 2.dp.toPx()), Offset(bX, height - 2.dp.toPx()), 1.8.dp.toPx(), StrokeCap.Round)
}

private fun DrawScope.drawSponsorMarkers(segments: List<SponsorSegment>, duration: Long, startX: Float, endX: Float, cy: Float, strokePx: Float) {
    if (segments.isEmpty() || duration <= 0) return
    segments.forEach { seg ->
        if (seg.endMs <= seg.startMs) return@forEach
        val x1 = lerpX(startX, endX, (seg.startMs.toFloat() / duration).coerceIn(0f, 1f))
        val x2 = lerpX(startX, endX, (seg.endMs.toFloat() / duration).coerceIn(0f, 1f))
        val tag = seg.category.name.uppercase()
        val color = when {
            "SPONSOR" in tag -> Color(0xFF4ADE80)
            "INTRO" in tag -> Color(0xFF38BDF8)
            "OUTRO" in tag -> Color(0xFFC084FC)
            else -> SitaraColors.DspGold
        }
        drawLine(color.copy(0.76f), Offset(x1, cy), Offset(x2, cy), (strokePx * 1.15f).coerceAtLeast(3.dp.toPx()), StrokeCap.Round)
    }
}

@Composable private fun Scrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null, compact: Boolean = false) {
    var dragging by remember(state.track?.id) { mutableStateOf(false) }; var dragValue by remember(state.track?.id) { mutableFloatStateOf(0f) }
    val dur = state.durationMs.coerceAtLeast(0); val v = if (dragging) {
        dragValue
    } else if (dur > 0) {
        (state.positionMs.toFloat() / dur).coerceIn(0f, 1f)
    } else {
        0f
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl; val seekable = dur > 0 && !state.failed
    val ink = MaterialTheme.colorScheme.onSurface; val accent = MaterialTheme.colorScheme.primary; val th by animateDpAsState(if (dragging) 10.dp else 5.dp, SitaraMotion.orReduced(LocalReducedMotion.current, spring(0.62f, 420f)), label = "scrubber")
    val h = if (compact) 30.dp else 32.dp; val label = stringResource(R.string.player_seek)
    Box(Modifier.fillMaxWidth().height(h)) {
        Canvas(Modifier.fillMaxSize()) {
            val ins = 6.dp.toPx(); val s = if (rtl) size.width - ins else ins; val e = if (rtl) ins else size.width - ins; val cy = size.height / 2f; val t = lerpX(s, e, v); val px = th.toPx()
            drawLoopMarkers(state.loopRange, dur, s, e, size.height); drawLine(ink.copy(0.20f), Offset(s, cy), Offset(e, cy), px, StrokeCap.Round)
            drawSponsorMarkers(state.sponsorSegments, dur, s, e, cy, px)
            if (v > 0f) drawLine(Brush.horizontalGradient(listOf(ink.copy(0.84f), ink), minOf(s, t), maxOf(s, t).coerceAtLeast(minOf(s, t) + 1f)), Offset(s, cy), Offset(t, cy), px, StrokeCap.Round)
            if (seekable && dragging) { val halo = px * 1.9f; drawCircle(Brush.radialGradient(listOf(accent.copy(0.45f), Color.Transparent), Offset(t, cy), halo), halo, Offset(t, cy)); drawCircle(ink, px * 0.68f, Offset(t, cy)) }
        }
        Slider(v, { dragging = true; dragValue = it }, Modifier.fillMaxWidth().height(h).semantics { contentDescription = label }, enabled = seekable, onValueChangeFinished = { if (dragging && dur > 0) actions.seekTo((dragValue * dur).toLong()); dragging = false }, colors = transparentSliderColors())
    }
    ScrubberTimes(state, v, dur, onSignalPath)
}

@Composable internal fun WaveformScrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null) {
    val tid = state.track?.id; var dragging by remember(tid) { mutableStateOf(false) }; var dragValue by remember(tid) { mutableFloatStateOf(0f) }
    val dur = state.durationMs.coerceAtLeast(0); val v = if (dragging) {
        dragValue
    } else if (dur > 0) {
        (state.positionMs.toFloat() / dur).coerceIn(0f, 1f)
    } else {
        0f
    }
    val bars = remember(tid) { waveformBars(tid) }; val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl; val ink = MaterialTheme.colorScheme.onSurface; val played = MaterialTheme.colorScheme.primary; val head = remember(played, ink) { lerp(played, ink, 0.45f) }
    val seekable = dur > 0 && !state.failed; val label = stringResource(R.string.player_seek); val reduced = LocalReducedMotion.current; val energy = LocalAudioEnergy.current
    val dragScale by animateFloatAsState(if (dragging) 1.24f else 1f, SitaraMotion.orReduced(reduced, SitaraMotion.smooth()), label = "waveScale"); var widthPx by remember { mutableFloatStateOf(1f) }
    Box(Modifier.fillMaxWidth().height(48.dp).onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }.testTag("waveform-scrubber")) {
        Canvas(Modifier.fillMaxSize()) {
            val ins = 10.dp.toPx(); val span = (size.width - ins * 2f).coerceAtLeast(1f); val step = span / (bars.size - 1).coerceAtLeast(1)
            val sw = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx()); val cy = size.height / 2f; val maxH = (size.height * 0.36f).coerceAtLeast(sw)
            val ap = v * bars.lastIndex.coerceAtLeast(1); val ai = ap.roundToInt().coerceIn(0, bars.lastIndex); val boost = if (state.isPlaying && !reduced) energy().coerceIn(0f, 1f) * 0.20f else 0f
            drawLoopMarkers(state.loopRange, dur, if (rtl) size.width - ins else ins, if (rtl) ins else size.width - ins, size.height)
            drawSponsorMarkers(state.sponsorSegments, dur, if (rtl) size.width - ins else ins, if (rtl) ins else size.width - ins, cy, 4.dp.toPx())
            for (i in bars.indices) {
                val f = if (bars.size > 1) i.toFloat() / bars.lastIndex else 0f; val x = if (rtl) size.width - ins - f * span else ins + f * span; val d = abs(i - ap); val p = if (d < 2.6f) 1f + (dragScale - 1f + boost) * (1f - d / 2.6f) else 1f
                val half = (bars[i] * maxH * p).coerceIn(sw * 0.5f, size.height * 0.46f)
                drawLine(when { seekable && i == ai && v > 0f -> head; f <= v && v > 0f -> played; else -> ink.copy(0.22f) }, Offset(x, cy - half), Offset(x, cy + half), if (seekable && i == ai && dragging) sw * 1.18f else sw, StrokeCap.Round)
            }
        }
        if (dragging && dur > 0) {
            val d = LocalDensity.current; val hp = with(d) { 36.dp.toPx() }; val ip = with(d) { 10.dp.toPx() }; val cx = (ip + (widthPx - ip * 2f) * (if (rtl) 1f - v else v) - hp).coerceIn(0f, (widthPx - hp * 2f).coerceAtLeast(0f))
            Box(Modifier.align(Alignment.TopStart).offset { IntOffset(cx.roundToInt(), with(d) { (-34).dp.roundToPx() }) }) { GlassSurface(shape = CircleShape, tint = MaterialTheme.colorScheme.surfaceContainerHighest) { Text(formatDuration((v * dur).toLong()), color = ink, style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) } }
        }
        Slider(v, { dragging = true; dragValue = it }, Modifier.fillMaxWidth().padding(horizontal = 6.dp).height(48.dp).semantics { contentDescription = label }, enabled = seekable, onValueChangeFinished = { if (dragging && dur > 0) actions.seekTo((dragValue * dur).toLong()); dragging = false }, colors = transparentSliderColors())
    }
    ScrubberTimes(state, v, dur, onSignalPath)
}

internal fun waveformBars(trackId: String?, count: Int = WAVEFORM_BARS): FloatArray {
    require(count > 0) { "waveform bar count must be positive: $count" }
    val seed = trackId.orEmpty().ifBlank { "sitara-default" }.fold(-3750763034362895579L) { h, ch -> (h xor ch.code.toLong()) * 1099511628211L }
    fun u(s: Int) = ((seed ushr s) and 0xFFFFL).toFloat() / 65535f
    val (p1, p2, p3, p4) = floatArrayOf(u(0) * TWO_PI, u(16) * TWO_PI, u(32) * TWO_PI, u(48) * TWO_PI); val (f1, f2, f3) = floatArrayOf(2.2f + u(8) * 1.4f, 5.0f + u(24) * 2.4f, 9.5f + u(40) * 3.0f)
    val raw = FloatArray(count) { i -> val t = if (count > 1) i.toFloat() / (count - 1) else 0.5f; (0.58f + 0.42f * sin(t * PI.toFloat())) * (0.72f + 0.28f * sin(t * 1.6f * TWO_PI + p4)) * (0.48f * (0.5f + 0.5f * sin(t * f1 * TWO_PI + p1)) + 0.34f * (0.5f + 0.5f * sin(t * f2 * TWO_PI + p2)) + 0.18f * (0.5f + 0.5f * cos(t * f3 * TWO_PI + p3))) }
    val sm = FloatArray(count) { i -> 0.22f * raw[(i - 1).coerceAtLeast(0)] + 0.56f * raw[i] + 0.22f * raw[(i + 1).coerceAtMost(count - 1)] }
    val min = sm.min(); val range = (sm.max() - min).coerceAtLeast(0.001f); return FloatArray(count) { (0.18f + (sm[it] - min) / range * 0.82f).coerceIn(0.18f, 1.0f) }
}

@Composable internal fun ScrubberTimes(state: PlayerUiState, value: Float, duration: Long, onSignalPath: (() -> Unit)? = null) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    val elapsed = (value * duration).toLong(); val rem = (duration - elapsed).coerceAtLeast(0L); val ts = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"); val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    Text(formatDuration(elapsed), color = mutedInk, style = ts)
    val fmt = state.stream; val codec = fmt?.codec; val blend = state.blend; val path = state.signalPath
    Box(Modifier.weight(1f).padding(horizontal = 8.dp), Alignment.Center) {
        when {
            blend != null -> {
                val red = LocalReducedMotion.current; val pa = if (red) 1f else rememberInfiniteTransition(label = "mix").animateFloat(0.45f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), AnimRepeatMode.Reverse), "mixDot").value
                val desc = stringResource(R.string.player_automix_description, blend.fromBpm, blend.toBpm, blend.bars)
                Row(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(0.18f)).border(0.75.dp, Brush.verticalGradient(0f to MaterialTheme.colorScheme.primary.copy(0.48f), 1f to MaterialTheme.colorScheme.onSurface.copy(0.16f)), CircleShape).padding(horizontal = 10.dp, vertical = 4.dp).semantics { contentDescription = desc; liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(pa)))
                    Text(stringResource(R.string.player_automix_readout, blend.fromBpm, blend.toBpm, blend.bars), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            path != null || (fmt != null && codec != null && fmt.bitrateKbps > 0) -> {
                val hasStream = fmt != null && codec != null && fmt.bitrateKbps > 0
                val primaryText = if (hasStream) stringResource(R.string.player_stream_format, codec, fmt.bitrateKbps) else "${path!!.bitDepthLabel} · ${formatSampleRate(path.sampleRateHz)} · ${if (path.pureBypass || path.verdict == BitExactVerdict.PURE_PASSTHROUGH) stringResource(R.string.player_quality_pure) else path.compactBadge}"
                val suffix = if (hasStream && path != null) " · ${path.compactBadge}" else null
                val desc = if (hasStream) stringResource(R.string.player_streaming_description, codec, fmt.bitrateKbps) else stringResource(R.string.player_signal_path_pill_description, primaryText)
                val dot = if (path != null) verdictColor(path.verdict) else MaterialTheme.colorScheme.primary; val hl = path?.verdict == BitExactVerdict.PURE_PASSTHROUGH || state.pureBypass
                val outer = if (onSignalPath != null) Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.94f).clip(CircleShape).clickable(role = Role.Button, onClick = onSignalPath).semantics { contentDescription = desc }.testTag("signal-path-pill") else Modifier.semantics { contentDescription = desc }
                Box(outer, Alignment.Center) {
                    Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.size(4.dp).clip(CircleShape).background(dot)); Text(primaryText, color = mutedInk, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis); if (suffix != null) Text(suffix, color = dot, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1)
                    }
                }
            }
            else -> Spacer(Modifier.height(1.dp))
        }
    }
    Text(if (duration > 0) "−${formatDuration(rem)}" else formatDuration(duration), color = mutedInk, style = ts)
}

@Composable fun AudioPipelineSheet(path: AudioSignalPath, onTogglePureBypass: () -> Unit, onOpenEqualiser: () -> Unit, onDismiss: () -> Unit) =
    SitaraSheet(onDismiss) { close -> AudioPipelineContent(path, onTogglePureBypass, { close(onOpenEqualiser) }) }
@OptIn(ExperimentalLayoutApi::class)
@Composable fun AudioPipelineContent(path: AudioSignalPath, onTogglePureBypass: () -> Unit, onOpenEqualiser: () -> Unit, modifier: Modifier = Modifier) {
    val red = LocalReducedMotion.current; val photon = if (red) -1f else rememberInfiniteTransition(label = "photon").animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), AnimRepeatMode.Restart), "photon").value
    val accent = verdictColor(path.verdict); val c = MaterialTheme.colorScheme
    val vt = stringResource(when (path.verdict) { BitExactVerdict.PURE_PASSTHROUGH -> R.string.player_verdict_pure; BitExactVerdict.DSP_ACTIVE -> R.string.player_verdict_dsp; BitExactVerdict.OS_RESAMPLED -> R.string.player_verdict_os_mixer; BitExactVerdict.LOSSY_TRANSPORT -> R.string.player_verdict_bluetooth })
    val ch = when (path.channelCount) { 1 -> stringResource(R.string.player_channels_mono); 2 -> stringResource(R.string.player_channels_stereo); else -> stringResource(R.string.player_channels_multi, path.channelCount) }
    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 20.dp).testTag("audio-pipeline-sheet"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Icon(SitaraIcons.SignalPath, null, tint = accent, modifier = Modifier.size(22.dp)); Text(stringResource(R.string.player_signal_path), style = MaterialTheme.typography.titleLarge, color = c.onSurface, modifier = Modifier.weight(1f).semantics { heading() }); Text(stringResource(R.string.player_signal_headroom, formatGainDb(path.outputGainDb)), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = accent, maxLines = 1) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(8.dp).clip(CircleShape).background(accent)); Text(vt, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text("${formatSampleRate(path.sampleRateHz)} · ${path.bitDepthLabel} · $ch", style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.onSurfaceVariant, maxLines = 1, softWrap = false) }
            Text(path.verdictReason, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            val meta = listOfNotNull(
                path.outputRoute?.label,
                if (path.bitExactHardware) stringResource(R.string.player_bit_exact_hw) else null,
                path.camelotKey?.let { stringResource(R.string.player_signal_key, it) },
                path.nativeEngine,
            )
            if (meta.isNotEmpty()) {
                FlowRow(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    meta.forEach { label ->
                        Box(Modifier.clip(CircleShape).background(accent.copy(0.14f)).border(0.5.dp, accent.copy(0.28f), CircleShape).padding(horizontal = 9.dp, vertical = 4.dp)) {
                            Text(label, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        SignalHeadroomMeter(path.outputGainDb, accent)
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(path.pureBypass, role = Role.Switch, onValueChange = { onTogglePureBypass() }).padding(vertical = 4.dp).testTag("pure-bypass-toggle"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(stringResource(R.string.player_pure_bypass_title), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(if (path.pureBypass) R.string.player_pure_bypass_on else R.string.player_pure_bypass_off), style = MaterialTheme.typography.bodySmall, color = if (path.pureBypass) SitaraColors.PureEmerald else c.onSurfaceVariant) }
            SitaraSwitch(path.pureBypass)
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.onSurface.copy(0.10f))
        Column(Modifier.fillMaxWidth()) { path.nodes.forEachIndexed { idx, node -> ConduitNode(node, idx, path.nodes.size, photon, accent) } }
        PillButton(stringResource(R.string.player_open_equaliser), onOpenEqualiser, Modifier.fillMaxWidth().padding(top = 4.dp).tactilePressScale(0.98f), accent = true)
    } }

@Composable private fun SignalHeadroomMeter(gainDb: Float, accent: Color) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val level = ((gainDb + 12f) / 18f).coerceIn(0.06f, 1f)
    Column(Modifier.fillMaxWidth().clip(shape).background(c.onSurface.copy(if (dark) 0.06f else 0.04f)).border(0.5.dp, c.onSurface.copy(0.10f), shape).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_signal_lufs_meter), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text(formatGainDb(gainDb), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold), color = accent)
        }
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val cy = size.height / 2f; val zeroX = size.width * (12f / 18f); val fillW = size.width * level
            drawRoundRect(c.onSurface.copy(0.12f), Offset.Zero, size, androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
            drawRoundRect(Brush.horizontalGradient(listOf(SitaraColors.PureEmerald, SitaraColors.DspGold, accent), 0f, fillW.coerceAtLeast(1f)), Offset.Zero, Size(fillW, size.height), androidx.compose.ui.geometry.CornerRadius(size.height / 2f))
            drawLine(c.onSurface.copy(0.45f), Offset(zeroX, 0f), Offset(zeroX, size.height), 1.5.dp.toPx(), StrokeCap.Round)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ConduitNode(node: SignalNode, index: Int, total: Int, photonProgress: Float, photonColor: Color) = MaterialTheme.colorScheme.let { c ->
    val sc = when (node.status) { SignalNodeStatus.PURE -> SitaraColors.PureEmerald; SignalNodeStatus.ENHANCED, SignalNodeStatus.PROCESSED -> SitaraColors.DspGold; SignalNodeStatus.BYPASSED -> c.onSurfaceVariant.copy(0.45f) }
    val sl = stringResource(when (node.status) { SignalNodeStatus.PURE -> R.string.player_node_status_pure; SignalNodeStatus.ENHANCED -> R.string.player_node_status_enhanced; SignalNodeStatus.PROCESSED -> R.string.player_node_status_processed; SignalNodeStatus.BYPASSED -> R.string.player_node_status_bypassed })
    Box(Modifier.fillMaxWidth().drawBehind {
        val cx = 14.dp.toPx(); val cy = 20.dp.toPx().coerceAtMost(size.height / 2f); val r = 6.dp.toPx(); val l = photonColor.copy(0.24f)
        if (index > 0) drawLine(l, Offset(cx, 0f), Offset(cx, (cy - r - 2.dp.toPx()).coerceAtLeast(0f)), 2.dp.toPx(), StrokeCap.Round)
        if (index < total - 1) drawLine(l, Offset(cx, (cy + r + 2.dp.toPx()).coerceAtMost(size.height)), Offset(cx, size.height), 2.dp.toPx(), StrokeCap.Round)
        if (photonProgress >= 0f && total > 0) { val t = photonProgress * total - index; if (t in 0f..1f) { val p = Offset(cx, size.height * t); val g = 10.dp.toPx(); drawCircle(Brush.radialGradient(listOf(photonColor.copy(0.85f), Color.Transparent), p, g), g, p); drawCircle(Color.White, 2.5.dp.toPx(), p) } }
        drawCircle(sc.copy(0.18f), r + 3.dp.toPx(), Offset(cx, cy)); drawCircle(sc, r, Offset(cx, cy), style = Stroke(1.6.dp.toPx())); drawCircle(sc, 2.5.dp.toPx(), Offset(cx, cy))
    }) { Column(Modifier.fillMaxWidth().padding(start = 34.dp, top = 6.dp, bottom = if (index < total - 1) 10.dp else 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(stringResource(R.string.player_signal_step, index + 1, node.title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text(sl, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = sc, maxLines = 1) }
        Text(node.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
        if (node.activeBadges.isNotEmpty()) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                node.activeBadges.forEach { badge ->
                    Box(Modifier.clip(CircleShape).background(sc.copy(0.12f)).border(0.5.dp, sc.copy(0.24f), CircleShape).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(badge, style = MaterialTheme.typography.labelSmall, color = sc, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    } } }

internal fun verdictColor(verdict: BitExactVerdict) = if (verdict == BitExactVerdict.PURE_PASSTHROUGH) SitaraColors.PureEmerald else SitaraColors.DspGold
internal fun formatSampleRate(hz: Int) = if (hz % 1_000 == 0) "${hz / 1_000} kHz" else String.format(Locale.US, "%.1f kHz", hz / 1_000.0)
private fun formatGainDb(gainDb: Float) = (if (gainDb > -0.05f && gainDb < 0.05f) 0f else gainDb).let { s -> if (s >= 0f) String.format(Locale.US, "+%.1f dB", s) else String.format(Locale.US, "−%.1f dB", -s) }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun UpNextPage(state: PlayerUiState, actions: PlayerActions, onNowPlaying: () -> Unit, onSaveQueue: (List<Track>) -> Unit, onTuning: (() -> Unit)? = null, onSleepTimer: (() -> Unit)? = null, onSignalPath: (() -> Unit)? = null) {
    val track = state.track ?: return; val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }; val res = LocalResources.current; val undo = stringResource(R.string.player_undo); val dups = duplicateUpNextCount(state.upNext)
    val ink = MaterialTheme.colorScheme.onSurface; val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    fun showUndo(msg: String, onUndo: () -> Unit) { scope.launch { snackbar.currentSnackbarData?.dismiss(); if (snackbar.showSnackbar(msg, actionLabel = undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onUndo() } }
    val remove = { idx: Int, removed: Track -> actions.removeUpNext(idx); showUndo(res.getString(R.string.player_removed, removed.title), actions::undoRemoveUpNext) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.player_up_next), style = MaterialTheme.typography.headlineMedium, color = ink, modifier = Modifier.weight(1f).semantics { heading() }); PillButton(stringResource(R.string.player_now_playing), onNowPlaying, primary = false) }
        FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (!track.isLocal) when (state.radio) { RadioStatus.READY -> PillButton(stringResource(R.string.player_start_radio), actions::startRadio, primary = false); RadioStatus.LOADING -> Text(stringResource(R.string.player_radio_loading), color = mutedInk, style = MaterialTheme.typography.bodyMedium); RadioStatus.UNAVAILABLE -> Text(stringResource(R.string.player_radio_unavailable), color = mutedInk, style = MaterialTheme.typography.bodyMedium) }
            if (state.upNext.size > 2) PillButton(stringResource(R.string.player_smart_flow), { actions.smartOrderUpNext(); showUndo(res.getString(R.string.player_smart_flow_applied), actions::undoSmartOrderUpNext) }, Modifier.testTag("smart-flow-button"), primary = false)
            if (state.upNext.size > 1) PillButton(stringResource(R.string.player_shuffle_remaining), actions::shuffleUpNext, primary = false)
            if (dups > 0) PillButton(stringResource(R.string.player_remove_duplicates), { actions.dedupeUpNext(); showUndo(res.getQuantityString(R.plurals.player_removed_duplicates, dups, dups), actions::undoDedupeUpNext) }, primary = false)
            if (state.upNext.isNotEmpty()) PillButton(stringResource(R.string.player_save_as_playlist), { onSaveQueue(listOf(track) + state.upNext) }, primary = false)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) { if (state.upNext.isEmpty()) Text(stringResource(R.string.player_queue_end), color = mutedInk, modifier = Modifier.padding(24.dp)) else UpNextList(state.upNext, state.upNextFromRadio, actions, remove, Modifier.fillMaxSize()); SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter)) }
        PlayerControls(state, actions, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), onTuning, onSleepTimer, onSignalPath = onSignalPath)
    } }

@Composable private fun UpNextList(upNext: List<Track>, fromRadio: Int, actions: PlayerActions, onRemove: (Int, Track) -> Unit, modifier: Modifier) {
    var order by remember(upNext) { mutableStateOf(upNext) }; val radio = fromRadio.coerceIn(0, order.size); val ownR = rememberReorderState(); val radioR = rememberReorderState(); val remAct = stringResource(R.string.player_remove_from_queue); val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    fun LazyListScope.part(first: Int, count: Int, reorder: ReorderState) {
        val move = { f: Int, t: Int -> order = order.toMutableList().apply { add(first + t, removeAt(first + f)) }; actions.moveUpNext(first + f, first + t) }
        itemsIndexed(order.subList(first, first + count), key = { i, it -> "${first + i}-${it.id}" }, contentType = { _, _ -> "queue track" }) { i, it -> val rm = { onRemove(first + i, it) }; QueueRow(it, { actions.playQueueIndex(first + i) }, rm, Modifier.reorderableRow(reorder, i, count, move, listOf(CustomAccessibilityAction(remAct) { rm(); true })), Modifier.dragHandle(reorder, i, count, move)) }
    }
    LazyColumn(modifier.testTag("up-next")) {
        part(0, order.size - radio, ownR)
        if (radio > 0) { item("radio-heading") { Text(stringResource(R.string.player_up_next_from_radio), style = MaterialTheme.typography.titleSmall, color = mutedInk, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() }) }; part(order.size - radio, radio, radioR) }
    } }

@Composable private fun QueueRow(track: Track, onPlay: () -> Unit, onRemove: () -> Unit, row: Modifier, handle: Modifier) {
    val scope = rememberCoroutineScope(); val red = LocalReducedMotion.current; var swipe by remember { mutableFloatStateOf(0f) }; val rm by rememberUpdatedState(onRemove)
    val mod = Modifier.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val s = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, o -> if (o < 0) ch.consume() } ?: return@awaitEachGesture; horizontalDrag(s.id) { ch -> swipe = (swipe + ch.positionChange().x).coerceAtMost(0f); ch.consume() }; if (swipe < -size.width / 3f) rm() else scope.launch { if (red) swipe = 0f else animate(swipe, 0f) { v, _ -> swipe = v } } } }
    TrackRow(track, onClick = onPlay, modifier = row.then(mod).graphicsLayer { translationX = swipe }) { IconButton(onRemove) { Icon(SitaraIcons.Close, stringResource(R.string.player_remove_track_from_queue, track.title), tint = SitaraColors.StageSecondary) }; Icon(SitaraIcons.DragHandle, null, tint = SitaraColors.StageSecondary, modifier = Modifier.size(48.dp).then(handle).padding(12.dp)) }
}

internal fun duplicateUpNextCount(upNext: List<Track>): Int = HashSet<String>().let { seen -> upNext.count { !seen.add(it.id) } }
