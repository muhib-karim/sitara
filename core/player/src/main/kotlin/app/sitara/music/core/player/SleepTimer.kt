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

class SleepGain {
    var value: Float = 1f
        private set
    private val outputs = mutableListOf<(Float) -> Unit>()

    internal fun attach(output: (Float) -> Unit) { outputs += output; output(value) }
    fun set(gain: Float) { value = gain.coerceIn(0f, 1f); outputs.forEach { it(value) } }
    fun reset() = set(1f)
}

internal class PlayerGain(private val sleepGain: SleepGain, private val apply: (Float) -> Unit) {
    private var envelope = 1f
    val volume: Float get() = envelope * sleepGain.value

    init { sleepGain.attach { apply(volume) } }

    fun setEnvelope(gain: Float) { envelope = gain.coerceIn(0f, 1f); apply(volume) }
}

class SleepTimer(
    private val scope: CoroutineScope,
    private val timeSource: TimeSource,
    private val onFade: (Float) -> Unit = {},
    private val onExpire: () -> Unit,
) {
    private val _state = MutableStateFlow<SleepTimerState>(SleepTimerState.Off)
    val state: StateFlow<SleepTimerState> = _state.asStateFlow()
    private var job: Job? = null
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
                val whole = ((remaining + 999) / 1_000) * 1_000
                if (whole != shown) { shown = whole; _state.value = SleepTimerState.Counting(whole) }
                if (remaining <= FADE_MS) {
                    onFade(fadeGain(remaining))
                    delay(minOf(FADE_TICK_MS, remaining))
                } else {
                    val toNextSecond = remaining % TICK_MS
                    delay(minOf(if (toNextSecond == 0L) TICK_MS else toNextSecond, remaining - FADE_MS))
                }
            }
            onFade(0f); deadline = null; job = null
            _state.value = SleepTimerState.Off
            onExpire()
        }
    }

    fun extend(minutes: Int) {
        require(minutes > 0) { "minutes must be positive" }
        deadline = (deadline ?: return) + minutes.minutes
        onFade(1f)
        _state.value = SleepTimerState.Counting(remainingMs() / TICK_MS * TICK_MS)
    }

    fun startEndOfTrack() = stopTo(SleepTimerState.EndOfTrack)

    fun onTrackEnded(): Boolean {
        if (_state.value != SleepTimerState.EndOfTrack) return false
        _state.value = SleepTimerState.Off
        onExpire()
        return true
    }

    fun cancel() = stopTo(SleepTimerState.Off)

    private fun stopTo(next: SleepTimerState) {
        job?.cancel(); job = null; deadline = null
        onFade(1f)
        _state.value = next
    }

    companion object {
        const val FADE_MS = 8_000L
        private const val FADE_TICK_MS = 50L
        private const val TICK_MS = 1_000L

        fun fadeGain(remainingMs: Long, fadeMs: Long = FADE_MS): Float = when {
            fadeMs <= 0 -> if (remainingMs <= 0) 0f else 1f
            else -> (remainingMs.toFloat() / fadeMs).coerceIn(0f, 1f)
        }
    }
}
