package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.LyricsWord
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.LyricsProvider
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.net.UnknownHostException
import java.util.Base64
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

private fun lyricsTrack(title: String = "Paper Lanterns", artist: String = "Orchid Lane", id: String = "dQw4w9WgXcQ", durationMs: Long = 214_000) = Track(id, title, artist, "", durationMs, Artwork(listOf(0)))

private class MapLyricsCache : LyricsCache {
    val entries = mutableMapOf<String, CachedLyrics>()
    override suspend fun get(trackId: String) = entries[trackId]
    override suspend fun put(trackId: String, lyrics: CachedLyrics) { entries[trackId] = lyrics }
}

private fun mockLyricsHttp(sent: MutableList<Request>, handler: (Request) -> Pair<Int, String>): OkHttpClient =
    OkHttpClient.Builder().addInterceptor { chain ->
        sent += chain.request(); val (code, body) = handler(chain.request())
        okhttp3.Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(code).message("status $code").body(body.toResponseBody()).build()
    }.build()

/** An interceptor plays KuGou, answering by path, so these tests never touch the network. */
class KugouLyricsProviderTest {
    private val sent = mutableListOf<Request>()
    private val answers = mutableMapOf<String, Pair<Int, String>>()
    private val cache = MapLyricsCache()
    private val provider = KugouLyricsProvider(mockLyricsHttp(sent) { answers[it.url.encodedPath] ?: (404 to "") }, cache, clock = { 1_000L })
    private val song = lyricsTrack("Paper Lanterns (Official Video)", id = "v1")
    private val lrc = "[ti:Paper Lanterns]\n[ar:Orchid Lane]\n[00:00.00]Paper Lanterns - Orchid Lane (兰花巷)\n[00:04.10]Lyrics by：Someone\n[00:08.20]Composed by：Someone Else\n[00:10.00]词：某人\n[00:12.00]Paper lanterns\n[00:16.00]Over the water\n[00:20.00]Music by the river"
    private fun candidate(id: String, song: String, singer: String = "Orchid Lane", duration: Long = 214_000) = """{"id":"$id","accesskey":"key$id","song":"$song","singer":"$singer","duration":$duration,"score":60}"""
    private fun search(vararg candidates: String) = 200 to """{"status":200,"errcode":200,"candidates":[${candidates.joinToString(",")}]}"""
    private fun download(lrc: String) = 200 to """{"status":200,"fmt":"lrc","charset":"utf8","content":"${Base64.getEncoder().encodeToString(lrc.toByteArray())}"}"""
    @Test fun `searches by artist and title with the length, then downloads the matching candidate`() = runTest {
        answers["/search"] = search(candidate("1", "Paper Lanterns")); answers["/download"] = download(lrc); val lyrics = provider.lyrics(song)!!; val searchCall = sent[0].url
        assertEquals("lyrics.kugou.com", searchCall.host); assertEquals("Orchid Lane - Paper Lanterns", searchCall.queryParameter("keyword")); assertEquals("214000", searchCall.queryParameter("duration"))
        assertEquals("1", sent[1].url.queryParameter("id")); assertEquals("key1", sent[1].url.queryParameter("accesskey")); assertEquals("lrc", sent[1].url.queryParameter("fmt"))
        assertTrue(lyrics.synced); assertEquals("KuGou", lyrics.source); assertEquals(LyricsSong("Paper Lanterns", "Orchid Lane", 214_000), lyrics.matched)
    }
    @Test fun `credit lines before the first sung line are dropped, later lines that look alike stay`() = runTest {
        answers["/search"] = search(candidate("1", "Paper Lanterns")); answers["/download"] = download(lrc); val lyrics = provider.lyrics(song)!!
        assertEquals(listOf("Paper lanterns", "Over the water", "Music by the river"), lyrics.lines.map { it.text }); assertEquals(12_000, lyrics.lines.first().startMs)
    }
    @Test fun `the first candidate of the same length wins over an earlier one of another length`() = runTest { answers["/search"] = search(candidate("1", "Paper Lanterns", duration = 240_000), candidate("2", "Paper Lanterns", duration = 215_500)); answers["/download"] = download("[00:01.00]Paper lanterns"); provider.lyrics(song); assertEquals("2", sent[1].url.queryParameter("id")) }
    @Test fun `a candidate with another title is not taken`() = runTest { answers["/search"] = search(candidate("1", "Lantern Festival Medley")); assertNull(provider.lyrics(song)); assertEquals(1, sent.size); assertEquals(CachedLyrics(null, null, 1_000L), cache.entries["v1"]) }
    @Test fun `a shorter title inside the song's, or another artist's song of that name, is not taken`() = runTest { answers["/search"] = search(candidate("1", "Love"), candidate("2", "Love Story", singer = "Someone Else")); assertNull(provider.lyrics(song.copy(id = "v2", title = "Love Story", artist = "Orchid Lane"))); assertEquals(1, sent.size) }
    @Test fun `an artist whose full name merely contains the requested name is rejected`() = runTest { answers["/search"] = search(candidate("1", "Paper Lanterns", singer = "Air Supply")); answers["/download"] = download(lrc); assertNull(provider.lyrics(song.copy(artist = "Air"))); assertEquals(1, sent.size) }
    @Test fun `bracketed notes and a featured credit do not stop a match`() = runTest { answers["/search"] = search(candidate("1", "Paper Lanterns (Live)", singer = "Orchid Lane、Lumen Drift")); answers["/download"] = download("[00:01.00]Paper lanterns"); provider.lyrics(song); assertEquals("1", sent[1].url.queryParameter("id")) }
    @Test fun `no candidates is a miss remembered for a week`() = runTest { answers["/search"] = search(); assertNull(provider.lyrics(song)); sent.clear(); assertNull(provider.lyrics(song)); assertTrue(sent.isEmpty()) }
    @Test fun `content that is not base64 is a miss, not a crash`() = runTest { answers["/search"] = search(candidate("1", "Paper Lanterns")); answers["/download"] = 200 to """{"status":200,"content":"%%% not base64 %%%"}"""; assertNull(provider.lyrics(song)) }
    @Test fun `lyrics without timestamps are kept as plain lyrics`() = runTest { answers["/search"] = search(candidate("1", "Paper Lanterns")); answers["/download"] = download("Paper lanterns\nOver the water"); val l = provider.lyrics(song)!!; assertEquals(false, l.synced); assertEquals(listOf("Paper lanterns", "Over the water"), l.lines.map { it.text }) }
    @Test fun `a failed call throws and is not cached`() = runTest { answers["/search"] = 503 to "busy"; assertThrows<IOException> { provider.lyrics(song) }; assertTrue(cache.entries.isEmpty()) }
}

