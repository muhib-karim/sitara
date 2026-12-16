package app.sitara.music.desktop

import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import com.grack.nanojson.JsonParser
import java.nio.charset.StandardCharsets
import java.nio.file.Path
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
class DesktopV5FeaturesTest {
    private fun TestScope.createController(
        tempDir: Path,
        discordRpc: DesktopDiscordRpc? = DesktopDiscordRpc(transportFactory = { _, _ -> null }),
    ): Pair<DesktopController, ClockSimulationBackend> {
        val scope = CoroutineScope(backgroundScope.coroutineContext + UnconfinedTestDispatcher(testScheduler))
        val store = DesktopStore(configDir = tempDir)
        val backend = ClockSimulationBackend(scope = scope, tickIntervalMs = 50L, autoTick = false)
        val controller = DesktopController(
            scope = scope,
            store = store,
            audioBackend = backend,
            fallbackSource = FakeMusicSource(),
            discordRpc = discordRpc,
        )
        return controller to backend
    }

    @Test
    fun `AutoEqProfile sums with equalizer bands, updates Signal Path, and feeds LUFS meter`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        controller.setEqualiserBand(0, 4)
        controller.setAutoEqProfile(AutoEqProfile.HD650)

        val st = controller.state.value
        assertEquals(AutoEqProfile.HD650, st.autoEqProfile)
        assertTrue(st.signalPath.nodes.any { it.activeBadges.any { b -> b.contains("AutoEQ") } })

