package app.sitara.music.source.api

import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.Track

enum class SendOutcome { SENT, TRY_LATER, SIGN_IN_AGAIN, REFUSED }

interface ScrobbleClient {
    suspend fun nowPlaying(track: Track): SendOutcome

    suspend fun submit(scrobbles: List<Scrobble>): SendOutcome
}
