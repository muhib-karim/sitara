package app.sitara.music.core.model

import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val art0 = Artwork(listOf(0))
private fun track(id: String, title: String = "Song $id", artist: String = "Artist", album: String = "Album", durationMs: Long = 180_000, artwork: Artwork = art0, artistId: String? = null) = Track(id, title, artist, album, durationMs, artwork, artistId = artistId)

class AudioQualityTest {
    @Test fun `auto streams high on wi-fi and normal on mobile data`() { val s = SitaraSettings(); assertEquals(AudioQuality.AUTO, s.wifiQuality); assertEquals(AudioQuality.AUTO, s.mobileQuality); assertEquals(AudioQuality.HIGH, streamQuality(s, onWifi = true)); assertEquals(AudioQuality.NORMAL, streamQuality(s, onWifi = false)) }
    @Test fun `each network uses its own setting`() { val s = SitaraSettings(wifiQuality = AudioQuality.NORMAL, mobileQuality = AudioQuality.DATA_SAVER); assertEquals(AudioQuality.NORMAL, streamQuality(s, onWifi = true)); assertEquals(AudioQuality.DATA_SAVER, streamQuality(s, onWifi = false)); assertEquals(AudioQuality.HIGH, streamQuality(SitaraSettings(mobileQuality = AudioQuality.HIGH), onWifi = false)) }
    @Test fun `the readout names the codec and bitrate, and nothing when either is unknown`() { assertEquals("Opus · 160 kbps", StreamFormat("Opus", 160).label); assertEquals(null, StreamFormat(null, 160).label); assertEquals(null, StreamFormat("AAC", 0).label) }
}

class DownloadCapTest {
    private fun download(id: String, bytes: Long, startedAt: Long, state: DownloadState = DownloadState.DOWNLOADED) = SongDownload(track(id), state, if (state == DownloadState.DOWNLOADED) 100 else 50, bytes, startedAt)

    @Test fun `off keeps everything`() { val plan = evictionPlan(listOf(download("a", 40, 1), download("b", 40, 2), download("c", 40, 3)), DownloadCap.OFF.bytes); assertTrue(plan.isNoop); assertEquals(120, plan.usedBytes) }
    @Test fun `oldest downloads are removed until under the cap`() { val plan = evictionPlan(listOf(download("new", 40, 30), download("old", 40, 10), download("middle", 40, 20)), 100); assertEquals(listOf("old"), plan.removeIds); assertEquals(40, plan.removeBytes); assertEquals(120, plan.usedBytes) }
    @Test fun `the song playing now is kept`() { val plan = evictionPlan(listOf(download("old", 40, 10), download("playing", 40, 20), download("new", 40, 30)), 40, protectedTrackId = "playing"); assertEquals(listOf("old", "new"), plan.removeIds); assertFalse("playing" in plan.removeIds) }
    @Test fun `downloads still on their way are ignored`() { val plan = evictionPlan(listOf(download("done", 80, 10), download("partial", 100, 20, DownloadState.DOWNLOADING), download("waiting", 100, 30, DownloadState.WAITING_FOR_WIFI), download("failed", 100, 40, DownloadState.FAILED)), 80); assertTrue(plan.isNoop); assertEquals(80, plan.usedBytes) }
    @Test fun `fitting under the cap is a no-op`() { val downloads = listOf(download("a", 40, 1), download("b", 40, 2)); assertTrue(evictionPlan(downloads, 80).isNoop); assertTrue(evictionPlan(downloads, 1_000).isNoop) }
    @Test fun `a download of unknown size is never evicted`() { val plan = evictionPlan(listOf(download("unknown", 0, 1), download("known", 80, 2)), 40); assertEquals(listOf("known"), plan.removeIds); assertFalse("unknown" in plan.removeIds) }
    @Test fun `a zero or negative cap is treated as off`() { val downloads = listOf(download("a", 40, 1), download("b", 40, 2)); assertTrue(evictionPlan(downloads, 0).isNoop); assertTrue(evictionPlan(downloads, -1).isNoop) }
}

class DownloadsTest {
    private val songs = (1..4).map { track("id$it") }

