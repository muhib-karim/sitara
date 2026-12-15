package app.sitara.music

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.sitara.music.core.common.FuzzySearch
import app.sitara.music.core.data.local.musicPermission
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.LocalCollectionPreview
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.ScrollEdge
import app.sitara.music.core.designsystem.ShareSheetContent
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.shareQrCard
import app.sitara.music.core.designsystem.shareText
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.shareTarget
import app.sitara.music.core.player.AudioSignalPathBuilder
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.HomeScreen
import app.sitara.music.feature.home.MoodScreen
import app.sitara.music.feature.library.AddToPlaylist
import app.sitara.music.feature.library.CollectionPreviewSheet
import app.sitara.music.feature.library.DetailScreen
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportScreen
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryScreen
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalActions
import app.sitara.music.feature.library.LocalGroupScreen
import app.sitara.music.feature.library.LocalKind
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.LocalScreen
import app.sitara.music.feature.library.PlaylistNameSheet
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SongActions
import app.sitara.music.feature.library.StatsScreen
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.library.TrackInfoSheet
import app.sitara.music.feature.library.groups
import app.sitara.music.feature.library.lastPlayedLabel
import app.sitara.music.feature.library.playsLabel
import app.sitara.music.feature.library.songSourceLabel
import app.sitara.music.feature.library.trackFacts
import app.sitara.music.feature.player.EqualiserScreen
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerSheet
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.player.equaliserSummary
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchScreen
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.BackupActions
import app.sitara.music.feature.settings.BackupScreen
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingScreen
import app.sitara.music.feature.settings.ScrobblingState
import app.sitara.music.feature.settings.SettingsScreen
import app.sitara.music.feature.settings.SignInStep
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import java.time.LocalDate
import java.util.Calendar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private val WIDE_LAYOUT_BREAKPOINT = 600.dp
private val RAIL_START_INSET = 112.dp
private val WIDE_CONTENT_MAX_WIDTH = 960.dp
private const val FOLD_SLOP = 2f
private const val BACKUP_TYPE = "application/json"
private val PLAYLIST_FILE_TYPES = arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")

enum class Tab(@StringRes val label: Int, val icon: ImageVector) {
    HOME(R.string.app_tab_home, SitaraIcons.Home),
    SEARCH(R.string.app_tab_search, SitaraIcons.Search),
    LIBRARY(R.string.app_tab_library, SitaraIcons.Library),
    SETTINGS(R.string.app_tab_settings, SitaraIcons.Settings),
}

sealed interface DetailRoute {
    data class Artist(val id: String) : DetailRoute
    data class Album(val id: String) : DetailRoute
    data class Playlist(val id: String) : DetailRoute
    data object LikedSongs : DetailRoute
    data class UserPlaylist(val id: Long) : DetailRoute
    data class Mood(val params: String, val title: String) : DetailRoute
    data object Stats : DetailRoute
    data object Import : DetailRoute
    data object Scrobbling : DetailRoute
    data object OnThisPhone : DetailRoute
    data class LocalGroup(val kind: LocalKind, val key: String) : DetailRoute
    data object Backup : DetailRoute
}

fun DetailRoute.encode(): String = when (this) {
    is DetailRoute.Artist -> "artist:$id"
    is DetailRoute.Album -> "album:$id"
    is DetailRoute.Playlist -> "playlist:$id"
    DetailRoute.LikedSongs -> "liked:songs"
    is DetailRoute.UserPlaylist -> "mine:$id"
    is DetailRoute.Mood -> "mood:$params|$title"
    DetailRoute.Stats -> "stats:listening"
    DetailRoute.Import -> "import:playlist"
    DetailRoute.Scrobbling -> "scrobbling:services"
    DetailRoute.OnThisPhone -> "local:phone"
    is DetailRoute.LocalGroup -> "localgroup:${kind.name}|$key"
    DetailRoute.Backup -> "backup:file"
}

