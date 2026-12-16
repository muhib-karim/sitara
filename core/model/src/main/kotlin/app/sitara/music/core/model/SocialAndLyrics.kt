package app.sitara.music.core.model

enum class LyricVoice { LEAD, OPPOSITE, BACKGROUND }
data class LyricsWord(val text: String, val startMs: Long, val endMs: Long)
data class LyricsLine(val startMs: Long, val endMs: Long, val text: String, val words: List<LyricsWord> = emptyList(), val voice: LyricVoice = LyricVoice.LEAD, val backgroundText: String? = null) {
    val isWordSynced: Boolean get() = words.isNotEmpty()
}
data class LyricsSong(val title: String, val artist: String, val durationMs: Long)
data class Lyrics(val lines: List<LyricsLine>, val synced: Boolean, val source: String? = null, val licensor: String? = null, val matched: LyricsSong? = null) {
    companion object { val Empty = Lyrics(emptyList(), synced = false) }
}
data class CachedLyrics(val synced: String?, val plain: String?, val fetchedAtMs: Long, val matched: LyricsSong? = null, val licensor: String? = null)
data class LyricsTranslation(val lines: List<String>, val fromLanguage: String?, val toLanguage: String)

private const val SHORTEST_SCROBBLE_MS = 30_000L
private const val SCROBBLE_AFTER_MS = 240_000L
enum class ScrobbleService(val label: String) { LISTENBRAINZ("ListenBrainz"), LASTFM("Last.fm") }
data class Scrobble(val trackId: String, val title: String, val artist: String, val album: String, val durationMs: Long, val startedAtMs: Long)
data class ScrobbleAccount(val service: ScrobbleService, val userName: String, val libraryOnly: Boolean = false, val signInNeeded: Boolean = false)
data class ScrobbleSetup(val paused: Boolean = false, val accounts: List<ScrobbleAccount> = emptyList())
fun scrobbleCounts(durationMs: Long, heardMs: Long) = durationMs > SHORTEST_SCROBBLE_MS && heardMs >= minOf(durationMs / 2, SCROBBLE_AFTER_MS)
fun Listen.toScrobble() = Scrobble(track.id, track.title, track.artist, track.album, track.durationMs, startedAtMs)
fun scrobbleTargets(listen: Listen, accounts: List<ScrobbleAccount>, paused: Boolean, inLibrary: Boolean): Set<ScrobbleService> =
    if (paused || !scrobbleCounts(listen.track.durationMs, listen.listenedMs)) emptySet() else accounts.filter { inLibrary || !it.libraryOnly }.mapTo(mutableSetOf()) { it.service }

data class SourceSong(val title: String, val artist: String, val album: String = "", val durationMs: Long? = null, val link: String? = null) {
    val label: String get() = listOf(artist, title).filter(String::isNotBlank).joinToString(" – ").ifEmpty { link.orEmpty() }
}
data class SourceSongList(val name: String, val songs: List<SourceSong>, val truncated: Boolean = false)
data class SpotifyLink(val kind: Kind, val id: String) { enum class Kind { PLAYLIST, ALBUM } }
enum class MatchState { PENDING, MATCHED, UNCERTAIN, NOT_FOUND, SKIPPED }
data class ImportReviewRow(val position: Int, val source: SourceSong, val state: MatchState, val match: Track?, val candidates: List<Track>)
data class ImportJob(
    val id: Long, val name: String, val pending: Int, val matched: Int, val uncertain: Int, val notFound: Int, val skipped: Int,
    val updatesPlaylist: Boolean, val review: List<ImportReviewRow>, val fromSpotify: Boolean = false, val truncated: Boolean = false,
) {
    val total: Int get() = pending + matched + uncertain + notFound + skipped
    val mayHaveMore: Boolean get() = fromSpotify && truncated
}
const val SPOTIFY_PUBLIC_LIMIT = 100
enum class ImportProblem { LINK_NOT_RECOGNISED, PLAYLIST_UNAVAILABLE, OFFLINE, NOTHING_TO_IMPORT, FILE_UNREADABLE, FILE_TOO_LARGE, SPOTIFY_UNREADABLE, SPOTIFY_SONG_LINK }
data class ImportResult(val playlistId: Long, val name: String, val added: Int, val updated: Boolean, val mayHaveMore: Boolean = false)
