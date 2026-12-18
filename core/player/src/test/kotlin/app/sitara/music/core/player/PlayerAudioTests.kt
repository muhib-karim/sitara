package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioOutputRoute
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun sineFrames(hz: Double, amp: Double, rate: Int, ch: Int, frames: Int) =
    FloatArray(frames * ch) { i -> (amp * sin(2 * PI * hz * (i / ch) / rate)).toFloat() }

private fun stereoPcmBuffer(frames: Int, sr: Int, lHz: Double, lAmp: Double, rHz: Double = lHz, rAmp: Double = lAmp): Pair<ByteBuffer, FloatArray> {
    val arr = FloatArray(frames * 2); val buf = ByteBuffer.allocateDirect(frames * 8).order(ByteOrder.nativeOrder())
    for (i in 0 until frames) {
        val l = (lAmp * sin(2 * PI * lHz * i / sr)).toFloat(); val r = (rAmp * sin(2 * PI * rHz * i / sr)).toFloat()
        arr[i * 2] = l; arr[i * 2 + 1] = r; buf.putFloat(l).putFloat(r)
    }
    buf.flip(); return buf to arr
}

class AudioMathTest {
    private fun Pair<Float, Float>.rounded() = (if (abs(first) < 1e-6f) 0f else first) to (if (abs(second) < 1e-6f) 0f else second)
    @Test fun `equal power crossfade keeps total power constant`() { for (i in 0..20) { val (o, inn) = Crossfade.gains(i / 20f, CrossfadeCurve.EQUAL_POWER); assertEquals(1f, o * o + inn * inn, 1e-4f) }; assertEquals(1f to 0f, Crossfade.gains(0f, CrossfadeCurve.EQUAL_POWER).rounded()); assertEquals(0f to 1f, Crossfade.gains(1f, CrossfadeCurve.EQUAL_POWER).rounded()) }
    @Test fun `linear crossfade sums to one and clamps input`() { val (o, i) = Crossfade.gains(0.25f, CrossfadeCurve.LINEAR); assertEquals(1f, o + i, 1e-6f); assertEquals(1f to 0f, Crossfade.gains(-3f, CrossfadeCurve.LINEAR)) }
    @Test fun `fade progress only starts inside the crossfade window`() { assertEquals(0f, Crossfade.progress(50_000, 60_000, 6_000), 0f); assertEquals(0.5f, Crossfade.progress(57_000, 60_000, 6_000), 1e-6f); assertEquals(1f, Crossfade.progress(61_000, 60_000, 6_000), 0f); assertEquals(0f, Crossfade.progress(59_000, 60_000, 0), 0f) }
    @Test fun `normalisation lowers loud tracks and boosts quiet ones within limits`() { assertEquals(-4f, Loudness.gainDb(-10f, -14f), 1e-6f); assertEquals(4f, Loudness.gainDb(-18f, -14f), 1e-6f); assertEquals(Loudness.MAX_BOOST_DB, Loudness.gainDb(-40f, -14f), 1e-6f) }
    @Test fun `normalisation never pushes the true peak above the ceiling`() { assertEquals(1f, Loudness.gainDb(-18f, -14f, truePeakDb = -2f), 1e-6f) }
    @Test fun `normalisation attenuates when the true peak is already above the ceiling`() { assertEquals(-1f, Loudness.gainDb(-18f, -14f, truePeakDb = 0f), 1e-6f) }
    @Test fun `fade window is bounded by a short track`() { assertEquals(0f, Crossfade.progress(0, 1_000, 6_000), 0f); assertEquals(0.5f, Crossfade.progress(500, 1_000, 6_000), 1e-6f); assertEquals(1f, Crossfade.progress(1_000, 1_000, 6_000), 0f) }
    @Test fun `decibels convert to linear gain`() { assertEquals(1f, Loudness.dbToLinear(0f), 1e-6f); assertEquals(0.5012f, Loudness.dbToLinear(-6f), 1e-3f) }
}

