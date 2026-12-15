package app.sitara.music.core.data.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream

fun tagMp4(file: ByteArray, tags: SongTags): ByteArray = ByteArrayOutputStream(file.size + 1024).also { tagMp4(file, tags, it) }.toByteArray()

fun tagMp4(file: ByteArray, tags: SongTags, out: OutputStream) {
    val top = boxes(file, 0, file.size)
    val moov = top.firstOrNull { it.type == "moov" } ?: throw UnsupportedAudioException("No moov box")
    val newMoov = rebuildMoov(file, moov, tags, delta = 0)
    val delta = newMoov.size - moov.size
    val shifted = if (delta == 0) newMoov else rebuildMoov(file, moov, tags, delta)
    val rewritten = top.associateWith { box ->
        when {
            box === moov -> shifted
            box.start > moov.start && delta != 0 && box.type == "moof" -> shiftMoof(file, box, delta, moov.start)
            box.start > moov.start && delta != 0 && box.type == "mfra" -> shiftMfra(file, box, delta, moov.start)
            else -> null
        }
    }
    top.forEach { box -> rewritten[box]?.let(out::write) ?: out.write(file, box.start, box.size) }
}

internal class Box(val type: String, val start: Int, val size: Int, val headerSize: Int) {
    val dataStart get() = start + headerSize
    val end get() = start + size
}

internal fun boxes(file: ByteArray, from: Int, to: Int): List<Box> {
    if (from < 0 || to > file.size || from > to) throw UnsupportedAudioException("Bad box bounds")
    val list = mutableListOf<Box>()
    var pos = from
    while (pos + 8 <= to) {
        var size = u32(file, pos)
        var header = 8
        if (size == 1L) {
            if (to - pos < 16) throw UnsupportedAudioException("Truncated extended box header")
            size = u64(file, pos + 8)
            header = 16
        } else if (size == 0L) {
            size = (to - pos).toLong()
        }
        if (size < header || pos + size > to) throw UnsupportedAudioException("Bad box at $pos")
        list += Box(String(file, pos + 4, 4, Charsets.ISO_8859_1), pos, size.toInt(), header)
        pos += size.toInt()
    }
    if (pos != to) throw UnsupportedAudioException("Truncated box header")
    return list
}

private val CONTAINERS = setOf("moov", "trak", "mdia", "minf", "stbl", "edts", "dinf", "mvex", "udta")
private val WRITTEN = setOf("©nam", "©ART", "©alb", "©lyr", "covr")

private fun rebuildMoov(file: ByteArray, moov: Box, tags: SongTags, delta: Int): ByteArray {
    val body = ByteArrayOutputStream()
    var wroteUdta = false
    boxes(file, moov.dataStart, moov.end).forEach { child ->
        if (child.type == "udta") {
            body.write(rebuildUdta(file, child, tags))
            wroteUdta = true
        } else {
            body.write(copyShifted(file, child, delta, moov.start))
        }
    }
    if (!wroteUdta) body.write(box("udta", metaBox(tags, emptyList())))
    return box("moov", body.toByteArray())
}

private fun copyShifted(file: ByteArray, box: Box, delta: Int, after: Int): ByteArray {
    if (delta == 0) return file.copyOfRange(box.start, box.end)
    return when (box.type) {
        in CONTAINERS -> box(box.type, ByteArrayOutputStream().apply { boxes(file, box.dataStart, box.end).forEach { write(copyShifted(file, it, delta, after)) } }.toByteArray())
        "stco", "co64" -> file.copyOfRange(box.start, box.end).also { bytes ->
            val wide = box.type == "co64"
            val step = if (wide) 8 else 4
            for (i in 0 until u32(bytes, box.headerSize + 4).toInt()) shiftOffset(bytes, box.headerSize + 8 + step * i, delta, after, wide)
        }
        else -> file.copyOfRange(box.start, box.end)
    }
}

