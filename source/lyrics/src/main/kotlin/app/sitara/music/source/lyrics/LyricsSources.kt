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
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private const val SOURCE_TIMEOUT_MS = 10_000L
private const val NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
internal const val LRCLIB_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
internal const val DURATION_TOLERANCE_S = 2.0

data class LyricsQuery(val title: String, val artist: String)
private val VIDEO_LABEL = Regex("""\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val BRACKETED_FEATURE = Regex("""\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val TRAILING_FEATURE = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
private val PIPE_SUFFIX = Regex("""\s+\|.*$"""); private val ARTIST_DASH = Regex("""\s+[-–—]\s+""")
private val VERSION = Regex("""^(remaster|live|version|edit|mix|radio|acoustic|demo|mono|stereo)""", RegexOption.IGNORE_CASE)
private val JOINED_WORDS = Regex("""(?<=\p{Ll})(?=\p{Lu})""")

fun lyricsQuery(track: Track): LyricsQuery {
    val title = track.title.replace(PIPE_SUFFIX, "").replace(VIDEO_LABEL, "").replace(BRACKETED_FEATURE, "").trim()
    val ch = track.artist.removeSuffix(" - Topic").trim()
    val artist = if (ch.endsWith("VEVO")) ch.removeSuffix("VEVO").trim().let { if (' ' in it) it else it.replace(JOINED_WORDS, " ") } else ch
    val parts = title.split(ARTIST_DASH, limit = 2)
    return if (parts.size == 2 && parts.all { it.isNotBlank() } && !VERSION.containsMatchIn(parts[1])) {
        LyricsQuery(parts[1].replace(TRAILING_FEATURE, "").trim(), parts[0].replace(TRAILING_FEATURE, "").trim())
    } else {
        LyricsQuery(title.replace(TRAILING_FEATURE, "").trim(), artist)
    }
}

data class LyricsMatch(val providerId: String, val lyrics: Lyrics)
interface LyricsChoices { suspend fun get(trackId: String): String?; suspend fun put(trackId: String, providerId: String) }
interface LyricsCache { suspend fun get(trackId: String): CachedLyrics?; suspend fun put(trackId: String, lyrics: CachedLyrics) }

internal fun lyricsHttpClient(timeoutSeconds: Long): OkHttpClient = OkHttpClient.Builder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
internal suspend fun OkHttpClient.httpGet(url: HttpUrl): Pair<Int, String> =
    runInterruptible(Dispatchers.IO) { newCall(Request.Builder().url(url).header("User-Agent", LRCLIB_USER_AGENT).build()).execute().use { it.code to it.body.string() } }
internal fun String.parseJsonObject(source: String): JsonObject = try { JsonParser.`object`().from(this) } catch (e: JsonParserException) { throw IOException("$source answered something other than JSON", e) }

internal fun parseLrcOrNull(synced: String?, plain: String?, durationMs: Long, source: String? = null, matched: LyricsSong? = null): Lyrics? =
    when { synced != null -> LrcParser.parse(synced, durationMs.takeIf { it > 0 }); plain != null -> LrcParser.parse(plain); else -> null }
        ?.takeIf { it.lines.isNotEmpty() }?.copy(source = source, matched = matched)

internal suspend fun LyricsCache.resolveCachedLyrics(track: Track, sourceName: String, clock: () -> Long, lookUp: suspend (Long) -> CachedLyrics): Lyrics? {
    val now = clock()
    val answer = get(track.id)?.takeIf { it.synced != null || it.plain != null || now - it.fetchedAtMs < NOT_FOUND_RETRY_MS }
        ?: lookUp(now).also { try { put(track.id, it) } catch (e: CancellationException) { throw e } catch (_: Exception) {} }
    return parseLrcOrNull(answer.synced, answer.plain, track.durationMs, sourceName, answer.matched)
}

class LyricsSources(private val providers: List<LyricsProvider>, private val choices: LyricsChoices, private val timeoutMs: Long = SOURCE_TIMEOUT_MS) {
    val names: List<String> = providers.map { it.name }
    suspend fun lookUp(track: Track): List<LyricsMatch> {
        val answers = coroutineScope { providers.map { async { answer(it, track) } }.awaitAll() }
        val found = rank(track, answers.mapNotNull { it.getOrNull() })
        if (found.isEmpty()) answers.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        val picked = choices.get(track.id); return found.sortedByDescending { it.providerId == picked }
    }
    fun lookUpStream(track: Track): Flow<List<LyricsMatch>> = channelFlow {
        val picked = choices.get(track.id); val mutex = Mutex(); val collected = mutableListOf<LyricsMatch>(); var firstError: Throwable? = null
        coroutineScope {
            providers.forEach { p -> launch {
                val res = answer(p, track); val m = res.getOrNull()
                if (m != null) {
                    send(mutex.withLock { collected += m; rank(track, collected).sortedByDescending { it.providerId == picked } })
                } else {
                    res.exceptionOrNull()?.let { err -> mutex.withLock { if (firstError == null) firstError = err } }
                }
            } }
        }
        if (mutex.withLock { collected.isEmpty() }) { firstError?.let { throw it }; send(emptyList()) }
    }
    suspend fun choose(track: Track, providerId: String) = choices.put(track.id, providerId)
    private suspend fun answer(p: LyricsProvider, track: Track) = try { Result.success(withTimeout(timeoutMs) { p.lyrics(track) }?.let { LyricsMatch(p.id, it) }) } catch (e: TimeoutCancellationException) { Result.failure(IOException("${p.name} did not answer in time", e)) } catch (e: CancellationException) { throw e } catch (e: Exception) { Result.failure(e) }
}

private fun rank(track: Track, found: List<LyricsMatch>): List<LyricsMatch> {
    val q = lyricsQuery(track)
    return found.sortedWith(
        compareByDescending<LyricsMatch> { it.lyrics.synced }.thenByDescending { m -> m.lyrics.lines.any { it.isWordSynced } }
            .thenByDescending { m -> (m.lyrics.matched?.durationMs ?: 0).let { l -> l > 0 && track.durationMs > 0 && abs(l - track.durationMs) <= DURATION_TOLERANCE_S * 1_000 } }
            .thenByDescending { m -> m.lyrics.matched?.let { s -> (s.title.equals(track.title, true) || s.title.equals(q.title, true)) && (s.artist.equals(track.artist, true) || s.artist.equals(q.artist, true)) } == true },
    )
}
