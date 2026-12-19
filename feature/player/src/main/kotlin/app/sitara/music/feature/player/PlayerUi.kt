package app.sitara.music.feature.player

import android.app.Activity
import android.content.ContextWrapper
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTheme
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.Inter
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalGlassHaze
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.LyricStyle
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
import app.sitara.music.core.designsystem.TravellingGlassPillRow
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.horizontalFadeEdge
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.designsystem.sitaraColorScheme
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutoEqProfile
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongGain
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.TranslationProblem
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

internal const val WAVEFORM_BARS = 48; internal const val MAX_CARD_LINES = 5; private const val TWO_PI = (2.0 * PI).toFloat()
private enum class PlayerModal { TUNING, SLEEP, MORE, EQUALISER, VOLUME, SIGNAL_PATH }
private val DockShape = RoundedCornerShape(22.dp); private val WideDockShape = RoundedCornerShape(16.dp); private val HeadroomMeterShape = RoundedCornerShape(12.dp)
private val EqTileShape = RoundedCornerShape(SitaraRadius.Tile); private val EqArtworkShape = RoundedCornerShape(SitaraRadius.Artwork)
private val CardFrameShape = RoundedCornerShape(22.dp); private val LightCardShape = RoundedCornerShape(18.dp); private val CoverSmallShape = RoundedCornerShape(10.dp); private val VinylCoverShape = RoundedCornerShape(8.dp)
private val EqRefFractions = floatArrayOf(0.5f, 0f, -0.5f); private val EqFooterBands = intArrayOf(0, 3, 5, 7, 9); private val CardDensity = Density(3f, fontScale = 1f)
private val Paper = Color(0xFFF7F4EF); private val PaperInk = Color(0xFF151515); private val PaperSecondary = Color(0xFF555555)
private val COMMON_LANGUAGES = listOf("en", "bn", "hi", "ur", "ar", "es", "pt", "fr", "de", "it", "tr", "ru", "id", "ja", "ko", "zh-CN")
private val FadingEdgesBrush = Brush.verticalGradient(0f to Color.Transparent, 0.01f to Color.Black, 0.90f to Color.Black, 1f to Color.Transparent)
private val LineStyle = LyricStyle.copy(textDirection = TextDirection.Content)
private val BgVocalStyle = TextStyle(fontFamily = Inter, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val SubBgStyle = BgVocalStyle.copy(fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium)
private val PlainStyle = LineStyle.copy(fontFamily = Inter, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp)
private val TranslitStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val TransStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textDirection = TextDirection.Content)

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
    val sponsorSegments: List<SponsorSegment> = emptyList(), val playerArtStyle: PlayerArtStyle = PlayerArtStyle.FULL_BLEED, val autoEqProfile: String? = null,
)
sealed interface LyricsState { data object Loading : LyricsState; data class Found(val lyrics: Lyrics, val matches: List<LyricsMatch> = listOf(LyricsMatch(lyrics.source.orEmpty(), lyrics))) : LyricsState; data object NotFound : LyricsState; data object Failed : LyricsState }
internal val PlayerUiState.translatedLines: List<String>? get() = (translation as? TranslationState.Translated)?.translation?.lines
sealed interface TranslationState { data object Off : TranslationState; data class Translating(val language: String) : TranslationState; data class Translated(val translation: LyricsTranslation) : TranslationState; data class Failed(val problem: TranslationProblem, val language: String) : TranslationState }
sealed interface SleepTimerStatus { data object Off : SleepTimerStatus; data class Counting(val remainingMs: Long) : SleepTimerStatus; data object EndOfTrack : SleepTimerStatus }
enum class RadioStatus { READY, LOADING, UNAVAILABLE }
enum class LyricCardAspect(val widthDp: Int, val heightDp: Int, val widthPx: Int, val heightPx: Int) { POST(360, 450, 1080, 1350), STORY(360, 640, 1080, 1920) }
enum class LyricCardStyle(val label: String) { ARTWORK("Artwork"), COLOUR("Colour"), LIGHT("Light"), VINYL("Vinyl") }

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
    fun setVocalCut(amount: Float) = Unit; fun setCrossfeed(mode: CrossfeedMode) = Unit; fun setAutoEqProfile(profile: String?) = Unit
    fun markLoopA() = Unit; fun markLoopB() = Unit; fun clearLoop() = Unit; object None : PlayerActions
}

@Suppress("DEPRECATION") internal fun systemBarFlags(flags: Int, darkIcons: Boolean): Int = (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).let { m -> if (darkIcons) flags or m else flags and m.inv() }
@Suppress("DEPRECATION") @Composable internal fun PlayerSystemBars(expanded: Boolean) {
    val view = LocalView.current; val dark = !expanded && MaterialTheme.colorScheme.background.luminance() > 0.5f
    DisposableEffect(view, dark) {
        val decor = generateSequence(view.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window?.decorView
        val orig = decor?.systemUiVisibility ?: 0; if (!view.isInEditMode && decor != null) decor.systemUiVisibility = systemBarFlags(orig, dark)
        onDispose { if (!view.isInEditMode && decor != null) (View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR).let { m -> decor.systemUiVisibility = (decor.systemUiVisibility and m.inv()) or (orig and m) } }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable fun PlayerSheet(state: PlayerUiState, actions: PlayerActions, bottomReserved: Dp, modifier: Modifier = Modifier, initiallyExpanded: Boolean = false, expandRequests: Flow<Unit> = emptyFlow(), collapseRequests: Flow<Unit> = emptyFlow(), initialPage: Int = 0, haze: HazeState? = null, folded: Boolean = false, wide: Boolean = false, navigation: @Composable (accent: Color, folded: Boolean) -> Unit = { _, _ -> }, onDockHeightChanged: (Dp) -> Unit = {}, onArtist: (artistId: String) -> Unit = {}, onAddToPlaylist: (Track) -> Unit = {}, onSaveQueue: (List<Track>) -> Unit = {}) {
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
                    val dockTint = (if (dark) SitaraColors.ObsidianSurface else SitaraColors.AlabasterElevated).let { b -> if (track != null && wash) accent.copy(if (dark) 0.03f else 0.02f).compositeOver(b) else b }.let { t -> if (dark) t.copy(0.98f) else t }
                    val navBottomPadding = (bottomReserved - SitaraSpacing.DockBottom).coerceAtLeast(0.dp)
                    val liftPx = remember(track?.id) { Animatable(0f) }; val maxLiftPx = with(density) { 28.dp.toPx() }; val scope = rememberCoroutineScope()
                    val resetLift = { scope.launch { if (reduced) liftPx.snapTo(0f) else liftPx.animateTo(0f, SitaraMotion.smooth()) } }
                    val dockMeasure = Modifier.testTag("playback-dock").onSizeChanged { onDockHeightChanged(with(density) { it.height.toDp() }) }
                    val liftLayer = Modifier.graphicsLayer { val l = liftPx.value; translationY = l; val s = 1f + 0.015f * (-l / maxLiftPx.coerceAtLeast(1f)).coerceIn(0f, 1f); scaleX = s; scaleY = s }
                    val mini: @Composable (Modifier) -> Unit = { p -> if (track != null) MiniPlayer(state, actions, coverMod, if (wide) false else folded, p.tactilePressScale(1.015f).pointerInput(track.id) { var dx = 0f; var dy = 0f; detectDragGestures(onDragStart = { dx = 0f; dy = 0f }, onDragCancel = { resetLift() }, onDragEnd = { val th = 48.dp.toPx(); when { abs(dx) > th && abs(dx) > abs(dy) -> { resetLift(); if (dx < 0) currentActions.next() else currentActions.previous() }; dy < -th -> { scope.launch { liftPx.snapTo(0f) }; expanded = true }; else -> resetLift() } }) { ch, d -> ch.consume(); dx += d.x; dy += d.y; if (!reduced && dy < 0f && abs(dy) > abs(dx) * 0.5f) { val pull = -dy; scope.launch { liftPx.snapTo(-maxLiftPx * pull / (pull + maxLiftPx * 2f)) } } } }) { expanded = true } }
                    val resize = SitaraMotion.orReduced<IntSize>(reduced, SitaraMotion.smooth()); val railHairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
                    if (wide) {
                        Box(Modifier.align(Alignment.CenterStart).fillMaxHeight().width(84.dp).drawBehind { drawRect(if (dark) SitaraColors.ObsidianSurface.copy(0.96f) else SitaraColors.AlabasterSurface.copy(0.96f)); val x = if (layoutDirection == LayoutDirection.Rtl) 0f else size.width; drawLine(railHairline, Offset(x, 0f), Offset(x, size.height), 0.5.dp.toPx()) }.statusBarsPadding().navigationBarsPadding().testTag("navigation-rail")) { navigation(accent, false) }
                        if (track != null) GlassSurface(Modifier.align(Alignment.BottomEnd).padding(end = SitaraSpacing.Gutter, bottom = bottomReserved).widthIn(300.dp, 380.dp).then(liftLayer).animateContentSize(resize), haze = haze, shape = WideDockShape, tint = dockTint, elevated = true) { mini(dockMeasure) }
                    } else {
                        Box(dockMeasure.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp).padding(bottom = navBottomPadding)) {
                            val isFoldedDock = folded && track != null
                            GlassSurface(Modifier.fillMaxWidth().then(if (isFoldedDock) Modifier.graphicsLayer { translationY = liftPx.value } else Modifier).animateContentSize(resize), haze = haze, shape = DockShape, tint = dockTint, elevated = true) {
                                if (isFoldedDock) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { navigation(accent, true); mini(Modifier.weight(1f)) }
                                } else {
                                    Column(Modifier.fillMaxWidth()) { if (track != null) { Box(Modifier.fillMaxWidth().then(liftLayer)) { mini(Modifier) }; HorizontalDivider(thickness = 0.5.dp, color = railHairline) }; navigation(accent, false) }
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
            if (state.failed) { IconButton(actions::retryPlayback, Modifier.size(48.dp)) { Icon(SitaraIcons.Retry, stringResource(R.string.player_try_again), tint = ink) }; IconButton(actions::next, Modifier.size(48.dp)) { Icon(SitaraIcons.Next, stringResource(R.string.player_skip_to_next), tint = ink) } } else { IconButton(actions::togglePlay, Modifier.size(48.dp)) { Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play), tint = ink) }; if (!folded) IconButton(actions::next, Modifier.size(48.dp)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = ink.copy(0.84f), modifier = Modifier.size(20.dp)) } }
        }
        val f = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.5.dp).clip(CircleShape).background(if (c.background.luminance() < 0.5f) Color.White.copy(0.08f) else ink.copy(0.08f))) { Box(Modifier.fillMaxWidth(f).height(1.5.dp).clip(CircleShape).background(c.primary)) }
    }
}

