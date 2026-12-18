package app.sitara.music.core.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.SettingsCodec
import app.sitara.music.core.data.library.RoomLikedSongs
import app.sitara.music.core.data.library.RoomLyricsCache
import app.sitara.music.core.data.library.RoomPlayHistory
import app.sitara.music.core.data.library.RoomPlaylists
import app.sitara.music.core.data.library.RoomSavedCollections
import app.sitara.music.core.data.library.RoomSongGain
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryBackupsTest {
    private fun database() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SitaraDatabase::class.java).allowMainThreadQueries().build()
    private val source = database()
    private val target = database()
    private var now = 1_000L
    private val clock = { now++ }
    private val settings = SitaraSettings(darkMode = DarkMode.LIGHT, crossfadeSeconds = 6, recentSearches = listOf("night drive", "lo-fi"))

    @After fun close() { source.close(); target.close() }

    private fun song(n: Int) = Track(if (n % 10 == 0) localTrackId("content://media/external/audio/media/$n") else "id$n", "Song $n", "Artist ${n % 7}", "Album ${n % 13}", 180_000L + n, Artwork(listOf(0xFF9A7BFF.toInt(), -n), "https://example.org/$n.jpg".takeIf { n % 3 != 0 }), n % 5 == 0, "UC${n % 7}".takeIf { n % 2 == 0 })

    private suspend fun refused(text: String): BackupProblem = try {
        LibraryBackups(target.backup()).restore(text)
        throw AssertionError("restored a backup that should have been refused")
    } catch (e: BackupException) {
        e.problem
    }

    private suspend fun fill(db: SitaraDatabase) {
        val liked = RoomLikedSongs(db.likedSongs(), clock); (1..1_000).forEach { liked.setLiked(song(it), true) }
        val playlists = RoomPlaylists(db.playlists(), clock)
        val first = playlists.create("Road trip"); (1..400).reversed().forEach { playlists.add(first, song(it)) }
        val second = playlists.create("Road trip"); (300..600).forEach { playlists.add(second, song(it)) }; playlists.create("Empty for now")
        val history = RoomPlayHistory(db.playHistory()); (1..1_500).forEach { history.record(Listen(song(it % 250 + 1), startedAtMs = 10_000L * it, listenedMs = 30_000L + it)) }
        RoomSongGain(db.songGain()).apply { setTrimDb("id1", -4); setTrimDb("id2", 6) }
        RoomLyricsCache(db.lyricsCache()).apply { choose("id1", "youtube-music"); choose("id3", "lrclib") }
        RoomSavedCollections(db.saved(), clock).apply { setSaved(Album("OLAK5uy_1", "Paper Lanterns", "Orchid Lane", 2024, Artwork(listOf(1, 2), "https://example.org/a.jpg"), emptyList(), "UC1"), true); setSaved(Artist("UC1", "Orchid Lane", Artwork(listOf(3))), true) }
    }

    @Test fun `a 1,000 song library comes back whole, in its order, with its repeats`() = runTest {
        fill(source); val written = LibraryBackups(source.backup(), clock = { 7L }).export(SettingsCodec.encode(settings), appVersion = "0.10.0").text
        val restoredBackup = LibraryBackups(target.backup()).restore(written); val settingsBack = restoredBackup.settings
        assertEquals(SettingsCodec.encode(settings), settingsBack); assertEquals(BackupSummary(likedSongs = 1_000, playlists = 3, plays = 1_500), restoredBackup.summary)
        assertEquals("the restored library writes the very same backup", written, LibraryBackups(target.backup(), clock = { 7L }).export(settingsBack, appVersion = "0.10.0").text)
        assertEquals(RoomLikedSongs(source.likedSongs()).tracks.first(), RoomLikedSongs(target.likedSongs()).tracks.first())
        val restored = RoomPlaylists(target.playlists()).all.first(); assertEquals(listOf("Empty for now", "Road trip", "Road trip"), restored.map { it.name })
        assertEquals((1..400).reversed().map(::song), RoomPlaylists(target.playlists()).playlist(restored.last().id).first()!!.tracks)
        assertEquals(RoomPlayHistory(source.playHistory()).counts.first().toSet(), RoomPlayHistory(target.playHistory()).counts.first().toSet())
        assertEquals(-4, RoomSongGain(target.songGain()).trimDb("id1").first()); assertEquals("youtube-music", RoomLyricsCache(target.lyricsCache()).choice("id1"))
    }
    @Test fun `restore preserves repeated playlist occurrences in source order`() = runTest {
        val playlists = RoomPlaylists(source.playlists(), clock); val id = playlists.create("Repeated"); playlists.add(id, song(1)); playlists.add(id, song(2))
        val json = JSONObject(LibraryBackups(source.backup()).export(emptyMap(), "1.0.0").text)
        val songs = json.getJSONArray("playlists").getJSONObject(0).getJSONArray("songs"); songs.put(JSONObject(songs.getJSONObject(0).toString()).put("addedAt", 2_000))
        for (version in listOf(1, 2)) {
            LibraryBackups(target.backup()).restore(json.put("schemaVersion", version).toString()); val restored = RoomPlaylists(target.playlists())
            assertEquals(listOf(song(1), song(2), song(1)), restored.playlist(restored.all.first().single().id).first()!!.tracks)
            val exported = JSONObject(LibraryBackups(target.backup()).export(emptyMap(), "1.0.0").text); assertEquals(2, exported.getInt("schemaVersion"))
            assertEquals(2_000L, exported.getJSONArray("playlists").getJSONObject(0).getJSONArray("songs").getJSONObject(2).getLong("addedAt"))
        }
    }
    @Test fun `a backup names its format, schema version and the app that wrote it`() = runTest { val j = JSONObject(LibraryBackups(source.backup(), clock = { 7L }).export(emptyMap(), appVersion = "0.10.0").text); assertEquals("sitara-backup", j.getString("format")); assertEquals(LibraryBackups.SCHEMA_VERSION, j.getInt("schemaVersion")); assertEquals("0.10.0", j.getString("appVersion")); assertEquals(7L, j.getLong("createdAt")) }
    @Test fun `a truncated backup is refused and the library is left exactly as it was`() = runTest { fill(source); val w = LibraryBackups(source.backup()).export(emptyMap(), appVersion = "0.10.0").text; RoomLikedSongs(target.likedSongs(), clock).setLiked(song(1), true); assertEquals(BackupProblem.DAMAGED, refused(w.take(w.length / 2))); assertEquals(listOf(song(1)), RoomLikedSongs(target.likedSongs()).tracks.first()); assertEquals(emptyList<Any>(), RoomPlaylists(target.playlists()).all.first()) }
    @Test fun `a song with a missing title anywhere fails the whole backup before anything is written`() = runTest { fill(source); val j = JSONObject(LibraryBackups(source.backup()).export(emptyMap(), appVersion = "0.10.0").text); j.getJSONArray("history").getJSONObject(1_499).getJSONObject("track").remove("title"); RoomLikedSongs(target.likedSongs(), clock).setLiked(song(1), true); assertEquals(BackupProblem.DAMAGED, refused(j.toString())); assertEquals(listOf(song(1)), RoomLikedSongs(target.likedSongs()).tracks.first()) }
    @Test fun `a file that is not a Sitara backup is said to be one`() = runTest { for (text in listOf("""{"playlists": []}""", "#EXTM3U\nsong.mp3", "")) assertEquals(text, BackupProblem.NOT_A_BACKUP, refused(text)) }
    @Test fun `a backup from a newer Sitara is refused rather than half read`() = runTest { assertEquals(BackupProblem.NEWER_VERSION, refused(JSONObject(LibraryBackups(source.backup()).export(emptyMap(), appVersion = "0.10.0").text).put("schemaVersion", LibraryBackups.SCHEMA_VERSION + 1).toString())) }
    @Test fun `restoring replaces the library rather than merging into it`() = runTest { RoomLikedSongs(source.likedSongs(), clock).setLiked(song(2), true); val w = LibraryBackups(source.backup()).export(emptyMap(), appVersion = "0.10.0").text; RoomLikedSongs(target.likedSongs(), clock).setLiked(song(1), true); RoomPlaylists(target.playlists(), clock).create("Only here"); LibraryBackups(target.backup()).restore(w); assertEquals(listOf(song(2)), RoomLikedSongs(target.likedSongs()).tracks.first()); assertEquals(emptyList<Any>(), RoomPlaylists(target.playlists()).all.first()) }
    @Test fun `a backup from an older Sitara restores its plays without time heard and its old settings`() = runTest { val old = """{"format":"sitara-backup","schemaVersion":1,"appVersion":"0.9.4","createdAt":5,"liked":[],"savedAlbums":[],"savedArtists":[],"playlists":[],"songVolume":[],"lyricsSource":[],"history":[{"track":{"id":"id9","title":"Song 9","artist":"Artist 2","album":"Album 9","durationMs":180009,"artworkColors":[1],"explicit":false},"playedAt":900,"listenedMs":null}],"settings":{"theme_mode":"AMOLED"}}"""; val s = LibraryBackups(target.backup()).restore(old).settings; assertTrue("AMOLED carries over to pure black", SettingsCodec.decode(s).pureBlack); assertEquals(listOf("Song 9"), RoomPlayHistory(target.playHistory()).recent(5).first().map { it.title }); assertEquals("plays without time heard stay out of stats", 0, RoomPlayHistory(target.playHistory()).stats(0, ZoneOffset.UTC).first().plays) }
    @Test fun `a song listed twice in a backup returns as two ordered occurrences`() = runTest { val j = JSONObject(LibraryBackups(source.backup()).export(emptyMap(), appVersion = "0.10.0").text); val entry = JSONObject().put("track", JSONObject().put("id", "id1").put("title", "Song 1").put("artist", "A").put("album", "B").put("durationMs", 1).put("artworkColors", JSONArray().put(1)).put("explicit", false)).put("addedAt", 3); j.put("playlists", JSONArray().put(JSONObject().put("name", "Twice").put("createdAt", 1).put("updatedAt", 2).put("songs", JSONArray().put(entry).put(entry)))); LibraryBackups(target.backup()).restore(j.toString()); assertEquals(2, RoomPlaylists(target.playlists()).all.first().single().songCount) }
}
