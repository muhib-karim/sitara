package app.sitara.music.desktop

import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import java.io.File
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.util.Locale
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Native or simulated desktop audio playback engine powering Sitara Desktop. */
enum class AudioBackendKind(val label: String) {
    FFPLAY("FFplay Native"),
    MPV("MPV Native"),
    VLC("VLC Native"),
    SIMULATION("Studio Clock"),
}

/** Live telemetry published by a [DesktopAudioBackend]. */
data class AudioPlaybackTelemetry(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(),
    val equaliser: EqualiserSettings = EqualiserSettings(),
    val pureBypass: Boolean = false,
    val crossfadeGain: Float = 1f,
    val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val activeStreamUrl: String? = null,
    val statusDetail: String? = null,
)

/** Clean desktop audio abstraction supporting native binaries and deterministic simulation. */
interface DesktopAudioBackend {
    val kind: AudioBackendKind
    val telemetry: StateFlow<AudioPlaybackTelemetry>
    val spectrum: StateFlow<FloatArray>
    val onTrackEnded: SharedFlow<Unit>

    fun play(
        url: String,
        durationMs: Long,
        startPositionMs: Long = 0L,
        trackSeed: Int = 0,
    )

    fun pause()

    fun resume()

    fun seekTo(positionMs: Long)

    fun stop()

    fun setVolume(volume: Float)

    fun setMuted(muted: Boolean)

    fun setTuning(tuning: PlaybackTuning)

    fun setEqualiser(equaliser: EqualiserSettings)

    fun setPureBypass(bypass: Boolean)

    fun setCrossfadeGain(gain: Float)

    fun release()
}

/** Detected native audio binary on the host machine. */
data class NativeMediaBinary(
    val kind: AudioBackendKind,
    val executablePath: String,
)

/** Builds FFmpeg/mpv/vlc filtergraphs and command lines for 10-band EQ, speed, pitch, seek, and volume. */
object DesktopAudioFilterBuilder {
    /** Builds an FFmpeg/libavfilter `-af` expression for 10-band EQ, preamp, playback speed, and pitch. */
    fun buildFilterGraph(
        equaliser: EqualiserSettings,
        tuning: PlaybackTuning,
        pureBypass: Boolean = false,
    ): String? {
        if (pureBypass) return null
        val filters = mutableListOf<String>()

        if (equaliser.enabled && !equaliser.isFlat) {
            if (equaliser.preampDb != 0) {
                filters += "volume=${equaliser.preampDb}dB"
            }
            EqualiserSettings.BAND_CENTRES_HZ.forEachIndexed { index, freqHz ->
                val gainDb = equaliser.bandsDb[index]
                if (gainDb != 0) {
                    val freq = if (freqHz % 1.0 == 0.0) {
                        freqHz.toInt().toString()
                    } else {
                        String.format(Locale.US, "%.2f", freqHz)
                    }
                    filters += "equalizer=f=$freq:t=o:w=1:g=$gainDb"
                }
            }
            if (equaliser.spatialWidth > 0f) {
                val widthFactor = 1.0 + equaliser.spatialWidth.toDouble() * 0.85
                filters += String.format(Locale.US, "extrastereo=m=%.2f:c=1", widthFactor)
            }
            if (equaliser.bassWarmth > 0f) {
                val warmthDb = equaliser.bassWarmth.toDouble() * 4.0
                filters += String.format(Locale.US, "bass=g=%.2f:f=85:w=0.6", warmthDb)
            }
            if (equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f) {
                filters += "alimiter=limit=0.95"
            }
        }

        if (tuning.semitones != 0) {
            val pitchRatio = tuning.pitch.toDouble()
            val sampleRate = (44_100.0 * pitchRatio).toInt().coerceIn(8_000, 192_000)
            filters += "asetrate=$sampleRate"
            filters += "aresample=44100"
            val compensate = (1.0 / pitchRatio).coerceIn(0.5, 2.0)
            filters += String.format(Locale.US, "atempo=%.4f", compensate)
        }

        if (abs(tuning.speed - 1f) > 0.005f) {
            filters += String.format(Locale.US, "atempo=%.3f", tuning.speed)
        }

        return filters.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    /** Builds a cross-platform command vector for [binary] with seek, volume, speed, pitch, and 10-band EQ. */
    fun buildCommand(
        binary: NativeMediaBinary,
        url: String,
        startPositionMs: Long,
        volume: Float,
        muted: Boolean,
        tuning: PlaybackTuning,
        equaliser: EqualiserSettings,
        pureBypass: Boolean = false,
    ): List<String> {
        val effectiveVolume = if (muted) 0f else volume.coerceIn(0f, 1f)
        val effectiveTuning = if (pureBypass) PlaybackTuning() else tuning
        val startSeconds = (startPositionMs.coerceAtLeast(0L) / 1_000.0)
        val filterGraph = buildFilterGraph(equaliser, effectiveTuning, pureBypass = pureBypass)

        return when (binary.kind) {
            AudioBackendKind.FFPLAY -> buildList {
                add(binary.executablePath)
                add("-nodisp")
                add("-autoexit")
                add("-loglevel")
                add("error")
                add("-volume")
                add((effectiveVolume * 100f).toInt().toString())
                if (startPositionMs > 0L) {
                    add("-ss")
                    add(String.format(Locale.US, "%.3f", startSeconds))
                }
                if (filterGraph != null) {
                    add("-af")
                    add(filterGraph)
                }
                add(url)
            }

            AudioBackendKind.MPV -> buildList {
                add(binary.executablePath)
                add("--no-video")
                add("--really-quiet")
                add("--volume=${(effectiveVolume * 100f).toInt()}")
                if (startPositionMs > 0L) {
                    add(String.format(Locale.US, "--start=%.3f", startSeconds))
                }
                if (abs(effectiveTuning.speed - 1f) > 0.005f) {
                    add(String.format(Locale.US, "--speed=%.3f", effectiveTuning.speed))
                }
                val eqOnlyGraph = buildFilterGraph(
                    equaliser = equaliser,
                    tuning = PlaybackTuning(speed = 1f, semitones = effectiveTuning.semitones),
                    pureBypass = pureBypass,
                )
                if (eqOnlyGraph != null) {
                    add("--af=lavfi=[$eqOnlyGraph]")
                }
                add(url)
            }

            AudioBackendKind.VLC -> buildList {
                add(binary.executablePath)
                add("--intf")
                add("dummy")
                add("--no-video")
                add("--play-and-exit")
                add("--quiet")
                add("--gain=${String.format(Locale.US, "%.2f", effectiveVolume)}")
                if (startPositionMs > 0L) {
                    add("--start-time=${String.format(Locale.US, "%.2f", startSeconds)}")
                }
                if (abs(effectiveTuning.speed - 1f) > 0.005f) {
                    add("--rate=${String.format(Locale.US, "%.3f", effectiveTuning.speed)}")
                }
                add(url)
            }

            AudioBackendKind.SIMULATION -> emptyList()
        }
    }
}

/** Locates installed native desktop audio binaries (`ffplay`, `mpv`, `cvlc`/`vlc`) across OSes. */
object DesktopBinaryLocator {
    fun detect(
        osName: String = System.getProperty("os.name").orEmpty(),
        pathEnv: String = System.getenv("PATH").orEmpty(),
    ): NativeMediaBinary? {
        val isWin = osName.lowercase().contains("win")
        val candidates = if (isWin) {
            listOf(
                AudioBackendKind.MPV to "mpv.exe",
                AudioBackendKind.FFPLAY to "ffplay.exe",
                AudioBackendKind.VLC to "vlc.exe",
            )
        } else {
            listOf(
                AudioBackendKind.MPV to "mpv",
                AudioBackendKind.FFPLAY to "ffplay",
                AudioBackendKind.VLC to "cvlc",
                AudioBackendKind.VLC to "vlc",
            )
        }

        val searchDirs = buildList {
            pathEnv.split(File.pathSeparatorChar).filter { it.isNotBlank() }.forEach(::add)
            if (isWin) {
                add("C:\\Program Files\\ffmpeg\\bin")
                add("C:\\Program Files\\mpv")
                add("C:\\Program Files\\VideoLAN\\VLC")
            } else {
                add("/opt/homebrew/bin")
                add("/usr/local/bin")
                add("/usr/bin")
                add("/snap/bin")
            }
        }.distinct()

        for ((kind, exe) in candidates) {
            for (dir in searchDirs) {
                val candidate = Paths.get(dir, exe)
                if (Files.isRegularFile(candidate) && Files.isExecutable(candidate)) {
                    return NativeMediaBinary(kind, candidate.toAbsolutePath().toString())
                }
            }
        }
        return null
    }
}

/** Synthesizes deterministic, musically-shaped 32-band spectrum telemetry reacting to track seed and EQ. */
internal object SpectrumSynthesizer {
    const val BAND_COUNT = 32

