package app.sitara.music.feature.search

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
private val MOOD_TILE_HEIGHT = 64.dp
private val WHITESPACE = Regex("\\s+")

sealed interface SearchState {
    val query: String

    data object Idle : SearchState {
        override val query = ""
    }

    data class Loading(override val query: String, val filter: SearchFilter = SearchFilter.SONGS) : SearchState
    data class Loaded(override val query: String, val results: SearchResults, val filter: SearchFilter = SearchFilter.SONGS) : SearchState
    data class Failed(override val query: String, val filter: SearchFilter = SearchFilter.SONGS) : SearchState
}

sealed interface MoodsState {
    data object Loading : MoodsState
    data object Failed : MoodsState
    data class Ready(val sections: List<MoodSection>) : MoodsState
}

data class SearchLanding(val recent: List<String> = emptyList(), val suggestions: List<String> = emptyList(), val moods: MoodsState = MoodsState.Loading)

interface SearchActions {
    fun saveSearch(query: String) = Unit
    fun removeRecentSearch(query: String) = Unit
    fun clearRecentSearches() = Unit
    fun retryMoods() = Unit
    object None : SearchActions
}

fun List<String>.withRecentSearch(query: String): List<String> {
    val tidy = query.trim().replace(WHITESPACE, " ")
    return if (tidy.isEmpty()) this else (listOf(tidy) + filterNot { it.equals(tidy, ignoreCase = true) }).take(MAX_RECENT_SEARCHES)
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
fun searchSuggestions(queries: Flow<String>, debounceMs: Long, recent: () -> List<String>, suggest: suspend (String) -> List<String>): Flow<List<String>> =
    queries.map { it.trim() }.debounce { if (it.isEmpty()) 0L else debounceMs }.distinctUntilChanged().mapLatest { query ->
        if (query.isEmpty()) return@mapLatest emptyList()
        val offered = try { suggest(query) } catch (e: Exception) { if (e is CancellationException) throw e; recent().filter { it.contains(query, ignoreCase = true) } }
        offered.filterNot { it.equals(query, ignoreCase = true) }.distinct().take(MAX_SUGGESTIONS)
    }

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
fun searchStates(
    queries: Flow<String>, retries: Flow<Unit>, debounceMs: Long,
    filters: Flow<SearchFilter> = flowOf(SearchFilter.SONGS), search: suspend (String, SearchFilter) -> SearchResults,
): Flow<SearchState> = combine(queries.map { it.trim() }.debounce { if (it.isEmpty()) 0L else debounceMs }, filters) { q, f -> q to f }.distinctUntilChanged().flatMapLatest { (query, filter) ->
    if (query.isEmpty()) {
        flowOf<SearchState>(SearchState.Idle)
    } else {
        retries.onStart { emit(Unit) }.transformLatest {
            emit(SearchState.Loading(query, filter))
            emit(try { SearchState.Loaded(query, search(query, filter), filter) } catch (e: Exception) { if (e is CancellationException) throw e; SearchState.Failed(query, filter) })
        }
    }
}

@Composable
fun SearchScreen(
    query: String, onQueryChange: (String) -> Unit, filter: SearchFilter, onFilterChange: (SearchFilter) -> Unit,
    state: SearchState, onRetry: () -> Unit, landing: SearchLanding, actions: SearchActions,
    onPlay: (tracks: List<Track>, index: Int) -> Unit, onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit,
    onPlaylist: (Playlist) -> Unit, onMood: (Mood) -> Unit, onTrackMenu: (Track) -> Unit,
    modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(), onThisPhone: List<Track> = emptyList(),
) {
    val field = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    if (confirmClear) ClearRecentSheet(actions::clearRecentSearches) { confirmClear = false }
    val send = { searched: String -> keyboard?.hide(); focus.clearFocus(); if (searched.isNotBlank()) actions.saveSearch(searched.trim()) }
    val pick = { picked: String -> onQueryChange(picked); send(picked) }
    LazyColumn(modifier.fillMaxSize().testTag("search-content"), contentPadding = contentPadding) {
        item("title") { LargeTitle(stringResource(R.string.search_title)) }
        item("field") { SearchField(query, onQueryChange, { send(query) }, Modifier.focusRequester(field)) }
        if (query.isBlank()) {
            recentSearches(landing.recent, pick, actions::removeRecentSearch, { confirmClear = true }) { field.requestFocus() }
            moods(landing.moods, onMood, actions::retryMoods)
        } else {
            if (landing.suggestions.isNotEmpty()) item("suggestions") { Suggestions(landing.suggestions, pick) }
            item("filters") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchFilter.entries.forEach { SelectionPill(it.displayName(), it == filter, { onFilterChange(it) }) }
                }
            }
            val current = query.trim()
            val kept = { actions.saveSearch(current) }
            if (filter == SearchFilter.SONGS) {
                itemsIndexed(onThisPhone, key = { _, track -> "phone-${track.id}" }) { index, track ->
                    TrackRow(track, { kept(); onPlay(onThisPhone, index) }, onMore = { onTrackMenu(track) }) { OnThisPhoneBadge() }
                }
            }
            when {
                state is SearchState.Loaded && state.query == current && state.filter == filter -> searchResults(
                    state.results, filter, { tracks, i -> kept(); onPlay(tracks, i) }, { kept(); onAlbum(it) }, { kept(); onArtist(it) }, { kept(); onPlaylist(it) }, onTrackMenu,
                )
                state is SearchState.Failed && state.query == current && state.filter == filter -> item("failed") {
                    Column(Modifier.padding(SitaraSpacing.Gutter), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(stringResource(R.string.search_failed), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
                        PillButton(stringResource(R.string.search_try_again), onRetry)
                    }
                }
                else -> item("searching") { SearchMessage(stringResource(R.string.search_searching)) }
            }
        }
    }
}

