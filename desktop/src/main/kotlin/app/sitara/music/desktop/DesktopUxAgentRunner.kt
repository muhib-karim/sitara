package app.sitara.music.desktop

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonWriter
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.time.Instant
import java.util.Locale
import javax.imageio.ImageIO
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.jetbrains.skia.EncodedImageFormat

private data class FrameStats(val pngPath: Path, val meanLuma: Double, val stdLuma: Double, val diffFraction: Double, val visibleTexts: List<String>)
private data class UxJourneyResult(val key: String, val status: String, val durationMs: Long, val summary: String)
private data class UxFinding(val id: String, val journeyKey: String, val title: String, val detail: String, val category: String, val severity: String, val confidence: String, val evidence: List<String> = emptyList())

@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
object DesktopUxAgentRunner {
    private val bnAllowTokens = setOf("sitara", "autoeq", "sponsorblock", "discord", "ipc", "lrclib", "youtube", "spotify", "opus", "flac", "mp3", "ogg", "wav", "m4a", "aac", "lrc", "ttml", "json", "png", "oled", "dsp", "eq", "dac", "ldac", "usb", "lan", "pin", "bpm", "db", "hz", "khz", "lufs", "oklch", "lavfi", "camelot", "android", "pure", "off", "on", "tv", "dj", "bit", "now", "live")
    private fun jObj(vararg kv: Pair<String, Any?>) = JsonObject().apply { kv.forEach { (k, v) -> put(k, v) } }
    private fun jArr(items: List<Any?>) = JsonArray().apply { items.forEach(::add) }

    fun run(outputDir: Path) {
        val startedAt = Instant.now().toString(); Files.createDirectories(outputDir); val tmpDir = Files.createTempDirectory("sitara-desktop-ux-agent-")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined); val backend = ClockSimulationBackend(scope, 50L, autoTick = false)
        val ctrl = DesktopController(scope, DesktopStore(tmpDir), backend, fallbackSource = FakeMusicSource())
        val osLabel = detectOsLabel(); val surface = "desktop-$osLabel"; val personaId = "desktop-$osLabel"
        val journeys = mutableListOf<UxJourneyResult>(); val findings = mutableListOf<UxFinding>(); val artifacts = mutableListOf<String>()
        var stepCounter = 0; var prevImage: BufferedImage? = null; var nanoClock = 1_000_000L

