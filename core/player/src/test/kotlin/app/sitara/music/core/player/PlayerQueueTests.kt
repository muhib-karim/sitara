package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import app.cash.turbine.test
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueEngineTest {
    private val five = fiveTracks
    @Test fun `set queue starts at the given index`() { assertEquals("t3", QueueState().setQueue(five, startIndex = 2).current?.id) }
    @Test fun `add appends and addNext inserts after current`() { val q = QueueState().setQueue(five, 1).add(t(9)).addNext(t(8)); assertEquals(listOf("t1", "t2", "t8", "t3", "t4", "t5", "t9"), q.items.map { it.id }); assertEquals("t2", q.current?.id) }
    @Test fun `play next inserts songs after the current one in their order`() { val q = QueueState().setQueue(five, 1).playNext(listOf(t(8), t(9))); assertEquals(listOf("t1", "t2", "t8", "t9", "t3", "t4", "t5"), q.items.map { it.id }); assertEquals("t2", q.current?.id) }
    @Test fun `songs played next while shuffled stay next after unshuffle`() { assertEquals(listOf("t1", "t8", "t9", "t2", "t3", "t4", "t5"), QueueState().setQueue(five, 0).toggleShuffle(Random(3)).playNext(listOf(t(8), t(9))).toggleShuffle().items.map { it.id }) }
    @Test fun `up next positions count from the song after the current one`() { val m = QueueState().setQueue(five, 1).moveUpNext(0, 2); assertEquals(listOf("t1", "t2", "t4", "t5", "t3"), m.items.map { it.id }); assertEquals("t2", m.current?.id); val r = m.removeUpNext(1); assertEquals(listOf("t1", "t2", "t4", "t3"), r.items.map { it.id }); assertEquals("t2", r.current?.id) }
    @Test fun `up next edits outside up next change nothing`() { val q = QueueState().setQueue(five, 1); assertEquals(q, q.moveUpNext(-1, 0)); assertEquals(q, q.moveUpNext(0, 3)); assertEquals(q, q.removeUpNext(-1)); assertEquals(q, q.removeUpNext(3)) }
    @Test fun `the queue is running out on its last two entries unless it repeats`() { assertFalse(QueueState().runningOut); assertFalse(QueueState().setQueue(five, 2).runningOut); assertTrue(QueueState().setQueue(five, 3).runningOut); assertTrue(QueueState().setQueue(five, 4).runningOut); assertFalse(QueueState().setQueue(five, 4).withRepeat(RepeatMode.ALL).runningOut); assertFalse(QueueState().setQueue(five, 4).withRepeat(RepeatMode.ONE).runningOut) }
    @Test fun `move keeps the current track selected`() { val q = QueueState().setQueue(five, 1).move(1, 4); assertEquals(listOf("t1", "t3", "t4", "t5", "t2"), q.items.map { it.id }); assertEquals("t2", q.current?.id); assertEquals("t3", QueueState().setQueue(five, 2).move(0, 4).current?.id) }
    @Test fun `remove before current shifts index and removing current picks the next`() { assertEquals("t3", QueueState().setQueue(five, 2).remove(0).current?.id); assertEquals("t4", QueueState().setQueue(five, 2).remove(2).current?.id); assertEquals("t4", QueueState().setQueue(five, 4).remove(4).current?.id); assertNull(QueueState().setQueue(listOf(t(1)), 0).remove(0).current) }
    @Test fun `shuffle puts current first and unshuffle restores the original order`() { val q = QueueState().setQueue(five, 2).toggleShuffle(Random(7)); assertTrue(q.shuffled); assertEquals("t3", q.items.first().id); assertEquals(0, q.currentIndex); assertEquals(five.toSet(), q.items.toSet()); val r = q.next().toggleShuffle(Random(7)); assertFalse(r.shuffled); assertEquals(five.map { it.id }, r.items.map { it.id }); assertEquals(q.items[1].id, r.current?.id) }
    @Test fun `unshuffle restores the duplicate entry that was playing`() { val a = t(1); val b = t(2); val r = QueueState().setQueue(listOf(a, b, a), 2).toggleShuffle(Random(3)).toggleShuffle(); assertEquals(listOf("t1", "t2", "t1"), r.items.map { it.id }); assertEquals(2, r.currentIndex) }
    @Test fun `tracks added while shuffled survive unshuffle`() { assertEquals(listOf("t1", "t2", "t3", "t4", "t5", "t9"), QueueState().setQueue(five, 0).toggleShuffle(Random(1)).add(t(9)).toggleShuffle().items.map { it.id }) }
    @Test fun `repeat modes drive next and previous`() { val end = QueueState().setQueue(five, 4); assertTrue(end.next().ended); assertEquals("t1", end.withRepeat(RepeatMode.ALL).next().current?.id); assertEquals("t5", end.withRepeat(RepeatMode.ONE).next().current?.id); assertEquals("t5", QueueState().setQueue(five, 0).withRepeat(RepeatMode.ALL).previous().current?.id); assertEquals("t1", QueueState().setQueue(five, 0).previous().current?.id) }
    @Test fun `skipping to next with repeat one still advances when user asks`() { assertEquals("t3", QueueState().setQueue(five, 1).withRepeat(RepeatMode.ONE).skipNext().current?.id) }
    @Test fun `radio songs wait behind the songs you queue`() { val q = QueueState().setQueue(five, 1).add(t(8), true).add(t(9), true).add(t(7)); assertEquals(listOf("t1", "t2", "t3", "t4", "t5", "t7", "t8", "t9"), q.items.map { it.id }); assertEquals(2, q.upNextFromRadio); assertEquals(listOf("t8", "t9"), q.upNext.takeLast(q.upNextFromRadio).map { it.id }) }
    @Test fun `once radio plays, a queued song goes right after it and no radio song counts as up next twice`() { val q = QueueState().setQueue(five.take(2), 1).add(t(8), true).add(t(9), true).skipNext().add(t(7)); assertEquals("t8", q.current?.id); assertEquals(listOf("t7", "t9"), q.upNext.map { it.id }); assertEquals(1, q.upNextFromRadio) }
    @Test fun `shuffling keeps radio songs after yours`() { val q = QueueState().setQueue(five, 0).add(t(8), true).add(t(9), true).toggleShuffle(Random(7)); assertEquals("t1", q.current?.id); assertEquals(setOf("t8", "t9"), q.items.takeLast(2).map { it.id }.toSet()); assertEquals(2, q.upNextFromRadio); assertEquals("unshuffling restores the order", listOf("t1", "t2", "t3", "t4", "t5", "t8", "t9"), q.toggleShuffle().items.map { it.id }) }
    @Test fun `a song queued while shuffled still goes ahead of radio's once shuffle is off`() { val q = QueueState().setQueue(five.take(2), 0).add(t(8), true).toggleShuffle(Random(5)).add(t(7)).toggleShuffle(); assertEquals(listOf("t1", "t2", "t7", "t8"), q.items.map { it.id }); assertEquals(1, q.upNextFromRadio) }
    @Test fun `a removed song comes back where it was, as the same entry`() { val q = QueueState().setQueue(five, 1).add(t(8), true); assertEquals(q, q.removeUpNext(1).reinsertUpNext(1, q.entries[3])); assertEquals(q, q.removeUpNext(q.upNext.lastIndex).reinsertUpNext(q.upNext.lastIndex, q.entries.last())) }
    @Test fun `a song put back after the queue moved on lands as near its place as the queue allows`() { val q = QueueState().setQueue(five, 1); val b = q.removeUpNext(2).skipNext().skipNext().reinsertUpNext(2, q.entries[4]); assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), b.items.map { it.id }); assertEquals("t4", b.current?.id) }
    @Test fun `a removed song comes back into the unshuffled order too`() { val q = QueueState().setQueue(five, 0).toggleShuffle(Random(3)); val b = q.removeUpNext(1).reinsertUpNext(1, q.entries[2]); assertEquals(q.entries, b.entries); assertEquals(five.map { it.id }.toSet(), b.toggleShuffle().items.map { it.id }.toSet()) }
    @Test fun `shuffle remaining keeps history and the current song in place`() { val q = QueueState().setQueue(five, 2).shuffleUpNext(Random(7)); assertEquals(listOf("t1", "t2", "t3"), q.items.take(3).map { it.id }); assertEquals(five.drop(3).map { it.id }.toSet(), q.items.drop(3).map { it.id }.toSet()); assertTrue(q.shuffled); assertEquals("unshuffling restores the order", five.map { it.id }, q.toggleShuffle().items.map { it.id }) }
    @Test fun `shuffle remaining with fewer than two upcoming songs changes nothing`() { val last = QueueState().setQueue(five, 4); assertEquals(last, last.shuffleUpNext(Random(1))); val one = QueueState().setQueue(five, 3); assertEquals(one, one.shuffleUpNext(Random(1))); assertEquals(QueueState(), QueueState().shuffleUpNext(Random(1))) }
    @Test fun `shuffle remaining keeps radio songs after yours`() { val s = QueueState().setQueue(five, 0).add(t(8), true).add(t(9), true).add(t(7)).shuffleUpNext(Random(7)); assertEquals("t1", s.current?.id); assertEquals(setOf("t2", "t3", "t4", "t5", "t7"), s.items.drop(1).take(5).map { it.id }.toSet()); assertEquals(setOf("t8", "t9"), s.items.takeLast(2).map { it.id }.toSet()); assertEquals(2, s.upNextFromRadio) }
    @Test fun `dedupeKeepsCurrent and its first occurrence in Up next`() { val q = QueueState().setQueue(listOf(t(1), t(2), t(2), t(3)), 0); val r = q.dedupeUpNext(); assertEquals(listOf("t1", "t2", "t3"), r.queue.items.map { it.id }); assertEquals(0, r.queue.currentIndex); assertEquals(q.entries[1].uid, r.queue.entries[1].uid); assertEquals(listOf(q.entries[2].uid), r.removed.map { it.uid }); assertEquals(1, r.removedCount) }
    @Test fun `dedupeKeepsFirstOccurrence and removes the later copies`() { val q = QueueState().setQueue(listOf(t(1), t(2), t(3), t(2), t(3), t(1)), 0); val r = q.dedupeUpNext(); assertEquals(listOf("t1", "t2", "t3", "t1"), r.queue.items.map { it.id }); assertEquals(listOf(q.entries[3].uid, q.entries[4].uid), r.removed.map { it.uid }); assertEquals(2, r.removedCount) }
    @Test fun `dedupeIgnoresHistory and leaves a song queued again after it played`() { val r = QueueState().setQueue(listOf(t(2), t(1), t(2), t(3)), 1).dedupeUpNext(); assertTrue(r.removed.isEmpty()); assertEquals(listOf("t2", "t1", "t2", "t3"), r.queue.items.map { it.id }); assertEquals("the current song is not a duplicate of itself", 0, QueueState().setQueue(listOf(t(1), t(2), t(1)), 0).dedupeUpNext().removedCount) }
    @Test fun `dedupe removes duplicates from the remembered order too`() { val r = QueueState().setQueue(listOf(t(1), t(2), t(3), t(2)), 0).toggleShuffle(Random(7)).dedupeUpNext(); assertEquals(1, r.removedCount); val res = r.queue.toggleShuffle(); assertEquals(listOf("t1", "t2", "t3"), res.items.map { it.id }); assertFalse(res.shuffled) }
    @Test fun `dedupe with nothing repeated changes nothing`() { val q = QueueState().setQueue(five, 0); assertEquals(q, q.dedupeUpNext().queue); assertEquals(0, q.dedupeUpNext().removedCount); assertEquals(QueueState(), QueueState().dedupeUpNext().queue) }
}

