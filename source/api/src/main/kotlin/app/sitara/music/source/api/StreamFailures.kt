package app.sitara.music.source.api

import java.io.IOException

/** What one stream route could tell of why it gave no stream. */
enum class Refusal {
    /** The service asked this network to prove it is not a bot, or turned it away for unusual traffic. */
    CHALLENGE,

    /** The song itself is refused, wherever it is asked from: private, removed, age-restricted, region-blocked, paid. */
    SONG,

    /** Anything else: no connection, a timeout, an answer the route could not read. */
    OTHER,
}

/** A route that gave no stream, with what it could tell of why. Its message names the route and the service's words, never a URL or token. */
class StreamRefusedException(val routeId: String, val refusal: Refusal, message: String, cause: Throwable? = null) : IOException(message, cause)

/** Why no route streamed a song, in the terms the listener is told. */
sealed interface StreamFailure {
    /** The service is asking this network to prove it is not a bot; Sitara cannot answer that, and another song will likely meet it too. */
    data object ChallengeRequired : StreamFailure

    /** Any other failure: the song, the connection, a route that broke. */
    data object Other : StreamFailure
}

/**
 * The failure of a song every route failed: [StreamFailure.ChallengeRequired] when a route was challenged and none
 * refused the song itself. A route that was offline or broke does not count against it (the challenged one shows the
 * network reached the service); a song refused as private or removed is the song's trouble, not the network's.
 */
fun streamFailureOf(causes: List<Throwable>): StreamFailure {
    val refusals = causes.mapNotNull { (it as? StreamRefusedException)?.refusal }
    return if (Refusal.CHALLENGE in refusals && Refusal.SONG !in refusals) StreamFailure.ChallengeRequired else StreamFailure.Other
}
