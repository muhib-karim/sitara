package app.sitara.music.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatBytes
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTile
import app.sitara.music.core.designsystem.CollectionRow
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.HeaderAction
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.PlaceholderBlock
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SelectionPill
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.ImportJob
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.ImportReviewRow
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LocalGroup
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.MatchState
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.albums
import app.sitara.music.core.model.artists
import app.sitara.music.core.model.folders
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.shareTarget
import app.sitara.music.core.model.toDownload
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val TILE_TAG = "library-tile"
private const val LARGE_TEXT = 1.5f
internal const val ROW_TAG = "library-row"
internal const val MAX_NAME_LENGTH = 100
internal val TileWidth = 150.dp
internal val TileGap = 12.dp
private val LINK_PROBLEMS = setOf(
    ImportProblem.LINK_NOT_RECOGNISED, ImportProblem.PLAYLIST_UNAVAILABLE, ImportProblem.OFFLINE,
    ImportProblem.SPOTIFY_UNREADABLE, ImportProblem.SPOTIFY_SONG_LINK,
)

data class LocalLibraryState(val songs: List<LocalSong> = emptyList(), val folders: List<LocalFolder> = emptyList(), val musicAccess: Boolean = false, val scanning: Boolean = false)

enum class LocalKind(val label: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), FOLDERS("Folders") }

val LocalKind.sorts: List<LibrarySort> get() = if (this == LocalKind.SONGS) LibrarySort.entries else listOf(LibrarySort.RECENTLY_ADDED, LibrarySort.A_TO_Z)

fun List<LocalSong>.groups(kind: LocalKind, sort: LibrarySort): List<LocalGroup> {
    val groups = when (kind) {
        LocalKind.SONGS -> return emptyList()
        LocalKind.ALBUMS -> albums()
        LocalKind.ARTISTS -> artists()
        LocalKind.FOLDERS -> folders()
    }
    return if (sort == LibrarySort.A_TO_Z) groups.sortedWith(compareBy(Collator.getInstance()) { it.title }) else groups
}

interface LocalActions {
    fun addFolder(uri: String) = Unit
    fun relinkFolder(folder: LocalFolder, uri: String) = Unit
    fun removeFolder(folder: LocalFolder) = Unit
    fun rescan() = Unit
    object None : LocalActions
}

sealed interface ImportState {
    data class Start(val link: String = "", val unfinished: ImportJob? = null, val problem: ImportProblem? = null) : ImportState
    data object Reading : ImportState
    data class Running(val job: ImportJob, val problem: ImportProblem? = null, val finishing: Boolean = false) : ImportState
    data class Done(val result: ImportResult, val leftOut: Int) : ImportState
}

interface ImportActions {
    fun setLink(text: String) = Unit
    fun importLink() = Unit
    fun importFile(uri: String) = Unit
    fun resume() = Unit
    fun cancel() = Unit
    fun choose(position: Int, track: Track) = Unit
    fun skip(position: Int) = Unit
    fun finish() = Unit
    fun close() = Unit
    object None : ImportActions
}

