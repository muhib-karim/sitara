package app.sitara.music.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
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
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatBytes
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
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.TabularMonoStyle
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.horizontalFadeEdge
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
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
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.albums
import app.sitara.music.core.model.artists
import app.sitara.music.core.model.folders
import java.text.Collator

private const val TILE_TAG = "library-tile"
private const val LARGE_TEXT = 1.5f
internal const val ROW_TAG = "library-row"
internal const val MAX_NAME_LENGTH = 100
internal val TileWidth = 150.dp
internal val TileGap = 12.dp
private val LINK_PROBLEMS = setOf(ImportProblem.LINK_NOT_RECOGNISED, ImportProblem.PLAYLIST_UNAVAILABLE, ImportProblem.OFFLINE, ImportProblem.SPOTIFY_UNREADABLE, ImportProblem.SPOTIFY_SONG_LINK)
private val KIND_TITLES = mapOf(LibraryKind.PLAYLISTS to R.string.library_kind_playlists, LibraryKind.SONGS to R.string.library_kind_songs, LibraryKind.ALBUMS to R.string.library_kind_albums, LibraryKind.ARTISTS to R.string.library_kind_artists, LibraryKind.DOWNLOADS to R.string.library_kind_downloads)
private val KIND_ORDERS = mapOf(LibraryKind.PLAYLISTS to R.string.library_order_playlists_by, LibraryKind.SONGS to R.string.library_order_songs_by, LibraryKind.ALBUMS to R.string.library_order_albums_by, LibraryKind.ARTISTS to R.string.library_order_artists_by, LibraryKind.DOWNLOADS to R.string.library_order_downloads_by)
private val LOCAL_TITLES = mapOf(LocalKind.SONGS to R.string.library_kind_songs, LocalKind.ALBUMS to R.string.library_kind_albums, LocalKind.ARTISTS to R.string.library_kind_artists, LocalKind.FOLDERS to R.string.library_kind_folders)
private val LOCAL_ORDERS = mapOf(LocalKind.SONGS to R.string.library_order_songs_by, LocalKind.ALBUMS to R.string.library_order_albums_by, LocalKind.ARTISTS to R.string.library_order_artists_by, LocalKind.FOLDERS to R.string.library_order_folders_by)
private val PROBLEM_WORDS = mapOf(ImportProblem.LINK_NOT_RECOGNISED to R.string.library_import_problem_link_not_recognised, ImportProblem.PLAYLIST_UNAVAILABLE to R.string.library_import_problem_playlist_unavailable, ImportProblem.OFFLINE to R.string.library_import_problem_offline, ImportProblem.SPOTIFY_UNREADABLE to R.string.library_import_problem_spotify_unreadable, ImportProblem.SPOTIFY_SONG_LINK to R.string.library_import_problem_spotify_song_link, ImportProblem.NOTHING_TO_IMPORT to R.string.library_import_problem_nothing_to_import, ImportProblem.FILE_UNREADABLE to R.string.library_import_problem_file_unreadable, ImportProblem.FILE_TOO_LARGE to R.string.library_import_problem_file_too_large)

data class LocalLibraryState(val songs: List<LocalSong> = emptyList(), val folders: List<LocalFolder> = emptyList(), val musicAccess: Boolean = false, val scanning: Boolean = false)
enum class LocalKind(val label: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), FOLDERS("Folders") }
val LocalKind.sorts: List<LibrarySort> get() = if (this == LocalKind.SONGS) LibrarySort.entries else listOf(LibrarySort.RECENTLY_ADDED, LibrarySort.A_TO_Z)
fun List<LocalSong>.groups(kind: LocalKind, sort: LibrarySort): List<LocalGroup> = when (kind) { LocalKind.SONGS -> emptyList(); LocalKind.ALBUMS -> albums(); LocalKind.ARTISTS -> artists(); LocalKind.FOLDERS -> folders() }.let { g -> if (sort == LibrarySort.A_TO_Z) g.sortedWith(compareBy(Collator.getInstance()) { it.title }) else g }

interface LocalActions { fun addFolder(uri: String) = Unit; fun relinkFolder(folder: LocalFolder, uri: String) = Unit; fun removeFolder(folder: LocalFolder) = Unit; fun rescan() = Unit; object None : LocalActions }

sealed interface ImportState {
    data class Start(val link: String = "", val unfinished: ImportJob? = null, val problem: ImportProblem? = null) : ImportState
    data object Reading : ImportState
    data class Running(val job: ImportJob, val problem: ImportProblem? = null, val finishing: Boolean = false) : ImportState
    data class Done(val result: ImportResult, val leftOut: Int) : ImportState
}
interface ImportActions { fun setLink(text: String) = Unit; fun importLink() = Unit; fun importFile(uri: String) = Unit; fun resume() = Unit; fun cancel() = Unit; fun choose(position: Int, track: Track) = Unit; fun skip(position: Int) = Unit; fun finish() = Unit; fun close() = Unit; object None : ImportActions }

