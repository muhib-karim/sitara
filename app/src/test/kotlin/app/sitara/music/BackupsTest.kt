package app.sitara.music

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.SettingsRepository
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.library.RoomPlaylists
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.feature.settings.BackupStatus
import io.mockk.coEvery
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupsTest {
    @Test fun settingsFailureReportsThatTheLibraryWasRestored() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, SitaraDatabase::class.java).allowMainThreadQueries().build()
        try {
            val playlists = RoomPlaylists(db.playlists())
            playlists.create("In backup")
            val backups = LibraryBackups(db.backup())
            val text = backups.export(emptyMap(), "1.0.0").text
            playlists.create("Replaced")
            val uri = Uri.parse("content://backup/restore")
            shadowOf(context.contentResolver).registerInputStream(uri, text.byteInputStream())
            val settings = mockk<SettingsRepository>()
            coEvery { settings.update(any()) } throws IOException("settings storage unavailable")
            val controller = Backups(this, backups, settings, context.contentResolver)
            controller.restore(uri.toString())
            val result = controller.state.first { it != BackupStatus.Working }
            assertEquals(listOf("In backup"), playlists.all.first().map { it.name })
            assertEquals(BackupStatus.LibraryRestoredSettingsFailed, result)
        } finally {
            db.close()
        }
    }
}
