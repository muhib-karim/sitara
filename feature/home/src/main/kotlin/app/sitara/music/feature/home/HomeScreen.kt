package app.sitara.music.feature.home

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTile
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.HeaderAction
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.PlaceholderBlock
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.horizontalFadeEdge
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

sealed interface TrendingState { data object Loading : TrendingState; data object Failed : TrendingState; data class Ready(val chart: Chart) : TrendingState }
sealed interface SavedCollection { data class OwnPlaylist(val playlist: PlaylistSummary) : SavedCollection; data class SavedAlbum(val album: Album) : SavedCollection }
data class HomeFeed(val online: OnlineHome = OnlineHome(), val recent: List<Track> = emptyList(), val jumpBackIn: List<SavedCollection> = emptyList(), val fromLikes: List<Track> = emptyList(), val libraryLoaded: Boolean = false) { val hasLibrary: Boolean get() = recent.isNotEmpty() || jumpBackIn.isNotEmpty() || fromLikes.isNotEmpty() }
fun homeFeed(online: OnlineHome, recent: List<Track>, liked: List<Track>, playlists: List<PlaylistSummary>, albums: List<Album>): HomeFeed {
    val rs = recent.take(SHELF_SIZE); val shown = rs.mapTo(HashSet()) { it.id }
    val jump = (playlists.filter { it.songCount > 0 }.map(SavedCollection::OwnPlaylist) + albums.map(SavedCollection::SavedAlbum)).take(SHELF_SIZE)
    return HomeFeed(online, rs, jump, liked.filter { it.id !in shown }.take(SHELF_SIZE), libraryLoaded = true)
}
internal fun quickPickPages(tracks: List<Track>): List<List<Track>> = tracks.chunked(4)
sealed interface FeedState { data object Loading : FeedState; data object Failed : FeedState; data class Ready(val shelves: List<HomeShelf>, val continuation: String?, val paging: Paging = Paging.IDLE) : FeedState }
enum class Paging { IDLE, LOADING, FAILED }
data class OnlineHome(val chips: List<MoodChip> = emptyList(), val feed: FeedState = FeedState.Loading, val trending: TrendingState = TrendingState.Loading) { val selectedChip: MoodChip? get() = chips.firstOrNull { it.selected } }
interface HomeActions { fun retryHome() = Unit; fun selectMood(chip: MoodChip) = Unit; fun loadMoreHome() = Unit; object None : HomeActions }

class OnlineHomeLoader(private val scope: CoroutineScope, private val firstPage: suspend (MoodChip?) -> HomePage, private val nextPage: suspend (continuation: String) -> HomePage, private val chart: suspend () -> Chart) : HomeActions {
    private val mutableState = MutableStateFlow(OnlineHome()); val state: StateFlow<OnlineHome> = mutableState; private var request: Job? = null
    init { load(null) }
    override fun retryHome() { if (state.value.feed == FeedState.Failed) load(state.value.selectedChip) }
    override fun selectMood(chip: MoodChip) { val s = chip.takeUnless { it.selected }; mutableState.update { it.copy(chips = it.chips.map { c -> c.copy(selected = c.params == s?.params) }) }; load(s) }
    override fun loadMoreHome() { val f = state.value.feed as? FeedState.Ready ?: return; val cont = f.continuation ?: return; if (f.paging == Paging.LOADING) return; mutableState.update { it.copy(feed = f.copy(paging = Paging.LOADING)) }; request = scope.launch { val next = runSafe(f.copy(paging = Paging.FAILED)) { nextPage(cont).let { FeedState.Ready(f.shelves + it.shelves, it.continuation) } }; mutableState.update { it.copy(feed = next) } } }
    private fun load(chip: MoodChip?) {
        request?.cancel(); mutableState.update { it.copy(feed = FeedState.Loading) }
        request = scope.launch {
            try { val p = firstPage(chip); mutableState.update { it.copy(chips = p.chips.ifEmpty { it.chips }, feed = FeedState.Ready(p.shelves, p.continuation)) } } catch (e: Exception) {
                if (e is CancellationException) throw e; mutableState.update { it.copy(feed = FeedState.Failed) }
                if (chip == null && state.value.trending !is TrendingState.Ready) { mutableState.update { it.copy(trending = TrendingState.Loading) }; mutableState.update { it.copy(trending = runSafe(TrendingState.Failed) { TrendingState.Ready(chart()) }) } }
            }
        }
    }
    private inline fun <T> runSafe(fallback: T, block: () -> T): T = try { block() } catch (e: Exception) { if (e is CancellationException) throw e; fallback }
}

