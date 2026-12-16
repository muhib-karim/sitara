package app.sitara.music.source.spotify

import app.sitara.music.core.model.SPOTIFY_PUBLIC_LIMIT
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

const val EMBED_LIMIT = SPOTIFY_PUBLIC_LIMIT
private val NEXT_DATA = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
private val ID = Regex("[A-Za-z0-9]{22}"); private val SPACES = Regex("\\s+")
private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"

class SpotifyException(val reason: Reason, cause: Throwable? = null) : Exception(reason.name, cause) { enum class Reason { NOT_FOUND, UNREADABLE } }
fun spotifyEmbedReader(): SpotifyEmbedReader = SpotifyEmbedReader(OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build())

class SpotifyEmbedReader(private val client: OkHttpClient, private val baseUrl: HttpUrl = "https://open.spotify.com/".toHttpUrl()) {
    suspend fun read(link: SpotifyLink): SourceSongList {
        val kind = if (link.kind == SpotifyLink.Kind.PLAYLIST) "playlist" else "album"
        return parseEmbedPage(fetchEmbed("embed/$kind/${link.id}"))
    }

    suspend fun readTrack(trackIdOrLink: String): SourceSongList {
        val id = trackIdOrLink.trim().takeIf(ID::matches)
            ?: spotifyTrackIdFrom(trackIdOrLink)
            ?: throw SpotifyException(SpotifyException.Reason.NOT_FOUND)
        return parseEmbedPage(fetchEmbed("embed/track/$id"))
    }

    suspend fun readAny(text: String): SourceSongList? =
        spotifyLinkFrom(text)?.let { read(it) } ?: spotifyTrackIdFrom(text)?.let { readTrack(it) }

    private suspend fun fetchEmbed(pathSegments: String): String {
        val url = baseUrl.newBuilder().addPathSegments(pathSegments).build()
        return runInterruptible(Dispatchers.IO) {
            client.newCall(Request.Builder().url(url).header("User-Agent", USER_AGENT).build()).execute().use { res ->
                when {
                    res.code == 404 -> throw SpotifyException(SpotifyException.Reason.NOT_FOUND)
                    !res.isSuccessful -> throw IOException("Spotify answered ${res.code}")
                    else -> res.body.string()
                }
            }
        }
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
        ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
    if (entity.containsKey("trackList")) {
        val tracks = entity.getArray("trackList") ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
        val album = if (entity.getString("type") == "album") entity.getString("name").orEmpty() else ""
        val songs = tracks.filterIsInstance<JsonObject>().mapNotNull { t ->
            val title = t.getString("title")?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            SourceSong(title, cleanArtists(t.getString("subtitle")), album, t.getLong("duration").takeIf { it > 0 })
        }
        return SourceSongList(entity.getString("name").orEmpty(), songs, tracks.size >= EMBED_LIMIT)
    }
    val entityType = entity.getString("type") ?: entity.getString("entityType")
    if (entityType == "track") {
        val title = (entity.getString("title") ?: entity.getString("name"))?.trim()?.takeIf { it.isNotEmpty() }
            ?: throw SpotifyException(SpotifyException.Reason.UNREADABLE)
        val artists = cleanArtists(entity.getString("subtitle")).ifEmpty {
            entity.getArray("artists")?.filterIsInstance<JsonObject>()
                ?.mapNotNull { it.getString("name")?.replace('\u00A0', ' ')?.trim()?.takeIf(String::isNotEmpty) }
                ?.joinToString(", ")
                .orEmpty()
        }
        val album = entity.getObject("albumOfTrack")?.getString("name")?.trim().orEmpty()
            .ifEmpty { entity.getString("albumName").orEmpty().trim() }
        val song = SourceSong(title, artists, album, entity.getLong("duration").takeIf { it > 0 })
        return SourceSongList(title, listOf(song), truncated = false)
    }
    throw SpotifyException(SpotifyException.Reason.UNREADABLE)
}

private fun cleanArtists(raw: String?) =
    raw.orEmpty().split(',').map { it.replace('\u00A0', ' ').trim() }.filter(String::isNotEmpty).joinToString(", ")

fun spotifyLinkFrom(text: String): SpotifyLink? = text.trim().split(SPACES).firstNotNullOfOrNull { token ->
    if (token.startsWith("spotify:")) {
        token.split(':').takeIf { it.size == 3 }?.let { spotifyLink(it[1], it[2]) }
    } else {
        spotifyKindAndId(token)?.let { (k, id) -> spotifyLink(k, id) }
    }
}

fun spotifyTrackIdFrom(text: String): String? = text.trim().split(SPACES).firstNotNullOfOrNull { token ->
    val cleaned = token.trimEnd(',', '.', ';', ')', ']', '>')
    if (cleaned.startsWith("spotify:track:")) {
        cleaned.removePrefix("spotify:track:").substringBefore('?').takeIf(ID::matches)
    } else {
        spotifyKindAndId(cleaned)?.takeIf { (k, id) -> k == "track" && ID.matches(id) }?.second
    }
}
fun isSpotifySongLink(text: String) = text.trim().split(SPACES).any { it.startsWith("spotify:track:") || spotifyKindAndId(it)?.first == "track" }
private fun spotifyKindAndId(token: String) = runCatching { URI(if (token.startsWith("http")) token else "https://$token") }.getOrNull()
    ?.takeIf { it.host == "open.spotify.com" || it.host == "play.spotify.com" }?.path.orEmpty().split('/').filter(String::isNotEmpty)
    .dropWhile { it.startsWith("intl-") || it == "embed" }.takeIf { it.size >= 2 }?.let { it[0] to it[1] }
private fun spotifyLink(kind: String, id: String): SpotifyLink? = when { !ID.matches(id) -> null; kind == "playlist" -> SpotifyLink(SpotifyLink.Kind.PLAYLIST, id); kind == "album" -> SpotifyLink(SpotifyLink.Kind.ALBUM, id); else -> null }
