package app.sitara.music.core.data.library

import android.content.Context
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.beats.SongBeatsRepository
import app.sitara.music.core.data.imports.ImportCatalogue
import app.sitara.music.core.data.imports.PlaylistImporter
import app.sitara.music.core.data.local.localIndex
import app.sitara.music.core.data.scrobble.ScrobbleOutbox
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink

class LibraryStore(context: Context) {
    private val database = SitaraDatabase.open(context)
    val likedSongs: LikedSongsRepository = RoomLikedSongs(database.likedSongs())
    val history: PlayHistoryRepository = RoomPlayHistory(database.playHistory())
    val saved: SavedCollectionsRepository = RoomSavedCollections(database.saved())
    val playlists: PlaylistRepository = RoomPlaylists(database.playlists())
    val queue: PlaybackQueueRepository = RoomPlaybackQueue(database.playbackQueue())
    val lyrics: LyricsCacheRepository = RoomLyricsCache(database.lyricsCache())
    val songGain: SongGainRepository = RoomSongGain(database.songGain())
    val scrobbles = ScrobbleOutbox(database.scrobbles())
    val local = context.localIndex(database.local())
    val backups = LibraryBackups(database.backup())
    val beats = SongBeatsRepository(database.songBeats())

    fun importer(catalogue: ImportCatalogue, spotify: suspend (SpotifyLink) -> SourceSongList) =
        PlaylistImporter(database.imports(), catalogue, spotify = spotify)
}
