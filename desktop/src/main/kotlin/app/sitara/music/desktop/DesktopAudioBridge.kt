package app.sitara.music.desktop

import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import com.grack.nanojson.JsonParser
import java.io.File
import java.io.RandomAccessFile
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

enum class AutoEqProfile(
    val label: String,
    val shortLabel: String,
    val bandsDb: List<Int>,
) {
    OFF("Off / Direct", "Off", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    HARMAN_2019("Harman Over-Ear 2019", "Harman 2019", listOf(3, 2, 0, -1, 0, 1, 2, 2, 1, 0)),
    HD650("Sennheiser HD 650", "HD 650", listOf(4, 3, 1, -1, 0, 0, 1, 2, 2, 3)),
    HD600("Sennheiser HD 600", "HD 600", listOf(4, 3, 1, 0, 0, 0, 0, 1, 2, 2)),
    DT770("Beyerdynamic DT 770 Pro", "DT 770 Pro", listOf(2, 1, 0, 1, 1, 0, 1, -3, -4, -1)),
    ATH_M50X("Audio-Technica ATH-M50x", "ATH-M50x", listOf(-1, -2, -2, 0, 1, 2, 1, -2, 1, 2)),
    AIRPODS_PRO_2("Apple AirPods Pro 2", "AirPods Pro 2", listOf(1, 1, 0, -1, 0, 1, 2, 1, 1, 2)),
    SONY_XM5("Sony WH-1000XM5", "WH-1000XM5", listOf(-4, -3, -2, 0, 1, 2, 3, 2, 2, 3)),
    BLESSING_3("Moondrop Blessing 3 IEM", "Blessing 3", listOf(2, 1, 0, 0, 0, 0, -1, 1, 2, 1)),
    SUNDARA("HiFiMAN Sundara Planar", "Sundara", listOf(4, 3, 1, 0, 0, 1, 2, 0, -1, 1)),
}

data class AudioPlaybackTelemetry(
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val volume: Float = 0.85f,
    val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(),
    val equaliser: EqualiserSettings = EqualiserSettings(),
    val autoEq: AutoEqProfile = AutoEqProfile.OFF,
    val pureBypass: Boolean = false,
    val vocalCut: Float = 0f,
    val crossfeed: CrossfeedMode = CrossfeedMode.OFF,
    val crossfadeGain: Float = 1f,
    val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val activeStreamUrl: String? = null,
    val statusDetail: String? = null,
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
    fun setAutoEqProfile(profile: AutoEqProfile)
    fun setPureBypass(bypass: Boolean)
    fun setVocalCut(vocalCut: Float)
    fun setCrossfeed(crossfeed: CrossfeedMode)
    fun setCrossfadeGain(gain: Float)
    fun release()
}

data class NativeMediaBinary(val kind: AudioBackendKind, val executablePath: String)

object DesktopAudioFilterBuilder {
    fun effectiveBands(equaliser: EqualiserSettings, autoEq: AutoEqProfile): List<Int> {
        val gMax = EqualiserSettings.MAX_GAIN_DB
        val base = if (equaliser.enabled) equaliser.bandsDb else List(EqualiserSettings.BAND_COUNT) { 0 }
        return base.mapIndexed { i, db -> (db + autoEq.bandsDb.getOrElse(i) { 0 }).coerceIn(-gMax, gMax) }
    }

    fun buildFilterGraph(
        equaliser: EqualiserSettings,
        tuning: PlaybackTuning,
        pureBypass: Boolean = false,
        vocalCut: Float = 0f,
        crossfeed: CrossfeedMode = CrossfeedMode.OFF,
        autoEq: AutoEqProfile = AutoEqProfile.OFF,
    ): String? {
        if (pureBypass) return null
        val combinedBands = effectiveBands(equaliser, autoEq)
        val hasEqSignal = (equaliser.enabled && !equaliser.isFlat) || autoEq != AutoEqProfile.OFF
        return buildList {
            if (hasEqSignal) {
                if (equaliser.preampDb != 0) add("volume=${equaliser.preampDb}dB")
                EqualiserSettings.BAND_CENTRES_HZ.forEachIndexed { i, hz ->
                    combinedBands[i].takeIf { it != 0 }?.let { g ->
                        add("equalizer=f=${if (hz % 1.0 == 0.0) hz.toInt() else fmt("%.2f", hz)}:t=o:w=1:g=$g")
                    }
                }
                if (equaliser.enabled && equaliser.spatialWidth > 0f) add(fmt("extrastereo=m=%.2f:c=1", 1.0 + equaliser.spatialWidth * 0.85))
                if (equaliser.enabled && equaliser.bassWarmth > 0f) add(fmt("bass=g=%.2f:f=85:w=0.6", equaliser.bassWarmth * 4.0))
                if (equaliser.enabled && (equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f)) add("alimiter=limit=0.95")
            }
            if (vocalCut > 0.02f) add(fmt("stereotools=mlev=%.2f:slev=1.0", 1.0 - vocalCut.coerceIn(0f, 1f) * 0.92))
            when (crossfeed) {
                CrossfeedMode.NATURAL -> add("bs2b=profile=default")
                CrossfeedMode.STUDIO -> add("bs2b=profile=cmoy")
                CrossfeedMode.OPEN_BACK -> add("bs2b=profile=jmeier")
                CrossfeedMode.OFF -> Unit
            }
            if (tuning.semitones != 0) {
                val r = tuning.pitch.toDouble()
                addAll(
                    listOf(
                        "asetrate=${(44_100.0 * r).toInt().coerceIn(8_000, 192_000)}",
                        "aresample=44100",
                        fmt("atempo=%.4f", (1.0 / r).coerceIn(0.5, 2.0)),
                    ),
                )
            }
            if (abs(tuning.speed - 1f) > 0.005f) add(fmt("atempo=%.3f", tuning.speed))
        }.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    fun estimateLufsAndHeadroom(
        equaliser: EqualiserSettings,
        autoEq: AutoEqProfile,
        pureBypass: Boolean,
        spectrum: FloatArray,
        isPlaying: Boolean,
    ): Pair<Float, Float> {
        val avgEnergy = if (spectrum.isEmpty()) 0.1f else spectrum.average().toFloat().coerceIn(0.02f, 1f)
        val combined = if (pureBypass) emptyList() else effectiveBands(equaliser, autoEq)
        val peakBoostDb = combined.maxOfOrNull { it.toFloat() }?.coerceAtLeast(0f) ?: 0f
        val preamp = if (pureBypass || !equaliser.enabled) 0f else equaliser.preampDb.toFloat()
        val lufsBase = if (isPlaying) -17.8f + avgEnergy * 4.4f else -24.5f
        val lufs = (lufsBase + (preamp * 0.35f)).coerceIn(-28.0f, -8.5f)
        val headroom = (9.6f - avgEnergy * 5.2f - (peakBoostDb + preamp).coerceAtLeast(0f) * 0.48f).coerceIn(0.6f, 16.0f)
        return lufs to headroom
    }

    fun buildCommand(
        binary: NativeMediaBinary,
        url: String,
        startPositionMs: Long,
        volume: Float,
        muted: Boolean,
        tuning: PlaybackTuning,
        equaliser: EqualiserSettings,
        pureBypass: Boolean = false,
        vocalCut: Float = 0f,
        crossfeed: CrossfeedMode = CrossfeedMode.OFF,
        autoEq: AutoEqProfile = AutoEqProfile.OFF,
    ): List<String> {
        if (binary.kind == AudioBackendKind.SIMULATION) return emptyList()
        val vol = if (muted) 0f else volume.coerceIn(0f, 1f)
        val t = if (pureBypass) PlaybackTuning() else tuning
        val sec = startPositionMs.coerceAtLeast(0L) / 1_000.0
        val spd = abs(t.speed - 1f) > 0.005f
        return buildList {
            when (binary.kind) {
                AudioBackendKind.FFPLAY -> {
                    addAll(listOf(binary.executablePath, "-nodisp", "-autoexit", "-loglevel", "error", "-volume", "${(vol * 100f).toInt()}"))
                    if (startPositionMs > 0L) addAll(listOf("-ss", fmt("%.3f", sec)))
                    buildFilterGraph(equaliser, t, pureBypass, vocalCut, crossfeed, autoEq)?.let { addAll(listOf("-af", it)) }
                }
                AudioBackendKind.MPV -> {
                    addAll(listOf(binary.executablePath, "--no-video", "--really-quiet", "--volume=${(vol * 100f).toInt()}"))
                    if (startPositionMs > 0L) add(fmt("--start=%.3f", sec))
                    if (spd) add(fmt("--speed=%.3f", t.speed))
                    buildFilterGraph(equaliser, PlaybackTuning(1f, t.semitones), pureBypass, vocalCut, crossfeed, autoEq)?.let { add("--af=lavfi=[$it]") }
                }
                AudioBackendKind.VLC -> {
                    addAll(listOf(binary.executablePath, "--intf", "dummy", "--no-video", "--play-and-exit", "--quiet", "--gain=${fmt("%.2f", vol)}"))
                    if (startPositionMs > 0L) add("--start-time=${fmt("%.2f", sec)}")
                    if (spd) add("--rate=${fmt("%.3f", t.speed)}")
                }
                AudioBackendKind.SIMULATION -> return@buildList
            }
            add(url)
        }
    }
}

object DesktopBinaryLocator {
    fun detect(
        osName: String = System.getProperty("os.name").orEmpty(),
        pathEnv: String = System.getenv("PATH").orEmpty(),
    ): NativeMediaBinary? {
        val win = osName.contains("win", true)
        val cands = if (win) {
            listOf(AudioBackendKind.MPV to "mpv.exe", AudioBackendKind.FFPLAY to "ffplay.exe", AudioBackendKind.VLC to "vlc.exe")
        } else {
            listOf(AudioBackendKind.MPV to "mpv", AudioBackendKind.FFPLAY to "ffplay", AudioBackendKind.VLC to "cvlc", AudioBackendKind.VLC to "vlc")
        }
        val extra = if (win) {
            listOf("C:\\Program Files\\ffmpeg\\bin", "C:\\Program Files\\mpv", "C:\\Program Files\\VideoLAN\\VLC")
        } else {
            listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/snap/bin")
        }
        val dirs = (pathEnv.split(File.pathSeparatorChar).filter(String::isNotBlank) + extra).distinct()
        return cands.firstNotNullOfOrNull { (k, exe) ->
            dirs.firstNotNullOfOrNull { d ->
                Paths.get(d, exe).takeIf { Files.isRegularFile(it) && Files.isExecutable(it) }?.let { NativeMediaBinary(k, it.toAbsolutePath().toString()) }
            }
        }
    }
}

internal object SpectrumSynthesizer {
    const val BAND_COUNT = 32
    fun frame(
        posMs: Long,
        playing: Boolean,
        vol: Float,
        muted: Boolean,
        seed: Int,
        eq: EqualiserSettings,
        bypass: Boolean = false,
        autoEq: AutoEqProfile = AutoEqProfile.OFF,
    ): FloatArray {
        val t = posMs / 1_000.0
        val ph = (abs(seed) % 97) * 0.19
        val amp = when {
            !playing -> 0.10f
            muted -> 0.16f
            else -> 0.35f + vol.coerceIn(0f, 1f) * 0.65f
        }
        val beat = if (playing) (0.5 + 0.5 * sin(2.0 * PI * (1.85 + (abs(seed) % 7) * 0.14) * t + ph)).pow(2.4) else 0.12
        val effBands = if (bypass) null else DesktopAudioFilterBuilder.effectiveBands(eq, autoEq)
        return FloatArray(BAND_COUNT) { i ->
            val n = i.toFloat() / (BAND_COUNT - 1)
            val eqB = if (effBands != null) {
                val bandIdx = (n * (EqualiserSettings.BAND_COUNT - 1)).toInt().coerceIn(0, EqualiserSettings.BAND_COUNT - 1)
                10.0.pow((effBands[bandIdx] + eq.preampDb * 0.4f) / 28.0).toFloat().coerceIn(0.42f, 1.75f)
            } else {
                1f
            }
            (if (playing) {
                ((0.5 + 0.5 * sin(t * (2.6 + i * 0.37) + ph + i * 0.52)) * 0.44 +
                    (0.5 + 0.5 * sin(t * (5.1 + i * 0.21) - ph * 0.7 + i * 0.85)) * 0.26 +
                    beat * 0.38 * (1.0 - n * 0.55)) * amp * eqB
            } else {
                (0.05 + 0.04 * sin(i * 0.45 + ph)) * eqB
            }).toFloat().coerceIn(0.03f, 1f)
        }
    }
}

abstract class BaseDesktopAudioBackend(
    override val kind: AudioBackendKind,
    protected val scope: CoroutineScope,
    private val tickIntervalMs: Long = 16L,
    protected val clock: () -> Long = System::currentTimeMillis,
    private val autoTick: Boolean = true,
    initialStatus: String? = null,
    private val activeStatus: String,
) : DesktopAudioBackend {
    protected enum class ConfigChange { VOLUME, MUTE, TUNING, EQUALISER, AUTOEQ, BYPASS, VOCAL_CUT, CROSSFEED, CROSSFADE }

    protected val _telemetry = MutableStateFlow(AudioPlaybackTelemetry(backendKind = kind, statusDetail = initialStatus))
    override val telemetry: StateFlow<AudioPlaybackTelemetry> = _telemetry.asStateFlow()

    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f })
    override val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()

    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val onTrackEnded: SharedFlow<Unit> = _onTrackEnded.asSharedFlow()

    private var tickerJob: Job? = null
    private var trackSeed = 0
    private var lastTickClockMs = 0L

    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) {
        this.trackSeed = trackSeed
        val dur = durationMs.coerceAtLeast(1_000L)
        val st = startPositionMs.coerceIn(0L, dur)
        _telemetry.update { it.copy(isPlaying = true, positionMs = st, durationMs = dur, activeStreamUrl = url, statusDetail = activeStatus) }
        onStartStream(url, st)
        updateSpectrum()
        startTicker()
    }

    override fun pause() {
        stopTicker()
        onPauseStream()
        _telemetry.update { it.copy(isPlaying = false) }
        updateSpectrum()
    }

    override fun resume() {
        _telemetry.value.activeStreamUrl?.let { u ->
            _telemetry.update { it.copy(isPlaying = true) }
            onResumeStream(u, _telemetry.value.positionMs)
            startTicker()
        }
    }

    override fun seekTo(positionMs: Long) {
        val c = _telemetry.value
        val p = positionMs.coerceIn(0L, c.durationMs.coerceAtLeast(0L))
        lastTickClockMs = clock()
        _telemetry.update { it.copy(positionMs = p) }
        onSeekStream(c, p)
        updateSpectrum()
    }

    override fun stop() {
        stopTicker()
        onStopStream()
        _telemetry.update { it.copy(isPlaying = false, positionMs = 0L, activeStreamUrl = null) }
        updateSpectrum()
    }

    override fun setVolume(volume: Float) = cfg(ConfigChange.VOLUME) { it.copy(volume = volume.coerceIn(0f, 1f)) }
    override fun setMuted(muted: Boolean) = cfg(ConfigChange.MUTE) { it.copy(muted = muted) }
    override fun setTuning(tuning: PlaybackTuning) = cfg(ConfigChange.TUNING, false) { it.copy(tuning = tuning) }
    override fun setEqualiser(equaliser: EqualiserSettings) = cfg(ConfigChange.EQUALISER) { it.copy(equaliser = equaliser) }
    override fun setAutoEqProfile(profile: AutoEqProfile) = cfg(ConfigChange.AUTOEQ) { it.copy(autoEq = profile) }
    override fun setPureBypass(bypass: Boolean) = cfg(ConfigChange.BYPASS) { it.copy(pureBypass = bypass) }
    override fun setVocalCut(vocalCut: Float) = cfg(ConfigChange.VOCAL_CUT) { it.copy(vocalCut = vocalCut.coerceIn(0f, 1f)) }
    override fun setCrossfeed(crossfeed: CrossfeedMode) = cfg(ConfigChange.CROSSFEED) { it.copy(crossfeed = crossfeed) }
    override fun setCrossfadeGain(gain: Float) = cfg(ConfigChange.CROSSFADE) { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
    override fun release() { stop(); onRelease() }

    private fun cfg(c: ConfigChange, refresh: Boolean = true, f: (AudioPlaybackTelemetry) -> AudioPlaybackTelemetry) {
        _telemetry.update(f)
        onConfigChanged(c)
        if (refresh) updateSpectrum()
    }

    protected fun advanceClockBy(deltaMs: Long): Boolean {
        val c = _telemetry.value
        if (deltaMs <= 0L || !c.isPlaying) return false
        val n = c.positionMs + (deltaMs * c.tuning.speed).toLong()
        val end = c.durationMs > 0L && n >= c.durationMs
        if (end) onStopStream()
        _telemetry.update { if (end) it.copy(isPlaying = false, positionMs = c.durationMs) else it.copy(positionMs = n) }
        updateSpectrum()
        if (end) _onTrackEnded.tryEmit(Unit)
        return end
    }

    protected fun applyObservedTiming(observedPosMs: Long?, observedDurationMs: Long?) {
        val current = _telemetry.value
        val nextDur = observedDurationMs?.takeIf { it > 0L } ?: current.durationMs
        val nextPos = observedPosMs?.coerceIn(0L, nextDur.coerceAtLeast(1_000L)) ?: current.positionMs
        _telemetry.update { it.copy(positionMs = nextPos, durationMs = nextDur) }
        updateSpectrum()
    }

    protected fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun startTicker() {
        if (!autoTick) return
        stopTicker()
        lastTickClockMs = clock()
        tickerJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(tickIntervalMs)
                val now = clock()
                val dt = (now - lastTickClockMs).coerceIn(1L, 500L)
                lastTickClockMs = now
                if (advanceClockBy(dt)) break
            }
        }
    }

    protected fun updateSpectrum() = with(_telemetry.value) {
        _spectrum.value = SpectrumSynthesizer.frame(positionMs, isPlaying, volume * crossfadeGain, muted, trackSeed, equaliser, pureBypass, autoEq)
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
    scope: CoroutineScope,
    tickIntervalMs: Long = 16L,
    clock: () -> Long = System::currentTimeMillis,
    autoTick: Boolean = true,
) : BaseDesktopAudioBackend(AudioBackendKind.SIMULATION, scope, tickIntervalMs, clock, autoTick, activeStatus = "Studio Clock (no native audio binary)") {
    fun advanceBy(deltaMs: Long) { advanceClockBy(deltaMs) }
}

