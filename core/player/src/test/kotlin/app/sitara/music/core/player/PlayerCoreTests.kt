package app.sitara.music.core.player

import androidx.media3.common.Player
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.scheduler.Requirements
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.api.StreamUnavailableException
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URI
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class StreamPolicyTest {
    @Test fun `the player loads only queue tracks and https`() { assertTrue(StreamPolicy.mayLoad("sitara")); assertTrue(StreamPolicy.mayLoad("https")); assertFalse(StreamPolicy.mayLoad("file")); assertFalse(StreamPolicy.mayLoad("content")); assertFalse(StreamPolicy.mayLoad("http")); assertFalse(StreamPolicy.mayLoad(null)) }
    @Test fun `resolved streams must be https`() { assertTrue(StreamPolicy.mayStream("https://example.org/a.mp3")); assertFalse(StreamPolicy.mayStream("http://example.org/a.mp3")); assertFalse(StreamPolicy.mayStream("file:///sdcard/a.mp3")) }
}

class DownloadsTest {
    private val song = Track("dQw4w9WgXcQ", "Song – “quoted” ✦", "Artist", "Album", 213_000, Artwork(listOf(0xFF102030.toInt(), 7), "https://i.example.org/c.jpg"), explicit = true, artistId = "UC123")
    @Test fun `a song's details survive the trip through its download`() { assertEquals(song, DownloadedTrack.decode(DownloadedTrack.encode(song))) }
    @Test fun `missing cover image and artist page stay missing, not empty`() { val bare = song.copy(artwork = Artwork(listOf(1)), artistId = null, explicit = false); assertEquals(bare, DownloadedTrack.decode(DownloadedTrack.encode(bare))) }
    @Test fun `unreadable data gives no song instead of crashing`() { val bytes = DownloadedTrack.encode(song); assertNull("truncated", DownloadedTrack.decode(bytes.copyOf(bytes.size / 2))); assertNull("unknown version", DownloadedTrack.decode(bytes.copyOf().also { it[0] = 9 })); assertNull("empty", DownloadedTrack.decode(ByteArray(0))) }
    @Test fun `finished, failed and running downloads map straight across`() { assertEquals(DownloadState.DOWNLOADED, downloadState(Download.STATE_COMPLETED, Requirements.NETWORK_UNMETERED)); assertEquals(DownloadState.FAILED, downloadState(Download.STATE_FAILED, 0)); assertEquals(DownloadState.DOWNLOADING, downloadState(Download.STATE_DOWNLOADING, 0)) }
    @Test fun `a queued download says what it waits for`() { assertEquals(DownloadState.WAITING, downloadState(Download.STATE_QUEUED, 0)); assertEquals("on mobile data with Wi-Fi only on", DownloadState.WAITING_FOR_WIFI, downloadState(Download.STATE_QUEUED, Requirements.NETWORK_UNMETERED)); assertEquals("offline with Wi-Fi only on", DownloadState.WAITING_FOR_WIFI, downloadState(Download.STATE_QUEUED, Requirements.NETWORK or Requirements.NETWORK_UNMETERED)); assertEquals("offline with Wi-Fi only off", DownloadState.WAITING_FOR_NETWORK, downloadState(Download.STATE_RESTARTING, Requirements.NETWORK)) }
    @Test fun `progress is a whole percent once the size is known`() { assertNull(downloadPercent(-1f)); assertEquals(0, downloadPercent(0f)); assertEquals(42, downloadPercent(42.9f)); assertEquals(100, downloadPercent(100.4f)) }
}

