package app.sitara.music.core.designsystem

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.foundation.shape.CornerBasedShape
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
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import app.sitara.music.core.common.QrCode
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
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.PlayerArtStyle
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.Track
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

@Composable
fun rememberLiquidGlassRenderEffect(size: Size, cornerRadiusPx: Float, bezelWidthPx: Float = 24f, refractionStrength: Float = 0.36f, ior: Float = 1.48f, aberration: Float = 0.20f, specularIntensity: Float = 0.28f, specularFalloff: Float = 2.6f, lightDirX: Float = -0.62f, lightDirY: Float = -0.78f): RenderEffect? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || size.width < 2f || size.height < 2f) return null
    val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_AGSL) }.getOrNull() } ?: return null
    return remember(shader, size, cornerRadiusPx, bezelWidthPx, refractionStrength, ior, aberration, specularIntensity, specularFalloff, lightDirX, lightDirY) {
        runCatching {
            val len = hypot(lightDirX.toDouble(), lightDirY.toDouble()).toFloat().coerceAtLeast(1e-4f)
            mapOf("cornerRadius" to cornerRadiusPx.coerceAtLeast(0f), "bezelWidth" to bezelWidthPx.coerceAtLeast(1f), "refractionStrength" to refractionStrength.coerceAtLeast(0f), "ior" to ior.coerceAtLeast(1.01f), "aberration" to aberration.coerceAtLeast(0f), "specularIntensity" to specularIntensity.coerceIn(0f, 1f), "specularFalloff" to specularFalloff.coerceAtLeast(0.5f)).forEach { (k, v) -> shader.setFloatUniform(k, v) }
            shader.setFloatUniform("resolution", size.width, size.height); shader.setFloatUniform("lightDir", lightDirX / len, lightDirY / len)
            AndroidRenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect()
        }.getOrNull()
    }
}

private fun materialFill(material: SurfaceMaterial, isLight: Boolean): Color = when (material) {
    SurfaceMaterial.PURE_OLED -> if (isLight) Color.White else Color.Black
    SurfaceMaterial.STUDIO_MINIMAL -> if (isLight) SitaraColors.AlabasterElevated else SitaraColors.ObsidianElevated
    SurfaceMaterial.LIQUID_GLASS -> if (isLight) Color(0xF2FFFFFF) else Color(0xFF101219)
}

@Composable
fun Modifier.glass(state: HazeState?, tint: Color, blurEnabled: Boolean = true): Modifier {
    val material = LocalSurfaceMaterial.current; val isLight = tint.luminance() > 0.5f; val base = materialFill(material, isLight)
    if (material != SurfaceMaterial.LIQUID_GLASS) return background(base)
    return if (state != null && blurEnabled && LocalArtworkWash.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val a = if (isLight) {
            0.88f
        } else if (tint.alpha < 0.99f) {
            tint.alpha.coerceIn(0.42f, 0.92f)
        } else {
            0.56f
        }
        hazeEffect(state) { blurRadius = 28.dp; noiseFactor = 0f; tints = listOf(HazeTint(base.copy(a)), HazeTint(Color.White.copy(if (isLight) 0.16f else 0.04f))) }
    } else {
        background(base.copy(if (isLight) 0.94f else 0.86f))
    }
}

