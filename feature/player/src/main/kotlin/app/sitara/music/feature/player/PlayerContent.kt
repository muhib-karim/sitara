package app.sitara.music.feature.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTheme
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalGlassHaze
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraSwitch
import app.sitara.music.core.designsystem.TravellingGlassPillRow
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.horizontalFadeEdge
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.sitaraColorScheme
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutoEqProfile
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SongGain
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.TranslationProblem
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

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
    val vocalCut: Float = 0f, val crossfeed: CrossfeedMode = CrossfeedMode.OFF, val loopRange: LoopRange? = null,
    val sponsorSegments: List<SponsorSegment> = emptyList(),
    val playerArtStyle: PlayerArtStyle = PlayerArtStyle.FULL_BLEED,
    val autoEqProfile: String? = null,
)
sealed interface LyricsState { data object Loading : LyricsState; data class Found(val lyrics: Lyrics, val matches: List<LyricsMatch> = listOf(LyricsMatch(lyrics.source.orEmpty(), lyrics))) : LyricsState; data object NotFound : LyricsState; data object Failed : LyricsState }
internal val PlayerUiState.translatedLines: List<String>? get() = (translation as? TranslationState.Translated)?.translation?.lines
sealed interface TranslationState { data object Off : TranslationState; data class Translating(val language: String) : TranslationState; data class Translated(val translation: LyricsTranslation) : TranslationState; data class Failed(val problem: TranslationProblem, val language: String) : TranslationState }
sealed interface SleepTimerStatus { data object Off : SleepTimerStatus; data class Counting(val remainingMs: Long) : SleepTimerStatus; data object EndOfTrack : SleepTimerStatus }
enum class RadioStatus { READY, LOADING, UNAVAILABLE }

interface PlayerActions {
    fun togglePlay() = Unit; fun retryPlayback() = Unit; fun next() = Unit; fun previous() = Unit; fun seekTo(positionMs: Long) = Unit
    fun toggleShuffle() = Unit; fun cycleRepeat() = Unit; fun playQueueIndex(upNextIndex: Int) = Unit
    fun startSleepTimer(minutes: Int) = Unit; fun extendSleepTimer(minutes: Int) = Unit; fun sleepAtEndOfTrack() = Unit; fun cancelSleepTimer() = Unit
    fun setSpeed(speed: Float) = Unit; fun setPitch(semitones: Int) = Unit; fun resetTuning() = Unit; fun startRadio() = Unit
    fun toggleLike() = Unit; fun playNext(track: Track) = Unit; fun addToQueue(track: Track) = Unit
    fun moveUpNext(from: Int, to: Int) = Unit; fun removeUpNext(index: Int) = Unit; fun undoRemoveUpNext() = Unit
    fun shuffleUpNext() = Unit; fun smartOrderUpNext() = Unit; fun undoSmartOrderUpNext() = Unit; fun dedupeUpNext() = Unit; fun undoDedupeUpNext() = Unit
    fun retryLyrics() = Unit; fun chooseLyrics(providerId: String) = Unit; fun toggleTranslation() = Unit; fun toggleTransliteration() = Unit
    fun retryTranslation() = Unit; fun setTranslationLanguage(language: String) = Unit; fun setLyricsOffset(offsetMs: Long) = Unit
    fun setEqualiser(equaliser: EqualiserSettings) = Unit; fun openSystemEqualiser() = Unit; fun setTrimDb(db: Int) = Unit; fun togglePureBypass() = Unit
    fun setVocalCut(amount: Float) = Unit; fun setCrossfeed(mode: CrossfeedMode) = Unit
    fun setAutoEqProfile(profile: String?) = Unit
    fun markLoopA() = Unit; fun markLoopB() = Unit; fun clearLoop() = Unit; object None : PlayerActions
}

