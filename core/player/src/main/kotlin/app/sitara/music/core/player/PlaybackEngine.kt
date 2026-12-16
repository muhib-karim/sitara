package app.sitara.music.core.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.harmonicCompatibility
import com.google.common.util.concurrent.ListenableFuture
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal const val PLAY_COUNTS_AFTER_MS = 30_000L
internal const val QUEUE_SAVE_DEBOUNCE_MS = 1_000L
internal const val QUEUE_SAVE_INTERVAL_MS = 15_000L

data class QueueEntry(val uid: Long, val track: Track, val fromRadio: Boolean = false)
data class DedupeResult(val queue: QueueState, val removed: List<QueueEntry>) { val removedCount get() = removed.size }

data class QueueState(
    val entries: List<QueueEntry> = emptyList(), val currentIndex: Int = -1, val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffled: Boolean = false, val originalOrder: List<QueueEntry> = emptyList(), val ended: Boolean = false, val nextUid: Long = 0,
) {
    val items: List<Track> get() = entries.map { it.track }
    val currentEntry get() = entries.getOrNull(currentIndex); val current get() = currentEntry?.track
    val upNext get() = if (currentIndex < 0) items else items.drop(currentIndex + 1)
    val hasNext get() = repeatMode != RepeatMode.OFF || currentIndex < entries.lastIndex
    val followingEntry get() = when { currentIndex < 0 || ended || repeatMode == RepeatMode.ONE -> null; currentIndex < entries.lastIndex -> entries[currentIndex + 1]; repeatMode == RepeatMode.ALL && entries.size > 1 -> entries[0]; else -> null }
    val upNextFromRadio get() = entries.drop(currentIndex + 1).takeLastWhile { it.fromRadio }.size
    val runningOut get() = currentIndex >= 0 && repeatMode == RepeatMode.OFF && currentIndex >= entries.lastIndex - 1

    fun setQueue(tracks: List<Track>, startIndex: Int = 0) = QueueState(tracks.mapIndexed { i, t -> QueueEntry(nextUid + i, t) }, if (tracks.isEmpty()) -1 else startIndex.coerceIn(0, tracks.lastIndex), repeatMode, nextUid = nextUid + tracks.size)
    fun add(track: Track, fromRadio: Boolean = false): QueueState {
        val e = QueueEntry(nextUid, track, fromRadio); val at = if (fromRadio) entries.size else entries.size - upNextFromRadio
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(if (fromRadio) size else size - takeLastWhile { it.fromRadio }.size, e) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(at, e) }, currentIndex = if (currentIndex < 0) at else currentIndex, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }
    fun addNext(track: Track): QueueState {
        if (currentIndex < 0) return add(track); val e = QueueEntry(nextUid, track)
        val orig = if (shuffled) originalOrder.toMutableList().apply { add(indexOfFirst { it.uid == currentEntry?.uid } + 1, e) } else originalOrder
        return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, e) }, originalOrder = orig, ended = false, nextUid = nextUid + 1)
    }
    fun playNext(tracks: List<Track>) = tracks.asReversed().fold(this) { q, t -> q.addNext(t) }.copy(ended = ended)
    fun moveUpNext(from: Int, to: Int) = if (from !in upNext.indices || to !in upNext.indices) this else move(currentIndex + 1 + from, currentIndex + 1 + to)
    fun removeUpNext(index: Int) = if (index !in upNext.indices) this else remove(currentIndex + 1 + index)
    fun shuffleUpNext(random: Random = Random.Default): QueueState {
        if (currentIndex < 0) return this; val radio = upNextFromRadio; val os = currentIndex + 1; val oe = entries.size - radio; if (oe - os < 2 && radio < 2) return this
        return copy(entries = entries.take(os) + entries.subList(os, oe).shuffled(random) + entries.takeLast(radio).shuffled(random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    }
    fun reorderUpNext(orderedTracks: List<Track>): QueueState {
        if (currentIndex < 0 || orderedTracks.size < 2) return this; val upcoming = entries.drop(currentIndex + 1); if (upcoming.size < 2) return this
        val buckets = HashMap<String, ArrayDeque<QueueEntry>>(upcoming.size); for (e in upcoming) buckets.getOrPut(e.track.id) { ArrayDeque() }.addLast(e)
        val reordered = ArrayList<QueueEntry>(upcoming.size); for (t in orderedTracks) buckets[t.id]?.removeFirstOrNull()?.let(reordered::add)
        for (e in upcoming) if (buckets[e.track.id]?.removeFirstOrNull() != null) reordered.add(e)
        return if (reordered == upcoming) this else copy(entries = entries.take(currentIndex + 1) + reordered)
    }
    fun dedupeUpNext(): DedupeResult {
        if (currentIndex < 0) return DedupeResult(this, emptyList()); val seen = HashSet<String>(); val kept = ArrayList<QueueEntry>(entries.size); val rem = ArrayList<QueueEntry>()
        entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else rem += e }
        if (rem.isEmpty()) return DedupeResult(this, emptyList()); val gone = rem.mapTo(HashSet()) { it.uid }
        return DedupeResult(copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in gone }), rem)
    }
    fun reinsertUpNext(index: Int, entry: QueueEntry): QueueState {
        if (currentIndex < 0 || entries.any { it.uid == entry.uid }) return this
        return copy(entries = entries.toMutableList().apply { add((currentIndex + 1 + index).coerceIn(currentIndex + 1, entries.size), entry) }, originalOrder = if (shuffled) originalOrder + entry else originalOrder, ended = false)
    }
    fun move(from: Int, to: Int): QueueState {
        if (from !in entries.indices || to !in entries.indices || from == to) return this
        val ni = when { currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1; from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex }
        return copy(entries = entries.toMutableList().apply { add(to, removeAt(from)) }, currentIndex = ni)
    }
    fun remove(index: Int): QueueState {
        if (index !in entries.indices) return this; val rem = entries[index]; val list = entries.toMutableList().apply { removeAt(index) }
        val ni = when { list.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(list.lastIndex); else -> currentIndex }
        return copy(entries = list, currentIndex = ni, originalOrder = originalOrder.filter { it.uid != rem.uid })
    }
    fun withRepeat(mode: RepeatMode) = copy(repeatMode = mode)
    fun toggleShuffle(random: Random = Random.Default): QueueState {
        val now = currentEntry
        return if (shuffled) {
            copy(entries = originalOrder, currentIndex = originalOrder.indexOfFirst { it.uid == now?.uid }, shuffled = false, originalOrder = emptyList())
        } else { val (r, o) = entries.filterIndexed { i, _ -> i != currentIndex }.partition { it.fromRadio }; copy(entries = listOfNotNull(now) + o.shuffled(random) + r.shuffled(random), currentIndex = if (now == null) -1 else 0, shuffled = true, originalOrder = entries) }
    }
    fun next() = when { entries.isEmpty() -> this; repeatMode == RepeatMode.ONE -> copy(ended = false); else -> skipNext() }
    fun skipNext() = when { entries.isEmpty() -> this; currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1, ended = false); repeatMode == RepeatMode.OFF -> copy(ended = true); else -> copy(currentIndex = 0, ended = false) }
    fun previous() = when { entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1, ended = false); repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex, ended = false); else -> copy(currentIndex = 0, ended = false) }
    fun skipTo(index: Int) = if (index in entries.indices) copy(currentIndex = index, ended = false) else this
    fun select(uid: Long) = entries.indexOfFirst { it.uid == uid }.let { if (it < 0) this else copy(currentIndex = it, ended = false) }
}