class LrcParserTest {
    @Test fun `parses plain synced lines and sorts them`() { val l = LrcParser.parse("[ar:Someone]\n[00:12.50]Second line\n[00:01.00]First line", trackDurationMs = 20_000); assertTrue(l.synced); assertEquals(listOf("First line", "Second line"), l.lines.map { it.text }); assertEquals(1_000, l.lines[0].startMs); assertEquals(12_500, l.lines[0].endMs); assertEquals(20_000, l.lines[1].endMs) }
    @Test fun `repeats a line that carries several timestamps`() = assertEquals(listOf(1_000L, 5_000L), LrcParser.parse("[00:01.00][00:05.000]Chorus").lines.map { it.startMs })
    @Test fun `applies the offset tag`() = assertEquals(1_500, LrcParser.parse("[offset:+500]\n[00:02.00]Late").lines.single().startMs)
    @Test fun `parses enhanced word timings`() { val line = LrcParser.parse("[00:10.00]<00:10.00>Shine <00:10.40>on <00:10.90>me\n[00:12.00]Next").lines.first(); assertEquals("Shine on me", line.text); assertEquals(listOf("Shine ", "on ", "me"), line.words.map { it.text }); assertEquals(listOf(10_000L, 10_400L, 10_900L), line.words.map { it.startMs }); assertEquals(10_400, line.words[0].endMs); assertEquals(12_000, line.words[2].endMs) }
    @Test fun `keeps syllables joined and the text before the first word tag`() { val line = LrcParser.parse("[00:01.00]Oh <00:01.50>Hel<00:02.00>lo <00:02.50>world\n[00:04.00]Next").lines.first(); assertEquals("Oh Hello world", line.text); assertEquals(listOf("Oh ", "Hel", "lo ", "world"), line.words.map { it.text }); assertEquals(listOf(1_000L, 1_500L, 2_000L, 2_500L), line.words.map { it.startMs }); assertEquals(line.text, line.words.joinToString("") { it.text }) }
    @Test fun `falls back to unsynced text without timestamps`() { val l = LrcParser.parse("just\nwords"); assertFalse(l.synced); assertEquals(listOf("just", "words"), l.lines.map { it.text }) }
    @Test fun `ignores malformed tags`() = assertEquals(listOf("good"), LrcParser.parse("[xx:yy]bad\n[00:03.00]good").lines.map { it.text })
    @Test fun `parses an LRCLIB file with a negative offset, a repeated chorus and an instrumental break`() {
        val l = LrcParser.parse(checkNotNull(javaClass.getResource("/lrclib-synced.lrc")).readText(), trackDurationMs = 214_000)
        assertTrue(l.synced); assertEquals(listOf(12_350L, 17_100L, 21_250L, 24_550L, 80_650L, 85_150L), l.lines.map { it.startMs })
        assertEquals("Carry me home, carry me home", l.lines[1].text); assertEquals("Carry me home, carry me home", l.lines[4].text); assertEquals("", l.lines[2].text); assertEquals(214_000, l.lines.last().endMs)
    }
}

