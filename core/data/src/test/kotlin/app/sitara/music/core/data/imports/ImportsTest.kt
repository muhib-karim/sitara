package app.sitara.music.core.data.imports

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.library.RoomPlaylists
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.MatchState
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.Track
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

class MatchScoreTest {
    private fun track(title: String, artist: String, durationMs: Long = 0) = Track("id", title, artist, "", durationMs, Artwork(listOf(0)))
    private fun score(title: String, artist: String, durationMs: Long? = null, candidate: Track) = matchScore(SourceSong(title = title, artist = artist, durationMs = durationMs), candidate)

    @Test fun `the same song is a confident match`() = assertEquals(1f, score("Bohemian Rhapsody", "Queen", 354_000, track("Bohemian Rhapsody", "Queen", 355_000)), 0.001f)
    @Test fun `case, accents, punctuation, brackets, featured artists and remaster notes do not count`() { assertEquals(1f, score("Beyoncé - Halo", "", candidate = track("beyonce halo", "")), 0.001f); assertEquals(1f, score("Get Lucky (feat. Pharrell Williams)", "Daft Punk", candidate = track("Get Lucky [Official Audio]", "Daft Punk")), 0.001f); assertEquals(1f, score("Let It Be - Remastered 2009", "The Beatles", candidate = track("Let It Be", "Beatles")), 0.001f); assertEquals(1f, score("One More Time", "Daft Punk", candidate = track("One More Time", "Daft Punk - Topic")), 0.001f) }
    @Test fun `a video title that leads with the artist still matches`() = assertTrue(score("Elephant", "Tame Impala", candidate = track("Tame Impala - Elephant (Official Video)", "TameImpalaVEVO")) >= CONFIDENT)
    @Test fun `one shared artist among several is enough`() { assertTrue(score("Under Pressure", "Queen & David Bowie", candidate = track("Under Pressure", "Queen")) >= CONFIDENT); assertTrue(score("Under Pressure", "Queen", candidate = track("Under Pressure", "David Bowie, Queen")) >= CONFIDENT) }
    @Test fun `the same title by someone else needs a look`() = score("Hallelujah", "Leonard Cohen", candidate = track("Hallelujah", "Jeff Buckley")).let { assertTrue(it >= PLAUSIBLE && it < CONFIDENT) }
    @Test fun `another song by the same artist is not a match`() = assertTrue(score("Bohemian Rhapsody", "Queen", candidate = track("Radio Ga Ga", "Queen")) < PLAUSIBLE)
    @Test fun `a very different length lowers the score`() = assertTrue(score("Song", "Band", 200_000, track("Song", "Band", 600_000)) < score("Song", "Band", 200_000, track("Song", "Band", 201_000)))
    @Test fun `scripts other than Latin are compared as written`() { assertEquals(1f, score("নিয়ে যাবে কি", "Xefer", candidate = track("নিয়ে যাবে কি", "Xefer")), 0.001f); assertTrue(score("নিয়ে যাবে কি", "Xefer", candidate = track("আমার সোনার বাংলা", "Xefer")) < PLAUSIBLE) }
}

