package app.sitara.music.feature.player

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTheme
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalGlassHaze
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.ReorderState
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.TravellingGlassPillRow
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.designsystem.sitaraColorScheme
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SongGain
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.TranslationProblem
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CINEMA_HUD_TIMEOUT_MS = 5_000L
private enum class PlayerModal { TUNING, SLEEP, MORE, EQUALISER, VOLUME, SIGNAL_PATH }

data class PlayerUiState(
    val track: Track? = null, val isPlaying: Boolean = false, val positionMs: Long = 0, val durationMs: Long = 0,
    val upNext: List<Track> = emptyList(), val upNextFromRadio: Int = 0, val shuffled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF, val lyrics: LyricsState = LyricsState.NotFound,
    val lyricsSources: List<String> = emptyList(), val translation: TranslationState = TranslationState.Off,
    val sleepTimer: SleepTimerStatus = SleepTimerStatus.Off, val radio: RadioStatus = RadioStatus.READY,
    val liked: Boolean = false, val tuning: PlaybackTuning = PlaybackTuning(), val failed: Boolean = false,
    val equaliser: EqualiserSettings = EqualiserSettings(), val systemEqualiser: Boolean = false, val trimDb: Int = 0,
    val stream: StreamFormat? = null, val blend: AutomixBlend? = null, val lyricsOffsetMs: Long = 0L,
    val showTransliteration: Boolean = false, val ambientCanvas: Boolean = true, val waveformScrubber: Boolean = false,
    val signalPath: AudioSignalPath? = null, val pureBypass: Boolean = false,
)

sealed interface LyricsState {
    data object Loading : LyricsState
    data class Found(val lyrics: Lyrics, val matches: List<LyricsMatch> = listOf(LyricsMatch(lyrics.source.orEmpty(), lyrics))) : LyricsState
    data object NotFound : LyricsState
    data object Failed : LyricsState
}

internal val PlayerUiState.translatedLines: List<String>? get() = (translation as? TranslationState.Translated)?.translation?.lines

sealed interface TranslationState {
    data object Off : TranslationState
    data class Translating(val language: String) : TranslationState
    data class Translated(val translation: LyricsTranslation) : TranslationState
    data class Failed(val problem: TranslationProblem, val language: String) : TranslationState
}

sealed interface SleepTimerStatus {
    data object Off : SleepTimerStatus
    data class Counting(val remainingMs: Long) : SleepTimerStatus
    data object EndOfTrack : SleepTimerStatus
}

enum class RadioStatus { READY, LOADING, UNAVAILABLE }

interface PlayerActions {
    fun togglePlay() = Unit
    fun retryPlayback() = Unit
    fun next() = Unit
    fun previous() = Unit
    fun seekTo(positionMs: Long) = Unit
    fun toggleShuffle() = Unit
    fun cycleRepeat() = Unit
    fun playQueueIndex(upNextIndex: Int) = Unit
    fun startSleepTimer(minutes: Int) = Unit
    fun extendSleepTimer(minutes: Int) = Unit
    fun sleepAtEndOfTrack() = Unit
    fun cancelSleepTimer() = Unit
    fun setSpeed(speed: Float) = Unit
    fun setPitch(semitones: Int) = Unit
    fun resetTuning() = Unit
    fun startRadio() = Unit
    fun toggleLike() = Unit
    fun playNext(track: Track) = Unit
    fun addToQueue(track: Track) = Unit
    fun moveUpNext(from: Int, to: Int) = Unit
    fun removeUpNext(index: Int) = Unit
    fun undoRemoveUpNext() = Unit
    fun shuffleUpNext() = Unit
    fun smartOrderUpNext() = Unit
    fun undoSmartOrderUpNext() = Unit
    fun dedupeUpNext() = Unit
    fun undoDedupeUpNext() = Unit
    fun retryLyrics() = Unit
    fun chooseLyrics(providerId: String) = Unit
    fun toggleTranslation() = Unit
    fun toggleTransliteration() = Unit
    fun retryTranslation() = Unit
    fun setTranslationLanguage(language: String) = Unit
    fun setLyricsOffset(offsetMs: Long) = Unit
    fun setEqualiser(equaliser: EqualiserSettings) = Unit
    fun openSystemEqualiser() = Unit
    fun setTrimDb(db: Int) = Unit
    fun togglePureBypass() = Unit
    object None : PlayerActions
}

