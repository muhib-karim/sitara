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

fun main() = application {
    val scope = remember { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    val ctrl = remember { DesktopController.createLive(scope) }
    val hook = remember { Thread { ctrl.shutdown(); scope.cancel() }.also { runCatching { Runtime.getRuntime().addShutdownHook(it) } } }
    val state by ctrl.state.collectAsState()
    val winState = rememberWindowState(size = DpSize(1380.dp, 880.dp), position = WindowPosition.Aligned(Alignment.Center))
    val title = state.currentTrack?.takeIf { state.isPlaying }?.let { "${it.title} — ${it.artist} · Sitara" } ?: "Sitara"
    val icon = remember { runCatching { Thread.currentThread().contextClassLoader?.getResourceAsStream("icons/sitara.png")?.use { ImageIO.read(it)?.toComposeImageBitmap()?.let(::BitmapPainter) } }.getOrNull() }
    Window({ runCatching { Runtime.getRuntime().removeShutdownHook(hook) }; ctrl.shutdown(); scope.cancel(); exitApplication() }, winState, title = title, icon = icon, onPreviewKeyEvent = { handleGlobalPreviewKey(it, ctrl) }, onKeyEvent = { handleGlobalShortcutKey(it, ctrl) }) {
        LaunchedEffect(window) { window.minimumSize = Dimension(960, 640) }; SitaraDesktopApp(ctrl)
    }
}

internal fun handleGlobalPreviewKey(event: KeyEvent, controller: DesktopController): Boolean {
    if (event.type != KeyEventType.KeyDown) return false
    if ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.K) { controller.toggleCommandPalette(); return true }
    if (event.key == Key.F11 || ((event.isCtrlPressed || event.isMetaPressed) && event.key == Key.T)) { controller.toggleTvMode(); return true }
    if (event.key != Key.Escape) return false
    val s = controller.state.value
    val act: (() -> Unit)? = when {
        s.isCommandPaletteOpen -> controller::closeCommandPalette
        s.isSignalPathOpen -> controller::closeSignalPath
        s.isPosterStudioOpen -> controller::closePosterStudio
        s.isTvModeOpen -> { { controller.setTvModeOpen(false) } }
        s.isCinemaStageOpen -> { { controller.setCinemaStageOpen(false) } }
        s.openCollection != null -> controller::closeCollection
        else -> null
    }
    return act?.also { it() } != null
}

internal fun handleGlobalShortcutKey(event: KeyEvent, controller: DesktopController): Boolean {
    val cur = controller.state.value
    if (event.type != KeyEventType.KeyDown || event.isCtrlPressed || event.isMetaPressed || event.isAltPressed || cur.isCommandPaletteOpen) return false
    if (cur.isTvModeOpen && (event.key == Key.DirectionLeft || event.key == Key.DirectionRight || event.key == Key.DirectionUp || event.key == Key.DirectionDown || event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.Spacebar)) return false
    fun toggleTab(tab: RightPanelTab) = with(controller.state.value) { if (isRightPanelOpen && rightPanelTab == tab) controller.toggleRightPanel() else controller.selectRightPanelTab(tab) }
    val act: (() -> Unit)? = when (event.key) {
        Key.Spacebar -> controller::togglePlayPause; Key.DirectionLeft -> { { controller.seekBy(-5_000L) } }; Key.DirectionRight -> { { controller.seekBy(5_000L) } }
        Key.L -> { { toggleTab(RightPanelTab.LYRICS) } }; Key.Q -> { { toggleTab(RightPanelTab.QUEUE) } }
        Key.E -> { { controller.navigate(if (controller.state.value.destination == DesktopDestination.EQUALIZER) DesktopDestination.HOME else DesktopDestination.EQUALIZER) } }
        Key.F -> controller::toggleCinemaStage; Key.S -> { { controller.toggleShuffle() } }; Key.R -> controller::cycleRepeatMode; Key.M -> controller::toggleMute; else -> null
    }
    return act?.also { it() } != null
}
