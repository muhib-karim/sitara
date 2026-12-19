package app.sitara.music.desktop

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.SurfaceTone
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.computeSonicDna
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import com.grack.nanojson.JsonParser
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.time.ZoneOffset
import java.time.ZonedDateTime
import javax.imageio.ImageIO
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
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
private suspend fun TestScope.withDesktopController(tempDir: Path, lyricsProviders: List<LyricsProvider>? = null, discordRpc: DesktopDiscordRpc? = DesktopDiscordRpc(transportFactory = { _, _ -> null }), block: suspend TestScope.(DesktopController, ClockSimulationBackend) -> Unit) {
    val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
    val backend = ClockSimulationBackend(scope = scope, tickIntervalMs = 50L, autoTick = false)
    val controller = DesktopController(scope = scope, store = DesktopStore(configDir = tempDir), audioBackend = backend, lyricsProviders = lyricsProviders, fallbackSource = FakeMusicSource(), discordRpc = discordRpc)
    advanceUntilIdle()
    try { block(controller, backend) } finally { controller.shutdown() }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopApexTest {
    private fun assertValidPng(bytes: ByteArray, expectedWidth: Int, expectedHeight: Int) {
        assertTrue(bytes.size > 1_024, "Expected substantial PNG payload, got ${bytes.size} bytes")
        byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A).forEachIndexed { idx, expected -> assertEquals(expected, bytes[idx], "PNG magic byte mismatch at index $idx") }
        val decoded = ImageIO.read(ByteArrayInputStream(bytes)); assertNotNull(decoded, "ImageIO failed to decode exported PNG bytes"); assertEquals(expectedWidth, decoded.width); assertEquals(expectedHeight, decoded.height)
    }

    @Test fun `DesktopPosterExporter produces valid high-DPI PNG bytes across all 4 styles and Taste DNA`() {
        val track = SampleCatalog.tracks.first(); val lines = listOf("Sitara, light the midnight dark", "আমার সোনার বাংলা সুরে ভেসে যায়", "We were never out of time"); val translits = listOf(null, "amar shonar bangla shure bheshe jay", null)
        LyricsPosterStyle.entries.forEach { style -> assertValidPng(DesktopPosterExporter.renderLyricsPosterPng(LyricsPosterRequest(track, lines, translits, style, PosterAspect.PORTRAIT_4_5, includeTransliteration = true)), 1080, 1350) }
        assertValidPng(DesktopPosterExporter.renderLyricsPosterPng(LyricsPosterRequest(track, lines.take(2), translits.take(2), LyricsPosterStyle.NEON_MESH, PosterAspect.STORY_9_16, includeTransliteration = true)), 1080, 1920)
        val nowMs = ZonedDateTime.of(2026, 12, 7, 23, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli(); val songs = SampleCatalog.tracks.take(4).mapIndexed { idx, t -> SongTotal(t, 5 - idx, (5 - idx) * t.durationMs, nowMs) }
        val stats = ListeningStats.of(songs, songs.map { TimedListen(nowMs, it.listenedMs) }, ZoneOffset.UTC)
        assertValidPng(DesktopPosterExporter.renderTasteDnaPng(TasteDnaCardRequest(computeSonicDna(stats), stats, "All time", aspect = PosterAspect.PORTRAIT_4_5)), 1080, 1350)
    }
    @Test fun `AudioSignalPath and audio filtergraph reflect 1-tap Pure Bypass toggle and persist cleanly`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, backend ->
            controller.playTracks(SampleCatalog.tracks.take(3), startIndex = 0); advanceUntilIdle(); controller.setDemoStreamFormat(StreamFormat("Opus", 160)); controller.selectEqualiserPreset(EqualiserPreset.BASS_BOOST); controller.setEqualiserSpatialWidth(0.5f); controller.setEqualiserBassWarmth(0.4f)
            val dspState = controller.state.value; assertFalse(dspState.settings.pureBypass); assertEquals("DSP", dspState.signalPath.compactBadge); assertEquals(5, dspState.signalPath.nodes.size)
            assertEquals(SignalNodeStatus.ENHANCED, dspState.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }.status); assertNotNull(DesktopAudioFilterBuilder.buildFilterGraph(dspState.settings.equaliser, PlaybackTuning(), pureBypass = false))
            controller.togglePureBypass(); val pureState = controller.state.value
            assertTrue(pureState.settings.pureBypass); assertTrue(pureState.signalPath.pureBypass); assertTrue(backend.telemetry.value.pureBypass); assertEquals("PURE", pureState.signalPath.compactBadge)
            assertEquals(SignalNodeStatus.BYPASSED, pureState.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }.status); assertNull(DesktopAudioFilterBuilder.buildFilterGraph(pureState.settings.equaliser, PlaybackTuning(1.25f, 2), pureBypass = true))
            assertEquals("OPUS 160k · PURE", DesktopSignalPathBuilder.dockBadgeText(pureState.streamFormat, pureState.signalPath)); assertTrue(DesktopStore(configDir = tempDir).load().settings.pureBypass)
            controller.setPureBypass(false); val restored = controller.state.value; assertFalse(restored.settings.pureBypass); assertEquals("DSP", restored.signalPath.compactBadge); assertEquals(SignalNodeStatus.ENHANCED, restored.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }.status)
        }
    }
    @Test fun `AutoMix equal-power gain math conserves power and triggers mix transition near track end`(@TempDir tempDir: Path) = runTest {
        listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f).forEach { p -> val (o, i) = DesktopAutoMixMath.equalPowerGains(p); assertEquals(1.0f, o * o + i * i, 1e-4f, "Equal-power conservation failed at progress=$p") }
        val (sOut, sIn) = DesktopAutoMixMath.equalPowerGains(0f); assertEquals(1f, sOut, 1e-5f); assertEquals(0f, sIn, 1e-5f); val (mOut, mIn) = DesktopAutoMixMath.equalPowerGains(0.5f); assertEquals(0.7071f, mOut, 1e-3f); assertEquals(0.7071f, mIn, 1e-3f); val (eOut, eIn) = DesktopAutoMixMath.equalPowerGains(1f); assertEquals(0f, eOut, 1e-5f); assertEquals(1f, eIn, 1e-5f)
        assertEquals(6_000L, DesktopAutoMixMath.effectiveWindowMs(automix = true, crossfadeSeconds = 0)); assertEquals(8_000L, DesktopAutoMixMath.effectiveWindowMs(automix = false, crossfadeSeconds = 8)); assertEquals(0L, DesktopAutoMixMath.effectiveWindowMs(automix = false, crossfadeSeconds = 0))
        withDesktopController(tempDir) { controller, backend ->
            controller.setAutomix(true); val tracks = SampleCatalog.tracks.take(3); controller.playTracks(tracks, startIndex = 0); advanceUntilIdle(); backend.seekTo(tracks[0].durationMs - 3_000L); advanceUntilIdle()
            val mix = controller.state.value.mixTransition!!; assertEquals(tracks[0].title, mix.outgoingTitle); assertEquals(tracks[1].title, mix.incomingTitle); assertTrue(mix.progress in 0.45f..0.55f); assertTrue(backend.telemetry.value.crossfadeGain in 0.65f..0.76f)
            controller.setPureBypass(true); assertNull(controller.state.value.mixTransition); assertEquals(1f, backend.telemetry.value.crossfadeGain, 1e-4f)
        }
    }
    @Test fun `SkSL shader source is valid and builds or falls back cleanly`() {
        assertTrue(DesktopShaders.ATMOSPHERIC_MESH_SKSL.contains("smootherStep")); assertTrue(DesktopShaders.ATMOSPHERIC_MESH_SKSL.contains("0.2126"))
        DesktopShaders.buildAtmosphericShaderBrush(1440f, 900f, 1.2f, 0.5f, true, 1.1f, DesktopColors.Obsidian, DesktopColors.Crimson, DesktopColors.Saffron, DesktopColors.CrimsonBright, DesktopColors.GlassSurface)
        assertEquals(DesktopColors.StarlightGold, DesktopColors.Saffron); assertFalse(SitaraSettings().pureBypass)
    }
    @Test fun `Sitara v4 NOVA settings, Sing vocal cut, bs2b crossfeed, A-B loop, and harmonic queue persist cleanly`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, backend ->
            val tracks = SampleCatalog.tracks.take(4); controller.playTracks(tracks, 0); advanceUntilIdle()
            controller.setSurfaceMaterial(SurfaceMaterial.STUDIO_MINIMAL); controller.setAmbientIntensity(0.95f); controller.setVocalCut(0.65f); controller.setCrossfeed(CrossfeedMode.STUDIO)
            val st = controller.state.value; assertEquals(SurfaceMaterial.STUDIO_MINIMAL, st.settings.surfaceMaterial); assertEquals(0.95f, st.settings.ambientIntensity, 1e-3f); assertEquals(0.65f, st.settings.vocalCut, 1e-3f); assertEquals(CrossfeedMode.STUDIO, st.settings.crossfeed); assertNotNull(st.currentCamelotKey)
            val af = DesktopAudioFilterBuilder.buildFilterGraph(st.settings.equaliser, PlaybackTuning(), pureBypass = false, vocalCut = st.settings.vocalCut, crossfeed = st.settings.crossfeed)!!; assertTrue(af.contains("stereotools=")); assertTrue(af.contains("bs2b=profile=cmoy"))
            controller.setLoopRange(LoopRange(4_000L, 9_000L)); assertEquals(LoopRange(4_000L, 9_000L), controller.state.value.loopRange); backend.seekTo(8_900L); backend.advanceBy(250L); advanceUntilIdle(); assertEquals(4_000L, controller.state.value.positionMs)
            controller.clearLoopRange(); assertNull(controller.state.value.loopRange); controller.sortQueueHarmonically(); assertEquals(tracks[0].id, controller.state.value.currentTrack?.id); assertEquals(tracks.size, controller.state.value.queue.entries.size)
            val reloaded = DesktopStore(configDir = tempDir).load(); assertEquals(SurfaceMaterial.STUDIO_MINIMAL, reloaded.settings.surfaceMaterial); assertEquals(0.95f, reloaded.settings.ambientIntensity, 1e-3f); assertEquals(0.65f, reloaded.settings.vocalCut, 1e-3f); assertEquals(CrossfeedMode.STUDIO, reloaded.settings.crossfeed)
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopControllerTest {
    @Test fun `queue playback, shuffle restore, repeat modes, and dedupe work deterministically`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, backend ->
            val tracks = SampleCatalog.tracks.take(5); controller.playTracks(tracks, startIndex = 0); advanceUntilIdle(); assertEquals(tracks[0].id, controller.state.value.currentTrack?.id); assertTrue(controller.state.value.isPlaying)
            backend.advanceBy(tracks[0].durationMs + 500L); advanceUntilIdle(); assertEquals(tracks[1].id, controller.state.value.currentTrack?.id); controller.previous(forcePrevious = true); advanceUntilIdle(); assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)
            val beforeShuffle = controller.state.value.queue.tracks.map { it.id }; controller.toggleShuffle(Random(42)); assertTrue(controller.state.value.queue.shuffled); assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)
            controller.toggleShuffle(Random(42)); assertFalse(controller.state.value.queue.shuffled); assertEquals(beforeShuffle, controller.state.value.queue.tracks.map { it.id })
            assertEquals(RepeatMode.OFF, controller.state.value.queue.repeatMode); controller.cycleRepeatMode(); assertEquals(RepeatMode.ALL, controller.state.value.queue.repeatMode)
            controller.jumpToQueueIndex(tracks.lastIndex); advanceUntilIdle(); controller.next(); advanceUntilIdle(); assertEquals(tracks[0].id, controller.state.value.currentTrack?.id); controller.cycleRepeatMode(); assertEquals(RepeatMode.ONE, controller.state.value.queue.repeatMode)
            val (sameAfterAuto, shouldPlay) = controller.state.value.queue.next(automatic = true); assertTrue(shouldPlay); assertEquals(0, sameAfterAuto.currentIndex)
            controller.addToQueue(tracks[1]); controller.playNext(tracks[1]); assertTrue(controller.dedupeQueue() >= 1); val upNextIds = controller.state.value.queue.upNextEntries.map { it.track.id }; assertEquals(upNextIds.distinct(), upNextIds)
        }
    }
    @Test fun `karaoke lyrics sweep, timing offset, and offline transliteration toggle work`(@TempDir tempDir: Path) = runTest {
        val provider = object : LyricsProvider { override val id = "test-multi"; override val name = "TestMulti"; override suspend fun lyrics(track: Track) = Lyrics(listOf(LyricsLine(0L, 5_000L, "আমার সোনার বাংলা"), LyricsLine(5_000L, 10_000L, "नमस्ते दुनिया")), synced = true, source = name) }
        withDesktopController(tempDir, lyricsProviders = listOf(provider)) { controller, _ ->
            controller.playTrack(SampleCatalog.tracks.first()); advanceUntilIdle(); assertTrue(controller.state.value.lyrics.synced); assertEquals(2, controller.state.value.lyrics.lines.size); assertTrue(controller.state.value.transliterationEnabled); assertTrue(controller.state.value.transliteratedLines.isNotEmpty())
            controller.toggleTransliteration(); assertFalse(controller.state.value.transliterationEnabled); controller.adjustLyricsOffset(500L); assertEquals(500L, controller.state.value.settings.lyricsOffsetMs)
            assertEquals(0, controller.activeLyricIndex(5_200L)); assertEquals(1, controller.activeLyricIndex(5_600L)); controller.resetLyricsOffset(); assertEquals(0L, controller.state.value.settings.lyricsOffsetMs)
        }
    }
    @Test fun `10-band equalizer presets, manual band adjustments, and FFmpeg filtergraph match`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            controller.selectEqualiserPreset(EqualiserPreset.BASS_BOOST); val eqAfterPreset = controller.state.value.settings.equaliser; assertTrue(eqAfterPreset.enabled); assertEquals(EqualiserPreset.BASS_BOOST.bandsDb, eqAfterPreset.bandsDb); assertEquals(EqualiserPreset.BASS_BOOST.preampDb, eqAfterPreset.preampDb)
            controller.setEqualiserBand(0, 9); controller.setEqualiserPreamp(-5); val customEq = controller.state.value.settings.equaliser; assertEquals(9, customEq.bandsDb[0]); assertEquals(-5, customEq.preampDb)
            val filterGraph = DesktopAudioFilterBuilder.buildFilterGraph(customEq, PlaybackTuning(speed = 1.25f, semitones = 0))!!; assertTrue(filterGraph.contains("volume=-5dB")); assertTrue(filterGraph.contains("equalizer=f=31.25:t=o:w=1:g=9")); assertTrue(filterGraph.contains("atempo=1.250"))
            controller.setEqualiserSpatialWidth(0.6f); controller.setEqualiserBassWarmth(0.5f); val spatialGraph = DesktopAudioFilterBuilder.buildFilterGraph(controller.state.value.settings.equaliser, PlaybackTuning())!!
            assertTrue(spatialGraph.contains("extrastereo=")); assertTrue(spatialGraph.contains("bass=g=")); assertTrue(spatialGraph.contains("alimiter=")); assertTrue(MpvIpcCommands.setAudioFilter(spatialGraph).contains("lavfi=["))
            assertEquals("""{"command":["set_property","volume",75]}""", MpvIpcCommands.setVolume(75)); controller.resetEqualiser(); assertEquals(EqualiserSettings().bandsDb, controller.state.value.settings.equaliser.bandsDb); assertEquals(0, controller.state.value.settings.equaliser.preampDb)
        }
    }
    @Test fun `command palette fuzzy search finds palettes and tracks and executes actions`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            controller.openCommandPalette(); assertTrue(controller.state.value.isCommandPaletteOpen); controller.updateCommandPaletteQuery("monsoon")
            controller.executeCommand(controller.state.value.commandResults.firstOrNull { it.action == CommandAction.ApplyPalette(Palette.MONSOON) }!!); assertFalse(controller.state.value.isCommandPaletteOpen); assertEquals(Palette.MONSOON, controller.state.value.activePalette)
            controller.openCommandPalette(); controller.updateCommandPaletteQuery("marigold"); controller.executeCommand(controller.state.value.commandResults.firstOrNull { it.category == CommandCategory.TRACK }!!); advanceUntilIdle(); assertEquals("Marigold", controller.state.value.currentTrack?.title)
        }
    }
    @Test fun `likes, playlist CRUD, and save queue as playlist persist cleanly`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            val track = SampleCatalog.tracks[1]; val wasLiked = track.id in controller.state.value.likedTrackIds; controller.toggleLike(track); assertEquals(!wasLiked, track.id in controller.state.value.likedTrackIds)
            val playlist = controller.createPlaylist("Midnight Focus", listOf(track)); assertEquals("Midnight Focus", playlist.name); assertEquals(1, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size)
            controller.addTrackToPlaylist(playlist.id, SampleCatalog.tracks[2]); assertEquals(2, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size); controller.removeTrackFromPlaylist(playlist.id, 0); assertEquals(1, controller.state.value.userPlaylists.first { it.id == playlist.id }.tracks.size)
            controller.playTracks(SampleCatalog.tracks.take(3), 0); advanceUntilIdle(); assertEquals(3, controller.saveQueueAsPlaylist("Saved Session")!!.tracks.size); controller.deletePlaylist(playlist.id); assertFalse(controller.state.value.userPlaylists.any { it.id == playlist.id })
        }
    }
    @Test fun `sleep timer counts down and pauses playback at zero`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            controller.playTracks(SampleCatalog.tracks.take(2), startIndex = 0); advanceUntilIdle(); assertTrue(controller.state.value.isPlaying); controller.startSleepTimer(minutes = 1); assertEquals(60, controller.state.value.sleepTimerRemainingSeconds)
            advanceTimeBy(61_000L); advanceUntilIdle(); assertFalse(controller.state.value.isPlaying); assertEquals(null, controller.state.value.sleepTimerRemainingSeconds)
        }
    }
}

