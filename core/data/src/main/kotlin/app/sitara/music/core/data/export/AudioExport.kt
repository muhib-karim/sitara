package app.sitara.music.core.data.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Base64

class SongTags(val title: String, val artist: String, val album: String, val durationMs: Long, val cover: ByteArray? = null, val coverMime: String? = null, val lyrics: String? = null)
class UnsupportedAudioException(message: String) : Exception(message)
enum class AudioContainer { WEBM, MP4, UNKNOWN }
private val SPACES = Regex("\\s+"); private val HEADER = Regex("\\[([A-Za-z]+):.*]")

fun sniffContainer(head: ByteArray): AudioContainer = when {
    head.size >= 4 && head[0] == 0x1A.toByte() && head[1] == 0x45.toByte() && head[2] == 0xDF.toByte() && head[3] == 0xA3.toByte() -> AudioContainer.WEBM
    head.size >= 8 && String(head, 4, 4, Charsets.ISO_8859_1) == "ftyp" -> AudioContainer.MP4
    else -> AudioContainer.UNKNOWN
}

fun exportFileName(artist: String, title: String, extension: String, occurrence: Int = 1): String {
    require(occurrence > 0)
    val stem = listOf(artist, title).map { it.map { c -> if (c in "\\/:*?\"<>|" || c.code < 32) ' ' else c }.joinToString("").replace(SPACES, " ").trim(' ', '.') }.filter(String::isNotEmpty).joinToString(" - ").ifEmpty { "Untitled" }
    val suffix = if (occurrence == 1) "" else " ($occurrence)"; val ending = "$suffix.$extension"; val byteLimit = 240 - ending.toByteArray().size
    var end = 0; var bytes = 0
    while (end < stem.length) {
        val next = end + Character.charCount(stem.codePointAt(end)); val size = stem.substring(end, next).toByteArray().size
        if (next > 120 - suffix.length || bytes + size > byteLimit) break; bytes += size; end = next
    }
    return stem.substring(0, end).trimEnd(' ', '.', '-') + ending
}

fun sidecarName(fileName: String, extension: String) = "${fileName.substringBeforeLast('.')}.$extension"

fun lrcFile(tags: SongTags, synced: String): String {
    val lines = synced.lines(); val present = lines.mapNotNull { HEADER.matchEntire(it.trim())?.groupValues?.get(1)?.lowercase() }.toSet()
    val headers = buildList {
        if ("ti" !in present && tags.title.isNotBlank()) add("[ti:${tags.title}]"); if ("ar" !in present && tags.artist.isNotBlank()) add("[ar:${tags.artist}]")
        if ("al" !in present && tags.album.isNotBlank()) add("[al:${tags.album}]")
        if ("length" !in present && tags.durationMs > 0) add("[length:%02d:%02d]".format(tags.durationMs / 60_000, (tags.durationMs / 1000) % 60))
    }
    return (headers + lines.dropLastWhile(String::isBlank)).joinToString("\n", postfix = "\n")
}

fun webmOpusToOgg(webm: ByteArray, output: OutputStream, tags: SongTags) {
    val audio = WebmReader.read(webm); if (audio.codecId != "A_OPUS") throw UnsupportedAudioException("Not Opus: ${audio.codecId}")
    val head = audio.codecPrivate?.takeIf { it.size >= 19 && String(it, 0, 8, Charsets.US_ASCII) == "OpusHead" } ?: throw UnsupportedAudioException("No OpusHead")
    OggStream(output, serial = 0x53495441).apply {
        page(listOf(head), granule = 0, first = true); page(listOf(opusTags(tags)), granule = 0)
        var granule = 0L; val pending = mutableListOf<ByteArray>(); var pendingBytes = 0
        audio.frames.forEachIndexed { idx, r ->
            val f = webm.copyOfRange(r.offset, r.offset + r.length); granule += opusSamples(f); pending += f; pendingBytes += f.size
            val last = idx == audio.frames.lastIndex
            if (last || pendingBytes >= 4_000 || pending.size >= 50) { page(pending.toList(), if (last) (granule - audio.discardSamples).coerceAtLeast(0) else granule, last = last); pending.clear(); pendingBytes = 0 }
        }
        if (audio.frames.isEmpty()) page(emptyList(), 0, last = true)
    }
}