class ControllerPolicyTest {
    private val ownUid = 10_123
    private fun caller(pkg: String, uid: Int = 10_999, trusted: Boolean = false, notification: Boolean = false, car: Boolean = false) = ControllerIdentity(pkg, uid, trusted, notification, car)
    @Test fun `the app itself gets full access`() { assertEquals(ControllerAccess.FULL, ControllerPolicy.access(caller("app.sitara.music", uid = ownUid), ownUid)) }
    @Test fun `system surfaces get playback controls only`() { assertEquals(ControllerAccess.PLAYBACK_ONLY, ControllerPolicy.access(caller("app.sitara.music", uid = ownUid, notification = true), ownUid)); assertEquals(ControllerAccess.PLAYBACK_ONLY, ControllerPolicy.access(caller("com.android.bluetooth", trusted = true), ownUid)); assertEquals(ControllerAccess.PLAYBACK_ONLY, ControllerPolicy.access(caller("com.android.bluetooth", uid = 1_002), ownUid)) }
    @Test fun `the car may browse the library as well as control playback`() { assertEquals(ControllerAccess.BROWSE, ControllerPolicy.access(caller("com.google.android.projection.gearhead", car = true), ownUid)); assertEquals(ControllerAccess.BROWSE, ControllerPolicy.access(caller("com.android.car.media", uid = 1_000, trusted = true, car = true), ownUid)) }
    @Test fun `unknown apps are rejected`() { assertEquals(ControllerAccess.REJECT, ControllerPolicy.access(caller("com.example.other"), ownUid)) }
    @Test fun `claiming the app's package name from another uid is not enough`() { assertEquals(ControllerAccess.REJECT, ControllerPolicy.access(caller("app.sitara.music", uid = 10_500), ownUid)) }
    @Test fun `playback commands cannot replace the queue or change volume`() { val a = ControllerPolicy.PLAYBACK_COMMANDS; assertTrue(Player.COMMAND_PLAY_PAUSE in a && Player.COMMAND_SEEK_TO_NEXT in a && Player.COMMAND_SEEK_TO_PREVIOUS in a && Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM in a); assertFalse(Player.COMMAND_SET_MEDIA_ITEM in a || Player.COMMAND_CHANGE_MEDIA_ITEMS in a || Player.COMMAND_SET_VOLUME in a || Player.COMMAND_SET_SHUFFLE_MODE in a) }
}

