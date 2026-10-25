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
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.Track
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A folder songs are written into. A name already there is overwritten, so exporting again does not make copies.
 * Failures of the folder itself (listing, creating or writing a file) are thrown as [ExportFolderException]; they end
 * the export, while a song that cannot be read only counts as not exported.
 */
interface ExportFolder {
    fun names(): Set<String>

    /** Writes the file [name] through [content], replacing it if it is there. */
    fun write(name: String, content: (OutputStream) -> Unit)

    /** Removes the file [name] if it is there. */
    fun delete(name: String)
}

/** The picked folder could not be listed or written: a revoked grant, a full drive, a provider error. */
class ExportFolderException(message: String, cause: Throwable? = null) : IOException(message, cause)

private val webmOpusToOgg: (ByteArray, OutputStream, SongTags) -> Unit = { bytes, out, tags -> webmOpusToOgg(bytes, out, tags) }
private val mp4Tagger: (ByteArray, OutputStream, SongTags) -> Unit = { bytes, out, tags -> tagMp4(bytes, tags, out) }

// Songs of one name numbered " (2)" and on; past this many, the song's id tells them apart.
private const val MAX_TWINS = 999

/**
 * Turns downloaded songs into files a music app or a computer can read: WebM Opus becomes Ogg Opus, MP4 is tagged in
 * place, both with the title, artist, album, cover and plain lyrics; synced lyrics go into an .lrc file beside the song.
 */
