package app.sitara.music

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import app.sitara.music.core.data.export.AudioContainer
import app.sitara.music.core.data.export.SongTags
import app.sitara.music.core.data.export.UnsupportedAudioException
import app.sitara.music.core.data.export.exportFileName
import app.sitara.music.core.data.export.isOpusWebm
import app.sitara.music.core.data.export.lrcFile
import app.sitara.music.core.data.export.sidecarName
import app.sitara.music.core.data.export.sniffContainer
import app.sitara.music.core.data.export.tagMp4
import app.sitara.music.core.data.export.webmOpusToOgg
import app.sitara.music.core.data.library.LyricsCacheRepository
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.Track
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A folder songs are written into. A name already there is overwritten, so exporting again does not make copies. */
interface ExportFolder {
    fun names(): Set<String>

    /** Writes the file [name] through [content], replacing it if it is there. */
    fun write(name: String, content: (OutputStream) -> Unit)

    /** Removes an obsolete sidecar if present; failure must be reported like a write failure. */
    fun remove(name: String)
}

private val webmOpusToOgg: (ByteArray, OutputStream, SongTags) -> Unit = { bytes, out, tags -> webmOpusToOgg(bytes, out, tags) }
private val mp4Tagger: (ByteArray, OutputStream, SongTags) -> Unit = { bytes, out, tags -> tagMp4(bytes, tags, out) }

/**
 * Turns downloaded songs into files a music app or a computer can read: WebM Opus becomes Ogg Opus, MP4 is tagged in
 * place, both with the title, artist, album, cover and plain lyrics; synced lyrics go into an .lrc file beside the song.
 */
class DownloadExporter(
    private val downloaded: suspend () -> List<Track>,
    private val readWhole: suspend (String) -> ByteArray?,
    private val lyrics: LyricsCacheRepository,
    private val lyricSources: List<String>,
    private val cover: suspend (Track) -> ByteArray?,
) {
    suspend fun export(folder: ExportFolder, progress: (done: Int, total: Int) -> Unit): DownloadExport {
        val songs = downloaded()
        if (songs.isEmpty()) return DownloadExport.Failed(ExportProblem.NOTHING_DOWNLOADED)
        var exported = 0
        var withLyrics = 0
        var untagged = 0
        val failures = mutableListOf<ExportFailure>()
        withContext(Dispatchers.IO) { folder.names() }
        // Names taken in this export, without their extension and in any case: two songs of one name both keep their
        // file and their .lrc, also on card file systems that ignore case; a name from an earlier export is replaced.
        val taken = mutableSetOf<String>()
        songs.forEachIndexed { index, track ->
            progress(index, songs.size)
            // A song too big for memory is skipped like one not fully downloaded, not the end of the export.
            val written = try {
                exportOne(track, folder, taken)
            } catch (e: ExportSkip) {
                failures += ExportFailure(track.title, e.reason)
                null
            } catch (e: OutOfMemoryError) {
                failures += ExportFailure(track.title, ExportSkipReason.TOO_LARGE)
                null
            }
            if (written != null) {
                exported++
                if (written.lyrics) withLyrics++
                if (!written.tagged) untagged++
            }
        }
        progress(songs.size, songs.size)
        return DownloadExport.Done(exported, withLyrics, untagged, failures.size, failures)
    }

    private class Written(val lyrics: Boolean, val tagged: Boolean)

    private suspend fun exportOne(track: Track, folder: ExportFolder, taken: MutableSet<String>): Written {
        val bytes = try {
            readWhole(track.id) ?: throw ExportSkip(ExportSkipReason.INCOMPLETE)
        } catch (e: IOException) {
            throw ExportSkip(ExportSkipReason.INCOMPLETE)
        }
        val staged = withContext(Dispatchers.IO) { File.createTempFile("sitara-export-", ".audio") }
        try {
            val (synced, plain) = lyricsOf(track.id)
            val tags = SongTags(track.title, track.artist, track.album, track.durationMs, cover(track), "image/jpeg", plain)
            val extension: String
            val tagged: Boolean
            try {
                val format = when (sniffContainer(bytes.copyOf(16))) {
                    AudioContainer.WEBM -> if (withContext(Dispatchers.Default) { isOpusWebm(bytes) }) "opus" to webmOpusToOgg else "webm" to null
                    AudioContainer.MP4 -> "m4a" to mp4Tagger
                    AudioContainer.UNKNOWN -> throw ExportSkip(ExportSkipReason.UNSUPPORTED)
                }
                extension = format.first
                tagged = format.second != null
                // Parse and tag completely before opening a destination, so malformed input never damages an old export.
                withContext(Dispatchers.IO) {
                    staged.outputStream().buffered().use { out ->
                        format.second?.invoke(bytes, out, tags) ?: out.write(bytes)
                    }
                }
            } catch (e: UnsupportedAudioException) {
                throw ExportSkip(ExportSkipReason.DAMAGED)
            } catch (e: IndexOutOfBoundsException) {
                throw ExportSkip(ExportSkipReason.DAMAGED)
            } catch (e: IllegalArgumentException) {
                throw ExportSkip(ExportSkipReason.DAMAGED)
            }
            val name = generateSequence(1) { it + 1 }
                .map { n -> exportFileName(track.artist, track.title, extension, n) }
                .first { it.substringBeforeLast('.').lowercase() !in taken }
            taken += name.substringBeforeLast('.').lowercase()
            withContext(Dispatchers.IO) {
                folder.write(name) { out -> staged.inputStream().use { it.copyTo(out) } }
                val sidecar = sidecarName(name, "lrc")
                if (synced != null) {
                    folder.write(sidecar) { it.write(lrcFile(tags, synced).toByteArray()) }
                } else {
                    folder.remove(sidecar)
                }
            }
            return Written(lyrics = synced != null, tagged = tagged)
        } finally {
            withContext(Dispatchers.IO + kotlinx.coroutines.NonCancellable) { staged.delete() }
        }
    }

    /** Synced lyrics for an .lrc file and plain text for the tag: the listener's chosen source first, then any that has them. */
    private suspend fun lyricsOf(trackId: String): Pair<String?, String?> {
        val chosen = lyrics.choice(trackId)
        val preferred = chosen?.let { lyrics.get(trackId, it) }
        val rows = lyricSources.distinct().mapNotNull { lyrics.get(trackId, it) }
        val row = preferred?.takeIf { !it.synced.isNullOrBlank() || !it.plain.isNullOrBlank() }
            ?: rows.firstOrNull { !it.synced.isNullOrBlank() }
            ?: rows.firstOrNull { !it.plain.isNullOrBlank() }
        return row?.synced?.takeIf(String::isNotBlank) to row?.plain?.takeIf(String::isNotBlank)
    }
}

