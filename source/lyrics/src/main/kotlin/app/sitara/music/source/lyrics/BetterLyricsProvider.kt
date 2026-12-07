package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonParser
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** BetterLyrics TTML word-synced provider with sensible timeouts. */
fun betterLyrics(): LyricsProvider =
    BetterLyricsProvider(OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build())

/**
 * Word-level TTML lyrics provider (supporting duet alignment and background vocals via [TtmlParser]).
 * Gracefully returns null if no TTML match is found.
 */
class BetterLyricsProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://lyrics-api.boidu.dev/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "betterlyrics"
    override val name: String = "BetterLyrics"

    override suspend fun lyrics(track: Track): Lyrics? {
        val query = lyricsQuery(track)
        val url = baseUrl.newBuilder()
            .addPathSegments("getLyrics")
            .addQueryParameter("s", query.title)
            .addQueryParameter("a", query.artist)
            .apply {
                if (track.durationMs > 0) addQueryParameter("d", (track.durationMs / 1_000).toString())
            }
            .build()
        val request = Request.Builder().url(url).header("User-Agent", LRCLIB_USER_AGENT).build()
        val body = runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } ?: return null

        val ttml = runCatching {
            val trimmed = body.trim()
            if (trimmed.startsWith("{")) {
                JsonParser.`object`().from(trimmed).getString("ttml")
            } else {
                trimmed
            }
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null

        val matched = LyricsSong(query.title, query.artist, track.durationMs)
        return TtmlParser.parse(ttml, source = name, matched = matched)
    }
}
