package app.sitara.music.core.data.imports

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import app.sitara.music.core.data.library.PlaylistEntity
import app.sitara.music.core.data.library.PlaylistEntryEntity
import app.sitara.music.core.data.library.TrackColumns
import app.sitara.music.core.data.library.toColumns
import app.sitara.music.core.data.library.toTrack
import app.sitara.music.core.model.ImportJob
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.ImportReviewRow
import app.sitara.music.core.model.MatchState
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.Track
import java.net.URI
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

const val SPOTIFY_KEY_PREFIX = "spotify:"
const val CONFIDENT = 0.8f
const val PLAUSIBLE = 0.45f

@Entity(tableName = "import_jobs", indices = [Index("source_key")])
data class ImportJobEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, @ColumnInfo(name = "source_key") val sourceKey: String, val name: String, @ColumnInfo(name = "playlist_id") val playlistId: Long?, val finished: Boolean, @ColumnInfo(name = "created_at") val createdAt: Long, @ColumnInfo(defaultValue = "0") val truncated: Boolean = false)

@Entity(tableName = "import_rows", primaryKeys = ["job_id", "position"], foreignKeys = [ForeignKey(entity = ImportJobEntity::class, parentColumns = ["id"], childColumns = ["job_id"], onDelete = ForeignKey.CASCADE)])
data class ImportRowEntity(@ColumnInfo(name = "job_id") val jobId: Long, val position: Int, val title: String, val artist: String, val album: String, @ColumnInfo(name = "duration_ms") val durationMs: Long?, val link: String?, val state: String, @ColumnInfo(name = "needs_review") val needsReview: Boolean, @Embedded(prefix = "match_") val match: TrackColumns?) { fun source() = SourceSong(title, artist, album, durationMs, link) }

@Entity(tableName = "import_candidates", primaryKeys = ["job_id", "position", "ordinal"], foreignKeys = [ForeignKey(entity = ImportJobEntity::class, parentColumns = ["id"], childColumns = ["job_id"], onDelete = ForeignKey.CASCADE)])
data class ImportCandidateEntity(@ColumnInfo(name = "job_id") val jobId: Long, val position: Int, val ordinal: Int, @Embedded(prefix = "track_") val track: TrackColumns)

data class StateCountRow(val state: String, val count: Int)

@Dao abstract class ImportDao {
    @Query("SELECT * FROM import_jobs WHERE finished = 0 ORDER BY id DESC LIMIT 1") abstract fun unfinished(): Flow<ImportJobEntity?>
    @Query("SELECT * FROM import_jobs WHERE id = :id") abstract fun observeJob(id: Long): Flow<ImportJobEntity?>
    @Query("SELECT * FROM import_jobs WHERE id = :id") abstract suspend fun job(id: Long): ImportJobEntity?
    @Query("SELECT * FROM import_jobs WHERE source_key = :key ORDER BY id DESC") abstract suspend fun jobs(key: String): List<ImportJobEntity>
    @Query("SELECT state, COUNT(*) AS count FROM import_rows WHERE job_id = :id GROUP BY state") abstract fun counts(id: Long): Flow<List<StateCountRow>>
    @Query("SELECT * FROM import_rows WHERE job_id = :id AND needs_review = 1 ORDER BY position") abstract fun reviewRows(id: Long): Flow<List<ImportRowEntity>>
    @Query("SELECT * FROM import_candidates WHERE job_id = :id ORDER BY position, ordinal") abstract fun candidates(id: Long): Flow<List<ImportCandidateEntity>>
    @Query("SELECT * FROM import_rows WHERE job_id = :id AND state = 'PENDING' ORDER BY position LIMIT 1") abstract suspend fun nextPending(id: Long): ImportRowEntity?
    @Query("SELECT * FROM import_rows WHERE job_id = :id ORDER BY position") abstract suspend fun rows(id: Long): List<ImportRowEntity>
    @Query("SELECT * FROM import_rows WHERE job_id = :id AND position = :position") abstract suspend fun row(id: Long, position: Int): ImportRowEntity?
    @Insert abstract suspend fun insert(job: ImportJobEntity): Long; @Insert abstract suspend fun insertRows(rows: List<ImportRowEntity>)
    @Update abstract suspend fun update(row: ImportRowEntity); @Insert(onConflict = OnConflictStrategy.REPLACE) abstract suspend fun insertCandidates(candidates: List<ImportCandidateEntity>)
    @Query("DELETE FROM import_jobs WHERE id = :id") abstract suspend fun delete(id: Long)
    @Query("DELETE FROM import_jobs WHERE source_key = :key AND id != :keep") abstract suspend fun deleteOthers(key: String, keep: Long)
    @Query("UPDATE import_jobs SET finished = 1, playlist_id = :playlistId WHERE id = :id") abstract suspend fun markFinished(id: Long, playlistId: Long)
    @Query("SELECT EXISTS(SELECT 1 FROM playlists WHERE id = :id)") abstract suspend fun playlistExists(id: Long): Boolean
    @Insert abstract suspend fun insert(playlist: PlaylistEntity): Long; @Query("DELETE FROM playlist_entries WHERE playlist_id = :id") abstract suspend fun clearEntries(id: Long)
    @Insert abstract suspend fun insertEntries(entries: List<PlaylistEntryEntity>); @Query("UPDATE playlists SET updated_at = :at WHERE id = :id") abstract suspend fun touch(id: Long, at: Long)
    @Transaction open suspend fun create(job: ImportJobEntity, rows: List<ImportRowEntity>): Long { val id = insert(job); insertRows(rows.map { it.copy(jobId = id) }); return id }
    @Transaction open suspend fun record(row: ImportRowEntity, candidates: List<ImportCandidateEntity>) { update(row); insertCandidates(candidates) }
    @Transaction open suspend fun finish(id: Long, at: Long): ImportResult {
        val current = checkNotNull(job(id)) { "No import $id" }; val rows = rows(id); check(rows.none { it.state == MatchState.PENDING.name }) { "Import $id is still looking songs up" }
        val tracks = rows.filter { it.state == MatchState.MATCHED.name }.mapNotNull { it.match }; val truncatedSpotify = current.truncated && current.sourceKey.startsWith(SPOTIFY_KEY_PREFIX)
        if (current.finished) return ImportResult(checkNotNull(current.playlistId), current.name, tracks.size, true, truncatedSpotify)
        val existing = current.playlistId?.takeIf { playlistExists(it) }; val playlistId = existing ?: insert(PlaylistEntity(name = current.name, createdAt = at, updatedAt = at))
        clearEntries(playlistId); insertEntries(tracks.mapIndexed { pos, t -> PlaylistEntryEntity(playlistId, pos, t, at) }); touch(playlistId, at); markFinished(id, playlistId); deleteOthers(current.sourceKey, id)
        return ImportResult(playlistId, current.name, tracks.size, existing != null, truncatedSpotify)
    }
    @Transaction open suspend fun choose(id: Long, position: Int, track: TrackColumns?) { if (job(id)?.finished != false) return; val row = row(id, position) ?: return; update(row.copy(state = if (track == null) MatchState.SKIPPED.name else MatchState.MATCHED.name, match = track ?: row.match)) }
}

