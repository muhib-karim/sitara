package app.sitara.music.source.youtube

import app.sitara.music.core.common.InstantCatalogueCache
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ChartsSource
import app.sitara.music.source.api.FallbackStreamResolver
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.SearchSource
import app.sitara.music.source.api.SearchSuggestionSource
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.lyrics.LrcParser
import app.sitara.music.source.lyrics.LyricsCache
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Image.ResolutionLevel
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.generateContentPlaybackNonce
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getValidJsonResponseBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getYoutubeMusicClientVersion
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getYoutubeMusicHeaders
import org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ALBUMS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_ARTISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_PLAYLISTS
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

internal const val BROWSER_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
internal const val MOOD_PAGE_BROWSE_ID = "FEmusic_moods_and_genres_category"
internal const val CHARTS_BROWSE_ID = "FEmusic_charts"
private const val SEPARATOR = " • "; private const val LYRICS_NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
private const val LYRICS_BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
private const val HEX = "0123456789abcdef"

private val SHARED_YT_HTTP = OkHttpClient()
private val PLAYABLE_FORMATS = listOf(MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA, MediaFormat.M4A)
private val PLAYABLE_MIME_TYPES = listOf("audio/webm", "audio/mp4")
private val YEAR = Regex("\\d{4}"); private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}"); private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]+"); private val SPACES = Regex("\\s+")
private val WATCH_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"); private val SHORT_HOSTS = setOf("youtu.be", "www.youtu.be")
private val THUMBNAIL_SIZE = Regex("=w\\d+-h\\d+"); private val AVATAR_SIZE = Regex("=s\\d+(?=-|$)")
private val COVER_COLORS = listOf(listOf(0xFFF2A93B.toInt(), 0xFF7A3E12.toInt()), listOf(0xFF4F6DF5.toInt(), 0xFF1B1F4B.toInt()), listOf(0xFFE5677F.toInt(), 0xFF4A1530.toInt()), listOf(0xFF2BB39A.toInt(), 0xFF0E3B3A.toInt()), listOf(0xFF9A7BFF.toInt(), 0xFF2B1D5C.toInt()), listOf(0xFFF07B4F.toInt(), 0xFF3D1A12.toInt()))

fun installNewPipe() = NewPipe.init(OkHttpDownloader(SHARED_YT_HTTP.newBuilder().readTimeout(30, TimeUnit.SECONDS).build()))

class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: NpRequest): NpResponse {
        val builder = Request.Builder().url(request.url()).apply { request.headers().forEach { (n, vs) -> vs.forEach { addHeader(n, it) } } }
        if (request.headers().keys.none { it.equals("User-Agent", true) }) builder.header("User-Agent", BROWSER_USER_AGENT)
        val body = request.dataToSend()?.toRequestBody() ?: if (request.httpMethod() == "POST") ByteArray(0).toRequestBody() else null
        return client.newCall(builder.method(request.httpMethod(), body).build()).execute().use { res ->
            if (res.code == 429) throw ReCaptchaException("Rate limited by ${res.request.url.host}", request.url())
            NpResponse(res.code, res.message, res.headers.toMultimap(), res.body.string(), res.request.url.toString())
        }
    }
}

fun youTubeStreamResolver(quality: () -> AudioQuality): StreamResolver = FallbackStreamResolver(youTubeStreamRoutes(quality))
internal fun youTubeStreamRoutes(quality: () -> AudioQuality): List<StreamResolver> = listOf(
    YouTubeStreamResolver(quality),
    ClientStreamResolver("youtube-visionos", quality) { YoutubeStreamHelper.getVisionOsPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), it, generateContentPlaybackNonce()) },
    ClientStreamResolver("youtube-ios", quality) { YoutubeStreamHelper.getIosPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), it, generateContentPlaybackNonce(), null) },
)

class YouTubeStreamResolver(private val quality: () -> AudioQuality) : StreamResolver {
    override val id = "youtube"
    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        val info = runInterruptible(Dispatchers.IO) { StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=${track.id}") }
        return selectAudioStream(info.audioStreams, quality()) ?: throw IOException("No playable audio stream for ${track.id}")
    }
}

