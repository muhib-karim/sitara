package app.sitara.music

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings → Appearance → Language (Android 13 and later): picking a language does not leave its sheet to come back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LanguageSettingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    // The language change recreates the screens straight away; the sheet used to be saved as open while it slid away,
    // so it opened again in the new language.
    @Test fun pickingALanguageDoesNotReopenItsSheetAfterTheScreensAreRecreated() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            SitaraShell(
                settings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true),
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
                onSettingsChange = {},
                initialSettingsOpen = true,
            )
        }
        compose.onNodeWithTag("settings-content").performScrollToNode(hasText("Language"))
        compose.onNodeWithText("Language").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        // Frozen, as the recreation comes before any slide-away could finish.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("বাংলা").performSemanticsAction(SemanticsActions.OnClick)
        restoration.emulateSavedInstanceStateRestore()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("English").assertDoesNotExist()
    }
}
