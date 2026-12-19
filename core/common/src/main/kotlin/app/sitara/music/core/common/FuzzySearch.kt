package app.sitara.music.core.common

import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.text.Normalizer
import kotlin.coroutines.CoroutineContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface Outcome<out T> {
    data class Success<T>(val value: T) : Outcome<T>
    data class Failure(val error: Throwable) : Outcome<Nothing>
}

inline fun <T> outcomeOf(block: () -> T): Outcome<T> = try { Outcome.Success(block()) } catch (e: CancellationException) { throw e } catch (e: Exception) { Outcome.Failure(e) }

fun formatDuration(ms: Long): String { val t = ms.coerceAtLeast(0) / 1000; val h = t / 3600; val m = (t % 3600) / 60; val s = t % 60; return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s) }
fun formatListening(ms: Long): String { val total = ms.coerceAtLeast(0) / 60_000; val h = total / 60; val m = total % 60; return when { h == 0L -> "$m min"; m == 0L -> "$h h"; else -> "$h h $m min" } }
fun formatBytes(bytes: Long): String = when (val b = bytes.coerceAtLeast(0)) { in 0 until 999_500 -> "${(b + 500) / 1000} kB"; in 999_500 until 999_950_000 -> "%.1f MB".format(b / 1e6); else -> "%.1f GB".format(b / 1e9) }

data class CacheStats(val hits: Long, val misses: Long, val coalesced: Long, val staleFallbacks: Long, val size: Int)

class InstantCatalogueCache<K : Any, V : Any>(
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES,
    private val freshTtl: Duration = DEFAULT_FRESH_TTL,
    private val staleTtl: Duration = DEFAULT_STALE_TTL,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    init {
        require(maxEntries > 0) { "maxEntries must be positive: $maxEntries" }
        require(freshTtl >= Duration.ZERO) { "freshTtl must not be negative: $freshTtl" }
        require(staleTtl >= freshTtl) { "staleTtl ($staleTtl) must be >= freshTtl ($freshTtl)" }
    }

    private class Entry<V : Any>(val value: V, val storedAt: TimeMark)
    private class Flight<V : Any>(val deferred: CompletableDeferred<V>, val job: Job, var waiters: Int, var invalidated: Boolean = false)

    private val lock = Any(); private val cache = LinkedHashMap<K, Entry<V>>(minOf(maxEntries + 1, 64), 0.75f, true); private val inFlight = HashMap<K, Flight<V>>()
    private var hits = 0L; private var misses = 0L; private var coalesced = 0L; private var staleFallbacks = 0L

    val stats: CacheStats get() = synchronized(lock) { cache.entries.removeIf { it.value.storedAt.elapsedNow() >= staleTtl }; CacheStats(hits, misses, coalesced, staleFallbacks, cache.size) }

    suspend fun getOrLoad(key: K, loader: suspend () -> V): V {
        val ctx = currentCoroutineContext().apply { ensureActive() }; var jobToStart: Job? = null; var flight: Flight<V>? = null
        val fresh = synchronized(lock) {
            cache[key]?.let { e -> val age = e.storedAt.elapsedNow(); if (age < freshTtl) { hits++; return@synchronized e.value }; if (age >= staleTtl) cache.remove(key) }
            val active = inFlight[key]
            if (active != null && !active.invalidated && !active.deferred.isCompleted) { active.waiters++; coalesced++; flight = active } else { misses++; startFlightLocked(key, ctx, loader).also { flight = it; jobToStart = it.job } }
            null
        }
        if (fresh != null) return fresh; val joined = requireNotNull(flight)
        return try { jobToStart?.start(); joined.deferred.await() } catch (e: CancellationException) { currentCoroutineContext().ensureActive(); staleFallback(key) ?: throw e } catch (t: Throwable) { staleFallback(key) ?: throw t } finally {
            synchronized(lock) {
                joined.waiters = (joined.waiters - 1).coerceAtLeast(0)
                if (joined.waiters == 0 && !joined.deferred.isCompleted) { joined.invalidated = true; if (inFlight[key] === joined) inFlight.remove(key); joined.job } else null
            }?.cancel()
        }
    }

    fun peek(key: K): V? = synchronized(lock) {
        val e = cache[key] ?: return@synchronized null; val age = e.storedAt.elapsedNow()
        when { age < freshTtl -> e.value; age >= staleTtl -> { cache.remove(key); null }; else -> null }
    }

    fun put(key: K, value: V) { val now = timeSource.markNow(); synchronized(lock) { inFlight.remove(key)?.invalidated = true; putLocked(key, Entry(value, now)) } }
    fun invalidate(key: K) = synchronized(lock) { cache.remove(key); inFlight.remove(key)?.invalidated = true }
    fun clear() = synchronized(lock) { cache.clear(); inFlight.values.forEach { it.invalidated = true }; inFlight.clear() }

    private fun startFlightLocked(key: K, callerContext: CoroutineContext, loader: suspend () -> V): Flight<V> {
        val deferred = CompletableDeferred<V>(); lateinit var entry: Flight<V>
        val job = CoroutineScope(callerContext.minusKey(Job)).launch(start = CoroutineStart.LAZY) {
            try {
                val loaded = loader(); val storedAt = timeSource.markNow()
                synchronized(lock) { if (!entry.invalidated) { putLocked(key, Entry(loaded, storedAt)); if (inFlight[key] === entry) inFlight.remove(key) } }
                deferred.complete(loaded)
            } catch (e: CancellationException) {
                synchronized(lock) { if (inFlight[key] === entry) inFlight.remove(key) }
                if (!isActive) { deferred.cancel(e); throw e } else deferred.completeExceptionally(e)
            } catch (t: Throwable) { synchronized(lock) { if (inFlight[key] === entry) inFlight.remove(key) }; deferred.completeExceptionally(t) }
        }
        return Flight(deferred, job, 1).also { entry = it; inFlight[key] = it }
    }

    private fun staleFallback(key: K): V? = synchronized(lock) { cache[key]?.let { if (it.storedAt.elapsedNow() < staleTtl) { staleFallbacks++; it.value } else { cache.remove(key); null } } }
    private fun putLocked(key: K, entry: Entry<V>) { cache[key] = entry; while (cache.size > maxEntries) cache.remove(cache.entries.iterator().next().key) }

    companion object { const val DEFAULT_MAX_ENTRIES = 128; val DEFAULT_FRESH_TTL: Duration = 5.minutes; val DEFAULT_STALE_TTL: Duration = 30.minutes }
}