@Composable internal fun PlayerControls(state: PlayerUiState, actions: PlayerActions, modifier: Modifier = Modifier, onTuning: (() -> Unit)? = null, onSleepTimer: (() -> Unit)? = null, onQueue: (() -> Unit)? = null, onSignalPath: (() -> Unit)? = null, compact: Boolean = false) = Column(modifier) {
    val ink = MaterialTheme.colorScheme.onSurface; val signal = if (compact) null else onSignalPath
    if (state.waveformScrubber) WaveformScrubber(state, actions, signal) else Scrubber(state, actions, signal, compact)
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
@Composable private fun UtilityIconButton(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) = IconButton(onClick, modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(0.88f)) { Icon(icon, label, tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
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
    segments.forEach { seg -> if (seg.endMs > seg.startMs) { val tag = seg.category.name.uppercase(); val col = when { "SPONSOR" in tag -> Color(0xFF4ADE80); "INTRO" in tag -> Color(0xFF38BDF8); "OUTRO" in tag -> Color(0xFFC084FC); else -> SitaraColors.DspGold }; drawLine(col.copy(0.76f), Offset(lerpX(startX, endX, (seg.startMs.toFloat() / duration).coerceIn(0f, 1f)), cy), Offset(lerpX(startX, endX, (seg.endMs.toFloat() / duration).coerceIn(0f, 1f)), cy), (strokePx * 1.15f).coerceAtLeast(3.dp.toPx()), StrokeCap.Round) } }
}

@Composable private fun ScrubberFrame(state: PlayerUiState, actions: PlayerActions, height: Dp, onSignalPath: (() -> Unit)?, sliderPadH: Dp = 0.dp, boxModifier: Modifier = Modifier, trackContent: @Composable BoxScope.(v: Float, dur: Long, seekable: Boolean, dragging: Boolean, widthPx: Float, rtl: Boolean) -> Unit) {
    val tid = state.track?.id; var dragging by remember(tid) { mutableStateOf(false) }; var dragValue by remember(tid) { mutableFloatStateOf(0f) }; val dur = state.durationMs.coerceAtLeast(0)
    val v = when { dragging -> dragValue; dur > 0 -> (state.positionMs.toFloat() / dur).coerceIn(0f, 1f); else -> 0f }; val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl; val seekable = dur > 0 && !state.failed
    val label = stringResource(R.string.player_seek); var widthPx by remember { mutableFloatStateOf(1f) }
    Box(boxModifier.fillMaxWidth().height(height).onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }) {
        trackContent(v, dur, seekable, dragging, widthPx, rtl)
        Slider(v, { dragging = true; dragValue = it }, Modifier.fillMaxWidth().then(if (sliderPadH > 0.dp) Modifier.padding(horizontal = sliderPadH) else Modifier).height(height).semantics { contentDescription = label }, enabled = seekable, onValueChangeFinished = { if (dragging && dur > 0) actions.seekTo((dragValue * dur).toLong()); dragging = false }, colors = transparentSliderColors())
    }
    ScrubberTimes(state, v, dur, onSignalPath)
}
@Composable private fun Scrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null, compact: Boolean = false) {
    val ink = MaterialTheme.colorScheme.onSurface; val accent = MaterialTheme.colorScheme.primary; val red = LocalReducedMotion.current
    ScrubberFrame(state, actions, if (compact) 30.dp else 32.dp, onSignalPath) { v, dur, seekable, dragging, _, rtl ->
        val th by animateDpAsState(if (dragging) 10.dp else 5.dp, SitaraMotion.orReduced(red, spring(0.62f, 420f)), label = "scrubber")
        Canvas(Modifier.fillMaxSize()) {
            val ins = 6.dp.toPx(); val s = if (rtl) size.width - ins else ins; val e = if (rtl) ins else size.width - ins; val cy = size.height / 2f; val t = lerpX(s, e, v); val px = th.toPx()
            drawLoopMarkers(state.loopRange, dur, s, e, size.height); drawLine(ink.copy(0.20f), Offset(s, cy), Offset(e, cy), px, StrokeCap.Round); drawSponsorMarkers(state.sponsorSegments, dur, s, e, cy, px)
            if (v > 0f) drawLine(Brush.horizontalGradient(listOf(ink.copy(0.84f), ink), minOf(s, t), maxOf(s, t).coerceAtLeast(minOf(s, t) + 1f)), Offset(s, cy), Offset(t, cy), px, StrokeCap.Round)
            if (seekable && dragging) { val halo = px * 1.9f; drawCircle(Brush.radialGradient(listOf(accent.copy(0.45f), Color.Transparent), Offset(t, cy), halo), halo, Offset(t, cy)); drawCircle(ink, px * 0.68f, Offset(t, cy)) }
        }
    }
}
@Composable internal fun WaveformScrubber(state: PlayerUiState, actions: PlayerActions, onSignalPath: (() -> Unit)? = null) {
    val bars = remember(state.track?.id) { waveformBars(state.track?.id) }; val ink = MaterialTheme.colorScheme.onSurface; val played = MaterialTheme.colorScheme.primary
    val head = remember(played, ink) { lerp(played, ink, 0.45f) }; val reduced = LocalReducedMotion.current; val energy = LocalAudioEnergy.current
    ScrubberFrame(state, actions, 48.dp, onSignalPath, sliderPadH = 6.dp, boxModifier = Modifier.testTag("waveform-scrubber")) { v, dur, seekable, dragging, widthPx, rtl ->
        val dragScale by animateFloatAsState(if (dragging) 1.24f else 1f, SitaraMotion.orReduced(reduced, SitaraMotion.smooth()), label = "waveScale")
        Canvas(Modifier.fillMaxSize()) {
            val ins = 10.dp.toPx(); val span = (size.width - ins * 2f).coerceAtLeast(1f); val step = span / (bars.size - 1).coerceAtLeast(1)
            val sw = (step * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx()); val cy = size.height / 2f; val maxH = (size.height * 0.36f).coerceAtLeast(sw)
            val ap = v * bars.lastIndex.coerceAtLeast(1); val ai = ap.roundToInt().coerceIn(0, bars.lastIndex); val boost = if (state.isPlaying && !reduced) energy().coerceIn(0f, 1f) * 0.20f else 0f
            drawLoopMarkers(state.loopRange, dur, if (rtl) size.width - ins else ins, if (rtl) ins else size.width - ins, size.height); drawSponsorMarkers(state.sponsorSegments, dur, if (rtl) size.width - ins else ins, if (rtl) ins else size.width - ins, cy, 4.dp.toPx())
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
    }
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
                    Box(Modifier.size(6.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(pa))); Text(stringResource(R.string.player_automix_readout, blend.fromBpm, blend.toBpm, blend.bars), color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            path != null || (fmt != null && codec != null && fmt.bitrateKbps > 0) -> {
                val hasStream = fmt != null && codec != null && fmt.bitrateKbps > 0
                val primaryText = if (hasStream) stringResource(R.string.player_stream_format, codec, fmt.bitrateKbps) else "${path!!.bitDepthLabel} · ${formatSampleRate(path.sampleRateHz)} · ${if (path.pureBypass || path.verdict == BitExactVerdict.PURE_PASSTHROUGH) stringResource(R.string.player_quality_pure) else path.compactBadge}"
                val suffix = if (hasStream && path != null) " · ${path.compactBadge}" else null
                val desc = if (hasStream) stringResource(R.string.player_streaming_description, codec, fmt.bitrateKbps) else stringResource(R.string.player_signal_path_pill_description, primaryText)
                val dot = if (path != null) verdictColor(path.verdict) else MaterialTheme.colorScheme.primary
                val outer = if (onSignalPath != null) Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.94f).clip(CircleShape).clickable(role = Role.Button, onClick = onSignalPath).semantics { contentDescription = desc }.testTag("signal-path-pill") else Modifier.semantics { contentDescription = desc }
                Box(outer, Alignment.Center) { Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) { Box(Modifier.size(4.dp).clip(CircleShape).background(dot)); Text(primaryText, color = mutedInk, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"), maxLines = 1, overflow = TextOverflow.Ellipsis); if (suffix != null) Text(suffix, color = dot, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"), maxLines = 1) } }
            }
            else -> Spacer(Modifier.height(1.dp))
        }
    }
    Text(if (duration > 0) "−${formatDuration(rem)}" else formatDuration(duration), color = mutedInk, style = ts)
}

