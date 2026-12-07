package app.sitara.music

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.settings.ConnectStatus
import java.io.IOException
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SitaraConnectAndSearchTest {
    private fun localSong(n: Int, title: String, artist: String, album: String) = LocalSong(
        Track(localTrackId("content://media/external/audio/media/$n"), title, artist, album, 180_000, Artwork(listOf(0))),
        null,
        "Music/$album/$title.mp3",
        n,
        n.toLong(),
    )

    @Test
    fun `matchLocalSongs ranks title hits ahead of album hits and supports cross-field fuzzy queries`() {
        val songs = listOf(
            localSong(1, "Second Light", "Tara Lane", "Orbit"),
            localSong(2, "Orbit Theme", "Mira", "Singles"),
            localSong(3, "Starlit Avenue", "Lumen Drift", "Afterglow Atlas"),
            localSong(4, "Café Midnight", "Ondine Vale", "Saltwater"),
        )
        assertEquals(listOf("Orbit Theme", "Second Light"), matchLocalSongs(songs, "orbit").map { it.title })
        assertEquals(listOf("Starlit Avenue"), matchLocalSongs(songs, "lumen starlit").map { it.title })
        assertEquals(listOf("Café Midnight"), matchLocalSongs(songs, "cafe").map { it.title })
        assertEquals(emptyList<Track>(), matchLocalSongs(songs, "   "))
        assertEquals(emptyList<Track>(), matchLocalSongs(songs, "zzzzzz"))
    }

    @Test
    fun `toConnectState exports live playback, queue, and offset-adjusted active lyric line`() {
        val current = Track("tr-1", "Starlit Avenue", "Lumen Drift", "Afterglow Atlas", 210_000, Artwork(listOf(0), "https://img/cover.jpg"))
        val next = Track("tr-2", "Glass Horizon", "Lumen Drift", "Afterglow Atlas", 190_000, Artwork(listOf(0)))
        val lyrics = Lyrics(
            lines = listOf(
                LyricsLine(0, 10_000, "First line"),
                LyricsLine(10_000, 20_000, "Second line"),
            ),
            synced = true,
            source = "LRCLIB",
        )
        val ui = PlayerUiState(
            track = current,
            isPlaying = true,
            positionMs = 12_000,
            durationMs = 210_000,
            upNext = listOf(next),
            shuffled = true,
            repeatMode = RepeatMode.ALL,
            liked = true,
            lyrics = LyricsState.Found(lyrics),
            lyricsOffsetMs = 0L,
        )
        val state = ui.toConnectState()
        assertEquals("Starlit Avenue", state.trackTitle)
        assertEquals("Lumen Drift", state.artist)
        assertEquals("Afterglow Atlas", state.album)
        assertEquals(12_000L, state.positionMs)
        assertEquals(210_000L, state.durationMs)
        assertTrue(state.isPlaying)
        assertTrue(state.shuffled)
        assertEquals("ALL", state.repeatMode)
        assertTrue(state.liked)
        assertEquals("Second line", state.activeLyricLine)
        assertEquals("https://img/cover.jpg", state.artworkUrl)
        assertEquals(1, state.upNext.size)
        assertEquals("Glass Horizon", state.upNext.first().title)

        // With +3 s offset (lyrics held back), 12 s maps to 9 s -> first line stays active.
        assertEquals("First line", ui.copy(lyricsOffsetMs = 3_000L).toConnectState().activeLyricLine)
    }

    @Test
    fun `server status maps cleanly to Settings ConnectStatus`() {
        assertEquals(ConnectStatus.Off, ConnectServerStatus().toUiStatus())
        assertEquals(
            ConnectStatus.Running("http://192.168.1.15:8742", "123456"),
            ConnectServerStatus(running = true, host = "192.168.1.15", port = 8742, pin = "123456").toUiStatus(),
        )
    }

    @Test
    fun `dispatchConnectCommand routes every remote command to PlayerActions`() {
        val calls = mutableListOf<String>()
        val actions = object : PlayerActions by PlayerActions.None {
            override fun togglePlay() { calls += "togglePlay" }
            override fun next() { calls += "next" }
            override fun previous() { calls += "previous" }
            override fun toggleShuffle() { calls += "toggleShuffle" }
            override fun cycleRepeat() { calls += "cycleRepeat" }
            override fun toggleLike() { calls += "toggleLike" }
            override fun seekTo(positionMs: Long) { calls += "seek:$positionMs" }
            override fun playQueueIndex(upNextIndex: Int) { calls += "queue:$upNextIndex" }
        }
        listOf(
            ConnectCommand.TogglePlay,
            ConnectCommand.Next,
            ConnectCommand.Previous,
            ConnectCommand.ToggleShuffle,
            ConnectCommand.CycleRepeat,
            ConnectCommand.ToggleLike,
            ConnectCommand.Seek(45_000L),
            ConnectCommand.PlayQueueIndex(2),
        ).forEach { dispatchConnectCommand(it, actions) }

        assertEquals(
            listOf("togglePlay", "next", "previous", "toggleShuffle", "cycleRepeat", "toggleLike", "seek:45000", "queue:2"),
            calls,
        )
    }

    @Test
    fun `bridge starts on loopback when enabled and stops immediately when disabled`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val bridge = SitaraConnectBridge(scope, Dispatchers.IO) { provider, handler ->
                SitaraConnectServer(provider, handler, bindAddress = InetAddress.getLoopbackAddress(), port = 0)
            }
            assertEquals(ConnectStatus.Off, bridge.status.value)

            bridge.setEnabled(true)
            val running = withTimeout(5_000) {
                bridge.status.first { it is ConnectStatus.Running } as ConnectStatus.Running
            }
            assertTrue("url starts with http://", running.url.startsWith("http://"))
            assertEquals(SitaraConnectServer.PIN_LENGTH, running.pin.length)

            bridge.setEnabled(false)
            assertEquals(ConnectStatus.Off, bridge.status.value)
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `bridge reports Failed cleanly when server cannot bind`() = runBlocking {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        try {
            val bridge = SitaraConnectBridge(scope, Dispatchers.IO) { _, _ ->
                throw IOException("port busy")
            }
            bridge.setEnabled(true)
            val failed = withTimeout(5_000) { bridge.status.first { it is ConnectStatus.Failed } }
            assertEquals(ConnectStatus.Failed, failed)
        } finally {
            scope.cancel()
        }
    }
}
