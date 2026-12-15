package app.sitara.music

import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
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
import app.sitara.music.core.data.library.LyricsCacheRepository
import app.sitara.music.core.data.local.folderName
import app.sitara.music.core.data.local.hasMusicPermission
import app.sitara.music.core.data.local.keepFolder
import app.sitara.music.core.data.scrobble.ScrobbleAccounts
import app.sitara.music.core.data.scrobble.ScrobbleOutbox
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.ImportJob
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.scrobbleTargets
import app.sitara.music.core.model.toDownload
import app.sitara.music.core.model.toScrobble
import app.sitara.music.core.player.AudioSignalPathBuilder
import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectCommandHandler
import app.sitara.music.core.player.ConnectQueueItem
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.ConnectState
import app.sitara.music.core.player.ConnectStateProvider
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.QueueState
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.core.player.SleepTimerState
import app.sitara.music.core.player.SmartQueueDj
import app.sitara.music.core.player.TrackTempo
import app.sitara.music.core.player.hasSystemEqualiser
import app.sitara.music.core.player.systemEqualiserPanel
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.OnlineHomeLoader
import app.sitara.music.feature.home.homeFeed
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalActions
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.player.RadioStatus
import app.sitara.music.feature.player.SleepTimerStatus
import app.sitara.music.feature.player.TranslationState
import app.sitara.music.feature.search.MoodsState
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.search.searchStates
import app.sitara.music.feature.search.searchSuggestions
import app.sitara.music.feature.search.withRecentSearch
import app.sitara.music.feature.settings.BackupActions
import app.sitara.music.feature.settings.BackupFailure
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.feature.settings.ScrobbleServiceState
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingState
import app.sitara.music.feature.settings.SignInProblem
import app.sitara.music.feature.settings.SignInStep
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.TranslationException
import app.sitara.music.source.lyrics.TranslationProblem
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
import app.sitara.music.source.youtube.playlistIdFromLink
import app.sitara.music.source.youtube.videoIdFromLink
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(private val app: SitaraApplication) : ViewModel(), PlayerActions, LibraryActions, SearchActions, LocalActions, DetailPages {
    private val player = app.player
    private val onlineHome = OnlineHomeLoader(viewModelScope, { app.youtube.home(it) }, app.youtube::moreHome, app.youtube::trending)
    val homeActions: HomeActions = onlineHome
    val settings: StateFlow<SitaraSettings> = app.settings.settings.uiState(SitaraSettings(), SharingStarted.Eagerly)
    val query = MutableStateFlow("")
    val searchFilter: StateFlow<SearchFilter> = settings.map { it.searchFilter }.uiState(SearchFilter.SONGS, SharingStarted.Eagerly)
    private val searchRetries = signalFlow()
    private val tabRequests = Channel<Tab>(Channel.CONFLATED)
    private val playerRequests = Channel<Unit>(Channel.CONFLATED)
    private val detailRequests = Channel<DetailRoute>(Channel.CONFLATED)
    private val importRequests = Channel<Unit>(Channel.CONFLATED)
    private var pendingShare: SharedRequest? = null
    val requestedTabs: Flow<Tab> = tabRequests.receiveAsFlow()
    val requestedPlayer: Flow<Unit> = playerRequests.receiveAsFlow()
    val requestedDetail: Flow<DetailRoute> = detailRequests.receiveAsFlow()
    val requestedImport: Flow<Unit> = importRequests.receiveAsFlow()

    private val spotifyReader by lazy { spotifyEmbedReader() }
    val imports = PlaylistImports(viewModelScope, app.library.importer(YouTubeImportCatalogue(app.youtube)) { readSpotifyList(spotifyReader, it) }) { uri ->
        readPlaylistFile(app.contentResolver, Uri.parse(uri), app.getString(R.string.app_imported_playlist))
    }
    val scrobbling = ScrobblingSettings(viewModelScope, app.scrobbling) { url ->
        launchActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)), R.string.app_no_browser_for_lastfm)
    }
    val backups = Backups(viewModelScope, app.library.backups, app.settings, app.contentResolver)
    val exports get() = app.exports
    val connectStatus: StateFlow<ConnectStatus> get() = app.connect.status
    val search: StateFlow<SearchState> = searchStates(query, searchRetries, 300, searchFilter, app.youtube::search).uiState(SearchState.Idle)

    private val moodRetries = signalFlow()
    private val moods: Flow<MoodsState> = moodRetries.onStart { emit(Unit) }.transformLatest {
        emit(MoodsState.Loading)
        emit(runSafe(MoodsState.Failed) { MoodsState.Ready(app.youtube.moods()) })
    }
    val searchLanding: StateFlow<SearchLanding> = combine(
        settings.map { it.recentSearches }.distinctUntilChanged(),
        searchSuggestions(query, 200, { settings.value.recentSearches }, app.youtube::suggestions),
        moods, ::SearchLanding,
    ).uiState(SearchLanding(), SharingStarted.Lazily)

    private val radio = MutableStateFlow(RadioStatus.READY)
    private val lyricsRetries = signalFlow()
    private val lyricsPicks = MutableSharedFlow<String>(extraBufferCapacity = 1)
    private val lyrics: StateFlow<LyricsState> = player.state.map { it.queue.current }.distinctUntilChangedBy { it?.id }.flatMapLatest { track ->
        if (track == null) {
            flowOf<LyricsState>(LyricsState.NotFound)
        } else {
            lyricsRetries.onStart { emit(Unit) }.transformLatest {
                emit(LyricsState.Loading)
                val found = lookUpLyrics(track)
                emit(found)
                if (found is LyricsState.Found) {
                    lyricsPicks.collect { id ->
                        val match = found.matches.firstOrNull { it.providerId == id } ?: return@collect
                        emit(found.copy(lyrics = match.lyrics))
                        app.lyrics.choose(track, id)
                    }
                }
            }
        }
    }.uiState(LyricsState.NotFound, SharingStarted.Eagerly)

    val downloads: StateFlow<List<SongDownload>> = app.songDownloads.songs
    val playCounts: StateFlow<List<PlayCount>> = app.library.history.counts.catch { emit(emptyList()) }.uiState(emptyList())
    val formats: StateFlow<Map<String, StreamFormat>> get() = app.streamFormats

    private val likedDownloads = LikedDownloads(object : LikedDownloadQueue {
        override fun states() = downloads.value.associate { it.track.id to it.state }
        override fun enqueue(tracks: List<Track>) = download(tracks)
    })
    private val completedDownloads = downloads.map { list -> list.filter { it.state == DownloadState.DOWNLOADED }.map { it.track.id to it.bytes }.sortedBy { it.first } }.distinctUntilChanged()
    private val readyCurrent = player.state.map { it.queueRestored to it.queue.current?.id }.filter { it.first }.map { it.second }.distinctUntilChanged()
    private val musicAccess = MutableStateFlow(app.hasMusicPermission())
    private val scanning = MutableStateFlow(false)

    val local: StateFlow<LocalLibraryState> = combine(app.library.local.songs, app.library.local.folders, musicAccess, scanning, ::LocalLibraryState)
        .catch { emit(LocalLibraryState(musicAccess = musicAccess.value)) }.uiState(LocalLibraryState(musicAccess = musicAccess.value), SharingStarted.Eagerly)
    val savedIds: StateFlow<SavedIds> = combine(
        app.library.likedSongs.ids, app.library.saved.albumIds, app.library.saved.artistIds, downloads.map { it.associate { d -> d.track.id to d.state } }, ::SavedIds,
    ).uiState(SavedIds(), SharingStarted.Eagerly)
    val library: StateFlow<LibraryState> = combine(
        combine(app.library.likedSongs.tracks, app.library.history.recent(RECENT_SHELF), app.library.playlists.all, app.library.saved.albums, app.library.saved.artists, ::SavedLibrary),
        app.library.history.counts,
    ) { saved, counts -> LibraryState.Ready(saved.copy(counts = counts)) }.catch<LibraryState> { emit(LibraryState.Failed) }.uiState(LibraryState.Loading)
    val home: StateFlow<HomeFeed> = combine(onlineHome.state, library) { online, saved ->
        if (saved is LibraryState.Ready) saved.library.run { homeFeed(online, recent, liked, playlists, albums) } else HomeFeed(online)
    }.uiState(HomeFeed())
    val playlists: StateFlow<List<PlaylistSummary>> = app.library.playlists.all.catch { emit(emptyList()) }.uiState(emptyList())

    private val pages = mutableMapOf<DetailRoute, MutableStateFlow<DetailState>>()
    private val moodPages = mutableMapOf<DetailRoute.Mood, MutableStateFlow<FeedState>>()
    private val ownPages = mutableMapOf<DetailRoute, StateFlow<DetailState>>()
    private val systemEqualiser = app.hasSystemEqualiser()
    private val trimDb = player.state.map { it.queue.current?.id }.distinctUntilChanged().flatMapLatest { it?.let(app.library.songGain::trimDb) ?: flowOf(0) }.catch { emit(0) }
    private val nowPlaying = combine(player.state, lyrics, player.sleepTimerState, radio, savedIds) { s, l, timer, radioStatus, saved ->
        PlayerUiState(
            s.queue.current, s.isPlaying, s.positionMs, s.durationMs, s.queue.upNext, s.queue.upNextFromRadio, s.queue.shuffled, s.queue.repeatMode, l, app.lyrics.names,
            sleepTimer = when (timer) {
                SleepTimerState.Off -> SleepTimerStatus.Off
                SleepTimerState.EndOfTrack -> SleepTimerStatus.EndOfTrack
                is SleepTimerState.Counting -> SleepTimerStatus.Counting(timer.remainingMs)
            },
            radio = radioStatus, liked = s.queue.current?.id in saved.tracks, tuning = s.tuning, failed = s.failed,
        )
    }
    private val translating = MutableStateFlow(false)
    private val translationLanguage = settings.map { it.translationLanguage ?: Locale.getDefault().toLanguageTag().substringBefore('-').ifEmpty { "en" } }.distinctUntilChanged()
    private val translationRetries = signalFlow()
    private val translation: StateFlow<TranslationState> = combine(lyrics, translating, translationLanguage, ::Triple).flatMapLatest { (state, on, lang) ->
        if (!on || state !is LyricsState.Found) flowOf<TranslationState>(TranslationState.Off) else translationRetries.onStart { emit(Unit) }.transformLatest { emit(TranslationState.Translating(lang)); emit(translate(state, lang)) }
    }.uiState(TranslationState.Off, SharingStarted.Eagerly)

    val playerState: StateFlow<PlayerUiState> = combine(nowPlaying, settings, trimDb, app.streamFormats, translation) { ui, s, trim, fmts, translated ->
        val stream = ui.track?.let { fmts[it.id] }
        ui.copy(
            equaliser = s.equaliser, systemEqualiser = systemEqualiser, trimDb = trim, stream = stream, translation = translated,
            lyricsOffsetMs = s.lyricsOffsetMs, showTransliteration = s.showTransliteration, ambientCanvas = s.ambientCanvas,
            waveformScrubber = s.waveformScrubber, pureBypass = s.pureBypass, signalPath = ui.track?.let { AudioSignalPathBuilder.build(stream, s, isLocal = it.isLocal) },
        )
    }.combine(PlaybackEngineRegistry.blend) { ui, blend -> ui.copy(blend = blend) }
        .combine(PlaybackEngineRegistry.signalPath) { ui, livePath ->
            ui.copy(signalPath = when { ui.track == null -> null; livePath != null && livePath.pureBypass == ui.pureBypass -> livePath; else -> ui.signalPath })
        }.uiState(PlayerUiState(), SharingStarted.Eagerly)

    init {
        player.connect()
        viewModelScope.launch { combine(completedDownloads, settings.map { it.downloadCap }.distinctUntilChanged(), readyCurrent) { _, c, p -> c to p }.collect { (c, p) -> app.songDownloads.enforceCap(c.bytes, p) } }
        viewModelScope.launch { combine(settings.map { it.downloadLikedSongs }.distinctUntilChanged(), app.library.likedSongs.tracks) { on, liked -> on to liked }.collect { (on, liked) -> if (on) likedDownloads.sync(liked) else likedDownloads.disable() } }
        viewModelScope.launch { search.collect { playSharedSongIfResolved(it) } }
        val queue = player.state.map { it.queue }
        viewModelScope.launch { queue.distinctUntilChangedBy { it.currentEntry?.uid }.collect { radio.value = RadioStatus.READY } }
        viewModelScope.launch { queue.filter { it.runningOut }.distinctUntilChangedBy { it.currentEntry?.uid }.collectLatest(::extendWithRadio) }
        app.connect.attach({ playerState.value.toConnectState() }) { cmd -> viewModelScope.launch { dispatchConnectCommand(cmd, this@AppViewModel) } }
        viewModelScope.launch { settings.map { it.lanConnectEnabled }.distinctUntilChanged().collect(app.connect::setEnabled) }
        rescan()
    }

    override fun state(route: DetailRoute): StateFlow<DetailState> = when (route) {
        DetailRoute.LikedSongs -> ownPages.getOrPut(route) { app.library.likedSongs.tracks.map(DetailState::LikedReady).ownPage() }
        is DetailRoute.UserPlaylist -> ownPages.getOrPut(route) { app.library.playlists.playlist(route.id).map { it?.let(DetailState::UserPlaylistReady) ?: DetailState.Gone }.ownPage() }
        else -> pages.getOrPut(route) { MutableStateFlow<DetailState>(DetailState.Loading).also { load(route, it) } }
    }

    private fun Flow<DetailState>.ownPage() = catch { emit(DetailState.Failed) }.uiState(DetailState.Loading)

    override fun stats(range: StatsRange): StateFlow<StatsState> {
        val zone = ZoneId.systemDefault()
        val since = range.startMs(System.currentTimeMillis(), zone, WeekFields.of(Locale.getDefault()).firstDayOfWeek)
        return app.library.history.stats(since, zone).map<ListeningStats, StatsState>(StatsState::Ready).catch { emit(StatsState.Failed) }.uiState(StatsState.Loading)
    }

    override fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState> = moodPages.getOrPut(route) { MutableStateFlow<FeedState>(FeedState.Loading).also { loadMood(route, it) } }
    override fun retry(route: DetailRoute) { if (route is DetailRoute.Mood) moodPages[route]?.let { loadMood(route, it) } else pages[route]?.let { load(route, it) } }

    private fun loadMood(route: DetailRoute.Mood, into: MutableStateFlow<FeedState>) {
        viewModelScope.launch { into.value = FeedState.Loading; into.value = runSafe(FeedState.Failed) { FeedState.Ready(app.youtube.moodPage(route.params).shelves, null) } }
    }

    private fun load(route: DetailRoute, into: MutableStateFlow<DetailState>) {
        viewModelScope.launch {
            into.value = DetailState.Loading
            into.value = runSafe(DetailState.Failed) {
                when (route) {
                    is DetailRoute.Artist -> DetailState.ArtistReady(browse { artist(route.id) })
                    is DetailRoute.Album -> DetailState.AlbumReady(browse { album(route.id) })
                    is DetailRoute.Playlist -> DetailState.PlaylistReady(browse { playlist(route.id) })
                    else -> error("Route $route has its own state")
                }
            }
        }
    }

    private suspend fun <T : Any> browse(page: suspend BrowseSource.() -> T?): T = app.youtube.page() ?: throw NoSuchElementException("No catalogue has this page")
    private suspend fun lookUpLyrics(track: Track) = runSafe<LyricsState>(LyricsState.Failed) { app.lyrics.lookUp(track).takeIf { it.isNotEmpty() }?.let { LyricsState.Found(it.first().lyrics, it) } ?: LyricsState.NotFound }

    override fun retryLyrics() {
        val track = player.state.value.queue.current ?: return
        if (lyrics.value != LyricsState.Failed && lyrics.value != LyricsState.NotFound) return
        viewModelScope.launch { app.library.lyrics.forgetMisses(track.id); lyricsRetries.emit(Unit) }
    }

    override fun chooseLyrics(providerId: String) { lyricsPicks.tryEmit(providerId) }

    private suspend fun translate(found: LyricsState.Found, language: String): TranslationState = try {
        val track = player.state.value.queue.current ?: return TranslationState.Off
        val providerId = found.matches.firstOrNull { it.lyrics == found.lyrics }?.providerId ?: found.lyrics.source.orEmpty()
        TranslationState.Translated(app.translator.translate(track.id, providerId, found.lyrics.lines.map { it.text }, language))
    } catch (e: TranslationException) {
        TranslationState.Failed(e.problem, language)
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        TranslationState.Failed(TranslationProblem.SERVICE, language)
    }

    override fun toggleTranslation() { translating.value = !translating.value }
    override fun toggleTransliteration() = editSettings { it.copy(showTransliteration = !it.showTransliteration) }
    override fun retryTranslation() { translationRetries.tryEmit(Unit) }
    override fun setTranslationLanguage(language: String) = editSettings { it.copy(translationLanguage = language) }
    override fun setLyricsOffset(offsetMs: Long) = editSettings { it.copy(lyricsOffsetMs = offsetMs.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)) }
    override fun startRadio() { if (radio.value != RadioStatus.LOADING) viewModelScope.launch { extendWithRadio(player.state.value.queue) } }

    private suspend fun extendWithRadio(queue: QueueState) {
        val seed = queue.current?.takeIf { !it.isLocal } ?: return
        radio.value = RadioStatus.LOADING
        val picks = runSafe(emptyList()) { app.youtube.radio(seed, queue.items.mapTo(HashSet()) { it.id }).orEmpty() }
        player.appendRadio(picks)
        radio.value = if (picks.isEmpty()) RadioStatus.UNAVAILABLE else RadioStatus.READY
    }

    fun openPlayer() { playerRequests.trySend(Unit) }

    fun openShortcut(target: ShortcutTarget) {
        when (target) { ShortcutTarget.SEARCH -> tabRequests.trySend(Tab.SEARCH); ShortcutTarget.LIKED_SONGS -> detailRequests.trySend(DetailRoute.LikedSongs); ShortcutTarget.NOW_PLAYING -> playerRequests.trySend(Unit) }
    }

    fun importPlaylist(link: String) { imports.prefill(link); importRequests.trySend(Unit) }

    fun open(request: SharedRequest) {
        pendingShare = request.takeIf { it.playVideoId != null }
        query.value = request.query
        tabRequests.trySend(Tab.SEARCH)
        playSharedSongIfResolved(search.value)
    }

    private fun playSharedSongIfResolved(state: SearchState) {
        val track = pendingShare?.let { autoplayTrack(state, it) } ?: return
        pendingShare = null
        player.play(listOf(track), 0)
    }

    fun play(tracks: List<Track>, index: Int) = player.play(tracks, index)
    fun shuffle(tracks: List<Track>) = player.shuffle(tracks)
    fun retrySearch() { searchRetries.tryEmit(Unit) }
    fun setSearchFilter(filter: SearchFilter) = editSettings { it.copy(searchFilter = filter) }
    override fun saveSearch(query: String) = editSettings { it.copy(recentSearches = it.recentSearches.withRecentSearch(query)) }
    override fun removeRecentSearch(query: String) = editSettings { it.copy(recentSearches = it.recentSearches - query) }
    override fun clearRecentSearches() = editSettings { it.copy(recentSearches = emptyList()) }
    override fun retryMoods() { moodRetries.tryEmit(Unit) }
    fun updateSettings(s: SitaraSettings) = editSettings { s }
    override fun setEqualiser(equaliser: EqualiserSettings) = editSettings { it.copy(equaliser = equaliser) }
    override fun togglePureBypass() = editSettings { it.copy(pureBypass = !it.pureBypass) }
    override fun setLibraryLayout(layout: LibraryLayout) = editSettings { it.copy(libraryLayout = layout) }
    override fun setLibrarySort(sort: LibrarySort) = editSettings { it.copy(librarySort = sort) }
    override fun openSystemEqualiser() = launchActivity(systemEqualiserPanel(app, player.audioSessionId), R.string.app_system_equaliser_unavailable)
    override fun setTrimDb(db: Int) { player.state.value.queue.current?.id?.let { id -> app.writeLibrary { app.library.songGain.setTrimDb(id, db) } } }
    override fun togglePlay() = player.togglePlay()
    override fun retryPlayback() = player.retry()
    override fun next() = player.next()
    override fun previous() = player.previous()
    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)
    override fun toggleShuffle() = player.toggleShuffle()
    override fun cycleRepeat() = player.cycleRepeat()
    override fun playQueueIndex(upNextIndex: Int) = player.playUpNext(upNextIndex)
    override fun setSpeed(speed: Float) = player.setSpeed(speed)
    override fun setPitch(semitones: Int) = player.setPitch(semitones)
    override fun resetTuning() = player.resetTuning()
    override fun moveUpNext(from: Int, to: Int) = player.moveUpNext(from, to)
    override fun removeUpNext(index: Int) = player.removeUpNext(index)
    override fun undoRemoveUpNext() = player.undoRemoveUpNext()
    override fun shuffleUpNext() = player.shuffleUpNext()
    override fun undoSmartOrderUpNext() = player.undoReorderUpNext()
    override fun dedupeUpNext() = player.dedupeUpNext()
    override fun undoDedupeUpNext() = player.undoDedupeUpNext()
    override fun startSleepTimer(minutes: Int) = player.startSleepTimer(minutes)
    override fun extendSleepTimer(minutes: Int) = player.extendSleepTimer(minutes)
    override fun sleepAtEndOfTrack() = player.sleepAtEndOfTrack()
    override fun cancelSleepTimer() = player.cancelSleepTimer()

    override fun smartOrderUpNext() {
        val snapshot = player.state.value
        val current = snapshot.queue.current ?: return
        val upcoming = snapshot.queue.upNext.takeIf { it.size >= 3 } ?: return
        viewModelScope.launch {
            suspend fun tempoOf(t: Track) = TrackTempo(t, runCatching { app.songBeats.get(t.id) }.getOrNull()?.let { it.outro?.grid?.bpm ?: it.intro?.grid?.bpm }?.toFloat())
            player.reorderUpNext(SmartQueueDj.smoothOrder(tempoOf(current), upcoming.map { tempoOf(it) }))
        }
    }

    override fun playNext(track: Track) { if (player.state.value.queue.current != null) toast(app.getString(R.string.app_playing_next)); player.playNext(listOf(track)) }
    override fun addToQueue(track: Track) { if (player.state.value.queue.current != null) toast(app.getString(R.string.app_added_to_queue)); player.addToQueue(listOf(track)) }
    override fun toggleLike() { player.state.value.queue.current?.let { setLiked(it, it.id !in savedIds.value.tracks) } }

    override fun setLiked(track: Track, liked: Boolean) {
        app.writeLibrary { app.library.likedSongs.setLiked(track, liked) }
        if (liked && settings.value.downloadLikedSongs) likedDownloads.like(track) else likedDownloads.unlike(track.id)
    }

    override fun setSaved(album: Album, saved: Boolean) = app.writeLibrary { app.library.saved.setSaved(album, saved) }
    override fun setSaved(artist: Artist, saved: Boolean) = app.writeLibrary { app.library.saved.setSaved(artist, saved) }
    override fun renamePlaylist(id: Long, name: String) = app.writeLibrary { app.library.playlists.rename(id, name) }
    override fun deletePlaylist(id: Long) = app.writeLibrary { app.library.playlists.delete(id) }
    override fun movePlaylistEntry(id: Long, from: Int, to: Int) = app.writeLibrary { app.library.playlists.move(id, from, to) }
    override fun removePlaylistEntry(id: Long, entryId: Long) = app.writeLibrary { app.library.playlists.removeEntry(id, entryId) }
    override fun removeDownload(trackId: String) = app.songDownloads.remove(trackId)
    fun removeAllDownloads() = app.songDownloads.removeAll()
    override fun removeFolder(folder: LocalFolder) = app.writeLibrary { app.library.local.removeFolder(folder.uri) }
    fun clearListeningHistory() = app.writeLibrary { app.library.history.clear() }
    override fun rescan() { viewModelScope.launch { scanLocal { app.library.local.rescan() } } }
    override fun addFolder(uri: String) = openFolder(uri, null)
    override fun relinkFolder(folder: LocalFolder, uri: String) = openFolder(uri, folder.uri)

    override fun download(tracks: List<Track>) {
        val wanted = tracks.toDownload(downloads.value.associate { it.track.id to it.state }).ifEmpty { return }
        toast(if (wanted.size == 1) app.getString(R.string.app_downloading) else app.resources.getQuantityString(R.plurals.app_downloading_songs, wanted.size, wanted.size))
        app.songDownloads.download(wanted)
    }

    private fun openFolder(uri: String, replaceUri: String?) {
        viewModelScope.launch {
            scanLocal {
                val tree = Uri.parse(uri)
                app.contentResolver.keepFolder(tree)
                if (replaceUri != null && uri != replaceUri) app.library.local.removeFolder(replaceUri)
                app.library.local.addFolder(uri, app.contentResolver.folderName(tree))
            }
        }
    }

    private suspend fun scanLocal(work: suspend () -> Unit) {
        scanning.value = true
        try {
            musicAccess.value = app.hasMusicPermission()
            work()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            toast(app.getString(R.string.app_local_read_failed))
        } finally {
            scanning.value = false
        }
    }

    override fun createPlaylist(name: String, tracks: List<Track>) = app.writeLibrary {
        app.library.playlists.append(app.library.playlists.create(name), tracks)
        if (tracks.isNotEmpty()) {
            toast(if (tracks.size == 1) app.getString(R.string.app_added_to_playlist, name) else app.resources.getQuantityString(R.plurals.app_saved_songs_to_playlist, tracks.size, tracks.size, name))
        }
    }

    override fun addToPlaylist(playlist: PlaylistSummary, track: Track) = app.writeLibrary {
        toast(app.getString(if (app.library.playlists.add(playlist.id, track)) R.string.app_added_to_playlist else R.string.app_already_in_playlist, playlist.name))
    }

    override fun onCleared() { app.connect.detach(); app.connect.stop(); player.release() }

    private fun launchActivity(intent: Intent, fallbackRes: Int) = try { app.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: ActivityNotFoundException) { toast(app.getString(fallbackRes)) }
    private fun editSettings(edit: (SitaraSettings) -> SitaraSettings) { viewModelScope.launch { app.settings.update(edit) } }
    private fun toast(text: String) = Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    private fun signalFlow() = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private fun <T> Flow<T>.uiState(initial: T, started: SharingStarted = SharingStarted.WhileSubscribed(5_000)): StateFlow<T> = stateIn(viewModelScope, started, initial)

    companion object {
        private const val RECENT_SHELF = 20
        fun factory(app: SitaraApplication): ViewModelProvider.Factory = viewModelFactory { initializer { AppViewModel(app) } }
    }
}