class LibraryBrowserTest {
    private val songs = (1..3).map { testTrack("id$it", "Song $it", "Artist $it", durationMs = 200_000, artwork = Artwork(listOf(0), "https://i.example.org/$it.jpg")) }
    private class Content(
        var liked: List<Track> = emptyList(),
        val recent: List<Track> = emptyList(),
        val downloaded: List<Track> = emptyList(),
        val playlists: Map<PlaylistSummary, List<Track>> = emptyMap(),
        val albums: List<Album> = emptyList(),
        val artists: List<Artist> = emptyList(),
        val online: Boolean = true,
    ) : LibraryContent {
        val searches = mutableListOf<String>()
        override suspend fun recentlyPlayed() = recent
        override suspend fun likedSongs() = liked
        override suspend fun downloadedSongs() = downloaded
        override suspend fun playlists() = playlists.keys.toList()
        override suspend fun playlistSongs(id: Long) = playlists.entries.firstOrNull { it.key.id == id }?.value.orEmpty()
        override suspend fun savedAlbums() = albums
        override suspend fun savedArtists() = artists
        override suspend fun albumSongs(id: String) = catalogue { albums.first { it.id == id }.tracks }
        override suspend fun artistSongs(id: String) = catalogue { listOf(Track("top", "Top song", id, "", 1, Artwork(listOf(0)))) }
        override suspend fun searchSongs(query: String) = catalogue { searches += query; listOf(Track("hit", "$query hit", "Artist", "", 1, Artwork(listOf(0)))) }
        private fun <T> catalogue(answer: () -> T): T = if (online) answer() else throw IOException("offline")
    }
    @Test fun `every place in the tree round-trips through its media id`() {
        val ids = listOf(BrowseId.Root, BrowseId.Recent, BrowseId.Liked, BrowseId.Downloads, BrowseId.Library, BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists, BrowseId.Playlist(42), BrowseId.Album("MPREb_a/b|c"), BrowseId.Artist("UC x"), BrowseId.Search("lo-fi / beats?"), BrowseId.Song(BrowseId.Liked, "x7kGuhlXmFI"), BrowseId.Song(BrowseId.Playlist(7), "a/b"), BrowseId.Song(BrowseId.Search("a/b c"), "id%2F"))
        ids.forEach { assertEquals(it, BrowseId.parse(it.mediaId)) }; assertEquals("media ids are distinct", ids.size, ids.map { it.mediaId }.toSet().size)
    }
    @Test fun `media ids that name no place are refused`() { listOf("", "nowhere", "playlist/abc", "song/liked", "song/root/id1", "song/${BrowseId.Song(BrowseId.Liked, "a").mediaId}/b", "album/").forEach { assertNull(it, BrowseId.parse(it)) } }
    @Test fun `the root holds four tabs, the library its playlists, albums and artists`() = runTest {
        val b = LibraryBrowser(Content()); assertEquals(listOf("Recently played", "Liked songs", "Downloads", "Library"), b.children(BrowseId.Root)!!.map { it.title })
        assertEquals(listOf(BrowseId.Playlists, BrowseId.Albums, BrowseId.Artists), b.children(BrowseId.Library)!!.map { it.id }); assertTrue("folders are not playable", b.children(BrowseId.Root)!!.none { it.playable })
    }
    @Test fun `song lists hold playable songs with their artist and cover`() = runTest {
        val b = LibraryBrowser(Content(liked = songs, recent = songs.reversed(), downloaded = songs.take(1))); val liked = b.children(BrowseId.Liked)!!
        assertEquals(songs.map { BrowseId.Song(BrowseId.Liked, it.id) }, liked.map { it.id }); assertEquals("Song 1", liked[0].title); assertEquals("Artist 1", liked[0].subtitle)
        assertEquals("https://i.example.org/1.jpg", liked[0].artworkUrl); assertTrue(liked.all { it.playable })
        assertEquals(listOf("id3", "id2", "id1"), b.children(BrowseId.Recent)!!.map { (it.id as BrowseId.Song).trackId }); assertEquals(listOf("id1"), b.children(BrowseId.Downloads)!!.map { (it.id as BrowseId.Song).trackId })
    }
    @Test fun `playlists, saved albums and artists open on their songs`() = runTest {
        val mix = PlaylistSummary(7, "Road trip", 2, listOf(Artwork(listOf(0), "https://i.example.org/mix.jpg")))
        val album = Album("MPREb_1", "First album", "Artist 1", 2020, Artwork(listOf(0), "https://i.example.org/a.jpg"), songs)
        val artist = Artist("UC1", "Artist 1", Artwork(listOf(0), "https://i.example.org/artist.jpg"))
        val b = LibraryBrowser(Content(playlists = mapOf(mix to songs.take(2)), albums = listOf(album), artists = listOf(artist)))
        val pl = b.children(BrowseId.Playlists)!!; assertEquals(listOf(BrowseId.Playlist(7)), pl.map { it.id }); assertEquals("Road trip", pl[0].title); assertEquals("2 songs", pl[0].subtitle); assertEquals("https://i.example.org/mix.jpg", pl[0].artworkUrl)
        assertEquals(listOf("id1", "id2"), b.children(BrowseId.Playlist(7))!!.map { (it.id as BrowseId.Song).trackId }); assertEquals(listOf(BrowseId.Album("MPREb_1")), b.children(BrowseId.Albums)!!.map { it.id })
        assertEquals("Artist 1", b.children(BrowseId.Albums)!![0].subtitle); assertEquals(3, b.children(BrowseId.Album("MPREb_1"))!!.size)
        assertEquals(listOf(BrowseId.Artist("UC1")), b.children(BrowseId.Artists)!!.map { it.id }); assertEquals(listOf("top"), b.children(BrowseId.Artist("UC1"))!!.map { (it.id as BrowseId.Song).trackId })
    }
    @Test fun `a song has no children and an item is found under its parent`() = runTest {
        val b = LibraryBrowser(Content(liked = songs)); assertNull(b.children(BrowseId.Song(BrowseId.Liked, "id1")))
        assertEquals("Liked songs", b.item(BrowseId.Liked)?.title); assertEquals("Albums", b.item(BrowseId.Albums)?.title); assertEquals("Song 2", b.item(BrowseId.Song(BrowseId.Liked, "id2"))?.title)
        assertNull("a song no longer liked is gone", b.item(BrowseId.Song(BrowseId.Liked, "id9"))); assertEquals(BrowseId.Root, b.item(BrowseId.Root)?.id)
    }
    @Test fun `playing a song queues its list from that song`() = runTest {
        val c = Content(liked = songs); val b = LibraryBrowser(c); assertEquals(songs to 1, b.queueFor(BrowseId.Song(BrowseId.Liked, "id2")))
        c.liked = songs.drop(1); assertEquals("the list is read again when it changed", songs.drop(1) to 0, b.queueFor(BrowseId.Song(BrowseId.Liked, "id2"))); assertNull(b.queueFor(BrowseId.Song(BrowseId.Liked, "id1")))
    }
    @Test fun `search finds songs and asks the catalogue once per query`() = runTest {
        val c = Content(); val b = LibraryBrowser(c); val r = b.search("lo-fi"); assertEquals(listOf(BrowseId.Song(BrowseId.Search("lo-fi"), "hit")), r.map { it.id })
        assertEquals(listOf(Track("hit", "lo-fi hit", "Artist", "", 1, Artwork(listOf(0)))) to 0, b.queueFor(r[0].id as BrowseId.Song))
        b.search("lo-fi"); assertEquals(listOf("lo-fi"), c.searches); assertTrue("nothing to look for", b.search("  ").isEmpty())
    }
    @Test fun `offline, search answers empty while catalogue pages report the failure`() = runTest {
        val b = LibraryBrowser(Content(liked = songs, albums = listOf(Album("MPREb_1", "First album", "Artist 1", 2020, Artwork(listOf(0)), songs)), online = false))
        assertTrue(b.search("lo-fi").isEmpty()); assertEquals("the library still opens", 3, b.children(BrowseId.Liked)!!.size)
        assertTrue(runCatching { b.children(BrowseId.Album("MPREb_1")) }.exceptionOrNull() is IOException)
    }
    @Test fun `asked to play by voice, a query plays its search results and no query plays the liked songs`() = runTest {
        val b = LibraryBrowser(Content(liked = songs)); assertEquals(listOf("hit"), b.voiceQueue("anything").map { it.id }); assertEquals(songs, b.voiceQueue("")); assertTrue(LibraryBrowser(Content(online = false)).voiceQueue("anything").isEmpty())
    }
    @Test fun `pages split a list and pages past its end are empty`() {
        val l = (1..5).toList(); assertEquals(listOf(1, 2), l.page(0, 2)); assertEquals(listOf(5), l.page(2, 2)); assertEquals(emptyList<Int>(), l.page(3, 2))
        assertEquals("a browser that asks for everything", l, l.page(0, Int.MAX_VALUE)); assertEquals(emptyList<Int>(), l.page(1, Int.MAX_VALUE))
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PrefetchingStreamResolverTest {
    private fun stream(id: String) = ResolvedStream("https://example.com/$id", "audio/webm", 160)
    private val asked = mutableListOf<String>()
    private fun TestScope.prefetching(healthTracker: ResolverHealthTracker? = null, resolve: suspend (Track) -> ResolvedStream = { stream(it.id) }) =
        PrefetchingStreamResolver(object : StreamResolver { override val id = "test"; override suspend fun resolve(track: Track): ResolvedStream { asked += track.id; return resolve(track) } }, backgroundScope, virtualTime(), healthTracker = healthTracker)
    @Test fun `a prepared song is handed over without asking the source again`() = runTest { val s = prefetching(); s.prepare(t(1)); s.prepare(t(1)); runCurrent(); assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(listOf("t1"), asked) }
    @Test fun `a song on the phone is never looked up ahead`() = runTest { val s = prefetching(); s.prepare(t(1).copy(id = localTrackId("content://media/external/audio/media/7"))); runCurrent(); assertEquals(emptyList<String>(), asked) }
    @Test fun `a load that arrives while the song is still being prepared waits for it`() = runTest { val slow = CompletableDeferred<ResolvedStream>(); val s = prefetching { slow.await() }; s.prepare(t(1)); runCurrent(); val l = async { s.resolve(t(1)) }; runCurrent(); assertFalse(l.isCompleted); slow.complete(stream("t1")); assertEquals(stream("t1"), l.await()); assertEquals(listOf("t1"), asked) }
    @Test fun `preparing another song cancels the first lookup`() = runTest {
        var cancelled = false
        val s = prefetching { track ->
            if (track.id == "t1" && asked.size == 1) {
                try { awaitCancellation() } finally { cancelled = true }
            }
            stream(track.id)
        }
        s.prepare(t(1)); runCurrent(); s.prepare(t(2)); runCurrent(); assertTrue(cancelled); assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(stream("t2"), s.resolve(t(2))); assertEquals(listOf("t1", "t2", "t1"), asked)
    }
    @Test fun `a failed preparation is looked up again when the song loads`() = runTest { val s = prefetching { track -> if (asked.size == 1) throw IOException("offline for a moment"); stream(track.id) }; s.prepare(t(1)); runCurrent(); assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(listOf("t1", "t1"), asked) }
    @Test fun `a stream prepared long ago is looked up again, since its address may have expired`() = runTest {
        val s = prefetching(); s.prepare(t(1)); runCurrent(); advanceTimeBy(PrefetchingStreamResolver.MAX_AGE.inWholeMilliseconds + 1); s.resolve(t(1)); assertEquals(listOf("t1", "t1"), asked)
        s.prepare(t(1)); runCurrent(); assertEquals(listOf("t1", "t1"), asked); advanceTimeBy(PrefetchingStreamResolver.MAX_AGE.inWholeMilliseconds + 1); s.prepare(t(1)); runCurrent(); assertEquals("an expired preparation is redone", listOf("t1", "t1", "t1"), asked)
    }
    @Test fun `prepareAhead concurrently prefetches up to two non-local tracks and skips local ones`() = runTest {
        val gates = mapOf("t1" to CompletableDeferred<ResolvedStream>(), "t2" to CompletableDeferred<ResolvedStream>()); val s = prefetching { track -> gates[track.id]?.await() ?: stream(track.id) }
        s.prepareAhead(listOf(t(99).copy(id = localTrackId("content://media/external/audio/media/99")), t(1), t(1), t(2), t(3), t(4))); runCurrent(); assertEquals(listOf("t1", "t2"), asked)
        gates.getValue("t1").complete(stream("t1")); gates.getValue("t2").complete(stream("t2")); runCurrent(); assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(stream("t2"), s.resolve(t(2))); assertEquals(listOf("t1", "t2"), asked)
    }
    @Test fun `bounded LRU cache retains 8 recently resolved tracks and evicts the least recently used`() = runTest {
        val s = prefetching(); for (i in 1..8) assertEquals(stream("t$i"), s.resolve(t(i))); assertEquals(8, asked.size)
        assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(8, asked.size); assertEquals(stream("t9"), s.resolve(t(9))); assertEquals(9, asked.size)
        assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(9, asked.size); assertEquals(stream("t2"), s.resolve(t(2))); assertEquals(10, asked.size)
    }
    @Test fun `deduplicates concurrent in-flight resolve calls for the same track id`() = runTest {
        val g = CompletableDeferred<ResolvedStream>(); val s = prefetching { g.await() }
        val (a, b, c) = Triple(async { s.resolve(t(1)) }, async { s.resolve(t(1)) }, async { s.resolve(t(1)) }); runCurrent()
        assertEquals(listOf("t1"), asked); g.complete(stream("t1")); assertEquals(listOf(stream("t1"), stream("t1"), stream("t1")), awaitAll(a, b, c)); assertEquals(listOf("t1"), asked)
    }
    @Test fun `prepareAhead does not cancel an active foreground resolve`() = runTest {
        val g = CompletableDeferred<ResolvedStream>(); val s = prefetching { track -> if (track.id == "t1") g.await() else stream(track.id) }
        val load = async { s.resolve(t(1)) }; runCurrent(); s.prepareAhead(listOf(t(2), t(3))); runCurrent(); assertFalse(load.isCompleted)
        g.complete(stream("t1")); assertEquals(stream("t1"), load.await()); assertEquals(listOf("t1", "t2", "t3"), asked)
    }
    @Test fun `records cache hits, rolling latency, successes and failures in ResolverHealthTracker`() = runTest {
        val tracker = ResolverHealthTracker(latencyWindowSize = 2); var call = 0
        val s = prefetching(tracker) { track -> when (++call) { 1 -> { delay(100); stream(track.id) }; 2 -> { delay(200); throw SocketTimeoutException("slow upstream") }; else -> { delay(300); stream(track.id) } } }
        assertEquals(stream("t1"), s.resolve(t(1))); assertEquals(stream("t1"), s.resolve(t(1)))
        try { s.resolve(t(2)); fail("Expected SocketTimeoutException") } catch (_: SocketTimeoutException) {}
        assertEquals(stream("t2"), s.resolve(t(2)))
        val stats = checkNotNull(tracker.snapshot.value["test"])
        assertEquals(3L, stats.attempts); assertEquals(2L, stats.successes); assertEquals(1L, stats.failures); assertEquals(1L, stats.cacheHits); assertEquals(250L, stats.averageLatencyMs); assertEquals(ResolverFailureKind.TIMEOUT, stats.lastFailureKind); assertEquals(2.0 / 3.0, stats.successRate, 0.0001)
    }
    @Test fun `ResolverHealthTracker classifies failure kinds and resets cleanly`() {
        val t = ResolverHealthTracker(); assertNull(t.snapshot.value["yt"])
        t.recordFailure("yt", 50, SocketTimeoutException()); assertEquals(ResolverFailureKind.TIMEOUT, t.snapshot.value["yt"]?.lastFailureKind)
        t.recordFailure("yt", 50, IOException("no route")); assertEquals(ResolverFailureKind.NETWORK, t.snapshot.value["yt"]?.lastFailureKind)
        t.recordFailure("yt", 50, StreamUnavailableException("t1", emptyList())); assertEquals(ResolverFailureKind.UNAVAILABLE, t.snapshot.value["yt"]?.lastFailureKind)
        t.recordFailure("yt", 50, IllegalStateException("bug")); assertEquals(ResolverFailureKind.UNKNOWN, t.snapshot.value["yt"]?.lastFailureKind)
        t.recordCacheHit("yt"); assertEquals(1L, t.snapshot.value.totalCacheHits); assertEquals(4L, t.snapshot.value.totalFailures); t.reset(); assertTrue(t.snapshot.value.resolvers.isEmpty())
    }
}

class SitaraConnectServerTest {
    private val commands = CopyOnWriteArrayList<ConnectCommand>()
    private val queueAdds = CopyOnWriteArrayList<ConnectQueueAddRequest>()
    private var fakeEpochMs = 1_700_000_000_000L
    private var state = ConnectState(
        trackTitle = "Starlight \"Live\"", artist = "Sitara & Friends", album = "Obsidian Nights", positionMs = 42_000L, durationMs = 215_000L,
        isPlaying = true, shuffled = true, repeatMode = "ALL", liked = true,
        upNext = listOf(ConnectQueueItem(0, "Saffron Dawn", "Anoushka", 180_000L), ConnectQueueItem(1, "Monsoon Rain", "Arijit", 240_000L)), activeLyricLine = "আমার সোনার বাংলা",
    )
    private lateinit var server: SitaraConnectServer
    @Before fun setUp() { commands.clear(); queueAdds.clear(); server = SitaraConnectServer({ state }, { commands.add(it) }, InetAddress.getByName("127.0.0.1"), 0, TEST_PIN, { queueAdds.add(it); true }, { fakeEpochMs }); server.start() }
    @After fun tearDown() { server.stop() }
    private data class HttpResponse(val code: Int, val contentType: String?, val body: String)
    private fun request(method: String, path: String, pin: String? = null, body: String? = null): HttpResponse {
        val conn = (URI.create("http://127.0.0.1:${server.boundPort}$path").toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = method; connectTimeout = 3_000; readTimeout = 3_000; if (pin != null) setRequestProperty(SitaraConnectServer.PIN_HEADER, pin)
            if (body != null) { doOutput = true; setRequestProperty("Content-Type", "application/json; charset=utf-8"); outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) } }
        }
        val code = conn.responseCode; val stream = if (code in 200..399) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty(); val ct = conn.contentType; conn.disconnect(); return HttpResponse(code, ct, text)
    }
    private fun rawExchange(payload: String): String = Socket("127.0.0.1", server.boundPort).use { s ->
        s.soTimeout = 3_000; s.getOutputStream().apply { write(payload.toByteArray(Charsets.ISO_8859_1)); flush() }
        val out = ByteArrayOutputStream(); val buf = ByteArray(1024); val inp = s.getInputStream(); while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n) }; out.toString(Charsets.UTF_8.name())
    }
    @Test fun `health endpoint answers 200 without authentication and leaks no user state`() { val r = request("GET", "/api/health"); assertEquals(200, r.code); assertEquals("""{"app":"sitara","protocol":1}""", r.body); assertFalse(r.body.contains(TEST_PIN)); assertFalse(r.body.contains("Starlight")) }
    @Test fun `root endpoint serves self-contained Sitara Connect HTML remote`() { val r = request("GET", "/"); assertEquals(200, r.code); assertTrue(r.contentType?.startsWith("text/html") == true); listOf("Sitara Connect", "/api/state", "/api/command", "/api/jam", "/api/queue/add", "X-Sitara-Pin").forEach { assertTrue(r.body.contains(it)) } }
    @Test fun `state and command endpoints reject missing or wrong PIN with 401`() { assertEquals(401, request("GET", "/api/state").code); assertEquals(401, request("GET", "/api/state", "000000").code); assertEquals(401, request("GET", "/api/state", "12345").code); assertEquals(401, request("POST", "/api/command", body = """{"command":"toggle_play"}""").code); assertEquals(401, request("POST", "/api/command", "999999", """{"command":"toggle_play"}""").code); assertTrue(commands.isEmpty()) }
    @Test fun `state endpoint returns properly escaped JSON snapshot with valid PIN`() {
        val r = request("GET", "/api/state", TEST_PIN); assertEquals(200, r.code); assertTrue(r.contentType?.startsWith("application/json") == true)
        listOf(""""title":"Starlight \"Live\""""", """"artist":"Sitara & Friends"""", """"album":"Obsidian Nights"""", """"positionMs":42000""", """"durationMs":215000""", """"isPlaying":true""", """"shuffled":true""", """"repeatMode":"ALL"""", """"liked":true""", """"title":"Saffron Dawn"""", """"activeLyricLine":"আমার সোনার বাংলা"""").forEach { assertTrue(r.body.contains(it)) }
    }
    @Test fun `command endpoint dispatches all allowlisted commands with valid PIN`() {
        listOf("""{"command":"toggle_play"}""", """{"command":"next"}""", """{"command":"previous"}""", """{"command":"toggle_shuffle"}""", """{"command":"cycle_repeat"}""", """{"command":"toggle_like"}""", """{"command":"seek","positionMs":98500}""", """{"command":"play_queue_index","index":1}""")
            .forEach { p -> val r = request("POST", "/api/command", TEST_PIN, p); assertEquals("Payload $p failed", 200, r.code); assertEquals("""{"ok":true}""", r.body) }
        assertEquals(listOf(ConnectCommand.TogglePlay, ConnectCommand.Next, ConnectCommand.Previous, ConnectCommand.ToggleShuffle, ConnectCommand.CycleRepeat, ConnectCommand.ToggleLike, ConnectCommand.Seek(98_500L), ConnectCommand.PlayQueueIndex(1)), commands.toList())
    }
    @Test fun `rejects unknown commands, invalid arguments, oversized bodies, wrong methods and malformed HTTP`() {
        listOf("""{"command":"shutdown"}""", """{"command":"seek"}""", """{"command":"seek","positionMs":-5}""", """{"command":"play_queue_index","index":-1}""", """{not valid json""", """[]""").forEach { assertEquals(400, request("POST", "/api/command", TEST_PIN, it).code) }
        assertEquals(413, request("POST", "/api/command", TEST_PIN, """{"command":"toggle_play","pad":"${"x".repeat(5000)}"}""").code)
        assertEquals(405, request("POST", "/api/health").code); assertEquals(405, request("GET", "/api/command", TEST_PIN).code); assertEquals(404, request("GET", "/api/unknown", TEST_PIN).code)
        assertTrue(rawExchange("GARBAGE\r\n\r\n").startsWith("HTTP/1.1 400 ")); assertTrue(rawExchange("GET /api/health HTTP/1.1\r\nInvalidHeaderLine\r\n\r\n").startsWith("HTTP/1.1 400 "))
        assertTrue(rawExchange("POST /api/command HTTP/1.1\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n").startsWith("HTTP/1.1 400 ")); assertTrue(commands.isEmpty())
    }
    @Test fun `generates 6-digit random PIN by default and transitions lifecycle status cleanly on start and stop`() {
        val e = SitaraConnectServer({ ConnectState() }, {}, InetAddress.getByName("127.0.0.1"), 0)
        assertEquals(6, e.pin.length); assertTrue(e.pin.all { it in '0'..'9' }); assertFalse(e.isRunning); assertEquals(-1, e.boundPort); assertNull(e.status.value.url)
        e.start(); assertTrue(e.isRunning); assertTrue(e.boundPort > 0); assertEquals("http://127.0.0.1:${e.boundPort}", e.status.value.url); assertEquals(e.pin, e.status.value.pin)
        e.stop(); assertFalse(e.isRunning); assertEquals(-1, e.boundPort); assertFalse(e.status.value.running); assertNull(e.status.value.url)
    }
    @Test fun `jam endpoint requires PIN and returns jam sync payload with clock and guests`() {
        assertEquals(401, request("GET", "/api/jam").code); assertEquals(405, request("POST", "/api/jam", TEST_PIN).code)
        val r = request("GET", "/api/jam", TEST_PIN); assertEquals(200, r.code)
        listOf(""""jamProtocol":2""", """"serverEpochMs":1700000000000""", """"positionMs":42000""", """"isPlaying":true""", """"trackTitle":"Starlight \"Live\""""", """"artist":"Sitara & Friends"""", """"guestsCount":1""", """"upNext":[""").forEach { assertTrue(r.body.contains(it)) }
    }
    @Test fun `queue add endpoint validates PIN and payload and dispatches query or title artist`() {
        assertEquals(401, request("POST", "/api/queue/add", body = """{"query":"test"}""").code); assertEquals(405, request("GET", "/api/queue/add", TEST_PIN).code)
        assertEquals(400, request("POST", "/api/queue/add", TEST_PIN, """{"guest":"Maya"}""").code); assertEquals(400, request("POST", "/api/queue/add", TEST_PIN, """{bad""").code)
        val q = request("POST", "/api/queue/add", TEST_PIN, """{"query":"Xefer Niye Jabe Ki","guest":"Maya"}"""); assertEquals(200, q.code); assertTrue(q.body.contains(""""ok":true"""))
        assertEquals(200, request("POST", "/api/queue/add", TEST_PIN, """{"title":"Bohemian Rhapsody","artist":"Queen","guest":"Rafi"}""").code)
        assertEquals(listOf(ConnectQueueAddRequest("Xefer Niye Jabe Ki", guest = "Maya"), ConnectQueueAddRequest("Queen Bohemian Rhapsody", "Bohemian Rhapsody", "Queen", "Rafi")), queueAdds.toList())
    }
    private companion object { const val TEST_PIN = "482915" }
}