internal class ClientStreamResolver(override val id: String, private val quality: () -> AudioQuality, private val playerResponse: (String) -> JsonObject) : StreamResolver {
    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        val response = runInterruptible(Dispatchers.IO) { playerResponse(track.id) }
        val playability = response.getObject("playabilityStatus"); val status = playability.getString("status")
        if (!status.equals("OK", true)) throw IOException("$id refused ${track.id}: $status \"${playability.getString("reason")}\"")
        return selectAudioFormat(response.at("streamingData").getArray("adaptiveFormats").objects(), quality()) ?: throw IOException("$id has no playable audio format for ${track.id}")
    }
}

internal fun selectAudioStream(streams: List<AudioStream>, quality: AudioQuality = AudioQuality.HIGH) = streams
    .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.content.startsWith("https://") && it.format in PLAYABLE_FORMATS }
    .let { p -> p.filterNot { it.audioTrackType == AudioTrackType.DUBBED || it.audioTrackType == AudioTrackType.DESCRIPTIVE }.ifEmpty { p } }
    .let { byQuality(it, quality, { s -> s.averageBitrate }, { s -> PLAYABLE_FORMATS.indexOf(s.format) }) }
    ?.let { ResolvedStream(it.content, it.format!!.mimeType, it.averageBitrate.coerceAtLeast(0), expiresAtMs(it.content), codec = when (it.format!!) { MediaFormat.WEBMA_OPUS -> "Opus"; MediaFormat.WEBMA -> "Vorbis"; else -> "AAC" }) }

internal fun selectAudioFormat(formats: List<JsonObject>, quality: AudioQuality = AudioQuality.HIGH) = formats
    .filter { it.getString("url").orEmpty().startsWith("https://") && it.container() in PLAYABLE_MIME_TYPES }
    .let { p -> p.filter { it.getObject("audioTrack").getBoolean("audioIsDefault", true) }.ifEmpty { p } }
    .let { byQuality(it, quality, { f -> f.bitrate() / 1_000 }, { f -> PLAYABLE_MIME_TYPES.indexOf(f.container()) }) }
    ?.let {
        val c = it.getString("mimeType").orEmpty().substringAfter("codecs=", "").trim('"', ' ').lowercase()
        ResolvedStream(it.getString("url"), it.container(), it.bitrate() / 1_000, expiresAtMs(it.getString("url")), codec = when { c.startsWith("opus") -> "Opus"; c.startsWith("vorbis") -> "Vorbis"; c.startsWith("mp4a") -> "AAC"; else -> null })
    }

private fun <T> byQuality(streams: List<T>, quality: AudioQuality, kbps: (T) -> Int, rank: (T) -> Int): T? {
    val cands = streams.filter { kbps(it) > 0 }.ifEmpty { streams }; val lo = compareBy(kbps).thenBy(rank); val hi = compareBy(kbps).thenByDescending(rank)
    return when (quality) { AudioQuality.AUTO, AudioQuality.HIGH -> cands.maxWithOrNull(hi); AudioQuality.NORMAL -> cands.filter { kbps(it) <= 96 }.maxWithOrNull(hi) ?: cands.minWithOrNull(lo); AudioQuality.DATA_SAVER -> cands.minWithOrNull(lo) }
}
private fun JsonObject.container() = getString("mimeType").orEmpty().substringBefore(';').trim()
private fun JsonObject.bitrate() = getInt("averageBitrate").takeIf { it > 0 } ?: getInt("bitrate")
private fun expiresAtMs(url: String) = queryParam(url.substringAfter('?', ""), "expire")?.toLongOrNull()?.times(1_000)

fun sponsorBlockClient(): SponsorBlockClient = SponsorBlockClient(SHARED_YT_HTTP.newBuilder().callTimeout(2_500, TimeUnit.MILLISECONDS).build())

