package app.sitara.music.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ArtworkTile
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.HeaderAction
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.PlaceholderBlock
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal const val SHELF_SIZE = 20
internal val CardWidth = 150.dp
internal val CardGap = 12.dp
private val PagePeek = 48.dp

sealed interface TrendingState {
    data object Loading : TrendingState
    data object Failed : TrendingState
    data class Ready(val chart: Chart) : TrendingState
}

sealed interface SavedCollection {
    data class OwnPlaylist(val playlist: PlaylistSummary) : SavedCollection
    data class SavedAlbum(val album: Album) : SavedCollection
}

data class HomeFeed(
    val online: OnlineHome = OnlineHome(), val recent: List<Track> = emptyList(),
    val jumpBackIn: List<SavedCollection> = emptyList(), val fromLikes: List<Track> = emptyList(), val libraryLoaded: Boolean = false,
) {
    val hasLibrary: Boolean get() = recent.isNotEmpty() || jumpBackIn.isNotEmpty() || fromLikes.isNotEmpty()
}

fun homeFeed(online: OnlineHome, recent: List<Track>, liked: List<Track>, playlists: List<PlaylistSummary>, albums: List<Album>): HomeFeed {
    val recentShelf = recent.take(SHELF_SIZE)
    val shown = recentShelf.mapTo(HashSet()) { it.id }
    val jump = (playlists.filter { it.songCount > 0 }.map(SavedCollection::OwnPlaylist) + albums.map(SavedCollection::SavedAlbum)).take(SHELF_SIZE)
    return HomeFeed(online, recentShelf, jump, liked.filter { it.id !in shown }.take(SHELF_SIZE), libraryLoaded = true)
}

internal fun quickPickPages(tracks: List<Track>): List<List<Track>> = tracks.chunked(4)

sealed interface FeedState {
    data object Loading : FeedState
    data object Failed : FeedState
    data class Ready(val shelves: List<HomeShelf>, val continuation: String?, val paging: Paging = Paging.IDLE) : FeedState
}

enum class Paging { IDLE, LOADING, FAILED }

data class OnlineHome(val chips: List<MoodChip> = emptyList(), val feed: FeedState = FeedState.Loading, val trending: TrendingState = TrendingState.Loading) {
    val selectedChip: MoodChip? get() = chips.firstOrNull { it.selected }
}

interface HomeActions {
    fun retryHome() = Unit
    fun selectMood(chip: MoodChip) = Unit
    fun loadMoreHome() = Unit
    object None : HomeActions
}

class OnlineHomeLoader(
    private val scope: CoroutineScope, private val firstPage: suspend (MoodChip?) -> HomePage,
    private val nextPage: suspend (continuation: String) -> HomePage, private val chart: suspend () -> Chart,
) : HomeActions {
    private val mutableState = MutableStateFlow(OnlineHome())
    val state: StateFlow<OnlineHome> = mutableState
    private var request: Job? = null

    init { load(null) }

    override fun retryHome() { if (state.value.feed == FeedState.Failed) load(state.value.selectedChip) }

    override fun selectMood(chip: MoodChip) {
        val selected = chip.takeUnless { it.selected }
        mutableState.update { home -> home.copy(chips = home.chips.map { it.copy(selected = it.params == selected?.params) }) }
        load(selected)
    }

    override fun loadMoreHome() {
        val feed = state.value.feed as? FeedState.Ready ?: return
        val continuation = feed.continuation ?: return
        if (feed.paging == Paging.LOADING) return
        mutableState.update { it.copy(feed = feed.copy(paging = Paging.LOADING)) }
        request = scope.launch {
            val next = runSafe(feed.copy(paging = Paging.FAILED)) { nextPage(continuation).let { FeedState.Ready(feed.shelves + it.shelves, it.continuation) } }
            mutableState.update { it.copy(feed = next) }
        }
    }

    private fun load(chip: MoodChip?) {
        request?.cancel()
        mutableState.update { it.copy(feed = FeedState.Loading) }
        request = scope.launch {
            try {
                val page = firstPage(chip)
                mutableState.update { it.copy(chips = page.chips.ifEmpty { it.chips }, feed = FeedState.Ready(page.shelves, page.continuation)) }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                mutableState.update { it.copy(feed = FeedState.Failed) }
                if (chip == null && state.value.trending !is TrendingState.Ready) {
                    mutableState.update { it.copy(trending = TrendingState.Loading) }
                    mutableState.update { it.copy(trending = runSafe(TrendingState.Failed) { TrendingState.Ready(chart()) }) }
                }
            }
        }
    }

    private inline fun <T> runSafe(fallback: T, block: () -> T): T = try { block() } catch (e: Exception) { if (e is CancellationException) throw e; fallback }
}