sealed interface ImportSource {
    val key: String
    data class CataloguePlaylist(val id: String) : ImportSource { override val key get() = "playlist:$id" }
    data class PlaylistFile(val fileName: String, val text: String) : ImportSource { override val key get() = "file:$fileName" }
    data class SpotifyList(val link: SpotifyLink) : ImportSource { override val key get() = "$SPOTIFY_KEY_PREFIX${link.kind.name.lowercase()}:${link.id}" }
    data class SpotifyTrack(val id: String) : ImportSource { override val key get() = "${SPOTIFY_KEY_PREFIX}track:$id" }
}
interface ImportCatalogue { suspend fun playlist(id: String): Playlist; suspend fun song(link: String): Track?; suspend fun search(query: String): List<Track> }
class ImportFailedException(val problem: ImportProblem, cause: Throwable? = null) : Exception(problem.name, cause)

class PlaylistImporter(
    private val dao: ImportDao, private val catalogue: ImportCatalogue, private val clock: () -> Long = System::currentTimeMillis,
    private val spotifyTrack: suspend (String) -> SourceSongList = { throw ImportFailedException(ImportProblem.SPOTIFY_SONG_LINK) },
    private val spotify: suspend (SpotifyLink) -> SourceSongList = { throw ImportFailedException(ImportProblem.LINK_NOT_RECOGNISED) },
) {
    @OptIn(ExperimentalCoroutinesApi::class) val unfinished: Flow<ImportJob?> = dao.unfinished().flatMapLatest { it?.let { job(it.id) } ?: flowOf(null) }
    fun job(id: Long): Flow<ImportJob?> = combine(dao.observeJob(id), dao.counts(id), dao.reviewRows(id), dao.candidates(id)) { job, counts, review, candidates ->
        job ?: return@combine null; val byState = counts.associate { MatchState.valueOf(it.state) to it.count }; val offered = candidates.groupBy({ it.position }) { it.track.toTrack() }
        ImportJob(job.id, job.name, byState[MatchState.PENDING] ?: 0, byState[MatchState.MATCHED] ?: 0, byState[MatchState.UNCERTAIN] ?: 0, byState[MatchState.NOT_FOUND] ?: 0, byState[MatchState.SKIPPED] ?: 0, job.playlistId != null, review.map { ImportReviewRow(it.position, it.source(), MatchState.valueOf(it.state), it.match?.toTrack(), offered[it.position].orEmpty()) }, job.sourceKey.startsWith(SPOTIFY_KEY_PREFIX), job.truncated)
    }
    suspend fun open(source: ImportSource): Long {
        val earlier = dao.jobs(source.key); earlier.firstOrNull { !it.finished }?.let { return it.id }
        val (name, rows, truncated) = read(source); if (rows.isEmpty()) throw ImportFailedException(ImportProblem.NOTHING_TO_IMPORT)
        val previous = earlier.firstOrNull { it.finished }; val prevRows = previous?.let { dao.rows(it.id) }.orEmpty().groupBy { it.source() }.mapValues { ArrayDeque(it.value) }
        val carried = rows.map { row -> prevRows[row.source()]?.removeFirstOrNull()?.takeIf { it.state in DECIDED }?.let { row.copy(state = it.state, match = it.match) } ?: row }
        return dao.create(ImportJobEntity(sourceKey = source.key, name = name, playlistId = previous?.playlistId?.takeIf { dao.playlistExists(it) }, finished = false, createdAt = clock(), truncated = truncated), carried)
    }
    suspend fun match(id: Long) {
        val pending = dao.rows(id).filter { it.state == MatchState.PENDING.name }
        if (pending.isEmpty()) return
        val semaphore = Semaphore(MATCH_CONCURRENCY)
        for (batch in pending.chunked(MATCH_BATCH_SIZE)) {
            val aborted = AtomicBoolean(false)
            coroutineScope {
                val results = batch.map { row ->
                    async {
                        semaphore.withPermit {
                            if (aborted.get()) return@withPermit null
                            try {
                                Result.success(lookUp(row))
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                aborted.set(true)
                                Result.failure(e)
                            }
                        }
                    }
                }
                for (deferred in results) {
                    val outcome = deferred.await() ?: break
                    val (decided, cands) = outcome.getOrElse { throw it }
                    dao.record(decided, cands)
                }
            }
        }
    }
    suspend fun choose(id: Long, position: Int, track: Track) = dao.choose(id, position, track.toColumns())
    suspend fun skip(id: Long, position: Int) = dao.choose(id, position, null)
    suspend fun finish(id: Long) = dao.finish(id, clock()); suspend fun discard(id: Long) = dao.delete(id)
    private class SourceRows(val name: String, val rows: List<ImportRowEntity>, val truncated: Boolean = false) { operator fun component1() = name; operator fun component2() = rows; operator fun component3() = truncated }
    private suspend fun read(source: ImportSource): SourceRows = when (source) {
        is ImportSource.CataloguePlaylist -> catalogue.playlist(source.id).let { pl -> SourceRows(pl.title.ifBlank { source.id }, pl.tracks.take(MAX_SONGS).mapIndexed { i, t -> ImportRowEntity(0, i, t.title, t.artist, t.album, t.durationMs, null, MatchState.MATCHED.name, false, t.toColumns()) }) }
        is ImportSource.PlaylistFile -> SourceRows(source.fileName.substringBeforeLast('.').ifBlank { source.fileName }, parsePlaylistFile(source.fileName, source.text).pending())
        is ImportSource.SpotifyList -> spotify(source.link).let { SourceRows(it.name.ifBlank { "Spotify playlist" }, it.songs.pending(), it.truncated) }
        is ImportSource.SpotifyTrack -> spotifyTrack(source.id).let { SourceRows(it.name.ifBlank { "Spotify track" }, it.songs.pending(), false) }
    }
    private fun List<SourceSong>.pending() = take(MAX_SONGS).mapIndexed { i, s -> ImportRowEntity(0, i, s.title, s.artist, s.album, s.durationMs, s.link, MatchState.PENDING.name, false, null) }
    private suspend fun lookUp(row: ImportRowEntity): Pair<ImportRowEntity, List<ImportCandidateEntity>> {
        val source = row.source(); source.link?.let { catalogue.song(it) }?.let { return row.copy(state = MatchState.MATCHED.name, match = it.toColumns()) to emptyList() }
        val query = listOf(source.artist, source.title).filter(String::isNotBlank).joinToString(" ")
        val ranked = if (query.isEmpty()) emptyList() else catalogue.search(query).take(5).map { it to matchScore(source, it) }.sortedByDescending { it.second }
        val (best, score) = ranked.firstOrNull() ?: return row.copy(state = MatchState.NOT_FOUND.name) to emptyList()
        return when {
            score >= CONFIDENT -> row.copy(state = MatchState.MATCHED.name, match = best.toColumns()) to emptyList()
            score >= PLAUSIBLE -> row.copy(state = MatchState.UNCERTAIN.name, needsReview = true, match = best.toColumns()) to ranked.mapIndexed { o, (t, _) -> ImportCandidateEntity(row.jobId, row.position, o, t.toColumns()) }
            else -> row.copy(state = MatchState.NOT_FOUND.name) to emptyList()
        }
    }
    companion object {
        const val MAX_SONGS = 2_000
        private const val MATCH_CONCURRENCY = 6
        private const val MATCH_BATCH_SIZE = 12
        private val DECIDED = setOf(MatchState.MATCHED.name, MatchState.SKIPPED.name)
    }
}

