package app.sitara.music.feature.player

import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTheme
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalGlassHaze
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.sitaraColorScheme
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
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconButton(SitaraIcons.ChevronDown, stringResource(R.string.player_collapse), onCollapse)
                        GlassSurface(Modifier.weight(1f), shape = CircleShape) {
                            Row(Modifier.fillMaxWidth().padding(4.dp)) {
                                listOf(R.string.player_tab_playing, R.string.player_tab_lyrics, R.string.player_up_next).map { stringResource(it) }.forEachIndexed { index, label ->
                                    val selected = pager.currentPage == index
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape)
                                            .background(if (selected) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                                            .selectable(selected, role = Role.Tab, onClick = { selectPage(index) }).padding(horizontal = 4.dp, vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(label, color = if (selected) SitaraColors.StageContent else SitaraColors.StageSecondary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                        TuningButton(state.tuning) { tuningOpen = true }
                        SleepTimerButton(state.sleepTimer) { sleepTimerOpen = true }
                    }
                    HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = true) { page ->
                        when (page) {
                            0 -> PlayingPage(state, theme, actions, artworkModifier, onQueue = { selectPage(2) }, onArtist = onArtist, onMore = { moreOpen = true })
                            1 -> LyricsPanel(state, actions, onMore = { moreOpen = true })
                            else -> UpNextPage(state, actions, onNowPlaying = { selectPage(0) }, onSaveQueue = onSaveQueue)
                        }
                    }
                }
            }
            if (tuningOpen) TuningSheet(state.tuning, actions) { tuningOpen = false }
            if (sleepTimerOpen) SleepTimerSheet(state.sleepTimer, actions) { sleepTimerOpen = false }
            if (moreOpen) {
                PlayerMoreSheet(state, onAddToPlaylist, onEqualiser = { equaliserOpen = true }, onSongVolume = { songVolumeOpen = true }) { moreOpen = false }
            }
            if (equaliserOpen) EqualiserSheet(state.equaliser, state.systemEqualiser, actions) { equaliserOpen = false }
            if (songVolumeOpen) SongVolumeSheet(state, actions) { songVolumeOpen = false }
        }
    }
}

@Composable
private fun PlayingPage(
    state: PlayerUiState,
    theme: ArtworkTheme,
    actions: PlayerActions,
    artworkModifier: Modifier,
    onQueue: () -> Unit,
    onArtist: (String) -> Unit,
    onMore: () -> Unit,
) {
    val heading: @Composable () -> Unit = {
        TrackHeading(state, onQueue = onQueue, onArtist = onArtist, onLike = actions::toggleLike, onMore = onMore)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stageHeight = maxHeight
        val landscape = maxWidth > stageHeight
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkStage(state, theme, artworkModifier, Modifier.weight(1f).fillMaxSize())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, bottom = 12.dp)) {
                    heading()
                    PlayerControls(state, actions)
                }
            }
        } else {
            // The cover takes the height the heading and controls leave, so the controls stay on screen on a small phone,
            // with the failed-song row too; only text too large for the screen scrolls.
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.heightIn(min = stageHeight).padding(horizontal = 24.dp, vertical = 16.dp)) {
                    ArtworkStage(state, theme, artworkModifier, Modifier.fillMaxWidth().weight(1f))
                    Spacer(Modifier.height(24.dp))
                    heading()
                    Spacer(Modifier.height(12.dp))
                    PlayerControls(state, actions)
                }
            }
        }
    }
}

@Composable
private fun ArtworkStage(state: PlayerUiState, theme: ArtworkTheme, artworkModifier: Modifier, modifier: Modifier) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val wash = LocalArtworkWash.current
    val audioEnergy = LocalAudioEnergy.current
    val tint = animateArtworkColor(theme.accent, "sleeve glow")
    val playScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1f else 0.91f,
        animationSpec = SitaraMotion.orReduced(reduced, SitaraMotion.smooth()),
        label = "artwork play scale",
    )
    val sleeveShape = RoundedCornerShape(SitaraRadius.Artwork)
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight, 420.dp)
        if (wash && !reduced && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Box(
                Modifier
                    .padding(top = 24.dp)
                    .size(side * 0.9f)
                    .graphicsLayer {
                        val pulse = if (state.isPlaying) audioEnergy().coerceIn(0f, 1f) else 0f
                        val glowScale = playScale * (1f + pulse * 0.045f)
                        scaleX = glowScale
                        scaleY = glowScale
                        alpha = 0.85f + pulse * 0.15f
                    }
                    .blur(48.dp, BlurredEdgeTreatment.Unbounded)
                    .background(tint.copy(alpha = 0.38f), sleeveShape),
            )
        }
        ArtworkImage(
            track.artwork,
            artworkModifier
                .size(side)
                .graphicsLayer {
                    scaleX = playScale
                    scaleY = playScale
                }
                .border(1.dp, Color.White.copy(alpha = 0.14f), sleeveShape),
            cornerRadius = SitaraRadius.Artwork,
        )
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
            ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            // Weight carries the hierarchy: an extra-bold title over a medium-weight artist line.
            val titleStyle = if (compact) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
            Text(track.title, color = SitaraColors.StageContent, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val artistId = track.artistId
            val openArtist = stringResource(R.string.player_open_artist)
            val link = if (onArtist != null && artistId != null) {
                Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist) { onArtist(artistId) }
            } else {
                Modifier
            }
            val artistStyle = (if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Medium)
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
private fun LyricsPanel(state: PlayerUiState, actions: PlayerActions, onMore: () -> Unit) {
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
        LyricShareSheet(found.lyrics.lines.slice(picked).map { it.text }, state.track, credit) {
            sharing = false
            selection = null
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f)) {
                    TrackHeading(state, Modifier.padding(vertical = 8.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                    LyricsToolbar(state, actions, startSharing)
                    lyrics(Modifier.weight(1f))
                }
                PlayerControls(state, actions, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 12.dp))
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TrackHeading(state, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                LyricsToolbar(state, actions, startSharing, Modifier.padding(horizontal = 24.dp))
                lyrics(Modifier.weight(1f))
                PlayerControls(state, actions, Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
            }
        }
    }
}