@Composable
fun HomeScreen(
    greeting: String, feed: HomeFeed, actions: HomeActions, onPlay: (tracks: List<Track>, index: Int) -> Unit,
    onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit,
    onOwnPlaylist: (PlaylistSummary) -> Unit, onShelfLink: (ShelfLink) -> Unit, modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(), listState: LazyListState = rememberLazyListState(),
) {
    val online = feed.online
    val mood = online.selectedChip
    val ready = online.feed as? FeedState.Ready
    fun LazyListScope.shelf(index: Int, shelf: HomeShelf) = feedShelf("${mood?.title}-$index", index, shelf, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist, onShelfLink)
    LazyColumn(modifier.fillMaxSize().testTag("home-content"), state = listState, contentPadding = contentPadding) {
        item("title") { LargeTitle(greeting) }
        when {
            online.chips.isNotEmpty() -> item("chips") { MoodChips(online.chips, actions::selectMood) }
            online.feed == FeedState.Loading -> item("chips-loading", "skeleton") { ChipsSkeleton() }
        }
        when (val state = online.feed) {
            FeedState.Loading -> item("loading", "skeleton") { RowsSkeleton(Modifier.testTag("home-loading")) }
            FeedState.Failed -> {
                item("offline") { OfflineNotice(actions::retryHome) }
                if (mood == null) trending(online.trending, onPlay, onTrackMenu)
            }
            is FeedState.Ready -> if (state.shelves.isEmpty()) {
                item("nothing") { HomeMessage(mood?.let { stringResource(R.string.home_nothing_under, it.title) } ?: stringResource(R.string.home_nothing_under_this_mood)) }
            } else {
                shelf(0, state.shelves.first())
            }
        }
        if (mood == null) {
            if (online.feed == FeedState.Failed && feed.libraryLoaded && !feed.hasLibrary) {
                item("welcome") { SectionHeader(stringResource(R.string.home_make_home_yours), subtitle = stringResource(R.string.home_make_home_yours_description), modifier = Modifier.padding(top = 20.dp)) }
            }
            trackShelf("recent", R.string.home_listen_again, feed.recent, onPlay, onTrackMenu)
            trackShelf("likes", R.string.home_your_likes, feed.fromLikes, onPlay, onTrackMenu)
            if (feed.jumpBackIn.isNotEmpty()) {
                item("h-jump") { SectionHeader(stringResource(R.string.home_jump_back_in), modifier = Modifier.padding(top = 12.dp)) }
                item("r-jump") {
                    Rail("jump") {
                        items(feed.jumpBackIn, key = { it.key }) { saved ->
                            when (saved) {
                                is SavedCollection.OwnPlaylist -> ArtworkTile(saved.playlist.name, pluralStringResource(R.plurals.home_songs, saved.playlist.songCount, saved.playlist.songCount), EmptyCollectionArtwork, { onOwnPlaylist(saved.playlist) }, Modifier.width(CardWidth), covers = saved.playlist.covers, onLongClick = previewOnLongClick(saved.playlist.preview()))
                                is SavedCollection.SavedAlbum -> ArtworkTile(saved.album.title, saved.album.byline, saved.album.artwork, { onAlbum(saved.album) }, Modifier.width(CardWidth), onLongClick = previewOnLongClick(saved.album.preview()))
                            }
                        }
                    }
                }
            }
        }
        if (online.feed == FeedState.Loading) items(2, { "loading-$it" }, { "skeleton" }) { CarouselSkeleton() }
        ready?.shelves?.drop(1)?.forEachIndexed { index, s -> shelf(index + 1, s) }
        if (ready != null && (ready.continuation != null || ready.paging == Paging.FAILED)) {
            item("paging", "skeleton") {
                if (ready.paging == Paging.FAILED) {
                    Column(Modifier.padding(top = 12.dp)) {
                        HomeMessage(stringResource(R.string.home_more_failed))
                        PillButton(stringResource(R.string.home_try_again), actions::loadMoreHome, Modifier.padding(horizontal = SitaraSpacing.Gutter))
                    }
                } else {
                    CarouselSkeleton()
                }
            }
        }
    }
    val nearEnd by remember(listState) { derivedStateOf { listState.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 3 } } }
    LaunchedEffect(nearEnd, ready?.continuation, ready?.paging) { if (nearEnd && ready?.continuation != null && ready.paging == Paging.IDLE) actions.loadMoreHome() }
}

