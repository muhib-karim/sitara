package app.sitara.music

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ShareSheetContent
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.LocalGroup
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.ScrobbleAccount
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.SurfaceTone
import app.sitara.music.core.model.albums
import app.sitara.music.core.model.artists
import app.sitara.music.core.model.folders
import app.sitara.music.core.model.shareTarget
import app.sitara.music.feature.library.CollectionPreviewSheet
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalGroupScreen
import app.sitara.music.feature.library.SongActions
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.ScrobbleServiceState
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingScreen
import app.sitara.music.feature.settings.ScrobblingState
import app.sitara.music.feature.settings.SignInProblem
import app.sitara.music.feature.settings.SignInStep
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AccessibilityGateTest {
    @get:Rule val compose = createComposeRule()
    private val source = FakeMusicSource(); private val library = runBlocking { source.library() }; private val home = sampleHomeFeed(runBlocking { source.home() }, sampleSavedLibrary(library))
    private val track = SampleCatalog.tracks.first()
    private val playing = PlayerUiState(track = track, isPlaying = true, positionMs = 15_000, durationMs = track.durationMs, upNext = SampleCatalog.tracks.drop(1), lyrics = LyricsState.Found(runBlocking { source.lyrics(track)!! }), lyricsSources = listOf("LRCLIB"))
    private var checked = 0; private var headings = 0

    private fun render(tab: Tab = Tab.HOME, route: DetailRoute? = null, settingsOpen: Boolean = false, expanded: Boolean = false, page: Int = 0, details: DetailPages? = null, search: SearchState = SearchState.Idle) {
        compose.setContent { TestShell(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, dynamicColor = false), home, LibraryState.Ready(sampleSavedLibrary(library)), search = search, player = playing, details = details ?: SampleDetailPages(source), initialTab = tab, initialDetail = route, initialSettingsOpen = settingsOpen, playerExpanded = expanded, playerPage = page) }; compose.waitForIdle()
    }
    private fun SemanticsNode.label(): String? = config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() } ?: config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }?.takeIf { it.isNotBlank() } ?: config.getOrNull(SemanticsProperties.EditableText)?.text?.takeIf { it.isNotBlank() } ?: config.getOrNull(SemanticsActions.OnClick)?.label
    private fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)
    private fun problems(screen: String): Set<String> {
        val minimum = with(compose.density) { 47.5.dp.toPx() }; val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes()
        headings += roots.sumOf { root -> all(root).count { it.config.contains(SemanticsProperties.Heading) } }
        return roots.flatMap { root -> all(root).map { root to it } }.filter { (_, node) -> node.config.contains(SemanticsActions.OnClick) && !node.config.contains(SemanticsProperties.Disabled) }.also { checked += it.size }.mapNotNull { (root, node) ->
            val name = node.label(); val bounds = node.touchBoundsInRoot
            if (bounds.width == 0f && bounds.height == 0f) return@mapNotNull null
            val position = node.positionInRoot; val viewport = root.size
            val width = if (position.x < 0f || position.x + node.size.width > viewport.width) maxOf(bounds.width, node.size.width.toFloat()) else bounds.width
            val height = if (position.y < 0f || position.y + node.size.height > viewport.height) maxOf(bounds.height, node.size.height.toFloat()) else bounds.height
            when { name == null -> "$screen: a control without a name at $bounds"; (width < minimum || height < minimum) -> "$screen: \"$name\" is ${with(compose.density) { bounds.width.toDp() }} × ${with(compose.density) { bounds.height.toDp() }}"; else -> null }
        }.toSet()
    }
    private fun walk(screen: String, pages: Int = 6): Set<String> { val found = problems(screen).toMutableSet(); repeat(pages) { val lists = compose.onAllNodes(hasScrollAction()); val tallest = lists.fetchSemanticsNodes().withIndex().maxByOrNull { it.value.boundsInRoot.height }?.index ?: return found; lists[tallest].performTouchInput { swipeUp() }; compose.waitForIdle(); found += problems(screen) }; return found }
    private fun assertNone(found: Set<String>) { assertTrue("Accessibility problems:\n" + found.sorted().joinToString("\n"), found.isEmpty()); assertTrue("the gate saw no controls at all", checked > 0); assertTrue("no heading for TalkBack to jump between", headings > 0); println("accessibility gate: $checked controls checked") }
    private fun page(route: DetailRoute) { render(Tab.LIBRARY, route = route); assertNone(walk(route.toString(), pages = 4)) }
    private fun sheet(content: @Composable () -> Unit) = compose.setContent { SitaraTheme(SitaraSettings(reducedMotion = true)) { content() } }

    @Test fun home() { render(); assertNone(walk("Home")) }
    @Test fun search() { render(Tab.SEARCH); assertNone(walk("Search")) }
    @Test fun libraryTab() { render(Tab.LIBRARY); assertNone(walk("Library")) }
    @Test fun albumPage() { render(Tab.SEARCH, route = DetailRoute.Album("fixture"), details = FixedPage(DetailState.AlbumReady(Fixtures.album))); assertNone(walk("Album page")) }
    @Test fun nowPlaying() { render(expanded = true); assertNone(problems("Now Playing")) }
    @Test fun lyrics() { render(expanded = true, page = 1); assertNone(problems("Lyrics")) }
    @Test fun upNext() { render(expanded = true, page = 2); assertNone(walk("Up next", pages = 3)) }
    @Test fun settings() { render(settingsOpen = true); assertNone(walk("Settings", pages = 12)) }
    @Test fun importPage() = page(DetailRoute.Import)
    @Test fun backupPage() = page(DetailRoute.Backup)
    @Test fun statsPage() = page(DetailRoute.Stats)
    @Test fun scrobblingPage() = page(DetailRoute.Scrobbling)
    @Test fun onThisPhonePage() = page(DetailRoute.OnThisPhone)
    @Test fun populatedSearch() { render(Tab.SEARCH, search = SearchState.Loaded("lanterns", SearchResults("lanterns", Fixtures.album.tracks, emptyList(), emptyList()), filter = SearchFilter.SONGS)); assertNone(walk("Search results")) }
    @Test fun languageMenu() { render(settingsOpen = true); compose.scrollText("settings-content", "Language"); compose.onNodeWithText("Language").clickAction(); assertNone(problems("Language menu")) }
    @Test fun songMenu() { sheet { SongActions(Fixtures.album.tracks.first(), false, null, {}, {}, {}, {}, {}, {}) }; assertNone(walk("Song menu")) }
    @Test fun shareSheet() { sheet { ShareSheetContent(Fixtures.album.shareTarget()!!, {}, {}) }; assertNone(walk("Share")) }
    @Test fun previewSheet() { sheet { CollectionPreviewSheet(Fixtures.album.preview(), DetailState.AlbumReady(Fixtures.album), { _, _ -> }, {}, {}, {}, {}, onSave = {}) }; assertNone(walk("Preview")) }
    @Test fun previewError() { sheet { CollectionPreviewSheet(Fixtures.album.preview(), DetailState.Failed, { _, _ -> }, {}, {}, {}, {}) }; assertNone(walk("Preview error")) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w320dp-h640dp-xxhdpi")
class FinishingLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val local = LocalSong(Fixtures.album.tracks.first(), null, "voice.mp3", null, 0)
    private fun narrow(content: @Composable () -> Unit) = compose.setContent { SitaraTheme(SitaraSettings(reducedMotion = true, dynamicColor = false)) { ScaledContent(2f) { Box(Modifier.width(320.dp).height(400.dp)) { content() } } } }
    private fun group(group: LocalGroup) = narrow { LocalGroupScreen(group, {}, { _, _ -> }, {}, {}, PaddingValues()) }

    @Test fun shareImageRemainsReachableInANarrowSheetAtDoubleTextSize() { var shared = false; narrow { ShareSheetContent(Fixtures.album.shareTarget()!!, {}, { shared = true }) }; compose.onNodeWithText("Share QR image").performScrollTo().assertIsDisplayed().clickAction(); assertTrue(shared) }
    @Test fun previewSongsRemainReachableInANarrowSheetAtDoubleTextSize() { var played = false; narrow { CollectionPreviewSheet(Fixtures.album.preview(), DetailState.AlbumReady(Fixtures.album), { _, _ -> played = true }, {}, {}, {}, {}) }; compose.onNodeWithText(Fixtures.album.tracks.last().title).performScrollTo().assertIsDisplayed().clickAction(); assertTrue(played) }
    @Test fun aSongHasAnExplicitAccessibilityActionToOpenItsMenu() { var opened = false; narrow { TrackRow(Fixtures.album.tracks.first(), {}, onMore = { opened = true }) }; val song = Fixtures.album.tracks.first(); val actions = compose.onNodeWithContentDescription("${song.title} by ${song.artist}").fetchSemanticsNode().config[SemanticsActions.CustomActions]; compose.runOnIdle { assertTrue(actions.single { it.label == "More options" }.action()) }; assertTrue(opened) }
    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi") fun localArtistCountsUseBanglaResources() { group(listOf(local).artists().single()); compose.onNodeWithText("১টি গান").assertIsDisplayed() }
    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi") fun localRootFolderUsesTheTranslatedName() { group(listOf(local).folders().single()); compose.onNodeWithText("ফোনের স্টোরেজ").assertIsDisplayed() }
    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi") fun compilationAlbumsUseTheTranslatedArtistLabel() { group(listOf(local, local.copy(track = local.track.copy(id = "guest", artist = "Guest"))).albums().single()); compose.onNodeWithText("বিভিন্ন শিল্পী").assertIsDisplayed() }
    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi") fun artistShareSubtitleUsesBanglaResources() { narrow { ShareSheetContent(Artist("UC1", "Orchid Lane", Fixtures.album.artwork).shareTarget(), {}, {}) }; compose.onNodeWithText("শিল্পী").assertIsDisplayed() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScrobblingInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val done = mutableListOf<String>()
    private val actions = object : ScrobblingActions by ScrobblingActions.None { override fun connectListenBrainz(token: String) { done += "connect $token" }; override fun sendNow() { done += "send" }; override fun disconnect(service: ScrobbleService) { done += "disconnect ${service.label}" }; override fun setPaused(paused: Boolean) { done += "paused $paused" } }
    private val connected = ScrobbleServiceState(ScrobbleService.LISTENBRAINZ, ScrobbleAccount(ScrobbleService.LISTENBRAINZ, "orchid"), pending = 3)
    private fun render(listenBrainz: ScrobbleServiceState, lastFm: ScrobbleServiceState = ScrobbleServiceState(ScrobbleService.LASTFM, available = false)) = compose.setContent { SitaraTheme(SitaraSettings(dynamicColor = false, reducedMotion = true), dark = true) { ScrobblingScreen(ScrobblingState(services = listOf(listenBrainz, lastFm)), actions, onBack = {}) } }

    @Test fun aPastedTokenConnects() { render(ScrobbleServiceState(ScrobbleService.LISTENBRAINZ)); compose.onNodeWithTag("listenbrainz-token").performTextInput("token-1"); compose.onNodeWithText("Connect").clickAction(); compose.onNodeWithTag("listenbrainz-token").performImeAction(); assertEquals(listOf("connect token-1", "connect token-1"), done) }
    @Test fun aRefusedTokenIsExplainedUnderTheField() { render(ScrobbleServiceState(ScrobbleService.LISTENBRAINZ, signIn = SignInStep.Failed(SignInProblem.REFUSED))); compose.onNodeWithText("ListenBrainz doesn’t know this token. Copy it again from listenbrainz.org/settings.").assertIsDisplayed() }
    @Test fun waitingPlaysAreWordedForTalkBackAndCanBeSentNow() { render(connected); compose.onNodeWithContentDescription("3 plays waiting to be sent").assertIsDisplayed(); compose.onNodeWithContentDescription("ListenBrainz: Connected").assertIsDisplayed(); compose.onNodeWithText("Send now").clickAction(); assertEquals(listOf("send"), done) }
    @Test fun disconnectingAsksFirstAndSaysWhatIsDropped() { render(connected); compose.onNodeWithText("Disconnect").clickAction(); compose.onNodeWithText("Disconnect ListenBrainz? 3 plays waiting to be sent are dropped. Scrobbles already sent stay on your profile.").assertIsDisplayed(); assertEquals(emptyList<String>(), done); compose.onNodeWithText("Disconnect").clickAction(); assertEquals(listOf("disconnect ListenBrainz"), done) }
    @Test fun pausingIsOneSwitchForEveryService() { render(connected); compose.onNodeWithText("Pause scrobbling").clickAction(); assertEquals(listOf("paused true"), done) }
    @Test fun aBuildWithoutALastFmKeySaysSoAndOffersNoButton() { render(connected); compose.scrollText("scrobbling-content", "This build of Sitara", substring = true); compose.onNodeWithContentDescription("Last.fm: Unavailable").assertIsDisplayed(); compose.onNodeWithText("Sign in with Last.fm").assertDoesNotExist() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ShortcutNavigationTest {
    @get:Rule val compose = createComposeRule()
    private val source = FakeMusicSource(); private val library = runBlocking { source.library() }
    private fun render(tab: Tab = Tab.HOME, playerExpanded: Boolean = false, initialDetail: DetailRoute? = null, tabRequests: Flow<Tab> = emptyFlow(), detailRequests: Flow<DetailRoute> = emptyFlow()) { val saved = sampleSavedLibrary(library); compose.setContent { TestShell(home = sampleHomeFeed(runBlocking { source.home() }, saved), library = LibraryState.Ready(saved), player = PlayerUiState(track = SampleCatalog.tracks.first()), details = SampleDetailPages(source), initialTab = tab, initialDetail = initialDetail, playerExpanded = playerExpanded, tabRequests = tabRequests, detailRequests = detailRequests) } }

    @Test fun `liked songs opens over Library and back returns to it`() { val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1); render(detailRequests = requests); compose.waitForIdle(); compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }; compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-content").fetchSemanticsNodes().isNotEmpty() }; compose.onNodeWithText("Liked songs").assertExists(); compose.onNode(hasText("Library") and isSelected()).assertIsSelected(); compose.onNodeWithContentDescription("Back").performClick(); compose.waitUntil(5_000) { compose.onAllNodesWithTag("detail-content").fetchSemanticsNodes().isEmpty() }; compose.onNode(hasText("Library") and isSelected()).assertIsSelected() }
    @Test fun `search shortcut selects the Search tab`() { render(tabRequests = flowOf(Tab.SEARCH)); compose.onNode(hasText("Search") and isSelected()).assertIsSelected() }
    @Test fun `a shortcut is not hidden under Now Playing`() { val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1); render(playerExpanded = true, detailRequests = requests); compose.onNodeWithText("Up next").assertExists(); compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }; compose.waitUntil(5_000) { compose.onAllNodes(hasText("Up next")).fetchSemanticsNodes().isEmpty() }; compose.onNodeWithText("Liked songs").assertExists() }
    @Test fun `a shortcut replaces the detail page already open`() { val requests = MutableSharedFlow<DetailRoute>(replay = 1, extraBufferCapacity = 1); render(initialDetail = DetailRoute.Import, detailRequests = requests); compose.runOnIdle { requests.tryEmit(DetailRoute.LikedSongs) }; compose.waitUntil(5_000) { compose.onAllNodes(hasText("Liked songs")).fetchSemanticsNodes().isNotEmpty() }; compose.onNodeWithText("Import playlist").assertDoesNotExist() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlaybackQualityInteractionTest {
    @get:Rule val compose = createComposeRule()
    private fun render(player: PlayerUiState = PlayerUiState(), expanded: Boolean = false, onSettings: (SitaraSettings) -> Unit = {}) = compose.setContent { TestShell(player = player, onSettingsChange = onSettings, initialSettingsOpen = !expanded, playerExpanded = expanded) }

    @Test fun eachNetworkGetsItsOwnQuality() { val changes = mutableListOf<SitaraSettings>(); render(onSettings = { changes += it }); compose.scrollText("settings-content", "Quality on mobile data"); compose.onNodeWithText("Quality on mobile data").clickAction(); compose.onNodeWithText("Data saver").clickAction(); compose.waitForIdle(); assertEquals(AudioQuality.DATA_SAVER, changes.single().mobileQuality); assertEquals(AudioQuality.AUTO, changes.single().wifiQuality) }
    @Test fun nowPlayingNamesTheStreamForTalkBack() { render(PlayerUiState(track = SampleCatalog.tracks.first(), durationMs = 200_000, stream = StreamFormat("Opus", 160)), expanded = true); compose.onNodeWithText("Opus · 160 kbps").assertContentDescriptionEquals("Streaming Opus at 160 kilobits per second") }
    @Test fun nowPlayingShowsNoReadoutWhenTheStreamIsUnknown() { render(PlayerUiState(track = SampleCatalog.tracks.first(), durationMs = 200_000, stream = StreamFormat(null, 160)), expanded = true); compose.onNodeWithContentDescription("Streaming", substring = true).assertDoesNotExist() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AutomixSettingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun automixIsOffUntilTurnedOn() { val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true)); compose.setContent { TestShell(settings = settings.value, onSettingsChange = { settings.value = it }, initialSettingsOpen = true) }; compose.scrollText("settings-content", "Automix"); val row = compose.onNodeWithText("Automix"); compose.onNodeWithText("Automix", useUnmergedTree = false).assertIsOff(); row.clickAction(); compose.waitForIdle(); assertTrue(settings.value.automix); compose.onNodeWithText("Automix").assertIsOn() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PaletteSettingTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun aPaletteSetsTheAccentAndTheSurfaces() { val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, dynamicColor = true)); compose.setContent { TestShell(settings = settings.value, onSettingsChange = { settings.value = it }, initialSettingsOpen = true) }; compose.scrollText("settings-content", "Monsoon"); compose.onNodeWithText("Monsoon").clickAction(); compose.waitForIdle(); assertEquals(AccentColor.TEAL, settings.value.accent); assertEquals(SurfaceTone.COOL, settings.value.surfaceTone); assertFalse("a palette replaces the wallpaper's colours", settings.value.dynamicColor); compose.onNodeWithText("Monsoon").assertIsSelected() }
}
