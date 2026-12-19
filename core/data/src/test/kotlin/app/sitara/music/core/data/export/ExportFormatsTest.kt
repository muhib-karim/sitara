package app.sitara.music.core.data.export

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportFormatsTest {
    private fun fixture(name: String) = checkNotNull(javaClass.getResourceAsStream("/export/$name")).readBytes()
    private val png = fixture("cover.png")
    private val tags = SongTags("Saffron Morning", "Sitara Ensemble", "Orbit — রাগ", 2_000, png, "image/png", "First line\nSecond line")
    private fun keep(name: String, bytes: ByteArray) = File("build/tmp/export-check").apply { mkdirs() }.resolve(name).writeBytes(bytes)
    private fun toOgg(webm: ByteArray = fixture("tone.webm"), t: SongTags = tags) = ByteArrayOutputStream().also { webmOpusToOgg(webm, it, t) }.toByteArray()

    @Test fun `containers are told apart by their first bytes`() { assertEquals(AudioContainer.WEBM, sniffContainer(fixture("tone.webm").copyOf(16))); assertEquals(AudioContainer.MP4, sniffContainer(fixture("tone.m4a").copyOf(16))); assertEquals(AudioContainer.MP4, sniffContainer(fixture("tone_frag.m4a").copyOf(16))); assertEquals(AudioContainer.UNKNOWN, sniffContainer("ID3hello".toByteArray())) }
    @Test fun `opus tags read back from the ogg file`() { val packets = OggReader(toOgg().also { keep("tone.opus", it) }).packets(); assertTrue(String(packets[0], 0, 8, Charsets.US_ASCII) == "OpusHead"); val c = opusComments(packets[1]); assertEquals("Saffron Morning", c["TITLE"]); assertEquals("Sitara Ensemble", c["ARTIST"]); assertEquals("Orbit — রাগ", c["ALBUM"]); assertEquals("First line\nSecond line", c["LYRICS"]); val pic = Base64.getDecoder().decode(c.getValue("METADATA_BLOCK_PICTURE")); val m = u32(pic, 4).toInt(); assertEquals(3, u32(pic, 0).toInt()); assertEquals("image/png", String(pic, 8, m)); assertEquals(2L, u32(pic, 8 + m + 4)); assertEquals(3L, u32(pic, 8 + m + 8)); assertArrayEquals(png, pic.copyOfRange(pic.size - png.size, pic.size)) }
    @Test fun `ogg pages have valid checksums and granules that only grow`() { val pages = OggReader(toOgg()).pages(); assertTrue(pages.size > 3); pages.forEach { p -> assertEquals(u32le(p.bytes, 22), oggCrc(p.bytes.copyOf().also { for (i in 22..25) it[i] = 0 })) }; assertEquals(2, pages.first().flags and 2); assertEquals(4, pages.last().flags and 4); assertEquals(0L, pages[1].granule); val audio = pages.drop(2).map { it.granule }.filter { it >= 0 }; assertEquals(audio, audio.sorted()) }
    @Test fun `the last granule counts every sample of two seconds plus the pre-skip`() { val r = OggReader(toOgg()); val pre = r.packets()[0].let { (it[10].toInt() and 0xFF) or ((it[11].toInt() and 0xFF) shl 8) }; val samples = r.pages().last().granule - pre; assertTrue("samples $samples", samples in 96_000L - 960..96_000L + 960) }
    @Test fun `a large cover spans several ogg pages and still reads back`() { val big = png + ByteArray(200_000) { (it % 251).toByte() }; val pic = Base64.getDecoder().decode(opusComments(OggReader(toOgg(t = SongTags("T", "A", "", 0, big, "image/png"))).packets()[1]).getValue("METADATA_BLOCK_PICTURE")); assertArrayEquals(big, pic.copyOfRange(pic.size - big.size, pic.size)) }
    @Test(expected = UnsupportedAudioException::class) fun `webm that is not opus is refused`() { val w = fixture("tone.webm"); val at = String(w, Charsets.ISO_8859_1).indexOf("A_OPUS"); webmOpusToOgg(w.copyOf().also { "A_VORB".toByteArray().copyInto(it, at) }, ByteArrayOutputStream(), tags) }
    @Test fun `fragmented mp4 tags read back and fragments still line up`() { val input = fixture("tone_frag.m4a"); val out = tagMp4(input, tags).also { keep("tone_frag.m4a", it) }; val items = ilst(out); assertEquals("Saffron Morning", items["©nam"]?.let { String(it, Charsets.UTF_8) }); assertEquals("Sitara Ensemble", items["©ART"]?.let { String(it, Charsets.UTF_8) }); assertEquals("Orbit — রাগ", items["©alb"]?.let { String(it, Charsets.UTF_8) }); assertEquals("First line\nSecond line", items["©lyr"]?.let { String(it, Charsets.UTF_8) }); assertArrayEquals(png, items["covr"]); val before = boxes(input, 0, input.size).filter { it.type == "mdat" }.map { input.copyOfRange(it.start, it.end).toList() }; val after = boxes(out, 0, out.size); assertEquals(before, after.filter { it.type == "mdat" }.map { out.copyOfRange(it.start, it.end).toList() }); val moofStarts = after.filter { it.type == "moof" }.map { it.start.toLong() }.toSet(); tfraOffsets(out).forEach { assertTrue("offset $it", it in moofStarts) } }
    @Test fun `chunk offsets move with a grown moov in a plain mp4`() { val input = fixture("tone.m4a"); val out = tagMp4(input, tags).also { keep("tone.m4a", it) }; val inMdat = boxes(input, 0, input.size).first { it.type == "mdat" }; val outMdat = boxes(out, 0, out.size).first { it.type == "mdat" }; val shift = outMdat.start - inMdat.start; assertTrue(shift > 0); assertEquals(stco(input).map { it + shift }, stco(out)); stco(out).forEach { assertTrue(it >= outMdat.dataStart && it < outMdat.end) }; assertEquals("Saffron Morning", ilst(out)["©nam"]?.let { String(it, Charsets.UTF_8) }) }
    @Test fun `tagging twice replaces the items instead of adding more`() { val items = ilstAll(tagMp4(tagMp4(fixture("tone.m4a"), tags), SongTags("New title", "Sitara Ensemble", "", 2_000))); assertEquals(1, items.count { it.first == "©nam" }); assertEquals("New title", String(items.first { it.first == "©nam" }.second, Charsets.UTF_8)); assertTrue(items.none { it.first == "covr" }); assertTrue(items.any { it.first == "©too" }) }
    @Test fun `names drop characters file systems refuse`() { assertEquals("AC DC - Back in Black.opus", exportFileName("AC/DC", "Back in Black", "opus")); assertEquals("Artist - What Why.m4a", exportFileName("Artist", "What? Why*", "m4a")); assertEquals("Untitled.opus", exportFileName("", "  ", "opus")); assertEquals("Sitara - x.lrc", sidecarName("Sitara - x.opus", "lrc")); exportFileName("A".repeat(100), "B".repeat(100), "opus").let { assertTrue(it.length <= 125); assertTrue(it.endsWith(".opus")) } }
    @Test fun `collision suffix survives a full length unicode stem`() { val first = exportFileName("আলো".repeat(80), "Morning", "opus"); val second = exportFileName("আলো".repeat(80), "Morning", "opus", occurrence = 2); assertTrue(first != second); assertTrue(second.endsWith(" (2).opus")); assertTrue(second.toByteArray(Charsets.UTF_8).size <= 240) }
    @Test fun `unicode file names fit a portable filesystem byte limit`() = exportFileName("আলো".repeat(80), "সকাল", "opus").let { assertTrue(it.toByteArray(Charsets.UTF_8).size <= 240); assertTrue(!it.contains('\uFFFD')) }
    @Test(expected = UnsupportedAudioException::class) fun `a truncated known size webm element is rejected`() = webmOpusToOgg(fixture("tone.webm").dropLast(50).toByteArray(), ByteArrayOutputStream(), tags)
    @Test(expected = UnsupportedAudioException::class) fun `incomplete trailing mp4 box header is rejected`() { tagMp4(fixture("tone.m4a") + byteArrayOf(0, 0, 0), tags) }
    @Test fun `lrc files gain headers only when missing`() { assertEquals("[ti:Saffron Morning]\n[ar:Sitara Ensemble]\n[al:Orbit — রাগ]\n[length:00:02]\n[00:01.00]First line\n[00:02.50]Second line\n", lrcFile(tags, "[00:01.00]First line\n[00:02.50]Second line\n")); assertTrue(lrcFile(tags, "[ti:Own]\n[ar:Own artist]\n[00:01.00]First line").startsWith("[al:Orbit — রাগ]\n[length:00:02]\n[ti:Own]")) }
    @Test fun `picture sizes come from png and jpeg headers`() { assertEquals(2 to 3, pictureSize(png)); assertEquals(240 to 320, pictureSize(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 4, 0, 0, 0xFF.toByte(), 0xC0.toByte(), 0, 11, 8, 0x01, 0x40, 0x00, 0xF0.toByte(), 3, 0, 0, 0))); assertEquals(0 to 0, pictureSize(byteArrayOf(1, 2, 3))) }

    private class Page(val bytes: ByteArray, val flags: Int, val granule: Long, val lacing: IntArray, val bodyStart: Int)

    private inner class OggReader(private val file: ByteArray) {
        fun pages(): List<Page> {
            val pages = mutableListOf<Page>(); var pos = 0
            while (pos < file.size) {
                assertEquals("OggS", String(file, pos, 4, Charsets.US_ASCII))
                val count = file[pos + 26].toInt() and 0xFF; val lacing = IntArray(count) { file[pos + 27 + it].toInt() and 0xFF }; val length = 27 + count + lacing.sum()
                pages += Page(file.copyOfRange(pos, pos + length), file[pos + 5].toInt(), u64le(file, pos + 6), lacing, 27 + count); pos += length
            }
            return pages
        }
        fun packets(): List<ByteArray> {
            val packets = mutableListOf<ByteArray>(); val current = ByteArrayOutputStream()
            pages().forEach { page -> var at = page.bodyStart; page.lacing.forEach { v -> current.write(page.bytes, at, v); at += v; if (v < 255) { packets += current.toByteArray(); current.reset() } } }
            return packets
        }
    }

    private fun opusComments(packet: ByteArray): Map<String, String> { assertEquals("OpusTags", String(packet, 0, 8, Charsets.US_ASCII)); var at = 8; at += 4 + u32le(packet, at); val count = u32le(packet, at); at += 4; return (0 until count).associate { val l = u32le(packet, at); val t = String(packet, at + 4, l, Charsets.UTF_8); at += 4 + l; t.substringBefore('=') to t.substringAfter('=') } }
    private fun child(file: ByteArray, parent: Box, type: String, skip: Int = 0) = checkNotNull(boxes(file, parent.dataStart + skip, parent.end).firstOrNull { it.type == type }) { "no $type" }
    private fun ilstAll(file: ByteArray): List<Pair<String, ByteArray>> { val ilst = child(file, child(file, child(file, boxes(file, 0, file.size).first { it.type == "moov" }, "udta"), "meta"), "ilst", skip = 4); return boxes(file, ilst.dataStart, ilst.end).map { item -> val data = boxes(file, item.dataStart, item.end).first { it.type == "data" }; item.type to file.copyOfRange(data.dataStart + 8, data.end) } }
    private fun ilst(file: ByteArray) = ilstAll(file).toMap()
    private fun stco(file: ByteArray): List<Long> {
        fun find(from: Int, to: Int): Box? = boxes(file, from, to).firstNotNullOfOrNull { when (it.type) { "stco" -> it; "moov", "trak", "mdia", "minf", "stbl" -> find(it.dataStart, it.end); else -> null } }
        val box = checkNotNull(find(0, file.size)); return (0 until u32(file, box.dataStart + 4).toInt()).map { u32(file, box.dataStart + 8 + 4 * it) }
    }
    private fun tfraOffsets(file: ByteArray): List<Long> { val tfra = child(file, boxes(file, 0, file.size).first { it.type == "mfra" }, "tfra"); val v = file[tfra.dataStart].toInt(); val s = u32(file, tfra.dataStart + 8).toInt(); val e = (if (v == 1) 16 else 8) + ((s shr 4) and 3) + ((s shr 2) and 3) + (s and 3) + 3; return (0 until u32(file, tfra.dataStart + 12).toInt()).map { val at = tfra.dataStart + 16 + it * e; if (v == 1) u64(file, at + 8) else u32(file, at + 4) } }
    private fun u32le(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8) or ((b[at + 2].toInt() and 0xFF) shl 16) or ((b[at + 3].toInt() and 0xFF) shl 24)
    private fun u64le(b: ByteArray, at: Int) = (u32le(b, at).toLong() and 0xFFFFFFFFL) or (u32le(b, at + 4).toLong() shl 32)
}