fun matchScore(source: SourceSong, candidate: Track): Float {
    val parts = buildList {
        add(0.6 to overlap(words(cleanTitle(source.title)), words(cleanTitle(withoutArtistPrefix(candidate.title, source.artist)))))
        if (source.artist.isNotBlank()) add(0.3 to artistSimilarity(source.artist, candidate.artist))
        source.durationMs?.takeIf { candidate.durationMs > 0 }?.let { add(0.1 to (1.0 - (abs(it - candidate.durationMs) / 1_000.0 - 3.0) / 27.0).coerceIn(0.0, 1.0)) }
    }
    return (parts.sumOf { (w, s) -> w * s } / parts.sumOf { it.first }).toFloat()
}

private val LATIN_ACCENTS = Regex("(?<=\\p{IsLatin})\\p{Mn}+"); private val BRACKETED = Regex("\\([^)]*\\)|\\[[^\\]]*\\]|\\{[^}]*\\}")
private val FEATURING = Regex("\\s(feat|ft|featuring)\\.?\\s.*$", RegexOption.IGNORE_CASE); private val VERSION_SUFFIX = Regex("\\s[-–—]\\s.*\\b(remaster(ed)?|mono|stereo|radio edit|single version)\\b.*$", RegexOption.IGNORE_CASE)
private val NON_WORD = Regex("[^\\p{L}\\p{N}\\p{M}]+"); private val ARTIST_SEP = Regex("\\s*(,|&|;|/|\\sx\\s|\\sand\\s|\\sfeat\\.?\\s|\\sft\\.?\\s|\\swith\\s)\\s*", RegexOption.IGNORE_CASE); private val CHANNEL_SUFFIX = Regex("(\\s-\\stopic|vevo|\\sofficial)$", RegexOption.IGNORE_CASE)
internal fun words(text: String) = LATIN_ACCENTS.replace(Normalizer.normalize(text, Normalizer.Form.NFKD), "").lowercase(Locale.ROOT).split(NON_WORD).filter(String::isNotEmpty).toSet()
private fun cleanTitle(t: String) = BRACKETED.replace(VERSION_SUFFIX.replace(FEATURING.replace(t, ""), ""), " ")
private fun withoutArtistPrefix(t: String, a: String): String { val at = t.indexOf(" - "); if (at < 0 || a.isBlank()) return t; val tg = artistNames(a); return if (artistNames(t.substring(0, at)).any { it in tg }) t.substring(at + 3) else t }
private fun overlap(a: Set<String>, b: Set<String>) = if (a.isEmpty() || b.isEmpty()) 0.0 else 2.0 * a.intersect(b).size / (a.size + b.size)
private fun artistNames(c: String) = c.split(ARTIST_SEP).map { n -> words(CHANNEL_SUFFIX.replace(n.trim(), "")).filter { it != "the" }.joinToString("") }.filter(String::isNotEmpty).toSet()
private fun artistSimilarity(s: String, c: String) = artistNames(c).let { ca -> if (artistNames(s).any { it in ca }) 1.0 else overlap(words(s), words(c)) }

