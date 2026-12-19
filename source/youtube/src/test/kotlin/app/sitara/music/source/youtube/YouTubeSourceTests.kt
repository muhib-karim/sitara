package app.sitara.music.source.youtube

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.HomePage
import app.sitara.music.core.model.LyricsSong
import app.sitara.music.core.model.Mood
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShelfLayout
import app.sitara.music.core.model.ShelfLink
import app.sitara.music.core.model.SponsorCategory
import app.sitara.music.core.model.SponsorSegment
import app.sitara.music.core.model.Track
import app.sitara.music.source.lyrics.LyricsCache
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.io.IOException
import java.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.schabi.newpipe.extractor.Image
import org.schabi.newpipe.extractor.Image.ResolutionLevel
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.channel.ChannelInfo
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.AudioTrackType
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType

private const val YT_CH_ID = "UCabcdefghijklmnopqrstuv"
private const val YT_CH_URL = "https://www.youtube.com/channel/$YT_CH_ID"
private const val YT_VID_URL = "https://www.youtube.com/watch?v="
private const val YTM_VID_URL = "https://music.youtube.com/watch?v="

private fun ytStreamItem(url: String, title: String = "Song", artist: String? = "Xefer", artistUrl: String? = YT_CH_URL, seconds: Long = 200, type: StreamType = StreamType.VIDEO_STREAM, thumbnails: List<Image> = emptyList()) =
    StreamInfoItem(0, url, title, type).apply { uploaderName = artist; uploaderUrl = artistUrl; duration = seconds; setThumbnails(thumbnails) }

private fun ytJsonRes(path: String): JsonObject = JsonParser.`object`().from(ArtistMappingTest::class.java.getResourceAsStream(path))
private fun ytMockClient(handler: (okhttp3.Request) -> Response): OkHttpClient = OkHttpClient.Builder().addInterceptor { chain -> handler(chain.request()) }.build()
private fun ytJsonResponse(req: okhttp3.Request, code: Int, body: String): Response =
    Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(code).message("status $code").header("Content-Type", "application/json; charset=utf-8").body(body.toResponseBody()).build()

private class InMemoryLyricsCache : LyricsCache {
    val entries = mutableMapOf<String, CachedLyrics>()
    override suspend fun get(trackId: String) = entries[trackId]
    override suspend fun put(trackId: String, lyrics: CachedLyrics) { entries[trackId] = lyrics }
}

/** Channel, release and song items are built by hand the way the extractor fills them for a YouTube Music artist. */
class ArtistMappingTest {
    private fun channel(name: String = "Xefer - Topic") = ChannelInfo(0, YT_CH_ID, YT_CH_URL, YT_CH_URL, name).apply {
        avatars = listOf(Image("https://yt3.googleusercontent.com/avatar=s88-c-k-c0x00ffffff-no-rj", 88, 88, ResolutionLevel.LOW), Image("https://yt3.googleusercontent.com/avatar=s176-c-k-c0x00ffffff-no-rj", 176, 176, ResolutionLevel.MEDIUM))
        banners = listOf(Image("https://yt3.googleusercontent.com/banner=w1060-fcrop64=1", 175, 1060, ResolutionLevel.MEDIUM), Image("https://yt3.googleusercontent.com/banner=w2560-fcrop64=1", 424, 2560, ResolutionLevel.HIGH))
    }
    private fun song(videoId: String, artistUrl: String? = YT_CH_URL, artist: String = "Xefer") = ytStreamItem("$YTM_VID_URL$videoId", "Song $videoId", artist, artistUrl)
    private fun release(listId: String, title: String = "Album $listId", uploader: String? = null) = PlaylistInfoItem(0, "https://www.youtube.com/playlist?list=$listId", title).apply {
        uploaderName = uploader; setThumbnails(listOf(Image("https://i.ytimg.com/vi/x/hqdefault.jpg?sqp=a", 270, 480, ResolutionLevel.MEDIUM)))
    }
    @Test fun `maps the channel to an artist without the topic suffix`() { val p = artistPage(channel(), emptyList(), emptyList()); assertEquals(YT_CH_ID, p.artist.id); assertEquals("Xefer", p.artist.name) }
    @Test fun `upgrades the avatar to a large size and keeps the widest banner`() {
        val p = artistPage(channel(), emptyList(), emptyList()); assertEquals("https://yt3.googleusercontent.com/avatar=s544-c-k-c0x00ffffff-no-rj", p.artist.artwork.imageUrl); assertEquals("https://yt3.googleusercontent.com/banner=w2560-fcrop64=1", p.bannerUrl)
    }
    @Test fun `a channel without images still has generated colours and no banner`() { val p = artistPage(ChannelInfo(0, YT_CH_ID, YT_CH_URL, YT_CH_URL, "Xefer"), emptyList(), emptyList()); assertNull(p.artist.artwork.imageUrl); assertNull(p.bannerUrl) }
    @Test fun `top songs keep only this artist's songs, once each, in search order`() {
        val p = artistPage(channel(), emptyList(), listOf(song("x7kGuhlXmFI"), song("aaaaaaaaaaa", artistUrl = "https://www.youtube.com/channel/UCzzzzzzzzzzzzzzzzzzzzzz", artist = "Someone else"), song("bbbbbbbbbbb"), song("x7kGuhlXmFI"), song("ccccccccccc", artistUrl = null)))
        assertEquals(listOf("x7kGuhlXmFI", "bbbbbbbbbbb"), p.topSongs.map { it.id }); assertEquals(YT_CH_ID, p.topSongs.first().artistId)
    }
    @Test fun `releases become albums with their playlist id and the artist as fallback uploader`() {
        val p = artistPage(channel(), listOf(release("OLAK5uy_one"), release("OLAK5uy_two", uploader = "Xefer & Friends"), release("OLAK5uy_one")), emptyList())
        assertEquals(listOf("OLAK5uy_one", "OLAK5uy_two"), p.releases.map { it.id }); assertEquals(listOf("Xefer", "Xefer & Friends"), p.releases.map { it.artist })
        assertEquals("Album OLAK5uy_one", p.releases.first().title); assertEquals(YT_CH_ID, p.releases.first().artistId); assertNull(p.releases.first().year); assertEquals("https://i.ytimg.com/vi/x/hqdefault.jpg?sqp=a", p.releases.first().artwork.imageUrl)
    }
    @Test fun `items that are not playlists or have no playlist id are not releases`() = assertEquals(emptyList<Any>(), artistPage(channel(), listOf(song("x7kGuhlXmFI"), PlaylistInfoItem(0, YT_CH_URL, "Not a playlist")), emptyList()).releases)
    @Test fun `reads channel and playlist ids from links`() {
        assertEquals(YT_CH_ID, channelIdFromUrl(YT_CH_URL)); assertNull(channelIdFromUrl("https://www.youtube.com/@xefer")); assertNull(channelIdFromUrl(null))
        assertEquals("OLAK5uy_abc-1", playlistIdFromUrl("https://music.youtube.com/playlist?list=OLAK5uy_abc-1&si=x")); assertNull(playlistIdFromUrl("${YT_VID_URL}x7kGuhlXmFI"))
    }
    @Test fun `only well-formed channel ids are accepted`() { assertTrue(isChannelId(YT_CH_ID)); assertFalse(isChannelId("UCshort")); assertFalse(isChannelId("../../etc/passwd")) }
}

