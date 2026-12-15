package app.sitara.music.source.youtube

import app.sitara.music.core.common.InstantCatalogueCache
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ChartsSource
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.SearchSource
import app.sitara.music.source.api.SearchSuggestionSource
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import kotlin.time.Duration.Companion.minutes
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

class YouTubeMusicSource :
    SearchSource, SearchSuggestionSource, ChartsSource, HomeFeedSource, MoodsSource, BrowseSource, RadioSource {
    private val service = ServiceList.YouTube
    @Volatile private var visitorData: String? = null

    private val searchCache = InstantCatalogueCache<Pair<String, SearchFilter>, SearchResults>(48, 3.minutes, 20.minutes)
    private val suggestionsCache = InstantCatalogueCache<String, List<String>>(64, 5.minutes, 30.minutes)
    private val homeCache = InstantCatalogueCache<String, HomePage>(16, 4.minutes, 30.minutes)
    private val moodsCache = InstantCatalogueCache<String, List<MoodSection>>(4, 15.minutes, 60.minutes)
    private val moodPageCache = InstantCatalogueCache<String, HomePage>(24, 10.minutes, 30.minutes)
    private val albumCache = InstantCatalogueCache<String, Album>(48, 10.minutes, 60.minutes)
    private val artistCache = InstantCatalogueCache<String, ArtistPage>(48, 10.minutes, 60.minutes)
    private val playlistCache = InstantCatalogueCache<String, Playlist>(32, 5.minutes, 30.minutes)
    private val trendingCache = InstantCatalogueCache<String, Chart>(8, 10.minutes, 60.minutes)

    override suspend fun search(query: String, filter: SearchFilter): SearchResults {
        val q = query.trim()
        if (q.isEmpty()) return SearchResults.empty(query)
        return searchCache.getOrLoad(q.lowercase(Locale.ROOT) to filter) {
            videoIdFromLink(q)?.let { id ->
                return@getOrLoad SearchResults(q, listOf(io { StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=$id") }.toTrack()), emptyList(), emptyList())
            }
            musicResults(q, filter, musicSearch(q, filter.extractorFilter))
        }
    }

    override suspend fun artist(id: String): ArtistPage? = if (!isChannelId(id)) {
        null
    } else {
        artistCache.getOrLoad(id) {
            val channel = io { ChannelInfo.getInfo(service, "https://www.youtube.com/channel/$id") }
            coroutineScope {
                val releases = async {
                    channel.tabs.firstOrNull { ChannelTabs.ALBUMS in it.contentFilters }?.let { io { ChannelTabInfo.getInfo(service, it) }.relatedItems }.orEmpty()
                }
                val songs = async { musicSearch(artistName(channel.name), MUSIC_SONGS) }
                artistPage(channel, releases.await(), songs.await())
            }
        }
    }

    override suspend fun album(id: String): Album? = if (!isPlaylistId(id)) {
        null
    } else {
        albumCache.getOrLoad(id) { playlistWithItems(id).let { (i, items) -> albumPage(id, i.name, i.uploaderName, i.uploaderUrl, i.thumbnails, items) } }
    }

    override suspend fun playlist(id: String): Playlist? = if (!isPlaylistId(id)) {
        null
    } else {
        playlistCache.getOrLoad(id) { playlistWithItems(id).let { (i, items) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, items) } }
    }

    suspend fun wholePlaylist(id: String, limit: Int): Playlist? = if (!isPlaylistId(id)) {
        null
    } else {
        playlistWithItems(id, limit).let { (i, items) -> playlistPage(id, i.name, i.uploaderName, i.thumbnails, items) }
    }

    override suspend fun radio(seed: Track, exclude: Set<String>): List<Track>? = if (!isVideoId(seed.id)) {
        null
    } else {
        songsFrom(io { StreamInfo.getInfo(service, "https://www.youtube.com/watch?v=${seed.id}") }.relatedItems, exclude + seed.id)
    }

    override suspend fun trending(): Chart {
        val country = Locale.getDefault().country.ifEmpty { FALLBACK_COUNTRY }
        return trendingCache.getOrLoad(country) {
            try {
                chart(country)
            } catch (e: UnsupportedContentInCountryException) {
                if (country == FALLBACK_COUNTRY) throw e else chart(FALLBACK_COUNTRY)
            }
        }
    }

    private suspend fun chart(country: String): Chart {
        val info = io {
            service.kioskList.getExtractorById(TRENDING_MUSIC_KIOSK, null).apply {
                forceContentCountry(ContentCountry(country))
                fetchPage()
            }.let(KioskInfo::getInfo)
        }
        if (info.relatedItems.isEmpty()) info.errors.firstOrNull()?.let { throw it }
        return Chart(chartLabel(country), songsFrom(info.relatedItems))
    }

    override suspend fun home(chip: MoodChip?): HomePage = homeCache.getOrLoad("${Locale.getDefault().toLanguageTag()}:${chip?.params.orEmpty()}") {
        musicHome(BROWSE_URL, mapOf("browseId" to HOME_BROWSE_ID) + chip?.let { mapOf("params" to it.params) }.orEmpty()).also {
            if (chip == null && it.shelves.isEmpty()) throw IOException("YouTube Music sent a Home with nothing to show")
        }
    }

    override suspend fun moreHome(continuation: String): HomePage {
        val token = URLEncoder.encode(continuation, Charsets.UTF_8)
        return musicHome("$BROWSE_URL&ctoken=$token&continuation=$token&type=next", emptyMap())
    }

    private suspend fun musicHome(url: String, fields: Map<String, String>): HomePage {
        val response = music(url, fields)
        response.getObject("responseContext").getString("visitorData")?.let { visitorData = it }
        return parseHomePage(response)
    }

    override suspend fun suggestions(query: String): List<String> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        return suggestionsCache.getOrLoad(q.lowercase(Locale.ROOT)) { parseSuggestions(music(SUGGESTIONS_URL, mapOf("input" to q))) }
    }

    override suspend fun moods(): List<MoodSection> = moodsCache.getOrLoad(Locale.getDefault().toLanguageTag()) {
        parseMoods(music(BROWSE_URL, mapOf("browseId" to MOODS_BROWSE_ID))).ifEmpty { throw IOException("YouTube Music sent no moods or genres") }
    }

    override suspend fun moodPage(params: String): HomePage = moodPageCache.getOrLoad("${Locale.getDefault().toLanguageTag()}:$params") {
        parseHomePage(music(BROWSE_URL, mapOf("browseId" to MOOD_PAGE_BROWSE_ID, "params" to params)))
    }

    internal suspend fun music(url: String, fields: Map<String, String>): JsonObject {
        val locale = Locale.getDefault()
        return io {
            val client = JsonObject.builder().`object`("context").`object`("client")
                .value("clientName", "WEB_REMIX")
                .value("clientVersion", getYoutubeMusicClientVersion())
                .value("hl", locale.language.ifEmpty { "en" })
                .value("gl", locale.country.ifEmpty { FALLBACK_COUNTRY })
            visitorData?.let { client.value("visitorData", it) }
            val request = client.end().end()
            fields.forEach { (k, v) -> request.value(k, v) }
            val body = JsonWriter.string(request.done()).toByteArray()
            val headers = getYoutubeMusicHeaders() + visitorData?.let { mapOf("X-Goog-Visitor-Id" to listOf(it)) }.orEmpty()
            JsonParser.`object`().from(getValidJsonResponseBody(NewPipe.getDownloader().postWithContentTypeJson(url, headers, body)))
        }
    }

    private suspend fun playlistWithItems(id: String, limit: Int = MAX_PLAYLIST_ITEMS): Pair<PlaylistInfo, List<StreamInfoItem>> {
        val url = "https://www.youtube.com/playlist?list=$id"
        val info = io { PlaylistInfo.getInfo(service, url) }
        val items = info.relatedItems.toMutableList()
        var next = info.nextPage.takeIf { info.hasNextPage() }
        while (next != null && items.size < limit) {
            val page = next
            val more = io { PlaylistInfo.getMoreItems(service, url, page) }
            items += more.items
            next = more.nextPage.takeIf { more.hasNextPage() }
        }
        return info to items.take(limit)
    }

    private suspend fun musicSearch(query: String, filter: String): List<InfoItem> {
        val info = io { SearchInfo.getInfo(service, service.searchQHFactory.fromQuery(query, listOf(filter), "")) }
        if (info.relatedItems.isEmpty()) info.errors.firstOrNull()?.let { throw it }
        return info.relatedItems
    }

    private suspend fun <T> io(block: () -> T): T = runInterruptible(Dispatchers.IO, block = block)

    private companion object {
        const val MAX_PLAYLIST_ITEMS = 500
        const val TRENDING_MUSIC_KIOSK = "trending_music"
        const val FALLBACK_COUNTRY = "GB"
        const val HOME_BROWSE_ID = "FEmusic_home"
        const val MOODS_BROWSE_ID = "FEmusic_moods_and_genres"
        const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
        const val SUGGESTIONS_URL = "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false"
    }
}