fun parsePlaylistFile(fileName: String, text: String): List<SourceSong> = when (fileName.substringAfterLast('.', "").lowercase()) {
    "m3u", "m3u8" -> parseM3u(text)
    "csv", "tsv", "txt" -> parseCsv(text)
    "pls" -> parsePls(text)
    "xspf" -> parseXspf(text)
    "json", "jspf" -> parseJsonPlaylist(text)
    else -> {
        val trimmed = text.removePrefix("\uFEFF").trimStart()
        when {
            trimmed.startsWith("#EXT", ignoreCase = true) -> parseM3u(text)
            trimmed.startsWith("[playlist]", ignoreCase = true) -> parsePls(text)
            trimmed.startsWith("{") || trimmed.startsWith("[") -> parseJsonPlaylist(text)
            trimmed.startsWith("<") && (trimmed.contains("<playlist", ignoreCase = true) || trimmed.contains("<trackList", ignoreCase = true)) -> parseXspf(text)
            else -> parseCsv(text)
        }
    }
}

fun parseM3u(text: String): List<SourceSong> {
    val songs = mutableListOf<SourceSong>(); var info: String? = null
    for (raw in fileLines(text)) {
        val line = raw.trim()
        when {
            line.isEmpty() || (line.startsWith("#") && !line.startsWith("#EXTINF:", true)) -> Unit
            line.startsWith("#EXTINF:", true) -> info = line.substring(8)
            else -> {
                val web = isWebUrl(line); val sec = info?.substringBefore(',')?.trim()?.substringBefore(' ')?.toLongOrNull()?.takeIf { it > 0 }
                val disp = info?.substringAfter(',', "")?.trim()?.takeIf { it.isNotEmpty() } ?: if (web) "" else fileStem(line)
                val (artist, title) = splitArtistTitle(disp)
                songs += SourceSong(title = title, artist = artist, durationMs = sec?.times(1_000), link = line.takeIf { web }); info = null
            }
        }
    }
    return songs
}

