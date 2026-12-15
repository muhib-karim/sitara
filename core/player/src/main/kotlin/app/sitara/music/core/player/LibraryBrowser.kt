package app.sitara.music.core.player

import android.content.Context
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.Track
import java.net.URLDecoder
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException

sealed interface BrowseId {
    val mediaId: String

    sealed interface SongList : BrowseId

    data object Root : BrowseId { override val mediaId = "root" }
    data object Recent : SongList { override val mediaId = "recent" }
    data object Liked : SongList { override val mediaId = "liked" }
    data object Downloads : SongList { override val mediaId = "downloads" }
    data object Library : BrowseId { override val mediaId = "library" }
    data object Playlists : BrowseId { override val mediaId = "playlists" }
    data object Albums : BrowseId { override val mediaId = "albums" }
    data object Artists : BrowseId { override val mediaId = "artists" }
    data class Playlist(val id: Long) : SongList { override val mediaId get() = "playlist/$id" }
    data class Album(val id: String) : SongList { override val mediaId get() = "album/${escape(id)}" }
    data class Artist(val id: String) : SongList { override val mediaId get() = "artist/${escape(id)}" }
    data class Search(val query: String) : SongList { override val mediaId get() = "search/${escape(query)}" }
    data class Song(val parent: SongList, val trackId: String) : BrowseId { override val mediaId get() = "song/${escape(parent.mediaId)}/${escape(trackId)}" }

    companion object {
        private val fixed = listOf(Root, Recent, Liked, Downloads, Library, Playlists, Albums, Artists).associateBy { it.mediaId }

        fun parse(mediaId: String): BrowseId? {
            fixed[mediaId]?.let { return it }
            val parts = mediaId.split('/')
            val value = parts.getOrNull(1)?.let(::unescape)?.takeIf { it.isNotEmpty() } ?: return null
            return when {
                parts.size == 2 && parts[0] == "playlist" -> value.toLongOrNull()?.let(::Playlist)
                parts.size == 2 && parts[0] == "album" -> Album(value)
                parts.size == 2 && parts[0] == "artist" -> Artist(value)
                parts.size == 2 && parts[0] == "search" -> Search(value)
                parts.size == 3 && parts[0] == "song" -> (parse(value) as? SongList)?.let { p -> unescape(parts[2])?.takeIf { it.isNotEmpty() }?.let { Song(p, it) } }
                else -> null
            }
        }

        private fun escape(s: String) = URLEncoder.encode(s, "UTF-8")
        private fun unescape(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrNull()
    }
}

data class BrowseNode(val id: BrowseId, val title: String, val subtitle: String? = null, val artworkUrl: String? = null) {
    val playable: Boolean get() = id is BrowseId.Song
}

interface LibraryContent {
    suspend fun recentlyPlayed(): List<Track>
    suspend fun likedSongs(): List<Track>
    suspend fun downloadedSongs(): List<Track>
    suspend fun playlists(): List<PlaylistSummary>
    suspend fun playlistSongs(id: Long): List<Track>
    suspend fun savedAlbums(): List<Album>
    suspend fun savedArtists(): List<Artist>
    suspend fun albumSongs(id: String): List<Track>
    suspend fun artistSongs(id: String): List<Track>
    suspend fun searchSongs(query: String): List<Track>
}

interface BrowseLabels {
    val recentlyPlayed: String get() = "Recently played"
    val likedSongs: String get() = "Liked songs"
    val downloads: String get() = "Downloads"
    val downloadsSubtitle: String get() = "Play with no connection"
    val library: String get() = "Library"
    val playlists: String get() = "Playlists"
    val albums: String get() = "Albums"
    val artists: String get() = "Artists"
    fun songCount(count: Int): String = if (count == 1) "1 song" else "$count songs"

