package app.sitara.music.tv

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelProvider
import app.sitara.music.AppViewModel
import app.sitara.music.SitaraApplication
import app.sitara.music.core.designsystem.LocalAudioEnergy
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.sharedPlaylistLink
import app.sitara.music.sharedRequest
import app.sitara.music.shortcutTarget

@Composable
fun SitaraTvRoot(vm: AppViewModel, systemReducedMotion: Boolean) {
    val settings by vm.settings.collectAsState()
    val player by vm.playerState.collectAsState()
    val effective = if (systemReducedMotion) settings.copy(reducedMotion = true) else settings
    val liveEnergy = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(player.isPlaying, effective.reducedMotion, effective.pureBlack) {
        if (player.isPlaying && !effective.reducedMotion && !effective.pureBlack) {
            PlaybackEngineRegistry.spectrum.collect {
                liveEnergy.floatValue = (it.bass * 0.65f + it.rms * 0.35f).coerceIn(0f, 1f)
            }
        } else {
            liveEnergy.floatValue = 0f
        }
    }

    CompositionLocalProvider(LocalAudioEnergy provides { liveEnergy.floatValue }) {
        SitaraTvShell(
            settings = effective,
            home = vm.home.collectAsState().value,
            library = vm.library.collectAsState().value,
            query = vm.query.collectAsState().value,
            searchFilter = vm.searchFilter.collectAsState().value,
            search = vm.search.collectAsState().value,
            player = player,
            actions = vm,
            details = vm,
            onQueryChange = { vm.query.value = it },
            onSearchFilterChange = vm::setSearchFilter,
            onRetrySearch = vm::retrySearch,
            onPlay = vm::play,
            onShuffle = vm::shuffle,
            onSettingsChange = vm::updateSettings,
            homeActions = vm.homeActions,
            savedIds = vm.savedIds.collectAsState().value,
            searchLanding = vm.searchLanding.collectAsState().value,
            searchActions = vm,
            connectStatus = vm.connectStatus.collectAsState().value,
        )
    }
}

class SitaraTvActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val app = application as SitaraApplication
        vm = ViewModelProvider(this, AppViewModel.factory(app))[AppViewModel::class.java]
        if (savedInstanceState == null) {
            handleIntent(intent)
            app.songDownloads.resumeUnfinished()
        }
        val reducedMotion = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        setContent { SitaraTvRoot(vm, reducedMotion) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        shortcutTarget(intent.action)?.let { vm.openShortcut(it); return }
        val text = intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
        val playlistLink = sharedPlaylistLink(intent.action, intent.dataString, text)
        if (playlistLink != null) {
            vm.importPlaylist(playlistLink)
        } else {
            sharedRequest(intent.action, intent.dataString, text)?.let(vm::open)
        }
    }
}