abstract class NativeProcessAudioBackend(
    kind: AudioBackendKind,
    scope: CoroutineScope,
    clock: () -> Long,
    initialStatus: String,
    activeStatus: String,
) : BaseDesktopAudioBackend(kind, scope, clock = clock, initialStatus = initialStatus, activeStatus = activeStatus) {
    protected var process: Process? = null
    private val hook = Thread { teardownProcess() }

    init {
        runCatching { Runtime.getRuntime().addShutdownHook(hook) }
    }

    protected fun spawnSilentProcess(cmd: List<String>, err: String, fb: String): Boolean = try {
        process = ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        true
    } catch (e: Exception) {
        _telemetry.update { it.copy(statusDetail = "$err (${e.message ?: fb})") }
        false
    }

    protected open fun teardownProcess() {
        process.also { process = null }?.let { p ->
            if (p.isAlive) {
                p.destroy()
                if (p.isAlive) p.destroyForcibly()
            }
        }
    }

    override fun onRelease() {
        runCatching { Runtime.getRuntime().removeShutdownHook(hook) }
    }
}

class ProcessAudioBackend(
    private val binary: NativeMediaBinary,
    scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
) : NativeProcessAudioBackend(binary.kind, scope, clock, "${binary.kind.label} ready", "${binary.kind.label} active") {
    private var restartJob: Job? = null

    override fun onStartStream(url: String, startPositionMs: Long) = launchNative(url, startPositionMs)
    override fun onPauseStream() = teardownProcess()
    override fun onResumeStream(url: String, positionMs: Long) = launchNative(url, positionMs)
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) {
        if (previous.isPlaying && previous.activeStreamUrl != null) launchNative(previous.activeStreamUrl, clampedMs)
    }

    override fun onStopStream() {
        restartJob?.cancel()
        restartJob = null
        teardownProcess()
    }

    override fun onConfigChanged(change: ConfigChange) {
        if (change != ConfigChange.CROSSFADE && _telemetry.value.isPlaying && _telemetry.value.activeStreamUrl != null) {
            restartJob?.cancel()
            restartJob = scope.launch {
                delay(180L)
                _telemetry.value.takeIf { it.isPlaying && it.activeStreamUrl != null }?.let { launchNative(it.activeStreamUrl!!, it.positionMs) }
            }
        }
    }

    private fun launchNative(url: String, posMs: Long) {
        teardownProcess()
        val c = _telemetry.value
        DesktopAudioFilterBuilder.buildCommand(binary, url, posMs, c.volume * c.crossfadeGain, c.muted, c.tuning, c.equaliser, c.pureBypass, c.vocalCut, c.crossfeed, c.autoEq)
            .takeIf { it.isNotEmpty() }
            ?.let { spawnSilentProcess(it, "Fallback clock", "spawn failed") }
    }
}

