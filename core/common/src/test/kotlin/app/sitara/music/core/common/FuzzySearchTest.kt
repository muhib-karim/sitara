package app.sitara.music.core.common

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FuzzySearchTest {
    private data class Song(val id: Int, val title: String, val artist: String, val album: String)

    @Test
    fun `normalizes diacritics, case and whitespace while preserving non-Latin scripts`() {
        assertEquals("cafe", FuzzySearch.normalize("Café"))
        assertEquals("bjork", FuzzySearch.normalize("Björk"))
        assertEquals("sigur ros", FuzzySearch.normalize("  Sigur   Rós \t\n "))
        assertEquals("senorita", FuzzySearch.normalize("Señorita"))
        assertEquals("beyonce", FuzzySearch.normalize("BEYONCÉ"))
        assertEquals("", FuzzySearch.normalize("   \t  "))
        // Non-Latin vowel matras (Bangla/Devanagari) must not be stripped.
        assertEquals("আমার সোনার বাংলা", FuzzySearch.normalize("আমার   সোনার বাংলা"))
        assertEquals("सितारा", FuzzySearch.normalize("  सितारा "))
    }

    @Test
    fun `returns zero for empty queries, empty candidates and non-matches`() {
        assertEquals(0, FuzzySearch.score("", "Sitara"))
        assertEquals(0, FuzzySearch.score("   ", "Sitara"))
        assertEquals(0, FuzzySearch.score("star", ""))
        assertEquals(0, FuzzySearch.score("xyz", "Sitara"))
        assertEquals(0, FuzzySearch.score("abc", "cba"))
    }

    @Test
    fun `strictly ranks exact over prefix over word-boundary over substring over multi-token over subsequence`() {
        val exact = FuzzySearch.score("dark moon", "dark moon")
        val prefix = FuzzySearch.score("dark moon", "dark moon rising")
        val wordBoundary = FuzzySearch.score("dark moon", "under the dark moon")
        val substring = FuzzySearch.score("dark moon", "adark moonrise")
        val multiToken = FuzzySearch.score("dark moon", "moon in the dark")
        val subsequence = FuzzySearch.score("dark moon", "d_a_r_k_x_m_o_o_n")

        assertTrue(exact > prefix, "exact ($exact) should beat prefix ($prefix)")
        assertTrue(prefix > wordBoundary, "prefix ($prefix) should beat word-boundary ($wordBoundary)")
        assertTrue(wordBoundary > substring, "word-boundary ($wordBoundary) should beat substring ($substring)")
        assertTrue(substring > multiToken, "substring ($substring) should beat multi-token ($multiToken)")
        assertTrue(multiToken > subsequence, "multi-token ($multiToken) should beat subsequence ($subsequence)")
        assertTrue(subsequence > 0, "subsequence ($subsequence) should be positive")
    }

    @Test
    fun `applies gap penalty to ordered subsequences so tighter matches win`() {
        val tight = FuzzySearch.score("str", "star")
        val medium = FuzzySearch.score("str", "sitara")
        val wide = FuzzySearch.score("str", "s________t________r")

        assertTrue(tight > medium, "tight ($tight) should beat medium ($medium)")
        assertTrue(medium > wide, "medium ($medium) should beat wide ($wide)")
        assertTrue(wide > 0, "wide ($wide) should stay positive")
    }

    @Test
    fun `matches accented artists and titles with plain ASCII queries`() {
        assertTrue(FuzzySearch.score("sigur ros", "Sigur Rós") == FuzzySearch.score("Sigur Rós", "Sigur Rós"))
        assertTrue(FuzzySearch.score("beyonce", "Beyoncé") > 9_000)
        assertTrue(FuzzySearch.score("cafe del mar", "Café del Mar") > 9_000)
    }

    @Test
    fun `ranks primary field higher than secondary fields and preserves stable tie-breaking`() {
        val songs = listOf(
            Song(1, "Fix You", "Starlight", "X&Y"),
            Song(2, "Starlight", "Muse", "Black Holes"),
            Song(3, "Yellow", "Coldplay", "Starlight Edition"),
            Song(4, "Starlight", "Dave", "Single"),
        )

        val ranked = FuzzySearch.rank("starlight", songs) { listOf(it.title, it.artist, it.album) }

        assertEquals(listOf(2, 4, 1, 3), ranked.map { it.item.id })
        // Songs 2 and 4 both have exact title match -> equal score, stable original order (2 before 4).
        assertEquals(ranked[0].score, ranked[1].score)
        assertTrue(ranked[0].score > ranked[2].score)
        assertTrue(ranked[2].score > ranked[3].score)
    }

    @Test
    fun `supports multi-token queries spanning title and artist fields`() {
        val songs = listOf(
            Song(1, "Yellow", "Coldplay", "Parachutes"),
            Song(2, "Yellow Submarine", "The Beatles", "Revolver"),
            Song(3, "Clocks", "Coldplay", "A Rush of Blood"),
        )

        val ranked = FuzzySearch.rank("coldplay yellow", songs) { listOf(it.title, it.artist, it.album) }

        assertEquals(listOf(1), ranked.map { it.item.id })
        assertTrue(ranked.single().score > 0)
    }

    @Test
    fun `respects limit parameter and handles empty or non-positive limits`() {
        val songs = (1..20).map { Song(it, "Song $it", "Artist", "Album") }

        val top5 = FuzzySearch.rank("song", songs, limit = 5) { listOf(it.title, it.artist) }
        assertEquals(5, top5.size)

        assertEquals(emptyList<ScoredMatch<Song>>(), FuzzySearch.rank("song", songs, limit = 0) { listOf(it.title) })
        assertEquals(emptyList<ScoredMatch<Song>>(), FuzzySearch.rank("   ", songs, limit = 10) { listOf(it.title) })
    }

    @Test
    fun `native library index and large list ranking preserve parity and close cleanly`() {
        val large = (0 until 200).map { i ->
            when (i) {
                42 -> Song(42, "Café de Lune", "Sora Takahashi", "Midnight")
                111 -> Song(111, "Starlight Orbit", "Sitara Ensemble", "APEX")
                155 -> Song(155, "Night Echoes", "Starlight", "Vol. 1")
                else -> Song(i, "Track $i Horizon", "Aarav Sen", "Dawn Acoustic")
            }
        }

        NativeLibraryIndex(large) { listOf(it.title, it.artist, it.album) }.use { idx ->
            assertEquals(200, idx.size)
            val hits = idx.search("starlight", limit = 10)
            assertTrue(hits.size >= 2)
            assertEquals(111, hits[0].item.id)
            assertEquals(155, hits[1].item.id)
            assertTrue(hits[0].score > hits[1].score)

            assertEquals(listOf(42), idx.search("cafe", limit = 5).map { it.item.id })
            assertEquals(listOf(111), idx.search("sitara apex", limit = 5).map { it.item.id })
            assertEquals(emptyList<ScoredMatch<Song>>(), idx.search("   ", limit = 5))
            assertEquals(emptyList<ScoredMatch<Song>>(), idx.search("starlight", limit = 0))
            idx.close()
            assertFalse(idx.isNative)
        }

        // Warm and cold FuzzySearch.rank calls on >= 128 items
        FuzzySearch.clearNativeCache()
        val cold = FuzzySearch.rank("starlight", large, limit = 5) { listOf(it.title, it.artist, it.album) }
        val warm = FuzzySearch.rank("starlight", large, limit = 5) { listOf(it.title, it.artist, it.album) }
        assertEquals(cold.map { it.item.id }, warm.map { it.item.id })
        assertEquals(111, warm.first().item.id)
        FuzzySearch.clearNativeCache()
    }

    @Test
    fun `packRecordsUtf8 sanitizes control delimiters and preserves indices`() {
        val songs = listOf(
            Song(1, "A\u001EB", "C\u001FD", "Album"),
            Song(2, "Two", "Artist", "Alb"),
        )
        val packed = FuzzySearch.packRecordsUtf8(songs) { listOf(it.title, it.artist, it.album, "Extra") }
            .toString(Charsets.UTF_8)
        val records = packed.split('\u001E')
        assertEquals(2, records.size)
        assertEquals(listOf("A B", "C D", "Album Extra"), records[0].split('\u001F'))
        assertEquals(listOf("Two", "Artist", "Alb Extra"), records[1].split('\u001F'))
    }
}
