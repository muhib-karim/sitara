package app.sitara.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.Library
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.OnlineHome
import app.sitara.music.feature.home.homeFeed
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.player.RadioStatus
import app.sitara.music.feature.player.SleepTimerStatus
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import java.io.IOException
import java.time.ZoneOffset
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking

internal class DemoPlayer(private var original: List<Track>, lyrics: Lyrics) : PlayerActions {
    private var queue = original; private var index = 0; private var removed: Pair<Int, Track>? = null
    private var dedupeUndo: Triple<List<Track>, Int, List<Track>>? = null
    var state by mutableStateOf(PlayerUiState(original.first(), true, 15_300, original.first().durationMs, original.drop(1), lyrics = LyricsState.Found(lyrics)))
        private set
    private fun select(target: Int) { index = target.coerceIn(queue.indices); state = state.copy(track = queue[index], durationMs = queue[index].durationMs, positionMs = 0, upNext = queue.drop(index + 1), failed = false) }
    override fun togglePlay() { state = state.copy(isPlaying = !state.isPlaying) }; override fun retryPlayback() { state = state.copy(isPlaying = true, failed = false) }
    override fun next() = select(index + 1); override fun previous() = select(index - 1)
    override fun seekTo(positionMs: Long) { state = state.copy(positionMs = positionMs.coerceIn(0, state.durationMs)) }
    override fun toggleShuffle() { val cur = queue[index]; queue = if (state.shuffled) original else listOf(cur) + queue.filter { it.id != cur.id }.reversed(); index = queue.indexOf(cur); state = state.copy(shuffled = !state.shuffled, upNext = queue.drop(index + 1)) }
    override fun cycleRepeat() { state = state.copy(repeatMode = RepeatMode.entries[(state.repeatMode.ordinal + 1) % RepeatMode.entries.size]) }
    override fun playQueueIndex(upNextIndex: Int) { if (upNextIndex in state.upNext.indices) select(index + 1 + upNextIndex) }
    override fun startSleepTimer(minutes: Int) { state = state.copy(sleepTimer = SleepTimerStatus.Counting(minutes * 60_000L)) }
    override fun extendSleepTimer(minutes: Int) { (state.sleepTimer as? SleepTimerStatus.Counting)?.let { state = state.copy(sleepTimer = SleepTimerStatus.Counting(it.remainingMs + minutes * 60_000L)) } }
    override fun sleepAtEndOfTrack() { state = state.copy(sleepTimer = SleepTimerStatus.EndOfTrack) }; override fun cancelSleepTimer() { state = state.copy(sleepTimer = SleepTimerStatus.Off) }
    override fun setSpeed(speed: Float) { state = state.copy(tuning = state.tuning.withSpeed(speed)) }; override fun setPitch(semitones: Int) { state = state.copy(tuning = state.tuning.withSemitones(semitones)) }; override fun resetTuning() { state = state.copy(tuning = PlaybackTuning()) }
    override fun startRadio() { state = state.copy(radio = RadioStatus.UNAVAILABLE) }; override fun toggleLike() { state = state.copy(liked = !state.liked) }
    override fun playNext(track: Track) = editQueue { add(index + 1, track) }; override fun addToQueue(track: Track) = editQueue { add(track) }
    override fun moveUpNext(from: Int, to: Int) { if (from in state.upNext.indices && to in state.upNext.indices) editQueue { add(index + 1 + to, removeAt(index + 1 + from)) } }
    override fun removeUpNext(index: Int) { if (index in state.upNext.indices) editQueue { removed = index to removeAt(this@DemoPlayer.index + 1 + index) } }
    override fun undoRemoveUpNext() { val (at, t) = removed ?: return; removed = null; editQueue { add((index + 1 + at).coerceAtMost(size), t) } }
    override fun shuffleUpNext() { if (state.upNext.size < 2) return; val s = state.upNext.shuffled(); queue = queue.take(index + 1) + s; state = state.copy(upNext = s, shuffled = true) }
    override fun dedupeUpNext() { val seen = HashSet<String>(); val kept = state.upNext.filter { seen.add(it.id) }; if (kept.size == state.upNext.size) return; val after = queue.take(index + 1) + kept; dedupeUndo = Triple(queue, index, after); queue = after; state = state.copy(upNext = kept) }
    override fun undoDedupeUpNext() { val (before, bi, after) = dedupeUndo ?: return; dedupeUndo = null; if (queue != after) return; queue = before; index = bi; state = state.copy(track = before[bi], durationMs = before[bi].durationMs, upNext = before.drop(bi + 1)) }
    override fun retryLyrics() = Unit; override fun chooseLyrics(providerId: String) = Unit; override fun toggleTranslation() = Unit
    override fun toggleTransliteration() { state = state.copy(showTransliteration = !state.showTransliteration) }; override fun retryTranslation() = Unit
    override fun setLyricsOffset(offsetMs: Long) { val l = SitaraSettings.MAX_LYRICS_OFFSET_MS; state = state.copy(lyricsOffsetMs = offsetMs.coerceIn(-l, l)) }
    override fun setTranslationLanguage(language: String) = Unit; override fun setEqualiser(equaliser: EqualiserSettings) { state = state.copy(equaliser = equaliser) }
    override fun openSystemEqualiser() = Unit; override fun setTrimDb(db: Int) { state = state.copy(trimDb = db) }
    private fun editQueue(change: MutableList<Track>.() -> Unit) { queue = queue.toMutableList().apply(change); state = state.copy(upNext = queue.drop(index + 1)) }
    fun play(tracks: List<Track>, start: Int) { if (tracks.isEmpty()) return; original = tracks; queue = tracks; select(start); state = state.copy(isPlaying = true, shuffled = false) }
}

