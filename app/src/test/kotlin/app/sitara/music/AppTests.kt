package app.sitara.music

import androidx.compose.ui.input.key.Key
import app.sitara.music.core.data.library.LyricsCacheRepository
import app.sitara.music.core.data.library.PlayHistoryRepository
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.PlayCount
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.localTrackId
import app.sitara.music.core.player.ConnectCommand
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.feature.home.FeedState
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.home.OnlineHome
import app.sitara.music.feature.library.LocalKind
import app.sitara.music.feature.player.LyricsState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.tv.HeroEyebrow
import app.sitara.music.tv.TvDestination
import app.sitara.music.tv.TvKeyAction
import app.sitara.music.tv.TvShelfItem
import app.sitara.music.tv.buildTvHomeShelves
import app.sitara.music.tv.dispatchTvKeyAction
import app.sitara.music.tv.nextTvDestination
import app.sitara.music.tv.resolveAmbientArtwork
import app.sitara.music.tv.resolveHeroModel
import app.sitara.music.tv.tvKeyActionFor
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.InetAddress
import java.time.ZoneId
import javax.xml.parsers.DocumentBuilderFactory
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

private val appArt0 = Artwork(listOf(0))

class DetailRouteTest {
    @Test fun everyRouteSurvivesSavingWithItsKindAndId() { val routes = listOf(DetailRoute.Artist("UCabcdefghijklmnopqrstuv"), DetailRoute.Album("OLAK5uy_abc-1"), DetailRoute.Playlist("PLmix"), DetailRoute.Album("al-afterglow"), DetailRoute.LikedSongs, DetailRoute.UserPlaylist(7), DetailRoute.Mood("ggMPOg1uX2NXUkgxdW0zUHJp", "R&B | Soul: 90s"), DetailRoute.Stats, DetailRoute.Import, DetailRoute.Scrobbling, DetailRoute.OnThisPhone, DetailRoute.LocalGroup(LocalKind.ALBUMS, "orbit"), DetailRoute.LocalGroup(LocalKind.FOLDERS, "Music/Live | Bootlegs"), DetailRoute.Backup); assertEquals(routes, routes.map { decodeDetailRoute(it.encode()) }) }
    @Test fun anIdMayContainTheSeparator() = assertEquals(DetailRoute.Playlist("a:b:c"), decodeDetailRoute(DetailRoute.Playlist("a:b:c").encode()))
    @Test fun unknownKindsAndEmptyIdsAreDropped() = listOf("video:x7kGuhlXmFI", "artist:", "artist", "", "mine:not-a-number", "mood:ggMPOg1uX2NXUkgxdW0zUHJp", "mood:|Blues", "localgroup:SONGS|x", "localgroup:ALBUMS|").forEach { assertNull(decodeDetailRoute(it)) }
}

class DownloadExporterTest {
    private fun fixture(name: String) = checkNotNull(javaClass.getResourceAsStream("/export/$name")).readBytes()
    private val opusSong = Track("a1", "Saffron Morning", "Sitara Ensemble", "Orbit", 2_000, appArt0); private val aacSong = Track("b2", "Second Light", "Sitara Ensemble", "Orbit", 2_000, appArt0); private val partSong = Track("c3", "Half There", "Someone", "", 2_000, appArt0)
    private class Folder(existing: Set<String> = emptySet()) : ExportFolder {
        val files = existing.associateWith { ByteArray(1) }.toMutableMap(); var writes = 0; var broken = false
        override fun names(): Set<String> = if (broken) throw IOException("revoked") else files.keys
        override fun write(name: String, content: (OutputStream) -> Unit) { writes++; files[name] = ByteArrayOutputStream().also(content).toByteArray() }
        override fun remove(name: String) { files.remove(name) }
    }
    private class Lyrics(private val rows: Map<Pair<String, String>, CachedLyrics>, private val chosen: Map<String, String> = emptyMap()) : LyricsCacheRepository {
        override suspend fun get(trackId: String, provider: String) = rows[trackId to provider]; override suspend fun put(trackId: String, provider: String, lyrics: CachedLyrics) = Unit; override suspend fun forgetMisses(trackId: String) = Unit
        override suspend fun choice(trackId: String) = chosen[trackId]; override suspend fun choose(trackId: String, provider: String) = Unit
        override suspend fun translation(trackId: String, provider: String, language: String): LyricsTranslation? = null; override suspend fun putTranslation(trackId: String, provider: String, translation: LyricsTranslation) = Unit
    }
    private fun exporter(songs: List<Track> = listOf(opusSong, aacSong), files: Map<String, ByteArray> = mapOf("a1" to fixture("tone.webm"), "b2" to fixture("tone_frag.m4a")), lyrics: LyricsCacheRepository = Lyrics(emptyMap())) =
        DownloadExporter({ songs }, { files[it] }, lyrics, listOf("lrclib", "youtube-music"), { null })
    private fun text(bytes: ByteArray) = String(bytes, Charsets.ISO_8859_1)

