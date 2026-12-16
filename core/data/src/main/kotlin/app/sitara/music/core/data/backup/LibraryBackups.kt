package app.sitara.music.core.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import app.sitara.music.core.data.library.LikedSongEntity
import app.sitara.music.core.data.library.LyricsChoiceEntity
import app.sitara.music.core.data.library.PlayEntity
import app.sitara.music.core.data.library.PlaylistEntity
import app.sitara.music.core.data.library.PlaylistEntryEntity
import app.sitara.music.core.data.library.SavedAlbumEntity
import app.sitara.music.core.data.library.SavedArtistEntity
import app.sitara.music.core.data.library.SongGainEntity
import app.sitara.music.core.data.library.TrackColumns
import app.sitara.music.core.model.SongGain
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

data class BackupSnapshot(val liked: List<LikedSongEntity>, val albums: List<SavedAlbumEntity>, val artists: List<SavedArtistEntity>, val playlists: List<Pair<PlaylistEntity, List<PlaylistEntryEntity>>>, val history: List<PlayEntity>, val gains: List<SongGainEntity>, val lyricsChoices: List<LyricsChoiceEntity>)

@Dao abstract class BackupDao {
    @Query("SELECT * FROM liked_songs ORDER BY liked_at DESC") abstract suspend fun liked(): List<LikedSongEntity>
    @Query("SELECT * FROM saved_albums ORDER BY saved_at DESC") abstract suspend fun albums(): List<SavedAlbumEntity>
    @Query("SELECT * FROM saved_artists ORDER BY saved_at DESC") abstract suspend fun artists(): List<SavedArtistEntity>
    @Query("SELECT * FROM playlists ORDER BY id") abstract suspend fun playlists(): List<PlaylistEntity>
    @Query("SELECT * FROM playlist_entries ORDER BY playlist_id, position") abstract suspend fun playlistEntries(): List<PlaylistEntryEntity>
    @Query("SELECT * FROM play_history ORDER BY id") abstract suspend fun history(): List<PlayEntity>
    @Query("SELECT * FROM song_gain ORDER BY track_id") abstract suspend fun gains(): List<SongGainEntity>
    @Query("SELECT * FROM lyrics_choice ORDER BY track_id") abstract suspend fun lyricsChoices(): List<LyricsChoiceEntity>
    @Query("DELETE FROM liked_songs") abstract suspend fun clearLiked(); @Query("DELETE FROM saved_albums") abstract suspend fun clearAlbums()
    @Query("DELETE FROM saved_artists") abstract suspend fun clearArtists(); @Query("DELETE FROM playlist_entries") abstract suspend fun clearPlaylistEntries()
    @Query("DELETE FROM playlists") abstract suspend fun clearPlaylists(); @Query("DELETE FROM play_history") abstract suspend fun clearHistory()
    @Query("DELETE FROM song_gain") abstract suspend fun clearGains(); @Query("DELETE FROM lyrics_choice") abstract suspend fun clearLyricsChoices()
    @Insert abstract suspend fun insertLiked(rows: List<LikedSongEntity>); @Insert abstract suspend fun insertAlbums(rows: List<SavedAlbumEntity>)
    @Insert abstract suspend fun insertArtists(rows: List<SavedArtistEntity>); @Insert abstract suspend fun insertPlaylist(row: PlaylistEntity): Long
    @Insert abstract suspend fun insertPlaylistEntries(rows: List<PlaylistEntryEntity>); @Insert abstract suspend fun insertHistory(rows: List<PlayEntity>)
    @Insert abstract suspend fun insertGains(rows: List<SongGainEntity>); @Insert abstract suspend fun insertLyricsChoices(rows: List<LyricsChoiceEntity>)
    @Transaction open suspend fun snapshot(): BackupSnapshot { val es = playlistEntries().groupBy { it.playlistId }; return BackupSnapshot(liked(), albums(), artists(), playlists().map { it to es[it.id].orEmpty() }, history(), gains(), lyricsChoices()) }
    @Transaction open suspend fun replaceAll(snapshot: BackupSnapshot) {
        clearLiked(); clearAlbums(); clearArtists(); clearPlaylistEntries(); clearPlaylists(); clearHistory(); clearGains(); clearLyricsChoices()
        insertLiked(snapshot.liked); insertAlbums(snapshot.albums); insertArtists(snapshot.artists)
        snapshot.playlists.forEach { (p, es) -> val id = insertPlaylist(p.copy(id = 0)); insertPlaylistEntries(es.mapIndexed { pos, e -> e.copy(playlistId = id, position = pos, entryId = 0) }) }
        insertHistory(snapshot.history.map { it.copy(id = 0) }); insertGains(snapshot.gains); insertLyricsChoices(snapshot.lyricsChoices)
    }
}