class AudioStreamSelectionTest {
    private fun audio(url: String, format: MediaFormat?, kbps: Int, delivery: DeliveryMethod = DeliveryMethod.PROGRESSIVE_HTTP, trackType: AudioTrackType? = null): AudioStream =
        AudioStream.Builder().setId("itag").setContent(url, true).setMediaFormat(format).setDeliveryMethod(delivery).setAverageBitrate(kbps).setAudioTrackType(trackType).build()
    private val ladder = listOf(audio("https://a.example/139", MediaFormat.M4A, 48), audio("https://a.example/140", MediaFormat.M4A, 129), audio("https://a.example/249", MediaFormat.WEBMA_OPUS, 50), audio("https://a.example/250", MediaFormat.WEBMA_OPUS, 70), audio("https://a.example/251", MediaFormat.WEBMA_OPUS, 141))
    private fun format(url: String, mimeType: String, bitrate: Int): JsonObject = JsonObject.builder().value("url", url).value("mimeType", mimeType).value("averageBitrate", bitrate).done()
    @Test fun `picks the highest bitrate and reports its mime type, bitrate and expiry`() {
        val stream = selectAudioStream(listOf(audio("https://rr1.googlevideo.com/videoplayback?itag=140&expire=1760000000", MediaFormat.M4A, 129), audio("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000&ip=1", MediaFormat.WEBMA_OPUS, 141), audio("https://rr1.googlevideo.com/videoplayback?itag=250", MediaFormat.WEBMA_OPUS, 70)))!!
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000&ip=1", stream.url); assertEquals("audio/webm", stream.mimeType); assertEquals(141, stream.bitrateKbps); assertEquals(1_760_000_000_000L, stream.expiresAtMs)
    }
    @Test fun `opus wins a bitrate tie with m4a`() = assertEquals("https://a.example/opus", selectAudioStream(listOf(audio("https://a.example/m4a", MediaFormat.M4A, 128), audio("https://a.example/opus", MediaFormat.WEBMA_OPUS, 128)))!!.url)
    @Test fun `m4a is used when it is the best playable stream`() { val s = selectAudioStream(listOf(audio("https://a.example/m4a", MediaFormat.M4A, 129)))!!; assertEquals("audio/mp4", s.mimeType); assertNull(s.expiresAtMs) }
    @Test fun `skips plain http, manifests, unknown formats and dubbed tracks`() = assertEquals("https://a.example/original", selectAudioStream(listOf(audio("http://a.example/insecure", MediaFormat.WEBMA_OPUS, 320), audio("https://a.example/manifest.mpd", MediaFormat.M4A, 256, delivery = DeliveryMethod.DASH), audio("https://a.example/mp3", MediaFormat.MP3, 256), audio("https://a.example/unknown", null, 256), audio("https://a.example/dubbed", MediaFormat.WEBMA_OPUS, 200, trackType = AudioTrackType.DUBBED), audio("https://a.example/original", MediaFormat.WEBMA_OPUS, 130, trackType = AudioTrackType.ORIGINAL)))!!.url)
    @Test fun `falls back to a dubbed track when it is the only audio`() = assertEquals("https://a.example/dubbed", selectAudioStream(listOf(audio("https://a.example/dubbed", MediaFormat.M4A, 128, trackType = AudioTrackType.DUBBED)))!!.url)
    @Test fun `unknown bitrate is reported as zero and ranks last`() {
        val streams = listOf(audio("https://a.example/unknown", MediaFormat.WEBMA_OPUS, AudioStream.UNKNOWN_BITRATE), audio("https://a.example/known", MediaFormat.M4A, 48))
        assertEquals("https://a.example/known", selectAudioStream(streams)!!.url); assertEquals(0, selectAudioStream(streams.take(1))!!.bitrateKbps)
    }
    @Test fun `nothing playable gives null`() { assertNull(selectAudioStream(emptyList())); assertNull(selectAudioStream(listOf(audio("http://a.example/a", MediaFormat.M4A, 128)))) }
    @Test fun `a malformed expire parameter is ignored`() = assertNull(selectAudioStream(listOf(audio("https://a.example/a?expire=soon", MediaFormat.M4A, 128)))!!.expiresAtMs)
    @Test fun `high takes the highest bitrate, normal the highest up to 96 kbps, data saver the lowest`() { assertEquals("https://a.example/251", selectAudioStream(ladder, AudioQuality.HIGH)!!.url); assertEquals("https://a.example/250", selectAudioStream(ladder, AudioQuality.NORMAL)!!.url); assertEquals("https://a.example/139", selectAudioStream(ladder, AudioQuality.DATA_SAVER)!!.url) }
    @Test fun `normal takes the lowest stream when every one is above 96 kbps`() = assertEquals("https://a.example/140", selectAudioStream(listOf(ladder[1], ladder[4]), AudioQuality.NORMAL)!!.url)
    @Test fun `a stream of unknown bitrate is never taken to save data while others say theirs`() = assertEquals("https://a.example/250", selectAudioStream(listOf(audio("https://a.example/unknown", MediaFormat.WEBMA_OPUS, AudioStream.UNKNOWN_BITRATE), ladder[3]), AudioQuality.DATA_SAVER)!!.url)
    @Test fun `the codec is named for the readout`() { assertEquals("Opus", selectAudioStream(ladder, AudioQuality.HIGH)!!.codec); assertEquals("AAC", selectAudioStream(ladder.take(2), AudioQuality.HIGH)!!.codec) }
    @Test fun `player response formats are chosen by quality too, with their codec from the mime type`() {
        val formats = listOf(format("https://a.example/140", "audio/mp4; codecs=\"mp4a.40.2\"", 129_000), format("https://a.example/250", "audio/webm; codecs=\"opus\"", 70_000), format("https://a.example/251", "audio/webm; codecs=\"opus\"", 141_000))
        assertEquals("https://a.example/251", selectAudioFormat(formats, AudioQuality.HIGH)!!.url)
        val normal = selectAudioFormat(formats, AudioQuality.NORMAL)!!; assertEquals("https://a.example/250", normal.url); assertEquals("Opus", normal.codec); assertEquals(70, normal.bitrateKbps); assertEquals("AAC", selectAudioFormat(formats.take(1), AudioQuality.DATA_SAVER)!!.codec)
    }
}