fun parsePls(text: String): List<SourceSong> {
    class PlsEntry(var file: String = "", var title: String = "", var lengthSec: Long? = null)
    val entries = linkedMapOf<Int, PlsEntry>()
    for (raw in fileLines(text)) {
        val line = raw.trim()
        if (line.isEmpty() || line.startsWith(";") || line.startsWith("#") || line.equals("[playlist]", ignoreCase = true)) continue
        val m = PLS_FIELD.matchEntire(line) ?: continue
        val idx = m.groupValues[2].toIntOrNull() ?: continue
        val entry = entries.getOrPut(idx) { PlsEntry() }
        val value = m.groupValues[3].trim()
        when (m.groupValues[1].lowercase(Locale.ROOT)) {
            "file" -> entry.file = value
            "title" -> entry.title = value
            "length" -> entry.lengthSec = value.toLongOrNull()?.takeIf { it > 0 }
        }
    }
    return entries.entries.sortedBy { it.key }.mapNotNull { (_, e) ->
        val web = e.file.takeIf(::isWebUrl)
        val disp = e.title.ifEmpty { if (web != null) "" else fileStem(e.file) }
        val (artist, title) = splitArtistTitle(disp)
        if (title.isEmpty() && web == null) null else SourceSong(title = title, artist = artist, durationMs = e.lengthSec?.times(1_000L), link = web)
    }
}

fun parseXspf(text: String): List<SourceSong> {
    val src = text.removePrefix("\uFEFF")
    val songs = mutableListOf<SourceSong>()
    var i = 0
    var inTrack = false
    var depth = 0
    var currentTag: String? = null
    val textBuf = StringBuilder()
    var title = ""
    var creator = ""
    var album = ""
    var duration = ""
    var location = ""
    while (i < src.length) {
        if (src.startsWith("<!--", i)) {
            val end = src.indexOf("-->", i + 4)
            i = if (end < 0) src.length else end + 3
            continue
        }
        if (src.startsWith("<![CDATA[", i)) {
            val end = src.indexOf("]]>", i + 9)
            val chunkEnd = if (end < 0) src.length else end
            if (inTrack && depth == 2 && currentTag != null) textBuf.append(src, i + 9, chunkEnd)
            i = if (end < 0) src.length else end + 3
            continue
        }
        if (src[i] == '<') {
            val close = src.indexOf('>', i + 1)
            if (close < 0) break
            val rawTag = src.substring(i + 1, close).trim()
            i = close + 1
            if (rawTag.isEmpty() || rawTag.startsWith("?") || rawTag.startsWith("!")) continue
            val isClosing = rawTag.startsWith("/")
            val isSelfClosing = !isClosing && rawTag.endsWith("/")
            val name = rawTag.trimStart('/').trimEnd('/').substringBefore(' ').substringBefore('\t').substringBefore('\n').substringBefore('\r').substringAfter(':').lowercase(Locale.ROOT)
            if (!inTrack) {
                if (!isClosing && !isSelfClosing && name == "track") {
                    inTrack = true; depth = 1; currentTag = null; textBuf.clear()
                    title = ""; creator = ""; album = ""; duration = ""; location = ""
                }
                continue
            }
            if (isSelfClosing) continue
            if (isClosing) {
                if (depth == 2 && currentTag == name) {
                    val value = decodeXmlEntities(textBuf.toString()).trim()
                    when (name) {
                        "title" -> if (title.isEmpty()) title = value
                        "creator" -> if (creator.isEmpty()) creator = value
                        "album" -> if (album.isEmpty()) album = value
                        "duration" -> if (duration.isEmpty()) duration = value
                        "location" -> if (location.isEmpty()) location = value
                    }
                    currentTag = null; textBuf.clear()
                }
                depth--
                if (depth <= 0) {
                    inTrack = false; depth = 0
                    val web = location.takeIf(::isWebUrl)
                    val (pathArtist, pathTitle) = if (title.isEmpty() && location.isNotEmpty() && web == null) splitArtistTitle(fileStem(location)) else "" to title
                    val finalTitle = title.ifEmpty { pathTitle }
                    val finalArtist = creator.ifEmpty { pathArtist }
                    if (finalTitle.isNotEmpty() || web != null) {
                        songs += SourceSong(finalTitle, finalArtist, album, duration.toLongOrNull()?.takeIf { it > 0 }, web)
                    }
                }
            } else {
                depth++
                if (depth == 2 && name in XSPF_FIELDS) {
                    currentTag = name; textBuf.clear()
                }
            }
        } else {
            val nextTag = src.indexOf('<', i)
            val end = if (nextTag < 0) src.length else nextTag
            if (inTrack && depth == 2 && currentTag != null) textBuf.append(src, i, end)
            i = end
        }
    }
    return songs
}

