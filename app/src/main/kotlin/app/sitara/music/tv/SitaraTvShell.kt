package app.sitara.music.tv

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import app.sitara.music.DetailPages
import app.sitara.music.DetailRoute
import app.sitara.music.R
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkPalette
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.QrCodeImage
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TabularMonoStyle
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.SavedCollection
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.MoodsState
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.source.lyrics.LyricsCursor
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import kotlin.math.abs

private val TvCanvasColor = Color(0xFF08090C)
private val TvRailSurface = Color(0xE00A0B0F)
private val TvFocusRing = Color(0xFFF5F5F7)
private val TvCardWidth = 176.dp
private val TvRailWidth = 196.dp
private val DefaultTvArtwork = Artwork(listOf(0xFF1A1E2E.toInt(), 0xFF0A0B10.toInt()))

enum class TvDestination(
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    HOME(R.string.tv_nav_home, SitaraIcons.Home),
    SEARCH(R.string.tv_nav_search, SitaraIcons.Search),
    LIBRARY(R.string.tv_nav_library, SitaraIcons.Library),
    NOW_PLAYING(R.string.tv_nav_now_playing, SitaraIcons.Cinema),
    CONNECT(R.string.tv_nav_connect, SitaraIcons.Phone),
}

enum class TvKeyAction {
    TOGGLE_PLAY_PAUSE,
    PLAY,
    PAUSE,
    NEXT,
    PREVIOUS,
    BACK,
}

fun nextTvDestination(current: TvDestination, step: Int = 1): TvDestination {
    val entries = TvDestination.entries
    val target = Math.floorMod(current.ordinal + step, entries.size)
    return entries[target]
}

fun tvKeyActionFor(key: Key): TvKeyAction? = when (key) {
    Key.MediaPlayPause -> TvKeyAction.TOGGLE_PLAY_PAUSE
    Key.MediaPlay -> TvKeyAction.PLAY
    Key.MediaPause -> TvKeyAction.PAUSE
    Key.MediaNext -> TvKeyAction.NEXT
    Key.MediaPrevious -> TvKeyAction.PREVIOUS
    Key.Back, Key.Escape -> TvKeyAction.BACK
    else -> null
}

internal fun dispatchTvKeyAction(
    action: TvKeyAction,
    isPlaying: Boolean,
    actions: PlayerActions,
    onBack: () -> Boolean,
): Boolean = when (action) {
    TvKeyAction.TOGGLE_PLAY_PAUSE -> { actions.togglePlay(); true }
    TvKeyAction.PLAY -> { if (!isPlaying) actions.togglePlay(); true }
    TvKeyAction.PAUSE -> { if (isPlaying) actions.togglePlay(); true }
    TvKeyAction.NEXT -> { actions.next(); true }
    TvKeyAction.PREVIOUS -> { actions.previous(); true }
    TvKeyAction.BACK -> onBack()
}

internal enum class HeroEyebrow { FEATURED, NOW_PLAYING }

internal data class TvHeroModel(
    val eyebrow: HeroEyebrow,
    val title: String,
    val subtitle: String,
    val artwork: Artwork,
    val tracks: List<Track>,
    val detailRoute: DetailRoute? = null,
    val isActiveTrack: Boolean = false,
)

internal sealed interface TvShelfItem {
    val id: String
    val title: String
    val subtitle: String
    val artwork: Artwork
    val round: Boolean get() = false

    data class Song(val track: Track, val queue: List<Track>, val index: Int) : TvShelfItem {
        override val id: String get() = "song-${track.id}"
        override val title: String get() = track.title
        override val subtitle: String get() = track.artist
        override val artwork: Artwork get() = track.artwork
    }

    data class AlbumCard(val album: Album) : TvShelfItem {
        override val id: String get() = "album-${album.id}"
        override val title: String get() = album.title
        override val subtitle: String get() = album.byline
        override val artwork: Artwork get() = album.artwork
    }

    data class PlaylistCard(val playlist: Playlist) : TvShelfItem {
        override val id: String get() = "playlist-${playlist.id}"
        override val title: String get() = playlist.title
        override val subtitle: String get() = playlist.curator
        override val artwork: Artwork get() = playlist.artwork
    }

    data class ArtistCard(val artist: Artist) : TvShelfItem {
        override val id: String get() = "artist-${artist.id}"
        override val title: String get() = artist.name
        override val subtitle: String get() = ""
        override val artwork: Artwork get() = artist.artwork
        override val round: Boolean get() = true
    }

    data class OwnPlaylist(val summary: PlaylistSummary) : TvShelfItem {
        override val id: String get() = "own-${summary.id}"
        override val title: String get() = summary.name
        override val subtitle: String get() = ""
        override val artwork: Artwork get() = summary.artwork ?: EmptyCollectionArtwork
    }
}

internal data class TvShelf(
    val key: String,
    @param:StringRes val titleRes: Int? = null,
    val titleText: String? = null,
    val items: List<TvShelfItem>,
)

internal fun resolveAmbientArtwork(focusedArtwork: Artwork?, playingTrack: Track?, home: HomeFeed): Artwork =
    focusedArtwork ?: playingTrack?.artwork ?: spotlightArtwork(home) ?: DefaultTvArtwork

private fun spotlightArtwork(home: HomeFeed): Artwork? {
    val ready = home.online.feed as? FeedState.Ready
    val firstOnline = ready?.shelves?.asSequence()?.flatMap { it.items.asSequence() }?.firstOrNull()
    return when (firstOnline) {
        is HomeItem.AlbumCard -> firstOnline.album.artwork
        is HomeItem.PlaylistCard -> firstOnline.playlist.artwork
        is HomeItem.Song -> firstOnline.track.artwork
        is HomeItem.ArtistCard -> firstOnline.artist.artwork
        null -> home.recent.firstOrNull()?.artwork
            ?: when (val firstSaved = home.jumpBackIn.firstOrNull()) {
                is SavedCollection.SavedAlbum -> firstSaved.album.artwork
                is SavedCollection.OwnPlaylist -> firstSaved.playlist.artwork
                null -> home.fromLikes.firstOrNull()?.artwork
            }
    }
}

internal fun buildTvHomeShelves(home: HomeFeed): List<TvShelf> {
    val out = mutableListOf<TvShelf>()
    val ready = home.online.feed as? FeedState.Ready
    val onlineShelves = ready?.shelves.orEmpty()
    val prioritized = onlineShelves.sortedBy { shelf ->
        when {
            shelf.title.equals("New releases", ignoreCase = true) -> 0
            shelf.title.equals("Mixed for you", ignoreCase = true) -> 1
            shelf.title.equals("Quick picks", ignoreCase = true) -> 2
            else -> 3
        }
    }
    prioritized.forEachIndexed { idx, shelf ->
        val mapped = shelf.toTvItems()
        if (mapped.isNotEmpty()) out += TvShelf("online-$idx-${shelf.title}", titleText = shelf.title, items = mapped)
    }
    if (home.recent.isNotEmpty()) {
        out += TvShelf("recent", titleRes = R.string.tv_home_listen_again, items = home.recent.mapIndexed { i, t -> TvShelfItem.Song(t, home.recent, i) })
    }
    if (home.jumpBackIn.isNotEmpty()) {
        out += TvShelf(
            "jump",
            titleRes = R.string.tv_home_jump_back_in,
            items = home.jumpBackIn.map { c ->
                when (c) {
                    is SavedCollection.SavedAlbum -> TvShelfItem.AlbumCard(c.album)
                    is SavedCollection.OwnPlaylist -> TvShelfItem.OwnPlaylist(c.playlist)
                }
            },
        )
    }
    if (home.fromLikes.isNotEmpty()) {
        out += TvShelf("likes", titleRes = R.string.tv_home_your_likes, items = home.fromLikes.mapIndexed { i, t -> TvShelfItem.Song(t, home.fromLikes, i) })
    }
    return out
}

