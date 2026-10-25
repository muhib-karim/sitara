package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import app.sitara.music.source.api.StreamUnavailableException

/**
 * Media3's retries, except for a song no route could stream: every route was asked already, and asking again at once
 * (three more times, 0, 1 and 2 s apart) only repeats the refusal, and under a bot check the traffic that brought it.
 * The error shows at once instead; Try again asks every route once more.
 */
@OptIn(UnstableApi::class)
internal class StreamLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (loadErrorInfo.exception.causeChain().any { it is StreamUnavailableException }) C.TIME_UNSET else super.getRetryDelayMsFor(loadErrorInfo)
}

/** [this] and its causes, outermost first, a loop in the chain read once. */
internal fun Throwable.causeChain(): Sequence<Throwable> {
    val seen = mutableSetOf<Throwable>()
    return generateSequence(this) { it.cause }.takeWhile { seen.add(it) }
}