@Composable
internal fun FullPlayer(
    state: PlayerUiState, actions: PlayerActions, onCollapse: () -> Unit, initialPage: Int, artworkModifier: Modifier,
    onArtist: (String) -> Unit, onAddToPlaylist: () -> Unit, onSaveQueue: (List<Track>) -> Unit, modifier: Modifier = Modifier,
) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val wash = LocalArtworkWash.current
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, 2)) { 3 }
    var modal by rememberSaveable { mutableStateOf<PlayerModal?>(null) }
    var cinemaOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberHazeState()
    fun selectPage(page: Int) { scope.launch { if (reduced) pager.scrollToPage(page) else pager.animateScrollToPage(page) } }
    fun dismiss(which: PlayerModal) { if (modal == which) modal = null }
    val look = rememberCoverLook(track.artwork)
    val theme = rememberArtworkTheme(track.artwork, look = look)
    val stage = sitaraColorScheme(dark = true, pureBlack = !wash)
    val accent = animateArtworkColor(theme.accent, "stage accent")
    val onAccent = animateArtworkColor(theme.onAccent, "stage on accent")
    val openSignalPath: (() -> Unit)? = state.signalPath?.let { { modal = PlayerModal.SIGNAL_PATH } }

    MaterialTheme(if (wash) stage.copy(primary = accent, onPrimary = onAccent) else stage) {
        CompositionLocalProvider(LocalGlassHaze provides backdrop) {
            Box(modifier.fillMaxSize()) {
                ArtworkBackdrop(track.artwork, Modifier.fillMaxSize().hazeSource(backdrop), look, theme, ambientCanvas = state.ambientCanvas, isPlaying = state.isPlaying)
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val collapseLabel = stringResource(R.string.player_collapse)
                    Box(Modifier.fillMaxWidth().height(28.dp).clickable(role = Role.Button, onClick = onCollapse).semantics { contentDescription = collapseLabel }, contentAlignment = Alignment.Center) {
                        Box(Modifier.width(38.dp).height(4.dp).clip(CircleShape).background(Color.White.copy(0.42f)))
                    }
                    TravellingGlassPillRow(
                        listOf(stringResource(R.string.player_tab_playing), stringResource(R.string.player_tab_lyrics), stringResource(R.string.player_up_next)),
                        pager.currentPage, ::selectPage, Modifier.padding(horizontal = 24.dp, vertical = 2.dp).widthIn(max = 276.dp),
                        backdrop, Color.Black.copy(0.24f), Color.White, SitaraColors.StageSecondary,
                    )
                    HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = true) { page ->
                        when (page) {
                            0 -> PlayingPage(state, theme, actions, artworkModifier, { selectPage(1) }, { selectPage(2) }, openSignalPath, { cinemaOpen = true }, onArtist, { modal = PlayerModal.MORE }, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP })
                            1 -> LyricsPanel(state, actions, { modal = PlayerModal.MORE }, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP }, { selectPage(2) }, openSignalPath)
                            else -> UpNextPage(state, actions, { selectPage(0) }, onSaveQueue, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP }, openSignalPath)
                        }
                    }
                }
                val fadeSpec = SitaraMotion.orReduced(reduced, SitaraMotion.fade<Float>())
                AnimatedVisibility(cinemaOpen, enter = fadeIn(fadeSpec), exit = fadeOut(fadeSpec)) { CinemaStage(state, actions, { cinemaOpen = false }) }
            }
            when (modal) {
                PlayerModal.TUNING -> TuningSheet(state.tuning, actions) { dismiss(PlayerModal.TUNING) }
                PlayerModal.SLEEP -> SleepTimerSheet(state.sleepTimer, actions) { dismiss(PlayerModal.SLEEP) }
                PlayerModal.MORE -> PlayerMoreSheet(state, onAddToPlaylist, { modal = PlayerModal.EQUALISER }, { modal = PlayerModal.VOLUME }, openSignalPath, { cinemaOpen = true }) { dismiss(PlayerModal.MORE) }
                PlayerModal.EQUALISER -> EqualiserSheet(state.equaliser, state.systemEqualiser, actions) { dismiss(PlayerModal.EQUALISER) }
                PlayerModal.VOLUME -> SongVolumeSheet(state, actions) { dismiss(PlayerModal.VOLUME) }
                PlayerModal.SIGNAL_PATH -> state.signalPath?.let { AudioPipelineSheet(it, actions::togglePureBypass, { modal = PlayerModal.EQUALISER }) { dismiss(PlayerModal.SIGNAL_PATH) } }
                null -> Unit
            }
        }
    }
}