/** Settings → Downloads → Export and Library's Downloads: one export at a time, its progress and outcome. */
class DownloadExports(
    private val scope: CoroutineScope,
    private val exporter: DownloadExporter,
    private val folderOf: (String) -> ExportFolder,
) {
    private val status = MutableStateFlow<DownloadExport>(DownloadExport.Idle)
    val state: StateFlow<DownloadExport> = status

    fun export(treeUri: String) {
        if (status.value is DownloadExport.Working) return
        status.value = DownloadExport.Working(0, 0)
        scope.launch {
            status.value = try {
                exporter.export(folderOf(treeUri)) { done, total -> status.value = DownloadExport.Working(done, total) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A folder that cannot be listed or written (a revoked grant, a full drive, a provider error).
                DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE)
            }
        }
    }
}

/**
 * A folder picked through the system folder picker. Files are created as `application/octet-stream`, because a
 * provider adds its own extension to a name whose extension does not match the type it is given (".opus.ogg").
 */
class DocumentTreeFolder(private val resolver: ContentResolver, tree: Uri) : ExportFolder {
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    private val known = mutableMapOf<String, Uri>()

    override fun names(): Set<String> {
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) known[cursor.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(0))
        } ?: throw IOException("Folder cannot be listed")
        return known.keys
    }

    override fun write(name: String, content: (OutputStream) -> Unit) {
        val uri = known[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)?.also { known[name] = it }
            ?: throw IOException("Cannot create $name")
        // "wt" truncates, so a shorter file over an older export keeps no stale tail.
        resolver.openOutputStream(uri, "wt")?.use { raw ->
            val buffered = raw.buffered()
            content(buffered)
            buffered.flush()
        } ?: throw IOException("Cannot write $name")
    }

    override fun remove(name: String) {
        val uri = known[name] ?: return
        if (!DocumentsContract.deleteDocument(resolver, uri)) throw IOException("Cannot remove $name")
        known.remove(name)
    }
}

private class ExportSkip(val reason: ExportSkipReason) : Exception()
