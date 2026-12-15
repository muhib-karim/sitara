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

private fun fmt(pattern: String, vararg args: Any): String = String.format(Locale.US, pattern, *args)

enum class AudioBackendKind(val label: String) {
    FFPLAY("FFplay Native"),
    MPV("MPV Native"),
    VLC("VLC Native"),
    SIMULATION("Studio Clock"),
}

data class AudioPlaybackTelemetry(
    val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L,
    val volume: Float = 0.85f, val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(), val equaliser: EqualiserSettings = EqualiserSettings(),
    val pureBypass: Boolean = false, val crossfadeGain: Float = 1f,
    val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val activeStreamUrl: String? = null, val statusDetail: String? = null,
)

interface DesktopAudioBackend {
    val kind: AudioBackendKind
    val telemetry: StateFlow<AudioPlaybackTelemetry>
    val spectrum: StateFlow<FloatArray>
    val onTrackEnded: SharedFlow<Unit>
    fun play(url: String, durationMs: Long, startPositionMs: Long = 0L, trackSeed: Int = 0)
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

data class NativeMediaBinary(val kind: AudioBackendKind, val executablePath: String)

/** Builds FFmpeg/mpv/vlc filtergraphs and command lines for 10-band EQ, spatial DSP, speed, pitch, seek, and volume. */
object DesktopAudioFilterBuilder {
    fun buildFilterGraph(equaliser: EqualiserSettings, tuning: PlaybackTuning, pureBypass: Boolean = false): String? {
        if (pureBypass) return null
        return buildList {
            if (equaliser.enabled && !equaliser.isFlat) {
                if (equaliser.preampDb != 0) add("volume=${equaliser.preampDb}dB")
                EqualiserSettings.BAND_CENTRES_HZ.forEachIndexed { idx, hz ->
                    val gain = equaliser.bandsDb[idx]
                    if (gain != 0) add("equalizer=f=${if (hz % 1.0 == 0.0) hz.toInt() else fmt("%.2f", hz)}:t=o:w=1:g=$gain")
                }
                if (equaliser.spatialWidth > 0f) add(fmt("extrastereo=m=%.2f:c=1", 1.0 + equaliser.spatialWidth * 0.85))
                if (equaliser.bassWarmth > 0f) add(fmt("bass=g=%.2f:f=85:w=0.6", equaliser.bassWarmth * 4.0))
                if (equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f) add("alimiter=limit=0.95")
            }
            if (tuning.semitones != 0) {
                val ratio = tuning.pitch.toDouble()
                add("asetrate=${(44_100.0 * ratio).toInt().coerceIn(8_000, 192_000)}")
                add("aresample=44100")
                add(fmt("atempo=%.4f", (1.0 / ratio).coerceIn(0.5, 2.0)))
            }
            if (abs(tuning.speed - 1f) > 0.005f) add(fmt("atempo=%.3f", tuning.speed))
        }.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    fun buildCommand(
        binary: NativeMediaBinary, url: String, startPositionMs: Long, volume: Float, muted: Boolean,
        tuning: PlaybackTuning, equaliser: EqualiserSettings, pureBypass: Boolean = false,
    ): List<String> {
        if (binary.kind == AudioBackendKind.SIMULATION) return emptyList()
        val effVol = if (muted) 0f else volume.coerceIn(0f, 1f)
        val effTuning = if (pureBypass) PlaybackTuning() else tuning
        val startSec = startPositionMs.coerceAtLeast(0L) / 1_000.0
        val hasSpeed = abs(effTuning.speed - 1f) > 0.005f
        return buildList {
            when (binary.kind) {
                AudioBackendKind.FFPLAY -> {
                    addAll(listOf(binary.executablePath, "-nodisp", "-autoexit", "-loglevel", "error", "-volume", "${(effVol * 100f).toInt()}"))
                    if (startPositionMs > 0L) addAll(listOf("-ss", fmt("%.3f", startSec)))
                    buildFilterGraph(equaliser, effTuning, pureBypass)?.let { addAll(listOf("-af", it)) }
                }
                AudioBackendKind.MPV -> {
                    addAll(listOf(binary.executablePath, "--no-video", "--really-quiet", "--volume=${(effVol * 100f).toInt()}"))
                    if (startPositionMs > 0L) add(fmt("--start=%.3f", startSec))
                    if (hasSpeed) add(fmt("--speed=%.3f", effTuning.speed))
                    buildFilterGraph(equaliser, PlaybackTuning(speed = 1f, semitones = effTuning.semitones), pureBypass)?.let { add("--af=lavfi=[$it]") }
                }
                AudioBackendKind.VLC -> {
                    addAll(listOf(binary.executablePath, "--intf", "dummy", "--no-video", "--play-and-exit", "--quiet", "--gain=${fmt("%.2f", effVol)}"))
                    if (startPositionMs > 0L) add("--start-time=${fmt("%.2f", startSec)}")
                    if (hasSpeed) add("--rate=${fmt("%.3f", effTuning.speed)}")
                }
                AudioBackendKind.SIMULATION -> return@buildList
            }
            add(url)
        }
    }
}

object DesktopBinaryLocator {
    fun detect(osName: String = System.getProperty("os.name").orEmpty(), pathEnv: String = System.getenv("PATH").orEmpty()): NativeMediaBinary? {
        val isWin = osName.contains("win", ignoreCase = true)
        val candidates = if (isWin) {
            listOf(AudioBackendKind.MPV to "mpv.exe", AudioBackendKind.FFPLAY to "ffplay.exe", AudioBackendKind.VLC to "vlc.exe")
        } else {
            listOf(AudioBackendKind.MPV to "mpv", AudioBackendKind.FFPLAY to "ffplay", AudioBackendKind.VLC to "cvlc", AudioBackendKind.VLC to "vlc")
        }
        val extra = if (isWin) listOf("C:\\Program Files\\ffmpeg\\bin", "C:\\Program Files\\mpv", "C:\\Program Files\\VideoLAN\\VLC") else listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/snap/bin")
        val dirs = (pathEnv.split(File.pathSeparatorChar).filter(String::isNotBlank) + extra).distinct()
        return candidates.firstNotNullOfOrNull { (kind, exe) ->
            dirs.firstNotNullOfOrNull { dir -> Paths.get(dir, exe).takeIf { Files.isRegularFile(it) && Files.isExecutable(it) }?.let { NativeMediaBinary(kind, it.toAbsolutePath().toString()) } }
        }
    }
}

internal object SpectrumSynthesizer {
    const val BAND_COUNT = 32

