package app.sitara.music.core.data.imports

import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import kotlin.math.abs

/**
 * A copy of [song] the listener already has among [candidates] (their songs on the phone and downloads), for when
 * YouTube will not stream it: the most likely by the import's [matchScore], taken only when [CONFIDENT], a song on the
 * phone before a download on a tie; never the song itself, and never one whose length differs by more than
 * [COPY_LENGTH_TOLERANCE_MS] when both lengths are known (the same title and artist live or acoustic is another recording). A download of the same song is played from the cache without
 * asking YouTube, so the copies found here are other uploads of it (the album's, a Topic channel's) and the listener's own files.
 */
fun ownCopy(song: Track, candidates: List<Track>): Track? {
    val wanted = SourceSong(song.title, song.artist, durationMs = song.durationMs.takeIf { it > 0 })
    return candidates.asSequence()
        .filter { it.id != song.id && !lengthsDiffer(song, it) }
        .map { it to matchScore(wanted, it) }
        .filter { (_, score) -> score >= CONFIDENT }
        .maxWithOrNull(compareBy<Pair<Track, Float>> { it.second }.thenBy { it.first.isLocal })
        ?.first
}

/** How far apart two lengths may be for one recording: uploads of it differ by a second or two of silence. */
const val COPY_LENGTH_TOLERANCE_MS = 5_000L

private fun lengthsDiffer(a: Track, b: Track) = a.durationMs > 0 && b.durationMs > 0 && abs(a.durationMs - b.durationMs) > COPY_LENGTH_TOLERANCE_MS