    @Test fun `opus and aac downloads become tagged files with an lrc beside synced lyrics`() = runBlocking { val lyrics = Lyrics(mapOf(("a1" to "lrclib") to CachedLyrics("[00:01.00]First line", "First line", 0, null))); val folder = Folder(); assertEquals(DownloadExport.Done(exported = 2, withLyrics = 1, untagged = 0, skipped = 0), exporter(lyrics = lyrics).export(folder) { _, _ -> }); assertEquals(setOf("Sitara Ensemble - Saffron Morning.opus", "Sitara Ensemble - Saffron Morning.lrc", "Sitara Ensemble - Second Light.m4a"), folder.files.keys); val opus = folder.files.getValue("Sitara Ensemble - Saffron Morning.opus"); assertTrue(text(opus).startsWith("OggS")); assertTrue(text(opus).contains("TITLE=Saffron Morning")); assertTrue(text(opus).contains("LYRICS=First line")); assertTrue(String(folder.files.getValue("Sitara Ensemble - Saffron Morning.lrc")).contains("[ti:Saffron Morning]\n")); assertTrue(String(folder.files.getValue("Sitara Ensemble - Second Light.m4a"), Charsets.UTF_8).contains("Second Light")) }
    @Test fun `a song not wholly downloaded is skipped, never written short`() = runBlocking { val folder = Folder(); assertEquals(DownloadExport.Done(exported = 1, withLyrics = 0, untagged = 0, skipped = 1, failures = listOf(ExportFailure(partSong.title, ExportSkipReason.INCOMPLETE))), exporter(songs = listOf(opusSong, partSong)).export(folder) { _, _ -> }); assertFalse(folder.files.keys.any { it.contains("Half There") }) }
    @Test fun `exporting again replaces the files instead of adding copies`() = runBlocking { val folder = Folder(existing = setOf("Sitara Ensemble - Saffron Morning.opus")); exporter().export(folder) { _, _ -> }; exporter().export(folder) { _, _ -> }; assertEquals(2, folder.files.size); assertTrue(text(folder.files.getValue("Sitara Ensemble - Saffron Morning.opus")).startsWith("OggS")) }
    @Test fun `two songs of one name in one export both keep a file`() = runBlocking { val folder = Folder(); exporter(songs = listOf(opusSong, opusSong.copy(id = "a2")), files = mapOf("a1" to fixture("tone.webm"), "a2" to fixture("tone.webm"))).export(folder) { _, _ -> }; assertEquals(setOf("Sitara Ensemble - Saffron Morning.opus", "Sitara Ensemble - Saffron Morning (2).opus"), folder.files.keys) }
    @Test fun `plain lyrics go into the tag only, and the chosen source wins`() = runBlocking { val lyrics = Lyrics(mapOf(("a1" to "lrclib") to CachedLyrics(null, "From LRCLIB", 0, null), ("a1" to "youtube-music") to CachedLyrics(null, "From YouTube Music", 0, null)), chosen = mapOf("a1" to "youtube-music")); val folder = Folder(); val done = exporter(songs = listOf(opusSong), lyrics = lyrics).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(0, done.withLyrics); assertEquals(setOf("Sitara Ensemble - Saffron Morning.opus"), folder.files.keys); assertTrue(text(folder.files.values.single()).contains("LYRICS=From YouTube Music")) }
    @Test fun `a file of an unknown kind is skipped and webm that is not opus is copied untagged`() = runBlocking { val webm = fixture("tone.webm"); val vorbis = webm.copyOf().also { "A_VORB".toByteArray().copyInto(it, text(webm).indexOf("A_OPUS")) }; val folder = Folder(); assertEquals(DownloadExport.Done(exported = 1, withLyrics = 0, untagged = 1, skipped = 1, failures = listOf(ExportFailure(aacSong.title, ExportSkipReason.UNSUPPORTED))), exporter(files = mapOf("a1" to vorbis, "b2" to "ID3 not ours".toByteArray())).export(folder) { _, _ -> }); assertEquals(setOf("Sitara Ensemble - Saffron Morning.webm"), folder.files.keys) }
    @Test fun `a malformed file is skipped and the export goes on`() = runBlocking { val folder = Folder(); val done = exporter(files = mapOf("a1" to fixture("tone.webm"), "b2" to fixture("tone_frag.m4a").copyOf(4_000))).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(1, done.skipped); assertEquals(1, done.exported); assertFalse(folder.files.containsKey("Sitara Ensemble - Second Light.m4a")) }
    @Test fun `two songs whose names differ only in case or kind keep their own files and lyrics`() = runBlocking { val lower = opusSong.copy(id = "a2", title = "saffron morning", artist = "sitara ensemble"); val asAac = opusSong.copy(id = "a3"); val lyrics = Lyrics(mapOf(("a1" to "lrclib") to CachedLyrics("[00:01.00]One", null, 0, null), ("a3" to "lrclib") to CachedLyrics("[00:01.00]Three", null, 0, null))); val folder = Folder(); exporter(songs = listOf(opusSong, lower, asAac), files = mapOf("a1" to fixture("tone.webm"), "a2" to fixture("tone.webm"), "a3" to fixture("tone_frag.m4a")), lyrics = lyrics).export(folder) { _, _ -> }; assertEquals(setOf("Sitara Ensemble - Saffron Morning.opus", "Sitara Ensemble - Saffron Morning.lrc", "sitara ensemble - saffron morning (2).opus", "Sitara Ensemble - Saffron Morning (3).m4a", "Sitara Ensemble - Saffron Morning (3).lrc"), folder.files.keys) }
    @Test fun `an evicted download is skipped and the following song still exports`() = runBlocking { val folder = Folder(); val done = DownloadExporter({ listOf(opusSong, aacSong) }, { id -> if (id == opusSong.id) throw IOException("cache span gone") else fixture("tone_frag.m4a") }, Lyrics(emptyMap()), emptyList(), { null }).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(1, done.exported); assertEquals(1, done.skipped); assertEquals(setOf("Sitara Ensemble - Second Light.m4a"), folder.files.keys) }
    @Test fun `a selected plain source is never paired with another sources synced lyrics`() = runBlocking { val lyrics = Lyrics(mapOf(("a1" to "lrclib") to CachedLyrics("[00:01.00]Different version", "Different version", 0, null), ("a1" to "youtube-music") to CachedLyrics(null, "Chosen words", 0, null)), chosen = mapOf("a1" to "youtube-music")); val folder = Folder(); val done = exporter(songs = listOf(opusSong), lyrics = lyrics).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(0, done.withLyrics); assertEquals(1, folder.files.size); assertTrue(text(folder.files.values.single()).contains("LYRICS=Chosen words")) }
    @Test fun `reexport with a plain source removes the older sources synced sidecar`() = runBlocking { val rows = mapOf(("a1" to "lrclib") to CachedLyrics("[00:01.00]Old version", "Old version", 0, null), ("a1" to "youtube-music") to CachedLyrics(null, "Chosen words", 0, null)); val folder = Folder(); exporter(songs = listOf(opusSong), lyrics = Lyrics(rows)).export(folder) { _, _ -> }; assertTrue(folder.files.containsKey("Sitara Ensemble - Saffron Morning.lrc")); val done = exporter(songs = listOf(opusSong), lyrics = Lyrics(rows, mapOf("a1" to "youtube-music"))).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(0, done.withLyrics); assertEquals(setOf("Sitara Ensemble - Saffron Morning.opus"), folder.files.keys); assertTrue(text(folder.files.values.single()).contains("LYRICS=Chosen words")) }
    @Test fun `reexport without cached lyrics removes only its own stale sidecar`() = runBlocking { val folder = Folder(existing = setOf("unrelated.lrc")); exporter(songs = listOf(opusSong), lyrics = Lyrics(mapOf(("a1" to "lrclib") to CachedLyrics("[00:01.00]Old version", "Old version", 0, null)))).export(folder) { _, _ -> }; exporter(songs = listOf(opusSong)).export(folder) { _, _ -> }; assertEquals(setOf("unrelated.lrc", "Sitara Ensemble - Saffron Morning.opus"), folder.files.keys) }
    @Test fun `invalid opus private data never writes webm under an opus extension`() = runBlocking { val broken = fixture("tone.webm").also { "BadHeader".toByteArray().copyInto(it, text(it).indexOf("OpusHead")) }; val folder = Folder(); val done = exporter(songs = listOf(opusSong), files = mapOf(opusSong.id to broken)).export(folder) { _, _ -> } as DownloadExport.Done; assertEquals(1, done.skipped); assertTrue(folder.files.isEmpty()) }
    @Test fun `progress counts every song`() = runBlocking { val seen = mutableListOf<Pair<Int, Int>>(); exporter().export(Folder()) { done, total -> seen += done to total }; assertEquals(listOf(0 to 2, 1 to 2, 2 to 2), seen) }
    @Test fun `nothing downloaded and a folder that cannot be used are worded`() = runBlocking { assertEquals(DownloadExport.Failed(ExportProblem.NOTHING_DOWNLOADED), exporter(songs = emptyList()).export(Folder()) { _, _ -> }); val exports = DownloadExports(CoroutineScope(SupervisorJob() + Dispatchers.Default), exporter()) { Folder().apply { broken = true } }; exports.export("content://tree"); assertEquals(DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE), withTimeout(5_000) { exports.state.first { it is DownloadExport.Failed } }) }
    @Test fun `one export at a time`() = runBlocking { val gate = CompletableDeferred<Unit>(); var runs = 0; val slow = DownloadExporter({ runs++; gate.await(); listOf(opusSong) }, { fixture("tone.webm") }, Lyrics(emptyMap()), emptyList(), { null }); val exports = DownloadExports(CoroutineScope(SupervisorJob() + Dispatchers.Default), slow) { Folder() }; exports.export("content://tree"); exports.export("content://tree"); gate.complete(Unit); withTimeout(5_000) { exports.state.first { it is DownloadExport.Done } }; assertEquals(1, runs) }
}

