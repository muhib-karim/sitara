package app.sitara.music.core.designsystem

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.palette.graphics.Palette
import app.sitara.music.core.common.OklchPalette
import app.sitara.music.core.common.QrCode
import app.sitara.music.core.common.SitaraNativeCore
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.Palette as ModelPalette
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.Track
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.map.Mapper
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.request.transformations
import coil3.size.Size as CoilSize
import coil3.size.pxOrElse
import coil3.toBitmap
import coil3.transform.Transformation
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object SitaraIcons {
    private fun icon(name: String, filled: Boolean = true, mirror: Boolean = false, block: PathBuilder.() -> Unit): ImageVector = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
        if (filled) path(fill = SolidColor(Color.Black), pathBuilder = block) else path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block)
    }.build()
    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) { moveTo(cx + r, cy); arcTo(r, r, 0f, true, true, cx - r, cy); arcTo(r, r, 0f, true, true, cx + r, cy) }
    private fun PathBuilder.cogPt(r: Float, deg: Float, start: Boolean = false) = (deg * PI / 180.0).let { rad -> val x = 12f + r * cos(rad).toFloat(); val y = 12f + r * sin(rad).toFloat(); if (start) moveTo(x, y) else lineTo(x, y) }
    val Play = icon("play") { moveTo(7f, 4.5f); lineTo(19.5f, 12f); lineTo(7f, 19.5f); close() }
    val Pause = icon("pause") { moveTo(6f, 4.5f); lineTo(10f, 4.5f); lineTo(10f, 19.5f); lineTo(6f, 19.5f); close(); moveTo(14f, 4.5f); lineTo(18f, 4.5f); lineTo(18f, 19.5f); lineTo(14f, 19.5f); close() }
    val Next = icon("next") { moveTo(5f, 5f); lineTo(15.5f, 12f); lineTo(5f, 19f); close(); moveTo(17f, 5.5f); lineTo(19f, 5.5f); lineTo(19f, 18.5f); lineTo(17f, 18.5f); close() }
    val Previous = icon("previous") { moveTo(19f, 5f); lineTo(8.5f, 12f); lineTo(19f, 19f); close(); moveTo(5f, 5.5f); lineTo(7f, 5.5f); lineTo(7f, 18.5f); lineTo(5f, 18.5f); close() }
    val Home = icon("home", false) { moveTo(4f, 10.2f); lineTo(12f, 3.8f); lineTo(20f, 10.2f); lineTo(20f, 19f); quadTo(20f, 20f, 19f, 20f); lineTo(14.5f, 20f); lineTo(14.5f, 14.5f); quadTo(14.5f, 13.5f, 13.5f, 13.5f); lineTo(10.5f, 13.5f); quadTo(9.5f, 13.5f, 9.5f, 14.5f); lineTo(9.5f, 20f); lineTo(5f, 20f); quadTo(4f, 20f, 4f, 19f); close() }
    val Search = icon("search", false) { circle(10.5f, 10.5f, 6.5f); moveTo(15.5f, 15.5f); lineTo(20.5f, 20.5f) }
    val Library = icon("library", false) { moveTo(5f, 4f); lineTo(5f, 20f); moveTo(9.5f, 4f); lineTo(9.5f, 20f); moveTo(14f, 5f); lineTo(19.5f, 19f) }
    val Shuffle = icon("shuffle", false) { moveTo(3f, 7f); lineTo(7f, 7f); curveTo(12f, 7f, 12f, 17f, 17f, 17f); lineTo(21f, 17f); moveTo(3f, 17f); lineTo(7f, 17f); curveTo(12f, 17f, 12f, 7f, 17f, 7f); lineTo(21f, 7f); moveTo(18.5f, 4.5f); lineTo(21f, 7f); lineTo(18.5f, 9.5f); moveTo(18.5f, 14.5f); lineTo(21f, 17f); lineTo(18.5f, 19.5f) }
    val Repeat = icon("repeat", false) { moveTo(4f, 11f); lineTo(4f, 9f); curveTo(4f, 7.5f, 5f, 6.5f, 6.5f, 6.5f); lineTo(19f, 6.5f); moveTo(16.5f, 4f); lineTo(19f, 6.5f); lineTo(16.5f, 9f); moveTo(20f, 13f); lineTo(20f, 15f); curveTo(20f, 16.5f, 19f, 17.5f, 17.5f, 17.5f); lineTo(5f, 17.5f); moveTo(7.5f, 15f); lineTo(5f, 17.5f); lineTo(7.5f, 20f) }
    val Lyrics = icon("lyrics", false) { moveTo(4f, 6f); lineTo(20f, 6f); moveTo(4f, 11f); lineTo(16f, 11f); moveTo(4f, 16f); lineTo(12f, 16f); moveTo(18f, 14f); lineTo(18f, 19f) }
    val Queue = icon("queue", false) { moveTo(4f, 6f); lineTo(14f, 6f); moveTo(4f, 11f); lineTo(14f, 11f); moveTo(4f, 16f); lineTo(10f, 16f); moveTo(16f, 12f); lineTo(21f, 15.5f); lineTo(16f, 19f); close() }
    val Settings = icon("settings", false) { circle(12f, 12f, 3f); for (i in 0 until 8) { val b = i * 45f - 90f; cogPt(7.2f, b - 15f, i == 0); cogPt(9.5f, b - 7.5f); cogPt(9.5f, b + 7.5f); cogPt(7.2f, b + 15f) }; close() }
    val ChevronDown = icon("chevron_down", false) { moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f) }
    val ChevronRight = icon("chevron_right", false, true) { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
    val Back = icon("back", false, true) { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
    val Close = icon("close", false) { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Check = icon("check", false) { moveTo(5f, 12.5f); lineTo(10f, 17.5f); lineTo(19f, 7f) }
    val List = icon("list", false) { for (y in listOf(6f, 12f, 18f)) { moveTo(4f, y); lineTo(5f, y); moveTo(10f, y); lineTo(20f, y) } }
    val Grid = icon("grid", false) { for (x in listOf(4f, 14f)) for (y in listOf(4f, 14f)) { moveTo(x, y); lineTo(x + 6f, y); lineTo(x + 6f, y + 6f); lineTo(x, y + 6f); close() } }
    val Recent = icon("recent", false) { moveTo(4f, 12f); arcTo(8f, 8f, 0f, true, true, 20f, 12f); arcTo(8f, 8f, 0f, true, true, 4f, 12f); moveTo(12f, 7.5f); lineTo(12f, 12f); lineTo(15f, 14f) }
    val Sort = icon("sort", false) { moveTo(4f, 7f); lineTo(20f, 7f); moveTo(4f, 12f); lineTo(15f, 12f); moveTo(4f, 17f); lineTo(10f, 17f) }
    private val heart: PathBuilder.() -> Unit = { moveTo(12f, 20f); curveTo(8f, 17f, 3f, 13f, 3f, 8f); curveTo(3f, 3f, 9f, 2f, 12f, 7f); curveTo(15f, 2f, 21f, 3f, 21f, 8f); curveTo(21f, 13f, 16f, 17f, 12f, 20f); close() }
    val Heart = icon("heart", false, block = heart); val HeartFilled = icon("heart_filled", block = heart)
    val More = icon("more") { for (x in listOf(5.5f, 12f, 18.5f)) { moveTo(x - 1.65f, 12f); arcTo(1.65f, 1.65f, 0f, true, true, x + 1.65f, 12f); arcTo(1.65f, 1.65f, 0f, true, true, x - 1.65f, 12f); close() } }
    val DragHandle = icon("drag_handle", false) { for (y in listOf(9f, 15f)) { moveTo(5f, y); lineTo(19f, y) } }
    val Add = icon("add", false) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }; val Minus = icon("minus", false) { moveTo(5f, 12f); lineTo(19f, 12f) }
    val Equaliser = icon("equaliser", false) { for ((x, k) in listOf(6f to 14f, 12f to 8.5f, 18f to 15.5f)) { moveTo(x, 4.5f); lineTo(x, k - 2.1f); moveTo(x, k + 2.1f); lineTo(x, 19.5f); circle(x, k, 2.1f) } }
    val Volume = icon("volume", false) { moveTo(4f, 9.5f); lineTo(7.5f, 9.5f); lineTo(12f, 5.5f); lineTo(12f, 18.5f); lineTo(7.5f, 14.5f); lineTo(4f, 14.5f); close(); moveTo(16f, 8.5f); arcTo(5f, 5f, 0f, false, true, 16f, 15.5f) }
    val Timer = icon("timer", false) { circle(12f, 13f, 7f); moveTo(12f, 13f); lineTo(12f, 9f); moveTo(10f, 3f); lineTo(14f, 3f) }
    val Retry = icon("retry", false) { moveTo(12f, 5f); arcTo(7f, 7f, 0f, true, false, 16.95f, 7.05f); moveTo(9.5f, 2.5f); lineTo(12f, 5f); lineTo(9.5f, 7.5f) }
    val Download = icon("download", false) { moveTo(12f, 4f); lineTo(12f, 15f); moveTo(7f, 10.5f); lineTo(12f, 15.5f); lineTo(17f, 10.5f); moveTo(5f, 20f); lineTo(19f, 20f) }
    val Downloaded = icon("downloaded", false) { circle(12f, 12f, 8f); moveTo(8.5f, 12.5f); lineTo(11f, 15f); lineTo(15.5f, 9.5f) }
    val Delete = icon("delete", false) { moveTo(4f, 7f); lineTo(20f, 7f); moveTo(10f, 4f); lineTo(14f, 4f); moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f) }
    val Import = icon("import", false) { moveTo(4f, 7f); lineTo(12f, 7f); moveTo(4f, 12f); lineTo(12f, 12f); moveTo(4f, 17f); lineTo(10f, 17f); moveTo(18f, 4f); lineTo(18f, 17f); moveTo(14.5f, 13.5f); lineTo(18f, 17f); lineTo(21.5f, 13.5f) }
    val Phone = icon("phone", false) { moveTo(9f, 3f); lineTo(15f, 3f); quadTo(17f, 3f, 17f, 5f); lineTo(17f, 19f); quadTo(17f, 21f, 15f, 21f); lineTo(9f, 21f); quadTo(7f, 21f, 7f, 19f); lineTo(7f, 5f); quadTo(7f, 3f, 9f, 3f); close(); moveTo(11f, 18f); lineTo(13f, 18f) }
    val Folder = icon("folder", false) { moveTo(3.5f, 7f); quadTo(3.5f, 5f, 5.5f, 5f); lineTo(9.5f, 5f); lineTo(11.5f, 7.5f); lineTo(18.5f, 7.5f); quadTo(20.5f, 7.5f, 20.5f, 9.5f); lineTo(20.5f, 17f); quadTo(20.5f, 19f, 18.5f, 19f); lineTo(5.5f, 19f); quadTo(3.5f, 19f, 3.5f, 17f); close() }
    val Stats = icon("stats", false) { moveTo(5f, 20f); lineTo(5f, 13f); moveTo(10f, 20f); lineTo(10f, 5f); moveTo(15f, 20f); lineTo(15f, 10f); moveTo(20f, 20f); lineTo(20f, 15f) }
    val Info = icon("info", false) { circle(12f, 12f, 9f); moveTo(12f, 11f); lineTo(12f, 16.5f); moveTo(12f, 7.5f); lineTo(12f, 7.6f) }
    val Share = icon("share", false) { moveTo(12f, 15f); lineTo(12f, 3.5f); moveTo(7.5f, 8f); lineTo(12f, 3.5f); lineTo(16.5f, 8f); moveTo(8f, 11f); lineTo(5f, 11f); lineTo(5f, 20.5f); lineTo(19f, 20.5f); lineTo(19f, 11f); lineTo(16f, 11f) }
    val Star = icon("star") { moveTo(12f, 2f); curveTo(12.8f, 8f, 16f, 11.2f, 22f, 12f); curveTo(16f, 12.8f, 12.8f, 16f, 12f, 22f); curveTo(11.2f, 16f, 8f, 12.8f, 2f, 12f); curveTo(8f, 11.2f, 11.2f, 8f, 12f, 2f); close() }
    val SignalPath = icon("signal_path", false) { moveTo(3f, 12f); lineTo(5.5f, 12f); lineTo(7.5f, 15.5f); lineTo(10.5f, 5f); lineTo(14f, 19f); lineTo(16.8f, 9f); lineTo(18.5f, 12f); lineTo(21f, 12f) }
    val Cinema = icon("cinema", false) { moveTo(3.5f, 9.5f); lineTo(3.5f, 6.5f); quadTo(3.5f, 5f, 5f, 5f); lineTo(8.5f, 5f); moveTo(15.5f, 5f); lineTo(19f, 5f); quadTo(20.5f, 5f, 20.5f, 6.5f); lineTo(20.5f, 9.5f); moveTo(20.5f, 14.5f); lineTo(20.5f, 17.5f); quadTo(20.5f, 19f, 19f, 19f); lineTo(15.5f, 19f); moveTo(8.5f, 19f); lineTo(5f, 19f); quadTo(3.5f, 19f, 3.5f, 17.5f); lineTo(3.5f, 14.5f) }
    val Vinyl = icon("vinyl", false) { circle(12f, 12f, 8.5f); circle(12f, 12f, 2.5f); moveTo(6.5f, 12f); arcTo(5.5f, 5.5f, 0f, false, true, 10.58f, 6.69f); moveTo(17.5f, 12f); arcTo(5.5f, 5.5f, 0f, false, true, 13.42f, 17.31f) }
    val Vocal = icon("vocal", false) { moveTo(9f, 6.5f); arcTo(3f, 3f, 0f, false, true, 15f, 6.5f); lineTo(15f, 11.5f); arcTo(3f, 3f, 0f, false, true, 9f, 11.5f); close(); moveTo(6f, 11.5f); arcTo(6f, 6f, 0f, false, false, 18f, 11.5f); moveTo(12f, 17.5f); lineTo(12f, 20.5f); moveTo(8.5f, 20.5f); lineTo(15.5f, 20.5f) }
    val Loop = icon("loop", false) { moveTo(4f, 10.5f); lineTo(4f, 8.5f); quadTo(4f, 6.5f, 6f, 6.5f); lineTo(19f, 6.5f); moveTo(16.5f, 4f); lineTo(19f, 6.5f); lineTo(16.5f, 9f); moveTo(20f, 13.5f); lineTo(20f, 15.5f); quadTo(20f, 17.5f, 18f, 17.5f); lineTo(5f, 17.5f); moveTo(7.5f, 15f); lineTo(5f, 17.5f); lineTo(7.5f, 20f); moveTo(9.5f, 10f); lineTo(9.5f, 14f); moveTo(14.5f, 10f); lineTo(14.5f, 14f) }
    val Crossfeed = icon("crossfeed", false) { circle(9.2f, 12f, 5.2f); circle(14.8f, 12f, 5.2f) }
}

