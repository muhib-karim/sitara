package app.sitara.music.core.data.library

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.sitara.music.core.data.backup.BackupDao
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.beats.SongBeatsDao
import app.sitara.music.core.data.beats.SongBeatsEntity
import app.sitara.music.core.data.beats.SongBeatsRepository
import app.sitara.music.core.data.imports.ImportCandidateEntity
import app.sitara.music.core.data.imports.ImportCatalogue
import app.sitara.music.core.data.imports.ImportDao
import app.sitara.music.core.data.imports.ImportJobEntity
import app.sitara.music.core.data.imports.ImportRowEntity
import app.sitara.music.core.data.imports.PlaylistImporter
import app.sitara.music.core.data.local.LocalDao
import app.sitara.music.core.data.local.LocalFolderEntity
import app.sitara.music.core.data.local.LocalSongEntity
import app.sitara.music.core.data.local.localIndex
import app.sitara.music.core.data.scrobble.ScrobbleDao
import app.sitara.music.core.data.scrobble.ScrobbleEntity
import app.sitara.music.core.data.scrobble.ScrobbleOutbox
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SongGain
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

data class TrackColumns(val id: String, val title: String, val artist: String, val album: String, @ColumnInfo(name = "duration_ms") val durationMs: Long, @ColumnInfo(name = "artwork_colors") val artworkColors: String, @ColumnInfo(name = "artwork_url") val artworkUrl: String?, val explicit: Boolean, @ColumnInfo(name = "artist_id") val artistId: String?)

@Entity(tableName = "liked_songs", primaryKeys = ["track_id"])
data class LikedSongEntity(@Embedded(prefix = "track_") val track: TrackColumns, @ColumnInfo(name = "liked_at") val likedAt: Long)

@Entity(tableName = "play_history", indices = [Index("track_id"), Index("played_at")])
data class PlayEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, @Embedded(prefix = "track_") val track: TrackColumns, @ColumnInfo(name = "played_at") val playedAt: Long, @ColumnInfo(name = "listened_ms") val listenedMs: Long?)

@Entity(tableName = "saved_albums")
data class SavedAlbumEntity(@PrimaryKey val id: String, val title: String, val artist: String, val year: Int?, @ColumnInfo(name = "artwork_colors") val artworkColors: String, @ColumnInfo(name = "artwork_url") val artworkUrl: String?, @ColumnInfo(name = "artist_id") val artistId: String?, @ColumnInfo(name = "saved_at") val savedAt: Long)

@Entity(tableName = "saved_artists")
data class SavedArtistEntity(@PrimaryKey val id: String, val name: String, @ColumnInfo(name = "artwork_colors") val artworkColors: String, @ColumnInfo(name = "artwork_url") val artworkUrl: String?, @ColumnInfo(name = "saved_at") val savedAt: Long)

@Entity(tableName = "playlists")
data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, @ColumnInfo(name = "created_at") val createdAt: Long, @ColumnInfo(name = "updated_at") val updatedAt: Long)

@Entity(tableName = "playlist_entries", foreignKeys = [ForeignKey(entity = PlaylistEntity::class, parentColumns = ["id"], childColumns = ["playlist_id"], onDelete = ForeignKey.CASCADE)], indices = [Index("playlist_id", "position")])
data class PlaylistEntryEntity(@ColumnInfo(name = "playlist_id") val playlistId: Long, val position: Int, @Embedded(prefix = "track_") val track: TrackColumns, @ColumnInfo(name = "added_at") val addedAt: Long, @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "entry_id") val entryId: Long = 0)

@Entity(tableName = "queue_entries")
data class QueueEntryEntity(@PrimaryKey val position: Int, @ColumnInfo(name = "original_position") val originalPosition: Int?, @Embedded(prefix = "track_") val track: TrackColumns)

@Entity(tableName = "queue_state")
data class QueueStateEntity(@PrimaryKey val id: Int = 0, @ColumnInfo(name = "current_index") val currentIndex: Int, @ColumnInfo(name = "position_ms") val positionMs: Long, @ColumnInfo(name = "repeat_mode") val repeatMode: String)