class PlaylistFilesTest {
    @Test fun `Exportify quoted headers retain metadata and repeated ordered rows`() = assertEquals(listOf(SourceSong("After the Rain, Again", "Orchid Lane", "Paper Lanterns", 201234), SourceSong("A \"Quiet\" Room", "River;Moon", "Blue Hour", 180000), SourceSong("After the Rain, Again", "Orchid Lane", "Paper Lanterns", 201234)), parsePlaylistFile("exportify.csv", checkNotNull(javaClass.getResource("/imports/exportify.csv")).readText()))
    @Test fun `an extended M3U gives each entry its artist, title and duration, skipping comments`() = assertEquals(listOf(SourceSong(title = "Bohemian Rhapsody", artist = "Queen", durationMs = 354_000), SourceSong(title = "Intro", artist = "")), parseM3u("\uFEFF#EXTM3U\r\n#PLAYLIST:Road trip\r\n#EXTINF:354,Queen - Bohemian Rhapsody\r\nC:\\Music\\Queen\\Bohemian Rhapsody.mp3\r\n# a note\r\n\r\n#EXTINF:-1,Intro\r\n/sdcard/Music/intro.flac\r\n"))
    @Test fun `a plain M3U names songs after their files, and keeps web links`() = assertEquals(listOf(SourceSong(title = "One More Time", artist = "Daft Punk"), SourceSong(title = "Elephant", artist = "Tame Impala"), SourceSong(title = "", artist = "", link = "https://youtu.be/x7kGuhlXmFI")), parseM3u("Music/Daft_Punk - One More Time.mp3\nfile:///storage/Music/Tame%20Impala%20-%20Elephant.m4a\rhttps://youtu.be/x7kGuhlXmFI\n"))
    @Test fun `an EXTINF title stays with the web link it describes`() = assertEquals(listOf(SourceSong(title = "Niye Jabe Ki", artist = "Xefer", durationMs = 200_000, link = "https://music.youtube.com/watch?v=x7kGuhlXmFI")), parseM3u("#EXTM3U\n#EXTINF:200 tvg-id=\"x\",Xefer - Niye Jabe Ki\nhttps://music.youtube.com/watch?v=x7kGuhlXmFI\n"))
    @Test fun `a CSV with a header finds its columns by name, whatever their order`() = assertEquals(listOf(SourceSong(title = "Hello, Goodbye", artist = "The Beatles", album = "Magical Mystery Tour", durationMs = 208_000), SourceSong(title = "The \"Real\" Slim Shady", artist = "Eminem", album = "The Marshall Mathers LP", durationMs = 284_200)), parseCsv("\uFEFFTrack URI,Track Name,Album Name,Artist Name(s),Duration (ms)\r\nspotify:track:1,\"Hello, Goodbye\",\"Magical Mystery Tour\",The Beatles,208000\r\nspotify:track:2,\"The \"\"Real\"\" Slim Shady\",The Marshall Mathers LP,Eminem,284200\r\n"))
    @Test fun `a CSV without a header reads title, artist and album in that order`() = assertEquals(listOf(SourceSong(title = "Bohemian Rhapsody", artist = "Queen", album = "A Night at the Opera"), SourceSong(title = "One More Time", artist = "Daft Punk")), parseCsv("Bohemian Rhapsody,Queen,A Night at the Opera\n\nOne More Time,Daft Punk\n"))
    @Test fun `quoted CSV fields may hold the delimiter and line breaks`() = assertEquals(listOf(SourceSong(title = "Line one\nline two", artist = "Simon, Garfunkel")), parseCsv("title,artist\n\"Line one\nline two\",\"Simon, Garfunkel\"\n"))
    @Test fun `semicolon and tab separated files are read too`() { assertEquals(listOf(SourceSong(title = "Elephant", artist = "Tame Impala")), parseCsv("Title;Artist\nElephant;Tame Impala\n")); assertEquals(listOf(SourceSong(title = "Elephant", artist = "Tame Impala")), parseCsv("Song\tArtist\nElephant\tTame Impala\n")) }
    @Test fun `durations are read as milliseconds, seconds or minutes and seconds, and a link column is kept`() = assertEquals(listOf(SourceSong(title = "A", artist = "X", durationMs = 205_000, link = "https://youtu.be/x7kGuhlXmFI"), SourceSong(title = "B", artist = "Y", durationMs = 3_723_000), SourceSong(title = "C", artist = "Z", durationMs = 95_000), SourceSong(title = "D", artist = "W")), parseCsv("title,artist,length,url\nA,X,3:25,https://youtu.be/x7kGuhlXmFI\nB,Y,1:02:03,\nC,Z,95,\nD,W,soon,\n"))
    @Test fun `rows without a title or a link are left out`() = assertEquals(listOf(SourceSong(title = "Elephant", artist = "")), parseCsv("title,artist\n,Nobody\nElephant,\n  ,  \n"))
    @Test fun `the file kind comes from its name, or from its first line when the name does not say`() { val m3u = "#EXTM3U\n#EXTINF:10,A - B\nb.mp3\n"; assertEquals(listOf(SourceSong(title = "B", artist = "A", durationMs = 10_000)), parsePlaylistFile("mix.m3u8", m3u)); assertEquals(listOf(SourceSong(title = "B", artist = "A", durationMs = 10_000)), parsePlaylistFile("download", m3u)); assertEquals(listOf(SourceSong(title = "B", artist = "A")), parsePlaylistFile("export.CSV", "B,A\n")) }
    @Test fun `PLS playlists read numbered entries, durations, links, and sniff without extension`() { val pls = "[playlist]\nNumberOfEntries=3\n; comment\nLength1=214\nTitle1=Orchid Lane - Rain on Tin\nFile1=https://music.youtube.com/watch?v=x7kGuhlXmFI\nFile2=/sdcard/Music/Tame_Impala - Elephant.flac\nLength2=-1\nFile3=https://example.org/stream.ogg\nTitle3=Solo Piece\nVersion=2"; val exp = listOf(SourceSong("Rain on Tin", "Orchid Lane", durationMs = 214_000, link = "https://music.youtube.com/watch?v=x7kGuhlXmFI"), SourceSong("Elephant", "Tame Impala"), SourceSong("Solo Piece", "", link = "https://example.org/stream.ogg")); assertEquals(exp, parsePlaylistFile("roadtrip.pls", pls)); assertEquals(exp, parsePlaylistFile("untitled", pls)) }
    @Test fun `XSPF playlists decode entities, CDATA, duration ms, and ignore nested extension tags`() { val xspf = "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<playlist version=\"1\" xmlns=\"http://xspf.org/ns/0/\"><trackList><track><title>Salt &amp; Light</title><creator><![CDATA[River & Moon]]></creator><album>Blue &#38; Gold</album><duration>195000</duration><location>https://youtu.be/x7kGuhlXmFI</location><extension application=\"sitara\"><title>Ignored Nested Title</title></extension></track><track><location>file:///Music/Daft%20Punk%20-%20Voyager.mp3</location></track></trackList></playlist>"; val exp = listOf(SourceSong("Salt & Light", "River & Moon", "Blue & Gold", 195_000, "https://youtu.be/x7kGuhlXmFI"), SourceSong("Voyager", "Daft Punk")); assertEquals(exp, parsePlaylistFile("mix.xspf", xspf)); assertEquals(exp, parsePlaylistFile("unknown", xspf)) }
    @Test fun `JSON backups support Soundiiz arrays, JSPF playlists, and Metrolist exports`() { assertEquals(listOf(SourceSong("Afterglow", "Orchid Lane, Lumen Drift", "Paper Lanterns", 201_234, "https://youtu.be/x7kGuhlXmFI"), SourceSong("Short \"Cut\"", "Mira", "Singles", 145_000)), parsePlaylistFile("soundiiz.json", """[{"title":"Afterglow","artists":["Orchid Lane","Lumen Drift"],"album":{"name":"Paper Lanterns"},"durationMs":201234,"url":"https://youtu.be/x7kGuhlXmFI"},{"track":{"name":"Short \"Cut\"","artists":[{"name":"Mira"}],"album":"Singles","duration_ms":145000}}]""")); assertEquals(listOf(SourceSong("Intro", "Anoushka", "", 8_000, "https://example.org/intro")), parsePlaylistFile("export", """{"playlist":{"title":"Evening","track":[{"title":"Intro","creator":"Anoushka","duration":8000,"location":["https://example.org/intro"]}]}}""")); assertEquals(listOf(SourceSong("Monsoon", "Xefer", "Single", 201_000)), parsePlaylistFile("backup.json", """{"playlists":[{"name":"Mix","songs":[{"title":"Monsoon","artists":[{"name":"Xefer"}],"duration":201,"album":"Single"}]}]}""")); assertEquals(emptyList<SourceSong>(), parseJsonPlaylist("{broken")) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistImporterTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SitaraDatabase::class.java).allowMainThreadQueries().build()
    private val playlists = RoomPlaylists(db.playlists())
    private val catalogue = FakeCatalogue()
    private var now = 1_000L
    private val spotifyLists = mutableMapOf<String, SourceSongList>()
    private var spotifyReads = 0
    private val importer = PlaylistImporter(db.imports(), catalogue, clock = { now++ }) { link -> spotifyReads++; spotifyLists[link.id] ?: throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE) }

    @After fun close() = db.close()

    private fun song(id: String, title: String, artist: String, durationMs: Long = 200_000) = Track(id, title, artist, "", durationMs, Artwork(listOf(0xFF9A7BFF.toInt()), "https://example.org/$id.jpg"))
    private val rhapsody = song("rhapsody", "Bohemian Rhapsody", "Queen", 354_000)
    private val buckley = song("buckley", "Hallelujah", "Jeff Buckley")
    private val cale = song("cale", "Hallelujah", "John Cale")
    private val elephant = song("elephant", "Elephant", "Tame Impala")
    private val csv = "title,artist\nBohemian Rhapsody,Queen\nHallelujah,Leonard Cohen\nNo Such Song,Nobody\n"

    private class FakeCatalogue : ImportCatalogue {
        val playlists = mutableMapOf<String, Playlist>()
        val songs = mutableMapOf<String, Track>()
        val results = mutableMapOf<String, List<Track>>()
        val searches = mutableListOf<String>()
        var offlineAfter = Int.MAX_VALUE
        override suspend fun playlist(id: String) = playlists[id] ?: throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE)
        override suspend fun song(link: String) = songs[link]
        override suspend fun search(query: String): List<Track> { if (searches.size >= offlineAfter) throw IOException("offline"); searches += query; return results[query].orEmpty() }
    }

    private fun answer() { catalogue.results["Queen Bohemian Rhapsody"] = listOf(rhapsody); catalogue.results["Leonard Cohen Hallelujah"] = listOf(buckley, cale) }

    @Test fun `a Spotify list's songs are looked up like a file's, and an interrupted import goes on without reading Spotify again`() = runTest { answer(); spotifyLists["sp1"] = SourceSongList("Monsoon Evenings", listOf(SourceSong("Bohemian Rhapsody", "Queen", durationMs = 354_000), SourceSong("Hallelujah", "Leonard Cohen"))); val src = ImportSource.SpotifyList(SpotifyLink(SpotifyLink.Kind.PLAYLIST, "sp1")); catalogue.offlineAfter = 1; val id = importer.open(src); runCatching { importer.match(id) }; catalogue.offlineAfter = Int.MAX_VALUE; assertEquals("picked up, not started again", id, importer.open(src)); importer.match(id); assertEquals(1, spotifyReads); importer.job(id).first()!!.let { assertEquals("Monsoon Evenings", it.name); assertEquals(1, it.matched); assertEquals(1, it.uncertain); assertTrue(it.fromSpotify); assertFalse("two songs are not the limit", it.mayHaveMore) }; assertEquals(listOf("Queen Bohemian Rhapsody", "Leonard Cohen Hallelujah"), catalogue.searches) }
    @Test fun `a Spotify list Spotify showed only part of says so, a whole one of a hundred songs does not`() = runTest { spotifyLists["sp2"] = SourceSongList("Long", (1..99).map { SourceSong("Song $it", "Artist") }, truncated = true); assertTrue(importer.job(importer.open(ImportSource.SpotifyList(SpotifyLink(SpotifyLink.Kind.PLAYLIST, "sp2")))).first()!!.mayHaveMore); spotifyLists["al1"] = SourceSongList("Box set", (1..100).map { SourceSong("Track $it", "Artist") }, truncated = false); assertFalse(importer.job(importer.open(ImportSource.SpotifyList(SpotifyLink(SpotifyLink.Kind.ALBUM, "al1")))).first()!!.mayHaveMore) }
    @Test fun `a Spotify list that cannot be read starts nothing`() = runTest { assertEquals(ImportProblem.PLAYLIST_UNAVAILABLE, (runCatching { importer.open(ImportSource.SpotifyList(SpotifyLink(SpotifyLink.Kind.ALBUM, "missing"))) }.exceptionOrNull() as ImportFailedException).problem); assertNull(importer.unfinished.first()) }
    @Test fun `a catalogue playlist imports its song occurrences as they are, under its own name`() = runTest { catalogue.playlists["PL1"] = Playlist("PL1", "Road trip", "", Artwork(listOf(0)), listOf(rhapsody, elephant, rhapsody)); val id = importer.open(ImportSource.CataloguePlaylist("PL1")); importer.match(id); importer.job(id).first()!!.let { assertEquals(3, it.matched); assertEquals(0, it.pending); assertTrue(it.review.isEmpty()); assertTrue(catalogue.searches.isEmpty()) }; val r = importer.finish(id); assertEquals(3, r.added); assertFalse(r.updated); playlists.playlist(r.playlistId).first()!!.let { assertEquals("Road trip", it.name); assertEquals(listOf(rhapsody, elephant, rhapsody), it.tracks) } }
    @Test fun `finishing the same stale job twice creates only one playlist`() = runTest { catalogue.playlists["PL1"] = Playlist("PL1", "Road trip", "", Artwork(listOf(0)), listOf(rhapsody)); val stale = db.imports().job(importer.open(ImportSource.CataloguePlaylist("PL1")))!!; val first = db.imports().finish(stale.id, 1_000); playlists.add(first.playlistId, cale); val second = db.imports().finish(stale.id, 2_000); assertEquals(first.playlistId, second.playlistId); assertEquals(listOf(rhapsody, cale), playlists.playlist(first.playlistId).first()!!.tracks); assertEquals(1, playlists.all.first().size) }
    @Test fun `concurrent completion keeps one ordered playlist and ignores late review changes`() = runTest { catalogue.playlists["PL1"] = Playlist("PL1", "Road trip", "", Artwork(listOf(0)), listOf(rhapsody, elephant, rhapsody)); val id = importer.open(ImportSource.CataloguePlaylist("PL1")); val results = List(8) { async(Dispatchers.Default) { importer.finish(id) } }.awaitAll(); assertEquals(1, results.map { it.playlistId }.toSet().size); assertEquals(1, playlists.all.first().size); importer.skip(id, 0); assertEquals(listOf(rhapsody, elephant, rhapsody), playlists.playlist(results.first().playlistId).first()!!.tracks); assertEquals(3, importer.job(id).first()!!.matched) }
    @Test fun `file rows are searched, giving confident matches, uncertain ones to review with their candidates, and songs not found`() = runTest { answer(); val id = importer.open(ImportSource.PlaylistFile("Favourites.csv", csv)); importer.match(id); val job = importer.job(id).first()!!; assertEquals("Favourites", job.name); assertEquals(3, job.total); assertEquals(1, job.matched); assertEquals(1, job.uncertain); assertEquals(1, job.notFound); job.review.single().let { assertEquals("Hallelujah", it.source.title); assertEquals(MatchState.UNCERTAIN, it.state); assertEquals(buckley, it.match); assertEquals(listOf(buckley, cale), it.candidates) } }
    @Test fun `a song link in a file is taken as it is, without a search`() = runTest { catalogue.songs["https://youtu.be/x7kGuhlXmFI"] = elephant; val id = importer.open(ImportSource.PlaylistFile("links.m3u", "https://youtu.be/x7kGuhlXmFI\n")); importer.match(id); assertEquals(1, importer.job(id).first()!!.matched); assertTrue(catalogue.searches.isEmpty()); assertEquals(listOf(elephant), playlists.playlist(importer.finish(id).playlistId).first()!!.tracks) }
    @Test fun `picking another candidate or skipping decides a row, and only matched songs are added`() = runTest { answer(); val id = importer.open(ImportSource.PlaylistFile("Favourites.csv", csv)); importer.match(id); importer.choose(id, 1, cale); importer.job(id).first()!!.review.single().let { assertEquals(MatchState.MATCHED, it.state); assertEquals(cale, it.match) }; importer.skip(id, 1); assertEquals(MatchState.SKIPPED, importer.job(id).first()!!.review.single().state); importer.choose(id, 1, cale); assertEquals(listOf(rhapsody, cale), playlists.playlist(importer.finish(id).playlistId).first()!!.tracks) }
    @Test fun `an interrupted import resumes where it stopped, without reading the source or searching again`() = runTest { answer(); catalogue.offlineAfter = 1; val src = ImportSource.PlaylistFile("Favourites.csv", csv); val id = importer.open(src); assertTrue(runCatching { importer.match(id) }.exceptionOrNull() is IOException); assertEquals(2, importer.job(id).first()!!.pending); assertEquals(id, importer.unfinished.first()!!.id); catalogue.offlineAfter = Int.MAX_VALUE; assertEquals(id, importer.open(src)); importer.match(id); assertEquals(listOf("Queen Bohemian Rhapsody", "Leonard Cohen Hallelujah", "Nobody No Such Song"), catalogue.searches); assertEquals(3, importer.job(id).first()!!.total) }
    @Test fun `importing the same source again updates its playlist and keeps earlier decisions`() = runTest { answer(); val src = ImportSource.PlaylistFile("Favourites.csv", csv); val first = importer.open(src); importer.match(first); importer.choose(first, 1, cale); val pid = importer.finish(first).playlistId; assertNull(importer.unfinished.first()); catalogue.searches.clear(); catalogue.results["Tame Impala Elephant"] = listOf(elephant); val second = importer.open(ImportSource.PlaylistFile("Favourites.csv", csv + "Elephant,Tame Impala\n")); importer.match(second); assertEquals(listOf("Nobody No Such Song", "Tame Impala Elephant"), catalogue.searches); assertTrue(importer.job(second).first()!!.review.isEmpty()); val r = importer.finish(second); assertTrue(r.updated); assertEquals(pid, r.playlistId); assertEquals(listOf(rhapsody, cale, elephant), playlists.playlist(pid).first()!!.tracks); assertEquals(1, playlists.all.first().size) }
    @Test fun `repeat import keeps each repeated source rows own review decision`() = runTest { answer(); val src = ImportSource.PlaylistFile("Repeated.csv", "title,artist\nHallelujah,Leonard Cohen\nHallelujah,Leonard Cohen\n"); val first = importer.open(src); importer.match(first); importer.choose(first, 0, buckley); importer.choose(first, 1, cale); val pid = importer.finish(first).playlistId; val second = importer.open(src); importer.match(second); importer.finish(second); assertEquals(listOf(buckley, cale), playlists.playlist(pid).first()!!.tracks) }
    @Test fun `a playlist deleted since its import is made again`() = runTest { catalogue.playlists["PL1"] = Playlist("PL1", "Road trip", "", Artwork(listOf(0)), listOf(elephant)); val src = ImportSource.CataloguePlaylist("PL1"); playlists.delete(importer.finish(importer.open(src).also { importer.match(it) }).playlistId); val r = importer.finish(importer.open(src).also { importer.match(it) }); assertFalse(r.updated); assertEquals(listOf(elephant), playlists.playlist(r.playlistId).first()!!.tracks) }
    @Test fun `discarding an import forgets it`() = runTest { val id = importer.open(ImportSource.PlaylistFile("Favourites.csv", csv)); importer.discard(id); assertNull(importer.unfinished.first()); assertNull(importer.job(id).first()) }
    @Test fun `a source with no songs is worded as nothing to import`() = runTest { catalogue.playlists["PL0"] = Playlist("PL0", "Empty", "", Artwork(listOf(0)), emptyList()); for (src in listOf(ImportSource.CataloguePlaylist("PL0"), ImportSource.PlaylistFile("blank.csv", "title,artist\n"))) assertEquals(ImportProblem.NOTHING_TO_IMPORT, (runCatching { importer.open(src) }.exceptionOrNull() as ImportFailedException).problem); assertNull(importer.unfinished.first()) }
    @Test fun `match runs up to six concurrent lookups per batch and preserves row order`() = runTest {
        val inFlight = AtomicInteger(0); val maxInFlight = AtomicInteger(0)
        val parallelCat = object : ImportCatalogue {
            override suspend fun playlist(id: String) = throw UnsupportedOperationException()
            override suspend fun song(link: String): Track? = null
            override suspend fun search(query: String): List<Track> { val active = inFlight.incrementAndGet(); maxInFlight.updateAndGet { maxOf(it, active) }; delay(20); inFlight.decrementAndGet(); val title = query.removePrefix("Artist "); return listOf(song("id-$title", title, "Artist")) }
        }
        val pi = PlaylistImporter(db.imports(), parallelCat); val id = pi.open(ImportSource.PlaylistFile("batch.csv", "title,artist\n${(1..15).joinToString("\n") { "Track $it,Artist" }}\n"))
        pi.match(id); assertTrue("expected concurrent lookups, max was ${maxInFlight.get()}", maxInFlight.get() in 2..6)
        val f = pi.finish(id); assertEquals(15, f.added); assertEquals((1..15).map { "Track $it" }, playlists.playlist(f.playlistId).first()!!.tracks.map { it.title })
    }
    @Test fun `a single Spotify track link resolves cleanly when a track reader is wired`() = runTest { catalogue.results["Orchid Lane Rain on Tin"] = listOf(song("yt-rain", "Rain on Tin", "Orchid Lane", 214_000)); val ti = PlaylistImporter(db.imports(), catalogue, spotifyTrack = { id -> assertEquals("6OmhkSOpvYBokMKQxpIGx2", id); SourceSongList("Rain on Tin", listOf(SourceSong("Rain on Tin", "Orchid Lane", durationMs = 214_000))) }); val id = ti.open(ImportSource.SpotifyTrack("6OmhkSOpvYBokMKQxpIGx2")); ti.match(id); val r = ti.finish(id); assertEquals(1, r.added); assertEquals("Rain on Tin", r.name) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportReopenTest {
    @Test
    fun progressCandidatesReviewChoicesAndPartialSourceSurviveReopening() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>(); val name = "import-reopen.db"; context.deleteDatabase(name)
        fun open() = Room.databaseBuilder(context, SitaraDatabase::class.java, name).addMigrations(SitaraDatabase.MIGRATION_11_12).allowMainThreadQueries().build()
        val a = Track("a", "Hallelujah", "Jeff Buckley", "", 200_000, Artwork(listOf(1))); val b = a.copy(id = "b", artist = "John Cale"); var online = false; var lookups = 0
        val catalogue = object : ImportCatalogue {
            override suspend fun playlist(id: String): Playlist = error("unexpected source read")
            override suspend fun song(link: String): Track? = null
            override suspend fun search(query: String): List<Track> { if (lookups == 1 && !online) throw IOException("offline"); lookups++; return listOf(a, b) }
        }
        val source = ImportSource.SpotifyList(SpotifyLink(SpotifyLink.Kind.PLAYLIST, "fixture")); var db = open()
        try {
            val first = PlaylistImporter(db.imports(), catalogue, spotify = { SourceSongList("Partial", listOf(SourceSong("Hallelujah", "Leonard Cohen"), SourceSong("Hallelujah", "Leonard Cohen")), truncated = true) })
            val id = first.open(source); assertTrue(runCatching { first.match(id) }.exceptionOrNull() is IOException); db.close(); db = open()
            val resumed = PlaylistImporter(db.imports(), catalogue, spotify = { error("must not reread source") })
            assertEquals(id, resumed.open(source)); resumed.job(id).first()!!.let { assertEquals(1, it.pending); assertEquals(listOf(a, b), it.review.single().candidates); assertTrue(it.mayHaveMore) }
            resumed.choose(id, 0, b); db.close(); db = open()
            val last = PlaylistImporter(db.imports(), catalogue, spotify = { error("must not reread source") })
            last.job(id).first()!!.review.single().let { assertEquals(MatchState.MATCHED, it.state); assertEquals(b, it.match) }
            online = true; last.match(id); last.choose(id, 1, a)
            val result = last.finish(id); assertTrue(result.mayHaveMore); assertEquals(listOf(b, a), RoomPlaylists(db.playlists()).playlist(result.playlistId).first()!!.tracks); assertEquals(2, lookups)
            db.close(); db = open()
            PlaylistImporter(db.imports(), catalogue).job(id).first()!!.let { assertTrue(it.mayHaveMore); assertEquals(listOf(b, a), it.review.map { r -> r.match }) }
        } finally {
            db.close(); context.deleteDatabase(name)
        }
    }
}
