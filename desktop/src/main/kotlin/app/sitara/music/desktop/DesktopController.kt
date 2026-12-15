package app.sitara.music.desktop

import app.sitara.music.core.common.FuzzySearch
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.computeSonicDna
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.FallbackStreamResolver
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.SearchSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCache
import app.sitara.music.source.lyrics.LyricsChoices
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsSources
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.kugouLyrics
import app.sitara.music.source.lyrics.lrclibLyrics
import app.sitara.music.source.youtube.YouTubeMusicSource
import app.sitara.music.source.youtube.installNewPipe
import app.sitara.music.source.youtube.lyricsProvider
import app.sitara.music.source.youtube.youTubeStreamResolver
import java.io.IOException
import java.nio.file.Path
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class DesktopDestination { HOME, SEARCH, LIBRARY, PLAYLISTS, EQUALIZER, SETTINGS }
enum class RightPanelTab { LYRICS, QUEUE, VISUALIZER }
enum class LibrarySection { LIKED, ALBUMS, ARTISTS, PLAYLISTS, STATS }
enum class ResolverStatus(val label: String) { CONNECTING("Connecting…"), LIVE_YOUTUBE("YouTube Music Live"), OFFLINE_DEMO("Offline Studio Catalog") }
data class DesktopQueueEntry(val uid: Long, val track: Track, val fromRadio: Boolean = false)

/** Immutable play queue with shuffle-order preservation, repeat modes, and dedupe. */
data class DesktopQueue(
    val entries: List<DesktopQueueEntry> = emptyList(), val currentIndex: Int = -1,
    val repeatMode: RepeatMode = RepeatMode.OFF, val shuffled: Boolean = false,
    val originalOrder: List<DesktopQueueEntry> = emptyList(), val nextUid: Long = 1L,
) {
    val currentEntry: DesktopQueueEntry? get() = entries.getOrNull(currentIndex)
    val currentTrack: Track? get() = currentEntry?.track
    val tracks: List<Track> get() = entries.map { it.track }
    val upNextEntries: List<DesktopQueueEntry> get() = if (currentIndex < 0) entries else entries.drop(currentIndex + 1)

    fun setTracks(tracks: List<Track>, startIndex: Int = 0): DesktopQueue {
        if (tracks.isEmpty()) return copy(entries = emptyList(), currentIndex = -1, shuffled = false, originalOrder = emptyList())
        val created = tracks.mapIndexed { i, t -> DesktopQueueEntry(nextUid + i, t) }
        return copy(entries = created, currentIndex = startIndex.coerceIn(0, created.lastIndex), shuffled = false, originalOrder = emptyList(), nextUid = nextUid + created.size)
    }

    fun addLast(track: Track, fromRadio: Boolean = false): DesktopQueue {
        val e = DesktopQueueEntry(nextUid, track, fromRadio)
        fun List<DesktopQueueEntry>.insertTail(after: Int) = toMutableList().apply {
            val tail = if (after < 0) 0 else drop(after + 1).takeLastWhile { it.fromRadio }.size
            add(if (fromRadio) size else size - tail, e)
        }
        return copy(entries = entries.insertTail(currentIndex), currentIndex = currentIndex.coerceAtLeast(0), originalOrder = if (shuffled) originalOrder.insertTail(-1) else originalOrder, nextUid = nextUid + 1)
    }

    fun addNext(track: Track): DesktopQueue {
        if (currentIndex < 0) return addLast(track)
        val e = DesktopQueueEntry(nextUid, track)
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(originalOrder.indexOfFirst { it.uid == currentEntry?.uid }.let { if (it < 0) size else it + 1 }, e) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, e) }, originalOrder = orig, nextUid = nextUid + 1)
    }

    fun toggleShuffle(random: Random = Random.Default): DesktopQueue {
        val now = currentEntry ?: return this
        if (shuffled) {
            val restored = originalOrder.ifEmpty { entries }
            return copy(entries = restored, currentIndex = restored.indexOfFirst { it.uid == now.uid }.coerceAtLeast(0), shuffled = false, originalOrder = emptyList())
        }
        val (radio, own) = entries.filterIndexed { i, _ -> i != currentIndex }.partition { it.fromRadio }
        return copy(entries = listOf(now) + own.shuffled(random) + radio.shuffled(random), currentIndex = 0, shuffled = true, originalOrder = entries)
    }

    fun shuffleUpNext(random: Random = Random.Default): DesktopQueue {
        if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) return this
        val (radio, own) = entries.drop(currentIndex + 1).partition { it.fromRadio }
        return copy(entries = entries.take(currentIndex + 1) + own.shuffled(random) + radio.shuffled(random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    }

    fun dedupeUpNext(): Pair<DesktopQueue, Int> {
        if (currentIndex < 0) return this to 0
        val seen = HashSet<String>().apply { currentTrack?.id?.let(::add) }
        val kept = ArrayList<DesktopQueueEntry>(entries.size); val removed = HashSet<Long>()
        entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else removed += e.uid }
        return if (removed.isEmpty()) this to 0 else copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in removed }) to removed.size
    }

    fun move(from: Int, to: Int): DesktopQueue {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val list = entries.toMutableList().apply { add(to, removeAt(from)) }
        val idx = when { currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1; from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex }
        return copy(entries = list, currentIndex = idx)
    }

    fun removeAt(index: Int): DesktopQueue {
        if (index !in entries.indices) return this
        val removed = entries[index]; val list = entries.toMutableList().apply { removeAt(index) }
        val idx = when { list.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(list.lastIndex); else -> currentIndex }
        return copy(entries = list, currentIndex = idx, originalOrder = originalOrder.filterNot { it.uid == removed.uid })
    }

    fun next(automatic: Boolean): Pair<DesktopQueue, Boolean> = when {
        entries.isEmpty() -> this to false; automatic && repeatMode == RepeatMode.ONE -> this to true
        currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1) to true
        repeatMode == RepeatMode.ALL -> copy(currentIndex = 0) to true; else -> this to false
    }

    fun previous(): DesktopQueue = when {
        entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1)
        repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex); else -> copy(currentIndex = 0)
    }

    fun jumpTo(index: Int): DesktopQueue = if (index in entries.indices) copy(currentIndex = index) else this

    fun toSavedQueue(positionMs: Long): SavedQueue? {
        if (entries.isEmpty() || currentIndex < 0) return null
        val unshuffled = if (shuffled && originalOrder.size == entries.size) {
            val byUid = entries.withIndex().associate { (i, e) -> e.uid to i }
            originalOrder.mapNotNull { byUid[it.uid] }.takeIf { it.size == entries.size }
        } else {
            null
        }
        return SavedQueue(tracks, currentIndex, positionMs, repeatMode, unshuffled)
    }
}

data class DesktopCollectionView(val title: String, val subtitle: String, val artwork: Artwork, val tracks: List<Track>)
enum class CommandCategory(val label: String) { ACTION("Action"), TRACK("Song"), ALBUM("Album"), ARTIST("Artist"), PLAYLIST("Playlist") }
data class CommandPaletteEntry(val id: String, val title: String, val subtitle: String, val category: CommandCategory, val shortcutHint: String? = null, val action: CommandAction)