private fun HomeShelf.toTvItems(): List<TvShelfItem> {
    val songQueue = items.filterIsInstance<HomeItem.Song>().map { it.track }
    return items.map { item ->
        when (item) {
            is HomeItem.Song -> TvShelfItem.Song(item.track, songQueue, songQueue.indexOf(item.track).coerceAtLeast(0))
            is HomeItem.AlbumCard -> TvShelfItem.AlbumCard(item.album)
            is HomeItem.PlaylistCard -> TvShelfItem.PlaylistCard(item.playlist)
            is HomeItem.ArtistCard -> TvShelfItem.ArtistCard(item.artist)
        }
    }
}

internal fun resolveHeroModel(focusedItem: TvShelfItem?, player: PlayerUiState, home: HomeFeed, shelves: List<TvShelf>): TvHeroModel? {
    focusedItem?.let { item ->
        return when (item) {
            is TvShelfItem.Song -> TvHeroModel(HeroEyebrow.FEATURED, item.track.title, listOf(item.track.artist, item.track.album).filter { it.isNotBlank() }.joinToString(" · "), item.artwork, item.queue.drop(item.index).ifEmpty { listOf(item.track) })
            is TvShelfItem.AlbumCard -> TvHeroModel(HeroEyebrow.FEATURED, item.album.title, item.album.byline, item.artwork, item.album.tracks, DetailRoute.Album(item.album.id))
            is TvShelfItem.PlaylistCard -> TvHeroModel(HeroEyebrow.FEATURED, item.playlist.title, item.playlist.curator.ifBlank { item.playlist.description }, item.artwork, item.playlist.tracks, DetailRoute.Playlist(item.playlist.id))
            is TvShelfItem.ArtistCard -> TvHeroModel(HeroEyebrow.FEATURED, item.artist.name, "", item.artwork, emptyList(), DetailRoute.Artist(item.artist.id))
            is TvShelfItem.OwnPlaylist -> TvHeroModel(HeroEyebrow.FEATURED, item.summary.name, "", item.artwork, emptyList(), DetailRoute.UserPlaylist(item.summary.id))
        }
    }
    player.track?.let { t ->
        return TvHeroModel(HeroEyebrow.NOW_PLAYING, t.title, listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" · "), t.artwork, listOf(t) + player.upNext, isActiveTrack = true)
    }
    val lead = shelves.asSequence().flatMap { it.items.asSequence() }.firstOrNull { it is TvShelfItem.AlbumCard || it is TvShelfItem.PlaylistCard } ?: shelves.firstOrNull()?.items?.firstOrNull()
    return lead?.let { resolveHeroModel(it, PlayerUiState(), home, emptyList()) }
}

private enum class TvLibrarySection(@param:StringRes val labelRes: Int) {
    LIKED(R.string.tv_library_liked),
    RECENT(R.string.tv_library_recent),
    PLAYLISTS(R.string.tv_library_playlists),
    ALBUMS(R.string.tv_library_albums),
    ARTISTS(R.string.tv_library_artists),
}

