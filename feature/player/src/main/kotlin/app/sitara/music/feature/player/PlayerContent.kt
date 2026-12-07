package app.sitara.music.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTheme
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalGlassHaze
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.TravellingGlassPillRow
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.sitaraColorScheme
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Track
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsTransliterator
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.launch

@Composable
internal fun FullPlayer(
    state: PlayerUiState,
    actions: PlayerActions,
    onCollapse: () -> Unit,
    initialPage: Int,
    artworkModifier: Modifier,
    onArtist: (String) -> Unit,
    onAddToPlaylist: () -> Unit,
    onSaveQueue: (List<Track>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val wash = LocalArtworkWash.current
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, 2)) { 3 }
    var tuningOpen by rememberSaveable { mutableStateOf(false) }
    var sleepTimerOpen by rememberSaveable { mutableStateOf(false) }
    var moreOpen by rememberSaveable { mutableStateOf(false) }
    var equaliserOpen by rememberSaveable { mutableStateOf(false) }
    var songVolumeOpen by rememberSaveable { mutableStateOf(false) }
    var signalPathOpen by rememberSaveable { mutableStateOf(false) }
    var cinemaOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberHazeState()
    fun selectPage(page: Int) {
        scope.launch { if (reduced) pager.scrollToPage(page) else pager.animateScrollToPage(page) }
    }
    val look = rememberCoverLook(track.artwork)
    val theme = rememberArtworkTheme(track.artwork, look = look)
    val stage = sitaraColorScheme(dark = true, pureBlack = !wash)
    // The artwork theme's accent passes AA against the stage, so controls and highlights take it as primary.
    val accent = animateArtworkColor(theme.accent, "stage accent")
    val onAccent = animateArtworkColor(theme.onAccent, "stage on accent")
    val openSignalPath: (() -> Unit)? = if (state.signalPath != null) ({ signalPathOpen = true }) else null

    MaterialTheme(colorScheme = if (wash) stage.copy(primary = accent, onPrimary = onAccent) else stage) {
        CompositionLocalProvider(LocalGlassHaze provides backdrop) {
            Box(modifier.fillMaxSize()) {
                ArtworkBackdrop(
                    track.artwork,
                    Modifier.fillMaxSize().hazeSource(backdrop),
                    look,
                    theme,
                    ambientCanvas = state.ambientCanvas,
                    isPlaying = state.isPlaying,
                )
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val collapseLabel = stringResource(R.string.player_collapse)
                    // Minimal Apple Music / BitChord top chrome: centered Liquid Glass grabber + travelling glass pill row.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clickable(role = Role.Button, onClick = onCollapse)
                            .semantics { contentDescription = collapseLabel },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.42f)))
                    }
                    TravellingGlassPillRow(
                        labels = listOf(
                            stringResource(R.string.player_tab_playing),
                            stringResource(R.string.player_tab_lyrics),
                            stringResource(R.string.player_up_next),
                        ),
                        selectedIndex = pager.currentPage,
                        onSelect = ::selectPage,
                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp).widthIn(max = 276.dp),
                        haze = backdrop,
                        tint = Color.Black.copy(alpha = 0.24f),
                        activeTextColor = Color.White,
                        inactiveTextColor = SitaraColors.StageSecondary,
                    )
                    HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = true) { page ->
                        when (page) {
                            0 -> PlayingPage(
                                state = state,
                                theme = theme,
                                actions = actions,
                                artworkModifier = artworkModifier,
                                onLyrics = { selectPage(1) },
                                onQueue = { selectPage(2) },
                                onSignalPath = openSignalPath,
                                onCinema = { cinemaOpen = true },
                                onArtist = onArtist,
                                onMore = { moreOpen = true },
                                onTuning = { tuningOpen = true },
                                onSleepTimer = { sleepTimerOpen = true },
                            )
                            1 -> LyricsPanel(
                                state = state,
                                actions = actions,
                                onMore = { moreOpen = true },
                                onTuning = { tuningOpen = true },
                                onSleepTimer = { sleepTimerOpen = true },
                                onQueue = { selectPage(2) },
                                onSignalPath = openSignalPath,
                            )
                            else -> UpNextPage(
                                state = state,
                                actions = actions,
                                onNowPlaying = { selectPage(0) },
                                onSaveQueue = onSaveQueue,
                                onTuning = { tuningOpen = true },
                                onSleepTimer = { sleepTimerOpen = true },
                                onSignalPath = openSignalPath,
                            )
                        }
                    }
                }
                AnimatedVisibility(
                    visible = cinemaOpen,
                    enter = fadeIn(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
                    exit = fadeOut(SitaraMotion.orReduced(reduced, SitaraMotion.fade())),
                ) {
                    CinemaStage(state = state, actions = actions, onClose = { cinemaOpen = false })
                }
            }
            if (tuningOpen) TuningSheet(state.tuning, actions) { tuningOpen = false }
            if (sleepTimerOpen) SleepTimerSheet(state.sleepTimer, actions) { sleepTimerOpen = false }
            if (moreOpen) {
                PlayerMoreSheet(
                    state = state,
                    onAddToPlaylist = onAddToPlaylist,
                    onEqualiser = { equaliserOpen = true },
                    onSongVolume = { songVolumeOpen = true },
                    onSignalPath = openSignalPath,
                    onCinemaStage = { cinemaOpen = true },
                ) { moreOpen = false }
            }
            if (equaliserOpen) EqualiserSheet(state.equaliser, state.systemEqualiser, actions) { equaliserOpen = false }
            if (songVolumeOpen) SongVolumeSheet(state, actions) { songVolumeOpen = false }
            val currentPath = state.signalPath
            if (signalPathOpen && currentPath != null) {
                AudioPipelineSheet(
                    path = currentPath,
                    onTogglePureBypass = actions::togglePureBypass,
                    onOpenEqualiser = { equaliserOpen = true },
                    onDismiss = { signalPathOpen = false },
                )
            }
        }
    }
}