private inline fun <T> runSafe(fallback: T, block: () -> T): T = try { block() } catch (e: Exception) { if (e is CancellationException) throw e; fallback }

interface LikedDownloadQueue {
    fun states(): Map<String, DownloadState>
    fun enqueue(tracks: List<Track>)
}

class LikedDownloads(private val queue: LikedDownloadQueue) {
    private var enabled = false
    private val asked = mutableSetOf<String>()

    fun sync(liked: List<Track>) {
        enabled = true
        val states = queue.states()
        asked.removeAll { states[it] == DownloadState.FAILED }
        val missing = liked.asSequence().filterNot { it.isLocal }.filter { states[it.id].let { s -> s == null || s == DownloadState.FAILED } }.filter { it.id !in asked }.distinctBy { it.id }.toList()
        if (missing.isEmpty()) return
        asked += missing.map { it.id }
        queue.enqueue(missing)
    }

    fun disable() { enabled = false }
    fun like(track: Track) { if (enabled) sync(listOf(track)) }
    fun unlike(trackId: String) { asked -= trackId }
}

class SitaraConnectBridge(
    private val scope: CoroutineScope, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val serverFactory: (ConnectStateProvider, ConnectCommandHandler) -> SitaraConnectServer = { p, h -> SitaraConnectServer(p, h, bindAddress = InetAddress.getByName("0.0.0.0")) },
) {
    private val lock = Any()
    private val stateRef = AtomicReference(ConnectStateProvider { ConnectState() })
    private val commandRef = AtomicReference(ConnectCommandHandler {})
    private val _status = MutableStateFlow<ConnectStatus>(ConnectStatus.Off)
    val status: StateFlow<ConnectStatus> = _status
    private var desiredEnabled = false
    private var activeServer: SitaraConnectServer? = null
    private var lifecycleJob: Job? = null

    fun attach(provider: ConnectStateProvider, handler: ConnectCommandHandler) { stateRef.set(provider); commandRef.set(handler) }
    fun detach() { stateRef.set(ConnectStateProvider { ConnectState() }); commandRef.set(ConnectCommandHandler {}) }
    fun stop() = setEnabled(false)

    fun setEnabled(enabled: Boolean) {
        val toClose: SitaraConnectServer?
        val previousJob: Job?
        synchronized(lock) {
            if (enabled == desiredEnabled && ((enabled && (activeServer != null || lifecycleJob?.isActive == true)) || (!enabled && activeServer == null))) return
            desiredEnabled = enabled
            previousJob = lifecycleJob; lifecycleJob = null
            toClose = if (!enabled) activeServer.also { activeServer = null } else null
            _status.value = if (enabled) ConnectStatus.Starting else ConnectStatus.Off
        }
        previousJob?.cancel()
        if (!enabled) { if (toClose != null) scope.launch(ioDispatcher) { runCatching { toClose.close() } }; return }
        val job = scope.launch(ioDispatcher) {
            var created: SitaraConnectServer? = null
            val server = try {
                serverFactory(ConnectStateProvider { stateRef.get().currentState() }, ConnectCommandHandler { commandRef.get().onCommand(it) }).also { created = it; it.start() }
            } catch (e: Exception) {
                created?.let { runCatching { it.close() } }
                if (e is CancellationException) throw e
                synchronized(lock) { if (desiredEnabled) _status.value = ConnectStatus.Failed }
                return@launch
            }
            if (!synchronized(lock) { if (desiredEnabled) { activeServer = server; true } else false }) { runCatching { server.close() }; return@launch }
            try {
                server.status.collect { s -> synchronized(lock) { if (desiredEnabled && activeServer === server) _status.value = s.toUiStatus() } }
            } finally {
                synchronized(lock) { if (activeServer === server) activeServer = null }
                runCatching { server.close() }
            }
        }
        synchronized(lock) { if (desiredEnabled) lifecycleJob = job else job.cancel() }
    }
}

