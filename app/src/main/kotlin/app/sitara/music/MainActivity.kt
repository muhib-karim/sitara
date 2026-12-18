package app.sitara.music

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModelProvider
import app.sitara.music.core.common.FuzzySearch
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LocalKind
import app.sitara.music.feature.library.StatsState
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.spotify.spotifyLinkFrom
import app.sitara.music.source.youtube.playlistIdFromLink
import app.sitara.music.source.youtube.videoIdFromLink
import kotlinx.coroutines.flow.StateFlow

const val SHORTCUT_ACTION_SEARCH = "app.sitara.music.action.SEARCH"
const val SHORTCUT_ACTION_LIKED = "app.sitara.music.action.LIKED"
const val SHORTCUT_ACTION_NOW_PLAYING = "app.sitara.music.action.NOW_PLAYING"

enum class ShortcutTarget { SEARCH, LIKED_SONGS, NOW_PLAYING }

fun shortcutTarget(action: String?): ShortcutTarget? = when (action) {
    SHORTCUT_ACTION_SEARCH -> ShortcutTarget.SEARCH
    SHORTCUT_ACTION_LIKED -> ShortcutTarget.LIKED_SONGS
    SHORTCUT_ACTION_NOW_PLAYING -> ShortcutTarget.NOW_PLAYING
    else -> null
}

data class SharedRequest(val query: String, val playVideoId: String? = null)

fun sharedRequest(action: String?, data: String?, text: String?): SharedRequest? {
    val payload = payload(action, data, text) ?: return null; val videoId = videoIdFromLink(payload)
    return when { videoId != null -> SharedRequest("https://music.youtube.com/watch?v=$videoId", videoId); action == Intent.ACTION_SEND -> SharedRequest(payload.take(200)); else -> null }
}

fun autoplayTrack(state: SearchState, request: SharedRequest): Track? =
    (state as? SearchState.Loaded)?.takeIf { it.query == request.query }?.results?.tracks?.singleOrNull()?.takeIf { it.id == request.playVideoId }

fun sharedPlaylistLink(action: String?, data: String?, text: String?): String? {
    val payload = payload(action, data, text) ?: return null; if (videoIdFromLink(payload) != null) return null
    spotifyLinkFrom(payload)?.let { return "https://open.spotify.com/${it.kind.name.lowercase()}/${it.id}" }
    return playlistIdFromLink(payload)?.let { "https://music.youtube.com/playlist?list=$it" }
}

private fun payload(action: String?, data: String?, text: String?) = when (action) { Intent.ACTION_VIEW -> data; Intent.ACTION_SEND -> text; else -> null }?.trim()?.takeIf { it.isNotEmpty() }

enum class Tab(@StringRes val label: Int, val icon: ImageVector) { HOME(R.string.app_tab_home, SitaraIcons.Home), SEARCH(R.string.app_tab_search, SitaraIcons.Search), LIBRARY(R.string.app_tab_library, SitaraIcons.Library), SETTINGS(R.string.app_tab_settings, SitaraIcons.Settings) }

sealed interface DetailRoute {
    data class Artist(val id: String) : DetailRoute; data class Album(val id: String) : DetailRoute; data class Playlist(val id: String) : DetailRoute
    data object LikedSongs : DetailRoute; data class UserPlaylist(val id: Long) : DetailRoute; data class Mood(val params: String, val title: String) : DetailRoute
    data object Stats : DetailRoute; data object Import : DetailRoute; data object Scrobbling : DetailRoute; data object OnThisPhone : DetailRoute
    data class LocalGroup(val kind: LocalKind, val key: String) : DetailRoute; data object Backup : DetailRoute
}

fun DetailRoute.encode(): String = when (this) {
    is DetailRoute.Artist -> "artist:$id"; is DetailRoute.Album -> "album:$id"; is DetailRoute.Playlist -> "playlist:$id"
    DetailRoute.LikedSongs -> "liked:songs"; is DetailRoute.UserPlaylist -> "mine:$id"; is DetailRoute.Mood -> "mood:$params|$title"
    DetailRoute.Stats -> "stats:listening"; DetailRoute.Import -> "import:playlist"; DetailRoute.Scrobbling -> "scrobbling:services"
    DetailRoute.OnThisPhone -> "local:phone"; is DetailRoute.LocalGroup -> "localgroup:${kind.name}|$key"; DetailRoute.Backup -> "backup:file"
}

fun decodeDetailRoute(saved: String): DetailRoute? {
    val id = saved.substringAfter(':', "").ifEmpty { return null }
    return when (saved.substringBefore(':')) {
        "artist" -> DetailRoute.Artist(id); "album" -> DetailRoute.Album(id); "playlist" -> DetailRoute.Playlist(id); "liked" -> DetailRoute.LikedSongs
        "stats" -> DetailRoute.Stats; "import" -> DetailRoute.Import; "scrobbling" -> DetailRoute.Scrobbling; "mine" -> id.toLongOrNull()?.let(DetailRoute::UserPlaylist)
        "mood" -> DetailRoute.Mood(id.substringBefore('|').ifEmpty { return null }, id.substringAfter('|', "").ifEmpty { return null })
        "local" -> DetailRoute.OnThisPhone; "backup" -> DetailRoute.Backup
        "localgroup" -> LocalKind.entries.firstOrNull { it.name == id.substringBefore('|') && it != LocalKind.SONGS }?.let { DetailRoute.LocalGroup(it, id.substringAfter('|', "").ifEmpty { return null }) }
        else -> null
    }
}

