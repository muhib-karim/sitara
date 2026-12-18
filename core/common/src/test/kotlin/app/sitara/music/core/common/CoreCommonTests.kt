package app.sitara.music.core.common

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class FormatBytesTest {
    @Test fun `counts in thousands like the system storage screen`() { assertEquals("0 kB", formatBytes(0)); assertEquals("820 kB", formatBytes(820_000)); assertEquals("4.2 MB", formatBytes(4_200_000)); assertEquals("1.3 GB", formatBytes(1_300_000_000)) }
    @Test fun `rounding never shows 1000 of a unit`() { assertEquals("1.0 MB", formatBytes(999_600)); assertEquals("1.0 GB", formatBytes(999_960_000)) }
    @Test fun `a negative count reads as nothing`() = assertEquals("0 kB", formatBytes(-5))
}

class FormatListeningTest {
    @Test fun `under an hour is whole minutes`() { assertEquals("0 min", formatListening(0)); assertEquals("0 min", formatListening(59_999)); assertEquals("42 min", formatListening(42 * 60_000L + 30_000)) }
    @Test fun `an hour or more is hours and minutes, dropping a zero`() { assertEquals("1 h 5 min", formatListening(65 * 60_000L)); assertEquals("12 h", formatListening(12 * 3_600_000L + 20_000)); assertEquals("130 h 2 min", formatListening(130 * 3_600_000L + 2 * 60_000L)) }
}

class OutcomeTest {
    @Test fun `wraps success and failure`() { assertEquals(Outcome.Success(2), outcomeOf { 1 + 1 }); assertTrue(outcomeOf { error("boom") } is Outcome.Failure) }
    @Test fun `formats durations`() { assertEquals("0:00", formatDuration(0)); assertEquals("3:07", formatDuration(187_400)); assertEquals("1:01:01", formatDuration(3_661_000)); assertEquals("0:00", formatDuration(-5)) }
}

class FuzzySearchTest {
    private data class Song(val id: Int, val title: String, val artist: String, val album: String)