enum class BackupProblem { NOT_A_BACKUP, DAMAGED, NEWER_VERSION }
class BackupException(val problem: BackupProblem) : Exception(problem.name)
data class BackupSummary(val likedSongs: Int, val playlists: Int, val plays: Int)
class BackupFile(val text: String, val summary: BackupSummary)
class RestoredBackup(val settings: Map<String, String>, val summary: BackupSummary)

class LibraryBackups(private val dao: BackupDao, private val clock: () -> Long = System::currentTimeMillis) {
    suspend fun export(settings: Map<String, String>, appVersion: String): BackupFile {
        val s = dao.snapshot()
        val text = JSONObject().put("format", FORMAT).put("schemaVersion", SCHEMA_VERSION).put("appVersion", appVersion).put("createdAt", clock())
            .put("liked", s.liked.toJson { JSONObject().put("track", it.track.toJson()).put("likedAt", it.likedAt) })
            .put("savedAlbums", s.albums.toJson { JSONObject().put("id", it.id).put("title", it.title).put("artist", it.artist).putOpt("year", it.year).put("artworkColors", it.artworkColors.colorsJson()).putOpt("artworkUrl", it.artworkUrl).putOpt("artistId", it.artistId).put("savedAt", it.savedAt) })
            .put("savedArtists", s.artists.toJson { JSONObject().put("id", it.id).put("name", it.name).put("artworkColors", it.artworkColors.colorsJson()).putOpt("artworkUrl", it.artworkUrl).put("savedAt", it.savedAt) })
            .put("playlists", s.playlists.toJson { (p, es) -> JSONObject().put("name", p.name).put("createdAt", p.createdAt).put("updatedAt", p.updatedAt).put("songs", es.toJson { JSONObject().put("track", it.track.toJson()).put("addedAt", it.addedAt) }) })
            .put("history", s.history.toJson { JSONObject().put("track", it.track.toJson()).put("playedAt", it.playedAt).put("listenedMs", it.listenedMs ?: JSONObject.NULL) })
            .put("songVolume", s.gains.toJson { JSONObject().put("trackId", it.trackId).put("trimDb", it.trimDb) })
            .put("lyricsSource", s.lyricsChoices.toJson { JSONObject().put("trackId", it.trackId).put("provider", it.provider) })
            .put("settings", JSONObject(settings)).toString()
        return BackupFile(text, BackupSummary(s.liked.size, s.playlists.size, s.history.size))
    }
    suspend fun restore(text: String): RestoredBackup {
        val json = try { JSONObject(text) } catch (_: JSONException) { throw BackupException(if (text.contains("\"$FORMAT\"")) BackupProblem.DAMAGED else BackupProblem.NOT_A_BACKUP) }
        if (json.opt("format") != FORMAT) throw BackupException(BackupProblem.NOT_A_BACKUP)
        val version = json.opt("schemaVersion") as? Int ?: damaged()
        if (version > SCHEMA_VERSION) {
            throw BackupException(BackupProblem.NEWER_VERSION)
        } else if (version < 1) {
            damaged()
        }
        val (snapshot, settings) = try { json.toSnapshot() to json.obj("settings").let { s -> s.keys().asSequence().associateWith { s.opt(it) as? String ?: damaged() } } } catch (_: JSONException) { damaged() }
        dao.replaceAll(snapshot); return RestoredBackup(settings, BackupSummary(snapshot.liked.size, snapshot.playlists.size, snapshot.history.size))
    }
    companion object { const val FORMAT = "sitara-backup"; const val SCHEMA_VERSION = 2 }
}

