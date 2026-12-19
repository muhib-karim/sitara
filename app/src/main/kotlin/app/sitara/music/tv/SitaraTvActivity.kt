package app.sitara.music.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import app.sitara.music.AppViewModel
import app.sitara.music.ProvideSitaraRoot
import app.sitara.music.initSitaraActivity
import app.sitara.music.openSitaraIntent

@Composable
fun SitaraTvRoot(vm: AppViewModel, systemReducedMotion: Boolean) = ProvideSitaraRoot(vm, systemReducedMotion) { effective, player ->
    SitaraTvShell(
        settings = effective, home = vm.home.collectAsState().value, library = vm.library.collectAsState().value,
        query = vm.query.collectAsState().value, searchFilter = vm.searchFilter.collectAsState().value,
        search = vm.search.collectAsState().value, player = player, actions = vm, details = vm,
        onQueryChange = { vm.query.value = it }, onSearchFilterChange = vm::setSearchFilter,
        onRetrySearch = vm::retrySearch, onPlay = vm::play, onShuffle = vm::shuffle,
        onSettingsChange = vm::updateSettings, homeActions = vm.homeActions, savedIds = vm.savedIds.collectAsState().value,
        searchLanding = vm.searchLanding.collectAsState().value, searchActions = vm, connectStatus = vm.connectStatus.collectAsState().value,
    )
}

class SitaraTvActivity : ComponentActivity() {
    private lateinit var vm: AppViewModel
    override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); vm = initSitaraActivity(savedInstanceState, false) { model, r -> SitaraTvRoot(model, r) } }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); openSitaraIntent(vm, intent, false) }
}
