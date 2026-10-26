package app.sitara.music

import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A launcher shortcut lands on the right page, even over an open Now Playing or another detail page. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ShortcutNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val source = FakeMusicSource()
    private val library = runBlocking { source.library() }

    @Test
    fun `liked songs opens over Library and back returns to it`() {
        val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1)
        render(detailRequests = requests)

        compose.waitForIdle()
        compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-content").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Liked songs").assertExists()
        compose.onNode(hasText("Library") and isSelected()).assertIsSelected()

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-content").fetchSemanticsNodes().isEmpty() }
        compose.onNode(hasText("Library") and isSelected()).assertIsSelected()
    }

    @Test
    fun `search shortcut selects the Search tab`() {
        render(tabRequests = kotlinx.coroutines.flow.flowOf(Tab.SEARCH))
        compose.onNode(hasText("Search") and isSelected()).assertIsSelected()
    }

    @Test
    fun `a shortcut is not hidden under Now Playing`() {
        val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1)
        render(playerExpanded = true, detailRequests = requests)
        compose.onNodeWithText("Up next").assertExists()

        compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Up next")).fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("Liked songs").assertExists()
    }

    @Test
    fun `a shortcut replaces the detail page already open`() {
        val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1)
        render(initialDetail = DetailRoute.Import, detailRequests = requests)

        compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Liked songs")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Import playlist").assertDoesNotExist()
    }

    private fun render(
        tab: Tab = Tab.HOME,
        playerExpanded: Boolean = false,
        initialDetail: DetailRoute? = null,
        tabRequests: Flow<Tab> = emptyFlow(),
        detailRequests: Flow<DetailRoute> = emptyFlow(),
    ) {
        val saved = sampleSavedLibrary(library)
        compose.setContent {
            SitaraShell(
                settings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true),
                home = sampleHomeFeed(runBlocking { source.home() }, saved),
                library = LibraryState.Ready(saved),
                query = "",
                searchFilter = app.sitara.music.core.model.SearchFilter.SONGS,
                search = SearchState.Idle,
                player = PlayerUiState(track = SampleCatalog.tracks.first()),
                actions = PlayerActions.None,
                details = SampleDetailPages(source),
                onQueryChange = {},
                onSearchFilterChange = {},
                onRetrySearch = {},
                onPlay = { _, _ -> },
                onShuffle = {},
                onSettingsChange = {},
                initialTab = tab,
                initialDetail = initialDetail,
                initialSettingsOpen = false,
                playerExpanded = playerExpanded,
                savedIds = SavedIds(),
                libraryActions = app.sitara.music.feature.library.LibraryActions.None,
                tabRequests = tabRequests,
                detailRequests = detailRequests,
            )
        }
    }
}
