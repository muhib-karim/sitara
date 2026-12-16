package app.sitara.music.source.fake

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Chart
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.HomeShelf
import app.sitara.music.core.model.Library
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.MoodChip
import app.sitara.music.core.model.MoodSection
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SearchResults
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.BrowseSource
import app.sitara.music.source.api.ChartsSource
import app.sitara.music.source.api.HealthCheck
import app.sitara.music.source.api.HealthReport
import app.sitara.music.source.api.HealthStatus
import app.sitara.music.source.api.HomeFeedSource
import app.sitara.music.source.api.LyricsProvider
import app.sitara.music.source.api.MoodsSource
import app.sitara.music.source.api.MusicSource
import app.sitara.music.source.api.RadioSource
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.SearchSuggestionSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.lyrics.LrcParser
import kotlinx.coroutines.delay

class FakeMusicSource(private val latencyMs: Long = 0) :
    MusicSource, SearchSuggestionSource, ChartsSource, HomeFeedSource, MoodsSource, BrowseSource, RadioSource, StreamResolver, LyricsProvider, HealthCheck {
    override val id = "fake"; override val name = "Sample lyrics"
    override suspend fun trending() = delayed { Chart("Sample chart", SampleCatalog.tracks) }
    override suspend fun moreHome(continuation: String) = HomePage(emptyList(), emptyList(), null)
    override suspend fun moods() = delayed { listOf(MoodSection("Moods & moments", SAMPLE_MOOD_TILES.take(4)), MoodSection("Genres", SAMPLE_MOOD_TILES.drop(4))) }
    override suspend fun moodPage(params: String) = home(MoodChip(SAMPLE_MOOD_TILES.first { it.params == params }.title, params, true)).copy(chips = emptyList())
    override suspend fun album(id: String) = SampleCatalog.albums.find { it.id == id }
    override suspend fun playlist(id: String) = SampleCatalog.playlists.find { it.id == id }
    override suspend fun library() = delayed { Library(SampleCatalog.playlists, SampleCatalog.albums, SampleCatalog.artists, SampleCatalog.tracks.filterIndexed { i, _ -> i % 3 == 0 }) }
    override suspend fun check() = HealthReport(id, HealthStatus.HEALTHY, latencyMs)
    private suspend inline fun <T> delayed(block: () -> T): T { if (latencyMs > 0) delay(latencyMs); return block() }
    override suspend fun home(chip: MoodChip?) = delayed {
        val playlists = HomeShelf("Mixed for you", null, ShelfLayout.CAROUSEL, SampleCatalog.playlists.map(HomeItem::PlaylistCard), ShelfLink.ToPlaylist(SampleCatalog.playlists.first().id))
        val shelves = if (chip != null) {
            listOf(playlists.copy(title = "${chip.title} mixes"))
        } else {
            listOf(
                HomeShelf("Quick picks", null, ShelfLayout.SONG_ROWS, SampleCatalog.tracks.map(HomeItem::Song)),
                HomeShelf("New releases", "Fresh this week", ShelfLayout.CAROUSEL, SampleCatalog.albums.map(HomeItem::AlbumCard)),
                playlists, HomeShelf("Artists you might like", null, ShelfLayout.CAROUSEL, SampleCatalog.artists.map(HomeItem::ArtistCard)),
            )
        }
        HomePage(SAMPLE_MOODS.map { MoodChip(it, "sample:$it", it == chip?.title) }, shelves, null)
    }
    override suspend fun suggestions(query: String) = delayed { query.trim().let { q -> if (q.isEmpty()) emptyList() else (SampleCatalog.tracks.map { it.title } + SampleCatalog.artists.map { it.name }).distinct().filter { it.startsWith(q, true) } } }
    override suspend fun search(query: String, filter: SearchFilter) = delayed {
        val q = query.trim(); val empty = SearchResults.empty(query); if (q.isEmpty()) return@delayed empty
        when (filter) {
            SearchFilter.SONGS -> empty.copy(tracks = SampleCatalog.tracks.filter { it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true) })
            SearchFilter.ALBUMS -> empty.copy(albums = SampleCatalog.albums.filter { it.title.contains(q, true) || it.artist.contains(q, true) })
            SearchFilter.ARTISTS -> empty.copy(artists = SampleCatalog.artists.filter { it.name.contains(q, true) })
            SearchFilter.PLAYLISTS -> empty.copy(playlists = SampleCatalog.playlists.filter { it.title.contains(q, true) })
        }
    }
    override suspend fun artist(id: String) = SampleCatalog.artists.find { it.id == id }?.let { ArtistPage(it, null, SampleCatalog.tracks.filter { t -> t.artistId == id }, SampleCatalog.albums.filter { a -> a.artistId == id }) }
    override suspend fun radio(seed: Track, exclude: Set<String>) = if (SampleCatalog.tracks.none { it.id == seed.id }) null else SampleCatalog.tracks.filter { it.id != seed.id && it.id !in exclude }
    override suspend fun resolve(track: Track) = SampleCatalog.tracks.indexOfFirst { it.id == track.id }.also { require(it >= 0) { "Unknown track ${track.id}" } }.let { ResolvedStream(SampleCatalog.demoStreamUrl(it), "audio/mpeg", 128) }
    override suspend fun lyrics(track: Track) = if (SampleCatalog.tracks.any { it.id == track.id }) LrcParser.parse(SampleCatalog.demoLyricsLrc, track.durationMs) else null
}

