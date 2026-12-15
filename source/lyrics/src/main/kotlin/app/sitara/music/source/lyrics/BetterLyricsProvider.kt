package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonParser
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

fun betterLyrics(): LyricsProvider = BetterLyricsProvider(lyricsHttpClient(10))

class BetterLyricsProvider(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://lyrics-api.boidu.dev/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "betterlyrics"
    override val name: String = "BetterLyrics"

    override suspend fun lyrics(track: Track): Lyrics? {
        val query = lyricsQuery(track)
        val url = baseUrl.newBuilder().addPathSegments("getLyrics")
            .addQueryParameter("s", query.title).addQueryParameter("a", query.artist)
            .apply { if (track.durationMs > 0) addQueryParameter("d", (track.durationMs / 1_000).toString()) }.build()
        val (code, body) = client.httpGet(url)
        if (code !in 200..299) return null
        val ttml = runCatching {
            val trimmed = body.trim()
            if (trimmed.startsWith("{")) JsonParser.`object`().from(trimmed).getString("ttml") else trimmed
        }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return TtmlParser.parse(ttml, source = name, matched = LyricsSong(query.title, query.artist, track.durationMs))
    }
}