@Composable
fun LibraryScreen(
    state: LibraryState, downloads: List<SongDownload>, layout: LibraryLayout, sort: LibrarySort,
    onPlay: (tracks: List<Track>, index: Int) -> Unit, onLikedSongs: () -> Unit, onStats: () -> Unit, onImport: () -> Unit,
    onOnThisPhone: () -> Unit, onPlaylist: (PlaylistSummary) -> Unit, onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit,
    onNewPlaylist: (name: String) -> Unit, onTrackMenu: (Track) -> Unit, onFindMusic: () -> Unit, library: LibraryActions,
    modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), localSongs: Int? = null,
    export: DownloadExport = DownloadExport.Idle, onExportDownloads: () -> Unit = {},
) {
    var kind by rememberSaveable { mutableStateOf(LibraryKind.PLAYLISTS) }
    var naming by rememberSaveable { mutableStateOf(false) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    val order = kind.sortFor(sort)
    if (naming) PlaylistNameSheet(stringResource(R.string.library_new_playlist), "", stringResource(R.string.library_create), { naming = false; onNewPlaylist(it) }) { naming = false }
    if (sorting) SortSheet(kind.orderTitle(), kind.sorts, order, library::setLibrarySort) { sorting = false }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = gridColumns(maxWidth)
        LazyColumn(Modifier.fillMaxSize().testTag("library-content"), contentPadding = contentPadding) {
            item("title") { LargeTitle(stringResource(R.string.library_title)) }
            when (state) {
                LibraryState.Loading -> item("loading", "skeleton") { LibrarySkeleton(columns) }
                LibraryState.Failed -> item("failed") { LibraryMessage(stringResource(R.string.library_failed)) }
                is LibraryState.Ready -> if (state.library.isEmpty && downloads.isEmpty() && (localSongs ?: 0) == 0) {
                    item("empty") {
                        EmptyState(stringResource(R.string.library_empty_title), stringResource(R.string.library_empty_body), centerTitle = false) {
                            PillButton(stringResource(R.string.library_find_music), onFindMusic, Modifier.padding(top = 8.dp))
                            PillButton(stringResource(R.string.library_import_a_playlist), onImport, primary = false)
                            PillButton(stringResource(R.string.library_music_on_this_phone), onOnThisPhone, primary = false)
                        }
                    }
                } else {
                    val saved = state.library
                    val tileMod = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 4.dp).fillMaxWidth()
                    item("pinned") {
                        val liked = stringResource(R.string.library_liked_songs)
                        val downloaded = stringResource(R.string.library_downloads)
                        val likedCount = songCount(saved.liked.size)
                        val dlCount = songCount(downloads.size)
                        if (LocalDensity.current.fontScale >= LARGE_TEXT) {
                            Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(TileGap)) {
                                PinnedTile(SitaraIcons.HeartFilled, liked, likedCount, onLikedSongs, Modifier.fillMaxWidth())
                                PinnedTile(SitaraIcons.Download, downloaded, dlCount, { kind = LibraryKind.DOWNLOADS }, Modifier.fillMaxWidth())
                            }
                        } else {
                            Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                                PinnedTile(SitaraIcons.HeartFilled, liked, likedCount, onLikedSongs, Modifier.weight(1f))
                                PinnedTile(SitaraIcons.Download, downloaded, dlCount, { kind = LibraryKind.DOWNLOADS }, Modifier.weight(1f))
                            }
                        }
                    }
                    item("stats") { PinnedTile(SitaraIcons.Stats, stringResource(R.string.library_your_stats), stringResource(R.string.library_stats_detail), onStats, tileMod) }
                    item("on-this-phone") { PinnedTile(SitaraIcons.Phone, stringResource(R.string.library_on_this_phone), localSongs?.takeIf { it > 0 }?.let { songCount(it) } ?: stringResource(R.string.library_on_this_phone_detail), onOnThisPhone, tileMod) }
                    item("import") { PinnedTile(SitaraIcons.Import, stringResource(R.string.library_import_playlist), stringResource(R.string.library_import_detail), onImport, tileMod) }
                    if (saved.recent.isNotEmpty()) {
                        item("recent-heading") { SectionHeader(stringResource(R.string.library_recently_played), Modifier.padding(top = 12.dp)) }
                        item("recent") {
                            LazyRow(Modifier.testTag("rail-recent"), contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                                itemsIndexed(saved.recent, key = { _, t -> t.id }) { i, t -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(saved.recent, i) }, Modifier.width(TileWidth), onLongClick = { onTrackMenu(t) }) }
                            }
                        }
                    }
                    item("kinds") {
                        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SitaraSpacing.Gutter).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LibraryKind.entries.forEach { SelectionPill(it.title(), it == kind, { kind = it }) }
                        }
                    }
                    item("controls") {
                        OrderAndLayout(kind.sorts.size > 1, order, layout.takeIf { kind != LibraryKind.DOWNLOADS }, { sorting = true }, library::setLibraryLayout) {
                            if (kind == LibraryKind.PLAYLISTS) PillButton(stringResource(R.string.library_new_playlist), { naming = true }, primary = false)
                        }
                    }
                    val grid = if (kind == LibraryKind.DOWNLOADS) null else layout.takeIf { it == LibraryLayout.GRID }?.let { columns }
                    when (kind) {
                        LibraryKind.PLAYLISTS -> collection(
                            saved.playlists.inOrder(order), grid, R.string.library_empty_playlists, { "playlist-${it.id}" },
                            { p, m -> ArtworkTile(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPlaylist(p) }, m, covers = p.covers, onLongClick = previewOnLongClick(p.preview())) },
                            { p -> CollectionRow(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPlaylist(p) }, Modifier.libraryRow(), covers = p.covers, onLongClick = previewOnLongClick(p.preview())) },
                        )
                        LibraryKind.SONGS -> {
                            val songs = saved.liked.inOrder(order, saved.counts)
                            collection(
                                songs.withIndex().toList(), grid, R.string.library_empty_songs, { "song-${it.value.id}" },
                                { (i, t), m -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(songs, i) }, m, onLongClick = { onTrackMenu(t) }) },
                                { (i, t) -> TrackRow(t, { onPlay(songs, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) },
                            )
                        }
                        LibraryKind.ALBUMS -> collection(
                            saved.albums.inOrder(order), grid, R.string.library_empty_albums, { "album-${it.id}" },
                            { a, m -> ArtworkTile(a.title, a.byline, a.artwork, { onAlbum(a) }, m, onLongClick = previewOnLongClick(a.preview())) },
                            { a -> CollectionRow(a.title, a.byline, a.artwork, { onAlbum(a) }, Modifier.libraryRow(), onLongClick = previewOnLongClick(a.preview())) },
                        )
                        LibraryKind.ARTISTS -> collection(
                            saved.artists.inOrder(order, saved.counts), grid, R.string.library_empty_artists, { "artist-${it.id}" },
                            { a, m -> ArtworkTile(a.name, stringResource(R.string.library_artist), a.artwork, { onArtist(a) }, m, round = true, onLongClick = previewOnLongClick(a.preview())) },
                            { a -> CollectionRow(a.name, stringResource(R.string.library_artist), a.artwork, { onArtist(a) }, Modifier.libraryRow(), onLongClick = previewOnLongClick(a.preview())) },
                        )
                        LibraryKind.DOWNLOADS -> downloadsSection(downloads, onPlay, library, export, onExportDownloads)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LocalScreen(
    state: LocalLibraryState, layout: LibraryLayout, sort: LibrarySort, counts: List<PlayCount>, onBack: () -> Unit,
    onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit, onTrackMenu: (Track) -> Unit,
    onGroup: (LocalKind, LocalGroup) -> Unit, onAllowAccess: () -> Unit, onChooseFolder: () -> Unit,
    onRelink: (LocalFolder) -> Unit, actions: LocalActions, library: LibraryActions, contentPadding: PaddingValues,
) {
    var kind by rememberSaveable { mutableStateOf(LocalKind.SONGS) }
    var sorting by rememberSaveable { mutableStateOf(false) }
    val order = sort.takeIf { it in kind.sorts } ?: LibrarySort.RECENTLY_ADDED
    if (sorting) SortSheet(kind.orderTitle(), kind.sorts, order, library::setLibrarySort) { sorting = false }
    val songs = remember(state.songs, order, counts) { state.songs.map { it.track }.inOrder(order, counts) }
    val groups = remember(state.songs, kind, order) { state.songs.groups(kind, order) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = gridColumns(maxWidth)
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("local-content"), contentPadding = contentPadding) {
            item("header") { LibraryPageHeader(stringResource(R.string.library_on_this_phone), onBack, if (state.scanning) stringResource(R.string.library_local_scanning) else null) }
            if (state.songs.isEmpty()) {
                item("empty") {
                    EmptyState(
                        stringResource(if (state.musicAccess) R.string.library_local_none_found else R.string.library_local_play_your_music),
                        stringResource(if (state.musicAccess) R.string.library_local_none_found_body else R.string.library_local_no_access_body),
                    ) {
                        LibraryFlowRow(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            if (!state.musicAccess) PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess)
                            PillButton(stringResource(R.string.library_local_choose_folder), onChooseFolder, primary = state.musicAccess)
                        }
                    }
                }
            } else {
                if (!state.musicAccess) {
                    item("access") {
                        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.library_local_access_card), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                            PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess)
                        }
                    }
                }
                item("play") { PlayShuffleRow(songs, onPlay, onShuffle) }
                item("kinds") {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SitaraSpacing.Gutter).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        LocalKind.entries.forEach { SelectionPill(it.title(), it == kind, { kind = it }) }
                    }
                }
                item("controls") { OrderAndLayout(true, order, layout, { sorting = true }, library::setLibraryLayout) }
                val grid = layout.takeIf { it == LibraryLayout.GRID }?.let { columns }
                if (kind == LocalKind.SONGS) {
                    collection(
                        songs.withIndex().toList(), grid, null, { "local-song-${it.value.id}" },
                        { (i, t), m -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(songs, i) }, m, onLongClick = { onTrackMenu(t) }) },
                        { (i, t) -> TrackRow(t, { onPlay(songs, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) },
                    )
                } else {
                    collection(
                        groups, grid, null, { "local-${kind.name}-${it.key}" },
                        { g, m -> ArtworkTile(g.displayTitle(), g.displaySubtitle(), g.artwork, { onGroup(kind, g) }, m, round = kind == LocalKind.ARTISTS) },
                        { g -> CollectionRow(g.displayTitle(), g.displaySubtitle(), g.artwork, { onGroup(kind, g) }, Modifier.libraryRow()) },
                    )
                }
            }
            if (state.folders.isNotEmpty() || state.songs.isNotEmpty()) pickedFolders(state.folders, onChooseFolder, onRelink, actions::removeFolder)
        }
    }
}

