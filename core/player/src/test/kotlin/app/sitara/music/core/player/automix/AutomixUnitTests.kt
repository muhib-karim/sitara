package app.sitara.music.core.player.automix

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.Track
import java.io.IOException
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Annotated drum-pattern fixtures with exact known beat times for the beat tracker and song analyser. */
internal class BeatFixture(
    val bpm: Double,
    val seconds: Double = 30.0,
    val sampleRate: Int = 11_025,
    val swing: Double = 0.0,
    val noise: Float = 0.02f,
    val introSeconds: Double = 0.0,
    seed: Int = 7,
) {
    private val random = Random(seed)
    val samples = FloatArray((seconds * sampleRate).toInt())
    val beatsMs: List<Long>
    val downbeatsMs: List<Long>
    init {
        val beatS = 60.0 / bpm; val beats = mutableListOf<Long>(); val downbeats = mutableListOf<Long>(); var index = 0; var t = introSeconds
        while (t < seconds - 0.2) {
            beats += (t * 1_000).toLong(); val inBar = index % 4
            if (inBar == 0) { downbeats += (t * 1_000).toLong(); kick(t, 1.0f); bass(t, beatS * 4, BASS_NOTES[(index / 4) % BASS_NOTES.size]) }
            if (inBar == 2) kick(t, 0.6f)
            if (inBar == 1 || inBar == 3) snare(t, 0.5f)
            hat(t, 0.15f); hat(t + beatS / 2 * (1 + swing), 0.1f); index++; t += beatS
        }
        beatsMs = beats; downbeatsMs = downbeats
        for (i in samples.indices) samples[i] += (random.nextFloat() * 2 - 1) * noise
    }
    private fun add(startS: Double, lengthS: Double, voice: (Double) -> Double) {
        val start = (startS * sampleRate).toInt(); val end = minOf(samples.size, start + (lengthS * sampleRate).toInt())
        for (i in maxOf(0, start) until end) samples[i] += voice((i - start).toDouble() / sampleRate).toFloat()
    }
    private fun kick(t: Double, level: Float) = add(t, 0.15) { s -> level * exp(-s * 30) * sin(2 * PI * (50 + 80 * exp(-s * 40)) * s) }
    private fun snare(t: Double, level: Float) = add(t, 0.12) { s -> level * exp(-s * 35) * (random.nextDouble() * 2 - 1) }
    private fun bass(t: Double, lengthS: Double, hz: Double) = add(t, lengthS * 0.9) { s -> 0.25 * exp(-s * 2) * sin(2 * PI * hz * s) }
    private fun hat(t: Double, level: Float) {
        var last = 0.0
        add(t, 0.04) { s -> val w = random.nextDouble() * 2 - 1; val h = w - last; last = w; level * exp(-s * 120) * h }
    }
    private companion object { val BASS_NOTES = listOf(55.0, 65.4, 49.0, 73.4) }
}

internal fun padFixture(seconds: Double = 30.0, sampleRate: Int = 11_025): FloatArray = FloatArray((seconds * sampleRate).toInt()) { i ->
    val s = i.toDouble() / sampleRate
    ((0.5 + 0.5 * sin(2 * PI * s / 7.3)) * 0.2 * (sin(2 * PI * 220.0 * s) + sin(2 * PI * 277.2 * s) + sin(2 * PI * 329.6 * s))).toFloat()
}

