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

/** Entry point for Sitara Desktop across macOS, Windows, and Linux. */
fun main() = application {
    val appScope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val controller = remember { DesktopController.createLive(appScope) }
    val shutdownHook = remember { Thread { controller.shutdown(); appScope.cancel() }.also { runCatching { Runtime.getRuntime().addShutdownHook(it) } } }
    val state by controller.state.collectAsState()
    val windowState = rememberWindowState(size = DpSize(1380.dp, 880.dp), position = WindowPosition.Aligned(Alignment.Center))
    val title = state.currentTrack?.takeIf { state.isPlaying }?.let { "${it.title} — ${it.artist} · Sitara" } ?: "Sitara"
    val icon = remember {
        runCatching { Thread.currentThread().contextClassLoader?.getResourceAsStream("icons/sitara.png")?.use { ImageIO.read(it)?.toComposeImageBitmap()?.let(::BitmapPainter) } }.getOrNull()
    }

    Window(
        onCloseRequest = { runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }; controller.shutdown(); appScope.cancel(); exitApplication() },
        state = windowState, title = title, icon = icon,
        onPreviewKeyEvent = { handleGlobalPreviewKey(it, controller) },
        onKeyEvent = { handleGlobalShortcutKey(it, controller) },
    ) {
        LaunchedEffect(window) { window.minimumSize = Dimension(960, 640) }
        SitaraDesktopApp(controller)
    }
}

internal fun handleGlobalPreviewKey(event: KeyEvent, controller: DesktopController): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.K) { controller.toggleCommandPalette(); return true }
    if (event.key != Key.Escape) return false
    val s = controller.state.value
    val handler: (() -> Unit)? = when {
        s.isCommandPaletteOpen -> controller::closeCommandPalette
        s.isSignalPathOpen -> controller::closeSignalPath
        s.isPosterStudioOpen -> controller::closePosterStudio
        s.isCinemaStageOpen -> { { controller.setCinemaStageOpen(false) } }
        s.openCollection != null -> controller::closeCollection
        else -> null
    }
    return handler?.also { it() } != null
}

internal fun handleGlobalShortcutKey(event: KeyEvent, controller: DesktopController): Boolean {
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed || controller.state.value.isCommandPaletteOpen) return false
    fun toggleTab(tab: RightPanelTab) = with(controller.state.value) { if (isRightPanelOpen && rightPanelTab == tab) controller.toggleRightPanel() else controller.selectRightPanelTab(tab) }
    val action: (() -> Unit)? = when (event.key) {
        Key.Spacebar -> controller::togglePlayPause
        Key.DirectionLeft -> { { controller.seekBy(-5_000L) } }
        Key.DirectionRight -> { { controller.seekBy(5_000L) } }
        Key.L -> { { toggleTab(RightPanelTab.LYRICS) } }
        Key.Q -> { { toggleTab(RightPanelTab.QUEUE) } }
        Key.E -> { { controller.navigate(if (controller.state.value.destination == DesktopDestination.EQUALIZER) DesktopDestination.HOME else DesktopDestination.EQUALIZER) } }
        Key.F -> controller::toggleCinemaStage
        Key.S -> { { controller.toggleShuffle() } }
        Key.R -> controller::cycleRepeatMode
        Key.M -> controller::toggleMute
        else -> null
    }
    return action?.also { it() } != null
}
