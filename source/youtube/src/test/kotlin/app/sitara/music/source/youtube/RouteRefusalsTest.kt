package app.sitara.music.source.youtube

import app.sitara.music.source.api.Refusal
import java.io.IOException
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.schabi.newpipe.extractor.exceptions.ContentNotAvailableException
import org.schabi.newpipe.extractor.exceptions.GeographicRestrictionException
import org.schabi.newpipe.extractor.exceptions.PrivateContentException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

/** A route's failure told apart: a bot check on this network, a song refused for itself, or anything else. */
class RouteRefusalsTest {
    @Test
    fun `NewPipe's bot check and rate limit are challenges`() {
        assertEquals(Refusal.CHALLENGE, refusalOf("youtube", SignInConfirmNotBotException("Sign in to confirm you’re not a bot")).refusal)
        assertEquals(Refusal.CHALLENGE, refusalOf("youtube", ReCaptchaException("Rate limited by www.youtube.com", "https://www.youtube.com/watch")).refusal)
    }

    @Test
    fun `a private or region-blocked song is the song's trouble`() {
        assertEquals(Refusal.SONG, refusalOf("youtube", PrivateContentException("This video is private")).refusal)
        assertEquals(Refusal.SONG, refusalOf("youtube", GeographicRestrictionException("Not available in your country")).refusal)
    }

    @Test
    fun `anything else is other, and the route is named`() {
        val refused = refusalOf("youtube", ContentNotAvailableException("Got error: \"Video unavailable\""))
        assertEquals(Refusal.OTHER, refused.refusal)
        assertEquals(Refusal.OTHER, refusalOf("youtube", IOException("timeout")).refusal)
        assertEquals("youtube", refused.routeId)
    }

    @Test
    fun `a client's bot-check playability status is a challenge, with YouTube's curly apostrophe`() {
        val refused = refusalOf("youtube-ios", "x7kGuhlXmFI", "LOGIN_REQUIRED", "Sign in to confirm you’re not a bot")
        assertEquals(Refusal.CHALLENGE, refused.refusal)
        assertEquals("youtube-ios refused x7kGuhlXmFI: LOGIN_REQUIRED \"Sign in to confirm you’re not a bot\"", refused.message)
    }

    @Test
    fun `a client's private, age-restricted or blocked song is the song's, a plain unavailable is other`() {
        assertEquals(Refusal.SONG, refusalOf("c", "v", "LOGIN_REQUIRED", "This video is private").refusal)
        assertEquals(Refusal.SONG, refusalOf("c", "v", "LOGIN_REQUIRED", "Sign in to confirm your age").refusal)
        assertEquals(Refusal.SONG, refusalOf("c", "v", "UNPLAYABLE", "The uploader has not made this video available in your country").refusal)
        assertEquals(Refusal.OTHER, refusalOf("c", "v", "UNPLAYABLE", null).refusal)
        assertEquals(Refusal.OTHER, refusalOf("c", "v", "ERROR", "Video unavailable").refusal)
    }
}