class ClientStreamResolverTest {
    private val track = Track("gsZauX8gwxo", "expectations", "Artist", "", 200_000, Artwork(listOf(0)))
    private fun response(json: String): JsonObject = JsonParser.`object`().from(json)
    private fun resolver(json: String) = ClientStreamResolver("youtube-test", { AudioQuality.HIGH }) { response(json) }
    private fun format(itag: Int, mime: String, bitrate: Int, url: String? = "https://rr1.googlevideo.com/videoplayback?itag=$itag&expire=1760000000", extra: String = "") =
        """{"itag":$itag,"mimeType":"$mime","averageBitrate":$bitrate${url?.let { ",\"url\":\"$it\"" } ?: ",\"signatureCipher\":\"s=x\""}$extra}"""
    private fun ok(vararg formats: String) = """{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[${formats.joinToString(",")}]}}"""
    @Test fun `picks the highest-bitrate audio format with a direct url`() = runBlocking {
        val s = resolver(ok(format(18, "video/mp4; codecs=\\\"avc1.42001E\\\"", 500_000), format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 129_000), format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000), format(250, "audio/webm; codecs=\\\"opus\\\"", 70_000))).resolve(track)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=251&expire=1760000000", s.url); assertEquals("audio/webm", s.mimeType); assertEquals(141, s.bitrateKbps); assertEquals(1_760_000_000_000L, s.expiresAtMs)
    }
    @Test fun `skips formats that need a deciphered signature`() = runBlocking { assertEquals("audio/mp4", resolver(ok(format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000, url = null), format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 129_000))).resolve(track).mimeType) }
    @Test fun `prefers the original audio track over a dubbed one`() = runBlocking { assertEquals("https://a.example/original", resolver(ok(format(251, "audio/webm; codecs=\\\"opus\\\"", 160_000, url = "https://a.example/dubbed", extra = ",\"audioTrack\":{\"audioIsDefault\":false}"), format(250, "audio/webm; codecs=\\\"opus\\\"", 120_000, url = "https://a.example/original", extra = ",\"audioTrack\":{\"audioIsDefault\":true}"))).resolve(track).url) }
    @Test fun `opus wins a bitrate tie with m4a`() = runBlocking { assertEquals("https://a.example/opus", resolver(ok(format(140, "audio/mp4; codecs=\\\"mp4a.40.2\\\"", 128_000, url = "https://a.example/m4a"), format(251, "audio/webm; codecs=\\\"opus\\\"", 128_000, url = "https://a.example/opus"))).resolve(track).url) }
    @Test fun `a refused player response fails with its status and reason`() { val e = assertThrows<IOException> { runBlocking { resolver("""{"playabilityStatus":{"status":"UNPLAYABLE","reason":"This video is not available"}}""").resolve(track) } }; assertTrue("UNPLAYABLE" in e.message!! && "This video is not available" in e.message!!, e.message) }
    @Test fun `a response without a playable audio format fails`() { assertThrows<IOException> { runBlocking { resolver(ok(format(18, "video/mp4; codecs=\\\"avc1.42001E\\\"", 500_000), format(251, "audio/webm; codecs=\\\"opus\\\"", 141_000, url = "http://insecure.example/a"))).resolve(track) } } }
    @Test fun `rejects ids that are not YouTube video ids without a request`() { var asked = false; val r = ClientStreamResolver("youtube-test", { AudioQuality.HIGH }) { asked = true; response(ok()) }; assertThrows<IllegalArgumentException> { runBlocking { r.resolve(track.copy(id = "sample:1")) } }; assertEquals(false, asked) }
}