class CrossfadeTest {
    private fun song(id: String, album: String = "") = testTrack(id, album = album, durationMs = 200_000L)
    private val a = song("a")
    private val b = song("b")
    private fun Float.round() = Math.round(this * 1e4f) / 1e4f
    @Test fun `songs from different places fade into each other`() { assertTrue(Crossfade.shouldOverlap(6_000, a, b, 200_000, false, false)); assertTrue("singles carry no album", Crossfade.shouldOverlap(6_000, song("x", ""), song("y", ""), 200_000, false, false)); assertTrue(Crossfade.shouldOverlap(6_000, song("x", "One"), song("y", "Two"), 200_000, false, false)) }
    @Test fun `an album plays gapless`() { assertFalse(Crossfade.shouldOverlap(6_000, song("x", "Paper Lanterns"), song("y", "Paper Lanterns"), 200_000, false, false)) }
    @Test fun `nothing fades when crossfade is off, at the end of the queue, on repeat one or before a sleep stop`() { assertFalse("off", Crossfade.shouldOverlap(0, a, b, 200_000, false, false)); assertFalse("last song", Crossfade.shouldOverlap(6_000, a, null, 200_000, false, false)); assertFalse("repeat one", Crossfade.shouldOverlap(6_000, a, b, 200_000, true, false)); assertFalse("sleep at end of song", Crossfade.shouldOverlap(6_000, a, b, 200_000, false, true)) }
    @Test fun `a song shorter than two fades is not cut into`() { assertFalse(Crossfade.shouldOverlap(12_000, a, b, 23_999, false, false)); assertTrue(Crossfade.shouldOverlap(12_000, a, b, 24_000, false, false)) }
    @Test fun `the tail loads ten seconds before the fade, never before the song starts`() { assertEquals(184_000, Crossfade.prepareAtMs(200_000, 6_000)); assertEquals(0, Crossfade.prepareAtMs(15_000, 6_000)) }
    @Test fun `over a 6 s fade the outgoing song falls as the next rises, at constant power`() {
        val curve = (0..6).map { s -> Crossfade.gains(Crossfade.progress(200_000L - 6_000L + s * 1_000, 200_000L, 6_000L)) }
        assertEquals(1f to 0f, curve.first().let { (o, i) -> o.round() to i.round() }); assertEquals(0f to 1f, curve.last().let { (o, i) -> o.round() to i.round() })
        assertEquals(0.7071f, curve[3].first, 1e-3f); assertEquals(0.7071f, curve[3].second, 1e-3f)
        curve.zipWithNext().forEach { (before, after) -> assertTrue("outgoing only falls", after.first <= before.first); assertTrue("incoming only rises", after.second >= before.second) }
        curve.forEach { (o, i) -> assertEquals(1f, o * o + i * i, 1e-4f) }
    }
}

class PlayerGainTest {
    @Test fun `a player volume is its envelope times the shared sleep gain`() { val s = SleepGain(); val a = mutableListOf<Float>(); val g = PlayerGain(s) { a += it }; g.setEnvelope(0.75f); s.set(0.5f); assertEquals(0.375f, a.last(), 0.000_1f); assertEquals(0.375f, g.volume, 0.000_1f); s.reset(); assertEquals("resetting the timer restores the whole envelope", 0.75f, a.last(), 0.000_1f) }
    @Test fun `both gains are clamped to silence and full volume`() { val s = SleepGain(); val a = mutableListOf<Float>(); val g = PlayerGain(s) { a += it }; s.set(2f); assertEquals(1f, s.value, 0f); g.setEnvelope(2f); assertEquals(1f, a.last(), 0f); s.set(-1f); assertEquals(0f, s.value, 0f); assertEquals(0f, a.last(), 0f); g.setEnvelope(-1f); assertEquals(0f, g.volume, 0f) }
    @Test fun `a new output starts at the shared gain`() { val s = SleepGain().apply { set(0.25f) }; val a = mutableListOf<Float>(); PlayerGain(s) { a += it }; assertEquals(listOf(0.25f), a) }
}

class SystemEqualiserSessionTest {
    private val announced = mutableListOf<Pair<Boolean, Int>>()
    private val session = SystemEqualiserSession { open, id -> announced += open to id }
    @Test fun `opens once while the device's equaliser is chosen and something plays`() { session.update(true, 41); session.update(true, 41); assertEquals(listOf(true to 41), announced) }
    @Test fun `closes when playback stops or the listener switches back`() { session.update(true, 41); session.update(false, 41); session.update(false, 41); assertEquals(listOf(true to 41, false to 41), announced) }
    @Test fun `a new audio session closes the old one first`() { session.update(true, 41); session.update(true, 42); assertEquals(listOf(true to 41, false to 41, true to 42), announced) }
    @Test fun `nothing opens without an audio session, and closing an unopened session says nothing`() { session.update(true, 0); session.close(); assertEquals(emptyList<Pair<Boolean, Int>>(), announced) }
    @Test fun `closing hands an open session back`() { session.update(true, 41); session.close(); assertEquals(listOf(true to 41, false to 41), announced) }
}