@Composable fun AudioPipelineSheet(path: AudioSignalPath, onTogglePureBypass: () -> Unit, onOpenEqualiser: () -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close -> AudioPipelineContent(path, onTogglePureBypass, { close(onOpenEqualiser) }) }
@Composable private fun SignalBadgeChip(label: String, color: Color, fillAlpha: Float, borderAlpha: Float, hPad: Dp, vPad: Dp, fontWeight: FontWeight? = null) = Box(Modifier.clip(CircleShape).background(color.copy(fillAlpha)).border(0.5.dp, color.copy(borderAlpha), CircleShape).padding(horizontal = hPad, vertical = vPad)) {
    Text(label, style = fontWeight?.let { MaterialTheme.typography.labelSmall.copy(fontWeight = it) } ?: MaterialTheme.typography.labelSmall, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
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
            val meta = listOfNotNull(path.outputRoute?.label, if (path.bitExactHardware) stringResource(R.string.player_bit_exact_hw) else null, path.camelotKey?.let { stringResource(R.string.player_signal_key, it) }, path.nativeEngine)
            if (meta.isNotEmpty()) FlowRow(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { meta.forEach { SignalBadgeChip(it, accent, 0.14f, 0.28f, 9.dp, 4.dp, FontWeight.SemiBold) } }
        }
        SignalHeadroomMeter(path.outputGainDb, accent)
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(path.pureBypass, role = Role.Switch, onValueChange = { onTogglePureBypass() }).padding(vertical = 4.dp).testTag("pure-bypass-toggle"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(stringResource(R.string.player_pure_bypass_title), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(if (path.pureBypass) R.string.player_pure_bypass_on else R.string.player_pure_bypass_off), style = MaterialTheme.typography.bodySmall, color = if (path.pureBypass) SitaraColors.PureEmerald else c.onSurfaceVariant) }
            SitaraSwitch(path.pureBypass)
        }
        HorizontalDivider(thickness = 0.5.dp, color = c.onSurface.copy(0.10f))
        Column(Modifier.fillMaxWidth()) { path.nodes.forEachIndexed { idx, node -> ConduitNode(node, idx, path.nodes.size, photon, accent) } }
        PillButton(stringResource(R.string.player_open_equaliser), onOpenEqualiser, Modifier.fillMaxWidth().padding(top = 4.dp).tactilePressScale(0.98f), accent = true)
    }
}
@Composable private fun SignalHeadroomMeter(gainDb: Float, accent: Color) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val level = ((gainDb + 12f) / 18f).coerceIn(0.06f, 1f)
    Column(Modifier.fillMaxWidth().clip(HeadroomMeterShape).background(c.onSurface.copy(if (dark) 0.06f else 0.04f)).border(0.5.dp, c.onSurface.copy(0.10f), HeadroomMeterShape).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(stringResource(R.string.player_signal_lufs_meter), style = MaterialTheme.typography.labelMedium, color = c.onSurfaceVariant, modifier = Modifier.weight(1f)); Text(formatGainDb(gainDb), style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum", fontWeight = FontWeight.Bold), color = accent) }
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            val zeroX = size.width * (12f / 18f); val fillW = size.width * level; val cr = CornerRadius(size.height / 2f)
            drawRoundRect(c.onSurface.copy(0.12f), Offset.Zero, size, cr); drawRoundRect(Brush.horizontalGradient(listOf(SitaraColors.PureEmerald, SitaraColors.DspGold, accent), 0f, fillW.coerceAtLeast(1f)), Offset.Zero, Size(fillW, size.height), cr); drawLine(c.onSurface.copy(0.45f), Offset(zeroX, 0f), Offset(zeroX, size.height), 1.5.dp.toPx(), StrokeCap.Round)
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
    }) {
        Column(Modifier.fillMaxWidth().padding(start = 34.dp, top = 6.dp, bottom = if (index < total - 1) 10.dp else 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(stringResource(R.string.player_signal_step, index + 1, node.title), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Text(sl, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold), color = sc, maxLines = 1) }
            Text(node.detail, style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant)
            if (node.activeBadges.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { node.activeBadges.forEach { SignalBadgeChip(it, sc, 0.12f, 0.24f, 8.dp, 3.dp) } }
        }
    }
}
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
    }
}
@Composable private fun UpNextList(upNext: List<Track>, fromRadio: Int, actions: PlayerActions, onRemove: (Int, Track) -> Unit, modifier: Modifier) {
    var order by remember(upNext) { mutableStateOf(upNext) }; val radio = fromRadio.coerceIn(0, order.size); val ownR = rememberReorderState(); val radioR = rememberReorderState(); val remAct = stringResource(R.string.player_remove_from_queue); val mutedInk = MaterialTheme.colorScheme.onSurfaceVariant
    fun LazyListScope.part(first: Int, count: Int, reorder: ReorderState) {
        val move = { f: Int, t: Int -> order = order.toMutableList().apply { add(first + t, removeAt(first + f)) }; actions.moveUpNext(first + f, first + t) }
        itemsIndexed(order.subList(first, first + count), key = { i, it -> "${first + i}-${it.id}" }, contentType = { _, _ -> "queue track" }) { i, it -> val rm = { onRemove(first + i, it) }; QueueRow(it, { actions.playQueueIndex(first + i) }, rm, Modifier.reorderableRow(reorder, i, count, move, listOf(CustomAccessibilityAction(remAct) { rm(); true })), Modifier.dragHandle(reorder, i, count, move)) }
    }
    LazyColumn(modifier.testTag("up-next")) {
        part(0, order.size - radio, ownR)
        if (radio > 0) { item("radio-heading") { Text(stringResource(R.string.player_up_next_from_radio), style = MaterialTheme.typography.titleSmall, color = mutedInk, modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp).semantics { heading() }) }; part(order.size - radio, radio, radioR) }
    }
}
@Composable private fun QueueRow(track: Track, onPlay: () -> Unit, onRemove: () -> Unit, row: Modifier, handle: Modifier) {
    val scope = rememberCoroutineScope(); val red = LocalReducedMotion.current; var swipe by remember { mutableFloatStateOf(0f) }; val rm by rememberUpdatedState(onRemove)
    val mod = Modifier.pointerInput(Unit) { awaitEachGesture { val d = awaitFirstDown(requireUnconsumed = false); val s = awaitHorizontalTouchSlopOrCancellation(d.id) { ch, o -> if (o < 0) ch.consume() } ?: return@awaitEachGesture; horizontalDrag(s.id) { ch -> swipe = (swipe + ch.positionChange().x).coerceAtMost(0f); ch.consume() }; if (swipe < -size.width / 3f) rm() else scope.launch { if (red) swipe = 0f else animate(swipe, 0f) { v, _ -> swipe = v } } } }
    TrackRow(track, onClick = onPlay, modifier = row.then(mod).graphicsLayer { translationX = swipe }) { IconButton(onRemove) { Icon(SitaraIcons.Close, stringResource(R.string.player_remove_track_from_queue, track.title), tint = SitaraColors.StageSecondary) }; Icon(SitaraIcons.DragHandle, null, tint = SitaraColors.StageSecondary, modifier = Modifier.size(48.dp).then(handle).padding(12.dp)) }
}
internal fun duplicateUpNextCount(upNext: List<Track>): Int = HashSet<String>().let { seen -> upNext.count { !seen.add(it.id) } }

@Composable internal fun FullPlayer(state: PlayerUiState, actions: PlayerActions, onCollapse: () -> Unit, initialPage: Int, artworkModifier: Modifier, onArtist: (String) -> Unit, onAddToPlaylist: () -> Unit, onSaveQueue: (List<Track>) -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return; val red = LocalReducedMotion.current; val wash = LocalArtworkWash.current
    val pager = rememberPagerState(initialPage = initialPage.coerceIn(0, 2)) { 3 }; var modal by rememberSaveable { mutableStateOf<PlayerModal?>(null) }; var cinemaOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val backdrop = rememberHazeState()
    fun selectPage(p: Int) { scope.launch { if (red) pager.scrollToPage(p) else pager.animateScrollToPage(p) } }
    fun dismiss(w: PlayerModal) { if (modal == w) modal = null }
    val hostDark = MaterialTheme.colorScheme.background.luminance() < 0.5f; val look = rememberCoverLook(track.artwork); val theme = rememberArtworkTheme(track.artwork, look = look, dark = hostDark); val stage = sitaraColorScheme(dark = hostDark, pureBlack = hostDark && !wash)
    val accent = animateArtworkColor(theme.accent, "stage accent"); val onAccent = animateArtworkColor(theme.onAccent, "stage on accent")
    val stageInk = if (hostDark) SitaraColors.StageContent else stage.onSurface; val stageMuted = if (hostDark) SitaraColors.StageSecondary else stage.onSurfaceVariant
    val openSignalPath: (() -> Unit)? = state.signalPath?.let { { modal = PlayerModal.SIGNAL_PATH } }
    MaterialTheme(if (wash && hostDark) stage.copy(primary = accent, onPrimary = onAccent) else stage) {
        CompositionLocalProvider(LocalGlassHaze provides backdrop) {
            Box(modifier.fillMaxSize()) {
                ArtworkBackdrop(track.artwork, Modifier.fillMaxSize().hazeSource(backdrop), look, theme, ambientCanvas = state.ambientCanvas, isPlaying = state.isPlaying, showOrbitalRing = false, dark = hostDark)
                Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconButton(SitaraIcons.ChevronDown, stringResource(R.string.player_collapse), onCollapse, tint = stageInk)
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
    val track = state.track ?: return; val red = LocalReducedMotion.current; val wash = LocalArtworkWash.current; val energy = LocalAudioEnergy.current; val tint = animateArtworkColor(theme.accent, "sleeve glow")
    val spinDeg = if (state.playerArtStyle == PlayerArtStyle.VINYL && state.isPlaying && !red) rememberInfiniteTransition(label = "vinylSpin").animateFloat(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), AnimRepeatMode.Restart), "vinylAngle").value else 0f
    val targetScale = when { state.playerArtStyle == PlayerArtStyle.FLOATING_SLEEVE -> if (state.isPlaying) 0.94f else 0.88f; state.isPlaying -> 1f; else -> 0.90f }
    val scale by animateFloatAsState(targetScale, SitaraMotion.orReduced(red, spring(0.72f, 280f)), label = "artScale")
    val recoil = remember { Animatable(0f) }; LaunchedEffect(track.id, red) { if (!red) { recoil.snapTo(1f); recoil.animateTo(0f, spring(0.68f, 300f)) } else recoil.snapTo(0f) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val boxSize = minOf(maxWidth, maxHeight, 440.dp)
        val stageMod = Modifier.size(boxSize).graphicsLayer { val r = recoil.value; val p = if (state.isPlaying && !red) energy().coerceIn(0f, 1f) * 0.014f else 0f; val s = scale * (1f - 0.03f * r + p); scaleX = s; scaleY = s; rotationY = if (!red) 5.5f * r else 0f; cameraDistance = 14f * density }
        if (state.playerArtStyle == PlayerArtStyle.VINYL) {
            Box(stageMod, contentAlignment = Alignment.Center) {
                Box(Modifier.size(boxSize * 0.92f).then(if (wash && !red) Modifier.artworkChromaticGlow(tint, 500.dp, 0.56f) else Modifier).graphicsLayer { rotationZ = spinDeg }, contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f); val outer = size.minDimension / 2f
                        drawCircle(Brush.radialGradient(listOf(Color(0xFF1F222C), Color(0xFF0A0B0F)), c, outer), outer, c)
                        for (g in 1..11) { val r = outer * (0.52f + g * 0.041f); if (r < outer * 0.98f) drawCircle(Color.White.copy(if (g % 3 == 0) 0.08f else 0.035f), r, c, style = Stroke(0.7.dp.toPx())) }
                        drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(0.20f), Color.Transparent)), 28f, 52f, false, Offset(outer * 0.22f, outer * 0.22f), Size(outer * 1.56f, outer * 1.56f), style = Stroke(outer * 0.34f))
                        drawArc(Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(0.14f), Color.Transparent)), 208f, 52f, false, Offset(outer * 0.22f, outer * 0.22f), Size(outer * 1.56f, outer * 1.56f), style = Stroke(outer * 0.34f))
                        drawCircle(Color.White.copy(0.24f), outer - 0.5.dp.toPx(), c, style = Stroke(1.dp.toPx()))
                    }
                    ArtworkImage(track.artwork, artworkModifier.fillMaxSize(0.46f).border(1.2.dp, Color.White.copy(0.28f), CircleShape), cornerRadius = 500.dp)
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFF0B0C10)).border(1.dp, Color.White.copy(0.42f), CircleShape))
                }
            }
        } else {
            val floating = state.playerArtStyle == PlayerArtStyle.FLOATING_SLEEVE
            val border = if (floating) Modifier.border(0.5.dp, Brush.linearGradient(0f to Color.White.copy(0.18f), 0.5f to Color.White.copy(0.06f), 1f to tint.copy(0.18f)), EqArtworkShape) else Modifier.border(0.5.dp, Color.White.copy(0.08f), EqArtworkShape)
            Box(stageMod.then(if (wash && !red) Modifier.artworkChromaticGlow(tint, SitaraRadius.Artwork, if (floating) 0.55f else 0.44f) else Modifier).shadow(if (floating) 16.dp else 14.dp, EqArtworkShape, clip = false, ambientColor = Color.Black.copy(if (floating) 0.45f else 0.42f), spotColor = Color.Black.copy(if (floating) 0.55f else 0.52f)).clip(EqArtworkShape).then(border)) {
                ArtworkImage(track.artwork, artworkModifier.fillMaxSize(), cornerRadius = SitaraRadius.Artwork)
                if (!floating) Box(Modifier.fillMaxWidth().height(56.dp).align(Alignment.BottomCenter).background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(0.32f))))
            }
        }
    }
}
@Composable private fun TrackHeading(state: PlayerUiState, modifier: Modifier = Modifier, compact: Boolean = false, onQueue: (() -> Unit)? = null, onArtist: ((String) -> Unit)? = null, onLike: (() -> Unit)? = null, onMore: (() -> Unit)? = null) {
    val track = state.track ?: return; val ink = MaterialTheme.colorScheme.onSurface
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (compact) { ArtworkImage(track.artwork, Modifier.size(38.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(10.dp)) }
        Column(Modifier.weight(1f)) {
            Text(track.title, Modifier.semantics { heading() }, color = ink, style = if (compact) MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp), maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
            val openArtist = stringResource(R.string.player_open_artist)
            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, style = (if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyLarge).copy(fontWeight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = if (onArtist != null && track.artistId != null) Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist) { onArtist(track.artistId!!) } else Modifier)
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
    val view: @Composable (Modifier) -> Unit = { m -> LyricsPage(state.lyrics, state.lyricsSources, state.positionMs, MaterialTheme.colorScheme.onSurface, actions::seekTo, actions::retryLyrics, m, state.translatedLines, sel, { sel = it }, { share = true }, state.lyricsOffsetMs, translit) }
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
@Composable internal fun RadioCheckRow(label: String, selected: Boolean, minHeight: Dp = 52.dp, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c -> Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = minHeight).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) { Text(label, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, modifier = Modifier.weight(1f)); if (selected) Icon(SitaraIcons.Check, null, tint = c.primary) } }
@Composable private fun ScrollSheet(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp), content = content)