@Composable fun HomeScreen(greeting: String, feed: HomeFeed, actions: HomeActions, onPlay: (tracks: List<Track>, index: Int) -> Unit, onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit, onOwnPlaylist: (PlaylistSummary) -> Unit, onShelfLink: (ShelfLink) -> Unit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), listState: LazyListState = rememberLazyListState(), onOpenSignalPath: (() -> Unit)? = null, signalBadge: String? = null, onOpenConnect: (() -> Unit)? = null, connectRunning: Boolean = false) {
    val online = feed.online; val mood = online.selectedChip; val ready = online.feed as? FeedState.Ready
    val spotlight = remember(ready, mood) { if (mood == null) ready?.shelves?.asSequence()?.flatMap { it.items.asSequence() }?.firstOrNull { it is HomeItem.AlbumCard || it is HomeItem.PlaylistCard } else null }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val headerTop = if (wide) 4.dp else 12.dp
        val railV = if (wide) 4.dp else 8.dp
        val greetingTop = if (wide) 4.dp else 12.dp
        fun LazyListScope.shelf(i: Int, s: HomeShelf) = feedShelf("${mood?.title}-$i", i, s, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist, onShelfLink, headerTop = headerTop, railVertical = railV)
        LazyColumn(Modifier.fillMaxSize().testTag("home-content"), state = listState, contentPadding = contentPadding) {
            item("title") { HomeHeaderRow(greeting, onOpenSignalPath, signalBadge, onOpenConnect, connectRunning, topPadding = greetingTop) }
            when {
                online.chips.isNotEmpty() -> item("chips") {
                    Column {
                        MoodChips(online.chips, actions::selectMood)
                        if (spotlight != null) FeaturedHeroSpotlight(spotlight, onPlay, onAlbum, onPlaylist)
                    }
                }
                online.feed == FeedState.Loading -> item("chips-loading", "skeleton") { ChipsSkeleton() }
            }
            when (val st = online.feed) {
                FeedState.Loading -> item("loading", "skeleton") { RowsSkeleton(Modifier.testTag("home-loading")) }
                FeedState.Failed -> { item("offline") { OfflineNotice(actions::retryHome) }; if (mood == null) trending(online.trending, onPlay, onTrackMenu) }
                is FeedState.Ready -> if (st.shelves.isEmpty()) item("nothing") { HomeMessage(mood?.let { stringResource(R.string.home_nothing_under, it.title) } ?: stringResource(R.string.home_nothing_under_this_mood)) } else shelf(0, st.shelves.first())
            }
            if (mood == null) {
                if (online.feed == FeedState.Failed && feed.libraryLoaded && !feed.hasLibrary) item("welcome") { SectionHeader(stringResource(R.string.home_make_home_yours), subtitle = stringResource(R.string.home_make_home_yours_description), modifier = Modifier.padding(top = 20.dp)) }
                trackShelf("recent", R.string.home_listen_again, feed.recent, onPlay, onTrackMenu, headerTop = headerTop, railVertical = railV); trackShelf("likes", R.string.home_your_likes, feed.fromLikes, onPlay, onTrackMenu, headerTop = if (wide) 10.dp else 12.dp, railVertical = railV)
                if (feed.jumpBackIn.isNotEmpty()) {
                    item("h-jump") { SectionHeader(stringResource(R.string.home_jump_back_in), modifier = Modifier.padding(top = headerTop)) }
                    item("r-jump") { Rail("jump", verticalPadding = railV) { items(feed.jumpBackIn, key = { when (it) { is SavedCollection.OwnPlaylist -> "playlist-${it.playlist.id}"; is SavedCollection.SavedAlbum -> "album-${it.album.id}" } }) { s -> when (s) { is SavedCollection.OwnPlaylist -> ArtworkTile(s.playlist.name, pluralStringResource(R.plurals.home_songs, s.playlist.songCount, s.playlist.songCount), EmptyCollectionArtwork, { onOwnPlaylist(s.playlist) }, Modifier.width(CardWidth), covers = s.playlist.covers, onLongClick = previewOnLongClick(s.playlist.preview())); is SavedCollection.SavedAlbum -> ArtworkTile(s.album.title, s.album.byline, s.album.artwork, { onAlbum(s.album) }, Modifier.width(CardWidth), onLongClick = previewOnLongClick(s.album.preview())) } } } }
                }
            }
            if (online.feed == FeedState.Loading) items(2, { "loading-$it" }, { "skeleton" }) { CarouselSkeleton() }
            ready?.shelves?.drop(1)?.forEachIndexed { i, s -> shelf(i + 1, s) }
            if (ready != null && (ready.continuation != null || ready.paging == Paging.FAILED)) item("paging", "skeleton") { if (ready.paging == Paging.FAILED) RetryBlock(stringResource(R.string.home_more_failed), actions::loadMoreHome) else CarouselSkeleton() }
        }
    }
    val nearEnd by remember(listState) { derivedStateOf { listState.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 3 } } }
    LaunchedEffect(nearEnd, ready?.continuation, ready?.paging) { if (nearEnd && ready?.continuation != null && ready.paging == Paging.IDLE) actions.loadMoreHome() }
}