private fun LazyListScope.recentSearches(recent: List<String>, onPick: (String) -> Unit, onRemove: (String) -> Unit, onClearAll: () -> Unit, onStart: () -> Unit) {
    if (recent.isEmpty()) { item("recent-empty") { NoRecentSearches(onStart) }; return }
    item("recent-title") {
        SectionHeader(stringResource(R.string.search_recent), Modifier.padding(top = 12.dp), action = { HeaderAction(stringResource(R.string.search_clear_all), onClearAll, description = stringResource(R.string.search_clear_all_description)) })
    }
    items(recent.take(SHOWN_RECENT_SEARCHES), key = { "recent-$it" }) { searched ->
        val colors = MaterialTheme.colorScheme
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = stringResource(R.string.search_search_again)) { onPick(searched) }.padding(start = SitaraSpacing.Gutter, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SitaraIcons.Recent, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Text(searched, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 16.dp))
            IconButton({ onRemove(searched) }) { Icon(SitaraIcons.Close, stringResource(R.string.search_remove_recent, searched), tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
        }
    }
}

@Composable
private fun NoRecentSearches(onStart: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(SitaraRadius.Tile)).background(colors.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
            Icon(SitaraIcons.Recent, null, tint = colors.primary, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.search_empty_title), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(stringResource(R.string.search_empty_description), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            PillButton(stringResource(R.string.search_start), onStart, Modifier.padding(top = 8.dp), primary = false)
        }
    }
}

@Composable
private fun ClearRecentSheet(onConfirm: () -> Unit, onDismiss: () -> Unit) = SitaraSheet(onDismiss) { close ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(R.string.search_clear_title), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(stringResource(R.string.search_clear_description), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(stringResource(R.string.search_clear), { close(onConfirm) })
            PillButton(stringResource(R.string.search_keep_them), { close {} }, primary = false)
        }
    }
}

private fun LazyListScope.moods(moods: MoodsState, onMood: (Mood) -> Unit, onRetry: () -> Unit) = when (moods) {
    MoodsState.Loading -> item("moods-loading", "skeleton") { MoodsSkeleton() }
    MoodsState.Failed -> item("moods-failed") {
        Column(Modifier.padding(top = 12.dp)) {
            SectionHeader(stringResource(R.string.search_moods))
            Text(stringResource(R.string.search_moods_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter))
            PillButton(stringResource(R.string.search_try_again), onRetry, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp))
        }
    }
    is MoodsState.Ready -> moods.sections.forEach { section ->
        item("moods-h-${section.title}") { SectionHeader(section.title, Modifier.padding(top = 12.dp)) }
        items(section.moods.chunked(2), key = { "moods-${section.title}-${it.first().params}" }) { pair ->
            Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { mood -> MoodTile(mood, { onMood(mood) }, Modifier.weight(1f)) }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun MoodTile(mood: Mood, onClick: () -> Unit, modifier: Modifier) {
    val block = mood.colorArgb or OPAQUE
    Box(modifier.height(MOOD_TILE_HEIGHT).clip(RoundedCornerShape(SitaraRadius.Tile)).background(Color(block)).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.BottomStart) {
        Text(mood.title, color = Color(ArtworkPalette.inkOn(block)), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(14.dp))
    }
}

@Composable
private fun MoodsSkeleton() {
    val pulse = rememberPlaceholderPulse()
    val loading = stringResource(R.string.search_moods_loading)
    Column(Modifier.padding(top = 12.dp).clearAndSetSemantics { contentDescription = loading }) {
        PlaceholderBlock(pulse, Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp).size(160.dp, 20.dp))
        repeat(3) {
            Row(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) { PlaceholderBlock(pulse, Modifier.weight(1f).height(MOOD_TILE_HEIGHT), RoundedCornerShape(SitaraRadius.Tile)) }
            }
        }
    }
}