data class Oklch(val l: Float, val c: Float, val h: Float)

data class OklchThemeColors(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int, val mesh: IntArray) {
    override fun equals(other: Any?): Boolean = this === other || (other is OklchThemeColors && accent == other.accent && onAccent == other.onAccent && backdropTop == other.backdropTop && backdropBottom == other.backdropBottom && content == other.content && mesh.contentEquals(other.mesh))
    override fun hashCode(): Int { var r = accent; r = 31 * r + onAccent; r = 31 * r + backdropTop; r = 31 * r + backdropBottom; r = 31 * r + content; return 31 * r + mesh.contentHashCode() }
}

object OklchPalette {
    private const val WHITE = 0xFFFFFFFF.toInt(); private const val NEAR_BLACK = 0xFF080808.toInt(); private const val BLACK = 0xFF000000.toInt(); private const val NEUTRAL_OK_CHROMA = 0.02f
    private val SRGB_TO_LINEAR = DoubleArray(256) { ch -> (ch / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) } }

    fun srgbToOklch(argb: Int): Oklch {
        val r = toLinear((argb shr 16) and 0xFF); val g = toLinear((argb shr 8) and 0xFF); val b = toLinear(argb and 0xFF)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b); val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b); val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val okL = (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s).toFloat().coerceIn(0f, 1f)
        val okA = (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s).toFloat(); val okB = (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s).toFloat()
        val c = hypot(okA, okB); val h = if (c < 1e-5f) 0f else ((atan2(okB, okA) * 180f / PI.toFloat()) + 360f) % 360f
        return Oklch(okL, if (c < 1e-5f) 0f else c, h)
    }

    fun oklchToSrgb(oklch: Oklch): Int = oklchToSrgb(oklch.l, oklch.c, oklch.h)

    fun oklchToSrgb(l: Float, c: Float, h: Float): Int {
        val ll = l.coerceIn(0f, 1f).toDouble(); val rad = h * (PI / 180.0); val cosH = cos(rad); val sinH = sin(rad)
        var rr = 0.0; var rg = 0.0; var rb = 0.0
        fun eval(ch: Double): Boolean {
            val a = ch * cosH; val b = ch * sinH; val l1 = ll + 0.3963377774 * a + 0.2158037573 * b; val m1 = ll - 0.1055613458 * a - 0.0638541728 * b; val s1 = ll - 0.0894841775 * a - 1.2914855480 * b
            val l3 = l1 * l1 * l1; val m3 = m1 * m1 * m1; val s3 = s1 * s1 * s1
            rr = +4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3; rg = -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3; rb = -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3
            return minOf(rr, rg, rb) >= -1e-4 && maxOf(rr, rg, rb) <= 1.0001
        }
        val targetC = c.coerceAtLeast(0f).toDouble()
        if (!eval(targetC)) {
            var lo = 0.0; var hi = targetC; var br = rr; var bg = rg; var bb = rb
            repeat(12) { val mid = (lo + hi) * 0.5; if (eval(mid)) { lo = mid; br = rr; bg = rg; bb = rb } else hi = mid }
            rr = br; rg = bg; rb = bb
        }
        return (0xFF shl 24) or (fromLinear(rr) shl 16) or (fromLinear(rg) shl 8) or fromLinear(rb)
    }

    fun relativeLuminance(argb: Int): Double = 0.2126 * toLinear((argb shr 16) and 0xFF) + 0.7152 * toLinear((argb shr 8) and 0xFF) + 0.0722 * toLinear(argb and 0xFF)
    fun contrast(a: Int, b: Int): Double = relativeLuminance(a).let { la -> relativeLuminance(b).let { lb -> (max(la, lb) + 0.05) / (min(la, lb) + 0.05) } }
    fun chroma(argb: Int): Float = ((max((argb shr 16) and 0xFF, max((argb shr 8) and 0xFF, argb and 0xFF)) - min((argb shr 16) and 0xFF, min((argb shr 8) and 0xFF, argb and 0xFF))) / 255f)
    fun inkOn(block: Int): Int = if (contrast(block, WHITE) >= contrast(block, BLACK)) WHITE else BLACK
    private fun bestOn(color: Int): Int = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK

    fun readableAccent(accent: Int, against: Int, dark: Boolean, minContrast: Double = 4.5): Int = readableAccent(accent, listOf(against), dark, minContrast)
    fun readableAccent(accent: Int, backgrounds: List<Int>, dark: Boolean, minContrast: Double = 4.5): Int {
        val base = srgbToOklch(accent); fun ok(c: Int) = backgrounds.all { contrast(c, it) >= minContrast } && contrast(c, bestOn(c)) >= minContrast
        if (ok(accent)) return accent; val step = if (dark) 0.03f else -0.03f
        for (k in 0..1) { val dir = if (k == 0) step else -step; var l = base.l; while (l in 0.03f..0.98f) { val cand = oklchToSrgb(l, base.c, base.h); if (ok(cand)) return cand; l += dir } }
        return listOf(if (dark) WHITE else BLACK, WHITE, BLACK).firstOrNull(::ok) ?: if (dark) WHITE else NEAR_BLACK
    }

    fun clampAmbientDark(oklch: Oklch) = clampAmbient(oklch, 0.11f, 0.21f, 0.05f, 0.11f)
    fun clampAmbientLight(oklch: Oklch) = clampAmbient(oklch, 0.92f, 0.97f, 0.015f, 0.04f)
    private fun clampAmbient(oklch: Oklch, minL: Float, maxL: Float, minC: Float, maxC: Float) =
        Oklch(oklch.l.coerceIn(minL, maxL), if (oklch.c < NEUTRAL_OK_CHROMA) 0f else oklch.c.coerceIn(minC, maxC), oklch.h)

    fun themeFrom(colors: List<Int>, dark: Boolean): OklchThemeColors {
        val safe = colors.ifEmpty { listOf(0xFFFA2D48.toInt()) }
        val seed = safe.first().let { if (chroma(it) >= 0.08f) it else safe.maxBy(::chroma) }
        val seedNeutral = chroma(seed) < 0.08f; val seedOk = srgbToOklch(seed).let { if (seedNeutral) it.copy(c = 0f) else it }
        val clamp = if (dark) ::clampAmbientDark else ::clampAmbientLight
        val top = oklchToSrgb(clamp(Oklch(if (dark) 0.195f else 0.93f, seedOk.c, seedOk.h)))
        val bottom = oklchToSrgb(clamp(Oklch(if (dark) 0.125f else 0.96f, seedOk.c * 0.7f, seedOk.h)))
        val aSeed = safe.getOrNull(1)?.takeIf { chroma(it) >= 0.08f } ?: seed
        val aOk = srgbToOklch(aSeed).let { if (chroma(aSeed) < 0.08f) Oklch(if (dark) 0.72f else 0.45f, 0f, 0f) else Oklch(if (dark) 0.72f else 0.46f, it.c.coerceIn(0.09f, 0.20f), it.h) }
        val accent = readableAccent(oklchToSrgb(aOk), listOf(top, bottom), dark)
        val mesh = intArrayOf(top, oklchToSrgb(clamp(Oklch(if (dark) 0.17f else 0.94f, if (seedNeutral) 0f else seedOk.c * 0.95f, (seedOk.h + 34f) % 360f))), oklchToSrgb(clamp(Oklch(if (dark) 0.145f else 0.95f, if (seedNeutral) 0f else seedOk.c * 0.85f, (seedOk.h + 322f) % 360f))), bottom)
        return OklchThemeColors(accent, bestOn(accent), top, bottom, if (dark) WHITE else NEAR_BLACK, mesh)
    }

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f; val g = ((argb shr 8) and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2f; if (mx == mn) return Triple(0f, 0f, l); val d = mx - mn
        return Triple(when (mx) { r -> (g - b) / d + if (g < b) 6f else 0f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f, if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2 * l - 1f)) * s; val hp = ((h % 360f) + 360f) % 360f / 60f; val x = c * (1f - abs(hp % 2f - 1f))
        var r1 = 0f; var g1 = 0f; var b1 = 0f
        when { hp < 1 -> { r1 = c; g1 = x }; hp < 2 -> { r1 = x; g1 = c }; hp < 3 -> { g1 = c; b1 = x }; hp < 4 -> { g1 = x; b1 = c }; hp < 5 -> { r1 = x; b1 = c }; else -> { r1 = c; b1 = x } }
        val m = l - c / 2f; fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }

    private fun toLinear(channel: Int) = SRGB_TO_LINEAR[channel and 0xFF]
    private fun fromLinear(v: Double) = ((if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1.0 / 2.4) - 0.055) * 255.0 + 0.5).toInt().coerceIn(0, 255)
}