    @Test fun `download all skips songs already downloaded or on their way`() = assertEquals(listOf(songs[3]), songs.toDownload(mapOf("id1" to DownloadState.DOWNLOADED, "id2" to DownloadState.DOWNLOADING, "id3" to DownloadState.WAITING_FOR_WIFI)))
    @Test fun `a failed download is tried again`() = assertEquals(listOf(songs[0]), songs.take(1).toDownload(mapOf("id1" to DownloadState.FAILED)))
    @Test fun `a song listed twice downloads once`() = assertEquals(listOf(songs[0], songs[1]), listOf(songs[0], songs[1], songs[0]).toDownload(emptyMap()))
}

class EqualiserSettingsTest {
    @Test fun `ten bands an octave apart from 31 Hz to 16 kHz`() = assertEquals(listOf(31.25, 62.5, 125.0, 250.0, 500.0, 1_000.0, 2_000.0, 4_000.0, 8_000.0, 16_000.0), EqualiserSettings.BAND_CENTRES_HZ)
    @Test fun `starts off and flat`() { assertTrue(EqualiserSettings().isFlat); assertEquals(EqualiserPreset.FLAT, EqualiserSettings().preset) }
    @Test fun `every preset adds no level and is told apart by its bands`() { EqualiserPreset.entries.forEach { preset -> val settings = EqualiserSettings().withPreset(preset); assertTrue(settings.enabled); assertEquals(preset.bandsDb, settings.bandsDb); assertEquals(-maxOf(0, preset.bandsDb.max()), settings.preampDb, "$preset preamp cancels its largest boost"); assertEquals(preset, settings.preset) }; assertEquals(EqualiserPreset.entries.size, EqualiserPreset.entries.map { it.bandsDb }.toSet().size) }
    @Test fun `moving a band or the preamp turns the equaliser on and leaves the preset`() { val bass = EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST); val custom = bass.copy(enabled = false).withBand(4, 3); assertTrue(custom.enabled); assertEquals(3, custom.bandsDb[4]); assertNull(custom.preset); assertTrue(EqualiserSettings().withPreamp(-4).enabled); assertNull(bass.withPreamp(0).preset) }
    @Test fun `gains stay within 12 dB`() { assertEquals(12, EqualiserSettings().withBand(0, 20).bandsDb[0]); assertEquals(-12, EqualiserSettings().withPreamp(-30).preampDb); assertThrows(IllegalArgumentException::class.java) { EqualiserSettings(bandsDb = List(10) { 13 }) }; assertThrows(IllegalArgumentException::class.java) { EqualiserSettings(bandsDb = List(9) { 0 }) } }
    @Test fun `reset flattens the bands, preamp, and spatial controls while leaving the switch alone`() = assertEquals(EqualiserSettings(enabled = true), EqualiserSettings().withPreset(EqualiserPreset.ROCK).withSpatialWidth(0.6f).withBassWarmth(0.4f).reset())
    @Test fun `spatial width and warmth enable processing and clamp to unit interval`() { val wide = EqualiserSettings().withSpatialWidth(1.5f).withBassWarmth(-0.2f); assertTrue(wide.enabled); assertTrue(!wide.isFlat); assertEquals(1f, wide.spatialWidth); assertEquals(0f, wide.bassWarmth) }
    @Test fun `the built-in and the device's equaliser never shape the sound together`() { for (useSystem in listOf(false, true)) for (available in listOf(false, true)) for (preset in EqualiserPreset.entries) { val settings = EqualiserSettings(useSystem = useSystem).withPreset(preset); val system = settings.systemActive(available); val builtIn = !settings.builtIn(available).isFlat; assertTrue(!(system && builtIn), "$useSystem, $available, $preset"); assertEquals(useSystem && available, system); assertEquals(!system && preset != EqualiserPreset.FLAT, builtIn) } }
}

class ListeningStatsTest {
    private val berlin = ZoneId.of("Europe/Berlin"); private val newYork = ZoneId.of("America/New_York")
    private fun ms(zone: ZoneId, y: Int, m: Int, d: Int, h: Int = 0, min: Int = 0) = ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()
    private val now = ms(berlin, 2026, 4, 1, 0, 30)
    private fun song(id: String, artist: String = "Artist $id", artistId: String? = "UC$id", album: String = "Album $id") = track(id, artist = artist, album = album, durationMs = 200_000, artwork = Artwork(listOf(id.hashCode()), "https://example.org/$id.jpg"), artistId = artistId)
    private fun total(track: Track, plays: Int, minutes: Int, last: Long = 0) = SongTotal(track, plays, minutes * 60_000L, last)