@Composable internal fun FullPlayer(state: PlayerUiState, actions: PlayerActions, onCollapse: () -> Unit, initialPage: Int, artworkModifier: Modifier, onArtist: (String) -> Unit, onAddToPlaylist: () -> Unit, onSaveQueue: (List<Track>) -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return; val red = LocalReducedMotion.current; val wash = LocalArtworkWash.current
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, 2)) { 3 }; var modal by rememberSaveable { mutableStateOf<PlayerModal?>(null) }; var cinemaOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val backdrop = rememberHazeState()
    fun selectPage(p: Int) { scope.launch { if (red) pager.scrollToPage(p) else pager.animateScrollToPage(p) } }
    fun dismiss(w: PlayerModal) { if (modal == w) modal = null }
    val hostDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val look = rememberCoverLook(track.artwork); val theme = rememberArtworkTheme(track.artwork, look = look, dark = hostDark); val stage = sitaraColorScheme(dark = hostDark, pureBlack = hostDark && !wash)
    val accent = animateArtworkColor(theme.accent, "stage accent"); val onAccent = animateArtworkColor(theme.onAccent, "stage on accent")
    val stageInk = if (hostDark) SitaraColors.StageContent else stage.onSurface
    val stageMuted = if (hostDark) SitaraColors.StageSecondary else stage.onSurfaceVariant
    val openSignalPath: (() -> Unit)? = state.signalPath?.let { { modal = PlayerModal.SIGNAL_PATH } }
    MaterialTheme(if (wash && hostDark) stage.copy(primary = accent, onPrimary = onAccent) else stage) {
        CompositionLocalProvider(LocalGlassHaze provides backdrop) {
            Box(modifier.fillMaxSize()) {
                ArtworkBackdrop(track.artwork, Modifier.fillMaxSize().hazeSource(backdrop), look, theme, ambientCanvas = state.ambientCanvas, isPlaying = state.isPlaying, showOrbitalRing = false, dark = hostDark)
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    val cl = stringResource(R.string.player_collapse)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconButton(SitaraIcons.ChevronDown, cl, onCollapse, tint = stageInk)
                        Box(Modifier.weight(1f).padding(horizontal = 8.dp), Alignment.Center) { TravellingGlassPillRow(listOf(stringResource(R.string.player_tab_playing), stringResource(R.string.player_tab_lyrics), stringResource(R.string.player_up_next)), pager.currentPage, ::selectPage, Modifier.widthIn(max = 264.dp), backdrop, if (hostDark) Color.Black.copy(0.28f) else Color.White, stageInk, stageMuted) }
                        GlassIconButton(SitaraIcons.Cinema, stringResource(R.string.player_cinema_stage), { cinemaOpen = true }, tint = stageInk)
                    }
                    HorizontalPager(pager, Modifier.weight(1f), userScrollEnabled = true) { page ->
                        when (page) {
                            0 -> PlayingPage(state, theme, actions, artworkModifier, { selectPage(1) }, { selectPage(2) }, openSignalPath, onArtist, { modal = PlayerModal.MORE }, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP })
                            1 -> LyricsPanel(state, actions, { modal = PlayerModal.MORE }, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP }, { selectPage(2) }, openSignalPath)
                            else -> UpNextPage(state, actions, { selectPage(0) }, onSaveQueue, { modal = PlayerModal.TUNING }, { modal = PlayerModal.SLEEP }, openSignalPath)
                        }
                    }
                }
                val fade = SitaraMotion.orReduced(red, SitaraMotion.fade<Float>())
                AnimatedVisibility(cinemaOpen, enter = fadeIn(fade), exit = fadeOut(fade)) { CinemaStage(state, actions, { cinemaOpen = false }) }
            }
            when (modal) {
                PlayerModal.TUNING -> SitaraSheet({ dismiss(PlayerModal.TUNING) }) { _ -> SpeedAndPitch(state.tuning, actions, state.vocalCut, actions::setVocalCut, state.loopRange, state.durationMs, actions::markLoopA, actions::markLoopB, actions::clearLoop) }
                PlayerModal.SLEEP -> SleepTimerSheet(state.sleepTimer, actions) { dismiss(PlayerModal.SLEEP) }
                PlayerModal.MORE -> PlayerMoreSheet(state, onAddToPlaylist, { modal = PlayerModal.EQUALISER }, { modal = PlayerModal.VOLUME }, openSignalPath, { cinemaOpen = true }) { dismiss(PlayerModal.MORE) }
                PlayerModal.EQUALISER -> SitaraSheet({ dismiss(PlayerModal.EQUALISER) }) { _ -> Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) { Text(stringResource(R.string.player_equaliser), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter).semantics { heading() }); EqualiserPanel(state.equaliser, state.systemEqualiser, actions::setEqualiser, actions::openSystemEqualiser, crossfeed = state.crossfeed, onCrossfeed = actions::setCrossfeed, autoEqProfile = state.autoEqProfile, onAutoEqChange = actions::setAutoEqProfile) } }
                PlayerModal.VOLUME -> SitaraSheet({ dismiss(PlayerModal.VOLUME) }) { _ -> SongVolume(state, actions) }
                PlayerModal.SIGNAL_PATH -> state.signalPath?.let { AudioPipelineSheet(it, actions::togglePureBypass, { modal = PlayerModal.EQUALISER }) { dismiss(PlayerModal.SIGNAL_PATH) } }
                null -> Unit
            }
        }
    }
}

@Composable private fun PlayingPage(state: PlayerUiState, theme: ArtworkTheme, actions: PlayerActions, artworkModifier: Modifier, onLyrics: () -> Unit, onQueue: () -> Unit, onSignalPath: (() -> Unit)?, onArtist: (String) -> Unit, onMore: () -> Unit, onTuning: () -> Unit, onSleepTimer: () -> Unit) {
    val heading: @Composable () -> Unit = { TrackHeading(state, onArtist = onArtist, onLike = actions::toggleLike, onMore = onMore) }
    val preview = remember(state.lyrics, state.positionMs, state.lyricsOffsetMs) { val f = (state.lyrics as? LyricsState.Found)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() } ?: return@remember null; f.lines.getOrNull(LyricsCursor.activeLineIndex(f, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0))?.text?.takeIf { it.isNotBlank() } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val h = maxHeight
        if (maxWidth > h) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtworkStage(state, theme, artworkModifier, Modifier.weight(1f).fillMaxSize())
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, bottom = 12.dp)) { heading(); Spacer(Modifier.height(6.dp)); PlayerControls(state, actions, onTuning = onTuning, onSleepTimer = onSleepTimer, onQueue = onQueue, onSignalPath = onSignalPath); if (preview != null) InlineLyricStrip(preview, onLyrics) }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                Column(Modifier.heightIn(min = h).padding(horizontal = 20.dp, vertical = 10.dp)) { ArtworkStage(state, theme, artworkModifier, Modifier.fillMaxWidth().weight(1f)); Spacer(Modifier.height(10.dp)); heading(); Spacer(Modifier.height(6.dp)); PlayerControls(state, actions, onTuning = onTuning, onSleepTimer = onSleepTimer, onQueue = onQueue, onSignalPath = onSignalPath); if (preview != null) InlineLyricStrip(preview, onLyrics) }
            }
        }
    }
}

