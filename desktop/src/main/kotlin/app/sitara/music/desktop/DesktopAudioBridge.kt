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
enum class AudioBackendKind(val label: String) { FFPLAY("FFplay Native"), MPV("MPV Native"), VLC("VLC Native"), SIMULATION("Studio Clock") }

data class AudioPlaybackTelemetry(
    val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Float = 0.85f, val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(), val equaliser: EqualiserSettings = EqualiserSettings(), val pureBypass: Boolean = false,
    val vocalCut: Float = 0f, val crossfeed: CrossfeedMode = CrossfeedMode.OFF, val crossfadeGain: Float = 1f,
    val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION, val activeStreamUrl: String? = null, val statusDetail: String? = null,
)

interface DesktopAudioBackend {
    val kind: AudioBackendKind; val telemetry: StateFlow<AudioPlaybackTelemetry>; val spectrum: StateFlow<FloatArray>; val onTrackEnded: SharedFlow<Unit>
    fun play(url: String, durationMs: Long, startPositionMs: Long = 0L, trackSeed: Int = 0); fun pause(); fun resume(); fun seekTo(positionMs: Long); fun stop()
    fun setVolume(volume: Float); fun setMuted(muted: Boolean); fun setTuning(tuning: PlaybackTuning); fun setEqualiser(equaliser: EqualiserSettings)
    fun setPureBypass(bypass: Boolean); fun setVocalCut(vocalCut: Float); fun setCrossfeed(crossfeed: CrossfeedMode); fun setCrossfadeGain(gain: Float); fun release()
}

data class NativeMediaBinary(val kind: AudioBackendKind, val executablePath: String)

object DesktopAudioFilterBuilder {
    fun buildFilterGraph(equaliser: EqualiserSettings, tuning: PlaybackTuning, pureBypass: Boolean = false, vocalCut: Float = 0f, crossfeed: CrossfeedMode = CrossfeedMode.OFF): String? {
        if (pureBypass) return null
        return buildList {
            if (equaliser.enabled && !equaliser.isFlat) {
                if (equaliser.preampDb != 0) add("volume=${equaliser.preampDb}dB")
                EqualiserSettings.BAND_CENTRES_HZ.forEachIndexed { i, hz -> equaliser.bandsDb[i].takeIf { it != 0 }?.let { g -> add("equalizer=f=${if (hz % 1.0 == 0.0) hz.toInt() else fmt("%.2f", hz)}:t=o:w=1:g=$g") } }
                if (equaliser.spatialWidth > 0f) add(fmt("extrastereo=m=%.2f:c=1", 1.0 + equaliser.spatialWidth * 0.85))
                if (equaliser.bassWarmth > 0f) add(fmt("bass=g=%.2f:f=85:w=0.6", equaliser.bassWarmth * 4.0))
                if (equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f) add("alimiter=limit=0.95")
            }
            if (vocalCut > 0.02f) add(fmt("stereotools=mlev=%.2f:slev=1.0", 1.0 - vocalCut.coerceIn(0f, 1f) * 0.92))
            when (crossfeed) { CrossfeedMode.NATURAL -> add("bs2b=profile=default"); CrossfeedMode.STUDIO -> add("bs2b=profile=cmoy"); CrossfeedMode.OPEN_BACK -> add("bs2b=profile=jmeier"); CrossfeedMode.OFF -> Unit }
            if (tuning.semitones != 0) { val r = tuning.pitch.toDouble(); addAll(listOf("asetrate=${(44_100.0 * r).toInt().coerceIn(8_000, 192_000)}", "aresample=44100", fmt("atempo=%.4f", (1.0 / r).coerceIn(0.5, 2.0)))) }
            if (abs(tuning.speed - 1f) > 0.005f) add(fmt("atempo=%.3f", tuning.speed))
        }.takeIf { it.isNotEmpty() }?.joinToString(",")
    }

