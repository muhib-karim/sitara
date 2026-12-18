package app.sitara.music

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.search.SearchState
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi

class BenchmarkActivity : ComponentActivity() {
    @OptIn(DelicateCoilApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val screen = intent.getStringExtra("screen").orEmpty()
        val tab = when (screen) { "library" -> Tab.LIBRARY; "search" -> Tab.SEARCH; else -> Tab.HOME }
        SingletonImageLoader.setUnsafe(sampleImageLoader(applicationContext)); enableEdgeToEdge()
        setContent {
            val source = remember { FakeMusicSource() }
            val catalog by produceState<BenchmarkCatalog?>(null) {
                val saved = sampleSavedLibrary(source.library())
                val populated = saved.copy(playlists = List(60) { i -> saved.playlists[i % saved.playlists.size].copy(id = i + 1L, name = "Collection ${i + 1}") })
                val page = source.home(); val feed = page.copy(shelves = List(24) { i -> page.shelves[i % page.shelves.size].copy(title = "${page.shelves[i % page.shelves.size].title} ${i + 1}") })
                value = BenchmarkCatalog(sampleHomeFeed(feed, populated), populated, requireNotNull(source.lyrics(SampleCatalog.tracks.first())))
            }
            val ready = catalog ?: return@setContent
            val player = remember { DemoPlayer(SampleCatalog.tracks, ready.lyrics) }
            Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
                SitaraShell(
                    settings = SitaraSettings(darkMode = DarkMode.DARK, libraryLayout = LibraryLayout.GRID), home = ready.home, library = LibraryState.Ready(ready.library),
                    query = "", searchFilter = SearchFilter.SONGS, search = SearchState.Loaded("", SearchResults.empty(), SearchFilter.SONGS),
                    player = player.state, actions = player, details = remember { SampleDetailPages(source) }, onQueryChange = {}, onSearchFilterChange = {}, onRetrySearch = {},
                    onPlay = player::play, onShuffle = { player.play(it.reversed(), 0) }, onSettingsChange = {}, initialTab = tab, playerExpanded = screen == "player", greetingText = "Good evening",
                )
            }
        }
    }
}
private data class BenchmarkCatalog(val home: HomeFeed, val library: SavedLibrary, val lyrics: Lyrics)
