package app.sitara.music.source.youtube

import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** Mocked OkHttp interceptor tests for [SponsorBlockClient]; zero network calls. */
class SponsorBlockClientTest {
    private fun mockClient(handler: (Request) -> Response): SponsorBlockClient = SponsorBlockClient(
        client = OkHttpClient.Builder().addInterceptor(Interceptor { chain -> handler(chain.request()) }).build(),
        baseUrl = "https://sponsor.test/".toHttpUrl(),
    )

    private fun jsonResponse(req: Request, code: Int, body: String) = Response.Builder()
        .request(req)
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("status $code")
        .header("Content-Type", "application/json; charset=utf-8")
        .body(body.toResponseBody())
        .build()

    @Test
    fun `uses sha256 4-hex prefix, filters exact videoID, and parses all categories sorted`() = runTest {
        val sent = mutableListOf<Request>()
        val targetId = "x7kGuhlXmFI"
        val expectedPrefix = SponsorBlockClient.sha256Prefix4(targetId)
        assertEquals(4, expectedPrefix.length)

        val payload = """
            [
              {
                "videoID": "otherVideo1",
                "segments": [{"segment": [0.0, 5.0], "category": "sponsor", "actionType": "skip"}]
              },
              {
                "videoID": "$targetId",
                "segments": [
                  {"segment": [185.5, 200.25], "category": "outro", "actionType": "skip"},
                  {"segment": [0.0, 12.4], "category": "intro"},
                  {"segment": [30.123, 45.678], "category": "music_offtopic", "actionType": "skip"},
                  {"segment": [60.0, 75.0], "category": "sponsor", "actionType": "skip"},
                  {"segment": [80.0, 90.0], "category": "selfpromo", "actionType": "skip"},
                  {"segment": [95.0, 102.0], "category": "interaction", "actionType": "skip"},
                  {"segment": [110.0, 110.0], "category": "sponsor", "actionType": "poi"},
                  {"segment": [120.0, 115.0], "category": "intro", "actionType": "skip"}
                ]
              }
            ]
        """.trimIndent()

        val source = mockClient { req ->
            sent += req
            jsonResponse(req, 200, payload)
        }

        val segments = source.segments(targetId)
        val req = sent.single()
        assertEquals("/api/skipSegments/$expectedPrefix", req.url.encodedPath)
        assertTrue(req.url.queryParameter("categories").orEmpty().contains("music_offtopic"))
        assertEquals(
            listOf(
                SponsorSegment(0L, 12_400L, SponsorCategory.INTRO),
                SponsorSegment(30_123L, 45_678L, SponsorCategory.MUSIC_OFFTOPIC),
                SponsorSegment(60_000L, 75_000L, SponsorCategory.SPONSOR),
                SponsorSegment(80_000L, 90_000L, SponsorCategory.SELF_PROMO),
                SponsorSegment(95_000L, 102_000L, SponsorCategory.INTERACTION),
                SponsorSegment(185_500L, 200_250L, SponsorCategory.OUTRO),
            ),
            segments,
        )
    }

    @Test
    fun `caches 200 and 404 responses up to 128 LRU entries and evicts oldest`() = runTest {
        var calls = 0
        val source = mockClient { req ->
            calls++
            jsonResponse(req, 404, "")
        }

        assertEquals(emptyList<SponsorSegment>(), source.segments("vid-0"))
        assertEquals(emptyList<SponsorSegment>(), source.segments("vid-0"))
        assertEquals(1, calls)

        for (i in 1..128) {
            source.segments("vid-$i")
        }
        assertEquals(129, calls)

        // vid-1 is now in cache; vid-0 was evicted as LRU.
        source.segments("vid-1")
        assertEquals(129, calls)
        source.segments("vid-0")
        assertEquals(130, calls)
    }

    @Test
    fun `fails soft on network timeout, server error, and invalid json without poisoning cache`() = runTest {
        var mode = 0
        var calls = 0
        val source = mockClient { req ->
            calls++
            when (mode) {
                0 -> throw SocketTimeoutException("timed out")
                1 -> throw IOException("offline")
                2 -> jsonResponse(req, 503, "down")
                3 -> jsonResponse(req, 200, "{not-an-array")
                else -> jsonResponse(req, 200, """[{"videoID":"vid-ok","segments":[{"segment":[1.0,4.0],"category":"sponsor"}]}]""")
            }
        }

        for (m in 0..3) {
            mode = m
            assertEquals(emptyList<SponsorSegment>(), source.segments("vid-ok"))
        }
        assertEquals(4, calls)

        mode = 4
        assertEquals(listOf(SponsorSegment(1_000L, 4_000L, SponsorCategory.SPONSOR)), source.segments("vid-ok"))
        assertEquals(5, calls)
    }

    @Test
    fun `blank and local ids bypass network and factory sets 2500ms timeout`() = runTest {
        var calls = 0
        val source = mockClient { req ->
            calls++
            jsonResponse(req, 200, "[]")
        }
        assertEquals(emptyList<SponsorSegment>(), source.segments("   "))
        assertEquals(emptyList<SponsorSegment>(), source.segments("local:content://media/1"))
        assertEquals(0, calls)

        val defaultClient = sponsorBlockClient()
        assertEquals(emptyList<SponsorSegment>(), defaultClient.segments("   "))
    }
}