    fun buildCommand(binary: NativeMediaBinary, url: String, startPositionMs: Long, volume: Float, muted: Boolean, tuning: PlaybackTuning, equaliser: EqualiserSettings, pureBypass: Boolean = false, vocalCut: Float = 0f, crossfeed: CrossfeedMode = CrossfeedMode.OFF): List<String> {
        if (binary.kind == AudioBackendKind.SIMULATION) return emptyList()
        val vol = if (muted) 0f else volume.coerceIn(0f, 1f); val t = if (pureBypass) PlaybackTuning() else tuning; val sec = startPositionMs.coerceAtLeast(0L) / 1_000.0; val spd = abs(t.speed - 1f) > 0.005f
        return buildList {
            when (binary.kind) {
                AudioBackendKind.FFPLAY -> { addAll(listOf(binary.executablePath, "-nodisp", "-autoexit", "-loglevel", "error", "-volume", "${(vol * 100f).toInt()}")); if (startPositionMs > 0L) addAll(listOf("-ss", fmt("%.3f", sec))); buildFilterGraph(equaliser, t, pureBypass, vocalCut, crossfeed)?.let { addAll(listOf("-af", it)) } }
                AudioBackendKind.MPV -> { addAll(listOf(binary.executablePath, "--no-video", "--really-quiet", "--volume=${(vol * 100f).toInt()}")); if (startPositionMs > 0L) add(fmt("--start=%.3f", sec)); if (spd) add(fmt("--speed=%.3f", t.speed)); buildFilterGraph(equaliser, PlaybackTuning(1f, t.semitones), pureBypass, vocalCut, crossfeed)?.let { add("--af=lavfi=[$it]") } }
                AudioBackendKind.VLC -> { addAll(listOf(binary.executablePath, "--intf", "dummy", "--no-video", "--play-and-exit", "--quiet", "--gain=${fmt("%.2f", vol)}")); if (startPositionMs > 0L) add("--start-time=${fmt("%.2f", sec)}"); if (spd) add("--rate=${fmt("%.3f", t.speed)}") }
                AudioBackendKind.SIMULATION -> return@buildList
            }
            add(url)
        }
    }
}

object DesktopBinaryLocator {
    fun detect(osName: String = System.getProperty("os.name").orEmpty(), pathEnv: String = System.getenv("PATH").orEmpty()): NativeMediaBinary? {
        val win = osName.contains("win", true); val cands = if (win) listOf(AudioBackendKind.MPV to "mpv.exe", AudioBackendKind.FFPLAY to "ffplay.exe", AudioBackendKind.VLC to "vlc.exe") else listOf(AudioBackendKind.MPV to "mpv", AudioBackendKind.FFPLAY to "ffplay", AudioBackendKind.VLC to "cvlc", AudioBackendKind.VLC to "vlc")
        val extra = if (win) listOf("C:\\Program Files\\ffmpeg\\bin", "C:\\Program Files\\mpv", "C:\\Program Files\\VideoLAN\\VLC") else listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/snap/bin")
        val dirs = (pathEnv.split(File.pathSeparatorChar).filter(String::isNotBlank) + extra).distinct()
        return cands.firstNotNullOfOrNull { (k, exe) -> dirs.firstNotNullOfOrNull { d -> Paths.get(d, exe).takeIf { Files.isRegularFile(it) && Files.isExecutable(it) }?.let { NativeMediaBinary(k, it.toAbsolutePath().toString()) } } }
    }
}

internal object SpectrumSynthesizer {
    const val BAND_COUNT = 32
    fun frame(posMs: Long, playing: Boolean, vol: Float, muted: Boolean, seed: Int, eq: EqualiserSettings, bypass: Boolean = false): FloatArray {
        val t = posMs / 1_000.0; val ph = (abs(seed) % 97) * 0.19; val amp = when { !playing -> 0.10f; muted -> 0.16f; else -> 0.35f + vol.coerceIn(0f, 1f) * 0.65f }
        val beat = if (playing) (0.5 + 0.5 * sin(2.0 * PI * (1.85 + (abs(seed) % 7) * 0.14) * t + ph)).pow(2.4) else 0.12
        return FloatArray(BAND_COUNT) { i ->
            val n = i.toFloat() / (BAND_COUNT - 1); val eqB = if (eq.enabled && !bypass) 10.0.pow((eq.bandsDb[(n * (EqualiserSettings.BAND_COUNT - 1)).toInt().coerceIn(0, EqualiserSettings.BAND_COUNT - 1)] + eq.preampDb * 0.4f) / 28.0).toFloat().coerceIn(0.42f, 1.75f) else 1f
            (if (playing) ((0.5 + 0.5 * sin(t * (2.6 + i * 0.37) + ph + i * 0.52)) * 0.44 + (0.5 + 0.5 * sin(t * (5.1 + i * 0.21) - ph * 0.7 + i * 0.85)) * 0.26 + beat * 0.38 * (1.0 - n * 0.55)) * amp * eqB else (0.05 + 0.04 * sin(i * 0.45 + ph)) * eqB).toFloat().coerceIn(0.03f, 1f)
        }
    }
}

