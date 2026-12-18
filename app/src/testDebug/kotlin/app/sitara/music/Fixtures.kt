package app.sitara.music

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Density
import app.sitara.music.core.designsystem.shareQrCard
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.ImportJob
import app.sitara.music.core.model.ImportReviewRow
import app.sitara.music.core.model.MatchState
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeActions
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.LocalActions
import app.sitara.music.feature.library.LocalLibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchActions
import app.sitara.music.feature.search.SearchLanding
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.BackupActions
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

internal object Fixtures {
    private val dusk = Artwork(listOf(0xFF9A7BFF.toInt(), 0xFF2B1D5C.toInt())); private val ember = Artwork(listOf(0xFFF07B4F.toInt(), 0xFF3D1A12.toInt())); private val tide = Artwork(listOf(0xFF2BB39A.toInt(), 0xFF0E3B3A.toInt()))
    private const val ARTIST_ID = "UCfixturefixturefixture1"
    private fun song(id: String, title: String, seconds: Long, art: Artwork = dusk) = Track(id, title, "Orchid Lane", "Paper Lanterns", seconds * 1_000, art, artistId = ARTIST_ID)
    private val songs = listOf(song("fixture0001", "Paper Lanterns", 214), song("fixture0002", "Harbour Lights", 187), song("fixture0003", "Slow Comet", 241), song("fixture0004", "Monsoon Letters", 205))
    val album = Album("OLAK5uy_fixture", "Paper Lanterns", "Orchid Lane", null, dusk, songs, ARTIST_ID)
    val artistPage = ArtistPage(Artist(ARTIST_ID, "Orchid Lane", dusk), null, songs.take(3), listOf(album.copy(tracks = emptyList()), Album("OLAK5uy_fixture2", "Harbour Lights", "Orchid Lane", 2024, ember, emptyList(), ARTIST_ID), Album("OLAK5uy_fixture3", "Low Tide EP", "Orchid Lane", null, tide, emptyList(), ARTIST_ID)))
    val playlist = Playlist("PLfixture", "Late Night Drive", "", ember, songs.reversed() + song("fixture0005", "Northern Static", 263, tide), curator = "Sitara listeners")
    val downloads = songs.let { (first, second, third, fourth) -> listOf(SongDownload(first, DownloadState.DOWNLOADING, 42, 1_700_000), SongDownload(second, DownloadState.WAITING_FOR_WIFI, null, 0), SongDownload(third, DownloadState.FAILED, 12, 600_000), SongDownload(fourth, DownloadState.DOWNLOADED, 100, 6_200_000)) }
    val downloadStates = downloads.associate { it.track.id to it.state }
    private val coverVersion = song("fixture0005", "Harbour Lights (Live)", 251, ember).copy(artist = "Kite Parade")
    val importMatching = ImportJob(1, "Road trip", pending = 83, matched = 31, uncertain = 4, notFound = 2, skipped = 0, updatesPlaylist = false, review = emptyList())
    val importReview = importMatching.copy(
        pending = 0, matched = 109, uncertain = 1, notFound = 9, skipped = 1,
        review = listOf(
            ImportReviewRow(4, SourceSong("Harbour Lights", "Orchid Lane"), MatchState.UNCERTAIN, coverVersion, listOf(coverVersion, songs[1])),
            ImportReviewRow(17, SourceSong("Slow Comet (Radio Edit)", "Orchid Lane"), MatchState.MATCHED, songs[2], listOf(songs[2])),
            ImportReviewRow(52, SourceSong("Monsoon Letter", "Orchid Lanes"), MatchState.SKIPPED, songs[3], listOf(songs[3], songs[0])),
        ),
    )
}

internal class FixedPage(state: DetailState) : DetailPages {
    private val flow = MutableStateFlow(state)
    override fun state(route: DetailRoute): StateFlow<DetailState> = flow
    override fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState> = error("A fixed page is a catalogue or own page, not a mood")
    override fun stats(range: StatsRange): StateFlow<StatsState> = error("A fixed page is a catalogue or own page, not stats")
    override fun retry(route: DetailRoute) = Unit
}