class SponsorBlockClient(private val client: OkHttpClient, private val baseUrl: HttpUrl = "https://sponsor.ajay.app/".toHttpUrl()) : SponsorBlockSource {
    private val cacheLock = Any(); private val cache = object : LinkedHashMap<String, List<SponsorSegment>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<SponsorSegment>>): Boolean = size > CACHE_CAPACITY
    }

    override suspend fun segments(videoId: String): List<SponsorSegment> {
        val id = videoId.trim(); if (id.isEmpty() || id.startsWith("local:")) return emptyList()
        synchronized(cacheLock) { cache[id] }?.let { return it }
        val url = baseUrl.newBuilder().addPathSegments("api/skipSegments/${sha256Prefix4(id)}").addQueryParameter("categories", CATEGORIES_QUERY).build()
        return try {
            val parsed = runInterruptible(Dispatchers.IO) {
                client.newCall(Request.Builder().url(url).header("User-Agent", SPONSOR_BLOCK_USER_AGENT).build()).execute().use { res ->
                    when { res.code == 404 -> emptyList(); !res.isSuccessful -> null; else -> parseSegments(id, res.body.string()) }
                }
            } ?: return emptyList()
            synchronized(cacheLock) { cache[id] = parsed }; parsed
        } catch (e: CancellationException) { throw e } catch (_: IOException) { emptyList() } catch (_: JsonParserException) { emptyList() } catch (_: Exception) { emptyList() }
    }

    private fun parseSegments(videoId: String, json: String): List<SponsorSegment> {
        val out = mutableListOf<SponsorSegment>()
        for (entry in JsonParser.array().from(json).filterIsInstance<JsonObject>()) {
            if (entry.getString("videoID") != videoId) continue
            for (seg in entry.getArray("segments")?.filterIsInstance<JsonObject>().orEmpty()) {
                val action = seg.getString("actionType"); if (action != null && action != "skip") continue
                val cat = parseCategory(seg.getString("category")) ?: continue; val (s, e) = parseBounds(seg.getArray("segment") ?: continue) ?: continue
                out += SponsorSegment(s, e, cat)
            }
        }
        return out.sortedBy { it.startMs }
    }
    private fun parseBounds(bounds: JsonArray): Pair<Long, Long>? {
        if (bounds.size < 2) return null; val s = (bounds[0] as? Number)?.toDouble() ?: return null; val e = (bounds[1] as? Number)?.toDouble() ?: return null
        if (!s.isFinite() || !e.isFinite()) return null; val startMs = (s * 1_000.0).roundToLong().coerceAtLeast(0L); val endMs = (e * 1_000.0).roundToLong()
        return if (endMs > startMs) startMs to endMs else null
    }
    private fun parseCategory(raw: String?): SponsorCategory? = when (raw?.lowercase(Locale.ROOT)) { "music_offtopic" -> SponsorCategory.MUSIC_OFFTOPIC; "intro" -> SponsorCategory.INTRO; "outro" -> SponsorCategory.OUTRO; "sponsor" -> SponsorCategory.SPONSOR; "selfpromo", "self_promo" -> SponsorCategory.SELF_PROMO; "interaction" -> SponsorCategory.INTERACTION; else -> null }

    companion object {
        private const val CACHE_CAPACITY = 128; private const val SPONSOR_BLOCK_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
        private const val CATEGORIES_QUERY = """["sponsor","selfpromo","interaction","intro","outro","music_offtopic"]"""
        internal fun sha256Prefix4(videoId: String): String {
            val d = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
            val b0 = d[0].toInt() and 0xFF; val b1 = d[1].toInt() and 0xFF
            return charArrayOf(HEX[b0 ushr 4], HEX[b0 and 15], HEX[b1 ushr 4], HEX[b1 and 15]).concatToString()
        }
    }
}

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
internal fun musicResults(query: String, filter: SearchFilter, items: List<InfoItem>) = SearchResults.empty(query).let { e ->
    when (filter) {
        SearchFilter.SONGS -> e.copy(tracks = items.filterIsInstance<StreamInfoItem>().tracks())
        SearchFilter.ALBUMS -> e.copy(albums = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toAlbum() }.distinctBy { it.id })
        SearchFilter.ARTISTS -> e.copy(artists = items.filterIsInstance<ChannelInfoItem>().mapNotNull { it.toArtist() }.distinctBy { it.id })
        SearchFilter.PLAYLISTS -> e.copy(playlists = items.filterIsInstance<PlaylistInfoItem>().mapNotNull { it.toPlaylist() }.distinctBy { it.id })
    }
}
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
    return shelves.flatMap { it.items }.filterIsInstance<HomeItem.Song>().map { it.track }.distinctBy { it.id } to shelves.flatMap { it.items }.filterIsInstance<HomeItem.PlaylistCard>().firstOrNull()?.playlist?.id
}
internal fun parsePlaylistBrowseSongs(response: JsonObject): List<Track> {
    val sections = response.at("contents", "twoColumnBrowseResultsRenderer", "secondaryContents", "sectionListRenderer").takeIf { it.isNotEmpty() } ?: response.firstTabSections()
    return sections.getArray("contents").objects().flatMap { sec ->
        val shelf = sec.getObject("musicPlaylistShelfRenderer").takeIf(JsonObject::isNotEmpty) ?: sec.getObject("musicShelfRenderer")
        shelf.getArray("contents").objects().mapNotNull { it.getObject("musicResponsiveListItemRenderer").takeIf(JsonObject::isNotEmpty)?.toSong()?.track }
    }.distinctBy { it.id }
}
private fun JsonObject.firstTabSections() = at("contents", "singleColumnBrowseResultsRenderer").getArray("tabs").objects().firstOrNull().orEmpty().at("tabRenderer", "content", "sectionListRenderer")
private fun JsonObject.toMood(): Mood? { val ep = at("clickCommand", "browseEndpoint"); if (ep.getString("browseId") != MOOD_PAGE_BROWSE_ID) return null; return Mood(getObject("buttonText").getArray("runs").objects().firstOrNull()?.getString("text") ?: return null, getObject("solid").getNumber("leftStripeColor")?.toLong()?.toInt() ?: return null, ep.getString("params") ?: return null) }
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
        "MUSIC_PAGE_TYPE_ALBUM" -> at("thumbnailOverlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchPlaylistEndpoint").getString("playlistId")?.takeIf { it.startsWith("OLAK5uy") }?.let { id -> val cr = sub.afterSeparator().ifEmpty { sub }; val yr = cr.lastOrNull()?.getString("text")?.takeIf(YEAR::matches); HomeItem.AlbumCard(Album(id, title, (if (yr != null) cr.dropLast(1) else cr).beforeSeparator(), yr?.toInt(), artwork(id, img), emptyList(), cr.artistId())) }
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