fun decodeDetailRoute(saved: String): DetailRoute? {
    val id = saved.substringAfter(':', "").ifEmpty { return null }
    return when (saved.substringBefore(':')) {
        "artist" -> DetailRoute.Artist(id)
        "album" -> DetailRoute.Album(id)
        "playlist" -> DetailRoute.Playlist(id)
        "liked" -> DetailRoute.LikedSongs
        "stats" -> DetailRoute.Stats
        "import" -> DetailRoute.Import
        "scrobbling" -> DetailRoute.Scrobbling
        "mine" -> id.toLongOrNull()?.let(DetailRoute::UserPlaylist)
        "mood" -> DetailRoute.Mood(id.substringBefore('|').ifEmpty { return null }, id.substringAfter('|', "").ifEmpty { return null })
        "local" -> DetailRoute.OnThisPhone
        "backup" -> DetailRoute.Backup
        "localgroup" -> LocalKind.entries.firstOrNull { it.name == id.substringBefore('|') && it != LocalKind.SONGS }?.let { DetailRoute.LocalGroup(it, id.substringAfter('|', "").ifEmpty { return null }) }
        else -> null
    }
}

fun CollectionPreview.route(): DetailRoute = when (kind) {
    CollectionPreview.Kind.ALBUM -> DetailRoute.Album(id)
    CollectionPreview.Kind.PLAYLIST -> DetailRoute.Playlist(id)
    CollectionPreview.Kind.ARTIST -> DetailRoute.Artist(id)
    CollectionPreview.Kind.OWN_PLAYLIST -> DetailRoute.UserPlaylist(id.toLong())
}

interface DetailPages {
    fun state(route: DetailRoute): StateFlow<DetailState>
    fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState>
    fun stats(range: StatsRange): StateFlow<StatsState>
    fun retry(route: DetailRoute)
}

@Composable
fun SitaraRoot(vm: AppViewModel, systemReducedMotion: Boolean) {
    val settings by vm.settings.collectAsState()
    val player by vm.playerState.collectAsState()
    val effectiveSettings = if (systemReducedMotion) settings.copy(reducedMotion = true) else settings
    val liveAudioEnergy = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player.isPlaying, effectiveSettings.reducedMotion, effectiveSettings.pureBlack) {
        if (player.isPlaying && !effectiveSettings.reducedMotion && !effectiveSettings.pureBlack) {
            PlaybackEngineRegistry.spectrum.collect { liveAudioEnergy.floatValue = (it.bass * 0.65f + it.rms * 0.35f).coerceIn(0f, 1f) }
        } else {
            liveAudioEnergy.floatValue = 0f
        }
    }
    CompositionLocalProvider(LocalAudioEnergy provides { liveAudioEnergy.floatValue }) {
        SitaraShell(
            effectiveSettings, vm.home.collectAsState().value, vm.library.collectAsState().value, vm.query.collectAsState().value,
            vm.searchFilter.collectAsState().value, vm.search.collectAsState().value, player, vm, vm, { vm.query.value = it },
            vm::setSearchFilter, vm::retrySearch, vm::play, vm::shuffle, vm::updateSettings,
            tabRequests = vm.requestedTabs, playerRequests = vm.requestedPlayer, detailRequests = vm.requestedDetail,
            savedIds = vm.savedIds.collectAsState().value, playlists = vm.playlists.collectAsState().value,
            libraryActions = vm, homeActions = vm.homeActions, downloads = vm.downloads.collectAsState().value,
            playCounts = vm.playCounts.collectAsState().value, formats = vm.formats.collectAsState().value,
            onRemoveAllDownloads = vm::removeAllDownloads, onClearHistory = vm::clearListeningHistory,
            searchLanding = vm.searchLanding.collectAsState().value, searchActions = vm,
            imports = vm.imports.state.collectAsState().value, importActions = vm.imports, importRequests = vm.requestedImport,
            scrobbling = vm.scrobbling.state.collectAsState().value, scrobblingActions = vm.scrobbling,
            local = vm.local.collectAsState().value, localActions = vm, backup = vm.backups.state.collectAsState().value,
            backupActions = vm.backups, export = vm.exports.state.collectAsState().value,
            onExportDownloads = vm.exports::export, connectStatus = vm.connectStatus.collectAsState().value,
        )
    }
}