        val combined = DesktopAudioFilterBuilder.effectiveBands(st.settings.equaliser, AutoEqProfile.HD650)
        assertEquals(8, combined[0])
        val af = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = st.settings.equaliser,
            tuning = PlaybackTuning(),
            autoEq = AutoEqProfile.HD650,
        )
        assertNotNull(af)
        assertTrue(af!!.contains("equalizer=f=31.25:t=o:w=1:g=8"))

        val (lufs, headroom) = DesktopAudioFilterBuilder.estimateLufsAndHeadroom(
            equaliser = st.settings.equaliser,
            autoEq = AutoEqProfile.HD650,
            pureBypass = false,
            spectrum = FloatArray(32) { 0.45f },
            isPlaying = true,
        )
        assertTrue(lufs in -28f..-8f)
        assertTrue(headroom in 0.6f..16f)

        controller.shutdown()
    }

    @Test
    fun `MpvIpcCommands formats get_property, parses time-pos and duration, and selects OS pipe paths`() {
        val cmd = MpvIpcCommands.getProperty("time-pos", 101)
        assertTrue(cmd.contains(""""get_property","time-pos""""))
        assertTrue(cmd.contains(""""request_id":101"""))

        assertEquals(42.75, MpvIpcCommands.parsePropertyDouble("""{"data":42.75,"request_id":101,"error":"success"}""", 101)!!, 1e-4)
        assertNull(MpvIpcCommands.parsePropertyDouble("""{"data":42.75,"request_id":102,"error":"success"}""", 101))
        assertNull(MpvIpcCommands.parsePropertyDouble("""{"data":null,"request_id":101,"error":"property unavailable"}""", 101))

        val winPipe = MpvIpcCommands.defaultIpcEndpoint(osName = "Windows 11", tempDir = "C:/Temp", idSuffix = "abc")
        assertEquals("""\\.\pipe\sitara-mpv-abc""", winPipe)

        val unixSock = MpvIpcCommands.defaultIpcEndpoint(osName = "Linux", tempDir = "/tmp", idSuffix = "abc")
        assertTrue(unixSock.endsWith("sitara-mpv-abc.sock"))
    }

    @Test
    fun `SponsorBlockParser extracts segments and auto-skips when enabled`(@TempDir tempDir: Path) = runTest {
        val sampleJson = """
            [
              {"segment":[12.5,24.0],"category":"sponsor","UUID":"seg-1"},
              {"segment":[0.0,6.0],"category":"intro","UUID":"seg-0"}
            ]
        """.trimIndent()
        val segments = SponsorBlockParser.parseSegmentsJson(sampleJson)
        assertEquals(2, segments.size)
        assertEquals("intro", segments[0].category)
        assertEquals(0L, segments[0].startMs)
        assertEquals(6_000L, segments[0].endMs)
        assertEquals("sponsor", segments[1].category)

        assertNotNull(SponsorBlockParser.findSkipSegment(segments, 15_000L, emptySet()))
        assertNull(SponsorBlockParser.findSkipSegment(segments, 15_000L, setOf("seg-1")))
        assertNull(SponsorBlockParser.findSkipSegment(segments, 24_000L, emptySet()))

        // Integration: SampleCatalog first track (tr-01) has a demo intro [0, 9500ms] that auto-skips when SponsorBlock is on.
        val (controller, backend) = createController(tempDir)
        advanceUntilIdle()
        controller.setSponsorBlockEnabled(true)
        controller.playTracks(SampleCatalog.tracks.take(2), startIndex = 0)
        advanceUntilIdle()

        backend.advanceBy(1_000L)
        advanceUntilIdle()
        assertTrue(controller.state.value.positionMs >= 9_500L)
        controller.shutdown()
    }

    @Test
    fun `DesktopDiscordRpc encodes LE IPC frames, builds activity payloads, and safely no-ops without Discord`(@TempDir tempDir: Path) = runTest {
        val packet = DesktopDiscordRpc.encodePacket(DesktopDiscordRpc.OPCODE_HANDSHAKE, """{"v":1}""")
        val header = DesktopDiscordRpc.decodeHeader(packet)
        assertNotNull(header)
        assertEquals(DesktopDiscordRpc.OPCODE_HANDSHAKE, header!!.first)
        assertEquals(7, header.second)
        assertEquals("""{"v":1}""", String(packet.copyOfRange(8, packet.size), StandardCharsets.UTF_8))

        val linuxPaths = DesktopDiscordRpc.candidateSocketPaths("Linux", mapOf("XDG_RUNTIME_DIR" to "/run/user/1000"))
        assertTrue(linuxPaths.any { it.endsWith("/run/user/1000/discord-ipc-0") })
        val winPaths = DesktopDiscordRpc.candidateSocketPaths("Windows 11", emptyMap())
        assertEquals("""\\.\pipe\discord-ipc-0""", winPaths.first())

        // Missing Discord process must return false silently without throwing.
        val missingRpc = DesktopDiscordRpc(transportFactory = { _, _ -> null })
        assertFalse(missingRpc.updatePresence("Starlight Drift", "Orchid Lane", "Nocturne", true, 5_000L, 214_000L, 1_700_000_000_000L))
        missingRpc.close()

        // Connected mock transport captures handshake + SET_ACTIVITY frames cleanly.
        val sentFrames = mutableListOf<Pair<Int, String>>()
        val mockRpc = DesktopDiscordRpc(
            clientId = "123456",
            pidProvider = { 4242L },
            transportFactory = { _, _ ->
                object : DiscordIpcTransport {
                    override fun writePacket(opcode: Int, payloadJson: String) {
                        sentFrames += opcode to payloadJson
                    }

                    override fun close() = Unit
                }
            },
        )
        val (controller, _) = createController(tempDir, discordRpc = mockRpc)
        advanceUntilIdle()
        controller.setDiscordRpcEnabled(true)
        controller.playTracks(SampleCatalog.tracks.take(2), 0)
        advanceUntilIdle()

        assertTrue(sentFrames.size >= 2)
        assertEquals(DesktopDiscordRpc.OPCODE_HANDSHAKE, sentFrames[0].first)
        assertTrue(sentFrames[0].second.contains("123456"))
        assertEquals(DesktopDiscordRpc.OPCODE_FRAME, sentFrames.last().first)
        val parsed = JsonParser.`object`().from(sentFrames.last().second)
        assertEquals("SET_ACTIVITY", parsed.getString("cmd"))
        controller.shutdown()
    }

    @Test
    fun `editorial cover engine spans multiple distinct styles across SampleCatalog`() {
        val styles = SampleCatalog.tracks.map { editorialStyleIndex(it.artwork, it.id) }.toSet()
        assertTrue(styles.size >= 5, "Expected at least 5 distinct cover styles across sample tracks, got $styles")
    }

    @Test
    fun `DesktopArtworkCache maps sample and explicit covers to real bundled JPEG photography`() {
        assertEquals("/covers/cover_03.jpg", DesktopArtworkCache.bundledCoverResource("sample:cover/cover_03.jpg"))
        assertEquals("/covers/cover_10.jpg", DesktopArtworkCache.bundledCoverResource("sample:cover/cover_10.jpg"))
        assertEquals("/covers/cover_05.jpg", DesktopArtworkCache.bundledCoverResource(null, fallbackIndex = 5))

        val albumPaths = SampleCatalog.albums.map { DesktopArtworkCache.bundledCoverResource(it.artwork.imageUrl) }.toSet()
        assertEquals(SampleCatalog.albums.size, albumPaths.size, "Expected distinct covers across SampleCatalog albums, got $albumPaths")

        for (i in 1..10) {
            val bytes = DesktopArtworkCache.loadBundledBytes(null, fallbackIndex = i)
            assertNotNull(bytes, "Missing bundled cover resource $i")
            assertTrue(bytes!!.size > 4_000, "Expected real JPEG payload for cover $i")
            assertEquals(0xFF.toByte(), bytes[0])
            assertEquals(0xD8.toByte(), bytes[1])
        }
    }

    @Test
    fun `DesktopController TV mode toggles cleanly and TvNavState navigates spatial zones`(@TempDir tempDir: Path) = runTest {
        val (controller, _) = createController(tempDir)
        advanceUntilIdle()

        assertFalse(controller.state.value.isTvModeOpen)
        controller.setCinemaStageOpen(true)
        assertTrue(controller.state.value.isCinemaStageOpen)

        controller.toggleTvMode()
        assertTrue(controller.state.value.isTvModeOpen)
        assertFalse(controller.state.value.isCinemaStageOpen)

        controller.setTvModeOpen(false)
        assertFalse(controller.state.value.isTvModeOpen)

        var nav = TvNavState(section = TvSection.HOME, zone = TvFocusZone.ALBUMS, albumIndex = 0)
        nav = nav.moveRight(albumCount = 5)
        assertEquals(1, nav.albumIndex)
        nav = nav.moveLeft()
        assertEquals(0, nav.albumIndex)
        nav = nav.moveLeft()
        assertEquals(TvFocusZone.NAV, nav.zone)
        nav = nav.moveDown(albumCount = 5, trackCount = 8)
        assertEquals(TvSection.NOW_PLAYING, nav.section)
        nav = nav.moveRight(albumCount = 5)
        assertEquals(TvFocusZone.TRANSPORT, nav.zone)

        controller.shutdown()
    }
}