@Composable fun LibraryScreen(state: LibraryState, downloads: List<SongDownload>, layout: LibraryLayout, sort: LibrarySort, onPlay: (tracks: List<Track>, index: Int) -> Unit, onLikedSongs: () -> Unit, onStats: () -> Unit, onImport: () -> Unit, onOnThisPhone: () -> Unit, onPlaylist: (PlaylistSummary) -> Unit, onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit, onNewPlaylist: (name: String) -> Unit, onTrackMenu: (Track) -> Unit, onFindMusic: () -> Unit, library: LibraryActions, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), localSongs: Int? = null, export: DownloadExport = DownloadExport.Idle, onExportDownloads: () -> Unit = {}) {
    var kind by rememberSaveable { mutableStateOf(LibraryKind.PLAYLISTS) }; var naming by rememberSaveable { mutableStateOf(false) }; var sorting by rememberSaveable { mutableStateOf(false) }
    val order = kind.sortFor(sort)
    if (naming) PlaylistNameSheet(stringResource(R.string.library_new_playlist), "", stringResource(R.string.library_create), { naming = false; onNewPlaylist(it) }) { naming = false }
    if (sorting) SortSheet(stringResource(KIND_ORDERS.getValue(kind)), kind.sorts, order, library::setLibrarySort) { sorting = false }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val columns = gridColumns(maxWidth)
        LazyColumn(Modifier.fillMaxSize().testTag("library-content"), contentPadding = contentPadding) {
            item("title") {
                val readyNonEmpty = state is LibraryState.Ready && !(state.library.isEmpty && downloads.isEmpty() && (localSongs ?: 0) == 0)
                if (!readyNonEmpty) {
                    LargeTitle(stringResource(R.string.library_title))
                } else {
                    Row(Modifier.fillMaxWidth().padding(end = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
                        LargeTitle(stringResource(R.string.library_title), Modifier.weight(1f))
                        val newPlaylistLabel = stringResource(R.string.library_new_playlist)
                        val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
                        Box(
                            Modifier.padding(top = 14.dp).size(SitaraSpacing.TouchTarget).clip(CircleShape).tactilePressScale(0.92f)
                                .clickable(role = Role.Button) { naming = true }
                                .semantics { contentDescription = newPlaylistLabel; text = AnnotatedString(newPlaylistLabel) },
                            Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(34.dp).clip(CircleShape)
                                    .background(if (dark) Color.White.copy(0.08f) else Color.White)
                                    .border(0.5.dp, if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.08f), CircleShape),
                                Alignment.Center,
                            ) { Icon(SitaraIcons.Add, null, tint = c.onSurface, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
            when (state) {
                LibraryState.Loading -> item("loading", "skeleton") { LibrarySkeleton(columns) }
                LibraryState.Failed -> item("failed") { LibraryMessage(stringResource(R.string.library_failed)) }
                is LibraryState.Ready -> if (state.library.isEmpty && downloads.isEmpty() && (localSongs ?: 0) == 0) {
                    item("empty") {
                        EmptyState(stringResource(R.string.library_empty_title), stringResource(R.string.library_empty_body), false) { PillButton(stringResource(R.string.library_find_music), onFindMusic, Modifier.padding(top = 8.dp)); PillButton(stringResource(R.string.library_import_a_playlist), onImport, primary = false); PillButton(stringResource(R.string.library_music_on_this_phone), onOnThisPhone, primary = false) }
                    }
                } else {
                    val saved = state.library
                    item("pinned") { QuickAccessGrid(songCount(saved.liked.size), songCount(downloads.size), localSongs?.takeIf { it > 0 }?.let { songCount(it) } ?: stringResource(R.string.library_on_this_phone_detail), onLikedSongs, { kind = LibraryKind.DOWNLOADS }, onStats, onOnThisPhone, onImport) }
                    if (saved.recent.isNotEmpty()) {
                        item("recent-heading") { SectionHeader(stringResource(R.string.library_recently_played), Modifier.padding(top = 8.dp)) }
                        item("recent") { LazyRow(Modifier.testTag("rail-recent").horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 32.dp), contentPadding = PaddingValues(start = SitaraSpacing.Gutter, end = 36.dp, top = 4.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) { itemsIndexed(saved.recent, key = { _, t -> t.id }) { i, t -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(saved.recent, i) }, Modifier.width(TileWidth), onLongClick = { onTrackMenu(t) }) } } }
                    }
                    item("kinds") { PillBar(LibraryKind.entries, kind, { stringResource(KIND_TITLES.getValue(it)) }, { kind = it }, Modifier.padding(top = 10.dp)) }
                    item("controls") { OrderAndLayout(kind.sorts.size > 1, order, layout.takeIf { kind != LibraryKind.DOWNLOADS }, { sorting = true }, library::setLibraryLayout) }
                    val grid = if (kind == LibraryKind.DOWNLOADS) null else layout.takeIf { it == LibraryLayout.GRID }?.let { columns }
                    when (kind) {
                        LibraryKind.PLAYLISTS -> collection(saved.playlists.inOrder(order), grid, R.string.library_empty_playlists, { "playlist-${it.id}" }, { p, m -> ArtworkTile(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPlaylist(p) }, m, covers = p.covers, onLongClick = previewOnLongClick(p.preview())) }, { p -> CollectionRow(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPlaylist(p) }, Modifier.libraryRow(), covers = p.covers, onLongClick = previewOnLongClick(p.preview())) })
                        LibraryKind.SONGS -> saved.liked.inOrder(order, saved.counts).let { s -> collection(s.withIndex().toList(), grid, R.string.library_empty_songs, { "song-${it.value.id}" }, { (i, t), m -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(s, i) }, m, onLongClick = { onTrackMenu(t) }) }, { (i, t) -> TrackRow(t, { onPlay(s, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) }) }
                        LibraryKind.ALBUMS -> collection(saved.albums.inOrder(order), grid, R.string.library_empty_albums, { "album-${it.id}" }, { a, m -> ArtworkTile(a.title, a.byline, a.artwork, { onAlbum(a) }, m, onLongClick = previewOnLongClick(a.preview())) }, { a -> CollectionRow(a.title, a.byline, a.artwork, { onAlbum(a) }, Modifier.libraryRow(), onLongClick = previewOnLongClick(a.preview())) })
                        LibraryKind.ARTISTS -> collection(saved.artists.inOrder(order, saved.counts), grid, R.string.library_empty_artists, { "artist-${it.id}" }, { a, m -> ArtworkTile(a.name, stringResource(R.string.library_artist), a.artwork, { onArtist(a) }, m, round = true, onLongClick = previewOnLongClick(a.preview())) }, { a -> CollectionRow(a.name, stringResource(R.string.library_artist), a.artwork, { onArtist(a) }, Modifier.libraryRow(), onLongClick = previewOnLongClick(a.preview())) })
                        LibraryKind.DOWNLOADS -> downloadsSection(downloads, onPlay, library, export, onExportDownloads)
                    }
                }
            }
        }
    }
}

