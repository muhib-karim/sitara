package app.sitara.music.feature.library

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private val libraryArt = Artwork(listOf(0))

class LibraryOrderTest {
    private fun song(id: String, title: String, artistId: String) = Track(id, title, "Artist", "Album", 0, libraryArt, artistId = artistId)
    private val liked = listOf(song("z", "Zephyr", "UCa"), song("a", "apple", "UCb"), song("m", "Moth", "UCa"))
    private val counts = listOf(PlayCount("m", "UCa", lastPlayedAt = 300, plays = 1), PlayCount("a", "UCb", lastPlayedAt = 200, plays = 5), PlayCount("x", "UCb", lastPlayedAt = 100, plays = 1))

    @Test fun songsCanBeOrderedEachOfTheFourWays() { assertEquals(listOf("z", "a", "m"), liked.inOrder(LibrarySort.RECENTLY_ADDED, counts).map { it.id }); assertEquals(listOf("m", "a", "z"), liked.inOrder(LibrarySort.RECENTLY_PLAYED, counts).map { it.id }); assertEquals(listOf("a", "m", "z"), liked.inOrder(LibrarySort.A_TO_Z, counts).map { it.id }); assertEquals(listOf("a", "m", "z"), liked.inOrder(LibrarySort.MOST_PLAYED, counts).map { it.id }) }
    @Test fun songsNeverPlayedKeepTheirOrderAfterThePlayedOnes() { val unplayed = listOf(song("p", "P", "UCc"), song("q", "Q", "UCc")); assertEquals(listOf("m", "p", "q"), (unplayed + liked.last()).inOrder(LibrarySort.RECENTLY_PLAYED, counts).map { it.id }); assertEquals(listOf("m", "p", "q"), (unplayed + liked.last()).inOrder(LibrarySort.MOST_PLAYED, counts).map { it.id }) }
    @Test fun artistsGoByThePlaysOfAllTheirSongs() { val artists = listOf(Artist("UCc", "Calm", libraryArt), Artist("UCa", "Aurora", libraryArt), Artist("UCb", "birch", libraryArt)); assertEquals(listOf("UCc", "UCa", "UCb"), artists.inOrder(LibrarySort.RECENTLY_ADDED, counts).map { it.id }); assertEquals(listOf("UCa", "UCb", "UCc"), artists.inOrder(LibrarySort.RECENTLY_PLAYED, counts).map { it.id }); assertEquals(listOf("UCa", "UCb", "UCc"), artists.inOrder(LibrarySort.A_TO_Z, counts).map { it.id }); assertEquals(listOf("UCb", "UCa", "UCc"), artists.inOrder(LibrarySort.MOST_PLAYED, counts).map { it.id }) }
    @Test fun playlistsAreNewestMadeFirstOrByName() { val playlists = listOf(PlaylistSummary(1, "Road", 3, emptyList()), PlaylistSummary(3, "autumn", 1, emptyList()), PlaylistSummary(2, "Zoo", 2, emptyList())); assertEquals(listOf(3L, 2L, 1L), playlists.inOrder(LibrarySort.RECENTLY_ADDED).map { it.id }); assertEquals(listOf(3L, 1L, 2L), playlists.inOrder(LibrarySort.A_TO_Z).map { it.id }) }
    @Test fun albumsAreNewestSavedFirstOrByTitle() { val albums = listOf(Album("1", "Tides", "A", null, libraryArt, emptyList()), Album("2", "echoes", "B", null, libraryArt, emptyList())); assertEquals(listOf("1", "2"), albums.inOrder(LibrarySort.RECENTLY_ADDED).map { it.id }); assertEquals(listOf("2", "1"), albums.inOrder(LibrarySort.A_TO_Z).map { it.id }) }
    @Test fun eachKindOffersOnlyTheOrdersItCanFollowAndFallsBackToRecentlyAdded() { assertEquals(LibrarySort.entries, LibraryKind.SONGS.sorts); assertEquals(LibrarySort.entries, LibraryKind.ARTISTS.sorts); assertEquals(listOf(LibrarySort.RECENTLY_ADDED, LibrarySort.A_TO_Z), LibraryKind.PLAYLISTS.sorts); assertEquals(listOf(LibrarySort.RECENTLY_ADDED, LibrarySort.A_TO_Z), LibraryKind.ALBUMS.sorts); assertEquals(emptyList<LibrarySort>(), LibraryKind.DOWNLOADS.sorts); assertEquals(LibrarySort.RECENTLY_ADDED, LibraryKind.PLAYLISTS.sortFor(LibrarySort.MOST_PLAYED)); assertEquals(LibrarySort.MOST_PLAYED, LibraryKind.SONGS.sortFor(LibrarySort.MOST_PLAYED)) }
}

class TrackFactsTest {
    private val remote = Track("yt:paper", "Paper Lanterns", "Aster", "Night Garden", 210_000, libraryArt)

    @Test fun remoteSongShowsItsServiceAndStreamFormat() { val f = trackFacts(remote, source = "YouTube Music", format = StreamFormat("opus", 160)); assertEquals("Paper Lanterns", f.title); assertEquals("Aster", f.artist); assertEquals("Night Garden", f.album); assertEquals("YouTube Music", f.source); assertEquals("opus · 160 kbps", f.format); assertNull(f.size); assertNull(f.plays); assertNull(f.lastPlayed) }
    @Test fun localSongSaysItIsOnThisPhoneAndHasNoFormatOrSize() { val f = trackFacts(Track("local:42", "Morning Raga", "Aster", "", 180_000, libraryArt), source = "On this phone"); assertEquals("On this phone", f.source); assertNull(f.format); assertNull(f.size); assertNull(f.album) }
    @Test fun downloadedSongShowsItsSizeInStorageUnits() { assertEquals("820 kB", trackFacts(remote, source = "YouTube Music", sizeBytes = 820_000).size); assertEquals("6.2 MB", trackFacts(remote, source = "YouTube Music", sizeBytes = 6_200_000).size) }
    @Test fun playsAndLastPlayedAreKeptAsWorded() { val f = trackFacts(remote, source = "YouTube Music", plays = "12 plays", lastPlayed = "26 Oct 2026"); assertEquals("12 plays", f.plays); assertEquals("26 Oct 2026", f.lastPlayed) }
    @Test fun unknownValuesAreLeftOutRatherThanShownAsNullOrZero() { val f = trackFacts(remote.copy(album = "  "), source = "YouTube Music", format = StreamFormat(null, 0), sizeBytes = 0, plays = " ", lastPlayed = ""); assertNull(f.album); assertNull(f.format); assertNull(f.size); assertNull(f.plays); assertNull(f.lastPlayed) }
    @Test fun lastPlayedIsADateInTheListenersLanguage() { assertEquals("Oct 26, 2026", lastPlayedLabel(ZonedDateTime.of(2026, 10, 26, 4, 27, 0, 0, ZoneId.of("UTC")).toInstant().toEpochMilli(), ZoneId.of("UTC"), Locale.US)) }
}
