package app.sitara.music.source.lyrics

import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.LyricsWord
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import java.io.IOException
import java.net.ConnectException
import java.net.UnknownHostException
import java.text.BreakIterator
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToLong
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
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private const val SOURCE_TIMEOUT_MS = 10_000L
private const val NOT_FOUND_RETRY_MS = 7 * 24 * 60 * 60 * 1_000L
private const val MAX_QUERY_BYTES = 500
internal const val LRCLIB_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
internal const val DURATION_TOLERANCE_S = 2.0
internal const val KUGOU_DURATION_TOLERANCE_MS = 3_000L

private val SHARED_HTTP = OkHttpClient()
private val VIDEO_LABEL = Regex("""\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val BRACKETED_FEATURE = Regex("""\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val TRAILING_FEATURE = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
private val PIPE_SUFFIX = Regex("""\s+\|.*$"""); private val ARTIST_DASH = Regex("""\s+[-–—]\s+""")
private val VERSION = Regex("""^(remaster|live|version|edit|mix|radio|acoustic|demo|mono|stereo)""", RegexOption.IGNORE_CASE)
private val JOINED_WORDS = Regex("""(?<=\p{Ll})(?=\p{Lu})""")
private val TIMESTAMP = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]"""); private val NOTES = Regex("""\([^)]*\)|\[[^\]]*]|（[^）]*）""")
private val ARTIST_SEPARATORS = Regex("""\s*(?:,|、|/|&|;|\bfeat\.?|\bft\.?|\band\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
private val CREDIT = Regex("""^\s*(?:lyrics?|lyricist|words|music|composed|composer|written|writer|arranged|arranger|produced|producer|mixed|mastered|recorded|vocals?|作词|作曲|词|曲|编曲|制作人|制作|混音|母带|录音|和声|监制|出品|发行)(?:\s*by)?\s*[:：]""", RegexOption.IGNORE_CASE)

data class LyricsQuery(val title: String, val artist: String)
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

internal fun lyricsHttpClient(timeoutSeconds: Long): OkHttpClient = SHARED_HTTP.newBuilder().callTimeout(timeoutSeconds, TimeUnit.SECONDS).build()
internal suspend fun OkHttpClient.httpGet(url: HttpUrl): Pair<Int, String> =
    runInterruptible(Dispatchers.IO) { newCall(Request.Builder().url(url).header("User-Agent", LRCLIB_USER_AGENT).build()).execute().use { it.code to it.body.string() } }
internal fun String.parseJsonObject(source: String): JsonObject = try { JsonParser.`object`().from(this) } catch (e: JsonParserException) { throw IOException("$source answered something other than JSON", e) }
private suspend fun OkHttpClient.fetchOrNull(baseUrl: HttpUrl, path: String, source: String, allow404: Boolean = false, query: HttpUrl.Builder.() -> Unit): String? {
    val url = baseUrl.newBuilder().addPathSegments(path).apply(query).build(); val (code, body) = httpGet(url)
    return when { code in 200..299 -> body; allow404 && code == 404 -> null; else -> throw IOException("$source answered $code for ${url.encodedPath}") }
}

internal fun parseLrcOrNull(synced: String?, plain: String?, durationMs: Long, source: String? = null, matched: LyricsSong? = null): Lyrics? =
    when { synced != null -> LrcParser.parse(synced, durationMs.takeIf { it > 0 }); plain != null -> LrcParser.parse(plain); else -> null }?.takeIf { it.lines.isNotEmpty() }?.copy(source = source, matched = matched)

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

fun lrclibLyrics(cache: LyricsCache): LyricsProvider = LrclibLyricsProvider(lyricsHttpClient(20), cache)
fun kugouLyrics(cache: LyricsCache): LyricsProvider = KugouLyricsProvider(lyricsHttpClient(20), cache)
fun simpMusicLyrics(): LyricsProvider = SimpMusicLyricsProvider(lyricsHttpClient(10))
fun betterLyrics(): LyricsProvider = BetterLyricsProvider(lyricsHttpClient(10))

class LrclibLyricsProvider(
    private val client: OkHttpClient, private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis, private val baseUrl: HttpUrl = "https://lrclib.net/".toHttpUrl(),
) : LyricsProvider {
    override val id = "lrclib"; override val name = "LRCLIB"
    override suspend fun lyrics(track: Track) = cache.resolveCachedLyrics(track, name, clock) { lookUp(track, it) }
    private suspend fun lookUp(track: Track, now: Long): CachedLyrics {
        var fail: IOException? = null; var match: JsonObject? = null
        for (q in listOf(lyricsQuery(track), LyricsQuery(track.title, track.artist)).distinct()) { match = try { find(q, track.durationMs) } catch (e: IOException) { fail = fail ?: e; null }; if (match != null) break }
        if (match == null && fail != null) throw fail
        return CachedLyrics(match?.nonBlank("syncedLyrics"), match?.nonBlank("plainLyrics"), now, match?.let { LyricsSong(it.getString("trackName").orEmpty(), it.getString("artistName").orEmpty(), (it.getDouble("duration") * 1_000).toLong()) })
    }
    private suspend fun find(q: LyricsQuery, durationMs: Long): JsonObject? {
        var fail: IOException? = null
        val exact = try { client.fetchOrNull(baseUrl, "api/get", name, true) { addQueryParameter("track_name", q.title).addQueryParameter("artist_name", q.artist); if (durationMs > 0) addQueryParameter("duration", (durationMs / 1_000).toString()) }?.let { JsonParser.`object`().from(it) } } catch (e: IOException) { fail = e; null }
        val found = exact ?: client.fetchOrNull(baseUrl, "api/search", name, true) { addQueryParameter("track_name", q.title).addQueryParameter("artist_name", q.artist) }?.let { bestMatch(JsonParser.array().from(it).filterIsInstance<JsonObject>(), (durationMs / 1_000.0).takeIf { durationMs > 0 }) }
        if (found == null && fail != null) throw fail; return found
    }
}

internal fun bestMatch(results: List<JsonObject>, seconds: Double?): JsonObject? {
    val same = results.filter { seconds == null || abs(it.getDouble("duration") - seconds) <= DURATION_TOLERANCE_S }
    return same.firstOrNull { it.nonBlank("syncedLyrics") != null } ?: same.firstOrNull { it.nonBlank("plainLyrics") != null }
}
private fun JsonObject.nonBlank(key: String) = getString(key)?.takeIf { it.isNotBlank() }

class KugouLyricsProvider(
    private val client: OkHttpClient, private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis, private val baseUrl: HttpUrl = "https://lyrics.kugou.com/".toHttpUrl(),
) : LyricsProvider {
    override val id = "kugou"; override val name = "KuGou"
    override suspend fun lyrics(track: Track) = cache.resolveCachedLyrics(track, name, clock) { lookUp(track, it) }
    private suspend fun lookUp(track: Track, now: Long): CachedLyrics {
        val q = lyricsQuery(track)
        val candidates = client.fetchOrNull(baseUrl, "search", name) { addQueryParameter("ver", "1").addQueryParameter("man", "yes").addQueryParameter("client", "pc").addQueryParameter("keyword", if (q.artist.isBlank()) q.title else "${q.artist} - ${q.title}"); if (track.durationMs > 0) addQueryParameter("duration", track.durationMs.toString()) }.orEmpty().parseJsonObject(name).getArray("candidates")?.filterIsInstance<JsonObject>().orEmpty()
        val pick = candidates.firstOrNull { matches(it, q.title, q.artist, track.durationMs) } ?: return CachedLyrics(null, null, now)
        val dl = client.fetchOrNull(baseUrl, "download", name) { addQueryParameter("ver", "1").addQueryParameter("client", "pc").addQueryParameter("fmt", "lrc").addQueryParameter("charset", "utf8").addQueryParameter("id", pick.getString("id").orEmpty()).addQueryParameter("accesskey", pick.getString("accesskey").orEmpty()) }.orEmpty().parseJsonObject(name)
        val text = dl.getString("content")?.let { runCatching { String(Base64.getMimeDecoder().decode(it), Charsets.UTF_8) }.getOrNull() }?.let { withoutCredits(it, pick.getString("song").orEmpty(), pick.getString("singer").orEmpty()) } ?: return CachedLyrics(null, null, now)
        val synced = TIMESTAMP.containsMatchIn(text); return CachedLyrics(text.takeIf { synced }, text.takeIf { !synced }, now, LyricsSong(pick.getString("song").orEmpty(), pick.getString("singer").orEmpty(), pick.getLong("duration")))
    }
}

internal fun matches(candidate: JsonObject, title: String, artist: String, durationMs: Long): Boolean {
    val length = candidate.getLong("duration"); if (durationMs > 0 && length > 0 && abs(length - durationMs) > KUGOU_DURATION_TOLERANCE_MS) return false
    val w = title.replace(NOTES, " ").normalised(); val f = candidate.getString("song").orEmpty().replace(NOTES, " ").normalised(); if (w.isEmpty() || f.isEmpty()) return false
    val titleOk = w == f || ((w in f || f in w) && minOf(w.length, f.length).toDouble() / maxOf(w.length, f.length) >= 0.75)
    val wantedArtists = artist.artistNames().toHashSet(); return titleOk && (wantedArtists.isEmpty() || candidate.getString("singer").orEmpty().artistNames().any { it in wantedArtists })
}
private fun String.artistNames() = split(ARTIST_SEPARATORS).map { it.normalised() }.filter { it.isNotEmpty() }
private fun String.normalised() = lowercase().filter { it.isLetterOrDigit() }
internal fun withoutCredits(lrc: String, title: String, artist: String): String {
    val out = mutableListOf<String>(); var sung = false; val tk = title.normalised(); val ak = artist.normalised()
    for (line in lrc.lines()) {
        val text = line.replace(TIMESTAMP, "").trim()
        if (!sung && TIMESTAMP.containsMatchIn(line)) {
            val k = text.normalised()
            if (text.isEmpty() || CREDIT.containsMatchIn(text) || (tk.isNotEmpty() && tk in k && ak.isNotEmpty() && ak in k && " - " in text)) continue
            sung = true
        }
        out += line
    }
    return out.joinToString("\n").trim()
}

class SimpMusicLyricsProvider(private val client: OkHttpClient, private val baseUrl: HttpUrl = "https://api-lyrics.simpmusic.org/".toHttpUrl()) : LyricsProvider {
    override val id = "simpmusic"; override val name = "SimpMusic"
    override suspend fun lyrics(track: Track): Lyrics? {
        val q = lyricsQuery(track); val (code, body) = client.httpGet(baseUrl.newBuilder().addPathSegments("v1/search").addQueryParameter("q", "${q.title} ${q.artist}".trim()).build())
        if (code !in 200..299) return null
        val best = bestMatch(runCatching { JsonParser.`object`().from(body) }.getOrNull()?.getArray("data")?.filterIsInstance<JsonObject>().orEmpty(), null) ?: return null
        return parseLrcOrNull(best.nonBlank("syncedLyrics"), best.nonBlank("plainLyrics"), track.durationMs, name, LyricsSong(best.getString("title").orEmpty().ifBlank { q.title }, best.getString("artist").orEmpty().ifBlank { q.artist }, (best.getDouble("duration") * 1_000).toLong().coerceAtLeast(0L)))
    }
}

class BetterLyricsProvider(private val client: OkHttpClient, private val baseUrl: HttpUrl = "https://lyrics-api.boidu.dev/".toHttpUrl()) : LyricsProvider {
    override val id = "betterlyrics"; override val name = "BetterLyrics"
    override suspend fun lyrics(track: Track): Lyrics? {
        val q = lyricsQuery(track); val url = baseUrl.newBuilder().addPathSegments("getLyrics").addQueryParameter("s", q.title).addQueryParameter("a", q.artist).apply { if (track.durationMs > 0) addQueryParameter("d", (track.durationMs / 1_000).toString()) }.build()
        val (code, body) = client.httpGet(url); if (code !in 200..299) return null
        val ttml = runCatching { body.trim().let { if (it.startsWith("{")) JsonParser.`object`().from(it).getString("ttml") else it } }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return TtmlParser.parse(ttml, source = name, matched = LyricsSong(q.title, q.artist, track.durationMs))
    }
}

object LrcParser {
    private val lineTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]"""); private val wordTag = Regex("""<(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?>""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE); private val metaTag = Regex("""^\[[a-zA-Z]+:.*]$""")

    fun parse(text: String, trackDurationMs: Long? = null): Lyrics {
        val offset = offsetTag.find(text)?.groupValues?.get(1)?.toLongOrNull() ?: 0L; val raw = mutableListOf<Pair<Long, String>>(); val plain = mutableListOf<String>()
        for (rawLine in text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }) {
            val stamps = mutableListOf<Long>(); var rest = rawLine
            while (true) { val m = lineTag.find(rest)?.takeIf { it.range.first == 0 } ?: break; stamps += toMs(m.groupValues) - offset; rest = rest.substring(m.range.last + 1) }
            when { stamps.isNotEmpty() -> stamps.forEach { raw += it.coerceAtLeast(0) to rest.trim() }; !metaTag.matches(rawLine) -> plain += rawLine }
        }
        if (raw.isEmpty()) return Lyrics(plain.map { LyricsLine(0, 0, it) }, synced = false)
        val sorted = raw.sortedBy { it.first }
        return Lyrics(sorted.mapIndexed { i, (start, body) -> buildLine(start, (sorted.getOrNull(i + 1)?.first ?: (trackDurationMs ?: (start + 4_000L))).coerceAtLeast(start), body, offset) }, synced = true)
    }

    private fun buildLine(start: Long, end: Long, body: String, offset: Long): LyricsLine {
        val marks = wordTag.findAll(body).toList(); if (marks.isEmpty()) return LyricsLine(start, end, body)
        val spans = mutableListOf<Pair<String, Long>>(); val ends = mutableListOf<Long>(); val times = marks.map { (toMs(it.groupValues) - offset).coerceAtLeast(0) }
        val lead = body.substring(0, marks.first().range.first); if (lead.isNotEmpty()) { spans += lead to start; ends += times.first() }
        marks.forEachIndexed { i, m -> val t = body.substring(m.range.last + 1, marks.getOrNull(i + 1)?.range?.first ?: body.length); if (t.isNotEmpty()) { spans += t to times[i]; ends += times.getOrNull(i + 1) ?: end } }
        val words = spans.mapIndexed { i, (t, ws) -> LyricsWord(t, ws, ends[i].coerceAtLeast(ws)) }; return LyricsLine(start, end, words.joinToString("") { it.text }, words)
    }
    private fun toMs(g: List<String>) = g[1].toLong() * 60_000 + g[2].toLong() * 1_000 + when (g[3].length) { 0 -> 0L; 1 -> g[3].toLong() * 100; 2 -> g[3].toLong() * 10; else -> g[3].toLong() }
}