class LoudnessLevellerTest {
    private val rate = 48_000
    private val frames = 960
    private fun tone(rmsDb: Float, index: Int): FloatArray { val amp = 10f.pow(rmsDb / 20f) * sqrt(2f); return FloatArray(frames * 2) { i -> amp * sin(2 * PI * 440 * (index * frames + i / 2) / rate).toFloat() } }
    private fun rmsDb(block: FloatArray) = 10 * log10(block.sumOf { it.toDouble() * it } / block.size).toFloat()
    private fun LoudnessLeveller.play(rmsDb: Float, seconds: Int): FloatArray { var b = FloatArray(0); repeat(seconds * rate / frames) { i -> b = tone(rmsDb, i).also { process(it, it.size, 2, rate) } }; return b }
    @Test fun `a loud song is brought down to the target`() { assertEquals(-14f, rmsDb(LoudnessLeveller().play(-6f, 20)), 0.5f) }
    @Test fun `a quiet song is lifted by at most 6 dB`() { assertEquals(-24f, rmsDb(LoudnessLeveller().play(-30f, 30)), 0.5f) }
    @Test fun `a song already at the target is left alone`() { assertEquals(0f, LoudnessLeveller().apply { play(-14f, 10) }.gainDb, 0.2f) }
    @Test fun `turned off, audio passes through untouched`() { val l = LoudnessLeveller().apply { enabled = false }; val b = tone(-6f, 0); val o = b.copyOf(); l.process(b, b.size, 2, rate); assertArrayEquals(o, b, 0f) }
    @Test fun `gain moves gradually, never in a jump`() { val g = LoudnessLeveller().apply { play(-6f, 1) }.gainDb; assertTrue("after one second $g dB", g > -4f && g < 0f) }
    @Test fun `silence and quiet gaps never raise the gain`() { val l = LoudnessLeveller(); repeat(30 * rate / frames) { l.process(FloatArray(frames * 2), frames * 2, 2, rate) }; l.play(-70f, 10); assertEquals(0f, l.gainDb, 0f) }
    @Test fun `a boost never pushes peaks over -1 dBFS`() { val l = LoudnessLeveller().apply { play(-30f, 30) }; val hit = tone(-30f, 0).also { it[100] = 0.95f }; l.process(hit, hit.size, 2, rate); val c = 10f.pow(Loudness.PEAK_CEILING_DB / 20f); assertTrue(hit.all { abs(it) <= c.coerceAtLeast(0.95f) + 1e-4f }); assertTrue("the hit itself is not boosted", abs(hit[100]) <= 0.95f + 1e-4f) }
    @Test fun `turning it off returns smoothly to the original level`() { val l = LoudnessLeveller().apply { play(-6f, 20); enabled = false; play(-6f, 1) }; assertTrue("one second later ${l.gainDb} dB", l.gainDb < -1f); l.play(-6f, 10); assertEquals(0f, l.gainDb, 0f) }
    @Test fun `a player taking over a song carries on at the same level`() { val m = LoudnessLeveller().apply { play(-6f, 20) }; val t = LoudnessLeveller().apply { startFrom(m) }; assertEquals(m.gainDb, t.gainDb, 0f); t.play(-6f, 1); assertEquals(m.gainDb, t.gainDb, 0.1f) }
}