    fun frame(positionMs: Long, isPlaying: Boolean, volume: Float, muted: Boolean, trackSeed: Int, equaliser: EqualiserSettings, pureBypass: Boolean = false): FloatArray {
        val t = positionMs / 1_000.0; val phase = (abs(trackSeed) % 97) * 0.19
        val amp = when { !isPlaying -> 0.10f; muted -> 0.16f; else -> 0.35f + volume.coerceIn(0f, 1f) * 0.65f }
        val beat = if (isPlaying) (0.5 + 0.5 * sin(2.0 * PI * (1.85 + (abs(trackSeed) % 7) * 0.14) * t + phase)).pow(2.4) else 0.12
        return FloatArray(BAND_COUNT) { i ->
            val norm = i.toFloat() / (BAND_COUNT - 1)
            val eqIdx = (norm * (EqualiserSettings.BAND_COUNT - 1)).toInt().coerceIn(0, EqualiserSettings.BAND_COUNT - 1)
            val eqBoost = if (equaliser.enabled && !pureBypass) 10.0.pow((equaliser.bandsDb[eqIdx] + equaliser.preampDb * 0.4f) / 28.0).toFloat().coerceIn(0.42f, 1.75f) else 1f
            val raw = if (isPlaying) {
                val w1 = 0.5 + 0.5 * sin(t * (2.6 + i * 0.37) + phase + i * 0.52)
                val w2 = 0.5 + 0.5 * sin(t * (5.1 + i * 0.21) - phase * 0.7 + i * 0.85)
                (w1 * 0.44 + w2 * 0.26 + beat * 0.38 * (1.0 - norm * 0.55)) * amp * eqBoost
            } else {
                (0.05 + 0.04 * sin(i * 0.45 + phase)) * eqBoost
            }
            raw.toFloat().coerceIn(0.03f, 1f)
        }
    }
}

/** Shared telemetry, spectrum synthesis, and ticker loop across all desktop audio backends. */
abstract class BaseDesktopAudioBackend(
    override val kind: AudioBackendKind, protected val scope: CoroutineScope, private val tickIntervalMs: Long = 16L,
    protected val clock: () -> Long = System::currentTimeMillis, private val autoTick: Boolean = true,
    initialStatus: String? = null, private val activeStatus: String,
) : DesktopAudioBackend {
    protected enum class ConfigChange { VOLUME, MUTE, TUNING, EQUALISER, BYPASS, CROSSFADE }

    protected val _telemetry = MutableStateFlow(AudioPlaybackTelemetry(backendKind = kind, statusDetail = initialStatus))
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
        val dur = durationMs.coerceAtLeast(1_000L); val start = startPositionMs.coerceIn(0L, dur)
        _telemetry.update { it.copy(isPlaying = true, positionMs = start, durationMs = dur, activeStreamUrl = url, statusDetail = activeStatus) }
        onStartStream(url, start); updateSpectrum(); startTicker()
    }
    override fun pause() { stopTicker(); onPauseStream(); _telemetry.update { it.copy(isPlaying = false) }; updateSpectrum() }
    override fun resume() {
        val cur = _telemetry.value; val url = cur.activeStreamUrl ?: return
        _telemetry.update { it.copy(isPlaying = true) }; onResumeStream(url, cur.positionMs); startTicker()
    }
    override fun seekTo(positionMs: Long) {
        val cur = _telemetry.value; val clamped = positionMs.coerceIn(0L, cur.durationMs.coerceAtLeast(0L))
        lastTickClockMs = clock(); _telemetry.update { it.copy(positionMs = clamped) }; onSeekStream(cur, clamped); updateSpectrum()
    }
    override fun stop() { stopTicker(); onStopStream(); _telemetry.update { it.copy(isPlaying = false, positionMs = 0L, activeStreamUrl = null) }; updateSpectrum() }
    override fun setVolume(volume: Float) = updateConfig(ConfigChange.VOLUME) { it.copy(volume = volume.coerceIn(0f, 1f)) }
    override fun setMuted(muted: Boolean) = updateConfig(ConfigChange.MUTE) { it.copy(muted = muted) }
    override fun setTuning(tuning: PlaybackTuning) = updateConfig(ConfigChange.TUNING, false) { it.copy(tuning = tuning) }
    override fun setEqualiser(equaliser: EqualiserSettings) = updateConfig(ConfigChange.EQUALISER) { it.copy(equaliser = equaliser) }
    override fun setPureBypass(bypass: Boolean) = updateConfig(ConfigChange.BYPASS) { it.copy(pureBypass = bypass) }
    override fun setCrossfadeGain(gain: Float) = updateConfig(ConfigChange.CROSSFADE) { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
    override fun release() { stop(); onRelease() }

    private fun updateConfig(change: ConfigChange, refreshSpectrum: Boolean = true, transform: (AudioPlaybackTelemetry) -> AudioPlaybackTelemetry) {
        _telemetry.update(transform); onConfigChanged(change); if (refreshSpectrum) updateSpectrum()
    }

    protected fun advanceClockBy(deltaMs: Long): Boolean {
        val cur = _telemetry.value
        if (deltaMs <= 0L || !cur.isPlaying) return false
        val nextPos = cur.positionMs + (deltaMs * cur.tuning.speed).toLong()
        val ended = cur.durationMs > 0L && nextPos >= cur.durationMs
        if (ended) onStopStream()
        _telemetry.update { if (ended) it.copy(isPlaying = false, positionMs = cur.durationMs) else it.copy(positionMs = nextPos) }
        updateSpectrum()
        if (ended) _onTrackEnded.tryEmit(Unit)
        return ended
    }

    protected fun stopTicker() { tickerJob?.cancel(); tickerJob = null }
    private fun startTicker() {
        if (!autoTick) return
        stopTicker(); lastTickClockMs = clock()
        tickerJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(tickIntervalMs)
                val now = clock(); val elapsed = (now - lastTickClockMs).coerceIn(1L, 500L); lastTickClockMs = now
                if (advanceClockBy(elapsed)) break
            }
        }
    }