internal fun ConnectServerStatus.toUiStatus(): ConnectStatus {
    val u = url
    val p = pin
    return if (running && u != null && p != null) ConnectStatus.Running(u, p) else ConnectStatus.Off
}

internal fun PlayerUiState.toConnectState(): ConnectState {
    val activeLyric = (lyrics as? LyricsState.Found)?.lyrics?.let { f -> f.lines.getOrNull(LyricsCursor.activeLineIndex(f, LyricsCursor.offsetPosition(positionMs, lyricsOffsetMs)))?.text }
    return ConnectState(track?.title, track?.artist, track?.album, positionMs, durationMs, isPlaying, shuffled, repeatMode.name, liked, upNext.mapIndexed { i, t -> ConnectQueueItem(i, t.title, t.artist, t.durationMs) }, activeLyric, track?.artwork?.imageUrl)
}

internal fun dispatchConnectCommand(command: ConnectCommand, actions: PlayerActions) = when (command) {
    ConnectCommand.TogglePlay -> actions.togglePlay()
    ConnectCommand.Next -> actions.next()
    ConnectCommand.Previous -> actions.previous()
    ConnectCommand.ToggleShuffle -> actions.toggleShuffle()
    ConnectCommand.CycleRepeat -> actions.cycleRepeat()
    ConnectCommand.ToggleLike -> actions.toggleLike()
    is ConnectCommand.Seek -> actions.seekTo(command.positionMs)
    is ConnectCommand.PlayQueueIndex -> actions.playQueueIndex(command.index)
}

