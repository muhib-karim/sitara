package app.sitara.music.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.SitaraSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "sitara_settings")

class SettingsRepository(context: Context) {
    private val store = context.applicationContext.settingsStore
    val settings: Flow<SitaraSettings> = store.data.map { it.decode() }
    suspend fun update(transform: (SitaraSettings) -> SitaraSettings) { store.edit { prefs -> SettingsCodec.encode(transform(prefs.decode())).forEach { (k, v) -> prefs[stringPreferencesKey(k)] = v } } }
    private fun Preferences.decode() = SettingsCodec.decode(asMap().entries.associate { (k, v) -> k.name to v.toString() })
}

object SettingsCodec {
    const val DARK = "dark_mode"; const val PURE_BLACK = "pure_black"; const val DYNAMIC_COLOR = "dynamic_color"; const val ACCENT = "accent"
    const val ARTWORK_ACROSS_APP = "artwork_colors_across_app"; const val SURFACE_TONE = "surface_tone"; const val LEGACY_THEME = "theme_mode"
    const val REDUCED_MOTION = "reduced_motion"; const val CROSSFADE = "crossfade_seconds"; const val NORMALISE = "normalisation"
    const val TARGET_LUFS = "target_lufs"; const val WIFI_ONLY = "download_wifi_only"; const val DOWNLOAD_CAP = "download_cap"
    const val DOWNLOAD_LIKED = "download_liked_songs"; const val SKIP_SILENCE = "skip_silence"; const val AUTOMIX = "automix"
    const val EQ_ON = "equaliser_on"; const val EQ_BANDS = "equaliser_bands"; const val EQ_PREAMP = "equaliser_preamp"
    const val EQ_SYSTEM = "equaliser_system"; const val EQ_SPATIAL_WIDTH = "equaliser_spatial_width"; const val EQ_BASS_WARMTH = "equaliser_bass_warmth"
    const val SEARCH_FILTER = "search_filter"; const val RECENT_SEARCHES = "recent_searches"; const val LIBRARY_LAYOUT = "library_layout"
    const val LIBRARY_SORT = "library_sort"; const val PAUSE_HISTORY = "pause_listening_history"; const val WIFI_QUALITY = "wifi_quality"
    const val MOBILE_QUALITY = "mobile_quality"; const val TRANSLATION_LANGUAGE = "translation_language"; const val LYRICS_OFFSET = "lyrics_offset_ms"
    const val AMBIENT_CANVAS = "ambient_canvas"; const val WAVEFORM_SCRUBBER = "waveform_scrubber"; const val SHOW_TRANSLITERATION = "show_transliteration"
    const val LAN_CONNECT_ENABLED = "lan_connect_enabled"; const val PURE_BYPASS = "pure_bypass"; const val SURFACE_MATERIAL = "surface_material"
    const val AMBIENT_INTENSITY = "ambient_intensity"; const val VOCAL_CUT = "vocal_cut"; const val CROSSFEED = "crossfeed"
    const val SPONSOR_BLOCK = "sponsor_block"; const val PLAYER_ART_STYLE = "player_art_style"; const val AUTO_EQ_PROFILE = "auto_eq_profile"

    fun encode(s: SitaraSettings): Map<String, String> = mapOf(
        DARK to s.darkMode.name, PURE_BLACK to "${s.pureBlack}", DYNAMIC_COLOR to "${s.dynamicColor}", ACCENT to s.accent.name,
        ARTWORK_ACROSS_APP to "${s.artworkColorsAcrossApp}", SURFACE_TONE to s.surfaceTone.name, REDUCED_MOTION to "${s.reducedMotion}",
        CROSSFADE to "${s.crossfadeSeconds}", NORMALISE to "${s.normalisation}", TARGET_LUFS to "${s.targetLufs}",
        WIFI_ONLY to "${s.downloadOnWifiOnly}", DOWNLOAD_CAP to s.downloadCap.name, DOWNLOAD_LIKED to "${s.downloadLikedSongs}",
        SKIP_SILENCE to "${s.skipSilence}", AUTOMIX to "${s.automix}", EQ_ON to "${s.equaliser.enabled}",
        EQ_BANDS to s.equaliser.bandsDb.joinToString(","), EQ_PREAMP to "${s.equaliser.preampDb}", EQ_SYSTEM to "${s.equaliser.useSystem}",
        EQ_SPATIAL_WIDTH to "${s.equaliser.spatialWidth}", EQ_BASS_WARMTH to "${s.equaliser.bassWarmth}",
        SEARCH_FILTER to s.searchFilter.name, RECENT_SEARCHES to s.recentSearches.joinToString("\n"),
        LIBRARY_LAYOUT to s.libraryLayout.name, LIBRARY_SORT to s.librarySort.name, PAUSE_HISTORY to "${s.pauseListeningHistory}",
        WIFI_QUALITY to s.wifiQuality.name, MOBILE_QUALITY to s.mobileQuality.name, TRANSLATION_LANGUAGE to s.translationLanguage.orEmpty(),
        LYRICS_OFFSET to "${s.lyricsOffsetMs}", AMBIENT_CANVAS to "${s.ambientCanvas}", WAVEFORM_SCRUBBER to "${s.waveformScrubber}",
        SHOW_TRANSLITERATION to "${s.showTransliteration}", LAN_CONNECT_ENABLED to "${s.lanConnectEnabled}", PURE_BYPASS to "${s.pureBypass}",
        SURFACE_MATERIAL to s.surfaceMaterial.name, AMBIENT_INTENSITY to "${s.ambientIntensity}", VOCAL_CUT to "${s.vocalCut}", CROSSFEED to s.crossfeed.name,
        SPONSOR_BLOCK to "${s.sponsorBlockEnabled}", PLAYER_ART_STYLE to s.playerArtStyle.name, AUTO_EQ_PROFILE to s.autoEqProfile.orEmpty(),
    )