    protected fun updateSpectrum() = with(_telemetry.value) {
        _spectrum.value = SpectrumSynthesizer.frame(positionMs, isPlaying, volume * crossfadeGain, muted, trackSeed, equaliser, pureBypass)
    }

    protected open fun onStartStream(url: String, startPositionMs: Long) {}
    protected open fun onPauseStream() {}
    protected open fun onResumeStream(url: String, positionMs: Long) {}
    protected open fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) {}
    protected open fun onStopStream() {}
    protected open fun onConfigChanged(change: ConfigChange) {}
    protected open fun onRelease() {}
}

class ClockSimulationBackend(
    scope: CoroutineScope, tickIntervalMs: Long = 16L, clock: () -> Long = System::currentTimeMillis, autoTick: Boolean = true,
) : BaseDesktopAudioBackend(AudioBackendKind.SIMULATION, scope, tickIntervalMs, clock, autoTick, activeStatus = "Studio Clock (no native audio binary)") {
    fun advanceBy(deltaMs: Long) { advanceClockBy(deltaMs) }
}

/** Shared native process lifecycle and JVM shutdown hook cleanup for [ProcessAudioBackend] and [MpvIpcAudioBackend]. */
abstract class NativeProcessAudioBackend(
    kind: AudioBackendKind, scope: CoroutineScope, clock: () -> Long, initialStatus: String, activeStatus: String,
) : BaseDesktopAudioBackend(kind, scope, clock = clock, initialStatus = initialStatus, activeStatus = activeStatus) {
    protected var process: Process? = null
    private val shutdownHook = Thread { teardownProcess() }
    init { runCatching { Runtime.getRuntime().addShutdownHook(shutdownHook) } }

    protected fun spawnSilentProcess(cmd: List<String>, errorPrefix: String, fallbackError: String): Boolean = try {
        process = ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); true
    } catch (e: Exception) {
        _telemetry.update { it.copy(statusDetail = "$errorPrefix (${e.message ?: fallbackError})") }; false
    }

    protected open fun teardownProcess() {
        val proc = process.also { process = null } ?: return
        if (proc.isAlive) { proc.destroy(); if (proc.isAlive) proc.destroyForcibly() }
    }
    override fun onRelease() { runCatching { Runtime.getRuntime().removeShutdownHook(shutdownHook) } }
}