class EqualiserTest {
    private val block = 1_024
    private fun sine(hz: Double, amp: Double, rate: Int, ch: Int, seconds: Double) = sineFrames(hz, amp, rate, ch, (seconds * rate).toInt())
    private fun Equaliser.run(samples: FloatArray, rate: Int, ch: Int, atFrame: (Int) -> Unit = {}): FloatArray {
        var frame = 0
        while (frame * ch < samples.size) {
            atFrame(frame); val count = minOf(block * ch, samples.size - frame * ch)
            val chunk = samples.copyOfRange(frame * ch, frame * ch + count); process(chunk, count, ch, rate); chunk.copyInto(samples, frame * ch); frame += block
        }
        return samples
    }
    private fun rms(samples: FloatArray, from: Int) = samples.drop(from).let { t -> sqrt(t.sumOf { it.toDouble() * it } / t.size) }
    private fun maxStep(samples: FloatArray, ch: Int, fromF: Int, toF: Int): Double {
        var step = 0.0; for (f in fromF + 1 until toF) for (c in 0 until ch) step = max(step, abs(samples[f * ch + c] - samples[(f - 1) * ch + c]).toDouble()); return step
    }
    private fun bands(index: Int, db: Int) = List(EqualiserSettings.BAND_COUNT) { if (it == index) db else 0 }
    @Test fun `flat settings pass audio through bit for bit`() {
        val noise = Random(7).let { r -> FloatArray(48_000 * 2) { r.nextFloat() * 2 - 1 } }
        listOf(EqualiserSettings(), EqualiserSettings(enabled = true), EqualiserSettings(enabled = false, bandsDb = bands(3, 9), preampDb = 4)).forEach { flat -> assertArrayEquals("$flat", noise, Equaliser().apply { settings = flat }.run(noise.copyOf(), 48_000, 2), 0f) }
    }
    @Test fun `a single band measures its gain at its centre, mono and stereo, 44_1 and 48 kHz`() {
        listOf(44_100, 48_000).forEach { rate -> listOf(1, 2).forEach { ch -> (0 until EqualiserSettings.BAND_COUNT).forEach { band -> listOf(12, -12, 5).forEach { db ->
            val hz = EqualiserSettings.BAND_CENTRES_HZ[band]; val input = sine(hz, 0.05, rate, ch, 1.0)
            val out = Equaliser().apply { settings = EqualiserSettings(enabled = true, bandsDb = bands(band, db)) }.run(input.copyOf(), rate, ch)
            assertEquals("$hz Hz at $rate Hz, $ch ch, $db dB", db.toDouble(), 20 * log10(rms(out, input.size / 2) / rms(input, input.size / 2)), 0.5)
        } } } }
    }
    @Test fun `the preamp shifts every frequency by its gain`() { val i = sine(3_000.0, 0.05, 48_000, 2, 0.5); val o = Equaliser().apply { settings = EqualiserSettings(enabled = true, preampDb = -6) }.run(i.copyOf(), 48_000, 2); assertEquals(-6.0, 20 * log10(rms(o, i.size / 2) / rms(i, i.size / 2)), 0.05) }
    @Test fun `stereo channels are filtered separately`() { val mono = sine(62.5, 0.5, 48_000, 1, 0.5); val l = FloatArray(mono.size * 2) { i -> if (i % 2 == 0) mono[i / 2] else 0f }; val o = Equaliser().apply { settings = EqualiserSettings(enabled = true, bandsDb = bands(1, 12), preampDb = -12) }.run(l, 48_000, 2); assertTrue(o.filterIndexed { i, _ -> i % 2 == 1 }.all { it == 0f }) }
    @Test fun `boosts and preamp at full never take a full-scale sweep or noise past the ceiling`() {
        val loudest = EqualiserSettings(enabled = true, bandsDb = List(EqualiserSettings.BAND_COUNT) { 12 }, preampDb = 12)
        listOf(44_100, 48_000).forEach { rate -> listOf(1, 2).forEach { ch ->
            val sweep = (0 until 40).map { step -> sine(20.0 * 1_000.0.pow(step / 39.0), 0.99, rate, ch, 0.05) }
            val noise = Random(3).let { r -> FloatArray(rate * ch / 2) { r.nextFloat() * 2 - 1 } }
            val peak = Equaliser().apply { settings = loudest }.run((sweep + listOf(noise)).reduce(FloatArray::plus), rate, ch).maxOf { abs(it) }
            assertTrue("peak $peak at $rate Hz, $ch ch", peak <= 1f)
        } }
    }
    @Test fun `moving a band while playing does not click`() {
        val rate = 48_000; val change = rate / 2; val eq = Equaliser(); val boosted = EqualiserSettings(enabled = true, bandsDb = bands(5, 12))
        val out = eq.run(sine(1_000.0, 0.1, rate, 2, 1.5), rate, 2) { f -> if (f >= change) eq.settings = boosted }
        val steady = maxStep(out, 2, out.size / 2 - rate / 5, out.size / 2); val during = maxStep(out, 2, change - block, change + rate / 2)
        assertTrue("step $during against $steady once settled", during <= steady * 1.25)
    }
    @Test fun `moving the preamp while playing does not click`() {
        val rate = 44_100; val change = rate / 2; val eq = Equaliser()
        val out = eq.run(sine(440.0, 0.05, rate, 1, 1.5), rate, 1) { f -> if (f >= change) eq.settings = EqualiserSettings(enabled = true, preampDb = 12) }
        val steady = maxStep(out, 1, out.size - rate / 5, out.size); val during = maxStep(out, 1, change - block, change + rate / 2)
        assertTrue("step $during against $steady once settled", during <= steady * 1.25)
    }
    @Test fun `turning it off glides back, then passes audio through untouched`() {
        val rate = 48_000; val input = sine(125.0, 0.1, rate, 2, 2.0); val off = rate / 2
        val eq = Equaliser().apply { settings = EqualiserSettings(enabled = true, bandsDb = bands(2, 12), preampDb = -3) }
        val out = eq.run(input.copyOf(), rate, 2) { f -> if (f >= off) eq.settings = EqualiserSettings() }
        val loud = maxStep(out, 2, off - rate / 5, off); assertTrue(maxStep(out, 2, off - block, off + rate / 4) <= loud * 1.25)
        val tail = out.size - rate * 2 / 2; assertArrayEquals(input.copyOfRange(tail, input.size), out.copyOfRange(tail, out.size), 0f)
    }
    @Test fun `bands above the stream's highest frequency are left out`() {
        val i = sine(1_000.0, 0.1, 22_050, 1, 0.5); val o = Equaliser().apply { settings = EqualiserSettings(enabled = true, bandsDb = bands(9, 12)) }.run(i.copyOf(), 22_050, 1)
        assertTrue(o.all { it.isFinite() }); assertEquals(0.0, 20 * log10(rms(o, i.size / 2) / rms(i, i.size / 2)), 0.5)
    }
    @Test fun `a song's trim applies with the equaliser off and adds to the preamp when on`() {
        val input = sine(3_000.0, 0.05, 44_100, 2, 0.5); val settled = input.size / 2
        fun gainDb(s: EqualiserSettings, trim: Int) = 20 * log10(rms(Equaliser().apply { settings = s; trimDb = trim }.run(input.copyOf(), 44_100, 2), settled) / rms(input, settled))
        assertEquals(-4.0, gainDb(EqualiserSettings(), -4), 0.05); assertEquals(6.0, gainDb(EqualiserSettings(useSystem = true), 6), 0.05); assertEquals(-1.0, gainDb(EqualiserSettings(enabled = true, preampDb = -3), 2), 0.05)
    }
    @Test fun `no trim and a flat equaliser stay bit for bit`() {
        val input = sine(3_000.0, 0.5, 48_000, 2, 0.2)
        val eq = Equaliser().apply { trimDb = 3; run(input.copyOf(), 48_000, 2); trimDb = 0; run(input.copyOf(), 48_000, 2) }
        assertArrayEquals(input, eq.run(input.copyOf(), 48_000, 2), 0f)
    }
}