internal class SampleDetailPages(private val source: FakeMusicSource = FakeMusicSource()) : DetailPages {
    override fun state(route: DetailRoute): StateFlow<DetailState> = MutableStateFlow(runBlocking { load(route) })
    override fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState> = MutableStateFlow(runBlocking { source.moodPage(route.params).let { FeedState.Ready(it.shelves, it.continuation) } })
    override fun stats(range: StatsRange): StateFlow<StatsState> = MutableStateFlow(StatsState.Ready(sampleListeningStats(range)))
    override fun retry(route: DetailRoute) = Unit
    private suspend fun load(route: DetailRoute): DetailState = when (route) {
        is DetailRoute.Artist -> source.artist(route.id)?.let(DetailState::ArtistReady); is DetailRoute.Album -> source.album(route.id)?.let(DetailState::AlbumReady)
        is DetailRoute.Playlist -> source.playlist(route.id)?.let(DetailState::PlaylistReady); DetailRoute.LikedSongs -> DetailState.LikedReady(source.library().likedTracks)
        is DetailRoute.UserPlaylist -> source.library().playlists.getOrNull(route.id.toInt() - 1)?.let { DetailState.UserPlaylistReady(UserPlaylist(route.id, it.title, it.tracks)) } ?: DetailState.Gone
        is DetailRoute.Mood -> error("Mood page"); DetailRoute.Stats -> error("Stats"); DetailRoute.Import -> error("Import")
        DetailRoute.Scrobbling -> error("Scrobbling"); DetailRoute.OnThisPhone, is DetailRoute.LocalGroup -> error("Phone"); DetailRoute.Backup -> error("Backup")
    } ?: DetailState.Failed
}

internal fun sampleListeningStats(range: StatsRange): ListeningStats {
    val scale = when (range) { StatsRange.WEEK -> 1; StatsRange.MONTH -> 4; StatsRange.YEAR -> 38; StatsRange.ALL_TIME -> 52 }
    val songs = SampleCatalog.tracks.mapIndexed { i, t -> val p = (14 - i).coerceAtLeast(1) * scale; SongTotal(t, p, p * t.durationMs * 9 / 10, lastPlayedAt = i.toLong()) }
    val byHour = listOf(0, 0, 0, 0, 0, 0, 1, 4, 6, 3, 1, 1, 2, 2, 1, 1, 2, 4, 6, 8, 9, 7, 4, 1)
    return ListeningStats.of(songs, byHour.flatMapIndexed { h, w -> List(w) { TimedListen(h * 3_600_000L, scale * 240_000L) } }, ZoneOffset.UTC)
}
internal fun sampleSavedLibrary(sample: Library) = SavedLibrary(sample.likedTracks, sample.playlists.flatMap { it.tracks }.distinctBy { it.id }.take(8), sample.playlists.mapIndexed { i, p -> PlaylistSummary(i + 1L, p.title, p.tracks.size, p.tracks.map { it.artwork }.distinct().take(4)) }, sample.albums, sample.artists)
internal fun sampleHomeFeed(page: HomePage, saved: SavedLibrary): HomeFeed = homeFeed(OnlineHome(page.chips, FeedState.Ready(page.shelves, page.continuation)), saved.recent, saved.liked, saved.playlists, saved.albums)

