package app.sitara.music.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.source.lyrics.LyricsCursor
import kotlinx.coroutines.delay

/**
 * 10-foot Living Cinema Stage: full-bleed ambient artwork aurora, split giant album sleeve + kinetic
 * synced lyrics (adapting for landscape/tablets/TV and portrait), and an auto-hiding Liquid Glass HUD.
 */
@Composable
internal fun CinemaStage(
    state: PlayerUiState,
    actions: PlayerActions,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val look = rememberCoverLook(track.artwork)
    val theme = rememberArtworkTheme(track.artwork, look = look)
    val accent = animateArtworkColor(theme.accent, "cinema accent")

    var hudVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(hudVisible, interactionNonce, state.isPlaying, reduced) {
        if (hudVisible && state.isPlaying && !reduced) {
            delay(CINEMA_HUD_TIMEOUT_MS)
            hudVisible = false
        }
    }
    BackHandler(onBack = onClose)

    val found = (state.lyrics as? LyricsState.Found)?.lyrics
    val syncedLines = found?.takeIf { it.synced && it.lines.isNotEmpty() }?.lines
    val activeIndex = remember(found, state.positionMs, state.lyricsOffsetMs) {
        if (found != null && found.synced && found.lines.isNotEmpty()) {
            LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0)
        } else {
            -1
        }
    }

    val playScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.93f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(dampingRatio = 0.74f, stiffness = 260f)),
        label = "cinema artwork scale",
    )
    val sleeveShape = RoundedCornerShape(SitaraRadius.Artwork)
    val specularRim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.34f),
        0.5f to Color.White.copy(alpha = 0.10f),
        1f to Color.White.copy(alpha = 0.20f),
    )

    Box(
        modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures {
                    hudVisible = !hudVisible
                    interactionNonce++
                }
            }
            .testTag("cinema-stage"),
    ) {
        ArtworkBackdrop(
            artwork = track.artwork,
            modifier = Modifier.fillMaxSize(),
            look = look,
            theme = theme,
            ambientCanvas = true,
            isPlaying = state.isPlaying,
        )

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 24.dp),
        ) {
            val stageWidth = maxWidth
            val stageHeight = maxHeight
            val landscape = stageWidth > stageHeight
            if (landscape) {
                Row(
                    Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(36.dp),
                ) {
                    Column(
                        Modifier.weight(0.45f),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val sleeveSize = minOf(stageHeight * 0.64f, stageWidth * 0.36f, 340.dp)
                        ArtworkImage(
                            artwork = track.artwork,
                            modifier = Modifier
                                .size(sleeveSize)
                                .graphicsLayer {
                                    scaleX = playScale
                                    scaleY = playScale
                                }
                                .artworkChromaticGlow(color = accent, cornerRadius = SitaraRadius.Artwork, alpha = 0.52f)
                                .border(0.75.dp, specularRim, sleeveShape),
                            cornerRadius = SitaraRadius.Artwork,
                        )
                        Spacer(Modifier.height(18.dp))
                        Text(
                            track.title,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            track.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = SitaraColors.StageSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Box(Modifier.weight(0.55f).fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        if (syncedLines != null && activeIndex >= 0) {
                            CinemaLyricsShowcase(
                                lines = syncedLines,
                                activeIndex = activeIndex,
                                positionMs = state.positionMs,
                                offsetMs = state.lyricsOffsetMs,
                                accent = accent,
                                centered = false,
                            )
                        } else {
                            CinemaAmbientLabel(track.album.ifBlank { track.artist }, accent)
                        }
                    }
                }
            } else {
                Column(
                    Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Spacer(Modifier.weight(0.6f))
                    val sleeveSize = minOf(stageWidth * 0.72f, stageHeight * 0.36f, 300.dp)
                    ArtworkImage(
                        artwork = track.artwork,
                        modifier = Modifier
                            .size(sleeveSize)
                            .graphicsLayer {
                                scaleX = playScale
                                scaleY = playScale
                            }
                            .artworkChromaticGlow(color = accent, cornerRadius = SitaraRadius.Artwork, alpha = 0.54f)
                            .border(0.75.dp, specularRim, sleeveShape),
                        cornerRadius = SitaraRadius.Artwork,
                    )
                    Spacer(Modifier.height(20.dp))
                    Text(
                        track.title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        track.artist,
                        style = MaterialTheme.typography.bodyLarge,
                        color = SitaraColors.StageSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    Spacer(Modifier.height(28.dp))
                    if (syncedLines != null && activeIndex >= 0) {
                        CinemaLyricsShowcase(
                            lines = syncedLines,
                            activeIndex = activeIndex,
                            positionMs = state.positionMs,
                            offsetMs = state.lyricsOffsetMs,
                            accent = accent,
                            centered = true,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        // Auto-hiding Liquid Glass top HUD.
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
            exit = fadeOut(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                GlassSurface(shape = CircleShape, tint = Color.Black.copy(alpha = 0.34f)) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(SitaraIcons.Cinema, null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(
                            stringResource(R.string.player_cinema_stage),
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                        )
                    }
                }
                GlassIconButton(
                    icon = SitaraIcons.Close,
                    label = stringResource(R.string.player_cinema_exit),
                    onClick = onClose,
                    tint = Color.White,
                )
            }
        }

        // Auto-hiding Liquid Glass bottom transport HUD.
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
            exit = fadeOut(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
        ) {
            GlassSurface(
                Modifier.widthIn(max = 320.dp).fillMaxWidth(),
                shape = CircleShape,
                tint = Color.Black.copy(alpha = 0.38f),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = { interactionNonce++; actions.previous() },
                            modifier = Modifier.size(52.dp).tactilePressScale(pressedScale = 0.86f),
                        ) {
                            Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                        val toggleLabel = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play)
                        Box(
                            Modifier
                                .size(56.dp)
                                .tactilePressScale(pressedScale = 0.86f)
                                .clip(CircleShape)
                                .clickable(role = Role.Button) { interactionNonce++; actions.togglePlay() }
                                .semantics { contentDescription = toggleLabel },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        IconButton(
                            onClick = { interactionNonce++; actions.next() },
                            modifier = Modifier.size(52.dp).tactilePressScale(pressedScale = 0.86f),
                        ) {
                            Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(28.dp))
                        }
                    }
                    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.20f)),
                    ) {
                        Box(Modifier.fillMaxWidth(fraction).height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaLyricsShowcase(
    lines: List<LyricsLine>,
    activeIndex: Int,
    positionMs: Long,
    offsetMs: Long,
    accent: Color,
    centered: Boolean,
) {
    val reduced = LocalReducedMotion.current
    val prev = lines.getOrNull(activeIndex - 1)
    val current = lines.getOrNull(activeIndex) ?: return
    val next = lines.getOrNull(activeIndex + 1)
    val glowColor = lerp(accent, Color.White, 0.55f)

    AnimatedContent(
        targetState = activeIndex,
        transitionSpec = {
            if (reduced) {
                fadeIn(SitaraMotion.orReduced(true, SitaraMotion.fade())) togetherWith fadeOut(SitaraMotion.orReduced(true, SitaraMotion.fade()))
            } else {
                (fadeIn(SitaraMotion.fade(260)) + slideInVertically { it / 5 }) togetherWith
                    (fadeOut(SitaraMotion.fade(200)) + slideOutVertically { -it / 6 })
            }
        },
        label = "cinema lyric line",
    ) { index ->
        val line = lines.getOrNull(index) ?: current
        val align = when {
            centered -> TextAlign.Center
            line.voice == LyricVoice.OPPOSITE -> TextAlign.End
            else -> TextAlign.Start
        }
        val activeStyle = MaterialTheme.typography.headlineLarge.copy(
            fontFamily = InterDisplay,
            fontSize = if (centered) 30.sp else 36.sp,
            lineHeight = if (centered) 36.sp else 44.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
            textDirection = TextDirection.Content,
            textAlign = align,
            shadow = Shadow(color = glowColor.copy(alpha = 0.48f), offset = Offset.Zero, blurRadius = 22f),
        )
        val flankingStyle = MaterialTheme.typography.titleLarge.copy(
            fontFamily = InterDisplay,
            fontSize = if (centered) 19.sp else 22.sp,
            lineHeight = if (centered) 25.sp else 28.sp,
            fontWeight = FontWeight.Bold,
            textDirection = TextDirection.Content,
            textAlign = align,
        )
        Column(
            Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        ) {
            if (prev != null && !centered) {
                Text(prev.text, style = flankingStyle, color = Color.White.copy(alpha = 0.30f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
            if (line.isWordSynced) {
                val sweep = LyricsCursor.sweep(line, positionMs, offsetMs)
                Text(
                    buildKaraokeLine(line.text, sweep, Color.White, accent, unsungAlpha = 0.58f),
                    style = activeStyle,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                val displayText = if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text
                Text(
                    displayText,
                    style = if (line.voice == LyricVoice.BACKGROUND) activeStyle.copy(fontStyle = FontStyle.Italic, fontSize = 26.sp) else activeStyle,
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (!line.backgroundText.isNullOrBlank()) {
                Text(
                    "(${line.backgroundText})",
                    style = flankingStyle.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium),
                    color = Color.White.copy(alpha = 0.68f),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (next != null) {
                Text(next.text, style = flankingStyle, color = Color.White.copy(alpha = 0.34f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun CinemaAmbientLabel(label: String, accent: Color) {
    if (label.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(32.dp, 3.dp).clip(CircleShape).background(accent))
        Text(
            label,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White.copy(alpha = 0.72f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val CINEMA_HUD_TIMEOUT_MS = 5_000L
