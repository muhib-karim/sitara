package app.sitara.music.desktop

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat

/**
 * Deterministic headless Skia HiDPI screenshot renderer for Sitara Desktop.
 *
 * Uses Compose Multiplatform's [ImageComposeScene] at `2880×1800` physical pixels (`Density(2f)` ->
 * crisp `1440×900` logical Retina desktop viewport) with zero window or display server requirement.
 *
 * Usage:
 * - `./gradlew :desktop:renderDesktopScreenshots -PscreenshotDir=/tmp/sitara-desktop-screens`
 * - `java -cp <classpath> app.sitara.music.desktop.DesktopScreenshotHarnessKt /tmp/sitara-desktop-screens`
 */
@OptIn(ExperimentalComposeUiApi::class)
object DesktopScreenshotHarness {
    private const val WIDTH_PX = 2880
    private const val HEIGHT_PX = 1800
    private const val SCALE = 2f

    fun renderAll(outputDir: Path): List<Path> {
        Files.createDirectories(outputDir)
        val tempConfigDir = Files.createTempDirectory("sitara-desktop-harness-")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val clockHolder = longArrayOf(
            ZonedDateTime.now().withHour(23).withMinute(15).truncatedTo(ChronoUnit.MINUTES).toInstant().toEpochMilli(),
        )
        val backend = ClockSimulationBackend(
            scope = scope,
            tickIntervalMs = 50L,
            clock = { clockHolder[0] },
            autoTick = false,
        )
        val store = DesktopStore(configDir = tempConfigDir, clock = { clockHolder[0] })
        val controller = DesktopController(
            scope = scope,
            store = store,
            audioBackend = backend,
            fallbackSource = FakeMusicSource(),
            clock = { clockHolder[0] },
        )

        val written = mutableListOf<Path>()
        try {
            seedRichShowcaseState(controller, backend, clockHolder)

            // 1. Main 3-pane macOS Liquid Glass stage with Home + Lyrics + Travelling Glass Tab Lens + Mix-Transition Pill.
            controller.navigate(DesktopDestination.HOME)
            controller.setCinemaStageOpen(false)
            controller.closeSignalPath()
            controller.closePosterStudio()
            controller.selectRightPanelTab(RightPanelTab.LYRICS)
            controller.setDemoMixTransition(
                DesktopMixTransition(
                    outgoingTitle = SampleCatalog.tracks[0].title,
                    incomingTitle = SampleCatalog.tracks[1].title,
                    blend = AutomixBlend(fromBpm = 118, toBpm = 122, bars = 8),
                    progress = 0.44f,
                    outgoingGain = 0.77f,
                    incomingGain = 0.64f,
                    remainingMs = 3_400L,
                ),
            )
            written.add(captureScene(outputDir.resolve("desktop_home_stage.png"), controller))

            // 2. Full-window 10-Foot Living Cinema Stage with SkSL artwork mesh & giant 30.sp duet karaoke lyrics.
            controller.setDemoMixTransition(null)
            controller.setCinemaStageOpen(true)
            written.add(captureScene(outputDir.resolve("desktop_cinema_lyrics.png"), controller))

            // 3. 5-Node Animated Photon Signal Path Modal over 10-Band Studio Equalizer & Spatial Soundstage.
            controller.setCinemaStageOpen(false)
            controller.navigate(DesktopDestination.EQUALIZER)
            controller.openSignalPath()
            written.add(captureScene(outputDir.resolve("desktop_signal_path.png"), controller))

            // 4. 4-Style High-DPI Editorial Lyrics Poster Studio modal with live preview.
            controller.closeSignalPath()
            controller.navigate(DesktopDestination.HOME)
            controller.openPosterStudio()
            written.add(captureScene(outputDir.resolve("desktop_poster_studio.png"), controller))

            // 5. Zero-Cloud Sonic DNA & Library Listening Stats stage.
            controller.closePosterStudio()
            controller.navigate(DesktopDestination.LIBRARY)
            controller.selectLibrarySection(LibrarySection.STATS)
            written.add(captureScene(outputDir.resolve("desktop_taste_dna.png"), controller))

            return written
        } finally {
            controller.shutdown()
            scope.cancel()
            runCatching {
                Files.walk(tempConfigDir)
                    .sorted(Comparator.reverseOrder())
                    .forEach(Files::deleteIfExists)
            }
        }
    }