class SpatialSoundstageTest {
    private val sampleRate = 48_000
    private fun stereoTone(hz: Double, lAmp: Double, rAmp: Double, frames: Int = sampleRate / 2, rate: Int = sampleRate) =
        FloatArray(frames * 2).also { o -> for (f in 0 until frames) { val w = sin(2.0 * PI * hz * f / rate); o[f * 2] = (lAmp * w).toFloat(); o[f * 2 + 1] = (rAmp * w).toFloat() } }
    private fun msRms(samples: FloatArray, fromFrame: Int, sign: Double): Double {
        val total = samples.size / 2; var sumSq = 0.0; for (f in fromFrame until total) { val v = 0.5 * (samples[f * 2] + sign * samples[f * 2 + 1]); sumSq += v * v }; return sqrt(sumSq / (total - fromFrame))
    }
    @Test fun `zero width and zero warmth pass float and pcm16 stereo through bit for bit`() {
        val r = Random(42); val fIn = FloatArray(4_096 * 2) { r.nextFloat() * 2f - 1f }; val fOut = fIn.copyOf()
        val stage = SpatialSoundstage(); stage.processStereo(fOut, 4_096, sampleRate, 0f, 0f); assertArrayEquals(fIn, fOut, 0f)
        val pIn = ShortArray(2_048 * 2) { (r.nextInt(65_536) - 32_768).toShort() }; val pOut = pIn.copyOf()
        stage.processStereoPcm16(pOut, 2_048, sampleRate, 0f, 0f); assertArrayEquals(pIn, pOut)
    }
    @Test fun `mono input stays strictly mono at any width and warmth`() {
        val frames = sampleRate / 4; val mono = stereoTone(440.0, 0.35, 0.35, frames)
        listOf(0f, 0.5f, 1f).forEach { w -> listOf(0f, 0.5f, 1f).forEach { bw ->
            val out = mono.copyOf(); SpatialSoundstage().processStereo(out, frames, sampleRate, w, bw)
            for (f in 0 until frames) assertEquals("channels diverged at frame $f (width=$w, warmth=$bw)", out[f * 2], out[f * 2 + 1], 1e-6f)
        } }
    }
    @Test fun `stereo side energy widens smoothly and monotonically with width`() {
        val frames = sampleRate / 2; val settled = frames / 2; val input = stereoTone(1_500.0, 0.30, 0.05, frames); val base = msRms(input, settled, -1.0)
        val sides = listOf(0f, 0.25f, 0.5f, 0.75f, 1f).map { w -> msRms(input.copyOf().also { SpatialSoundstage().processStereo(it, frames, sampleRate, w, 0f) }, settled, -1.0) }
        assertEquals(base, sides[0], 1e-6)
        for (i in 1 until sides.size) assertTrue("expected side energy to rise monotonically: ${sides[i - 1]} -> ${sides[i]}", sides[i] > sides[i - 1])
        assertTrue("full width should significantly widen mid-band side", sides.last() > base * 1.6)
    }
    @Test fun `low frequency side content below 80 Hz is mono-locked while high frequencies widen`() {
        val frames = sampleRate; val settled = frames / 2; val sub = stereoTone(60.0, 0.35, -0.35, frames); val inBass = msRms(sub, settled, -1.0)
        val halfOut = sub.copyOf().also { SpatialSoundstage().processStereo(it, frames, sampleRate, 0.5f, 0f) }.let { msRms(it, settled, -1.0) }
        val fullOut = sub.copyOf().also { SpatialSoundstage().processStereo(it, frames, sampleRate, 1f, 0f) }.let { msRms(it, settled, -1.0) }
        assertTrue("60 Hz side at width=0.5 ($halfOut) should be strongly attenuated vs $inBass", halfOut < inBass * 0.40)
        assertTrue("60 Hz side at width=1.0 ($fullOut) should stay mono-locked below input $inBass", fullOut < inBass * 0.50)
        val high = stereoTone(2_000.0, 0.30, -0.30, frames); val inHigh = msRms(high, settled, -1.0)
        val highOut = high.copyOf().also { SpatialSoundstage().processStereo(it, frames, sampleRate, 1f, 0f) }.let { msRms(it, settled, -1.0) }
        assertTrue("2 kHz side ($highOut) should widen above input ($inHigh)", highOut > inHigh * 1.65)
    }
    @Test fun `Fletcher-Munson warmth boosts bass and air presence without muddying vocals`() {
        val frames = sampleRate; val settled = frames / 2
        fun gainDbAt(hz: Double) = stereoTone(hz, 0.15, 0.15, frames).let { i -> val o = i.copyOf().also { SpatialSoundstage().processStereo(it, frames, sampleRate, 0f, 1f) }; 20.0 * log10(msRms(o, settled, 1.0) / msRms(i, settled, 1.0)) }
        val bassDb = gainDbAt(55.0); val vocalDb = gainDbAt(1_000.0); val airDb = gainDbAt(14_000.0)
        assertTrue("expected noticeable low-shelf warmth at 55 Hz, got $bassDb dB", bassDb > 2.5)
        assertTrue("expected vocal clarity around 1 kHz (near 0 dB), got $vocalDb dB", abs(vocalDb) < 0.35)
        assertTrue("expected gentle air presence at 14 kHz, got $airDb dB", airDb > 1.2)
    }
    @Test fun `soft-knee analog limiter keeps extreme amplitudes under 1_0 without NaN or Inf`() {
        val frames = 2_048; val ex = FloatArray(frames * 2) { i -> when (i % 6) { 0 -> 25f; 1 -> -25f; 2 -> 1_000f; 3 -> -1_000f; 4 -> Float.NaN; else -> Float.POSITIVE_INFINITY } }
        val stage = SpatialSoundstage(); stage.processStereo(ex, frames, sampleRate, 1f, 1f)
        for (i in ex.indices) { val s = ex[i]; assertTrue("sample $i must be finite, was $s", s.isFinite()); assertTrue("sample $i must stay strictly below 1.0, was $s", abs(s) < 1f) }
        assertEquals(0.5, stage.softLimit(0.5), 1e-9); assertEquals(-0.89, stage.softLimit(-0.89), 1e-9); assertTrue(stage.softLimit(2.0) in 0.891..0.999); assertTrue(stage.softLimit(100.0) < 1.0)
    }
    @Test fun `reset clears internal filter state cleanly with no ringing tail`() {
        val stage = SpatialSoundstage(); stage.processStereo(stereoTone(70.0, 0.8, -0.8, 2_048), 2_048, sampleRate, 1f, 1f); stage.reset()
        val silence = FloatArray(512 * 2); stage.processStereo(silence, 512, sampleRate, 1f, 1f); assertTrue("silence after reset must remain exact zero", silence.all { it == 0f })
    }
    @Test fun `low sample rate disables high-shelf near Nyquist without instability`() {
        val lowRate = 16_000; val frames = lowRate / 2; val input = stereoTone(500.0, 0.4, 0.2, frames, lowRate)
        SpatialSoundstage().processStereo(input, frames, lowRate, 0.8f, 1f); assertTrue(input.all { it.isFinite() && abs(it) < 1f })
    }
}