class FormatRecordingResolverTest {
    private fun track(n: Int) = Track("id$n", "Song $n", "Artist", "", 200_000, appArt0)
    private val resolver = FormatRecordingResolver(object : StreamResolver { override val id = "fixed"; override suspend fun resolve(track: Track) = ResolvedStream("https://a.example/${track.id}", "audio/webm", 160, codec = "Opus") })
    @Test fun eachSongKeepsTheFormatItStreamedIn() = runBlocking { resolver.resolve(track(1)); assertEquals(StreamFormat("Opus", 160), resolver.formats.value["id1"]) }
    @Test fun onlyTheLatestFiftySongsAreKept() = runBlocking { for (n in 1..51) resolver.resolve(track(n)); assertNull("the oldest song is dropped", resolver.formats.value["id1"]); assertEquals("fifty songs are kept", 50, resolver.formats.value.size); resolver.resolve(track(2)); resolver.resolve(track(52)); assertEquals("a song looked up again counts as new", StreamFormat("Opus", 160), resolver.formats.value["id2"]) }
}

/** Turning Download liked songs on and off: what is queued, what is left alone, and what is asked for only once. */
class LikedDownloadsTest {
    private val first = song("first"); private val second = song("second"); private val third = song("third")
    private fun song(id: String) = Track(id, "Song $id", "Artist", "Album", 200_000, appArt0)
    private class FakeQueue(initial: Map<String, DownloadState> = emptyMap()) : LikedDownloadQueue {
        val states = initial.toMutableMap(); val batches = mutableListOf<List<Track>>()
        override fun states(): Map<String, DownloadState> = states.toMap()
        override fun enqueue(tracks: List<Track>) { batches += tracks; tracks.forEach { states[it.id] = DownloadState.DOWNLOADING } }
        val queuedIds: List<String> get() = batches.flatten().map { it.id }
    }