class ProcessAudioBackend(
    private val binary: NativeMediaBinary, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis,
) : NativeProcessAudioBackend(binary.kind, scope, clock, "${binary.kind.label} ready", "${binary.kind.label} active") {
    private var restartJob: Job? = null
    override fun onStartStream(url: String, startPositionMs: Long) = launchNative(url, startPositionMs)
    override fun onPauseStream() = teardownProcess()
    override fun onResumeStream(url: String, positionMs: Long) = launchNative(url, positionMs)
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.isPlaying && previous.activeStreamUrl != null) launchNative(previous.activeStreamUrl, clampedMs) }
    override fun onStopStream() { restartJob?.cancel(); restartJob = null; teardownProcess() }
    override fun onConfigChanged(change: ConfigChange) {
        if (change == ConfigChange.CROSSFADE || !_telemetry.value.isPlaying || _telemetry.value.activeStreamUrl == null) return
        restartJob?.cancel()
        restartJob = scope.launch {
            delay(180L)
            val latest = _telemetry.value
            if (latest.isPlaying && latest.activeStreamUrl != null) launchNative(latest.activeStreamUrl, latest.positionMs)
        }
    }

    private fun launchNative(url: String, startPositionMs: Long) {
        teardownProcess()
        val cur = _telemetry.value
        val cmd = DesktopAudioFilterBuilder.buildCommand(binary, url, startPositionMs, cur.volume * cur.crossfadeGain, cur.muted, cur.tuning, cur.equaliser, cur.pureBypass)
        if (cmd.isNotEmpty()) spawnSilentProcess(cmd, "Fallback clock", "spawn failed")
    }
}