@Composable fun EqualiserScreen(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, onBack: () -> Unit, contentPadding: PaddingValues = PaddingValues(), autoEqProfile: String? = null, onAutoEqChange: (String?) -> Unit = {}) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding).padding(bottom = 32.dp).testTag("equaliser-content")) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.player_back), onBack, Modifier.padding(start = 12.dp, top = 0.dp)); LargeTitle(stringResource(R.string.player_equaliser)); EqualiserPanel(equaliser, systemEqualiser, onChange, onOpenSystemEqualiser, autoEqProfile = autoEqProfile, onAutoEqChange = onAutoEqChange) }

@Composable fun EqualiserPanel(equaliser: EqualiserSettings, systemEqualiser: Boolean, onChange: (EqualiserSettings) -> Unit, onOpenSystemEqualiser: () -> Unit, modifier: Modifier = Modifier, crossfeed: CrossfeedMode = CrossfeedMode.OFF, onCrossfeed: (CrossfeedMode) -> Unit = {}, autoEqProfile: String? = null, onAutoEqChange: (String?) -> Unit = {}) {
    val activeAutoEq = AutoEqProfile.entries.firstOrNull { it.name == autoEqProfile }; var pickingAutoEq by rememberSaveable { mutableStateOf(false) }
    val summary = when { !equaliser.enabled -> stringResource(R.string.player_equaliser_off_summary); activeAutoEq != null -> activeAutoEq.label; else -> equaliser.preset?.displayName() ?: stringResource(R.string.player_custom) }
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f; val hairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
    Column(modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter)) {
        if (systemEqualiser) SwitchRow(stringResource(R.string.player_use_phone_equaliser), stringResource(R.string.player_use_phone_equaliser_summary), equaliser.useSystem) { onChange(equaliser.copy(useSystem = it)) }
        if (equaliser.systemActive(systemEqualiser)) {
            PillButton(stringResource(R.string.player_open_phone_equaliser), onOpenSystemEqualiser, Modifier.padding(top = 8.dp))
        } else {
            SwitchRow(stringResource(R.string.player_equaliser_enable), summary, equaliser.enabled) { onChange(equaliser.copy(enabled = it)) }
            Row(Modifier.fillMaxWidth().horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 32.dp).horizontalScroll(rememberScrollState()).padding(top = 2.dp, end = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { EqualiserPreset.entries.forEach { ChoicePill(it.displayName(), equaliser.enabled && activeAutoEq == null && equaliser.preset == it) { onAutoEqChange(null); onChange(equaliser.withPreset(it)) } } }
            Row(Modifier.padding(top = 4.dp).fillMaxWidth().defaultMinSize(minHeight = 48.dp).clip(EqTileShape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).border(0.5.dp, hairline, EqTileShape).clickable(role = Role.Button) { pickingAutoEq = true }.padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.player_autoeq_profiles), style = MaterialTheme.typography.titleSmall, color = c.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(activeAutoEq?.label ?: stringResource(R.string.player_state_off), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis); Icon(SitaraIcons.ChevronRight, null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp))
            }
            Column(Modifier.alpha(if (equaliser.enabled) 1f else 0.38f)) {
                EqualiserResponseCurve(equaliser.bandsDb, equaliser.preampDb, equaliser.enabled, Modifier.padding(top = 4.dp))
                val fontScale = LocalDensity.current.fontScale
                BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    val unifiedRow = maxWidth >= 310.dp && fontScale < 1.5f; val perRow = if (unifiedRow) EqualiserSettings.BAND_COUNT else EqualiserSettings.BAND_COUNT / 2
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
            Row(Modifier.fillMaxWidth().horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 20.dp).horizontalScroll(rememberScrollState()).padding(end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { CrossfeedMode.entries.forEach { ChoicePill(it.displayName(), crossfeed == it) { onCrossfeed(it) } } }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.player_preamp_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant, modifier = Modifier.weight(1f).padding(end = 12.dp))
                if (equaliser.preampDb != 0 || equaliser.bandsDb.any { it != 0 } || equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f || autoEqProfile != null) PillButton(stringResource(R.string.player_reset), { onAutoEqChange(null); onChange(equaliser.reset()) }, primary = false)
            }
        }
    }
    if (pickingAutoEq) {
        SitaraSheet({ pickingAutoEq = false }) { close ->
            ScrollSheet {
                Text(stringResource(R.string.player_autoeq_profiles), style = MaterialTheme.typography.titleLarge, color = c.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
                RadioCheckRow(stringResource(R.string.player_state_off), autoEqProfile == null) { close { onAutoEqChange(null); onChange(equaliser.withPreset(EqualiserPreset.FLAT)) } }
                AutoEqProfile.entries.forEach { prof -> RadioCheckRow(prof.label, autoEqProfile == prof.name) { close { onAutoEqChange(prof.name); onChange(equaliser.copy(enabled = true, useSystem = false, bandsDb = prof.bandsDb, preampDb = prof.preampDb)) } } }
            }
        }
    }
}
@Composable private fun EqualiserResponseCurve(bandsDb: List<Int>, preampDb: Int, enabled: Boolean, modifier: Modifier = Modifier) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val accent = if (enabled) c.primary else c.onSurfaceVariant; val hairline = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
    val curve = remember { Path() }; val fill = remember { Path() }
    Column(modifier.fillMaxWidth().height(70.dp).clip(EqTileShape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).border(0.5.dp, hairline, EqTileShape).padding(horizontal = 12.dp, vertical = 6.dp).clearAndSetSemantics {}) {
        Row(Modifier.weight(1f).fillMaxWidth()) {
            Box(Modifier.width(28.dp).fillMaxHeight(), Alignment.CenterStart) { Text(stringResource(R.string.player_db_zero), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"), color = c.onSurfaceVariant.copy(0.80f)) }
            Canvas(Modifier.weight(1f).fillMaxHeight()) {
                val maxDb = EqualiserSettings.MAX_GAIN_DB.toFloat().coerceAtLeast(1f); val cy = size.height * 0.5f; fun yFor(db: Float) = cy - (db.coerceIn(-maxDb, maxDb) / maxDb) * (size.height * 0.44f)
                for (r in EqRefFractions) { val y = yFor(maxDb * r); drawLine(c.onSurface.copy(if (r == 0f) 0.24f else 0.08f), Offset(0f, y), Offset(size.width, y), if (r == 0f) 0.9.dp.toPx() else 0.5.dp.toPx()) }
                if (bandsDb.isEmpty()) return@Canvas
                val pts = bandsDb.indices.map { i -> Offset(if (bandsDb.size > 1) (i.toFloat() / (bandsDb.size - 1)) * size.width else size.width * 0.5f, yFor(bandsDb[i].toFloat() + preampDb * 0.35f)) }
                for (pt in pts) drawLine(c.onSurface.copy(0.06f), Offset(pt.x, 0f), Offset(pt.x, size.height), 0.5.dp.toPx())
                curve.reset(); curve.moveTo(pts.first().x, pts.first().y); for (i in 0 until pts.lastIndex) { val p0 = pts[i]; val p1 = pts[i + 1]; val mx = (p0.x + p1.x) * 0.5f; curve.cubicTo(mx, p0.y, mx, p1.y, p1.x, p1.y) }
                fill.reset(); fill.addPath(curve); fill.lineTo(pts.last().x, cy); fill.lineTo(pts.first().x, cy); fill.close()
                drawPath(fill, Brush.verticalGradient(0f to accent.copy(0.18f), 1f to Color.Transparent)); drawPath(curve, accent, style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                for (pt in pts) drawCircle(accent, 2.5.dp.toPx(), pt)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 28.dp, top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) { EqFooterBands.forEach { band -> Text(bandShortLabel(band), style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, fontFeatureSettings = "tnum"), color = c.onSurfaceVariant.copy(0.75f), maxLines = 1) } }
    }
}

@Composable private fun SheetColumn(title: String, trailing: @Composable () -> Unit = {}, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter).padding(bottom = 16.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); trailing() }
        if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        content()
    }
