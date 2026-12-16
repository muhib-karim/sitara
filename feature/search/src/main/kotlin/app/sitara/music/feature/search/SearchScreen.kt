package app.sitara.music.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkPalette
import app.sitara.music.core.designsystem.CollectionRow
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
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.byline
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transformLatest

private const val MAX_RECENT_SEARCHES = 20
private const val MAX_SUGGESTIONS = 6
private const val SHOWN_RECENT_SEARCHES = 8
private const val OPAQUE = 0xFF000000.toInt()
private val MOOD_TILE_HEIGHT = 76.dp
private val WHITESPACE = Regex("\\s+")

sealed interface SearchState { val query: String; data object Idle : SearchState { override val query = "" }; data class Loading(override val query: String, val filter: SearchFilter = SearchFilter.SONGS) : SearchState; data class Loaded(override val query: String, val results: SearchResults, val filter: SearchFilter = SearchFilter.SONGS) : SearchState; data class Failed(override val query: String, val filter: SearchFilter = SearchFilter.SONGS) : SearchState }
sealed interface MoodsState { data object Loading : MoodsState; data object Failed : MoodsState; data class Ready(val sections: List<MoodSection>) : MoodsState }
data class SearchLanding(val recent: List<String> = emptyList(), val suggestions: List<String> = emptyList(), val moods: MoodsState = MoodsState.Loading)
interface SearchActions { fun saveSearch(query: String) = Unit; fun removeRecentSearch(query: String) = Unit; fun clearRecentSearches() = Unit; fun retryMoods() = Unit; object None : SearchActions }

fun List<String>.withRecentSearch(query: String): List<String> =
    query.trim().replace(WHITESPACE, " ").let { t -> if (t.isEmpty()) this else (listOf(t) + filterNot { it.equals(t, ignoreCase = true) }).take(MAX_RECENT_SEARCHES) }

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
fun searchSuggestions(queries: Flow<String>, debounceMs: Long, recent: () -> List<String>, suggest: suspend (String) -> List<String>): Flow<List<String>> =
    queries.map { it.trim() }.debounce { if (it.isEmpty()) 0L else debounceMs }.distinctUntilChanged().mapLatest { q ->
        if (q.isEmpty()) emptyList() else try { suggest(q) } catch (e: Exception) { if (e is CancellationException) throw e; recent().filter { it.contains(q, ignoreCase = true) } }.filterNot { it.equals(q, ignoreCase = true) }.distinct().take(MAX_SUGGESTIONS)
    }

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
fun searchStates(queries: Flow<String>, retries: Flow<Unit>, debounceMs: Long, filters: Flow<SearchFilter> = flowOf(SearchFilter.SONGS), search: suspend (String, SearchFilter) -> SearchResults): Flow<SearchState> =
    combine(queries.map { it.trim() }.debounce { if (it.isEmpty()) 0L else debounceMs }, filters) { q, f -> q to f }.distinctUntilChanged().flatMapLatest { (q, f) ->
        if (q.isEmpty()) flowOf<SearchState>(SearchState.Idle) else retries.onStart { emit(Unit) }.transformLatest { emit(SearchState.Loading(q, f)); emit(try { SearchState.Loaded(q, search(q, f), f) } catch (e: Exception) { if (e is CancellationException) throw e; SearchState.Failed(q, f) }) }
    }

