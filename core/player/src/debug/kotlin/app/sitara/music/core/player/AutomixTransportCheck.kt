package app.sitara.music.core.player

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.automix.AutomixPlanner
import app.sitara.music.core.player.automix.Transition
import kotlin.math.abs
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeout

/** Debug device gate: samples the production crossfader with real, advancing ExoPlayer transports. Main thread. */
suspend fun checkAutomixTransport(context: Context, uri: String, beats: SongBeats, diagnostic: (String) -> Unit = {}): String = coroutineScope {
    val main = ExoPlayer.Builder(context).build()
    val tail = ExoPlayer.Builder(context).build()
    val startedAt = SystemClock.elapsedRealtime()
    fun event(value: String) = diagnostic("AUTOMIX EVENT t=${SystemClock.elapsedRealtime() - startedAt} main=${main.currentPosition} tail=${tail.currentPosition} $value")
    main.addListener(object : Player.Listener {
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) =
            event("seek=$reason from=${oldPosition.positionMs} to=${newPosition.positionMs}")
        override fun onIsPlayingChanged(isPlaying: Boolean) = event("mainPlaying=$isPlaying")
    })
    tail.addListener(object : Player.Listener {
        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = event("tailSpeed=${playbackParameters.speed}")
        override fun onIsPlayingChanged(isPlaying: Boolean) = event("tailPlaying=$isPlaying")
    })
    val outgoing = Track("check-out", "Outgoing", "Fixture", "First", 34_000, Artwork(listOf(0)))
    val incoming = outgoing.copy(id = "check-in", album = "Second")
    val items = listOf(outgoing, incoming).map { MediaItem.Builder().setMediaId(it.id).setUri(uri).build() }
    var active: Transition? = null
    val fader = Crossfader(
        main, tail, this,
        trackOf = { if (it.mediaId == outgoing.id) outgoing else incoming },
        beatsOf = { beats.copy(trackId = it) },
        onBlend = { active = it; diagnostic("AUTOMIX TRACE blend=$it") },
    ) {}
    try {
        fader.automix = true
        val plan = AutomixPlanner.plan(beats, 34_000, beats, 6_000)
        check(plan.onBeat) { "fixture has no beat transition" }
        diagnostic("AUTOMIX TRACE plan=$plan")
        main.setMediaItems(items, 0, plan.fadeAtMs - 1_000)
        main.prepare()
        main.play()
        var samples = 0
        var maxError = 0.0
        // Includes initial preparation, the production 10-second alignment bound and two seconds of samples.
        withTimeout(20_000) {
            while (samples < 100) {
                if (active == null || samples % 10 == 0) {
                    diagnostic(
                        "AUTOMIX TRACE t=${SystemClock.elapsedRealtime() - startedAt} samples=$samples main=${main.currentMediaItem?.mediaId},${main.currentPosition},${main.playbackState},${main.isPlaying},${main.volume},${main.playerError?.errorCodeName}" +
                            " tail=${tail.currentPosition},${tail.playbackState},${tail.isPlaying},${tail.volume},${tail.playerError?.errorCodeName}",
                    )
                }
                // Readiness is observed independently of a published beat claim or isPlaying filter.
                if (main.currentMediaItem?.mediaId == incoming.id && main.volume > 0.001f) {
                    check(main.playbackState == Player.STATE_READY && main.isPlaying) { "incoming audible before ready" }
                }
                val playing = active
                if (playing != null && main.volume > 0.001f) {
                    check(main.isPlaying && tail.isPlaying && tail.playbackState == Player.STATE_READY) { "beat overlap before ready" }
                    val difference = abs(playing.outgoingGrid!!.beatPhase(tail.currentPosition.toDouble()) - playing.incomingGrid!!.beatPhase(main.currentPosition.toDouble()))
                    maxError = maxOf(maxError, minOf(difference, 1 - difference))
                    samples++
                }
                delay(20)
            }
        }
        "AUTOMIX TRANSPORT samples=$samples max_phase_error=${"%.4f".format(java.util.Locale.ROOT, maxError)} readiness=ready"
    } finally {
        fader.release()
        main.release()
    }
}
