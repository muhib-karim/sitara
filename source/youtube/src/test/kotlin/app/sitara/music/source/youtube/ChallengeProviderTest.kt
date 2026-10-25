package app.sitara.music.source.youtube

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The proof-of-origin port: the shipped provider gives nothing, and a real one reaches NewPipe only fresh and only for Android and iOS. */
class ChallengeProviderTest {
    private var now = 1_000L
    private val token = ChallengeToken("visitor-1", "request-1", "stream-1", expiresAtMs = 5_000)
    private val provider = ChallengeProvider { _, _ -> token }

    @Test
    fun `the shipped provider gives no token and leaves NewPipe without a token source`() {
        assertNull(NoChallengeProvider.tokenFor(ChallengeClient.IOS, "x7kGuhlXmFI"))
        assertNull(newPipeTokensFor(NoChallengeProvider))
    }

    @Test
    fun `android and ios get the provider's token with its visitor and both parts`() {
        val tokens = newPipeTokensFor(provider) { now }!!
        val ios = tokens.getIosClientPoToken("x7kGuhlXmFI")!!
        assertEquals("visitor-1", ios.visitorData)
        assertEquals("request-1", ios.playerRequestPoToken)
        assertEquals("stream-1", ios.streamingDataPoToken)
        assertEquals("request-1", tokens.getAndroidClientPoToken("x7kGuhlXmFI")!!.playerRequestPoToken)
    }

    @Test
    fun `the web clients never get a token from the port`() {
        val tokens = newPipeTokensFor(provider) { now }!!
        assertNull(tokens.getWebClientPoToken("x7kGuhlXmFI"))
        assertNull(tokens.getWebEmbedClientPoToken("x7kGuhlXmFI"))
    }

    @Test
    fun `an expired token is not used`() {
        now = 5_000
        assertNull(newPipeTokensFor(provider) { now }!!.getIosClientPoToken("x7kGuhlXmFI"))
        assertNull(provider.freshToken(ChallengeClient.IOS, "x7kGuhlXmFI", 6_000))
    }

    @Test
    fun `a token never prints itself`() {
        assertEquals("ChallengeToken(redacted)", token.toString())
        assertFalse("request-1" in "$token")
    }
}
