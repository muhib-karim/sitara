package app.sitara.music.core.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class StatsRange(val label: String) {
    WEEK("This week"),
    MONTH("This month"),
    YEAR("This year"),
    ALL_TIME("All time"),
    ;

    fun startMs(nowMs: Long, zone: ZoneId, firstDay: DayOfWeek): Long {
        val today = Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()
        val start = when (this) {
            WEEK -> today.with(TemporalAdjusters.previousOrSame(firstDay))
            MONTH -> today.withDayOfMonth(1)
            YEAR -> today.withDayOfYear(1)
            ALL_TIME -> return 0
        }
        return start.atStartOfDay(zone).toInstant().toEpochMilli()
    }
}

data class SongTotal(val track: Track, val plays: Int, val listenedMs: Long, val lastPlayedAt: Long)
data class ArtistTotal(val name: String, val artistId: String?, val artwork: Artwork, val plays: Int, val listenedMs: Long)
data class AlbumTotal(val title: String, val artist: String, val artwork: Artwork, val plays: Int, val listenedMs: Long)
data class TimedListen(val startedAtMs: Long, val listenedMs: Long)

data class ListeningStats(
    val plays: Int,
    val listenedMs: Long,
    val topSongs: List<SongTotal>,
    val topArtists: List<ArtistTotal>,
    val topAlbums: List<AlbumTotal>,
    val listenedByHour: List<Long>,
) {
    val isEmpty: Boolean get() = plays == 0
    val peakHour: Int? get() = listenedByHour.indices.maxByOrNull { listenedByHour[it] }?.takeIf { listenedByHour[it] > 0 }

    companion object {
        const val TOP_SONGS = 10
        const val TOP_ARTISTS = 5
        const val TOP_ALBUMS = 5
        private const val HOURS = 24
        private val songOrder = compareByDescending<SongTotal> { it.plays }.thenByDescending { it.listenedMs }
            .thenByDescending { it.lastPlayedAt }.thenBy { it.track.title }.thenBy { it.track.id }

        fun of(songs: List<SongTotal>, listens: List<TimedListen>, zone: ZoneId): ListeningStats {
            val ranked = songs.sortedWith(songOrder)
            val artists = ranked.groupBy { it.track.artistId ?: it.track.artist }.values.map { g ->
                val top = g.first().track
                ArtistTotal(top.artist, top.artistId, top.artwork, g.sumOf { it.plays }, g.sumOf { it.listenedMs })
            }
            val albums = ranked.filter { it.track.album.isNotBlank() }.groupBy { it.track.album to it.track.artist }.values.map { g ->
                val top = g.first().track
                AlbumTotal(top.album, top.artist, top.artwork, g.sumOf { it.plays }, g.sumOf { it.listenedMs })
            }
            val byHour = LongArray(HOURS)
            listens.forEach { byHour[Instant.ofEpochMilli(it.startedAtMs).atZone(zone).hour] += it.listenedMs }
            return ListeningStats(
                songs.sumOf { it.plays }, songs.sumOf { it.listenedMs }, ranked.take(TOP_SONGS),
                artists.sortedWith(compareByDescending<ArtistTotal> { it.plays }.thenByDescending { it.listenedMs }).take(TOP_ARTISTS),
                albums.sortedWith(compareByDescending<AlbumTotal> { it.plays }.thenByDescending { it.listenedMs }).take(TOP_ALBUMS),
                byHour.toList(),
            )
        }
    }
}