@Composable
private fun Suggestions(suggestions: List<String>, onPick: (String) -> Unit) = LazyRow(
    Modifier.padding(top = 12.dp).testTag("suggestions"), contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    items(suggestions, key = { it }) { suggestion ->
        val colors = MaterialTheme.colorScheme
        val desc = stringResource(R.string.search_search_for, suggestion)
        Row(
            Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape).border(1.dp, colors.outlineVariant, CircleShape)
                .clickable(role = Role.Button) { onPick(suggestion) }.semantics { contentDescription = desc }.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(SitaraIcons.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(16.dp))
            Text(suggestion, style = MaterialTheme.typography.labelLarge, color = colors.onSurface, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

private fun <T> LazyListScope.collectionSection(key: String, @StringRes titleRes: Int, items: List<T>, id: (T) -> String, row: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    item("${key}s-title") { SectionHeader(stringResource(titleRes), modifier = Modifier.padding(top = 20.dp)) }
    items(items, key = { "$key-${id(it)}" }) { row(it) }
}

private fun LazyListScope.searchResults(
    results: SearchResults, filter: SearchFilter, onPlay: (List<Track>, Int) -> Unit,
    onAlbum: (Album) -> Unit, onArtist: (Artist) -> Unit, onPlaylist: (Playlist) -> Unit, onTrackMenu: (Track) -> Unit,
) {
    if (results.isEmpty) {
        item("no-results") {
            SearchMessage(
                stringResource(
                    when (filter) {
                        SearchFilter.SONGS -> R.string.search_no_songs
                        SearchFilter.ALBUMS -> R.string.search_no_albums
                        SearchFilter.ARTISTS -> R.string.search_no_artists
                        SearchFilter.PLAYLISTS -> R.string.search_no_playlists
                    },
                    results.query,
                ),
            )
        }
        return
    }
    if (results.tracks.isNotEmpty()) {
        item("songs-title") { SectionHeader(stringResource(R.string.search_songs), subtitle = pluralStringResource(R.plurals.search_results, results.tracks.size, results.tracks.size), modifier = Modifier.padding(top = 20.dp)) }
        itemsIndexed(results.tracks, key = { _, track -> "song-${track.id}" }) { index, track -> TrackRow(track, { onPlay(results.tracks, index) }, onMore = { onTrackMenu(track) }) }
    }
    val pad = Modifier.padding(horizontal = SitaraSpacing.Gutter)
    collectionSection("album", R.string.search_albums, results.albums, { it.id }) { a -> CollectionRow(a.title, a.byline, a.artwork, { onAlbum(a) }, pad, onLongClick = previewOnLongClick(a.preview())) }
    collectionSection("artist", R.string.search_artists, results.artists, { it.id }) { a -> CollectionRow(a.name, stringResource(R.string.search_artist), a.artwork, { onArtist(a) }, pad, onLongClick = previewOnLongClick(a.preview())) }
    collectionSection("playlist", R.string.search_playlists, results.playlists, { it.id }) { p -> CollectionRow(p.title, p.curator.ifEmpty { stringResource(R.string.search_playlist) }, p.artwork, { onPlaylist(p) }, pad, onLongClick = previewOnLongClick(p.preview())) }
}

@Composable
private fun SearchField(query: String, onQueryChange: (String) -> Unit, onSearch: () -> Unit, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.search_title)
    Row(
        Modifier.padding(horizontal = SitaraSpacing.Gutter).fillMaxWidth().defaultMinSize(minHeight = 56.dp).clip(CircleShape).background(colors.surfaceContainerHigh).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(SitaraIcons.Search, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        BasicTextField(
            query, onQueryChange, singleLine = true, textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface), cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = modifier.weight(1f).padding(vertical = 16.dp).semantics { contentDescription = description }.onPreviewKeyEvent { event ->
                (event.key == Key.Enter || event.key == Key.NumPadEnter).also { if (it && event.type == KeyEventType.KeyUp) onSearch() }
            },
            decorationBox = { input -> Box { if (query.isEmpty()) Text(stringResource(R.string.search_hint), color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge); input() } },
        )
        if (query.isNotEmpty()) GlassIconButton(SitaraIcons.Close, stringResource(R.string.search_clear_search), { onQueryChange("") }) else Spacer(Modifier.width(12.dp))
    }
}

@Composable
private fun SearchMessage(message: String) = Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(SitaraSpacing.Gutter))

@Composable
private fun OnThisPhoneBadge() {
    val primary = MaterialTheme.colorScheme.primary
    Row(Modifier.padding(start = 8.dp).clip(CircleShape).background(primary.copy(alpha = 0.14f)).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(SitaraIcons.Phone, null, tint = primary, modifier = Modifier.size(14.dp))
        Text(stringResource(R.string.search_on_this_phone), style = MaterialTheme.typography.labelSmall, color = primary, maxLines = 1)
    }
}