@Composable private fun QuickAccessGrid(likedCount: String, dlCount: String, localCount: String, onLiked: () -> Unit, onDownloads: () -> Unit, onStats: () -> Unit, onPhone: () -> Unit, onImport: () -> Unit) {
    val rows = listOf(
        Triple(SitaraIcons.HeartFilled, stringResource(R.string.library_liked_songs), likedCount to onLiked),
        Triple(SitaraIcons.Download, stringResource(R.string.library_downloads), dlCount to onDownloads),
        Triple(SitaraIcons.Stats, stringResource(R.string.library_your_stats), stringResource(R.string.library_stats_detail) to onStats),
        Triple(SitaraIcons.Phone, stringResource(R.string.library_on_this_phone), localCount to onPhone),
        Triple(SitaraIcons.Import, stringResource(R.string.library_import_playlist), stringResource(R.string.library_import_detail) to onImport),
    )
    val c = MaterialTheme.colorScheme
    val dividerColor = if (c.background.luminance() < 0.5f) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
    Column(Modifier.fillMaxWidth().padding(top = 2.dp).testTag("quick-access-grid")) {
        rows.forEachIndexed { index, (icon, title, detailAction) ->
            QuickAccessRow(icon, title, detailAction.first, detailAction.second)
            if (index < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 54.dp, end = SitaraSpacing.Gutter), thickness = 0.5.dp, color = dividerColor)
        }
    }
}