@Composable
fun SitaraTvShell(
    settings: SitaraSettings,
    home: HomeFeed,
    library: LibraryState,
    query: String,
    searchFilter: SearchFilter,
    search: SearchState,
    player: PlayerUiState,
    actions: PlayerActions,
    details: DetailPages,
    onQueryChange: (String) -> Unit,
    onSearchFilterChange: (SearchFilter) -> Unit,
    onRetrySearch: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onShuffle: (List<Track>) -> Unit,
    onSettingsChange: (SitaraSettings) -> Unit,
    initialDestination: TvDestination = TvDestination.HOME,
    homeActions: HomeActions = HomeActions.None,
    savedIds: SavedIds = SavedIds(),
    searchLanding: SearchLanding = SearchLanding(),
    searchActions: SearchActions = SearchActions.None,
    connectStatus: ConnectStatus = ConnectStatus.Off,
) {
    var destination by rememberSaveable { mutableStateOf(initialDestination) }
    var detailRoute by remember { mutableStateOf<DetailRoute?>(null) }
    var focusedItem by remember { mutableStateOf<TvShelfItem?>(null) }
    var focusedArtwork by remember { mutableStateOf<Artwork?>(null) }

    val handleBack: () -> Boolean = {
        when {
            detailRoute != null -> { detailRoute = null; true }
            destination != TvDestination.HOME -> { destination = TvDestination.HOME; true }
            else -> false
        }
    }
    BackHandler(enabled = detailRoute != null || destination != TvDestination.HOME) { handleBack() }

    val ambientArtwork = remember(focusedArtwork, player.track, home) {
        resolveAmbientArtwork(focusedArtwork, player.track, home)
    }

    SitaraTheme(settings.copy(darkMode = DarkMode.DARK), nowPlaying = ambientArtwork, dark = true) {
        val look = rememberCoverLook(ambientArtwork)
        val theme = rememberArtworkTheme(ambientArtwork, dark = true, look = look)
        val cinemaMode = destination == TvDestination.NOW_PLAYING && detailRoute == null

        Box(
            Modifier
                .fillMaxSize()
                .background(TvCanvasColor)
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyUp) return@onPreviewKeyEvent false
                    val action = tvKeyActionFor(ev.key) ?: return@onPreviewKeyEvent false
                    dispatchTvKeyAction(action, player.isPlaying, actions, handleBack)
                },
        ) {
            ArtworkBackdrop(
                artwork = ambientArtwork,
                modifier = Modifier.fillMaxSize(),
                look = look,
                theme = theme,
                ambientCanvas = settings.ambientCanvas && cinemaMode,
                isPlaying = player.isPlaying,
                showOrbitalRing = false,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(TvCanvasColor.copy(alpha = if (cinemaMode) 0.38f else 0.72f)),
            )

            Row(Modifier.fillMaxSize()) {
                TvNavigationRail(
                    selected = destination,
                    player = player,
                    connectRunning = connectStatus is ConnectStatus.Running,
                    onSelect = { dest ->
                        detailRoute = null
                        if (dest != TvDestination.HOME) focusedItem = null
                        destination = dest
                    },
                )
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    val activeDetail = detailRoute
                    if (activeDetail != null) {
                        TvDetailView(
                            route = activeDetail,
                            details = details,
                            onBack = { detailRoute = null },
                            onPlay = onPlay,
                            onShuffle = onShuffle,
                        )
                    } else {
                        when (destination) {
                            TvDestination.HOME -> TvHomeScreen(
                                home = home,
                                player = player,
                                homeActions = homeActions,
                                focusedItem = focusedItem,
                                onFocusItem = { item ->
                                    focusedItem = item
                                    focusedArtwork = item.artwork
                                },
                                onOpenItem = { item ->
                                    when (item) {
                                        is TvShelfItem.Song -> {
                                            onPlay(item.queue, item.index)
                                            destination = TvDestination.NOW_PLAYING
                                        }
                                        is TvShelfItem.AlbumCard -> detailRoute = DetailRoute.Album(item.album.id)
                                        is TvShelfItem.PlaylistCard -> detailRoute = DetailRoute.Playlist(item.playlist.id)
                                        is TvShelfItem.ArtistCard -> detailRoute = DetailRoute.Artist(item.artist.id)
                                        is TvShelfItem.OwnPlaylist -> detailRoute = DetailRoute.UserPlaylist(item.summary.id)
                                    }
                                },
                                onPlayHero = { hero ->
                                    when {
                                        hero.isActiveTrack -> {
                                            if (!player.isPlaying) actions.togglePlay()
                                            destination = TvDestination.NOW_PLAYING
                                        }
                                        hero.tracks.isNotEmpty() -> {
                                            onPlay(hero.tracks, 0)
                                            destination = TvDestination.NOW_PLAYING
                                        }
                                        hero.detailRoute != null -> detailRoute = hero.detailRoute
                                    }
                                },
                                onShuffleHero = { hero ->
                                    if (hero.tracks.isNotEmpty()) {
                                        onShuffle(hero.tracks)
                                        destination = TvDestination.NOW_PLAYING
                                    } else {
                                        destination = TvDestination.NOW_PLAYING
                                    }
                                },
                                onOpenCinema = { destination = TvDestination.NOW_PLAYING },
                            )
                            TvDestination.SEARCH -> TvSearchScreen(
                                query = query,
                                filter = searchFilter,
                                state = search,
                                landing = searchLanding,
                                onQueryChange = onQueryChange,
                                onFilterChange = onSearchFilterChange,
                                onRetry = onRetrySearch,
                                searchActions = searchActions,
                                onFocusArtwork = { focusedArtwork = it },
                                onPlay = { tracks, index ->
                                    onPlay(tracks, index)
                                    destination = TvDestination.NOW_PLAYING
                                },
                                onOpenDetail = { detailRoute = it },
                            )
                            TvDestination.LIBRARY -> TvLibraryScreen(
                                state = library,
                                onFocusArtwork = { focusedArtwork = it },
                                onPlay = { tracks, index ->
                                    onPlay(tracks, index)
                                    destination = TvDestination.NOW_PLAYING
                                },
                                onOpenDetail = { detailRoute = it },
                            )
                            TvDestination.NOW_PLAYING -> TvNowPlayingCinemaStage(
                                state = player,
                                actions = actions,
                                onChooseMusic = { destination = TvDestination.HOME },
                            )
                            TvDestination.CONNECT -> TvConnectScreen(
                                enabled = settings.lanConnectEnabled,
                                status = connectStatus,
                                onToggle = { onSettingsChange(settings.copy(lanConnectEnabled = !settings.lanConnectEnabled)) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvNavigationRail(
    selected: TvDestination,
    player: PlayerUiState,
    connectRunning: Boolean,
    onSelect: (TvDestination) -> Unit,
) {
    Row(Modifier.fillMaxHeight().testTag("tv-navigation-rail")) {
        Column(
            Modifier
                .width(TvRailWidth)
                .fillMaxHeight()
                .background(TvRailSurface)
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    tint = TvFocusRing,
                    modifier = Modifier.size(34.dp),
                )
                Column {
                    Text(
                        text = stringResource(R.string.app_name),
                        color = TvFocusRing,
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp),
                        maxLines = 1,
                    )
                    Text(
                        text = stringResource(R.string.tv_edition_badge),
                        color = TvFocusRing.copy(0.54f),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 1.6.sp),
                        maxLines = 1,
                    )
                }
            }

            Spacer(Modifier.height(10.dp))

            TvDestination.entries.forEach { dest ->
                TvNavItem(
                    destination = dest,
                    isSelected = dest == selected,
                    liveIndicator = (dest == TvDestination.NOW_PLAYING && player.isPlaying) || (dest == TvDestination.CONNECT && connectRunning),
                    onClick = { onSelect(dest) },
                )
            }

            Spacer(Modifier.weight(1f))

            if (selected != TvDestination.NOW_PLAYING) {
                TvRailNowPlayingBadge(
                    track = player.track,
                    isPlaying = player.isPlaying,
                    onClick = { onSelect(TvDestination.NOW_PLAYING) },
                )
            }
        }
        Box(Modifier.width(0.75.dp).fillMaxHeight().background(Color.White.copy(0.08f)))
    }
}

@Composable
private fun TvNavItem(
    destination: TvDestination,
    isSelected: Boolean,
    liveIndicator: Boolean,
    onClick: () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.03f else 1f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 360f)),
        label = "tvNavScale",
    )
    val bgColor by animateColorAsState(
        targetValue = when {
            focused -> TvFocusRing
            isSelected -> Color(0xFF222226)
            else -> Color.Transparent
        },
        animationSpec = SitaraMotion.orReduced(reduced, SitaraMotion.fade(150)),
        label = "tvNavBg",
    )
    val fgColor = if (focused) SitaraColors.Obsidian else Color.White.copy(if (isSelected) 0.96f else 0.70f)
    val ringColor = when {
        focused -> TvFocusRing
        isSelected -> Color.White.copy(0.14f)
        else -> Color.White.copy(0f)
    }
    val shape = RoundedCornerShape(12.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .height(44.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(bgColor)
            .border(when { focused -> 2.dp; isSelected -> 0.75.dp; else -> 0.dp }, ringColor, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Tab, onClick = onClick)
            .semantics { selected = isSelected }
            .testTag("tv-nav-${destination.name.lowercase()}")
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(destination.icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(18.dp))
        Text(
            text = stringResource(destination.labelRes),
            color = fgColor,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (isSelected || focused) FontWeight.Bold else FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (liveIndicator) {
            Box(
                Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(if (focused) SitaraColors.SaffronInk else SitaraColors.DspGold),
            )
        }
    }
}

@Composable
private fun TvRailNowPlayingBadge(
    track: Track?,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.04f else 1f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 360f)),
        label = "tvBadgeScale",
    )
    val shape = RoundedCornerShape(14.dp)

    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Color.White.copy(if (focused) 0.14f else 0.06f))
            .border(if (focused) 2.dp else 0.75.dp, if (focused) TvFocusRing else Color.White.copy(0.10f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("tv-rail-now-playing")
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (track != null) {
            ArtworkImage(track.artwork, Modifier.size(36.dp), cornerRadius = 8.dp)
        } else {
            Box(
                Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(SitaraIcons.Cinema, contentDescription = null, tint = TvFocusRing.copy(0.7f), modifier = Modifier.size(18.dp))
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = track?.title ?: stringResource(R.string.tv_rail_now_playing_idle),
                color = TvFocusRing,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track?.artist ?: stringResource(R.string.tv_rail_choose_track),
                color = if (isPlaying) SitaraColors.DspGold else TvFocusRing.copy(0.56f),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun TvHomeScreen(
    home: HomeFeed,
    player: PlayerUiState,
    homeActions: HomeActions,
    focusedItem: TvShelfItem?,
    onFocusItem: (TvShelfItem) -> Unit,
    onOpenItem: (TvShelfItem) -> Unit,
    onPlayHero: (TvHeroModel) -> Unit,
    onShuffleHero: (TvHeroModel) -> Unit,
    onOpenCinema: () -> Unit,
) {
    val shelves = remember(home) { buildTvHomeShelves(home) }
    val hero = remember(focusedItem, player.track, player.upNext, home, shelves) {
        resolveHeroModel(focusedItem, player, home, shelves)
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("tv-home-list"),
        contentPadding = PaddingValues(top = 24.dp, bottom = 52.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        if (hero != null) {
            item(key = "hero-stage") {
                TvHeroStage(
                    hero = hero,
                    isPlaying = player.isPlaying,
                    heroFocused = focusedItem == null,
                    onPlay = { onPlayHero(hero) },
                    onSecondary = {
                        if (hero.isActiveTrack) onOpenCinema() else onShuffleHero(hero)
                    },
                    modifier = Modifier.padding(horizontal = 36.dp),
                )
            }
        }

        if (home.online.feed == FeedState.Loading && shelves.isEmpty()) {
            item(key = "loading") {
                Text(
                    text = stringResource(R.string.tv_home_loading),
                    color = SitaraColors.StageSecondary,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 32.dp),
                )
            }
        } else if (home.online.feed == FeedState.Failed && shelves.isEmpty()) {
            item(key = "offline") {
                Column(
                    Modifier.padding(horizontal = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.tv_home_offline),
                        color = TvFocusRing,
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TvPillButton(
                        label = stringResource(R.string.tv_retry),
                        onClick = homeActions::retryHome,
                        primary = true,
                    )
                }
            }
        }

        items(shelves, key = { it.key }) { shelf ->
            TvCarouselSection(
                shelf = shelf,
                onFocusItem = onFocusItem,
                onOpenItem = onOpenItem,
            )
        }
    }
}

@Composable
private fun TvHeroStage(
    hero: TvHeroModel,
    isPlaying: Boolean,
    heroFocused: Boolean,
    onPlay: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val reduced = LocalReducedMotion.current
    val request = remember(hero.artwork, reduced) {
        ImageRequest.Builder(context).data(hero.artwork).crossfade(!reduced).build()
    }
    val gradientColors = remember(hero.artwork) {
        hero.artwork.colors.map(::Color).let { if (it.size >= 2) it else it + SitaraColors.Obsidian }
    }
    val shape = RoundedCornerShape(20.dp)

    Box(
        modifier
            .fillMaxWidth()
            .height(210.dp)
            .clip(shape)
            .background(Brush.linearGradient(gradientColors))
            .border(0.8.dp, Color.White.copy(0.14f), shape)
            .testTag("tv-hero-stage"),
    ) {
        if (hero.artwork.imageUrl != null) {
            AsyncImage(
                model = request,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to Color(0xF508090C),
                        0.45f to Color(0xCC08090C),
                        0.76f to Color(0x5508090C),
                        1f to Color(0x2808090C),
                    ),
                )
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.65f to Color(0x4408090C),
                        1f to Color(0xBF08090C),
                    ),
                ),
        )

        Column(
            Modifier
                .align(Alignment.CenterStart)
                .widthIn(max = 460.dp)
                .padding(horizontal = 28.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = stringResource(
                    if (hero.eyebrow == HeroEyebrow.NOW_PLAYING) R.string.tv_hero_now_playing else R.string.tv_hero_featured,
                ).uppercase(),
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                text = hero.title,
                color = TvFocusRing,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontFamily = InterDisplay,
                    fontSize = 26.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                ),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (hero.subtitle.isNotBlank()) {
                Text(
                    text = hero.subtitle,
                    color = Color.White.copy(0.76f),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(4.dp))
            val heroPlayFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { heroPlayFocus.requestFocus() } }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                TvPillButton(
                    label = stringResource(
                        when {
                            hero.isActiveTrack && !isPlaying -> R.string.tv_hero_resume
                            else -> R.string.tv_hero_play
                        },
                    ),
                    icon = SitaraIcons.Play,
                    onClick = onPlay,
                    primary = true,
                    defaultFocused = heroFocused,
                    modifier = Modifier.focusRequester(heroPlayFocus),
                    testTag = "tv-hero-play",
                )
                TvPillButton(
                    label = stringResource(if (hero.isActiveTrack) R.string.tv_hero_open_cinema else R.string.tv_hero_shuffle),
                    icon = if (hero.isActiveTrack) SitaraIcons.Cinema else SitaraIcons.Shuffle,
                    onClick = onSecondary,
                    primary = false,
                )
            }
        }
    }
}

