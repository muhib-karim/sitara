package app.sitara.music.source.lyrics

import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException
import java.util.Base64
import kotlin.math.abs
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient

fun lrclibLyrics(cache: LyricsCache): LyricsProvider = LrclibLyricsProvider(lyricsHttpClient(20), cache)
fun kugouLyrics(cache: LyricsCache): LyricsProvider = KugouLyricsProvider(lyricsHttpClient(20), cache)
fun simpMusicLyrics(): LyricsProvider = SimpMusicLyricsProvider(lyricsHttpClient(10))
fun betterLyrics(): LyricsProvider = BetterLyricsProvider(lyricsHttpClient(10))

private suspend fun OkHttpClient.fetchOrNull(baseUrl: HttpUrl, path: String, source: String, allow404: Boolean = false, query: HttpUrl.Builder.() -> Unit): String? {
    val url = baseUrl.newBuilder().addPathSegments(path).apply(query).build(); val (code, body) = httpGet(url)
    return when { code in 200..299 -> body; allow404 && code == 404 -> null; else -> throw IOException("$source answered $code for ${url.encodedPath}") }
}

class LrclibLyricsProvider(
    private val client: OkHttpClient, private val cache: LyricsCache,
    private val clock: () -> Long = System::currentTimeMillis, private val baseUrl: HttpUrl = "https://lrclib.net/".toHttpUrl(),
) : LyricsProvider {
    override val id = "lrclib"; override val name = "LRCLIB"
    override suspend fun lyrics(track: Track) = cache.resolveCachedLyrics(track, name, clock) { lookUp(track, it) }
    private suspend fun lookUp(track: Track, now: Long): CachedLyrics {
        var fail: IOException? = null; var match: JsonObject? = null
        for (q in listOf(lyricsQuery(track), LyricsQuery(track.title, track.artist)).distinct()) {
            match = try { find(q, track.durationMs) } catch (e: IOException) { fail = fail ?: e; null }; if (match != null) break
        }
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
        val candidates = client.fetchOrNull(baseUrl, "search", name) {
            addQueryParameter("ver", "1").addQueryParameter("man", "yes").addQueryParameter("client", "pc")
            addQueryParameter("keyword", if (q.artist.isBlank()) q.title else "${q.artist} - ${q.title}"); if (track.durationMs > 0) addQueryParameter("duration", track.durationMs.toString())
        }.orEmpty().parseJsonObject(name).getArray("candidates")?.filterIsInstance<JsonObject>().orEmpty()
        val pick = candidates.firstOrNull { matches(it, q.title, q.artist, track.durationMs) } ?: return CachedLyrics(null, null, now)
        val dl = client.fetchOrNull(baseUrl, "download", name) { addQueryParameter("ver", "1").addQueryParameter("client", "pc").addQueryParameter("fmt", "lrc").addQueryParameter("charset", "utf8").addQueryParameter("id", pick.getString("id").orEmpty()).addQueryParameter("accesskey", pick.getString("accesskey").orEmpty()) }.orEmpty().parseJsonObject(name)
        val text = dl.getString("content")?.let { runCatching { String(Base64.getMimeDecoder().decode(it), Charsets.UTF_8) }.getOrNull() }?.let { withoutCredits(it, pick.getString("song").orEmpty(), pick.getString("singer").orEmpty()) } ?: return CachedLyrics(null, null, now)
        val synced = TIMESTAMP.containsMatchIn(text); return CachedLyrics(text.takeIf { synced }, text.takeIf { !synced }, now, LyricsSong(pick.getString("song").orEmpty(), pick.getString("singer").orEmpty(), pick.getLong("duration")))
    }
}

internal const val KUGOU_DURATION_TOLERANCE_MS = 3_000L
private val TIMESTAMP = Regex("""\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]"""); private val NOTES = Regex("""\([^)]*\)|\[[^\]]*]|（[^）]*）""")
private val ARTIST_SEPARATORS = Regex("""\s*(?:,|、|/|&|;|\bfeat\.?|\bft\.?|\band\b|\bx\b)\s*""", RegexOption.IGNORE_CASE)
private val CREDIT = Regex("""^\s*(?:lyrics?|lyricist|words|music|composed|composer|written|writer|arranged|arranger|produced|producer|mixed|mastered|recorded|vocals?|作词|作曲|词|曲|编曲|制作人|制作|混音|母带|录音|和声|监制|出品|发行)(?:\s*by)?\s*[:：]""", RegexOption.IGNORE_CASE)

internal fun matches(candidate: JsonObject, title: String, artist: String, durationMs: Long): Boolean {
    val length = candidate.getLong("duration"); if (durationMs > 0 && length > 0 && abs(length - durationMs) > KUGOU_DURATION_TOLERANCE_MS) return false
    val w = title.replace(NOTES, " ").normalised(); val f = candidate.getString("song").orEmpty().replace(NOTES, " ").normalised(); if (w.isEmpty() || f.isEmpty()) return false
    val titleOk = w == f || ((w in f || f in w) && minOf(w.length, f.length).toDouble() / maxOf(w.length, f.length) >= 0.75)
    val wantedArtists = artist.artistNames(); return titleOk && (wantedArtists.isEmpty() || candidate.getString("singer").orEmpty().artistNames().any { it in wantedArtists })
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
        val items = runCatching { JsonParser.`object`().from(body) }.getOrNull()?.getArray("data")?.filterIsInstance<JsonObject>().orEmpty()
        val best = items.firstOrNull { it.nonBlank("syncedLyrics") != null } ?: items.firstOrNull { it.nonBlank("plainLyrics") != null } ?: return null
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
