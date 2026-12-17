package app.sitara.music.source.youtube

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.Track
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import java.net.URI
import java.util.Locale
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Image.ResolutionLevel
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

internal const val MOOD_PAGE_BROWSE_ID = "FEmusic_moods_and_genres_category"
internal const val CHARTS_BROWSE_ID = "FEmusic_charts"
private const val SEPARATOR = " • "
private val YEAR = Regex("\\d{4}"); private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}"); private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]+"); private val SPACES = Regex("\\s+")
private val WATCH_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"); private val SHORT_HOSTS = setOf("youtu.be", "www.youtu.be")
private val THUMBNAIL_SIZE = Regex("=w\\d+-h\\d+"); private val AVATAR_SIZE = Regex("=s\\d+(?=-|$)")
private val COVER_COLORS = listOf(listOf(0xFFF2A93B, 0xFF7A3E12), listOf(0xFF4F6DF5, 0xFF1B1F4B), listOf(0xFFE5677F, 0xFF4A1530), listOf(0xFF2BB39A, 0xFF0E3B3A), listOf(0xFF9A7BFF, 0xFF2B1D5C), listOf(0xFFF07B4F, 0xFF3D1A12)).map { p -> p.map(Long::toInt) }

fun isVideoId(id: String) = VIDEO_ID.matches(id); fun isChannelId(id: String) = CHANNEL_ID.matches(id); fun isPlaylistId(id: String) = PLAYLIST_ID.matches(id)
fun videoIdFromLink(text: String) = text.trim().split(SPACES).firstNotNullOfOrNull(::videoIdFromUrl)
fun playlistIdFromLink(text: String) = text.trim().split(SPACES).firstNotNullOfOrNull(::playlistIdFromToken)
internal fun queryParam(query: String?, key: String) = query?.split('&')?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')
internal fun channelIdFromUrl(url: String?) = url?.substringAfter("/channel/", "")?.substringBefore('/')?.substringBefore('?')?.takeIf(::isChannelId)
internal fun playlistIdFromUrl(url: String) = queryParam(url.substringAfter('?', ""), "list")?.takeIf(::isPlaylistId)
private fun webUri(t: String) = runCatching { URI(if ("://" in t) t else "https://$t") }.getOrNull()?.takeIf { it.scheme?.lowercase() in setOf("http", "https") && it.host != null }
private fun videoIdFromUrl(t: String) = webUri(t)?.let { val h = it.host.lowercase(); when { h in SHORT_HOSTS -> it.path.orEmpty().removePrefix("/"); h in WATCH_HOSTS && it.path == "/watch" -> queryParam(it.rawQuery, "v"); else -> null }?.takeIf(::isVideoId) }
private fun playlistIdFromToken(t: String) = webUri(t)?.let { val h = it.host.lowercase(); if (h in WATCH_HOSTS && (it.path == "/playlist" || it.path == "/watch") || h in SHORT_HOSTS) queryParam(it.rawQuery, "list")?.takeIf(::isPlaylistId) else null }

internal val SearchFilter.extractorFilter get() = when (this) { SearchFilter.SONGS -> MUSIC_SONGS; SearchFilter.ALBUMS -> MUSIC_ALBUMS; SearchFilter.ARTISTS -> MUSIC_ARTISTS; SearchFilter.PLAYLISTS -> MUSIC_PLAYLISTS }
internal fun musicResults(query: String, filter: SearchFilter, items: List<InfoItem>) = SearchResults.empty(query).let { e -> when (filter) {
    SearchFilter.SONGS -> e.copy(tracks = items.filterIsInstance<StreamInfoItem>().tracks())
    SearchFilter.ALBUMS -> e.copy(albums = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toAlbum() }.distinctBy { it.id })
    SearchFilter.ARTISTS -> e.copy(artists = items.filterIsInstance<ChannelInfoItem>().mapNotNull { it.toArtist() }.distinctBy { it.id })
    SearchFilter.PLAYLISTS -> e.copy(playlists = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toPlaylist() }.distinctBy { it.id })
} }