private val SAMPLE_MOODS = listOf("Relax", "Energise", "Workout", "Focus", "Commute", "Sleep")
private val SAMPLE_MOOD_TILES = listOf("Chill" to 0xFF7FA8D9, "Energise" to 0xFFE8A33D, "Focus" to 0xFF6FBF8E, "Romance" to 0xFFD9668B, "Ambient" to 0xFF8C7FD9, "Jazz" to 0xFFC7894B, "Electronic" to 0xFF4BB8C7, "Classical" to 0xFFB5A6CF).map { (t, c) -> Mood(t, c.toInt(), "sample:mood:$t") }

object SampleCatalog {
    private fun art(vararg argb: Long) = Artwork(argb.map { it.toInt() }, "sample:cover/" + argb.joinToString("-") { "%08X".format(it) })
    val artists = listOf(Artist("ar-lumen", "Lumen Drift", art(0xFF6C5CE7, 0xFF00CEC9)), Artist("ar-ondine", "Ondine Vale", art(0xFFFF6B9A, 0xFFFFC371)), Artist("ar-kestrel", "Kestrel & The Tide", art(0xFF0F2027, 0xFF2C5364)), Artist("ar-mira", "Mira Sol", art(0xFFF5C451, 0xFFE17055)), Artist("ar-northbound", "Northbound Static", art(0xFF8B7CFF, 0xFF1E1B4B)))
    private var trackCounter = 0
    private fun album(id: String, title: String, a: Artist, year: Int, artwork: Artwork, vararg songs: Pair<String, Int>) =
        Album(id, title, a.name, year, artwork, songs.map { (n, s) -> Track("tr-%02d".format(++trackCounter), n, a.name, title, s * 1_000L, artwork, artistId = a.id) }, a.id)
    val albums: List<Album> = listOf(
        album("al-afterglow", "Afterglow Atlas", artists[0], 2025, art(0xFF6C5CE7, 0xFF00CEC9, 0xFF0B0B14), "Starlit Avenue" to 372, "Glass Horizon" to 425, "Low Orbit Lullaby" to 344),
        album("al-saltwater", "Saltwater Letters", artists[1], 2024, art(0xFFFF6B9A, 0xFFFFC371), "Paper Boats" to 302, "Tidepool Hearts" to 361),
        album("al-deepwater", "Deep Water Radio", artists[2], 2023, art(0xFF0F2027, 0xFF2C5364, 0xFF4CA1AF), "Lighthouse Frequency" to 290, "Undertow" to 333),
        album("al-goldhour", "Gold Hour", artists[3], 2026, art(0xFFF5C451, 0xFFE17055), "Marigold" to 318, "Sunroom" to 275),
        album("al-signal", "Signal / Noise", artists[4], 2025, art(0xFF8B7CFF, 0xFF1E1B4B), "Night Bus Static" to 401, "Neon Transit" to 356),
    )
    val tracks: List<Track> = albums.flatMap { it.tracks }
    val playlists = listOf(Playlist("pl-night", "Night Drive", "Slow-burning synths for empty roads", art(0xFF1E1B4B, 0xFF8B7CFF, 0xFFFF6B9A), tracks.filterIndexed { i, _ -> i % 2 == 0 }), Playlist("pl-focus", "Deep Focus", "Long tracks, no surprises", art(0xFF0F2027, 0xFF4CA1AF), tracks.take(5)), Playlist("pl-sun", "Sunday Gold", "Warm, bright, unhurried", art(0xFFF5C451, 0xFFFF6B9A), tracks.takeLast(5)))
    val demoLyricsLrc = "[ti:Starlit Avenue]\n[00:04.00]<00:04.00>Streetlights <00:04.80>hum <00:05.30>a <00:05.60>quiet <00:06.20>tune\n[00:07.60]<00:07.60>Paper <00:08.10>moons <00:08.70>above <00:09.30>the <00:09.60>roofs\n[00:11.20]<00:11.20>Every <00:11.80>window <00:12.50>keeps <00:13.00>a <00:13.30>spark\n[00:14.80]<00:14.80>Sitara, <00:15.80>light <00:16.30>the <00:16.60>dark\n[00:18.60]<00:18.60>Hold <00:19.10>the <00:19.40>chorus <00:20.10>in <00:20.40>your <00:20.80>hands\n[00:22.20]<00:22.20>Fold <00:22.70>the <00:23.00>static <00:23.70>into <00:24.20>plans\n[00:25.80]<00:25.80>We <00:26.20>were <00:26.50>never <00:27.10>out <00:27.50>of <00:27.80>time\n[00:29.40]<00:29.40>Just <00:29.90>a <00:30.20>little <00:30.80>out <00:31.20>of <00:31.50>line\n[00:33.00]<00:33.00>Sitara, <00:34.00>stay, <00:34.80>stay <00:35.60>a <00:35.90>while\n[00:37.40]<00:37.40>Turn <00:37.90>the <00:38.20>whole <00:38.70>night <00:39.20>into <00:39.70>a <00:40.00>smile"
    fun demoStreamUrl(index: Int) = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-${(index % 16) + 1}.mp3"
}