/** Pure-Kotlin Apple Music / W3C TTML timed-text parser (line/word timing, duet agents, x-bg vocals). */
object TtmlParser {
    private val PARAGRAPH = Regex("<p\\b([^>]*)>(.*?)</p>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val SPAN = Regex("<span\\b([^>]*)>(.*?)</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
    private val TAG = Regex("<[^>]+>"); private val ATTR = Regex("""([a-zA-Z0-9:_-]+)\s*=\s*"([^"]*)""""); private val SPACES = Regex("\\s+")

    fun parse(xml: String, source: String? = null, matched: LyricsSong? = null): Lyrics? {
        if (!xml.contains("<p", true)) return null; val lines = mutableListOf<LyricsLine>(); var leadAgent: String? = null
        for (p in PARAGRAPH.findAll(xml)) {
            val attrs = ATTR.findAll(p.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2] }; val body = p.groupValues[2]
            val agent = attrs["ttm:agent"]?.trim()?.takeIf { it.isNotEmpty() }; if (agent != null && leadAgent == null) leadAgent = agent
            val voice = when { attrs["ttm:role"].equals("x-bg", true) -> LyricVoice.BACKGROUND; agent != null && leadAgent != null && agent != leadAgent -> LyricVoice.OPPOSITE; else -> LyricVoice.LEAD }
            val words = mutableListOf<LyricsWord>(); val mainParts = mutableListOf<String>(); val bgParts = mutableListOf<String>(); var cursor = 0
            for (s in SPAN.findAll(body)) {
                val sa = ATTR.findAll(s.groupValues[1]).associate { it.groupValues[1].lowercase() to it.groupValues[2] }
                val st = dec(TAG.replace(s.groupValues[2], "")).trim(); if (st.isEmpty()) continue
                if (sa["ttm:role"].equals("x-bg", true)) {
                    bgParts += st.trim('(', ')').trim()
                } else {
                    if (' ' in dec(TAG.replace(body.substring(cursor, s.range.first), "")) && mainParts.isNotEmpty() && !mainParts.last().endsWith(' ')) mainParts += " "
                    parseTimestampMs(sa["begin"])?.let { ws -> words += LyricsWord(st, ws, parseTimestampMs(sa["end"])?.coerceAtLeast(ws) ?: (ws + 250L)) }
                    mainParts += st
                }
                cursor = s.range.last + 1
            }
            val mainText = (if (mainParts.isNotEmpty()) mainParts.joinToString(" ") else dec(TAG.replace(body, ""))).trim().replace(SPACES, " ")
            val bgText = bgParts.joinToString(" ").trim().takeIf { it.isNotEmpty() }; if (mainText.isEmpty() && bgText == null) continue
            val startMs = parseTimestampMs(attrs["begin"]) ?: words.firstOrNull()?.startMs ?: continue
            val endMs = (parseTimestampMs(attrs["end"]) ?: words.lastOrNull()?.endMs ?: (startMs + 3_000L)).coerceAtLeast(startMs)
            lines += LyricsLine(startMs, endMs, mainText.ifEmpty { bgText.orEmpty() }, words, if (mainText.isEmpty() && bgText != null) LyricVoice.BACKGROUND else voice, if (mainText.isEmpty()) null else bgText)
        }
        return if (lines.isEmpty()) null else Lyrics(lines.sortedBy { it.startMs }, synced = true, source = source, matched = matched)
    }

    internal fun parseTimestampMs(raw: String?): Long? {
        val t = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (t.endsWith("ms", true)) return t.dropLast(2).toDoubleOrNull()?.roundToLong()?.coerceAtLeast(0L)
        if (t.endsWith("s", true)) return t.dropLast(1).toDoubleOrNull()?.let { (it * 1_000.0).roundToLong().coerceAtLeast(0L) }
        val c1 = t.indexOf(':'); if (c1 < 0) return t.toDoubleOrNull()?.let { (it * 1_000.0).roundToLong().coerceAtLeast(0L) }
        val c2 = t.indexOf(':', c1 + 1)
        val total = if (c2 < 0) {
            (t.substring(0, c1).toLongOrNull() ?: return null) * 60.0 + (t.substring(c1 + 1).toDoubleOrNull() ?: return null)
        } else if (t.indexOf(':', c2 + 1) >= 0) {
            return null
        } else {
            (t.substring(0, c1).toLongOrNull() ?: return null) * 3_600.0 + (t.substring(c1 + 1, c2).toLongOrNull() ?: return null) * 60.0 + (t.substring(c2 + 1).toDoubleOrNull() ?: return null)
        }
        return (total * 1_000.0).roundToLong().coerceAtLeast(0L)
    }
    private fun dec(t: String) = if ('&' !in t) t else t.replace("&amp;", "&").replace("&apos;", "'").replace("&#39;", "'").replace("&quot;", "\"").replace("&lt;", "<").replace("&gt;", ">")
}

data class KaraokeSweep(val sungEnd: Int, val activeStart: Int, val activeEnd: Int, val activeProgress: Float)

object LyricsCursor {
    fun offsetPosition(positionMs: Long, offsetMs: Long): Long = (positionMs - offsetMs).coerceAtLeast(0)
    fun seekPosition(startMs: Long, offsetMs: Long): Long = (startMs + offsetMs).coerceAtLeast(0)
    fun activeLineIndex(lyrics: Lyrics, positionMs: Long): Int = if (lyrics.synced) activeLineIndex(lyrics.lines, positionMs) else -1
    fun sweep(line: LyricsLine, positionMs: Long, offsetMs: Long): KaraokeSweep = sweep(line, offsetPosition(positionMs, offsetMs))
    fun activeWordIndex(line: LyricsLine, positionMs: Long, offsetMs: Long): Int = activeWordIndex(line, offsetPosition(positionMs, offsetMs))
    fun wordProgress(word: LyricsWord, positionMs: Long, offsetMs: Long): Float = wordProgress(word, offsetPosition(positionMs, offsetMs))
    fun activeLineIndex(lines: List<LyricsLine>, positionMs: Long): Int {
        var lo = 0; var hi = lines.lastIndex; var found = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (lines[mid].startMs <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1 }
        return found
    }
    fun sweep(line: LyricsLine, positionMs: Long): KaraokeSweep {
        var off = 0; for (w in line.words) { val end = off + w.text.length; if (positionMs < w.endMs) { val p = if (positionMs < w.startMs) 0f else wordProgress(w, positionMs); return KaraokeSweep(off, off, if (p > 0f) end else off, p) }; off = end }
        return KaraokeSweep(off, off, off, 0f)
    }
    fun activeWordIndex(line: LyricsLine, positionMs: Long): Int {
        val words = line.words; var lo = 0; var hi = words.lastIndex; var found = -1
        while (lo <= hi) { val mid = (lo + hi) ushr 1; if (words[mid].startMs <= positionMs) { found = mid; lo = mid + 1 } else hi = mid - 1 }
        return found
    }
    fun wordProgress(word: LyricsWord, positionMs: Long): Float = ((positionMs - word.startMs).toFloat() / (word.endMs - word.startMs).coerceAtLeast(1)).coerceIn(0f, 1f)
}

enum class TranslationProblem { OFFLINE, DAILY_LIMIT, SAME_LANGUAGE, SERVICE }
class TranslationException(val problem: TranslationProblem, message: String, cause: Throwable? = null) : IOException(message, cause)
interface TranslationCache { suspend fun get(trackId: String, providerId: String, language: String): LyricsTranslation?; suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) }
fun myMemoryTranslator(cache: TranslationCache): MyMemoryTranslator = MyMemoryTranslator(lyricsHttpClient(20), cache)

