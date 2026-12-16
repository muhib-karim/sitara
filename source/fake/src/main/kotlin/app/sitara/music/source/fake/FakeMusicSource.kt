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
    private val COVER_PALETTES = listOf(
        listOf(0xFFBC866E, 0xFF47444A, 0xFF0C0C0C),
        listOf(0xFF7B94AC, 0xFF415156, 0xFF0C0C0C),
        listOf(0xFFD7925D, 0xFFA0785C, 0xFF190C0C),
        listOf(0xFFD8AC89, 0xFF282721, 0xFF0C0C0C),
        listOf(0xFF70859F, 0xFF9096A0, 0xFF0C0C13),
        listOf(0xFFEAD9D4, 0xFF9F9D9F, 0xFF0C0C0C),
        listOf(0xFFE6D1B6, 0xFF57514A, 0xFF0C0C0C),
        listOf(0xFFD7B685, 0xFFAA9B86, 0xFF303021),
        listOf(0xFF8E8E8E, 0xFF3A3A3A, 0xFF0C0C0C),
        listOf(0xFFAE9368, 0xFF2B2924, 0xFF0C0C0C),
    )

    private fun coverArt(slot: Int): Artwork {
        val index = ((slot - 1) % COVER_PALETTES.size + COVER_PALETTES.size) % COVER_PALETTES.size
        return Artwork(COVER_PALETTES[index].map { it.toInt() }, "sample:cover/cover_%02d.jpg".format(index + 1))
    }

    val artists = listOf(
        Artist("ar-lumen", "Lumen Drift", coverArt(3)),
        Artist("ar-ondine", "Ondine Vale", coverArt(6)),
        Artist("ar-kestrel", "Kestrel & The Tide", coverArt(8)),
        Artist("ar-mira", "Mira Sol", coverArt(10)),
        Artist("ar-northbound", "Northbound Static", coverArt(1)),
    )
    private var trackCounter = 0
    private fun album(id: String, title: String, a: Artist, year: Int, albumSlot: Int, vararg songs: Triple<String, Int, Int>) =
        Album(
            id,
            title,
            a.name,
            year,
            coverArt(albumSlot),
            songs.map { (n, s, trackSlot) ->
                Track("tr-%02d".format(++trackCounter), n, a.name, title, s * 1_000L, coverArt(trackSlot), artistId = a.id)
            },
            a.id,
        )
    val albums: List<Album> = listOf(
        album("al-afterglow", "Afterglow Atlas", artists[0], 2025, 5, Triple("Starlit Avenue", 372, 1), Triple("Glass Horizon", 425, 2), Triple("Low Orbit Lullaby", 344, 3)),
        album("al-saltwater", "Saltwater Letters", artists[1], 2024, 7, Triple("Paper Boats", 302, 4), Triple("Tidepool Hearts", 361, 5)),
        album("al-deepwater", "Deep Water Radio", artists[2], 2023, 9, Triple("Lighthouse Frequency", 290, 6), Triple("Undertow", 333, 7)),
        album("al-goldhour", "Gold Hour", artists[3], 2026, 2, Triple("Marigold", 318, 8), Triple("Sunroom", 275, 9)),
        album("al-signal", "Signal / Noise", artists[4], 2025, 4, Triple("Night Bus Static", 401, 10), Triple("Neon Transit", 356, 8)),
    )
    val tracks: List<Track> = albums.flatMap { it.tracks }
    val playlists = listOf(
        Playlist("pl-night", "Night Drive", "Slow-burning synths for empty roads", coverArt(4), tracks.filterIndexed { i, _ -> i % 2 == 0 }),
        Playlist("pl-focus", "Deep Focus", "Long tracks, no surprises", coverArt(8), tracks.take(5)),
        Playlist("pl-sun", "Sunday Gold", "Warm, bright, unhurried", coverArt(10), tracks.takeLast(5)),
    )
    val demoLyricsLrc = "[ti:Starlit Avenue]\n[00:04.00]<00:04.00>Streetlights <00:04.80>hum <00:05.30>a <00:05.60>quiet <00:06.20>tune\n[00:07.60]<00:07.60>Paper <00:08.10>moons <00:08.70>above <00:09.30>the <00:09.60>roofs\n[00:11.20]<00:11.20>Every <00:11.80>window <00:12.50>keeps <00:13.00>a <00:13.30>spark\n[00:14.80]<00:14.80>Hold <00:15.30>the <00:15.60>midnight <00:16.20>line <00:16.60>a <00:16.90>while\n[00:18.60]<00:18.60>Hold <00:19.10>the <00:19.40>chorus <00:20.10>in <00:20.40>your <00:20.80>hands\n[00:22.20]<00:22.20>Fold <00:22.70>the <00:23.00>static <00:23.70>into <00:24.20>plans\n[00:25.80]<00:25.80>We <00:26.20>were <00:26.50>never <00:27.10>out <00:27.50>of <00:27.80>time\n[00:29.40]<00:29.40>Just <00:29.90>a <00:30.20>little <00:30.80>out <00:31.20>of <00:31.50>line\n[00:33.00]<00:33.00>Sitara, <00:34.00>stay, <00:34.80>stay <00:35.60>a <00:35.90>while\n[00:37.40]<00:37.40>Turn <00:37.90>the <00:38.20>whole <00:38.70>night <00:39.20>into <00:39.70>a <00:40.00>smile"
    fun demoStreamUrl(index: Int) = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-${(index % 16) + 1}.mp3"
}