private val NAMED_COVER_ASSET = Regex("^cover_(0[1-9]|10)\\.jpg$")
private val sampleCoverCache = LruCache<String, Bitmap>(16)

internal fun sampleImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context).components {
    add(Interceptor { chain ->
        val artwork = chain.request.data as? Artwork ?: return@Interceptor chain.proceed()
        val url = artwork.imageUrl.orEmpty()
        if (url.startsWith("sample:cover/")) {
            SuccessResult((loadSampleCoverAsset(context, url) ?: drawSampleCover(artwork)).asImage(), chain.request, DataSource.MEMORY_CACHE)
        } else {
            ErrorResult(null, chain.request, IOException("No sample cover for ${artwork.imageUrl}"))
        }
    })
}.coroutineContext(EmptyCoroutineContext).build()

private fun loadSampleCoverAsset(context: Context, url: String): Bitmap? {
    val suffix = url.removePrefix("sample:cover/")
    val file = if (NAMED_COVER_ASSET.matches(suffix)) suffix else "cover_%02d.jpg".format(((url.hashCode() and 0x7FFFFFFF) % 10) + 1)
    return sampleCoverCache.get("covers/$file") ?: runCatching { context.assets.open("covers/$file").use(BitmapFactory::decodeStream) }.getOrNull()?.also { sampleCoverCache.put("covers/$file", it) }
}