class AutomixPlannerTest {
    private val duration = 240_000L
    private fun outgoing(bpm: Double = 124.0, downbeat: Long = 210_321, level: Float = -10f, lastSound: Long = 239_000, confidence: Float = 0.8f) =
        SongBeats("out", outro = RegionBeats(BeatGrid(bpm, downbeat, confidence), level, 210_000, lastSound))
    private fun incoming(bpm: Double = 126.0, downbeat: Long = 1_480, level: Float = -12f, firstSound: Long = 1_450, confidence: Float = 0.8f) =
        SongBeats("in", intro = RegionBeats(BeatGrid(bpm, downbeat, confidence), level, firstSound, 30_000))
    private fun onGrid(ms: Long, grid: BeatGrid) = ((ms - grid.downbeatMs) / grid.barMs).let { bars -> abs(bars - Math.round(bars)) * grid.barMs < 2 }
    @Test fun `the blend starts on an outgoing bar line`() { val p = AutomixPlanner.plan(outgoing(), duration, incoming(), 6_000); assertTrue(p.onBeat); assertTrue(onGrid(p.fadeAtMs, outgoing().outro!!.grid!!)) }
    @Test fun `the blend lasts whole bars and ends before the outgoing song falls silent`() { val p = AutomixPlanner.plan(outgoing(), duration, incoming(), 6_000); val bar = outgoing().outro!!.grid!!.barMs; assertEquals(8, p.bars); assertEquals((8 * bar).toLong(), p.windowMs); assertTrue(p.fadeAtMs + p.windowMs <= 239_000); assertTrue("ends within a bar of the silence", p.fadeAtMs + p.windowMs > 239_000 - bar) }
    @Test fun `slow songs blend over fewer bars`() { assertEquals(4, AutomixPlanner.plan(outgoing(bpm = 80.0), duration, incoming(bpm = 82.0), 6_000).bars) }
    @Test fun `the incoming song starts on its first bar line`() { assertEquals(1_480, AutomixPlanner.plan(outgoing(), duration, incoming(downbeat = 1_480, firstSound = 1_450), 6_000).incomingStartMs) }
    @Test fun `a long quiet intro is skipped no further than eight seconds`() { val p = AutomixPlanner.plan(outgoing(), duration, incoming(downbeat = 1_000, firstSound = 12_000), 6_000); assertTrue(p.incomingStartMs <= AutomixPlanner.MAX_INTRO_SKIP_MS); assertTrue(onGrid(p.incomingStartMs, incoming(downbeat = 1_000).intro!!.grid!!)) }
    @Test fun `tempos within eight percent are matched by stretching the outgoing song`() { assertEquals(128f / 124f, AutomixPlanner.plan(outgoing(bpm = 124.0), duration, incoming(bpm = 128.0), 6_000).tailSpeed, 1e-4f) }
    @Test fun `half time counts as the same tempo`() { assertEquals(174f / 170f, AutomixPlanner.plan(outgoing(bpm = 170.0), duration, incoming(bpm = 87.0), 6_000).tailSpeed, 1e-4f) }
    @Test fun `far apart tempos are not stretched and blend briefly`() { val p = AutomixPlanner.plan(outgoing(bpm = 100.0), duration, incoming(bpm = 128.0), 6_000); assertEquals(1f, p.tailSpeed); assertTrue(p.windowMs <= AutomixPlanner.UNMATCHED_WINDOW_MS); assertFalse(p.onBeat) }
    @Test fun `the louder side is matched, capped at six dB`() { assertEquals(2f, AutomixPlanner.plan(outgoing(level = -10f), duration, incoming(level = -12f), 6_000).matchDb); assertEquals(6f, AutomixPlanner.plan(outgoing(level = -4f), duration, incoming(level = -20f), 6_000).matchDb); assertEquals(-6f, AutomixPlanner.plan(outgoing(level = -30f), duration, incoming(level = -8f), 6_000).matchDb) }
    @Test fun `without confident beats on both sides it is a plain crossfade at the end`() { for ((out, inc) in listOf(null to incoming(), outgoing() to null, outgoing(confidence = 0.2f) to incoming(), outgoing() to incoming(confidence = 0.1f))) { val p = AutomixPlanner.plan(out, duration, inc, 6_000); assertFalse(p.onBeat); assertEquals(234_000, p.fadeAtMs); assertEquals(6_000, p.windowMs); assertEquals(0, p.incomingStartMs); assertEquals(1f, p.tailSpeed) } }
    @Test fun `a beat grid that would not fit in the song falls back`() { assertFalse(AutomixPlanner.plan(outgoing(lastSound = 3_000), duration, incoming(), 6_000).onBeat) }
    @Test fun `gains start with only the outgoing song, end with only the incoming one, and never exceed full`() { for (m in listOf(-6f, -2f, 0f, 3f, 6f)) { val (so, si) = automixGains(0f, m); val (eo, ei) = automixGains(1f, m); assertEquals(1f, so, 1e-4f); assertEquals(0f, si, 1e-4f); assertEquals(0f, eo, 1e-4f); assertEquals(1f, ei, 1e-4f); for (s in 0..20) { val (o, i) = automixGains(s / 20f, m); assertTrue(o in 0f..1f && i in 0f..1f) } } }
    @Test fun `the louder side is brought down while both play`() { assertEquals(automixGains(0.5f, 0f).first * 0.501f, automixGains(0.5f, 6f).first, 1e-3f); assertEquals(automixGains(0.5f, 0f).second * 0.708f, automixGains(0.5f, -6f).second, 1e-3f) }
    @Test fun `beat sync hurries the outgoing song when the incoming one is ahead, within three percent`() { assertTrue(beatSyncCorrection(0.1, 0.0) > 0); assertTrue(beatSyncCorrection(0.0, 0.1) < 0); assertEquals(0.0, beatSyncCorrection(0.3, 0.3), 1e-9); assertTrue(beatSyncCorrection(0.95, 0.05) < 0); assertEquals(MAX_SYNC_CORRECTION, beatSyncCorrection(0.45, 0.0), 1e-9) }
    @Test fun `eight bars are preferred to sixteen even at fast tempos`() { val p = AutomixPlanner.plan(outgoing(bpm = 250.0), duration, incoming(bpm = 250.0), 6_000); assertEquals(8, p.bars); assertEquals(7_680, p.windowMs) }
    @Test fun `no supported whole bar length falls back instead of a short beat blend`() { val p = AutomixPlanner.plan(outgoing(bpm = 100.0), duration, incoming(bpm = 128.0), 6_000); assertFalse(p.onBeat); assertEquals(6_000, p.windowMs) }
    @Test fun `incompatible tempos fall back even when four bars fit the short window`() { val p = AutomixPlanner.plan(outgoing(bpm = 140.0), duration, incoming(bpm = 100.0), 6_000); assertFalse(p.onBeat); assertEquals(6_000, p.windowMs); assertEquals(0, p.incomingStartMs); assertEquals(1f, p.tailSpeed) }
}