class SavedQueueTest {
    private val five = fiveTracks
    @Test fun `nothing queued saves nothing`() { assertNull(QueueState().toSaved(positionMs = 0)) }
    @Test fun `a queue keeps its songs, current entry, position and repeat mode`() { assertEquals(SavedQueue(five, 2, 42_000, RepeatMode.ONE), QueueState().setQueue(five, 2).withRepeat(RepeatMode.ONE).toSaved(42_000)) }
    @Test fun `a finished queue restarts its last song from the beginning`() { assertEquals(0, QueueState().setQueue(five, 4).skipNext().toSaved(1_000)!!.positionMs) }
    @Test fun `a restored queue plays the same songs from the same entry`() { val r = SavedQueue(five + t(1), 3, 9_000, RepeatMode.ALL).toQueueState()!!; assertEquals(five + t(1), r.items); assertEquals(3, r.currentIndex); assertEquals(RepeatMode.ALL, r.repeatMode); assertEquals(r.entries.size, r.entries.map { it.uid }.toSet().size); assertEquals(r.entries.size.toLong(), r.nextUid) }
    @Test fun `a shuffled queue still unshuffles to the original order after a restart`() { val s = QueueState().setQueue(five, 1).toggleShuffle(Random(3)); val r = s.toSaved(0)!!.toQueueState()!!; assertTrue(r.shuffled); assertEquals(s.items, r.items); val u = r.toggleShuffle(); assertEquals(five, u.items); assertEquals(t(2), u.current) }
    @Test fun `a saved queue that does not add up restores nothing or drops the broken shuffle`() { assertNull(SavedQueue(emptyList(), 0, 0, RepeatMode.OFF).toQueueState()); assertNull(SavedQueue(five, 5, 0, RepeatMode.OFF).toQueueState()); val b = SavedQueue(five, 0, 0, RepeatMode.OFF, listOf(0, 0, 1, 2, 3)).toQueueState()!!; assertFalse(b.shuffled); assertEquals(five, b.items) }
}

