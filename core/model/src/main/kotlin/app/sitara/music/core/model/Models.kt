package app.sitara.music.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

data class Artwork(val colors: List<Int>, val imageUrl: String? = null) { init { require(colors.isNotEmpty()) { "Artwork needs at least one colour" } } }
data class Track(val id: String, val title: String, val artist: String, val album: String, val durationMs: Long, val artwork: Artwork, val explicit: Boolean = false, val artistId: String? = null)
data class Album(val id: String, val title: String, val artist: String, val year: Int?, val artwork: Artwork, val tracks: List<Track>, val artistId: String? = null)
data class Artist(val id: String, val name: String, val artwork: Artwork)
data class ArtistPage(val artist: Artist, val bannerUrl: String?, val topSongs: List<Track>, val releases: List<Album>)
data class Playlist(val id: String, val title: String, val description: String, val artwork: Artwork, val tracks: List<Track>, val curator: String = "")
data class Chart(val label: String, val tracks: List<Track>)
enum class SearchFilter(val label: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), PLAYLISTS("Playlists") }
data class SearchResults(val query: String, val tracks: List<Track>, val albums: List<Album>, val artists: List<Artist>, val playlists: List<Playlist> = emptyList()) {
    val isEmpty: Boolean get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()
    companion object { fun empty(query: String = "") = SearchResults(query, emptyList(), emptyList(), emptyList()) }
}
data class Library(val playlists: List<Playlist>, val albums: List<Album>, val artists: List<Artist>, val likedTracks: List<Track>)
data class PlaylistSummary(val id: Long, val name: String, val songCount: Int, val covers: List<Artwork>) { val artwork: Artwork? get() = covers.firstOrNull() }
data class UserPlaylist(val id: Long, val name: String, val tracks: List<Track>, val entryIds: List<Long> = tracks.indices.map { it.toLong() })
data class CollectionPreview(val kind: Kind, val id: String, val title: String, val subtitle: String, val artwork: Artwork) { enum class Kind { ALBUM, PLAYLIST, ARTIST, OWN_PLAYLIST } }
data class ShareTarget(val title: String, val subtitle: String, val link: String, val artwork: Artwork, val artist: Boolean = false)
private const val MUSIC = "https://music.youtube.com"
fun Track.shareTarget(): ShareTarget? = if (isLocal) null else ShareTarget(title, artist, "$MUSIC/watch?v=$id", artwork)
fun Album.shareTarget(): ShareTarget? = if (tracks.isNotEmpty() && tracks.all { it.isLocal }) null else playlistTarget(id, title, artist, artwork)
fun Playlist.shareTarget(): ShareTarget = playlistTarget(id, title, curator, artwork)
fun Artist.shareTarget(): ShareTarget = ShareTarget(name, "", "$MUSIC/channel/$id", artwork, artist = true)
private fun playlistTarget(id: String, title: String, subtitle: String, artwork: Artwork) = ShareTarget(title, subtitle, "$MUSIC/playlist?list=${id.removePrefix("VL")}", artwork)
fun CollectionPreview.shareTarget(): ShareTarget? = when (kind) {
    CollectionPreview.Kind.ALBUM, CollectionPreview.Kind.PLAYLIST -> playlistTarget(id, title, subtitle, artwork)
    CollectionPreview.Kind.ARTIST -> ShareTarget(title, subtitle, "$MUSIC/channel/$id", artwork, artist = true)
    CollectionPreview.Kind.OWN_PLAYLIST -> null
}
data class HomePage(val chips: List<MoodChip>, val shelves: List<HomeShelf>, val continuation: String?)
data class MoodChip(val title: String, val params: String, val selected: Boolean)
data class HomeShelf(val title: String, val strapline: String?, val layout: ShelfLayout, val items: List<HomeItem>, val more: ShelfLink? = null)
enum class ShelfLayout { SONG_ROWS, CAROUSEL }
sealed interface HomeItem {
    val id: String
    data class Song(val track: Track) : HomeItem { override val id: String get() = track.id }
    data class AlbumCard(val album: Album) : HomeItem { override val id: String get() = album.id }
    data class PlaylistCard(val playlist: Playlist) : HomeItem { override val id: String get() = playlist.id }
    data class ArtistCard(val artist: Artist) : HomeItem { override val id: String get() = artist.id }
}
sealed interface ShelfLink { data class ToPlaylist(val id: String) : ShelfLink; data class ToArtist(val id: String) : ShelfLink }
data class MoodSection(val title: String, val moods: List<Mood>)
data class Mood(val title: String, val colorArgb: Int, val params: String)