/** Playlist pages and music search items, built by hand the way the extractor fills them. */
class CollectionMappingTest {
    private val cover = listOf(Image("https://lh3.googleusercontent.com/album=w120-h120-l90-rj", 120, 120, ResolutionLevel.LOW))
    private fun item(videoId: String, seconds: Long = 200, artist: String = "Xefer - Topic") = ytStreamItem("$YT_VID_URL$videoId", "Song $videoId", artist, YT_CH_URL, seconds)
    @Test fun `an album page keeps the track order and durations and names the album on every track`() {
        val album = albumPage(id = "OLAK5uy_album", title = "Album - Niye Jabe Ki", uploaderName = "Xefer - Topic", uploaderUrl = YT_CH_URL, thumbnails = cover, items = listOf(item("x7kGuhlXmFI", 201), item("bbbbbbbbbbb", 185)))
        assertEquals("OLAK5uy_album", album.id); assertEquals("Niye Jabe Ki", album.title); assertEquals("Xefer", album.artist); assertEquals(YT_CH_ID, album.artistId); assertNull(album.year)
        assertEquals("https://lh3.googleusercontent.com/album=w544-h544-l90-rj", album.artwork.imageUrl); assertEquals(listOf("x7kGuhlXmFI", "bbbbbbbbbbb"), album.tracks.map { it.id }); assertEquals(listOf(201_000L, 185_000L), album.tracks.map { it.durationMs }); assertEquals(listOf("Niye Jabe Ki", "Niye Jabe Ki"), album.tracks.map { it.album })
    }
    @Test fun `an album without an uploader takes its artist from the tracks`() { val a = albumPage("OLAK5uy_album", "Niye Jabe Ki", uploaderName = null, uploaderUrl = null, thumbnails = cover, items = listOf(item("x7kGuhlXmFI"))); assertEquals("Xefer", a.artist); assertEquals(YT_CH_ID, a.artistId) }
    @Test fun `a playlist page drops repeated and unplayable entries and keeps its curator`() {
        val pl = playlistPage(id = "PLmix", title = "Late night", uploaderName = "Sitara fan", thumbnails = cover, items = listOf(item("x7kGuhlXmFI"), StreamInfoItem(0, "https://www.youtube.com/playlist?list=PL1", "Not a video", StreamType.VIDEO_STREAM), item("x7kGuhlXmFI"), item("bbbbbbbbbbb")))
        assertEquals("PLmix", pl.id); assertEquals("Late night", pl.title); assertEquals("Sitara fan", pl.curator); assertEquals(listOf("x7kGuhlXmFI", "bbbbbbbbbbb"), pl.tracks.map { it.id })
    }
    @Test fun `album search items become album previews linked to their artist`() {
        val r = musicResults("xefer", SearchFilter.ALBUMS, listOf(PlaylistInfoItem(0, "https://music.youtube.com/playlist?list=OLAK5uy_album", "Niye Jabe Ki").apply { uploaderName = "Xefer"; uploaderUrl = YT_CH_URL; setThumbnails(cover) }))
        assertEquals(listOf("OLAK5uy_album"), r.albums.map { it.id }); assertEquals(YT_CH_ID, r.albums.single().artistId); assertTrue(r.tracks.isEmpty() && r.artists.isEmpty() && r.playlists.isEmpty())
    }
    @Test fun `artist search items become artists keyed by channel id`() {
        val artist = ChannelInfoItem(0, YT_CH_URL, "Xefer").apply { setThumbnails(cover) }
        val r = musicResults("xefer", SearchFilter.ARTISTS, listOf(artist, ChannelInfoItem(0, "https://www.youtube.com/@someone", "Someone"), artist))
        assertEquals(listOf(YT_CH_ID), r.artists.map { it.id }); assertEquals("Xefer", r.artists.single().name)
    }
    @Test fun `playlist search items become playlist previews with their curator`() {
        val r = musicResults("night", SearchFilter.PLAYLISTS, listOf(PlaylistInfoItem(0, "https://music.youtube.com/playlist?list=PLmix", "Late night").apply { uploaderName = "Sitara fan" }))
        assertEquals(listOf("PLmix"), r.playlists.map { it.id }); assertEquals("Sitara fan", r.playlists.single().curator); assertTrue(r.playlists.single().tracks.isEmpty())
    }
    @Test fun `song searches keep songs only, once each`() { val r = musicResults("xefer", SearchFilter.SONGS, listOf(item("x7kGuhlXmFI"), PlaylistInfoItem(0, "https://music.youtube.com/playlist?list=OLAK5uy_album", "Niye Jabe Ki"), item("x7kGuhlXmFI"))); assertEquals(listOf("x7kGuhlXmFI"), r.tracks.map { it.id }); assertTrue(r.albums.isEmpty()) }
    @Test fun `every filter maps to a YouTube Music search filter`() = assertEquals(listOf("music_songs", "music_albums", "music_artists", "music_playlists"), SearchFilter.entries.map { it.extractorFilter })
}

/** YouTube Music search suggestions, Moods & genres and one genre's page, recorded signed out (GB, October 2026) and trimmed. */
class ExploreParsingTest {
    private fun response(name: String): JsonObject = ytJsonRes("/explore/$name.json")
    @Test fun `suggestions are the typed completions in order, without the songs and artists shown under them`() = assertEquals(listOf("lofi", "lofi girl", "lofi hip hop", "lofi study music", "lofi beats", "lofi music"), parseSuggestions(response("suggestions")))
    @Test fun `a response with no suggestions is an empty list`() = assertEquals(emptyList<String>(), parseSuggestions(JsonObject()))
    @Test fun `moods and genres come in their groups, each tile with its colour and the params of its page`() {
        val s = parseMoods(response("moods")); assertEquals(listOf("Moods & moments", "Genres"), s.map { it.title }); assertEquals(listOf("Chill", "Commute", "Energize", "Feel good"), s[0].moods.map { it.title }); assertEquals(Mood("Chill", 0xFFA4C5FF.toInt(), "ggMPOg1uX1JOQWZFeDByc2Jm"), s[0].moods[0])
    }
    @Test fun `a tile that opens anything but a mood or genre page is left out`() = assertEquals(listOf("African", "Arabic", "Blues", "Bollywood & Indian"), parseMoods(response("moods"))[1].moods.map { it.title })
    @Test fun `a genre page is shelves like Home's, songs as rows and playlists, videos and albums as cards`() {
        val page = parseHomePage(response("mood_page")); assertEquals(listOf("Songs", "Featured playlists", "Community playlists", "Music videos", "Albums"), page.shelves.map { it.title })
        assertEquals(ShelfLayout.SONG_ROWS, page.shelves[0].layout); assertEquals("I Lied to You", (page.shelves[0].items[1] as HomeItem.Song).track.title)
        assertEquals("RDCLAK5uy_m-qCrzwr92eguM1Hqshp9oBI1Uf4u7SxE", page.shelves[1].items.map { (it as HomeItem.PlaylistCard).playlist }.first().id)
        assertTrue(page.shelves[3].items.all { it is HomeItem.Song }); assertEquals("OLAK5uy_n50t3PKfaJqlxRlIUFfUuDt3tXZ3EPeeU", (page.shelves[4].items.first() as HomeItem.AlbumCard).album.id)
    }
}

