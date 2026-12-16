package app.sitara.music.core.player

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioProfile
import android.media.audiofx.AudioEffect
import android.net.ConnectivityManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaConstants
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionCommands
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.localUriOf
import app.sitara.music.core.player.automix.MediaCodecRegionDecoder
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.core.player.automix.residualMatchDb
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.net.URLDecoder
import java.net.URLEncoder
import kotlin.math.roundToInt
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object ElapsedRealtimeTimeSource : AbstractLongTimeSource(DurationUnit.MILLISECONDS) { override fun read() = SystemClock.elapsedRealtime() }

interface PlayerPort {
    val isPlaying: Boolean; val positionMs: Long; val durationMs: Long
    fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean); fun reorder(entries: List<QueueEntry>, index: Int)
    fun insert(index: Int, entries: List<QueueEntry>); fun move(from: Int, to: Int); fun remove(index: Int)
    fun seekToItem(index: Int, positionMs: Long); fun seekTo(positionMs: Long); fun play(); fun pause()
    fun setRepeatMode(mode: RepeatMode); fun setPauseAtEndOfItem(enabled: Boolean); fun setTuning(tuning: PlaybackTuning); fun setSleepGain(gain: Float) {}
}

@OptIn(UnstableApi::class)
class Media3PlayerPort(private val player: ExoPlayer) : PlayerPort {
    internal val sleepGain = SleepGain(); internal val gain = PlayerGain(sleepGain) { player.volume = it }
    @Volatile private var tracks: Map<String, Track> = emptyMap(); fun track(id: String) = tracks[id]
    override val isPlaying get() = player.isPlaying; override val positionMs get() = player.currentPosition
    override val durationMs get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0
    override fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean) { tracks = entries.associate { it.track.id to it.track }; player.setMediaItems(entries.map(::toItem), index, 0); player.prepare(); player.playWhenReady = play }
    override fun reorder(entries: List<QueueEntry>, index: Int) { val cur = player.currentMediaItemIndex; val cnt = player.mediaItemCount; if (cur + 1 < cnt) player.removeMediaItems(cur + 1, cnt); if (cur > 0) player.removeMediaItems(0, cur); player.addMediaItems(0, entries.take(index).map(::toItem)); player.addMediaItems(entries.drop(index + 1).map(::toItem)) }
    override fun insert(index: Int, entries: List<QueueEntry>) { tracks = tracks + entries.associate { it.track.id to it.track }; player.addMediaItems(index, entries.map(::toItem)) }
    override fun move(from: Int, to: Int) = player.moveMediaItem(from, to); override fun remove(index: Int) = player.removeMediaItem(index)
    override fun seekToItem(index: Int, positionMs: Long) = player.seekTo(index, positionMs); override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    override fun play() { if (player.playbackState == Player.STATE_IDLE) player.prepare(); player.play() }; override fun pause() = player.pause()
    override fun setRepeatMode(mode: RepeatMode) { player.repeatMode = when (mode) { RepeatMode.OFF -> Player.REPEAT_MODE_OFF; RepeatMode.ALL -> Player.REPEAT_MODE_ALL; RepeatMode.ONE -> Player.REPEAT_MODE_ONE } }
    override fun setPauseAtEndOfItem(enabled: Boolean) { player.pauseAtEndOfMediaItems = enabled }
    override fun setTuning(tuning: PlaybackTuning) { player.playbackParameters = PlaybackParameters(tuning.speed, tuning.pitch) }
    override fun setSleepGain(gain: Float) = sleepGain.set(gain)
    private fun toItem(e: QueueEntry) = MediaItem.Builder().setMediaId(e.uid.toString()).setUri(StreamUriResolver.uriFor(e.track.id))
        .setMediaMetadata(MediaMetadata.Builder().setTitle(e.track.title).setArtist(e.track.artist).setAlbumTitle(e.track.album).setArtworkUri(e.track.artwork.imageUrl?.toUri()).build()).build()
}

@OptIn(UnstableApi::class)
internal class WordedErrors(player: Player, private val songFailed: () -> String = { "Couldn’t play this song. Try again, skip it, or play a download." }) : ForwardingSimpleBasePlayer(player) {
    private var worded: Pair<PlaybackException, PlaybackException>? = null
    override fun getState(): State { val st = super.getState(); val err = st.playerError ?: return st; val shown = worded?.takeIf { it.first === err }?.second ?: PlaybackException(songFailed(), err, err.errorCode).also { worded = err to it }; return st.buildUpon().setPlayerError(shown).build() }
}