enum class LyricVoice { LEAD, OPPOSITE, BACKGROUND }
data class LyricsWord(val text: String, val startMs: Long, val endMs: Long)
data class LyricsLine(val startMs: Long, val endMs: Long, val text: String, val words: List<LyricsWord> = emptyList(), val voice: LyricVoice = LyricVoice.LEAD, val backgroundText: String? = null) { val isWordSynced: Boolean get() = words.isNotEmpty() }
data class LyricsSong(val title: String, val artist: String, val durationMs: Long)
data class Lyrics(val lines: List<LyricsLine>, val synced: Boolean, val source: String? = null, val licensor: String? = null, val matched: LyricsSong? = null) { companion object { val Empty = Lyrics(emptyList(), synced = false) } }
data class CachedLyrics(val synced: String?, val plain: String?, val fetchedAtMs: Long, val matched: LyricsSong? = null, val licensor: String? = null)
data class LyricsTranslation(val lines: List<String>, val fromLanguage: String?, val toLanguage: String)

private const val SHORTEST_SCROBBLE_MS = 30_000L; private const val SCROBBLE_AFTER_MS = 240_000L
enum class ScrobbleService(val label: String) { LISTENBRAINZ("ListenBrainz"), LASTFM("Last.fm") }
data class Scrobble(val trackId: String, val title: String, val artist: String, val album: String, val durationMs: Long, val startedAtMs: Long)
data class ScrobbleAccount(val service: ScrobbleService, val userName: String, val libraryOnly: Boolean = false, val signInNeeded: Boolean = false)
data class ScrobbleSetup(val paused: Boolean = false, val accounts: List<ScrobbleAccount> = emptyList())
fun scrobbleCounts(durationMs: Long, heardMs: Long) = durationMs > SHORTEST_SCROBBLE_MS && heardMs >= minOf(durationMs / 2, SCROBBLE_AFTER_MS)
fun Listen.toScrobble() = Scrobble(track.id, track.title, track.artist, track.album, track.durationMs, startedAtMs)
fun scrobbleTargets(listen: Listen, accounts: List<ScrobbleAccount>, paused: Boolean, inLibrary: Boolean): Set<ScrobbleService> =
    if (paused || !scrobbleCounts(listen.track.durationMs, listen.listenedMs)) emptySet() else accounts.filter { inLibrary || !it.libraryOnly }.mapTo(mutableSetOf()) { it.service }

data class SourceSong(val title: String, val artist: String, val album: String = "", val durationMs: Long? = null, val link: String? = null) { val label: String get() = listOf(artist, title).filter(String::isNotBlank).joinToString(" – ").ifEmpty { link.orEmpty() } }
data class SourceSongList(val name: String, val songs: List<SourceSong>, val truncated: Boolean = false)
data class SpotifyLink(val kind: Kind, val id: String) { enum class Kind { PLAYLIST, ALBUM } }
enum class MatchState { PENDING, MATCHED, UNCERTAIN, NOT_FOUND, SKIPPED }
data class ImportReviewRow(val position: Int, val source: SourceSong, val state: MatchState, val match: Track?, val candidates: List<Track>)
data class ImportJob(
    val id: Long, val name: String, val pending: Int, val matched: Int, val uncertain: Int, val notFound: Int, val skipped: Int,
    val updatesPlaylist: Boolean, val review: List<ImportReviewRow>, val fromSpotify: Boolean = false, val truncated: Boolean = false,
) { val total: Int get() = pending + matched + uncertain + notFound + skipped; val mayHaveMore: Boolean get() = fromSpotify && truncated }
const val SPOTIFY_PUBLIC_LIMIT = 100
enum class ImportProblem { LINK_NOT_RECOGNISED, PLAYLIST_UNAVAILABLE, OFFLINE, NOTHING_TO_IMPORT, FILE_UNREADABLE, FILE_TOO_LARGE, SPOTIFY_UNREADABLE, SPOTIFY_SONG_LINK }
data class ImportResult(val playlistId: Long, val name: String, val added: Int, val updated: Boolean, val mayHaveMore: Boolean = false)

