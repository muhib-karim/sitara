package app.sitara.music.core.common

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

data class Oklch(val l: Float, val c: Float, val h: Float)

data class OklchThemeColors(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int, val mesh: IntArray) {
    override fun equals(other: Any?): Boolean = this === other || (other is OklchThemeColors &&
        accent == other.accent && onAccent == other.onAccent && backdropTop == other.backdropTop &&
        backdropBottom == other.backdropBottom && content == other.content && mesh.contentEquals(other.mesh))
    override fun hashCode(): Int {
        var r = accent; r = 31 * r + onAccent; r = 31 * r + backdropTop
        r = 31 * r + backdropBottom; r = 31 * r + content; return 31 * r + mesh.contentHashCode()
    }
}

object OklchPalette {
    private const val WHITE = 0xFFFFFFFF.toInt(); private const val NEAR_BLACK = 0xFF080808.toInt(); private const val BLACK = 0xFF000000.toInt()
    private const val NEUTRAL_OK_CHROMA = 0.02f

    fun srgbToOklch(argb: Int): Oklch {
        val r = toLinear((argb shr 16) and 0xFF); val g = toLinear((argb shr 8) and 0xFF); val b = toLinear(argb and 0xFF)
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        val okL = (0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s).toFloat().coerceIn(0f, 1f)
        val okA = (1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s).toFloat()
        val okB = (0.0259040371 * l + 0.7827717662 * m - 0.8086757660 * s).toFloat()
        val c = hypot(okA, okB); val h = if (c < 1e-5f) 0f else ((atan2(okB, okA) * 180f / PI.toFloat()) + 360f) % 360f
        return Oklch(okL, if (c < 1e-5f) 0f else c, h)
    }

    fun oklchToSrgb(oklch: Oklch): Int = oklchToSrgb(oklch.l, oklch.c, oklch.h)

    fun oklchToSrgb(l: Float, c: Float, h: Float): Int {
        val ll = l.coerceIn(0f, 1f).toDouble(); val rad = h * (PI / 180.0); val cosH = cos(rad); val sinH = sin(rad)
        fun rawRgb(ch: Double): Triple<Double, Double, Double> {
            val a = ch * cosH; val b = ch * sinH
            val l1 = ll + 0.3963377774 * a + 0.2158037573 * b; val m1 = ll - 0.1055613458 * a - 0.0638541728 * b; val s1 = ll - 0.0894841775 * a - 1.2914855480 * b
            val l3 = l1 * l1 * l1; val m3 = m1 * m1 * m1; val s3 = s1 * s1 * s1
            return Triple(+4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3, -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3, -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3)
        }
        fun inGamut(rgb: Triple<Double, Double, Double>) = minOf(rgb.first, rgb.second, rgb.third) >= -1e-4 && maxOf(rgb.first, rgb.second, rgb.third) <= 1.0001
        var rgb = rawRgb(c.coerceAtLeast(0f).toDouble())
        if (!inGamut(rgb)) {
            var lo = 0.0; var hi = c.coerceAtLeast(0f).toDouble()
            repeat(12) { val mid = (lo + hi) * 0.5; val cand = rawRgb(mid); if (inGamut(cand)) { lo = mid; rgb = cand } else hi = mid }
        }
        return (0xFF shl 24) or (fromLinear(rgb.first) shl 16) or (fromLinear(rgb.second) shl 8) or fromLinear(rgb.third)
    }

    fun relativeLuminance(argb: Int): Double = 0.2126 * toLinear((argb shr 16) and 0xFF) + 0.7152 * toLinear((argb shr 8) and 0xFF) + 0.0722 * toLinear(argb and 0xFF)
    fun contrast(a: Int, b: Int): Double = relativeLuminance(a).let { la -> relativeLuminance(b).let { lb -> (max(la, lb) + 0.05) / (min(la, lb) + 0.05) } }
    fun chroma(argb: Int): Float = ((max((argb shr 16) and 0xFF, max((argb shr 8) and 0xFF, argb and 0xFF)) - min((argb shr 16) and 0xFF, min((argb shr 8) and 0xFF, argb and 0xFF))) / 255f)
    fun inkOn(block: Int): Int = if (contrast(block, WHITE) >= contrast(block, BLACK)) WHITE else BLACK
    private fun bestOn(color: Int): Int = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK

    fun readableAccent(accent: Int, against: Int, dark: Boolean, minContrast: Double = 4.5): Int = readableAccent(accent, listOf(against), dark, minContrast)
    fun readableAccent(accent: Int, backgrounds: List<Int>, dark: Boolean, minContrast: Double = 4.5): Int {
        val base = srgbToOklch(accent); fun ok(c: Int) = backgrounds.all { contrast(c, it) >= minContrast } && contrast(c, bestOn(c)) >= minContrast
        if (ok(accent)) return accent
        val step = if (dark) 0.03f else -0.03f
        for (dir in listOf(step, -step)) { var l = base.l; while (l in 0.03f..0.98f) { val cand = oklchToSrgb(l, base.c, base.h); if (ok(cand)) return cand; l += dir } }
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
        val mesh = intArrayOf(
            top,
            oklchToSrgb(clamp(Oklch(if (dark) 0.17f else 0.94f, if (seedNeutral) 0f else seedOk.c * 0.95f, (seedOk.h + 34f) % 360f))),
            oklchToSrgb(clamp(Oklch(if (dark) 0.145f else 0.95f, if (seedNeutral) 0f else seedOk.c * 0.85f, (seedOk.h + 322f) % 360f))),
            bottom,
        )
        return OklchThemeColors(accent, bestOn(accent), top, bottom, if (dark) WHITE else NEAR_BLACK, mesh)
    }

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f; val g = ((argb shr 8) and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l); val d = mx - mn
        val h = when (mx) { r -> (g - b) / d + if (g < b) 6f else 0f; g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f
        return Triple(h, if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn), l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2 * l - 1f)) * s; val hp = ((h % 360f) + 360f) % 360f / 60f; val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when { hp < 1 -> Triple(c, x, 0f); hp < 2 -> Triple(x, c, 0f); hp < 3 -> Triple(0f, c, x); hp < 4 -> Triple(0f, x, c); hp < 5 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        val m = l - c / 2f; fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }

    private fun toLinear(channel: Int) = (channel / 255.0).let { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    private fun fromLinear(v: Double) = ((if (v <= 0.0031308) 12.92 * v else 1.055 * v.pow(1.0 / 2.4) - 0.055) * 255.0 + 0.5).toInt().coerceIn(0, 255)
}