    @Test fun `this week starts at local midnight of the first day of the week`() { assertEquals(ms(berlin, 2026, 3, 30), StatsRange.WEEK.startMs(now, berlin, DayOfWeek.MONDAY)); assertEquals(ms(berlin, 2026, 3, 29), StatsRange.WEEK.startMs(now, berlin, DayOfWeek.SUNDAY)); assertEquals(ms(newYork, 2026, 3, 29), StatsRange.WEEK.startMs(now, newYork, DayOfWeek.SUNDAY)) }
    @Test fun `a week that crosses a clock change still starts at local midnight`() = assertEquals(ms(berlin, 2026, 3, 23), StatsRange.WEEK.startMs(ms(berlin, 2026, 3, 29, 12), berlin, DayOfWeek.MONDAY))
    @Test fun `this month and this year follow the phone's time zone`() { assertEquals(ms(berlin, 2026, 4, 1), StatsRange.MONTH.startMs(now, berlin, DayOfWeek.MONDAY)); assertEquals(ms(newYork, 2026, 3, 1), StatsRange.MONTH.startMs(now, newYork, DayOfWeek.MONDAY), "the same moment is still March in New York"); assertEquals(ms(berlin, 2026, 1, 1), StatsRange.YEAR.startMs(now, berlin, DayOfWeek.MONDAY)); assertEquals(0L, StatsRange.ALL_TIME.startMs(now, berlin, DayOfWeek.MONDAY)) }
    @Test fun `totals add up every song's plays and time heard`() { val stats = ListeningStats.of(listOf(total(song("a"), 3, 10), total(song("b"), 2, 7)), emptyList(), berlin); assertEquals(5, stats.plays); assertEquals(17 * 60_000L, stats.listenedMs) }
    @Test fun `top songs go by plays, then time heard, then the latest play`() = assertEquals(listOf("b", "c", "d", "a"), ListeningStats.of(listOf(total(song("a"), 4, 10), total(song("b"), 5, 9), total(song("c"), 4, 12), total(song("d"), 4, 10, last = 99)), emptyList(), berlin).topSongs.map { it.track.id })
    @Test fun `only the top songs are kept`() { val stats = ListeningStats.of((1..30).map { total(song("s$it"), it, it) }, emptyList(), berlin); assertEquals(ListeningStats.TOP_SONGS, stats.topSongs.size); assertEquals("s30", stats.topSongs.first().track.id) }
    @Test fun `an artist adds up their songs and shows their top song's cover`() { val hit = song("hit", artist = "Asha", artistId = "UCasha"); val stats = ListeningStats.of(listOf(total(song("cut", artist = "Asha", artistId = "UCasha"), 2, 5), total(hit, 3, 6), total(song("other", artist = "Ravi", artistId = "UCravi"), 4, 8)), emptyList(), berlin); assertEquals(listOf("Asha", "Ravi"), stats.topArtists.map { it.name }); val asha = stats.topArtists.first(); assertEquals(5, asha.plays); assertEquals(11 * 60_000L, asha.listenedMs); assertEquals("UCasha", asha.artistId); assertEquals(hit.artwork, asha.artwork) }
    @Test fun `artists without a catalogue id are told apart by name`() = assertEquals(listOf(ArtistTotal("Local", null, song("a").artwork, 2, 120_000)), ListeningStats.of(listOf(total(song("a", artist = "Local", artistId = null), 1, 1), total(song("b", artist = "Local", artistId = null), 1, 1)), emptyList(), berlin).topArtists)
    @Test fun `albums group by title and artist and skip songs without one`() { val two = song("two", artist = "Asha", album = "Monsoon"); assertEquals(listOf(AlbumTotal("Monsoon", "Asha", two.artwork, 3, 7 * 60_000L)), ListeningStats.of(listOf(total(song("one", artist = "Asha", album = "Monsoon"), 1, 3), total(two, 2, 4), total(song("single", artist = "Asha", album = ""), 9, 30)), emptyList(), berlin).topAlbums) }
    @Test fun `time heard is charted by the local hour each play started`() { val listens = listOf(TimedListen(ms(berlin, 2026, 3, 30, 7, 59), 60_000), TimedListen(ms(berlin, 2026, 3, 31, 7, 5), 30_000), TimedListen(ms(berlin, 2026, 3, 31, 23, 40), 45_000)); val byHour = ListeningStats.of(emptyList(), listens, berlin).listenedByHour; assertEquals(24, byHour.size); assertEquals(90_000L, byHour[7]); assertEquals(45_000L, byHour[23]); assertEquals(90_000L, ListeningStats.of(emptyList(), listens, newYork).listenedByHour[1], "New York sees the same plays six hours earlier") }
    @Test fun `no plays is empty`() { val stats = ListeningStats.of(emptyList(), emptyList(), berlin); assertTrue(stats.isEmpty); assertEquals(List(24) { 0L }, stats.listenedByHour); assertEquals(null, stats.peakHour) }
    @Test fun `the peak hour is the one with the most time heard, the earlier on a tie`() {
        fun at(vararg hours: Int) = ListeningStats.of(emptyList(), hours.map { TimedListen(ms(berlin, 2026, 3, 31, it), 60_000) }, berlin).peakHour
        assertEquals(9, at(21, 9)); assertEquals(21, at(9, 21, 21))
    }
}

