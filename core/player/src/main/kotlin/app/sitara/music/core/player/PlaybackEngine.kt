package app.sitara.music.core.player

import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.Track
import kotlin.random.Random
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class PlaybackSnapshot(
    val queue: QueueState = QueueState(), val isPlaying: Boolean = false, val positionMs: Long = 0,
    val durationMs: Long = 0, val tuning: PlaybackTuning = PlaybackTuning(), val failedUid: Long? = null, val queueRestored: Boolean = false,
) {
    val failed: Boolean get() = failedUid != null && failedUid == queue.currentEntry?.uid
}

class PlaybackEngine(
    private val port: PlayerPort,
    scope: CoroutineScope,
    timeSource: TimeSource,
    onListen: (Listen) -> Unit = {},
    onPlayStart: (Track) -> Unit = {},
    private val prepareAhead: (Track) -> Unit = {},
) {
    private val _state = MutableStateFlow(PlaybackSnapshot())
    val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()
    private val sleepTimer = SleepTimer(scope, timeSource, onExpire = { port.pause(); port.setSleepGain(1f) }, onFade = port::setSleepGain)
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimer.state
    private val queue: QueueState get() = _state.value.queue
    private val listening = ListeningTracker(timeSource, System::currentTimeMillis, onListen, onPlayStart)
    private var preparedUid: Long? = null
    private var removed: Pair<Int, QueueEntry>? = null
    private var dedupeUndo: DedupeUndo? = null
    private var smartOrderUndo: Pair<Long, List<QueueEntry>>? = null

    fun play(tracks: List<Track>, index: Int) {
        removed = null; dedupeUndo = null
        val next = queue.setQueue(tracks, index)
        publish(next)
        if (next.currentIndex >= 0) port.setQueue(next.entries, next.currentIndex, play = true)
    }

    fun shuffle(tracks: List<Track>, random: Random = Random.Default) {
        if (tracks.isEmpty()) return
        removed = null; dedupeUndo = null
        val next = queue.setQueue(tracks, random.nextInt(tracks.size)).toggleShuffle(random)
        publish(next); port.setQueue(next.entries, next.currentIndex, play = true)
    }

    fun append(tracks: List<Track>, fromRadio: Boolean = false) {
        val q = queue
        if (tracks.isEmpty() || q.currentEntry == null) return
        val at = if (fromRadio) q.entries.size else q.entries.size - q.upNextFromRadio
        val next = tracks.fold(q) { acc, track -> acc.add(track, fromRadio) }.copy(ended = q.ended)
        publish(next); port.insert(at, next.entries.subList(at, at + tracks.size))
    }

    fun addToQueue(tracks: List<Track>) = if (queue.currentEntry == null) play(tracks, 0) else append(tracks)

    fun playNext(tracks: List<Track>) {
        val q = queue
        if (q.currentEntry == null) return play(tracks, 0)
        if (tracks.isEmpty()) return
        val next = q.playNext(tracks)
        publish(next); port.insert(q.currentIndex + 1, next.entries.subList(q.currentIndex + 1, q.currentIndex + 1 + tracks.size))
    }

    fun moveUpNext(from: Int, to: Int) {
        val q = queue; val next = q.moveUpNext(from, to)
        if (next !== q) { publish(next); port.move(q.currentIndex + 1 + from, q.currentIndex + 1 + to) }
    }

    fun removeUpNext(index: Int) {
        val q = queue; val next = q.removeUpNext(index)
        if (next !== q) { removed = index to q.entries[q.currentIndex + 1 + index]; publish(next); port.remove(q.currentIndex + 1 + index) }
    }

    fun undoRemoveUpNext() {
        val (index, entry) = removed ?: return; removed = null
        val q = queue; val next = q.reinsertUpNext(index, entry)
        if (next !== q) { publish(next); port.insert(next.entries.indexOfFirst { it.uid == entry.uid }, listOf(entry)) }
    }

    fun shuffleUpNext(random: Random = Random.Default) {
        val next = queue.shuffleUpNext(random)
        if (next == queue) return
        smartOrderUndo = null; publish(next)
        if (next.currentIndex >= 0) port.reorder(next.entries, next.currentIndex)
    }

    fun reorderUpNext(orderedTracks: List<Track>): Boolean {
        val before = queue; val currentUid = before.currentEntry?.uid ?: return false
        val next = before.reorderUpNext(orderedTracks)
        if (next === before || next == before) return false
        smartOrderUndo = currentUid to before.entries.drop(before.currentIndex + 1)
        publish(next); if (next.currentIndex >= 0) port.reorder(next.entries, next.currentIndex)
        return true
    }

    fun undoReorderUpNext(): Boolean {
        val (expectedUid, prior) = smartOrderUndo ?: return false; smartOrderUndo = null
        val now = queue
        if (now.currentEntry?.uid != expectedUid) return false
        if (now.entries.drop(now.currentIndex + 1).map { it.uid }.toSet() != prior.map { it.uid }.toSet()) return false
        val restored = now.copy(entries = now.entries.take(now.currentIndex + 1) + prior)
        publish(restored); if (restored.currentIndex >= 0) port.reorder(restored.entries, restored.currentIndex)
        return true
    }

    fun dedupeUpNext(): Int {
        val before = queue; val res = before.dedupeUpNext()
        if (res.removed.isEmpty()) return 0
        val pos = port.positionMs
        dedupeUndo = DedupeUndo(before, pos, res.removed.mapTo(HashSet()) { it.uid }); removed = null
        replaceQueueAt(res.queue, pos, port.isPlaying)
        return res.removedCount
    }

    fun undoDedupeUpNext(): Boolean {
        val undo = dedupeUndo ?: return false; dedupeUndo = null
        val now = queue
        if (now.currentEntry?.uid != undo.queue.currentEntry?.uid) return false
        if (now.entries.map { it.uid } != undo.queue.entries.map { it.uid }.filterNot { it in undo.removedUids }) return false
        replaceQueueAt(undo.queue, undo.positionMs, port.isPlaying)
        return true
    }

    fun restore(saved: SavedQueue) {
        if (queue.currentEntry != null) return
        removed = null; dedupeUndo = null
        val restored = saved.toQueueState() ?: return
        port.setRepeatMode(restored.repeatMode); replaceQueueAt(restored, saved.positionMs, play = false)
    }

    private fun replaceQueueAt(next: QueueState, positionMs: Long, play: Boolean) {
        publish(next); port.setQueue(next.entries, next.currentIndex, play = play); port.seekToItem(next.currentIndex, positionMs); refresh()
    }

    fun markQueueRestored() = _state.update { it.copy(queueRestored = true) }
    fun savedQueue(): SavedQueue? = queue.toSaved(port.positionMs)

    fun togglePlay() {
        val q = queue; if (q.currentEntry == null) return
        if (_state.value.failed) return retry()
        when {
            q.ended -> { listening.startOver(q.entries[q.currentIndex].uid); publish(q.copy(ended = false)); port.seekToItem(q.currentIndex, 0); port.play() }
            port.isPlaying -> port.pause()
            else -> port.play()
        }
        refresh()
    }

    fun retry() { if (queue.currentEntry != null) { _state.update { it.copy(failedUid = null) }; port.play(); refresh() } }
    fun next() = moveTo(queue.skipNext())
    fun previous() { if (port.positionMs > 3_000L) seekTo(0) else moveTo(queue.previous()); refresh() }
    fun playUpNext(upNextIndex: Int) = moveTo(queue.skipTo(queue.currentIndex + 1 + upNextIndex))
    fun seekTo(positionMs: Long) { publish(queue.copy(ended = false)); port.seekTo(positionMs); refresh() }

    fun toggleShuffle(random: Random = Random.Default) {
        val next = queue.toggleShuffle(random)
        publish(next); if (next.currentIndex >= 0) port.reorder(next.entries, next.currentIndex)
    }

    fun cycleRepeat() {
        val mode = when (queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }
        publish(queue.withRepeat(mode)); port.setRepeatMode(mode)
    }

    fun setSpeed(speed: Float) = tune(_state.value.tuning.withSpeed(speed))
    fun setPitch(semitones: Int) = tune(_state.value.tuning.withSemitones(semitones))
    fun resetTuning() = tune(PlaybackTuning())
    fun startSleepTimer(minutes: Int) { port.setPauseAtEndOfItem(false); sleepTimer.start(minutes); prepareFollowing() }
    fun extendSleepTimer(minutes: Int) = sleepTimer.extend(minutes)
    fun sleepAtEndOfTrack() { sleepTimer.startEndOfTrack(); port.setPauseAtEndOfItem(true); prepareFollowing() }
    fun cancelSleepTimer() { sleepTimer.cancel(); port.setPauseAtEndOfItem(false); prepareFollowing() }
    fun onItemTransition(uid: Long) { listening.startOver(uid); publish(queue.select(uid)); refresh() }
    fun onPlaybackStateChanged(ended: Boolean) { publish(queue.copy(ended = ended)); refresh() }
    fun onPlayerError() { _state.update { it.copy(failedUid = queue.currentEntry?.uid) }; refresh() }
    fun onPausedAtEndOfItem() { if (sleepTimer.onTrackEnded()) port.setPauseAtEndOfItem(false); refresh() }
    fun checkpointListening() = listening.checkpoint()

    fun refresh() {
        _state.update {
            it.copy(
                isPlaying = port.isPlaying, positionMs = port.positionMs.coerceAtLeast(0),
                durationMs = port.durationMs.takeIf { d -> d > 0 } ?: (it.queue.current?.durationMs ?: 0),
                failedUid = it.failedUid.takeUnless { port.isPlaying },
            )
        }
        listening.update(queue.currentEntry, port.isPlaying); prepareFollowing()
    }

    private fun prepareFollowing() {
        if (!port.isPlaying) return
        val following = queue.followingEntry.takeUnless { sleepTimer.state.value == SleepTimerState.EndOfTrack }
        if (following?.uid == preparedUid) return
        preparedUid = following?.uid; following?.let { prepareAhead(it.track) }
    }

    private fun moveTo(next: QueueState) {
        publish(next); if (next.currentIndex < 0) return
        if (next.ended) port.pause() else { port.seekToItem(next.currentIndex, 0); port.play() }
        refresh()
    }

    private fun tune(tuning: PlaybackTuning) { _state.update { it.copy(tuning = tuning) }; port.setTuning(tuning) }
    private fun publish(next: QueueState) { _state.update { it.copy(queue = next) }; prepareFollowing() }
}

private data class DedupeUndo(val queue: QueueState, val positionMs: Long, val removedUids: Set<Long>)
