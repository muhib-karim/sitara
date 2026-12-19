package app.sitara.music

import android.app.Activity
import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.media3.datasource.cache.Cache
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sitara.music.core.data.SettingsCodec
import app.sitara.music.core.data.SettingsRepository
import app.sitara.music.core.data.backup.BackupException
import app.sitara.music.core.data.backup.BackupProblem
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.export.AudioContainer
import app.sitara.music.core.data.export.SongTags
import app.sitara.music.core.data.export.UnsupportedAudioException
import app.sitara.music.core.data.export.exportFileName
import app.sitara.music.core.data.export.isOpusWebm
import app.sitara.music.core.data.export.lrcFile
import app.sitara.music.core.data.export.sidecarName
import app.sitara.music.core.data.export.sniffContainer
import app.sitara.music.core.data.export.tagMp4
import app.sitara.music.core.data.export.webmOpusToOgg
import app.sitara.music.core.data.imports.ImportCatalogue
import app.sitara.music.core.data.imports.ImportFailedException
import app.sitara.music.core.data.imports.ImportSource
import app.sitara.music.core.data.imports.PlaylistImporter
import app.sitara.music.core.data.library.LibraryStore
import app.sitara.music.core.data.library.LyricsCacheRepository
import app.sitara.music.core.data.library.PlayHistoryRepository
import app.sitara.music.core.data.local.folderName
import app.sitara.music.core.data.local.hasMusicPermission
import app.sitara.music.core.data.local.keepFolder
import app.sitara.music.core.data.local.musicPermission
import app.sitara.music.core.data.scrobble.ScrobbleAccounts
import app.sitara.music.core.data.scrobble.ScrobbleOutbox
import app.sitara.music.core.designsystem.LocalCollectionPreview
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.ScrollEdge
import app.sitara.music.core.designsystem.ShareSheetContent
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.loadCoverArt
import app.sitara.music.core.designsystem.shareQrCard
import app.sitara.music.core.designsystem.shareText
import app.sitara.music.core.designsystem.sitaraImageLoader
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.scrobbleTargets
import app.sitara.music.core.model.shareTarget
import app.sitara.music.core.model.streamQuality
import app.sitara.music.core.model.toDownload
import app.sitara.music.core.model.toScrobble
import app.sitara.music.core.player.AudioSignalPathBuilder
import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectCommandHandler
import app.sitara.music.core.player.ConnectQueueItem
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.ConnectState
import app.sitara.music.core.player.ConnectStateProvider
import app.sitara.music.core.player.DownloadDependencies
import app.sitara.music.core.player.LibraryContent
import app.sitara.music.core.player.PlaybackDependencies
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.PlayerController
import app.sitara.music.core.player.QueueState
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.core.player.SleepTimerState
import app.sitara.music.core.player.SmartQueueDj
import app.sitara.music.core.player.SongDownloads
import app.sitara.music.core.player.TrackTempo
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.core.player.hasSystemEqualiser
import app.sitara.music.core.player.systemEqualiserPanel
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.HomeScreen
import app.sitara.music.feature.home.MoodScreen
import app.sitara.music.feature.home.OnlineHomeLoader
import app.sitara.music.feature.home.homeFeed
import app.sitara.music.feature.library.AddToPlaylist
import app.sitara.music.feature.library.CollectionPreviewSheet
import app.sitara.music.feature.library.DetailScreen
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportScreen
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryScreen
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalActions
import app.sitara.music.feature.library.LocalGroupScreen
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.LocalScreen
import app.sitara.music.feature.library.PlaylistNameSheet
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.library.SongActions
import app.sitara.music.feature.library.StatsScreen
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.library.TrackInfoSheet
import app.sitara.music.feature.library.groups
import app.sitara.music.feature.library.lastPlayedLabel
import app.sitara.music.feature.library.playsLabel
import app.sitara.music.feature.library.songSourceLabel
import app.sitara.music.feature.library.trackFacts
import app.sitara.music.feature.player.AudioPipelineSheet
import app.sitara.music.feature.player.EqualiserScreen
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerSheet
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.player.RadioStatus
import app.sitara.music.feature.player.SleepTimerStatus
import app.sitara.music.feature.player.TranslationState
import app.sitara.music.feature.player.equaliserSummary
import app.sitara.music.feature.search.MoodsState
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchScreen
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.search.searchStates
import app.sitara.music.feature.search.searchSuggestions
import app.sitara.music.feature.search.withRecentSearch
import app.sitara.music.feature.settings.BackupActions
import app.sitara.music.feature.settings.BackupFailure
import app.sitara.music.feature.settings.BackupScreen
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.feature.settings.ScrobbleServiceState
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingScreen
import app.sitara.music.feature.settings.ScrobblingState
import app.sitara.music.feature.settings.SettingsScreen
import app.sitara.music.feature.settings.SignInProblem
import app.sitara.music.feature.settings.SignInStep
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.lyrics.LyricsCache
import app.sitara.music.source.lyrics.LyricsChoices
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsSources
import app.sitara.music.source.lyrics.TranslationCache
import app.sitara.music.source.lyrics.TranslationException
import app.sitara.music.source.lyrics.TranslationProblem
import app.sitara.music.source.lyrics.kugouLyrics
import app.sitara.music.source.lyrics.lrclibLyrics
import app.sitara.music.source.lyrics.myMemoryTranslator
import app.sitara.music.source.scrobble.LastFmAuth
import app.sitara.music.source.scrobble.LastFmClient
import app.sitara.music.source.scrobble.LastFmKeys
import app.sitara.music.source.scrobble.ListenBrainzClient
import app.sitara.music.source.scrobble.SignIn
import app.sitara.music.source.scrobble.checkListenBrainzToken
import app.sitara.music.source.spotify.SpotifyEmbedReader
import app.sitara.music.source.spotify.SpotifyException
import app.sitara.music.source.spotify.isSpotifySongLink
import app.sitara.music.source.spotify.spotifyEmbedReader
import app.sitara.music.source.spotify.spotifyLinkFrom
import app.sitara.music.source.youtube.YouTubeMusicSource
import app.sitara.music.source.youtube.installNewPipe
import app.sitara.music.source.youtube.lyricsProvider
import app.sitara.music.source.youtube.playlistIdFromLink
import app.sitara.music.source.youtube.sponsorBlockClient
import app.sitara.music.source.youtube.videoIdFromLink
import app.sitara.music.source.youtube.youTubeStreamResolver
import app.sitara.music.widget.SitaraWidget
import app.sitara.music.widget.SitaraWidgetReceiver
import app.sitara.music.widget.WidgetState
import app.sitara.music.widget.shownWidgetStates
import app.sitara.music.widget.widgetState
import coil3.SingletonImageLoader
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal suspend fun PlayHistoryRepository.recordUnlessPaused(listen: Listen, settings: Flow<SitaraSettings>) { if (!settings.first().pauseListeningHistory) record(listen) }
internal inline fun <T> runSafe(fallback: T, block: () -> T): T = try { block() } catch (e: Exception) { if (e is CancellationException) throw e; fallback }
private val PLAYLIST_FILE_TYPES = arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")
private val DetailStackSaver = listSaver<List<DetailRoute>, String>({ it.map(DetailRoute::encode) }, { it.mapNotNull(::decodeDetailRoute) })
private val webmOpusToOggFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> webmOpusToOgg(b, o, t) }
private val mp4TaggerFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> tagMp4(b, t, o) }

@OptIn(ExperimentalCoroutinesApi::class)
class SitaraApplication : Application(), PlaybackDependencies, DownloadDependencies, SingletonImageLoader.Factory {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val youtube by lazy { YouTubeMusicSource() }; override val sponsorBlock: SponsorBlockSource by lazy { sponsorBlockClient() }; val settings by lazy { SettingsRepository(this) }; val library by lazy { LibraryStore(this) }
    private val lyricProviders by lazy { listOf(lrclibLyrics(lyricsCache("lrclib")), kugouLyrics(lyricsCache("kugou")), youtube.lyricsProvider(lyricsCache("youtube-music"))) }
    val lyrics: LyricsSources by lazy { LyricsSources(lyricProviders, object : LyricsChoices { override suspend fun get(trackId: String) = library.lyrics.choice(trackId); override suspend fun put(trackId: String, providerId: String) = library.lyrics.choose(trackId, providerId) }) }
    val translator by lazy { myMemoryTranslator(object : TranslationCache { override suspend fun get(trackId: String, providerId: String, language: String) = library.lyrics.translation(trackId, providerId, language); override suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) = library.lyrics.putTranslation(trackId, providerId, translation) }) }
    private fun lyricsCache(p: String) = object : LyricsCache { override suspend fun get(trackId: String) = library.lyrics.get(trackId, p); override suspend fun put(trackId: String, lyrics: CachedLyrics) = library.lyrics.put(trackId, p, lyrics) }
    private val currentSettings by lazy { settings.settings.stateIn(appScope, SharingStarted.Eagerly, SitaraSettings()) }
    private val recordingResolver by lazy { val conn = getSystemService(ConnectivityManager::class.java); FormatRecordingResolver(youTubeStreamResolver { streamQuality(currentSettings.value, conn.onWifi()) }) }
    override val streamResolver: StreamResolver get() = recordingResolver; val streamFormats: StateFlow<Map<String, StreamFormat>> get() = recordingResolver.formats
    override val songDownloads by lazy { SongDownloads(this, youTubeStreamResolver { AudioQuality.HIGH }, appScope, settings.settings.map { it.downloadOnWifiOnly }.distinctUntilChanged()) }
    override val downloadCache: Cache get() = songDownloads.cache; override val playbackSettings get() = settings.settings
    val player by lazy { PlayerController(this, appScope) }; val connect by lazy { SitaraConnectBridge(appScope) }
    val exports by lazy { DownloadExports(appScope, DownloadExporter(songDownloads::downloaded, songDownloads::readWhole, library.lyrics, lyricProviders.map { it.id }, ::exportCover)) { DocumentTreeFolder(contentResolver, Uri.parse(it)) } }
    val scrobbling by lazy { Scrobbling(this, ScrobbleAccounts(this), library.scrobbles, LastFmKeys(BuildConfig.LASTFM_API_KEY, BuildConfig.LASTFM_SHARED_SECRET).takeIf { it.apiKey.isNotBlank() && it.secret.isNotBlank() }) { it.id in library.likedSongs.ids.first() || library.playlists.inAnyPlaylist(it.id) } }
    val widgetStates: StateFlow<WidgetState> by lazy {
        val snaps = PlaybackEngineRegistry.engine.flatMapLatest { it?.state ?: flowOf(null) }; val liked = snaps.map { it?.queue?.current?.id }.distinctUntilChanged().flatMapLatest { it?.let(::isLiked) ?: flowOf(false) }.catch { emit(false) }
        val canResume = snaps.map { it?.queue?.current == null }.distinctUntilChanged().flatMapLatest { idle -> flow { emit(idle && savedQueue() != null) } }.catch { emit(false) }
        val st = combine(snaps, liked, canResume, ::widgetState).stateIn(appScope, SharingStarted.Eagerly, WidgetState.Idle(false))
        shownWidgetStates(st) { PlaybackEngineRegistry.engine.value?.refresh() }.stateIn(appScope, SharingStarted.Eagerly, st.value)
    }
    private val widgetUpdates by lazy { appScope.launch { widgetStates.collect { if (hasWidgets()) SitaraWidget().updateAll(this@SitaraApplication) } } }
    private fun hasWidgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, SitaraWidgetReceiver::class.java)).isNotEmpty()
    fun followPlayerOnWidgets() { widgetUpdates.start() }
    private suspend fun exportCover(track: Track) = loadCoverArt(this, track.artwork, 600)?.bitmap?.let { b -> withContext(Dispatchers.Default) { ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() } }
    override val libraryContent: LibraryContent by lazy {
        object : LibraryContent {
            override suspend fun recentlyPlayed() = library.history.recent(100).first(); override suspend fun likedSongs() = library.likedSongs.tracks.first()
            override suspend fun downloadedSongs() = songDownloads.downloaded(); override suspend fun playlists() = library.playlists.all.first()
            override suspend fun playlistSongs(id: Long) = library.playlists.playlist(id).first()?.tracks.orEmpty(); override suspend fun savedAlbums() = library.saved.albums.first()
            override suspend fun savedArtists() = library.saved.artists.first(); override suspend fun albumSongs(id: String) = youtube.album(id)?.tracks.orEmpty()
            override suspend fun artistSongs(id: String) = youtube.artist(id)?.topSongs.orEmpty(); override suspend fun searchSongs(query: String) = youtube.search(query, SearchFilter.SONGS).tracks
        }
    }
    override fun newImageLoader(context: Context) = sitaraImageLoader(context); override fun songGainDb(trackId: String) = library.songGain.trimDb(trackId)
    override fun onListened(listen: Listen) { writeLibrary { library.history.recordUnlessPaused(listen, settings.settings) }; writeLibrary { scrobbling.onListened(listen) } }
    override fun onPlayStarted(track: Track) = writeLibrary { scrobbling.onPlayStarted(track) }; override fun isLiked(trackId: String) = library.likedSongs.ids.map { trackId in it }.distinctUntilChanged()
    override fun setLiked(track: Track, liked: Boolean) = writeLibrary { library.likedSongs.setLiked(track, liked) }; override suspend fun savedQueue(): SavedQueue? = library.queue.load()
    override fun saveQueue(queue: SavedQueue) = writeLibrary { library.queue.save(queue) }
    override val songBeats: SongBeatsStore by lazy { object : SongBeatsStore { override suspend fun get(trackId: String) = library.beats.get(trackId, SongAnalyser.VERSION); override suspend fun put(beats: SongBeats) = library.beats.put(beats, SongAnalyser.VERSION) } }
    fun writeLibrary(write: suspend () -> Unit) { appScope.launch { try { write() } catch (e: Exception) { if (e is CancellationException) throw e; Log.w("Sitara", "Library write failed", e) } } }
    override fun onCreate() { super.onCreate(); installNewPipe(); if (hasWidgets()) followPlayerOnWidgets() }
}

