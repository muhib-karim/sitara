package app.sitara.music.core.data

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone

/**
 * Settings <-> flat string map. Unknown or corrupt values fall back to defaults
 * instead of crashing, so a bad backup or an old version never bricks the app.
 */
object SettingsCodec {
    const val DARK = "dark_mode"
    const val PURE_BLACK = "pure_black"
    const val DYNAMIC_COLOR = "dynamic_color"
    const val ACCENT = "accent"
    const val ARTWORK_ACROSS_APP = "artwork_colors_across_app"
    const val SURFACE_TONE = "surface_tone"

    /** Up to 0.9.3: DYNAMIC, ARTWORK or AMOLED; read only to carry AMOLED over to [PURE_BLACK]. */
    const val LEGACY_THEME = "theme_mode"
    const val REDUCED_MOTION = "reduced_motion"
    const val CROSSFADE = "crossfade_seconds"
    const val NORMALISE = "normalisation"
    const val TARGET_LUFS = "target_lufs"
    const val WIFI_ONLY = "download_wifi_only"
    const val DOWNLOAD_CAP = "download_cap"
    const val DOWNLOAD_LIKED = "download_liked_songs"
    const val SKIP_SILENCE = "skip_silence"
    const val AUTOMIX = "automix"
    const val EQ_ON = "equaliser_on"
    const val EQ_BANDS = "equaliser_bands"
    const val EQ_PREAMP = "equaliser_preamp"
    const val EQ_SYSTEM = "equaliser_system"
    const val EQ_SPATIAL_WIDTH = "equaliser_spatial_width"
    const val EQ_BASS_WARMTH = "equaliser_bass_warmth"
    const val SEARCH_FILTER = "search_filter"
    const val RECENT_SEARCHES = "recent_searches"
    const val LIBRARY_LAYOUT = "library_layout"
    const val LIBRARY_SORT = "library_sort"
    const val PAUSE_HISTORY = "pause_listening_history"
    const val WIFI_QUALITY = "wifi_quality"
    const val MOBILE_QUALITY = "mobile_quality"
    const val TRANSLATION_LANGUAGE = "translation_language"
    const val LYRICS_OFFSET = "lyrics_offset_ms"
    const val AMBIENT_CANVAS = "ambient_canvas"
    const val WAVEFORM_SCRUBBER = "waveform_scrubber"
    const val SHOW_TRANSLITERATION = "show_transliteration"
    const val LAN_CONNECT_ENABLED = "lan_connect_enabled"
    const val PURE_BYPASS = "pure_bypass"

    fun encode(s: SitaraSettings): Map<String, String> = mapOf(
        DARK to s.darkMode.name,
        PURE_BLACK to s.pureBlack.toString(),
        DYNAMIC_COLOR to s.dynamicColor.toString(),
        ACCENT to s.accent.name,
        ARTWORK_ACROSS_APP to s.artworkColorsAcrossApp.toString(),
        SURFACE_TONE to s.surfaceTone.name,
        REDUCED_MOTION to s.reducedMotion.toString(),
        CROSSFADE to s.crossfadeSeconds.toString(),
        NORMALISE to s.normalisation.toString(),
        TARGET_LUFS to s.targetLufs.toString(),
        WIFI_ONLY to s.downloadOnWifiOnly.toString(),
        DOWNLOAD_CAP to s.downloadCap.name,
        DOWNLOAD_LIKED to s.downloadLikedSongs.toString(),
        SKIP_SILENCE to s.skipSilence.toString(),
        AUTOMIX to s.automix.toString(),
        EQ_ON to s.equaliser.enabled.toString(),
        EQ_BANDS to s.equaliser.bandsDb.joinToString(","),
        EQ_PREAMP to s.equaliser.preampDb.toString(),
        EQ_SYSTEM to s.equaliser.useSystem.toString(),
        EQ_SPATIAL_WIDTH to s.equaliser.spatialWidth.toString(),
        EQ_BASS_WARMTH to s.equaliser.bassWarmth.toString(),
        SEARCH_FILTER to s.searchFilter.name,
        // One search per line: a search is kept on a single line (withRecentSearch).
        RECENT_SEARCHES to s.recentSearches.joinToString("\n"),
        LIBRARY_LAYOUT to s.libraryLayout.name,
        LIBRARY_SORT to s.librarySort.name,
        PAUSE_HISTORY to s.pauseListeningHistory.toString(),
        WIFI_QUALITY to s.wifiQuality.name,
        MOBILE_QUALITY to s.mobileQuality.name,
        // Empty for the app's language: the store keeps strings only.
        TRANSLATION_LANGUAGE to s.translationLanguage.orEmpty(),
        LYRICS_OFFSET to s.lyricsOffsetMs.toString(),
        AMBIENT_CANVAS to s.ambientCanvas.toString(),
        WAVEFORM_SCRUBBER to s.waveformScrubber.toString(),
        SHOW_TRANSLITERATION to s.showTransliteration.toString(),
        LAN_CONNECT_ENABLED to s.lanConnectEnabled.toString(),
        PURE_BYPASS to s.pureBypass.toString(),
    )