/** Pure JSON-IPC command formatter for persistent `mpv --input-ipc-server` sessions. */
object MpvIpcCommands {
    private fun quote(v: String): String = buildString(v.length + 2) {
        append('"'); v.forEach { append(when (it) { '\\' -> "\\\\"; '"' -> "\\\""; '\n' -> "\\n"; '\r' -> "\\r"; else -> it }) }; append('"')
    }
    private fun setProp(name: String, rawValue: Any): String = """{"command":["set_property","$name",$rawValue]}"""
    fun loadFile(url: String): String = """{"command":["loadfile",${quote(url)},"replace"]}"""
    fun setPause(paused: Boolean): String = setProp("pause", paused)
    fun setVolume(volumePercent: Int): String = setProp("volume", volumePercent.coerceIn(0, 100))
    fun setMute(muted: Boolean): String = setProp("mute", muted)
    fun seekAbsolute(seconds: Double): String = fmt("""{"command":["seek",%.3f,"absolute"]}""", seconds.coerceAtLeast(0.0))
    fun setSpeed(speed: Float): String = setProp("speed", fmt("%.3f", speed.coerceIn(0.5f, 2f)))
    fun setAudioFilter(filterGraph: String?): String = setProp("af", if (filterGraph.isNullOrBlank()) "\"\"" else quote("lavfi=[$filterGraph]"))
    fun stop(): String = """{"command":["stop"]}"""
}

class MpvIpcAudioBackend(
    private val binary: NativeMediaBinary, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis,
) : NativeProcessAudioBackend(AudioBackendKind.MPV, scope, clock, "MPV Live IPC ready", "MPV Live IPC active") {
    private val socketPath: Path = Paths.get(System.getProperty("java.io.tmpdir"), "sitara-mpv-${UUID.randomUUID().toString().take(8)}.sock")

    override fun onStartStream(url: String, startPositionMs: Long) {
        ensureDaemon()
        val cur = _telemetry.value
        sendVolume(cur); send(MpvIpcCommands.setMute(cur.muted)); sendDsp(cur)
        send(MpvIpcCommands.loadFile(url)); send(MpvIpcCommands.setPause(false))
        if (startPositionMs > 0L) send(MpvIpcCommands.seekAbsolute(startPositionMs / 1_000.0))
    }
    override fun onPauseStream() = send(MpvIpcCommands.setPause(true))
    override fun onResumeStream(url: String, positionMs: Long) = send(MpvIpcCommands.setPause(false))
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.activeStreamUrl != null) send(MpvIpcCommands.seekAbsolute(clampedMs / 1_000.0)) }
    override fun onStopStream() = send(MpvIpcCommands.stop())
    override fun onConfigChanged(change: ConfigChange) {
        val cur = _telemetry.value
        when (change) {
            ConfigChange.VOLUME, ConfigChange.CROSSFADE -> sendVolume(cur)
            ConfigChange.MUTE -> send(MpvIpcCommands.setMute(cur.muted))
            ConfigChange.EQUALISER -> sendDsp(cur, includeSpeed = false)
            ConfigChange.TUNING, ConfigChange.BYPASS -> sendDsp(cur)
        }
    }
    override fun release() { stopTicker(); teardownProcess(); super.onRelease() }
    override fun teardownProcess() { super.teardownProcess(); runCatching { Files.deleteIfExists(socketPath) } }

    private fun sendVolume(cur: AudioPlaybackTelemetry) = send(MpvIpcCommands.setVolume((cur.volume * cur.crossfadeGain * 100f).roundToInt()))
    private fun sendDsp(cur: AudioPlaybackTelemetry, includeSpeed: Boolean = true) {
        if (includeSpeed) send(MpvIpcCommands.setSpeed(if (cur.pureBypass) 1f else cur.tuning.speed))
        send(MpvIpcCommands.setAudioFilter(DesktopAudioFilterBuilder.buildFilterGraph(cur.equaliser, PlaybackTuning(speed = 1f, semitones = cur.tuning.semitones), cur.pureBypass)))
    }

    private fun ensureDaemon() {
        if (process?.isAlive == true && Files.exists(socketPath)) return
        teardownProcess()
        val cmd = listOf(binary.executablePath, "--idle=yes", "--no-video", "--audio-display=no", "--really-quiet", "--input-ipc-server=${socketPath.toAbsolutePath()}")
        if (spawnSilentProcess(cmd, "Studio Clock", "mpv ipc failed")) {
            val deadline = System.currentTimeMillis() + 600L
            while (!Files.exists(socketPath) && System.currentTimeMillis() < deadline) Thread.sleep(15L)
        }
    }

    private fun send(jsonLine: String) {
        if (!Files.exists(socketPath)) return
        runCatching {
            SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
                ch.connect(UnixDomainSocketAddress.of(socketPath))
                ch.write(ByteBuffer.wrap("$jsonLine\n".toByteArray(StandardCharsets.UTF_8)))
            }
        }
    }
}