@Composable
fun MoodScreen(
    title: String, state: FeedState, onBack: () -> Unit, onRetry: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit,
    onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit,
    onShelfLink: (ShelfLink) -> Unit, contentPadding: PaddingValues,
) = LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("mood-content"), contentPadding = contentPadding) {
    item("header") {
        Row(Modifier.padding(start = 12.dp, end = SitaraSpacing.Gutter, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassIconButton(SitaraIcons.Back, stringResource(R.string.home_back), onBack)
            Text(title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() })
        }
    }
    when (state) {
        FeedState.Loading -> {
            item("loading", "skeleton") { RowsSkeleton(label = stringResource(R.string.home_loading_title, title)) }
            items(2, { "loading-$it" }, { "skeleton" }) { CarouselSkeleton() }
        }
        FeedState.Failed -> item("failed") {
            Column(Modifier.padding(SitaraSpacing.Gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.home_title_failed, title), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                PillButton(stringResource(R.string.home_try_again), onRetry)
            }
        }
        is FeedState.Ready -> if (state.shelves.isEmpty()) {
            item("nothing") { HomeMessage(stringResource(R.string.home_nothing_under, title)) }
        } else {
            state.shelves.forEachIndexed { i, s -> feedShelf("$title-$i", i, s, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist, onShelfLink) }
        }
    }
}

private fun LazyListScope.trending(trending: TrendingState, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) = when (trending) {
    TrendingState.Loading -> item("trending-loading", "skeleton") { RowsSkeleton() }
    TrendingState.Failed -> Unit
    is TrendingState.Ready -> {
        item("trending-heading") { SectionHeader(stringResource(R.string.home_trending_now), subtitle = trending.chart.label, modifier = Modifier.padding(top = 12.dp)) }
        item("trending") { if (trending.chart.tracks.isEmpty()) HomeMessage(stringResource(R.string.home_nothing_charting)) else QuickPicks(trending.chart.tracks, onPlay, onTrackMenu) }
    }
}

private fun List<HomeItem>.songs() = filterIsInstance<HomeItem.Song>().map { it.track }
private fun sentenceCase(text: String) = text.lowercase().replaceFirstChar { it.titlecase() }
private val SavedCollection.key get() = when (this) {
    is SavedCollection.OwnPlaylist -> "playlist-${playlist.id}"
    is SavedCollection.SavedAlbum -> "album-${album.id}"
}

private fun LazyListScope.feedShelf(
    key: String, index: Int, shelf: HomeShelf, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit,
    onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit, onShelfLink: (ShelfLink) -> Unit,
) {
    item("feed-h-$key", "header") {
        SectionHeader(
            shelf.title, Modifier.padding(top = 12.dp), subtitle = shelf.strapline?.let(::sentenceCase),
            action = shelf.more?.let { link -> @Composable { HeaderAction(stringResource(R.string.home_more), { onShelfLink(link) }, description = stringResource(R.string.home_more_from, shelf.title)) } },
        )
    }
    item("feed-$key", shelf.layout) {
        when (shelf.layout) {
            ShelfLayout.SONG_ROWS -> QuickPicks(remember(shelf) { shelf.items.songs() }, onPlay, onTrackMenu)
            ShelfLayout.CAROUSEL -> FeedCarousel("feed-$index", shelf.items, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist)
        }
    }
}

private fun LazyListScope.trackShelf(key: String, @StringRes title: Int, tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) {
    if (tracks.isEmpty()) return
    item("h-$key") { SectionHeader(stringResource(title), modifier = Modifier.padding(top = 12.dp)) }
    item("r-$key") {
        Rail(key) {
            items(tracks.size, key = { tracks[it].id }) { i ->
                val t = tracks[i]
                ArtworkTile(t.title, t.artist, t.artwork, { onPlay(tracks, i) }, Modifier.width(CardWidth), onLongClick = { onTrackMenu(t) })
            }
        }
    }
}

@Composable
private fun FeedCarousel(key: String, items: List<HomeItem>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit) {
    val songs = remember(items) { items.songs() }
    Rail(key) {
        items(items, key = { it.id }) { item ->
            val card = Modifier.width(CardWidth)
            when (item) {
                is HomeItem.Song -> ArtworkTile(item.track.title, item.track.artist, item.track.artwork, { onPlay(songs, songs.indexOf(item.track)) }, card, onLongClick = { onTrackMenu(item.track) })
                is HomeItem.AlbumCard -> ArtworkTile(item.album.title, item.album.byline, item.album.artwork, { onAlbum(item.album) }, card, onLongClick = previewOnLongClick(item.album.preview()))
                is HomeItem.PlaylistCard -> ArtworkTile(item.playlist.title, item.playlist.curator, item.playlist.artwork, { onPlaylist(item.playlist) }, card, onLongClick = previewOnLongClick(item.playlist.preview()))
                is HomeItem.ArtistCard -> ArtworkTile(item.artist.name, stringResource(R.string.home_artist), item.artist.artwork, { onArtist(item.artist) }, card, round = true, onLongClick = previewOnLongClick(item.artist.preview()))
            }
        }
    }
}