@Composable
fun SitaraShell(
    settings: SitaraSettings, home: HomeFeed, library: LibraryState, query: String, searchFilter: SearchFilter,
    search: SearchState, player: PlayerUiState, actions: PlayerActions, details: DetailPages,
    onQueryChange: (String) -> Unit, onSearchFilterChange: (SearchFilter) -> Unit, onRetrySearch: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, onSettingsChange: (SitaraSettings) -> Unit,
    initialTab: Tab = Tab.HOME, initialDetail: DetailRoute? = null, initialSettingsOpen: Boolean = false,
    playerExpanded: Boolean = false, playerPage: Int = 0, greetingText: String = greeting(),
    tabRequests: Flow<Tab> = emptyFlow(), playerRequests: Flow<Unit> = emptyFlow(), detailRequests: Flow<DetailRoute> = emptyFlow(),
    savedIds: SavedIds = SavedIds(), playlists: List<PlaylistSummary> = emptyList(),
    libraryActions: LibraryActions = LibraryActions.None, homeActions: HomeActions = HomeActions.None,
    downloads: List<SongDownload> = emptyList(), playCounts: List<PlayCount> = emptyList(), formats: Map<String, StreamFormat> = emptyMap(),
    onRemoveAllDownloads: () -> Unit = {}, onClearHistory: () -> Unit = {},
    searchLanding: SearchLanding = SearchLanding(), searchActions: SearchActions = SearchActions.None,
    imports: ImportState = ImportState.Start(), importActions: ImportActions = ImportActions.None, importRequests: Flow<Unit> = emptyFlow(),
    scrobbling: ScrobblingState = ScrobblingState(), scrobblingActions: ScrobblingActions = ScrobblingActions.None,
    local: LocalLibraryState = LocalLibraryState(), localActions: LocalActions = LocalActions.None,
    backup: BackupStatus = BackupStatus.Idle, backupActions: BackupActions = BackupActions.None,
    export: DownloadExport = DownloadExport.Idle, onExportDownloads: (String) -> Unit = {},
    shareQrImage: suspend (Context, ShareTarget) -> Unit = ::shareQrCard, connectStatus: ConnectStatus = ConnectStatus.Off,
) {
    var tab by rememberSaveable { mutableStateOf(if (initialSettingsOpen) Tab.SETTINGS else initialTab) }
    var detailStack by rememberSaveable(stateSaver = DetailStackSaver) { mutableStateOf(listOfNotNull(initialDetail)) }
    val browseState = rememberSaveableStateHolder()
    var menuTrack by remember { mutableStateOf<Track?>(null) }
    var infoTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTrack by remember { mutableStateOf<Track?>(null) }
    var queueToSave by remember { mutableStateOf<List<Track>?>(null) }
    var equaliserOpen by rememberSaveable { mutableStateOf(false) }
    var dockFolded by rememberSaveable { mutableStateOf(false) }
    val foldOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                when { consumed.y < -FOLD_SLOP -> dockFolded = true; consumed.y > FOLD_SLOP -> dockFolded = false }
                return Offset.Zero
            }
        }
    }
    val shellScope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val exportMessage = exportSummary(export)
    var wasExporting by remember { mutableStateOf(false) }
    LaunchedEffect(export) {
        if (export is DownloadExport.Working) wasExporting = true
        if (wasExporting && (export is DownloadExport.Done || export is DownloadExport.Failed)) { wasExporting = false; exportMessage?.let { snackbar.showSnackbar(it) } }
    }
    val imageFailure = stringResource(R.string.app_share_image_failed)
    var shareTarget by remember { mutableStateOf<ShareTarget?>(null) }
    var previewing by remember { mutableStateOf<CollectionPreview?>(null) }
    val openMenu: (Track) -> Unit = { menuTrack = it }
    val open: (DetailRoute) -> Unit = { detailStack = detailStack + it }
    val popBack: () -> Unit = { detailStack = detailStack.dropLast(1) }
    val closePlayer = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    LaunchedEffect(tabRequests) { tabRequests.collect { closePlayer.tryEmit(Unit); detailStack = emptyList(); tab = it } }
    LaunchedEffect(detailRequests) { detailRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(it) } }
    LaunchedEffect(importRequests) { importRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(DetailRoute.Import) } }
    val pickPlaylistFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { importActions.importFile(it.toString()) } }
    var relinking by remember { mutableStateOf<LocalFolder?>(null) }
    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val folder = relinking
        relinking = null
        if (uri != null) folder?.let { localActions.relinkFolder(it, uri.toString()) } ?: localActions.addFolder(uri.toString())
    }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(BACKUP_TYPE)) { uri -> uri?.let { backupActions.backUp(it.toString()) } }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { backupActions.restore(it.toString()) } }
    val pickExportFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let { onExportDownloads(it.toString()) } }
    val activity = LocalActivity.current
    val askMusicAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted && activity != null && !activity.shouldShowRequestPermissionRationale(musicPermission)) activity.openAppSettings()
        localActions.rescan()
    }
    BackHandler(enabled = detailStack.isNotEmpty() || tab == Tab.SETTINGS) {
        when { detailStack.isNotEmpty() -> popBack(); equaliserOpen -> equaliserOpen = false; else -> tab = Tab.HOME }
    }
    CompositionLocalProvider(LocalCollectionPreview provides { previewing = it }) {
        SitaraTheme(settings, nowPlaying = player.track?.artwork) {
            val haze = rememberHazeState()
            val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            val fontScale = LocalDensity.current.fontScale
            val miniHeight = SitaraSpacing.MiniPlayerHeight * fontScale.coerceAtLeast(1f)
            val minimumDockHeight = SitaraSpacing.NavigationHeight + if (player.track != null) miniHeight + 8.dp else 0.dp
            var measuredDockHeight by remember(player.track != null, fontScale) { mutableStateOf(0.dp) }
            val dockHeight = maxOf(minimumDockHeight, measuredDockHeight)
            val effectivePlayer = remember(player, settings) {
                val track = player.track
                if (track != null && player.signalPath == null) {
                    val bypass = player.pureBypass || settings.pureBypass
                    player.copy(pureBypass = bypass, signalPath = AudioSignalPathBuilder.build(player.stream, settings.copy(pureBypass = bypass, equaliser = player.equaliser), isLocal = track.isLocal))
                } else {
                    player
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                val wide = maxWidth >= WIDE_LAYOUT_BREAKPOINT
                val dockClearance = (if (wide) (if (player.track != null) miniHeight else 0.dp) else dockHeight) + navBottom + SitaraSpacing.DockBottom
                val contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = dockClearance + SitaraSpacing.Section + if (wide) 12.dp else 16.dp)
                val ambientAccent = MaterialTheme.colorScheme.primary
                val ambientModifier = if (settings.pureBlack) {
                    Modifier
                } else {
                    Modifier.drawWithCache {
                        val wash = Brush.radialGradient(listOf(ambientAccent.copy(0.14f), ambientAccent.copy(0.04f), Color.Transparent), Offset(size.width * 0.5f, 0f), size.maxDimension * 0.65f)
                        onDrawBehind { drawRect(wash) }
                    }
                }
                Box(Modifier.fillMaxSize().then(ambientModifier).hazeSource(haze).nestedScroll(foldOnScroll).padding(start = if (wide) RAIL_START_INSET else 0.dp), contentAlignment = Alignment.TopCenter) {
                    Box(if (wide) Modifier.widthIn(max = WIDE_CONTENT_MAX_WIDTH).fillMaxSize() else Modifier.fillMaxSize()) {
                        val route = detailStack.lastOrNull()
                        val openAlbum: (Album) -> Unit = { open(DetailRoute.Album(it.id)) }
                        val openArtist: (Artist) -> Unit = { open(DetailRoute.Artist(it.id)) }
                        val openPlaylist: (String) -> Unit = { open(DetailRoute.Playlist(it)) }
                        val openUserPlaylist: (Long) -> Unit = { open(DetailRoute.UserPlaylist(it)) }
                        val onShelfLink: (ShelfLink) -> Unit = { open(when (it) { is ShelfLink.ToPlaylist -> DetailRoute.Playlist(it.id); is ShelfLink.ToArtist -> DetailRoute.Artist(it.id) }) }
                        browseState.SaveableStateProvider(route?.let { "${detailStack.size}-${it.encode()}" } ?: "tab-${tab.name}") {
                            when (route) {
                                is DetailRoute.Mood -> MoodScreen(route.title, remember(details, route) { details.moodPage(route) }.collectAsState().value, popBack, { details.retry(route) }, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, onShelfLink, contentPadding)
                                DetailRoute.Stats -> {
                                    var range by rememberSaveable { mutableStateOf(StatsRange.WEEK) }
                                    StatsScreen(remember(details, range) { details.stats(range) }.collectAsState().value, range, settings.pauseListeningHistory, { range = it }, popBack, onPlay, { open(DetailRoute.Artist(it)) }, contentPadding, effectivePlayer.equaliser)
                                }
                                DetailRoute.Import -> ImportScreen(imports, importActions, { pickPlaylistFile.launch(PLAYLIST_FILE_TYPES) }, { importActions.close(); detailStack = detailStack.dropLast(1) + DetailRoute.UserPlaylist(it) }, popBack, contentPadding)
                                DetailRoute.Scrobbling -> {
                                    val inBrowser by rememberUpdatedState(scrobbling.services.any { it.signIn == SignInStep.InBrowser })
                                    LifecycleResumeEffect(Unit) { if (inBrowser) scrobblingActions.finishLastFmSignIn(); onPauseOrDispose {} }
                                    ScrobblingScreen(scrobbling, scrobblingActions, popBack, contentPadding = contentPadding)
                                }
                                DetailRoute.Backup -> BackupScreen(backup, { createBackup.launch("sitara-backup-${LocalDate.now()}.json") }, { openBackup.launch(arrayOf(BACKUP_TYPE, "text/plain", "application/octet-stream")) }, popBack, contentPadding)
                                DetailRoute.OnThisPhone -> {
                                    LifecycleResumeEffect(Unit) { localActions.rescan(); onPauseOrDispose {} }
                                    LocalScreen(local, settings.libraryLayout, settings.librarySort, (library as? LibraryState.Ready)?.library?.counts.orEmpty(), popBack, onPlay, onShuffle, openMenu, { k, g -> open(DetailRoute.LocalGroup(k, g.key)) }, { askMusicAccess.launch(musicPermission) }, { pickFolder.launch(null) }, { relinking = it; pickFolder.launch(Uri.parse(it.uri)) }, localActions, libraryActions, contentPadding)
                                }
                                is DetailRoute.LocalGroup -> LocalGroupScreen(remember(local.songs, route) { local.songs.groups(route.kind, LibrarySort.RECENTLY_ADDED).firstOrNull { it.key == route.key } }, popBack, onPlay, onShuffle, openMenu, contentPadding)
                                null -> when (tab) {
                                    Tab.HOME -> HomeScreen(greetingText, home, homeActions, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, { openUserPlaylist(it.id) }, onShelfLink, contentPadding = contentPadding)
                                    Tab.SEARCH -> SearchScreen(query, onQueryChange, searchFilter, onSearchFilterChange, search, onRetrySearch, searchLanding, searchActions, onPlay, openAlbum, openArtist, { openPlaylist(it.id) }, { open(DetailRoute.Mood(it.params, it.title)) }, openMenu, contentPadding = contentPadding, onThisPhone = remember(query, local.songs) { matchLocalSongs(local.songs, query) })
                                    Tab.LIBRARY -> LibraryScreen(library, downloads, settings.libraryLayout, settings.librarySort, onPlay, { open(DetailRoute.LikedSongs) }, { open(DetailRoute.Stats) }, { open(DetailRoute.Import) }, { open(DetailRoute.OnThisPhone) }, { openUserPlaylist(it.id) }, openAlbum, openArtist, { libraryActions.createPlaylist(it, emptyList()) }, openMenu, { tab = Tab.SEARCH }, libraryActions, contentPadding = contentPadding, localSongs = local.songs.size, export = export, onExportDownloads = { pickExportFolder.launch(null) })
                                    Tab.SETTINGS -> if (equaliserOpen) {
                                        EqualiserScreen(player.equaliser, player.systemEqualiser, actions::setEqualiser, actions::openSystemEqualiser, { equaliserOpen = false }, contentPadding)
                                    } else {
                                        SettingsScreen(settings, onSettingsChange, downloads, onRemoveAllDownloads, { tab = Tab.HOME }, likedIds = savedIds.tracks, equaliserSummary = equaliserSummary(player.equaliser, player.systemEqualiser), onOpenEqualiser = { equaliserOpen = true }, onOpenStats = { open(DetailRoute.Stats) }, onClearHistory = onClearHistory, onImportPlaylist = { open(DetailRoute.Import) }, onOpenBackup = { open(DetailRoute.Backup) }, scrobblingSummary = scrobbling.summary, onOpenScrobbling = { open(DetailRoute.Scrobbling) }, contentPadding = contentPadding, export = export, onExportDownloads = { pickExportFolder.launch(null) }, connectStatus = connectStatus)
                                    }
                                }
                                else -> DetailScreen(remember(details, route) { details.state(route) }.collectAsState().value, settings, savedIds, libraryActions, popBack, { details.retry(route) }, onPlay, onShuffle, { open(DetailRoute.Artist(it)) }, { open(DetailRoute.Album(it)) }, openMenu, contentPadding, { shareTarget = it })
                            }
                        }
                    }
                }
                ScrollEdge(haze, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(contentPadding.calculateTopPadding() + 16.dp))
                if (wide) ScrollEdge(haze, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(navBottom + 20.dp), top = false)
                PlayerSheet(
                    effectivePlayer, actions, navBottom + SitaraSpacing.DockBottom, initiallyExpanded = playerExpanded, expandRequests = playerRequests,
                    collapseRequests = closePlayer, initialPage = playerPage, haze = haze, folded = if (wide) false else dockFolded, wide = wide,
                    navigation = { accent, folded ->
                        val onSelectTab: (Tab) -> Unit = { detailStack = emptyList(); equaliserOpen = false; dockFolded = false; tab = it }
                        if (wide) FloatingNavRail(tab, accent, onSelectTab) else FloatingNav(tab, accent, folded, onSelectTab) { dockFolded = false }
                    },
                    onDockHeightChanged = { if (!wide) measuredDockHeight = maxOf(measuredDockHeight, it) },
                    onArtist = { open(DetailRoute.Artist(it)) }, onAddToPlaylist = { playlistTrack = it }, onSaveQueue = { queueToSave = it },
                )
                menuTrack?.let { track ->
                    SitaraSheet({ menuTrack = null }) { close ->
                        val liked = track.id in savedIds.tracks
                        SongActions(
                            track, liked, savedIds.downloads[track.id],
                            { close { libraryActions.setLiked(track, !liked) } }, { close { actions.playNext(track) } }, { close { actions.addToQueue(track) } },
                            { close { playlistTrack = track } }, { close { libraryActions.download(listOf(track)) } }, { close { libraryActions.removeDownload(track.id) } },
                            { close { shareTarget = track.shareTarget() } }, { close { infoTrack = track } },
                        )
                    }
                }
                infoTrack?.let { track ->
                    SitaraSheet({ infoTrack = null }) { _ ->
                        val count = playCounts.firstOrNull { it.trackId == track.id }
                        val size = if (track.isLocal) null else downloads.firstOrNull { it.track.id == track.id && it.state == DownloadState.DOWNLOADED }?.bytes
                        TrackInfoSheet(trackFacts(track, songSourceLabel(track.isLocal), formats[track.id], size, count?.plays?.takeIf { it > 0 }?.let { playsLabel(it) }, count?.lastPlayedAt?.takeIf { it > 0 }?.let { lastPlayedLabel(it) }))
                    }
                }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = if (wide) RAIL_START_INSET else 0.dp, bottom = dockClearance))
                previewing?.let { preview ->
                    val route = preview.route()
                    val state by remember(details, route) { details.state(route) }.collectAsState()
                    SitaraSheet({ previewing = null }) { close ->
                        CollectionPreviewSheet(
                            preview, state, { tracks, i -> close { onPlay(tracks, i) } }, { tracks -> close { onShuffle(tracks) } },
                            { close { open(route) } }, { details.retry(route) }, preview.shareTarget()?.let { t -> { close { shareTarget = t } } },
                            saved = when (val ready = state) {
                                is DetailState.AlbumReady -> ready.album.id in savedIds.albums
                                is DetailState.ArtistReady -> ready.page.artist.id in savedIds.artists
                                else -> false
                            },
                            onSave = when (val ready = state) {
                                is DetailState.AlbumReady -> ({ libraryActions.setSaved(ready.album, ready.album.id !in savedIds.albums) })
                                is DetailState.ArtistReady -> ({ libraryActions.setSaved(ready.page.artist, ready.page.artist.id !in savedIds.artists) })
                                is DetailState.PlaylistReady -> ({ close { libraryActions.createPlaylist(ready.playlist.title, ready.playlist.tracks) } })
                                else -> null
                            },
                        )
                    }
                }
                shareTarget?.let { target ->
                    val context = LocalContext.current
                    val shareLinkTitle = stringResource(R.string.app_share_link)
                    SitaraSheet({ shareTarget = null }) { close ->
                        ShareSheetContent(
                            target, onSendLink = { close { shareText(context, "${target.title}: ${target.link}", shareLinkTitle) } },
                            onShareImage = { close { shellScope.launch { try { shareQrImage(context, target) } catch (e: Exception) { if (e is CancellationException) throw e; snackbar.showSnackbar(imageFailure) } } } },
                        )
                    }
                }
                queueToSave?.let { tracks -> PlaylistNameSheet(stringResource(R.string.app_save_queue_as_playlist), "", stringResource(R.string.app_save), { queueToSave = null; libraryActions.createPlaylist(it, tracks) }) { queueToSave = null } }
                playlistTrack?.let { track -> SitaraSheet({ playlistTrack = null }) { close -> AddToPlaylist(track, playlists, { close { libraryActions.addToPlaylist(it, track) } }, { close { libraryActions.createPlaylist(it, listOf(track)) } }) } }
            }
        }
    }
}