@Composable
fun LocalGroupScreen(
    group: LocalGroup?, onBack: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit,
    onShuffle: (List<Track>) -> Unit, onTrackMenu: (Track) -> Unit, contentPadding: PaddingValues,
) = LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("local-group"), contentPadding = contentPadding) {
    item("header") { LibraryPageHeader(group?.displayTitle() ?: stringResource(R.string.library_on_this_phone), onBack, group?.displaySubtitle()) }
    if (group == null) { item("gone") { LibraryMessage(stringResource(R.string.library_local_gone)) }; return@LazyColumn }
    item("play") { PlayShuffleRow(group.songs, onPlay, onShuffle) }
    itemsIndexed(group.songs, key = { _, t -> "song-${t.id}" }) { i, t -> TrackRow(t, { onPlay(group.songs, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) }
}

@Composable
private fun PlayShuffleRow(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit) =
    Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PillButton(stringResource(R.string.library_play), { onPlay(tracks, 0) })
        PillButton(stringResource(R.string.library_shuffle), { onShuffle(tracks) }, primary = false)
    }

private fun LazyListScope.pickedFolders(folders: List<LocalFolder>, onChooseFolder: () -> Unit, onRelink: (LocalFolder) -> Unit, onRemove: (LocalFolder) -> Unit) {
    item("picked-heading") { SectionHeader(stringResource(R.string.library_local_picked_folders), Modifier.padding(top = 16.dp), subtitle = stringResource(R.string.library_local_picked_folders_detail)) }
    items(folders, key = { "picked-${it.uri}" }) { folder ->
        val colors = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(start = SitaraSpacing.Gutter, end = 8.dp, top = 4.dp, bottom = 4.dp).testTag("picked-folder"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SitaraIcons.Folder, null, tint = if (folder.linked) colors.primary else colors.error, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) {
                Text(folder.name, style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (folder.linked) songCount(folder.songCount) else stringResource(R.string.library_local_folder_unlinked, songCount(folder.songCount)), style = MaterialTheme.typography.bodySmall, color = if (folder.linked) colors.onSurfaceVariant else colors.error)
            }
            if (!folder.linked) PillButton(stringResource(R.string.library_local_relink), { onRelink(folder) }, primary = false)
            IconButton({ onRemove(folder) }) { Icon(SitaraIcons.Close, stringResource(R.string.library_local_remove_folder, folder.name), tint = colors.onSurfaceVariant) }
        }
    }
    item("choose-folder") { PillButton(stringResource(R.string.library_local_choose_folder), onChooseFolder, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), primary = false) }
}