class DownloadExporter(
    /** The downloaded songs, newest first (as Library lists them). */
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
        var skipped = 0
        var failed = 0
        val existing = withContext(Dispatchers.IO) { folder.names().toSet() }
        // Names taken in this export, without their extension and in any case: two songs of one name both keep their
        // file and their .lrc, also on card file systems that ignore case; a name from an earlier export is replaced.
        // The oldest download names first, so a song keeps its name when a newer one of the same name arrives.
        val taken = mutableSetOf<String>()
        songs.asReversed().forEachIndexed { index, track ->
            progress(index, songs.size)
            when (val outcome = exportOneOrNot(track, folder, taken, existing)) {
                SongOutcome.NotWhole -> skipped++
                SongOutcome.Unreadable -> failed++
                is SongOutcome.Written -> {
                    exported++
                    if (outcome.lyrics) withLyrics++
                    if (!outcome.tagged) untagged++
                }
            }
        }
        progress(songs.size, songs.size)
        return DownloadExport.Done(exported, withLyrics, untagged, skipped, failed)
    }

    private sealed interface SongOutcome {
        data object NotWhole : SongOutcome

        data object Unreadable : SongOutcome

        class Written(val lyrics: Boolean, val tagged: Boolean) : SongOutcome
    }

    /**
     * One song, whose own trouble (removed meanwhile, damaged, too big for memory, a kind not known) counts against it
     * alone; a folder that fails ends the export.
     */
    private suspend fun exportOneOrNot(track: Track, folder: ExportFolder, taken: MutableSet<String>, existing: Set<String>): SongOutcome = try {
        exportOne(track, folder, taken, existing)
    } catch (e: CancellationException) {
        throw e
    } catch (e: ExportFolderException) {
        throw e
    } catch (e: IOException) {
        SongOutcome.Unreadable
    } catch (e: IllegalArgumentException) {
        SongOutcome.Unreadable
    } catch (e: IllegalStateException) {
        SongOutcome.Unreadable
    } catch (e: IndexOutOfBoundsException) {
        SongOutcome.Unreadable
    } catch (e: OutOfMemoryError) {
        SongOutcome.Unreadable
    }

    private suspend fun exportOne(track: Track, folder: ExportFolder, taken: MutableSet<String>, existing: Set<String>): SongOutcome {
        val bytes = readWhole(track.id) ?: return SongOutcome.NotWhole
        val (extension, tagger) = when (sniffContainer(bytes.copyOf(16))) {
            AudioContainer.WEBM -> if (withContext(Dispatchers.Default) { isOpusWebm(bytes) }) "opus" to webmOpusToOgg else "webm" to null
            AudioContainer.MP4 -> "m4a" to mp4Tagger
            AudioContainer.UNKNOWN -> return SongOutcome.Unreadable
        }
        val (synced, plain) = lyricsOf(track.id)
        val tags = SongTags(track.title, track.artist, track.album, track.durationMs, cover(track), "image/jpeg", plain)
        val name = (1..MAX_TWINS).asSequence()
            .map { n -> exportFileName(track.artist, track.title, extension, if (n == 1) "" else " ($n)") }
            .firstOrNull { it.substringBeforeLast('.').lowercase() !in taken }
            ?: exportFileName(track.artist, track.title, extension, " (${track.id})")
        taken += name.substringBeforeLast('.').lowercase()
        val (written, tagged) = withContext(Dispatchers.IO) {
            var target = name
            try {
                val wroteTags = tagger != null && try {
                    folder.write(name) { out -> tagger(bytes, out, tags) }
                    true
                } catch (e: UnsupportedAudioException) {
                    false
                } catch (e: IndexOutOfBoundsException) {
                    // Data the parsers did not expect: the file is copied as it is (a second write replaces any part written).
                    false
                } catch (e: IllegalArgumentException) {
                    false
                }
                if (!wroteTags) {
                    // An Opus WebM that could not be rewritten as Ogg is still WebM: named so, not as .opus.
                    if (extension == "opus") {
                        folder.delete(name)
                        target = sidecarName(name, "webm")
                    }
                    folder.write(target) { it.write(bytes) }
                }
                target to wroteTags
            } catch (e: Throwable) {
                // A song written part way (a full drive, a tagger out of memory, a cancel) would look whole: it goes.
                runCatching { folder.delete(target) }
                throw e
            }
        }
        val lrc = sidecarName(written, "lrc")
        withContext(Dispatchers.IO) {
            when {
                synced != null -> try {
                    folder.write(lrc) { it.write(lrcFile(tags, synced).toByteArray()) }
                } catch (e: Throwable) {
                    // An .lrc written part way would look whole, as a song would: it goes.
                    runCatching { folder.delete(lrc) }
                    throw e
                }
                // An .lrc an earlier export left under this name is another song's lyrics, or lyrics since turned down.
                lrc in existing -> folder.delete(lrc)
            }
        }
        return SongOutcome.Written(lyrics = synced != null, tagged = tagged)
    }

    /**
     * Synced lyrics for an .lrc file and plain text for the tag. The listener's chosen source is taken whole, so a source
     * they turned down never comes back as an .lrc; without a choice (or when the chosen one has none), any that has them.
     */
    private suspend fun lyricsOf(trackId: String): Pair<String?, String?> {
        lyrics.choice(trackId)?.let { chosen ->
            val row = lyrics.get(trackId, chosen)
            val synced = row?.synced?.takeIf(String::isNotBlank)
            val plain = row?.plain?.takeIf(String::isNotBlank)
            if (synced != null || plain != null) return synced to plain
        }
        val rows = lyricSources.mapNotNull { lyrics.get(trackId, it) }
        val synced = rows.firstNotNullOfOrNull { it.synced?.takeIf(String::isNotBlank) }
        val plain = rows.firstNotNullOfOrNull { it.plain?.takeIf(String::isNotBlank) }
        return synced to plain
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
                // Off the main thread: names, lyrics and folder listings are worked out per song.
                withContext(Dispatchers.Default) {
                    exporter.export(folderOf(treeUri)) { done, total -> status.value = DownloadExport.Working(done, total) }
                }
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

    override fun names(): Set<String> = folderStep("list the folder") {
        val columns = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) known[cursor.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(parent, cursor.getString(0))
        } ?: throw IOException("Folder cannot be listed")
        known.keys
    }

    override fun write(name: String, content: (OutputStream) -> Unit) {
        val uri = folderStep("create $name") {
            known[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)?.also { known[name] = it }
                ?: throw IOException("Cannot create $name")
        }
        // "wt" truncates, so a shorter file over an older export keeps no stale tail. The content works on bytes held in
        // memory, so an IOException while writing is the folder's (a full drive, a revoked grant).
        val stream = folderStep("open $name") { resolver.openOutputStream(uri, "wt") ?: throw IOException("Cannot write $name") }
        try {
            stream.use { raw ->
                val buffered = raw.buffered()
                content(buffered)
                buffered.flush()
            }
        } catch (e: IOException) {
            throw ExportFolderException("Cannot write $name", e)
        }
    }

    override fun delete(name: String) {
        val uri = known.remove(name) ?: return
        folderStep("delete $name") { DocumentsContract.deleteDocument(resolver, uri) }
    }

    /** A provider call whose failure (I/O, a revoked grant, a provider that is gone) is the folder's. */
    private inline fun <T> folderStep(what: String, step: () -> T): T = try {
        step()
    } catch (e: IOException) {
        throw ExportFolderException("Cannot $what", e)
    } catch (e: SecurityException) {
        throw ExportFolderException("Cannot $what", e)
    } catch (e: IllegalArgumentException) {
        throw ExportFolderException("Cannot $what", e)
    } catch (e: IllegalStateException) {
        throw ExportFolderException("Cannot $what", e)
    }
}
