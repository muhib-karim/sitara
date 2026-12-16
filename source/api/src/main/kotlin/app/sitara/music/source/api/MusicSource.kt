package app.sitara.music.source.api

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.Library
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException

interface SearchSource { suspend fun search(query: String, filter: SearchFilter = SearchFilter.SONGS): SearchResults }
interface BrowseSource { suspend fun artist(id: String): ArtistPage?; suspend fun album(id: String): Album?; suspend fun playlist(id: String): Playlist? }
interface RadioSource { suspend fun radio(seed: Track, exclude: Set<String>): List<Track>? }
interface ChartsSource { suspend fun trending(): Chart }
interface HomeFeedSource { suspend fun home(chip: MoodChip? = null): HomePage; suspend fun moreHome(continuation: String): HomePage }
interface SearchSuggestionSource { suspend fun suggestions(query: String): List<String> }
interface MoodsSource { suspend fun moods(): List<MoodSection>; suspend fun moodPage(params: String): HomePage }
interface MusicSource : SearchSource { val id: String; suspend fun library(): Library }
data class ResolvedStream(val url: String, val mimeType: String, val bitrateKbps: Int, val expiresAtMs: Long? = null, val loudnessLufs: Float? = null, val codec: String? = null)
interface StreamResolver { val id: String; suspend fun resolve(track: Track): ResolvedStream }
interface LyricsProvider { val id: String; val name: String; suspend fun lyrics(track: Track): Lyrics? }
enum class HealthStatus { HEALTHY, DEGRADED, DOWN }
data class HealthReport(val sourceId: String, val status: HealthStatus, val latencyMs: Long, val detail: String? = null)
interface HealthCheck { suspend fun check(): HealthReport }
enum class SendOutcome { SENT, TRY_LATER, SIGN_IN_AGAIN, REFUSED }
interface ScrobbleClient { suspend fun nowPlaying(track: Track): SendOutcome; suspend fun submit(scrobbles: List<Scrobble>): SendOutcome }
fun interface SponsorBlockSource { suspend fun segments(videoId: String): List<SponsorSegment> }

class FallbackStreamResolver(private val resolvers: List<StreamResolver>) : StreamResolver {
    init { require(resolvers.isNotEmpty()) { "At least one resolver is required" } }
    override val id: String = resolvers.joinToString("+") { it.id }
    private val winners = ConcurrentHashMap<String, StreamResolver>()
    override suspend fun resolve(track: Track): ResolvedStream {
        val failures = mutableListOf<Throwable>(); val remembered = winners[track.id]
        val order = if (remembered == null) resolvers else listOf(remembered) + (resolvers - remembered)
        for (resolver in order) {
            try { return resolver.resolve(track).also { winners[track.id] = resolver } } catch (e: CancellationException) { throw e } catch (e: Exception) { failures += e }
        }
        throw StreamUnavailableException(track.id, failures)
    }
}

class StreamUnavailableException(trackId: String, val causes: List<Throwable>) : Exception("No resolver could stream $trackId (${causes.size} failed)") {
    init { causes.forEach(::addSuppressed) }
}