fun parseJsonPlaylist(text: String): List<SourceSong> {
    val root = JsonReader(text.removePrefix("\uFEFF")).parseOrNull() ?: return emptyList()
    val rawTracks = mutableListOf<Pair<Map<String, Any?>, Boolean>>()
    collectJsonTracks(root, jspf = false, out = rawTracks)
    return rawTracks.mapNotNull { (map, isJspf) -> jsonMapToSong(map, isJspf) }
}

private fun collectJsonTracks(node: Any?, jspf: Boolean, out: MutableList<Pair<Map<String, Any?>, Boolean>>) {
    when (node) {
        is List<*> -> for (item in node) {
            if (item is Map<*, *>) {
                val m = item.asStringKeyed() ?: continue
                val childList = (m["songs"] as? List<*>) ?: (m["tracks"] as? List<*>) ?: (m["items"] as? List<*>) ?: (m["track"] as? List<*>)
                when {
                    m["playlist"] is Map<*, *> -> collectJsonTracks(m["playlist"], jspf = true, out = out)
                    childList != null -> collectJsonTracks(childList, jspf = jspf || m.containsKey("track"), out = out)
                    else -> out += m to (jspf || m.containsKey("creator"))
                }
            }
        }
        is Map<*, *> -> {
            val m = node.asStringKeyed() ?: return
            (m["playlists"] as? List<*>)?.let { collectJsonTracks(it, jspf = jspf, out = out); return }
            (m["playlist"] as? Map<*, *>)?.let { collectJsonTracks(it, jspf = true, out = out); return }
            (m["data"] as? Map<*, *>)?.let { collectJsonTracks(it, jspf = jspf, out = out); return }
            (m["data"] as? List<*>)?.let { collectJsonTracks(it, jspf = jspf, out = out); return }
            val list = (m["songs"] as? List<*>) ?: (m["tracks"] as? List<*>) ?: (m["items"] as? List<*>) ?: (m["track"] as? List<*>)
            if (list != null) collectJsonTracks(list, jspf = jspf || m.containsKey("track"), out = out)
        }
    }
}

private fun jsonMapToSong(raw: Map<String, Any?>, isJspf: Boolean): SourceSong? {
    val m = ((raw["track"] as? Map<*, *>) ?: (raw["song"] as? Map<*, *>))?.asStringKeyed() ?: raw
    val title = firstNonBlank(m, "title", "trackName", "track_name", "name", "songTitle", "song_title", "song", "track")
    val artist = extractJsonArtists(m)
    val album = extractJsonName(m["album"]) ?: firstNonBlank(m, "albumName", "album_name", "release")
    val durationMs = extractJsonDurationMs(m, isJspf || m.containsKey("creator"))
    val link = extractJsonLink(m)
    return if (title.isEmpty() && link == null) null else SourceSong(title, artist, album, durationMs, link)
}

private fun firstNonBlank(m: Map<String, Any?>, vararg keys: String): String {
    for (k in keys) {
        val v = m[k]
        if (v is String) {
            val t = v.trim()
            if (t.isNotEmpty()) return t
        }
    }
    return ""
}

private fun extractJsonName(v: Any?): String? = when (v) {
    is String -> v.trim().takeIf { it.isNotEmpty() }
    is Map<*, *> -> v.asStringKeyed()?.let { firstNonBlank(it, "name", "title").takeIf(String::isNotEmpty) }
    else -> null
}

private fun extractJsonArtists(m: Map<String, Any?>): String {
    for (k in listOf("artist", "creator", "artistName", "artist_name", "author", "uploader")) {
        extractJsonName(m[k])?.let { return it }
    }
    val list = (m["artists"] as? List<*>) ?: (m["creators"] as? List<*>)
    if (list != null) {
        val joined = list.mapNotNull(::extractJsonName).joinToString(", ")
        if (joined.isNotEmpty()) return joined
    }
    return firstNonBlank(m, "artists", "creators")
}