enum class QrEcc(internal val formatBits: Int, internal val ordinalInTables: Int) { L(1, 0), M(0, 1), Q(3, 2), H(2, 3) }

class QrCode private constructor(val version: Int, val size: Int, private val dark: BooleanArray) {
    operator fun get(x: Int, y: Int): Boolean = dark[y * size + x]

    companion object {
        fun encode(text: String, ecc: QrEcc = QrEcc.M): QrCode {
            val data = text.toByteArray()
            val version = (1..40).firstOrNull { v -> 4 + (if (v <= 9) 8 else 16) + data.size * 8 <= dataCodewords(v, ecc) * 8 }
                ?: throw IllegalArgumentException("Too long for a QR code: ${data.size} bytes")
            val b = Builder(version).apply { drawFunctionPatterns(); placeData(withErrorCorrection(dataBits(data, version, ecc), version, ecc)) }
            val best = (0 until 8).minBy { m -> b.applyMask(m); b.drawFormat(ecc, m); b.penalty().also { b.applyMask(m) } }
            b.applyMask(best); b.drawFormat(ecc, best); return QrCode(version, b.size, b.dark)
        }

        private fun dataBits(data: ByteArray, version: Int, ecc: QrEcc): ByteArray {
            val cap = dataCodewords(version, ecc) * 8; val out = ByteArray(cap / 8); var n = 0
            fun push(v: Int, len: Int) { for (i in len - 1 downTo 0) { if ((v ushr i) and 1 != 0) out[n ushr 3] = (out[n ushr 3].toInt() or (1 shl (7 - (n and 7)))).toByte(); n++ } }
            push(0b0100, 4); push(data.size, if (version <= 9) 8 else 16); data.forEach { push(it.toInt() and 0xFF, 8) }
            n = ((n + minOf(4, cap - n) + 7) / 8) * 8; var pad = 0xEC
            while (n < cap) { out[n ushr 3] = pad.toByte(); n += 8; pad = pad xor 0xFD }
            return out
        }

        private fun withErrorCorrection(data: ByteArray, version: Int, ecc: QrEcc): ByteArray {
            val blocks = ECC_BLOCKS[ecc.ordinalInTables][version]; val eccLen = ECC_PER_BLOCK[ecc.ordinalInTables][version]
            val raw = rawDataModules(version) / 8; val shortBlocks = blocks - raw % blocks; val shortLen = raw / blocks
            val divisor = rsDivisor(eccLen); var off = 0
            val dataBlocks = List(blocks) { i -> val len = shortLen - eccLen + if (i < shortBlocks) 0 else 1; data.copyOfRange(off, off + len).also { off += len } }
            val eccBlocks = dataBlocks.map { rsRemainder(it, divisor) }
            return ArrayList<Byte>(raw).apply {
                for (i in 0 until shortLen - eccLen + 1) dataBlocks.forEach { if (i < it.size) add(it[i]) }
                for (i in 0 until eccLen) eccBlocks.forEach { add(it[i]) }
            }.toByteArray()
        }

        internal fun dataCodewords(version: Int, ecc: QrEcc) = rawDataModules(version) / 8 - ECC_PER_BLOCK[ecc.ordinalInTables][version] * ECC_BLOCKS[ecc.ordinalInTables][version]
        private fun rawDataModules(v: Int): Int { var res = (16 * v + 128) * v + 64; if (v >= 2) { val a = v / 7 + 2; res -= (25 * a - 10) * a - 55; if (v >= 7) res -= 36 }; return res }

        private fun rsDivisor(degree: Int): IntArray {
            val res = IntArray(degree).also { it[degree - 1] = 1 }; var root = 1
            repeat(degree) { for (j in 0 until degree) { res[j] = gfMul(res[j], root); if (j + 1 < degree) res[j] = res[j] xor res[j + 1] }; root = gfMul(root, 0x02) }
            return res
        }

        private fun rsRemainder(data: ByteArray, divisor: IntArray): ByteArray {
            val res = IntArray(divisor.size)
            for (b in data) { val factor = (b.toInt() and 0xFF) xor res[0]; System.arraycopy(res, 1, res, 0, res.size - 1); res[res.size - 1] = 0; for (i in res.indices) res[i] = res[i] xor gfMul(divisor[i], factor) }
            return ByteArray(res.size) { res[it].toByte() }
        }

        private fun gfMul(x: Int, y: Int): Int = (7 downTo 0).fold(0) { z, i -> ((z shl 1) xor ((z ushr 7) * 0x11D)) xor (((y ushr i) and 1) * x) }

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
        val size = version * 4 + 17; val dark = BooleanArray(size * size); private val function = BooleanArray(size * size)
        private fun set(x: Int, y: Int, value: Boolean) { dark[y * size + x] = value; function[y * size + x] = true }

        fun drawFunctionPatterns() {
            for (i in 0 until size) { set(6, i, i % 2 == 0); set(i, 6, i % 2 == 0) }
            for ((cx, cy) in listOf(3 to 3, size - 4 to 3, 3 to size - 4)) {
                for (dy in -4..4) for (dx in -4..4) { val x = cx + dx; val y = cy + dy; if (x in 0 until size && y in 0 until size) set(x, y, maxOf(abs(dx), abs(dy)).let { it != 2 && it != 4 }) }
            }
            val pos = if (version == 1) IntArray(0) else { val c = version / 7 + 2; val step = if (version == 32) 26 else (version * 4 + c * 2 + 1) / (c * 2 - 2) * 2; IntArray(c) { i -> if (i == 0) 6 else size - 7 - (c - 1 - i) * step } }
            for (i in pos.indices) {
                for (j in pos.indices) {
                    if (!((i == 0 && (j == 0 || j == pos.lastIndex)) || (i == pos.lastIndex && j == 0))) {
                        for (dy in -2..2) for (dx in -2..2) set(pos[i] + dx, pos[j] + dy, maxOf(abs(dx), abs(dy)) != 1)
                    }
                }
            }
            drawFormat(QrEcc.L, 0)
            if (version >= 7) {
                var rem = version; repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }; val bits = version shl 12 or rem
                for (i in 0 until 18) { val bit = (bits ushr i) and 1 != 0; val a = size - 11 + i % 3; val b = i / 3; set(a, b, bit); set(b, a, bit) }
            }
        }

