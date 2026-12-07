package app.sitara.music.core.player

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartQueueDjTest {
    private fun track(id: String): Track = Track(
        id = id,
        title = "Track $id",
        artist = "Artist",
        album = "Album",
        durationMs = 210_000L,
        artwork = Artwork(listOf(0xFF1A1A2E.toInt())),
    )

    private fun entry(id: String, bpm: Float?): TrackTempo = TrackTempo(track(id), bpm)

    @Test
    fun `preserves every track exactly once with no drops or duplicates`() {
        val current = entry("cur", 120f)
        val duplicateTrack = track("dup")
        val upcoming = listOf(
            entry("a", 85f),
            TrackTempo(duplicateTrack, 124f),
            entry("b", null),
            entry("c", 140f),
            TrackTempo(duplicateTrack, 124f),
            entry("d", 70f),
            entry("e", null),
        )

        val ordered = SmartQueueDj.smoothOrder(current, upcoming)

        assertEquals(upcoming.size, ordered.size)
        assertEquals(upcoming.map { it.track.id }.sorted(), ordered.map { it.id }.sorted())
        assertEquals(2, ordered.count { it.id == "dup" })
    }

    @Test
    fun `strictly reduces average BPM jump on a scrambled queue`() {
        val current = entry("cur", 120f)
        val scrambled = listOf(
            entry("t75", 75f),
            entry("t128", 128f),
            entry("t82", 82f),
            entry("t122", 122f),
            entry("t150", 150f),
            entry("t78", 78f),
            entry("t125", 125f),
            entry("t80", 80f),
            entry("t146", 146f),
        )
        val bpmById = scrambled.associate { it.track.id to it.bpm }

        val rawJump = SmartQueueDj.averageTransitionJumpBpm(listOf(current) + scrambled)
        val smoothedTracks = SmartQueueDj.smoothOrder(current, scrambled)
        val smoothedSequence = listOf(current) + smoothedTracks.map { TrackTempo(it, bpmById[it.id]) }
        val smoothedJump = SmartQueueDj.averageTransitionJumpBpm(smoothedSequence)

        assertEquals(scrambled.size, smoothedTracks.size)
        assertTrue(
            "expected smoothed jump ($smoothedJump BPM) to be much lower than scrambled ($rawJump BPM)",
            smoothedJump < rawJump * 0.4f,
        )
    }

    @Test
    fun `recognizes harmonic half-time and double-time compatibility`() {
        assertEquals(0f, SmartQueueDj.tempoDistance(70f, 140f), 1e-5f)
        assertEquals(0f, SmartQueueDj.tempoDistance(140f, 70f), 1e-5f)
        assertEquals(
            SmartQueueDj.tempoDistance(70f, 142f),
            SmartQueueDj.tempoDistance(142f, 70f),
            1e-5f,
        )
        assertTrue(SmartQueueDj.tempoDistance(70f, 140f) < SmartQueueDj.tempoDistance(70f, 102f))

        // Starting at 70 BPM, 140 BPM (double-time) should be chosen ahead of 102 and 105 BPM.
        val ordered = SmartQueueDj.smoothOrder(
            current = entry("cur", 70f),
            upcoming = listOf(
                entry("mid1", 102f),
                entry("double", 140f),
                entry("mid2", 105f),
            ),
        )
        assertEquals("double", ordered.first().id)

        // Direct exact tempo match still wins tie-breaking over double-time match.
        val tieBreak = SmartQueueDj.smoothOrder(
            current = entry("cur", 70f),
            upcoming = listOf(entry("double", 140f), entry("exact", 70f)),
        )
        assertEquals(listOf("exact", "double"), tieBreak.map { it.id })
    }

    @Test
    fun `places unknown-BPM tracks at natural transition bridges without losing any track`() {
        val current = entry("cur", 120f)
        val upcoming = listOf(
            entry("slow1", 90f),
            entry("fast1", 122f),
            entry("bridge", null),
            entry("slow2", 92f),
            entry("fast2", 124f),
        )

        val orderedIds = SmartQueueDj.smoothOrder(current, upcoming).map { it.id }

        assertEquals(5, orderedIds.size)
        assertEquals(listOf("fast1", "fast2", "bridge", "slow2", "slow1"), orderedIds)
    }

    @Test
    fun `handles empty, single, all-unknown, unknown-current, and invalid BPMs gracefully`() {
        val current = entry("cur", 118f)

        assertEquals(emptyList<Track>(), SmartQueueDj.smoothOrder(current, emptyList()))
        assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(emptyList()), 0f)
        assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(listOf(current)), 0f)

        val single = listOf(entry("only", 95f))
        assertEquals(listOf("only"), SmartQueueDj.smoothOrder(current, single).map { it.id })

        val allUnknown = listOf(entry("u1", null), entry("u2", null), entry("u3", null))
        assertEquals(listOf("u1", "u2", "u3"), SmartQueueDj.smoothOrder(current, allUnknown).map { it.id })
        assertEquals(0f, SmartQueueDj.averageTransitionJumpBpm(allUnknown), 0f)

        // Unknown current BPM still orders known tracks smoothly from the first known track.
        val fromUnknownCurrent = SmartQueueDj.smoothOrder(
            current = entry("cur", null),
            upcoming = listOf(entry("a", 100f), entry("b", 140f), entry("c", 104f)),
        )
        assertEquals(listOf("a", "c", "b"), fromUnknownCurrent.map { it.id })

        // Non-positive or NaN BPM values are treated safely as unknown.
        val withInvalid = listOf(
            entry("neg", -10f),
            entry("zero", 0f),
            entry("nan", Float.NaN),
            entry("valid1", 120f),
            entry("valid2", 122f),
        )
        val safeOrder = SmartQueueDj.smoothOrder(current, withInvalid)
        assertEquals(5, safeOrder.size)
        assertTrue(SmartQueueDj.averageTransitionJumpBpm(withInvalid).isFinite())
    }
}