data class ArtworkTheme(val accent: Int, val onAccent: Int, val backdropTop: Int, val backdropBottom: Int, val content: Int)
data class CoverColors(val swatches: List<Int>, val brightest: Int)
private const val OPAQUE_MASK = 0xFF000000.toInt(); private const val MAX_CAPPED_LUMA = 0.44f + (1f - 0.44f) * 0.28f; private const val TWO_PI = (2.0 * PI).toFloat()

object ArtworkPalette {
    private const val WHITE = 0xFFFFFFFF.toInt(); private const val NEAR_BLACK = 0xFF080808.toInt(); private const val BLACK = 0xFF000000.toInt()
    fun themeFrom(colors: List<Int>, dark: Boolean): ArtworkTheme {
        require(colors.isNotEmpty())
        val seed = colors.first().let { if (OklchPalette.chroma(it) >= 0.08f) it else colors.maxBy(OklchPalette::chroma) }
        val (h, rawS, _) = toHsl(seed); val s = if (OklchPalette.chroma(seed) < 0.08f) 0f else rawS.coerceIn(0.25f, 0.60f)
        val aSeed = colors.getOrNull(1)?.takeIf { OklchPalette.chroma(it) >= 0.08f }; val aH = aSeed?.let { toHsl(it).first } ?: h
        val aS = when { aSeed != null -> toHsl(aSeed).second.coerceIn(0.45f, 0.9f); s == 0f -> 0f; else -> s.coerceIn(0.45f, 0.9f) }
        val top = fromHsl(h, (s * (if (dark) 0.7f else 0.6f)).coerceAtMost(if (dark) 0.6f else 0.55f), if (dark) 0.26f else 0.86f)
        val bottom = fromHsl(h, (s * (if (dark) 0.5f else 0.3f)).coerceAtMost(if (dark) 0.4f else 0.3f), if (dark) 0.07f else 0.96f)
        var accentL = if (dark) 0.68f else 0.42f; var accent = fromHsl(aH, aS, accentL); var onAccent = bestOn(accent)
        while ((contrast(accent, onAccent) < 4.5 || contrast(accent, top) < 4.5) && accentL in 0.05f..0.95f) { accentL += if (dark) 0.03f else -0.03f; accent = fromHsl(aH, aS, accentL); onAccent = bestOn(accent) }
        return ArtworkTheme(accent, onAccent, top, bottom, if (dark) WHITE else NEAR_BLACK)
    }
    fun oklchMeshColors(colors: List<Int>, dark: Boolean = true): List<Int> = SitaraNativeCore.extractOklchPalette(colors.toIntArray(), dark).mesh.toList()
    fun coverTheme(artwork: Artwork, cover: CoverColors?, dark: Boolean): ArtworkTheme = themeFrom(cover?.swatches?.takeIf { it.isNotEmpty() } ?: artwork.colors, dark)
    fun stageScrim(brightest: Int, theme: ArtworkTheme, text: Int): Float { var s = ArtworkScrim.Floor; while (s < 1f && contrast(text, stageBrightest(brightest, theme, s)) < 4.5) s += 0.02f; return s.coerceAtMost(1f) }
    fun stageBrightest(brightest: Int, theme: ArtworkTheme, scrim: Float): Int = over(theme.accent, ArtworkScrim.Glow, over(BLACK, scrim, over(theme.backdropTop, ArtworkScrim.Wash, brightest)))
    private fun over(top: Int, alpha: Float, bottom: Int): Int { val ch = { sh: Int -> ((((top shr sh) and 0xFF) * alpha + ((bottom shr sh) and 0xFF) * (1f - alpha)) + 0.5f).toInt().coerceIn(0, 255) }; return OPAQUE_MASK or (ch(16) shl 16) or (ch(8) shl 8) or ch(0) }
    private fun bestOn(color: Int) = if (contrast(color, WHITE) >= contrast(color, NEAR_BLACK)) WHITE else NEAR_BLACK
    fun inkOn(block: Int): Int = OklchPalette.inkOn(block); fun relativeLuminance(argb: Int): Double = OklchPalette.relativeLuminance(argb)
    fun contrast(a: Int, b: Int): Double = OklchPalette.contrast(a, b); fun saturation(argb: Int): Float = toHsl(argb).second
    fun lightness(argb: Int): Float = toHsl(argb).third; fun toHsl(argb: Int) = OklchPalette.toHsl(argb); fun fromHsl(h: Float, s: Float, l: Float) = OklchPalette.fromHsl(h, s, l)
}
object ArtworkScrim { const val Wash = 0.34f; const val Glow = 0.22f; const val Floor = 0.28f; const val Bottom = 0.74f; const val InactiveLyric = 0.78f }

