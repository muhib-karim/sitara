package app.sitara.music.feature.library

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrackFactsTest {
    private val art = Artwork(listOf(0))
    private val remote = Track("yt:paper", "Paper Lanterns", "Aster", "Night Garden", 210_000, art)

    @Test
    fun remoteSongShowsItsServiceAndStreamFormat() {
        val facts = trackFacts(remote, source = "YouTube Music", format = StreamFormat("opus", 160))

        assertEquals("Paper Lanterns", facts.title)
        assertEquals("Aster", facts.artist)
        assertEquals("Night Garden", facts.album)
        assertEquals("YouTube Music", facts.source)
        assertEquals("opus · 160 kbps", facts.format)
        assertNull(facts.size)
        assertNull(facts.plays)
        assertNull(facts.lastPlayed)
    }

    @Test
    fun localSongSaysItIsOnThisPhoneAndHasNoFormatOrSize() {
        val local = Track("local:42", "Morning Raga", "Aster", "", 180_000, art)
        val facts = trackFacts(local, source = "On this phone")

        assertEquals("On this phone", facts.source)
        assertNull(facts.format)
        assertNull(facts.size)
        assertNull(facts.album)
    }

    @Test
    fun downloadedSongShowsItsSizeInStorageUnits() {
        assertEquals("820 kB", trackFacts(remote, source = "YouTube Music", sizeBytes = 820_000).size)
        assertEquals("6.2 MB", trackFacts(remote, source = "YouTube Music", sizeBytes = 6_200_000).size)
    }

    @Test
    fun playsAndLastPlayedAreKeptAsWorded() {
        val facts = trackFacts(remote, source = "YouTube Music", plays = "12 plays", lastPlayed = "26 Oct 2026")

        assertEquals("12 plays", facts.plays)
        assertEquals("26 Oct 2026", facts.lastPlayed)
    }

    @Test
    fun unknownValuesAreLeftOutRatherThanShownAsNullOrZero() {
        val unknownFormat = StreamFormat(null, 0)
        val facts = trackFacts(
            remote.copy(album = "  "),
            source = "YouTube Music",
            format = unknownFormat,
            sizeBytes = 0,
            plays = " ",
            lastPlayed = "",
        )

        assertNull(facts.album)
        assertNull(facts.format)
        assertNull(facts.size)
        assertNull(facts.plays)
        assertNull(facts.lastPlayed)
    }

    @Test
    fun lastPlayedIsADateInTheListenersLanguage() {
        val at = ZonedDateTime.of(2026, 10, 26, 4, 27, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli()

        assertEquals("Oct 26, 2026", lastPlayedLabel(at, ZoneId.of("UTC"), Locale.US))
    }
}