class FormatRecordingResolver(private val upstream: StreamResolver) : StreamResolver {
    override val id: String get() = upstream.id; private val byLookup = LinkedHashMap<String, StreamFormat>()
    private val recorded = MutableStateFlow<Map<String, StreamFormat>>(emptyMap()); val formats: StateFlow<Map<String, StreamFormat>> = recorded.asStateFlow()
    override suspend fun resolve(track: Track): ResolvedStream = upstream.resolve(track).also { st -> synchronized(byLookup) { byLookup.remove(track.id); byLookup[track.id] = StreamFormat(st.codec, st.bitrateKbps); while (byLookup.size > 50) byLookup.remove(byLookup.keys.first()); recorded.value = byLookup.toMap() } }
}

fun ConnectivityManager.onWifi(): Boolean = getNetworkCapabilities(activeNetwork)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } == true

class SitaraConnectBridge(private val scope: CoroutineScope, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO, private val serverFactory: (ConnectStateProvider, ConnectCommandHandler) -> SitaraConnectServer = { p, h -> SitaraConnectServer(p, h, bindAddress = InetAddress.getByName("0.0.0.0")) }) {
    private val lock = Any(); private val stateRef = AtomicReference(ConnectStateProvider { ConnectState() }); private val commandRef = AtomicReference(ConnectCommandHandler {})
    private val _status = MutableStateFlow<ConnectStatus>(ConnectStatus.Off); val status: StateFlow<ConnectStatus> = _status; private var desiredEnabled = false; private var activeServer: SitaraConnectServer? = null; private var lifecycleJob: Job? = null
    fun attach(provider: ConnectStateProvider, handler: ConnectCommandHandler) { stateRef.set(provider); commandRef.set(handler) }
    fun detach() { stateRef.set(ConnectStateProvider { ConnectState() }); commandRef.set(ConnectCommandHandler {}) }
    fun stop() = setEnabled(false)
    fun setEnabled(enabled: Boolean) {
        val toClose: SitaraConnectServer?; val prevJob: Job?
        synchronized(lock) { if (enabled == desiredEnabled && ((enabled && (activeServer != null || lifecycleJob?.isActive == true)) || (!enabled && activeServer == null))) return; desiredEnabled = enabled; prevJob = lifecycleJob; lifecycleJob = null; toClose = if (!enabled) activeServer.also { activeServer = null } else null; _status.value = if (enabled) ConnectStatus.Starting else ConnectStatus.Off }
        prevJob?.cancel(); if (!enabled) { if (toClose != null) scope.launch(ioDispatcher) { runCatching { toClose.close() } }; return }
        val job = scope.launch(ioDispatcher) {
            var created: SitaraConnectServer? = null
            val server = try { serverFactory(ConnectStateProvider { stateRef.get().currentState() }, ConnectCommandHandler { commandRef.get().onCommand(it) }).also { created = it; it.start() } } catch (e: Exception) { created?.let { runCatching { it.close() } }; if (e is CancellationException) throw e; synchronized(lock) { if (desiredEnabled) _status.value = ConnectStatus.Failed }; return@launch }
            if (!synchronized(lock) { if (desiredEnabled) { activeServer = server; true } else false }) { runCatching { server.close() }; return@launch }
            try { server.status.collect { s -> synchronized(lock) { if (desiredEnabled && activeServer === server) _status.value = s.toUiStatus() } } } finally { synchronized(lock) { if (activeServer === server) activeServer = null }; runCatching { server.close() } }
        }
        synchronized(lock) { if (desiredEnabled) lifecycleJob = job else job.cancel() }
    }
}
internal fun ConnectServerStatus.toUiStatus(): ConnectStatus = if (running && url != null && pin != null) ConnectStatus.Running(url!!, pin!!) else ConnectStatus.Off