sealed interface CommandAction {
    data class PlayTrack(val track: Track) : CommandAction
    data class OpenAlbum(val album: Album) : CommandAction
    data class SearchArtist(val artist: Artist) : CommandAction
    data class OpenPlaylist(val playlistId: Long) : CommandAction
    data class OpenCuratedPlaylist(val playlist: Playlist) : CommandAction
    data class Navigate(val destination: DesktopDestination) : CommandAction
    data class ApplyPalette(val palette: Palette) : CommandAction
    data class SetDarkMode(val mode: DarkMode) : CommandAction
    data class SetLanguage(val language: DesktopLanguage) : CommandAction
    data class StartSleepTimer(val minutes: Int) : CommandAction
    data object TogglePureBlack : CommandAction
    data object ToggleCinemaStage : CommandAction
    data object ToggleTransliteration : CommandAction
    data object ToggleShuffle : CommandAction
    data object DedupeQueue : CommandAction
    data object SaveQueueAsPlaylist : CommandAction
    data object ToggleRightPanel : CommandAction
    data object TogglePureBypass : CommandAction
    data object OpenSignalPath : CommandAction
    data object OpenPosterStudio : CommandAction
}

data class DesktopMixTransition(
    val outgoingTitle: String, val incomingTitle: String, val blend: AutomixBlend,
    val progress: Float, val outgoingGain: Float, val incomingGain: Float, val remainingMs: Long,
)

private val EMPTY_STATS = ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })

data class DesktopUiState(
    val destination: DesktopDestination = DesktopDestination.HOME, val librarySection: LibrarySection = LibrarySection.LIKED,
    val rightPanelTab: RightPanelTab = RightPanelTab.LYRICS, val isRightPanelOpen: Boolean = true,
    val isCinemaStageOpen: Boolean = false, val isSignalPathOpen: Boolean = false, val isPosterStudioOpen: Boolean = false,
    val isCommandPaletteOpen: Boolean = false, val commandQuery: String = "", val commandResults: List<CommandPaletteEntry> = emptyList(),
    val resolverStatus: ResolverStatus = ResolverStatus.CONNECTING, val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val streamFormat: StreamFormat? = null,
    val signalPath: AudioSignalPath = DesktopSignalPathBuilder.build(null, AudioBackendKind.SIMULATION, SitaraSettings(darkMode = DarkMode.DARK), PlaybackTuning()),
    val mixTransition: DesktopMixTransition? = null,
    val homePage: HomePage = HomePage(emptyList(), emptyList(), null), val moodSections: List<MoodSection> = emptyList(),
    val selectedMoodChip: MoodChip? = null, val homeLoading: Boolean = true,
    val catalogTracks: List<Track> = emptyList(), val catalogAlbums: List<Album> = emptyList(),
    val catalogArtists: List<Artist> = emptyList(), val catalogPlaylists: List<Playlist> = emptyList(),
    val openCollection: DesktopCollectionView? = null,
    val searchQuery: String = "", val searchFilter: SearchFilter = SearchFilter.SONGS, val searchLoading: Boolean = false,
    val localSearchResults: SearchResults = SearchResults.empty(), val remoteSearchResults: SearchResults = SearchResults.empty(),
    val recentSearches: List<String> = emptyList(), val queue: DesktopQueue = DesktopQueue(),
    val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Float = 0.85f, val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(),
    val lyrics: Lyrics = Lyrics.Empty, val lyricsMatches: List<LyricsMatch> = emptyList(), val lyricsLoading: Boolean = false,
    val transliterationEnabled: Boolean = true, val transliteratedLines: Map<Int, String> = emptyMap(),
    val likedTracks: List<Track> = emptyList(), val savedAlbums: List<Album> = emptyList(), val savedArtists: List<Artist> = emptyList(),
    val userPlaylists: List<UserPlaylist> = emptyList(), val selectedPlaylistId: Long? = null,
    val playHistory: List<Listen> = emptyList(), val statsRange: StatsRange = StatsRange.ALL_TIME,
    val listeningStats: ListeningStats = EMPTY_STATS, val sonicDna: SonicDna = computeSonicDna(EMPTY_STATS),
    val sleepTimerRemainingSeconds: Int? = null, val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK),
    val language: DesktopLanguage = DesktopLanguage.ENGLISH, val statusBanner: String? = null,
) {
    val currentTrack: Track? get() = queue.currentTrack
    val activePalette: Palette? get() = Palette.of(settings.accent, settings.surfaceTone)
    val likedTrackIds: Set<String> by lazy { likedTracks.mapTo(LinkedHashSet()) { it.id } }
}