    companion object {
        val English: BrowseLabels = object : BrowseLabels {}
    }
}

internal class ResourceBrowseLabels(private val context: Context) : BrowseLabels {
    override val recentlyPlayed get() = context.getString(R.string.player_service_recently_played)
    override val likedSongs get() = context.getString(R.string.player_service_liked_songs)
    override val downloads get() = context.getString(R.string.player_service_downloads)
    override val downloadsSubtitle get() = context.getString(R.string.player_service_downloads_subtitle)
    override val library get() = context.getString(R.string.player_service_library)
    override val playlists get() = context.getString(R.string.player_service_playlists)
    override val albums get() = context.getString(R.string.player_service_albums)
    override val artists get() = context.getString(R.string.player_service_artists)
    override fun songCount(count: Int) = context.resources.getQuantityString(R.plurals.player_service_song_count, count, count)
}

class LibraryBrowser(private val content: LibraryContent, private val labels: BrowseLabels = BrowseLabels.English) {
    private var lastList: Pair<BrowseId.SongList, List<Track>>? = null
    val root = BrowseNode(BrowseId.Root, "Sitara")

    suspend fun children(parent: BrowseId): List<BrowseNode>? = when (parent) {
        BrowseId.Root -> listOf(BrowseNode(BrowseId.Recent, labels.recentlyPlayed), BrowseNode(BrowseId.Liked, labels.likedSongs), BrowseNode(BrowseId.Downloads, labels.downloads, labels.downloadsSubtitle), BrowseNode(BrowseId.Library, labels.library))
        BrowseId.Library -> listOf(BrowseNode(BrowseId.Playlists, labels.playlists), BrowseNode(BrowseId.Albums, labels.albums), BrowseNode(BrowseId.Artists, labels.artists))
        BrowseId.Playlists -> content.playlists().map { BrowseNode(BrowseId.Playlist(it.id), it.name, labels.songCount(it.songCount), it.artwork?.imageUrl) }
        BrowseId.Albums -> content.savedAlbums().map { BrowseNode(BrowseId.Album(it.id), it.title, it.artist, it.artwork.imageUrl) }
        BrowseId.Artists -> content.savedArtists().map { BrowseNode(BrowseId.Artist(it.id), it.name, artworkUrl = it.artwork.imageUrl) }
        is BrowseId.SongList -> songs(parent, reuse = parent is BrowseId.Search).map { BrowseNode(BrowseId.Song(parent, it.id), it.title, it.artist, it.artwork.imageUrl) }
        is BrowseId.Song -> null
    }

    suspend fun item(id: BrowseId): BrowseNode? {
        val parent = when (id) {
            BrowseId.Root -> return root
            BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, BrowseId.Library -> BrowseId.Root
            BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists -> BrowseId.Library
            is BrowseId.Playlist -> BrowseId.Playlists
            is BrowseId.Album -> BrowseId.Albums
            is BrowseId.Artist -> BrowseId.Artists
            is BrowseId.Search -> return BrowseNode(id, id.query)
            is BrowseId.Song -> id.parent
        }
        return children(parent)?.firstOrNull { it.id == id }
    }

    suspend fun queueFor(song: BrowseId.Song): Pair<List<Track>, Int>? {
        val p = song.parent
        val reused = songs(p, p is BrowseId.Album || p is BrowseId.Artist || p is BrowseId.Search)
        val tracks = if (reused.any { it.id == song.trackId }) reused else songs(p, false)
        return tracks.indexOfFirst { it.id == song.trackId }.takeIf { it >= 0 }?.let { tracks to it }
    }

    suspend fun search(query: String): List<BrowseNode> = children(BrowseId.Search(query.trim())).orEmpty()
    suspend fun voiceQueue(query: String): List<Track> = if (query.isBlank()) content.likedSongs() else songs(BrowseId.Search(query.trim()), false)

    private suspend fun songs(list: BrowseId.SongList, reuse: Boolean): List<Track> {
        if (reuse) lastList?.let { (id, tracks) -> if (id == list) return tracks }
        val tracks = when (list) {
            BrowseId.Recent -> content.recentlyPlayed()
            BrowseId.Liked -> content.likedSongs()
            BrowseId.Downloads -> content.downloadedSongs()
            is BrowseId.Playlist -> content.playlistSongs(list.id)
            is BrowseId.Album -> content.albumSongs(list.id)
            is BrowseId.Artist -> content.artistSongs(list.id)
            is BrowseId.Search -> if (list.query.isBlank()) emptyList() else try { content.searchSongs(list.query) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        }
        lastList = list to tracks
        return tracks
    }
}

internal fun <T> List<T>.page(page: Int, pageSize: Int): List<T> =
    (page.toLong() * pageSize).let { s -> if (s >= size) emptyList() else subList(s.toInt(), minOf(size.toLong(), s + pageSize).toInt()) }
