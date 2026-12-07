package app.sitara.music.desktop

import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import java.nio.file.Path
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopControllerTest {
    private fun TestScope.createController(
        tempDir: Path,
        lyricsProviders: List<LyricsProvider>? = null,
    ): Pair<DesktopController, ClockSimulationBackend> {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val store = DesktopStore(configDir = tempDir)
        val backend = ClockSimulationBackend(scope = scope, tickIntervalMs = 50L, autoTick = false)
        val controller = DesktopController(
            scope = scope,
            store = store,
            audioBackend = backend,
            lyricsProviders = lyricsProviders,
            fallbackSource = FakeMusicSource(),
        )
        return controller to backend
    }

    @Test
    fun `queue playback, shuffle restore, repeat modes, and dedupe work deterministically`(@TempDir tempDir: Path) = runTest {
        val (controller, backend) = createController(tempDir)
        advanceUntilIdle()

        val tracks = SampleCatalog.tracks.take(5)
        controller.playTracks(tracks, startIndex = 0)
        advanceUntilIdle()

        assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)
        assertTrue(controller.state.value.isPlaying)

        // Advancing past duration triggers automatic advance to track 2.
        backend.advanceBy(tracks[0].durationMs + 500L)
        advanceUntilIdle()
        assertEquals(tracks[1].id, controller.state.value.currentTrack?.id)

        controller.previous(forcePrevious = true)
        advanceUntilIdle()
        assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)

        // Shuffle preserves current entry at index 0 and restores original order when toggled off.
        val beforeShuffle = controller.state.value.queue.tracks.map { it.id }
        controller.toggleShuffle(Random(42))
        assertTrue(controller.state.value.queue.shuffled)
        assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)

        controller.toggleShuffle(Random(42))
        assertFalse(controller.state.value.queue.shuffled)
        assertEquals(beforeShuffle, controller.state.value.queue.tracks.map { it.id })

        // Repeat modes cycle OFF -> ALL -> ONE -> OFF and wrap on ALL.
        assertEquals(RepeatMode.OFF, controller.state.value.queue.repeatMode)
        controller.cycleRepeatMode()
        assertEquals(RepeatMode.ALL, controller.state.value.queue.repeatMode)
        controller.jumpToQueueIndex(tracks.lastIndex)
        advanceUntilIdle()
        controller.next()
        advanceUntilIdle()
        assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)

        controller.cycleRepeatMode()
        assertEquals(RepeatMode.ONE, controller.state.value.queue.repeatMode)
        val (sameAfterAuto, shouldPlay) = controller.state.value.queue.next(automatic = true)
        assertTrue(shouldPlay)
        assertEquals(0, sameAfterAuto.currentIndex)

        // Play Next & Add to Queue + Dedupe removes duplicates in Up Next.
        controller.addToQueue(tracks[1])
        controller.playNext(tracks[1])
        val removed = controller.dedupeQueue()
        assertTrue(removed >= 1)
        val upNextIds = controller.state.value.queue.upNextEntries.map { it.track.id }
        assertEquals(upNextIds.distinct(), upNextIds)

        controller.shutdown()
    }

    @Test
    fun `karaoke lyrics sweep, timing offset, and offline transliteration toggle work`(@TempDir tempDir: Path) = runTest {
        val multilingualProvider = object : LyricsProvider {
            override val id: String = "test-multi"
            override val name: String = "TestMulti"
            override suspend fun lyrics(track: Track): Lyrics = Lyrics(
                lines = listOf(
                    LyricsLine(startMs = 0L, endMs = 5_000L, text = "আমার সোনার বাংলা"),
                    LyricsLine(startMs = 5_000L, endMs = 10_000L, text = "नमस्ते दुनिया"),
                ),
                synced = true,
                source = name,
            )
        }
        val (controller, _) = createController(tempDir, lyricsProviders = listOf(multilingualProvider))
        advanceUntilIdle()

        val track = SampleCatalog.tracks.first()
        controller.playTrack(track)
        advanceUntilIdle()

        assertTrue(controller.state.value.lyrics.synced)
        assertEquals(2, controller.state.value.lyrics.lines.size)
        assertTrue(controller.state.value.transliterationEnabled)
        assertTrue(controller.state.value.transliteratedLines.isNotEmpty())

        controller.toggleTransliteration()
        assertFalse(controller.state.value.transliterationEnabled)

        // Timing offset clamps and shifts active line calculation.
        controller.adjustLyricsOffset(500L)
        assertEquals(500L, controller.state.value.settings.lyricsOffsetMs)
        assertEquals(0, controller.activeLyricIndex(5_200L))
        assertEquals(1, controller.activeLyricIndex(5_600L))

        controller.resetLyricsOffset()
        assertEquals(0L, controller.state.value.settings.lyricsOffsetMs)

        controller.shutdown()
    }

    @Test
    fun `10-band equalizer presets, manual band adjustments, and FFmpeg filtergraph match`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        controller.selectEqualiserPreset(EqualiserPreset.BASS_BOOST)
        val eqAfterPreset = controller.state.value.settings.equaliser
        assertTrue(eqAfterPreset.enabled)
        assertEquals(EqualiserPreset.BASS_BOOST.bandsDb, eqAfterPreset.bandsDb)
        assertEquals(EqualiserPreset.BASS_BOOST.preampDb, eqAfterPreset.preampDb)

        controller.setEqualiserBand(0, 9)
        controller.setEqualiserPreamp(-5)
        val customEq = controller.state.value.settings.equaliser
        assertEquals(9, customEq.bandsDb[0])
        assertEquals(-5, customEq.preampDb)

        val filterGraph = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = customEq,
            tuning = PlaybackTuning(speed = 1.25f, semitones = 0),
        )
        assertNotNull(filterGraph)
        assertTrue(filterGraph!!.contains("volume=-5dB"))
        assertTrue(filterGraph.contains("equalizer=f=31.25:t=o:w=1:g=9"))
        assertTrue(filterGraph.contains("atempo=1.250"))

        controller.setEqualiserSpatialWidth(0.6f)
        controller.setEqualiserBassWarmth(0.5f)
        val spatialGraph = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = controller.state.value.settings.equaliser,
            tuning = PlaybackTuning(),
        )
        assertNotNull(spatialGraph)
        assertTrue(spatialGraph!!.contains("extrastereo="))
        assertTrue(spatialGraph.contains("bass=g="))
        assertTrue(spatialGraph.contains("alimiter="))
        assertTrue(MpvIpcCommands.setAudioFilter(spatialGraph).contains("lavfi=["))
        assertEquals("""{"command":["set_property","volume",75]}""", MpvIpcCommands.setVolume(75))

        controller.resetEqualiser()
        assertEquals(EqualiserSettings().bandsDb, controller.state.value.settings.equaliser.bandsDb)
        assertEquals(0, controller.state.value.settings.equaliser.preampDb)

        controller.shutdown()
    }

    @Test
    fun `command palette fuzzy search finds palettes and tracks and executes actions`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        controller.openCommandPalette()
        assertTrue(controller.state.value.isCommandPaletteOpen)

        controller.updateCommandPaletteQuery("monsoon")
        val paletteMatch = controller.state.value.commandResults.firstOrNull {
            it.action == CommandAction.ApplyPalette(Palette.MONSOON)
        }
        assertNotNull(paletteMatch)
        controller.executeCommand(paletteMatch!!)
        assertFalse(controller.state.value.isCommandPaletteOpen)
        assertEquals(Palette.MONSOON, controller.state.value.activePalette)

        // Fuzzy search a track by partial title and play it via command palette.
        controller.openCommandPalette()
        controller.updateCommandPaletteQuery("marigold")
        val trackEntry = controller.state.value.commandResults.firstOrNull { it.category == CommandCategory.TRACK }
        assertNotNull(trackEntry)
        controller.executeCommand(trackEntry!!)
        advanceUntilIdle()
        assertEquals("Marigold", controller.state.value.currentTrack?.title)

        controller.shutdown()
    }

    @Test
    fun `likes, playlist CRUD, and save queue as playlist persist cleanly`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        val track = SampleCatalog.tracks[1]
        val wasLiked = track.id in controller.state.value.likedTrackIds
        controller.toggleLike(track)
        assertEquals(!wasLiked, track.id in controller.state.value.likedTrackIds)

        val playlist = controller.createPlaylist("Midnight Focus", listOf(track))
        assertEquals("Midnight Focus", playlist.name)
        assertEquals(1, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size)

        controller.addTrackToPlaylist(playlist.id, SampleCatalog.tracks[2])
        assertEquals(2, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size)

        controller.removeTrackFromPlaylist(playlist.id, 0)
        assertEquals(1, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size)

        controller.playTracks(SampleCatalog.tracks.take(3), 0)
        advanceUntilIdle()
        val savedQueuePl = controller.saveQueueAsPlaylist("Saved Session")
        assertNotNull(savedQueuePl)
        assertEquals(3, savedQueuePl!!.tracks.size)

        controller.deletePlaylist(playlist.id)
        assertFalse(controller.state.value.userPlaylists.any { it.id == playlist.id })

        controller.shutdown()
    }

    @Test
    fun `sleep timer counts down and pauses playback at zero`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        controller.playTracks(SampleCatalog.tracks.take(2), startIndex = 0)
        advanceUntilIdle()
        assertTrue(controller.state.value.isPlaying)

        controller.startSleepTimer(minutes = 1)
        assertEquals(60, controller.state.value.sleepTimerRemainingSeconds)

        advanceTimeBy(61_000L)
        advanceUntilIdle()
        assertFalse(controller.state.value.isPlaying)
        assertEquals(null, controller.state.value.sleepTimerRemainingSeconds)

        controller.shutdown()
    }
}