data class ControllerIdentity(val packageName: String, val uid: Int, val isTrusted: Boolean, val isMediaNotification: Boolean, val isCar: Boolean)
enum class ControllerAccess { FULL, BROWSE, PLAYBACK_ONLY, REJECT }
object ControllerPolicy {
    val PLAYBACK_COMMANDS: Set<Int> = setOf(Player.COMMAND_PLAY_PAUSE, Player.COMMAND_PREPARE, Player.COMMAND_STOP, Player.COMMAND_SEEK_TO_DEFAULT_POSITION, Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM, Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM, Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_BACK, Player.COMMAND_SEEK_FORWARD, Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA, Player.COMMAND_GET_AUDIO_ATTRIBUTES, Player.COMMAND_RELEASE)
    val BROWSE_COMMANDS: Set<Int> = PLAYBACK_COMMANDS + Player.COMMAND_SET_MEDIA_ITEM
    fun access(c: ControllerIdentity, ownUid: Int) = when { c.isCar -> ControllerAccess.BROWSE; c.isMediaNotification -> ControllerAccess.PLAYBACK_ONLY; c.uid == ownUid -> ControllerAccess.FULL; c.isTrusted || c.uid in 0 until 10_000 -> ControllerAccess.PLAYBACK_ONLY; else -> ControllerAccess.REJECT }
}

@OptIn(UnstableApi::class)
internal object SessionActions {
    const val LIKE = "app.sitara.music.action.LIKE"; const val SHUFFLE = "app.sitara.music.action.SHUFFLE"; const val REPEAT = "app.sitara.music.action.REPEAT"
    val commands: SessionCommands = SessionCommands.Builder().apply { listOf(LIKE, SHUFFLE, REPEAT).forEach { add(SessionCommand(it, Bundle.EMPTY)) } }.build()
    fun buttons(c: Context, liked: Boolean, shuffled: Boolean, repeat: RepeatMode) = listOf(
        btn(LIKE, if (liked) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED, c.getString(if (liked) R.string.player_service_unlike else R.string.player_service_like)),
        btn(SHUFFLE, if (shuffled) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF, c.getString(if (shuffled) R.string.player_service_shuffle_off else R.string.player_service_shuffle)),
        when (repeat) { RepeatMode.OFF -> btn(REPEAT, CommandButton.ICON_REPEAT_OFF, c.getString(R.string.player_service_repeat_all)); RepeatMode.ALL -> btn(REPEAT, CommandButton.ICON_REPEAT_ALL, c.getString(R.string.player_service_repeat_one)); RepeatMode.ONE -> btn(REPEAT, CommandButton.ICON_REPEAT_ONE, c.getString(R.string.player_service_repeat_off)) },
    )
    private fun btn(a: String, i: Int, n: String) = CommandButton.Builder(i).setDisplayName(n).setSessionCommand(SessionCommand(a, Bundle.EMPTY)).build()
}

