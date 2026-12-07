package app.sitara.music.core.model

import kotlin.math.pow
import kotlin.math.roundToInt

enum class RepeatMode { OFF, ALL, ONE }

enum class DarkMode { SYSTEM, LIGHT, DARK }

/** The app's accent: a fixed colour, or [ARTWORK], which follows the cover of the song that is playing. */
enum class AccentColor(val label: String) {
    SAFFRON("Saffron"),
    ROSE("Rose"),
    VIOLET("Violet"),
    BLUE("Blue"),
    TEAL("Teal"),
    GREEN("Green"),
    ARTWORK("From artwork"),
}

/** The hue Sitara's surfaces take when no cover tints them: none, or a quiet warm, cool, ink or green cast. */
enum class SurfaceTone { NEUTRAL, WARM, COOL, INK, GREEN }

/** A ready-made look: an accent and a surface tone that suit each other. */
enum class Palette(val label: String, val accent: AccentColor, val tone: SurfaceTone) {
    SITARA("Sitara", AccentColor.SAFFRON, SurfaceTone.NEUTRAL),
    SAFFRON_DUSK("Saffron dusk", AccentColor.SAFFRON, SurfaceTone.WARM),
    LOTUS("Lotus", AccentColor.ROSE, SurfaceTone.WARM),
    INDIGO_INK("Indigo ink", AccentColor.VIOLET, SurfaceTone.INK),
    HARBOUR("Harbour", AccentColor.BLUE, SurfaceTone.COOL),
    MONSOON("Monsoon", AccentColor.TEAL, SurfaceTone.COOL),
    TEA_GARDEN("Tea garden", AccentColor.GREEN, SurfaceTone.GREEN),
    ;

    companion object {
        /** The palette [accent] and [tone] make, or null for a mix of the listener's own. */
        fun of(accent: AccentColor, tone: SurfaceTone): Palette? = entries.firstOrNull { it.accent == accent && it.tone == tone }
    }
}

/** How much data a stream may use: Auto is High on Wi-Fi and Normal on mobile data; Normal is up to 96 kbps; Data saver the lowest offered. */
enum class AudioQuality(val label: String) {
    AUTO("Auto"),
    HIGH("High"),
    NORMAL("Normal"),
    DATA_SAVER("Data saver"),
}

/** The quality to stream at on the network in use: that network's setting, with Auto made concrete. */
fun streamQuality(settings: SitaraSettings, onWifi: Boolean): AudioQuality {
    val chosen = if (onWifi) settings.wifiQuality else settings.mobileQuality
    return when {
        chosen != AudioQuality.AUTO -> chosen
        onWifi -> AudioQuality.HIGH
        else -> AudioQuality.NORMAL
    }
}

/** What the playing stream is, for the readout in Now Playing; [label] is null unless both are known. */
data class StreamFormat(val codec: String?, val bitrateKbps: Int) {
    val label: String? get() = codec?.takeIf { bitrateKbps > 0 }?.let { "$it · $bitrateKbps kbps" }
}

/** A ceiling on downloaded audio. [bytes] is null when there is no cap; sizes are decimal gigabytes, as storage is sold. */
enum class DownloadCap(val bytes: Long?) {
    OFF(null),
    GB2(2_000_000_000L),
    GB5(5_000_000_000L),
    GB10(10_000_000_000L),
    GB25(25_000_000_000L),
}

