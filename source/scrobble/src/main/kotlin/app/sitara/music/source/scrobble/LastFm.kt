package app.sitara.music.source.scrobble

import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import com.grack.nanojson.JsonObject
import java.security.MessageDigest
import okhttp3.FormBody
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request

private val LASTFM = "https://ws.audioscrobbler.com/2.0/".toHttpUrl()
private const val INVALID_SESSION = 9
private const val SERVICE_OFFLINE = 11
private const val TOKEN_NOT_AUTHORIZED = 14
private const val TEMPORARILY_UNAVAILABLE = 16
private const val RATE_LIMITED = 29

class LastFmKeys(val apiKey: String, val secret: String)

internal fun lastFmSignature(params: Map<String, String>, secret: String): String {
    val text = params.filterKeys { it != "format" }.toSortedMap().entries.joinToString("") { (k, v) -> k + v } + secret
    return MessageDigest.getInstance("MD5").digest(text.encodeToByteArray()).joinToString("") { "%02x".format(it) }
}

private class LastFmAnswer(val code: Int, val error: Int?, val body: JsonObject?)

private class LastFmApi(private val keys: LastFmKeys, private val http: OkHttpClient, private val baseUrl: HttpUrl) {
    suspend fun call(method: String, params: Map<String, String>): LastFmAnswer? {
        val signed = params + mapOf("method" to method, "api_key" to keys.apiKey)
        val form = FormBody.Builder().apply {
            signed.forEach(::add)
            add("api_sig", lastFmSignature(signed, keys.secret))
            add("format", "json")
        }.build()
        val answer = http.call(Request.Builder().url(baseUrl).post(form).build()) ?: return null
        val json = answer.body.asJsonObject()
        return LastFmAnswer(answer.code, json?.takeIf { it.has("error") }?.getInt("error"), json)
    }
}

class LastFmAuth(private val keys: LastFmKeys, http: OkHttpClient = scrobbleHttp, baseUrl: HttpUrl = LASTFM) {
    private val api = LastFmApi(keys, http, baseUrl)

    suspend fun requestToken(): String? = api.call("auth.getToken", emptyMap())?.body?.getString("token")?.takeIf { it.isNotBlank() }

    fun browserUrl(token: String) = "https://www.last.fm/api/auth/?api_key=${keys.apiKey}&token=$token"

    suspend fun session(token: String): SignIn {
        val answer = api.call("auth.getSession", mapOf("token" to token)) ?: return SignIn.Unreachable
        val session = answer.body?.getObject("session")
        val name = session?.getString("name")
        val key = session?.getString("key")
        return when {
            answer.error == TOKEN_NOT_AUTHORIZED -> SignIn.Waiting
            answer.error != null -> SignIn.Refused
            name.isNullOrBlank() || key.isNullOrBlank() -> SignIn.Unreachable
            else -> SignIn.Done(name, key)
        }
    }
}

class LastFmClient(keys: LastFmKeys, private val sessionKey: String, http: OkHttpClient = scrobbleHttp, baseUrl: HttpUrl = LASTFM) : ScrobbleClient {
    private val api = LastFmApi(keys, http, baseUrl)

    override suspend fun nowPlaying(track: Track): SendOutcome {
        val params = buildMap {
            put("artist", track.artist)
            put("track", track.title)
            put("sk", sessionKey)
            if (track.durationMs > 0) put("duration", (track.durationMs / 1_000).toString())
            if (track.album.isNotBlank()) put("album", track.album)
        }
        return outcome(api.call("track.updateNowPlaying", params))
    }

    override suspend fun submit(scrobbles: List<Scrobble>): SendOutcome {
        val params = buildMap {
            put("sk", sessionKey)
            scrobbles.forEachIndexed { i, p ->
                put("artist[$i]", p.artist)
                put("track[$i]", p.title)
                put("timestamp[$i]", (p.startedAtMs / 1_000).toString())
                put("duration[$i]", (p.durationMs / 1_000).toString())
                if (p.album.isNotBlank()) put("album[$i]", p.album)
            }
        }
        return outcome(api.call("track.scrobble", params))
    }

    private fun outcome(answer: LastFmAnswer?): SendOutcome = when (answer?.error) {
        null -> if (answer?.code == 200) SendOutcome.SENT else SendOutcome.TRY_LATER
        INVALID_SESSION -> SendOutcome.SIGN_IN_AGAIN
        SERVICE_OFFLINE, TEMPORARILY_UNAVAILABLE, RATE_LIMITED -> SendOutcome.TRY_LATER
        else -> SendOutcome.REFUSED
    }
}