@Composable fun MoodScreen(title: String, state: FeedState, onBack: () -> Unit, onRetry: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit, onShelfLink: (ShelfLink) -> Unit, contentPadding: PaddingValues) =
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("mood-content"), contentPadding = contentPadding) {
        item("header") { Row(Modifier.padding(start = 12.dp, end = SitaraSpacing.Gutter, top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.home_back), onBack); Text(title, style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = (-0.5).sp), color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { heading() }) } }
        when (state) {
            FeedState.Loading -> { item("loading", "skeleton") { RowsSkeleton(label = stringResource(R.string.home_loading_title, title)) }; items(2, { "loading-$it" }, { "skeleton" }) { CarouselSkeleton() } }
            FeedState.Failed -> item("failed") { RetryBlock(stringResource(R.string.home_title_failed, title), onRetry) }
            is FeedState.Ready -> if (state.shelves.isEmpty()) item("nothing") { HomeMessage(stringResource(R.string.home_nothing_under, title)) } else state.shelves.forEachIndexed { i, s -> feedShelf("$title-$i", i, s, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist, onShelfLink) }
        }
    }

@Composable private fun RetryBlock(message: String, onRetry: () -> Unit) = Column(Modifier.padding(SitaraSpacing.Gutter), verticalArrangement = Arrangement.spacedBy(12.dp)) { Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); PillButton(stringResource(R.string.home_try_again), onRetry) }
private fun LazyListScope.trending(trending: TrendingState, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) = when (trending) {
    TrendingState.Loading -> item("trending-loading", "skeleton") { RowsSkeleton() }; TrendingState.Failed -> Unit
    is TrendingState.Ready -> { item("trending-heading") { SectionHeader(stringResource(R.string.home_trending_now), subtitle = trending.chart.label, modifier = Modifier.padding(top = 12.dp)) }; item("trending") { if (trending.chart.tracks.isEmpty()) HomeMessage(stringResource(R.string.home_nothing_charting)) else QuickPicks(trending.chart.tracks, onPlay, onTrackMenu) } }
}
private fun List<HomeItem>.songs() = filterIsInstance<HomeItem.Song>().map { it.track }
private fun sentenceCase(text: String) = text.lowercase().replaceFirstChar { it.titlecase() }