@Composable
private fun Rail(key: String, content: LazyListScope.() -> Unit) = LazyRow(
    Modifier.testTag("rail-$key"), contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(CardGap), content = content,
)

@Composable
private fun MoodChips(chips: List<MoodChip>, onSelect: (MoodChip) -> Unit) = LazyRow(
    Modifier.testTag("mood-chips"), contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
) { items(chips, key = { it.title }) { chip -> LiquidGlassMoodChip(chip.title, chip.selected) { onSelect(chip) } } }

@Composable
private fun LiquidGlassMoodChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val fill = when {
        selected -> colors.primary
        dark -> Color.White.copy(alpha = 0.09f)
        else -> colors.surfaceContainerHigh.copy(alpha = 0.84f)
    }
    val (rimTop, rimMid, rimBottom, sheenTop) = when {
        selected -> floatArrayOf(0.44f, 0.14f, 0.22f, 0.20f)
        dark -> floatArrayOf(0.24f, 0.06f, 0.14f, 0.08f)
        else -> floatArrayOf(0.72f, 0.24f, 0.42f, 0.35f)
    }
    val rim = Brush.verticalGradient(0f to Color.White.copy(rimTop), 0.55f to Color.White.copy(rimMid), 1f to Color.White.copy(rimBottom))
    Box(
        Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.95f).clip(CircleShape).background(fill)
            .drawWithCache { val sheen = Brush.verticalGradient(0f to Color.White.copy(sheenTop), 0.5f to Color.Transparent); onDrawBehind { drawRect(sheen) } }
            .border(0.75.dp, rim, CircleShape).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 18.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold), color = if (selected) colors.onPrimary else colors.onSurface.copy(alpha = 0.90f))
    }
}

@Composable
private fun OfflineNotice(onRetry: () -> Unit) = GlassSurface(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth(), shape = RoundedCornerShape(SitaraRadius.Artwork)) {
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.home_didnt_load), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.home_offline_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { PillButton(stringResource(R.string.home_try_again), onRetry) }
    }
}

@Composable
private fun HomeMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))

@Composable
private fun QuickPicks(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) {
    val pages = remember(tracks) { quickPickPages(tracks) }
    HorizontalPager(
        rememberPagerState { pages.size }, Modifier.fillMaxWidth().testTag("quick-picks"),
        contentPadding = PaddingValues(start = SitaraSpacing.Gutter, end = if (pages.size > 1) PagePeek else SitaraSpacing.Gutter), pageSpacing = CardGap, verticalAlignment = Alignment.Top,
    ) { page ->
        Column(Modifier.fillMaxWidth()) {
            pages[page].forEachIndexed { row, track -> TrackRow(track, { onPlay(tracks, page * 4 + row) }, contentPadding = PaddingValues(vertical = 6.dp), onMore = { onTrackMenu(track) }) }
        }
    }
}

@Composable
private fun ChipsSkeleton() {
    val pulse = rememberPlaceholderPulse()
    Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(76.dp, 92.dp, 84.dp, 100.dp).forEach { PlaceholderBlock(pulse, Modifier.size(it, SitaraSpacing.TouchTarget), CircleShape) }
    }
}

@Composable
private fun RowsSkeleton(modifier: Modifier = Modifier, label: String = stringResource(R.string.home_loading)) {
    val pulse = rememberPlaceholderPulse()
    Column(modifier.clearAndSetSemantics { contentDescription = label }) {
        HeadingBone(pulse)
        Column(Modifier.padding(horizontal = SitaraSpacing.Gutter)) {
            repeat(4) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    PlaceholderBlock(pulse, Modifier.size(48.dp), RoundedCornerShape(8.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.6f).height(14.dp))
                        PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.35f).height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun CarouselSkeleton() {
    val pulse = rememberPlaceholderPulse()
    Column(Modifier.padding(top = 12.dp).clearAndSetSemantics {}) {
        HeadingBone(pulse)
        Row(Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start, unbounded = true).padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(CardGap)) {
            repeat(3) {
                Column(Modifier.width(CardWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PlaceholderBlock(pulse, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(SitaraRadius.Tile))
                    PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.85f).height(14.dp))
                    PlaceholderBlock(pulse, Modifier.fillMaxWidth(0.5f).height(12.dp))
                }
            }
        }
    }
}

@Composable
private fun HeadingBone(pulse: State<Float>) = PlaceholderBlock(pulse, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp).size(140.dp, 20.dp))