class LocalSongsTest {
    private val uri = "content://media/external/audio/media/42"; private val local = track(localTrackId(uri), "Song"); private val streamed = track("x7kGuhlXmFI", "Song")
    private fun song(n: Int, title: String, artist: String, album: String, path: String = "Music/$title.mp3", trackNo: Int? = null, added: Long = n.toLong(), art: String? = null) = LocalSong(track(localTrackId("content://media/external/audio/media/$n"), title, artist, album, 0, Artwork(listOf(if (added == 0L) 0 else n), art)), null, path, trackNo, added)

    @Test fun `a song on the phone carries the uri it plays from`() { assertTrue(local.isLocal); assertEquals(uri, local.localUri) }
    @Test fun `a streamed song has no uri on the phone`() { assertFalse(streamed.isLocal); assertNull(streamed.localUri) }
    @Test fun `songs on the phone are never downloaded`() = assertEquals(listOf(streamed), listOf(local, streamed).toDownload(emptyMap()))
    @Test fun `only content uris make a local id`() = assertNull(track("local:file:///sdcard/a.mp3", "Song", durationMs = 0).localUri)
    @Test fun `search finds songs on the phone by title, artist or album, whatever the case`() { val songs = listOf(song(1, "Saffron Morning", "Tara Lane", "Orbit", added = 0), song(2, "Night Bus", "Kesar", "City Lights", added = 0), song(3, "Orbit Theme", "Mira", "Singles", added = 0)); assertEquals(listOf(songs[0].track, songs[2].track), songs.matching("orbit")); assertEquals(listOf(songs[1].track), songs.matching("  KESAR ")); assertEquals(emptyList<Track>(), songs.matching(" ")) }
    @Test fun `albums gather their songs in track order, named by their artist or as various artists`() { val albums = listOf(song(1, "Second Light", "Tara Lane", "Orbit", "Music/Orbit/02.mp3", 2, 9), song(2, "Night Bus", "Kesar", "City", "Music/City/01.mp3", 1), song(3, "Saffron Morning", "Tara Lane", "orbit", "Music/Orbit/01.mp3", 1, art = "file:///c.img"), song(4, "Guest Verse", "Mira", "City", "Music/City/02.mp3", 2)).albums(); assertEquals(listOf("Orbit", "City"), albums.map { it.title }); assertEquals(listOf("Saffron Morning", "Second Light"), albums[0].songs.map { it.title }); assertEquals(listOf("Tara Lane", "Various artists"), albums.map { it.subtitle }); assertEquals("file:///c.img", albums[0].artwork.imageUrl) }
    @Test fun `an album's songs without track numbers follow the numbered ones by title`() = assertEquals(listOf("Z", "A", "B"), listOf(song(1, "B", "A", "X", "p/b"), song(2, "Z", "A", "X", "p/z", 1), song(3, "A", "A", "X", "p/a")).albums().single().songs.map { it.title })
    @Test fun `artists gather their songs and count them`() { val artists = listOf(song(1, "One", "Kesar", "X", "p/1", added = 9), song(2, "Two", "kesar", "Y", "p/2"), song(3, "Three", "Mira", "X", "p/3")).artists(); assertEquals(listOf("Kesar", "Mira"), artists.map { it.title }); assertEquals(listOf("2 songs", "1 song"), artists.map { it.subtitle }) }
    @Test fun `folders are where the files sit, named by their last folder`() { val folders = listOf(song(1, "One", "A", "X", "Music/Orbit/01.mp3", added = 9), song(2, "Two", "A", "X", "Music/Orbit/02.mp3"), song(3, "Loose", "A", "X", "voice.mp3")).folders(); assertEquals(listOf("Orbit", "Phone storage"), folders.map { it.title }); assertEquals(listOf("Music/Orbit", "Phone storage"), folders.map { it.key }); assertEquals(2, folders[0].songs.size) }
    @Test fun `groups come with the newest addition first, as their songs were added`() = assertEquals(listOf("New album", "Old album"), listOf(song(1, "Old", "A", "Old album", "a/1", added = 1), song(2, "New", "B", "New album", "b/2", added = 9)).albums().map { it.title })
}

