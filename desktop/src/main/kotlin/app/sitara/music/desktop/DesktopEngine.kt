package app.sitara.music.desktop

import app.sitara.music.core.common.FuzzySearch
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LoopRange
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.SurfaceTone
import app.sitara.music.core.model.TimedListen
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.computeSonicDna
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.FallbackStreamResolver
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.SearchSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.fake.FakeMusicSource
import app.sitara.music.source.fake.SampleCatalog
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCache
import app.sitara.music.source.lyrics.LyricsChoices
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsSources
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.kugouLyrics
import app.sitara.music.source.lyrics.lrclibLyrics
import app.sitara.music.source.youtube.YouTubeMusicSource
import app.sitara.music.source.youtube.installNewPipe
import app.sitara.music.source.youtube.lyricsProvider
import app.sitara.music.source.youtube.youTubeStreamResolver
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption
import java.time.DayOfWeek
import java.time.ZoneId
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.SourceDataLine
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

private fun fmt(pattern: String, vararg args: Any): String = String.format(Locale.US, pattern, *args)
private fun jsonObj(vararg pairs: Pair<String, Any?>) = JsonObject().apply { pairs.forEach { (k, v) -> if (v != null) put(k, v) } }
private inline fun <T> Iterable<T>.toJsonArray(transform: (T) -> Any?) = JsonArray().also { arr -> forEach { arr.add(transform(it)) } }
enum class AudioBackendKind(val label: String) { FFPLAY("FFplay Native"), MPV("MPV Native"), VLC("VLC Native"), FFMPEG("FFmpeg + Rust DSP"), SIMULATION("Studio Clock") }
enum class AutoEqProfile(val label: String, val shortLabel: String, val bandsDb: List<Int>) {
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
data class AudioPlaybackTelemetry(val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Float = 0.85f, val muted: Boolean = false, val tuning: PlaybackTuning = PlaybackTuning(), val equaliser: EqualiserSettings = EqualiserSettings(), val autoEq: AutoEqProfile = AutoEqProfile.OFF, val pureBypass: Boolean = false, val vocalCut: Float = 0f, val crossfeed: CrossfeedMode = CrossfeedMode.OFF, val crossfadeGain: Float = 1f, val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION, val activeStreamUrl: String? = null, val statusDetail: String? = null)
interface DesktopAudioBackend {
    val kind: AudioBackendKind; val telemetry: StateFlow<AudioPlaybackTelemetry>; val spectrum: StateFlow<FloatArray>; val onTrackEnded: SharedFlow<Unit>
    fun play(url: String, durationMs: Long, startPositionMs: Long = 0L, trackSeed: Int = 0); fun pause(); fun resume(); fun seekTo(positionMs: Long); fun stop()
    fun setVolume(volume: Float); fun setMuted(muted: Boolean); fun setTuning(tuning: PlaybackTuning); fun setEqualiser(equaliser: EqualiserSettings)
    fun setAutoEqProfile(profile: AutoEqProfile); fun setPureBypass(bypass: Boolean); fun setVocalCut(vocalCut: Float); fun setCrossfeed(crossfeed: CrossfeedMode); fun setCrossfadeGain(gain: Float); fun release()
}
data class NativeMediaBinary(val kind: AudioBackendKind, val executablePath: String, val bundled: Boolean = false)

object DesktopAudioFilterBuilder {
    fun effectiveBands(equaliser: EqualiserSettings, autoEq: AutoEqProfile): List<Int> { val m = EqualiserSettings.MAX_GAIN_DB; val b = if (equaliser.enabled) equaliser.bandsDb else List(EqualiserSettings.BAND_COUNT) { 0 }; return b.mapIndexed { i, db -> (db + autoEq.bandsDb.getOrElse(i) { 0 }).coerceIn(-m, m) } }
    fun buildFilterGraph(equaliser: EqualiserSettings, tuning: PlaybackTuning, pureBypass: Boolean = false, vocalCut: Float = 0f, crossfeed: CrossfeedMode = CrossfeedMode.OFF, autoEq: AutoEqProfile = AutoEqProfile.OFF): String? {
        if (pureBypass) return null; val combined = effectiveBands(equaliser, autoEq); val hasEq = (equaliser.enabled && !equaliser.isFlat) || autoEq != AutoEqProfile.OFF
        return buildList {
            if (hasEq) { if (equaliser.preampDb != 0) add("volume=${equaliser.preampDb}dB"); EqualiserSettings.BAND_CENTRES_HZ.forEachIndexed { i, hz -> combined[i].takeIf { it != 0 }?.let { g -> add("equalizer=f=${if (hz % 1.0 == 0.0) hz.toInt() else fmt("%.2f", hz)}:t=o:w=1:g=$g") } }; if (equaliser.enabled && equaliser.spatialWidth > 0f) add(fmt("extrastereo=m=%.2f:c=1", 1.0 + equaliser.spatialWidth * 0.85)); if (equaliser.enabled && equaliser.bassWarmth > 0f) add(fmt("bass=g=%.2f:f=85:w=0.6", equaliser.bassWarmth * 4.0)); if (equaliser.enabled && (equaliser.spatialWidth > 0f || equaliser.bassWarmth > 0f)) add("alimiter=limit=0.95") }
            if (vocalCut > 0.02f) add(fmt("stereotools=mlev=%.2f:slev=1.0", 1.0 - vocalCut.coerceIn(0f, 1f) * 0.92))
            when (crossfeed) { CrossfeedMode.NATURAL -> add("bs2b=profile=default"); CrossfeedMode.STUDIO -> add("bs2b=profile=cmoy"); CrossfeedMode.OPEN_BACK -> add("bs2b=profile=jmeier"); CrossfeedMode.OFF -> Unit }
            if (tuning.semitones != 0) { val r = tuning.pitch.toDouble(); addAll(listOf("asetrate=${(44_100.0 * r).toInt().coerceIn(8_000, 192_000)}", "aresample=44100", fmt("atempo=%.4f", (1.0 / r).coerceIn(0.5, 2.0)))) }
            if (abs(tuning.speed - 1f) > 0.005f) add(fmt("atempo=%.3f", tuning.speed))
        }.takeIf { it.isNotEmpty() }?.joinToString(",")
    }
    fun estimateLufsAndHeadroom(equaliser: EqualiserSettings, autoEq: AutoEqProfile, pureBypass: Boolean, spectrum: FloatArray, isPlaying: Boolean): Pair<Float, Float> { val avg = if (spectrum.isEmpty()) 0.1f else (spectrum.sum() / spectrum.size).coerceIn(0.02f, 1f); val peak = if (pureBypass) 0f else (effectiveBands(equaliser, autoEq).maxOrNull()?.toFloat() ?: 0f).coerceAtLeast(0f); val pre = if (pureBypass || !equaliser.enabled) 0f else equaliser.preampDb.toFloat(); return ((if (isPlaying) -17.8f + avg * 4.4f else -24.5f) + pre * 0.35f).coerceIn(-28.0f, -8.5f) to (9.6f - avg * 5.2f - (peak + pre).coerceAtLeast(0f) * 0.48f).coerceIn(0.6f, 16.0f) }
    fun buildCommand(binary: NativeMediaBinary, url: String, startPositionMs: Long, volume: Float, muted: Boolean, tuning: PlaybackTuning, equaliser: EqualiserSettings, pureBypass: Boolean = false, vocalCut: Float = 0f, crossfeed: CrossfeedMode = CrossfeedMode.OFF, autoEq: AutoEqProfile = AutoEqProfile.OFF): List<String> {
        if (binary.kind == AudioBackendKind.SIMULATION) return emptyList(); val vol = if (muted) 0f else volume.coerceIn(0f, 1f); val t = if (pureBypass) PlaybackTuning() else tuning; val sec = startPositionMs.coerceAtLeast(0L) / 1_000.0; val spd = abs(t.speed - 1f) > 0.005f
        return buildList {
            when (binary.kind) {
                AudioBackendKind.FFPLAY -> { addAll(listOf(binary.executablePath, "-nodisp", "-autoexit", "-loglevel", "error", "-volume", "${(vol * 100f).toInt()}")); if (startPositionMs > 0L) addAll(listOf("-ss", fmt("%.3f", sec))); buildFilterGraph(equaliser, t, pureBypass, vocalCut, crossfeed, autoEq)?.let { addAll(listOf("-af", it)) } }
                AudioBackendKind.MPV -> { addAll(listOf(binary.executablePath, "--no-video", "--really-quiet", "--volume=${(vol * 100f).toInt()}")); if (startPositionMs > 0L) add(fmt("--start=%.3f", sec)); if (spd) add(fmt("--speed=%.3f", t.speed)); buildFilterGraph(equaliser, PlaybackTuning(1f, t.semitones), pureBypass, vocalCut, crossfeed, autoEq)?.let { add("--af=lavfi=[$it]") } }
                AudioBackendKind.VLC -> { addAll(listOf(binary.executablePath, "--intf", "dummy", "--no-video", "--play-and-exit", "--quiet", "--gain=${fmt("%.2f", vol)}")); if (startPositionMs > 0L) add("--start-time=${fmt("%.2f", sec)}"); if (spd) add("--rate=${fmt("%.3f", t.speed)}") }
                AudioBackendKind.FFMPEG -> return@buildList
                AudioBackendKind.SIMULATION -> return@buildList
            }
            add(url)
        }
    }
    fun buildFfmpegPcmCommand(binary: NativeMediaBinary, url: String, startPositionMs: Long, tuning: PlaybackTuning, pureBypass: Boolean = false): List<String> {
        if (binary.kind != AudioBackendKind.FFMPEG) return emptyList()
        val t = if (pureBypass) PlaybackTuning() else tuning
        val sec = startPositionMs.coerceAtLeast(0L) / 1_000.0
        val af = buildList {
            if (t.semitones != 0) {
                val r = t.pitch.toDouble()
                add("asetrate=${(48_000.0 * r).toInt().coerceIn(8_000, 192_000)}")
                add("aresample=48000")
                add(fmt("atempo=%.4f", (1.0 / r).coerceIn(0.5, 2.0)))
            }
            if (abs(t.speed - 1f) > 0.005f) add(fmt("atempo=%.3f", t.speed.coerceIn(0.5f, 2f)))
        }.takeIf { it.isNotEmpty() }?.joinToString(",")
        return buildList {
            addAll(listOf(binary.executablePath, "-nostdin", "-v", "error"))
            if (startPositionMs > 0L) addAll(listOf("-ss", fmt("%.3f", sec)))
            addAll(listOf("-i", url))
            if (af != null) addAll(listOf("-af", af))
            addAll(listOf("-f", "s16le", "-ac", "2", "-ar", "48000", "pipe:1"))
        }
    }
}

object DesktopBinaryLocator {
    private fun findIn(dirs: List<String>, candidates: List<Pair<AudioBackendKind, String>>, bundled: Boolean, ensureExec: Boolean): NativeMediaBinary? =
        candidates.firstNotNullOfOrNull { (k, exe) ->
            dirs.firstNotNullOfOrNull { d ->
                val p = Paths.get(d, exe)
                if (!Files.isRegularFile(p)) return@firstNotNullOfOrNull null
                if (ensureExec && !Files.isExecutable(p)) runCatching { p.toFile().setExecutable(true, false) }
                if (Files.isExecutable(p)) NativeMediaBinary(k, p.toAbsolutePath().toString(), bundled) else null
            }
        }
    fun detect(
        osName: String = System.getProperty("os.name").orEmpty(),
        pathEnv: String = System.getenv("PATH").orEmpty(),
        resourcesDir: String? = System.getProperty("compose.application.resources.dir"),
        bundledBinOverride: String? = System.getenv("SITARA_BUNDLED_BIN_DIR"),
    ): NativeMediaBinary? {
        val win = osName.contains("win", true)
        val bundledCands = if (win) {
            listOf(AudioBackendKind.MPV to "mpv.exe", AudioBackendKind.FFPLAY to "ffplay.exe", AudioBackendKind.FFMPEG to "ffmpeg.exe")
        } else {
            listOf(AudioBackendKind.MPV to "mpv", AudioBackendKind.FFPLAY to "ffplay", AudioBackendKind.FFMPEG to "ffmpeg")
        }
        val bundledDirs = buildList {
            bundledBinOverride?.takeIf(String::isNotBlank)?.let(::add)
            resourcesDir?.takeIf(String::isNotBlank)?.let { r -> add(Paths.get(r, "bin").toString()); add(r) }
        }.distinct()
        if (bundledDirs.isNotEmpty()) findIn(bundledDirs, bundledCands, bundled = true, ensureExec = !win)?.let { return it }
        val sysCands = if (win) {
            listOf(AudioBackendKind.MPV to "mpv.exe", AudioBackendKind.FFPLAY to "ffplay.exe", AudioBackendKind.VLC to "vlc.exe", AudioBackendKind.FFMPEG to "ffmpeg.exe")
        } else {
            listOf(AudioBackendKind.MPV to "mpv", AudioBackendKind.FFPLAY to "ffplay", AudioBackendKind.VLC to "cvlc", AudioBackendKind.VLC to "vlc", AudioBackendKind.FFMPEG to "ffmpeg")
        }
        val extra = if (win) {
            listOf("C:\\Program Files\\ffmpeg\\bin", "C:\\Program Files\\mpv", "C:\\Program Files\\VideoLAN\\VLC")
        } else {
            listOf("/opt/homebrew/bin", "/usr/local/bin", "/usr/bin", "/snap/bin")
        }
        return findIn((pathEnv.split(File.pathSeparatorChar).filter(String::isNotBlank) + extra).distinct(), sysCands, bundled = false, ensureExec = false)
    }
}

internal object SpectrumSynthesizer {
    const val BAND_COUNT = 32; private var cBypass = true; private var cEn = false; private var cPre = 0; private var cBands = emptyList<Int>(); private var cAuto = AutoEqProfile.OFF; private var cMult = FloatArray(BAND_COUNT) { 1f }
    @Synchronized private fun eqMultipliers(eq: EqualiserSettings, bypass: Boolean, autoEq: AutoEqProfile): FloatArray {
        if (bypass == cBypass && eq.enabled == cEn && eq.preampDb == cPre && eq.bandsDb == cBands && autoEq == cAuto) return cMult
        val eff = if (bypass) null else DesktopAudioFilterBuilder.effectiveBands(eq, autoEq)
        return FloatArray(BAND_COUNT) { i -> val idx = ((i.toFloat() / (BAND_COUNT - 1)) * (EqualiserSettings.BAND_COUNT - 1)).toInt().coerceIn(0, EqualiserSettings.BAND_COUNT - 1); eff?.let { 10.0.pow((it[idx] + eq.preampDb * 0.4f) / 28.0).toFloat().coerceIn(0.42f, 1.75f) } ?: 1f }.also { cBypass = bypass; cEn = eq.enabled; cPre = eq.preampDb; cBands = eq.bandsDb; cAuto = autoEq; cMult = it }
    }
    fun frame(posMs: Long, playing: Boolean, vol: Float, muted: Boolean, seed: Int, eq: EqualiserSettings, bypass: Boolean = false, autoEq: AutoEqProfile = AutoEqProfile.OFF): FloatArray {
        val t = posMs / 1_000.0; val ph = (abs(seed) % 97) * 0.19; val mult = eqMultipliers(eq, bypass, autoEq); val amp = when { !playing -> 0.10f; muted -> 0.16f; else -> 0.35f + vol.coerceIn(0f, 1f) * 0.65f }; val beat = if (playing) (0.5 + 0.5 * sin(2.0 * PI * (1.85 + (abs(seed) % 7) * 0.14) * t + ph)).pow(2.4) else 0.12
        return FloatArray(BAND_COUNT) { i -> val n = i.toFloat() / (BAND_COUNT - 1); (if (playing) ((0.5 + 0.5 * sin(t * (2.6 + i * 0.37) + ph + i * 0.52)) * 0.44 + (0.5 + 0.5 * sin(t * (5.1 + i * 0.21) - ph * 0.7 + i * 0.85)) * 0.26 + beat * 0.38 * (1.0 - n * 0.55)) * amp * mult[i] else (0.05 + 0.04 * sin(i * 0.45 + ph)) * mult[i]).toFloat().coerceIn(0.03f, 1f) }
    }
}

abstract class BaseDesktopAudioBackend(override val kind: AudioBackendKind, protected val scope: CoroutineScope, private val tickIntervalMs: Long = 16L, protected val clock: () -> Long = System::currentTimeMillis, private val autoTick: Boolean = true, initialStatus: String? = null, private val activeStatus: String) : DesktopAudioBackend {
    protected enum class ConfigChange { VOLUME, MUTE, TUNING, EQUALISER, AUTOEQ, BYPASS, VOCAL_CUT, CROSSFEED, CROSSFADE }
    protected val _telemetry = MutableStateFlow(AudioPlaybackTelemetry(backendKind = kind, statusDetail = initialStatus)); override val telemetry = _telemetry.asStateFlow()
    private val _spectrum = MutableStateFlow(FloatArray(SpectrumSynthesizer.BAND_COUNT) { 0.06f }); override val spectrum = _spectrum.asStateFlow()
    private val _onTrackEnded = MutableSharedFlow<Unit>(extraBufferCapacity = 4); override val onTrackEnded = _onTrackEnded.asSharedFlow()
    private var tickerJob: Job? = null; private var trackSeed = 0; private var lastTickClockMs = 0L
    override fun play(url: String, durationMs: Long, startPositionMs: Long, trackSeed: Int) { this.trackSeed = trackSeed; val dur = durationMs.coerceAtLeast(1_000L); val st = startPositionMs.coerceIn(0L, dur); _telemetry.update { it.copy(isPlaying = true, positionMs = st, durationMs = dur, activeStreamUrl = url, statusDetail = activeStatus) }; onStartStream(url, st); updateSpectrum(); startTicker() }
    override fun pause() { stopTicker(); onPauseStream(); _telemetry.update { it.copy(isPlaying = false) }; updateSpectrum() }
    override fun resume() { _telemetry.value.activeStreamUrl?.let { u -> _telemetry.update { it.copy(isPlaying = true) }; onResumeStream(u, _telemetry.value.positionMs); startTicker() } }
    override fun seekTo(positionMs: Long) { val c = _telemetry.value; val p = positionMs.coerceIn(0L, c.durationMs.coerceAtLeast(0L)); lastTickClockMs = clock(); _telemetry.update { it.copy(positionMs = p) }; onSeekStream(c, p); updateSpectrum() }
    override fun stop() { stopTicker(); onStopStream(); _telemetry.update { it.copy(isPlaying = false, positionMs = 0L, activeStreamUrl = null) }; updateSpectrum() }
    override fun setVolume(volume: Float) = cfg(ConfigChange.VOLUME) { it.copy(volume = volume.coerceIn(0f, 1f)) }; override fun setMuted(muted: Boolean) = cfg(ConfigChange.MUTE) { it.copy(muted = muted) }; override fun setTuning(tuning: PlaybackTuning) = cfg(ConfigChange.TUNING, false) { it.copy(tuning = tuning) }
    override fun setEqualiser(equaliser: EqualiserSettings) = cfg(ConfigChange.EQUALISER) { it.copy(equaliser = equaliser) }; override fun setAutoEqProfile(profile: AutoEqProfile) = cfg(ConfigChange.AUTOEQ) { it.copy(autoEq = profile) }; override fun setPureBypass(bypass: Boolean) = cfg(ConfigChange.BYPASS) { it.copy(pureBypass = bypass) }
    override fun setVocalCut(vocalCut: Float) = cfg(ConfigChange.VOCAL_CUT) { it.copy(vocalCut = vocalCut.coerceIn(0f, 1f)) }; override fun setCrossfeed(crossfeed: CrossfeedMode) = cfg(ConfigChange.CROSSFEED) { it.copy(crossfeed = crossfeed) }; override fun setCrossfadeGain(gain: Float) = cfg(ConfigChange.CROSSFADE) { it.copy(crossfadeGain = gain.coerceIn(0f, 1f)) }
    override fun release() { stop(); onRelease() }; private fun cfg(c: ConfigChange, refresh: Boolean = true, f: (AudioPlaybackTelemetry) -> AudioPlaybackTelemetry) { _telemetry.update(f); onConfigChanged(c); if (refresh) updateSpectrum() }
    protected fun advanceClockBy(deltaMs: Long): Boolean { val c = _telemetry.value; if (deltaMs <= 0L || !c.isPlaying) return false; val n = c.positionMs + (deltaMs * c.tuning.speed).toLong(); val end = c.durationMs > 0L && n >= c.durationMs; if (end) onStopStream(); _telemetry.update { if (end) it.copy(isPlaying = false, positionMs = c.durationMs) else it.copy(positionMs = n) }; updateSpectrum(); if (end) _onTrackEnded.tryEmit(Unit); return end }
    protected fun applyObservedTiming(obsPos: Long?, obsDur: Long?) { val c = _telemetry.value; val d = obsDur?.takeIf { it > 0L } ?: c.durationMs; _telemetry.update { it.copy(positionMs = obsPos?.coerceIn(0L, d.coerceAtLeast(1_000L)) ?: c.positionMs, durationMs = d) }; updateSpectrum() }
    protected fun publishSpectrum(bars: FloatArray) { _spectrum.value = bars }
    protected fun stopTicker() { tickerJob?.cancel(); tickerJob = null }
    private fun startTicker() { if (!autoTick) return; stopTicker(); lastTickClockMs = clock(); tickerJob = scope.launch { while (isActive && _telemetry.value.isPlaying) { delay(tickIntervalMs); val now = clock(); val dt = (now - lastTickClockMs).coerceIn(1L, 500L); lastTickClockMs = now; if (advanceClockBy(dt)) break } } }
    protected fun updateSpectrum() = with(_telemetry.value) { _spectrum.value = SpectrumSynthesizer.frame(positionMs, isPlaying, volume * crossfadeGain, muted, trackSeed, equaliser, pureBypass, autoEq) }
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
    override fun onStartStream(url: String, startPositionMs: Long) = launchNative(url, startPositionMs); override fun onPauseStream() = teardownProcess(); override fun onResumeStream(url: String, positionMs: Long) = launchNative(url, positionMs)
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.isPlaying && previous.activeStreamUrl != null) launchNative(previous.activeStreamUrl, clampedMs) }
    override fun onStopStream() { restartJob?.cancel(); restartJob = null; teardownProcess() }
    override fun onConfigChanged(change: ConfigChange) { if (change != ConfigChange.CROSSFADE && _telemetry.value.isPlaying && _telemetry.value.activeStreamUrl != null) { restartJob?.cancel(); restartJob = scope.launch { delay(180L); _telemetry.value.takeIf { it.isPlaying && it.activeStreamUrl != null }?.let { launchNative(it.activeStreamUrl!!, it.positionMs) } } } }
    private fun launchNative(url: String, posMs: Long) { teardownProcess(); val c = _telemetry.value; DesktopAudioFilterBuilder.buildCommand(binary, url, posMs, c.volume * c.crossfadeGain, c.muted, c.tuning, c.equaliser, c.pureBypass, c.vocalCut, c.crossfeed, c.autoEq).takeIf { it.isNotEmpty() }?.let { spawnSilentProcess(it, "Fallback clock", "spawn failed") } }
}

