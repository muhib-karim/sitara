package app.sitara.music.core.data.library

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.sitara.music.core.data.backup.BackupDao
import app.sitara.music.core.data.beats.SongBeatsDao
import app.sitara.music.core.data.beats.SongBeatsEntity
import app.sitara.music.core.data.imports.ImportCandidateEntity
import app.sitara.music.core.data.imports.ImportDao
import app.sitara.music.core.data.imports.ImportJobEntity
import app.sitara.music.core.data.imports.ImportRowEntity
import app.sitara.music.core.data.local.LocalDao
import app.sitara.music.core.data.local.LocalFolderEntity
import app.sitara.music.core.data.local.LocalSongEntity
import app.sitara.music.core.data.scrobble.ScrobbleDao
import app.sitara.music.core.data.scrobble.ScrobbleEntity

/** The listener's library, songs on the phone, the saved play queue, cached lyrics and their translations, per-song volume trims, playlist imports, plays waiting to be scrobbled and automix's beat analyses. A schema change bumps [version] and ships a migration; the exported schema is committed. */
@Database(
    entities = [
        LikedSongEntity::class, PlayEntity::class, SavedAlbumEntity::class, SavedArtistEntity::class, PlaylistEntity::class, PlaylistEntryEntity::class,
        QueueEntryEntity::class, QueueStateEntity::class, LyricsCacheEntity::class, LyricsChoiceEntity::class, LyricsTranslationEntity::class, SongGainEntity::class,
        ImportJobEntity::class, ImportRowEntity::class, ImportCandidateEntity::class, ScrobbleEntity::class, LocalSongEntity::class, LocalFolderEntity::class,
        SongBeatsEntity::class,
    ],
    version = 12,
    exportSchema = true,
    // 2 adds the saved play queue and the lyrics cache, 3 per-song volume trims: new tables only. 4 adds each play's time heard (null for older plays) and an index by start; 5 playlist imports, 6 the scrobble outbox (new tables). 7 keys cached lyrics by source as well (old rows become LRCLIB's) with the matched song and licensor, and keeps the source picked per song; 8 keeps lyric translations, 9 the index of songs on the phone and picked folders, 10 automix's beat analyses (new tables), 11 whether an import's source showed only part of its list (a column with a default). 12 migrates playlist membership to generated occurrence IDs manually.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11)],
)
abstract class SitaraDatabase : RoomDatabase() {
    abstract fun likedSongs(): LikedSongsDao

    abstract fun playHistory(): PlayHistoryDao

    abstract fun saved(): SavedDao

    abstract fun playlists(): PlaylistDao

    abstract fun playbackQueue(): PlaybackQueueDao

    abstract fun lyricsCache(): LyricsCacheDao

    abstract fun songGain(): SongGainDao

    abstract fun imports(): ImportDao

    abstract fun scrobbles(): ScrobbleDao

    abstract fun local(): LocalDao

    abstract fun backup(): BackupDao

    abstract fun songBeats(): SongBeatsDao

    companion object {
        /** Rebuild membership as occurrences, preserving every field and cascade to the parent playlist. */
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE playlist_entries_new (
                        entry_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        playlist_id INTEGER NOT NULL, position INTEGER NOT NULL,
                        track_id TEXT NOT NULL, track_title TEXT NOT NULL, track_artist TEXT NOT NULL,
                        track_album TEXT NOT NULL, track_duration_ms INTEGER NOT NULL,
                        track_artwork_colors TEXT NOT NULL, track_artwork_url TEXT,
                        track_explicit INTEGER NOT NULL, track_artist_id TEXT, added_at INTEGER NOT NULL,
                        FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("""
                    INSERT INTO playlist_entries_new (playlist_id, position, track_id, track_title, track_artist,
                        track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit,
                        track_artist_id, added_at)
                    SELECT playlist_id, position, track_id, track_title, track_artist, track_album,
                        track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit,
                        track_artist_id, added_at FROM playlist_entries ORDER BY playlist_id, position
                """.trimIndent())
                db.execSQL("DROP TABLE playlist_entries")
                db.execSQL("ALTER TABLE playlist_entries_new RENAME TO playlist_entries")
                db.execSQL("CREATE INDEX index_playlist_entries_playlist_id_position ON playlist_entries (playlist_id, position)")
            }
        }

        fun open(context: Context): SitaraDatabase = Room.databaseBuilder(context, SitaraDatabase::class.java, "sitara.db").addMigrations(MIGRATION_11_12).build()
    }
}