private fun extractJsonDurationMs(m: Map<String, Any?>, msDefault: Boolean): Long? {
    for (k in listOf("durationMs", "duration_ms", "lengthMs", "length_ms")) {
        when (val v = m[k]) {
            is Number -> return v.toLong().takeIf { it > 0 }
            is String -> return clockMs(v) ?: v.trim().toLongOrNull()?.takeIf { it > 0 }
        }
    }
    for (k in listOf("durationSec", "duration_sec", "seconds")) {
        when (val v = m[k]) {
            is Number -> return v.toLong().takeIf { it > 0 }?.times(1_000L)
            is String -> return clockMs(v) ?: v.trim().toLongOrNull()?.takeIf { it > 0 }?.times(1_000L)
        }
    }
    for (k in listOf("duration", "length", "time")) {
        when (val v = m[k]) {
            is Number -> {
                val n = v.toLong()
                if (n <= 0L) continue
                return if (msDefault || n >= 10_000L) n else n * 1_000L
            }
            is String -> {
                val parsed = clockMs(v) ?: v.trim().toLongOrNull()?.let { n ->
                    when {
                        n <= 0L -> null
                        msDefault || n >= 10_000L -> n
                        else -> n * 1_000L
                    }
                }
                if (parsed != null) return parsed
            }
        }
    }
    return null
}

private fun extractJsonLink(m: Map<String, Any?>): String? {
    for (k in listOf("url", "link", "youtubeUrl", "youtube_url", "videoUrl", "location")) {
        when (val v = m[k]) {
            is String -> v.trim().takeIf(::isWebUrl)?.let { return it }
            is List<*> -> v.filterIsInstance<String>().firstNotNullOfOrNull { it.trim().takeIf(::isWebUrl) }?.let { return it }
        }
    }
    return null
}

private fun Map<*, *>.asStringKeyed(): Map<String, Any?>? = entries.associate { (k, v) -> (k as? String ?: return null) to v }

private fun splitArtistTitle(disp: String): Pair<String, String> =
    disp.indexOf(" - ").let { at -> if (at < 0) "" to disp else disp.substring(0, at).trim() to disp.substring(at + 3).trim() }

private fun decodeXmlEntities(s: String): String =
    if ('&' !in s) {
        s
    } else {
        XML_ENTITY.replace(s) { m ->
            when (val ref = m.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> {
                    val code = when {
                        ref.startsWith("#x", ignoreCase = true) -> ref.substring(2).toIntOrNull(16)
                        ref.startsWith("#") -> ref.substring(1).toIntOrNull(10)
                        else -> null
                    }
                    code?.takeIf { it in 1..0x10FFFF }?.let { String(Character.toChars(it)) } ?: m.value
                }
            }
        }
    }

private val PLS_FIELD = Regex("^(file|title|length)(\\d+)\\s*=(.*)$", RegexOption.IGNORE_CASE)
private val XSPF_FIELDS = setOf("title", "creator", "album", "duration", "location")
private val XML_ENTITY = Regex("&(#x[0-9A-Fa-f]+|#[0-9]+|amp|lt|gt|quot|apos);")

private class JsonReader(private val src: String) {
    private var i = 0
    fun parseOrNull(): Any? = runCatching {
        val v = readValue(0)
        skipWs()
        if (i != src.length) null else v
    }.getOrNull()

    private fun readValue(depth: Int): Any? {
        require(depth <= 64)
        skipWs()
        if (i >= src.length) error("eof")
        return when (src[i]) {
            '{' -> readObject(depth + 1)
            '[' -> readArray(depth + 1)
            '"' -> readString()
            't' -> { require(src.startsWith("true", i)); i += 4; true }
            'f' -> { require(src.startsWith("false", i)); i += 5; false }
            'n' -> { require(src.startsWith("null", i)); i += 4; null }
            '-', in '0'..'9' -> readNumber()
            else -> error("unexpected")
        }
    }

    private fun readObject(depth: Int): Map<String, Any?> {
        i++
        skipWs()
        val map = LinkedHashMap<String, Any?>()
        if (i < src.length && src[i] == '}') { i++; return map }
        while (true) {
            skipWs()
            require(i < src.length && src[i] == '"')
            val key = readString()
            skipWs()
            require(i < src.length && src[i] == ':')
            i++
            map[key] = readValue(depth)
            skipWs()
            require(i < src.length)
            when (src[i]) {
                ',' -> i++
                '}' -> { i++; return map }
                else -> error("bad object")
            }
        }
    }

    private fun readArray(depth: Int): List<Any?> {
        i++
        skipWs()
        val list = mutableListOf<Any?>()
        if (i < src.length && src[i] == ']') { i++; return list }
        while (true) {
            list += readValue(depth)
            skipWs()
            require(i < src.length)
            when (src[i]) {
                ',' -> i++
                ']' -> { i++; return list }
                else -> error("bad array")
            }
        }
    }