internal fun SemanticsNodeInteraction.performCustomAction(label: String) { fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }.action() }
internal fun SemanticsNodeInteraction.setTextUnfocused(text: String) { performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) } }
internal fun SemanticsNodeInteraction.clickAction() = performSemanticsAction(SemanticsActions.OnClick)
internal fun ComposeTestRule.scrollText(tag: String, text: String, substring: Boolean = false) = onNodeWithTag(tag).performScrollToNode(hasText(text, substring = substring))
internal fun ComposeTestRule.tabChip(label: String) = onNode(hasText(label) and isSelectable())
@Composable internal fun ScaledContent(fontScale: Float, content: @Composable () -> Unit) { CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale), content = content) }

@Composable internal fun TestShell(
    settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true), home: HomeFeed = HomeFeed(), library: LibraryState = LibraryState.Loading,
    query: String = "", searchFilter: SearchFilter = SearchFilter.SONGS, search: SearchState = SearchState.Idle, player: PlayerUiState = PlayerUiState(),
    actions: PlayerActions = PlayerActions.None, details: DetailPages? = null, onQueryChange: (String) -> Unit = {}, onSearchFilterChange: (SearchFilter) -> Unit = {},
    onRetrySearch: () -> Unit = {}, onPlay: (List<Track>, Int) -> Unit = { _, _ -> }, onShuffle: (List<Track>) -> Unit = {}, onSettingsChange: (SitaraSettings) -> Unit = {},
    initialTab: Tab = Tab.HOME, initialDetail: DetailRoute? = null, initialSettingsOpen: Boolean = false, playerExpanded: Boolean = false, playerPage: Int = 0,
    greetingText: String = "Good evening", tabRequests: Flow<Tab> = emptyFlow(), playerRequests: Flow<Unit> = emptyFlow(), detailRequests: Flow<DetailRoute> = emptyFlow(),
    savedIds: SavedIds = SavedIds(), playlists: List<PlaylistSummary> = emptyList(), libraryActions: LibraryActions = LibraryActions.None, homeActions: HomeActions = HomeActions.None,
    downloads: List<SongDownload> = emptyList(), playCounts: List<PlayCount> = emptyList(), formats: Map<String, StreamFormat> = emptyMap(), onRemoveAllDownloads: () -> Unit = {},
    onClearHistory: () -> Unit = {}, searchLanding: SearchLanding = SearchLanding(), searchActions: SearchActions = SearchActions.None, imports: ImportState = ImportState.Start(),
    importActions: ImportActions = ImportActions.None, importRequests: Flow<Unit> = emptyFlow(), scrobbling: ScrobblingState = ScrobblingState(),
    scrobblingActions: ScrobblingActions = ScrobblingActions.None, local: LocalLibraryState = LocalLibraryState(), localActions: LocalActions = LocalActions.None,
    backup: BackupStatus = BackupStatus.Idle, backupActions: BackupActions = BackupActions.None, export: DownloadExport = DownloadExport.Idle,
    onExportDownloads: (String) -> Unit = {}, shareQrImage: suspend (Context, ShareTarget) -> Unit = ::shareQrCard, connectStatus: ConnectStatus = ConnectStatus.Off,
) {
    val resolvedDetails = details ?: remember { SampleDetailPages() }
    SitaraShell(
        settings, home, library, query, searchFilter, search, player, actions, resolvedDetails, onQueryChange, onSearchFilterChange, onRetrySearch, onPlay, onShuffle,
        onSettingsChange, initialTab, initialDetail, initialSettingsOpen, playerExpanded, playerPage, greetingText, tabRequests, playerRequests, detailRequests, savedIds,
        playlists, libraryActions, homeActions, downloads, playCounts, formats, onRemoveAllDownloads, onClearHistory, searchLanding, searchActions, imports, importActions,
        importRequests, scrobbling, scrobblingActions, local, localActions, backup, backupActions, export, onExportDownloads, shareQrImage, connectStatus,
    )
}
