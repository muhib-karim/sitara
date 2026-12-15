package app.sitara.music.core.model

data class Artwork(val colors: List<Int>, val imageUrl: String? = null) {
    init { require(colors.isNotEmpty()) { "Artwork needs at least one colour" } }
}

data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val artwork: Artwork,
    val explicit: Boolean = false,
    val artistId: String? = null,
)

data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int?,
    val artwork: Artwork,
    val tracks: List<Track>,
    val artistId: String? = null,
)

data class Artist(val id: String, val name: String, val artwork: Artwork)

data class ArtistPage(val artist: Artist, val bannerUrl: String?, val topSongs: List<Track>, val releases: List<Album>)

data class Playlist(
    val id: String,
    val title: String,
    val description: String,
    val artwork: Artwork,
    val tracks: List<Track>,
    val curator: String = "",
)

data class Chart(val label: String, val tracks: List<Track>)

enum class SearchFilter(val label: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), PLAYLISTS("Playlists") }

data class SearchResults(
    val query: String,
    val tracks: List<Track>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val playlists: List<Playlist> = emptyList(),
) {
    val isEmpty: Boolean get() = tracks.isEmpty() && albums.isEmpty() && artists.isEmpty() && playlists.isEmpty()

    companion object {
        fun empty(query: String = "") = SearchResults(query, emptyList(), emptyList(), emptyList())
    }
}

data class Library(val playlists: List<Playlist>, val albums: List<Album>, val artists: List<Artist>, val likedTracks: List<Track>)

data class PlaylistSummary(val id: Long, val name: String, val songCount: Int, val covers: List<Artwork>) {
    val artwork: Artwork? get() = covers.firstOrNull()
}

data class UserPlaylist(
    val id: Long,
    val name: String,
    val tracks: List<Track>,
    val entryIds: List<Long> = tracks.indices.map { it.toLong() },
)