fun QueueState.toSaved(positionMs: Long): SavedQueue? = currentEntry?.let { SavedQueue(items, currentIndex, if (ended) 0 else positionMs.coerceAtLeast(0), repeatMode, if (shuffled) originalOrder.map { o -> entries.indexOfFirst { it.uid == o.uid } } else null) }
fun SavedQueue.toQueueState(): QueueState? {
    if (currentIndex !in tracks.indices) return null; val entries = tracks.mapIndexed { i, t -> QueueEntry(i.toLong(), t) }
    val order = unshuffledOrder?.takeIf { it.sorted() == tracks.indices.toList() }
    return QueueState(entries, currentIndex, repeatMode, order != null, order?.map(entries::get).orEmpty(), nextUid = entries.size.toLong())
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
internal suspend fun keepSaving(engine: PlaybackEngine, save: (SavedQueue) -> Unit) {
    val playing = engine.state.map { it.isPlaying }.distinctUntilChanged()
    merge(engine.state.map { it.queue }.distinctUntilChanged().debounce(QUEUE_SAVE_DEBOUNCE_MS), playing.filter { !it }, playing.transformLatest { while (it) { delay(QUEUE_SAVE_INTERVAL_MS); emit(Unit) } }).collect { engine.checkpointListening(); engine.savedQueue()?.let(save) }
}

class EngineGate {
    private var engine: PlaybackEngine? = null; private val pending = ArrayDeque<(PlaybackEngine) -> Unit>()
    fun run(action: (PlaybackEngine) -> Unit) { engine?.let(action) ?: pending.addLast(action) }
    fun attach(engine: PlaybackEngine?) { this.engine = engine; if (engine != null) while (pending.isNotEmpty()) pending.removeFirst()(engine) }
}

internal class ListeningTracker(private val ts: TimeSource, private val wallClock: () -> Long, private val onListen: (Listen) -> Unit, private val onStart: (Track) -> Unit = {}) {
    private var entry: QueueEntry? = null; private var startedAtMs: Long? = null; private var heardMs = 0L; private var playingSince: TimeMark? = null; private var reportedMs = 0L
    fun update(current: QueueEntry?, playing: Boolean) {
        if (current?.uid != entry?.uid) { finish(); entry = current }; val since = playingSince; val cur = entry
        if (playing && since == null && cur != null) { if (startedAtMs == null) { startedAtMs = wallClock(); onStart(cur.track) }; playingSince = ts.markNow() } else if (!playing && since != null) { heardMs += since.elapsedNow().inWholeMilliseconds; playingSince = null; checkpoint() }
    }
    fun startOver(uid: Long) { val cur = entry?.takeIf { it.uid == uid } ?: return; finish(); entry = cur }
    fun checkpoint() {
        val t = entry?.track ?: return; val st = startedAtMs ?: return; val h = heardMs + (playingSince?.elapsedNow()?.inWholeMilliseconds ?: 0)
        val need = if (t.durationMs > 0) minOf(PLAY_COUNTS_AFTER_MS, t.durationMs / 2) else PLAY_COUNTS_AFTER_MS
        if (h >= need && h != reportedMs) { reportedMs = h; onListen(Listen(t, st, h)) }
    }
    private fun finish() { playingSince?.let { heardMs += it.elapsedNow().inWholeMilliseconds }; playingSince = null; checkpoint(); entry = null; startedAtMs = null; heardMs = 0; reportedMs = 0 }
}

sealed interface SleepTimerState { data object Off : SleepTimerState; data class Counting(val remainingMs: Long) : SleepTimerState; data object EndOfTrack : SleepTimerState }
class SleepGain {
    var value: Float = 1f; private set; private val outputs = mutableListOf<(Float) -> Unit>()
    internal fun attach(output: (Float) -> Unit) { outputs += output; output(value) }
    fun set(gain: Float) { value = gain.coerceIn(0f, 1f); outputs.forEach { it(value) } }
    fun reset() = set(1f)
}
internal class PlayerGain(private val sleepGain: SleepGain, private val apply: (Float) -> Unit) {
    private var env = 1f; val volume get() = env * sleepGain.value; init { sleepGain.attach { apply(volume) } }
    fun setEnvelope(gain: Float) { env = gain.coerceIn(0f, 1f); apply(volume) }
}
class SleepTimer(private val scope: CoroutineScope, private val timeSource: TimeSource, private val onFade: (Float) -> Unit = {}, private val onExpire: () -> Unit) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off); val state: StateFlow<SleepTimerState> = _state.asStateFlow()
    private var job: Job? = null; private var deadline: TimeMark? = null
    private fun remainingMs(): Long = -(deadline ?: return 0L).elapsedNow().inWholeMilliseconds
    fun start(minutes: Int) {
        require(minutes > 0); job?.cancel(); deadline = timeSource.markNow() + minutes.minutes; onFade(1f); _state.value = SleepTimerState.Counting(remainingMs())
        job = scope.launch {
            var shown = -1L
            while (true) {
                val r = remainingMs(); if (r <= 0) break; val w = ((r + 999) / 1_000) * 1_000; if (w != shown) { shown = w; _state.value = SleepTimerState.Counting(w) }
                if (r <= FADE_MS) { onFade(fadeGain(r)); delay(minOf(50L, r)) } else { val s = r % 1_000L; delay(minOf(if (s == 0L) 1_000L else s, r - FADE_MS)) }
            }
            onFade(0f); deadline = null; job = null; _state.value = SleepTimerState.Off; onExpire()
        }
    }
    fun extend(minutes: Int) { require(minutes > 0); deadline = (deadline ?: return) + minutes.minutes; onFade(1f); _state.value = SleepTimerState.Counting(remainingMs() / 1_000L * 1_000L) }
    fun startEndOfTrack() = stopTo(SleepTimerState.EndOfTrack)
    fun onTrackEnded(): Boolean { if (_state.value != SleepTimerState.EndOfTrack) return false; _state.value = SleepTimerState.Off; onExpire(); return true }
    fun cancel() = stopTo(SleepTimerState.Off)
    private fun stopTo(next: SleepTimerState) { job?.cancel(); job = null; deadline = null; onFade(1f); _state.value = next }
    companion object { const val FADE_MS = 8_000L; fun fadeGain(rem: Long, fadeMs: Long = FADE_MS) = if (fadeMs <= 0) (if (rem <= 0) 0f else 1f) else (rem.toFloat() / fadeMs).coerceIn(0f, 1f) }
}

