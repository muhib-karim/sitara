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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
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
import app.sitara.music.core.data.local.musicPermission
import app.sitara.music.core.designsystem.LocalCollectionPreview
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.ScrollEdge
import app.sitara.music.core.designsystem.ShareSheetContent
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
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlayerArtStyle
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
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.LocalScreen
import app.sitara.music.feature.library.PlaylistNameSheet
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SongActions
import app.sitara.music.feature.library.StatsScreen
import app.sitara.music.feature.library.TrackInfoSheet
import app.sitara.music.feature.library.groups
import app.sitara.music.feature.library.lastPlayedLabel
import app.sitara.music.feature.library.playsLabel
import app.sitara.music.feature.library.songSourceLabel
import app.sitara.music.feature.library.trackFacts
import app.sitara.music.feature.player.AudioPipelineSheet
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
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch

private val PLAYLIST_FILE_TYPES = arrayOf("audio/x-mpegurl", "audio/mpegurl", "application/x-mpegurl", "application/vnd.apple.mpegurl", "text/csv", "text/comma-separated-values", "text/plain", "application/octet-stream")
private val DetailStackSaver = listSaver<List<DetailRoute>, String>({ it.map(DetailRoute::encode) }, { it.mapNotNull(::decodeDetailRoute) })

@Composable fun SitaraShell(
    settings: SitaraSettings, home: HomeFeed, library: LibraryState, query: String, searchFilter: SearchFilter, search: SearchState,
    player: PlayerUiState, actions: PlayerActions, details: DetailPages, onQueryChange: (String) -> Unit, onSearchFilterChange: (SearchFilter) -> Unit,
    onRetrySearch: () -> Unit, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, onSettingsChange: (SitaraSettings) -> Unit,
    initialTab: Tab = Tab.HOME, initialDetail: DetailRoute? = null, initialSettingsOpen: Boolean = false, playerExpanded: Boolean = false,
    playerPage: Int = 0, greetingText: String = greeting(), tabRequests: Flow<Tab> = emptyFlow(), playerRequests: Flow<Unit> = emptyFlow(),
    detailRequests: Flow<DetailRoute> = emptyFlow(), savedIds: SavedIds = SavedIds(), playlists: List<PlaylistSummary> = emptyList(),
    libraryActions: LibraryActions = LibraryActions.None, homeActions: HomeActions = HomeActions.None, downloads: List<SongDownload> = emptyList(),
    playCounts: List<PlayCount> = emptyList(), formats: Map<String, StreamFormat> = emptyMap(), onRemoveAllDownloads: () -> Unit = {},
    onClearHistory: () -> Unit = {}, searchLanding: SearchLanding = SearchLanding(), searchActions: SearchActions = SearchActions.None,
    imports: ImportState = ImportState.Start(), importActions: ImportActions = ImportActions.None, importRequests: Flow<Unit> = emptyFlow(),
    scrobbling: ScrobblingState = ScrobblingState(), scrobblingActions: ScrobblingActions = ScrobblingActions.None,
    local: LocalLibraryState = LocalLibraryState(), localActions: LocalActions = LocalActions.None, backup: BackupStatus = BackupStatus.Idle,
    backupActions: BackupActions = BackupActions.None, export: DownloadExport = DownloadExport.Idle, onExportDownloads: (String) -> Unit = {},
    shareQrImage: suspend (Context, ShareTarget) -> Unit = ::shareQrCard, connectStatus: ConnectStatus = ConnectStatus.Off,
) {
    var tab by rememberSaveable { mutableStateOf(if (initialSettingsOpen) Tab.SETTINGS else initialTab) }; var detailStack by rememberSaveable(stateSaver = DetailStackSaver) { mutableStateOf(listOfNotNull(initialDetail)) }
    val browseState = rememberSaveableStateHolder(); var menuTrack by remember { mutableStateOf<Track?>(null) }; var infoTrack by remember { mutableStateOf<Track?>(null) }
    var playlistTrack by remember { mutableStateOf<Track?>(null) }; var queueToSave by remember { mutableStateOf<List<Track>?>(null) }; var equaliserOpen by rememberSaveable { mutableStateOf(false) }; var signalPathOpen by rememberSaveable { mutableStateOf(false) }; var dockFolded by rememberSaveable { mutableStateOf(false) }
    val foldOnScroll = remember { object : NestedScrollConnection { override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = Offset.Zero.also { if (consumed.y < -2f) {
        dockFolded = true
    } else if (consumed.y > 2f) {
        dockFolded = false
    } } } }
    val scope = rememberCoroutineScope(); val snackbar = remember { SnackbarHostState() }; val exportMsg = exportSummary(export); var wasExporting by remember { mutableStateOf(false) }
    LaunchedEffect(export) { if (export is DownloadExport.Working) wasExporting = true; if (wasExporting && (export is DownloadExport.Done || export is DownloadExport.Failed)) { wasExporting = false; exportMsg?.let { snackbar.showSnackbar(it) } } }
    val imageFailure = stringResource(R.string.app_share_image_failed); var shareTarget by remember { mutableStateOf<ShareTarget?>(null) }; var previewing by remember { mutableStateOf<CollectionPreview?>(null) }
    val openMenu: (Track) -> Unit = { menuTrack = it }; val open: (DetailRoute) -> Unit = { detailStack = detailStack + it }; val popBack: () -> Unit = { detailStack = detailStack.dropLast(1) }; val closePlayer = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
    LaunchedEffect(tabRequests) { tabRequests.collect { closePlayer.tryEmit(Unit); detailStack = emptyList(); tab = it } }
    LaunchedEffect(detailRequests) { detailRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(it) } }
    LaunchedEffect(importRequests) { importRequests.collect { closePlayer.tryEmit(Unit); tab = Tab.LIBRARY; detailStack = listOf(DetailRoute.Import) } }
    val pickPlaylistFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { importActions.importFile(it.toString()) } }
    var relinking by remember { mutableStateOf<LocalFolder?>(null) }; val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { u -> val f = relinking; relinking = null; if (u != null) f?.let { localActions.relinkFolder(it, u.toString()) } ?: localActions.addFolder(u.toString()) }
    val createBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { backupActions.backUp(it.toString()) } }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { backupActions.restore(it.toString()) } }
    val pickExportFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { it?.let { onExportDownloads(it.toString()) } }
    val activity = LocalActivity.current; val askMusicAccess = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted && activity != null && !activity.shouldShowRequestPermissionRationale(musicPermission)) activity.openAppSettings(); localActions.rescan() }
    BackHandler(enabled = detailStack.isNotEmpty() || tab == Tab.SETTINGS) { when { detailStack.isNotEmpty() -> popBack(); equaliserOpen -> equaliserOpen = false; else -> tab = Tab.HOME } }
    CompositionLocalProvider(LocalCollectionPreview provides { previewing = it }) {
        SitaraTheme(settings, nowPlaying = player.track?.artwork) {
            val haze = rememberHazeState(); val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(); val fontScale = LocalDensity.current.fontScale
            val miniHeight = SitaraSpacing.MiniPlayerHeight * fontScale.coerceAtLeast(1f); val minDock = SitaraSpacing.NavigationHeight + if (player.track != null) miniHeight + 8.dp else 0.dp
            var measuredDock by remember(player.track != null, fontScale) { mutableStateOf(0.dp) }; val dockHeight = maxOf(minDock, measuredDock)
            val effectivePlayer = remember(player, settings) {
                val t = player.track
                val base = if (player.playerArtStyle == PlayerArtStyle.FULL_BLEED && settings.playerArtStyle != PlayerArtStyle.FULL_BLEED) player.copy(playerArtStyle = settings.playerArtStyle) else player
                val withEq = if (base.autoEqProfile == null && settings.autoEqProfile != null) base.copy(autoEqProfile = settings.autoEqProfile) else base
                if (t != null && withEq.signalPath == null) {
                    val b = withEq.pureBypass || settings.pureBypass
                    withEq.copy(pureBypass = b, signalPath = AudioSignalPathBuilder.build(withEq.stream, settings.copy(pureBypass = b, equaliser = withEq.equaliser), isLocal = t.isLocal))
                } else {
                    withEq
                }
            }
            BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                val wide = maxWidth >= 600.dp; val dockClearance = (if (wide) (if (player.track != null) miniHeight else 0.dp) else dockHeight) + navBottom + SitaraSpacing.DockBottom
                val contentPadding = PaddingValues(top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(), bottom = dockClearance + SitaraSpacing.Section + if (wide) 14.dp else 26.dp)
                val ambientAccent = MaterialTheme.colorScheme.primary
                val ambientModifier = if (settings.artworkColorsAcrossApp && !settings.pureBlack) Modifier.drawWithCache { val w = Brush.radialGradient(listOf(ambientAccent.copy(0.05f), Color.Transparent), Offset(size.width * 0.5f, 0f), size.maxDimension * 0.55f); onDrawBehind { drawRect(w) } } else Modifier
                Box(Modifier.fillMaxSize().then(ambientModifier).hazeSource(haze).nestedScroll(foldOnScroll).padding(start = if (wide) 112.dp else 0.dp), contentAlignment = Alignment.TopCenter) {
                    Box(if (wide) Modifier.widthIn(max = 960.dp).fillMaxSize() else Modifier.fillMaxSize()) {
                        val route = detailStack.lastOrNull(); val openAlbum: (Album) -> Unit = { open(DetailRoute.Album(it.id)) }; val openArtist: (Artist) -> Unit = { open(DetailRoute.Artist(it.id)) }
                        val openPlaylist: (String) -> Unit = { open(DetailRoute.Playlist(it)) }; val openUserPlaylist: (Long) -> Unit = { open(DetailRoute.UserPlaylist(it)) }
                        val onShelfLink: (ShelfLink) -> Unit = { open(when (it) { is ShelfLink.ToPlaylist -> DetailRoute.Playlist(it.id); is ShelfLink.ToArtist -> DetailRoute.Artist(it.id) }) }
                        browseState.SaveableStateProvider(route?.let { "${detailStack.size}-${it.encode()}" } ?: "tab-${tab.name}") {
                            when (route) {
                                is DetailRoute.Mood -> MoodScreen(route.title, remember(details, route) { details.moodPage(route) }.collectAsState().value, popBack, { details.retry(route) }, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, onShelfLink, contentPadding)
                                DetailRoute.Stats -> { var r by rememberSaveable { mutableStateOf(StatsRange.WEEK) }; StatsScreen(remember(details, r) { details.stats(r) }.collectAsState().value, r, settings.pauseListeningHistory, { r = it }, popBack, onPlay, { open(DetailRoute.Artist(it)) }, contentPadding, effectivePlayer.equaliser) }
                                DetailRoute.Import -> ImportScreen(imports, importActions, { pickPlaylistFile.launch(PLAYLIST_FILE_TYPES) }, { importActions.close(); detailStack = detailStack.dropLast(1) + DetailRoute.UserPlaylist(it) }, popBack, contentPadding)
                                DetailRoute.Scrobbling -> { val inBr by rememberUpdatedState(scrobbling.services.any { it.signIn == SignInStep.InBrowser }); LifecycleResumeEffect(Unit) { if (inBr) scrobblingActions.finishLastFmSignIn(); onPauseOrDispose {} }; ScrobblingScreen(scrobbling, scrobblingActions, popBack, contentPadding = contentPadding) }
                                DetailRoute.Backup -> BackupScreen(backup, { createBackup.launch("sitara-backup-${LocalDate.now()}.json") }, { openBackup.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }, popBack, contentPadding)
                                DetailRoute.OnThisPhone -> { LifecycleResumeEffect(Unit) { localActions.rescan(); onPauseOrDispose {} }; LocalScreen(local, settings.libraryLayout, settings.librarySort, (library as? LibraryState.Ready)?.library?.counts.orEmpty(), popBack, onPlay, onShuffle, openMenu, { k, g -> open(DetailRoute.LocalGroup(k, g.key)) }, { askMusicAccess.launch(musicPermission) }, { pickFolder.launch(null) }, { relinking = it; pickFolder.launch(Uri.parse(it.uri)) }, localActions, libraryActions, contentPadding) }
                                is DetailRoute.LocalGroup -> LocalGroupScreen(remember(local.songs, route) { local.songs.groups(route.kind, LibrarySort.RECENTLY_ADDED).firstOrNull { it.key == route.key } }, popBack, onPlay, onShuffle, openMenu, contentPadding)
                                null -> when (tab) {
                                    Tab.HOME -> HomeScreen(greetingText, home, homeActions, onPlay, openMenu, openAlbum, { openPlaylist(it.id) }, openArtist, { openUserPlaylist(it.id) }, onShelfLink, contentPadding = contentPadding, onOpenSignalPath = effectivePlayer.signalPath?.let { { signalPathOpen = true } }, signalBadge = effectivePlayer.signalPath?.compactBadge, onOpenConnect = { equaliserOpen = false; tab = Tab.SETTINGS }, connectRunning = connectStatus is ConnectStatus.Running)
                                    Tab.SEARCH -> SearchScreen(query, onQueryChange, searchFilter, onSearchFilterChange, search, onRetrySearch, searchLanding, searchActions, onPlay, openAlbum, openArtist, { openPlaylist(it.id) }, { open(DetailRoute.Mood(it.params, it.title)) }, openMenu, contentPadding = contentPadding, onThisPhone = remember(query, local.songs) { matchLocalSongs(local.songs, query) })
                                    Tab.LIBRARY -> LibraryScreen(library, downloads, settings.libraryLayout, settings.librarySort, onPlay, { open(DetailRoute.LikedSongs) }, { open(DetailRoute.Stats) }, { open(DetailRoute.Import) }, { open(DetailRoute.OnThisPhone) }, { openUserPlaylist(it.id) }, openAlbum, openArtist, { libraryActions.createPlaylist(it, emptyList()) }, openMenu, { tab = Tab.SEARCH }, libraryActions, contentPadding = contentPadding, localSongs = local.songs.size, export = export, onExportDownloads = { pickExportFolder.launch(null) })
                                    Tab.SETTINGS -> if (equaliserOpen) EqualiserScreen(player.equaliser, player.systemEqualiser, actions::setEqualiser, actions::openSystemEqualiser, { equaliserOpen = false }, contentPadding, autoEqProfile = effectivePlayer.autoEqProfile, onAutoEqChange = actions::setAutoEqProfile) else SettingsScreen(settings, onSettingsChange, downloads, onRemoveAllDownloads, { tab = Tab.HOME }, likedIds = savedIds.tracks, equaliserSummary = equaliserSummary(player.equaliser, player.systemEqualiser), onOpenEqualiser = { equaliserOpen = true }, onOpenStats = { open(DetailRoute.Stats) }, onClearHistory = onClearHistory, onImportPlaylist = { open(DetailRoute.Import) }, onOpenBackup = { open(DetailRoute.Backup) }, scrobblingSummary = scrobbling.summary, onOpenScrobbling = { open(DetailRoute.Scrobbling) }, contentPadding = contentPadding, export = export, onExportDownloads = { pickExportFolder.launch(null) }, connectStatus = connectStatus, showBack = false)
                                }
                                else -> DetailScreen(remember(details, route) { details.state(route) }.collectAsState().value, settings, savedIds, libraryActions, popBack, { details.retry(route) }, onPlay, onShuffle, { open(DetailRoute.Artist(it)) }, { open(DetailRoute.Album(it)) }, openMenu, contentPadding, { shareTarget = it })
                            }
                        }
                    }
                }
                ScrollEdge(haze, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(contentPadding.calculateTopPadding() + 16.dp))
                ScrollEdge(haze, Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(dockClearance + 24.dp), top = false)
                PlayerSheet(effectivePlayer, actions, navBottom + SitaraSpacing.DockBottom, initiallyExpanded = playerExpanded, expandRequests = playerRequests, collapseRequests = closePlayer, initialPage = playerPage, haze = haze, folded = if (wide) false else dockFolded, wide = wide, navigation = { _, folded -> val onTab: (Tab) -> Unit = { detailStack = emptyList(); equaliserOpen = false; dockFolded = false; tab = it }; if (wide) FloatingNavRail(tab, onTab) else FloatingNav(tab, folded, onTab) { dockFolded = false } }, onDockHeightChanged = { if (!wide) measuredDock = maxOf(measuredDock, it) }, onArtist = { open(DetailRoute.Artist(it)) }, onAddToPlaylist = { playlistTrack = it }, onSaveQueue = { queueToSave = it })
                menuTrack?.let { t -> SitaraSheet({ menuTrack = null }) { close -> val liked = t.id in savedIds.tracks; SongActions(t, liked, savedIds.downloads[t.id], { close { libraryActions.setLiked(t, !liked) } }, { close { actions.playNext(t) } }, { close { actions.addToQueue(t) } }, { close { playlistTrack = t } }, { close { libraryActions.download(listOf(t)) } }, { close { libraryActions.removeDownload(t.id) } }, { close { shareTarget = t.shareTarget() } }, { close { infoTrack = t } }) } }
                infoTrack?.let { t -> SitaraSheet({ infoTrack = null }) { _ -> val c = playCounts.firstOrNull { it.trackId == t.id }; val sz = if (t.isLocal) null else downloads.firstOrNull { it.track.id == t.id && it.state == DownloadState.DOWNLOADED }?.bytes; TrackInfoSheet(trackFacts(t, songSourceLabel(t.isLocal), formats[t.id], sz, c?.plays?.takeIf { it > 0 }?.let { playsLabel(it) }, c?.lastPlayedAt?.takeIf { it > 0 }?.let { lastPlayedLabel(it) })) } }
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(start = if (wide) 112.dp else 0.dp, bottom = dockClearance))
                previewing?.let { pv -> val r = pv.route(); val st by remember(details, r) { details.state(r) }.collectAsState(); SitaraSheet({ previewing = null }) { close -> CollectionPreviewSheet(pv, st, { tr, i -> close { onPlay(tr, i) } }, { tr -> close { onShuffle(tr) } }, { close { open(r) } }, { details.retry(r) }, pv.shareTarget()?.let { t -> { close { shareTarget = t } } }, saved = when (val x = st) { is DetailState.AlbumReady -> x.album.id in savedIds.albums; is DetailState.ArtistReady -> x.page.artist.id in savedIds.artists; else -> false }, onSave = when (val x = st) { is DetailState.AlbumReady -> ({ libraryActions.setSaved(x.album, x.album.id !in savedIds.albums) }); is DetailState.ArtistReady -> ({ libraryActions.setSaved(x.page.artist, x.page.artist.id !in savedIds.artists) }); is DetailState.PlaylistReady -> ({ close { libraryActions.createPlaylist(x.playlist.title, x.playlist.tracks) } }); else -> null }) } }
                shareTarget?.let { t -> val ctx = LocalContext.current; val lt = stringResource(R.string.app_share_link); SitaraSheet({ shareTarget = null }) { close -> ShareSheetContent(t, { close { shareText(ctx, "${t.title}: ${t.link}", lt) } }, { close { scope.launch { try { shareQrImage(ctx, t) } catch (e: Exception) { if (e is CancellationException) throw e; snackbar.showSnackbar(imageFailure) } } } }) } }
                if (signalPathOpen) effectivePlayer.signalPath?.let { AudioPipelineSheet(it, actions::togglePureBypass, { signalPathOpen = false; detailStack = emptyList(); tab = Tab.SETTINGS; equaliserOpen = true }) { signalPathOpen = false } }
                queueToSave?.let { tr -> PlaylistNameSheet(stringResource(R.string.app_save_queue_as_playlist), "", stringResource(R.string.app_save), { queueToSave = null; libraryActions.createPlaylist(it, tr) }) { queueToSave = null } }
                playlistTrack?.let { t -> SitaraSheet({ playlistTrack = null }) { close -> AddToPlaylist(t, playlists, { close { libraryActions.addToPlaylist(it, t) } }, { close { libraryActions.createPlaylist(it, listOf(t)) } }) } }
            }
        }
    }
}