        fun drawFormat(ecc: QrEcc, mask: Int) {
            val data = ecc.formatBits shl 3 or mask; var rem = data; repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
            val bits = (data shl 10 or rem) xor 0x5412; fun bit(i: Int) = (bits ushr i) and 1 != 0
            for (i in 0..5) set(8, i, bit(i)); set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8))
            for (i in 9 until 15) set(14 - i, 8, bit(i)); for (i in 0 until 8) set(size - 1 - i, 8, bit(i))
            for (i in 8 until 15) set(8, size - 15 + i, bit(i)); set(8, size - 8, true)
        }

        fun placeData(codewords: ByteArray) {
            var i = 0; var right = size - 1
            while (right >= 1) {
                if (right == 6) right = 5; val up = (right + 1) and 2 == 0
                for (v in 0 until size) {
                    val y = if (up) size - 1 - v else v
                    for (j in 0..1) { val x = right - j; if (!function[y * size + x] && i < codewords.size * 8) { dark[y * size + x] = (codewords[i ushr 3].toInt() ushr (7 - (i and 7))) and 1 != 0; i++ } }
                }
                right -= 2
            }
        }

        fun applyMask(mask: Int) {
            for (y in 0 until size) {
                for (x in 0 until size) {
                    val flip = when (mask) { 0 -> (x + y) % 2 == 0; 1 -> y % 2 == 0; 2 -> x % 3 == 0; 3 -> (x + y) % 3 == 0; 4 -> (x / 3 + y / 2) % 2 == 0; 5 -> x * y % 2 + x * y % 3 == 0; 6 -> (x * y % 2 + x * y % 3) % 2 == 0; else -> ((x + y) % 2 + x * y % 3) % 2 == 0 }
                    if (flip && !function[y * size + x]) dark[y * size + x] = !dark[y * size + x]
                }
            }
        }

        fun penalty(): Int {
            var pts = 0; var darkCount = 0; fun at(x: Int, y: Int) = dark[y * size + x]
            for (dir in 0..1) {
                val horiz = dir == 0
                for (a in 0 until size) {
                    var run = 0; var prev = false; var win = 0
                    for (b in 0 until size) {
                        val c = if (horiz) at(b, a) else at(a, b); if (horiz && c) darkCount++
                        if (b == 0 || c != prev) { if (run >= 5) pts += run - 2; run = 1; prev = c } else run++
                        win = ((win shl 1) and 0x7FF) or (if (c) 1 else 0)
                        if (b >= 10 && (win == 0x5D0 || win == 0x05D)) pts += 40
                    }
                    if (run >= 5) pts += run - 2
                }
            }
            for (y in 0 until size - 1) for (x in 0 until size - 1) { val c = at(x, y); if (c == at(x + 1, y) && c == at(x, y + 1) && c == at(x + 1, y + 1)) pts += 3 }
            val total = size * size; return pts + ((abs(darkCount * 20 - total * 10) + total - 1) / total - 1).coerceAtLeast(0) * 10
        }
    }
}

