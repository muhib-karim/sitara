package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

fun simpMusicLyrics(): LyricsProvider = SimpMusicLyricsProvider(lyricsHttpClient(10))

class SimpMusicLyricsProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://api-lyrics.simpmusic.org/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "simpmusic"
    override val name: String = "SimpMusic"

    override suspend fun lyrics(track: Track): Lyrics? {
        val query = lyricsQuery(track)
        val url = baseUrl.newBuilder().addPathSegments("v1/search")
            .addQueryParameter("q", "${query.title} ${query.artist}".trim()).build()
        val (code, body) = client.httpGet(url)
        if (code !in 200..299) return null
        val items = runCatching { JsonParser.`object`().from(body) }.getOrNull()
            ?.getArray("data")?.filterIsInstance<JsonObject>().orEmpty()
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
            best.getString("title").orEmpty().ifBlank { query.title },
            best.getString("artist").orEmpty().ifBlank { query.artist },
            (best.getDouble("duration") * 1_000).toLong().coerceAtLeast(0L),
        )
        return parsed.takeIf { it.lines.isNotEmpty() }?.copy(source = name, matched = matched)
    }
}
