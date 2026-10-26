package app.sitara.music

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** The song info sheet through the shell: what it knows, what it leaves out, and how it is reached. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SongInfoInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val localSong = Track(
        "local:content://music/voice-note", "Voice Note", "Orchid Lane", "", 42_000,
        Artwork(listOf(0xFF5B6CFF.toInt())), artistId = null,
    )

    private val saved = SavedLibrary(
        liked = Fixtures.album.tracks + localSong,
        recent = emptyList(),
        playlists = emptyList(),
        albums = emptyList(),
        artists = emptyList(),
        counts = listOf(PlayCount("fixture0004", Fixtures.album.artistId, lastPlayedAt = 1_700_000_000_000, plays = 9)),
    )

    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, libraryLayout = LibraryLayout.LIST))

    private fun render() {
        compose.setContent {
            SitaraShell(
                settings = settings.value,
                home = HomeFeed(),
                library = LibraryState.Ready(saved),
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
                initialTab = Tab.LIBRARY,
                downloads = Fixtures.downloads,
                playCounts = saved.counts,
                formats = mapOf("fixture0004" to StreamFormat("opus", 160)),
            )
        }
    }

    private fun openSong(title: String) {
        compose.onNode(hasText("Songs") and isSelectable()).performClick()
        compose.onNodeWithTag("library-content").performScrollToNode(hasText(title))
        compose.onNodeWithContentDescription("More options for $title").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("song-info").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun shows(tag: String, vararg text: String) {
        val row = compose.onNodeWithTag("song-info-$tag").assertIsDisplayed()
        text.forEach { row.assertTextContains(it) }
    }

    @Test fun theSheetShowsTheDownloadedSongsFacts() {
        render()
        openSong("Monsoon Letters")
        compose.onNodeWithTag("song-info-sheet").assertIsDisplayed()
        shows("album", "Paper Lanterns")
        shows("source", "YouTube Music")
        shows("format", "opus · 160 kbps")
        shows("size", "6.2 MB")
        shows("plays", "9 plays")
        compose.onNodeWithTag("song-info-last-played").assertIsDisplayed()
    }

    @Test fun factsTheAppDoesNotKnowAreLeftOut() {
        render()
        openSong("Slow Comet")
        compose.onNodeWithTag("song-info-sheet").assertIsDisplayed()
        shows("source", "YouTube Music")
        shows("plays", "Not played yet")
        compose.onNodeWithTag("song-info-format").assertDoesNotExist()
        compose.onNodeWithTag("song-info-size").assertDoesNotExist()
        compose.onNodeWithTag("song-info-last-played").assertDoesNotExist()
    }

    @Test fun aSongOnThePhoneSaysWhereItPlaysFrom() {
        render()
        openSong("Voice Note")
        shows("source", "On this phone")
        compose.onNodeWithText("YouTube Music").assertDoesNotExist()
    }

    @Test fun theInfoRowIsAButtonForTalkBack() {
        render()
        compose.onNode(hasText("Songs") and isSelectable()).performClick()
        compose.onNodeWithTag("library-content").performScrollToNode(hasText("Monsoon Letters"))
        compose.onNodeWithContentDescription("More options for Monsoon Letters").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("song-info").performScrollTo().assertIsDisplayed().assertHasClickAction().assertTextContains("Song info")
    }

    @Test fun backClosesTheSheet() {
        render()
        openSong("Monsoon Letters")
        compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }
        compose.waitForIdle()
        compose.onNodeWithTag("song-info-sheet").assertDoesNotExist()
    }
}