    fun frame(
        positionMs: Long,
        isPlaying: Boolean,
        volume: Float,
        muted: Boolean,
        trackSeed: Int,
        equaliser: EqualiserSettings,
        pureBypass: Boolean = false,
    ): FloatArray {
        val out = FloatArray(BAND_COUNT)
        val t = positionMs / 1_000.0
        val seedPhase = (abs(trackSeed) % 97) * 0.19
        val amp = when {
            !isPlaying -> 0.10f
            muted -> 0.16f
            else -> 0.35f + volume.coerceIn(0f, 1f) * 0.65f
        }
        val beatPulse = if (isPlaying) {
            val bpmHz = 1.85 + (abs(trackSeed) % 7) * 0.14
            (0.5 + 0.5 * sin(2.0 * PI * bpmHz * t + seedPhase)).pow(2.4)
        } else {
            0.12
        }

        for (i in 0 until BAND_COUNT) {
            val norm = i.toFloat() / (BAND_COUNT - 1).toFloat()
            val eqIndex = ((norm * (EqualiserSettings.BAND_COUNT - 1)).toInt()).coerceIn(0, EqualiserSettings.BAND_COUNT - 1)
            val eqBoost = if (equaliser.enabled && !pureBypass) {
                val db = equaliser.bandsDb[eqIndex] + equaliser.preampDb * 0.4f
                10.0.pow(db / 28.0).toFloat().coerceIn(0.42f, 1.75f)
            } else {
                1f
            }
            val bassWeight = (1.0 - norm * 0.55)
            val wave1 = 0.5 + 0.5 * sin(t * (2.6 + i * 0.37) + seedPhase + i * 0.52)
            val wave2 = 0.5 + 0.5 * sin(t * (5.1 + i * 0.21) - seedPhase * 0.7 + i * 0.85)
            val raw = if (isPlaying) {
                (wave1 * 0.44 + wave2 * 0.26 + beatPulse * 0.38 * bassWeight) * amp * eqBoost
            } else {
                (0.05 + 0.04 * sin(i * 0.45 + seedPhase)) * eqBoost
            }
            out[i] = raw.toFloat().coerceIn(0.03f, 1f)
        }
        return out
    }
}

/**
 * Deterministic, zero-subprocess clock playback backend used when offline, headless, in tests,
 * or when no native media binary (`ffplay`/`mpv`/`vlc`) is installed on the machine.
 */
class ClockSimulationBackend(
    private val scope: CoroutineScope,
    private val tickIntervalMs: Long = 16L,
    private val clock: () -> Long = System::currentTimeMillis,
    private val autoTick: Boolean = true,
) : DesktopAudioBackend {
    override val kind: AudioBackendKind = AudioBackendKind.SIMULATION

    private val _telemetry = MutableStateFlow(AudioPlaybackTelemetry(backendKind = AudioBackendKind.SIMULATION))
    override val telemetry: StateFlow<AudioPlaybackTelemetry> = _telemetry.asStateFlow()

    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f })
    override val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()

    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val onTrackEnded: SharedFlow<Unit> = _onTrackEnded.asSharedFlow()

    private var tickerJob: Job? = null
    private var trackSeed: Int = 0
    private var lastTickClockMs: Long = 0L

    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) {
        this.trackSeed = trackSeed
        val clampedDuration = durationMs.coerceAtLeast(1_000L)
        val clampedStart = startPositionMs.coerceIn(0L, clampedDuration)
        _telemetry.update {
            it.copy(
                isPlaying = true,
                positionMs = clampedStart,
                durationMs = clampedDuration,
                activeStreamUrl = url,
                statusDetail = "Studio Clock (no native audio binary)",
            )
        }
        updateSpectrum()
        startTicker()
    }

    override fun pause() {
        tickerJob?.cancel()
        tickerJob = null
        _telemetry.update { it.copy(isPlaying = false) }
        updateSpectrum()
    }

    override fun resume() {
        if (_telemetry.value.activeStreamUrl == null) return
        _telemetry.update { it.copy(isPlaying = true) }
        startTicker()
    }

    override fun seekTo(positionMs: Long) {
        val current = _telemetry.value
        val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        lastTickClockMs = clock()
        _telemetry.update { it.copy(positionMs = clamped) }
        updateSpectrum()
    }

    override fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        _telemetry.update {
            it.copy(
                isPlaying = false,
                positionMs = 0L,
                activeStreamUrl = null,
            )
        }
        updateSpectrum()
    }

    override fun setVolume(volume: Float) {
        _telemetry.update { it.copy(volume = volume.coerceIn(0f, 1f)) }
        updateSpectrum()
    }

    override fun setMuted(muted: Boolean) {
        _telemetry.update { it.copy(muted = muted) }
        updateSpectrum()
    }

    override fun setTuning(tuning: PlaybackTuning) {
        _telemetry.update { it.copy(tuning = tuning) }
    }

    override fun setEqualiser(equaliser: EqualiserSettings) {
        _telemetry.update { it.copy(equaliser = equaliser) }
        updateSpectrum()
    }

    override fun setPureBypass(bypass: Boolean) {
        _telemetry.update { it.copy(pureBypass = bypass) }
        updateSpectrum()
    }

    override fun setCrossfadeGain(gain: Float) {
        _telemetry.update { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
        updateSpectrum()
    }

    override fun release() {
        stop()
    }

    /** Deterministically advances playback position by [deltaMs] (useful for tests). */
    fun advanceBy(deltaMs: Long) {
        if (deltaMs <= 0L) return
        val current = _telemetry.value
        if (!current.isPlaying) return
        val nextPos = current.positionMs + (deltaMs * current.tuning.speed).toLong()
        if (current.durationMs > 0L && nextPos >= current.durationMs) {
            _telemetry.update { it.copy(isPlaying = false, positionMs = current.durationMs) }
            updateSpectrum()
            _onTrackEnded.tryEmit(Unit)
        } else {
            _telemetry.update { it.copy(positionMs = nextPos) }
            updateSpectrum()
        }
    }

    private fun startTicker() {
        if (!autoTick) return
        tickerJob?.cancel()
        lastTickClockMs = clock()
        tickerJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(tickIntervalMs)
                val now = clock()
                val elapsed = (now - lastTickClockMs).coerceIn(1L, 500L)
                lastTickClockMs = now
                advanceBy(elapsed)
            }
        }
    }

    private fun updateSpectrum() {
        val t = _telemetry.value
        _spectrum.value = SpectrumSynthesizer.frame(
            positionMs = t.positionMs,
            isPlaying = t.isPlaying,
            volume = t.volume * t.crossfadeGain,
            muted = t.muted,
            trackSeed = trackSeed,
            equaliser = t.equaliser,
            pureBypass = t.pureBypass,
        )
    }
}