    @Test fun `normalizes diacritics, case and whitespace while preserving non-Latin scripts`() {
        assertEquals("cafe", FuzzySearch.normalize("Café")); assertEquals("bjork", FuzzySearch.normalize("Björk")); assertEquals("sigur ros", FuzzySearch.normalize("  Sigur   Rós \t\n "))
        assertEquals("senorita", FuzzySearch.normalize("Señorita")); assertEquals("beyonce", FuzzySearch.normalize("BEYONCÉ")); assertEquals("", FuzzySearch.normalize("   \t  "))
        assertEquals("আমার সোনার বাংলা", FuzzySearch.normalize("আমার   সোনার বাংলা")); assertEquals("सितारा", FuzzySearch.normalize("  सितारा "))
    }
    @Test fun `returns zero for empty queries, empty candidates and non-matches`() { assertEquals(0, FuzzySearch.score("", "Sitara")); assertEquals(0, FuzzySearch.score("   ", "Sitara")); assertEquals(0, FuzzySearch.score("star", "")); assertEquals(0, FuzzySearch.score("xyz", "Sitara")); assertEquals(0, FuzzySearch.score("abc", "cba")) }
    @Test fun `strictly ranks exact over prefix over word-boundary over substring over multi-token over subsequence`() {
        val exact = FuzzySearch.score("dark moon", "dark moon"); val prefix = FuzzySearch.score("dark moon", "dark moon rising"); val wordBoundary = FuzzySearch.score("dark moon", "under the dark moon")
        val substring = FuzzySearch.score("dark moon", "adark moonrise"); val multiToken = FuzzySearch.score("dark moon", "moon in the dark"); val subsequence = FuzzySearch.score("dark moon", "d_a_r_k_x_m_o_o_n")
        assertTrue(exact > prefix, "exact ($exact) should beat prefix ($prefix)"); assertTrue(prefix > wordBoundary, "prefix ($prefix) should beat word-boundary ($wordBoundary)"); assertTrue(wordBoundary > substring, "word-boundary ($wordBoundary) should beat substring ($substring)")
        assertTrue(substring > multiToken, "substring ($substring) should beat multi-token ($multiToken)"); assertTrue(multiToken > subsequence, "multi-token ($multiToken) should beat subsequence ($subsequence)"); assertTrue(subsequence > 0, "subsequence ($subsequence) should be positive")
    }
    @Test fun `applies gap penalty to ordered subsequences so tighter matches win`() { val tight = FuzzySearch.score("str", "star"); val medium = FuzzySearch.score("str", "sitara"); val wide = FuzzySearch.score("str", "s________t________r"); assertTrue(tight > medium, "tight ($tight) should beat medium ($medium)"); assertTrue(medium > wide, "medium ($medium) should beat wide ($wide)"); assertTrue(wide > 0, "wide ($wide) should stay positive") }
    @Test fun `matches accented artists and titles with plain ASCII queries`() { assertTrue(FuzzySearch.score("sigur ros", "Sigur Rós") == FuzzySearch.score("Sigur Rós", "Sigur Rós")); assertTrue(FuzzySearch.score("beyonce", "Beyoncé") > 9_000); assertTrue(FuzzySearch.score("cafe del mar", "Café del Mar") > 9_000) }
    @Test fun `ranks primary field higher than secondary fields and preserves stable tie-breaking`() {
        val ranked = FuzzySearch.rank("starlight", listOf(Song(1, "Fix You", "Starlight", "X&Y"), Song(2, "Starlight", "Muse", "Black Holes"), Song(3, "Yellow", "Coldplay", "Starlight Edition"), Song(4, "Starlight", "Dave", "Single"))) { listOf(it.title, it.artist, it.album) }
        assertEquals(listOf(2, 4, 1, 3), ranked.map { it.item.id }); assertEquals(ranked[0].score, ranked[1].score); assertTrue(ranked[0].score > ranked[2].score); assertTrue(ranked[2].score > ranked[3].score)
    }
    @Test fun `supports multi-token queries spanning title and artist fields`() { val ranked = FuzzySearch.rank("coldplay yellow", listOf(Song(1, "Yellow", "Coldplay", "Parachutes"), Song(2, "Yellow Submarine", "The Beatles", "Revolver"), Song(3, "Clocks", "Coldplay", "A Rush of Blood"))) { listOf(it.title, it.artist, it.album) }; assertEquals(listOf(1), ranked.map { it.item.id }); assertTrue(ranked.single().score > 0) }
    @Test fun `respects limit parameter and handles empty or non-positive limits`() { val songs = (1..20).map { Song(it, "Song $it", "Artist", "Album") }; assertEquals(5, FuzzySearch.rank("song", songs, limit = 5) { listOf(it.title, it.artist) }.size); assertEquals(emptyList<ScoredMatch<Song>>(), FuzzySearch.rank("song", songs, limit = 0) { listOf(it.title) }); assertEquals(emptyList<ScoredMatch<Song>>(), FuzzySearch.rank("   ", songs, limit = 10) { listOf(it.title) }) }
    @Test fun `native library index and large list ranking preserve parity and close cleanly`() {
        val large = (0 until 200).map { i -> when (i) { 42 -> Song(42, "Café de Lune", "Sora Takahashi", "Midnight"); 111 -> Song(111, "Starlight Orbit", "Sitara Ensemble", "APEX"); 155 -> Song(155, "Night Echoes", "Starlight", "Vol. 1"); else -> Song(i, "Track $i Horizon", "Aarav Sen", "Dawn Acoustic") } }
        NativeLibraryIndex(large) { listOf(it.title, it.artist, it.album) }.use { idx ->
            assertEquals(200, idx.size); val hits = idx.search("starlight", limit = 10); assertTrue(hits.size >= 2); assertEquals(111, hits[0].item.id); assertEquals(155, hits[1].item.id); assertTrue(hits[0].score > hits[1].score)
            assertEquals(listOf(42), idx.search("cafe", limit = 5).map { it.item.id }); assertEquals(listOf(111), idx.search("sitara apex", limit = 5).map { it.item.id })
            assertEquals(emptyList<ScoredMatch<Song>>(), idx.search("   ", limit = 5)); assertEquals(emptyList<ScoredMatch<Song>>(), idx.search("starlight", limit = 0)); idx.close(); assertFalse(idx.isNative)
        }
        FuzzySearch.clearNativeCache(); val cold = FuzzySearch.rank("starlight", large, limit = 5) { listOf(it.title, it.artist, it.album) }; val warm = FuzzySearch.rank("starlight", large, limit = 5) { listOf(it.title, it.artist, it.album) }
        assertEquals(cold.map { it.item.id }, warm.map { it.item.id }); assertEquals(111, warm.first().item.id); FuzzySearch.clearNativeCache()
    }
    @Test fun `packRecordsUtf8 sanitizes control delimiters and preserves indices`() { val records = FuzzySearch.packRecordsUtf8(listOf(Song(1, "A\u001EB", "C\u001FD", "Album"), Song(2, "Two", "Artist", "Alb"))) { listOf(it.title, it.artist, it.album, "Extra") }.toString(Charsets.UTF_8).split('\u001E'); assertEquals(2, records.size); assertEquals(listOf("A B", "C D", "Album Extra"), records[0].split('\u001F')); assertEquals(listOf("Two", "Artist", "Alb Extra"), records[1].split('\u001F')) }
}