object MpvIpcCommands {
    private fun quote(v: String) = buildString(v.length + 2) {
        append('"')
        v.forEach {
            append(
                when (it) {
                    '\\' -> "\\\\"
                    '"' -> "\\\""
                    '\n' -> "\\n"
                    '\r' -> "\\r"
                    else -> it
                },
            )
        }
        append('"')
    }

    private fun setProp(name: String, raw: Any) = """{"command":["set_property","$name",$raw]}"""
    fun loadFile(url: String) = """{"command":["loadfile",${quote(url)},"replace"]}"""
    fun setPause(paused: Boolean) = setProp("pause", paused)
    fun setVolume(volPct: Int) = setProp("volume", volPct.coerceIn(0, 100))
    fun setMute(muted: Boolean) = setProp("mute", muted)
    fun seekAbsolute(seconds: Double) = fmt("""{"command":["seek",%.3f,"absolute"]}""", seconds.coerceAtLeast(0.0))
    fun setSpeed(speed: Float) = setProp("speed", fmt("%.3f", speed.coerceIn(0.5f, 2f)))
    fun setAudioFilter(af: String?) = setProp("af", if (af.isNullOrBlank()) "\"\"" else quote("lavfi=[$af]"))
    fun getProperty(name: String, requestId: Int = 1) = """{"command":["get_property",${quote(name)}],"request_id":$requestId}"""
    fun stop() = """{"command":["stop"]}"""