abstract class BaseDesktopAudioBackend(override val kind: AudioBackendKind, protected val scope: CoroutineScope, private val tickIntervalMs: Long = 16L, protected val clock: () -> Long = System::currentTimeMillis, private val autoTick: Boolean = true, initialStatus: String? = null, private val activeStatus: String) : DesktopAudioBackend {
    protected enum class ConfigChange { VOLUME, MUTE, TUNING, EQUALISER, BYPASS, VOCAL_CUT, CROSSFEED, CROSSFADE }
    protected val _telemetry = MutableStateFlow(AudioPlaybackTelemetry(backendKind = kind, statusDetail = initialStatus)); override val telemetry: StateFlow<AudioPlaybackTelemetry> = _telemetry.asStateFlow()
    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f }); override val spectrum: StateFlow<FloatArray> = _spectrum.asStateFlow()
    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4); override val onTrackEnded: SharedFlow<Unit> = _onTrackEnded.asSharedFlow()
    private var tickerJob: Job? = null; private var trackSeed = 0; private var lastTickClockMs = 0L

    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) { this.trackSeed = trackSeed; val dur = durationMs.coerceAtLeast(1_000L); val st = startPositionMs.coerceIn(0L, dur); _telemetry.update { it.copy(isPlaying = true, positionMs = st, durationMs = dur, activeStreamUrl = url, statusDetail = activeStatus) }; onStartStream(url, st); updateSpectrum(); startTicker() }
    override fun pause() { stopTicker(); onPauseStream(); _telemetry.update { it.copy(isPlaying = false) }; updateSpectrum() }
    override fun resume() { _telemetry.value.activeStreamUrl?.let { u -> _telemetry.update { it.copy(isPlaying = true) }; onResumeStream(u, _telemetry.value.positionMs); startTicker() } }
    override fun seekTo(positionMs: Long) { val c = _telemetry.value; val p = positionMs.coerceIn(0L, c.durationMs.coerceAtLeast(0L)); lastTickClockMs = clock(); _telemetry.update { it.copy(positionMs = p) }; onSeekStream(c, p); updateSpectrum() }
    override fun stop() { stopTicker(); onStopStream(); _telemetry.update { it.copy(isPlaying = false, positionMs = 0L, activeStreamUrl = null) }; updateSpectrum() }
    override fun setVolume(volume: Float) = cfg(ConfigChange.VOLUME) { it.copy(volume = volume.coerceIn(0f, 1f)) }
    override fun setMuted(muted: Boolean) = cfg(ConfigChange.MUTE) { it.copy(muted = muted) }
    override fun setTuning(tuning: PlaybackTuning) = cfg(ConfigChange.TUNING, false) { it.copy(tuning = tuning) }
    override fun setEqualiser(equaliser: EqualiserSettings) = cfg(ConfigChange.EQUALISER) { it.copy(equaliser = equaliser) }
    override fun setPureBypass(bypass: Boolean) = cfg(ConfigChange.BYPASS) { it.copy(pureBypass = bypass) }
    override fun setVocalCut(vocalCut: Float) = cfg(ConfigChange.VOCAL_CUT) { it.copy(vocalCut = vocalCut.coerceIn(0f, 1f)) }
    override fun setCrossfeed(crossfeed: CrossfeedMode) = cfg(ConfigChange.CROSSFEED) { it.copy(crossfeed = crossfeed) }
    override fun setCrossfadeGain(gain: Float) = cfg(ConfigChange.CROSSFADE) { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
    override fun release() { stop(); onRelease() }
    private fun cfg(c: ConfigChange, refresh: Boolean = true, f: (AudioPlaybackTelemetry) -> AudioPlaybackTelemetry) { _telemetry.update(f); onConfigChanged(c); if (refresh) updateSpectrum() }
    protected fun advanceClockBy(deltaMs: Long): Boolean { val c = _telemetry.value; if (deltaMs <= 0L || !c.isPlaying) return false; val n = c.positionMs + (deltaMs * c.tuning.speed).toLong(); val end = c.durationMs > 0L && n >= c.durationMs; if (end) onStopStream(); _telemetry.update { if (end) it.copy(isPlaying = false, positionMs = c.durationMs) else it.copy(positionMs = n) }; updateSpectrum(); if (end) _onTrackEnded.tryEmit(Unit); return end }
    protected fun stopTicker() { tickerJob?.cancel(); tickerJob = null }
    private fun startTicker() { if (!autoTick) return; stopTicker(); lastTickClockMs = clock(); tickerJob = scope.launch { while (isActive && _telemetry.value.isPlaying) { delay(tickIntervalMs); val now = clock(); val dt = (now - lastTickClockMs).coerceIn(1L, 500L); lastTickClockMs = now; if (advanceClockBy(dt)) break } } }
    protected fun updateSpectrum() = with(_telemetry.value) { _spectrum.value = SpectrumSynthesizer.frame(positionMs, isPlaying, volume * crossfadeGain, muted, trackSeed, equaliser, pureBypass) }
    protected open fun onStartStream(url: String, startPositionMs: Long) {}; protected open fun onPauseStream() {}; protected open fun onResumeStream(url: String, positionMs: Long) {}
    protected open fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) {}; protected open fun onStopStream() {}; protected open fun onConfigChanged(change: ConfigChange) {}; protected open fun onRelease() {}
}