@Composable
fun GlassSurface(modifier: Modifier = Modifier, haze: HazeState? = LocalGlassHaze.current, shape: Shape = RoundedCornerShape(SitaraRadius.Dock), tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh, elevated: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val material = LocalSurfaceMaterial.current; val wash = LocalArtworkWash.current; val density = LocalDensity.current; val isLight = tint.luminance() > 0.5f
    if (material != SurfaceMaterial.LIQUID_GLASS) {
        val rimColor = if (isLight) Color.Black.copy(0.08f) else SitaraColors.ObsidianHairline
        val rim = if (material == SurfaceMaterial.PURE_OLED || isLight) Modifier.border(0.5.dp, rimColor, shape) else Modifier
        val cast = if (isLight && elevated) Modifier.shadow(4.dp, shape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.08f)) else Modifier
        Box(modifier.then(cast).clip(shape).background(materialFill(material, isLight)).then(rim)) { content() }; return
    }
    var sz by remember { mutableStateOf(Size.Zero) }
    val cornerPx = remember(shape, sz, density) { if (sz.width < 2f || sz.height < 2f) {
        0f
    } else if (shape is CornerBasedShape) {
        shape.topStart.toPx(sz, density)
    } else {
        minOf(sz.width, sz.height) * 0.25f
    } }
    val optical = if (wash) rememberLiquidGlassRenderEffect(sz, cornerPx, with(density) { (if (elevated) 10.dp else 8.dp).toPx() }, if (elevated) 0.34f else 0.26f, aberration = 0.16f, specularIntensity = if (elevated) 0.28f else 0.22f) else null
    val bounce = if (isLight) Color.Black.copy(0.10f) else lerp(Color.White, SitaraColors.Saffron, 0.35f).copy(0.14f)
    val hairline = Brush.linearGradient(0f to Color.White.copy(if (isLight) 0.96f else 0.34f), 0.38f to Color.White.copy(if (isLight) 0.42f else 0.06f), 0.78f to Color.White.copy(if (isLight) 0.14f else 0.04f), 1f to bounce)
    val cast = if (isLight && elevated) Modifier.shadow(8.dp, shape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.10f)) else Modifier
    Box(modifier.then(cast).onSizeChanged { Size(it.width.toFloat(), it.height.toFloat()).let { n -> if (n != sz) sz = n } }.clip(shape).border(0.6.dp, hairline, shape)) {
        Box(Modifier.matchParentSize().then(if (optical != null) Modifier.graphicsLayer { renderEffect = optical } else Modifier).glass(haze, tint))
        Box(Modifier.matchParentSize().drawWithCache { val sheen = Brush.linearGradient(0f to Color.White.copy(if (isLight) {
            0.40f
        } else if (elevated) {
            0.12f
        } else {
            0.08f
        }), 0.48f to Color.Transparent); onDrawBehind { drawRect(sheen) } })
        content()
    }
}

@Composable
fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Box(modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(1.06f).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassSurface(Modifier.size(38.dp), shape = CircleShape, tint = if (tint.luminance() < 0.35f) Color(0xF2FFFFFF) else Color(0xFF101219), elevated = true) { Icon(icon, label, Modifier.size(19.dp).align(Alignment.Center), tint = tint) }
    }
}

@Composable
fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true, accent: Boolean = false) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    val bg = when {
        accent -> c.primary
        primary -> c.onSurface
        dark -> Color(0xD8141720)
        else -> Color(0xF2FFFFFF)
    }
    val rim = when {
        accent || primary -> Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
        dark -> Brush.linearGradient(0f to Color.White.copy(0.30f), 0.45f to Color.White.copy(0.06f), 1f to Color.White.copy(0.14f))
        else -> Brush.linearGradient(0f to Color.White.copy(0.96f), 0.5f to Color.Black.copy(0.06f), 1f to Color.Black.copy(0.11f))
    }
    val cast = if (!primary && !accent && !dark) Modifier.shadow(3.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.06f), spotColor = Color.Black.copy(0.08f)) else Modifier
    val fg = when {
        accent -> c.onPrimary
        primary -> c.surface
        else -> c.onSurface
    }
    Box(modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(1.03f).then(cast).clip(CircleShape).background(bg).border(0.6.dp, rim, CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
        Text(label, color = fg, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun SitaraSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f; val reduced = LocalReducedMotion.current
    val thumbX by animateDpAsState(if (checked) 20.dp else 0.dp, SitaraMotion.orReduced(reduced, spring(0.78f, 460f)), label = "switchThumb")
    val track = animateColorAsState(if (checked) {
        c.primary
    } else if (dark) {
        Color.White.copy(0.14f)
    } else {
        Color.Black.copy(0.12f)
    }, SitaraMotion.orReduced(reduced, SitaraMotion.fade(160)), label = "switchTrack").value
    Box(modifier.size(46.dp, 26.dp).clip(CircleShape).background(track).border(0.5.dp, if (checked) {
        c.primary
    } else if (dark) {
        Color.White.copy(0.18f)
    } else {
        Color.Black.copy(0.10f)
    }, CircleShape).padding(3.dp), contentAlignment = Alignment.CenterStart) { Box(Modifier.offset(x = thumbX).size(20.dp).clip(CircleShape).background(if (checked) c.onPrimary else Color.White)) }
}

@Composable fun ScrollEdge(haze: HazeState, modifier: Modifier = Modifier, top: Boolean = true) {
    val fill = MaterialTheme.colorScheme.background
    if (!top) { Box(modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.25f to fill.copy(0.12f), 0.65f to fill.copy(0.72f), 1f to fill.copy(0.96f)))); return }
    Box(modifier.glass(haze, fill).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache { val mask = Brush.verticalGradient(0f to Color.Black, 0.50f to Color.Black.copy(0.76f), 0.82f to Color.Black.copy(0.24f), 1f to Color.Transparent); onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) } })
}