    @Test fun `a like downloads when the setting is on`() { val q = FakeQueue(); LikedDownloads(q).apply { sync(emptyList()); like(first) }; assertEquals(listOf(first.id), q.queuedIds) }
    @Test fun `a like with the setting off downloads nothing`() { val q = FakeQueue(); LikedDownloads(q).apply { disable(); like(first) }; assertTrue(q.batches.isEmpty()) }
    @Test fun `turning it off stops later likes but keeps what is already downloaded`() { val q = FakeQueue(); LikedDownloads(q).apply { sync(emptyList()); like(first); disable(); like(second) }; assertEquals(listOf(first.id), q.queuedIds); assertEquals(DownloadState.DOWNLOADING, q.states[first.id]) }
    @Test fun `an unlike does not remove the download`() { val q = FakeQueue(); LikedDownloads(q).apply { sync(emptyList()); like(first); unlike(first.id) }; assertEquals(DownloadState.DOWNLOADING, q.states[first.id]); assertEquals(listOf(first.id), q.queuedIds) }
    @Test fun `songs on the phone are not downloaded`() { val q = FakeQueue(); LikedDownloads(q).sync(listOf(song(localTrackId("content://music/1")))); assertTrue(q.batches.isEmpty()) }
    @Test fun `a song already downloaded is not asked for again`() { val q = FakeQueue(mapOf(first.id to DownloadState.DOWNLOADED)); LikedDownloads(q).sync(listOf(first, second)); assertEquals(listOf(second.id), q.queuedIds) }
    @Test fun `turning it on backfills every liked song that is missing`() { val q = FakeQueue(mapOf(second.id to DownloadState.DOWNLOADED)); LikedDownloads(q).sync(listOf(first, second, third)); assertEquals(listOf(first.id, third.id), q.queuedIds); assertEquals(1, q.batches.size) }
    @Test fun `a repeated library update does not queue the backfill twice`() { val q = FakeQueue(); LikedDownloads(q).apply { sync(listOf(first, second)); sync(listOf(first, second)); like(first) }; assertEquals(listOf(first.id, second.id), q.queuedIds); assertEquals(1, q.batches.size) }
    @Test fun `a duplicate in the liked list is queued once`() { val q = FakeQueue(); LikedDownloads(q).sync(listOf(first, first, second)); assertEquals(listOf(first.id, second.id), q.queuedIds) }
    @Test fun `a failed download is tried again on the next sync`() { val q = FakeQueue(mapOf(first.id to DownloadState.FAILED)); LikedDownloads(q).sync(listOf(first)); assertEquals(listOf(first.id), q.queuedIds) }
}

class ListeningHistoryTest {
    private val kept = mutableListOf<Listen>()
    private val history = object : PlayHistoryRepository {
        override fun recent(limit: Int): Flow<List<Track>> = emptyFlow(); override val counts: Flow<List<PlayCount>> = emptyFlow()
        override fun stats(sinceMs: Long, zone: ZoneId): Flow<ListeningStats> = emptyFlow(); override suspend fun record(listen: Listen) { kept += listen }; override suspend fun clear() = kept.clear()
    }
    private val play = Listen(Track("a", "Song", "Artist", "Album", 200_000, appArt0), startedAtMs = 1, listenedMs = 40_000)

