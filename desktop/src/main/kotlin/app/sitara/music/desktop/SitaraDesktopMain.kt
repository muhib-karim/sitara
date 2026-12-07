package app.sitara.music.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import java.awt.Dimension
import javax.imageio.ImageIO
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Entry point for Sitara Desktop across macOS, Windows, and Linux.
 * Configures window bounds (default 1380x880, minimum 960x640), global studio keyboard shortcuts,
 * and clean shutdown persistence.
 */
fun main() = application {
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val controller = remember { DesktopController.createLive(appScope) }

    val shutdownHook = remember {
        Thread {
            controller.shutdown()
            appScope.cancel()
        }.also { hook ->
            runCatching { Runtime.getRuntime().addShutdownHook(hook) }
        }
    }

    val state by controller.state.collectAsState()
    val windowState = rememberWindowState(
        size = DpSize(1380.dp, 880.dp),
        position = WindowPosition.Aligned(Alignment.Center),
    )
    val windowTitle = state.currentTrack?.let { track ->
        if (state.isPlaying) "${track.title} — ${track.artist} · Sitara" else "Sitara"
    } ?: "Sitara"
    val windowIcon = remember { loadAppWindowIcon() }

    Window(
        onCloseRequest = {
            runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
            controller.shutdown()
            appScope.cancel()
            exitApplication()
        },
        state = windowState,
        title = windowTitle,
        icon = windowIcon,
        onPreviewKeyEvent = { event -> handleGlobalPreviewKey(event, controller) },
        onKeyEvent = { event -> handleGlobalShortcutKey(event, controller) },
    ) {
        LaunchedEffect(window) {
            window.minimumSize = Dimension(960, 640)
        }
        SitaraDesktopApp(controller)
    }
}

/** Handles always-active shortcuts (`Cmd/Ctrl+K` and `Escape`) before child inputs intercept them. */
internal fun handleGlobalPreviewKey(
    event: KeyEvent,
    controller: DesktopController,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    val commandModifier = event.isCtrlPressed || event.isMetaPressed
    if (commandModifier && event.key == Key.K) {
        controller.toggleCommandPalette()
        return true
    }
    if (event.key == Key.Escape) {
        val current = controller.state.value
        return when {
            current.isCommandPaletteOpen -> {
                controller.closeCommandPalette()
                true
            }
            current.isSignalPathOpen -> {
                controller.closeSignalPath()
                true
            }
            current.isPosterStudioOpen -> {
                controller.closePosterStudio()
                true
            }
            current.isCinemaStageOpen -> {
                controller.setCinemaStageOpen(false)
                true
            }
            current.openCollection != null -> {
                controller.closeCollection()
                true
            }
            else -> false
        }
    }
    return false
}

/** Handles studio playback & panel shortcuts when no text input has consumed the keystroke. */
internal fun handleGlobalShortcutKey(
    event: KeyEvent,
    controller: DesktopController,
): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if (event.isCtrlPressed || event.isMetaPressed || event.isAltPressed) return false
    if (controller.state.value.isCommandPaletteOpen) return false

    return when (event.key) {
        Key.Spacebar -> {
            controller.togglePlayPause()
            true
        }
        Key.DirectionLeft -> {
            controller.seekBy(-5_000L)
            true
        }
        Key.DirectionRight -> {
            controller.seekBy(5_000L)
            true
        }
        Key.L -> {
            val s = controller.state.value
            if (s.isRightPanelOpen && s.rightPanelTab == RightPanelTab.LYRICS) {
                controller.toggleRightPanel()
            } else {
                controller.selectRightPanelTab(RightPanelTab.LYRICS)
            }
            true
        }
        Key.Q -> {
            val s = controller.state.value
            if (s.isRightPanelOpen && s.rightPanelTab == RightPanelTab.QUEUE) {
                controller.toggleRightPanel()
            } else {
                controller.selectRightPanelTab(RightPanelTab.QUEUE)
            }
            true
        }
        Key.E -> {
            val nextDest = if (controller.state.value.destination == DesktopDestination.EQUALIZER) {
                DesktopDestination.HOME
            } else {
                DesktopDestination.EQUALIZER
            }
            controller.navigate(nextDest)
            true
        }
        Key.F -> {
            controller.toggleCinemaStage()
            true
        }
        Key.S -> {
            controller.toggleShuffle()
            true
        }
        Key.R -> {
            controller.cycleRepeatMode()
            true
        }
        Key.M -> {
            controller.toggleMute()
            true
        }
        else -> false
    }
}

private fun loadAppWindowIcon(): BitmapPainter? = runCatching {
    Thread.currentThread().contextClassLoader
        ?.getResourceAsStream("icons/sitara.png")
        ?.use { stream -> ImageIO.read(stream)?.toComposeImageBitmap()?.let(::BitmapPainter) }
}.getOrNull()