private fun LazyListScope.feedShelf(key: String, index: Int, shelf: HomeShelf, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit, onShelfLink: (ShelfLink) -> Unit, headerTop: Dp = 12.dp, railVertical: Dp = 8.dp) {
    item("feed-h-$key", "header") { SectionHeader(shelf.title, Modifier.padding(top = headerTop), subtitle = shelf.strapline?.let(::sentenceCase), action = shelf.more?.let { l -> @Composable { HeaderAction(stringResource(R.string.home_more), { onShelfLink(l) }, description = stringResource(R.string.home_more_from, shelf.title)) } }) }
    item("feed-$key", shelf.layout) { when (shelf.layout) { ShelfLayout.SONG_ROWS -> QuickPicks(remember(shelf) { shelf.items.songs() }, onPlay, onTrackMenu); ShelfLayout.CAROUSEL -> FeedCarousel("feed-$index", shelf.items, onPlay, onTrackMenu, onAlbum, onPlaylist, onArtist, railVertical) } }
}
private fun LazyListScope.trackShelf(key: String, @StringRes title: Int, tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit, headerTop: Dp = 12.dp, railVertical: Dp = 8.dp) {
    if (tracks.isEmpty()) return; item("h-$key") { SectionHeader(stringResource(title), modifier = Modifier.padding(top = headerTop)) }
    item("r-$key") { Rail(key, verticalPadding = railVertical) { items(tracks.size, key = { tracks[it].id }) { i -> val t = tracks[i]; ArtworkTile(t.title, t.artist, t.artwork, { onPlay(tracks, i) }, Modifier.width(CardWidth), onLongClick = { onTrackMenu(t) }) } } }
}
@Composable private fun FeedCarousel(key: String, items: List<HomeItem>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit, onArtist: (Artist) -> Unit, railVertical: Dp = 8.dp) {
    val songs = remember(items) { items.songs() }; val card = Modifier.width(CardWidth)
    Rail(key, verticalPadding = railVertical) { items(items, key = { it.id }) { item -> when (item) { is HomeItem.Song -> ArtworkTile(item.track.title, item.track.artist, item.track.artwork, { onPlay(songs, songs.indexOf(item.track)) }, card, onLongClick = { onTrackMenu(item.track) }); is HomeItem.AlbumCard -> ArtworkTile(item.album.title, item.album.byline, item.album.artwork, { onAlbum(item.album) }, card, onLongClick = previewOnLongClick(item.album.preview())); is HomeItem.PlaylistCard -> ArtworkTile(item.playlist.title, item.playlist.curator, item.playlist.artwork, { onPlaylist(item.playlist) }, card, onLongClick = previewOnLongClick(item.playlist.preview())); is HomeItem.ArtistCard -> ArtworkTile(item.artist.name, stringResource(R.string.home_artist), item.artist.artwork, { onArtist(item.artist) }, card, round = true, onLongClick = previewOnLongClick(item.artist.preview())) } } }
}
@Composable private fun Rail(key: String, verticalPadding: Dp = 8.dp, content: LazyListScope.() -> Unit) {
    val st = rememberLazyListState()
    LazyRow(Modifier.testTag("rail-$key").horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 28.dp), state = st, contentPadding = PaddingValues(start = SitaraSpacing.Gutter, end = 36.dp, top = verticalPadding, bottom = verticalPadding), horizontalArrangement = Arrangement.spacedBy(CardGap), content = content)
}