    fun parsePropertyDouble(jsonLine: String, expectedRequestId: Int? = null): Double? {
        val obj = runCatching { JsonParser.`object`().from(jsonLine.trim()) }.getOrNull() ?: return null
        if (obj["error"] != "success") return null
        if (expectedRequestId != null) {
            val reqId = (obj["request_id"] as? Number)?.toInt() ?: return null
            if (reqId != expectedRequestId) return null
        }
        return (obj["data"] as? Number)?.toDouble()?.takeIf(Double::isFinite)
    }

    fun defaultIpcEndpoint(
        osName: String = System.getProperty("os.name").orEmpty(),
        tempDir: String = System.getProperty("java.io.tmpdir").orEmpty(),
        idSuffix: String = UUID.randomUUID().toString().take(8),
    ): String = if (osName.contains("win", ignoreCase = true)) {
        "\\\\.\\pipe\\sitara-mpv-$idSuffix"
    } else {
        Paths.get(tempDir, "sitara-mpv-$idSuffix.sock").toAbsolutePath().toString()
    }
}

class MpvIpcAudioBackend(
    private val binary: NativeMediaBinary,
    scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
    private val osName: String = System.getProperty("os.name").orEmpty(),
) : NativeProcessAudioBackend(AudioBackendKind.MPV, scope, clock, "MPV Live IPC ready", "MPV Live IPC active") {
    private val isWindows = osName.contains("win", ignoreCase = true)
    private val ipcEndpoint: String = MpvIpcCommands.defaultIpcEndpoint(osName)
    private val unixSocketPath: Path? = if (isWindows) null else Paths.get(ipcEndpoint)
    private var pollJob: Job? = null

    override fun onStartStream(url: String, startPositionMs: Long) {
        ensureDaemon()
        val c = _telemetry.value
        sendVol(c)
        send(MpvIpcCommands.setMute(c.muted))
        sendDsp(c)
        send(MpvIpcCommands.loadFile(url))
        send(MpvIpcCommands.setPause(false))
        if (startPositionMs > 0L) send(MpvIpcCommands.seekAbsolute(startPositionMs / 1_000.0))
        startIpcPoll()
    }

    override fun onPauseStream() {
        pollJob?.cancel()
        pollJob = null
        send(MpvIpcCommands.setPause(true))
    }

    override fun onResumeStream(url: String, positionMs: Long) {
        send(MpvIpcCommands.setPause(false))
        startIpcPoll()
    }

    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) {
        if (previous.activeStreamUrl != null) send(MpvIpcCommands.seekAbsolute(clampedMs / 1_000.0))
    }

    override fun onStopStream() {
        pollJob?.cancel()
        pollJob = null
        send(MpvIpcCommands.stop())
    }

    override fun onConfigChanged(change: ConfigChange) {
        val c = _telemetry.value
        when (change) {
            ConfigChange.VOLUME, ConfigChange.CROSSFADE -> sendVol(c)
            ConfigChange.MUTE -> send(MpvIpcCommands.setMute(c.muted))
            ConfigChange.EQUALISER, ConfigChange.AUTOEQ, ConfigChange.VOCAL_CUT, ConfigChange.CROSSFEED -> sendDsp(c, false)
            ConfigChange.TUNING, ConfigChange.BYPASS -> sendDsp(c)
        }
    }

    override fun release() {
        pollJob?.cancel()
        pollJob = null
        stopTicker()
        teardownProcess()
        super.onRelease()
    }

    override fun teardownProcess() {
        super.teardownProcess()
        unixSocketPath?.let { runCatching { Files.deleteIfExists(it) } }
    }

    private fun startIpcPoll() {
        pollJob?.cancel()
        pollJob = scope.launch {
            while (isActive && _telemetry.value.isPlaying) {
                delay(450L)
                if (!_telemetry.value.isPlaying) break
                val posSec = queryDoubleProperty("time-pos", 101)
                val durSec = queryDoubleProperty("duration", 102)
                if (posSec != null || durSec != null) {
                    applyObservedTiming(
                        observedPosMs = posSec?.let { (it * 1_000.0).toLong().coerceAtLeast(0L) },
                        observedDurationMs = durSec?.let { (it * 1_000.0).toLong().coerceAtLeast(1_000L) },
                    )
                }
            }
        }
    }

    private fun sendVol(c: AudioPlaybackTelemetry) = send(MpvIpcCommands.setVolume((c.volume * c.crossfadeGain * 100f).roundToInt()))

    private fun sendDsp(c: AudioPlaybackTelemetry, spd: Boolean = true) {
        if (spd) send(MpvIpcCommands.setSpeed(if (c.pureBypass) 1f else c.tuning.speed))
        send(
            MpvIpcCommands.setAudioFilter(
                DesktopAudioFilterBuilder.buildFilterGraph(c.equaliser, PlaybackTuning(1f, c.tuning.semitones), c.pureBypass, c.vocalCut, c.crossfeed, c.autoEq),
            ),
        )
    }

    private fun ensureDaemon() {
        val ready = if (isWindows) process?.isAlive == true else process?.isAlive == true && unixSocketPath != null && Files.exists(unixSocketPath)
        if (ready) return
        teardownProcess()
        if (spawnSilentProcess(listOf(binary.executablePath, "--idle=yes", "--no-video", "--audio-display=no", "--really-quiet", "--input-ipc-server=$ipcEndpoint"), "Studio Clock", "mpv ipc failed")) {
            val dl = System.currentTimeMillis() + 700L
            while (System.currentTimeMillis() < dl) {
                if (!isWindows && unixSocketPath != null && Files.exists(unixSocketPath)) break
                if (isWindows && runCatching { RandomAccessFile(ipcEndpoint, "rw").close(); true }.getOrDefault(false)) break
                Thread.sleep(15L)
            }
        }
    }

    private fun send(line: String) {
        if (!isWindows) {
            val p = unixSocketPath ?: return
            if (!Files.exists(p)) return
            runCatching {
                SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
                    ch.connect(UnixDomainSocketAddress.of(p))
                    ch.write(ByteBuffer.wrap("$line\n".toByteArray(StandardCharsets.UTF_8)))
                }
            }
        } else {
            runCatching {
                RandomAccessFile(ipcEndpoint, "rw").use { pipe ->
                    pipe.write("$line\n".toByteArray(StandardCharsets.UTF_8))
                }
            }
        }
    }

    private fun queryDoubleProperty(property: String, requestId: Int): Double? {
        val commandLine = "${MpvIpcCommands.getProperty(property, requestId)}\n"
        return if (!isWindows) {
            val p = unixSocketPath ?: return null
            if (!Files.exists(p)) return null
            runCatching {
                SocketChannel.open(StandardProtocolFamily.UNIX).use { ch ->
                    ch.connect(UnixDomainSocketAddress.of(p))
                    ch.write(ByteBuffer.wrap(commandLine.toByteArray(StandardCharsets.UTF_8)))
                    val buf = ByteBuffer.allocate(1024)
                    val read = ch.read(buf)
                    if (read <= 0) return null
                    val responseText = String(buf.array(), 0, read, StandardCharsets.UTF_8)
                    responseText.lineSequence().firstNotNullOfOrNull { line -> MpvIpcCommands.parsePropertyDouble(line, requestId) }
                }
            }.getOrNull()
        } else {
            runCatching {
                RandomAccessFile(ipcEndpoint, "rw").use { pipe ->
                    pipe.write(commandLine.toByteArray(StandardCharsets.UTF_8))
                    val line = pipe.readLine() ?: return null
                    MpvIpcCommands.parsePropertyDouble(line, requestId)
                }
            }.getOrNull()
        }
    }
}