@Composable fun ArtworkBackdrop(artwork: Artwork, modifier: Modifier = Modifier, look: CoverLook? = rememberCoverLook(artwork), theme: ArtworkTheme = rememberArtworkTheme(artwork, look = look), ambientCanvas: Boolean = false, isPlaying: Boolean = false, showOrbitalRing: Boolean = true, dark: Boolean = true) {
    val reduced = LocalReducedMotion.current; val intensity = LocalAmbientIntensity.current.coerceIn(0f, 1.5f)
    Box(modifier.background(if (dark) SitaraColors.Obsidian else SitaraColors.Alabaster)) {
        if (!LocalArtworkWash.current) return@Box
        val wash = animateArtworkColor(theme.backdropTop, "wash"); val glow = animateArtworkColor(theme.accent, "glow")
        if (!dark) {
            Box(Modifier.fillMaxSize().drawWithCache {
                val sheen = Brush.radialGradient(listOf(glow.copy((0.16f * intensity).coerceAtMost(0.22f)), Color.Transparent), Offset(size.width * 0.50f, size.height * 0.24f), size.maxDimension * 0.62f)
                val paper = Brush.verticalGradient(0f to SitaraColors.Alabaster.copy(0.66f), 0.50f to SitaraColors.Alabaster.copy(0.86f), 1f to SitaraColors.Alabaster)
                onDrawBehind { drawRect(sheen); drawRect(paper) }
            }); return@Box
        }
        val scrim = animateFloatAsState(remember(look, theme) { ArtworkPalette.stageScrim(look?.colors?.brightest ?: theme.backdropTop, theme, SitaraColors.StageSecondary.toArgb()) }, SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = "scrim").value
        ArtworkMeshCanvas(artwork, look, theme, isPlaying, reduced, Modifier.fillMaxSize().graphicsLayer { alpha = 0.22f })
        if (ambientCanvas && intensity > 0.02f) AmbientOrbitalCanvas(theme, isPlaying, Modifier.fillMaxSize().graphicsLayer { alpha = 0.20f }, showOrbitalRing)
        Box(Modifier.fillMaxSize().drawWithCache {
            val shade = Brush.verticalGradient(0f to SitaraColors.Obsidian.copy(maxOf(scrim, 0.74f)), 0.48f to SitaraColors.Obsidian.copy(maxOf(scrim, 0.85f)), 0.80f to SitaraColors.Obsidian.copy(0.92f), 1f to SitaraColors.Obsidian.copy(0.96f))
            val sheen = Brush.radialGradient(listOf(glow.copy((ArtworkScrim.Glow * 0.35f * intensity).coerceAtMost(0.10f)), Color.Transparent), Offset(size.width * 0.50f, size.height * 0.28f), size.maxDimension * 0.62f)
            onDrawBehind { drawRect(wash.copy(ArtworkScrim.Wash * 0.08f * intensity)); drawRect(shade); drawRect(sheen) }
        })
    }
}

