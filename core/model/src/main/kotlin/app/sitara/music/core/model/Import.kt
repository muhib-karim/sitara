package app.sitara.music.core.model

data class SourceSong(val title: String, val artist: String, val album: String = "", val durationMs: Long? = null, val link: String? = null) {
    val label: String get() = listOf(artist, title).filter(String::isNotBlank).joinToString(" – ").ifEmpty { link.orEmpty() }
}

data class SourceSongList(val name: String, val songs: List<SourceSong>, val truncated: Boolean = false)

data class SpotifyLink(val kind: Kind, val id: String) {
    enum class Kind { PLAYLIST, ALBUM }
}

enum class MatchState { PENDING, MATCHED, UNCERTAIN, NOT_FOUND, SKIPPED }

data class ImportReviewRow(val position: Int, val source: SourceSong, val state: MatchState, val match: Track?, val candidates: List<Track>)

data class ImportJob(
    val id: Long,
    val name: String,
    val pending: Int,
    val matched: Int,
    val uncertain: Int,
    val notFound: Int,
    val skipped: Int,
    val updatesPlaylist: Boolean,
    val review: List<ImportReviewRow>,
    val fromSpotify: Boolean = false,
    val truncated: Boolean = false,
) {
    val total: Int get() = pending + matched + uncertain + notFound + skipped
    val mayHaveMore: Boolean get() = fromSpotify && truncated
}

const val SPOTIFY_PUBLIC_LIMIT = 100

enum class ImportProblem { LINK_NOT_RECOGNISED, PLAYLIST_UNAVAILABLE, OFFLINE, NOTHING_TO_IMPORT, FILE_UNREADABLE, FILE_TOO_LARGE, SPOTIFY_UNREADABLE, SPOTIFY_SONG_LINK }

data class ImportResult(val playlistId: Long, val name: String, val added: Int, val updated: Boolean, val mayHaveMore: Boolean = false)