@Entity(tableName = "lyrics_cache", primaryKeys = ["track_id", "provider"])
data class LyricsCacheEntity(@ColumnInfo(name = "track_id") val trackId: String, @ColumnInfo(defaultValue = "lrclib") val provider: String, val synced: String?, val plain: String?, @ColumnInfo(name = "fetched_at") val fetchedAt: Long, val title: String?, val artist: String?, @ColumnInfo(name = "duration_ms") val durationMs: Long?, val licensor: String?)

@Entity(tableName = "lyrics_translation", primaryKeys = ["track_id", "provider", "language"])
data class LyricsTranslationEntity(@ColumnInfo(name = "track_id") val trackId: String, val provider: String, val language: String, @ColumnInfo(name = "from_language") val fromLanguage: String?, val lines: String)

@Entity(tableName = "lyrics_choice")
data class LyricsChoiceEntity(@PrimaryKey @ColumnInfo(name = "track_id") val trackId: String, val provider: String)

@Entity(tableName = "song_gain")
data class SongGainEntity(@PrimaryKey @ColumnInfo(name = "track_id") val trackId: String, @ColumnInfo(name = "trim_db") val trimDb: Int)

data class PlaylistSummaryRow(val id: Long, val name: String, @ColumnInfo(name = "song_count") val songCount: Int)
data class PlaylistCoverRow(@ColumnInfo(name = "playlist_id") val playlistId: Long, val colors: String, val url: String?)
data class SongTotalRow(@Embedded(prefix = "track_") val track: TrackColumns, val plays: Int, @ColumnInfo(name = "listened_ms") val listenedMs: Long, @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long)
data class ListenTimeRow(@ColumnInfo(name = "played_at") val playedAt: Long, @ColumnInfo(name = "listened_ms") val listenedMs: Long)
data class PlayCountRow(@ColumnInfo(name = "track_id") val trackId: String, @ColumnInfo(name = "artist_id") val artistId: String?, @ColumnInfo(name = "last_played_at") val lastPlayedAt: Long, val plays: Int)

internal fun encodeColors(colors: List<Int>) = colors.joinToString(",")
internal fun decodeColors(text: String) = text.split(',').map(String::toInt)
internal fun Track.toColumns() = TrackColumns(id, title, artist, album, durationMs, encodeColors(artwork.colors), artwork.imageUrl, explicit, artistId)
internal fun TrackColumns.toTrack() = Track(id, title, artist, album, durationMs, Artwork(decodeColors(artworkColors), artworkUrl), explicit, artistId)
internal fun SavedAlbumEntity.toAlbum() = Album(id, title, artist, year, Artwork(decodeColors(artworkColors), artworkUrl), emptyList(), artistId)
internal fun SavedArtistEntity.toArtist() = Artist(id, name, Artwork(decodeColors(artworkColors), artworkUrl))