class AudioSpectrumTapTest {
    private val sampleRate = 48_000
    private fun sineFloat(hz: Double, amp: Float, frames: Int, ch: Int = 2) = sineFrames(hz, amp.toDouble(), sampleRate, ch, frames)
    private fun sinePcm16(hz: Double, amp: Float, frames: Int, ch: Int = 2) =
        ShortArray(frames * ch) { i -> (amp * sin(2.0 * PI * hz * (i / ch) / sampleRate) * 32_767.0).roundToInt().coerceIn(-32_768, 32_767).toShort() }
    private fun assertBounded(f: SpectrumFrame, expectedBands: Int = AudioSpectrumTap.DEFAULT_BAND_COUNT) {
        assertEquals(expectedBands, f.bands.size)
        f.bands.forEachIndexed { i, v -> assertTrue("band[$i] must be finite and in 0..1, was $v", v.isFinite() && v in 0f..1f) }
        assertTrue("bass must be in 0..1, was ${f.bass}", f.bass.isFinite() && f.bass in 0f..1f); assertTrue("mid must be in 0..1, was ${f.mid}", f.mid.isFinite() && f.mid in 0f..1f)
        assertTrue("treble must be in 0..1, was ${f.treble}", f.treble.isFinite() && f.treble in 0f..1f); assertTrue("rms must be in 0..1, was ${f.rms}", f.rms.isFinite() && f.rms in 0f..1f)
    }
    @Test fun `silence produces exact zero RMS, bands, bass, mid, and treble`() {
        val tap = AudioSpectrumTap(); val fs = FloatArray(1_024 * 2); tap.feedFloat(fs, fs.size, 2, sampleRate)
        val f = tap.spectrum.value; assertBounded(f); assertEquals(0f, f.rms, 0f); assertEquals(0f, f.bass, 0f); assertEquals(0f, f.mid, 0f); assertEquals(0f, f.treble, 0f); assertTrue(f.bands.all { it == 0f })
        val ps = ShortArray(1_024 * 2); tap.feedPcm16(ps, ps.size, 2, sampleRate); assertEquals(0f, tap.spectrum.value.rms, 0f); assertTrue(tap.spectrum.value.bands.all { it == 0f })
    }
    @Test fun `pure 100 Hz sine wave excites bass far above treble for float and pcm16`() {
        val ft = AudioSpectrumTap(); val lf = sineFloat(100.0, 0.8f, 2_048); ft.feedFloat(lf, lf.size, 2, sampleRate); val f = ft.spectrum.value; assertBounded(f)
        assertTrue("100 Hz bass (${f.bass}) must exceed treble (${f.treble})", f.bass > f.treble + 0.4f); assertTrue("100 Hz bass (${f.bass}) must be strongly excited", f.bass > 0.5f); assertTrue("100 Hz rms (${f.rms}) must be positive", f.rms > 0.4f)
        val pt = AudioSpectrumTap(); val lp = sinePcm16(100.0, 0.8f, 2_048); pt.feedPcm16(lp, lp.size, 2, sampleRate); val pf = pt.spectrum.value; assertBounded(pf)
        assertTrue("PCM16 100 Hz bass (${pf.bass}) must exceed treble (${pf.treble})", pf.bass > pf.treble + 0.4f)
    }
    @Test fun `pure 6000 Hz sine wave excites treble far above bass`() {
        val tap = AudioSpectrumTap(); val h = sineFloat(6_000.0, 0.8f, 2_048); tap.feedFloat(h, h.size, 2, sampleRate); val f = tap.spectrum.value; assertBounded(f)
        assertTrue("6000 Hz treble (${f.treble}) must exceed bass (${f.bass})", f.treble > f.bass + 0.25f); assertTrue("6000 Hz bass (${f.bass}) should remain near zero", f.bass < 0.05f); assertTrue("6000 Hz rms (${f.rms}) must be positive", f.rms > 0.4f)
    }
    @Test fun `pure 1000 Hz sine wave excites mid above bass and treble`() {
        val tap = AudioSpectrumTap(); val m = sineFloat(1_000.0, 0.8f, 2_048, 1); tap.feedFloat(m, m.size, 1, sampleRate); val f = tap.spectrum.value; assertBounded(f)
        assertTrue("1000 Hz mid (${f.mid}) should exceed bass (${f.bass})", f.mid > f.bass); assertTrue("1000 Hz mid (${f.mid}) should exceed treble (${f.treble})", f.mid > f.treble)
    }
    @Test fun `attack rises rapidly and release decays smoothly on silence`() {
        val tap = AudioSpectrumTap(); val b = sineFloat(1_000.0, 0.9f, AudioSpectrumTap.FFT_SIZE, 1); tap.feedFloat(b, b.size, 1, sampleRate)
        val after = tap.spectrum.value; assertTrue("fast attack should lift rms immediately, was ${after.rms}", after.rms > 0.35f)
        val sil = FloatArray(AudioSpectrumTap.FFT_SIZE); tap.feedFloat(sil, sil.size, 1, sampleRate); val d1 = tap.spectrum.value.rms; tap.feedFloat(sil, sil.size, 1, sampleRate); val d2 = tap.spectrum.value.rms
        assertTrue("release should decay smoothly, not snap to zero ($d1)", d1 in 0.05f..after.rms); assertTrue("second decay step ($d2) should be strictly below first ($d1)", d2 < d1)
    }
    @Test fun `extreme amplitudes and non-finite samples stay bounded in 0 to 1 with no NaN or Inf`() {
        val tap = AudioSpectrumTap(); val dirty = FloatArray(1_024 * 2) { i -> when (i % 5) { 0 -> 500f; 1 -> -500f; 2 -> Float.NaN; 3 -> Float.POSITIVE_INFINITY; else -> Float.NEGATIVE_INFINITY } }
        tap.feedFloat(dirty, dirty.size, 2, sampleRate); assertBounded(tap.spectrum.value)
    }
    @Test fun `reset clears internal buffers and publishes silent frame`() {
        val tap = AudioSpectrumTap(); val t = sineFloat(200.0, 0.9f, 1_024); tap.feedFloat(t, t.size, 2, sampleRate); assertTrue(tap.spectrum.value.rms > 0f); tap.reset()
        val f = tap.spectrum.value; assertBounded(f); assertEquals(0f, f.rms, 0f); assertEquals(0f, f.bass, 0f); assertEquals(0f, f.mid, 0f); assertEquals(0f, f.treble, 0f); assertTrue(f.bands.all { it == 0f })
    }
    @Test fun `accumulates partial chunks across calls and supports custom band counts`() {
        val tap = AudioSpectrumTap(bandCount = 12); val tone = sineFloat(6_000.0, 0.8f, 512, 1); var offset = 0
        while (offset < tone.size) { val chunk = tone.copyOfRange(offset, offset + 64); tap.feedFloat(chunk, chunk.size, 1, sampleRate); offset += 64 }
        val f = tap.spectrum.value; assertBounded(f, 12); assertTrue("partial-chunk accumulation should detect 6 kHz treble", f.treble > f.bass)
        for (bands in listOf(1, 2)) { val small = AudioSpectrumTap(bandCount = bands); small.feedFloat(tone, tone.size, 1, sampleRate); assertBounded(small.spectrum.value, bands) }
    }
}

