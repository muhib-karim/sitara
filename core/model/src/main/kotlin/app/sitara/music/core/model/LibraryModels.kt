package app.sitara.music.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt

enum class DownloadState { WAITING, WAITING_FOR_WIFI, WAITING_FOR_NETWORK, DOWNLOADING, DOWNLOADED, FAILED }
data class SongDownload(val track: Track, val state: DownloadState, val percent: Int?, val bytes: Long, val startTimeMs: Long = 0)
data class DownloadBudget(val usedBytes: Long, val remove: List<SongDownload>) {
    val removeIds: List<String> get() = remove.map { it.track.id }; val removeBytes: Long get() = remove.sumOf { it.bytes }; val isNoop: Boolean get() = remove.isEmpty()
}
fun evictionPlan(downloads: List<SongDownload>, capBytes: Long?, protectedTrackId: String? = null): DownloadBudget {
    val complete = downloads.filter { it.state == DownloadState.DOWNLOADED && it.bytes > 0 }; val used = complete.sumOf { it.bytes }
    if (capBytes == null || capBytes <= 0 || used <= capBytes) return DownloadBudget(used, emptyList())
    var rem = used
    val remove = buildList { for (d in complete.sortedWith(compareBy<SongDownload>({ it.startTimeMs }, { it.track.id }))) { if (rem <= capBytes) break; if (d.track.id != protectedTrackId) { add(d); rem -= d.bytes } } }
    return DownloadBudget(used, remove)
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

private const val LOCAL_ID_PREFIX = "local:"
private const val TOP_FOLDER = "Phone storage"
fun localTrackId(uri: String): String = LOCAL_ID_PREFIX + uri
fun localUriOf(trackId: String): String? = trackId.takeIf { it.startsWith("${LOCAL_ID_PREFIX}content://") }?.removePrefix(LOCAL_ID_PREFIX)
val Track.localUri: String? get() = localUriOf(id)
val Track.isLocal: Boolean get() = localUri != null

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
    val isEmpty: Boolean get() = plays == 0
    val peakHour: Int? get() = listenedByHour.indices.maxByOrNull { listenedByHour[it] }?.takeIf { listenedByHour[it] > 0 }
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