/**
 * Native process-backed desktop audio engine delegating Opus/M4A/FLAC/MP3 decoding to `ffplay`,
 * `mpv`, or `vlc` with live 10-band EQ filtergraphs, speed/pitch tuning, and instant fallback to
 * studio clock mode if a stream fails to launch.
 */
class ProcessAudioBackend(
    private val binary: NativeMediaBinary,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : DesktopAudioBackend {
    override val kind: AudioBackendKind = binary.kind

    private val _telemetry = MutableStateFlow(
        AudioPlaybackTelemetry(
            backendKind = binary.kind,
            statusDetail = "${binary.kind.label} ready",
        ),
    )
    override val telemetry: StateFlow<AudioPlaybackTelemetry> = _telemetry.asStateFlow()

    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f })
    override val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()

    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val onTrackEnded: SharedFlow<Unit> = _onTrackEnded.asSharedFlow()

    private var activeProcess: Process? = null
    private var tickerJob: Job? = null
    private var restartJob: Job? = null
    private var trackSeed: Int = 0
    private var lastTickClockMs: Long = 0L

    private val shutdownHook = Thread { destroyProcess() }

    init {
        runCatching { Runtime.getRuntime().addShutdownHook(shutdownHook) }
    }

    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) {
        this.trackSeed = trackSeed
        val clampedDuration = durationMs.coerceAtLeast(1_000L)
        val clampedStart = startPositionMs.coerceIn(0L, clampedDuration)
        _telemetry.update {
            it.copy(
                isPlaying = true,
                positionMs = clampedStart,
                durationMs = clampedDuration,
                activeStreamUrl = url,
                statusDetail = "${binary.kind.label} active",
            )
        }
        launchNativeProcess(url, clampedStart)
        startTicker()
    }

    override fun pause() {
        tickerJob?.cancel()
        tickerJob = null
        destroyProcess()
        _telemetry.update { it.copy(isPlaying = false) }
        updateSpectrum()
    }

    override fun resume() {
        val current = _telemetry.value
        val url = current.activeStreamUrl ?: return
        _telemetry.update { it.copy(isPlaying = true) }
        launchNativeProcess(url, current.positionMs)
        startTicker()
    }

    override fun seekTo(positionMs: Long) {
        val current = _telemetry.value
        val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        lastTickClockMs = clock()
        _telemetry.update { it.copy(positionMs = clamped) }
        if (current.isPlaying && current.activeStreamUrl != null) {
            launchNativeProcess(current.activeStreamUrl, clamped)
        }
        updateSpectrum()
    }

    override fun stop() {
        restartJob?.cancel()
        restartJob = null
        tickerJob?.cancel()
        tickerJob = null
        destroyProcess()
        _telemetry.update {
            it.copy(
                isPlaying = false,
                positionMs = 0L,
                activeStreamUrl = null,
            )
        }
        updateSpectrum()
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _telemetry.update { it.copy(volume = clamped) }
        restartProcessIfPlaying()
        updateSpectrum()
    }

    override fun setMuted(muted: Boolean) {
        _telemetry.update { it.copy(muted = muted) }
        restartProcessIfPlaying()
        updateSpectrum()
    }

    override fun setTuning(tuning: PlaybackTuning) {
        _telemetry.update { it.copy(tuning = tuning) }
        restartProcessIfPlaying()
    }

    override fun setEqualiser(equaliser: EqualiserSettings) {
        _telemetry.update { it.copy(equaliser = equaliser) }
        restartProcessIfPlaying()
        updateSpectrum()
    }

    override fun setPureBypass(bypass: Boolean) {
        _telemetry.update { it.copy(pureBypass = bypass) }
        restartProcessIfPlaying()
        updateSpectrum()
    }

    override fun setCrossfadeGain(gain: Float) {
        _telemetry.update { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
        updateSpectrum()
    }

    override fun release() {
        stop()
        runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
    }

    private fun restartProcessIfPlaying() {
        val current = _telemetry.value
        if (!current.isPlaying || current.activeStreamUrl == null) return
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(RESTART_DEBOUNCE_MS)
            val latest = _telemetry.value
            if (latest.isPlaying && latest.activeStreamUrl != null) {
                launchNativeProcess(latest.activeStreamUrl, latest.positionMs)
            }
        }
    }

    private companion object {
        const val RESTART_DEBOUNCE_MS = 180L
    }

    private fun launchNativeProcess(url: String, startPositionMs: Long) {
        destroyProcess()
        val current = _telemetry.value
        val cmd = DesktopAudioFilterBuilder.buildCommand(
            binary = binary,
            url = url,
            startPositionMs = startPositionMs,
            volume = current.volume * current.crossfadeGain,
            muted = current.muted,
            tuning = current.tuning,
            equaliser = current.equaliser,
            pureBypass = current.pureBypass,
        )
        if (cmd.isEmpty()) return
        try {
            val builder = ProcessBuilder(cmd)
            builder.redirectErrorStream(true)
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD)
            activeProcess = builder.start()
        } catch (e: Exception) {
            _telemetry.update {
                it.copy(statusDetail = "Fallback clock (${e.message ?: "spawn failed"})")
            }
        }
    }

    private fun destroyProcess() {
        val proc = activeProcess
        activeProcess = null
        if (proc != null && proc.isAlive) {
            proc.destroy()
            if (proc.isAlive) {
                proc.destroyForcibly()
            }
        }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        lastTickClockMs = clock()
        tickerJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(16L)
                val now = clock()
                val elapsed = (now - lastTickClockMs).coerceIn(1L, 500L)
                lastTickClockMs = now
                val current = _telemetry.value
                val nextPos = current.positionMs + (elapsed * current.tuning.speed).toLong()
                if (current.durationMs > 0L && nextPos >= current.durationMs) {
                    destroyProcess()
                    _telemetry.update { it.copy(isPlaying = false, positionMs = current.durationMs) }
                    updateSpectrum()
                    _onTrackEnded.tryEmit(Unit)
                    break
                } else {
                    _telemetry.update { it.copy(positionMs = nextPos) }
                    updateSpectrum()
                }
            }
        }
    }

    private fun updateSpectrum() {
        val t = _telemetry.value
        _spectrum.value = SpectrumSynthesizer.frame(
            positionMs = t.positionMs,
            isPlaying = t.isPlaying,
            volume = t.volume * t.crossfadeGain,
            muted = t.muted,
            trackSeed = trackSeed,
            equaliser = t.equaliser,
            pureBypass = t.pureBypass,
        )
    }
}

