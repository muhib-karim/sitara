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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeEffect

val LocalGlassHaze = staticCompositionLocalOf<HazeState?> { null }

/** Liquid Glass where blur is available (Android 12+, not AMOLED): luminous optical translucency + saturation. */
@Composable
fun Modifier.glass(state: HazeState?, tint: Color, blurEnabled: Boolean = true): Modifier =
    if (state != null && blurEnabled && LocalArtworkWash.current && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        hazeEffect(state) {
            blurRadius = 32.dp
            tints = listOf(
                HazeTint(tint.copy(alpha = 0.46f)),
                HazeTint(Color.White.copy(alpha = 0.05f)),
            )
            noiseFactor = 0f
        }
    } else {
        background(tint.copy(alpha = 0.78f))
    }

/**
 * Floating iOS 26 / Apple Music-grade Liquid Glass capsule: deep translucent blur wrapped in a directional
 * specular rim (luminous top highlight fading softly down the sides with a subtle bottom caustic).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    haze: HazeState? = LocalGlassHaze.current,
    shape: Shape = RoundedCornerShape(SitaraRadius.Dock),
    tint: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    content: @Composable BoxScope.() -> Unit,
) {
    val specularRim = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.28f),
        0.35f to Color.White.copy(alpha = 0.08f),
        0.75f to Color.White.copy(alpha = 0.05f),
        1f to Color.White.copy(alpha = 0.16f),
    )
    Box(
        modifier
            .clip(shape)
            .glass(haze, tint)
            .border(0.75.dp, specularRim, shape)
            .drawWithCache {
                val topSheen = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.10f),
                    0.45f to Color.Transparent,
                )
                onDrawBehind {
                    drawRect(topSheen)
                }
            },
        content = content,
    )
}

@Composable
fun GlassIconButton(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, tint: Color = MaterialTheme.colorScheme.onSurface) {
    Box(modifier.size(SitaraSpacing.TouchTarget).clip(CircleShape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        GlassSurface(Modifier.size(38.dp), shape = CircleShape, tint = Color.Black.copy(alpha = 0.26f)) {
            Icon(icon, label, tint = tint, modifier = Modifier.size(19.dp).align(Alignment.Center))
        }
    }
}

@Composable
fun PillButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = true) {
    val fill = if (primary) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (primary) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Box(
        modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape).background(fill)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * A narrow band lets scrolling content dissolve under fixed chrome. The top band is glass; the bottom one is a
 * plain fade, because a blur drawn there could stay painted as a grey bar over the dock after the keyboard closed.
 */
@Composable
fun ScrollEdge(haze: HazeState, modifier: Modifier = Modifier, top: Boolean = true) {
    val fill = MaterialTheme.colorScheme.background
    if (!top) {
        Box(modifier.background(Brush.verticalGradient(listOf(Color.Transparent, fill.copy(alpha = 0.88f)))))
        return
    }
    Box(
        modifier.glass(haze, fill).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
                val mask = Brush.verticalGradient(listOf(Color.Black, Color.Transparent))
                onDrawWithContent {
                    drawContent()
                    drawRect(mask, blendMode = BlendMode.DstIn)
                }
            },
    )
}
