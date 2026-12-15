package app.sitara.music.core.designsystem

import androidx.compose.ui.unit.IntRect
import app.sitara.music.core.model.Artwork

private val COVER_BUCKETS = intArrayOf(120, 240, 544, 1080)
private val RESIZABLE_HOST = Regex("^https://[^/]+\\.(googleusercontent|ggpht)\\.com/")
private val VIDEO_THUMBNAIL = Regex("^https://i\\d*\\.ytimg\\.com/vi(_webp)?/")
private val THUMBNAIL_SIZE = Regex("=w\\d+-h\\d+")
private val AVATAR_SIZE = Regex("=s\\d+(?=-|$)")

fun coverUrlOf(artwork: Artwork): String? = artwork.imageUrl?.takeIf { it.isNotBlank() }

fun sizedCoverUrl(url: String, px: Int): String {
    if (!RESIZABLE_HOST.containsMatchIn(url)) return url
    val side = if (px <= 0) 544 else COVER_BUCKETS.firstOrNull { it >= px } ?: COVER_BUCKETS.last()
    return url.replace(THUMBNAIL_SIZE, "=w$side-h$side").replace(AVATAR_SIZE, "=s$side")
}

fun needsSquareCrop(url: String): Boolean = VIDEO_THUMBNAIL.containsMatchIn(url)

fun videoThumbnailSquare(width: Int, height: Int): IntRect {
    val side = minOf(height, width * 9 / 16).coerceAtLeast(1)
    val left = (width - side) / 2; val top = (height - side) / 2
    return IntRect(left, top, left + side, top + side)
}