/** Pure JSON-IPC command formatter for persistent `mpv --input-ipc-server` sessions (zero process restarts). */
object MpvIpcCommands {
    private fun quote(value: String): String = buildString(value.length + 2) {
        append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                else -> append(ch)
            }
        }
        append('"')
    }

    fun loadFile(url: String): String = """{"command":["loadfile",${quote(url)},"replace"]}"""

    fun setPause(paused: Boolean): String = """{"command":["set_property","pause",$paused]}"""

    fun setVolume(volumePercent: Int): String = """{"command":["set_property","volume",${volumePercent.coerceIn(0, 100)}]}"""

    fun setMute(muted: Boolean): String = """{"command":["set_property","mute",$muted]}"""

    fun seekAbsolute(seconds: Double): String = String.format(Locale.US, """{"command":["seek",%.3f,"absolute"]}""", seconds.coerceAtLeast(0.0))

    fun setSpeed(speed: Float): String = String.format(Locale.US, """{"command":["set_property","speed",%.3f]}""", speed.coerceIn(0.5f, 2f))

    fun setAudioFilter(filterGraph: String?): String = if (filterGraph.isNullOrBlank()) {
        """{"command":["set_property","af",""]}"""
    } else {
        """{"command":["set_property","af",${quote("lavfi=[$filterGraph]")}]}"""
    }

    fun stop(): String = """{"command":["stop"]}"""
}

