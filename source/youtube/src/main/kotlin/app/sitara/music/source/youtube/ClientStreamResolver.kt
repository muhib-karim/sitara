package app.sitara.music.source.youtube

import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.FallbackStreamResolver
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import com.grack.nanojson.JsonObject
import java.io.IOException
import java.io.InterruptedIOException
import java.net.URLEncoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper.generateContentPlaybackNonce
import org.schabi.newpipe.extractor.services.youtube.YoutubeStreamHelper

/**
 * Every route to a song's audio, tried in this fixed order until one returns a stream:
 * 1. NewPipe's full extraction ([YouTubeStreamResolver]): the Android client, merged with visionOS streams. It fails as a
 *    whole when YouTube refuses the Android request (UNPLAYABLE, LOGIN_REQUIRED), even if other clients would answer.
 * 2. The visionOS client on its own; NewPipe asks it without a proof-of-origin token.
 * 3. The iOS client, with a token only where [challenges] has one (Sitara ships none); YouTube is rolling a token
 *    requirement out there, so it is last.
 * Each picks the stream for the [quality] asked for at that moment (the network's setting). A route that worked for a
 * song is asked first for that song afterwards. None of them gets past a bot check aimed at the device's network (a
 * failure every route meets that way is StreamFailure.ChallengeRequired), and YouTube can close any of them at any time.
 */
fun youTubeStreamResolver(challenges: ChallengeProvider = NoChallengeProvider, quality: () -> AudioQuality): StreamResolver =
    FallbackStreamResolver(youTubeStreamRoutes(challenges, quality))

internal fun youTubeStreamRoutes(challenges: ChallengeProvider = NoChallengeProvider, quality: () -> AudioQuality): List<StreamResolver> = listOf(
    YouTubeStreamResolver(quality),
    ClientStreamResolver("youtube-visionos", quality) { videoId, _ ->
        YoutubeStreamHelper.getVisionOsPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), videoId, generateContentPlaybackNonce())
    },
    // iOS takes a token where the provider has one; without, it asks as it always has.
    ClientStreamResolver("youtube-ios", quality, { videoId -> challenges.freshToken(ChallengeClient.IOS, videoId, System.currentTimeMillis()) }) { videoId, token ->
        YoutubeStreamHelper.getIosPlayerResponse(NewPipe.getPreferredContentCountry(), NewPipe.getPreferredLocalization(), videoId, generateContentPlaybackNonce(), token?.toPoTokenResult())
    },
)

/**
 * Asks one InnerTube client for a video's player response and plays its audio format for [quality] that has a direct
 * URL. With a [token] for the video, the request carries it and the stream URL gets its `pot`.
 */
internal class ClientStreamResolver(
    override val id: String,
    private val quality: () -> AudioQuality,
    private val token: (videoId: String) -> ChallengeToken? = { null },
    private val playerResponse: (videoId: String, token: ChallengeToken?) -> JsonObject,
) : StreamResolver {
    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        val proof = token(track.id)
        val response = try {
            runInterruptible(Dispatchers.IO) { playerResponse(track.id, proof) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedIOException) {
            throw e
        } catch (e: Exception) {
            // The request itself can meet the bot check (a 429 from NewPipe's downloader) before any playability status.
            throw refusalOf(id, e)
        }
        val playability = response.getObject("playabilityStatus")
        val status = playability.getString("status")
        if (!status.equals("OK", ignoreCase = true)) throw refusalOf(id, track.id, status, playability.getString("reason"))
        val stream = selectAudioFormat(response.getObject("streamingData").getArray("adaptiveFormats").filterIsInstance<JsonObject>(), quality())
            ?: throw IOException("$id has no playable audio format for ${track.id}")
        val pot = proof?.streamingDataToken ?: return stream
        return stream.copy(url = stream.url + (if ('?' in stream.url) "&" else "?") + "pot=" + URLEncoder.encode(pot, Charsets.UTF_8.name()))
    }
}
