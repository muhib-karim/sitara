package app.sitara.music.core.data.beats

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.library.RoomLikedSongs
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.core.data.library.createDatabaseAt
import app.sitara.music.core.model.BeatGrid
import app.sitara.music.core.model.RegionBeats
import app.sitara.music.core.model.SongBeats
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SongBeatsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val opened = mutableListOf<SitaraDatabase>()
    private fun inMemory() = Room.inMemoryDatabaseBuilder(context, SitaraDatabase::class.java).allowMainThreadQueries().build().also(opened::add)

    private fun openMigrated(name: String, version: Int, fill: (SQLiteDatabase) -> Unit): SitaraDatabase {
        context.deleteDatabase(name); createDatabaseAt(version, context.getDatabasePath(name), fill)
        return Room.databaseBuilder(context, SitaraDatabase::class.java, name).addMigrations(SitaraDatabase.MIGRATION_11_12).allowMainThreadQueries().build().also(opened::add)
    }

    @After fun close() = opened.forEach(SitaraDatabase::close)

    private val intro = RegionBeats(BeatGrid(126.0, 1_480, 0.8f), -12f, 1_450, 30_000)
    private val outro = RegionBeats(BeatGrid(124.0, 210_321, 0.7f), -10f, 210_000, 239_000)
    private val beatless = RegionBeats(null, -20f, 0, 30_000)

    @Test fun `sides analysed at different times are kept together`() = runTest { SongBeatsRepository(inMemory().songBeats()).let { it.put(SongBeats("a", intro = intro), 1); it.put(SongBeats("a", outro = outro), 1); assertEquals(SongBeats("a", intro, outro), it.get("a", 1)) } }
    @Test fun `a side without a beat stays analysed, with no grid`() = runTest { SongBeatsRepository(inMemory().songBeats()).let { it.put(SongBeats("a", intro = beatless), 1); assertEquals(SongBeats("a", intro = beatless), it.get("a", 1)) } }
    @Test fun `an analysis by another analyser version is not used or merged`() = runTest { SongBeatsRepository(inMemory().songBeats()).let { it.put(SongBeats("a", intro = intro), 1); assertNull(it.get("a", 2)); it.put(SongBeats("a", outro = outro), 2); assertEquals(SongBeats("a", outro = outro), it.get("a", 2)) } }
    @Test fun `a version 9 library opens as version 10 with its songs kept`() = runTest { val db = openMigrated("migration-9-10.db", 9) { it.execSQL("INSERT INTO liked_songs (liked_at, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id) VALUES (1, 'kept', 'Kept song', 'Artist', 'Album', 200000, '1,2', NULL, 0, NULL)") }; assertEquals(listOf("Kept song"), RoomLikedSongs(db.likedSongs()).tracks.first().map { it.title }); SongBeatsRepository(db.songBeats()).let { it.put(SongBeats("kept", intro = intro), 1); assertEquals(intro, it.get("kept", 1)?.intro) } }
    @Test fun `a version 10 library with an unfinished import opens as version 11, the import not marked cut short`() = runTest { openMigrated("migration-10-11.db", 10) { it.execSQL("INSERT INTO import_jobs (id, source_key, name, playlist_id, finished, created_at) VALUES (1, 'spotify:playlist:x', 'Old', NULL, 0, 5)") }.imports().job(1)!!.let { assertEquals("Old", it.name); assertEquals(false, it.truncated) } }
}
