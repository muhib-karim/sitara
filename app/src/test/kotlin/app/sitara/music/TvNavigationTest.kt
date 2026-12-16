package app.sitara.music

import androidx.compose.ui.input.key.Key
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.Track
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.OnlineHome
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.tv.HeroEyebrow
import app.sitara.music.tv.TvDestination
import app.sitara.music.tv.TvKeyAction
import app.sitara.music.tv.TvShelfItem
import app.sitara.music.tv.buildTvHomeShelves
import app.sitara.music.tv.dispatchTvKeyAction
import app.sitara.music.tv.nextTvDestination
import app.sitara.music.tv.resolveAmbientArtwork
import app.sitara.music.tv.resolveHeroModel
import app.sitara.music.tv.tvKeyActionFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TvNavigationTest {
    private val artA = Artwork(listOf(0xFF6C5CE7.toInt(), 0xFF00CEC9.toInt()), "sample:cover/a")
    private val artB = Artwork(listOf(0xFFFF6B9A.toInt(), 0xFFFFC371.toInt()), "sample:cover/b")
    private val artC = Artwork(listOf(0xFFF5B841.toInt(), 0xFF1E1B4B.toInt()), "sample:cover/c")

    private val trackA = Track("tr-1", "Starlit Avenue", "Lumen Drift", "Afterglow Atlas", 210_000L, artA)
    private val trackB = Track("tr-2", "Paper Boats", "Ondine Vale", "Saltwater Letters", 190_000L, artB)
    private val albumC = Album("al-1", "Gold Hour", "Mira Sol", 2026, artC, listOf(trackB))
    private val playlistA = Playlist("pl-1", "Night Drive", "Late night synths", artA, listOf(trackA, trackB))

    private class RecordingPlayerActions : PlayerActions {
        var togglePlayCount = 0
        var nextCount = 0
        var previousCount = 0

        override fun togglePlay() { togglePlayCount++ }
        override fun next() { nextCount++ }
        override fun previous() { previousCount++ }
    }

    @Test
    fun `media and back keys map to expected TV actions`() {
        assertEquals(TvKeyAction.TOGGLE_PLAY_PAUSE, tvKeyActionFor(Key.MediaPlayPause))
        assertEquals(TvKeyAction.PLAY, tvKeyActionFor(Key.MediaPlay))
        assertEquals(TvKeyAction.PAUSE, tvKeyActionFor(Key.MediaPause))
        assertEquals(TvKeyAction.NEXT, tvKeyActionFor(Key.MediaNext))
        assertEquals(TvKeyAction.PREVIOUS, tvKeyActionFor(Key.MediaPrevious))
        assertEquals(TvKeyAction.BACK, tvKeyActionFor(Key.Back))
        assertEquals(TvKeyAction.BACK, tvKeyActionFor(Key.Escape))
        assertNull(tvKeyActionFor(Key.DirectionRight))
        assertNull(tvKeyActionFor(Key.Enter))
    }

    @Test
    fun `dispatchTvKeyAction triggers PlayerActions and respects play pause state`() {
        val actions = RecordingPlayerActions()

        assertTrue(dispatchTvKeyAction(TvKeyAction.TOGGLE_PLAY_PAUSE, isPlaying = false, actions = actions) { false })
        assertEquals(1, actions.togglePlayCount)

        // PLAY only toggles when currently paused; PAUSE only toggles when currently playing.
        assertTrue(dispatchTvKeyAction(TvKeyAction.PLAY, isPlaying = false, actions = actions) { false })
        assertTrue(dispatchTvKeyAction(TvKeyAction.PLAY, isPlaying = true, actions = actions) { false })
        assertEquals(2, actions.togglePlayCount)

        assertTrue(dispatchTvKeyAction(TvKeyAction.PAUSE, isPlaying = true, actions = actions) { false })
        assertTrue(dispatchTvKeyAction(TvKeyAction.PAUSE, isPlaying = false, actions = actions) { false })
        assertEquals(3, actions.togglePlayCount)

        assertTrue(dispatchTvKeyAction(TvKeyAction.NEXT, isPlaying = true, actions = actions) { false })
        assertTrue(dispatchTvKeyAction(TvKeyAction.PREVIOUS, isPlaying = true, actions = actions) { false })
        assertEquals(1, actions.nextCount)
        assertEquals(1, actions.previousCount)

        var backHandled = false
        assertTrue(dispatchTvKeyAction(TvKeyAction.BACK, isPlaying = true, actions = actions) {
            backHandled = true
            true
        })
        assertTrue(backHandled)
        assertFalse(dispatchTvKeyAction(TvKeyAction.BACK, isPlaying = true, actions = actions) { false })
    }

    @Test
    fun `destination enum cycling wraps cleanly forward and backward`() {
        assertEquals(TvDestination.SEARCH, nextTvDestination(TvDestination.HOME, 1))
        assertEquals(TvDestination.LIBRARY, nextTvDestination(TvDestination.SEARCH, 1))
        assertEquals(TvDestination.NOW_PLAYING, nextTvDestination(TvDestination.LIBRARY, 1))
        assertEquals(TvDestination.CONNECT, nextTvDestination(TvDestination.NOW_PLAYING, 1))
        assertEquals(TvDestination.HOME, nextTvDestination(TvDestination.CONNECT, 1))

        assertEquals(TvDestination.CONNECT, nextTvDestination(TvDestination.HOME, -1))
        assertEquals(TvDestination.NOW_PLAYING, nextTvDestination(TvDestination.CONNECT, -1))
    }

    @Test
    fun `focus-driven artwork and hero resolution prioritize focused item then playing track then feed spotlight`() {
        val home = HomeFeed(
            online = OnlineHome(
                feed = FeedState.Ready(
                    shelves = listOf(
                        HomeShelf("Quick picks", null, ShelfLayout.SONG_ROWS, listOf(HomeItem.Song(trackA))),
                        HomeShelf("New releases", null, ShelfLayout.CAROUSEL, listOf(HomeItem.AlbumCard(albumC))),
                        HomeShelf("Mixed for you", null, ShelfLayout.CAROUSEL, listOf(HomeItem.PlaylistCard(playlistA))),
                    ),
                    continuation = null,
                ),
            ),
            recent = listOf(trackB),
        )

        val shelves = buildTvHomeShelves(home)
        assertEquals(listOf("New releases", "Mixed for you", "Quick picks"), shelves.take(3).mapNotNull { it.titleText })

        // Unfocused with idle player falls back to spotlight album artwork and featured hero.
        assertEquals(artA, resolveAmbientArtwork(focusedArtwork = null, playingTrack = null, home = home))
        val spotlightHero = resolveHeroModel(focusedItem = null, player = PlayerUiState(), home = home, shelves = shelves)!!
        assertEquals(HeroEyebrow.FEATURED, spotlightHero.eyebrow)
        assertEquals("Gold Hour", spotlightHero.title)

        // Playing track takes precedence when no D-pad card is focused.
        val playerState = PlayerUiState(track = trackB, isPlaying = true)
        assertEquals(artB, resolveAmbientArtwork(focusedArtwork = null, playingTrack = trackB, home = home))
        val playingHero = resolveHeroModel(focusedItem = null, player = playerState, home = home, shelves = shelves)!!
        assertEquals(HeroEyebrow.NOW_PLAYING, playingHero.eyebrow)
        assertEquals("Paper Boats", playingHero.title)

        // Focusing a card overrides both ambient backdrop and Hero preview dynamically.
        val focusedAlbum = TvShelfItem.AlbumCard(albumC)
        assertEquals(artC, resolveAmbientArtwork(focusedArtwork = focusedAlbum.artwork, playingTrack = trackB, home = home))
        val focusedHero = resolveHeroModel(focusedItem = focusedAlbum, player = playerState, home = home, shelves = shelves)!!
        assertEquals(HeroEyebrow.FEATURED, focusedHero.eyebrow)
        assertEquals("Gold Hour", focusedHero.title)
        assertEquals(DetailRoute.Album(albumC.id), focusedHero.detailRoute)
    }
}