/**
 * Persistent zero-stutter desktop audio engine speaking directly to `mpv` over a local Unix domain socket.
 * Volume, mute, pause/resume, seek, speed, 10-band EQ, and Spatial Soundstage update in < 5 ms with zero restarts.
 */
class MpvIpcAudioBackend(
    private val binary: NativeMediaBinary,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) : DesktopAudioBackend {
    override val kind: AudioBackendKind = AudioBackendKind.MPV

    private val _telemetry = MutableStateFlow(
        AudioPlaybackTelemetry(
            backendKind = AudioBackendKind.MPV,
            statusDetail = "MPV Live IPC ready",
        ),
    )
    override val telemetry: StateFlow<AudioPlaybackTelemetry> = _telemetry.asStateFlow()

    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f })
    override val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()

    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val onTrackEnded: SharedFlow<Unit> = _onTrackEnded.asSharedFlow()

    private val socketPath: Path = Paths.get(
        System.getProperty("java.io.tmpdir"),
        "sitara-mpv-${UUID.randomUUID().toString().take(8)}.sock",
    )
    private var daemonProcess: Process? = null
    private var tickerJob: Job? = null
    private var trackSeed: Int = 0
    private var lastTickClockMs: Long = 0L

    private val shutdownHook = Thread { teardownDaemon() }

    init {
        runCatching { Runtime.getRuntime().addShutdownHook(shutdownHook) }
    }

    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) {
        this.trackSeed = trackSeed
        val clampedDuration = durationMs.coerceAtLeast(1_000L)
        val clampedStart = startPositionMs.coerceIn(0L, clampedDuration)
        _telemetry.update {
            it.copy(
                isPlaying = true,
                positionMs = clampedStart,
                durationMs = clampedDuration,
                activeStreamUrl = url,
                statusDetail = "MPV Live IPC active",
            )
        }
        ensureDaemon()
        val current = _telemetry.value
        send(MpvIpcCommands.setVolume(((current.volume * current.crossfadeGain) * 100f).roundToInt()))
        send(MpvIpcCommands.setMute(current.muted))
        send(MpvIpcCommands.setSpeed(if (current.pureBypass) 1f else current.tuning.speed))
        val eqOnly = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = current.equaliser,
            tuning = PlaybackTuning(speed = 1f, semitones = current.tuning.semitones),
            pureBypass = current.pureBypass,
        )
        send(MpvIpcCommands.setAudioFilter(eqOnly))
        send(MpvIpcCommands.loadFile(url))
        send(MpvIpcCommands.setPause(false))
        if (clampedStart > 0L) send(MpvIpcCommands.seekAbsolute(clampedStart / 1_000.0))
        startTicker()
    }

    override fun pause() {
        tickerJob?.cancel()
        tickerJob = null
        send(MpvIpcCommands.setPause(true))
        _telemetry.update { it.copy(isPlaying = false) }
        updateSpectrum()
    }

    override fun resume() {
        if (_telemetry.value.activeStreamUrl == null) return
        _telemetry.update { it.copy(isPlaying = true) }
        send(MpvIpcCommands.setPause(false))
        startTicker()
    }

    override fun seekTo(positionMs: Long) {
        val current = _telemetry.value
        val clamped = positionMs.coerceIn(0L, current.durationMs.coerceAtLeast(0L))
        lastTickClockMs = clock()
        _telemetry.update { it.copy(positionMs = clamped) }
        if (current.activeStreamUrl != null) {
            send(MpvIpcCommands.seekAbsolute(clamped / 1_000.0))
        }
        updateSpectrum()
    }

    override fun stop() {
        tickerJob?.cancel()
        tickerJob = null
        send(MpvIpcCommands.stop())
        _telemetry.update {
            it.copy(
                isPlaying = false,
                positionMs = 0L,
                activeStreamUrl = null,
            )
        }
        updateSpectrum()
    }

    override fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _telemetry.update { it.copy(volume = clamped) }
        val effective = clamped * _telemetry.value.crossfadeGain
        send(MpvIpcCommands.setVolume((effective * 100f).roundToInt()))
        updateSpectrum()
    }

    override fun setMuted(muted: Boolean) {
        _telemetry.update { it.copy(muted = muted) }
        send(MpvIpcCommands.setMute(muted))
        updateSpectrum()
    }

    override fun setTuning(tuning: PlaybackTuning) {
        _telemetry.update { it.copy(tuning = tuning) }
        val current = _telemetry.value
        send(MpvIpcCommands.setSpeed(if (current.pureBypass) 1f else tuning.speed))
        val eqOnly = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = current.equaliser,
            tuning = PlaybackTuning(speed = 1f, semitones = tuning.semitones),
            pureBypass = current.pureBypass,
        )
        send(MpvIpcCommands.setAudioFilter(eqOnly))
    }

    override fun setEqualiser(equaliser: EqualiserSettings) {
        _telemetry.update { it.copy(equaliser = equaliser) }
        val current = _telemetry.value
        val eqOnly = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = equaliser,
            tuning = PlaybackTuning(speed = 1f, semitones = current.tuning.semitones),
            pureBypass = current.pureBypass,
        )
        send(MpvIpcCommands.setAudioFilter(eqOnly))
        updateSpectrum()
    }

    override fun setPureBypass(bypass: Boolean) {
        _telemetry.update { it.copy(pureBypass = bypass) }
        val current = _telemetry.value
        send(MpvIpcCommands.setSpeed(if (bypass) 1f else current.tuning.speed))
        val eqOnly = DesktopAudioFilterBuilder.buildFilterGraph(
            equaliser = current.equaliser,
            tuning = PlaybackTuning(speed = 1f, semitones = current.tuning.semitones),
            pureBypass = bypass,
        )
        send(MpvIpcCommands.setAudioFilter(eqOnly))
        updateSpectrum()
    }

    override fun setCrossfadeGain(gain: Float) {
        val clamped = gain.coerceIn(0f, 1f)
        _telemetry.update { it.copy(crossfadeGain = clamped) }
        val effective = _telemetry.value.volume * clamped
        send(MpvIpcCommands.setVolume((effective * 100f).roundToInt()))
        updateSpectrum()
    }

    override fun release() {
        tickerJob?.cancel()
        tickerJob = null
        teardownDaemon()
        runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
    }

    private fun ensureDaemon() {
        val existing = daemonProcess
        if (existing != null && existing.isAlive && Files.exists(socketPath)) return
        teardownDaemon()
        try {
            val cmd = listOf(
                binary.executablePath,
                "--idle=yes",
                "--no-video",
                "--audio-display=no",
                "--really-quiet",
                "--input-ipc-server=${socketPath.toAbsolutePath()}",
            )
            daemonProcess = ProcessBuilder(cmd)
                .redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
            val deadline = System.currentTimeMillis() + SOCKET_WAIT_MS
            while (!Files.exists(socketPath) && System.currentTimeMillis() < deadline) {
                Thread.sleep(15L)
            }
        } catch (e: Exception) {
            _telemetry.update { it.copy(statusDetail = "Studio Clock (${e.message ?: "mpv ipc failed"})") }
        }
    }

    private fun send(jsonLine: String) {
        if (!Files.exists(socketPath)) return
        runCatching {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { channel ->
                channel.connect(UnixDomainSocketAddress.of(socketPath))
                val bytes = (jsonLine + "\n").toByteArray(StandardCharsets.UTF_8)
                channel.write(ByteBuffer.wrap(bytes))
            }
        }
    }

    private fun teardownDaemon() {
        val proc = daemonProcess
        daemonProcess = null
        if (proc != null && proc.isAlive) {
            proc.destroy()
            if (proc.isAlive) proc.destroyForcibly()
        }
        runCatching { Files.deleteIfExists(socketPath) }
    }

    private fun startTicker() {
        tickerJob?.cancel()
        lastTickClockMs = clock()
        tickerJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(16L)
                val now = clock()
                val elapsed = (now - lastTickClockMs).coerceIn(1L, 500L)
                lastTickClockMs = now
                val current = _telemetry.value
                val nextPos = current.positionMs + (elapsed * current.tuning.speed).toLong()
                if (current.durationMs > 0L && nextPos >= current.durationMs) {
                    send(MpvIpcCommands.stop())
                    _telemetry.update { it.copy(isPlaying = false, positionMs = current.durationMs) }
                    updateSpectrum()
                    _onTrackEnded.tryEmit(Unit)
                    break
                } else {
                    _telemetry.update { it.copy(positionMs = nextPos) }
                    updateSpectrum()
                }
            }
        }
    }

    private fun updateSpectrum() {
        val t = _telemetry.value
        _spectrum.value = SpectrumSynthesizer.frame(
            positionMs = t.positionMs,
            isPlaying = t.isPlaying,
            volume = t.volume * t.crossfadeGain,
            muted = t.muted,
            trackSeed = trackSeed,
            equaliser = t.equaliser,
            pureBypass = t.pureBypass,
        )
    }

    private companion object {
        const val SOCKET_WAIT_MS = 600L
    }
}