@Composable
private fun PlayingPage(
    state: PlayerUiState,
    theme: ArtworkTheme,
    actions: PlayerActions,
    artworkModifier: Modifier,
    onLyrics: () -> Unit,
    onQueue: () -> Unit,
    onSignalPath: (() -> Unit)?,
    onCinema: () -> Unit,
    onArtist: (String) -> Unit,
    onMore: () -> Unit,
    onTuning: () -> Unit,
    onSleepTimer: () -> Unit,
) {
    val heading: @Composable () -> Unit = {
        TrackHeading(state, onArtist = onArtist, onLike = actions::toggleLike, onMore = onMore)
    }
    val lyricPreview: String? = remember(state.lyrics, state.positionMs, state.lyricsOffsetMs) {
        val found = state.lyrics as? LyricsState.Found ?: return@remember null
        if (!found.lyrics.synced || found.lyrics.lines.isEmpty()) return@remember null
        val idx = LyricsCursor.activeLineIndex(found.lyrics, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs))
        found.lyrics.lines.getOrNull(idx.coerceAtLeast(0))?.text?.takeIf { it.isNotBlank() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stageHeight = maxHeight
        val landscape = maxWidth > stageHeight
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkStage(state, theme, artworkModifier, onCinema, Modifier.weight(1f).fillMaxSize())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, bottom = 12.dp)) {
                    heading()
                    if (lyricPreview != null) InlineLyricStrip(lyricPreview, onLyrics)
                    PlayerControls(state, actions, onTuning = onTuning, onSleepTimer = onSleepTimer, onQueue = onQueue, onSignalPath = onSignalPath)
                }
            }
        } else {
            // The cover takes the height the heading and controls leave, so the controls stay on screen on a small phone,
            // with the failed-song row too; only text too large for the screen scrolls.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.heightIn(min = stageHeight).padding(horizontal = 20.dp, vertical = 10.dp)) {
                    ArtworkStage(state, theme, artworkModifier, onCinema, Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(10.dp))
                    heading()
                    if (lyricPreview != null) InlineLyricStrip(lyricPreview, onLyrics) else Spacer(Modifier.height(6.dp))
                    PlayerControls(state, actions, onTuning = onTuning, onSleepTimer = onSleepTimer, onQueue = onQueue, onSignalPath = onSignalPath)
                }
            }
        }
    }
}