fun smootherStep(t: Float): Float = t.coerceIn(0f, 1f).let { x -> x * x * x * (x * (x * 6f - 15f) + 10f) }
fun rec709Luma(argb: Int): Float = 0.2126f * (((argb shr 16) and 0xFF) / 255f) + 0.7152f * (((argb shr 8) and 0xFF) / 255f) + 0.0722f * ((argb and 0xFF) / 255f)
fun softKneeLuma(luma: Float): Float = if (luma > 0.44f) 0.44f + (luma - 0.44f) * 0.28f else luma
fun applySoftKneeLumaCap(argb: Int): Int {
    val luma = rec709Luma(argb); if (luma <= 0.44f || luma <= 1e-5f) return argb or OPAQUE_MASK; val s = softKneeLuma(luma) / luma
    return OPAQUE_MASK or ((((argb shr 16) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((((argb shr 8) and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255) shl 8) or ((argb and 0xFF) * s + 0.5f).toInt().coerceIn(0, 255)
}
fun hueDistanceDegrees(h1: Float, h2: Float): Float = abs((((h1 % 360f) + 360f) % 360f) - (((h2 % 360f) + 360f) % 360f)).let { min(it, 360f - it) }
internal fun isAchromaticColor(argb: Int): Boolean = OklchPalette.chroma(argb) < 0.04f || OklchPalette.toHsl(argb).second < 0.12f
fun refineMeshColor(argb: Int): Int {
    if (isAchromaticColor(argb)) return OklchPalette.fromHsl(0f, 0f, softKneeLuma(rec709Luma(argb)).coerceIn(0.12f, MAX_CAPPED_LUMA))
    val (h, s, l) = OklchPalette.toHsl(argb); val boost = 1.35f - smootherStep(((s - 0.12f) / 0.70f).coerceIn(0f, 1f)) * (1.35f - 1.18f)
    return applySoftKneeLumaCap(OklchPalette.fromHsl(h, (s * boost).coerceIn(0.24f, 0.94f), l.coerceIn(0.20f, 0.56f)))
}
fun clampMeshSlotOklch(argb: Int): Int = OklchPalette.srgbToOklch(argb).let { ok -> OklchPalette.oklchToSrgb(ok.l.coerceIn(0.13f, 0.27f), if (ok.c < 0.02f) 0f else (ok.c * 1.4f).coerceIn(0.07f, 0.16f), ok.h) }

data class MeshPalette(val primary: Int, val secondary: Int, val tertiary: Int, val quaternary: Int, val isAchromatic: Boolean) {
    val slots: List<Int> get() = listOf(primary, secondary, tertiary, quaternary)
    companion object {
        private val DEFAULT_PALETTE = MeshPalette(0xFF1A1816.toInt(), 0xFF221E1A.toInt(), 0xFF16161A.toInt(), 0xFF121214.toInt(), true)
        private val FILL_OFFSETS = listOf(Triple(28f, 0.96f, 1.12f), Triple(-32f, 0.90f, 0.84f), Triple(56f, 0.86f, 1.04f), Triple(-58f, 0.88f, 0.92f), Triple(92f, 0.82f, 1.00f), Triple(-92f, 0.84f, 0.88f), Triple(135f, 0.80f, 0.96f))
        fun fromPixels(pixels: IntArray, width: Int = 0, height: Int = 0): MeshPalette {
            if (pixels.isEmpty()) return DEFAULT_PALETTE
            val (gw, gh) = if (width > 0 && height > 0 && width * height <= pixels.size) width to height else sqrt(pixels.size.toDouble()).toInt().let { if (it * it == pixels.size && it > 1) it to it else pixels.size to 1 }
            val binW = FloatArray(24); val binR = FloatArray(24); val binG = FloatArray(24); val binB = FloatArray(24); val binSat = FloatArray(24)
            var achromW = 0f; var achromLuma = 0f; val halfW = max((gw - 1) * 0.5f, 1f); val halfH = max((gh - 1) * 0.5f, 1f)
            for (idx in 0 until min(gw * gh, pixels.size)) {
                val argb = pixels[idx] or OPAQUE_MASK; val nx = if (gw > 1) (idx % gw - halfW) / halfW else 0f; val ny = if (gh > 1) (idx / gw - halfH) / halfH else 0f
                val w = 0.80f + 0.20f * smootherStep(1f - min(hypot(nx.toDouble(), ny.toDouble()).toFloat() / 1.4142135f, 1f))
                if (isAchromaticColor(argb)) { achromW += w; achromLuma += rec709Luma(argb) * w } else { val (h, s, _) = OklchPalette.toHsl(argb); val bin = (((h % 360f) + 360f) % 360f / 15f).toInt().coerceIn(0, 23); binW[bin] += w; binR[bin] += ((argb shr 16) and 0xFF) * w; binG[bin] += ((argb shr 8) and 0xFF) * w; binB[bin] += (argb and 0xFF) * w; binSat[bin] += s * w }
            }
            val chromW = binW.sum(); val totalW = achromW + chromW; val fallback = if (achromW > 1e-4f) achromLuma / achromW else 0.22f
            if (totalW <= 1e-4f || chromW / totalW < 0.12f) return buildAchromaticPalette(fallback)
            val buckets = (0 until 24).mapNotNull { i ->
                val w = binW[i].takeIf { it > 0f } ?: return@mapNotNull null
                val mean = OPAQUE_MASK or ((binR[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 16) or ((binG[i] / w + 0.5f).toInt().coerceIn(0, 255) shl 8) or (binB[i] / w + 0.5f).toInt().coerceIn(0, 255)
                if (isAchromaticColor(mean)) null else refineMeshColor(mean).let { r -> Triple(r, w, w * (0.55f + 0.45f * smootherStep((binSat[i] / w).coerceIn(0f, 1f)))) }
            }
            val primary = buckets.maxByOrNull { it.second } ?: return buildAchromaticPalette(fallback)
            return completeChromaticPalette((listOf(primary) + buckets.filter { it !== primary }.sortedByDescending { it.third }).map { it.first to OklchPalette.toHsl(it.first).first })
        }
        fun fromColors(colors: List<Int>): MeshPalette { if (colors.isEmpty()) return DEFAULT_PALETTE; val ch = colors.filterNot(::isAchromaticColor); return if (ch.isEmpty()) buildAchromaticPalette(colors.map(::rec709Luma).average().toFloat()) else completeChromaticPalette(ch.map { val r = refineMeshColor(it); r to OklchPalette.toHsl(r).first }) }
        fun fromArtwork(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme): MeshPalette {
            if (look != null) { val w = look.thumbnail.width; val h = look.thumbnail.height; if (w > 0 && h > 0) runCatching { IntArray(w * h).also(look.thumbnail::readPixels) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { return fromPixels(it, w, h) }; return fromColors(look.colors.swatches + artwork.colors + listOf(theme.backdropTop, theme.accent)) }
            return fromColors(artwork.colors + listOf(theme.backdropTop, theme.accent))
        }
        private fun buildAchromaticPalette(meanLuma: Float) = softKneeLuma(meanLuma).coerceIn(0.16f, 0.36f).let { b -> MeshPalette(OklchPalette.fromHsl(0f, 0f, b), OklchPalette.fromHsl(0f, 0f, (b * 0.72f).coerceIn(0.11f, 0.26f)), OklchPalette.fromHsl(0f, 0f, (b * 1.28f).coerceIn(0.24f, 0.44f)), OklchPalette.fromHsl(0f, 0f, (b * 0.56f).coerceIn(0.09f, 0.20f)), true) }
        private fun completeChromaticPalette(candidates: List<Pair<Int, Float>>): MeshPalette {
            val selected = ArrayList<Int>(4); val hues = ArrayList<Float>(4)
            for ((c, h) in candidates) { if (selected.size >= 4) break; if (hues.all { hueDistanceDegrees(h, it) >= 15f }) { selected += c; hues += h } }
            val seed = selected.first(); val (sh, ss, sl) = OklchPalette.toHsl(seed)
            for ((deg, satMul, lumMul) in FILL_OFFSETS) { if (selected.size >= 4) break; val c = applySoftKneeLumaCap(OklchPalette.fromHsl(((sh + deg) % 360f + 360f) % 360f, (ss * satMul).coerceIn(0.28f, 0.92f), (sl * lumMul).coerceIn(0.22f, 0.54f))); val h = OklchPalette.toHsl(c).first; if (hues.all { hueDistanceDegrees(h, it) >= 15f }) { selected += c; hues += h } }
            while (selected.size < 4) selected += seed; return MeshPalette(selected[0], selected[1], selected[2], selected[3], false)
        }
    }
}

@Composable private fun InfiniteTransition.meshPhase(ms: Int, label: String) = animateFloat(0f, TWO_PI, infiniteRepeatable(tween(ms, easing = LinearEasing), RepeatMode.Restart), label)
@Composable fun ArtworkMeshCanvas(artwork: Artwork, look: CoverLook?, theme: ArtworkTheme, isPlaying: Boolean, reduced: Boolean, modifier: Modifier = Modifier) {
    val palette = remember(artwork, look, theme) { MeshPalette.fromArtwork(artwork, look, theme) }; val intensity = LocalAmbientIntensity.current.coerceIn(0f, 1.5f)
    val cs = palette.slots.mapIndexed { i, argb -> animateArtworkColor(clampMeshSlotOklch(argb), "m$i") }; val grain = remember { ShaderBrush(BitmapShader(grainNoiseTile(), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)) }
    val audioEnergy = LocalAudioEnergy.current; val thumb = look?.thumbnail; val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "meshFlow") else null
    val ps = listOf(17_300, 23_900, 31_100, 41_900).mapIndexed { i, ms -> tr?.meshPhase(ms, "mP$i") }
    Box(modifier.drawWithCache {
        val w = size.width; val h = size.height; val maxD = size.maxDimension.coerceAtLeast(1f)
        val baseWash = Brush.linearGradient(0f to cs[0].copy(0.90f), 0.48f to cs[1].copy(0.76f), 1f to cs[3].copy(0.92f), start = Offset.Zero, end = Offset(w, h))
        val pools = listOf(0.78f to maxD * 0.78f, 0.68f to maxD * 0.72f, 0.56f to maxD * 0.62f, 0.54f to maxD * 0.64f).mapIndexed { i, (a, r) -> smootherStepRadialBrush(cs[i], a * intensity, r) to r }
        val ribbonBrush = Brush.linearGradient(0f to Color.Transparent, 0.22f to cs[2].copy(0.24f), 0.55f to cs[1].copy(0.28f), 0.82f to cs[0].copy(0.16f), 1f to Color.Transparent, start = Offset(0f, h * 0.24f), end = Offset(w, h * 0.68f))
        val strokes = listOf(0.40f to Stroke(maxD * 0.17f, cap = StrokeCap.Round), 0.50f to Stroke(maxD * 0.085f, cap = StrokeCap.Round), 0.32f to Stroke(maxD * 0.032f, cap = StrokeCap.Round))
        val path = Path(); val ow = (w * 1.18f).roundToInt().coerceAtLeast(1); val oh = (h * 1.18f).roundToInt().coerceAtLeast(1)
        val osOff = IntOffset(((w - ow) * 0.5f).roundToInt(), ((h - oh) * 0.5f).roundToInt()); val osSz = IntSize(ow, oh)
        onDrawBehind {
            val p0 = ps[0]?.value ?: 0.55f; val p1 = ps[1]?.value ?: 2.15f; val p2 = ps[2]?.value ?: 1.10f; val p3 = ps[3]?.value ?: 4.20f; val e = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
            drawRect(baseWash); if (thumb != null && w >= 1f && h >= 1f && intensity > 0.05f) drawImage(thumb, dstOffset = osOff, dstSize = osSz, alpha = (0.36f * intensity).coerceAtMost(0.45f), filterQuality = FilterQuality.Medium)
            listOf(Triple(0.24f + 0.14f * cos(p0), 0.24f + 0.10f * sin(p0), 0.08f), Triple(0.76f + 0.13f * cos(p1 + 1.2f), 0.64f + 0.12f * sin(p1), 0.06f), Triple(0.78f + 0.12f * sin(p2), 0.20f + 0.11f * cos(p2), 0.09f), Triple(0.22f + 0.13f * sin(p3 + 0.7f), 0.76f + 0.10f * cos(p3), 0.05f)).forEachIndexed { idx, (fx, fy, amp) -> translate(w * fx, h * fy) { drawCircle(pools[idx].first, pools[idx].second * (1f + e * amp), Offset.Zero) } }
            val ws = sin(p0 + p2) * h * 0.055f; val wl = cos(p1) * h * 0.045f; path.reset(); path.moveTo(-w * 0.12f, h * 0.40f + ws); path.cubicTo(w * 0.28f, h * 0.18f - wl, w * 0.66f, h * 0.62f + wl, w * 1.12f, h * 0.34f - ws)
            val boost = ((1f + e * 0.32f) * intensity).coerceAtMost(1.35f); strokes.forEach { (a, s) -> drawPath(path, ribbonBrush, alpha = a * boost, style = s) }; drawRect(grain, alpha = 0.015f)
        }
    })
}

@Composable fun AmbientOrbitalCanvas(theme: ArtworkTheme, isPlaying: Boolean, modifier: Modifier = Modifier, showOrbitalRing: Boolean = true) {
    if (!LocalArtworkWash.current) return
    val reduced = LocalReducedMotion.current; val audioEnergy = LocalAudioEnergy.current
    val accent = animateArtworkColor(theme.accent, "orbAccent"); val companion = animateArtworkColor(remember(theme) { ambientCompanionColor(theme) }, "orbComp")
    val starlight = remember(accent) { lerp(SitaraColors.Saffron, accent, 0.25f) }; val tr = if (isPlaying && !reduced) rememberInfiniteTransition(label = "orbital") else null
    val orbitDeg = tr?.animateFloat(0f, 360f, infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Restart), "orbitDeg"); val drift = tr?.meshPhase(18_000, "drift")
    Box(modifier.drawWithCache {
        val minD = size.minDimension; val maxD = size.maxDimension; val cx = size.width * 0.5f; val cy = size.height * 0.36f; val r1 = maxD * 0.56f; val r2 = maxD * 0.48f
        val bloom1 = Brush.radialGradient(listOf(accent.copy(0.46f), accent.copy(0.16f), Color.Transparent), Offset.Zero, r1); val bloom2 = Brush.radialGradient(listOf(companion.copy(0.40f), companion.copy(0.12f), Color.Transparent), Offset.Zero, r2)
        val orbitR = minD * 0.43f; val glowR = 24.dp.toPx(); val sr = 6.dp.toPx(); val si = sr * 0.24f
        val starPath = Path().apply { moveTo(0f, -sr); quadraticTo(si, -si, sr, 0f); quadraticTo(si, si, 0f, sr); quadraticTo(-si, si, -sr, 0f); quadraticTo(-si, -si, 0f, -sr); close() }
        val starGlow = Brush.radialGradient(listOf(starlight.copy(0.76f), starlight.copy(0.20f), Color.Transparent), Offset.Zero, glowR); val ringStroke = Stroke(0.9.dp.toPx()); val arcStroke = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round); val dx = size.width * 0.16f; val dy = size.height * 0.10f
        onDrawBehind {
            val deg = orbitDeg?.value ?: -42f; val ph = drift?.value ?: 0.65f; val pulse = if (isPlaying && !reduced) audioEnergy().coerceIn(0f, 1f) else 0f
            translate(cx - size.width * 0.12f + cos(ph) * dx, cy - size.height * 0.06f + sin(ph * 2f) * dy) { drawCircle(bloom1, r1 * (1f + pulse * 0.07f), Offset.Zero) }
            translate(cx + size.width * 0.16f - cos(ph) * dx, size.height * 0.64f + sin(ph) * dy) { drawCircle(bloom2, r2 * (1f + pulse * 0.05f), Offset.Zero) }
            if (showOrbitalRing) {
                translate(cx, cy) {
                    drawCircle(Color.White.copy(0.10f), minD * 0.33f, Offset.Zero, style = ringStroke); drawCircle(accent.copy(0.18f), minD * 0.53f, Offset.Zero, style = ringStroke)
                    drawArc(starlight.copy(0.40f), deg - 64f, 64f, false, Offset(-orbitR, -orbitR), Size(orbitR * 2f, orbitR * 2f), style = arcStroke)
                    val (sx, sy) = ambientOrbitPosition(deg, orbitR); translate(sx, sy) { drawCircle(starGlow, glowR * (1f + pulse * 0.20f), Offset.Zero); drawPath(starPath, Color.White.copy(0.80f)) }
                }
            }
        }
    })
}
internal fun ambientCompanionColor(theme: ArtworkTheme): Int = OklchPalette.toHsl(theme.accent).let { (h, s, _) -> if (s < 0.08f) 0xFFFF9F1C.toInt() else OklchPalette.fromHsl((h + 38f) % 360f, s.coerceIn(0.45f, 0.85f), 0.56f) }
internal fun ambientOrbitPosition(angleDeg: Float, radius: Float): Pair<Float, Float> = (angleDeg * (PI / 180.0).toFloat()).let { (cos(it) * radius) to (sin(it) * radius) }
fun Modifier.artworkChromaticGlow(color: Color, cornerRadius: Dp = SitaraRadius.Artwork, alpha: Float = 0.56f): Modifier = drawWithCache {
    val peak = alpha.coerceIn(0f, 1f); val baseCorner = cornerRadius.toPx(); val maxSpread = 32.dp.toPx(); var prevCum = 0f
    val rings = (11 downTo 0).map { i -> val t = peak * (1f - smootherStep(i / 12f)); val s = ((t - prevCum) / (1f - prevCum).coerceAtLeast(1e-4f)).coerceIn(0f, 1f); prevCum = t; val spread = maxSpread * ((i + 1) / 12f); Triple(color.copy(s), Offset(-spread, -spread * 0.56f + spread * 0.34f), Size(size.width + spread * 2f, size.height + spread * 1.66f) to CornerRadius(baseCorner + spread * 0.62f)) }
    onDrawBehind { if (peak > 0.001f && size.width >= 1f && size.height >= 1f) rings.forEach { (c, tl, sc) -> drawRoundRect(c, tl, sc.first, sc.second) } }
}

private val COVER_BUCKETS = intArrayOf(120, 240, 544, 1080); private val RESIZABLE_HOST = Regex("^https://[^/]+\\.(googleusercontent|ggpht)\\.com/"); private val VIDEO_THUMBNAIL = Regex("^https://i\\d*\\.ytimg\\.com/vi(_webp)?/")
fun coverUrlOf(artwork: Artwork): String? = artwork.imageUrl?.takeIf { it.isNotBlank() }
fun sizedCoverUrl(url: String, px: Int): String = if (!RESIZABLE_HOST.containsMatchIn(url)) url else { val s = if (px <= 0) 544 else COVER_BUCKETS.firstOrNull { it >= px } ?: COVER_BUCKETS.last(); url.replace(Regex("=w\\d+-h\\d+"), "=w$s-h$s").replace(Regex("=s\\d+(?=-|$)"), "=s$s") }
fun needsSquareCrop(url: String): Boolean = VIDEO_THUMBNAIL.containsMatchIn(url)
fun videoThumbnailSquare(width: Int, height: Int): IntRect = minOf(height, width * 9 / 16).coerceAtLeast(1).let { s -> IntRect((width - s) / 2, (height - s) / 2, (width - s) / 2 + s, (height - s) / 2 + s) }
fun sitaraImageLoader(context: Context): ImageLoader = ImageLoader.Builder(context).components { add(CoverMapper) }.build()
private val CoverMapper = Mapper<Artwork, String> { artwork, options -> coverUrlOf(artwork)?.let { sizedCoverUrl(it, maxOf(options.size.width.pxOrElse { 0 }, options.size.height.pxOrElse { 0 })) } }
private object VideoThumbnailCrop : Transformation() { override val cacheKey = "app.sitara.videoThumbnailSquare"; override suspend fun transform(input: Bitmap, size: CoilSize) = videoThumbnailSquare(input.width, input.height).let { Bitmap.createBitmap(input, it.left, it.top, it.width, it.height) } }
internal fun coverRequest(context: Context, artwork: Artwork, crossfade: Boolean): ImageRequest? = coverUrlOf(artwork)?.let { url -> ImageRequest.Builder(context).data(artwork).crossfade(crossfade).apply { if (needsSquareCrop(url)) transformations(VideoThumbnailCrop) }.build() }
class CoverLook(val colors: CoverColors, val thumbnail: ImageBitmap); class CoverArt(val bitmap: Bitmap, val colors: CoverColors)
internal fun coverColorsOf(bitmap: Bitmap): CoverColors {
    val grid = Bitmap.createScaledBitmap(bitmap, 8, 8, true); val brightest = IntArray(64).also { grid.getPixels(it, 0, 8, 0, 0, 8, 8) }.maxBy { ArtworkPalette.relativeLuminance(it) } or OPAQUE_MASK
    val p = Palette.from(bitmap).generate(); val dom = p.dominantSwatch ?: return CoverColors(listOf(brightest), brightest)
    return CoverColors(listOf(dom.rgb, (p.vibrantSwatch ?: p.darkVibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: dom).rgb), brightest)
}
internal fun paletteRequest(context: Context, artwork: Artwork): ImageRequest? = coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(128)?.allowHardware(false)?.build()
private val coverLooks = LruCache<Artwork, CoverLook>(32)
private suspend fun <T> decodeCover(context: Context, request: ImageRequest?, transform: (Bitmap) -> T): T? { val req = request ?: return null; val loader = SingletonImageLoader.get(context); val result = loader.execute(req) as? SuccessResult ?: return null; return withContext(loader.defaults.decoderCoroutineContext) { transform(result.image.toBitmap()) } }
private suspend fun loadCoverLook(context: Context, artwork: Artwork): CoverLook? = coverLooks[artwork] ?: decodeCover(context, paletteRequest(context, artwork)) { bmp -> CoverLook(coverColorsOf(bmp), Bitmap.createScaledBitmap(bmp, 12, 12, true).asImageBitmap()) }?.also { coverLooks.put(artwork, it) }
suspend fun loadCoverArt(context: Context, artwork: Artwork, px: Int): CoverArt? = decodeCover(context, coverRequest(context, artwork, crossfade = false)?.newBuilder()?.size(px)?.allowHardware(false)?.build()) { CoverArt(it, coverColorsOf(it)) }
@Composable fun rememberCoverLook(artwork: Artwork): CoverLook? = LocalContext.current.let { ctx -> produceState(coverLooks[artwork], artwork) { value = loadCoverLook(ctx, artwork) }.value }
@Composable fun rememberArtworkTheme(artwork: Artwork, dark: Boolean = true, look: CoverLook? = rememberCoverLook(artwork)): ArtworkTheme = remember(artwork, look, dark) { ArtworkPalette.coverTheme(artwork, look?.colors, dark) }
@Composable fun animateArtworkColor(argb: Int, label: String): Color = animateColorAsState(Color(argb), SitaraMotion.orReduced(LocalReducedMotion.current, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = label).value

@Composable fun ArtworkImage(artwork: Artwork, modifier: Modifier = Modifier, cornerRadius: Dp = 12.dp, square: Boolean = true) {
    val context = LocalContext.current; val reduced = LocalReducedMotion.current; val request = remember(artwork, reduced) { coverRequest(context, artwork, crossfade = !reduced) }
    Box((if (square) modifier.aspectRatio(1f) else modifier).clip(RoundedCornerShape(cornerRadius))) { GeneratedCover(artwork, Modifier.matchParentSize()); if (request != null) AsyncImage(request, contentDescription = null, modifier = Modifier.matchParentSize(), contentScale = ContentScale.Crop) }
}
@Composable private fun GeneratedCover(artwork: Artwork, modifier: Modifier) {
    val colors = remember(artwork) { artwork.colors.map(::Color).let { if (it.size == 1) it + it else it } }; val seed = remember(artwork) { abs(artwork.colors.fold(17) { acc, c -> acc * 31 + c }) }
    Canvas(modifier) {
        val w = size.width; val h = size.height; val d = size.minDimension; val stroke = d * 0.010f; val c = Offset(w * 0.5f, h * 0.5f); val r = d * 0.36f
        drawRect(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(w, h))); drawRect(Brush.radialGradient(listOf(Color.White.copy(0.24f), Color.Transparent), Offset(w * 0.22f, h * 0.20f), d * 0.85f))
        when (seed % 6) {
            0 -> { drawCircle(Color.White.copy(0.10f), r, c); drawCircle(Color.White.copy(0.24f), r, c, style = Stroke(stroke)); drawCircle(Color.White.copy(0.16f), r * 0.56f, c, style = Stroke(stroke)); drawCircle(Color.Black.copy(0.28f), r * 0.16f, c) }
            1 -> { drawArc(Color.White.copy(0.20f), (seed % 4) * 90f, 180f, true, Offset(c.x - r, c.y - r), Size(r * 2f, r * 2f)); drawLine(Color.White.copy(0.16f), Offset(w * 0.14f, h * 0.82f), Offset(w * 0.86f, h * 0.18f), stroke) }
            2 -> { val ins = d * 0.16f; drawRect(Color.White.copy(0.18f), Offset(ins, ins), Size(w - ins * 2f, h - ins * 2f), style = Stroke(stroke)); drawCircle(Color.White.copy(0.22f), d * 0.18f, c, style = Stroke(stroke * 1.4f)) }
            3 -> (1..4).forEach { i -> drawCircle(Color.White.copy(0.18f / i + 0.08f), d * 0.11f * i, Offset(w * 0.35f, h * 0.62f), style = Stroke(stroke)) }
            4 -> { drawRect(Color.White.copy(0.12f), Offset(w * 0.38f, h * 0.14f), Size(w * 0.24f, h * 0.72f)); drawCircle(Color.White.copy(0.28f), d * 0.12f, Offset(w * 0.5f, h * 0.34f)) }
            else -> for (k in 0..3) { val y = h * (0.30f + k * 0.14f); drawLine(Color.White.copy(0.22f - k * 0.04f), Offset(w * 0.12f, y), Offset(w * 0.88f, y - d * 0.10f), stroke * 1.6f, StrokeCap.Round) }
        }
        drawRect(Brush.verticalGradient(listOf(Color.White.copy(0.12f), Color.Transparent, Color.Black.copy(0.26f))))
    }
}
private fun smootherStepRadialBrush(color: Color, peakAlpha: Float, radius: Float): Brush = Brush.radialGradient(*Array(9) { idx -> (idx / 8f).let { t -> t to color.copy(peakAlpha.coerceIn(0f, 1f) * (1f - smootherStep(t))) } }, center = Offset.Zero, radius = radius.coerceAtLeast(1f))
private fun grainNoiseTile(): Bitmap { val size = 64; val px = IntArray(size * size); var state = 0x13572468; for (i in px.indices) { state = state * 1664525 + 1013904223; val v = (state ushr 24) and 0xFF; px[i] = OPAQUE_MASK or (v shl 16) or (v shl 8) or v }; return Bitmap.createBitmap(px, size, size, Bitmap.Config.ARGB_8888) }

val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }
val EmptyCollectionArtwork = Artwork(listOf(0xFF34303F.toInt(), 0xFF17151D.toInt()))
val Album.byline: String get() = listOfNotNull(artist, year?.toString()).joinToString(" · ")
val LocalCollectionPreview = staticCompositionLocalOf<(CollectionPreview) -> Unit> { {} }
fun Album.preview() = CollectionPreview(CollectionPreview.Kind.ALBUM, id, title, byline, artwork)
@Composable fun Playlist.preview() = CollectionPreview(CollectionPreview.Kind.PLAYLIST, id, title, curator.ifEmpty { stringResource(R.string.ds_playlist) }, artwork)
@Composable fun Artist.preview() = CollectionPreview(CollectionPreview.Kind.ARTIST, id, name, stringResource(R.string.ds_artist), artwork)
@Composable fun PlaylistSummary.preview() = CollectionPreview(CollectionPreview.Kind.OWN_PLAYLIST, id.toString(), name, stringResource(R.string.ds_your_playlist), covers.firstOrNull() ?: EmptyCollectionArtwork)
@Composable fun previewOnLongClick(preview: CollectionPreview): () -> Unit = LocalCollectionPreview.current.let { open -> { open(preview) } }

internal val LIQUID_GLASS_AGSL = """
uniform shader content; uniform float2 resolution, lightDir; uniform float cornerRadius, bezelWidth, refractionStrength, ior, aberration, specularIntensity, specularFalloff;
float sdRR(float2 p, float2 hs, float r) { float2 q = abs(p) - max(hs - float2(r), 0.0); return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r; }
float2 gradRR(float2 p, float2 hs, float r) { float2 q = abs(p) - max(hs - float2(r), 0.0), s = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0); return (q.x > 0.0 && q.y > 0.0) ? s * (q / max(length(q), 0.0001)) : (q.x > q.y ? float2(s.x, 0.0) : float2(0.0, s.y)); }
float4 samp(float2 pos) { return float4(content.eval(clamp(pos, float2(0.5), max(resolution - 0.5, 0.5)))); }
half4 main(float2 fc) {
    if (resolution.x < 2.0 || resolution.y < 2.0) return content.eval(fc);
    float2 hs = resolution * 0.5, p = fc - hs; float minH = min(hs.x, hs.y), sd = sdRR(p, hs, clamp(cornerRadius, 0.0, minH)), h = clamp(bezelWidth, 1.0, minH), d = -sd;
    if (sd > 0.0 || d >= h) return content.eval(fc);
    float t = clamp(1.0 - d / h, 0.0, 1.0); float2 n2 = gradRR(p, hs, clamp(cornerRadius, 0.0, minH));
    float3 rr = refract(float3(0.0, 0.0, -1.0), normalize(float3(n2 * t, sqrt(max(1.0 - t * t, 0.04)))), 1.0 / max(ior, 1.01));
    float2 off = (rr.xy / max(-rr.z, 0.25)) * h * refractionStrength; float disp = aberration * clamp(abs((p.x * p.y) / max(hs.x * hs.y, 1.0)), 0.0, 1.0);
    float4 ref = disp > 0.002 ? mix(samp(fc + off - off * (disp * 1.45)), samp(fc + off + off * (disp * 1.45)), 0.5) : samp(fc + off);
    float rd = dot(n2, lightDir), sa = clamp((abs(rd) > 0.0001 ? pow(abs(rd), specularFalloff) : 0.0) * (rd >= 0.0 ? 1.0 : 0.45) * (t * t * (0.28 + 0.72 * t) + smoothstep(-2.0, -0.25, sd) * 0.55) * specularIntensity, 0.0, 0.52);
    return half4(float3(sa) + ref.rgb * (1.0 - sa), sa + ref.a * (1.0 - sa));
}""".trimIndent()

@Composable fun rememberLiquidGlassRenderEffect(size: Size, cornerRadiusPx: Float, bezelWidthPx: Float = 24f, refractionStrength: Float = 0.36f, ior: Float = 1.48f, aberration: Float = 0.20f, specularIntensity: Float = 0.28f, specularFalloff: Float = 2.6f, lightDirX: Float = -0.62f, lightDirY: Float = -0.78f): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || size.width < 2f || size.height < 2f) return null
    val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() } ?: return null
    return remember(shader, size, cornerRadiusPx, bezelWidthPx, refractionStrength, ior, aberration, specularIntensity, specularFalloff, lightDirX, lightDirY) {
        runCatching {
            val len = hypot(lightDirX.toDouble(), lightDirY.toDouble()).toFloat().coerceAtLeast(1e-4f)
            shader.setFloatUniform("cornerRadius", cornerRadiusPx.coerceAtLeast(0f)); shader.setFloatUniform("bezelWidth", bezelWidthPx.coerceAtLeast(1f)); shader.setFloatUniform("refractionStrength", refractionStrength.coerceAtLeast(0f))
            shader.setFloatUniform("ior", ior.coerceAtLeast(1.01f)); shader.setFloatUniform("aberration", aberration.coerceAtLeast(0f)); shader.setFloatUniform("specularIntensity", specularIntensity.coerceIn(0f, 1f))
            shader.setFloatUniform("specularFalloff", specularFalloff.coerceAtLeast(0.5f)); shader.setFloatUniform("resolution", size.width, size.height); shader.setFloatUniform("lightDir", lightDirX / len, lightDirY / len)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull()
    }
}

private fun materialFill(m: SurfaceMaterial, light: Boolean): Color = when (m) {
    SurfaceMaterial.PURE_OLED -> if (light) Color.White else Color.Black; SurfaceMaterial.STUDIO_MINIMAL -> if (light) SitaraColors.AlabasterElevated else SitaraColors.ObsidianElevated
    SurfaceMaterial.LIQUID_GLASS -> if (light) Color(0xECFFFFFF) else Color(0xCC141418)
}
@Composable fun Modifier.glass(state: HazeState?, tint: Color, blurEnabled: Boolean = true): Modifier {
    val material = LocalSurfaceMaterial.current; val isLight = tint.luminance() > 0.5f; val base = materialFill(material, isLight)
    if (tint.alpha >= 0.95f) return background(tint.copy(alpha = 1f)); if (material != SurfaceMaterial.LIQUID_GLASS) return background(base)
    return if (state != null && blurEnabled && LocalArtworkWash.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val a = when { isLight -> 0.86f; tint.alpha < 0.99f -> tint.alpha.coerceIn(0.68f, 0.90f); else -> 0.78f }
        hazeEffect(state) { blurRadius = 26.dp; noiseFactor = 0f; tints = listOf(HazeTint(base.copy(a)), HazeTint(Color.White.copy(if (isLight) 0.14f else 0.025f))) }
    } else {
        background(base.copy(if (isLight) 0.94f else 0.88f))
    }
}
@Composable fun GlassSurface(modifier: Modifier = Modifier, haze: HazeState? = LocalGlassHaze.current, shape: Shape = RoundedCornerShape(SitaraRadius.Dock), tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh, elevated: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val material = LocalSurfaceMaterial.current; val isLight = tint.luminance() > 0.5f
    if (material != SurfaceMaterial.LIQUID_GLASS) {
        val rimColor = if (isLight) Color.Black.copy(0.08f) else SitaraColors.ObsidianHairline
        val rim = if (material == SurfaceMaterial.PURE_OLED || isLight) Modifier.border(0.5.dp, rimColor, shape) else Modifier
        val cast = if (isLight && elevated) Modifier.shadow(4.dp, shape, clip = false, ambientColor = Color.Black.copy(0.06f), spotColor = Color.Black.copy(0.06f)) else Modifier
        Box(modifier.then(cast).clip(shape).background(materialFill(material, isLight)).then(rim)) { content() }; return
    }
    val hairline = if (isLight) Color.Black.copy(0.08f) else Color.White.copy(if (elevated) 0.11f else 0.08f)
    val cast = if (isLight && elevated) Modifier.shadow(6.dp, shape, clip = false, ambientColor = Color.Black.copy(0.06f), spotColor = Color.Black.copy(0.08f)) else Modifier
    Box(modifier.then(cast).clip(shape).border(0.5.dp, hairline, shape)) { Box(Modifier.matchParentSize().glass(haze, tint)); content() }
}
@Composable fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Box(modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(1.06f).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassSurface(Modifier.size(38.dp), shape = CircleShape, tint = if (tint.luminance() < 0.35f) Color(0xF2FFFFFF) else Color(0xFF16161B), elevated = true) { Icon(icon, label, Modifier.size(19.dp).align(Alignment.Center), tint = tint) }
    }
}
@Composable fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, accent: Boolean = false) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f; val solid = accent || primary
    val bg = when { solid -> c.primary; dark -> Color.White.copy(0.08f); else -> Color.White }
    val hairline = when { solid -> Color.Transparent; dark -> Color.White.copy(0.12f); else -> Color.Black.copy(0.08f) }
    val cast = if (!solid && !dark) Modifier.shadow(2.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.05f), spotColor = Color.Black.copy(0.06f)) else Modifier
    Box(modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(1.03f).then(cast).clip(CircleShape).background(bg).then(if (hairline != Color.Transparent) Modifier.border(0.5.dp, hairline, CircleShape) else Modifier).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), Alignment.Center) {
        Text(label, color = if (solid) c.onPrimary else c.onSurface, style = MaterialTheme.typography.labelLarge)
    }
}
@Composable fun SitaraSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f; val reduced = LocalReducedMotion.current
    val thumbX by animateDpAsState(if (checked) 20.dp else 0.dp, SitaraMotion.orReduced(reduced, spring(0.78f, 460f)), label = "switchThumb")
    val track = animateColorAsState(when { checked -> c.primary; dark -> Color.White.copy(0.14f); else -> Color.Black.copy(0.12f) }, SitaraMotion.orReduced(reduced, SitaraMotion.fade(160)), label = "switchTrack").value
    val rim = when { checked -> c.primary; dark -> Color.White.copy(0.18f); else -> Color.Black.copy(0.10f) }
    Box(modifier.size(46.dp, 26.dp).clip(CircleShape).background(track).border(0.5.dp, rim, CircleShape).padding(3.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.offset(x = thumbX).size(20.dp).clip(CircleShape).background(if (checked) c.onPrimary else Color.White)) }
}
@Composable fun ScrollEdge(haze: HazeState, modifier: Modifier = Modifier, top: Boolean = true) = MaterialTheme.colorScheme.background.let { fill ->
    if (!top) {
        Box(modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.20f to fill.copy(0.28f), 0.56f to fill.copy(0.90f), 1f to fill)))
    } else {
        Box(modifier.glass(haze, fill).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache { val mask = Brush.verticalGradient(0f to Color.Black, 0.50f to Color.Black.copy(0.76f), 0.82f to Color.Black.copy(0.24f), 1f to Color.Transparent); onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) } })
    }
}
fun Modifier.horizontalFadeEdge(fadeLeft: Boolean, fadeRight: Boolean, edge: Dp = 20.dp): Modifier = if (!fadeLeft && !fadeRight) {
    this
} else {
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent(); val f = (edge.toPx().coerceAtMost(size.width * 0.22f) / size.width.coerceAtLeast(1f)).coerceIn(0.01f, 0.28f)
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(if (fadeLeft) 0.02f else 1f), f to Color.Black, 1f - f to Color.Black, 1f to Color.Black.copy(if (fadeRight) 0.02f else 1f)), blendMode = BlendMode.DstIn)
    }
}
fun Modifier.tactilePressScale(pressedScale: Float = 1.04f, enabled: Boolean = true): Modifier = composed {
    val reduced = LocalReducedMotion.current; val src = remember { MutableInteractionSource() }
    val scale = animateFloatAsState(if (enabled && src.collectIsPressedAsState().value && !reduced) pressedScale else 1f, spring(0.62f, Spring.StiffnessMediumLow), label = "pressScale")
    pointerInput(enabled, src) {
        if (!enabled) return@pointerInput
        awaitEachGesture { val p = PressInteraction.Press(awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position); src.tryEmit(p); var ok = false; while (true) { val e = awaitPointerEvent(PointerEventPass.Initial); if (e.changes.none { it.pressed }) { ok = e.changes.none { it.isConsumed }; break } }; src.tryEmit(if (ok) PressInteraction.Release(p) else PressInteraction.Cancel(p)) }
    }.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}