data class TrackTempo(val track: Track, val bpm: Float?)
object SmartQueueDj {
    private val SQRT_2 = sqrt(2.0).toFloat()
    private class Known(val idx: Int, val track: Track, val bpm: Float, val key: String? = null)
    fun tempoDistance(a: Float, b: Float) = if (!a.isFinite() || !b.isFinite() || a <= 0f || b <= 0f) Float.POSITIVE_INFINITY else min(max(a, b) - min(a, b), abs(max(a, b) - 2f * min(a, b)) / SQRT_2)
    fun smoothOrder(current: TrackTempo, upcoming: List<TrackTempo>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.track }; val known = ArrayList<Known>(); val unknown = ArrayList<Track>()
        upcoming.forEachIndexed { i, it -> val b = it.bpm.valid(); if (b != null) known += Known(i, it.track, b) else unknown += it.track }
        if (known.isEmpty()) return upcoming.map { it.track }; val rem = ArrayList(known); val ord = ArrayList<Known>(known.size); val cur = current.bpm.valid()
        var anc = cur ?: rem.removeAt(0).also(ord::add).bpm
        while (rem.isNotEmpty()) anc = rem.removeAt(rem.indices.minWith(compareBy({ tempoDistance(anc, rem[it].bpm) }, { abs(anc - rem[it].bpm) }, { rem[it].idx }))).also(ord::add).bpm
        if (unknown.isEmpty()) return ord.map { it.track }
        val slots = buildList { if (cur != null) tempoDistance(cur, ord[0].bpm).takeIf { it >= 8f }?.let { add(0 to it) }; for (i in 1 until ord.size) tempoDistance(ord[i - 1].bpm, ord[i].bpm).takeIf { it >= 8f }?.let { add(i to it) } }.sortedWith(compareByDescending<Pair<Int, Float>> { it.second }.thenBy { it.first })
        val br = min(unknown.size, slots.size); val by = (0 until br).associate { slots[it].first to unknown[it] }
        return buildList(upcoming.size) { ord.forEachIndexed { i, it -> by[i]?.let(::add); add(it.track) }; for (k in br until unknown.size) add(unknown[k]) }
    }
    fun harmonicOrder(current: TrackTempo, currentKey: String?, upcoming: List<Pair<TrackTempo, String?>>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.first.track }; val rem = upcoming.mapIndexedTo(ArrayList(upcoming.size)) { i, (t, k) -> Known(i, t.track, t.bpm.valid() ?: -1f, k) }
        val ord = ArrayList<Track>(upcoming.size); var ab = current.bpm.valid(); var ak = currentKey
        while (rem.isNotEmpty()) {
            val ch = rem.removeAt(rem.indices.minWith(compareBy({ penalty(ak, rem[it].key) }, { val a = ab; val b = rem[it].bpm.takeIf { x -> x > 0f }; if (a != null && b != null) tempoDistance(a, b) else 500f }, { rem[it].idx })))
            ord += ch.track; ab = ch.bpm.takeIf { it > 0f } ?: ab; ak = ch.key ?: ak
        }
        return ord
    }
    fun averageTransitionJumpBpm(seq: List<TrackTempo>): Float {
        if (seq.size < 2) return 0f; var tot = 0.0; var cnt = 0
        for (i in 0 until seq.lastIndex) { val a = seq[i].bpm.valid(); val b = seq[i + 1].bpm.valid(); if (a != null && b != null) { tot += tempoDistance(a, b); cnt++ } }
        return if (cnt == 0) 0f else (tot / cnt).toFloat()
    }
    private fun penalty(a: String?, b: String?) = if (a.isNullOrBlank() || b.isNullOrBlank()) 4 else when (harmonicCompatibility(a, b)) { "Perfect Match" -> 0; "Relative Key" -> 1; "Energy Boost" -> 2; else -> 3 }
    private fun Float?.valid() = this?.takeIf { it.isFinite() && it > 0f }
}

