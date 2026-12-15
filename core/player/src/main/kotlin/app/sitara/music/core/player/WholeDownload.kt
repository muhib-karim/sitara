package app.sitara.music.core.player

import android.media.MediaDataSource
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata

@OptIn(UnstableApi::class)
fun readWholeDownload(cache: Cache, trackId: String): ByteArray? {
    val key = StreamUriResolver.uriFor(trackId).toString()
    val length = wholeLength(cache, key)?.takeIf { it <= MAX_EXPORT_BYTES } ?: return null
    val bytes = ByteArray(length.toInt())
    return bytes.takeIf { readCached(cache, key, 0, bytes, 0, bytes.size) == bytes.size }
}

@OptIn(UnstableApi::class)
fun cachedDownloadSource(cache: Cache, trackId: String): MediaDataSource? {
    val key = StreamUriResolver.uriFor(trackId).toString()
    val length = wholeLength(cache, key) ?: return null
    return object : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int =
            if (position >= length) -1 else readCached(cache, key, position, buffer, offset, minOf(size.toLong(), length - position).toInt())

        override fun getSize(): Long = length
        override fun close() = Unit
    }
}

@OptIn(UnstableApi::class)
private fun wholeLength(cache: Cache, key: String): Long? =
    ContentMetadata.getContentLength(cache.getContentMetadata(key)).takeIf { it > 0 && cache.isCached(key, 0, it) }

@OptIn(UnstableApi::class)
private fun readCached(cache: Cache, key: String, position: Long, into: ByteArray, offset: Int, size: Int): Int {
    val source = CacheDataSource(cache, null, CacheDataSource.FLAG_BLOCK_ON_CACHE)
    return try {
        source.open(DataSpec.Builder().setUri(key).setKey(key).setPosition(position).setLength(size.toLong()).build())
        var done = 0
        while (done < size) {
            val read = source.read(into, offset + done, size - done)
            if (read == C.RESULT_END_OF_INPUT) break
            done += read
        }
        done
    } finally {
        source.close()
    }
}

private const val MAX_EXPORT_BYTES = 160L * 1024 * 1024