data class EqualiserSettings(
    val enabled: Boolean = false, val bandsDb: List<Int> = List(BAND_COUNT) { 0 }, val preampDb: Int = 0,
    val useSystem: Boolean = false, val spatialWidth: Float = 0f, val bassWarmth: Float = 0f,
) {
    init {
        require(bandsDb.size == BAND_COUNT) { "expected $BAND_COUNT bands, got ${bandsDb.size}" }
        require(bandsDb.all { it in -MAX_GAIN_DB..MAX_GAIN_DB }) { "band gain out of range: $bandsDb" }
        require(preampDb in -MAX_GAIN_DB..MAX_GAIN_DB) { "preamp out of range: $preampDb" }
        require(spatialWidth.isFinite() && spatialWidth in 0f..1f) { "spatialWidth out of range: $spatialWidth" }
        require(bassWarmth.isFinite() && bassWarmth in 0f..1f) { "bassWarmth out of range: $bassWarmth" }
    }
    val isFlat: Boolean get() = !enabled || (preampDb == 0 && bandsDb.all { it == 0 } && spatialWidth == 0f && bassWarmth == 0f)
    val preset: EqualiserPreset? get() = EqualiserPreset.entries.firstOrNull { it.bandsDb == bandsDb && it.preampDb == preampDb }
    fun withPreset(preset: EqualiserPreset) = copy(enabled = true, bandsDb = preset.bandsDb, preampDb = preset.preampDb)
    fun withBand(index: Int, db: Int) = copy(enabled = true, bandsDb = bandsDb.toMutableList().apply { set(index, db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)) })
    fun withPreamp(db: Int) = copy(enabled = true, preampDb = db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB))
    fun withSpatialWidth(width: Float) = copy(enabled = true, spatialWidth = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f)
    fun withBassWarmth(warmth: Float) = copy(enabled = true, bassWarmth = if (warmth.isFinite()) warmth.coerceIn(0f, 1f) else 0f)
    fun reset() = copy(bandsDb = EqualiserPreset.FLAT.bandsDb, preampDb = 0, spatialWidth = 0f, bassWarmth = 0f)
    fun systemActive(systemAvailable: Boolean) = useSystem && systemAvailable
    fun builtIn(systemAvailable: Boolean) = if (systemActive(systemAvailable)) copy(enabled = false) else this
    companion object { const val BAND_COUNT = 10; const val MAX_GAIN_DB = 12; val BAND_CENTRES_HZ: List<Double> = List(BAND_COUNT) { 1_000.0 * 2.0.pow(it - 5) } }
}

enum class EqualiserPreset(val label: String, val bandsDb: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BASS_BOOST("Bass boost", listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0)),
    TREBLE_BOOST("Treble boost", listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6)),
    VOCAL("Vocal", listOf(-2, -2, -1, 1, 3, 4, 3, 1, 0, -1)),
    ROCK("Rock", listOf(4, 3, 1, -1, -2, -1, 1, 3, 4, 4)),
    POP("Pop", listOf(-1, 0, 2, 3, 4, 3, 1, 0, -1, -1)),
    CLASSICAL("Classical", listOf(3, 2, 1, 0, 0, 0, -1, 0, 2, 3)),
    ELECTRONIC("Electronic", listOf(5, 4, 1, 0, -2, 1, 0, 2, 4, 5)),
    ACOUSTIC("Acoustic", listOf(3, 2, 1, 1, 2, 2, 3, 3, 2, 1)),
    LATE_NIGHT("Late night", listOf(-4, -3, -1, 0, 1, 2, 2, 0, -2, -3)),
    ;

    val preampDb: Int get() = -maxOf(0, bandsDb.max())
}

enum class AutoEqProfile(val label: String, val bandsDb: List<Int>, val preampDb: Int) {
    HARMAN_REFERENCE("Harman Reference", listOf(3, 4, 2, 0, -1, 0, 2, 3, 2, 1), -4),
    AIRPODS_PRO_2("AirPods Pro 2", listOf(2, 1, -1, -2, 0, 1, 2, 3, 2, 3), -3),
    SONY_WH1000XM5("Sony WH-1000XM5", listOf(-4, -5, -4, -2, 1, 2, 3, 4, 2, 3), -4),
    SENNHEISER_HD600("Sennheiser HD 600", listOf(5, 4, 1, 0, -1, -1, -1, 0, 1, 2), -5),
    SENNHEISER_HD650("Sennheiser HD 650", listOf(5, 3, -1, -2, -1, 0, 2, 3, 2, 2), -5),
    MOONDROP_BLESSING_3("Moondrop Blessing 3", listOf(3, 2, 1, 0, 0, -1, -1, 1, 0, 1), -3),
    APPLE_EARPODS("Apple EarPods", listOf(6, 5, 2, -1, -2, -1, 1, 3, 4, 5), -6),
    STUDIO_MONITOR("Studio Monitor", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0),
    ;

