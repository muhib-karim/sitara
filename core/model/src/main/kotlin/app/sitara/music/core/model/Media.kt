package app.sitara.music.core.model

data class Artwork(val colors: List<Int>, val imageUrl: String? = null) {
    init { require(colors.isNotEmpty()) { "Artwork needs at least one colour" } }
}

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