@Composable
fun ImportScreen(state: ImportState, actions: ImportActions, onPickFile: () -> Unit, onOpenPlaylist: (id: Long) -> Unit, onBack: () -> Unit, contentPadding: PaddingValues) {
    var choosingFor by rememberSaveable { mutableStateOf<Int?>(null) }
    (state as? ImportState.Running)?.job?.review?.firstOrNull { it.position == choosingFor }?.let { row -> OtherMatchesSheet(row, { actions.choose(row.position, it) }) { choosingFor = null } }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("import-content"), contentPadding = contentPadding) {
        item("header") { LibraryPageHeader(stringResource(R.string.library_import_playlist), onBack) }
        when (state) {
            is ImportState.Start -> importStart(state, actions, onPickFile)
            ImportState.Reading -> item("reading") {
                ImportCard {
                    Text(stringResource(R.string.library_import_reading), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    PillButton(stringResource(R.string.library_cancel), actions::cancel, primary = false)
                }
            }
            is ImportState.Running -> importRunning(state, actions) { choosingFor = it }
            is ImportState.Done -> item("done") { DoneCard(state, onOpenPlaylist, actions::close) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.importStart(state: ImportState.Start, actions: ImportActions, onPickFile: () -> Unit) {
    state.unfinished?.let { job ->
        item("unfinished") {
            ImportCard {
                Text(stringResource(R.string.library_import_finish_unfinished, job.name), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                Text(checkedOf(job), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LibraryFlowRow(Modifier.padding(top = 8.dp)) {
                    PillButton(stringResource(R.string.library_import_resume), actions::resume)
                    PillButton(stringResource(R.string.library_import_discard), actions::cancel, primary = false)
                }
            }
        }
    }
    item("link-heading") { SectionHeader(stringResource(R.string.library_import_from_link), Modifier.padding(top = 8.dp), subtitle = stringResource(R.string.library_import_from_link_detail)) }
    item("link") {
        val linkProblem = state.problem?.takeIf { it in LINK_PROBLEMS }
        Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(
                state.link, actions::setLink, Modifier.fillMaxWidth().testTag("import-link"),
                label = { Text(stringResource(R.string.library_import_link_label)) }, placeholder = { Text("music.youtube.com/playlist?list=…") },
                singleLine = true, isError = linkProblem != null,
                supportingText = linkProblem?.let { p -> { Text(wording(p), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { actions.importLink() }),
            )
            LibraryFlowRow {
                PillButton(stringResource(R.string.library_import_link), actions::importLink)
                if (state.problem == ImportProblem.OFFLINE) PillButton(stringResource(R.string.library_try_again), actions::importLink, primary = false)
            }
        }
    }
    item("file-heading") { SectionHeader(stringResource(R.string.library_import_from_file), Modifier.padding(top = 12.dp), subtitle = stringResource(R.string.library_import_from_file_detail)) }
    item("file") {
        val fileProblem = state.problem?.takeIf { it !in LINK_PROBLEMS }
        Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            fileProblem?.let { ProblemText(wording(it)) }
            PillButton(stringResource(if (fileProblem != null) R.string.library_import_choose_another_file else R.string.library_import_choose_file), onPickFile, primary = false)
            Text(stringResource(R.string.library_import_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.importRunning(state: ImportState.Running, actions: ImportActions, onReviewOthers: (Int) -> Unit) {
    val job = state.job
    item("progress") {
        ImportCard {
            Text(job.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (job.pending > 0) {
                val checkedText = checkedOf(job)
                LinearProgressIndicator({ (job.total - job.pending).toFloat() / job.total.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(vertical = 8.dp).clearAndSetSemantics { contentDescription = checkedText })
            }
            Counts(job)
            if (job.mayHaveMore) Text(stringResource(R.string.library_import_spotify_more), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                state.finishing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                state.problem != null -> {
                    ProblemText(wording(state.problem))
                    LibraryFlowRow {
                        PillButton(stringResource(R.string.library_try_again), actions::resume)
                        PillButton(stringResource(R.string.library_import_cancel), actions::cancel, primary = false)
                    }
                }
                job.pending > 0 -> PillButton(stringResource(R.string.library_import_cancel), actions::cancel, Modifier.padding(top = 4.dp), primary = false)
                job.matched == 0 -> {
                    Text(stringResource(R.string.library_import_none_found), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PillButton(stringResource(R.string.library_import_discard_import), actions::cancel, primary = false)
                }
                else -> {
                    val ready = songCount(job.matched)
                    Text(if (job.updatesPlaylist) stringResource(R.string.library_import_ready_update, ready, job.name) else stringResource(R.string.library_import_ready_add, ready), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LibraryFlowRow {
                        PillButton(stringResource(if (job.updatesPlaylist) R.string.library_import_update_playlist else R.string.library_import_finish), actions::finish)
                        PillButton(stringResource(R.string.library_import_cancel), actions::cancel, primary = false)
                    }
                }
            }
        }
    }
    if (!state.finishing && job.pending == 0 && job.review.isNotEmpty()) {
        item("review-heading") { SectionHeader(stringResource(R.string.library_import_check_matches), Modifier.padding(top = 8.dp), subtitle = stringResource(R.string.library_import_check_matches_detail)) }
        items(job.review, key = { "review-${it.position}" }) { ReviewRow(it, actions, onReviewOthers) }
    }
}

@Composable
private fun Counts(job: ImportJob) = Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(R.string.library_import_found to job.matched, R.string.library_import_to_check to job.uncertain, R.string.library_import_not_found to job.notFound).forEach { (res, count) ->
        Column(Modifier.weight(1f).clip(RoundedCornerShape(SitaraRadius.Cover)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp)) {
            Text("$count", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
            Text(stringResource(res), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReviewRow(row: ImportReviewRow, actions: ImportActions, onReviewOthers: (Int) -> Unit) {
    val match = row.match
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.library_import_on_your_list, row.source.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (match != null) {
            val status = stringResource(
                when (row.state) {
                    MatchState.MATCHED -> R.string.library_import_added
                    MatchState.SKIPPED -> R.string.library_import_skipped
                    else -> R.string.library_import_not_decided
                },
            )
            val desc = stringResource(R.string.library_import_best_match, match.title, match.artist, status)
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ArtworkImage(match.artwork, Modifier.size(56.dp), cornerRadius = SitaraRadius.Cover)
                Column(Modifier.weight(1f)) {
                    Text(match.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(match.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (row.state == MatchState.MATCHED) Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
            }
            LibraryFlowRow {
                if (row.state != MatchState.MATCHED) PillButton(stringResource(R.string.library_import_use_this), { actions.choose(row.position, match) })
                if (row.candidates.size > 1) PillButton(stringResource(R.string.library_import_other_matches), { onReviewOthers(row.position) }, primary = false)
                if (row.state != MatchState.SKIPPED) PillButton(stringResource(R.string.library_import_skip), { actions.skip(row.position) }, primary = false)
            }
        }
    }
}

@Composable
private fun OtherMatchesSheet(row: ImportReviewRow, onPick: (Track) -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp)) {
        Text(stringResource(R.string.library_import_matches_for, row.source.label), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        LazyColumn(Modifier.heightIn(max = 420.dp)) {
            items(row.candidates, key = { it.id }) { track ->
                Row(
                    Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.library_import_use_this_song)) { close { onPick(track) } }
                        .semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                    if (track == row.match && row.state == MatchState.MATCHED) Icon(SitaraIcons.Check, stringResource(R.string.library_import_chosen), tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DoneCard(state: ImportState.Done, onOpenPlaylist: (Long) -> Unit, onImportAnother: () -> Unit) = ImportCard {
    val result = state.result
    Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
    }
    Text(stringResource(if (result.updated) R.string.library_import_updated else R.string.library_import_in_library, result.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
    Text(if (state.leftOut > 0) stringResource(R.string.library_import_left_out, songCount(result.added), state.leftOut) else songCount(result.added), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (result.mayHaveMore) Text(stringResource(R.string.library_import_spotify_more), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    LibraryFlowRow(Modifier.padding(top = 8.dp)) {
        PillButton(stringResource(R.string.library_import_open_playlist), { onOpenPlaylist(result.playlistId) })
        PillButton(stringResource(R.string.library_import_another), onImportAnother, primary = false)
    }
}

@Composable
private fun ImportCard(content: @Composable () -> Unit) = Column(
    Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Artwork)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(20.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) { content() }

@Composable
private fun ProblemText(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })

@Composable
private fun checkedOf(job: ImportJob) = pluralStringResource(R.plurals.library_import_checked, job.total, job.total - job.pending, job.total)

@Composable
internal fun wording(problem: ImportProblem) = stringResource(
    when (problem) {
        ImportProblem.LINK_NOT_RECOGNISED -> R.string.library_import_problem_link_not_recognised
        ImportProblem.PLAYLIST_UNAVAILABLE -> R.string.library_import_problem_playlist_unavailable
        ImportProblem.OFFLINE -> R.string.library_import_problem_offline
        ImportProblem.SPOTIFY_UNREADABLE -> R.string.library_import_problem_spotify_unreadable
        ImportProblem.SPOTIFY_SONG_LINK -> R.string.library_import_problem_spotify_song_link
        ImportProblem.NOTHING_TO_IMPORT -> R.string.library_import_problem_nothing_to_import
        ImportProblem.FILE_UNREADABLE -> R.string.library_import_problem_file_unreadable
        ImportProblem.FILE_TOO_LARGE -> R.string.library_import_problem_file_too_large
    },
)

private fun gridColumns(maxWidth: Dp) = ((maxWidth - SitaraSpacing.Gutter * 2 + TileGap) / (TileWidth + TileGap)).toInt().coerceAtLeast(2)
private val SavedLibrary.isEmpty get() = liked.isEmpty() && recent.isEmpty() && playlists.isEmpty() && albums.isEmpty() && artists.isEmpty()

private fun <T> LazyListScope.collection(values: List<T>, columns: Int?, @StringRes emptyText: Int?, key: (T) -> String, tile: @Composable (T, Modifier) -> Unit, row: @Composable (T) -> Unit) = when {
    values.isEmpty() -> item("kind-empty") { LibraryMessage(emptyText?.let { stringResource(it) }.orEmpty()) }
    columns == null -> items(values, key = key) { row(it) }
    else -> items(values.chunked(columns), key = { "grid-${key(it.first())}" }) { chunk ->
        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            chunk.forEach { tile(it, Modifier.weight(1f).testTag(TILE_TAG)) }
            repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private fun Modifier.libraryRow() = padding(horizontal = SitaraSpacing.Gutter).testTag(ROW_TAG)

@Composable
internal fun LibraryPageHeader(title: String, onBack: () -> Unit, subtitle: String? = null, trailing: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack)
        if (subtitle == null) {
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        } else {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        trailing()
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFlowRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, horizontalAlignment: Alignment.Horizontal = Alignment.Start, content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap, horizontalAlignment), verticalArrangement = Arrangement.spacedBy(gap), content = content)

@Composable
private fun OrderAndLayout(sortable: Boolean, order: LibrarySort, layout: LibraryLayout?, onSort: () -> Unit, onLayout: (LibraryLayout) -> Unit, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (sortable) {
            val orderName = order.displayName()
            val desc = stringResource(R.string.library_order_description, orderName)
            Row(
                Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.library_change_order), onClick = onSort)
                    .semantics(mergeDescendants = true) { contentDescription = desc }.padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SitaraIcons.Sort, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Text(orderName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 8.dp))
            }
        }
        Spacer(Modifier.weight(1f))
        action()
        if (layout != null) {
            val grid = layout == LibraryLayout.GRID
            IconButton({ onLayout(if (grid) LibraryLayout.LIST else LibraryLayout.GRID) }) {
                Icon(if (grid) SitaraIcons.List else SitaraIcons.Grid, stringResource(if (grid) R.string.library_show_list else R.string.library_show_grid), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SortSheet(title: String, sorts: List<LibrarySort>, order: LibrarySort, onSort: (LibrarySort) -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp).selectableGroup()) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        sorts.forEach { option ->
            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).selectable(option == order, role = Role.RadioButton) { close { onSort(option) } }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
                Text(option.displayName(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                RadioButton(option == order, null)
            }
        }
    }
}

@Composable
private fun PinnedTile(icon: ImageVector, title: String, detail: String, onClick: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.clip(RoundedCornerShape(SitaraRadius.Tile)).background(colors.surfaceContainerHigh).clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) {}.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(44.dp).clip(RoundedCornerShape(SitaraRadius.Cover)).background(colors.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = colors.primary, modifier = Modifier.size(22.dp)) }
        Column(Modifier.weight(1f)) {
            val lines = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else 1
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.onSurface, maxLines = lines, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = lines, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun EmptyState(title: String, body: String, centerTitle: Boolean = true, content: @Composable ColumnScope.() -> Unit = {}) = Column(
    Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp),
) {
    val accent = MaterialTheme.colorScheme.primary.toArgb()
    val deep = MaterialTheme.colorScheme.surfaceContainerHighest.toArgb()
    Box(Modifier.size(180.dp, 128.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        listOf(-12f to listOf(deep, accent), 12f to listOf(accent, deep), 0f to listOf(accent, deep, accent)).forEach { (turn, colors) ->
            ArtworkImage(Artwork(colors), Modifier.size(104.dp).offset(x = (turn * 3).dp).rotate(turn), cornerRadius = SitaraRadius.Tile)
        }
    }
    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = if (centerTitle) TextAlign.Center else null)
    Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    content()
}

@Composable
private fun LibrarySkeleton(columns: Int) {
    val pulse = rememberPlaceholderPulse()
    val loading = stringResource(R.string.library_loading)
    Column(Modifier.clearAndSetSemantics { contentDescription = loading }) {
        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
            repeat(2) { PlaceholderBlock(pulse, Modifier.weight(1f).height(68.dp), RoundedCornerShape(SitaraRadius.Tile)) }
        }
        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(96.dp, 76.dp, 80.dp, 82.dp).forEach { PlaceholderBlock(pulse, Modifier.size(it, SitaraSpacing.TouchTarget), CircleShape) }
        }
        repeat(2) {
            Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
                repeat(columns) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceholderBlock(pulse, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(SitaraRadius.Tile))
                        PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.8f).height(14.dp))
                        PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.5f).height(12.dp))
                    }
                }
            }
        }
    }
}

private fun LazyListScope.downloadsSection(downloads: List<SongDownload>, onPlay: (List<Track>, Int) -> Unit, actions: LibraryActions, export: DownloadExport, onExport: () -> Unit) {
    item("downloads-heading") {
        val summary = exportSummary(export) ?: downloads.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.library_joined, songCount(it.size), formatBytes(it.sumOf { d -> d.bytes })) }
        val canExport = downloads.any { it.state == DownloadState.DOWNLOADED } && export !is DownloadExport.Working
        val exportLabel = stringResource(R.string.library_export)
        val exportDesc = stringResource(R.string.library_export_description)
        SectionHeader(stringResource(R.string.library_downloads), Modifier.padding(top = 16.dp), subtitle = summary, action = if (canExport) ({ HeaderAction(exportLabel, onExport, description = exportDesc) }) else null)
    }
    if (downloads.isEmpty()) item("downloads-empty") { LibraryMessage(stringResource(R.string.library_downloads_empty)) }
    val tracks = downloads.map { it.track }
    itemsIndexed(downloads, key = { _, d -> "download-${d.track.id}" }) { index, download ->
        val title = download.track.title
        val colors = MaterialTheme.colorScheme
        TrackRow(download.track, { onPlay(tracks, index) }, Modifier.testTag("download-row")) {
            Text(downloadLabel(download), style = MaterialTheme.typography.bodySmall, color = if (download.state == DownloadState.FAILED) colors.error else colors.onSurfaceVariant)
            if (download.state == DownloadState.FAILED) IconButton({ actions.download(listOf(download.track)) }) { Icon(SitaraIcons.Download, stringResource(R.string.library_download_again, title), tint = colors.onSurfaceVariant) }
            val (icon, labelRes) = when (download.state) {
                DownloadState.DOWNLOADED -> SitaraIcons.Delete to R.string.library_delete_download_of
                DownloadState.FAILED -> SitaraIcons.Close to R.string.library_remove_from_downloads
                else -> SitaraIcons.Close to R.string.library_cancel_download_of
            }
            IconButton({ actions.removeDownload(download.track.id) }) { Icon(icon, stringResource(labelRes, title), tint = colors.onSurfaceVariant) }
        }
    }
}

@Composable
private fun downloadLabel(download: SongDownload) = when (download.state) {
    DownloadState.DOWNLOADED -> formatBytes(download.bytes)
    DownloadState.DOWNLOADING -> download.percent?.let { stringResource(R.string.library_download_percent, it) } ?: stringResource(R.string.library_download_downloading)
    DownloadState.WAITING -> stringResource(R.string.library_download_waiting)
    DownloadState.WAITING_FOR_WIFI -> stringResource(R.string.library_download_waiting_wifi)
    DownloadState.WAITING_FOR_NETWORK -> stringResource(R.string.library_download_waiting_network)
    DownloadState.FAILED -> stringResource(R.string.library_download_failed)
}

@Composable
fun PlaylistNameSheet(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    SitaraSheet(onDismiss) { close ->
        val confirm = { keyboard?.hide(); focus.clearFocus(); if (name.isNotBlank()) close { onConfirm(name.trim()) } }
        SheetForm(title) {
            OutlinedTextField(
                name, { name = it.take(MAX_NAME_LENGTH) },
                Modifier.fillMaxWidth().onPreviewKeyEvent { e -> (e.key == Key.Enter || e.key == Key.NumPadEnter).also { if (it && e.type == KeyEventType.KeyUp) confirm() } },
                singleLine = true, label = { Text(stringResource(R.string.library_playlist_name)) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { confirm() }),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (name.isNotBlank()) PillButton(confirmLabel, confirm)
                PillButton(stringResource(R.string.library_cancel), { close {} }, primary = false)
            }
        }
    }
}

@Composable
internal fun DeletePlaylistSheet(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    SheetForm(stringResource(R.string.library_delete_playlist_title, name)) {
        Text(stringResource(R.string.library_delete_playlist_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(stringResource(R.string.library_delete_playlist), { close(onConfirm) })
            PillButton(stringResource(R.string.library_cancel), { close {} }, primary = false)
        }
    }
}

@Composable
private fun SheetForm(title: String, content: @Composable () -> Unit) = Column(
    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
    content()
}

@Composable
internal fun songCount(count: Int) = pluralStringResource(R.plurals.library_song_count, count, count)

@Composable
private fun LibraryKind.title() = stringResource(
    when (this) {
        LibraryKind.PLAYLISTS -> R.string.library_kind_playlists
        LibraryKind.SONGS -> R.string.library_kind_songs
        LibraryKind.ALBUMS -> R.string.library_kind_albums
        LibraryKind.ARTISTS -> R.string.library_kind_artists
        LibraryKind.DOWNLOADS -> R.string.library_kind_downloads
    },
)

@Composable
private fun LibraryKind.orderTitle() = stringResource(
    when (this) {
        LibraryKind.PLAYLISTS -> R.string.library_order_playlists_by
        LibraryKind.SONGS -> R.string.library_order_songs_by
        LibraryKind.ALBUMS -> R.string.library_order_albums_by
        LibraryKind.ARTISTS -> R.string.library_order_artists_by
        LibraryKind.DOWNLOADS -> R.string.library_order_downloads_by
    },
)

@Composable
private fun LocalKind.title() = stringResource(
    when (this) {
        LocalKind.SONGS -> R.string.library_kind_songs
        LocalKind.ALBUMS -> R.string.library_kind_albums
        LocalKind.ARTISTS -> R.string.library_kind_artists
        LocalKind.FOLDERS -> R.string.library_kind_folders
    },
)

@Composable
private fun LocalKind.orderTitle() = stringResource(
    when (this) {
        LocalKind.SONGS -> R.string.library_order_songs_by
        LocalKind.ALBUMS -> R.string.library_order_albums_by
        LocalKind.ARTISTS -> R.string.library_order_artists_by
        LocalKind.FOLDERS -> R.string.library_order_folders_by
    },
)

@Composable
private fun LocalGroup.displayTitle() = if (kind == LocalGroup.Kind.FOLDER && key == "Phone storage") stringResource(R.string.library_phone_storage) else title

@Composable
private fun LocalGroup.displaySubtitle() = when (kind) {
    LocalGroup.Kind.ARTIST, LocalGroup.Kind.FOLDER -> songCount(songs.size)
    LocalGroup.Kind.ALBUM -> if (songs.map { it.artist.lowercase() }.distinct().size > 1) stringResource(R.string.library_various_artists) else subtitle
}

@Composable
internal fun LibraryMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))

private const val PREVIEW_SONGS = 5
private enum class PlaylistDialog { NONE, RENAME, DELETE }

sealed interface DetailState {
    data object Loading : DetailState
    data object Failed : DetailState
    data class ArtistReady(val page: ArtistPage) : DetailState
    data class AlbumReady(val album: Album) : DetailState
    data class PlaylistReady(val playlist: Playlist) : DetailState
    data class LikedReady(val tracks: List<Track>) : DetailState
    data class UserPlaylistReady(val playlist: UserPlaylist) : DetailState
    data object Gone : DetailState
}

fun DetailState.songs(): List<Track>? = when (this) {
    is DetailState.AlbumReady -> album.tracks
    is DetailState.PlaylistReady -> playlist.tracks
    is DetailState.ArtistReady -> page.topSongs
    is DetailState.UserPlaylistReady -> playlist.tracks
    is DetailState.LikedReady -> tracks
    DetailState.Loading, DetailState.Failed, DetailState.Gone -> null
}

@Composable
fun DetailScreen(
    state: DetailState, settings: SitaraSettings, saved: SavedIds, library: LibraryActions, onBack: () -> Unit,
    onRetry: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit,
    onArtist: (artistId: String) -> Unit, onAlbum: (albumId: String) -> Unit, onTrackMenu: (Track) -> Unit,
    contentPadding: PaddingValues, onShare: (ShareTarget) -> Unit = {},
) {
    var dialog by rememberSaveable { mutableStateOf(PlaylistDialog.NONE) }
    val reorder = rememberReorderState()
    var entries by remember(state) { mutableStateOf((state as? DetailState.UserPlaylistReady)?.playlist?.let { it.entryIds.zip(it.tracks) }.orEmpty()) }
    if (state is DetailState.UserPlaylistReady) {
        val playlist = state.playlist
        when (dialog) {
            PlaylistDialog.NONE -> Unit
            PlaylistDialog.RENAME -> PlaylistNameSheet(stringResource(R.string.library_rename_playlist), playlist.name, stringResource(R.string.library_save), { dialog = PlaylistDialog.NONE; library.renamePlaylist(playlist.id, it) }) { dialog = PlaylistDialog.NONE }
            PlaylistDialog.DELETE -> DeletePlaylistSheet(playlist.name, { dialog = PlaylistDialog.NONE; onBack(); library.deletePlaylist(playlist.id) }) { dialog = PlaylistDialog.NONE }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("detail-content"), contentPadding = contentPadding) {
        when (state) {
            DetailState.Loading -> item("loading") { PageMessage(stringResource(R.string.library_page_loading), onBack) }
            DetailState.Failed -> item("failed") { PageMessage(stringResource(R.string.library_page_failed), onBack) { PillButton(stringResource(R.string.library_try_again), onRetry) } }
            DetailState.Gone -> item("gone") { PageMessage(stringResource(R.string.library_playlist_gone), onBack) }
            is DetailState.ArtistReady -> {
                val page = state.page
                val songs = page.topSongs
                item("header") {
                    val isSaved = page.artist.id in saved.artists
                    DetailHeader(page.artist.artwork, page.artist.name, stringResource(R.string.library_artist), artistSummary(page), null, songs, settings, onBack, onPlay, onShuffle, round = true, share = page.artist.shareTarget(), onShare = onShare) {
                        SaveButton(isSaved) { library.setSaved(page.artist, !isSaved) }
                    }
                }
                if (songs.isEmpty() && page.releases.isEmpty()) item("empty") { EmptyMessage(stringResource(R.string.library_artist_empty)) }
                if (songs.isNotEmpty()) {
                    item("songs-heading") { SectionHeader(stringResource(R.string.library_top_songs), modifier = Modifier.padding(top = 16.dp)) }
                    trackRows(songs, saved.downloads, onPlay, onTrackMenu)
                }
                if (page.releases.isNotEmpty()) {
                    item("releases-heading") { SectionHeader(stringResource(R.string.library_albums_and_singles), modifier = Modifier.padding(top = 16.dp)) }
                    item("releases") {
                        LazyRow(contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(page.releases, key = { it.id }) { a -> ArtworkTile(a.title, a.year?.toString() ?: stringResource(R.string.library_album), a.artwork, { onAlbum(a.id) }, Modifier.width(156.dp), onLongClick = previewOnLongClick(a.preview())) }
                        }
                    }
                }
            }
            is DetailState.AlbumReady -> {
                val album = state.album
                item("header") {
                    val isSaved = album.id in saved.albums
                    DetailHeader(album.artwork, album.title, listOfNotNull(stringResource(R.string.library_album), album.year?.toString()).joinToString(" · "), album.artist, album.artistId?.let { id -> { onArtist(id) } }, album.tracks, settings, onBack, onPlay, onShuffle, share = album.shareTarget(), onShare = onShare) {
                        SaveButton(isSaved) { library.setSaved(album, !isSaved) }
                        DownloadAllButton(album.tracks, saved.downloads, library)
                    }
                }
                collectionTracks(album.tracks, saved.downloads, R.string.library_album_empty, onPlay, onTrackMenu)
            }
            is DetailState.PlaylistReady -> {
                val p = state.playlist
                item("header") { DetailHeader(p.artwork, p.title, stringResource(R.string.library_playlist), p.curator.ifEmpty { p.description }, null, p.tracks, settings, onBack, onPlay, onShuffle, share = p.shareTarget(), onShare = onShare) { DownloadAllButton(p.tracks, saved.downloads, library) } }
                collectionTracks(p.tracks, saved.downloads, R.string.library_playlist_empty, onPlay, onTrackMenu)
            }
            is DetailState.LikedReady -> {
                val tracks = state.tracks
                item("header") { DetailHeader(tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, stringResource(R.string.library_liked_songs), stringResource(R.string.library_your_library), "", null, tracks, settings, onBack, onPlay, onShuffle) { DownloadAllButton(tracks, saved.downloads, library) } }
                collectionTracks(tracks, saved.downloads, R.string.library_liked_empty, onPlay, onTrackMenu)
            }
            is DetailState.UserPlaylistReady -> {
                val playlist = state.playlist
                val tracks = entries.map { it.second }
                item("header") {
                    DetailHeader(tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, playlist.name, stringResource(R.string.library_your_playlist), "", null, tracks, settings, onBack, onPlay, onShuffle) {
                        PillButton(stringResource(R.string.library_rename), { dialog = PlaylistDialog.RENAME }, primary = false)
                        PillButton(stringResource(R.string.library_delete), { dialog = PlaylistDialog.DELETE }, primary = false)
                        DownloadAllButton(tracks, saved.downloads, library)
                    }
                }
                if (entries.isEmpty()) {
                    item("empty") { EmptyMessage(stringResource(R.string.library_user_playlist_empty)) }
                } else {
                    songsHeading(tracks)
                    val move = { from: Int, to: Int -> entries = entries.toMutableList().apply { add(to, removeAt(from)) }; library.movePlaylistEntry(playlist.id, from, to) }
                    itemsIndexed(entries, key = { _, e -> "entry-${e.first}" }) { index, (entryId, track) ->
                        TrackRow(track, { onPlay(tracks, index) }, Modifier.reorderableRow(reorder, index, entries.size, move), onMore = { onTrackMenu(track) }) {
                            if (saved.downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge()
                            IconButton({ library.removePlaylistEntry(playlist.id, entryId) }) { Icon(SitaraIcons.Close, stringResource(R.string.library_remove_from_playlist, track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Icon(SitaraIcons.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp).dragHandle(reorder, index, entries.size, move).padding(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SaveButton(saved: Boolean, onToggle: () -> Unit) {
    val state = stringResource(if (saved) R.string.library_in_your_library else R.string.library_not_in_your_library)
    PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onToggle, Modifier.semantics { stateDescription = state }, primary = false)
}

@Composable
private fun DownloadAllButton(tracks: List<Track>, downloads: Map<String, DownloadState>, library: LibraryActions) {
    if (tracks.toDownload(downloads).isNotEmpty()) PillButton(stringResource(R.string.library_download_all), { library.download(tracks) }, primary = false)
}

@Composable
private fun DownloadedBadge() = Icon(SitaraIcons.Downloaded, stringResource(R.string.library_downloaded), Modifier.padding(horizontal = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)

@Composable
private fun artistSummary(page: ArtistPage) = listOfNotNull(
    page.topSongs.size.takeIf { it > 0 }?.let { songCount(it) },
    page.releases.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.library_release_count, it, it) },
).joinToString(" · ")

private fun LazyListScope.collectionTracks(tracks: List<Track>, downloads: Map<String, DownloadState>, @StringRes emptyText: Int, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) {
    if (tracks.isEmpty()) { item("empty") { EmptyMessage(stringResource(emptyText)) }; return }
    songsHeading(tracks)
    trackRows(tracks, downloads, onPlay, onTrackMenu)
}

private fun LazyListScope.songsHeading(tracks: List<Track>) {
    val total = formatDuration(tracks.sumOf { it.durationMs })
    item("songs-heading") { SectionHeader(stringResource(R.string.library_songs), subtitle = stringResource(R.string.library_joined, songCount(tracks.size), total), modifier = Modifier.padding(top = 16.dp)) }
}

private fun LazyListScope.trackRows(tracks: List<Track>, downloads: Map<String, DownloadState>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) =
    itemsIndexed(tracks, key = { i, t -> "track-${t.id}-$i" }) { index, track ->
        TrackRow(track, { onPlay(tracks, index) }, onMore = { onTrackMenu(track) }) {
            if (downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge()
            if (track.durationMs > 0) Text(formatDuration(track.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(
    artwork: Artwork, title: String, kind: String, subtitle: String, onSubtitle: (() -> Unit)?, tracks: List<Track>,
    settings: SitaraSettings, onBack: () -> Unit, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit,
    round: Boolean = false, share: ShareTarget? = null, onShare: (ShareTarget) -> Unit = {}, actions: @Composable () -> Unit = {},
) = SitaraTheme(settings, nowPlaying = artwork, dark = true) {
    Box(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter).clip(RoundedCornerShape(SitaraRadius.Artwork))) {
        ArtworkBackdrop(artwork, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack)
                Spacer(Modifier.weight(1f))
                if (share != null) GlassIconButton(SitaraIcons.Share, stringResource(R.string.library_share_page, title), { onShare(share) })
            }
            ArtworkImage(artwork, Modifier.size(152.dp).align(Alignment.CenterHorizontally), cornerRadius = if (round) 76.dp else SitaraRadius.Tile)
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge)
            Text(kind, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            if (subtitle.isNotEmpty()) {
                val openArtist = stringResource(R.string.library_open_artist)
                val link = onSubtitle?.let { Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = openArtist, onClick = it) } ?: Modifier
                Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = link)
            }
            LibraryFlowRow(gap = 12.dp) {
                if (tracks.isNotEmpty()) {
                    PillButton(stringResource(R.string.library_play_all), { onPlay(tracks, 0) })
                    PillButton(stringResource(R.string.library_shuffle), { onShuffle(tracks) }, primary = false)
                }
                actions()
            }
        }
    }
}

@Composable
private fun PageMessage(message: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) =
    Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack)
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 8.dp))
        Box(Modifier.padding(horizontal = 8.dp)) { action() }
    }

@Composable
private fun EmptyMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(SitaraSpacing.Gutter))

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectionPreviewSheet(
    preview: CollectionPreview, state: DetailState, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit,
    onOpen: () -> Unit, onRetry: () -> Unit, onShare: (() -> Unit)?, saved: Boolean = false, onSave: (() -> Unit)? = null,
) {
    val songs = state.songs()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("collection-preview")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(preview.artwork, Modifier.size(72.dp), cornerRadius = if (preview.kind == CollectionPreview.Kind.ARTIST) 36.dp else SitaraRadius.Cover)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(preview.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() })
                Text(preview.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        LibraryFlowRow(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), gap = 12.dp) {
            if (!songs.isNullOrEmpty()) {
                PillButton(stringResource(R.string.library_play), { onPlay(songs, 0) })
                PillButton(stringResource(R.string.library_shuffle), { onShuffle(songs) }, primary = false)
            }
            if (onSave != null) PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onSave, primary = false)
            PillButton(stringResource(R.string.library_open), onOpen, primary = false)
            if (onShare != null) PillButton(stringResource(R.string.library_share), onShare, primary = false)
        }
        when {
            state == DetailState.Gone -> Text(stringResource(R.string.library_preview_gone), modifier = Modifier.padding(SitaraSpacing.Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            state == DetailState.Failed -> Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.library_preview_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PillButton(stringResource(R.string.library_try_again), onRetry, primary = false)
            }
            songs == null || songs.isEmpty() -> Text(stringResource(if (songs == null) R.string.library_preview_loading else R.string.library_preview_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp))
            else -> songs.take(PREVIEW_SONGS).forEachIndexed { index, track -> TrackRow(track, { onPlay(songs, index) }, moreButton = false) }
        }
        if (songs != null && songs.size > PREVIEW_SONGS) {
            Text(stringResource(R.string.library_preview_more, songs.size - PREVIEW_SONGS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        }
    }
}

@Composable
fun SongActions(
    track: Track, liked: Boolean, download: DownloadState?, onToggleLike: () -> Unit, onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit, onAddToPlaylist: () -> Unit, onDownload: () -> Unit, onRemoveDownload: () -> Unit,
    onShare: () -> Unit = {}, onInfo: () -> Unit = {},
) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-actions")) {
    SheetTrackHeading(track)
    SheetAction(if (liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, stringResource(if (liked) R.string.library_unlike else R.string.library_like), onToggleLike)
    SheetAction(SitaraIcons.Next, stringResource(R.string.library_play_next), onPlayNext)
    SheetAction(SitaraIcons.Queue, stringResource(R.string.library_add_to_queue), onAddToQueue)
    SheetAction(SitaraIcons.Add, stringResource(R.string.library_add_to_playlist), onAddToPlaylist)
    if (!track.isLocal) {
        when (download) {
            null, DownloadState.FAILED -> SheetAction(SitaraIcons.Download, stringResource(R.string.library_download), onDownload)
            DownloadState.DOWNLOADED -> SheetAction(SitaraIcons.Delete, stringResource(R.string.library_remove_download), onRemoveDownload)
            else -> SheetAction(SitaraIcons.Close, stringResource(R.string.library_cancel_download), onRemoveDownload)
        }
        SheetAction(SitaraIcons.Share, stringResource(R.string.library_share), onShare)
    }
    SheetAction(SitaraIcons.Info, stringResource(R.string.library_song_info), onInfo, Modifier.testTag("song-info"))
}

@Composable
fun AddToPlaylist(track: Track, playlists: List<PlaylistSummary>, onPick: (PlaylistSummary) -> Unit, onCreate: (name: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp).testTag("playlist-picker")) {
        SheetTrackHeading(track)
        Text(stringResource(R.string.library_add_to_playlist), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it.take(MAX_NAME_LENGTH) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.library_new_playlist)) })
            if (name.isNotBlank()) PillButton(stringResource(R.string.library_create), { onCreate(name.trim()) })
        }
        if (playlists.isEmpty()) {
            LibraryMessage(stringResource(R.string.library_no_playlists))
        } else {
            LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                items(playlists, key = { it.id }) { p -> CollectionRow(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPick(p) }, Modifier.padding(horizontal = SitaraSpacing.Gutter), covers = p.covers) }
            }
        }
    }
}

@Composable
private fun SheetTrackHeading(track: Track) = Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
        Text(track.title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (track.album.isNotBlank()) Text(track.album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
}

data class TrackFacts(
    val title: String, val artist: String, val album: String? = null, val source: String,
    val format: String? = null, val size: String? = null, val plays: String? = null, val lastPlayed: String? = null,
)

fun trackFacts(track: Track, source: String, format: StreamFormat? = null, sizeBytes: Long? = null, plays: String? = null, lastPlayed: String? = null) = TrackFacts(
    track.title.trim(), track.artist.trim(), track.album.trim().ifBlank { null }, source.trim(),
    format?.label?.trim()?.ifBlank { null }, sizeBytes?.takeIf { it > 0 }?.let(::formatBytes),
    plays?.trim()?.ifBlank { null }, lastPlayed?.trim()?.ifBlank { null },
)

@Composable
fun songSourceLabel(local: Boolean) = stringResource(if (local) R.string.library_info_on_this_phone else R.string.library_info_youtube_music)

@Composable
fun playsLabel(count: Int) = pluralStringResource(R.plurals.library_play_count, count, count)

fun lastPlayedLabel(atMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
    Instant.ofEpochMilli(atMs).atZone(zone).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

@Composable
fun TrackInfoSheet(facts: TrackFacts) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-info-sheet")) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp)) {
        Text(facts.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(facts.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    facts.album?.let { InfoRow(R.string.library_info_album, it, "album") }
    InfoRow(R.string.library_info_source, facts.source, "source")
    facts.format?.let { InfoRow(R.string.library_info_format, it, "format") }
    facts.size?.let { InfoRow(R.string.library_info_size, it, "size") }
    when {
        facts.plays != null -> InfoRow(R.string.library_info_plays, facts.plays, "plays")
        facts.lastPlayed == null -> InfoRow(R.string.library_info_plays, stringResource(R.string.library_info_not_played), "plays")
    }
    facts.lastPlayed?.let { InfoRow(R.string.library_info_last_played, it, "last-played") }
}

@Composable
private fun InfoRow(@StringRes label: Int, value: String, tag: String) = Row(
    Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp).testTag("song-info-$tag"),
    horizontalArrangement = Arrangement.spacedBy(16.dp),
) {
    Text(stringResource(label), Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text(value, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End)
}
