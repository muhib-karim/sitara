package app.sitara.music.core.designsystem

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

@Composable
fun rememberPlaceholderPulse(): State<Float> = if (LocalReducedMotion.current) {
    remember { mutableFloatStateOf(1f) }
} else {
    rememberInfiniteTransition(label = "placeholder").animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse), "placeholder pulse")
}

@Composable
fun PlaceholderBlock(pulse: State<Float>, modifier: Modifier, shape: Shape = RoundedCornerShape(6.dp)) =
    Box(modifier.graphicsLayer { alpha = pulse.value }.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest))
