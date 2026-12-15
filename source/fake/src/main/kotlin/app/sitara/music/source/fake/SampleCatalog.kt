package app.sitara.music.source.fake

import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.Track

object SampleCatalog {
    private fun art(vararg argb: Long) = Artwork(argb.map { it.toInt() }, imageUrl = "sample:cover/" + argb.joinToString("-") { "%08X".format(it) })

    val artists = listOf(
        Artist("ar-lumen", "Lumen Drift", art(0xFF6C5CE7, 0xFF00CEC9)),
        Artist("ar-ondine", "Ondine Vale", art(0xFFFF6B9A, 0xFFFFC371)),
        Artist("ar-kestrel", "Kestrel & The Tide", art(0xFF0F2027, 0xFF2C5364)),
        Artist("ar-mira", "Mira Sol", art(0xFFF5C451, 0xFFE17055)),
        Artist("ar-northbound", "Northbound Static", art(0xFF8B7CFF, 0xFF1E1B4B)),
    )

    private var trackCounter = 0

    private fun album(id: String, title: String, artist: Artist, year: Int, artwork: Artwork, vararg songs: Pair<String, Int>) = Album(
        id, title, artist.name, year, artwork,
        songs.map { (name, sec) -> Track("tr-%02d".format(++trackCounter), name, artist.name, title, sec * 1_000L, artwork, artistId = artist.id) },
        artistId = artist.id,
    )

    val albums: List<Album> = listOf(
        album("al-afterglow", "Afterglow Atlas", artists[0], 2025, art(0xFF6C5CE7, 0xFF00CEC9, 0xFF0B0B14), "Starlit Avenue" to 372, "Glass Horizon" to 425, "Low Orbit Lullaby" to 344),
        album("al-saltwater", "Saltwater Letters", artists[1], 2024, art(0xFFFF6B9A, 0xFFFFC371), "Paper Boats" to 302, "Tidepool Hearts" to 361),
        album("al-deepwater", "Deep Water Radio", artists[2], 2023, art(0xFF0F2027, 0xFF2C5364, 0xFF4CA1AF), "Lighthouse Frequency" to 290, "Undertow" to 333),
        album("al-goldhour", "Gold Hour", artists[3], 2026, art(0xFFF5C451, 0xFFE17055), "Marigold" to 318, "Sunroom" to 275),
        album("al-signal", "Signal / Noise", artists[4], 2025, art(0xFF8B7CFF, 0xFF1E1B4B), "Night Bus Static" to 401, "Neon Transit" to 356),
    )

    val tracks: List<Track> = albums.flatMap { it.tracks }

    val playlists = listOf(
        Playlist("pl-night", "Night Drive", "Slow-burning synths for empty roads", art(0xFF1E1B4B, 0xFF8B7CFF, 0xFFFF6B9A), tracks.filterIndexed { i, _ -> i % 2 == 0 }),
        Playlist("pl-focus", "Deep Focus", "Long tracks, no surprises", art(0xFF0F2027, 0xFF4CA1AF), tracks.take(5)),
        Playlist("pl-sun", "Sunday Gold", "Warm, bright, unhurried", art(0xFFF5C451, 0xFFFF6B9A), tracks.takeLast(5)),
    )

    val demoLyricsLrc: String = """
        [ti:Starlit Avenue]
        [00:04.00]<00:04.00>Streetlights <00:04.80>hum <00:05.30>a <00:05.60>quiet <00:06.20>tune
        [00:07.60]<00:07.60>Paper <00:08.10>moons <00:08.70>above <00:09.30>the <00:09.60>roofs
        [00:11.20]<00:11.20>Every <00:11.80>window <00:12.50>keeps <00:13.00>a <00:13.30>spark
        [00:14.80]<00:14.80>Sitara, <00:15.80>light <00:16.30>the <00:16.60>dark
        [00:18.60]<00:18.60>Hold <00:19.10>the <00:19.40>chorus <00:20.10>in <00:20.40>your <00:20.80>hands
        [00:22.20]<00:22.20>Fold <00:22.70>the <00:23.00>static <00:23.70>into <00:24.20>plans
        [00:25.80]<00:25.80>We <00:26.20>were <00:26.50>never <00:27.10>out <00:27.50>of <00:27.80>time
        [00:29.40]<00:29.40>Just <00:29.90>a <00:30.20>little <00:30.80>out <00:31.20>of <00:31.50>line
        [00:33.00]<00:33.00>Sitara, <00:34.00>stay, <00:34.80>stay <00:35.60>a <00:35.90>while
        [00:37.40]<00:37.40>Turn <00:37.90>the <00:38.20>whole <00:38.70>night <00:39.20>into <00:39.70>a <00:40.00>smile
    """.trimIndent()

    fun demoStreamUrl(index: Int): String = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-${(index % 16) + 1}.mp3"
}