private fun damaged(): Nothing = throw BackupException(BackupProblem.DAMAGED)
private fun <T> List<T>.toJson(item: (T) -> JSONObject) = JSONArray().also { a -> forEach { a.put(item(it)) } }
private fun String.colorsJson() = JSONArray().also { a -> split(',').forEach { a.put(it.toInt()) } }
private fun TrackColumns.toJson() = JSONObject().put("id", id).put("title", title).put("artist", artist).put("album", album).put("durationMs", durationMs).put("artworkColors", artworkColors.colorsJson()).putOpt("artworkUrl", artworkUrl).put("explicit", explicit).putOpt("artistId", artistId)
private fun JSONObject.obj(k: String) = opt(k) as? JSONObject ?: damaged()
private fun JSONObject.list(k: String) = (opt(k) as? JSONArray ?: damaged()).let { a -> List(a.length()) { a.opt(it) as? JSONObject ?: damaged() } }
private fun JSONObject.text(k: String) = opt(k) as? String ?: damaged()
private fun JSONObject.name(k: String) = text(k).takeIf { it.isNotBlank() } ?: damaged()
private fun JSONObject.textOrNull(k: String) = if (isNull(k)) null else text(k)
private fun JSONObject.long(k: String) = (opt(k) as? Number)?.toLong()?.takeIf { it >= 0 } ?: damaged()
private fun JSONObject.longOrNull(k: String) = if (isNull(k)) null else long(k)
private fun JSONObject.colors(k: String) = (opt(k) as? JSONArray ?: damaged()).also { if (it.length() == 0) damaged() }.let { a -> List(a.length()) { (a.opt(it) as? Number)?.toInt() ?: damaged() }.joinToString(",") }
private fun JSONObject.track() = obj("track").run { TrackColumns(name("id"), name("title"), text("artist"), text("album"), long("durationMs"), colors("artworkColors"), textOrNull("artworkUrl"), opt("explicit") as? Boolean ?: damaged(), textOrNull("artistId")) }
private fun JSONObject.toSnapshot() = BackupSnapshot(
    liked = list("liked").map { LikedSongEntity(it.track(), it.long("likedAt")) }.distinctBy { it.track.id },
    albums = list("savedAlbums").map { SavedAlbumEntity(it.name("id"), it.name("title"), it.text("artist"), it.longOrNull("year")?.toInt(), it.colors("artworkColors"), it.textOrNull("artworkUrl"), it.textOrNull("artistId"), it.long("savedAt")) }.distinctBy { it.id },
    artists = list("savedArtists").map { SavedArtistEntity(it.name("id"), it.name("name"), it.colors("artworkColors"), it.textOrNull("artworkUrl"), it.long("savedAt")) }.distinctBy { it.id },
    playlists = list("playlists").map { p -> PlaylistEntity(name = p.name("name"), createdAt = p.long("createdAt"), updatedAt = p.long("updatedAt")) to p.list("songs").map { PlaylistEntryEntity(0, 0, it.track(), it.long("addedAt")) } },
    history = list("history").map { PlayEntity(track = it.track(), playedAt = it.long("playedAt"), listenedMs = it.longOrNull("listenedMs")) },
    gains = list("songVolume").map { SongGainEntity(it.name("trackId"), (it.opt("trimDb") as? Int ?: damaged()).coerceIn(-SongGain.MAX_TRIM_DB, SongGain.MAX_TRIM_DB)) }.distinctBy { it.trackId },
    lyricsChoices = list("lyricsSource").map { LyricsChoiceEntity(it.name("trackId"), it.name("provider")) }.distinctBy { it.trackId },
)
