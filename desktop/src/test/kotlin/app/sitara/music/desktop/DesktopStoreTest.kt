package app.sitara.music.desktop

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.source.fake.SampleCatalog
import com.grack.nanojson.JsonParser
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir

class DesktopStoreTest {
    @Test
    fun `persists and reloads full desktop state round trip`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir, clock = { 1_700_000_000_000L })
        val tracks = SampleCatalog.tracks.take(3)
        val album = SampleCatalog.albums.first()
        val artist = SampleCatalog.artists.first()
        val playlist = UserPlaylist(id = 42L, name = "Late Studio", tracks = tracks)
        val settings = SitaraSettings(
            darkMode = DarkMode.DARK,
            pureBlack = true,
            accent = AccentColor.TEAL,
            surfaceTone = SurfaceTone.COOL,
            crossfadeSeconds = 6,
            automix = true,
            equaliser = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST),
            wifiQuality = AudioQuality.HIGH,
            lyricsOffsetMs = -500L,
        )
        val original = DesktopAppData(
            likedTracks = tracks.take(2),
            likedAtMs = mapOf(tracks[0].id to 100L, tracks[1].id to 200L),
            savedAlbums = listOf(album),
            savedArtists = listOf(artist),
            playlists = listOf(playlist),
            recentSearches = listOf("Starlit", "Lumen Drift"),
            playHistory = listOf(Listen(tracks[0], startedAtMs = 1_700_000_000_000L, listenedMs = 180_000L)),
            settings = settings,
            transliterationEnabled = false,
            languageCode = DesktopLanguage.BENGALI.code,
            volume = 0.62f,
            autoEqProfile = AutoEqProfile.HD650,
            sponsorBlockEnabled = false,
            discordRpcEnabled = true,
            savedQueue = SavedQueue(
                tracks = tracks,
                currentIndex = 1,
                positionMs = 45_000L,
                repeatMode = RepeatMode.ALL,
                unshuffledOrder = listOf(2, 0, 1),
            ),
        )

        store.save(original)
        val reloaded = store.load()

        assertEquals(original.likedTracks.map { it.id }, reloaded.likedTracks.map { it.id })
        assertEquals(original.likedAtMs, reloaded.likedAtMs)
        assertEquals(listOf(album.id), reloaded.savedAlbums.map { it.id })
        assertEquals(listOf(artist.id), reloaded.savedArtists.map { it.id })
        assertEquals(1, reloaded.playlists.size)
        assertEquals("Late Studio", reloaded.playlists.first().name)
        assertEquals(tracks.map { it.id }, reloaded.playlists.first().tracks.map { it.id })
        assertEquals(listOf("Starlit", "Lumen Drift"), reloaded.recentSearches)
        assertEquals(1, reloaded.playHistory.size)
        assertEquals(180_000L, reloaded.playHistory.first().listenedMs)
        assertTrue(reloaded.settings.pureBlack)
        assertEquals(AccentColor.TEAL, reloaded.settings.accent)
        assertEquals(SurfaceTone.COOL, reloaded.settings.surfaceTone)
        assertEquals(EqualiserPreset.BASS_BOOST.bandsDb, reloaded.settings.equaliser.bandsDb)
        assertEquals(-500L, reloaded.settings.lyricsOffsetMs)
        assertFalse(reloaded.transliterationEnabled)
        assertEquals(DesktopLanguage.BENGALI.code, reloaded.languageCode)
        assertEquals(0.62f, reloaded.volume, 0.001f)
        assertEquals(AutoEqProfile.HD650, reloaded.autoEqProfile)
        assertFalse(reloaded.sponsorBlockEnabled)
        assertTrue(reloaded.discordRpcEnabled)
        assertEquals("7.0.0", DesktopStore.APP_VERSION)
        assertNotNull(reloaded.savedQueue)
        assertEquals(1, reloaded.savedQueue?.currentIndex)
        assertEquals(45_000L, reloaded.savedQueue?.positionMs)
        assertEquals(RepeatMode.ALL, reloaded.savedQueue?.repeatMode)
        assertEquals(listOf(2, 0, 1), reloaded.savedQueue?.unshuffledOrder)
    }

    @Test
    fun `corrupt or truncated state file falls back cleanly to defaults`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir)
        Files.createDirectories(tempDir)
        Files.writeString(store.stateFile, "{not valid json [[[", StandardCharsets.UTF_8)

        val recovered = store.load()
        assertTrue(recovered.likedTracks.isEmpty())
        assertTrue(recovered.playlists.isEmpty())
        assertEquals(DarkMode.DARK, recovered.settings.darkMode)
        assertEquals(0.85f, recovered.volume, 0.001f)
    }

    @Test
    fun `exports and imports Sitara Android-compatible JSON backups`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir, clock = { 1_710_000_000_000L })
        val tracks = SampleCatalog.tracks.take(4)
        val sourceData = DesktopAppData(
            likedTracks = tracks.take(2),
            likedAtMs = mapOf(tracks[0].id to 11L, tracks[1].id to 22L),
            savedAlbums = listOf(SampleCatalog.albums.first()),
            savedArtists = listOf(SampleCatalog.artists.first()),
            playlists = listOf(UserPlaylist(1L, "Orbit Mix", tracks)),
            recentSearches = listOf("Marigold"),
            playHistory = listOf(Listen(tracks[2], 1_710_000_000_000L, 120_000L)),
            settings = SitaraSettings(
                darkMode = DarkMode.LIGHT,
                accent = AccentColor.ROSE,
                surfaceTone = SurfaceTone.WARM,
                equaliser = EqualiserSettings().withPreset(EqualiserPreset.VOCAL),
                lyricsOffsetMs = 1_000L,
            ),
            transliterationEnabled = true,
            languageCode = DesktopLanguage.BENGALI.code,
            autoEqProfile = AutoEqProfile.HARMAN_2019,
            sponsorBlockEnabled = false,
            discordRpcEnabled = true,
        )

        val backupPath = tempDir.resolve("sitara-backup.json")
        val exportedSummary = store.exportBackupToFile(backupPath, sourceData)
        assertEquals(DesktopBackupSummary(likedSongs = 2, playlists = 1, plays = 1), exportedSummary)

        val rawJson = JsonParser.`object`().from(Files.readString(backupPath, StandardCharsets.UTF_8))
        assertEquals(DesktopStore.BACKUP_FORMAT, rawJson.getString("format"))
        assertEquals(DesktopStore.BACKUP_SCHEMA_VERSION, rawJson.getInt("schemaVersion"))
        assertEquals("ROSE", rawJson.getObject("settings").getString("accent"))
        assertEquals("WARM", rawJson.getObject("settings").getString("surface_tone"))

        val imported = store.importBackupFromFile(backupPath)
        assertEquals(exportedSummary, imported.summary)
        assertEquals(sourceData.likedTracks.map { it.id }, imported.data.likedTracks.map { it.id })
        assertEquals("Orbit Mix", imported.data.playlists.first().name)
        assertEquals(AccentColor.ROSE, imported.data.settings.accent)
        assertEquals(SurfaceTone.WARM, imported.data.settings.surfaceTone)
        assertEquals(EqualiserPreset.VOCAL.bandsDb, imported.data.settings.equaliser.bandsDb)
        assertEquals(1_000L, imported.data.settings.lyricsOffsetMs)
        assertEquals(DesktopLanguage.BENGALI.code, imported.data.languageCode)
        assertEquals(AutoEqProfile.HARMAN_2019, imported.data.autoEqProfile)
        assertFalse(imported.data.sponsorBlockEnabled)
        assertTrue(imported.data.discordRpcEnabled)
    }

    @Test
    fun `rejects invalid, damaged, and newer-version backup payloads`(@TempDir tempDir: Path) {
        val store = DesktopStore(configDir = tempDir)

        val notBackup = assertThrows(DesktopBackupException::class.java) {
            store.importBackup("""{"hello":"world"}""")
        }
        assertEquals(DesktopBackupProblem.NOT_A_BACKUP, notBackup.problem)

        val damaged = assertThrows(DesktopBackupException::class.java) {
            store.importBackup("""{"format":"sitara-backup","schemaVersion":2,"liked":""")
        }
        assertEquals(DesktopBackupProblem.DAMAGED, damaged.problem)

        val newer = assertThrows(DesktopBackupException::class.java) {
            store.importBackup("""{"format":"sitara-backup","schemaVersion":99}""")
        }
        assertEquals(DesktopBackupProblem.NEWER_VERSION, newer.problem)
    }

    @Test
    fun `resolves OS-standard config directories across Linux macOS and Windows`() {
        val linuxDefault = DesktopStore.defaultConfigDir(
            osName = "Linux",
            userHome = "/home/tester",
            env = emptyMap(),
        )
        assertTrue(linuxDefault.toString().endsWith(".config/sitara") || linuxDefault.toString().endsWith(".config\\sitara"))

        val macDir = DesktopStore.defaultConfigDir(
            osName = "Mac OS X",
            userHome = "/Users/tester",
            env = emptyMap(),
        )
        assertTrue(macDir.toString().contains("Application Support"))
        assertTrue(macDir.toString().endsWith("Sitara"))

        val winDir = DesktopStore.defaultConfigDir(
            osName = "Windows 11",
            userHome = "C:/Users/tester",
            env = mapOf("APPDATA" to "C:/Users/tester/AppData/Roaming"),
        )
        assertTrue(winDir.toString().endsWith("Sitara"))
    }
}