data class ScoredMatch<T>(val item: T, val score: Int)

class NativeLibraryIndex<T>(items: List<T>, private val fields: (T) -> List<String>) : AutoCloseable {
    private val itemsSnapshot: List<T> = items.toList(); private val lock = Any(); private var closed = false; private var activeQueries = 0
    private var nativeHandle: Long = if (itemsSnapshot.isNotEmpty() && SitaraNativeCore.isNativeActive) SitaraNativeCore.createLibraryIndex(FuzzySearch.packRecordsUtf8(itemsSnapshot, fields)) else 0L
    val size: Int get() = itemsSnapshot.size
    val isNative: Boolean get() = synchronized(lock) { !closed && nativeHandle > 0L }

    internal fun retainHandle(): Long = synchronized(lock) { if (!closed && nativeHandle > 0L) { activeQueries++; nativeHandle } else 0L }
    internal fun releaseHandle() {
        var toFree = 0L; synchronized(lock) { activeQueries = (activeQueries - 1).coerceAtLeast(0); if (closed && activeQueries == 0 && nativeHandle > 0L) { toFree = nativeHandle; nativeHandle = 0L } }
        if (toFree > 0L) SitaraNativeCore.freeLibraryIndex(toFree)
    }
    internal fun queryWithHandle(handle: Long, query: String, limit: Int): List<ScoredMatch<T>> {
        val packed = SitaraNativeCore.queryLibraryIndex(handle, query, limit); val out = ArrayList<ScoredMatch<T>>(packed.size / 2); var i = 0
        while (i + 1 < packed.size) { val idx = packed[i]; val score = packed[i + 1]; if (idx in itemsSnapshot.indices && score > 0) out.add(ScoredMatch(itemsSnapshot[idx], score)); i += 2 }
        return out
    }
    fun search(query: String, limit: Int = 50): List<ScoredMatch<T>> {
        if (limit <= 0 || itemsSnapshot.isEmpty()) return emptyList()
        val nq = FuzzySearch.normalize(query).ifEmpty { return emptyList() }; val handle = retainHandle()
        if (handle > 0L) return try { queryWithHandle(handle, query, limit) } finally { releaseHandle() }
        return FuzzySearch.rankJvm(nq, itemsSnapshot, limit, fields)
    }
    override fun close() {
        var toFree = 0L; synchronized(lock) { if (!closed) { closed = true; if (activeQueries == 0 && nativeHandle > 0L) { toFree = nativeHandle; nativeHandle = 0L } } }
        if (toFree > 0L) SitaraNativeCore.freeLibraryIndex(toFree)
    }
}