@Composable private fun InlineLyricStrip(line: String, onOpenLyrics: () -> Unit) = LocalReducedMotion.current.let { red ->
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.padding(top = 8.dp).fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(0.5.dp).background(ink.copy(0.10f)))
        Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = SitaraSpacing.TouchTarget).tactilePressScale(0.985f).clickable(role = Role.Button, onClick = onOpenLyrics).padding(horizontal = 4.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AnimatedContent(line, transitionSpec = { SitaraMotion.orReduced<Float>(red, SitaraMotion.fade<Float>(220)).let { fadeIn(it) togetherWith fadeOut(it) } }, modifier = Modifier.weight(1f), label = "inlineLyric") { Text(it, color = ink.copy(0.84f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) }
            Icon(SitaraIcons.ChevronRight, null, tint = ink.copy(0.52f), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable private fun ArtworkStage(state: PlayerUiState, theme: ArtworkTheme, artworkModifier: Modifier, modifier: Modifier) {
    val track = state.track ?: return; val red = LocalReducedMotion.current; val wash = LocalArtworkWash.current; val energy = LocalAudioEnergy.current
    val tint = animateArtworkColor(theme.accent, "sleeve glow")
    val spinDeg = if (state.playerArtStyle == PlayerArtStyle.VINYL && state.isPlaying && !red) {
        rememberInfiniteTransition(label = "vinylSpin").animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), AnimRepeatMode.Restart), "vinylAngle").value
    } else {
        0f
    }
    val targetScale = when {
        state.playerArtStyle == PlayerArtStyle.FLOATING_SLEEVE -> if (state.isPlaying) 0.94f else 0.88f
        state.isPlaying -> 1f
        else -> 0.90f
    }
    val scale by animateFloatAsState(targetScale, SitaraMotion.orReduced(red, spring(0.72f, 280f)), label = "artScale")
    val recoil = remember { Animatable(0f) }; LaunchedEffect(track.id, red) { if (!red) { recoil.snapTo(1f); recoil.animateTo(0f, spring(0.68f, 300f)) } else recoil.snapTo(0f) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val boxSize = minOf(maxWidth, maxHeight, 440.dp)
        val stageMod = Modifier.size(boxSize).graphicsLayer {
            val r = recoil.value; val p = if (state.isPlaying && !red) energy().coerceIn(0f, 1f) * 0.014f else 0f
            val s = scale * (1f - 0.03f * r + p); scaleX = s; scaleY = s; rotationY = if (!red) 5.5f * r else 0f; cameraDistance = 14f * density
        }
        when (state.playerArtStyle) {
            PlayerArtStyle.VINYL -> Box(stageMod, contentAlignment = Alignment.Center) {
                val discSize = boxSize * 0.92f
                Box(Modifier.size(discSize).then(if (wash && !red) Modifier.artworkChromaticGlow(tint, 500.dp, 0.56f) else Modifier).graphicsLayer { rotationZ = spinDeg }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f); val outer = size.minDimension / 2f
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF1F222C), Color(0xFF0A0B0F)), c, outer), outer, c)
                        for (g in 1..11) {
                            val r = outer * (0.52f + g * 0.041f)
                            if (r < outer * 0.98f) drawCircle(Color.White.copy(if (g % 3 == 0) 0.08f else 0.035f), r, c, style = Stroke(0.7.dp.toPx()))
                        }
                        drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(0.20f), Color.Transparent)), 28f, 52f, false, Offset(outer * 0.22f, outer * 0.22f), Size(outer * 1.56f, outer * 1.56f), style = Stroke(outer * 0.34f))
                        drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(0.14f), Color.Transparent)), 208f, 52f, false, Offset(outer * 0.22f, outer * 0.22f), Size(outer * 1.56f, outer * 1.56f), style = Stroke(outer * 0.34f))
                        drawCircle(Color.White.copy(0.24f), outer - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                    }
                    ArtworkImage(track.artwork, artworkModifier.fillMaxSize(0.46f).border(1.2.dp, Color.White.copy(0.28f), CircleShape), cornerRadius = 500.dp)
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF0B0C10)).border(1.dp, Color.White.copy(0.42f), CircleShape))
                }
            }
            PlayerArtStyle.FLOATING_SLEEVE -> {
                val shape = RoundedCornerShape(SitaraRadius.Artwork)
                val rim = Brush.linearGradient(0f to Color.White.copy(0.18f), 0.5f to Color.White.copy(0.06f), 1f to tint.copy(0.18f))
                Box(stageMod.then(if (wash && !red) Modifier.artworkChromaticGlow(tint, SitaraRadius.Artwork, 0.55f) else Modifier).shadow(16.dp, shape, clip = false, ambientColor = Color.Black.copy(0.45f), spotColor = Color.Black.copy(0.55f)).clip(shape).border(0.5.dp, rim, shape)) {
                    ArtworkImage(track.artwork, artworkModifier.fillMaxSize(), cornerRadius = SitaraRadius.Artwork)
                }
            }
            PlayerArtStyle.FULL_BLEED -> {
                val shape = RoundedCornerShape(SitaraRadius.Artwork)
                Box(stageMod.then(if (wash && !red) Modifier.artworkChromaticGlow(tint, SitaraRadius.Artwork, 0.44f) else Modifier).shadow(14.dp, shape, clip = false, ambientColor = Color.Black.copy(0.42f), spotColor = Color.Black.copy(0.52f)).clip(shape).border(0.5.dp, Color.White.copy(0.08f), shape)) {
                    ArtworkImage(track.artwork, artworkModifier.fillMaxSize(), cornerRadius = SitaraRadius.Artwork)
                    Box(Modifier.fillMaxWidth().height(56.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(0.32f))))
                }
            }
        }
    }
}

