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

/**
 * Liquid Glass backdrop where hardware blur is available (Android 12+, not pure-black AMOLED):
 * deeper optical translucency with a dual tint veil (never muddy opaque grey).
 */
@Composable
fun Modifier.glass(state: HazeState?, tint: Color, blurEnabled: Boolean = true): Modifier {
    val isLightTint = tint.luminance() > 0.5f
    return if (state != null && blurEnabled && LocalArtworkWash.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val baseAlpha = if (isLightTint) {
            if (tint.alpha < 0.99f) tint.alpha.coerceIn(0.56f, 0.84f) else 0.78f
        } else {
            if (tint.alpha < 0.99f) tint.alpha.coerceIn(0.20f, 0.58f) else 0.36f
        }
        val secondaryTint = if (isLightTint) {
            Color.White.copy(alpha = 0.14f)
        } else {
            Color.White.copy(alpha = 0.06f)
        }
        hazeEffect(state) {
            blurRadius = 30.dp
            tints = listOf(
                HazeTint(tint.copy(alpha = baseAlpha)),
                HazeTint(secondaryTint),
            )
            noiseFactor = 0f
        }
    } else {
        val fallbackAlpha = if (isLightTint) {
            if (tint.alpha < 0.99f) tint.alpha.coerceIn(0.76f, 0.92f) else 0.88f
        } else {
            if (tint.alpha < 0.99f) tint.alpha.coerceIn(0.52f, 0.74f) else 0.72f
        }
        background(tint.copy(alpha = fallbackAlpha))
    }
}