class MyMemoryTranslator(private val client: OkHttpClient, private val cache: TranslationCache, private val baseUrl: HttpUrl = "https://api.mymemory.translated.net/".toHttpUrl()) {
    suspend fun translate(trackId: String, providerId: String, lines: List<String>, language: String): LyricsTranslation {
        cache.get(trackId, providerId, language)?.let { return it }
        val pieces = lines.map { it.trim() }.filter { it.isNotEmpty() }.distinct().associateWith(::translationParts)
        val translated = mutableMapOf<String, String>(); var detected: String? = null; var same = 0
        val chunks = chunked(pieces.values.flatten().map { it.text }.distinct())
        for (chunk in chunks) {
            val answer = ask(chunk.joinToString("\n"), language) ?: run { same++; continue }
            detected = detected ?: answer.detected; val parts = answer.text.split("\n")
            if (parts.size == chunk.size) {
                chunk.zip(parts).forEach { (l, p) -> translated[l] = p.trim() }
            } else {
                chunk.forEach { l -> translated[l] = ask(l, language)?.text?.replace('\n', ' ')?.trim().orEmpty() }
            }
        }
        if (chunks.isNotEmpty() && same == chunks.size) throw TranslationException(TranslationProblem.SAME_LANGUAGE, "The lyrics are already in $language")
        return LyricsTranslation(lines.map { line -> val p = pieces[line.trim()].orEmpty(); if (p.none { it.text in translated }) "" else p.joinToString("") { (translated[it.text] ?: it.text) + it.after } }, detected, language).also { cache.put(trackId, providerId, it) }
    }
    private class Answer(val text: String, val detected: String?)
    private suspend fun ask(text: String, language: String): Answer? {
        val url = baseUrl.newBuilder().addPathSegment("get").addQueryParameter("q", text).addQueryParameter("langpair", "autodetect|$language").build()
        val (code, body) = try { client.httpGet(url) } catch (e: UnknownHostException) { throw TranslationException(TranslationProblem.OFFLINE, "No connection to MyMemory", e) } catch (e: ConnectException) { throw TranslationException(TranslationProblem.OFFLINE, "No connection to MyMemory", e) }
        if (code == 429) throw TranslationException(TranslationProblem.DAILY_LIMIT, "MyMemory's free daily limit is used up")
        if (code !in 200..299) throw TranslationException(TranslationProblem.SERVICE, "MyMemory answered $code")
        val json = try { body.parseJsonObject("MyMemory") } catch (e: IOException) { throw TranslationException(TranslationProblem.SERVICE, "MyMemory sent an answer that is not JSON", e) }
        val status = json.get("responseStatus")?.toString()?.toDoubleOrNull()?.toInt(); val data = json.getObject("responseData"); val translated = data.getString("translatedText").orEmpty()
        return when {
            json.getBoolean("quotaFinished") || status == 429 || translated.startsWith("MYMEMORY WARNING") -> throw TranslationException(TranslationProblem.DAILY_LIMIT, "MyMemory's free daily limit is used up")
            status == 403 && "DISTINCT LANGUAGES" in translated.uppercase() -> null
            status != 200 -> throw TranslationException(TranslationProblem.SERVICE, "MyMemory refused: ${json.getString("responseDetails").orEmpty()}")
            else -> Answer(translated, data.getString("detectedLanguage")?.substringBefore('-')?.lowercase())
        }
    }
}

