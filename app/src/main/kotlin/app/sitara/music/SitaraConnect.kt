package app.sitara.music

import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectCommandHandler
import app.sitara.music.core.player.ConnectQueueItem
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.ConnectState
import app.sitara.music.core.player.ConnectStateProvider
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.source.lyrics.LyricsCursor
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Owns the lifecycle of [SitaraConnectServer] for local Wi-Fi remote control.
 * Starts only when enabled in Settings, stops immediately when disabled or detached, and exposes
 * a UI-ready [ConnectStatus] flow for Settings without leaking sockets across rapid toggles.
 */
class SitaraConnectBridge(
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val serverFactory: (ConnectStateProvider, ConnectCommandHandler) -> SitaraConnectServer = { provider, handler ->
        SitaraConnectServer(provider, handler, bindAddress = InetAddress.getByName("0.0.0.0"))
    },
) {
    private val lock = Any()
    private val stateRef = AtomicReference(ConnectStateProvider { ConnectState() })
    private val commandRef = AtomicReference(ConnectCommandHandler {})
    private val _status = MutableStateFlow<ConnectStatus>(ConnectStatus.Off)

    val status: StateFlow<ConnectStatus> = _status

    private var desiredEnabled = false
    private var activeServer: SitaraConnectServer? = null
    private var lifecycleJob: Job? = null

    fun attach(provider: ConnectStateProvider, handler: ConnectCommandHandler) {
        stateRef.set(provider)
        commandRef.set(handler)
    }

    fun detach() {
        stateRef.set(ConnectStateProvider { ConnectState() })
        commandRef.set(ConnectCommandHandler {})
    }

    fun setEnabled(enabled: Boolean) {
        val toClose: SitaraConnectServer?
        val previousJob: Job?
        synchronized(lock) {
            val alreadyInState = enabled == desiredEnabled &&
                ((enabled && (activeServer != null || lifecycleJob?.isActive == true)) || (!enabled && activeServer == null))
            if (alreadyInState) return
            desiredEnabled = enabled
            previousJob = lifecycleJob
            lifecycleJob = null
            toClose = if (!enabled) activeServer.also { activeServer = null } else null
            _status.value = if (enabled) ConnectStatus.Starting else ConnectStatus.Off
        }
        previousJob?.cancel()
        if (!enabled) {
            if (toClose != null) {
                scope.launch(ioDispatcher) { runCatching { toClose.close() } }
            }
            return
        }
        val job = scope.launch(ioDispatcher) {
            var created: SitaraConnectServer? = null
            val server = try {
                serverFactory(
                    ConnectStateProvider { stateRef.get().currentState() },
                    ConnectCommandHandler { commandRef.get().onCommand(it) },
                ).also {
                    created = it
                    it.start()
                }
            } catch (e: CancellationException) {
                created?.let { runCatching { it.close() } }
                throw e
            } catch (e: Exception) {
                created?.let { runCatching { it.close() } }
                synchronized(lock) {
                    if (desiredEnabled) _status.value = ConnectStatus.Failed
                }
                return@launch
            }
            val keep = synchronized(lock) {
                if (desiredEnabled) {
                    activeServer = server
                    true
                } else {
                    false
                }
            }
            if (!keep) {
                runCatching { server.close() }
                return@launch
            }
            try {
                server.status.collect { serverStatus ->
                    synchronized(lock) {
                        if (desiredEnabled && activeServer === server) {
                            _status.value = serverStatus.toUiStatus()
                        }
                    }
                }
            } finally {
                synchronized(lock) {
                    if (activeServer === server) activeServer = null
                }
                runCatching { server.close() }
            }
        }
        synchronized(lock) {
            if (desiredEnabled) {
                lifecycleJob = job
            } else {
                job.cancel()
            }
        }
    }

    fun stop() = setEnabled(false)
}

internal fun ConnectServerStatus.toUiStatus(): ConnectStatus {
    val serverUrl = url
    val serverPin = pin
    return if (running && serverUrl != null && serverPin != null) {
        ConnectStatus.Running(serverUrl, serverPin)
    } else {
        ConnectStatus.Off
    }
}

internal fun PlayerUiState.toConnectState(): ConnectState {
    val current = track
    val activeLyric = (lyrics as? LyricsState.Found)?.lyrics?.let { found ->
        val idx = LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(positionMs, lyricsOffsetMs))
        found.lines.getOrNull(idx)?.text
    }
    return ConnectState(
        trackTitle = current?.title,
        artist = current?.artist,
        album = current?.album,
        positionMs = positionMs,
        durationMs = durationMs,
        isPlaying = isPlaying,
        shuffled = shuffled,
        repeatMode = repeatMode.name,
        liked = liked,
        upNext = upNext.mapIndexed { index, item -> ConnectQueueItem(index, item.title, item.artist, item.durationMs) },
        activeLyricLine = activeLyric,
        artworkUrl = current?.artwork?.imageUrl,
    )
}

internal fun dispatchConnectCommand(command: ConnectCommand, actions: PlayerActions) {
    when (command) {
        ConnectCommand.TogglePlay -> actions.togglePlay()
        ConnectCommand.Next -> actions.next()
        ConnectCommand.Previous -> actions.previous()
        ConnectCommand.ToggleShuffle -> actions.toggleShuffle()
        ConnectCommand.CycleRepeat -> actions.cycleRepeat()
        ConnectCommand.ToggleLike -> actions.toggleLike()
        is ConnectCommand.Seek -> actions.seekTo(command.positionMs)
        is ConnectCommand.PlayQueueIndex -> actions.playQueueIndex(command.index)
    }
}