    fun decode(map: Map<String, String>): SitaraSettings {
        val d = SitaraSettings(); val amoled = PURE_BLACK !in map && map[LEGACY_THEME] == "AMOLED"
        return SitaraSettings(
            darkMode = if (amoled) DarkMode.DARK else map.e(DARK, d.darkMode), pureBlack = amoled || map.b(PURE_BLACK, d.pureBlack),
            dynamicColor = map.b(DYNAMIC_COLOR, d.dynamicColor), accent = map.e(ACCENT, d.accent),
            artworkColorsAcrossApp = map.b(ARTWORK_ACROSS_APP, d.artworkColorsAcrossApp), surfaceTone = map.e(SURFACE_TONE, d.surfaceTone),
            reducedMotion = map.b(REDUCED_MOTION, d.reducedMotion),
            crossfadeSeconds = map[CROSSFADE]?.toIntOrNull()?.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS) ?: d.crossfadeSeconds,
            normalisation = map.b(NORMALISE, d.normalisation), targetLufs = map[TARGET_LUFS]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs,
            downloadOnWifiOnly = map.b(WIFI_ONLY, d.downloadOnWifiOnly), downloadCap = map.e(DOWNLOAD_CAP, d.downloadCap),
            downloadLikedSongs = map.b(DOWNLOAD_LIKED, d.downloadLikedSongs), skipSilence = map.b(SKIP_SILENCE, d.skipSilence), automix = map.b(AUTOMIX, d.automix),
            equaliser = EqualiserSettings(
                map.b(EQ_ON, d.equaliser.enabled), decodeBands(map[EQ_BANDS]) ?: d.equaliser.bandsDb,
                map[EQ_PREAMP]?.toIntOrNull()?.coerceIn(-GAIN, GAIN) ?: d.equaliser.preampDb,
                map.b(EQ_SYSTEM, d.equaliser.useSystem), map.unit(EQ_SPATIAL_WIDTH, d.equaliser.spatialWidth), map.unit(EQ_BASS_WARMTH, d.equaliser.bassWarmth),
            ),
            searchFilter = map.e(SEARCH_FILTER, d.searchFilter),
            recentSearches = map[RECENT_SEARCHES]?.lines()?.filter { it.isNotBlank() } ?: d.recentSearches,
            libraryLayout = map.e(LIBRARY_LAYOUT, d.libraryLayout), librarySort = map.e(LIBRARY_SORT, d.librarySort),
            pauseListeningHistory = map.b(PAUSE_HISTORY, d.pauseListeningHistory), wifiQuality = map.e(WIFI_QUALITY, d.wifiQuality), mobileQuality = map.e(MOBILE_QUALITY, d.mobileQuality),
            translationLanguage = map[TRANSLATION_LANGUAGE]?.takeIf { LANGUAGE_TAG.matches(it) } ?: d.translationLanguage,
            lyricsOffsetMs = map[LYRICS_OFFSET]?.toLongOrNull()?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS) ?: d.lyricsOffsetMs,
            ambientCanvas = map.b(AMBIENT_CANVAS, d.ambientCanvas), waveformScrubber = map.b(WAVEFORM_SCRUBBER, d.waveformScrubber),
            showTransliteration = map.b(SHOW_TRANSLITERATION, d.showTransliteration), lanConnectEnabled = map.b(LAN_CONNECT_ENABLED, d.lanConnectEnabled),
            pureBypass = map.b(PURE_BYPASS, d.pureBypass), surfaceMaterial = map.e(SURFACE_MATERIAL, d.surfaceMaterial),
            ambientIntensity = map.unit(AMBIENT_INTENSITY, d.ambientIntensity), vocalCut = map.unit(VOCAL_CUT, d.vocalCut), crossfeed = map.e(CROSSFEED, d.crossfeed),
            sponsorBlockEnabled = map.b(SPONSOR_BLOCK, d.sponsorBlockEnabled), playerArtStyle = map.e(PLAYER_ART_STYLE, d.playerArtStyle),
            autoEqProfile = map[AUTO_EQ_PROFILE]?.trim()?.takeIf { it.isNotEmpty() && it.length <= 64 && !it.any(Char::isISOControl) } ?: d.autoEqProfile,
        )
    }

    private const val GAIN = EqualiserSettings.MAX_GAIN_DB
    private val LANGUAGE_TAG = Regex("[a-z]{2,3}(-[A-Za-z0-9]{2,8})*")
    private fun Map<String, String>.b(k: String, d: Boolean) = this[k]?.toBooleanStrictOrNull() ?: d
    private fun Map<String, String>.unit(k: String, d: Float) = this[k]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: d
    private inline fun <reified E : Enum<E>> Map<String, String>.e(k: String, d: E) = this[k]?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: d
    private fun decodeBands(text: String?) = text?.split(',')?.map { it.toIntOrNull()?.coerceIn(-GAIN, GAIN) ?: return null }?.takeIf { it.size == EqualiserSettings.BAND_COUNT }
}
