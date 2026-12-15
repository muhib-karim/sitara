package app.sitara.music.source.spotify

import app.sitara.music.core.model.SPOTIFY_PUBLIC_LIMIT
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

class SpotifyException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) {
    enum class Reason { NOT_FOUND, UNREADABLE }
}

fun spotifyEmbedReader(): SpotifyEmbedReader = SpotifyEmbedReader(OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build())

class SpotifyEmbedReader(private val client: OkHttpClient, private val baseUrl: HttpUrl = "https://open.spotify.com/".toHttpUrl()) {
    suspend fun read(link: SpotifyLink): SourceSongList {
        val kind = if (link.kind == SpotifyLink.Kind.PLAYLIST) "playlist" else "album"
        val url = baseUrl.newBuilder().addPathSegments("embed/$kind/${link.id}").build()
        val page = runInterruptible(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { res ->
                when {
                    res.code == 404 -> throw SpotifyException(SpotifyException.Reason.NOT_FOUND)
                    !res.isSuccessful -> throw IOException("Spotify answered ${res.code}")
                    else -> res.body.string()
                }
            }
        }
        return parseEmbedPage(page)
    }
}

internal fun parseEmbedPage(page: String): SourceSongList {
    val json = NEXT_DATA.find(page)?.groupValues?.get(1) ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
    val props = try {
        JsonParser.`object`().from(json).getObject("props")?.getObject("pageProps")
    } catch (e: JsonParserException) {
        throw SpotifyException(SpotifyException.Reason.UNREADABLE, e)
    } ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
    if (props.getInt("status", 200) == 404) throw SpotifyException(SpotifyException.Reason.NOT_FOUND)
    val entity = props.getObject("state")?.getObject("data")?.getObject("entity")
    val tracks = entity?.takeIf { it.containsKey("trackList") }?.getArray("trackList") ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
    val album = if (entity.getString("type") == "album") entity.getString("name").orEmpty() else ""
    val songs = tracks.filterIsInstance<JsonObject>().mapNotNull { t ->
        val title = t.getString("title")?.trim().orEmpty()
        if (title.isEmpty()) return@mapNotNull null
        val artists = t.getString("subtitle").orEmpty().split(',').map { it.replace('\u00A0', ' ').trim() }.filter(String::isNotEmpty)
        SourceSong(title = title, artist = artists.joinToString(", "), album = album, durationMs = t.getLong("duration").takeIf { it > 0 })
    }
    return SourceSongList(entity.getString("name").orEmpty(), songs, truncated = tracks.size >= EMBED_LIMIT)
}

const val EMBED_LIMIT = SPOTIFY_PUBLIC_LIMIT
private val NEXT_DATA = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