@OptIn(UnstableApi::class)
class AudioSignalPathTest {
    @Test fun `pure bypass skips eq and spatial dsp bit for bit`() {
        val processor = SoundAudioProcessor(LoudnessLeveller().apply { enabled = true; targetLufs = -18f }, Equaliser().apply { settings = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST) }, SpatialSoundstage())
            .apply { spatialWidth = 0.8f; bassWarmth = 0.7f; pureBypass = true }
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)); processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val (input, expected) = stereoPcmBuffer(256, 48_000, 440.0, 0.4, 660.0, 0.3); processor.queueInput(input); val out = processor.getOutput()
        assertArrayEquals(expected, FloatArray(expected.size) { out.getFloat() }, 0f); assertEquals(0f, processor.outputGainDb, 0f); assertEquals(48_000, processor.lastSampleRateHz); assertTrue(processor.lastIsFloat)
    }
    @Test fun `signal path builder reports honest dsp, pure bypass, and bluetooth verdicts`() {
        val eqSettings = SitaraSettings(normalisation = true, equaliser = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST).withSpatialWidth(0.5f), pureBypass = false)
        val dspPath = AudioSignalPathBuilder.build(StreamFormat("OPUS", 160), eqSettings, 48_000, 2, isFloat = true, outputGainDb = -1.2f)
        assertEquals(5, dspPath.nodes.size); assertEquals(BitExactVerdict.DSP_ACTIVE, dspPath.verdict); assertEquals("DSP", dspPath.compactBadge)
        dspPath.nodes.first { it.kind == SignalNodeKind.DSP }.let { assertTrue(it.activeBadges.contains("10-Band EQ")); assertTrue(it.activeBadges.any { b -> b.startsWith("Spatial") }) }
        val purePath = AudioSignalPathBuilder.build(StreamFormat("FLAC", 960), eqSettings.copy(pureBypass = true), 96_000, 2, isFloat = true, outputGainDb = -1.2f, isLocal = true)
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, purePath.verdict); assertEquals("PURE", purePath.compactBadge); assertEquals(0f, purePath.outputGainDb, 0f)
        assertEquals(SignalNodeStatus.BYPASSED, purePath.nodes.first { it.kind == SignalNodeKind.DSP }.status)
        assertEquals(BitExactVerdict.LOSSY_TRANSPORT, AudioSignalPathBuilder.build(StreamFormat("FLAC", 960), eqSettings.copy(pureBypass = true), bluetoothOutput = true).verdict)
        val usbDacLocal = AudioSignalPathBuilder.build(StreamFormat("FLAC", 1411), SitaraSettings(normalisation = false, pureBypass = false), 96_000, 2, isFloat = true, isLocal = true, outputRoute = AudioOutputRoute.USB_DAC, bitExactHardware = true)
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, usbDacLocal.verdict); assertEquals(AudioOutputRoute.USB_DAC, usbDacLocal.outputRoute); assertTrue(usbDacLocal.bitExactHardware)
        usbDacLocal.nodes.first { it.kind == SignalNodeKind.OUTPUT }.let { assertEquals("USB DAC · Direct PCM", it.detail); assertEquals(SignalNodeStatus.PURE, it.status) }
        val ytUsb = AudioSignalPathBuilder.build(StreamFormat("OPUS", 160), SitaraSettings(normalisation = false, pureBypass = true), 48_000, isLocal = false, outputRoute = AudioOutputRoute.USB_DAC, bitExactHardware = true)
        assertEquals(BitExactVerdict.PURE_PASSTHROUGH, ytUsb.verdict); assertEquals(SignalNodeStatus.PROCESSED, ytUsb.nodes.first { it.kind == SignalNodeKind.SOURCE }.status)
        assertTrue(!ytUsb.nodes.first { it.kind == SignalNodeKind.OUTPUT }.detail.contains("Direct PCM")); assertTrue(!ytUsb.bitExactHardware)
        val ldac = AudioSignalPathBuilder.build(StreamFormat("FLAC", 960), SitaraSettings(normalisation = false, pureBypass = true), isLocal = true, outputRoute = AudioOutputRoute.BLUETOOTH_LDAC, bitExactHardware = true)
        assertEquals(BitExactVerdict.LOSSY_TRANSPORT, ldac.verdict); assertEquals(AudioOutputRoute.BLUETOOTH_LDAC, ldac.outputRoute)
        assertTrue(ldac.nodes.first { it.kind == SignalNodeKind.OUTPUT }.detail.contains("LDAC")); assertTrue(!ldac.bitExactHardware)
    }
}

