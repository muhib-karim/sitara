package app.sitara.music.core.designsystem

import app.sitara.music.core.model.Artwork
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

data class ArtworkTheme(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int)

data class CoverColors(val swatches: List<Int>, val brightest: Int)

object ArtworkPalette {
    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val NEAR_BLACK = 0xFF080808.toInt()
    private const val BLACK = 0xFF000000.toInt()

    fun themeFrom(colors: List<Int>, dark: Boolean): ArtworkTheme {
        require(colors.isNotEmpty())
        val seed = colors.first().let { if (chroma(it) >= 0.08f) it else colors.maxBy(::chroma) }
        val (h, rawS, _) = toHsl(seed)
        val s = if (chroma(seed) < 0.08f) 0f else rawS.coerceIn(0.25f, 0.60f)
        val accentSeed = colors.getOrNull(1)?.takeIf { chroma(it) >= 0.08f }
        val accentH = if (accentSeed == null) h else toHsl(accentSeed).first
        val accentS = when { accentSeed != null -> toHsl(accentSeed).second.coerceIn(0.45f, 0.9f); s == 0f -> 0f; else -> s.coerceIn(0.45f, 0.9f) }
        val top = if (dark) fromHsl(h, (s * 0.7f).coerceAtMost(0.6f), 0.26f) else fromHsl(h, (s * 0.6f).coerceAtMost(0.55f), 0.86f)
        val bottom = if (dark) fromHsl(h, (s * 0.5f).coerceAtMost(0.4f), 0.07f) else fromHsl(h, (s * 0.3f).coerceAtMost(0.3f), 0.96f)
        var accentL = if (dark) 0.68f else 0.42f
        var accent = fromHsl(accentH, accentS, accentL); var onAccent = bestOn(accent)
        while ((contrast(accent, onAccent) < 4.5 || contrast(accent, top) < 4.5) && accentL in 0.05f..0.95f) {
            accentL += if (dark) 0.03f else -0.03f; accent = fromHsl(accentH, accentS, accentL); onAccent = bestOn(accent)
        }
        return ArtworkTheme(accent, onAccent, top, bottom, if (dark) WHITE else NEAR_BLACK)
    }

    fun coverTheme(artwork: Artwork, cover: CoverColors?, dark: Boolean): ArtworkTheme =
        themeFrom(cover?.swatches?.takeIf { it.isNotEmpty() } ?: artwork.colors, dark)

    fun stageScrim(brightest: Int, theme: ArtworkTheme, text: Int): Float {
        var scrim = ArtworkScrim.Floor
        while (scrim < 1f && contrast(text, stageBrightest(brightest, theme, scrim)) < 4.5) scrim += 0.02f
        return scrim.coerceAtMost(1f)
    }

    fun stageBrightest(brightest: Int, theme: ArtworkTheme, scrim: Float): Int =
        over(theme.accent, ArtworkScrim.Glow, over(BLACK, scrim, over(theme.backdropTop, ArtworkScrim.Wash, brightest)))

    private fun over(top: Int, alpha: Float, bottom: Int): Int {
        fun ch(shift: Int) = ((((top shr shift) and 0xFF) * alpha + ((bottom shr shift) and 0xFF) * (1f - alpha)) + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    private fun chroma(c: Int): Float {
        val r = (c shr 16) and 0xFF; val g = (c shr 8) and 0xFF; val b = c and 0xFF
        return (max(r, max(g, b)) - min(r, min(g, b))) / 255f
    }

    private fun bestOn(color: Int) = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK
    fun inkOn(block: Int): Int = if (contrast(block, WHITE) >= contrast(block, BLACK)) WHITE else BLACK

    fun relativeLuminance(argb: Int): Double {
        fun ch(c: Int) = (c / 255.0).let { if (it <= 0.03928) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch((argb shr 16) and 0xFF) + 0.7152 * ch((argb shr 8) and 0xFF) + 0.0722 * ch(argb and 0xFF)
    }

    fun contrast(a: Int, b: Int): Double = relativeLuminance(a).let { la -> relativeLuminance(b).let { lb -> (max(la, lb) + 0.05) / (min(la, lb) + 0.05) } }
    fun saturation(argb: Int): Float = toHsl(argb).second
    fun lightness(argb: Int): Float = toHsl(argb).third

    fun toHsl(argb: Int): Triple<Float, Float, Float> {
        val r = ((argb shr 16) and 0xFF) / 255f; val g = ((argb shr 8) and 0xFF) / 255f; val b = (argb and 0xFF) / 255f
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val l = (mx + mn) / 2f
        if (mx == mn) return Triple(0f, 0f, l)
        val d = mx - mn; val s = if (l > 0.5f) d / (2f - mx - mn) else d / (mx + mn)
        val h = when (mx) { r -> (g - b) / d + (if (g < b) 6f else 0f); g -> (b - r) / d + 2f; else -> (r - g) / d + 4f } * 60f
        return Triple(h, s, l)
    }

    fun fromHsl(h: Float, s: Float, l: Float): Int {
        val c = (1f - abs(2 * l - 1f)) * s; val hp = (h % 360f) / 60f; val x = c * (1f - abs(hp % 2f - 1f))
        val (r1, g1, b1) = when { hp < 1 -> Triple(c, x, 0f); hp < 2 -> Triple(x, c, 0f); hp < 3 -> Triple(0f, c, x); hp < 4 -> Triple(0f, x, c); hp < 5 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        val m = l - c / 2f
        fun ch(v: Float) = ((v + m) * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(r1) shl 16) or (ch(g1) shl 8) or ch(b1)
    }
}