@Composable private fun QuickAccessRow(icon: ImageVector, title: String, detail: String, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val titleMaxLines = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else 1
    Row(
        Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
        Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = titleMaxLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(detail, style = TabularMonoStyle, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Icon(SitaraIcons.ChevronRight, null, tint = c.onSurfaceVariant.copy(0.6f), modifier = Modifier.size(16.dp))
    }
}

@Composable private fun <T> PillBar(items: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    Row(
        modifier.horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 32.dp).horizontalScroll(rememberScrollState()).padding(start = SitaraSpacing.Gutter, end = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            val bg = when {
                isSelected -> c.primary
                dark -> Color.White.copy(0.06f)
                else -> Color.Black.copy(0.05f)
            }
            Box(
                Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget)
                    .selectable(isSelected, role = Role.Tab) { onSelect(item) },
                Alignment.Center,
            ) {
                Box(Modifier.height(32.dp).clip(CircleShape).background(bg).padding(horizontal = 12.dp), Alignment.Center) {
                    Text(label(item), color = if (isSelected) c.onPrimary else c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun LocalScreen(state: LocalLibraryState, layout: LibraryLayout, sort: LibrarySort, counts: List<PlayCount>, onBack: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit, onTrackMenu: (Track) -> Unit, onGroup: (LocalKind, LocalGroup) -> Unit, onAllowAccess: () -> Unit, onChooseFolder: () -> Unit, onRelink: (LocalFolder) -> Unit, actions: LocalActions, library: LibraryActions, contentPadding: PaddingValues) {
    var kind by rememberSaveable { mutableStateOf(LocalKind.SONGS) }; var sorting by rememberSaveable { mutableStateOf(false) }; val order = sort.takeIf { it in kind.sorts } ?: LibrarySort.RECENTLY_ADDED
    if (sorting) SortSheet(stringResource(LOCAL_ORDERS.getValue(kind)), kind.sorts, order, library::setLibrarySort) { sorting = false }
    val songs = remember(state.songs, order, counts) { state.songs.map { it.track }.inOrder(order, counts) }; val groups = remember(state.songs, kind, order) { state.songs.groups(kind, order) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = gridColumns(maxWidth)
        LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("local-content"), contentPadding = contentPadding) {
            item("header") { LibraryPageHeader(stringResource(R.string.library_on_this_phone), onBack, if (state.scanning) stringResource(R.string.library_local_scanning) else null) }
            if (state.songs.isEmpty()) {
                item("empty") {
                    EmptyState(stringResource(if (state.musicAccess) R.string.library_local_none_found else R.string.library_local_play_your_music), stringResource(if (state.musicAccess) R.string.library_local_none_found_body else R.string.library_local_no_access_body)) {
                        LibraryFlowRow(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (!state.musicAccess) PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess); PillButton(stringResource(R.string.library_local_choose_folder), onChooseFolder, primary = state.musicAccess) }
                    }
                }
            } else {
                if (!state.musicAccess) {
                    item("access") {
                        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(stringResource(R.string.library_local_access_card), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess)
                        }
                    }
                }
                item("play") { PlayShuffleRow(songs, onPlay, onShuffle) }
                item("kinds") { PillBar(LocalKind.entries, kind, { stringResource(LOCAL_TITLES.getValue(it)) }, { kind = it }, Modifier.padding(top = 8.dp)) }
                item("controls") { OrderAndLayout(true, order, layout, { sorting = true }, library::setLibraryLayout) }
                val grid = layout.takeIf { it == LibraryLayout.GRID }?.let { columns }
                if (kind == LocalKind.SONGS) {
                    collection(songs.withIndex().toList(), grid, null, { "local-song-${it.value.id}" }, { (i, t), m -> ArtworkTile(t.title, t.artist, t.artwork, { onPlay(songs, i) }, m, onLongClick = { onTrackMenu(t) }) }, { (i, t) -> TrackRow(t, { onPlay(songs, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) })
                } else {
                    collection(groups, grid, null, { "local-${kind.name}-${it.key}" }, { g, m -> ArtworkTile(g.displayTitle(), g.displaySubtitle(), g.artwork, { onGroup(kind, g) }, m, round = kind == LocalKind.ARTISTS) }, { g -> CollectionRow(g.displayTitle(), g.displaySubtitle(), g.artwork, { onGroup(kind, g) }, Modifier.libraryRow()) })
                }
            }
            if (state.folders.isNotEmpty() || state.songs.isNotEmpty()) pickedFolders(state.folders, onChooseFolder, onRelink, actions::removeFolder)
        }
    }
}

@Composable fun LocalGroupScreen(group: LocalGroup?, onBack: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit, onTrackMenu: (Track) -> Unit, contentPadding: PaddingValues) =
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("local-group"), contentPadding = contentPadding) {
        item("header") { LibraryPageHeader(group?.displayTitle() ?: stringResource(R.string.library_on_this_phone), onBack, group?.displaySubtitle()) }
        if (group == null) { item("gone") { LibraryMessage(stringResource(R.string.library_local_gone)) }; return@LazyColumn }
        item("play") { PlayShuffleRow(group.songs, onPlay, onShuffle) }
        itemsIndexed(group.songs, key = { _, t -> "song-${t.id}" }) { i, t -> TrackRow(t, { onPlay(group.songs, i) }, Modifier.testTag(ROW_TAG), onMore = { onTrackMenu(t) }) }
    }

@Composable private fun PlayShuffleRow(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit) =
    Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PillButton(stringResource(R.string.library_play), { onPlay(tracks, 0) }); PillButton(stringResource(R.string.library_shuffle), { onShuffle(tracks) }, primary = false) }

private fun LazyListScope.pickedFolders(folders: List<LocalFolder>, onChooseFolder: () -> Unit, onRelink: (LocalFolder) -> Unit, onRemove: (LocalFolder) -> Unit) {
    item("picked-heading") { SectionHeader(stringResource(R.string.library_local_picked_folders), Modifier.padding(top = 16.dp), subtitle = stringResource(R.string.library_local_picked_folders_detail)) }
    items(folders, key = { "picked-${it.uri}" }) { folder ->
        val c = MaterialTheme.colorScheme
        Row(Modifier.fillMaxWidth().padding(start = SitaraSpacing.Gutter, end = 8.dp, top = 4.dp, bottom = 4.dp).testTag("picked-folder"), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(SitaraIcons.Folder, null, tint = if (folder.linked) c.primary else c.error, modifier = Modifier.size(24.dp))
            Column(Modifier.weight(1f)) { Text(folder.name, style = MaterialTheme.typography.titleSmall, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(if (folder.linked) songCount(folder.songCount) else stringResource(R.string.library_local_folder_unlinked, songCount(folder.songCount)), style = MaterialTheme.typography.bodySmall, color = if (folder.linked) c.onSurfaceVariant else c.error) }
            if (!folder.linked) PillButton(stringResource(R.string.library_local_relink), { onRelink(folder) }, primary = false)
            IconButton({ onRemove(folder) }) { Icon(SitaraIcons.Close, stringResource(R.string.library_local_remove_folder, folder.name), tint = c.onSurfaceVariant) }
        }
    }
    item("choose-folder") { PillButton(stringResource(R.string.library_local_choose_folder), onChooseFolder, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), primary = false) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable fun ImportScreen(state: ImportState, actions: ImportActions, onPickFile: () -> Unit, onOpenPlaylist: (id: Long) -> Unit, onBack: () -> Unit, contentPadding: PaddingValues) {
    var choosingFor by rememberSaveable { mutableStateOf<Int?>(null) }
    (state as? ImportState.Running)?.job?.review?.firstOrNull { it.position == choosingFor }?.let { row -> OtherMatchesSheet(row, { actions.choose(row.position, it) }) { choosingFor = null } }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("import-content"), contentPadding = contentPadding) {
        item("header") { LibraryPageHeader(stringResource(R.string.library_import_playlist), onBack) }
        when (state) {
            is ImportState.Start -> {
                state.unfinished?.let { j -> item("unfinished") { ImportCard { Text(stringResource(R.string.library_import_finish_unfinished, j.name), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface); Text(checkedOf(j), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); LibraryFlowRow(Modifier.padding(top = 8.dp)) { PillButton(stringResource(R.string.library_import_resume), actions::resume); PillButton(stringResource(R.string.library_import_discard), actions::cancel, primary = false) } } } }
                item("link-heading") { SectionHeader(stringResource(R.string.library_import_from_link), Modifier.padding(top = 8.dp), subtitle = stringResource(R.string.library_import_from_link_detail)) }
                item("link") {
                    val lp = state.problem?.takeIf { it in LINK_PROBLEMS }
                    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(state.link, actions::setLink, Modifier.fillMaxWidth().testTag("import-link"), label = { Text(stringResource(R.string.library_import_link_label)) }, placeholder = { Text("music.youtube.com/playlist?list=…") }, singleLine = true, isError = lp != null, supportingText = lp?.let { p -> { Text(wording(p), Modifier.semantics { liveRegion = LiveRegionMode.Polite }) } }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), keyboardActions = KeyboardActions(onGo = { actions.importLink() }))
                        LibraryFlowRow { PillButton(stringResource(R.string.library_import_link), actions::importLink); if (state.problem == ImportProblem.OFFLINE) PillButton(stringResource(R.string.library_try_again), actions::importLink, primary = false) }
                    }
                }
                item("file-heading") { SectionHeader(stringResource(R.string.library_import_from_file), Modifier.padding(top = 12.dp), subtitle = stringResource(R.string.library_import_from_file_detail)) }
                item("file") {
                    val fp = state.problem?.takeIf { it !in LINK_PROBLEMS }
                    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        fp?.let { ProblemText(wording(it)) }; PillButton(stringResource(if (fp != null) R.string.library_import_choose_another_file else R.string.library_import_choose_file), onPickFile, primary = false)
                        Text(stringResource(R.string.library_import_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            ImportState.Reading -> item("reading") { ImportCard { Text(stringResource(R.string.library_import_reading), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface); LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = 8.dp)); PillButton(stringResource(R.string.library_cancel), actions::cancel, primary = false) } }
            is ImportState.Running -> {
                val job = state.job
                item("progress") {
                    ImportCard {
                        Text(job.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (job.pending > 0) { val ct = checkedOf(job); LinearProgressIndicator({ (job.total - job.pending).toFloat() / job.total.coerceAtLeast(1) }, Modifier.fillMaxWidth().padding(vertical = 8.dp).clearAndSetSemantics { contentDescription = ct }) }
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(R.string.library_import_found to job.matched, R.string.library_import_to_check to job.uncertain, R.string.library_import_not_found to job.notFound).forEach { (r, ct) ->
                                Column(Modifier.weight(1f).clip(RoundedCornerShape(SitaraRadius.Cover)).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(12.dp)) { Text("$ct", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface); Text(stringResource(r), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                        if (job.mayHaveMore) Text(stringResource(R.string.library_import_spotify_more), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        when {
                            state.finishing -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            state.problem != null -> { ProblemText(wording(state.problem)); LibraryFlowRow { PillButton(stringResource(R.string.library_try_again), actions::resume); PillButton(stringResource(R.string.library_import_cancel), actions::cancel, primary = false) } }
                            job.pending > 0 -> PillButton(stringResource(R.string.library_import_cancel), actions::cancel, Modifier.padding(top = 4.dp), primary = false)
                            job.matched == 0 -> { Text(stringResource(R.string.library_import_none_found), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); PillButton(stringResource(R.string.library_import_discard_import), actions::cancel, primary = false) }
                            else -> { val ready = songCount(job.matched); Text(if (job.updatesPlaylist) stringResource(R.string.library_import_ready_update, ready, job.name) else stringResource(R.string.library_import_ready_add, ready), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); LibraryFlowRow { PillButton(stringResource(if (job.updatesPlaylist) R.string.library_import_update_playlist else R.string.library_import_finish), actions::finish); PillButton(stringResource(R.string.library_import_cancel), actions::cancel, primary = false) } }
                        }
                    }
                }
                if (!state.finishing && job.pending == 0 && job.review.isNotEmpty()) {
                    item("review-heading") { SectionHeader(stringResource(R.string.library_import_check_matches), Modifier.padding(top = 8.dp), subtitle = stringResource(R.string.library_import_check_matches_detail)) }
                    items(job.review, key = { "review-${it.position}" }) { ReviewRow(it, actions) { choosingFor = it } }
                }
            }
            is ImportState.Done -> item("done") {
                val r = state.result
                ImportCard {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(0.16f)).clearAndSetSemantics {}, Alignment.Center) { Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp)) }
                    Text(stringResource(if (r.updated) R.string.library_import_updated else R.string.library_import_in_library, r.name), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
                    Text(if (state.leftOut > 0) stringResource(R.string.library_import_left_out, songCount(r.added), state.leftOut) else songCount(r.added), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (r.mayHaveMore) Text(stringResource(R.string.library_import_spotify_more), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    LibraryFlowRow(Modifier.padding(top = 8.dp)) { PillButton(stringResource(R.string.library_import_open_playlist), { onOpenPlaylist(r.playlistId) }); PillButton(stringResource(R.string.library_import_another), actions::close, primary = false) }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun ReviewRow(row: ImportReviewRow, actions: ImportActions, onReviewOthers: (Int) -> Unit) {
    val match = row.match ?: return; val st = stringResource(when (row.state) { MatchState.MATCHED -> R.string.library_import_added; MatchState.SKIPPED -> R.string.library_import_skipped; else -> R.string.library_import_not_decided })
    val desc = stringResource(R.string.library_import_best_match, match.title, match.artist, st)
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.library_import_on_your_list, row.source.label), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ArtworkImage(match.artwork, Modifier.size(56.dp), cornerRadius = SitaraRadius.Cover)
            Column(Modifier.weight(1f)) { Text(match.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(match.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (row.state == MatchState.MATCHED) Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
        }
        LibraryFlowRow { if (row.state != MatchState.MATCHED) PillButton(stringResource(R.string.library_import_use_this), { actions.choose(row.position, match) }); if (row.candidates.size > 1) PillButton(stringResource(R.string.library_import_other_matches), { onReviewOthers(row.position) }, primary = false); if (row.state != MatchState.SKIPPED) PillButton(stringResource(R.string.library_import_skip), { actions.skip(row.position) }, primary = false) }
    }
}

@Composable private fun OtherMatchesSheet(row: ImportReviewRow, onPick: (Track) -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp)) {
        Text(stringResource(R.string.library_import_matches_for, row.source.label), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        LazyColumn(Modifier.heightIn(max = 420.dp)) { items(row.candidates, key = { it.id }) { t -> Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 64.dp).clickable(role = Role.Button, onClickLabel = stringResource(R.string.library_import_use_this_song)) { close { onPick(t) } }.semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { ArtworkImage(t.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover); Column(Modifier.weight(1f)) { Text(t.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis); Text(t.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }; if (t == row.match && row.state == MatchState.MATCHED) Icon(SitaraIcons.Check, stringResource(R.string.library_import_chosen), tint = MaterialTheme.colorScheme.primary) } } }
    }
}

@Composable private fun ImportCard(content: @Composable () -> Unit) = Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Artwork)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
@Composable private fun ProblemText(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
@Composable private fun checkedOf(job: ImportJob) = pluralStringResource(R.plurals.library_import_checked, job.total, job.total - job.pending, job.total)
@Composable internal fun wording(problem: ImportProblem) = stringResource(PROBLEM_WORDS.getValue(problem))
private fun gridColumns(maxWidth: Dp) = ((maxWidth - SitaraSpacing.Gutter * 2 + TileGap) / (TileWidth + TileGap)).toInt().coerceAtLeast(2)
private val SavedLibrary.isEmpty get() = liked.isEmpty() && recent.isEmpty() && playlists.isEmpty() && albums.isEmpty() && artists.isEmpty()
private fun Modifier.libraryRow() = padding(horizontal = SitaraSpacing.Gutter).testTag(ROW_TAG)

private fun <T> LazyListScope.collection(values: List<T>, columns: Int?, @StringRes emptyText: Int?, key: (T) -> String, tile: @Composable (T, Modifier) -> Unit, row: @Composable (T) -> Unit) = when {
    values.isEmpty() -> item("kind-empty") { LibraryMessage(emptyText?.let { stringResource(it) }.orEmpty()) }
    columns == null -> items(values, key = key) { row(it) }
    else -> items(values.chunked(columns), key = { "grid-${key(it.first())}" }) { chunk -> Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) { chunk.forEach { tile(it, Modifier.weight(1f).testTag(TILE_TAG)) }; repeat(columns - chunk.size) { Spacer(Modifier.weight(1f)) } } }
}

@Composable internal fun LibraryPageHeader(title: String, onBack: () -> Unit, subtitle: String? = null, trailing: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack)
        Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }); if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        trailing()
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable internal fun LibraryFlowRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, horizontalAlignment: Alignment.Horizontal = Alignment.Start, content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(gap, horizontalAlignment), verticalArrangement = Arrangement.spacedBy(gap), content = content)

@Composable private fun OrderAndLayout(sortable: Boolean, order: LibrarySort, layout: LibraryLayout?, onSort: () -> Unit, onLayout: (LibraryLayout) -> Unit, action: @Composable () -> Unit = {}) {
    val stack = LocalDensity.current.fontScale >= LARGE_TEXT
    val sortChip: @Composable () -> Unit = {
        val orderName = order.displayName(); val desc = stringResource(R.string.library_order_description, orderName)
        Row(Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClickLabel = stringResource(R.string.library_change_order), onClick = onSort).semantics(mergeDescendants = true) { contentDescription = desc }.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(SitaraIcons.Sort, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp)); Text(orderName, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 8.dp))
        }
    }
    val layoutBtn: @Composable () -> Unit = {
        if (layout != null) { val g = layout == LibraryLayout.GRID; IconButton({ onLayout(if (g) LibraryLayout.LIST else LibraryLayout.GRID) }) { Icon(if (g) SitaraIcons.List else SitaraIcons.Grid, stringResource(if (g) R.string.library_show_list else R.string.library_show_grid), tint = MaterialTheme.colorScheme.onSurfaceVariant) } }
    }
    if (stack) {
        LibraryFlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), gap = 6.dp) { if (sortable) sortChip(); action(); layoutBtn() }
    } else {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (sortable) sortChip()
            Spacer(Modifier.weight(1f)); action(); layoutBtn()
        }
    }
}

@Composable private fun SortSheet(title: String, sorts: List<LibrarySort>, order: LibrarySort, onSort: (LibrarySort) -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp).selectableGroup()) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        sorts.forEach { o -> Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).selectable(o == order, role = Role.RadioButton) { close { onSort(o) } }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) { Text(o.displayName(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); RadioButton(o == order, null) } }
    }
}