/** An interceptor plays LRCLIB, answering by path, so these tests never touch the network. */
class LrclibLyricsProviderTest {
    private val sent = mutableListOf<Request>()
    private val answers = mutableMapOf<String, Pair<Int, String>>()
    private val cache = MapLyricsCache()
    private var now = 1_000_000L
    private val client = mockLyricsHttp(sent) { answers[it.url.encodedPath] ?: (404 to """{"statusCode":404,"name":"TrackNotFound"}""") }
    private val provider = LrclibLyricsProvider(client, cache, clock = { now })
    private val song = lyricsTrack()
    private fun json(synced: String?, plain: String?, duration: Double = 214.0) = """{"id":1,"trackName":"Paper Lanterns","artistName":"Orchid Lane","duration":$duration,"instrumental":false,"plainLyrics":${plain?.let { "\"$it\"" } ?: "null"},"syncedLyrics":${synced?.let { "\"$it\"" } ?: "null"}}"""
    @Test fun `asks LRCLIB for the song by title, artist and length, naming the app`() = runTest {
        answers["/api/get"] = 200 to json("[00:01.00]Paper lanterns\\n[00:05.00]Over the water", "Paper lanterns\\nOver the water")
        val l = provider.lyrics(song)!!; val r = sent.single(); assertEquals("lrclib.net", r.url.host); assertEquals("Paper Lanterns", r.url.queryParameter("track_name")); assertEquals("Orchid Lane", r.url.queryParameter("artist_name"))
        assertEquals("214", r.url.queryParameter("duration")); assertEquals("Sitara (https://github.com/muhib-karim/sitara)", r.header("User-Agent")); assertTrue(l.synced)
        assertEquals(listOf("Paper lanterns", "Over the water"), l.lines.map { it.text }); assertEquals(5_000, l.lines[0].endMs); assertEquals(214_000, l.lines[1].endMs); assertEquals("LRCLIB", l.source)
    }
    @Test fun `keeps the song LRCLIB matched, with its length, with the lyrics and in the cache`() = runTest {
        answers["/api/get"] = 200 to json("[00:01.00]Paper lanterns", null, duration = 215.0); val l = provider.lyrics(song)!!; sent.clear()
        assertEquals("LRCLIB", provider.name); assertEquals(LyricsSong("Paper Lanterns", "Orchid Lane", 215_000), l.matched); assertEquals(l, provider.lyrics(song)); assertTrue(sent.isEmpty(), "the second answer comes from the cache")
    }
    @Test fun `falls back to plain lyrics when nothing is synced`() = runTest { answers["/api/get"] = 200 to json(null, "Paper lanterns\\nOver the water"); val l = provider.lyrics(song)!!; assertFalse(l.synced); assertEquals(listOf("Paper lanterns", "Over the water"), l.lines.map { it.text }) }
    @Test fun `searches when there is no exact match and prefers synced lyrics of the same length`() = runTest {
        answers["/api/search"] = 200 to "[" + listOf(json("[00:01.00]Far away", "Far away", duration = 260.0), json(null, "Close but plain", duration = 215.0), json("[00:01.00]Close and synced", "Close and synced", duration = 213.0)).joinToString(",") + "]"
        val l = provider.lyrics(song)!!; assertEquals(listOf("/api/get", "/api/search"), sent.map { it.url.encodedPath }); assertEquals("Paper Lanterns", sent[1].url.queryParameter("track_name")); assertEquals(listOf("Close and synced"), l.lines.map { it.text })
    }
    @Test fun `asks with the cleaned title first, then with the title as uploaded`() = runTest {
        val video = song.copy(title = "Paper Lanterns (feat. Kite) (Official Video)", artist = "Orchid Lane - Topic"); assertNull(provider.lyrics(video))
        assertEquals(listOf("/api/get" to "Paper Lanterns", "/api/search" to "Paper Lanterns", "/api/get" to video.title, "/api/search" to video.title), sent.map { it.url.encodedPath to it.url.queryParameter("track_name") })
        assertEquals(listOf("Orchid Lane", "Orchid Lane", video.artist, video.artist), sent.map { it.url.queryParameter("artist_name") })
    }
    @Test fun `lyrics found with the cleaned title need no second lookup`() = runTest { answers["/api/get"] = 200 to json(null, "Paper lanterns"); provider.lyrics(song.copy(title = "Paper Lanterns (Official Video)")); assertEquals(listOf("Paper Lanterns"), sent.map { it.url.queryParameter("track_name") }) }
    @Test fun `a search with nothing of the same length finds nothing`() = runTest { answers["/api/search"] = 200 to "[${json("[00:01.00]Other song", null, duration = 320.0)}]"; assertNull(provider.lyrics(song)) }
    @Test fun `a song with no lyrics is not looked up again for a week`() = runTest {
        assertNull(provider.lyrics(song)); val lookups = sent.size; now += 6 * DAY_MS; assertNull(provider.lyrics(song)); assertEquals(lookups, sent.size)
        now += 2 * DAY_MS; answers["/api/get"] = 200 to json(null, "Found at last"); assertEquals(listOf("Found at last"), provider.lyrics(song)!!.lines.map { it.text })
    }
    @Test fun `cached lyrics are used without asking LRCLIB`() = runTest { cache.entries[song.id] = CachedLyrics("[00:02.00]From the cache", null, fetchedAtMs = 0); assertEquals(listOf("From the cache"), provider.lyrics(song)!!.lines.map { it.text }); assertTrue(sent.isEmpty()) }
    @Test fun `a server error fails the lookup and caches nothing`() = runTest { answers["/api/get"] = 503 to """{"statusCode":503,"name":"ServerOverloaded"}"""; assertTrue(runCatching { provider.lyrics(song) }.exceptionOrNull() is IOException); assertTrue(cache.entries.isEmpty()) }
    @Test fun `lyrics still show when the cache cannot be written`() = runTest {
        answers["/api/get"] = 200 to json(null, "Paper lanterns")
        val full = object : LyricsCache { override suspend fun get(trackId: String): CachedLyrics? = null; override suspend fun put(trackId: String, lyrics: CachedLyrics) = throw IOException("disk full") }
        assertEquals(listOf("Paper lanterns"), LrclibLyricsProvider(client, full).lyrics(song)!!.lines.map { it.text })
    }
    @Test fun `an instrumental has no lyrics`() = runTest { answers["/api/get"] = 200 to """{"id":2,"trackName":"Paper Lanterns","duration":214.0,"instrumental":true,"plainLyrics":null,"syncedLyrics":null}"""; assertNull(provider.lyrics(song)) }
    private companion object { const val DAY_MS = 24 * 60 * 60 * 1_000L }
}