object MpvIpcCommands {
    private fun quote(v: String) = buildString(v.length + 2) { append('"'); v.forEach { append(when (it) { '\\' -> "\\\\"; '"' -> "\\\""; '\n' -> "\\n"; '\r' -> "\\r"; else -> it }) }; append('"') }
    private fun setProp(name: String, raw: Any) = """{"command":["set_property","$name",$raw]}"""; fun loadFile(url: String) = """{"command":["loadfile",${quote(url)},"replace"]}"""
    fun setPause(paused: Boolean) = setProp("pause", paused); fun setVolume(volPct: Int) = setProp("volume", volPct.coerceIn(0, 100)); fun setMute(muted: Boolean) = setProp("mute", muted)
    fun seekAbsolute(seconds: Double) = fmt("""{"command":["seek",%.3f,"absolute"]}""", seconds.coerceAtLeast(0.0)); fun setSpeed(speed: Float) = setProp("speed", fmt("%.3f", speed.coerceIn(0.5f, 2f)))
    fun setAudioFilter(af: String?) = setProp("af", if (af.isNullOrBlank()) "\"\"" else quote("lavfi=[$af]")); fun getProperty(name: String, requestId: Int = 1) = """{"command":["get_property",${quote(name)}],"request_id":$requestId}"""; fun stop() = """{"command":["stop"]}"""
    fun parsePropertyDouble(jsonLine: String, expectedRequestId: Int? = null): Double? = runCatching { JsonParser.`object`().from(jsonLine.trim()) }.getOrNull()?.takeIf { it["error"] == "success" && (expectedRequestId == null || (it["request_id"] as? Number)?.toInt() == expectedRequestId) }?.let { (it["data"] as? Number)?.toDouble()?.takeIf(Double::isFinite) }
    fun defaultIpcEndpoint(osName: String = System.getProperty("os.name").orEmpty(), tempDir: String = System.getProperty("java.io.tmpdir").orEmpty(), idSuffix: String = UUID.randomUUID().toString().take(8)) = if (osName.contains("win", true)) "\\\\.\\pipe\\sitara-mpv-$idSuffix" else Paths.get(tempDir, "sitara-mpv-$idSuffix.sock").toAbsolutePath().toString()
}

class MpvIpcAudioBackend(private val binary: NativeMediaBinary, scope: CoroutineScope, clock: () -> Long = System::currentTimeMillis, osName: String = System.getProperty("os.name").orEmpty()) : NativeProcessAudioBackend(AudioBackendKind.MPV, scope, clock, "MPV Live IPC ready", "MPV Live IPC active") {
    private val isWindows = osName.contains("win", true); private val ipcEndpoint = MpvIpcCommands.defaultIpcEndpoint(osName); private val unixSocketPath = if (isWindows) null else Paths.get(ipcEndpoint); private var pollJob: Job? = null
    override fun onStartStream(url: String, startPositionMs: Long) { ensureDaemon(); val c = _telemetry.value; sendVol(c); send(MpvIpcCommands.setMute(c.muted)); sendDsp(c); send(MpvIpcCommands.loadFile(url)); send(MpvIpcCommands.setPause(false)); if (startPositionMs > 0L) send(MpvIpcCommands.seekAbsolute(startPositionMs / 1_000.0)); startIpcPoll() }
    override fun onPauseStream() { pollJob?.cancel(); pollJob = null; send(MpvIpcCommands.setPause(true)) }; override fun onResumeStream(url: String, positionMs: Long) { send(MpvIpcCommands.setPause(false)); startIpcPoll() }
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) { if (previous.activeStreamUrl != null) send(MpvIpcCommands.seekAbsolute(clampedMs / 1_000.0)) }; override fun onStopStream() { pollJob?.cancel(); pollJob = null; send(MpvIpcCommands.stop()) }
    override fun onConfigChanged(change: ConfigChange) { val c = _telemetry.value; when (change) { ConfigChange.VOLUME, ConfigChange.CROSSFADE -> sendVol(c); ConfigChange.MUTE -> send(MpvIpcCommands.setMute(c.muted)); ConfigChange.EQUALISER, ConfigChange.AUTOEQ, ConfigChange.VOCAL_CUT, ConfigChange.CROSSFEED -> sendDsp(c, false); ConfigChange.TUNING, ConfigChange.BYPASS -> sendDsp(c) } }
    override fun release() { pollJob?.cancel(); pollJob = null; stopTicker(); teardownProcess(); super.onRelease() }; override fun teardownProcess() { super.teardownProcess(); unixSocketPath?.let { runCatching { Files.deleteIfExists(it) } } }
    private fun startIpcPoll() { pollJob?.cancel(); pollJob = scope.launch { while (isActive && _telemetry.value.isPlaying) { delay(450L); if (!_telemetry.value.isPlaying) break; val pos = queryDoubleProperty("time-pos", 101); val dur = queryDoubleProperty("duration", 102); if (pos != null || dur != null) applyObservedTiming(pos?.let { (it * 1_000.0).toLong().coerceAtLeast(0L) }, dur?.let { (it * 1_000.0).toLong().coerceAtLeast(1_000L) }) } } }
    private fun sendVol(c: AudioPlaybackTelemetry) = send(MpvIpcCommands.setVolume((c.volume * c.crossfadeGain * 100f).roundToInt()))
    private fun sendDsp(c: AudioPlaybackTelemetry, spd: Boolean = true) { if (spd) send(MpvIpcCommands.setSpeed(if (c.pureBypass) 1f else c.tuning.speed)); send(MpvIpcCommands.setAudioFilter(DesktopAudioFilterBuilder.buildFilterGraph(c.equaliser, PlaybackTuning(1f, c.tuning.semitones), c.pureBypass, c.vocalCut, c.crossfeed, c.autoEq))) }
    private fun ensureDaemon() {
        if (process?.isAlive == true && (isWindows || unixSocketPath?.let(Files::exists) == true)) return
        teardownProcess()
        val args = buildList {
            addAll(listOf(binary.executablePath, "--no-config", "--idle=yes", "--no-video", "--audio-display=no", "--really-quiet"))
            if (System.getenv("SITARA_AUDIO_NULL") == "1") add("--ao=null")
            add("--input-ipc-server=$ipcEndpoint")
        }
        if (spawnSilentProcess(args, "Studio Clock", "mpv ipc failed")) {
            val dl = System.currentTimeMillis() + 700L
            while (System.currentTimeMillis() < dl) {
                if ((!isWindows && unixSocketPath?.let(Files::exists) == true) || (isWindows && runCatching { RandomAccessFile(ipcEndpoint, "rw").close(); true }.getOrDefault(false))) break
                Thread.sleep(15L)
            }
        }
    }
    private fun send(line: String) { ipcExchange(line, false) }; private fun queryDoubleProperty(prop: String, reqId: Int) = ipcExchange(MpvIpcCommands.getProperty(prop, reqId), true)?.lineSequence()?.firstNotNullOfOrNull { MpvIpcCommands.parsePropertyDouble(it, reqId) }
    private fun ipcExchange(line: String, readRes: Boolean): String? { val bytes = "$line\n".toByteArray(StandardCharsets.UTF_8); return if (isWindows) runCatching { RandomAccessFile(ipcEndpoint, "rw").use { p -> p.write(bytes); if (readRes) p.readLine() else null } }.getOrNull() else { val p = unixSocketPath?.takeIf(Files::exists) ?: return null; runCatching { SocketChannel.open(StandardProtocolFamily.UNIX).use { ch -> ch.connect(UnixDomainSocketAddress.of(p)); ch.write(ByteBuffer.wrap(bytes)); if (!readRes) return null; val buf = ByteBuffer.allocate(1024); val r = ch.read(buf); if (r <= 0) null else String(buf.array(), 0, r, StandardCharsets.UTF_8) } }.getOrNull() } }
}

object DesktopAutoMixMath {
    const val AUTOMIX_DEFAULT_WINDOW_MS = 6_000L
    fun equalPowerGains(progress: Float) = (progress.coerceIn(0f, 1f).toDouble() * (PI / 2.0)).let { cos(it).toFloat() to sin(it).toFloat() }
    fun effectiveWindowMs(automix: Boolean, crossfadeSeconds: Int) = when { crossfadeSeconds > 0 -> crossfadeSeconds * 1_000L; automix -> AUTOMIX_DEFAULT_WINDOW_MS; else -> 0L }
    fun estimateBpm(seed: Int) = 92 + (abs(seed) % 44); fun camelotForSeed(seed: Int) = "${1 + (abs(seed) % 12)}${if ((abs(seed) / 12) % 2 == 0) "A" else "B"}"
    fun harmonicDistance(a: String, b: String): Int { val na = a.dropLast(1).toIntOrNull() ?: return 6; val nb = b.dropLast(1).toIntOrNull() ?: return 6; return minOf(abs(na - nb), 12 - abs(na - nb)) * 2 + if (a.lastOrNull() == b.lastOrNull()) 0 else 1 }
    fun planBlend(outSeed: Int, inSeed: Int, windowMs: Long) = estimateBpm(inSeed).let { to -> AutomixBlend(estimateBpm(outSeed), to, (windowMs / ((60_000.0 / to.coerceAtLeast(60)) * 4.0)).roundToInt().coerceIn(2, 16)) }
}