/** Reactive controller orchestrating playback, queue, live YouTube Music + offline fallback, lyrics, EQ, search, and persistence. */
class DesktopController(
    private val scope: CoroutineScope, private val store: DesktopStore = DesktopStore(),
    val audioBackend: DesktopAudioBackend = DesktopAudioBridge.create(scope),
    private val homeFeedSource: HomeFeedSource? = null, private val searchSource: SearchSource? = null,
    private val moodsSource: MoodsSource? = null, private val browseSource: BrowseSource? = null,
    private val radioSource: RadioSource? = null, private val streamResolver: StreamResolver? = null,
    lyricsProviders: List<LyricsProvider>? = null, private val fallbackSource: FakeMusicSource = FakeMusicSource(),
    private val clock: () -> Long = System::currentTimeMillis, private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    private val lyricsChoicesMap = ConcurrentHashMap<String, String>()
    private val lyricsSources = LyricsSources(
        lyricsProviders ?: listOf(fallbackSource),
        object : LyricsChoices {
            override suspend fun get(trackId: String) = lyricsChoicesMap[trackId]
            override suspend fun put(trackId: String, providerId: String) { lyricsChoicesMap[trackId] = providerId }
        },
    )
    private val _state = MutableStateFlow(DesktopUiState(backendKind = audioBackend.kind))
    val state: StateFlow<DesktopUiState> = _state.asStateFlow()
    val spectrum: StateFlow<FloatArray> get() = audioBackend.spectrum

    private var likedAtMs: MutableMap<String, Long> = LinkedHashMap()
    private var nextPlaylistId: Long = 1L
    private val jobs = ConcurrentHashMap<String, Job>()
    private var currentTrackPlayStartMs: Long = 0L
    private var crossfadeHandoverTrackId: String? = null

    init { applyAppData(store.load(), restoreQueue = true); observeAudioBackend(); bootstrapCatalog() }

    private fun launchSingle(key: String, block: suspend CoroutineScope.() -> Unit) { jobs.remove(key)?.cancel(); jobs[key] = scope.launch(block = block) }
    private fun cancelJob(key: String) { jobs.remove(key)?.cancel() }
    private fun isJobActive(key: String): Boolean = jobs[key]?.isActive == true

    private fun DesktopUiState.withSignalPath(
        format: StreamFormat? = streamFormat, backend: AudioBackendKind = backendKind,
        cfg: SitaraSettings = settings, tune: PlaybackTuning = tuning, blending: Boolean = mixTransition != null,
    ): AudioSignalPath = DesktopSignalPathBuilder.build(format, backend, cfg, tune, blending)

    private fun DesktopUiState.withStats(history: List<Listen> = playHistory, range: StatsRange = statsRange, eq: EqualiserSettings = settings.equaliser): DesktopUiState =
        computeStats(history, range).let { stats -> copy(playHistory = history, statsRange = range, listeningStats = stats, sonicDna = computeSonicDna(stats, eq)) }

    private fun applyAppData(d: DesktopAppData, restoreQueue: Boolean) {
        likedAtMs = d.likedAtMs.toMutableMap()
        nextPlaylistId = (d.playlists.maxOfOrNull { it.id } ?: 0L) + 1L
        if (restoreQueue) audioBackend.setVolume(d.volume)
        audioBackend.setEqualiser(d.settings.equaliser); audioBackend.setPureBypass(d.settings.pureBypass)
        val restoredQueue = if (restoreQueue) {
            d.savedQueue?.let { saved ->
                val base = DesktopQueue(repeatMode = saved.repeatMode).setTracks(saved.tracks, saved.currentIndex)
                val order = saved.unshuffledOrder
                if (order != null && order.size == base.entries.size && order.all { it in base.entries.indices }) base.copy(shuffled = true, originalOrder = order.map { base.entries[it] }) else base
            } ?: DesktopQueue()
        } else {
            null
        }
        _state.update { cur ->
            val q = restoredQueue ?: cur.queue
            cur.withStats(d.playHistory, if (restoreQueue) StatsRange.ALL_TIME else cur.statsRange, d.settings.equaliser).copy(
                likedTracks = d.likedTracks, savedAlbums = d.savedAlbums, savedArtists = d.savedArtists,
                userPlaylists = d.playlists, selectedPlaylistId = d.playlists.firstOrNull()?.id, recentSearches = d.recentSearches,
                settings = d.settings, signalPath = cur.withSignalPath(backend = audioBackend.kind, cfg = d.settings, blending = if (restoreQueue) false else cur.mixTransition != null),
                transliterationEnabled = d.transliterationEnabled, language = DesktopLanguage.fromCode(d.languageCode),
                volume = if (restoreQueue) d.volume else cur.volume, queue = q,
                positionMs = if (restoreQueue) d.savedQueue?.positionMs ?: 0L else cur.positionMs,
                durationMs = if (restoreQueue) q.currentTrack?.durationMs ?: 0L else cur.durationMs,
                searchFilter = if (restoreQueue) d.settings.searchFilter else cur.searchFilter,
            )
        }
        if (restoreQueue) restoredQueue?.currentTrack?.let(::loadLyricsForTrack)
    }

    private fun observeAudioBackend() {
        scope.launch {
            audioBackend.telemetry.collect { t ->
                _state.update { cur ->
                    cur.copy(
                        isPlaying = t.isPlaying, positionMs = t.positionMs, durationMs = if (t.durationMs > 0L) t.durationMs else cur.durationMs,
                        volume = t.volume, muted = t.muted, tuning = t.tuning, backendKind = t.backendKind,
                        signalPath = cur.withSignalPath(backend = t.backendKind, tune = t.tuning),
                    )
                }
                evaluateAutoMixBlend(t)
            }
        }
        scope.launch { audioBackend.onTrackEnded.collect { onTrackCompleted() } }
    }

    private fun evaluateAutoMixBlend(t: AudioPlaybackTelemetry) {
        val cur = _state.value; val track = cur.currentTrack ?: return
        val windowMs = DesktopAutoMixMath.effectiveWindowMs(cur.settings.automix, cur.settings.crossfadeSeconds)
        if (!t.isPlaying || cur.settings.pureBypass || windowMs <= 0L) {
            if (cur.mixTransition != null && !isJobActive("crossfade")) clearMixOverlay()
            return
        }
        if (t.durationMs <= windowMs + 2_000L) return
        val nextTrack = peekNextAutoTrack(cur.queue) ?: return
        val remaining = t.durationMs - t.positionMs
        if (remaining in 1L..windowMs) {
            val progress = (1f - remaining.toFloat() / windowMs).coerceIn(0f, 1f)
            val (outGain, inGain) = DesktopAutoMixMath.equalPowerGains(progress)
            if (!isJobActive("crossfade")) audioBackend.setCrossfadeGain(outGain)
            val blend = DesktopAutoMixMath.planBlend(track.id.hashCode(), nextTrack.id.hashCode(), windowMs)
            updateMixTransition(DesktopMixTransition(track.title, nextTrack.title, blend, progress, outGain, inGain, remaining))
            if (remaining <= CROSSFADE_HANDOVER_MS && crossfadeHandoverTrackId != track.id) {
                crossfadeHandoverTrackId = track.id
                beginIncomingCrossfadeRamp(track, nextTrack, blend, (windowMs / 2L).coerceIn(1_200L, 4_000L))
            }
        } else if (remaining > windowMs && cur.mixTransition != null && !isJobActive("crossfade")) {
            clearMixOverlay()
        }
    }

    private fun beginIncomingCrossfadeRamp(outgoing: Track, incoming: Track, blend: AutomixBlend, rampMs: Long) {
        recordCurrentTrackListenIfMeaningful(completed = true)
        val (updated, shouldPlay) = _state.value.queue.next(automatic = true)
        if (!shouldPlay) return
        _state.update { it.copy(queue = updated) }
        val next = updated.currentTrack ?: incoming
        startTrackPlayback(next, 0L, preserveCrossfade = true)
        launchSingle("crossfade") {
            val steps = 16; val stepDelay = (rampMs / steps).coerceAtLeast(30L)
            for (i in 1..steps) {
                val p = 0.5f + 0.5f * (i.toFloat() / steps)
                val (outG, inG) = DesktopAutoMixMath.equalPowerGains(p)
                audioBackend.setCrossfadeGain(inG)
                updateMixTransition(DesktopMixTransition(outgoing.title, next.title, blend, p, outG, inG, ((steps - i) * stepDelay).coerceAtLeast(0L)))
                delay(stepDelay)
            }
            clearMixOverlay()
        }
        persistState()
    }

    private fun peekNextAutoTrack(q: DesktopQueue): Track? = when {
        q.entries.isEmpty() || q.repeatMode == RepeatMode.ONE -> null
        q.currentIndex in 0 until q.entries.lastIndex -> q.entries[q.currentIndex + 1].track
        q.repeatMode == RepeatMode.ALL && q.entries.size > 1 -> q.entries.first().track
        else -> null
    }

    private fun updateMixTransition(transition: DesktopMixTransition?) = _state.update { it.copy(mixTransition = transition, signalPath = it.withSignalPath(blending = transition != null)) }
    private fun clearMixOverlay() { audioBackend.setCrossfadeGain(1f); if (_state.value.mixTransition != null) updateMixTransition(null) }
    private fun cancelActiveCrossfade() { cancelJob("crossfade"); crossfadeHandoverTrackId = null; clearMixOverlay() }

    private fun bootstrapCatalog() {
        scope.launch {
            val lib = fallbackSource.library(); val fbHome = fallbackSource.home(); val fbMoods = fallbackSource.moods()
            _state.update { cur ->
                val initQ = if (cur.queue.entries.isEmpty() && lib.likedTracks.isNotEmpty()) cur.queue.setTracks(SampleCatalog.tracks, 0) else cur.queue
                cur.copy(
                    homePage = fbHome, moodSections = fbMoods, homeLoading = homeFeedSource != null,
                    catalogTracks = SampleCatalog.tracks, catalogAlbums = lib.albums, catalogArtists = lib.artists, catalogPlaylists = lib.playlists,
                    likedTracks = cur.likedTracks.ifEmpty { lib.likedTracks }, savedAlbums = cur.savedAlbums.ifEmpty { lib.albums.take(3) }, savedArtists = cur.savedArtists.ifEmpty { lib.artists.take(3) },
                    queue = initQ, durationMs = if (cur.durationMs == 0L) initQ.currentTrack?.durationMs ?: 0L else cur.durationMs,
                    resolverStatus = if (homeFeedSource != null) ResolverStatus.CONNECTING else ResolverStatus.OFFLINE_DEMO,
                )
            }
            _state.value.currentTrack?.takeIf { _state.value.lyrics.lines.isEmpty() }?.let(::loadLyricsForTrack)
            refreshCommandPaletteResults(_state.value.commandQuery)
            if (homeFeedSource == null) return@launch
            try {
                val liveHome = homeFeedSource.home(); val liveMoods = runCatching { moodsSource?.moods().orEmpty() }.getOrDefault(fbMoods)
                val items = liveHome.shelves.flatMap(HomeShelf::items)
                _state.update { cur ->
                    cur.mergeCatalog(
                        items.mapNotNull { (it as? HomeItem.Song)?.track }, items.mapNotNull { (it as? HomeItem.AlbumCard)?.album },
                        items.mapNotNull { (it as? HomeItem.ArtistCard)?.artist }, items.mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist },
                    ).copy(homePage = liveHome, moodSections = liveMoods.ifEmpty { cur.moodSections }, homeLoading = false, resolverStatus = ResolverStatus.LIVE_YOUTUBE)
                }
                refreshCommandPaletteResults(_state.value.commandQuery)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(homeLoading = false, resolverStatus = ResolverStatus.OFFLINE_DEMO) }
            }
        }
    }

    fun selectMoodChip(chip: MoodChip?) {
        val target = if (_state.value.selectedMoodChip?.params == chip?.params) null else chip
        _state.update { it.copy(selectedMoodChip = target, homeLoading = true) }
        scope.launch {
            val page = safeOrFallback({ homeFeedSource?.home(target) }) { fallbackSource.home(target) }
            _state.update { it.mergeCatalog(tracks = page.shelves.flatMap(HomeShelf::items).mapNotNull { item -> (item as? HomeItem.Song)?.track }).copy(homePage = page, homeLoading = false) }
        }
    }

    // --- Navigation, Overlays & Collections ---

    fun navigate(destination: DesktopDestination) = _state.update { it.copy(destination = destination, openCollection = null) }
    fun selectLibrarySection(section: LibrarySection) = _state.update { it.copy(librarySection = section, openCollection = null) }
    fun selectRightPanelTab(tab: RightPanelTab) = _state.update { it.copy(rightPanelTab = tab, isRightPanelOpen = true) }
    fun toggleRightPanel() = _state.update { it.copy(isRightPanelOpen = !it.isRightPanelOpen) }
    fun setCinemaStageOpen(open: Boolean) = _state.update { it.copy(isCinemaStageOpen = open) }
    fun toggleCinemaStage() = _state.update { it.copy(isCinemaStageOpen = !it.isCinemaStageOpen) }
    fun openSignalPath() = _state.update { it.copy(isSignalPathOpen = true, isPosterStudioOpen = false) }
    fun closeSignalPath() = _state.update { it.copy(isSignalPathOpen = false) }
    fun toggleSignalPath() = _state.update { it.copy(isSignalPathOpen = !it.isSignalPathOpen, isPosterStudioOpen = false) }
    fun openPosterStudio() = _state.update { it.copy(isPosterStudioOpen = true, isSignalPathOpen = false) }
    fun closePosterStudio() = _state.update { it.copy(isPosterStudioOpen = false) }
    fun togglePosterStudio() = _state.update { it.copy(isPosterStudioOpen = !it.isPosterStudioOpen, isSignalPathOpen = false) }
    fun closeCollection() = _state.update { it.copy(openCollection = null) }
    fun selectUserPlaylist(playlistId: Long) = _state.update { it.copy(destination = DesktopDestination.PLAYLISTS, selectedPlaylistId = playlistId, openCollection = null) }
    fun setDemoStreamFormat(format: StreamFormat?) = _state.update { it.copy(streamFormat = format, signalPath = it.withSignalPath(format = format)) }
    fun setDemoLyrics(lyrics: Lyrics) = applyLyrics(lyrics)
    fun setDemoMixTransition(transition: DesktopMixTransition?) = updateMixTransition(transition)
    fun notifyBanner(message: String) = showBanner(message)
    fun togglePureBypass() = setPureBypass(!_state.value.settings.pureBypass)
    fun setPureBypass(enabled: Boolean) {
        updateSettings { it.copy(pureBypass = enabled) }; audioBackend.setPureBypass(enabled)
        if (enabled) { cancelActiveCrossfade(); showBanner("Pure Bypass ON · Direct Signal Path") } else showBanner("Studio DSP Chain Restored")
    }

    fun openAlbum(album: Album) = openCollectionAsync(album, album.tracks.isNotEmpty(), { runCatching { browseSource?.album(album.id) }.getOrNull() ?: fallbackSource.album(album.id) ?: album }) {
        DesktopCollectionView(it.title, listOfNotNull(it.artist, it.year?.toString()).joinToString(" · "), it.artwork, it.tracks)
    }
    fun openCuratedPlaylist(playlist: Playlist) = openCollectionAsync(playlist, playlist.tracks.isNotEmpty(), { runCatching { browseSource?.playlist(playlist.id) }.getOrNull() ?: fallbackSource.playlist(playlist.id) ?: playlist }) {
        DesktopCollectionView(it.title, it.description.ifBlank { it.curator.ifBlank { "Playlist" } }, it.artwork, it.tracks)
    }
    private fun <T> openCollectionAsync(initial: T, hasTracks: Boolean, fetch: suspend () -> T, toView: (T) -> DesktopCollectionView) {
        if (hasTracks) { _state.update { it.copy(openCollection = toView(initial)) }; return }
        scope.launch { val view = toView(fetch()); _state.update { it.mergeCatalog(tracks = view.tracks).copy(openCollection = view) } }
    }

    // --- Playback & Queue ---

    fun playTrack(track: Track) = _state.value.queue.entries.indexOfFirst { it.track.id == track.id }.let { idx ->
        if (idx >= 0) jumpToQueueIndex(idx) else playTracks(listOf(track) + _state.value.catalogTracks.filter { it.id != track.id }.take(12), 0)
    }
    fun playTracks(tracks: List<Track>, startIndex: Int = 0) { if (tracks.isNotEmpty()) transitionQueue(_state.value.queue.setTracks(tracks, startIndex), mergeTracks = tracks) }
    fun togglePlayPause() = if (_state.value.isPlaying) pause() else resume()
    fun pause() { cancelActiveCrossfade(); audioBackend.pause(); persistState() }
    fun resume() {
        val s = _state.value; val track = s.currentTrack ?: s.catalogTracks.firstOrNull()?.also(::playTrack) ?: return
        if (audioBackend.telemetry.value.activeStreamUrl != null) audioBackend.resume() else startTrackPlayback(track, s.positionMs)
    }
    fun next() = _state.value.queue.next(automatic = false).let { (updated, moved) -> transitionQueue(updated, shouldPlay = moved, pauseWhenStopped = !moved) }
    fun previous(forcePrevious: Boolean = false) = with(_state.value) {
        if (!forcePrevious && positionMs > RESTART_THRESHOLD_MS) seekTo(0L) else transitionQueue(queue.previous())
    }
    fun seekTo(positionMs: Long) {
        cancelActiveCrossfade()
        val target = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L))
        audioBackend.seekTo(target); _state.update { it.copy(positionMs = target) }
    }
    fun seekBy(deltaMs: Long) = seekTo(_state.value.positionMs + deltaMs)
    fun jumpToQueueIndex(index: Int) { _state.value.queue.takeIf { index in it.entries.indices }?.let { transitionQueue(it.jumpTo(index)) } }
    fun toggleShuffle(random: Random = Random.Default) = mutateQueue { it.toggleShuffle(random) }
    fun shuffleUpNext(random: Random = Random.Default) { mutateQueue { it.shuffleUpNext(random) }; showBanner("Shuffled Up Next") }
    fun setRepeatMode(mode: RepeatMode) = mutateQueue { it.copy(repeatMode = mode) }
    fun cycleRepeatMode() = setRepeatMode(when (_state.value.queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF })
    fun playNext(track: Track) { mutateQueue { it.addNext(track) }; showBanner("Playing next: ${track.title}") }
    fun addToQueue(track: Track) { mutateQueue { it.addLast(track) }; showBanner("Added to queue: ${track.title}") }
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = mutateQueue { it.move(fromIndex, toIndex) }

    fun removeFromQueue(index: Int) {
        val before = _state.value.queue; val updated = before.removeAt(index)
        _state.update { it.copy(queue = updated) }
        if (index == before.currentIndex) updated.currentTrack?.let { startTrackPlayback(it, 0L) } ?: audioBackend.stop()
        persistState()
    }

    fun dedupeQueue(): Int {
        val (updated, removed) = _state.value.queue.dedupeUpNext()
        _state.update { it.copy(queue = updated) }
        if (removed > 0) { showBanner("Removed $removed duplicate track${if (removed == 1) "" else "s"}"); persistState() } else showBanner("Queue has no duplicates")
        return removed
    }

    fun saveQueueAsPlaylist(name: String): UserPlaylist? {
        val tracks = _state.value.queue.tracks.ifEmpty { return null }
        val trimmed = name.trim().ifBlank { "Queue Mix ${clock() % 1000}" }
        return createPlaylist(trimmed, tracks).also { showBanner("Saved ${tracks.size} songs to \"$trimmed\"") }
    }

    fun startRadio(seed: Track) {
        scope.launch {
            val exclude = _state.value.queue.tracks.mapTo(HashSet()) { it.id }
            val radio = safeOrFallback({ radioSource?.radio(seed, exclude) }) { fallbackSource.radio(seed, exclude) }
                .orEmpty().ifEmpty { _state.value.catalogTracks.filter { it.id != seed.id && it.id !in exclude }.take(10) }
            if (radio.isEmpty()) return@launch
            _state.update { cur ->
                val base = if (cur.queue.currentTrack?.id == seed.id) cur.queue else cur.queue.setTracks(listOf(seed), 0)
                cur.copy(queue = radio.fold(base) { q, t -> q.addLast(t, fromRadio = true) })
            }
            if (_state.value.currentTrack?.id == seed.id && !_state.value.isPlaying) startTrackPlayback(seed, 0L)
            showBanner("Radio started from ${seed.title} (+${radio.size} tracks)"); persistState()
        }
    }

    private fun onTrackCompleted() {
        cancelActiveCrossfade()
        _state.value.queue.next(automatic = true).let { (updated, shouldPlay) -> transitionQueue(updated, shouldPlay = shouldPlay, completed = true) }
    }

    private fun transitionQueue(updated: DesktopQueue, shouldPlay: Boolean = true, pauseWhenStopped: Boolean = false, completed: Boolean = false, mergeTracks: List<Track> = emptyList()) {
        recordCurrentTrackListenIfMeaningful(completed)
        _state.update { it.mergeCatalog(tracks = mergeTracks).copy(queue = updated) }
        when { shouldPlay -> updated.currentTrack?.let { startTrackPlayback(it, 0L) }; pauseWhenStopped -> audioBackend.pause() }
        persistState()
    }

    private fun startTrackPlayback(track: Track, startPositionMs: Long, preserveCrossfade: Boolean = false) {
        if (!preserveCrossfade) cancelActiveCrossfade()
        currentTrackPlayStartMs = clock()
        _state.update { it.copy(positionMs = startPositionMs, durationMs = track.durationMs, streamFormat = null) }
        loadLyricsForTrack(track)
        launchSingle("playback") {
            val resolved = safeOrFallback({ streamResolver?.resolve(track) }) { runCatching { fallbackSource.resolve(track) }.getOrNull() }
            val format = resolved?.let { StreamFormat(it.codec ?: mimeToCodec(it.mimeType), it.bitrateKbps) }
            _state.update { it.copy(streamFormat = format, signalPath = it.withSignalPath(format = format)) }
            audioBackend.play(resolved?.url ?: "sitara://offline/${track.id}", track.durationMs.coerceAtLeast(1_000L), startPositionMs, track.id.hashCode())
        }
    }

    // --- Lyrics, Karaoke & Transliteration ---

    fun toggleTransliteration() = setTransliterationEnabled(!_state.value.transliterationEnabled)
    fun setTransliterationEnabled(enabled: Boolean) = updateAndPersist { it.copy(transliterationEnabled = enabled) }
    fun adjustLyricsOffset(deltaMs: Long) = updateSettings { it.copy(lyricsOffsetMs = (it.lyricsOffsetMs + deltaMs).coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)) }
    fun resetLyricsOffset() = updateSettings { it.copy(lyricsOffsetMs = 0L) }
    fun seekToLyricLine(line: LyricsLine) = seekTo(LyricsCursor.seekPosition(line.startMs, _state.value.settings.lyricsOffsetMs))
    fun activeLyricIndex(positionMs: Long = _state.value.positionMs): Int = LyricsCursor.activeLineIndex(_state.value.lyrics, LyricsCursor.offsetPosition(positionMs, _state.value.settings.lyricsOffsetMs))
    fun karaokeSweep(line: LyricsLine, positionMs: Long = _state.value.positionMs): KaraokeSweep = LyricsCursor.sweep(line, positionMs, _state.value.settings.lyricsOffsetMs)

    fun selectLyricsProvider(providerId: String) {
        val match = _state.value.lyricsMatches.firstOrNull { it.providerId == providerId } ?: return
        _state.value.currentTrack?.let { track -> scope.launch { lyricsSources.choose(track, providerId) } }
        applyLyrics(match.lyrics)
    }

    private fun loadLyricsForTrack(track: Track) {
        _state.update { it.copy(lyricsLoading = true, lyrics = Lyrics.Empty, lyricsMatches = emptyList(), transliteratedLines = emptyMap()) }
        launchSingle("lyrics") {
            val matches = safeOrFallback({ lyricsSources.lookUp(track) }) { emptyList() }
            val effective = matches.ifEmpty { fallbackSource.lyrics(track)?.let { listOf(LyricsMatch(fallbackSource.id, it)) }.orEmpty() }
            _state.update { it.copy(lyricsLoading = false, lyricsMatches = effective) }
            applyLyrics(effective.firstOrNull()?.lyrics ?: Lyrics.Empty)
        }
    }

    private fun applyLyrics(lyrics: Lyrics) = _state.update {
        it.copy(
            lyrics = lyrics,
            transliteratedLines = buildMap {
                lyrics.lines.forEachIndexed { i, line ->
                    if (LyricsTransliterator.hasTransliterableScript(line.text)) LyricsTransliterator.transliterateLine(line.text)?.takeIf(String::isNotBlank)?.let { tr -> put(i, tr) }
                }
            },
        )
    }

    // --- Equalizer, Speed/Pitch, Volume, Sleep Timer ---

    private fun updateEqualiser(transform: (EqualiserSettings) -> EqualiserSettings) { updateSettings { it.copy(equaliser = transform(it.equaliser)) }; audioBackend.setEqualiser(_state.value.settings.equaliser) }
    fun setEqualiserEnabled(enabled: Boolean) = updateEqualiser { it.copy(enabled = enabled) }
    fun selectEqualiserPreset(preset: EqualiserPreset) = updateEqualiser { it.withPreset(preset) }
    fun setEqualiserBand(index: Int, db: Int) { if (index in 0 until EqualiserSettings.BAND_COUNT) updateEqualiser { it.withBand(index, db) } }
    fun setEqualiserPreamp(db: Int) = updateEqualiser { it.withPreamp(db) }
    fun setEqualiserSpatialWidth(width: Float) = updateEqualiser { it.withSpatialWidth(width) }
    fun setEqualiserBassWarmth(warmth: Float) = updateEqualiser { it.withBassWarmth(warmth) }
    fun resetEqualiser() = updateEqualiser { it.reset() }

    private fun updateTuning(updated: PlaybackTuning) { audioBackend.setTuning(updated); _state.update { it.copy(tuning = updated, signalPath = it.withSignalPath(tune = updated)) } }
    fun setPlaybackSpeed(speed: Float) = updateTuning(_state.value.tuning.withSpeed(speed))
    fun setPitchSemitones(semitones: Int) = updateTuning(_state.value.tuning.withSemitones(semitones))
    fun resetPlaybackTuning() = updateTuning(PlaybackTuning())

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f); audioBackend.setVolume(clamped)
        if (clamped > 0f && _state.value.muted) audioBackend.setMuted(false)
        updateAndPersist { it.copy(volume = clamped, muted = if (clamped > 0f) false else it.muted) }
    }
    fun toggleMute() { val next = !_state.value.muted; audioBackend.setMuted(next); _state.update { it.copy(muted = next) } }

    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) { cancelSleepTimer(); return }
        val total = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSeconds = total) }; showBanner("Sleep timer set for $minutes min")
        launchSingle("sleep") {
            var remaining = total
            while (isActive && remaining > 0) { delay(1_000L); remaining -= 1; _state.update { it.copy(sleepTimerRemainingSeconds = remaining) } }
            if (isActive && remaining <= 0) { audioBackend.pause(); _state.update { it.copy(sleepTimerRemainingSeconds = null) }; showBanner("Sleep timer paused playback") }
        }
    }
    fun cancelSleepTimer() { cancelJob("sleep"); _state.update { it.copy(sleepTimerRemainingSeconds = null) } }

    // --- Library, Likes, Playlists, Stats & Backup ---

    fun toggleLike(track: Track) = updateAndPersist { cur ->
        val next = if (track.id in cur.likedTrackIds) { likedAtMs.remove(track.id); cur.likedTracks.filterNot { it.id == track.id } } else { likedAtMs[track.id] = clock(); listOf(track) + cur.likedTracks.filterNot { it.id == track.id } }
        cur.copy(likedTracks = next)
    }
    fun toggleSaveAlbum(album: Album) = updateAndPersist { it.copy(savedAlbums = toggleById(it.savedAlbums, album, Album::id)) }
    fun toggleSaveArtist(artist: Artist) = updateAndPersist { it.copy(savedArtists = toggleById(it.savedArtists, artist, Artist::id)) }
    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()): UserPlaylist =
        UserPlaylist(nextPlaylistId++, name.trim().ifBlank { "Untitled Playlist" }, initialTracks).also { created ->
            updateAndPersist { it.copy(userPlaylists = listOf(created) + it.userPlaylists, selectedPlaylistId = created.id) }
        }
    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        updateAndPersist { cur -> cur.copy(userPlaylists = cur.userPlaylists.map { if (it.id == playlistId) it.copy(tracks = it.tracks + track) else it }) }
        _state.value.userPlaylists.firstOrNull { it.id == playlistId }?.let { showBanner("Added ${track.title} to ${it.name}") }
    }
    fun removeTrackFromPlaylist(playlistId: Long, trackIndex: Int) = updateAndPersist { cur ->
        cur.copy(userPlaylists = cur.userPlaylists.map { pl -> if (pl.id == playlistId && trackIndex in pl.tracks.indices) pl.copy(tracks = pl.tracks.toMutableList().apply { removeAt(trackIndex) }) else pl })
    }
    fun deletePlaylist(playlistId: Long) = updateAndPersist { cur ->
        val rem = cur.userPlaylists.filterNot { it.id == playlistId }
        cur.copy(userPlaylists = rem, selectedPlaylistId = if (cur.selectedPlaylistId == playlistId) rem.firstOrNull()?.id else cur.selectedPlaylistId)
    }
    fun selectStatsRange(range: StatsRange) = _state.update { it.withStats(range = range) }
    fun recordListen(track: Track, listenedMs: Long) {
        if (!_state.value.settings.pauseListeningHistory && listenedMs > 0L) updateAndPersist { it.withStats(history = (it.playHistory + Listen(track, clock(), listenedMs)).takeLast(2_000)) }
    }
    fun exportBackup(target: Path): Result<DesktopBackupSummary> = runCatching {
        store.exportBackupToFile(target, snapshotData()).also { showBanner("Exported backup (${it.likedSongs} likes, ${it.playlists} playlists)") }
    }
    fun importBackup(source: Path): Result<DesktopBackupSummary> = runCatching {
        val imported = store.importBackupFromFile(source, snapshotData())
        applyAppData(imported.data, restoreQueue = false); persistState()
        showBanner("Restored ${imported.summary.likedSongs} likes & ${imported.summary.playlists} playlists"); imported.summary
    }

    // --- Instant Local FuzzySearch + Live Search ---

    fun updateSearchQuery(query: String) {
        _state.update { it.copy(searchQuery = query, localSearchResults = runLocalFuzzySearch(query), remoteSearchResults = if (query.isBlank()) SearchResults.empty() else it.remoteSearchResults, searchLoading = if (query.isBlank()) false else it.searchLoading) }
        cancelJob("search")
        if (query.isNotBlank()) launchSearch(query, _state.value.searchFilter, recordRecent = false, delayMs = SEARCH_DEBOUNCE_MS)
    }
    fun selectSearchFilter(filter: SearchFilter) {
        updateSettings { it.copy(searchFilter = filter) }; _state.update { it.copy(searchFilter = filter) }
        _state.value.searchQuery.takeIf(String::isNotBlank)?.let { launchSearch(it, filter, recordRecent = false) }
    }
    fun submitSearch(query: String = _state.value.searchQuery) {
        val trimmed = query.trim().ifEmpty { return }
        updateAndPersist { cur -> val r = prependRecent(cur.recentSearches, trimmed); cur.copy(searchQuery = trimmed, localSearchResults = runLocalFuzzySearch(trimmed), recentSearches = r, settings = cur.settings.copy(recentSearches = r)) }
        launchSearch(trimmed, _state.value.searchFilter, recordRecent = true)
    }
    fun clearRecentSearches() = updateAndPersist { it.copy(recentSearches = emptyList(), settings = it.settings.copy(recentSearches = emptyList())) }

    private fun launchSearch(query: String, filter: SearchFilter, recordRecent: Boolean, delayMs: Long = 0L) = launchSingle("search") {
        if (delayMs > 0L) delay(delayMs)
        _state.update { it.copy(searchLoading = true) }
        val remote = safeOrFallback({ searchSource?.search(query, filter) }) { fallbackSource.search(query, filter) }
        _state.update { cur ->
            cur.mergeCatalog(remote.tracks, remote.albums, remote.artists, remote.playlists)
                .copy(searchLoading = false, remoteSearchResults = remote, recentSearches = if (recordRecent) prependRecent(cur.recentSearches, query) else cur.recentSearches)
        }
    }

    private fun prependRecent(recent: List<String>, q: String): List<String> = (listOf(q) + recent.filterNot { it.equals(q, ignoreCase = true) }).take(15)
    private fun <T> rankFuzzy(q: String, items: List<T>, limit: Int, fields: (T) -> List<String>): List<T> = FuzzySearch.rank(q, items, limit, fields).map { it.item }

    private fun runLocalFuzzySearch(query: String): SearchResults {
        val q = query.trim().ifEmpty { return SearchResults.empty() }
        val s = _state.value
        val tracks = (s.likedTracks + s.queue.tracks + s.catalogTracks + s.userPlaylists.flatMap { it.tracks }).distinctBy { it.id }
        return SearchResults(
            query = q, tracks = rankFuzzy(q, tracks, 25) { listOf(it.title, it.artist, it.album) },
            albums = rankFuzzy(q, (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }, 15) { listOf(it.title, it.artist) },
            artists = rankFuzzy(q, (s.savedArtists + s.catalogArtists).distinctBy { it.id }, 15) { listOf(it.name) },
            playlists = rankFuzzy(q, s.catalogPlaylists.distinctBy { it.id }, 15) { listOf(it.title, it.description, it.curator) },
        )
    }

    // --- Universal Command Palette (Cmd/Ctrl+K) ---

    fun openCommandPalette() { _state.update { it.copy(isCommandPaletteOpen = true, commandQuery = "") }; refreshCommandPaletteResults("") }
    fun closeCommandPalette() = _state.update { it.copy(isCommandPaletteOpen = false, commandQuery = "") }
    fun toggleCommandPalette() = if (_state.value.isCommandPaletteOpen) closeCommandPalette() else openCommandPalette()
    fun updateCommandPaletteQuery(query: String) { _state.update { it.copy(commandQuery = query) }; refreshCommandPaletteResults(query) }

    fun executeCommand(entry: CommandPaletteEntry) {
        closeCommandPalette()
        when (val a = entry.action) {
            is CommandAction.PlayTrack -> playTrack(a.track)
            is CommandAction.OpenAlbum -> { navigate(DesktopDestination.HOME); openAlbum(a.album) }
            is CommandAction.SearchArtist -> { navigate(DesktopDestination.SEARCH); submitSearch(a.artist.name) }
            is CommandAction.OpenPlaylist -> selectUserPlaylist(a.playlistId)
            is CommandAction.OpenCuratedPlaylist -> { navigate(DesktopDestination.HOME); openCuratedPlaylist(a.playlist) }
            is CommandAction.Navigate -> navigate(a.destination)
            is CommandAction.ApplyPalette -> selectPalette(a.palette)
            is CommandAction.SetDarkMode -> setDarkMode(a.mode)
            is CommandAction.SetLanguage -> setLanguage(a.language)
            is CommandAction.StartSleepTimer -> startSleepTimer(a.minutes)
            CommandAction.TogglePureBlack -> setPureBlack(!_state.value.settings.pureBlack)
            CommandAction.ToggleCinemaStage -> toggleCinemaStage()
            CommandAction.ToggleTransliteration -> toggleTransliteration()
            CommandAction.ToggleShuffle -> toggleShuffle()
            CommandAction.DedupeQueue -> dedupeQueue()
            CommandAction.SaveQueueAsPlaylist -> saveQueueAsPlaylist("Saved Queue")
            CommandAction.ToggleRightPanel -> toggleRightPanel()
            CommandAction.TogglePureBypass -> togglePureBypass()
            CommandAction.OpenSignalPath -> openSignalPath()
            CommandAction.OpenPosterStudio -> openPosterStudio()
        }
    }

    private fun refreshCommandPaletteResults(query: String) {
        val candidates = buildCommandCandidates(); val q = query.trim()
        _state.update { it.copy(commandResults = if (q.isEmpty()) candidates.take(18) else rankFuzzy(q, candidates, 24) { c -> listOf(c.title, c.subtitle, c.category.label) }) }
    }

    private fun buildCommandCandidates(): List<CommandPaletteEntry> = buildList {
        val s = _state.value
        fun act(id: String, title: String, sub: String, action: CommandAction, hint: String? = null) = add(CommandPaletteEntry(id, title, sub, CommandCategory.ACTION, hint, action))
        act("act-signal-path", "Inspect 5-Node Photon Signal Path", "Bit-transparent audio bus telemetry & Pure Bypass A/B", CommandAction.OpenSignalPath)
        act("act-pure-bypass", if (s.settings.pureBypass) "Disable Pure Bypass (Restore DSP)" else "Enable Pure Bypass (Zero DSP)", "Bypass lavfi EQ, Spatial Soundstage, and Analog Warmth", CommandAction.TogglePureBypass)
        act("act-poster-studio", "Share Lyrics Poster Studio", "Export 1080×1350 or 1080×1920 Liquid Glass, Vinyl, Editorial, or Neon PNG", CommandAction.OpenPosterStudio)
        act("act-cinema", if (s.isCinemaStageOpen) "Exit Cinema Stage" else "Open Full-Screen Cinema Stage", "Immersive artwork aurora & giant karaoke lyrics", CommandAction.ToggleCinemaStage, "F")
        act("act-translit", if (s.transliterationEnabled) "Disable Romanized Transliteration" else "Enable Romanized Transliteration", "Offline multi-script lyric reading", CommandAction.ToggleTransliteration)
        act("act-eq", "Open 10-Band Studio Equalizer", "Adjust frequencies, preamp, and presets", CommandAction.Navigate(DesktopDestination.EQUALIZER), "E")
        act("act-shuffle", if (s.queue.shuffled) "Turn Off Queue Shuffle" else "Shuffle Play Queue", "Preserves original queue order", CommandAction.ToggleShuffle, "S")
        act("act-dedupe", "Remove Duplicate Tracks from Queue", "Clean repeated songs from Up Next", CommandAction.DedupeQueue)
        act("act-save-queue", "Save Current Queue as Playlist", "${s.queue.entries.size} tracks in queue", CommandAction.SaveQueueAsPlaylist)
        act("act-panel", if (s.isRightPanelOpen) "Collapse Right Context Panel" else "Expand Right Context Panel", "Lyrics, Up Next Queue, and Orbit Visualizer", CommandAction.ToggleRightPanel, "L / Q")
        act("act-amoled", if (s.settings.pureBlack) "Disable Pure Black AMOLED Mode" else "Enable Pure Black AMOLED Mode", "True #000000 canvas for OLED monitors", CommandAction.TogglePureBlack)
        listOf(15, 30).forEach { m -> act("act-sleep-$m", "Sleep Timer: $m Minutes", "Smoothly pauses playback after countdown", CommandAction.StartSleepTimer(m)) }
        Palette.entries.forEach { p -> act("pal-${p.name}", "Switch Palette: ${p.label}", "${p.accent.label} accent · ${p.tone.name.lowercase()} surface", CommandAction.ApplyPalette(p)) }
        act("theme-dark", "Switch to Dark Theme", "Star & Orbit obsidian", CommandAction.SetDarkMode(DarkMode.DARK))
        act("theme-light", "Switch to Light Theme", "Warm stone daylight", CommandAction.SetDarkMode(DarkMode.LIGHT))
        act("lang-en", "Switch Language: English", "Interface language", CommandAction.SetLanguage(DesktopLanguage.ENGLISH))
        act("lang-bn", "Switch Language: বাংলা (Bengali)", "ইন্টারফেস ভাষা", CommandAction.SetLanguage(DesktopLanguage.BENGALI))
        listOf(
            Triple("nav-home", "Go to Home", "Quick picks, albums & moods") to DesktopDestination.HOME,
            Triple("nav-search", "Go to Search", "Fuzzy local & YouTube Music search") to DesktopDestination.SEARCH,
            Triple("nav-library", "Go to Library", "Liked songs, albums & stats") to DesktopDestination.LIBRARY,
            Triple("nav-settings", "Go to Settings", "Palettes, audio & keyboard shortcuts") to DesktopDestination.SETTINGS,
        ).forEach { (meta, dest) -> act(meta.first, meta.second, meta.third, CommandAction.Navigate(dest)) }
        (s.likedTracks + s.queue.tracks + s.catalogTracks).distinctBy { it.id }.forEach { add(CommandPaletteEntry("tr-${it.id}", it.title, "${it.artist} · ${it.album}", CommandCategory.TRACK, action = CommandAction.PlayTrack(it))) }
        (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }.forEach { add(CommandPaletteEntry("al-${it.id}", it.title, "Album · ${it.artist}", CommandCategory.ALBUM, action = CommandAction.OpenAlbum(it))) }
        (s.savedArtists + s.catalogArtists).distinctBy { it.id }.forEach { add(CommandPaletteEntry("ar-${it.id}", it.name, "Artist", CommandCategory.ARTIST, action = CommandAction.SearchArtist(it))) }
        s.userPlaylists.forEach { add(CommandPaletteEntry("upl-${it.id}", it.name, "Your playlist · ${it.tracks.size} songs", CommandCategory.PLAYLIST, action = CommandAction.OpenPlaylist(it.id))) }
        s.catalogPlaylists.forEach { add(CommandPaletteEntry("cpl-${it.id}", it.title, it.description.ifBlank { "Curated playlist" }, CommandCategory.PLAYLIST, action = CommandAction.OpenCuratedPlaylist(it))) }
    }

    // --- Settings, Lifecycle & Helpers ---

    fun selectPalette(palette: Palette) { updateSettings { it.copy(accent = palette.accent, surfaceTone = palette.tone) }; showBanner("Palette: ${palette.label}") }
    fun setAccentColor(accent: AccentColor) = updateSettings { it.copy(accent = accent) }
    fun setDarkMode(mode: DarkMode) = updateSettings { it.copy(darkMode = mode) }
    fun setPureBlack(enabled: Boolean) = updateSettings { it.copy(pureBlack = enabled) }
    fun setArtworkColorsAcrossApp(enabled: Boolean) = updateSettings { it.copy(artworkColorsAcrossApp = enabled) }
    fun setAudioQuality(quality: AudioQuality) = updateSettings { it.copy(wifiQuality = quality) }
    fun setCrossfadeSeconds(seconds: Int) = updateSettings { it.copy(crossfadeSeconds = seconds.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS)) }
    fun setAutomix(enabled: Boolean) = updateSettings { it.copy(automix = enabled) }
    fun setReducedMotion(enabled: Boolean) = updateSettings { it.copy(reducedMotion = enabled) }
    fun setLanguage(language: DesktopLanguage) = updateAndPersist { it.copy(language = language) }
    fun dismissBanner() { cancelJob("banner"); _state.update { it.copy(statusBanner = null) } }

    fun shutdown() {
        recordCurrentTrackListenIfMeaningful(); persistState()
        jobs.values.forEach(Job::cancel); jobs.clear(); audioBackend.release()
    }

    private fun updateAndPersist(transform: (DesktopUiState) -> DesktopUiState) { _state.update(transform); persistState() }
    private fun mutateQueue(transform: (DesktopQueue) -> DesktopQueue) = updateAndPersist { it.copy(queue = transform(it.queue)) }
    private fun updateSettings(transform: (SitaraSettings) -> SitaraSettings) = updateAndPersist { cur ->
        val next = transform(cur.settings)
        cur.copy(settings = next, signalPath = cur.withSignalPath(cfg = next), sonicDna = computeSonicDna(cur.listeningStats, next.equaliser))
    }

    private fun showBanner(message: String) {
        _state.update { it.copy(statusBanner = message) }
        launchSingle("banner") { delay(3_200L); _state.update { if (it.statusBanner == message) it.copy(statusBanner = null) else it } }
    }

    private fun recordCurrentTrackListenIfMeaningful(completed: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        val elapsed = when { completed -> track.durationMs; currentTrackPlayStartMs > 0L -> (clock() - currentTrackPlayStartMs).coerceIn(0L, track.durationMs.coerceAtLeast(0L)); else -> 0L }
        if (elapsed >= MIN_LISTEN_RECORD_MS) recordListen(track, elapsed)
        currentTrackPlayStartMs = 0L
    }

    private fun computeStats(history: List<Listen>, range: StatsRange): ListeningStats {
        val filtered = history.filter { it.startedAtMs >= range.startMs(clock(), zoneId, DayOfWeek.MONDAY) }.ifEmpty { return EMPTY_STATS }
        val totals = filtered.groupBy { it.track.id }.values.map { g -> g.maxBy { it.startedAtMs }.let { SongTotal(it.track, g.size, g.sumOf { l -> l.listenedMs }, it.startedAtMs) } }
        return ListeningStats.of(totals, filtered.map { TimedListen(it.startedAtMs, it.listenedMs) }, zoneId)
    }

    private fun snapshotData(): DesktopAppData = with(_state.value) {
        DesktopAppData(likedTracks, likedAtMs.toMap(), savedAlbums, savedArtists, userPlaylists, recentSearches, playHistory, settings, transliterationEnabled, language.code, volume, queue.toSavedQueue(positionMs))
    }
    private fun persistState() = try { store.save(snapshotData()) } catch (_: IOException) {}

    private fun DesktopUiState.mergeCatalog(
        tracks: List<Track> = emptyList(), albums: List<Album> = emptyList(), artists: List<Artist> = emptyList(), playlists: List<Playlist> = emptyList(),
    ): DesktopUiState = copy(
        catalogTracks = if (tracks.isEmpty()) catalogTracks else (tracks + catalogTracks).distinctBy { it.id },
        catalogAlbums = if (albums.isEmpty()) catalogAlbums else (albums + catalogAlbums).distinctBy { it.id },
        catalogArtists = if (artists.isEmpty()) catalogArtists else (artists + catalogArtists).distinctBy { it.id },
        catalogPlaylists = if (playlists.isEmpty()) catalogPlaylists else (playlists + catalogPlaylists).distinctBy { it.id },
    )

    private fun <T> toggleById(list: List<T>, item: T, idOf: (T) -> String): List<T> = if (list.any { idOf(it) == idOf(item) }) list.filterNot { idOf(it) == idOf(item) } else listOf(item) + list
    private suspend inline fun <T> safeOrFallback(primary: suspend () -> T?, fallback: suspend () -> T): T = try { primary() ?: fallback() } catch (e: CancellationException) { throw e } catch (_: Exception) { fallback() }
    private fun mimeToCodec(mime: String): String = when {
        mime.contains("opus", true) -> "Opus"; mime.contains("mp4", true) || mime.contains("aac", true) -> "AAC"
        mime.contains("flac", true) -> "FLAC"; mime.contains("mpeg", true) -> "MP3"; else -> "Audio"
    }

    companion object {
        private const val RESTART_THRESHOLD_MS = 3_000L
        private const val SEARCH_DEBOUNCE_MS = 280L
        private const val MIN_LISTEN_RECORD_MS = 10_000L
        private const val CROSSFADE_HANDOVER_MS = 250L
        private val newPipeInstalled = AtomicBoolean(false)

        fun createLive(scope: CoroutineScope, store: DesktopStore = DesktopStore()): DesktopController {
            if (newPipeInstalled.compareAndSet(false, true)) runCatching { installNewPipe() }
            val yt = YouTubeMusicSource(); val fake = FakeMusicSource()
            val quality = MutableStateFlow(store.load().settings.wifiQuality)
            val resolver = FallbackStreamResolver(listOf(youTubeStreamResolver { if (quality.value == AudioQuality.AUTO) AudioQuality.HIGH else quality.value }, fake))
            fun memCache() = object : LyricsCache {
                private val map = ConcurrentHashMap<String, CachedLyrics>()
                override suspend fun get(trackId: String) = map[trackId]
                override suspend fun put(trackId: String, lyrics: CachedLyrics) { map[trackId] = lyrics }
            }
            val providers = listOf(lrclibLyrics(memCache()), kugouLyrics(memCache()), yt.lyricsProvider(memCache()), fake)
            return DesktopController(scope, store, DesktopAudioBridge.create(scope), yt, yt, yt, yt, yt, resolver, providers, fake).also { ctrl ->
                scope.launch { ctrl.state.collect { quality.value = it.settings.wifiQuality } }
            }
        }
    }
}