    fun toEqualiserSettings(current: EqualiserSettings = EqualiserSettings()): EqualiserSettings = current.copy(enabled = true, bandsDb = bandsDb, preampDb = preampDb)
}

enum class AudioOutputRoute(val label: String) { USB_DAC("USB DAC"), WIRED_HEADPHONES("Wired Headphones"), BLUETOOTH_LDAC("Bluetooth LDAC"), BLUETOOTH_APTX("Bluetooth aptX"), BLUETOOTH_AAC("Bluetooth AAC"), SPEAKER("Built-in Speaker") }
object SongGain { const val MAX_TRIM_DB = 6 }
enum class SignalNodeKind { SOURCE, DECODER, FORMAT, DSP, OUTPUT }
enum class SignalNodeStatus { PURE, PROCESSED, ENHANCED, BYPASSED }
enum class BitExactVerdict { PURE_PASSTHROUGH, DSP_ACTIVE, OS_RESAMPLED, LOSSY_TRANSPORT }
data class SignalNode(val kind: SignalNodeKind, val title: String, val detail: String, val status: SignalNodeStatus = SignalNodeStatus.PURE, val activeBadges: List<String> = emptyList())
data class AudioSignalPath(
    val nodes: List<SignalNode>, val verdict: BitExactVerdict, val verdictReason: String, val pureBypass: Boolean = false,
    val outputGainDb: Float = 0f, val sampleRateHz: Int = 48_000, val channelCount: Int = 2, val bitDepthLabel: String = "32-bit float",
    val camelotKey: String? = null, val nativeEngine: String? = null, val outputRoute: AudioOutputRoute? = null, val bitExactHardware: Boolean = false,
) { val compactBadge: String get() = when { pureBypass || verdict == BitExactVerdict.PURE_PASSTHROUGH -> "PURE"; verdict == BitExactVerdict.DSP_ACTIVE -> "DSP"; else -> "MIX" } }

data class BeatGrid(val bpm: Double, val downbeatMs: Long, val confidence: Float) {
    val beatMs: Double get() = 60_000.0 / bpm; val barMs: Double get() = 4 * beatMs
    fun downbeatAtOrAfter(ms: Long) = (downbeatMs + ceil((ms - downbeatMs) / barMs - 1e-6) * barMs).toLong()
    fun downbeatAtOrBefore(ms: Long) = (downbeatMs + floor((ms - downbeatMs) / barMs + 1e-6) * barMs).toLong()
    fun beatPhase(ms: Double) = ((ms - downbeatMs) / beatMs).let { it - floor(it) }
}
data class SongBeats(val trackId: String, val intro: RegionBeats? = null, val outro: RegionBeats? = null)
data class RegionBeats(val grid: BeatGrid?, val loudnessDb: Float, val firstSoundMs: Long, val lastSoundMs: Long)
data class AutomixBlend(val fromBpm: Int, val toBpm: Int, val bars: Int)

enum class RepeatMode { OFF, ALL, ONE }
enum class DarkMode { SYSTEM, LIGHT, DARK }
enum class AccentColor(val label: String) { SAFFRON("Saffron"), ROSE("Rose"), VIOLET("Violet"), BLUE("Blue"), TEAL("Teal"), GREEN("Green"), ARTWORK("From artwork") }
enum class SurfaceTone { NEUTRAL, WARM, COOL, INK, GREEN }
enum class SurfaceMaterial(val label: String) { LIQUID_GLASS("Liquid Glass"), STUDIO_MINIMAL("Studio Minimal"), PURE_OLED("Pure OLED") }
enum class CrossfeedMode(val label: String, val strength: Float) { OFF("Off", 0f), NATURAL("Natural", 0.35f), STUDIO("Studio Monitor", 0.55f), OPEN_BACK("Open-Back", 0.72f) }
enum class SponsorCategory(val apiName: String, val label: String) { MUSIC_OFFTOPIC("music_offtopic", "Non-music"), INTRO("intro", "Intro"), OUTRO("outro", "Outro"), SPONSOR("sponsor", "Sponsor"), SELF_PROMO("selfpromo", "Self-promo"), INTERACTION("interaction", "Reminder") }
data class SponsorSegment(val startMs: Long, val endMs: Long, val category: SponsorCategory)
enum class PlayerArtStyle(val label: String) { FULL_BLEED("Full-bleed"), FLOATING_SLEEVE("Floating sleeve"), VINYL("Vinyl turntable") }
enum class Palette(val label: String, val accent: AccentColor, val tone: SurfaceTone) {
    SITARA("Sitara", AccentColor.SAFFRON, SurfaceTone.NEUTRAL),
    SAFFRON_DUSK("Saffron dusk", AccentColor.SAFFRON, SurfaceTone.WARM),
    LOTUS("Lotus", AccentColor.ROSE, SurfaceTone.WARM),
    INDIGO_INK("Indigo ink", AccentColor.VIOLET, SurfaceTone.INK),
    HARBOUR("Harbour", AccentColor.BLUE, SurfaceTone.COOL),
    MONSOON("Monsoon", AccentColor.TEAL, SurfaceTone.COOL),
    TEA_GARDEN("Tea garden", AccentColor.GREEN, SurfaceTone.GREEN),
    ;