@Composable fun TravellingGlassPillRow(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, haze: HazeState? = LocalGlassHaze.current, tint: Color = Color(0xFF141418), activeTextColor: Color = Color.White, inactiveTextColor: Color = SitaraColors.StageSecondary) {
    if (labels.isEmpty()) return
    val reduced = LocalReducedMotion.current; val safe = selectedIndex.coerceIn(0, labels.lastIndex); val isLight = tint.luminance() > 0.5f; val lensPos = animateFloatAsState(safe.toFloat(), SitaraMotion.orReduced(reduced, spring(0.76f, 440f)), label = "lensPos")
    Box(modifier.clip(CircleShape).background(if (isLight) Color.Black.copy(0.05f) else Color.White.copy(0.07f))) {
        Box(Modifier.fillMaxWidth().padding(3.dp).drawWithCache {
            val count = labels.size.coerceAtLeast(1)
            onDrawBehind {
                val sw = size.width / count; val pos = lensPos.value.coerceIn(0f, (count - 1).toFloat())
                val st = if (reduced) 0f else (sin((pos - floor(pos)) * PI.toFloat()) * 0.10f + abs(safe - pos).coerceAtMost(1f) * 0.04f).coerceAtMost(0.14f)
                val lw = (sw * (1f + st)).coerceAtMost(size.width); val lh = (size.height * (1f - st * 0.10f)).coerceAtLeast(1f)
                val cx = ((pos + 0.5f) * sw).let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                val l = (cx - lw * 0.5f).coerceIn(0f, (size.width - lw).coerceAtLeast(0f)); val t = (size.height - lh) * 0.5f; val cr = CornerRadius(lh * 0.5f, lh * 0.5f)
                drawRoundRect(if (isLight) Color.White else Color.White.copy(0.15f), Offset(l, t), Size(lw, lh), cr)
                drawRoundRect(Color.White.copy(if (isLight) 0.5f else 0.10f), Offset(l, t), Size(lw, lh), cr, style = Stroke(0.5.dp.toPx()))
            }
        }) { Row(Modifier.fillMaxWidth()) { labels.forEachIndexed { i, label -> val sel = i == safe; val c = animateColorAsState(if (sel) activeTextColor else inactiveTextColor, SitaraMotion.orReduced(reduced, SitaraMotion.fade(180)), label = "pillText").value; Box(Modifier.weight(1f).heightIn(min = 34.dp).clip(CircleShape).tactilePressScale(1.03f).selectable(sel, role = Role.Tab) { onSelect(i) }.padding(horizontal = 6.dp, vertical = 6.dp), Alignment.Center) { Text(label, color = c, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) } } } }
    }
}