class InstantCatalogueCacheTest {
    private suspend fun awaitCoalesced(cache: InstantCatalogueCache<*, *>, min: Long) = withTimeout(5.seconds) { while (cache.stats.coalesced < min) yield() }

    @Test fun `fresh cache hit returns instantaneously without calling loader again`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource()); val loads = AtomicInteger(0)
        assertEquals("shelf-v1", cache.getOrLoad("home") { loads.incrementAndGet(); "shelf-v1" }); assertEquals("shelf-v1", cache.getOrLoad("home") { loads.incrementAndGet(); "shelf-v2" })
        assertEquals("shelf-v1", cache.peek("home")); assertEquals(1, loads.get()); assertEquals(CacheStats(hits = 1, misses = 1, coalesced = 0, staleFallbacks = 0, size = 1), cache.stats)
    }
    @Test fun `LRU eviction drops least recently used entry while preserving recently accessed keys`() = runBlocking {
        val cache = InstantCatalogueCache<String, Int>(maxEntries = 3, timeSource = TestTimeSource()); cache.put("a", 1); cache.put("b", 2); cache.put("c", 3); assertEquals(1, cache.getOrLoad("a") { 99 }); cache.put("d", 4)
        assertEquals(1, cache.peek("a")); assertNull(cache.peek("b")); assertEquals(3, cache.peek("c")); assertEquals(4, cache.peek("d")); assertEquals(3, cache.stats.size)
    }
    @Test fun `TTL expiration refreshes past freshTtl and purges past staleTtl`() = runBlocking {
        val clock = TestTimeSource(); val cache = InstantCatalogueCache<String, String>(freshTtl = 5.minutes, staleTtl = 30.minutes, timeSource = clock); val loads = AtomicInteger(0)
        assertEquals("v1", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" }); clock += 4.minutes; assertEquals("v1", cache.peek("chart")); assertEquals("v1", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" }); assertEquals(1, loads.get())
        clock += 2.minutes; assertNull(cache.peek("chart")); assertEquals("v2", cache.getOrLoad("chart") { "v${loads.incrementAndGet()}" }); assertEquals(2, loads.get()); assertEquals("v2", cache.peek("chart"))
        clock += 31.minutes; assertNull(cache.peek("chart")); assertEquals(0, cache.stats.size)
    }
    @Test fun `falls back to stale entry when reload fails within staleTtl and throws once expired`() = runBlocking {
        val clock = TestTimeSource(); val cache = InstantCatalogueCache<String, String>(freshTtl = 5.minutes, staleTtl = 30.minutes, timeSource = clock); cache.put("artist:1", "cached-artist"); clock += 12.minutes
        assertEquals("cached-artist", cache.getOrLoad("artist:1") { throw IllegalStateException("offline") }); assertEquals(1L, cache.stats.staleFallbacks)
        clock += 20.minutes; assertThrows<IllegalStateException> { runBlocking { cache.getOrLoad("artist:1") { throw IllegalStateException("still offline") } } }; assertEquals(0, cache.stats.size)
    }
    @Test fun `concurrent single-flight coalescing executes loader once across all awaiters`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource()); val loaderCalls = AtomicInteger(0); val started = CompletableDeferred<Unit>(); val gate = CompletableDeferred<String>(); val callerCount = 16
        val tasks = List(callerCount) { async(Dispatchers.Default) { cache.getOrLoad("trending") { loaderCalls.incrementAndGet(); started.complete(Unit); gate.await() } } }
        withTimeout(5.seconds) { started.await() }; awaitCoalesced(cache, (callerCount - 1).toLong()); gate.complete("top-50")
        assertTrue(tasks.awaitAll().all { it == "top-50" }); assertEquals(1, loaderCalls.get()); assertEquals(1L, cache.stats.misses); assertEquals((callerCount - 1).toLong(), cache.stats.coalesced)
    }
    @Test fun `cancelling one coalesced awaiter does not disrupt remaining awaiters`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource()); val loaderCalls = AtomicInteger(0); val started = CompletableDeferred<Unit>(); val gate = CompletableDeferred<String>()
        val first = async(Dispatchers.Default) { cache.getOrLoad("album:42") { loaderCalls.incrementAndGet(); started.complete(Unit); gate.await() } }; withTimeout(5.seconds) { started.await() }
        val second = async(Dispatchers.Default) { cache.getOrLoad("album:42") { loaderCalls.incrementAndGet(); "should-not-run" } }
        awaitCoalesced(cache, 1L); first.cancelAndJoin(); gate.complete("loaded-album"); assertEquals("loaded-album", second.await()); assertEquals(1, loaderCalls.get()); assertEquals("loaded-album", cache.peek("album:42"))
    }
    @Test fun `cancelling every awaiter cancels the underlying loader cleanly`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource()); val loaderCalls = AtomicInteger(0); val started = CompletableDeferred<Unit>(); val loaderCancelled = CompletableDeferred<Unit>(); val neverCompletes = CompletableDeferred<String>()
        val first = async(Dispatchers.Default) { cache.getOrLoad("radio:7") { loaderCalls.incrementAndGet(); started.complete(Unit); try { neverCompletes.await() } catch (e: CancellationException) { loaderCancelled.complete(Unit); throw e } } }; withTimeout(5.seconds) { started.await() }
        val second = async(Dispatchers.Default) { cache.getOrLoad("radio:7") { loaderCalls.incrementAndGet(); "unused" } }
        awaitCoalesced(cache, 1L); first.cancelAndJoin(); assertFalse(loaderCancelled.isCompleted); second.cancelAndJoin(); withTimeout(5.seconds) { loaderCancelled.await() }
        assertEquals("fresh-radio", cache.getOrLoad("radio:7") { loaderCalls.incrementAndGet(); "fresh-radio" }); assertEquals(2, loaderCalls.get())
    }
    @Test fun `invalidate and clear evict entries and block stale in-flight repopulation`() = runBlocking {
        val cache = InstantCatalogueCache<String, String>(timeSource = TestTimeSource()); cache.put("a", "1"); cache.put("b", "2"); cache.invalidate("a"); assertNull(cache.peek("a")); assertEquals("2", cache.peek("b")); cache.clear(); assertNull(cache.peek("b")); assertEquals(0, cache.stats.size)
        val started = CompletableDeferred<Unit>(); val gate = CompletableDeferred<String>(); val inFlightLoad = async(Dispatchers.Default) { cache.getOrLoad("playlist:9") { started.complete(Unit); gate.await() } }
        withTimeout(5.seconds) { started.await() }; cache.invalidate("playlist:9"); gate.complete("pre-edit-data"); assertEquals("pre-edit-data", inFlightLoad.await()); assertNull(cache.peek("playlist:9")); assertEquals("post-edit-data", cache.getOrLoad("playlist:9") { "post-edit-data" })
    }
    @Test fun `rejects invalid capacity and TTL arguments`() { assertThrows<IllegalArgumentException> { InstantCatalogueCache<String, String>(maxEntries = 0) }; assertThrows<IllegalArgumentException> { InstantCatalogueCache<String, String>(freshTtl = (-1).seconds) }; assertThrows<IllegalArgumentException> { InstantCatalogueCache<String, String>(freshTtl = 10.minutes, staleTtl = 5.minutes) } }
}

