package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.time.AbstractLongTimeSource
import kotlin.time.DurationUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class NovaPlayerTest {
    private fun track(id: String) = Track(id, "Song $id", "Artist", "Album", 120_000L, Artwork(listOf(0)))

    @Test
    fun `vocal cut attenuates center mid signal above 200Hz while keeping bass and mono symmetry`() {
        val sr = 48_000
        val frames = sr / 2
        val voiceTone = FloatArray(frames * 2) { idx ->
            val f = idx / 2
            (0.6 * sin(2.0 * PI * 1_000.0 * f / sr)).toFloat()
        }
        val bassTone = FloatArray(frames * 2) { idx ->
            val f = idx / 2
            (0.6 * sin(2.0 * PI * 75.0 * f / sr)).toFloat()
        }
        val stage = SpatialSoundstage()
        stage.processStereo(voiceTone, frames, sr, 0f, 0f, vocalCut = 1f)
        stage.reset()
        stage.processStereo(bassTone, frames, sr, 0f, 0f, vocalCut = 1f)

        val rms = { arr: FloatArray ->
            var sum = 0.0
            for (f in frames / 2 until frames) {
                val m = 0.5 * (arr[f * 2] + arr[f * 2 + 1])
                sum += m * m
            }
            sqrt(sum / (frames - frames / 2))
        }
        assertTrue("Expected vocal cut to attenuate 1 kHz center tone", rms(voiceTone) < 0.08)
        assertTrue("Expected vocal cut to preserve 75 Hz bass", rms(bassTone) > 0.30)
        assertTrue("Mono invariance kept", abs(voiceTone[frames - 2] - voiceTone[frames - 1]) < 1e-4f)
    }

    @Test
    fun `bauer crossfeed bleeds stereo cleanly while preserving mono and pureBypass passthrough`() {
        val sr = 48_000
        val frames = 2_048
        val leftOnly = FloatArray(frames * 2) { i -> if (i % 2 == 0) (0.5 * sin(2.0 * PI * 250.0 * (i / 2) / sr)).toFloat() else 0f }
        SpatialSoundstage().processStereo(leftOnly, frames, sr, 0f, 0f, crossfeedStrength = 0.6f)
        assertTrue("Crossfeed should bleed L into R", leftOnly.drop(frames).filterIndexed { i, _ -> i % 2 == 1 }.maxOf(::abs) > 0.05f)

        val mono = FloatArray(frames * 2) { i -> (0.5 * sin(2.0 * PI * 250.0 * (i / 2) / sr)).toFloat() }
        SpatialSoundstage().processStereo(mono, frames, sr, 0f, 0f, crossfeedStrength = 0.6f)
        for (f in frames / 2 until frames) assertTrue(abs(mono[f * 2] - mono[f * 2 + 1]) < 1e-4f)

        val proc = SoundAudioProcessor(LoudnessLeveller(), Equaliser(), SpatialSoundstage()).apply {
            vocalCut = 1f; crossfeedStrength = 0.72f; pureBypass = true
        }
        proc.configure(AudioProcessor.AudioFormat(sr, 2, C.ENCODING_PCM_FLOAT))
        val input = ByteBuffer.allocateDirect(256 * 8).order(ByteOrder.nativeOrder())
        val expected = FloatArray(512) { i -> ((i % 19) - 9) * 0.05f }.also { arr -> arr.forEach(input::putFloat); input.flip() }
        proc.queueInput(input)
        val out = proc.getOutput()
        val actual = FloatArray(512) { out.getFloat() }
        assertArrayEquals(expected, actual, 0f)
    }

    @Test
    fun `playback engine A-B loop wraps on refresh and resets on track change`() = runTest {
        val port = FakePlayerPort()
        val eng = PlaybackEngine(port, backgroundScope, object : AbstractLongTimeSource(DurationUnit.MILLISECONDS) { override fun read() = testScheduler.currentTime })
        eng.play(listOf(track("a"), track("b")), 0)
        port.positionMs = 1_000L; eng.markLoopA()
        port.positionMs = 3_000L; eng.markLoopB()
        assertEquals(LoopRange(1_000L, 3_000L), eng.loopRange.value)

        port.positionMs = 3_100L
        eng.refresh()
        assertEquals(1_000L, port.positionMs)

        eng.onItemTransition(eng.state.value.queue.entries[1].uid)
        assertNull(eng.loopRange.value)
    }

    @Test
    fun `smart dj harmonicOrder prioritizes compatible camelot keys and signal path exposes badges`() {
        val cur = TrackTempo(track("cur"), 120f)
        val ordered = SmartQueueDj.harmonicOrder(
            cur, "8A",
            listOf(TrackTempo(track("clash"), 120f) to "3B", TrackTempo(track("match"), 122f) to "8A", TrackTempo(track("boost"), 124f) to "9A"),
        )
        assertEquals(listOf("match", "boost", "clash"), ordered.map { it.id })

        val s = SitaraSettings(vocalCut = 0.8f, crossfeed = CrossfeedMode.STUDIO)
        val path = AudioSignalPathBuilder.build(null, s, camelotKey = "8A", nativeEngine = "JVM Engine")
        val badges = path.nodes.first { it.activeBadges.isNotEmpty() }.activeBadges
        assertTrue("Vocal Sing 80%" in badges && "Crossfeed Studio Monitor" in badges)
        assertEquals("8A", path.camelotKey)
        assertEquals("JVM Engine", path.nativeEngine)
    }
}
