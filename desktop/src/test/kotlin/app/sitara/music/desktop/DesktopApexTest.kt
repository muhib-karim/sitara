package app.sitara.music.desktop

import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.computeSonicDna
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import java.io.ByteArrayInputStream
import java.nio.file.Path
import java.time.ZoneOffset
import java.time.ZonedDateTime
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

@OptIn(ExperimentalCoroutinesApi::class)
class DesktopApexTest {
    private fun TestScope.createController(tempDir: Path): Pair<DesktopController, ClockSimulationBackend> {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val store = DesktopStore(configDir = tempDir)
        val backend = ClockSimulationBackend(scope = scope, tickIntervalMs = 50L, autoTick = false)
        val controller = DesktopController(
            scope = scope,
            store = store,
            audioBackend = backend,
            fallbackSource = FakeMusicSource(),
        )
        return controller to backend
    }

    @Test
    fun `DesktopPosterExporter produces valid high-DPI PNG bytes across all 4 styles and Taste DNA`() {
        val track = SampleCatalog.tracks.first()
        val sampleLines = listOf(
            "Sitara, light the midnight dark",
            "আমার সোনার বাংলা সুরে ভেসে যায়",
            "We were never out of time",
        )
        val translits = listOf(
            null,
            "amar shonar bangla shure bheshe jay",
            null,
        )

        // Verify all 4 Lyrics Poster styles at 4:5 (1080x1350) and Liquid Glass at 9:16 (1080x1920).
        LyricsPosterStyle.entries.forEach { style ->
            val png = DesktopPosterExporter.renderLyricsPosterPng(
                LyricsPosterRequest(
                    track = track,
                    lines = sampleLines,
                    transliterations = translits,
                    style = style,
                    aspect = PosterAspect.PORTRAIT_4_5,
                    includeTransliteration = true,
                ),
            )
            assertValidPng(png, expectedWidth = 1080, expectedHeight = 1350)
        }

        val storyPng = DesktopPosterExporter.renderLyricsPosterPng(
            LyricsPosterRequest(
                track = track,
                lines = sampleLines.take(2),
                transliterations = translits.take(2),
                style = LyricsPosterStyle.NEON_MESH,
                aspect = PosterAspect.STORY_9_16,
                includeTransliteration = true,
            ),
        )
        assertValidPng(storyPng, expectedWidth = 1080, expectedHeight = 1920)

        // Verify Zero-Cloud Taste DNA / Sonic Aura Replay Card PNG.
        val nowMs = ZonedDateTime.of(2026, 12, 7, 23, 0, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()
        val songs = SampleCatalog.tracks.take(4).mapIndexed { idx, t ->
            SongTotal(track = t, plays = 5 - idx, listenedMs = (5 - idx) * t.durationMs, lastPlayedAt = nowMs)
        }
        val listens = songs.map { TimedListen(startedAtMs = nowMs, listenedMs = it.listenedMs) }
        val stats = ListeningStats.of(songs, listens, ZoneOffset.UTC)
        val dna = computeSonicDna(stats)

        val dnaPng = DesktopPosterExporter.renderTasteDnaPng(
            TasteDnaCardRequest(
                dna = dna,
                stats = stats,
                rangeLabel = "All time",
                aspect = PosterAspect.PORTRAIT_4_5,
            ),
        )
        assertValidPng(dnaPng, expectedWidth = 1080, expectedHeight = 1350)
    }

    @Test
    fun `AudioSignalPath and audio filtergraph reflect 1-tap Pure Bypass toggle and persist cleanly`(@TempDir tempDir: Path) = runTest {
        val (controller, backend) = createController(tempDir)
        advanceUntilIdle()

        controller.playTracks(SampleCatalog.tracks.take(3), startIndex = 0)
        advanceUntilIdle()
        controller.setDemoStreamFormat(StreamFormat(codec = "Opus", bitrateKbps = 160))
        controller.selectEqualiserPreset(EqualiserPreset.BASS_BOOST)
        controller.setEqualiserSpatialWidth(0.5f)
        controller.setEqualiserBassWarmth(0.4f)

        // DSP active state.
        val dspState = controller.state.value
        assertFalse(dspState.settings.pureBypass)
        assertEquals("DSP", dspState.signalPath.compactBadge)
        assertEquals(5, dspState.signalPath.nodes.size)
        val dspNodeBefore = dspState.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }
        assertEquals(SignalNodeStatus.ENHANCED, dspNodeBefore.status)
        assertNotNull(
            DesktopAudioFilterBuilder.buildFilterGraph(
                equaliser = dspState.settings.equaliser,
                tuning = PlaybackTuning(),
                pureBypass = false,
            ),
        )

        // Engage Pure Bypass -> lavfi filtergraph becomes null, DSP node marked BYPASSED, badge becomes PURE.
        controller.togglePureBypass()
        val pureState = controller.state.value
        assertTrue(pureState.settings.pureBypass)
        assertTrue(pureState.signalPath.pureBypass)
        assertTrue(backend.telemetry.value.pureBypass)
        assertEquals("PURE", pureState.signalPath.compactBadge)
        val dspNodeBypassed = pureState.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }
        assertEquals(SignalNodeStatus.BYPASSED, dspNodeBypassed.status)
        assertNull(
            DesktopAudioFilterBuilder.buildFilterGraph(
                equaliser = pureState.settings.equaliser,
                tuning = PlaybackTuning(speed = 1.25f, semitones = 2),
                pureBypass = true,
            ),
        )
        assertEquals("OPUS 160k · PURE", DesktopSignalPathBuilder.dockBadgeText(pureState.streamFormat, pureState.signalPath))