@Dao interface LikedSongsDao {
    @Query("SELECT * FROM liked_songs ORDER BY liked_at DESC") fun all(): Flow<List<LikedSongEntity>>
    @Query("SELECT track_id FROM liked_songs") fun ids(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(song: LikedSongEntity)
    @Query("DELETE FROM liked_songs WHERE track_id = :trackId") suspend fun delete(trackId: String)
}

@Dao abstract class PlayHistoryDao {
    @Query("SELECT * FROM play_history WHERE id IN (SELECT MAX(id) FROM play_history GROUP BY track_id) ORDER BY id DESC LIMIT :limit") abstract fun recent(limit: Int): Flow<List<PlayEntity>>
    @Insert abstract suspend fun insert(play: PlayEntity)
    @Query("SELECT track_id, track_artist_id AS artist_id, MAX(played_at) AS last_played_at, COUNT(*) AS plays FROM play_history GROUP BY track_id") abstract fun counts(): Flow<List<PlayCountRow>>
    @Query("SELECT track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id, COUNT(*) AS plays, SUM(listened_ms) AS listened_ms, MAX(played_at) AS last_played_at FROM play_history WHERE listened_ms IS NOT NULL AND played_at >= :since GROUP BY track_id") abstract fun songTotals(since: Long): Flow<List<SongTotalRow>>
    @Query("SELECT played_at, listened_ms FROM play_history WHERE listened_ms IS NOT NULL AND played_at >= :since") abstract fun listenTimes(since: Long): Flow<List<ListenTimeRow>>
    @Query("DELETE FROM play_history") abstract suspend fun clear()
    @Query("UPDATE play_history SET listened_ms = :listenedMs WHERE track_id = :trackId AND played_at = :playedAt") abstract suspend fun updateListened(trackId: String, playedAt: Long, listenedMs: Long?): Int
    @Transaction open suspend fun record(play: PlayEntity) { if (updateListened(play.track.id, play.playedAt, play.listenedMs) == 0) insert(play) }
}

@Dao interface SavedDao {
    @Query("SELECT * FROM saved_albums ORDER BY saved_at DESC") fun albums(): Flow<List<SavedAlbumEntity>>
    @Query("SELECT id FROM saved_albums") fun albumIds(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(album: SavedAlbumEntity)
    @Query("DELETE FROM saved_albums WHERE id = :id") suspend fun deleteAlbum(id: String)
    @Query("SELECT * FROM saved_artists ORDER BY saved_at DESC") fun artists(): Flow<List<SavedArtistEntity>>
    @Query("SELECT id FROM saved_artists") fun artistIds(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(artist: SavedArtistEntity)
    @Query("DELETE FROM saved_artists WHERE id = :id") suspend fun deleteArtist(id: String)
}

@Dao abstract class PlaylistDao {
    @Query("SELECT EXISTS(SELECT 1 FROM playlist_entries WHERE track_id = :trackId)") abstract suspend fun inAnyPlaylist(trackId: String): Boolean
    @Query("SELECT p.id, p.name, (SELECT COUNT(*) FROM playlist_entries e WHERE e.playlist_id = p.id) AS song_count FROM playlists p ORDER BY p.updated_at DESC, p.id DESC") abstract fun summaries(): Flow<List<PlaylistSummaryRow>>
    @Query("SELECT playlist_id, track_artwork_colors AS colors, track_artwork_url AS url FROM playlist_entries ORDER BY playlist_id, position") abstract fun covers(): Flow<List<PlaylistCoverRow>>
    @Query("SELECT * FROM playlists WHERE id = :id") abstract fun playlist(id: Long): Flow<PlaylistEntity?>
    @Query("SELECT * FROM playlist_entries WHERE playlist_id = :id ORDER BY position") abstract fun entries(id: Long): Flow<List<PlaylistEntryEntity>>
    @Insert abstract suspend fun insert(playlist: PlaylistEntity): Long
    @Query("UPDATE playlists SET name = :name, updated_at = :at WHERE id = :id") abstract suspend fun rename(id: Long, name: String, at: Long)
    @Query("DELETE FROM playlists WHERE id = :id") abstract suspend fun delete(id: Long)
    @Query("UPDATE playlists SET updated_at = :at WHERE id = :id") abstract suspend fun touch(id: Long, at: Long)
    @Query("SELECT track_id FROM playlist_entries WHERE playlist_id = :id ORDER BY position") abstract suspend fun trackIds(id: Long): List<String>
    @Query("SELECT entry_id FROM playlist_entries WHERE playlist_id = :id ORDER BY position") abstract suspend fun entryIds(id: Long): List<Long>
    @Insert abstract suspend fun insert(entry: PlaylistEntryEntity): Long
    @Query("DELETE FROM playlist_entries WHERE playlist_id = :id AND entry_id = :entryId") abstract suspend fun deleteEntry(id: Long, entryId: Long)
    @Query("UPDATE playlist_entries SET position = :position WHERE playlist_id = :id AND entry_id = :entryId") abstract suspend fun setPosition(id: Long, entryId: Long, position: Int)
    @Transaction open suspend fun add(id: Long, track: TrackColumns, at: Long): Boolean { val t = trackIds(id); if (track.id in t) return false; insert(PlaylistEntryEntity(id, t.size, track, at)); touch(id, at); return true }
    @Transaction open suspend fun append(id: Long, tracks: List<TrackColumns>, at: Long) { val start = entryIds(id).size; tracks.forEachIndexed { idx, tr -> insert(PlaylistEntryEntity(id, start + idx, tr, at)) }; if (tracks.isNotEmpty()) touch(id, at) }
    @Transaction open suspend fun move(id: Long, from: Int, to: Int, at: Long) { val o = entryIds(id).toMutableList(); if (from !in o.indices || to !in o.indices || from == to) return; o.add(to, o.removeAt(from)); renumber(id, o); touch(id, at) }
    @Transaction open suspend fun removeEntry(id: Long, entryId: Long, at: Long) { val o = entryIds(id).toMutableList(); if (!o.remove(entryId)) return; deleteEntry(id, entryId); renumber(id, o); touch(id, at) }
    private suspend fun renumber(id: Long, order: List<Long>) = order.forEachIndexed { pos, entryId -> setPosition(id, entryId, pos) }
}

@Dao abstract class PlaybackQueueDao {
    @Query("SELECT * FROM queue_entries ORDER BY position") abstract suspend fun entries(): List<QueueEntryEntity>
    @Query("SELECT * FROM queue_state WHERE id = 0") abstract suspend fun state(): QueueStateEntity?
    @Insert abstract suspend fun insertEntries(entries: List<QueueEntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun upsertState(state: QueueStateEntity)
    @Query("DELETE FROM queue_entries") abstract suspend fun clearEntries()
    @Query("DELETE FROM queue_state") abstract suspend fun clearState()
    @Transaction open suspend fun replace(entries: List<QueueEntryEntity>, state: QueueStateEntity?) { clearEntries(); clearState(); if (state != null) { insertEntries(entries); upsertState(state) } }
}

@Dao interface LyricsCacheDao {
    @Query("SELECT * FROM lyrics_cache WHERE track_id = :trackId AND provider = :provider") suspend fun get(trackId: String, provider: String): LyricsCacheEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(entry: LyricsCacheEntity)
    @Query("DELETE FROM lyrics_cache WHERE track_id = :trackId AND synced IS NULL AND plain IS NULL") suspend fun forgetMisses(trackId: String)
    @Query("SELECT provider FROM lyrics_choice WHERE track_id = :trackId") suspend fun choice(trackId: String): String?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun choose(choice: LyricsChoiceEntity)
    @Query("SELECT * FROM lyrics_translation WHERE track_id = :trackId AND provider = :provider AND language = :language") suspend fun translation(trackId: String, provider: String, language: String): LyricsTranslationEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putTranslation(translation: LyricsTranslationEntity)
}

@Dao interface SongGainDao {
    @Query("SELECT trim_db FROM song_gain WHERE track_id = :trackId") fun trimDb(trackId: String): Flow<Int?>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun put(entry: SongGainEntity)
    @Query("DELETE FROM song_gain WHERE track_id = :trackId") suspend fun clear(trackId: String)
}

interface LikedSongsRepository { val tracks: Flow<List<Track>>; val ids: Flow<Set<String>>; suspend fun setLiked(track: Track, liked: Boolean) }
interface PlayHistoryRepository { fun recent(limit: Int): Flow<List<Track>>; val counts: Flow<List<PlayCount>>; fun stats(sinceMs: Long, zone: ZoneId): Flow<ListeningStats>; suspend fun record(listen: Listen); suspend fun clear() }
interface SavedCollectionsRepository { val albums: Flow<List<Album>>; val albumIds: Flow<Set<String>>; val artists: Flow<List<Artist>>; val artistIds: Flow<Set<String>>; suspend fun setSaved(album: Album, saved: Boolean); suspend fun setSaved(artist: Artist, saved: Boolean) }
interface PlaylistRepository { val all: Flow<List<PlaylistSummary>>; fun playlist(id: Long): Flow<UserPlaylist?>; suspend fun create(name: String): Long; suspend fun rename(id: Long, name: String); suspend fun delete(id: Long); suspend fun add(id: Long, track: Track): Boolean; suspend fun move(id: Long, from: Int, to: Int); suspend fun append(id: Long, tracks: List<Track>); suspend fun removeEntry(id: Long, entryId: Long); suspend fun inAnyPlaylist(trackId: String): Boolean }
interface PlaybackQueueRepository { suspend fun load(): SavedQueue?; suspend fun save(queue: SavedQueue?) }
interface LyricsCacheRepository { suspend fun get(trackId: String, provider: String): CachedLyrics?; suspend fun put(trackId: String, provider: String, lyrics: CachedLyrics); suspend fun forgetMisses(trackId: String); suspend fun choice(trackId: String): String?; suspend fun choose(trackId: String, provider: String); suspend fun translation(trackId: String, provider: String, language: String): LyricsTranslation?; suspend fun putTranslation(trackId: String, provider: String, translation: LyricsTranslation) }
interface SongGainRepository { fun trimDb(trackId: String): Flow<Int>; suspend fun setTrimDb(trackId: String, db: Int) }

class RoomLikedSongs(private val dao: LikedSongsDao, private val clock: () -> Long = System::currentTimeMillis) : LikedSongsRepository {
    override val tracks = dao.all().map { r -> r.map { it.track.toTrack() } }; override val ids = dao.ids().map { it.toSet() }
    override suspend fun setLiked(track: Track, liked: Boolean) = if (liked) dao.insert(LikedSongEntity(track.toColumns(), clock())) else dao.delete(track.id)
}
class RoomPlayHistory(private val dao: PlayHistoryDao) : PlayHistoryRepository {
    override fun recent(limit: Int) = dao.recent(limit).map { r -> r.map { it.track.toTrack() } }; override val counts = dao.counts().map { r -> r.map { PlayCount(it.trackId, it.artistId, it.lastPlayedAt, it.plays) } }
    override fun stats(sinceMs: Long, zone: ZoneId) = combine(dao.songTotals(sinceMs), dao.listenTimes(sinceMs)) { s, t -> ListeningStats.of(s.map { SongTotal(it.track.toTrack(), it.plays, it.listenedMs, it.lastPlayedAt) }, t.map { TimedListen(it.playedAt, it.listenedMs) }, zone) }
    override suspend fun record(listen: Listen) = dao.record(PlayEntity(track = listen.track.toColumns(), playedAt = listen.startedAtMs, listenedMs = listen.listenedMs))
    override suspend fun clear() = dao.clear()
}
class RoomSavedCollections(private val dao: SavedDao, private val clock: () -> Long = System::currentTimeMillis) : SavedCollectionsRepository {
    override val albums = dao.albums().map { r -> r.map { it.toAlbum() } }; override val albumIds = dao.albumIds().map { it.toSet() }
    override val artists = dao.artists().map { r -> r.map { it.toArtist() } }; override val artistIds = dao.artistIds().map { it.toSet() }
    override suspend fun setSaved(album: Album, saved: Boolean) = if (!saved) dao.deleteAlbum(album.id) else dao.insert(SavedAlbumEntity(album.id, album.title, album.artist, album.year, encodeColors(album.artwork.colors), album.artwork.imageUrl, album.artistId, clock()))
    override suspend fun setSaved(artist: Artist, saved: Boolean) = if (!saved) dao.deleteArtist(artist.id) else dao.insert(SavedArtistEntity(artist.id, artist.name, encodeColors(artist.artwork.colors), artist.artwork.imageUrl, clock()))
}
class RoomPlaylists(private val dao: PlaylistDao, private val clock: () -> Long = System::currentTimeMillis) : PlaylistRepository {
    override val all = combine(dao.summaries(), dao.covers()) { r, c -> val by = c.groupBy({ it.playlistId }) { Artwork(decodeColors(it.colors), it.url) }; r.map { PlaylistSummary(it.id, it.name, it.songCount, by[it.id].orEmpty().distinct().take(4)) } }
    override fun playlist(id: Long) = combine(dao.playlist(id), dao.entries(id)) { pl, es -> pl?.let { UserPlaylist(it.id, it.name, es.map { e -> e.track.toTrack() }, es.map { e -> e.entryId }) } }
    override suspend fun create(name: String) = clock().let { dao.insert(PlaylistEntity(name = validName(name), createdAt = it, updatedAt = it)) }
    override suspend fun rename(id: Long, name: String) = dao.rename(id, validName(name), clock()); override suspend fun delete(id: Long) = dao.delete(id)
    override suspend fun add(id: Long, track: Track) = dao.add(id, track.toColumns(), clock()); override suspend fun move(id: Long, from: Int, to: Int) = dao.move(id, from, to, clock())
    override suspend fun append(id: Long, tracks: List<Track>) = dao.append(id, tracks.map { it.toColumns() }, clock()); override suspend fun removeEntry(id: Long, entryId: Long) = dao.removeEntry(id, entryId, clock())
    override suspend fun inAnyPlaylist(trackId: String) = dao.inAnyPlaylist(trackId); private fun validName(n: String) = n.trim().also { require(it.isNotEmpty()) { "A playlist needs a name" } }
}
class RoomPlaybackQueue(private val dao: PlaybackQueueDao) : PlaybackQueueRepository {
    private var written: List<QueueEntryEntity>? = null
    override suspend fun load(): SavedQueue? { val st = dao.state() ?: return null; val es = dao.entries(); val un = es.takeIf { r -> r.all { it.originalPosition != null } && r.isNotEmpty() }?.sortedBy { it.originalPosition }?.map { it.position }; return SavedQueue(es.map { it.track.toTrack() }, st.currentIndex, st.positionMs, RepeatMode.valueOf(st.repeatMode), un) }
    override suspend fun save(queue: SavedQueue?) {
        val orig = queue?.unshuffledOrder?.withIndex()?.associate { (u, p) -> p to u }
        val entries = queue?.tracks?.mapIndexed { i, t -> QueueEntryEntity(i, orig?.get(i), t.toColumns()) }.orEmpty()
        val state = queue?.let { QueueStateEntity(currentIndex = it.currentIndex, positionMs = it.positionMs, repeatMode = it.repeatMode.name) }
        if (state != null && entries == written) dao.upsertState(state) else { dao.replace(entries, state); written = entries.takeIf { state != null } }
    }
}
class RoomLyricsCache(private val dao: LyricsCacheDao) : LyricsCacheRepository {
    override suspend fun get(trackId: String, provider: String) = dao.get(trackId, provider)?.let { CachedLyrics(it.synced, it.plain, it.fetchedAt, if (it.title != null && it.artist != null) LyricsSong(it.title, it.artist, it.durationMs ?: 0) else null, it.licensor) }
    override suspend fun put(trackId: String, provider: String, lyrics: CachedLyrics) = dao.put(LyricsCacheEntity(trackId, provider, lyrics.synced, lyrics.plain, lyrics.fetchedAtMs, lyrics.matched?.title, lyrics.matched?.artist, lyrics.matched?.durationMs, lyrics.licensor))
    override suspend fun forgetMisses(trackId: String) = dao.forgetMisses(trackId); override suspend fun choice(trackId: String) = dao.choice(trackId); override suspend fun choose(trackId: String, provider: String) = dao.choose(LyricsChoiceEntity(trackId, provider))
    override suspend fun translation(trackId: String, provider: String, language: String) = dao.translation(trackId, provider, language)?.let { LyricsTranslation(it.lines.split("\n"), it.fromLanguage, it.language) }
    override suspend fun putTranslation(trackId: String, provider: String, translation: LyricsTranslation) = dao.putTranslation(LyricsTranslationEntity(trackId, provider, translation.toLanguage, translation.fromLanguage, translation.lines.joinToString("\n")))
}
class RoomSongGain(private val dao: SongGainDao) : SongGainRepository {
    override fun trimDb(trackId: String) = dao.trimDb(trackId).map { it ?: 0 }
    override suspend fun setTrimDb(trackId: String, db: Int) = db.coerceIn(-SongGain.MAX_TRIM_DB, SongGain.MAX_TRIM_DB).let { if (it == 0) dao.clear(trackId) else dao.put(SongGainEntity(trackId, it)) }
}

@Database(
    entities = [
        LikedSongEntity::class, PlayEntity::class, SavedAlbumEntity::class, SavedArtistEntity::class, PlaylistEntity::class, PlaylistEntryEntity::class,
        QueueEntryEntity::class, QueueStateEntity::class, LyricsCacheEntity::class, LyricsChoiceEntity::class, LyricsTranslationEntity::class, SongGainEntity::class,
        ImportJobEntity::class, ImportRowEntity::class, ImportCandidateEntity::class, ScrobbleEntity::class, LocalSongEntity::class, LocalFolderEntity::class, SongBeatsEntity::class,
    ],
    version = 12, exportSchema = true,
    autoMigrations = [
        AutoMigration(1, 2), AutoMigration(2, 3), AutoMigration(3, 4), AutoMigration(4, 5), AutoMigration(5, 6),
        AutoMigration(6, 7), AutoMigration(7, 8), AutoMigration(8, 9), AutoMigration(9, 10), AutoMigration(10, 11),
    ],
)
abstract class SitaraDatabase : RoomDatabase() {
    abstract fun likedSongs(): LikedSongsDao; abstract fun playHistory(): PlayHistoryDao; abstract fun saved(): SavedDao
    abstract fun playlists(): PlaylistDao; abstract fun playbackQueue(): PlaybackQueueDao; abstract fun lyricsCache(): LyricsCacheDao
    abstract fun songGain(): SongGainDao; abstract fun imports(): ImportDao; abstract fun scrobbles(): ScrobbleDao
    abstract fun local(): LocalDao; abstract fun backup(): BackupDao; abstract fun songBeats(): SongBeatsDao
    companion object {
        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE playlist_entries_new (entry_id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, playlist_id INTEGER NOT NULL, position INTEGER NOT NULL, track_id TEXT NOT NULL, track_title TEXT NOT NULL, track_artist TEXT NOT NULL, track_album TEXT NOT NULL, track_duration_ms INTEGER NOT NULL, track_artwork_colors TEXT NOT NULL, track_artwork_url TEXT, track_explicit INTEGER NOT NULL, track_artist_id TEXT, added_at INTEGER NOT NULL, FOREIGN KEY (playlist_id) REFERENCES playlists(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("INSERT INTO playlist_entries_new (playlist_id, position, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id, added_at) SELECT playlist_id, position, track_id, track_title, track_artist, track_album, track_duration_ms, track_artwork_colors, track_artwork_url, track_explicit, track_artist_id, added_at FROM playlist_entries ORDER BY playlist_id, position")
                db.execSQL("DROP TABLE playlist_entries"); db.execSQL("ALTER TABLE playlist_entries_new RENAME TO playlist_entries")
                db.execSQL("CREATE INDEX index_playlist_entries_playlist_id_position ON playlist_entries (playlist_id, position)")
            }
        }
        fun open(context: Context) = Room.databaseBuilder(context, SitaraDatabase::class.java, "sitara.db").addMigrations(MIGRATION_11_12).build()
    }
}

class LibraryStore(context: Context) {
    private val db = SitaraDatabase.open(context)
    val likedSongs: LikedSongsRepository = RoomLikedSongs(db.likedSongs()); val history: PlayHistoryRepository = RoomPlayHistory(db.playHistory())
    val saved: SavedCollectionsRepository = RoomSavedCollections(db.saved()); val playlists: PlaylistRepository = RoomPlaylists(db.playlists())
    val queue: PlaybackQueueRepository = RoomPlaybackQueue(db.playbackQueue()); val lyrics: LyricsCacheRepository = RoomLyricsCache(db.lyricsCache())
    val songGain: SongGainRepository = RoomSongGain(db.songGain()); val scrobbles = ScrobbleOutbox(db.scrobbles())
    val local = context.localIndex(db.local()); val backups = LibraryBackups(db.backup()); val beats = SongBeatsRepository(db.songBeats())
    fun importer(catalogue: ImportCatalogue, spotify: suspend (SpotifyLink) -> SourceSongList) = PlaylistImporter(db.imports(), catalogue, spotify = spotify)
}
