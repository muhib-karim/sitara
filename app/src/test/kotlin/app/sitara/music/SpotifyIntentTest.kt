package app.sitara.music

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpotifyIntentTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private fun resolves(url: String): Boolean = context.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName),
        PackageManager.MATCH_DEFAULT_ONLY,
    ).any { it.activityInfo.name == MainActivity::class.java.name }

    @Test fun spotifyPlaylistAndAlbumViewsReachTheValidatedImportRoute() {
        for (kind in listOf("playlist", "album")) {
            val url = "https://open.spotify.com/$kind/37i9dQZF1DXcBWIGoYBM5M"
            assertTrue(url, resolves(url))
            assertEquals(url, sharedPlaylistLink(Intent.ACTION_VIEW, "$url?si=tracking", null))
        }
        for (url in listOf("https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M", "https://open.spotify.com.evil/playlist/37i9dQZF1DXcBWIGoYBM5M", "https://example.org/album/37i9dQZF1DXcBWIGoYBM5M")) {
            assertFalse(url, resolves(url))
            assertEquals(null, sharedPlaylistLink(Intent.ACTION_VIEW, url, null))
        }
    }
}