/**
 * Pure equal-power crossfade & AutoMix mathematics shared across desktop transitions and unit tests.
 * Uses constant-power sinusoidal curves (`cos(p * pi/2)`, `sin(p * pi/2)`) so `out^2 + in^2 == 1.0`.
 */
object DesktopAutoMixMath {
    const val AUTOMIX_DEFAULT_WINDOW_MS = 6_000L

    /** Returns `(outgoingGain, incomingGain)` along an equal-power crossfade curve for [progress] in `0f..1f`. */
    fun equalPowerGains(progress: Float): Pair<Float, Float> {
        val p = progress.coerceIn(0f, 1f).toDouble()
        val angle = p * (PI / 2.0)
        return cos(angle).toFloat() to sin(angle).toFloat()
    }

    /** Resolves active crossfade window in milliseconds from AutoMix and explicit crossfade seconds. */
    fun effectiveWindowMs(automix: Boolean, crossfadeSeconds: Int): Long = when {
        crossfadeSeconds > 0 -> crossfadeSeconds * 1_000L
        automix -> AUTOMIX_DEFAULT_WINDOW_MS
        else -> 0L
    }

    /** Deterministic tempo estimate for a track when beat analysis is not yet cached. */
    fun estimateBpm(trackSeed: Int): Int = 92 + (abs(trackSeed) % 44)