sealed interface BrowseId {
    val mediaId: String; sealed interface SongList : BrowseId
    data object Root : BrowseId { override val mediaId = "root" }; data object Recent : SongList { override val mediaId = "recent" }
    data object Liked : SongList { override val mediaId = "liked" }; data object Downloads : SongList { override val mediaId = "downloads" }
    data object Library : BrowseId { override val mediaId = "library" }; data object Playlists : BrowseId { override val mediaId = "playlists" }
    data object Albums : BrowseId { override val mediaId = "albums" }; data object Artists : BrowseId { override val mediaId = "artists" }
    data class Playlist(val id: Long) : SongList { override val mediaId get() = "playlist/$id" }
    data class Album(val id: String) : SongList { override val mediaId get() = "album/${esc(id)}" }
    data class Artist(val id: String) : SongList { override val mediaId get() = "artist/${esc(id)}" }
    data class Search(val query: String) : SongList { override val mediaId get() = "search/${esc(query)}" }
    data class Song(val parent: SongList, val trackId: String) : BrowseId { override val mediaId get() = "song/${esc(parent.mediaId)}/${esc(trackId)}" }
    companion object {
        private val fixed = listOf(Root, Recent, Liked, Downloads, Library, Playlists, Albums, Artists).associateBy { it.mediaId }
        fun parse(mediaId: String): BrowseId? {
            fixed[mediaId]?.let { return it }; val p = mediaId.split('/'); val v = p.getOrNull(1)?.let(::unesc)?.takeIf { it.isNotEmpty() } ?: return null
            return when { p.size == 2 && p[0] == "playlist" -> v.toLongOrNull()?.let(::Playlist); p.size == 2 && p[0] == "album" -> Album(v); p.size == 2 && p[0] == "artist" -> Artist(v); p.size == 2 && p[0] == "search" -> Search(v); p.size == 3 && p[0] == "song" -> (parse(v) as? SongList)?.let { pr -> unesc(p[2])?.takeIf { it.isNotEmpty() }?.let { Song(pr, it) } }; else -> null }
        }
        private fun esc(s: String) = URLEncoder.encode(s, "UTF-8"); private fun unesc(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrNull()
    }
}

data class BrowseNode(val id: BrowseId, val title: String, val subtitle: String? = null, val artworkUrl: String? = null) { val playable get() = id is BrowseId.Song }
interface LibraryContent { suspend fun recentlyPlayed(): List<Track>; suspend fun likedSongs(): List<Track>; suspend fun downloadedSongs(): List<Track>; suspend fun playlists(): List<PlaylistSummary>; suspend fun playlistSongs(id: Long): List<Track>; suspend fun savedAlbums(): List<Album>; suspend fun savedArtists(): List<Artist>; suspend fun albumSongs(id: String): List<Track>; suspend fun artistSongs(id: String): List<Track>; suspend fun searchSongs(query: String): List<Track> }
interface BrowseLabels {
    val recentlyPlayed get() = "Recently played"; val likedSongs get() = "Liked songs"; val downloads get() = "Downloads"; val downloadsSubtitle get() = "Play with no connection"
    val library get() = "Library"; val playlists get() = "Playlists"; val albums get() = "Albums"; val artists get() = "Artists"
    fun songCount(count: Int) = if (count == 1) "1 song" else "$count songs"; companion object { val English: BrowseLabels = object : BrowseLabels {} }
}
internal class ResourceBrowseLabels(private val c: Context) : BrowseLabels {
    override val recentlyPlayed get() = c.getString(R.string.player_service_recently_played); override val likedSongs get() = c.getString(R.string.player_service_liked_songs)
    override val downloads get() = c.getString(R.string.player_service_downloads); override val downloadsSubtitle get() = c.getString(R.string.player_service_downloads_subtitle)
    override val library get() = c.getString(R.string.player_service_library); override val playlists get() = c.getString(R.string.player_service_playlists)
    override val albums get() = c.getString(R.string.player_service_albums); override val artists get() = c.getString(R.string.player_service_artists)
    override fun songCount(count: Int) = c.resources.getQuantityString(R.plurals.player_service_song_count, count, count)
}
class LibraryBrowser(private val content: LibraryContent, private val labels: BrowseLabels = BrowseLabels.English) {
    private var lastList: Pair<BrowseId.SongList, List<Track>>? = null; val root = BrowseNode(BrowseId.Root, "Sitara")
    suspend fun children(parent: BrowseId): List<BrowseNode>? = when (parent) {
        BrowseId.Root -> listOf(BrowseNode(BrowseId.Recent, labels.recentlyPlayed), BrowseNode(BrowseId.Liked, labels.likedSongs), BrowseNode(BrowseId.Downloads, labels.downloads, labels.downloadsSubtitle), BrowseNode(BrowseId.Library, labels.library))
        BrowseId.Library -> listOf(BrowseNode(BrowseId.Playlists, labels.playlists), BrowseNode(BrowseId.Albums, labels.albums), BrowseNode(BrowseId.Artists, labels.artists))
        BrowseId.Playlists -> content.playlists().map { BrowseNode(BrowseId.Playlist(it.id), it.name, labels.songCount(it.songCount), it.artwork?.imageUrl) }
        BrowseId.Albums -> content.savedAlbums().map { BrowseNode(BrowseId.Album(it.id), it.title, it.artist, it.artwork.imageUrl) }
        BrowseId.Artists -> content.savedArtists().map { BrowseNode(BrowseId.Artist(it.id), it.name, artworkUrl = it.artwork.imageUrl) }
        is BrowseId.SongList -> songs(parent, parent is BrowseId.Search).map { BrowseNode(BrowseId.Song(parent, it.id), it.title, it.artist, it.artwork.imageUrl) }
        is BrowseId.Song -> null
    }
    suspend fun item(id: BrowseId): BrowseNode? {
        val p = when (id) { BrowseId.Root -> return root; BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, BrowseId.Library -> BrowseId.Root; BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists -> BrowseId.Library; is BrowseId.Playlist -> BrowseId.Playlists; is BrowseId.Album -> BrowseId.Albums; is BrowseId.Artist -> BrowseId.Artists; is BrowseId.Search -> return BrowseNode(id, id.query); is BrowseId.Song -> id.parent }
        return children(p)?.firstOrNull { it.id == id }
    }
    suspend fun queueFor(song: BrowseId.Song): Pair<List<Track>, Int>? { val p = song.parent; val reused = songs(p, p is BrowseId.Album || p is BrowseId.Artist || p is BrowseId.Search); val tracks = if (reused.any { it.id == song.trackId }) reused else songs(p, false); return tracks.indexOfFirst { it.id == song.trackId }.takeIf { it >= 0 }?.let { tracks to it } }
    suspend fun search(query: String) = children(BrowseId.Search(query.trim())).orEmpty()
    suspend fun voiceQueue(query: String) = if (query.isBlank()) content.likedSongs() else songs(BrowseId.Search(query.trim()), false)
    private suspend fun songs(list: BrowseId.SongList, reuse: Boolean): List<Track> {
        if (reuse) lastList?.let { (id, tracks) -> if (id == list) return tracks }
        val tracks = when (list) { BrowseId.Recent -> content.recentlyPlayed(); BrowseId.Liked -> content.likedSongs(); BrowseId.Downloads -> content.downloadedSongs(); is BrowseId.Playlist -> content.playlistSongs(list.id); is BrowseId.Album -> content.albumSongs(list.id); is BrowseId.Artist -> content.artistSongs(list.id); is BrowseId.Search -> if (list.query.isBlank()) emptyList() else try { content.searchSongs(list.query) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() } }
        lastList = list to tracks; return tracks
    }
}
@OptIn(UnstableApi::class)
internal fun BrowseNode.toMediaItem(): MediaItem = MediaItem.Builder().setMediaId(id.mediaId).setMediaMetadata(
    MediaMetadata.Builder().setTitle(title).setArtist(subtitle).setArtworkUri(artworkUrl?.toUri()).setIsPlayable(playable).setIsBrowsable(!playable)
        .setMediaType(when (id) { BrowseId.Root, BrowseId.Library -> MediaMetadata.MEDIA_TYPE_FOLDER_MIXED; BrowseId.Playlists -> MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS; BrowseId.Albums -> MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS; BrowseId.Artists -> MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS; BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, is BrowseId.Playlist, is BrowseId.Search -> MediaMetadata.MEDIA_TYPE_PLAYLIST; is BrowseId.Album -> MediaMetadata.MEDIA_TYPE_ALBUM; is BrowseId.Artist -> MediaMetadata.MEDIA_TYPE_ARTIST; is BrowseId.Song -> MediaMetadata.MEDIA_TYPE_MUSIC })
        .setExtras(when (id) { BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists -> bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM); is BrowseId.SongList -> bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM); else -> null }).build(),
).build()