internal fun albumPage(id: String, title: String, uploaderName: String?, uploaderUrl: String?, thumbnails: List<Image>, items: List<StreamInfoItem>): Album {
    val albumTitle = title.removePrefix("Album - "); val tracks = items.tracks().map { it.copy(album = albumTitle) }
    return Album(id, albumTitle, artistName(uploaderName).ifEmpty { tracks.firstOrNull()?.artist.orEmpty() }, null, artwork(id, thumbnails), tracks, channelIdFromUrl(uploaderUrl) ?: tracks.firstOrNull()?.artistId)
}
internal fun playlistPage(id: String, title: String, uploaderName: String?, thumbnails: List<Image>, items: List<StreamInfoItem>) = Playlist(id, title, "", artwork(id, thumbnails), items.tracks(), artistName(uploaderName))
internal fun artistPage(channel: ChannelInfo, releases: List<InfoItem>, songs: List<InfoItem>) = artistName(channel.name).let { n ->
    ArtistPage(Artist(channel.id, n, artwork(channel.id, channel.avatars)), channel.banners.largest(), songs.filterIsInstance<StreamInfoItem>().mapNotNull { it.toTrack() }.filter { it.artistId == channel.id }.distinctBy { it.id }, releases.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toAlbum(n, channel.id) }.distinctBy { it.id })
}
internal fun PlaylistInfoItem.toAlbum(fallbackArtist: String = "", artistId: String? = channelIdFromUrl(uploaderUrl)) = playlistIdFromUrl(url)?.let { Album(it, name, artistName(uploaderName).ifEmpty { fallbackArtist }, null, artwork(it, thumbnails), emptyList(), artistId) }
private fun List<StreamInfoItem>.tracks() = mapNotNull { it.toTrack() }.distinctBy { it.id }
private fun ChannelInfoItem.toArtist() = channelIdFromUrl(url)?.let { Artist(it, artistName(name), artwork(it, thumbnails)) }
private fun PlaylistInfoItem.toPlaylist() = playlistIdFromUrl(url)?.let { Playlist(it, name, "", artwork(it, thumbnails), emptyList(), artistName(uploaderName)) }

internal fun StreamInfoItem.toTrack() = videoIdFromLink(url)?.let { youTubeTrack(it, name, uploaderName, uploaderUrl, duration, thumbnails) }
internal fun StreamInfo.toTrack() = youTubeTrack(id, name, uploaderName, uploaderUrl, duration, thumbnails)
private fun youTubeTrack(id: String, title: String, up: String?, upUrl: String?, sec: Long, thumbs: List<Image>) = Track(id, title, artistName(up), "", sec.coerceAtLeast(0) * 1_000, artwork(id, thumbs), artistId = channelIdFromUrl(upUrl))
internal fun artistName(uploader: String?) = uploader.orEmpty().removeSuffix(" - Topic")
internal fun artwork(id: String, images: List<Image>) = Artwork(COVER_COLORS[Math.floorMod(id.hashCode(), COVER_COLORS.size)], images.largest()?.replace(THUMBNAIL_SIZE, "=w544-h544")?.replace(AVATAR_SIZE, "=s544"))
internal fun List<Image>.largest() = maxByOrNull { it.height.toLong() * it.width }?.url
internal fun songsFrom(items: List<InfoItem>, exclude: Set<String> = emptySet()) = items.filterIsInstance<StreamInfoItem>().filter { (it.streamType == StreamType.VIDEO_STREAM || it.streamType == StreamType.AUDIO_STREAM) && it.duration in 60L..600L }.mapNotNull { it.toTrack() }.filter { it.id !in exclude }.distinctBy { it.id }
internal fun chartLabel(countryCode: String) = "YouTube Charts · " + Locale.Builder().setRegion(countryCode).build().getDisplayCountry(Locale.ENGLISH)

