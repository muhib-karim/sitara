package app.sitara.music

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.util.LruCache
import app.sitara.music.core.model.Artwork
import coil3.ImageLoader
import coil3.asImage
import coil3.decode.DataSource
import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.SuccessResult
import java.io.IOException
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val NAMED_COVER_ASSET = Regex("^cover_(0[1-9]|10)\\.jpg$")
private val sampleCoverCache = LruCache<String, Bitmap>(16)

/**
 * Serves the sample catalogue's `sample:cover/` images without a network from real editorial cover photography
 * bundled in debug `assets/covers/cover_01.jpg`..`cover_10.jpg` (cached in memory, with deterministic procedural
 * fallback if assets are unavailable). Debug and benchmark fixtures only — never in a release build.
 */
internal fun sampleImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context)
    .components {
        add(
            Interceptor { chain ->
                val artwork = chain.request.data as? Artwork ?: return@Interceptor chain.proceed()
                val url = artwork.imageUrl.orEmpty()
                if (url.startsWith("sample:cover/")) {
                    // A memory-cache hit is never crossfaded, and a fade timed by the wall clock would make screenshots flaky.
                    val bitmap = loadSampleCoverAsset(context, url) ?: drawSampleCover(artwork)
                    SuccessResult(bitmap.asImage(), chain.request, DataSource.MEMORY_CACHE)
                } else {
                    ErrorResult(null, chain.request, IOException("No sample cover for ${artwork.imageUrl}"))
                }
            },
        )
    }
    .coroutineContext(EmptyCoroutineContext)
    .build()

private fun loadSampleCoverAsset(context: Context, url: String): Bitmap? {
    val suffix = url.removePrefix("sample:cover/")
    val assetFile = if (NAMED_COVER_ASSET.matches(suffix)) {
        suffix
    } else {
        val index = ((url.hashCode() and 0x7FFFFFFF) % 10) + 1
        "cover_%02d.jpg".format(index)
    }
    val assetPath = "covers/$assetFile"
    sampleCoverCache.get(assetPath)?.let { return it }
    return runCatching {
        context.assets.open(assetPath).use(BitmapFactory::decodeStream)
    }.getOrNull()?.also { decoded ->
        sampleCoverCache.put(assetPath, decoded)
    }
}

private fun drawSampleCover(artwork: Artwork): Bitmap {
    val colors = artwork.colors.ifEmpty { listOf(0xFFE5A93B.toInt(), 0xFF6C5CE7.toInt(), 0xFF0E1118.toInt()) }
    val c0 = colors[0]
    val c1 = colors.getOrElse(1) { c0 }
    val c2 = colors.getOrElse(2) { blend(c1, 0xFF0A0C12.toInt(), 0.72f) }
    val seed = ((artwork.imageUrl.orEmpty().hashCode() xor colors.fold(17) { acc, c -> acc * 31 + c }) and 0x7FFFFFFF)
    val style = seed % 12

    val size = 512f
    val bitmap = Bitmap.createBitmap(size.toInt(), size.toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    when (style) {
        0 -> drawBauhausPrismArch(canvas, paint, size, c0, c1, c2)
        1 -> drawTwilightHorizonGrain(canvas, paint, size, c0, c1, c2, seed)
        2 -> drawRisographTopo(canvas, paint, size, c0, c1, c2)
        3 -> drawSwissGridSleeve(canvas, paint, size, c0, c1, c2)
        4 -> drawChromaticEclipse(canvas, paint, size, c0, c1, c2)
        5 -> drawOpticalCausticWaves(canvas, paint, size, c0, c1, c2)
        6 -> drawMonolithLightBeam(canvas, paint, size, c0, c1, c2)
        7 -> drawDiffractionSunburst(canvas, paint, size, c0, c1, c2)
        8 -> drawHalftoneBotanical(canvas, paint, size, c0, c1, c2)
        9 -> drawConcentricSonar(canvas, paint, size, c0, c1, c2)
        10 -> drawTidalDiagonalBands(canvas, paint, size, c0, c1, c2)
        else -> drawVelvetBokeh(canvas, paint, size, c0, c1, c2)
    }

    // Subtle matte corner vignette so cover sleeves sit smoothly in dark and light layouts
    paint.style = Paint.Style.FILL
    paint.shader = RadialGradient(
        size * 0.5f, size * 0.5f, size * 0.78f,
        intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(58, 6, 8, 14)),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, size, size, paint)
    paint.shader = null
    return bitmap
}