private const val MAX_FILE_BYTES = 4 * 1024 * 1024
private const val MAX_BACKUP_BYTES = 64 * 1024 * 1024
private val webmOpusToOggFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> webmOpusToOgg(b, o, t) }
private val mp4TaggerFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> tagMp4(b, t, o) }

private fun readCappedBytes(input: InputStream, maxBytes: Int, chunkSize: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buf = ByteArray(chunkSize)
    while (true) {
        val count = input.read(buf)
        if (count < 0) return out.toByteArray()
        out.write(buf, 0, count)
        if (out.size() > maxBytes) return null
    }
}

interface ExportFolder {
    fun names(): Set<String>
    fun write(name: String, content: (OutputStream) -> Unit)
    fun remove(name: String)
}

class DownloadExporter(
    private val downloaded: suspend () -> List<Track>, private val readWhole: suspend (String) -> ByteArray?,
    private val lyrics: LyricsCacheRepository, private val lyricSources: List<String>, private val cover: suspend (Track) -> ByteArray?,
) {
    suspend fun export(folder: ExportFolder, progress: (done: Int, total: Int) -> Unit): DownloadExport {
        val songs = downloaded()
        if (songs.isEmpty()) return DownloadExport.Failed(ExportProblem.NOTHING_DOWNLOADED)
        var exported = 0
        var withLyrics = 0
        var untagged = 0
        val failures = mutableListOf<ExportFailure>()
        withContext(Dispatchers.IO) { folder.names() }
        val taken = mutableSetOf<String>()
        songs.forEachIndexed { index, track ->
            progress(index, songs.size)
            val written = try {
                exportOne(track, folder, taken)
            } catch (e: ExportSkip) {
                failures += ExportFailure(track.title, e.reason); null
            } catch (e: OutOfMemoryError) {
                failures += ExportFailure(track.title, ExportSkipReason.TOO_LARGE); null
            }
            if (written != null) { exported++; if (written.lyrics) withLyrics++; if (!written.tagged) untagged++ }
        }
        progress(songs.size, songs.size)
        return DownloadExport.Done(exported, withLyrics, untagged, failures.size, failures)
    }

    private class Written(val lyrics: Boolean, val tagged: Boolean)

    private suspend fun exportOne(track: Track, folder: ExportFolder, taken: MutableSet<String>): Written {
        val bytes = try { readWhole(track.id) ?: throw ExportSkip(ExportSkipReason.INCOMPLETE) } catch (e: IOException) { throw ExportSkip(ExportSkipReason.INCOMPLETE) }
        val staged = withContext(Dispatchers.IO) { File.createTempFile("sitara-export-", ".audio") }
        try {
            val (synced, plain) = lyricsOf(track.id)
            val tags = SongTags(track.title, track.artist, track.album, track.durationMs, cover(track), "image/jpeg", plain)
            val (extension, tagger) = try {
                when (sniffContainer(bytes.copyOf(16))) {
                    AudioContainer.WEBM -> if (withContext(Dispatchers.Default) { isOpusWebm(bytes) }) "opus" to webmOpusToOggFn else "webm" to null
                    AudioContainer.MP4 -> "m4a" to mp4TaggerFn
                    AudioContainer.UNKNOWN -> throw ExportSkip(ExportSkipReason.UNSUPPORTED)
                }.also { (_, fn) -> withContext(Dispatchers.IO) { staged.outputStream().buffered().use { out -> fn?.invoke(bytes, out, tags) ?: out.write(bytes) } } }
            } catch (e: Exception) {
                when (e) {
                    is UnsupportedAudioException, is IndexOutOfBoundsException, is IllegalArgumentException -> throw ExportSkip(ExportSkipReason.DAMAGED)
                    else -> throw e
                }
            }
            val name = generateSequence(1) { it + 1 }.map { exportFileName(track.artist, track.title, extension, it) }.first { it.substringBeforeLast('.').lowercase() !in taken }
            taken += name.substringBeforeLast('.').lowercase()
            withContext(Dispatchers.IO) {
                folder.write(name) { out -> staged.inputStream().use { it.copyTo(out) } }
                val sidecar = sidecarName(name, "lrc")
                if (synced != null) folder.write(sidecar) { it.write(lrcFile(tags, synced).toByteArray()) } else folder.remove(sidecar)
            }
            return Written(synced != null, tagger != null)
        } finally {
            withContext(Dispatchers.IO + NonCancellable) { staged.delete() }
        }
    }

    private suspend fun lyricsOf(trackId: String): Pair<String?, String?> {
        val preferred = lyrics.choice(trackId)?.let { lyrics.get(trackId, it) }
        val rows = lyricSources.distinct().mapNotNull { lyrics.get(trackId, it) }
        val row = preferred?.takeIf { !it.synced.isNullOrBlank() || !it.plain.isNullOrBlank() } ?: rows.firstOrNull { !it.synced.isNullOrBlank() } ?: rows.firstOrNull { !it.plain.isNullOrBlank() }
        return row?.synced?.takeIf(String::isNotBlank) to row?.plain?.takeIf(String::isNotBlank)
    }
}

