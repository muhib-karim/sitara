package app.sitara.music

import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal

/** The download queue as auto-download for likes sees it. */
interface LikedDownloadQueue {
    /** Every song with a download, and where it stands. */
    fun states(): Map<String, DownloadState>

    /** Queues [tracks]; every one of them is wanted. */
    fun enqueue(tracks: List<Track>)
}

/**
 * Keeps liked songs offline while the listener has Download liked songs on.
 *
 * Turning it on asks once for every like that has no copy, in one batch. A later like asks for itself at once. An
 * unlike never removes a file: the listener may still want the song offline, so removal stays a deliberate action.
 * Every request is remembered, because the download queue reports a new song a moment after it is asked for; without
 * that memory a library update arriving in between would ask again.
 */
class LikedDownloads(private val queue: LikedDownloadQueue) {
    private var enabled = false

    private val asked = mutableSetOf<String>()

    /**
     * The setting is on (or the likes changed while it is): [liked] is every liked song, in library order. Asks once
     * for the ones still missing; a failure is asked for again, so a retry needs no second tap.
     */
    fun sync(liked: List<Track>) {
        enabled = true
        val states = queue.states()
        // A failure is not a copy: forget it, or it would never be tried again while the queue keeps saying FAILED.
        asked.removeAll { states[it] == DownloadState.FAILED }
        val missing = liked.asSequence()
            .filterNot { it.isLocal }
            .filter { track -> states[track.id].let { it == null || it == DownloadState.FAILED } }
            .filter { it.id !in asked }
            .distinctBy { it.id }
            .toList()
        if (missing.isEmpty()) return
        asked += missing.map { it.id }
        queue.enqueue(missing)
    }

    /** The setting is off: nothing more is downloaded, and what is already kept is left. */
    fun disable() {
        enabled = false
    }

    /** A like happened; while the setting is on it downloads without a second tap. */
    fun like(track: Track) {
        if (enabled) sync(listOf(track))
    }

    /**
     * A like was taken back. The file is kept, so there is nothing to remove; forgetting the request lets a later
     * like ask again should the copy have gone in the meantime.
     */
    fun unlike(trackId: String) {
        asked -= trackId
    }
}
