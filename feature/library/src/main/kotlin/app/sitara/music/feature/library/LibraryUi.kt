package app.sitara.music.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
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
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.common.formatListening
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
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TabularMonoStyle
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.horizontalFadeEdge
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.ImportJob
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.ImportReviewRow
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.ListeningStats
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
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.albums
import app.sitara.music.core.model.artists
import app.sitara.music.core.model.computeSonicDna
import app.sitara.music.core.model.folders
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.shareTarget
import app.sitara.music.core.model.toDownload
import java.text.Collator
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val TILE_TAG = "library-tile"
private const val LARGE_TEXT = 1.5f
private const val PREVIEW_SONGS = 5
private const val CARD_SONGS = 5
internal const val ROW_TAG = "library-row"
internal const val MAX_NAME_LENGTH = 100
internal val TileWidth = 150.dp
internal val TileGap = 12.dp
private enum class PlaylistDialog { NONE, RENAME, DELETE }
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

sealed interface DetailState {
    data object Loading : DetailState; data object Failed : DetailState; data class ArtistReady(val page: ArtistPage) : DetailState
    data class AlbumReady(val album: Album) : DetailState; data class PlaylistReady(val playlist: Playlist) : DetailState
    data class LikedReady(val tracks: List<Track>) : DetailState; data class UserPlaylistReady(val playlist: UserPlaylist) : DetailState
    data object Gone : DetailState
}
fun DetailState.songs(): List<Track>? = when (this) { is DetailState.AlbumReady -> album.tracks; is DetailState.PlaylistReady -> playlist.tracks; is DetailState.ArtistReady -> page.topSongs; is DetailState.UserPlaylistReady -> playlist.tracks; is DetailState.LikedReady -> tracks; else -> null }

sealed interface StatsState { data object Loading : StatsState; data object Failed : StatsState; data class Ready(val stats: ListeningStats) : StatsState }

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
                        val newLabel = stringResource(R.string.library_new_playlist); val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
                        Box(Modifier.padding(top = 14.dp).size(SitaraSpacing.TouchTarget).clip(CircleShape).tactilePressScale(0.92f).clickable(role = Role.Button) { naming = true }.semantics { contentDescription = newLabel; text = AnnotatedString(newLabel) }, Alignment.Center) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(if (dark) Color.White.copy(0.08f) else Color.White).border(0.5.dp, if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.08f), CircleShape), Alignment.Center) { Icon(SitaraIcons.Add, null, tint = c.onSurface, modifier = Modifier.size(18.dp)) }
                        }
                    }
                }
            }
            when (state) {
                LibraryState.Loading -> item("loading", "skeleton") { LibrarySkeleton(columns) }
                LibraryState.Failed -> item("failed") { LibraryMessage(stringResource(R.string.library_failed)) }
                is LibraryState.Ready -> if (state.library.isEmpty && downloads.isEmpty() && (localSongs ?: 0) == 0) {
                    item("empty") { EmptyState(stringResource(R.string.library_empty_title), stringResource(R.string.library_empty_body), false) { PillButton(stringResource(R.string.library_find_music), onFindMusic, Modifier.padding(top = 8.dp)); PillButton(stringResource(R.string.library_import_a_playlist), onImport, primary = false); PillButton(stringResource(R.string.library_music_on_this_phone), onOnThisPhone, primary = false) } }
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
    val c = MaterialTheme.colorScheme; val hairline = hairlineOf(c.background.luminance() < 0.5f)
    val maxLines = if (LocalDensity.current.fontScale >= LARGE_TEXT) 2 else 1
    Column(Modifier.fillMaxWidth().padding(top = 2.dp).testTag("quick-access-grid")) {
        rows.forEachIndexed { idx, (ic, title, pair) ->
            Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 52.dp).clickable(role = Role.Button, onClick = pair.second).semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(ic, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium), color = c.onSurface, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(pair.first, style = TabularMonoStyle, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Icon(SitaraIcons.ChevronRight, null, tint = c.onSurfaceVariant.copy(0.6f), modifier = Modifier.size(16.dp))
            }
            if (idx < rows.lastIndex) HorizontalDivider(Modifier.padding(start = 54.dp, end = SitaraSpacing.Gutter), thickness = 0.5.dp, color = hairline)
        }
    }
}