/** YouTube Music Home responses recorded signed out (GB, October 2026) and trimmed; home_constructed.json builds artist, video, chart and mood shelves. */
class HomeFeedParsingTest {
    private fun page(name: String): HomePage = parseHomePage(ytJsonRes("/home/$name.json"))
    @Test fun `the first page has the mood chips, Quick picks as song rows and playlists as a carousel`() {
        val home = page("home_page"); assertEquals(listOf("Podcasts", "Sleep", "Relax", "Energize", "Workout", "Romance", "Sad", "Commute", "Feel good", "Party", "Focus"), home.chips.map { it.title })
        assertTrue(home.chips.none { it.selected }); assertTrue(home.chips.all { it.params.isNotEmpty() }); assertEquals(listOf("Quick picks", "Trending community playlists"), home.shelves.map { it.title }); assertTrue(home.continuation!!.startsWith("4qmFsgKhAhIMRkVtdXNpY19ob21l"))
    }
    @Test fun `a Quick picks row is a song with its artist, album and a full-size cover`() {
        val qp = page("home_page").shelves.first(); val s = (qp.items.first() as HomeItem.Song).track
        assertEquals(ShelfLayout.SONG_ROWS, qp.layout); assertEquals(8, qp.items.size); assertEquals("xukbqwRuN5w", s.id); assertEquals("Choosin' Texas", s.title)
        assertEquals("Ella Langley", s.artist); assertEquals("UCecnyZYofHiBVDJpx1XNYOQ", s.artistId); assertEquals("Dandelion", s.album); assertTrue(s.artwork.imageUrl!!.endsWith("=w544-h544-l90-rj")); assertNull(qp.more)
    }
    @Test fun `a playlist card opens the playlist without its VL browse prefix and shows the line under it`() {
        val shelf = page("home_page").shelves[1]; val pl = (shelf.items.first() as HomeItem.PlaylistCard).playlist
        assertEquals(ShelfLayout.CAROUSEL, shelf.layout); assertEquals("PLkpaQgbH2nStd0401Ul7-ffbGc-equxdB", pl.id); assertEquals("Throwback 2000s Hits", pl.title); assertEquals("Brando • 18M views", pl.curator); assertTrue(pl.tracks.isEmpty())
    }
    @Test fun `a continuation page brings more shelves and its own continuation, without chips`() {
        val more = page("home_continuation"); assertTrue(more.chips.isEmpty()); assertEquals(listOf("Throwbacks", "New & trending songs", "New releases"), more.shelves.map { it.title })
        assertEquals("RDCLAK5uy_lMzHW51iFg1Kx0d_2EHpzbOgCrwtu8cgI", more.shelves.first().items.first().id); assertTrue(more.continuation!!.startsWith("4qmFsgKhAhIMRkVtdXNp"))
    }
    @Test fun `an album card is the album's OLAK playlist, credited to its artists without the release type`() {
        val rel = page("home_continuation").shelves.last(); val a = rel.items.map { (it as HomeItem.AlbumCard).album }
        assertEquals("OLAK5uy_kioY0jae--XsahLl0CB9u4cxDr8k2_n1o", a[0].id); assertEquals("Unloveu", a[0].title); assertEquals("KATSEYE", a[0].artist)
        assertEquals("UCX9kfYB9t0tnd6DYUC2iuKg", a[0].artistId); assertEquals("Los Dareyes De La Sierra & Raúl Castro", a[2].artist); assertNull(rel.more)
    }
    @Test fun `the last page has no continuation and drops shelves of podcasts`() {
        val last = page("home_last_page"); val s = (last.shelves.single().items.first() as HomeItem.Song).track
        assertEquals(listOf("Trending songs for you"), last.shelves.map { it.title }); assertNull(last.continuation); assertEquals("Ai6LZlMCtNE", s.id); assertEquals("Horror Skunx", s.artist); assertEquals("The Aura Farmer", s.album)
    }
    @Test fun `a page filtered by a chip marks that chip selected`() { val r = page("home_relax"); assertEquals(listOf("Relax"), r.chips.filter { it.selected }.map { it.title }); assertEquals(listOf("Peaceful bedtime", "Mindfulness & meditation", "Chilled"), r.shelves.map { it.title }) }
    @Test fun `artist cards, video cards and More links to artists and playlists are kept, mood buttons are dropped`() {
        val shelves = page("home_constructed").shelves; val artists = shelves[0].items.map { (it as HomeItem.ArtistCard).artist }
        assertEquals(listOf("Recommended artists", "Music videos for you"), shelves.map { it.title }); assertEquals(listOf("UCecnyZYofHiBVDJpx1XNYOQ", "UCoIOOL7QKuBhQHVKL8y7BEQ"), artists.map { it.id })
        assertEquals(listOf("Ella Langley", "Michael Jackson"), artists.map { it.name }); assertEquals(ShelfLink.ToArtist("UCecnyZYofHiBVDJpx1XNYOQ"), shelves[0].more)
        val videos = shelves[1]; val first = (videos.items.first() as HomeItem.Song).track
        assertEquals(ShelfLayout.CAROUSEL, videos.layout); assertEquals(listOf("ZMGNAvNs_20", "CLSuAhT71yU"), videos.items.map { it.id }); assertEquals("Ayra Starr", first.artist); assertEquals("UCO4TFKYiSDo7vOQC04mr7Fg", first.artistId); assertEquals(ShelfLink.ToPlaylist("PLkpaQgbH2nStd0401Ul7-ffbGc-equxdB"), videos.more)
    }
    @Test fun `charts browse parses chart playlist card and two-column playlist songs`() {
        val chartsJson = JsonParser.`object`().from("""{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"musicCarouselShelfRenderer":{"header":{"musicCarouselShelfBasicHeaderRenderer":{"title":{"runs":[{"text":"Video charts"}]}}},"contents":[{"musicTwoRowItemRenderer":{"title":{"runs":[{"text":"Trending 20"}]},"navigationEndpoint":{"browseEndpoint":{"browseId":"VLOLAK5uy_chartPlaylist001","browseEndpointContextSupportedConfigs":{"browseEndpointContextMusicConfig":{"pageType":"MUSIC_PAGE_TYPE_PLAYLIST"}}}}}}]}}]}}}}]}}}""")
        val (directSongs, playlistId) = parseChartsPage(chartsJson); assertTrue(directSongs.isEmpty()); assertEquals("OLAK5uy_chartPlaylist001", playlistId)
        val playlistJson = JsonParser.`object`().from("""{"contents":{"twoColumnBrowseResultsRenderer":{"secondaryContents":{"sectionListRenderer":{"contents":[{"musicPlaylistShelfRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"x7kGuhlXmFI"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Niye Jabe Ki"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Xefer"}]}}}]}},{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"x7kGuhlXmFI"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Niye Jabe Ki"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Xefer"}]}}}]}},{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"dQw4w9WgXcQ"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Second Chart Song"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Artist Two"}]}}}]}}]}}]}}}}}""")
        val tracks = parsePlaylistBrowseSongs(playlistJson); assertEquals(listOf("x7kGuhlXmFI", "dQw4w9WgXcQ"), tracks.map { it.id }); assertEquals("Niye Jabe Ki", tracks[0].title); assertEquals("Xefer", tracks[0].artist)
    }
}