class DownloadExports(private val scope: CoroutineScope, private val exporter: DownloadExporter, private val folderOf: (String) -> ExportFolder) {
    private val status = MutableStateFlow<DownloadExport>(DownloadExport.Idle)
    val state: StateFlow<DownloadExport> = status

    fun export(treeUri: String) {
        if (status.value is DownloadExport.Working) return
        status.value = DownloadExport.Working(0, 0)
        scope.launch { status.value = runSafe(DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE)) { exporter.export(folderOf(treeUri)) { done, total -> status.value = DownloadExport.Working(done, total) } } }
    }
}

class DocumentTreeFolder(private val resolver: ContentResolver, tree: Uri) : ExportFolder {
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val known = mutableMapOf<String, Uri>()

    override fun names(): Set<String> {
        resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) known[c.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(parent, c.getString(0))
        } ?: throw IOException("Folder cannot be listed")
        return known.keys
    }

    override fun write(name: String, content: (OutputStream) -> Unit) {
        val uri = known[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)?.also { known[name] = it } ?: throw IOException("Cannot create $name")
        resolver.openOutputStream(uri, "wt")?.use { raw -> raw.buffered().also(content).flush() } ?: throw IOException("Cannot write $name")
    }

    override fun remove(name: String) {
        val uri = known[name] ?: return
        if (!DocumentsContract.deleteDocument(resolver, uri)) throw IOException("Cannot remove $name")
        known.remove(name)
    }
}