private fun rebuildUdta(file: ByteArray, udta: Box, tags: SongTags): ByteArray {
    val body = ByteArrayOutputStream()
    var kept = emptyList<Pair<String, ByteArray>>()
    boxes(file, udta.dataStart, udta.end).forEach { child ->
        if (child.type == "meta") {
            val ilst = boxes(file, child.dataStart + 4, child.end).firstOrNull { it.type == "ilst" }
            kept = ilst?.let { l -> boxes(file, l.dataStart, l.end).map { it.type to file.copyOfRange(it.start, it.end) } }.orEmpty()
        } else {
            body.write(file, child.start, child.size)
        }
    }
    body.write(metaBox(tags, kept))
    return box("udta", body.toByteArray())
}

private fun metaBox(tags: SongTags, kept: List<Pair<String, ByteArray>>): ByteArray {
    val items = ByteArrayOutputStream()
    kept.filter { it.first !in WRITTEN }.forEach { items.write(it.second) }
    listOf("©nam" to tags.title, "©ART" to tags.artist, "©alb" to tags.album, "©lyr" to tags.lyrics).forEach { (k, v) ->
        if (!v.isNullOrBlank()) items.write(box(k, dataBox(1, v.toByteArray())))
    }
    tags.cover?.let { items.write(box("covr", dataBox(if (tags.coverMime == "image/png") 14 else 13, it))) }
    val handler = ByteArray(8) + "mdirappl".toByteArray(Charsets.ISO_8859_1) + ByteArray(9)
    return box("meta", ByteArray(4) + box("hdlr", handler) + box("ilst", items.toByteArray()))
}

private fun dataBox(type: Int, payload: ByteArray): ByteArray = box("data", ByteArray(8).also { put32(it, 0, type.toLong()) } + payload)

private fun shiftMoof(file: ByteArray, moof: Box, delta: Int, after: Int): ByteArray = file.copyOfRange(moof.start, moof.end).also { bytes ->
    boxes(file, moof.dataStart, moof.end).filter { it.type == "traf" }.forEach { traf ->
        boxes(file, traf.dataStart, traf.end).filter { it.type == "tfhd" }.forEach { tfhd ->
            if ((u32(file, tfhd.dataStart) and 1L) != 0L) shiftOffset(bytes, tfhd.dataStart + 8 - moof.start, delta, after, wide = true)
        }
    }
}

private fun shiftMfra(file: ByteArray, mfra: Box, delta: Int, after: Int): ByteArray = file.copyOfRange(mfra.start, mfra.end).also { bytes ->
    boxes(file, mfra.dataStart, mfra.end).filter { it.type == "tfra" }.forEach { tfra ->
        val base = tfra.dataStart - mfra.start
        val wide = bytes[base].toInt() == 1
        val sizes = u32(bytes, base + 8).toInt()
        val entrySize = (if (wide) 16 else 8) + ((sizes shr 4) and 3) + ((sizes shr 2) and 3) + (sizes and 3) + 3
        for (i in 0 until u32(bytes, base + 12).toInt()) shiftOffset(bytes, base + 16 + i * entrySize + if (wide) 8 else 4, delta, after, wide)
    }
}

private fun shiftOffset(bytes: ByteArray, at: Int, delta: Int, after: Int, wide: Boolean) {
    val off = if (wide) u64(bytes, at) else u32(bytes, at)
    if (off > after) {
        if (wide) put64(bytes, at, off + delta) else put32(bytes, at, off + delta)
    }
}

internal fun box(type: String, body: ByteArray): ByteArray =
    ByteArray(8).also { put32(it, 0, (body.size + 8).toLong()); type.toByteArray(Charsets.ISO_8859_1).copyInto(it, 4) } + body

internal fun u32(b: ByteArray, at: Int): Long =
    ((b[at].toLong() and 0xFF) shl 24) or ((b[at + 1].toLong() and 0xFF) shl 16) or ((b[at + 2].toLong() and 0xFF) shl 8) or (b[at + 3].toLong() and 0xFF)

internal fun u64(b: ByteArray, at: Int): Long = (u32(b, at) shl 32) or u32(b, at + 4)

private fun put32(b: ByteArray, at: Int, value: Long) = repeat(4) { b[at + it] = (value ushr (24 - 8 * it)).toByte() }

private fun put64(b: ByteArray, at: Int, value: Long) {
    put32(b, at, value ushr 32)
    put32(b, at + 4, value and 0xFFFFFFFFL)
}
