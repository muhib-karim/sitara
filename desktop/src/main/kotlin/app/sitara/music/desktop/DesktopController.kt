package app.sitara.music.desktop

import app.sitara.music.core.common.FuzzySearch
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LoopRange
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
import app.sitara.music.core.model.SurfaceMaterial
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
import kotlin.math.abs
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

data class DesktopQueue(val entries: List<DesktopQueueEntry> = emptyList(), val currentIndex: Int = -1, val repeatMode: RepeatMode = RepeatMode.OFF, val shuffled: Boolean = false, val originalOrder: List<DesktopQueueEntry> = emptyList(), val nextUid: Long = 1L) {
    val currentEntry: DesktopQueueEntry? get() = entries.getOrNull(currentIndex); val currentTrack: Track? get() = currentEntry?.track
    val tracks: List<Track> get() = entries.map { it.track }; val upNextEntries: List<DesktopQueueEntry> get() = if (currentIndex < 0) entries else entries.drop(currentIndex + 1)
    private fun part(list: List<DesktopQueueEntry>, rnd: Random) = list.partition { it.fromRadio }.let { (r, o) -> o.shuffled(rnd) + r.shuffled(rnd) }
    private fun List<DesktopQueueEntry>.ins(after: Int, e: DesktopQueueEntry, radio: Boolean) = toMutableList().apply { val tail = if (after < 0) 0 else drop(after + 1).takeLastWhile { it.fromRadio }.size; add(if (radio) size else size - tail, e) }
    fun setTracks(tracks: List<Track>, startIndex: Int = 0) = if (tracks.isEmpty()) copy(entries = emptyList(), currentIndex = -1, shuffled = false, originalOrder = emptyList()) else tracks.mapIndexed { i, t -> DesktopQueueEntry(nextUid + i, t) }.let { c -> copy(entries = c, currentIndex = startIndex.coerceIn(0, c.lastIndex), shuffled = false, originalOrder = emptyList(), nextUid = nextUid + c.size) }
    fun addLast(track: Track, fromRadio: Boolean = false) = DesktopQueueEntry(nextUid, track, fromRadio).let { e -> copy(entries = entries.ins(currentIndex, e, fromRadio), currentIndex = currentIndex.coerceAtLeast(0), originalOrder = if (shuffled) originalOrder.ins(-1, e, fromRadio) else originalOrder, nextUid = nextUid + 1) }
    fun addNext(track: Track): DesktopQueue { if (currentIndex < 0) return addLast(track); val e = DesktopQueueEntry(nextUid, track); val orig = if (shuffled) originalOrder.toMutableList().apply { add(originalOrder.indexOfFirst { it.uid == currentEntry?.uid }.let { if (it < 0) size else it + 1 }, e) } else originalOrder; return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, e) }, originalOrder = orig, nextUid = nextUid + 1) }
    fun toggleShuffle(random: Random = Random.Default): DesktopQueue { val now = currentEntry ?: return this; if (shuffled) { val r = originalOrder.ifEmpty { entries }; return copy(entries = r, currentIndex = r.indexOfFirst { it.uid == now.uid }.coerceAtLeast(0), shuffled = false, originalOrder = emptyList()) }; return copy(entries = listOf(now) + part(entries.filterIndexed { i, _ -> i != currentIndex }, random), currentIndex = 0, shuffled = true, originalOrder = entries) }
    fun shuffleUpNext(random: Random = Random.Default) = if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) this else copy(entries = entries.take(currentIndex + 1) + part(entries.drop(currentIndex + 1), random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    fun sortUpNextHarmonically(): DesktopQueue { if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) return this; val pool = entries.drop(currentIndex + 1).toMutableList(); val out = ArrayList<DesktopQueueEntry>(pool.size); var a = entries[currentIndex].track.id.hashCode(); while (pool.isNotEmpty()) { val ak = DesktopAutoMixMath.camelotForSeed(a); val ab = DesktopAutoMixMath.estimateBpm(a); val bi = pool.indices.minByOrNull { i -> pool[i].track.id.hashCode().let { s -> DesktopAutoMixMath.harmonicDistance(ak, DesktopAutoMixMath.camelotForSeed(s)) * 100 + abs(ab - DesktopAutoMixMath.estimateBpm(s)) } } ?: 0; a = pool.removeAt(bi).also(out::add).track.id.hashCode() }; return copy(entries = entries.take(currentIndex + 1) + out, shuffled = false, originalOrder = emptyList()) }
    fun dedupeUpNext(): Pair<DesktopQueue, Int> { if (currentIndex < 0) return this to 0; val seen = HashSet<String>().apply { currentTrack?.id?.let(::add) }; val kept = ArrayList<DesktopQueueEntry>(entries.size); val rem = HashSet<Long>(); entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else rem += e.uid }; return if (rem.isEmpty()) this to 0 else copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in rem }) to rem.size }
    fun move(from: Int, to: Int): DesktopQueue { if (from !in entries.indices || to !in entries.indices || from == to) return this; val l = entries.toMutableList().apply { add(to, removeAt(from)) }; return copy(entries = l, currentIndex = when { currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1; from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex }) }
    fun removeAt(index: Int): DesktopQueue { if (index !in entries.indices) return this; val rem = entries[index]; val l = entries.toMutableList().apply { removeAt(index) }; return copy(entries = l, currentIndex = when { l.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(l.lastIndex); else -> currentIndex }, originalOrder = originalOrder.filterNot { it.uid == rem.uid }) }
    fun next(automatic: Boolean) = when { entries.isEmpty() -> this to false; automatic && repeatMode == RepeatMode.ONE -> this to true; currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1) to true; repeatMode == RepeatMode.ALL -> copy(currentIndex = 0) to true; else -> this to false }
    fun previous() = when { entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1); repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex); else -> copy(currentIndex = 0) }
    fun jumpTo(index: Int) = if (index in entries.indices) copy(currentIndex = index) else this
    fun toSavedQueue(positionMs: Long): SavedQueue? = if (entries.isEmpty() || currentIndex < 0) null else SavedQueue(tracks, currentIndex, positionMs, repeatMode, if (shuffled && originalOrder.size == entries.size) entries.withIndex().associate { (i, e) -> e.uid to i }.let { m -> originalOrder.mapNotNull { m[it.uid] }.takeIf { it.size == entries.size } } else null)
}

data class DesktopCollectionView(val title: String, val subtitle: String, val artwork: Artwork, val tracks: List<Track>)
enum class CommandCategory(val label: String) { ACTION("Action"), TRACK("Song"), ALBUM("Album"), ARTIST("Artist"), PLAYLIST("Playlist") }
data class CommandPaletteEntry(val id: String, val title: String, val subtitle: String, val category: CommandCategory, val shortcutHint: String? = null, val action: CommandAction)

sealed interface CommandAction {
    data class PlayTrack(val track: Track) : CommandAction; data class OpenAlbum(val album: Album) : CommandAction
    data class SearchArtist(val artist: Artist) : CommandAction; data class OpenPlaylist(val playlistId: Long) : CommandAction
    data class OpenCuratedPlaylist(val playlist: Playlist) : CommandAction; data class Navigate(val destination: DesktopDestination) : CommandAction
    data class ApplyPalette(val palette: Palette) : CommandAction; data class Run(val id: String, val block: DesktopController.() -> Unit) : CommandAction
}

data class DesktopMixTransition(val outgoingTitle: String, val incomingTitle: String, val blend: AutomixBlend, val progress: Float, val outgoingGain: Float, val incomingGain: Float, val remainingMs: Long, val fromCamelot: String = "8A", val toCamelot: String = "9A")
private val EMPTY_STATS = ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })

