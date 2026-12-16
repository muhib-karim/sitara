package app.sitara.music.core.model

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.pow

data class EqualiserSettings(
    val enabled: Boolean = false, val bandsDb: List<Int> = List(BAND_COUNT) { 0 }, val preampDb: Int = 0,
    val useSystem: Boolean = false, val spatialWidth: Float = 0f, val bassWarmth: Float = 0f,
) {
    init {
        require(bandsDb.size == BAND_COUNT) { "expected $BAND_COUNT bands, got ${bandsDb.size}" }
        require(bandsDb.all { it in -MAX_GAIN_DB..MAX_GAIN_DB }) { "band gain out of range: $bandsDb" }
        require(preampDb in -MAX_GAIN_DB..MAX_GAIN_DB) { "preamp out of range: $preampDb" }
        require(spatialWidth.isFinite() && spatialWidth in 0f..1f) { "spatialWidth out of range: $spatialWidth" }
        require(bassWarmth.isFinite() && bassWarmth in 0f..1f) { "bassWarmth out of range: $bassWarmth" }
    }
    val isFlat: Boolean get() = !enabled || (preampDb == 0 && bandsDb.all { it == 0 } && spatialWidth == 0f && bassWarmth == 0f)
    val preset: EqualiserPreset? get() = EqualiserPreset.entries.firstOrNull { it.bandsDb == bandsDb && it.preampDb == preampDb }
    fun withPreset(preset: EqualiserPreset) = copy(enabled = true, bandsDb = preset.bandsDb, preampDb = preset.preampDb)
    fun withBand(index: Int, db: Int) = copy(enabled = true, bandsDb = bandsDb.toMutableList().apply { set(index, db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)) })
    fun withPreamp(db: Int) = copy(enabled = true, preampDb = db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB))
    fun withSpatialWidth(width: Float) = copy(enabled = true, spatialWidth = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f)
    fun withBassWarmth(warmth: Float) = copy(enabled = true, bassWarmth = if (warmth.isFinite()) warmth.coerceIn(0f, 1f) else 0f)
    fun reset() = copy(bandsDb = EqualiserPreset.FLAT.bandsDb, preampDb = 0, spatialWidth = 0f, bassWarmth = 0f)
    fun systemActive(systemAvailable: Boolean) = useSystem && systemAvailable
    fun builtIn(systemAvailable: Boolean) = if (systemActive(systemAvailable)) copy(enabled = false) else this
    companion object { const val BAND_COUNT = 10; const val MAX_GAIN_DB = 12; val BAND_CENTRES_HZ: List<Double> = List(BAND_COUNT) { 1_000.0 * 2.0.pow(it - 5) } }
}

enum class EqualiserPreset(val label: String, val bandsDb: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BASS_BOOST("Bass boost", listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0)),
    TREBLE_BOOST("Treble boost", listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6)),
    VOCAL("Vocal", listOf(-2, -2, -1, 1, 3, 4, 3, 1, 0, -1)),
    ROCK("Rock", listOf(4, 3, 1, -1, -2, -1, 1, 3, 4, 4)),
    POP("Pop", listOf(-1, 0, 2, 3, 4, 3, 1, 0, -1, -1)),
    CLASSICAL("Classical", listOf(3, 2, 1, 0, 0, 0, -1, 0, 2, 3)),
    ELECTRONIC("Electronic", listOf(5, 4, 1, 0, -2, 1, 0, 2, 4, 5)),
    ACOUSTIC("Acoustic", listOf(3, 2, 1, 1, 2, 2, 3, 3, 2, 1)),
    LATE_NIGHT("Late night", listOf(-4, -3, -1, 0, 1, 2, 2, 0, -2, -3)),
    ;

    val preampDb: Int get() = -maxOf(0, bandsDb.max())
}