object PlaybackEngineRegistry {
    private val _engine = MutableStateFlow<PlaybackEngine?>(null); val engine: StateFlow<PlaybackEngine?> = _engine.asStateFlow()
    private val _blend = MutableStateFlow<AutomixBlend?>(null); val blend: StateFlow<AutomixBlend?> = _blend.asStateFlow()
    internal val spectrumTap = AudioSpectrumTap(); val spectrum: StateFlow<SpectrumFrame> get() = spectrumTap.spectrum
    private val _signalPath = MutableStateFlow<AudioSignalPath?>(null); val signalPath: StateFlow<AudioSignalPath?> = _signalPath.asStateFlow()
    @Volatile var audioSessionId = SystemEqualiserSession.NO_SESSION; internal set
    internal fun attach(e: PlaybackEngine) { _engine.value = e }; internal fun detach(e: PlaybackEngine) { _engine.compareAndSet(e, null) }
    internal fun showBlend(b: AutomixBlend?) { _blend.value = b }; internal fun updateSignalPath(p: AudioSignalPath?) { _signalPath.value = p }
}

interface PlaybackDependencies {
    val streamResolver: StreamResolver; val downloadCache: Cache; val playbackSettings: Flow<SitaraSettings>; val libraryContent: LibraryContent
    val songBeats: SongBeatsStore? get() = null
    val sponsorBlock: SponsorBlockSource? get() = null
    fun onListened(listen: Listen); fun onPlayStarted(track: Track); fun songGainDb(trackId: String): Flow<Int>
    fun isLiked(trackId: String): Flow<Boolean>; fun setLiked(track: Track, liked: Boolean); suspend fun savedQueue(): SavedQueue?; fun saveQueue(queue: SavedQueue)
}

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main); internal var session: MediaLibrarySession? = null; private set; internal val callback = SessionCallback()
    private lateinit var libraryBrowser: LibraryBrowser; private var engine: PlaybackEngine? = null; private var currentLiked = false; private lateinit var dependencies: PlaybackDependencies
    internal val leveller = LoudnessLeveller(); private val tailLeveller = LoudnessLeveller(); internal val equaliser = Equaliser(); internal val tailEqualiser = Equaliser()
    private val soundProcessor = SoundAudioProcessor(leveller, equaliser, SpatialSoundstage(), PlaybackEngineRegistry.spectrumTap)
    private val tailSoundProcessor = SoundAudioProcessor(tailLeveller, tailEqualiser, SpatialSoundstage())
    private var equaliserChoice = EqualiserSettings(); private var latestSettings = SitaraSettings(); private var systemEqualiserAvailable = false
    private val audioRouteRevision = MutableStateFlow(0)
    private var audioManager: AudioManager? = null
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) { audioRouteRevision.value++ }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) { audioRouteRevision.value++ }
    }
    private val systemEqualiser = SystemEqualiserSession { open, sid -> sendBroadcast(Intent(if (open) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sid).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName).putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)) }
    internal lateinit var crossfader: Crossfader; private lateinit var analyser: SongAnalyser; internal lateinit var player: ExoPlayer; internal lateinit var tail: ExoPlayer

    override fun onCreate() {
        super.onCreate(); val deps = application as PlaybackDependencies; dependencies = deps; libraryBrowser = LibraryBrowser(deps.libraryContent, ResourceBrowseLabels(this))
        val streams = PrefetchingStreamResolver(deps.streamResolver, scope, ElapsedRealtimeTimeSource); lateinit var port: Media3PlayerPort
        val mediaSources = DefaultMediaSourceFactory(CacheDataSource.Factory().setCache(deps.downloadCache).setUpstreamDataSourceFactory(ResolvingDataSource.Factory(DefaultDataSource.Factory(this), StreamUriResolver(streams) { port.track(it) })).setCacheWriteDataSinkFactory(null))
        val music = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        fun buildPlayer(proc: SoundAudioProcessor, focus: Boolean) = ExoPlayer.Builder(this).setMediaSourceFactory(mediaSources).setRenderersFactory(SoundRenderersFactory(this, proc)).setAudioAttributes(music, focus).apply { if (focus) setHandleAudioBecomingNoisy(true) }.build()
        player = buildPlayer(soundProcessor, true); tail = buildPlayer(tailSoundProcessor, false); systemEqualiserAvailable = hasSystemEqualiser(); player.addListener(EqualiserListener()); port = Media3PlayerPort(player)
        val conn = getSystemService(ConnectivityManager::class.java); analyser = SongAnalyser(scope, deps.songBeats, MediaCodecRegionDecoder(this, streams, deps.downloadCache) { conn?.isActiveNetworkMetered == false })
        crossfader = Crossfader(player, tail, scope, { it.localConfiguration?.uri?.lastPathSegment?.let(port::track) }, analyser::beatsOf, onBlend = { p -> PlaybackEngineRegistry.showBlend(p?.outgoingGrid?.let { o -> p.incomingGrid?.let { AutomixBlend(o.bpm.roundToInt(), it.bpm.roundToInt(), p.bars) } }) }, processedMatchDb = { residualMatchDb(it, tailSoundProcessor.outputGainDb, soundProcessor.outputGainDb) }, sleepGain = port.sleepGain, sharedMainGain = port.gain) { tailLeveller.startFrom(leveller); tailEqualiser.trimDb = equaliser.trimDb }
        val eng = PlaybackEngine(port, scope, ElapsedRealtimeTimeSource, deps::onListened, deps::onPlayStarted) { track -> if (!deps.downloadCache.holdsWhole(StreamUriResolver.uriFor(track.id).toString())) streams.prepare(track) }
        player.addListener(EngineListener(eng)); engine = eng; session = MediaLibrarySession.Builder(this, WordedErrors(player) { getString(R.string.player_service_song_failed) }, callback).build()
        audioManager = runCatching { getSystemService(AudioManager::class.java) }.getOrNull()?.also { am ->
            runCatching { am.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper())) }
        }
        PlaybackEngineRegistry.attach(eng); observe(eng, deps)
    }

    private fun observe(engine: PlaybackEngine, deps: PlaybackDependencies) {
        scope.launch { restoreSavedQueue(engine); engine.markQueueRestored(); keepSaving(engine, deps::saveQueue) }
        val curId = engine.state.map { it.queue.current?.id }.distinctUntilChanged()
        scope.launch { curId.flatMapLatest { it?.let(deps::songGainDb) ?: flowOf(0) }.catch { emit(0) }.collect { equaliser.trimDb = it } }
        scope.launch { combine(curId.flatMapLatest { it?.let(deps::isLiked) ?: flowOf(false) }.catch { emit(false) }, engine.state.map { it.queue.shuffled to it.queue.repeatMode }.distinctUntilChanged()) { l, (s, r) -> Triple(l, s, r) }.distinctUntilChanged().collect { (l, s, r) -> currentLiked = l; session?.setMediaButtonPreferences(SessionActions.buttons(this@PlaybackService, l, s, r)) } }
        scope.launch { combine(engine.state.map { it.queue.current to it.queue.upNext.firstOrNull() }.distinctUntilChanged(), deps.playbackSettings.map { it.automix }) { s, on -> s to on }.collect { (s, on) -> analyser.enabled = on; analyser.follow(s.first, s.second) } }
        scope.launch {
            combine(curId, deps.playbackSettings.map { it.sponsorBlockEnabled }.distinctUntilChanged()) { id, enabled -> id to enabled }
                .distinctUntilChanged()
                .collectLatest { (id, enabled) ->
                    val source = deps.sponsorBlock
                    if (!enabled || source == null || id == null || localUriOf(id) != null) {
                        engine.setSponsorSegments(id, emptyList())
                    } else {
                        val segs = try {
                            withContext(Dispatchers.IO) { source.segments(id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                        engine.setSponsorSegments(id, segs)
                    }
                }
        }
        scope.launch {
            combine(
                engine.state.map { it.isPlaying }.distinctUntilChanged(),
                engine.sponsorSegments.map { it.isNotEmpty() }.distinctUntilChanged(),
            ) { playing, hasSegments -> playing && hasSegments }
                .distinctUntilChanged()
                .collectLatest { active ->
                    while (active) {
                        engine.onProgress(player.currentPosition)
                        delay(250L)
                    }
                }
        }
        scope.launch {
            combine(deps.playbackSettings, curId, audioRouteRevision) { s, _, _ -> s }.collect { s ->
                latestSettings = s; listOf(soundProcessor, tailSoundProcessor).forEach { it.pureBypass = s.pureBypass; it.vocalCut = s.vocalCut.coerceIn(0f, 1f); it.crossfeedStrength = s.crossfeed.strength }
                listOf(leveller, tailLeveller).forEach { it.enabled = s.normalisation && !s.pureBypass; it.targetLufs = s.targetLufs }
                equaliserChoice = s.equaliser; routeEqualiser(); crossfader.windowMs = s.crossfadeSeconds * 1_000L; crossfader.automix = s.automix
                val skip = s.skipSilence && !s.pureBypass; player.skipSilenceEnabled = skip; tail.skipSilenceEnabled = skip
                val (outputRoute, bitExactHardware) = detectAudioHardwareRoute(
                    context = this@PlaybackService,
                    sampleRateHz = soundProcessor.lastSampleRateHz,
                    channelCount = soundProcessor.lastChannelCount,
                    isFloat = soundProcessor.lastIsFloat,
                )
                PlaybackEngineRegistry.updateSignalPath(
                    AudioSignalPathBuilder.build(
                        stream = null,
                        settings = s,
                        sampleRateHz = soundProcessor.lastSampleRateHz,
                        channelCount = soundProcessor.lastChannelCount,
                        isFloat = soundProcessor.lastIsFloat,
                        outputGainDb = soundProcessor.outputGainDb,
                        isLocal = engine.state.value.queue.current?.isLocal == true,
                        nativeEngine = SitaraNativeCore.backendLabel,
                        outputRoute = outputRoute,
                        bitExactHardware = bitExactHardware,
                    ),
                )
            }
        }
    }

    private fun routeEqualiser() {
        val bIn = equaliserChoice.builtIn(systemEqualiserAvailable); equaliser.settings = bIn; tailEqualiser.settings = bIn
        val w = if (bIn.enabled) bIn.spatialWidth else 0f; val b = if (bIn.enabled) bIn.bassWarmth else 0f; listOf(soundProcessor, tailSoundProcessor).forEach { it.spatialWidth = w; it.bassWarmth = b }
        systemEqualiser.update(equaliserChoice.systemActive(systemEqualiserAvailable) && (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING), player.audioSessionId)
    }
    internal fun onSessionAction(action: String): Boolean { val eng = engine ?: return false; when (action) { SessionActions.LIKE -> dependencies.setLiked(eng.state.value.queue.current ?: return false, !currentLiked); SessionActions.SHUFFLE -> eng.toggleShuffle(); SessionActions.REPEAT -> eng.cycleRepeat(); else -> return false }; return true }
    private suspend fun restoreSavedQueue(e: PlaybackEngine) { try { dependencies.savedQueue() } catch (c: CancellationException) { throw c } catch (_: Exception) { null }?.let(e::restore) }
    private fun Cache.holdsWhole(k: String) = ContentMetadata.getContentLength(getContentMetadata(k)).let { it > 0 && isCached(k, 0, it) }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onTaskRemoved(rootIntent: Intent?) { val p = session?.player; if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf() }
    override fun onDestroy() {
        runCatching { audioManager?.unregisterAudioDeviceCallback(deviceCallback) }
        audioManager = null
        engine?.checkpointListening(); engine?.savedQueue()?.let(dependencies::saveQueue); engine?.let(PlaybackEngineRegistry::detach); engine = null; scope.cancel(); systemEqualiser.close()
        PlaybackEngineRegistry.audioSessionId = SystemEqualiserSession.NO_SESSION; PlaybackEngineRegistry.updateSignalPath(null); crossfader.release(); player.release(); session?.release(); session = null; super.onDestroy()
    }

    private class SoundRenderersFactory(c: Context, private val proc: SoundAudioProcessor) : DefaultRenderersFactory(c) {
        override fun buildAudioSink(c: Context, f: Boolean, p: Boolean): AudioSink = DefaultAudioSink.Builder(c).setEnableFloatOutput(f).setEnableAudioOutputPlaybackParameters(p).setAudioProcessors(arrayOf(proc)).build()
    }
    private inner class EqualiserListener : Player.Listener {
        override fun onPlaybackStateChanged(s: Int) = routeEqualiser()
        override fun onAudioSessionIdChanged(sid: Int) { tail.audioSessionId = sid; PlaybackEngineRegistry.audioSessionId = sid; routeEqualiser() }
    }
    private class EngineListener(private val e: PlaybackEngine) : Player.Listener {
        override fun onMediaItemTransition(m: MediaItem?, r: Int) { m?.mediaId?.toLongOrNull()?.let(e::onItemTransition) }
        override fun onPlaybackStateChanged(s: Int) = e.onPlaybackStateChanged(s == Player.STATE_ENDED); override fun onIsPlayingChanged(p: Boolean) = e.refresh()
        override fun onPlayerError(err: PlaybackException) = e.onPlayerError(); override fun onPlayWhenReadyChanged(p: Boolean, r: Int) { if (r == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) e.onPausedAtEndOfItem() }
    }
    private fun <T : Any> lib(req: suspend () -> LibraryResult<T>) = SettableFuture.create<LibraryResult<T>>().also { res ->
        scope.launch { res.set(try { req() } catch (e: CancellationException) { res.cancel(false); throw e } catch (_: Exception) { LibraryResult.ofError(SessionError(SessionError.ERROR_IO, getString(R.string.player_service_catalogue_unreachable))) }) }
    }

    internal inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, ctrl: MediaSession.ControllerInfo): MediaSession.ConnectionResult =
            when (ControllerPolicy.access(ControllerIdentity(ctrl.packageName, ctrl.uid, ctrl.isTrusted, session.isMediaNotificationController(ctrl), session.isAutoCompanionController(ctrl) || session.isAutomotiveController(ctrl)), Process.myUid())) {
                ControllerAccess.FULL -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                ControllerAccess.PLAYBACK_ONLY -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.PLAYBACK_COMMANDS.toIntArray()).build()).setAvailableSessionCommands(SessionActions.commands).build()
                ControllerAccess.BROWSE -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.BROWSE_COMMANDS.toIntArray()).build()).setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(SessionActions.commands.commands).build()).build()
                ControllerAccess.REJECT -> MediaSession.ConnectionResult.reject()
            }
        override fun onPlaybackResumption(ms: MediaSession, ctrl: MediaSession.ControllerInfo, forPlay: Boolean) = SettableFuture.create<MediaItemsWithStartPosition>().also { res ->
            scope.launch { engine?.let { restoreSavedQueue(it) }; if (player.mediaItemCount == 0) res.setException(IllegalStateException("No saved queue to resume")) else res.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, player.currentPosition)) }
        }
        override fun onCustomCommand(s: MediaSession, c: MediaSession.ControllerInfo, cmd: SessionCommand, a: Bundle) = Futures.immediateFuture(SessionResult(if (onSessionAction(cmd.customAction)) SessionResult.RESULT_SUCCESS else SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        override fun onGetLibraryRoot(s: MediaLibrarySession, b: MediaSession.ControllerInfo, p: LibraryParams?) = Futures.immediateFuture(LibraryResult.ofItem(libraryBrowser.root.toMediaItem(), LibraryParams.Builder().setExtras(bundleOf(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM, MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE to MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)).build()))
        override fun onGetItem(s: MediaLibrarySession, b: MediaSession.ControllerInfo, id: String) = lib { BrowseId.parse(id)?.let { libraryBrowser.item(it) }?.let { LibraryResult.ofItem(it.toMediaItem(), null) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }
        override fun onGetChildren(s: MediaLibrarySession, b: MediaSession.ControllerInfo, pid: String, pg: Int, ps: Int, p: LibraryParams?) = lib { BrowseId.parse(pid)?.let { libraryBrowser.children(it) }?.let { LibraryResult.ofItemList(it.page(pg, ps).map(BrowseNode::toMediaItem), p) } ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE) }
        override fun onSearch(s: MediaLibrarySession, b: MediaSession.ControllerInfo, q: String, p: LibraryParams?) = lib { s.notifySearchResultChanged(b, q, libraryBrowser.search(q).size, p); LibraryResult.ofVoid() }
        override fun onGetSearchResult(s: MediaLibrarySession, b: MediaSession.ControllerInfo, q: String, pg: Int, ps: Int, p: LibraryParams?) = lib { LibraryResult.ofItemList(libraryBrowser.search(q).page(pg, ps).map(BrowseNode::toMediaItem), p) }
        override fun onSetMediaItems(ms: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>, si: Int, sp: Long) = SettableFuture.create<MediaItemsWithStartPosition>().also { res ->
            scope.launch {
                val picked = items.firstOrNull(); val q = try { picked?.let { if (it.mediaId.isEmpty() && it.requestMetadata.searchQuery != null) libraryBrowser.voiceQueue(it.requestMetadata.searchQuery!!).takeIf { v -> v.isNotEmpty() }?.let { v -> v to 0 } else (BrowseId.parse(it.mediaId) as? BrowseId.Song)?.let { s -> libraryBrowser.queueFor(s) } } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                val active = engine; if (q == null || active == null) res.setException(IllegalArgumentException("Nothing to play for ${picked?.mediaId}")) else { active.play(q.first, q.second); res.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, C.TIME_UNSET)) }
            }
        }
        override fun onAddMediaItems(ms: MediaSession, c: MediaSession.ControllerInfo, items: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFailedFuture(UnsupportedOperationException("Sitara does not accept external media items"))
    }
}