private class ExportSkip(val reason: ExportSkipReason) : Exception()

class Backups(private val scope: CoroutineScope, private val backups: LibraryBackups, private val settings: SettingsRepository, private val resolver: ContentResolver) : BackupActions {
    private val status = MutableStateFlow<BackupStatus>(BackupStatus.Idle)
    val state: StateFlow<BackupStatus> = status

    override fun backUp(uri: String) = job(BackupFailure.UNWRITABLE) {
        val file = backups.export(SettingsCodec.encode(settings.settings.first()), BuildConfig.VERSION_NAME)
        withContext(Dispatchers.IO) { resolver.openOutputStream(Uri.parse(uri), "wt")?.use { it.write(file.text.toByteArray()) } ?: throw IOException("No stream for $uri") }
        file.summary.run { BackupStatus.BackedUp(likedSongs, playlists, plays) }
    }

    override fun restore(uri: String) = job(BackupFailure.UNREADABLE) {
        val parsed = Uri.parse(uri)
        val text = withContext(Dispatchers.IO) { resolver.openInputStream(parsed)?.use { readCappedBytes(it, MAX_BACKUP_BYTES, 64 * 1024)?.decodeToString() ?: "" } ?: throw IOException("No stream for $parsed") }
        val restored = try {
            backups.restore(text)
        } catch (e: BackupException) {
            return@job BackupStatus.Failed(
                when (e.problem) {
                    BackupProblem.NOT_A_BACKUP -> BackupFailure.NOT_A_BACKUP
                    BackupProblem.DAMAGED -> BackupFailure.DAMAGED
                    BackupProblem.NEWER_VERSION -> BackupFailure.NEWER_VERSION
                },
            )
        }
        try { settings.update { SettingsCodec.decode(restored.settings) } } catch (e: Exception) { if (e is CancellationException) throw e; return@job BackupStatus.LibraryRestoredSettingsFailed }
        restored.summary.run { BackupStatus.Restored(likedSongs, playlists, plays) }
    }

