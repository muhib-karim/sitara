package app.sitara.music.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSpec
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import app.sitara.music.source.api.StreamUnavailableException
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A song no route could stream is not looked up three more times; other load errors keep Media3's retries. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StreamLoadErrorPolicyTest {
    private val policy = StreamLoadErrorPolicy()

    private fun delayFor(error: IOException, count: Int = 1) = policy.getRetryDelayMsFor(
        LoadErrorHandlingPolicy.LoadErrorInfo(
            LoadEventInfo(1, DataSpec(Uri.parse("sitara://track/a")), 0),
            MediaLoadData(C.DATA_TYPE_MEDIA),
            error,
            count,
        ),
    )

    // Each failed song cost up to four lookups over every route, the error showing seconds late.
    @Test
    fun `a song no route could stream is not retried`() {
        val unavailable = StreamUnavailableException("a", listOf(IOException("refused")))
        assertEquals(C.TIME_UNSET, delayFor(IOException("Could not resolve a stream for a", unavailable)))
    }

    @Test
    fun `another load error is retried as Media3 does`() {
        assertNotEquals(C.TIME_UNSET, delayFor(IOException("connection reset")))
    }

    @Test
    fun `a cause chain that loops is read once`() {
        val a = IOException("a")
        val b = IOException("b", a)
        a.initCause(b)
        assertEquals(listOf(a, b), a.causeChain().toList())
    }
}
