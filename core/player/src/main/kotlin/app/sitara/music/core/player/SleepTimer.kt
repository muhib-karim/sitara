package app.sitara.music.core.player

import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SleepTimerState {
    data object Off : SleepTimerState

    data class Counting(val remainingMs: Long) : SleepTimerState

    data object EndOfTrack : SleepTimerState
}

/**
 * The sleep timer's one gain, shared by the main player, the crossfade's two players and the engine's port.
 * Each player multiplies its own envelope by this level, so a sleep fade and a crossfade compose instead of
 * overwriting one another. A cancelled or extended timer sets it back to 1.
 */
class SleepGain {
    var value: Float = 1f
        private set

    private val outputs = mutableListOf<(Float) -> Unit>()

    internal fun attach(output: (Float) -> Unit) {
        outputs += output
        output(value)
    }

    fun set(gain: Float) {
        value = gain.coerceIn(0f, 1f)
        outputs.forEach { it(value) }
    }

    fun reset() = set(1f)
}

/**
 * A player's volume: its crossfade envelope multiplied by [sleepGain]. The crossfader owns the envelope and the
 * sleep timer owns the shared level, so neither writer can undo the other.
 */
internal class PlayerGain(private val sleepGain: SleepGain, private val apply: (Float) -> Unit) {
    private var envelope = 1f

    val volume: Float get() = envelope * sleepGain.value

    init {
        sleepGain.attach { apply(volume) }
    }

    fun setEnvelope(gain: Float) {
        envelope = gain.coerceIn(0f, 1f)
        apply(volume)
    }
}

/**
 * Pauses playback after a number of minutes, which can be extended while counting, or when the current track ends.
 * Ticks once a second against a monotonic [timeSource], so wall-clock corrections
 * can neither stretch nor cut short the countdown. The last [FADE_MS] fade to silence through [onFade], while the
 * published [state] keeps updating once a second.
 */
class SleepTimer(
    private val scope: CoroutineScope,
    private val timeSource: TimeSource,
    private val onFade: (Float) -> Unit = {},
    private val onExpire: () -> Unit,
) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()
    private var job: Job? = null

    // Set while counting; the countdown reads it on every tick, so extending needs no restart.
    private var deadline: TimeMark? = null

    private fun remainingMs(): Long = -(deadline ?: return 0).elapsedNow().inWholeMilliseconds

    fun start(minutes: Int) {
        require(minutes > 0) { "minutes must be positive" }
        job?.cancel()
        deadline = timeSource.markNow() + minutes.minutes
        onFade(1f)
        _state.value = SleepTimerState.Counting(remainingMs())
        job = scope.launch {
            var shown = -1L
            while (true) {
                val remaining = remainingMs()
                if (remaining <= 0) break
                // The public countdown stays on whole seconds even while the fade ticks every 50 ms.
                val whole = ((remaining + 999) / 1_000) * 1_000
                if (whole != shown) {
                    shown = whole
                    _state.value = SleepTimerState.Counting(whole)
                }
                if (remaining <= FADE_MS) {
                    onFade(fadeGain(remaining))
                    delay(minOf(FADE_TICK_MS, remaining))
                } else {
                    // Wake when the displayed whole second changes, not a second after an arbitrary loop wake,
                    // so extending mid-second still ticks where the old countdown would have.
                    val toNextSecond = remaining % TICK_MS
                    delay(minOf(if (toNextSecond == 0L) TICK_MS else toNextSecond, remaining - FADE_MS))
                }
            }
            onFade(0f)
            deadline = null
            job = null
            _state.value = SleepTimerState.Off
            onExpire()
        }
    }

    /** Adds [minutes] to a running countdown; without one there is nothing to extend. */
    fun extend(minutes: Int) {
        require(minutes > 0) { "minutes must be positive" }
        val current = deadline ?: return
        deadline = current + minutes.minutes
        onFade(1f)
        _state.value = SleepTimerState.Counting(remainingMs() / TICK_MS * TICK_MS)
    }

    fun startEndOfTrack() {
        job?.cancel()
        job = null
        deadline = null
        onFade(1f)
        _state.value = SleepTimerState.EndOfTrack
    }

    /** Call when a track finishes; returns true if playback should stop. */
    fun onTrackEnded(): Boolean {
        if (_state.value != SleepTimerState.EndOfTrack) return false
        _state.value = SleepTimerState.Off
        onExpire()
        return true
    }

    fun cancel() {
        job?.cancel()
        job = null
        deadline = null
        onFade(1f)
        _state.value = SleepTimerState.Off
    }

    companion object {
        /** How long before the deadline the player fades to silence. */
        const val FADE_MS = 8_000L

        private const val FADE_TICK_MS = 50L
        private const val TICK_MS = 1_000L

        /** The linear gain for a countdown with [remainingMs] left: 1 outside the fade, 0 at the deadline. */
        fun fadeGain(remainingMs: Long, fadeMs: Long = FADE_MS): Float =
            if (fadeMs <= 0) {
                if (remainingMs <= 0) 0f else 1f
            } else {
                (remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
            }
    }
}
