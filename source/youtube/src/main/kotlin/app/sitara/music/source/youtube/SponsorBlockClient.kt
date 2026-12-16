package app.sitara.music.source.youtube

import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.source.api.SponsorBlockSource
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import java.io.IOException
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

fun sponsorBlockClient(): SponsorBlockClient =
    SponsorBlockClient(OkHttpClient.Builder().callTimeout(2_500, TimeUnit.MILLISECONDS).build())

class SponsorBlockClient(
    private val client: OkHttpClient,
    private val baseUrl: HttpUrl = "https://sponsor.ajay.app/".toHttpUrl(),
) : SponsorBlockSource {
    private val cacheLock = Any()
    private val cache = LinkedHashMap<String, List<SponsorSegment>>(16, 0.75f, true)

    private sealed interface FetchOutcome {
        data object NotFound : FetchOutcome
        data object Error : FetchOutcome
        class Ok(val body: String) : FetchOutcome
    }

    override suspend fun segments(videoId: String): List<SponsorSegment> {
        val id = videoId.trim()
        if (id.isEmpty() || id.startsWith("local:")) return emptyList()
        synchronized(cacheLock) { cache[id] }?.let { return it }

        val prefix4 = sha256Prefix4(id)
        val url = baseUrl.newBuilder()
            .addPathSegments("api/skipSegments/$prefix4")
            .addQueryParameter("categories", CATEGORIES_QUERY)
            .build()

        return try {
            val outcome = runInterruptible(Dispatchers.IO) {
                client.newCall(
                    Request.Builder()
                        .url(url)
                        .header("User-Agent", SPONSOR_BLOCK_USER_AGENT)
                        .build(),
                ).execute().use { res ->
                    when {
                        res.code == 404 -> FetchOutcome.NotFound
                        !res.isSuccessful -> FetchOutcome.Error
                        else -> FetchOutcome.Ok(res.body.string())
                    }
                }
            }
            val parsed = when (outcome) {
                FetchOutcome.Error -> return emptyList()
                FetchOutcome.NotFound -> emptyList()
                is FetchOutcome.Ok -> parseSegments(id, outcome.body)
            }
            synchronized(cacheLock) {
                cache[id] = parsed
                while (cache.size > CACHE_CAPACITY) cache.remove(cache.entries.iterator().next().key)
            }
            parsed
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            emptyList()
        } catch (_: JsonParserException) {
            emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseSegments(videoId: String, json: String): List<SponsorSegment> {
        val array = JsonParser.array().from(json)
        val out = mutableListOf<SponsorSegment>()
        for (entry in array.filterIsInstance<JsonObject>()) {
            if (entry.getString("videoID") != videoId) continue
            val segs = entry.getArray("segments") ?: continue
            for (seg in segs.filterIsInstance<JsonObject>()) {
                val action = seg.getString("actionType")
                if (action != null && action != "skip") continue
                val category = parseCategory(seg.getString("category")) ?: continue
                val bounds = seg.getArray("segment") ?: continue
                val (startMs, endMs) = parseBounds(bounds) ?: continue
                out += SponsorSegment(startMs = startMs, endMs = endMs, category = category)
            }
        }
        return out.sortedBy { it.startMs }
    }

    private fun parseBounds(bounds: JsonArray): Pair<Long, Long>? {
        if (bounds.size < 2) return null
        val startSec = (bounds[0] as? Number)?.toDouble() ?: return null
        val endSec = (bounds[1] as? Number)?.toDouble() ?: return null
        if (!startSec.isFinite() || !endSec.isFinite()) return null
        val startMs = (startSec * 1_000.0).roundToLong().coerceAtLeast(0L)
        val endMs = (endSec * 1_000.0).roundToLong()
        return if (endMs > startMs) startMs to endMs else null
    }

    private fun parseCategory(raw: String?): SponsorCategory? = when (raw?.lowercase(Locale.ROOT)) {
        "music_offtopic" -> SponsorCategory.MUSIC_OFFTOPIC
        "intro" -> SponsorCategory.INTRO
        "outro" -> SponsorCategory.OUTRO
        "sponsor" -> SponsorCategory.SPONSOR
        "selfpromo", "self_promo" -> SponsorCategory.SELF_PROMO
        "interaction" -> SponsorCategory.INTERACTION
        else -> null
    }

    companion object {
        private const val CACHE_CAPACITY = 128
        private const val SPONSOR_BLOCK_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
        private const val CATEGORIES_QUERY =
            """["sponsor","selfpromo","interaction","intro","outro","music_offtopic"]"""

        internal fun sha256Prefix4(videoId: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray(Charsets.UTF_8))
            return String.format(Locale.ROOT, "%02x%02x", digest[0].toInt() and 0xFF, digest[1].toInt() and 0xFF)
        }
    }
}