@Composable internal fun EmptyState(title: String, body: String, centerTitle: Boolean = true, content: @Composable ColumnScope.() -> Unit = {}) =
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val ac = MaterialTheme.colorScheme.primary.toArgb(); val dp = MaterialTheme.colorScheme.surfaceContainerHighest.toArgb()
        Box(Modifier.size(180.dp, 128.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) { listOf(-12f to listOf(dp, ac), 12f to listOf(ac, dp), 0f to listOf(ac, dp, ac)).forEach { (t, c) -> ArtworkImage(Artwork(c), Modifier.size(104.dp).offset(x = (t * 3).dp).rotate(t), cornerRadius = SitaraRadius.Tile) } }
        Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, textAlign = if (centerTitle) TextAlign.Center else null)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center); content()
    }

@Composable private fun LibrarySkeleton(columns: Int) {
    val p = rememberPlaceholderPulse(); val loading = stringResource(R.string.library_loading)
    Column(Modifier.clearAndSetSemantics { contentDescription = loading }) {
        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) { repeat(2) { PlaceholderBlock(p, Modifier.weight(1f).height(52.dp), RoundedCornerShape(15.dp)) } }
        Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(96.dp, 76.dp, 80.dp, 82.dp).forEach { PlaceholderBlock(p, Modifier.size(it, SitaraSpacing.TouchTarget), CircleShape) } }
        repeat(2) { Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) { repeat(columns) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { PlaceholderBlock(p, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(SitaraRadius.Tile)); PlaceholderBlock(p, Modifier.fillMaxWidth(0.8f).height(14.dp)); PlaceholderBlock(p, Modifier.fillMaxWidth(0.5f).height(12.dp)) } } } }
    }
}

