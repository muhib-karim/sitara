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

@OptIn(ExperimentalCoroutinesApi::class)
class PlaybackEngineTest {
    private fun t(n: Int) = Track("t$n", "Song $n", "Artist", "Album", 1000, Artwork(listOf(0)))
    private val five = (1..5).map(::t)
    private val port = FakePlayerPort()
    private val listens = mutableListOf<Listen>()
    private val listened get() = listens.map { it.track.id }
    private val prepared = mutableListOf<String>()

    private fun TestScope.engine() = PlaybackEngine(
        port = port,
        scope = backgroundScope,
        timeSource = object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
            override fun read(): Long = testScheduler.currentTime
        },
        onListen = { listens += it },
        prepareAhead = { prepared += it.id },
    )

    /** The player stopped on an error, as ExoPlayer does when a stream cannot be loaded. */
    private fun PlaybackEngine.failCurrent() {
        port.playing = false
        onPlayerError()
    }

    @Test
    fun `a playback error marks the current song as failed and does not skip it`() = runTest {
        val engine = engine()
        engine.play(five, 0)

        engine.failCurrent()

        assertTrue(engine.state.value.failed)
        assertFalse(engine.state.value.isPlaying)
        assertEquals("t1", engine.state.value.queue.current?.id)
        assertEquals(0, port.index)
    }

    @Test
    fun `retry clears the failure and plays the same song again from where it stopped`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        port.positionMs = 12_000
        engine.failCurrent()

        engine.retry()

        assertFalse(engine.state.value.failed)
        assertTrue(port.playing)
        assertEquals(0, port.index)
        assertEquals(12_000L, port.positionMs)
    }

    @Test
    fun `play on a failed song retries it`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.failCurrent()

        engine.togglePlay()

        assertFalse(engine.state.value.failed)
        assertTrue(port.playing)
        assertEquals(0, port.index)
    }

    @Test
    fun `skipping a failed song plays the next one without the failure`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.failCurrent()

        engine.next()

        assertFalse(engine.state.value.failed)
        assertEquals("t2", engine.state.value.queue.current?.id)
        assertEquals(1, port.index)
        assertTrue(port.playing)
    }

    @Test
    fun `a failure stays with its song when the player moves on by itself`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.failCurrent()

        engine.onItemTransition(port.entries[1].uid)

        assertFalse(engine.state.value.failed)
    }

    @Test
    fun `a failed song that plays again is no longer failed`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.failCurrent()

        port.playing = true // the player recovered, for example after a system control re-prepared it
        engine.refresh()

        assertFalse(engine.state.value.failed)
    }

    @Test
    fun `the song after the current one is prepared once playback starts`() = runTest {
        val engine = engine()
        engine.restore(SavedQueue(five, 0, 0, RepeatMode.OFF))
        assertTrue("a paused, restored queue prepares nothing", prepared.isEmpty())

        engine.togglePlay()
        assertEquals(listOf("t2"), prepared)
    }

    @Test
    fun `a skip prepares the song after the new one`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.refresh()
        engine.next()
        engine.playUpNext(1)
        engine.onItemTransition(port.entries[4].uid)
        assertEquals(listOf("t2", "t3", "t5"), prepared)
    }

    @Test
    fun `shuffle on and off prepares whatever now follows`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.refresh()
        engine.toggleShuffle(Random(7))
        val shuffledNext = engine.state.value.queue.entries[1].track.id
        engine.toggleShuffle()
        assertEquals(listOf("t2", shuffledNext, "t2").distinctConsecutive(), prepared)
    }

    @Test
    fun `queue edits prepare the new next song and leave a still-valid one alone`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.refresh()
        engine.moveUpNext(2, 3)
        engine.append(listOf(t(6)))
        engine.playNext(listOf(t(9)))
        engine.removeUpNext(0)
        engine.moveUpNext(0, 1)
        assertEquals(listOf("t2", "t9", "t2", "t3"), prepared)
    }

    @Test
    fun `repeat decides what follows the last song`() = runTest {
        val engine = engine()
        engine.play(five, 4)
        engine.refresh()
        assertTrue("the queue ends after the last song", prepared.isEmpty())

        engine.cycleRepeat() // all: wraps to the first song
        engine.cycleRepeat() // one: the playing song is already loaded
        engine.cycleRepeat() // off
        engine.cycleRepeat() // all again
        assertEquals(listOf("t1", "t1"), prepared)
    }

    @Test
    fun `nothing is prepared after the song the sleep timer stops on`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.sleepAtEndOfTrack()
        engine.refresh()
        assertTrue(prepared.isEmpty())

        engine.cancelSleepTimer()
        assertEquals(listOf("t2"), prepared)
    }

    @Test
    fun `undo puts the removed song back in the queue and the player, once`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        val before = engine.state.value.queue.entries
        engine.removeUpNext(1)
        assertEquals(listOf("t1", "t2", "t4", "t5"), port.entries.map { it.track.id })
        engine.undoRemoveUpNext()
        assertEquals(before, engine.state.value.queue.entries)
        assertEquals(before, port.entries)
        engine.undoRemoveUpNext()
        assertEquals("a second undo changes nothing", before, port.entries)
    }

    @Test
    fun `undo after the queue was replaced does nothing`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.removeUpNext(0)
        engine.play(listOf(t(9)), 0)
        engine.undoRemoveUpNext()
        assertEquals(listOf("t9"), port.entries.map { it.track.id })
    }

    @Test
    fun `radio songs go to the end and the player gets yours ahead of them`() = runTest {
        val engine = engine()
        engine.play(five.take(2), 0)
        engine.append(listOf(t(8), t(9)), fromRadio = true)
        engine.addToQueue(listOf(t(7)))
        assertEquals(listOf("t1", "t2", "t7", "t8", "t9"), port.entries.map { it.track.id })
        assertEquals(engine.state.value.queue.entries, port.entries)
    }

    private fun List<String>.distinctConsecutive() = filterIndexed { i, id -> i == 0 || this[i - 1] != id }

    @Test
    fun `speed and pitch go to the player and last through a new queue until reset`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.setSpeed(1.5f)
        engine.setPitch(-2)
        assertEquals(PlaybackTuning(speed = 1.5f, semitones = -2), port.applied)

        engine.play(five.take(2), 1)
        assertEquals(PlaybackTuning(speed = 1.5f, semitones = -2), engine.state.value.tuning)

        engine.setSpeed(9f)
        assertEquals("clamped to double speed", 2f, port.applied.speed, 0f)
        engine.resetTuning()
        assertEquals(PlaybackTuning(), port.applied)
        assertEquals(PlaybackTuning(), engine.state.value.tuning)
    }

    @Test
    fun `the whole queue is handed to the player`() = runTest {
        engine().play(five, 1)
        assertEquals(five.map { it.id }, port.entries.map { it.track.id })
        assertEquals(1, port.index)
        assertTrue(port.playing)
    }

    @Test
    fun `shuffle plays every track once in random order and unshuffle restores the list`() = runTest {
        val engine = engine()
        engine.shuffle(five, Random(7))

        assertTrue(engine.state.value.queue.shuffled)
        assertEquals(five.map { it.id }.sorted(), port.entries.map { it.track.id }.sorted())
        assertEquals(engine.state.value.queue.current, port.entries[port.index].track)
        assertTrue(port.playing)

        engine.toggleShuffle()
        assertEquals(five, engine.state.value.queue.items)
    }

    @Test
    fun `shuffling nothing leaves the queue alone`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.shuffle(emptyList())
        assertEquals(five, engine.state.value.queue.items)
    }

    @Test
    fun `append adds entries after the last one without reloading the playing item`() = runTest {
        val engine = engine()
        engine.play(five.take(2), 1)
        engine.append(listOf(t(6), t(7)))

        assertEquals(listOf("t1", "t2", "t6", "t7"), engine.state.value.queue.items.map { it.id })
        assertEquals(listOf("t1", "t2", "t6", "t7"), port.entries.map { it.track.id })
        assertEquals(engine.state.value.queue.entries.map { it.uid }, port.entries.map { it.uid })
        assertEquals(1, port.setQueueCalls)
        assertEquals("t2", engine.state.value.queue.current?.id)
    }

    @Test
    fun `append needs a queue to extend`() = runTest {
        val engine = engine()
        engine.append(listOf(t(6)))
        assertEquals(emptyList<Track>(), engine.state.value.queue.items)
        assertEquals(emptyList<QueueEntry>(), port.entries)
    }

    @Test
    fun `play next and add to queue insert into the player without reloading`() = runTest {
        val engine = engine()
        engine.play(five.take(3), 0)
        engine.playNext(listOf(t(8), t(9)))
        engine.addToQueue(listOf(t(7)))

        val ids = listOf("t1", "t8", "t9", "t2", "t3", "t7")
        assertEquals(ids, engine.state.value.queue.items.map { it.id })
        assertEquals(ids, port.entries.map { it.track.id })
        assertEquals(engine.state.value.queue.entries.map { it.uid }, port.entries.map { it.uid })
        assertEquals(1, port.setQueueCalls)
    }

    @Test
    fun `add to queue starts playback when nothing is queued`() = runTest {
        val engine = engine()
        engine.addToQueue(listOf(t(7)))
        assertEquals("t7", engine.state.value.queue.current?.id)
        assertTrue(port.playing)
    }

    @Test
    fun `play next starts playback from the first song when nothing is queued`() = runTest {
        val engine = engine()
        engine.playNext(listOf(t(8), t(9)))
        assertEquals(listOf("t8", "t9"), port.entries.map { it.track.id })
        assertEquals("t8", engine.state.value.queue.current?.id)
    }

    @Test
    fun `moving and removing up next are mirrored into the player`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.moveUpNext(0, 2)
        engine.removeUpNext(0)

        val ids = listOf("t1", "t4", "t2", "t5")
        assertEquals(ids, engine.state.value.queue.items.map { it.id })
        assertEquals(ids, port.entries.map { it.track.id })
        assertEquals(0, port.index)
        assertEquals(1, port.setQueueCalls)
    }

    @Test
    fun `a song becomes a play once it has been heard long enough`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        port.playing = false
        engine.refresh()
        advanceTimeBy(10_000)
        engine.checkpointListening()
        assertEquals("a queued song that never plays is not a play", emptyList<String>(), listened)

        port.playing = true
        engine.refresh()
        // Each song is 1 s long, so half of it counts.
        advanceTimeBy(600)
        engine.onItemTransition(port.entries[1].uid)
        advanceTimeBy(100)
        engine.onItemTransition(port.entries[2].uid)
        assertEquals("t2 was skipped after 0.1 s", listOf("t1"), listened)
    }

    @Test
    fun `a repeat of the same entry counts as another play`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.refresh()
        advanceTimeBy(600)
        engine.onItemTransition(port.entries[0].uid)
        advanceTimeBy(600)
        engine.checkpointListening()
        assertEquals(listOf("t1", "t1"), listened)
    }

    @Test
    fun `playing a finished queue again counts as another play`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1)), 0)
        engine.refresh()
        advanceTimeBy(600)
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)

        engine.togglePlay()
        advanceTimeBy(600)
        engine.checkpointListening()
        assertEquals(listOf("t1", "t1"), listened)
    }

    @Test
    fun `sleep timer pauses the player with no UI attached`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.startSleepTimer(minutes = 1)
        advanceTimeBy(60_001)
        runCurrent()
        assertFalse(port.playing)
        assertEquals(SleepTimerState.Off, engine.sleepTimerState.value)
    }

    @Test
    fun `the sleep timer fades the player before pausing and unmutes after`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.startSleepTimer(minutes = 1)

        advanceTimeBy(52_000)
        runCurrent()
        assertEquals("full volume until the last eight seconds", 1f, port.sleepGains.last(), 0f)
        advanceTimeBy(4_000)
        runCurrent()
        assertEquals("halfway through the fade", 0.5f, port.sleepGains.last(), 0.01f)
        advanceTimeBy(4_000)
        runCurrent()

        assertFalse(port.playing)
        assertEquals(1, port.pauseCalls)
        assertEquals(0f, port.sleepGains[port.sleepGains.lastIndex - 1])
        assertEquals("the next play is audible", 1f, port.sleepGains.last(), 0f)
    }

    @Test
    fun `cancelling a sleep fade restores full volume without pausing`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.startSleepTimer(minutes = 1)
        advanceTimeBy(55_000)
        runCurrent()
        assertTrue(port.sleepGains.last() < 1f)

        engine.cancelSleepTimer()
        advanceTimeBy(10_000)
        runCurrent()

        assertTrue(port.playing)
        assertEquals(0, port.pauseCalls)
        assertEquals(1f, port.sleepGains.last(), 0f)
    }

    @Test
    fun `an extended sleep timer pauses later`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.startSleepTimer(minutes = 1)
        engine.extendSleepTimer(minutes = 5)
        advanceTimeBy(60_001)
        runCurrent()
        assertTrue(port.playing)
        advanceTimeBy(5 * 60_000L)
        runCurrent()
        assertFalse(port.playing)
    }

    @Test
    fun `end-of-track sleep asks the player to pause at the item end`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.sleepAtEndOfTrack()
        assertTrue(port.pauseAtEnd)
        engine.onPausedAtEndOfItem()
        assertEquals(SleepTimerState.Off, engine.sleepTimerState.value)
        assertFalse(port.pauseAtEnd)
    }

    @Test
    fun `player-driven transitions update the queue`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.onItemTransition(port.entries[2].uid)
        assertEquals("t3", engine.state.value.queue.current?.id)
    }

    @Test
    fun `rapid selections leave the player on the latest entry`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.playUpNext(2)
        engine.next()
        assertEquals("t5", engine.state.value.queue.current?.id)
        assertEquals(engine.state.value.queue.currentIndex, port.index)
        assertEquals(1, port.setQueueCalls)
    }

    @Test
    fun `play after the queue ended restarts the current item`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1)), 0)
        port.positionMs = 1_000
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)
        assertTrue(engine.state.value.queue.ended)

        engine.togglePlay()
        assertEquals(0, port.index)
        assertEquals(0L, port.positionMs)
        assertTrue(port.playing)
        assertFalse(engine.state.value.queue.ended)
    }

    @Test
    fun `play after seeking from completion keeps the selected position`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1)), 0)
        port.positionMs = 1_000
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)

        engine.seekTo(400)
        assertFalse(engine.state.value.queue.ended)
        engine.togglePlay()

        assertEquals(400L, port.positionMs)
        assertTrue(engine.state.value.isPlaying)
    }

    @Test
    fun `toggle pauses playback that resumed after seeking from completion`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1)), 0)
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)

        engine.seekTo(400)
        port.playing = true
        engine.togglePlay()

        assertEquals(400L, engine.state.value.positionMs)
        assertFalse(engine.state.value.isPlaying)
        assertFalse(engine.state.value.queue.ended)
    }

    @Test
    fun `previous after completion clears the restart flag`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1).copy(durationMs = 10_000)), 0)
        port.positionMs = 10_000
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)

        engine.previous()
        assertEquals(0L, engine.state.value.positionMs)
        assertFalse(engine.state.value.queue.ended)
        port.positionMs = 500
        port.playing = true
        engine.togglePlay()

        assertEquals(500L, engine.state.value.positionMs)
        assertFalse(engine.state.value.isPlaying)
    }

    @Test
    fun `system seek leaving ended state clears completion without an item transition`() = runTest {
        val engine = engine()
        engine.play(listOf(t(1)), 0)
        val entry = engine.state.value.queue.currentEntry
        port.playing = false
        engine.onPlaybackStateChanged(ended = true)

        port.seekTo(400)
        engine.onPlaybackStateChanged(ended = false)
        assertFalse(engine.state.value.queue.ended)
        engine.togglePlay()

        assertEquals(entry, engine.state.value.queue.currentEntry)
        assertEquals(400L, engine.state.value.positionMs)
        assertTrue(engine.state.value.isPlaying)
    }

    @Test
    fun `toggle play on an empty queue is a no-op`() = runTest {
        engine().togglePlay()
        assertFalse(port.playing)
        assertEquals(0, port.setQueueCalls)
    }

    @Test
    fun `shuffle reorders around the playing entry without reloading it`() = runTest {
        val engine = engine()
        engine.play(five, 2)
        engine.toggleShuffle(Random(1))
        assertEquals("t3", port.entries[port.index].track.id)
        assertEquals(1, port.reorderCalls)
        assertEquals(1, port.setQueueCalls)
    }

    @Test
    fun `repeat mode is mirrored to the player`() = runTest {
        val engine = engine()
        engine.play(five, 0)
        engine.cycleRepeat()
        assertEquals(RepeatMode.ALL, port.repeat)
    }

    @Test
    fun `previous restarts the track after three seconds`() = runTest {
        val engine = engine()
        engine.play(five, 2)
        port.positionMs = 5_000
        engine.previous()
        assertEquals(2, port.index)
        assertEquals(0L, port.positionMs)
    }

    @Test
    fun `a saved queue comes back paused at its song and position`() = runTest {
        val engine = engine()

        engine.restore(SavedQueue(five, 3, 61_000, RepeatMode.ALL))

        assertEquals(t(4), engine.state.value.queue.current)
        assertEquals(five.map { it.id }, port.entries.map { it.track.id })
        assertEquals(3, port.index)
        assertEquals(61_000, port.positionMs)
        assertEquals(RepeatMode.ALL, port.repeat)
        assertFalse(port.playing)
        advanceTimeBy(10_000)
        engine.checkpointListening()
        assertTrue("a restored song has not started playing", listens.isEmpty())
    }

    @Test
    fun `a saved queue never replaces music the listener already started`() = runTest {
        val engine = engine()
        engine.play(five.take(2), 0)

        engine.restore(SavedQueue(five, 3, 61_000, RepeatMode.OFF))

        assertEquals(listOf("t1", "t2"), port.entries.map { it.track.id })
        assertTrue(port.playing)
    }

    @Test
    fun `the queue to save reads the position from the player`() = runTest {
        val engine = engine()
        assertEquals(null, engine.savedQueue())
        engine.play(five, 1)
        port.positionMs = 12_345

        assertEquals(SavedQueue(five, 1, 12_345, RepeatMode.OFF), engine.savedQueue())
    }

    @Test
    fun `the queue is saved after a change settles, when playback pauses and while playing`() = runTest {
        val engine = engine()
        val saves = mutableListOf<SavedQueue>()
        backgroundScope.launch { keepSaving(engine) { saves += it } }
        runCurrent()
        assertTrue("an empty queue is never saved over the last one", saves.isEmpty())

        engine.play(five, 0)
        engine.refresh()
        advanceTimeBy(QUEUE_SAVE_DEBOUNCE_MS + 1)
        assertEquals(1, saves.size)

        port.positionMs = 30_000
        advanceTimeBy(QUEUE_SAVE_INTERVAL_MS)
        assertEquals(30_000, saves.last().positionMs)

        port.positionMs = 31_000
        engine.togglePlay()
        runCurrent()
        assertEquals(31_000, saves.last().positionMs)
        val afterPause = saves.size
        advanceTimeBy(QUEUE_SAVE_INTERVAL_MS * 3)
        assertEquals("nothing changes while paused", afterPause, saves.size)
    }

    @Test
    fun `the play being heard is kept with each save, so a killed process loses little of it`() = runTest {
        val engine = engine()
        backgroundScope.launch { keepSaving(engine) {} }
        engine.play(listOf(t(1).copy(durationMs = 300_000)), 0)
        engine.refresh()

        // Saves at 15, 30 and 45 s; the play counts from 30 s.
        advanceTimeBy(QUEUE_SAVE_INTERVAL_MS * 3 + 1)
        assertEquals(listOf(30_000L, 45_000L), listens.map { it.listenedMs })
    }

    @Test
    fun `shuffle remaining only reorders the songs still to come`() = runTest {
        val engine = engine()
        engine.play(five, 1)
        port.positionMs = 9_000
        val before = port.setQueueCalls

        engine.shuffleUpNext(Random(7))

        assertTrue(engine.state.value.queue.shuffled)
        assertEquals(listOf("t1", "t2"), port.entries.take(2).map { it.track.id })
        assertEquals(setOf("t3", "t4", "t5"), port.entries.drop(2).map { it.track.id }.toSet())
        assertEquals("the playing entry does not reload", before, port.setQueueCalls)
        assertEquals(1, port.reorderCalls)
        assertEquals(9_000L, port.positionMs)
        assertEquals(engine.state.value.queue.entries, port.entries)
    }

    @Test
    fun `dedupe takes repeated songs out of the player and keeps the position`() = runTest {
        val engine = engine()
        engine.play(five + t(2) + t(4), 0)
        port.positionMs = 12_345
        engine.refresh()

        assertEquals(2, engine.dedupeUpNext())
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), port.entries.map { it.track.id })
        assertEquals(engine.state.value.queue.entries, port.entries)
        assertEquals(0, port.index)
        assertEquals(12_345L, port.positionMs)
        assertTrue(port.playing)

        assertEquals(0, engine.dedupeUpNext())
    }

    @Test
    fun `undo after dedupe restores the exact order and position`() = runTest {
        val engine = engine()
        engine.play(five + t(3) + t(2), 0)
        port.positionMs = 42_000
        engine.refresh()
        engine.dedupeUpNext()

        assertTrue(engine.undoDedupeUpNext())
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5", "t3", "t2"), port.entries.map { it.track.id })
        assertEquals(engine.state.value.queue.entries, port.entries)
        assertEquals(42_000L, port.positionMs)
        assertEquals(0, port.index)
        assertTrue(port.playing)
        assertFalse("a second undo changes nothing", engine.undoDedupeUpNext())
    }

    @Test
    fun `undo after dedupe does nothing once the queue changed`() = runTest {
        val engine = engine()
        engine.play(five + t(2), 0)
        engine.dedupeUpNext()
        engine.removeUpNext(0)

        assertFalse(engine.undoDedupeUpNext())
        assertEquals(listOf("t1", "t3", "t4", "t5"), engine.state.value.queue.items.map { it.id })
        assertEquals(engine.state.value.queue.entries, port.entries)
    }

    @Test
    fun `sponsor segments skip once per queue entry uid and allow manual seek back without trap loop`() = runTest {
        val engine = engine()
        val songs = listOf(t(1).copy(durationMs = 120_000), t(2).copy(durationMs = 120_000), t(1).copy(durationMs = 120_000))
        engine.play(songs, 0)

        val segs = listOf(
            SponsorSegment(10_000L, 25_000L, SponsorCategory.SPONSOR),
            SponsorSegment(25_000L, 32_000L, SponsorCategory.SELF_PROMO),
        )
        // Stale trackId is ignored.
        engine.setSponsorSegments("other-track", segs)
        assertEquals(emptyList<SponsorSegment>(), engine.sponsorSegments.value)

        engine.setSponsorSegments("t1", segs)
        assertEquals(segs, engine.sponsorSegments.value)

        // Adjacent sponsor segments skip forward in one jump.
        port.positionMs = 12_000L
        engine.refresh()
        assertEquals(32_000L, port.positionMs)

        // Manual seek back inside the already-skipped segment does not re-skip.
        port.positionMs = 15_000L
        engine.refresh()
        assertEquals(15_000L, port.positionMs)

        // Advancing to t2 clears segments; advancing to a fresh uid of t1 allows skipping again.
        engine.onItemTransition(port.entries[1].uid)
        assertEquals(emptyList<SponsorSegment>(), engine.sponsorSegments.value)

        engine.onItemTransition(port.entries[2].uid)
        engine.setSponsorSegments("t1", listOf(SponsorSegment(10_000L, 20_000L, SponsorCategory.INTRO)))
        assertEquals(20_000L, engine.checkSponsorSkip(11_000L))
        assertEquals(null, engine.checkSponsorSkip(11_000L))
    }
}