        // Persistence round-trip through DesktopStore.
        val store = DesktopStore(configDir = tempDir)
        val reloaded = store.load()
        assertTrue(reloaded.settings.pureBypass)

        // Disengage Pure Bypass -> DSP chain returns immediately.
        controller.setPureBypass(false)
        val restored = controller.state.value
        assertFalse(restored.settings.pureBypass)
        assertEquals("DSP", restored.signalPath.compactBadge)
        assertEquals(SignalNodeStatus.ENHANCED, restored.signalPath.nodes.first { it.kind == SignalNodeKind.DSP }.status)

        controller.shutdown()
    }

    @Test
    fun `AutoMix equal-power gain math conserves power and triggers mix transition near track end`(@TempDir tempDir: Path) = runTest {
        // Equal-power law: out^2 + in^2 == 1.0 across the entire crossfade curve.
        val samples = listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 0.9f, 1f)
        samples.forEach { p ->
            val (outGain, inGain) = DesktopAutoMixMath.equalPowerGains(p)
            val powerSum = outGain * outGain + inGain * inGain
            assertEquals(1.0f, powerSum, 1e-4f, "Equal-power conservation failed at progress=$p")
        }

        val (startOut, startIn) = DesktopAutoMixMath.equalPowerGains(0f)
        assertEquals(1f, startOut, 1e-5f)
        assertEquals(0f, startIn, 1e-5f)

        val (midOut, midIn) = DesktopAutoMixMath.equalPowerGains(0.5f)
        assertEquals(0.7071f, midOut, 1e-3f)
        assertEquals(0.7071f, midIn, 1e-3f)

        val (endOut, endIn) = DesktopAutoMixMath.equalPowerGains(1f)
        assertEquals(0f, endOut, 1e-5f)
        assertEquals(1f, endIn, 1e-5f)

        assertEquals(6_000L, DesktopAutoMixMath.effectiveWindowMs(automix = true, crossfadeSeconds = 0))
        assertEquals(8_000L, DesktopAutoMixMath.effectiveWindowMs(automix = false, crossfadeSeconds = 8))
        assertEquals(0L, DesktopAutoMixMath.effectiveWindowMs(automix = false, crossfadeSeconds = 0))

        // Controller integration: entering the AutoMix tail window publishes mixTransition & equal-power gain.
        val (controller, backend) = createController(tempDir)
        advanceUntilIdle()
        controller.setAutomix(true)
        val tracks = SampleCatalog.tracks.take(3)
        controller.playTracks(tracks, startIndex = 0)
        advanceUntilIdle()

        val duration = tracks[0].durationMs
        backend.seekTo(duration - 3_000L)
        advanceUntilIdle()

        val mix = controller.state.value.mixTransition
        assertNotNull(mix)
        assertEquals(tracks[0].title, mix!!.outgoingTitle)
        assertEquals(tracks[1].title, mix.incomingTitle)
        assertTrue(mix.progress in 0.45f..0.55f)
        assertTrue(backend.telemetry.value.crossfadeGain in 0.65f..0.76f)

        // Pure Bypass immediately cancels active AutoMix gain attenuation.
        controller.setPureBypass(true)
        assertNull(controller.state.value.mixTransition)
        assertEquals(1f, backend.telemetry.value.crossfadeGain, 1e-4f)

        controller.shutdown()
    }

    @Test
    fun `SkSL shader source is valid and builds or falls back cleanly`() {
        assertTrue(DesktopShaders.ATMOSPHERIC_MESH_SKSL.contains("smootherStep"))
        assertTrue(DesktopShaders.ATMOSPHERIC_MESH_SKSL.contains("0.2126"))
        // Must never throw regardless of headless/GPU availability.
        DesktopShaders.buildAtmosphericShaderBrush(
            width = 1440f,
            height = 900f,
            timeSec = 1.2f,
            energy = 0.5f,
            dark = true,
            intensity = 1.1f,
            base = DesktopColors.Obsidian,
            c1 = DesktopColors.Crimson,
            c2 = DesktopColors.Saffron,
            c3 = DesktopColors.CrimsonBright,
            c4 = DesktopColors.GlassSurface,
        )
        assertEquals(DesktopColors.StarlightGold, DesktopColors.Saffron)
        // Verify SitaraSettings default remains pureBypass = false.
        assertFalse(SitaraSettings().pureBypass)
    }

    @Test
    fun `Sitara v4 NOVA settings, Sing vocal cut, bs2b crossfeed, A-B loop, and harmonic queue persist cleanly`(@TempDir tempDir: Path) = runTest {
        val (controller, backend) = createController(tempDir)
        advanceUntilIdle()
        val tracks = SampleCatalog.tracks.take(4)
        controller.playTracks(tracks, 0)
        advanceUntilIdle()

        controller.setSurfaceMaterial(SurfaceMaterial.STUDIO_MINIMAL)
        controller.setAmbientIntensity(0.95f)
        controller.setVocalCut(0.65f)
        controller.setCrossfeed(CrossfeedMode.STUDIO)

        val st = controller.state.value
        assertEquals(SurfaceMaterial.STUDIO_MINIMAL, st.settings.surfaceMaterial)
        assertEquals(0.95f, st.settings.ambientIntensity, 1e-3f)
        assertEquals(0.65f, st.settings.vocalCut, 1e-3f)
        assertEquals(CrossfeedMode.STUDIO, st.settings.crossfeed)
        assertNotNull(st.currentCamelotKey)

        val af = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = st.settings.equaliser,
            tuning = PlaybackTuning(),
            pureBypass = false,
            vocalCut = st.settings.vocalCut,
            crossfeed = st.settings.crossfeed,
        )
        assertNotNull(af)
        assertTrue(af!!.contains("stereotools="))
        assertTrue(af.contains("bs2b=profile=cmoy"))

        // Practice A-B Loop seeks back cleanly to startMs on passing endMs.
        controller.setLoopRange(LoopRange(4_000L, 9_000L))
        assertEquals(LoopRange(4_000L, 9_000L), controller.state.value.loopRange)
        backend.seekTo(8_900L)
        backend.advanceBy(250L)
        advanceUntilIdle()
        assertEquals(4_000L, controller.state.value.positionMs)

        controller.clearLoopRange()
        assertNull(controller.state.value.loopRange)

        // Harmonic queue reorder preserves current track and all up-next entries.
        controller.sortQueueHarmonically()
        assertEquals(tracks[0].id, controller.state.value.currentTrack?.id)
        assertEquals(tracks.size, controller.state.value.queue.entries.size)

        // Verify store persistence round-trip for v4 settings.
        val reloaded = DesktopStore(configDir = tempDir).load()
        assertEquals(SurfaceMaterial.STUDIO_MINIMAL, reloaded.settings.surfaceMaterial)
        assertEquals(0.95f, reloaded.settings.ambientIntensity, 1e-3f)
        assertEquals(0.65f, reloaded.settings.vocalCut, 1e-3f)
        assertEquals(CrossfeedMode.STUDIO, reloaded.settings.crossfeed)

        controller.shutdown()
    }

    private fun assertValidPng(bytes: ByteArray, expectedWidth: Int, expectedHeight: Int) {
        assertTrue(bytes.size > 1_024, "Expected substantial PNG payload, got ${bytes.size} bytes")
        val magic = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        magic.forEachIndexed { idx, expected ->
            assertEquals(expected, bytes[idx], "PNG magic byte mismatch at index $idx")
        }
        val decoded = ImageIO.read(ByteArrayInputStream(bytes))
        assertNotNull(decoded, "ImageIO failed to decode exported PNG bytes")
        assertEquals(expectedWidth, decoded.width)
        assertEquals(expectedHeight, decoded.height)
    }
}
