package app.sitara.music.source.youtube

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.Track
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal val SearchFilter.extractorFilter: String
    get() = when (this) {
        SearchFilter.SONGS -> MUSIC_SONGS
        SearchFilter.ALBUMS -> MUSIC_ALBUMS
        SearchFilter.ARTISTS -> MUSIC_ARTISTS
        SearchFilter.PLAYLISTS -> MUSIC_PLAYLISTS
    }

internal fun musicResults(query: String, filter: SearchFilter, items: List<InfoItem>): SearchResults = SearchResults.empty(query).let { empty ->
    when (filter) {
        SearchFilter.SONGS -> empty.copy(tracks = items.filterIsInstance<StreamInfoItem>().tracks())
        SearchFilter.ALBUMS -> empty.copy(albums = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toAlbum() }.distinctBy { it.id })
        SearchFilter.ARTISTS -> empty.copy(artists = items.filterIsInstance<ChannelInfoItem>().mapNotNull { it.toArtist() }.distinctBy { it.id })
        SearchFilter.PLAYLISTS -> empty.copy(playlists = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toPlaylist() }.distinctBy { it.id })
    }
}

internal fun albumPage(id: String, title: String, uploaderName: String?, uploaderUrl: String?, thumbnails: List<Image>, items: List<StreamInfoItem>): Album {
    val albumTitle = title.removePrefix("Album - ")
    val tracks = items.tracks().map { it.copy(album = albumTitle) }
    return Album(
        id, albumTitle, artistName(uploaderName).ifEmpty { tracks.firstOrNull()?.artist.orEmpty() }, null,
        artwork(id, thumbnails), tracks, channelIdFromUrl(uploaderUrl) ?: tracks.firstOrNull()?.artistId,
    )
}

internal fun playlistPage(id: String, title: String, uploaderName: String?, thumbnails: List<Image>, items: List<StreamInfoItem>) =
    Playlist(id, title, "", artwork(id, thumbnails), items.tracks(), curator = artistName(uploaderName))

private fun List<StreamInfoItem>.tracks(): List<Track> = mapNotNull { it.toTrack() }.distinctBy { it.id }

private fun ChannelInfoItem.toArtist(): Artist? = channelIdFromUrl(url)?.let { Artist(it, artistName(name), artwork(it, thumbnails)) }

private fun PlaylistInfoItem.toPlaylist(): Playlist? =
    playlistIdFromUrl(url)?.let { Playlist(it, name, "", artwork(it, thumbnails), emptyList(), curator = artistName(uploaderName)) }