class FfmpegJavaSoundAudioBackend(
    private val binary: NativeMediaBinary,
    scope: CoroutineScope,
    clock: () -> Long = System::currentTimeMillis,
) : NativeProcessAudioBackend(
    AudioBackendKind.FFMPEG,
    scope,
    clock,
    if (binary.bundled) "Bundled FFmpeg + Rust DSP ready" else "FFmpeg + Rust DSP ready",
    if (binary.bundled) "Bundled FFmpeg + Rust DSP active" else "FFmpeg + Rust DSP active",
) {
    private var pumpJob: Job? = null
    private var restartJob: Job? = null
    @Volatile private var hasLiveSpectrum = false

    override fun onStartStream(url: String, startPositionMs: Long) = startPipeline(url, startPositionMs)
    override fun onPauseStream() = stopPipeline()
    override fun onResumeStream(url: String, positionMs: Long) = startPipeline(url, positionMs)
    override fun onSeekStream(previous: AudioPlaybackTelemetry, clampedMs: Long) {
        if (previous.isPlaying && previous.activeStreamUrl != null) startPipeline(previous.activeStreamUrl, clampedMs)
    }
    override fun onStopStream() {
        restartJob?.cancel()
        restartJob = null
        stopPipeline()
    }
    override fun onConfigChanged(change: ConfigChange) {
        if (change == ConfigChange.TUNING && _telemetry.value.isPlaying && _telemetry.value.activeStreamUrl != null) {
            restartJob?.cancel()
            restartJob = scope.launch {
                delay(180L)
                _telemetry.value.takeIf { it.isPlaying && it.activeStreamUrl != null }?.let { startPipeline(it.activeStreamUrl!!, it.positionMs) }
            }
        }
    }
    override fun release() {
        restartJob?.cancel()
        restartJob = null
        stopPipeline()
        stopTicker()
        super.onRelease()
    }
    private fun stopPipeline() {
        pumpJob?.cancel()
        pumpJob = null
        hasLiveSpectrum = false
        teardownProcess()
    }
    private fun startPipeline(url: String, posMs: Long) {
        stopPipeline()
        val c = _telemetry.value
        val cmd = DesktopAudioFilterBuilder.buildFfmpegPcmCommand(binary, url, posMs, c.tuning, c.pureBypass)
        if (cmd.isEmpty()) return
        val proc = try {
            ProcessBuilder(cmd).redirectError(ProcessBuilder.Redirect.DISCARD).start()
        } catch (e: Exception) {
            _telemetry.update { it.copy(statusDetail = "Fallback clock (${e.message ?: "ffmpeg spawn failed"})") }
            return
        }
        process = proc
        pumpJob = scope.launch(Dispatchers.IO) {
            val fmtAudio = AudioFormat(SAMPLE_RATE.toFloat(), 16, CHANNELS, true, false)
            val line: SourceDataLine? = if (System.getenv("SITARA_AUDIO_NULL") == "1") {
                null
            } else {
                runCatching { AudioSystem.getSourceDataLine(fmtAudio).apply { open(fmtAudio, BLOCK_BYTES * 2); start() } }.getOrNull()
            }
            val raw = ByteArray(BLOCK_BYTES)
            var floats = FloatArray(BLOCK_FRAMES * CHANNELS)
            try {
                proc.inputStream.use { input ->
                    while (isActive) {
                        var readTotal = 0
                        while (readTotal < raw.size) {
                            val r = input.read(raw, readTotal, raw.size - readTotal)
                            if (r <= 0) break
                            readTotal += r
                        }
                        val aligned = readTotal - (readTotal % FRAME_BYTES)
                        if (aligned <= 0) break
                        val cur = _telemetry.value
                        val frames = aligned / FRAME_BYTES
                        if (floats.size < frames * CHANNELS) floats = FloatArray(frames * CHANNELS)
                        val outBars = processPcmBlock(raw, aligned, cur, floats)
                        if (outBars != null) {
                            hasLiveSpectrum = true
                            publishSpectrum(outBars)
                        }
                        line?.write(raw, 0, aligned)
                    }
                }
            } catch (_: IOException) {
                // Stream closed on seek/pause/stop.
            } finally {
                hasLiveSpectrum = false
                runCatching { line?.flush(); line?.close() }
            }
        }
    }

    companion object {
        const val SAMPLE_RATE = 48_000
        const val CHANNELS = 2
        const val FRAME_BYTES = CHANNELS * 2
        const val BLOCK_FRAMES = 2_048
        const val BLOCK_BYTES = BLOCK_FRAMES * FRAME_BYTES

        internal fun processPcmBlock(
            pcmBytes: ByteArray,
            lengthBytes: Int,
            telemetry: AudioPlaybackTelemetry,
            scratchFloats: FloatArray? = null,
        ): FloatArray? {
            val aligned = lengthBytes.coerceAtMost(pcmBytes.size) - (lengthBytes.coerceAtMost(pcmBytes.size) % FRAME_BYTES)
            if (aligned <= 0) return null
            val frames = aligned / FRAME_BYTES
            val sampleCount = frames * CHANNELS
            val floats = if (scratchFloats != null && scratchFloats.size >= sampleCount) scratchFloats else FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                val lo = pcmBytes[i * 2].toInt() and 0xFF
                val hi = pcmBytes[i * 2 + 1].toInt()
                floats[i] = ((hi shl 8) or lo).toFloat() / 32_768f
            }
            if (!telemetry.pureBypass) {
                val eff = DesktopAudioFilterBuilder.effectiveBands(telemetry.equaliser, telemetry.autoEq)
                val bands = FloatArray(EqualiserSettings.BAND_COUNT) { idx -> eff[idx].toFloat() }
                val cfStrength = when (telemetry.crossfeed) {
                    CrossfeedMode.OFF -> 0f
                    CrossfeedMode.NATURAL -> 0.22f
                    CrossfeedMode.STUDIO -> 0.34f
                    CrossfeedMode.OPEN_BACK -> 0.14f
                }
                SitaraNativeCore.processStudioChain(
                    samples = floats,
                    frameCount = frames,
                    sampleRate = SAMPLE_RATE,
                    bandsDb = bands,
                    preampDb = if (telemetry.equaliser.enabled) telemetry.equaliser.preampDb.toFloat() else 0f,
                    spatialWidth = if (telemetry.equaliser.enabled) telemetry.equaliser.spatialWidth else 0f,
                    bassWarmth = if (telemetry.equaliser.enabled) telemetry.equaliser.bassWarmth else 0f,
                    vocalCut = telemetry.vocalCut,
                    crossfeedStrength = cfStrength,
                    eqEnabled = telemetry.equaliser.enabled || telemetry.autoEq != AutoEqProfile.OFF,
                )
            }
            val gain = if (telemetry.muted) 0f else (telemetry.volume * telemetry.crossfadeGain).coerceIn(0f, 1f)
            for (i in 0 until sampleCount) {
                val scaled = (floats[i] * gain).coerceIn(-1f, 1f)
                floats[i] = scaled
                val s16 = (scaled * 32_767f).roundToInt().coerceIn(-32_768, 32_767)
                pcmBytes[i * 2] = (s16 and 0xFF).toByte()
                pcmBytes[i * 2 + 1] = ((s16 ushr 8) and 0xFF).toByte()
            }
            return SitaraNativeCore.analyzeSpectrum(floats, frames, CHANNELS, SAMPLE_RATE, SpectrumSynthesizer.BAND_COUNT)
        }
    }
}

object DesktopSignalPathBuilder {
    private val LOSSLESS = setOf("FLAC", "ALAC", "WAV", "PCM")
    private fun StreamFormat?.codecRate() = (this?.codec?.takeIf { it.isNotBlank() } ?: "Opus") to (this?.bitrateKbps?.takeIf { it > 0 } ?: 160)
    private fun badgesFor(s: SitaraSettings, t: PlaybackTuning, blending: Boolean, autoEq: AutoEqProfile) = if (s.pureBypass) emptyList() else buildList { val eq = s.equaliser; if (eq.enabled && !eq.isFlat) add(eq.preset?.let { "EQ ${it.label}" } ?: "10-Band EQ"); if (autoEq != AutoEqProfile.OFF) add("AutoEQ ${autoEq.shortLabel}"); if (eq.enabled && eq.spatialWidth > 0f) add("Spatial ${(eq.spatialWidth * 100f).roundToInt()}%"); if (eq.enabled && eq.bassWarmth > 0f) add("Warmth ${(eq.bassWarmth * 100f).roundToInt()}%"); if (s.vocalCut > 0.02f) add("Sing ${(s.vocalCut * 100f).roundToInt()}%"); if (s.crossfeed != CrossfeedMode.OFF) add("Crossfeed ${s.crossfeed.label}"); if (s.normalisation) add("Loudness ${s.targetLufs.roundToInt()} LUFS"); when { blending -> add("AutoMix Blend"); s.automix -> add("AutoMix"); s.crossfadeSeconds > 0 -> add("Crossfade ${s.crossfadeSeconds}s") }; if (!t.isDefault) { if (abs(t.speed - 1f) > 0.005f) add(fmt("Speed %.2gx", t.speed)); if (t.semitones != 0) add(fmt("Pitch %+d st", t.semitones)) } }
    fun build(streamFormat: StreamFormat?, backendKind: AudioBackendKind, settings: SitaraSettings, tuning: PlaybackTuning, isBlending: Boolean = false, camelotKey: String? = null, osName: String = System.getProperty("os.name").orEmpty(), autoEq: AutoEqProfile = AutoEqProfile.OFF): AudioSignalPath {
        val (codec, kbps) = streamFormat.codecRate(); val uc = codec.uppercase(Locale.US); val lossless = uc in LOSSLESS; val eq = settings.equaliser; val badges = badgesFor(settings, tuning, isBlending, autoEq)
        val enh = !settings.pureBypass && ((eq.enabled && (!eq.isFlat || eq.spatialWidth > 0f || eq.bassWarmth > 0f)) || autoEq != AutoEqProfile.OFF || settings.vocalCut > 0.02f || settings.crossfeed != CrossfeedMode.OFF || isBlending)
        val dspOn = !settings.pureBypass && badges.isNotEmpty(); val os = osName.lowercase(Locale.US)
        val (sinkTitle, sinkDetail) = when { os.contains("mac") -> "CoreAudio Output" to "macOS Audio HAL · 48 kHz float"; os.contains("win") -> "WASAPI Output" to "Windows Audio Engine · Shared 32-bit"; else -> "PipeWire / ALSA Output" to "Linux Audio Graph · 48 kHz 32-bit float" }
        val decDetail = when (backendKind) { AudioBackendKind.MPV -> "mpv · FFmpeg libavcodec (JSON-IPC)"; AudioBackendKind.FFMPEG -> "FFmpeg PCM · Rust JNI StudioDspChain (48 kHz)"; AudioBackendKind.FFPLAY -> "FFplay · FFmpeg libavcodec"; AudioBackendKind.VLC -> "VLC · libvlc Audio Decoder"; AudioBackendKind.SIMULATION -> "Sitara Studio Clock · 32-bit PCM" }
        val dspNode = when { settings.pureBypass -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Bypassed · Zero lavfi filters", SignalNodeStatus.BYPASSED, listOf("PURE BYPASS")); dspOn -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "lavfi 32-bit float · ${badges.size} stage${if (badges.size == 1) "" else "s"}", if (enh) SignalNodeStatus.ENHANCED else SignalNodeStatus.PROCESSED, badges); else -> SignalNode(SignalNodeKind.DSP, "Sitara Audio DSP", "Unity gain · Flat pass-through", SignalNodeStatus.PURE, listOf("UNITY")) }
        val verdict = when { !settings.pureBypass && dspOn -> BitExactVerdict.DSP_ACTIVE; lossless -> BitExactVerdict.PURE_PASSTHROUGH; else -> BitExactVerdict.LOSSY_TRANSPORT }
        val reason = when { settings.pureBypass && lossless -> "Pure Bypass engaged — lossless PCM untouched to $sinkTitle."; settings.pureBypass -> "Pure Bypass engaged — zero Sitara DSP active ($codec $kbps kbps)."; dspOn -> "Studio DSP shaping active (${badges.joinToString(" · ")}) with 32-bit float headroom."; lossless -> "Unity gain — lossless audio routed cleanly to $sinkTitle."; else -> "Unity gain — zero Sitara EQ applied ($codec $kbps kbps)." }
        return AudioSignalPath(listOf(SignalNode(SignalNodeKind.SOURCE, "$codec · $kbps kbps", if (lossless) "Lossless master" else "Network stream", if (lossless) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf(uc, "${kbps}k")), SignalNode(SignalNodeKind.DECODER, backendKind.label, decDetail, SignalNodeStatus.PURE, listOf("libavcodec")), SignalNode(SignalNodeKind.FORMAT, "48 kHz · 32-bit float", "2.0 Stereo · IEEE float bus", SignalNodeStatus.PURE, listOf("IEEE-754", "Unity Bus")), dspNode, SignalNode(SignalNodeKind.OUTPUT, sinkTitle, sinkDetail, if (settings.pureBypass || !dspOn) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED, listOf("OS SINK"))), verdict, reason, settings.pureBypass, if (settings.pureBypass || !eq.enabled) 0f else eq.preampDb.toFloat(), 48_000, 2, "32-bit float", camelotKey, SitaraNativeCore.backendLabel)
    }
    fun dockBadgeText(streamFormat: StreamFormat?, signalPath: AudioSignalPath) = streamFormat.codecRate().let { (c, k) -> "${c.uppercase(Locale.US)} ${k}k · ${signalPath.compactBadge}" }
}

object DesktopAudioBridge {
    fun create(scope: CoroutineScope): DesktopAudioBackend {
        val os = System.getProperty("os.name").orEmpty()
        val b = DesktopBinaryLocator.detect(osName = os)
        return when {
            b == null -> ClockSimulationBackend(scope)
            b.kind == AudioBackendKind.MPV -> MpvIpcAudioBackend(b, scope, osName = os)
            b.kind == AudioBackendKind.FFMPEG -> FfmpegJavaSoundAudioBackend(b, scope)
            else -> ProcessAudioBackend(b, scope)
        }
    }
}

data class SponsorBlockSegment(val startMs: Long, val endMs: Long, val category: String, val uuid: String = "")
object SponsorBlockParser {
    private val YT_ID_REGEX = Regex("^[A-Za-z0-9_-]{11}$"); fun extractVideoId(trackId: String) = trackId.removePrefix("yt:").removePrefix("youtube:").trim().takeIf { YT_ID_REGEX.matches(it) }
    fun parseSegmentsJson(json: String): List<SponsorBlockSegment> { val t = json.trim(); if (!t.startsWith("[")) return emptyList(); return (runCatching { JsonParser.array().from(t) }.getOrNull() ?: return emptyList()).mapNotNull { entry -> val obj = entry as? JsonObject ?: return@mapNotNull null; val bounds = (obj["segment"] as? JsonArray)?.takeIf { it.size >= 2 } ?: return@mapNotNull null; val s = (((bounds[0] as? Number)?.toDouble() ?: return@mapNotNull null) * 1_000.0).toLong().coerceAtLeast(0L); val e = (((bounds[1] as? Number)?.toDouble() ?: return@mapNotNull null) * 1_000.0).toLong().coerceAtLeast(s); if (e - s < 400L) null else SponsorBlockSegment(s, e, (obj["category"] as? String)?.ifBlank { "sponsor" } ?: "sponsor", (obj["UUID"] as? String).orEmpty()) }.sortedBy { it.startMs } }
    fun findSkipSegment(segments: List<SponsorBlockSegment>, positionMs: Long, alreadySkippedKeys: Set<String>) = segments.firstOrNull { segmentKey(it) !in alreadySkippedKeys && positionMs >= it.startMs && positionMs < it.endMs - 300L }
    fun segmentKey(seg: SponsorBlockSegment) = seg.uuid.ifBlank { "${seg.startMs}:${seg.endMs}:${seg.category}" }
}

class DesktopSponsorBlockClient(private val httpClient: OkHttpClient = DEFAULT_CLIENT, private val endpointBase: String = "https://sponsor.ajay.app") {
    private val cache = ConcurrentHashMap<String, List<SponsorBlockSegment>>()
    suspend fun fetchSegments(trackId: String): List<SponsorBlockSegment> {
        val vid = SponsorBlockParser.extractVideoId(trackId) ?: return when (trackId) { "tr-01", "sample-1" -> listOf(SponsorBlockSegment(0L, 9_500L, "intro", "demo-intro-1"), SponsorBlockSegment(198_000L, 214_000L, "outro", "demo-outro-1")); "tr-04", "sample-4" -> listOf(SponsorBlockSegment(140_000L, 156_000L, "sponsor", "demo-sponsor-4")); else -> emptyList() }
        return cache[vid] ?: withContext(Dispatchers.IO) { runCatching { httpClient.newCall(Request.Builder().url("$endpointBase/api/skipSegments?videoID=$vid&categories=%5B%22sponsor%22%2C%22intro%22%2C%22outro%22%2C%22selfpromo%22%2C%22interaction%22%2C%22music_offtopic%22%5D").get().build()).execute().use { r -> if (!r.isSuccessful) emptyList() else r.body?.string()?.let(SponsorBlockParser::parseSegmentsJson).orEmpty() } }.getOrDefault(emptyList()).also { cache[vid] = it } }
    }
    companion object { private val DEFAULT_CLIENT by lazy { OkHttpClient.Builder().connectTimeout(2, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS).build() } }
}

interface DiscordIpcTransport : Closeable { fun writePacket(opcode: Int, payloadJson: String) }
class DesktopDiscordRpc(private val clientId: String = DEFAULT_CLIENT_ID, private val osName: String = System.getProperty("os.name").orEmpty(), private val env: Map<String, String> = System.getenv(), private val pidProvider: () -> Long = { runCatching { ProcessHandle.current().pid() }.getOrDefault(1L) }, private val transportFactory: (String, Map<String, String>) -> DiscordIpcTransport? = ::openDefaultTransport) : Closeable {
    @Volatile private var transport: DiscordIpcTransport? = null; @Volatile private var handshaken = false; @Volatile private var lastAttemptMs = 0L
    @Synchronized fun updatePresence(title: String, artist: String, album: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, nowMs: Long = System.currentTimeMillis()) = sendFrame(nowMs, buildSetActivityJson(pidProvider(), title, artist, album, isPlaying, positionMs, durationMs, nowMs), true)
    @Synchronized fun clearPresence(nowMs: Long = System.currentTimeMillis()) = sendFrame(nowMs, buildClearActivityJson(pidProvider(), nowMs), false)
    @Synchronized override fun close() = closeTransport()
    private fun sendFrame(nowMs: Long, json: String, connect: Boolean): Boolean { val active = (if (connect) ensureConnected(nowMs) else transport) ?: return false; return try { active.writePacket(OPCODE_FRAME, json); true } catch (_: Exception) { closeTransport(); false } }
    private fun ensureConnected(nowMs: Long): DiscordIpcTransport? { if (transport != null && handshaken) return transport; if (nowMs - lastAttemptMs < 15_000L) return null; lastAttemptMs = nowMs; closeTransport(); val o = runCatching { transportFactory(osName, env) }.getOrNull() ?: return null; return try { o.writePacket(OPCODE_HANDSHAKE, buildHandshakeJson(clientId)); transport = o; handshaken = true; o } catch (_: Exception) { runCatching { o.close() }; null } }
    private fun closeTransport() { handshaken = false; val c = transport; transport = null; runCatching { c?.close() } }
    companion object {
        const val DEFAULT_CLIENT_ID = "1298746123987419136"; const val OPCODE_HANDSHAKE = 0; const val OPCODE_FRAME = 1
        fun encodePacket(opcode: Int, json: String): ByteArray = json.toByteArray(StandardCharsets.UTF_8).let { ByteBuffer.allocate(8 + it.size).order(ByteOrder.LITTLE_ENDIAN).putInt(opcode).putInt(it.size).put(it).array() }
        fun decodeHeader(header: ByteArray): Pair<Int, Int>? = if (header.size < 8) null else ByteBuffer.wrap(header, 0, 8).order(ByteOrder.LITTLE_ENDIAN).let { it.int to it.int }
        fun buildHandshakeJson(clientId: String = DEFAULT_CLIENT_ID): String = JsonWriter.string(jsonObj("v" to 1, "client_id" to clientId))
        fun buildSetActivityJson(pid: Long, title: String, artist: String, album: String, isPlaying: Boolean, positionMs: Long, durationMs: Long, nowMs: Long = System.currentTimeMillis(), nonce: String = UUID.randomUUID().toString()): String { val st = buildString { append(if (isPlaying) artist.ifBlank { "Listening" } else "Paused · ${artist.ifBlank { "Sitara" }}"); if (album.isNotBlank()) append(" · $album") }.take(128); val ts = if (isPlaying && durationMs > 0L) ((nowMs - positionMs.coerceIn(0L, durationMs)) / 1_000L).coerceAtLeast(0L).let { jsonObj("start" to it, "end" to it + (durationMs / 1_000L).coerceAtLeast(1L)) } else null; return JsonWriter.string(jsonObj("cmd" to "SET_ACTIVITY", "args" to jsonObj("pid" to pid, "activity" to jsonObj("details" to title.ifBlank { "Sitara v8.1" }.take(128), "state" to st, "assets" to jsonObj("large_image" to "sitara_star_gold", "large_text" to "Sitara v8.1", "small_image" to if (isPlaying) "status_playing" else "status_paused", "small_text" to if (isPlaying) "Playing" else "Paused"), "timestamps" to ts)), "nonce" to nonce)) }
        fun buildClearActivityJson(pid: Long, nowMs: Long = System.currentTimeMillis()): String = JsonWriter.string(jsonObj("cmd" to "SET_ACTIVITY", "args" to jsonObj("pid" to pid), "nonce" to "clear-$nowMs"))
        fun candidateSocketPaths(osName: String = System.getProperty("os.name").orEmpty(), env: Map<String, String> = System.getenv()): List<String> = if (osName.contains("win", true)) (0..9).map { "\\\\.\\pipe\\discord-ipc-$it" } else listOfNotNull(env["XDG_RUNTIME_DIR"]?.takeIf(String::isNotBlank), env["TMPDIR"]?.takeIf(String::isNotBlank), "/tmp").distinct().flatMap { b -> (0..9).map { Paths.get(b, "discord-ipc-$it").toString() } + Paths.get(b, "app", "com.discordapp.Discord", "discord-ipc-0").toString() }
        fun openDefaultTransport(osName: String, env: Map<String, String>): DiscordIpcTransport? { val win = osName.contains("win", true); for (c in candidateSocketPaths(osName, env)) { if (win) { val p = runCatching { RandomAccessFile(c, "rw") }.getOrNull() ?: continue; return object : DiscordIpcTransport { override fun writePacket(opcode: Int, payloadJson: String) = p.write(encodePacket(opcode, payloadJson)); override fun close() = p.close() } }; val path = Paths.get(c); if (!Files.exists(path)) continue; val ch = runCatching { SocketChannel.open(StandardProtocolFamily.UNIX).apply { connect(UnixDomainSocketAddress.of(path)) } }.getOrNull() ?: continue; return object : DiscordIpcTransport { override fun writePacket(opcode: Int, payloadJson: String) { val buf = ByteBuffer.wrap(encodePacket(opcode, payloadJson)); while (buf.hasRemaining()) ch.write(buf) }; override fun close() = ch.close() } }; return null }
    }
}

enum class DesktopBackupProblem { NOT_A_BACKUP, DAMAGED, NEWER_VERSION }
class DesktopBackupException(val problem: DesktopBackupProblem) : Exception(problem.name)
data class DesktopBackupSummary(val likedSongs: Int, val playlists: Int, val plays: Int)
data class DesktopBackupImport(val data: DesktopAppData, val summary: DesktopBackupSummary)
data class DesktopAppData(val likedTracks: List<Track> = emptyList(), val likedAtMs: Map<String, Long> = emptyMap(), val savedAlbums: List<Album> = emptyList(), val savedArtists: List<Artist> = emptyList(), val playlists: List<UserPlaylist> = emptyList(), val recentSearches: List<String> = emptyList(), val playHistory: List<Listen> = emptyList(), val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK), val transliterationEnabled: Boolean = true, val languageCode: String = DesktopLanguage.ENGLISH.code, val volume: Float = 0.85f, val savedQueue: SavedQueue? = null, val autoEqProfile: AutoEqProfile = AutoEqProfile.OFF, val sponsorBlockEnabled: Boolean = true, val discordRpcEnabled: Boolean = false) { val likedTrackIds: Set<String> get() = likedTracks.mapTo(LinkedHashSet()) { it.id } }

