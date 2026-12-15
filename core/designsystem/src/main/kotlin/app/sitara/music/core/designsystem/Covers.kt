package app.sitara.music.core.designsystem

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import app.sitara.music.core.model.Artwork
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.map.Mapper
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size
import coil3.size.pxOrElse
import coil3.toBitmap
import coil3.transform.Transformation
import kotlinx.coroutines.withContext

fun sitaraImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context).components { add(CoverMapper) }.build()

private val CoverMapper = Mapper<Artwork, String> { artwork, options ->
    coverUrlOf(artwork)?.let { sizedCoverUrl(it, maxOf(options.size.width.pxOrElse { 0 }, options.size.height.pxOrElse { 0 })) }
}

private object VideoThumbnailCrop : Transformation() {
    override val cacheKey = "app.sitara.videoThumbnailSquare"
    override suspend fun transform(input: Bitmap, size: Size): Bitmap =
        videoThumbnailSquare(input.width, input.height).let { Bitmap.createBitmap(input, it.left, it.top, it.width, it.height) }
}

internal fun coverRequest(context: Context, artwork: Artwork, crossfade: Boolean): ImageRequest? =
    coverUrlOf(artwork)?.let { url -> ImageRequest.Builder(context).data(artwork).crossfade(crossfade).apply { if (needsSquareCrop(url)) transformations(VideoThumbnailCrop) }.build() }

class CoverLook(val colors: CoverColors, val thumbnail: ImageBitmap)
class CoverArt(val bitmap: Bitmap, val colors: CoverColors)

internal fun coverColorsOf(bitmap: Bitmap): CoverColors {
    val grid = Bitmap.createScaledBitmap(bitmap, 8, 8, true)
    val brightest = IntArray(64).also { grid.getPixels(it, 0, 8, 0, 0, 8, 8) }.maxBy { ArtworkPalette.relativeLuminance(it) } or 0xFF000000.toInt()
    val palette = Palette.from(bitmap).generate()
    val dominant = palette.dominantSwatch ?: return CoverColors(listOf(brightest), brightest)
    val accent = palette.vibrantSwatch ?: palette.darkVibrantSwatch ?: palette.lightVibrantSwatch ?: palette.mutedSwatch ?: dominant
    return CoverColors(listOf(dominant.rgb, accent.rgb), brightest)
}

internal fun paletteRequest(context: Context, artwork: Artwork): ImageRequest? =
    coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(128)?.allowHardware(false)?.build()

private val coverLooks = LruCache<Artwork, CoverLook>(32)

private suspend fun loadCoverLook(context: Context, artwork: Artwork): CoverLook? {
    coverLooks[artwork]?.let { return it }
    val request = paletteRequest(context, artwork) ?: return null
    val loader = SingletonImageLoader.get(context)
    val result = loader.execute(request) as? SuccessResult ?: return null
    return withContext(loader.defaults.decoderCoroutineContext) {
        val bmp = result.image.toBitmap()
        CoverLook(coverColorsOf(bmp), Bitmap.createScaledBitmap(bmp, 12, 12, true).asImageBitmap())
    }.also { coverLooks.put(artwork, it) }
}

suspend fun loadCoverArt(context: Context, artwork: Artwork, px: Int): CoverArt? {
    val request = coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(px)?.allowHardware(false)?.build() ?: return null
    val loader = SingletonImageLoader.get(context)
    val result = loader.execute(request) as? SuccessResult ?: return null
    return withContext(loader.defaults.decoderCoroutineContext) { result.image.toBitmap().let { CoverArt(it, coverColorsOf(it)) } }
}

@Composable
fun rememberCoverLook(artwork: Artwork): CoverLook? = LocalContext.current.let { ctx ->
    produceState(coverLooks[artwork], artwork) { value = loadCoverLook(ctx, artwork) }.value
}

@Composable
fun rememberArtworkTheme(artwork: Artwork, dark: Boolean = true, look: CoverLook? = rememberCoverLook(artwork)): ArtworkTheme =
    remember(artwork, look, dark) { ArtworkPalette.coverTheme(artwork, look?.colors, dark) }

@Composable
fun animateArtworkColor(argb: Int, label: String): Color =
    animateColorAsState(Color(argb), SitaraMotion.orReduced(LocalReducedMotion.current, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = label).value
