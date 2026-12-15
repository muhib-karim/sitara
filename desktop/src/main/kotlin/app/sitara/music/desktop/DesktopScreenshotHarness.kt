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

/** Deterministic headless Skia HiDPI screenshot renderer (`2880×1800` at `Density(2f)`). */
@OptIn(ExperimentalComposeUiApi::class)
object DesktopScreenshotHarness {
    private const val WIDTH_PX = 2880
    private const val HEIGHT_PX = 1800
    private const val SCALE = 2f

    fun renderAll(outputDir: Path): List<Path> {
        Files.createDirectories(outputDir)
        val tmp = Files.createTempDirectory("sitara-desktop-harness-")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val clock = longArrayOf(ZonedDateTime.now().withHour(23).withMinute(15).truncatedTo(ChronoUnit.MINUTES).toInstant().toEpochMilli())
        val backend = ClockSimulationBackend(scope, 50L, { clock[0] }, autoTick = false)
        val ctrl = DesktopController(scope, DesktopStore(tmp) { clock[0] }, backend, fallbackSource = FakeMusicSource(), clock = { clock[0] })

        return try {
            seedShowcaseState(ctrl, backend, clock)
            listOf(
                "desktop_home_stage.png" to {
                    ctrl.navigate(DesktopDestination.HOME); ctrl.setCinemaStageOpen(false); ctrl.closeSignalPath(); ctrl.closePosterStudio()
                    ctrl.selectRightPanelTab(RightPanelTab.LYRICS)
                    ctrl.setDemoMixTransition(DesktopMixTransition(SampleCatalog.tracks[0].title, SampleCatalog.tracks[1].title, AutomixBlend(118, 122, 8), 0.44f, 0.77f, 0.64f, 3_400L))
                },
                "desktop_cinema_lyrics.png" to { ctrl.setDemoMixTransition(null); ctrl.setCinemaStageOpen(true) },
                "desktop_signal_path.png" to { ctrl.setCinemaStageOpen(false); ctrl.navigate(DesktopDestination.EQUALIZER); ctrl.openSignalPath() },
                "desktop_poster_studio.png" to { ctrl.closeSignalPath(); ctrl.navigate(DesktopDestination.HOME); ctrl.openPosterStudio() },
                "desktop_taste_dna.png" to { ctrl.closePosterStudio(); ctrl.navigate(DesktopDestination.LIBRARY); ctrl.selectLibrarySection(LibrarySection.STATS) },
            ).map { (name, setup) -> setup(); captureScene(outputDir.resolve(name), ctrl) }
        } finally {
            ctrl.shutdown(); scope.cancel()
            runCatching { Files.walk(tmp).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
        }
    }

    private fun seedShowcaseState(ctrl: DesktopController, backend: ClockSimulationBackend, clock: LongArray) {
        val tracks = SampleCatalog.tracks
        ctrl.setDarkMode(DarkMode.DARK); ctrl.setPureBlack(false); ctrl.setArtworkColorsAcrossApp(true); ctrl.setReducedMotion(true)
        ctrl.setTransliterationEnabled(true); ctrl.setAutomix(true); ctrl.setCrossfadeSeconds(6)
        ctrl.selectEqualiserPreset(EqualiserPreset.ELECTRONIC); ctrl.setEqualiserSpatialWidth(0.55f); ctrl.setEqualiserBassWarmth(0.35f); ctrl.setPureBypass(false)
        ctrl.createPlaylist("Midnight Acoustics", tracks.take(5))
        ctrl.createPlaylist("Studio Reference", tracks.drop(3).take(5))

        val day = ZonedDateTime.now().truncatedTo(ChronoUnit.DAYS)
        listOf(
            Triple(0, 23, 372_000L), Triple(0, 23, 372_000L), Triple(1, 22, 425_000L), Triple(2, 22, 344_000L), Triple(3, 21, 302_000L),
            Triple(4, 23, 361_000L), Triple(0, 0, 372_000L), Triple(5, 19, 290_000L), Triple(6, 20, 333_000L), Triple(7, 14, 318_000L),
            Triple(8, 16, 275_000L), Triple(9, 23, 401_000L), Triple(10, 1, 356_000L), Triple(1, 21, 425_000L), Triple(3, 23, 302_000L),
        ).forEachIndexed { i, (tIdx, hr, ms) ->
            clock[0] = day.withHour(hr).withMinute((i * 3) % 55).toInstant().toEpochMilli()
            ctrl.recordListen(tracks[tIdx], ms)
        }
        clock[0] = day.withHour(23).withMinute(45).toInstant().toEpochMilli()
        ctrl.playTracks(tracks, 0); ctrl.setDemoStreamFormat(StreamFormat("Opus", 160)); ctrl.setDemoLyrics(buildDemoLyrics())
        backend.seekTo(15_400L); backend.advanceBy(180L); ctrl.dismissBanner()
    }

    private fun buildDemoLyrics(): Lyrics {
        fun w(text: String, s: Long, e: Long) = LyricsWord(text, s, e)
        return Lyrics(
            lines = listOf(
                LyricsLine(4_000L, 8_200L, "Streetlights hum a quiet tune", listOf(w("Streetlights", 4_000L, 5_100L), w("hum", 5_100L, 5_700L), w("a", 5_700L, 6_000L), w("quiet", 6_000L, 7_000L), w("tune", 7_000L, 8_200L)), LyricVoice.LEAD),
                LyricsLine(8_400L, 13_200L, "আকাশ জুড়ে তারার আলোয় ভাসে", voice = LyricVoice.OPPOSITE, backgroundText = "(echoes in the velvet dark)"),
                LyricsLine(13_400L, 18_800L, "Sitara, light the midnight dark", listOf(w("Sitara,", 13_400L, 14_700L), w("light", 14_700L, 15_500L), w("the", 15_500L, 16_000L), w("midnight", 16_000L, 17_400L), w("dark", 17_400L, 18_800L)), LyricVoice.LEAD, backgroundText = "(stay a little longer with the stars)"),
                LyricsLine(19_000L, 23_800L, "আমার সোনার বাংলা সুরে ভেসে যায়", voice = LyricVoice.OPPOSITE),
                LyricsLine(24_000L, 27_400L, "(hold the chorus in your hands)", voice = LyricVoice.BACKGROUND),
                LyricsLine(27_600L, 32_600L, "We were never out of time, just glowing out of line", voice = LyricVoice.LEAD),
            ),
            synced = true, source = "Sitara Sync", licensor = "APEX Studio Demo",
        )
    }

    private fun captureScene(outputFile: Path, controller: DesktopController): Path {
        val scene = ImageComposeScene(WIDTH_PX, HEIGHT_PX, Density(SCALE), Dispatchers.Unconfined) { SitaraDesktopApp(controller, autoHideCinemaHud = false) }
        return try {
            scene.render(0L); scene.render(320_000_000L)
            scene.render(640_000_000L).use { img -> (img.encodeToData(EncodedImageFormat.PNG) ?: error("Failed to encode PNG for ${outputFile.fileName}")).use { Files.write(outputFile, it.bytes) } }
            outputFile
        } finally {
            scene.close()
        }
    }
}

fun main(args: Array<String>) {
    val targetDir = Paths.get(args.firstOrNull()?.takeIf(String::isNotBlank) ?: "/tmp/sitara-desktop-screens")
    val files = DesktopScreenshotHarness.renderAll(targetDir)
    println("Rendered ${files.size} Sitara Desktop HiDPI screenshots into ${targetDir.toAbsolutePath()}:")
    files.forEach { println("  - ${it.toAbsolutePath()} (${Files.size(it) / 1024} KB)") }
}
