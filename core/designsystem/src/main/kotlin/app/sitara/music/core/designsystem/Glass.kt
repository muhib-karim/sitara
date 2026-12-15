package app.sitara.music.core.designsystem

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }

@Composable
fun Modifier.glass(state: HazeState?, tint: Color, blurEnabled: Boolean = true): Modifier {
    val isLight = tint.luminance() > 0.5f
    return if (state != null && blurEnabled && LocalArtworkWash.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val alpha = when {
            isLight && tint.alpha < 0.99f -> tint.alpha.coerceIn(0.56f, 0.84f)
            isLight -> 0.78f
            tint.alpha < 0.99f -> tint.alpha.coerceIn(0.20f, 0.58f)
            else -> 0.36f
        }
        hazeEffect(state) {
            blurRadius = 30.dp; noiseFactor = 0f
            tints = listOf(HazeTint(tint.copy(alpha = alpha)), HazeTint(Color.White.copy(alpha = if (isLight) 0.14f else 0.06f)))
        }
    } else {
        val alpha = when {
            isLight && tint.alpha < 0.99f -> tint.alpha.coerceIn(0.76f, 0.92f)
            isLight -> 0.88f
            tint.alpha < 0.99f -> tint.alpha.coerceIn(0.52f, 0.74f)
            else -> 0.72f
        }
        background(tint.copy(alpha = alpha))
    }
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier, haze: HazeState? = LocalGlassHaze.current,
    shape: Shape = RoundedCornerShape(SitaraRadius.Dock), tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    elevated: Boolean = false, content: @Composable BoxScope.() -> Unit,
) {
    val wash = LocalArtworkWash.current; val density = LocalDensity.current; val isLight = tint.luminance() > 0.5f
    var surfaceSize by remember { mutableStateOf(Size.Zero) }
    val cornerPx = remember(shape, surfaceSize, density) {
        when {
            surfaceSize.width < 2f || surfaceSize.height < 2f -> 0f
            shape is CornerBasedShape -> shape.topStart.toPx(surfaceSize, density)
            else -> minOf(surfaceSize.width, surfaceSize.height) * 0.25f
        }
    }
    val optical = if (wash) {
        rememberLiquidGlassRenderEffect(
            surfaceSize, cornerPx, with(density) { (if (elevated) 14.dp else 11.dp).toPx() },
            refractionStrength = if (elevated) 0.46f else 0.34f, aberration = if (elevated) 0.26f else 0.18f, specularIntensity = if (elevated) 0.40f else 0.30f,
        )
    } else {
        null
    }
    val rim = if (isLight) {
        Brush.linearGradient(0f to Color.White.copy(alpha = if (elevated) 0.82f else 0.72f), 0.34f to Color.White.copy(alpha = 0.28f), 0.72f to Color.Black.copy(alpha = 0.08f), 1f to Color.White.copy(alpha = 0.42f), start = Offset.Zero, end = Offset.Infinite)
    } else {
        Brush.linearGradient(0f to Color.White.copy(alpha = if (elevated) 0.44f else 0.34f), 0.28f to Color.White.copy(alpha = 0.14f), 0.68f to Color.White.copy(alpha = 0.04f), 1f to Color.White.copy(alpha = if (elevated) 0.24f else 0.18f), start = Offset.Zero, end = Offset.Infinite)
    }
    Box(
        modifier.onSizeChanged { val n = Size(it.width.toFloat(), it.height.toFloat()); if (n != surfaceSize) surfaceSize = n }
            .clip(shape).border(if (elevated) 1.dp else 0.85.dp, rim, shape),
    ) {
        Box(Modifier.matchParentSize().then(if (optical != null) Modifier.graphicsLayer { renderEffect = optical } else Modifier).glass(haze, tint))
        Box(
            Modifier.matchParentSize().drawWithCache {
                val sheenA = when { isLight -> 0.24f; elevated -> 0.15f; else -> 0.11f }
                val rimA = when { isLight -> 0.34f; elevated -> 0.22f; else -> 0.16f }
                val topSheen = Brush.verticalGradient(0f to Color.White.copy(alpha = sheenA), 0.38f to Color.White.copy(alpha = if (isLight) 0.06f else 0.03f), 0.72f to Color.Transparent, 1f to Color.White.copy(alpha = if (isLight) 0.08f else 0.05f))
                val gloss = Brush.linearGradient(0f to Color.White.copy(alpha = if (isLight) 0.14f else 0.08f), 0.44f to Color.Transparent, 1f to Color.Black.copy(alpha = if (isLight) 0.04f else 0.10f), start = Offset.Zero, end = Offset(size.width, size.height))
                val innerRim = Brush.linearGradient(0f to Color.White.copy(alpha = rimA), 0.46f to Color.Transparent, 1f to Color.White.copy(alpha = if (isLight) 0.18f else 0.10f), start = Offset.Zero, end = Offset(size.width, size.height))
                val inset = 1.15.dp.toPx(); val stroke = 0.65.dp.toPx(); val r = (cornerPx - inset).coerceAtLeast(0f)
                onDrawBehind {
                    drawRect(topSheen); drawRect(gloss)
                    if (size.width > inset * 4f && size.height > inset * 4f) {
                        drawRoundRect(innerRim, Offset(inset, inset), Size(size.width - inset * 2f, size.height - inset * 2f), CornerRadius(r, r), style = Stroke(stroke))
                    }
                }
            },
        )
        content()
    }
}

@Composable
fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    val glassTint = if (tint.luminance() < 0.35f) Color.White.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.24f)
    Box(modifier.size(SitaraSpacing.TouchTarget).tactilePressScale(1.06f).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassSurface(Modifier.size(38.dp), shape = CircleShape, tint = glassTint, elevated = true) {
            Icon(icon, label, Modifier.size(19.dp).align(Alignment.Center), tint = tint)
        }
    }
}

@Composable
fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) {
    val fill = if (primary) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (primary) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Box(
        modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).tactilePressScale(1.03f).clip(CircleShape)
            .background(fill).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun ScrollEdge(haze: HazeState, modifier: Modifier = Modifier, top: Boolean = true) {
    val fill = MaterialTheme.colorScheme.background
    if (!top) {
        Box(modifier.background(Brush.verticalGradient(0f to Color.Transparent, 0.18f to fill.copy(alpha = 0.08f), 0.42f to fill.copy(alpha = 0.36f), 0.68f to fill.copy(alpha = 0.72f), 0.88f to fill.copy(alpha = 0.92f), 1f to fill.copy(alpha = 0.97f))))
        return
    }
    Box(
        modifier.glass(haze, fill).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
            val mask = Brush.verticalGradient(0f to Color.Black, 0.50f to Color.Black.copy(alpha = 0.76f), 0.82f to Color.Black.copy(alpha = 0.24f), 1f to Color.Transparent)
            onDrawWithContent { drawContent(); drawRect(mask, blendMode = BlendMode.DstIn) }
        },
    )
}