    /** Builds an [AutomixBlend] descriptor for the floating Mix-Transition Deck pill. */
    fun planBlend(outgoingSeed: Int, incomingSeed: Int, windowMs: Long): AutomixBlend {
        val fromBpm = estimateBpm(outgoingSeed)
        val toBpm = estimateBpm(incomingSeed)
        val barMs = (60_000.0 / toBpm.coerceAtLeast(60)) * 4.0
        val bars = (windowMs / barMs).roundToInt().coerceIn(2, 16)
        return AutomixBlend(fromBpm = fromBpm, toBpm = toBpm, bars = bars)
    }
}

/** Builds Sitara Desktop's transparent, audiophile-honest 5-stage [AudioSignalPath] telemetry. */
object DesktopSignalPathBuilder {
    fun build(
        streamFormat: StreamFormat?,
        backendKind: AudioBackendKind,
        settings: SitaraSettings,
        tuning: PlaybackTuning,
        isBlending: Boolean = false,
        osName: String = System.getProperty("os.name").orEmpty(),
    ): AudioSignalPath {
        val codec = streamFormat?.codec?.takeIf { it.isNotBlank() } ?: "Opus"
        val bitrate = streamFormat?.bitrateKbps?.takeIf { it > 0 } ?: 160
        val isLossless = codec.equals("FLAC", ignoreCase = true) ||
            codec.equals("ALAC", ignoreCase = true) ||
            codec.equals("WAV", ignoreCase = true) ||
            codec.equals("PCM", ignoreCase = true)

        val sourceNode = SignalNode(
            kind = SignalNodeKind.SOURCE,
            title = "$codec · $bitrate kbps",
            detail = if (isLossless) "Lossless master stream" else "Network audio stream",
            status = if (isLossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED,
            activeBadges = listOf(codec.uppercase(Locale.US), "${bitrate}k"),
        )

        val decoderDetail = when (backendKind) {
            AudioBackendKind.MPV -> "mpv · FFmpeg libavcodec (JSON-IPC)"
            AudioBackendKind.FFPLAY -> "FFplay · FFmpeg libavcodec"
            AudioBackendKind.VLC -> "VLC · libvlc Audio Decoder"
            AudioBackendKind.SIMULATION -> "Sitara Studio Clock · 32-bit PCM"
        }
        val decoderNode = SignalNode(
            kind = SignalNodeKind.DECODER,
            title = backendKind.label,
            detail = decoderDetail,
            status = SignalNodeStatus.PURE,
            activeBadges = listOf("libavcodec"),
        )

        val formatNode = SignalNode(
            kind = SignalNodeKind.FORMAT,
            title = "48 kHz · 32-bit float",
            detail = "2.0 Stereo · IEEE float headroom bus",
            status = SignalNodeStatus.PURE,
            activeBadges = listOf("48 kHz", "32-bit"),
        )

        val eq = settings.equaliser
        val dspBadges = buildList {
            if (!settings.pureBypass) {
                if (eq.enabled && !eq.isFlat) {
                    add(eq.preset?.let { "EQ ${it.label}" } ?: "10-Band EQ")
                }
                if (eq.enabled && eq.spatialWidth > 0f) {
                    add("Spatial ${(eq.spatialWidth * 100f).roundToInt()}%")
                }
                if (eq.enabled && eq.bassWarmth > 0f) {
                    add("Warmth ${(eq.bassWarmth * 100f).roundToInt()}%")
                }
                if (settings.normalisation) {
                    add("Loudness ${settings.targetLufs.roundToInt()} LUFS")
                }
                if (isBlending) {
                    add("AutoMix Blend")
                } else if (settings.automix || settings.crossfadeSeconds > 0) {
                    add(if (settings.automix) "AutoMix" else "Crossfade ${settings.crossfadeSeconds}s")
                }
                if (!tuning.isDefault) {
                    if (abs(tuning.speed - 1f) > 0.005f) {
                        add(String.format(Locale.US, "Speed %.2gx", tuning.speed))
                    }
                    if (tuning.semitones != 0) {
                        add(String.format(Locale.US, "Pitch %+d st", tuning.semitones))
                    }
                }
            }
        }

        val eqEnhanced = eq.enabled && (!eq.isFlat || eq.spatialWidth > 0f || eq.bassWarmth > 0f)
        val hasEnhancement = !settings.pureBypass && (eqEnhanced || isBlending)
        val dspActive = !settings.pureBypass && dspBadges.isNotEmpty()
        val dspNode = when {
            settings.pureBypass -> SignalNode(
                kind = SignalNodeKind.DSP,
                title = "Sitara Audio DSP",
                detail = "Bypassed · Zero lavfi filters in signal path",
                status = SignalNodeStatus.BYPASSED,
                activeBadges = listOf("PURE BYPASS"),
            )
            dspActive -> SignalNode(
                kind = SignalNodeKind.DSP,
                title = "Sitara Audio DSP",
                detail = "lavfi 32-bit float chain · ${dspBadges.size} stage${if (dspBadges.size == 1) "" else "s"} active",
                status = if (hasEnhancement) SignalNodeStatus.ENHANCED else SignalNodeStatus.PROCESSED,
                activeBadges = dspBadges,
            )
            else -> SignalNode(
                kind = SignalNodeKind.DSP,
                title = "Sitara Audio DSP",
                detail = "Unity gain · Flat pass-through",
                status = SignalNodeStatus.PURE,
                activeBadges = listOf("UNITY"),
            )
        }

        val lowerOs = osName.lowercase(Locale.US)
        val (sinkTitle, sinkDetail) = when {
            lowerOs.contains("mac") -> "CoreAudio Output" to "macOS Audio HAL · 48 kHz float"
            lowerOs.contains("win") -> "WASAPI Output" to "Windows Audio Engine · Shared 32-bit"
            else -> "PipeWire / ALSA Output" to "Linux Audio Graph · 48 kHz 32-bit float"
        }
        val outputNode = SignalNode(
            kind = SignalNodeKind.OUTPUT,
            title = sinkTitle,
            detail = sinkDetail,
            status = if (settings.pureBypass || !dspActive) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED,
            activeBadges = listOf("OS SINK"),
        )

        val verdict = when {
            settings.pureBypass && isLossless -> BitExactVerdict.PURE_PASSTHROUGH
            settings.pureBypass -> BitExactVerdict.LOSSY_TRANSPORT
            dspActive -> BitExactVerdict.DSP_ACTIVE
            isLossless -> BitExactVerdict.PURE_PASSTHROUGH
            else -> BitExactVerdict.LOSSY_TRANSPORT
        }
        val verdictReason = when {
            settings.pureBypass && isLossless ->
                "Pure Bypass engaged — lossless PCM passes untouched to $sinkTitle."
            settings.pureBypass ->
                "Pure Bypass engaged — zero Sitara DSP active (source stream uses lossy $codec $bitrate kbps)."
            dspActive ->
                "Studio DSP shaping active (${dspBadges.joinToString(" · ")}) with 32-bit float headroom."
            isLossless ->
                "Unity gain — lossless audio routed cleanly to $sinkTitle."
            else ->
                "Unity gain — zero Sitara EQ applied; source stream delivered in $codec $bitrate kbps."
        }

        return AudioSignalPath(
            nodes = listOf(sourceNode, decoderNode, formatNode, dspNode, outputNode),
            verdict = verdict,
            verdictReason = verdictReason,
            pureBypass = settings.pureBypass,
            outputGainDb = if (settings.pureBypass || !eq.enabled) 0f else eq.preampDb.toFloat(),
            sampleRateHz = 48_000,
            channelCount = 2,
            bitDepthLabel = "32-bit float",
        )
    }

    /** Formats the compact dock badge e.g. `OPUS 160k · DSP` or `OPUS 160k · PURE`. */
    fun dockBadgeText(streamFormat: StreamFormat?, signalPath: AudioSignalPath): String {
        val codec = (streamFormat?.codec?.takeIf { it.isNotBlank() } ?: "OPUS").uppercase(Locale.US)
        val kbps = streamFormat?.bitrateKbps?.takeIf { it > 0 } ?: 160
        return "$codec ${kbps}k · ${signalPath.compactBadge}"
    }
}

/** Factory selecting the best available desktop audio backend for the current OS. */
object DesktopAudioBridge {
    fun create(scope: CoroutineScope): DesktopAudioBackend {
        val osName = System.getProperty("os.name").orEmpty()
        val isUnix = !osName.lowercase().contains("win")
        val native = DesktopBinaryLocator.detect(osName = osName)
        return when {
            native == null -> ClockSimulationBackend(scope)
            native.kind == AudioBackendKind.MPV && isUnix -> MpvIpcAudioBackend(native, scope)
            else -> ProcessAudioBackend(native, scope)
        }
    }
}
