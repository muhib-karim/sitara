package app.sitara.music.source.scrobble

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.source.api.SendOutcome
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class FakeServer {
    val requests = mutableListOf<Request>(); private var answer: Pair<Int, String>? = null
    fun answer(code: Int, body: String) { answer = code to body }; fun fail() { answer = null }
    val client: OkHttpClient = OkHttpClient.Builder().addInterceptor { chain -> requests += chain.request(); val (code, body) = answer ?: throw IOException("no connection"); Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("status $code").body(body.toResponseBody()).build() }.build()
}

private val samplePlay = Scrobble("x7kGuhlXmFI", "Paper Lanterns", "Orchid Lane", "Harbour Lights", 214_000, startedAtMs = 1_700_000_000_500)
private val sampleTrack = Track("x7kGuhlXmFI", "Paper Lanterns", "Orchid Lane", "", 214_000, Artwork(listOf(0)))

class LastFmClientTest {
    private val server = FakeServer(); private val baseUrl = "https://lastfm.test/2.0/".toHttpUrl(); private val keys = LastFmKeys(apiKey = "k-1", secret = "s-1")
    private val auth = LastFmAuth(keys, server.client, baseUrl); private val client = LastFmClient(keys, sessionKey = "sk-1", server.client, baseUrl)
    private fun Request.form(): Map<String, String> = (body as FormBody).let { form -> (0 until form.size).associate { form.name(it) to form.value(it) } }

    @Test fun `a call is signed with the parameters in name order and the shared secret, leaving out the format`() {
        assertEquals("046f4d57642ba5fa3908fa946de9c070", lastFmSignature(mapOf("token" to "t-1", "method" to "auth.getSession", "api_key" to "k-1", "format" to "json"), "s-1"))
        assertEquals("cf4d72174dd30ce0d0dfbe7ae480cb0e", lastFmSignature(mapOf("method" to "track.updateNowPlaying", "artist" to "Sigur Rós", "track" to "Hoppípolla", "api_key" to "k-1", "sk" to "s-k-1"), "s-1"))
    }
    @Test fun `signing in asks for a token and sends the listener to the sign-in page with it`() = runTest {
        server.answer(200, """{"token":"t-1"}"""); assertEquals("t-1", auth.requestToken()); assertEquals("https://www.last.fm/api/auth/?api_key=k-1&token=t-1", auth.browserUrl("t-1"))
        val form = server.requests.single().form(); assertEquals("auth.getToken", form["method"]); assertEquals(lastFmSignature(form - "api_sig", "s-1"), form["api_sig"])
    }
    @Test fun `no token comes back when the service cannot be reached`() = runTest { server.fail(); assertNull(auth.requestToken()) }
    @Test fun `an allowed token becomes a session as the listener`() = runTest {
        server.answer(200, """{"session":{"name":"orchid","key":"sk-9","subscriber":0}}"""); assertEquals(SignIn.Done("orchid", "sk-9"), auth.session("t-1"))
        val form = server.requests.single().form(); assertEquals("auth.getSession", form["method"]); assertEquals("t-1", form["token"]); assertEquals("046f4d57642ba5fa3908fa946de9c070", form["api_sig"])
    }
    @Test fun `a token not allowed yet waits, an expired or refused one is refused`() = runTest { server.answer(403, """{"error":14,"message":"This token has not been authorized"}"""); assertEquals(SignIn.Waiting, auth.session("t-1")); server.answer(403, """{"error":15,"message":"This token has expired"}"""); assertEquals(SignIn.Refused, auth.session("t-1")); server.fail(); assertEquals(SignIn.Unreachable, auth.session("t-1")) }
    @Test fun `plays are scrobbled together, numbered, in seconds, signed with the session`() = runTest {
        server.answer(200, """{"scrobbles":{"@attr":{"accepted":2,"ignored":0}}}"""); assertEquals(SendOutcome.SENT, client.submit(listOf(samplePlay, samplePlay.copy(album = "", startedAtMs = 1_700_000_300_000))))
        val form = server.requests.single().form(); assertEquals("track.scrobble", form["method"]); assertEquals("sk-1", form["sk"]); assertEquals("json", form["format"]); assertEquals("Orchid Lane", form["artist[0]"]); assertEquals("Paper Lanterns", form["track[0]"]); assertEquals("Harbour Lights", form["album[0]"]); assertEquals("1700000000", form["timestamp[0]"]); assertEquals("214", form["duration[0]"]); assertEquals("1700000300", form["timestamp[1]"]); assertFalse("album[1]" in form, "an empty album is left out"); assertEquals(lastFmSignature(form - "api_sig", "s-1"), form["api_sig"])
    }
    @Test fun `now playing names the song and its length`() = runTest { server.answer(200, """{"nowplaying":{}}"""); assertEquals(SendOutcome.SENT, client.nowPlaying(sampleTrack)); val form = server.requests.single().form(); assertEquals("track.updateNowPlaying", form["method"]); assertEquals("Paper Lanterns", form["track"]); assertEquals("214", form["duration"]); assertFalse("album" in form) }
    @Test fun `Last_fm errors become outcomes`() = runTest {
        for ((error, outcome) in listOf(9 to SendOutcome.SIGN_IN_AGAIN, 29 to SendOutcome.TRY_LATER, 11 to SendOutcome.TRY_LATER, 16 to SendOutcome.TRY_LATER, 6 to SendOutcome.REFUSED)) { server.answer(403, """{"error":$error,"message":"x"}"""); assertEquals(outcome, client.submit(listOf(samplePlay)), "error $error") }
        server.answer(503, "<html>Service Unavailable</html>"); assertEquals(SendOutcome.TRY_LATER, client.submit(listOf(samplePlay)), "a server error page"); server.fail(); assertEquals(SendOutcome.TRY_LATER, client.submit(listOf(samplePlay)), "no connection")
    }
}