class NovaModelsTest {
    @Test fun `loop range validates bounds and rejects empty or negative ranges`() { val loop = LoopRange(1_500L, 4_500L); assertEquals(1_500L, loop.startMs); assertEquals(4_500L, loop.endMs); assertThrows(IllegalArgumentException::class.java) { LoopRange(-1L, 1_000L) }; assertThrows(IllegalArgumentException::class.java) { LoopRange(500L, 500L) }; assertThrows(IllegalArgumentException::class.java) { LoopRange(900L, 400L) } }
    @Test fun `harmonic compatibility follows camelot wheel rules including wrap around`() { assertEquals("Perfect Match", harmonicCompatibility("8A", "8a")); assertEquals("Energy Boost", harmonicCompatibility("8A", "9A")); assertEquals("Energy Boost", harmonicCompatibility("12A", "1A")); assertEquals("Energy Boost", harmonicCompatibility("1B", "12B")); assertEquals("Relative Key", harmonicCompatibility("8A", "8B")); assertEquals("Smooth Blend", harmonicCompatibility("8A", "3B")); assertEquals("Smooth Blend", harmonicCompatibility("invalid", "8A")) }
    @Test fun `nova enums and settings defaults preserve backwards compatibility`() { val d = SitaraSettings(); assertEquals(SurfaceMaterial.LIQUID_GLASS, d.surfaceMaterial); assertEquals(0.75f, d.ambientIntensity); assertEquals(0f, d.vocalCut); assertEquals(CrossfeedMode.OFF, d.crossfeed); assertEquals(listOf("Off", "Natural", "Studio Monitor", "Open-Back"), CrossfeedMode.entries.map { it.label }); assertEquals(listOf("Liquid Glass", "Studio Minimal", "Pure OLED"), SurfaceMaterial.entries.map { it.label }) }
}

class PlaybackTuningTest {
    @Test fun `speed snaps to five hundredths and stays between half and double`() { assertEquals(1.25f, PlaybackTuning().withSpeed(1.26f).speed); assertEquals(1.3f, PlaybackTuning().withSpeed(1.31f).speed); assertEquals(0.5f, PlaybackTuning().withSpeed(0.1f).speed); assertEquals(2f, PlaybackTuning().withSpeed(3f).speed) }
    @Test fun `pitch moves in semitones, independently of speed`() { val tuning = PlaybackTuning(speed = 1.5f).withSemitones(12 + 3); assertEquals(PlaybackTuning.MAX_SEMITONES, tuning.semitones); assertEquals(1.5f, tuning.speed); assertEquals(1f, PlaybackTuning(speed = 2f).pitch); assertEquals(0.7071068f, PlaybackTuning(semitones = -6).pitch, 1e-6f, "half an octave down"); assertEquals(1.059463f, PlaybackTuning(semitones = 1).pitch, 1e-6f) }
    @Test fun `only normal speed and pitch count as the default`() { assertTrue(PlaybackTuning().isDefault); assertFalse(PlaybackTuning(semitones = -1).isDefault); assertFalse(PlaybackTuning(speed = 0.95f).isDefault) }
    @Test fun `out of range values are rejected`() { assertThrows(IllegalArgumentException::class.java) { PlaybackTuning(speed = 2.5f) }; assertThrows(IllegalArgumentException::class.java) { PlaybackTuning(semitones = 7) } }
}

class ScrobbleTest {
    private val song = track("t1", "Paper Lanterns", "Orchid Lane", "", 200_000); private val heard = Listen(song, 1_000, 100_000)
    private val listenBrainz = ScrobbleAccount(ScrobbleService.LISTENBRAINZ, "orchid"); private val lastFm = ScrobbleAccount(ScrobbleService.LASTFM, "orchid", libraryOnly = true)

