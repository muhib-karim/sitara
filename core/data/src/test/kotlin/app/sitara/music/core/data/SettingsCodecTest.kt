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
    @Test
    fun `round trips every field`() {
        val s = SitaraSettings(
            darkMode = DarkMode.DARK, pureBlack = true, dynamicColor = false, accent = AccentColor.TEAL, artworkColorsAcrossApp = true, surfaceTone = SurfaceTone.COOL, reducedMotion = true, crossfadeSeconds = 6, normalisation = false, targetLufs = -16f, downloadOnWifiOnly = false, downloadCap = DownloadCap.GB10, downloadLikedSongs = true, skipSilence = true, automix = true,
            equaliser = EqualiserSettings(enabled = true, bandsDb = listOf(-12, -7, 0, 1, 2, 3, 4, 5, 11, 12), preampDb = -5, useSystem = true, spatialWidth = 0.65f, bassWarmth = 0.4f),
            searchFilter = SearchFilter.PLAYLISTS, recentSearches = listOf("lo-fi beats", "Jazz, piano"),
            libraryLayout = LibraryLayout.LIST, librarySort = LibrarySort.MOST_PLAYED, pauseListeningHistory = true,
            wifiQuality = AudioQuality.NORMAL, mobileQuality = AudioQuality.DATA_SAVER, translationLanguage = "ur", lyricsOffsetMs = -2_500,
            ambientCanvas = true, waveformScrubber = true, showTransliteration = true, lanConnectEnabled = true, pureBypass = true,
            sponsorBlockEnabled = false, playerArtStyle = PlayerArtStyle.VINYL, autoEqProfile = AutoEqProfile.HARMAN_REFERENCE.name,
        )
        assertEquals(s, SettingsCodec.decode(SettingsCodec.encode(s)))
    }

    @Test
    fun `every download cap round trips, and an unknown one falls back to no cap`() {
        DownloadCap.entries.forEach { cap ->
            assertEquals(cap, SettingsCodec.decode(SettingsCodec.encode(SitaraSettings(downloadCap = cap))).downloadCap)
        }
        assertEquals(DownloadCap.OFF, SettingsCodec.decode(mapOf(SettingsCodec.DOWNLOAD_CAP to "")).downloadCap)
        assertEquals(DownloadCap.OFF, SettingsCodec.decode(mapOf(SettingsCodec.DOWNLOAD_CAP to "TERABYTE")).downloadCap)
        assertEquals(DownloadCap.OFF, SettingsCodec.decode(mapOf(SettingsCodec.DOWNLOAD_CAP to "gb2")).downloadCap)
    }

    @Test
    fun `the translation language picked is kept, and none means the app's language`() {
        assertEquals("bn", SettingsCodec.decode(SettingsCodec.encode(SitaraSettings(translationLanguage = "bn"))).translationLanguage)
        assertEquals(null, SettingsCodec.decode(SettingsCodec.encode(SitaraSettings())).translationLanguage)
        assertEquals(null, SettingsCodec.decode(mapOf(SettingsCodec.TRANSLATION_LANGUAGE to " ")).translationLanguage)
        assertEquals(null, SettingsCodec.decode(mapOf(SettingsCodec.TRANSLATION_LANGUAGE to "not a language!")).translationLanguage)
    }

    @Test
    fun `the lyrics offset is kept within five seconds, and a corrupt value reads as no offset`() {
        assertEquals(-2_500, SettingsCodec.decode(SettingsCodec.encode(SitaraSettings(lyricsOffsetMs = -2_500))).lyricsOffsetMs)
        assertEquals(1_000, SettingsCodec.decode(mapOf(SettingsCodec.LYRICS_OFFSET to "1000")).lyricsOffsetMs)
        assertEquals(SitaraSettings.MAX_LYRICS_OFFSET_MS, SettingsCodec.decode(mapOf(SettingsCodec.LYRICS_OFFSET to "999999")).lyricsOffsetMs)
        assertEquals(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SettingsCodec.decode(mapOf(SettingsCodec.LYRICS_OFFSET to "-999999")).lyricsOffsetMs)
        assertEquals(0, SettingsCodec.decode(mapOf(SettingsCodec.LYRICS_OFFSET to "soon")).lyricsOffsetMs)
        assertEquals(0, SettingsCodec.decode(emptyMap()).lyricsOffsetMs)
    }

    @Test
    fun `every equaliser preset round trips and is still recognised`() {
        EqualiserPreset.entries.forEach { preset ->
            val s = SitaraSettings(equaliser = EqualiserSettings().withPreset(preset))
            assertEquals(preset, SettingsCodec.decode(SettingsCodec.encode(s)).equaliser.preset)
        }
    }

    @Test
    fun `a corrupt equaliser falls back to flat bands, clamping gains`() {
        val decoded = { bands: String -> SettingsCodec.decode(mapOf(SettingsCodec.EQ_BANDS to bands, SettingsCodec.EQ_PREAMP to "40")).equaliser }
        assertEquals(EqualiserSettings().bandsDb, decoded("1,2,3").bandsDb)
        assertEquals(EqualiserSettings().bandsDb, decoded("1,2,3,4,5,6,7,8,9,x").bandsDb)
        assertEquals(EqualiserSettings().bandsDb, decoded("1,2,3,4,5,6,7,8,9,10,11").bandsDb)
        assertEquals(listOf(12, -12, 0, 0, 0, 0, 0, 0, 0, 3), decoded("99,-99,0,0,0,0,0,0,0,3").bandsDb)
        assertEquals(12, decoded("").preampDb)
        assertEquals(false, decoded("").enabled)
    }

    @Test
    fun `empty storage gives defaults`() {
        assertEquals(SitaraSettings(), SettingsCodec.decode(emptyMap()))
    }

    @Test
    fun `a fresh install follows the system theme with wallpaper colours and the saffron accent`() {
        val s = SettingsCodec.decode(emptyMap())
        assertEquals(DarkMode.SYSTEM, s.darkMode)
        assertEquals(false, s.pureBlack)
        assertEquals(true, s.dynamicColor)
        assertEquals(AccentColor.SAFFRON, s.accent)
        assertEquals(false, s.artworkColorsAcrossApp)
    }

    @Test
    fun `the old AMOLED colour choice becomes pure black in the dark theme, once`() {
        val legacy = SettingsCodec.decode(mapOf(SettingsCodec.LEGACY_THEME to "AMOLED", SettingsCodec.DARK to "SYSTEM"))
        assertEquals(true, legacy.pureBlack)
        assertEquals(DarkMode.DARK, legacy.darkMode)
        // Once the new keys are written, the left-over old key no longer decides anything.
        val rewritten = SettingsCodec.encode(legacy.copy(pureBlack = false, darkMode = DarkMode.LIGHT)) + (SettingsCodec.LEGACY_THEME to "AMOLED")
        assertEquals(false, SettingsCodec.decode(rewritten).pureBlack)
        assertEquals(DarkMode.LIGHT, SettingsCodec.decode(rewritten).darkMode)
        assertEquals(false, SettingsCodec.decode(mapOf(SettingsCodec.LEGACY_THEME to "ARTWORK")).pureBlack)
    }

    @Test
    fun `downloads wait for wifi unless the listener allows mobile data`() {
        assertEquals(true, SettingsCodec.decode(emptyMap()).downloadOnWifiOnly)
        assertEquals(true, SettingsCodec.decode(mapOf(SettingsCodec.WIFI_ONLY to "maybe")).downloadOnWifiOnly)
        assertEquals(false, SettingsCodec.decode(mapOf(SettingsCodec.WIFI_ONLY to "false")).downloadOnWifiOnly)
    }

    @Test
    fun `liked songs download only when the listener turned it on, and a corrupt value reads as off`() {
        assertEquals(false, SettingsCodec.decode(emptyMap()).downloadLikedSongs)
        assertEquals(false, SettingsCodec.decode(mapOf(SettingsCodec.DOWNLOAD_LIKED to "yes")).downloadLikedSongs)
        assertEquals(true, SettingsCodec.decode(mapOf(SettingsCodec.DOWNLOAD_LIKED to "true")).downloadLikedSongs)
        assertEquals(true, SettingsCodec.decode(SettingsCodec.encode(SitaraSettings(downloadLikedSongs = true))).downloadLikedSongs)
    }

    @Test
    fun `listening history is kept unless the listener paused it`() {
        assertEquals(false, SettingsCodec.decode(emptyMap()).pauseListeningHistory)
        assertEquals(true, SettingsCodec.decode(mapOf(SettingsCodec.PAUSE_HISTORY to "true")).pauseListeningHistory)
    }

    @Test
    fun `skip silence is off unless the listener turned it on`() {
        assertEquals(false, SettingsCodec.decode(emptyMap()).skipSilence)
        assertEquals(false, SettingsCodec.decode(mapOf(SettingsCodec.SKIP_SILENCE to "1")).skipSilence)
        assertEquals(true, SettingsCodec.decode(mapOf(SettingsCodec.SKIP_SILENCE to "true")).skipSilence)
    }

    @Test
    fun `surfaces stay neutral unless a tone was picked, and an unknown tone reads as neutral`() {
        assertEquals(SurfaceTone.NEUTRAL, SettingsCodec.decode(emptyMap()).surfaceTone)
        assertEquals(SurfaceTone.NEUTRAL, SettingsCodec.decode(mapOf(SettingsCodec.SURFACE_TONE to "PLAID")).surfaceTone)
        assertEquals(SurfaceTone.INK, SettingsCodec.decode(mapOf(SettingsCodec.SURFACE_TONE to "INK")).surfaceTone)
    }

    @Test
    fun `automix is off unless the listener turned it on, and a corrupt value reads as off`() {
        assertEquals(false, SettingsCodec.decode(emptyMap()).automix)
        assertEquals(false, SettingsCodec.decode(mapOf(SettingsCodec.AUTOMIX to "yes")).automix)
        assertEquals(true, SettingsCodec.decode(mapOf(SettingsCodec.AUTOMIX to "true")).automix)
    }

    @Test
    fun `search starts on Songs with no recent searches, and Library as a grid of what was added last`() {
        val s = SettingsCodec.decode(emptyMap())
        assertEquals(SearchFilter.SONGS, s.searchFilter)
        assertEquals(emptyList<String>(), s.recentSearches)
        assertEquals(LibraryLayout.GRID, s.libraryLayout)
        assertEquals(LibrarySort.RECENTLY_ADDED, s.librarySort)
    }

    @Test
    fun `no recent searches round trip as none, and blank lines are not searches`() {
        assertEquals(emptyList<String>(), SettingsCodec.decode(SettingsCodec.encode(SitaraSettings())).recentSearches)
        assertEquals(listOf("a", "b"), SettingsCodec.decode(mapOf(SettingsCodec.RECENT_SEARCHES to "a\n\n  \nb")).recentSearches)
    }

    @Test
    fun `corrupt values fall back or clamp`() {
        val s = SettingsCodec.decode(
            mapOf(
                SettingsCodec.ACCENT to "NEON",
                SettingsCodec.DYNAMIC_COLOR to "on",
                SettingsCodec.REDUCED_MOTION to "yes",
                SettingsCodec.CROSSFADE to "99",
                SettingsCodec.TARGET_LUFS to "3",
                SettingsCodec.SEARCH_FILTER to "VIDEOS",
                SettingsCodec.LIBRARY_LAYOUT to "TILES",
                SettingsCodec.LIBRARY_SORT to "",
            ),
        )
        assertEquals(AccentColor.SAFFRON, s.accent)
        assertEquals(true, s.dynamicColor)
        assertEquals(false, s.reducedMotion)
        assertEquals(12, s.crossfadeSeconds)
        assertEquals(-14f, s.targetLufs)
        assertEquals(SearchFilter.SONGS, s.searchFilter)
        assertEquals(LibraryLayout.GRID, s.libraryLayout)
        assertEquals(LibrarySort.RECENTLY_ADDED, s.librarySort)
    }

    @Test
    fun `flagship visual defaults match liquid glass capsule scrubber and corrupt values fall back`() {
        val defaults = SettingsCodec.decode(emptyMap())
        assertEquals(true, defaults.ambientCanvas)
        assertEquals(false, defaults.waveformScrubber)
        assertEquals(false, defaults.showTransliteration)
        assertEquals(false, defaults.lanConnectEnabled)
        assertEquals(false, defaults.pureBypass)
        assertEquals(0f, defaults.equaliser.spatialWidth)
        assertEquals(0f, defaults.equaliser.bassWarmth)

        val toggled = SitaraSettings(
            ambientCanvas = false,
            waveformScrubber = true,
            showTransliteration = true,
            lanConnectEnabled = true,
            pureBypass = true,
            equaliser = EqualiserSettings(enabled = true, spatialWidth = 0.7f, bassWarmth = 0.35f),
        )
        val roundTripped = SettingsCodec.decode(SettingsCodec.encode(toggled))
        assertEquals(false, roundTripped.ambientCanvas)
        assertEquals(true, roundTripped.waveformScrubber)
        assertEquals(true, roundTripped.showTransliteration)
        assertEquals(true, roundTripped.lanConnectEnabled)
        assertEquals(true, roundTripped.pureBypass)
        assertEquals(0.7f, roundTripped.equaliser.spatialWidth)
        assertEquals(0.35f, roundTripped.equaliser.bassWarmth)

        val corrupt = SettingsCodec.decode(
            mapOf(
                SettingsCodec.AMBIENT_CANVAS to "yes",
                SettingsCodec.WAVEFORM_SCRUBBER to "1",
                SettingsCodec.SHOW_TRANSLITERATION to "on",
                SettingsCodec.LAN_CONNECT_ENABLED to "",
                SettingsCodec.PURE_BYPASS to "yes",
                SettingsCodec.EQ_SPATIAL_WIDTH to "NaN",
                SettingsCodec.EQ_BASS_WARMTH to "2.5",
            ),
        )
        assertEquals(true, corrupt.ambientCanvas)
        assertEquals(false, corrupt.waveformScrubber)
        assertEquals(false, corrupt.showTransliteration)
        assertEquals(false, corrupt.lanConnectEnabled)
        assertEquals(false, corrupt.pureBypass)
        assertEquals(0f, corrupt.equaliser.spatialWidth)
        assertEquals(1f, corrupt.equaliser.bassWarmth)
    }

    @Test
    fun `model rejects out of range crossfade`() {
        assertThrows(IllegalArgumentException::class.java) { SitaraSettings(crossfadeSeconds = 13) }
    }

    @Test
    fun `v5 sponsor block, player art style, and auto eq profile round trip and guard corrupt values`() {
        val defaults = SettingsCodec.decode(emptyMap())
        assertEquals(true, defaults.sponsorBlockEnabled)
        assertEquals(PlayerArtStyle.FULL_BLEED, defaults.playerArtStyle)
        assertEquals(null, defaults.autoEqProfile)

        PlayerArtStyle.entries.forEach { style ->
            val encoded = SettingsCodec.encode(SitaraSettings(playerArtStyle = style))
            assertEquals(style, SettingsCodec.decode(encoded).playerArtStyle)
        }
        AutoEqProfile.entries.forEach { profile ->
            val encoded = SettingsCodec.encode(SitaraSettings(autoEqProfile = profile.name, sponsorBlockEnabled = false))
            val decoded = SettingsCodec.decode(encoded)
            assertEquals(profile.name, decoded.autoEqProfile)
            assertEquals(false, decoded.sponsorBlockEnabled)
        }

        val corrupt = SettingsCodec.decode(
            mapOf(
                SettingsCodec.SPONSOR_BLOCK to "yes",
                SettingsCodec.PLAYER_ART_STYLE to "HOLOGRAM",
                SettingsCodec.AUTO_EQ_PROFILE to "   ",
            ),
        )
        assertEquals(true, corrupt.sponsorBlockEnabled)
        assertEquals(PlayerArtStyle.FULL_BLEED, corrupt.playerArtStyle)
        assertEquals(null, corrupt.autoEqProfile)

        val badControl = SettingsCodec.decode(mapOf(SettingsCodec.AUTO_EQ_PROFILE to "bad\nprofile"))
        assertEquals(null, badControl.autoEqProfile)
    }
}
