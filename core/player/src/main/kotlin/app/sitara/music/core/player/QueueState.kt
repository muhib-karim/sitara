package app.sitara.music.core.player

import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.Track
import kotlin.random.Random

data class QueueEntry(val uid: Long, val track: Track, val fromRadio: Boolean = false)

data class DedupeResult(val queue: QueueState, val removed: List<QueueEntry>) {
    val removedCount: Int get() = removed.size
}

data class QueueState(
    val entries: List<QueueEntry> = emptyList(), val currentIndex: Int = -1, val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffled: Boolean = false, val originalOrder: List<QueueEntry> = emptyList(), val ended: Boolean = false, val nextUid: Long = 0,
) {
    val items: List<Track> get() = entries.map { it.track }
    val currentEntry: QueueEntry? get() = entries.getOrNull(currentIndex)
    val current: Track? get() = currentEntry?.track
    val upNext: List<Track> get() = if (currentIndex < 0) items else items.drop(currentIndex + 1)
    val hasNext: Boolean get() = repeatMode != RepeatMode.OFF || currentIndex < entries.lastIndex
    val followingEntry: QueueEntry? get() = when {
        currentIndex < 0 || ended || repeatMode == RepeatMode.ONE -> null
        currentIndex < entries.lastIndex -> entries[currentIndex + 1]
        repeatMode == RepeatMode.ALL && entries.size > 1 -> entries[0]
        else -> null
    }
    val upNextFromRadio: Int get() = entries.drop(currentIndex + 1).takeLastWhile { it.fromRadio }.size
    val runningOut: Boolean get() = currentIndex >= 0 && repeatMode == RepeatMode.OFF && currentIndex >= entries.lastIndex - 1

    fun setQueue(tracks: List<Track>, startIndex: Int = 0): QueueState = QueueState(
        tracks.mapIndexed { i, t -> QueueEntry(nextUid + i, t) },
        if (tracks.isEmpty()) -1 else startIndex.coerceIn(0, tracks.lastIndex), repeatMode, nextUid = nextUid + tracks.size,
    )

    fun add(track: Track, fromRadio: Boolean = false): QueueState {
        val entry = QueueEntry(nextUid, track, fromRadio)
        val at = if (fromRadio) entries.size else entries.size - upNextFromRadio
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(if (fromRadio) size else size - takeLastWhile { it.fromRadio }.size, entry) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(at, entry) }, currentIndex = if (currentIndex < 0) at else currentIndex, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }

    fun addNext(track: Track): QueueState {
        if (currentIndex < 0) return add(track)
        val entry = QueueEntry(nextUid, track)
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(indexOfFirst { it.uid == currentEntry?.uid } + 1, entry) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, entry) }, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }

    fun playNext(tracks: List<Track>): QueueState = tracks.asReversed().fold(this) { q, t -> q.addNext(t) }.copy(ended = ended)
    fun moveUpNext(from: Int, to: Int): QueueState = if (from !in upNext.indices || to !in upNext.indices) this else move(currentIndex + 1 + from, currentIndex + 1 + to)
    fun removeUpNext(index: Int): QueueState = if (index !in upNext.indices) this else remove(currentIndex + 1 + index)

    fun shuffleUpNext(random: Random = Random.Default): QueueState {
        if (currentIndex < 0) return this
        val radio = upNextFromRadio; val ownStart = currentIndex + 1; val ownEnd = entries.size - radio
        if (ownEnd - ownStart < 2 && radio < 2) return this
        return copy(entries = entries.take(ownStart) + entries.subList(ownStart, ownEnd).shuffled(random) + entries.takeLast(radio).shuffled(random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    }

    fun reorderUpNext(orderedTracks: List<Track>): QueueState {
        if (currentIndex < 0 || orderedTracks.size < 2) return this
        val upcoming = entries.drop(currentIndex + 1)
        if (upcoming.size < 2) return this
        val buckets = HashMap<String, ArrayDeque<QueueEntry>>(upcoming.size)
        for (e in upcoming) buckets.getOrPut(e.track.id) { ArrayDeque() }.addLast(e)
        val reordered = ArrayList<QueueEntry>(upcoming.size)
        for (t in orderedTracks) buckets[t.id]?.removeFirstOrNull()?.let(reordered::add)
        for (e in upcoming) if (buckets[e.track.id]?.removeFirstOrNull() != null) reordered.add(e)
        return if (reordered == upcoming) this else copy(entries = entries.take(currentIndex + 1) + reordered)
    }

    fun dedupeUpNext(): DedupeResult {
        if (currentIndex < 0) return DedupeResult(this, emptyList())
        val seen = HashSet<String>(); val kept = ArrayList<QueueEntry>(entries.size); val removed = ArrayList<QueueEntry>()
        entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else removed += e }
        if (removed.isEmpty()) return DedupeResult(this, emptyList())
        val gone = removed.mapTo(HashSet()) { it.uid }
        return DedupeResult(copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in gone }), removed)
    }

    fun reinsertUpNext(index: Int, entry: QueueEntry): QueueState {
        if (currentIndex < 0 || entries.any { it.uid == entry.uid }) return this
        val at = (currentIndex + 1 + index).coerceIn(currentIndex + 1, entries.size)
        return copy(entries = entries.toMutableList().apply { add(at, entry) }, originalOrder = if (shuffled) originalOrder + entry else originalOrder, ended = false)
    }

    fun move(from: Int, to: Int): QueueState {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val newIdx = when {
            currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1
            from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex
        }
        return copy(entries = entries.toMutableList().apply { add(to, removeAt(from)) }, currentIndex = newIdx)
    }

    fun remove(index: Int): QueueState {
        if (index !in entries.indices) return this
        val rem = entries[index]; val list = entries.toMutableList().apply { removeAt(index) }
        val newIdx = when { list.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(list.lastIndex); else -> currentIndex }
        return copy(entries = list, currentIndex = newIdx, originalOrder = originalOrder.filter { it.uid != rem.uid })
    }

    fun withRepeat(mode: RepeatMode): QueueState = copy(repeatMode = mode)

    fun toggleShuffle(random: Random = Random.Default): QueueState {
        val now = currentEntry
        return if (shuffled) {
            copy(entries = originalOrder, currentIndex = originalOrder.indexOfFirst { it.uid == now?.uid }, shuffled = false, originalOrder = emptyList())
        } else {
            val (radio, own) = entries.filterIndexed { i, _ -> i != currentIndex }.partition { it.fromRadio }
            copy(entries = listOfNotNull(now) + own.shuffled(random) + radio.shuffled(random), currentIndex = if (now == null) -1 else 0, shuffled = true, originalOrder = entries)
        }
    }

    fun next(): QueueState = when { entries.isEmpty() -> this; repeatMode == RepeatMode.ONE -> copy(ended = false); else -> skipNext() }
    fun skipNext(): QueueState = when { entries.isEmpty() -> this; currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1, ended = false); repeatMode == RepeatMode.OFF -> copy(ended = true); else -> copy(currentIndex = 0, ended = false) }
    fun previous(): QueueState = when { entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1, ended = false); repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex, ended = false); else -> copy(currentIndex = 0, ended = false) }
    fun skipTo(index: Int): QueueState = if (index in entries.indices) copy(currentIndex = index, ended = false) else this
    fun select(uid: Long): QueueState = entries.indexOfFirst { it.uid == uid }.let { if (it < 0) this else copy(currentIndex = it, ended = false) }
}
