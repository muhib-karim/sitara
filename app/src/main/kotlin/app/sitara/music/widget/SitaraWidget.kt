package app.sitara.music.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.session.MediaButtonReceiver
import app.sitara.music.MainActivity
import app.sitara.music.R
import app.sitara.music.SitaraApplication
import app.sitara.music.core.designsystem.ArtworkPalette
import app.sitara.music.core.designsystem.CoverArt
import app.sitara.music.core.designsystem.CoverColors
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.loadCoverArt
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.PlaybackEngine
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.PlaybackSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal const val PROGRESS_STEP_MS = 15_000L
private val TALL_MIN_HEIGHT = 120.dp
internal val OpenPlayer = ActionParameters.Key<Boolean>(MainActivity.EXTRA_OPEN_PLAYER)
internal val brandArtwork = Artwork(listOf(SitaraColors.Saffron.toArgb()))

sealed interface WidgetState {
    data class Idle(val canResume: Boolean) : WidgetState
    data class NowPlaying(val track: Track, val playing: Boolean, val liked: Boolean, val failed: Boolean, val positionMs: Long, val durationMs: Long) : WidgetState {
        val progress: Float get() = if (durationMs <= 0) 0f else (positionMs.toFloat() / durationMs).coerceIn(0f, 1f)
    }
}

fun widgetState(snapshot: PlaybackSnapshot?, liked: Boolean, canResume: Boolean): WidgetState =
    snapshot?.queue?.current?.let { WidgetState.NowPlaying(it, snapshot.isPlaying, liked, snapshot.failed, snapshot.positionMs, snapshot.durationMs) } ?: WidgetState.Idle(canResume)

internal fun shownWidgetStates(states: StateFlow<WidgetState>, refresh: () -> Unit): Flow<WidgetState> = channelFlow {
    launch { states.map { it is WidgetState.NowPlaying && it.playing }.distinctUntilChanged().collectLatest { playing -> while (playing) { delay(PROGRESS_STEP_MS); refresh() } } }
    states.distinctUntilChanged { old, new -> old.drawn() == new.drawn() }.collect { send(it) }
}

private fun WidgetState.drawn() = if (this is WidgetState.NowPlaying) copy(positionMs = positionMs / PROGRESS_STEP_MS) else this

data class WidgetColors(val background: Int, val content: Int, val accent: Int, val onAccent: Int)

fun widgetColors(artwork: Artwork, cover: CoverColors?): WidgetColors =
    ArtworkPalette.coverTheme(artwork, cover, dark = true).run { WidgetColors(backdropTop, ArtworkPalette.inkOn(backdropTop), accent, onAccent) }

class SitaraWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext as SitaraApplication
        app.followPlayerOnWidgets()
        val dynamic = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && app.settings.settings.first().dynamicColor
        provideContent {
            val state by app.widgetStates.collectAsState()
            val artwork = (state as? WidgetState.NowPlaying)?.track?.artwork
            val art by produceState<CoverArt?>(null, artwork) { value = artwork?.let { loadCoverArt(context, it, 192) } }
            GlanceTheme { SitaraWidgetContent(state, art?.bitmap, if (dynamic) null else widgetColors(artwork ?: brandArtwork, art?.colors)) }
        }
    }
}

class SitaraWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SitaraWidget()
}

@Composable
fun SitaraWidgetContent(state: WidgetState, cover: Bitmap?, colors: WidgetColors?) {
    val context = LocalContext.current
    val ink = colors?.let(::Ink) ?: Ink.dynamic()
    val tall = LocalSize.current.height >= TALL_MIN_HEIGHT
    val surface = GlanceModifier.fillMaxSize().appWidgetBackground().background(ink.background).cornerRadius(24.dp)
    when (state) {
        is WidgetState.Idle -> Row(surface.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(ImageProvider(R.mipmap.ic_launcher), null, GlanceModifier.size(48.dp))
            Spacer(GlanceModifier.width(12.dp))
            Text(context.getString(R.string.app_name), GlanceModifier.defaultWeight(), TextStyle(ink.content, fontSize = 16.sp, fontWeight = FontWeight.Medium), maxLines = 1)
            val start = if (state.canResume) actionSendBroadcast(resumeIntent(context)) else actionStartActivity<MainActivity>()
            Text(
                context.getString(R.string.app_widget_play_something),
                GlanceModifier.height(48.dp).background(ink.accent).cornerRadius(24.dp).padding(horizontal = 20.dp, vertical = 14.dp).clickable(start),
                TextStyle(ink.onAccent, fontSize = 14.sp, fontWeight = FontWeight.Medium), maxLines = 1,
            )
        }
        is WidgetState.NowPlaying -> {
            val openPlayer = actionStartActivity<MainActivity>(actionParametersOf(OpenPlayer to true))
            if (tall) {
                Column(surface.padding(12.dp).clickable(openPlayer)) {
                    Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Cover(cover, ink)
                        Spacer(GlanceModifier.width(12.dp))
                        Titles(state, ink, GlanceModifier.defaultWeight())
                        Control(if (state.liked) R.drawable.widget_heart_filled else R.drawable.widget_heart, context.getString(if (state.liked) R.string.app_widget_unlike else R.string.app_widget_like), actionRunCallback<ToggleLike>(), if (state.liked) ink.accent else ink.content)
                    }
                    Spacer(GlanceModifier.defaultWeight())
                    LinearProgressIndicator(state.progress, GlanceModifier.fillMaxWidth().height(4.dp).cornerRadius(2.dp), ink.accent, ink.track)
                    Spacer(GlanceModifier.defaultWeight())
                    Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) { Transport(state, ink, 24) }
                }
            } else {
                Row(surface.padding(horizontal = 12.dp, vertical = 8.dp).clickable(openPlayer), verticalAlignment = Alignment.CenterVertically) {
                    Cover(cover, ink)
                    Spacer(GlanceModifier.width(12.dp))
                    Titles(state, ink, GlanceModifier.defaultWeight())
                    Transport(state, ink, 0)
                }
            }
        }
    }
}

