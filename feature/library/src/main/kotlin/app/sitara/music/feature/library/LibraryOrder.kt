package app.sitara.music.feature.library

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.Track
import java.text.Collator

interface LibraryActions {
    fun setLiked(track: Track, liked: Boolean) = Unit
    fun setSaved(album: Album, saved: Boolean) = Unit
    fun setSaved(artist: Artist, saved: Boolean) = Unit
    fun createPlaylist(name: String, tracks: List<Track>) = Unit
    fun addToPlaylist(playlist: PlaylistSummary, track: Track) = Unit
    fun renamePlaylist(id: Long, name: String) = Unit
    fun deletePlaylist(id: Long) = Unit
    fun movePlaylistEntry(id: Long, from: Int, to: Int) = Unit
    fun removePlaylistEntry(id: Long, entryId: Long) = Unit
    fun download(tracks: List<Track>) = Unit
    fun removeDownload(trackId: String) = Unit
    fun setLibraryLayout(layout: LibraryLayout) = Unit
    fun setLibrarySort(sort: LibrarySort) = Unit
    object None : LibraryActions
}

data class SavedIds(
    val tracks: Set<String> = emptySet(), val albums: Set<String> = emptySet(),
    val artists: Set<String> = emptySet(), val downloads: Map<String, DownloadState> = emptyMap(),
)

data class SavedLibrary(
    val liked: List<Track>, val recent: List<Track>, val playlists: List<PlaylistSummary>,
    val albums: List<Album>, val artists: List<Artist>, val counts: List<PlayCount> = emptyList(),
)

sealed interface LibraryState {
    data object Loading : LibraryState
    data object Failed : LibraryState
    data class Ready(val library: SavedLibrary) : LibraryState
}

enum class LibraryKind(val label: String) { PLAYLISTS("Playlists"), SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), DOWNLOADS("Downloads") }

val LibraryKind.sorts: List<LibrarySort>
    get() = when (this) {
        LibraryKind.SONGS, LibraryKind.ARTISTS -> LibrarySort.entries
        LibraryKind.PLAYLISTS, LibraryKind.ALBUMS -> listOf(LibrarySort.RECENTLY_ADDED, LibrarySort.A_TO_Z)
        LibraryKind.DOWNLOADS -> emptyList()
    }

fun LibraryKind.sortFor(chosen: LibrarySort): LibrarySort = chosen.takeIf { it in sorts } ?: LibrarySort.RECENTLY_ADDED

private fun <T> byName(name: (T) -> String): Comparator<T> = compareBy(Collator.getInstance(), name)

fun List<Track>.inOrder(sort: LibrarySort, counts: List<PlayCount>): List<Track> = when (sort) {
    LibrarySort.RECENTLY_ADDED -> this
    LibrarySort.A_TO_Z -> sortedWith(byName { it.title })
    LibrarySort.RECENTLY_PLAYED -> counts.associateBy { it.trackId }.let { byId -> sortedByDescending { byId[it.id]?.lastPlayedAt ?: Long.MIN_VALUE } }
    LibrarySort.MOST_PLAYED -> counts.associateBy { it.trackId }.let { byId -> sortedByDescending { byId[it.id]?.plays ?: 0 } }
}

@JvmName("artistsInOrder")
fun List<Artist>.inOrder(sort: LibrarySort, counts: List<PlayCount>): List<Artist> = when (sort) {
    LibrarySort.RECENTLY_ADDED -> this
    LibrarySort.A_TO_Z -> sortedWith(byName { it.name })
    LibrarySort.RECENTLY_PLAYED -> counts.groupBy { it.artistId }.let { byArtist -> sortedByDescending { byArtist[it.id]?.maxOf { c -> c.lastPlayedAt } ?: Long.MIN_VALUE } }
    LibrarySort.MOST_PLAYED -> counts.groupBy { it.artistId }.let { byArtist -> sortedByDescending { byArtist[it.id]?.sumOf { c -> c.plays } ?: 0 } }
}

@JvmName("playlistsInOrder")
fun List<PlaylistSummary>.inOrder(sort: LibrarySort): List<PlaylistSummary> =
    if (sort == LibrarySort.A_TO_Z) sortedWith(byName { it.name }) else sortedByDescending { it.id }

@JvmName("albumsInOrder")
fun List<Album>.inOrder(sort: LibrarySort): List<Album> = if (sort == LibrarySort.A_TO_Z) sortedWith(byName { it.title }) else this