data class PlaybackSnapshot(val queue: QueueState = QueueState(), val isPlaying: Boolean = false, val positionMs: Long = 0, val durationMs: Long = 0, val tuning: PlaybackTuning = PlaybackTuning(), val failedUid: Long? = null, val queueRestored: Boolean = false) {
    val failed get() = failedUid != null && failedUid == queue.currentEntry?.uid
}
private data class DedupeUndo(val queue: QueueState, val positionMs: Long, val removedUids: Set<Long>)

class PlaybackEngine(private val port: PlayerPort, scope: CoroutineScope, timeSource: TimeSource, onListen: (Listen) -> Unit = {}, onPlayStart: (Track) -> Unit = {}, private val prepareAhead: (Track) -> Unit = {}) {
    private val _state = MutableStateFlow(PlaybackSnapshot()); val state: StateFlow<PlaybackSnapshot> = _state.asStateFlow()
    private val _loopRange = MutableStateFlow<LoopRange?>(null); val loopRange: StateFlow<LoopRange?> = _loopRange.asStateFlow()
    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()
    private val sleepTimer = SleepTimer(scope, timeSource, onExpire = { port.pause(); port.setSleepGain(1f) }, onFade = port::setSleepGain)
    val sleepTimerState: StateFlow<SleepTimerState> = sleepTimer.state; private val queue get() = _state.value.queue
    private val listening = ListeningTracker(timeSource, System::currentTimeMillis, onListen, onPlayStart)
    private var preparedUid: Long? = null; private var removed: Pair<Int, QueueEntry>? = null; private var dedupeUndo: DedupeUndo? = null
    private var smartOrderUndo: Pair<Long, List<QueueEntry>>? = null; private var pendingLoopA: Long? = null
    private var sponsorEntryUid: Long? = null; private var sponsorTrackId: String? = null
    private val skippedSponsorSegments = HashSet<SponsorSegment>()

