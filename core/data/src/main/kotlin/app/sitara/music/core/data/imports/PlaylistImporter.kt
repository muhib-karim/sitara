package app.sitara.music.core.data.imports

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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

sealed interface ImportSource {
    val key: String

    data class CataloguePlaylist(val id: String) : ImportSource {
        override val key: String get() = "playlist:$id"
    }

    data class PlaylistFile(val fileName: String, val text: String) : ImportSource {
        override val key: String get() = "file:$fileName"
    }

    data class SpotifyList(val link: SpotifyLink) : ImportSource {
        override val key: String get() = "$SPOTIFY_KEY_PREFIX${link.kind.name.lowercase()}:${link.id}"
    }
}

const val SPOTIFY_KEY_PREFIX = "spotify:"

interface ImportCatalogue {
    suspend fun playlist(id: String): Playlist

    suspend fun song(link: String): Track?

    suspend fun search(query: String): List<Track>
}

class ImportFailedException(val problem: ImportProblem, cause: Throwable? = null) : Exception(problem.name, cause)

class PlaylistImporter(
    private val dao: ImportDao,
    private val catalogue: ImportCatalogue,
    private val clock: () -> Long = System::currentTimeMillis,
    private val spotify: suspend (SpotifyLink) -> SourceSongList = { throw ImportFailedException(ImportProblem.LINK_NOT_RECOGNISED) },
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    val unfinished: Flow<ImportJob?> = dao.unfinished().flatMapLatest<_, ImportJob?> { job -> job?.let { job(it.id) } ?: flowOf(null) }

    fun job(id: Long): Flow<ImportJob?> = combine(dao.observeJob(id), dao.counts(id), dao.reviewRows(id), dao.candidates(id)) { job, counts, review, candidates ->
        job ?: return@combine null
        val byState = counts.associate { MatchState.valueOf(it.state) to it.count }
        val offered = candidates.groupBy({ it.position }) { it.track.toTrack() }
        ImportJob(
            id = job.id,
            name = job.name,
            pending = byState[MatchState.PENDING] ?: 0,
            matched = byState[MatchState.MATCHED] ?: 0,
            uncertain = byState[MatchState.UNCERTAIN] ?: 0,
            notFound = byState[MatchState.NOT_FOUND] ?: 0,
            skipped = byState[MatchState.SKIPPED] ?: 0,
            updatesPlaylist = job.playlistId != null,
            fromSpotify = job.sourceKey.startsWith(SPOTIFY_KEY_PREFIX),
            truncated = job.truncated,
            review = review.map { ImportReviewRow(it.position, it.source(), MatchState.valueOf(it.state), it.match?.toTrack(), offered[it.position].orEmpty()) },
        )
    }

    suspend fun open(source: ImportSource): Long {
        val earlier = dao.jobs(source.key)
        earlier.firstOrNull { !it.finished }?.let { return it.id }
        val (name, rows, truncated) = read(source)
        if (rows.isEmpty()) throw ImportFailedException(ImportProblem.NOTHING_TO_IMPORT)
        val previous = earlier.firstOrNull { it.finished }
        val prevRows = previous?.let { dao.rows(it.id) }.orEmpty().groupBy { it.source() }.mapValues { ArrayDeque(it.value) }
        val carried = rows.map { row ->
            prevRows[row.source()]?.removeFirstOrNull()?.takeIf { it.state in DECIDED }?.let { row.copy(state = it.state, match = it.match) } ?: row
        }
        val entity = ImportJobEntity(sourceKey = source.key, name = name, playlistId = previous?.playlistId?.takeIf { dao.playlistExists(it) }, finished = false, createdAt = clock(), truncated = truncated)
        return dao.create(entity, carried)
    }

    suspend fun match(id: Long) {
        while (true) {
            val row = dao.nextPending(id) ?: return
            val (decided, candidates) = lookUp(row)
            dao.record(decided, candidates)
        }
    }

    suspend fun choose(id: Long, position: Int, track: Track) = dao.choose(id, position, track.toColumns())

    suspend fun skip(id: Long, position: Int) = dao.choose(id, position, null)

    suspend fun finish(id: Long): ImportResult = dao.finish(id, clock())

    suspend fun discard(id: Long) = dao.delete(id)

    private data class SourceRows(val name: String, val rows: List<ImportRowEntity>, val truncated: Boolean = false)

    private suspend fun read(source: ImportSource): SourceRows = when (source) {
        is ImportSource.CataloguePlaylist -> catalogue.playlist(source.id).let { pl ->
            SourceRows(
                pl.title.ifBlank { source.id },
                pl.tracks.take(MAX_SONGS).mapIndexed { i, t -> ImportRowEntity(0, i, t.title, t.artist, t.album, t.durationMs, null, MatchState.MATCHED.name, false, t.toColumns()) },
            )
        }
        is ImportSource.PlaylistFile -> SourceRows(source.fileName.substringBeforeLast('.').ifBlank { source.fileName }, parsePlaylistFile(source.fileName, source.text).pending())
        is ImportSource.SpotifyList -> spotify(source.link).let { SourceRows(it.name.ifBlank { "Spotify playlist" }, it.songs.pending(), it.truncated) }
    }

    private fun List<SourceSong>.pending() = take(MAX_SONGS).mapIndexed { i, s ->
        ImportRowEntity(0, i, s.title, s.artist, s.album, s.durationMs, s.link, MatchState.PENDING.name, false, null)
    }

    private suspend fun lookUp(row: ImportRowEntity): Pair<ImportRowEntity, List<ImportCandidateEntity>> {
        val source = row.source()
        source.link?.let { catalogue.song(it) }?.let { return row.copy(state = MatchState.MATCHED.name, match = it.toColumns()) to emptyList() }
        val query = listOf(source.artist, source.title).filter(String::isNotBlank).joinToString(" ")
        val ranked = if (query.isEmpty()) emptyList() else catalogue.search(query).take(CANDIDATES).map { it to matchScore(source, it) }.sortedByDescending { it.second }
        val (best, score) = ranked.firstOrNull() ?: return row.copy(state = MatchState.NOT_FOUND.name) to emptyList()
        return when {
            score >= CONFIDENT -> row.copy(state = MatchState.MATCHED.name, match = best.toColumns()) to emptyList()
            score >= PLAUSIBLE -> row.copy(state = MatchState.UNCERTAIN.name, needsReview = true, match = best.toColumns()) to
                ranked.mapIndexed { o, (t, _) -> ImportCandidateEntity(row.jobId, row.position, o, t.toColumns()) }
            else -> row.copy(state = MatchState.NOT_FOUND.name) to emptyList()
        }
    }

    companion object {
        const val MAX_SONGS = 2_000
        private const val CANDIDATES = 5
        private val DECIDED = setOf(MatchState.MATCHED.name, MatchState.SKIPPED.name)
    }
}