    @Test fun aPlayIsKeptWhileHistoryIsOn() = runBlocking { history.recordUnlessPaused(play, MutableStateFlow(SitaraSettings())); assertEquals(listOf(play), kept) }
    @Test fun nothingIsKeptWhileHistoryIsPaused() = runBlocking { history.recordUnlessPaused(play, MutableStateFlow(SitaraSettings(pauseListeningHistory = true))); assertEquals(emptyList<Listen>(), kept) }
}

class SharedRequestTest {
    private val view = "android.intent.action.VIEW"; private val send = "android.intent.action.SEND"; private val acceptance = SharedRequest("https://music.youtube.com/watch?v=x7kGuhlXmFI", playVideoId = "x7kGuhlXmFI")
    private fun song(id: String) = Track(id, "Niye Jabe Ki", "Xefer", "", 201_000, appArt0)

    @Test fun openedLinksInEveryShapePlayTheAcceptanceTrack() = listOf("https://music.youtube.com/watch?v=x7kGuhlXmFI&si=AbC123xyz", "https://www.youtube.com/watch?v=x7kGuhlXmFI", "https://youtu.be/x7kGuhlXmFI?si=AbC123xyz").forEach { assertEquals(acceptance, sharedRequest(view, it, null)) }
    @Test fun sharedTextContainingALinkPlaysIt() = assertEquals(acceptance, sharedRequest(send, null, "Niye Jabe Ki by Xefer https://youtu.be/x7kGuhlXmFI"))
    @Test fun sharedPlainTextBecomesASearch() = assertEquals(SharedRequest("Niye Jabe Ki Xefer"), sharedRequest(send, null, "  Niye Jabe Ki Xefer \n"))
    @Test fun overlongSharedTextIsCutToASearchLength() = assertEquals(200, sharedRequest(send, null, "a".repeat(5_000))!!.query.length)
    @Test fun anythingElseIsIgnored() { assertNull(sharedRequest(view, "https://example.com/watch?v=x7kGuhlXmFI", null)); assertNull(sharedRequest(view, null, null)); assertNull(sharedRequest(send, null, "   ")); assertNull(sharedRequest(send, null, null)); assertNull(sharedRequest("android.intent.action.MAIN", "https://youtu.be/x7kGuhlXmFI", null)) }
    @Test fun autoplayWaitsForTheResolvedLinkedSong() { val loaded = SearchState.Loaded(acceptance.query, SearchResults(acceptance.query, listOf(song("x7kGuhlXmFI")), emptyList(), emptyList())); assertEquals(song("x7kGuhlXmFI"), autoplayTrack(loaded, acceptance)); assertNull(autoplayTrack(SearchState.Loading(acceptance.query), acceptance)); assertNull(autoplayTrack(SearchState.Failed(acceptance.query), acceptance)) }
    @Test fun autoplayIgnoresResultsForAnotherQueryOrSong() { val other = SearchState.Loaded("jazz", SearchResults("jazz", listOf(song("x7kGuhlXmFI")), emptyList(), emptyList())); val wrongSong = SearchState.Loaded(acceptance.query, SearchResults(acceptance.query, listOf(song("dQw4w9WgXcQ")), emptyList(), emptyList())); assertNull(autoplayTrack(other, acceptance)); assertNull(autoplayTrack(wrongSong, acceptance)); assertNull(autoplayTrack(other, SharedRequest("jazz"))) }
    @Test fun openedOrSharedPlaylistLinksGoToImportAsACleanLink() { val clean = "https://music.youtube.com/playlist?list=PL123abc"; assertEquals(clean, sharedPlaylistLink(view, "https://www.youtube.com/playlist?list=PL123abc&si=AbC", null)); assertEquals(clean, sharedPlaylistLink(send, null, "My road trip mix https://music.youtube.com/playlist?list=PL123abc&si=AbC")) }
    @Test fun sharedSpotifyPlaylistsAndAlbumsGoToImportAsACleanLink() { assertEquals("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M", sharedPlaylistLink(send, null, "Listen to this on Spotify https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc")); assertEquals("https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy", sharedPlaylistLink(send, null, "https://open.spotify.com/album/4aawyAB9vmqN3uQ7FjRGTy")); assertNull(sharedPlaylistLink(send, null, "https://open.spotify.com/track/6OmhkSOpvYBokMKQxpIGx2")) }
    @Test fun aSongPlayedFromAPlaylistStillPlaysTheSong() { assertNull(sharedPlaylistLink(view, "https://www.youtube.com/watch?v=x7kGuhlXmFI&list=PL123abc", null)); assertNull(sharedPlaylistLink(send, null, "Niye Jabe Ki Xefer")); assertNull(sharedPlaylistLink("android.intent.action.EDIT", "https://music.youtube.com/playlist?list=PL123abc", null)) }
}

class SitaraConnectAndSearchTest {
    private fun localSong(n: Int, title: String, artist: String, album: String) = LocalSong(Track(localTrackId("content://media/external/audio/media/$n"), title, artist, album, 180_000, appArt0), null, "Music/$album/$title.mp3", n, n.toLong())

