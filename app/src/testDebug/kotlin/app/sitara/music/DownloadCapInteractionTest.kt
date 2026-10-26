package app.sitara.music

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings → Downloads → Download cap through the shell: what the sheet says and the setting a choice writes. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DownloadCapInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, downloadCap = DownloadCap.GB2))

    private fun render(cap: DownloadCap = DownloadCap.GB2) {
        settings.value = settings.value.copy(downloadCap = cap)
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
            )
        }
    }

    private fun openCap() {
        compose.onNodeWithTag("settings-content").performScrollToNode(hasText("Storage used"))
        compose.onNodeWithTag("download-storage").performClick()
    }

    @Test fun theSheetNamesWhatIsUsedAndTheCap() {
        render()
        openCap()
        compose.onNodeWithTag("download-cap-used").assertTextEquals("Used 8.5 MB of 2 GB · 4 songs")
        compose.onNodeWithTag("download-cap-description").assertTextEquals("When the cap is reached, the oldest downloads are removed first.")
        compose.onNodeWithTag("download-cap-keep").assertTextEquals("The song playing now stays downloaded.")
    }

    @Test fun choosingTwoGigabytesWritesTheSetting() {
        render(cap = DownloadCap.OFF)
        openCap()
        compose.onNodeWithText("2 GB").performClick()
        compose.waitForIdle()
        assertEquals(DownloadCap.GB2, settings.value.downloadCap)
        compose.onNodeWithText("Cap: 2 GB").assertIsDisplayed()
    }

    @Test fun everyChoiceIsNamedAndSelectableForTalkBack() {
        render()
        openCap()
        DownloadCap.entries.forEach { cap ->
            val label = if (cap.bytes == null) "No cap" else "${cap.bytes!! / 1_000_000_000L} GB"
            compose.onNode(hasText(label) and isSelectable()).assertIsDisplayed()
        }
    }
}