class LyricsCursorTest {
    private val lyrics = LrcParser.parse("[00:01.00]<00:01.00>one <00:02.00>two\n[00:03.00]three\n[00:06.00]four", trackDurationMs = 8_000)
    @Test fun `no active line before the first timestamp`() = assertEquals(-1, LyricsCursor.activeLineIndex(lyrics.lines, 500))
    @Test fun `finds the active line by binary search`() { assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, 1_000)); assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, 2_999)); assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000)); assertEquals(2, LyricsCursor.activeLineIndex(lyrics.lines, 7_999)) }
    @Test fun `at one and a half times speed each line starts on its media time, sooner by the clock`() { val samples = (0L..6_000L step 250).map { it to it * 3 / 2 }; assertEquals(listOf(750L, 2_000L, 4_000L), lyrics.lines.indices.map { l -> samples.first { (_, m) -> LyricsCursor.activeLineIndex(lyrics.lines, m) == l }.first }, "lines at 1 s, 3 s and 6 s of the song") }
    @Test fun `reports word progress inside a line`() { val l = lyrics.lines[0]; assertEquals(0f, LyricsCursor.wordProgress(l.words[0], 1_000)); assertEquals(0.5f, LyricsCursor.wordProgress(l.words[0], 1_500)); assertEquals(1f, LyricsCursor.wordProgress(l.words[0], 2_500)); assertEquals(1, LyricsCursor.activeWordIndex(l, 2_100)) }
    @Test fun `plain lyrics never have an active line`() { assertEquals(-1, LyricsCursor.activeLineIndex(Lyrics(listOf(LyricsLine(0, 0, "just"), LyricsLine(0, 0, "words")), synced = false), 99_000)); assertEquals(0, LyricsCursor.activeLineIndex(lyrics, 1_000)) }
    @Test fun `a positive offset activates the previous line at a boundary`() { assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000)); assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, 0))); assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, 500))); assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(6_000, 500))) }
    @Test fun `a negative offset activates the next line at a boundary`() { assertEquals(-1, LyricsCursor.activeLineIndex(lyrics.lines, 500)); assertEquals(0, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(500, -500))); assertEquals(1, LyricsCursor.activeLineIndex(lyrics.lines, 3_000)); assertEquals(2, LyricsCursor.activeLineIndex(lyrics.lines, LyricsCursor.offsetPosition(3_000, -3_000))) }
    @Test fun `the offset never moves the song before its start`() { assertEquals(0, LyricsCursor.offsetPosition(200, 5_000)); assertEquals(0, LyricsCursor.seekPosition(1_000, -5_000)) }
    @Test fun `a tapped line seeks to the inverse of its offset`() { assertEquals(3_500, LyricsCursor.seekPosition(3_000, 500)); assertEquals(2_500, LyricsCursor.seekPosition(3_000, -500)); for (offset in listOf(-500L, 0L, 500L)) assertEquals(3_000, LyricsCursor.offsetPosition(LyricsCursor.seekPosition(3_000, offset), offset), "offset $offset round trips") }
    @Test fun `karaoke and word lookups share the lyric offset`() {
        val line = lyrics.lines[0]; assertEquals(0.5f, LyricsCursor.wordProgress(line.words[0], 1_000, -500)); assertEquals(1, LyricsCursor.activeWordIndex(line, 1_750, -500))
        val karaoke = LrcParser.parse("[00:01.00]Oh <00:01.50>Hel<00:02.00>lo <00:02.50>world\n[00:04.00]Next").lines.first(); assertEquals(KaraokeSweep(sungEnd = 3, activeStart = 3, activeEnd = 6, activeProgress = 0.5f), LyricsCursor.sweep(karaoke, 1_250, -500))
    }
    @Test fun `karaoke sweep reports character offsets for sung and active spans`() {
        val line = LrcParser.parse("[00:01.00]Oh <00:01.50>Hel<00:02.00>lo <00:02.50>world\n[00:04.00]Next").lines.first()
        assertEquals(KaraokeSweep(sungEnd = 0, activeStart = 0, activeEnd = 0, activeProgress = 0f), LyricsCursor.sweep(line, 500))
        assertEquals(KaraokeSweep(sungEnd = 3, activeStart = 3, activeEnd = 6, activeProgress = 0.5f), LyricsCursor.sweep(line, 1_750))
        val done = LyricsCursor.sweep(line, 9_000); assertEquals(line.text.length, done.sungEnd); assertEquals(done.activeStart, done.activeEnd)
    }
}

