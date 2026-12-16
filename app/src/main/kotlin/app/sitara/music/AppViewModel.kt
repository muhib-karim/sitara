package app.sitara.music

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.sitara.music.core.data.local.folderName
import app.sitara.music.core.data.local.hasMusicPermission
import app.sitara.music.core.data.local.keepFolder
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.toDownload
import app.sitara.music.core.player.AudioSignalPathBuilder
import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectQueueItem
import app.sitara.music.core.player.ConnectState
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.QueueState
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
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.TranslationException
import app.sitara.music.source.lyrics.TranslationProblem
import app.sitara.music.source.spotify.spotifyEmbedReader
import java.time.ZoneId
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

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
    private val sponsorSegments: StateFlow<List<SponsorSegment>> = combine(
        player.state.map { it.queue.current?.takeIf { !it.isLocal }?.id }.distinctUntilChanged(),
        settings.map { it.sponsorBlockEnabled }.distinctUntilChanged(),
    ) { id, enabled -> id to enabled }.flatMapLatest { (id, enabled) ->
        if (!enabled || id == null) flowOf(emptyList()) else flow { emit(runSafe(emptyList()) { app.sponsorBlock.segments(id) }) }
    }.uiState(emptyList(), SharingStarted.Eagerly)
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
        val snap = player.state.value
        val cur = snap.queue.current ?: return
        val up = snap.queue.upNext.takeIf { it.size >= 3 } ?: return
        viewModelScope.launch {
            val tempo: suspend (Track) -> TrackTempo = { t ->
                TrackTempo(t, runCatching { app.songBeats.get(t.id) }.getOrNull()?.let { it.outro?.grid?.bpm ?: it.intro?.grid?.bpm }?.toFloat())
            }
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