class DesktopStore(val configDir: Path = defaultConfigDir(), private val clock: () -> Long = System::currentTimeMillis) {
    val stateFile: Path = configDir.resolve(STATE_FILE_NAME)
    fun load() = if (!Files.exists(stateFile)) DesktopAppData() else try { parseStateJson(Files.readString(stateFile, StandardCharsets.UTF_8)) } catch (_: IOException) { DesktopAppData() }
    fun save(data: DesktopAppData) { Files.createDirectories(configDir); val tmp = configDir.resolve("$STATE_FILE_NAME.tmp"); Files.writeString(tmp, encodeJson(data, false), StandardCharsets.UTF_8); try { Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) } catch (_: IOException) { Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING) } }
    fun exportBackup(data: DesktopAppData, appVersion: String = APP_VERSION) = encodeJson(data, true, appVersion) to DesktopBackupSummary(data.likedTracks.size, data.playlists.size, data.playHistory.size)
    fun exportBackupToFile(target: Path, data: DesktopAppData): DesktopBackupSummary { target.parent?.let(Files::createDirectories); return exportBackup(data).let { (t, s) -> Files.writeString(target, t, StandardCharsets.UTF_8); s } }
    fun importBackupFromFile(source: Path, current: DesktopAppData = DesktopAppData()) = importBackup(Files.readString(source, StandardCharsets.UTF_8), current)
    fun importBackup(jsonText: String, current: DesktopAppData = DesktopAppData()): DesktopBackupImport {
        val root = try { JsonParser.`object`().from(jsonText) } catch (_: JsonParserException) { throw DesktopBackupException(if (jsonText.contains("\"$BACKUP_FORMAT\"")) DesktopBackupProblem.DAMAGED else DesktopBackupProblem.NOT_A_BACKUP) }
        if (root["format"] != BACKUP_FORMAT) throw DesktopBackupException(DesktopBackupProblem.NOT_A_BACKUP)
        val v = (root["schemaVersion"] as? Number)?.toInt() ?: damaged(); when { v > BACKUP_SCHEMA_VERSION -> throw DesktopBackupException(DesktopBackupProblem.NEWER_VERSION); v < 1 -> damaged() }
        val e = parseEntities(root, true, "liked", "history", "playedAt"); val sMap = (root["settings"] as? JsonObject ?: damaged()).entries.associate { (k, u) -> k to (u as? String ?: damaged()) }; val dec = decodeSettingsMap(sMap)
        val out = current.copy(likedTracks = e.liked.map { it.first }, likedAtMs = e.liked.associate { it.first.id to it.second }, savedAlbums = e.albums, savedArtists = e.artists, playlists = e.playlists, playHistory = e.history, recentSearches = dec.recentSearches.ifEmpty { current.recentSearches }, settings = dec, transliterationEnabled = sMap[KEY_TRANSLIT]?.toBooleanStrictOrNull() ?: current.transliterationEnabled, languageCode = sMap[KEY_LANG]?.takeIf(String::isNotBlank) ?: current.languageCode, autoEqProfile = enumByName(sMap[KEY_AUTOEQ], AutoEqProfile.entries, current.autoEqProfile), sponsorBlockEnabled = sMap[KEY_SPONSORBLOCK]?.toBooleanStrictOrNull() ?: current.sponsorBlockEnabled, discordRpcEnabled = sMap[KEY_DISCORD_RPC]?.toBooleanStrictOrNull() ?: current.discordRpcEnabled)
        return DesktopBackupImport(out, DesktopBackupSummary(out.likedTracks.size, out.playlists.size, out.playHistory.size))
    }
    private fun encodeJson(d: DesktopAppData, backup: Boolean, appVersion: String = APP_VERSION): String {
        val now = clock(); val hist = if (backup) d.playHistory else d.playHistory.takeLast(2_000)
        val settingsObj = JsonObject().apply { encodeSettingsMap(d.settings, d.recentSearches).forEach(::put); if (backup) { put(KEY_TRANSLIT, d.transliterationEnabled.toString()); put(KEY_LANG, d.languageCode); put(KEY_AUTOEQ, d.autoEqProfile.name); put(KEY_SPONSORBLOCK, d.sponsorBlockEnabled.toString()); put(KEY_DISCORD_RPC, d.discordRpcEnabled.toString()) } }
        return JsonWriter.string(
            if (backup) {
                jsonObj("format" to BACKUP_FORMAT, "schemaVersion" to BACKUP_SCHEMA_VERSION, "appVersion" to appVersion, "createdAt" to now, "liked" to d.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (d.likedAtMs[it.id] ?: now)) }, "savedAlbums" to d.savedAlbums.toJsonArray { it.toJson(now) }, "savedArtists" to d.savedArtists.toJsonArray { it.toJson(now) }, "playlists" to d.playlists.toJsonArray { pl -> jsonObj("name" to pl.name, "createdAt" to now, "updatedAt" to now, "songs" to pl.tracks.toJsonArray { jsonObj("track" to it.toJson(), "addedAt" to now) }) }, "history" to hist.toJsonArray { jsonObj("track" to it.track.toJson(), "playedAt" to it.startedAtMs, "listenedMs" to it.listenedMs) }, "songVolume" to JsonArray(), "lyricsSource" to JsonArray(), "settings" to settingsObj)
            } else {
                jsonObj("version" to 1, "transliterationEnabled" to d.transliterationEnabled, "languageCode" to d.languageCode, "volume" to d.volume.toDouble(), "autoEqProfile" to d.autoEqProfile.name, "sponsorBlockEnabled" to d.sponsorBlockEnabled, "discordRpcEnabled" to d.discordRpcEnabled, "likedTracks" to d.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (d.likedAtMs[it.id] ?: 0L)) }, "savedAlbums" to d.savedAlbums.toJsonArray { it.toJson() }, "savedArtists" to d.savedArtists.toJsonArray { it.toJson() }, "playlists" to d.playlists.toJsonArray { pl -> jsonObj("id" to pl.id, "name" to pl.name, "tracks" to pl.tracks.toJsonArray { it.toJson() }) }, "recentSearches" to d.recentSearches.take(20).toJsonArray { it }, "playHistory" to hist.toJsonArray { jsonObj("track" to it.track.toJson(), "startedAtMs" to it.startedAtMs, "listenedMs" to it.listenedMs) }, "settings" to settingsObj, "savedQueue" to d.savedQueue?.let { q -> jsonObj("currentIndex" to q.currentIndex, "positionMs" to q.positionMs, "repeatMode" to q.repeatMode.name, "tracks" to q.tracks.toJsonArray { it.toJson() }, "unshuffledOrder" to q.unshuffledOrder?.toJsonArray { it }) })
            },
        )
    }
    private fun parseStateJson(text: String): DesktopAppData {
        val root = try { JsonParser.`object`().from(text) } catch (_: JsonParserException) { return DesktopAppData() }
        val e = parseEntities(root, false, "likedTracks", "playHistory", "startedAtMs"); val recent = root.optArr("recentSearches").mapNotNull { it as? String }.filter(String::isNotBlank).distinct().take(20)
        val settings = decodeSettingsMap((root["settings"] as? JsonObject)?.entries?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap().orEmpty()).let { if (recent.isNotEmpty()) it.copy(recentSearches = recent) else it }
        val sq = (root["savedQueue"] as? JsonObject)?.let { q -> q.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }.takeIf { it.isNotEmpty() }?.let { tracks -> SavedQueue(tracks, ((q["currentIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, tracks.lastIndex), ((q["positionMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L), enumByName(q["repeatMode"] as? String, RepeatMode.entries, RepeatMode.OFF), (q["unshuffledOrder"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.size == tracks.size }) } }
        return DesktopAppData(e.liked.map { it.first }, e.liked.associate { it.first.id to it.second }, e.albums, e.artists, e.playlists, recent.ifEmpty { settings.recentSearches }, e.history, settings, root["transliterationEnabled"] as? Boolean ?: true, root.optStr("languageCode") ?: DesktopLanguage.ENGLISH.code, ((root["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f), sq, enumByName(root.optStr("autoEqProfile"), AutoEqProfile.entries, AutoEqProfile.OFF), root["sponsorBlockEnabled"] as? Boolean ?: true, root["discordRpcEnabled"] as? Boolean ?: false)
    }
    private data class ParsedEntities(val liked: List<Pair<Track, Long>>, val albums: List<Album>, val artists: List<Artist>, val playlists: List<UserPlaylist>, val history: List<Listen>)
    private fun parseEntities(root: JsonObject, strict: Boolean, likedKey: String, historyKey: String, playedAtKey: String): ParsedEntities {
        fun <T> list(k: String, map: (Int, JsonObject) -> T?) = (if (strict) root.reqArr(k) else root.optArr(k)).mapIndexedNotNull { i, item -> map(i, (item as? JsonObject) ?: if (strict) damaged() else return@mapIndexedNotNull null) }
        val liked = list(likedKey) { _, o -> ((o["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@list null) to o.nonNegLong("likedAt", strict) }.distinctBy { it.first.id }
        val albums = list("savedAlbums") { _, o -> val id = o.optStr("id") ?: if (strict) damaged() else return@list null; val t = o.optStr("title") ?: if (strict) damaged() else return@list null; Album(id, t, (o["artist"] as? String).reqOr(strict, ""), (o["year"] as? Number)?.toInt(), Artwork(o.artworkColors(strict), o.optStr("artworkUrl")), emptyList(), o.optStr("artistId")) }.distinctBy { it.id }
        val artists = list("savedArtists") { _, o -> val id = o.optStr("id") ?: if (strict) damaged() else return@list null; val n = o.optStr("name") ?: if (strict) damaged() else return@list null; Artist(id, n, Artwork(o.artworkColors(strict), o.optStr("artworkUrl"))) }.distinctBy { it.id }
        val playlists = list("playlists") { i, o -> val n = o.optStr("name") ?: if (strict) damaged() else return@list null; val id = if (strict) (i + 1).toLong() else (o["id"] as? Number)?.toLong() ?: (i + 1).toLong(); val ts = if (strict) o.reqArr("songs").map { ((it as? JsonObject ?: damaged())["track"] as? JsonObject ?: damaged()).toTrack(true)!! } else o.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }; UserPlaylist(id, n, ts) }
        val history = list(historyKey) { _, o -> Listen((o["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@list null, o.nonNegLong(playedAtKey, strict), (o["listenedMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L) }
        return ParsedEntities(liked, albums, artists, playlists, history)
    }
    companion object {
        const val APP_VERSION = "8.1.0"; const val BACKUP_FORMAT = "sitara-backup"; const val BACKUP_SCHEMA_VERSION = 2; const val STATE_FILE_NAME = "sitara-desktop-state.json"
        private const val KEY_TRANSLIT = "desktop_transliteration"; private const val KEY_LANG = "desktop_language"; private const val KEY_AUTOEQ = "auto_eq_profile"; private const val KEY_SPONSORBLOCK = "sponsor_block_enabled"; private const val KEY_DISCORD_RPC = "discord_rpc_enabled"
        fun defaultConfigDir(osName: String = System.getProperty("os.name").orEmpty(), userHome: String = System.getProperty("user.home").orEmpty(), env: Map<String, String> = System.getenv()): Path = when { osName.contains("mac", true) -> Paths.get(userHome, "Library", "Application Support", "Sitara"); osName.contains("win", true) -> env["APPDATA"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "Sitara") } ?: Paths.get(userHome, "AppData", "Roaming", "Sitara"); else -> env["XDG_CONFIG_HOME"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "sitara") } ?: Paths.get(userHome, ".config", "sitara") }
    }
}

private fun damaged(): Nothing = throw DesktopBackupException(DesktopBackupProblem.DAMAGED)
private fun <T> T?.reqOr(strict: Boolean, fallback: T) = this ?: if (strict) damaged() else fallback
private fun Track.toJson() = jsonObj("id" to id, "title" to title, "artist" to artist, "album" to album, "durationMs" to durationMs, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "explicit" to explicit, "artistId" to artistId)
private fun Album.toJson(savedAt: Long? = null) = jsonObj("id" to id, "title" to title, "artist" to artist, "year" to year, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "artistId" to artistId, "savedAt" to savedAt)
private fun Artist.toJson(savedAt: Long? = null) = jsonObj("id" to id, "name" to name, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "savedAt" to savedAt)
private fun JsonObject.optArr(k: String): List<Any?> = (this[k] as? JsonArray).orEmpty(); private fun JsonObject.optStr(k: String) = (this[k] as? String)?.takeIf(String::isNotBlank); private fun JsonObject.reqArr(k: String) = this[k] as? JsonArray ?: damaged(); private fun JsonObject.nonNegLong(k: String, strict: Boolean) = (this[k] as? Number)?.toLong()?.takeIf { it >= 0L }.reqOr(strict, 0L)
private fun JsonObject.artworkColors(strict: Boolean): List<Int> = if (strict) reqArr("artworkColors").takeIf { it.isNotEmpty() }?.map { (it as? Number)?.toInt() ?: damaged() } ?: damaged() else (this["artworkColors"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.isNotEmpty() } ?: listOf(0xFFF5B841.toInt(), 0xFF090A0D.toInt())
private fun JsonObject.toTrack(strict: Boolean) = (optStr("id") ?: if (strict) damaged() else null)?.let { id -> (optStr("title") ?: if (strict) damaged() else null)?.let { title -> Track(id, title, (this["artist"] as? String).reqOr(strict, ""), (this["album"] as? String).reqOr(strict, ""), nonNegLong("durationMs", strict), Artwork(artworkColors(strict), optStr("artworkUrl")), (this["explicit"] as? Boolean).reqOr(strict, false), optStr("artistId")) } }
private fun <E : Enum<E>> enumByName(name: String?, entries: List<E>, fallback: E) = entries.firstOrNull { it.name == name } ?: fallback
private fun encodeSettingsMap(s: SitaraSettings, recent: List<String>) = mapOf("dark_mode" to s.darkMode.name, "pure_black" to s.pureBlack.toString(), "dynamic_color" to s.dynamicColor.toString(), "accent" to s.accent.name, "artwork_colors_across_app" to s.artworkColorsAcrossApp.toString(), "surface_tone" to s.surfaceTone.name, "reduced_motion" to s.reducedMotion.toString(), "crossfade_seconds" to s.crossfadeSeconds.toString(), "normalisation" to s.normalisation.toString(), "target_lufs" to s.targetLufs.toString(), "download_wifi_only" to s.downloadOnWifiOnly.toString(), "download_cap" to s.downloadCap.name, "download_liked_songs" to s.downloadLikedSongs.toString(), "skip_silence" to s.skipSilence.toString(), "automix" to s.automix.toString(), "equaliser_on" to s.equaliser.enabled.toString(), "equaliser_bands" to s.equaliser.bandsDb.joinToString(","), "equaliser_preamp" to s.equaliser.preampDb.toString(), "equaliser_system" to s.equaliser.useSystem.toString(), "equaliser_spatial_width" to s.equaliser.spatialWidth.toString(), "equaliser_bass_warmth" to s.equaliser.bassWarmth.toString(), "search_filter" to s.searchFilter.name, "recent_searches" to recent.joinToString("\n"), "library_layout" to s.libraryLayout.name, "library_sort" to s.librarySort.name, "pause_listening_history" to s.pauseListeningHistory.toString(), "wifi_quality" to s.wifiQuality.name, "mobile_quality" to s.mobileQuality.name, "translation_language" to s.translationLanguage.orEmpty(), "lyrics_offset_ms" to s.lyricsOffsetMs.toString(), "ambient_canvas" to s.ambientCanvas.toString(), "waveform_scrubber" to s.waveformScrubber.toString(), "show_transliteration" to s.showTransliteration.toString(), "pure_bypass" to s.pureBypass.toString(), "surface_material" to s.surfaceMaterial.name, "ambient_intensity" to s.ambientIntensity.toString(), "vocal_cut" to s.vocalCut.toString(), "crossfeed" to s.crossfeed.name)
private fun decodeSettingsMap(map: Map<String, String>): SitaraSettings {
    val d = SitaraSettings(darkMode = DarkMode.DARK)
    val g = EqualiserSettings.MAX_GAIN_DB
    fun b(k: String, def: Boolean) = map[k]?.toBooleanStrictOrNull() ?: def
    fun <E : Enum<E>> en(k: String, e: List<E>, def: E) = enumByName(map[k], e, def)
    fun u(k: String, def: Float) = map[k]?.toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: def
    fun i(k: String, r: IntRange, def: Int) = map[k]?.toIntOrNull()?.coerceIn(r.first, r.last) ?: def
    val bands = map["equaliser_bands"]?.split(',')?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-g, g) }?.takeIf { it.size == EqualiserSettings.BAND_COUNT } ?: d.equaliser.bandsDb
    return SitaraSettings(en("dark_mode", DarkMode.entries, d.darkMode), b("pure_black", d.pureBlack), b("dynamic_color", d.dynamicColor), en("accent", AccentColor.entries, d.accent), b("artwork_colors_across_app", d.artworkColorsAcrossApp), en("surface_tone", SurfaceTone.entries, d.surfaceTone), b("reduced_motion", d.reducedMotion), i("crossfade_seconds", 0..SitaraSettings.MAX_CROSSFADE_SECONDS, d.crossfadeSeconds), b("normalisation", d.normalisation), map["target_lufs"]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs, b("download_wifi_only", d.downloadOnWifiOnly), en("download_cap", DownloadCap.entries, d.downloadCap), b("download_liked_songs", d.downloadLikedSongs), b("skip_silence", d.skipSilence), b("automix", d.automix), EqualiserSettings(b("equaliser_on", d.equaliser.enabled), bands, i("equaliser_preamp", -g..g, d.equaliser.preampDb), b("equaliser_system", d.equaliser.useSystem), u("equaliser_spatial_width", d.equaliser.spatialWidth), u("equaliser_bass_warmth", d.equaliser.bassWarmth)), en("search_filter", SearchFilter.entries, d.searchFilter), map["recent_searches"]?.lines()?.filter(String::isNotBlank) ?: d.recentSearches, en("library_layout", LibraryLayout.entries, d.libraryLayout), en("library_sort", LibrarySort.entries, d.librarySort), b("pause_listening_history", d.pauseListeningHistory), en("wifi_quality", AudioQuality.entries, d.wifiQuality), en("mobile_quality", AudioQuality.entries, d.mobileQuality), map["translation_language"]?.takeIf(String::isNotBlank), map["lyrics_offset_ms"]?.toLongOrNull()?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS) ?: d.lyricsOffsetMs, b("ambient_canvas", d.ambientCanvas), b("waveform_scrubber", d.waveformScrubber), b("show_transliteration", d.showTransliteration), false, b("pure_bypass", d.pureBypass), en("surface_material", SurfaceMaterial.entries, d.surfaceMaterial), u("ambient_intensity", d.ambientIntensity), u("vocal_cut", d.vocalCut), en("crossfeed", CrossfeedMode.entries, d.crossfeed))
}

enum class DesktopDestination { HOME, SEARCH, LIBRARY, PLAYLISTS, EQUALIZER, SETTINGS }
enum class RightPanelTab { LYRICS, QUEUE, VISUALIZER }
enum class LibrarySection { LIKED, ALBUMS, ARTISTS, PLAYLISTS, STATS }
enum class ResolverStatus(val label: String) { CONNECTING("Connecting…"), LIVE_YOUTUBE("YouTube Music Live"), OFFLINE_DEMO("Offline Studio Catalog") }
data class DesktopQueueEntry(val uid: Long, val track: Track, val fromRadio: Boolean = false)

data class DesktopQueue(val entries: List<DesktopQueueEntry> = emptyList(), val currentIndex: Int = -1, val repeatMode: RepeatMode = RepeatMode.OFF, val shuffled: Boolean = false, val originalOrder: List<DesktopQueueEntry> = emptyList(), val nextUid: Long = 1L) {
    val currentEntry get() = entries.getOrNull(currentIndex); val currentTrack get() = currentEntry?.track; val tracks get() = entries.map { it.track }; val upNextEntries get() = if (currentIndex < 0) entries else entries.drop(currentIndex + 1)
    private fun part(l: List<DesktopQueueEntry>, r: Random) = l.partition { it.fromRadio }.let { (a, o) -> o.shuffled(r) + a.shuffled(r) }
    private fun List<DesktopQueueEntry>.ins(after: Int, e: DesktopQueueEntry, radio: Boolean) = toMutableList().apply { val tail = if (after < 0) 0 else drop(after + 1).takeLastWhile { it.fromRadio }.size; add(if (radio) size else size - tail, e) }
    fun setTracks(tracks: List<Track>, startIndex: Int = 0) = if (tracks.isEmpty()) copy(entries = emptyList(), currentIndex = -1, shuffled = false, originalOrder = emptyList()) else tracks.mapIndexed { i, t -> DesktopQueueEntry(nextUid + i, t) }.let { copy(entries = it, currentIndex = startIndex.coerceIn(0, it.lastIndex), shuffled = false, originalOrder = emptyList(), nextUid = nextUid + it.size) }
    fun addLast(track: Track, fromRadio: Boolean = false) = DesktopQueueEntry(nextUid, track, fromRadio).let { e -> copy(entries = entries.ins(currentIndex, e, fromRadio), currentIndex = currentIndex.coerceAtLeast(0), originalOrder = if (shuffled) originalOrder.ins(-1, e, fromRadio) else originalOrder, nextUid = nextUid + 1) }
    fun addNext(track: Track): DesktopQueue { if (currentIndex < 0) return addLast(track); val e = DesktopQueueEntry(nextUid, track); val orig = if (shuffled) originalOrder.toMutableList().apply { add(originalOrder.indexOfFirst { it.uid == currentEntry?.uid }.let { if (it < 0) size else it + 1 }, e) } else originalOrder; return copy(entries = entries.toMutableList().apply { add(currentIndex + 1, e) }, originalOrder = orig, nextUid = nextUid + 1) }
    fun toggleShuffle(random: Random = Random.Default): DesktopQueue { val now = currentEntry ?: return this; if (shuffled) { val r = originalOrder.ifEmpty { entries }; return copy(entries = r, currentIndex = r.indexOfFirst { it.uid == now.uid }.coerceAtLeast(0), shuffled = false, originalOrder = emptyList()) }; return copy(entries = listOf(now) + part(entries.filterIndexed { i, _ -> i != currentIndex }, random), currentIndex = 0, shuffled = true, originalOrder = entries) }
    fun shuffleUpNext(random: Random = Random.Default) = if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) this else copy(entries = entries.take(currentIndex + 1) + part(entries.drop(currentIndex + 1), random), shuffled = true, originalOrder = if (shuffled) originalOrder else entries)
    fun sortUpNextHarmonically(): DesktopQueue { if (currentIndex < 0 || currentIndex >= entries.lastIndex - 1) return this; val pool = entries.drop(currentIndex + 1).toMutableList(); val out = ArrayList<DesktopQueueEntry>(pool.size); var a = entries[currentIndex].track.id.hashCode(); while (pool.isNotEmpty()) { val ak = DesktopAutoMixMath.camelotForSeed(a); val ab = DesktopAutoMixMath.estimateBpm(a); val bi = pool.indices.minByOrNull { i -> pool[i].track.id.hashCode().let { s -> DesktopAutoMixMath.harmonicDistance(ak, DesktopAutoMixMath.camelotForSeed(s)) * 100 + abs(ab - DesktopAutoMixMath.estimateBpm(s)) } } ?: 0; a = pool.removeAt(bi).also(out::add).track.id.hashCode() }; return copy(entries = entries.take(currentIndex + 1) + out, shuffled = false, originalOrder = emptyList()) }
    fun dedupeUpNext(): Pair<DesktopQueue, Int> { if (currentIndex < 0) return this to 0; val seen = HashSet<String>().apply { currentTrack?.id?.let(::add) }; val kept = ArrayList<DesktopQueueEntry>(entries.size); val rem = HashSet<Long>(); entries.forEachIndexed { i, e -> if (i <= currentIndex || seen.add(e.track.id)) kept += e else rem += e.uid }; return if (rem.isEmpty()) this to 0 else copy(entries = kept, originalOrder = originalOrder.filterNot { it.uid in rem }) to rem.size }
    fun move(from: Int, to: Int) = if (from !in entries.indices || to !in entries.indices || from == to) this else copy(entries = entries.toMutableList().apply { add(to, removeAt(from)) }, currentIndex = when { currentIndex == from -> to; from < currentIndex && to >= currentIndex -> currentIndex - 1; from > currentIndex && to <= currentIndex -> currentIndex + 1; else -> currentIndex })
    fun removeAt(index: Int): DesktopQueue { if (index !in entries.indices) return this; val rem = entries[index]; val l = entries.toMutableList().apply { removeAt(index) }; return copy(entries = l, currentIndex = when { l.isEmpty() -> -1; index < currentIndex -> currentIndex - 1; index == currentIndex -> currentIndex.coerceAtMost(l.lastIndex); else -> currentIndex }, originalOrder = originalOrder.filterNot { it.uid == rem.uid }) }
    fun next(automatic: Boolean) = when { entries.isEmpty() -> this to false; automatic && repeatMode == RepeatMode.ONE -> this to true; currentIndex < entries.lastIndex -> copy(currentIndex = currentIndex + 1) to true; repeatMode == RepeatMode.ALL -> copy(currentIndex = 0) to true; else -> this to false }
    fun previous() = when { entries.isEmpty() -> this; currentIndex > 0 -> copy(currentIndex = currentIndex - 1); repeatMode == RepeatMode.ALL -> copy(currentIndex = entries.lastIndex); else -> copy(currentIndex = 0) }
    fun jumpTo(index: Int) = if (index in entries.indices) copy(currentIndex = index) else this
    fun toSavedQueue(positionMs: Long): SavedQueue? = if (entries.isEmpty() || currentIndex < 0) null else SavedQueue(tracks, currentIndex, positionMs, repeatMode, if (shuffled && originalOrder.size == entries.size) entries.withIndex().associate { (i, e) -> e.uid to i }.let { m -> originalOrder.mapNotNull { m[it.uid] }.takeIf { it.size == entries.size } } else null)
}

data class DesktopCollectionView(val title: String, val subtitle: String, val artwork: Artwork, val tracks: List<Track>)
enum class CommandCategory(val label: String) { ACTION("Action"), TRACK("Song"), ALBUM("Album"), ARTIST("Artist"), PLAYLIST("Playlist") }
data class CommandPaletteEntry(val id: String, val title: String, val subtitle: String, val category: CommandCategory, val shortcutHint: String? = null, val action: CommandAction)
sealed interface CommandAction {
    data class PlayTrack(val track: Track) : CommandAction; data class OpenAlbum(val album: Album) : CommandAction; data class SearchArtist(val artist: Artist) : CommandAction
    data class OpenPlaylist(val playlistId: Long) : CommandAction; data class OpenCuratedPlaylist(val playlist: Playlist) : CommandAction; data class Navigate(val destination: DesktopDestination) : CommandAction; data class ApplyPalette(val palette: Palette) : CommandAction; data class Run(val id: String, val block: DesktopController.() -> Unit) : CommandAction
}
data class DesktopMixTransition(val outgoingTitle: String, val incomingTitle: String, val blend: AutomixBlend, val progress: Float, val outgoingGain: Float, val incomingGain: Float, val remainingMs: Long, val fromCamelot: String = "8A", val toCamelot: String = "9A")
private val EMPTY_STATS = ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })

data class DesktopUiState(
    val destination: DesktopDestination = DesktopDestination.HOME, val librarySection: LibrarySection = LibrarySection.LIKED, val rightPanelTab: RightPanelTab = RightPanelTab.LYRICS, val isRightPanelOpen: Boolean = true,
    val isCinemaStageOpen: Boolean = false, val isTvModeOpen: Boolean = false, val isSignalPathOpen: Boolean = false, val isPosterStudioOpen: Boolean = false, val isCommandPaletteOpen: Boolean = false,
    val commandQuery: String = "", val commandResults: List<CommandPaletteEntry> = emptyList(), val resolverStatus: ResolverStatus = ResolverStatus.CONNECTING, val backendKind: AudioBackendKind = AudioBackendKind.SIMULATION,
    val streamFormat: StreamFormat? = null, val signalPath: AudioSignalPath = DesktopSignalPathBuilder.build(null, AudioBackendKind.SIMULATION, SitaraSettings(darkMode = DarkMode.DARK), PlaybackTuning()),
    val mixTransition: DesktopMixTransition? = null, val currentCamelotKey: String? = null, val loopRange: LoopRange? = null, val pendingLoopStartMs: Long? = null,
    val homePage: HomePage = HomePage(emptyList(), emptyList(), null), val moodSections: List<MoodSection> = emptyList(), val selectedMoodChip: MoodChip? = null, val homeLoading: Boolean = true,
    val catalogTracks: List<Track> = emptyList(), val catalogAlbums: List<Album> = emptyList(), val catalogArtists: List<Artist> = emptyList(), val catalogPlaylists: List<Playlist> = emptyList(),
    val openCollection: DesktopCollectionView? = null, val searchQuery: String = "", val searchFilter: SearchFilter = SearchFilter.SONGS, val searchLoading: Boolean = false,
    val localSearchResults: SearchResults = SearchResults.empty(), val remoteSearchResults: SearchResults = SearchResults.empty(), val recentSearches: List<String> = emptyList(),
    val queue: DesktopQueue = DesktopQueue(), val isPlaying: Boolean = false, val positionMs: Long = 0L, val durationMs: Long = 0L, val volume: Float = 0.85f, val muted: Boolean = false,
    val tuning: PlaybackTuning = PlaybackTuning(), val lyrics: Lyrics = Lyrics.Empty, val lyricsMatches: List<LyricsMatch> = emptyList(), val lyricsLoading: Boolean = false,
    val transliterationEnabled: Boolean = true, val transliteratedLines: Map<Int, String> = emptyMap(), val likedTracks: List<Track> = emptyList(), val savedAlbums: List<Album> = emptyList(),
    val savedArtists: List<Artist> = emptyList(), val userPlaylists: List<UserPlaylist> = emptyList(), val selectedPlaylistId: Long? = null, val playHistory: List<Listen> = emptyList(),
    val statsRange: StatsRange = StatsRange.ALL_TIME, val listeningStats: ListeningStats = EMPTY_STATS, val sonicDna: SonicDna = computeSonicDna(EMPTY_STATS), val sleepTimerRemainingSeconds: Int? = null,
    val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK), val language: DesktopLanguage = DesktopLanguage.ENGLISH, val statusBanner: String? = null,
    val autoEqProfile: AutoEqProfile = AutoEqProfile.OFF, val sponsorBlockEnabled: Boolean = true, val discordRpcEnabled: Boolean = false, val sponsorSegments: List<SponsorBlockSegment> = emptyList(), val lufsEstimate: Float = -16.2f, val headroomDb: Float = 6.8f,
) { val currentTrack get() = queue.currentTrack; val activePalette get() = Palette.of(settings.accent, settings.surfaceTone); val likedTrackIds: Set<String> by lazy { likedTracks.mapTo(LinkedHashSet()) { it.id } } }

class DesktopController(
    private val scope: CoroutineScope, private val store: DesktopStore = DesktopStore(), val audioBackend: DesktopAudioBackend = DesktopAudioBridge.create(scope),
    private val homeFeedSource: HomeFeedSource? = null, private val searchSource: SearchSource? = null, private val moodsSource: MoodsSource? = null,
    private val browseSource: BrowseSource? = null, private val radioSource: RadioSource? = null, private val streamResolver: StreamResolver? = null,
    lyricsProviders: List<LyricsProvider>? = null, private val fallbackSource: FakeMusicSource = FakeMusicSource(), private val clock: () -> Long = System::currentTimeMillis,
    private val zoneId: ZoneId = ZoneId.systemDefault(), private val sponsorBlockClient: DesktopSponsorBlockClient = DesktopSponsorBlockClient(), private val discordRpc: DesktopDiscordRpc? = DesktopDiscordRpc(),
) {
    private val lyricsChoices = ConcurrentHashMap<String, String>()
    private val lyricsSources = LyricsSources(lyricsProviders ?: listOf(fallbackSource), object : LyricsChoices { override suspend fun get(trackId: String) = lyricsChoices[trackId]; override suspend fun put(trackId: String, providerId: String) { lyricsChoices[trackId] = providerId } })
    private val _state = MutableStateFlow(DesktopUiState(backendKind = audioBackend.kind)); val state = _state.asStateFlow(); val spectrum get() = audioBackend.spectrum
    private var likedAtMs: MutableMap<String, Long> = LinkedHashMap(); private var nextPlaylistId = 1L; private val jobs = ConcurrentHashMap<String, Job>()
    private var playStartMs = 0L; private var handoverTrackId: String? = null; private val skippedSponsorKeys = ConcurrentHashMap.newKeySet<String>(); private var lastRpcKey = ""

    init { applyAppData(store.load(), true); observeAudio(); bootstrapCatalog() }

    private fun launchSingle(key: String, block: suspend CoroutineScope.() -> Unit) { jobs.remove(key)?.cancel(); jobs[key] = scope.launch(block = block) }
    private fun camelotFor(t: Track?) = t?.let { DesktopAutoMixMath.camelotForSeed(it.id.hashCode()) }
    private fun DesktopUiState.withSignalPath(format: StreamFormat? = streamFormat, backend: AudioBackendKind = backendKind, cfg: SitaraSettings = settings, tune: PlaybackTuning = tuning, blending: Boolean = mixTransition != null, camelot: String? = currentCamelotKey ?: camelotFor(currentTrack), autoEq: AutoEqProfile = autoEqProfile) = DesktopSignalPathBuilder.build(format, backend, cfg, tune, blending, camelot, autoEq = autoEq)
    private fun DesktopUiState.withStats(history: List<Listen> = playHistory, range: StatsRange = statsRange, eq: EqualiserSettings = settings.equaliser) = computeStats(history, range).let { s -> copy(playHistory = history, statsRange = range, listeningStats = s, sonicDna = computeSonicDna(s, eq)) }

    private fun applyAppData(d: DesktopAppData, restore: Boolean) {
        likedAtMs = d.likedAtMs.toMutableMap(); nextPlaylistId = (d.playlists.maxOfOrNull { it.id } ?: 0L) + 1L
        if (restore) audioBackend.setVolume(d.volume); audioBackend.setEqualiser(d.settings.equaliser); audioBackend.setAutoEqProfile(d.autoEqProfile); audioBackend.setPureBypass(d.settings.pureBypass); audioBackend.setVocalCut(d.settings.vocalCut); audioBackend.setCrossfeed(d.settings.crossfeed)
        val rq = if (restore) d.savedQueue?.let { s -> val b = DesktopQueue(repeatMode = s.repeatMode).setTracks(s.tracks, s.currentIndex); val o = s.unshuffledOrder; if (o != null && o.size == b.entries.size && o.all { it in b.entries.indices }) b.copy(shuffled = true, originalOrder = o.map { b.entries[it] }) else b } ?: DesktopQueue() else null
        _state.update { c -> val q = rq ?: c.queue; val key = camelotFor(q.currentTrack); c.withStats(d.playHistory, if (restore) StatsRange.ALL_TIME else c.statsRange, d.settings.equaliser).copy(likedTracks = d.likedTracks, savedAlbums = d.savedAlbums, savedArtists = d.savedArtists, userPlaylists = d.playlists, selectedPlaylistId = d.playlists.firstOrNull()?.id, recentSearches = d.recentSearches, settings = d.settings, autoEqProfile = d.autoEqProfile, sponsorBlockEnabled = d.sponsorBlockEnabled, discordRpcEnabled = d.discordRpcEnabled, currentCamelotKey = key, signalPath = c.withSignalPath(backend = audioBackend.kind, cfg = d.settings, blending = if (restore) false else c.mixTransition != null, camelot = key, autoEq = d.autoEqProfile), transliterationEnabled = d.transliterationEnabled, language = DesktopLanguage.fromCode(d.languageCode), volume = if (restore) d.volume else c.volume, queue = q, positionMs = if (restore) d.savedQueue?.positionMs ?: 0L else c.positionMs, durationMs = if (restore) q.currentTrack?.durationMs ?: 0L else c.durationMs, searchFilter = if (restore) d.settings.searchFilter else c.searchFilter) }
        if (restore) rq?.currentTrack?.let { loadLyrics(it); loadSponsorSegments(it) }
    }

    private fun observeAudio() {
        scope.launch { audioBackend.telemetry.collect { t -> val cur = _state.value; val loop = cur.loopRange; if (t.isPlaying && loop != null && t.positionMs >= loop.endMs) { audioBackend.seekTo(loop.startMs); return@collect }; if (t.isPlaying && cur.sponsorBlockEnabled && cur.sponsorSegments.isNotEmpty()) SponsorBlockParser.findSkipSegment(cur.sponsorSegments, t.positionMs, skippedSponsorKeys)?.let { seg -> skippedSponsorKeys += SponsorBlockParser.segmentKey(seg); audioBackend.seekTo(seg.endMs); showBanner("Skipped ${seg.category} · SponsorBlock"); return@collect }; val (lufs, headroom) = DesktopAudioFilterBuilder.estimateLufsAndHeadroom(cur.settings.equaliser, cur.autoEqProfile, cur.settings.pureBypass, spectrum.value, t.isPlaying); _state.update { c -> c.copy(isPlaying = t.isPlaying, positionMs = t.positionMs, durationMs = if (t.durationMs > 0L) t.durationMs else c.durationMs, volume = t.volume, muted = t.muted, tuning = t.tuning, backendKind = t.backendKind, lufsEstimate = lufs, headroomDb = headroom, signalPath = c.withSignalPath(backend = t.backendKind, tune = t.tuning)) }; syncDiscordPresence(t.isPlaying, t.positionMs, if (t.durationMs > 0L) t.durationMs else cur.durationMs); evalAutoMix(t) } }
        scope.launch { audioBackend.onTrackEnded.collect { cancelFade(); _state.value.queue.next(true).let { (u, p) -> transitionQueue(u, shouldPlay = p, completed = true) } } }
    }

    private fun evalAutoMix(t: AudioPlaybackTelemetry) {
        val cur = _state.value; val tr = cur.currentTrack ?: return; val win = DesktopAutoMixMath.effectiveWindowMs(cur.settings.automix, cur.settings.crossfadeSeconds); val fading = jobs["crossfade"]?.isActive == true
        if (!t.isPlaying || cur.settings.pureBypass || win <= 0L) { if (cur.mixTransition != null && !fading) clearMix(); return }; if (t.durationMs <= win + 2_000L) return; val next = peekNext(cur.queue) ?: return; val rem = t.durationMs - t.positionMs
        if (rem in 1L..win) { val p = (1f - rem.toFloat() / win).coerceIn(0f, 1f); val (og, ig) = DesktopAutoMixMath.equalPowerGains(p); if (!fading) audioBackend.setCrossfadeGain(og); val blend = DesktopAutoMixMath.planBlend(tr.id.hashCode(), next.id.hashCode(), win); val fk = DesktopAutoMixMath.camelotForSeed(tr.id.hashCode()); val tk = DesktopAutoMixMath.camelotForSeed(next.id.hashCode()); updateMix(DesktopMixTransition(tr.title, next.title, blend, p, og, ig, rem, fk, tk)); if (rem <= 250L && handoverTrackId != tr.id) { handoverTrackId = tr.id; beginFadeRamp(tr, next, blend, fk, tk, (win / 2L).coerceIn(1_200L, 4_000L)) } } else if (rem > win && cur.mixTransition != null && !fading) { clearMix() }
    }

    private fun beginFadeRamp(out: Track, inc: Track, blend: AutomixBlend, fk: String, tk: String, rampMs: Long) { recordListenIfMeaningful(true); val (u, ok) = _state.value.queue.next(true); if (!ok) return; _state.update { it.copy(queue = u, currentCamelotKey = camelotFor(u.currentTrack)) }; val next = u.currentTrack ?: inc; startPlayback(next, 0L, true); launchSingle("crossfade") { val dt = (rampMs / 16).coerceAtLeast(30L); for (i in 1..16) { val p = 0.5f + 0.5f * (i / 16f); val (og, ig) = DesktopAutoMixMath.equalPowerGains(p); audioBackend.setCrossfadeGain(ig); updateMix(DesktopMixTransition(out.title, next.title, blend, p, og, ig, ((16 - i) * dt).coerceAtLeast(0L), fk, tk)); delay(dt) }; clearMix() }; persistState() }
    private fun peekNext(q: DesktopQueue) = when { q.entries.isEmpty() || q.repeatMode == RepeatMode.ONE -> null; q.currentIndex in 0 until q.entries.lastIndex -> q.entries[q.currentIndex + 1].track; q.repeatMode == RepeatMode.ALL && q.entries.size > 1 -> q.entries.first().track; else -> null }
    private fun updateMix(t: DesktopMixTransition?) = _state.update { it.copy(mixTransition = t, signalPath = it.withSignalPath(blending = t != null)) }
    private fun clearMix() { audioBackend.setCrossfadeGain(1f); if (_state.value.mixTransition != null) updateMix(null) }; private fun cancelFade() { jobs.remove("crossfade")?.cancel(); handoverTrackId = null; clearMix() }

    private fun bootstrapCatalog() = scope.launch {
        val lib = fallbackSource.library(); val fbHome = fallbackSource.home(); val fbMoods = fallbackSource.moods()
        _state.update { cur -> val q = if (cur.queue.entries.isEmpty() && lib.likedTracks.isNotEmpty()) cur.queue.setTracks(SampleCatalog.tracks, 0) else cur.queue; val key = camelotFor(q.currentTrack); cur.copy(homePage = fbHome, moodSections = fbMoods, homeLoading = homeFeedSource != null, catalogTracks = SampleCatalog.tracks, catalogAlbums = lib.albums, catalogArtists = lib.artists, catalogPlaylists = lib.playlists, likedTracks = cur.likedTracks.ifEmpty { lib.likedTracks }, savedAlbums = cur.savedAlbums.ifEmpty { lib.albums.take(3) }, savedArtists = cur.savedArtists.ifEmpty { lib.artists.take(3) }, queue = q, currentCamelotKey = key, durationMs = if (cur.durationMs == 0L) q.currentTrack?.durationMs ?: 0L else cur.durationMs, signalPath = cur.withSignalPath(camelot = key), resolverStatus = if (homeFeedSource != null) ResolverStatus.CONNECTING else ResolverStatus.OFFLINE_DEMO) }
        _state.value.currentTrack?.takeIf { _state.value.lyrics.lines.isEmpty() }?.let(::loadLyrics); refreshCmds(_state.value.commandQuery); if (homeFeedSource == null) return@launch
        try { val live = homeFeedSource.home(); val moods = runCatching { moodsSource?.moods().orEmpty() }.getOrDefault(fbMoods); val items = live.shelves.flatMap(HomeShelf::items); _state.update { it.mergeCatalog(items.mapNotNull { i -> (i as? HomeItem.Song)?.track }, items.mapNotNull { i -> (i as? HomeItem.AlbumCard)?.album }, items.mapNotNull { i -> (i as? HomeItem.ArtistCard)?.artist }, items.mapNotNull { i -> (i as? HomeItem.PlaylistCard)?.playlist }).copy(homePage = live, moodSections = moods.ifEmpty { it.moodSections }, homeLoading = false, resolverStatus = ResolverStatus.LIVE_YOUTUBE) }; refreshCmds(_state.value.commandQuery) } catch (e: CancellationException) { throw e } catch (_: Exception) { _state.update { it.copy(homeLoading = false, resolverStatus = ResolverStatus.OFFLINE_DEMO) } }
    }

    fun selectMoodChip(chip: MoodChip?) { val t = if (_state.value.selectedMoodChip?.params == chip?.params) null else chip; _state.update { it.copy(selectedMoodChip = t, homeLoading = true) }; scope.launch { val p = safeOrFallback({ homeFeedSource?.home(t) }) { fallbackSource.home(t) }; _state.update { it.mergeCatalog(p.shelves.flatMap(HomeShelf::items).mapNotNull { i -> (i as? HomeItem.Song)?.track }).copy(homePage = p, homeLoading = false) } } }
    fun navigate(destination: DesktopDestination) = _state.update { it.copy(destination = destination, openCollection = null) }; fun selectLibrarySection(section: LibrarySection) = _state.update { it.copy(librarySection = section, openCollection = null) }
    fun selectRightPanelTab(tab: RightPanelTab) = _state.update { it.copy(rightPanelTab = tab, isRightPanelOpen = true) }; fun toggleRightPanel() = _state.update { it.copy(isRightPanelOpen = !it.isRightPanelOpen) }
    fun setCinemaStageOpen(open: Boolean) = _state.update { it.copy(isCinemaStageOpen = open, isTvModeOpen = if (open) false else it.isTvModeOpen) }; fun toggleCinemaStage() = setCinemaStageOpen(!_state.value.isCinemaStageOpen)
    fun setTvModeOpen(open: Boolean) = _state.update { it.copy(isTvModeOpen = open, isCinemaStageOpen = if (open) false else it.isCinemaStageOpen, isCommandPaletteOpen = if (open) false else it.isCommandPaletteOpen, isSignalPathOpen = if (open) false else it.isSignalPathOpen, isPosterStudioOpen = if (open) false else it.isPosterStudioOpen) }; fun toggleTvMode() = setTvModeOpen(!_state.value.isTvModeOpen)
    fun openSignalPath() = _state.update { it.copy(isSignalPathOpen = true, isPosterStudioOpen = false) }; fun closeSignalPath() = _state.update { it.copy(isSignalPathOpen = false) }; fun openPosterStudio() = _state.update { it.copy(isPosterStudioOpen = true, isSignalPathOpen = false) }; fun closePosterStudio() = _state.update { it.copy(isPosterStudioOpen = false) }
    fun closeCollection() = _state.update { it.copy(openCollection = null) }; fun selectUserPlaylist(id: Long) = _state.update { it.copy(destination = DesktopDestination.PLAYLISTS, selectedPlaylistId = id, openCollection = null) }
    fun setDemoStreamFormat(f: StreamFormat?) = _state.update { it.copy(streamFormat = f, signalPath = it.withSignalPath(format = f)) }; fun setDemoLyrics(lyrics: Lyrics) = applyLyrics(lyrics); fun setDemoMixTransition(t: DesktopMixTransition?) = updateMix(t); fun notifyBanner(m: String) = showBanner(m)
    fun togglePureBypass() = setPureBypass(!_state.value.settings.pureBypass); fun setPureBypass(enabled: Boolean) { updateSettings { it.copy(pureBypass = enabled) }; audioBackend.setPureBypass(enabled); showBanner(if (enabled) { cancelFade(); "Pure Bypass ON · Direct Signal Path" } else "Studio DSP Chain Restored") }
    fun openAlbum(album: Album) = openColAsync(album, album.tracks.isNotEmpty(), { runCatching { browseSource?.album(album.id) }.getOrNull() ?: fallbackSource.album(album.id) ?: album }) { DesktopCollectionView(it.title, listOfNotNull(it.artist, it.year?.toString()).joinToString(" · "), it.artwork, it.tracks) }
    fun openCuratedPlaylist(pl: Playlist) = openColAsync(pl, pl.tracks.isNotEmpty(), { runCatching { browseSource?.playlist(pl.id) }.getOrNull() ?: fallbackSource.playlist(pl.id) ?: pl }) { DesktopCollectionView(it.title, it.description.ifBlank { it.curator.ifBlank { "Playlist" } }, it.artwork, it.tracks) }
    private fun <T> openColAsync(init: T, hasTracks: Boolean, fetch: suspend () -> T, toView: (T) -> DesktopCollectionView) { if (hasTracks) _state.update { it.copy(openCollection = toView(init)) } else scope.launch { val v = toView(fetch()); _state.update { it.mergeCatalog(tracks = v.tracks).copy(openCollection = v) } } }

    fun playTrack(track: Track) = _state.value.queue.entries.indexOfFirst { it.track.id == track.id }.let { i -> if (i >= 0) jumpToQueueIndex(i) else playTracks(listOf(track) + _state.value.catalogTracks.filter { it.id != track.id }.take(12), 0) }
    fun playTracks(tracks: List<Track>, startIndex: Int = 0) { if (tracks.isNotEmpty()) transitionQueue(_state.value.queue.setTracks(tracks, startIndex), mergeTracks = tracks) }
    fun togglePlayPause() = if (_state.value.isPlaying) pause() else resume(); fun pause() { cancelFade(); audioBackend.pause(); persistState() }; fun resume() { val s = _state.value; val t = s.currentTrack ?: s.catalogTracks.firstOrNull()?.also(::playTrack) ?: return; if (audioBackend.telemetry.value.activeStreamUrl != null) audioBackend.resume() else startPlayback(t, s.positionMs) }
    fun next() = _state.value.queue.next(false).let { (u, m) -> transitionQueue(u, shouldPlay = m, pauseWhenStopped = !m) }; fun previous(forcePrevious: Boolean = false) = with(_state.value) { if (!forcePrevious && positionMs > 3_000L) seekTo(0L) else transitionQueue(queue.previous()) }
    fun seekTo(positionMs: Long) { cancelFade(); val t = positionMs.coerceIn(0L, _state.value.durationMs.coerceAtLeast(0L)); audioBackend.seekTo(t); _state.update { it.copy(positionMs = t) } }; fun seekBy(deltaMs: Long) = seekTo(_state.value.positionMs + deltaMs); fun jumpToQueueIndex(index: Int) { _state.value.queue.takeIf { index in it.entries.indices }?.let { transitionQueue(it.jumpTo(index)) } }
    fun toggleShuffle(random: Random = Random.Default) = mutateQueue { it.toggleShuffle(random) }; fun shuffleUpNext(random: Random = Random.Default) { mutateQueue { it.shuffleUpNext(random) }; showBanner("Shuffled Up Next") }; fun sortQueueHarmonically() { mutateQueue { it.sortUpNextHarmonically() }; showBanner("Queue ordered by Camelot & BPM") }; fun setRepeatMode(mode: RepeatMode) = mutateQueue { it.copy(repeatMode = mode) }
    fun cycleRepeatMode() = setRepeatMode(when (_state.value.queue.repeatMode) { RepeatMode.OFF -> RepeatMode.ALL; RepeatMode.ALL -> RepeatMode.ONE; RepeatMode.ONE -> RepeatMode.OFF }); fun playNext(track: Track) { mutateQueue { it.addNext(track) }; showBanner("Playing next: ${track.title}") }; fun addToQueue(track: Track) { mutateQueue { it.addLast(track) }; showBanner("Added to queue: ${track.title}") }; fun moveQueueItem(fromIndex: Int, toIndex: Int) = mutateQueue { it.move(fromIndex, toIndex) }
    fun removeFromQueue(index: Int) { val b = _state.value.queue; val u = b.removeAt(index); _state.update { it.copy(queue = u) }; if (index == b.currentIndex) u.currentTrack?.let { startPlayback(it, 0L) } ?: audioBackend.stop(); persistState() }
    fun dedupeQueue(): Int = _state.value.queue.dedupeUpNext().let { (u, r) -> _state.update { it.copy(queue = u) }; showBanner(if (r > 0) { persistState(); "Removed $r duplicate track${if (r == 1) "" else "s"}" } else "Queue has no duplicates"); r }
    fun saveQueueAsPlaylist(name: String): UserPlaylist? = _state.value.queue.tracks.takeIf { it.isNotEmpty() }?.let { t -> val n = name.trim().ifBlank { "Queue Mix ${clock() % 1000}" }; createPlaylist(n, t).also { showBanner("Saved ${t.size} songs to \"$n\"") } }
    fun startRadio(seed: Track) = scope.launch { val ex = _state.value.queue.tracks.mapTo(HashSet()) { it.id }; val r = safeOrFallback({ radioSource?.radio(seed, ex) }) { fallbackSource.radio(seed, ex) }.orEmpty().ifEmpty { _state.value.catalogTracks.filter { it.id != seed.id && it.id !in ex }.take(10) }; if (r.isEmpty()) return@launch; _state.update { c -> val b = if (c.queue.currentTrack?.id == seed.id) c.queue else c.queue.setTracks(listOf(seed), 0); c.copy(queue = r.fold(b) { q, t -> q.addLast(t, true) }) }; if (_state.value.currentTrack?.id == seed.id && !_state.value.isPlaying) startPlayback(seed, 0L); showBanner("Radio started from ${seed.title} (+${r.size} tracks)"); persistState() }
    fun setLoopPointA(ms: Long = _state.value.positionMs) { val a = ms.coerceIn(0L, _state.value.durationMs.coerceAtLeast(1_000L) - 200L); val e = _state.value.loopRange?.endMs?.takeIf { it > a + 200L }; _state.update { it.copy(pendingLoopStartMs = if (e == null) a else null, loopRange = e?.let { LoopRange(a, it) }) } }; fun setLoopPointB(ms: Long = _state.value.positionMs) { val c = _state.value; val a = (c.pendingLoopStartMs ?: c.loopRange?.startMs ?: 0L).coerceAtLeast(0L); val b = ms.coerceIn(a + 250L, c.durationMs.coerceAtLeast(a + 250L)); _state.update { it.copy(loopRange = LoopRange(a, b), pendingLoopStartMs = null) } }
    fun setLoopRange(range: LoopRange?) = _state.update { it.copy(loopRange = range, pendingLoopStartMs = null) }; fun clearLoopRange() = setLoopRange(null)
    private fun transitionQueue(u: DesktopQueue, shouldPlay: Boolean = true, pauseWhenStopped: Boolean = false, completed: Boolean = false, mergeTracks: List<Track> = emptyList()) { recordListenIfMeaningful(completed); val key = camelotFor(u.currentTrack); _state.update { it.mergeCatalog(mergeTracks).copy(queue = u, loopRange = null, pendingLoopStartMs = null, currentCamelotKey = key, signalPath = it.withSignalPath(camelot = key)) }; when { shouldPlay -> u.currentTrack?.let { startPlayback(it, 0L) }; pauseWhenStopped -> audioBackend.pause() }; persistState() }
    private fun startPlayback(track: Track, startMs: Long, preserveFade: Boolean = false) { if (!preserveFade) cancelFade(); playStartMs = clock(); val key = camelotFor(track); skippedSponsorKeys.clear(); _state.update { it.copy(positionMs = startMs, durationMs = track.durationMs, streamFormat = null, sponsorSegments = emptyList(), currentCamelotKey = key, signalPath = it.withSignalPath(format = null, camelot = key)) }; loadLyrics(track); loadSponsorSegments(track); launchSingle("playback") { val res = safeOrFallback({ streamResolver?.resolve(track) }) { runCatching { fallbackSource.resolve(track) }.getOrNull() }; val f = res?.let { StreamFormat(it.codec ?: mimeToCodec(it.mimeType), it.bitrateKbps) }; _state.update { it.copy(streamFormat = f, signalPath = it.withSignalPath(format = f, camelot = key)) }; audioBackend.play(res?.url ?: "sitara://offline/${track.id}", track.durationMs.coerceAtLeast(1_000L), startMs, track.id.hashCode()) } }

    fun toggleTransliteration() = setTransliterationEnabled(!_state.value.transliterationEnabled); fun setTransliterationEnabled(v: Boolean) = updateAndPersist { it.copy(transliterationEnabled = v) }
    fun adjustLyricsOffset(deltaMs: Long) = updateSettings { it.copy(lyricsOffsetMs = (it.lyricsOffsetMs + deltaMs).coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)) }; fun resetLyricsOffset() = updateSettings { it.copy(lyricsOffsetMs = 0L) }
    fun seekToLyricLine(line: LyricsLine) = seekTo(LyricsCursor.seekPosition(line.startMs, _state.value.settings.lyricsOffsetMs)); fun activeLyricIndex(positionMs: Long = _state.value.positionMs) = LyricsCursor.activeLineIndex(_state.value.lyrics, LyricsCursor.offsetPosition(positionMs, _state.value.settings.lyricsOffsetMs))
    fun karaokeSweep(line: LyricsLine, positionMs: Long = _state.value.positionMs): KaraokeSweep = LyricsCursor.sweep(line, positionMs, _state.value.settings.lyricsOffsetMs)
    fun selectLyricsProvider(id: String) { _state.value.lyricsMatches.firstOrNull { it.providerId == id }?.let { m -> _state.value.currentTrack?.let { t -> scope.launch { lyricsSources.choose(t, id) } }; applyLyrics(m.lyrics) } }
    private fun loadLyrics(track: Track) { _state.update { it.copy(lyricsLoading = true, lyrics = Lyrics.Empty, lyricsMatches = emptyList(), transliteratedLines = emptyMap()) }; launchSingle("lyrics") { val m = safeOrFallback({ lyricsSources.lookUp(track) }) { emptyList() }.ifEmpty { fallbackSource.lyrics(track)?.let { listOf(LyricsMatch(fallbackSource.id, it)) }.orEmpty() }; _state.update { it.copy(lyricsLoading = false, lyricsMatches = m) }; applyLyrics(m.firstOrNull()?.lyrics ?: Lyrics.Empty) } }
    private fun applyLyrics(lyrics: Lyrics) = _state.update { c -> c.copy(lyrics = lyrics, transliteratedLines = buildMap { lyrics.lines.forEachIndexed { i, l -> if (LyricsTransliterator.hasTransliterableScript(l.text)) SitaraNativeCore.transliterate(l.text) { LyricsTransliterator.transliterateLine(l.text) }?.takeIf(String::isNotBlank)?.let { put(i, it) } } }) }
    private fun updateEq(f: (EqualiserSettings) -> EqualiserSettings) { updateSettings { it.copy(equaliser = f(it.equaliser)) }; audioBackend.setEqualiser(_state.value.settings.equaliser) }
    fun setEqualiserEnabled(enabled: Boolean) = updateEq { it.copy(enabled = enabled) }; fun selectEqualiserPreset(p: EqualiserPreset) = updateEq { it.withPreset(p) }; fun setEqualiserBand(index: Int, db: Int) { if (index in 0 until EqualiserSettings.BAND_COUNT) updateEq { it.withBand(index, db) } }; fun setEqualiserPreamp(db: Int) = updateEq { it.withPreamp(db) }; fun setEqualiserSpatialWidth(w: Float) = updateEq { it.withSpatialWidth(w) }; fun setEqualiserBassWarmth(w: Float) = updateEq { it.withBassWarmth(w) }; fun resetEqualiser() = updateEq { it.reset() }
    fun setAutoEqProfile(profile: AutoEqProfile) { audioBackend.setAutoEqProfile(profile); updateAndPersist { it.copy(autoEqProfile = profile, signalPath = it.withSignalPath(autoEq = profile)) }; showBanner("AutoEQ: ${profile.label}") }
    fun setSponsorBlockEnabled(enabled: Boolean) { updateAndPersist { it.copy(sponsorBlockEnabled = enabled) }; showBanner(if (enabled) "SponsorBlock auto-skip enabled" else "SponsorBlock auto-skip off") }
    fun setDiscordRpcEnabled(enabled: Boolean) { updateAndPersist { it.copy(discordRpcEnabled = enabled) }; lastRpcKey = ""; if (!enabled) discordRpc?.clearPresence() else syncDiscordPresence(_state.value.isPlaying, _state.value.positionMs, _state.value.durationMs); showBanner(if (enabled) "Discord Rich Presence enabled" else "Discord Rich Presence disabled") }
    private fun loadSponsorSegments(track: Track) { if (!_state.value.sponsorBlockEnabled) return; launchSingle("sponsor-${track.id}") { val segs = runCatching { sponsorBlockClient.fetchSegments(track.id) }.getOrDefault(emptyList()); if (_state.value.currentTrack?.id == track.id) _state.update { it.copy(sponsorSegments = segs) } } }
    private fun syncDiscordPresence(isPlaying: Boolean, posMs: Long, durMs: Long) { val st = _state.value; if (!st.discordRpcEnabled || discordRpc == null) return; val tr = st.currentTrack ?: return; val key = "${tr.id}:$isPlaying:${posMs / 15_000L}"; if (key == lastRpcKey) return; lastRpcKey = key; discordRpc.updatePresence(tr.title, tr.artist, tr.album, isPlaying, posMs, durMs) }
    private fun updateTuning(t: PlaybackTuning) { audioBackend.setTuning(t); _state.update { it.copy(tuning = t, signalPath = it.withSignalPath(tune = t)) } }; fun setPlaybackSpeed(s: Float) = updateTuning(_state.value.tuning.withSpeed(s)); fun setPitchSemitones(st: Int) = updateTuning(_state.value.tuning.withSemitones(st)); fun resetPlaybackTuning() = updateTuning(PlaybackTuning())
    fun setVolume(volume: Float) { val c = volume.coerceIn(0f, 1f); audioBackend.setVolume(c); if (c > 0f && _state.value.muted) audioBackend.setMuted(false); updateAndPersist { it.copy(volume = c, muted = if (c > 0f) false else it.muted) } }; fun toggleMute() { val next = !_state.value.muted; audioBackend.setMuted(next); _state.update { it.copy(muted = next) } }
    fun startSleepTimer(minutes: Int) { if (minutes <= 0) { cancelSleepTimer(); return }; val tot = minutes * 60; _state.update { it.copy(sleepTimerRemainingSeconds = tot) }; showBanner("Sleep timer set for $minutes min"); launchSingle("sleep") { var r = tot; while (isActive && r > 0) { delay(1_000L); r -= 1; _state.update { it.copy(sleepTimerRemainingSeconds = r) } }; if (isActive && r <= 0) { audioBackend.pause(); _state.update { it.copy(sleepTimerRemainingSeconds = null) }; showBanner("Sleep timer paused playback") } } }
    fun cancelSleepTimer() { jobs.remove("sleep")?.cancel(); _state.update { it.copy(sleepTimerRemainingSeconds = null) } }
    fun toggleLike(track: Track) = updateAndPersist { c -> c.copy(likedTracks = if (track.id in c.likedTrackIds) { likedAtMs.remove(track.id); c.likedTracks.filterNot { it.id == track.id } } else { likedAtMs[track.id] = clock(); listOf(track) + c.likedTracks.filterNot { it.id == track.id } }) }
    fun toggleSaveAlbum(album: Album) = updateAndPersist { it.copy(savedAlbums = toggleById(it.savedAlbums, album, Album::id)) }; fun toggleSaveArtist(artist: Artist) = updateAndPersist { it.copy(savedArtists = toggleById(it.savedArtists, artist, Artist::id)) }
    fun createPlaylist(name: String, initialTracks: List<Track> = emptyList()) = UserPlaylist(nextPlaylistId++, name.trim().ifBlank { "Untitled Playlist" }, initialTracks).also { c -> updateAndPersist { it.copy(userPlaylists = listOf(c) + it.userPlaylists, selectedPlaylistId = c.id) } }
    fun addTrackToPlaylist(id: Long, track: Track) { updateAndPersist { c -> c.copy(userPlaylists = c.userPlaylists.map { if (it.id == id) it.copy(tracks = it.tracks + track) else it }) }; _state.value.userPlaylists.firstOrNull { it.id == id }?.let { showBanner("Added ${track.title} to ${it.name}") } }
    fun removeTrackFromPlaylist(id: Long, idx: Int) = updateAndPersist { c -> c.copy(userPlaylists = c.userPlaylists.map { pl -> if (pl.id == id && idx in pl.tracks.indices) pl.copy(tracks = pl.tracks.toMutableList().apply { removeAt(idx) }) else pl }) }
    fun deletePlaylist(id: Long) = updateAndPersist { c -> c.userPlaylists.filterNot { it.id == id }.let { r -> c.copy(userPlaylists = r, selectedPlaylistId = if (c.selectedPlaylistId == id) r.firstOrNull()?.id else c.selectedPlaylistId) } }
    fun selectStatsRange(range: StatsRange) = _state.update { it.withStats(range = range) }; fun recordListen(track: Track, listenedMs: Long) { if (!_state.value.settings.pauseListeningHistory && listenedMs > 0L) updateAndPersist { it.withStats(history = (it.playHistory + Listen(track, clock(), listenedMs)).takeLast(2_000)) } }
    fun exportBackup(target: Path) = runCatching { store.exportBackupToFile(target, snapshotData()).also { showBanner(if (_state.value.language == DesktopLanguage.BENGALI) "ব্যাকআপ এক্সপোর্ট সম্পন্ন (${it.likedSongs} পছন্দ, ${it.playlists} প্লেলিস্ট)" else "Exported backup (${it.likedSongs} likes, ${it.playlists} playlists)") } }
    fun importBackup(source: Path) = runCatching { store.importBackupFromFile(source, snapshotData()).let { imp -> applyAppData(imp.data, false); persistState(); showBanner(if (_state.value.language == DesktopLanguage.BENGALI) "${imp.summary.likedSongs} পছন্দ ও ${imp.summary.playlists} প্লেলিস্ট পুনরুদ্ধার হয়েছে" else "Restored ${imp.summary.likedSongs} likes & ${imp.summary.playlists} playlists"); imp.summary } }
    fun updateSearchQuery(q: String) { _state.update { it.copy(searchQuery = q, localSearchResults = localSearch(q), remoteSearchResults = if (q.isBlank()) SearchResults.empty() else it.remoteSearchResults, searchLoading = q.isNotBlank()) }; jobs.remove("search")?.cancel(); if (q.isNotBlank()) launchSearch(q, _state.value.searchFilter, false, 280L) }
    fun selectSearchFilter(f: SearchFilter) { updateSettings { it.copy(searchFilter = f) }; _state.update { it.copy(searchFilter = f) }; _state.value.searchQuery.takeIf(String::isNotBlank)?.let { launchSearch(it, f, false) } }
    fun submitSearch(query: String = _state.value.searchQuery) { val q = query.trim().ifEmpty { return }; updateAndPersist { c -> val r = prependRecent(c.recentSearches, q); c.copy(searchQuery = q, localSearchResults = localSearch(q), recentSearches = r, settings = c.settings.copy(recentSearches = r)) }; launchSearch(q, _state.value.searchFilter, true) }
    fun clearRecentSearches() = updateAndPersist { it.copy(recentSearches = emptyList(), settings = it.settings.copy(recentSearches = emptyList())) }
    private fun launchSearch(q: String, f: SearchFilter, rec: Boolean, delayMs: Long = 0L) = launchSingle("search") { if (delayMs > 0L) delay(delayMs); _state.update { it.copy(searchLoading = true) }; val rem = safeOrFallback({ searchSource?.search(q, f) }) { fallbackSource.search(q, f) }; _state.update { c -> c.mergeCatalog(rem.tracks, rem.albums, rem.artists, rem.playlists).copy(searchLoading = false, remoteSearchResults = rem, recentSearches = if (rec) prependRecent(c.recentSearches, q) else c.recentSearches) } }
    private fun prependRecent(recent: List<String>, q: String) = (listOf(q) + recent.filterNot { it.equals(q, true) }).take(15)
    private fun <T> rankFuzzy(q: String, items: List<T>, limit: Int, fields: (T) -> List<String>) = FuzzySearch.rank(q, items, limit, fields).map { it.item }
    private fun localSearch(query: String): SearchResults { val q = query.trim().ifEmpty { return SearchResults.empty() }; val s = _state.value; val tracks = (s.likedTracks + s.queue.tracks + s.catalogTracks + s.userPlaylists.flatMap { it.tracks }).distinctBy { it.id }; val ranked = tracks.mapNotNull { t -> SitaraNativeCore.searchScore(q, t.title, t.artist, t.album).takeIf { it > 0.14f }?.let { t to it } }.sortedByDescending { it.second }.take(25).map { it.first }.ifEmpty { rankFuzzy(q, tracks, 25) { listOf(it.title, it.artist, it.album) } }; return SearchResults(q, ranked, rankFuzzy(q, (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }, 15) { listOf(it.title, it.artist) }, rankFuzzy(q, (s.savedArtists + s.catalogArtists).distinctBy { it.id }, 15) { listOf(it.name) }, rankFuzzy(q, s.catalogPlaylists.distinctBy { it.id }, 15) { listOf(it.title, it.description, it.curator) }) }
    fun openCommandPalette() { _state.update { it.copy(isCommandPaletteOpen = true, commandQuery = "") }; refreshCmds("") }; fun closeCommandPalette() = _state.update { it.copy(isCommandPaletteOpen = false, commandQuery = "") }; fun toggleCommandPalette() = if (_state.value.isCommandPaletteOpen) closeCommandPalette() else openCommandPalette(); fun updateCommandPaletteQuery(q: String) { _state.update { it.copy(commandQuery = q) }; refreshCmds(q) }
    fun executeCommand(entry: CommandPaletteEntry) { closeCommandPalette(); when (val a = entry.action) { is CommandAction.PlayTrack -> playTrack(a.track); is CommandAction.OpenAlbum -> { navigate(DesktopDestination.HOME); openAlbum(a.album) }; is CommandAction.SearchArtist -> { navigate(DesktopDestination.SEARCH); submitSearch(a.artist.name) }; is CommandAction.OpenPlaylist -> selectUserPlaylist(a.playlistId); is CommandAction.OpenCuratedPlaylist -> { navigate(DesktopDestination.HOME); openCuratedPlaylist(a.playlist) }; is CommandAction.Navigate -> navigate(a.destination); is CommandAction.ApplyPalette -> selectPalette(a.palette); is CommandAction.Run -> a.block(this) } }
    private fun refreshCmds(q: String) { val c = buildCommands(); val qt = q.trim(); _state.update { it.copy(commandResults = if (qt.isEmpty()) c.take(18) else rankFuzzy(qt, c, 24) { e -> listOf(e.title, e.subtitle, e.category.label) }) } }
    private fun buildCommands() = buildList {
        val s = _state.value
        fun act(id: String, t: String, sub: String, hint: String? = null, run: DesktopController.() -> Unit) = add(CommandPaletteEntry(id, t, sub, CommandCategory.ACTION, hint, CommandAction.Run(id, run)))
        act("act-sig", "Inspect 5-Node Photon Signal Path", "Audio bus telemetry & Pure Bypass A/B") { openSignalPath() }; act("act-pure", if (s.settings.pureBypass) "Disable Pure Bypass" else "Enable Pure Bypass", "Bypass EQ, Sing & Crossfeed") { togglePureBypass() }; act("act-poster", "Share Lyrics Poster Studio", "Export Hi-DPI Lyrics PNG") { openPosterStudio() }; act("act-cin", if (s.isCinemaStageOpen) "Exit Cinema Stage" else "Open Cinema Stage", "Artwork & karaoke lyrics", "F") { toggleCinemaStage() }; act("act-tv", if (s.isTvModeOpen) "Exit TV / Big-Picture Mode" else "Open TV / Big-Picture Mode", "10-foot living-room controller interface", "F11") { toggleTvMode() }; act("act-tr", if (s.transliterationEnabled) "Disable Romanized Lyrics" else "Enable Romanized Lyrics", "Offline transliteration") { toggleTransliteration() }; act("act-harm", "Harmonic Queue Order", "Reorder Up Next by Camelot key & BPM") { sortQueueHarmonically() }; act("act-shuf", if (s.queue.shuffled) "Turn Off Shuffle" else "Shuffle Play Queue", "Preserves queue order", "S") { toggleShuffle() }; act("act-dedupe", "Deduplicate Queue", "Remove duplicates from Up Next") { dedupeQueue() }; act("act-saveq", "Save Queue as Playlist", "${s.queue.entries.size} tracks in queue") { saveQueueAsPlaylist("Saved Queue") }; act("act-panel", if (s.isRightPanelOpen) "Collapse Side Panel" else "Expand Side Panel", "Lyrics, Queue & Orbit", "L / Q") { toggleRightPanel() }; act("act-sb", if (s.sponsorBlockEnabled) "Disable SponsorBlock Skip" else "Enable SponsorBlock Skip", "Skip intros, outros & sponsors") { setSponsorBlockEnabled(!s.sponsorBlockEnabled) }; act("act-rpc", if (s.discordRpcEnabled) "Disable Discord Rich Presence" else "Enable Discord Rich Presence", "Local discord-ipc presence") { setDiscordRpcEnabled(!s.discordRpcEnabled) }
        AutoEqProfile.entries.forEach { act("autoeq-${it.name}", "AutoEQ: ${it.label}", "Headphone target compensation") { setAutoEqProfile(it) } }; SurfaceMaterial.entries.forEach { act("mat-${it.name}", "Surface: ${it.label}", "Adaptive canvas & chrome optics") { setSurfaceMaterial(it) } }; listOf(15, 30).forEach { act("sleep-$it", "Sleep Timer: ${it}m", "Pause after countdown") { startSleepTimer(it) } }
        Palette.entries.forEach { add(CommandPaletteEntry("pal-${it.name}", "Palette: ${it.label}", "${it.accent.label} · ${it.tone.name.lowercase()}", CommandCategory.ACTION, action = CommandAction.ApplyPalette(it))) }
        listOf(DarkMode.DARK to "Dark Obsidian", DarkMode.LIGHT to "Alabaster Light").forEach { (m, l) -> act("th-${m.name}", "Theme: $l", "Switch theme") { setDarkMode(m) } }; DesktopLanguage.entries.forEach { act("lang-${it.code}", "Language: ${it.nativeLabel}", "Interface language") { setLanguage(it) } }
        listOf(Triple("nav-home", "Go to Home", "Quick picks & shelves") to DesktopDestination.HOME, Triple("nav-search", "Go to Search", "Fuzzy & live search") to DesktopDestination.SEARCH, Triple("nav-eq", "Equalizer & DSP", "EQ, Sing & Crossfeed") to DesktopDestination.EQUALIZER, Triple("nav-lib", "Go to Library", "Likes & Sonic DNA") to DesktopDestination.LIBRARY, Triple("nav-set", "Go to Settings", "Appearance & backup") to DesktopDestination.SETTINGS).forEach { (m, d) -> add(CommandPaletteEntry(m.first, m.second, m.third, CommandCategory.ACTION, if (d == DesktopDestination.EQUALIZER) "E" else null, CommandAction.Navigate(d))) }
        (s.likedTracks + s.queue.tracks + s.catalogTracks).distinctBy { it.id }.forEach { add(CommandPaletteEntry("tr-${it.id}", it.title, "${it.artist} · ${it.album}", CommandCategory.TRACK, action = CommandAction.PlayTrack(it))) }; (s.savedAlbums + s.catalogAlbums).distinctBy { it.id }.forEach { add(CommandPaletteEntry("al-${it.id}", it.title, "Album · ${it.artist}", CommandCategory.ALBUM, action = CommandAction.OpenAlbum(it))) }; (s.savedArtists + s.catalogArtists).distinctBy { it.id }.forEach { add(CommandPaletteEntry("ar-${it.id}", it.name, "Artist", CommandCategory.ARTIST, action = CommandAction.SearchArtist(it))) }; s.userPlaylists.forEach { add(CommandPaletteEntry("upl-${it.id}", it.name, "Playlist · ${it.tracks.size} songs", CommandCategory.PLAYLIST, action = CommandAction.OpenPlaylist(it.id))) }; s.catalogPlaylists.forEach { add(CommandPaletteEntry("cpl-${it.id}", it.title, it.description.ifBlank { "Curated playlist" }, CommandCategory.PLAYLIST, action = CommandAction.OpenCuratedPlaylist(it))) }
    }
    fun selectPalette(p: Palette) { updateSettings { it.copy(accent = p.accent, surfaceTone = p.tone) }; showBanner("Palette: ${p.label}") }; fun setAccentColor(a: AccentColor) = updateSettings { it.copy(accent = a) }; fun setDarkMode(m: DarkMode) = updateSettings { it.copy(darkMode = m) }; fun setSurfaceMaterial(m: SurfaceMaterial) = updateSettings { it.copy(surfaceMaterial = m, pureBlack = m == SurfaceMaterial.PURE_OLED) }; fun setPureBlack(on: Boolean) = updateSettings { it.copy(pureBlack = on, surfaceMaterial = when { on -> SurfaceMaterial.PURE_OLED; it.surfaceMaterial == SurfaceMaterial.PURE_OLED -> SurfaceMaterial.LIQUID_GLASS; else -> it.surfaceMaterial }) }; fun setAmbientIntensity(v: Float) = updateSettings { it.copy(ambientIntensity = v.coerceIn(0.25f, 1.40f)) }; fun setVocalCut(v: Float) = v.coerceIn(0f, 1f).let { c -> updateSettings { it.copy(vocalCut = c) }; audioBackend.setVocalCut(c) }; fun setCrossfeed(m: CrossfeedMode) { updateSettings { it.copy(crossfeed = m) }; audioBackend.setCrossfeed(m) }; fun setArtworkColorsAcrossApp(v: Boolean) = updateSettings { it.copy(artworkColorsAcrossApp = v) }; fun setAudioQuality(q: AudioQuality) = updateSettings { it.copy(wifiQuality = q) }; fun setCrossfadeSeconds(s: Int) = updateSettings { it.copy(crossfadeSeconds = s.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS)) }; fun setAutomix(v: Boolean) = updateSettings { it.copy(automix = v) }; fun setReducedMotion(v: Boolean) = updateSettings { it.copy(reducedMotion = v) }; fun setLanguage(l: DesktopLanguage) { jobs.remove("banner")?.cancel(); updateAndPersist { it.copy(language = l, statusBanner = null) } }; fun dismissBanner() { jobs.remove("banner")?.cancel(); _state.update { it.copy(statusBanner = null) } }; fun shutdown() { recordListenIfMeaningful(); persistState(); jobs.values.forEach(Job::cancel); jobs.clear(); discordRpc?.clearPresence(); discordRpc?.close(); audioBackend.release() }
    private fun updateAndPersist(f: (DesktopUiState) -> DesktopUiState) { _state.update(f); persistState() }; private fun mutateQueue(f: (DesktopQueue) -> DesktopQueue) = updateAndPersist { it.copy(queue = f(it.queue)) }; private fun updateSettings(f: (SitaraSettings) -> SitaraSettings) = updateAndPersist { c -> val n = f(c.settings); c.copy(settings = n, signalPath = c.withSignalPath(cfg = n), sonicDna = computeSonicDna(c.listeningStats, n.equaliser)) }
    private fun showBanner(msg: String) { _state.update { it.copy(statusBanner = msg) }; launchSingle("banner") { delay(3_200L); _state.update { if (it.statusBanner == msg) it.copy(statusBanner = null) else it } } }
    private fun recordListenIfMeaningful(completed: Boolean = false) { val t = _state.value.currentTrack ?: return; val e = when { completed -> t.durationMs; playStartMs > 0L -> (clock() - playStartMs).coerceIn(0L, t.durationMs.coerceAtLeast(0L)); else -> 0L }; if (e >= 10_000L) recordListen(t, e); playStartMs = 0L }
    private fun computeStats(history: List<Listen>, range: StatsRange): ListeningStats = history.filter { it.startedAtMs >= range.startMs(clock(), zoneId, DayOfWeek.MONDAY) }.takeIf { it.isNotEmpty() }?.let { f -> ListeningStats.of(f.groupBy { it.track.id }.values.map { g -> g.maxBy { it.startedAtMs }.let { SongTotal(it.track, g.size, g.sumOf { l -> l.listenedMs }, it.startedAtMs) } }, f.map { TimedListen(it.startedAtMs, it.listenedMs) }, zoneId) } ?: EMPTY_STATS
    private fun snapshotData() = with(_state.value) { DesktopAppData(likedTracks, likedAtMs.toMap(), savedAlbums, savedArtists, userPlaylists, recentSearches, playHistory, settings, transliterationEnabled, language.code, volume, queue.toSavedQueue(positionMs), autoEqProfile, sponsorBlockEnabled, discordRpcEnabled) }
    private fun persistState() = try { store.save(snapshotData()) } catch (_: IOException) {}
    private fun DesktopUiState.mergeCatalog(tracks: List<Track> = emptyList(), albums: List<Album> = emptyList(), artists: List<Artist> = emptyList(), playlists: List<Playlist> = emptyList()) = copy(catalogTracks = if (tracks.isEmpty()) catalogTracks else (tracks + catalogTracks).distinctBy { it.id }, catalogAlbums = if (albums.isEmpty()) catalogAlbums else (albums + catalogAlbums).distinctBy { it.id }, catalogArtists = if (artists.isEmpty()) catalogArtists else (artists + catalogArtists).distinctBy { it.id }, catalogPlaylists = if (playlists.isEmpty()) catalogPlaylists else (playlists + catalogPlaylists).distinctBy { it.id })
    private fun <T> toggleById(list: List<T>, item: T, idOf: (T) -> String) = if (list.any { idOf(it) == idOf(item) }) list.filterNot { idOf(it) == idOf(item) } else listOf(item) + list
    private suspend inline fun <T> safeOrFallback(primary: suspend () -> T?, fallback: suspend () -> T): T = try { primary() ?: fallback() } catch (e: CancellationException) { throw e } catch (_: Exception) { fallback() }
    private fun mimeToCodec(m: String) = when { m.contains("opus", true) -> "Opus"; m.contains("mp4", true) || m.contains("aac", true) -> "AAC"; m.contains("flac", true) -> "FLAC"; m.contains("mpeg", true) -> "MP3"; else -> "Audio" }
    companion object {
        private val newPipeInstalled = AtomicBoolean(false)
        fun createLive(scope: CoroutineScope, store: DesktopStore = DesktopStore()): DesktopController {
            if (newPipeInstalled.compareAndSet(false, true)) runCatching { installNewPipe() }
            val yt = YouTubeMusicSource(); val fake = FakeMusicSource(); val q = MutableStateFlow(store.load().settings.wifiQuality); val res = FallbackStreamResolver(listOf(youTubeStreamResolver { if (q.value == AudioQuality.AUTO) AudioQuality.HIGH else q.value }, fake))
            fun memCache() = object : LyricsCache { private val map = ConcurrentHashMap<String, CachedLyrics>(); override suspend fun get(trackId: String) = map[trackId]; override suspend fun put(trackId: String, lyrics: CachedLyrics) { map[trackId] = lyrics } }
            return DesktopController(scope, store, DesktopAudioBridge.create(scope), yt, yt, yt, yt, yt, res, listOf(lrclibLyrics(memCache()), kugouLyrics(memCache()), yt.lyricsProvider(memCache()), fake), fake).also { c -> scope.launch { c.state.collect { q.value = it.settings.wifiQuality } } }
        }
    }
}