    @Test fun `matchLocalSongs ranks title hits ahead of album hits and supports cross-field fuzzy queries`() { val songs = listOf(localSong(1, "Second Light", "Tara Lane", "Orbit"), localSong(2, "Orbit Theme", "Mira", "Singles"), localSong(3, "Starlit Avenue", "Lumen Drift", "Afterglow Atlas"), localSong(4, "Café Midnight", "Ondine Vale", "Saltwater")); assertEquals(listOf("Orbit Theme", "Second Light"), matchLocalSongs(songs, "orbit").map { it.title }); assertEquals(listOf("Starlit Avenue"), matchLocalSongs(songs, "lumen starlit").map { it.title }); assertEquals(listOf("Café Midnight"), matchLocalSongs(songs, "cafe").map { it.title }); assertEquals(emptyList<Track>(), matchLocalSongs(songs, "   ")); assertEquals(emptyList<Track>(), matchLocalSongs(songs, "zzzzzz")) }
    @Test fun `toConnectState exports live playback, queue, and offset-adjusted active lyric line`() { val ui = PlayerUiState(track = Track("tr-1", "Starlit Avenue", "Lumen Drift", "Afterglow Atlas", 210_000, Artwork(listOf(0), "https://img/cover.jpg")), isPlaying = true, positionMs = 12_000, durationMs = 210_000, upNext = listOf(Track("tr-2", "Glass Horizon", "Lumen Drift", "Afterglow Atlas", 190_000, appArt0)), shuffled = true, repeatMode = RepeatMode.ALL, liked = true, lyrics = LyricsState.Found(Lyrics(lines = listOf(LyricsLine(0, 10_000, "First line"), LyricsLine(10_000, 20_000, "Second line")), synced = true, source = "LRCLIB")), lyricsOffsetMs = 0L); val state = ui.toConnectState(); assertEquals("Starlit Avenue", state.trackTitle); assertEquals("Lumen Drift", state.artist); assertEquals("Afterglow Atlas", state.album); assertEquals(12_000L, state.positionMs); assertEquals(210_000L, state.durationMs); assertTrue(state.isPlaying); assertTrue(state.shuffled); assertEquals("ALL", state.repeatMode); assertTrue(state.liked); assertEquals("Second line", state.activeLyricLine); assertEquals("https://img/cover.jpg", state.artworkUrl); assertEquals(1, state.upNext.size); assertEquals("Glass Horizon", state.upNext.first().title); assertEquals("First line", ui.copy(lyricsOffsetMs = 3_000L).toConnectState().activeLyricLine) }
    @Test fun `server status maps cleanly to Settings ConnectStatus`() { assertEquals(ConnectStatus.Off, ConnectServerStatus().toUiStatus()); assertEquals(ConnectStatus.Running("http://192.168.1.15:8742", "123456"), ConnectServerStatus(running = true, host = "192.168.1.15", port = 8742, pin = "123456").toUiStatus()) }
    @Test fun `dispatchConnectCommand routes every remote command to PlayerActions`() {
        val calls = mutableListOf<String>()
        val actions = object : PlayerActions by PlayerActions.None { override fun togglePlay() { calls += "togglePlay" }; override fun next() { calls += "next" }; override fun previous() { calls += "previous" }; override fun toggleShuffle() { calls += "toggleShuffle" }; override fun cycleRepeat() { calls += "cycleRepeat" }; override fun toggleLike() { calls += "toggleLike" }; override fun seekTo(positionMs: Long) { calls += "seek:$positionMs" }; override fun playQueueIndex(upNextIndex: Int) { calls += "queue:$upNextIndex" } }
        listOf(ConnectCommand.TogglePlay, ConnectCommand.Next, ConnectCommand.Previous, ConnectCommand.ToggleShuffle, ConnectCommand.CycleRepeat, ConnectCommand.ToggleLike, ConnectCommand.Seek(45_000L), ConnectCommand.PlayQueueIndex(2)).forEach { dispatchConnectCommand(it, actions) }
        assertEquals(listOf("togglePlay", "next", "previous", "toggleShuffle", "cycleRepeat", "toggleLike", "seek:45000", "queue:2"), calls)
    }
    @Test fun `bridge starts on loopback when enabled and stops immediately when disabled`() = runBlocking { val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); try { val bridge = SitaraConnectBridge(scope, Dispatchers.IO) { provider, handler -> SitaraConnectServer(provider, handler, bindAddress = InetAddress.getLoopbackAddress(), port = 0) }; assertEquals(ConnectStatus.Off, bridge.status.value); bridge.setEnabled(true); val running = withTimeout(5_000) { bridge.status.first { it is ConnectStatus.Running } as ConnectStatus.Running }; assertTrue("url starts with http://", running.url.startsWith("http://")); assertEquals(SitaraConnectServer.PIN_LENGTH, running.pin.length); bridge.setEnabled(false); assertEquals(ConnectStatus.Off, bridge.status.value) } finally { scope.cancel() } }
    @Test fun `bridge reports Failed cleanly when server cannot bind`() = runBlocking { val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO); try { val bridge = SitaraConnectBridge(scope, Dispatchers.IO) { _, _ -> throw IOException("port busy") }; bridge.setEnabled(true); assertEquals(ConnectStatus.Failed, withTimeout(5_000) { bridge.status.first { it is ConnectStatus.Failed } }) } finally { scope.cancel() } }
}