internal fun parseHomePage(response: JsonObject): HomePage {
    val sections = response.at("continuationContents", "sectionListContinuation").takeIf { it.isNotEmpty() } ?: response.firstTabSections()
    return HomePage(sections.at("header", "chipCloudRenderer").getArray("chips").objects().mapNotNull { it.getObject("chipCloudChipRenderer").toChip() }, sections.getArray("contents").objects().mapNotNull { it.getObject("musicCarouselShelfRenderer").toShelf() }, sections.getArray("continuations").objects().firstOrNull().orEmpty().getObject("nextContinuationData").getString("continuation"))
}
internal fun parseSuggestions(response: JsonObject) = response.getArray("contents").objects().flatMap { it.getObject("searchSuggestionsSectionRenderer").getArray("contents").objects() }.mapNotNull { it.at("searchSuggestionRenderer", "navigationEndpoint", "searchEndpoint").getString("query") }
internal fun parseMoods(response: JsonObject) = response.firstTabSections().getArray("contents").objects().mapNotNull { s ->
    val g = s.getObject("gridRenderer"); val t = g.at("header", "gridHeaderRenderer", "title").runsText(); val m = g.getArray("items").objects().mapNotNull { it.getObject("musicNavigationButtonRenderer").toMood() }; MoodSection(t, m).takeIf { t.isNotEmpty() && m.isNotEmpty() }
}
internal fun parseChartsPage(response: JsonObject): Pair<List<Track>, String?> {
    val shelves = parseHomePage(response).shelves
    val directSongs = shelves.flatMap { it.items }.filterIsInstance<HomeItem.Song>().map { it.track }.distinctBy { it.id }
    val playlistId = shelves.flatMap { it.items }.filterIsInstance<HomeItem.PlaylistCard>().firstOrNull()?.playlist?.id
    return directSongs to playlistId
}
internal fun parsePlaylistBrowseSongs(response: JsonObject): List<Track> {
    val sections = response.at("contents", "twoColumnBrowseResultsRenderer", "secondaryContents", "sectionListRenderer").takeIf { it.isNotEmpty() } ?: response.firstTabSections()
    return sections.getArray("contents").objects().flatMap { sec ->
        val shelf = sec.getObject("musicPlaylistShelfRenderer").takeIf(JsonObject::isNotEmpty) ?: sec.getObject("musicShelfRenderer")
        shelf.getArray("contents").objects().mapNotNull { it.getObject("musicResponsiveListItemRenderer").takeIf(JsonObject::isNotEmpty)?.toSong()?.track }
    }.distinctBy { it.id }
}

