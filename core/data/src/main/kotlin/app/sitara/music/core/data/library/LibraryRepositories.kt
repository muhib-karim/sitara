package app.sitara.music.core.data.library

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

interface LikedSongsRepository {
    val tracks: Flow<List<Track>>
    val ids: Flow<Set<String>>

    suspend fun setLiked(track: Track, liked: Boolean)
}

interface PlayHistoryRepository {
    fun recent(limit: Int): Flow<List<Track>>

    val counts: Flow<List<PlayCount>>

    fun stats(sinceMs: Long, zone: ZoneId): Flow<ListeningStats>

    suspend fun record(listen: Listen)

    suspend fun clear()
}

interface SavedCollectionsRepository {
    val albums: Flow<List<Album>>
    val albumIds: Flow<Set<String>>
    val artists: Flow<List<Artist>>
    val artistIds: Flow<Set<String>>

    suspend fun setSaved(album: Album, saved: Boolean)

    suspend fun setSaved(artist: Artist, saved: Boolean)
}

interface PlaylistRepository {
    val all: Flow<List<PlaylistSummary>>

    fun playlist(id: Long): Flow<UserPlaylist?>

    suspend fun create(name: String): Long

    suspend fun rename(id: Long, name: String)

    suspend fun delete(id: Long)

    suspend fun add(id: Long, track: Track): Boolean

    suspend fun move(id: Long, from: Int, to: Int)

    suspend fun append(id: Long, tracks: List<Track>)

    suspend fun removeEntry(id: Long, entryId: Long)

    suspend fun inAnyPlaylist(trackId: String): Boolean
}

interface PlaybackQueueRepository {
    suspend fun load(): SavedQueue?

    suspend fun save(queue: SavedQueue?)
}

interface LyricsCacheRepository {
    suspend fun get(trackId: String, provider: String): CachedLyrics?

    suspend fun put(trackId: String, provider: String, lyrics: CachedLyrics)

    suspend fun forgetMisses(trackId: String)

    suspend fun choice(trackId: String): String?

    suspend fun choose(trackId: String, provider: String)

    suspend fun translation(trackId: String, provider: String, language: String): LyricsTranslation?

    suspend fun putTranslation(trackId: String, provider: String, translation: LyricsTranslation)
}

interface SongGainRepository {
    fun trimDb(trackId: String): Flow<Int>

    suspend fun setTrimDb(trackId: String, db: Int)
}