class ClockSimulationBackend(scope: CoroutineScope, tickIntervalMs: Long = 16L, clock: () -> Long = System::currentTimeMillis, autoTick: Boolean = true) : BaseDesktopAudioBackend(AudioBackendKind.SIMULATION, scope, tickIntervalMs, clock, autoTick, activeStatus = "Studio Clock (no native audio binary)") { fun advanceBy(deltaMs: Long) { advanceClockBy(deltaMs) } }

abstract class NativeProcessAudioBackend(kind: AudioBackendKind, scope: CoroutineScope, clock: () -> Long, initialStatus: String, activeStatus: String) : BaseDesktopAudioBackend(kind, scope, clock = clock, initialStatus = initialStatus, activeStatus = activeStatus) {
    protected var process: Process? = null; private val hook = Thread { teardownProcess() }
    init { runCatching { Runtime.getRuntime().addShutdownHook(hook) } }
    protected fun spawnSilentProcess(cmd: List<String>, err: String, fb: String) = try { process = ProcessBuilder(cmd).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start(); true } catch (e: Exception) { _telemetry.update { it.copy(statusDetail = "$err (${e.message ?: fb})") }; false }
    protected open fun teardownProcess() { process.also { process = null }?.let { p -> if (p.isAlive) { p.destroy(); if (p.isAlive) p.destroyForcibly() } } }
    override fun onRelease() { runCatching { Runtime.getRuntime().removeShutdownHook(hook) } }
}

class ProcessAudioBackend(private val binary: NativeMediaBinary, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis) : NativeProcessAudioBackend(binary.kind, scope, clock, "${binary.kind.label} ready", "${binary.kind.label} active") {
    private var restartJob: Job? = null
    override fun onStartStream(url: String, startPositionMs: Long) = launchNative(url, startPositionMs)
    override fun onPauseStream() = teardownProcess()
    override fun onResumeStream(url: String, positionMs: Long) = launchNative(url, positionMs)
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.isPlaying && previous.activeStreamUrl != null) launchNative(previous.activeStreamUrl, clampedMs) }
    override fun onStopStream() { restartJob?.cancel(); restartJob = null; teardownProcess() }
    override fun onConfigChanged(change: ConfigChange) { if (change != ConfigChange.CROSSFADE && _telemetry.value.isPlaying && _telemetry.value.activeStreamUrl != null) { restartJob?.cancel(); restartJob = scope.launch { delay(180L); _telemetry.value.takeIf { it.isPlaying && it.activeStreamUrl != null }?.let { launchNative(it.activeStreamUrl!!, it.positionMs) } } } }
    private fun launchNative(url: String, posMs: Long) { teardownProcess(); val c = _telemetry.value; DesktopAudioFilterBuilder.buildCommand(binary, url, posMs, c.volume * c.crossfadeGain, c.muted, c.tuning, c.equaliser, c.pureBypass, c.vocalCut, c.crossfeed).takeIf { it.isNotEmpty() }?.let { spawnSilentProcess(it, "Fallback clock", "spawn failed") } }
}

