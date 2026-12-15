package app.sitara.music.source.scrobble

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.Request

internal const val SCROBBLE_USER_AGENT = "Sitara (https://github.com/muhib-karim/sitara)"
internal val scrobbleHttp: OkHttpClient by lazy { OkHttpClient.Builder().callTimeout(20, TimeUnit.SECONDS).build() }

sealed interface SignIn {
    data class Done(val userName: String, val secret: String) : SignIn

    data object Refused : SignIn

    data object Waiting : SignIn

    data object Unreachable : SignIn
}

internal class Answer(val code: Int, val body: String)

internal suspend fun OkHttpClient.call(request: Request): Answer? = try {
    runInterruptible(Dispatchers.IO) {
        newCall(request.newBuilder().header("User-Agent", SCROBBLE_USER_AGENT).build()).execute().use { Answer(it.code, it.body.string()) }
    }
} catch (_: IOException) {
    null
}