@Composable private fun PercentSlider(label: String, value: Float, tag: String, headingMod: Modifier, onChange: (Float) -> Unit) { val pct = stringResource(R.string.player_percent, (value * 100f).roundToInt()); SliderHeading(label, pct, headingMod); Slider(value, { onChange((it * 20f).roundToInt() / 20f) }, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label; stateDescription = pct }, valueRange = 0f..1f, steps = 0, colors = accentSlider()) }
@Composable private fun Fader(db: Int, onChange: (Int) -> Unit, label: String, vertical: Boolean, modifier: Modifier) = MaterialTheme.colorScheme.let { c ->
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl; val max = EqualiserSettings.MAX_GAIN_DB; val value = decibelLabel(db); val dark = c.background.luminance() < 0.5f
    Box(modifier, Alignment.Center) {
        Slider(db.toFloat(), { it.roundToInt().let { p -> if (p != db) onChange(p) } }, (if (vertical) Modifier.fillMaxHeight().vertical() else Modifier.fillMaxWidth()).semantics { contentDescription = label; stateDescription = value }, valueRange = -max.toFloat()..max.toFloat(), steps = 2 * max - 1, colors = transparentSliderColors())
        Canvas(Modifier.matchParentSize()) {
            val ins = 12.dp.toPx(); val (low, high) = when { vertical -> Offset(size.width / 2f, size.height - ins) to Offset(size.width / 2f, ins); rtl -> Offset(size.width - ins, size.height / 2f) to Offset(ins, size.height / 2f); else -> Offset(ins, size.height / 2f) to Offset(size.width - ins, size.height / 2f) }
            val ctr = lerp(low, high, 0.5f); val thumb = lerp(low, high, (db + max) / (2f * max)); val across = if (vertical) Offset(5.dp.toPx(), 0f) else Offset(0f, 5.dp.toPx())
            drawLine(c.onSurface.copy(0.14f), low, high, 3.dp.toPx(), StrokeCap.Round); drawLine(c.onSurfaceVariant.copy(0.45f), ctr - across, ctr + across, 1.dp.toPx(), StrokeCap.Round)
            if (db != 0) drawLine(c.primary, ctr, thumb, 3.dp.toPx(), StrokeCap.Round)
            val kw = if (vertical) 16.dp.toPx() else 10.dp.toPx(); val kh = if (vertical) 10.dp.toPx() else 16.dp.toPx(); val topLeft = Offset(thumb.x - kw * 0.5f, thumb.y - kh * 0.5f); val cr = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            drawRoundRect(if (db != 0) c.primary else c.surfaceContainerHighest, topLeft, Size(kw, kh), cr); drawRoundRect(if (dark) Color.White.copy(0.24f) else Color.Black.copy(0.18f), topLeft, Size(kw, kh), cr, style = Stroke(0.6.dp.toPx()))
        }
    }
}
private fun Modifier.vertical() = graphicsLayer { rotationZ = 270f; transformOrigin = TransformOrigin(0f, 0f) }.layout { m, c -> val p = m.measure(Constraints(c.minHeight, c.maxHeight, c.minWidth, c.maxWidth)); layout(p.height, p.width) { p.place(-p.width, 0) } }
@Composable private fun SwitchRow(title: String, description: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface); Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }; SitaraSwitch(checked) }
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
    }
}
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
@Composable internal fun PlayerMoreSheet(state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit, onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close -> PlayerMoreOptions(state, { close(onAddToPlaylist) }, { close(onEqualiser) }, { close(onSongVolume) }, onSignalPath?.let { a -> { close(a) } }, onCinemaStage?.let { a -> { close(a) } }) }
@Composable fun PlayerMoreOptions(state: PlayerUiState, onAddToPlaylist: () -> Unit, onEqualiser: () -> Unit, onSongVolume: () -> Unit, onSignalPath: (() -> Unit)? = null, onCinemaStage: (() -> Unit)? = null) = Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp)) {
    listOfNotNull(Triple(SitaraIcons.Add, stringResource(R.string.player_add_to_playlist), null) to onAddToPlaylist, onSignalPath?.let { Triple(SitaraIcons.SignalPath, stringResource(R.string.player_signal_path), state.signalPath?.compactBadge) to it }, Triple(SitaraIcons.Equaliser, stringResource(R.string.player_equaliser), equaliserSummary(state.equaliser, state.systemEqualiser)) to onEqualiser, Triple(SitaraIcons.Volume, stringResource(R.string.player_song_volume), decibelLabel(state.trimDb)) to onSongVolume, onCinemaStage?.let { Triple(SitaraIcons.Cinema, stringResource(R.string.player_cinema_stage), null) to it }).forEach { (meta, onClick) ->
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Icon(meta.first, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Text(meta.second, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); meta.third?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
    }
}
@Composable fun SongVolume(state: PlayerUiState, actions: PlayerActions) {
    val track = state.track ?: return; val trim = decibelLabel(state.trimDb); val vf = stringResource(R.string.player_volume_for, track.title)
    SheetColumn(stringResource(R.string.player_song_volume), { if (state.trimDb != 0) PillButton(stringResource(R.string.player_reset), { actions.setTrimDb(0) }, primary = false) }, "${track.title} · ${track.artist}") {
        SliderHeading(stringResource(R.string.player_trim), trim, Modifier.padding(top = 12.dp)); Slider(state.trimDb.toFloat(), { it.roundToInt().let { db -> if (db != state.trimDb) actions.setTrimDb(db) } }, Modifier.semantics { contentDescription = vf; stateDescription = trim }, valueRange = -SongGain.MAX_TRIM_DB.toFloat()..SongGain.MAX_TRIM_DB.toFloat(), steps = 2 * SongGain.MAX_TRIM_DB - 1, colors = accentSlider())
        Text(stringResource(R.string.player_song_volume_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable fun LyricsPage(state: LyricsState, sources: List<String>, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier, translation: List<String>? = null, selection: IntRange? = null, onSelectionChange: (IntRange?) -> Unit = {}, onShare: () -> Unit = {}, offsetMs: Long = 0L, transliteration: List<String?>? = null) = when (state) {
    LyricsState.Loading -> Column(modifier.fillMaxSize().padding(32.dp)) { Text(stringResource(R.string.player_lyrics_loading), color = contentColor.copy(0.7f)) }
    LyricsState.NotFound, LyricsState.Failed -> Column(modifier.fillMaxSize().padding(32.dp)) { Text(if (state == LyricsState.Failed) stringResource(R.string.player_lyrics_failed) else notFoundText(sources), color = contentColor.copy(0.7f)); PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp)) }
    is LyricsState.Found -> Box(modifier.fillMaxSize().clipToBounds()) {
        val picking = LinePicking(selection, onSelectionChange); if (state.lyrics.synced) SyncedLyrics(state.lyrics, transliteration, translation, positionMs, contentColor, onSeek, picking, offsetMs) else PlainLyrics(state.lyrics, transliteration, translation, contentColor, picking)
        if (selection != null) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { val count = selection.last - selection.first + 1; PillButton(stringResource(R.string.player_cancel), { onSelectionChange(null) }, primary = false); PillButton(pluralStringResource(R.plurals.player_share_lines, count, count), onShare) }
    }
}
@Composable private fun notFoundText(sources: List<String>) = when (sources.size) { 0 -> stringResource(R.string.player_lyrics_not_found); 1 -> stringResource(R.string.player_lyrics_not_found_in, sources[0]); else -> stringResource(R.string.player_lyrics_not_found_in_either, sources.dropLast(1).joinToString(", "), sources.last()) }
private class LinePicking(val selection: IntRange?, val onChange: (IntRange?) -> Unit) { fun longPress(line: Int) = onChange(line..line); fun tap(line: Int): Boolean { onChange(extendSelection(selection ?: return false, line)); return true } }
@Composable private fun LyricSubLines(line: LyricsLine, transliteration: String?, translation: String?, contentColor: Color, focused: Boolean, textAlign: TextAlign) {
    line.backgroundText?.takeIf { it.isNotBlank() }?.let { bg -> Text(if (bg.startsWith("(") && bg.endsWith(")")) bg else "($bg)", style = SubBgStyle.copy(textAlign = textAlign), color = contentColor.copy(if (focused) 0.78f else 0.62f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp)) }
    if (!transliteration.isNullOrBlank()) Text(transliteration, style = TranslitStyle.copy(textAlign = textAlign), color = if (focused) lerp(contentColor, MaterialTheme.colorScheme.primary, 0.36f).copy(0.90f) else contentColor.copy(0.72f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    if (!translation.isNullOrEmpty()) Text(translation, style = TransStyle.copy(textAlign = textAlign), color = contentColor.copy(0.76f), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}
private fun clampKaraokeSweep(len: Int, sweep: KaraokeSweep): Triple<Int, Int, Int> = sweep.sungEnd.coerceIn(0, len).let { se -> val aStart = sweep.activeStart.coerceIn(se, len); Triple(se, aStart, sweep.activeEnd.coerceIn(aStart, len)) }
internal fun buildKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, accentColor: Color, unsungAlpha: Float = 0.50f): AnnotatedString {
    val len = text.length; val (sungEnd, activeStart, activeEnd) = clampKaraokeSweep(len, sweep); val p = sweep.activeProgress.coerceIn(0f, 1f)
    return buildAnnotatedString { append(text); if (sungEnd > 0) addStyle(SpanStyle(color = contentColor), 0, sungEnd); if (activeEnd > activeStart) addStyle(SpanStyle(color = lerp(accentColor, contentColor, 0.45f + 0.55f * p).copy(0.65f + 0.35f * p)), activeStart, activeEnd); if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(unsungAlpha)), activeEnd, len) }
}
private fun buildFeatheredKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, unsungAlpha: Float = 0.40f): AnnotatedString {
    val len = text.length; val (sungEnd, activeStart, activeEnd) = clampKaraokeSweep(len, sweep); val p = sweep.activeProgress.coerceIn(0f, 1f)
    return buildAnnotatedString {
        append(text); if (sungEnd > 0) addStyle(SpanStyle(color = contentColor), 0, sungEnd)
        if (activeEnd > activeStart) {
            val iter = BreakIterator.getCharacterInstance().apply { setText(text.substring(activeStart, activeEnd)) }; val clusters = buildList { var s = iter.first(); var e = iter.next(); while (e != BreakIterator.DONE) { add(s to e); s = e; e = iter.next() } }; val count = clusters.size.coerceAtLeast(1)
            clusters.forEachIndexed { idx, (rs, re) -> val raw = ((p - ((idx + 0.5f) / count - 0.21f)) / 0.42f).coerceIn(0f, 1f); addStyle(SpanStyle(color = contentColor.copy(unsungAlpha + (1f - unsungAlpha) * raw * raw * (3f - 2f * raw))), activeStart + rs, activeStart + re) }
        }
        if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(unsungAlpha)), activeEnd, len)
    }
}
internal fun isRightToLeft(text: String): Boolean { for (c in text) when (Character.getDirectionality(c)) { Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true; Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false }; return false }
private fun LazyListScope.lyricsCreditItem(source: String?, alpha: Float, contentColor: Color) = source?.let { src -> item(contentType = "credit") { Text(stringResource(R.string.player_lyrics_credit, src), style = MaterialTheme.typography.labelLarge, color = contentColor.copy(alpha), modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) } }
private fun Modifier.fadingEdges() = graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent { drawContent(); drawRect(FadingEdgesBrush, blendMode = BlendMode.DstIn) }

