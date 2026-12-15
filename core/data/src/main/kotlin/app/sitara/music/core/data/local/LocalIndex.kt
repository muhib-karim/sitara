package app.sitara.music.core.data.local

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import kotlin.math.abs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class AudioFile(val uri: String, val path: String, val sizeBytes: Long, val modifiedMs: Long, val tags: AudioTags? = null)

data class AudioTags(val title: String?, val artist: String?, val album: String?, val durationMs: Long, val trackNumber: Int?)

interface AudioReader {
    fun files(): List<AudioFile>

    fun tags(file: AudioFile): AudioTags

    fun art(file: AudioFile): ByteArray?
}

class LocalIndex(
    private val dao: LocalDao,
    private val phoneMusic: () -> AudioReader?,
    private val folderReader: (String) -> AudioReader?,
    private val saveArt: (key: String, bytes: ByteArray) -> String?,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val scanning = Mutex()

    val songs: Flow<List<LocalSong>> = dao.songs().map { rows -> rows.withoutDuplicates().map { it.toLocalSong() } }
    val folders: Flow<List<LocalFolder>> = dao.folders().map { rows -> rows.map { LocalFolder(it.uri, it.name, it.songCount, it.linked) } }

    suspend fun rescan() = scanning.withLock {
        scan(null, phoneMusic())
        dao.folderList().forEach { dao.setLinked(it.uri, scan(it.uri, folderReader(it.uri))) }
    }

    suspend fun addFolder(uri: String, name: String) = scanning.withLock {
        dao.upsertFolder(LocalFolderEntity(uri, name, linked = true, addedAt = dao.folder(uri)?.addedAt ?: clock()))
        dao.setLinked(uri, scan(uri, folderReader(uri)))
    }

    suspend fun removeFolder(uri: String) = scanning.withLock { dao.removeFolder(uri) }

    private suspend fun scan(folder: String?, reader: AudioReader?): Boolean {
        if (reader == null) return false
        return try {
            withContext(Dispatchers.IO) { index(folder, reader) }
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private suspend fun index(folder: String?, reader: AudioReader) {
        val files = reader.files()
        val known = dao.songsIn(folder).associateBy { it.uri }
        val covers = known.values.mapNotNull { s -> s.artUri?.let { coverKey(s.album, s.artist) to it } }.toMap(HashMap())
        val found = files.filter { f -> known[f.uri].let { it == null || it.sizeBytes != f.sizeBytes || it.modifiedMs != f.modifiedMs } }.map { file ->
            val tags = file.tags ?: reader.tags(file)
            val title = tags.title.tag() ?: file.path.substringAfterLast('/').substringBeforeLast('.')
            val artist = tags.artist.tag() ?: UNKNOWN_ARTIST
            val album = tags.album.tag() ?: UNKNOWN_ALBUM
            val key = coverKey(album, artist)
            val art = covers[key] ?: reader.art(file)?.let { saveArt(key, it) }?.also { covers[key] = it }
            LocalSongEntity(file.uri, folder, file.path, title, artist, album, tags.durationMs, tags.trackNumber, art, file.sizeBytes, file.modifiedMs, known[file.uri]?.addedAt ?: clock())
        }
        val present = files.mapTo(HashSet()) { it.uri }
        dao.applyScan(found, known.keys.filter { it !in present })
    }

    companion object {
        const val UNKNOWN_ARTIST = "Unknown artist"
        const val UNKNOWN_ALBUM = "Unknown album"
    }
}

private fun String?.tag(): String? = this?.trim()?.takeIf { it.isNotEmpty() && it != "<unknown>" }

private fun coverKey(album: String, artist: String) = "${album.lowercase()}\u0000${artist.lowercase()}".hashCode().toUInt().toString(16)

private const val SAME_LENGTH_MS = 2_000

internal fun List<LocalSongEntity>.withoutDuplicates(): List<LocalSongEntity> {
    val kept = HashMap<Triple<String, String, String>, MutableList<LocalSongEntity>>()
    val keep = HashSet<String>()
    sortedWith(compareBy<LocalSongEntity>({ it.folder != null }, { it.path.length }, { it.path })).forEach { song ->
        val twins = kept.getOrPut(Triple(song.title.lowercase(), song.artist.lowercase(), song.album.lowercase())) { mutableListOf() }
        if (twins.none { abs(it.durationMs - song.durationMs) <= SAME_LENGTH_MS }) {
            twins += song
            keep += song.uri
        }
    }
    return filter { it.uri in keep }
}

private val CoverTones = listOf(
    listOf(0xFF3A2A55.toInt(), 0xFFE0A030.toInt()),
    listOf(0xFF1E3A4C.toInt(), 0xFF7FB8C9.toInt()),
    listOf(0xFF4A2320.toInt(), 0xFFD9774B.toInt()),
    listOf(0xFF22382B.toInt(), 0xFF8CC08E.toInt()),
    listOf(0xFF2E2A4A.toInt(), 0xFF9A7BFF.toInt()),
    listOf(0xFF40301A.toInt(), 0xFFF2C14E.toInt()),
)

internal fun LocalSongEntity.toLocalSong() = LocalSong(
    Track(localTrackId(uri), title, artist, album, durationMs, Artwork(CoverTones[Math.floorMod(album.lowercase().hashCode(), CoverTones.size)], artUri)),
    folder, path, trackNumber, addedAt,
)