@Composable
private fun TvCarouselSection(
    shelf: TvShelf,
    onFocusItem: (TvShelfItem) -> Unit,
    onOpenItem: (TvShelfItem) -> Unit,
) {
    val headingText = shelf.titleRes?.let { stringResource(it) } ?: shelf.titleText.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = headingText,
            color = TvFocusRing,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
            modifier = Modifier.padding(horizontal = 36.dp).semantics { heading() },
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(18.dp),
            contentPadding = PaddingValues(start = 36.dp, end = 44.dp, top = 8.dp, bottom = 12.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            items(shelf.items, key = { it.id }) { item ->
                val subtitle = when (item) {
                    is TvShelfItem.ArtistCard -> stringResource(R.string.tv_artist_subtitle)
                    is TvShelfItem.OwnPlaylist -> pluralStringResource(R.plurals.tv_songs_count, item.summary.songCount, item.summary.songCount)
                    is TvShelfItem.PlaylistCard -> item.subtitle.ifBlank { stringResource(R.string.tv_playlist_subtitle) }
                    else -> item.subtitle
                }
                TvCard(
                    title = item.title,
                    subtitle = subtitle,
                    artwork = item.artwork,
                    round = item.round,
                    onFocused = { onFocusItem(item) },
                    onClick = { onOpenItem(item) },
                )
            }
        }
    }
}

@Composable
fun TvCard(
    title: String,
    subtitle: String,
    artwork: Artwork,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = TvCardWidth,
    round: Boolean = false,
    testTag: String? = null,
    onFocused: (() -> Unit)? = null,
) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.07f else 1.0f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 340f)),
        label = "tvCardScale",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val cornerRadius = if (round) size / 2 else 14.dp
    val shape = RoundedCornerShape(cornerRadius)

    Column(
        modifier
            .width(size)
            .zIndex(if (focused) 1f else 0f)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { state ->
                focused = state.isFocused
                if (state.isFocused) onFocused?.invoke()
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .size(size)
                .then(if (focused) Modifier.shadow(16.dp, shape, ambientColor = Color.Black, spotColor = Color.Black) else Modifier)
                .clip(shape)
                .border(
                    width = if (focused) 2.dp else 0.75.dp,
                    color = if (focused) TvFocusRing else Color.White.copy(0.10f),
                    shape = shape,
                ),
        ) {
            ArtworkImage(
                artwork = artwork,
                modifier = Modifier.fillMaxSize(),
                cornerRadius = cornerRadius,
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                color = if (focused) TvFocusRing else Color.White.copy(0.90f),
                style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    color = if (focused) Color.White.copy(0.76f) else SitaraColors.StageSecondary.copy(0.72f),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun TvPillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    primary: Boolean = true,
    defaultFocused: Boolean = false,
    testTag: String? = null,
) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val showFocus = focused || defaultFocused
    val scale by animateFloatAsState(
        targetValue = if (showFocus) 1.06f else 1.0f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 360f)),
        label = "tvPillScale",
    )
    val bg = when {
        primary -> TvFocusRing
        showFocus -> Color.White.copy(0.18f)
        else -> Color(0xAA141720)
    }
    val fg = if (primary) SitaraColors.Obsidian else TvFocusRing
    val ringColor = when {
        showFocus && primary -> SitaraColors.DspGold
        showFocus -> TvFocusRing
        primary -> Color.Transparent
        else -> Color.White.copy(0.18f)
    }

    Row(
        modifier
            .height(40.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bg)
            .border(if (showFocus) 2.5.dp else 0.75.dp, ringColor, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            color = fg,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun TvIconControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    primary: Boolean = false,
    active: Boolean = false,
    badge: String? = null,
    buttonSize: Dp = 42.dp,
    iconSize: Dp = 19.dp,
    modifier: Modifier = Modifier,
) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.10f else 1.0f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 360f)),
        label = "tvIconScale",
    )
    val bg = when {
        primary -> TvFocusRing
        focused -> Color.White.copy(0.20f)
        active -> MaterialTheme.colorScheme.primary.copy(0.22f)
        else -> Color.White.copy(0.08f)
    }
    val tint = when {
        primary -> SitaraColors.Obsidian
        active -> MaterialTheme.colorScheme.primary
        else -> TvFocusRing
    }
    val border = when {
        focused && primary -> SitaraColors.DspGold
        focused -> TvFocusRing
        active -> MaterialTheme.colorScheme.primary.copy(0.55f)
        else -> Color.White.copy(0.14f)
    }

    Box(
        modifier
            .size(buttonSize)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(bg)
            .border(if (focused) 2.dp else 0.75.dp, border, CircleShape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(iconSize))
        if (badge != null) {
            Text(
                text = badge,
                color = tint,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 8.sp, fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.align(Alignment.BottomEnd).padding(4.dp),
            )
        }
    }
}

