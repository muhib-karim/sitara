package app.sitara.music.core.data.local

import android.Manifest
import android.content.ContentResolver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Entity(tableName = "local_songs", indices = [Index("folder")])
data class LocalSongEntity(@PrimaryKey val uri: String, val folder: String?, val path: String, val title: String, val artist: String, val album: String, @ColumnInfo(name = "duration_ms") val durationMs: Long, @ColumnInfo(name = "track_number") val trackNumber: Int?, @ColumnInfo(name = "art_uri") val artUri: String?, @ColumnInfo(name = "size_bytes") val sizeBytes: Long, @ColumnInfo(name = "modified_ms") val modifiedMs: Long, @ColumnInfo(name = "added_at") val addedAt: Long)

@Entity(tableName = "local_folders")
data class LocalFolderEntity(@PrimaryKey val uri: String, val name: String, val linked: Boolean, @ColumnInfo(name = "added_at") val addedAt: Long)
data class LocalFolderRow(val uri: String, val name: String, val linked: Boolean, @ColumnInfo(name = "song_count") val songCount: Int)

@Dao abstract class LocalDao {
    @Query("SELECT * FROM local_songs ORDER BY added_at DESC, uri") abstract fun songs(): Flow<List<LocalSongEntity>>
    @Query("SELECT * FROM local_songs WHERE folder IS :folder") abstract suspend fun songsIn(folder: String?): List<LocalSongEntity>
    @Upsert abstract suspend fun upsert(songs: List<LocalSongEntity>)
    @Query("DELETE FROM local_songs WHERE uri IN (:uris)") abstract suspend fun delete(uris: List<String>)
    @Transaction open suspend fun applyScan(found: List<LocalSongEntity>, gone: List<String>) { upsert(found); gone.chunked(500).forEach { delete(it) } }
    @Query("SELECT f.uri, f.name, f.linked, COUNT(s.uri) AS song_count FROM local_folders f LEFT JOIN local_songs s ON s.folder = f.uri GROUP BY f.uri ORDER BY f.added_at") abstract fun folders(): Flow<List<LocalFolderRow>>
    @Query("SELECT * FROM local_folders") abstract suspend fun folderList(): List<LocalFolderEntity>
    @Query("SELECT * FROM local_folders WHERE uri = :uri") abstract suspend fun folder(uri: String): LocalFolderEntity?
    @Upsert abstract suspend fun upsertFolder(folder: LocalFolderEntity)
    @Query("UPDATE local_folders SET linked = :linked WHERE uri = :uri") abstract suspend fun setLinked(uri: String, linked: Boolean)
    @Query("DELETE FROM local_songs WHERE folder = :uri") abstract suspend fun deleteSongsIn(uri: String)
    @Query("DELETE FROM local_folders WHERE uri = :uri") abstract suspend fun deleteFolder(uri: String)
    @Transaction open suspend fun removeFolder(uri: String) { deleteSongsIn(uri); deleteFolder(uri) }
}

data class AudioFile(val uri: String, val path: String, val sizeBytes: Long, val modifiedMs: Long, val tags: AudioTags? = null)
data class AudioTags(val title: String?, val artist: String?, val album: String?, val durationMs: Long, val trackNumber: Int?)
interface AudioReader { fun files(): List<AudioFile>; fun tags(file: AudioFile): AudioTags; fun art(file: AudioFile): ByteArray? }

