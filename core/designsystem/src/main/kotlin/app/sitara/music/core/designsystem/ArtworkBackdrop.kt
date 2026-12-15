package app.sitara.music.core.designsystem

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import app.sitara.music.core.model.Artwork

object ArtworkScrim {
    const val Wash = 0.34f
    const val Glow = 0.22f
    const val Floor = 0.28f
    const val Bottom = 0.74f
    const val InactiveLyric = 0.68f
}

@Composable
fun ArtworkBackdrop(
    artwork: Artwork,
    modifier: Modifier = Modifier,
    look: CoverLook? = rememberCoverLook(artwork),
    theme: ArtworkTheme = rememberArtworkTheme(artwork, look = look),
    ambientCanvas: Boolean = false,
    isPlaying: Boolean = false,
) {
    val reduced = LocalReducedMotion.current
    Box(modifier.background(SitaraColors.Stage)) {
        if (!LocalArtworkWash.current) return@Box
        val wash = animateArtworkColor(theme.backdropTop, "backdrop wash")
        val glow = animateArtworkColor(theme.accent, "backdrop glow")
        val scrimTarget = remember(look, theme) {
            ArtworkPalette.stageScrim(look?.colors?.brightest ?: theme.backdropTop, theme, SitaraColors.StageSecondary.toArgb())
        }
        val scrim = animateFloatAsState(scrimTarget, SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)), label = "backdrop scrim").value
        ArtworkMeshCanvas(artwork, look, theme, isPlaying, reduced, Modifier.fillMaxSize())
        if (ambientCanvas) AmbientOrbitalCanvas(theme, isPlaying, Modifier.fillMaxSize())
        Box(
            Modifier.fillMaxSize().drawWithCache {
                val shade = Brush.verticalGradient(
                    0.00f to Color.Black.copy(alpha = (scrim * 0.72f).coerceAtLeast(ArtworkScrim.Floor)),
                    0.48f to Color.Black.copy(alpha = scrim),
                    0.80f to Color.Black.copy(alpha = maxOf(scrim, ArtworkScrim.Bottom * 0.88f)),
                    1.00f to Color.Black.copy(alpha = maxOf(scrim, ArtworkScrim.Bottom)),
                )
                val sheen = Brush.radialGradient(
                    listOf(glow.copy(alpha = ArtworkScrim.Glow), Color.Transparent),
                    Offset(size.width * 0.50f, size.height * 0.28f), size.maxDimension * 0.58f,
                )
                onDrawBehind {
                    drawRect(wash.copy(alpha = ArtworkScrim.Wash * 0.35f))
                    drawRect(shade)
                    drawRect(sheen)
                }
            },
        )
    }
}