    fun play(tracks: List<Track>, index: Int) { removed = null; dedupeUndo = null; clearLoop(); clearSponsorState(); val n = queue.setQueue(tracks, index); publish(n); if (n.currentIndex >= 0) port.setQueue(n.entries, n.currentIndex, true) }
    fun shuffle(tracks: List<Track>, random: Random = Random.Default) { if (tracks.isEmpty()) return; removed = null; dedupeUndo = null; clearLoop(); clearSponsorState(); val n = queue.setQueue(tracks, random.nextInt(tracks.size)).toggleShuffle(random); publish(n); port.setQueue(n.entries, n.currentIndex, true) }
    fun append(tracks: List<Track>, fromRadio: Boolean = false) { val q = queue; if (tracks.isEmpty() || q.currentEntry == null) return; val at = if (fromRadio) q.entries.size else q.entries.size - q.upNextFromRadio; val n = tracks.fold(q) { a, t -> a.add(t, fromRadio) }.copy(ended = q.ended); publish(n); port.insert(at, n.entries.subList(at, at + tracks.size)) }
    fun addToQueue(tracks: List<Track>) = if (queue.currentEntry == null) play(tracks, 0) else append(tracks)
    fun playNext(tracks: List<Track>) { val q = queue; if (q.currentEntry == null) return play(tracks, 0); if (tracks.isEmpty()) return; val n = q.playNext(tracks); publish(n); port.insert(q.currentIndex + 1, n.entries.subList(q.currentIndex + 1, q.currentIndex + 1 + tracks.size)) }
    fun moveUpNext(from: Int, to: Int) { val q = queue; val n = q.moveUpNext(from, to); if (n !== q) { publish(n); port.move(q.currentIndex + 1 + from, q.currentIndex + 1 + to) } }
    fun removeUpNext(index: Int) { val q = queue; val n = q.removeUpNext(index); if (n !== q) { removed = index to q.entries[q.currentIndex + 1 + index]; publish(n); port.remove(q.currentIndex + 1 + index) } }
    fun undoRemoveUpNext() { val (i, e) = removed ?: return; removed = null; val n = queue.reinsertUpNext(i, e); if (n !== queue) { publish(n); port.insert(n.entries.indexOfFirst { it.uid == e.uid }, listOf(e)) } }
    fun shuffleUpNext(random: Random = Random.Default) { val n = queue.shuffleUpNext(random); if (n != queue) { smartOrderUndo = null; publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex) } }
    fun reorderUpNext(orderedTracks: List<Track>): Boolean { val b = queue; val uid = b.currentEntry?.uid ?: return false; val n = b.reorderUpNext(orderedTracks); if (n === b || n == b) return false; smartOrderUndo = uid to b.entries.drop(b.currentIndex + 1); publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex); return true }
    fun undoReorderUpNext(): Boolean { val (uid, prior) = smartOrderUndo ?: return false; smartOrderUndo = null; val now = queue; if (now.currentEntry?.uid != uid || now.entries.drop(now.currentIndex + 1).map { it.uid }.toSet() != prior.map { it.uid }.toSet()) return false; val r = now.copy(entries = now.entries.take(now.currentIndex + 1) + prior); publish(r); if (r.currentIndex >= 0) port.reorder(r.entries, r.currentIndex); return true }
    fun dedupeUpNext(): Int { val b = queue; val r = b.dedupeUpNext(); if (r.removed.isEmpty()) return 0; val p = port.positionMs; dedupeUndo = DedupeUndo(b, p, r.removed.mapTo(HashSet()) { it.uid }); removed = null; replaceQueueAt(r.queue, p, port.isPlaying); return r.removedCount }
    fun undoDedupeUpNext(): Boolean { val u = dedupeUndo ?: return false; dedupeUndo = null; val now = queue; if (now.currentEntry?.uid != u.queue.currentEntry?.uid || now.entries.map { it.uid } != u.queue.entries.map { it.uid }.filterNot { it in u.removedUids }) return false; replaceQueueAt(u.queue, u.positionMs, port.isPlaying); return true }
    fun restore(saved: SavedQueue) { if (queue.currentEntry != null) return; removed = null; dedupeUndo = null; clearSponsorState(); val r = saved.toQueueState() ?: return; port.setRepeatMode(r.repeatMode); replaceQueueAt(r, saved.positionMs, false) }
    private fun replaceQueueAt(n: QueueState, posMs: Long, play: Boolean) { publish(n); port.setQueue(n.entries, n.currentIndex, play); port.seekToItem(n.currentIndex, posMs); refresh() }
    fun markQueueRestored() = _state.update { it.copy(queueRestored = true) }
    fun savedQueue() = queue.toSaved(port.positionMs)

    fun togglePlay() { val q = queue; if (q.currentEntry == null) return; if (_state.value.failed) return retry(); when { q.ended -> { clearSponsorState(q.entries[q.currentIndex].uid); listening.startOver(q.entries[q.currentIndex].uid); publish(q.copy(ended = false)); port.seekToItem(q.currentIndex, 0); port.play() }; port.isPlaying -> port.pause(); else -> port.play() }; refresh() }
    fun retry() { if (queue.currentEntry != null) { _state.update { it.copy(failedUid = null) }; port.play(); refresh() } }
    fun next() = moveTo(queue.skipNext()); fun previous() { if (port.positionMs > 3_000L) seekTo(0) else moveTo(queue.previous()); refresh() }
    fun playUpNext(i: Int) = moveTo(queue.skipTo(queue.currentIndex + 1 + i)); fun seekTo(ms: Long) { publish(queue.copy(ended = false)); port.seekTo(ms); refresh() }
    fun toggleShuffle(random: Random = Random.Default) { val n = queue.toggleShuffle(random); publish(n); if (n.currentIndex >= 0) port.reorder(n.entries, n.currentIndex) }
    fun cycleRepeat() { val m = when (queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }; publish(queue.withRepeat(m)); port.setRepeatMode(m) }
    fun setSpeed(speed: Float) = tune(_state.value.tuning.withSpeed(speed)); fun setPitch(semitones: Int) = tune(_state.value.tuning.withSemitones(semitones)); fun resetTuning() = tune(PlaybackTuning())
    fun setLoopRange(range: LoopRange?) { pendingLoopA = null; _loopRange.value = range }
    fun markLoopA() { val a = port.positionMs.coerceAtLeast(0L); pendingLoopA = a; _loopRange.value = _loopRange.value?.takeIf { it.endMs > a }?.let { LoopRange(a, it.endMs) } }
    fun markLoopB() { val b = port.positionMs.coerceAtLeast(0L); val a = pendingLoopA ?: _loopRange.value?.startMs ?: 0L; if (b > a) { _loopRange.value = LoopRange(a, b); pendingLoopA = null } }
    fun clearLoop() { pendingLoopA = null; _loopRange.value = null }
    fun startSleepTimer(minutes: Int) { port.setPauseAtEndOfItem(false); sleepTimer.start(minutes); prepareFollowing() }; fun extendSleepTimer(minutes: Int) = sleepTimer.extend(minutes)
    fun sleepAtEndOfTrack() { sleepTimer.startEndOfTrack(); port.setPauseAtEndOfItem(true); prepareFollowing() }; fun cancelSleepTimer() { sleepTimer.cancel(); port.setPauseAtEndOfItem(false); prepareFollowing() }
    fun onItemTransition(uid: Long) { clearLoop(); clearSponsorState(uid); listening.startOver(uid); publish(queue.select(uid)); refresh() }
    fun onPlaybackStateChanged(ended: Boolean) { publish(queue.copy(ended = ended)); refresh() }
    fun onPlayerError() { _state.update { it.copy(failedUid = queue.currentEntry?.uid) }; refresh() }
    fun onPausedAtEndOfItem() { if (sleepTimer.onTrackEnded()) port.setPauseAtEndOfItem(false); refresh() }
    fun checkpointListening() = listening.checkpoint()

    fun setSponsorSegments(trackId: String?, segments: List<SponsorSegment>) {
        val current = queue.currentEntry
        if (trackId != null && current?.track?.id != trackId) return
        if (current == null && segments.isNotEmpty()) return
        val valid = segments
            .asSequence()
            .filter { it.startMs >= 0L && it.endMs > it.startMs }
            .sortedBy { it.startMs }
            .distinct()
            .toList()
        if (sponsorEntryUid != current?.uid || sponsorTrackId != trackId) {
            skippedSponsorSegments.clear()
        }
        sponsorEntryUid = current?.uid
        sponsorTrackId = current?.track?.id
        _sponsorSegments.value = valid
    }

    fun checkSponsorSkip(positionMs: Long): Long? {
        val current = queue.currentEntry ?: return null
        if (sponsorEntryUid != current.uid || _sponsorSegments.value.isEmpty() || positionMs < 0L) return null
        var probe = positionMs
        var target: Long? = null
        while (true) {
            val hit = _sponsorSegments.value.firstOrNull {
                it !in skippedSponsorSegments && probe >= it.startMs && probe < it.endMs
            } ?: break
            skippedSponsorSegments += hit
            target = hit.endMs
            probe = hit.endMs
        }
        return target
    }

    fun onProgress(positionMs: Long) {
        val curUid = queue.currentEntry?.uid
        if (sponsorEntryUid != null && sponsorEntryUid != curUid) clearSponsorState()
        val pos = positionMs.coerceAtLeast(0L)
        if (port.isPlaying) {
            val loop = _loopRange.value
            if (loop != null && pos >= loop.endMs) {
                port.seekTo(loop.startMs)
            } else {
                checkSponsorSkip(pos)?.let { target ->
                    port.seekTo(if (loop != null && target >= loop.endMs) loop.startMs else target)
                }
            }
        }
        _state.update { it.copy(positionMs = port.positionMs.coerceAtLeast(0L)) }
    }

    fun refresh() {
        val curUid = queue.currentEntry?.uid
        if (sponsorEntryUid != null && sponsorEntryUid != curUid) clearSponsorState()
        val loop = _loopRange.value
        if (loop != null && port.isPlaying && port.positionMs >= loop.endMs) port.seekTo(loop.startMs)
        if (port.isPlaying) {
            checkSponsorSkip(port.positionMs.coerceAtLeast(0L))?.let { target ->
                port.seekTo(if (loop != null && target >= loop.endMs) loop.startMs else target)
            }
        }
        _state.update { it.copy(isPlaying = port.isPlaying, positionMs = port.positionMs.coerceAtLeast(0), durationMs = port.durationMs.takeIf { d -> d > 0 } ?: (it.queue.current?.durationMs ?: 0), failedUid = it.failedUid.takeUnless { port.isPlaying }) }
        listening.update(queue.currentEntry, port.isPlaying); prepareFollowing()
    }
    private fun clearSponsorState(keepSegmentsForSameUid: Long? = null) {
        skippedSponsorSegments.clear()
        if (keepSegmentsForSameUid == null || sponsorEntryUid != keepSegmentsForSameUid) {
            sponsorEntryUid = null
            sponsorTrackId = null
            _sponsorSegments.value = emptyList()
        }
    }
    private fun prepareFollowing() { if (!port.isPlaying) return; val f = queue.followingEntry.takeUnless { sleepTimer.state.value == SleepTimerState.EndOfTrack }; if (f?.uid == preparedUid) return; preparedUid = f?.uid; f?.let { prepareAhead(it.track) } }
    private fun moveTo(next: QueueState) { clearLoop(); clearSponsorState(next.currentEntry?.uid); publish(next); if (next.currentIndex < 0) return; if (next.ended) port.pause() else { port.seekToItem(next.currentIndex, 0); port.play() }; refresh() }
    private fun tune(tuning: PlaybackTuning) { _state.update { it.copy(tuning = tuning) }; port.setTuning(tuning) }
    private fun publish(next: QueueState) { _state.update { it.copy(queue = next) }; prepareFollowing() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlayerController(private val context: Context, private val scope: CoroutineScope) {
    private val gate = EngineGate(); private var controllerFuture: ListenableFuture<MediaController>? = null; private var ticker: Job? = null
    val state: StateFlow<PlaybackSnapshot> = PlaybackEngineRegistry.engine.flatMapLatest { it?.state ?: flowOf(PlaybackSnapshot()) }.stateIn(scope, SharingStarted.Eagerly, PlaybackSnapshot())
    val sleepTimerState: StateFlow<SleepTimerState> = PlaybackEngineRegistry.engine.flatMapLatest { it?.sleepTimerState ?: flowOf(SleepTimerState.Off) }.stateIn(scope, SharingStarted.Eagerly, SleepTimerState.Off)
    val loopRange: StateFlow<LoopRange?> = PlaybackEngineRegistry.engine.flatMapLatest { it?.loopRange ?: flowOf(null) }.stateIn(scope, SharingStarted.Eagerly, null)
    val sponsorSegments: StateFlow<List<SponsorSegment>> = PlaybackEngineRegistry.engine.flatMapLatest { it?.sponsorSegments ?: flowOf(emptyList()) }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val audioSessionId get() = PlaybackEngineRegistry.audioSessionId; val spectrum get() = PlaybackEngineRegistry.spectrum
    init { scope.launch { PlaybackEngineRegistry.engine.collect(gate::attach) } }
    fun connect() {
        if (controllerFuture != null) return
        controllerFuture = MediaController.Builder(context, SessionToken(context, ComponentName(context, PlaybackService::class.java))).buildAsync().also { f -> f.addListener({ runCatching { f.get() } }, ContextCompat.getMainExecutor(context)) }
        ticker = scope.launch { while (isActive) { if (state.value.isPlaying) gate.run { it.refresh() }; delay(250L) } }
    }
    fun release() { ticker?.cancel(); ticker = null; controllerFuture?.let(MediaController::releaseFuture); controllerFuture = null }
    fun play(tracks: List<Track>, index: Int) = gate.run { it.play(tracks, index) }; fun shuffle(tracks: List<Track>) = gate.run { it.shuffle(tracks) }
    fun appendRadio(tracks: List<Track>) = gate.run { it.append(tracks, true) }; fun addToQueue(tracks: List<Track>) = gate.run { it.addToQueue(tracks) }
    fun playNext(tracks: List<Track>) = gate.run { it.playNext(tracks) }; fun moveUpNext(from: Int, to: Int) = gate.run { it.moveUpNext(from, to) }
    fun removeUpNext(index: Int) = gate.run { it.removeUpNext(index) }; fun undoRemoveUpNext() = gate.run { it.undoRemoveUpNext() }
    fun shuffleUpNext() = gate.run { it.shuffleUpNext() }; fun reorderUpNext(orderedTracks: List<Track>) = gate.run { it.reorderUpNext(orderedTracks) }
    fun undoReorderUpNext() = gate.run { it.undoReorderUpNext() }; fun dedupeUpNext() = gate.run { it.dedupeUpNext() }; fun undoDedupeUpNext() = gate.run { it.undoDedupeUpNext() }
    fun togglePlay() = gate.run { it.togglePlay() }; fun retry() = gate.run { it.retry() }; fun next() = gate.run { it.next() }; fun previous() = gate.run { it.previous() }
    fun seekTo(positionMs: Long) = gate.run { it.seekTo(positionMs) }; fun toggleShuffle() = gate.run { it.toggleShuffle() }; fun cycleRepeat() = gate.run { it.cycleRepeat() }
    fun playUpNext(upNextIndex: Int) = gate.run { it.playUpNext(upNextIndex) }; fun setSpeed(speed: Float) = gate.run { it.setSpeed(speed) }; fun setPitch(semitones: Int) = gate.run { it.setPitch(semitones) }
    fun resetTuning() = gate.run { it.resetTuning() }; fun setLoopRange(range: LoopRange?) = gate.run { it.setLoopRange(range) }; fun markLoopA() = gate.run { it.markLoopA() }
    fun markLoopB() = gate.run { it.markLoopB() }; fun clearLoop() = gate.run { it.clearLoop() }; fun startSleepTimer(minutes: Int) = gate.run { it.startSleepTimer(minutes) }
    fun extendSleepTimer(minutes: Int) = gate.run { it.extendSleepTimer(minutes) }; fun sleepAtEndOfTrack() = gate.run { it.sleepAtEndOfTrack() }; fun cancelSleepTimer() = gate.run { it.cancelSleepTimer() }
    fun setSponsorSegments(trackId: String?, segments: List<SponsorSegment>) = gate.run { it.setSponsorSegments(trackId, segments) }
}