@Composable fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) = if (action == null) SectionTitle(title, subtitle, modifier.padding(horizontal = 20.dp, vertical = 8.dp)) else Row(modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { SectionTitle(title, subtitle, Modifier.weight(1f)); action() }
@Composable private fun SectionTitle(title: String, subtitle: String?, modifier: Modifier) = Column(modifier) { Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onBackground, style = SectionStyle); if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
@Composable fun HeaderAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null) = Text(label, modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { if (description != null) contentDescription = description }.padding(horizontal = 12.dp, vertical = 14.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
@Composable fun LargeTitle(title: String, modifier: Modifier = Modifier) = Text(title, modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp).semantics { heading() }, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displaySmall)
@Composable fun SelectionPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    val fill = when { selected -> c.primary; dark -> SitaraColors.ObsidianElevated; else -> Color.White }
    val hairline = when { selected -> Color.Transparent; dark -> Color.White.copy(0.10f); else -> Color.Black.copy(0.08f) }
    val cast = if (!selected && !dark) Modifier.shadow(2.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.05f), spotColor = Color.Black.copy(0.06f)) else Modifier
    Text(label, modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).then(cast).clip(CircleShape).background(fill).then(if (hairline != Color.Transparent) Modifier.border(0.5.dp, hairline, CircleShape) else Modifier).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), color = if (selected) c.onPrimary else c.onSurface, style = MaterialTheme.typography.labelLarge)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable fun TrackRow(track: Track, onClick: () -> Unit, modifier: Modifier = Modifier, contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 8.dp), onMore: (() -> Unit)? = null, moreButton: Boolean = true, trailing: (@Composable () -> Unit)? = null) {
    val more = stringResource(R.string.ds_more_options); val desc = stringResource(R.string.ds_track_by, track.title, track.artist)
    Row(modifier.combinedClickable(role = Role.Button, onClick = onClick, onLongClickLabel = onMore?.let { more }, onLongClick = onMore).semantics(mergeDescendants = true) { contentDescription = desc; if (onMore != null) customActions = listOf(CustomAccessibilityAction(more) { onMore(); true }) }.padding(contentPadding), horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically) {
        ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = 8.dp); Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) { Text(track.title, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        trailing?.invoke(); if (onMore != null && moreButton) IconButton(onClick = onMore) { Icon(SitaraIcons.More, stringResource(R.string.ds_more_options_for, track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
@Composable private fun CoverOrImage(artwork: Artwork, covers: List<Artwork>?, modifier: Modifier, radius: Dp) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f; val shape = RoundedCornerShape(radius)
    val frame = modifier.then(if (!dark) Modifier.shadow(4.dp, shape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.10f)) else Modifier).border(0.5.dp, if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.08f), shape)
    if (covers != null) PlaylistCover(covers, frame, radius) else ArtworkImage(artwork, frame, cornerRadius = radius)
}
@Composable private fun CollectionLabels(title: String, subtitle: String, modifier: Modifier = Modifier) = Column(modifier) { Text(title, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
@OptIn(ExperimentalFoundationApi::class)
@Composable fun ArtworkTile(title: String, subtitle: String, artwork: Artwork, onClick: () -> Unit, modifier: Modifier = Modifier, round: Boolean = false, enabled: Boolean = true, onLongClick: (() -> Unit)? = null, covers: List<Artwork>? = null) {
    val more = stringResource(R.string.ds_more_options)
    Column(modifier.clip(RoundedCornerShape(topStart = SitaraRadius.Tile, topEnd = SitaraRadius.Tile)).combinedClickable(enabled, onClick = onClick, role = Role.Button, onLongClickLabel = onLongClick?.let { more }, onLongClick = onLongClick).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        CoverOrImage(artwork, covers, Modifier.fillMaxWidth(), if (round) 500.dp else SitaraRadius.Tile); CollectionLabels(title, subtitle, Modifier.padding(top = 4.dp))
    }
}
@OptIn(ExperimentalFoundationApi::class)
@Composable fun CollectionRow(title: String, subtitle: String, artwork: Artwork, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, covers: List<Artwork>? = null, onLongClick: (() -> Unit)? = null) {
    val preview = stringResource(R.string.ds_preview)
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Cover)).combinedClickable(enabled, onClick = onClick, role = Role.Button, onLongClickLabel = onLongClick?.let { preview }, onLongClick = onLongClick).semantics(mergeDescendants = true) {}.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CoverOrImage(artwork, covers, Modifier.size(48.dp), SitaraRadius.Cover); CollectionLabels(title, subtitle, Modifier.weight(1f))
    }
}
@Composable fun PlaylistCover(covers: List<Artwork>, modifier: Modifier, cornerRadius: Dp) {
    if (covers.size < 4) { ArtworkImage(covers.firstOrNull() ?: EmptyCollectionArtwork, modifier, cornerRadius = cornerRadius); return }
    Column(modifier.aspectRatio(1f).clip(RoundedCornerShape(cornerRadius)).testTag("collage")) { covers.take(4).chunked(2).forEach { pair -> Row(Modifier.weight(1f)) { pair.forEach { ArtworkImage(it, Modifier.weight(1f), cornerRadius = 0.dp) } } } }
}
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun SitaraSheet(onDismiss: () -> Unit, content: @Composable (close: (action: () -> Unit) -> Unit) -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true); val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh, contentColor = MaterialTheme.colorScheme.onSurface) { content { action -> action(); scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } } }
}
@Composable fun rememberPlaceholderPulse(): State<Float> = if (LocalReducedMotion.current) remember { mutableFloatStateOf(1f) } else rememberInfiniteTransition(label = "placeholder").animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), "placeholderPulse")
@Composable fun PlaceholderBlock(pulse: State<Float>, modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) = Box(modifier.graphicsLayer { alpha = pulse.value }.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))

