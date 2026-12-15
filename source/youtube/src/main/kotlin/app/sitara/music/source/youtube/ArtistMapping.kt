package app.sitara.music.source.youtube

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.StreamInfoItem

internal fun artistPage(channel: ChannelInfo, releases: List<InfoItem>, songs: List<InfoItem>): ArtistPage {
    val name = artistName(channel.name)
    return ArtistPage(
        Artist(channel.id, name, artwork(channel.id, channel.avatars)),
        channel.banners.largest(),
        songs.filterIsInstance<StreamInfoItem>().mapNotNull { it.toTrack() }.filter { it.artistId == channel.id }.distinctBy { it.id },
        releases.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toAlbum(fallbackArtist = name, artistId = channel.id) }.distinctBy { it.id },
    )
}

internal fun PlaylistInfoItem.toAlbum(fallbackArtist: String = "", artistId: String? = channelIdFromUrl(uploaderUrl)): Album? =
    playlistIdFromUrl(url)?.let { Album(it, name, artistName(uploaderName).ifEmpty { fallbackArtist }, null, artwork(it, thumbnails), emptyList(), artistId) }