    companion object { fun of(accent: AccentColor, tone: SurfaceTone): Palette? = entries.firstOrNull { it.accent == accent && it.tone == tone } }
}
enum class AudioQuality(val label: String) { AUTO("Auto"), HIGH("High"), NORMAL("Normal"), DATA_SAVER("Data saver") }
fun streamQuality(settings: SitaraSettings, onWifi: Boolean): AudioQuality = (if (onWifi) settings.wifiQuality else settings.mobileQuality).takeIf { it != AudioQuality.AUTO } ?: if (onWifi) AudioQuality.HIGH else AudioQuality.NORMAL
data class StreamFormat(val codec: String?, val bitrateKbps: Int) { val label: String? get() = codec?.takeIf { bitrateKbps > 0 }?.let { "$it · $bitrateKbps kbps" } }
enum class DownloadCap(val bytes: Long?) { OFF(null), GB2(2_000_000_000L), GB5(5_000_000_000L), GB10(10_000_000_000L), GB25(25_000_000_000L) }
data class LoopRange(val startMs: Long, val endMs: Long) { init { require(startMs >= 0L && endMs > startMs) } }
data class HarmonicKey(val camelot: String, val musical: String, val bpm: Int)
fun harmonicCompatibility(a: String, b: String): String {
    fun parse(raw: String): Pair<Int, Char>? { val s = raw.trim().uppercase(); if (s.length !in 2..3) return null; val l = s.last().takeIf { it == 'A' || it == 'B' } ?: return null; return (s.dropLast(1).toIntOrNull()?.takeIf { it in 1..12 } ?: return null) to l }
    val pa = parse(a) ?: return "Smooth Blend"; val pb = parse(b) ?: return "Smooth Blend"; val diff = abs(pa.first - pb.first)
    return when { pa.first == pb.first && pa.second == pb.second -> "Perfect Match"; pa.second == pb.second && (diff == 1 || diff == 11) -> "Energy Boost"; pa.first == pb.first && pa.second != pb.second -> "Relative Key"; else -> "Smooth Blend" }
}

data class SitaraSettings(
    val darkMode: DarkMode = DarkMode.SYSTEM, val pureBlack: Boolean = false, val dynamicColor: Boolean = true,
    val accent: AccentColor = AccentColor.SAFFRON, val artworkColorsAcrossApp: Boolean = false, val surfaceTone: SurfaceTone = SurfaceTone.NEUTRAL,
    val reducedMotion: Boolean = false, val crossfadeSeconds: Int = 0, val normalisation: Boolean = true,
    val targetLufs: Float = DEFAULT_TARGET_LUFS, val downloadOnWifiOnly: Boolean = true, val downloadCap: DownloadCap = DownloadCap.OFF,
    val downloadLikedSongs: Boolean = false, val skipSilence: Boolean = false, val automix: Boolean = false,
    val equaliser: EqualiserSettings = EqualiserSettings(), val searchFilter: SearchFilter = SearchFilter.SONGS, val recentSearches: List<String> = emptyList(),
    val libraryLayout: LibraryLayout = LibraryLayout.GRID, val librarySort: LibrarySort = LibrarySort.RECENTLY_ADDED, val pauseListeningHistory: Boolean = false,
    val wifiQuality: AudioQuality = AudioQuality.AUTO, val mobileQuality: AudioQuality = AudioQuality.AUTO, val translationLanguage: String? = null,
    val lyricsOffsetMs: Long = 0L, val ambientCanvas: Boolean = true, val waveformScrubber: Boolean = false,
    val showTransliteration: Boolean = false, val lanConnectEnabled: Boolean = false, val pureBypass: Boolean = false,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.LIQUID_GLASS, val ambientIntensity: Float = 0.75f,
    val vocalCut: Float = 0f, val crossfeed: CrossfeedMode = CrossfeedMode.OFF,
    val sponsorBlockEnabled: Boolean = true, val playerArtStyle: PlayerArtStyle = PlayerArtStyle.FULL_BLEED,
    val autoEqProfile: String? = null,
) {
    init { require(crossfadeSeconds in 0..MAX_CROSSFADE_SECONDS) { "crossfade out of range: $crossfadeSeconds" } }
    companion object { const val MAX_CROSSFADE_SECONDS = 12; const val DEFAULT_TARGET_LUFS = -14f; const val MAX_LYRICS_OFFSET_MS = 5_000L }
}