@Composable
private fun PlayingPage(
    state: PlayerUiState, theme: ArtworkTheme, actions: PlayerActions, artworkModifier: Modifier,
    onLyrics: () -> Unit, onQueue: () -> Unit, onSignalPath: (() -> Unit)?, onCinema: () -> Unit,
    onArtist: (String) -> Unit, onMore: () -> Unit, onTuning: () -> Unit, onSleepTimer: () -> Unit,
) {
    val heading: @Composable () -> Unit = { TrackHeading(state, onArtist = onArtist, onLike = actions::toggleLike, onMore = onMore) }
    val lyricPreview = remember(state.lyrics, state.positionMs, state.lyricsOffsetMs) {
        val found = (state.lyrics as? LyricsState.Found)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() } ?: return@remember null
        found.lines.getOrNull(LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0))?.text?.takeIf { it.isNotBlank() }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stageHeight = maxHeight
        if (maxWidth > stageHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkStage(state, theme, artworkModifier, onCinema, Modifier.weight(1f).fillMaxSize())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, bottom = 12.dp)) {
                    heading()
                    if (lyricPreview != null) InlineLyricStrip(lyricPreview, onLyrics)
                    PlayerControls(state, actions, onTuning = onTuning, onSleepTimer = onSleepTimer, onQueue = onQueue, onSignalPath = onSignalPath)
                }
            }
        } else {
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

@Composable
private fun InlineLyricStrip(line: String, onOpenLyrics: () -> Unit) {
    val reduced = LocalReducedMotion.current
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(14.dp)
    val rim = Brush.verticalGradient(0f to Color.White.copy(0.22f), 1f to Color.White.copy(0.08f))
    Box(Modifier.fillMaxWidth().defaultMinSize(minHeight = SitaraSpacing.TouchTarget).tactilePressScale(0.98f).clip(shape).clickable(role = Role.Button, onClick = onOpenLyrics), contentAlignment = Alignment.Center) {
        Row(Modifier.fillMaxWidth().clip(shape).background(Color.White.copy(0.08f)).border(0.75.dp, rim, shape).padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(3.dp).height(16.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(accent, accent.copy(0.45f)))))
            AnimatedContent(line, transitionSpec = { SitaraMotion.orReduced<Float>(reduced, SitaraMotion.fade<Float>(220)).let { fadeIn(it) togetherWith fadeOut(it) } }, modifier = Modifier.weight(1f), label = "inline lyric ribbon") {
                Text(it, color = Color.White.copy(0.90f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(SitaraIcons.ChevronRight, null, tint = Color.White.copy(0.56f), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun ArtworkStage(state: PlayerUiState, theme: ArtworkTheme, artworkModifier: Modifier, onCinema: () -> Unit, modifier: Modifier) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val wash = LocalArtworkWash.current
    val audioEnergy = LocalAudioEnergy.current
    val tint = animateArtworkColor(theme.accent, "sleeve glow")
    val playScale by animateFloatAsState(if (state.isPlaying) 1f else 0.90f, SitaraMotion.orReduced(reduced, spring(0.72f, 280f)), label = "artwork play scale")
    val recoil = remember { Animatable(0f) }
    LaunchedEffect(track.id, reduced) {
        if (!reduced) { recoil.snapTo(1f); recoil.animateTo(0f, spring(0.68f, 300f)) } else recoil.snapTo(0f)
    }
    val sleeveShape = RoundedCornerShape(SitaraRadius.Artwork)
    val specularRim = Brush.verticalGradient(0f to Color.White.copy(0.32f), 0.5f to Color.White.copy(0.09f), 1f to Color.White.copy(0.18f))
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, maxHeight, 440.dp)
        Box(
            Modifier.size(side).graphicsLayer {
                val r = recoil.value
                val pulse = if (state.isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) * 0.014f else 0f
                val s = playScale * (1f - 0.03f * r + pulse)
                scaleX = s; scaleY = s
                rotationY = if (!reduced) 5.5f * r else 0f
                cameraDistance = 14f * density
            }.then(if (wash && !reduced) Modifier.artworkChromaticGlow(tint, SitaraRadius.Artwork, 0.52f) else Modifier),
        ) {
            ArtworkImage(track.artwork, artworkModifier.fillMaxSize().border(0.75.dp, specularRim, sleeveShape), cornerRadius = SitaraRadius.Artwork)
            if (side >= 160.dp) GlassIconButton(SitaraIcons.Cinema, stringResource(R.string.player_cinema_stage), onCinema, Modifier.align(Alignment.BottomEnd).padding(8.dp), tint = Color.White)
        }
    }
}

@Composable
private fun TrackHeading(
    state: PlayerUiState, modifier: Modifier = Modifier, compact: Boolean = false,
    onQueue: (() -> Unit)? = null, onArtist: ((String) -> Unit)? = null, onLike: (() -> Unit)? = null, onMore: (() -> Unit)? = null,
) {
    val track = state.track ?: return
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (compact) {
            ArtworkImage(track.artwork, Modifier.size(38.dp), cornerRadius = SitaraRadius.Cover)
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            val titleStyle = if (compact) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
            Text(track.title, color = SitaraColors.StageContent, style = titleStyle, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            val artistId = track.artistId
            val openArtist = stringResource(R.string.player_open_artist)
            val link = if (onArtist != null && artistId != null) Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist) { onArtist(artistId) } else Modifier
            Text(track.artist, color = SitaraColors.StageSecondary, style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = link)
        }
        if (onLike != null) GlassIconButton(if (state.liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, stringResource(if (state.liked) R.string.player_unlike else R.string.player_like), onLike, tint = if (state.liked) MaterialTheme.colorScheme.primary else SitaraColors.StageContent)
        if (onQueue != null) GlassIconButton(SitaraIcons.Queue, stringResource(R.string.player_open_queue), onQueue)
        if (onMore != null) GlassIconButton(SitaraIcons.More, stringResource(R.string.player_more_options), onMore)
    }
}

@Composable
private fun LyricsPanel(state: PlayerUiState, actions: PlayerActions, onMore: () -> Unit, onTuning: () -> Unit, onSleepTimer: () -> Unit, onQueue: () -> Unit, onSignalPath: (() -> Unit)?) {
    var selection by remember(state.lyrics) { mutableStateOf<IntRange?>(null) }
    var sharing by remember(state.lyrics) { mutableStateOf(false) }
    val found = state.lyrics as? LyricsState.Found
    val transliteration = remember(found?.lyrics, state.showTransliteration) {
        if (state.showTransliteration && found != null) found.lyrics.lines.map { LyricsTransliterator.transliterateLine(it.text) } else null
    }
    val startSharing = {
        if (found != null) {
            val active = LyricsCursor.activeLineIndex(found.lyrics, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0)
            selection = active..active
        }
    }
    val lyrics: @Composable (Modifier) -> Unit = { mod ->
        LyricsPage(state.lyrics, state.lyricsSources, state.positionMs, SitaraColors.StageContent, actions::seekTo, actions::retryLyrics, mod, state.translatedLines, selection, { selection = it }, { sharing = true }, state.lyricsOffsetMs, transliteration)
    }
    val picked = selection
    if (sharing && found != null && picked != null && state.track != null) {
        val credit = stringResource(R.string.player_lyrics_credit, listOfNotNull(found.lyrics.source, found.lyrics.licensor).joinToString(" · "))
        LyricShareSheet(found.lyrics.lines.slice(picked).map { it.text }, state.track, credit, state.showTransliteration) { sharing = false; selection = null }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f)) {
                    TrackHeading(state, Modifier.padding(vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                    LyricsToolbar(state, actions, startSharing)
                    lyrics(Modifier.weight(1f))
                }
                PlayerControls(state, actions, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 8.dp), onTuning, onSleepTimer, onQueue, onSignalPath)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TrackHeading(state, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore)
                LyricsToolbar(state, actions, startSharing, Modifier.padding(horizontal = 20.dp))
                lyrics(Modifier.weight(1f))
                PlayerControls(state, actions, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), compact = true)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpNextPage(
    state: PlayerUiState, actions: PlayerActions, onNowPlaying: () -> Unit, onSaveQueue: (List<Track>) -> Unit,
    onTuning: (() -> Unit)? = null, onSleepTimer: (() -> Unit)? = null, onSignalPath: (() -> Unit)? = null,
) {
    val track = state.track ?: return
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val resources = LocalResources.current
    val undo = stringResource(R.string.player_undo)
    val duplicates = duplicateUpNextCount(state.upNext)
    fun showUndo(message: String, onUndo: () -> Unit) {
        scope.launch { snackbar.currentSnackbarData?.dismiss(); if (snackbar.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) onUndo() }
    }
    val remove = { index: Int, removed: Track -> actions.removeUpNext(index); showUndo(resources.getString(R.string.player_removed, removed.title), actions::undoRemoveUpNext) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_up_next), style = MaterialTheme.typography.headlineMedium, color = SitaraColors.StageContent, modifier = Modifier.weight(1f))
            PillButton(stringResource(R.string.player_now_playing), onNowPlaying, primary = false)
        }
        FlowRow(Modifier.padding(horizontal = 24.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            if (!track.isLocal) {
                when (state.radio) {
                    RadioStatus.READY -> PillButton(stringResource(R.string.player_start_radio), actions::startRadio, primary = false)
                    RadioStatus.LOADING -> Text(stringResource(R.string.player_radio_loading), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyMedium)
                    RadioStatus.UNAVAILABLE -> Text(stringResource(R.string.player_radio_unavailable), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (state.upNext.size > 2) {
                PillButton(stringResource(R.string.player_smart_flow), { actions.smartOrderUpNext(); showUndo(resources.getString(R.string.player_smart_flow_applied), actions::undoSmartOrderUpNext) }, Modifier.testTag("smart-flow-button"), primary = false)
            }
            if (state.upNext.size > 1) PillButton(stringResource(R.string.player_shuffle_remaining), actions::shuffleUpNext, primary = false)
            if (duplicates > 0) {
                PillButton(stringResource(R.string.player_remove_duplicates), { actions.dedupeUpNext(); showUndo(resources.getQuantityString(R.plurals.player_removed_duplicates, duplicates, duplicates), actions::undoDedupeUpNext) }, primary = false)
            }
            if (state.upNext.isNotEmpty()) PillButton(stringResource(R.string.player_save_as_playlist), { onSaveQueue(listOf(track) + state.upNext) }, primary = false)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.upNext.isEmpty()) Text(stringResource(R.string.player_queue_end), color = SitaraColors.StageSecondary, modifier = Modifier.padding(24.dp)) else UpNextList(state.upNext, state.upNextFromRadio, actions, remove, Modifier.fillMaxSize())
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
        }
        PlayerControls(state, actions, Modifier.padding(horizontal = 20.dp, vertical = 6.dp), onTuning, onSleepTimer, onSignalPath = onSignalPath)
    }
}

@Composable
private fun UpNextList(upNext: List<Track>, fromRadio: Int, actions: PlayerActions, onRemove: (Int, Track) -> Unit, modifier: Modifier) {
    var order by remember(upNext) { mutableStateOf(upNext) }
    val radio = fromRadio.coerceIn(0, order.size)
    val ownReorder = rememberReorderState()
    val radioReorder = rememberReorderState()
    val removeAction = stringResource(R.string.player_remove_from_queue)
    fun LazyListScope.part(first: Int, count: Int, reorder: ReorderState) {
        val move = { from: Int, to: Int -> order = order.toMutableList().apply { add(first + to, removeAt(first + from)) }; actions.moveUpNext(first + from, first + to) }
        itemsIndexed(order.subList(first, first + count), key = { i, item -> "${first + i}-${item.id}" }, contentType = { _, _ -> "queue track" }) { i, item ->
            val remove = { onRemove(first + i, item) }
            QueueRow(item, { actions.playQueueIndex(first + i) }, remove, Modifier.reorderableRow(reorder, i, count, move, listOf(CustomAccessibilityAction(removeAction) { remove(); true })), Modifier.dragHandle(reorder, i, count, move))
        }
    }
    LazyColumn(modifier.testTag("up-next")) {
        part(0, order.size - radio, ownReorder)
        if (radio > 0) {
            item("radio-heading") { Text(stringResource(R.string.player_up_next_from_radio), style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageSecondary, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() }) }
            part(order.size - radio, radio, radioReorder)
        }
    }
}

@Composable
private fun QueueRow(track: Track, onPlay: () -> Unit, onRemove: () -> Unit, row: Modifier, handle: Modifier) {
    val scope = rememberCoroutineScope()
    val reduced = LocalReducedMotion.current
    var swipe by remember { mutableFloatStateOf(0f) }
    val remove by rememberUpdatedState(onRemove)
    val swipeToRemove = Modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over -> if (over < 0) change.consume() } ?: return@awaitEachGesture
            horizontalDrag(start.id) { change -> swipe = (swipe + change.positionChange().x).coerceAtMost(0f); change.consume() }
            if (swipe < -size.width / 3f) remove() else scope.launch { if (reduced) swipe = 0f else animate(swipe, 0f) { v, _ -> swipe = v } }
        }
    }
    TrackRow(track, onClick = onPlay, modifier = row.then(swipeToRemove).graphicsLayer { translationX = swipe }) {
        IconButton(onRemove) { Icon(SitaraIcons.Close, stringResource(R.string.player_remove_track_from_queue, track.title), tint = SitaraColors.StageSecondary) }
        Icon(SitaraIcons.DragHandle, null, tint = SitaraColors.StageSecondary, modifier = Modifier.size(48.dp).then(handle).padding(12.dp))
    }
}