fun Modifier.horizontalFadeEdge(fadeLeft: Boolean, fadeRight: Boolean, edge: Dp = 20.dp): Modifier = if (!fadeLeft && !fadeRight) {
    this
} else {
    graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen).drawWithContent {
        drawContent(); val f = (edge.toPx().coerceAtMost(size.width * 0.14f) / size.width.coerceAtLeast(1f)).coerceIn(0.01f, 0.25f)
        drawRect(Brush.horizontalGradient(0f to Color.Black.copy(if (fadeLeft) 0.08f else 1f), f to Color.Black, 1f - f to Color.Black, 1f to Color.Black.copy(if (fadeRight) 0.08f else 1f)), blendMode = BlendMode.DstIn)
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

@Composable
fun TravellingGlassPillRow(labels: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier, haze: HazeState? = LocalGlassHaze.current, tint: Color = Color(0xFF101219), activeTextColor: Color = Color.White, inactiveTextColor: Color = SitaraColors.StageSecondary) {
    if (labels.isEmpty()) return
    val reduced = LocalReducedMotion.current; val safe = selectedIndex.coerceIn(0, labels.lastIndex)
    val lensPos = animateFloatAsState(safe.toFloat(), SitaraMotion.orReduced(reduced, spring(0.72f, 420f)), label = "lensPos")
    GlassSurface(modifier, haze, CircleShape, tint) {
        Box(Modifier.fillMaxWidth().padding(3.dp).drawWithCache {
            val s = 0.65.dp.toPx(); val count = labels.size.coerceAtLeast(1)
            onDrawBehind {
                val sw = size.width / count; val pos = lensPos.value.coerceIn(0f, (count - 1).toFloat())
                val st = if (reduced) 0f else (sin((pos - floor(pos)) * PI.toFloat()) * 0.14f + abs(safe - pos).coerceAtMost(1f) * 0.06f).coerceAtMost(0.18f)
                val lw = (sw * (1f + st)).coerceAtMost(size.width); val lh = (size.height * (1f - st * 0.14f)).coerceAtLeast(1f)
                val cx = ((pos + 0.5f) * sw).let { if (layoutDirection == LayoutDirection.Rtl) size.width - it else it }
                val l = (cx - lw * 0.5f).coerceIn(0f, (size.width - lw).coerceAtLeast(0f)); val t = (size.height - lh) * 0.5f; val cr = CornerRadius(lh * 0.5f, lh * 0.5f)
                drawRoundRect(Brush.linearGradient(0f to Color.White.copy(0.32f), 0.5f to lerp(Color.White, SitaraColors.Saffron, 0.16f).copy(0.14f), 1f to Color.White.copy(0.20f), start = Offset(l, t), end = Offset(l + lw, t + lh)), Offset(l, t), Size(lw, lh), cr)
                drawRoundRect(Brush.linearGradient(0f to Color.White.copy(0.52f), 0.42f to Color.White.copy(0.10f), 1f to lerp(Color.White, SitaraColors.Saffron, 0.30f).copy(0.26f), start = Offset(l, t), end = Offset(l + lw, t + lh)), Offset(l + s * 0.5f, t + s * 0.5f), Size((lw - s).coerceAtLeast(1f), (lh - s).coerceAtLeast(1f)), cr, style = Stroke(s))
            }
        }) { Row(Modifier.fillMaxWidth()) { labels.forEachIndexed { i, label -> val sel = i == safe; val c = animateColorAsState(if (sel) activeTextColor else inactiveTextColor, SitaraMotion.orReduced(reduced, SitaraMotion.fade(180)), label = "pillText").value; Box(Modifier.weight(1f).heightIn(min = 34.dp).clip(CircleShape).tactilePressScale(1.03f).selectable(sel, role = Role.Tab) { onSelect(i) }.padding(horizontal = 6.dp, vertical = 6.dp), Alignment.Center) { Text(label, color = c, style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis) } } } }
    }
}

@Composable fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) =
    if (action == null) SectionTitle(title, subtitle, modifier.padding(horizontal = 20.dp, vertical = 8.dp)) else Row(modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) { SectionTitle(title, subtitle, Modifier.weight(1f)); action() }