data class SavedQueue(val tracks: List<Track>, val currentIndex: Int, val positionMs: Long, val repeatMode: RepeatMode, val unshuffledOrder: List<Int>? = null)
data class PlaybackTuning(val speed: Float = 1f, val semitones: Int = 0) {
    init { require(speed in MIN_SPEED..MAX_SPEED) { "speed out of range: $speed" }; require(semitones in -MAX_SEMITONES..MAX_SEMITONES) { "pitch out of range: $semitones" } }
    val pitch: Float get() = 2.0.pow(semitones / 12.0).toFloat(); val isDefault: Boolean get() = this == PlaybackTuning()
    fun withSpeed(speed: Float) = copy(speed = ((speed * SPEED_STEPS_PER_UNIT).roundToInt().toFloat() / SPEED_STEPS_PER_UNIT).coerceIn(MIN_SPEED, MAX_SPEED))
    fun withSemitones(semitones: Int) = copy(semitones = semitones.coerceIn(-MAX_SEMITONES, MAX_SEMITONES))
    companion object { const val MIN_SPEED = 0.5f; const val MAX_SPEED = 2f; const val SPEED_STEPS_PER_UNIT = 20; const val MAX_SEMITONES = 6 }
}
enum class LibraryLayout { GRID, LIST }
enum class LibrarySort(val label: String) { RECENTLY_ADDED("Recently added"), RECENTLY_PLAYED("Recently played"), A_TO_Z("A to Z"), MOST_PLAYED("Most played") }
data class Listen(val track: Track, val startedAtMs: Long, val listenedMs: Long)
data class PlayCount(val trackId: String, val artistId: String?, val lastPlayedAt: Long, val plays: Int)

enum class DownloadState { WAITING, WAITING_FOR_WIFI, WAITING_FOR_NETWORK, DOWNLOADING, DOWNLOADED, FAILED }
data class SongDownload(val track: Track, val state: DownloadState, val percent: Int?, val bytes: Long, val startTimeMs: Long = 0)
data class DownloadBudget(val usedBytes: Long, val remove: List<SongDownload>) { val removeIds: List<String> get() = remove.map { it.track.id }; val removeBytes: Long get() = remove.sumOf { it.bytes }; val isNoop: Boolean get() = remove.isEmpty() }
fun evictionPlan(downloads: List<SongDownload>, capBytes: Long?, protectedTrackId: String? = null): DownloadBudget {
    val complete = downloads.filter { it.state == DownloadState.DOWNLOADED && it.bytes > 0 }; val used = complete.sumOf { it.bytes }
    if (capBytes == null || capBytes <= 0 || used <= capBytes) return DownloadBudget(used, emptyList()); var rem = used
    return DownloadBudget(used, buildList { for (d in complete.sortedWith(compareBy<SongDownload>({ it.startTimeMs }, { it.track.id }))) { if (rem <= capBytes) break; if (d.track.id != protectedTrackId) { add(d); rem -= d.bytes } } })
}
fun List<Track>.toDownload(states: Map<String, DownloadState>): List<Track> = filter { !it.isLocal && states[it.id].let { s -> s == null || s == DownloadState.FAILED } }.distinctBy { it.id }

sealed interface DownloadExport {
    data object Idle : DownloadExport; data class Working(val done: Int, val total: Int) : DownloadExport
    data class Done(val exported: Int, val withLyrics: Int, val untagged: Int, val skipped: Int, val failures: List<ExportFailure> = emptyList()) : DownloadExport
    data class Failed(val problem: ExportProblem) : DownloadExport
}
enum class ExportProblem { NOTHING_DOWNLOADED, FOLDER_UNWRITABLE }
data class ExportFailure(val title: String, val reason: ExportSkipReason)
enum class ExportSkipReason { INCOMPLETE, DAMAGED, UNSUPPORTED, TOO_LARGE }