private val MODEL_LABELS: Map<Enum<*>, Int> = mapOf(
    SearchFilter.SONGS to R.string.ds_label_search_filter_songs, SearchFilter.ALBUMS to R.string.ds_label_search_filter_albums, SearchFilter.ARTISTS to R.string.ds_label_search_filter_artists, SearchFilter.PLAYLISTS to R.string.ds_label_search_filter_playlists,
    ScrobbleService.LISTENBRAINZ to R.string.ds_label_scrobble_listenbrainz, ScrobbleService.LASTFM to R.string.ds_label_scrobble_lastfm, StatsRange.WEEK to R.string.ds_label_stats_week, StatsRange.MONTH to R.string.ds_label_stats_month, StatsRange.YEAR to R.string.ds_label_stats_year, StatsRange.ALL_TIME to R.string.ds_label_stats_all_time,
    AccentColor.SAFFRON to R.string.ds_label_accent_saffron, AccentColor.ROSE to R.string.ds_label_accent_rose, AccentColor.VIOLET to R.string.ds_label_accent_violet, AccentColor.BLUE to R.string.ds_label_accent_blue, AccentColor.TEAL to R.string.ds_label_accent_teal, AccentColor.GREEN to R.string.ds_label_accent_green, AccentColor.ARTWORK to R.string.ds_label_accent_artwork,
    ModelPalette.SITARA to R.string.ds_label_palette_sitara, ModelPalette.SAFFRON_DUSK to R.string.ds_label_palette_saffron_dusk, ModelPalette.LOTUS to R.string.ds_label_palette_lotus, ModelPalette.INDIGO_INK to R.string.ds_label_palette_indigo_ink, ModelPalette.HARBOUR to R.string.ds_label_palette_harbour, ModelPalette.MONSOON to R.string.ds_label_palette_monsoon, ModelPalette.TEA_GARDEN to R.string.ds_label_palette_tea_garden,
    AudioQuality.AUTO to R.string.ds_label_quality_auto, AudioQuality.HIGH to R.string.ds_label_quality_high, AudioQuality.NORMAL to R.string.ds_label_quality_normal, AudioQuality.DATA_SAVER to R.string.ds_label_quality_data_saver,
    LibrarySort.RECENTLY_ADDED to R.string.ds_label_sort_recently_added, LibrarySort.RECENTLY_PLAYED to R.string.ds_label_sort_recently_played, LibrarySort.A_TO_Z to R.string.ds_label_sort_a_to_z, LibrarySort.MOST_PLAYED to R.string.ds_label_sort_most_played,
    EqualiserPreset.FLAT to R.string.ds_label_eq_flat, EqualiserPreset.BASS_BOOST to R.string.ds_label_eq_bass_boost, EqualiserPreset.TREBLE_BOOST to R.string.ds_label_eq_treble_boost, EqualiserPreset.VOCAL to R.string.ds_label_eq_vocal, EqualiserPreset.ROCK to R.string.ds_label_eq_rock, EqualiserPreset.POP to R.string.ds_label_eq_pop, EqualiserPreset.CLASSICAL to R.string.ds_label_eq_classical, EqualiserPreset.ELECTRONIC to R.string.ds_label_eq_electronic, EqualiserPreset.ACOUSTIC to R.string.ds_label_eq_acoustic, EqualiserPreset.LATE_NIGHT to R.string.ds_label_eq_late_night,
    SurfaceMaterial.LIQUID_GLASS to R.string.ds_label_material_liquid_glass, SurfaceMaterial.STUDIO_MINIMAL to R.string.ds_label_material_studio_minimal, SurfaceMaterial.PURE_OLED to R.string.ds_label_material_pure_oled,
    CrossfeedMode.OFF to R.string.ds_label_crossfeed_off, CrossfeedMode.NATURAL to R.string.ds_label_crossfeed_natural, CrossfeedMode.STUDIO to R.string.ds_label_crossfeed_studio, CrossfeedMode.OPEN_BACK to R.string.ds_label_crossfeed_open_back,
    PlayerArtStyle.FULL_BLEED to R.string.ds_label_art_style_full_bleed, PlayerArtStyle.FLOATING_SLEEVE to R.string.ds_label_art_style_floating_sleeve, PlayerArtStyle.VINYL to R.string.ds_label_art_style_vinyl,
)
@Composable fun <T : Enum<T>> T.displayName(): String = stringResource(MODEL_LABELS.getValue(this))
fun <T : Enum<T>> T.displayName(r: Resources): String = r.getString(MODEL_LABELS.getValue(this))