class BeatTrackerTest {
    private val tempos = listOf(85.0, 100.0, 120.0, 128.0, 140.0)
    private fun fMeasure(found: List<Long>, truth: List<Long>, toleranceMs: Long = 35): Double {
        val unmatched = truth.toMutableList(); var hits = 0
        for (beat in found) { val match = unmatched.firstOrNull { abs(it - beat) <= toleranceMs } ?: continue; unmatched.remove(match); hits++ }
        if (hits == 0) return 0.0
        val p = hits.toDouble() / found.size; val r = hits.toDouble() / truth.size; return 2 * p * r / (p + r)
    }
    @Test fun `tempo is within two percent for every fixture, with no octave errors from 85 to 140`() { for (bpm in tempos) { val f = BeatFixture(bpm); val g = BeatTracker.analyse(f.samples, f.sampleRate).grid; assertNotNull("grid at $bpm", g); assertEquals("bpm for $bpm", bpm, g!!.bpm, bpm * 0.02) } }
    @Test fun `measured errors across the fixtures are printed for the report`() {
        val rows = tempos.map { bpm -> val f = BeatFixture(bpm, seed = 11); val a = BeatTracker.analyse(f.samples, f.sampleRate); val o = a.beatsMs.map { b -> f.beatsMs.minOf { abs(it - b) } }; Triple(abs(a.grid!!.bpm - bpm) / bpm * 100, o.average(), o.max()) }
        println("beat tracker: worst tempo error %.2f %%, mean beat offset %.1f ms, worst beat offset %d ms".format(rows.maxOf { it.first }, rows.map { it.second }.average(), rows.maxOf { it.third }))
        assertTrue(rows.all { it.first <= 2.0 })
    }
    @Test fun `a fast drum and bass tempo may be heard at half time but nowhere else`() { val f = BeatFixture(174.0); val bpm = BeatTracker.analyse(f.samples, f.sampleRate).grid!!.bpm; assertTrue("bpm $bpm", abs(bpm - 174.0) <= 174 * 0.02 || abs(bpm - 87.0) <= 87 * 0.02) }
    @Test fun `beats land within 35 ms of the marked ones`() { for (bpm in tempos) { val f = BeatFixture(bpm); val fm = fMeasure(BeatTracker.analyse(f.samples, f.sampleRate).beatsMs, f.beatsMs); assertTrue("F-measure $fm at $bpm", fm >= 0.9) } }
    @Test fun `swing on the off-beats does not move the beat`() { val f = BeatFixture(100.0, swing = 0.33, seed = 3); val a = BeatTracker.analyse(f.samples, f.sampleRate); assertEquals(100.0, a.grid!!.bpm, 2.0); assertTrue(fMeasure(a.beatsMs, f.beatsMs) >= 0.9) }
    @Test fun `the downbeat falls on a marked bar line`() { for (bpm in tempos) { val f = BeatFixture(bpm, seed = bpm.toInt()); val g = BeatTracker.analyse(f.samples, f.sampleRate).grid!!; val barMs = 4 * 60_000.0 / bpm; val off = f.downbeatsMs.minOf { m -> ((g.downbeatMs - m) / barMs).let { c -> abs(c - Math.round(c)) * barMs } }; assertTrue("downbeat ${g.downbeatMs} is $off ms off a bar line at $bpm", off <= 35) } }
    @Test fun `slow pads without attacks have no confident beat`() { val g = BeatTracker.analyse(padFixture(), 11_025).grid; assertTrue("grid $g", g == null || g.confidence < BeatTracker.MIN_CONFIDENCE) }
    @Test fun `drums have a confident beat`() { val f = BeatFixture(120.0); assertTrue(BeatTracker.analyse(f.samples, f.sampleRate).grid!!.confidence >= BeatTracker.MIN_CONFIDENCE) }
    @Test fun `a silent intro is found and no beat is placed in it`() { val f = BeatFixture(120.0, introSeconds = 3.0, noise = 0.004f); val a = BeatTracker.analyse(f.samples, f.sampleRate); assertEquals(3_000.0, a.firstSoundMs.toDouble(), 60.0); assertTrue(a.beatsMs.first() >= 2_965); assertTrue(a.grid!!.downbeatMs >= 2_965) }
    @Test fun `times are song time when the region starts later in the song`() { val f = BeatFixture(128.0); val a = BeatTracker.analyse(f.samples, f.sampleRate, startMs = 200_000); assertTrue(fMeasure(a.beatsMs, f.beatsMs.map { it + 200_000 }) >= 0.9); assertTrue(a.grid!!.downbeatMs >= 200_000); assertTrue(a.lastSoundMs in 229_000..230_000) }
    @Test fun `loudness is the region's level in dBFS, and quieter audio reads quieter`() { val f = BeatFixture(120.0, noise = 0f); val loud = BeatTracker.analyse(f.samples, f.sampleRate).loudnessDb; val quiet = BeatTracker.analyse(FloatArray(f.samples.size) { f.samples[it] * 0.5f }, f.sampleRate).loudnessDb; assertEquals(6.02, (loud - quiet).toDouble(), 0.2); assertTrue(loud < 0f) }
    @Test fun `silence gives no grid and no sound`() { val a = BeatTracker.analyse(FloatArray(11_025 * 10), 11_025); assertEquals(null, a.grid); assertTrue(a.beatsMs.isEmpty()) }
    @Test fun `audio at 48 kHz brought down for analysis keeps its tempo`() { val f = BeatFixture(124.0, sampleRate = 48_000, seconds = 20.0); val (mono, rate) = downsampleForAnalysis(f.samples, 48_000); assertEquals(12_000, rate); assertEquals(124.0, BeatTracker.analyse(mono, rate).grid!!.bpm, 124 * 0.02) }
}