    @Test fun `a song scrobbles once half of it is heard`() { assertFalse(scrobbleCounts(durationMs = 200_000, heardMs = 99_999)); assertTrue(scrobbleCounts(durationMs = 200_000, heardMs = 100_000)) }
    @Test fun `a long song scrobbles after four minutes, however long it is`() { assertFalse(scrobbleCounts(durationMs = 20 * 60_000, heardMs = 239_999)); assertTrue(scrobbleCounts(durationMs = 20 * 60_000, heardMs = 240_000)) }
    @Test fun `a song of 30 seconds or less never scrobbles`() { assertFalse(scrobbleCounts(durationMs = 30_000, heardMs = 30_000)); assertTrue(scrobbleCounts(durationMs = 30_001, heardMs = 15_001)) }
    @Test fun `a song of unknown length never scrobbles`() = assertFalse(scrobbleCounts(durationMs = 0, heardMs = 600_000))
    @Test fun `a scrobble keeps the play's song and start`() = assertEquals(Scrobble("x7kGuhlXmFI", "Paper Lanterns", "Orchid Lane", "Harbour Lights", 214_000, startedAtMs = 1_700_000_000_000), Listen(track("x7kGuhlXmFI", "Paper Lanterns", "Orchid Lane", "Harbour Lights", 214_000), 1_700_000_000_000, 120_000).toScrobble())
    @Test fun `a play that counts goes to every connected service`() = assertEquals(setOf(ScrobbleService.LISTENBRAINZ, ScrobbleService.LASTFM), scrobbleTargets(heard, listOf(listenBrainz, lastFm), paused = false, inLibrary = true))
    @Test fun `a service set to library songs only skips songs outside the library`() = assertEquals(setOf(ScrobbleService.LISTENBRAINZ), scrobbleTargets(heard, listOf(listenBrainz, lastFm), paused = false, inLibrary = false))
    @Test fun `a service waiting for a new sign-in still collects plays`() = assertEquals(setOf(ScrobbleService.LISTENBRAINZ), scrobbleTargets(heard, listOf(listenBrainz.copy(signInNeeded = true)), paused = false, inLibrary = false))
    @Test fun `nothing is scrobbled while paused, or before the play counts`() { assertEquals(emptySet<ScrobbleService>(), scrobbleTargets(heard, listOf(listenBrainz), paused = true, inLibrary = true)); assertEquals(emptySet<ScrobbleService>(), scrobbleTargets(heard.copy(listenedMs = 99_000), listOf(listenBrainz), paused = false, inLibrary = true)) }
}

class ShareLinksTest {
    @Test fun `songs, albums, playlists and artists share their YouTube Music links`() {
        assertEquals("https://music.youtube.com/watch?v=x7kGuhlXmFI", track("x7kGuhlXmFI", "Niye Jabe Ki", "Xefer", "", 200_000).shareTarget()?.link); assertEquals("https://music.youtube.com/playlist?list=OLAK5uy_abc", Album("OLAK5uy_abc", "Album", "Artist", 2024, art0, emptyList()).shareTarget()?.link)
        assertEquals("https://music.youtube.com/playlist?list=PL123", Playlist("VLPL123", "Road trip", "", art0, emptyList(), curator = "Sam").shareTarget().link); assertEquals("Sam", Playlist("PL123", "Road trip", "", art0, emptyList(), curator = "Sam").shareTarget().subtitle); assertEquals("https://music.youtube.com/channel/UC1", Artist("UC1", "Orchid Lane", art0).shareTarget().link)
    }
    @Test fun `songs and albums on the phone have no link to share`() { val local = track(localTrackId("content://media/external/audio/media/7"), "Field recording", "Unknown artist", "", 1_000); assertNull(local.shareTarget()); assertNull(Album("local-album", "Phone album", "Me", null, art0, listOf(local)).shareTarget()) }
}