private fun readCappedBytes(input: InputStream, maxBytes: Int, chunkSize: Int): ByteArray? { val out = ByteArrayOutputStream(); val buf = ByteArray(chunkSize); while (true) { val n = input.read(buf); if (n < 0) return out.toByteArray(); out.write(buf, 0, n); if (out.size() > maxBytes) return null } }
interface ExportFolder { fun names(): Set<String>; fun write(name: String, content: (OutputStream) -> Unit); fun remove(name: String) }
class DownloadExporter(private val downloaded: suspend () -> List<Track>, private val readWhole: suspend (String) -> ByteArray?, private val lyrics: LyricsCacheRepository, private val lyricSources: List<String>, private val cover: suspend (Track) -> ByteArray?) {
    suspend fun export(folder: ExportFolder, progress: (done: Int, total: Int) -> Unit): DownloadExport {
        val songs = downloaded().ifEmpty { return DownloadExport.Failed(ExportProblem.NOTHING_DOWNLOADED) }; var exported = 0; var withLyrics = 0; var untagged = 0; val failures = mutableListOf<ExportFailure>()
        withContext(Dispatchers.IO) { folder.names() }; val taken = mutableSetOf<String>()
        songs.forEachIndexed { idx, track -> progress(idx, songs.size); try { exportOne(track, folder, taken).also { exported++; if (it.first) withLyrics++; if (!it.second) untagged++ } } catch (e: ExportSkip) { failures += ExportFailure(track.title, e.reason) } catch (_: OutOfMemoryError) { failures += ExportFailure(track.title, ExportSkipReason.TOO_LARGE) } }
        progress(songs.size, songs.size); return DownloadExport.Done(exported, withLyrics, untagged, failures.size, failures)
    }
    private suspend fun exportOne(track: Track, folder: ExportFolder, taken: MutableSet<String>): Pair<Boolean, Boolean> {
        val bytes = try { readWhole(track.id) ?: throw ExportSkip(ExportSkipReason.INCOMPLETE) } catch (_: IOException) { throw ExportSkip(ExportSkipReason.INCOMPLETE) }; val staged = withContext(Dispatchers.IO) { File.createTempFile("sitara-export-", ".audio") }
        try {
            val (synced, plain) = lyricsOf(track.id); val tags = SongTags(track.title, track.artist, track.album, track.durationMs, cover(track), "image/jpeg", plain)
            val (ext, tagger) = try { when (sniffContainer(bytes.copyOf(16))) { AudioContainer.WEBM -> if (withContext(Dispatchers.Default) { isOpusWebm(bytes) }) "opus" to webmOpusToOggFn else "webm" to null; AudioContainer.MP4 -> "m4a" to mp4TaggerFn; AudioContainer.UNKNOWN -> throw ExportSkip(ExportSkipReason.UNSUPPORTED) }.also { (_, fn) -> withContext(Dispatchers.IO) { staged.outputStream().buffered().use { out -> fn?.invoke(bytes, out, tags) ?: out.write(bytes) } } } } catch (e: Exception) { if (e is UnsupportedAudioException || e is IndexOutOfBoundsException || e is IllegalArgumentException) throw ExportSkip(ExportSkipReason.DAMAGED) else throw e }
            val name = generateSequence(1) { it + 1 }.map { exportFileName(track.artist, track.title, ext, it) }.first { it.substringBeforeLast('.').lowercase() !in taken }; taken += name.substringBeforeLast('.').lowercase()
            withContext(Dispatchers.IO) { folder.write(name) { out -> staged.inputStream().use { it.copyTo(out) } }; val s = sidecarName(name, "lrc"); if (synced != null) folder.write(s) { it.write(lrcFile(tags, synced).toByteArray()) } else folder.remove(s) }
            return (synced != null) to (tagger != null)
        } finally { withContext(Dispatchers.IO + NonCancellable) { staged.delete() } }
    }
    private suspend fun lyricsOf(id: String): Pair<String?, String?> {
        val pref = lyrics.choice(id)?.let { lyrics.get(id, it) }; val rows = lyricSources.distinct().mapNotNull { lyrics.get(id, it) }
        val row = pref?.takeIf { !it.synced.isNullOrBlank() || !it.plain.isNullOrBlank() } ?: rows.firstOrNull { !it.synced.isNullOrBlank() } ?: rows.firstOrNull { !it.plain.isNullOrBlank() }; return row?.synced?.takeIf(String::isNotBlank) to row?.plain?.takeIf(String::isNotBlank)
    }
}
private class ExportSkip(val reason: ExportSkipReason) : Exception()
class DownloadExports(private val scope: CoroutineScope, private val exporter: DownloadExporter, private val folderOf: (String) -> ExportFolder) {
    private val status = MutableStateFlow<DownloadExport>(DownloadExport.Idle); val state: StateFlow<DownloadExport> = status
    fun export(treeUri: String) { if (status.value is DownloadExport.Working) return; status.value = DownloadExport.Working(0, 0); scope.launch { status.value = runSafe(DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE)) { exporter.export(folderOf(treeUri)) { d, t -> status.value = DownloadExport.Working(d, t) } } } }
}
class DocumentTreeFolder(private val resolver: ContentResolver, tree: Uri) : ExportFolder {
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); private val known = mutableMapOf<String, Uri>()
    override fun names(): Set<String> { resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> while (c.moveToNext()) known[c.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(parent, c.getString(0)) } ?: throw IOException("Folder cannot be listed"); return known.keys }
    override fun write(name: String, content: (OutputStream) -> Unit) { val u = known[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)?.also { known[name] = it } ?: throw IOException("Cannot create $name"); resolver.openOutputStream(u, "wt")?.use { it.buffered().also(content).flush() } ?: throw IOException("Cannot write $name") }
    override fun remove(name: String) { val u = known[name] ?: return; if (!DocumentsContract.deleteDocument(resolver, u)) throw IOException("Cannot remove $name"); known.remove(name) }
}
class Backups(private val scope: CoroutineScope, private val backups: LibraryBackups, private val settings: SettingsRepository, private val resolver: ContentResolver) : BackupActions {
    private val status = MutableStateFlow<BackupStatus>(BackupStatus.Idle); val state: StateFlow<BackupStatus> = status
    override fun backUp(uri: String) = job(BackupFailure.UNWRITABLE) { val f = backups.export(SettingsCodec.encode(settings.settings.first()), BuildConfig.VERSION_NAME); withContext(Dispatchers.IO) { resolver.openOutputStream(Uri.parse(uri), "wt")?.use { it.write(f.text.toByteArray()) } ?: throw IOException("No stream") }; f.summary.run { BackupStatus.BackedUp(likedSongs, playlists, plays) } }
    override fun restore(uri: String) = job(BackupFailure.UNREADABLE) { val text = withContext(Dispatchers.IO) { resolver.openInputStream(Uri.parse(uri))?.use { readCappedBytes(it, 64 * 1024 * 1024, 64 * 1024)?.decodeToString() ?: "" } ?: throw IOException("No stream") }; val r = try { backups.restore(text) } catch (e: BackupException) { return@job BackupStatus.Failed(when (e.problem) { BackupProblem.NOT_A_BACKUP -> BackupFailure.NOT_A_BACKUP; BackupProblem.DAMAGED -> BackupFailure.DAMAGED; BackupProblem.NEWER_VERSION -> BackupFailure.NEWER_VERSION }) }; try { settings.update { SettingsCodec.decode(r.settings) } } catch (e: Exception) { if (e is CancellationException) throw e; return@job BackupStatus.LibraryRestoredSettingsFailed }; r.summary.run { BackupStatus.Restored(likedSongs, playlists, plays) } }
    private fun job(failure: BackupFailure, work: suspend () -> BackupStatus) { if (status.value == BackupStatus.Working) return; status.value = BackupStatus.Working; scope.launch { status.value = runSafe(BackupStatus.Failed(failure)) { work() } } }
}
class PlaylistImports(private val scope: CoroutineScope, private val importer: PlaylistImporter, private val readFile: suspend (uri: String) -> ImportSource.PlaylistFile) : ImportActions {
    private sealed interface Phase { data class Start(val problem: ImportProblem? = null) : Phase; data object Reading : Phase; data class Running(val id: Long, val problem: ImportProblem? = null) : Phase; data class Finishing(val id: Long) : Phase; data class Done(val result: ImportResult, val leftOut: Int) : Phase }
    private val phase = MutableStateFlow<Phase>(Phase.Start()); private val link = MutableStateFlow(""); private var work: Job? = null
    @OptIn(ExperimentalCoroutinesApi::class) val state: StateFlow<ImportState> = phase.flatMapLatest { p -> when (p) { is Phase.Start -> combine(link, importer.unfinished) { t, u -> ImportState.Start(t, u, p.problem) }; Phase.Reading -> flowOf(ImportState.Reading); is Phase.Running -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, p.problem) }; is Phase.Finishing -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, finishing = true) }; is Phase.Done -> flowOf(ImportState.Done(p.result, p.leftOut)) } }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ImportState.Start())
    fun prefill(text: String) { if (phase.value !is Phase.Reading && phase.value !is Phase.Running && phase.value !is Phase.Finishing) { link.value = text; phase.value = Phase.Start() } }; override fun setLink(text: String) { link.value = text }
    override fun importLink() { val t = link.value; val sp = spotifyLinkFrom(t); val id = playlistIdFromLink(t); when { sp != null -> start { importer.open(ImportSource.SpotifyList(sp)) }; id != null -> start { importer.open(ImportSource.CataloguePlaylist(id)) }; isSpotifySongLink(t) -> phase.value = Phase.Start(ImportProblem.SPOTIFY_SONG_LINK); else -> phase.value = Phase.Start(ImportProblem.LINK_NOT_RECOGNISED) } }
    override fun importFile(uri: String) = start { importer.open(readFile(uri)) }; override fun resume() { activeJobId()?.let { id -> start { id } } }; override fun choose(position: Int, track: Track) = onJob { importer.choose(it, position, track) }
    override fun skip(position: Int) = onJob { importer.skip(it, position) }; override fun close() { link.value = ""; phase.value = Phase.Start() }
    override fun cancel() { if (phase.value is Phase.Finishing || phase.value is Phase.Done) return; val id = activeJobId(); val r = work; scope.launch { r?.cancelAndJoin(); id?.let { importer.discard(it) }; phase.value = Phase.Start() } }
    override fun finish() { val r = phase.value as? Phase.Running ?: return; val j = (state.value as? ImportState.Running)?.job ?: return; if (j.pending > 0 || j.matched == 0 || !phase.compareAndSet(r, Phase.Finishing(r.id))) return; work = scope.launch { phase.value = Phase.Done(importer.finish(r.id), j.total - j.matched) } }
    private fun activeJobId() = (phase.value as? Phase.Running)?.id ?: (state.value as? ImportState.Start)?.unfinished?.id
    private fun start(open: suspend () -> Long) { work?.cancel(); work = scope.launch { phase.value = Phase.Reading; val id = try { open() } catch (e: ImportFailedException) { phase.value = Phase.Start(e.problem); return@launch } catch (_: IOException) { phase.value = Phase.Start(ImportProblem.OFFLINE); return@launch }; phase.value = Phase.Running(id); try { importer.match(id) } catch (_: IOException) { phase.value = Phase.Running(id, ImportProblem.OFFLINE); return@launch }; val j = importer.job(id).first() ?: return@launch; if (j.review.isEmpty() && j.matched > 0) { phase.value = Phase.Finishing(id); phase.value = Phase.Done(importer.finish(id), j.total - j.matched) } } }
    private fun onJob(block: suspend (Long) -> Unit) { (phase.value as? Phase.Running)?.id?.let { id -> scope.launch { block(id) } } }
}
class YouTubeImportCatalogue(private val youtube: YouTubeMusicSource) : ImportCatalogue {
    override suspend fun playlist(id: String): Playlist = try { youtube.wholePlaylist(id, PlaylistImporter.MAX_SONGS) ?: throw ImportFailedException(ImportProblem.LINK_NOT_RECOGNISED) } catch (e: Exception) { if (e is CancellationException || e is IOException || e is ImportFailedException) throw e else throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE, e) }
    override suspend fun song(link: String): Track? = videoIdFromLink(link)?.let { id -> runSafe(null) { youtube.search("https://music.youtube.com/watch?v=$id", SearchFilter.SONGS).tracks.firstOrNull() } }
    override suspend fun search(query: String): List<Track> = try { youtube.search(query, SearchFilter.SONGS).tracks } catch (e: Exception) { if (e is CancellationException || e is IOException) throw e else throw IOException("YouTube Music search failed", e) }
}
suspend fun readSpotifyList(reader: SpotifyEmbedReader, link: SpotifyLink): SourceSongList = try { reader.read(link) } catch (e: SpotifyException) { throw ImportFailedException(if (e.reason == SpotifyException.Reason.NOT_FOUND) ImportProblem.PLAYLIST_UNAVAILABLE else ImportProblem.SPOTIFY_UNREADABLE, e) }
suspend fun readPlaylistFile(resolver: ContentResolver, uri: Uri, fallbackName: String = "Imported playlist"): ImportSource.PlaylistFile = withContext(Dispatchers.IO) {
    try { val n = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }; val b = resolver.openInputStream(uri)?.use { readCappedBytes(it, 4 * 1024 * 1024, 8 * 1024) ?: throw ImportFailedException(ImportProblem.FILE_TOO_LARGE) } ?: throw ImportFailedException(ImportProblem.FILE_UNREADABLE); ImportSource.PlaylistFile(n ?: uri.lastPathSegment ?: fallbackName, b.decodeToString()) } catch (e: Exception) { if (e is IOException || e is SecurityException) throw ImportFailedException(ImportProblem.FILE_UNREADABLE, e) else throw e }
}
class Scrobbling(private val context: Context, val accounts: ScrobbleAccounts, val outbox: ScrobbleOutbox, private val lastFmKeys: LastFmKeys?, private val inLibrary: suspend (Track) -> Boolean) {
    fun available(service: ScrobbleService) = service == ScrobbleService.LISTENBRAINZ || lastFmKeys != null
    suspend fun onPlayStarted(track: Track) { val st = accounts.setup.first(); if (!st.paused) for (a in st.accounts) if (!a.signInNeeded && (!a.libraryOnly || inLibrary(track))) client(a.service)?.nowPlaying(track) }
    suspend fun onListened(listen: Listen) { val st = accounts.setup.first(); val tg = scrobbleTargets(listen, st.accounts, st.paused, st.accounts.any { it.libraryOnly } && inLibrary(listen.track)); if (tg.isNotEmpty() && outbox.add(listen.toScrobble(), tg)) send(false) }
    fun send(now: Boolean) { WorkManager.getInstance(context).enqueueUniqueWork("scrobble", if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScrobbleWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS).build()) }
    suspend fun sendWaiting(): Boolean { var r = false; for (a in accounts.setup.first().accounts.filterNot { it.signInNeeded }) when (client(a.service)?.let { outbox.send(a.service, it) } ?: SendOutcome.SIGN_IN_AGAIN) { SendOutcome.SIGN_IN_AGAIN -> accounts.signInNeeded(a.service); SendOutcome.TRY_LATER -> r = true; SendOutcome.SENT, SendOutcome.REFUSED -> Unit }; return !r }
    suspend fun connectListenBrainz(token: String) = connect(ScrobbleService.LISTENBRAINZ, checkListenBrainzToken(token.trim()))
    suspend fun startLastFmSignIn(): Pair<String, String>? = LastFmAuth(lastFmKeys ?: return null).let { a -> a.requestToken()?.let { it to a.browserUrl(it) } }
    suspend fun finishLastFmSignIn(token: String): SignIn = connect(ScrobbleService.LASTFM, LastFmAuth(lastFmKeys ?: return SignIn.Refused).session(token))
    private suspend fun connect(s: ScrobbleService, r: SignIn) = r.also { if (it is SignIn.Done) { accounts.connect(s, it.userName, it.secret); send(true) } }
    suspend fun disconnect(service: ScrobbleService) { accounts.disconnect(service); outbox.forget(service) }
    private suspend fun client(s: ScrobbleService): ScrobbleClient? = accounts.secret(s)?.let { sec -> when (s) { ScrobbleService.LISTENBRAINZ -> ListenBrainzClient(sec); ScrobbleService.LASTFM -> lastFmKeys?.let { LastFmClient(it, sec) } } }
}
class ScrobbleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try { if ((applicationContext as SitaraApplication).scrobbling.sendWaiting()) Result.success() else Result.retry() } catch (e: Exception) { if (e is CancellationException) throw e; Log.w("Sitara", "Scrobble send failed", e); Result.retry() }
}
@OptIn(ExperimentalCoroutinesApi::class)
class ScrobblingSettings(private val scope: CoroutineScope, private val scrobbling: Scrobbling, private val openUrl: (String) -> Unit) : ScrobblingActions {
    private val steps = MutableStateFlow(mapOf<ScrobbleService, SignInStep>()); private var lastFmToken: String? = null
    val state: StateFlow<ScrobblingState> = scrobbling.accounts.setup.flatMapLatest { setup -> combine(ScrobbleService.entries.map { s -> combine(scrobbling.outbox.pendingCount(s), scrobbling.outbox.lastSentAt(s), steps) { p, ls, st -> ScrobbleServiceState(s, setup.accounts.firstOrNull { it.service == s }, p, ls, scrobbling.available(s), st[s] ?: SignInStep.Idle) } }) { ScrobblingState(setup.paused, it.toList()) } }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ScrobblingState())
    override fun connectListenBrainz(token: String) = signIn(ScrobbleService.LISTENBRAINZ) { scrobbling.connectListenBrainz(token) }
    override fun signInToLastFm() { step(ScrobbleService.LASTFM, SignInStep.Checking); scope.launch { val (t, u) = scrobbling.startLastFmSignIn() ?: return@launch step(ScrobbleService.LASTFM, SignInStep.Failed(SignInProblem.OFFLINE)); lastFmToken = t; step(ScrobbleService.LASTFM, SignInStep.InBrowser); openUrl(u) } }
    override fun finishLastFmSignIn() { val t = lastFmToken ?: return; signIn(ScrobbleService.LASTFM) { scrobbling.finishLastFmSignIn(t).also { if (it !is SignIn.Waiting) lastFmToken = null } } }
    override fun cancelSignIn(service: ScrobbleService) { if (service == ScrobbleService.LASTFM) lastFmToken = null; step(service, SignInStep.Idle) }
    override fun sendNow() = scrobbling.send(true); override fun disconnect(service: ScrobbleService) { scope.launch { scrobbling.disconnect(service) } }
    override fun setLibraryOnly(service: ScrobbleService, libraryOnly: Boolean) { scope.launch { scrobbling.accounts.setLibraryOnly(service, libraryOnly) } }; override fun setPaused(paused: Boolean) { scope.launch { scrobbling.accounts.setPaused(paused) } }
    private fun signIn(s: ScrobbleService, attempt: suspend () -> SignIn) { step(s, SignInStep.Checking); scope.launch { step(s, when (attempt()) { is SignIn.Done -> SignInStep.Idle; SignIn.Refused -> SignInStep.Failed(SignInProblem.REFUSED); SignIn.Unreachable -> SignInStep.Failed(SignInProblem.OFFLINE); SignIn.Waiting -> SignInStep.InBrowser }) } }
    private fun step(s: ScrobbleService, st: SignInStep) = steps.update { it + (s to st) }
}