@Composable private fun PlainLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, contentColor: Color, picking: LinePicking) {
    val notSynced = stringResource(R.string.player_lyrics_not_synced); val pickLabel = stringResource(R.string.player_pick_for_card)
    LazyColumn(Modifier.fillMaxSize().fadingEdges(), contentPadding = PaddingValues(top = 28.dp, bottom = 140.dp)) {
        item(contentType = "caption") { Text(notSynced, style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.6f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> "lyric" }) { i, line ->
            val opp = line.voice == LyricVoice.OPPOSITE; val align = if (opp) TextAlign.End else TextAlign.Unspecified; val picked = picking.selection == null || i in picking.selection
            Column(Modifier.fillMaxWidth().combinedClickable(onClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) picking.longPress(i) }.graphicsLayer { alpha = if (picked) 1f else 0.28f }.padding(start = if (opp) 48.dp else 24.dp, end = if (opp) 24.dp else 28.dp, top = 6.dp, bottom = 6.dp)) {
                Text(if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text, style = (if (line.voice == LyricVoice.BACKGROUND) BgVocalStyle else PlainStyle).copy(textAlign = align), color = contentColor, modifier = Modifier.fillMaxWidth())
                LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, picked, align)
            }
        }
        lyricsCreditItem(lyrics.source, 0.56f, contentColor)
    }
}
@Composable private fun SyncedLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit, picking: LinePicking, offsetMs: Long) {
    val active = LyricsCursor.activeLineIndex(lyrics, LyricsCursor.offsetPosition(positionMs, offsetMs)); val listState = rememberLazyListState(); val red = LocalReducedMotion.current
    val liftPx = with(LocalDensity.current) { (-2).dp.toPx() }; val pickLabel = stringResource(R.string.player_pick_for_card); var following by remember(lyrics) { mutableStateOf(true) }; val isPicking = picking.selection != null
    LaunchedEffect(listState) { listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false } }
    LaunchedEffect(lyrics, active, red, following, isPicking) { if (following && !isPicking && active >= 0) { if (active <= 3) { if (red) listState.scrollToItem(0, 0) else listState.animateScrollToItem(0, 0) } else { val o = -(snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 } * 0.32f).toInt(); if (red) listState.scrollToItem(active, o) else listState.animateScrollToItem(active, o) } } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().fadingEdges(), state = listState, contentPadding = PaddingValues(top = 12.dp, bottom = maxOf(140.dp, maxHeight * 0.55f))) {
            itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> "lyric" }) { i, line ->
                val rtl = isRightToLeft(line.text); val opp = line.voice == LyricVoice.OPPOSITE; val bg = line.voice == LyricVoice.BACKGROUND; val align = if (opp) TextAlign.End else TextAlign.Unspecified
                val focused = picking.selection?.contains(i) ?: (i == active); val dist = if (isPicking || active < 0) (if (focused) 0 else 2) else abs(i - active); val fs = SitaraMotion.orReduced<Float>(red, spring(0.80f, 360f))
                val scale by animateFloatAsState(when { focused && !bg -> 1.04f; !isPicking && !red && dist >= 2 -> 0.98f; else -> 1f }, fs, label = "lineScale")
                val lift by animateFloatAsState(if (focused && !isPicking && !red) liftPx else 0f, fs, label = "lineLift")
                val alpha by animateFloatAsState(when { focused -> if (bg) 0.92f else 1f; isPicking -> 0.44f; dist == 1 -> 0.54f; else -> 0.44f }, SitaraMotion.orReduced(red, SitaraMotion.fade(SitaraMotion.LYRIC_FOCUS_MS)), label = "lineAlpha")
                val px = if (opp) (if (rtl) 0f else 1f) else (if (rtl) 1f else 0f)
                Column(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onLongClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) onSeek(LyricsCursor.seekPosition(line.startMs, offsetMs)) }.semantics { selected = i == active }.padding(start = when { opp -> 48.dp; bg -> 34.dp; else -> 24.dp }, end = if (opp) 24.dp else 28.dp, top = if (bg) 6.dp else 10.dp, bottom = if (bg) 6.dp else 10.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift; this.alpha = alpha; transformOrigin = TransformOrigin(px, 0.5f) }) {
                    val base = (if (bg) BgVocalStyle else LineStyle).copy(textAlign = align)
                    if (line.isWordSynced && i == active && !isPicking) {
                        Text(buildFeatheredKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs, offsetMs), contentColor), style = base, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(if (bg && !line.text.startsWith("(")) "(${line.text})" else line.text, style = base, color = contentColor, modifier = Modifier.fillMaxWidth())
                    }
                    LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, focused, align)
                }
            }
            lyricsCreditItem(lyrics.source, 0.62f, contentColor)
        }
        if (!following && !isPicking) PillButton(stringResource(R.string.player_back_to_current_line), { following = true }, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
    }
}

@Composable internal fun LyricsToolbar(state: PlayerUiState, actions: PlayerActions, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val found = state.lyrics as? LyricsState.Found ?: return; val canTrans = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    var picking by rememberSaveable { mutableStateOf(false) }; val ink = MaterialTheme.colorScheme.onSurface
    Column(modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canTrans) LyricsPillToggle(stringResource(R.string.player_romanize), state.showTransliteration, actions::toggleTransliteration, Modifier.defaultMinSize(minWidth = SitaraSpacing.TouchTarget).testTag("romanize-toggle"))
            LyricsPillToggle(stringResource(R.string.player_translate), state.translation != TranslationState.Off, actions::toggleTranslation); Spacer(Modifier.weight(1f))
            GlassIconButton(SitaraIcons.Lyrics, stringResource(R.string.player_lyrics_source), { picking = true }, tint = ink); GlassIconButton(SitaraIcons.Share, stringResource(R.string.player_share_lyrics), onShare, tint = ink)
        }
        TranslationStatus(state.translation, actions)
    }
    if (picking) SitaraSheet({ picking = false }) { close -> LyricsSourceList(state, actions::setLyricsOffset, actions::toggleTransliteration) { id -> close { actions.chooseLyrics(id) } } }
}
@Composable private fun LyricsPillToggle(label: String, on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = MaterialTheme.colorScheme.let { c ->
    Row(modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.95f).toggleable(on, role = Role.Switch, onValueChange = { onToggle() }), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.clip(CircleShape).background(if (on) c.primary else c.onSurface.copy(0.08f)).border(0.5.dp, if (on) Color.Transparent else c.onSurface.copy(0.14f), CircleShape).padding(horizontal = 13.dp, vertical = 6.dp)) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) c.onPrimary else c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}
