package app.sitara.music.core.model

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

sealed interface ShelfLink {
    data class ToPlaylist(val id: String) : ShelfLink
    data class ToArtist(val id: String) : ShelfLink
}

data class MoodSection(val title: String, val moods: List<Mood>)
data class Mood(val title: String, val colorArgb: Int, val params: String)