/** Sleek translucent glass live lyric ribbon above the scrubber; tapping opens full editorial Lyrics. */
@Composable
private fun InlineLyricStrip(line: String, onOpenLyrics: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    val rim = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.22f), 1f to Color.White.copy(alpha = 0.08f))
    Box(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 0.98f)
            .clip(shape)
            .clickable(role = Role.Button, onClick = onOpenLyrics),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(0.75.dp, rim, shape)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier
                    .width(3.dp)
                    .height(16.dp)
                    .clip(CircleShape)
                    .background(Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.45f)))),
            )
            AnimatedContent(
                targetState = line,
                transitionSpec = {
                    val spec = SitaraMotion.orReduced<Float>(reduced, SitaraMotion.fade<Float>(220))
                    fadeIn(spec) togetherWith fadeOut(spec)
                },
                modifier = Modifier.weight(1f),
                label = "inline lyric ribbon",
            ) { currentLine ->
                Text(
                    text = currentLine,
                    color = Color.White.copy(alpha = 0.90f),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                SitaraIcons.ChevronRight,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.56f),
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun ArtworkStage(
    state: PlayerUiState,
    theme: ArtworkTheme,
    artworkModifier: Modifier,
    onCinema: () -> Unit,
    modifier: Modifier,
) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val wash = LocalArtworkWash.current
    val audioEnergy = LocalAudioEnergy.current
    val tint = animateArtworkColor(theme.accent, "sleeve glow")
    val playScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.90f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(dampingRatio = 0.72f, stiffness = 280f)),
        label = "artwork play scale",
    )
    // Subtle 3D tilt/skip recoil when changing tracks; read strictly in draw phase inside graphicsLayer.
    val recoil = remember { Animatable(0f) }
    LaunchedEffect(track.id, reduced) {
        if (!reduced) {
            recoil.snapTo(1f)
            recoil.animateTo(0f, spring(dampingRatio = 0.68f, stiffness = 300f))
        } else {
            recoil.snapTo(0f)
        }
    }
    val sleeveShape = RoundedCornerShape(SitaraRadius.Artwork)
    val specularRim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.32f),
        0.5f to Color.White.copy(alpha = 0.09f),
        1f to Color.White.copy(alpha = 0.18f),
    )
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight, 440.dp)
        Box(
            Modifier
                .size(side)
                .graphicsLayer {
                    val r = recoil.value
                    val pulse = if (state.isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) * 0.014f else 0f
                    val s = playScale * (1f - 0.03f * r + pulse)
                    scaleX = s
                    scaleY = s
                    rotationY = if (!reduced) 5.5f * r else 0f
                    cameraDistance = 14f * density
                }
                .then(
                    if (wash && !reduced) {
                        Modifier.artworkChromaticGlow(color = tint, cornerRadius = SitaraRadius.Artwork, alpha = 0.52f)
                    } else {
                        Modifier
                    },
                ),
        ) {
            ArtworkImage(
                track.artwork,
                artworkModifier
                    .fillMaxSize()
                    .border(0.75.dp, specularRim, sleeveShape),
                cornerRadius = SitaraRadius.Artwork,
            )
            if (side >= 160.dp) {
                GlassIconButton(
                    icon = SitaraIcons.Cinema,
                    label = stringResource(R.string.player_cinema_stage),
                    onClick = onCinema,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                    tint = Color.White,
                )
            }
        }
    }
}