internal fun duplicateUpNextCount(upNext: List<Track>): Int {
    val seen = HashSet<String>()
    return upNext.count { !seen.add(it.id) }
}

@Composable
internal fun CinemaStage(state: PlayerUiState, actions: PlayerActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return
    val reduced = LocalReducedMotion.current
    val look = rememberCoverLook(track.artwork)
    val theme = rememberArtworkTheme(track.artwork, look = look)
    val accent = animateArtworkColor(theme.accent, "cinema accent")
    var hudVisible by remember { mutableStateOf(true) }
    var interactionNonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(hudVisible, interactionNonce, state.isPlaying, reduced) { if (hudVisible && state.isPlaying && !reduced) { delay(CINEMA_HUD_TIMEOUT_MS); hudVisible = false } }
    BackHandler(onBack = onClose)
    val found = (state.lyrics as? LyricsState.Found)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() }
    val syncedLines = found?.lines
    val activeIndex = remember(found, state.positionMs, state.lyricsOffsetMs) {
        if (found != null) LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0) else -1
    }
    val playScale by animateFloatAsState(if (state.isPlaying) 1f else 0.93f, SitaraMotion.orReduced(reduced, spring(0.74f, 260f)), label = "cinema artwork scale")
    val hudFade = SitaraMotion.orReduced(reduced, SitaraMotion.fade<Float>())

    Box(modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { hudVisible = !hudVisible; interactionNonce++ } }.testTag("cinema-stage")) {
        ArtworkBackdrop(track.artwork, Modifier.fillMaxSize(), look, theme, ambientCanvas = true, isPlaying = state.isPlaying)
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
            val maxW = maxWidth
            val maxH = maxHeight
            if (maxW > maxH) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    Column(Modifier.weight(0.45f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        CinemaSleeve(track, minOf(maxH * 0.64f, maxW * 0.36f, 340.dp), playScale, accent, 0.52f, landscape = true)
                    }
                    Box(Modifier.weight(0.55f).fillMaxSize(), contentAlignment = Alignment.CenterStart) {
                        if (syncedLines != null && activeIndex >= 0) {
                            CinemaLyricsShowcase(syncedLines, activeIndex, state.positionMs, state.lyricsOffsetMs, accent, centered = false)
                        } else {
                            track.album.ifBlank { track.artist }.takeIf { it.isNotBlank() }?.let { label ->
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.size(32.dp, 3.dp).clip(CircleShape).background(accent))
                                    Text(label, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Spacer(Modifier.weight(0.6f))
                    CinemaSleeve(track, minOf(maxW * 0.72f, maxH * 0.36f, 300.dp), playScale, accent, 0.54f, landscape = false)
                    Spacer(Modifier.height(28.dp))
                    if (syncedLines != null && activeIndex >= 0) CinemaLyricsShowcase(syncedLines, activeIndex, state.positionMs, state.lyricsOffsetMs, accent, centered = true)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        AnimatedVisibility(hudVisible, Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                GlassSurface(shape = CircleShape, tint = Color.Black.copy(0.34f)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(SitaraIcons.Cinema, null, tint = accent, modifier = Modifier.size(16.dp))
                        Text(stringResource(R.string.player_cinema_stage), style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
                GlassIconButton(SitaraIcons.Close, stringResource(R.string.player_cinema_exit), onClose, tint = Color.White)
            }
        }
        AnimatedVisibility(hudVisible, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            GlassSurface(Modifier.widthIn(max = 320.dp).fillMaxWidth(), shape = CircleShape, tint = Color.Black.copy(0.38f)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ interactionNonce++; actions.previous() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                        val toggleLabel = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play)
                        Box(Modifier.size(56.dp).tactilePressScale(0.86f).clip(CircleShape).clickable(role = Role.Button) { interactionNonce++; actions.togglePlay() }.semantics { contentDescription = toggleLabel }, contentAlignment = Alignment.Center) {
                            Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, null, tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        IconButton({ interactionNonce++; actions.next() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                    }
                    val fraction = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(0.20f))) {
                        Box(Modifier.fillMaxWidth(fraction).height(3.dp).clip(CircleShape).background(Color.White.copy(0.92f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaSleeve(track: Track, size: Dp, playScale: Float, accent: Color, glowAlpha: Float, landscape: Boolean) {
    val rim = Brush.verticalGradient(0f to Color.White.copy(0.34f), 0.5f to Color.White.copy(0.10f), 1f to Color.White.copy(0.20f))
    ArtworkImage(
        track.artwork,
        Modifier.size(size).graphicsLayer { scaleX = playScale; scaleY = playScale }.artworkChromaticGlow(accent, SitaraRadius.Artwork, glowAlpha).border(0.75.dp, rim, RoundedCornerShape(SitaraRadius.Artwork)),
        cornerRadius = SitaraRadius.Artwork,
    )
    Spacer(Modifier.height(if (landscape) 18.dp else 20.dp))
    Text(track.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = if (landscape) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    Text(track.artist, style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = if (landscape) Modifier else Modifier.padding(top = 2.dp))
}

@Composable
private fun CinemaLyricsShowcase(lines: List<LyricsLine>, activeIndex: Int, positionMs: Long, offsetMs: Long, accent: Color, centered: Boolean) {
    val reduced = LocalReducedMotion.current
    val prev = lines.getOrNull(activeIndex - 1)
    val current = lines.getOrNull(activeIndex) ?: return
    val next = lines.getOrNull(activeIndex + 1)
    val glowColor = lerp(accent, Color.White, 0.55f)
    AnimatedContent(
        activeIndex,
        transitionSpec = {
            if (reduced) {
                SitaraMotion.orReduced<Float>(true, SitaraMotion.fade()).let { fadeIn(it) togetherWith fadeOut(it) }
            } else {
                (fadeIn(SitaraMotion.fade(260)) + slideInVertically { it / 5 }) togetherWith (fadeOut(SitaraMotion.fade(200)) + slideOutVertically { -it / 6 })
            }
        },
        label = "cinema lyric line",
    ) { index ->
        val line = lines.getOrNull(index) ?: current
        val align = when { centered -> TextAlign.Center; line.voice == LyricVoice.OPPOSITE -> TextAlign.End; else -> TextAlign.Start }
        val activeStyle = MaterialTheme.typography.headlineLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 30.sp else 36.sp, lineHeight = if (centered) 36.sp else 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, textDirection = TextDirection.Content, textAlign = align, shadow = Shadow(glowColor.copy(0.48f), Offset.Zero, 22f))
        val flankingStyle = MaterialTheme.typography.titleLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 19.sp else 22.sp, lineHeight = if (centered) 25.sp else 28.sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content, textAlign = align)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            if (prev != null && !centered) Text(prev.text, style = flankingStyle, color = Color.White.copy(0.30f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
            if (line.isWordSynced) {
                Text(buildKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs, offsetMs), Color.White, accent, 0.58f), style = activeStyle, modifier = Modifier.fillMaxWidth())
            } else {
                val displayText = if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text
                Text(displayText, style = if (line.voice == LyricVoice.BACKGROUND) activeStyle.copy(fontStyle = FontStyle.Italic, fontSize = 26.sp) else activeStyle, color = Color.White, modifier = Modifier.fillMaxWidth())
            }
            if (!line.backgroundText.isNullOrBlank()) Text("(${line.backgroundText})", style = flankingStyle.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium), color = Color.White.copy(0.68f), modifier = Modifier.fillMaxWidth())
            if (next != null) Text(next.text, style = flankingStyle, color = Color.White.copy(0.34f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth())
        }
    }
}

private val MinBandWidth = SitaraSpacing.TouchTarget
private val BandHeight = 168.dp
private val SpeedPresets = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
private val MinutePresets = listOf(15, 30, 45, 60)
private const val MAX_CUSTOM_MINUTES = 180
private const val DEFAULT_CUSTOM_MINUTES = 20

@Composable
internal fun bandLabel(band: Int) = EqualiserSettings.BAND_CENTRES_HZ[band].let { hz ->
    if (hz >= 1_000) stringResource(R.string.player_band_khz, (hz / 1_000).roundToInt()) else stringResource(R.string.player_band_hz, hz.toInt())
}

@Composable
internal fun decibelLabel(db: Int) = when {
    db > 0 -> stringResource(R.string.player_db_boost, db)
    db < 0 -> stringResource(R.string.player_db_cut, -db)
    else -> stringResource(R.string.player_db_zero)
}

@Composable
fun equaliserSummary(equaliser: EqualiserSettings, systemEqualiser: Boolean) = when {
    equaliser.systemActive(systemEqualiser) -> stringResource(R.string.player_phone_equaliser)
    !equaliser.enabled -> stringResource(R.string.player_state_off)
    else -> equaliser.preset?.displayName() ?: stringResource(R.string.player_custom)
}

@Composable
fun EqualiserScreen(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, onBack: () -> Unit, contentPadding: PaddingValues = PaddingValues()) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).testTag("equaliser-content")) {
        GlassIconButton(SitaraIcons.Back, stringResource(R.string.player_back), onBack, Modifier.padding(start = 12.dp, top = 8.dp))
        LargeTitle(stringResource(R.string.player_equaliser))
        EqualiserPanel(equaliser, systemEqualiser, onChange, onOpenSystemEqualiser)
    }

@Composable
internal fun EqualiserSheet(equaliser: EqualiserSettings, systemEqualiser: Boolean, actions: PlayerActions, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { _ ->
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_equaliser), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter))
        EqualiserPanel(equaliser, systemEqualiser, actions::setEqualiser, actions::openSystemEqualiser)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualiserPanel(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter)) {
        if (systemEqualiser) SwitchRow(stringResource(R.string.player_use_phone_equaliser), stringResource(R.string.player_use_phone_equaliser_summary), equaliser.useSystem) { onChange(equaliser.copy(useSystem = it)) }
        if (equaliser.systemActive(systemEqualiser)) {
            PillButton(stringResource(R.string.player_open_phone_equaliser), onOpenSystemEqualiser, Modifier.padding(top = 8.dp))
        } else {
            SwitchRow(
                stringResource(R.string.player_equaliser),
                if (equaliser.enabled) equaliser.preset?.displayName() ?: stringResource(R.string.player_custom) else stringResource(R.string.player_equaliser_off_summary),
                equaliser.enabled,
            ) { onChange(equaliser.copy(enabled = it)) }
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                EqualiserPreset.entries.forEach { preset -> ChoicePill(preset.displayName(), equaliser.enabled && equaliser.preset == preset) { onChange(equaliser.withPreset(preset)) } }
            }
            Column(Modifier.alpha(if (equaliser.enabled) 1f else 0.38f)) {
                BandSliders(equaliser, onChange, Modifier.padding(top = 20.dp))
                val preamp = stringResource(R.string.player_preamp)
                SliderHeading(preamp, decibelLabel(equaliser.preampDb), Modifier.padding(top = 16.dp))
                Fader(equaliser.preampDb, { onChange(equaliser.withPreamp(it)) }, preamp, false, Modifier.fillMaxWidth())
                PercentSlider(stringResource(R.string.player_spatial_width), equaliser.spatialWidth, "spatial-width-slider", Modifier.padding(top = 16.dp)) { onChange(equaliser.withSpatialWidth(it)) }
                PercentSlider(stringResource(R.string.player_bass_warmth), equaliser.bassWarmth, "bass-warmth-slider", Modifier.padding(top = 8.dp)) { onChange(equaliser.withBassWarmth(it)) }
                Text(stringResource(R.string.player_spatial_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.player_preamp_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 12.dp))
                if (equaliser.preampDb != 0 || equaliser.bandsDb.any { it != 0 } || equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f) {
                    PillButton(stringResource(R.string.player_reset), { onChange(equaliser.reset()) }, primary = false)
                }
            }
        }
    }
}

@Composable
private fun PercentSlider(label: String, value: Float, tag: String, headingMod: Modifier, onChange: (Float) -> Unit) {
    val pct = stringResource(R.string.player_percent, (value * 100f).roundToInt())
    SliderHeading(label, pct, headingMod)
    Slider(
        value, { onChange((it * 20f).roundToInt() / 20f) },
        Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label; stateDescription = pct },
        valueRange = 0f..1f, steps = 19, colors = accentSlider(),
    )
}

@Composable
private fun BandSliders(equaliser: EqualiserSettings, onChange: (EqualiserSettings) -> Unit, modifier: Modifier) = BoxWithConstraints(modifier.fillMaxWidth()) {
    val perRow = if (maxWidth >= MinBandWidth * EqualiserSettings.BAND_COUNT) EqualiserSettings.BAND_COUNT else EqualiserSettings.BAND_COUNT / 2
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        (0 until EqualiserSettings.BAND_COUNT).chunked(perRow).forEach { bands ->
            Row(Modifier.fillMaxWidth()) {
                bands.forEach { band ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(decibelLabel(equaliser.bandsDb[band]), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics {})
                        Fader(equaliser.bandsDb[band], { onChange(equaliser.withBand(band, it)) }, bandLabel(band), true, Modifier.height(BandHeight))
                        Text(bandLabel(band), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
            }
        }
    }
}

@Composable
private fun Fader(db: Int, onChange: (Int) -> Unit, label: String, vertical: Boolean, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val max = EqualiserSettings.MAX_GAIN_DB
    val value = decibelLabel(db)
    Box(modifier, contentAlignment = Alignment.Center) {
        Slider(
            db.toFloat(), { it.roundToInt().let { picked -> if (picked != db) onChange(picked) } },
            (if (vertical) Modifier.fillMaxHeight().vertical() else Modifier.fillMaxWidth()).semantics { contentDescription = label; stateDescription = value },
            valueRange = -max.toFloat()..max.toFloat(), steps = 2 * max - 1,
            colors = transparentSliderColors(),
        )
        Canvas(Modifier.matchParentSize()) {
            val inset = 12.dp.toPx()
            val (low, high) = when {
                vertical -> Offset(size.width / 2f, size.height - inset) to Offset(size.width / 2f, inset)
                rtl -> Offset(size.width - inset, size.height / 2f) to Offset(inset, size.height / 2f)
                else -> Offset(inset, size.height / 2f) to Offset(size.width - inset, size.height / 2f)
            }
            val centre = lerp(low, high, 0.5f)
            val thumb = lerp(low, high, (db + max) / (2f * max))
            val across = if (vertical) Offset(7.dp.toPx(), 0f) else Offset(0f, 7.dp.toPx())
            drawLine(colors.onSurface.copy(0.16f), low, high, 4.dp.toPx(), StrokeCap.Round)
            drawLine(colors.onSurfaceVariant, centre - across, centre + across, 2.dp.toPx(), StrokeCap.Round)
            if (db != 0) drawLine(colors.primary, centre, thumb, 4.dp.toPx(), StrokeCap.Round)
            drawCircle(colors.primary, 8.dp.toPx(), thumb)
        }
    }
}

private fun Modifier.vertical() = graphicsLayer { rotationZ = 270f; transformOrigin = TransformOrigin(0f, 0f) }.layout { m, c ->
    val p = m.measure(Constraints(c.minHeight, c.maxHeight, c.minWidth, c.maxWidth))
    layout(p.height, p.width) { p.place(-p.width, 0) }
}

@Composable
private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary))
    }
}