@Composable private fun TrackHeading(state: PlayerUiState, modifier: Modifier = Modifier, compact: Boolean = false, onQueue: (() -> Unit)? = null, onArtist: ((String) -> Unit)? = null, onLike: (() -> Unit)? = null, onMore: (() -> Unit)? = null) {
    val track = state.track ?: return; val ink = MaterialTheme.colorScheme.onSurface; val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (compact) { ArtworkImage(track.artwork, Modifier.size(38.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(track.title, Modifier.semantics { heading() }, color = ink, style = if (compact) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            val openArtist = stringResource(R.string.player_open_artist); val link = if (onArtist != null && track.artistId != null) Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist) { onArtist(track.artistId!!) } else Modifier
            Text(track.artist, color = mutedInk, style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = link)
        }
        if (onLike != null) GlassIconButton(if (state.liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, stringResource(if (state.liked) R.string.player_unlike else R.string.player_like), onLike, tint = if (state.liked) MaterialTheme.colorScheme.primary else ink)
        if (onQueue != null) GlassIconButton(SitaraIcons.Queue, stringResource(R.string.player_open_queue), onQueue, tint = ink)
        if (onMore != null) GlassIconButton(SitaraIcons.More, stringResource(R.string.player_more_options), onMore, tint = ink)
    }
}

@Composable private fun LyricsPanel(state: PlayerUiState, actions: PlayerActions, onMore: () -> Unit, onTuning: () -> Unit, onSleepTimer: () -> Unit, onQueue: () -> Unit, onSignalPath: (() -> Unit)?) {
    var sel by remember(state.lyrics) { mutableStateOf<IntRange?>(null) }; var share by remember(state.lyrics) { mutableStateOf(false) }; val found = state.lyrics as? LyricsState.Found
    val translit = remember(found?.lyrics, state.showTransliteration) { if (state.showTransliteration && found != null) found.lyrics.lines.map { LyricsTransliterator.transliterateLine(it.text) } else null }
    val startShare = { if (found != null) { val a = LyricsCursor.activeLineIndex(found.lyrics, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0); sel = a..a } }
    val ink = MaterialTheme.colorScheme.onSurface
    val view: @Composable (Modifier) -> Unit = { m -> LyricsPage(state.lyrics, state.lyricsSources, state.positionMs, ink, actions::seekTo, actions::retryLyrics, m, state.translatedLines, sel, { sel = it }, { share = true }, state.lyricsOffsetMs, translit) }
    val picked = sel; if (share && found != null && picked != null && state.track != null) LyricShareSheet(found.lyrics.lines.slice(picked).map { it.text }, state.track, stringResource(R.string.player_lyrics_credit, listOfNotNull(found.lyrics.source, found.lyrics.licensor).joinToString(" · ")), state.showTransliteration) { share = false; sel = null }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxWidth > maxHeight) {
            Row(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f)) { TrackHeading(state, Modifier.padding(vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore); LyricsToolbar(state, actions, startShare); view(Modifier.weight(1f)) }
                PlayerControls(state, actions, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = 24.dp, top = 8.dp), onTuning, onSleepTimer, onQueue, onSignalPath)
            }
        } else {
            Column(Modifier.fillMaxSize()) {
                TrackHeading(state, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), compact = true, onLike = actions::toggleLike, onMore = onMore); LyricsToolbar(state, actions, startShare, Modifier.padding(horizontal = 20.dp)); view(Modifier.weight(1f)); PlayerControls(state, actions, Modifier.padding(horizontal = 20.dp, vertical = 4.dp), compact = true)
            }
        }
    }
}

@Composable internal fun bandLabel(band: Int) = EqualiserSettings.BAND_CENTRES_HZ[band].let { hz -> if (hz >= 1_000) stringResource(R.string.player_band_khz, (hz / 1_000).roundToInt()) else stringResource(R.string.player_band_hz, hz.toInt()) }
@Composable private fun bandShortLabel(band: Int) = EqualiserSettings.BAND_CENTRES_HZ[band].let { hz -> if (hz >= 1_000) stringResource(R.string.player_band_short_khz, (hz / 1_000).roundToInt()) else "${hz.toInt()}" }
@Composable internal fun decibelLabel(db: Int) = when { db > 0 -> stringResource(R.string.player_db_boost, db); db < 0 -> stringResource(R.string.player_db_cut, -db); else -> stringResource(R.string.player_db_zero) }
@Composable fun equaliserSummary(equaliser: EqualiserSettings, systemEqualiser: Boolean) = when { equaliser.systemActive(systemEqualiser) -> stringResource(R.string.player_phone_equaliser); !equaliser.enabled -> stringResource(R.string.player_state_off); else -> equaliser.preset?.displayName() ?: stringResource(R.string.player_custom) }

