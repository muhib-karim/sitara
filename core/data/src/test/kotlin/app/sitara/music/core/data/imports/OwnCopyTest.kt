package app.sitara.music.core.data.imports

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The copy offered when YouTube will not stream a song: one the listener has, and sure enough. */
class OwnCopyTest {
    private val wanted = Track("x7kGuhlXmFI", "Niye Jabe Ki", "Xefer", "", 200_000, Artwork(listOf(0)))
    private fun track(id: String, title: String, artist: String, durationMs: Long = 200_000, local: Boolean = false) =
        Track(if (local) localTrackId("content://media/external/audio/media/$id") else id, title, artist, "", durationMs, Artwork(listOf(0)))

    @Test
    fun `another upload of the song is offered`() {
        val topic = track("topic1", "Niye Jabe Ki", "Xefer - Topic")
        assertEquals(topic, ownCopy(wanted, listOf(track("other", "Something Else", "Xefer"), topic)))
    }

    @Test
    fun `the song itself and weak matches are not`() {
        assertNull(ownCopy(wanted, listOf(wanted, track("near", "Niye Jabe", "Someone Else", 320_000))))
    }

    // An exact title and artist scored 0.9 whatever the length, so a live recording was offered as the song.
    @Test
    fun `the same title and artist at another length is another recording, not a copy`() {
        val live = track("live", "Niye Jabe Ki (Live)", "Xefer", durationMs = 245_000, local = true)
        assertNull(ownCopy(wanted, listOf(live)))
        val sameLength = track("album", "Niye Jabe Ki", "Xefer", durationMs = 202_000)
        assertEquals("a couple of seconds apart is the same recording", sameLength, ownCopy(wanted, listOf(live, sameLength)))
    }

    @Test
    fun `a song on the phone wins a tie with a download`() {
        val download = track("d1", "Niye Jabe Ki", "Xefer")
        val file = track("42", "Niye Jabe Ki", "Xefer", local = true)
        assertEquals(file, ownCopy(wanted, listOf(download, file)))
    }

    @Test
    fun `bangla titles are matched as written`() {
        val song = wanted.copy(id = "v2", title = "নিয়ে যাবে কি")
        val file = track("7", "নিয়ে যাবে কি", "Xefer", local = true)
        assertEquals(file, ownCopy(song, listOf(track("8", "তারা", "Xefer", local = true), file)))
    }
}