@Composable
private fun TvNowPlayingCinemaStage(
    state: PlayerUiState,
    actions: PlayerActions,
    onChooseMusic: () -> Unit,
) {
    val track = state.track
    if (track == null) {
        Column(
            Modifier.fillMaxSize().padding(32.dp).testTag("tv-cinema-empty"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                tint = TvFocusRing.copy(0.72f),
                modifier = Modifier.size(64.dp),
            )
            Spacer(Modifier.height(14.dp))
            Text(
                text = stringResource(R.string.tv_cinema_nothing_playing),
                color = TvFocusRing,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.tv_cinema_choose_prompt),
                color = SitaraColors.StageSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(18.dp))
            TvPillButton(label = stringResource(R.string.tv_nav_home), onClick = onChooseMusic)
        }
        return
    }

    val reduced = LocalReducedMotion.current
    val look = rememberCoverLook(track.artwork)
    val theme = rememberArtworkTheme(track.artwork, dark = true, look = look)
    val accent = Color(theme.accent)
    val telemetry = state.signalPath?.let { path ->
        stringResource(R.string.tv_signal_format, path.sampleRateHz / 1000, path.bitDepthLabel.uppercase())
    } ?: stringResource(R.string.tv_signal_default)

    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp, vertical = 20.dp)
            .testTag("tv-cinema-stage"),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(0.47f).fillMaxHeight(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BoxWithConstraints(Modifier.weight(1f, fill = false), contentAlignment = Alignment.Center) {
                val artSize = minOf(340.dp, maxWidth, maxHeight)
                val shape = RoundedCornerShape(20.dp)
                Box(
                    Modifier
                        .size(artSize)
                        .shadow(24.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
                        .then(if (!reduced) Modifier.artworkChromaticGlow(accent, 20.dp, 0.44f) else Modifier)
                        .clip(shape)
                        .border(0.8.dp, Color.White.copy(0.18f), shape),
                ) {
                    ArtworkImage(track.artwork, Modifier.fillMaxSize(), cornerRadius = 20.dp)
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                Modifier.fillMaxWidth().widthIn(max = 360.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = track.title,
                        color = TvFocusRing,
                        style = MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = track.artist,
                            color = SitaraColors.StageSecondary,
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Box(
                            Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(0.10f))
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        ) {
                            Text(
                                text = telemetry,
                                color = if (state.pureBypass) SitaraColors.PureEmerald else MaterialTheme.colorScheme.primary,
                                style = TabularMonoStyle.copy(fontSize = 10.sp),
                                maxLines = 1,
                            )
                        }
                    }
                }
                TvIconControlButton(
                    icon = if (state.liked) SitaraIcons.HeartFilled else SitaraIcons.Heart,
                    description = stringResource(if (state.liked) R.string.tv_transport_unlike else R.string.tv_transport_like),
                    onClick = actions::toggleLike,
                    active = state.liked,
                    buttonSize = 38.dp,
                    iconSize = 17.dp,
                )
            }

            Spacer(Modifier.height(10.dp))

            TvProgressRow(
                positionMs = state.positionMs,
                durationMs = state.durationMs,
                modifier = Modifier.fillMaxWidth().widthIn(max = 360.dp),
            )

            Spacer(Modifier.height(10.dp))

            val cinemaPlayFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { cinemaPlayFocus.requestFocus() } }
            Row(
                Modifier.fillMaxWidth().widthIn(max = 360.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvIconControlButton(
                    icon = SitaraIcons.Shuffle,
                    description = stringResource(R.string.tv_transport_shuffle),
                    onClick = actions::toggleShuffle,
                    active = state.shuffled,
                    buttonSize = 38.dp,
                    iconSize = 16.dp,
                )
                TvIconControlButton(
                    icon = SitaraIcons.Previous,
                    description = stringResource(R.string.tv_transport_previous),
                    onClick = actions::previous,
                    buttonSize = 42.dp,
                    iconSize = 19.dp,
                )
                TvIconControlButton(
                    icon = if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play,
                    description = stringResource(if (state.isPlaying) R.string.tv_transport_pause else R.string.tv_transport_play),
                    onClick = actions::togglePlay,
                    primary = true,
                    buttonSize = 48.dp,
                    iconSize = 22.dp,
                    modifier = Modifier.focusRequester(cinemaPlayFocus),
                )
                TvIconControlButton(
                    icon = SitaraIcons.Next,
                    description = stringResource(R.string.tv_transport_next),
                    onClick = actions::next,
                    buttonSize = 42.dp,
                    iconSize = 19.dp,
                )
                TvIconControlButton(
                    icon = SitaraIcons.Repeat,
                    description = stringResource(if (state.repeatMode == RepeatMode.ONE) R.string.tv_transport_repeat_one else R.string.tv_transport_repeat),
                    onClick = actions::cycleRepeat,
                    active = state.repeatMode != RepeatMode.OFF,
                    badge = if (state.repeatMode == RepeatMode.ONE) "1" else null,
                    buttonSize = 38.dp,
                    iconSize = 16.dp,
                )
            }
        }

        Box(Modifier.weight(0.53f).fillMaxHeight()) {
            TvKaraokeLyricsColumn(
                lyricsState = state.lyrics,
                positionMs = state.positionMs,
                offsetMs = state.lyricsOffsetMs,
                accent = accent,
                onSeek = actions::seekTo,
                onRetry = actions::retryLyrics,
            )
        }
    }
}

@Composable
private fun TvProgressRow(positionMs: Long, durationMs: Long, modifier: Modifier = Modifier) {
    val fraction = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(CircleShape)
                .background(Color.White.copy(0.18f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(TvFocusRing),
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration(positionMs), color = Color.White.copy(0.68f), style = TabularMonoStyle.copy(fontSize = 11.sp))
            Text(formatDuration(durationMs), color = Color.White.copy(0.68f), style = TabularMonoStyle.copy(fontSize = 11.sp))
        }
    }
}