object MpvIpcCommands {
    private fun quote(v: String) = buildString(v.length + 2) { append('"'); v.forEach { append(when (it) { '\\' -> "\\\\"; '"' -> "\\\""; '\n' -> "\\n"; '\r' -> "\\r"; else -> it }) }; append('"') }
    private fun setProp(name: String, raw: Any) = """{"command":["set_property","$name",$raw]}"""
    fun loadFile(url: String) = """{"command":["loadfile",${quote(url)},"replace"]}"""
    fun setPause(paused: Boolean) = setProp("pause", paused); fun setVolume(volPct: Int) = setProp("volume", volPct.coerceIn(0, 100)); fun setMute(muted: Boolean) = setProp("mute", muted)
    fun seekAbsolute(seconds: Double) = fmt("""{"command":["seek",%.3f,"absolute"]}""", seconds.coerceAtLeast(0.0))
    fun setSpeed(speed: Float) = setProp("speed", fmt("%.3f", speed.coerceIn(0.5f, 2f)))
    fun setAudioFilter(af: String?) = setProp("af", if (af.isNullOrBlank()) "\"\"" else quote("lavfi=[$af]"))
    fun stop() = """{"command":["stop"]}"""
}

class MpvIpcAudioBackend(private val binary: NativeMediaBinary, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis) : NativeProcessAudioBackend(AudioBackendKind.MPV, scope, clock, "MPV Live IPC ready", "MPV Live IPC active") {
    private val sock: Path = Paths.get(System.getProperty("java.io.tmpdir"), "sitara-mpv-${UUID.randomUUID().toString().take(8)}.sock")
    override fun onStartStream(url: String, startPositionMs: Long) { ensureDaemon(); val c = _telemetry.value; sendVol(c); send(MpvIpcCommands.setMute(c.muted)); sendDsp(c); send(MpvIpcCommands.loadFile(url)); send(MpvIpcCommands.setPause(false)); if (startPositionMs > 0L) send(MpvIpcCommands.seekAbsolute(startPositionMs / 1_000.0)) }
    override fun onPauseStream() = send(MpvIpcCommands.setPause(true)); override fun onResumeStream(url: String, positionMs: Long) = send(MpvIpcCommands.setPause(false))
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.activeStreamUrl != null) send(MpvIpcCommands.seekAbsolute(clampedMs / 1_000.0)) }
    override fun onStopStream() = send(MpvIpcCommands.stop())
    override fun onConfigChanged(change: ConfigChange) { val c = _telemetry.value; when (change) { ConfigChange.VOLUME, ConfigChange.CROSSFADE -> sendVol(c); ConfigChange.MUTE -> send(MpvIpcCommands.setMute(c.muted)); ConfigChange.EQUALISER, ConfigChange.VOCAL_CUT, ConfigChange.CROSSFEED -> sendDsp(c, false); ConfigChange.TUNING, ConfigChange.BYPASS -> sendDsp(c) } }
    override fun release() { stopTicker(); teardownProcess(); super.onRelease() }; override fun teardownProcess() { super.teardownProcess(); runCatching { Files.deleteIfExists(sock) } }
    private fun sendVol(c: AudioPlaybackTelemetry) = send(MpvIpcCommands.setVolume((c.volume * c.crossfadeGain * 100f).roundToInt()))
    private fun sendDsp(c: AudioPlaybackTelemetry, spd: Boolean = true) { if (spd) send(MpvIpcCommands.setSpeed(if (c.pureBypass) 1f else c.tuning.speed)); send(MpvIpcCommands.setAudioFilter(DesktopAudioFilterBuilder.buildFilterGraph(c.equaliser, PlaybackTuning(1f, c.tuning.semitones), c.pureBypass, c.vocalCut, c.crossfeed))) }
    private fun ensureDaemon() { if (process?.isAlive == true && Files.exists(sock)) return; teardownProcess(); if (spawnSilentProcess(listOf(binary.executablePath, "--idle=yes", "--no-video", "--audio-display=no", "--really-quiet", "--input-ipc-server=${sock.toAbsolutePath()}"), "Studio Clock", "mpv ipc failed")) { val dl = System.currentTimeMillis() + 600L; while (!Files.exists(sock) && System.currentTimeMillis() < dl) Thread.sleep(15L) } }
    private fun send(line: String) { if (Files.exists(sock)) runCatching { SocketChannel.open(StandardProtocolFamily.UNIX).use { ch -> ch.connect(UnixDomainSocketAddress.of(sock)); ch.write(ByteBuffer.wrap("$line\n".toByteArray(StandardCharsets.UTF_8))) } } }
}