internal fun speedLabel(speed: Float) = String.format(Locale.ROOT, "%.2f", speed).trimEnd('0').trimEnd('.') + "×"

@Composable
internal fun pitchLabel(semitones: Int) = when {
    semitones == 0 -> stringResource(R.string.player_original_key)
    semitones > 0 -> pluralStringResource(R.plurals.player_pitch_up, semitones, semitones)
    else -> pluralStringResource(R.plurals.player_pitch_down, abs(semitones), abs(semitones))
}

@Composable
internal fun TuningButton(tuning: PlaybackTuning, onClick: () -> Unit) {
    val name = stringResource(R.string.player_speed_and_pitch)
    val described = stringResource(R.string.player_tuning_state, speedLabel(tuning.speed), pitchLabel(tuning.semitones))
    Box(Modifier.size(SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = name; stateDescription = described }, contentAlignment = Alignment.Center) {
        Text(speedLabel(tuning.speed), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"), color = if (tuning.isDefault) SitaraColors.StageSecondary else MaterialTheme.colorScheme.primary, maxLines = 1, modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
internal fun TuningSheet(tuning: PlaybackTuning, actions: PlayerActions, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { _ -> SpeedAndPitch(tuning, actions) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpeedAndPitch(tuning: PlaybackTuning, actions: PlayerActions) {
    val speedName = stringResource(R.string.player_speed)
    val pitchName = stringResource(R.string.player_pitch)
    val pitch = pitchLabel(tuning.semitones)
    val speed = speedLabel(tuning.speed)
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_speed_and_pitch), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (!tuning.isDefault) PillButton(stringResource(R.string.player_reset), actions::resetTuning, primary = false)
        }
        SliderHeading(speedName, speed)
        Slider(
            tuning.speed, actions::setSpeed, Modifier.semantics { contentDescription = speedName; stateDescription = speed },
            valueRange = PlaybackTuning.MIN_SPEED..PlaybackTuning.MAX_SPEED, steps = ((PlaybackTuning.MAX_SPEED - PlaybackTuning.MIN_SPEED) * PlaybackTuning.SPEED_STEPS_PER_UNIT).roundToInt() - 1, colors = accentSlider(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SpeedPresets.forEach { preset -> ChoicePill(speedLabel(preset), tuning.speed == preset) { actions.setSpeed(preset) } }
        }
        SliderHeading(pitchName, pitch, Modifier.padding(top = 20.dp))
        Slider(
            tuning.semitones.toFloat(), { actions.setPitch(it.roundToInt()) }, Modifier.semantics { contentDescription = pitchName; stateDescription = pitch },
            valueRange = -PlaybackTuning.MAX_SEMITONES.toFloat()..PlaybackTuning.MAX_SEMITONES.toFloat(), steps = 2 * PlaybackTuning.MAX_SEMITONES - 1, colors = accentSlider(),
        )
        Text(stringResource(R.string.player_tuning_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun SliderHeading(label: String, value: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
    Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
internal fun accentSlider() = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)

@Composable
internal fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerHigh).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onPrimary else colors.onSurface) }
}

@Composable
private fun SleepTimerStatus.describe() = when (this) {
    SleepTimerStatus.Off -> stringResource(R.string.player_state_off)
    SleepTimerStatus.EndOfTrack -> stringResource(R.string.player_sleep_end_of_song)
    is SleepTimerStatus.Counting -> stringResource(R.string.player_sleep_pauses_in, formatDuration(remainingMs))
}

@Composable
private fun minutesLabel(minutes: Int) = when {
    minutes < 60 -> stringResource(R.string.player_minutes, minutes)
    minutes % 60 == 0 -> stringResource(R.string.player_hours, minutes / 60)
    else -> stringResource(R.string.player_hours_minutes, minutes / 60, minutes % 60)
}

@Composable
internal fun SleepTimerButton(status: SleepTimerStatus, onClick: () -> Unit) {
    val described = status.describe()
    IconButton(onClick, Modifier.size(SitaraSpacing.TouchTarget).semantics { stateDescription = described }) {
        Icon(SitaraIcons.Timer, stringResource(R.string.player_sleep_timer), tint = if (status == SleepTimerStatus.Off) SitaraColors.StageSecondary else MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun SleepTimerSheet(status: SleepTimerStatus, actions: PlayerActions, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close -> SleepTimerOptions(status, actions, close) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SleepTimerOptions(status: SleepTimerStatus, actions: PlayerActions, close: (action: () -> Unit) -> Unit) {
    var custom by rememberSaveable { mutableIntStateOf(DEFAULT_CUSTOM_MINUTES) }
    val customLabel = minutesLabel(custom)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_sleep_timer), style = MaterialTheme.typography.titleLarge, color = colors.onSurface)
        if (status != SleepTimerStatus.Off) {
            Text(status.describe(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = colors.primary, modifier = Modifier.padding(top = 12.dp))
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (status is SleepTimerStatus.Counting) {
                    PillButton(stringResource(R.string.player_extend_minutes, 5), { actions.extendSleepTimer(5) }, primary = false)
                    PillButton(stringResource(R.string.player_extend_minutes, 15), { actions.extendSleepTimer(15) }, primary = false)
                }
                PillButton(stringResource(R.string.player_turn_off), { close(actions::cancelSleepTimer) })
            }
        }
        Text(stringResource(R.string.player_pause_after), style = MaterialTheme.typography.titleMedium, color = colors.onSurface, modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MinutePresets.forEach { m -> PillButton(minutesLabel(m), { close { actions.startSleepTimer(m) } }, primary = false) }
            PillButton(stringResource(R.string.player_end_of_song), { close(actions::sleepAtEndOfTrack) }, primary = false)
        }
        SliderHeading(stringResource(R.string.player_custom), customLabel, Modifier.padding(top = 16.dp))
        val customMinutes = stringResource(R.string.player_custom_minutes)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ custom = (custom - 1).coerceAtLeast(1) }) { Icon(SitaraIcons.Minus, stringResource(R.string.player_one_minute_less), tint = colors.onSurface) }
            Slider(custom.toFloat(), { custom = it.roundToInt() }, Modifier.weight(1f).semantics { contentDescription = customMinutes; stateDescription = customLabel }, valueRange = 1f..MAX_CUSTOM_MINUTES.toFloat(), colors = accentSlider())
            IconButton({ custom = (custom + 1).coerceAtMost(MAX_CUSTOM_MINUTES) }) { Icon(SitaraIcons.Add, stringResource(R.string.player_one_minute_more), tint = colors.onSurface) }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), horizontalArrangement = Arrangement.End) {
            PillButton(stringResource(R.string.player_start_timer, customLabel), { close { actions.startSleepTimer(custom) } })
        }
    }
}