/** Every module's English strings have a Bangla counterpart with the same format arguments and plural keys, and no screen draws an English literal with Text("…") outside the resources. */
class TranslationsTest {
    private val root = File("..").canonicalFile; private val modules = listOf("app", "core/designsystem", "core/player", "feature/home", "feature/library", "feature/player", "feature/search", "feature/settings")
    private class Entry(val branches: Map<String, List<String>>)
    private fun args(text: String) = Regex("%(\\d+\\$)?[sdf]").findAll(text).map { it.value }.toList().sorted()
    private fun read(file: File): Map<String, Entry> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file); val entries = mutableMapOf<String, Entry>()
        val strings = doc.getElementsByTagName("string"); for (i in 0 until strings.length) { val e = strings.item(i) as Element; entries[e.getAttribute("name")] = Entry(mapOf("string" to args(e.textContent))) }
        val plurals = doc.getElementsByTagName("plurals"); for (i in 0 until plurals.length) { val e = plurals.item(i) as Element; val items = e.getElementsByTagName("item"); entries[e.getAttribute("name")] = Entry((0 until items.length).associate { val item = items.item(it) as Element; item.getAttribute("quantity") to args(item.textContent) }) }
        return entries
    }

    @Test fun `every English string has a Bangla one with the same arguments`() {
        var total = 0
        for (module in modules) {
            val english = read(root.resolve("$module/src/main/res/values/strings.xml")); val bangla = read(root.resolve("$module/src/main/res/values-bn/strings.xml")); assertEquals("$module: keys", english.keys.sorted(), bangla.keys.sorted())
            for ((key, entry) in english) {
                val translated = bangla.getValue(key); assertTrue("$module $key: missing branches", translated.branches.keys.containsAll(entry.branches.keys))
                for ((quantity, arguments) in translated.branches) assertEquals("$module $key $quantity: format arguments", entry.branches[quantity] ?: entry.branches["other"], arguments)
                if ("string" !in entry.branches) assertTrue("$module $key: plural needs other", "other" in translated.branches)
            }
            total += english.size
        }
        assertTrue("strings were found ($total)", total > 500)
    }
    @Test fun `screens draw no English literal outside the resources`() {
        val allowed = setOf("Text(\"Sitara\"", "Text(\"music.youtube.com/playlist?list=…\")"); val literal = Regex("""Text\("[A-Za-z][^"]*"""")
        val found = modules.filter { it != "core/player" }.flatMap { module -> root.resolve("$module/src/main/kotlin").walkTopDown().filter { it.extension == "kt" }.flatMap { file -> file.readLines().mapIndexedNotNull { index, line -> literal.find(line)?.value?.takeIf { value -> allowed.none { line.contains(it) } }?.let { "${file.name}:${index + 1} $it" } } }.toList() }
        assertTrue("Hard-coded text:\n" + found.joinToString("\n"), found.isEmpty())
    }
}

class TvNavigationTest {
    private val artA = Artwork(listOf(0xFF6C5CE7.toInt(), 0xFF00CEC9.toInt()), "sample:cover/a"); private val artB = Artwork(listOf(0xFFFF6B9A.toInt(), 0xFFFFC371.toInt()), "sample:cover/b"); private val artC = Artwork(listOf(0xFFF5B841.toInt(), 0xFF1E1B4B.toInt()), "sample:cover/c")
    private val trackA = Track("tr-1", "Starlit Avenue", "Lumen Drift", "Afterglow Atlas", 210_000L, artA); private val trackB = Track("tr-2", "Paper Boats", "Ondine Vale", "Saltwater Letters", 190_000L, artB); private val albumC = Album("al-1", "Gold Hour", "Mira Sol", 2026, artC, listOf(trackB)); private val playlistA = Playlist("pl-1", "Night Drive", "Late night synths", artA, listOf(trackA, trackB))
    private class RecordingPlayerActions : PlayerActions { var togglePlayCount = 0; var nextCount = 0; var previousCount = 0; override fun togglePlay() { togglePlayCount++ }; override fun next() { nextCount++ }; override fun previous() { previousCount++ } }

