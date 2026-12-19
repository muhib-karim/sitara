package app.sitara.music.core.data.library

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.Track
import java.io.File
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

internal fun createDatabaseAt(version: Int, file: File, fill: (SQLiteDatabase) -> Unit) {
    val schema = JSONObject(File("schemas/app.sitara.music.core.data.library.SitaraDatabase/$version.json").readText()).getJSONObject("database")
    file.parentFile?.mkdirs()
    SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
        val entities = schema.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val entity = entities.getJSONObject(i); val table = entity.getString("tableName")
            db.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
            val indices = entity.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
        }
        val setup = schema.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        fill(db); db.version = version
    }
}

internal fun SitaraDatabase.listenedMs(): List<Long?> = openHelper.readableDatabase.query("SELECT listened_ms FROM play_history ORDER BY id").use { rows -> List(rows.count) { rows.moveToNext(); if (rows.isNull(0)) null else rows.getLong(0) } }

private fun inMemoryDb() = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SitaraDatabase::class.java).allowMainThreadQueries().build()

private fun openMigratedDb(context: Context, name: String, version: Int, fill: (SQLiteDatabase) -> Unit): SitaraDatabase {
    context.deleteDatabase(name); createDatabaseAt(version, context.getDatabasePath(name), fill)
    return Room.databaseBuilder(context, SitaraDatabase::class.java, name).addMigrations(SitaraDatabase.MIGRATION_11_12).allowMainThreadQueries().build()
}

