package app.sitara.music.core.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DownloadCapTest {
    private fun track(id: String) = Track(id, "Song $id", "Artist", "Album", 180_000, Artwork(listOf(0)))

    private fun download(id: String, bytes: Long, startedAt: Long, state: DownloadState = DownloadState.DOWNLOADED) =
        SongDownload(track(id), state, if (state == DownloadState.DOWNLOADED) 100 else 50, bytes, startedAt)

    @Test
    fun `off keeps everything`() {
        val downloads = listOf(download("a", 40, 1), download("b", 40, 2), download("c", 40, 3))
        val plan = evictionPlan(downloads, DownloadCap.OFF.bytes)
        assertTrue(plan.isNoop)
        assertEquals(120, plan.usedBytes)
    }

    @Test
    fun `oldest downloads are removed until under the cap`() {
        // Deliberately not in age order: startTimeMs, not the list order, decides.
        val downloads = listOf(download("new", 40, 30), download("old", 40, 10), download("middle", 40, 20))
        val plan = evictionPlan(downloads, 100)
        assertEquals(listOf("old"), plan.removeIds)
        assertEquals(40, plan.removeBytes)
        assertEquals(120, plan.usedBytes)
    }

    @Test
    fun `the song playing now is kept`() {
        val downloads = listOf(download("old", 40, 10), download("playing", 40, 20), download("new", 40, 30))
        val plan = evictionPlan(downloads, 40, protectedTrackId = "playing")
        assertEquals(listOf("old", "new"), plan.removeIds)
        assertFalse("playing" in plan.removeIds)
    }

    @Test
    fun `downloads still on their way are ignored`() {
        val downloads = listOf(
            download("done", 80, 10),
            download("partial", 100, 20, DownloadState.DOWNLOADING),
            download("waiting", 100, 30, DownloadState.WAITING_FOR_WIFI),
            download("failed", 100, 40, DownloadState.FAILED),
        )
        val plan = evictionPlan(downloads, 80)
        assertTrue(plan.isNoop)
        assertEquals(80, plan.usedBytes)
    }

    @Test
    fun `fitting under the cap is a no-op`() {
        val downloads = listOf(download("a", 40, 1), download("b", 40, 2))
        assertTrue(evictionPlan(downloads, 80).isNoop)
        assertTrue(evictionPlan(downloads, 1_000).isNoop)
    }

    @Test
    fun `a download of unknown size is never evicted`() {
        val downloads = listOf(download("unknown", 0, 1), download("known", 80, 2))
        val plan = evictionPlan(downloads, 40)
        assertEquals(listOf("known"), plan.removeIds)
        assertFalse("unknown" in plan.removeIds)
    }

    @Test
    fun `a zero or negative cap is treated as off`() {
        val downloads = listOf(download("a", 40, 1), download("b", 40, 2))
        assertTrue(evictionPlan(downloads, 0).isNoop)
        assertTrue(evictionPlan(downloads, -1).isNoop)
    }
}