private val DetailStackSaver = listSaver<List<DetailRoute>, String>({ it.map(DetailRoute::encode) }, { it.mapNotNull(::decodeDetailRoute) })

@Composable
private fun FloatingNav(selected: Tab, accent: Color, folded: Boolean, onSelect: (Tab) -> Unit, onUnfold: () -> Unit) {
    val content = MaterialTheme.colorScheme.onSurface
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val reduced = LocalReducedMotion.current
    val lensFill = if (dark) accent.copy(0.16f).compositeOver(Color.White.copy(0.10f)) else accent.copy(0.14f).compositeOver(Color.Black.copy(0.05f))
    val lensRim = Brush.verticalGradient(0f to Color.White.copy(if (dark) 0.34f else 0.78f), 0.5f to Color.White.copy(if (dark) 0.08f else 0.24f), 1f to Color.White.copy(if (dark) 0.18f else 0.42f))
    if (folded) {
        val unfoldLabel = stringResource(R.string.app_tab_show_all, stringResource(selected.label))
        Box(
            Modifier.padding(start = 8.dp).size(SitaraSpacing.TouchTarget).tactilePressScale(0.94f).clip(CircleShape).background(lensFill).border(0.75.dp, lensRim, CircleShape)
                .clickable(role = Role.Button, onClick = onUnfold).semantics { contentDescription = unfoldLabel },
            contentAlignment = Alignment.Center,
        ) { Icon(selected.icon, null, tint = accent, modifier = Modifier.size(22.dp)) }
        return
    }
    val tabs = Tab.entries
    val lensFraction by animateFloatAsState(tabs.indexOf(selected).coerceAtLeast(0).toFloat(), SitaraMotion.orReduced(reduced, spring(0.78f, 420f)), label = "floating nav glass lens")
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(Modifier.fillMaxWidth().height(SitaraSpacing.NavigationHeight).padding(horizontal = 6.dp, vertical = 5.dp)) {
        val slotWidth = maxWidth / tabs.size
        Box(
            Modifier.align(Alignment.CenterStart).width(slotWidth).fillMaxHeight()
                .graphicsLayer { translationX = (slotWidth.toPx() * lensFraction).let { if (rtl) -it else it } }
                .clip(CircleShape).background(lensFill).border(0.75.dp, lensRim, CircleShape),
        )
        Row(Modifier.fillMaxSize()) {
            tabs.forEach { tab ->
                val active = tab == selected
                Column(Modifier.weight(1f).fillMaxHeight().tactilePressScale(0.96f).clip(CircleShape).selectable(active, role = Role.Tab) { onSelect(tab) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Icon(tab.icon, null, tint = if (active) accent else content.copy(0.62f), modifier = Modifier.size(21.dp))
                    Text(stringResource(tab.label), color = if (active) content else content.copy(0.62f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun FloatingNavRail(selected: Tab, accent: Color, onSelect: (Tab) -> Unit) {
    val content = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tab.entries.forEach { tab ->
            val active = tab == selected
            Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).selectable(active, role = Role.Tab) { onSelect(tab) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.width(56.dp).height(32.dp).clip(CircleShape).background(if (active) accent.copy(0.16f) else Color.Transparent), contentAlignment = Alignment.Center) {
                    Icon(tab.icon, null, tint = if (active) accent else content.copy(0.65f), modifier = Modifier.size(22.dp))
                }
                Text(stringResource(tab.label), color = if (active) content else content.copy(0.65f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun greeting() = stringResource(
    when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11 -> R.string.app_greeting_morning
        in 12..17 -> R.string.app_greeting_afternoon
        else -> R.string.app_greeting_evening
    },
)

internal fun matchLocalSongs(songs: List<LocalSong>, query: String): List<Track> =
    FuzzySearch.rank(query, songs) { listOf(it.track.title, it.track.artist, it.track.album) }.map { it.item.track }

private fun Activity.openAppSettings() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
