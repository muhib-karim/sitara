package app.sitara.music.source.lyrics

import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import java.io.IOException
import java.util.Base64
import kotlin.math.abs
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

fun kugouLyrics(cache: LyricsCache): LyricsProvider = KugouLyricsProvider(lyricsHttpClient(20), cache)

class KugouLyricsProvider(
    private val client: OkHttpClient,
    private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: HttpUrl = "https://lyrics.kugou.com/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "kugou"
    override val name: String = "KuGou"

    override suspend fun lyrics(track: Track): Lyrics? = cache.resolveCachedLyrics(track, name, clock) { lookUp(track, it) }

    private suspend fun lookUp(track: Track, now: Long): CachedLyrics {
        val query = lyricsQuery(track)
        val body = get("search") {
            addQueryParameter("ver", "1").addQueryParameter("man", "yes").addQueryParameter("client", "pc")
            addQueryParameter("keyword", if (query.artist.isBlank()) query.title else "${query.artist} - ${query.title}")
            if (track.durationMs > 0) addQueryParameter("duration", track.durationMs.toString())
        }
        val candidates = parse(body).getArray("candidates")?.filterIsInstance<JsonObject>().orEmpty()
        val pick = candidates.firstOrNull { matches(it, query.title, query.artist, track.durationMs) } ?: return CachedLyrics(null, null, now)
        val download = parse(
            get("download") {
                addQueryParameter("ver", "1").addQueryParameter("client", "pc").addQueryParameter("fmt", "lrc").addQueryParameter("charset", "utf8")
                addQueryParameter("id", pick.getString("id").orEmpty()).addQueryParameter("accesskey", pick.getString("accesskey").orEmpty())
            },
        )
        val text = download.getString("content")?.let {
            runCatching { String(Base64.getMimeDecoder().decode(it), Charsets.UTF_8) }.getOrNull()
        }?.let { withoutCredits(it, pick.getString("song").orEmpty(), pick.getString("singer").orEmpty()) }
            ?: return CachedLyrics(null, null, now)
        val matched = LyricsSong(pick.getString("song").orEmpty(), pick.getString("singer").orEmpty(), pick.getLong("duration"))
        val synced = TIMESTAMP.containsMatchIn(text)
        return CachedLyrics(text.takeIf { synced }, text.takeIf { !synced }, now, matched)
    }

    private fun parse(body: String): JsonObject = try {
        JsonParser.`object`().from(body)
    } catch (e: JsonParserException) {
        throw IOException("KuGou answered something other than JSON", e)
    }

    private suspend fun get(path: String, query: HttpUrl.Builder.() -> Unit): String {
        val url = baseUrl.newBuilder().addPathSegments(path).apply(query).build()
        val (code, body) = client.httpGet(url)
        if (code !in 200..299) throw IOException("KuGou answered $code for ${url.encodedPath}")
        return body
    }
}

internal const val KUGOU_DURATION_TOLERANCE_MS = 3_000L
private const val TITLE_SHARE = 0.75
private val TIMESTAMP = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""")
private val NOTES = Regex("""\([^)]*\)|\[[^\]]*]|（[^）]*）""")
private val ARTIST_SEPARATORS = Regex("""\s*(?:,|、|/|&|;|\bfeat\.?|\bft\.?|\band\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
private val CREDIT = Regex(
    """^\s*(?:lyrics?|lyricist|words|music|composed|composer|written|writer|arranged|arranger|produced|producer|mixed|mastered|recorded|vocals?|""" +
        """作词|作曲|词|曲|编曲|制作人|制作|混音|母带|录音|和声|监制|出品|发行)(?:\s*by)?\s*[:：]""",
    RegexOption.IGNORE_CASE,
)

internal fun matches(candidate: JsonObject, title: String, artist: String, durationMs: Long): Boolean {
    val length = candidate.getLong("duration")
    if (durationMs > 0 && length > 0 && abs(length - durationMs) > KUGOU_DURATION_TOLERANCE_MS) return false
    val wanted = title.replace(NOTES, " ").normalised()
    val found = candidate.getString("song").orEmpty().replace(NOTES, " ").normalised()
    if (wanted.isEmpty() || found.isEmpty()) return false
    val shorter = minOf(wanted.length, found.length).toDouble()
    val titleMatches = wanted == found || ((wanted in found || found in wanted) && shorter / maxOf(wanted.length, found.length) >= TITLE_SHARE)
    val wantedArtists = artist.artistNames()
    return titleMatches && (wantedArtists.isEmpty() || candidate.getString("singer").orEmpty().artistNames().any { it in wantedArtists })
}

private fun String.artistNames(): List<String> = split(ARTIST_SEPARATORS).map { it.normalised() }.filter { it.isNotEmpty() }
private fun String.normalised() = lowercase().filter { it.isLetterOrDigit() }

internal fun withoutCredits(lrc: String, title: String, artist: String): String {
    val result = mutableListOf<String>()
    var sung = false
    val titleKey = title.normalised()
    val artistKey = artist.normalised()
    for (line in lrc.lines()) {
        val text = line.replace(TIMESTAMP, "").trim()
        if (!sung && TIMESTAMP.containsMatchIn(line)) {
            val key = text.normalised()
            val repeatsSong = titleKey.isNotEmpty() && titleKey in key && artistKey.isNotEmpty() && artistKey in key && " - " in text
            if (text.isEmpty() || CREDIT.containsMatchIn(text) || repeatsSong) continue
            sung = true
        }
        result += line
    }
    return result.joinToString("\n").trim()
}
