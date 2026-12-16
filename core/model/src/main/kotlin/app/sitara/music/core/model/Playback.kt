package app.sitara.music.core.model

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

enum class RepeatMode { OFF, ALL, ONE }
enum class DarkMode { SYSTEM, LIGHT, DARK }
enum class AccentColor(val label: String) { SAFFRON("Saffron"), ROSE("Rose"), VIOLET("Violet"), BLUE("Blue"), TEAL("Teal"), GREEN("Green"), ARTWORK("From artwork") }
enum class SurfaceTone { NEUTRAL, WARM, COOL, INK, GREEN }
enum class SurfaceMaterial(val label: String) { LIQUID_GLASS("Liquid Glass"), STUDIO_MINIMAL("Studio Minimal"), PURE_OLED("Pure OLED") }
enum class CrossfeedMode(val label: String, val strength: Float) { OFF("Off", 0f), NATURAL("Natural", 0.35f), STUDIO("Studio Monitor", 0.55f), OPEN_BACK("Open-Back", 0.72f) }

enum class SponsorCategory(val apiName: String, val label: String) {
    MUSIC_OFFTOPIC("music_offtopic", "Non-music"),
    INTRO("intro", "Intro"),
    OUTRO("outro", "Outro"),
    SPONSOR("sponsor", "Sponsor"),
    SELF_PROMO("selfpromo", "Self-promo"),
    INTERACTION("interaction", "Reminder"),
}

data class SponsorSegment(val startMs: Long, val endMs: Long, val category: SponsorCategory)

enum class PlayerArtStyle(val label: String) {
    FULL_BLEED("Full-bleed"),
    FLOATING_SLEEVE("Floating sleeve"),
    VINYL("Vinyl turntable"),
}

enum class Palette(val label: String, val accent: AccentColor, val tone: SurfaceTone) {
    SITARA("Sitara", AccentColor.SAFFRON, SurfaceTone.NEUTRAL),
    SAFFRON_DUSK("Saffron dusk", AccentColor.SAFFRON, SurfaceTone.WARM),
    LOTUS("Lotus", AccentColor.ROSE, SurfaceTone.WARM),
    INDIGO_INK("Indigo ink", AccentColor.VIOLET, SurfaceTone.INK),
    HARBOUR("Harbour", AccentColor.BLUE, SurfaceTone.COOL),
    MONSOON("Monsoon", AccentColor.TEAL, SurfaceTone.COOL),
    TEA_GARDEN("Tea garden", AccentColor.GREEN, SurfaceTone.GREEN),
    ;

    companion object { fun of(accent: AccentColor, tone: SurfaceTone): Palette? = entries.firstOrNull { it.accent == accent && it.tone == tone } }
}

enum class AudioQuality(val label: String) { AUTO("Auto"), HIGH("High"), NORMAL("Normal"), DATA_SAVER("Data saver") }
fun streamQuality(settings: SitaraSettings, onWifi: Boolean): AudioQuality =
    (if (onWifi) settings.wifiQuality else settings.mobileQuality).takeIf { it != AudioQuality.AUTO } ?: if (onWifi) AudioQuality.HIGH else AudioQuality.NORMAL

data class StreamFormat(val codec: String?, val bitrateKbps: Int) { val label: String? get() = codec?.takeIf { bitrateKbps > 0 }?.let { "$it · $bitrateKbps kbps" } }
enum class DownloadCap(val bytes: Long?) { OFF(null), GB2(2_000_000_000L), GB5(5_000_000_000L), GB10(10_000_000_000L), GB25(25_000_000_000L) }
data class LoopRange(val startMs: Long, val endMs: Long) { init { require(startMs >= 0L && endMs > startMs) } }
data class HarmonicKey(val camelot: String, val musical: String, val bpm: Int)

fun harmonicCompatibility(a: String, b: String): String {
    fun parse(raw: String): Pair<Int, Char>? {
        val s = raw.trim().uppercase(); if (s.length !in 2..3) return null
        val l = s.last().takeIf { it == 'A' || it == 'B' } ?: return null
        return (s.dropLast(1).toIntOrNull()?.takeIf { it in 1..12 } ?: return null) to l
    }
    val pa = parse(a) ?: return "Smooth Blend"; val pb = parse(b) ?: return "Smooth Blend"; val diff = abs(pa.first - pb.first)
    return when {
        pa.first == pb.first && pa.second == pb.second -> "Perfect Match"
        pa.second == pb.second && (diff == 1 || diff == 11) -> "Energy Boost"
        pa.first == pb.first && pa.second != pb.second -> "Relative Key"
        else -> "Smooth Blend"
    }
}

