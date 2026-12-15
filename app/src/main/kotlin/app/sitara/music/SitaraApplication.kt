package app.sitara.music

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.media3.datasource.cache.Cache
import app.sitara.music.core.data.SettingsRepository
import app.sitara.music.core.data.library.LibraryStore
import app.sitara.music.core.data.library.PlayHistoryRepository
import app.sitara.music.core.data.scrobble.ScrobbleAccounts
import app.sitara.music.core.designsystem.loadCoverArt
import app.sitara.music.core.designsystem.sitaraImageLoader
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.streamQuality
import app.sitara.music.core.player.DownloadDependencies
import app.sitara.music.core.player.LibraryContent
import app.sitara.music.core.player.PlaybackDependencies
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.PlayerController
import app.sitara.music.core.player.SongDownloads
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.lyrics.LyricsCache
import app.sitara.music.source.lyrics.LyricsChoices
import app.sitara.music.source.lyrics.LyricsSources
import app.sitara.music.source.lyrics.TranslationCache
import app.sitara.music.source.lyrics.kugouLyrics
import app.sitara.music.source.lyrics.lrclibLyrics
import app.sitara.music.source.lyrics.myMemoryTranslator
import app.sitara.music.source.scrobble.LastFmKeys
import app.sitara.music.source.youtube.YouTubeMusicSource
import app.sitara.music.source.youtube.installNewPipe
import app.sitara.music.source.youtube.lyricsProvider
import app.sitara.music.source.youtube.youTubeStreamResolver
import app.sitara.music.widget.SitaraWidget
import app.sitara.music.widget.SitaraWidgetReceiver
import app.sitara.music.widget.WidgetState
import app.sitara.music.widget.shownWidgetStates
import app.sitara.music.widget.widgetState
import coil3.SingletonImageLoader
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal suspend fun PlayHistoryRepository.recordUnlessPaused(listen: Listen, settings: Flow<SitaraSettings>) {
    if (!settings.first().pauseListeningHistory) record(listen)
}