@Composable fun EqualiserScreen(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, onBack: () -> Unit, contentPadding: PaddingValues = PaddingValues(), autoEqProfile: String? = null, onAutoEqChange: (String?) -> Unit = {}) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(bottom = 32.dp).testTag("equaliser-content")) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.player_back), onBack, Modifier.padding(start = 12.dp, top = 0.dp)); LargeTitle(stringResource(R.string.player_equaliser)); EqualiserPanel(equaliser, systemEqualiser, onChange, onOpenSystemEqualiser, autoEqProfile = autoEqProfile, onAutoEqChange = onAutoEqChange) }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun EqualiserPanel(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, modifier: Modifier = Modifier, crossfeed: CrossfeedMode = CrossfeedMode.OFF, onCrossfeed: (CrossfeedMode) -> Unit = {}, autoEqProfile: String? = null, onAutoEqChange: (String?) -> Unit = {}) {
    val activeAutoEq = AutoEqProfile.entries.firstOrNull { it.name == autoEqProfile }
    var pickingAutoEq by rememberSaveable { mutableStateOf(false) }
    val summary = when {
        !equaliser.enabled -> stringResource(R.string.player_equaliser_off_summary)
        activeAutoEq != null -> activeAutoEq.label
        else -> equaliser.preset?.displayName() ?: stringResource(R.string.player_custom)
    }
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    val hairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
    Column(modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter)) {
        if (systemEqualiser) SwitchRow(stringResource(R.string.player_use_phone_equaliser), stringResource(R.string.player_use_phone_equaliser_summary), equaliser.useSystem) { onChange(equaliser.copy(useSystem = it)) }
        if (equaliser.systemActive(systemEqualiser)) {
            PillButton(stringResource(R.string.player_open_phone_equaliser), onOpenSystemEqualiser, Modifier.padding(top = 8.dp))
        } else {
            SwitchRow(stringResource(R.string.player_equaliser_enable), summary, equaliser.enabled) { onChange(equaliser.copy(enabled = it)) }
            Row(Modifier.fillMaxWidth().horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 32.dp).horizontalScroll(rememberScrollState()).padding(top = 2.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EqualiserPreset.entries.forEach { ChoicePill(it.displayName(), equaliser.enabled && activeAutoEq == null && equaliser.preset == it) { onAutoEqChange(null); onChange(equaliser.withPreset(it)) } }
            }
            Row(
                Modifier.padding(top = 4.dp).fillMaxWidth().defaultMinSize(minHeight = 48.dp)
                    .clip(RoundedCornerShape(SitaraRadius.Tile))
                    .background(if (dark) SitaraColors.ObsidianElevated else Color.White)
                    .border(0.5.dp, hairline, RoundedCornerShape(SitaraRadius.Tile))
                    .clickable(role = Role.Button) { pickingAutoEq = true }
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.player_autoeq_profiles), style = MaterialTheme.typography.titleSmall, color = c.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(activeAutoEq?.label ?: stringResource(R.string.player_state_off), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(SitaraIcons.ChevronRight, null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.alpha(if (equaliser.enabled) 1f else 0.38f)) {
                EqualiserResponseCurve(equaliser.bandsDb, equaliser.preampDb, equaliser.enabled, Modifier.padding(top = 4.dp))
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    val unifiedRow = maxWidth >= 310.dp && fontScale < 1.5f
                    val perRow = if (unifiedRow) EqualiserSettings.BAND_COUNT else EqualiserSettings.BAND_COUNT / 2
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        (0 until EqualiserSettings.BAND_COUNT).chunked(perRow).forEach { bands ->
                            Row(Modifier.fillMaxWidth()) {
                                bands.forEach { b ->
                                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(if (unifiedRow) "${equaliser.bandsDb[b]}" else decibelLabel(equaliser.bandsDb[b]), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.onSurface, maxLines = 1, softWrap = false, modifier = Modifier.clearAndSetSemantics {})
                                        Fader(equaliser.bandsDb[b], { onAutoEqChange(null); onChange(equaliser.withBand(b, it)) }, bandLabel(b), true, Modifier.height(140.dp))
                                        Text(if (unifiedRow) bandShortLabel(b) else bandLabel(b), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, softWrap = false, textAlign = TextAlign.Center, modifier = Modifier.clearAndSetSemantics {})
                                    }
                                }
                            }
                        }
                    }
                }
                val preamp = stringResource(R.string.player_preamp); SliderHeading(preamp, decibelLabel(equaliser.preampDb)); Fader(equaliser.preampDb, { onAutoEqChange(null); onChange(equaliser.withPreamp(it)) }, preamp, false, Modifier.fillMaxWidth().height(32.dp))
                PercentSlider(stringResource(R.string.player_spatial_width), equaliser.spatialWidth, "spatial-width-slider", Modifier) { onChange(equaliser.withSpatialWidth(it)) }
                PercentSlider(stringResource(R.string.player_bass_warmth), equaliser.bassWarmth, "bass-warmth-slider", Modifier) { onChange(equaliser.withBassWarmth(it)) }
                Text(stringResource(R.string.player_spatial_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(top = 0.dp, bottom = 4.dp))
            }
            SliderHeading(stringResource(R.string.player_crossfeed), crossfeed.displayName(), Modifier.padding(top = 28.dp))
            Text(stringResource(R.string.player_crossfeed_description), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.padding(bottom = 8.dp))
            Row(Modifier.fillMaxWidth().horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 20.dp).horizontalScroll(rememberScrollState()).padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CrossfeedMode.entries.forEach { ChoicePill(it.displayName(), crossfeed == it) { onCrossfeed(it) } }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.player_preamp_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 12.dp))
                if (equaliser.preampDb != 0 || equaliser.bandsDb.any { it != 0 } || equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f || autoEqProfile != null) PillButton(stringResource(R.string.player_reset), { onAutoEqChange(null); onChange(equaliser.reset()) }, primary = false)
            }
        }
    }
    if (pickingAutoEq) {
        SitaraSheet({ pickingAutoEq = false }) { close ->
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
                Text(stringResource(R.string.player_autoeq_profiles), style = MaterialTheme.typography.titleLarge, color = c.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
                Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).selectable(autoEqProfile == null, role = Role.RadioButton) { close { onAutoEqChange(null); onChange(equaliser.withPreset(EqualiserPreset.FLAT)) } }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.player_state_off), style = MaterialTheme.typography.bodyLarge, color = c.onSurface, modifier = Modifier.weight(1f))
                    if (autoEqProfile == null) Icon(SitaraIcons.Check, null, tint = c.primary)
                }
                AutoEqProfile.entries.forEach { prof ->
                    val sel = autoEqProfile == prof.name
                    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).selectable(sel, role = Role.RadioButton) { close { onAutoEqChange(prof.name); onChange(equaliser.copy(enabled = true, useSystem = false, bandsDb = prof.bandsDb, preampDb = prof.preampDb)) } }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
                        Text(prof.label, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, modifier = Modifier.weight(1f))
                        if (sel) Icon(SitaraIcons.Check, null, tint = c.primary)
                    }
                }
            }
        }
    }
}