class LocalIndex(private val dao: LocalDao, private val phoneMusic: () -> AudioReader?, private val folderReader: (String) -> AudioReader?, private val saveArt: (key: String, bytes: ByteArray) -> String?, private val clock: () -> Long = System::currentTimeMillis) {
    private val scanning = Mutex()
    val songs: Flow<List<LocalSong>> = dao.songs().map { rows -> rows.withoutDuplicates().map { it.toLocalSong() } }
    val folders: Flow<List<LocalFolder>> = dao.folders().map { rows -> rows.map { LocalFolder(it.uri, it.name, it.songCount, it.linked) } }
    suspend fun rescan() = scanning.withLock { scan(null, phoneMusic()); dao.folderList().forEach { dao.setLinked(it.uri, scan(it.uri, folderReader(it.uri))) } }
    suspend fun addFolder(uri: String, name: String) = scanning.withLock { dao.upsertFolder(LocalFolderEntity(uri, name, true, dao.folder(uri)?.addedAt ?: clock())); dao.setLinked(uri, scan(uri, folderReader(uri))) }
    suspend fun removeFolder(uri: String) = scanning.withLock { dao.removeFolder(uri) }
    private suspend fun scan(folder: String?, reader: AudioReader?) = reader != null && try { withContext(Dispatchers.IO) { index(folder, reader) }; true } catch (_: SecurityException) { false }

    private suspend fun index(folder: String?, reader: AudioReader) {
        val files = reader.files(); val known = dao.songsIn(folder).associateBy { it.uri }
        val covers = known.values.mapNotNull { s -> s.artUri?.let { coverKey(s.album, s.artist) to it } }.toMap(HashMap())
        val found = files.filter { f -> known[f.uri].let { it == null || it.sizeBytes != f.sizeBytes || it.modifiedMs != f.modifiedMs } }.map { file ->
            val tags = file.tags ?: reader.tags(file); val title = tags.title.tag() ?: file.path.substringAfterLast('/').substringBeforeLast('.')
            val artist = tags.artist.tag() ?: UNKNOWN_ARTIST; val album = tags.album.tag() ?: UNKNOWN_ALBUM; val key = coverKey(album, artist)
            val art = covers[key] ?: reader.art(file)?.let { saveArt(key, it) }?.also { covers[key] = it }
            LocalSongEntity(file.uri, folder, file.path, title, artist, album, tags.durationMs, tags.trackNumber, art, file.sizeBytes, file.modifiedMs, known[file.uri]?.addedAt ?: clock())
        }
        val present = files.mapTo(HashSet()) { it.uri }; dao.applyScan(found, known.keys.filter { it !in present })
    }
    companion object { const val UNKNOWN_ARTIST = "Unknown artist"; const val UNKNOWN_ALBUM = "Unknown album" }
}

private fun String?.tag() = this?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }
private fun coverKey(album: String, artist: String) = "${album.lowercase()}\u0000${artist.lowercase()}".hashCode().toUInt().toString(16)
internal fun List<LocalSongEntity>.withoutDuplicates(): List<LocalSongEntity> {
    val kept = HashMap<Triple<String, String, String>, MutableList<LocalSongEntity>>(); val keep = HashSet<String>()
    sortedWith(compareBy<LocalSongEntity>({ it.folder != null }, { it.path.length }, { it.path })).forEach { s ->
        val twins = kept.getOrPut(Triple(s.title.lowercase(), s.artist.lowercase(), s.album.lowercase())) { mutableListOf() }
        if (twins.none { abs(it.durationMs - s.durationMs) <= 2_000 }) { twins += s; keep += s.uri }
    }
    return filter { it.uri in keep }
}
private val COVER_TONES = listOf(listOf(0xFF3A2A55.toInt(), 0xFFE0A030.toInt()), listOf(0xFF1E3A4C.toInt(), 0xFF7FB8C9.toInt()), listOf(0xFF4A2320.toInt(), 0xFFD9774B.toInt()), listOf(0xFF22382B.toInt(), 0xFF8CC08E.toInt()), listOf(0xFF2E2A4A.toInt(), 0xFF9A7BFF.toInt()), listOf(0xFF40301A.toInt(), 0xFFF2C14E.toInt()))
internal fun LocalSongEntity.toLocalSong() = LocalSong(Track(localTrackId(uri), title, artist, album, durationMs, Artwork(COVER_TONES[Math.floorMod(album.lowercase().hashCode(), COVER_TONES.size)], artUri)), folder, path, trackNumber, addedAt)