@Composable private fun <T> PillBar(items: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    Row(modifier.horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 32.dp).horizontalScroll(rememberScrollState()).padding(start = SitaraSpacing.Gutter, end = 28.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        items.forEach { item ->
            val sel = item == selected
            Box(Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).selectable(sel, role = Role.Tab) { onSelect(item) }, Alignment.Center) {
                Box(Modifier.height(32.dp).clip(CircleShape).background(when { sel -> c.primary; dark -> Color.White.copy(0.06f); else -> Color.Black.copy(0.05f) }).padding(horizontal = 12.dp), Alignment.Center) {
                    Text(label(item), color = if (sel) c.onPrimary else c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1)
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
                item("empty") { EmptyState(stringResource(if (state.musicAccess) R.string.library_local_none_found else R.string.library_local_play_your_music), stringResource(if (state.musicAccess) R.string.library_local_none_found_body else R.string.library_local_no_access_body)) { LibraryFlowRow(Modifier.padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) { if (!state.musicAccess) PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess); PillButton(stringResource(R.string.library_local_choose_folder), onChooseFolder, primary = state.musicAccess) } } }
            } else {
                if (!state.musicAccess) item("access") { Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Text(stringResource(R.string.library_local_access_card), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.library_local_allow_access), onAllowAccess) } }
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
                item("file") { val fp = state.problem?.takeIf { it !in LINK_PROBLEMS }; Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { fp?.let { ProblemText(wording(it)) }; PillButton(stringResource(if (fp != null) R.string.library_import_choose_another_file else R.string.library_import_choose_file), onPickFile, primary = false); Text(stringResource(R.string.library_import_limits), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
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
    val layoutBtn: @Composable () -> Unit = { if (layout != null) { val g = layout == LibraryLayout.GRID; IconButton({ onLayout(if (g) LibraryLayout.LIST else LibraryLayout.GRID) }) { Icon(if (g) SitaraIcons.List else SitaraIcons.Grid, stringResource(if (g) R.string.library_show_list else R.string.library_show_grid), tint = MaterialTheme.colorScheme.onSurfaceVariant) } } }
    if (stack) {
        LibraryFlowRow(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), gap = 6.dp) { if (sortable) sortChip(); action(); layoutBtn() }
    } else {
        Row(Modifier.fillMaxWidth().padding(start = 8.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { if (sortable) sortChip(); Spacer(Modifier.weight(1f)); action(); layoutBtn() }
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
        SectionHeader(stringResource(R.string.library_downloads), Modifier.padding(top = 12.dp), subtitle = summary, action = if (downloads.any { it.state == DownloadState.DOWNLOADED } && export !is DownloadExport.Working) ({ HeaderAction(stringResource(R.string.library_export), onExport, description = stringResource(R.string.library_export_description)) }) else null)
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
        }
    }
}

@Composable internal fun DeletePlaylistSheet(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    SheetForm(stringResource(R.string.library_delete_playlist_title, name)) { Text(stringResource(R.string.library_delete_playlist_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PillButton(stringResource(R.string.library_delete_playlist), { close(onConfirm) }); PillButton(stringResource(R.string.library_cancel), { close {} }, primary = false) } }
}

@Composable private fun SheetForm(title: String, content: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface); content() }
@Composable internal fun songCount(count: Int) = pluralStringResource(R.plurals.library_song_count, count, count)
@Composable private fun LocalGroup.displayTitle() = if (kind == LocalGroup.Kind.FOLDER && key == "Phone storage") stringResource(R.string.library_phone_storage) else title
@Composable private fun LocalGroup.displaySubtitle() = when { kind == LocalGroup.Kind.ALBUM && songs.map { it.artist.lowercase() }.distinct().size <= 1 -> subtitle; kind == LocalGroup.Kind.ALBUM -> stringResource(R.string.library_various_artists); else -> songCount(songs.size) }
@Composable internal fun LibraryMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))

// --- Detail, Preview, Song Actions & Info ---
@Composable fun DetailScreen(state: DetailState, settings: SitaraSettings, saved: SavedIds, library: LibraryActions, onBack: () -> Unit, onRetry: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit, onArtist: (artistId: String) -> Unit, onAlbum: (albumId: String) -> Unit, onTrackMenu: (Track) -> Unit, contentPadding: PaddingValues, onShare: (ShareTarget) -> Unit = {}) {
    var dialog by rememberSaveable { mutableStateOf(PlaylistDialog.NONE) }; val reorder = rememberReorderState()
    var entries by remember(state) { mutableStateOf((state as? DetailState.UserPlaylistReady)?.playlist?.let { it.entryIds.zip(it.tracks) }.orEmpty()) }
    if (state is DetailState.UserPlaylistReady) {
        when (dialog) {
            PlaylistDialog.NONE -> Unit
            PlaylistDialog.RENAME -> PlaylistNameSheet(stringResource(R.string.library_rename_playlist), state.playlist.name, stringResource(R.string.library_save), { dialog = PlaylistDialog.NONE; library.renamePlaylist(state.playlist.id, it) }) { dialog = PlaylistDialog.NONE }
            PlaylistDialog.DELETE -> DeletePlaylistSheet(state.playlist.name, { dialog = PlaylistDialog.NONE; onBack(); library.deletePlaylist(state.playlist.id) }) { dialog = PlaylistDialog.NONE }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("detail-content"), contentPadding = contentPadding) {
        when (state) {
            DetailState.Loading -> item("loading") { PageMessage(stringResource(R.string.library_page_loading), onBack) }
            DetailState.Failed -> item("failed") { PageMessage(stringResource(R.string.library_page_failed), onBack) { PillButton(stringResource(R.string.library_try_again), onRetry) } }
            DetailState.Gone -> item("gone") { PageMessage(stringResource(R.string.library_playlist_gone), onBack) }
            is DetailState.ArtistReady -> {
                val p = state.page; val songs = p.topSongs
                item("header") { DetailHeader(p.artist.artwork, p.artist.name, stringResource(R.string.library_artist), artistSummary(p), null, songs, settings, onBack, onPlay, onShuffle, true, p.artist.shareTarget(), onShare) { val s = p.artist.id in saved.artists; SaveButton(s) { library.setSaved(p.artist, !s) } } }
                if (songs.isEmpty() && p.releases.isEmpty()) item("empty") { EmptyMessage(stringResource(R.string.library_artist_empty)) }
                if (songs.isNotEmpty()) { item("songs-heading") { SectionHeader(stringResource(R.string.library_top_songs), Modifier.padding(top = 16.dp)) }; trackRows(songs, saved.downloads, onPlay, onTrackMenu) }
                if (p.releases.isNotEmpty()) { item("releases-heading") { SectionHeader(stringResource(R.string.library_albums_and_singles), Modifier.padding(top = 16.dp)) }; item("releases") { LazyRow(contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { items(p.releases, key = { it.id }) { a -> ArtworkTile(a.title, a.year?.toString() ?: stringResource(R.string.library_album), a.artwork, { onAlbum(a.id) }, Modifier.width(156.dp), onLongClick = previewOnLongClick(a.preview())) } } } }
            }
            is DetailState.AlbumReady -> state.album.let { a -> item("header") { DetailHeader(a.artwork, a.title, listOfNotNull(stringResource(R.string.library_album), a.year?.toString()).joinToString(" · "), a.artist, a.artistId?.let { id -> { onArtist(id) } }, a.tracks, settings, onBack, onPlay, onShuffle, share = a.shareTarget(), onShare = onShare) { val s = a.id in saved.albums; SaveButton(s) { library.setSaved(a, !s) }; DownloadAllButton(a.tracks, saved.downloads, library) } }; collectionTracks(a.tracks, saved.downloads, R.string.library_album_empty, onPlay, onTrackMenu) }
            is DetailState.PlaylistReady -> state.playlist.let { p -> item("header") { DetailHeader(p.artwork, p.title, stringResource(R.string.library_playlist), p.curator.ifEmpty { p.description }, null, p.tracks, settings, onBack, onPlay, onShuffle, share = p.shareTarget(), onShare = onShare) { DownloadAllButton(p.tracks, saved.downloads, library) } }; collectionTracks(p.tracks, saved.downloads, R.string.library_playlist_empty, onPlay, onTrackMenu) }
            is DetailState.LikedReady -> item("header") { DetailHeader(state.tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, stringResource(R.string.library_liked_songs), stringResource(R.string.library_your_library), "", null, state.tracks, settings, onBack, onPlay, onShuffle) { DownloadAllButton(state.tracks, saved.downloads, library) } }.also { collectionTracks(state.tracks, saved.downloads, R.string.library_liked_empty, onPlay, onTrackMenu) }
            is DetailState.UserPlaylistReady -> {
                val p = state.playlist; val tracks = entries.map { it.second }
                item("header") { DetailHeader(tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, p.name, stringResource(R.string.library_your_playlist), "", null, tracks, settings, onBack, onPlay, onShuffle) { PillButton(stringResource(R.string.library_rename), { dialog = PlaylistDialog.RENAME }, primary = false); PillButton(stringResource(R.string.library_delete), { dialog = PlaylistDialog.DELETE }, primary = false); DownloadAllButton(tracks, saved.downloads, library) } }
                if (entries.isEmpty()) {
                    item("empty") { EmptyMessage(stringResource(R.string.library_user_playlist_empty)) }
                } else {
                    songsHeading(tracks); val move = { from: Int, to: Int -> entries = entries.toMutableList().apply { add(to, removeAt(from)) }; library.movePlaylistEntry(p.id, from, to) }
                    itemsIndexed(entries, key = { _, e -> "entry-${e.first}" }) { i, (entryId, track) ->
                        TrackRow(track, { onPlay(tracks, i) }, Modifier.reorderableRow(reorder, i, entries.size, move), onMore = { onTrackMenu(track) }) {
                            if (saved.downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge()
                            IconButton({ library.removePlaylistEntry(p.id, entryId) }) { Icon(SitaraIcons.Close, stringResource(R.string.library_remove_from_playlist, track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Icon(SitaraIcons.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp).dragHandle(reorder, i, entries.size, move).padding(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SaveButton(saved: Boolean, onToggle: () -> Unit) { val st = stringResource(if (saved) R.string.library_in_your_library else R.string.library_not_in_your_library); PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onToggle, Modifier.semantics { stateDescription = st }, primary = false) }
@Composable private fun DownloadAllButton(tracks: List<Track>, downloads: Map<String, DownloadState>, library: LibraryActions) { if (tracks.toDownload(downloads).isNotEmpty()) PillButton(stringResource(R.string.library_download_all), { library.download(tracks) }, primary = false) }
@Composable private fun DownloadedBadge() = Icon(SitaraIcons.Downloaded, stringResource(R.string.library_downloaded), Modifier.padding(horizontal = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
@Composable private fun artistSummary(page: ArtistPage) = listOfNotNull(page.topSongs.size.takeIf { it > 0 }?.let { songCount(it) }, page.releases.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.library_release_count, it, it) }).joinToString(" · ")
private fun LazyListScope.collectionTracks(tracks: List<Track>, downloads: Map<String, DownloadState>, @StringRes emptyText: Int, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) { if (tracks.isEmpty()) item("empty") { EmptyMessage(stringResource(emptyText)) } else { songsHeading(tracks); trackRows(tracks, downloads, onPlay, onTrackMenu) } }
private fun LazyListScope.songsHeading(tracks: List<Track>) = item("songs-heading") { SectionHeader(stringResource(R.string.library_songs), subtitle = stringResource(R.string.library_joined, songCount(tracks.size), formatDuration(tracks.sumOf { it.durationMs })), modifier = Modifier.padding(top = 16.dp)) }
private fun LazyListScope.trackRows(tracks: List<Track>, downloads: Map<String, DownloadState>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) = itemsIndexed(tracks, key = { i, t -> "track-${t.id}-$i" }) { index, track -> TrackRow(track, { onPlay(tracks, index) }, onMore = { onTrackMenu(track) }) { if (downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge(); if (track.durationMs > 0) Text(formatDuration(track.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DetailHeader(artwork: Artwork, title: String, kind: String, subtitle: String, onSubtitle: (() -> Unit)?, tracks: List<Track>, settings: SitaraSettings, onBack: () -> Unit, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, round: Boolean = false, share: ShareTarget? = null, onShare: (ShareTarget) -> Unit = {}, actions: @Composable () -> Unit = {}) = SitaraTheme(settings, nowPlaying = artwork, dark = true) {
    Box(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter).clip(RoundedCornerShape(SitaraRadius.Artwork))) {
        ArtworkBackdrop(artwork, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack); Spacer(Modifier.weight(1f)); if (share != null) GlassIconButton(SitaraIcons.Share, stringResource(R.string.library_share_page, title), { onShare(share) }) }
            ArtworkImage(artwork, Modifier.size(152.dp).align(Alignment.CenterHorizontally), cornerRadius = if (round) 76.dp else SitaraRadius.Tile)
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() }); Text(kind, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            if (subtitle.isNotEmpty()) { val open = stringResource(R.string.library_open_artist); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = onSubtitle?.let { Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = open, onClick = it) } ?: Modifier) }
            LibraryFlowRow(gap = 12.dp) { if (tracks.isNotEmpty()) { PillButton(stringResource(R.string.library_play_all), { onPlay(tracks, 0) }); PillButton(stringResource(R.string.library_shuffle), { onShuffle(tracks) }, primary = false) }; actions() }
        }
    }
}

@Composable private fun PageMessage(message: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) = Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack); Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() }); Box(Modifier.padding(horizontal = 8.dp)) { action() } }
@Composable private fun EmptyMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(SitaraSpacing.Gutter))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun CollectionPreviewSheet(preview: CollectionPreview, state: DetailState, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, onOpen: () -> Unit, onRetry: () -> Unit, onShare: (() -> Unit)?, saved: Boolean = false, onSave: (() -> Unit)? = null) {
    val songs = state.songs()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("collection-preview")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(preview.artwork, Modifier.size(72.dp), cornerRadius = if (preview.kind == CollectionPreview.Kind.ARTIST) 36.dp else SitaraRadius.Cover); Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { Text(preview.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }); Text(preview.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        LibraryFlowRow(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), gap = 12.dp) {
            if (!songs.isNullOrEmpty()) { PillButton(stringResource(R.string.library_play), { onPlay(songs, 0) }); PillButton(stringResource(R.string.library_shuffle), { onShuffle(songs) }, primary = false) }
            if (onSave != null) PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onSave, primary = false)
            PillButton(stringResource(R.string.library_open), onOpen, primary = false); if (onShare != null) PillButton(stringResource(R.string.library_share), onShare, primary = false)
        }
        when {
            state == DetailState.Gone -> Text(stringResource(R.string.library_preview_gone), modifier = Modifier.padding(SitaraSpacing.Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            state == DetailState.Failed -> Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(stringResource(R.string.library_preview_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); PillButton(stringResource(R.string.library_try_again), onRetry, primary = false) }
            songs == null || songs.isEmpty() -> Text(stringResource(if (songs == null) R.string.library_preview_loading else R.string.library_preview_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp))
            else -> songs.take(PREVIEW_SONGS).forEachIndexed { i, t -> TrackRow(t, { onPlay(songs, i) }, moreButton = false) }
        }
        if (songs != null && songs.size > PREVIEW_SONGS) Text(stringResource(R.string.library_preview_more, songs.size - PREVIEW_SONGS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
    }
}

private data class MenuAction(val icon: ImageVector, @StringRes val label: Int, val onClick: () -> Unit, val tag: String? = null)

@Composable fun SongActions(track: Track, liked: Boolean, download: DownloadState?, onToggleLike: () -> Unit, onPlayNext: () -> Unit, onAddToQueue: () -> Unit, onAddToPlaylist: () -> Unit, onDownload: () -> Unit, onRemoveDownload: () -> Unit, onShare: () -> Unit = {}, onInfo: () -> Unit = {}) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-actions")) {
        SheetTrackHeading(track)
        listOfNotNull(
            MenuAction(if (liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, if (liked) R.string.library_unlike else R.string.library_like, onToggleLike),
            MenuAction(SitaraIcons.Next, R.string.library_play_next, onPlayNext), MenuAction(SitaraIcons.Queue, R.string.library_add_to_queue, onAddToQueue), MenuAction(SitaraIcons.Add, R.string.library_add_to_playlist, onAddToPlaylist),
            if (track.isLocal) null else when (download) { null, DownloadState.FAILED -> MenuAction(SitaraIcons.Download, R.string.library_download, onDownload); DownloadState.DOWNLOADED -> MenuAction(SitaraIcons.Delete, R.string.library_remove_download, onRemoveDownload); else -> MenuAction(SitaraIcons.Close, R.string.library_cancel_download, onRemoveDownload) },
            if (track.isLocal) null else MenuAction(SitaraIcons.Share, R.string.library_share, onShare), MenuAction(SitaraIcons.Info, R.string.library_song_info, onInfo, "song-info"),
        ).forEach { a -> Row((a.tag?.let { Modifier.testTag(it) } ?: Modifier).fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = a.onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Icon(a.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Text(stringResource(a.label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) } }
    }

@Composable fun AddToPlaylist(track: Track, playlists: List<PlaylistSummary>, onPick: (PlaylistSummary) -> Unit, onCreate: (name: String) -> Unit) = rememberSaveable { mutableStateOf("") }.let { name ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp).testTag("playlist-picker")) {
        SheetTrackHeading(track); Text(stringResource(R.string.library_add_to_playlist), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(name.value, { name.value = it.take(MAX_NAME_LENGTH) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.library_new_playlist)) }); if (name.value.isNotBlank()) PillButton(stringResource(R.string.library_create), { onCreate(name.value.trim()) }) }
        if (playlists.isEmpty()) LibraryMessage(stringResource(R.string.library_no_playlists)) else LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) { items(playlists, key = { it.id }) { p -> CollectionRow(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPick(p) }, Modifier.padding(horizontal = SitaraSpacing.Gutter), covers = p.covers) } }
    }
}

@Composable private fun SheetTrackHeading(track: Track) = Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) { Text(track.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis); if (track.album.isNotBlank()) Text(track.album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

data class TrackFacts(val title: String, val artist: String, val album: String? = null, val source: String, val format: String? = null, val size: String? = null, val plays: String? = null, val lastPlayed: String? = null)
fun trackFacts(track: Track, source: String, format: StreamFormat? = null, sizeBytes: Long? = null, plays: String? = null, lastPlayed: String? = null) = TrackFacts(track.title.trim(), track.artist.trim(), track.album.trim().ifBlank { null }, source.trim(), format?.label?.trim()?.ifBlank { null }, sizeBytes?.takeIf { it > 0 }?.let(::formatBytes), plays?.trim()?.ifBlank { null }, lastPlayed?.trim()?.ifBlank { null })
@Composable fun songSourceLabel(local: Boolean) = stringResource(if (local) R.string.library_info_on_this_phone else R.string.library_info_youtube_music)
@Composable fun playsLabel(count: Int) = pluralStringResource(R.plurals.library_play_count, count, count)
fun lastPlayedLabel(atMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String = Instant.ofEpochMilli(atMs).atZone(zone).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

@Composable fun TrackInfoSheet(facts: TrackFacts) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-info-sheet")) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp)) { Text(facts.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface); Text(facts.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    listOfNotNull(
        facts.album?.let { Triple(R.string.library_info_album, it, "album") }, Triple(R.string.library_info_source, facts.source, "source"),
        facts.format?.let { Triple(R.string.library_info_format, it, "format") }, facts.size?.let { Triple(R.string.library_info_size, it, "size") },
        (facts.plays ?: if (facts.lastPlayed == null) stringResource(R.string.library_info_not_played) else null)?.let { Triple(R.string.library_info_plays, it, "plays") },
        facts.lastPlayed?.let { Triple(R.string.library_info_last_played, it, "last-played") },
    ).forEach { (l, v, tag) -> Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp).testTag("song-info-$tag"), horizontalArrangement = Arrangement.spacedBy(16.dp)) { Text(stringResource(l), Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End) } }
}

// --- Listening Stats & Sonic DNA ---
@Composable fun StatsScreen(state: StatsState, range: StatsRange, historyPaused: Boolean, onRange: (StatsRange) -> Unit, onBack: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onArtist: (artistId: String) -> Unit, contentPadding: PaddingValues, equaliser: EqualiserSettings = EqualiserSettings()) {
    val sharing = rememberSaveable { mutableStateOf(false) }; val shareable = (state as? StatsState.Ready)?.stats?.takeUnless { it.isEmpty }
    if (sharing.value && shareable != null) StatsShareSheet(shareable, range, equaliser) { sharing.value = false }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("stats-content"), contentPadding = contentPadding) {
        item("header") { LibraryPageHeader(stringResource(R.string.library_your_stats), onBack) { if (shareable != null) GlassIconButton(SitaraIcons.Share, stringResource(R.string.library_stats_share), { sharing.value = true }) } }
        item("ranges") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) { StatsRange.entries.forEach { RangePill(it.displayName(), it == range) { onRange(it) } } } }
        if (historyPaused) item("paused") { StatsMessage(stringResource(R.string.library_stats_paused)) }
        when (state) {
            StatsState.Loading -> item("loading", "skeleton") { StatsSkeleton() }
            StatsState.Failed -> item("failed") { StatsMessage(stringResource(R.string.library_stats_failed)) }
            is StatsState.Ready -> if (state.stats.isEmpty) item("empty") { val r = when (range) { StatsRange.WEEK -> R.string.library_stats_nothing_week; StatsRange.MONTH -> R.string.library_stats_nothing_month; StatsRange.YEAR -> R.string.library_stats_nothing_year; StatsRange.ALL_TIME -> R.string.library_stats_not_enough }; EmptyState(stringResource(r), stringResource(R.string.library_stats_empty_body)) } else statsSections(state.stats, range, equaliser, onPlay, onArtist)
        }
    }
}

@Composable private fun RangePill(label: String, selected: Boolean, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val fill = when { selected -> c.primary; dark -> SitaraColors.ObsidianElevated; else -> Color.White }
    Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) c.onPrimary else c.onSurfaceVariant, modifier = Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape).background(fill).border(0.5.dp, if (selected) Color.Transparent else hairlineOf(dark), CircleShape).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp))
}

