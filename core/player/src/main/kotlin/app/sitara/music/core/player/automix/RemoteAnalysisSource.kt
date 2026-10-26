package app.sitara.music.core.player.automix

import android.media.MediaDataSource
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException

/** The extractor can seek freely, but every remote read has a size, time and total byte budget. */
internal class RemoteAnalysisSource(private val url: String, private val allowed: () -> Boolean) : MediaDataSource() {
    private var closed = false
    private var length = -1L
    private var transferred = 0L
    private val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (closed) throw IOException("Analysis source closed")
        if (Thread.currentThread().isInterrupted) throw CancellationException("Audio analysis interrupted")
        if (!allowed()) throw AnalysisDeferredException()
        if (System.nanoTime() >= deadline || transferred >= MAX_BYTES) throw IOException("Analysis read budget exceeded")
        require(position >= 0 && offset >= 0 && size >= 0 && offset <= buffer.size - size)
        if (size == 0) return 0
        if (length >= 0 && position >= length) return -1
        val count = minOf(size.toLong(), MAX_READ.toLong(), MAX_BYTES - transferred).toInt()
        if (position > Long.MAX_VALUE - count) throw IOException("Invalid analysis range")
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 2_000
            connection.readTimeout = 2_000
            connection.setRequestProperty("Range", "bytes=$position-${position + count - 1}")
            connection.setRequestProperty("Accept-Encoding", "identity")
            if (connection.responseCode != HttpURLConnection.HTTP_PARTIAL) throw IOException("Server did not honor the analysis range")
            val range = RANGE.matchEntire(connection.getHeaderField("Content-Range").orEmpty()) ?: throw IOException("Missing analysis range")
            val (start, end, total) = range.destructured
            val from = start.toLongOrNull() ?: throw IOException("Invalid analysis range")
            val to = end.toLongOrNull() ?: throw IOException("Invalid analysis range")
            val full = total.toLongOrNull() ?: throw IOException("Invalid analysis length")
            if (from != position || to < from || to >= position + count || full <= to || (length >= 0 && length != full)) throw IOException("Unexpected analysis range")
            length = full
            val wanted = (to - from + 1).toInt()
            var done = 0
            connection.inputStream.use { input ->
                while (done < wanted) {
                    if (Thread.currentThread().isInterrupted) throw CancellationException("Audio analysis interrupted")
                    if (System.nanoTime() >= deadline) throw IOException("Analysis read deadline exceeded")
                    val read = input.read(buffer, offset + done, wanted - done)
                    if (read < 0) throw IOException("Truncated analysis range")
                    done += read
                    transferred += read
                }
            }
            return done
        } finally {
            connection.disconnect()
        }
    }

    override fun getSize(): Long {
        if (length < 0) readAt(0, ByteArray(1), 0, 1)
        return length
    }

    override fun close() { closed = true }

    private companion object {
        const val MAX_READ = 65_536
        const val MAX_BYTES = 16L * 1024 * 1024
        val RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)")
    }
}