private fun chunked(lines: List<String>): List<List<String>> {
    val chunks = mutableListOf<MutableList<String>>(); var bytes = 0
    for (line in lines) { val sz = line.toByteArray().size; val cur = chunks.lastOrNull(); if (cur == null || bytes + 1 + sz > MAX_QUERY_BYTES) { chunks += mutableListOf(line); bytes = sz } else { cur += line; bytes += 1 + sz } }
    return chunks
}
private data class TranslationPart(val text: String, val after: String)
private fun translationParts(line: String): List<TranslationPart> {
    val b = BreakIterator.getCharacterInstance(Locale.ROOT).apply { setText(line) }; val parts = mutableListOf<TranslationPart>(); var start = 0
    while (start < line.length) {
        var end = start; var wordEnd = start; var bytes = 0; var next = b.following(start)
        while (next != BreakIterator.DONE) { val sz = line.substring(end, next).toByteArray(Charsets.UTF_8).size; if (bytes + sz > MAX_QUERY_BYTES) break; bytes += sz; end = next; if (line[end - 1].isWhitespace()) wordEnd = end; next = b.next() }
        if (end == start) throw TranslationException(TranslationProblem.SERVICE, "A text cluster exceeds the translation limit")
        if (end < line.length && wordEnd > start) end = wordEnd; val frag = line.substring(start, end); val text = frag.trimEnd(); if (text.isNotEmpty()) parts += TranslationPart(text, frag.substring(text.length)); start = end
    }
    return parts
}