@Composable fun SearchScreen(query: String, onQueryChange: (String) -> Unit, filter: SearchFilter, onFilterChange: (SearchFilter) -> Unit, state: SearchState, onRetry: () -> Unit, landing: SearchLanding, actions: SearchActions, onPlay: (tracks: List<Track>, index: Int) -> Unit, onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit, onPlaylist: (Playlist) -> Unit, onMood: (Mood) -> Unit, onTrackMenu: (Track) -> Unit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), onThisPhone: List<Track> = emptyList()) {
    val field = remember { FocusRequester() }; val focus = LocalFocusManager.current; val kb = LocalSoftwareKeyboardController.current; var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) {
        SitaraSheet({ confirmClear = false }) { close ->
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.search_clear_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface); Text(stringResource(R.string.search_clear_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { PillButton(stringResource(R.string.search_clear), { close(actions::clearRecentSearches) }); PillButton(stringResource(R.string.search_keep_them), { close {} }, primary = false) }
            }
        }
    }
    val send = { s: String -> kb?.hide(); focus.clearFocus(); if (s.isNotBlank()) actions.saveSearch(s.trim()) }; val pick = { p: String -> onQueryChange(p); send(p) }
    LazyColumn(modifier.fillMaxSize().testTag("search-content"), contentPadding = contentPadding) {
        item("title") { LargeTitle(stringResource(R.string.search_title)) }; item("field") { SearchField(query, onQueryChange, { send(query) }, Modifier.focusRequester(field)) }
        if (query.isBlank()) {
            if (landing.recent.isEmpty()) {
                item("recent-empty") { NoRecentSearches { field.requestFocus() } }
            } else {
                item("recent-title") { SectionHeader(stringResource(R.string.search_recent), Modifier.padding(top = 12.dp), action = { HeaderAction(stringResource(R.string.search_clear_all), { confirmClear = true }, description = stringResource(R.string.search_clear_all_description)) }) }
                items(landing.recent.take(SHOWN_RECENT_SEARCHES), key = { "recent-$it" }) { s -> val c = MaterialTheme.colorScheme; Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.search_search_again)) { pick(s) }.padding(start = SitaraSpacing.Gutter, end = 8.dp), verticalAlignment = Alignment.CenterVertically) { Icon(SitaraIcons.Recent, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp)); Text(s, style = MaterialTheme.typography.bodyLarge, color = c.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 16.dp)); IconButton({ actions.removeRecentSearch(s) }) { Icon(SitaraIcons.Close, stringResource(R.string.search_remove_recent, s), tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp)) } } }
            }
            when (val m = landing.moods) {
                MoodsState.Loading -> item("moods-loading", "skeleton") { MoodsSkeleton() }
                MoodsState.Failed -> item("moods-failed") { Column(Modifier.padding(top = 12.dp)) { SectionHeader(stringResource(R.string.search_moods)); Text(stringResource(R.string.search_moods_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter)); PillButton(stringResource(R.string.search_try_again), actions::retryMoods, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp)) } }
                is MoodsState.Ready -> m.sections.forEach { sec -> item("moods-h-${sec.title}") { SectionHeader(sec.title, Modifier.padding(top = 12.dp)) }; items(sec.moods.chunked(2), key = { "moods-${sec.title}-${it.first().params}" }) { pair -> Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { pair.forEach { MoodTile(it, { onMood(it) }, Modifier.weight(1f)) }; if (pair.size == 1) Spacer(Modifier.weight(1f)) } } }
            }
        } else {
            if (landing.suggestions.isNotEmpty()) item("suggestions") { Suggestions(landing.suggestions, pick) }
            item("filters") { Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { SearchFilter.entries.forEach { SelectionPill(it.displayName(), it == filter, { onFilterChange(it) }) } } }
            val current = query.trim(); val kept = { actions.saveSearch(current) }
            if (filter == SearchFilter.SONGS) itemsIndexed(onThisPhone, key = { _, t -> "phone-${t.id}" }) { i, t -> TrackRow(t, { kept(); onPlay(onThisPhone, i) }, onMore = { onTrackMenu(t) }) { OnThisPhoneBadge() } }
            when {
                state is SearchState.Loaded && state.query == current && state.filter == filter -> searchResults(state.results, filter, { t, i -> kept(); onPlay(t, i) }, { kept(); onAlbum(it) }, { kept(); onArtist(it) }, { kept(); onPlaylist(it) }, onTrackMenu)
                state is SearchState.Failed && state.query == current && state.filter == filter -> item("failed") { Column(Modifier.padding(SitaraSpacing.Gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) { Text(stringResource(R.string.search_failed), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); PillButton(stringResource(R.string.search_try_again), onRetry) } }
                else -> item("searching") { SearchMessage(stringResource(R.string.search_searching)) }
            }
        }
    }
}

@Composable private fun NoRecentSearches(onStart: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(SitaraRadius.Tile)).background(c.primary.copy(0.14f)), Alignment.Center) { Icon(SitaraIcons.Recent, null, tint = c.primary, modifier = Modifier.size(28.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(stringResource(R.string.search_empty_title), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(R.string.search_empty_description), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant); PillButton(stringResource(R.string.search_start), onStart, Modifier.padding(top = 8.dp), primary = false) }
    } }
