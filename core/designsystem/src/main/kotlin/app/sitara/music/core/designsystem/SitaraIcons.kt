package app.sitara.music.core.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

object SitaraIcons {
    private fun icon(name: String, filled: Boolean = true, mirror: Boolean = false, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f, autoMirror = mirror).apply {
            if (filled) path(fill = SolidColor(Color.Black), pathBuilder = block) else path(stroke = SolidColor(Color.Black), strokeLineWidth = 1.75f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round, pathBuilder = block)
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) { moveTo(cx + r, cy); arcTo(r, r, 0f, true, true, cx - r, cy); arcTo(r, r, 0f, true, true, cx + r, cy) }
    private fun PathBuilder.cogPt(r: Float, deg: Float, start: Boolean = false) {
        val rad = deg * PI / 180.0
        val x = 12f + r * cos(rad).toFloat()
        val y = 12f + r * sin(rad).toFloat()
        if (start) moveTo(x, y) else lineTo(x, y)
    }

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
    val Heart = icon("heart", false, block = heart)
    val HeartFilled = icon("heart_filled", block = heart)
    val More = icon("more") { for (x in listOf(5.5f, 12f, 18.5f)) { moveTo(x - 1.65f, 12f); arcTo(1.65f, 1.65f, 0f, true, true, x + 1.65f, 12f); arcTo(1.65f, 1.65f, 0f, true, true, x - 1.65f, 12f); close() } }
    val DragHandle = icon("drag_handle", false) { for (y in listOf(9f, 15f)) { moveTo(5f, y); lineTo(19f, y) } }
    val Add = icon("add", false) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    val Minus = icon("minus", false) { moveTo(5f, 12f); lineTo(19f, 12f) }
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