object DesktopAutoMixMath {
    const val AUTOMIX_DEFAULT_WINDOW_MS = 6_000L
    fun equalPowerGains(progress: Float) = (progress.coerceIn(0f, 1f).toDouble() * (PI / 2.0)).let { cos(it).toFloat() to sin(it).toFloat() }
    fun effectiveWindowMs(automix: Boolean, crossfadeSeconds: Int) = when {
        crossfadeSeconds > 0 -> crossfadeSeconds * 1_000L
        automix -> AUTOMIX_DEFAULT_WINDOW_MS
        else -> 0L
    }
    fun estimateBpm(seed: Int) = 92 + (abs(seed) % 44)
    fun camelotForSeed(seed: Int) = "${1 + (abs(seed) % 12)}${if ((abs(seed) / 12) % 2 == 0) "A" else "B"}"
    fun harmonicDistance(a: String, b: String): Int {
        val na = a.dropLast(1).toIntOrNull() ?: return 6
        val nb = b.dropLast(1).toIntOrNull() ?: return 6
        return minOf(abs(na - nb), 12 - abs(na - nb)) * 2 + if (a.lastOrNull() == b.lastOrNull()) 0 else 1
    }
    fun planBlend(outSeed: Int, inSeed: Int, windowMs: Long) = estimateBpm(inSeed).let { to ->
        AutomixBlend(estimateBpm(outSeed), to, (windowMs / ((60_000.0 / to.coerceAtLeast(60)) * 4.0)).roundToInt().coerceIn(2, 16))
    }
}