@Composable private fun MoodTile(mood: Mood, onClick: () -> Unit, modifier: Modifier) = (mood.colorArgb or OPAQUE).let { b ->
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(SitaraRadius.Tile)
    val base = Color(b); val hi = lerp(base, Color.White, 0.14f); val ink = Color(ArtworkPalette.inkOn(b))
    val rim = Brush.linearGradient(0f to Color.White.copy(if (dark) 0.34f else 0.72f), 0.55f to Color.White.copy(0.08f), 1f to Color.Black.copy(0.16f))
    val cast = if (!dark) Modifier.shadow(4.dp, shape, clip = false, ambientColor = base.copy(0.28f), spotColor = Color.Black.copy(0.16f)) else Modifier
    Box(modifier.height(MOOD_TILE_HEIGHT).then(cast).clip(shape).background(Brush.verticalGradient(0f to hi, 1f to base)).drawWithCache {
        val g = Brush.radialGradient(listOf(ink.copy(0.14f), Color.Transparent), Offset(size.width * 0.88f, size.height * 0.16f), size.maxDimension * 0.72f)
        onDrawBehind { drawRect(g) }
    }.border(0.6.dp, rim, shape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.BottomStart) {
        Text(mood.title, color = ink, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
@Composable private fun MoodsSkeleton() = rememberPlaceholderPulse().let { p ->
    val loading = stringResource(R.string.search_moods_loading)
    Column(Modifier.padding(top = 12.dp).clearAndSetSemantics { contentDescription = loading }) { PlaceholderBlock(p, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp).size(160.dp, 20.dp)); repeat(3) { Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { PlaceholderBlock(p, Modifier.weight(1f).height(MOOD_TILE_HEIGHT), RoundedCornerShape(SitaraRadius.Tile)) } } } } }
@Composable private fun Suggestions(suggestions: List<String>, onPick: (String) -> Unit) = LazyRow(Modifier.padding(top = 12.dp).testTag("suggestions"), contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    items(suggestions, key = { it }) { s -> val c = MaterialTheme.colorScheme; val desc = stringResource(R.string.search_search_for, s); Box(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clickable(role = Role.Button) { onPick(s) }.semantics { contentDescription = desc }, Alignment.Center) { Row(Modifier.height(36.dp).clip(CircleShape).border(0.5.dp, c.outlineVariant, CircleShape).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) { Icon(SitaraIcons.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(16.dp)); Text(s, style = MaterialTheme.typography.labelLarge, color = c.onSurface, modifier = Modifier.padding(start = 8.dp)) } } } }

private fun <T> LazyListScope.collectionSection(key: String, @StringRes titleRes: Int, items: List<T>, id: (T) -> String, row: @Composable (T) -> Unit) {
    if (items.isEmpty()) return; item("${key}s-title") { SectionHeader(stringResource(titleRes), modifier = Modifier.padding(top = 20.dp)) }; items(items, key = { "$key-${id(it)}" }) { row(it) }
}

private sealed interface TopSearchMatch {
    val artwork: app.sitara.music.core.model.Artwork
    val title: String
    val isArtist: Boolean get() = false
    data class Song(val track: Track) : TopSearchMatch { override val artwork get() = track.artwork; override val title get() = track.title }
    data class AlbumMatch(val album: Album) : TopSearchMatch { override val artwork get() = album.artwork; override val title get() = album.title }
    data class ArtistMatch(val artist: Artist) : TopSearchMatch { override val artwork get() = artist.artwork; override val title get() = artist.name; override val isArtist get() = true }
    data class PlaylistMatch(val playlist: Playlist) : TopSearchMatch { override val artwork get() = playlist.artwork; override val title get() = playlist.title }
}

private fun pickTopMatch(results: SearchResults, filter: SearchFilter): TopSearchMatch? = when (filter) {
    SearchFilter.SONGS -> results.tracks.firstOrNull()?.let(TopSearchMatch::Song)
        ?: results.artists.firstOrNull()?.let(TopSearchMatch::ArtistMatch)
        ?: results.albums.firstOrNull()?.let(TopSearchMatch::AlbumMatch)
        ?: results.playlists.firstOrNull()?.let(TopSearchMatch::PlaylistMatch)
    SearchFilter.ALBUMS -> results.albums.firstOrNull()?.let(TopSearchMatch::AlbumMatch)
        ?: results.tracks.firstOrNull()?.let(TopSearchMatch::Song)
        ?: results.artists.firstOrNull()?.let(TopSearchMatch::ArtistMatch)
        ?: results.playlists.firstOrNull()?.let(TopSearchMatch::PlaylistMatch)
    SearchFilter.ARTISTS -> results.artists.firstOrNull()?.let(TopSearchMatch::ArtistMatch)
        ?: results.tracks.firstOrNull()?.let(TopSearchMatch::Song)
        ?: results.albums.firstOrNull()?.let(TopSearchMatch::AlbumMatch)
        ?: results.playlists.firstOrNull()?.let(TopSearchMatch::PlaylistMatch)
    SearchFilter.PLAYLISTS -> results.playlists.firstOrNull()?.let(TopSearchMatch::PlaylistMatch)
        ?: results.tracks.firstOrNull()?.let(TopSearchMatch::Song)
        ?: results.albums.firstOrNull()?.let(TopSearchMatch::AlbumMatch)
        ?: results.artists.firstOrNull()?.let(TopSearchMatch::ArtistMatch)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun TopResultHeroCard(match: TopSearchMatch, onClick: () -> Unit, onLongClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val shape = RoundedCornerShape(SitaraRadius.Artwork)
    val typeLabel = when (match) {
        is TopSearchMatch.Song -> stringResource(R.string.search_song)
        is TopSearchMatch.AlbumMatch -> stringResource(R.string.search_album)
        is TopSearchMatch.ArtistMatch -> stringResource(R.string.search_artist)
        is TopSearchMatch.PlaylistMatch -> stringResource(R.string.search_playlist)
    }
    val subtitle = when (match) {
        is TopSearchMatch.Song -> match.track.artist
        is TopSearchMatch.AlbumMatch -> match.album.byline
        is TopSearchMatch.ArtistMatch -> ""
        is TopSearchMatch.PlaylistMatch -> match.playlist.curator
    }
    val rim = Brush.linearGradient(0f to Color.White.copy(if (dark) 0.28f else 0.96f), 0.5f to c.primary.copy(if (dark) 0.18f else 0.14f), 1f to if (dark) Color.White.copy(0.08f) else Color.Black.copy(0.09f))
    val cast = if (!dark) Modifier.shadow(6.dp, shape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.10f)) else Modifier
    Row(
        Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 4.dp).fillMaxWidth().then(cast).clip(shape)
            .background(if (dark) Color(0xCC161923) else Color(0xF5FFFFFF))
            .drawWithCache {
                val glow = Brush.radialGradient(listOf(c.primary.copy(if (dark) 0.18f else 0.08f), Color.Transparent), Offset(size.width * 0.14f, size.height * 0.2f), size.maxDimension * 0.72f)
                onDrawBehind { drawRect(glow) }
            }
            .border(0.6.dp, rim, shape)
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {}
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ArtworkImage(match.artwork, Modifier.size(68.dp), cornerRadius = if (match.isArtist) 34.dp else SitaraRadius.Tile)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(typeLabel, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = c.primary, maxLines = 1)
            Text(match.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = c.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle.isNotBlank()) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.size(40.dp).clip(CircleShape).background(if (match is TopSearchMatch.Song) c.primary else c.onSurface.copy(if (dark) 0.10f else 0.07f)), Alignment.Center) {
            Icon(if (match is TopSearchMatch.Song) SitaraIcons.Play else SitaraIcons.ChevronRight, null, tint = if (match is TopSearchMatch.Song) c.onPrimary else c.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

private fun LazyListScope.searchResults(results: SearchResults, filter: SearchFilter, onPlay: (List<Track>, Int) -> Unit, onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit, onPlaylist: (Playlist) -> Unit, onTrackMenu: (Track) -> Unit) {
    if (results.isEmpty) { item("no-results") { SearchMessage(stringResource(when (filter) { SearchFilter.SONGS -> R.string.search_no_songs; SearchFilter.ALBUMS -> R.string.search_no_albums; SearchFilter.ARTISTS -> R.string.search_no_artists; SearchFilter.PLAYLISTS -> R.string.search_no_playlists }, results.query)) }; return }
    val top = pickTopMatch(results, filter)
    if (top != null) {
        item("top-result-title") { SectionHeader(stringResource(R.string.search_top_result), Modifier.padding(top = 12.dp)) }
        item("top-result") {
            val previewLongClick = when (top) {
                is TopSearchMatch.Song -> { { onTrackMenu(top.track) } }
                is TopSearchMatch.AlbumMatch -> previewOnLongClick(top.album.preview())
                is TopSearchMatch.ArtistMatch -> previewOnLongClick(top.artist.preview())
                is TopSearchMatch.PlaylistMatch -> previewOnLongClick(top.playlist.preview())
            }
            TopResultHeroCard(
                match = top,
                onClick = {
                    when (top) {
                        is TopSearchMatch.Song -> onPlay(results.tracks, 0)
                        is TopSearchMatch.AlbumMatch -> onAlbum(top.album)
                        is TopSearchMatch.ArtistMatch -> onArtist(top.artist)
                        is TopSearchMatch.PlaylistMatch -> onPlaylist(top.playlist)
                    }
                },
                onLongClick = previewLongClick,
            )
        }
    }
    val songOffset = if (top is TopSearchMatch.Song) 1 else 0
    val remainingTracks = results.tracks.drop(songOffset)
    val remainingAlbums = if (top is TopSearchMatch.AlbumMatch) results.albums.drop(1) else results.albums
    val remainingArtists = if (top is TopSearchMatch.ArtistMatch) results.artists.drop(1) else results.artists
    val remainingPlaylists = if (top is TopSearchMatch.PlaylistMatch) results.playlists.drop(1) else results.playlists
    if (remainingTracks.isNotEmpty()) { item("songs-title") { SectionHeader(stringResource(R.string.search_songs), subtitle = pluralStringResource(R.plurals.search_results, remainingTracks.size, remainingTracks.size), modifier = Modifier.padding(top = 16.dp)) }; itemsIndexed(remainingTracks, key = { _, t -> "song-${t.id}" }) { i, t -> TrackRow(t, { onPlay(results.tracks, i + songOffset) }, onMore = { onTrackMenu(t) }) } }
    val pad = Modifier.padding(horizontal = SitaraSpacing.Gutter)
    collectionSection("album", R.string.search_albums, remainingAlbums, { it.id }) { a -> CollectionRow(a.title, a.byline, a.artwork, { onAlbum(a) }, pad, onLongClick = previewOnLongClick(a.preview())) }
    collectionSection("artist", R.string.search_artists, remainingArtists, { it.id }) { a -> CollectionRow(a.name, stringResource(R.string.search_artist), a.artwork, { onArtist(a) }, pad, onLongClick = previewOnLongClick(a.preview())) }
    collectionSection("playlist", R.string.search_playlists, remainingPlaylists, { it.id }) { p -> CollectionRow(p.title, p.curator.ifEmpty { stringResource(R.string.search_playlist) }, p.artwork, { onPlaylist(p) }, pad, onLongClick = previewOnLongClick(p.preview())) }
}

@Composable private fun SearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier) = MaterialTheme.colorScheme.let { c ->
    val dark = c.background.luminance() < 0.5f; val desc = stringResource(R.string.search_title)
    val rim = Brush.linearGradient(0f to Color.White.copy(if (dark) 0.28f else 0.96f), 0.5f to Color.White.copy(0.08f), 1f to if (dark) Color.White.copy(0.14f) else Color.Black.copy(0.10f))
    val cast = if (!dark) Modifier.shadow(4.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.07f), spotColor = Color.Black.copy(0.09f)) else Modifier
    Row(Modifier.padding(horizontal = SitaraSpacing.Gutter).fillMaxWidth().defaultMinSize(minHeight = 56.dp).then(cast).clip(CircleShape).background(if (dark) Color(0xD9161922) else Color(0xF5FFFFFF)).border(0.6.dp, rim, CircleShape).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(SitaraIcons.Search, null, tint = c.onSurfaceVariant, modifier = Modifier.size(20.dp)); Spacer(Modifier.width(12.dp))
        BasicTextField(query, onQueryChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = c.onSurface), cursorBrush = SolidColor(c.primary), keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }), modifier = modifier.weight(1f).padding(vertical = 16.dp).semantics { contentDescription = desc }.onPreviewKeyEvent { e -> (e.key == Key.Enter || e.key == Key.NumPadEnter).also { if (it && e.type == KeyEventType.KeyUp) onSearch() } }, decorationBox = { input -> Box { if (query.isEmpty()) Text(stringResource(R.string.search_hint), color = c.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); input() } })
        if (query.isNotEmpty()) GlassIconButton(SitaraIcons.Close, stringResource(R.string.search_clear_search), { onQueryChange("") }) else Spacer(Modifier.width(12.dp))
    }
}

@Composable private fun SearchMessage(message: String) = Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(SitaraSpacing.Gutter))
@Composable private fun OnThisPhoneBadge() = MaterialTheme.colorScheme.primary.let { p -> Row(Modifier.padding(start = 8.dp).clip(CircleShape).background(p.copy(0.14f)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) { Icon(SitaraIcons.Phone, null, tint = p, modifier = Modifier.size(14.dp)); Text(stringResource(R.string.search_on_this_phone), style = MaterialTheme.typography.labelSmall, color = p, maxLines = 1) } }