// --- AppViewModel & State Coordinator ---
@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val app: SitaraApplication) : ViewModel(), PlayerActions, LibraryActions, SearchActions, LocalActions, DetailPages {
    private val player = app.player; private val onlineHome = OnlineHomeLoader(viewModelScope, { app.youtube.home(it) }, app.youtube::moreHome, app.youtube::trending)
    val homeActions: HomeActions = onlineHome; val settings: StateFlow<SitaraSettings> = app.settings.settings.uiState(SitaraSettings(), SharingStarted.Eagerly)
    val query = MutableStateFlow(""); val searchFilter: StateFlow<SearchFilter> = settings.map { it.searchFilter }.uiState(SearchFilter.SONGS, SharingStarted.Eagerly)
    private val searchRetries = signalFlow(); private val tabRequests = Channel<Tab>(Channel.CONFLATED); private val playerRequests = Channel<Unit>(Channel.CONFLATED)
    private val detailRequests = Channel<DetailRoute>(Channel.CONFLATED); private val importRequests = Channel<Unit>(Channel.CONFLATED); private var pendingShare: SharedRequest? = null
    val requestedTabs: Flow<Tab> = tabRequests.receiveAsFlow(); val requestedPlayer: Flow<Unit> = playerRequests.receiveAsFlow()
    val requestedDetail: Flow<DetailRoute> = detailRequests.receiveAsFlow(); val requestedImport: Flow<Unit> = importRequests.receiveAsFlow()
    private val spotifyReader by lazy { spotifyEmbedReader() }
    val imports = PlaylistImports(viewModelScope, app.library.importer(YouTubeImportCatalogue(app.youtube)) { readSpotifyList(spotifyReader, it) }) { readPlaylistFile(app.contentResolver, Uri.parse(it), app.getString(R.string.app_imported_playlist)) }
    val scrobbling = ScrobblingSettings(viewModelScope, app.scrobbling) { launchActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it)), R.string.app_no_browser_for_lastfm) }
    val backups = Backups(viewModelScope, app.library.backups, app.settings, app.contentResolver); val exports get() = app.exports; val connectStatus: StateFlow<ConnectStatus> get() = app.connect.status
    val search: StateFlow<SearchState> = searchStates(query, searchRetries, 300, searchFilter, app.youtube::search).uiState(SearchState.Idle)
    private val moodRetries = signalFlow()
    val searchLanding: StateFlow<SearchLanding> = combine(settings.map { it.recentSearches }.distinctUntilChanged(), searchSuggestions(query, 200, { settings.value.recentSearches }, app.youtube::suggestions), moodRetries.onStart { emit(Unit) }.transformLatest { emit(MoodsState.Loading); emit(runSafe(MoodsState.Failed) { MoodsState.Ready(app.youtube.moods()) }) }, ::SearchLanding).uiState(SearchLanding(), SharingStarted.Lazily)
    private val radio = MutableStateFlow(RadioStatus.READY); private val lyricsRetries = signalFlow(); private val lyricsPicks = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val lyrics: StateFlow<LyricsState> = player.state.map { it.queue.current }.distinctUntilChangedBy { it?.id }.flatMapLatest { track ->
        if (track == null) {
            flowOf<LyricsState>(LyricsState.NotFound)
        } else {
            lyricsRetries.onStart { emit(Unit) }.transformLatest {
                emit(LyricsState.Loading); val found = runSafe<LyricsState>(LyricsState.Failed) { app.lyrics.lookUp(track).takeIf { it.isNotEmpty() }?.let { LyricsState.Found(it.first().lyrics, it) } ?: LyricsState.NotFound }; emit(found)
                if (found is LyricsState.Found) lyricsPicks.collect { id -> found.matches.firstOrNull { it.providerId == id }?.let { emit(found.copy(lyrics = it.lyrics)); app.lyrics.choose(track, id) } }
            }
        }
    }.uiState(LyricsState.NotFound, SharingStarted.Eagerly)
    val downloads: StateFlow<List<SongDownload>> = app.songDownloads.songs; val playCounts: StateFlow<List<PlayCount>> = app.library.history.counts.catch { emit(emptyList()) }.uiState(emptyList()); val formats: StateFlow<Map<String, StreamFormat>> get() = app.streamFormats
    private val likedDownloads = LikedDownloads(object : LikedDownloadQueue { override fun states() = downloads.value.associate { it.track.id to it.state }; override fun enqueue(tracks: List<Track>) = download(tracks) })
    private val musicAccess = MutableStateFlow(app.hasMusicPermission()); private val scanning = MutableStateFlow(false)
    val local: StateFlow<LocalLibraryState> = combine(app.library.local.songs, app.library.local.folders, musicAccess, scanning, ::LocalLibraryState).catch { emit(LocalLibraryState(musicAccess = musicAccess.value)) }.uiState(LocalLibraryState(musicAccess = musicAccess.value), SharingStarted.Eagerly)
    val savedIds: StateFlow<SavedIds> = combine(app.library.likedSongs.ids, app.library.saved.albumIds, app.library.saved.artistIds, downloads.map { it.associate { d -> d.track.id to d.state } }, ::SavedIds).uiState(SavedIds(), SharingStarted.Eagerly)
    val library: StateFlow<LibraryState> = combine(combine(app.library.likedSongs.tracks, app.library.history.recent(20), app.library.playlists.all, app.library.saved.albums, app.library.saved.artists, ::SavedLibrary), app.library.history.counts) { s, c -> LibraryState.Ready(s.copy(counts = c)) }.catch<LibraryState> { emit(LibraryState.Failed) }.uiState(LibraryState.Loading)
    val home: StateFlow<HomeFeed> = combine(onlineHome.state, library) { online, saved -> if (saved is LibraryState.Ready) saved.library.run { homeFeed(online, recent, liked, playlists, albums) } else HomeFeed(online) }.uiState(HomeFeed())
    val playlists: StateFlow<List<PlaylistSummary>> = app.library.playlists.all.catch { emit(emptyList()) }.uiState(emptyList())
    private val pages = mutableMapOf<DetailRoute, MutableStateFlow<DetailState>>(); private val moodPages = mutableMapOf<DetailRoute.Mood, MutableStateFlow<FeedState>>(); private val ownPages = mutableMapOf<DetailRoute, StateFlow<DetailState>>()
    private val systemEqualiser = app.hasSystemEqualiser(); private val trimDb = player.state.map { it.queue.current?.id }.distinctUntilChanged().flatMapLatest { it?.let(app.library.songGain::trimDb) ?: flowOf(0) }.catch { emit(0) }
    private val nowPlaying = combine(player.state, lyrics, player.sleepTimerState, radio, savedIds) { s, l, timer, rs, saved ->
        PlayerUiState(s.queue.current, s.isPlaying, s.positionMs, s.durationMs, s.queue.upNext, s.queue.upNextFromRadio, s.queue.shuffled, s.queue.repeatMode, l, app.lyrics.names, sleepTimer = when (timer) { SleepTimerState.Off -> SleepTimerStatus.Off; SleepTimerState.EndOfTrack -> SleepTimerStatus.EndOfTrack; is SleepTimerState.Counting -> SleepTimerStatus.Counting(timer.remainingMs) }, radio = rs, liked = s.queue.current?.id in saved.tracks, tuning = s.tuning, failed = s.failed)
    }.combine(player.loopRange) { ui, loop -> ui.copy(loopRange = loop) }
    private val translating = MutableStateFlow(false); private val translationRetries = signalFlow()
    private val translation: StateFlow<TranslationState> = combine(lyrics, translating, settings.map { it.translationLanguage ?: Locale.getDefault().toLanguageTag().substringBefore('-').ifEmpty { "en" } }.distinctUntilChanged(), ::Triple).flatMapLatest { (st, on, lang) ->
        if (!on || st !is LyricsState.Found) flowOf<TranslationState>(TranslationState.Off) else translationRetries.onStart { emit(Unit) }.transformLatest { emit(TranslationState.Translating(lang)); emit(translate(st, lang)) }
    }.uiState(TranslationState.Off, SharingStarted.Eagerly)
    private val sponsorSegments: StateFlow<List<SponsorSegment>> = combine(player.state.map { it.queue.current?.takeIf { !it.isLocal }?.id }.distinctUntilChanged(), settings.map { it.sponsorBlockEnabled }.distinctUntilChanged()) { id, enabled -> id to enabled }.flatMapLatest { (id, enabled) -> if (!enabled || id == null) flowOf(emptyList()) else flow { emit(runSafe(emptyList()) { app.sponsorBlock.segments(id) }) } }.uiState(emptyList(), SharingStarted.Eagerly)
    val playerState: StateFlow<PlayerUiState> = combine(nowPlaying, settings, trimDb, app.streamFormats, translation) { ui, s, trim, fmts, translated ->
        val stream = ui.track?.let { fmts[it.id] }
        ui.copy(equaliser = s.equaliser, systemEqualiser = systemEqualiser, trimDb = trim, stream = stream, translation = translated, lyricsOffsetMs = s.lyricsOffsetMs, showTransliteration = s.showTransliteration, ambientCanvas = s.ambientCanvas, waveformScrubber = s.waveformScrubber, pureBypass = s.pureBypass, vocalCut = s.vocalCut, crossfeed = s.crossfeed, playerArtStyle = s.playerArtStyle, autoEqProfile = s.autoEqProfile, signalPath = ui.track?.let { AudioSignalPathBuilder.build(stream, s, isLocal = it.isLocal) })
    }.combine(sponsorSegments) { ui, segs -> ui.copy(sponsorSegments = segs) }.combine(PlaybackEngineRegistry.blend) { ui, blend -> ui.copy(blend = blend) }.combine(PlaybackEngineRegistry.signalPath) { ui, live -> ui.copy(signalPath = when { ui.track == null -> null; live != null && live.pureBypass == ui.pureBypass -> live; else -> ui.signalPath }) }.uiState(PlayerUiState(), SharingStarted.Eagerly)
    init {
        player.connect()
        viewModelScope.launch { combine(downloads.map { l -> l.filter { it.state == DownloadState.DOWNLOADED }.map { it.track.id to it.bytes }.sortedBy { it.first } }.distinctUntilChanged(), settings.map { it.downloadCap }.distinctUntilChanged(), player.state.map { it.queueRestored to it.queue.current?.id }.filter { it.first }.map { it.second }.distinctUntilChanged()) { _, c, p -> c to p }.collect { (c, p) -> app.songDownloads.enforceCap(c.bytes, p) } }
        viewModelScope.launch { combine(settings.map { it.downloadLikedSongs }.distinctUntilChanged(), app.library.likedSongs.tracks, ::Pair).collect { (on, liked) -> if (on) likedDownloads.sync(liked) else likedDownloads.disable() } }
        viewModelScope.launch { search.collect { playSharedSongIfResolved(it) } }
        val q = player.state.map { it.queue }; viewModelScope.launch { q.distinctUntilChangedBy { it.currentEntry?.uid }.collect { radio.value = RadioStatus.READY } }; viewModelScope.launch { q.filter { it.runningOut }.distinctUntilChangedBy { it.currentEntry?.uid }.collectLatest(::extendWithRadio) }
        app.connect.attach({ playerState.value.toConnectState() }) { cmd -> viewModelScope.launch { dispatchConnectCommand(cmd, this@AppViewModel) } }
        viewModelScope.launch { settings.map { it.lanConnectEnabled }.distinctUntilChanged().collect(app.connect::setEnabled) }; rescan()
    }
    override fun state(route: DetailRoute): StateFlow<DetailState> = when (route) { DetailRoute.LikedSongs -> ownPages.getOrPut(route) { app.library.likedSongs.tracks.map(DetailState::LikedReady).ownPage() }; is DetailRoute.UserPlaylist -> ownPages.getOrPut(route) { app.library.playlists.playlist(route.id).map { it?.let(DetailState::UserPlaylistReady) ?: DetailState.Gone }.ownPage() }; else -> pages.getOrPut(route) { MutableStateFlow<DetailState>(DetailState.Loading).also { load(route, it) } } }
    private fun Flow<DetailState>.ownPage() = catch { emit(DetailState.Failed) }.uiState(DetailState.Loading)
    override fun stats(range: StatsRange): StateFlow<StatsState> = ZoneId.systemDefault().let { z -> app.library.history.stats(range.startMs(System.currentTimeMillis(), z, WeekFields.of(Locale.getDefault()).firstDayOfWeek), z).map<ListeningStats, StatsState>(StatsState::Ready).catch { emit(StatsState.Failed) }.uiState(StatsState.Loading) }
    override fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState> = moodPages.getOrPut(route) { MutableStateFlow<FeedState>(FeedState.Loading).also { loadMood(route, it) } }
    override fun retry(route: DetailRoute) { if (route is DetailRoute.Mood) moodPages[route]?.let { loadMood(route, it) } else pages[route]?.let { load(route, it) } }
    private fun loadMood(route: DetailRoute.Mood, into: MutableStateFlow<FeedState>) { viewModelScope.launch { into.value = FeedState.Loading; into.value = runSafe(FeedState.Failed) { FeedState.Ready(app.youtube.moodPage(route.params).shelves, null) } } }
    private fun load(route: DetailRoute, into: MutableStateFlow<DetailState>) { viewModelScope.launch { into.value = DetailState.Loading; into.value = runSafe(DetailState.Failed) { when (route) { is DetailRoute.Artist -> DetailState.ArtistReady(browse { artist(route.id) }); is DetailRoute.Album -> DetailState.AlbumReady(browse { album(route.id) }); is DetailRoute.Playlist -> DetailState.PlaylistReady(browse { playlist(route.id) }); else -> error("Route $route has its own state") } } } }
    private suspend fun <T : Any> browse(page: suspend BrowseSource.() -> T?): T = app.youtube.page() ?: throw NoSuchElementException("No catalogue has this page")
    override fun retryLyrics() { val t = player.state.value.queue.current ?: return; if (lyrics.value != LyricsState.Failed && lyrics.value != LyricsState.NotFound) return; viewModelScope.launch { app.library.lyrics.forgetMisses(t.id); lyricsRetries.emit(Unit) } }
    override fun chooseLyrics(providerId: String) { lyricsPicks.tryEmit(providerId) }
    private suspend fun translate(found: LyricsState.Found, language: String): TranslationState = try { val t = player.state.value.queue.current ?: return TranslationState.Off; val pid = found.matches.firstOrNull { it.lyrics == found.lyrics }?.providerId ?: found.lyrics.source.orEmpty(); TranslationState.Translated(app.translator.translate(t.id, pid, found.lyrics.lines.map { it.text }, language)) } catch (e: TranslationException) { TranslationState.Failed(e.problem, language) } catch (e: Exception) { if (e is CancellationException) throw e; TranslationState.Failed(TranslationProblem.SERVICE, language) }
    override fun toggleTranslation() { translating.value = !translating.value }; override fun toggleTransliteration() = editSettings { it.copy(showTransliteration = !it.showTransliteration) }
    override fun retryTranslation() { translationRetries.tryEmit(Unit) }; override fun setTranslationLanguage(language: String) = editSettings { it.copy(translationLanguage = language) }
    override fun setLyricsOffset(offsetMs: Long) = editSettings { it.copy(lyricsOffsetMs = offsetMs.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)) }
    override fun startRadio() { if (radio.value != RadioStatus.LOADING) viewModelScope.launch { extendWithRadio(player.state.value.queue) } }
    private suspend fun extendWithRadio(queue: QueueState) { val s = queue.current?.takeIf { !it.isLocal } ?: return; radio.value = RadioStatus.LOADING; val picks = runSafe(emptyList()) { app.youtube.radio(s, queue.items.mapTo(HashSet()) { it.id }).orEmpty() }; player.appendRadio(picks); radio.value = if (picks.isEmpty()) RadioStatus.UNAVAILABLE else RadioStatus.READY }
    fun openPlayer() { playerRequests.trySend(Unit) }; fun importPlaylist(link: String) { imports.prefill(link); importRequests.trySend(Unit) }
    fun openShortcut(target: ShortcutTarget) { when (target) { ShortcutTarget.SEARCH -> tabRequests.trySend(Tab.SEARCH); ShortcutTarget.LIKED_SONGS -> detailRequests.trySend(DetailRoute.LikedSongs); ShortcutTarget.NOW_PLAYING -> playerRequests.trySend(Unit) } }
    fun open(request: SharedRequest) { pendingShare = request.takeIf { it.playVideoId != null }; query.value = request.query; tabRequests.trySend(Tab.SEARCH); playSharedSongIfResolved(search.value) }
    private fun playSharedSongIfResolved(state: SearchState) { val t = pendingShare?.let { autoplayTrack(state, it) } ?: return; pendingShare = null; player.play(listOf(t), 0) }
    fun play(tracks: List<Track>, index: Int) = player.play(tracks, index); fun shuffle(tracks: List<Track>) = player.shuffle(tracks)
    fun retrySearch() { searchRetries.tryEmit(Unit) }; fun setSearchFilter(filter: SearchFilter) = editSettings { it.copy(searchFilter = filter) }
    override fun saveSearch(query: String) = editSettings { it.copy(recentSearches = it.recentSearches.withRecentSearch(query)) }
    override fun removeRecentSearch(query: String) = editSettings { it.copy(recentSearches = it.recentSearches - query) }; override fun clearRecentSearches() = editSettings { it.copy(recentSearches = emptyList()) }
    override fun retryMoods() { moodRetries.tryEmit(Unit) }; fun updateSettings(s: SitaraSettings) = editSettings { s }
    override fun setEqualiser(equaliser: EqualiserSettings) = editSettings { it.copy(equaliser = equaliser) }; override fun setAutoEqProfile(profile: String?) = editSettings { it.copy(autoEqProfile = profile) }; override fun togglePureBypass() = editSettings { it.copy(pureBypass = !it.pureBypass) }
    override fun setVocalCut(amount: Float) = editSettings { it.copy(vocalCut = amount.coerceIn(0f, 1f)) }; override fun setCrossfeed(mode: CrossfeedMode) = editSettings { it.copy(crossfeed = mode) }
    override fun markLoopA() = player.markLoopA(); override fun markLoopB() = player.markLoopB(); override fun clearLoop() = player.clearLoop()
    override fun setLibraryLayout(layout: LibraryLayout) = editSettings { it.copy(libraryLayout = layout) }; override fun setLibrarySort(sort: LibrarySort) = editSettings { it.copy(librarySort = sort) }
    override fun openSystemEqualiser() = launchActivity(systemEqualiserPanel(app, player.audioSessionId), R.string.app_system_equaliser_unavailable)
    override fun setTrimDb(db: Int) { player.state.value.queue.current?.id?.let { id -> app.writeLibrary { app.library.songGain.setTrimDb(id, db) } } }
    override fun togglePlay() = player.togglePlay(); override fun retryPlayback() = player.retry(); override fun next() = player.next(); override fun previous() = player.previous()
    override fun seekTo(positionMs: Long) = player.seekTo(positionMs); override fun toggleShuffle() = player.toggleShuffle(); override fun cycleRepeat() = player.cycleRepeat()
    override fun playQueueIndex(upNextIndex: Int) = player.playUpNext(upNextIndex); override fun setSpeed(speed: Float) = player.setSpeed(speed); override fun setPitch(semitones: Int) = player.setPitch(semitones); override fun resetTuning() = player.resetTuning()
    override fun moveUpNext(from: Int, to: Int) = player.moveUpNext(from, to); override fun removeUpNext(index: Int) = player.removeUpNext(index); override fun undoRemoveUpNext() = player.undoRemoveUpNext()
    override fun shuffleUpNext() = player.shuffleUpNext(); override fun undoSmartOrderUpNext() = player.undoReorderUpNext(); override fun dedupeUpNext() = player.dedupeUpNext(); override fun undoDedupeUpNext() = player.undoDedupeUpNext()
    override fun startSleepTimer(minutes: Int) = player.startSleepTimer(minutes); override fun extendSleepTimer(minutes: Int) = player.extendSleepTimer(minutes); override fun sleepAtEndOfTrack() = player.sleepAtEndOfTrack(); override fun cancelSleepTimer() = player.cancelSleepTimer()
    override fun smartOrderUpNext() {
        val snap = player.state.value; val cur = snap.queue.current ?: return; val up = snap.queue.upNext.takeIf { it.size >= 3 } ?: return
        viewModelScope.launch {
            val tempo: suspend (Track) -> TrackTempo = { t -> TrackTempo(t, runCatching { app.songBeats.get(t.id) }.getOrNull()?.let { it.outro?.grid?.bpm ?: it.intro?.grid?.bpm }?.toFloat()) }
            player.reorderUpNext(SmartQueueDj.smoothOrder(tempo(cur), up.map { tempo(it) }))
        }
    }
    override fun playNext(track: Track) { if (player.state.value.queue.current != null) toast(app.getString(R.string.app_playing_next)); player.playNext(listOf(track)) }
    override fun addToQueue(track: Track) { if (player.state.value.queue.current != null) toast(app.getString(R.string.app_added_to_queue)); player.addToQueue(listOf(track)) }
    override fun toggleLike() { player.state.value.queue.current?.let { setLiked(it, it.id !in savedIds.value.tracks) } }
    override fun setLiked(track: Track, liked: Boolean) { app.writeLibrary { app.library.likedSongs.setLiked(track, liked) }; if (liked && settings.value.downloadLikedSongs) likedDownloads.like(track) else likedDownloads.unlike(track.id) }
    override fun setSaved(album: Album, saved: Boolean) = app.writeLibrary { app.library.saved.setSaved(album, saved) }; override fun setSaved(artist: Artist, saved: Boolean) = app.writeLibrary { app.library.saved.setSaved(artist, saved) }
    override fun renamePlaylist(id: Long, name: String) = app.writeLibrary { app.library.playlists.rename(id, name) }; override fun deletePlaylist(id: Long) = app.writeLibrary { app.library.playlists.delete(id) }
    override fun movePlaylistEntry(id: Long, from: Int, to: Int) = app.writeLibrary { app.library.playlists.move(id, from, to) }; override fun removePlaylistEntry(id: Long, entryId: Long) = app.writeLibrary { app.library.playlists.removeEntry(id, entryId) }
    override fun removeDownload(trackId: String) = app.songDownloads.remove(trackId); fun removeAllDownloads() = app.songDownloads.removeAll(); override fun removeFolder(folder: LocalFolder) = app.writeLibrary { app.library.local.removeFolder(folder.uri) }
    fun clearListeningHistory() = app.writeLibrary { app.library.history.clear() }; override fun rescan() { viewModelScope.launch { scanLocal { app.library.local.rescan() } } }
    override fun addFolder(uri: String) = openFolder(uri, null); override fun relinkFolder(folder: LocalFolder, uri: String) = openFolder(uri, folder.uri)
    override fun download(tracks: List<Track>) { val w = tracks.toDownload(downloads.value.associate { it.track.id to it.state }).ifEmpty { return }; toast(if (w.size == 1) app.getString(R.string.app_downloading) else app.resources.getQuantityString(R.plurals.app_downloading_songs, w.size, w.size)); app.songDownloads.download(w) }
    private fun openFolder(uri: String, replaceUri: String?) { viewModelScope.launch { scanLocal { val tree = Uri.parse(uri); app.contentResolver.keepFolder(tree); if (replaceUri != null && uri != replaceUri) app.library.local.removeFolder(replaceUri); app.library.local.addFolder(uri, app.contentResolver.folderName(tree)) } } }
    private suspend fun scanLocal(work: suspend () -> Unit) { scanning.value = true; try { musicAccess.value = app.hasMusicPermission(); work() } catch (e: Exception) { if (e is CancellationException) throw e; toast(app.getString(R.string.app_local_read_failed)) } finally { scanning.value = false } }
    override fun createPlaylist(name: String, tracks: List<Track>) = app.writeLibrary { app.library.playlists.append(app.library.playlists.create(name), tracks); if (tracks.isNotEmpty()) toast(if (tracks.size == 1) app.getString(R.string.app_added_to_playlist, name) else app.resources.getQuantityString(R.plurals.app_saved_songs_to_playlist, tracks.size, tracks.size, name)) }
    override fun addToPlaylist(playlist: PlaylistSummary, track: Track) = app.writeLibrary { toast(app.getString(if (app.library.playlists.add(playlist.id, track)) R.string.app_added_to_playlist else R.string.app_already_in_playlist, playlist.name)) }
    override fun onCleared() { app.connect.detach(); app.connect.stop(); player.release() }
    private fun launchActivity(intent: Intent, fallbackRes: Int) = try { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: ActivityNotFoundException) { toast(app.getString(fallbackRes)) }
    private fun editSettings(edit: (SitaraSettings) -> SitaraSettings) { viewModelScope.launch { app.settings.update(edit) } }
    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    private fun signalFlow() = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private fun <T> Flow<T>.uiState(initial: T, started: SharingStarted = SharingStarted.WhileSubscribed(5_000)): StateFlow<T> = stateIn(viewModelScope, started, initial)
    companion object { fun factory(app: SitaraApplication): ViewModelProvider.Factory = viewModelFactory { initializer { AppViewModel(app) } } }
}