private const val LOCAL_ID_PREFIX = "local:"; private const val TOP_FOLDER = "Phone storage"
fun localTrackId(uri: String): String = LOCAL_ID_PREFIX + uri
fun localUriOf(trackId: String): String? = trackId.takeIf { it.startsWith("${LOCAL_ID_PREFIX}content://") }?.removePrefix(LOCAL_ID_PREFIX)
val Track.localUri: String? get() = localUriOf(id); val Track.isLocal: Boolean get() = localUri != null

data class LocalSong(val track: Track, val folder: String?, val path: String, val trackNumber: Int?, val addedAt: Long)
data class LocalFolder(val uri: String, val name: String, val songCount: Int, val linked: Boolean)
data class LocalGroup(val key: String, val title: String, val subtitle: String, val artwork: Artwork, val songs: List<Track>, val addedAt: Long, val kind: Kind = Kind.ALBUM) { enum class Kind { ALBUM, ARTIST, FOLDER } }

fun List<LocalSong>.matching(query: String): List<Track> = query.trim().let { q -> if (q.isEmpty()) emptyList() else map { it.track }.filter { s -> listOf(s.title, s.artist, s.album).any { it.contains(q, ignoreCase = true) } } }
fun List<LocalSong>.albums(): List<LocalGroup> = grouped({ it.track.album.lowercase() }, { it.track.album }) { songs -> songs.map { it.track.artist.lowercase() }.distinct().singleOrNull()?.let { songs.first().track.artist } ?: "Various artists" }
fun List<LocalSong>.artists(): List<LocalGroup> = grouped({ it.track.artist.lowercase() }, { it.track.artist }, LocalGroup.Kind.ARTIST) { if (it.size == 1) "1 song" else "${it.size} songs" }
fun List<LocalSong>.folders(): List<LocalGroup> = grouped({ it.path.substringBeforeLast('/', "").ifEmpty { TOP_FOLDER } }, { it.path.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { TOP_FOLDER } }, LocalGroup.Kind.FOLDER) { if (it.size == 1) "1 song" else "${it.size} songs" }
private fun List<LocalSong>.grouped(key: (LocalSong) -> String, title: (LocalSong) -> String, kind: LocalGroup.Kind = LocalGroup.Kind.ALBUM, subtitle: (List<LocalSong>) -> String) =
    groupBy(key).map { (k, m) -> val s = m.sortedWith(compareBy<LocalSong>({ it.trackNumber ?: Int.MAX_VALUE }, { it.track.title.lowercase() })); val art = s.firstOrNull { it.track.artwork.imageUrl != null }?.track?.artwork ?: s.first().track.artwork; LocalGroup(k, title(m.first()), subtitle(s), art, s.map { it.track }, m.maxOf { it.addedAt }, kind) }.sortedByDescending { it.addedAt }

enum class StatsRange(val label: String) {
    WEEK("This week"),
    MONTH("This month"),
    YEAR("This year"),
    ALL_TIME("All time"),
    ;

