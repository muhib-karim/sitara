package app.sitara.music.core.data.library

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistMigrationTest {
    @Test fun version11PreservesPlaylistMetadataAndTracksAndCascadesEntries() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "playlist-migration.db"
        context.deleteDatabase(name)
        createDatabaseAt(11, context.getDatabasePath(name)) { old ->
            old.execSQL("INSERT INTO playlists (id, name, created_at, updated_at) VALUES (7, 'Repeated', 123, 456)")
            listOf("a", "b").forEachIndexed { index, id ->
                old.execSQL("INSERT INTO playlist_entries (playlist_id, position, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id, added_at) VALUES (7, $index, '$id', 'Song $id', 'Artist', 'Album', 200000, '1,2', 'https://example.org/$id', 1, 'UC$id', ${789 + index})")
            }
        }
        try {
            val db = Room.databaseBuilder(context, SitaraDatabase::class.java, name).addMigrations(SitaraDatabase.MIGRATION_11_12).allowMainThreadQueries().build()
            try {
                val playlists = RoomPlaylists(db.playlists())
                val restored = playlists.playlist(7).first()!!
                assertEquals(PlaylistEntity(7, "Repeated", 123, 456), db.playlists().playlist(7).first())
                assertEquals(listOf(789L, 790L), db.playlists().entries(7).first().map { it.addedAt })
                assertEquals(listOf("a", "b"), restored.tracks.map { it.id })
                assertTrue(restored.tracks.all { it.explicit && it.artistId == "UC${it.id}" && it.album == "Album" })
                assertEquals(12, db.openHelper.readableDatabase.version)
                assertEquals(2, restored.entryIds.toSet().size)
                assertTrue(restored.entryIds.all { it > 0 })
                playlists.append(7, listOf(restored.tracks.first()))
                assertEquals(listOf("a", "b", "a"), playlists.playlist(7).first()!!.tracks.map { it.id })
                playlists.delete(7)
                assertEquals(0, db.openHelper.readableDatabase.query("SELECT * FROM playlist_entries").use { it.count })
                assertEquals(0, db.openHelper.readableDatabase.query("PRAGMA foreign_key_check").use { it.count })
            } finally { db.close() }
        } finally { context.deleteDatabase(name) }
    }
}