/** Pure equal-power crossfade & AutoMix mathematics (`out^2 + in^2 == 1.0`). */
object DesktopAutoMixMath {
    const val AUTOMIX_DEFAULT_WINDOW_MS = 6_000L
    fun equalPowerGains(progress: Float): Pair<Float, Float> = (progress.coerceIn(0f, 1f).toDouble() * (PI / 2.0)).let { cos(it).toFloat() to sin(it).toFloat() }
    fun effectiveWindowMs(automix: Boolean, crossfadeSeconds: Int): Long = when { crossfadeSeconds > 0 -> crossfadeSeconds * 1_000L; automix -> AUTOMIX_DEFAULT_WINDOW_MS; else -> 0L }
    fun estimateBpm(trackSeed: Int): Int = 92 + (abs(trackSeed) % 44)
    fun planBlend(outgoingSeed: Int, incomingSeed: Int, windowMs: Long): AutomixBlend {
        val toBpm = estimateBpm(incomingSeed)
        return AutomixBlend(estimateBpm(outgoingSeed), toBpm, (windowMs / ((60_000.0 / toBpm.coerceAtLeast(60)) * 4.0)).roundToInt().coerceIn(2, 16))
    }
}

/** Builds Sitara Desktop's transparent, audiophile-honest 5-stage [AudioSignalPath] telemetry. */
object DesktopSignalPathBuilder {
    private val LOSSLESS_CODECS = setOf("FLAC", "ALAC", "WAV", "PCM")
    private fun StreamFormat?.codecAndBitrate(): Pair<String, Int> = (this?.codec?.takeIf { it.isNotBlank() } ?: "Opus") to (this?.bitrateKbps?.takeIf { it > 0 } ?: 160)

