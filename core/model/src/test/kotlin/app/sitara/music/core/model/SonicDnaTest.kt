package app.sitara.music.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SonicDnaTest {
    private fun track(id: String, artist: String) = Track(id, "Song $id", artist, "Album", 200_000L, Artwork(listOf(0)))

    @Test
    fun `empty listening stats produce fresh canvas archetype`() {
        val empty = ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })
        val dna = computeSonicDna(empty)
        assertEquals("Fresh Canvas", dna.archetype)
        assertEquals("Uncharted", dna.chronotype)
        assertEquals("Studio Flat", dna.soundSignature)
        assertEquals(0, dna.diversityScore)
    }

    @Test
    fun `late night studio flat listener becomes midnight audiophile`() {
        val hours = MutableList(24) { 0L }.apply { set(23, 3_600_000L) }
        val songs = listOf(SongTotal(track("1", "Artist A"), 10, 2_000_000L, 1_000L))
        val artists = listOf(ArtistTotal("Artist A", "a1", Artwork(listOf(0)), 10, 2_000_000L))
        val stats = ListeningStats(10, 2_000_000L, songs, artists, emptyList(), hours)

        val dna = computeSonicDna(stats, EqualiserSettings(enabled = false))

        assertEquals("Midnight Audiophile", dna.archetype)
        assertEquals("Night Owl", dna.chronotype)
        assertEquals("11 PM", dna.peakHourLabel)
        assertEquals(100, dna.topArtistSharePct)
    }

    @Test
    fun `bass boosted eq identifies bass architect and spatial stage identifies soundstage voyager`() {
        val hours = MutableList(24) { 0L }.apply { set(14, 1_800_000L) }
        val songs = (1..6).map { SongTotal(track("$it", "Artist $it"), 3, 600_000L, 1_000L) }
        val artists = (1..5).map { ArtistTotal("Artist $it", "a$it", Artwork(listOf(0)), 3, 600_000L) }
        val stats = ListeningStats(18, 3_600_000L, songs, artists, emptyList(), hours)

        val bassDna = computeSonicDna(stats, EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST))
        assertEquals("Bass Architect", bassDna.archetype)
        assertEquals("Bass-Sculpted", bassDna.soundSignature)

        val spatialDna = computeSonicDna(stats, EqualiserSettings().withSpatialWidth(0.6f))
        assertEquals("Soundstage Voyager", spatialDna.archetype)
        assertEquals("Spatial Stage", spatialDna.soundSignature)
        assertTrue(spatialDna.diversityScore >= 70)
    }
}