    @Test fun `media and back keys map to expected TV actions`() { assertEquals(TvKeyAction.TOGGLE_PLAY_PAUSE, tvKeyActionFor(Key.MediaPlayPause)); assertEquals(TvKeyAction.PLAY, tvKeyActionFor(Key.MediaPlay)); assertEquals(TvKeyAction.PAUSE, tvKeyActionFor(Key.MediaPause)); assertEquals(TvKeyAction.NEXT, tvKeyActionFor(Key.MediaNext)); assertEquals(TvKeyAction.PREVIOUS, tvKeyActionFor(Key.MediaPrevious)); assertEquals(TvKeyAction.BACK, tvKeyActionFor(Key.Back)); assertEquals(TvKeyAction.BACK, tvKeyActionFor(Key.Escape)); assertNull(tvKeyActionFor(Key.DirectionRight)); assertNull(tvKeyActionFor(Key.Enter)) }
    @Test fun `dispatchTvKeyAction triggers PlayerActions and respects play pause state`() { val actions = RecordingPlayerActions(); assertTrue(dispatchTvKeyAction(TvKeyAction.TOGGLE_PLAY_PAUSE, isPlaying = false, actions = actions) { false }); assertEquals(1, actions.togglePlayCount); assertTrue(dispatchTvKeyAction(TvKeyAction.PLAY, isPlaying = false, actions = actions) { false }); assertTrue(dispatchTvKeyAction(TvKeyAction.PLAY, isPlaying = true, actions = actions) { false }); assertEquals(2, actions.togglePlayCount); assertTrue(dispatchTvKeyAction(TvKeyAction.PAUSE, isPlaying = true, actions = actions) { false }); assertTrue(dispatchTvKeyAction(TvKeyAction.PAUSE, isPlaying = false, actions = actions) { false }); assertEquals(3, actions.togglePlayCount); assertTrue(dispatchTvKeyAction(TvKeyAction.NEXT, isPlaying = true, actions = actions) { false }); assertTrue(dispatchTvKeyAction(TvKeyAction.PREVIOUS, isPlaying = true, actions = actions) { false }); assertEquals(1, actions.nextCount); assertEquals(1, actions.previousCount); var backHandled = false; assertTrue(dispatchTvKeyAction(TvKeyAction.BACK, isPlaying = true, actions = actions) { backHandled = true; true }); assertTrue(backHandled); assertFalse(dispatchTvKeyAction(TvKeyAction.BACK, isPlaying = true, actions = actions) { false }) }
    @Test fun `destination enum cycling wraps cleanly forward and backward`() { assertEquals(TvDestination.SEARCH, nextTvDestination(TvDestination.HOME, 1)); assertEquals(TvDestination.LIBRARY, nextTvDestination(TvDestination.SEARCH, 1)); assertEquals(TvDestination.NOW_PLAYING, nextTvDestination(TvDestination.LIBRARY, 1)); assertEquals(TvDestination.CONNECT, nextTvDestination(TvDestination.NOW_PLAYING, 1)); assertEquals(TvDestination.HOME, nextTvDestination(TvDestination.CONNECT, 1)); assertEquals(TvDestination.CONNECT, nextTvDestination(TvDestination.HOME, -1)); assertEquals(TvDestination.NOW_PLAYING, nextTvDestination(TvDestination.CONNECT, -1)) }
    @Test fun `focus-driven artwork and hero resolution prioritize focused item then playing track then feed spotlight`() {
        val home = HomeFeed(online = OnlineHome(feed = FeedState.Ready(shelves = listOf(HomeShelf("Quick picks", null, ShelfLayout.SONG_ROWS, listOf(HomeItem.Song(trackA))), HomeShelf("New releases", null, ShelfLayout.CAROUSEL, listOf(HomeItem.AlbumCard(albumC))), HomeShelf("Mixed for you", null, ShelfLayout.CAROUSEL, listOf(HomeItem.PlaylistCard(playlistA)))), continuation = null)), recent = listOf(trackB))
        val shelves = buildTvHomeShelves(home); assertEquals(listOf("New releases", "Mixed for you", "Quick picks"), shelves.take(3).mapNotNull { it.titleText }); assertEquals(artA, resolveAmbientArtwork(focusedArtwork = null, playingTrack = null, home = home))
        val spotlightHero = resolveHeroModel(focusedItem = null, player = PlayerUiState(), home = home, shelves = shelves)!!; assertEquals(HeroEyebrow.FEATURED, spotlightHero.eyebrow); assertEquals("Gold Hour", spotlightHero.title)
        val playerState = PlayerUiState(track = trackB, isPlaying = true); assertEquals(artB, resolveAmbientArtwork(focusedArtwork = null, playingTrack = trackB, home = home)); val playingHero = resolveHeroModel(focusedItem = null, player = playerState, home = home, shelves = shelves)!!; assertEquals(HeroEyebrow.NOW_PLAYING, playingHero.eyebrow); assertEquals("Paper Boats", playingHero.title)
        val focusedAlbum = TvShelfItem.AlbumCard(albumC); assertEquals(artC, resolveAmbientArtwork(focusedArtwork = focusedAlbum.artwork, playingTrack = trackB, home = home)); val focusedHero = resolveHeroModel(focusedItem = focusedAlbum, player = playerState, home = home, shelves = shelves)!!; assertEquals(HeroEyebrow.FEATURED, focusedHero.eyebrow); assertEquals("Gold Hour", focusedHero.title); assertEquals(DetailRoute.Album(albumC.id), focusedHero.detailRoute)
    }
}