    private fun job(failure: BackupFailure, work: suspend () -> BackupStatus) {
        if (status.value == BackupStatus.Working) return
        status.value = BackupStatus.Working
        scope.launch { status.value = runSafe(BackupStatus.Failed(failure)) { work() } }
    }
}

class PlaylistImports(private val scope: CoroutineScope, private val importer: PlaylistImporter, private val readFile: suspend (uri: String) -> ImportSource.PlaylistFile) : ImportActions {
    private sealed interface Phase {
        data class Start(val problem: ImportProblem? = null) : Phase
        data object Reading : Phase
        data class Running(val id: Long, val problem: ImportProblem? = null) : Phase
        data class Finishing(val id: Long) : Phase
        data class Done(val result: ImportResult, val leftOut: Int) : Phase
    }

    private val phase = MutableStateFlow<Phase>(Phase.Start())
    private val link = MutableStateFlow("")
    private var work: Job? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<ImportState> = phase.flatMapLatest { p ->
        when (p) {
            is Phase.Start -> combine(link, importer.unfinished) { text, unfinished -> ImportState.Start(text, unfinished, p.problem) }
            Phase.Reading -> flowOf(ImportState.Reading)
            is Phase.Running -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, p.problem) }
            is Phase.Finishing -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, finishing = true) }
            is Phase.Done -> flowOf(ImportState.Done(p.result, p.leftOut))
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ImportState.Start())

    fun prefill(text: String) {
        if (phase.value is Phase.Reading || phase.value is Phase.Running || phase.value is Phase.Finishing) return
        link.value = text
        phase.value = Phase.Start()
    }

    override fun setLink(text: String) { link.value = text }

    override fun importLink() {
        val text = link.value
        val spotify = spotifyLinkFrom(text)
        val id = playlistIdFromLink(text)
        when {
            spotify != null -> start { importer.open(ImportSource.SpotifyList(spotify)) }
            id != null -> start { importer.open(ImportSource.CataloguePlaylist(id)) }
            isSpotifySongLink(text) -> phase.value = Phase.Start(ImportProblem.SPOTIFY_SONG_LINK)
            else -> phase.value = Phase.Start(ImportProblem.LINK_NOT_RECOGNISED)
        }
    }

    override fun importFile(uri: String) = start { importer.open(readFile(uri)) }
    override fun resume() { activeJobId()?.let { id -> start { id } } }
    override fun choose(position: Int, track: Track) = onJob { importer.choose(it, position, track) }
    override fun skip(position: Int) = onJob { importer.skip(it, position) }
    override fun close() { link.value = ""; phase.value = Phase.Start() }

    override fun cancel() {
        if (phase.value is Phase.Finishing) return
        val id = activeJobId()
        val running = work
        scope.launch { running?.cancelAndJoin(); id?.let { importer.discard(it) }; phase.value = Phase.Start() }
    }

    override fun finish() {
        val running = phase.value as? Phase.Running ?: return
        val job = (state.value as? ImportState.Running)?.job ?: return
        if (job.pending > 0 || job.matched == 0 || !phase.compareAndSet(running, Phase.Finishing(running.id))) return
        work = scope.launch { phase.value = done(running.id, job) }
    }

    private fun activeJobId() = (phase.value as? Phase.Running)?.id ?: (state.value as? ImportState.Start)?.unfinished?.id

    private fun start(open: suspend () -> Long) {
        work?.cancel()
        work = scope.launch {
            phase.value = Phase.Reading
            val id = try { open() } catch (e: ImportFailedException) { phase.value = Phase.Start(e.problem); return@launch } catch (e: IOException) { phase.value = Phase.Start(ImportProblem.OFFLINE); return@launch }
            phase.value = Phase.Running(id)
            try { importer.match(id) } catch (e: IOException) { phase.value = Phase.Running(id, ImportProblem.OFFLINE); return@launch }
            val job = importer.job(id).first() ?: return@launch
            if (job.review.isEmpty() && job.matched > 0) { phase.value = Phase.Finishing(id); phase.value = done(id, job) }
        }
    }

    private suspend fun done(id: Long, job: ImportJob) = Phase.Done(importer.finish(id), job.total - job.matched)
    private fun onJob(block: suspend (Long) -> Unit) { (phase.value as? Phase.Running)?.id?.let { id -> scope.launch { block(id) } } }
}

class YouTubeImportCatalogue(private val youtube: YouTubeMusicSource) : ImportCatalogue {
    override suspend fun playlist(id: String): Playlist = try {
        youtube.wholePlaylist(id, PlaylistImporter.MAX_SONGS) ?: throw ImportFailedException(ImportProblem.LINK_NOT_RECOGNISED)
    } catch (e: Exception) {
        when (e) { is CancellationException, is IOException, is ImportFailedException -> throw e; else -> throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE, e) }
    }

    override suspend fun song(link: String): Track? = videoIdFromLink(link)?.let { id -> runSafe(null) { youtube.search("https://music.youtube.com/watch?v=$id", SearchFilter.SONGS).tracks.firstOrNull() } }

    override suspend fun search(query: String): List<Track> = try {
        youtube.search(query, SearchFilter.SONGS).tracks
    } catch (e: Exception) {
        when (e) { is CancellationException, is IOException -> throw e; else -> throw IOException("YouTube Music search failed", e) }
    }
}

suspend fun readSpotifyList(reader: SpotifyEmbedReader, link: SpotifyLink): SourceSongList = try {
    reader.read(link)
} catch (e: SpotifyException) {
    throw ImportFailedException(if (e.reason == SpotifyException.Reason.NOT_FOUND) ImportProblem.PLAYLIST_UNAVAILABLE else ImportProblem.SPOTIFY_UNREADABLE, e)
}

