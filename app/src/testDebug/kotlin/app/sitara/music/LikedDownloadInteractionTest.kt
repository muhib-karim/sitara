package app.sitara.music

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings → Downloads → Download liked songs through the shell: the switch writes the setting and the count is a count. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LikedDownloadInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true))
    private val likedIds = Fixtures.downloads.map { it.track.id }.toSet()

    private fun render(liked: Set<String> = likedIds) {
        compose.setContent {
            SitaraShell(
                settings = settings.value,
                home = HomeFeed(),
                library = LibraryState.Loading,
                query = "",
                searchFilter = SearchFilter.SONGS,
                search = SearchState.Idle,
                player = PlayerUiState(),
                actions = PlayerActions.None,
                details = SampleDetailPages(FakeMusicSource()),
                onQueryChange = {},
                onSearchFilterChange = {},
                onRetrySearch = {},
                onPlay = { _, _ -> },
                onShuffle = {},
                onSettingsChange = { settings.value = it },
                initialSettingsOpen = true,
                downloads = Fixtures.downloads,
                savedIds = SavedIds(tracks = liked),
            )
        }
    }

    private fun scrollToLiked() {
        compose.onNodeWithTag("settings-content").performScrollToNode(hasText("Download liked songs"))
    }

    @Test
    fun turningItOnWritesTheSettingAndShowsHowManyLikesAreOffline() {
        render()
        scrollToLiked()
        compose.onNodeWithTag("download-liked").performClick()
        compose.waitForIdle()
        assertEquals(true, settings.value.downloadLikedSongs)
        compose.onNodeWithTag("download-liked-count").assertIsDisplayed().assertTextEquals("Downloaded 1 of 4 liked songs")
    }

    @Test
    fun turningItOffWritesTheSettingAndHidesTheCount() {
        settings.value = settings.value.copy(downloadLikedSongs = true)
        render()
        scrollToLiked()
        compose.onNodeWithTag("download-liked").performClick()
        compose.waitForIdle()
        assertEquals(false, settings.value.downloadLikedSongs)
        assertTrue(compose.onAllNodesWithTag("download-liked-count").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun withNoLikesTheCountSaysSoInsteadOfZero() {
        settings.value = settings.value.copy(downloadLikedSongs = true)
        render(liked = emptySet())
        scrollToLiked()
        compose.onNodeWithTag("download-liked-count").assertTextEquals("No liked songs yet")
    }
}