val musicPermission get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
fun Context.hasMusicPermission() = checkSelfPermission(musicPermission) == PackageManager.PERMISSION_GRANTED
fun ContentResolver.keepsFolder(tree: String) = persistedUriPermissions.any { it.uri.toString() == tree && it.isReadPermission }
fun ContentResolver.keepFolder(tree: Uri) = takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
fun ContentResolver.folderName(tree: Uri): String {
    val id = DocumentsContract.getTreeDocumentId(tree)
    val shown = try { query(DocumentsContract.buildDocumentUriUsingTree(tree, id), arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } } catch (_: SecurityException) { null }
    return shown?.takeIf { it.isNotBlank() } ?: id.substringAfterLast('/').substringAfter(':').ifEmpty { "Phone storage" }
}

internal abstract class RetrieverAudioReader(protected val context: Context) : AudioReader {
    override fun tags(file: AudioFile) = retrieve(file) { r -> AudioTags(r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0, r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore('/')?.trim()?.toIntOrNull()) } ?: AudioTags(null, null, null, 0, null)
    override fun art(file: AudioFile) = retrieve(file) { it.embeddedPicture }
    private fun <T> retrieve(file: AudioFile, read: (MediaMetadataRetriever) -> T): T? { val r = MediaMetadataRetriever(); return try { r.setDataSource(context, Uri.parse(file.uri)); read(r) } catch (e: SecurityException) { throw e } catch (_: RuntimeException) { null } finally { r.release() } }
}

internal class MediaStoreAudio(context: Context) : RetrieverAudioReader(context) {
    override fun files(): List<AudioFile> {
        val col = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; val qPlus = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        val cols = arrayOf(MediaStore.Audio.Media._ID, if (qPlus) MediaStore.Audio.Media.RELATIVE_PATH else MediaStore.Audio.Media.DATA, MediaStore.Audio.Media.DISPLAY_NAME, MediaStore.Audio.Media.SIZE, MediaStore.Audio.Media.DATE_MODIFIED, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.TRACK)
        return context.contentResolver.query(col, cols, "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null)?.use { c ->
            List(c.count) { c.moveToNext(); val folders = if (qPlus) c.getString(1).orEmpty() else c.getString(1).orEmpty().substringBeforeLast('/', "") + "/"; AudioFile(ContentUris.withAppendedId(col, c.getLong(0)).toString(), folders + c.getString(2).orEmpty(), c.getLong(3), c.getLong(4) * 1_000, AudioTags(c.getString(5), c.getString(6), c.getString(7), c.getLong(8), (c.getInt(9) % 1_000).takeIf { it > 0 })) }
        }.orEmpty()
    }
}

internal class FolderAudio(context: Context, private val tree: Uri) : RetrieverAudioReader(context) {
    override fun files(): List<AudioFile> {
        val found = mutableListOf<AudioFile>(); val pending = ArrayDeque(listOf(DocumentsContract.getTreeDocumentId(tree) to ""))
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE, DocumentsContract.Document.COLUMN_LAST_MODIFIED)
        while (pending.isNotEmpty()) {
            val (parent, folders) = pending.removeFirst()
            context.contentResolver.query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, parent), cols, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0); val name = c.getString(1).orEmpty(); val mime = c.getString(2).orEmpty()
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        pending += id to "$folders$name/"
                    } else if (mime.startsWith("audio/") || mime == "application/ogg") {
                        found += AudioFile(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), folders + name, c.getLong(3), c.getLong(4))
                    }
                }
            }
        }
        return found
    }
}

internal fun Context.localIndex(dao: LocalDao): LocalIndex {
    val app = applicationContext; val covers = File(app.filesDir, "local-covers")
    return LocalIndex(dao, { if (app.hasMusicPermission()) MediaStoreAudio(app) else null }, { tree -> if (app.contentResolver.keepsFolder(tree)) FolderAudio(app, Uri.parse(tree)) else null }, { key, bytes -> try { covers.mkdirs(); Uri.fromFile(File(covers, "$key.img").apply { writeBytes(bytes) }).toString() } catch (_: IOException) { null } })
}