/**
 * Floating iOS 26 / Apple Music-grade Liquid Glass capsule: deeper optical translucency, dual tint
 * depth layer, optional API 33+ AGSL meniscus refraction & corner spectral dispersion behind
 * foreground content, Fresnel top-left specular bevel, and a recessed inner optical rim.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    haze: HazeState? = LocalGlassHaze.current,
    shape: Shape = RoundedCornerShape(SitaraRadius.Dock),
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    elevated: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val wash = LocalArtworkWash.current
    val density = LocalDensity.current
    val isLightTint = tint.luminance() > 0.5f
    var surfaceSize by remember { mutableStateOf(Size.Zero) }

    val cornerPx = remember(shape, surfaceSize, density) {
        if (surfaceSize.width < 2f || surfaceSize.height < 2f) {
            0f
        } else if (shape is CornerBasedShape) {
            shape.topStart.toPx(surfaceSize, density)
        } else {
            minOf(surfaceSize.width, surfaceSize.height) * 0.25f
        }
    }
    val bezelPx = with(density) { (if (elevated) 14.dp else 11.dp).toPx() }
    val opticalEffect = if (wash) {
        rememberLiquidGlassRenderEffect(
            size = surfaceSize,
            cornerRadiusPx = cornerPx,
            bezelWidthPx = bezelPx,
            refractionStrength = if (elevated) 0.46f else 0.34f,
            aberration = if (elevated) 0.26f else 0.18f,
            specularIntensity = if (elevated) 0.40f else 0.30f,
        )
    } else {
        null
    }

    val specularRim = if (isLightTint) {
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = if (elevated) 0.82f else 0.72f),
            0.34f to Color.White.copy(alpha = 0.28f),
            0.72f to Color.Black.copy(alpha = 0.08f),
            1.00f to Color.White.copy(alpha = 0.42f),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    } else {
        Brush.linearGradient(
            0.00f to Color.White.copy(alpha = if (elevated) 0.44f else 0.34f),
            0.28f to Color.White.copy(alpha = 0.14f),
            0.68f to Color.White.copy(alpha = 0.04f),
            1.00f to Color.White.copy(alpha = if (elevated) 0.24f else 0.18f),
            start = Offset.Zero,
            end = Offset.Infinite,
        )
    }

    Box(
        modifier
            .onSizeChanged { measured ->
                val next = Size(measured.width.toFloat(), measured.height.toFloat())
                if (next != surfaceSize) surfaceSize = next
            }
            .clip(shape)
            .border(if (elevated) 1.dp else 0.85.dp, specularRim, shape),
    ) {
        // Frosted Haze backdrop wrapped by optional AGSL optical refraction strictly behind [content].
        Box(
            Modifier
                .matchParentSize()
                .then(
                    if (opticalEffect != null) {
                        Modifier.graphicsLayer { renderEffect = opticalEffect }
                    } else {
                        Modifier
                    },
                )
                .glass(haze, tint),
        )
        // Specular top sheen, subtle diagonal gloss, and recessed inner optical rim.
        Box(
            Modifier
                .matchParentSize()
                .drawWithCache {
                    val topSheenAlpha = when {
                        isLightTint -> 0.24f
                        elevated -> 0.15f
                        else -> 0.11f
                    }
                    val innerRimAlpha = when {
                        isLightTint -> 0.34f
                        elevated -> 0.22f
                        else -> 0.16f
                    }
                    val topSheen = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = topSheenAlpha),
                        0.38f to Color.White.copy(alpha = if (isLightTint) 0.06f else 0.03f),
                        0.72f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = if (isLightTint) 0.08f else 0.05f),
                    )
                    val diagonalGloss = Brush.linearGradient(
                        0.00f to Color.White.copy(alpha = if (isLightTint) 0.14f else 0.08f),
                        0.44f to Color.Transparent,
                        1.00f to Color.Black.copy(alpha = if (isLightTint) 0.04f else 0.10f),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                    val innerRim = Brush.linearGradient(
                        0.00f to Color.White.copy(alpha = innerRimAlpha),
                        0.46f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = if (isLightTint) 0.18f else 0.10f),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                    val insetPx = 1.15.dp.toPx()
                    val strokePx = 0.65.dp.toPx()
                    val innerRadius = (cornerPx - insetPx).coerceAtLeast(0f)
                    onDrawBehind {
                        drawRect(topSheen)
                        drawRect(diagonalGloss)
                        if (size.width > insetPx * 4f && size.height > insetPx * 4f) {
                            drawRoundRect(
                                brush = innerRim,
                                topLeft = Offset(insetPx, insetPx),
                                size = Size(size.width - insetPx * 2f, size.height - insetPx * 2f),
                                cornerRadius = CornerRadius(innerRadius, innerRadius),
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                },
        )
        content()
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    val isDarkIcon = tint.luminance() < 0.35f
    val glassTint = if (isDarkIcon) Color.White.copy(alpha = 0.72f) else Color.Black.copy(alpha = 0.24f)
    Box(
        modifier
            .size(SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 1.06f)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlassSurface(
            modifier = Modifier.size(38.dp),
            shape = CircleShape,
            tint = glassTint,
            elevated = true,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(19.dp).align(Alignment.Center),
            )
        }
    }
}

@Composable
fun PillButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
) {
    val fill = if (primary) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (primary) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Box(
        modifier
            .defaultMinSize(minHeight = SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 1.03f)
            .clip(CircleShape)
            .background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * A narrow band lets scrolling content dissolve cleanly under fixed chrome. The top band is frosted
 * glass; the bottom band uses a multi-stop smoothstep dissolve fade (avoiding a blur bar over the
 * dock after the IME closes) so scrolling lists melt seamlessly before the floating Mini-Player & Tab Bar.
 */
@Composable
fun ScrollEdge(haze: HazeState, modifier: Modifier = Modifier, top: Boolean = true) {
    val fill = MaterialTheme.colorScheme.background
    if (!top) {
        val dissolve = Brush.verticalGradient(
            0.00f to Color.Transparent,
            0.18f to fill.copy(alpha = 0.08f),
            0.42f to fill.copy(alpha = 0.36f),
            0.68f to fill.copy(alpha = 0.72f),
            0.88f to fill.copy(alpha = 0.92f),
            1.00f to fill.copy(alpha = 0.97f),
        )
        Box(modifier.background(dissolve))
        return
    }
    Box(
        modifier
            .glass(haze, fill)
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val mask = Brush.verticalGradient(
                    0.00f to Color.Black,
                    0.50f to Color.Black.copy(alpha = 0.76f),
                    0.82f to Color.Black.copy(alpha = 0.24f),
                    1.00f to Color.Transparent,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            },
    )
}