class LyricsQueryTest {
    private fun query(title: String, artist: String) = lyricsQuery(lyricsTrack(title, artist, "id", 200_000))
    @ParameterizedTest(name = "{0} by {1} -> {2} by {3}")
    @CsvSource(
        delimiter = '|',
        textBlock = """
        expectations (feat. Chappell Roan) (Official Music Video) | Orchid Lane         | expectations          | Orchid Lane
        Paper Lanterns (Official Video)                           | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Official Audio)                           | Orchid Lane - Topic | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Lyric Video)                              | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Lyrics)                                   | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns [Lyrics]                                   | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Visualizer)                               | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Audio)                                    | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns [HD]                                       | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (4K Remaster)                              | Orchid Lane         | Paper Lanterns        | Orchid Lane
        PAPER LANTERNS (OFFICIAL MUSIC VIDEO)                     | Orchid Lane         | PAPER LANTERNS        | Orchid Lane
        Paper Lanterns ft. Kite                                   | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns feat. Kite & Moth (Official Video)         | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns [feat. Kite]                               | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Paper Lanterns (featuring Kite)                           | Orchid Lane         | Paper Lanterns        | Orchid Lane
        Orchid Lane ft. Kite - Paper Lanterns (Official Video)    | Paper Records       | Paper Lanterns        | Orchid Lane
        Orchid Lane - Paper Lanterns ft. Kite                     | OrchidLaneVEVO      | Paper Lanterns        | Orchid Lane
        Paper Lanterns (Acoustic) (Official Audio)                | Orchid Lane - Topic | Paper Lanterns (Acoustic) | Orchid Lane
        Left Behind                                               | Orchid Lane         | Left Behind           | Orchid Lane
        Soft Light                                                | Orchid Lane         | Soft Light            | Orchid Lane""",
    )
    fun `real-world video titles become the song and its artist`(title: String, artist: String, song: String, songArtist: String) = assertEquals(LyricsQuery(song, songArtist), query(title, artist))
    @Test fun `a clean song title is asked as it is`() = assertEquals(LyricsQuery("Paper Lanterns", "Orchid Lane"), query("Paper Lanterns", "Orchid Lane"))
    @Test fun `video labels in brackets are dropped, other brackets kept`() {
        assertEquals("Paper Lanterns", query("Paper Lanterns (Official Music Video)", "Orchid Lane").title); assertEquals("Paper Lanterns", query("Paper Lanterns [Official Audio] (Lyrics)", "Orchid Lane").title)
        assertEquals("Paper Lanterns", query("Paper Lanterns (Visualizer) [4K]", "Orchid Lane").title); assertEquals("Paper Lanterns (Acoustic)", query("Paper Lanterns (Acoustic)", "Orchid Lane").title)
        assertEquals("Paper Lanterns", query("Paper Lanterns (feat. Kite) | Official Video", "Orchid Lane").title)
    }
    @Test fun `an artist prefix in the title moves to the artist`() { assertEquals(LyricsQuery("Paper Lanterns", "Orchid Lane"), query("Orchid Lane - Paper Lanterns (Official Video)", "Orchid Lane")); assertEquals(LyricsQuery("Paper Lanterns", "Orchid Lane"), query("Orchid Lane - Paper Lanterns", "OrchidLaneVEVO")); assertEquals(LyricsQuery("Paper Lanterns", "Orchid Lane"), query("Orchid Lane – Paper Lanterns", "Paper Records")) }
    @Test fun `a version after the dash stays in the title`() { assertEquals(LyricsQuery("Paper Lanterns - Remastered 2011", "Orchid Lane"), query("Paper Lanterns - Remastered 2011", "Orchid Lane")); assertEquals(LyricsQuery("Paper Lanterns - Live at the Harbour", "Orchid Lane"), query("Paper Lanterns - Live at the Harbour", "Orchid Lane")) }
    @Test fun `a VEVO channel name is the artist without VEVO`() { assertEquals("Orchid Lane", query("Paper Lanterns", "Orchid LaneVEVO").artist); assertEquals("Olivia Rodrigo", query("expectations", "OliviaRodrigoVEVO").artist); assertEquals("ACDC", query("Thunderstruck", "ACDCVEVO").artist) }
    @Test fun `a Topic channel name is the artist without Topic`() = assertEquals("Orchid Lane", query("Paper Lanterns", "Orchid Lane - Topic").artist)
}

