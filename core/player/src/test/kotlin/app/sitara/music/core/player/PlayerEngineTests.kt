package app.sitara.music.core.player

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import kotlin.random.Random
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

internal fun testTrack(id: String, title: String = "Song $id", artist: String = "Artist", album: String = "Album", durationMs: Long = 1_000L, artwork: Artwork = Artwork(listOf(0))) =
    Track(id, title, artist, album, durationMs, artwork)

internal fun t(n: Int) = testTrack("t$n")
internal val fiveTracks = (1..5).map(::t)

@OptIn(ExperimentalCoroutinesApi::class)
internal fun TestScope.virtualTime(): TimeSource = object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) { override fun read(): Long = testScheduler.currentTime }

/** In-memory player: holds the playlist the engine hands it and records what was asked of it. */
class FakePlayerPort : PlayerPort {
    var entries: List<QueueEntry> = emptyList()
    var index: Int = -1
    var playing: Boolean = false
    var repeat: RepeatMode = RepeatMode.OFF
    var pauseAtEnd: Boolean = false
    var applied: PlaybackTuning = PlaybackTuning()
    val sleepGains = mutableListOf<Float>()
    var pauseCalls = 0
    var setQueueCalls = 0
    var reorderCalls = 0
    override var positionMs: Long = 0
    override var durationMs: Long = 0
    override val isPlaying: Boolean get() = playing
    override fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean) { setQueueCalls++; this.entries = entries; this.index = index; positionMs = 0; playing = play }
    override fun reorder(entries: List<QueueEntry>, index: Int) { reorderCalls++; this.entries = entries; this.index = index }
    override fun insert(index: Int, entries: List<QueueEntry>) { this.entries = this.entries.take(index) + entries + this.entries.drop(index); if (this.index >= index) this.index += entries.size }
    override fun move(from: Int, to: Int) {
        entries = entries.toMutableList().apply { add(to, removeAt(from)) }
        index = when {
            index == from -> to
            from < index && to >= index -> index - 1
            from > index && to <= index -> index + 1
            else -> index
        }
    }
    override fun remove(index: Int) { entries = entries.toMutableList().apply { removeAt(index) }; if (index < this.index) this.index-- }
    override fun seekToItem(index: Int, positionMs: Long) { this.index = index; this.positionMs = positionMs }
    override fun seekTo(positionMs: Long) { this.positionMs = positionMs }
    override fun play() { playing = true }
    override fun pause() { pauseCalls++; playing = false }
    override fun setRepeatMode(mode: RepeatMode) { repeat = mode }
    override fun setPauseAtEndOfItem(enabled: Boolean) { pauseAtEnd = enabled }
    override fun setTuning(tuning: PlaybackTuning) { applied = tuning }
    override fun setSleepGain(gain: Float) { sleepGains += gain }
}