@Composable private fun EqualiserResponseCurve(bandsDb: List<Int>, preampDb: Int, enabled: Boolean, modifier: Modifier = Modifier) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val shape = RoundedCornerShape(SitaraRadius.Tile); val accent = if (enabled) c.primary else c.onSurfaceVariant
    val hairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
    Column(modifier.fillMaxWidth().height(70.dp).clip(shape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).border(0.5.dp, hairline, shape).padding(horizontal = 12.dp, vertical = 6.dp).clearAndSetSemantics {}) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.width(28.dp).fillMaxHeight(), Alignment.CenterStart) {
                Text(stringResource(R.string.player_db_zero), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"), color = c.onSurfaceVariant.copy(0.80f))
            }
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                val maxDb = EqualiserSettings.MAX_GAIN_DB.toFloat().coerceAtLeast(1f)
                val cy = size.height * 0.5f
                fun yFor(db: Float): Float = cy - (db.coerceIn(-maxDb, maxDb) / maxDb) * (size.height * 0.44f)
                listOf(maxDb * 0.5f, 0f, -maxDb * 0.5f).forEach { ref ->
                    val y = yFor(ref)
                    drawLine(c.onSurface.copy(if (ref == 0f) 0.24f else 0.08f), Offset(0f, y), Offset(size.width, y), if (ref == 0f) 0.9.dp.toPx() else 0.5.dp.toPx())
                }
                val pts = bandsDb.indices.map { i ->
                    val x = if (bandsDb.size > 1) (i.toFloat() / (bandsDb.size - 1)) * size.width else size.width * 0.5f
                    Offset(x, yFor(bandsDb[i].toFloat() + preampDb * 0.35f))
                }
                if (pts.isEmpty()) return@Canvas
                for (pt in pts) drawLine(c.onSurface.copy(0.06f), Offset(pt.x, 0f), Offset(pt.x, size.height), 0.5.dp.toPx())
                val curve = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val p0 = pts[i]; val p1 = pts[i + 1]; val mx = (p0.x + p1.x) * 0.5f
                        cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y)
                    }
                }
                val fill = Path().apply {
                    addPath(curve); lineTo(pts.last().x, cy); lineTo(pts.first().x, cy); close()
                }
                drawPath(fill, Brush.verticalGradient(0f to accent.copy(0.18f), 1f to Color.Transparent))
                drawPath(curve, accent, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                pts.forEach { pt -> drawCircle(accent, 2.5.dp.toPx(), pt) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(0, 3, 5, 7, 9).forEach { band ->
                Text(bandShortLabel(band), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"), color = c.onSurfaceVariant.copy(0.75f), maxLines = 1)
            }
        }
    }
}

@Composable private fun SheetColumn(title: String, trailing: @Composable () -> Unit = {}, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); trailing() }
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }

@Composable private fun PercentSlider(label: String, value: Float, tag: String, headingMod: Modifier, onChange: (Float) -> Unit) {
    val pct = stringResource(R.string.player_percent, (value * 100f).roundToInt()); SliderHeading(label, pct, headingMod)
    Slider(value, { onChange((it * 20f).roundToInt() / 20f) }, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label; stateDescription = pct }, valueRange = 0f..1f, steps = 0, colors = accentSlider())
}