fun CollectionPreview.route(): DetailRoute = when (kind) { CollectionPreview.Kind.ALBUM -> DetailRoute.Album(id); CollectionPreview.Kind.PLAYLIST -> DetailRoute.Playlist(id); CollectionPreview.Kind.ARTIST -> DetailRoute.Artist(id); CollectionPreview.Kind.OWN_PLAYLIST -> DetailRoute.UserPlaylist(id.toLong()) }
interface DetailPages { fun state(route: DetailRoute): StateFlow<DetailState>; fun moodPage(route: DetailRoute.Mood): StateFlow<FeedState>; fun stats(range: StatsRange): StateFlow<StatsState>; fun retry(route: DetailRoute) }
internal fun matchLocalSongs(songs: List<LocalSong>, query: String): List<Track> = FuzzySearch.rank(query, songs) { listOf(it.track.title, it.track.artist, it.track.album) }.map { it.item.track }

@Composable
fun ProvideSitaraRoot(vm: AppViewModel, systemReducedMotion: Boolean, content: @Composable (SitaraSettings, PlayerUiState) -> Unit) {
    val settings by vm.settings.collectAsState(); val player by vm.playerState.collectAsState()
    val effective = if (systemReducedMotion) settings.copy(reducedMotion = true) else settings
    val liveEnergy = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(player.isPlaying, effective.reducedMotion, effective.pureBlack) {
        if (player.isPlaying && !effective.reducedMotion && !effective.pureBlack) {
            PlaybackEngineRegistry.spectrum.collect { liveEnergy.floatValue = (it.bass * 0.65f + it.rms * 0.35f).coerceIn(0f, 1f) }
        } else {
            liveEnergy.floatValue = 0f
        }
    }
    CompositionLocalProvider(LocalAudioEnergy provides { liveEnergy.floatValue }) { content(effective, player) }
}

@Composable
fun SitaraRoot(vm: AppViewModel, systemReducedMotion: Boolean) = ProvideSitaraRoot(vm, systemReducedMotion) { effective, player ->
    SitaraShell(
        effective, vm.home.collectAsState().value, vm.library.collectAsState().value, vm.query.collectAsState().value,
        vm.searchFilter.collectAsState().value, vm.search.collectAsState().value, player, vm, vm, { vm.query.value = it },
        vm::setSearchFilter, vm::retrySearch, vm::play, vm::shuffle, vm::updateSettings,
        tabRequests = vm.requestedTabs, playerRequests = vm.requestedPlayer, detailRequests = vm.requestedDetail,
        savedIds = vm.savedIds.collectAsState().value, playlists = vm.playlists.collectAsState().value,
        libraryActions = vm, homeActions = vm.homeActions, downloads = vm.downloads.collectAsState().value,
        playCounts = vm.playCounts.collectAsState().value, formats = vm.formats.collectAsState().value,
        onRemoveAllDownloads = vm::removeAllDownloads, onClearHistory = vm::clearListeningHistory,
        searchLanding = vm.searchLanding.collectAsState().value, searchActions = vm,
        imports = vm.imports.state.collectAsState().value, importActions = vm.imports, importRequests = vm.requestedImport,
        scrobbling = vm.scrobbling.state.collectAsState().value, scrobblingActions = vm.scrobbling,
        local = vm.local.collectAsState().value, localActions = vm, backup = vm.backups.state.collectAsState().value,
        backupActions = vm.backups, export = vm.exports.state.collectAsState().value, onExportDownloads = vm.exports::export, connectStatus = vm.connectStatus.collectAsState().value,
    )
}

fun ComponentActivity.initSitaraActivity(savedInstanceState: Bundle?, handleExtraPlayer: Boolean, render: @Composable (AppViewModel, Boolean) -> Unit): AppViewModel {
    enableEdgeToEdge()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
    val app = application as SitaraApplication
    val vm = ViewModelProvider(this, AppViewModel.factory(app))[AppViewModel::class.java]
    if (savedInstanceState == null) { openSitaraIntent(vm, intent, handleExtraPlayer); app.songDownloads.resumeUnfinished() }
    val reduced = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    setContent { render(vm, reduced) }
    return vm
}

fun openSitaraIntent(vm: AppViewModel, intent: Intent, handleExtraPlayer: Boolean = false) {
    shortcutTarget(intent.action)?.let { vm.openShortcut(it); return }
    if (handleExtraPlayer && intent.getBooleanExtra(MainActivity.EXTRA_OPEN_PLAYER, false)) vm.openPlayer()
    val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(); val playlistLink = sharedPlaylistLink(intent.action, intent.dataString, text)
    if (playlistLink != null) vm.importPlaylist(playlistLink) else sharedRequest(intent.action, intent.dataString, text)?.let(vm::open)
}

class MainActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); vm = initSitaraActivity(savedInstanceState, true) { model, r -> SitaraRoot(model, r) } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openSitaraIntent(vm, intent, true) }
    companion object { const val EXTRA_OPEN_PLAYER = "app.sitara.music.extra.OPEN_PLAYER" }
}
