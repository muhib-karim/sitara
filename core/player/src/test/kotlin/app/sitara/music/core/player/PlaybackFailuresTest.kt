package app.sitara.music.core.player

import androidx.media3.common.PlaybackException
import androidx.media3.exoplayer.ExoPlaybackException
import app.sitara.music.core.model.PlaybackFailure
import app.sitara.music.source.api.Refusal
import app.sitara.music.source.api.StreamRefusedException
import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The player's error, read for why: a bot check every route met, or anything else. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackFailuresTest {
    private fun playerError(vararg refusals: Refusal): PlaybackException {
        val unavailable = StreamUnavailableException("t1", refusals.map { StreamRefusedException("route", it, "route: $it") })
        // As StreamUriResolver and ExoPlayer wrap it.
        return ExoPlaybackException.createForSource(IOException("Could not resolve a stream for t1", unavailable), PlaybackException.ERROR_CODE_IO_UNSPECIFIED)
    }

    @Test
    fun `a bot check every route met is a challenge`() {
        assertEquals(PlaybackFailure.CHALLENGE, playbackFailureOf(playerError(Refusal.CHALLENGE, Refusal.OTHER)))
    }

    @Test
    fun `a song refused for itself, or any other error, is the song's`() {
        assertEquals(PlaybackFailure.SONG, playbackFailureOf(playerError(Refusal.CHALLENGE, Refusal.SONG)))
        assertEquals(PlaybackFailure.SONG, playbackFailureOf(ExoPlaybackException.createForSource(IOException("reset"), PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED)))
    }
}
