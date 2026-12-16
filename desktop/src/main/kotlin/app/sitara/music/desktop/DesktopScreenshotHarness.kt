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
import javax.swing.SwingUtilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat

/** Deterministic headless Skia HiDPI screenshot renderer (`2880×1800` at `Density(2f)`). */
@OptIn(ExperimentalComposeUiApi::class)
object DesktopScreenshotHarness {
    fun renderAll(outputDir: Path): List<Path> {
        Files.createDirectories(outputDir); val tmp = Files.createTempDirectory("sitara-desktop-harness-")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val clock = longArrayOf(ZonedDateTime.now().withHour(23).withMinute(15).truncatedTo(ChronoUnit.MINUTES).toInstant().toEpochMilli())
        val backend = ClockSimulationBackend(scope, 50L, { clock[0] }, autoTick = false)
        val ctrl = DesktopController(scope, DesktopStore(tmp) { clock[0] }, backend, fallbackSource = FakeMusicSource(), clock = { clock[0] })
        return try {
            seedShowcaseState(ctrl, backend, clock)
            listOf(
                "desktop_home_stage.png" to { ctrl.setTvModeOpen(false); ctrl.navigate(DesktopDestination.HOME); ctrl.setCinemaStageOpen(false); ctrl.closeSignalPath(); ctrl.closePosterStudio(); ctrl.selectRightPanelTab(RightPanelTab.LYRICS); ctrl.setDemoMixTransition(DesktopMixTransition(SampleCatalog.tracks[0].title, SampleCatalog.tracks[1].title, AutomixBlend(118, 122, 8), 0.44f, 0.77f, 0.64f, 3_400L, "8A", "9A")) },
                "desktop_cinema_lyrics.png" to { ctrl.setDemoMixTransition(null); ctrl.setTvModeOpen(false); ctrl.setCinemaStageOpen(true) },
                "desktop_equalizer.png" to { ctrl.setCinemaStageOpen(false); ctrl.setTvModeOpen(false); ctrl.closeSignalPath(); ctrl.navigate(DesktopDestination.EQUALIZER) },
                "desktop_signal_path.png" to { ctrl.setCinemaStageOpen(false); ctrl.setTvModeOpen(false); ctrl.navigate(DesktopDestination.EQUALIZER); ctrl.openSignalPath() },
                "desktop_poster_studio.png" to { ctrl.closeSignalPath(); ctrl.setTvModeOpen(false); ctrl.navigate(DesktopDestination.HOME); ctrl.openPosterStudio() },
                "desktop_taste_dna.png" to { ctrl.closePosterStudio(); ctrl.setTvModeOpen(false); ctrl.navigate(DesktopDestination.LIBRARY); ctrl.selectLibrarySection(LibrarySection.STATS) },
                "desktop_tv_bigpicture.png" to { ctrl.closePosterStudio(); ctrl.closeSignalPath(); ctrl.setCinemaStageOpen(false); ctrl.navigate(DesktopDestination.HOME); ctrl.setTvModeOpen(true) },
            ).map { (name, setup) -> setup(); captureScene(outputDir.resolve(name), ctrl) }
        } finally {
            ctrl.shutdown(); scope.cancel(); runCatching { Files.walk(tmp).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) }
        }
    }

    private fun seedShowcaseState(ctrl: DesktopController, backend: ClockSimulationBackend, clock: LongArray) {
        val tracks = SampleCatalog.tracks
        ctrl.setDarkMode(DarkMode.DARK); ctrl.setPureBlack(false); ctrl.setArtworkColorsAcrossApp(true); ctrl.setReducedMotion(true)
        ctrl.setTransliterationEnabled(true); ctrl.setAutomix(true); ctrl.setCrossfadeSeconds(6)
        ctrl.selectEqualiserPreset(EqualiserPreset.ELECTRONIC); ctrl.setAutoEqProfile(AutoEqProfile.HARMAN_2019); ctrl.setEqualiserSpatialWidth(0.55f); ctrl.setEqualiserBassWarmth(0.35f); ctrl.setPureBypass(false)
        ctrl.createPlaylist("Midnight Acoustics", tracks.take(5)); ctrl.createPlaylist("Studio Reference", tracks.drop(3).take(5))
        val today = ZonedDateTime.now().truncatedTo(ChronoUnit.DAYS)
        val hours = listOf(0, 1, 7, 8, 9, 10, 12, 13, 14, 16, 17, 18, 19, 20, 21, 22, 22, 23, 23, 23)
        repeat(142) { idx ->
            val dayOffset = (idx / 20).toLong()
            val hr = hours[idx % hours.size]
            val track = tracks[(idx * 3 + hr) % tracks.size]
            val listenMs = 212_000L + ((idx * 17) % 68) * 1_000L
            clock[0] = today.minusDays(dayOffset).withHour(hr).withMinute((idx * 7) % 58).toInstant().toEpochMilli()
            ctrl.recordListen(track, listenMs)
        }
        clock[0] = today.withHour(23).withMinute(45).toInstant().toEpochMilli()
        ctrl.playTracks(tracks, 0); ctrl.setDemoStreamFormat(StreamFormat("Opus", 160)); ctrl.setDemoLyrics(buildDemoLyrics()); backend.seekTo(15_400L); backend.advanceBy(180L); ctrl.dismissBanner()
    }

    private fun w(text: String, s: Long, e: Long) = LyricsWord(text, s, e)
    private fun buildDemoLyrics() = Lyrics(
        listOf(
            LyricsLine(4_000L, 8_200L, "After rain along the river quay", listOf(w("After ", 4_000L, 4_800L), w("rain ", 4_800L, 5_500L), w("along ", 5_500L, 6_200L), w("the ", 6_200L, 6_700L), w("river ", 6_700L, 7_400L), w("quay", 7_400L, 8_200L)), LyricVoice.LEAD),
            LyricsLine(8_400L, 13_200L, "আকাশ জুড়ে তারার আলোয় ভাসে", voice = LyricVoice.LEAD, backgroundText = "(soft tide beneath the harbor pier)"),
            LyricsLine(13_400L, 18_800L, "Warm brass echoes down the quiet hall", listOf(w("Warm ", 13_400L, 14_200L), w("brass ", 14_200L, 14_900L), w("echoes ", 14_900L, 15_800L), w("down ", 15_800L, 16_500L), w("the ", 16_500L, 17_000L), w("quiet ", 17_000L, 17_900L), w("hall", 17_900L, 18_800L)), LyricVoice.LEAD, backgroundText = "(distant chords across the open square)"),
            LyricsLine(19_000L, 23_800L, "আমার সোনার বাংলা সুরে ভেসে যায়", voice = LyricVoice.LEAD),
            LyricsLine(24_000L, 27_400L, "(hold the cadence till the evening clears)", voice = LyricVoice.BACKGROUND),
            LyricsLine(27_600L, 32_600L, "Lanterns flicker by the stone canal", voice = LyricVoice.LEAD),
        ),
        synced = true, source = "LRCLIB", licensor = "Sitara Sync",
    )

    private fun captureScene(out: Path, ctrl: DesktopController): Path {
        SwingUtilities.invokeAndWait { ImageComposeScene(2880, 1800, Density(2f), Dispatchers.Unconfined) { SitaraDesktopApp(ctrl, autoHideCinemaHud = false) }.let { s -> try { s.render(0L); s.render(320_000_000L); s.render(640_000_000L).use { img -> (img.encodeToData(EncodedImageFormat.PNG) ?: error("Failed PNG ${out.fileName}")).use { Files.write(out, it.bytes) } } } finally { s.close() } } }
        return out
    }
}

fun main(args: Array<String>) {
    val dir = Paths.get(args.firstOrNull()?.takeIf(String::isNotBlank) ?: "/tmp/sitara-desktop-screens")
    DesktopScreenshotHarness.renderAll(dir).also { files -> println("Rendered ${files.size} Sitara Desktop HiDPI screenshots into ${dir.toAbsolutePath()}:"); files.forEach { println("  - ${it.toAbsolutePath()} (${Files.size(it) / 1024} KB)") } }
}
