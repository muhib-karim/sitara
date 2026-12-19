package app.sitara.music

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LocalFolder
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.localTrackId
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.OnlineHome
import app.sitara.music.feature.home.TrendingState
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalActions
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.MoodsState
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import java.time.ZoneOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BrowseInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val opensArtist = SemanticsMatcher("opens the artist") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open artist" }
    private val source = FakeMusicSource(); private val library = runBlocking { source.library() }; private val chart = runBlocking { source.trending() }; private val homePage = runBlocking { source.home() }

    private fun render(tab: Tab = Tab.HOME, fontScale: Float = 1f, onPlay: (List<Track>, Int) -> Unit = { _, _ -> }, onQuery: (String) -> Unit = {}, onSettings: (SitaraSettings) -> Unit = {}, saved: LibraryState = LibraryState.Ready(sampleSavedLibrary(library)), savedIds: SavedIds = SavedIds(), libraryActions: LibraryActions = LibraryActions.None, actions: PlayerActions = PlayerActions.None, initialQuery: String = "", search: SearchState = SearchState.Idle, onRetrySearch: () -> Unit = {}, details: DetailPages = SampleDetailPages(source), onShuffle: (List<Track>) -> Unit = {}, onFilter: (SearchFilter) -> Unit = {}, initialDetail: DetailRoute? = null, home: HomeFeed = sampleHomeFeed(homePage, (saved as? LibraryState.Ready)?.library ?: sampleSavedLibrary(library)), homeActions: HomeActions = HomeActions.None, downloads: List<SongDownload> = emptyList(), onRemoveAllDownloads: () -> Unit = {}): StateRestorationTester {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            var settings by remember { mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true)) }
            var query by remember { mutableStateOf(initialQuery) }; var filter by remember { mutableStateOf(SearchFilter.SONGS) }
            ScaledContent(fontScale) { TestShell(settings, home, saved, query, filter, search, PlayerUiState(track = SampleCatalog.tracks.first()), actions, details, { query = it; onQuery(it) }, { filter = it; onFilter(it) }, onRetrySearch, onPlay, onShuffle, { settings = it; onSettings(it) }, tab, initialDetail, savedIds = savedIds, playlists = (saved as? LibraryState.Ready)?.library?.playlists.orEmpty(), libraryActions = libraryActions, homeActions = homeActions, downloads = downloads, onRemoveAllDownloads = onRemoveAllDownloads) }
        }
        return restoration
    }

    @Test fun libraryOpensLikedSongsPlaylistsAndAlbums() {
        var queue = emptyList<Track>(); render(Tab.LIBRARY, onPlay = { tracks, _ -> queue = tracks })
        compose.onNodeWithText("Liked songs").performClick(); val liked = library.likedTracks.first(); compose.onNodeWithContentDescription("${liked.title} by ${liked.artist}").performClick(); assertEquals(library.likedTracks, queue); compose.onNodeWithContentDescription("Back").performClick()
        compose.scrollText("library-content", library.playlists.first().title); compose.onAllNodesWithText(library.playlists.first().title).onFirst().clickAction(); compose.onNodeWithText("Your playlist").assertIsDisplayed(); compose.onNodeWithContentDescription("Back").performClick()
        val album = library.albums.first(); compose.tabChip("Albums").clickAction(); compose.scrollText("library-content", album.title); compose.onNodeWithText(album.title).clickAction(); compose.onNodeWithText("Play all").performClick(); assertEquals(album.tracks, queue)
    }
    @Test fun emptyLibraryOffersOneWayToStart() { render(Tab.LIBRARY, saved = LibraryState.Ready(SavedLibrary(emptyList(), emptyList(), emptyList(), emptyList(), emptyList()))); compose.onNodeWithText("Your library starts here").assertIsDisplayed(); compose.onNodeWithText("Find music").performClick(); compose.onNodeWithContentDescription("Search").assertIsDisplayed() }
    @Test fun newPlaylistIsNamedBeforeItIsCreated() { val created = mutableListOf<String>(); render(Tab.LIBRARY, libraryActions = object : LibraryActions by LibraryActions.None { override fun createPlaylist(name: String, tracks: List<Track>) { created += name } }); compose.onNodeWithText("New playlist").performClick(); compose.onNodeWithText("Create").assertDoesNotExist(); compose.onNode(hasSetTextAction()).setTextUnfocused("  Road trip "); compose.onNodeWithText("Create").performClick(); assertEquals(listOf("Road trip"), created) }
    @Test fun songMenuQueuesAndAddsToAPlaylist() {
        val queued = mutableListOf<Track>(); val added = mutableListOf<Pair<PlaylistSummary, Track>>(); val playlist = library.playlists.first()
        render(initialDetail = DetailRoute.Playlist(playlist.id), actions = object : PlayerActions by PlayerActions.None { override fun addToQueue(track: Track) { queued += track } }, libraryActions = object : LibraryActions by LibraryActions.None { override fun addToPlaylist(playlist: PlaylistSummary, track: Track) { added += playlist to track } })
        val track = playlist.tracks.first(); compose.onNodeWithContentDescription("More options for ${track.title}").performClick(); compose.onNodeWithText("Add to queue").performClick(); assertEquals(listOf(track), queued)
        compose.onNodeWithContentDescription("More options for ${track.title}").performClick(); compose.onNodeWithText("Add to playlist").performClick(); val target = sampleSavedLibrary(library).playlists[1]; compose.onNode(hasText(target.name) and hasAnyAncestor(hasTestTag("playlist-picker"))).performClick(); assertEquals(listOf(target to track), added)
    }
    @Test fun songMenuDownloadsCancelsAndRemoves() {
        val calls = mutableListOf<String>(); val (downloading, waiting, failed, downloaded) = Fixtures.downloads.map { it.track }; val fresh = Fixtures.playlist.tracks.last()
        render(initialDetail = DetailRoute.Playlist(Fixtures.playlist.id), details = FixedPage(DetailState.PlaylistReady(Fixtures.playlist)), savedIds = SavedIds(downloads = Fixtures.downloadStates), libraryActions = object : LibraryActions by LibraryActions.None { override fun download(tracks: List<Track>) { calls += "download ${tracks.joinToString { it.id }}" }; override fun removeDownload(trackId: String) { calls += "remove $trackId" } })
        fun menu(track: Track, action: String) { compose.onNodeWithTag("detail-content").performScrollToNode(hasContentDescription("More options for ${track.title}")); compose.onNodeWithContentDescription("More options for ${track.title}").clickAction(); compose.onNodeWithText(action).performClick() }
        menu(fresh, "Download"); menu(failed, "Download"); menu(downloading, "Cancel download"); menu(waiting, "Cancel download"); menu(downloaded, "Remove download")
        assertEquals(listOf("download ${fresh.id}", "download ${failed.id}", "remove ${downloading.id}", "remove ${waiting.id}", "remove ${downloaded.id}"), calls)
    }
    @Test fun downloadAllOffersOnlyWhatIsMissingAndBadgesDownloadedSongs() {
        val asked = mutableListOf<List<Track>>(); val album = Fixtures.album; val actions = object : LibraryActions by LibraryActions.None { override fun download(tracks: List<Track>) { asked += tracks } }; var ids by mutableStateOf(SavedIds(downloads = Fixtures.downloadStates))
        compose.setContent { TestShell(details = FixedPage(DetailState.AlbumReady(album)), initialDetail = DetailRoute.Album(album.id), savedIds = ids, libraryActions = actions) }
        compose.onAllNodesWithContentDescription("Downloaded").assertCountEquals(1); compose.onNodeWithText("Download all").performClick(); assertEquals(listOf(album.tracks), asked)
        ids = SavedIds(downloads = album.tracks.associate { it.id to DownloadState.DOWNLOADED }); compose.onNodeWithText("Download all").assertDoesNotExist(); compose.onAllNodesWithContentDescription("Downloaded").assertCountEquals(album.tracks.size)
    }
    @Test fun libraryDownloadsShowProgressAndCancelDeleteOrRetry() {
        val calls = mutableListOf<String>(); val (downloading, waiting, failed, downloaded) = Fixtures.downloads.map { it.track }; var queue = emptyList<Track>()
        render(Tab.LIBRARY, onPlay = { tracks, _ -> queue = tracks }, downloads = Fixtures.downloads, libraryActions = object : LibraryActions by LibraryActions.None { override fun download(tracks: List<Track>) { calls += "download ${tracks.joinToString { it.id }}" }; override fun removeDownload(trackId: String) { calls += "remove $trackId" } })
        compose.tabChip("Downloads").clickAction(); val list = compose.onNodeWithTag("library-content"); list.performScrollToNode(hasText("4 songs · 8.5 MB")); list.performScrollToKey("download-${downloaded.id}")
        compose.onNodeWithText("42%").assertIsDisplayed(); compose.onNodeWithText("Waiting for Wi-Fi").assertIsDisplayed(); compose.onNodeWithText("Failed").assertIsDisplayed(); compose.onNodeWithText("6.2 MB").assertIsDisplayed()
        compose.onNodeWithContentDescription("Cancel the download of ${downloading.title}").clickAction(); compose.onNodeWithContentDescription("Cancel the download of ${waiting.title}").clickAction(); compose.onNodeWithContentDescription("Download ${failed.title} again").clickAction(); compose.onNodeWithContentDescription("Remove ${failed.title} from downloads").clickAction(); compose.onNodeWithContentDescription("Delete the download of ${downloaded.title}").clickAction()
        assertEquals(listOf("remove ${downloading.id}", "remove ${waiting.id}", "download ${failed.id}", "remove ${failed.id}", "remove ${downloaded.id}"), calls)
        compose.onNodeWithContentDescription("${downloaded.title} by ${downloaded.artist}").clickAction(); assertEquals(Fixtures.downloads.map { it.track }, queue)
    }
    @Test fun settingsShowStorageAndAskBeforeRemovingEveryDownload() {
        var removals = 0; var changed: SitaraSettings? = null; render(Tab.SETTINGS, downloads = Fixtures.downloads, onRemoveAllDownloads = { removals++ }, onSettings = { changed = it })
        compose.scrollText("settings-content", "Download on Wi-Fi only"); compose.onNodeWithText("Download on Wi-Fi only").clickAction(); assertEquals(false, changed?.downloadOnWifiOnly)
        compose.scrollText("settings-content", "4 songs · 8.5 MB"); compose.onNodeWithText("Remove all").clickAction(); compose.scrollText("settings-content", "Keep"); compose.onNodeWithText("Keep").clickAction(); assertEquals("keeping cancels", 0, removals)
        compose.onNodeWithText("Remove all").clickAction(); compose.scrollText("settings-content", "Remove all downloads"); compose.onNodeWithText("Remove all downloads").clickAction(); assertEquals(1, removals)
    }
    @Test fun soundSettingsSetNormalisationSkipSilenceAndCrossfade() {
        var changed = SitaraSettings(); render(Tab.SETTINGS, onSettings = { changed = it })
        compose.scrollText("settings-content", "Normalise loudness"); compose.onNodeWithText("Normalise loudness").clickAction(); assertEquals(false, changed.normalisation)
        compose.scrollText("settings-content", "Skip silence"); compose.onNodeWithText("Skip silence").clickAction(); assertEquals("off by default, so a tap turns it on", true, changed.skipSilence)
        compose.onNodeWithTag("settings-content").performScrollToNode(hasContentDescription("Crossfade")); compose.onNodeWithContentDescription("Crossfade").performSemanticsAction(SemanticsActions.SetProgress) { it(6f) }; assertEquals(6, changed.crossfadeSeconds); compose.onNodeWithText("6 s").assertIsDisplayed()
    }
    @Test fun albumSaveButtonShowsAndTogglesItsLibraryState() { val album = library.albums.first(); val saves = mutableListOf<Boolean>(); render(initialDetail = DetailRoute.Album(album.id), savedIds = SavedIds(albums = setOf(album.id)), libraryActions = object : LibraryActions by LibraryActions.None { override fun setSaved(album: Album, saved: Boolean) { saves += saved } }); compose.onNodeWithText("Saved").performClick(); assertEquals(listOf(false), saves) }
    @Test fun repeatedPlaylistRowsPlayTheChosenOccurrenceAndRemoveOnlyThatOccurrence() {
        val first = library.playlists.first().tracks.first(); val second = library.playlists.first().tracks.last(); val tracks = listOf(first, second, first); var played = -1; val removals = mutableListOf<String>()
        val detail = MutableStateFlow<DetailState>(DetailState.UserPlaylistReady(UserPlaylist(1, "Repeated", tracks, listOf(11, 22, 33))))
        render(initialDetail = DetailRoute.UserPlaylist(1), details = object : DetailPages by SampleDetailPages(source) { override fun state(route: DetailRoute) = detail }, onPlay = { queue, index -> assertEquals(tracks, queue); played = index }, libraryActions = object : LibraryActions by LibraryActions.None { override fun removePlaylistEntry(id: Long, entryId: Long) { removals += entryId.toString() } })
        compose.onNodeWithTag("detail-content").performScrollToIndex(4); compose.onAllNodesWithContentDescription("${first.title} by ${first.artist}").onLast().clickAction(); assertEquals(2, played)
        compose.onAllNodesWithContentDescription("Remove ${first.title} from this playlist").onLast().clickAction(); compose.onNodeWithContentDescription("Remove ${second.title} from this playlist").clickAction(); assertEquals(listOf("33", "22"), removals)
    }
    @Test fun ownPlaylistReordersRemovesRenamesAndDeletes() {
        val calls = mutableListOf<String>(); val (first, second) = library.playlists.first().tracks
        render(initialDetail = DetailRoute.UserPlaylist(1), libraryActions = object : LibraryActions by LibraryActions.None { override fun movePlaylistEntry(id: Long, from: Int, to: Int) { calls += "move $id $from $to" }; override fun removePlaylistEntry(id: Long, entryId: Long) { calls += "remove $id $entryId" }; override fun renamePlaylist(id: Long, name: String) { calls += "rename $id $name" }; override fun deletePlaylist(id: Long) { calls += "delete $id" } })
        compose.onNodeWithContentDescription("${first.title} by ${first.artist}").performCustomAction("Move down"); compose.onNodeWithContentDescription("Remove ${second.title} from this playlist").performClick()
        compose.onNodeWithText("Rename").performClick(); compose.onNode(hasSetTextAction()).setTextUnfocused("Evening"); compose.onNodeWithText("Save").performClick(); compose.onNodeWithText("Delete").performClick(); compose.onNodeWithText("Delete playlist").performClick()
        assertEquals(listOf("move 1 0 1", "remove 1 1", "rename 1 Evening", "delete 1"), calls); compose.onNodeWithTag("home-content").assertExists()
    }
    @Test fun detailBackStackSurvivesRestorationAndUnwindsInOrder() { val album = library.albums.first(); val restoration = render(Tab.LIBRARY, initialDetail = DetailRoute.Album(album.id)); compose.onNode(hasText(album.artist) and opensArtist).performClick(); compose.onNodeWithText("Top songs").assertIsDisplayed(); restoration.emulateSavedInstanceStateRestore(); compose.onNodeWithText("Top songs").assertIsDisplayed(); compose.onNodeWithContentDescription("Back").performClick(); compose.onNodeWithText("Play all").assertIsDisplayed(); compose.onNodeWithText(album.title).assertIsDisplayed(); compose.onNodeWithContentDescription("Back").performClick(); compose.onNodeWithTag("library-content").assertExists() }
    @Test fun playlistPagePlaysFromATappedRowAndShuffles() { val playlist = library.playlists.first(); var queue = emptyList<Track>(); var index = -1; var shuffled = emptyList<Track>(); render(initialDetail = DetailRoute.Playlist(playlist.id), onPlay = { tracks, selected -> queue = tracks; index = selected }, onShuffle = { shuffled = it }); val second = playlist.tracks[1]; compose.onNodeWithContentDescription("${second.title} by ${second.artist}").performClick(); assertEquals(playlist.tracks, queue); assertEquals(1, index); compose.onNodeWithText("Shuffle").performClick(); assertEquals(playlist.tracks, shuffled) }
    @Test fun failedPageRetriesItsOwnRoute() { val route = DetailRoute.Artist("UCabcdefghijklmnopqrstuv"); val retried = mutableListOf<DetailRoute>(); val failing = object : DetailPages { override fun state(route: DetailRoute) = MutableStateFlow<DetailState>(DetailState.Failed); override fun moodPage(route: DetailRoute.Mood) = MutableStateFlow<FeedState>(FeedState.Failed); override fun stats(range: StatsRange) = MutableStateFlow<StatsState>(StatsState.Failed); override fun retry(route: DetailRoute) { retried += route } }; render(details = failing, initialDetail = route); compose.onNodeWithText("Try again").performClick(); assertEquals(listOf(route), retried) }
    @Test fun failedMoodPageSaysWhichAndRetriesItself() { val route = DetailRoute.Mood("sample:mood:Jazz", "Jazz"); val retried = mutableListOf<DetailRoute>(); val failing = object : DetailPages { override fun state(route: DetailRoute) = MutableStateFlow<DetailState>(DetailState.Failed); override fun moodPage(route: DetailRoute.Mood) = MutableStateFlow<FeedState>(FeedState.Failed); override fun stats(range: StatsRange) = MutableStateFlow<StatsState>(StatsState.Failed); override fun retry(route: DetailRoute) { retried += route } }; render(details = failing, initialDetail = route); compose.onNodeWithText("Jazz didn’t load. Check your connection, then try again.").assertIsDisplayed(); compose.onNodeWithText("Try again").performClick(); assertEquals(listOf<DetailRoute>(route), retried) }
    @Test fun searchFiltersSwitchTheResultKindAndOpenPages() { val filters = mutableListOf<SearchFilter>(); val playlist = library.playlists.first(); render(Tab.SEARCH, initialQuery = "night", onFilter = { filters += it }, search = SearchState.Loaded("night", SearchResults.empty("night").copy(playlists = listOf(playlist)), SearchFilter.PLAYLISTS)); compose.onNodeWithText("Searching…").assertIsDisplayed(); compose.onNodeWithText("Playlists").performClick(); assertEquals(listOf(SearchFilter.PLAYLISTS), filters); compose.tabChip("Playlists").assertIsSelected(); compose.onNodeWithText(playlist.title).performClick(); compose.onNodeWithText("Play all").assertIsDisplayed() }
    @Test fun quickPickSecondPageUsesTheOriginalQueueIndex() { var index = -1; var queue = emptyList<Track>(); render(onPlay = { tracks, selected -> queue = tracks; index = selected }); compose.onNodeWithTag("quick-picks").performTouchInput { swipeLeft(startX = right * 0.75f, endX = right * 0.15f) }; val picks = SampleCatalog.tracks; compose.onNodeWithContentDescription("${picks[4].title} by ${picks[4].artist}").performClick(); assertEquals(picks, queue); assertEquals(4, index) }
    @Test fun failedSearchOffersRetry() { var retries = 0; render(Tab.SEARCH, initialQuery = "lofi", search = SearchState.Failed("lofi"), onRetrySearch = { retries++ }); compose.onNodeWithText("Try again").performClick(); assertEquals(1, retries) }
    @Test fun staleResultsShowSearchingForTheNewQuery() { render(Tab.SEARCH, initialQuery = "jazz", search = SearchState.Loaded("lo", SearchResults.empty("lo"))); compose.onNodeWithText("Searching…").assertIsDisplayed() }
    @Test fun settingsOnlyExposeImplementedControls() { var updated: SitaraSettings? = null; render(Tab.SETTINGS, onSettings = { updated = it }); compose.scrollText("settings-content", "Reduced motion"); compose.onNodeWithText("Reduced motion").clickAction(); assertEquals(false, updated?.reducedMotion); assertThrows(AssertionError::class.java) { compose.scrollText("settings-content", "Coming in a future update", substring = true) } }
    @Test fun appearanceSetsThemePureBlackAndArtworkColoursLive() { var updated = SitaraSettings(); render(Tab.SETTINGS, onSettings = { updated = it }); compose.onNodeWithTag("appearance-preview").assertIsDisplayed(); compose.onNodeWithText("Light").performClick(); assertEquals(DarkMode.LIGHT, updated.darkMode); compose.onNodeWithText("Light").assertIsSelected(); compose.onNodeWithText("Pure black").clickAction(); assertEquals(true, updated.pureBlack); compose.scrollText("settings-content", "Use artwork colours across the app"); compose.onNodeWithText("Use artwork colours across the app").clickAction(); assertEquals(true, updated.artworkColorsAcrossApp) }
    @Test fun pickingAnAccentTurnsWallpaperColoursOff() { var updated = SitaraSettings(); render(Tab.SETTINGS, onSettings = { updated = it }); val list = compose.onNodeWithTag("settings-content"); list.performScrollToNode(hasContentDescription("Rose")); compose.onNodeWithContentDescription("Rose").clickAction(); assertEquals(AccentColor.ROSE, updated.accent); assertEquals(false, updated.dynamicColor); compose.onNodeWithContentDescription("Rose").assertIsSelected(); list.performScrollToNode(hasText("Wallpaper colours")); compose.onNodeWithText("Wallpaper colours").clickAction(); assertEquals(true, updated.dynamicColor); compose.onNodeWithContentDescription("Rose").assertIsNotSelected(); list.performScrollToNode(hasText("From artwork")); compose.onNodeWithText("From artwork").clickAction(); assertEquals(AccentColor.ARTWORK, updated.accent); assertEquals(false, updated.dynamicColor) }
    @Test @Config(sdk = [30]) fun wallpaperColoursAreHiddenOnOlderAndroid() { render(Tab.SETTINGS); compose.onNodeWithText("Pure black").assertIsDisplayed(); assertThrows(AssertionError::class.java) { compose.scrollText("settings-content", "Wallpaper colours") }; compose.onNodeWithTag("settings-content").performScrollToNode(hasContentDescription("Saffron")); compose.onNodeWithContentDescription("Saffron").assertIsSelected() }
    @Test fun lastHomeRailScrollsAboveTheDockAtLargeText() { render(fontScale = 2f); compose.onNodeWithTag("home-content").performScrollToIndex(15); val rail = compose.onNodeWithTag("rail-feed-3").fetchSemanticsNode().boundsInRoot; val dock = compose.onNodeWithTag("playback-dock").fetchSemanticsNode().boundsInRoot; assertTrue("The final rail must clear the entire playback dock", rail.bottom <= dock.top) }
    @Test fun readingOnFoldsTheDockIntoOneRowAndItsTabOrScrollingBackUnfoldsIt() { render(); val inDock = hasAnyAncestor(hasTestTag("playback-dock")); val libraryTab = hasText("Library") and inDock; compose.onNode(libraryTab).assertIsDisplayed(); compose.onNodeWithTag("home-content").performTouchInput { swipeUp() }; compose.onNode(libraryTab).assertDoesNotExist(); compose.onNodeWithContentDescription("Open player").assertIsDisplayed(); compose.onNodeWithTag("home-content").performTouchInput { swipeDown() }; compose.onNode(libraryTab).assertIsDisplayed(); compose.onNodeWithTag("home-content").performTouchInput { swipeUp() }; compose.onNode(libraryTab).assertDoesNotExist(); compose.onNodeWithContentDescription("Home, show all tabs").performClick(); compose.onNode(libraryTab).assertIsDisplayed() }
    @Test fun aFailedFeedOffersTryAgainAndKeepsTheChartAndTheListenersShelves() { var retries = 0; val saved = sampleSavedLibrary(library); val offline = sampleHomeFeed(homePage, saved).copy(online = OnlineHome(feed = FeedState.Failed, trending = TrendingState.Ready(chart))); render(home = offline, homeActions = object : HomeActions by HomeActions.None { override fun retryHome() { retries++ } }); compose.onNodeWithText("Home didn’t load").assertIsDisplayed(); compose.onNodeWithText("Trending now").assertIsDisplayed(); compose.onNodeWithText("Try again").performClick(); assertEquals(1, retries); compose.onNodeWithTag("home-content").performScrollToNode(hasTestTag("rail-recent")); compose.onNodeWithText("Listen again").assertIsDisplayed() }
    @Test fun freshInstallOfflineHomeSaysHowItFillsUp() { render(home = HomeFeed(OnlineHome(feed = FeedState.Failed, trending = TrendingState.Ready(Chart("YouTube Charts · Iceland", emptyList()))), libraryLoaded = true)); compose.onNodeWithText("Nothing is charting here right now.").assertIsDisplayed(); compose.onNodeWithText("Make Home yours").assertIsDisplayed(); compose.onNodeWithText("Listen again").assertDoesNotExist() }
    @Test fun homeWhileLoadingIsOneLoadingAnnouncementInTheRealLayout() { render(home = HomeFeed()); compose.onNodeWithContentDescription("Loading Home").assertIsDisplayed(); compose.onAllNodesWithContentDescription("Loading Home").assertCountEquals(1) }
    @Test fun moodChipsAskForTheirFilter() { val asked = mutableListOf<MoodChip>(); render(homeActions = object : HomeActions by HomeActions.None { override fun selectMood(chip: MoodChip) { asked += chip } }); compose.onNode(hasText("Focus") and hasAnyAncestor(hasTestTag("mood-chips"))).performClick(); assertEquals(listOf("Focus"), asked.map { it.title }) }
    @Test fun feedCardsAndMoreOpenTheirPages() { val playlist = SampleCatalog.playlists[1]; render(); compose.onNodeWithTag("home-content").performScrollToNode(hasTestTag("rail-feed-2")); compose.onNode(hasText(playlist.title) and hasAnyAncestor(hasTestTag("rail-feed-2"))).clickAction(); compose.onNodeWithText(playlist.description).assertIsDisplayed(); compose.onNodeWithContentDescription("Back").performClick(); compose.onNodeWithTag("home-content").performScrollToNode(hasContentDescription("More from Mixed for you")); compose.onNodeWithContentDescription("More from Mixed for you").performClick(); compose.onNodeWithText(SampleCatalog.playlists.first().description).assertIsDisplayed() }
    @Test fun homeShelvesPlayAndOpenWhatTheyShow() { var queue = emptyList<Track>(); var index = -1; val saved = sampleSavedLibrary(library); render(onPlay = { tracks, selected -> queue = tracks; index = selected }); compose.onNodeWithText("Quick picks").assertIsDisplayed(); compose.onNodeWithTag("home-content").performScrollToIndex(5); compose.onNode(hasText(saved.recent[1].title) and hasAnyAncestor(hasTestTag("rail-recent"))).clickAction(); assertEquals(saved.recent, queue); assertEquals(1, index); compose.onNodeWithTag("home-content").performScrollToIndex(9); compose.onNode(hasText(saved.playlists.first().name) and hasAnyAncestor(hasTestTag("rail-jump"))).clickAction(); compose.onNodeWithText("Your playlist").assertIsDisplayed() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LibraryInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun art(color: Long) = Artwork(listOf(color.toInt()))
    private fun song(id: String, title: String) = Track(id, title, "Orchid Lane", "Paper Lanterns", 200_000, art(0xFF5B6CFF), artistId = "UC1")
    private val songs = listOf(song("s3", "Cold Light"), song("s1", "Amber Road"), song("s2", "Blue Hour"))
    private val saved = SavedLibrary(songs, emptyList(), listOf(PlaylistSummary(1, "Road trip", 5, listOf(0xFFE8A33D, 0xFF6FBF8E, 0xFFD9668B, 0xFF4BB8C7).map(::art)), PlaylistSummary(2, "Weekend", 1, listOf(art(0xFF8C7FD9)))), listOf(Album("al1", "Paper Lanterns", "Orchid Lane", 2024, art(0xFFC7894B), emptyList())), listOf(Artist("UC1", "Orchid Lane", art(0xFF7FA8D9))), listOf(PlayCount("s1", "UC1", 500, 1), PlayCount("s3", "UC1", 400, 3), PlayCount("s2", "UC1", 300, 9)))
    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true))
    private val remembering = object : LibraryActions by LibraryActions.None { override fun setLibraryLayout(layout: LibraryLayout) { settings.value = settings.value.copy(libraryLayout = layout) }; override fun setLibrarySort(sort: LibrarySort) { settings.value = settings.value.copy(librarySort = sort) } }
    private fun render(library: LibraryState = LibraryState.Ready(saved), downloads: List<SongDownload> = emptyList(), onPlay: (List<Track>, Int) -> Unit = { _, _ -> }, export: DownloadExport = DownloadExport.Idle) = compose.setContent { TestShell(settings = settings.value, library = library, onPlay = onPlay, initialTab = Tab.LIBRARY, libraryActions = remembering, downloads = downloads, export = export) }
    private fun kind(label: String) = compose.tabChip(label).clickAction()
    private fun shows(text: String) = compose.scrollText("library-content", text)
    private fun hides(text: String) = assertThrows(AssertionError::class.java) { shows(text) }
    private fun order(sort: String) { compose.onNodeWithContentDescription("Order: ", substring = true).performClick(); compose.tabChip(sort).performClick(); compose.waitForIdle() }
    private fun top(title: String) = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
    private fun assertOrder(vararg titles: String) { val tops = titles.map(::top); assertEquals("rows in the order ${titles.toList()}", tops.sorted(), tops) }

    @Test fun eachKindShowsItsOwnCollection() { render(downloads = Fixtures.downloads); shows("Road trip"); hides("Paper Lanterns"); kind("Albums"); shows("Paper Lanterns"); hides("Road trip"); kind("Artists"); shows("Orchid Lane"); hides("Road trip"); kind("Songs"); shows("Amber Road"); hides("Road trip"); kind("Downloads"); shows(Fixtures.downloads.first().track.title); hides("Amber Road") }
    @Test fun everyOrderOfferedForSongsChangesTheirOrderAndIsRemembered() { settings.value = settings.value.copy(libraryLayout = LibraryLayout.LIST); render(); kind("Songs"); assertOrder("Cold Light", "Amber Road", "Blue Hour"); order("A to Z"); assertEquals(LibrarySort.A_TO_Z, settings.value.librarySort); assertOrder("Amber Road", "Blue Hour", "Cold Light"); order("Most played"); assertOrder("Blue Hour", "Cold Light", "Amber Road"); order("Recently played"); assertOrder("Amber Road", "Cold Light", "Blue Hour"); order("Recently added"); assertOrder("Cold Light", "Amber Road", "Blue Hour") }
    @Test fun playlistsOrderByNameOrNewestAndOfferNoPlays() { settings.value = settings.value.copy(libraryLayout = LibraryLayout.LIST); render(); assertOrder("Weekend", "Road trip"); compose.onNodeWithContentDescription("Order: Recently added").performClick(); compose.onNodeWithText("Recently played").assertDoesNotExist(); compose.onNodeWithText("Most played").assertDoesNotExist(); compose.tabChip("A to Z").performClick(); compose.waitForIdle(); assertOrder("Road trip", "Weekend") }
    @Test fun exportingDownloadsAsksForAFolder() { render(downloads = Fixtures.downloads); kind("Downloads"); compose.onNodeWithContentDescription("Export downloads to a folder").performClick(); assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(compose.activity).nextStartedActivity.action) }
    @Test fun anExportInProgressShowsItsCountAndCannotStartAnother() { render(downloads = Fixtures.downloads, export = DownloadExport.Working(done = 2, total = 9)); kind("Downloads"); shows("Exporting 3 of 9"); compose.onNodeWithContentDescription("Export downloads to a folder").assertDoesNotExist() }
    @Test fun anExportSaysWhatItWroteAndWhatItSkipped() { render(downloads = Fixtures.downloads, export = DownloadExport.Done(exported = 8, withLyrics = 5, untagged = 0, skipped = 1)); kind("Downloads"); shows("Exported 8 songs · 5 with lyrics · 1 skipped, not fully downloaded") }
    @Test fun downloadsAreRowsWithNoOrderOrLayoutToChoose() { render(downloads = Fixtures.downloads); kind("Downloads"); compose.onNodeWithContentDescription("Order: ", substring = true).assertDoesNotExist(); compose.onNodeWithContentDescription("Show as a list").assertDoesNotExist() }
    @Test fun gridAndListSwitchAndTheChoiceIsKept() { render(); compose.onAllNodesWithTag("library-row").assertCountEquals(0); assertTrue(compose.onAllNodesWithTag("library-tile").fetchSemanticsNodes().isNotEmpty()); compose.onNodeWithContentDescription("Show as a list").performClick(); assertEquals(LibraryLayout.LIST, settings.value.libraryLayout); compose.onAllNodesWithTag("library-tile").assertCountEquals(0); compose.onAllNodesWithTag("library-row").assertCountEquals(2); compose.onNodeWithContentDescription("Show as a grid").assertIsDisplayed() }
    @Test fun onlyAPlaylistWithFourDifferentCoversShowsACollage() { render(); shows("Weekend"); compose.onAllNodesWithTag("collage", useUnmergedTree = true).assertCountEquals(1) }
    @Test fun pinnedTilesCountTheirSongsAndDownloadsOpensItsList() { render(downloads = Fixtures.downloads); compose.onNodeWithText("3 songs").assertIsDisplayed(); compose.onNodeWithText("${Fixtures.downloads.size} songs").performClick(); compose.tabChip("Downloads").assertIsSelected() }
    @Test fun recentlyPlayedPlaysFromTheSongTapped() { var played: Pair<List<Track>, Int>? = null; render(LibraryState.Ready(saved.copy(recent = songs)), onPlay = { tracks, index -> played = tracks to index }); compose.onNodeWithText("Recently played").assertIsDisplayed(); compose.scrollText("rail-recent", "Blue Hour"); compose.onNodeWithText("Blue Hour").clickAction(); assertEquals(songs to 2, played) }
    @Test fun whileLoadingLibraryIsOneAnnouncementInItsOwnLayout() { render(LibraryState.Loading); compose.onNodeWithContentDescription("Loading your library").assertExists() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LocalInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val tree = "content://com.android.externalstorage.documents/tree/primary%3AMusic"
    private fun song(n: Int, title: String, album: String, track: Int?, added: Long, folder: String? = null) = LocalSong(Track(localTrackId("content://media/external/audio/media/$n"), title, "Tara Lane", album, 61_000, Artwork(listOf(0xFF3A2A55.toInt(), 0xFFE0A030.toInt()))), folder, "Music/$album/$title.mp3", track, added)
    private val songs = listOf(song(1, "Second Light", "Orbit", track = 2, added = 30), song(2, "Night Bus", "City", track = 1, added = 20, folder = tree), song(3, "Saffron Morning", "Orbit", track = 1, added = 10))
    private val played = mutableListOf<List<String>>(); private val calls = mutableListOf<String>()
    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, libraryLayout = LibraryLayout.LIST))
    private val actions = object : LocalActions { override fun addFolder(uri: String) { calls += "add $uri" }; override fun relinkFolder(folder: LocalFolder, uri: String) { calls += "relink ${folder.name} $uri" }; override fun removeFolder(folder: LocalFolder) { calls += "remove ${folder.name}" }; override fun rescan() { calls += "rescan" } }
    private val remembering = object : LibraryActions by LibraryActions.None { override fun setLibraryLayout(layout: LibraryLayout) { settings.value = settings.value.copy(libraryLayout = layout) } }
    private fun render(local: LocalLibraryState, route: DetailRoute? = DetailRoute.OnThisPhone, tab: Tab = Tab.LIBRARY, query: String = "", search: SearchState = SearchState.Idle) = compose.setContent { TestShell(settings = settings.value, library = LibraryState.Ready(SavedLibrary(emptyList(), emptyList(), emptyList(), emptyList(), emptyList())), query = query, search = search, onPlay = { tracks, index -> played += tracks.drop(index).map { it.title } }, initialTab = tab, initialDetail = route, libraryActions = remembering, local = local, localActions = actions) }
    private val page get() = compose.onNodeWithTag("local-content")
    private fun tap(text: String, list: String = "local-content") { compose.scrollText(list, text); compose.onAllNodesWithText(text)[0].clickAction(); compose.waitForIdle() }

    @Test fun libraryCountsTheSongsOnThePhoneAndOpensThem() { render(LocalLibraryState(songs, musicAccess = true), route = null); compose.scrollText("library-content", "3 songs"); tap("On this phone", list = "library-content"); page.performScrollToNode(hasText("Saffron Morning")); assertEquals("opening the page reads the phone again", "rescan", calls.first()) }
    @Test fun songsPlayNewestFirstFromTheOneTapped() { render(LocalLibraryState(songs, musicAccess = true)); tap("Night Bus"); assertEquals(listOf(listOf("Night Bus", "Saffron Morning")), played) }
    @Test fun anAlbumOpensWithItsSongsInTrackOrder() { render(LocalLibraryState(songs, musicAccess = true)); compose.tabChip("Albums").clickAction(); tap("Orbit"); compose.scrollText("local-group", "Second Light"); compose.onNodeWithText("Play").clickAction(); assertEquals(listOf(listOf("Saffron Morning", "Second Light")), played) }
    @Test fun withoutAccessAndWithoutSongsBothWaysInAreOffered() { render(LocalLibraryState(musicAccess = false)); compose.onNodeWithText("Play the music on your phone").assertIsDisplayed(); compose.onNodeWithText("Allow access").assertIsDisplayed(); tap("Choose a folder"); assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(compose.activity).nextStartedActivity?.action) }
    @Test fun withAccessAndNoSongsTheEmptyStateSaysNoneWereFound() { render(LocalLibraryState(musicAccess = true)); compose.onNodeWithText("No music found on this phone").assertIsDisplayed(); assertThrows(AssertionError::class.java) { compose.onNodeWithText("Allow access").assertIsDisplayed() }; compose.onNodeWithText("Choose a folder").assertIsDisplayed() }
    @Test fun aRevokedFolderKeepsItsSongsAndOffersRelink() { render(LocalLibraryState(songs, listOf(LocalFolder(tree, "Music", songCount = 1, linked = false)), musicAccess = true)); page.performScrollToNode(hasText("Night Bus")); page.performScrollToNode(hasText("Sitara can no longer read this folder · 1 song kept")); tap("Relink folder"); assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(compose.activity).nextStartedActivity?.action) }
    @Test fun aPickedFolderCanBeRemoved() { render(LocalLibraryState(songs, listOf(LocalFolder(tree, "Music", songCount = 1, linked = true)), musicAccess = true)); page.performScrollToNode(hasText("Picked folders")); compose.onNodeWithContentDescription("Remove Music and its songs from Sitara").clickAction(); assertEquals("remove Music", calls.last()) }
    @Test fun searchListsMatchingSongsOnThePhoneWithABadgeEvenOffline() { render(LocalLibraryState(songs, musicAccess = true), route = null, tab = Tab.SEARCH, query = "orbit", search = SearchState.Failed("orbit")); compose.scrollText("search-content", "Saffron Morning"); compose.scrollText("search-content", "Search isn’t working right now. Check your connection, then try again."); assertEquals(2, compose.onAllNodesWithText("On this phone", useUnmergedTree = true).fetchSemanticsNodes().size); compose.onAllNodesWithText("Second Light")[0].clickAction(); assertEquals(listOf(listOf("Second Light", "Saffron Morning")), played) }
    @Test fun aSongOnThePhoneHasNoDownloadOrShareInItsMenu() { render(LocalLibraryState(songs, musicAccess = true)); page.performScrollToNode(hasText("Night Bus")); compose.onNodeWithContentDescription("More options for Night Bus").clickAction(); compose.onNodeWithText("Add to playlist").assertIsDisplayed(); assertThrows(AssertionError::class.java) { compose.onNodeWithText("Download").assertIsDisplayed() }; assertThrows(AssertionError::class.java) { compose.onNodeWithText("Share").assertIsDisplayed() } }
    @Test fun searchWithoutMatchesOnThePhoneShowsCatalogueResultsOnly() { render(LocalLibraryState(songs.take(1), musicAccess = true), route = null, tab = Tab.SEARCH, query = "bus", search = SearchState.Loaded("bus", SearchResults("bus", emptyList(), emptyList(), emptyList()))); compose.scrollText("search-content", "No songs found for “bus”."); assertEquals(0, compose.onAllNodesWithText("On this phone", useUnmergedTree = true).fetchSemanticsNodes().size) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SearchLandingInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val source = FakeMusicSource(); private val moods = MoodsState.Ready(runBlocking { source.moods() })
    private class RecordedActions : SearchActions { val calls = mutableListOf<String>(); override fun saveSearch(query: String) { calls += "save $query" }; override fun removeRecentSearch(query: String) { calls += "remove $query" }; override fun clearRecentSearches() { calls += "clear" }; override fun retryMoods() { calls += "retry moods" } }
    private fun render(landing: SearchLanding, actions: SearchActions, initialQuery: String = "", onQuery: (String) -> Unit = {}, search: SearchState = SearchState.Idle) = compose.setContent { var query by remember { mutableStateOf(initialQuery) }; TestShell(query = query, search = search, player = PlayerUiState(track = SampleCatalog.tracks.first()), details = SampleDetailPages(source), onQueryChange = { query = it; onQuery(it) }, initialTab = Tab.SEARCH, searchLanding = landing, searchActions = actions) }

    @Test fun aRecentSearchSearchesAgainAndCanBeRemovedOnItsOwn() { val actions = RecordedActions(); var query = ""; render(SearchLanding(recent = listOf("lofi girl", "jazz piano"), moods = moods), actions, onQuery = { query = it }); compose.onNodeWithText("Recent searches").assertIsDisplayed(); compose.onNodeWithContentDescription("Remove lofi girl from recent searches").performClick(); compose.onNodeWithText("jazz piano").performClick(); assertEquals("jazz piano", query); assertEquals(listOf("remove lofi girl", "save jazz piano"), actions.calls) }
    @Test fun clearAllAsksFirstAndOnlyClearsWhenConfirmed() { val actions = RecordedActions(); render(SearchLanding(recent = listOf("lofi girl"), moods = moods), actions); compose.onNodeWithText("Clear all").performClick(); compose.onNodeWithText("Keep them").performClick(); compose.waitForIdle(); assertEquals(emptyList<String>(), actions.calls); compose.onNodeWithText("Clear all").performClick(); compose.onNodeWithText("Clear recent searches?").assertIsDisplayed(); compose.onNodeWithText("Clear").performClick(); compose.waitForIdle(); assertEquals(listOf("clear"), actions.calls) }
    @Test fun withNoRecentSearchesOneActionStartsASearch() { render(SearchLanding(moods = moods), RecordedActions()); compose.onNodeWithText("Your searches show up here").assertIsDisplayed(); compose.onNodeWithText("Start a search").performClick(); compose.onNodeWithContentDescription("Search").assertIsFocused() }
    @Test fun searchingFromTheKeyboardKeepsTheSearch() { val actions = RecordedActions(); render(SearchLanding(moods = moods), actions, initialQuery = "  night drive "); compose.onNodeWithContentDescription("Search").performImeAction(); assertEquals(listOf("save night drive"), actions.calls) }
    @Test fun aSuggestionSearchesForItAndIsKept() { val actions = RecordedActions(); var query = ""; render(SearchLanding(suggestions = listOf("Lumen Drift", "Lumen Drift live"), moods = moods), actions, initialQuery = "lum", onQuery = { query = it }); compose.onNodeWithContentDescription("Search for Lumen Drift live").performClick(); assertEquals("Lumen Drift live", query); assertEquals(listOf("save Lumen Drift live"), actions.calls); compose.onNodeWithContentDescription("Clear search").performClick(); assertEquals("", query) }
    @Test fun openingAResultKeepsTheSearch() { val actions = RecordedActions(); val playlist = SampleCatalog.playlists.first(); render(SearchLanding(moods = moods), actions, initialQuery = "night ", search = SearchState.Loaded("night", SearchResults.empty("night").copy(playlists = listOf(playlist)), SearchFilter.SONGS)); compose.onNodeWithText(playlist.title).performClick(); assertEquals(listOf("save night"), actions.calls) }
    @Test fun aMoodTileOpensItsPageAndBackReturnsToSearch() { render(SearchLanding(moods = moods), RecordedActions()); compose.scrollText("search-content", "Genres"); compose.onNodeWithText("Jazz").clickAction(); compose.onNodeWithText("Jazz mixes").assertIsDisplayed(); compose.onNodeWithContentDescription("Back").performClick(); compose.onNodeWithText("Genres").assertIsDisplayed() }
    @Test fun moodsThatFailedOfferTryAgain() { val actions = RecordedActions(); render(SearchLanding(recent = listOf("lofi girl"), moods = MoodsState.Failed), actions); compose.scrollText("search-content", "Try again"); compose.onNodeWithText("Try again").clickAction(); assertEquals(listOf("retry moods"), actions.calls) }
    @Test fun moodsWhileLoadingAreOneAnnouncementInTheRealLayout() { render(SearchLanding(moods = MoodsState.Loading), RecordedActions()); compose.onNodeWithContentDescription("Loading moods and genres").assertExists() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PreviewInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val played = mutableListOf<List<String>>(); private val saved = mutableListOf<Album>(); private val artistSaves = mutableListOf<Pair<Artist, Boolean>>()
    private fun render(page: DetailState, savedIds: SavedIds = SavedIds()) {
        val artist = page is DetailState.ArtistReady; val filter = if (artist) SearchFilter.ARTISTS else SearchFilter.ALBUMS
        val results = SearchResults("lanterns", emptyList(), if (artist) emptyList() else listOf(Fixtures.album), if (artist) listOf(Fixtures.artistPage.artist) else emptyList())
        compose.setContent { TestShell(query = "lanterns", searchFilter = filter, search = SearchState.Loaded("lanterns", results, filter = filter), details = FixedPage(page), onPlay = { tracks, _ -> played += tracks.map { it.title } }, initialTab = Tab.SEARCH, savedIds = savedIds, libraryActions = object : LibraryActions by LibraryActions.None { override fun setSaved(album: Album, value: Boolean) { if (value) saved += album }; override fun setSaved(artist: Artist, value: Boolean) { artistSaves += artist to value } }) }
    }
    private fun longPressAlbum() { compose.scrollText("search-content", Fixtures.album.title); compose.onNodeWithText(Fixtures.album.title).performSemanticsAction(SemanticsActions.OnLongClick); compose.waitForIdle() }

    @Test fun aLongPressPreviewsTheAlbumAndPlaysItInOrder() { render(DetailState.AlbumReady(Fixtures.album)); longPressAlbum(); compose.onNodeWithTag("collection-preview").assertIsDisplayed(); compose.onNode(hasText(Fixtures.album.tracks[1].title) and hasAnyAncestor(hasTestTag("collection-preview"))).assertIsDisplayed(); compose.onNodeWithText("Play").clickAction(); compose.waitForIdle(); assertEquals(listOf(Fixtures.album.tracks.map { it.title }), played) }
    @Test fun aPreviewCanSaveAnAlbumWithoutOpeningItsPage() { render(DetailState.AlbumReady(Fixtures.album)); longPressAlbum(); compose.onNodeWithText("Save").clickAction(); compose.waitForIdle(); assertEquals(listOf(Fixtures.album), saved) }
    @Test fun aGonePreviewShowsAnUnavailableStateInsteadOfLoadingForever() { render(DetailState.Gone); longPressAlbum(); compose.onNodeWithText("This collection is no longer available.").assertIsDisplayed(); compose.onNodeWithText("Loading songs…").assertDoesNotExist(); compose.onNodeWithText("Play").assertDoesNotExist() }
    @Test fun anAlreadySavedArtistCanBeUnsavedFromItsPreview() { render(DetailState.ArtistReady(Fixtures.artistPage), SavedIds(artists = setOf(Fixtures.artistPage.artist.id))); compose.scrollText("search-content", Fixtures.artistPage.artist.name); compose.onNodeWithText(Fixtures.artistPage.artist.name).performSemanticsAction(SemanticsActions.OnLongClick); compose.onNodeWithText("Saved").clickAction(); compose.waitForIdle(); assertEquals(listOf(Fixtures.artistPage.artist to false), artistSaves) }
    @Test fun openGoesToTheAlbumPage() { render(DetailState.AlbumReady(Fixtures.album)); longPressAlbum(); compose.onNodeWithText("Open").clickAction(); compose.waitForIdle(); compose.onNodeWithTag("detail-content").assertIsDisplayed() }
    @Test fun aPreviewThatCannotLoadSaysSoAndOffersTryAgain() { render(DetailState.Failed); longPressAlbum(); compose.onNodeWithText("Couldn’t load the songs. Check your connection, then try again.").assertIsDisplayed(); compose.onNodeWithText("Try again").assertIsDisplayed(); compose.onNodeWithText("Open").assertIsDisplayed() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class StatsInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val asked = mutableListOf<StatsRange>()
    private fun pages(vararg empty: StatsRange) = object : DetailPages by SampleDetailPages(FakeMusicSource()) { override fun stats(range: StatsRange): StateFlow<StatsState> { asked += range; return MutableStateFlow(StatsState.Ready(if (range in empty) ListeningStats.of(emptyList(), emptyList(), ZoneOffset.UTC) else sampleListeningStats(range))) } }
    private fun render(tab: Tab, details: DetailPages = pages(), settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true), onSettings: (SitaraSettings) -> Unit = {}, onClearHistory: () -> Unit = {}, onPlay: (List<Track>, Int) -> Unit = { _, _ -> }) = compose.setContent { TestShell(settings = settings, library = LibraryState.Ready(SavedLibrary(SampleCatalog.tracks.take(2), recent = emptyList(), playlists = emptyList(), albums = emptyList(), artists = emptyList())), details = details, onPlay = onPlay, onSettingsChange = onSettings, initialTab = tab, onClearHistory = onClearHistory) }
    private val stats get() = compose.onNodeWithTag("stats-content")
    private fun tap(text: String) = compose.onNodeWithText(text).clickAction()
    private fun openFromLibrary() { compose.scrollText("library-content", "Your stats"); tap("Your stats") }

    @Test fun libraryOpensStatsForThisWeekWithTotalsAndTopSongs() { render(Tab.LIBRARY); openFromLibrary(); compose.tabChip("This week").assertIsSelected(); assertEquals(StatsRange.WEEK, asked.last()); val week = sampleListeningStats(StatsRange.WEEK); stats.performScrollToNode(hasText("${week.plays} plays")); stats.performScrollToNode(hasText(week.topSongs.first().track.title)) }
    @Test fun aRangeChipAsksForThatRange() { render(Tab.LIBRARY); openFromLibrary(); compose.tabChip("All time").clickAction(); compose.waitForIdle(); assertEquals(StatsRange.ALL_TIME, asked.last()); stats.performScrollToNode(hasText("${sampleListeningStats(StatsRange.ALL_TIME).plays} plays")) }
    @Test fun tappingATopSongPlaysTheTopSongsFromIt() { var played: Pair<List<Track>, Int>? = null; render(Tab.LIBRARY, onPlay = { tracks, index -> played = tracks to index }); openFromLibrary(); val top = sampleListeningStats(StatsRange.WEEK).topSongs; stats.performScrollToNode(hasText(top[1].track.title)); tap(top[1].track.title); assertEquals(top.map { it.track } to 1, played) }
    @Test fun tappingATopArtistOpensTheirPage() { render(Tab.LIBRARY); openFromLibrary(); val artist = sampleListeningStats(StatsRange.WEEK).topArtists.first(); val tile = "${artist.name}, ${artist.plays} plays · ${formatListening(artist.listenedMs)}"; stats.performScrollToNode(hasContentDescription(tile)); compose.onNodeWithContentDescription(tile).clickAction(); compose.scrollText("detail-content", "Albums and singles") }
    @Test fun theChartReadsAsASummary() { render(Tab.LIBRARY); openFromLibrary(); stats.performScrollToNode(hasContentDescription("Listening by hour of the day", substring = true)) }
    @Test fun settingsOpensStats() { render(Tab.SETTINGS); compose.scrollText("settings-content", "Your stats"); tap("Your stats"); stats.performScrollToNode(hasText("Top songs")) }
    @Test fun shareShowsTheCardForTheRangeBeforeSharing() { render(Tab.LIBRARY); openFromLibrary(); compose.onNodeWithContentDescription("Share your stats").clickAction(); val week = sampleListeningStats(StatsRange.WEEK); compose.onNodeWithTag("stats-share-card").assertContentDescriptionContains("This week on Sitara", substring = true); compose.onNodeWithTag("stats-share-card").assertContentDescriptionContains(week.topSongs.first().track.title, substring = true); compose.onNodeWithText("Share image").assertExists() }
    @Test fun aRangeWithoutPlaysHasNothingToShare() { render(Tab.LIBRARY, details = pages(StatsRange.WEEK)); openFromLibrary(); compose.onAllNodesWithContentDescription("Share your stats").assertCountEquals(0) }
    @Test fun settingsPauseListeningHistory() { var changed: SitaraSettings? = null; render(Tab.SETTINGS, onSettings = { changed = it }); compose.scrollText("settings-content", "Pause listening history"); tap("Pause listening history"); assertEquals(true, changed?.pauseListeningHistory) }
    @Test fun clearingListeningHistoryAsksFirst() { var cleared = 0; render(Tab.SETTINGS, onClearHistory = { cleared++ }); val list = compose.onNodeWithTag("settings-content"); list.performScrollToNode(hasText("Clear listening history")); tap("Clear listening history"); list.performScrollToNode(hasText("Keep history")); tap("Keep history"); assertEquals("keeping cancels", 0, cleared); tap("Clear listening history"); list.performScrollToNode(hasText("Clear history")); tap("Clear history"); assertEquals(1, cleared) }
    @Test fun statsSayWhenHistoryIsPaused() { render(Tab.LIBRARY, settings = SitaraSettings(pauseListeningHistory = true, reducedMotion = true)); openFromLibrary(); stats.performScrollToNode(hasText("Listening history is paused", substring = true)) }
    @Test fun aRangeWithoutPlaysSaysSoHonestly() { render(Tab.LIBRARY, details = pages(StatsRange.WEEK)); openFromLibrary(); stats.performScrollToNode(hasText("A play counts after 30 seconds", substring = true)) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SongInfoInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val localSong = Track("local:content://music/voice-note", "Voice Note", "Orchid Lane", "", 42_000, Artwork(listOf(0xFF5B6CFF.toInt())), artistId = null)
    private val saved = SavedLibrary(Fixtures.album.tracks + localSong, emptyList(), emptyList(), emptyList(), emptyList(), listOf(PlayCount("fixture0004", Fixtures.album.artistId, lastPlayedAt = 1_700_000_000_000, plays = 9)))
    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, libraryLayout = LibraryLayout.LIST))
    private fun render() = compose.setContent { TestShell(settings = settings.value, library = LibraryState.Ready(saved), onSettingsChange = { settings.value = it }, initialTab = Tab.LIBRARY, downloads = Fixtures.downloads, playCounts = saved.counts, formats = mapOf("fixture0004" to StreamFormat("opus", 160))) }
    private fun openSong(title: String) { compose.tabChip("Songs").performClick(); compose.scrollText("library-content", title); compose.onNodeWithContentDescription("More options for $title").performClick(); compose.waitForIdle(); compose.onNodeWithTag("song-info").performScrollTo().performClick(); compose.waitForIdle() }
    private fun shows(tag: String, vararg text: String) { val row = compose.onNodeWithTag("song-info-$tag").assertIsDisplayed(); text.forEach { row.assertTextContains(it) } }

    @Test fun theSheetShowsTheDownloadedSongsFacts() { render(); openSong("Monsoon Letters"); compose.onNodeWithTag("song-info-sheet").assertIsDisplayed(); shows("album", "Paper Lanterns"); shows("source", "YouTube Music"); shows("format", "opus · 160 kbps"); shows("size", "6.2 MB"); shows("plays", "9 plays"); compose.onNodeWithTag("song-info-last-played").assertIsDisplayed() }
    @Test fun factsTheAppDoesNotKnowAreLeftOut() { render(); openSong("Slow Comet"); compose.onNodeWithTag("song-info-sheet").assertIsDisplayed(); shows("source", "YouTube Music"); shows("plays", "Not played yet"); compose.onNodeWithTag("song-info-format").assertDoesNotExist(); compose.onNodeWithTag("song-info-size").assertDoesNotExist(); compose.onNodeWithTag("song-info-last-played").assertDoesNotExist() }
    @Test fun aSongOnThePhoneSaysWhereItPlaysFrom() { render(); openSong("Voice Note"); shows("source", "On this phone"); compose.onNodeWithText("YouTube Music").assertDoesNotExist() }
    @Test fun theInfoRowIsAButtonForTalkBack() { render(); compose.tabChip("Songs").performClick(); compose.scrollText("library-content", "Monsoon Letters"); compose.onNodeWithContentDescription("More options for Monsoon Letters").performClick(); compose.waitForIdle(); compose.onNodeWithTag("song-info").performScrollTo().assertIsDisplayed().assertHasClickAction().assertTextContains("Song info") }
    @Test fun backClosesTheSheet() { render(); openSong("Monsoon Letters"); compose.runOnUiThread { ShadowDialog.getLatestDialog().onBackPressed() }; compose.waitForIdle(); compose.onNodeWithTag("song-info-sheet").assertDoesNotExist() }
}