enum class AutoEqProfile(val label: String, val bandsDb: List<Int>, val preampDb: Int) {
    HARMAN_REFERENCE("Harman Reference", listOf(3, 4, 2, 0, -1, 0, 2, 3, 2, 1), -4),
    AIRPODS_PRO_2("AirPods Pro 2", listOf(2, 1, -1, -2, 0, 1, 2, 3, 2, 3), -3),
    SONY_WH1000XM5("Sony WH-1000XM5", listOf(-4, -5, -4, -2, 1, 2, 3, 4, 2, 3), -4),
    SENNHEISER_HD600("Sennheiser HD 600", listOf(5, 4, 1, 0, -1, -1, -1, 0, 1, 2), -5),
    SENNHEISER_HD650("Sennheiser HD 650", listOf(5, 3, -1, -2, -1, 0, 2, 3, 2, 2), -5),
    MOONDROP_BLESSING_3("Moondrop Blessing 3", listOf(3, 2, 1, 0, 0, -1, -1, 1, 0, 1), -3),
    APPLE_EARPODS("Apple EarPods", listOf(6, 5, 2, -1, -2, -1, 1, 3, 4, 5), -6),
    STUDIO_MONITOR("Studio Monitor", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0), 0),
    ;

    fun toEqualiserSettings(current: EqualiserSettings = EqualiserSettings()): EqualiserSettings =
        current.copy(enabled = true, bandsDb = bandsDb, preampDb = preampDb)
}

enum class AudioOutputRoute(val label: String) {
    USB_DAC("USB DAC"),
    WIRED_HEADPHONES("Wired Headphones"),
    BLUETOOTH_LDAC("Bluetooth LDAC"),
    BLUETOOTH_APTX("Bluetooth aptX"),
    BLUETOOTH_AAC("Bluetooth AAC"),
    SPEAKER("Built-in Speaker"),
}

object SongGain { const val MAX_TRIM_DB = 6 }

enum class SignalNodeKind { SOURCE, DECODER, FORMAT, DSP, OUTPUT }
enum class SignalNodeStatus { PURE, PROCESSED, ENHANCED, BYPASSED }
enum class BitExactVerdict { PURE_PASSTHROUGH, DSP_ACTIVE, OS_RESAMPLED, LOSSY_TRANSPORT }
data class SignalNode(val kind: SignalNodeKind, val title: String, val detail: String, val status: SignalNodeStatus = SignalNodeStatus.PURE, val activeBadges: List<String> = emptyList())
data class AudioSignalPath(
    val nodes: List<SignalNode>, val verdict: BitExactVerdict, val verdictReason: String, val pureBypass: Boolean = false,
    val outputGainDb: Float = 0f, val sampleRateHz: Int = 48_000, val channelCount: Int = 2, val bitDepthLabel: String = "32-bit float",
    val camelotKey: String? = null, val nativeEngine: String? = null,
    val outputRoute: AudioOutputRoute? = null, val bitExactHardware: Boolean = false,
) {
    val compactBadge: String get() = when { pureBypass || verdict == BitExactVerdict.PURE_PASSTHROUGH -> "PURE"; verdict == BitExactVerdict.DSP_ACTIVE -> "DSP"; else -> "MIX" }
}

data class BeatGrid(val bpm: Double, val downbeatMs: Long, val confidence: Float) {
    val beatMs: Double get() = 60_000.0 / bpm; val barMs: Double get() = 4 * beatMs
    fun downbeatAtOrAfter(ms: Long) = (downbeatMs + ceil((ms - downbeatMs) / barMs - 1e-6) * barMs).toLong()
    fun downbeatAtOrBefore(ms: Long) = (downbeatMs + floor((ms - downbeatMs) / barMs + 1e-6) * barMs).toLong()
    fun beatPhase(ms: Double) = ((ms - downbeatMs) / beatMs).let { it - floor(it) }
}
data class SongBeats(val trackId: String, val intro: RegionBeats? = null, val outro: RegionBeats? = null)
data class RegionBeats(val grid: BeatGrid?, val loudnessDb: Float, val firstSoundMs: Long, val lastSoundMs: Long)
data class AutomixBlend(val fromBpm: Int, val toBpm: Int, val bars: Int)