private class Ink(val background: ColorProvider, val content: ColorProvider, val accent: ColorProvider, val onAccent: ColorProvider, val track: ColorProvider) {
    constructor(c: WidgetColors) : this(ColorProvider(Color(c.background)), ColorProvider(Color(c.content)), ColorProvider(Color(c.accent)), ColorProvider(Color(c.onAccent)), ColorProvider(Color(c.content).copy(0.24f)))

    companion object {
        @Composable
        fun dynamic() = GlanceTheme.colors.run { Ink(widgetBackground, onSurface, primary, onPrimary, surfaceVariant) }
    }
}

@Composable
private fun Cover(cover: Bitmap?, ink: Ink) {
    val mod = GlanceModifier.size(48.dp).cornerRadius(12.dp)
    if (cover == null) Box(mod.background(ink.track)) {} else Image(ImageProvider(cover), null, mod, ContentScale.Crop)
}

@Composable
private fun Titles(state: WidgetState.NowPlaying, ink: Ink, modifier: GlanceModifier) = Column(modifier) {
    Text(state.track.title, style = TextStyle(ink.content, fontSize = 15.sp, fontWeight = FontWeight.Medium), maxLines = 1)
    Text(if (state.failed) LocalContext.current.getString(R.string.app_widget_song_failed) else state.track.artist, style = TextStyle(ink.content, fontSize = 13.sp), maxLines = 1)
}

@Composable
private fun Transport(state: WidgetState.NowPlaying, ink: Ink, gap: Int) {
    val context = LocalContext.current
    Control(R.drawable.widget_previous, context.getString(R.string.app_widget_previous), actionRunCallback<SkipPrevious>(), ink.content)
    Spacer(GlanceModifier.width(gap.dp))
    val (icon, label) = when { state.failed -> R.drawable.widget_retry to R.string.app_widget_try_again; state.playing -> R.drawable.widget_pause to R.string.app_widget_pause; else -> R.drawable.widget_play to R.string.app_widget_play }
    Control(icon, context.getString(label), actionRunCallback<TogglePlayback>(), ink.onAccent, GlanceModifier.background(ink.accent).cornerRadius(24.dp))
    Spacer(GlanceModifier.width(gap.dp))
    Control(R.drawable.widget_next, context.getString(R.string.app_widget_next), actionRunCallback<SkipNext>(), ink.content)
}

@Composable
private fun Control(icon: Int, label: String, action: Action, tint: ColorProvider, modifier: GlanceModifier = GlanceModifier) =
    Box(modifier.size(48.dp).semantics { contentDescription = label }.clickable(action), Alignment.Center) {
        Image(ImageProvider(icon), null, GlanceModifier.size(24.dp), colorFilter = ColorFilter.tint(tint))
    }

internal fun resumeIntent(context: Context): Intent = Intent(Intent.ACTION_MEDIA_BUTTON)
    .setClass(context, MediaButtonReceiver::class.java)
    .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY))

private suspend fun onEngine(command: (PlaybackEngine) -> Unit) = withContext(Dispatchers.Main) { PlaybackEngineRegistry.engine.value?.also(command) != null }

class TogglePlayback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { if (!onEngine { it.togglePlay() }) context.sendBroadcast(resumeIntent(context)) }
}

class SkipNext : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { onEngine { it.next() } }
}

class SkipPrevious : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) { onEngine { it.previous() } }
}

class ToggleLike : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val track = withContext(Dispatchers.Main) { PlaybackEngineRegistry.engine.value?.state?.value?.queue?.current } ?: return
        val app = context.applicationContext as SitaraApplication
        app.setLiked(track, !app.isLiked(track.id).first())
    }
}
