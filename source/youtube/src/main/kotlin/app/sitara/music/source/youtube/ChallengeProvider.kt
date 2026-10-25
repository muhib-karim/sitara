package app.sitara.music.source.youtube

import org.schabi.newpipe.extractor.services.youtube.PoTokenProvider
import org.schabi.newpipe.extractor.services.youtube.PoTokenResult

/**
 * Proof-of-origin tokens for one client's player request for one video, the answer to a bot check where YouTube asks
 * for one. The only provider Sitara ships is [NoChallengeProvider]: there is no token farm, no third-party token
 * service or installer, no WebView or BotGuard run and no remote script evaluated, and no token is built in. A real
 * provider would need an audited engine in a sandbox with no file or network access (PLAN_ASTRA 4.5) and its own
 * review. Tokens live in memory only, scoped to their video, visitor and client, and expire.
 */
fun interface ChallengeProvider {
    /** A token for [client]'s player request for [videoId], or null when there is none. Called on NewPipe's threads. */
    fun tokenFor(client: ChallengeClient, videoId: String): ChallengeToken?
}

/** The InnerTube clients whose player requests can carry a token. */
enum class ChallengeClient { ANDROID, IOS }

/** One client's token for one video: the visitor it belongs to, the player request's token and the stream URLs' one. */
class ChallengeToken(
    val visitorData: String,
    val playerRequestToken: String,
    val streamingDataToken: String?,
    val expiresAtMs: Long,
) {
    // Never in logs, crash reports or diagnostics.
    override fun toString() = "ChallengeToken(redacted)"
}

/** No tokens: every route asks as it always has. */
object NoChallengeProvider : ChallengeProvider {
    override fun tokenFor(client: ChallengeClient, videoId: String): ChallengeToken? = null
}

/** [provider]'s token for [client] and [videoId] if it has one that has not expired by [nowMs]. */
internal fun ChallengeProvider.freshToken(client: ChallengeClient, videoId: String, nowMs: Long): ChallengeToken? =
    tokenFor(client, videoId)?.takeIf { it.expiresAtMs > nowMs }

internal fun ChallengeToken.toPoTokenResult() = PoTokenResult(visitorData, playerRequestToken, streamingDataToken)

/** NewPipe's provider over [provider], or none for [NoChallengeProvider], so NewPipe asks exactly as it does without one. */
internal fun newPipeTokensFor(provider: ChallengeProvider, now: () -> Long = System::currentTimeMillis): PoTokenProvider? =
    if (provider === NoChallengeProvider) null else NewPipePoTokens(provider, now)

/** [provider] as NewPipe's token source: the web clients never get one from it, Android and iOS get fresh ones only. */
internal class NewPipePoTokens(private val provider: ChallengeProvider, private val now: () -> Long) : PoTokenProvider {
    override fun getWebClientPoToken(videoId: String): PoTokenResult? = null

    override fun getWebEmbedClientPoToken(videoId: String): PoTokenResult? = null

    override fun getAndroidClientPoToken(videoId: String): PoTokenResult? = provider.freshToken(ChallengeClient.ANDROID, videoId, now())?.toPoTokenResult()

    override fun getIosClientPoToken(videoId: String): PoTokenResult? = provider.freshToken(ChallengeClient.IOS, videoId, now())?.toPoTokenResult()
}
