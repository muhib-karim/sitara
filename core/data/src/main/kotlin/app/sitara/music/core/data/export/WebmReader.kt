package app.sitara.music.core.data.export

internal class Frame(val offset: Int, val length: Int)

internal class WebmAudio(val codecId: String, val codecPrivate: ByteArray?, val frames: List<Frame>, val discardSamples: Long)

internal object WebmReader {
    private const val EBML = 0x1A45DFA3L
    private const val SEGMENT = 0x18538067L
    private const val TRACKS = 0x1654AE6BL
    private const val TRACK_ENTRY = 0xAEL
    private const val TRACK_NUMBER = 0xD7L
    private const val TRACK_TYPE = 0x83L
    private const val CODEC_ID = 0x86L
    private const val CODEC_PRIVATE = 0x63A2L
    private const val CLUSTER = 0x1F43B675L
    private const val SIMPLE_BLOCK = 0xA3L
    private const val BLOCK_GROUP = 0xA0L
    private const val BLOCK = 0xA1L
    private const val DISCARD_PADDING = 0x75A2L
    private const val AUDIO_TRACK = 2L
    private val SEGMENT_CHILDREN = setOf(0x114D9B74L, 0x1549A966L, TRACKS, CLUSTER, 0x1C53BB6BL, 0x1941A469L, 0x1043A770L, 0x1254C367L)

    private class Element(val id: Long, val dataStart: Int, val dataEnd: Int)

    fun read(bytes: ByteArray): WebmAudio {
        val header = element(bytes, 0, bytes.size) ?: throw UnsupportedAudioException("Empty file")
        if (header.id != EBML) throw UnsupportedAudioException("Not a WebM file")
        var pos = header.dataEnd
        while (pos < bytes.size) {
            val e = element(bytes, pos, bytes.size) ?: break
            if (e.id == SEGMENT) return segment(bytes, e)
            pos = e.dataEnd
        }
        throw UnsupportedAudioException("No segment")
    }

    private fun segment(bytes: ByteArray, segment: Element): WebmAudio {
        var track: Long? = null
        var codecId: String? = null
        var codecPrivate: ByteArray? = null
        val frames = mutableListOf<Frame>()
        var discardNs = 0L
        fun block(start: Int, end: Int) {
            val number = track?.let { vint(bytes, start) }?.takeIf { it.first == track } ?: return
            val at = start + number.second + 3
            if (at <= end) frames += laced(bytes, at, end, (bytes[at - 1].toInt() shr 1) and 3)
        }
        children(bytes, segment).forEach { e ->
            when (e.id) {
                TRACKS -> if (track == null) {
                    children(bytes, e).filter { it.id == TRACK_ENTRY }.forEach { entry ->
                        if (track != null) return@forEach
                        val fields = children(bytes, entry)
                        if (fields.firstOrNull { it.id == TRACK_TYPE }?.let { uint(bytes, it) } == AUDIO_TRACK) {
                            track = fields.firstOrNull { it.id == TRACK_NUMBER }?.let { uint(bytes, it) }
                            codecId = fields.firstOrNull { it.id == CODEC_ID }?.let { String(bytes, it.dataStart, it.dataEnd - it.dataStart, Charsets.US_ASCII).trimEnd('\u0000') }
                            codecPrivate = fields.firstOrNull { it.id == CODEC_PRIVATE }?.let { bytes.copyOfRange(it.dataStart, it.dataEnd) }
                        }
                    }
                }
                CLUSTER -> children(bytes, e).forEach { c ->
                    when (c.id) {
                        SIMPLE_BLOCK -> block(c.dataStart, c.dataEnd)
                        BLOCK_GROUP -> children(bytes, c).forEach { p ->
                            if (p.id == BLOCK) block(p.dataStart, p.dataEnd)
                            if (p.id == DISCARD_PADDING) discardNs = sint(bytes, p)
                        }
                    }
                }
            }
        }
        return WebmAudio(codecId ?: throw UnsupportedAudioException("No audio track"), codecPrivate, frames, (discardNs.coerceAtLeast(0) * 48_000L) / 1_000_000_000L)
    }