private fun drawBauhausPrismArch(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, c2, blend(c1, c2, 0.45f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.color = withAlpha(c0, 215)
    c.drawPath(Path().apply {
        moveTo(s * 0.14f, s); lineTo(s * 0.14f, s * 0.48f)
        arcTo(RectF(s * 0.14f, s * 0.14f, s * 0.86f, s * 0.82f), 180f, 180f, false)
        lineTo(s * 0.86f, s); close()
    }, p)
    p.color = withAlpha(c1, 185)
    c.drawPath(Path().apply { moveTo(0f, s * 0.72f); lineTo(s, s * 0.24f); lineTo(s, s); lineTo(0f, s); close() }, p)
    p.color = withAlpha(blend(c0, Color.WHITE, 0.5f), 220)
    c.drawCircle(s * 0.30f, s * 0.26f, s * 0.06f, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.008f; p.color = Color.argb(110, 255, 255, 255)
    c.drawCircle(s * 0.5f, s * 0.48f, s * 0.24f, p)
    p.style = Paint.Style.FILL
}

private fun drawTwilightHorizonGrain(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int, seed: Int) {
    p.shader = LinearGradient(0f, 0f, 0f, s, intArrayOf(c2, blend(c0, c1, 0.45f), c0, c2), floatArrayOf(0f, 0.44f, 0.62f, 1f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.shader = RadialGradient(s * 0.5f, s * 0.56f, s * 0.46f, withAlpha(blend(c0, Color.WHITE, 0.55f), 165), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.color = Color.argb(165, 255, 250, 240)
    c.drawRect(0f, s * 0.56f, s, s * 0.566f, p)
    // Deterministic atmospheric film stipple
    var st = seed or 1
    for (i in 0 until 240) {
        st = st * 1103515245 + 12345
        val gx = ((st ushr 16) and 0x3FF) / 1023f * s
        st = st * 1103515245 + 12345
        val gy = ((st ushr 16) and 0x3FF) / 1023f * s
        p.color = Color.argb(if (i % 3 == 0) 42 else 22, 255, 255, 255)
        c.drawCircle(gx, gy, s * 0.003f, p)
    }
}

private fun drawRisographTopo(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, c0, c1, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.style = Paint.Style.STROKE
    p.strokeWidth = s * 0.012f
    for (band in 0 until 10) {
        val baseY = s * (0.12f + band * 0.088f)
        p.color = if (band % 2 == 0) withAlpha(c2, 165) else Color.argb(145, 255, 255, 255)
        val path = Path().apply {
            moveTo(0f, baseY)
            var x = 0f
            while (x <= s) {
                val wave = sin(x / s * PI.toFloat() * 2.2f + band * 0.7f) * s * 0.045f
                lineTo(x, baseY + wave)
                x += s / 48f
            }
        }
        c.drawPath(path, p)
    }
    p.style = Paint.Style.FILL
    p.color = withAlpha(blend(c0, Color.WHITE, 0.45f), 205)
    c.drawCircle(s * 0.72f, s * 0.28f, s * 0.11f, p)
}

private fun drawSwissGridSleeve(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.color = blend(c2, 0xFF0E1016.toInt(), 0.55f); c.drawRect(0f, 0f, s, s, p)
    p.color = c0; c.drawRect(s * 0.08f, s * 0.08f, s * 0.58f, s * 0.58f, p)
    p.color = c1; c.drawRect(s * 0.58f, s * 0.34f, s * 0.92f, s * 0.92f, p)
    p.color = blend(c0, Color.WHITE, 0.65f)
    c.drawCircle(s * 0.33f, s * 0.75f, s * 0.14f, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.008f; p.color = Color.argb(120, 255, 255, 255)
    c.drawLine(s * 0.08f, s * 0.58f, s * 0.92f, s * 0.58f, p)
    c.drawLine(s * 0.58f, s * 0.08f, s * 0.58f, s * 0.92f, p)
    p.style = Paint.Style.FILL
}

private fun drawChromaticEclipse(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, 0f, s, c2, blend(c1, c2, 0.7f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.shader = RadialGradient(s * 0.50f, s * 0.48f, s * 0.44f, intArrayOf(withAlpha(c0, 235), withAlpha(c1, 140), Color.TRANSPARENT), floatArrayOf(0.28f, 0.58f, 1f), Shader.TileMode.CLAMP)
    c.drawCircle(s * 0.50f, s * 0.48f, s * 0.44f, p); p.shader = null
    p.color = blend(c2, 0xFF07080D.toInt(), 0.85f)
    c.drawCircle(s * 0.53f, s * 0.50f, s * 0.22f, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.006f; p.color = Color.argb(145, 255, 255, 255)
    c.drawLine(s * 0.10f, s * 0.48f, s * 0.90f, s * 0.48f, p)
    p.style = Paint.Style.FILL
}

private fun drawOpticalCausticWaves(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, c2, c1, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    listOf(Triple(0.30f, c0, 155), Triple(0.46f, blend(c0, Color.WHITE, 0.35f), 145), Triple(0.64f, c1, 165)).forEachIndexed { idx, (crest, col, a) ->
        p.color = withAlpha(col, a)
        val path = Path().apply {
            moveTo(0f, s)
            var x = 0f
            while (x <= s) {
                val y = s * crest + sin(x / s * PI.toFloat() * (2.2f + idx * 0.6f) + idx * 1.4f) * s * 0.11f
                lineTo(x, y); x += s / 48f
            }
            lineTo(s, s); close()
        }
        c.drawPath(path, p)
    }
}

private fun drawMonolithLightBeam(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, blend(c2, c1, 0.3f), c2, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.shader = LinearGradient(s * 0.25f, 0f, s * 0.92f, s * 0.85f, withAlpha(blend(c0, Color.WHITE, 0.5f), 210), Color.TRANSPARENT, Shader.TileMode.CLAMP)
    c.drawPath(Path().apply { moveTo(s * 0.32f, s * 0.16f); lineTo(s * 0.95f, s * 0.44f); lineTo(s * 0.95f, s); lineTo(s * 0.32f, s * 0.72f); close() }, p)
    p.shader = null
    p.color = c0
    c.drawRoundRect(RectF(s * 0.20f, s * 0.14f, s * 0.48f, s * 0.84f), s * 0.04f, s * 0.04f, p)
    p.color = withAlpha(Color.WHITE, 190)
    c.drawRect(s * 0.20f, s * 0.14f, s * 0.22f, s * 0.84f, p)
}

private fun drawDiffractionSunburst(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, s, s, 0f, c2, c1, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    val cx = s * 0.50f; val cy = s * 0.50f; val r = s * 0.62f
    for (i in 0 until 12) {
        val a0 = i * (2f * PI.toFloat() / 12f)
        val a1 = a0 + 0.20f
        p.color = withAlpha(if (i % 2 == 0) c0 else blend(c0, Color.WHITE, 0.4f), if (i % 2 == 0) 170 else 95)
        c.drawPath(Path().apply { moveTo(cx, cy); lineTo(cx + cos(a0) * r, cy + sin(a0) * r); lineTo(cx + cos(a1) * r, cy + sin(a1) * r); close() }, p)
    }
    p.color = blend(c0, Color.WHITE, 0.6f); c.drawCircle(cx, cy, s * 0.11f, p)
    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.008f; p.color = Color.argb(150, 255, 255, 255)
    c.drawCircle(cx, cy, s * 0.22f, p); c.drawCircle(cx, cy, s * 0.34f, p)
    p.style = Paint.Style.FILL
}

private fun drawHalftoneBotanical(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, c1, c2, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    p.color = withAlpha(c0, 200)
    c.drawPath(Path().apply {
        moveTo(s * 0.22f, s * 0.86f)
        cubicTo(s * 0.12f, s * 0.42f, s * 0.42f, s * 0.14f, s * 0.78f, s * 0.18f)
        cubicTo(s * 0.84f, s * 0.56f, s * 0.56f, s * 0.82f, s * 0.22f, s * 0.86f)
        close()
    }, p)
    p.color = withAlpha(Color.WHITE, 75)
    for (row in 1..6) {
        for (col in 1..6) {
            val px = s * col / 7f; val py = s * row / 7f
            val rad = s * (0.012f + (col + row) * 0.0018f)
            c.drawCircle(px, py, rad, p)
        }
    }
}

private fun drawConcentricSonar(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, s, s, 0f, c2, blend(c1, c2, 0.5f), Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    val ox = s * 0.24f; val oy = s * 0.76f
    p.style = Paint.Style.STROKE
    for (k in 1..8) {
        p.strokeWidth = s * (0.022f - k * 0.0018f).coerceAtLeast(0.005f)
        p.color = withAlpha(if (k % 2 == 0) c1 else c0, (240 - k * 20).coerceAtLeast(60))
        c.drawCircle(ox, oy, s * k * 0.11f, p)
    }
    p.style = Paint.Style.FILL
    p.color = blend(c0, Color.WHITE, 0.65f); c.drawCircle(ox, oy, s * 0.045f, p)
}

private fun drawTidalDiagonalBands(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.color = c2; c.drawRect(0f, 0f, s, s, p)
    val palette = listOf(c0, c1, blend(c0, Color.WHITE, 0.42f), blend(c1, c2, 0.45f), c0)
    palette.forEachIndexed { idx, col ->
        val off = (idx - 1) * s * 0.22f
        p.color = withAlpha(col, 210)
        c.drawPath(Path().apply { moveTo(off, s); lineTo(off + s * 0.18f, s); lineTo(off + s * 0.74f, 0f); lineTo(off + s * 0.56f, 0f); close() }, p)
    }
    p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.006f; p.color = Color.argb(140, 255, 255, 255)
    c.drawRect(s * 0.06f, s * 0.06f, s * 0.94f, s * 0.94f, p)
    p.style = Paint.Style.FILL
}

private fun drawVelvetBokeh(c: Canvas, p: Paint, s: Float, c0: Int, c1: Int, c2: Int) {
    p.shader = LinearGradient(0f, 0f, s, s, c2, c1, Shader.TileMode.CLAMP)
    c.drawRect(0f, 0f, s, s, p); p.shader = null
    listOf(
        Triple(0.32f to 0.34f, 0.34f, c0),
        Triple(0.70f to 0.30f, 0.24f, blend(c0, Color.WHITE, 0.4f)),
        Triple(0.64f to 0.70f, 0.32f, c1),
        Triple(0.28f to 0.72f, 0.20f, blend(c1, c0, 0.5f)),
    ).forEach { (pt, r, col) ->
        val cx = s * pt.first; val cy = s * pt.second; val rr = s * r
        p.shader = RadialGradient(cx, cy, rr, withAlpha(col, 210), withAlpha(col, 20), Shader.TileMode.CLAMP)
        c.drawCircle(cx, cy, rr, p)
        p.shader = null
        p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.006f; p.color = Color.argb(115, 255, 255, 255)
        c.drawCircle(cx, cy, rr * 0.92f, p)
        p.style = Paint.Style.FILL
    }
}

private fun withAlpha(argb: Int, alpha: Int): Int = (argb and 0x00FFFFFF) or ((alpha.coerceIn(0, 255)) shl 24)

private fun blend(from: Int, to: Int, amount: Float) = Color.rgb(
    (Color.red(from) + (Color.red(to) - Color.red(from)) * amount).toInt(),
    (Color.green(from) + (Color.green(to) - Color.green(from)) * amount).toInt(),
    (Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount).toInt(),
)