/** Every source is asked at once; their lyrics are ranked, a failed or silent source is left out, and the listener's pick wins. */
class LyricsSourcesTest {
    private val song = lyricsTrack()
    private val exact = LyricsSong("Paper Lanterns", "Orchid Lane", 214_000)
    private val choices = object : LyricsChoices { val picked = mutableMapOf<String, String>(); override suspend fun get(trackId: String) = picked[trackId]; override suspend fun put(trackId: String, providerId: String) { picked[trackId] = providerId } }
    private class Source(override val id: String, val answer: suspend () -> Lyrics?) : LyricsProvider { override val name: String = id.uppercase(); override suspend fun lyrics(track: Track): Lyrics? = answer() }
    private fun lyrics(synced: Boolean, matched: LyricsSong? = exact) = Lyrics(listOf(LyricsLine(0, 4_000, "Paper lanterns")), synced, source = "test", matched = matched)
    private fun sources(vararg providers: LyricsProvider) = LyricsSources(providers.toList(), choices)
    @Test fun `synced lyrics come before plain ones whichever source answered`() = runTest { assertEquals(listOf("synced", "plain"), sources(Source("plain") { lyrics(synced = false) }, Source("synced") { lyrics(synced = true) }).lookUp(song).map { it.providerId }) }
    @Test fun `of lyrics alike, those as long as the song come first`() = runTest { assertEquals(listOf("same", "longer"), sources(Source("longer") { lyrics(synced = false, matched = exact.copy(durationMs = 260_000)) }, Source("same") { lyrics(synced = false, matched = exact.copy(durationMs = 215_500)) }).lookUp(song).map { it.providerId }) }
    @Test fun `of lyrics alike and as long, the exact title and artist come first, in any case`() = runTest { assertEquals(listOf("exact", "other"), sources(Source("other") { lyrics(synced = true, matched = exact.copy(title = "Paper Lanterns Reprise")) }, Source("exact") { lyrics(synced = true, matched = exact.copy(title = "paper lanterns", artist = "ORCHID LANE")) }).lookUp(song).map { it.providerId }) }
    @Test fun `with LRCLIB finding nothing, KuGou's synced lyrics lead YouTube Music's plain ones`() = runTest { assertEquals(listOf("kugou", "youtube-music"), sources(Source("lrclib") { null }, Source("kugou") { lyrics(synced = true, matched = exact.copy(durationMs = 215_000)) }, Source("youtube-music") { lyrics(synced = false, matched = null) }).lookUp(song).map { it.providerId }) }
    @Test fun `a source that fails leaves the lyrics the others found`() = runTest { assertEquals(listOf("up"), sources(Source("down") { throw IOException("503") }, Source("up") { lyrics(synced = false) }).lookUp(song).map { it.providerId }) }
    @Test fun `a source that does not answer in time is left out after ten seconds`() = runTest { assertEquals(listOf("up"), sources(Source("silent") { awaitCancellation() }, Source("up") { lyrics(synced = true) }).lookUp(song).map { it.providerId }); assertEquals(10_000, currentTime) }
    @Test fun `nothing found anywhere is an empty answer`() = runTest { assertEquals(emptyList<LyricsMatch>(), sources(Source("a") { null }, Source("b") { null }).lookUp(song)) }
    @Test fun `nothing found while a source failed or fell silent is a failure that can be tried again`() = runTest {
        val failed = runCatching { sources(Source("a") { null }, Source("down") { throw IOException("offline") }).lookUp(song) }.exceptionOrNull()
        val silent = runCatching { sources(Source("a") { null }, Source("silent") { awaitCancellation() }).lookUp(song) }.exceptionOrNull()
        assertTrue(failed is IOException, "got $failed"); assertTrue(silent is IOException, "got $silent")
    }
    @Test fun `the source the listener picked comes first and stays picked for the song`() = runTest {
        val s = sources(Source("synced") { lyrics(synced = true) }, Source("plain") { lyrics(synced = false) }); s.choose(song, "plain")
        assertEquals(listOf("plain", "synced"), s.lookUp(song).map { it.providerId }); assertEquals("plain", choices.picked[song.id]); assertEquals(listOf("synced", "plain"), s.lookUp(song.copy(id = "other")).map { it.providerId })
    }
    @Test fun `a picked source that no longer has the song gives way to the ranking`() = runTest { choices.picked[song.id] = "gone"; assertEquals(listOf("synced", "plain"), sources(Source("gone") { null }, Source("plain") { lyrics(synced = false) }, Source("synced") { lyrics(synced = true) }).lookUp(song).map { it.providerId }) }
    @Test fun `the sources are named in the order they are asked`() = assertEquals(listOf("LRCLIB", "YOUTUBE"), sources(Source("lrclib") { null }, Source("youtube") { null }).names)
    @Test fun `streaming waterfall emits the fast source immediately and upgrades when word-synced arrives`() = runTest {
        val wordSynced = Lyrics(listOf(LyricsLine(0, 4_000, "Paper lanterns", listOf(LyricsWord("Paper", 0, 1_500)))), synced = true, source = "betterlyrics", matched = exact)
        val emissions = sources(Source("lrclib") { delay(50); lyrics(synced = true) }, Source("betterlyrics") { delay(500); wordSynced }).lookUpStream(song).toList()
        assertEquals(2, emissions.size); assertEquals(listOf("lrclib"), emissions[0].map { it.providerId }); assertEquals(listOf("betterlyrics", "lrclib"), emissions[1].map { it.providerId })
    }
}

