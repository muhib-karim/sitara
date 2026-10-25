package app.sitara.music.source.youtube

import app.sitara.music.source.api.Refusal
import app.sitara.music.source.api.StreamRefusedException
import org.schabi.newpipe.extractor.exceptions.AccountTerminatedException
import org.schabi.newpipe.extractor.exceptions.AgeRestrictedContentException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PaidContentException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException
import org.schabi.newpipe.extractor.exceptions.YoutubeMusicPremiumContentException

/**
 * What NewPipe's failure [e] on route [routeId] tells: a bot check ("Sign in to confirm you're not a bot", or HTTP 429,
 * which the downloader turns into [ReCaptchaException]), a song refused for itself, or anything else.
 */
internal fun refusalOf(routeId: String, e: Exception): StreamRefusedException {
    val refusal = when (e) {
        is SignInConfirmNotBotException, is ReCaptchaException -> Refusal.CHALLENGE
        is AgeRestrictedContentException, is PrivateContentException, is GeographicRestrictionException,
        is YoutubeMusicPremiumContentException, is PaidContentException, is AccountTerminatedException,
        -> Refusal.SONG
        else -> Refusal.OTHER
    }
    return StreamRefusedException(routeId, refusal, "$routeId: ${e.javaClass.simpleName} ${e.message.orEmpty()}".trim(), e)
}

/**
 * What a client's raw `playabilityStatus` tells, read as NewPipe reads the Android client's: LOGIN_REQUIRED with "a bot"
 * in the reason is a bot check; a private, age-restricted, region-blocked, paid or removed song is the song's; the rest
 * is other. Reasons come in English (NewPipe asks with its default en-GB localisation).
 */
internal fun refusalOf(routeId: String, videoId: String, status: String?, reason: String?): StreamRefusedException {
    val why = reason.orEmpty()
    val refusal = when {
        status.equals("LOGIN_REQUIRED", ignoreCase = true) && why.contains("a bot", ignoreCase = true) -> Refusal.CHALLENGE
        status.equals("LOGIN_REQUIRED", ignoreCase = true) && SONG_LOGIN.any { why.contains(it, ignoreCase = true) } -> Refusal.SONG
        (status.equals("UNPLAYABLE", ignoreCase = true) || status.equals("ERROR", ignoreCase = true)) && SONG_UNPLAYABLE.any { why.contains(it, ignoreCase = true) } ->
            Refusal.SONG
        else -> Refusal.OTHER
    }
    return StreamRefusedException(routeId, refusal, "$routeId refused $videoId: $status \"$why\"")
}

private val SONG_LOGIN = listOf("private", "inappropriate", "confirm your age")
private val SONG_UNPLAYABLE = listOf("country", "premium", "payment", "members", "terminated")