interface LikedDownloadQueue { fun states(): Map<String, DownloadState>; fun enqueue(tracks: List<Track>) }
class LikedDownloads(private val queue: LikedDownloadQueue) {
    private var enabled = false; private val asked = mutableSetOf<String>()
    fun sync(liked: List<Track>) { enabled = true; val st = queue.states(); asked.removeAll { st[it] == DownloadState.FAILED }; val m = liked.asSequence().filterNot { it.isLocal }.filter { st[it.id].let { s -> s == null || s == DownloadState.FAILED } }.filter { it.id !in asked }.distinctBy { it.id }.toList(); if (m.isEmpty()) return; asked += m.map { it.id }; queue.enqueue(m) }
    fun disable() { enabled = false }; fun like(track: Track) { if (enabled) sync(listOf(track)) }; fun unlike(trackId: String) { asked -= trackId }
}

internal fun PlayerUiState.toConnectState(): ConnectState {
    val line = (lyrics as? LyricsState.Found)?.lyrics?.let { f -> f.lines.getOrNull(LyricsCursor.activeLineIndex(f, LyricsCursor.offsetPosition(positionMs, lyricsOffsetMs)))?.text }
    return ConnectState(track?.title, track?.artist, track?.album, positionMs, durationMs, isPlaying, shuffled, repeatMode.name, liked, upNext.mapIndexed { i, t -> ConnectQueueItem(i, t.title, t.artist, t.durationMs) }, line, track?.artwork?.imageUrl)
}

