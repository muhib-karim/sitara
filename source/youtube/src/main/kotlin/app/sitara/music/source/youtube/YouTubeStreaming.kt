package app.sitara.music.source.youtube

import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.FallbackStreamResolver
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import com.grack.nanojson.JsonObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.generateContentPlaybackNonce
import org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo

internal const val BROWSER_USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
private val PLAYABLE_FORMATS = listOf(MediaFormat.WEBMA_OPUS, MediaFormat.WEBMA, MediaFormat.M4A)
private val PLAYABLE_MIME_TYPES = listOf("audio/webm", "audio/mp4")

fun installNewPipe() = NewPipe.init(OkHttpDownloader(OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()))

class OkHttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val builder = okhttp3.Request.Builder().url(request.url()).apply { request.headers().forEach { (n, vs) -> vs.forEach { addHeader(n, it) } } }
        if (request.headers().keys.none { it.equals("User-Agent", true) }) builder.header("User-Agent", BROWSER_USER_AGENT)
        val body = request.dataToSend()?.toRequestBody() ?: if (request.httpMethod() == "POST") ByteArray(0).toRequestBody() else null
        return client.newCall(builder.method(request.httpMethod(), body).build()).execute().use { res ->
            if (res.code == 429) throw ReCaptchaException("Rate limited by ${res.request.url.host}", request.url())
            Response(res.code, res.message, res.headers.toMultimap(), res.body.string(), res.request.url.toString())
        }
    }
}

fun youTubeStreamResolver(quality: () -> AudioQuality): StreamResolver = FallbackStreamResolver(youTubeStreamRoutes(quality))
internal fun youTubeStreamRoutes(quality: () -> AudioQuality): List<StreamResolver> = listOf(
    YouTubeStreamResolver(quality),
    ClientStreamResolver("youtube-visionos", quality) { YoutubeStreamHelper.getVisionOsPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), it, generateContentPlaybackNonce()) },
    ClientStreamResolver("youtube-ios", quality) { YoutubeStreamHelper.getIosPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), it, generateContentPlaybackNonce(), null) },
)

class YouTubeStreamResolver(private val quality: () -> AudioQuality) : StreamResolver {
    override val id = "youtube"
    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        val info = runInterruptible(Dispatchers.IO) { StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=${track.id}") }
        return selectAudioStream(info.audioStreams, quality()) ?: throw IOException("No playable audio stream for ${track.id}")
    }
}

internal class ClientStreamResolver(override val id: String, private val quality: () -> AudioQuality, private val playerResponse: (String) -> JsonObject) : StreamResolver {
    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        val response = runInterruptible(Dispatchers.IO) { playerResponse(track.id) }
        val playability = response.getObject("playabilityStatus"); val status = playability.getString("status")
        if (!status.equals("OK", true)) throw IOException("$id refused ${track.id}: $status \"${playability.getString("reason")}\"")
        return selectAudioFormat(response.at("streamingData").getArray("adaptiveFormats").objects(), quality()) ?: throw IOException("$id has no playable audio format for ${track.id}")
    }
}

internal fun selectAudioStream(streams: List<AudioStream>, quality: AudioQuality = AudioQuality.HIGH) = streams
    .filter { it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP && it.isUrl && it.content.startsWith("https://") && it.format in PLAYABLE_FORMATS }
    .let { p -> p.filterNot { it.audioTrackType == AudioTrackType.DUBBED || it.audioTrackType == AudioTrackType.DESCRIPTIVE }.ifEmpty { p } }
    .let { byQuality(it, quality, { s -> s.averageBitrate }, { s -> PLAYABLE_FORMATS.indexOf(s.format) }) }
    ?.let { ResolvedStream(it.content, it.format!!.mimeType, it.averageBitrate.coerceAtLeast(0), expiresAtMs(it.content), codec = when (it.format!!) { MediaFormat.WEBMA_OPUS -> "Opus"; MediaFormat.WEBMA -> "Vorbis"; else -> "AAC" }) }

internal fun selectAudioFormat(formats: List<JsonObject>, quality: AudioQuality = AudioQuality.HIGH) = formats
    .filter { it.getString("url").orEmpty().startsWith("https://") && it.container() in PLAYABLE_MIME_TYPES }
    .let { p -> p.filter { it.getObject("audioTrack").getBoolean("audioIsDefault", true) }.ifEmpty { p } }
    .let { byQuality(it, quality, { f -> f.bitrate() / 1_000 }, { f -> PLAYABLE_MIME_TYPES.indexOf(f.container()) }) }
    ?.let {
        val c = it.getString("mimeType").orEmpty().substringAfter("codecs=", "").trim('"', ' ').lowercase()
        ResolvedStream(it.getString("url"), it.container(), it.bitrate() / 1_000, expiresAtMs(it.getString("url")), codec = when { c.startsWith("opus") -> "Opus"; c.startsWith("vorbis") -> "Vorbis"; c.startsWith("mp4a") -> "AAC"; else -> null })
    }

private fun <T> byQuality(streams: List<T>, quality: AudioQuality, kbps: (T) -> Int, rank: (T) -> Int): T? {
    val cands = streams.filter { kbps(it) > 0 }.ifEmpty { streams }; val lo = compareBy(kbps).thenBy(rank); val hi = compareBy(kbps).thenByDescending(rank)
    return when (quality) { AudioQuality.AUTO, AudioQuality.HIGH -> cands.maxWithOrNull(hi); AudioQuality.NORMAL -> cands.filter { kbps(it) <= 96 }.maxWithOrNull(hi) ?: cands.minWithOrNull(lo); AudioQuality.DATA_SAVER -> cands.minWithOrNull(lo) }
}
private fun JsonObject.container() = getString("mimeType").orEmpty().substringBefore(';').trim()
private fun JsonObject.bitrate() = getInt("averageBitrate").takeIf { it > 0 } ?: getInt("bitrate")
private fun expiresAtMs(url: String) = queryParam(url.substringAfter('?', ""), "expire")?.toLongOrNull()?.times(1_000)
