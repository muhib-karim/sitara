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

/** Primary destinations in Sitara Desktop's left navigation sidebar. */
enum class DesktopDestination { HOME, SEARCH, LIBRARY, PLAYLISTS, EQUALIZER, SETTINGS }

/** Collapsible right studio panel tabs. */
enum class RightPanelTab { LYRICS, QUEUE, VISUALIZER }

/** Sub-sections inside the Library destination. */
enum class LibrarySection { LIKED, ALBUMS, ARTISTS, PLAYLISTS, STATS }

/** Live catalogue resolver connectivity indicator shown in the sidebar. */
enum class ResolverStatus(val label: String) {
    CONNECTING("Connecting…"),
    LIVE_YOUTUBE("YouTube Music Live"),
    OFFLINE_DEMO("Offline Studio Catalog"),
}

/** One entry in Sitara Desktop's play queue with a stable occurrence identity. */
data class DesktopQueueEntry(
    val uid: Long,
    val track: Track,
    val fromRadio: Boolean = false,
)

/** Immutable play queue with shuffle-order preservation, repeat modes, and dedupe. */
data class DesktopQueue(
    val entries: List<DesktopQueueEntry> = emptyList(),
    val currentIndex: Int = -1,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffled: Boolean = false,
    val originalOrder: List<DesktopQueueEntry> = emptyList(),
    val nextUid: Long = 1L,
) {
    val currentEntry: DesktopQueueEntry? get() = entries.getOrNull(currentIndex)
    val currentTrack: Track? get() = currentEntry?.track
    val tracks: List<Track> get() = entries.map { it.track }
    val upNextEntries: List<DesktopQueueEntry> get() = if (currentIndex < 0) entries else entries.drop(currentIndex + 1)

    fun setTracks(tracks: List<Track>, startIndex: Int = 0): DesktopQueue {
        if (tracks.isEmpty()) return copy(entries = emptyList(), currentIndex = -1, shuffled = false, originalOrder = emptyList())
        val created = tracks.mapIndexed { idx, track -> DesktopQueueEntry(nextUid + idx, track) }
        return copy(
            entries = created,
            currentIndex = startIndex.coerceIn(0, created.lastIndex),
            shuffled = false,
            originalOrder = emptyList(),
            nextUid = nextUid + created.size,
        )
    }

    fun addLast(track: Track, fromRadio: Boolean = false): DesktopQueue {
        val entry = DesktopQueueEntry(nextUid, track, fromRadio)
        val radioTail = if (currentIndex < 0) 0 else entries.drop(currentIndex + 1).takeLastWhile { it.fromRadio }.size
        val insertAt = if (fromRadio) entries.size else entries.size - radioTail
        val updatedEntries = entries.toMutableList().apply { add(insertAt, entry) }
        val updatedOriginal = if (shuffled) {
            originalOrder.toMutableList().apply {
                val origTail = takeLastWhile { it.fromRadio }.size
                add(if (fromRadio) size else size - origTail, entry)
            }
        } else {
            originalOrder
        }
        return copy(
            entries = updatedEntries,
            currentIndex = if (currentIndex < 0) 0 else currentIndex,
            originalOrder = updatedOriginal,
            nextUid = nextUid + 1,
        )
    }

    fun addNext(track: Track): DesktopQueue {
        if (currentIndex < 0) return addLast(track)
        val entry = DesktopQueueEntry(nextUid, track)
        val updatedEntries = entries.toMutableList().apply { add(currentIndex + 1, entry) }
        val updatedOriginal = if (shuffled) {
            val idx = originalOrder.indexOfFirst { it.uid == currentEntry?.uid }.let { if (it < 0) originalOrder.size else it + 1 }
            originalOrder.toMutableList().apply { add(idx, entry) }
        } else {
            originalOrder
        }
        return copy(entries = updatedEntries, originalOrder = updatedOriginal, nextUid = nextUid + 1)
    }

    fun toggleShuffle(random: Random = Random.Default): DesktopQueue {
        val now = currentEntry ?: return this
        return if (shuffled) {
            val restored = originalOrder.ifEmpty { entries }
            val newIdx = restored.indexOfFirst { it.uid == now.uid }.coerceAtLeast(0)
            copy(entries = restored, currentIndex = newIdx, shuffled = false, originalOrder = emptyList())
        } else {
            val others = entries.filterIndexed { i, _ -> i != currentIndex }
            val (radio, own) = others.partition { it.fromRadio }
            val reordered = listOf(now) + own.shuffled(random) + radio.shuffled(random)
            copy(entries = reordered, currentIndex = 0, shuffled = true, originalOrder = entries)
        }
    }

    fun shuffleUpNext(random: Random = Random.Default): DesktopQueue {
        if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) return this
        val prefix = entries.take(currentIndex + 1)
        val rest = entries.drop(currentIndex + 1)
        val (radio, own) = rest.partition { it.fromRadio }
        return copy(
            entries = prefix + own.shuffled(random) + radio.shuffled(random),
            shuffled = true,
            originalOrder = if (shuffled) originalOrder else entries,
        )
    }

    fun dedupeUpNext(): Pair<DesktopQueue, Int> {
        if (currentIndex < 0) return this to 0
        val seen = HashSet<String>()
        currentTrack?.let { seen.add(it.id) }
        val kept = ArrayList<DesktopQueueEntry>(entries.size)
        val removedUids = HashSet<Long>()
        entries.forEachIndexed { index, entry ->
            when {
                index <= currentIndex -> kept += entry
                seen.add(entry.track.id) -> kept += entry
                else -> removedUids += entry.uid
            }
        }
        if (removedUids.isEmpty()) return this to 0
        return copy(
            entries = kept,
            originalOrder = originalOrder.filterNot { it.uid in removedUids },
        ) to removedUids.size
    }

    fun move(from: Int, to: Int): DesktopQueue {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val list = entries.toMutableList()
        val item = list.removeAt(from)
        list.add(to, item)
        val newIndex = when {
            currentIndex == from -> to
            from < currentIndex && to >= currentIndex -> currentIndex - 1
            from > currentIndex && to <= currentIndex -> currentIndex + 1
            else -> currentIndex
        }
        return copy(entries = list, currentIndex = newIndex)
    }

    fun removeAt(index: Int): DesktopQueue {
        if (index !in entries.indices) return this
        val removed = entries[index]
        val list = entries.toMutableList().apply { removeAt(index) }
        val newIndex = when {
            list.isEmpty() -> -1
            index < currentIndex -> currentIndex - 1
            index == currentIndex -> currentIndex.coerceAtMost(list.lastIndex)
            else -> currentIndex
        }
        return copy(
            entries = list,
            currentIndex = newIndex,
            originalOrder = originalOrder.filterNot { it.uid == removed.uid },
        )
    }

    fun next(automatic: Boolean): Pair<DesktopQueue, Boolean> {
        if (entries.isEmpty()) return this to false
        if (automatic && repeatMode == RepeatMode.ONE) return this to true
        return when {
            currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1) to true
            repeatMode == RepeatMode.ALL -> copy(currentIndex = 0) to true
            else -> this to false
        }
    }

    fun previous(): DesktopQueue = when {
        entries.isEmpty() -> this
        currentIndex > 0 -> copy(currentIndex = currentIndex - 1)
        repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex)
        else -> copy(currentIndex = 0)
    }

    fun jumpTo(index: Int): DesktopQueue = if (index in entries.indices) copy(currentIndex = index) else this

    fun toSavedQueue(positionMs: Long): SavedQueue? {
        if (entries.isEmpty() || currentIndex < 0) return null
        val unshuffled = if (shuffled && originalOrder.size == entries.size) {
            val uidToIndex = entries.withIndex().associate { (i, e) -> e.uid to i }
            originalOrder.mapNotNull { uidToIndex[it.uid] }.takeIf { it.size == entries.size }
        } else {
            null
        }
        return SavedQueue(
            tracks = tracks,
            currentIndex = currentIndex,
            positionMs = positionMs,
            repeatMode = repeatMode,
            unshuffledOrder = unshuffled,
        )
    }
}

/** Collection drill-down opened from Home, Search, or Library. */
data class DesktopCollectionView(
    val title: String,
    val subtitle: String,
    val artwork: Artwork,
    val tracks: List<Track>,
)

/** Category of an entry inside the Spotlight Command Palette (`Cmd/Ctrl+K`). */
enum class CommandCategory(val label: String) {
    ACTION("Action"),
    TRACK("Song"),
    ALBUM("Album"),
    ARTIST("Artist"),
    PLAYLIST("Playlist"),
}

/** Executable entry surfaced in the Spotlight Command Palette. */
data class CommandPaletteEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: CommandCategory,
    val shortcutHint: String? = null,
    val action: CommandAction,
)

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

/** Active dual-deck AutoMix / equal-power crossfade blend state shown in the floating dock. */
data class DesktopMixTransition(
    val outgoingTitle: String,
    val incomingTitle: String,
    val blend: AutomixBlend,
    val progress: Float,
    val outgoingGain: Float,
    val incomingGain: Float,
    val remainingMs: Long,
)

