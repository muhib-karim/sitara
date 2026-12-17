package app.sitara.music.source.youtube

import app.sitara.music.core.common.InstantCatalogueCache
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ChartsSource
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.SearchSource
import app.sitara.music.source.api.SearchSuggestionSource
import app.sitara.music.source.lyrics.LrcParser
import app.sitara.music.source.lyrics.LyricsCache
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabInfo
import org.schabi.newpipe.extractor.channel.tabs.ChannelTabs
import org.schabi.newpipe.extractor.exceptions.UnsupportedContentInCountryException
import org.schabi.newpipe.extractor.kiosk.KioskInfo
import org.schabi.newpipe.extractor.localization.ContentCountry
import org.schabi.newpipe.extractor.playlist.PlaylistInfo
import org.schabi.newpipe.extractor.search.SearchInfo
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getValidJsonResponseBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getYoutubeMusicClientVersion
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.getYoutubeMusicHeaders
import org.schabi.newpipe.extractor.services.youtube.linkHandler.YoutubeSearchQueryHandlerFactory.MUSIC_SONGS
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem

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
            coroutineScope {
                val rel = async { ch.tabs.firstOrNull { ChannelTabs.ALBUMS in it.contentFilters }?.let { io { ChannelTabInfo.getInfo(service, it) }.relatedItems }.orEmpty() }
                artistPage(ch, rel.await(), async { musicSearch(artistName(ch.name), MUSIC_SONGS) }.await())
            }
        }
    }
    override suspend fun album(id: String) = if (!isPlaylistId(id)) null else albumCache.getOrLoad(id) { playlistWithItems(id).let { (i, it) -> albumPage(id, i.name, i.uploaderName, i.uploaderUrl, i.thumbnails, it) } }
    override suspend fun playlist(id: String) = if (!isPlaylistId(id)) null else playlistCache.getOrLoad(id) { playlistWithItems(id).let { (i, it) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, it) } }
    suspend fun wholePlaylist(id: String, limit: Int) = if (!isPlaylistId(id)) null else playlistWithItems(id, limit).let { (i, it) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, it) }
    override suspend fun radio(seed: Track, exclude: Set<String>) = if (!isVideoId(seed.id)) null else songsFrom(streamInfo(seed.id).relatedItems, exclude + seed.id)
    override suspend fun trending() = (Locale.getDefault().country.ifEmpty { FALLBACK_COUNTRY }).let { c -> trendingCache.getOrLoad(c) { try { chart(c) } catch (e: UnsupportedContentInCountryException) { if (c == FALLBACK_COUNTRY) throw e else chart(FALLBACK_COUNTRY) } } }
    private suspend fun chart(country: String): Chart {
        val kioskTracks = try {
            val info = io { service.kioskList.getExtractorById("trending_music", null).apply { forceContentCountry(ContentCountry(country)); fetchPage() }.let(KioskInfo::getInfo) }
            songsFrom(info.relatedItems)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (kioskTracks.isNotEmpty()) return Chart(chartLabel(country), kioskTracks)
        val (direct, playlistId) = parseChartsPage(postMusic(BROWSE_URL, mapOf("browseId" to CHARTS_BROWSE_ID), country))
        val tracks = direct.ifEmpty {
            playlistId?.let { id ->
                val browseId = if (id.startsWith("VL")) id else "VL$id"
                parsePlaylistBrowseSongs(postMusic(BROWSE_URL, mapOf("browseId" to browseId), country))
            }.orEmpty()
        }
        return Chart(chartLabel(country), tracks)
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

private const val LYRICS_NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
private const val LYRICS_BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"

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