@Composable private fun SectionTitle(title: String, subtitle: String?, modifier: Modifier) = Column(modifier) { Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onBackground, style = SectionStyle); if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
@Composable fun HeaderAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null) = Text(label, modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick).semantics { if (description != null) contentDescription = description }.padding(horizontal = 12.dp, vertical = 14.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
@Composable fun LargeTitle(title: String, modifier: Modifier = Modifier) = Text(title, modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp).semantics { heading() }, color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displaySmall)
@Composable fun SelectionPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme; val dark = c.background.luminance() < 0.5f
    val fill = when {
        selected -> c.primary
        dark -> Color(0xCC161922)
        else -> Color(0xF2FFFFFF)
    }
    val rim = when {
        selected -> Brush.linearGradient(0f to Color.White.copy(if (dark) 0.28f else 0.40f), 1f to Color.Transparent)
        dark -> Brush.linearGradient(0f to Color.White.copy(0.28f), 0.48f to Color.White.copy(0.06f), 1f to Color.White.copy(0.12f))
        else -> Brush.linearGradient(0f to Color.White, 0.55f to Color.Black.copy(0.07f), 1f to Color.Black.copy(0.10f))
    }
    val cast = if (!selected && !dark) Modifier.shadow(2.dp, CircleShape, clip = false, ambientColor = Color.Black.copy(0.06f), spotColor = Color.Black.copy(0.08f)) else Modifier
    Text(label, modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).then(cast).clip(CircleShape).background(fill).border(0.6.dp, rim, CircleShape).selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp), color = if (selected) c.onPrimary else c.onSurface, style = MaterialTheme.typography.labelLarge)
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
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val shape = RoundedCornerShape(radius)
    val frame = modifier
        .then(if (!dark) Modifier.shadow(4.dp, shape, clip = false, ambientColor = Color.Black.copy(0.08f), spotColor = Color.Black.copy(0.10f)) else Modifier)
        .border(0.5.dp, if (dark) Color.White.copy(0.10f) else Color.Black.copy(0.08f), shape)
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
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) { content { action -> action(); scope.launch { state.hide() }.invokeOnCompletion { onDismiss() } } }
}
@Composable fun rememberPlaceholderPulse(): State<Float> = if (LocalReducedMotion.current) remember { mutableFloatStateOf(1f) } else rememberInfiniteTransition(label = "placeholder").animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), "placeholderPulse")
@Composable fun PlaceholderBlock(pulse: State<Float>, modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) = Box(modifier.graphicsLayer { alpha = pulse.value }.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))