class SmartQueueDjTest {
    private fun track(id: String) = testTrack(id, title = "Track $id", durationMs = 210_000L, artwork = Artwork(listOf(0xFF1A1A2E.toInt())))
    private fun entry(id: String, bpm: Float?) = TrackTempo(track(id), bpm)
    @Test fun `preserves every track exactly once with no drops or duplicates`() {
        val dup = track("dup"); val up = listOf(entry("a", 85f), TrackTempo(dup, 124f), entry("b", null), entry("c", 140f), TrackTempo(dup, 124f), entry("d", 70f), entry("e", null))
        val ord = SmartQueueDj.smoothOrder(entry("cur", 120f), up); assertEquals(up.size, ord.size); assertEquals(up.map { it.track.id }.sorted(), ord.map { it.id }.sorted()); assertEquals(2, ord.count { it.id == "dup" })
    }
    @Test fun `strictly reduces average BPM jump on a scrambled queue`() {
        val cur = entry("cur", 120f)
        val scram = listOf(entry("t75", 75f), entry("t128", 128f), entry("t82", 82f), entry("t122", 122f), entry("t150", 150f), entry("t78", 78f), entry("t125", 125f), entry("t80", 80f), entry("t146", 146f))
        val bpm = scram.associate { it.track.id to it.bpm }; val raw = SmartQueueDj.averageTransitionJumpBpm(listOf(cur) + scram)
        val sm = SmartQueueDj.smoothOrder(cur, scram); val sj = SmartQueueDj.averageTransitionJumpBpm(listOf(cur) + sm.map { TrackTempo(it, bpm[it.id]) })
        assertEquals(scram.size, sm.size); assertTrue("expected smoothed jump ($sj BPM) to be much lower than scrambled ($raw BPM)", sj < raw * 0.4f)
    }
    @Test fun `recognizes harmonic half-time and double-time compatibility`() {
        assertEquals(0f, SmartQueueDj.tempoDistance(70f, 140f), 1e-5f); assertEquals(0f, SmartQueueDj.tempoDistance(140f, 70f), 1e-5f)
        assertEquals(SmartQueueDj.tempoDistance(70f, 142f), SmartQueueDj.tempoDistance(142f, 70f), 1e-5f); assertTrue(SmartQueueDj.tempoDistance(70f, 140f) < SmartQueueDj.tempoDistance(70f, 102f))
        assertEquals("double", SmartQueueDj.smoothOrder(entry("cur", 70f), listOf(entry("mid1", 102f), entry("double", 140f), entry("mid2", 105f))).first().id)
        assertEquals(listOf("exact", "double"), SmartQueueDj.smoothOrder(entry("cur", 70f), listOf(entry("double", 140f), entry("exact", 70f))).map { it.id })
    }
    @Test fun `places unknown-BPM tracks at natural transition bridges without losing any track`() {
        val ids = SmartQueueDj.smoothOrder(entry("cur", 120f), listOf(entry("slow1", 90f), entry("fast1", 122f), entry("bridge", null), entry("slow2", 92f), entry("fast2", 124f))).map { it.id }
        assertEquals(5, ids.size); assertEquals(listOf("fast1", "fast2", "bridge", "slow2", "slow1"), ids)
    }
    @Test fun `handles empty, single, all-unknown, unknown-current, and invalid BPMs gracefully`() {
        val cur = entry("cur", 118f); assertEquals(emptyList<Track>(), SmartQueueDj.smoothOrder(cur, emptyList()))
        assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(emptyList()), 0f); assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(listOf(cur)), 0f)
        assertEquals(listOf("only"), SmartQueueDj.smoothOrder(cur, listOf(entry("only", 95f))).map { it.id })
        val unk = listOf(entry("u1", null), entry("u2", null), entry("u3", null)); assertEquals(listOf("u1", "u2", "u3"), SmartQueueDj.smoothOrder(cur, unk).map { it.id }); assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(unk), 0f)
        assertEquals(listOf("a", "c", "b"), SmartQueueDj.smoothOrder(entry("cur", null), listOf(entry("a", 100f), entry("b", 140f), entry("c", 104f))).map { it.id })
        val inv = listOf(entry("neg", -10f), entry("zero", 0f), entry("nan", Float.NaN), entry("valid1", 120f), entry("valid2", 122f))
        assertEquals(5, SmartQueueDj.smoothOrder(cur, inv).size); assertTrue(SmartQueueDj.averageTransitionJumpBpm(inv).isFinite())
    }
}