private fun LazyListScope.statsSections(stats: ListeningStats, range: StatsRange, equaliser: EqualiserSettings, onPlay: (List<Track>, Int) -> Unit, onArtist: (String) -> Unit) {
    item("sonic-dna") { SonicDnaHeroCard(remember(stats, equaliser) { computeSonicDna(stats, equaliser) }, stats) }
    item("totals") { Totals(stats, range) }
    item("hours-heading") { SectionHeader(stringResource(R.string.library_stats_when), Modifier.padding(top = 6.dp), subtitle = stats.peakHour?.let { stringResource(R.string.library_stats_peak, hourLabel(it)) }) }
    item("hours") { HourChart(stats) }
    item("songs-heading") { SectionHeader(stringResource(R.string.library_top_songs), Modifier.padding(top = 6.dp)) }
    val tracks = stats.topSongs.map { it.track }
    itemsIndexed(stats.topSongs, key = { _, song -> "song-${song.track.id}" }) { i, song -> RankedSong(i + 1, song) { onPlay(tracks, i) } }
    item("artists-heading") { SectionHeader(stringResource(R.string.library_stats_top_artists), Modifier.padding(top = 12.dp)) }
    item("artists") { StatRail(stats.topArtists, { it.artistId ?: it.name }) { a -> StatTile(a.name, playsAndTime(a.plays, a.listenedMs), a.artwork, true, a.artistId?.let { id -> { onArtist(id) } }) } }
    if (stats.topAlbums.isNotEmpty()) { item("albums-heading") { SectionHeader(stringResource(R.string.library_stats_top_albums), Modifier.padding(top = 12.dp)) }; item("albums") { StatRail(stats.topAlbums, { "${it.title}|${it.artist}" }) { a -> StatTile(a.title, stringResource(R.string.library_joined, a.artist, playsAndTime(a.plays, a.listenedMs)), a.artwork, false, null) } } }
}