@Composable private fun TranslationStatus(translation: TranslationState, actions: PlayerActions) {
    val (lang, msg, retry) = when (translation) {
        TranslationState.Off -> return
        is TranslationState.Translating -> Triple(translation.language, stringResource(R.string.player_translating_to, languageName(translation.language)), false)
        is TranslationState.Translated -> Triple(translation.translation.toLanguage, translation.translation.fromLanguage?.let { stringResource(R.string.player_translated_from, languageName(it)) } ?: stringResource(R.string.player_translated), false)
        is TranslationState.Failed -> Triple(translation.language, stringResource(when (translation.problem) { TranslationProblem.OFFLINE -> R.string.player_translation_offline; TranslationProblem.DAILY_LIMIT -> R.string.player_translation_daily_limit; TranslationProblem.SAME_LANGUAGE -> R.string.player_translation_same_language; TranslationProblem.SERVICE -> R.string.player_translation_service }, languageName(translation.language)), translation.problem == TranslationProblem.OFFLINE || translation.problem == TranslationProblem.SERVICE)
    }
    var choosing by rememberSaveable { mutableStateOf(false) }; val name = languageName(lang); val chg = stringResource(R.string.player_translate_into_change, name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(msg, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, modifier = Modifier.weight(1f))
        if (retry) PillButton(stringResource(R.string.player_try_again), actions::retryTranslation, primary = false)
        Row(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clickable(role = Role.Button) { choosing = true }.semantics { contentDescription = chg }, verticalAlignment = Alignment.CenterVertically) { GlassSurface(shape = CircleShape) { Text(name, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageContent, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) } }
    }
    if (choosing) SitaraSheet({ choosing = false }) { close -> TranslationLanguages(lang) { c -> close { actions.setTranslationLanguage(c) } } }
}
@Composable fun TranslationLanguages(current: String, onChoose: (language: String) -> Unit) = ScrollSheet {
    Text(stringResource(R.string.player_translate_into), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
    (listOf(Locale.getDefault().toLanguageTag().substringBefore('-')) + COMMON_LANGUAGES).distinct().forEach { code -> RadioCheckRow(languageName(code), code == current, 56.dp) { onChoose(code) } }
}
private fun languageName(code: String) = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable fun LyricsSourceList(state: PlayerUiState, onOffsetChange: (offsetMs: Long) -> Unit = {}, onToggleTransliteration: () -> Unit = {}, onChoose: (providerId: String) -> Unit) {
    val found = state.lyrics as? LyricsState.Found ?: return; val songMs = state.track?.durationMs ?: 0; val c = MaterialTheme.colorScheme
    val canTrans = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    ScrollSheet {
        Text(stringResource(R.string.player_lyrics_source), style = MaterialTheme.typography.titleLarge, color = c.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        found.matches.forEach { m -> SourceRow(m, m.lyrics == found.lyrics, songMs) { onChoose(m.providerId) } }
        if (found.lyrics.synced) {
            val limit = SitaraSettings.MAX_LYRICS_OFFSET_MS
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.player_lyrics_timing), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(R.string.player_lyrics_timing_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                Text(offsetLabel(state.lyricsOffsetMs), style = MaterialTheme.typography.labelLarge, color = c.primary, modifier = Modifier.testTag("lyrics_offset_value"))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.player_lyrics_offset_earlier), { onOffsetChange((state.lyricsOffsetMs - 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_earlier"), primary = false)
                PillButton(stringResource(R.string.player_lyrics_offset_later), { onOffsetChange((state.lyricsOffsetMs + 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_later"), primary = false)
                PillButton(stringResource(R.string.player_reset), { onOffsetChange(0) }, Modifier.testTag("lyrics_offset_reset"), primary = false)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (canTrans) {
            Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(state.showTransliteration, role = Role.Switch, onValueChange = { onToggleTransliteration() }).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(stringResource(R.string.player_transliteration), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(R.string.player_transliteration_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }; SitaraSwitch(state.showTransliteration)
            }
        }
        state.lyricsSources.filter { n -> found.matches.none { it.lyrics.source == n } }.forEach { Text(stringResource(R.string.player_source_has_none, it), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp)) }
    }
}
internal fun offsetLabel(offsetMs: Long): String = if (offsetMs == 0L) String.format(Locale.getDefault(), "0.0 s") else String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1000.0)
@Composable private fun SourceRow(match: LyricsMatch, selected: Boolean, songMs: Long, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val l = match.lyrics; val d = listOfNotNull(stringResource(if (l.synced) R.string.player_synced else R.string.player_plain), pluralStringResource(R.plurals.player_line_count, l.lines.size, l.lines.size), lengthLabel(l.matched?.durationMs, songMs)).joinToString(" · ")
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Text(listOfNotNull(l.source, l.licensor).joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(d, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant); Text(l.lines.take(2).joinToString("\n") { it.text }, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)) }
        if (selected) Icon(SitaraIcons.Check, null, tint = c.primary, modifier = Modifier.size(24.dp)) else Spacer(Modifier.width(24.dp))
    }
}
@Composable internal fun lengthLabel(matchedMs: Long?, songMs: Long): String? { if (matchedMs == null || matchedMs <= 0 || songMs <= 0) return null; val s = (matchedMs - songMs) / 1_000; return when { s == 0L -> stringResource(R.string.player_same_length); s > 0 -> stringResource(R.string.player_seconds_longer, s); else -> stringResource(R.string.player_seconds_shorter, -s) } }
internal fun extendSelection(run: IntRange, tapped: Int): IntRange = when {
    tapped > run.last -> maxOf(run.first, tapped - MAX_CARD_LINES + 1)..tapped; tapped < run.first -> tapped..minOf(run.last, tapped + MAX_CARD_LINES - 1)
    run.first == run.last -> run; tapped == run.first -> run.first + 1..run.last; tapped == run.last -> run.first..run.last - 1; else -> run.first..tapped
}

@Composable internal fun LyricShareSheet(lines: List<String>, track: Track, credit: String, initialTransliteration: Boolean = false, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val card = rememberGraphicsLayer(); var style by rememberSaveable { mutableStateOf(LyricCardStyle.ARTWORK) }; var aspect by rememberSaveable { mutableStateOf(LyricCardAspect.POST) }
    val canTrans = remember(lines) { lines.any { LyricsTransliterator.hasTransliterableScript(it) } }; var phonetic by rememberSaveable { mutableStateOf(initialTransliteration && canTrans) }; val translits = remember(lines, phonetic) { if (phonetic) lines.map { LyricsTransliterator.transliterateLine(it) } else null }; val title = stringResource(R.string.player_share_lyrics)
    SitaraSheet(onDismiss) { close ->
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.player_share_image), { scope.launch { shareImage(ctx, card.toImageBitmap().asAndroidBitmap(), "sitara-lyrics.png", title); close {} } }) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { LyricCardStyle.entries.forEach { s -> CardChip(stringResource(when (s) { LyricCardStyle.ARTWORK -> R.string.player_card_style_artwork; LyricCardStyle.COLOUR -> R.string.player_card_style_colour; LyricCardStyle.LIGHT -> R.string.player_card_style_light; LyricCardStyle.VINYL -> R.string.player_card_style_vinyl }), s == style, Role.RadioButton) { style = s } } }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { CardChip(stringResource(R.string.player_card_aspect_post), aspect == LyricCardAspect.POST, Role.RadioButton) { aspect = LyricCardAspect.POST }; CardChip(stringResource(R.string.player_card_aspect_story), aspect == LyricCardAspect.STORY, Role.RadioButton) { aspect = LyricCardAspect.STORY } }
                if (canTrans) CardChip(stringResource(R.string.player_romanize), phonetic, Role.Switch, true) { phonetic = !phonetic }
            }
            Box(Modifier.clip(ArtCardShape).fittedCard(aspect).drawWithContent { card.record { this@drawWithContent.drawContent() }; drawLayer(card) }) { LyricShareCard(style, lines, track, credit, aspect = aspect, transliterations = translits) }
        }
    }
}
@Composable private fun CardChip(label: String, selected: Boolean, role: Role, accent: Boolean = false, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val act = if (role == Role.Switch) Modifier.toggleable(selected, role = role) { onClick() } else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    Box(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.95f).clip(CircleShape).background(when { selected && accent -> c.primary; selected -> c.onSurface; else -> c.surfaceContainerHigh }).then(act).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge, color = when { selected && accent -> c.onPrimary; selected -> c.surface; else -> c.onSurface }, maxLines = 1) }
}
private val ArtCardShape = RoundedCornerShape(SitaraRadius.Artwork)
private fun Modifier.fittedCard(aspect: LyricCardAspect) = layout { m, c -> val p = m.measure(Constraints.fixed(aspect.widthPx, aspect.heightPx)); val s = c.maxWidth / aspect.widthPx.toFloat(); layout(c.maxWidth, (aspect.heightPx * s).roundToInt()) { p.placeWithLayer(0, 0) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) } } }

