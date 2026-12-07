package app.sitara.music.desktop

import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.PlaybackTuning
import java.io.File
import java.nio.file.Files
import java.nio.file.Paths
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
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
    ): String? {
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
    ): List<String> {
        val effectiveVolume = if (muted) 0f else volume.coerceIn(0f, 1f)
        val startSeconds = (startPositionMs.coerceAtLeast(0L) / 1_000.0)
        val filterGraph = buildFilterGraph(equaliser, tuning)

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
                if (abs(tuning.speed - 1f) > 0.005f) {
                    add(String.format(Locale.US, "--speed=%.3f", tuning.speed))
                }
                val eqOnlyGraph = buildFilterGraph(equaliser, PlaybackTuning(speed = 1f, semitones = tuning.semitones))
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
                if (abs(tuning.speed - 1f) > 0.005f) {
                    add("--rate=${String.format(Locale.US, "%.3f", tuning.speed)}")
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
                AudioBackendKind.FFPLAY to "ffplay.exe",
                AudioBackendKind.MPV to "mpv.exe",
                AudioBackendKind.VLC to "vlc.exe",
            )
        } else {
            listOf(
                AudioBackendKind.FFPLAY to "ffplay",
                AudioBackendKind.MPV to "mpv",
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
            val eqBoost = if (equaliser.enabled) {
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
            volume = t.volume,
            muted = t.muted,
            trackSeed = trackSeed,
            equaliser = t.equaliser,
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

    override fun release() {
        stop()
        runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) }
    }

    private fun restartProcessIfPlaying() {
        val current = _telemetry.value
        if (current.isPlaying && current.activeStreamUrl != null) {
            launchNativeProcess(current.activeStreamUrl, current.positionMs)
        }
    }

    private fun launchNativeProcess(url: String, startPositionMs: Long) {
        destroyProcess()
        val current = _telemetry.value
        val cmd = DesktopAudioFilterBuilder.buildCommand(
            binary = binary,
            url = url,
            startPositionMs = startPositionMs,
            volume = current.volume,
            muted = current.muted,
            tuning = current.tuning,
            equaliser = current.equaliser,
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
            volume = t.volume,
            muted = t.muted,
            trackSeed = trackSeed,
            equaliser = t.equaliser,
        )
    }
}

/** Factory selecting the best available desktop audio backend for the current OS. */
object DesktopAudioBridge {
    fun create(scope: CoroutineScope): DesktopAudioBackend {
        val native = DesktopBinaryLocator.detect()
        return if (native != null) {
            ProcessAudioBackend(native, scope)
        } else {
            ClockSimulationBackend(scope)
        }
    }
}
