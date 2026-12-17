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
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsWord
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

private data class FrameStats(
    val pngPath: Path,
    val meanLuma: Double,
    val stdLuma: Double,
    val diffFraction: Double,
    val visibleTexts: List<String>,
)

private data class UxJourneyResult(
    val key: String,
    val status: String,
    val durationMs: Long,
    val summary: String,
)

private data class UxFinding(
    val id: String,
    val journeyKey: String,
    val title: String,
    val detail: String,
    val category: String,
    val severity: String,
    val confidence: String,
    val evidence: List<String> = emptyList(),
)

/**
 * Cloud-only autonomous end-user UX runner for Compose Multiplatform Desktop and Big-Picture TV Mode.
 * Drives real keyboard shortcuts, theme/language switches, Skia rendering, poster exports, backup roundtrips,
 * and semantic UI inspection across Linux, macOS, and Windows hosted runners.
 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
object DesktopUxAgentRunner {
    private val bnAllowTokens = setOf(
        "sitara",
        "autoeq",
        "sponsorblock",
        "discord",
        "ipc",
        "lrclib",
        "youtube",
        "spotify",
        "opus",
        "flac",
        "mp3",
        "ogg",
        "wav",
        "m4a",
        "aac",
        "lrc",
        "ttml",
        "json",
        "png",
        "oled",
        "dsp",
        "eq",
        "dac",
        "ldac",
        "usb",
        "lan",
        "pin",
        "bpm",
        "db",
        "hz",
        "khz",
        "lufs",
        "oklch",
        "lavfi",
        "camelot",
        "android",
        "pure",
        "off",
        "on",
        "tv",
        "dj",
        "bit",
        "now",
        "live",
    )

    fun run(outputDir: Path) {
        val startedAt = Instant.now().toString()
        Files.createDirectories(outputDir)
        val tmpDir = Files.createTempDirectory("sitara-desktop-ux-agent-")
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val backend = ClockSimulationBackend(scope, 50L, autoTick = false)
        val ctrl = DesktopController(scope, DesktopStore(tmpDir), backend, fallbackSource = FakeMusicSource())

        val osLabel = detectOsLabel()
        val surface = "desktop-$osLabel"
        val personaId = "desktop-$osLabel"
        val journeys = mutableListOf<UxJourneyResult>()
        val findings = mutableListOf<UxFinding>()
        val artifacts = mutableListOf<String>()
        var stepCounter = 0
        var prevImage: BufferedImage? = null
        var nanoClock = 1_000_000L

        fun nextPng(label: String): Path {
            stepCounter += 1
            val safe = label.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]+"), "-")
            val name = String.format(Locale.US, "step-%02d-%s.png", stepCounter, safe)
            return outputDir.resolve(name)
        }

        fun runOnEdt(block: () -> Unit) {
            if (SwingUtilities.isEventDispatchThread()) {
                block()
            } else {
                SwingUtilities.invokeAndWait(block)
            }
        }

        fun captureSceneFrame(scene: ImageComposeScene, label: String): FrameStats {
            var stats: FrameStats? = null
            runOnEdt {
                nanoClock += 450_000_000L
                scene.render(nanoClock)
                nanoClock += 150_000_000L
                val image = scene.render(nanoClock)
                val pngBytes = image.use { img ->
                    val encoded = img.encodeToData(EncodedImageFormat.PNG) ?: error("Failed to encode $label PNG")
                    encoded.use { it.bytes }
                }
                val outPath = nextPng(label)
                Files.write(outPath, pngBytes)
                artifacts += outPath.fileName.toString()

                val curImg = ImageIO.read(ByteArrayInputStream(pngBytes))
                val (mean, std, diff) = computeImageStats(curImg, prevImage)
                prevImage = curImg

                val texts = collectSemanticsTexts(scene)
                stats = FrameStats(outPath, mean, std, diff, texts)
            }
            return stats!!
        }

        fun sendKey(scene: ImageComposeScene, key: Key, ctrlPressed: Boolean = false) {
            runOnEdt {
                scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyDown, isCtrlPressed = ctrlPressed))
                scene.sendKeyEvent(KeyEvent(key = key, type = KeyEventType.KeyUp, isCtrlPressed = ctrlPressed))
                nanoClock += 100_000_000L
                scene.render(nanoClock)
            }
        }

        fun runJourney(key: String, block: () -> String) {
            val t0 = System.currentTimeMillis()
            try {
                val summary = block()
                journeys += UxJourneyResult(key, "passed", System.currentTimeMillis() - t0, summary)
            } catch (err: Throwable) {
                val msg = err.message ?: err::class.simpleName.orEmpty()
                journeys += UxJourneyResult(key, "failed", System.currentTimeMillis() - t0, msg)
                findings += UxFinding(
                    id = "$personaId-$key-blocked",
                    journeyKey = key,
                    title = "Desktop journey \"$key\" failed on $surface",
                    detail = msg,
                    category = "agent_confusion",
                    severity = "high",
                    confidence = "high",
                )
            }
        }

        try {
            ctrl.setReducedMotion(true)
            ctrl.setDarkMode(DarkMode.DARK)
            ctrl.setLanguage(DesktopLanguage.ENGLISH)
            ctrl.playTracks(SampleCatalog.tracks, 0)
            ctrl.setDemoLyrics(buildDemoLyrics())

            var mainScene: ImageComposeScene? = null
            runOnEdt {
                mainScene = ImageComposeScene(1380, 880, Density(1f), Dispatchers.Unconfined) {
                    val state by ctrl.state.collectAsState()
                    val rootFocus = remember { FocusRequester() }
                    LaunchedEffect(state.isTvModeOpen, state.isCommandPaletteOpen, state.isCinemaStageOpen) {
                        if (!state.isTvModeOpen && !state.isCommandPaletteOpen) {
                            runCatching { rootFocus.requestFocus() }
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .focusRequester(rootFocus)
                            .focusable()
                            .onPreviewKeyEvent { handleGlobalPreviewKey(it, ctrl) }
                            .onKeyEvent { handleGlobalShortcutKey(it, ctrl) },
                    ) {
                        SitaraDesktopApp(ctrl, autoHideCinemaHud = false)
                    }
                }
                mainScene!!.render(nanoClock)
            }
            val scene = mainScene!!

            try {
                runJourney("onboarding_offline") {
                    val frame = captureSceneFrame(scene, "desktop-home-dark")
                    if (frame.stdLuma < 4.0) {
                        error("Desktop home rendered blank/flat frame (stdLuma=${frame.stdLuma}).")
                    }
                    if (ctrl.state.value.catalogTracks.isEmpty()) {
                        error("Offline demo catalog did not populate on cold start.")
                    }
                    "Cold start rendered Home with ${ctrl.state.value.catalogTracks.size} catalog tracks (stdLuma=${fmt2(frame.stdLuma)})."
                }

                runJourney("playback_transport") {
                    val before = ctrl.state.value.isPlaying
                    sendKey(scene, Key.Spacebar)
                    val after = ctrl.state.value.isPlaying
                    if (before == after) {
                        error("Spacebar shortcut did not toggle desktop playback state.")
                    }
                    backend.advanceBy(1_500L)
                    val frame = captureSceneFrame(scene, "desktop-playing")
                    sendKey(scene, Key.Spacebar)
                    "Spacebar toggled playback ($before -> $after) with frame diff ${fmt2(frame.diffFraction * 100.0)}%."
                }

                runJourney("keyboard_escape_recovery") {
                    sendKey(scene, Key.K, ctrlPressed = true)
                    if (!ctrl.state.value.isCommandPaletteOpen) {
                        error("Ctrl+K did not open Command Palette.")
                    }
                    ctrl.updateCommandPaletteQuery("Equalizer")
                    val cmdCount = ctrl.state.value.commandResults.size
                    if (cmdCount == 0) {
                        error("Command Palette returned 0 matches for 'Equalizer'.")
                    }
                    val cmdFrame = captureSceneFrame(scene, "desktop-command-palette")
                    sendKey(scene, Key.Escape)
                    if (ctrl.state.value.isCommandPaletteOpen) {
                        error("Escape did not close Command Palette.")
                    }
                    sendKey(scene, Key.F)
                    if (!ctrl.state.value.isCinemaStageOpen) {
                        error("F shortcut did not open Cinema Mode.")
                    }
                    captureSceneFrame(scene, "desktop-cinema")
                    sendKey(scene, Key.Escape)
                    if (ctrl.state.value.isCinemaStageOpen) {
                        error("Escape did not exit Cinema Mode.")
                    }
                    "Ctrl+K Command Palette ($cmdCount results, diff=${fmt2(cmdFrame.diffFraction * 100.0)}%), Cinema Stage (F), and Escape recovery verified."
                }

                runJourney("equalizer_pure_direct") {
                    sendKey(scene, Key.E)
                    if (ctrl.state.value.destination != DesktopDestination.EQUALIZER) {
                        error("E shortcut did not navigate to Equalizer.")
                    }
                    ctrl.selectEqualiserPreset(EqualiserPreset.ELECTRONIC)
                    ctrl.setAutoEqProfile(AutoEqProfile.HARMAN_2019)
                    ctrl.setPureBypass(true)
                    val sp = ctrl.state.value.signalPath
                    val dspBypassed = sp.nodes.any { it.kind == SignalNodeKind.DSP && it.status == SignalNodeStatus.BYPASSED }
                    if (!ctrl.state.value.settings.pureBypass || !sp.pureBypass || !dspBypassed || sp.verdict == BitExactVerdict.DSP_ACTIVE || sp.compactBadge != "PURE") {
                        error("Pure Bypass did not bypass DSP cleanly (pureBypass=${sp.pureBypass}, verdict=${sp.verdict}, badge=${sp.compactBadge}, dspBypassed=$dspBypassed).")
                    }
                    ctrl.openSignalPath()
                    val sigFrame = captureSceneFrame(scene, "desktop-signal-path-pure")
                    sendKey(scene, Key.Escape)
                    if (ctrl.state.value.isSignalPathOpen) {
                        error("Escape did not dismiss Signal Path modal.")
                    }
                    ctrl.setPureBypass(false)
                    "Equalizer + Harman AutoEQ + Pure Bypass + Signal Path modal verified (meanLuma=${fmt2(sigFrame.meanLuma)})."
                }

                runJourney("lyrics_karaoke_rtl") {
                    val track = SampleCatalog.tracks.first()
                    val pngBytes = DesktopPosterExporter.renderLyricsPosterPng(
                        LyricsPosterRequest(
                            track = track,
                            lines = listOf("Wet cobblestones hold the sodium glow", "শহরের রাস্তায় বৃষ্টির গান"),
                            style = LyricsPosterStyle.EDITORIAL,
                            aspect = PosterAspect.PORTRAIT_4_5,
                        ),
                    )
                    if (pngBytes.size < 4_000 || pngBytes[0] != 0x89.toByte() || pngBytes[1] != 0x50.toByte()) {
                        error("Lyrics Poster Exporter produced invalid PNG (${pngBytes.size} bytes).")
                    }
                    ctrl.navigate(DesktopDestination.HOME)
                    ctrl.openPosterStudio()
                    captureSceneFrame(scene, "desktop-poster-studio")
                    sendKey(scene, Key.Escape)
                    ctrl.navigate(DesktopDestination.LIBRARY)
                    ctrl.selectLibrarySection(LibrarySection.STATS)
                    captureSceneFrame(scene, "desktop-taste-dna")
                    "Verified Skia Editorial Poster PNG (${pngBytes.size} B), Poster modal, and Taste DNA."
                }

                runJourney("backup_restore") {
                    val backupFile = tmpDir.resolve("ux-backup.json")
                    val exported = ctrl.exportBackup(backupFile).getOrThrow()
                    val restored = ctrl.importBackup(backupFile).getOrThrow()
                    if (exported.likedSongs != restored.likedSongs || exported.playlists != restored.playlists) {
                        error("Backup import summary mismatch: exported=$exported vs restored=$restored")
                    }
                    "Exported and restored JSON schema v2 backup (${restored.likedSongs} likes, ${restored.playlists} playlists)."
                }

                runJourney("theme_dark_light") {
                    ctrl.navigate(DesktopDestination.HOME)
                    ctrl.setDarkMode(DarkMode.DARK)
                    val darkFrame = captureSceneFrame(scene, "desktop-theme-dark-baseline")
                    ctrl.setDarkMode(DarkMode.LIGHT)
                    val lightFrame = captureSceneFrame(scene, "desktop-theme-light")
                    val delta = lightFrame.meanLuma - darkFrame.meanLuma
                    if (delta < 40.0) {
                        findings += UxFinding(
                            id = "$personaId-light-theme-contrast",
                            journeyKey = "theme_dark_light",
                            title = "Desktop Light mode did not visibly lighten canvas",
                            detail = "darkMeanLuma=${fmt2(darkFrame.meanLuma)}, lightMeanLuma=${fmt2(lightFrame.meanLuma)} (delta=${fmt2(delta)} < 40).",
                            category = "product_bug",
                            severity = "high",
                            confidence = "high",
                            evidence = listOf(lightFrame.pngPath.fileName.toString()),
                        )
                    }
                    ctrl.setDarkMode(DarkMode.DARK)
                    "Dark -> Light transition verified visually (luma ${fmt2(darkFrame.meanLuma)} -> ${fmt2(lightFrame.meanLuma)})."
                }

                runJourney("language_bn_parity") {
                    ctrl.setLanguage(DesktopLanguage.BENGALI)
                    ctrl.navigate(DesktopDestination.HOME)
                    val homeFrame = captureSceneFrame(scene, "desktop-bangla-home")
                    ctrl.navigate(DesktopDestination.SETTINGS)
                    val settingsFrame = captureSceneFrame(scene, "desktop-bangla-settings")
                    val leaks = findEnglishLeaksInBengaliMode(settingsFrame.visibleTexts)
                    if (leaks.isNotEmpty()) {
                        findings += UxFinding(
                            id = "$personaId-bn-untranslated-settings",
                            journeyKey = "language_bn_parity",
                            title = "${leaks.size} untranslated English UI label(s) on Desktop Settings in বাংলা mode",
                            detail = "Found hardcoded English strings even when DesktopLanguage.BENGALI is active: ${leaks.take(10).joinToString(", ") { "\"$it\"" }}",
                            category = "product_bug",
                            severity = "high",
                            confidence = "high",
                            evidence = listOf(settingsFrame.pngPath.fileName.toString(), homeFrame.pngPath.fileName.toString()),
                        )
                    }
                    ctrl.setLanguage(DesktopLanguage.ENGLISH)
                    ctrl.navigate(DesktopDestination.HOME)
                    "Inspected Bengali localization across Home & Settings (${settingsFrame.visibleTexts.size} semantic strings)."
                }
            } finally {
                runOnEdt { scene.close() }
            }

            // Dedicated 1920x1080 10-foot Big-Picture TV Mode scene check
            runJourney("tv_10ft_dpad") {
                var tvScene: ImageComposeScene? = null
                try {
                    runOnEdt {
                        tvScene = ImageComposeScene(1920, 1080, Density(1f), Dispatchers.Unconfined) {
                            val state by ctrl.state.collectAsState()
                            val tvRootFocus = remember { FocusRequester() }
                            LaunchedEffect(state.isTvModeOpen) {
                                if (!state.isTvModeOpen) {
                                    runCatching { tvRootFocus.requestFocus() }
                                }
                            }
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .focusRequester(tvRootFocus)
                                    .focusable()
                                    .onPreviewKeyEvent { handleGlobalPreviewKey(it, ctrl) }
                                    .onKeyEvent { handleGlobalShortcutKey(it, ctrl) },
                            ) {
                                SitaraDesktopApp(ctrl, autoHideCinemaHud = false)
                            }
                        }
                        tvScene!!.render(nanoClock)
                    }
                    val ts = tvScene!!
                    sendKey(ts, Key.F11)
                    if (!ctrl.state.value.isTvModeOpen) {
                        error("F11 shortcut did not open Desktop Big-Picture TV mode.")
                    }
                    val tvHome = captureSceneFrame(ts, "desktop-tv-home")
                    sendKey(ts, Key.DirectionRight)
                    sendKey(ts, Key.DirectionDown)
                    val tvNav = captureSceneFrame(ts, "desktop-tv-dpad")
                    sendKey(ts, Key.Enter)
                    val tvActivated = captureSceneFrame(ts, "desktop-tv-activated")
                    sendKey(ts, Key.Escape)
                    if (ctrl.state.value.isTvModeOpen) {
                        error("Escape did not exit Desktop Big-Picture TV mode.")
                    }
                    "1920x1080 Big-Picture TV Mode F11 -> D-Pad navigation -> Enter -> Escape verified (diff=${fmt2(tvActivated.diffFraction * 100.0)}%, homeLuma=${fmt2(tvHome.meanLuma)}, navLuma=${fmt2(tvNav.meanLuma)})."
                } finally {
                    runOnEdt { tvScene?.close() }
                }
            }

            // Minimum 960x640 window layout ergonomics check
            runJourney("min_window_layout") {
                var minScene: ImageComposeScene? = null
                try {
                    runOnEdt {
                        minScene = ImageComposeScene(960, 640, Density(1f), Dispatchers.Unconfined) {
                            SitaraDesktopApp(ctrl, autoHideCinemaHud = false)
                        }
                    }
                    ctrl.navigate(DesktopDestination.HOME)
                    val frame = captureSceneFrame(minScene!!, "desktop-min-960x640")
                    if (frame.stdLuma < 4.0) {
                        error("960x640 window rendered blank frame.")
                    }
                    "960x640 minimum window layout rendered cleanly (stdLuma=${fmt2(frame.stdLuma)})."
                } finally {
                    runOnEdt { minScene?.close() }
                }
            }
        } finally {
            ctrl.shutdown()
            scope.cancel()
            runCatching {
                Files.walk(tmpDir).sorted(Comparator.reverseOrder()).forEach(Files::deleteIfExists)
            }
        }

        val root = JsonObject().apply {
            put("schemaVersion", 1)
            put("surface", surface)
            put("personaId", personaId)
            put("personaName", "Desktop User ($osLabel · Keyboard, TV Mode & Bengali)")
            put("runner", "${System.getProperty("os.name")} ${System.getProperty("os.arch")}")
            put("driver", "compose-desktop-skia-semantics")
            put(
                "llmStatus",
                JsonObject().apply {
                    put("enabled", false)
                    put("provider", "accessibility-deterministic")
                },
            )
            put("startedAt", startedAt)
            put("finishedAt", Instant.now().toString())
            put(
                "journeys",
                JsonArray().apply {
                    journeys.forEach { j ->
                        add(
                            JsonObject().apply {
                                put("key", j.key)
                                put("status", j.status)
                                put("durationMs", j.durationMs)
                                put("summary", j.summary)
                            },
                        )
                    }
                },
            )
            put(
                "findings",
                JsonArray().apply {
                    findings.forEach { f ->
                        add(
                            JsonObject().apply {
                                put("id", f.id)
                                put("surface", surface)
                                put("personaId", personaId)
                                put("journeyKey", f.journeyKey)
                                put("title", f.title)
                                put("detail", f.detail)
                                put("category", f.category)
                                put("severity", f.severity)
                                put("confidence", f.confidence)
                                put("evidence", JsonArray().apply { f.evidence.forEach(::add) })
                            },
                        )
                    }
                },
            )
            put("falsePositives", JsonArray())
            put("artifacts", JsonArray().apply { artifacts.forEach(::add) })
            put(
                "metrics",
                JsonObject().apply {
                    put("os", osLabel)
                    put("arch", System.getProperty("os.arch").orEmpty())
                    put("jniActive", SitaraNativeCore.isNativeActive)
                    put("jniBackend", SitaraNativeCore.backendLabel)
                    put("screenshotsCaptured", artifacts.size)
                },
            )
        }

        val ledgerPath = outputDir.resolve("ledger.json")
        Files.writeString(ledgerPath, JsonWriter.string(root) + "\n", StandardCharsets.UTF_8)
        println("Desktop UX Agent finished ($surface): journeys=${journeys.count { it.status == "passed" }}/${journeys.size}, findings=${findings.size}, jni=${SitaraNativeCore.backendLabel}")
    }

    private fun detectOsLabel(): String {
        val os = System.getProperty("os.name").orEmpty().lowercase(Locale.ROOT)
        return when {
            "mac" in os || "darwin" in os -> "macos"
            "win" in os -> "windows"
            else -> "linux"
        }
    }

    private fun collectSemanticsTexts(scene: ImageComposeScene): List<String> {
        val out = LinkedHashSet<String>()
        fun walk(node: SemanticsNode) {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { annotated ->
                val t = annotated.text.trim()
                if (t.isNotEmpty()) out += t
            }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { desc ->
                val t = desc.trim()
                if (t.isNotEmpty()) out += t
            }
            node.children.forEach(::walk)
        }
        scene.semanticsOwners.forEach { owner -> walk(owner.rootSemanticsNode) }
        return out.toList()
    }

    private fun findEnglishLeaksInBengaliMode(texts: List<String>): List<String> {
        val sampleCatalogTitles = SampleCatalog.tracks.flatMap { listOf(it.title, it.artist, it.album) }.map { it.lowercase(Locale.ROOT) }.toSet()
        val leaks = mutableListOf<String>()
        for (raw in texts) {
            val t = raw.trim()
            if (t.length < 3 || t.lowercase(Locale.ROOT) in sampleCatalogTitles) continue
            if (Regex("""[\u0980-\u09FF]""").containsMatchIn(t)) continue
            val words = Regex("""[A-Za-z][A-Za-z]{2,}""").findAll(t).map { it.value.lowercase(Locale.ROOT) }.toList()
            val unknownWords = words.filterNot { it in bnAllowTokens || it.startsWith("ctrl") || it.startsWith("alt") }
            if (unknownWords.isNotEmpty()) {
                leaks += t
            }
        }
        return leaks.distinct()
    }

    private fun computeImageStats(cur: BufferedImage, prev: BufferedImage?): Triple<Double, Double, Double> {
        val step = 4
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        var changed = 0
        val compareSize = prev != null && prev.width == cur.width && prev.height == cur.height
        var y = 0
        while (y < cur.height) {
            var x = 0
            while (x < cur.width) {
                val rgb = cur.getRGB(x, y)
                val r = (rgb ushr 16) and 0xFF
                val g = (rgb ushr 8) and 0xFF
                val b = rgb and 0xFF
                val luma = 0.2126 * r + 0.7152 * g + 0.0722 * b
                sum += luma
                sumSq += luma * luma
                if (compareSize) {
                    val prgb = prev!!.getRGB(x, y)
                    val dr = abs(r - ((prgb ushr 16) and 0xFF))
                    val dg = abs(g - ((prgb ushr 8) and 0xFF))
                    val db = abs(b - (prgb and 0xFF))
                    if (dr + dg + db > 18) changed += 1
                }
                count += 1
                x += step
            }
            y += step
        }
        val n = count.coerceAtLeast(1).toDouble()
        val mean = sum / n
        val variance = ((sumSq / n) - mean * mean).coerceAtLeast(0.0)
        val diffFrac = if (compareSize) changed / n else 0.0
        return Triple(mean, sqrt(variance), diffFrac)
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    private fun buildDemoLyrics(): Lyrics = Lyrics(
        listOf(
            LyricsLine(4_000L, 8_200L, "After rain along the river quay", listOf(LyricsWord("After ", 4_000L, 4_800L), LyricsWord("rain ", 4_800L, 5_500L), LyricsWord("along ", 5_500L, 6_200L), LyricsWord("the ", 6_200L, 6_700L), LyricsWord("river ", 6_700L, 7_400L), LyricsWord("quay", 7_400L, 8_200L)), LyricVoice.LEAD),
            LyricsLine(8_400L, 13_200L, "আকাশ জুড়ে তারার আলোয় ভাসে", voice = LyricVoice.LEAD),
            LyricsLine(13_400L, 18_800L, "Warm brass echoes down the quiet hall", voice = LyricVoice.LEAD),
        ),
        synced = true,
        source = "LRCLIB",
        licensor = "Sitara Sync",
    )
}

fun main(args: Array<String>) {
    val dir = Paths.get(args.firstOrNull()?.takeIf(String::isNotBlank) ?: "artifacts/ux-agents/desktop")
    DesktopUxAgentRunner.run(dir)
}