data class SitaraSettings(
    val darkMode: DarkMode = DarkMode.SYSTEM, val pureBlack: Boolean = false, val dynamicColor: Boolean = true,
    val accent: AccentColor = AccentColor.SAFFRON, val artworkColorsAcrossApp: Boolean = false, val surfaceTone: SurfaceTone = SurfaceTone.NEUTRAL,
    val reducedMotion: Boolean = false, val crossfadeSeconds: Int = 0, val normalisation: Boolean = true,
    val targetLufs: Float = DEFAULT_TARGET_LUFS, val downloadOnWifiOnly: Boolean = true, val downloadCap: DownloadCap = DownloadCap.OFF,
    val downloadLikedSongs: Boolean = false, val skipSilence: Boolean = false, val automix: Boolean = false,
    val equaliser: EqualiserSettings = EqualiserSettings(), val searchFilter: SearchFilter = SearchFilter.SONGS, val recentSearches: List<String> = emptyList(),
    val libraryLayout: LibraryLayout = LibraryLayout.GRID, val librarySort: LibrarySort = LibrarySort.RECENTLY_ADDED, val pauseListeningHistory: Boolean = false,
    val wifiQuality: AudioQuality = AudioQuality.AUTO, val mobileQuality: AudioQuality = AudioQuality.AUTO, val translationLanguage: String? = null,
    val lyricsOffsetMs: Long = 0L, val ambientCanvas: Boolean = true, val waveformScrubber: Boolean = false,
    val showTransliteration: Boolean = false, val lanConnectEnabled: Boolean = false, val pureBypass: Boolean = false,
    val surfaceMaterial: SurfaceMaterial = SurfaceMaterial.LIQUID_GLASS, val ambientIntensity: Float = 0.75f,
    val vocalCut: Float = 0f, val crossfeed: CrossfeedMode = CrossfeedMode.OFF,
    val sponsorBlockEnabled: Boolean = true, val playerArtStyle: PlayerArtStyle = PlayerArtStyle.FULL_BLEED,
    val autoEqProfile: String? = null,
) {
    init { require(crossfadeSeconds in 0..MAX_CROSSFADE_SECONDS) { "crossfade out of range: $crossfadeSeconds" } }
    companion object { const val MAX_CROSSFADE_SECONDS = 12; const val DEFAULT_TARGET_LUFS = -14f; const val MAX_LYRICS_OFFSET_MS = 5_000L }
}

data class SavedQueue(val tracks: List<Track>, val currentIndex: Int, val positionMs: Long, val repeatMode: RepeatMode, val unshuffledOrder: List<Int>? = null)

data class PlaybackTuning(val speed: Float = 1f, val semitones: Int = 0) {
    init { require(speed in MIN_SPEED..MAX_SPEED) { "speed out of range: $speed" }; require(semitones in -MAX_SEMITONES..MAX_SEMITONES) { "pitch out of range: $semitones" } }
    val pitch: Float get() = 2.0.pow(semitones / 12.0).toFloat(); val isDefault: Boolean get() = this == PlaybackTuning()
    fun withSpeed(speed: Float) = copy(speed = ((speed * SPEED_STEPS_PER_UNIT).roundToInt().toFloat() / SPEED_STEPS_PER_UNIT).coerceIn(MIN_SPEED, MAX_SPEED))
    fun withSemitones(semitones: Int) = copy(semitones = semitones.coerceIn(-MAX_SEMITONES, MAX_SEMITONES))
    companion object { const val MIN_SPEED = 0.5f; const val MAX_SPEED = 2f; const val SPEED_STEPS_PER_UNIT = 20; const val MAX_SEMITONES = 6 }
}

enum class LibraryLayout { GRID, LIST }
enum class LibrarySort(val label: String) { RECENTLY_ADDED("Recently added"), RECENTLY_PLAYED("Recently played"), A_TO_Z("A to Z"), MOST_PLAYED("Most played") }
data class Listen(val track: Track, val startedAtMs: Long, val listenedMs: Long)
data class PlayCount(val trackId: String, val artistId: String?, val lastPlayedAt: Long, val plays: Int)