@Composable private fun Fader(db: Int, onChange: (Int) -> Unit, label: String, vertical: Boolean, modifier: Modifier) = MaterialTheme.colorScheme.let { c ->
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl; val max = EqualiserSettings.MAX_GAIN_DB; val value = decibelLabel(db)
    val dark = c.background.luminance() < 0.5f
    Box(modifier, Alignment.Center) {
        Slider(db.toFloat(), { it.roundToInt().let { p -> if (p != db) onChange(p) } }, (if (vertical) Modifier.fillMaxHeight().vertical() else Modifier.fillMaxWidth()).semantics { contentDescription = label; stateDescription = value }, valueRange = -max.toFloat()..max.toFloat(), steps = 2 * max - 1, colors = transparentSliderColors())
        Canvas(Modifier.matchParentSize()) {
            val ins = 12.dp.toPx(); val (low, high) = when { vertical -> Offset(size.width / 2f, size.height - ins) to Offset(size.width / 2f, ins); rtl -> Offset(size.width - ins, size.height / 2f) to Offset(ins, size.height / 2f); else -> Offset(ins, size.height / 2f) to Offset(size.width - ins, size.height / 2f) }
            val ctr = lerp(low, high, 0.5f); val thumb = lerp(low, high, (db + max) / (2f * max)); val across = if (vertical) Offset(5.dp.toPx(), 0f) else Offset(0f, 5.dp.toPx())
            drawLine(c.onSurface.copy(0.14f), low, high, 3.dp.toPx(), StrokeCap.Round)
            drawLine(c.onSurfaceVariant.copy(0.45f), ctr - across, ctr + across, 1.dp.toPx(), StrokeCap.Round)
            if (db != 0) drawLine(c.primary, ctr, thumb, 3.dp.toPx(), StrokeCap.Round)
            val kw = if (vertical) 16.dp.toPx() else 10.dp.toPx(); val kh = if (vertical) 10.dp.toPx() else 16.dp.toPx()
            val topLeft = Offset(thumb.x - kw * 0.5f, thumb.y - kh * 0.5f); val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            drawRoundRect(if (db != 0) c.primary else c.surfaceContainerHighest, topLeft, Size(kw, kh), cr)
            drawRoundRect(if (dark) Color.White.copy(0.24f) else Color.Black.copy(0.18f), topLeft, Size(kw, kh), cr, style = Stroke(0.6.dp.toPx()))
        }
    } }
private fun Modifier.vertical() = graphicsLayer { rotationZ = 270f; transformOrigin = TransformOrigin(0f, 0f) }.layout { m, c -> val p = m.measure(Constraints(c.minHeight, c.maxHeight, c.minWidth, c.maxWidth)); layout(p.height, p.width) { p.place(-p.width, 0) } }
@Composable private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; SitaraSwitch(checked) }
internal fun speedLabel(speed: Float) = String.format(Locale.ROOT, "%.2f", speed).trimEnd('0').trimEnd('.') + "×"
@Composable internal fun pitchLabel(semitones: Int) = when { semitones == 0 -> stringResource(R.string.player_original_key); semitones > 0 -> pluralStringResource(R.plurals.player_pitch_up, semitones, semitones); else -> pluralStringResource(R.plurals.player_pitch_down, abs(semitones), abs(semitones)) }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SpeedAndPitch(tuning: PlaybackTuning, actions: PlayerActions, vocalCut: Float = 0f, onVocalCut: (Float) -> Unit = {}, loopRange: LoopRange? = null, durationMs: Long = 0L, onMarkA: () -> Unit = {}, onMarkB: () -> Unit = {}, onClearLoop: () -> Unit = {}) {
    val sn = stringResource(R.string.player_speed); val pn = stringResource(R.string.player_pitch); val pitch = pitchLabel(tuning.semitones); val speed = speedLabel(tuning.speed)
    SheetColumn(stringResource(R.string.player_speed_and_pitch), { if (!tuning.isDefault) PillButton(stringResource(R.string.player_reset), actions::resetTuning, primary = false) }) {
        SliderHeading(sn, speed); Slider(tuning.speed, actions::setSpeed, Modifier.semantics { contentDescription = sn; stateDescription = speed }, valueRange = PlaybackTuning.MIN_SPEED..PlaybackTuning.MAX_SPEED, steps = ((PlaybackTuning.MAX_SPEED - PlaybackTuning.MIN_SPEED) * PlaybackTuning.SPEED_STEPS_PER_UNIT).roundToInt() - 1, colors = accentSlider())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { ChoicePill(speedLabel(it), tuning.speed == it) { actions.setSpeed(it) } } }
        SliderHeading(pn, pitch, Modifier.padding(top = 16.dp)); Slider(tuning.semitones.toFloat(), { actions.setPitch(it.roundToInt()) }, Modifier.semantics { contentDescription = pn; stateDescription = pitch }, valueRange = -PlaybackTuning.MAX_SEMITONES.toFloat()..PlaybackTuning.MAX_SEMITONES.toFloat(), steps = 2 * PlaybackTuning.MAX_SEMITONES - 1, colors = accentSlider())
        PercentSlider(stringResource(R.string.player_vocal_cut), vocalCut, "vocal-cut-slider", Modifier.padding(top = 12.dp), onVocalCut)
        Text(stringResource(R.string.player_vocal_cut_description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (durationMs > 0L || loopRange != null) {
            SliderHeading(stringResource(R.string.player_loop_ab), if (loopRange != null) stringResource(R.string.player_loop_active, formatDuration(loopRange.startMs), formatDuration(loopRange.endMs)) else stringResource(R.string.player_state_off), Modifier.padding(top = 12.dp))
            FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { PillButton(stringResource(R.string.player_loop_set_a), onMarkA, primary = loopRange == null); PillButton(stringResource(R.string.player_loop_set_b), onMarkB, primary = false); if (loopRange != null) PillButton(stringResource(R.string.player_loop_clear), onClearLoop, primary = false) }
        }
        Text(stringResource(R.string.player_tuning_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 10.dp))
    } }

@Composable internal fun SliderHeading(label: String, value: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable internal fun accentSlider() = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
@Composable internal fun ChoicePill(label: String, selected: Boolean, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c -> Box(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clip(CircleShape).background(if (selected) c.primary else c.surfaceContainerHigh).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) c.onPrimary else c.onSurface) } }
@Composable internal fun SleepTimerSheet(status: SleepTimerStatus, actions: PlayerActions, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close -> SleepTimerOptions(status, actions, close) }

