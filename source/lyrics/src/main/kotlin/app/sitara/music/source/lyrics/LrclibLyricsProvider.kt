package app.sitara.music.source.lyrics

import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val LRCLIB_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
private const val NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
internal const val DURATION_TOLERANCE_S = 2.0

interface LyricsCache {
    suspend fun get(trackId: String): CachedLyrics?

    suspend fun put(trackId: String, lyrics: CachedLyrics)
}

internal fun lyricsHttpClient(timeoutSeconds: Long): OkHttpClient =
    OkHttpClient.Builder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()

internal suspend fun OkHttpClient.httpGet(url: HttpUrl): Pair<Int, String> {
    val request = Request.Builder().url(url).header("User-Agent", LRCLIB_USER_AGENT).build()
    return runInterruptible(Dispatchers.IO) { newCall(request).execute().use { it.code to it.body.string() } }
}

internal suspend fun LyricsCache.resolveCachedLyrics(
    track: Track,
    sourceName: String,
    clock: () -> Long,
    lookUp: suspend (Long) -> CachedLyrics,
): Lyrics? {
    val now = clock()
    val answer = get(track.id)?.takeIf { it.synced != null || it.plain != null || now - it.fetchedAtMs < NOT_FOUND_RETRY_MS }
        ?: lookUp(now).also {
            try {
                put(track.id, it)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    val synced = answer.synced
    val plain = answer.plain
    val lyrics = when {
        synced != null -> LrcParser.parse(synced, track.durationMs.takeIf { it > 0 })
        plain != null -> LrcParser.parse(plain)
        else -> return null
    }
    return lyrics.takeIf { it.lines.isNotEmpty() }?.copy(source = sourceName, matched = answer.matched)
}

fun lrclibLyrics(cache: LyricsCache): LyricsProvider = LrclibLyricsProvider(lyricsHttpClient(20), cache)

class LrclibLyricsProvider(
    private val client: OkHttpClient,
    private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis,
    private val baseUrl: HttpUrl = "https://lrclib.net/".toHttpUrl(),
) : LyricsProvider {
    override val id: String = "lrclib"
    override val name: String = "LRCLIB"

    override suspend fun lyrics(track: Track): Lyrics? = cache.resolveCachedLyrics(track, name, clock) { lookUp(track, it) }

    private suspend fun lookUp(track: Track, now: Long): CachedLyrics {
        var failure: IOException? = null
        var match: JsonObject? = null
        for (query in listOf(lyricsQuery(track), LyricsQuery(track.title, track.artist)).distinct()) {
            match = try { find(query, track.durationMs) } catch (e: IOException) { failure = failure ?: e; null }
            if (match != null) break
        }
        if (match == null && failure != null) throw failure
        val matched = match?.let { LyricsSong(it.getString("trackName").orEmpty(), it.getString("artistName").orEmpty(), (it.getDouble("duration") * 1_000).toLong()) }
        return CachedLyrics(match?.text("syncedLyrics"), match?.text("plainLyrics"), now, matched)
    }

    private suspend fun find(query: LyricsQuery, durationMs: Long): JsonObject? {
        var failure: IOException? = null
        val exact = try {
            get("api/get") {
                addQueryParameter("track_name", query.title)
                addQueryParameter("artist_name", query.artist)
                if (durationMs > 0) addQueryParameter("duration", (durationMs / 1_000).toString())
            }?.let { JsonParser.`object`().from(it) }
        } catch (e: IOException) {
            failure = e
            null
        }
        val found = exact ?: get("api/search") {
            addQueryParameter("track_name", query.title)
            addQueryParameter("artist_name", query.artist)
        }?.let { bestMatch(JsonParser.array().from(it).filterIsInstance<JsonObject>(), (durationMs / 1_000.0).takeIf { durationMs > 0 }) }
        if (found == null && failure != null) throw failure
        return found
    }

    private suspend fun get(path: String, query: HttpUrl.Builder.() -> Unit): String? {
        val url = baseUrl.newBuilder().addPathSegments(path).apply(query).build()
        val (code, body) = client.httpGet(url)
        return when {
            code in 200..299 -> body
            code == 404 -> null
            else -> throw IOException("LRCLIB answered $code for ${url.encodedPath}")
        }
    }
}

internal fun bestMatch(results: List<JsonObject>, seconds: Double?): JsonObject? {
    val sameLength = results.filter { seconds == null || abs(it.getDouble("duration") - seconds) <= DURATION_TOLERANCE_S }
    return sameLength.firstOrNull { it.text("syncedLyrics") != null } ?: sameLength.firstOrNull { it.text("plainLyrics") != null }
}

private fun JsonObject.text(key: String): String? = getString(key)?.takeIf { it.isNotBlank() }