private val MODEL_LABELS: Map<Enum<*>, Int> = mapOf(
    SearchFilter.SONGS to R.string.ds_label_search_filter_songs, SearchFilter.ALBUMS to R.string.ds_label_search_filter_albums, SearchFilter.ARTISTS to R.string.ds_label_search_filter_artists, SearchFilter.PLAYLISTS to R.string.ds_label_search_filter_playlists,
    ScrobbleService.LISTENBRAINZ to R.string.ds_label_scrobble_listenbrainz, ScrobbleService.LASTFM to R.string.ds_label_scrobble_lastfm, StatsRange.WEEK to R.string.ds_label_stats_week, StatsRange.MONTH to R.string.ds_label_stats_month, StatsRange.YEAR to R.string.ds_label_stats_year, StatsRange.ALL_TIME to R.string.ds_label_stats_all_time,
    AccentColor.SAFFRON to R.string.ds_label_accent_saffron, AccentColor.ROSE to R.string.ds_label_accent_rose, AccentColor.VIOLET to R.string.ds_label_accent_violet, AccentColor.BLUE to R.string.ds_label_accent_blue, AccentColor.TEAL to R.string.ds_label_accent_teal, AccentColor.GREEN to R.string.ds_label_accent_green, AccentColor.ARTWORK to R.string.ds_label_accent_artwork,
    Palette.SITARA to R.string.ds_label_palette_sitara, Palette.SAFFRON_DUSK to R.string.ds_label_palette_saffron_dusk, Palette.LOTUS to R.string.ds_label_palette_lotus, Palette.INDIGO_INK to R.string.ds_label_palette_indigo_ink, Palette.HARBOUR to R.string.ds_label_palette_harbour, Palette.MONSOON to R.string.ds_label_palette_monsoon, Palette.TEA_GARDEN to R.string.ds_label_palette_tea_garden,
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

private inline fun forQrModules(text: String, sidePx: Float, crossinline draw: (Float, Float, Float) -> Unit) {
    val code = QrCode.encode(text); val cell = sidePx / (code.size + 8)
    for (y in 0 until code.size) for (x in 0 until code.size) if (code[x, y]) draw((x + 4) * cell, (y + 4) * cell, cell)
}
private fun textPaint(c: Int, sz: Float, bold: Boolean) = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c; textSize = sz; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT; textAlign = Paint.Align.CENTER }
fun qrCard(target: ShareTarget, width: Int = 1080, height: Int = 1280): Bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bmp ->
    val canvas = Canvas(bmp).apply { drawColor(AndroidColor.WHITE) }; val side = width * 0.8f; val left = (width - side) / 2; val top = width * 0.08f; val dark = Paint().apply { color = AndroidColor.BLACK }
    forQrModules(target.link, side) { x, y, c -> canvas.drawRect(left + x, top + y, left + x + c + 0.5f, top + y + c + 0.5f, dark) }
    val tp = textPaint(AndroidColor.BLACK, width * 0.05f, true); val sp = textPaint(AndroidColor.DKGRAY, width * 0.038f, false); val tw = width * 0.86f; val base = top + side + width * 0.08f
    canvas.drawText(TextUtils.ellipsize(target.title, TextPaint(tp), tw, TextUtils.TruncateAt.END).toString(), width / 2f, base, tp)
    if (target.subtitle.isNotBlank()) canvas.drawText(TextUtils.ellipsize(target.subtitle, TextPaint(sp), tw, TextUtils.TruncateAt.END).toString(), width / 2f, base + width * 0.06f, sp)
}
@Composable fun QrCodeImage(text: String, modifier: Modifier = Modifier) {
    val desc = stringResource(R.string.ds_qr_code_for, text)
    Canvas(modifier.aspectRatio(1f).clip(RoundedCornerShape(SitaraRadius.Cover)).background(Color.White).testTag("qr-code").semantics { contentDescription = desc }) {
        forQrModules(text, size.minDimension) { x, y, c -> drawRect(Color.Black, Offset(x, y), Size(c + 0.5f, c + 0.5f)) }
    }
}
@OptIn(ExperimentalLayoutApi::class)
@Composable fun ShareSheetContent(target: ShareTarget, onSendLink: () -> Unit, onShareImage: () -> Unit) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(target.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(14.dp))
            CollectionLabels(target.title, if (target.artist) stringResource(R.string.ds_artist) else target.subtitle, Modifier.weight(1f).semantics { heading() })
        }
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