private fun drawSampleCover(artwork: Artwork): Bitmap {
    val colors = artwork.colors.ifEmpty { listOf(0xFFE5A93B.toInt(), 0xFF6C5CE7.toInt(), 0xFF0E1118.toInt()) }
    val c0 = colors[0]; val c1 = colors.getOrElse(1) { c0 }; val c2 = colors.getOrElse(2) { blend(c1, 0xFF0A0C12.toInt(), 0.72f) }
    val seed = (artwork.imageUrl.orEmpty().hashCode() xor colors.fold(17) { acc, c -> acc * 31 + c }) and 0x7FFFFFFF
    val s = 512f; val bitmap = Bitmap.createBitmap(s.toInt(), s.toInt(), Bitmap.Config.ARGB_8888); val c = Canvas(bitmap); val p = Paint(Paint.ANTI_ALIAS_FLAG); val path = Path()
    fun bg(a: Int, b: Int, v: Boolean = false) { p.shader = LinearGradient(0f, 0f, if (v) 0f else s, s, a, b, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null }
    fun stroke(col: Int, w: Float) { p.style = Paint.Style.STROKE; p.strokeWidth = s * w; p.color = col }
    when (seed % 12) {
        0 -> { bg(c2, blend(c1, c2, 0.45f)); p.color = withAlpha(c0, 215); path.apply { moveTo(s * 0.14f, s); lineTo(s * 0.14f, s * 0.48f); arcTo(RectF(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.82f), 180f, 180f, false); lineTo(s * 0.86f, s); close() }; c.drawPath(path, p); p.color = withAlpha(c1, 185); path.reset(); path.apply { moveTo(0f, s * 0.72f); lineTo(s, s * 0.24f); lineTo(s, s); lineTo(0f, s); close() }; c.drawPath(path, p); p.color = withAlpha(blend(c0, Color.WHITE, 0.5f), 220); c.drawCircle(s * 0.30f, s * 0.26f, s * 0.06f, p); stroke(Color.argb(110, 255, 255, 255), 0.008f); c.drawCircle(s * 0.5f, s * 0.48f, s * 0.24f, p) }
        1 -> { p.shader = LinearGradient(0f, 0f, 0f, s, intArrayOf(c2, blend(c0, c1, 0.45f), c0, c2), floatArrayOf(0f, 0.44f, 0.62f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = RadialGradient(s * 0.5f, s * 0.56f, s * 0.46f, withAlpha(blend(c0, Color.WHITE, 0.55f), 165), Color.TRANSPARENT, Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null; p.color = Color.argb(165, 255, 250, 240); c.drawRect(0f, s * 0.56f, s, s * 0.566f, p); var st = seed or 1; for (i in 0 until 240) { st = st * 1103515245 + 12345; val gx = ((st ushr 16) and 0x3FF) / 1023f * s; st = st * 1103515245 + 12345; val gy = ((st ushr 16) and 0x3FF) / 1023f * s; p.color = Color.argb(if (i % 3 == 0) 42 else 22, 255, 255, 255); c.drawCircle(gx, gy, s * 0.003f, p) } }
        2 -> { bg(c0, c1); stroke(c2, 0.012f); for (b in 0 until 10) { val by = s * (0.12f + b * 0.088f); p.color = if (b % 2 == 0) withAlpha(c2, 165) else Color.argb(145, 255, 255, 255); path.reset(); path.moveTo(0f, by); var x = 0f; while (x <= s) { path.lineTo(x, by + sin(x / s * PI.toFloat() * 2.2f + b * 0.7f) * s * 0.045f); x += s / 48f }; c.drawPath(path, p) }; p.style = Paint.Style.FILL; p.color = withAlpha(blend(c0, Color.WHITE, 0.45f), 205); c.drawCircle(s * 0.72f, s * 0.28f, s * 0.11f, p) }
        3 -> { p.color = blend(c2, 0xFF0E1016.toInt(), 0.55f); c.drawRect(0f, 0f, s, s, p); p.color = c0; c.drawRect(s * 0.08f, s * 0.08f, s * 0.58f, s * 0.58f, p); p.color = c1; c.drawRect(s * 0.58f, s * 0.34f, s * 0.92f, s * 0.92f, p); p.color = blend(c0, Color.WHITE, 0.65f); c.drawCircle(s * 0.33f, s * 0.75f, s * 0.14f, p); stroke(Color.argb(120, 255, 255, 255), 0.008f); c.drawLine(s * 0.08f, s * 0.58f, s * 0.92f, s * 0.58f, p); c.drawLine(s * 0.58f, s * 0.08f, s * 0.58f, s * 0.92f, p) }
        4 -> { bg(c2, blend(c1, c2, 0.7f), true); p.shader = RadialGradient(s * 0.50f, s * 0.48f, s * 0.44f, intArrayOf(withAlpha(c0, 235), withAlpha(c1, 140), Color.TRANSPARENT), floatArrayOf(0.28f, 0.58f, 1f), Shader.TileMode.CLAMP); c.drawCircle(s * 0.50f, s * 0.48f, s * 0.44f, p); p.shader = null; p.color = blend(c2, 0xFF07080D.toInt(), 0.85f); c.drawCircle(s * 0.53f, s * 0.50f, s * 0.22f, p); stroke(Color.argb(145, 255, 255, 255), 0.006f); c.drawLine(s * 0.10f, s * 0.48f, s * 0.90f, s * 0.48f, p) }
        5 -> { bg(c2, c1); listOf(Triple(0.30f, c0, 155), Triple(0.46f, blend(c0, Color.WHITE, 0.35f), 145), Triple(0.64f, c1, 165)).forEachIndexed { idx, (crest, col, a) -> p.color = withAlpha(col, a); path.reset(); path.moveTo(0f, s); var x = 0f; while (x <= s) { path.lineTo(x, s * crest + sin(x / s * PI.toFloat() * (2.2f + idx * 0.6f) + idx * 1.4f) * s * 0.11f); x += s / 48f }; path.lineTo(s, s); path.close(); c.drawPath(path, p) } }
        6 -> { bg(blend(c2, c1, 0.3f), c2); p.shader = LinearGradient(s * 0.25f, 0f, s * 0.92f, s * 0.85f, withAlpha(blend(c0, Color.WHITE, 0.5f), 210), Color.TRANSPARENT, Shader.TileMode.CLAMP); path.apply { moveTo(s * 0.32f, s * 0.16f); lineTo(s * 0.95f, s * 0.44f); lineTo(s * 0.95f, s); lineTo(s * 0.32f, s * 0.72f); close() }; c.drawPath(path, p); p.shader = null; p.color = c0; c.drawRoundRect(RectF(s * 0.20f, s * 0.14f, s * 0.48f, s * 0.84f), s * 0.04f, s * 0.04f, p); p.color = withAlpha(Color.WHITE, 190); c.drawRect(s * 0.20f, s * 0.14f, s * 0.22f, s * 0.84f, p) }
        7 -> { bg(c1, c2); val cx = s * 0.5f; val r = s * 0.62f; for (i in 0 until 12) { val a0 = i * (2f * PI.toFloat() / 12f); val a1 = a0 + 0.20f; p.color = withAlpha(if (i % 2 == 0) c0 else blend(c0, Color.WHITE, 0.4f), if (i % 2 == 0) 170 else 95); path.reset(); path.moveTo(cx, cx); path.lineTo(cx + cos(a0) * r, cx + sin(a0) * r); path.lineTo(cx + cos(a1) * r, cx + sin(a1) * r); path.close(); c.drawPath(path, p) }; p.color = blend(c0, Color.WHITE, 0.6f); c.drawCircle(cx, cx, s * 0.11f, p); stroke(Color.argb(150, 255, 255, 255), 0.008f); c.drawCircle(cx, cx, s * 0.22f, p); c.drawCircle(cx, cx, s * 0.34f, p) }
        8 -> { bg(c1, c2); p.color = withAlpha(c0, 200); path.apply { moveTo(s * 0.22f, s * 0.86f); cubicTo(s * 0.12f, s * 0.42f, s * 0.42f, s * 0.14f, s * 0.78f, s * 0.18f); cubicTo(s * 0.84f, s * 0.56f, s * 0.56f, s * 0.82f, s * 0.22f, s * 0.86f); close() }; c.drawPath(path, p); p.color = withAlpha(Color.WHITE, 75); for (row in 1..6) for (col in 1..6) c.drawCircle(s * col / 7f, s * row / 7f, s * (0.012f + (col + row) * 0.0018f), p) }
        9 -> { bg(blend(c1, c2, 0.5f), c2); val ox = s * 0.24f; val oy = s * 0.76f; p.style = Paint.Style.STROKE; for (k in 1..8) { p.strokeWidth = s * (0.022f - k * 0.0018f).coerceAtLeast(0.005f); p.color = withAlpha(if (k % 2 == 0) c1 else c0, (240 - k * 20).coerceAtLeast(60)); c.drawCircle(ox, oy, s * k * 0.11f, p) }; p.style = Paint.Style.FILL; p.color = blend(c0, Color.WHITE, 0.65f); c.drawCircle(ox, oy, s * 0.045f, p) }
        10 -> { p.color = c2; c.drawRect(0f, 0f, s, s, p); listOf(c0, c1, blend(c0, Color.WHITE, 0.42f), blend(c1, c2, 0.45f), c0).forEachIndexed { idx, col -> val off = (idx - 1) * s * 0.22f; p.color = withAlpha(col, 210); path.reset(); path.apply { moveTo(off, s); lineTo(off + s * 0.18f, s); lineTo(off + s * 0.74f, 0f); lineTo(off + s * 0.56f, 0f); close() }; c.drawPath(path, p) }; stroke(Color.argb(140, 255, 255, 255), 0.006f); c.drawRect(s * 0.06f, s * 0.06f, s * 0.94f, s * 0.94f, p) }
        else -> { bg(c2, c1); listOf(Triple(0.32f to 0.34f, 0.34f, c0), Triple(0.70f to 0.30f, 0.24f, blend(c0, Color.WHITE, 0.4f)), Triple(0.64f to 0.70f, 0.32f, c1), Triple(0.28f to 0.72f, 0.20f, blend(c1, c0, 0.5f))).forEach { (pt, r, col) -> val cx = s * pt.first; val cy = s * pt.second; val rr = s * r; p.shader = RadialGradient(cx, cy, rr, withAlpha(col, 210), withAlpha(col, 20), Shader.TileMode.CLAMP); c.drawCircle(cx, cy, rr, p); p.shader = null; stroke(Color.argb(115, 255, 255, 255), 0.006f); c.drawCircle(cx, cy, rr * 0.92f, p); p.style = Paint.Style.FILL } }
    }
    p.style = Paint.Style.FILL; p.shader = RadialGradient(s * 0.5f, s * 0.5f, s * 0.78f, intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(58, 6, 8, 14)), floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP); c.drawRect(0f, 0f, s, s, p); p.shader = null
    return bitmap
}
private fun withAlpha(argb: Int, alpha: Int) = (argb and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)
private fun blend(a: Int, b: Int, t: Float) = Color.rgb((Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(), (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(), (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt())