internal fun detectAudioHardwareRoute(
    context: Context,
    sampleRateHz: Int = 48_000,
    channelCount: Int = 2,
    isFloat: Boolean = true,
): Pair<AudioOutputRoute?, Boolean> {
    val am = runCatching { context.getSystemService(AudioManager::class.java) }.getOrNull() ?: return null to false
    val devices = runCatching { am.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }.getOrNull()?.toList().orEmpty()
    if (devices.isEmpty()) return null to false
    val usbDevice = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_USB_ACCESSORY
    }
    val wiredDevice = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            it.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            it.type == AudioDeviceInfo.TYPE_LINE_DIGITAL ||
            it.type == AudioDeviceInfo.TYPE_AUX_LINE
    }
    val btDevice = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && (it.type == AudioDeviceInfo.TYPE_BLE_HEADSET || it.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
    }
    val speakerDevice = devices.firstOrNull {
        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER || it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE
    }
    val route = when {
        usbDevice != null -> AudioOutputRoute.USB_DAC
        wiredDevice != null -> AudioOutputRoute.WIRED_HEADPHONES
        btDevice != null -> AudioOutputRoute.BLUETOOTH_AAC
        speakerDevice != null -> AudioOutputRoute.SPEAKER
        else -> null
    }
    val bitExact = hasDirectPcmCapability(am, route, usbDevice, sampleRateHz, channelCount, isFloat)
    return route to bitExact
}

