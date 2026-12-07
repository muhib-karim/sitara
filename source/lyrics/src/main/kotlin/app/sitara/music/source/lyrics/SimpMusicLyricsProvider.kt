package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

/** SimpMusic community lyrics provider with sensible timeouts. */
fun simpMusicLyrics(): LyricsProvider =
    SimpMusicLyricsProvider(OkHttpClient.Builder().callTimeout(10, TimeUnit.SECONDS).build())

/**
 * Synced and plain lyrics from SimpMusic's public lyrics catalog.
 * Returns null gracefully on network/format errors so other providers in the waterfall continue uninterrupted.
 */
class SimpMusicLyricsProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://api-lyrics.simpmusic.org/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "simpmusic"
    override val name: String = "SimpMusic"

    override suspend fun lyrics(track: Track): Lyrics? {
        val query = lyricsQuery(track)
        val url = baseUrl.newBuilder()
            .addPathSegments("v1/search")
            .addQueryParameter("q", "${query.title} ${query.artist}".trim())
            .build()
        val request = Request.Builder().url(url).header("User-Agent", LRCLIB_USER_AGENT).build()
        val body = runInterruptible(Dispatchers.IO) {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body.string() else null
            }
        } ?: return null

        val root = runCatching { JsonParser.`object`().from(body) }.getOrNull() ?: return null
        val items = root.getArray("data")?.filterIsInstance<JsonObject>().orEmpty()
        val best = items.firstOrNull { !it.getString("syncedLyrics").isNullOrBlank() }
            ?: items.firstOrNull { !it.getString("plainLyrics").isNullOrBlank() }
            ?: return null

        val rawSynced = best.getString("syncedLyrics")?.takeIf { it.isNotBlank() }
        val rawPlain = best.getString("plainLyrics")?.takeIf { it.isNotBlank() }
        val parsed = when {
            rawSynced != null -> LrcParser.parse(rawSynced, track.durationMs.takeIf { it > 0 })
            rawPlain != null -> LrcParser.parse(rawPlain)
            else -> return null
        }
        val matched = LyricsSong(
            title = best.getString("title").orEmpty().ifBlank { query.title },
            artist = best.getString("artist").orEmpty().ifBlank { query.artist },
            durationMs = (best.getDouble("duration") * 1_000).toLong().coerceAtLeast(0L),
        )
        return parsed.takeIf { it.lines.isNotEmpty() }?.copy(source = name, matched = matched)
    }
}
