package app.sitara.music.source.youtube

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.Refusal
import app.sitara.music.source.api.StreamFailure
import app.sitara.music.source.api.StreamRefusedException
import app.sitara.music.source.api.StreamUnavailableException
import app.sitara.music.source.api.streamFailureOf
import java.net.InetAddress
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.abort
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import org.schabi.newpipe.extractor.exceptions.SignInConfirmNotBotException

/**
 * Live checks of the owner's acceptance track ("Niye Jabe Ki" by Xefer). Excluded from `test`; run with
 * `gradle :source:youtube:networkSmokeTest`. Skipped when YouTube cannot be reached, or when it answers this network's
 * IP with a "confirm you're not a bot" check (common on CI data-centre runners), so only real regressions fail.
 */
@Tag("network")
class NetworkSmokeTest {
    private val link = "https://music.youtube.com/watch?v=x7kGuhlXmFI"

    @BeforeEach
    fun requireNetwork() {
        assumeTrue(runCatching { InetAddress.getByName("music.youtube.com") }.isSuccess, "offline: YouTube Music is not resolvable")
        installNewPipe()
    }

    @Test
    fun `the acceptance link resolves to the song and a playable audio stream`() = runBlocking {
        val track = unlessBotChecked { YouTubeMusicSource().search(link) }.tracks.single()
        println("link -> ${track.id} | ${track.title} | ${track.artist} | ${track.durationMs} ms")
        assertEquals("x7kGuhlXmFI", track.id)
        assertTrue(track.title.contains("Niye Jabe Ki", ignoreCase = true), track.title)

        val stream = unlessBotChecked { YouTubeStreamResolver { AudioQuality.HIGH }.resolve(track) }
        println("stream -> ${stream.mimeType} ${stream.bitrateKbps} kbps, expires ${stream.expiresAtMs}")
        assertTrue(stream.url.startsWith("https://"))
        assertTrue(stream.mimeType.startsWith("audio/"), stream.mimeType)
    }

    @Test
    fun `at least one stream route plays the acceptance track, and each route reports how it fared`() = runBlocking {
        val track = Track("x7kGuhlXmFI", "Niye Jabe Ki", "Xefer", "", 0, Artwork(listOf(0)))
        val outcomes = youTubeStreamRoutes { AudioQuality.HIGH }.map { route -> route.id to runCatching { route.resolve(track) } }
        outcomes.forEach { (id, outcome) -> println("route $id -> ${outcome.fold({ "${it.mimeType} ${it.bitrateKbps} kbps" }, { it.toString() })}") }
        val failures = outcomes.mapNotNull { it.second.exceptionOrNull() }
        if (outcomes.none { it.second.isSuccess } && streamFailureOf(failures) == StreamFailure.ChallengeRequired) {
            val checked = outcomes.filter { isBotCheck(it.second.exceptionOrNull()) }.map { it.first }
            // Evidence that the routes' refusals are told apart: on a data-centre runner each one should be a challenge.
            println("bot check: ${checked.size} of ${outcomes.size} routes refused as challenges (${checked.joinToString()}), so StreamFailure.ChallengeRequired")
            abort<Unit>("YouTube asked this network to confirm it is not a bot (${checked.joinToString()})")
        }
        assertTrue(outcomes.any { it.second.isSuccess }, "no route could stream x7kGuhlXmFI")
    }

    @Test
    fun `a songs search finds the acceptance track`() = runBlocking {
        val tracks = YouTubeMusicSource().search("Niye Jabe Ki Xefer").tracks
        tracks.take(5).forEach { println("search -> ${it.id} | ${it.title} | ${it.artist}") }
        assertTrue(
            tracks.any { it.title.contains("Niye Jabe Ki", ignoreCase = true) && it.artist.contains("Xefer", ignoreCase = true) },
            "no Niye Jabe Ki by Xefer among ${tracks.size} songs",
        )
    }

    @Test
    fun `the trending chart lists songs`() = runBlocking {
        val chart = YouTubeMusicSource().trending()
        chart.tracks.take(5).forEach { println("chart ${chart.label} -> ${it.id} | ${it.title} | ${it.artist}") }
        assertTrue(chart.tracks.size >= 10, "only ${chart.tracks.size} songs in ${chart.label}")
    }

    @Test
    fun `YouTube Music Home has shelves and continues with more of them`() = runBlocking {
        val source = YouTubeMusicSource()
        val home = source.home()
        home.shelves.forEach { println("home -> ${it.title} (${it.layout}, ${it.items.size} items)") }
        println("home chips -> ${home.chips.joinToString { it.title }}")
        assertTrue(home.shelves.isNotEmpty())
        val more = source.moreHome(home.continuation ?: return@runBlocking)
        more.shelves.forEach { println("home more -> ${it.title} (${it.layout}, ${it.items.size} items)") }
        assertTrue(more.shelves.isNotEmpty(), "the continuation brought no shelves")
    }

    @Test
    fun `search suggestions complete a half-typed query`() = runBlocking {
        val suggestions = YouTubeMusicSource().suggestions("lofi")
        println("suggestions lofi -> ${suggestions.joinToString()}")
        assertTrue(suggestions.any { it.startsWith("lofi", ignoreCase = true) }, "no completion of lofi among $suggestions")
    }

    @Test
    fun `Moods and genres list tiles, and a tile opens a page of shelves`() = runBlocking {
        val source = YouTubeMusicSource()
        val sections = source.moods()
        sections.forEach { println("moods -> ${it.title}: ${it.moods.joinToString { mood -> mood.title }}") }
        val first = sections.first().moods.first()
        val page = source.moodPage(first.params)
        page.shelves.forEach { println("mood ${first.title} -> ${it.title} (${it.layout}, ${it.items.size} items)") }
        assertTrue(page.shelves.isNotEmpty(), "${first.title} opened no shelves")
    }

    // A bot check on the runner is a skip with its reason; any other failure still fails.
    private inline fun <T> unlessBotChecked(block: () -> T): T = try {
        block()
    } catch (e: Exception) {
        if (!isBotCheck(e)) throw e
        println("bot check: ${e.message}")
        abort("YouTube asked this network to confirm it is not a bot: ${e.message}")
    }

    /** NewPipe's own bot-check exception, a route's challenge refusal, or a chain of routes that all met one. */
    private fun isBotCheck(e: Throwable?): Boolean = generateSequence(e) { it.cause }.take(8).any {
        it is SignInConfirmNotBotException ||
            (it is StreamRefusedException && it.refusal == Refusal.CHALLENGE) ||
            (it is StreamUnavailableException && it.failure == StreamFailure.ChallengeRequired)
    }
}
