package app.sitara.music.source.youtube

import app.sitara.music.core.model.AudioQuality
import app.sitara.music.source.api.ResolvedStream
import com.grack.nanojson.JsonObject
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod

private val PLAYABLE_FORMATS = listOf(MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA, MediaFormat.M4A)
private val PLAYABLE_MIME_TYPES = listOf("audio/webm", "audio/mp4")
private const val NORMAL_MAX_KBPS = 96

internal fun selectAudioStream(streams: List<AudioStream>, quality: AudioQuality = AudioQuality.HIGH): ResolvedStream? {
    val playable = streams.filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.content.startsWith("https://") && it.format in PLAYABLE_FORMATS }
    val original = playable.filterNot { it.audioTrackType == AudioTrackType.DUBBED || it.audioTrackType == AudioTrackType.DESCRIPTIVE }.ifEmpty { playable }
    return byQuality(original, quality, kbps = { it.averageBitrate }, formatRank = { PLAYABLE_FORMATS.indexOf(it.format) })
        ?.let { ResolvedStream(it.content, it.format!!.mimeType, it.averageBitrate.coerceAtLeast(0), expiresAtMs(it.content), codec = codecOf(it.format!!)) }
}

internal fun selectAudioFormat(formats: List<JsonObject>, quality: AudioQuality = AudioQuality.HIGH): ResolvedStream? {
    val playable = formats.filter { it.getString("url").orEmpty().startsWith("https://") && it.container() in PLAYABLE_MIME_TYPES }
    val original = playable.filter { it.getObject("audioTrack").getBoolean("audioIsDefault", true) }.ifEmpty { playable }
    return byQuality(original, quality, kbps = { it.bitrate() / 1_000 }, formatRank = { PLAYABLE_MIME_TYPES.indexOf(it.container()) })
        ?.let { ResolvedStream(it.getString("url"), it.container(), it.bitrate() / 1_000, expiresAtMs(it.getString("url")), codec = codecOf(it.getString("mimeType").orEmpty())) }
}

private fun <T> byQuality(streams: List<T>, quality: AudioQuality, kbps: (T) -> Int, formatRank: (T) -> Int): T? {
    val candidates = streams.filter { kbps(it) > 0 }.ifEmpty { streams }
    val lowest = compareBy(kbps).thenBy(formatRank)
    val highest = compareBy(kbps).thenByDescending(formatRank)
    return when (quality) {
        AudioQuality.AUTO, AudioQuality.HIGH -> candidates.maxWithOrNull(highest)
        AudioQuality.NORMAL -> candidates.filter { kbps(it) <= NORMAL_MAX_KBPS }.maxWithOrNull(highest) ?: candidates.minWithOrNull(lowest)
        AudioQuality.DATA_SAVER -> candidates.minWithOrNull(lowest)
    }
}

private fun codecOf(format: MediaFormat): String = when (format) {
    MediaFormat.WEBMA_OPUS -> "Opus"
    MediaFormat.WEBMA -> "Vorbis"
    else -> "AAC"
}

private fun codecOf(mimeType: String): String? = mimeType.substringAfter("codecs=", "").trim('"', ' ').lowercase().let {
    when {
        it.startsWith("opus") -> "Opus"
        it.startsWith("vorbis") -> "Vorbis"
        it.startsWith("mp4a") -> "AAC"
        else -> null
    }
}

private fun JsonObject.container(): String = getString("mimeType").orEmpty().substringBefore(';').trim()

private fun JsonObject.bitrate(): Int = getInt("averageBitrate").takeIf { it > 0 } ?: getInt("bitrate")

private fun expiresAtMs(url: String): Long? = queryParam(url.substringAfter('?', ""), "expire")?.toLongOrNull()?.times(1_000)