@Composable fun LyricShareCard(style: LyricCardStyle, lines: List<String>, track: Track, credit: String, modifier: Modifier = Modifier, aspect: LyricCardAspect = LyricCardAspect.POST, transliterations: List<String?>? = null) {
    val theme = rememberArtworkTheme(track.artwork); val accent = Color(theme.accent); val backdrop = Color(theme.backdropTop)
    val (ink, secondary) = when (style) { LyricCardStyle.ARTWORK, LyricCardStyle.VINYL -> SitaraColors.StageContent to SitaraColors.StageSecondary; LyricCardStyle.COLOUR -> Color(theme.onAccent) to Color(theme.onAccent).copy(0.80f); LyricCardStyle.LIGHT -> PaperInk to PaperSecondary }
    val lyricSize = when { lines.sumOf { it.length } <= 60 -> if (aspect == LyricCardAspect.STORY) 31.sp else 29.sp; lines.sumOf { it.length } <= 140 -> 24.sp; else -> 20.sp }
    val lyricStyle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.ExtraBold, fontSize = lyricSize, lineHeight = lyricSize * 1.2f, letterSpacing = (-0.4).sp, textDirection = TextDirection.Content)
    val phoneStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, fontSize = 14.sp, lineHeight = 19.sp, textDirection = TextDirection.Content)
    val desc = stringResource(R.string.player_lyric_card_description, lines.joinToString(" / "), track.title, track.artist, credit)
    CompositionLocalProvider(LocalDensity provides CardDensity, LocalArtworkWash provides true) {
        Box(modifier.size(aspect.widthDp.dp, aspect.heightDp.dp).testTag("lyric-share-card").clearAndSetSemantics { contentDescription = desc }) {
            when (style) {
                LyricCardStyle.ARTWORK -> { ArtworkBackdrop(track.artwork, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().padding(14.dp).clip(CardFrameShape).background(Color.White.copy(0.07f)).border(0.75.dp, Brush.verticalGradient(0f to Color.White.copy(0.34f), 0.5f to Color.White.copy(0.08f), 1f to Color.White.copy(0.22f)), CardFrameShape)) }
                LyricCardStyle.COLOUR -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(accent, Color.White, 0.14f), accent, lerp(accent, backdrop, 0.42f))))) { Canvas(Modifier.fillMaxSize()) { drawCircle(Brush.radialGradient(listOf(Color.White.copy(0.24f), Color.Transparent), Offset(size.width * 0.16f, size.height * 0.14f), size.maxDimension * 0.55f)); drawCircle(Brush.radialGradient(listOf(backdrop.copy(0.36f), Color.Transparent), Offset(size.width * 0.88f, size.height * 0.84f), size.maxDimension * 0.62f)) } }
                LyricCardStyle.LIGHT -> Box(Modifier.fillMaxSize().background(Paper)) { Box(Modifier.fillMaxSize().padding(14.dp).border(0.75.dp, PaperInk.copy(0.12f), LightCardShape)) }
                LyricCardStyle.VINYL -> Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0E))) { Canvas(Modifier.fillMaxSize()) { drawRect(Brush.radialGradient(listOf(accent.copy(0.28f), accent.copy(0.08f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.24f), size.maxDimension * 0.68f)) } }
            }
            Column(Modifier.fillMaxSize().padding(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (style == LyricCardStyle.VINYL) {
                        Box(Modifier.width(100.dp).height(70.dp), Alignment.CenterStart) {
                            Canvas(Modifier.size(66.dp).offset(x = 30.dp)) { val r = size.minDimension / 2f; val c = Offset(r, r); drawCircle(Color(0xFF0E0E11), r, c); drawCircle(Color.White.copy(0.14f), r, c, style = Stroke(1.dp.toPx())); listOf(0.84f, 0.72f, 0.60f, 0.48f).forEach { drawCircle(Color.White.copy(0.08f), r * it, c, style = Stroke(0.75.dp.toPx())) }; drawCircle(accent, r * 0.34f, c); drawCircle(Color(0xFF0E0E11), r * 0.10f, c) }
                            ArtworkImage(track.artwork, Modifier.size(68.dp).border(0.75.dp, Color.White.copy(0.28f), VinylCoverShape), cornerRadius = 8.dp)
                        }
                    } else {
                        ArtworkImage(track.artwork, Modifier.size(50.dp).border(0.75.dp, Color.White.copy(if (style == LyricCardStyle.LIGHT) 0f else 0.28f), CoverSmallShape), cornerRadius = 10.dp)
                    }
                    Column(Modifier.padding(start = 12.dp)) { Text(track.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (style == LyricCardStyle.LIGHT) Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(PaperInk.copy(0.10f)))
                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { lines.forEachIndexed { idx, t -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(t, style = lyricStyle, color = ink, modifier = Modifier.fillMaxWidth()); transliterations?.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let { Text(it, style = phoneStyle, color = secondary, modifier = Modifier.fillMaxWidth()) } } } }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) { Text(credit, style = MaterialTheme.typography.labelMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Icon(if (style == LyricCardStyle.VINYL) SitaraIcons.Vinyl else SitaraIcons.Star, null, tint = if (style == LyricCardStyle.VINYL) accent else ink, modifier = Modifier.padding(start = 12.dp).size(14.dp)); Text("Sitara", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(start = 4.dp)) }
            }
        }
    }
}

@Composable internal fun CinemaStage(state: PlayerUiState, actions: PlayerActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return; val red = LocalReducedMotion.current; val look = rememberCoverLook(track.artwork); val theme = rememberArtworkTheme(track.artwork, look = look); val accent = animateArtworkColor(theme.accent, "cinema accent")
    var hud by remember { mutableStateOf(true) }; var nonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(hud, nonce, state.isPlaying, red) { if (hud && state.isPlaying && !red) { delay(5_000L); hud = false } }; BackHandler(onBack = onClose)
    val found = (state.lyrics as? LyricsState.Found)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() }; val lines = found?.lines
    val activeIdx = remember(found, state.positionMs, state.lyricsOffsetMs) { if (found != null) LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0) else -1 }
    val scale by animateFloatAsState(if (state.isPlaying) 1f else 0.93f, SitaraMotion.orReduced(red, spring(0.74f, 260f)), label = "cinemaScale"); val hudFade = SitaraMotion.orReduced(red, SitaraMotion.fade<Float>())
    Box(modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { hud = !hud; nonce++ } }.testTag("cinema-stage")) {
        ArtworkBackdrop(track.artwork, Modifier.fillMaxSize(), look, theme, ambientCanvas = true, isPlaying = state.isPlaying)
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
            val w = maxWidth; val h = maxHeight
            if (w > h) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    Column(Modifier.weight(0.45f), horizontalAlignment = Alignment.CenterHorizontally) { CinemaSleeve(track, minOf(h * 0.64f, w * 0.36f, 340.dp), scale, accent, true) }
                    Box(Modifier.weight(0.55f).fillMaxSize(), Alignment.CenterStart) { if (lines != null && activeIdx >= 0) CinemaLyricsShowcase(lines, activeIdx, state.positionMs, state.lyricsOffsetMs, accent, false) else track.album.ifBlank { track.artist }.takeIf { it.isNotBlank() }?.let { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(32.dp, 3.dp).clip(CircleShape).background(accent)); Text(it, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis) } } }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Spacer(Modifier.weight(0.6f)); CinemaSleeve(track, minOf(w * 0.72f, h * 0.36f, 300.dp), scale, accent, false); Spacer(Modifier.height(28.dp))
                    if (lines != null && activeIdx >= 0) CinemaLyricsShowcase(lines, activeIdx, state.positionMs, state.lyricsOffsetMs, accent, true); Spacer(Modifier.weight(1f))
                }
            }
        }
        AnimatedVisibility(hud, Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { GlassSurface(shape = CircleShape, tint = Color.Black.copy(0.34f)) { Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(SitaraIcons.Cinema, null, tint = accent, modifier = Modifier.size(16.dp)); Text(stringResource(R.string.player_cinema_stage), style = MaterialTheme.typography.labelLarge, color = Color.White) } }; GlassIconButton(SitaraIcons.Close, stringResource(R.string.player_cinema_exit), onClose, tint = Color.White) }
        }
        AnimatedVisibility(hud, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            GlassSurface(Modifier.widthIn(max = 320.dp).fillMaxWidth(), shape = CircleShape, tint = Color.Black.copy(0.38f)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ nonce++; actions.previous() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                        val tl = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play)
                        Box(Modifier.size(56.dp).tactilePressScale(0.86f).clip(CircleShape).clickable(role = Role.Button) { nonce++; actions.togglePlay() }.semantics { contentDescription = tl }, Alignment.Center) { Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                        IconButton({ nonce++; actions.next() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                    }
                    val f = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(0.20f))) { Box(Modifier.fillMaxWidth(f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.92f))) }
                }
            }
        }
    }
}
@Composable private fun CinemaSleeve(track: Track, size: Dp, playScale: Float, accent: Color, landscape: Boolean) {
    ArtworkImage(track.artwork, Modifier.size(size).graphicsLayer { scaleX = playScale; scaleY = playScale }.artworkChromaticGlow(accent, SitaraRadius.Artwork, 0.56f), cornerRadius = SitaraRadius.Artwork)
    Spacer(Modifier.height(if (landscape) 18.dp else 20.dp)); Text(track.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = if (landscape) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    Text(track.artist, style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}
@Composable private fun CinemaLyricsShowcase(lines: List<LyricsLine>, activeIndex: Int, positionMs: Long, offsetMs: Long, accent: Color, centered: Boolean) {
    val red = LocalReducedMotion.current; val cur = lines.getOrNull(activeIndex) ?: return; val glow = lerp(accent, Color.White, 0.55f)
    AnimatedContent(activeIndex, transitionSpec = { if (red) SitaraMotion.orReduced<Float>(true, SitaraMotion.fade()).let { fadeIn(it) togetherWith fadeOut(it) } else (fadeIn(SitaraMotion.fade(260)) + slideInVertically { it / 5 }) togetherWith (fadeOut(SitaraMotion.fade(200)) + slideOutVertically { -it / 6 }) }, label = "cinemaLyric") { idx ->
        val l = lines.getOrNull(idx) ?: cur; val align = when { centered -> TextAlign.Center; l.voice == LyricVoice.OPPOSITE -> TextAlign.End; else -> TextAlign.Start }
        val actStyle = MaterialTheme.typography.headlineLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 30.sp else 36.sp, lineHeight = if (centered) 36.sp else 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, textDirection = TextDirection.Content, textAlign = align, shadow = Shadow(glow.copy(0.48f), Offset.Zero, 22f))
        val flank = MaterialTheme.typography.titleLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 19.sp else 22.sp, lineHeight = if (centered) 25.sp else 28.sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content, textAlign = align)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            if (!centered) lines.getOrNull(activeIndex - 1)?.let { Text(it.text, style = flank, color = Color.White.copy(0.30f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()) }
            if (l.isWordSynced) {
                Text(buildKaraokeLine(l.text, LyricsCursor.sweep(l, positionMs, offsetMs), Color.White, accent, 0.58f), style = actStyle, modifier = Modifier.fillMaxWidth())
            } else {
                Text(if (l.voice == LyricVoice.BACKGROUND && !l.text.startsWith("(")) "(${l.text})" else l.text, style = if (l.voice == LyricVoice.BACKGROUND) actStyle.copy(fontStyle = FontStyle.Italic, fontSize = 26.sp) else actStyle, color = Color.White, modifier = Modifier.fillMaxWidth())
            }
            if (!l.backgroundText.isNullOrBlank()) Text("(${l.backgroundText})", style = flank.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium), color = Color.White.copy(0.68f), modifier = Modifier.fillMaxWidth())
            lines.getOrNull(activeIndex + 1)?.let { Text(it.text, style = flank, color = Color.White.copy(0.34f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()) }
        }
    }
}