internal fun dispatchConnectCommand(command: ConnectCommand, actions: PlayerActions) = when (command) {
    ConnectCommand.TogglePlay -> actions.togglePlay(); ConnectCommand.Next -> actions.next(); ConnectCommand.Previous -> actions.previous()
    ConnectCommand.ToggleShuffle -> actions.toggleShuffle(); ConnectCommand.CycleRepeat -> actions.cycleRepeat(); ConnectCommand.ToggleLike -> actions.toggleLike()
    is ConnectCommand.Seek -> actions.seekTo(command.positionMs); is ConnectCommand.PlayQueueIndex -> actions.playQueueIndex(command.index)
}

// --- Sitara App Shell ---
@Composable fun SitaraShell(
    settings: SitaraSettings, home: HomeFeed, library: LibraryState, query: String, searchFilter: SearchFilter, search: SearchState,
    player: PlayerUiState, actions: PlayerActions, details: DetailPages, onQueryChange: (String) -> Unit, onSearchFilterChange: (SearchFilter) -> Unit,
    onRetrySearch: () -> Unit, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, onSettingsChange: (SitaraSettings) -> Unit,
    initialTab: Tab = Tab.HOME, initialDetail: DetailRoute? = null, initialSettingsOpen: Boolean = false, playerExpanded: Boolean = false,
    playerPage: Int = 0, greetingText: String = greeting(), tabRequests: Flow<Tab> = emptyFlow(), playerRequests: Flow<Unit> = emptyFlow(),
    detailRequests: Flow<DetailRoute> = emptyFlow(), savedIds: SavedIds = SavedIds(), playlists: List<PlaylistSummary> = emptyList(),
    libraryActions: LibraryActions = LibraryActions.None, homeActions: HomeActions = HomeActions.None, downloads: List<SongDownload> = emptyList(),
    playCounts: List<PlayCount> = emptyList(), formats: Map<String, StreamFormat> = emptyMap(), onRemoveAllDownloads: () -> Unit = {},
    onClearHistory: () -> Unit = {}, searchLanding: SearchLanding = SearchLanding(), searchActions: SearchActions = SearchActions.None,
    imports: ImportState = ImportState.Start(), importActions: ImportActions = ImportActions.None, importRequests: Flow<Unit> = emptyFlow(),
    scrobbling: ScrobblingState = ScrobblingState(), scrobblingActions: ScrobblingActions = ScrobblingActions.None,
    local: LocalLibraryState = LocalLibraryState(), localActions: LocalActions = LocalActions.None, backup: BackupStatus = BackupStatus.Idle,
    backupActions: BackupActions = BackupActions.None, export: DownloadExport = DownloadExport.Idle, onExportDownloads: (String) -> Unit = {},
    shareQrImage: suspend (Context, ShareTarget) -> Unit = ::shareQrCard, connectStatus: ConnectStatus = ConnectStatus.Off,
) {
    var tab by rememberSaveable { mutableStateOf(if (initialSettingsOpen) Tab.SETTINGS else initialTab) }; var detailStack by rememberSaveable(stateSaver = DetailStackSaver) { mutableStateOf(listOfNotNull(initialDetail)) }
    val browseState = rememberSaveableStateHolder(); var menuTrack by remember { mutableStateOf<Track?>(null) }; var infoTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTrack by remember { mutableStateOf<Track?>(null) }; var queueToSave by remember { mutableStateOf<List<Track>?>(null) }; var equaliserOpen by rememberSaveable { mutableStateOf(false) }; var signalPathOpen by rememberSaveable { mutableStateOf(false) }; var dockFolded by rememberSaveable { mutableStateOf(false) }
    val foldOnScroll = remember { object : NestedScrollConnection { override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset.Zero.also { if (consumed.y < -2f) {
        dockFolded = true
    } else if (consumed.y > 2f) {
        dockFolded = false
    } } } }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }; val exportMsg = exportSummary(export); var wasExporting by remember { mutableStateOf(false) }
    LaunchedEffect(export) { if (export is DownloadExport.Working) wasExporting = true; if (wasExporting && (export is DownloadExport.Done || export is DownloadExport.Failed)) { wasExporting = false; exportMsg?.let { snackbar.showSnackbar(it) } } }
    val imageFailure = stringResource(R.string.app_share_image_failed); var shareTarget by remember { mutableStateOf<ShareTarget?>(null) }; var previewing by remember { mutableStateOf<CollectionPreview?>(null) }
    val openMenu: (Track) -> Unit = { menuTrack = it }; val open: (DetailRoute) -> Unit = { detailStack = detailStack + it }; val popBack: () -> Unit = { detailStack = detailStack.dropLast(1) }; val closePlayer = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    LaunchedEffect(tabRequests) { tabRequests.collect { closePlayer.tryEmit(Unit); detailStack = emptyList(); tab = it } }
    LaunchedEffect(detailRequests) { detailRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(it) } }
    LaunchedEffect(importRequests) { importRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(DetailRoute.Import) } }
    val pickPlaylistFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { importActions.importFile(it.toString()) } }
    var relinking by remember { mutableStateOf<LocalFolder?>(null) }; val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> val f = relinking; relinking = null; if (u != null) f?.let { localActions.relinkFolder(it, u.toString()) } ?: localActions.addFolder(u.toString()) }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { backupActions.backUp(it.toString()) } }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { backupActions.restore(it.toString()) } }
    val pickExportFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { onExportDownloads(it.toString()) } }
    val activity = LocalActivity.current; val askMusicAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted && activity != null && !activity.shouldShowRequestPermissionRationale(musicPermission)) activity.openAppSettings(); localActions.rescan() }
    BackHandler(enabled = detailStack.isNotEmpty() || tab == Tab.SETTINGS) { when { detailStack.isNotEmpty() -> popBack(); equaliserOpen -> equaliserOpen = false; else -> tab = Tab.HOME } }
    CompositionLocalProvider(LocalCollectionPreview provides { previewing = it }) {
        SitaraTheme(settings, nowPlaying = player.track?.artwork) {
            val haze = rememberHazeState(); val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(); val fontScale = LocalDensity.current.fontScale
            val miniHeight = SitaraSpacing.MiniPlayerHeight * fontScale.coerceAtLeast(1f); val minDock = SitaraSpacing.NavigationHeight + (if (player.track != null) miniHeight else 0.dp) + navBottom
            var measuredDock by remember(player.track != null, fontScale) { mutableStateOf(0.dp) }; val dockHeight = maxOf(minDock, measuredDock)
            val effectivePlayer = remember(player, settings) {
                val t = player.track; val base = if (player.playerArtStyle == PlayerArtStyle.FULL_BLEED && settings.playerArtStyle != PlayerArtStyle.FULL_BLEED) player.copy(playerArtStyle = settings.playerArtStyle) else player
                val withEq = if (base.autoEqProfile == null && settings.autoEqProfile != null) base.copy(autoEqProfile = settings.autoEqProfile) else base
                if (t != null && withEq.signalPath == null) { val b = withEq.pureBypass || settings.pureBypass; withEq.copy(pureBypass = b, signalPath = AudioSignalPathBuilder.build(withEq.stream, settings.copy(pureBypass = b, equaliser = withEq.equaliser), isLocal = t.isLocal)) } else withEq
            }
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                val wide = maxWidth >= 600.dp; val dockClearance = if (wide) (if (player.track != null) miniHeight + navBottom + SitaraSpacing.DockBottom else navBottom) else dockHeight
                val contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = dockClearance + SitaraSpacing.Section + if (wide) 14.dp else 26.dp)
                val ambientAccent = MaterialTheme.colorScheme.primary
                val ambientModifier = if (settings.artworkColorsAcrossApp && !settings.pureBlack) Modifier.drawWithCache { val w = Brush.radialGradient(listOf(ambientAccent.copy(0.05f), Color.Transparent), Offset(size.width * 0.5f, 0f), size.maxDimension * 0.55f); onDrawBehind { drawRect(w) } } else Modifier
                Box(Modifier.fillMaxSize().then(ambientModifier).hazeSource(haze).nestedScroll(foldOnScroll).padding(start = if (wide) 84.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
                    Box(if (wide) Modifier.widthIn(max = 960.dp).fillMaxSize() else Modifier.fillMaxSize()) {
                        val route = detailStack.lastOrNull(); val openAlbum: (Album) -> Unit = { open(DetailRoute.Album(it.id)) }; val openArtist: (Artist) -> Unit = { open(DetailRoute.Artist(it.id)) }
                        val openPlaylist: (String) -> Unit = { open(DetailRoute.Playlist(it)) }; val openUserPlaylist: (Long) -> Unit = { open(DetailRoute.UserPlaylist(it)) }
                        val onShelfLink: (ShelfLink) -> Unit = { open(when (it) { is ShelfLink.ToPlaylist -> DetailRoute.Playlist(it.id); is ShelfLink.ToArtist -> DetailRoute.Artist(it.id) }) }
                        val reduced = LocalReducedMotion.current; val navKey = route?.let { "detail-${detailStack.size}-${it.encode()}" } ?: "tab-${tab.name}-$equaliserOpen"
                        AnimatedContent(Triple(route, tab, equaliserOpen) to navKey, contentKey = { (_, k) -> k }, transitionSpec = { if (reduced) snap<Float>().let { fadeIn(it) togetherWith fadeOut(it) } else (fadeIn(SitaraMotion.fade(200)) + scaleIn(SitaraMotion.smooth(), initialScale = 0.985f)) togetherWith fadeOut(SitaraMotion.fade(140)) }, label = "shellNav") { (target, saveKey) ->
                            val (activeRoute, activeTab, activeEq) = target
                            browseState.SaveableStateProvider(saveKey) {
                                when (activeRoute) {
                                    is DetailRoute.Mood -> MoodScreen(activeRoute.title, remember(details, activeRoute) { details.moodPage(activeRoute) }.collectAsState().value, popBack, { details.retry(activeRoute) }, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, onShelfLink, contentPadding)
                                    DetailRoute.Stats -> { var r by rememberSaveable { mutableStateOf(StatsRange.WEEK) }; StatsScreen(remember(details, r) { details.stats(r) }.collectAsState().value, r, settings.pauseListeningHistory, { r = it }, popBack, onPlay, { open(DetailRoute.Artist(it)) }, contentPadding, effectivePlayer.equaliser) }
                                    DetailRoute.Import -> ImportScreen(imports, importActions, { pickPlaylistFile.launch(PLAYLIST_FILE_TYPES) }, { importActions.close(); detailStack = detailStack.dropLast(1) + DetailRoute.UserPlaylist(it) }, popBack, contentPadding)
                                    DetailRoute.Scrobbling -> { val inBr by rememberUpdatedState(scrobbling.services.any { it.signIn == SignInStep.InBrowser }); LifecycleResumeEffect(Unit) { if (inBr) scrobblingActions.finishLastFmSignIn(); onPauseOrDispose {} }; ScrobblingScreen(scrobbling, scrobblingActions, popBack, contentPadding = contentPadding) }
                                    DetailRoute.Backup -> BackupScreen(backup, { createBackup.launch("sitara-backup-${LocalDate.now()}.json") }, { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, popBack, contentPadding)
                                    DetailRoute.OnThisPhone -> { LifecycleResumeEffect(Unit) { localActions.rescan(); onPauseOrDispose {} }; LocalScreen(local, settings.libraryLayout, settings.librarySort, (library as? LibraryState.Ready)?.library?.counts.orEmpty(), popBack, onPlay, onShuffle, openMenu, { k, g -> open(DetailRoute.LocalGroup(k, g.key)) }, { askMusicAccess.launch(musicPermission) }, { pickFolder.launch(null) }, { relinking = it; pickFolder.launch(Uri.parse(it.uri)) }, localActions, libraryActions, contentPadding) }
                                    is DetailRoute.LocalGroup -> LocalGroupScreen(remember(local.songs, activeRoute) { local.songs.groups(activeRoute.kind, LibrarySort.RECENTLY_ADDED).firstOrNull { it.key == activeRoute.key } }, popBack, onPlay, onShuffle, openMenu, contentPadding)
                                    null -> when (activeTab) {
                                        Tab.HOME -> HomeScreen(greetingText, home, homeActions, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, { openUserPlaylist(it.id) }, onShelfLink, contentPadding = contentPadding, onOpenSignalPath = effectivePlayer.signalPath?.let { { signalPathOpen = true } }, signalBadge = effectivePlayer.signalPath?.compactBadge, onOpenConnect = { equaliserOpen = false; tab = Tab.SETTINGS }, connectRunning = connectStatus is ConnectStatus.Running)
                                        Tab.SEARCH -> SearchScreen(query, onQueryChange, searchFilter, onSearchFilterChange, search, onRetrySearch, searchLanding, searchActions, onPlay, openAlbum, openArtist, { openPlaylist(it.id) }, { open(DetailRoute.Mood(it.params, it.title)) }, openMenu, contentPadding = contentPadding, onThisPhone = remember(query, local.songs) { matchLocalSongs(local.songs, query) })
                                        Tab.LIBRARY -> LibraryScreen(library, downloads, settings.libraryLayout, settings.librarySort, onPlay, { open(DetailRoute.LikedSongs) }, { open(DetailRoute.Stats) }, { open(DetailRoute.Import) }, { open(DetailRoute.OnThisPhone) }, { openUserPlaylist(it.id) }, openAlbum, openArtist, { libraryActions.createPlaylist(it, emptyList()) }, openMenu, { tab = Tab.SEARCH }, libraryActions, contentPadding = contentPadding, localSongs = local.songs.size, export = export, onExportDownloads = { pickExportFolder.launch(null) })
                                        Tab.SETTINGS -> if (activeEq) EqualiserScreen(player.equaliser, player.systemEqualiser, actions::setEqualiser, actions::openSystemEqualiser, { equaliserOpen = false }, contentPadding, autoEqProfile = effectivePlayer.autoEqProfile, onAutoEqChange = actions::setAutoEqProfile) else SettingsScreen(settings, onSettingsChange, downloads, onRemoveAllDownloads, { tab = Tab.HOME }, likedIds = savedIds.tracks, equaliserSummary = equaliserSummary(player.equaliser, player.systemEqualiser), onOpenEqualiser = { equaliserOpen = true }, onOpenStats = { open(DetailRoute.Stats) }, onClearHistory = onClearHistory, onImportPlaylist = { open(DetailRoute.Import) }, onOpenBackup = { open(DetailRoute.Backup) }, scrobblingSummary = scrobbling.summary, onOpenScrobbling = { open(DetailRoute.Scrobbling) }, contentPadding = contentPadding, export = export, onExportDownloads = { pickExportFolder.launch(null) }, connectStatus = connectStatus, showBack = false)
                                    }
                                    else -> DetailScreen(remember(details, activeRoute) { details.state(activeRoute) }.collectAsState().value, settings, savedIds, libraryActions, popBack, { details.retry(activeRoute) }, onPlay, onShuffle, { open(DetailRoute.Artist(it)) }, { open(DetailRoute.Album(it)) }, openMenu, contentPadding, { shareTarget = it })
                                }
                            }
                        }
                    }
                }
                ScrollEdge(haze, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(contentPadding.calculateTopPadding() + 16.dp))
                if (!wide) ScrollEdge(haze, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dockClearance + 32.dp), top = false)
                PlayerSheet(effectivePlayer, actions, navBottom + SitaraSpacing.DockBottom, initiallyExpanded = playerExpanded, expandRequests = playerRequests, collapseRequests = closePlayer, initialPage = playerPage, haze = haze, folded = if (wide) false else dockFolded, wide = wide, navigation = { _, folded -> val onTab: (Tab) -> Unit = { detailStack = emptyList(); equaliserOpen = false; dockFolded = false; tab = it }; if (wide) FloatingNavRail(tab, onTab) else FloatingNav(tab, folded, onTab) { dockFolded = false } }, onDockHeightChanged = { if (!wide) measuredDock = maxOf(measuredDock, it) }, onArtist = { open(DetailRoute.Artist(it)) }, onAddToPlaylist = { playlistTrack = it }, onSaveQueue = { queueToSave = it })
                menuTrack?.let { t -> SitaraSheet({ menuTrack = null }) { close -> val liked = t.id in savedIds.tracks; SongActions(t, liked, savedIds.downloads[t.id], { close { libraryActions.setLiked(t, !liked) } }, { close { actions.playNext(t) } }, { close { actions.addToQueue(t) } }, { close { playlistTrack = t } }, { close { libraryActions.download(listOf(t)) } }, { close { libraryActions.removeDownload(t.id) } }, { close { shareTarget = t.shareTarget() } }, { close { infoTrack = t } }) } }
                infoTrack?.let { t -> SitaraSheet({ infoTrack = null }) { _ -> val c = playCounts.firstOrNull { it.trackId == t.id }; val sz = if (t.isLocal) null else downloads.firstOrNull { it.track.id == t.id && it.state == DownloadState.DOWNLOADED }?.bytes; TrackInfoSheet(trackFacts(t, songSourceLabel(t.isLocal), formats[t.id], sz, c?.plays?.takeIf { it > 0 }?.let { playsLabel(it) }, c?.lastPlayedAt?.takeIf { it > 0 }?.let { lastPlayedLabel(it) })) } }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = if (wide) 84.dp else 0.dp, bottom = dockClearance))
                previewing?.let { pv -> val r = pv.route(); val st by remember(details, r) { details.state(r) }.collectAsState(); SitaraSheet({ previewing = null }) { close -> CollectionPreviewSheet(pv, st, { tr, i -> close { onPlay(tr, i) } }, { tr -> close { onShuffle(tr) } }, { close { open(r) } }, { details.retry(r) }, pv.shareTarget()?.let { t -> { close { shareTarget = t } } }, saved = when (val x = st) { is DetailState.AlbumReady -> x.album.id in savedIds.albums; is DetailState.ArtistReady -> x.page.artist.id in savedIds.artists; else -> false }, onSave = when (val x = st) { is DetailState.AlbumReady -> ({ libraryActions.setSaved(x.album, x.album.id !in savedIds.albums) }); is DetailState.ArtistReady -> ({ libraryActions.setSaved(x.page.artist, x.page.artist.id !in savedIds.artists) }); is DetailState.PlaylistReady -> ({ close { libraryActions.createPlaylist(x.playlist.title, x.playlist.tracks) } }); else -> null }) } }
                shareTarget?.let { t -> val ctx = LocalContext.current; val lt = stringResource(R.string.app_share_link); SitaraSheet({ shareTarget = null }) { close -> ShareSheetContent(t, { close { shareText(ctx, "${t.title}: ${t.link}", lt) } }, { close { scope.launch { try { shareQrImage(ctx, t) } catch (e: Exception) { if (e is CancellationException) throw e; snackbar.showSnackbar(imageFailure) } } } }) } }
                if (signalPathOpen) effectivePlayer.signalPath?.let { AudioPipelineSheet(it, actions::togglePureBypass, { signalPathOpen = false; detailStack = emptyList(); tab = Tab.SETTINGS; equaliserOpen = true }) { signalPathOpen = false } }
                queueToSave?.let { tr -> PlaylistNameSheet(stringResource(R.string.app_save_queue_as_playlist), "", stringResource(R.string.app_save), { queueToSave = null; libraryActions.createPlaylist(it, tr) }) { queueToSave = null } }
                playlistTrack?.let { t -> SitaraSheet({ playlistTrack = null }) { close -> AddToPlaylist(t, playlists, { close { libraryActions.addToPlaylist(it, t) } }, { close { libraryActions.createPlaylist(it, listOf(t)) } }) } }
            }
        }
    }
}