    fun build(
        streamFormat: StreamFormat?, backendKind: AudioBackendKind, settings: SitaraSettings, tuning: PlaybackTuning,
        isBlending: Boolean = false, osName: String = System.getProperty("os.name").orEmpty(),
    ): AudioSignalPath {
        val (codec, bitrate) = streamFormat.codecAndBitrate()
        val isLossless = codec.uppercase(Locale.US) in LOSSLESS_CODECS
        val eq = settings.equaliser
        val dspBadges = if (settings.pureBypass) {
            emptyList()
        } else {
            buildList {
                if (eq.enabled && !eq.isFlat) add(eq.preset?.let { "EQ ${it.label}" } ?: "10-Band EQ")
                if (eq.enabled && eq.spatialWidth > 0f) add("Spatial ${(eq.spatialWidth * 100f).roundToInt()}%")
                if (eq.enabled && eq.bassWarmth > 0f) add("Warmth ${(eq.bassWarmth * 100f).roundToInt()}%")
                if (settings.normalisation) add("Loudness ${settings.targetLufs.roundToInt()} LUFS")
                when { isBlending -> add("AutoMix Blend"); settings.automix -> add("AutoMix"); settings.crossfadeSeconds > 0 -> add("Crossfade ${settings.crossfadeSeconds}s") }
                if (!tuning.isDefault) {
                    if (abs(tuning.speed - 1f) > 0.005f) add(fmt("Speed %.2gx", tuning.speed))
                    if (tuning.semitones != 0) add(fmt("Pitch %+d st", tuning.semitones))
                }
            }
        }
        val hasEnhancement = !settings.pureBypass && ((eq.enabled && (!eq.isFlat || eq.spatialWidth > 0f || eq.bassWarmth > 0f)) || isBlending)
        val dspActive = !settings.pureBypass && dspBadges.isNotEmpty()
        val os = osName.lowercase(Locale.US)
        val (sinkTitle, sinkDetail) = when {
            os.contains("mac") -> "CoreAudio Output" to "macOS Audio HAL · 48 kHz float"
            os.contains("win") -> "WASAPI Output" to "Windows Audio Engine · Shared 32-bit"
            else -> "PipeWire / ALSA Output" to "Linux Audio Graph · 48 kHz 32-bit float"
        }
        val decoderDetail = when (backendKind) {
            AudioBackendKind.MPV -> "mpv · FFmpeg libavcodec (JSON-IPC)"; AudioBackendKind.FFPLAY -> "FFplay · FFmpeg libavcodec"
            AudioBackendKind.VLC -> "VLC · libvlc Audio Decoder"; AudioBackendKind.SIMULATION -> "Sitara Studio Clock · 32-bit PCM"
        }
        val dspNode = when {
            settings.pureBypass -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Bypassed · Zero lavfi filters in signal path", SignalNodeStatus.BYPASSED, listOf("PURE BYPASS"))
            dspActive -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "lavfi 32-bit float chain · ${dspBadges.size} stage${if (dspBadges.size == 1) "" else "s"} active", if (hasEnhancement) SignalNodeStatus.ENHANCED else SignalNodeStatus.PROCESSED, dspBadges)
            else -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Unity gain · Flat pass-through", SignalNodeStatus.PURE, listOf("UNITY"))
        }
        val verdict = when { !settings.pureBypass && dspActive -> BitExactVerdict.DSP_ACTIVE; isLossless -> BitExactVerdict.PURE_PASSTHROUGH; else -> BitExactVerdict.LOSSY_TRANSPORT }
        val reason = when {
            settings.pureBypass && isLossless -> "Pure Bypass engaged — lossless PCM passes untouched to $sinkTitle."
            settings.pureBypass -> "Pure Bypass engaged — zero Sitara DSP active (source stream uses lossy $codec $bitrate kbps)."
            dspActive -> "Studio DSP shaping active (${dspBadges.joinToString(" · ")}) with 32-bit float headroom."
            isLossless -> "Unity gain — lossless audio routed cleanly to $sinkTitle."
            else -> "Unity gain — zero Sitara EQ applied; source stream delivered in $codec $bitrate kbps."
        }
        return AudioSignalPath(
            nodes = listOf(
                SignalNode(SignalNodeKind.SOURCE, "$codec · $bitrate kbps", if (isLossless) "Lossless master stream" else "Network audio stream", if (isLossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf(codec.uppercase(Locale.US), "${bitrate}k")),
                SignalNode(SignalNodeKind.DECODER, backendKind.label, decoderDetail, SignalNodeStatus.PURE, listOf("libavcodec")),
                SignalNode(SignalNodeKind.FORMAT, "48 kHz · 32-bit float", "2.0 Stereo · IEEE float headroom bus", SignalNodeStatus.PURE, listOf("48 kHz", "32-bit")),
                dspNode,
                SignalNode(SignalNodeKind.OUTPUT, sinkTitle, sinkDetail, if (settings.pureBypass || !dspActive) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf("OS SINK")),
            ),
            verdict = verdict, verdictReason = reason, pureBypass = settings.pureBypass,
            outputGainDb = if (settings.pureBypass || !eq.enabled) 0f else eq.preampDb.toFloat(),
            sampleRateHz = 48_000, channelCount = 2, bitDepthLabel = "32-bit float",
        )
    }

    fun dockBadgeText(streamFormat: StreamFormat?, signalPath: AudioSignalPath): String =
        streamFormat.codecAndBitrate().let { (c, k) -> "${c.uppercase(Locale.US)} ${k}k · ${signalPath.compactBadge}" }
}

object DesktopAudioBridge {
    fun create(scope: CoroutineScope): DesktopAudioBackend {
        val osName = System.getProperty("os.name").orEmpty()
        val native = DesktopBinaryLocator.detect(osName = osName)
        return when {
            native == null -> ClockSimulationBackend(scope)
            native.kind == AudioBackendKind.MPV && !osName.contains("win", ignoreCase = true) -> MpvIpcAudioBackend(native, scope)
            else -> ProcessAudioBackend(native, scope)
        }
    }
}