private fun libSong(n: Int, c0: Int = 0xFF9A7BFF.toInt(), c1: Int = n) = Track("id$n", "Song $n", "Artist", "Album", 200_000L + n, Artwork(listOf(c0, c1), "https://example.org/$n.jpg"), artistId = "UC$n")

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LibraryStoreTest {
    private val db = inMemoryDb()
    private var now = 1_000L
    private val clock = { now++ }
    private fun song(n: Int) = libSong(n)
    private fun listen(n: Int) = Listen(song(n), startedAtMs = clock(), listenedMs = 40_000)

    @After fun close() = db.close()

    @Test fun `a song survives storage with all its details`() = runTest { val liked = RoomLikedSongs(db.likedSongs(), clock); val odd = song(1).copy(artwork = Artwork(listOf(-1, 0, Int.MIN_VALUE)), explicit = true, artistId = null); liked.setLiked(odd, true); assertEquals(listOf(odd), liked.tracks.first()) }
    @Test fun `liked songs are newest first, once each, and unliking removes them`() = runTest { val liked = RoomLikedSongs(db.likedSongs(), clock); liked.setLiked(song(1), true); liked.setLiked(song(2), true); liked.setLiked(song(1), true); assertEquals(listOf(song(2), song(1)), liked.tracks.first()); assertEquals(setOf("id1", "id2"), liked.ids.first()); liked.setLiked(song(2), false); assertEquals(listOf(song(1)), liked.tracks.first()) }
    @Test fun `history lists each song once by its last play`() = runTest { val h = RoomPlayHistory(db.playHistory()); listOf(1, 2, 3, 2, 4).forEach { h.record(listen(it)) }; assertEquals(listOf(song(4), song(2), song(3), song(1)), h.recent(10).first()); assertEquals(listOf(song(4)), h.recent(1).first()) }
    @Test fun `play counts give each song its plays and when it last played`() = runTest { val h = RoomPlayHistory(db.playHistory()); listOf(1, 2, 1, 3, 1).forEach { h.record(listen(it)) }; assertEquals(setOf(PlayCount("id1", "UC1", lastPlayedAt = 1004, plays = 3), PlayCount("id2", "UC2", 1001, 1), PlayCount("id3", "UC3", 1003, 1)), h.counts.first().toSet()) }
    @Test fun `every play is kept, however long the history grows`() = runTest { val h = RoomPlayHistory(db.playHistory()); repeat(600) { h.record(listen(it % 7)) }; assertEquals(600, h.counts.first().sumOf { it.plays }) }
    @Test fun `stats count the plays since the range began, with each song's latest details`() = runTest { val h = RoomPlayHistory(db.playHistory()); val renamed = song(1).copy(title = "Song 1 (Live)"); h.record(Listen(song(1), 500, 60_000)); h.record(Listen(song(1), 2_000, 30_000)); h.record(Listen(renamed, 3_000, 45_000)); h.record(Listen(song(2), 2_500, 120_000)); h.stats(1_000, ZoneOffset.UTC).first().let { assertEquals("the play at 500 is before the range", 3, it.plays); assertEquals(195_000L, it.listenedMs); assertEquals(listOf(SongTotal(renamed, 2, 75_000, 3_000), SongTotal(song(2), 1, 120_000, 2_500)), it.topSongs); assertEquals(195_000L, it.listenedByHour[0]) } }
    @Test fun `plays kept before time heard was are left out of stats`() = runTest { val h = RoomPlayHistory(db.playHistory()); db.playHistory().insert(PlayEntity(track = song(1).toColumns(), playedAt = 2_000, listenedMs = null)); assertTrue(h.stats(0, ZoneOffset.UTC).first().isEmpty); assertEquals("they still show in Recently played", listOf(song(1)), h.recent(5).first()) }
    @Test fun `clearing the history forgets every play, for Recently played, counts and stats alike`() = runTest { val h = RoomPlayHistory(db.playHistory()); listOf(1, 2, 1).forEach { h.record(listen(it)) }; db.playHistory().insert(PlayEntity(track = song(3).toColumns(), playedAt = 9, listenedMs = null)); h.clear(); assertEquals(emptyList<Track>(), h.recent(10).first()); assertEquals(emptyList<PlayCount>(), h.counts.first()); assertTrue(h.stats(0, ZoneOffset.UTC).first().isEmpty) }
    @Test fun `reporting the same play again updates the time heard and adds no play`() = runTest { val h = RoomPlayHistory(db.playHistory()); val play = Listen(song(1), 5_000, 30_000); h.record(play); h.record(play.copy(listenedMs = 95_000)); h.record(play.copy(startedAtMs = 400_000, listenedMs = 31_000)); assertEquals(listOf(PlayCount("id1", "UC1", lastPlayedAt = 400_000, plays = 2)), h.counts.first()); assertEquals(listOf(95_000L, 31_000L), db.listenedMs()) }
    @Test fun `saved albums and artists keep their details and can be removed`() = runTest { val s = RoomSavedCollections(db.saved(), clock); val album = Album("OLAK1", "Paper Lanterns", "Orchid Lane", null, Artwork(listOf(1, 2), "https://example.org/a.jpg"), emptyList(), "UC1"); val older = Album("MPRE2", "Low Tide", "Orchid Lane", 2024, Artwork(listOf(3)), emptyList()); val artist = Artist("UC1", "Orchid Lane", Artwork(listOf(4), "https://example.org/b.jpg")); s.setSaved(older, true); s.setSaved(album, true); s.setSaved(artist, true); assertEquals(listOf(album, older), s.albums.first()); assertEquals(setOf("OLAK1", "MPRE2"), s.albumIds.first()); assertEquals(listOf(artist), s.artists.first()); assertEquals(setOf("UC1"), s.artistIds.first()); s.setSaved(album, false); s.setSaved(artist, false); assertEquals(listOf(older), s.albums.first()); assertTrue(s.artistIds.first().isEmpty()) }
    @Test fun `a playlist keeps songs in order, once each`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("  Night drive "); assertTrue(p.add(id, song(1))); assertTrue(p.add(id, song(2))); assertFalse(p.add(id, song(1))); p.playlist(id).first()!!.let { assertEquals("Night drive", it.name); assertEquals(listOf(song(1), song(2)), it.tracks) } }
    @Test fun `playlist occurrence rows keep repeated tracks and reorder only the selected occurrence`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Repeated"); p.append(id, listOf(song(1), song(2), song(1))); assertFalse(p.add(id, song(1))); val orig = p.playlist(id).first()!!.entryIds; assertEquals(3, orig.toSet().size); assertEquals(listOf(song(1), song(2), song(1)), p.playlist(id).first()!!.tracks); p.move(id, 2, 1); assertEquals(listOf(song(1), song(1), song(2)), p.playlist(id).first()!!.tracks); assertEquals(listOf(orig[0], orig[2], orig[1]), p.playlist(id).first()!!.entryIds); p.removeEntry(id, p.playlist(id).first()!!.entryIds[1]); p.removeEntry(id, Long.MAX_VALUE); assertEquals(listOf(song(1), song(2)), p.playlist(id).first()!!.tracks); assertEquals(listOf(orig[0], orig[1]), p.playlist(id).first()!!.entryIds); assertEquals(listOf(0, 1), db.playlists().entries(id).first().map { it.position }) }
    @Test fun `removal identities from one snapshot stay correct after earlier removals`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Snapshot"); p.append(id, listOf(song(1), song(2), song(1))); val snap = p.playlist(id).first()!!; p.removeEntry(id, snap.entryIds[0]); p.removeEntry(id, snap.entryIds[0]); p.removeEntry(id, snap.entryIds[1]); p.playlist(id).first()!!.let { assertEquals(listOf(song(1)), it.tracks); assertEquals(listOf(snap.entryIds[2]), it.entryIds) }; assertEquals(listOf(0), db.playlists().entries(id).first().map { it.position }) }
    @Test fun `a song is in a playlist while any playlist holds it`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Night drive"); assertFalse(p.inAnyPlaylist(song(1).id)); p.add(id, song(1)); assertTrue(p.inAnyPlaylist(song(1).id)); p.delete(id); assertFalse(p.inAnyPlaylist(song(1).id)) }
    @Test fun `moving and removing entries keeps positions contiguous`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Mix"); (1..4).forEach { p.add(id, song(it)) }; p.move(id, 0, 2); assertEquals(listOf(2, 3, 1, 4).map(::song), p.playlist(id).first()!!.tracks); p.removeEntry(id, p.playlist(id).first()!!.entryIds[1]); p.add(id, song(5)); assertEquals(listOf(2, 1, 4, 5).map(::song), p.playlist(id).first()!!.tracks); p.move(id, 3, 0); p.move(id, 0, 9); assertEquals(listOf(5, 2, 1, 4).map(::song), p.playlist(id).first()!!.tracks) }
    @Test fun `the library lists playlists by last change with count and covers`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val empty = p.create("Empty"); val mix = p.create("Mix"); p.add(mix, song(1)); p.add(mix, song(2)); assertEquals(listOf(PlaylistSummary(mix, "Mix", 2, listOf(song(1).artwork, song(2).artwork)), PlaylistSummary(empty, "Empty", 0, emptyList())), p.all.first()); p.rename(empty, "Renamed"); assertEquals("Renamed", p.all.first().first().name) }
    @Test fun `a playlist's covers are its first four different ones, in playlist order`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Mix"); listOf(song(1), song(2), song(9).copy(artwork = song(2).artwork), song(3), song(4), song(5)).forEach { p.add(id, it) }; assertEquals(listOf(1, 2, 3, 4).map { song(it).artwork }, p.all.first().single().covers) }
    @Test fun `deleting a playlist deletes its entries`() = runTest { val p = RoomPlaylists(db.playlists(), clock); val id = p.create("Gone"); p.add(id, song(1)); p.delete(id); assertNull(p.playlist(id).first()); assertTrue(p.all.first().isEmpty()); assertEquals(0, db.query("SELECT * FROM playlist_entries", null).use { it.count }) }
    @Test(expected = IllegalArgumentException::class) fun `a playlist needs a name`() = runTest { RoomPlaylists(db.playlists(), clock).create("   ") }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LyricsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<SitaraDatabase>()
    private val name = "migration-6-7.db"
    private fun inMemory() = inMemoryDb().also(opened::add)

    @After fun close() { opened.forEach(SitaraDatabase::close); context.deleteDatabase(name) }

    @Test fun `each source keeps its own answer for a song, with the song it matched and who licensed the lyrics`() = runTest { val s = RoomLyricsCache(inMemory().lyricsCache()); val l = CachedLyrics("[00:01.00]Paper lanterns", "Paper lanterns", 10, LyricsSong("Paper Lanterns", "Orchid Lane", 215_000)); val y = CachedLyrics(null, "Paper lanterns", 20, LyricsSong("Paper Lanterns", "Orchid Lane", 214_000), licensor = "Musixmatch"); s.put("a", "lrclib", l); s.put("a", "youtube-music", y); assertEquals(l, s.get("a", "lrclib")); assertEquals(y, s.get("a", "youtube-music")); assertNull(s.get("b", "lrclib")) }
    @Test fun `forgetting a song's misses drops only the sources that found nothing`() = runTest { val s = RoomLyricsCache(inMemory().lyricsCache()); val found = CachedLyrics(null, "Paper lanterns", 10); s.put("a", "lrclib", CachedLyrics(null, null, 10)); s.put("a", "youtube-music", found); s.put("b", "lrclib", CachedLyrics(null, null, 10)); s.forgetMisses("a"); assertNull(s.get("a", "lrclib")); assertEquals(found, s.get("a", "youtube-music")); assertEquals("other songs keep theirs", CachedLyrics(null, null, 10), s.get("b", "lrclib")) }
    @Test fun `the source picked for a song is kept, and a new pick replaces it`() = runTest { val s = RoomLyricsCache(inMemory().lyricsCache()); assertNull(s.choice("a")); s.choose("a", "youtube-music"); s.choose("a", "lrclib"); s.choose("b", "youtube-music"); assertEquals("lrclib", s.choice("a")); assertEquals("youtube-music", s.choice("b")) }
    @Test fun `a translation is kept per song, source and language, blank lines and all`() = runTest { val s = RoomLyricsCache(inMemory().lyricsCache()); val en = LyricsTranslation(listOf("Paper lanterns", "", "Over the water"), "es", "en"); val bn = LyricsTranslation(listOf("কাগজের লণ্ঠন", "", "জলের উপর"), null, "bn"); s.putTranslation("a", "lrclib", en); s.putTranslation("a", "lrclib", bn); assertEquals(en, s.translation("a", "lrclib", "en")); assertEquals(bn, s.translation("a", "lrclib", "bn")); assertNull(s.translation("a", "youtube-music", "en")) }
    @Test fun `lyrics cached by version 6 open in version 7 as LRCLIB's, with no matched song`() = runTest { val s = RoomLyricsCache(openMigratedDb(context, name, 6) { it.execSQL("INSERT INTO lyrics_cache (track_id, synced, plain, fetched_at) VALUES ('a', '[00:01.00]Paper lanterns', 'Paper lanterns', 10)") }.also(opened::add).lyricsCache()); assertEquals(CachedLyrics("[00:01.00]Paper lanterns", "Paper lanterns", 10), s.get("a", "lrclib")); assertNull(s.get("a", "youtube-music")) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlayHistoryMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val name = "migration-3-4.db"
    private var db: SitaraDatabase? = null

    @After fun close() { db?.close(); context.deleteDatabase(name) }

    @Test fun `a version 3 history opens as version 4 with its plays kept and no time heard for them`() = runTest {
        val opened = openMigratedDb(context, name, 3) { old -> listOf("a" to 100L, "b" to 200L, "a" to 300L).forEach { (id, at) -> old.execSQL("INSERT INTO play_history (played_at, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id) VALUES ($at, '$id', 'Song $id', 'Artist', 'Album', 200000, '1,2', NULL, 0, 'UC$id')") } }.also { db = it }
        val h = RoomPlayHistory(opened.playHistory()); assertEquals(listOf("a", "b"), h.recent(10).first().map { it.id }); assertEquals(mapOf("a" to 2, "b" to 1), h.counts.first().associate { it.trackId to it.plays }); assertEquals("plays from before heard time was kept have none", listOf(null, null, null), opened.listenedMs())
        h.record(Listen(h.recent(1).first().single().copy(id = "c"), 400, 61_000)); assertEquals(listOf(null, null, null, 61_000L), opened.listenedMs())
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaybackStoreTest {
    private val db = inMemoryDb()
    private fun song(n: Int) = libSong(n, n, -n)

    @After fun close() = db.close()

    @Test fun `nothing is saved on a fresh install`() = runTest { assertNull(RoomPlaybackQueue(db.playbackQueue()).load()) }
    @Test fun `a queue comes back as it was saved, including the same song twice`() = runTest { val q = RoomPlaybackQueue(db.playbackQueue()); val s = SavedQueue(listOf(song(1), song(2), song(1)), 2, 61_500, RepeatMode.ALL); q.save(s); assertEquals(s, q.load()) }
    @Test fun `a shuffled queue keeps its unshuffled order`() = runTest { val q = RoomPlaybackQueue(db.playbackQueue()); val s = SavedQueue(listOf(song(3), song(1), song(2)), 0, 0, RepeatMode.OFF, listOf(1, 2, 0)); q.save(s); assertEquals(s, q.load()) }
    @Test fun `saving replaces the previous queue and null clears it`() = runTest { val q = RoomPlaybackQueue(db.playbackQueue()); q.save(SavedQueue(listOf(song(1), song(2), song(3)), 1, 5_000, RepeatMode.ONE)); val shorter = SavedQueue(listOf(song(4)), 0, 0, RepeatMode.OFF); q.save(shorter); assertEquals(shorter, q.load()); q.save(null); assertNull(q.load()) }
    @Test fun `saving the same songs again keeps the new position and current song`() = runTest { val q = RoomPlaybackQueue(db.playbackQueue()); val f = SavedQueue(listOf(song(1), song(2)), 0, 1_000, RepeatMode.OFF); q.save(f); q.save(f.copy(currentIndex = 1, positionMs = 45_000)); assertEquals(f.copy(currentIndex = 1, positionMs = 45_000), q.load()); assertEquals("a fresh store reads the same", f.copy(currentIndex = 1, positionMs = 45_000), RoomPlaybackQueue(db.playbackQueue()).load()) }
    @Test fun `cached lyrics are kept per song, and a later lookup replaces them`() = runTest { val c = RoomLyricsCache(db.lyricsCache()); val miss = CachedLyrics(null, null, 1_000); val hit = CachedLyrics("[00:01.00]Hello", "Hello", 2_000); c.put("id1", "lrclib", miss); assertEquals(miss, c.get("id1", "lrclib")); assertNull(c.get("id2", "lrclib")); c.put("id1", "lrclib", hit); assertEquals(hit, c.get("id1", "lrclib")) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistMigrationTest {
    @Test fun version11PreservesPlaylistMetadataAndTracksAndCascadesEntries() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>(); val name = "playlist-migration.db"
        try {
            val db = openMigratedDb(context, name, 11) { old ->
                old.execSQL("INSERT INTO playlists (id, name, created_at, updated_at) VALUES (7, 'Repeated', 123, 456)")
                listOf("a", "b").forEachIndexed { i, id -> old.execSQL("INSERT INTO playlist_entries (playlist_id, position, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id, added_at) VALUES (7, $i, '$id', 'Song $id', 'Artist', 'Album', 200000, '1,2', 'https://example.org/$id', 1, 'UC$id', ${789 + i})") }
            }
            try {
                val p = RoomPlaylists(db.playlists()); val r = p.playlist(7).first()!!
                assertEquals(PlaylistEntity(7, "Repeated", 123, 456), db.playlists().playlist(7).first()); assertEquals(listOf(789L, 790L), db.playlists().entries(7).first().map { it.addedAt })
                assertEquals(listOf("a", "b"), r.tracks.map { it.id }); assertTrue(r.tracks.all { it.explicit && it.artistId == "UC${it.id}" && it.album == "Album" })
                assertEquals(12, db.openHelper.readableDatabase.version); assertEquals(2, r.entryIds.toSet().size); assertTrue(r.entryIds.all { it > 0 })
                p.append(7, listOf(r.tracks.first())); assertEquals(listOf("a", "b", "a"), p.playlist(7).first()!!.tracks.map { it.id })
                p.delete(7); assertEquals(0, db.openHelper.readableDatabase.query("SELECT * FROM playlist_entries").use { it.count }); assertEquals(0, db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { it.count })
            } finally {
                db.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SongGainStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<SitaraDatabase>()
    private fun inMemory() = inMemoryDb().also(opened::add)

    @After fun close() = opened.forEach(SitaraDatabase::close)

    @Test fun `a song plays at 0 dB until a trim is set, and setting 0 forgets it`() = runTest { val g = RoomSongGain(inMemory().songGain()); assertEquals(0, g.trimDb("a").first()); g.setTrimDb("a", -4); assertEquals(-4, g.trimDb("a").first()); assertEquals("other songs are untouched", 0, g.trimDb("b").first()); g.setTrimDb("a", 0); assertEquals(0, g.trimDb("a").first()) }
    @Test fun `a trim stays within 6 dB either way`() = runTest { val g = RoomSongGain(inMemory().songGain()); g.setTrimDb("a", 9); g.setTrimDb("b", -20); assertEquals(6, g.trimDb("a").first()); assertEquals(-6, g.trimDb("b").first()) }
    @Test fun `a version 2 library opens as version 3 with its songs and lyrics kept`() = runTest { val db = openMigratedDb(context, "migration-2-3.db", 2) { it.execSQL("INSERT INTO liked_songs (liked_at, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id) VALUES (1, 'kept', 'Kept song', 'Artist', 'Album', 200000, '1,2', NULL, 0, NULL)"); it.execSQL("INSERT INTO lyrics_cache (track_id, synced, plain, fetched_at) VALUES ('kept', NULL, 'kept lyrics', 1)") }.also(opened::add); assertEquals(listOf("Kept song"), RoomLikedSongs(db.likedSongs()).tracks.first().map { it.title }); assertEquals("kept lyrics", RoomLyricsCache(db.lyricsCache()).get("kept", "lrclib")?.plain); RoomSongGain(db.songGain()).let { it.setTrimDb("kept", 3); assertEquals(3, it.trimDb("kept").first()) } }
}