class ListenBrainzClientTest {
    private val server = FakeServer(); private val baseUrl = "https://listenbrainz.test/".toHttpUrl(); private val client = ListenBrainzClient("token-1", server.client, baseUrl)
    private fun Request.json(): JsonObject = JsonParser.`object`().from(Buffer().also { body!!.writeTo(it) }.readUtf8())

    @Test fun `a valid token signs in as its user`() = runTest { server.answer(200, """{"code":200,"message":"Token valid.","valid":true,"user_name":"orchid"}"""); assertEquals(SignIn.Done("orchid", "token-1"), checkListenBrainzToken("token-1", server.client, baseUrl)); val sent = server.requests.single(); assertEquals("/1/validate-token", sent.url.encodedPath); assertEquals("Token token-1", sent.header("Authorization")) }
    @Test fun `an invalid token is refused, however ListenBrainz says it`() = runTest { server.answer(200, """{"code":200,"message":"Token invalid.","valid":false}"""); assertEquals(SignIn.Refused, checkListenBrainzToken("nope", server.client, baseUrl)); server.answer(401, """{"code":401,"error":"Invalid authorization token."}"""); assertEquals(SignIn.Refused, checkListenBrainzToken("nope", server.client, baseUrl)) }
    @Test fun `a token checked with no connection is not called invalid`() = runTest { server.fail(); assertEquals(SignIn.Unreachable, checkListenBrainzToken("token-1", server.client, baseUrl)) }
    @Test fun `one play is a single listen with the song, its length and where it played`() = runTest {
        server.answer(200, """{"status":"ok"}"""); assertEquals(SendOutcome.SENT, client.submit(listOf(samplePlay))); val sent = server.requests.single(); assertEquals("/1/submit-listens", sent.url.encodedPath); assertEquals("Token token-1", sent.header("Authorization"))
        val body = sent.json(); assertEquals("single", body.getString("listen_type")); val listen = body.getArray("payload").getObject(0); assertEquals(1_700_000_000L, listen.getLong("listened_at"))
        val metadata = listen.getObject("track_metadata"); assertEquals("Orchid Lane", metadata.getString("artist_name")); assertEquals("Paper Lanterns", metadata.getString("track_name")); assertEquals("Harbour Lights", metadata.getString("release_name"))
        val info = metadata.getObject("additional_info"); assertEquals(214_000L, info.getLong("duration_ms")); assertEquals("https://music.youtube.com/watch?v=x7kGuhlXmFI", info.getString("origin_url")); assertEquals("Sitara", info.getString("submission_client"))
    }
    @Test fun `a song on the phone is sent without a link to where it played`() = runTest { server.answer(200, """{"status":"ok"}"""); client.submit(listOf(samplePlay.copy(trackId = localTrackId("content://media/external/audio/media/42")))); val info = server.requests.single().json().getArray("payload").getObject(0).getObject("track_metadata").getObject("additional_info"); assertFalse(info.has("origin_url")); assertEquals("Sitara", info.getString("media_player")) }
    @Test fun `several plays go as one import, and a song with no album names none`() = runTest { server.answer(200, """{"status":"ok"}"""); client.submit(listOf(samplePlay, samplePlay.copy(album = "", startedAtMs = 1_700_000_300_000))); val body = server.requests.single().json(); assertEquals("import", body.getString("listen_type")); val payload = body.getArray("payload"); assertEquals(2, payload.size); assertFalse(payload.getObject(1).getObject("track_metadata").has("release_name")) }
    @Test fun `now playing names the song without a time`() = runTest { server.answer(200, """{"status":"ok"}"""); assertEquals(SendOutcome.SENT, client.nowPlaying(sampleTrack)); val body = server.requests.single().json(); assertEquals("playing_now", body.getString("listen_type")); val listen = body.getArray("payload").getObject(0); assertFalse(listen.has("listened_at")); assertFalse(listen.getObject("track_metadata").has("release_name"), "an empty album is left out") }
    @Test fun `answers become outcomes`() = runTest { for ((code, outcome) in listOf(401 to SendOutcome.SIGN_IN_AGAIN, 429 to SendOutcome.TRY_LATER, 503 to SendOutcome.TRY_LATER, 400 to SendOutcome.REFUSED)) { server.answer(code, """{"code":$code,"error":"x"}"""); assertEquals(outcome, client.submit(listOf(samplePlay)), "HTTP $code") }; server.fail(); assertEquals(SendOutcome.TRY_LATER, client.submit(listOf(samplePlay)), "no connection") }
}