@Composable private fun FloatingNav(selected: Tab, folded: Boolean, onSelect: (Tab) -> Unit, onUnfold: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary; val content = MaterialTheme.colorScheme.onSurface; val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f; val red = LocalReducedMotion.current
    val pillFill = if (dark) {
        Brush.linearGradient(0f to accent.copy(0.24f), 1f to Color(0xFF1D202A).copy(0.88f))
    } else {
        Brush.verticalGradient(0f to Color(0xFFFDFDFF), 1f to Color(0xF2F5F5F9))
    }
    val rim = if (dark) {
        Brush.linearGradient(0f to Color.White.copy(0.42f), 0.5f to accent.copy(0.32f), 1f to Color.White.copy(0.14f))
    } else {
        Brush.linearGradient(0f to Color.White, 0.55f to accent.copy(0.24f), 1f to Color.Black.copy(0.10f))
    }
    val pillShadow = if (!dark) Modifier.shadow(4.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.10f)) else Modifier
    if (folded) {
        val label = stringResource(R.string.app_tab_show_all, stringResource(selected.label))
        Box(Modifier.padding(start = 8.dp).size(SitaraSpacing.TouchTarget).tactilePressScale(0.94f).then(pillShadow).clip(CircleShape).background(pillFill).border(0.75.dp, rim, CircleShape).clickable(role = Role.Button, onClick = onUnfold).semantics { contentDescription = label }, Alignment.Center) { Icon(selected.icon, null, tint = accent, modifier = Modifier.size(22.dp)) }; return
    }
    val tabs = Tab.entries; val frac by animateFloatAsState(tabs.indexOf(selected).coerceAtLeast(0).toFloat(), SitaraMotion.orReduced(red, spring(0.78f, 420f)), label = "navLens"); val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    BoxWithConstraints(Modifier.fillMaxWidth().height(SitaraSpacing.NavigationHeight).padding(horizontal = 5.dp, vertical = 3.dp)) {
        val sw = maxWidth / tabs.size
        Box(Modifier.align(Alignment.CenterStart).width(sw).fillMaxHeight().graphicsLayer { translationX = (sw.toPx() * frac).let { if (rtl) -it else it } }.then(pillShadow).clip(CircleShape).background(pillFill).border(0.75.dp, rim, CircleShape))
        Row(Modifier.fillMaxSize()) { tabs.forEach { t -> val a = t == selected; Column(Modifier.weight(1f).fillMaxHeight().tactilePressScale(0.96f).clip(CircleShape).selectable(a, role = Role.Tab) { onSelect(t) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Icon(t.icon, null, tint = if (a) accent else content.copy(0.64f), modifier = Modifier.size(20.dp)); Text(stringResource(t.label), color = if (a) accent else content.copy(0.64f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) } } }
    }
}

@Composable private fun FloatingNavRail(selected: Tab, onSelect: (Tab) -> Unit) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Tab.entries.forEach { t -> val a = t == selected; Column(Modifier.fillMaxWidth().heightIn(min = 60.dp).clip(RoundedCornerShape(20.dp)).selectable(a, role = Role.Tab) { onSelect(t) }.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) { Box(Modifier.width(56.dp).height(32.dp).clip(CircleShape).background(if (a) (if (dark) c.primary.copy(0.20f) else Color(0xF5FFFFFF)) else Color.Transparent).border(if (a && !dark) 0.6.dp else 0.dp, if (a && !dark) Color.Black.copy(0.08f) else Color.Transparent, CircleShape), Alignment.Center) { Icon(t.icon, null, tint = if (a) c.primary else c.onSurface.copy(0.65f), modifier = Modifier.size(22.dp)) }; Text(stringResource(t.label), color = if (a) c.primary else c.onSurface.copy(0.65f), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
    }
}

@Composable private fun greeting() = stringResource(when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) { in 5..11 -> R.string.app_greeting_morning; in 12..17 -> R.string.app_greeting_afternoon; else -> R.string.app_greeting_evening })
private fun Activity.openAppSettings() = startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