class OklchPaletteAndNativeTest {
    @Test fun `readable accent guarantees wcag aa contrast across dark, white, black and mid gray`() {
        for (seed in listOf(0xFFF5C451.toInt(), 0xFFFA2D48.toInt(), 0xFF1E1B4B.toInt(), 0xFFFFFFFF.toInt(), 0xFF777777.toInt())) for (bg in listOf(0xFF101016.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFF777777.toInt())) assertTrue(OklchPalette.contrast(OklchPalette.readableAccent(seed, bg, OklchPalette.relativeLuminance(bg) < 0.25), bg) >= 4.5, "Expected AA contrast for $seed on $bg")
        assertEquals(0xFF000000.toInt(), OklchPalette.inkOn(0xFF777777.toInt()))
    }
    @Test fun `ambient dark and light clamps bound lightness and zero out neutral chroma`() {
        val darkClamped = OklchPalette.clampAmbientDark(Oklch(0.95f, 0.30f, 140f)); assertTrue(darkClamped.l in 0.11f..0.21f); assertTrue(darkClamped.c in 0.05f..0.11f)
        val neutral = Oklch(0.50f, 0.01f, 90f); assertEquals(0f, OklchPalette.clampAmbientDark(neutral).c); assertEquals(0f, OklchPalette.clampAmbientLight(neutral).c)
        val lightClamped = OklchPalette.clampAmbientLight(Oklch(0.20f, 0.28f, 20f)); assertTrue(lightClamped.l in 0.92f..0.97f); assertTrue(lightClamped.c in 0.015f..0.04f)
    }
    @Test fun `themeFrom produces contrasting ink and clamped mesh colors`() { val dark = OklchPalette.themeFrom(listOf(0xFF6C5CE7.toInt(), 0xFFFF6B9A.toInt()), dark = true); val light = OklchPalette.themeFrom(emptyList(), dark = false); assertEquals(4, dark.mesh.size); assertTrue(OklchPalette.contrast(dark.accent, dark.onAccent) >= 4.5); assertTrue(OklchPalette.contrast(light.accent, light.onAccent) >= 4.5); assertTrue(OklchPalette.srgbToOklch(dark.backdropTop).l <= 0.22f) }
    @Test fun `native core fallback operates safely without throwing`() {
        assertTrue(SitaraNativeCore.backendLabel == "Rust Native SIMD" || SitaraNativeCore.backendLabel == "JVM Engine"); assertTrue(SitaraNativeCore.searchScore("star", "Starlit Avenue", "Lumen Drift", "") > 0.7f); assertNull(SitaraNativeCore.detectCamelotAndBpm(FloatArray(100), 48_000))
        val rate = 8_000; assertNotNull(SitaraNativeCore.detectCamelotAndBpm(FloatArray(rate * 2) { i -> (if ((i % (rate / 2)) < 200) 0.8f else 0.05f) * sin(2.0 * PI * 440.0 * i / rate).toFloat() }, rate))
    }
    @Test fun `bundledNativeSpec maps all supported OS and arch combinations`() {
        assertEquals("/native/linux-x86_64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "amd64")); assertEquals("/native/linux-x86_64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "x86_64"))
        assertEquals("/native/linux-aarch64/libsitara_core.so" to ".so", SitaraNativeCore.bundledNativeSpec("Linux", "aarch64")); assertEquals("/native/macos-aarch64/libsitara_core.dylib" to ".dylib", SitaraNativeCore.bundledNativeSpec("Mac OS X", "aarch64"))
        assertEquals("/native/macos-x86_64/libsitara_core.dylib" to ".dylib", SitaraNativeCore.bundledNativeSpec("Darwin", "x86_64")); assertEquals("/native/windows-x86_64/sitara_core.dll" to ".dll", SitaraNativeCore.bundledNativeSpec("Windows 11", "amd64")); assertNull(SitaraNativeCore.bundledNativeSpec("Solaris", "sparc"))
    }
    @Test fun `v5 native wrappers validate bounds and operate safely regardless of native availability`() {
        assertEquals(0L, SitaraNativeCore.createLibraryIndex(ByteArray(0))); assertEquals(0, SitaraNativeCore.queryLibraryIndex(0L, "star", 10).size); assertFalse(SitaraNativeCore.freeLibraryIndex(0L))
        assertFalse(SitaraNativeCore.processStudioChain(FloatArray(8), 0, 48_000, FloatArray(10), 0f, 0f, 0f, 0f, 0f, false)); assertNull(SitaraNativeCore.analyzeSpectrum(FloatArray(8), 0, 2, 48_000, 24))
        val handle = SitaraNativeCore.createLibraryIndex("Track A\u001FArtist A\u001FAlbum A\u001EStarlight Orbit\u001FSitara\u001FAPEX".toByteArray(Charsets.UTF_8))
        val stereo = FloatArray(512 * 2) { i -> 0.4f * sin(2.0 * PI * 440.0 * (i / 2) / 48_000.0).toFloat() }; val processed = SitaraNativeCore.processStudioChain(stereo, 512, 48_000, FloatArray(10).apply { this[5] = 3f }, -3f, 0.25f, 0.2f, 0.4f, 0.3f, true); val spectrum = SitaraNativeCore.analyzeSpectrum(stereo, 512, 2, 48_000, 24)
        if (SitaraNativeCore.isNativeActive) {
            assertTrue(handle >= 1L); val hits = SitaraNativeCore.queryLibraryIndex(handle, "starlight orbit", 10); assertEquals(2, hits.size); assertEquals(1, hits[0]); assertTrue(hits[1] in 15_000..20_000)
            assertTrue(SitaraNativeCore.freeLibraryIndex(handle)); assertFalse(SitaraNativeCore.freeLibraryIndex(handle)); assertTrue(processed); assertTrue(stereo.all { it.isFinite() && abs(it) <= 0.999f }); assertNotNull(spectrum); assertEquals(28, spectrum!!.size)
        } else {
            assertEquals(0L, handle); assertFalse(processed); assertNull(spectrum)
        }
    }
}