class SonicDnaTest {
    @Test fun `empty listening stats produce fresh canvas archetype`() { val dna = computeSonicDna(ListeningStats(0, 0L, emptyList(), emptyList(), emptyList(), List(24) { 0L })); assertEquals("Fresh Canvas", dna.archetype); assertEquals("Uncharted", dna.chronotype); assertEquals("Studio Flat", dna.soundSignature); assertEquals(0, dna.diversityScore) }
    @Test fun `late night studio flat listener becomes midnight audiophile`() { val stats = ListeningStats(10, 2_000_000L, listOf(SongTotal(track("1", artist = "Artist A", durationMs = 200_000L), 10, 2_000_000L, 1_000L)), listOf(ArtistTotal("Artist A", "a1", art0, 10, 2_000_000L)), emptyList(), MutableList(24) { 0L }.apply { set(23, 3_600_000L) }); val dna = computeSonicDna(stats, EqualiserSettings(enabled = false)); assertEquals("Midnight Audiophile", dna.archetype); assertEquals("Night Owl", dna.chronotype); assertEquals("11 PM", dna.peakHourLabel); assertEquals(100, dna.topArtistSharePct) }
    @Test fun `bass boosted eq identifies bass architect and spatial stage identifies soundstage voyager`() { val stats = ListeningStats(18, 3_600_000L, (1..6).map { SongTotal(track("$it", artist = "Artist $it", durationMs = 200_000L), 3, 600_000L, 1_000L) }, (1..5).map { ArtistTotal("Artist $it", "a$it", art0, 3, 600_000L) }, emptyList(), MutableList(24) { 0L }.apply { set(14, 1_800_000L) }); val bassDna = computeSonicDna(stats, EqualiserSettings().withPreset(EqualiserPreset.BASS_BOOST)); assertEquals("Bass Architect", bassDna.archetype); assertEquals("Bass-Sculpted", bassDna.soundSignature); val spatialDna = computeSonicDna(stats, EqualiserSettings().withSpatialWidth(0.6f)); assertEquals("Soundstage Voyager", spatialDna.archetype); assertEquals("Spatial Stage", spatialDna.soundSignature); assertTrue(spatialDna.diversityScore >= 70) }
}

class V5ModelsTest {
    @Test fun `every AutoEqProfile converts cleanly to valid EqualiserSettings`() { assertEquals(8, AutoEqProfile.entries.size); AutoEqProfile.entries.forEach { profile -> assertEquals(EqualiserSettings.BAND_COUNT, profile.bandsDb.size); assertTrue(profile.bandsDb.all { it in -EqualiserSettings.MAX_GAIN_DB..EqualiserSettings.MAX_GAIN_DB }); assertTrue(profile.preampDb in -EqualiserSettings.MAX_GAIN_DB..EqualiserSettings.MAX_GAIN_DB); val eq = profile.toEqualiserSettings(EqualiserSettings(spatialWidth = 0.4f, bassWarmth = 0.25f)); assertTrue(eq.enabled); assertEquals(profile.bandsDb, eq.bandsDb); assertEquals(profile.preampDb, eq.preampDb); assertEquals(0.4f, eq.spatialWidth); assertEquals(0.25f, eq.bassWarmth) } }
    @Test fun `AudioOutputRoute and AudioSignalPath preserve defaults and route metadata`() { assertEquals(listOf("USB DAC", "Wired Headphones", "Bluetooth LDAC", "Bluetooth aptX", "Bluetooth AAC", "Built-in Speaker"), AudioOutputRoute.entries.map { it.label }); val defaultPath = AudioSignalPath(nodes = emptyList(), verdict = BitExactVerdict.PURE_PASSTHROUGH, verdictReason = "Pure"); assertNull(defaultPath.outputRoute); assertFalse(defaultPath.bitExactHardware); val usbPath = defaultPath.copy(outputRoute = AudioOutputRoute.USB_DAC, bitExactHardware = true); assertEquals(AudioOutputRoute.USB_DAC, usbPath.outputRoute); assertTrue(usbPath.bitExactHardware) }
    @Test fun `SponsorCategory, SponsorSegment, PlayerArtStyle, and SitaraSettings v5 defaults`() { assertEquals(listOf("music_offtopic", "intro", "outro", "sponsor", "selfpromo", "interaction"), SponsorCategory.entries.map { it.apiName }); val seg = SponsorSegment(startMs = 1_200L, endMs = 14_800L, category = SponsorCategory.INTRO); assertEquals(1_200L, seg.startMs); assertEquals(14_800L, seg.endMs); assertEquals(SponsorCategory.INTRO, seg.category); assertEquals(listOf("Full-bleed", "Floating sleeve", "Vinyl turntable"), PlayerArtStyle.entries.map { it.label }); val defaults = SitaraSettings(); assertTrue(defaults.sponsorBlockEnabled); assertEquals(PlayerArtStyle.FULL_BLEED, defaults.playerArtStyle); assertNull(defaults.autoEqProfile) }
}
