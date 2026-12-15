package app.sitara.music.source.youtube

import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.lyrics.LrcParser
import app.sitara.music.source.lyrics.LyricsCache
import com.grack.nanojson.JsonObject
import java.io.IOException
import kotlinx.coroutines.CancellationException

private const val NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
private const val NEXT_URL = "https://music.youtube.com/youtubei/v1/next?prettyPrint=false"
private const val BROWSE_URL = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
private const val LYRICS_PAGE = "MUSIC_PAGE_TYPE_TRACK_LYRICS"

fun YouTubeMusicSource.lyricsProvider(cache: LyricsCache): LyricsProvider = YouTubeMusicLyricsProvider(cache, fetch = ::music)

class YouTubeMusicLyricsProvider(
    private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis,
    private val fetch: suspend (url: String, fields: Map<String, String>) -> JsonObject,
) : LyricsProvider {
    override val id: String = "youtube-music"
    override val name: String = "YouTube Music"

    override suspend fun lyrics(track: Track): Lyrics? {
        if (!isVideoId(track.id)) return null
        val now = clock()
        val answer = cache.get(track.id)?.takeIf { it.plain != null || now - it.fetchedAtMs < NOT_FOUND_RETRY_MS }
            ?: lookUp(track.id, now).also { remember(track.id, it) }
        return LrcParser.parse(answer.plain ?: return null).takeIf { it.lines.isNotEmpty() }
            ?.copy(source = name, licensor = answer.licensor, matched = LyricsSong(track.title, track.artist, track.durationMs))
    }

    private suspend fun lookUp(videoId: String, now: Long): CachedLyrics {
        val found = lyricsBrowseId(fetch(NEXT_URL, mapOf("videoId" to videoId)))?.let { parseLyricsPage(fetch(BROWSE_URL, mapOf("browseId" to it))) }
        return CachedLyrics(synced = null, plain = found?.text, fetchedAtMs = now, licensor = found?.licensor)
    }

    private suspend fun remember(trackId: String, answer: CachedLyrics) {
        try {
            cache.put(trackId, answer)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            return
        }
    }
}

internal data class MusicLyrics(val text: String, val licensor: String?)

internal fun lyricsBrowseId(next: JsonObject): String? {
    val tabs = next.getObject("contents").getObject("singleColumnMusicWatchNextResultsRenderer").getObject("tabbedRenderer")
        .getObject("watchNextTabbedResultsRenderer").getArray("tabs").objects()
    if (tabs.isEmpty()) throw IOException("YouTube Music sent a watch page without its tabs")
    return tabs.map { it.getObject("tabRenderer").getObject("endpoint").getObject("browseEndpoint") }
        .firstOrNull { it.getObject("browseEndpointContextSupportedConfigs").getObject("browseEndpointContextMusicConfig").getString("pageType") == LYRICS_PAGE }
        ?.getString("browseId")
}

internal fun parseLyricsPage(page: JsonObject): MusicLyrics? {
    val shelf = page.getObject("contents").getObject("sectionListRenderer").getArray("contents").objects()
        .map { it.getObject("musicDescriptionShelfRenderer") }.firstOrNull { it.isNotEmpty() } ?: return null
    val text = shelf.getObject("description").runsText().takeIf { it.isNotBlank() } ?: return null
    return MusicLyrics(text, shelf.getObject("footer").runsText().substringAfter(':').trim().takeIf { it.isNotEmpty() })
}