/** Complete immutable UI state observed by Compose Desktop screens. */
data class DesktopUiState(
    val destination: DesktopDestination = DesktopDestination.HOME,
    val librarySection: LibrarySection = LibrarySection.LIKED,
    val rightPanelTab: RightPanelTab = RightPanelTab.LYRICS,
    val isRightPanelOpen: Boolean = true,
    val isCinemaStageOpen: Boolean = false,
    val isSignalPathOpen: Boolean = false,
    val isPosterStudioOpen: Boolean = false,
    val isCommandPaletteOpen: Boolean = false,
    val commandQuery: String = "",
    val commandResults: List<CommandPaletteEntry> = emptyList(),
    val resolverStatus: ResolverStatus = ResolverStatus.CONNECTING,
    val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val streamFormat: StreamFormat? = null,
    val signalPath: AudioSignalPath = DesktopSignalPathBuilder.build(
        streamFormat = null,
        backendKind = AudioBackendKind.SIMULATION,
        settings = SitaraSettings(darkMode = DarkMode.DARK),
        tuning = PlaybackTuning(),
    ),
    val mixTransition: DesktopMixTransition? = null,
    val homePage: HomePage = HomePage(emptyList(), emptyList(), continuation = null),
    val moodSections: List<MoodSection> = emptyList(),
    val selectedMoodChip: MoodChip? = null,
    val homeLoading: Boolean = true,
    val catalogTracks: List<Track> = emptyList(),
    val catalogAlbums: List<Album> = emptyList(),
    val catalogArtists: List<Artist> = emptyList(),
    val catalogPlaylists: List<Playlist> = emptyList(),
    val openCollection: DesktopCollectionView? = null,
    val searchQuery: String = "",
    val searchFilter: SearchFilter = SearchFilter.SONGS,
    val searchLoading: Boolean = false,
    val localSearchResults: SearchResults = SearchResults.empty(),
    val remoteSearchResults: SearchResults = SearchResults.empty(),
    val recentSearches: List<String> = emptyList(),
    val queue: DesktopQueue = DesktopQueue(),
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(),
    val lyrics: Lyrics = Lyrics.Empty,
    val lyricsMatches: List<LyricsMatch> = emptyList(),
    val lyricsLoading: Boolean = false,
    val transliterationEnabled: Boolean = true,
    val transliteratedLines: Map<Int, String> = emptyMap(),
    val likedTracks: List<Track> = emptyList(),
    val likedTrackIds: Set<String> = emptySet(),
    val savedAlbums: List<Album> = emptyList(),
    val savedArtists: List<Artist> = emptyList(),
    val userPlaylists: List<UserPlaylist> = emptyList(),
    val selectedPlaylistId: Long? = null,
    val playHistory: List<Listen> = emptyList(),
    val statsRange: StatsRange = StatsRange.ALL_TIME,
    val listeningStats: ListeningStats = ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L }),
    val sonicDna: SonicDna = computeSonicDna(ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })),
    val sleepTimerRemainingSeconds: Int? = null,
    val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK),
    val language: DesktopLanguage = DesktopLanguage.ENGLISH,
    val statusBanner: String? = null,
) {
    val currentTrack: Track? get() = queue.currentTrack
    val activePalette: Palette? get() = Palette.of(settings.accent, settings.surfaceTone)
}

/** Simple thread-safe in-memory lyrics cache for desktop sessions. */
private class InMemoryLyricsCache : LyricsCache {
    private val map = ConcurrentHashMap<String, CachedLyrics>()
    override suspend fun get(trackId: String): CachedLyrics? = map[trackId]
    override suspend fun put(trackId: String, lyrics: CachedLyrics) {
        map[trackId] = lyrics
    }
}

private class InMemoryLyricsChoices : LyricsChoices {
    private val map = ConcurrentHashMap<String, String>()
    override suspend fun get(trackId: String): String? = map[trackId]
    override suspend fun put(trackId: String, providerId: String) {
        map[trackId] = providerId
    }
}

/**
 * Reactive controller orchestrating playback, queue, live YouTube Music + offline fallback,
 * multi-source karaoke lyrics + transliteration, 10-band EQ, fuzzy search, command palette,
 * playlists, stats, and JSON persistence for Sitara Desktop.
 */