class LyricsTransliteratorTest {
    private fun tr(s: String) = LyricsTransliterator.transliterateLine(s)
    @Test fun `detects supported scripts and ignores pure Latin or empty lines`() {
        listOf("", "   ", "Hello, world! 2026").forEach { assertFalse(LyricsTransliterator.hasTransliterableScript(it)) }; assertNull(tr("")); assertNull(tr("Shine on, Sitara!"))
        listOf("সিতারা", "सितारा", "ستارہ", "さくら", "コーヒー", "사랑해", "Привет").forEach { assertTrue(LyricsTransliterator.hasTransliterableScript(it)) }
    }
    @Test fun `transliterates Bangla with inherent vowel, hasanta, nukta, chandrabindu, khanda ta and conjuncts`() = listOf("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি" to "amar sonar bangla, ami tomay bhalobasi", "সিতারা" to "sitara", "স্বপ্ন" to "swopno", "কষ্ট" to "koshto", "হঠাৎ" to "hothat", "চাঁদ" to "chand", "রং" to "rong", "দুঃখ" to "duhkho", "হৃদয়" to "hridoy", "পাড়ি" to "pari", "পাড\u09BCি" to "pari", "আষাঢ়" to "asharh", "শ্যাম" to "shyam", "ক্ষমা" to "khoma", "অক্ষর" to "okkhor", "জ্ঞান" to "gyan").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates Hindi Devanagari with schwa deletion, halant, anusvara and nukta consonants`() = listOf("तुम ही हो" to "tum hi ho", "सितारा" to "sitara", "नमस्ते" to "namaste", "सपना" to "sapna", "धड़कन" to "dharkan", "चाँद" to "chand", "रंग" to "rang", "संभव" to "sambhav", "प्यार" to "pyar", "ज्ञान" to "gyan", "क़यामत" to "qayamat", "ख़बर" to "khabar", "ग़ज़ल" to "ghazal", "ज़िंदगी" to "zindagi", "बड़ा" to "bara", "पढ़ना" to "parhna", "फ़िज़ा" to "fiza", "\u0958" to "qa", "\u095E" to "fa").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates Urdu and Perso-Arabic including Urdu letters and harakat`() = listOf("سلام" to "salam", "چاند" to "chand", "گھر" to "ghar", "پیار" to "pyar", "آواز" to "aawaz", "ہوا" to "hawa", "کہاں" to "kahan", "سِتارہ" to "sitara", "مُحَبَّت" to "muhabbat", "اُردُو" to "urdu", "اُردو" to "urdo", "مےرے" to "mere", "پ ٹ چ ڈ ڑ ژ گ ں ے" to "p t ch d r zh g n e").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates Japanese Hiragana and Katakana to Hepburn Romaji with digraphs, sokuon and choonpu`() = listOf("さくら" to "sakura", "ありがとう" to "arigatou", "きゃく" to "kyaku", "しょうらい" to "shourai", "ずっと" to "zutto", "まっちゃ" to "matcha", "しんや" to "shin'ya", "れんあい" to "ren'ai", "コーヒー" to "koohii", "メロディー" to "merodii", "カフェ" to "kafe", "スター" to "sutaa", "ロック・ロール" to "rokku rooru").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates Korean Hangul syllables via algorithmic Unicode decomposition`() = listOf("사랑해" to "saranghae", "안녕하세요" to "annyeonghaseyo", "서울" to "seoul", "한국" to "hanguk", "한국어" to "hangugeo", "감사합니다" to "gamsahamnida", "별빛" to "byeolbit", "있어" to "isseo", "몰라" to "molla", "ㅋㅋㅋ" to "kkk").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates Cyrillic while preserving case and punctuation`() = listOf("Привет, мир!" to "Privet, mir!", "МОСКВА" to "MOSKVA", "Любовь и музыка" to "Lyubov i muzyka", "Шоу начинается" to "Shou nachinayetsya", "Счастье" to "Schastye", "Ещё раз" to "Yeshchyo raz", "ШОУ" to "SHOU").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `preserves mixed Latin words, spaces, numbers and punctuation`() = listOf("Baby আমার mon! (2026)" to "Baby amar mon! (2026)", "Sitara · সিতারা — سِتارہ" to "Sitara · sitara — sitara", "ずっと love you, 사랑해!" to "zutto love you, saranghae!").forEach { (i, e) -> assertEquals(e, tr(i)) }
    @Test fun `transliterates whole Lyrics object line by line preserving nulls for Latin and blank lines`() {
        val lyrics = Lyrics(listOf(LyricsLine(0L, 2_000L, "Hello sunshine"), LyricsLine(2_000L, 4_000L, ""), LyricsLine(4_000L, 6_000L, "আমার সোনার বাংলা"), LyricsLine(6_000L, 8_000L, "तुम ही हो"), LyricsLine(8_000L, 10_000L, "사랑해 forever")), synced = true, source = "test")
        assertEquals(listOf(null, null, "amar sonar bangla", "tum hi ho", "saranghae forever"), LyricsTransliterator.transliterate(lyrics)); assertEquals(emptyList<String?>(), LyricsTransliterator.transliterate(Lyrics.Empty))
    }
}

/** An interceptor plays MyMemory, by default "translating" by upper-casing each line, so these tests never touch the network. */
class MyMemoryTranslatorTest {
    private val sent = mutableListOf<Request>()
    private var answer: (q: String) -> Pair<Int, String> = { q -> 200 to reply(q.uppercase(), detected = "es") }
    private var offline = false
    private val cache = object : TranslationCache { val entries = mutableMapOf<Triple<String, String, String>, LyricsTranslation>(); override suspend fun get(trackId: String, providerId: String, language: String) = entries[Triple(trackId, providerId, language)]; override suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) { entries[Triple(trackId, providerId, translation.toLanguage)] = translation } }
    private val translator = MyMemoryTranslator(mockLyricsHttp(sent) { req -> if (offline) throw UnknownHostException("api.mymemory.translated.net"); answer(req.url.queryParameter("q").orEmpty()) }, cache)
    private fun reply(text: String, detected: String? = null, status: Any = 200, quotaFinished: Boolean = false, details: String = ""): String {
        val data = JsonWriter.string().`object`().`object`("responseData").value("translatedText", text); if (detected != null) data.value("detectedLanguage", detected)
        return data.end().value("responseStatus", status).value("quotaFinished", quotaFinished).value("responseDetails", details).end().done()
    }
    private suspend fun problemOf(lines: List<String>): TranslationProblem? = (runCatching { translator.translate("t1", "lrclib", lines, "en") }.exceptionOrNull() as? TranslationException)?.problem
    @Test fun `sends each distinct line once, from a detected language, and gives every line its translation`() = runTest {
        val t = translator.translate("t1", "lrclib", listOf("Hola", "", "Adiós", "Hola"), "en"); val r = sent.single()
        assertEquals("api.mymemory.translated.net", r.url.host); assertEquals("Hola\nAdiós", r.url.queryParameter("q")); assertEquals("autodetect|en", r.url.queryParameter("langpair"))
        assertEquals("Sitara (https://github.com/muhib-karim/sitara)", r.header("User-Agent")); assertEquals(LyricsTranslation(listOf("HOLA", "", "ADIÓS", "HOLA"), fromLanguage = "es", toLanguage = "en"), t)
    }
    @Test fun `long lyrics go in requests of at most 500 bytes`() = runTest {
        val lines = List(40) { "Línea número $it de una canción larga" }; val t = translator.translate("t1", "lrclib", lines, "en")
        assertTrue(sent.size > 1); assertTrue(sent.all { it.url.queryParameter("q")!!.toByteArray().size <= 500 }, "every request within MyMemory's limit"); assertEquals(lines.map { it.uppercase() }, t.lines)
    }
    @Test fun `one oversized multilingual line is split without losing text or line structure`() = runTest {
        val line = "আলো 🌟 روشنی ".repeat(65).trim(); val t = translator.translate("long", "lrclib", listOf(line, "", line), "en")
        assertTrue(sent.size > 1); assertTrue(sent.all { it.url.queryParameter("q")!!.toByteArray(Charsets.UTF_8).size <= 500 }); assertTrue(sent.none { it.url.queryParameter("q")!!.contains('\uFFFD') }); assertEquals(listOf(line, "", line), t.lines)
    }
    @Test fun `lines MyMemory merged are asked for one by one`() = runTest {
        answer = { q -> 200 to reply(if ('\n' in q) "ONE LINE ONLY" else q.uppercase(), detected = "es") }
        val t = translator.translate("t1", "lrclib", listOf("Hola", "Adiós"), "en"); assertEquals(listOf("Hola\nAdiós", "Hola", "Adiós"), sent.map { it.url.queryParameter("q") }); assertEquals(listOf("HOLA", "ADIÓS"), t.lines)
    }
    @Test fun `a translation is kept per song, source and language`() = runTest {
        val first = translator.translate("t1", "lrclib", listOf("Hola"), "en"); sent.clear(); assertEquals(first, translator.translate("t1", "lrclib", listOf("Hola"), "en")); assertTrue(sent.isEmpty())
        translator.translate("t1", "lrclib", listOf("Hola"), "bn"); translator.translate("t1", "youtube-music", listOf("Hola"), "en"); assertEquals(2, sent.size, "another language or source is translated anew")
    }
    @Test fun `the free daily limit is its own problem, and nothing is kept`() = runTest { answer = { 200 to reply("MYMEMORY WARNING: YOU USED ALL AVAILABLE FREE TRANSLATIONS FOR TODAY", status = 429, quotaFinished = true) }; assertEquals(TranslationProblem.DAILY_LIMIT, problemOf(listOf("Hola"))); assertTrue(cache.entries.isEmpty()) }
    @Test fun `lyrics already in the language are their own problem`() = runTest { answer = { 200 to reply("PLEASE SELECT TWO DISTINCT LANGUAGES", status = "403", details = "PLEASE SELECT TWO DISTINCT LANGUAGES") }; assertEquals(TranslationProblem.SAME_LANGUAGE, problemOf(listOf("Hello"))) }
    @Test fun `lines already in the language stay untranslated when others are not`() = runTest {
        val lines = List(8) { "Line $it ".padEnd(100, 'a') } + List(4) { "Línea $it ".padEnd(99, 'o') }
        answer = { q -> 200 to if (q.startsWith("Line")) reply("PLEASE SELECT TWO DISTINCT LANGUAGES", status = "403") else reply(q.uppercase(), detected = "es") }
        val t = translator.translate("t1", "lrclib", lines, "en"); assertEquals(3, sent.size); assertEquals(List(8) { "" } + lines.drop(8).map { it.uppercase() }, t.lines); assertEquals("es", t.fromLanguage)
    }
    @Test fun `no connection is the offline problem`() = runTest { offline = true; assertEquals(TranslationProblem.OFFLINE, problemOf(listOf("Hola"))) }
    @Test fun `a server error is a service problem, and nothing is kept`() = runTest { answer = { 503 to "Service Unavailable" }; assertEquals(TranslationProblem.SERVICE, problemOf(listOf("Hola"))); assertTrue(cache.entries.isEmpty()) }
}

class TtmlParserTest {
    @Test fun `parses word-synced ttml with duet alignment and background vocals`() {
        val xml = """<tt xmlns="http://www.w3.org/ns/ttml" xmlns:ttm="http://www.w3.org/ns/ttml#metadata"><body><div><p begin="00:01.000" end="00:04.200" ttm:agent="v1"><span begin="00:01.000" end="00:01.800">Sitara</span> <span begin="00:01.900" end="00:03.200">light &amp; dark</span> <span ttm:role="x-bg">(shine on)</span></p><p begin="00:04.500" end="00:08.000" ttm:agent="v2"><span begin="00:04.500" end="00:06.000">Echoes</span> <span begin="00:06.100" end="00:08.000">return</span></p><p begin="00:08.200" end="00:10.000" ttm:role="x-bg">Ooh-oh</p></div></body></tt>"""
        val l = TtmlParser.parse(xml, source = "BetterLyrics"); assertNotNull(l); assertTrue(l!!.synced); assertEquals("BetterLyrics", l.source); assertEquals(3, l.lines.size)
        val first = l.lines[0]; assertEquals(1_000L, first.startMs); assertEquals(4_200L, first.endMs); assertEquals("Sitara light & dark", first.text); assertEquals(LyricVoice.LEAD, first.voice)
        assertEquals("shine on", first.backgroundText); assertEquals(2, first.words.size); assertEquals("Sitara", first.words[0].text); assertEquals(1_900L, first.words[1].startMs)
        assertEquals(LyricVoice.OPPOSITE, l.lines[1].voice); assertEquals("Echoes return", l.lines[1].text); assertEquals(LyricVoice.BACKGROUND, l.lines[2].voice); assertEquals("Ooh-oh", l.lines[2].text)
    }
    @Test fun `parses hh mm ss and second suffix timestamps and rejects non-ttml`() { assertEquals(3_661_500L, TtmlParser.parseTimestampMs("01:01:01.500")); assertEquals(12_340L, TtmlParser.parseTimestampMs("12.34s")); assertEquals(450L, TtmlParser.parseTimestampMs("450ms")); assertNull(TtmlParser.parse("just plain text without paragraphs")) }
}