@Composable
private fun TrackHeading(
    state: PlayerUiState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    onQueue: (() -> Unit)? = null,
    onArtist: ((String) -> Unit)? = null,
    onLike: (() -> Unit)? = null,
    onMore: (() -> Unit)? = null,
) {
    val track = state.track ?: return
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (compact) {
            ArtworkImage(track.artwork, Modifier.size(38.dp), cornerRadius = SitaraRadius.Cover)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            // Weight carries the hierarchy: an extra-bold title over a medium-weight artist line.
            val titleStyle = if (compact) {
                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            } else {
                MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
            }
            Text(track.title, color = SitaraColors.StageContent, style = titleStyle, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            val artistId = track.artistId
            val openArtist = stringResource(R.string.player_open_artist)
            val link = if (onArtist != null && artistId != null) {
                Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist) { onArtist(artistId) }
            } else {
                Modifier
            }
            val artistStyle = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Medium)
            Text(track.artist, color = SitaraColors.StageSecondary, style = artistStyle, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = link)
        }
        if (onLike != null) {
            GlassIconButton(
                if (state.liked) SitaraIcons.HeartFilled else SitaraIcons.Heart,
                stringResource(if (state.liked) R.string.player_unlike else R.string.player_like),
                onLike,
                tint = if (state.liked) MaterialTheme.colorScheme.primary else SitaraColors.StageContent,
            )
        }
        if (onQueue != null) GlassIconButton(SitaraIcons.Queue, stringResource(R.string.player_open_queue), onQueue)
        if (onMore != null) GlassIconButton(SitaraIcons.More, stringResource(R.string.player_more_options), onMore)
    }
}

@Composable
private fun LyricsPanel(
    state: PlayerUiState,
    actions: PlayerActions,
    onMore: () -> Unit,
    onTuning: () -> Unit,
    onSleepTimer: () -> Unit,
    onQueue: () -> Unit,
    onSignalPath: (() -> Unit)?,
) {
    // Lines picked for a share card, and whether the card editor is open; both start over with other lyrics.
    var selection by remember(state.lyrics) { mutableStateOf<IntRange?>(null) }
    var sharing by remember(state.lyrics) { mutableStateOf(false) }
    val found = state.lyrics as? LyricsState.Found
    val transliteration = remember(found?.lyrics, state.showTransliteration) {
        if (state.showTransliteration && found != null) {
            found.lyrics.lines.map { LyricsTransliterator.transliterateLine(it.text) }
        } else {
            null
        }
    }
    val startSharing = {
        if (found != null) {
            val active = LyricsCursor.activeLineIndex(found.lyrics, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs))
            selection = active.coerceAtLeast(0)..active.coerceAtLeast(0)
        }
    }
    val lyrics: @Composable (Modifier) -> Unit = { modifier ->
        LyricsPage(
            state.lyrics, state.lyricsSources, state.positionMs, SitaraColors.StageContent, actions::seekTo, actions::retryLyrics, modifier, state.translatedLines,
            selection, { selection = it }, { sharing = true }, state.lyricsOffsetMs, transliteration,
        )
    }
    val picked = selection
    if (sharing && found != null && picked != null && state.track != null) {
        val credit = stringResource(R.string.player_lyrics_credit, listOfNotNull(found.lyrics.source, found.lyrics.licensor).joinToString(" · "))
        LyricShareSheet(
            lines = found.lyrics.lines.slice(picked).map { it.text },
            track = state.track,
            credit = credit,
            initialTransliteration = state.showTransliteration,
        ) {
            sharing = false
            selection = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f)) {
                    TrackHeading(state, Modifier.padding(vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                    LyricsToolbar(state, actions, startSharing)
                    lyrics(Modifier.weight(1f))
                }
                PlayerControls(
                    state,
                    actions,
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 8.dp),
                    onTuning = onTuning,
                    onSleepTimer = onSleepTimer,
                    onQueue = onQueue,
                    onSignalPath = onSignalPath,
                )
            }
        } else {
            // Compact chrome dedicates ~78-80% of the vertical stage to editorial karaoke lyrics.
            Column(Modifier.fillMaxSize()) {
                TrackHeading(state, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                LyricsToolbar(state, actions, startSharing, Modifier.padding(horizontal = 20.dp))
                lyrics(Modifier.weight(1f))
                PlayerControls(
                    state,
                    actions,
                    Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    compact = true,
                )
            }
        }
    }
}
