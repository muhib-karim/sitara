package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout

private const val SOURCE_TIMEOUT_MS = 10_000L

data class LyricsMatch(val providerId: String, val lyrics: Lyrics)

interface LyricsChoices {
    suspend fun get(trackId: String): String?

    suspend fun put(trackId: String, providerId: String)
}

class LyricsSources(
    private val providers: List<LyricsProvider>,
    private val choices: LyricsChoices,
    private val timeoutMs: Long = SOURCE_TIMEOUT_MS,
) {
    val names: List<String> = providers.map { it.name }

    suspend fun lookUp(track: Track): List<LyricsMatch> {
        val answers = coroutineScope { providers.map { async { answer(it, track) } }.awaitAll() }
        val found = rank(track, answers.mapNotNull { it.getOrNull() })
        if (found.isEmpty()) answers.firstNotNullOfOrNull { it.exceptionOrNull() }?.let { throw it }
        val picked = choices.get(track.id)
        return found.sortedByDescending { it.providerId == picked }
    }

    fun lookUpStream(track: Track): Flow<List<LyricsMatch>> = channelFlow {
        val picked = choices.get(track.id)
        val mutex = Mutex()
        val collected = mutableListOf<LyricsMatch>()
        var firstError: Throwable? = null
        coroutineScope {
            providers.forEach { provider ->
                launch {
                    val result = answer(provider, track)
                    val match = result.getOrNull()
                    if (match != null) {
                        send(mutex.withLock { collected += match; rank(track, collected).sortedByDescending { it.providerId == picked } })
                    } else {
                        result.exceptionOrNull()?.let { err -> mutex.withLock { if (firstError == null) firstError = err } }
                    }
                }
            }
        }
        if (mutex.withLock { collected.isEmpty() }) {
            firstError?.let { throw it }
            send(emptyList())
        }
    }

    suspend fun choose(track: Track, providerId: String) = choices.put(track.id, providerId)

    private suspend fun answer(provider: LyricsProvider, track: Track): Result<LyricsMatch?> = try {
        Result.success(withTimeout(timeoutMs) { provider.lyrics(track) }?.let { LyricsMatch(provider.id, it) })
    } catch (e: TimeoutCancellationException) {
        Result.failure(IOException("${provider.name} did not answer in time", e))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

private fun rank(track: Track, found: List<LyricsMatch>): List<LyricsMatch> {
    val query = lyricsQuery(track)
    return found.sortedWith(
        compareByDescending<LyricsMatch> { it.lyrics.synced }
            .thenByDescending { m -> m.lyrics.lines.any { it.isWordSynced } }
            .thenByDescending { m ->
                val length = m.lyrics.matched?.durationMs ?: 0
                length > 0 && track.durationMs > 0 && abs(length - track.durationMs) <= DURATION_TOLERANCE_S * 1_000
            }
            .thenByDescending { m ->
                val song = m.lyrics.matched
                song != null && (song.title.equals(track.title, true) || song.title.equals(query.title, true)) &&
                    (song.artist.equals(track.artist, true) || song.artist.equals(query.artist, true))
            },
    )
}
