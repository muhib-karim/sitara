package app.sitara.music.source.youtube

import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import java.io.IOException
import java.io.InterruptedIOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo

/** Resolves YouTube tracks (id = video id) to their audio-only stream for [quality]. Errors propagate to the fallback chain. */
class YouTubeStreamResolver(private val quality: () -> AudioQuality) : StreamResolver {
    override val id: String = "youtube"

    override suspend fun resolve(track: Track): ResolvedStream {
        require(isVideoId(track.id)) { "${track.id} is not a YouTube video id" }
        // Interruptible, so a cancelled load stops the blocking extractor call instead of waiting for it.
        val info = try {
            runInterruptible(Dispatchers.IO) { StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=${track.id}") }
        } catch (e: CancellationException) {
            throw e
        } catch (e: InterruptedIOException) {
            throw e
        } catch (e: Exception) {
            // Told apart for the listener: a bot check on this network, the song refused for itself, or anything else.
            throw refusalOf(id, e)
        }
        return selectAudioStream(info.audioStreams, quality()) ?: throw IOException("No playable audio stream for ${track.id}")
    }
}
