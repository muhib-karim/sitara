package app.sitara.music.core.player

import app.cash.turbine.test
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlin.time.TimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SleepTimerTest {
    /** Monotonic time that follows the test scheduler, standing in for elapsedRealtime. */
    private fun TestScope.virtualTime(): TimeSource = object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) {
        override fun read(): Long = testScheduler.currentTime
    }

    @Test
    fun `counts down and fires once when minutes elapse`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.state.test {
            assertEquals(SleepTimerState.Off, awaitItem())
            timer.start(minutes = 1)
            assertEquals(SleepTimerState.Counting(60_000), awaitItem())
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(SleepTimerState.Counting(59_000), awaitItem())
            advanceTimeBy(59_000)
            runCurrent()
            assertEquals(SleepTimerState.Off, expectMostRecentItem())
        }
        assertEquals(1, fired)
    }

    @Test
    fun `cancel stops the countdown`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.start(minutes = 5)
        advanceTimeBy(10_000)
        timer.cancel()
        advanceTimeBy(10 * 60_000)
        assertEquals(SleepTimerState.Off, timer.state.value)
        assertEquals(0, fired)
    }

    @Test
    fun `a custom number of minutes expires exactly then`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.start(minutes = 37)
        advanceTimeBy(37 * 60_000L - 1)
        runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, fired)
    }

    @Test
    fun `extending while counting moves the expiry by that much`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.start(minutes = 1)
        advanceTimeBy(30_000)
        timer.extend(minutes = 5)
        assertEquals(SleepTimerState.Counting(330_000), timer.state.value)
        timer.extend(minutes = 15)
        assertEquals(SleepTimerState.Counting(1_230_000), timer.state.value)

        advanceTimeBy(1_230_000 - 1)
        runCurrent()
        assertEquals(0, fired)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(1, fired)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test
    fun `extending in the last second still counts on`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.start(minutes = 1)
        advanceTimeBy(59_500)
        runCurrent()
        timer.extend(minutes = 5)
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(0, fired)
        assertEquals("the next whole-second tick reads the new deadline", SleepTimerState.Counting(300_000), timer.state.value)
    }

    @Test
    fun `there is nothing to extend when no countdown runs`() = runTest {
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) {}
        timer.extend(minutes = 5)
        assertEquals(SleepTimerState.Off, timer.state.value)
        timer.startEndOfTrack()
        timer.extend(minutes = 5)
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
    }

    @Test
    fun `cancel after an extension never fires`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.start(minutes = 1)
        timer.extend(minutes = 5)
        timer.cancel()
        timer.extend(minutes = 5)
        advanceTimeBy(60 * 60_000L)
        assertEquals(SleepTimerState.Off, timer.state.value)
        assertEquals(0, fired)
    }

    @Test
    fun `end of track waits for the track to finish`() = runTest {
        var fired = 0
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) { fired++ }
        timer.startEndOfTrack()
        assertEquals(SleepTimerState.EndOfTrack, timer.state.value)
        assertTrue(timer.onTrackEnded())
        assertEquals(1, fired)
        assertFalse(timer.onTrackEnded())
    }

    @Test
    fun `rejects non-positive durations`() = runTest {
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) {}
        runCatching { timer.start(0) }.also { assertTrue(it.isFailure) }
    }

    @Test
    fun `fade begins at eight seconds and falls monotonically to silence`() = runTest {
        var fired = 0
        val gains = mutableListOf<Float>()
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime(), onExpire = { fired++ }, onFade = { gains += it })
        timer.start(minutes = 1)

        advanceTimeBy(50_000)
        runCurrent()
        assertEquals("no fade before the last eight seconds", 1f, gains.last(), 0f)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(1f, gains.last(), 0f)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0.75f, gains.last(), 0.01f)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0.5f, gains.last(), 0.01f)
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(0.25f, gains.last(), 0.01f)
        advanceTimeBy(2_000)
        runCurrent()

        assertEquals(0f, gains.last(), 0f)
        assertEquals(1, fired)
        val fade = gains.dropWhile { it == 1f }
        assertTrue("the fade never rises", fade.zipWithNext().all { (before, after) -> after <= before })
    }

    @Test
    fun `expiry pauses after reaching silence and a new start unmutes`() = runTest {
        var fired = 0
        var gainWhenPaused = -1f
        val gains = mutableListOf<Float>()
        val timer = SleepTimer(
            backgroundScope,
            timeSource = virtualTime(),
            onExpire = {
                fired++
                gainWhenPaused = gains.last()
            },
            onFade = { gains += it },
        )
        timer.start(minutes = 1)
        advanceTimeBy(60_000)
        runCurrent()

        assertEquals(1, fired)
        assertEquals(0f, gainWhenPaused, 0f)
        assertEquals(SleepTimerState.Off, timer.state.value)

        timer.start(minutes = 5)
        assertEquals(1f, gains.last(), 0f)
        timer.cancel()
    }

    @Test
    fun `cancelling restores full volume and never pauses`() = runTest {
        var fired = 0
        val gains = mutableListOf<Float>()
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime(), onExpire = { fired++ }, onFade = { gains += it })
        timer.start(minutes = 1)
        advanceTimeBy(55_000)
        runCurrent()
        assertTrue("the countdown is fading", gains.last() in 0.5f..0.7f)

        timer.cancel()
        advanceTimeBy(10 * 60_000L)

        assertEquals(1f, gains.last(), 0f)
        assertEquals(0, fired)
        assertEquals(SleepTimerState.Off, timer.state.value)
    }

    @Test
    fun `extending restores volume and moves the fade to the new deadline`() = runTest {
        var fired = 0
        val gains = mutableListOf<Float>()
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime(), onExpire = { fired++ }, onFade = { gains += it })
        timer.start(minutes = 1)
        advanceTimeBy(55_000)
        runCurrent()
        assertTrue(gains.last() < 1f)

        timer.extend(minutes = 5)

        assertEquals(1f, gains.last(), 0f)
        assertEquals(SleepTimerState.Counting(305_000), timer.state.value)
        advanceTimeBy(305_000 - 9_000)
        runCurrent()
        assertEquals(1f, gains.last(), 0f)
        advanceTimeBy(9_000)
        runCurrent()
        assertEquals(1, fired)
        assertEquals(0f, gains.last(), 0f)
    }

    @Test
    fun `end-of-track sleep never fades`() = runTest {
        var fired = 0
        val gains = mutableListOf<Float>()
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime(), onExpire = { fired++ }, onFade = { gains += it })
        timer.startEndOfTrack()
        timer.onTrackEnded()

        assertEquals(1, fired)
        assertEquals(1f, gains.last(), 0f)
        assertTrue("no gain below full volume", gains.all { it == 1f })
    }

    @Test
    fun `the public countdown still updates once a second through the fade`() = runTest {
        val timer = SleepTimer(backgroundScope, timeSource = virtualTime()) {}
        timer.state.test {
            assertEquals(SleepTimerState.Off, awaitItem())
            timer.start(minutes = 1)
            assertEquals(SleepTimerState.Counting(60_000), awaitItem())

            advanceTimeBy(52_000)
            runCurrent()
            assertEquals("the fade starts at eight seconds", SleepTimerState.Counting(8_000), expectMostRecentItem())

            val duringFade = (1..7).map {
                advanceTimeBy(1_000)
                runCurrent()
                (awaitItem() as SleepTimerState.Counting).remainingMs
            }
            assertEquals(listOf(7_000L, 6_000L, 5_000L, 4_000L, 3_000L, 2_000L, 1_000L), duringFade)
            advanceTimeBy(1_000)
            runCurrent()
            assertEquals(SleepTimerState.Off, awaitItem())
        }
    }
}
