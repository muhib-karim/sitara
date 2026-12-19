package app.sitara.music.source.scrobble

import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localUriOf
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

internal const val SCROBBLE_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
internal val scrobbleHttp: OkHttpClient by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }
private val LASTFM = "https://ws.audioscrobbler.com/2.0/".toHttpUrl(); private val LISTENBRAINZ = "https://api.listenbrainz.org/".toHttpUrl()
private val JSON = "application/json".toMediaType(); private const val HEX = "0123456789abcdef"

sealed interface SignIn { data class Done(val userName: String, val secret: String) : SignIn; data object Refused : SignIn; data object Waiting : SignIn; data object Unreachable : SignIn }
internal class Answer(val code: Int, val body: String)
internal suspend fun OkHttpClient.call(request: Request): Answer? = try { runInterruptible(Dispatchers.IO) { newCall(request.newBuilder().header("User-Agent", SCROBBLE_USER_AGENT).build()).execute().use { Answer(it.code, it.body.string()) } } } catch (_: IOException) { null }
internal fun String.asJsonObject(): JsonObject? = try { JsonParser.`object`().from(this) } catch (_: JsonParserException) { null }
class LastFmKeys(val apiKey: String, val secret: String)
internal fun lastFmSignature(params: Map<String, String>, secret: String): String {
    val bytes = MessageDigest.getInstance("MD5").digest((params.filterKeys { it != "format" }.toSortedMap().entries.joinToString("") { (k, v) -> k + v } + secret).encodeToByteArray())
    val chars = CharArray(bytes.size * 2)
    for (i in bytes.indices) { val v = bytes[i].toInt() and 0xFF; chars[i * 2] = HEX[v ushr 4]; chars[i * 2 + 1] = HEX[v and 15] }
    return chars.concatToString()
}

private class LastFmApi(private val keys: LastFmKeys, private val http: OkHttpClient, private val baseUrl: HttpUrl) {
    class Reply(val code: Int, val error: Int?, val body: JsonObject?)
    suspend fun call(method: String, params: Map<String, String>): Reply? {
        val signed = params + mapOf("method" to method, "api_key" to keys.apiKey)
        val form = FormBody.Builder().apply { signed.forEach(::add); add("api_sig", lastFmSignature(signed, keys.secret)); add("format", "json") }.build()
        val answer = http.call(Request.Builder().url(baseUrl).post(form).build()) ?: return null
        val json = answer.body.asJsonObject(); return Reply(answer.code, json?.takeIf { it.has("error") }?.getInt("error"), json)
    }
}

class LastFmAuth(private val keys: LastFmKeys, http: OkHttpClient = scrobbleHttp, baseUrl: HttpUrl = LASTFM) {
    private val api = LastFmApi(keys, http, baseUrl)
    suspend fun requestToken(): String? = api.call("auth.getToken", emptyMap())?.body?.getString("token")?.takeIf { it.isNotBlank() }
    fun browserUrl(token: String) = "https://www.last.fm/api/auth/?api_key=${keys.apiKey}&token=$token"
    suspend fun session(token: String): SignIn {
        val answer = api.call("auth.getSession", mapOf("token" to token)) ?: return SignIn.Unreachable
        val session = answer.body?.getObject("session"); val name = session?.getString("name"); val key = session?.getString("key")
        return when { answer.error == 14 -> SignIn.Waiting; answer.error != null -> SignIn.Refused; name.isNullOrBlank() || key.isNullOrBlank() -> SignIn.Unreachable; else -> SignIn.Done(name, key) }
    }
}

class LastFmClient(keys: LastFmKeys, private val sessionKey: String, http: OkHttpClient = scrobbleHttp, baseUrl: HttpUrl = LASTFM) : ScrobbleClient {
    private val api = LastFmApi(keys, http, baseUrl)
    override suspend fun nowPlaying(track: Track) = outcome(api.call("track.updateNowPlaying", buildMap { put("artist", track.artist); put("track", track.title); put("sk", sessionKey); if (track.durationMs > 0) put("duration", (track.durationMs / 1_000).toString()); if (track.album.isNotBlank()) put("album", track.album) }))
    override suspend fun submit(scrobbles: List<Scrobble>) = outcome(api.call("track.scrobble", buildMap { put("sk", sessionKey); scrobbles.forEachIndexed { i, p -> put("artist[$i]", p.artist); put("track[$i]", p.title); put("timestamp[$i]", (p.startedAtMs / 1_000).toString()); put("duration[$i]", (p.durationMs / 1_000).toString()); if (p.album.isNotBlank()) put("album[$i]", p.album) } }))
    private fun outcome(a: LastFmApi.Reply?) = when (a?.error) { null -> if (a?.code == 200) SendOutcome.SENT else SendOutcome.TRY_LATER; 9 -> SendOutcome.SIGN_IN_AGAIN; 11, 16, 29 -> SendOutcome.TRY_LATER; else -> SendOutcome.REFUSED }
}

suspend fun checkListenBrainzToken(token: String, http: OkHttpClient = scrobbleHttp, baseUrl: HttpUrl = LISTENBRAINZ): SignIn {
    val answer = http.call(Request.Builder().url(baseUrl.resolve("1/validate-token")!!).header("Authorization", "Token $token").build()) ?: return SignIn.Unreachable
    if (answer.code == 401) return SignIn.Refused; if (answer.code != 200) return SignIn.Unreachable
    val reply = answer.body.asJsonObject() ?: return SignIn.Unreachable; val user = reply.getString("user_name")
    return if (reply.getBoolean("valid") && !user.isNullOrBlank()) SignIn.Done(user, token) else SignIn.Refused
}

class ListenBrainzClient(private val token: String, private val http: OkHttpClient = scrobbleHttp, private val baseUrl: HttpUrl = LISTENBRAINZ) : ScrobbleClient {
    override suspend fun nowPlaying(track: Track) = submit("playing_now", listOf(Scrobble(track.id, track.title, track.artist, track.album, track.durationMs, 0)), false)
    override suspend fun submit(scrobbles: List<Scrobble>) = submit(if (scrobbles.size == 1) "single" else "import", scrobbles, true)
    private suspend fun submit(type: String, scrobbles: List<Scrobble>, timed: Boolean): SendOutcome {
        val writer = JsonWriter.string().`object`().value("listen_type", type).array("payload")
        for (play in scrobbles) {
            writer.`object`(); if (timed) writer.value("listened_at", play.startedAtMs / 1_000)
            writer.`object`("track_metadata").value("artist_name", play.artist).value("track_name", play.title); if (play.album.isNotBlank()) writer.value("release_name", play.album)
            writer.`object`("additional_info").value("duration_ms", play.durationMs); if (localUriOf(play.trackId) == null) writer.value("origin_url", "https://music.youtube.com/watch?v=${play.trackId}")
            writer.value("media_player", "Sitara").value("submission_client", "Sitara").end().end().end()
        }
        val req = Request.Builder().url(baseUrl.resolve("1/submit-listens")!!).header("Authorization", "Token $token").post(writer.end().end().done().toRequestBody(JSON)).build()
        return when (http.call(req)?.code) { null, 429, in 500..599 -> SendOutcome.TRY_LATER; 200 -> SendOutcome.SENT; 401 -> SendOutcome.SIGN_IN_AGAIN; else -> SendOutcome.REFUSED }
    }
}