@Composable
private fun TvKaraokeLyricsColumn(
    lyricsState: LyricsState,
    positionMs: Long,
    offsetMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
) {
    when (lyricsState) {
        LyricsState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterStart) {
            Text(stringResource(R.string.tv_cinema_lyrics_loading), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.titleLarge)
        }
        LyricsState.NotFound, LyricsState.Failed -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.Start,
        ) {
            Text(stringResource(R.string.tv_cinema_lyrics_empty), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.titleLarge)
            if (lyricsState == LyricsState.Failed) {
                Spacer(Modifier.height(14.dp))
                TvPillButton(label = stringResource(R.string.tv_retry), onClick = onRetry, primary = false)
            }
        }
        is LyricsState.Found -> TvKaraokeLinesList(
            lyrics = lyricsState.lyrics,
            positionMs = positionMs,
            offsetMs = offsetMs,
            accent = accent,
            onSeek = onSeek,
        )
    }
}

@Composable
private fun TvKaraokeLinesList(
    lyrics: Lyrics,
    positionMs: Long,
    offsetMs: Long,
    accent: Color,
    onSeek: (Long) -> Unit,
) {
    val reduced = LocalReducedMotion.current
    val adjPos = LyricsCursor.offsetPosition(positionMs, offsetMs)
    val activeIdx = remember(lyrics, adjPos) { LyricsCursor.activeLineIndex(lyrics, adjPos) }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (activeIdx - 1).coerceAtLeast(0))

    LaunchedEffect(activeIdx, lyrics.lines.size, reduced) {
        if (activeIdx in lyrics.lines.indices) {
            val target = (activeIdx - 1).coerceAtLeast(0)
            if (reduced) listState.scrollToItem(target) else listState.animateScrollToItem(target)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.06f to Color.Black,
                        0.84f to Color.Black,
                        1f to Color.Transparent,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
            .testTag("tv-karaoke-lyrics"),
        contentPadding = PaddingValues(top = 16.dp, bottom = 120.dp, end = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        itemsIndexed(lyrics.lines, key = { i, line -> "$i-${line.startMs}" }) { idx, line ->
            val active = lyrics.synced && idx == activeIdx
            val bg = line.voice == LyricVoice.BACKGROUND
            val dist = if (lyrics.synced && activeIdx >= 0) abs(idx - activeIdx) else 1
            val alpha = when {
                !lyrics.synced -> 0.86f
                active -> 1f
                dist == 1 -> 0.56f
                else -> 0.44f
            }
            val glow = remember(accent) { lerp(accent, Color.White, 0.55f) }
            val fontSize = when {
                bg -> 22.sp
                active -> 36.sp
                else -> 26.sp
            }
            val lineHeight = when {
                bg -> 30.sp
                active -> 44.sp
                else -> 34.sp
            }

            var focused by remember { mutableStateOf(false) }
            val rowShape = RoundedCornerShape(12.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(rowShape)
                    .then(if (focused) Modifier.background(Color.White.copy(0.08f)).border(1.5.dp, TvFocusRing, rowShape) else Modifier)
                    .onFocusChanged { focused = it.isFocused }
                    .clickable(enabled = lyrics.synced) { onSeek(LyricsCursor.seekPosition(line.startMs, offsetMs)) }
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                val style = TextStyle(
                    fontFamily = InterDisplay,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = if (active) FontWeight.ExtraBold else FontWeight.Bold,
                    fontStyle = if (bg) FontStyle.Italic else FontStyle.Normal,
                    letterSpacing = if (active) (-0.7).sp else (-0.3).sp,
                    textDirection = TextDirection.Content,
                    shadow = null,
                )
                if (active && line.isWordSynced) {
                    Text(
                        text = buildTvKaraokeLine(line, adjPos),
                        style = style,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = if (bg && !line.text.startsWith("(")) "(${line.text})" else line.text,
                        style = style,
                        color = Color.White.copy(alpha = alpha),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        lyrics.source?.takeIf { it.isNotBlank() }?.let { src ->
            item(key = "credit") {
                Text(
                    text = stringResource(R.string.tv_cinema_lyrics_credit, src),
                    color = SitaraColors.StageSecondary.copy(0.68f),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                )
            }
        }
    }
}

private fun buildTvKaraokeLine(line: LyricsLine, adjPos: Long): AnnotatedString {
    val sweep = LyricsCursor.sweep(line, adjPos)
    val text = line.text
    val len = text.length
    val sungEnd = sweep.sungEnd.coerceIn(0, len)
    val activeStart = sweep.activeStart.coerceIn(sungEnd, len)
    val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val p = sweep.activeProgress.coerceIn(0f, 1f)
    val activeColor = Color.White.copy(alpha = 0.46f + 0.54f * p)
    return buildAnnotatedString {
        if (sungEnd > 0) withStyle(SpanStyle(color = Color.White)) { append(text.substring(0, sungEnd)) }
        if (activeEnd > activeStart) withStyle(SpanStyle(color = activeColor)) { append(text.substring(activeStart, activeEnd)) }
        if (activeEnd < len) withStyle(SpanStyle(color = Color.White.copy(0.42f))) { append(text.substring(activeEnd)) }
    }
}

@Composable
private fun TvSearchScreen(
    query: String,
    filter: SearchFilter,
    state: SearchState,
    landing: SearchLanding,
    onQueryChange: (String) -> Unit,
    onFilterChange: (SearchFilter) -> Unit,
    onRetry: () -> Unit,
    searchActions: SearchActions,
    onFocusArtwork: (Artwork) -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenDetail: (DetailRoute) -> Unit,
) {
    val focus = LocalFocusManager.current
    val kb = LocalSoftwareKeyboardController.current
    val submit = { q: String ->
        kb?.hide()
        focus.clearFocus()
        if (q.isNotBlank()) searchActions.saveSearch(q.trim())
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("tv-search"),
        contentPadding = PaddingValues(horizontal = 32.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        item(key = "header") {
            Text(
                text = stringResource(R.string.tv_search_title),
                color = TvFocusRing,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.semantics { heading() },
            )
        }
        item(key = "search-bar") {
            TvSearchInputBar(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = { submit(query) },
            )
        }

        if (query.isBlank()) {
            if (landing.recent.isNotEmpty()) {
                item(key = "recent-header") {
                    Text(
                        text = stringResource(R.string.tv_search_recent),
                        color = TvFocusRing,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                }
                item(key = "recent-row") {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(landing.recent.take(8), key = { it }) { item ->
                            TvPillButton(
                                label = item,
                                onClick = {
                                    onQueryChange(item)
                                    submit(item)
                                },
                                primary = false,
                            )
                        }
                    }
                }
            }

            val moodsState = landing.moods
            if (moodsState is MoodsState.Ready) {
                val moods = moodsState.sections.flatMap { it.moods }
                if (moods.isNotEmpty()) {
                    item(key = "moods-header") {
                        Text(
                            text = stringResource(R.string.tv_search_moods),
                            color = TvFocusRing,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    items(moods.chunked(4), key = { row -> row.first().params }) { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            row.forEach { mood ->
                                TvMoodTile(
                                    mood = mood,
                                    onClick = { onOpenDetail(DetailRoute.Mood(mood.params, mood.title)) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat((4 - row.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        } else {
            item(key = "filters") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(SearchFilter.entries, key = { it.name }) { f ->
                        TvPillButton(
                            label = f.displayName(),
                            onClick = { onFilterChange(f) },
                            primary = f == filter,
                        )
                    }
                }
            }
            when (state) {
                is SearchState.Loading, SearchState.Idle -> item(key = "searching") {
                    Text(stringResource(R.string.tv_search_searching), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
                }
                is SearchState.Failed -> item(key = "failed") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.tv_search_failed), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
                        TvPillButton(label = stringResource(R.string.tv_retry), onClick = onRetry)
                    }
                }
                is SearchState.Loaded -> {
                    val res = state.results
                    if (res.isEmpty) {
                        item(key = "empty") {
                            Text(stringResource(R.string.tv_search_empty, res.query), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
                        }
                    } else {
                        if (res.tracks.isNotEmpty()) {
                            item(key = "tracks-h") {
                                Text(stringResource(R.string.tv_search_results_songs), color = TvFocusRing, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            item(key = "tracks-row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    itemsIndexed(res.tracks, key = { _, t -> t.id }) { idx, track ->
                                        TvCard(
                                            title = track.title,
                                            subtitle = track.artist,
                                            artwork = track.artwork,
                                            onFocused = { onFocusArtwork(track.artwork) },
                                            onClick = {
                                                searchActions.saveSearch(query.trim())
                                                onPlay(res.tracks, idx)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                        if (res.albums.isNotEmpty()) {
                            item(key = "albums-h") {
                                Text(stringResource(R.string.tv_search_results_albums), color = TvFocusRing, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            item(key = "albums-row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    items(res.albums, key = { it.id }) { album ->
                                        TvCard(
                                            title = album.title,
                                            subtitle = album.byline,
                                            artwork = album.artwork,
                                            onFocused = { onFocusArtwork(album.artwork) },
                                            onClick = { onOpenDetail(DetailRoute.Album(album.id)) },
                                        )
                                    }
                                }
                            }
                        }
                        if (res.artists.isNotEmpty()) {
                            item(key = "artists-h") {
                                Text(stringResource(R.string.tv_search_results_artists), color = TvFocusRing, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            item(key = "artists-row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    items(res.artists, key = { it.id }) { artist ->
                                        TvCard(
                                            title = artist.name,
                                            subtitle = stringResource(R.string.tv_artist_subtitle),
                                            artwork = artist.artwork,
                                            round = true,
                                            onFocused = { onFocusArtwork(artist.artwork) },
                                            onClick = { onOpenDetail(DetailRoute.Artist(artist.id)) },
                                        )
                                    }
                                }
                            }
                        }
                        if (res.playlists.isNotEmpty()) {
                            item(key = "playlists-h") {
                                Text(stringResource(R.string.tv_search_results_playlists), color = TvFocusRing, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                            }
                            item(key = "playlists-row") {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    items(res.playlists, key = { it.id }) { playlist ->
                                        TvCard(
                                            title = playlist.title,
                                            subtitle = playlist.curator.ifBlank { stringResource(R.string.tv_playlist_subtitle) },
                                            artwork = playlist.artwork,
                                            onFocused = { onFocusArtwork(playlist.artwork) },
                                            onClick = { onOpenDetail(DetailRoute.Playlist(playlist.id)) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvSearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(Color.White.copy(if (focused) 0.14f else 0.08f))
            .border(if (focused) 2.dp else 0.75.dp, if (focused) TvFocusRing else Color.White.copy(0.16f), shape)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(SitaraIcons.Search, contentDescription = null, tint = TvFocusRing.copy(0.8f), modifier = Modifier.size(20.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TvFocusRing),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focused = it.isFocused }
                .onPreviewKeyEvent { ev ->
                    if (ev.type == KeyEventType.KeyUp && (ev.key == Key.Enter || ev.key == Key.NumPadEnter)) {
                        onSearch()
                        true
                    } else {
                        false
                    }
                },
            decorationBox = { inner ->
                Box {
                    if (query.isEmpty()) Text(stringResource(R.string.tv_search_hint), color = SitaraColors.StageSecondary.copy(0.7f), style = MaterialTheme.typography.bodyLarge)
                    inner()
                }
            },
        )
        if (query.isNotEmpty()) {
            TvPillButton(label = stringResource(R.string.tv_search_clear), onClick = { onQueryChange("") }, primary = false)
        }
    }
}

@Composable
private fun TvMoodTile(mood: Mood, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.05f else 1f,
        animationSpec = SitaraMotion.orReduced(reduced, spring(0.76f, 340f)),
        label = "tvMoodScale",
    )
    val base = Color(mood.colorArgb or 0xFF000000.toInt())
    val ink = Color(ArtworkPalette.inkOn(mood.colorArgb or 0xFF000000.toInt()))
    val shape = RoundedCornerShape(14.dp)

    Box(
        modifier
            .height(74.dp)
            .zIndex(if (focused) 1f else 0f)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Brush.verticalGradient(listOf(lerp(base, Color.White, 0.12f), base)))
            .border(if (focused) 2.dp else 0.75.dp, if (focused) TvFocusRing else Color.White.copy(0.18f), shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            text = mood.title,
            color = ink,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvLibraryScreen(
    state: LibraryState,
    onFocusArtwork: (Artwork) -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onOpenDetail: (DetailRoute) -> Unit,
) {
    var section by rememberSaveable { mutableStateOf(TvLibrarySection.LIKED) }

    Column(
        Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp).testTag("tv-library"),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(
            text = stringResource(R.string.tv_library_title),
            color = TvFocusRing,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
            modifier = Modifier.semantics { heading() },
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(TvLibrarySection.entries, key = { it.name }) { s ->
                TvPillButton(
                    label = stringResource(s.labelRes),
                    onClick = { section = s },
                    primary = s == section,
                )
            }
        }

        when (state) {
            LibraryState.Loading -> Text(stringResource(R.string.tv_library_loading), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
            LibraryState.Failed -> Text(stringResource(R.string.tv_library_failed), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
            is LibraryState.Ready -> {
                val lib = state.library
                val isEmpty = when (section) {
                    TvLibrarySection.LIKED -> lib.liked.isEmpty()
                    TvLibrarySection.RECENT -> lib.recent.isEmpty()
                    TvLibrarySection.PLAYLISTS -> lib.playlists.isEmpty()
                    TvLibrarySection.ALBUMS -> lib.albums.isEmpty()
                    TvLibrarySection.ARTISTS -> lib.artists.isEmpty()
                }
                if (isEmpty) {
                    Text(stringResource(R.string.tv_library_empty), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
                } else {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = TvCardWidth),
                        modifier = Modifier.fillMaxSize(),
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp),
                        contentPadding = PaddingValues(vertical = 4.dp),
                    ) {
                        when (section) {
                            TvLibrarySection.LIKED -> itemsIndexed(lib.liked, key = { _, t -> t.id }) { idx, track ->
                                TvCard(track.title, track.artist, track.artwork, { onPlay(lib.liked, idx) }, onFocused = { onFocusArtwork(track.artwork) })
                            }
                            TvLibrarySection.RECENT -> itemsIndexed(lib.recent, key = { _, t -> t.id }) { idx, track ->
                                TvCard(track.title, track.artist, track.artwork, { onPlay(lib.recent, idx) }, onFocused = { onFocusArtwork(track.artwork) })
                            }
                            TvLibrarySection.PLAYLISTS -> items(lib.playlists, key = { it.id }) { p ->
                                TvCard(
                                    p.name,
                                    pluralStringResource(R.plurals.tv_songs_count, p.songCount, p.songCount),
                                    p.artwork ?: EmptyCollectionArtwork,
                                    { onOpenDetail(DetailRoute.UserPlaylist(p.id)) },
                                    onFocused = { p.artwork?.let(onFocusArtwork) },
                                )
                            }
                            TvLibrarySection.ALBUMS -> items(lib.albums, key = { it.id }) { a ->
                                TvCard(a.title, a.byline, a.artwork, { onOpenDetail(DetailRoute.Album(a.id)) }, onFocused = { onFocusArtwork(a.artwork) })
                            }
                            TvLibrarySection.ARTISTS -> items(lib.artists, key = { it.id }) { a ->
                                TvCard(a.name, stringResource(R.string.tv_artist_subtitle), a.artwork, { onOpenDetail(DetailRoute.Artist(a.id)) }, round = true, onFocused = { onFocusArtwork(a.artwork) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvConnectScreen(
    enabled: Boolean,
    status: ConnectStatus,
    onToggle: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxSize()
            .padding(horizontal = 40.dp, vertical = 32.dp)
            .testTag("tv-connect"),
        horizontalArrangement = Arrangement.spacedBy(36.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = stringResource(R.string.tv_connect_title),
                color = TvFocusRing,
                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(R.string.tv_connect_subtitle),
                color = SitaraColors.StageSecondary,
                style = MaterialTheme.typography.bodyLarge,
            )

            val (statusText, statusColor) = when {
                !enabled || status is ConnectStatus.Off -> stringResource(R.string.tv_connect_status_off) to SitaraColors.StageSecondary
                status is ConnectStatus.Running -> stringResource(R.string.tv_connect_status_running) to SitaraColors.PureEmerald
                status is ConnectStatus.Failed -> stringResource(R.string.tv_connect_status_failed) to MaterialTheme.colorScheme.error
                else -> stringResource(R.string.tv_connect_status_starting) to MaterialTheme.colorScheme.primary
            }

            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(0.08f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(statusColor))
                Text(statusText, color = TvFocusRing, style = MaterialTheme.typography.labelLarge)
            }

            if (status is ConnectStatus.Running) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TvConnectReadoutCard(
                        label = stringResource(R.string.tv_connect_url_label),
                        value = status.url,
                        modifier = Modifier.weight(1.3f),
                    )
                    TvConnectReadoutCard(
                        label = stringResource(R.string.tv_connect_pin_label),
                        value = status.pin.chunked(3).joinToString(" "),
                        modifier = Modifier.weight(0.7f),
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            TvPillButton(
                label = stringResource(if (enabled) R.string.tv_connect_disable else R.string.tv_connect_enable),
                icon = SitaraIcons.Phone,
                onClick = onToggle,
                primary = !enabled,
            )
        }

        Box(
            Modifier.size(280.dp),
            contentAlignment = Alignment.Center,
        ) {
            if (status is ConnectStatus.Running) {
                Column(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White)
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    QrCodeImage(
                        text = status.url,
                        modifier = Modifier.size(196.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = stringResource(R.string.tv_connect_scan_hint),
                        color = Color(0xFF1A1C22),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                    )
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(0.05f))
                        .border(0.8.dp, Color.White.copy(0.12f), RoundedCornerShape(24.dp))
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Icon(SitaraIcons.Phone, contentDescription = null, tint = TvFocusRing.copy(0.65f), modifier = Modifier.size(48.dp))
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.tv_connect_scan_hint),
                        color = SitaraColors.StageSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun TvConnectReadoutCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(0.07f))
            .border(0.75.dp, Color.White.copy(0.12f), RoundedCornerShape(14.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            text = label.uppercase(),
            color = SitaraColors.StageSecondary.copy(0.75f),
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
        )
        Text(
            text = value,
            color = TvFocusRing,
            style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TvDetailView(
    route: DetailRoute,
    details: DetailPages,
    onBack: () -> Unit,
    onPlay: (List<Track>, Int) -> Unit,
    onShuffle: (List<Track>) -> Unit,
) {
    val state = remember(details, route) { details.state(route) }.collectAsState().value

    Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 22.dp)) {
        TvPillButton(label = stringResource(R.string.tv_back), icon = SitaraIcons.Back, onClick = onBack, primary = false)
        Spacer(Modifier.height(16.dp))
        when (state) {
            DetailState.Loading -> Text(stringResource(R.string.tv_library_loading), color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyLarge)
            DetailState.Failed, DetailState.Gone -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.tv_home_offline), color = TvFocusRing, style = MaterialTheme.typography.titleLarge)
                TvPillButton(label = stringResource(R.string.tv_retry), onClick = { details.retry(route) })
            }
            is DetailState.AlbumReady -> TvTrackCollectionDetail(state.album.title, state.album.byline, state.album.artwork, state.album.tracks, onPlay, onShuffle)
            is DetailState.PlaylistReady -> TvTrackCollectionDetail(state.playlist.title, state.playlist.curator, state.playlist.artwork, state.playlist.tracks, onPlay, onShuffle)
            is DetailState.ArtistReady -> TvTrackCollectionDetail(state.page.artist.name, stringResource(R.string.tv_artist_subtitle), state.page.artist.artwork, state.page.topSongs, onPlay, onShuffle)
            is DetailState.LikedReady -> TvTrackCollectionDetail(stringResource(R.string.tv_library_liked), "", state.tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, state.tracks, onPlay, onShuffle)
            is DetailState.UserPlaylistReady -> TvTrackCollectionDetail(state.playlist.name, "", state.playlist.tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, state.playlist.tracks, onPlay, onShuffle)
        }
    }
}

@Composable
private fun TvTrackCollectionDetail(
    title: String,
    subtitle: String,
    artwork: Artwork,
    tracks: List<Track>,
    onPlay: (List<Track>, Int) -> Unit,
    onShuffle: (List<Track>) -> Unit,
) {
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        Column(Modifier.width(240.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ArtworkImage(artwork, Modifier.size(220.dp), cornerRadius = 18.dp)
            Text(title, color = TvFocusRing, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (tracks.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TvPillButton(label = stringResource(R.string.tv_play_all), icon = SitaraIcons.Play, onClick = { onPlay(tracks, 0) })
                    TvIconControlButton(icon = SitaraIcons.Shuffle, description = stringResource(R.string.tv_hero_shuffle), onClick = { onShuffle(tracks) })
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(tracks, key = { idx, t -> "$idx-${t.id}" }) { idx, track ->
                TvDetailTrackRow(track = track, index = idx, onClick = { onPlay(tracks, idx) })
            }
        }
    }
}

@Composable
private fun TvDetailTrackRow(track: Track, index: Int, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(if (focused) 0.14f else 0.04f))
            .border(if (focused) 2.dp else 0.dp, if (focused) TvFocusRing else Color.Transparent, shape)
            .onFocusChanged { focused = it.isFocused }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("${index + 1}", color = SitaraColors.StageSecondary, style = TabularMonoStyle, modifier = Modifier.width(24.dp))
        ArtworkImage(track.artwork, Modifier.size(42.dp), cornerRadius = 8.dp)
        Column(Modifier.weight(1f)) {
            Text(track.title, color = TvFocusRing, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, color = SitaraColors.StageSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(formatDuration(track.durationMs), color = SitaraColors.StageSecondary, style = TabularMonoStyle)
    }
}
