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

/** The stage's layers over the artwork mesh; [ArtworkPalette.stageScrim] works out the scrim from the same numbers. */
object ArtworkScrim {
    /** Rich cover tint wash so vibrant album tones stay luminous instead of greying out. */
    const val Wash = 0.34f

    /** Luminous accent sheen over the scrim, guaranteed AA-readable over any cover. */
    const val Glow = 0.22f

    /** Lightest scrim over dark covers — lets rich album colors breathe while keeping AA contrast. */
    const val Floor = 0.28f

    /** Deep velvety bottom scrim anchoring metadata, scrubber, and borderless transport. */
    const val Bottom = 0.74f

    const val InactiveLyric = 0.68f
}

/**
 * The listening stage behind [artwork]: a zero-live-blur proportion-preserving 4-node [ArtworkMeshCanvas]
 * tinted from the cover's soft-knee palette, optionally layered with [AmbientOrbitalCanvas], and finished
 * with a protective [ArtworkScrim] gradient + accent sheen that keeps stage text and lyrics at WCAG AA
 * over any cover — even pure white — while preserving rich multi-tone chromatic depth on static frames.
 */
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
            ArtworkPalette.stageScrim(
                look?.colors?.brightest ?: theme.backdropTop,
                theme,
                SitaraColors.StageSecondary.toArgb(),
            )
        }
        val scrim = animateFloatAsState(
            scrimTarget,
            SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.FADE_LONG_MS)),
            label = "backdrop scrim",
        ).value

        ArtworkMeshCanvas(
            artwork = artwork,
            look = look,
            theme = theme,
            isPlaying = isPlaying,
            reduced = reduced,
            modifier = Modifier.fillMaxSize(),
        )
        if (ambientCanvas) {
            AmbientOrbitalCanvas(
                theme = theme,
                isPlaying = isPlaying,
                modifier = Modifier.fillMaxSize(),
            )
        }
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
                    center = Offset(size.width * 0.50f, size.height * 0.28f),
                    radius = size.maxDimension * 0.58f,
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