object FuzzySearch {
    private const val NATIVE_RANK_THRESHOLD = 32; private const val MAX_CACHED_INDEXES = 4
    private val COMBINING = Regex("[\\u0300-\\u036F\\u1AB0-\\u1AFF\\u1DC0-\\u1DFF\\u20D0-\\u20FF\\uFE20-\\uFE2F]"); private val SPACES = Regex("\\s+")
    private class CachedNativeIndex(val listRef: WeakReference<List<*>>, val size: Int, val fieldsClass: Class<*>, val fingerprint: Int, val index: NativeLibraryIndex<Any?>)
    private val cacheLock = Any(); private val indexCache = ArrayList<CachedNativeIndex>(MAX_CACHED_INDEXES)

    internal fun clearNativeCache() { val toClose = synchronized(cacheLock) { indexCache.map { it.index }.also { indexCache.clear() } }; toClose.forEach { it.close() } }
    internal fun <T> packRecordsUtf8(items: List<T>, fields: (T) -> List<String>): ByteArray {
        val out = ByteArrayOutputStream(items.size * 48)
        for (i in items.indices) {
            if (i > 0) out.write(0x1E); val raw = fields(items[i])
            if (raw.isEmpty()) { out.write(0x1F); out.write(0x1F); continue }
            writeCleanFieldUtf8(out, raw[0]); out.write(0x1F); if (raw.size > 1) writeCleanFieldUtf8(out, raw[1]); out.write(0x1F)
            for (j in 2 until raw.size) { if (j > 2) out.write(' '.code); writeCleanFieldUtf8(out, raw[j]) }
        }
        return out.toByteArray()
    }
    private fun writeCleanFieldUtf8(out: ByteArrayOutputStream, value: String) {
        var ascii = true; for (k in value.indices) if (value[k].code >= 0x80) { ascii = false; break }
        if (ascii) { for (k in value.indices) { val c = value[k]; out.write(if (c == '\u001E' || c == '\u001F') ' '.code else c.code) }; return }
        val clean = if ('\u001E' in value || '\u001F' in value) buildString(value.length) { for (c in value) append(if (c == '\u001E' || c == '\u001F') ' ' else c) } else value
        out.write(clean.toByteArray(Charsets.UTF_8))
    }
    private fun <T> listFingerprint(items: List<T>, fields: (T) -> List<String>): Int {
        val n = items.size; var h = n
        if (n > 0) for (idx in intArrayOf(0, n / 4, n / 2, (3 * n) / 4, n - 1)) h = 31 * h + fields(items[idx]).hashCode()
        return h
    }
    private fun isAsciiWs(c: Char) = c == ' ' || c == '\t' || c == '\n' || c == '\r' || c.code == 0x0B || c.code == 0x0C
    fun normalize(text: String): String {
        if (text.isEmpty()) return ""; val n = text.length
        for (i in 0 until n) if (text[i].code >= 0x80) return Normalizer.normalize(COMBINING.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").trim().replace(SPACES, " ").lowercase(), Normalizer.Form.NFC)
        val sb = StringBuilder(n); var needSpace = false
        for (i in 0 until n) { val c = text[i]; if (isAsciiWs(c)) { if (sb.isNotEmpty()) needSpace = true } else { if (needSpace) { sb.append(' '); needSpace = false }; sb.append(if (c in 'A'..'Z') (c.code + 32).toChar() else c) } }
        return sb.toString()
    }
    fun score(query: String, candidate: String): Int = normalize(query).ifEmpty { null }?.let { nq -> normalize(candidate).ifEmpty { null }?.let { nc -> scoreNorm(nq, nc, tokens(nq)) } } ?: 0
    fun <T> rank(query: String, items: Iterable<T>, limit: Int = 50, fields: (T) -> List<String>): List<ScoredMatch<T>> {
        if (limit <= 0) return emptyList(); val nq = normalize(query).ifEmpty { return emptyList() }
        if (SitaraNativeCore.isNativeActive && items is List<T> && items.size >= NATIVE_RANK_THRESHOLD) rankNativeCached(query, items, limit, fields)?.let { return it }
        return rankJvm(nq, items, limit, fields)
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T> rankNativeCached(query: String, items: List<T>, limit: Int, fields: (T) -> List<String>): List<ScoredMatch<T>>? {
        val fp = listFingerprint(items, fields); val fClass = fields.javaClass
        val toClose = ArrayList<NativeLibraryIndex<Any?>>(); var matchedIndex: NativeLibraryIndex<Any?>? = null; var matchedHandle = 0L
        synchronized(cacheLock) {
            val it = indexCache.iterator()
            while (it.hasNext()) {
                val e = it.next(); val ref = e.listRef.get()
                if (ref == null) { it.remove(); toClose.add(e.index) } else if (ref === items && e.size == items.size && e.fieldsClass == fClass && e.fingerprint == fp) {
                    val h = e.index.retainHandle(); if (h > 0L) { it.remove(); indexCache.add(e); matchedIndex = e.index; matchedHandle = h; break }
                }
            }
        }
        toClose.forEach { it.close() }
        matchedIndex?.let { idx -> if (matchedHandle > 0L) return try { idx.queryWithHandle(matchedHandle, query, limit) as List<ScoredMatch<T>> } finally { idx.releaseHandle() } }
        val built = NativeLibraryIndex(items as List<Any?>, fields as (Any?) -> List<String>); val builtHandle = built.retainHandle()
        if (builtHandle <= 0L) { built.close(); return null }
        val evicted = ArrayList<NativeLibraryIndex<Any?>>()
        synchronized(cacheLock) {
            val it = indexCache.iterator(); while (it.hasNext()) { val e = it.next(); if (e.listRef.get() == null) { it.remove(); evicted.add(e.index) } }
            while (indexCache.size >= MAX_CACHED_INDEXES) evicted.add(indexCache.removeAt(0).index)
            indexCache.add(CachedNativeIndex(WeakReference(items), items.size, fClass, fp, built))
        }
        evicted.forEach { it.close() }
        return try { built.queryWithHandle(builtHandle, query, limit) as List<ScoredMatch<T>> } finally { built.releaseHandle() }
    }

    internal fun <T> rankJvm(nq: String, items: Iterable<T>, limit: Int, fields: (T) -> List<String>): List<ScoredMatch<T>> {
        val toks = tokens(nq)
        return items.mapNotNull { item ->
            val raw = fields(item).ifEmpty { return@mapNotNull null }; val norm = raw.map(::normalize)
            var best = norm.withIndex().maxOf { (i, nf) -> if (nf.isEmpty()) 0 else scoreNorm(nq, nf, toks) * if (i == 0) 2 else 1 }
            if (best == 0 && toks.size > 1 && norm.count { it.isNotEmpty() } > 1) best = scoreNorm(nq, norm.filter { it.isNotEmpty() }.joinToString(" "), toks)
            if (best > 0) ScoredMatch(item, best) else null
        }.sortedByDescending { it.score }.let { if (it.size > limit) it.subList(0, limit) else it }
    }

    private fun scoreNorm(nq: String, nc: String, toks: List<String>): Int {
        if (nc == nq) return 10_000
        if (nc.startsWith(nq)) return (8_000 + (nq.length * 900) / nc.length).coerceIn(8_000, 9_999)
        wordBoundary(nc, nq).takeIf { it >= 0 }?.let { wb -> val bonus = if (wb + nq.length == nc.length || !nc[wb + nq.length].isLetterOrDigit()) 350 else 0; return (6_000 + bonus + (nq.length * 400) / nc.length + (200 - wb * 6).coerceAtLeast(0)).coerceIn(6_000, 7_999) }
        nc.indexOf(nq).takeIf { it >= 0 }?.let { return (4_000 + (nq.length * 600) / nc.length + (300 - it * 8).coerceAtLeast(0)).coerceIn(4_000, 5_999) }
        if (toks.size > 1) scoreTokens(toks, nc).let { if (it > 0) return it }
        return scoreSubseq(nq, nc)
    }
    private fun scoreTokens(toks: List<String>, nc: String): Int {
        var total = 0; var prev = -1; var ordered = true
        for (t in toks) { val (pos, q) = bestToken(nc, t) ?: return 0; total += q; if (pos < prev) ordered = false; prev = pos }
        return (2_000 + total / toks.size + if (ordered) 350 else 0).coerceIn(2_000, 3_999)
    }
    private fun bestToken(nc: String, tok: String): Pair<Int, Int>? {
        fun fullWord(at: Int) = at + tok.length == nc.length || !nc[at + tok.length].isLetterOrDigit()
        if (nc.startsWith(tok)) return 0 to if (fullWord(0)) 1_500 else 1_300
        wordBoundary(nc, tok).takeIf { it >= 0 }?.let { return it to if (fullWord(it)) 1_350 else 1_100 }
        return nc.indexOf(tok).takeIf { it >= 0 }?.let { it to 750 }
    }
    private fun scoreSubseq(nq: String, nc: String): Int {
        val compact = nq.filter { it != ' ' }; val qLen = compact.length; if (qLen == 0 || qLen > nc.length) return 0
        var best = 0; var from = 0; var starts = 0
        while (starts++ < 8 && from <= nc.length - qLen) {
            val sp = nc.indexOf(compact[0], from).takeIf { it >= 0 } ?: break; var ci = sp; var prev = -1; var first = -1; var last = -1; var consec = 0; var bounds = 0
            for (qc in compact) { val f = nc.indexOf(qc, ci); if (f < 0) { first = -1; break }; if (first < 0) first = f; if (prev >= 0 && f == prev + 1) consec++; if (f == 0 || !nc[f - 1].isLetterOrDigit()) bounds++; prev = f; last = f; ci = f + 1 }
            if (first < 0) break; val span = last - first + 1; val gap = (span - qLen).coerceAtLeast(0); val pen = (gap * 20).coerceAtMost(900) + ((gap - 45).coerceAtLeast(0) * 2).coerceAtMost(150)
            best = maxOf(best, (600 + (qLen * 500) / span + (consec * 350) / qLen + (bounds * 300) / qLen - pen - (first * 5).coerceAtMost(120)).coerceIn(1, 1_999)); from = sp + 1
        }
        return best
    }
    private fun wordBoundary(nc: String, needle: String): Int {
        var idx = nc.indexOf(needle); var best = -1
        while (idx >= 0) { if (idx > 0 && !nc[idx - 1].isLetterOrDigit()) { if (idx + needle.length == nc.length || !nc[idx + needle.length].isLetterOrDigit()) return idx; if (best < 0) best = idx }; idx = nc.indexOf(needle, idx + 1) }
        return best
    }
    private fun tokens(s: String) = if (' ' !in s) listOf(s) else s.split(' ').filter(String::isNotEmpty)
}
