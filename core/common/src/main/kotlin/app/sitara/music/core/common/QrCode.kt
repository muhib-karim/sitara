package app.sitara.music.core.common

import kotlin.math.abs

enum class QrEcc(internal val formatBits: Int, internal val ordinalInTables: Int) { L(1, 0), M(0, 1), Q(3, 2), H(2, 3) }

class QrCode private constructor(val version: Int, val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]

    companion object {
        fun encode(text: String, ecc: QrEcc = QrEcc.M): QrCode {
            val data = text.toByteArray()
            val version = (1..40).firstOrNull { v -> 4 + (if (v <= 9) 8 else 16) + data.size * 8 <= dataCodewords(v, ecc) * 8 }
                ?: throw IllegalArgumentException("Too long for a QR code: ${data.size} bytes")
            val codewords = withErrorCorrection(dataBits(data, version, ecc), version, ecc)
            val b = Builder(version).apply { drawFunctionPatterns(); placeData(codewords) }
            val best = (0 until 8).minBy { m -> b.applyMask(m); b.drawFormat(ecc, m); b.penalty().also { b.applyMask(m) } }
            b.applyMask(best); b.drawFormat(ecc, best)
            return QrCode(version, b.size, b.dark)
        }

        private fun dataBits(data: ByteArray, version: Int, ecc: QrEcc): ByteArray {
            val bits = ArrayList<Boolean>()
            fun push(v: Int, len: Int) { for (i in len - 1 downTo 0) bits += (v ushr i) and 1 == 1 }
            push(0b0100, 4); push(data.size, if (version <= 9) 8 else 16)
            data.forEach { push(it.toInt() and 0xFF, 8) }
            val cap = dataCodewords(version, ecc) * 8
            push(0, minOf(4, cap - bits.size)); push(0, (8 - bits.size % 8) % 8)
            var pad = 0xEC
            while (bits.size < cap) { push(pad, 8); pad = pad xor (0xEC xor 0x11) }
            return ByteArray(bits.size / 8) { i -> (0 until 8).fold(0) { acc, j -> (acc shl 1) or if (bits[i * 8 + j]) 1 else 0 }.toByte() }
        }

        private fun withErrorCorrection(data: ByteArray, version: Int, ecc: QrEcc): ByteArray {
            val blocks = ECC_BLOCKS[ecc.ordinalInTables][version]; val eccLen = ECC_PER_BLOCK[ecc.ordinalInTables][version]
            val raw = rawDataModules(version) / 8; val shortBlocks = blocks - raw % blocks; val shortLen = raw / blocks
            val divisor = rsDivisor(eccLen); var off = 0
            val dataBlocks = List(blocks) { i -> val len = shortLen - eccLen + if (i < shortBlocks) 0 else 1; data.copyOfRange(off, off + len).also { off += len } }
            val eccBlocks = dataBlocks.map { rsRemainder(it, divisor) }
            val out = ArrayList<Byte>(raw)
            for (i in 0 until shortLen - eccLen + 1) dataBlocks.forEach { if (i < it.size) out += it[i] }
            for (i in 0 until eccLen) eccBlocks.forEach { out += it[i] }
            return out.toByteArray()
        }

        internal fun dataCodewords(version: Int, ecc: QrEcc) =
            rawDataModules(version) / 8 - ECC_PER_BLOCK[ecc.ordinalInTables][version] * ECC_BLOCKS[ecc.ordinalInTables][version]

        private fun rawDataModules(v: Int): Int {
            var res = (16 * v + 128) * v + 64
            if (v >= 2) { val a = v / 7 + 2; res -= (25 * a - 10) * a - 55; if (v >= 7) res -= 36 }
            return res
        }

        private fun rsDivisor(degree: Int): IntArray {
            val res = IntArray(degree).also { it[degree - 1] = 1 }; var root = 1
            repeat(degree) {
                for (j in 0 until degree) { res[j] = gfMul(res[j], root); if (j + 1 < degree) res[j] = res[j] xor res[j + 1] }
                root = gfMul(root, 0x02)
            }
            return res
        }

        private fun rsRemainder(data: ByteArray, divisor: IntArray): ByteArray {
            val res = IntArray(divisor.size)
            for (b in data) {
                val factor = (b.toInt() and 0xFF) xor res[0]
                System.arraycopy(res, 1, res, 0, res.size - 1); res[res.size - 1] = 0
                for (i in res.indices) res[i] = res[i] xor gfMul(divisor[i], factor)
            }
            return ByteArray(res.size) { res[it].toByte() }
        }

        private fun gfMul(x: Int, y: Int): Int {
            var z = 0
            for (i in 7 downTo 0) z = ((z shl 1) xor ((z ushr 7) * 0x11D)) xor (((y ushr i) and 1) * x)
            return z
        }

        private val ECC_PER_BLOCK = arrayOf(
            intArrayOf(-1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 10, 16, 26, 18, 24, 16, 18, 22, 22, 26, 30, 22, 22, 24, 24, 28, 28, 26, 26, 26, 26, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28),
            intArrayOf(-1, 13, 22, 18, 26, 18, 24, 18, 22, 20, 24, 28, 26, 24, 20, 30, 24, 28, 28, 26, 30, 28, 30, 30, 30, 30, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
            intArrayOf(-1, 17, 28, 22, 16, 22, 28, 26, 26, 24, 28, 24, 28, 22, 24, 24, 30, 28, 28, 26, 28, 30, 24, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30),
        )
        private val ECC_BLOCKS = arrayOf(
            intArrayOf(-1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25),
            intArrayOf(-1, 1, 1, 1, 2, 2, 4, 4, 4, 5, 5, 5, 8, 9, 9, 10, 10, 11, 13, 14, 16, 17, 17, 18, 20, 21, 23, 25, 26, 28, 29, 31, 33, 35, 37, 38, 40, 43, 45, 47, 49),
            intArrayOf(-1, 1, 1, 2, 2, 4, 4, 6, 6, 8, 8, 8, 10, 12, 16, 12, 17, 16, 18, 21, 20, 23, 23, 25, 27, 29, 34, 34, 35, 38, 40, 43, 45, 48, 51, 53, 56, 59, 62, 65, 68),
            intArrayOf(-1, 1, 1, 2, 4, 4, 4, 5, 6, 8, 8, 11, 11, 16, 16, 18, 16, 19, 21, 25, 25, 25, 34, 30, 32, 35, 37, 40, 42, 45, 48, 51, 54, 57, 60, 63, 66, 70, 74, 77, 81),
        )
    }

    private class Builder(val version: Int) {
        val size = version * 4 + 17
        val dark = BooleanArray(size * size)
        private val function = BooleanArray(size * size)

        private fun set(x: Int, y: Int, value: Boolean) { dark[y * size + x] = value; function[y * size + x] = true }

        fun drawFunctionPatterns() {
            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
                for (dy in -4..4) {
                    for (dx in -4..4) {
                        val x = cx + dx; val y = cy + dy
                        if (x in 0 until size && y in 0 until size) set(x, y, maxOf(abs(dx), abs(dy)).let { it != 2 && it != 4 })
                    }
                }
            }
            val pos = if (version == 1) {
                IntArray(0)
            } else {
                val c = version / 7 + 2; val step = if (version == 32) 26 else (version * 4 + c * 2 + 1) / (c * 2 - 2) * 2
                IntArray(c) { i -> if (i == 0) 6 else size - 7 - (c - 1 - i) * step }
            }
            for (i in pos.indices) {
                for (j in pos.indices) {
                    if (!((i == 0 && j == 0) || (i == 0 && j == pos.lastIndex) || (i == pos.lastIndex && j == 0))) {
                        for (dy in -2..2) for (dx in -2..2) set(pos[i] + dx, pos[j] + dy, maxOf(abs(dx), abs(dy)) != 1)
                    }
                }
            }
            drawFormat(QrEcc.L, 0)
            if (version >= 7) {
                var rem = version; repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
                val bits = version shl 12 or rem
                for (i in 0 until 18) { val bit = (bits ushr i) and 1 != 0; val a = size - 11 + i % 3; val b = i / 3; set(a, b, bit); set(b, a, bit) }
            }
        }

        fun drawFormat(ecc: QrEcc, mask: Int) {
            val data = ecc.formatBits shl 3 or mask; var rem = data
            repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = (data shl 10 or rem) xor 0x5412
            fun bit(i: Int) = (bits ushr i) and 1 != 0
            for (i in 0..5) set(8, i, bit(i))
            set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8))
            for (i in 9 until 15) set(14 - i, 8, bit(i))
            for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) set(8, size - 15 + i, bit(i))
            set(8, size - 8, true)
        }

        fun placeData(codewords: ByteArray) {
            var i = 0; var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5
                val up = (right + 1) and 2 == 0
                for (v in 0 until size) {
                    val y = if (up) size - 1 - v else v
                    for (j in 0..1) {
                        val x = right - j
                        if (!function[y * size + x] && i < codewords.size * 8) {
                            dark[y * size + x] = (codewords[i ushr 3].toInt() ushr (7 - (i and 7))) and 1 != 0; i++
                        }
                    }
                }
                right -= 2
            }
        }

        fun applyMask(mask: Int) {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val flip = when (mask) {
                        0 -> (x + y) % 2 == 0; 1 -> y % 2 == 0; 2 -> x % 3 == 0; 3 -> (x + y) % 3 == 0
                        4 -> (x / 3 + y / 2) % 2 == 0; 5 -> x * y % 2 + x * y % 3 == 0; 6 -> (x * y % 2 + x * y % 3) % 2 == 0
                        else -> ((x + y) % 2 + x * y % 3) % 2 == 0
                    }
                    if (flip && !function[y * size + x]) dark[y * size + x] = !dark[y * size + x]
                }
            }
        }

        fun penalty(): Int {
            var pts = 0
            fun at(x: Int, y: Int) = dark[y * size + x]
            for (horiz in listOf(true, false)) {
                for (a in 0 until size) {
                    var run = 1
                    for (b in 1 until size) {
                        if (if (horiz) at(b, a) == at(b - 1, a) else at(a, b) == at(a, b - 1)) run++ else { if (run >= 5) pts += run - 2; run = 1 }
                    }
                    if (run >= 5) pts += run - 2
                    for (b in 0..size - 11) {
                        val w = BooleanArray(11) { k -> if (horiz) at(b + k, a) else at(a, b + k) }
                        if (w.contentEquals(FINDER_LIKE) || w.contentEquals(FINDER_LIKE_REV)) pts += 40
                    }
                }
            }
            for (y in 0 until size - 1) {
                for (x in 0 until size - 1) {
                    val c = at(x, y); if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) pts += 3
                }
            }
            val total = size * size
            return pts + ((abs(dark.count { it } * 20 - total * 10) + total - 1) / total - 1).coerceAtLeast(0) * 10
        }

        private companion object {
            val FINDER_LIKE = booleanArrayOf(true, false, true, true, true, false, true, false, false, false, false)
            val FINDER_LIKE_REV = FINDER_LIKE.reversedArray()
        }
    }
}
