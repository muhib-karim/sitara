package app.sitara.music.core.player

import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.Track
import kotlin.time.TimeMark
import kotlin.time.TimeSource

internal const val PLAY_COUNTS_AFTER_MS = 30_000L

internal class ListeningTracker(
    private val timeSource: TimeSource,
    private val wallClock: () -> Long,
    private val onListen: (Listen) -> Unit,
    private val onStart: (Track) -> Unit = {},
) {
    private var entry: QueueEntry? = null
    private var startedAtMs: Long? = null
    private var heardMs = 0L
    private var playingSince: TimeMark? = null
    private var reportedMs = 0L

    fun update(current: QueueEntry?, playing: Boolean) {
        if (current?.uid != entry?.uid) { finish(); entry = current }
        val since = playingSince
        val playingEntry = entry
        if (playing && since == null && playingEntry != null) {
            if (startedAtMs == null) { startedAtMs = wallClock(); onStart(playingEntry.track) }
            playingSince = timeSource.markNow()
        } else if (!playing && since != null) {
            heardMs += since.elapsedNow().inWholeMilliseconds
            playingSince = null
            checkpoint()
        }
    }

    fun startOver(uid: Long) {
        val current = entry?.takeIf { it.uid == uid } ?: return
        finish()
        entry = current
    }

    fun checkpoint() {
        val track = entry?.track ?: return
        val startedAt = startedAtMs ?: return
        val heard = heardMs + (playingSince?.elapsedNow()?.inWholeMilliseconds ?: 0)
        val countsAfter = if (track.durationMs > 0) minOf(PLAY_COUNTS_AFTER_MS, track.durationMs / 2) else PLAY_COUNTS_AFTER_MS
        if (heard < countsAfter || heard == reportedMs) return
        reportedMs = heard
        onListen(Listen(track, startedAt, heard))
    }

    private fun finish() {
        playingSince?.let { heardMs += it.elapsedNow().inWholeMilliseconds }
        playingSince = null
        checkpoint()
        entry = null; startedAtMs = null; heardMs = 0; reportedMs = 0
    }
}