data class DesktopUiState(
    val destination: DesktopDestination = DesktopDestination.HOME, val librarySection: LibrarySection = LibrarySection.LIKED,
    val rightPanelTab: RightPanelTab = RightPanelTab.LYRICS, val isRightPanelOpen: Boolean = true,
    val isCinemaStageOpen: Boolean = false, val isTvModeOpen: Boolean = false, val isSignalPathOpen: Boolean = false, val isPosterStudioOpen: Boolean = false,
    val isCommandPaletteOpen: Boolean = false, val commandQuery: String = "", val commandResults: List<CommandPaletteEntry> = emptyList(),
    val resolverStatus: ResolverStatus = ResolverStatus.CONNECTING, val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val streamFormat: StreamFormat? = null, val signalPath: AudioSignalPath = DesktopSignalPathBuilder.build(null, AudioBackendKind.SIMULATION, SitaraSettings(darkMode = DarkMode.DARK), PlaybackTuning()),
    val mixTransition: DesktopMixTransition? = null, val currentCamelotKey: String? = null, val loopRange: LoopRange? = null, val pendingLoopStartMs: Long? = null,
    val homePage: HomePage = HomePage(emptyList(), emptyList(), null), val moodSections: List<MoodSection> = emptyList(), val selectedMoodChip: MoodChip? = null, val homeLoading: Boolean = true,
    val catalogTracks: List<Track> = emptyList(), val catalogAlbums: List<Album> = emptyList(), val catalogArtists: List<Artist> = emptyList(), val catalogPlaylists: List<Playlist> = emptyList(),
    val openCollection: DesktopCollectionView? = null, val searchQuery: String = "", val searchFilter: SearchFilter = SearchFilter.SONGS, val searchLoading: Boolean = false,
    val localSearchResults: SearchResults = SearchResults.empty(), val remoteSearchResults: SearchResults = SearchResults.empty(), val recentSearches: List<String> = emptyList(),
    val queue: DesktopQueue = DesktopQueue(), val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Float = 0.85f, val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(), val lyrics: Lyrics = Lyrics.Empty, val lyricsMatches: List<LyricsMatch> = emptyList(), val lyricsLoading: Boolean = false,
    val transliterationEnabled: Boolean = true, val transliteratedLines: Map<Int, String> = emptyMap(),
    val likedTracks: List<Track> = emptyList(), val savedAlbums: List<Album> = emptyList(), val savedArtists: List<Artist> = emptyList(), val userPlaylists: List<UserPlaylist> = emptyList(),
    val selectedPlaylistId: Long? = null, val playHistory: List<Listen> = emptyList(), val statsRange: StatsRange = StatsRange.ALL_TIME,
    val listeningStats: ListeningStats = EMPTY_STATS, val sonicDna: SonicDna = computeSonicDna(EMPTY_STATS), val sleepTimerRemainingSeconds: Int? = null,
    val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK), val language: DesktopLanguage = DesktopLanguage.ENGLISH, val statusBanner: String? = null,
    val autoEqProfile: AutoEqProfile = AutoEqProfile.OFF, val sponsorBlockEnabled: Boolean = true, val discordRpcEnabled: Boolean = false,
    val sponsorSegments: List<SponsorBlockSegment> = emptyList(), val lufsEstimate: Float = -16.2f, val headroomDb: Float = 6.8f,
) {
    val currentTrack: Track? get() = queue.currentTrack; val activePalette: Palette? get() = Palette.of(settings.accent, settings.surfaceTone); val likedTrackIds: Set<String> by lazy { likedTracks.mapTo(LinkedHashSet()) { it.id } }
}

