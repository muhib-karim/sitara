package app.sitara.music.core.data.export

import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.util.Base64

fun webmOpusToOgg(webm: ByteArray, output: OutputStream, tags: SongTags) {
    val audio = WebmReader.read(webm)
    if (audio.codecId != "A_OPUS") throw UnsupportedAudioException("Not Opus: ${audio.codecId}")
    val head = audio.codecPrivate?.takeIf { it.size >= 19 && String(it, 0, 8, Charsets.US_ASCII) == "OpusHead" }
        ?: throw UnsupportedAudioException("No OpusHead")
    OggStream(output, serial = SERIAL).apply {
        page(listOf(head), granule = 0, first = true)
        page(listOf(opusTags(tags)), granule = 0)
        var granule = 0L
        val pending = mutableListOf<ByteArray>()
        var pendingBytes = 0
        audio.frames.forEachIndexed { index, range ->
            val frame = webm.copyOfRange(range.offset, range.offset + range.length)
            granule += opusSamples(frame)
            pending += frame
            pendingBytes += frame.size
            val last = index == audio.frames.lastIndex
            if (last || pendingBytes >= PAGE_TARGET_BYTES || pending.size >= PAGE_MAX_PACKETS) {
                page(pending.toList(), if (last) (granule - audio.discardSamples).coerceAtLeast(0) else granule, last = last)
                pending.clear()
                pendingBytes = 0
            }
        }
        if (audio.frames.isEmpty()) page(emptyList(), 0, last = true)
    }
}

fun isOpusWebm(webm: ByteArray): Boolean = try {
    WebmReader.read(webm).codecId == "A_OPUS"
} catch (_: UnsupportedAudioException) {
    false
} catch (_: IndexOutOfBoundsException) {
    false
}

internal fun opusTags(tags: SongTags): ByteArray {
    val comments = buildList {
        if (tags.title.isNotBlank()) add("TITLE=${tags.title}")
        if (tags.artist.isNotBlank()) add("ARTIST=${tags.artist}")
        if (tags.album.isNotBlank()) add("ALBUM=${tags.album}")
        tags.lyrics?.takeIf { it.isNotBlank() }?.let { add("LYRICS=$it") }
        tags.cover?.let { add("METADATA_BLOCK_PICTURE=" + Base64.getEncoder().encodeToString(flacPicture(it, tags.coverMime ?: "image/jpeg"))) }
    }
    return ByteArrayOutputStream().apply {
        write("OpusTags".toByteArray(Charsets.US_ASCII))
        val vendor = VENDOR.toByteArray()
        le32(vendor.size)
        write(vendor)
        le32(comments.size)
        comments.forEach { c ->
            val b = c.toByteArray()
            le32(b.size)
            write(b)
        }
    }.toByteArray()
}

internal fun flacPicture(picture: ByteArray, mime: String): ByteArray = ByteArrayOutputStream().apply {
    val (width, height) = pictureSize(picture)
    val mimeBytes = mime.toByteArray(Charsets.US_ASCII)
    be32(FRONT_COVER)
    be32(mimeBytes.size)
    write(mimeBytes)
    be32(0)
    be32(width)
    be32(height)
    be32(24)
    be32(0)
    be32(picture.size)
    write(picture)
}.toByteArray()

internal fun opusSamples(packet: ByteArray): Int {
    if (packet.isEmpty()) return 0
    val toc = packet[0].toInt() and 0xFF
    val config = toc shr 3
    val frameSamples = when {
        config < 12 -> intArrayOf(480, 960, 1920, 2880)[config % 4]
        config < 16 -> intArrayOf(480, 960)[config % 2]
        else -> intArrayOf(120, 240, 480, 960)[config % 4]
    }
    val frames = when (toc and 3) {
        0 -> 1
        3 -> if (packet.size > 1) packet[1].toInt() and 0x3F else 0
        else -> 2
    }
    return frameSamples * frames
}

internal class OggStream(private val output: OutputStream, private val serial: Int) {
    private var sequence = 0

    fun page(packets: List<ByteArray>, granule: Long, first: Boolean = false, last: Boolean = false) {
        val lacing = ByteArrayOutputStream()
        val body = ByteArrayOutputStream()
        var segments = 0
        var startsContinued = false
        fun flush(granuleOfPage: Long, isLast: Boolean) {
            val flags = (if (startsContinued) 1 else 0) or (if (first && sequence == 0) 2 else 0) or (if (isLast) 4 else 0)
            writePage(flags, granuleOfPage, lacing.toByteArray(), body.toByteArray())
            lacing.reset()
            body.reset()
            segments = 0
            startsContinued = false
        }
        packets.forEach { packet ->
            var offset = 0
            while (true) {
                val chunk = minOf(255, packet.size - offset)
                if (segments == 255) {
                    flush(-1, isLast = false)
                    startsContinued = true
                }
                lacing.write(chunk)
                body.write(packet, offset, chunk)
                segments++
                offset += chunk
                if (chunk < 255) break
            }
        }
        flush(granule, last)
    }

    private fun writePage(flags: Int, granule: Long, lacing: ByteArray, body: ByteArray) {
        val bytes = ByteArrayOutputStream().apply {
            write("OggS".toByteArray(Charsets.US_ASCII))
            write(0)
            write(flags)
            le64(granule)
            le32(serial)
            le32(sequence++)
            le32(0)
            write(lacing.size)
            write(lacing)
            write(body)
        }.toByteArray()
        val crc = oggCrc(bytes)
        repeat(4) { bytes[22 + it] = (crc ushr (8 * it)).toByte() }
        output.write(bytes)
    }
}

internal fun oggCrc(bytes: ByteArray): Int {
    var crc = 0
    for (b in bytes) crc = (crc shl 8) xor CRC_TABLE[((crc ushr 24) xor (b.toInt() and 0xFF)) and 0xFF]
    return crc
}

private val CRC_TABLE = IntArray(256) { i ->
    var r = i shl 24
    repeat(8) { r = if (r and 0x80000000.toInt() != 0) (r shl 1) xor 0x04C11DB7 else r shl 1 }
    r
}

private fun OutputStream.le32(v: Int) = repeat(4) { write(v ushr (8 * it)) }

private fun OutputStream.le64(v: Long) {
    le32(v.toInt())
    le32((v ushr 32).toInt())
}

private fun OutputStream.be32(v: Int) = repeat(4) { write(v ushr (24 - 8 * it)) }

private const val SERIAL = 0x53495441
private const val VENDOR = "Sitara"
private const val FRONT_COVER = 3
private const val PAGE_TARGET_BYTES = 4_000
private const val PAGE_MAX_PACKETS = 50
