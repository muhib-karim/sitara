package app.sitara.music.desktop

import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

data class SponsorBlockSegment(
    val startMs: Long,
    val endMs: Long,
    val category: String,
    val uuid: String = "",
)

object SponsorBlockParser {
    private val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$")

    fun extractVideoId(trackId: String): String? {
        val raw = trackId.removePrefix("yt:").removePrefix("youtube:").trim()
        return raw.takeIf { YT_ID_REGEX.matches(it) }
    }

    fun parseSegmentsJson(json: String): List<SponsorBlockSegment> {
        val trimmed = json.trim()
        if (!trimmed.startsWith("[")) return emptyList()
        val arr = runCatching { JsonParser.array().from(trimmed) }.getOrNull() ?: return emptyList()
        return arr.mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val bounds = obj["segment"] as? JsonArray ?: return@mapNotNull null
            if (bounds.size < 2) return@mapNotNull null
            val startSec = (bounds[0] as? Number)?.toDouble() ?: return@mapNotNull null
            val endSec = (bounds[1] as? Number)?.toDouble() ?: return@mapNotNull null
            val startMs = (startSec * 1_000.0).toLong().coerceAtLeast(0L)
            val endMs = (endSec * 1_000.0).toLong().coerceAtLeast(startMs)
            if (endMs - startMs < 400L) return@mapNotNull null
            SponsorBlockSegment(
                startMs = startMs,
                endMs = endMs,
                category = (obj["category"] as? String)?.ifBlank { "sponsor" } ?: "sponsor",
                uuid = (obj["UUID"] as? String).orEmpty(),
            )
        }.sortedBy { it.startMs }
    }

    fun findSkipSegment(
        segments: List<SponsorBlockSegment>,
        positionMs: Long,
        alreadySkippedKeys: Set<String>,
    ): SponsorBlockSegment? = segments.firstOrNull { seg ->
        val key = segmentKey(seg)
        key !in alreadySkippedKeys && positionMs >= seg.startMs && positionMs < seg.endMs - 300L
    }

    fun segmentKey(seg: SponsorBlockSegment): String =
        seg.uuid.ifBlank { "${seg.startMs}:${seg.endMs}:${seg.category}" }
}

class DesktopSponsorBlockClient(
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(2, TimeUnit.SECONDS)
        .readTimeout(3, TimeUnit.SECONDS)
        .build(),
    private val endpointBase: String = "https://sponsor.ajay.app",
) {
    private val cache = ConcurrentHashMap<String, List<SponsorBlockSegment>>()

    suspend fun fetchSegments(trackId: String): List<SponsorBlockSegment> {
        val videoId = SponsorBlockParser.extractVideoId(trackId) ?: return demoSegmentsFor(trackId)
        cache[videoId]?.let { return it }
        return withContext(Dispatchers.IO) {
            val url = "$endpointBase/api/skipSegments?videoID=$videoId&categories=%5B%22sponsor%22%2C%22intro%22%2C%22outro%22%2C%22selfpromo%22%2C%22interaction%22%2C%22music_offtopic%22%5D"
            val parsed = runCatching {
                val req = Request.Builder().url(url).get().build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        emptyList()
                    } else {
                        res.body?.string()?.let(SponsorBlockParser::parseSegmentsJson).orEmpty()
                    }
                }
            }.getOrDefault(emptyList())
            cache[videoId] = parsed
            parsed
        }
    }

    private fun demoSegmentsFor(trackId: String): List<SponsorBlockSegment> = when (trackId) {
        "tr-01", "sample-1" -> listOf(
            SponsorBlockSegment(0L, 9_500L, "intro", "demo-intro-1"),
            SponsorBlockSegment(198_000L, 214_000L, "outro", "demo-outro-1"),
        )
        "tr-04", "sample-4" -> listOf(SponsorBlockSegment(140_000L, 156_000L, "sponsor", "demo-sponsor-4"))
        else -> emptyList()
    }
}
