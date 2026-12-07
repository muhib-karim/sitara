package app.sitara.music

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import app.sitara.music.source.lyrics.LyricsTransliterator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Verifies Sitara v2.0 flagship UI upgrades: adaptive rail, waveform scrubber, ambient canvas, Romanisation and Connect settings. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class FlagshipExperienceTest {
    @get:Rule val compose = createComposeRule()

    private val source = FakeMusicSource()
    private val track = SampleCatalog.tracks.first()
    private val sampleLyrics = runBlocking { source.lyrics(track)!! }

    private fun render(
        settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, dynamicColor = false),
        onSettingsChange: (SitaraSettings) -> Unit = {},
        player: PlayerUiState = PlayerUiState(
            track = track,
            isPlaying = true,
            positionMs = 15_300,
            durationMs = track.durationMs,
            lyrics = LyricsState.Found(sampleLyrics.copy(source = "LRCLIB")),
            lyricsSources = listOf("LRCLIB"),
        ),
        actions: PlayerActions = PlayerActions.None,
        expanded: Boolean = false,
        page: Int = 0,
        settingsOpen: Boolean = false,
        connectStatus: ConnectStatus = ConnectStatus.Off,
    ) {
        compose.setContent {
            SitaraShell(
                settings = settings,
                home = HomeFeed(),
                library = LibraryState.Loading,
                query = "",
                searchFilter = SearchFilter.SONGS,
                search = SearchState.Idle,
                player = player,
                actions = actions,
                details = SampleDetailPages(source),
                onQueryChange = {},
                onSearchFilterChange = {},
                onRetrySearch = {},
                onPlay = { _, _ -> },
                onShuffle = {},
                onSettingsChange = onSettingsChange,
                initialSettingsOpen = settingsOpen,
                playerExpanded = expanded,
                playerPage = page,
                greetingText = "Good evening",
                connectStatus = connectStatus,
            )
        }
    }

    @Test
    fun portraitPhoneKeepsBottomDockWithoutNavigationRail() {
        render()
        compose.onNodeWithTag("navigation-rail").assertDoesNotExist()
        compose.onNodeWithTag("playback-dock").assertIsDisplayed()
        compose.onNodeWithText("Home").assertIsSelected()
    }

    @Test
    @Config(qualifiers = "w840dp-h1000dp-xxhdpi")
    fun tabletLayoutSwitchesToFloatingGlassNavigationRailAndMiniPlayerPill() {
        render()
        compose.onNodeWithTag("navigation-rail").assertIsDisplayed()
        compose.onNodeWithTag("playback-dock").assertIsDisplayed()
        compose.onNodeWithText("Home").assertIsSelected()

        compose.onNodeWithText("Settings").performClick()
        compose.onNodeWithText("Appearance").assertIsDisplayed()

        compose.onNodeWithContentDescription("Open player").performClick()
        compose.onNodeWithContentDescription("Collapse player").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w840dp-h1000dp-xxhdpi")
    fun tabletLayoutWithoutTrackKeepsRailAndHidesMiniPlayerPill() {
        render(player = PlayerUiState())
        compose.onNodeWithTag("navigation-rail").assertIsDisplayed()
        compose.onNodeWithTag("playback-dock").assertDoesNotExist()
    }

    @Test
    fun waveformScrubberSeeksThroughAccessibleSliderAndDisablesOnFailure() {
        var seekMs = -1L
        render(
            expanded = true,
            player = PlayerUiState(
                track = track,
                isPlaying = true,
                positionMs = 10_000,
                durationMs = 100_000,
                waveformScrubber = true,
                ambientCanvas = true,
            ),
            actions = object : PlayerActions by PlayerActions.None {
                override fun seekTo(positionMs: Long) { seekMs = positionMs }
            },
        )
        compose.onNodeWithTag("waveform-scrubber").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seek").performSemanticsAction(SemanticsActions.SetProgress) { it(0.4f) }
        assertEquals(40_000L, seekMs)
    }

    @Test
    fun waveformScrubberIsDisabledWhenTrackFailed() {
        render(
            expanded = true,
            player = PlayerUiState(track = track, durationMs = 100_000, failed = true, waveformScrubber = true),
        )
        compose.onNodeWithTag("waveform-scrubber").assertIsDisplayed()
        compose.onNodeWithContentDescription("Seek").assertIsNotEnabled()
    }

    @Test
    fun englishLyricsHideRomanizeToggle() {
        render(expanded = true, page = 1)
        compose.onNodeWithTag("romanize-toggle").assertDoesNotExist()
    }

    @Test
    fun nonLatinLyricsShowRomanizeToggleAndRenderPhoneticLineWhenEnabled() {
        val banglaLine = "আমার সোনার বাংলা"
        val expectedRomanised = LyricsTransliterator.transliterateLine(banglaLine)
        assertNotNull(expectedRomanised)

        var toggled = 0
        val banglaLyrics = Lyrics(
            lines = listOf(LyricsLine(0L, 10_000L, banglaLine)),
            synced = true,
            source = "LRCLIB",
        )
        render(
            expanded = true,
            page = 1,
            player = PlayerUiState(
                track = track,
                isPlaying = true,
                positionMs = 2_000L,
                durationMs = track.durationMs,
                lyrics = LyricsState.Found(banglaLyrics),
                lyricsSources = listOf("LRCLIB"),
                showTransliteration = true,
            ),
            actions = object : PlayerActions by PlayerActions.None {
                override fun toggleTransliteration() { toggled++ }
            },
        )
        compose.onNodeWithTag("romanize-toggle").assertIsDisplayed().performClick()
        assertEquals(1, toggled)
        compose.onNodeWithText(expectedRomanised!!, useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun settingsExperienceAndConnectSectionsToggleAndShowLanInfo() {
        val current = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, dynamicColor = false))
        compose.setContent {
            SitaraShell(
                settings = current.value,
                home = HomeFeed(),
                library = LibraryState.Loading,
                query = "",
                searchFilter = SearchFilter.SONGS,
                search = SearchState.Idle,
                player = PlayerUiState(),
                actions = PlayerActions.None,
                details = SampleDetailPages(source),
                onQueryChange = {},
                onSearchFilterChange = {},
                onRetrySearch = {},
                onPlay = { _, _ -> },
                onShuffle = {},
                onSettingsChange = { current.value = it },
                initialSettingsOpen = true,
                connectStatus = ConnectStatus.Running("http://192.168.1.20:7331", "482910"),
            )
        }

        val list = compose.onNodeWithTag("settings-content")
        list.performScrollToKey("experience")
        compose.onNodeWithTag("setting-ambient-canvas").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("setting-waveform-scrubber").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("setting-transliterate-lyrics").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()

        assertFalse(current.value.ambientCanvas)
        assertFalse(current.value.waveformScrubber)
        assertTrue(current.value.showTransliteration)

        list.performScrollToKey("connect")
        compose.onNodeWithTag("setting-lan-connect").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(current.value.lanConnectEnabled)

        list.performScrollToNode(hasText("482910", substring = true))
        compose.onNodeWithTag("lan-connect-status").assertIsDisplayed()
    }
}
