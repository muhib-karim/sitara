package app.sitara.music.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class V5ModelsTest {
    @Test
    fun `every AutoEqProfile converts cleanly to valid EqualiserSettings`() {
        assertEquals(8, AutoEqProfile.entries.size)
        AutoEqProfile.entries.forEach { profile ->
            assertEquals(EqualiserSettings.BAND_COUNT, profile.bandsDb.size)
            assertTrue(profile.bandsDb.all { it in -EqualiserSettings.MAX_GAIN_DB..EqualiserSettings.MAX_GAIN_DB })
            assertTrue(profile.preampDb in -EqualiserSettings.MAX_GAIN_DB..EqualiserSettings.MAX_GAIN_DB)

            val base = EqualiserSettings(spatialWidth = 0.4f, bassWarmth = 0.25f)
            val eq = profile.toEqualiserSettings(base)
            assertTrue(eq.enabled)
            assertEquals(profile.bandsDb, eq.bandsDb)
            assertEquals(profile.preampDb, eq.preampDb)
            assertEquals(0.4f, eq.spatialWidth)
            assertEquals(0.25f, eq.bassWarmth)
        }
    }

    @Test
    fun `AudioOutputRoute and AudioSignalPath preserve defaults and route metadata`() {
        assertEquals(
            listOf(
                "USB DAC",
                "Wired Headphones",
                "Bluetooth LDAC",
                "Bluetooth aptX",
                "Bluetooth AAC",
                "Built-in Speaker",
            ),
            AudioOutputRoute.entries.map { it.label },
        )

        val defaultPath = AudioSignalPath(
            nodes = emptyList(),
            verdict = BitExactVerdict.PURE_PASSTHROUGH,
            verdictReason = "Pure",
        )
        assertNull(defaultPath.outputRoute)
        assertFalse(defaultPath.bitExactHardware)

        val usbPath = defaultPath.copy(
            outputRoute = AudioOutputRoute.USB_DAC,
            bitExactHardware = true,
        )
        assertEquals(AudioOutputRoute.USB_DAC, usbPath.outputRoute)
        assertTrue(usbPath.bitExactHardware)
    }

    @Test
    fun `SponsorCategory, SponsorSegment, PlayerArtStyle, and SitaraSettings v5 defaults`() {
        assertEquals(
            listOf("music_offtopic", "intro", "outro", "sponsor", "selfpromo", "interaction"),
            SponsorCategory.entries.map { it.apiName },
        )
        val seg = SponsorSegment(startMs = 1_200L, endMs = 14_800L, category = SponsorCategory.INTRO)
        assertEquals(1_200L, seg.startMs)
        assertEquals(14_800L, seg.endMs)
        assertEquals(SponsorCategory.INTRO, seg.category)

        assertEquals(
            listOf("Full-bleed", "Floating sleeve", "Vinyl turntable"),
            PlayerArtStyle.entries.map { it.label },
        )

        val defaults = SitaraSettings()
        assertTrue(defaults.sponsorBlockEnabled)
        assertEquals(PlayerArtStyle.FULL_BLEED, defaults.playerArtStyle)
        assertNull(defaults.autoEqProfile)
    }
}