private fun hasDirectPcmCapability(
    audioManager: AudioManager,
    route: AudioOutputRoute?,
    usbDevice: AudioDeviceInfo?,
    sampleRateHz: Int,
    channelCount: Int,
    isFloat: Boolean,
): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    if (route != AudioOutputRoute.USB_DAC && route != AudioOutputRoute.WIRED_HEADPHONES) return false
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && usbDevice != null) {
        val bitPerfect = runCatching {
            audioManager.getSupportedMixerAttributes(usbDevice).any {
                it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
            }
        }.getOrDefault(false)
        if (bitPerfect) return true
    }
    val attrs = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()
    val directSupport = runCatching {
        val encoding = if (isFloat) {
            android.media.AudioFormat.ENCODING_PCM_FLOAT
        } else {
            android.media.AudioFormat.ENCODING_PCM_16BIT
        }
        val channelMask = if (channelCount == 1) {
            android.media.AudioFormat.CHANNEL_OUT_MONO
        } else {
            android.media.AudioFormat.CHANNEL_OUT_STEREO
        }
        val format = android.media.AudioFormat.Builder()
            .setSampleRate(sampleRateHz.coerceIn(8_000, 384_000))
            .setChannelMask(channelMask)
            .setEncoding(encoding)
            .build()
        AudioManager.getDirectPlaybackSupport(format, attrs) != AudioManager.DIRECT_PLAYBACK_NOT_SUPPORTED
    }.getOrDefault(false)
    if (directSupport) return true
    return runCatching {
        audioManager.getDirectProfilesForAttributes(attrs).any { profile ->
            profile.encapsulationType == AudioProfile.AUDIO_ENCAPSULATION_TYPE_NONE &&
                (
                    profile.format == android.media.AudioFormat.ENCODING_PCM_16BIT ||
                        profile.format == android.media.AudioFormat.ENCODING_PCM_FLOAT ||
                        profile.format == android.media.AudioFormat.ENCODING_PCM_24BIT_PACKED ||
                        profile.format == android.media.AudioFormat.ENCODING_PCM_32BIT
                    )
        }
    }.getOrDefault(false)
}

internal fun <T> List<T>.page(page: Int, pageSize: Int): List<T> = (page.toLong() * pageSize).let { s -> if (s >= size) emptyList() else subList(s.toInt(), minOf(size.toLong(), s + pageSize).toInt()) }