class YouTubeMusicSource : SearchSource, SearchSuggestionSource, ChartsSource, HomeFeedSource, MoodsSource, BrowseSource, RadioSource {
    private val service = ServiceList.YouTube
    @Volatile private var visitorData: String? = null
    private fun <K : Any, V : Any> cache(max: Int, fresh: Int, stale: Int) = InstantCatalogueCache<K, V>(max, fresh.minutes, stale.minutes)
    private val searchCache = cache<Pair<String, SearchFilter>, SearchResults>(48, 3, 20); private val suggestionsCache = cache<String, List<String>>(64, 5, 30)
    private val homeCache = cache<String, HomePage>(16, 4, 30); private val moodsCache = cache<String, List<MoodSection>>(4, 15, 60)
    private val moodPageCache = cache<String, HomePage>(24, 10, 30); private val albumCache = cache<String, Album>(48, 10, 60)
    private val artistCache = cache<String, ArtistPage>(48, 10, 60); private val playlistCache = cache<String, Playlist>(32, 5, 30)
    private val trendingCache = cache<String, Chart>(8, 10, 60)

    override suspend fun search(query: String, filter: SearchFilter) = query.trim().let { q ->
        if (q.isEmpty()) {
            SearchResults.empty(query)
        } else {
            searchCache.getOrLoad(q.lowercase(Locale.ROOT) to filter) {
                videoIdFromLink(q)?.let { id -> SearchResults(q, listOf(streamInfo(id).toTrack()), emptyList(), emptyList()) } ?: musicResults(q, filter, musicSearch(q, filter.extractorFilter))
            }
        }
    }
    override suspend fun artist(id: String) = if (!isChannelId(id)) {
        null
    } else {
        artistCache.getOrLoad(id) {
            val ch = io { ChannelInfo.getInfo(service, "https://www.youtube.com/channel/$id") }
            coroutineScope { val rel = async { ch.tabs.firstOrNull { ChannelTabs.ALBUMS in it.contentFilters }?.let { io { ChannelTabInfo.getInfo(service, it) }.relatedItems }.orEmpty() }; artistPage(ch, rel.await(), async { musicSearch(artistName(ch.name), MUSIC_SONGS) }.await()) }
        }
    }
    override suspend fun album(id: String) = if (!isPlaylistId(id)) null else albumCache.getOrLoad(id) { playlistWithItems(id).let { (i, it) -> albumPage(id, i.name, i.uploaderName, i.uploaderUrl, i.thumbnails, it) } }
    override suspend fun playlist(id: String) = if (!isPlaylistId(id)) null else playlistCache.getOrLoad(id) { playlistWithItems(id).let { (i, it) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, it) } }
    suspend fun wholePlaylist(id: String, limit: Int) = if (!isPlaylistId(id)) null else playlistWithItems(id, limit).let { (i, it) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, it) }
    override suspend fun radio(seed: Track, exclude: Set<String>) = if (!isVideoId(seed.id)) null else songsFrom(streamInfo(seed.id).relatedItems, exclude + seed.id)
    override suspend fun trending() = (Locale.getDefault().country.ifEmpty { FALLBACK_COUNTRY }).let { c -> trendingCache.getOrLoad(c) { try { chart(c) } catch (e: UnsupportedContentInCountryException) { if (c == FALLBACK_COUNTRY) throw e else chart(FALLBACK_COUNTRY) } } }
    private suspend fun chart(country: String): Chart {
        val kioskTracks = try { songsFrom(io { service.kioskList.getExtractorById("trending_music", null).apply { forceContentCountry(ContentCountry(country)); fetchPage() }.let(KioskInfo::getInfo) }.relatedItems) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        if (kioskTracks.isNotEmpty()) return Chart(chartLabel(country), kioskTracks)
        val (direct, playlistId) = parseChartsPage(postMusic(BROWSE_URL, mapOf("browseId" to CHARTS_BROWSE_ID), country))
        return Chart(chartLabel(country), direct.ifEmpty { playlistId?.let { parsePlaylistBrowseSongs(postMusic(BROWSE_URL, mapOf("browseId" to if (it.startsWith("VL")) it else "VL$it"), country)) }.orEmpty() })
    }
    override suspend fun home(chip: MoodChip?) = homeCache.getOrLoad("${Locale.getDefault().toLanguageTag()}:${chip?.params.orEmpty()}") { musicHome(BROWSE_URL, mapOf("browseId" to "FEmusic_home") + chip?.let { mapOf("params" to it.params) }.orEmpty()).also { if (chip == null && it.shelves.isEmpty()) throw IOException("YouTube Music sent a Home with nothing to show") } }
    override suspend fun moreHome(continuation: String) = URLEncoder.encode(continuation, Charsets.UTF_8).let { t -> musicHome("$BROWSE_URL&ctoken=$t&continuation=$t&type=next", emptyMap()) }
    private suspend fun musicHome(url: String, fields: Map<String, String>) = music(url, fields).also { it.getObject("responseContext").getString("visitorData")?.let { v -> visitorData = v } }.let(::parseHomePage)
    override suspend fun suggestions(query: String) = query.trim().let { q -> if (q.isEmpty()) emptyList() else suggestionsCache.getOrLoad(q.lowercase(Locale.ROOT)) { parseSuggestions(music(SUGGESTIONS_URL, mapOf("input" to q))) } }
    override suspend fun moods() = moodsCache.getOrLoad(Locale.getDefault().toLanguageTag()) { parseMoods(music(BROWSE_URL, mapOf("browseId" to "FEmusic_moods_and_genres"))).ifEmpty { throw IOException("YouTube Music sent no moods or genres") } }
    override suspend fun moodPage(params: String) = moodPageCache.getOrLoad("${Locale.getDefault().toLanguageTag()}:$params") { parseHomePage(music(BROWSE_URL, mapOf("browseId" to MOOD_PAGE_BROWSE_ID, "params" to params))) }
    internal suspend fun music(url: String, fields: Map<String, String>): JsonObject = postMusic(url, fields)

    private suspend fun postMusic(url: String, fields: Map<String, String>, country: String? = null): JsonObject = io {
        val loc = Locale.getDefault()
        val cl = JsonObject.builder().`object`("context").`object`("client").value("clientName", "WEB_REMIX").value("clientVersion", getYoutubeMusicClientVersion()).value("hl", loc.language.ifEmpty { "en" }).value("gl", country?.takeIf(String::isNotEmpty) ?: loc.country.ifEmpty { FALLBACK_COUNTRY })
        visitorData?.let { cl.value("visitorData", it) }; val req = cl.end().end(); fields.forEach { (k, v) -> req.value(k, v) }
        val hdrs = getYoutubeMusicHeaders() + visitorData?.let { mapOf("X-Goog-Visitor-Id" to listOf(it)) }.orEmpty()
        JsonParser.`object`().from(getValidJsonResponseBody(NewPipe.getDownloader().postWithContentTypeJson(url, hdrs, JsonWriter.string(req.done()).toByteArray())))
    }
    private suspend fun streamInfo(id: String) = io { StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$id") }
    private suspend fun playlistWithItems(id: String, limit: Int = 500): Pair<PlaylistInfo, List<StreamInfoItem>> {
        val url = "https://www.youtube.com/playlist?list=$id"; val info = io { PlaylistInfo.getInfo(service, url) }
        val items = info.relatedItems.toMutableList(); var next = info.nextPage.takeIf { info.hasNextPage() }
        while (next != null && items.size < limit) { val p = next; val more = io { PlaylistInfo.getMoreItems(service, url, p) }; items += more.items; next = more.nextPage.takeIf { more.hasNextPage() } }
        return info to items.take(limit)
    }
    private suspend fun musicSearch(query: String, filter: String): List<InfoItem> { val info = io { SearchInfo.getInfo(service, service.searchQHFactory.fromQuery(query, listOf(filter), "")) }; if (info.relatedItems.isEmpty()) info.errors.firstOrNull()?.let { throw it }; return info.relatedItems }
    private suspend fun <T> io(block: () -> T) = runInterruptible(Dispatchers.IO, block = block)
    private companion object { const val FALLBACK_COUNTRY = "GB"; const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"; const val SUGGESTIONS_URL = "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false" }
}

fun YouTubeMusicSource.lyricsProvider(cache: LyricsCache): LyricsProvider = YouTubeMusicLyricsProvider(cache, fetch = ::music)

class YouTubeMusicLyricsProvider(private val cache: LyricsCache, private val clock: () -> Long = System::currentTimeMillis, private val fetch: suspend (String, Map<String, String>) -> JsonObject) : LyricsProvider {
    override val id = "youtube-music"; override val name = "YouTube Music"
    override suspend fun lyrics(track: Track): Lyrics? {
        if (!isVideoId(track.id)) return null; val now = clock()
        val answer = cache.get(track.id)?.takeIf { it.plain != null || now - it.fetchedAtMs < LYRICS_NOT_FOUND_RETRY_MS }
            ?: run { val found = lyricsBrowseId(fetch(NEXT_URL, mapOf("videoId" to track.id)))?.let { parseLyricsPage(fetch(LYRICS_BROWSE_URL, mapOf("browseId" to it))) }; CachedLyrics(null, found?.text, now, licensor = found?.licensor) }
                .also { try { cache.put(track.id, it) } catch (e: CancellationException) { throw e } catch (_: Exception) {} }
        return LrcParser.parse(answer.plain ?: return null).takeIf { it.lines.isNotEmpty() }?.copy(source = name, licensor = answer.licensor, matched = LyricsSong(track.title, track.artist, track.durationMs))
    }
}

internal data class MusicLyrics(val text: String, val licensor: String?)
internal fun lyricsBrowseId(next: JsonObject): String? {
    val tabs = next.at("contents", "singleColumnMusicWatchNextResultsRenderer", "tabbedRenderer", "watchNextTabbedResultsRenderer").getArray("tabs").objects()
    if (tabs.isEmpty()) throw IOException("YouTube Music sent a watch page without its tabs")
    return tabs.map { it.at("tabRenderer", "endpoint", "browseEndpoint") }.firstOrNull { it.at("browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig").getString("pageType") == "MUSIC_PAGE_TYPE_TRACK_LYRICS" }?.getString("browseId")
}
internal fun parseLyricsPage(page: JsonObject): MusicLyrics? {
    val shelf = page.at("contents", "sectionListRenderer").getArray("contents").objects().map { it.getObject("musicDescriptionShelfRenderer") }.firstOrNull { it.isNotEmpty() } ?: return null
    val text = shelf.getObject("description").runsText().takeIf { it.isNotBlank() } ?: return null
    return MusicLyrics(text, shelf.getObject("footer").runsText().substringAfter(':').trim().takeIf { it.isNotEmpty() })
}