class ListeningTrackerTest {
    private val time = TestTimeSource()
    private var wallMs = 1_000_000L
    private val listens = mutableListOf<Listen>()
    private val starts = mutableListOf<Track>()
    private val tracker = ListeningTracker(time, { wallMs }, listens::add, starts::add)
    private fun entry(uid: Long, durationMs: Long = 200_000) = QueueEntry(uid, testTrack("t$uid", "Song $uid", durationMs = durationMs))
    private val song = entry(1)
    @Test fun `a play counts after 30 seconds heard`() { tracker.update(song, true); time += 29.seconds; tracker.checkpoint(); assertEquals(emptyList<Listen>(), listens); time += 1.seconds; tracker.checkpoint(); assertEquals(listOf(Listen(song.track, 1_000_000, 30_000)), listens) }
    @Test fun `a short song counts after half of it`() { val s = entry(2, 40_000); tracker.update(s, true); time += 20.seconds; tracker.checkpoint(); assertEquals(listOf(Listen(s.track, 1_000_000, 20_000)), listens) }
    @Test fun `a song skipped before it counts is not a play`() { tracker.update(song, true); time += 10.seconds; tracker.update(entry(2), true); assertEquals(emptyList<Listen>(), listens) }
    @Test fun `paused time is not listening`() { tracker.update(song, true); time += 20.seconds; tracker.update(song, false); time += 5_000.seconds; tracker.update(song, true); time += 5.seconds; tracker.checkpoint(); assertEquals("25 s heard does not count yet", emptyList<Listen>(), listens); time += 5.seconds; tracker.update(song, false); assertEquals(listOf(Listen(song.track, 1_000_000, 30_000)), listens) }
    @Test fun `a seek adds only what is then played`() { tracker.update(song, true); time += 10.seconds; tracker.update(song, true); time += 20.seconds; tracker.checkpoint(); assertEquals(listOf(Listen(song.track, 1_000_000, 30_000)), listens) }
    @Test fun `the play starts when the song first plays, not when it is queued`() { tracker.update(song, false); wallMs = 2_000_000; tracker.update(song, true); time += 31.seconds; tracker.update(entry(2), true); assertEquals(listOf(Listen(song.track, 2_000_000, 31_000)), listens) }
    @Test fun `later checkpoints report the same play with more time heard`() { tracker.update(song, true); time += 30.seconds; tracker.checkpoint(); time += 15.seconds; tracker.update(null, false); assertEquals(listOf(30_000L, 45_000L), listens.map { it.listenedMs }); assertEquals("one play, reported twice", setOf(1_000_000L), listens.map { it.startedAtMs }.toSet()) }
    @Test fun `a checkpoint with nothing more heard reports nothing new`() { tracker.update(song, true); time += 30.seconds; tracker.update(song, false); tracker.checkpoint(); tracker.update(null, false); assertEquals(listOf(Listen(song.track, 1_000_000, 30_000)), listens) }
    @Test fun `starting the same entry over is a new play`() { tracker.update(song, true); time += 40.seconds; wallMs = 1_040_000; tracker.startOver(song.uid); tracker.update(song, true); time += 30.seconds; tracker.checkpoint(); assertEquals(listOf(Listen(song.track, 1_000_000, 40_000), Listen(song.track, 1_040_000, 30_000)), listens) }
    @Test fun `moving to another entry is not starting over`() { tracker.update(song, true); time += 40.seconds; tracker.startOver(2); time += 10.seconds; tracker.update(song, false); assertEquals("one play, heard for 50 s", listOf(Listen(song.track, 1_000_000, 50_000)), listens) }
    @Test fun `a play is announced when it first plays, not again after a pause`() { tracker.update(song, false); assertEquals("queued is not playing", emptyList<Track>(), starts); tracker.update(song, true); tracker.update(song, false); tracker.update(song, true); assertEquals(listOf(song.track), starts) }
    @Test fun `each new play is announced, including the same entry started over`() { tracker.update(song, true); tracker.startOver(song.uid); tracker.update(song, true); tracker.update(entry(2), true); assertEquals(listOf(song.track, song.track, entry(2).track), starts) }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    @Test fun `counts down and fires once when minutes elapse`() = runTest {
        var fired = 0; val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.state.test { assertEquals(SleepTimerState.Off, awaitItem()); timer.start(1); assertEquals(SleepTimerState.Counting(60_000), awaitItem()); advanceTimeBy(1_000); runCurrent(); assertEquals(SleepTimerState.Counting(59_000), awaitItem()); advanceTimeBy(59_000); runCurrent(); assertEquals(SleepTimerState.Off, expectMostRecentItem()) }
        assertEquals(1, fired)
    }
    @Test fun `cancel stops the countdown`() = runTest { var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.start(5); advanceTimeBy(10_000); t.cancel(); advanceTimeBy(10 * 60_000); assertEquals(SleepTimerState.Off, t.state.value); assertEquals(0, f) }
    @Test fun `a custom number of minutes expires exactly then`() = runTest { var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.start(37); advanceTimeBy(37 * 60_000L - 1); runCurrent(); assertEquals(0, f); advanceTimeBy(1); runCurrent(); assertEquals(1, f) }
    @Test fun `extending while counting moves the expiry by that much`() = runTest {
        var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.start(1); advanceTimeBy(30_000); t.extend(5); assertEquals(SleepTimerState.Counting(330_000), t.state.value)
        t.extend(15); assertEquals(SleepTimerState.Counting(1_230_000), t.state.value); advanceTimeBy(1_230_000 - 1); runCurrent(); assertEquals(0, f); advanceTimeBy(1); runCurrent(); assertEquals(1, f); assertEquals(SleepTimerState.Off, t.state.value)
    }
    @Test fun `extending in the last second still counts on`() = runTest { var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.start(1); advanceTimeBy(59_500); runCurrent(); t.extend(5); advanceTimeBy(1_000); runCurrent(); assertEquals(0, f); assertEquals("the next whole-second tick reads the new deadline", SleepTimerState.Counting(300_000), t.state.value) }
    @Test fun `there is nothing to extend when no countdown runs`() = runTest { val t = SleepTimer(backgroundScope, virtualTime()) {}; t.extend(5); assertEquals(SleepTimerState.Off, t.state.value); t.startEndOfTrack(); t.extend(5); assertEquals(SleepTimerState.EndOfTrack, t.state.value) }
    @Test fun `cancel after an extension never fires`() = runTest { var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.start(1); t.extend(5); t.cancel(); t.extend(5); advanceTimeBy(60 * 60_000L); assertEquals(SleepTimerState.Off, t.state.value); assertEquals(0, f) }
    @Test fun `end of track waits for the track to finish`() = runTest { var f = 0; val t = SleepTimer(backgroundScope, virtualTime()) { f++ }; t.startEndOfTrack(); assertEquals(SleepTimerState.EndOfTrack, t.state.value); assertTrue(t.onTrackEnded()); assertEquals(1, f); assertFalse(t.onTrackEnded()) }
    @Test fun `rejects non-positive durations`() = runTest { val t = SleepTimer(backgroundScope, virtualTime()) {}; runCatching { t.start(0) }.also { assertTrue(it.isFailure) } }
    @Test fun `fade begins at eight seconds and falls monotonically to silence`() = runTest {
        var f = 0; val g = mutableListOf<Float>(); val t = SleepTimer(backgroundScope, virtualTime(), { g += it }) { f++ }; t.start(1)
        advanceTimeBy(50_000); runCurrent(); assertEquals("no fade before the last eight seconds", 1f, g.last(), 0f)
        advanceTimeBy(2_000); runCurrent(); assertEquals(1f, g.last(), 0f); advanceTimeBy(2_000); runCurrent(); assertEquals(0.75f, g.last(), 0.01f)
        advanceTimeBy(2_000); runCurrent(); assertEquals(0.5f, g.last(), 0.01f); advanceTimeBy(2_000); runCurrent(); assertEquals(0.25f, g.last(), 0.01f)
        advanceTimeBy(2_000); runCurrent(); assertEquals(0f, g.last(), 0f); assertEquals(1, f); assertTrue("the fade never rises", g.dropWhile { it == 1f }.zipWithNext().all { (b, a) -> a <= b })
    }
    @Test fun `expiry pauses after reaching silence and a new start unmutes`() = runTest {
        var f = 0; var gp = -1f; val g = mutableListOf<Float>(); val t = SleepTimer(backgroundScope, virtualTime(), { g += it }) { f++; gp = g.last() }
        t.start(1); advanceTimeBy(60_000); runCurrent(); assertEquals(1, f); assertEquals(0f, gp, 0f); assertEquals(SleepTimerState.Off, t.state.value); t.start(5); assertEquals(1f, g.last(), 0f); t.cancel()
    }
    @Test fun `cancelling restores full volume and never pauses`() = runTest {
        var f = 0; val g = mutableListOf<Float>(); val t = SleepTimer(backgroundScope, virtualTime(), { g += it }) { f++ }; t.start(1)
        advanceTimeBy(55_000); runCurrent(); assertTrue("the countdown is fading", g.last() in 0.5f..0.7f); t.cancel(); advanceTimeBy(10 * 60_000L); assertEquals(1f, g.last(), 0f); assertEquals(0, f); assertEquals(SleepTimerState.Off, t.state.value)
    }
    @Test fun `extending restores volume and moves the fade to the new deadline`() = runTest {
        var f = 0; val g = mutableListOf<Float>(); val t = SleepTimer(backgroundScope, virtualTime(), { g += it }) { f++ }; t.start(1)
        advanceTimeBy(55_000); runCurrent(); assertTrue(g.last() < 1f); t.extend(5); assertEquals(1f, g.last(), 0f); assertEquals(SleepTimerState.Counting(305_000), t.state.value)
        advanceTimeBy(305_000 - 9_000); runCurrent(); assertEquals(1f, g.last(), 0f); advanceTimeBy(9_000); runCurrent(); assertEquals(1, f); assertEquals(0f, g.last(), 0f)
    }
    @Test fun `end-of-track sleep never fades`() = runTest { var f = 0; val g = mutableListOf<Float>(); val t = SleepTimer(backgroundScope, virtualTime(), { g += it }) { f++ }; t.startEndOfTrack(); t.onTrackEnded(); assertEquals(1, f); assertEquals(1f, g.last(), 0f); assertTrue("no gain below full volume", g.all { it == 1f }) }
    @Test fun `the public countdown still updates once a second through the fade`() = runTest {
        val t = SleepTimer(backgroundScope, virtualTime()) {}
        t.state.test {
            assertEquals(SleepTimerState.Off, awaitItem()); t.start(1); assertEquals(SleepTimerState.Counting(60_000), awaitItem())
            advanceTimeBy(52_000); runCurrent(); assertEquals("the fade starts at eight seconds", SleepTimerState.Counting(8_000), expectMostRecentItem())
            assertEquals(listOf(7_000L, 6_000L, 5_000L, 4_000L, 3_000L, 2_000L, 1_000L), (1..7).map { advanceTimeBy(1_000); runCurrent(); (awaitItem() as SleepTimerState.Counting).remainingMs })
            advanceTimeBy(1_000); runCurrent(); assertEquals(SleepTimerState.Off, awaitItem())
        }
    }
}

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class NovaPlayerTest {
    private fun track(id: String) = testTrack(id, durationMs = 120_000L)
    @Test fun `vocal cut attenuates center mid signal above 200Hz while keeping bass and mono symmetry`() {
        val sr = 48_000; val frames = sr / 2
        val voice = FloatArray(frames * 2) { idx -> (0.6 * sin(2.0 * PI * 1_000.0 * (idx / 2) / sr)).toFloat() }
        val bass = FloatArray(frames * 2) { idx -> (0.6 * sin(2.0 * PI * 75.0 * (idx / 2) / sr)).toFloat() }
        SpatialSoundstage().apply { processStereo(voice, frames, sr, 0f, 0f, vocalCut = 1f); reset(); processStereo(bass, frames, sr, 0f, 0f, vocalCut = 1f) }
        val rms = { arr: FloatArray -> var s = 0.0; for (f in frames / 2 until frames) { val m = 0.5 * (arr[f * 2] + arr[f * 2 + 1]); s += m * m }; sqrt(s / (frames - frames / 2)) }
        assertTrue("Expected vocal cut to attenuate 1 kHz center tone", rms(voice) < 0.08); assertTrue("Expected vocal cut to preserve 75 Hz bass", rms(bass) > 0.30); assertTrue("Mono invariance kept", abs(voice[frames - 2] - voice[frames - 1]) < 1e-4f)
    }
    @Test fun `bauer crossfeed bleeds stereo cleanly while preserving mono and pureBypass passthrough`() {
        val sr = 48_000; val frames = 2_048
        val leftOnly = FloatArray(frames * 2) { i -> if (i % 2 == 0) (0.5 * sin(2.0 * PI * 250.0 * (i / 2) / sr)).toFloat() else 0f }
        SpatialSoundstage().processStereo(leftOnly, frames, sr, 0f, 0f, crossfeedStrength = 0.6f); assertTrue("Crossfeed should bleed L into R", leftOnly.drop(frames).filterIndexed { i, _ -> i % 2 == 1 }.maxOf(::abs) > 0.05f)
        val mono = FloatArray(frames * 2) { i -> (0.5 * sin(2.0 * PI * 250.0 * (i / 2) / sr)).toFloat() }; SpatialSoundstage().processStereo(mono, frames, sr, 0f, 0f, crossfeedStrength = 0.6f)
        for (f in frames / 2 until frames) assertTrue(abs(mono[f * 2] - mono[f * 2 + 1]) < 1e-4f)
        val proc = SoundAudioProcessor(LoudnessLeveller(), Equaliser(), SpatialSoundstage()).apply { vocalCut = 1f; crossfeedStrength = 0.72f; pureBypass = true }
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT)); val input = ByteBuffer.allocateDirect(256 * 8).order(ByteOrder.nativeOrder())
        val expected = FloatArray(512) { i -> ((i % 19) - 9) * 0.05f }.also { arr -> arr.forEach(input::putFloat); input.flip() }
        proc.queueInput(input); val out = proc.getOutput(); assertArrayEquals(expected, FloatArray(512) { out.getFloat() }, 0f)
    }
    @Test fun `playback engine A-B loop wraps on refresh and resets on track change`() = runTest {
        val port = FakePlayerPort(); val eng = PlaybackEngine(port, backgroundScope, virtualTime()); eng.play(listOf(track("a"), track("b")), 0)
        port.positionMs = 1_000L; eng.markLoopA(); port.positionMs = 3_000L; eng.markLoopB(); assertEquals(LoopRange(1_000L, 3_000L), eng.loopRange.value)
        port.positionMs = 3_100L; eng.refresh(); assertEquals(1_000L, port.positionMs); eng.onItemTransition(eng.state.value.queue.entries[1].uid); assertNull(eng.loopRange.value)
    }
    @Test fun `smart dj harmonicOrder prioritizes compatible camelot keys and signal path exposes badges`() {
        val ordered = SmartQueueDj.harmonicOrder(TrackTempo(track("cur"), 120f), "8A", listOf(TrackTempo(track("clash"), 120f) to "3B", TrackTempo(track("match"), 122f) to "8A", TrackTempo(track("boost"), 124f) to "9A"))
        assertEquals(listOf("match", "boost", "clash"), ordered.map { it.id })
        val path = AudioSignalPathBuilder.build(null, SitaraSettings(vocalCut = 0.8f, crossfeed = CrossfeedMode.STUDIO), camelotKey = "8A", nativeEngine = "JVM Engine")
        val badges = path.nodes.first { it.activeBadges.isNotEmpty() }.activeBadges
        assertTrue("Vocal Sing 80%" in badges && "Crossfeed Studio Monitor" in badges); assertEquals("8A", path.camelotKey); assertEquals("JVM Engine", path.nativeEngine)
    }
}