class QrCodeTest {
    private fun decode(code: QrCode, scale: Int = 4): String {
        val quiet = 4; val side = (code.size + 2 * quiet) * scale
        val pixels = IntArray(side * side) { i -> val x = (i % side) / scale - quiet; val y = (i / side) / scale - quiet; if (x in 0 until code.size && y in 0 until code.size && code[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        return QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(side, side, pixels))), mapOf(DecodeHintType.PURE_BARCODE to true)).text
    }

    @Test fun `a song link reads back`() = assertEquals("https://music.youtube.com/watch?v=x7kGuhlXmFI", decode(QrCode.encode("https://music.youtube.com/watch?v=x7kGuhlXmFI")))
    @Test fun `a long playlist link reads back at every error correction level`() { val link = "https://music.youtube.com/playlist?list=OLAK5uy_kHG1zp_rUfi2bCQqGqK8JTU7DlbmzyEhM&si=AbCdEfGhIjKlMnOp"; QrEcc.entries.forEach { ecc -> assertEquals(link, decode(QrCode.encode(link, ecc)), "level $ecc") } }
    @Test fun `text outside ASCII reads back`() = assertEquals("সিতারা · Sitara — ستارہ", decode(QrCode.encode("সিতারা · Sitara — ستارہ")))
    @Test fun `the smallest version that holds the text is used`() { assertEquals(1, QrCode.encode("HELLO").version); assertEquals(21, QrCode.encode("HELLO").size); assertTrue(QrCode.encode("https://music.youtube.com/watch?v=x7kGuhlXmFI").version in 3..4) }
    @Test fun `every version from 1 to 40 reads back`() { for (version in listOf(1, 2, 6, 7, 10, 14, 20, 27, 32, 40)) { val text = "x".repeat(QrCode.dataCodewords(version, QrEcc.L) - if (version <= 9) 2 else 3); val code = QrCode.encode(text, QrEcc.L); assertEquals(version, code.version); assertEquals(text, decode(code, scale = 2)) } }
    @Test fun `text too long for version 40 is refused`() { assertThrows<IllegalArgumentException> { QrCode.encode("x".repeat(3_000), QrEcc.L) } }
}