    private fun seedRichShowcaseState(
        controller: DesktopController,
        backend: ClockSimulationBackend,
        clockHolder: LongArray,
    ) {
        val tracks = SampleCatalog.tracks
        controller.setDarkMode(DarkMode.DARK)
        controller.setPureBlack(false)
        controller.setArtworkColorsAcrossApp(true)
        controller.setReducedMotion(true)
        controller.setTransliterationEnabled(true)
        controller.setAutomix(true)
        controller.setCrossfadeSeconds(6)

        // Sculpt a rich studio EQ + Spatial Soundstage curve so Signal Path & Sonic DNA shine.
        controller.selectEqualiserPreset(EqualiserPreset.ELECTRONIC)
        controller.setEqualiserSpatialWidth(0.55f)
        controller.setEqualiserBassWarmth(0.35f)
        controller.setPureBypass(false)

        // Seed curated playlists in the sidebar.
        controller.createPlaylist("Midnight Acoustics", tracks.take(5))
        controller.createPlaylist("Studio Reference", tracks.drop(3).take(5))

        // Populate realistic multi-hour listening history for rich ListeningStats & Zero-Cloud Sonic DNA.
        val baseDay = ZonedDateTime.now().truncatedTo(ChronoUnit.DAYS)
        val listeningSessions = listOf(
            Triple(tracks[0], 23, 372_000L),
            Triple(tracks[0], 23, 372_000L),
            Triple(tracks[1], 22, 425_000L),
            Triple(tracks[2], 22, 344_000L),
            Triple(tracks[3], 21, 302_000L),
            Triple(tracks[4], 23, 361_000L),
            Triple(tracks[0], 0, 372_000L),
            Triple(tracks[5], 19, 290_000L),
            Triple(tracks[6], 20, 333_000L),
            Triple(tracks[7], 14, 318_000L),
            Triple(tracks[8], 16, 275_000L),
            Triple(tracks[9], 23, 401_000L),
            Triple(tracks[10], 1, 356_000L),
            Triple(tracks[1], 21, 425_000L),
            Triple(tracks[3], 23, 302_000L),
        )
        listeningSessions.forEachIndexed { idx, (track, hour, listenedMs) ->
            clockHolder[0] = baseDay.withHour(hour).withMinute((idx * 3) % 55).toInstant().toEpochMilli()
            controller.recordListen(track, listenedMs)
        }
        clockHolder[0] = baseDay.withHour(23).withMinute(45).toInstant().toEpochMilli()

        // Start playback on Starlit Avenue and advance to an active duet karaoke chorus line.
        controller.playTracks(tracks, startIndex = 0)
        controller.setDemoStreamFormat(StreamFormat(codec = "Opus", bitrateKbps = 160))
        controller.setDemoLyrics(buildRichBilingualDuetLyrics())
        backend.seekTo(15_400L)
        backend.advanceBy(180L)
        controller.dismissBanner()
    }

    private fun buildRichBilingualDuetLyrics(): Lyrics = Lyrics(
        lines = listOf(
            LyricsLine(
                startMs = 4_000L,
                endMs = 8_200L,
                text = "Streetlights hum a quiet tune",
                words = listOf(
                    LyricsWord("Streetlights", 4_000L, 5_100L),
                    LyricsWord("hum", 5_100L, 5_700L),
                    LyricsWord("a", 5_700L, 6_000L),
                    LyricsWord("quiet", 6_000L, 7_000L),
                    LyricsWord("tune", 7_000L, 8_200L),
                ),
                voice = LyricVoice.LEAD,
            ),
            LyricsLine(
                startMs = 8_400L,
                endMs = 13_200L,
                text = "আকাশ জুড়ে তারার আলোয় ভাসে",
                voice = LyricVoice.OPPOSITE,
                backgroundText = "(echoes in the velvet dark)",
            ),
            LyricsLine(
                startMs = 13_400L,
                endMs = 18_800L,
                text = "Sitara, light the midnight dark",
                words = listOf(
                    LyricsWord("Sitara,", 13_400L, 14_700L),
                    LyricsWord("light", 14_700L, 15_500L),
                    LyricsWord("the", 15_500L, 16_000L),
                    LyricsWord("midnight", 16_000L, 17_400L),
                    LyricsWord("dark", 17_400L, 18_800L),
                ),
                voice = LyricVoice.LEAD,
                backgroundText = "(stay a little longer with the stars)",
            ),
            LyricsLine(
                startMs = 19_000L,
                endMs = 23_800L,
                text = "আমার সোনার বাংলা সুরে ভেসে যায়",
                voice = LyricVoice.OPPOSITE,
            ),
            LyricsLine(
                startMs = 24_000L,
                endMs = 27_400L,
                text = "(hold the chorus in your hands)",
                voice = LyricVoice.BACKGROUND,
            ),
            LyricsLine(
                startMs = 27_600L,
                endMs = 32_600L,
                text = "We were never out of time, just glowing out of line",
                voice = LyricVoice.LEAD,
            ),
        ),
        synced = true,
        source = "Sitara Sync",
        licensor = "APEX Studio Demo",
    )

    private fun captureScene(outputFile: Path, controller: DesktopController): Path {
        val scene = ImageComposeScene(
            width = WIDTH_PX,
            height = HEIGHT_PX,
            density = Density(SCALE),
            coroutineContext = Dispatchers.Unconfined,
        ) {
            SitaraDesktopApp(
                controller = controller,
                autoHideCinemaHud = false,
            )
        }
        try {
            // Warm up layout, animations, and SkSL/Canvas layers across 3 deterministic frame ticks.
            scene.render(0L)
            scene.render(320_000_000L)
            val image = scene.render(640_000_000L)
            try {
                val data = image.encodeToData(EncodedImageFormat.PNG)
                    ?: error("Failed to encode PNG for ${outputFile.fileName}")
                data.use { Files.write(outputFile, it.bytes) }
            } finally {
                image.close()
            }
            return outputFile
        } finally {
            scene.close()
        }
    }
}

fun main(args: Array<String>) {
    val targetDir = Paths.get(args.firstOrNull()?.takeIf { it.isNotBlank() } ?: "/tmp/sitara-desktop-screens")
    val files = DesktopScreenshotHarness.renderAll(targetDir)
    println("Rendered ${files.size} Sitara Desktop HiDPI screenshots into ${targetDir.toAbsolutePath()}:")
    files.forEach { file ->
        val sizeKb = Files.size(file) / 1024
        println("  - ${file.toAbsolutePath()} ($sizeKb KB)")
    }
}