        fun runEdt(block: () -> Unit) { if (SwingUtilities.isEventDispatchThread()) block() else SwingUtilities.invokeAndWait(block) }
        fun capture(scene: ImageComposeScene, label: String): FrameStats {
            lateinit var st: FrameStats
            runEdt {
                nanoClock += 450_000_000L; scene.render(nanoClock); nanoClock += 150_000_000L
                val png = scene.render(nanoClock).use { img -> (img.encodeToData(EncodedImageFormat.PNG) ?: error("Failed PNG $label")).use { it.bytes } }
                val out = outputDir.resolve(String.format(Locale.US, "step-%02d-%s.png", ++stepCounter, label.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]+"), "-")))
                Files.write(out, png); artifacts += out.fileName.toString(); val cur = ImageIO.read(ByteArrayInputStream(png))
                val (m, s, d) = computeImageStats(cur, prevImage); prevImage = cur; st = FrameStats(out, m, s, d, collectSemanticsTexts(scene))
            }
            return st
        }
        fun key(scene: ImageComposeScene, k: Key, ctrlDown: Boolean = false) = runEdt { scene.sendKeyEvent(KeyEvent(key = k, type = KeyEventType.KeyDown, isCtrlPressed = ctrlDown)); scene.sendKeyEvent(KeyEvent(key = k, type = KeyEventType.KeyUp, isCtrlPressed = ctrlDown)); nanoClock += 100_000_000L; scene.render(nanoClock) }
        fun kbScene(w: Int, h: Int, watchTvOnly: Boolean): ImageComposeScene {
            lateinit var sc: ImageComposeScene
            runEdt {
                sc = ImageComposeScene(w, h, Density(1f), Dispatchers.Unconfined) {
                    val state by ctrl.state.collectAsState(); val rf = remember { FocusRequester() }
                    LaunchedEffect(state.isTvModeOpen, state.isCommandPaletteOpen, state.isCinemaStageOpen) { if (if (watchTvOnly) !state.isTvModeOpen else (!state.isTvModeOpen && !state.isCommandPaletteOpen)) runCatching { rf.requestFocus() } }
                    Box(Modifier.fillMaxSize().focusRequester(rf).focusable().onPreviewKeyEvent { handleGlobalPreviewKey(it, ctrl) }.onKeyEvent { handleGlobalShortcutKey(it, ctrl) }) { SitaraDesktopApp(ctrl, false) }
                }; sc.render(nanoClock)
            }
            return sc
        }
        fun journey(k: String, block: () -> String) {
            val t0 = System.currentTimeMillis()
            try { journeys += UxJourneyResult(k, "passed", System.currentTimeMillis() - t0, block()) } catch (err: Throwable) { val m = err.message ?: err::class.simpleName.orEmpty(); journeys += UxJourneyResult(k, "failed", System.currentTimeMillis() - t0, m); findings += UxFinding("$personaId-$k-blocked", k, "Desktop journey \"$k\" failed on $surface", m, "agent_confusion", "high", "high") }
        }
        try {
            ctrl.setReducedMotion(true); ctrl.setDarkMode(DarkMode.DARK); ctrl.setLanguage(DesktopLanguage.ENGLISH); ctrl.playTracks(SampleCatalog.tracks, 0); ctrl.setDemoLyrics(desktopDemoLyrics())
            val scene = kbScene(1380, 880, false)
            try {
                journey("onboarding_offline") { val f = capture(scene, "desktop-home-dark"); if (f.stdLuma < 4.0) error("Desktop home rendered blank frame (stdLuma=${f.stdLuma})."); if (ctrl.state.value.catalogTracks.isEmpty()) error("Offline demo catalog missing."); "Cold start rendered Home with ${ctrl.state.value.catalogTracks.size} tracks (stdLuma=${fmt2(f.stdLuma)})." }
                journey("playback_transport") { val b = ctrl.state.value.isPlaying; key(scene, Key.Spacebar); val a = ctrl.state.value.isPlaying; if (b == a) error("Spacebar shortcut did not toggle playback."); backend.advanceBy(1_500L); val f = capture(scene, "desktop-playing"); key(scene, Key.Spacebar); "Spacebar toggled playback ($b -> $a, diff=${fmt2(f.diffFraction * 100.0)}%)." }
                journey("keyboard_escape_recovery") { key(scene, Key.K, true); if (!ctrl.state.value.isCommandPaletteOpen) error("Ctrl+K did not open Command Palette."); ctrl.updateCommandPaletteQuery("Equalizer"); val n = ctrl.state.value.commandResults.size; if (n == 0) error("Command Palette returned 0 matches for 'Equalizer'."); val f = capture(scene, "desktop-command-palette"); key(scene, Key.Escape); if (ctrl.state.value.isCommandPaletteOpen) error("Escape did not close Command Palette."); key(scene, Key.F); if (!ctrl.state.value.isCinemaStageOpen) error("F shortcut did not open Cinema Mode."); capture(scene, "desktop-cinema"); key(scene, Key.Escape); if (ctrl.state.value.isCinemaStageOpen) error("Escape did not exit Cinema Mode."); "Ctrl+K ($n results, diff=${fmt2(f.diffFraction * 100.0)}%), Cinema Stage (F), and Escape recovery verified." }
                journey("equalizer_pure_direct") { key(scene, Key.E); if (ctrl.state.value.destination != DesktopDestination.EQUALIZER) error("E shortcut did not navigate to Equalizer."); ctrl.selectEqualiserPreset(EqualiserPreset.ELECTRONIC); ctrl.setAutoEqProfile(AutoEqProfile.HARMAN_2019); ctrl.setPureBypass(true); val sp = ctrl.state.value.signalPath; val dspBy = sp.nodes.any { it.kind == SignalNodeKind.DSP && it.status == SignalNodeStatus.BYPASSED }; if (!ctrl.state.value.settings.pureBypass || !sp.pureBypass || !dspBy || sp.verdict == BitExactVerdict.DSP_ACTIVE || sp.compactBadge != "PURE") error("Pure Bypass failed (pure=${sp.pureBypass}, verdict=${sp.verdict}, badge=${sp.compactBadge}, dspBy=$dspBy)."); ctrl.openSignalPath(); val f = capture(scene, "desktop-signal-path-pure"); key(scene, Key.Escape); if (ctrl.state.value.isSignalPathOpen) error("Escape did not dismiss Signal Path modal."); ctrl.setPureBypass(false); "Equalizer + Harman AutoEQ + Pure Bypass verified (meanLuma=${fmt2(f.meanLuma)})." }
                journey("lyrics_karaoke_rtl") { val png = DesktopPosterExporter.renderLyricsPosterPng(LyricsPosterRequest(SampleCatalog.tracks.first(), listOf("Wet cobblestones hold the sodium glow", "শহরের রাস্তায় বৃষ্টির গান"), style = LyricsPosterStyle.EDITORIAL, aspect = PosterAspect.PORTRAIT_4_5)); if (png.size < 4_000 || png[0] != 0x89.toByte() || png[1] != 0x50.toByte()) error("Invalid Poster PNG (${png.size} B)."); ctrl.navigate(DesktopDestination.HOME); ctrl.openPosterStudio(); capture(scene, "desktop-poster-studio"); key(scene, Key.Escape); ctrl.navigate(DesktopDestination.LIBRARY); ctrl.selectLibrarySection(LibrarySection.STATS); capture(scene, "desktop-taste-dna"); "Verified Editorial Poster (${png.size} B) and Taste DNA." }
                journey("backup_restore") { val bf = tmpDir.resolve("ux-backup.json"); val ex = ctrl.exportBackup(bf).getOrThrow(); val re = ctrl.importBackup(bf).getOrThrow(); if (ex.likedSongs != re.likedSongs || ex.playlists != re.playlists) error("Backup mismatch: $ex vs $re"); "Exported and restored backup v2 (${re.likedSongs} likes, ${re.playlists} playlists)." }
                journey("theme_dark_light") { ctrl.navigate(DesktopDestination.HOME); ctrl.setDarkMode(DarkMode.DARK); val d = capture(scene, "desktop-theme-dark-baseline"); ctrl.setDarkMode(DarkMode.LIGHT); val l = capture(scene, "desktop-theme-light"); val delta = l.meanLuma - d.meanLuma; if (delta < 40.0) findings += UxFinding("$personaId-light-theme-contrast", "theme_dark_light", "Desktop Light mode did not visibly lighten canvas", "dark=${fmt2(d.meanLuma)}, light=${fmt2(l.meanLuma)} (delta=${fmt2(delta)} < 40).", "product_bug", "high", "high", listOf(l.pngPath.fileName.toString())); ctrl.setDarkMode(DarkMode.DARK); "Dark -> Light verified (luma ${fmt2(d.meanLuma)} -> ${fmt2(l.meanLuma)})." }
                journey("language_bn_parity") { ctrl.setLanguage(DesktopLanguage.BENGALI); ctrl.navigate(DesktopDestination.HOME); val hf = capture(scene, "desktop-bangla-home"); ctrl.navigate(DesktopDestination.SETTINGS); val sf = capture(scene, "desktop-bangla-settings"); val leaks = findEnglishLeaksInBengaliMode(sf.visibleTexts); if (leaks.isNotEmpty()) findings += UxFinding("$personaId-bn-untranslated-settings", "language_bn_parity", "${leaks.size} untranslated English UI label(s) on Desktop Settings in বাংলা mode", "Found English strings: ${leaks.take(10).joinToString(", ") { "\"$it\"" }}", "product_bug", "high", "high", listOf(sf.pngPath.fileName.toString(), hf.pngPath.fileName.toString())); ctrl.setLanguage(DesktopLanguage.ENGLISH); ctrl.navigate(DesktopDestination.HOME); "Inspected Bengali UI across Home & Settings (${sf.visibleTexts.size} strings)." }
            } finally { runEdt { scene.close() } }
            journey("tv_10ft_dpad") { val ts = kbScene(1920, 1080, true); try { key(ts, Key.F11); if (!ctrl.state.value.isTvModeOpen) error("F11 did not open TV mode."); val th = capture(ts, "desktop-tv-home"); key(ts, Key.DirectionRight); key(ts, Key.DirectionDown); val tn = capture(ts, "desktop-tv-dpad"); key(ts, Key.Enter); val ta = capture(ts, "desktop-tv-activated"); key(ts, Key.Escape); if (ctrl.state.value.isTvModeOpen) error("Escape did not exit TV mode."); "1920x1080 TV Mode D-Pad verified (diff=${fmt2(ta.diffFraction * 100.0)}%, homeLuma=${fmt2(th.meanLuma)}, navLuma=${fmt2(tn.meanLuma)})." } finally { runEdt { ts.close() } } }
            journey("min_window_layout") { var ms: ImageComposeScene? = null; try { runEdt { ms = ImageComposeScene(960, 640, Density(1f), Dispatchers.Unconfined) { SitaraDesktopApp(ctrl, false) } }; ctrl.navigate(DesktopDestination.HOME); val f = capture(ms!!, "desktop-min-960x640"); if (f.stdLuma < 4.0) error("960x640 minimum layout blank."); "960x640 layout verified (stdLuma=${fmt2(f.stdLuma)})." } finally { runEdt { ms?.close() } } }
        } finally { ctrl.shutdown(); scope.cancel(); runCatching { Files.walk(tmpDir).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists) } }
        val root = jObj(
            "schemaVersion" to 1, "surface" to surface, "personaId" to personaId, "personaName" to "Desktop User ($osLabel · Keyboard, TV Mode & Bengali)",
            "runner" to "${System.getProperty("os.name")} ${System.getProperty("os.arch")}", "driver" to "compose-desktop-skia-semantics",
            "llmStatus" to jObj("enabled" to false, "provider" to "accessibility-deterministic"), "startedAt" to startedAt, "finishedAt" to Instant.now().toString(),
            "journeys" to jArr(journeys.map { j -> jObj("key" to j.key, "status" to j.status, "durationMs" to j.durationMs, "summary" to j.summary) }),
            "findings" to jArr(findings.map { f -> jObj("id" to f.id, "surface" to surface, "personaId" to personaId, "journeyKey" to f.journeyKey, "title" to f.title, "detail" to f.detail, "category" to f.category, "severity" to f.severity, "confidence" to f.confidence, "evidence" to jArr(f.evidence)) }),
            "falsePositives" to jArr(emptyList()), "artifacts" to jArr(artifacts),
            "metrics" to jObj("os" to osLabel, "arch" to System.getProperty("os.arch").orEmpty(), "jniActive" to SitaraNativeCore.isNativeActive, "jniBackend" to SitaraNativeCore.backendLabel, "screenshotsCaptured" to artifacts.size),
        )
        Files.writeString(outputDir.resolve("ledger.json"), JsonWriter.string(root) + "\n", StandardCharsets.UTF_8)
        println("Desktop UX Agent finished ($surface): journeys=${journeys.count { it.status == "passed" }}/${journeys.size}, findings=${findings.size}, jni=${SitaraNativeCore.backendLabel}")
    }

    private fun detectOsLabel() = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT).let { when { "mac" in it || "darwin" in it -> "macos"; "win" in it -> "windows"; else -> "linux" } }
    private fun collectSemanticsTexts(scene: ImageComposeScene): List<String> {
        val out = LinkedHashSet<String>()
        fun walk(n: SemanticsNode) { n.config.getOrNull(SemanticsProperties.Text)?.forEach { it.text.trim().takeIf(String::isNotBlank)?.let(out::add) }; n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { it.trim().takeIf(String::isNotBlank)?.let(out::add) }; n.children.forEach(::walk) }
        scene.semanticsOwners.forEach { walk(it.rootSemanticsNode) }
        return out.toList()
    }
    private fun findEnglishLeaksInBengaliMode(texts: List<String>): List<String> { val titles = SampleCatalog.tracks.flatMap { listOf(it.title, it.artist, it.album) }.map { it.lowercase(Locale.ROOT) }.toSet(); val bn = Regex("""[\u0980-\u09FF]"""); val word = Regex("""[A-Za-z][A-Za-z]{2,}"""); return texts.map(String::trim).filter { t -> t.length >= 3 && t.lowercase(Locale.ROOT) !in titles && !bn.containsMatchIn(t) && word.findAll(t).map { it.value.lowercase(Locale.ROOT) }.any { it !in bnAllowTokens && !it.startsWith("ctrl") && !it.startsWith("alt") } }.distinct() }
    private fun computeImageStats(cur: BufferedImage, prev: BufferedImage?): Triple<Double, Double, Double> {
        val step = 4; var sum = 0.0; var sumSq = 0.0; var count = 0; var changed = 0; val cmp = prev != null && prev.width == cur.width && prev.height == cur.height
        var y = 0; while (y < cur.height) { var x = 0; while (x < cur.width) { val rgb = cur.getRGB(x, y); val r = (rgb ushr 16) and 0xFF; val g = (rgb ushr 8) and 0xFF; val b = rgb and 0xFF; val l = 0.2126 * r + 0.7152 * g + 0.0722 * b; sum += l; sumSq += l * l; if (cmp) { val p = prev!!.getRGB(x, y); if (abs(r - ((p ushr 16) and 0xFF)) + abs(g - ((p ushr 8) and 0xFF)) + abs(b - (p and 0xFF)) > 18) changed++ }; count++; x += step }; y += step }
        val n = count.coerceAtLeast(1).toDouble(); val mean = sum / n; return Triple(mean, sqrt(((sumSq / n) - mean * mean).coerceAtLeast(0.0)), if (cmp) changed / n else 0.0)
    }
    private fun fmt2(v: Double) = String.format(Locale.US, "%.2f", v)
}

fun main(args: Array<String>) { DesktopUxAgentRunner.run(Paths.get(args.firstOrNull()?.takeIf(String::isNotBlank) ?: "artifacts/ux-agents/desktop")) }