object DesktopSignalPathBuilder {
    private val LOSSLESS = setOf("FLAC", "ALAC", "WAV", "PCM")
    private fun StreamFormat?.codecRate() = (this?.codec?.takeIf { it.isNotBlank() } ?: "Opus") to (this?.bitrateKbps?.takeIf { it > 0 } ?: 160)

    private fun badgesFor(
        s: SitaraSettings,
        t: PlaybackTuning,
        blending: Boolean,
        autoEq: AutoEqProfile,
    ): List<String> {
        if (s.pureBypass) return emptyList()
        return buildList {
            val eq = s.equaliser
            if (eq.enabled && !eq.isFlat) add(eq.preset?.let { "EQ ${it.label}" } ?: "10-Band EQ")
            if (autoEq != AutoEqProfile.OFF) add("AutoEQ ${autoEq.shortLabel}")
            if (eq.enabled && eq.spatialWidth > 0f) add("Spatial ${(eq.spatialWidth * 100f).roundToInt()}%")
            if (eq.enabled && eq.bassWarmth > 0f) add("Warmth ${(eq.bassWarmth * 100f).roundToInt()}%")
            if (s.vocalCut > 0.02f) add("Sing ${(s.vocalCut * 100f).roundToInt()}%")
            if (s.crossfeed != CrossfeedMode.OFF) add("Crossfeed ${s.crossfeed.label}")
            if (s.normalisation) add("Loudness ${s.targetLufs.roundToInt()} LUFS")
            when {
                blending -> add("AutoMix Blend")
                s.automix -> add("AutoMix")
                s.crossfadeSeconds > 0 -> add("Crossfade ${s.crossfadeSeconds}s")
            }
            if (!t.isDefault) {
                if (abs(t.speed - 1f) > 0.005f) add(fmt("Speed %.2gx", t.speed))
                if (t.semitones != 0) add(fmt("Pitch %+d st", t.semitones))
            }
        }
    }