fun isOpusWebm(webm: ByteArray) = try { WebmReader.read(webm).codecId == "A_OPUS" } catch (_: UnsupportedAudioException) { false } catch (_: IndexOutOfBoundsException) { false }

internal fun opusTags(tags: SongTags): ByteArray {
    val comments = buildList {
        if (tags.title.isNotBlank()) add("TITLE=${tags.title}"); if (tags.artist.isNotBlank()) add("ARTIST=${tags.artist}")
        if (tags.album.isNotBlank()) add("ALBUM=${tags.album}"); tags.lyrics?.takeIf { it.isNotBlank() }?.let { add("LYRICS=$it") }
        tags.cover?.let { add("METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(flacPicture(it, tags.coverMime ?: "image/jpeg"))) }
    }
    return ByteArrayOutputStream().apply {
        write("OpusTags".toByteArray(Charsets.US_ASCII)); val v = "Sitara".toByteArray(); le32(v.size); write(v); le32(comments.size)
        comments.forEach { val b = it.toByteArray(); le32(b.size); write(b) }
    }.toByteArray()
}

internal fun flacPicture(picture: ByteArray, mime: String) = ByteArrayOutputStream().apply {
    val (w, h) = pictureSize(picture); val m = mime.toByteArray(Charsets.US_ASCII)
    be32(3); be32(m.size); write(m); be32(0); be32(w); be32(h); be32(24); be32(0); be32(picture.size); write(picture)
}.toByteArray()

internal fun pictureSize(bytes: ByteArray): Pair<Int, Int> {
    val u8 = { i: Int -> bytes[i].toInt() and 0xFF }
    val u16 = { i: Int -> (u8(i) shl 8) or u8(i + 1) }
    if (bytes.size >= 24 && u8(0) == 0x89 && bytes[1] == 'P'.code.toByte()) return u32(bytes, 16).toInt() to u32(bytes, 20).toInt()
    if (bytes.size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return 0 to 0; var i = 2
    while (i + 9 < bytes.size) { if (u8(i) != 0xFF) return 0 to 0; val mk = u8(i + 1); if (mk in 0xC0..0xCF && mk != 0xC4 && mk != 0xC8 && mk != 0xCC) return u16(i + 7) to u16(i + 5); i += 2 + u16(i + 2) }
    return 0 to 0
}

internal fun opusSamples(packet: ByteArray): Int {
    if (packet.isEmpty()) return 0; val toc = packet[0].toInt() and 0xFF; val cfg = toc shr 3
    val per = when { cfg < 12 -> intArrayOf(480, 960, 1920, 2880)[cfg % 4]; cfg < 16 -> intArrayOf(480, 960)[cfg % 2]; else -> intArrayOf(120, 240, 480, 960)[cfg % 4] }
    return per * when (toc and 3) { 0 -> 1; 3 -> if (packet.size > 1) packet[1].toInt() and 0x3F else 0; else -> 2 }
}

internal class OggStream(private val output: OutputStream, private val serial: Int) {
    private var seq = 0
    fun page(packets: List<ByteArray>, granule: Long, first: Boolean = false, last: Boolean = false) {
        val lace = ByteArrayOutputStream(); val body = ByteArrayOutputStream(); var segs = 0; var cont = false
        fun flush(g: Long, isLast: Boolean) {
            val flags = (if (cont) 1 else 0) or (if (first && seq == 0) 2 else 0) or (if (isLast) 4 else 0)
            val bytes = ByteArrayOutputStream().apply { write("OggS".toByteArray(Charsets.US_ASCII)); write(0); write(flags); le64(g); le32(serial); le32(seq++); le32(0); write(lace.size()); write(lace.toByteArray()); write(body.toByteArray()) }.toByteArray()
            val crc = oggCrc(bytes); repeat(4) { bytes[22 + it] = (crc ushr (8 * it)).toByte() }; output.write(bytes); lace.reset(); body.reset(); segs = 0; cont = false
        }
        packets.forEach { p -> var off = 0; while (true) { val chunk = minOf(255, p.size - off); if (segs == 255) { flush(-1, false); cont = true }; lace.write(chunk); body.write(p, off, chunk); segs++; off += chunk; if (chunk < 255) break } }
        flush(granule, last)
    }
}

internal fun oggCrc(bytes: ByteArray) = bytes.fold(0) { crc, b -> (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF] }
private val CRC_TABLE = IntArray(256) { i -> var r = i shl 24; repeat(8) { r = if (r and 0x80000000.toInt() != 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }; r }
internal class Frame(val offset: Int, val length: Int)
internal class WebmAudio(val codecId: String, val codecPrivate: ByteArray?, val frames: List<Frame>, val discardSamples: Long)

internal object WebmReader {
    private const val EBML = 0x1A45DFA3L; private const val SEGMENT = 0x18538067L; private const val CLUSTER = 0x1F43B675L
    private val SEGMENT_CHILDREN = setOf(0x114D9B74L, 0x1549A966L, 0x1654AE6BL, CLUSTER, 0x1C53BB6BL, 0x1941A469L, 0x1043A770L, 0x1254C367L)
    private class Element(val id: Long, val dataStart: Int, val dataEnd: Int)

    fun read(bytes: ByteArray): WebmAudio {
        val hdr = element(bytes, 0, bytes.size) ?: throw UnsupportedAudioException("Empty file"); if (hdr.id != EBML) throw UnsupportedAudioException("Not a WebM file")
        var pos = hdr.dataEnd; while (pos < bytes.size) { val e = element(bytes, pos, bytes.size) ?: break; if (e.id == SEGMENT) return segment(bytes, e); pos = e.dataEnd }
        throw UnsupportedAudioException("No segment")
    }

    private fun segment(bytes: ByteArray, seg: Element): WebmAudio {
        var track: Long? = null; var codecId: String? = null; var codecPrivate: ByteArray? = null; val frames = mutableListOf<Frame>(); var discardNs = 0L
        fun block(s: Int, e: Int) { val n = track?.let { varInt(bytes, s, 8, false) }?.takeIf { it.first == track } ?: return; val at = s + n.second + 3; if (at <= e) frames += laced(bytes, at, e, (bytes[at - 1].toInt() shr 1) and 3) }
        children(bytes, seg).forEach { e ->
            when (e.id) {
                0x1654AE6BL -> if (track == null) {
                    children(bytes, e).filter { it.id == 0xAEL }.forEach { entry ->
                        val f = children(bytes, entry)
                        if (track == null && f.firstOrNull { it.id == 0x83L }?.let { uint(bytes, it) } == 2L) {
                            track = f.firstOrNull { it.id == 0xD7L }?.let { uint(bytes, it) }
                            codecId = f.firstOrNull { it.id == 0x86L }?.let { String(bytes, it.dataStart, it.dataEnd - it.dataStart, Charsets.US_ASCII).trimEnd('\u0000') }
                            codecPrivate = f.firstOrNull { it.id == 0x63A2L }?.let { bytes.copyOfRange(it.dataStart, it.dataEnd) }
                        }
                    }
                }
                CLUSTER -> children(bytes, e).forEach { c -> if (c.id == 0xA3L) {
                    block(c.dataStart, c.dataEnd)
                } else if (c.id == 0xA0L) {
                    children(bytes, c).forEach { p -> if (p.id == 0xA1L) {
                        block(p.dataStart, p.dataEnd)
                    } else if (p.id == 0x75A2L) {
                        discardNs = sint(bytes, p)
                    } }
                } }
            }
        }
        return WebmAudio(codecId ?: throw UnsupportedAudioException("No audio track"), codecPrivate, frames, (discardNs.coerceAtLeast(0) * 48_000L) / 1_000_000_000L)
    }

    private fun laced(bytes: ByteArray, start: Int, end: Int, lacing: Int): List<Frame> {
        if (lacing == 0) return listOf(Frame(start, end - start)); if (start >= end) throw UnsupportedAudioException("Bad lacing")
        var at = start; val count = (bytes[at++].toInt() and 0xFF) + 1; val sizes = LongArray(count)
        when (lacing) {
            1 -> for (i in 0 until count - 1) { var sz = 0L; do { if (at >= end) throw UnsupportedAudioException("Bad lacing"); val b = bytes[at++].toInt() and 0xFF; sz += b } while (b == 255); sizes[i] = sz }
            3 -> { val first = varInt(bytes, at, 8, false) ?: throw UnsupportedAudioException("Bad lacing"); sizes[0] = first.first; at += first.second; for (i in 1 until count - 1) { val d = varInt(bytes, at, 8, false) ?: throw UnsupportedAudioException("Bad lacing"); sizes[i] = sizes[i - 1] + d.first - ((1L shl (7 * d.second - 1)) - 1); at += d.second } }
            2 -> { val each = ((end - at) / count).toLong(); for (i in 0 until count - 1) sizes[i] = each }
        }
        sizes[count - 1] = (end - at) - sizes.take(count - 1).sum()
        return sizes.map { s -> if (s < 0 || at + s > end) throw UnsupportedAudioException("Bad lacing"); Frame(at, s.toInt()).also { at += s.toInt() } }
    }

    private fun children(b: ByteArray, p: Element) = buildList { var pos = p.dataStart; while (pos < p.dataEnd) { val e = element(b, pos, p.dataEnd) ?: break; add(e); pos = e.dataEnd } }
    private fun element(b: ByteArray, pos: Int, limit: Int): Element? {
        if (pos >= limit) return null; val id = varInt(b, pos, 4, true) ?: throw UnsupportedAudioException("Bad element id")
        val size = varInt(b, pos + id.second, 8, false) ?: throw UnsupportedAudioException("Bad element size"); val ds = pos + id.second + size.second; val unknown = size.first == (1L shl (7 * size.second)) - 1
        if (ds > limit || (!unknown && size.first > limit.toLong() - ds)) throw UnsupportedAudioException("Truncated element"); if (unknown && id.first != SEGMENT && id.first != CLUSTER) throw UnsupportedAudioException("Unknown leaf size")
        return Element(id.first, ds, if (unknown) unknownEnd(b, ds, limit, id.first) else (ds + size.first).toInt())
    }
    private fun unknownEnd(b: ByteArray, start: Int, limit: Int, id: Long): Int {
        val stop = if (id == SEGMENT) emptySet() else SEGMENT_CHILDREN; var pos = start
        while (pos < limit) { val c = varInt(b, pos, 4, true) ?: return limit; if (c.first in stop) return pos; val s = varInt(b, pos + c.second, 8, false) ?: return limit; if (s.first == (1L shl (7 * s.second)) - 1) return limit; pos = (pos + c.second + s.second + s.first).coerceAtMost(limit.toLong()).toInt() }
        return limit
    }
    private fun varInt(b: ByteArray, pos: Int, maxLen: Int, keepMarker: Boolean): Pair<Long, Int>? {
        if (pos >= b.size) return null; val first = b[pos].toInt() and 0xFF; val len = Integer.numberOfLeadingZeros(first) - 23; if (first == 0 || len > maxLen || pos + len > b.size) return null
        var v = (if (keepMarker) first else first and (0xFF shr len)).toLong(); for (i in 1 until len) v = (v shl 8) or (b[pos + i].toLong() and 0xFF); return v to len
    }
    private fun uint(b: ByteArray, e: Element) = (e.dataStart until e.dataEnd).fold(0L) { acc, i -> (acc shl 8) or (b[i].toLong() and 0xFF) }
    private fun sint(b: ByteArray, e: Element) = (e.dataEnd - e.dataStart).let { len -> if (len == 0) 0 else (uint(b, e) shl (64 - 8 * len)) shr (64 - 8 * len) }
}

fun tagMp4(file: ByteArray, tags: SongTags): ByteArray = ByteArrayOutputStream(file.size + 1024).also { tagMp4(file, tags, it) }.toByteArray()
fun tagMp4(file: ByteArray, tags: SongTags, out: OutputStream) {
    val top = boxes(file, 0, file.size); val moov = top.firstOrNull { it.type == "moov" } ?: throw UnsupportedAudioException("No moov box")
    val newMoov = rebuildMoov(file, moov, tags, 0); val delta = newMoov.size - moov.size; val shifted = if (delta == 0) newMoov else rebuildMoov(file, moov, tags, delta)
    top.forEach { b -> when { b === moov -> out.write(shifted); b.start > moov.start && delta != 0 && (b.type == "moof" || b.type == "mfra") -> out.write(shiftFragment(file, b, delta, moov.start)); else -> out.write(file, b.start, b.size) } }
}

internal class Box(val type: String, val start: Int, val size: Int, val headerSize: Int) { val dataStart get() = start + headerSize; val end get() = start + size }
internal fun boxes(file: ByteArray, from: Int, to: Int): List<Box> {
    if (from < 0 || to > file.size || from > to) throw UnsupportedAudioException("Bad box bounds")
    return buildList { var pos = from; while (pos + 8 <= to) { var sz = u32(file, pos); var hdr = 8; if (sz == 1L) { if (to - pos < 16) throw UnsupportedAudioException("Truncated extended box header"); sz = u64(file, pos + 8); hdr = 16 } else if (sz == 0L) {
        sz = (to - pos).toLong()
    }; if (sz < hdr || pos + sz > to) throw UnsupportedAudioException("Bad box at $pos"); add(Box(String(file, pos + 4, 4, Charsets.ISO_8859_1), pos, sz.toInt(), hdr)); pos += sz.toInt() }; if (pos != to) throw UnsupportedAudioException("Truncated box header") }
}

private val MP4_CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "udta"); private val MP4_WRITTEN = setOf("©nam", "©ART", "©alb", "©lyr", "covr")
private fun rebuildMoov(file: ByteArray, moov: Box, tags: SongTags, delta: Int): ByteArray {
    val body = ByteArrayOutputStream(); var wroteUdta = false
    boxes(file, moov.dataStart, moov.end).forEach { c -> if (c.type == "udta") { body.write(rebuildUdta(file, c, tags)); wroteUdta = true } else body.write(copyShifted(file, c, delta, moov.start)) }
    if (!wroteUdta) body.write(box("udta", metaBox(tags, emptyList()))); return box("moov", body.toByteArray())
}
private fun copyShifted(file: ByteArray, b: Box, delta: Int, after: Int): ByteArray = when {
    delta == 0 -> file.copyOfRange(b.start, b.end)
    b.type in MP4_CONTAINERS -> box(b.type, ByteArrayOutputStream().apply { boxes(file, b.dataStart, b.end).forEach { write(copyShifted(file, it, delta, after)) } }.toByteArray())
    b.type == "stco" || b.type == "co64" -> file.copyOfRange(b.start, b.end).also { bytes -> val wide = b.type == "co64"; val step = if (wide) 8 else 4; for (i in 0 until u32(bytes, b.headerSize + 4).toInt()) shiftOffset(bytes, b.headerSize + 8 + step * i, delta, after, wide) }
    else -> file.copyOfRange(b.start, b.end)
}
private fun rebuildUdta(file: ByteArray, udta: Box, tags: SongTags): ByteArray {
    val body = ByteArrayOutputStream(); var kept = emptyList<Pair<String, ByteArray>>()
    boxes(file, udta.dataStart, udta.end).forEach { c -> if (c.type == "meta") kept = boxes(file, c.dataStart + 4, c.end).firstOrNull { it.type == "ilst" }?.let { l -> boxes(file, l.dataStart, l.end).map { it.type to file.copyOfRange(it.start, it.end) } }.orEmpty() else body.write(file, c.start, c.size) }
    body.write(metaBox(tags, kept)); return box("udta", body.toByteArray())
}
private fun metaBox(tags: SongTags, kept: List<Pair<String, ByteArray>>): ByteArray {
    val items = ByteArrayOutputStream(); kept.filter { it.first !in MP4_WRITTEN }.forEach { items.write(it.second) }
    listOf("©nam" to tags.title, "©ART" to tags.artist, "©alb" to tags.album, "©lyr" to tags.lyrics).forEach { (k, v) -> if (!v.isNullOrBlank()) items.write(box(k, dataBox(1, v.toByteArray()))) }
    tags.cover?.let { items.write(box("covr", dataBox(if (tags.coverMime == "image/png") 14 else 13, it))) }
    return box("meta", ByteArray(4) + box("hdlr", ByteArray(8) + "mdirappl".toByteArray(Charsets.ISO_8859_1) + ByteArray(9)) + box("ilst", items.toByteArray()))
}
private fun dataBox(type: Int, payload: ByteArray) = box("data", ByteArray(8).also { put32(it, 0, type.toLong()) } + payload)
private fun shiftFragment(file: ByteArray, b: Box, delta: Int, after: Int) = file.copyOfRange(b.start, b.end).also { bytes ->
    if (b.type == "moof") {
        boxes(file, b.dataStart, b.end).filter { it.type == "traf" }.forEach { t -> boxes(file, t.dataStart, t.end).filter { it.type == "tfhd" && (u32(file, it.dataStart) and 1L) != 0L }.forEach { shiftOffset(bytes, it.dataStart + 8 - b.start, delta, after, true) } }
    } else {
        boxes(file, b.dataStart, b.end).filter { it.type == "tfra" }.forEach { tfra -> val base = tfra.dataStart - b.start; val wide = bytes[base].toInt() == 1; val sz = u32(bytes, base + 8).toInt(); val step = (if (wide) 16 else 8) + ((sz shr 4) and 3) + ((sz shr 2) and 3) + (sz and 3) + 3; for (i in 0 until u32(bytes, base + 12).toInt()) shiftOffset(bytes, base + 16 + i * step + if (wide) 8 else 4, delta, after, wide) }
    }
}
private fun shiftOffset(bytes: ByteArray, at: Int, delta: Int, after: Int, wide: Boolean) { val off = if (wide) u64(bytes, at) else u32(bytes, at); if (off > after) if (wide) put64(bytes, at, off + delta) else put32(bytes, at, off + delta) }
internal fun box(type: String, body: ByteArray) = ByteArray(8).also { put32(it, 0, (body.size + 8).toLong()); type.toByteArray(Charsets.ISO_8859_1).copyInto(it, 4) } + body
internal fun u32(b: ByteArray, at: Int) = (0 until 4).fold(0L) { acc, i -> (acc shl 8) or (b[at + i].toLong() and 0xFF) }
internal fun u64(b: ByteArray, at: Int) = (u32(b, at) shl 32) or u32(b, at + 4)
internal fun put32(b: ByteArray, at: Int, value: Long) = repeat(4) { b[at + it] = (value ushr (24 - 8 * it)).toByte() }
internal fun put64(b: ByteArray, at: Int, value: Long) { put32(b, at, value ushr 32); put32(b, at + 4, value and 0xFFFFFFFFL) }
internal fun OutputStream.le32(v: Int) = repeat(4) { write(v ushr (8 * it)) }
internal fun OutputStream.le64(v: Long) { le32(v.toInt()); le32((v ushr 32).toInt()) }
internal fun OutputStream.be32(v: Int) = repeat(4) { write(v ushr (24 - 8 * it)) }
