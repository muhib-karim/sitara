package app.sitara.music

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.ViewModelProvider
import app.sitara.music.core.model.Track
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.spotify.spotifyLinkFrom
import app.sitara.music.source.youtube.playlistIdFromLink
import app.sitara.music.source.youtube.videoIdFromLink

const val SHORTCUT_ACTION_SEARCH = "app.sitara.music.action.SEARCH"
const val SHORTCUT_ACTION_LIKED = "app.sitara.music.action.LIKED"
const val SHORTCUT_ACTION_NOW_PLAYING = "app.sitara.music.action.NOW_PLAYING"
private const val MAX_SHARED_QUERY = 200

enum class ShortcutTarget { SEARCH, LIKED_SONGS, NOW_PLAYING }

fun shortcutTarget(action: String?): ShortcutTarget? = when (action) {
    SHORTCUT_ACTION_SEARCH -> ShortcutTarget.SEARCH
    SHORTCUT_ACTION_LIKED -> ShortcutTarget.LIKED_SONGS
    SHORTCUT_ACTION_NOW_PLAYING -> ShortcutTarget.NOW_PLAYING
    else -> null
}

data class SharedRequest(val query: String, val playVideoId: String? = null)

fun sharedRequest(action: String?, data: String?, text: String?): SharedRequest? {
    val payload = payload(action, data, text) ?: return null
    val videoId = videoIdFromLink(payload)
    return when {
        videoId != null -> SharedRequest("https://music.youtube.com/watch?v=$videoId", videoId)
        action == Intent.ACTION_SEND -> SharedRequest(payload.take(MAX_SHARED_QUERY))
        else -> null
    }
}

fun autoplayTrack(state: SearchState, request: SharedRequest): Track? =
    (state as? SearchState.Loaded)?.takeIf { it.query == request.query }?.results?.tracks?.singleOrNull()?.takeIf { it.id == request.playVideoId }

fun sharedPlaylistLink(action: String?, data: String?, text: String?): String? {
    val payload = payload(action, data, text) ?: return null
    if (videoIdFromLink(payload) != null) return null
    spotifyLinkFrom(payload)?.let { return "https://open.spotify.com/${it.kind.name.lowercase()}/${it.id}" }
    return playlistIdFromLink(payload)?.let { "https://music.youtube.com/playlist?list=$it" }
}

private fun payload(action: String?, data: String?, text: String?) = when (action) {
    Intent.ACTION_VIEW -> data
    Intent.ACTION_SEND -> text
    else -> null
}?.trim()?.takeIf { it.isNotEmpty() }

class MainActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) window.isNavigationBarContrastEnforced = false
        vm = ViewModelProvider(this, AppViewModel.factory(application as SitaraApplication))[AppViewModel::class.java]
        if (savedInstanceState == null) {
            open(intent)
            (application as SitaraApplication).songDownloads.resumeUnfinished()
        }
        val systemReducedMotion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent { SitaraRoot(vm, systemReducedMotion) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        open(intent)
    }

    private fun open(intent: Intent) {
        shortcutTarget(intent.action)?.let { vm.openShortcut(it); return }
        if (intent.getBooleanExtra(EXTRA_OPEN_PLAYER, false)) vm.openPlayer()
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val playlistLink = sharedPlaylistLink(intent.action, intent.dataString, text)
        if (playlistLink != null) vm.importPlaylist(playlistLink) else sharedRequest(intent.action, intent.dataString, text)?.let(vm::open)
    }

    companion object {
        const val EXTRA_OPEN_PLAYER = "app.sitara.music.extra.OPEN_PLAYER"
    }
}