class SongAnalyserTest {
    private val a = Track("a", "Out", "Artist", "", 240_000, Artwork(listOf(0)))
    private val b = Track("b", "In", "Artist", "", 200_000, Artwork(listOf(0)))
    private class Store : SongBeatsStore {
        val rows = mutableMapOf<String, SongBeats>(); var reads = 0
        override suspend fun get(trackId: String): SongBeats? { reads++; return rows[trackId] }
        override suspend fun put(beats: SongBeats) { val old = rows[beats.trackId]; rows[beats.trackId] = SongBeats(beats.trackId, beats.intro ?: old?.intro, beats.outro ?: old?.outro) }
    }
    private class Decoder(private val fail: Boolean = false, var deferred: Boolean = false) : RegionDecoder {
        val calls = mutableListOf<Pair<String, SongSide>>()
        override suspend fun decode(track: Track, side: SongSide): Pcm? {
            calls += track.id to side; if (fail) throw IOException("offline"); if (deferred) throw AnalysisDeferredException()
            val f = BeatFixture(124.0, seconds = 12.0); return Pcm(f.samples, f.sampleRate, if (side == SongSide.OUTRO) track.durationMs - 12_000 else 0)
        }
    }
    private fun TestScope.analyser(store: SongBeatsStore?, decoder: RegionDecoder) = SongAnalyser(this, store, decoder, StandardTestDispatcher(testScheduler)).apply { enabled = true }
    @Test fun `the playing song's end and the next song's start are analysed, kept and remembered`() = runTest {
        val store = Store(); val decoder = Decoder(); val an = analyser(store, decoder); an.follow(a, b); advanceUntilIdle()
        assertEquals(listOf("a" to SongSide.OUTRO, "b" to SongSide.INTRO), decoder.calls)
        val outro = an.beatsOf("a")?.outro; assertNotNull(outro); assertEquals(124.0, outro!!.grid!!.bpm, 2.5); assertTrue("song time of the end", outro.grid!!.downbeatMs >= 228_000)
        assertNotNull(an.beatsOf("b")?.intro); assertEquals(store.rows["a"]?.outro, outro)
    }
    @Test fun `each side of a song is analysed once`() = runTest { val d = Decoder(); val an = analyser(Store(), d); an.follow(a, b); advanceUntilIdle(); an.follow(a, b); an.follow(b, null); advanceUntilIdle(); assertEquals(listOf("a" to SongSide.OUTRO, "b" to SongSide.INTRO, "b" to SongSide.OUTRO), d.calls) }
    @Test fun `a kept analysis is read instead of decoding again`() = runTest { val s = Store(); val kept = RegionBeats(BeatGrid(100.0, 200_000, 0.9f), -9f, 210_000, 239_000); s.rows["a"] = SongBeats("a", outro = kept); val d = Decoder(); val an = analyser(s, d); an.follow(a, null); advanceUntilIdle(); assertTrue(d.calls.isEmpty()); assertEquals(kept, an.beatsOf("a")?.outro) }
    @Test fun `nothing is analysed while automix is off`() = runTest { val d = Decoder(); val an = analyser(Store(), d).apply { enabled = false }; an.follow(a, b); advanceUntilIdle(); assertTrue(d.calls.isEmpty()); assertNull(an.beatsOf("a")) }
    @Test fun `a song that cannot be decoded leaves nothing kept and is not retried`() = runTest { val s = Store(); val d = Decoder(fail = true); val an = analyser(s, d); an.follow(a, null); advanceUntilIdle(); an.follow(a, null); advanceUntilIdle(); assertTrue(s.rows.isEmpty()); assertNull(an.beatsOf("a")); assertEquals(1, d.calls.size) }
    @Test fun `songs skipped past before their turn are not analysed`() = runTest { val c = Track("c", "Later", "Artist", "", 200_000, Artwork(listOf(0))); val d = Track("d", "Even later", "Artist", "", 200_000, Artwork(listOf(0))); val dec = Decoder(); val an = analyser(Store(), dec); an.follow(a, b); an.follow(c, d); advanceUntilIdle(); assertEquals(listOf("c" to SongSide.OUTRO, "d" to SongSide.INTRO), dec.calls) }
    @Test fun `a deferred analysis is asked again at the next change`() = runTest { val d = Decoder(deferred = true); val an = analyser(Store(), d); an.follow(a, null); advanceUntilIdle(); d.deferred = false; an.follow(a, null); advanceUntilIdle(); assertEquals(2, d.calls.size); assertNotNull(an.beatsOf("a")?.outro) }
    @Test fun `persisted results reload after more than sixty four songs`() = runTest {
        val s = Store(); val d = Decoder(); val an = analyser(s, d)
        for (i in 0..64) { val t = a.copy(id = "song-$i"); s.rows[t.id] = SongBeats(t.id, outro = RegionBeats(null, -12f, 0, 240_000)); an.follow(t, null); advanceUntilIdle() }
        assertNull(an.beatsOf("song-0")); an.follow(a.copy(id = "song-0"), null); advanceUntilIdle(); assertNotNull(an.beatsOf("song-0")?.outro); assertTrue(d.calls.isEmpty())
    }
    @Test fun `disabling cancels in flight decoding and allows retry when enabled`() = runTest {
        var cancelled = false; var started = 0; val d = RegionDecoder { _, _ -> started++; try { awaitCancellation() } finally { cancelled = true } }
        val an = analyser(Store(), d); an.follow(a, null); runCurrent(); an.enabled = false; runCurrent(); assertTrue(cancelled)
        an.enabled = true; an.follow(a, null); runCurrent(); assertEquals(2, started); an.enabled = false; runCurrent()
    }
    @Test fun `disabled late decoder results are never persisted`() = runTest {
        val finish = CompletableDeferred<Unit>(); val s = Store(); val d = RegionDecoder { _, _ -> withContext(NonCancellable) { finish.await() }; val f = BeatFixture(124.0, seconds = 12.0); Pcm(f.samples, f.sampleRate, 0) }
        val an = analyser(s, d); an.follow(a, null); runCurrent(); an.enabled = false; finish.complete(Unit); advanceUntilIdle(); assertTrue(s.rows.isEmpty()); assertNull(an.beatsOf("a"))
    }
}