/** An interceptor answers every call, so these tests never touch the network. */
class OkHttpDownloaderTest {
    private var sent: okhttp3.Request? = null
    private fun downloader(code: Int = 200, body: String = "") = OkHttpDownloader(ytMockClient { req -> sent = req; ytJsonResponse(req, code, body) })
    @Test fun `GET keeps every header value and adds a browser user agent`() {
        downloader().execute(Request("GET", "https://music.youtube.com/search", mapOf("Accept-Language" to listOf("en-GB"), "X-Goog-Visitor-Id" to listOf("a", "b")), null, null, false))
        val r = sent!!; assertEquals("GET", r.method); assertEquals("https://music.youtube.com/search", r.url.toString()); assertEquals(listOf("en-GB"), r.headers("Accept-Language")); assertEquals(listOf("a", "b"), r.headers("X-Goog-Visitor-Id")); assertEquals(BROWSER_USER_AGENT, r.header("User-Agent"))
    }
    @Test fun `an explicit user agent is not replaced`() { downloader().execute(Request("GET", "https://www.youtube.com/", mapOf("User-Agent" to listOf("com.google.android.youtube/20")), null, null, false)); assertEquals(listOf("com.google.android.youtube/20"), sent!!.headers("User-Agent")) }
    @Test fun `POST sends the payload bytes unchanged`() {
        val payload = """{"context":{}}""".toByteArray(); downloader().execute(Request("POST", "https://www.youtube.com/youtubei/v1/player", mapOf("Content-Type" to listOf("application/json")), payload, null, false))
        val r = sent!!; assertEquals("POST", r.method); assertEquals("application/json", r.header("Content-Type")); assertArrayEquals(payload, Buffer().also { r.body!!.writeTo(it) }.readByteArray())
    }
    @Test fun `POST without a payload sends an empty body`() { downloader().execute(Request("POST", "https://www.youtube.com/youtubei/v1/next", emptyMap(), null, null, false)); assertEquals(0L, sent!!.body!!.contentLength()) }
    @Test fun `response keeps status, body, headers and final url`() {
        val r = downloader(code = 404, body = """{"error":true}""").execute(Request("GET", "${YT_VID_URL}dQw4w9WgXcQ", emptyMap(), null, null, false))
        assertEquals(404, r.responseCode()); assertEquals("""{"error":true}""", r.responseBody()); assertEquals("application/json; charset=utf-8", r.getHeader("Content-Type")); assertEquals("${YT_VID_URL}dQw4w9WgXcQ", r.latestUrl())
    }
    @Test fun `rate limiting becomes the extractor's captcha error`() { val e = assertThrows<ReCaptchaException> { downloader(code = 429).execute(Request("GET", "https://www.youtube.com/results", emptyMap(), null, null, false)) }; assertEquals("https://www.youtube.com/results", e.url) }
}

/** Items are built by hand the way the extractor's YouTube Music song search fills them. */
class SongMappingTest {
    private fun song(url: String = "${YTM_VID_URL}dQw4w9WgXcQ", title: String = "Never Gonna Give You Up", artist: String? = "Rick Astley", seconds: Long = 214, thumbnails: List<Image> = listOf(Image("https://lh3.googleusercontent.com/cover=w60-h60-l90-rj", 60, 60, ResolutionLevel.LOW), Image("https://lh3.googleusercontent.com/cover=w120-h120-l90-rj", 120, 120, ResolutionLevel.LOW)), artistUrl: String? = "https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw") = ytStreamItem(url, title, artist, artistUrl, seconds, thumbnails = thumbnails)
    @Test fun `maps id, title, artist and duration`() { val t = song().toTrack()!!; assertEquals("dQw4w9WgXcQ", t.id); assertEquals("Never Gonna Give You Up", t.title); assertEquals("Rick Astley", t.artist); assertEquals("", t.album); assertEquals(214_000L, t.durationMs) }
    @Test fun `links the artist page when the artist has a channel`() { assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", song().toTrack()!!.artistId); assertNull(song(artistUrl = null).toTrack()!!.artistId) }
    @Test fun `takes the largest thumbnail and upgrades it to a large cover`() = assertEquals("https://lh3.googleusercontent.com/cover=w544-h544-l90-rj", song().toTrack()!!.artwork.imageUrl)
    @Test fun `keeps a thumbnail url that has no size parameters`() = assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", song(thumbnails = listOf(Image("https://i.ytimg.com/vi/dQw4w9WgXcQ/mqdefault.jpg", 180, 320, ResolutionLevel.LOW), Image("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", 360, 480, ResolutionLevel.MEDIUM))).toTrack()!!.artwork.imageUrl)
    @Test fun `no thumbnail still gives generated cover colours`() { val t = song(thumbnails = emptyList()).toTrack()!!; assertNull(t.artwork.imageUrl); assertTrue(t.artwork.colors.size >= 2) }
    @Test fun `cover colours are stable for a video id`() = assertEquals(song().toTrack()!!.artwork.colors, song(title = "Other title").toTrack()!!.artwork.colors)
    @Test fun `unknown duration and artist become zero and empty`() { val t = song(artist = null, seconds = -1).toTrack()!!; assertEquals(0L, t.durationMs); assertEquals("", t.artist) }
    @Test fun `reads the video id wherever v sits in the query`() = assertEquals("a-b_C1d2E3f", song(url = "https://www.youtube.com/watch?list=RD1&v=a-b_C1d2E3f&t=4").toTrack()!!.id)
    @Test fun `an item without a video id is dropped`() { assertNull(song(url = "https://music.youtube.com/browse/MPREb_abc").toTrack()); assertNull(song(url = "https://music.youtube.com/watch?ov=dQw4w9WgXcQ").toTrack()) }
    @Test fun `a linked video maps to a track without the topic channel suffix`() {
        val info = StreamInfo(0, "${YT_VID_URL}x7kGuhlXmFI", "https://youtu.be/x7kGuhlXmFI", StreamType.VIDEO_STREAM, "x7kGuhlXmFI", "Niye Jabe Ki", 0).apply {
            uploaderName = "Xefer - Topic"; duration = 201; thumbnails = listOf(Image("https://i.ytimg.com/vi/x7kGuhlXmFI/hqdefault.jpg", 360, 480, ResolutionLevel.MEDIUM), Image("https://i.ytimg.com/vi/x7kGuhlXmFI/maxresdefault.jpg", 720, 1280, ResolutionLevel.HIGH))
        }
        val t = info.toTrack(); assertEquals("x7kGuhlXmFI", t.id); assertEquals("Niye Jabe Ki", t.title); assertEquals("Xefer", t.artist); assertEquals(201_000L, t.durationMs); assertEquals("https://i.ytimg.com/vi/x7kGuhlXmFI/maxresdefault.jpg", t.artwork.imageUrl)
    }
}

/** Related items are built by hand the way a watch page lists them: songs, videos, mixes and streams mixed together. */
class SongSelectionTest {
    private fun related(videoId: String, seconds: Long = 210, type: StreamType = StreamType.VIDEO_STREAM) = ytStreamItem("$YT_VID_URL$videoId", "Song $videoId", "Artist", null, seconds, type)
    @Test fun `keeps songs in the order YouTube suggests them`() = assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), songsFrom(listOf(related("aaaaaaaaaaa"), related("bbbbbbbbbbb")), exclude = emptySet()).map { it.id })
    @Test fun `drops songs already queued and repeats`() = assertEquals(listOf("bbbbbbbbbbb"), songsFrom(listOf(related("x7kGuhlXmFI"), related("aaaaaaaaaaa"), related("aaaaaaaaaaa"), related("bbbbbbbbbbb")), exclude = setOf("x7kGuhlXmFI", "aaaaaaaaaaa")).map { it.id })
    @Test fun `drops live streams, mixes, clips and hour-long compilations`() = assertEquals(listOf("keepsong001", "keepsong002"), songsFrom(listOf(related("liveliveliv", type = StreamType.LIVE_STREAM), related("audiolive01", type = StreamType.AUDIO_LIVE_STREAM), PlaylistInfoItem(0, "https://www.youtube.com/playlist?list=RDx7kGuhlXmFI", "Mix - Xefer"), related("shortclip01", seconds = 45), related("unknownlen1", seconds = -1), related("compilation", seconds = 3_600), related("keepsong001", seconds = 600), related("keepsong002", seconds = 60, type = StreamType.AUDIO_STREAM)), exclude = emptySet()).map { it.id })
    @Test fun `names the chart and its country in English`() { assertEquals("YouTube Charts · India", chartLabel("IN")); assertEquals("YouTube Charts · United Kingdom", chartLabel("GB")) }
}