private fun LazyListScope.downloadsSection(downloads: List<SongDownload>, onPlay: (List<Track>, Int) -> Unit, actions: LibraryActions, export: DownloadExport, onExport: () -> Unit) {
    item("downloads-heading") {
        val summary = exportSummary(export) ?: downloads.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.library_joined, songCount(it.size), formatBytes(it.sumOf { d -> d.bytes })) }
        val el = stringResource(R.string.library_export); val ed = stringResource(R.string.library_export_description)
        SectionHeader(stringResource(R.string.library_downloads), Modifier.padding(top = 12.dp), subtitle = summary, action = if (downloads.any { it.state == DownloadState.DOWNLOADED } && export !is DownloadExport.Working) ({ HeaderAction(el, onExport, description = ed) }) else null)
    }
    if (downloads.isEmpty()) item("downloads-empty") { LibraryMessage(stringResource(R.string.library_downloads_empty)) }
    val tracks = downloads.map { it.track }
    itemsIndexed(downloads, key = { _, d -> "download-${d.track.id}" }) { i, dl ->
        val c = MaterialTheme.colorScheme
        TrackRow(dl.track, { onPlay(tracks, i) }, Modifier.testTag("download-row")) {
            Text(when (dl.state) { DownloadState.DOWNLOADED -> formatBytes(dl.bytes); DownloadState.DOWNLOADING -> dl.percent?.let { stringResource(R.string.library_download_percent, it) } ?: stringResource(R.string.library_download_downloading); DownloadState.WAITING -> stringResource(R.string.library_download_waiting); DownloadState.WAITING_FOR_WIFI -> stringResource(R.string.library_download_waiting_wifi); DownloadState.WAITING_FOR_NETWORK -> stringResource(R.string.library_download_waiting_network); DownloadState.FAILED -> stringResource(R.string.library_download_failed) }, style = MaterialTheme.typography.bodySmall, color = if (dl.state == DownloadState.FAILED) c.error else c.onSurfaceVariant)
            if (dl.state == DownloadState.FAILED) IconButton({ actions.download(listOf(dl.track)) }) { Icon(SitaraIcons.Download, stringResource(R.string.library_download_again, dl.track.title), tint = c.onSurfaceVariant) }
            val (ic, lr) = when (dl.state) { DownloadState.DOWNLOADED -> SitaraIcons.Delete to R.string.library_delete_download_of; DownloadState.FAILED -> SitaraIcons.Close to R.string.library_remove_from_downloads; else -> SitaraIcons.Close to R.string.library_cancel_download_of }
            IconButton({ actions.removeDownload(dl.track.id) }) { Icon(ic, stringResource(lr, dl.track.title), tint = c.onSurfaceVariant) }
        }
    }
}