    fun startMs(nowMs: Long, zone: ZoneId, firstDay: DayOfWeek): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        return when (this) { WEEK -> today.with(TemporalAdjusters.previousOrSame(firstDay)); MONTH -> today.withDayOfMonth(1); YEAR -> today.withDayOfYear(1); ALL_TIME -> return 0 }.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

data class SongTotal(val track: Track, val plays: Int, val listenedMs: Long, val lastPlayedAt: Long)
data class ArtistTotal(val name: String, val artistId: String?, val artwork: Artwork, val plays: Int, val listenedMs: Long)
data class AlbumTotal(val title: String, val artist: String, val artwork: Artwork, val plays: Int, val listenedMs: Long)
data class TimedListen(val startedAtMs: Long, val listenedMs: Long)
data class ListeningStats(val plays: Int, val listenedMs: Long, val topSongs: List<SongTotal>, val topArtists: List<ArtistTotal>, val topAlbums: List<AlbumTotal>, val listenedByHour: List<Long>) {
    val isEmpty: Boolean get() = plays == 0; val peakHour: Int? get() = listenedByHour.indices.maxByOrNull { listenedByHour[it] }?.takeIf { listenedByHour[it] > 0 }
    companion object {
        const val TOP_SONGS = 10; const val TOP_ARTISTS = 5; const val TOP_ALBUMS = 5; private const val HOURS = 24
        private val songOrder = compareByDescending<SongTotal> { it.plays }.thenByDescending { it.listenedMs }.thenByDescending { it.lastPlayedAt }.thenBy { it.track.title }.thenBy { it.track.id }
        fun of(songs: List<SongTotal>, listens: List<TimedListen>, zone: ZoneId): ListeningStats {
            val ranked = songs.sortedWith(songOrder)
            val artists = ranked.groupBy { it.track.artistId ?: it.track.artist }.values.map { g -> ArtistTotal(g.first().track.artist, g.first().track.artistId, g.first().track.artwork, g.sumOf { it.plays }, g.sumOf { it.listenedMs }) }
            val albums = ranked.filter { it.track.album.isNotBlank() }.groupBy { it.track.album to it.track.artist }.values.map { g -> AlbumTotal(g.first().track.album, g.first().track.artist, g.first().track.artwork, g.sumOf { it.plays }, g.sumOf { it.listenedMs }) }
            val byHour = LongArray(HOURS); listens.forEach { byHour[Instant.ofEpochMilli(it.startedAtMs).atZone(zone).hour] += it.listenedMs }
            return ListeningStats(songs.sumOf { it.plays }, songs.sumOf { it.listenedMs }, ranked.take(TOP_SONGS), artists.sortedWith(compareByDescending<ArtistTotal> { it.plays }.thenByDescending { it.listenedMs }).take(TOP_ARTISTS), albums.sortedWith(compareByDescending<AlbumTotal> { it.plays }.thenByDescending { it.listenedMs }).take(TOP_ALBUMS), byHour.toList())
        }
    }
}

data class SonicDna(val archetype: String, val chronotype: String, val soundSignature: String, val peakHourLabel: String, val diversityScore: Int, val topArtistSharePct: Int)
fun computeSonicDna(stats: ListeningStats, equaliser: EqualiserSettings = EqualiserSettings()): SonicDna {
    val peakHour = stats.peakHour
    val chronotype = when (peakHour) { null -> "Uncharted"; in 5..10 -> "Dawn Listener"; in 11..16 -> "Daytime Flow"; in 17..20 -> "Golden Hour"; else -> "Night Owl" }
    val peakHourLabel = peakHour?.let { (((it % 24) + 24) % 24).let { h -> when (h) { 0 -> "12 AM"; in 1..11 -> "$h AM"; 12 -> "12 PM"; else -> "${h - 12} PM" } } } ?: "—"
    val sig = classifySoundSignature(equaliser); val totalPlays = stats.plays.coerceAtLeast(0)
    val topShare = if (totalPlays > 0) (((stats.topArtists.firstOrNull()?.plays ?: 0) * 100.0) / totalPlays).roundToInt().coerceIn(0, 100) else 0
    val diversity = if (totalPlays == 0) 0 else ((stats.topArtists.size * 12).coerceAtMost(60) + (stats.topSongs.size * 4).coerceAtMost(40) + if (topShare > 65) -15 else 0).coerceIn(10, 100)
    val isNight = peakHour != null && (peakHour >= 22 || peakHour <= 4)
    val archetype = when {
        stats.isEmpty -> "Fresh Canvas"; sig == "Bass-Sculpted" -> "Bass Architect"; sig == "Spatial Stage" -> "Soundstage Voyager"
        isNight && sig == "Studio Flat" -> "Midnight Audiophile"; isNight -> "Nocturne Listener"; diversity >= 75 -> "Deep Explorer"
        topShare >= 50 -> "Devoted Purist"; peakHour != null && peakHour in 5..10 -> "Solar Voyager"; sig == "Studio Flat" -> "Acoustic Purist"; else -> "Harmonic Curator"
    }
    return SonicDna(archetype, chronotype, sig, peakHourLabel, diversity, topShare)
}
private fun classifySoundSignature(eq: EqualiserSettings): String {
    if (!eq.enabled || eq.isFlat) return "Studio Flat"; if (eq.spatialWidth >= 0.35f) return "Spatial Stage"
    val low = eq.bandsDb.take(3).average(); val mid = eq.bandsDb.subList(3, 7).average(); val high = eq.bandsDb.takeLast(3).average()
    return when { low >= 2.0 || eq.bassWarmth >= 0.45f -> "Bass-Sculpted"; high >= 2.0 && low < 1.5 -> "Airy & Crisp"; mid >= 2.0 -> "Vocal Focus"; low <= -2.0 && high <= -1.5 -> "Late-Night Soft"; else -> "Custom Contour" }
}