/** Mocked OkHttp interceptor tests for [SponsorBlockClient]; zero network calls. */
class SponsorBlockClientTest {
    private fun mockClient(handler: (okhttp3.Request) -> Response) = SponsorBlockClient(client = ytMockClient(handler), baseUrl = "https://sponsor.test/".toHttpUrl())
    @Test fun `uses sha256 4-hex prefix, filters exact videoID, and parses all categories sorted`() = runTest {
        val sent = mutableListOf<okhttp3.Request>(); val targetId = "x7kGuhlXmFI"; val expectedPrefix = SponsorBlockClient.sha256Prefix4(targetId); assertEquals(4, expectedPrefix.length)
        val payload = """[{"videoID":"otherVideo1","segments":[{"segment":[0.0,5.0],"category":"sponsor","actionType":"skip"}]},{"videoID":"$targetId","segments":[{"segment":[185.5,200.25],"category":"outro","actionType":"skip"},{"segment":[0.0,12.4],"category":"intro"},{"segment":[30.123,45.678],"category":"music_offtopic","actionType":"skip"},{"segment":[60.0,75.0],"category":"sponsor","actionType":"skip"},{"segment":[80.0,90.0],"category":"selfpromo","actionType":"skip"},{"segment":[95.0,102.0],"category":"interaction","actionType":"skip"},{"segment":[110.0,110.0],"category":"sponsor","actionType":"poi"},{"segment":[120.0,115.0],"category":"intro","actionType":"skip"}]}]"""
        val segments = mockClient { req -> sent += req; ytJsonResponse(req, 200, payload) }.segments(targetId); val req = sent.single()
        assertEquals("/api/skipSegments/$expectedPrefix", req.url.encodedPath); assertTrue(req.url.queryParameter("categories").orEmpty().contains("music_offtopic"))
        assertEquals(listOf(SponsorSegment(0L, 12_400L, SponsorCategory.INTRO), SponsorSegment(30_123L, 45_678L, SponsorCategory.MUSIC_OFFTOPIC), SponsorSegment(60_000L, 75_000L, SponsorCategory.SPONSOR), SponsorSegment(80_000L, 90_000L, SponsorCategory.SELF_PROMO), SponsorSegment(95_000L, 102_000L, SponsorCategory.INTERACTION), SponsorSegment(185_500L, 200_250L, SponsorCategory.OUTRO)), segments)
    }
    @Test fun `caches 200 and 404 responses up to 128 LRU entries and evicts oldest`() = runTest {
        var calls = 0; val source = mockClient { req -> calls++; ytJsonResponse(req, 404, "") }
        assertEquals(emptyList<SponsorSegment>(), source.segments("vid-0")); assertEquals(emptyList<SponsorSegment>(), source.segments("vid-0")); assertEquals(1, calls)
        for (i in 1..128) source.segments("vid-$i")
        assertEquals(129, calls); source.segments("vid-1"); assertEquals(129, calls); source.segments("vid-0"); assertEquals(130, calls)
    }
    @Test fun `fails soft on network timeout, server error, and invalid json without poisoning cache`() = runTest {
        var mode = 0; var calls = 0
        val source = mockClient { req ->
            calls++
            when (mode) {
                0 -> throw SocketTimeoutException("timed out")
                1 -> throw IOException("offline")
                2 -> ytJsonResponse(req, 503, "down")
                3 -> ytJsonResponse(req, 200, "{not-an-array")
                else -> ytJsonResponse(req, 200, """[{"videoID":"vid-ok","segments":[{"segment":[1.0,4.0],"category":"sponsor"}]}]""")
            }
        }
        for (m in 0..3) { mode = m; assertEquals(emptyList<SponsorSegment>(), source.segments("vid-ok")) }
        assertEquals(4, calls); mode = 4; assertEquals(listOf(SponsorSegment(1_000L, 4_000L, SponsorCategory.SPONSOR)), source.segments("vid-ok")); assertEquals(5, calls)
    }
    @Test fun `blank and local ids bypass network and factory sets 2500ms timeout`() = runTest {
        var calls = 0; val source = mockClient { req -> calls++; ytJsonResponse(req, 200, "[]") }
        assertEquals(emptyList<SponsorSegment>(), source.segments("   ")); assertEquals(emptyList<SponsorSegment>(), source.segments("local:content://media/1")); assertEquals(0, calls); assertEquals(emptyList<SponsorSegment>(), sponsorBlockClient().segments("   "))
    }
}