@OptIn(ExperimentalCoroutinesApi::class)
class SitaraApplication : Application(), PlaybackDependencies, DownloadDependencies, SingletonImageLoader.Factory {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val youtube by lazy { YouTubeMusicSource() }
    val settings by lazy { SettingsRepository(this) }
    val library by lazy { LibraryStore(this) }
    private val lyricProviders by lazy { listOf(lrclibLyrics(lyricsCache("lrclib")), kugouLyrics(lyricsCache("kugou")), youtube.lyricsProvider(lyricsCache("youtube-music"))) }
    val lyrics: LyricsSources by lazy {
        LyricsSources(
            lyricProviders,
            object : LyricsChoices {
                override suspend fun get(trackId: String) = library.lyrics.choice(trackId)
                override suspend fun put(trackId: String, providerId: String) = library.lyrics.choose(trackId, providerId)
            },
        )
    }
    val translator by lazy {
        myMemoryTranslator(
            object : TranslationCache {
                override suspend fun get(trackId: String, providerId: String, language: String) = library.lyrics.translation(trackId, providerId, language)
                override suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) = library.lyrics.putTranslation(trackId, providerId, translation)
            },
        )
    }

    private fun lyricsCache(provider: String) = object : LyricsCache {
        override suspend fun get(trackId: String) = library.lyrics.get(trackId, provider)
        override suspend fun put(trackId: String, lyrics: CachedLyrics) = library.lyrics.put(trackId, provider, lyrics)
    }

    private val currentSettings by lazy { settings.settings.stateIn(appScope, SharingStarted.Eagerly, SitaraSettings()) }
    private val recordingResolver by lazy {
        val connectivity = getSystemService(ConnectivityManager::class.java)
        FormatRecordingResolver(youTubeStreamResolver { streamQuality(currentSettings.value, connectivity.onWifi()) })
    }
    override val streamResolver: StreamResolver get() = recordingResolver
    val streamFormats: StateFlow<Map<String, StreamFormat>> get() = recordingResolver.formats
    override val songDownloads by lazy { SongDownloads(this, youTubeStreamResolver { AudioQuality.HIGH }, appScope, settings.settings.map { it.downloadOnWifiOnly }.distinctUntilChanged()) }
    override val downloadCache: Cache get() = songDownloads.cache
    override val playbackSettings get() = settings.settings
    val player by lazy { PlayerController(this, appScope) }
    val connect by lazy { SitaraConnectBridge(appScope) }
    val exports by lazy {
        val exporter = DownloadExporter(songDownloads::downloaded, songDownloads::readWhole, library.lyrics, lyricProviders.map { it.id }, ::exportCover)
        DownloadExports(appScope, exporter) { DocumentTreeFolder(contentResolver, Uri.parse(it)) }
    }
    val scrobbling by lazy {
        val keys = LastFmKeys(BuildConfig.LASTFM_API_KEY, BuildConfig.LASTFM_SHARED_SECRET).takeIf { it.apiKey.isNotBlank() && it.secret.isNotBlank() }
        Scrobbling(this, ScrobbleAccounts(this), library.scrobbles, keys) { it.id in library.likedSongs.ids.first() || library.playlists.inAnyPlaylist(it.id) }
    }
    val widgetStates: StateFlow<WidgetState> by lazy {
        val snapshots = PlaybackEngineRegistry.engine.flatMapLatest { it?.state ?: flowOf(null) }
        val liked = snapshots.map { it?.queue?.current?.id }.distinctUntilChanged().flatMapLatest { it?.let(::isLiked) ?: flowOf(false) }.catch { emit(false) }
        val canResume = snapshots.map { it?.queue?.current == null }.distinctUntilChanged().flatMapLatest { idle -> flow { emit(idle && savedQueue() != null) } }.catch { emit(false) }
        val states = combine(snapshots, liked, canResume, ::widgetState).stateIn(appScope, SharingStarted.Eagerly, WidgetState.Idle(false))
        shownWidgetStates(states) { PlaybackEngineRegistry.engine.value?.refresh() }.stateIn(appScope, SharingStarted.Eagerly, states.value)
    }

    private val widgetUpdates by lazy { appScope.launch { widgetStates.collect { if (hasWidgets()) SitaraWidget().updateAll(this@SitaraApplication) } } }
    private fun hasWidgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, SitaraWidgetReceiver::class.java)).isNotEmpty()
    fun followPlayerOnWidgets() { widgetUpdates.start() }

    private suspend fun exportCover(track: Track): ByteArray? = loadCoverArt(this, track.artwork, EXPORT_COVER_PX)?.bitmap?.let { bitmap ->
        withContext(Dispatchers.Default) { ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() }
    }

    override val libraryContent: LibraryContent by lazy {
        object : LibraryContent {
            override suspend fun recentlyPlayed() = library.history.recent(RECENT_IN_CAR).first()
            override suspend fun likedSongs() = library.likedSongs.tracks.first()
            override suspend fun downloadedSongs() = songDownloads.downloaded()
            override suspend fun playlists() = library.playlists.all.first()
            override suspend fun playlistSongs(id: Long) = library.playlists.playlist(id).first()?.tracks.orEmpty()
            override suspend fun savedAlbums() = library.saved.albums.first()
            override suspend fun savedArtists() = library.saved.artists.first()
            override suspend fun albumSongs(id: String) = youtube.album(id)?.tracks.orEmpty()
            override suspend fun artistSongs(id: String) = youtube.artist(id)?.topSongs.orEmpty()
            override suspend fun searchSongs(query: String) = youtube.search(query, SearchFilter.SONGS).tracks
        }
    }

    override fun newImageLoader(context: Context) = sitaraImageLoader(context)
    override fun onListened(listen: Listen) { writeLibrary { library.history.recordUnlessPaused(listen, settings.settings) }; writeLibrary { scrobbling.onListened(listen) } }
    override fun onPlayStarted(track: Track) = writeLibrary { scrobbling.onPlayStarted(track) }
    override fun songGainDb(trackId: String) = library.songGain.trimDb(trackId)
    override fun isLiked(trackId: String) = library.likedSongs.ids.map { trackId in it }.distinctUntilChanged()
    override fun setLiked(track: Track, liked: Boolean) = writeLibrary { library.likedSongs.setLiked(track, liked) }
    override suspend fun savedQueue(): SavedQueue? = library.queue.load()
    override fun saveQueue(queue: SavedQueue) = writeLibrary { library.queue.save(queue) }

    override val songBeats: SongBeatsStore by lazy {
        object : SongBeatsStore {
            override suspend fun get(trackId: String) = library.beats.get(trackId, SongAnalyser.VERSION)
            override suspend fun put(beats: SongBeats) = library.beats.put(beats, SongAnalyser.VERSION)
        }
    }

    fun writeLibrary(write: suspend () -> Unit) {
        appScope.launch { try { write() } catch (e: Exception) { if (e is CancellationException) throw e; Log.w("Sitara", "Library write failed", e) } }
    }

    override fun onCreate() {
        super.onCreate()
        installNewPipe()
        if (hasWidgets()) followPlayerOnWidgets()
    }

    private companion object {
        const val RECENT_IN_CAR = 100
        const val EXPORT_COVER_PX = 600
    }
}

class FormatRecordingResolver(private val upstream: StreamResolver) : StreamResolver {
    override val id: String get() = upstream.id
    private val byLookup = LinkedHashMap<String, StreamFormat>()
    private val recorded = MutableStateFlow<Map<String, StreamFormat>>(emptyMap())
    val formats: StateFlow<Map<String, StreamFormat>> = recorded.asStateFlow()

    override suspend fun resolve(track: Track): ResolvedStream = upstream.resolve(track).also { stream ->
        synchronized(byLookup) {
            byLookup.remove(track.id)
            byLookup[track.id] = StreamFormat(stream.codec, stream.bitrateKbps)
            while (byLookup.size > MAX_FORMATS) byLookup.remove(byLookup.keys.first())
            recorded.value = byLookup.toMap()
        }
    }

    private companion object {
        const val MAX_FORMATS = 50
    }
}

fun ConnectivityManager.onWifi(): Boolean = getNetworkCapabilities(activeNetwork)?.let {
    it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
} == true