@Composable fun exportSummary(export: DownloadExport): String? = when (export) {
    DownloadExport.Idle -> null
    is DownloadExport.Working -> stringResource(when { export.total == 0 -> R.string.ds_export_getting_ready; export.done < export.total -> R.string.ds_export_progress; else -> R.string.ds_export_finishing }, export.done + 1, export.total)
    is DownloadExport.Done -> listOfNotNull(pluralStringResource(R.plurals.ds_export_exported, export.exported, export.exported), stringResource(R.string.ds_export_with_lyrics, export.withLyrics).takeIf { export.withLyrics > 0 }, stringResource(R.string.ds_export_without_tags, export.untagged).takeIf { export.untagged > 0 }, stringResource(R.string.ds_export_skipped, export.skipped).takeIf { export.skipped > 0 }).joinToString(" · ")
    is DownloadExport.Failed -> stringResource(if (export.problem == ExportProblem.NOTHING_DOWNLOADED) R.string.ds_export_nothing_downloaded else R.string.ds_export_folder_unwritable)
}
@Composable fun exportFailure(failure: ExportFailure): String = stringResource(when (failure.reason) { ExportSkipReason.INCOMPLETE -> R.string.ds_export_incomplete; ExportSkipReason.DAMAGED -> R.string.ds_export_damaged; ExportSkipReason.UNSUPPORTED -> R.string.ds_export_unsupported; ExportSkipReason.TOO_LARGE -> R.string.ds_export_too_large }, failure.title)

suspend fun shareImage(context: Context, image: Bitmap, fileName: String, title: String) {
    val file = File(context.cacheDir, "shared/$fileName"); withContext(Dispatchers.IO) { file.parentFile?.mkdirs(); file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(null, uri) }, title))
}
fun shareText(context: Context, text: String, title: String) = context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title))
suspend fun shareQrCard(context: Context, target: ShareTarget) = shareImage(context, qrCard(if (target.artist) target.copy(subtitle = context.getString(R.string.ds_artist)) else target), "sitara-qr.png", context.getString(R.string.ds_share_qr_code))

private inline fun forQrModules(text: String, sidePx: Float, crossinline draw: (Float, Float, Float) -> Unit) { val code = QrCode.encode(text); val cell = sidePx / (code.size + 8); for (y in 0 until code.size) for (x in 0 until code.size) if (code[x, y]) draw((x + 4) * cell, (y + 4) * cell, cell) }
private fun textPaint(c: Int, sz: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; textSize = sz; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; textAlign = Paint.Align.CENTER }
fun qrCard(target: ShareTarget, width: Int = 1080, height: Int = 1280): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
    val canvas = AndroidCanvas(bmp).apply { drawColor(AndroidColor.WHITE) }; val side = width * 0.8f; val left = (width - side) / 2; val top = width * 0.08f; val dark = Paint().apply { color = AndroidColor.BLACK }
    forQrModules(target.link, side) { x, y, c -> canvas.drawRect(left + x, top + y, left + x + c + 0.5f, top + y + c + 0.5f, dark) }
    val tp = textPaint(AndroidColor.BLACK, width * 0.05f, true); val sp = textPaint(AndroidColor.DKGRAY, width * 0.038f, false); val tw = width * 0.86f; val base = top + side + width * 0.08f
    canvas.drawText(TextUtils.ellipsize(target.title, TextPaint(tp), tw, TextUtils.TruncateAt.END).toString(), width / 2f, base, tp)
    if (target.subtitle.isNotBlank()) canvas.drawText(TextUtils.ellipsize(target.subtitle, TextPaint(sp), tw, TextUtils.TruncateAt.END).toString(), width / 2f, base + width * 0.06f, sp)
}
@Composable fun QrCodeImage(text: String, modifier: Modifier = Modifier) {
    val desc = stringResource(R.string.ds_qr_code_for, text)
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(SitaraRadius.Cover)).background(Color.White).testTag("qr-code").semantics { contentDescription = desc }) { forQrModules(text, size.minDimension) { x, y, c -> drawRect(Color.Black, Offset(x, y), Size(c + 0.5f, c + 0.5f)) } }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ShareSheetContent(target: ShareTarget, onSendLink: () -> Unit, onShareImage: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { ArtworkImage(target.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(14.dp)); CollectionLabels(target.title, if (target.artist) stringResource(R.string.ds_artist) else target.subtitle, Modifier.weight(1f).semantics { heading() }) }
        QrCodeImage(target.link, Modifier.padding(vertical = 16.dp).widthIn(max = 280.dp).fillMaxWidth())
        SelectionContainer { Text(target.link, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
        FlowRow(Modifier.padding(top = 16.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { PillButton(stringResource(R.string.ds_send_link), onSendLink); PillButton(stringResource(R.string.ds_share_qr_image), onShareImage, primary = false) }
    }
}

fun reorderTarget(from: Int, offset: Float, rowHeight: Float, count: Int): Int = if (rowHeight <= 0f || count <= 0) from else (from + (offset / rowHeight).roundToInt()).coerceIn(0, count - 1)
fun reorderShift(index: Int, from: Int, target: Int): Int = when { from < target && index in from + 1..target -> -1; target < from && index in target until from -> 1; else -> 0 }
@Stable class ReorderState(private val onStep: () -> Unit = {}, internal val moveUpLabel: String = "Move up", internal val moveDownLabel: String = "Move down") {
    var dragged by mutableIntStateOf(-1); private set; var offset by mutableFloatStateOf(0f); private set; internal var rowHeight = 0f; private var count = 0
    internal fun target(count: Int = this.count) = reorderTarget(dragged, offset, rowHeight, count); internal fun start(index: Int, count: Int) { dragged = index; offset = 0f; this.count = count }
    internal fun drag(by: Float) { val b = target(); offset += by; if (target() != b) onStep() }; internal fun finish(): Pair<Int, Int>? = (dragged to target()).takeIf { dragged >= 0 && it.first != it.second }.also { dragged = -1; offset = 0f }
}
@Composable fun rememberReorderState(): ReorderState = LocalHapticFeedback.current.let { h -> val up = stringResource(R.string.ds_move_up); val down = stringResource(R.string.ds_move_down); remember(h, up, down) { ReorderState({ h.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick) }, up, down) } }
fun Modifier.reorderableRow(state: ReorderState, index: Int, count: Int, onMove: (from: Int, to: Int) -> Unit, actions: List<CustomAccessibilityAction> = emptyList()): Modifier = onSizeChanged { state.rowHeight = it.height.toFloat() }.zIndex(if (state.dragged == index) 1f else 0f).graphicsLayer { translationY = when (state.dragged) { -1 -> 0f; index -> state.offset; else -> reorderShift(index, state.dragged, state.target(count)) * state.rowHeight } }.semantics { customActions = actions + listOfNotNull(CustomAccessibilityAction(state.moveUpLabel) { onMove(index, index - 1); true }.takeIf { index > 0 }, CustomAccessibilityAction(state.moveDownLabel) { onMove(index, index + 1); true }.takeIf { index < count - 1 }) }
fun Modifier.dragHandle(state: ReorderState, index: Int, count: Int, onMove: (from: Int, to: Int) -> Unit): Modifier = pointerInput(index, count) { detectDragGestures(onDragStart = { _: Offset -> state.start(index, count) }, onDragEnd = { state.finish()?.let { (from, to) -> onMove(from, to) } }, onDragCancel = { state.finish() }, onDrag = { change, amount -> change.consume(); state.drag(amount.y) }) }