    fun decode(map: Map<String, String>): SitaraSettings {
        val d = SitaraSettings()
        // AMOLED was always black, whatever the light or dark choice; until the new keys are written it stays so.
        val amoled = PURE_BLACK !in map && map[LEGACY_THEME] == "AMOLED"
        return SitaraSettings(
            darkMode = if (amoled) DarkMode.DARK else map[DARK]?.let { v -> DarkMode.entries.firstOrNull { it.name == v } } ?: d.darkMode,
            pureBlack = amoled || (map[PURE_BLACK]?.toBooleanStrictOrNull() ?: d.pureBlack),
            dynamicColor = map[DYNAMIC_COLOR]?.toBooleanStrictOrNull() ?: d.dynamicColor,
            accent = map[ACCENT]?.let { v -> AccentColor.entries.firstOrNull { it.name == v } } ?: d.accent,
            artworkColorsAcrossApp = map[ARTWORK_ACROSS_APP]?.toBooleanStrictOrNull() ?: d.artworkColorsAcrossApp,
            surfaceTone = map[SURFACE_TONE]?.let { v -> SurfaceTone.entries.firstOrNull { it.name == v } } ?: d.surfaceTone,
            reducedMotion = map[REDUCED_MOTION]?.toBooleanStrictOrNull() ?: d.reducedMotion,
            crossfadeSeconds = map[CROSSFADE]?.toIntOrNull()?.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS) ?: d.crossfadeSeconds,
            normalisation = map[NORMALISE]?.toBooleanStrictOrNull() ?: d.normalisation,
            targetLufs = map[TARGET_LUFS]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs,
            downloadOnWifiOnly = map[WIFI_ONLY]?.toBooleanStrictOrNull() ?: d.downloadOnWifiOnly,
            downloadCap = map[DOWNLOAD_CAP]?.let { v -> DownloadCap.entries.firstOrNull { it.name == v } } ?: d.downloadCap,
            downloadLikedSongs = map[DOWNLOAD_LIKED]?.toBooleanStrictOrNull() ?: d.downloadLikedSongs,
            skipSilence = map[SKIP_SILENCE]?.toBooleanStrictOrNull() ?: d.skipSilence,
            automix = map[AUTOMIX]?.toBooleanStrictOrNull() ?: d.automix,
            equaliser = EqualiserSettings(
                enabled = map[EQ_ON]?.toBooleanStrictOrNull() ?: d.equaliser.enabled,
                bandsDb = decodeBands(map[EQ_BANDS]) ?: d.equaliser.bandsDb,
                preampDb = map[EQ_PREAMP]?.toIntOrNull()?.coerceIn(-GAIN, GAIN) ?: d.equaliser.preampDb,
                useSystem = map[EQ_SYSTEM]?.toBooleanStrictOrNull() ?: d.equaliser.useSystem,
                spatialWidth = map[EQ_SPATIAL_WIDTH]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: d.equaliser.spatialWidth,
                bassWarmth = map[EQ_BASS_WARMTH]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: d.equaliser.bassWarmth,
            ),
            searchFilter = map[SEARCH_FILTER]?.let { v -> SearchFilter.entries.firstOrNull { it.name == v } } ?: d.searchFilter,
            recentSearches = map[RECENT_SEARCHES]?.lines()?.filter { it.isNotBlank() } ?: d.recentSearches,
            libraryLayout = map[LIBRARY_LAYOUT]?.let { v -> LibraryLayout.entries.firstOrNull { it.name == v } } ?: d.libraryLayout,
            librarySort = map[LIBRARY_SORT]?.let { v -> LibrarySort.entries.firstOrNull { it.name == v } } ?: d.librarySort,
            pauseListeningHistory = map[PAUSE_HISTORY]?.toBooleanStrictOrNull() ?: d.pauseListeningHistory,
            wifiQuality = map[WIFI_QUALITY]?.let { v -> AudioQuality.entries.firstOrNull { it.name == v } } ?: d.wifiQuality,
            mobileQuality = map[MOBILE_QUALITY]?.let { v -> AudioQuality.entries.firstOrNull { it.name == v } } ?: d.mobileQuality,
            translationLanguage = map[TRANSLATION_LANGUAGE]?.takeIf { LANGUAGE_TAG.matches(it) } ?: d.translationLanguage,
            lyricsOffsetMs = map[LYRICS_OFFSET]?.toLongOrNull()
                ?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)
                ?: d.lyricsOffsetMs,
            ambientCanvas = map[AMBIENT_CANVAS]?.toBooleanStrictOrNull() ?: d.ambientCanvas,
            waveformScrubber = map[WAVEFORM_SCRUBBER]?.toBooleanStrictOrNull() ?: d.waveformScrubber,
            showTransliteration = map[SHOW_TRANSLITERATION]?.toBooleanStrictOrNull() ?: d.showTransliteration,
            lanConnectEnabled = map[LAN_CONNECT_ENABLED]?.toBooleanStrictOrNull() ?: d.lanConnectEnabled,
            pureBypass = map[PURE_BYPASS]?.toBooleanStrictOrNull() ?: d.pureBypass,
        )
    }

    private const val GAIN = EqualiserSettings.MAX_GAIN_DB

    // "bn", "zh-CN": the tags the language sheet offers.
    private val LANGUAGE_TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")

    // Exactly one whole number of decibels per band; anything else is corrupt.
    private fun decodeBands(text: String?): List<Int>? =
        text?.split(',')?.map { it.toIntOrNull()?.coerceIn(-GAIN, GAIN) ?: return null }?.takeIf { it.size == EqualiserSettings.BAND_COUNT }
}