class YouTubeLinksTest {
    @Test fun `reads the acceptance track from all three link shapes`() = listOf("${YTM_VID_URL}x7kGuhlXmFI", "${YT_VID_URL}x7kGuhlXmFI", "https://youtu.be/x7kGuhlXmFI").forEach { assertEquals("x7kGuhlXmFI", videoIdFromLink(it)) }
    @Test fun `ignores share and playlist parameters`() = listOf("${YTM_VID_URL}x7kGuhlXmFI&si=AbC123xyz", "https://www.youtube.com/watch?list=RDAMVM1&v=x7kGuhlXmFI&t=42", "https://youtu.be/x7kGuhlXmFI?si=AbC123xyz&t=10").forEach { assertEquals("x7kGuhlXmFI", videoIdFromLink(it)) }
    @Test fun `accepts mobile hosts, plain http, missing scheme and surrounding share text`() = listOf("https://m.youtube.com/watch?v=x7kGuhlXmFI", "http://youtube.com/watch?v=x7kGuhlXmFI", "  music.youtube.com/watch?v=x7kGuhlXmFI  ", "Niye Jabe Ki by Xefer\nhttps://youtu.be/x7kGuhlXmFI").forEach { assertEquals("x7kGuhlXmFI", videoIdFromLink(it)) }
    @Test fun `rejects other hosts, look-alike hosts and non-web schemes`() = listOf("https://example.com/watch?v=x7kGuhlXmFI", "https://youtube.com.example.com/watch?v=x7kGuhlXmFI", "https://notyoutu.be/x7kGuhlXmFI", "https://youtube.com@example.com/watch?v=x7kGuhlXmFI", "javascript://youtube.com/watch?v=x7kGuhlXmFI").forEach { assertNull(videoIdFromLink(it)) }
    @Test fun `rejects pages that are not a single video and malformed ids`() = listOf("https://music.youtube.com/playlist?list=PL123", "https://music.youtube.com/browse/MPREb_abc", "https://www.youtube.com/watch?ov=x7kGuhlXmFI", "https://www.youtube.com/watch?v=short", "https://youtu.be/").forEach { assertNull(videoIdFromLink(it)) }
    @Test fun `ordinary search text is not a link`() { assertNull(videoIdFromLink("Niye Jabe Ki Xefer")); assertNull(videoIdFromLink("")) }
    @Test fun `video ids are exactly eleven url-safe characters`() { assertTrue(isVideoId("x7kGuhlXmFI")); assertTrue(isVideoId("a-b_C1d2E3f")); assertFalse(isVideoId("tr-01")); assertFalse(isVideoId("x7kGuhlXmFI&list=x")) }
    @Test fun `reads a playlist id from playlist pages on every host and from shared watch links`() {
        assertEquals("PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG", playlistIdFromLink("https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"))
        assertEquals("RDCLAK5uy_kmPRjHDECIcuVwnKsx2Ng7fyNgFKWNJFs", playlistIdFromLink("https://music.youtube.com/playlist?list=RDCLAK5uy_kmPRjHDECIcuVwnKsx2Ng7fyNgFKWNJFs&si=AbC"))
        listOf("m.youtube.com/playlist?feature=share&list=PL123abc", "https://youtu.be/x7kGuhlXmFI?list=PL123abc&si=AbC", "${YT_VID_URL}x7kGuhlXmFI&list=PL123abc&index=2", "Check out this playlist\nhttps://music.youtube.com/playlist?list=PL123abc").forEach { assertEquals("PL123abc", playlistIdFromLink(it)) }
    }
    @Test fun `a link without a usable playlist id is not a playlist link`() = listOf("${YTM_VID_URL}x7kGuhlXmFI", "https://www.youtube.com/playlist?list=", "https://www.youtube.com/playlist?list=PL1%22%3E", "https://example.com/playlist?list=PL123abc", "https://youtube.com.example.com/playlist?list=PL123abc", "https://music.youtube.com/browse/VLPL123abc", "my favourite songs").forEach { assertNull(playlistIdFromLink(it)) }
}

/** YouTube Music's lyrics tab, answered from recorded responses (trimmed, lyric text replaced with original lines); zero network calls. */
class YouTubeMusicLyricsProviderTest {
    private val song = Track("fHI8X4OXluQ", "Paper Lanterns", "Orchid Lane", "", 214_000, Artwork(listOf(0)))
    private val sent = mutableListOf<Pair<String, Map<String, String>>>()
    private val answers = mutableMapOf<String, String>()
    private var failure: IOException? = null
    private var now = 1_000_000L
    private val cache = InMemoryLyricsCache()
    private val provider = YouTubeMusicLyricsProvider(cache, clock = { now }) { url, fields -> sent += url to fields; failure?.let { throw it }; ytJsonRes("/lyrics/${answers.getValue(url.substringAfterLast('/').substringBefore('?'))}.json") }
    @Test fun `reads the lyrics tab of the song's watch page, crediting the licensor`() = runTest {
        answers += mapOf("next" to "next_with_lyrics", "browse" to "browse_lyrics"); val lyrics = provider.lyrics(song)!!
        assertEquals(mapOf("videoId" to "fHI8X4OXluQ"), sent[0].second); assertEquals(mapOf("browseId" to "MPLYt_bhuEtLF1qfp-3"), sent[1].second); assertFalse(lyrics.synced)
        assertEquals(listOf("Paper lanterns over the river", "We carried the night in our hands", "And the morning came anyway"), lyrics.lines.map { it.text })
        assertEquals("YouTube Music", lyrics.source); assertEquals("Musixmatch", lyrics.licensor); assertEquals(LyricsSong("Paper Lanterns", "Orchid Lane", 214_000), lyrics.matched)
    }
    @Test fun `found lyrics are kept, so the song is not asked for again`() = runTest { answers += mapOf("next" to "next_with_lyrics", "browse" to "browse_lyrics"); val first = provider.lyrics(song); sent.clear(); now += 365L * 24 * 60 * 60 * 1_000; assertEquals(first, provider.lyrics(song)); assertTrue(sent.isEmpty()) }
    @Test fun `a song whose lyrics tab cannot be opened has none, and is asked for again after a week`() = runTest {
        answers["next"] = "next_without_lyrics"; assertNull(provider.lyrics(song)); assertEquals(1, sent.size, "no lyrics page to ask for")
        assertNull(provider.lyrics(song)); assertEquals(1, sent.size, "a day later the answer is still known"); now += 8L * 24 * 60 * 60 * 1_000; assertNull(provider.lyrics(song)); assertEquals(2, sent.size)
    }
    @Test fun `a lyrics page saying they are not available has none`() = runTest { answers += mapOf("next" to "next_with_lyrics", "browse" to "browse_not_available"); assertNull(provider.lyrics(song)); assertEquals(CachedLyrics(null, null, now), cache.entries[song.id]) }
    @Test fun `a watch page without its tabs is an error, not a song without lyrics`() = runTest { answers["next"] = "browse_not_available"; val e = runCatching { provider.lyrics(song) }.exceptionOrNull(); assertTrue(e is IOException, "got $e"); assertTrue(cache.entries.isEmpty()) }
    @Test fun `a failed call fails the lookup and keeps nothing`() = runTest { failure = IOException("offline"); assertTrue(runCatching { provider.lyrics(song) }.exceptionOrNull() is IOException); assertTrue(cache.entries.isEmpty()) }
    @Test fun `a song that is not a YouTube video is not asked for`() = runTest { assertNull(provider.lyrics(song.copy(id = "sample:1"))); assertTrue(sent.isEmpty()) }
}