class DesktopController(
    private val scope: CoroutineScope,
    private val store: DesktopStore = DesktopStore(),
    val audioBackend: DesktopAudioBackend = DesktopAudioBridge.create(scope),
    private val homeFeedSource: HomeFeedSource? = null,
    private val searchSource: SearchSource? = null,
    private val moodsSource: MoodsSource? = null,
    private val browseSource: BrowseSource? = null,
    private val radioSource: RadioSource? = null,
    private val streamResolver: StreamResolver? = null,
    lyricsProviders: List<LyricsProvider>? = null,
    private val fallbackSource: FakeMusicSource = FakeMusicSource(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    private val lyricsSources = LyricsSources(
        providers = lyricsProviders ?: listOf(fallbackSource),
        choices = InMemoryLyricsChoices(),
    )

    private val _state = MutableStateFlow(DesktopUiState(backendKind = audioBackend.kind))
    val state: StateFlow<DesktopUiState> = _state.asStateFlow()

    /** 60fps 32-band harmonic spectrum stream from the active audio backend. */
    val spectrum: StateFlow<FloatArray> get() = audioBackend.spectrum

    private var likedAtMs: MutableMap<String, Long> = LinkedHashMap()
    private var nextPlaylistId: Long = 1L
    private var lyricsJob: Job? = null
    private var searchJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var playbackLoadJob: Job? = null
    private var crossfadeInJob: Job? = null
    private var bannerJob: Job? = null
    private var currentTrackPlayStartMs: Long = 0L
    private var crossfadeHandoverTrackId: String? = null

    init {
        restoreFromStore()
        observeAudioBackend()
        bootstrapCatalog()
    }

    private fun restoreFromStore() {
        val loaded = store.load()
        likedAtMs = loaded.likedAtMs.toMutableMap()
        nextPlaylistId = (loaded.playlists.maxOfOrNull { it.id } ?: 0L) + 1L

        val restoredQueue = loaded.savedQueue?.let { saved ->
            val base = DesktopQueue(repeatMode = saved.repeatMode).setTracks(saved.tracks, saved.currentIndex)
            val unshuffledIndices = saved.unshuffledOrder
            if (unshuffledIndices != null && unshuffledIndices.size == base.entries.size && unshuffledIndices.all { it in base.entries.indices }) {
                base.copy(
                    shuffled = true,
                    originalOrder = unshuffledIndices.map { base.entries[it] },
                )
            } else {
                base
            }
        } ?: DesktopQueue()

        audioBackend.setVolume(loaded.volume)
        audioBackend.setEqualiser(loaded.settings.equaliser)
        audioBackend.setPureBypass(loaded.settings.pureBypass)

        val stats = computeStats(loaded.playHistory, StatsRange.ALL_TIME)
        val dna = computeSonicDna(stats, loaded.settings.equaliser)
        val restoredPos = loaded.savedQueue?.positionMs ?: 0L
        val restoredDur = restoredQueue.currentTrack?.durationMs ?: 0L

        _state.update {
            it.copy(
                likedTracks = loaded.likedTracks,
                likedTrackIds = loaded.likedTrackIds,
                savedAlbums = loaded.savedAlbums,
                savedArtists = loaded.savedArtists,
                userPlaylists = loaded.playlists,
                selectedPlaylistId = loaded.playlists.firstOrNull()?.id,
                recentSearches = loaded.recentSearches,
                playHistory = loaded.playHistory,
                listeningStats = stats,
                sonicDna = dna,
                settings = loaded.settings,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = it.streamFormat,
                    backendKind = audioBackend.kind,
                    settings = loaded.settings,
                    tuning = it.tuning,
                ),
                transliterationEnabled = loaded.transliterationEnabled,
                language = DesktopLanguage.fromCode(loaded.languageCode),
                volume = loaded.volume,
                queue = restoredQueue,
                positionMs = restoredPos,
                durationMs = restoredDur,
                searchFilter = loaded.settings.searchFilter,
            )
        }
        restoredQueue.currentTrack?.let { loadLyricsForTrack(it) }
    }

    private fun observeAudioBackend() {
        scope.launch {
            audioBackend.telemetry.collect { telemetry ->
                _state.update { current ->
                    val nextDuration = if (telemetry.durationMs > 0L) telemetry.durationMs else current.durationMs
                    current.copy(
                        isPlaying = telemetry.isPlaying,
                        positionMs = telemetry.positionMs,
                        durationMs = nextDuration,
                        volume = telemetry.volume,
                        muted = telemetry.muted,
                        tuning = telemetry.tuning,
                        backendKind = telemetry.backendKind,
                        signalPath = DesktopSignalPathBuilder.build(
                            streamFormat = current.streamFormat,
                            backendKind = telemetry.backendKind,
                            settings = current.settings,
                            tuning = telemetry.tuning,
                            isBlending = current.mixTransition != null,
                        ),
                    )
                }
                evaluateAutoMixBlend(telemetry)
            }
        }
        scope.launch {
            audioBackend.onTrackEnded.collect {
                onTrackCompleted()
            }
        }
    }

    private fun evaluateAutoMixBlend(telemetry: AudioPlaybackTelemetry) {
        val current = _state.value
        val track = current.currentTrack ?: return
        val windowMs = DesktopAutoMixMath.effectiveWindowMs(
            automix = current.settings.automix,
            crossfadeSeconds = current.settings.crossfadeSeconds,
        )
        if (!telemetry.isPlaying || current.settings.pureBypass || windowMs <= 0L) {
            if (current.mixTransition != null && crossfadeInJob?.isActive != true) {
                audioBackend.setCrossfadeGain(1f)
                updateMixTransition(null)
            }
            return
        }
        val duration = telemetry.durationMs
        if (duration <= windowMs + 2_000L) return
        val nextTrack = peekNextAutoTrack(current.queue) ?: return
        val remaining = duration - telemetry.positionMs
        if (remaining in 1L..windowMs) {
            val progress = (1f - (remaining.toFloat() / windowMs.toFloat())).coerceIn(0f, 1f)
            val (outGain, inGain) = DesktopAutoMixMath.equalPowerGains(progress)
            if (crossfadeInJob?.isActive != true) {
                audioBackend.setCrossfadeGain(outGain)
            }
            val blend = DesktopAutoMixMath.planBlend(track.id.hashCode(), nextTrack.id.hashCode(), windowMs)
            updateMixTransition(
                DesktopMixTransition(
                    outgoingTitle = track.title,
                    incomingTitle = nextTrack.title,
                    blend = blend,
                    progress = progress,
                    outgoingGain = outGain,
                    incomingGain = inGain,
                    remainingMs = remaining,
                ),
            )
            if (remaining <= CROSSFADE_HANDOVER_MS && crossfadeHandoverTrackId != track.id) {
                crossfadeHandoverTrackId = track.id
                beginIncomingCrossfadeRamp(track, nextTrack, blend, (windowMs / 2L).coerceIn(1_200L, 4_000L))
            }
        } else if (remaining > windowMs && current.mixTransition != null && crossfadeInJob?.isActive != true) {
            audioBackend.setCrossfadeGain(1f)
            updateMixTransition(null)
        }
    }

    private fun beginIncomingCrossfadeRamp(
        outgoing: Track,
        incoming: Track,
        blend: AutomixBlend,
        rampMs: Long,
    ) {
        recordCurrentTrackListenIfMeaningful(completed = true)
        val (updated, shouldPlay) = _state.value.queue.next(automatic = true)
        if (!shouldPlay) return
        _state.update { it.copy(queue = updated) }
        val next = updated.currentTrack ?: incoming
        startTrackPlayback(next, startPositionMs = 0L, preserveCrossfade = true)
        crossfadeInJob?.cancel()
        crossfadeInJob = scope.launch {
            val steps = 16
            val stepDelay = (rampMs / steps).coerceAtLeast(30L)
            for (i in 1..steps) {
                val p = 0.5f + 0.5f * (i.toFloat() / steps.toFloat())
                val (outGain, inGain) = DesktopAutoMixMath.equalPowerGains(p)
                audioBackend.setCrossfadeGain(inGain)
                updateMixTransition(
                    DesktopMixTransition(
                        outgoingTitle = outgoing.title,
                        incomingTitle = next.title,
                        blend = blend,
                        progress = p,
                        outgoingGain = outGain,
                        incomingGain = inGain,
                        remainingMs = ((steps - i) * stepDelay).coerceAtLeast(0L),
                    ),
                )
                delay(stepDelay)
            }
            audioBackend.setCrossfadeGain(1f)
            updateMixTransition(null)
        }
        persistState()
    }

    private fun peekNextAutoTrack(queue: DesktopQueue): Track? {
        if (queue.entries.isEmpty() || queue.repeatMode == RepeatMode.ONE) return null
        return when {
            queue.currentIndex in 0 until queue.entries.lastIndex -> queue.entries[queue.currentIndex + 1].track
            queue.repeatMode == RepeatMode.ALL && queue.entries.size > 1 -> queue.entries.first().track
            else -> null
        }
    }

    private fun updateMixTransition(transition: DesktopMixTransition?) {
        _state.update { current ->
            current.copy(
                mixTransition = transition,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = current.settings,
                    tuning = current.tuning,
                    isBlending = transition != null,
                ),
            )
        }
    }

    private fun cancelActiveCrossfade() {
        crossfadeInJob?.cancel()
        crossfadeInJob = null
        crossfadeHandoverTrackId = null
        audioBackend.setCrossfadeGain(1f)
        if (_state.value.mixTransition != null) {
            updateMixTransition(null)
        }
    }

    private fun bootstrapCatalog() {
        scope.launch {
            // Instant offline seed so Desktop opens with rich playable shelves in <10ms.
            val fallbackLibrary = fallbackSource.library()
            val fallbackHome = fallbackSource.home()
            val fallbackMoods = fallbackSource.moods()
            _state.update { current ->
                val initialQueue = if (current.queue.entries.isEmpty() && fallbackLibrary.likedTracks.isNotEmpty()) {
                    current.queue.setTracks(SampleCatalog.tracks, startIndex = 0)
                } else {
                    current.queue
                }
                val initialTrack = initialQueue.currentTrack
                current.copy(
                    homePage = fallbackHome,
                    moodSections = fallbackMoods,
                    homeLoading = homeFeedSource != null,
                    catalogTracks = SampleCatalog.tracks,
                    catalogAlbums = fallbackLibrary.albums,
                    catalogArtists = fallbackLibrary.artists,
                    catalogPlaylists = fallbackLibrary.playlists,
                    likedTracks = current.likedTracks.ifEmpty { fallbackLibrary.likedTracks },
                    likedTrackIds = current.likedTrackIds.ifEmpty { fallbackLibrary.likedTracks.mapTo(LinkedHashSet()) { t -> t.id } },
                    savedAlbums = current.savedAlbums.ifEmpty { fallbackLibrary.albums.take(3) },
                    savedArtists = current.savedArtists.ifEmpty { fallbackLibrary.artists.take(3) },
                    queue = initialQueue,
                    durationMs = if (current.durationMs == 0L) initialTrack?.durationMs ?: 0L else current.durationMs,
                    resolverStatus = if (homeFeedSource != null) ResolverStatus.CONNECTING else ResolverStatus.OFFLINE_DEMO,
                )
            }
            val currentTrack = _state.value.currentTrack
            if (currentTrack != null && _state.value.lyrics.lines.isEmpty()) {
                loadLyricsForTrack(currentTrack)
            }
            refreshCommandPaletteResults(_state.value.commandQuery)

            // Upgrade seamlessly to live YouTube Music when online.
            if (homeFeedSource != null) {
                try {
                    val liveHome = homeFeedSource.home()
                    val liveMoods = runCatching { moodsSource?.moods().orEmpty() }.getOrDefault(fallbackMoods)
                    val extractedTracks = extractTracksFromHome(liveHome)
                    val extractedAlbums = extractAlbumsFromHome(liveHome)
                    val extractedArtists = extractArtistsFromHome(liveHome)
                    val extractedPlaylists = extractPlaylistsFromHome(liveHome)
                    _state.update { current ->
                        current.copy(
                            homePage = liveHome,
                            moodSections = liveMoods.ifEmpty { current.moodSections },
                            homeLoading = false,
                            resolverStatus = ResolverStatus.LIVE_YOUTUBE,
                            catalogTracks = (extractedTracks + current.catalogTracks).distinctBy { it.id },
                            catalogAlbums = (extractedAlbums + current.catalogAlbums).distinctBy { it.id },
                            catalogArtists = (extractedArtists + current.catalogArtists).distinctBy { it.id },
                            catalogPlaylists = (extractedPlaylists + current.catalogPlaylists).distinctBy { it.id },
                        )
                    }
                    refreshCommandPaletteResults(_state.value.commandQuery)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _state.update {
                        it.copy(
                            homeLoading = false,
                            resolverStatus = ResolverStatus.OFFLINE_DEMO,
                        )
                    }
                }
            }
        }
    }

    fun selectMoodChip(chip: MoodChip?) {
        val target = if (_state.value.selectedMoodChip?.params == chip?.params) null else chip
        _state.update { it.copy(selectedMoodChip = target, homeLoading = true) }
        scope.launch {
            val page = try {
                homeFeedSource?.home(target) ?: fallbackSource.home(target)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fallbackSource.home(target)
            }
            val newTracks = extractTracksFromHome(page)
            _state.update { current ->
                current.copy(
                    homePage = page,
                    homeLoading = false,
                    catalogTracks = (newTracks + current.catalogTracks).distinctBy { it.id },
                )
            }
        }
    }

    // --- Navigation & Layout ---

    fun navigate(destination: DesktopDestination) {
        _state.update {
            it.copy(
                destination = destination,
                openCollection = null,
            )
        }
    }

    fun selectLibrarySection(section: LibrarySection) {
        _state.update { it.copy(librarySection = section, openCollection = null) }
    }

    fun selectRightPanelTab(tab: RightPanelTab) {
        _state.update { it.copy(rightPanelTab = tab, isRightPanelOpen = true) }
    }

    fun toggleRightPanel() {
        _state.update { it.copy(isRightPanelOpen = !it.isRightPanelOpen) }
    }

    fun setCinemaStageOpen(open: Boolean) {
        _state.update { it.copy(isCinemaStageOpen = open) }
    }

    fun toggleCinemaStage() {
        _state.update { it.copy(isCinemaStageOpen = !it.isCinemaStageOpen) }
    }

    fun openSignalPath() {
        _state.update { it.copy(isSignalPathOpen = true, isPosterStudioOpen = false) }
    }

    fun closeSignalPath() {
        _state.update { it.copy(isSignalPathOpen = false) }
    }

    fun toggleSignalPath() {
        _state.update { it.copy(isSignalPathOpen = !it.isSignalPathOpen, isPosterStudioOpen = false) }
    }

    fun openPosterStudio() {
        _state.update { it.copy(isPosterStudioOpen = true, isSignalPathOpen = false) }
    }

    fun closePosterStudio() {
        _state.update { it.copy(isPosterStudioOpen = false) }
    }

    fun togglePosterStudio() {
        _state.update { it.copy(isPosterStudioOpen = !it.isPosterStudioOpen, isSignalPathOpen = false) }
    }

    fun setPureBypass(enabled: Boolean) {
        updateSettings { it.copy(pureBypass = enabled) }
        audioBackend.setPureBypass(enabled)
        if (enabled) {
            cancelActiveCrossfade()
            showBanner("Pure Bypass ON · Direct Signal Path")
        } else {
            showBanner("Studio DSP Chain Restored")
        }
    }

    fun togglePureBypass() {
        setPureBypass(!_state.value.settings.pureBypass)
    }

    /** Deterministic helpers used by headless screenshot rendering and tests. */
    fun setDemoStreamFormat(format: StreamFormat?) {
        _state.update { current ->
            current.copy(
                streamFormat = format,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = format,
                    backendKind = current.backendKind,
                    settings = current.settings,
                    tuning = current.tuning,
                    isBlending = current.mixTransition != null,
                ),
            )
        }
    }

    fun setDemoLyrics(lyrics: Lyrics) {
        applyLyrics(lyrics)
    }

    fun setDemoMixTransition(transition: DesktopMixTransition?) {
        updateMixTransition(transition)
    }

    fun notifyBanner(message: String) {
        showBanner(message)
    }

    fun openAlbum(album: Album) {
        if (album.tracks.isNotEmpty()) {
            _state.update {
                it.copy(
                    openCollection = DesktopCollectionView(
                        title = album.title,
                        subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
                        artwork = album.artwork,
                        tracks = album.tracks,
                    ),
                )
            }
            return
        }
        scope.launch {
            val loaded = runCatching { browseSource?.album(album.id) }.getOrNull()
                ?: fallbackSource.album(album.id)
                ?: album
            _state.update {
                it.copy(
                    openCollection = DesktopCollectionView(
                        title = loaded.title,
                        subtitle = listOfNotNull(loaded.artist, loaded.year?.toString()).joinToString(" · "),
                        artwork = loaded.artwork,
                        tracks = loaded.tracks,
                    ),
                    catalogTracks = (loaded.tracks + it.catalogTracks).distinctBy { t -> t.id },
                )
            }
        }
    }

    fun openCuratedPlaylist(playlist: Playlist) {
        if (playlist.tracks.isNotEmpty()) {
            _state.update {
                it.copy(
                    openCollection = DesktopCollectionView(
                        title = playlist.title,
                        subtitle = playlist.description.ifBlank { playlist.curator.ifBlank { "Playlist" } },
                        artwork = playlist.artwork,
                        tracks = playlist.tracks,
                    ),
                )
            }
            return
        }
        scope.launch {
            val loaded = runCatching { browseSource?.playlist(playlist.id) }.getOrNull()
                ?: fallbackSource.playlist(playlist.id)
                ?: playlist
            _state.update {
                it.copy(
                    openCollection = DesktopCollectionView(
                        title = loaded.title,
                        subtitle = loaded.description.ifBlank { loaded.curator.ifBlank { "Playlist" } },
                        artwork = loaded.artwork,
                        tracks = loaded.tracks,
                    ),
                    catalogTracks = (loaded.tracks + it.catalogTracks).distinctBy { t -> t.id },
                )
            }
        }
    }

    fun closeCollection() {
        _state.update { it.copy(openCollection = null) }
    }

    fun selectUserPlaylist(playlistId: Long) {
        _state.update {
            it.copy(
                destination = DesktopDestination.PLAYLISTS,
                selectedPlaylistId = playlistId,
                openCollection = null,
            )
        }
    }

    // --- Playback & Queue ---

    fun playTrack(track: Track) {
        val currentQueue = _state.value.queue
        val existingIdx = currentQueue.entries.indexOfFirst { it.track.id == track.id }
        if (existingIdx >= 0) {
            jumpToQueueIndex(existingIdx)
        } else {
            val neighbors = _state.value.catalogTracks.filter { it.id != track.id }.take(12)
            playTracks(listOf(track) + neighbors, startIndex = 0)
        }
    }

    fun playTracks(tracks: List<Track>, startIndex: Int = 0) {
        if (tracks.isEmpty()) return
        recordCurrentTrackListenIfMeaningful()
        val updatedQueue = _state.value.queue.setTracks(tracks, startIndex)
        _state.update {
            it.copy(
                queue = updatedQueue,
                catalogTracks = (tracks + it.catalogTracks).distinctBy { t -> t.id },
            )
        }
        updatedQueue.currentTrack?.let { startTrackPlayback(it, startPositionMs = 0L) }
        persistState()
    }

    fun togglePlayPause() {
        val s = _state.value
        if (s.isPlaying) {
            pause()
        } else {
            resume()
        }
    }

    fun pause() {
        cancelActiveCrossfade()
        audioBackend.pause()
        persistState()
    }

    fun resume() {
        val s = _state.value
        val track = s.currentTrack ?: _state.value.catalogTracks.firstOrNull()?.also { playTrack(it) } ?: return
        if (audioBackend.telemetry.value.activeStreamUrl != null) {
            audioBackend.resume()
        } else {
            startTrackPlayback(track, startPositionMs = s.positionMs)
        }
    }

    fun next() {
        recordCurrentTrackListenIfMeaningful()
        val (updated, moved) = _state.value.queue.next(automatic = false)
        _state.update { it.copy(queue = updated) }
        if (moved) {
            updated.currentTrack?.let { startTrackPlayback(it, startPositionMs = 0L) }
        } else {
            audioBackend.pause()
        }
        persistState()
    }

    fun previous(forcePrevious: Boolean = false) {
        val s = _state.value
        if (!forcePrevious && s.positionMs > RESTART_THRESHOLD_MS) {
            seekTo(0L)
            return
        }
        recordCurrentTrackListenIfMeaningful()
        val updated = s.queue.previous()
        _state.update { it.copy(queue = updated) }
        updated.currentTrack?.let { startTrackPlayback(it, startPositionMs = 0L) }
        persistState()
    }

    fun seekTo(positionMs: Long) {
        cancelActiveCrossfade()
        val duration = _state.value.durationMs.coerceAtLeast(0L)
        val target = positionMs.coerceIn(0L, duration)
        audioBackend.seekTo(target)
        _state.update { it.copy(positionMs = target) }
    }

    fun seekBy(deltaMs: Long) {
        seekTo(_state.value.positionMs + deltaMs)
    }

    fun jumpToQueueIndex(index: Int) {
        val current = _state.value.queue
        if (index !in current.entries.indices) return
        recordCurrentTrackListenIfMeaningful()
        val updated = current.jumpTo(index)
        _state.update { it.copy(queue = updated) }
        updated.currentTrack?.let { startTrackPlayback(it, startPositionMs = 0L) }
        persistState()
    }

    fun toggleShuffle(random: Random = Random.Default) {
        _state.update { it.copy(queue = it.queue.toggleShuffle(random)) }
        persistState()
    }

    fun shuffleUpNext(random: Random = Random.Default) {
        _state.update { it.copy(queue = it.queue.shuffleUpNext(random)) }
        showBanner("Shuffled Up Next")
        persistState()
    }

    fun cycleRepeatMode() {
        val nextMode = when (_state.value.queue.repeatMode) {
            RepeatMode.OFF -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.OFF
        }
        setRepeatMode(nextMode)
    }

    fun setRepeatMode(mode: RepeatMode) {
        _state.update { it.copy(queue = it.queue.copy(repeatMode = mode)) }
        persistState()
    }

    fun playNext(track: Track) {
        _state.update { it.copy(queue = it.queue.addNext(track)) }
        showBanner("Playing next: ${track.title}")
        persistState()
    }

    fun addToQueue(track: Track) {
        _state.update { it.copy(queue = it.queue.addLast(track)) }
        showBanner("Added to queue: ${track.title}")
        persistState()
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        _state.update { it.copy(queue = it.queue.move(fromIndex, toIndex)) }
        persistState()
    }

    fun removeFromQueue(index: Int) {
        val before = _state.value.queue
        val removedCurrent = index == before.currentIndex
        val updated = before.removeAt(index)
        _state.update { it.copy(queue = updated) }
        if (removedCurrent) {
            val nextTrack = updated.currentTrack
            if (nextTrack != null) {
                startTrackPlayback(nextTrack, startPositionMs = 0L)
            } else {
                audioBackend.stop()
            }
        }
        persistState()
    }

    fun dedupeQueue(): Int {
        val (updated, removedCount) = _state.value.queue.dedupeUpNext()
        _state.update { it.copy(queue = updated) }
        if (removedCount > 0) {
            showBanner("Removed $removedCount duplicate track${if (removedCount == 1) "" else "s"}")
            persistState()
        } else {
            showBanner("Queue has no duplicates")
        }
        return removedCount
    }

    fun saveQueueAsPlaylist(name: String): UserPlaylist? {
        val tracks = _state.value.queue.tracks
        if (tracks.isEmpty()) return null
        val trimmed = name.trim().ifBlank { "Queue Mix ${clock() % 1000}" }
        val playlist = createPlaylist(trimmed, tracks)
        showBanner("Saved ${tracks.size} songs to \"$trimmed\"")
        return playlist
    }

    fun startRadio(seed: Track) {
        scope.launch {
            val exclude = _state.value.queue.tracks.mapTo(HashSet()) { it.id }
            val radioTracks = try {
                radioSource?.radio(seed, exclude) ?: fallbackSource.radio(seed, exclude)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                fallbackSource.radio(seed, exclude)
            }.orEmpty().ifEmpty {
                _state.value.catalogTracks.filter { it.id != seed.id && it.id !in exclude }.take(10)
            }
            if (radioTracks.isNotEmpty()) {
                _state.update { current ->
                    var q = if (current.queue.currentTrack?.id == seed.id) {
                        current.queue
                    } else {
                        current.queue.setTracks(listOf(seed), 0)
                    }
                    radioTracks.forEach { t -> q = q.addLast(t, fromRadio = true) }
                    current.copy(queue = q)
                }
                if (_state.value.currentTrack?.id == seed.id && !_state.value.isPlaying) {
                    startTrackPlayback(seed, startPositionMs = 0L)
                }
                showBanner("Radio started from ${seed.title} (+${radioTracks.size} tracks)")
                persistState()
            }
        }
    }

    private fun onTrackCompleted() {
        cancelActiveCrossfade()
        recordCurrentTrackListenIfMeaningful(completed = true)
        val (updated, shouldPlay) = _state.value.queue.next(automatic = true)
        _state.update { it.copy(queue = updated) }
        if (shouldPlay) {
            updated.currentTrack?.let { startTrackPlayback(it, startPositionMs = 0L) }
        }
        persistState()
    }

    private fun startTrackPlayback(
        track: Track,
        startPositionMs: Long,
        preserveCrossfade: Boolean = false,
    ) {
        if (!preserveCrossfade) {
            cancelActiveCrossfade()
        }
        currentTrackPlayStartMs = clock()
        _state.update {
            it.copy(
                positionMs = startPositionMs,
                durationMs = track.durationMs,
                streamFormat = null,
            )
        }
        loadLyricsForTrack(track)
        playbackLoadJob?.cancel()
        playbackLoadJob = scope.launch {
            val resolved = try {
                streamResolver?.resolve(track) ?: fallbackSource.resolve(track)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                runCatching { fallbackSource.resolve(track) }.getOrNull()
            }
            val streamUrl = resolved?.url ?: "sitara://offline/${track.id}"
            val format = resolved?.let { StreamFormat(it.codec ?: mimeToCodec(it.mimeType), it.bitrateKbps) }
            _state.update { current ->
                current.copy(
                    streamFormat = format,
                    signalPath = DesktopSignalPathBuilder.build(
                        streamFormat = format,
                        backendKind = current.backendKind,
                        settings = current.settings,
                        tuning = current.tuning,
                        isBlending = current.mixTransition != null,
                    ),
                )
            }
            audioBackend.play(
                url = streamUrl,
                durationMs = track.durationMs.coerceAtLeast(1_000L),
                startPositionMs = startPositionMs,
                trackSeed = track.id.hashCode(),
            )
        }
    }

    // --- Lyrics, Karaoke & Transliteration ---

    fun toggleTransliteration() {
        _state.update { it.copy(transliterationEnabled = !it.transliterationEnabled) }
        persistState()
    }

    fun setTransliterationEnabled(enabled: Boolean) {
        _state.update { it.copy(transliterationEnabled = enabled) }
        persistState()
    }

    fun adjustLyricsOffset(deltaMs: Long) {
        val current = _state.value.settings.lyricsOffsetMs
        val clamped = (current + deltaMs).coerceIn(
            -SitaraSettings.MAX_LYRICS_OFFSET_MS,
            SitaraSettings.MAX_LYRICS_OFFSET_MS,
        )
        updateSettings { it.copy(lyricsOffsetMs = clamped) }
    }

    fun resetLyricsOffset() {
        updateSettings { it.copy(lyricsOffsetMs = 0L) }
    }

    fun selectLyricsProvider(providerId: String) {
        val match = _state.value.lyricsMatches.firstOrNull { it.providerId == providerId } ?: return
        val track = _state.value.currentTrack
        if (track != null) {
            scope.launch { lyricsSources.choose(track, providerId) }
        }
        applyLyrics(match.lyrics)
    }

    fun seekToLyricLine(line: LyricsLine) {
        val target = LyricsCursor.seekPosition(line.startMs, _state.value.settings.lyricsOffsetMs)
        seekTo(target)
    }

    fun activeLyricIndex(positionMs: Long = _state.value.positionMs): Int {
        val s = _state.value
        return LyricsCursor.activeLineIndex(
            lyrics = s.lyrics,
            positionMs = LyricsCursor.offsetPosition(positionMs, s.settings.lyricsOffsetMs),
        )
    }

    fun karaokeSweep(line: LyricsLine, positionMs: Long = _state.value.positionMs): KaraokeSweep =
        LyricsCursor.sweep(line, positionMs, _state.value.settings.lyricsOffsetMs)

    private fun loadLyricsForTrack(track: Track) {
        lyricsJob?.cancel()
        _state.update {
            it.copy(
                lyricsLoading = true,
                lyrics = Lyrics.Empty,
                lyricsMatches = emptyList(),
                transliteratedLines = emptyMap(),
            )
        }
        lyricsJob = scope.launch {
            val matches = try {
                lyricsSources.lookUp(track)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val effective = matches.ifEmpty {
                val sample = fallbackSource.lyrics(track)
                if (sample != null) listOf(LyricsMatch(fallbackSource.id, sample)) else emptyList()
            }
            val top = effective.firstOrNull()?.lyrics ?: Lyrics.Empty
            _state.update { it.copy(lyricsLoading = false, lyricsMatches = effective) }
            applyLyrics(top)
        }
    }

    private fun applyLyrics(lyrics: Lyrics) {
        val transliterated = LinkedHashMap<Int, String>()
        lyrics.lines.forEachIndexed { index, line ->
            if (LyricsTransliterator.hasTransliterableScript(line.text)) {
                val roman = LyricsTransliterator.transliterateLine(line.text)
                if (!roman.isNullOrBlank()) {
                    transliterated[index] = roman
                }
            }
        }
        _state.update {
            it.copy(
                lyrics = lyrics,
                transliteratedLines = transliterated,
            )
        }
    }

    // --- Equalizer, Speed/Pitch, Volume, Sleep Timer ---

    fun setEqualiserEnabled(enabled: Boolean) {
        updateSettings { s -> s.copy(equaliser = s.equaliser.copy(enabled = enabled)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun selectEqualiserPreset(preset: EqualiserPreset) {
        updateSettings { s -> s.copy(equaliser = s.equaliser.withPreset(preset)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun setEqualiserBand(index: Int, db: Int) {
        if (index !in 0 until EqualiserSettings.BAND_COUNT) return
        updateSettings { s -> s.copy(equaliser = s.equaliser.withBand(index, db)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun setEqualiserPreamp(db: Int) {
        updateSettings { s -> s.copy(equaliser = s.equaliser.withPreamp(db)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun setEqualiserSpatialWidth(width: Float) {
        updateSettings { s -> s.copy(equaliser = s.equaliser.withSpatialWidth(width)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun setEqualiserBassWarmth(warmth: Float) {
        updateSettings { s -> s.copy(equaliser = s.equaliser.withBassWarmth(warmth)) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun resetEqualiser() {
        updateSettings { s -> s.copy(equaliser = s.equaliser.reset()) }
        audioBackend.setEqualiser(_state.value.settings.equaliser)
    }

    fun setPlaybackSpeed(speed: Float) {
        val updated = _state.value.tuning.withSpeed(speed)
        audioBackend.setTuning(updated)
        _state.update { current ->
            current.copy(
                tuning = updated,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = current.settings,
                    tuning = updated,
                    isBlending = current.mixTransition != null,
                ),
            )
        }
    }

    fun setPitchSemitones(semitones: Int) {
        val updated = _state.value.tuning.withSemitones(semitones)
        audioBackend.setTuning(updated)
        _state.update { current ->
            current.copy(
                tuning = updated,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = current.settings,
                    tuning = updated,
                    isBlending = current.mixTransition != null,
                ),
            )
        }
    }

    fun resetPlaybackTuning() {
        val default = PlaybackTuning()
        audioBackend.setTuning(default)
        _state.update { current ->
            current.copy(
                tuning = default,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = current.settings,
                    tuning = default,
                    isBlending = current.mixTransition != null,
                ),
            )
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        audioBackend.setVolume(clamped)
        if (clamped > 0f && _state.value.muted) {
            audioBackend.setMuted(false)
        }
        _state.update { it.copy(volume = clamped, muted = if (clamped > 0f) false else it.muted) }
        persistState()
    }

    fun toggleMute() {
        val next = !_state.value.muted
        audioBackend.setMuted(next)
        _state.update { it.copy(muted = next) }
    }

    fun startSleepTimer(minutes: Int) {
        if (minutes <= 0) {
            cancelSleepTimer()
            return
        }
        sleepTimerJob?.cancel()
        val totalSeconds = minutes * 60
        _state.update { it.copy(sleepTimerRemainingSeconds = totalSeconds) }
        showBanner("Sleep timer set for $minutes min")
        sleepTimerJob = scope.launch {
            var remaining = totalSeconds
            while (isActive && remaining > 0) {
                delay(1_000L)
                remaining -= 1
                _state.update { it.copy(sleepTimerRemainingSeconds = remaining) }
            }
            if (isActive && remaining <= 0) {
                audioBackend.pause()
                _state.update { it.copy(sleepTimerRemainingSeconds = null) }
                showBanner("Sleep timer paused playback")
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _state.update { it.copy(sleepTimerRemainingSeconds = null) }
    }

    // --- Library, Likes, Playlists, Stats & Backup ---

    fun toggleLike(track: Track) {
        _state.update { current ->
            val exists = track.id in current.likedTrackIds
            val nextList = if (exists) {
                likedAtMs.remove(track.id)
                current.likedTracks.filterNot { it.id == track.id }
            } else {
                likedAtMs[track.id] = clock()
                listOf(track) + current.likedTracks.filterNot { it.id == track.id }
            }
            current.copy(
                likedTracks = nextList,
                likedTrackIds = nextList.mapTo(LinkedHashSet()) { it.id },
            )
        }
        persistState()
    }

    fun toggleSaveAlbum(album: Album) {
        _state.update { current ->
            val exists = current.savedAlbums.any { it.id == album.id }
            val next = if (exists) current.savedAlbums.filterNot { it.id == album.id } else listOf(album) + current.savedAlbums
            current.copy(savedAlbums = next)
        }
        persistState()
    }

    fun toggleSaveArtist(artist: Artist) {
        _state.update { current ->
            val exists = current.savedArtists.any { it.id == artist.id }
            val next = if (exists) current.savedArtists.filterNot { it.id == artist.id } else listOf(artist) + current.savedArtists
            current.copy(savedArtists = next)
        }
        persistState()
    }

    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()): UserPlaylist {
        val cleanName = name.trim().ifBlank { "Untitled Playlist" }
        val created = UserPlaylist(id = nextPlaylistId++, name = cleanName, tracks = initialTracks)
        _state.update { current ->
            current.copy(
                userPlaylists = listOf(created) + current.userPlaylists,
                selectedPlaylistId = created.id,
            )
        }
        persistState()
        return created
    }

    fun addTrackToPlaylist(playlistId: Long, track: Track) {
        _state.update { current ->
            current.copy(
                userPlaylists = current.userPlaylists.map { pl ->
                    if (pl.id == playlistId) pl.copy(tracks = pl.tracks + track) else pl
                },
            )
        }
        val plName = _state.value.userPlaylists.firstOrNull { it.id == playlistId }?.name
        if (plName != null) showBanner("Added ${track.title} to $plName")
        persistState()
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackIndex: Int) {
        _state.update { current ->
            current.copy(
                userPlaylists = current.userPlaylists.map { pl ->
                    if (pl.id == playlistId && trackIndex in pl.tracks.indices) {
                        pl.copy(tracks = pl.tracks.toMutableList().apply { removeAt(trackIndex) })
                    } else {
                        pl
                    }
                },
            )
        }
        persistState()
    }

    fun deletePlaylist(playlistId: Long) {
        _state.update { current ->
            val remaining = current.userPlaylists.filterNot { it.id == playlistId }
            current.copy(
                userPlaylists = remaining,
                selectedPlaylistId = if (current.selectedPlaylistId == playlistId) remaining.firstOrNull()?.id else current.selectedPlaylistId,
            )
        }
        persistState()
    }

    fun selectStatsRange(range: StatsRange) {
        _state.update { current ->
            val nextStats = computeStats(current.playHistory, range)
            current.copy(
                statsRange = range,
                listeningStats = nextStats,
                sonicDna = computeSonicDna(nextStats, current.settings.equaliser),
            )
        }
    }

    fun recordListen(track: Track, listenedMs: Long) {
        if (_state.value.settings.pauseListeningHistory || listenedMs <= 0L) return
        val entry = Listen(track = track, startedAtMs = clock(), listenedMs = listenedMs)
        _state.update { current ->
            val updated = (current.playHistory + entry).takeLast(2_000)
            val nextStats = computeStats(updated, current.statsRange)
            current.copy(
                playHistory = updated,
                listeningStats = nextStats,
                sonicDna = computeSonicDna(nextStats, current.settings.equaliser),
            )
        }
        persistState()
    }

    fun exportBackup(target: Path): Result<DesktopBackupSummary> = runCatching {
        val summary = store.exportBackupToFile(target, snapshotData())
        showBanner("Exported backup (${summary.likedSongs} likes, ${summary.playlists} playlists)")
        summary
    }

    fun importBackup(source: Path): Result<DesktopBackupSummary> = runCatching {
        val imported = store.importBackupFromFile(source, snapshotData())
        val d = imported.data
        likedAtMs = d.likedAtMs.toMutableMap()
        nextPlaylistId = (d.playlists.maxOfOrNull { it.id } ?: 0L) + 1L
        audioBackend.setEqualiser(d.settings.equaliser)
        audioBackend.setPureBypass(d.settings.pureBypass)
        _state.update { current ->
            val nextStats = computeStats(d.playHistory, current.statsRange)
            current.copy(
                likedTracks = d.likedTracks,
                likedTrackIds = d.likedTrackIds,
                savedAlbums = d.savedAlbums,
                savedArtists = d.savedArtists,
                userPlaylists = d.playlists,
                selectedPlaylistId = d.playlists.firstOrNull()?.id,
                recentSearches = d.recentSearches,
                playHistory = d.playHistory,
                listeningStats = nextStats,
                sonicDna = computeSonicDna(nextStats, d.settings.equaliser),
                settings = d.settings,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = d.settings,
                    tuning = current.tuning,
                    isBlending = current.mixTransition != null,
                ),
                transliterationEnabled = d.transliterationEnabled,
                language = DesktopLanguage.fromCode(d.languageCode),
            )
        }
        persistState()
        showBanner("Restored ${imported.summary.likedSongs} likes & ${imported.summary.playlists} playlists")
        imported.summary
    }

    // --- Instant Local FuzzySearch + Live Search ---

    fun updateSearchQuery(query: String) {
        val local = runLocalFuzzySearch(query)
        _state.update {
            it.copy(
                searchQuery = query,
                localSearchResults = local,
                remoteSearchResults = if (query.isBlank()) SearchResults.empty() else it.remoteSearchResults,
            )
        }
        searchJob?.cancel()
        if (query.isBlank()) {
            _state.update { it.copy(searchLoading = false) }
            return
        }
        searchJob = scope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            executeRemoteSearch(query, _state.value.searchFilter, recordRecent = false)
        }
    }

    fun selectSearchFilter(filter: SearchFilter) {
        updateSettings { it.copy(searchFilter = filter) }
        _state.update { it.copy(searchFilter = filter) }
        val q = _state.value.searchQuery
        if (q.isNotBlank()) {
            searchJob?.cancel()
            searchJob = scope.launch { executeRemoteSearch(q, filter, recordRecent = false) }
        }
    }

    fun submitSearch(query: String = _state.value.searchQuery) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        val local = runLocalFuzzySearch(trimmed)
        _state.update { current ->
            val updatedRecent = (listOf(trimmed) + current.recentSearches.filterNot { it.equals(trimmed, ignoreCase = true) }).take(15)
            current.copy(
                searchQuery = trimmed,
                localSearchResults = local,
                recentSearches = updatedRecent,
                settings = current.settings.copy(recentSearches = updatedRecent),
            )
        }
        persistState()
        searchJob?.cancel()
        searchJob = scope.launch { executeRemoteSearch(trimmed, _state.value.searchFilter, recordRecent = true) }
    }

    fun clearRecentSearches() {
        _state.update {
            it.copy(
                recentSearches = emptyList(),
                settings = it.settings.copy(recentSearches = emptyList()),
            )
        }
        persistState()
    }

    private suspend fun executeRemoteSearch(query: String, filter: SearchFilter, recordRecent: Boolean) {
        _state.update { it.copy(searchLoading = true) }
        val remote = try {
            searchSource?.search(query, filter) ?: fallbackSource.search(query, filter)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fallbackSource.search(query, filter)
        }
        _state.update { current ->
            val nextRecent = if (recordRecent) {
                (listOf(query) + current.recentSearches.filterNot { it.equals(query, ignoreCase = true) }).take(15)
            } else {
                current.recentSearches
            }
            current.copy(
                searchLoading = false,
                remoteSearchResults = remote,
                recentSearches = nextRecent,
                catalogTracks = (remote.tracks + current.catalogTracks).distinctBy { it.id },
                catalogAlbums = (remote.albums + current.catalogAlbums).distinctBy { it.id },
                catalogArtists = (remote.artists + current.catalogArtists).distinctBy { it.id },
                catalogPlaylists = (remote.playlists + current.catalogPlaylists).distinctBy { it.id },
            )
        }
    }

    private fun runLocalFuzzySearch(query: String): SearchResults {
        val q = query.trim()
        if (q.isEmpty()) return SearchResults.empty()
        val s = _state.value
        val allTracks = (s.likedTracks + s.queue.tracks + s.catalogTracks + s.userPlaylists.flatMap { it.tracks }).distinctBy { it.id }
        val allAlbums = (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }
        val allArtists = (s.savedArtists + s.catalogArtists).distinctBy { it.id }
        val allPlaylists = s.catalogPlaylists.distinctBy { it.id }

        val rankedTracks = FuzzySearch.rank(q, allTracks, 25) { listOf(it.title, it.artist, it.album) }
            .map { (matched) -> matched }
        val rankedAlbums = FuzzySearch.rank(q, allAlbums, 15) { listOf(it.title, it.artist) }
            .map { (matched) -> matched }
        val rankedArtists = FuzzySearch.rank(q, allArtists, 15) { listOf(it.name) }
            .map { (matched) -> matched }
        val rankedPlaylists = FuzzySearch.rank(q, allPlaylists, 15) { listOf(it.title, it.description, it.curator) }
            .map { (matched) -> matched }

        return SearchResults(
            query = q,
            tracks = rankedTracks,
            albums = rankedAlbums,
            artists = rankedArtists,
            playlists = rankedPlaylists,
        )
    }

    // --- Universal Command Palette (Cmd/Ctrl+K) ---

    fun openCommandPalette() {
        _state.update { it.copy(isCommandPaletteOpen = true, commandQuery = "") }
        refreshCommandPaletteResults("")
    }

    fun closeCommandPalette() {
        _state.update { it.copy(isCommandPaletteOpen = false, commandQuery = "") }
    }

    fun toggleCommandPalette() {
        if (_state.value.isCommandPaletteOpen) closeCommandPalette() else openCommandPalette()
    }

    fun updateCommandPaletteQuery(query: String) {
        _state.update { it.copy(commandQuery = query) }
        refreshCommandPaletteResults(query)
    }

    fun executeCommand(entry: CommandPaletteEntry) {
        closeCommandPalette()
        when (val action = entry.action) {
            is CommandAction.PlayTrack -> playTrack(action.track)
            is CommandAction.OpenAlbum -> {
                navigate(DesktopDestination.HOME)
                openAlbum(action.album)
            }
            is CommandAction.SearchArtist -> {
                navigate(DesktopDestination.SEARCH)
                submitSearch(action.artist.name)
            }
            is CommandAction.OpenPlaylist -> selectUserPlaylist(action.playlistId)
            is CommandAction.OpenCuratedPlaylist -> {
                navigate(DesktopDestination.HOME)
                openCuratedPlaylist(action.playlist)
            }
            is CommandAction.Navigate -> navigate(action.destination)
            is CommandAction.ApplyPalette -> selectPalette(action.palette)
            is CommandAction.SetDarkMode -> setDarkMode(action.mode)
            is CommandAction.SetLanguage -> setLanguage(action.language)
            is CommandAction.StartSleepTimer -> startSleepTimer(action.minutes)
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
        val candidates = buildCommandCandidates()
        val q = query.trim()
        val ranked = if (q.isEmpty()) {
            candidates.take(18)
        } else {
            FuzzySearch.rank(q, candidates, 24) { entry ->
                listOf(entry.title, entry.subtitle, entry.category.label)
            }.map { (matched) -> matched }
        }
        _state.update { it.copy(commandResults = ranked) }
    }

    private fun buildCommandCandidates(): List<CommandPaletteEntry> {
        val s = _state.value
        val list = mutableListOf<CommandPaletteEntry>()

        // Quick Actions
        list += CommandPaletteEntry(
            id = "act-signal-path",
            title = "Inspect 5-Node Photon Signal Path",
            subtitle = "Bit-transparent audio bus telemetry & Pure Bypass A/B",
            category = CommandCategory.ACTION,
            action = CommandAction.OpenSignalPath,
        )
        list += CommandPaletteEntry(
            id = "act-pure-bypass",
            title = if (s.settings.pureBypass) "Disable Pure Bypass (Restore DSP)" else "Enable Pure Bypass (Zero DSP)",
            subtitle = "Bypass lavfi EQ, Spatial Soundstage, and Analog Warmth",
            category = CommandCategory.ACTION,
            action = CommandAction.TogglePureBypass,
        )
        list += CommandPaletteEntry(
            id = "act-poster-studio",
            title = "Share Lyrics Poster Studio",
            subtitle = "Export 1080×1350 or 1080×1920 Liquid Glass, Vinyl, Editorial, or Neon PNG",
            category = CommandCategory.ACTION,
            action = CommandAction.OpenPosterStudio,
        )
        list += CommandPaletteEntry(
            id = "act-cinema",
            title = if (s.isCinemaStageOpen) "Exit Cinema Stage" else "Open Full-Screen Cinema Stage",
            subtitle = "Immersive artwork aurora & giant karaoke lyrics",
            category = CommandCategory.ACTION,
            shortcutHint = "F",
            action = CommandAction.ToggleCinemaStage,
        )
        list += CommandPaletteEntry(
            id = "act-translit",
            title = if (s.transliterationEnabled) "Disable Romanized Transliteration" else "Enable Romanized Transliteration",
            subtitle = "Offline multi-script lyric reading",
            category = CommandCategory.ACTION,
            action = CommandAction.ToggleTransliteration,
        )
        list += CommandPaletteEntry(
            id = "act-eq",
            title = "Open 10-Band Studio Equalizer",
            subtitle = "Adjust frequencies, preamp, and presets",
            category = CommandCategory.ACTION,
            shortcutHint = "E",
            action = CommandAction.Navigate(DesktopDestination.EQUALIZER),
        )
        list += CommandPaletteEntry(
            id = "act-shuffle",
            title = if (s.queue.shuffled) "Turn Off Queue Shuffle" else "Shuffle Play Queue",
            subtitle = "Preserves original queue order",
            category = CommandCategory.ACTION,
            shortcutHint = "S",
            action = CommandAction.ToggleShuffle,
        )
        list += CommandPaletteEntry(
            id = "act-dedupe",
            title = "Remove Duplicate Tracks from Queue",
            subtitle = "Clean repeated songs from Up Next",
            category = CommandCategory.ACTION,
            action = CommandAction.DedupeQueue,
        )
        list += CommandPaletteEntry(
            id = "act-save-queue",
            title = "Save Current Queue as Playlist",
            subtitle = "${s.queue.entries.size} tracks in queue",
            category = CommandCategory.ACTION,
            action = CommandAction.SaveQueueAsPlaylist,
        )
        list += CommandPaletteEntry(
            id = "act-panel",
            title = if (s.isRightPanelOpen) "Collapse Right Context Panel" else "Expand Right Context Panel",
            subtitle = "Lyrics, Up Next Queue, and Orbit Visualizer",
            category = CommandCategory.ACTION,
            shortcutHint = "L / Q",
            action = CommandAction.ToggleRightPanel,
        )
        list += CommandPaletteEntry(
            id = "act-amoled",
            title = if (s.settings.pureBlack) "Disable Pure Black AMOLED Mode" else "Enable Pure Black AMOLED Mode",
            subtitle = "True #000000 canvas for OLED monitors",
            category = CommandCategory.ACTION,
            action = CommandAction.TogglePureBlack,
        )
        list += CommandPaletteEntry(
            id = "act-sleep-15",
            title = "Sleep Timer: 15 Minutes",
            subtitle = "Smoothly pauses playback after countdown",
            category = CommandCategory.ACTION,
            action = CommandAction.StartSleepTimer(15),
        )
        list += CommandPaletteEntry(
            id = "act-sleep-30",
            title = "Sleep Timer: 30 Minutes",
            subtitle = "Smoothly pauses playback after countdown",
            category = CommandCategory.ACTION,
            action = CommandAction.StartSleepTimer(30),
        )

        // All 7 Sitara Palettes
        Palette.entries.forEach { palette ->
            list += CommandPaletteEntry(
                id = "pal-${palette.name}",
                title = "Switch Palette: ${palette.label}",
                subtitle = "${palette.accent.label} accent · ${palette.tone.name.lowercase()} surface",
                category = CommandCategory.ACTION,
                action = CommandAction.ApplyPalette(palette),
            )
        }

        // Theme & Language & Navigation
        list += CommandPaletteEntry("theme-dark", "Switch to Dark Theme", "Star & Orbit obsidian", CommandCategory.ACTION, action = CommandAction.SetDarkMode(DarkMode.DARK))
        list += CommandPaletteEntry("theme-light", "Switch to Light Theme", "Warm stone daylight", CommandCategory.ACTION, action = CommandAction.SetDarkMode(DarkMode.LIGHT))
        list += CommandPaletteEntry("lang-en", "Switch Language: English", "Interface language", CommandCategory.ACTION, action = CommandAction.SetLanguage(DesktopLanguage.ENGLISH))
        list += CommandPaletteEntry("lang-bn", "Switch Language: বাংলা (Bengali)", "ইন্টারফেস ভাষা", CommandCategory.ACTION, action = CommandAction.SetLanguage(DesktopLanguage.BENGALI))
        list += CommandPaletteEntry("nav-home", "Go to Home", "Quick picks, albums & moods", CommandCategory.ACTION, action = CommandAction.Navigate(DesktopDestination.HOME))
        list += CommandPaletteEntry("nav-search", "Go to Search", "Fuzzy local & YouTube Music search", CommandCategory.ACTION, action = CommandAction.Navigate(DesktopDestination.SEARCH))
        list += CommandPaletteEntry("nav-library", "Go to Library", "Liked songs, albums & stats", CommandCategory.ACTION, action = CommandAction.Navigate(DesktopDestination.LIBRARY))
        list += CommandPaletteEntry("nav-settings", "Go to Settings", "Palettes, audio & keyboard shortcuts", CommandCategory.ACTION, action = CommandAction.Navigate(DesktopDestination.SETTINGS))

        // Tracks, Albums, Artists, Playlists
        val allTracks = (s.likedTracks + s.queue.tracks + s.catalogTracks).distinctBy { it.id }
        allTracks.forEach { track ->
            list += CommandPaletteEntry(
                id = "tr-${track.id}",
                title = track.title,
                subtitle = "${track.artist} · ${track.album}",
                category = CommandCategory.TRACK,
                action = CommandAction.PlayTrack(track),
            )
        }
        (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }.forEach { album ->
            list += CommandPaletteEntry(
                id = "al-${album.id}",
                title = album.title,
                subtitle = "Album · ${album.artist}",
                category = CommandCategory.ALBUM,
                action = CommandAction.OpenAlbum(album),
            )
        }
        (s.savedArtists + s.catalogArtists).distinctBy { it.id }.forEach { artist ->
            list += CommandPaletteEntry(
                id = "ar-${artist.id}",
                title = artist.name,
                subtitle = "Artist",
                category = CommandCategory.ARTIST,
                action = CommandAction.SearchArtist(artist),
            )
        }
        s.userPlaylists.forEach { pl ->
            list += CommandPaletteEntry(
                id = "upl-${pl.id}",
                title = pl.name,
                subtitle = "Your playlist · ${pl.tracks.size} songs",
                category = CommandCategory.PLAYLIST,
                action = CommandAction.OpenPlaylist(pl.id),
            )
        }
        s.catalogPlaylists.forEach { pl ->
            list += CommandPaletteEntry(
                id = "cpl-${pl.id}",
                title = pl.title,
                subtitle = pl.description.ifBlank { "Curated playlist" },
                category = CommandCategory.PLAYLIST,
                action = CommandAction.OpenCuratedPlaylist(pl),
            )
        }
        return list
    }

    // --- Settings & Appearance ---

    fun selectPalette(palette: Palette) {
        updateSettings { it.copy(accent = palette.accent, surfaceTone = palette.tone) }
        showBanner("Palette: ${palette.label}")
    }

    fun setAccentColor(accent: AccentColor) {
        updateSettings { it.copy(accent = accent) }
    }

    fun setDarkMode(mode: DarkMode) {
        updateSettings { it.copy(darkMode = mode) }
    }

    fun setPureBlack(enabled: Boolean) {
        updateSettings { it.copy(pureBlack = enabled) }
    }

    fun setArtworkColorsAcrossApp(enabled: Boolean) {
        updateSettings { it.copy(artworkColorsAcrossApp = enabled) }
    }

    fun setAudioQuality(quality: AudioQuality) {
        updateSettings { it.copy(wifiQuality = quality) }
    }

    fun setCrossfadeSeconds(seconds: Int) {
        updateSettings { it.copy(crossfadeSeconds = seconds.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS)) }
    }

    fun setAutomix(enabled: Boolean) {
        updateSettings { it.copy(automix = enabled) }
    }

    fun setReducedMotion(enabled: Boolean) {
        updateSettings { it.copy(reducedMotion = enabled) }
    }

    fun setLanguage(language: DesktopLanguage) {
        _state.update { it.copy(language = language) }
        persistState()
    }

    fun dismissBanner() {
        bannerJob?.cancel()
        _state.update { it.copy(statusBanner = null) }
    }

    /** Persists state and cleanly stops background playback processes on window exit. */
    fun shutdown() {
        recordCurrentTrackListenIfMeaningful()
        persistState()
        sleepTimerJob?.cancel()
        crossfadeInJob?.cancel()
        lyricsJob?.cancel()
        searchJob?.cancel()
        playbackLoadJob?.cancel()
        audioBackend.release()
    }

    private fun updateSettings(transform: (SitaraSettings) -> SitaraSettings) {
        _state.update { current ->
            val next = transform(current.settings)
            current.copy(
                settings = next,
                signalPath = DesktopSignalPathBuilder.build(
                    streamFormat = current.streamFormat,
                    backendKind = current.backendKind,
                    settings = next,
                    tuning = current.tuning,
                    isBlending = current.mixTransition != null,
                ),
                sonicDna = computeSonicDna(current.listeningStats, next.equaliser),
            )
        }
        persistState()
    }

    private fun showBanner(message: String) {
        bannerJob?.cancel()
        _state.update { it.copy(statusBanner = message) }
        bannerJob = scope.launch {
            delay(3_200L)
            _state.update { if (it.statusBanner == message) it.copy(statusBanner = null) else it }
        }
    }

    private fun recordCurrentTrackListenIfMeaningful(completed: Boolean = false) {
        val track = _state.value.currentTrack ?: return
        val elapsed = if (completed) {
            track.durationMs
        } else if (currentTrackPlayStartMs > 0L) {
            (clock() - currentTrackPlayStartMs).coerceIn(0L, track.durationMs.coerceAtLeast(0L))
        } else {
            0L
        }
        if (elapsed >= MIN_LISTEN_RECORD_MS) {
            recordListen(track, elapsed)
        }
        currentTrackPlayStartMs = 0L
    }

    private fun computeStats(history: List<Listen>, range: StatsRange): ListeningStats {
        val cutoff = range.startMs(clock(), zoneId, DayOfWeek.MONDAY)
        val filtered = history.filter { it.startedAtMs >= cutoff }
        if (filtered.isEmpty()) {
            return ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })
        }
        val totals = filtered.groupBy { it.track.id }.values.map { group ->
            val latest = group.maxBy { it.startedAtMs }
            SongTotal(
                track = latest.track,
                plays = group.size,
                listenedMs = group.sumOf { it.listenedMs },
                lastPlayedAt = latest.startedAtMs,
            )
        }
        val timed = filtered.map { TimedListen(it.startedAtMs, it.listenedMs) }
        return ListeningStats.of(totals, timed, zoneId)
    }

    private fun snapshotData(): DesktopAppData {
        val s = _state.value
        return DesktopAppData(
            likedTracks = s.likedTracks,
            likedAtMs = likedAtMs.toMap(),
            savedAlbums = s.savedAlbums,
            savedArtists = s.savedArtists,
            playlists = s.userPlaylists,
            recentSearches = s.recentSearches,
            playHistory = s.playHistory,
            settings = s.settings,
            transliterationEnabled = s.transliterationEnabled,
            languageCode = s.language.code,
            volume = s.volume,
            savedQueue = s.queue.toSavedQueue(s.positionMs),
        )
    }

    private fun persistState() {
        try {
            store.save(snapshotData())
        } catch (_: IOException) {
            // Disk errors must never crash playback.
        }
    }

    private fun extractTracksFromHome(page: HomePage): List<Track> =
        page.shelves.flatMap(HomeShelf::items).mapNotNull { (it as? HomeItem.Song)?.track }.distinctBy { it.id }

    private fun extractAlbumsFromHome(page: HomePage): List<Album> =
        page.shelves.flatMap(HomeShelf::items).mapNotNull { (it as? HomeItem.AlbumCard)?.album }.distinctBy { it.id }

    private fun extractArtistsFromHome(page: HomePage): List<Artist> =
        page.shelves.flatMap(HomeShelf::items).mapNotNull { (it as? HomeItem.ArtistCard)?.artist }.distinctBy { it.id }

    private fun extractPlaylistsFromHome(page: HomePage): List<Playlist> =
        page.shelves.flatMap(HomeShelf::items).mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist }.distinctBy { it.id }

    private fun mimeToCodec(mime: String): String = when {
        mime.contains("opus", ignoreCase = true) -> "Opus"
        mime.contains("mp4", ignoreCase = true) || mime.contains("aac", ignoreCase = true) -> "AAC"
        mime.contains("flac", ignoreCase = true) -> "FLAC"
        mime.contains("mpeg", ignoreCase = true) -> "MP3"
        else -> "Audio"
    }

    companion object {
        private const val RESTART_THRESHOLD_MS = 3_000L
        private const val SEARCH_DEBOUNCE_MS = 280L
        private const val MIN_LISTEN_RECORD_MS = 10_000L
        private const val CROSSFADE_HANDOVER_MS = 250L
        private val newPipeInstalled = AtomicBoolean(false)

        /** Production factory connecting live YouTube Music, LRCLIB, KuGou, and offline sample fallback. */
        fun createLive(
            scope: CoroutineScope,
            store: DesktopStore = DesktopStore(),
        ): DesktopController {
            if (newPipeInstalled.compareAndSet(false, true)) {
                runCatching { installNewPipe() }
            }
            val yt = YouTubeMusicSource()
            val fake = FakeMusicSource()
            val initialSettings = store.load().settings
            val qualityHolder = MutableStateFlow(initialSettings.wifiQuality)
            val resolver = FallbackStreamResolver(
                listOf(
                    youTubeStreamResolver {
                        when (val q = qualityHolder.value) {
                            AudioQuality.AUTO -> AudioQuality.HIGH
                            else -> q
                        }
                    },
                    fake,
                ),
            )
            val lyricsProviders = listOf(
                lrclibLyrics(InMemoryLyricsCache()),
                kugouLyrics(InMemoryLyricsCache()),
                yt.lyricsProvider(InMemoryLyricsCache()),
                fake,
            )
            val controller = DesktopController(
                scope = scope,
                store = store,
                audioBackend = DesktopAudioBridge.create(scope),
                homeFeedSource = yt,
                searchSource = yt,
                moodsSource = yt,
                browseSource = yt,
                radioSource = yt,
                streamResolver = resolver,
                lyricsProviders = lyricsProviders,
                fallbackSource = fake,
            )
            scope.launch {
                controller.state.collect { qualityHolder.value = it.settings.wifiQuality }
            }
            return controller
        }
    }
}