@Composable private fun FloatingNav(selected: Tab, folded: Boolean, onSelect: (Tab) -> Unit, onUnfold: () -> Unit) {
    val content = MaterialTheme.colorScheme.onSurface; val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f; val red = LocalReducedMotion.current
    if (folded) {
        val label = stringResource(R.string.app_tab_show_all, stringResource(selected.label))
        Box(Modifier.padding(start = 6.dp).size(SitaraSpacing.TouchTarget).tactilePressScale(0.94f).clip(CircleShape).clickable(role = Role.Button, onClick = onUnfold).semantics { contentDescription = label }, Alignment.Center) { Icon(selected.icon, null, tint = content, modifier = Modifier.size(21.dp)) }; return
    }
    val tabs = Tab.entries; val frac by animateFloatAsState(tabs.indexOf(selected).coerceAtLeast(0).toFloat(), SitaraMotion.orReduced(red, spring(0.80f, 440f)), label = "navLens"); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val activeBg = if (dark) Color.White.copy(0.08f) else Color.Black.copy(0.06f)
    BoxWithConstraints(Modifier.fillMaxWidth().height(SitaraSpacing.NavigationHeight).padding(horizontal = 8.dp, vertical = 4.dp)) {
        val sw = maxWidth / tabs.size
        Box(Modifier.align(Alignment.CenterStart).width(sw).fillMaxHeight().graphicsLayer { translationX = (sw.toPx() * frac).let { if (rtl) -it else it } }.padding(horizontal = 4.dp, vertical = 2.dp).clip(RoundedCornerShape(12.dp)).background(activeBg))
        Row(Modifier.fillMaxSize()) { tabs.forEach { t -> val a = t == selected; val fg = if (a) content else content.copy(0.62f); Column(Modifier.weight(1f).fillMaxHeight().tactilePressScale(0.96f).clip(RoundedCornerShape(12.dp)).selectable(a, role = Role.Tab) { onSelect(t) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(t.icon, null, tint = fg, modifier = Modifier.size(20.dp)); Text(stringResource(t.label), color = fg, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) } } }
    }
}

@Composable private fun FloatingNavRail(selected: Tab, onSelect: (Tab) -> Unit) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val activeBg = if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.06f)
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Tab.entries.forEach { t -> val a = t == selected; val fg = if (a) c.onSurface else c.onSurface.copy(0.62f); Column(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(14.dp)).selectable(a, role = Role.Tab) { onSelect(t) }.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Box(Modifier.width(52.dp).height(30.dp).clip(RoundedCornerShape(10.dp)).background(if (a) activeBg else Color.Transparent), Alignment.Center) { Icon(t.icon, null, tint = fg, modifier = Modifier.size(20.dp)) }; Spacer(Modifier.height(2.dp)); Text(stringResource(t.label), color = fg, style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.sp), maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) } }
    }
}

@Composable private fun greeting() = stringResource(when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> R.string.app_greeting_morning; in 12..17 -> R.string.app_greeting_afternoon; else -> R.string.app_greeting_evening })
private fun Activity.openAppSettings() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