@Composable
internal fun PlayerMoreSheet(
    state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit,
    onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null, onDismiss: () -> Unit,
) = SitaraSheet(onDismiss) { close ->
    PlayerMoreOptions(state, { close(onAddToPlaylist) }, { close(onEqualiser) }, { close(onSongVolume) }, onSignalPath?.let { a -> { close(a) } }, onCinemaStage?.let { a -> { close(a) } })
}

@Composable
fun PlayerMoreOptions(state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit, onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null) =
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
        MoreAction(SitaraIcons.Add, stringResource(R.string.player_add_to_playlist), null, onAddToPlaylist)
        if (onSignalPath != null) MoreAction(SitaraIcons.SignalPath, stringResource(R.string.player_signal_path), state.signalPath?.compactBadge, onSignalPath)
        MoreAction(SitaraIcons.Equaliser, stringResource(R.string.player_equaliser), equaliserSummary(state.equaliser, state.systemEqualiser), onEqualiser)
        MoreAction(SitaraIcons.Volume, stringResource(R.string.player_song_volume), decibelLabel(state.trimDb), onSongVolume)
        if (onCinemaStage != null) MoreAction(SitaraIcons.Cinema, stringResource(R.string.player_cinema_stage), null, onCinemaStage)
    }

@Composable
private fun MoreAction(icon: ImageVector, label: String, value: String?, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Icon(icon, null, tint = colors.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
        if (value != null) Text(value, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}

@Composable
internal fun SongVolumeSheet(state: PlayerUiState, actions: PlayerActions, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { _ -> SongVolume(state, actions) }

@Composable
fun SongVolume(state: PlayerUiState, actions: PlayerActions) {
    val track = state.track ?: return
    val trim = decibelLabel(state.trimDb)
    val volumeFor = stringResource(R.string.player_volume_for, track.title)
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.player_song_volume), style = MaterialTheme.typography.titleLarge, color = colors.onSurface, modifier = Modifier.weight(1f))
            if (state.trimDb != 0) PillButton(stringResource(R.string.player_reset), { actions.setTrimDb(0) }, primary = false)
        }
        Text("${track.title} · ${track.artist}", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        SliderHeading(stringResource(R.string.player_trim), trim, Modifier.padding(top = 12.dp))
        Slider(
            state.trimDb.toFloat(), { it.roundToInt().let { db -> if (db != state.trimDb) actions.setTrimDb(db) } },
            Modifier.semantics { contentDescription = volumeFor; stateDescription = trim },
            valueRange = -SongGain.MAX_TRIM_DB.toFloat()..SongGain.MAX_TRIM_DB.toFloat(), steps = 2 * SongGain.MAX_TRIM_DB - 1, colors = accentSlider(),
        )
        Text(stringResource(R.string.player_song_volume_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
    }
}
