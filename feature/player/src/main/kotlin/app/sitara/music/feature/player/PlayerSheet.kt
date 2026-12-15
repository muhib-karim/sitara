@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package app.sitara.music.feature.player

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Track
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private const val BACK_SHRINK = 0.1f
private const val BACK_DROP_DP = 96
private const val MINI_DRAG_MAX_LIFT_DP = 28

@Suppress("DEPRECATION")
internal fun systemBarFlags(flags: Int, darkIcons: Boolean): Int {
    val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
    return if (darkIcons) flags or mask else flags and mask.inv()
}

@Suppress("DEPRECATION")
@Composable
internal fun PlayerSystemBars(expanded: Boolean) {
    val view = LocalView.current
    val darkIcons = !expanded && MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(view, darkIcons) {
        val decor = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window?.decorView
        val original = decor?.systemUiVisibility ?: 0
        if (!view.isInEditMode && decor != null) decor.systemUiVisibility = systemBarFlags(original, darkIcons)
        onDispose {
            if (!view.isInEditMode && decor != null) {
                val mask = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                decor.systemUiVisibility = (decor.systemUiVisibility and mask.inv()) or (original and mask)
            }
        }
    }
}

@Composable
fun PlayerSheet(
    state: PlayerUiState,
    actions: PlayerActions,
    bottomReserved: Dp,
    modifier: Modifier = Modifier,
    initiallyExpanded: Boolean = false,
    expandRequests: Flow<Unit> = emptyFlow(),
    collapseRequests: Flow<Unit> = emptyFlow(),
    initialPage: Int = 0,
    haze: HazeState? = null,
    folded: Boolean = false,
    wide: Boolean = false,
    navigation: @Composable (accent: Color, folded: Boolean) -> Unit = { _, _ -> },
    onDockHeightChanged: (Dp) -> Unit = {},
    onArtist: (artistId: String) -> Unit = {},
    onAddToPlaylist: (Track) -> Unit = {},
    onSaveQueue: (List<Track>) -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val reduced = LocalReducedMotion.current
    val currentActions by rememberUpdatedState(actions)
    val density = LocalDensity.current
    val track = state.track
    val open = expanded && track != null
    PlayerSystemBars(open)
    var backProgress by remember { mutableFloatStateOf(0f) }
    val backScope = rememberCoroutineScope()
    var returning by remember { mutableStateOf<Job?>(null) }
    PredictiveBackHandler(enabled = open) { events ->
        returning?.cancel()
        try {
            events.collect { backProgress = it.progress }
            expanded = false
        } catch (e: CancellationException) {
            if (reduced) backProgress = 0f else returning = backScope.launch { Animatable(backProgress).animateTo(0f, SitaraMotion.smooth()) { backProgress = value } }
            throw e
        }
    }
    LaunchedEffect(open) { if (open) backProgress = 0f }
    LaunchedEffect(expandRequests) { expandRequests.collect { expanded = true } }
    LaunchedEffect(collapseRequests) { collapseRequests.collect { expanded = false } }
    SharedTransitionLayout(modifier.fillMaxSize()) {
        AnimatedContent(
            open,
            transitionSpec = { (if (reduced) snap<Float>() else SitaraMotion.fade<Float>()).let { fadeIn(it) togetherWith fadeOut(it) } },
            label = "player expansion",
        ) { full ->
            val coverModifier = track?.let {
                Modifier.sharedElement(rememberSharedContentState("cover-${it.id}"), this, boundsTransform = { _, _ -> SitaraMotion.orReduced(reduced, SitaraMotion.smooth()) })
            } ?: Modifier
            if (full && track != null) {
                FullPlayer(
                    state, actions, { expanded = false }, initialPage, coverModifier, { expanded = false; onArtist(it) }, { onAddToPlaylist(track) }, onSaveQueue,
                    Modifier.graphicsLayer {
                        val p = backProgress
                        if (reduced) {
                            alpha = 1f - 0.4f * p
                        } else {
                            scaleX = 1f - BACK_SHRINK * p
                            scaleY = 1f - BACK_SHRINK * p
                            translationY = BACK_DROP_DP.dp.toPx() * p
                            shape = RoundedCornerShape((SitaraRadius.Artwork.toPx() * p).coerceAtLeast(0f))
                            clip = p > 0f
                        }
                    }.testTag("full-player"),
                )
            } else {
                Box(Modifier.fillMaxSize()) {
                    val wash = LocalArtworkWash.current
                    val colors = MaterialTheme.colorScheme
                    val dark = colors.background.luminance() < 0.5f
                    val accent = if (track != null && wash) animateArtworkColor(rememberArtworkTheme(track.artwork, dark).accent, "dock accent") else colors.primary
                    fun glassTint(darkBase: Color, lightBase: Color, darkWash: Float, lightWash: Float, darkAlpha: Float): Color {
                        val base = if (dark) darkBase else lightBase
                        val tinted = if (track != null && wash) accent.copy(alpha = if (dark) darkWash else lightWash).compositeOver(base) else base
                        return if (dark) tinted.copy(alpha = darkAlpha) else tinted
                    }
                    val dockTint = glassTint(Color(0xFF17171D), colors.surfaceContainerHigh, 0.14f, 0.10f, 0.56f)
                    val navTint = glassTint(Color(0xFF131318), colors.surfaceContainer, 0.08f, 0.06f, 0.58f)
                    val dragLiftPx = remember(track?.id) { Animatable(0f) }
                    val maxLiftPx = with(density) { MINI_DRAG_MAX_LIFT_DP.dp.toPx() }
                    val dragScope = rememberCoroutineScope()
                    val resetLift = { dragScope.launch { if (reduced) dragLiftPx.snapTo(0f) else dragLiftPx.animateTo(0f, SitaraMotion.smooth()) } }
                    val dockMeasure = Modifier.testTag("playback-dock").onSizeChanged { onDockHeightChanged(with(density) { it.height.toDp() }) }
                    val liftLayer = Modifier.graphicsLayer {
                        val lift = dragLiftPx.value
                        translationY = lift
                        val s = 1f + 0.02f * (-lift / maxLiftPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scaleX = s
                        scaleY = s
                    }
                    val mini: @Composable (Modifier) -> Unit = { placement ->
                        if (track != null) {
                            MiniPlayer(
                                state, actions, coverModifier, if (wide) false else folded,
                                placement.tactilePressScale(1.02f).pointerInput(track.id) {
                                    var dx = 0f
                                    var dy = 0f
                                    detectDragGestures(
                                        onDragStart = { dx = 0f; dy = 0f },
                                        onDragCancel = { resetLift() },
                                        onDragEnd = {
                                            val threshold = 48.dp.toPx()
                                            when {
                                                abs(dx) > threshold && abs(dx) > abs(dy) -> {
                                                    resetLift()
                                                    if (dx < 0) currentActions.next() else currentActions.previous()
                                                }
                                                dy < -threshold -> {
                                                    dragScope.launch { dragLiftPx.snapTo(0f) }
                                                    expanded = true
                                                }
                                                else -> resetLift()
                                            }
                                        },
                                    ) { change, drag ->
                                        change.consume()
                                        dx += drag.x
                                        dy += drag.y
                                        if (!reduced && dy < 0f && abs(dy) > abs(dx) * 0.5f) {
                                            val pull = -dy
                                            dragScope.launch { dragLiftPx.snapTo(-maxLiftPx * pull / (pull + maxLiftPx * 2f)) }
                                        }
                                    }
                                },
                                onExpand = { expanded = true },
                            )
                        }
                    }
                    if (!wide) {
                        val scrimColor = colors.background
                        val scrimHeight = bottomReserved + if (track != null && !folded) 166.dp else 110.dp
                        Box(
                            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(scrimHeight).background(
                                Brush.verticalGradient(0f to Color.Transparent, 0.16f to scrimColor.copy(0.62f), 0.38f to scrimColor.copy(0.96f), 0.52f to scrimColor, 1f to scrimColor),
                            ),
                        )
                    }
                    val resizeAnim = SitaraMotion.orReduced<IntSize>(reduced, SitaraMotion.smooth())
                    if (wide) {
                        GlassSurface(
                            Modifier.align(Alignment.CenterStart).statusBarsPadding().navigationBarsPadding().padding(start = 16.dp, top = 12.dp, bottom = 12.dp).width(88.dp).testTag("navigation-rail"),
                            haze = haze, tint = navTint, elevated = true,
                        ) { navigation(accent, false) }
                        if (track != null) {
                            GlassSurface(
                                Modifier.align(Alignment.BottomEnd).padding(end = SitaraSpacing.Gutter, bottom = bottomReserved).widthIn(300.dp, 380.dp).then(liftLayer).animateContentSize(resizeAnim),
                                haze = haze, tint = dockTint, elevated = true,
                            ) { mini(dockMeasure) }
                        }
                    } else if (folded && track != null) {
                        GlassSurface(
                            Modifier.align(Alignment.BottomCenter).padding(horizontal = SitaraSpacing.Gutter).padding(bottom = bottomReserved).fillMaxWidth()
                                .graphicsLayer { translationY = dragLiftPx.value }.animateContentSize(resizeAnim),
                            haze = haze, shape = CircleShape, tint = dockTint, elevated = true,
                        ) {
                            Row(dockMeasure, verticalAlignment = Alignment.CenterVertically) {
                                navigation(accent, true)
                                mini(Modifier.weight(1f))
                            }
                        }
                    } else {
                        Column(
                            dockMeasure.align(Alignment.BottomCenter).padding(horizontal = SitaraSpacing.Gutter).padding(bottom = bottomReserved).fillMaxWidth().animateContentSize(resizeAnim),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (track != null) {
                                GlassSurface(Modifier.fillMaxWidth().then(liftLayer), haze = haze, shape = RoundedCornerShape(22.dp), tint = dockTint, elevated = true) { mini(Modifier) }
                            }
                            GlassSurface(Modifier.fillMaxWidth(), haze = haze, shape = CircleShape, tint = navTint, elevated = true) { navigation(accent, false) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniPlayer(state: PlayerUiState, actions: PlayerActions, artworkModifier: Modifier, folded: Boolean, modifier: Modifier, onExpand: () -> Unit) {
    val track = state.track ?: return
    val colors = MaterialTheme.colorScheme
    val content = colors.onSurface
    val height = SitaraSpacing.MiniPlayerHeight * LocalDensity.current.fontScale.coerceAtLeast(1f)
    val openPlayer = stringResource(R.string.player_open_player)
    val nextTrack = stringResource(R.string.player_next_track)
    val previousTrack = stringResource(R.string.player_previous_track)
    Column(modifier.fillMaxWidth().height(height)) {
        Row(Modifier.weight(1f).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).fillMaxHeight().clickable(role = Role.Button, onClick = onExpand).semantics {
                    contentDescription = openPlayer
                    customActions = listOf(CustomAccessibilityAction(nextTrack) { actions.next(); true }, CustomAccessibilityAction(previousTrack) { actions.previous(); true })
                },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(track.artwork, artworkModifier.size(if (folded) 36.dp else 44.dp), cornerRadius = SitaraRadius.Cover)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = content, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (!folded || state.failed) {
                        Text(
                            if (state.failed) stringResource(R.string.player_playback_failed) else track.artist,
                            color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
            }
            if (state.failed) {
                IconButton(actions::retryPlayback, Modifier.size(48.dp)) { Icon(SitaraIcons.Retry, stringResource(R.string.player_try_again), tint = content) }
                IconButton(actions::next, Modifier.size(48.dp)) { Icon(SitaraIcons.Next, stringResource(R.string.player_skip_to_next), tint = content) }
            } else {
                IconButton(actions::togglePlay, Modifier.size(48.dp)) {
                    Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play), tint = content)
                }
            }
        }
        val dark = colors.background.luminance() < 0.5f
        val barTrack = if (dark) Color.White.copy(0.16f) else content.copy(0.14f)
        val barFill = if (dark) Color.White.copy(0.94f) else content.copy(0.88f)
        val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 5.dp).height(2.5.dp).clip(CircleShape).background(barTrack)) {
            Box(Modifier.fillMaxWidth(fraction).height(2.5.dp).clip(CircleShape).background(barFill))
        }
    }
}
