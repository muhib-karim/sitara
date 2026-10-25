package app.sitara.music.core.player.automix

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localUri
import app.sitara.music.core.player.StreamPolicy
import app.sitara.music.core.player.cachedDownloadSource
import app.sitara.music.source.api.StreamResolver
import java.nio.ByteOrder
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Decodes one side of a song with the platform's extractor and decoders: a song on the phone from its content URI, a
 * download from the cache, anything else from its stream (the extractor asks only for the byte ranges it needs).
 */
@OptIn(UnstableApi::class)
class MediaCodecRegionDecoder(
    private val context: Context,
    private val streams: StreamResolver,
    private val cache: Cache,
    /** Whether streams may be read now (the service says no on metered networks); songs on the phone and downloads always may. */
    private val streamsAllowed: () -> Boolean = { true },
) : RegionDecoder {
    override suspend fun decode(track: Track, side: SongSide): Pcm? {
        val local = track.localUri
        val download = if (local == null) cachedDownloadSource(cache, track.id) else null
        if (local == null && download == null && !streamsAllowed()) throw AnalysisDeferredException()
        val url = if (local == null && download == null) {
            // Streams only over https, as playback has them; the extractor would open anything it is given.
            streams.resolve(track).url.takeIf(StreamPolicy::mayStream) ?: return null
        } else {
            null
        }
        return withContext(Dispatchers.IO) {
            val extractor = MediaExtractor()
            try {
                when {
                    local != null -> extractor.setDataSource(context, Uri.parse(local), null)
                    download != null -> extractor.setDataSource(download)
                    else -> extractor.setDataSource(url!!, emptyMap())
                }
                // A song skipped past stops decoding at its next read, so the next analysis does not wait behind it.
                decodeSide(extractor, side, track.durationMs, DecodeBudget({ isActive }))
            } finally {
                extractor.release()
            }
        }
    }
}

/**
 * How long a decode may go on: until [keepGoing] says no (its analysis was cancelled) or [DECODE_BUDGET_MS] of
 * [now]'s clock have passed. Both are asked between the extractor's and codec's calls, so a codec that stops answering
 * (its calls time out after 10 ms) cannot hold the analyser for long. A single blocking read cannot be cut short: for
 * a stream, `setDataSource(url)` and `readSampleData` can wait on a stalled connection for as long as the platform's
 * own network timeouts allow, and the decode stops only once that call returns. Releasing the extractor from another
 * thread meanwhile is not safe; a closable, time-bounded data source for streams is the fix, left for later
 * (PASS2_PLAN, next). Songs on the phone and downloads read from local storage and do not stall.
 */
class DecodeBudget(private val keepGoing: () -> Boolean, private val now: () -> Long = SystemClock::elapsedRealtime, budgetMs: Long = DECODE_BUDGET_MS) {
    private val deadline = now() + budgetMs

    val cancelled: Boolean get() = !keepGoing()

    fun allows(): Boolean = keepGoing() && now() < deadline
}

/**
 * The span of [side] in a song of [durationUs] microseconds, start to end; null for the end of a song whose length is
 * unknown, which would otherwise read its start and keep it as its end.
 */
internal fun regionOf(side: SongSide, durationUs: Long): Pair<Long, Long>? {
    val regionUs = REGION_MS * 1_000
    if (side == SongSide.INTRO) return 0L to regionUs
    if (durationUs <= 0) return null
    val startUs = max(0L, durationUs - regionUs)
    return startUs to startUs + regionUs
}

/** Decodes [REGION_MS] from the start or the end of the selected file to mono floats, within [budget]. */
fun decodeSide(extractor: MediaExtractor, side: SongSide, fallbackDurationMs: Long, budget: DecodeBudget = DecodeBudget({ true })): Pcm? {
    val index = (0 until extractor.trackCount).firstOrNull { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
        ?: return null
    extractor.selectTrack(index)
    val format = extractor.getTrackFormat(index)
    val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
    val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else fallbackDurationMs * 1_000
    val (startUs, endUs) = regionOf(side, durationUs) ?: return null
    if (startUs > 0) extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
    var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    var float = false
    val codec = MediaCodec.createDecoderByType(mime)
    val mono = FloatList()
    var firstUs = -1L
    try {
        codec.configure(format, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        while (budget.allows()) {
            if (!inputDone) {
                val slot = codec.dequeueInputBuffer(TIMEOUT_US)
                if (slot >= 0) {
                    val buffer = codec.getInputBuffer(slot) ?: break
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0 || extractor.sampleTime > endUs) {
                        codec.queueInputBuffer(slot, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(slot, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }
            val out = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            when {
                out == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> codec.outputFormat.let { f ->
                    rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                }
                out >= 0 -> {
                    val buffer = codec.getOutputBuffer(out)
                    if (buffer != null && info.size > 0) {
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        buffer.order(ByteOrder.nativeOrder())
                        val frames = info.size / ((if (float) 4 else 2) * channels)
                        for (frame in 0 until frames) {
                            val us = info.presentationTimeUs + frame * 1_000_000L / rate
                            var sum = 0f
                            for (c in 0 until channels) sum += if (float) buffer.float else buffer.short / 32_768f
                            if (us < startUs || us >= endUs) continue
                            if (firstUs < 0) firstUs = us
                            mono.add(sum / channels)
                        }
                    }
                    codec.releaseOutputBuffer(out, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        }
    } finally {
        runCatching { codec.stop() }
        codec.release()
    }
    if (budget.cancelled || mono.size < rate) return null
    return Pcm(mono.toArray(), rate, firstUs / 1_000)
}

private class FloatList {
    private var data = FloatArray(1 shl 16)
    var size = 0
        private set

    fun add(value: Float) {
        if (size == data.size) data = data.copyOf(size * 2)
        data[size++] = value
    }

    fun toArray(): FloatArray = data.copyOf(size)
}

private const val TIMEOUT_US = 10_000L

// 30 s of audio decodes in well under a second on a phone; a read of a slow stream gets the rest.
const val DECODE_BUDGET_MS = 20_000L