    private fun readString(): String {
        i++
        val sb = StringBuilder()
        while (i < src.length) {
            when (val c = src[i++]) {
                '"' -> return sb.toString()
                '\\' -> {
                    require(i < src.length)
                    when (val e = src[i++]) {
                        '"', '\\', '/' -> sb.append(e)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(i + 4 <= src.length)
                            sb.append(src.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> error("bad escape")
                    }
                }
                else -> {
                    require(c.code >= 0x20)
                    sb.append(c)
                }
            }
        }
        error("unterminated string")
    }

    private fun readNumber(): Number {
        val start = i
        if (src[i] == '-') i++
        while (i < src.length && src[i] in '0'..'9') i++
        var isFloat = false
        if (i < src.length && src[i] == '.') {
            isFloat = true
            i++
            while (i < src.length && src[i] in '0'..'9') i++
        }
        if (i < src.length && (src[i] == 'e' || src[i] == 'E')) {
            isFloat = true
            i++
            if (i < src.length && (src[i] == '+' || src[i] == '-')) i++
            while (i < src.length && src[i] in '0'..'9') i++
        }
        val token = src.substring(start, i)
        return if (isFloat) token.toDouble() else token.toLongOrNull() ?: token.toDouble()
    }

    private fun skipWs() {
        while (i < src.length && src[i] in " \t\r\n") i++
    }
}

private fun clockMs(s: String) = s.trim().split(':').map { it.toLongOrNull() ?: return null }.takeIf { it.size in 1..3 }?.fold(0L) { tot, p -> tot * 60 + p }?.takeIf { it > 0 }?.times(1_000)

fun parseCsv(text: String): List<SourceSong> {
    val clean = text.removePrefix("\uFEFF"); val records = csvRecords(clean, delimiterOf(fileLines(clean).firstOrNull().orEmpty())).filter { r -> r.any { it.isNotBlank() } }
    val cols = records.firstOrNull()?.map { it.lowercase().filter(Char::isLetter) }?.takeIf { h -> h.any { it in H_TITLE } }?.let(CsvCols::of)
    return records.drop(if (cols != null) 1 else 0).mapNotNull { (cols ?: CsvCols.POS).song(it) }
}

private fun isWebUrl(s: String) = s.startsWith("http://", true) || s.startsWith("https://", true)
private fun fileLines(text: String) = text.removePrefix("\uFEFF").split("\r\n", "\n", "\r")
private fun fileStem(loc: String) = (if (loc.startsWith("file:", true)) runCatching { URI(loc).path }.getOrNull() ?: loc else loc).substringAfterLast('/').substringAfterLast('\\').let { if (it.substringAfterLast('.', "").length in 1..4) it.substringBeforeLast('.') else it }.replace('_', ' ').trim()
private fun delimiterOf(line: String): Char { var q = false; val c = mutableMapOf(',' to 0, ';' to 0, '\t' to 0); for (ch in line) when { ch == '"' -> q = !q; !q && ch in c -> c[ch] = c.getValue(ch) + 1 }; return c.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key ?: ',' }
private fun csvRecords(text: String, delim: Char): List<List<String>> {
    val out = mutableListOf<List<String>>(); var rec = mutableListOf<String>(); val f = StringBuilder(); var q = false; var i = 0
    while (i < text.length) {
        val c = text[i]; when { q && c == '"' && text.getOrNull(i + 1) == '"' -> { f.append('"'); i++ }; c == '"' && q -> q = false; c == '"' && f.isBlank() -> { f.clear(); q = true }; q -> f.append(c); c == delim -> rec += f.toString().also { f.clear() }; c == '\r' || c == '\n' -> { if (c == '\r' && text.getOrNull(i + 1) == '\n') i++; rec += f.toString().also { f.clear() }; out += rec; rec = mutableListOf() }; else -> f.append(c) }; i++
    }
    if (f.isNotEmpty() || rec.isNotEmpty()) out += rec + f.toString(); return out
}

private val H_TITLE = setOf("title", "track", "trackname", "tracktitle", "song", "songname", "songtitle", "name")
private val H_ARTIST = setOf("artist", "artists", "artistname", "artistnames", "performer"); private val H_ALBUM = setOf("album", "albumname", "albumtitle")
private val H_DUR_MS = setOf("durationms", "lengthms"); private val H_DUR = setOf("duration", "length", "time"); private val H_LINK = setOf("url", "link", "youtube", "youtubeurl", "youtubelink", "videourl")
private class CsvCols(val title: Int, val artist: Int, val album: Int, val durMs: Int, val dur: Int, val link: Int) {
    fun song(rec: List<String>): SourceSong? {
        val col = { i: Int -> rec.getOrNull(i)?.trim().orEmpty() }
        val t = col(title)
        val l = col(link).takeIf(::isWebUrl)
        return if (t.isEmpty() && l == null) null else SourceSong(t, col(artist), col(album), col(durMs).toLongOrNull()?.takeIf { it > 0 } ?: clockMs(col(dur)), l)
    }
    companion object { val POS = CsvCols(0, 1, 2, -1, -1, -1); fun of(h: List<String>) = CsvCols(h.indexOfFirst { it in H_TITLE }, h.indexOfFirst { it in H_ARTIST }, h.indexOfFirst { it in H_ALBUM }, h.indexOfFirst { it in H_DUR_MS }, h.indexOfFirst { it in H_DUR }, h.indexOfFirst { it in H_LINK }) }
}