class DesktopStoreTest {
    @Test fun `persists and reloads full desktop state round trip`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir, clock = { 1_700_000_000_000L }); val tracks = SampleCatalog.tracks.take(3); val album = SampleCatalog.albums.first(); val artist = SampleCatalog.artists.first()
        val settings = SitaraSettings(darkMode = DarkMode.DARK, pureBlack = true, accent = AccentColor.TEAL, surfaceTone = SurfaceTone.COOL, crossfadeSeconds = 6, automix = true, equaliser = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST), wifiQuality = AudioQuality.HIGH, lyricsOffsetMs = -500L)
        val original = DesktopAppData(likedTracks = tracks.take(2), likedAtMs = mapOf(tracks[0].id to 100L, tracks[1].id to 200L), savedAlbums = listOf(album), savedArtists = listOf(artist), playlists = listOf(UserPlaylist(42L, "Late Studio", tracks)), recentSearches = listOf("Starlit", "Lumen Drift"), playHistory = listOf(Listen(tracks[0], 1_700_000_000_000L, 180_000L)), settings = settings, transliterationEnabled = false, languageCode = DesktopLanguage.BENGALI.code, volume = 0.62f, autoEqProfile = AutoEqProfile.HD650, sponsorBlockEnabled = false, discordRpcEnabled = true, savedQueue = SavedQueue(tracks, 1, 45_000L, RepeatMode.ALL, listOf(2, 0, 1)))
        store.save(original); val reloaded = store.load()
        assertEquals(original.likedTracks.map { it.id }, reloaded.likedTracks.map { it.id }); assertEquals(original.likedAtMs, reloaded.likedAtMs); assertEquals(listOf(album.id), reloaded.savedAlbums.map { it.id }); assertEquals(listOf(artist.id), reloaded.savedArtists.map { it.id })
        assertEquals(1, reloaded.playlists.size); assertEquals("Late Studio", reloaded.playlists.first().name); assertEquals(tracks.map { it.id }, reloaded.playlists.first().tracks.map { it.id }); assertEquals(listOf("Starlit", "Lumen Drift"), reloaded.recentSearches)
        assertEquals(1, reloaded.playHistory.size); assertEquals(180_000L, reloaded.playHistory.first().listenedMs); assertTrue(reloaded.settings.pureBlack); assertEquals(AccentColor.TEAL, reloaded.settings.accent); assertEquals(SurfaceTone.COOL, reloaded.settings.surfaceTone)
        assertEquals(EqualiserPreset.BASS_BOOST.bandsDb, reloaded.settings.equaliser.bandsDb); assertEquals(-500L, reloaded.settings.lyricsOffsetMs); assertFalse(reloaded.transliterationEnabled); assertEquals(DesktopLanguage.BENGALI.code, reloaded.languageCode)
        assertEquals(0.62f, reloaded.volume, 0.001f); assertEquals(AutoEqProfile.HD650, reloaded.autoEqProfile); assertFalse(reloaded.sponsorBlockEnabled); assertTrue(reloaded.discordRpcEnabled); assertEquals("8.1.0", DesktopStore.APP_VERSION)
        assertNotNull(reloaded.savedQueue); assertEquals(1, reloaded.savedQueue?.currentIndex); assertEquals(45_000L, reloaded.savedQueue?.positionMs); assertEquals(RepeatMode.ALL, reloaded.savedQueue?.repeatMode); assertEquals(listOf(2, 0, 1), reloaded.savedQueue?.unshuffledOrder)
    }
    @Test fun `corrupt or truncated state file falls back cleanly to defaults`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir); Files.createDirectories(tempDir); Files.writeString(store.stateFile, "{not valid json [[[", StandardCharsets.UTF_8)
        val recovered = store.load(); assertTrue(recovered.likedTracks.isEmpty()); assertTrue(recovered.playlists.isEmpty()); assertEquals(DarkMode.DARK, recovered.settings.darkMode); assertEquals(0.85f, recovered.volume, 0.001f)
    }
    @Test fun `exports and imports Sitara Android-compatible JSON backups`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir, clock = { 1_710_000_000_000L }); val tracks = SampleCatalog.tracks.take(4)
        val sourceData = DesktopAppData(likedTracks = tracks.take(2), likedAtMs = mapOf(tracks[0].id to 11L, tracks[1].id to 22L), savedAlbums = listOf(SampleCatalog.albums.first()), savedArtists = listOf(SampleCatalog.artists.first()), playlists = listOf(UserPlaylist(1L, "Orbit Mix", tracks)), recentSearches = listOf("Marigold"), playHistory = listOf(Listen(tracks[2], 1_710_000_000_000L, 120_000L)), settings = SitaraSettings(darkMode = DarkMode.LIGHT, accent = AccentColor.ROSE, surfaceTone = SurfaceTone.WARM, equaliser = EqualiserSettings().withPreset(EqualiserPreset.VOCAL), lyricsOffsetMs = 1_000L), transliterationEnabled = true, languageCode = DesktopLanguage.BENGALI.code, autoEqProfile = AutoEqProfile.HARMAN_2019, sponsorBlockEnabled = false, discordRpcEnabled = true)
        val backupPath = tempDir.resolve("sitara-backup.json"); val exportedSummary = store.exportBackupToFile(backupPath, sourceData); assertEquals(DesktopBackupSummary(likedSongs = 2, playlists = 1, plays = 1), exportedSummary)
        val rawJson = JsonParser.`object`().from(Files.readString(backupPath, StandardCharsets.UTF_8)); assertEquals(DesktopStore.BACKUP_FORMAT, rawJson.getString("format")); assertEquals(DesktopStore.BACKUP_SCHEMA_VERSION, rawJson.getInt("schemaVersion")); assertEquals("ROSE", rawJson.getObject("settings").getString("accent")); assertEquals("WARM", rawJson.getObject("settings").getString("surface_tone"))
        val imported = store.importBackupFromFile(backupPath); assertEquals(exportedSummary, imported.summary); assertEquals(sourceData.likedTracks.map { it.id }, imported.data.likedTracks.map { it.id }); assertEquals("Orbit Mix", imported.data.playlists.first().name)
        assertEquals(AccentColor.ROSE, imported.data.settings.accent); assertEquals(SurfaceTone.WARM, imported.data.settings.surfaceTone); assertEquals(EqualiserPreset.VOCAL.bandsDb, imported.data.settings.equaliser.bandsDb); assertEquals(1_000L, imported.data.settings.lyricsOffsetMs); assertEquals(DesktopLanguage.BENGALI.code, imported.data.languageCode); assertEquals(AutoEqProfile.HARMAN_2019, imported.data.autoEqProfile); assertFalse(imported.data.sponsorBlockEnabled); assertTrue(imported.data.discordRpcEnabled)
    }
    @Test fun `rejects invalid, damaged, and newer-version backup payloads`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir)
        assertEquals(DesktopBackupProblem.NOT_A_BACKUP, assertThrows(DesktopBackupException::class.java) { store.importBackup("""{"hello":"world"}""") }.problem)
        assertEquals(DesktopBackupProblem.DAMAGED, assertThrows(DesktopBackupException::class.java) { store.importBackup("""{"format":"sitara-backup","schemaVersion":2,"liked":""") }.problem)
        assertEquals(DesktopBackupProblem.NEWER_VERSION, assertThrows(DesktopBackupException::class.java) { store.importBackup("""{"format":"sitara-backup","schemaVersion":99}""") }.problem)
    }
    @Test fun `resolves OS-standard config directories across Linux macOS and Windows`() {
        val linuxDefault = DesktopStore.defaultConfigDir("Linux", "/home/tester", emptyMap()); assertTrue(linuxDefault.toString().endsWith(".config/sitara") || linuxDefault.toString().endsWith(".config\\sitara"))
        val macDir = DesktopStore.defaultConfigDir("Mac OS X", "/Users/tester", emptyMap()); assertTrue(macDir.toString().contains("Application Support")); assertTrue(macDir.toString().endsWith("Sitara"))
        assertTrue(DesktopStore.defaultConfigDir("Windows 11", "C:/Users/tester", mapOf("APPDATA" to "C:/Users/tester/AppData/Roaming")).toString().endsWith("Sitara"))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopV5FeaturesTest {
    @Test fun `AutoEqProfile sums with equalizer bands, updates Signal Path, and feeds LUFS meter`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            controller.setEqualiserBand(0, 4); controller.setAutoEqProfile(AutoEqProfile.HD650); val st = controller.state.value
            assertEquals(AutoEqProfile.HD650, st.autoEqProfile); assertTrue(st.signalPath.nodes.any { it.activeBadges.any { b -> b.contains("AutoEQ") } }); assertEquals(8, DesktopAudioFilterBuilder.effectiveBands(st.settings.equaliser, AutoEqProfile.HD650)[0])
            assertTrue(DesktopAudioFilterBuilder.buildFilterGraph(st.settings.equaliser, PlaybackTuning(), autoEq = AutoEqProfile.HD650)!!.contains("equalizer=f=31.25:t=o:w=1:g=8"))
            val (lufs, headroom) = DesktopAudioFilterBuilder.estimateLufsAndHeadroom(st.settings.equaliser, AutoEqProfile.HD650, false, FloatArray(32) { 0.45f }, isPlaying = true); assertTrue(lufs in -28f..-8f); assertTrue(headroom in 0.6f..16f)
        }
    }
    @Test fun `MpvIpcCommands formats get_property, parses time-pos and duration, and selects OS pipe paths`() {
        val cmd = MpvIpcCommands.getProperty("time-pos", 101); assertTrue(cmd.contains(""""get_property","time-pos"""")); assertTrue(cmd.contains(""""request_id":101"""))
        assertEquals(42.75, MpvIpcCommands.parsePropertyDouble("""{"data":42.75,"request_id":101,"error":"success"}""", 101)!!, 1e-4)
        assertNull(MpvIpcCommands.parsePropertyDouble("""{"data":42.75,"request_id":102,"error":"success"}""", 101)); assertNull(MpvIpcCommands.parsePropertyDouble("""{"data":null,"request_id":101,"error":"property unavailable"}""", 101))
        assertEquals("""\\.\pipe\sitara-mpv-abc""", MpvIpcCommands.defaultIpcEndpoint("Windows 11", "C:/Temp", "abc")); assertTrue(MpvIpcCommands.defaultIpcEndpoint("Linux", "/tmp", "abc").endsWith("sitara-mpv-abc.sock"))
    }
    @Test fun `SponsorBlockParser extracts segments and auto-skips when enabled`(@TempDir tempDir: Path) = runTest {
        val segments = SponsorBlockParser.parseSegmentsJson("""[{"segment":[12.5,24.0],"category":"sponsor","UUID":"seg-1"},{"segment":[0.0,6.0],"category":"intro","UUID":"seg-0"}]""")
        assertEquals(2, segments.size); assertEquals("intro", segments[0].category); assertEquals(0L, segments[0].startMs); assertEquals(6_000L, segments[0].endMs); assertEquals("sponsor", segments[1].category)
        assertNotNull(SponsorBlockParser.findSkipSegment(segments, 15_000L, emptySet())); assertNull(SponsorBlockParser.findSkipSegment(segments, 15_000L, setOf("seg-1"))); assertNull(SponsorBlockParser.findSkipSegment(segments, 24_000L, emptySet()))
        withDesktopController(tempDir) { controller, backend -> controller.setSponsorBlockEnabled(true); controller.playTracks(SampleCatalog.tracks.take(2), startIndex = 0); advanceUntilIdle(); backend.advanceBy(1_000L); advanceUntilIdle(); assertTrue(controller.state.value.positionMs >= 9_500L) }
    }
    @Test fun `DesktopDiscordRpc encodes LE IPC frames, builds activity payloads, and safely no-ops without Discord`(@TempDir tempDir: Path) = runTest {
        val packet = DesktopDiscordRpc.encodePacket(DesktopDiscordRpc.OPCODE_HANDSHAKE, """{"v":1}"""); val header = DesktopDiscordRpc.decodeHeader(packet)!!
        assertEquals(DesktopDiscordRpc.OPCODE_HANDSHAKE, header.first); assertEquals(7, header.second); assertEquals("""{"v":1}""", String(packet.copyOfRange(8, packet.size), StandardCharsets.UTF_8))
        assertTrue(DesktopDiscordRpc.candidateSocketPaths("Linux", mapOf("XDG_RUNTIME_DIR" to "/run/user/1000")).any { it.endsWith("/run/user/1000/discord-ipc-0") }); assertEquals("""\\.\pipe\discord-ipc-0""", DesktopDiscordRpc.candidateSocketPaths("Windows 11", emptyMap()).first())
        val missingRpc = DesktopDiscordRpc(transportFactory = { _, _ -> null }); assertFalse(missingRpc.updatePresence("Starlight Drift", "Orchid Lane", "Nocturne", true, 5_000L, 214_000L, 1_700_000_000_000L)); missingRpc.close()
        val sentFrames = mutableListOf<Pair<Int, String>>(); val mockRpc = DesktopDiscordRpc("123456", pidProvider = { 4242L }, transportFactory = { _, _ -> object : DiscordIpcTransport { override fun writePacket(opcode: Int, payloadJson: String) { sentFrames += opcode to payloadJson }; override fun close() = Unit } })
        withDesktopController(tempDir, discordRpc = mockRpc) { controller, _ ->
            controller.setDiscordRpcEnabled(true); controller.playTracks(SampleCatalog.tracks.take(2), 0); advanceUntilIdle()
            assertTrue(sentFrames.size >= 2); assertEquals(DesktopDiscordRpc.OPCODE_HANDSHAKE, sentFrames[0].first); assertTrue(sentFrames[0].second.contains("123456")); assertEquals(DesktopDiscordRpc.OPCODE_FRAME, sentFrames.last().first); assertEquals("SET_ACTIVITY", JsonParser.`object`().from(sentFrames.last().second).getString("cmd"))
        }
    }
    @Test fun `editorial cover engine spans multiple distinct styles across SampleCatalog`() { val styles = SampleCatalog.tracks.map { editorialStyleIndex(it.artwork, it.id) }.toSet(); assertTrue(styles.size >= 5, "Expected at least 5 distinct cover styles across sample tracks, got $styles") }
    @Test fun `DesktopArtworkCache maps sample and explicit covers to real bundled JPEG photography`() {
        assertEquals("/covers/cover_03.jpg", DesktopArtworkCache.bundledCoverResource("sample:cover/cover_03.jpg")); assertEquals("/covers/cover_10.jpg", DesktopArtworkCache.bundledCoverResource("sample:cover/cover_10.jpg")); assertEquals("/covers/cover_05.jpg", DesktopArtworkCache.bundledCoverResource(null, fallbackIndex = 5))
        val albumPaths = SampleCatalog.albums.map { DesktopArtworkCache.bundledCoverResource(it.artwork.imageUrl) }.toSet(); assertEquals(SampleCatalog.albums.size, albumPaths.size, "Expected distinct covers across SampleCatalog albums, got $albumPaths")
        for (i in 1..10) { val bytes = DesktopArtworkCache.loadBundledBytes(null, fallbackIndex = i)!!; assertTrue(bytes.size > 4_000, "Expected real JPEG payload for cover $i"); assertEquals(0xFF.toByte(), bytes[0]); assertEquals(0xD8.toByte(), bytes[1]) }
    }
    @Test fun `DesktopController TV mode toggles cleanly and TvNavState navigates spatial zones`(@TempDir tempDir: Path) = runTest {
        withDesktopController(tempDir) { controller, _ ->
            assertFalse(controller.state.value.isTvModeOpen); controller.setCinemaStageOpen(true); assertTrue(controller.state.value.isCinemaStageOpen); controller.toggleTvMode(); assertTrue(controller.state.value.isTvModeOpen); assertFalse(controller.state.value.isCinemaStageOpen); controller.setTvModeOpen(false); assertFalse(controller.state.value.isTvModeOpen)
            var nav = TvNavState(section = TvSection.HOME, zone = TvFocusZone.ALBUMS, albumIndex = 0); nav = nav.moveRight(5); assertEquals(1, nav.albumIndex); nav = nav.moveLeft(); assertEquals(0, nav.albumIndex); nav = nav.moveLeft(); assertEquals(TvFocusZone.NAV, nav.zone); nav = nav.moveDown(5, 8); assertEquals(TvSection.NOW_PLAYING, nav.section); nav = nav.moveRight(5); assertEquals(TvFocusZone.TRANSPORT, nav.zone)
        }
    }
    @Test fun `DesktopBinaryLocator prioritizes bundled mpv and ffmpeg over system PATH`(@TempDir tempDir: Path) {
        val sysDir = Files.createDirectories(tempDir.resolve("sys"))
        val resDir = Files.createDirectories(tempDir.resolve("resources"))
        val binDir = Files.createDirectories(resDir.resolve("bin"))
        val sysMpv = Files.writeString(sysDir.resolve("mpv"), "#!/bin/sh\n").apply { toFile().setExecutable(true, false) }
        val bundledFfmpeg = Files.writeString(binDir.resolve("ffmpeg"), "#!/bin/sh\n").apply { toFile().setExecutable(true, false) }
        val foundFfmpeg = DesktopBinaryLocator.detect(osName = "Linux", pathEnv = sysDir.toString(), resourcesDir = resDir.toString(), bundledBinOverride = null)
        assertNotNull(foundFfmpeg)
        assertEquals(AudioBackendKind.FFMPEG, foundFfmpeg!!.kind)
        assertTrue(foundFfmpeg.bundled)
        assertEquals(bundledFfmpeg.toAbsolutePath().toString(), foundFfmpeg.executablePath)
        val bundledMpv = Files.writeString(binDir.resolve("mpv"), "#!/bin/sh\n").apply { toFile().setExecutable(true, false) }
        val foundMpv = DesktopBinaryLocator.detect(osName = "Linux", pathEnv = sysDir.toString(), resourcesDir = resDir.toString(), bundledBinOverride = null)
        assertEquals(AudioBackendKind.MPV, foundMpv?.kind)
        assertEquals(bundledMpv.toAbsolutePath().toString(), foundMpv?.executablePath)
        assertTrue(Files.exists(sysMpv))
        val winDir = Files.createDirectories(tempDir.resolve("win"))
        val winMpv = Files.writeString(winDir.resolve("mpv.exe"), "MZ").apply { toFile().setExecutable(true, false) }
        val foundWin = DesktopBinaryLocator.detect(osName = "Windows 11", pathEnv = "", resourcesDir = null, bundledBinOverride = winDir.toString())
        assertEquals(AudioBackendKind.MPV, foundWin?.kind)
        assertTrue(foundWin?.bundled == true)
        assertEquals(winMpv.toAbsolutePath().toString(), foundWin?.executablePath)
    }
    @Test fun `buildFfmpegPcmCommand and FfmpegJavaSoundAudioBackend process PCM blocks cleanly`() {
        val bin = NativeMediaBinary(AudioBackendKind.FFMPEG, "/opt/bin/ffmpeg", bundled = true)
        val cmd = DesktopAudioFilterBuilder.buildFfmpegPcmCommand(bin, "https://example.com/a.opus", 12_500L, PlaybackTuning(speed = 1.25f, semitones = 2), pureBypass = false)
        assertTrue(cmd.containsAll(listOf("-ss", "12.500", "-i", "https://example.com/a.opus", "-f", "s16le", "-ac", "2", "-ar", "48000", "pipe:1")))
        assertTrue(cmd.any { it.contains("atempo=") && it.contains("asetrate=") })
        val pureCmd = DesktopAudioFilterBuilder.buildFfmpegPcmCommand(bin, "https://example.com/a.opus", 0L, PlaybackTuning(speed = 1.5f, semitones = 3), pureBypass = true)
        assertFalse(pureCmd.contains("-af"))
        val path = DesktopSignalPathBuilder.build(StreamFormat("FLAC", 920), AudioBackendKind.FFMPEG, SitaraSettings(), PlaybackTuning())
        assertTrue(path.nodes.any { it.detail.contains("Rust JNI StudioDspChain") })
        fun makeStereoBlock(sample: Short, frames: Int = 64): ByteArray = ByteArray(frames * 4).also { buf ->
            val v = sample.toInt()
            for (i in 0 until frames * 2) {
                buf[i * 2] = (v and 0xFF).toByte()
                buf[i * 2 + 1] = ((v ushr 8) and 0xFF).toByte()
            }
        }
        val pureBuf = makeStereoBlock(10_000)
        FfmpegJavaSoundAudioBackend.processPcmBlock(pureBuf, pureBuf.size, AudioPlaybackTelemetry(volume = 1f, pureBypass = true))
        val pureSample = ((pureBuf[1].toInt() shl 8) or (pureBuf[0].toInt() and 0xFF))
        assertTrue(pureSample in 9_990..10_005, "Expected near-unity pure sample, got $pureSample")
        val halfBuf = makeStereoBlock(10_000)
        FfmpegJavaSoundAudioBackend.processPcmBlock(halfBuf, halfBuf.size, AudioPlaybackTelemetry(volume = 0.5f, pureBypass = true))
        val halfSample = ((halfBuf[1].toInt() shl 8) or (halfBuf[0].toInt() and 0xFF))
        assertTrue(halfSample in 4_950..5_050, "Expected half-volume sample, got $halfSample")
        val muteBuf = makeStereoBlock(10_000)
        FfmpegJavaSoundAudioBackend.processPcmBlock(muteBuf, muteBuf.size, AudioPlaybackTelemetry(volume = 1f, muted = true))
        assertTrue(muteBuf.all { it == 0.toByte() })
    }
}