    fun build(
        streamFormat: StreamFormat?,
        backendKind: AudioBackendKind,
        settings: SitaraSettings,
        tuning: PlaybackTuning,
        isBlending: Boolean = false,
        camelotKey: String? = null,
        osName: String = System.getProperty("os.name").orEmpty(),
        autoEq: AutoEqProfile = AutoEqProfile.OFF,
    ): AudioSignalPath {
        val (codec, kbps) = streamFormat.codecRate()
        val lossless = codec.uppercase(Locale.US) in LOSSLESS
        val eq = settings.equaliser
        val badges = badgesFor(settings, tuning, isBlending, autoEq)
        val enh = !settings.pureBypass && ((eq.enabled && (!eq.isFlat || eq.spatialWidth > 0f || eq.bassWarmth > 0f)) || autoEq != AutoEqProfile.OFF || settings.vocalCut > 0.02f || settings.crossfeed != CrossfeedMode.OFF || isBlending)
        val dspOn = !settings.pureBypass && badges.isNotEmpty()
        val os = osName.lowercase(Locale.US)
        val (sinkTitle, sinkDetail) = when {
            os.contains("mac") -> "CoreAudio Output" to "macOS Audio HAL · 48 kHz float"
            os.contains("win") -> "WASAPI Output" to "Windows Audio Engine · Shared 32-bit"
            else -> "PipeWire / ALSA Output" to "Linux Audio Graph · 48 kHz 32-bit float"
        }
        val decDetail = when (backendKind) {
            AudioBackendKind.MPV -> "mpv · FFmpeg libavcodec (JSON-IPC)"
            AudioBackendKind.FFPLAY -> "FFplay · FFmpeg libavcodec"
            AudioBackendKind.VLC -> "VLC · libvlc Audio Decoder"
            AudioBackendKind.SIMULATION -> "Sitara Studio Clock · 32-bit PCM"
        }
        val dspNode = when {
            settings.pureBypass -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Bypassed · Zero lavfi filters", SignalNodeStatus.BYPASSED, listOf("PURE BYPASS"))
            dspOn -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "lavfi 32-bit float · ${badges.size} stage${if (badges.size == 1) "" else "s"}", if (enh) SignalNodeStatus.ENHANCED else SignalNodeStatus.PROCESSED, badges)
            else -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Unity gain · Flat pass-through", SignalNodeStatus.PURE, listOf("UNITY"))
        }
        val verdict = when {
            !settings.pureBypass && dspOn -> BitExactVerdict.DSP_ACTIVE
            lossless -> BitExactVerdict.PURE_PASSTHROUGH
            else -> BitExactVerdict.LOSSY_TRANSPORT
        }
        val reason = when {
            settings.pureBypass && lossless -> "Pure Bypass engaged — lossless PCM untouched to $sinkTitle."
            settings.pureBypass -> "Pure Bypass engaged — zero Sitara DSP active ($codec $kbps kbps)."
            dspOn -> "Studio DSP shaping active (${badges.joinToString(" · ")}) with 32-bit float headroom."
            lossless -> "Unity gain — lossless audio routed cleanly to $sinkTitle."
            else -> "Unity gain — zero Sitara EQ applied ($codec $kbps kbps)."
        }
        return AudioSignalPath(
            listOf(
                SignalNode(SignalNodeKind.SOURCE, "$codec · $kbps kbps", if (lossless) "Lossless master" else "Network stream", if (lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf(codec.uppercase(Locale.US), "${kbps}k")),
                SignalNode(SignalNodeKind.DECODER, backendKind.label, decDetail, SignalNodeStatus.PURE, listOf("libavcodec")),
                SignalNode(SignalNodeKind.FORMAT, "48 kHz · 32-bit float", "2.0 Stereo · IEEE float bus", SignalNodeStatus.PURE, listOf("IEEE-754", "Unity Bus")),
                dspNode,
                SignalNode(SignalNodeKind.OUTPUT, sinkTitle, sinkDetail, if (settings.pureBypass || !dspOn) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf("OS SINK")),
            ),
            verdict,
            reason,
            settings.pureBypass,
            if (settings.pureBypass || !eq.enabled) 0f else eq.preampDb.toFloat(),
            48_000,
            2,
            "32-bit float",
            camelotKey,
            SitaraNativeCore.backendLabel,
        )
    }

    fun dockBadgeText(streamFormat: StreamFormat?, signalPath: AudioSignalPath) =
        streamFormat.codecRate().let { (c, k) -> "${c.uppercase(Locale.US)} ${k}k · ${signalPath.compactBadge}" }
}

object DesktopAudioBridge {
    fun create(scope: CoroutineScope): DesktopAudioBackend {
        val os = System.getProperty("os.name").orEmpty()
        val b = DesktopBinaryLocator.detect(osName = os)
        return when {
            b == null -> ClockSimulationBackend(scope)
            b.kind == AudioBackendKind.MPV -> MpvIpcAudioBackend(b, scope, osName = os)
            else -> ProcessAudioBackend(b, scope)
        }
    }
}
