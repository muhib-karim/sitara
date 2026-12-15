package app.sitara.music.core.player

import app.sitara.music.core.model.SavedQueue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest

internal const val QUEUE_SAVE_DEBOUNCE_MS = 1_000L
internal const val QUEUE_SAVE_INTERVAL_MS = 15_000L

fun QueueState.toSaved(positionMs: Long): SavedQueue? {
    if (currentEntry == null) return null
    val unshuffled = if (shuffled) originalOrder.map { o -> entries.indexOfFirst { it.uid == o.uid } } else null
    return SavedQueue(items, currentIndex, if (ended) 0 else positionMs.coerceAtLeast(0), repeatMode, unshuffled)
}

fun SavedQueue.toQueueState(): QueueState? {
    if (currentIndex !in tracks.indices) return null
    val entries = tracks.mapIndexed { i, track -> QueueEntry(i.toLong(), track) }
    val order = unshuffledOrder?.takeIf { it.sorted() == tracks.indices.toList() }
    return QueueState(entries, currentIndex, repeatMode, order != null, order?.map(entries::get).orEmpty(), nextUid = entries.size.toLong())
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal suspend fun keepSaving(engine: PlaybackEngine, save: (SavedQueue) -> Unit) {
    val playing = engine.state.map { it.isPlaying }.distinctUntilChanged()
    merge(
        engine.state.map { it.queue }.distinctUntilChanged().debounce(QUEUE_SAVE_DEBOUNCE_MS),
        playing.filter { !it },
        playing.transformLatest { while (it) { delay(QUEUE_SAVE_INTERVAL_MS); emit(Unit) } },
    ).collect {
        engine.checkpointListening()
        engine.savedQueue()?.let(save)
    }
}