/** User preferences. Defaults are the values a fresh install starts with. */
data class SitaraSettings(
    val darkMode: DarkMode = DarkMode.SYSTEM,
    /** Black instead of dark grey in the dark theme, and a Now Playing without the cover's blur. */
    val pureBlack: Boolean = false,
    /** The wallpaper's accent (Material You, Android 12 and later) instead of [accent]. */
    val dynamicColor: Boolean = true,
    val accent: AccentColor = AccentColor.SAFFRON,
    /** Backgrounds, cards and chips take a tint from the cover of the song that is playing. */
    val artworkColorsAcrossApp: Boolean = false,
    /** The surfaces' hue when no cover tints them; palettes set it with the accent. */
    val surfaceTone: SurfaceTone = SurfaceTone.NEUTRAL,
    val reducedMotion: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val normalisation: Boolean = true,
    val targetLufs: Float = DEFAULT_TARGET_LUFS,
    /** Downloads wait for an unmetered network (Wi-Fi) instead of using mobile data. */
    val downloadOnWifiOnly: Boolean = true,
    /** The most storage downloads may use; when it is reached the oldest downloads go first. */
    val downloadCap: DownloadCap = DownloadCap.OFF,
    /** A like also downloads the song for offline play. An unlike keeps the file. */
    val downloadLikedSongs: Boolean = false,
    /** The player skips silent stretches (Media3 silence skipping in the audio chain). */
    val skipSilence: Boolean = false,
    /** Songs blend on the beat over whole bars, tempo and level matched, from beats found in each song's first and last half minute. */
    val automix: Boolean = false,
    val equaliser: EqualiserSettings = EqualiserSettings(),
    /** The search filter used last, so Search opens on it again. */
    val searchFilter: SearchFilter = SearchFilter.SONGS,
    /** Searches the listener made, newest first. */
    val recentSearches: List<String> = emptyList(),
    val libraryLayout: LibraryLayout = LibraryLayout.GRID,
    val librarySort: LibrarySort = LibrarySort.RECENTLY_ADDED,
    /** New plays are neither kept nor counted; what is kept stays. */
    val pauseListeningHistory: Boolean = false,
    /** Stream quality on Wi-Fi (and Ethernet) and on mobile data. */
    val wifiQuality: AudioQuality = AudioQuality.AUTO,
    val mobileQuality: AudioQuality = AudioQuality.AUTO,
    /** The language lyrics are translated into (a language tag such as "bn"), or null for the app's language. */
    val translationLanguage: String? = null,
    /** How far lyrics move against the song, within ±[MAX_LYRICS_OFFSET_MS]: positive holds them back. */
    val lyricsOffsetMs: Long = 0L,
    /** Living Star & Orbit aurora backdrop on Now Playing and Lyrics. */
    val ambientCanvas: Boolean = true,
    /** Harmonic waveform scrubber in place of the sleek Liquid Glass capsule scrubber on Now Playing. */
    val waveformScrubber: Boolean = false,
    /** Offline phonetic Romanisation shown under non-Latin lyric lines. */
    val showTransliteration: Boolean = false,
    /** Sitara Connect local Wi-Fi remote control server. */
    val lanConnectEnabled: Boolean = false,
    /** 1-tap Pure / Bit-Exact DSP bypass: skips EQ, spatial widening, warmth, and loudness levelling. */
    val pureBypass: Boolean = false,
) {
    init {
        require(crossfadeSeconds in 0..MAX_CROSSFADE_SECONDS) { "crossfade out of range: $crossfadeSeconds" }
    }

    companion object {
        const val MAX_CROSSFADE_SECONDS = 12
        const val DEFAULT_TARGET_LUFS = -14f
        const val MAX_LYRICS_OFFSET_MS = 5_000L
    }
}

/**
 * The play queue as kept across a restart: songs in play order, the current one and how far into it playback was.
 * When shuffled, [unshuffledOrder] lists the play-order indices in the order the songs were queued.
 */
data class SavedQueue(
    val tracks: List<Track>,
    val currentIndex: Int,
    val positionMs: Long,
    val repeatMode: RepeatMode,
    val unshuffledOrder: List<Int>? = null,
)

/**
 * Playback speed and pitch for the listening session (they reset when playback stops). Pitch moves in semitones,
 * independently of speed, so a song can be slowed without dropping in key, or played in another key at its own tempo.
 */
data class PlaybackTuning(val speed: Float = 1f, val semitones: Int = 0) {
    init {
        require(speed in MIN_SPEED..MAX_SPEED) { "speed out of range: $speed" }
        require(semitones in -MAX_SEMITONES..MAX_SEMITONES) { "pitch out of range: $semitones" }
    }

    /** The frequency ratio a player takes: 2^(semitones / 12). */
    val pitch: Float get() = 2.0.pow(semitones / 12.0).toFloat()

    val isDefault: Boolean get() = this == PlaybackTuning()

    // Dividing a whole number of steps gives the same Float as the literal (1.3f), so presets compare equal.
    fun withSpeed(speed: Float): PlaybackTuning = copy(speed = ((speed * SPEED_STEPS_PER_UNIT).roundToInt().toFloat() / SPEED_STEPS_PER_UNIT).coerceIn(MIN_SPEED, MAX_SPEED))

    fun withSemitones(semitones: Int): PlaybackTuning = copy(semitones = semitones.coerceIn(-MAX_SEMITONES, MAX_SEMITONES))

    companion object {
        const val MIN_SPEED = 0.5f
        const val MAX_SPEED = 2f
        /** Speed moves in steps of 0.05. */
        const val SPEED_STEPS_PER_UNIT = 20
        const val MAX_SEMITONES = 6
    }
}

/** How Library lays out a collection: covers in a grid, or rows. */
enum class LibraryLayout { GRID, LIST }

/** How Library orders a collection. Not every kind offers every order: a playlist has no plays of its own. */
enum class LibrarySort(val label: String) {
    RECENTLY_ADDED("Recently added"),
    RECENTLY_PLAYED("Recently played"),
    A_TO_Z("A to Z"),
    MOST_PLAYED("Most played"),
}

/** One play of a song: when it started (wall clock) and how long it was heard, pauses left out. */
data class Listen(val track: Track, val startedAtMs: Long, val listenedMs: Long)

/** How often a song was played in the kept history and when it last played, for ordering Library by plays. */
data class PlayCount(val trackId: String, val artistId: String?, val lastPlayedAt: Long, val plays: Int)