@Composable private fun SonicDnaHeroCard(dna: SonicDna, stats: ListeningStats) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val p = c.primary; val aura = if (dark) Color(0xFF7C6BFF) else Color(0xFF5D4EE0); val shape = RoundedCornerShape(SitaraRadius.Artwork)
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().lightShadow(dark, shape, 4.dp, 0.06f, 0.08f).clip(shape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).drawWithCache { val g1 = Brush.radialGradient(listOf(p.copy(if (dark) 0.10f else 0.06f), Color.Transparent), Offset(size.width * 0.18f, size.height * 0.16f), size.maxDimension * 0.78f); val g2 = Brush.radialGradient(listOf(aura.copy(if (dark) 0.08f else 0.05f), Color.Transparent), Offset(size.width * 0.88f, size.height * 0.86f), size.maxDimension * 0.68f); onDrawBehind { drawRect(g1); drawRect(g2) } }.border(0.5.dp, hairlineOf(dark), shape).semantics(mergeDescendants = true) {}.padding(18.dp).testTag("sonic-dna-card"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(SitaraIcons.Star, null, tint = p, modifier = Modifier.size(16.dp)); Text(stringResource(R.string.library_sonic_dna), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = p, modifier = Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(c.onSurface.copy(if (dark) 0.10f else 0.06f)).padding(horizontal = 9.dp, vertical = 3.dp)) { Text(stringResource(R.string.library_sonic_dna_local), style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(dna.archetype, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = c.onSurface, modifier = Modifier.weight(1f))
            SonicDnaRadarEmblem(dna, stats, p, aura, c.onSurface)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SonicDnaMetric(stringResource(R.string.library_sonic_dna_chronotype), dna.chronotype, Modifier.weight(1f)); SonicDnaMetric(stringResource(R.string.library_sonic_dna_peak_hour), dna.peakHourLabel, Modifier.weight(1f)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SonicDnaMetric(stringResource(R.string.library_sonic_dna_diversity), stringResource(R.string.library_sonic_dna_diversity_value, dna.diversityScore), Modifier.weight(1f)); SonicDnaMetric(stringResource(R.string.library_sonic_dna_signature), dna.soundSignature, Modifier.weight(1f)) }
    }
}

@Composable private fun SonicDnaRadarEmblem(dna: SonicDna, stats: ListeningStats, accent: Color, secondary: Color, ink: Color) {
    val axes = remember(dna, stats) {
        val peak = stats.listenedByHour.max().coerceAtLeast(1L).toFloat()
        val b = List(4) { i -> stats.listenedByHour.subList(i * 6, (i + 1) * 6).maxOrNull()?.toFloat()?.div(peak)?.coerceIn(0.32f, 1f) ?: 0.5f }
        listOf((dna.diversityScore / 100f).coerceIn(0.35f, 1f), b[0], b[1], (stats.topSongs.size / 10f).coerceIn(0.40f, 1f), b[2], b[3])
    }
    Canvas(Modifier.size(58.dp).clearAndSetSemantics {}) {
        val cx = size.width * 0.5f; val cy = size.height * 0.5f; val rMax = size.minDimension * 0.45f; val sides = axes.size; val ringStroke = 0.8.dp.toPx(); val path = Path()
        listOf(1f, 0.64f, 0.32f).forEach { scale ->
            path.reset()
            for (i in 0 until sides) { val a = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / sides); val x = cx + rMax * scale * cos(a); val y = cy + rMax * scale * sin(a); if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
            path.close(); drawPath(path, ink.copy(0.14f), style = Stroke(ringStroke))
        }
        path.reset(); val nodes = ArrayList<Offset>(sides)
        for (i in 0 until sides) { val a = -PI.toFloat() / 2f + i * (2f * PI.toFloat() / sides); val rx = cx + rMax * axes[i] * cos(a); val ry = cy + rMax * axes[i] * sin(a); nodes += Offset(rx, ry); drawLine(ink.copy(0.12f), Offset(cx, cy), Offset(cx + rMax * cos(a), cy + rMax * sin(a)), ringStroke); if (i == 0) path.moveTo(rx, ry) else path.lineTo(rx, ry) }
        path.close()
        drawPath(path, Brush.radialGradient(listOf(accent.copy(0.48f), secondary.copy(0.24f)), Offset(cx, cy), rMax))
        drawPath(path, accent, style = Stroke(1.5.dp.toPx()))
        nodes.forEach { drawCircle(accent, 2.2.dp.toPx(), it) }
        drawCircle(ink.copy(0.85f), 2.dp.toPx(), Offset(cx, cy))
    }
}

@Composable private fun SonicDnaMetric(label: String, value: String, modifier: Modifier) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f
    Column(modifier.clip(RoundedCornerShape(14.dp)).background(c.onSurface.copy(if (dark) 0.07f else 0.05f)).border(0.5.dp, c.onSurface.copy(if (dark) 0.12f else 0.08f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable private fun Totals(stats: ListeningStats, range: StatsRange) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val shape = RoundedCornerShape(SitaraRadius.Artwork)
    val inRes = when (range) { StatsRange.WEEK -> R.string.library_stats_listened_week; StatsRange.MONTH -> R.string.library_stats_listened_month; StatsRange.YEAR -> R.string.library_stats_listened_year; StatsRange.ALL_TIME -> R.string.library_stats_listened_all_time }
    Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 6.dp).fillMaxWidth().lightShadow(dark, shape, 3.dp, 0.05f, 0.07f).clip(shape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).border(0.5.dp, hairlineOf(dark), shape).semantics(mergeDescendants = true) {}.padding(horizontal = 18.dp, vertical = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(formatListening(stats.listenedMs), style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold, color = c.primary)
            Text(stringResource(inRes), style = MaterialTheme.typography.bodyMedium, color = c.onSurface)
        }
        Box(Modifier.clip(CircleShape).background(c.primary.copy(if (dark) 0.14f else 0.10f)).border(0.5.dp, c.primary.copy(0.24f), CircleShape).padding(horizontal = 12.dp, vertical = 7.dp)) {
            Text(playsLabel(stats.plays), style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"), color = c.primary, maxLines = 1)
        }
    }
}

@Composable private fun HourChart(stats: ListeningStats) {
    val hours = stats.listenedByHour; val peakHour = stats.peakHour
    val topHours = hours.indices.filter { hours[it] > 0 }.sortedByDescending { hours[it] }.take(3).map { stringResource(R.string.library_stats_hour_entry, hourLabel(it), formatListening(hours[it])) }.joinToString("; ")
    val summary = stringResource(R.string.library_stats_hours_summary, topHours)
    val peak = MaterialTheme.colorScheme.primary; val rest = peak.copy(0.45f); val base = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 4.dp).clearAndSetSemantics { contentDescription = summary }) {
        Canvas(Modifier.fillMaxWidth().height(92.dp)) {
            val most = hours.max().coerceAtLeast(1); val slot = size.width / hours.size; val bar = slot * 0.62f; val floor = 3.dp.toPx()
            hours.forEachIndexed { h, ms -> val ht = if (ms == 0L) floor else maxOf(floor, size.height * ms / most); drawRoundRect(when { ms == 0L -> base; h == peakHour -> peak; else -> rest }, Offset(h * slot + (slot - bar) / 2, size.height - ht), Size(bar, ht), CornerRadius(bar / 2)) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) { listOf(0, 6, 12, 18).forEach { Text(hourLabel(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)) } }
    }
}

@Composable private fun RankedSong(rank: Int, song: SongTotal, onClick: () -> Unit) {
    val track = song.track; val detail = playsAndTime(song.plays, song.listenedMs); val desc = stringResource(R.string.library_stats_ranked_song, rank, track.title, track.artist, detail)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = desc }.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(24.dp)); ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
        Column(Modifier.weight(1f)) { Text(track.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(stringResource(R.string.library_joined, track.artist, detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

@Composable private fun <T> StatRail(items: List<T>, key: (T) -> Any, tile: @Composable (T) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) { items(items, key = key) { Column(Modifier.width(TileWidth)) { tile(it) } } }

@Composable private fun StatTile(title: String, subtitle: String, artwork: Artwork, round: Boolean, onClick: (() -> Unit)?) =
    Column(Modifier.clip(RoundedCornerShape(topStart = SitaraRadius.Tile, topEnd = SitaraRadius.Tile)).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).semantics(mergeDescendants = true) { contentDescription = "$title, $subtitle" }, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ArtworkImage(artwork, Modifier.fillMaxWidth(), cornerRadius = if (round) 500.dp else SitaraRadius.Tile)
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }

@Composable private fun StatsMessage(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(SitaraSpacing.Gutter))
@Composable private fun StatsSkeleton() { val p = rememberPlaceholderPulse(); val loading = stringResource(R.string.library_stats_loading); Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).clearAndSetSemantics { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(16.dp)) { PlaceholderBlock(p, Modifier.fillMaxWidth().height(132.dp), RoundedCornerShape(SitaraRadius.Artwork)); PlaceholderBlock(p, Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(SitaraRadius.Tile)); repeat(3) { PlaceholderBlock(p, Modifier.fillMaxWidth().height(48.dp), CircleShape) } } }

@Composable private fun StatsShareSheet(stats: ListeningStats, range: StatsRange, equaliser: EqualiserSettings = EqualiserSettings(), onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val card = rememberGraphicsLayer(); val title = stringResource(R.string.library_stats_share)
    SitaraSheet(onDismiss) { close -> Column(Modifier.verticalScroll(rememberScrollState()).padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.library_share_image), { scope.launch { shareImage(ctx, card.toImageBitmap().asAndroidBitmap(), "sitara-stats.png", title); close {} } }) }
        StatsShareCard(stats, range, Modifier.drawWithContent { card.record { this@drawWithContent.drawContent() }; drawLayer(card) }, equaliser = equaliser)
    } }
}

