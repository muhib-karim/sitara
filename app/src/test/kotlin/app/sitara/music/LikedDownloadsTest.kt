package app.sitara.music

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Turning Download liked songs on and off: what is queued, what is left alone, and what is asked for only once. */
class LikedDownloadsTest {
    private val first = song("first")
    private val second = song("second")
    private val third = song("third")

    private fun song(id: String) = Track(id, "Song $id", "Artist", "Album", 200_000, Artwork(listOf(0)))

    private class FakeQueue(initial: Map<String, DownloadState> = emptyMap()) : LikedDownloadQueue {
        val states = initial.toMutableMap()
        val batches = mutableListOf<List<Track>>()

        override fun states(): Map<String, DownloadState> = states.toMap()

        override fun enqueue(tracks: List<Track>) {
            batches += tracks
            // The real queue reports a request a moment later; copying that here keeps a second ask visible.
            tracks.forEach { states[it.id] = DownloadState.DOWNLOADING }
        }

        val queuedIds: List<String> get() = batches.flatten().map { it.id }
    }

    @Test
    fun `a like downloads when the setting is on`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(emptyList())
        downloads.like(first)
        assertEquals(listOf(first.id), queue.queuedIds)
    }

    @Test
    fun `a like with the setting off downloads nothing`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.disable()
        downloads.like(first)
        assertTrue(queue.batches.isEmpty())
    }

    @Test
    fun `turning it off stops later likes but keeps what is already downloaded`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(emptyList())
        downloads.like(first)
        downloads.disable()
        downloads.like(second)
        assertEquals(listOf(first.id), queue.queuedIds)
        assertEquals(DownloadState.DOWNLOADING, queue.states[first.id])
    }

    @Test
    fun `an unlike does not remove the download`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(emptyList())
        downloads.like(first)
        downloads.unlike(first.id)
        assertEquals(DownloadState.DOWNLOADING, queue.states[first.id])
        assertEquals(listOf(first.id), queue.queuedIds)
    }

    @Test
    fun `songs on the phone are not downloaded`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(song(localTrackId("content://music/1"))))
        assertTrue(queue.batches.isEmpty())
    }

    @Test
    fun `a song already downloaded is not asked for again`() {
        val queue = FakeQueue(mapOf(first.id to DownloadState.DOWNLOADED))
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(first, second))
        assertEquals(listOf(second.id), queue.queuedIds)
    }

    @Test
    fun `turning it on backfills every liked song that is missing`() {
        val queue = FakeQueue(mapOf(second.id to DownloadState.DOWNLOADED))
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(first, second, third))
        assertEquals(listOf(first.id, third.id), queue.queuedIds)
        assertEquals(1, queue.batches.size)
    }

    @Test
    fun `a repeated library update does not queue the backfill twice`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(first, second))
        downloads.sync(listOf(first, second))
        downloads.like(first)
        assertEquals(listOf(first.id, second.id), queue.queuedIds)
        assertEquals(1, queue.batches.size)
    }

    @Test
    fun `a duplicate in the liked list is queued once`() {
        val queue = FakeQueue()
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(first, first, second))
        assertEquals(listOf(first.id, second.id), queue.queuedIds)
    }

    @Test
    fun `a failed download is tried again on the next sync`() {
        val queue = FakeQueue(mapOf(first.id to DownloadState.FAILED))
        val downloads = LikedDownloads(queue)
        downloads.sync(listOf(first))
        assertEquals(listOf(first.id), queue.queuedIds)
    }
}