@OptIn(ExperimentalLayoutApi::class)
@Composable fun SleepTimerOptions(status: SleepTimerStatus, actions: PlayerActions, close: (action: () -> Unit) -> Unit) {
    var custom by rememberSaveable { mutableIntStateOf(20) }; val customLabel = minutesLabel(custom); val c = MaterialTheme.colorScheme
    SheetColumn(stringResource(R.string.player_sleep_timer)) {
        if (status != SleepTimerStatus.Off) {
            Text(status.describe(), style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"), color = c.primary, modifier = Modifier.padding(top = 12.dp))
            FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { if (status is SleepTimerStatus.Counting) { PillButton(stringResource(R.string.player_extend_minutes, 5), { actions.extendSleepTimer(5) }, primary = false); PillButton(stringResource(R.string.player_extend_minutes, 15), { actions.extendSleepTimer(15) }, primary = false) }; PillButton(stringResource(R.string.player_turn_off), { close(actions::cancelSleepTimer) }) }
        }
        Text(stringResource(R.string.player_pause_after), style = MaterialTheme.typography.titleMedium, color = c.onSurface, modifier = Modifier.padding(top = 24.dp, bottom = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf(15, 30, 45, 60).forEach { m -> PillButton(minutesLabel(m), { close { actions.startSleepTimer(m) } }, primary = false) }; PillButton(stringResource(R.string.player_end_of_song), { close(actions::sleepAtEndOfTrack) }, primary = false) }
        SliderHeading(stringResource(R.string.player_custom), customLabel, Modifier.padding(top = 16.dp)); val cm = stringResource(R.string.player_custom_minutes)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton({ custom = (custom - 1).coerceAtLeast(1) }) { Icon(SitaraIcons.Minus, stringResource(R.string.player_one_minute_less), tint = c.onSurface) }
            Slider(custom.toFloat(), { custom = it.roundToInt() }, Modifier.weight(1f).semantics { contentDescription = cm; stateDescription = customLabel }, valueRange = 1f..180f, colors = accentSlider())
            IconButton({ custom = (custom + 1).coerceAtMost(180) }) { Icon(SitaraIcons.Add, stringResource(R.string.player_one_minute_more), tint = c.onSurface) }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), horizontalArrangement = Arrangement.End) { PillButton(stringResource(R.string.player_start_timer, customLabel), { close { actions.startSleepTimer(custom) } }) }
    }
}

@Composable internal fun PlayerMoreSheet(state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit, onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null, onDismiss: () -> Unit) =
    SitaraSheet(onDismiss) { close -> PlayerMoreOptions(state, { close(onAddToPlaylist) }, { close(onEqualiser) }, { close(onSongVolume) }, onSignalPath?.let { a -> { close(a) } }, onCinemaStage?.let { a -> { close(a) } }) }

@Composable fun PlayerMoreOptions(state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit, onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null) =
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
        listOfNotNull(
            Triple(SitaraIcons.Add, stringResource(R.string.player_add_to_playlist), null) to onAddToPlaylist,
            onSignalPath?.let { Triple(SitaraIcons.SignalPath, stringResource(R.string.player_signal_path), state.signalPath?.compactBadge) to it },
            Triple(SitaraIcons.Equaliser, stringResource(R.string.player_equaliser), equaliserSummary(state.equaliser, state.systemEqualiser)) to onEqualiser,
            Triple(SitaraIcons.Volume, stringResource(R.string.player_song_volume), decibelLabel(state.trimDb)) to onSongVolume,
            onCinemaStage?.let { Triple(SitaraIcons.Cinema, stringResource(R.string.player_cinema_stage), null) to it },
        ).forEach { (meta, onClick) -> Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Icon(meta.first, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Text(meta.second, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); meta.third?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } } }
    }

@Composable fun SongVolume(state: PlayerUiState, actions: PlayerActions) {
    val track = state.track ?: return; val trim = decibelLabel(state.trimDb); val vf = stringResource(R.string.player_volume_for, track.title)
    SheetColumn(stringResource(R.string.player_song_volume), { if (state.trimDb != 0) PillButton(stringResource(R.string.player_reset), { actions.setTrimDb(0) }, primary = false) }, "${track.title} · ${track.artist}") {
        SliderHeading(stringResource(R.string.player_trim), trim, Modifier.padding(top = 12.dp))
        Slider(state.trimDb.toFloat(), { it.roundToInt().let { db -> if (db != state.trimDb) actions.setTrimDb(db) } }, Modifier.semantics { contentDescription = vf; stateDescription = trim }, valueRange = -SongGain.MAX_TRIM_DB.toFloat()..SongGain.MAX_TRIM_DB.toFloat(), steps = 2 * SongGain.MAX_TRIM_DB - 1, colors = accentSlider())
        Text(stringResource(R.string.player_song_volume_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