object DesktopAutoMixMath {
    const val AUTOMIX_DEFAULT_WINDOW_MS = 6_000L
    fun equalPowerGains(progress: Float) = (progress.coerceIn(0f, 1f).toDouble() * (PI / 2.0)).let { cos(it).toFloat() to sin(it).toFloat() }
    fun effectiveWindowMs(automix: Boolean, crossfadeSeconds: Int) = when { crossfadeSeconds > 0 -> crossfadeSeconds * 1_000L; automix -> AUTOMIX_DEFAULT_WINDOW_MS; else -> 0L }
    fun estimateBpm(seed: Int) = 92 + (abs(seed) % 44); fun camelotForSeed(seed: Int) = "${1 + (abs(seed) % 12)}${if ((abs(seed) / 12) % 2 == 0) "A" else "B"}"
    fun harmonicDistance(a: String, b: String): Int { val na = a.dropLast(1).toIntOrNull() ?: return 6; val nb = b.dropLast(1).toIntOrNull() ?: return 6; return minOf(abs(na - nb), 12 - abs(na - nb)) * 2 + if (a.lastOrNull() == b.lastOrNull()) 0 else 1 }
    fun planBlend(outSeed: Int, inSeed: Int, windowMs: Long) = estimateBpm(inSeed).let { to -> AutomixBlend(estimateBpm(outSeed), to, (windowMs / ((60_000.0 / to.coerceAtLeast(60)) * 4.0)).roundToInt().coerceIn(2, 16)) }
}

object DesktopSignalPathBuilder {
    private val LOSSLESS = setOf("FLAC", "ALAC", "WAV", "PCM")
    private fun StreamFormat?.codecRate() = (this?.codec?.takeIf { it.isNotBlank() } ?: "Opus") to (this?.bitrateKbps?.takeIf { it > 0 } ?: 160)

    private fun badgesFor(s: SitaraSettings, t: PlaybackTuning, blending: Boolean): List<String> {
        if (s.pureBypass) return emptyList()
        return buildList {
            val eq = s.equaliser; if (eq.enabled && !eq.isFlat) add(eq.preset?.let { "EQ ${it.label}" } ?: "10-Band EQ")
            if (eq.enabled && eq.spatialWidth > 0f) add("Spatial ${(eq.spatialWidth * 100f).roundToInt()}%"); if (eq.enabled && eq.bassWarmth > 0f) add("Warmth ${(eq.bassWarmth * 100f).roundToInt()}%")
            if (s.vocalCut > 0.02f) add("Sing ${(s.vocalCut * 100f).roundToInt()}%"); if (s.crossfeed != CrossfeedMode.OFF) add("Crossfeed ${s.crossfeed.label}")
            if (s.normalisation) add("Loudness ${s.targetLufs.roundToInt()} LUFS")
            when { blending -> add("AutoMix Blend"); s.automix -> add("AutoMix"); s.crossfadeSeconds > 0 -> add("Crossfade ${s.crossfadeSeconds}s") }
            if (!t.isDefault) { if (abs(t.speed - 1f) > 0.005f) add(fmt("Speed %.2gx", t.speed)); if (t.semitones != 0) add(fmt("Pitch %+d st", t.semitones)) }
        }
    }