    private fun laced(bytes: ByteArray, start: Int, end: Int, lacing: Int): List<Frame> {
        if (lacing == 0) return listOf(Frame(start, end - start))
        if (start >= end) throw UnsupportedAudioException("Bad lacing")
        var at = start
        val count = (bytes[at++].toInt() and 0xFF) + 1
        val sizes = LongArray(count)
        when (lacing) {
            1 -> for (i in 0 until count - 1) {
                var size = 0L
                do {
                    if (at >= end) throw UnsupportedAudioException("Bad lacing")
                    val b = bytes[at++].toInt() and 0xFF
                    size += b
                } while (b == 255)
                sizes[i] = size
            }
            3 -> {
                val first = vint(bytes, at) ?: throw UnsupportedAudioException("Bad lacing")
                sizes[0] = first.first
                at += first.second
                for (i in 1 until count - 1) {
                    val diff = vint(bytes, at) ?: throw UnsupportedAudioException("Bad lacing")
                    sizes[i] = sizes[i - 1] + diff.first - ((1L shl (7 * diff.second - 1)) - 1)
                    at += diff.second
                }
            }
            2 -> {
                val each = ((end - at) / count).toLong()
                for (i in 0 until count - 1) sizes[i] = each
            }
        }
        sizes[count - 1] = (end - at) - sizes.take(count - 1).sum()
        return sizes.map { size ->
            if (size < 0 || at + size > end) throw UnsupportedAudioException("Bad lacing")
            Frame(at, size.toInt()).also { at += size.toInt() }
        }
    }

    private fun children(bytes: ByteArray, parent: Element): List<Element> = buildList {
        var pos = parent.dataStart
        while (pos < parent.dataEnd) {
            val e = element(bytes, pos, parent.dataEnd) ?: break
            add(e)
            pos = e.dataEnd
        }
    }

    private fun element(bytes: ByteArray, pos: Int, limit: Int): Element? {
        if (pos >= limit) return null
        val id = varInt(bytes, pos, 4, true) ?: throw UnsupportedAudioException("Bad element id")
        val size = vint(bytes, pos + id.second) ?: throw UnsupportedAudioException("Bad element size")
        val dataStart = pos + id.second + size.second
        val unknown = size.first == (1L shl (7 * size.second)) - 1
        if (dataStart > limit || (!unknown && size.first > limit.toLong() - dataStart)) throw UnsupportedAudioException("Truncated element")
        if (unknown && id.first != SEGMENT && id.first != CLUSTER) throw UnsupportedAudioException("Unknown leaf size")
        val dataEnd = if (unknown) unknownEnd(bytes, dataStart, limit, id.first) else (dataStart + size.first).toInt()
        return Element(id.first, dataStart, dataEnd)
    }

    private fun unknownEnd(bytes: ByteArray, start: Int, limit: Int, id: Long): Int {
        val stop = if (id == SEGMENT) emptySet() else SEGMENT_CHILDREN
        var pos = start
        while (pos < limit) {
            val child = varInt(bytes, pos, 4, true) ?: return limit
            if (child.first in stop) return pos
            val size = vint(bytes, pos + child.second) ?: return limit
            if (size.first == (1L shl (7 * size.second)) - 1) return limit
            pos = (pos + child.second + size.second + size.first).coerceAtMost(limit.toLong()).toInt()
        }
        return limit
    }

    private fun vint(bytes: ByteArray, pos: Int) = varInt(bytes, pos, 8, false)

    private fun varInt(bytes: ByteArray, pos: Int, maxLen: Int, keepMarker: Boolean): Pair<Long, Int>? {
        if (pos >= bytes.size) return null
        val first = bytes[pos].toInt() and 0xFF
        val len = Integer.numberOfLeadingZeros(first) - 23
        if (first == 0 || len > maxLen || pos + len > bytes.size) return null
        var value = (if (keepMarker) first else first and (0xFF shr len)).toLong()
        for (i in 1 until len) value = (value shl 8) or (bytes[pos + i].toLong() and 0xFF)
        return value to len
    }

    private fun uint(bytes: ByteArray, e: Element): Long {
        var value = 0L
        for (i in e.dataStart until e.dataEnd) value = (value shl 8) or (bytes[i].toLong() and 0xFF)
        return value
    }

    private fun sint(bytes: ByteArray, e: Element): Long {
        val len = e.dataEnd - e.dataStart
        if (len == 0) return 0
        val shift = 64 - 8 * len
        return (uint(bytes, e) shl shift) shr shift
    }
}