class DesktopController(
    private val scope: CoroutineScope, private val store: DesktopStore = DesktopStore(), val audioBackend: DesktopAudioBackend = DesktopAudioBridge.create(scope),
    private val homeFeedSource: HomeFeedSource? = null, private val searchSource: SearchSource? = null, private val moodsSource: MoodsSource? = null,
    private val browseSource: BrowseSource? = null, private val radioSource: RadioSource? = null, private val streamResolver: StreamResolver? = null,
    lyricsProviders: List<LyricsProvider>? = null, private val fallbackSource: FakeMusicSource = FakeMusicSource(),
    private val clock: () -> Long = System::currentTimeMillis, private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val sponsorBlockClient: DesktopSponsorBlockClient = DesktopSponsorBlockClient(),
    private val discordRpc: DesktopDiscordRpc? = DesktopDiscordRpc(),
) {
    private val lyricsChoices = ConcurrentHashMap<String, String>()
    private val lyricsSources = LyricsSources(lyricsProviders ?: listOf(fallbackSource), object : LyricsChoices { override suspend fun get(trackId: String) = lyricsChoices[trackId]; override suspend fun put(trackId: String, providerId: String) { lyricsChoices[trackId] = providerId } })
    private val _state = MutableStateFlow(DesktopUiState(backendKind = audioBackend.kind)); val state: StateFlow<DesktopUiState> = _state.asStateFlow(); val spectrum: StateFlow<FloatArray> get() = audioBackend.spectrum
    private var likedAtMs: MutableMap<String, Long> = LinkedHashMap(); private var nextPlaylistId = 1L; private val jobs = ConcurrentHashMap<String, Job>()
    private var playStartMs = 0L; private var handoverTrackId: String? = null
    private val skippedSponsorKeys = ConcurrentHashMap.newKeySet<String>()
    private var lastRpcKey: String = ""

    init { applyAppData(store.load(), true); observeAudio(); bootstrapCatalog() }

    private fun launchSingle(key: String, block: suspend CoroutineScope.() -> Unit) { jobs.remove(key)?.cancel(); jobs[key] = scope.launch(block = block) }
    private fun camelotFor(t: Track?) = t?.let { DesktopAutoMixMath.camelotForSeed(it.id.hashCode()) }
    private fun DesktopUiState.withSignalPath(format: StreamFormat? = streamFormat, backend: AudioBackendKind = backendKind, cfg: SitaraSettings = settings, tune: PlaybackTuning = tuning, blending: Boolean = mixTransition != null, camelot: String? = currentCamelotKey ?: camelotFor(currentTrack), autoEq: AutoEqProfile = autoEqProfile) = DesktopSignalPathBuilder.build(format, backend, cfg, tune, blending, camelot, autoEq = autoEq)
    private fun DesktopUiState.withStats(history: List<Listen> = playHistory, range: StatsRange = statsRange, eq: EqualiserSettings = settings.equaliser) = computeStats(history, range).let { s -> copy(playHistory = history, statsRange = range, listeningStats = s, sonicDna = computeSonicDna(s, eq)) }

    private fun applyAppData(d: DesktopAppData, restore: Boolean) {
        likedAtMs = d.likedAtMs.toMutableMap(); nextPlaylistId = (d.playlists.maxOfOrNull { it.id } ?: 0L) + 1L
        if (restore) audioBackend.setVolume(d.volume)
        audioBackend.setEqualiser(d.settings.equaliser); audioBackend.setAutoEqProfile(d.autoEqProfile); audioBackend.setPureBypass(d.settings.pureBypass); audioBackend.setVocalCut(d.settings.vocalCut); audioBackend.setCrossfeed(d.settings.crossfeed)
        val rq = if (restore) d.savedQueue?.let { s -> val b = DesktopQueue(repeatMode = s.repeatMode).setTracks(s.tracks, s.currentIndex); val o = s.unshuffledOrder; if (o != null && o.size == b.entries.size && o.all { it in b.entries.indices }) b.copy(shuffled = true, originalOrder = o.map { b.entries[it] }) else b } ?: DesktopQueue() else null
        _state.update { cur ->
            val q = rq ?: cur.queue; val key = camelotFor(q.currentTrack)
            cur.withStats(d.playHistory, if (restore) StatsRange.ALL_TIME else cur.statsRange, d.settings.equaliser).copy(likedTracks = d.likedTracks, savedAlbums = d.savedAlbums, savedArtists = d.savedArtists, userPlaylists = d.playlists, selectedPlaylistId = d.playlists.firstOrNull()?.id, recentSearches = d.recentSearches, settings = d.settings, autoEqProfile = d.autoEqProfile, sponsorBlockEnabled = d.sponsorBlockEnabled, discordRpcEnabled = d.discordRpcEnabled, currentCamelotKey = key, signalPath = cur.withSignalPath(backend = audioBackend.kind, cfg = d.settings, blending = if (restore) false else cur.mixTransition != null, camelot = key, autoEq = d.autoEqProfile), transliterationEnabled = d.transliterationEnabled, language = DesktopLanguage.fromCode(d.languageCode), volume = if (restore) d.volume else cur.volume, queue = q, positionMs = if (restore) d.savedQueue?.positionMs ?: 0L else cur.positionMs, durationMs = if (restore) q.currentTrack?.durationMs ?: 0L else cur.durationMs, searchFilter = if (restore) d.settings.searchFilter else cur.searchFilter)
        }
        if (restore) rq?.currentTrack?.let { loadLyrics(it); loadSponsorSegments(it) }
    }

    private fun observeAudio() {
        scope.launch {
            audioBackend.telemetry.collect { t ->
                val cur = _state.value
                val loop = cur.loopRange
                if (t.isPlaying && loop != null && t.positionMs >= loop.endMs) { audioBackend.seekTo(loop.startMs); return@collect }
                if (t.isPlaying && cur.sponsorBlockEnabled && cur.sponsorSegments.isNotEmpty()) {
                    val seg = SponsorBlockParser.findSkipSegment(cur.sponsorSegments, t.positionMs, skippedSponsorKeys)
                    if (seg != null) {
                        skippedSponsorKeys += SponsorBlockParser.segmentKey(seg)
                        audioBackend.seekTo(seg.endMs)
                        showBanner("Skipped ${seg.category} · SponsorBlock")
                        return@collect
                    }
                }
                val (lufs, headroom) = DesktopAudioFilterBuilder.estimateLufsAndHeadroom(cur.settings.equaliser, cur.autoEqProfile, cur.settings.pureBypass, spectrum.value, t.isPlaying)
                _state.update { c -> c.copy(isPlaying = t.isPlaying, positionMs = t.positionMs, durationMs = if (t.durationMs > 0L) t.durationMs else c.durationMs, volume = t.volume, muted = t.muted, tuning = t.tuning, backendKind = t.backendKind, lufsEstimate = lufs, headroomDb = headroom, signalPath = c.withSignalPath(backend = t.backendKind, tune = t.tuning)) }
                syncDiscordPresence(t.isPlaying, t.positionMs, if (t.durationMs > 0L) t.durationMs else cur.durationMs)
                evalAutoMix(t)
            }
        }
        scope.launch { audioBackend.onTrackEnded.collect { cancelFade(); _state.value.queue.next(true).let { (u, p) -> transitionQueue(u, shouldPlay = p, completed = true) } } }
    }

    private fun evalAutoMix(t: AudioPlaybackTelemetry) {
        val cur = _state.value; val tr = cur.currentTrack ?: return; val win = DesktopAutoMixMath.effectiveWindowMs(cur.settings.automix, cur.settings.crossfadeSeconds); val fading = jobs["crossfade"]?.isActive == true
        if (!t.isPlaying || cur.settings.pureBypass || win <= 0L) { if (cur.mixTransition != null && !fading) clearMix(); return }
        if (t.durationMs <= win + 2_000L) return
        val next = peekNext(cur.queue) ?: return; val rem = t.durationMs - t.positionMs
        if (rem in 1L..win) {
            val p = (1f - rem.toFloat() / win).coerceIn(0f, 1f); val (og, ig) = DesktopAutoMixMath.equalPowerGains(p); if (!fading) audioBackend.setCrossfadeGain(og)
            val blend = DesktopAutoMixMath.planBlend(tr.id.hashCode(), next.id.hashCode(), win); val fk = DesktopAutoMixMath.camelotForSeed(tr.id.hashCode()); val tk = DesktopAutoMixMath.camelotForSeed(next.id.hashCode())
            updateMix(DesktopMixTransition(tr.title, next.title, blend, p, og, ig, rem, fk, tk))
            if (rem <= 250L && handoverTrackId != tr.id) { handoverTrackId = tr.id; beginFadeRamp(tr, next, blend, fk, tk, (win / 2L).coerceIn(1_200L, 4_000L)) }
        } else if (rem > win && cur.mixTransition != null && !fading) {
            clearMix()
        }
    }

    private fun beginFadeRamp(out: Track, inc: Track, blend: AutomixBlend, fk: String, tk: String, rampMs: Long) {
        recordListenIfMeaningful(true); val (u, ok) = _state.value.queue.next(true); if (!ok) return
        _state.update { it.copy(queue = u, currentCamelotKey = camelotFor(u.currentTrack)) }; val next = u.currentTrack ?: inc; startPlayback(next, 0L, true)
        launchSingle("crossfade") { val dt = (rampMs / 16).coerceAtLeast(30L); for (i in 1..16) { val p = 0.5f + 0.5f * (i / 16f); val (og, ig) = DesktopAutoMixMath.equalPowerGains(p); audioBackend.setCrossfadeGain(ig); updateMix(DesktopMixTransition(out.title, next.title, blend, p, og, ig, ((16 - i) * dt).coerceAtLeast(0L), fk, tk)); delay(dt) }; clearMix() }
        persistState()
    }

    private fun peekNext(q: DesktopQueue) = when { q.entries.isEmpty() || q.repeatMode == RepeatMode.ONE -> null; q.currentIndex in 0 until q.entries.lastIndex -> q.entries[q.currentIndex + 1].track; q.repeatMode == RepeatMode.ALL && q.entries.size > 1 -> q.entries.first().track; else -> null }
    private fun updateMix(t: DesktopMixTransition?) = _state.update { it.copy(mixTransition = t, signalPath = it.withSignalPath(blending = t != null)) }
    private fun clearMix() { audioBackend.setCrossfadeGain(1f); if (_state.value.mixTransition != null) updateMix(null) }
    private fun cancelFade() { jobs.remove("crossfade")?.cancel(); handoverTrackId = null; clearMix() }

    private fun bootstrapCatalog() {
        scope.launch {
            val lib = fallbackSource.library(); val fbHome = fallbackSource.home(); val fbMoods = fallbackSource.moods()
            _state.update { cur -> val q = if (cur.queue.entries.isEmpty() && lib.likedTracks.isNotEmpty()) cur.queue.setTracks(SampleCatalog.tracks, 0) else cur.queue; val key = camelotFor(q.currentTrack); cur.copy(homePage = fbHome, moodSections = fbMoods, homeLoading = homeFeedSource != null, catalogTracks = SampleCatalog.tracks, catalogAlbums = lib.albums, catalogArtists = lib.artists, catalogPlaylists = lib.playlists, likedTracks = cur.likedTracks.ifEmpty { lib.likedTracks }, savedAlbums = cur.savedAlbums.ifEmpty { lib.albums.take(3) }, savedArtists = cur.savedArtists.ifEmpty { lib.artists.take(3) }, queue = q, currentCamelotKey = key, durationMs = if (cur.durationMs == 0L) q.currentTrack?.durationMs ?: 0L else cur.durationMs, signalPath = cur.withSignalPath(camelot = key), resolverStatus = if (homeFeedSource != null) ResolverStatus.CONNECTING else ResolverStatus.OFFLINE_DEMO) }
            _state.value.currentTrack?.takeIf { _state.value.lyrics.lines.isEmpty() }?.let(::loadLyrics); refreshCmds(_state.value.commandQuery)
            if (homeFeedSource == null) return@launch
            try {
                val live = homeFeedSource.home(); val moods = runCatching { moodsSource?.moods().orEmpty() }.getOrDefault(fbMoods); val items = live.shelves.flatMap(HomeShelf::items)
                _state.update { it.mergeCatalog(items.mapNotNull { i -> (i as? HomeItem.Song)?.track }, items.mapNotNull { i -> (i as? HomeItem.AlbumCard)?.album }, items.mapNotNull { i -> (i as? HomeItem.ArtistCard)?.artist }, items.mapNotNull { i -> (i as? HomeItem.PlaylistCard)?.playlist }).copy(homePage = live, moodSections = moods.ifEmpty { it.moodSections }, homeLoading = false, resolverStatus = ResolverStatus.LIVE_YOUTUBE) }; refreshCmds(_state.value.commandQuery)
            } catch (e: CancellationException) { throw e } catch (_: Exception) { _state.update { it.copy(homeLoading = false, resolverStatus = ResolverStatus.OFFLINE_DEMO) } }
        }
    }

    fun selectMoodChip(chip: MoodChip?) { val t = if (_state.value.selectedMoodChip?.params == chip?.params) null else chip; _state.update { it.copy(selectedMoodChip = t, homeLoading = true) }; scope.launch { val p = safeOrFallback({ homeFeedSource?.home(t) }) { fallbackSource.home(t) }; _state.update { it.mergeCatalog(p.shelves.flatMap(HomeShelf::items).mapNotNull { i -> (i as? HomeItem.Song)?.track }).copy(homePage = p, homeLoading = false) } } }
    fun navigate(destination: DesktopDestination) = _state.update { it.copy(destination = destination, openCollection = null) }; fun selectLibrarySection(section: LibrarySection) = _state.update { it.copy(librarySection = section, openCollection = null) }
    fun selectRightPanelTab(tab: RightPanelTab) = _state.update { it.copy(rightPanelTab = tab, isRightPanelOpen = true) }; fun toggleRightPanel() = _state.update { it.copy(isRightPanelOpen = !it.isRightPanelOpen) }
    fun setCinemaStageOpen(open: Boolean) = _state.update { it.copy(isCinemaStageOpen = open, isTvModeOpen = if (open) false else it.isTvModeOpen) }; fun toggleCinemaStage() = setCinemaStageOpen(!_state.value.isCinemaStageOpen)
    fun setTvModeOpen(open: Boolean) = _state.update { it.copy(isTvModeOpen = open, isCinemaStageOpen = if (open) false else it.isCinemaStageOpen, isCommandPaletteOpen = if (open) false else it.isCommandPaletteOpen, isSignalPathOpen = if (open) false else it.isSignalPathOpen, isPosterStudioOpen = if (open) false else it.isPosterStudioOpen) }; fun toggleTvMode() = setTvModeOpen(!_state.value.isTvModeOpen)
    fun openSignalPath() = _state.update { it.copy(isSignalPathOpen = true, isPosterStudioOpen = false) }; fun closeSignalPath() = _state.update { it.copy(isSignalPathOpen = false) }
    fun openPosterStudio() = _state.update { it.copy(isPosterStudioOpen = true, isSignalPathOpen = false) }; fun closePosterStudio() = _state.update { it.copy(isPosterStudioOpen = false) }
    fun closeCollection() = _state.update { it.copy(openCollection = null) }; fun selectUserPlaylist(id: Long) = _state.update { it.copy(destination = DesktopDestination.PLAYLISTS, selectedPlaylistId = id, openCollection = null) }
    fun setDemoStreamFormat(f: StreamFormat?) = _state.update { it.copy(streamFormat = f, signalPath = it.withSignalPath(format = f)) }; fun setDemoLyrics(lyrics: Lyrics) = applyLyrics(lyrics); fun setDemoMixTransition(t: DesktopMixTransition?) = updateMix(t); fun notifyBanner(m: String) = showBanner(m)
    fun togglePureBypass() = setPureBypass(!_state.value.settings.pureBypass); fun setPureBypass(enabled: Boolean) { updateSettings { it.copy(pureBypass = enabled) }; audioBackend.setPureBypass(enabled); showBanner(if (enabled) { cancelFade(); "Pure Bypass ON · Direct Signal Path" } else "Studio DSP Chain Restored") }
    fun openAlbum(album: Album) = openColAsync(album, album.tracks.isNotEmpty(), { runCatching { browseSource?.album(album.id) }.getOrNull() ?: fallbackSource.album(album.id) ?: album }) { DesktopCollectionView(it.title, listOfNotNull(it.artist, it.year?.toString()).joinToString(" · "), it.artwork, it.tracks) }
    fun openCuratedPlaylist(pl: Playlist) = openColAsync(pl, pl.tracks.isNotEmpty(), { runCatching { browseSource?.playlist(pl.id) }.getOrNull() ?: fallbackSource.playlist(pl.id) ?: pl }) { DesktopCollectionView(it.title, it.description.ifBlank { it.curator.ifBlank { "Playlist" } }, it.artwork, it.tracks) }
    private fun <T> openColAsync(init: T, hasTracks: Boolean, fetch: suspend () -> T, toView: (T) -> DesktopCollectionView) { if (hasTracks) _state.update { it.copy(openCollection = toView(init)) } else scope.launch { val v = toView(fetch()); _state.update { it.mergeCatalog(tracks = v.tracks).copy(openCollection = v) } } }

    fun playTrack(track: Track) = _state.value.queue.entries.indexOfFirst { it.track.id == track.id }.let { i -> if (i >= 0) jumpToQueueIndex(i) else playTracks(listOf(track) + _state.value.catalogTracks.filter { it.id != track.id }.take(12), 0) }
    fun playTracks(tracks: List<Track>, startIndex: Int = 0) { if (tracks.isNotEmpty()) transitionQueue(_state.value.queue.setTracks(tracks, startIndex), mergeTracks = tracks) }
    fun togglePlayPause() = if (_state.value.isPlaying) pause() else resume(); fun pause() { cancelFade(); audioBackend.pause(); persistState() }
    fun resume() { val s = _state.value; val t = s.currentTrack ?: s.catalogTracks.firstOrNull()?.also(::playTrack) ?: return; if (audioBackend.telemetry.value.activeStreamUrl != null) audioBackend.resume() else startPlayback(t, s.positionMs) }
    fun next() = _state.value.queue.next(false).let { (u, m) -> transitionQueue(u, shouldPlay = m, pauseWhenStopped = !m) }; fun previous(forcePrevious: Boolean = false) = with(_state.value) { if (!forcePrevious && positionMs > 3_000L) seekTo(0L) else transitionQueue(queue.previous()) }
    fun seekTo(positionMs: Long) { cancelFade(); val t = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L)); audioBackend.seekTo(t); _state.update { it.copy(positionMs = t) } }
    fun seekBy(deltaMs: Long) = seekTo(_state.value.positionMs + deltaMs); fun jumpToQueueIndex(index: Int) { _state.value.queue.takeIf { index in it.entries.indices }?.let { transitionQueue(it.jumpTo(index)) } }
    fun toggleShuffle(random: Random = Random.Default) = mutateQueue { it.toggleShuffle(random) }; fun shuffleUpNext(random: Random = Random.Default) { mutateQueue { it.shuffleUpNext(random) }; showBanner("Shuffled Up Next") }
    fun sortQueueHarmonically() { mutateQueue { it.sortUpNextHarmonically() }; showBanner("Queue ordered by Camelot & BPM") }; fun setRepeatMode(mode: RepeatMode) = mutateQueue { it.copy(repeatMode = mode) }
    fun cycleRepeatMode() = setRepeatMode(when (_state.value.queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF })
    fun playNext(track: Track) { mutateQueue { it.addNext(track) }; showBanner("Playing next: ${track.title}") }; fun addToQueue(track: Track) { mutateQueue { it.addLast(track) }; showBanner("Added to queue: ${track.title}") }
    fun moveQueueItem(fromIndex: Int, toIndex: Int) = mutateQueue { it.move(fromIndex, toIndex) }
    fun removeFromQueue(index: Int) { val b = _state.value.queue; val u = b.removeAt(index); _state.update { it.copy(queue = u) }; if (index == b.currentIndex) u.currentTrack?.let { startPlayback(it, 0L) } ?: audioBackend.stop(); persistState() }
    fun dedupeQueue(): Int = _state.value.queue.dedupeUpNext().let { (u, r) -> _state.update { it.copy(queue = u) }; showBanner(if (r > 0) { persistState(); "Removed $r duplicate track${if (r == 1) "" else "s"}" } else "Queue has no duplicates"); r }
    fun saveQueueAsPlaylist(name: String): UserPlaylist? = _state.value.queue.tracks.takeIf { it.isNotEmpty() }?.let { t -> val n = name.trim().ifBlank { "Queue Mix ${clock() % 1000}" }; createPlaylist(n, t).also { showBanner("Saved ${t.size} songs to \"$n\"") } }
    fun startRadio(seed: Track) = scope.launch { val ex = _state.value.queue.tracks.mapTo(HashSet()) { it.id }; val r = safeOrFallback({ radioSource?.radio(seed, ex) }) { fallbackSource.radio(seed, ex) }.orEmpty().ifEmpty { _state.value.catalogTracks.filter { it.id != seed.id && it.id !in ex }.take(10) }; if (r.isEmpty()) return@launch; _state.update { c -> val b = if (c.queue.currentTrack?.id == seed.id) c.queue else c.queue.setTracks(listOf(seed), 0); c.copy(queue = r.fold(b) { q, t -> q.addLast(t, true) }) }; if (_state.value.currentTrack?.id == seed.id && !_state.value.isPlaying) startPlayback(seed, 0L); showBanner("Radio started from ${seed.title} (+${r.size} tracks)"); persistState() }
    fun setLoopPointA(ms: Long = _state.value.positionMs) { val a = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1_000L) - 200L); val e = _state.value.loopRange?.endMs?.takeIf { it > a + 200L }; _state.update { it.copy(pendingLoopStartMs = if (e == null) a else null, loopRange = e?.let { LoopRange(a, it) }) } }
    fun setLoopPointB(ms: Long = _state.value.positionMs) { val c = _state.value; val a = (c.pendingLoopStartMs ?: c.loopRange?.startMs ?: 0L).coerceAtLeast(0L); val b = ms.coerceIn(a + 250L, c.durationMs.coerceAtLeast(a + 250L)); _state.update { it.copy(loopRange = LoopRange(a, b), pendingLoopStartMs = null) } }
    fun setLoopRange(range: LoopRange?) = _state.update { it.copy(loopRange = range, pendingLoopStartMs = null) }; fun clearLoopRange() = setLoopRange(null)

    private fun transitionQueue(u: DesktopQueue, shouldPlay: Boolean = true, pauseWhenStopped: Boolean = false, completed: Boolean = false, mergeTracks: List<Track> = emptyList()) {
        recordListenIfMeaningful(completed); val key = camelotFor(u.currentTrack); _state.update { it.mergeCatalog(mergeTracks).copy(queue = u, loopRange = null, pendingLoopStartMs = null, currentCamelotKey = key, signalPath = it.withSignalPath(camelot = key)) }
        when { shouldPlay -> u.currentTrack?.let { startPlayback(it, 0L) }; pauseWhenStopped -> audioBackend.pause() }; persistState()
    }

    private fun startPlayback(track: Track, startMs: Long, preserveFade: Boolean = false) {
        if (!preserveFade) cancelFade(); playStartMs = clock(); val key = camelotFor(track); skippedSponsorKeys.clear()
        _state.update { it.copy(positionMs = startMs, durationMs = track.durationMs, streamFormat = null, sponsorSegments = emptyList(), currentCamelotKey = key, signalPath = it.withSignalPath(format = null, camelot = key)) }; loadLyrics(track); loadSponsorSegments(track)
        launchSingle("playback") { val res = safeOrFallback({ streamResolver?.resolve(track) }) { runCatching { fallbackSource.resolve(track) }.getOrNull() }; val f = res?.let { StreamFormat(it.codec ?: mimeToCodec(it.mimeType), it.bitrateKbps) }; _state.update { it.copy(streamFormat = f, signalPath = it.withSignalPath(format = f, camelot = key)) }; audioBackend.play(res?.url ?: "sitara://offline/${track.id}", track.durationMs.coerceAtLeast(1_000L), startMs, track.id.hashCode()) }
    }

    fun toggleTransliteration() = setTransliterationEnabled(!_state.value.transliterationEnabled); fun setTransliterationEnabled(v: Boolean) = updateAndPersist { it.copy(transliterationEnabled = v) }
    fun adjustLyricsOffset(deltaMs: Long) = updateSettings { it.copy(lyricsOffsetMs = (it.lyricsOffsetMs + deltaMs).coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)) }; fun resetLyricsOffset() = updateSettings { it.copy(lyricsOffsetMs = 0L) }
    fun seekToLyricLine(line: LyricsLine) = seekTo(LyricsCursor.seekPosition(line.startMs, _state.value.settings.lyricsOffsetMs)); fun activeLyricIndex(positionMs: Long = _state.value.positionMs) = LyricsCursor.activeLineIndex(_state.value.lyrics, LyricsCursor.offsetPosition(positionMs, _state.value.settings.lyricsOffsetMs))
    fun karaokeSweep(line: LyricsLine, positionMs: Long = _state.value.positionMs): KaraokeSweep = LyricsCursor.sweep(line, positionMs, _state.value.settings.lyricsOffsetMs)
    fun selectLyricsProvider(id: String) { _state.value.lyricsMatches.firstOrNull { it.providerId == id }?.let { m -> _state.value.currentTrack?.let { t -> scope.launch { lyricsSources.choose(t, id) } }; applyLyrics(m.lyrics) } }

    private fun loadLyrics(track: Track) { _state.update { it.copy(lyricsLoading = true, lyrics = Lyrics.Empty, lyricsMatches = emptyList(), transliteratedLines = emptyMap()) }; launchSingle("lyrics") { val m = safeOrFallback({ lyricsSources.lookUp(track) }) { emptyList() }.ifEmpty { fallbackSource.lyrics(track)?.let { listOf(LyricsMatch(fallbackSource.id, it)) }.orEmpty() }; _state.update { it.copy(lyricsLoading = false, lyricsMatches = m) }; applyLyrics(m.firstOrNull()?.lyrics ?: Lyrics.Empty) } }
    private fun applyLyrics(lyrics: Lyrics) = _state.update { c -> c.copy(lyrics = lyrics, transliteratedLines = buildMap { lyrics.lines.forEachIndexed { i, l -> if (LyricsTransliterator.hasTransliterableScript(l.text)) SitaraNativeCore.transliterate(l.text) { LyricsTransliterator.transliterateLine(l.text) }?.takeIf(String::isNotBlank)?.let { put(i, it) } } }) }
    private fun updateEq(f: (EqualiserSettings) -> EqualiserSettings) { updateSettings { it.copy(equaliser = f(it.equaliser)) }; audioBackend.setEqualiser(_state.value.settings.equaliser) }
    fun setEqualiserEnabled(enabled: Boolean) = updateEq { it.copy(enabled = enabled) }; fun selectEqualiserPreset(p: EqualiserPreset) = updateEq { it.withPreset(p) }
    fun setEqualiserBand(index: Int, db: Int) { if (index in 0 until EqualiserSettings.BAND_COUNT) updateEq { it.withBand(index, db) } }; fun setEqualiserPreamp(db: Int) = updateEq { it.withPreamp(db) }
    fun setEqualiserSpatialWidth(w: Float) = updateEq { it.withSpatialWidth(w) }; fun setEqualiserBassWarmth(w: Float) = updateEq { it.withBassWarmth(w) }; fun resetEqualiser() = updateEq { it.reset() }
    fun setAutoEqProfile(profile: AutoEqProfile) { audioBackend.setAutoEqProfile(profile); updateAndPersist { it.copy(autoEqProfile = profile, signalPath = it.withSignalPath(autoEq = profile)) }; showBanner("AutoEQ: ${profile.label}") }
    fun setSponsorBlockEnabled(enabled: Boolean) { updateAndPersist { it.copy(sponsorBlockEnabled = enabled) }; showBanner(if (enabled) "SponsorBlock auto-skip enabled" else "SponsorBlock auto-skip off") }
    fun setDiscordRpcEnabled(enabled: Boolean) { updateAndPersist { it.copy(discordRpcEnabled = enabled) }; lastRpcKey = ""; if (!enabled) discordRpc?.clearPresence() else syncDiscordPresence(_state.value.isPlaying, _state.value.positionMs, _state.value.durationMs); showBanner(if (enabled) "Discord Rich Presence enabled" else "Discord Rich Presence disabled") }
    private fun loadSponsorSegments(track: Track) { if (!_state.value.sponsorBlockEnabled) return; launchSingle("sponsor-${track.id}") { val segs = runCatching { sponsorBlockClient.fetchSegments(track.id) }.getOrDefault(emptyList()); if (_state.value.currentTrack?.id == track.id) _state.update { it.copy(sponsorSegments = segs) } } }
    private fun syncDiscordPresence(isPlaying: Boolean, posMs: Long, durMs: Long) { val st = _state.value; if (!st.discordRpcEnabled || discordRpc == null) return; val tr = st.currentTrack ?: return; val key = "${tr.id}:$isPlaying:${posMs / 15_000L}"; if (key == lastRpcKey) return; lastRpcKey = key; discordRpc.updatePresence(tr.title, tr.artist, tr.album, isPlaying, posMs, durMs) }
    private fun updateTuning(t: PlaybackTuning) { audioBackend.setTuning(t); _state.update { it.copy(tuning = t, signalPath = it.withSignalPath(tune = t)) } }
    fun setPlaybackSpeed(s: Float) = updateTuning(_state.value.tuning.withSpeed(s)); fun setPitchSemitones(st: Int) = updateTuning(_state.value.tuning.withSemitones(st)); fun resetPlaybackTuning() = updateTuning(PlaybackTuning())
    fun setVolume(volume: Float) { val c = volume.coerceIn(0f, 1f); audioBackend.setVolume(c); if (c > 0f && _state.value.muted) audioBackend.setMuted(false); updateAndPersist { it.copy(volume = c, muted = if (c > 0f) false else it.muted) } }
    fun toggleMute() { val next = !_state.value.muted; audioBackend.setMuted(next); _state.update { it.copy(muted = next) } }
    fun startSleepTimer(minutes: Int) { if (minutes <= 0) { cancelSleepTimer(); return }; val tot = minutes * 60; _state.update { it.copy(sleepTimerRemainingSeconds = tot) }; showBanner("Sleep timer set for $minutes min"); launchSingle("sleep") { var r = tot; while (isActive && r > 0) { delay(1_000L); r -= 1; _state.update { it.copy(sleepTimerRemainingSeconds = r) } }; if (isActive && r <= 0) { audioBackend.pause(); _state.update { it.copy(sleepTimerRemainingSeconds = null) }; showBanner("Sleep timer paused playback") } } }
    fun cancelSleepTimer() { jobs.remove("sleep")?.cancel(); _state.update { it.copy(sleepTimerRemainingSeconds = null) } }

    fun toggleLike(track: Track) = updateAndPersist { c -> c.copy(likedTracks = if (track.id in c.likedTrackIds) { likedAtMs.remove(track.id); c.likedTracks.filterNot { it.id == track.id } } else { likedAtMs[track.id] = clock(); listOf(track) + c.likedTracks.filterNot { it.id == track.id } }) }
    fun toggleSaveAlbum(album: Album) = updateAndPersist { it.copy(savedAlbums = toggleById(it.savedAlbums, album, Album::id)) }
    fun toggleSaveArtist(artist: Artist) = updateAndPersist { it.copy(savedArtists = toggleById(it.savedArtists, artist, Artist::id)) }
    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()) = UserPlaylist(nextPlaylistId++, name.trim().ifBlank { "Untitled Playlist" }, initialTracks).also { c -> updateAndPersist { it.copy(userPlaylists = listOf(c) + it.userPlaylists, selectedPlaylistId = c.id) } }
    fun addTrackToPlaylist(id: Long, track: Track) { updateAndPersist { c -> c.copy(userPlaylists = c.userPlaylists.map { if (it.id == id) it.copy(tracks = it.tracks + track) else it }) }; _state.value.userPlaylists.firstOrNull { it.id == id }?.let { showBanner("Added ${track.title} to ${it.name}") } }
    fun removeTrackFromPlaylist(id: Long, idx: Int) = updateAndPersist { c -> c.copy(userPlaylists = c.userPlaylists.map { pl -> if (pl.id == id && idx in pl.tracks.indices) pl.copy(tracks = pl.tracks.toMutableList().apply { removeAt(idx) }) else pl }) }
    fun deletePlaylist(id: Long) = updateAndPersist { c -> c.userPlaylists.filterNot { it.id == id }.let { r -> c.copy(userPlaylists = r, selectedPlaylistId = if (c.selectedPlaylistId == id) r.firstOrNull()?.id else c.selectedPlaylistId) } }
    fun selectStatsRange(range: StatsRange) = _state.update { it.withStats(range = range) }
    fun recordListen(track: Track, listenedMs: Long) { if (!_state.value.settings.pauseListeningHistory && listenedMs > 0L) updateAndPersist { it.withStats(history = (it.playHistory + Listen(track, clock(), listenedMs)).takeLast(2_000)) } }
    fun exportBackup(target: Path) = runCatching {
        store.exportBackupToFile(target, snapshotData()).also {
            val bn = _state.value.language == DesktopLanguage.BENGALI
            showBanner(if (bn) "ব্যাকআপ এক্সপোর্ট সম্পন্ন (${it.likedSongs} পছন্দ, ${it.playlists} প্লেলিস্ট)" else "Exported backup (${it.likedSongs} likes, ${it.playlists} playlists)")
        }
    }
    fun importBackup(source: Path) = runCatching {
        val imp = store.importBackupFromFile(source, snapshotData())
        applyAppData(imp.data, false)
        persistState()
        val bn = _state.value.language == DesktopLanguage.BENGALI
        showBanner(if (bn) "${imp.summary.likedSongs} পছন্দ ও ${imp.summary.playlists} প্লেলিস্ট পুনরুদ্ধার হয়েছে" else "Restored ${imp.summary.likedSongs} likes & ${imp.summary.playlists} playlists")
        imp.summary
    }

    fun updateSearchQuery(q: String) { _state.update { it.copy(searchQuery = q, localSearchResults = localSearch(q), remoteSearchResults = if (q.isBlank()) SearchResults.empty() else it.remoteSearchResults, searchLoading = if (q.isBlank()) false else it.searchLoading) }; jobs.remove("search")?.cancel(); if (q.isNotBlank()) launchSearch(q, _state.value.searchFilter, false, 280L) }
    fun selectSearchFilter(f: SearchFilter) { updateSettings { it.copy(searchFilter = f) }; _state.update { it.copy(searchFilter = f) }; _state.value.searchQuery.takeIf(String::isNotBlank)?.let { launchSearch(it, f, false) } }
    fun submitSearch(query: String = _state.value.searchQuery) { val q = query.trim().ifEmpty { return }; updateAndPersist { c -> val r = prependRecent(c.recentSearches, q); c.copy(searchQuery = q, localSearchResults = localSearch(q), recentSearches = r, settings = c.settings.copy(recentSearches = r)) }; launchSearch(q, _state.value.searchFilter, true) }
    fun clearRecentSearches() = updateAndPersist { it.copy(recentSearches = emptyList(), settings = it.settings.copy(recentSearches = emptyList())) }

    private fun launchSearch(q: String, f: SearchFilter, rec: Boolean, delayMs: Long = 0L) = launchSingle("search") { if (delayMs > 0L) delay(delayMs); _state.update { it.copy(searchLoading = true) }; val rem = safeOrFallback({ searchSource?.search(q, f) }) { fallbackSource.search(q, f) }; _state.update { c -> c.mergeCatalog(rem.tracks, rem.albums, rem.artists, rem.playlists).copy(searchLoading = false, remoteSearchResults = rem, recentSearches = if (rec) prependRecent(c.recentSearches, q) else c.recentSearches) } }
    private fun prependRecent(recent: List<String>, q: String) = (listOf(q) + recent.filterNot { it.equals(q, true) }).take(15)
    private fun <T> rankFuzzy(q: String, items: List<T>, limit: Int, fields: (T) -> List<String>) = FuzzySearch.rank(q, items, limit, fields).map { it.item }

    private fun localSearch(query: String): SearchResults {
        val q = query.trim().ifEmpty { return SearchResults.empty() }; val s = _state.value; val tracks = (s.likedTracks + s.queue.tracks + s.catalogTracks + s.userPlaylists.flatMap { it.tracks }).distinctBy { it.id }
        val ranked = tracks.mapNotNull { t -> SitaraNativeCore.searchScore(q, t.title, t.artist, t.album).takeIf { it > 0.14f }?.let { t to it } }.sortedByDescending { it.second }.take(25).map { it.first }.ifEmpty { rankFuzzy(q, tracks, 25) { listOf(it.title, it.artist, it.album) } }
        return SearchResults(q, ranked, rankFuzzy(q, (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }, 15) { listOf(it.title, it.artist) }, rankFuzzy(q, (s.savedArtists + s.catalogArtists).distinctBy { it.id }, 15) { listOf(it.name) }, rankFuzzy(q, s.catalogPlaylists.distinctBy { it.id }, 15) { listOf(it.title, it.description, it.curator) })
    }

    fun openCommandPalette() { _state.update { it.copy(isCommandPaletteOpen = true, commandQuery = "") }; refreshCmds("") }
    fun closeCommandPalette() = _state.update { it.copy(isCommandPaletteOpen = false, commandQuery = "") }; fun toggleCommandPalette() = if (_state.value.isCommandPaletteOpen) closeCommandPalette() else openCommandPalette()
    fun updateCommandPaletteQuery(q: String) { _state.update { it.copy(commandQuery = q) }; refreshCmds(q) }

    fun executeCommand(entry: CommandPaletteEntry) {
        closeCommandPalette()
        when (val a = entry.action) {
            is CommandAction.PlayTrack -> playTrack(a.track); is CommandAction.OpenAlbum -> { navigate(DesktopDestination.HOME); openAlbum(a.album) }
            is CommandAction.SearchArtist -> { navigate(DesktopDestination.SEARCH); submitSearch(a.artist.name) }; is CommandAction.OpenPlaylist -> selectUserPlaylist(a.playlistId)
            is CommandAction.OpenCuratedPlaylist -> { navigate(DesktopDestination.HOME); openCuratedPlaylist(a.playlist) }; is CommandAction.Navigate -> navigate(a.destination)
            is CommandAction.ApplyPalette -> selectPalette(a.palette); is CommandAction.Run -> a.block(this)
        }
    }

    private fun refreshCmds(q: String) { val c = buildCommands(); val qt = q.trim(); _state.update { it.copy(commandResults = if (qt.isEmpty()) c.take(18) else rankFuzzy(qt, c, 24) { e -> listOf(e.title, e.subtitle, e.category.label) }) } }

    private fun buildCommands() = buildList {
        val s = _state.value; fun act(id: String, t: String, sub: String, hint: String? = null, run: DesktopController.() -> Unit) = add(CommandPaletteEntry(id, t, sub, CommandCategory.ACTION, hint, CommandAction.Run(id, run)))
        listOf(
            Triple("act-sig", "Inspect 5-Node Photon Signal Path", "Audio bus telemetry & Pure Bypass A/B") to (null to { openSignalPath() }),
            Triple("act-pure", if (s.settings.pureBypass) "Disable Pure Bypass" else "Enable Pure Bypass", "Bypass EQ, Sing & Crossfeed") to (null to { togglePureBypass() }),
            Triple("act-poster", "Share Lyrics Poster Studio", "Export Hi-DPI Lyrics PNG") to (null to { openPosterStudio() }),
            Triple("act-cin", if (s.isCinemaStageOpen) "Exit Cinema Stage" else "Open Cinema Stage", "Artwork & karaoke lyrics") to ("F" to { toggleCinemaStage() }),
            Triple("act-tv", if (s.isTvModeOpen) "Exit TV / Big-Picture Mode" else "Open TV / Big-Picture Mode", "10-foot living-room controller interface") to ("F11" to { toggleTvMode() }),
            Triple("act-tr", if (s.transliterationEnabled) "Disable Romanized Lyrics" else "Enable Romanized Lyrics", "Offline transliteration") to (null to { toggleTransliteration() }),
            Triple("act-harm", "Harmonic Queue Order", "Reorder Up Next by Camelot key & BPM") to (null to { sortQueueHarmonically() }),
            Triple("act-shuf", if (s.queue.shuffled) "Turn Off Shuffle" else "Shuffle Play Queue", "Preserves queue order") to ("S" to { toggleShuffle() }),
            Triple("act-dedupe", "Deduplicate Queue", "Remove duplicates from Up Next") to (null to { dedupeQueue() }),
            Triple("act-saveq", "Save Queue as Playlist", "${s.queue.entries.size} tracks in queue") to (null to { saveQueueAsPlaylist("Saved Queue") }),
            Triple("act-panel", if (s.isRightPanelOpen) "Collapse Side Panel" else "Expand Side Panel", "Lyrics, Queue & Orbit") to ("L / Q" to { toggleRightPanel() }),
            Triple("act-sb", if (s.sponsorBlockEnabled) "Disable SponsorBlock Skip" else "Enable SponsorBlock Skip", "Skip intros, outros & sponsors") to (null to { setSponsorBlockEnabled(!s.sponsorBlockEnabled) }),
            Triple("act-rpc", if (s.discordRpcEnabled) "Disable Discord Rich Presence" else "Enable Discord Rich Presence", "Local discord-ipc presence") to (null to { setDiscordRpcEnabled(!s.discordRpcEnabled) }),
        ).forEach { (meta, op) -> act(meta.first, meta.second, meta.third, op.first) { op.second() } }
        AutoEqProfile.entries.forEach { p -> act("autoeq-${p.name}", "AutoEQ: ${p.label}", "Headphone target compensation") { setAutoEqProfile(p) } }
        SurfaceMaterial.entries.forEach { m -> act("mat-${m.name}", "Surface: ${m.label}", "Adaptive canvas & chrome optics") { setSurfaceMaterial(m) } }
        listOf(15, 30).forEach { m -> act("sleep-$m", "Sleep Timer: ${m}m", "Pause after countdown") { startSleepTimer(m) } }
        Palette.entries.forEach { p -> add(CommandPaletteEntry("pal-${p.name}", "Palette: ${p.label}", "${p.accent.label} · ${p.tone.name.lowercase()}", CommandCategory.ACTION, action = CommandAction.ApplyPalette(p))) }
        listOf(DarkMode.DARK to "Dark Obsidian", DarkMode.LIGHT to "Alabaster Light").forEach { (m, l) -> act("th-${m.name}", "Theme: $l", "Switch theme") { setDarkMode(m) } }
        DesktopLanguage.entries.forEach { l -> act("lang-${l.code}", "Language: ${l.nativeLabel}", "Interface language") { setLanguage(l) } }
        listOf(Triple("nav-home", "Go to Home", "Quick picks & shelves") to DesktopDestination.HOME, Triple("nav-search", "Go to Search", "Fuzzy & live search") to DesktopDestination.SEARCH, Triple("nav-eq", "Equalizer & DSP", "EQ, Sing & Crossfeed") to DesktopDestination.EQUALIZER, Triple("nav-lib", "Go to Library", "Likes & Sonic DNA") to DesktopDestination.LIBRARY, Triple("nav-set", "Go to Settings", "Appearance & backup") to DesktopDestination.SETTINGS).forEach { (m, d) -> add(CommandPaletteEntry(m.first, m.second, m.third, CommandCategory.ACTION, if (d == DesktopDestination.EQUALIZER) "E" else null, CommandAction.Navigate(d))) }
        (s.likedTracks + s.queue.tracks + s.catalogTracks).distinctBy { it.id }.forEach { add(CommandPaletteEntry("tr-${it.id}", it.title, "${it.artist} · ${it.album}", CommandCategory.TRACK, action = CommandAction.PlayTrack(it))) }
        (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }.forEach { add(CommandPaletteEntry("al-${it.id}", it.title, "Album · ${it.artist}", CommandCategory.ALBUM, action = CommandAction.OpenAlbum(it))) }
        (s.savedArtists + s.catalogArtists).distinctBy { it.id }.forEach { add(CommandPaletteEntry("ar-${it.id}", it.name, "Artist", CommandCategory.ARTIST, action = CommandAction.SearchArtist(it))) }
        s.userPlaylists.forEach { add(CommandPaletteEntry("upl-${it.id}", it.name, "Playlist · ${it.tracks.size} songs", CommandCategory.PLAYLIST, action = CommandAction.OpenPlaylist(it.id))) }
        s.catalogPlaylists.forEach { add(CommandPaletteEntry("cpl-${it.id}", it.title, it.description.ifBlank { "Curated playlist" }, CommandCategory.PLAYLIST, action = CommandAction.OpenCuratedPlaylist(it))) }
    }

    fun selectPalette(p: Palette) { updateSettings { it.copy(accent = p.accent, surfaceTone = p.tone) }; showBanner("Palette: ${p.label}") }; fun setAccentColor(a: AccentColor) = updateSettings { it.copy(accent = a) }
    fun setDarkMode(m: DarkMode) = updateSettings { it.copy(darkMode = m) }; fun setSurfaceMaterial(m: SurfaceMaterial) = updateSettings { it.copy(surfaceMaterial = m, pureBlack = m == SurfaceMaterial.PURE_OLED) }
    fun setPureBlack(on: Boolean) = updateSettings { it.copy(pureBlack = on, surfaceMaterial = when { on -> SurfaceMaterial.PURE_OLED; it.surfaceMaterial == SurfaceMaterial.PURE_OLED -> SurfaceMaterial.LIQUID_GLASS; else -> it.surfaceMaterial }) }
    fun setAmbientIntensity(v: Float) = updateSettings { it.copy(ambientIntensity = v.coerceIn(0.25f, 1.40f)) }
    fun setVocalCut(v: Float) = v.coerceIn(0f, 1f).let { c -> updateSettings { it.copy(vocalCut = c) }; audioBackend.setVocalCut(c) }
    fun setCrossfeed(m: CrossfeedMode) { updateSettings { it.copy(crossfeed = m) }; audioBackend.setCrossfeed(m) }; fun setArtworkColorsAcrossApp(v: Boolean) = updateSettings { it.copy(artworkColorsAcrossApp = v) }
    fun setAudioQuality(q: AudioQuality) = updateSettings { it.copy(wifiQuality = q) }; fun setCrossfadeSeconds(s: Int) = updateSettings { it.copy(crossfadeSeconds = s.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS)) }
    fun setAutomix(v: Boolean) = updateSettings { it.copy(automix = v) }; fun setReducedMotion(v: Boolean) = updateSettings { it.copy(reducedMotion = v) }
    fun setLanguage(l: DesktopLanguage) {
        jobs.remove("banner")?.cancel()
        updateAndPersist { it.copy(language = l, statusBanner = null) }
    }
    fun dismissBanner() { jobs.remove("banner")?.cancel(); _state.update { it.copy(statusBanner = null) } }
    fun shutdown() { recordListenIfMeaningful(); persistState(); jobs.values.forEach(Job::cancel); jobs.clear(); discordRpc?.clearPresence(); discordRpc?.close(); audioBackend.release() }

    private fun updateAndPersist(f: (DesktopUiState) -> DesktopUiState) { _state.update(f); persistState() }
    private fun mutateQueue(f: (DesktopQueue) -> DesktopQueue) = updateAndPersist { it.copy(queue = f(it.queue)) }
    private fun updateSettings(f: (SitaraSettings) -> SitaraSettings) = updateAndPersist { cur -> val next = f(cur.settings); cur.copy(settings = next, signalPath = cur.withSignalPath(cfg = next), sonicDna = computeSonicDna(cur.listeningStats, next.equaliser)) }
    private fun showBanner(msg: String) { _state.update { it.copy(statusBanner = msg) }; launchSingle("banner") { delay(3_200L); _state.update { if (it.statusBanner == msg) it.copy(statusBanner = null) else it } } }
    private fun recordListenIfMeaningful(completed: Boolean = false) { val t = _state.value.currentTrack ?: return; val e = when { completed -> t.durationMs; playStartMs > 0L -> (clock() - playStartMs).coerceIn(0L, t.durationMs.coerceAtLeast(0L)); else -> 0L }; if (e >= 10_000L) recordListen(t, e); playStartMs = 0L }
    private fun computeStats(history: List<Listen>, range: StatsRange): ListeningStats = history.filter { it.startedAtMs >= range.startMs(clock(), zoneId, DayOfWeek.MONDAY) }.takeIf { it.isNotEmpty() }?.let { f -> ListeningStats.of(f.groupBy { it.track.id }.values.map { g -> g.maxBy { it.startedAtMs }.let { SongTotal(it.track, g.size, g.sumOf { l -> l.listenedMs }, it.startedAtMs) } }, f.map { TimedListen(it.startedAtMs, it.listenedMs) }, zoneId) } ?: EMPTY_STATS
    private fun snapshotData() = with(_state.value) { DesktopAppData(likedTracks, likedAtMs.toMap(), savedAlbums, savedArtists, userPlaylists, recentSearches, playHistory, settings, transliterationEnabled, language.code, volume, queue.toSavedQueue(positionMs), autoEqProfile, sponsorBlockEnabled, discordRpcEnabled) }
    private fun persistState() = try { store.save(snapshotData()) } catch (_: IOException) {}
    private fun DesktopUiState.mergeCatalog(tracks: List<Track> = emptyList(), albums: List<Album> = emptyList(), artists: List<Artist> = emptyList(), playlists: List<Playlist> = emptyList()) = copy(catalogTracks = if (tracks.isEmpty()) catalogTracks else (tracks + catalogTracks).distinctBy { it.id }, catalogAlbums = if (albums.isEmpty()) catalogAlbums else (albums + catalogAlbums).distinctBy { it.id }, catalogArtists = if (artists.isEmpty()) catalogArtists else (artists + catalogArtists).distinctBy { it.id }, catalogPlaylists = if (playlists.isEmpty()) catalogPlaylists else (playlists + catalogPlaylists).distinctBy { it.id })
    private fun <T> toggleById(list: List<T>, item: T, idOf: (T) -> String) = if (list.any { idOf(it) == idOf(item) }) list.filterNot { idOf(it) == idOf(item) } else listOf(item) + list
    private suspend inline fun <T> safeOrFallback(primary: suspend () -> T?, fallback: suspend () -> T): T = try { primary() ?: fallback() } catch (e: CancellationException) { throw e } catch (_: Exception) { fallback() }
    private fun mimeToCodec(m: String) = when { m.contains("opus", true) -> "Opus"; m.contains("mp4", true) || m.contains("aac", true) -> "AAC"; m.contains("flac", true) -> "FLAC"; m.contains("mpeg", true) -> "MP3"; else -> "Audio" }

    companion object {
        private val newPipeInstalled = AtomicBoolean(false)
        fun createLive(scope: CoroutineScope, store: DesktopStore = DesktopStore()): DesktopController {
            if (newPipeInstalled.compareAndSet(false, true)) runCatching { installNewPipe() }
            val yt = YouTubeMusicSource(); val fake = FakeMusicSource(); val q = MutableStateFlow(store.load().settings.wifiQuality)
            val res = FallbackStreamResolver(listOf(youTubeStreamResolver { if (q.value == AudioQuality.AUTO) AudioQuality.HIGH else q.value }, fake))
            fun memCache() = object : LyricsCache { private val map = ConcurrentHashMap<String, CachedLyrics>(); override suspend fun get(trackId: String) = map[trackId]; override suspend fun put(trackId: String, lyrics: CachedLyrics) { map[trackId] = lyrics } }
            return DesktopController(scope, store, DesktopAudioBridge.create(scope), yt, yt, yt, yt, yt, res, listOf(lrclibLyrics(memCache()), kugouLyrics(memCache()), yt.lyricsProvider(memCache()), fake), fake).also { c -> scope.launch { c.state.collect { q.value = it.settings.wifiQuality } } }
        }
    }
}
