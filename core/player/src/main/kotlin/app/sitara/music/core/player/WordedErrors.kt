package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi

@OptIn(UnstableApi::class)
internal class WordedErrors(player: Player, private val songFailed: () -> String = { "Couldn’t play this song. Try again, skip it, or play a download." }) : ForwardingSimpleBasePlayer(player) {
    private var worded: Pair<PlaybackException, PlaybackException>? = null

    override fun getState(): State {
        val state = super.getState()
        val error = state.playerError ?: return state
        val shown = worded?.takeIf { it.first === error }?.second ?: PlaybackException(songFailed(), error, error.errorCode).also { worded = error to it }
        return state.buildUpon().setPlayerError(shown).build()
    }
}
