package app.sitara.music.feature.search

import app.cash.turbine.test
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SearchLandingTest {
    @Test fun aSearchGoesFirstTidiedAndReplacesTheSameSearchInAnyCase() { val recent = listOf("jazz piano", "Lo-fi", "ambient"); assertEquals(listOf("lo-fi beats", "jazz piano", "Lo-fi", "ambient"), recent.withRecentSearch("  lo-fi \n beats ")); assertEquals(listOf("LO-FI", "jazz piano", "ambient"), recent.withRecentSearch("LO-FI")) }
    @Test fun recentSearchesKeepTheNewestTwenty() { val after = (1..20).map { "song $it" }.withRecentSearch("new"); assertEquals(20, after.size); assertEquals("new", after.first()); assertEquals("song 19", after.last()) }
    @Test fun aBlankSearchIsNotKept() = assertEquals(listOf("jazz"), listOf("jazz").withRecentSearch("   "))
    @Test fun typingAsksForSuggestionsOnceTheQuerySettlesAndLeavesOutWhatIsTyped() = runTest { val queries = MutableStateFlow(""); val asked = mutableListOf<String>(); searchSuggestions(queries, debounceMs = 200, recent = { emptyList() }) { q -> asked += q; listOf("lofi", "lofi girl", "Lofi hip hop") }.test { assertEquals(emptyList<String>(), awaitItem()); queries.value = "lo"; advanceTimeBy(100); runCurrent(); queries.value = "lofi "; assertEquals(listOf("lofi girl", "Lofi hip hop"), awaitItem()); assertEquals(listOf("lofi"), asked) } }
    @Test fun whenSuggestionsFailTheMatchingRecentSearchesStandIn() = runTest { val queries = MutableStateFlow(""); searchSuggestions(queries, debounceMs = 200, recent = { listOf("Lofi beats", "jazz", "lofi") }) { throw IOException("refused") }.test { assertEquals(emptyList<String>(), awaitItem()); queries.value = "lof"; assertEquals(listOf("Lofi beats", "lofi"), awaitItem()) } }
    @Test fun clearingTheQueryClearsTheSuggestionsAtOnce() = runTest { val queries = MutableStateFlow("lofi"); searchSuggestions(queries, debounceMs = 200, recent = { emptyList() }) { listOf("lofi girl") }.test { assertEquals(listOf("lofi girl"), awaitItem()); queries.value = ""; assertEquals(emptyList<String>(), awaitItem()) } }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SearchStatesTest {
    @Test fun typingSearchesOnceForTheSettledTrimmedQuery() = runTest { val queries = MutableStateFlow(""); val searched = mutableListOf<String>(); searchStates(queries, emptyFlow(), debounceMs = 300) { query, _ -> searched += query; SearchResults.empty(query) }.test { assertEquals(SearchState.Idle, awaitItem()); queries.value = "n"; advanceTimeBy(100); runCurrent(); queries.value = "night "; assertEquals(SearchState.Loading("night"), awaitItem()); assertEquals(SearchState.Loaded("night", SearchResults.empty("night")), awaitItem()); assertEquals(listOf("night"), searched) } }
    @Test fun failureOffersRetryWhichRunsTheSameQueryAgain() = runTest { val retries = MutableSharedFlow<Unit>(extraBufferCapacity = 1); var attempts = 0; searchStates(MutableStateFlow("lofi"), retries, debounceMs = 300) { query, _ -> attempts++; if (attempts == 1) throw IOException("offline"); SearchResults.empty(query) }.test { assertEquals(SearchState.Loading("lofi"), awaitItem()); assertEquals(SearchState.Failed("lofi"), awaitItem()); retries.emit(Unit); assertEquals(SearchState.Loading("lofi"), awaitItem()); assertEquals(SearchState.Loaded("lofi", SearchResults.empty("lofi")), awaitItem()); assertEquals(2, attempts) } }
    @Test fun aNewQueryCancelsTheSearchItReplaces() = runTest { val queries = MutableStateFlow("a"); searchStates(queries, emptyFlow(), debounceMs = 300) { query, _ -> delay(1_000); SearchResults.empty(query) }.test { assertEquals(SearchState.Loading("a"), awaitItem()); queries.value = "ab"; assertEquals(SearchState.Loading("ab"), awaitItem()); assertEquals(SearchState.Loaded("ab", SearchResults.empty("ab")), awaitItem()) } }
    @Test fun clearingTheQueryGoesIdleWithoutWaiting() = runTest { val queries = MutableStateFlow("jazz"); searchStates(queries, emptyFlow(), debounceMs = 300) { query, _ -> SearchResults.empty(query) }.test { assertEquals(SearchState.Loading("jazz"), awaitItem()); assertEquals(SearchState.Loaded("jazz", SearchResults.empty("jazz")), awaitItem()); val clearedAt = currentTime; queries.value = ""; assertEquals(SearchState.Idle, awaitItem()); assertEquals(clearedAt, currentTime) } }
    @Test fun changingTheFilterSearchesTheSameQueryAtOnceWithThatFilter() = runTest { val filters = MutableStateFlow(SearchFilter.SONGS); val searched = mutableListOf<Pair<String, SearchFilter>>(); searchStates(MutableStateFlow("xefer"), emptyFlow(), debounceMs = 300, filters) { query, filter -> searched += query to filter; SearchResults.empty(query) }.test { assertEquals(SearchState.Loading("xefer"), awaitItem()); assertEquals(SearchState.Loaded("xefer", SearchResults.empty("xefer")), awaitItem()); val switchedAt = currentTime; filters.value = SearchFilter.ARTISTS; assertEquals(SearchState.Loading("xefer", SearchFilter.ARTISTS), awaitItem()); assertEquals(SearchState.Loaded("xefer", SearchResults.empty("xefer"), SearchFilter.ARTISTS), awaitItem()); assertEquals(switchedAt, currentTime); assertEquals(listOf("xefer" to SearchFilter.SONGS, "xefer" to SearchFilter.ARTISTS), searched) } }
}