@Composable fun PlaylistNameSheet(title: String, initial: String, confirmLabel: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }; val kb = LocalSoftwareKeyboardController.current; val focus = LocalFocusManager.current
    SitaraSheet(onDismiss) { close ->
        val ok = { kb?.hide(); focus.clearFocus(); if (name.isNotBlank()) close { onConfirm(name.trim()) } }
        SheetForm(title) {
            OutlinedTextField(name, { name = it.take(MAX_NAME_LENGTH) }, Modifier.fillMaxWidth().onPreviewKeyEvent { e -> (e.key == Key.Enter || e.key == Key.NumPadEnter).also { if (it && e.type == KeyEventType.KeyUp) ok() } }, singleLine = true, label = { Text(stringResource(R.string.library_playlist_name)) }, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { ok() }))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { if (name.isNotBlank()) PillButton(confirmLabel, ok); PillButton(stringResource(R.string.library_cancel), { close {} }, primary = false) }
        } } }

@Composable internal fun DeletePlaylistSheet(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    SheetForm(stringResource(R.string.library_delete_playlist_title, name)) { Text(stringResource(R.string.library_delete_playlist_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PillButton(stringResource(R.string.library_delete_playlist), { close(onConfirm) }); PillButton(stringResource(R.string.library_cancel), { close {} }, primary = false) } }
}

@Composable private fun SheetForm(title: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface); content() }
@Composable internal fun songCount(count: Int) = pluralStringResource(R.plurals.library_song_count, count, count)
@Composable private fun LocalGroup.displayTitle() = if (kind == LocalGroup.Kind.FOLDER && key == "Phone storage") stringResource(R.string.library_phone_storage) else title
@Composable private fun LocalGroup.displaySubtitle() = if (kind == LocalGroup.Kind.ALBUM && songs.map { it.artist.lowercase() }.distinct().size <= 1) {
    subtitle
} else if (kind == LocalGroup.Kind.ALBUM) {
    stringResource(R.string.library_various_artists)
} else {
    songCount(songs.size)
}
@Composable internal fun LibraryMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
