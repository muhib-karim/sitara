package app.sitara.music.core.data

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.AutoEqProfile
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class SettingsCodecTest {
    private val c = SettingsCodec
    private fun dec(vararg pairs: Pair<String, String>) = c.decode(pairs.toMap())
    private fun rt(s: SitaraSettings = SitaraSettings()) = c.decode(c.encode(s))

    @Test
    fun `round trips every field`() {
        val s = SitaraSettings(
            darkMode = DarkMode.DARK, pureBlack = true, dynamicColor = false, accent = AccentColor.TEAL, artworkColorsAcrossApp = true, surfaceTone = SurfaceTone.COOL, reducedMotion = true, crossfadeSeconds = 6, normalisation = false, targetLufs = -16f, downloadOnWifiOnly = false, downloadCap = DownloadCap.GB10, downloadLikedSongs = true, skipSilence = true, automix = true,
            equaliser = EqualiserSettings(enabled = true, bandsDb = listOf(-12, -7, 0, 1, 2, 3, 4, 5, 11, 12), preampDb = -5, useSystem = true, spatialWidth = 0.65f, bassWarmth = 0.4f),
            searchFilter = SearchFilter.PLAYLISTS, recentSearches = listOf("lo-fi beats", "Jazz, piano"), libraryLayout = LibraryLayout.LIST, librarySort = LibrarySort.MOST_PLAYED, pauseListeningHistory = true,
            wifiQuality = AudioQuality.NORMAL, mobileQuality = AudioQuality.DATA_SAVER, translationLanguage = "ur", lyricsOffsetMs = -2_500,
            ambientCanvas = true, waveformScrubber = true, showTransliteration = true, lanConnectEnabled = true, pureBypass = true, sponsorBlockEnabled = false, playerArtStyle = PlayerArtStyle.VINYL, autoEqProfile = AutoEqProfile.HARMAN_REFERENCE.name,
        )
        assertEquals(s, rt(s))
    }

    @Test fun `every download cap round trips, and an unknown one falls back to no cap`() { DownloadCap.entries.forEach { assertEquals(it, rt(SitaraSettings(downloadCap = it)).downloadCap) }; listOf("", "TERABYTE", "gb2").forEach { assertEquals(DownloadCap.OFF, dec(c.DOWNLOAD_CAP to it).downloadCap) } }
    @Test fun `the translation language picked is kept, and none means the app's language`() { assertEquals("bn", rt(SitaraSettings(translationLanguage = "bn")).translationLanguage); assertEquals(null, rt().translationLanguage); listOf(" ", "not a language!").forEach { assertEquals(null, dec(c.TRANSLATION_LANGUAGE to it).translationLanguage) } }
    @Test fun `the lyrics offset is kept within five seconds, and a corrupt value reads as no offset`() { assertEquals(-2_500, rt(SitaraSettings(lyricsOffsetMs = -2_500)).lyricsOffsetMs); assertEquals(1_000, dec(c.LYRICS_OFFSET to "1000").lyricsOffsetMs); assertEquals(SitaraSettings.MAX_LYRICS_OFFSET_MS, dec(c.LYRICS_OFFSET to "999999").lyricsOffsetMs); assertEquals(-SitaraSettings.MAX_LYRICS_OFFSET_MS, dec(c.LYRICS_OFFSET to "-999999").lyricsOffsetMs); assertEquals(0, dec(c.LYRICS_OFFSET to "soon").lyricsOffsetMs); assertEquals(0, dec().lyricsOffsetMs) }
    @Test fun `every equaliser preset round trips and is still recognised`() = EqualiserPreset.entries.forEach { assertEquals(it, rt(SitaraSettings(equaliser = EqualiserSettings().withPreset(it))).equaliser.preset) }
    @Test fun `a corrupt equaliser falls back to flat bands, clamping gains`() { val d = { b: String -> dec(c.EQ_BANDS to b, c.EQ_PREAMP to "40").equaliser }; listOf("1,2,3", "1,2,3,4,5,6,7,8,9,x", "1,2,3,4,5,6,7,8,9,10,11").forEach { assertEquals(EqualiserSettings().bandsDb, d(it).bandsDb) }; assertEquals(listOf(12, -12, 0, 0, 0, 0, 0, 0, 0, 3), d("99,-99,0,0,0,0,0,0,0,3").bandsDb); assertEquals(12, d("").preampDb); assertEquals(false, d("").enabled) }
    @Test fun `empty storage gives defaults`() = assertEquals(SitaraSettings(), dec())
    @Test fun `a fresh install follows the system theme with wallpaper colours and the saffron accent`() = dec().let { assertEquals(DarkMode.SYSTEM, it.darkMode); assertEquals(false, it.pureBlack); assertEquals(true, it.dynamicColor); assertEquals(AccentColor.SAFFRON, it.accent); assertEquals(false, it.artworkColorsAcrossApp) }
    @Test fun `the old AMOLED colour choice becomes pure black in the dark theme, once`() { val legacy = dec(c.LEGACY_THEME to "AMOLED", c.DARK to "SYSTEM"); assertEquals(true, legacy.pureBlack); assertEquals(DarkMode.DARK, legacy.darkMode); val rewritten = c.decode(c.encode(legacy.copy(pureBlack = false, darkMode = DarkMode.LIGHT)) + (c.LEGACY_THEME to "AMOLED")); assertEquals(false, rewritten.pureBlack); assertEquals(DarkMode.LIGHT, rewritten.darkMode); assertEquals(false, dec(c.LEGACY_THEME to "ARTWORK").pureBlack) }
    @Test fun `downloads wait for wifi unless the listener allows mobile data`() { assertEquals(true, dec().downloadOnWifiOnly); assertEquals(true, dec(c.WIFI_ONLY to "maybe").downloadOnWifiOnly); assertEquals(false, dec(c.WIFI_ONLY to "false").downloadOnWifiOnly) }
    @Test fun `liked songs download only when the listener turned it on, and a corrupt value reads as off`() { assertEquals(false, dec().downloadLikedSongs); assertEquals(false, dec(c.DOWNLOAD_LIKED to "yes").downloadLikedSongs); assertEquals(true, dec(c.DOWNLOAD_LIKED to "true").downloadLikedSongs); assertEquals(true, rt(SitaraSettings(downloadLikedSongs = true)).downloadLikedSongs) }
    @Test fun `listening history is kept unless the listener paused it`() { assertEquals(false, dec().pauseListeningHistory); assertEquals(true, dec(c.PAUSE_HISTORY to "true").pauseListeningHistory) }
    @Test fun `skip silence is off unless the listener turned it on`() { assertEquals(false, dec().skipSilence); assertEquals(false, dec(c.SKIP_SILENCE to "1").skipSilence); assertEquals(true, dec(c.SKIP_SILENCE to "true").skipSilence) }
    @Test fun `surfaces stay neutral unless a tone was picked, and an unknown tone reads as neutral`() { assertEquals(SurfaceTone.NEUTRAL, dec().surfaceTone); assertEquals(SurfaceTone.NEUTRAL, dec(c.SURFACE_TONE to "PLAID").surfaceTone); assertEquals(SurfaceTone.INK, dec(c.SURFACE_TONE to "INK").surfaceTone) }
    @Test fun `automix is off unless the listener turned it on, and a corrupt value reads as off`() { assertEquals(false, dec().automix); assertEquals(false, dec(c.AUTOMIX to "yes").automix); assertEquals(true, dec(c.AUTOMIX to "true").automix) }
    @Test fun `search starts on Songs with no recent searches, and Library as a grid of what was added last`() = dec().let { assertEquals(SearchFilter.SONGS, it.searchFilter); assertEquals(emptyList<String>(), it.recentSearches); assertEquals(LibraryLayout.GRID, it.libraryLayout); assertEquals(LibrarySort.RECENTLY_ADDED, it.librarySort) }
    @Test fun `no recent searches round trip as none, and blank lines are not searches`() { assertEquals(emptyList<String>(), rt().recentSearches); assertEquals(listOf("a", "b"), dec(c.RECENT_SEARCHES to "a\n\n  \nb").recentSearches) }
    @Test fun `corrupt values fall back or clamp`() = dec(c.ACCENT to "NEON", c.DYNAMIC_COLOR to "on", c.REDUCED_MOTION to "yes", c.CROSSFADE to "99", c.TARGET_LUFS to "3", c.SEARCH_FILTER to "VIDEOS", c.LIBRARY_LAYOUT to "TILES", c.LIBRARY_SORT to "").let { assertEquals(AccentColor.SAFFRON, it.accent); assertEquals(true, it.dynamicColor); assertEquals(false, it.reducedMotion); assertEquals(12, it.crossfadeSeconds); assertEquals(-14f, it.targetLufs); assertEquals(SearchFilter.SONGS, it.searchFilter); assertEquals(LibraryLayout.GRID, it.libraryLayout); assertEquals(LibrarySort.RECENTLY_ADDED, it.librarySort) }
    @Test fun `flagship visual defaults match liquid glass capsule scrubber and corrupt values fall back`() {
        dec().let { assertEquals(true, it.ambientCanvas); assertEquals(false, it.waveformScrubber); assertEquals(false, it.showTransliteration); assertEquals(false, it.lanConnectEnabled); assertEquals(false, it.pureBypass); assertEquals(0f, it.equaliser.spatialWidth); assertEquals(0f, it.equaliser.bassWarmth) }
        rt(SitaraSettings(ambientCanvas = false, waveformScrubber = true, showTransliteration = true, lanConnectEnabled = true, pureBypass = true, equaliser = EqualiserSettings(enabled = true, spatialWidth = 0.7f, bassWarmth = 0.35f))).let { assertEquals(false, it.ambientCanvas); assertEquals(true, it.waveformScrubber); assertEquals(true, it.showTransliteration); assertEquals(true, it.lanConnectEnabled); assertEquals(true, it.pureBypass); assertEquals(0.7f, it.equaliser.spatialWidth); assertEquals(0.35f, it.equaliser.bassWarmth) }
        dec(c.AMBIENT_CANVAS to "yes", c.WAVEFORM_SCRUBBER to "1", c.SHOW_TRANSLITERATION to "on", c.LAN_CONNECT_ENABLED to "", c.PURE_BYPASS to "yes", c.EQ_SPATIAL_WIDTH to "NaN", c.EQ_BASS_WARMTH to "2.5").let { assertEquals(true, it.ambientCanvas); assertEquals(false, it.waveformScrubber); assertEquals(false, it.showTransliteration); assertEquals(false, it.lanConnectEnabled); assertEquals(false, it.pureBypass); assertEquals(0f, it.equaliser.spatialWidth); assertEquals(1f, it.equaliser.bassWarmth) }
    }
    @Test fun `model rejects out of range crossfade`() { assertThrows(IllegalArgumentException::class.java) { SitaraSettings(crossfadeSeconds = 13) } }
    @Test fun `v5 sponsor block, player art style, and auto eq profile round trip and guard corrupt values`() {
        dec().let { assertEquals(true, it.sponsorBlockEnabled); assertEquals(PlayerArtStyle.FULL_BLEED, it.playerArtStyle); assertEquals(null, it.autoEqProfile) }
        PlayerArtStyle.entries.forEach { assertEquals(it, rt(SitaraSettings(playerArtStyle = it)).playerArtStyle) }
        AutoEqProfile.entries.forEach { rt(SitaraSettings(autoEqProfile = it.name, sponsorBlockEnabled = false)).let { d -> assertEquals(it.name, d.autoEqProfile); assertEquals(false, d.sponsorBlockEnabled) } }
        dec(c.SPONSOR_BLOCK to "yes", c.PLAYER_ART_STYLE to "HOLOGRAM", c.AUTO_EQ_PROFILE to "   ").let { assertEquals(true, it.sponsorBlockEnabled); assertEquals(PlayerArtStyle.FULL_BLEED, it.playerArtStyle); assertEquals(null, it.autoEqProfile) }
        assertEquals(null, dec(c.AUTO_EQ_PROFILE to "bad\nprofile").autoEqProfile)
    }
}