suspend fun readPlaylistFile(resolver: ContentResolver, uri: Uri, fallbackName: String = "Imported playlist"): ImportSource.PlaylistFile = withContext(Dispatchers.IO) {
    try {
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        val bytes = resolver.openInputStream(uri)?.use { readCappedBytes(it, MAX_FILE_BYTES, 8 * 1024) ?: throw ImportFailedException(ImportProblem.FILE_TOO_LARGE) } ?: throw ImportFailedException(ImportProblem.FILE_UNREADABLE)
        ImportSource.PlaylistFile(name ?: uri.lastPathSegment ?: fallbackName, bytes.decodeToString())
    } catch (e: Exception) {
        when (e) { is IOException, is SecurityException -> throw ImportFailedException(ImportProblem.FILE_UNREADABLE, e); else -> throw e }
    }
}

class Scrobbling(private val context: Context, val accounts: ScrobbleAccounts, val outbox: ScrobbleOutbox, private val lastFmKeys: LastFmKeys?, private val inLibrary: suspend (Track) -> Boolean) {
    fun available(service: ScrobbleService) = service == ScrobbleService.LISTENBRAINZ || lastFmKeys != null

    suspend fun onPlayStarted(track: Track) {
        val setup = accounts.setup.first()
        if (setup.paused) return
        for (account in setup.accounts) if (!account.signInNeeded && (!account.libraryOnly || inLibrary(track))) client(account.service)?.nowPlaying(track)
    }

    suspend fun onListened(listen: Listen) {
        val setup = accounts.setup.first()
        val targets = scrobbleTargets(listen, setup.accounts, setup.paused, setup.accounts.any { it.libraryOnly } && inLibrary(listen.track))
        if (targets.isNotEmpty() && outbox.add(listen.toScrobble(), targets)) send(now = false)
    }

    fun send(now: Boolean) {
        val request = OneTimeWorkRequestBuilder<ScrobbleWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK, if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, request)
    }

    suspend fun sendWaiting(): Boolean {
        var tryLater = false
        for (account in accounts.setup.first().accounts.filterNot { it.signInNeeded }) {
            when (client(account.service)?.let { outbox.send(account.service, it) } ?: SendOutcome.SIGN_IN_AGAIN) {
                SendOutcome.SIGN_IN_AGAIN -> accounts.signInNeeded(account.service)
                SendOutcome.TRY_LATER -> tryLater = true
                SendOutcome.SENT, SendOutcome.REFUSED -> Unit
            }
        }
        return !tryLater
    }

    suspend fun connectListenBrainz(token: String) = connect(ScrobbleService.LISTENBRAINZ, checkListenBrainzToken(token.trim()))

    suspend fun startLastFmSignIn(): Pair<String, String>? {
        val auth = LastFmAuth(lastFmKeys ?: return null)
        val token = auth.requestToken() ?: return null
        return token to auth.browserUrl(token)
    }

    suspend fun finishLastFmSignIn(token: String): SignIn = connect(ScrobbleService.LASTFM, LastFmAuth(lastFmKeys ?: return SignIn.Refused).session(token))

    private suspend fun connect(service: ScrobbleService, result: SignIn): SignIn {
        if (result is SignIn.Done) { accounts.connect(service, result.userName, result.secret); send(now = true) }
        return result
    }

    suspend fun disconnect(service: ScrobbleService) { accounts.disconnect(service); outbox.forget(service) }

    private suspend fun client(service: ScrobbleService): ScrobbleClient? {
        val secret = accounts.secret(service) ?: return null
        return when (service) {
            ScrobbleService.LISTENBRAINZ -> ListenBrainzClient(secret)
            ScrobbleService.LASTFM -> lastFmKeys?.let { LastFmClient(it, secret) }
        }
    }

    private companion object {
        const val WORK = "scrobble"
        const val BACKOFF_SECONDS = 30L
    }
}

class ScrobbleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        if ((applicationContext as SitaraApplication).scrobbling.sendWaiting()) Result.success() else Result.retry()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        Log.w("Sitara", "Scrobble send failed", e)
        Result.retry()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class ScrobblingSettings(private val scope: CoroutineScope, private val scrobbling: Scrobbling, private val openUrl: (String) -> Unit) : ScrobblingActions {
    private val steps = MutableStateFlow(mapOf<ScrobbleService, SignInStep>())
    private var lastFmToken: String? = null

    val state: StateFlow<ScrobblingState> = scrobbling.accounts.setup.flatMapLatest { setup ->
        val perService = ScrobbleService.entries.map { service ->
            combine(scrobbling.outbox.pendingCount(service), scrobbling.outbox.lastSentAt(service), steps) { pending, lastSent, step ->
                ScrobbleServiceState(service, setup.accounts.firstOrNull { it.service == service }, pending, lastSent, scrobbling.available(service), step[service] ?: SignInStep.Idle)
            }
        }
        combine(perService) { ScrobblingState(setup.paused, it.toList()) }
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ScrobblingState())

    override fun connectListenBrainz(token: String) = signIn(ScrobbleService.LISTENBRAINZ) { scrobbling.connectListenBrainz(token) }

    override fun signInToLastFm() {
        step(ScrobbleService.LASTFM, SignInStep.Checking)
        scope.launch {
            val (token, url) = scrobbling.startLastFmSignIn() ?: return@launch step(ScrobbleService.LASTFM, SignInStep.Failed(SignInProblem.OFFLINE))
            lastFmToken = token
            step(ScrobbleService.LASTFM, SignInStep.InBrowser)
            openUrl(url)
        }
    }

    override fun finishLastFmSignIn() {
        val token = lastFmToken ?: return
        signIn(ScrobbleService.LASTFM) { scrobbling.finishLastFmSignIn(token).also { if (it !is SignIn.Waiting) lastFmToken = null } }
    }

    override fun cancelSignIn(service: ScrobbleService) { if (service == ScrobbleService.LASTFM) lastFmToken = null; step(service, SignInStep.Idle) }
    override fun sendNow() = scrobbling.send(now = true)
    override fun disconnect(service: ScrobbleService) { scope.launch { scrobbling.disconnect(service) } }
    override fun setLibraryOnly(service: ScrobbleService, libraryOnly: Boolean) { scope.launch { scrobbling.accounts.setLibraryOnly(service, libraryOnly) } }
    override fun setPaused(paused: Boolean) { scope.launch { scrobbling.accounts.setPaused(paused) } }

    private fun signIn(service: ScrobbleService, attempt: suspend () -> SignIn) {
        step(service, SignInStep.Checking)
        scope.launch {
            val next = when (attempt()) { is SignIn.Done -> SignInStep.Idle; SignIn.Refused -> SignInStep.Failed(SignInProblem.REFUSED); SignIn.Unreachable -> SignInStep.Failed(SignInProblem.OFFLINE); SignIn.Waiting -> SignInStep.InBrowser }
            step(service, next)
        }
    }

    private fun step(service: ScrobbleService, step: SignInStep) = steps.update { it + (service to step) }
}