    fun build(streamFormat: StreamFormat?, backendKind: AudioBackendKind, settings: SitaraSettings, tuning: PlaybackTuning, isBlending: Boolean = false, camelotKey: String? = null, osName: String = System.getProperty("os.name").orEmpty()): AudioSignalPath {
        val (codec, kbps) = streamFormat.codecRate(); val lossless = codec.uppercase(Locale.US) in LOSSLESS; val eq = settings.equaliser; val badges = badgesFor(settings, tuning, isBlending)
        val enh = !settings.pureBypass && ((eq.enabled && (!eq.isFlat || eq.spatialWidth > 0f || eq.bassWarmth > 0f)) || settings.vocalCut > 0.02f || settings.crossfeed != CrossfeedMode.OFF || isBlending)
        val dspOn = !settings.pureBypass && badges.isNotEmpty(); val os = osName.lowercase(Locale.US)
        val (sinkTitle, sinkDetail) = when { os.contains("mac") -> "CoreAudio Output" to "macOS Audio HAL · 48 kHz float"; os.contains("win") -> "WASAPI Output" to "Windows Audio Engine · Shared 32-bit"; else -> "PipeWire / ALSA Output" to "Linux Audio Graph · 48 kHz 32-bit float" }
        val decDetail = when (backendKind) { AudioBackendKind.MPV -> "mpv · FFmpeg libavcodec (JSON-IPC)"; AudioBackendKind.FFPLAY -> "FFplay · FFmpeg libavcodec"; AudioBackendKind.VLC -> "VLC · libvlc Audio Decoder"; AudioBackendKind.SIMULATION -> "Sitara Studio Clock · 32-bit PCM" }
        val dspNode = when { settings.pureBypass -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Bypassed · Zero lavfi filters", SignalNodeStatus.BYPASSED, listOf("PURE BYPASS")); dspOn -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "lavfi 32-bit float · ${badges.size} stage${if (badges.size == 1) "" else "s"}", if (enh) SignalNodeStatus.ENHANCED else SignalNodeStatus.PROCESSED, badges); else -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Unity gain · Flat pass-through", SignalNodeStatus.PURE, listOf("UNITY")) }
        val verdict = when { !settings.pureBypass && dspOn -> BitExactVerdict.DSP_ACTIVE; lossless -> BitExactVerdict.PURE_PASSTHROUGH; else -> BitExactVerdict.LOSSY_TRANSPORT }
        val reason = when { settings.pureBypass && lossless -> "Pure Bypass engaged — lossless PCM untouched to $sinkTitle."; settings.pureBypass -> "Pure Bypass engaged — zero Sitara DSP active ($codec $kbps kbps)."; dspOn -> "Studio DSP shaping active (${badges.joinToString(" · ")}) with 32-bit float headroom."; lossless -> "Unity gain — lossless audio routed cleanly to $sinkTitle."; else -> "Unity gain — zero Sitara EQ applied ($codec $kbps kbps)." }
        return AudioSignalPath(listOf(SignalNode(SignalNodeKind.SOURCE, "$codec · $kbps kbps", if (lossless) "Lossless master" else "Network stream", if (lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf(codec.uppercase(Locale.US), "${kbps}k")), SignalNode(SignalNodeKind.DECODER, backendKind.label, decDetail, SignalNodeStatus.PURE, listOf("libavcodec")), SignalNode(SignalNodeKind.FORMAT, "48 kHz · 32-bit float", "2.0 Stereo · IEEE float bus", SignalNodeStatus.PURE, listOf("48 kHz", "32-bit")), dspNode, SignalNode(SignalNodeKind.OUTPUT, sinkTitle, sinkDetail, if (settings.pureBypass || !dspOn) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf("OS SINK"))), verdict, reason, settings.pureBypass, if (settings.pureBypass || !eq.enabled) 0f else eq.preampDb.toFloat(), 48_000, 2, "32-bit float", camelotKey, SitaraNativeCore.backendLabel)
    }
    fun dockBadgeText(streamFormat: StreamFormat?, signalPath: AudioSignalPath) = streamFormat.codecRate().let { (c, k) -> "${c.uppercase(Locale.US)} ${k}k · ${signalPath.compactBadge}" }
}

object DesktopAudioBridge { fun create(scope: CoroutineScope): DesktopAudioBackend = System.getProperty("os.name").orEmpty().let { os -> val b = DesktopBinaryLocator.detect(osName = os); when { b == null -> ClockSimulationBackend(scope); b.kind == AudioBackendKind.MPV && !os.contains("win", true) -> MpvIpcAudioBackend(b, scope); else -> ProcessAudioBackend(b, scope) } } }