@Composable fun StatsShareCard(stats: ListeningStats, range: StatsRange, modifier: Modifier = Modifier, equaliser: EqualiserSettings = EqualiserSettings()) {
    val top = stats.topSongs.take(CARD_SONGS); val artist = stats.topArtists.firstOrNull(); val dna = remember(stats, equaliser) { computeSonicDna(stats, equaliser) }; val heading = stringResource(R.string.library_share_heading, range.displayName())
    val summary = listOfNotNull(heading, stringResource(R.string.library_share_sonic_dna_summary, dna.archetype, dna.chronotype), stringResource(R.string.library_share_listened_summary, formatListening(stats.listenedMs)), artist?.let { stringResource(R.string.library_share_top_artist_summary, it.name) }, stringResource(R.string.library_share_top_songs_summary, top.mapIndexed { i, s -> stringResource(R.string.library_share_song_entry, i + 1, s.track.title, s.track.artist) }.joinToString("; "))).joinToString(". ")
    Box(modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(SitaraRadius.Artwork)).testTag("stats-share-card").clearAndSetSemantics { contentDescription = summary }) {
        top.firstOrNull()?.let { ArtworkBackdrop(it.track.artwork, Modifier.fillMaxSize()) }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(SitaraIcons.Star, null, tint = SitaraColors.StageContent, modifier = Modifier.size(16.dp)); Text(heading, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageSecondary) }
            Row(Modifier.padding(top = 8.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(0.75.dp, Color.White.copy(0.28f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dna.archetype, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis); Text("· ${dna.chronotype} · ${dna.soundSignature}", style = MaterialTheme.typography.labelSmall, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            top.firstOrNull()?.let { ArtworkImage(it.track.artwork, Modifier.padding(top = 12.dp).fillMaxWidth(0.38f), cornerRadius = SitaraRadius.Tile) }
            Spacer(Modifier.weight(1f))
            Text(formatListening(stats.listenedMs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = SitaraColors.StageContent); Text(stringResource(R.string.library_share_listened), style = MaterialTheme.typography.titleMedium, color = SitaraColors.StageSecondary)
            artist?.let { Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { ArtworkImage(it.artwork, Modifier.size(44.dp), cornerRadius = 500.dp); Column { Text(stringResource(R.string.library_share_top_artist), style = MaterialTheme.typography.labelMedium, color = SitaraColors.StageSecondary); Text(it.name, style = MaterialTheme.typography.titleMedium, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
            Text(stringResource(R.string.library_top_songs), style = MaterialTheme.typography.labelMedium, color = SitaraColors.StageSecondary, modifier = Modifier.padding(top = 16.dp))
            top.forEachIndexed { i, song -> Row(verticalAlignment = Alignment.CenterVertically) { Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageSecondary, textAlign = TextAlign.End, modifier = Modifier.width(20.dp).padding(end = 8.dp)); Column { Text(song.track.title, style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(song.track.artist, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
        }
    }
}

private fun hairlineOf(dark: Boolean) = if (dark) SitaraColors.ObsidianHairline else SitaraColors.AlabasterHairline
private fun Modifier.lightShadow(dark: Boolean, shape: RoundedCornerShape, elevation: Dp, ambient: Float, spot: Float) = if (dark) this else shadow(elevation, shape, clip = false, ambientColor = Color.Black.copy(ambient), spotColor = Color.Black.copy(spot))
@Composable private fun playsAndTime(count: Int, ms: Long) = stringResource(R.string.library_joined, playsLabel(count), formatListening(ms))
private fun hourLabel(hour: Int) = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