@Composable private fun HomeHeaderRow(greeting: String, onOpenSignalPath: (() -> Unit)?, signalBadge: String?, onOpenConnect: (() -> Unit)?, connectRunning: Boolean, topPadding: Dp = 12.dp) {
    Row(Modifier.fillMaxWidth().padding(top = topPadding, end = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
        LargeTitle(greeting, Modifier.weight(1f))
        val action = onOpenSignalPath ?: onOpenConnect
        if (action != null) {
            val isSignal = onOpenSignalPath != null
            val label = if (isSignal) signalBadge ?: stringResource(R.string.home_signal_path) else stringResource(R.string.home_connect)
            val icon = if (isSignal) SitaraIcons.SignalPath else SitaraIcons.Phone
            val c = MaterialTheme.colorScheme
            val activeDot = when {
                isSignal -> SitaraColors.DspGold
                connectRunning -> SitaraColors.PureEmerald
                else -> c.onSurfaceVariant
            }
            Box(Modifier.padding(top = 14.dp).size(SitaraSpacing.TouchTarget).clip(CircleShape).tactilePressScale(0.92f).clickable(role = Role.Button, onClick = action).semantics { contentDescription = label }, Alignment.Center) {
                Icon(icon, null, tint = c.onSurface, modifier = Modifier.size(20.dp))
                Box(Modifier.align(Alignment.TopEnd).padding(top = 10.dp, end = 9.dp).size(6.dp).clip(CircleShape).background(activeDot))
            }
        }
    }
}

@Composable private fun FeaturedHeroSpotlight(item: HomeItem, onPlay: (List<Track>, Int) -> Unit, onAlbum: (Album) -> Unit, onPlaylist: (Playlist) -> Unit) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    val (title, subtitle, artwork, tracks) = when (item) {
        is HomeItem.AlbumCard -> listOf(item.album.title, item.album.byline, item.album.artwork, item.album.tracks)
        is HomeItem.PlaylistCard -> listOf(item.playlist.title, item.playlist.curator, item.playlist.artwork, item.playlist.tracks)
        else -> return
    }
    @Suppress("UNCHECKED_CAST") val trackList = tracks as List<Track>
    val art = artwork as app.sitara.music.core.model.Artwork
    val titleText = title as String; val subText = subtitle as String
    val open = { when (item) { is HomeItem.AlbumCard -> onAlbum(item.album); is HomeItem.PlaylistCard -> onPlaylist(item.playlist); else -> Unit } }
    val shape = RoundedCornerShape(18.dp)
    val hairline = if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.08f)
    val cardCast = if (!dark) Modifier.shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(0.10f), spotColor = Color.Black.copy(0.12f)) else Modifier
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp) {
            Row(
                Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 4.dp).fillMaxWidth().height(136.dp).then(cardCast).clip(shape).background(if (dark) SitaraColors.ObsidianElevated else Color.White).border(0.5.dp, hairline, shape).tactilePressScale(0.985f).clickable(role = Role.Button, onClick = open).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                ArtworkImage(art, Modifier.size(104.dp), cornerRadius = 12.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.home_featured).uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold), color = c.onSurfaceVariant, maxLines = 1)
                    Text(titleText, style = MaterialTheme.typography.headlineMedium, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (subText.isNotBlank()) Text(subText, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (trackList.isNotEmpty()) {
                    val playDesc = stringResource(R.string.home_play_featured, titleText)
                    Box(Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(0.92f).clickable(role = Role.Button) { onPlay(trackList, 0) }.semantics { contentDescription = playDesc }, Alignment.Center) {
                        Box(Modifier.size(46.dp).clip(CircleShape).background(c.primary), Alignment.Center) {
                            Icon(SitaraIcons.Play, null, tint = c.onPrimary, modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        } else {
            Box(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp).fillMaxWidth().height(210.dp).then(cardCast).clip(shape).border(0.5.dp, hairline, shape).tactilePressScale(0.985f).clickable(role = Role.Button, onClick = open)) {
                ArtworkImage(art, Modifier.matchParentSize(), cornerRadius = 0.dp, square = false)
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Black.copy(0.06f), 0.44f to Color.Black.copy(0.28f), 1f to Color.Black.copy(0.88f))))
                Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(stringResource(R.string.home_featured).uppercase(), style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.1.sp, fontWeight = FontWeight.SemiBold), color = Color.White.copy(0.76f), maxLines = 1)
                        Text(titleText, style = MaterialTheme.typography.headlineSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (subText.isNotBlank()) Text(subText, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(0.78f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (trackList.isNotEmpty()) {
                        val playDesc = stringResource(R.string.home_play_featured, titleText)
                        Box(Modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(0.92f).clickable(role = Role.Button) { onPlay(trackList, 0) }.semantics { contentDescription = playDesc }, Alignment.Center) {
                            Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0xFFF5F5F7)), Alignment.Center) {
                                Icon(SitaraIcons.Play, null, tint = Color(0xFF08080A), modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun MoodChips(chips: List<MoodChip>, onSelect: (MoodChip) -> Unit) =
    LazyRow(Modifier.testTag("mood-chips").horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 36.dp), contentPadding = PaddingValues(start = SitaraSpacing.Gutter, end = 32.dp, top = 2.dp, bottom = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(chips, key = { it.title }) { chip -> LiquidGlassMoodChip(chip.title, chip.selected) { onSelect(chip) } } }

@Composable private fun LiquidGlassMoodChip(label: String, selected: Boolean, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val fill = when { selected -> c.primary; dark -> SitaraColors.ObsidianElevated; else -> Color.White }
    val hairline = when {
        selected -> Color.Transparent
        dark -> Color.White.copy(0.10f)
        else -> Color.Black.copy(0.08f)
    }
    val cast = if (!selected && !dark) Modifier.shadow(2.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.05f), spotColor = Color.Black.copy(0.06f)) else Modifier
    val stroked = if (hairline != Color.Transparent) Modifier.border(0.5.dp, hairline, CircleShape) else Modifier
    Box(Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).selectable(selected, role = Role.Tab, onClick = onClick), Alignment.Center) { Box(Modifier.height(34.dp).tactilePressScale(0.95f).then(cast).clip(CircleShape).background(fill).then(stroked).padding(horizontal = 13.dp), Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge.copy(fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium), color = if (selected) c.onPrimary else c.onSurface.copy(0.92f)) } } }
@Composable private fun OfflineNotice(onRetry: () -> Unit) = GlassSurface(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth(), shape = RoundedCornerShape(SitaraRadius.Artwork)) { Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { Text(stringResource(R.string.home_didnt_load), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface); Text(stringResource(R.string.home_offline_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) { PillButton(stringResource(R.string.home_try_again), onRetry) } } }
@Composable private fun HomeMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
@Composable private fun QuickPicks(tracks: List<Track>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) = remember(tracks) { quickPickPages(tracks) }.let { pages ->
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 600.dp && tracks.size > 3) {
            val cols = remember(tracks) { tracks.take(6).chunked(3) }
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter).testTag("quick-picks"), horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.Top) {
                cols.forEachIndexed { colIdx, colTracks ->
                    Column(Modifier.weight(1f)) {
                        colTracks.forEachIndexed { row, track ->
                            TrackRow(track, { onPlay(tracks, colIdx * 3 + row) }, contentPadding = PaddingValues(vertical = 2.dp), onMore = { onTrackMenu(track) })
                        }
                    }
                }
            }
        } else {
            HorizontalPager(rememberPagerState { pages.size }, Modifier.fillMaxWidth().horizontalFadeEdge(fadeLeft = false, fadeRight = true, edge = 36.dp).testTag("quick-picks"), contentPadding = PaddingValues(start = SitaraSpacing.Gutter, end = if (pages.size > 1) PagePeek else SitaraSpacing.Gutter), pageSpacing = CardGap, verticalAlignment = Alignment.Top) { page ->
                Column(Modifier.fillMaxWidth()) { pages[page].forEachIndexed { row, track -> TrackRow(track, { onPlay(tracks, page * 4 + row) }, contentPadding = PaddingValues(vertical = 6.dp), onMore = { onTrackMenu(track) }) } }
            }
        }
    }
}
@Composable private fun ChipsSkeleton() { val p = rememberPlaceholderPulse(); Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 9.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(76.dp, 92.dp, 84.dp, 100.dp).forEach { PlaceholderBlock(p, Modifier.size(it, 34.dp), CircleShape) } } }
@Composable private fun RowsSkeleton(modifier: Modifier = Modifier, label: String = stringResource(R.string.home_loading)) = rememberPlaceholderPulse().let { p ->
    Column(modifier.clearAndSetSemantics { contentDescription = label }) { HeadingBone(p); Column(Modifier.padding(horizontal = SitaraSpacing.Gutter)) { repeat(4) { Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) { PlaceholderBlock(p, Modifier.size(48.dp), RoundedCornerShape(8.dp)); Spacer(Modifier.width(14.dp)); Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { PlaceholderBlock(p, Modifier.fillMaxWidth(0.6f).height(14.dp)); PlaceholderBlock(p, Modifier.fillMaxWidth(0.35f).height(12.dp)) } } } } } }
@Composable private fun CarouselSkeleton() = rememberPlaceholderPulse().let { p ->
    Column(Modifier.padding(top = 12.dp).clearAndSetSemantics {}) { HeadingBone(p); Row(Modifier.fillMaxWidth().wrapContentWidth(Alignment.Start, unbounded = true).padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(CardGap)) { repeat(3) { Column(Modifier.width(CardWidth), verticalArrangement = Arrangement.spacedBy(8.dp)) { PlaceholderBlock(p, Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(SitaraRadius.Tile)); PlaceholderBlock(p, Modifier.fillMaxWidth(0.85f).height(14.dp)); PlaceholderBlock(p, Modifier.fillMaxWidth(0.5f).height(12.dp)) } } } } }
@Composable private fun HeadingBone(pulse: State<Float>) = PlaceholderBlock(pulse, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp).size(140.dp, 20.dp))
