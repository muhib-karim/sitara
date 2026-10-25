package app.sitara.music.core.player

import app.sitara.music.core.model.PlaybackFailure
import app.sitara.music.source.api.StreamFailure
import app.sitara.music.source.api.StreamUnavailableException

/** Why the player stopped with [error], as the listener is told: a bot check when every route met one, else the song. */
fun playbackFailureOf(error: Throwable): PlaybackFailure {
    val unavailable = error.causeChain().filterIsInstance<StreamUnavailableException>().firstOrNull()
    return if (unavailable?.failure == StreamFailure.ChallengeRequired) PlaybackFailure.CHALLENGE else PlaybackFailure.SONG
}