@OptIn(UnstableApi::class)
class SoundPipelineAndSmartFlowTest {
    @Test fun `sound processor feeds spectrum tap only when subscribed and applies spatial width`() = runTest {
        val tap = AudioSpectrumTap(); val processor = SoundAudioProcessor(LoudnessLeveller().apply { enabled = false }, Equaliser(), SpatialSoundstage(), tap)
        processor.configure(AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)); processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        assertFalse(tap.hasSubscribers); processor.queueInput(stereoPcmBuffer(512, 48_000, 440.0, 0.5, 440.0, 0.2).first); assertEquals(0f, tap.spectrum.value.rms, 1e-6f)
        val collector = tap.spectrum.launchIn(backgroundScope); testScheduler.runCurrent(); assertTrue(tap.hasSubscribers)
        processor.spatialWidth = 0.7f; processor.bassWarmth = 0.4f; processor.queueInput(stereoPcmBuffer(512, 48_000, 440.0, 0.5, 440.0, 0.2).first)
        assertTrue(processor.getOutput().remaining() > 0); assertTrue(tap.spectrum.value.rms > 0.05f); collector.cancel()
    }
    @Test fun `queue state reorders upcoming tracks by SmartQueueDj while preserving current track and uids`() {
        fun tr(id: String) = testTrack(id, durationMs = 180_000L, artwork = Artwork(listOf(0xFF1A1A2E.toInt())))
        val (t0, t1, t2, t3) = listOf("t0", "t1", "t2", "t3").map(::tr); val initial = QueueState().setQueue(listOf(t0, t1, t2, t3), 0)
        val originalUids = initial.entries.associate { it.track.id to it.uid }
        val ordered = SmartQueueDj.smoothOrder(TrackTempo(t0, 120f), listOf(TrackTempo(t1, 165f), TrackTempo(t2, 122f), TrackTempo(t3, 126f)))
        assertEquals(listOf("t2", "t3", "t1"), ordered.map { it.id })
        val next = initial.reorderUpNext(ordered)
        assertEquals("t0", next.current?.id); assertEquals(listOf("t2", "t3", "t1"), next.upNext.map { it.id }); assertEquals(originalUids, next.entries.associate { it.track.id to it.uid })
    }
}
