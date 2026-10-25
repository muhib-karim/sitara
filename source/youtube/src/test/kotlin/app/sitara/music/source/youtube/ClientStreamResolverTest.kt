package app.sitara.music.source.youtube

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.Refusal
import app.sitara.music.source.api.StreamRefusedException
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

class ClientStreamResolverTest {
    private val track = Track("gsZauX8gwxo", "expectations", "Artist", "", 200_000, Artwork(listOf(0)))

    private fun response(json: String): JsonObject = JsonParser.`object`().from(json)

    private fun resolver(json: String) = ClientStreamResolver("youtube-test", { AudioQuality.HIGH }) { _, _ -> response(json) }

    private fun format(itag: Int, mime: String, bitrate: Int, url: String? = "https://rr1.googlevideo.com/videoplayback?itag=$itag&expire=1760000000", extra: String = "") =
        """{"itag":$itag,"mimeType":"$mime","averageBitrate":$bitrate${url?.let { ",\"url\":\"$it\"" } ?: ",\"signatureCipher\":\"s=x\""}$extra}"""

    private fun ok(vararg formats: String) =
        """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[${formats.joinToString(",")}]}}"""

    @Test
    fun `picks the highest-bitrate audio format with a direct url`() = runBlocking {
        val json = ok(
            format(18, "video/mp4; codecs=\\\"avc1.42001E\\\"", 500_000),
            format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 129_000),
            format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000),
            format(250, "audio/webm; codecs=\\\"opus\\\"", 70_000),
        )

        val stream = resolver(json).resolve(track)

        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000", stream.url)
        assertEquals("audio/webm", stream.mimeType)
        assertEquals(141, stream.bitrateKbps)
        assertEquals(1_760_000_000_000L, stream.expiresAtMs)
    }

    @Test
    fun `skips formats that need a deciphered signature`() = runBlocking {
        val json = ok(format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000, url = null), format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 129_000))

        assertEquals("audio/mp4", resolver(json).resolve(track).mimeType)
    }

    @Test
    fun `prefers the original audio track over a dubbed one`() = runBlocking {
        val json = ok(
            format(251, "audio/webm; codecs=\\\"opus\\\"", 160_000, url = "https://a.example/dubbed", extra = ",\"audioTrack\":{\"audioIsDefault\":false}"),
            format(250, "audio/webm; codecs=\\\"opus\\\"", 120_000, url = "https://a.example/original", extra = ",\"audioTrack\":{\"audioIsDefault\":true}"),
        )

        assertEquals("https://a.example/original", resolver(json).resolve(track).url)
    }

    @Test
    fun `opus wins a bitrate tie with m4a`() = runBlocking {
        val json = ok(format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 128_000, url = "https://a.example/m4a"), format(251, "audio/webm; codecs=\\\"opus\\\"", 128_000, url = "https://a.example/opus"))

        assertEquals("https://a.example/opus", resolver(json).resolve(track).url)
    }

    @Test
    fun `with a token the request carries it and the stream url gets its pot`() = runBlocking {
        val token = ChallengeToken("visitor", "request-token", "stream-token", expiresAtMs = Long.MAX_VALUE)
        var sent: ChallengeToken? = null
        val resolver = ClientStreamResolver("youtube-ios", { AudioQuality.HIGH }, { token }) { _, proof -> sent = proof; response(ok(format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000))) }

        val stream = resolver.resolve(track)

        assertEquals(token, sent)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000&pot=stream-token", stream.url)
    }

    @Test
    fun `without a token the request and the url are as they always were`() = runBlocking {
        var sent: ChallengeToken? = ChallengeToken("x", "y", "z", 0)
        val resolver = ClientStreamResolver("youtube-ios", { AudioQuality.HIGH }) { _, proof -> sent = proof; response(ok(format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000))) }

        val stream = resolver.resolve(track)

        assertEquals(null, sent)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000", stream.url)
    }

    // A 429 on the request itself escaped unclassified, so a bot check met only here read as a song failure.
    @Test
    fun `a bot check on the request itself is a challenge refusal`() {
        val resolver = ClientStreamResolver("youtube-ios", { AudioQuality.HIGH }) { _, _ -> throw ReCaptchaException("Rate limited by www.youtube.com", "https://www.youtube.com/youtubei/v1/player") }

        val e = assertThrows<StreamRefusedException> { runBlocking { resolver.resolve(track) } }

        assertEquals(Refusal.CHALLENGE, e.refusal)
        assertEquals("youtube-ios", e.routeId)
    }

    @Test
    fun `any other request failure is still told apart as other`() {
        val resolver = ClientStreamResolver("youtube-ios", { AudioQuality.HIGH }) { _, _ -> throw IOException("connection reset") }

        assertEquals(Refusal.OTHER, assertThrows<StreamRefusedException> { runBlocking { resolver.resolve(track) } }.refusal)
    }

    @Test
    fun `a bot-checked player response is a challenge refusal`() {
        val json = """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you’re not a bot"}}"""

        val e = assertThrows<StreamRefusedException> { runBlocking { resolver(json).resolve(track) } }

        assertEquals(Refusal.CHALLENGE, e.refusal)
        assertEquals("youtube-test", e.routeId)
    }

    @Test
    fun `a refused player response fails with its status and reason`() {
        val json = """{"playabilityStatus":{"status":"UNPLAYABLE","reason":"This video is not available"}}"""

        val e = assertThrows<IOException> { runBlocking { resolver(json).resolve(track) } }

        assertTrue("UNPLAYABLE" in e.message!! && "This video is not available" in e.message!!, e.message)
    }

    @Test
    fun `a response without a playable audio format fails`() {
        val json = ok(format(18, "video/mp4; codecs=\\\"avc1.42001E\\\"", 500_000), format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000, url = "http://insecure.example/a"))

        assertThrows<IOException> { runBlocking { resolver(json).resolve(track) } }
    }

    @Test
    fun `rejects ids that are not YouTube video ids without a request`() {
        var asked = false
        val resolver = ClientStreamResolver("youtube-test", { AudioQuality.HIGH }) { _, _ -> asked = true; response(ok()) }

        assertThrows<IllegalArgumentException> { runBlocking { resolver.resolve(track.copy(id = "sample:1")) } }
        assertEquals(false, asked)
    }
}