private fun JsonObject.firstTabSections() = at("contents", "singleColumnBrowseResultsRenderer").getArray("tabs").objects().firstOrNull().orEmpty().at("tabRenderer", "content", "sectionListRenderer")
private fun JsonObject.toMood(): Mood? {
    val ep = at("clickCommand", "browseEndpoint"); if (ep.getString("browseId") != MOOD_PAGE_BROWSE_ID) return null
    return Mood(getObject("buttonText").getArray("runs").objects().firstOrNull()?.getString("text") ?: return null, getObject("solid").getNumber("leftStripeColor")?.toLong()?.toInt() ?: return null, ep.getString("params") ?: return null)
}
private fun JsonObject.toChip() = at("navigationEndpoint", "browseEndpoint").getString("params")?.let { MoodChip(getObject("text").runsText(), it, getBoolean("isSelected")) }
private fun JsonObject.toShelf(): HomeShelf? {
    val hdr = at("header", "musicCarouselShelfBasicHeaderRenderer"); val title = hdr.getObject("title").runsText().ifEmpty { return null }; val c = getArray("contents").objects()
    val rows = c.mapNotNull { it.getObject("musicResponsiveListItemRenderer").takeIf(JsonObject::isNotEmpty)?.toSong() }
    val items = (rows.ifEmpty { c.mapNotNull { it.getObject("musicTwoRowItemRenderer").takeIf(JsonObject::isNotEmpty)?.toCard() } }).distinctBy { it.id }.ifEmpty { return null }
    return HomeShelf(title, hdr.getObject("strapline").runsText().ifEmpty { null }, if (rows.isNotEmpty()) ShelfLayout.SONG_ROWS else ShelfLayout.CAROUSEL, items, hdr.at("moreContentButton", "buttonRenderer", "navigationEndpoint").toLink())
}
private fun JsonObject.toSong(): HomeItem.Song? {
    val cols = getArray("flexColumns").objects().map { it.at("musicResponsiveListItemFlexColumnRenderer", "text").getArray("runs").objects() }
    val vid = getObject("playlistItemData").getString("videoId")?.takeIf(::isVideoId) ?: return null; val title = cols.firstOrNull()?.firstOrNull()?.getString("text") ?: return null; val by = cols.getOrNull(1).orEmpty()
    val alb = cols.getOrNull(2)?.firstOrNull()?.takeIf { it.browseId()?.startsWith("MPREb_") == true }?.getString("text").orEmpty()
    return HomeItem.Song(Track(vid, title, by.beforeSeparator(), alb, 0, artwork(vid, getObject("thumbnail").thumbnails()), artistId = by.artistId()))
}
private fun JsonObject.toCard(): HomeItem? {
    val title = getObject("title").runsText().ifEmpty { return null }; val sub = getObject("subtitle").getArray("runs").objects(); val img = getObject("thumbnailRenderer").thumbnails(); val ep = getObject("navigationEndpoint")
    ep.getObject("watchEndpoint").getString("videoId")?.takeIf(::isVideoId)?.let { return HomeItem.Song(Track(it, title, sub.beforeSeparator(), "", 0, artwork(it, img), artistId = sub.artistId())) }
    val bid = ep.browseId() ?: return null
    return when (ep.at("browseEndpoint", "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig").getString("pageType")) {
        "MUSIC_PAGE_TYPE_PLAYLIST" -> bid.removePrefix("VL").takeIf(::isPlaylistId)?.let { HomeItem.PlaylistCard(Playlist(it, title, "", artwork(it, img), emptyList(), sub.joinText())) }
        "MUSIC_PAGE_TYPE_ALBUM" -> at("thumbnailOverlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchPlaylistEndpoint").getString("playlistId")?.takeIf { it.startsWith("OLAK5uy") }?.let { id ->
            val cr = sub.afterSeparator().ifEmpty { sub }; val yr = cr.lastOrNull()?.getString("text")?.takeIf(YEAR::matches)
            HomeItem.AlbumCard(Album(id, title, (if (yr != null) cr.dropLast(1) else cr).beforeSeparator(), yr?.toInt(), artwork(id, img), emptyList(), cr.artistId()))
        }
        "MUSIC_PAGE_TYPE_ARTIST" -> bid.takeIf(::isChannelId)?.let { HomeItem.ArtistCard(Artist(it, artistName(title), artwork(it, img))) }
        else -> null
    }
}
private fun JsonObject.toLink() = browseId()?.let { when { it.startsWith("VL") && isPlaylistId(it.removePrefix("VL")) -> ShelfLink.ToPlaylist(it.removePrefix("VL")); isChannelId(it) -> ShelfLink.ToArtist(it); else -> null } }
private fun JsonObject.browseId(): String? = getObject("navigationEndpoint").takeIf(JsonObject::isNotEmpty)?.browseId() ?: getObject("browseEndpoint").getString("browseId")
private fun JsonObject.thumbnails() = at("musicThumbnailRenderer", "thumbnail").getArray("thumbnails").objects().mapNotNull { i -> i.getString("url")?.let { Image(it, i.getInt("height"), i.getInt("width"), ResolutionLevel.UNKNOWN) } }
internal fun JsonObject.at(vararg keys: String): JsonObject = keys.fold(this) { acc, k -> acc.getObject(k) }
internal fun JsonObject.runsText() = getArray("runs").objects().joinText()
private fun List<JsonObject>.joinText() = joinToString("") { it.getString("text").orEmpty() }
private fun List<JsonObject>.beforeSeparator() = takeWhile { it.getString("text") != SEPARATOR }.joinText()
private fun List<JsonObject>.afterSeparator() = dropWhile { it.getString("text") != SEPARATOR }.drop(1)
private fun List<JsonObject>.artistId() = firstNotNullOfOrNull { it.browseId()?.takeIf(::isChannelId) }
internal fun JsonArray.objects() = filterIsInstance<JsonObject>()
internal fun JsonObject?.orEmpty() = this ?: JsonObject()