class EngineGateTest {
    private val port = FakePlayerPort()
    @Test fun `commands before attach are replayed in order`() = runTest { val g = EngineGate(); g.run { it.play(listOf(t(1), t(2), t(3)), 0) }; g.run { it.next() }; val e = PlaybackEngine(port, backgroundScope, TimeSource.Monotonic); g.attach(e); assertEquals("t2", e.state.value.queue.current?.id); assertTrue(port.playing) }
    @Test fun `attaching never reloads the player`() = runTest { val e = PlaybackEngine(port, backgroundScope, TimeSource.Monotonic); e.play(listOf(t(1)), 0); val g = EngineGate(); g.attach(e); g.attach(e); assertEquals(1, port.setQueueCalls) }
    @Test fun `buffered commands run once`() = runTest { val g = EngineGate(); var r = 0; g.run { r++ }; val e = PlaybackEngine(port, backgroundScope, TimeSource.Monotonic); g.attach(e); g.attach(null); g.attach(e); assertEquals(1, r) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackEngineTest {
    private val five = fiveTracks
    private val port = FakePlayerPort()
    private val listens = mutableListOf<Listen>()
    private val listened get() = listens.map { it.track.id }
    private val prepared = mutableListOf<String>()
    private fun TestScope.engine() = PlaybackEngine(port, backgroundScope, virtualTime(), onListen = { listens += it }, prepareAhead = { prepared += it.id })
    private fun PlaybackEngine.failCurrent() { port.playing = false; onPlayerError() }
    private fun List<String>.distinctConsecutive() = filterIndexed { i, id -> i == 0 || this[i - 1] != id }
    @Test fun `a playback error marks the current song as failed and does not skip it`() = runTest { val e = engine(); e.play(five, 0); e.failCurrent(); assertTrue(e.state.value.failed); assertFalse(e.state.value.isPlaying); assertEquals("t1", e.state.value.queue.current?.id); assertEquals(0, port.index) }
    @Test fun `retry clears the failure and plays the same song again from where it stopped`() = runTest { val e = engine(); e.play(five, 0); port.positionMs = 12_000; e.failCurrent(); e.retry(); assertFalse(e.state.value.failed); assertTrue(port.playing); assertEquals(0, port.index); assertEquals(12_000L, port.positionMs) }
    @Test fun `play on a failed song retries it`() = runTest { val e = engine(); e.play(five, 0); e.failCurrent(); e.togglePlay(); assertFalse(e.state.value.failed); assertTrue(port.playing); assertEquals(0, port.index) }
    @Test fun `skipping a failed song plays the next one without the failure`() = runTest { val e = engine(); e.play(five, 0); e.failCurrent(); e.next(); assertFalse(e.state.value.failed); assertEquals("t2", e.state.value.queue.current?.id); assertEquals(1, port.index); assertTrue(port.playing) }
    @Test fun `a failure stays with its song when the player moves on by itself`() = runTest { val e = engine(); e.play(five, 0); e.failCurrent(); e.onItemTransition(port.entries[1].uid); assertFalse(e.state.value.failed) }
    @Test fun `a failed song that plays again is no longer failed`() = runTest { val e = engine(); e.play(five, 0); e.failCurrent(); port.playing = true; e.refresh(); assertFalse(e.state.value.failed) }
    @Test fun `the song after the current one is prepared once playback starts`() = runTest { val e = engine(); e.restore(SavedQueue(five, 0, 0, RepeatMode.OFF)); assertTrue("a paused, restored queue prepares nothing", prepared.isEmpty()); e.togglePlay(); assertEquals(listOf("t2"), prepared) }
    @Test fun `a skip prepares the song after the new one`() = runTest { val e = engine(); e.play(five, 0); e.refresh(); e.next(); e.playUpNext(1); e.onItemTransition(port.entries[4].uid); assertEquals(listOf("t2", "t3", "t5"), prepared) }
    @Test fun `shuffle on and off prepares whatever now follows`() = runTest { val e = engine(); e.play(five, 0); e.refresh(); e.toggleShuffle(Random(7)); val next = e.state.value.queue.entries[1].track.id; e.toggleShuffle(); assertEquals(listOf("t2", next, "t2").distinctConsecutive(), prepared) }
    @Test fun `queue edits prepare the new next song and leave a still-valid one alone`() = runTest { val e = engine(); e.play(five, 0); e.refresh(); e.moveUpNext(2, 3); e.append(listOf(t(6))); e.playNext(listOf(t(9))); e.removeUpNext(0); e.moveUpNext(0, 1); assertEquals(listOf("t2", "t9", "t2", "t3"), prepared) }
    @Test fun `repeat decides what follows the last song`() = runTest { val e = engine(); e.play(five, 4); e.refresh(); assertTrue("the queue ends after the last song", prepared.isEmpty()); e.cycleRepeat(); e.cycleRepeat(); e.cycleRepeat(); e.cycleRepeat(); assertEquals(listOf("t1", "t1"), prepared) }
    @Test fun `nothing is prepared after the song the sleep timer stops on`() = runTest { val e = engine(); e.play(five, 0); e.sleepAtEndOfTrack(); e.refresh(); assertTrue(prepared.isEmpty()); e.cancelSleepTimer(); assertEquals(listOf("t2"), prepared) }
    @Test fun `undo puts the removed song back in the queue and the player, once`() = runTest { val e = engine(); e.play(five, 0); val before = e.state.value.queue.entries; e.removeUpNext(1); assertEquals(listOf("t1", "t2", "t4", "t5"), port.entries.map { it.track.id }); e.undoRemoveUpNext(); assertEquals(before, e.state.value.queue.entries); assertEquals(before, port.entries); e.undoRemoveUpNext(); assertEquals("a second undo changes nothing", before, port.entries) }
    @Test fun `undo after the queue was replaced does nothing`() = runTest { val e = engine(); e.play(five, 0); e.removeUpNext(0); e.play(listOf(t(9)), 0); e.undoRemoveUpNext(); assertEquals(listOf("t9"), port.entries.map { it.track.id }) }
    @Test fun `radio songs go to the end and the player gets yours ahead of them`() = runTest { val e = engine(); e.play(five.take(2), 0); e.append(listOf(t(8), t(9)), fromRadio = true); e.addToQueue(listOf(t(7))); assertEquals(listOf("t1", "t2", "t7", "t8", "t9"), port.entries.map { it.track.id }); assertEquals(e.state.value.queue.entries, port.entries) }
    @Test fun `speed and pitch go to the player and last through a new queue until reset`() = runTest { val e = engine(); e.play(five, 0); e.setSpeed(1.5f); e.setPitch(-2); assertEquals(PlaybackTuning(1.5f, -2), port.applied); e.play(five.take(2), 1); assertEquals(PlaybackTuning(1.5f, -2), e.state.value.tuning); e.setSpeed(9f); assertEquals("clamped to double speed", 2f, port.applied.speed, 0f); e.resetTuning(); assertEquals(PlaybackTuning(), port.applied); assertEquals(PlaybackTuning(), e.state.value.tuning) }
    @Test fun `the whole queue is handed to the player`() = runTest { engine().play(five, 1); assertEquals(five.map { it.id }, port.entries.map { it.track.id }); assertEquals(1, port.index); assertTrue(port.playing) }
    @Test fun `shuffle plays every track once in random order and unshuffle restores the list`() = runTest { val e = engine(); e.shuffle(five, Random(7)); assertTrue(e.state.value.queue.shuffled); assertEquals(five.map { it.id }.sorted(), port.entries.map { it.track.id }.sorted()); assertEquals(e.state.value.queue.current, port.entries[port.index].track); assertTrue(port.playing); e.toggleShuffle(); assertEquals(five, e.state.value.queue.items) }
    @Test fun `shuffling nothing leaves the queue alone`() = runTest { val e = engine(); e.play(five, 0); e.shuffle(emptyList()); assertEquals(five, e.state.value.queue.items) }
    @Test fun `append adds entries after the last one without reloading the playing item`() = runTest { val e = engine(); e.play(five.take(2), 1); e.append(listOf(t(6), t(7))); assertEquals(listOf("t1", "t2", "t6", "t7"), e.state.value.queue.items.map { it.id }); assertEquals(listOf("t1", "t2", "t6", "t7"), port.entries.map { it.track.id }); assertEquals(e.state.value.queue.entries.map { it.uid }, port.entries.map { it.uid }); assertEquals(1, port.setQueueCalls); assertEquals("t2", e.state.value.queue.current?.id) }
    @Test fun `append needs a queue to extend`() = runTest { val e = engine(); e.append(listOf(t(6))); assertEquals(emptyList<Track>(), e.state.value.queue.items); assertEquals(emptyList<QueueEntry>(), port.entries) }
    @Test fun `play next and add to queue insert into the player without reloading`() = runTest { val e = engine(); e.play(five.take(3), 0); e.playNext(listOf(t(8), t(9))); e.addToQueue(listOf(t(7))); val ids = listOf("t1", "t8", "t9", "t2", "t3", "t7"); assertEquals(ids, e.state.value.queue.items.map { it.id }); assertEquals(ids, port.entries.map { it.track.id }); assertEquals(e.state.value.queue.entries.map { it.uid }, port.entries.map { it.uid }); assertEquals(1, port.setQueueCalls) }
    @Test fun `add to queue starts playback when nothing is queued`() = runTest { val e = engine(); e.addToQueue(listOf(t(7))); assertEquals("t7", e.state.value.queue.current?.id); assertTrue(port.playing) }
    @Test fun `play next starts playback from the first song when nothing is queued`() = runTest { val e = engine(); e.playNext(listOf(t(8), t(9))); assertEquals(listOf("t8", "t9"), port.entries.map { it.track.id }); assertEquals("t8", e.state.value.queue.current?.id) }
    @Test fun `moving and removing up next are mirrored into the player`() = runTest { val e = engine(); e.play(five, 0); e.moveUpNext(0, 2); e.removeUpNext(0); val ids = listOf("t1", "t4", "t2", "t5"); assertEquals(ids, e.state.value.queue.items.map { it.id }); assertEquals(ids, port.entries.map { it.track.id }); assertEquals(0, port.index); assertEquals(1, port.setQueueCalls) }
    @Test fun `a song becomes a play once it has been heard long enough`() = runTest { val e = engine(); e.play(five, 0); port.playing = false; e.refresh(); advanceTimeBy(10_000); e.checkpointListening(); assertEquals("a queued song that never plays is not a play", emptyList<String>(), listened); port.playing = true; e.refresh(); advanceTimeBy(600); e.onItemTransition(port.entries[1].uid); advanceTimeBy(100); e.onItemTransition(port.entries[2].uid); assertEquals("t2 was skipped after 0.1 s", listOf("t1"), listened) }
    @Test fun `a repeat of the same entry counts as another play`() = runTest { val e = engine(); e.play(five, 0); e.refresh(); advanceTimeBy(600); e.onItemTransition(port.entries[0].uid); advanceTimeBy(600); e.checkpointListening(); assertEquals(listOf("t1", "t1"), listened) }
    @Test fun `playing a finished queue again counts as another play`() = runTest { val e = engine(); e.play(listOf(t(1)), 0); e.refresh(); advanceTimeBy(600); port.playing = false; e.onPlaybackStateChanged(true); e.togglePlay(); advanceTimeBy(600); e.checkpointListening(); assertEquals(listOf("t1", "t1"), listened) }
    @Test fun `sleep timer pauses the player with no UI attached`() = runTest { val e = engine(); e.play(five, 0); e.startSleepTimer(1); advanceTimeBy(60_001); runCurrent(); assertFalse(port.playing); assertEquals(SleepTimerState.Off, e.sleepTimerState.value) }
    @Test fun `the sleep timer fades the player before pausing and unmutes after`() = runTest { val e = engine(); e.play(five, 0); e.startSleepTimer(1); advanceTimeBy(52_000); runCurrent(); assertEquals("full volume until the last eight seconds", 1f, port.sleepGains.last(), 0f); advanceTimeBy(4_000); runCurrent(); assertEquals("halfway through the fade", 0.5f, port.sleepGains.last(), 0.01f); advanceTimeBy(4_000); runCurrent(); assertFalse(port.playing); assertEquals(1, port.pauseCalls); assertEquals(0f, port.sleepGains[port.sleepGains.lastIndex - 1]); assertEquals("the next play is audible", 1f, port.sleepGains.last(), 0f) }
    @Test fun `cancelling a sleep fade restores full volume without pausing`() = runTest { val e = engine(); e.play(five, 0); e.startSleepTimer(1); advanceTimeBy(55_000); runCurrent(); assertTrue(port.sleepGains.last() < 1f); e.cancelSleepTimer(); advanceTimeBy(10_000); runCurrent(); assertTrue(port.playing); assertEquals(0, port.pauseCalls); assertEquals(1f, port.sleepGains.last(), 0f) }
    @Test fun `an extended sleep timer pauses later`() = runTest { val e = engine(); e.play(five, 0); e.startSleepTimer(1); e.extendSleepTimer(5); advanceTimeBy(60_001); runCurrent(); assertTrue(port.playing); advanceTimeBy(5 * 60_000L); runCurrent(); assertFalse(port.playing) }
    @Test fun `end-of-track sleep asks the player to pause at the item end`() = runTest { val e = engine(); e.play(five, 0); e.sleepAtEndOfTrack(); assertTrue(port.pauseAtEnd); e.onPausedAtEndOfItem(); assertEquals(SleepTimerState.Off, e.sleepTimerState.value); assertFalse(port.pauseAtEnd) }
    @Test fun `player-driven transitions update the queue`() = runTest { val e = engine(); e.play(five, 0); e.onItemTransition(port.entries[2].uid); assertEquals("t3", e.state.value.queue.current?.id) }
    @Test fun `rapid selections leave the player on the latest entry`() = runTest { val e = engine(); e.play(five, 0); e.playUpNext(2); e.next(); assertEquals("t5", e.state.value.queue.current?.id); assertEquals(e.state.value.queue.currentIndex, port.index); assertEquals(1, port.setQueueCalls) }
    @Test fun `play after the queue ended restarts the current item`() = runTest { val e = engine(); e.play(listOf(t(1)), 0); port.positionMs = 1_000; port.playing = false; e.onPlaybackStateChanged(true); assertTrue(e.state.value.queue.ended); e.togglePlay(); assertEquals(0, port.index); assertEquals(0L, port.positionMs); assertTrue(port.playing); assertFalse(e.state.value.queue.ended) }
    @Test fun `play after seeking from completion keeps the selected position`() = runTest { val e = engine(); e.play(listOf(t(1)), 0); port.positionMs = 1_000; port.playing = false; e.onPlaybackStateChanged(true); e.seekTo(400); assertFalse(e.state.value.queue.ended); e.togglePlay(); assertEquals(400L, port.positionMs); assertTrue(e.state.value.isPlaying) }
    @Test fun `toggle pauses playback that resumed after seeking from completion`() = runTest { val e = engine(); e.play(listOf(t(1)), 0); port.playing = false; e.onPlaybackStateChanged(true); e.seekTo(400); port.playing = true; e.togglePlay(); assertEquals(400L, e.state.value.positionMs); assertFalse(e.state.value.isPlaying); assertFalse(e.state.value.queue.ended) }
    @Test fun `previous after completion clears the restart flag`() = runTest { val e = engine(); e.play(listOf(t(1).copy(durationMs = 10_000)), 0); port.positionMs = 10_000; port.playing = false; e.onPlaybackStateChanged(true); e.previous(); assertEquals(0L, e.state.value.positionMs); assertFalse(e.state.value.queue.ended); port.positionMs = 500; port.playing = true; e.togglePlay(); assertEquals(500L, e.state.value.positionMs); assertFalse(e.state.value.isPlaying) }
    @Test fun `system seek leaving ended state clears completion without an item transition`() = runTest { val e = engine(); e.play(listOf(t(1)), 0); val entry = e.state.value.queue.currentEntry; port.playing = false; e.onPlaybackStateChanged(true); port.seekTo(400); e.onPlaybackStateChanged(false); assertFalse(e.state.value.queue.ended); e.togglePlay(); assertEquals(entry, e.state.value.queue.currentEntry); assertEquals(400L, e.state.value.positionMs); assertTrue(e.state.value.isPlaying) }
    @Test fun `toggle play on an empty queue is a no-op`() = runTest { engine().togglePlay(); assertFalse(port.playing); assertEquals(0, port.setQueueCalls) }
    @Test fun `shuffle reorders around the playing entry without reloading it`() = runTest { val e = engine(); e.play(five, 2); e.toggleShuffle(Random(1)); assertEquals("t3", port.entries[port.index].track.id); assertEquals(1, port.reorderCalls); assertEquals(1, port.setQueueCalls) }
    @Test fun `repeat mode is mirrored to the player`() = runTest { val e = engine(); e.play(five, 0); e.cycleRepeat(); assertEquals(RepeatMode.ALL, port.repeat) }
    @Test fun `previous restarts the track after three seconds`() = runTest { val e = engine(); e.play(five, 2); port.positionMs = 5_000; e.previous(); assertEquals(2, port.index); assertEquals(0L, port.positionMs) }
    @Test fun `a saved queue comes back paused at its song and position`() = runTest { val e = engine(); e.restore(SavedQueue(five, 3, 61_000, RepeatMode.ALL)); assertEquals(t(4), e.state.value.queue.current); assertEquals(five.map { it.id }, port.entries.map { it.track.id }); assertEquals(3, port.index); assertEquals(61_000, port.positionMs); assertEquals(RepeatMode.ALL, port.repeat); assertFalse(port.playing); advanceTimeBy(10_000); e.checkpointListening(); assertTrue("a restored song has not started playing", listens.isEmpty()) }
    @Test fun `a saved queue never replaces music the listener already started`() = runTest { val e = engine(); e.play(five.take(2), 0); e.restore(SavedQueue(five, 3, 61_000, RepeatMode.OFF)); assertEquals(listOf("t1", "t2"), port.entries.map { it.track.id }); assertTrue(port.playing) }
    @Test fun `the queue to save reads the position from the player`() = runTest { val e = engine(); assertEquals(null, e.savedQueue()); e.play(five, 1); port.positionMs = 12_345; assertEquals(SavedQueue(five, 1, 12_345, RepeatMode.OFF), e.savedQueue()) }
    @Test fun `the queue is saved after a change settles, when playback pauses and while playing`() = runTest {
        val e = engine(); val saves = mutableListOf<SavedQueue>(); backgroundScope.launch { keepSaving(e) { saves += it } }
        runCurrent(); assertTrue("an empty queue is never saved over the last one", saves.isEmpty())
        e.play(five, 0); e.refresh(); advanceTimeBy(QUEUE_SAVE_DEBOUNCE_MS + 1); assertEquals(1, saves.size)
        port.positionMs = 30_000; advanceTimeBy(QUEUE_SAVE_INTERVAL_MS); assertEquals(30_000, saves.last().positionMs)
        port.positionMs = 31_000; e.togglePlay(); runCurrent(); assertEquals(31_000, saves.last().positionMs)
        val afterPause = saves.size; advanceTimeBy(QUEUE_SAVE_INTERVAL_MS * 3); assertEquals("nothing changes while paused", afterPause, saves.size)
    }
    @Test fun `the play being heard is kept with each save, so a killed process loses little of it`() = runTest { val e = engine(); backgroundScope.launch { keepSaving(e) {} }; e.play(listOf(t(1).copy(durationMs = 300_000)), 0); e.refresh(); advanceTimeBy(QUEUE_SAVE_INTERVAL_MS * 3 + 1); assertEquals(listOf(30_000L, 45_000L), listens.map { it.listenedMs }) }
    @Test fun `shuffle remaining only reorders the songs still to come`() = runTest { val e = engine(); e.play(five, 1); port.positionMs = 9_000; val before = port.setQueueCalls; e.shuffleUpNext(Random(7)); assertTrue(e.state.value.queue.shuffled); assertEquals(listOf("t1", "t2"), port.entries.take(2).map { it.track.id }); assertEquals(setOf("t3", "t4", "t5"), port.entries.drop(2).map { it.track.id }.toSet()); assertEquals("the playing entry does not reload", before, port.setQueueCalls); assertEquals(1, port.reorderCalls); assertEquals(9_000L, port.positionMs); assertEquals(e.state.value.queue.entries, port.entries) }
    @Test fun `dedupe takes repeated songs out of the player and keeps the position`() = runTest { val e = engine(); e.play(five + t(2) + t(4), 0); port.positionMs = 12_345; e.refresh(); assertEquals(2, e.dedupeUpNext()); assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), port.entries.map { it.track.id }); assertEquals(e.state.value.queue.entries, port.entries); assertEquals(0, port.index); assertEquals(12_345L, port.positionMs); assertTrue(port.playing); assertEquals(0, e.dedupeUpNext()) }
    @Test fun `undo after dedupe restores the exact order and position`() = runTest { val e = engine(); e.play(five + t(3) + t(2), 0); port.positionMs = 42_000; e.refresh(); e.dedupeUpNext(); assertTrue(e.undoDedupeUpNext()); assertEquals(listOf("t1", "t2", "t3", "t4", "t5", "t3", "t2"), port.entries.map { it.track.id }); assertEquals(e.state.value.queue.entries, port.entries); assertEquals(42_000L, port.positionMs); assertEquals(0, port.index); assertTrue(port.playing); assertFalse("a second undo changes nothing", e.undoDedupeUpNext()) }
    @Test fun `undo after dedupe does nothing once the queue changed`() = runTest { val e = engine(); e.play(five + t(2), 0); e.dedupeUpNext(); e.removeUpNext(0); assertFalse(e.undoDedupeUpNext()); assertEquals(listOf("t1", "t3", "t4", "t5"), e.state.value.queue.items.map { it.id }); assertEquals(e.state.value.queue.entries, port.entries) }
    @Test fun `sponsor segments skip once per queue entry uid and allow manual seek back without trap loop`() = runTest {
        val e = engine(); val songs = listOf(t(1).copy(durationMs = 120_000), t(2).copy(durationMs = 120_000), t(1).copy(durationMs = 120_000)); e.play(songs, 0)
        val segs = listOf(SponsorSegment(10_000L, 25_000L, SponsorCategory.SPONSOR), SponsorSegment(25_000L, 32_000L, SponsorCategory.SELF_PROMO))
        e.setSponsorSegments("other-track", segs); assertEquals(emptyList<SponsorSegment>(), e.sponsorSegments.value); e.setSponsorSegments("t1", segs); assertEquals(segs, e.sponsorSegments.value)
        port.positionMs = 12_000L; e.refresh(); assertEquals(32_000L, port.positionMs); port.positionMs = 15_000L; e.refresh(); assertEquals(15_000L, port.positionMs)
        e.onItemTransition(port.entries[1].uid); assertEquals(emptyList<SponsorSegment>(), e.sponsorSegments.value)
        e.onItemTransition(port.entries[2].uid); e.setSponsorSegments("t1", listOf(SponsorSegment(10_000L, 20_000L, SponsorCategory.INTRO)))
        assertEquals(20_000L, e.checkSponsorSkip(11_000L)); assertEquals(null, e.checkSponsorSkip(11_000L))
    }
}
