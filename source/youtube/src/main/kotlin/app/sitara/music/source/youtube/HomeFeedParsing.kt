package app.sitara.music.source.youtube

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.Track
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Image.ResolutionLevel

private const val SEPARATOR = " • "
private val YEAR = Regex("\\d{4}")

internal fun parseHomePage(response: JsonObject): HomePage {
    val sections = response.getObject("continuationContents").getObject("sectionListContinuation").takeIf { it.isNotEmpty() }
        ?: response.getObject("contents").getObject("singleColumnBrowseResultsRenderer").getArray("tabs").objects().firstOrNull().orEmpty()
            .getObject("tabRenderer").getObject("content").getObject("sectionListRenderer")
    return HomePage(
        chips = sections.getObject("header").getObject("chipCloudRenderer").getArray("chips").objects().mapNotNull { it.getObject("chipCloudChipRenderer").toChip() },
        shelves = sections.getArray("contents").objects().mapNotNull { it.getObject("musicCarouselShelfRenderer").toShelf() },
        continuation = sections.getArray("continuations").objects().firstOrNull().orEmpty().getObject("nextContinuationData").getString("continuation"),
    )
}

private fun JsonObject.toChip(): MoodChip? =
    getObject("navigationEndpoint").getObject("browseEndpoint").getString("params")?.let { MoodChip(getObject("text").runsText(), it, getBoolean("isSelected")) }

private fun JsonObject.toShelf(): HomeShelf? {
    val header = getObject("header").getObject("musicCarouselShelfBasicHeaderRenderer")
    val title = header.getObject("title").runsText().ifEmpty { return null }
    val contents = getArray("contents").objects()
    val rows = contents.mapNotNull { it.getObject("musicResponsiveListItemRenderer").takeIf(JsonObject::isNotEmpty)?.toSong() }
    val items = (rows.ifEmpty { contents.mapNotNull { it.getObject("musicTwoRowItemRenderer").takeIf(JsonObject::isNotEmpty)?.toCard() } }).distinctBy { it.id }.ifEmpty { return null }
    return HomeShelf(
        title, header.getObject("strapline").runsText().ifEmpty { null },
        if (rows.isNotEmpty()) ShelfLayout.SONG_ROWS else ShelfLayout.CAROUSEL, items,
        header.getObject("moreContentButton").getObject("buttonRenderer").getObject("navigationEndpoint").toLink(),
    )
}

private fun JsonObject.toSong(): HomeItem.Song? {
    val cols = getArray("flexColumns").objects().map { it.getObject("musicResponsiveListItemFlexColumnRenderer").getObject("text").getArray("runs").objects() }
    val videoId = getObject("playlistItemData").getString("videoId")?.takeIf(::isVideoId) ?: return null
    val title = cols.firstOrNull()?.firstOrNull()?.getString("text") ?: return null
    val byline = cols.getOrNull(1).orEmpty()
    val album = cols.getOrNull(2)?.firstOrNull()?.takeIf { it.browseId()?.startsWith("MPREb_") == true }?.getString("text").orEmpty()
    return HomeItem.Song(Track(videoId, title, byline.beforeSeparator(), album, 0, artwork(videoId, getObject("thumbnail").thumbnails()), artistId = byline.artistId()))
}

private fun JsonObject.toCard(): HomeItem? {
    val title = getObject("title").runsText().ifEmpty { return null }
    val subtitle = getObject("subtitle").getArray("runs").objects()
    val images = getObject("thumbnailRenderer").thumbnails()
    val endpoint = getObject("navigationEndpoint")
    endpoint.getObject("watchEndpoint").getString("videoId")?.takeIf(::isVideoId)?.let { id ->
        return HomeItem.Song(Track(id, title, subtitle.beforeSeparator(), "", 0, artwork(id, images), artistId = subtitle.artistId()))
    }
    val browseId = endpoint.browseId() ?: return null
    return when (endpoint.pageType()) {
        "MUSIC_PAGE_TYPE_PLAYLIST" -> browseId.removePrefix("VL").takeIf(::isPlaylistId)?.let {
            HomeItem.PlaylistCard(Playlist(it, title, "", artwork(it, images), emptyList(), curator = subtitle.joinText()))
        }
        "MUSIC_PAGE_TYPE_ALBUM" -> getObject("thumbnailOverlay").getObject("musicItemThumbnailOverlayRenderer").getObject("content")
            .getObject("musicPlayButtonRenderer").getObject("playNavigationEndpoint").getObject("watchPlaylistEndpoint").getString("playlistId")
            ?.takeIf { it.startsWith("OLAK5uy") }?.let { id ->
                val credits = subtitle.afterSeparator().ifEmpty { subtitle }
                val year = credits.lastOrNull()?.getString("text")?.takeIf(YEAR::matches)
                val artists = (if (year != null) credits.dropLast(1) else credits).beforeSeparator()
                HomeItem.AlbumCard(Album(id, title, artists, year?.toInt(), artwork(id, images), emptyList(), credits.artistId()))
            }
        "MUSIC_PAGE_TYPE_ARTIST" -> browseId.takeIf(::isChannelId)?.let { HomeItem.ArtistCard(Artist(it, artistName(title), artwork(it, images))) }
        else -> null
    }
}

private fun JsonObject.toLink(): ShelfLink? {
    val browseId = browseId() ?: return null
    return when {
        browseId.startsWith("VL") && isPlaylistId(browseId.removePrefix("VL")) -> ShelfLink.ToPlaylist(browseId.removePrefix("VL"))
        isChannelId(browseId) -> ShelfLink.ToArtist(browseId)
        else -> null
    }
}

private fun JsonObject.browseId(): String? = getObject("navigationEndpoint").takeIf(JsonObject::isNotEmpty)?.browseId()
    ?: getObject("browseEndpoint").getString("browseId")

private fun JsonObject.pageType(): String? = getObject("browseEndpoint").getObject("browseEndpointContextSupportedConfigs")
    .getObject("browseEndpointContextMusicConfig").getString("pageType")

private fun JsonObject.thumbnails(): List<Image> = getObject("musicThumbnailRenderer").getObject("thumbnail").getArray("thumbnails").objects()
    .mapNotNull { img -> img.getString("url")?.let { Image(it, img.getInt("height"), img.getInt("width"), ResolutionLevel.UNKNOWN) } }

internal fun JsonObject.runsText(): String = getArray("runs").objects().joinText()

private fun List<JsonObject>.joinText(): String = joinToString("") { it.getString("text").orEmpty() }

private fun List<JsonObject>.beforeSeparator(): String = takeWhile { it.getString("text") != SEPARATOR }.joinText()

private fun List<JsonObject>.afterSeparator(): List<JsonObject> = dropWhile { it.getString("text") != SEPARATOR }.drop(1)

private fun List<JsonObject>.artistId(): String? = firstNotNullOfOrNull { it.browseId()?.takeIf(::isChannelId) }

internal fun JsonArray.objects(): List<JsonObject> = filterIsInstance<JsonObject>()

internal fun JsonObject?.orEmpty(): JsonObject = this ?: JsonObject()
