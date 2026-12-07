package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.source.lyrics.LyricsCursor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Sleek continuous pure-white Liquid Glass capsule scrubber (`4.dp` resting -> `7.dp` hover/drag).
 * Supports click-to-seek and smooth pointer scrubbing with zero bulky knob chrome.
 */
@Composable
fun LiquidGlassScrubber(
    positionMs: Long,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = LocalDesktopChrome.current.isDark,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val reducedMotion = LocalDesktopReducedMotion.current
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val displayFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val active = hovered || isDragging
    val barHeight by animateDpAsState(
        targetValue = if (active) 7.dp else 4.dp,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        },
        label = "capsuleBarHeight",
    )

    val trackColor = if (darkSurface) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.13f)
    val rimColor = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.55f)
    val fillColor = if (darkSurface) {
        Color.White.copy(alpha = if (active) 1f else 0.88f)
    } else {
        Color(0xFF141418).copy(alpha = if (active) 0.96f else 0.82f)
    }
    val glowColor = if (darkSurface) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.10f)

    Box(
        modifier = modifier
            .height(22.dp)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeek((frac * safeDuration).toLong())
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeek((dragFraction * safeDuration).toLong())
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f)
            val h = barHeight.toPx().coerceAtLeast(2f)
            val top = (size.height - h) / 2f
            val radius = CornerRadius(h / 2f, h / 2f)
            val filledW = (w * displayFraction).coerceIn(0f, w)

            // Translucent glass capsule trough.
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(w, h),
                cornerRadius = radius,
            )
            // Whisper-thin specular edge on trough.
            drawRoundRect(
                color = rimColor,
                topLeft = Offset(0f, top),
                size = Size(w, h),
                cornerRadius = radius,
                style = Stroke(width = 0.6f),
            )

            // Continuous pure-white Liquid Glass progress capsule.
            if (filledW > 0.5f) {
                val capW = filledW.coerceIn(min(h, w), w)
                if (active) {
                    val glowPad = 3.dp.toPx()
                    drawRoundRect(
                        color = glowColor,
                        topLeft = Offset(0f, top - glowPad * 0.45f),
                        size = Size(capW, h + glowPad * 0.9f),
                        cornerRadius = CornerRadius((h + glowPad) / 2f, (h + glowPad) / 2f),
                    )
                }
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, top),
                    size = Size(capW, h),
                    cornerRadius = radius,
                )
            }
        }
    }
}

/**
 * Sleek continuous pure-white Liquid Glass capsule value slider (`4.dp` resting -> `7.dp` hover/drag)
 * used for desktop volume and studio DSP controls (Stereo Soundstage & Analog Warmth).
 */
@Composable
fun LiquidGlassCapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    darkSurface: Boolean = LocalDesktopChrome.current.isDark,
    restingHeight: Dp = 4.dp,
    activeHeight: Dp = 7.dp,
) {
    val reducedMotion = LocalDesktopReducedMotion.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    var isDragging by remember { mutableStateOf(false) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val active = hovered || isDragging

    val barHeight by animateDpAsState(
        targetValue = if (active) activeHeight else restingHeight,
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
        },
        label = "capsuleSliderHeight",
    )

    val trackColor = if (darkSurface) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.13f)
    val rimColor = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.55f)
    val fillColor = if (darkSurface) {
        Color.White.copy(alpha = if (active) 1f else 0.88f)
    } else {
        Color(0xFF141418).copy(alpha = if (active) 0.96f else 0.82f)
    }

    Box(
        modifier = modifier
            .height(22.dp)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    latestOnValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        latestOnValueChange((offset.x / widthPx).coerceIn(0f, 1f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latestOnValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f)
            val h = barHeight.toPx().coerceAtLeast(2f)
            val top = (size.height - h) / 2f
            val radius = CornerRadius(h / 2f, h / 2f)
            val clamped = value.coerceIn(0f, 1f)
            val filledW = w * clamped

            drawRoundRect(
                color = trackColor,
                topLeft = Offset(0f, top),
                size = Size(w, h),
                cornerRadius = radius,
            )
            drawRoundRect(
                color = rimColor,
                topLeft = Offset(0f, top),
                size = Size(w, h),
                cornerRadius = radius,
                style = Stroke(width = 0.6f),
            )
            if (filledW > 0.5f) {
                drawRoundRect(
                    color = fillColor,
                    topLeft = Offset(0f, top),
                    size = Size(filledW.coerceIn(min(h, w), w), h),
                    cornerRadius = radius,
                )
            }
        }
    }
}

/**
 * Borderless floating transport glyph (`⏮`, `⏸`/`▶`, `⏭`, shuffle, repeat) with crisp spring
 * hover/press scale physics and whisper-soft translucent halo only on hover.
 */
@Composable
fun BorderlessTransportButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    iconSize: Dp = 20.dp,
    touchSize: Dp = 38.dp,
    activeDotColor: Color? = null,
    badgeText: String? = null,
) {
    val reducedMotion = LocalDesktopReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = when {
            pressed -> 0.86f
            hovered -> 1.13f
            else -> 1f
        },
        animationSpec = if (reducedMotion) {
            tween(0)
        } else {
            spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMedium)
        },
        label = "transportGlyphScale",
    )
    val haloAlpha by animateFloatAsState(
        targetValue = when {
            pressed -> 0.14f
            hovered -> 0.08f
            else -> 0f
        },
        animationSpec = tween(if (reducedMotion) 0 else 130),
        label = "transportHaloAlpha",
    )

    Box(
        modifier = modifier
            .size(touchSize)
            .clip(CircleShape)
            .background(tint.copy(alpha = haloAlpha))
            .hoverable(interaction)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (hovered) tint.copy(alpha = 1f) else tint,
            modifier = Modifier
                .size(iconSize)
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
        )
        if (badgeText != null) {
            Text(
                text = badgeText,
                color = tint,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
        if (activeDotColor != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(activeDotColor),
            )
        }
    }
}

/**
 * Interactive waveform progress scrubber rendered on Compose Canvas.
 * Supports click-to-seek and smooth pointer scrubbing with hover expansion.
 */
@Composable
fun InteractiveWaveformScrubber(
    positionMs: Long,
    durationMs: Long,
    trackSeed: Int,
    accent: Color,
    inactiveColor: Color,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    val displayFraction = if (isDragging) {
        dragFraction
    } else {
        (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    }

    val waveformHeights = remember(trackSeed) {
        val barCount = 68
        FloatArray(barCount) { idx ->
            val phase = (abs(trackSeed) % 113) * 0.27
            val a = 0.5 + 0.5 * sin(idx * 0.37 + phase)
            val b = 0.5 + 0.5 * cos(idx * 0.81 - phase * 0.6)
            val env = sin(PI * idx / (barCount - 1).coerceAtLeast(1))
            (0.24 + (a * 0.48 + b * 0.28) * (0.45 + 0.55 * env)).toFloat().coerceIn(0.18f, 1f)
        }
    }

    Box(
        modifier = modifier
            .height(26.dp)
            .hoverable(interaction)
            .pointerHoverIcon(PointerIcon.Hand)
            .onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(safeDuration) {
                detectTapGestures { offset ->
                    val frac = (offset.x / widthPx).coerceIn(0f, 1f)
                    onSeek((frac * safeDuration).toLong())
                }
            }
            .pointerInput(safeDuration) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragFraction = (offset.x / widthPx).coerceIn(0f, 1f)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        dragFraction = (change.position.x / widthPx).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        onSeek((dragFraction * safeDuration).toLong())
                        isDragging = false
                    },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val totalW = size.width.coerceAtLeast(1f)
            val count = waveformHeights.size
            val slot = totalW / count
            val barW = (slot * 0.54f).coerceIn(1.8f, 3.6f)
            val maxBarH = size.height * (if (hovered || isDragging) 0.72f else 0.54f)
            val playedX = totalW * displayFraction

            for (i in 0 until count) {
                val x = i * slot + slot / 2f
                val h = maxBarH * waveformHeights[i]
                val isPlayed = x <= playedX
                drawRoundRect(
                    color = if (isPlayed) accent else inactiveColor,
                    topLeft = Offset(x - barW / 2f, cy - h / 2f),
                    size = Size(barW, h),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
    }
}

/**
 * 60fps Star & Orbit audio visualizer combining an orbital starlight ring and harmonic bar spectrum.
 */
@Composable
fun OrbitalSpectrumVisualizer(
    spectrum: FloatArray,
    accent: Color,
    secondaryAccent: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    showBottomBars: Boolean = true,
) {
    val transition = rememberInfiniteTransition(label = "orbit")
    val orbitAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 18_000, easing = LinearEasing),
            repeatMode = AnimationRepeatMode.Restart,
        ),
        label = "orbitAngle",
    )

    Canvas(modifier = modifier) {
        val w = size.width.coerceAtLeast(1f)
        val h = size.height.coerceAtLeast(1f)
        val orbitHeight = if (showBottomBars) h * 0.68f else h
        val center = Offset(w / 2f, orbitHeight / 2f)
        val baseRadius = (min(w, orbitHeight) * 0.30f).coerceAtLeast(1f)
        val avgEnergy = if (spectrum.isEmpty()) 0.08f else spectrum.average().toFloat()

        // Ambient radial pulse behind orbit.
        val pulseR = (baseRadius * 2.15f).coerceAtLeast(1f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = (0.14f + avgEnergy * 0.20f).coerceAtMost(0.38f)),
                    secondaryAccent.copy(alpha = 0.06f),
                    Color.Transparent,
                ),
                center = center,
                radius = pulseR,
            ),
            radius = pulseR,
            center = center,
        )

        // Concentric quiet Star & Orbit specular rings.
        drawCircle(
            color = Color.White.copy(alpha = 0.09f),
            radius = baseRadius * 0.90f,
            center = center,
            style = Stroke(width = 1f),
        )
        drawCircle(
            color = accent.copy(alpha = 0.24f),
            radius = baseRadius * 1.04f,
            center = center,
            style = Stroke(width = 1.3f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = baseRadius * 1.46f,
            center = center,
            style = Stroke(width = 0.85f),
        )

        // Rotating satellite dot on outer orbit.
        val satRad = Math.toRadians((if (isPlaying) orbitAngle else 35f).toDouble())
        val satPos = Offset(
            x = center.x + (cos(satRad) * baseRadius * 1.46f).toFloat(),
            y = center.y + (sin(satRad) * baseRadius * 1.46f).toFloat(),
        )
        drawCircle(color = accent.copy(alpha = 0.32f), radius = 8.5f, center = satPos)
        drawCircle(color = Color.White, radius = 3.2f, center = satPos)

        // 32 radial harmonic petals.
        val count = spectrum.size.coerceAtLeast(1)
        for (i in 0 until count) {
            val energy = spectrum[i].coerceIn(0.03f, 1f)
            val angleDeg = (i.toFloat() / count) * 360f + (if (isPlaying) orbitAngle * 0.25f else 0f)
            val rad = Math.toRadians(angleDeg.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val innerR = baseRadius * 1.07f
            val outerR = innerR + baseRadius * (0.07f + energy * 0.50f)
            val barColor = lerp(accent, secondaryAccent, i.toFloat() / count)
            drawLine(
                color = barColor.copy(alpha = (0.36f + energy * 0.58f).coerceIn(0f, 1f)),
                start = Offset(center.x + cosA * innerR, center.y + sinA * innerR),
                end = Offset(center.x + cosA * outerR, center.y + sinA * outerR),
                strokeWidth = (min(w, orbitHeight) * 0.013f).coerceIn(2f, 4.4f),
                cap = StrokeCap.Round,
            )
        }

        // Bottom 32-band harmonic bar analyzer.
        if (showBottomBars) {
            val barTop = h * 0.74f
            val barAreaH = h * 0.21f
            val padX = w * 0.06f
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val slot = usableW / count
            val barW = (slot * 0.60f).coerceIn(2.5f, 7.5f)

            for (i in 0 until count) {
                val energy = spectrum[i].coerceIn(0.04f, 1f)
                val barH = barAreaH * energy
                val x = padX + i * slot + (slot - barW) / 2f
                val y = barTop + (barAreaH - barH)
                val barColor = lerp(Color.White, accent, i.toFloat() / count)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(barColor.copy(alpha = 0.90f), barColor.copy(alpha = 0.22f)),
                        startY = y,
                        endY = barTop + barAreaH,
                    ),
                    topLeft = Offset(x, y),
                    size = Size(barW, barH),
                    cornerRadius = CornerRadius(barW / 2f, barW / 2f),
                )
            }
        }
    }
}

/**
 * Editorial Apple Music word-level synced karaoke lyrics viewport:
 * active lines render in `24–28.sp` ExtraBold pure white with generous vertical breathing room,
 * inactive stanzas rest at `0.32f` translucent alpha, and 6-script offline transliteration
 * appears directly beneath in a refined warm accent tint.
 */
@Composable
fun KaraokeLyricsView(
    lyrics: Lyrics,
    transliteratedLines: Map<Int, String>,
    transliterationEnabled: Boolean,
    positionMs: Long,
    offsetMs: Long,
    accent: Color,
    isLoading: Boolean,
    cinemaMode: Boolean,
    onSeekToLine: (LyricsLine) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    val reducedMotion = LocalDesktopReducedMotion.current
    val listState = rememberLazyListState()
    val adjustedPos = LyricsCursor.offsetPosition(positionMs, offsetMs)
    val activeIndex = remember(lyrics, adjustedPos) {
        LyricsCursor.activeLineIndex(lyrics, adjustedPos)
    }

    LaunchedEffect(activeIndex, lyrics.lines.size) {
        if (activeIndex >= 0 && activeIndex < lyrics.lines.size) {
            val target = (activeIndex - 1).coerceAtLeast(0)
            if (reducedMotion) {
                listState.scrollToItem(target)
            } else {
                listState.animateScrollToItem(target)
            }
        }
    }

    if (isLoading && lyrics.lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SitaraLogoMark(modifier = Modifier.size(36.dp), color = accent, showOrbitRing = true)
                Text(
                    text = "Searching LRCLIB, KuGou & YouTube Music…",
                    color = if (cinemaMode) DesktopColors.StageSecondary else chrome.textSecondary,
                    fontSize = 13.sp,
                )
            }
        }
        return
    }

    if (lyrics.lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SitaraLogoMark(modifier = Modifier.size(34.dp), color = accent.copy(alpha = 0.55f))
                Text(
                    text = "No synced lyrics for this track yet",
                    color = if (cinemaMode) Color.White else chrome.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Play any song to sync karaoke lines automatically.",
                    color = if (cinemaMode) DesktopColors.StageSecondary else chrome.textSecondary,
                    fontSize = 12.5.sp,
                )
            }
        }
        return
    }

    val warmTranslitTint = remember(accent) {
        lerp(Color(0xFFFFCF9E), accent, 0.45f)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                val fadeBrush = Brush.verticalGradient(
                    0.0f to Color.Transparent,
                    0.07f to Color.Black,
                    0.88f to Color.Black,
                    1.0f to Color.Transparent,
                )
                drawRect(brush = fadeBrush, blendMode = BlendMode.DstIn)
            },
        contentPadding = PaddingValues(
            top = if (cinemaMode) 68.dp else 36.dp,
            bottom = if (cinemaMode) 156.dp else 92.dp,
            start = if (cinemaMode) 14.dp else 6.dp,
            end = if (cinemaMode) 14.dp else 6.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(if (cinemaMode) 28.dp else 22.dp),
    ) {
        itemsIndexed(lyrics.lines, key = { idx, line -> "$idx-${line.startMs}" }) { index, line ->
            val isActive = lyrics.synced && index == activeIndex
            val isBackgroundVoice = line.voice == LyricVoice.BACKGROUND
            val isOppositeDuet = line.voice == LyricVoice.OPPOSITE
            val interaction = remember { MutableInteractionSource() }
            val hovered by interaction.collectIsHoveredAsState()
            val baseTextColor = if (cinemaMode || chrome.isDark) Color.White else chrome.textPrimary

            val targetAlpha = when {
                !lyrics.synced -> if (isBackgroundVoice) 0.64f else 0.88f
                isActive && isBackgroundVoice -> 0.78f
                isActive -> 1.0f
                hovered -> 0.62f
                isBackgroundVoice -> 0.24f
                else -> 0.32f
            }
            val lineAlpha by animateFloatAsState(
                targetValue = targetAlpha,
                animationSpec = tween(if (reducedMotion) 0 else 220),
                label = "lyricAlpha",
            )
            val focusScale by animateFloatAsState(
                targetValue = if (isActive) 1.03f else 0.985f,
                animationSpec = if (reducedMotion) {
                    tween(0)
                } else {
                    spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)
                },
                label = "lyricScale",
            )

            // Feathered word-level karaoke sweep across active characters.
            val lineText = if (isActive && line.isWordSynced) {
                val sweep = LyricsCursor.sweep(line, adjustedPos)
                val full = line.text
                val sungEnd = sweep.sungEnd.coerceIn(0, full.length)
                val actStart = sweep.activeStart.coerceIn(sungEnd, full.length)
                val actEnd = sweep.activeEnd.coerceIn(actStart, full.length)
                val progress = sweep.activeProgress.coerceIn(0f, 1f)
                buildAnnotatedString {
                    if (sungEnd > 0) {
                        withStyle(SpanStyle(color = baseTextColor)) {
                            append(full.substring(0, sungEnd))
                        }
                    }
                    if (actEnd > actStart) {
                        val wordLen = actEnd - actStart
                        val featherPoint = actStart + (wordLen * progress)
                        for (cIdx in actStart until actEnd) {
                            val dist = (cIdx.toFloat() - featherPoint)
                            val charBrightness = (1f - ((dist + 1.2f) / 3.2f)).coerceIn(0f, 1f)
                            val charColor = lerp(
                                baseTextColor.copy(alpha = 0.44f),
                                baseTextColor,
                                charBrightness,
                            )
                            withStyle(SpanStyle(color = charColor)) {
                                append(full[cIdx])
                            }
                        }
                    }
                    if (actEnd < full.length) {
                        withStyle(SpanStyle(color = baseTextColor.copy(alpha = 0.38f))) {
                            append(full.substring(actEnd))
                        }
                    }
                }
            } else {
                buildAnnotatedString {
                    withStyle(SpanStyle(color = baseTextColor.copy(alpha = lineAlpha))) {
                        append(line.text)
                    }
                }
            }

            val romanized = if (transliterationEnabled) transliteratedLines[index] else null
            val fontSize = when {
                isBackgroundVoice && cinemaMode -> 20.sp
                isBackgroundVoice -> 16.sp
                cinemaMode && isActive -> 30.sp
                cinemaMode -> 24.sp
                isActive -> 24.sp
                else -> 20.sp
            }
            val lineHeight = when {
                isBackgroundVoice && cinemaMode -> 28.sp
                isBackgroundVoice -> 22.sp
                cinemaMode && isActive -> 41.sp
                cinemaMode -> 33.sp
                isActive -> 32.sp
                else -> 27.sp
            }
            val horizontalAlign = when {
                isOppositeDuet -> Alignment.End
                else -> Alignment.Start
            }
            val textAlign = if (isOppositeDuet) TextAlign.End else TextAlign.Start

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (hovered && !isActive) {
                            baseTextColor.copy(alpha = 0.055f)
                        } else {
                            Color.Transparent
                        },
                    )
                    .hoverable(interaction)
                    .clickable(enabled = lyrics.synced) { onSeekToLine(line) }
                    .pointerHoverIcon(if (lyrics.synced) PointerIcon.Hand else PointerIcon.Default)
                    .padding(
                        start = when {
                            isOppositeDuet && cinemaMode -> 52.dp
                            isOppositeDuet -> 28.dp
                            cinemaMode -> 12.dp
                            else -> 8.dp
                        },
                        end = when {
                            isOppositeDuet && cinemaMode -> 12.dp
                            cinemaMode -> 36.dp
                            else -> 8.dp
                        },
                        top = 4.dp,
                        bottom = 4.dp,
                    )
                    .graphicsLayer {
                        scaleX = focusScale
                        scaleY = focusScale
                        transformOrigin = TransformOrigin(if (isOppositeDuet) 1f else 0f, 0.5f)
                    },
                horizontalAlignment = horizontalAlign,
            ) {
                Text(
                    text = lineText,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = when {
                        isBackgroundVoice -> FontWeight.SemiBold
                        isActive -> FontWeight.ExtraBold
                        else -> FontWeight.Bold
                    },
                    fontStyle = if (isBackgroundVoice) FontStyle.Italic else FontStyle.Normal,
                    letterSpacing = if (isActive && !isBackgroundVoice) (-0.75).sp else (-0.35).sp,
                    textAlign = textAlign,
                    modifier = Modifier.fillMaxWidth(),
                )
                val bgEcho = line.backgroundText
                if (!bgEcho.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = bgEcho,
                        fontSize = if (cinemaMode) 16.5.sp else 13.5.sp,
                        lineHeight = if (cinemaMode) 23.sp else 18.sp,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        textAlign = textAlign,
                        color = baseTextColor.copy(alpha = if (isActive) 0.64f else 0.24f),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!romanized.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = romanized,
                        fontSize = if (cinemaMode) 16.sp else 13.5.sp,
                        lineHeight = if (cinemaMode) 22.sp else 19.sp,
                        fontWeight = FontWeight.Medium,
                        fontStyle = FontStyle.Italic,
                        textAlign = textAlign,
                        color = if (isActive) {
                            warmTranslitTint.copy(alpha = 0.94f)
                        } else {
                            warmTranslitTint.copy(alpha = (lineAlpha * 0.92f).coerceIn(0.24f, 0.60f))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        if (!lyrics.source.isNullOrBlank()) {
            item(key = "lyrics-source-footer") {
                val credit = listOfNotNull("Lyrics · ${lyrics.source}", lyrics.licensor).joinToString(" · ")
                Text(
                    text = credit,
                    color = if (cinemaMode) DesktopColors.StageSecondary.copy(alpha = 0.58f) else chrome.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * 10-Foot Living Cinema Stage: full-bleed SkSL flowing artwork mesh + beat-reactive subtle aura,
 * monumental album sleeve with colored diffused glow & spring pause scale, giant `30.sp` feathered-sweep
 * editorial karaoke lyrics (with duet & background vocals), and 5-second auto-hiding glass HUD.
 */
@Composable
fun FullScreenCinemaStage(
    state: DesktopUiState,
    spectrum: FloatArray,
    controller: DesktopController,
    autoHideHud: Boolean = true,
) {
    val chrome = LocalDesktopChrome.current
    val track = state.currentTrack
    val avgEnergy = remember(spectrum) {
        if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f)
    }
    var hudTick by remember { mutableIntStateOf(0) }
    var hudVisible by remember { mutableStateOf(true) }

    LaunchedEffect(hudTick, state.isPlaying, state.isCinemaStageOpen, autoHideHud) {
        hudVisible = true
        if (autoHideHud && state.isCinemaStageOpen && state.isPlaying) {
            delay(5_000L)
            hudVisible = false
        }
    }

    AnimatedVisibility(
        visible = state.isCinemaStageOpen,
        enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(280)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            awaitPointerEvent()
                            hudTick += 1
                        }
                    }
                }
                .onPreviewKeyEvent {
                    hudTick += 1
                    false
                },
        ) {
            AtmosphericArtworkMesh(
                artwork = track?.artwork,
                isPlaying = state.isPlaying,
                reducedMotion = state.settings.reducedMotion,
                intensity = 1.34f,
                audioEnergy = avgEnergy,
                modifier = Modifier.fillMaxSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 44.dp, vertical = 26.dp),
            ) {
                // Auto-hiding single-row glass HUD header.
                AnimatedVisibility(
                    visible = hudVisible,
                    enter = fadeIn(tween(200)),
                    exit = fadeOut(tween(420)),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SitaraLogoMark(modifier = Modifier.size(24.dp), color = chrome.stageAccent, showOrbitRing = true)
                            Text(
                                text = "SITARA CINEMA",
                                color = Color.White.copy(alpha = 0.90f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 2.2.sp,
                            )
                            val signalLabel = DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath)
                            CinemaPill(
                                text = signalLabel,
                                accent = if (state.settings.pureBypass) DesktopColors.Success else chrome.stageAccent,
                                active = true,
                                onClick = controller::openSignalPath,
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CinemaPill(
                                text = if (state.transliterationEnabled) "Aa On" else "Aa",
                                accent = chrome.stageAccent,
                                active = state.transliterationEnabled,
                                onClick = controller::toggleTransliteration,
                            )
                            CinemaPill(
                                text = "−0.5s",
                                accent = chrome.stageAccent,
                                active = false,
                                onClick = { controller.adjustLyricsOffset(-500L) },
                            )
                            val offsetSec = state.settings.lyricsOffsetMs / 1_000.0
                            CinemaPill(
                                text = if (state.settings.lyricsOffsetMs == 0L) "0.0s" else String.format(Locale.US, "%+.1fs", offsetSec),
                                accent = chrome.stageAccent,
                                active = state.settings.lyricsOffsetMs != 0L,
                                onClick = controller::resetLyricsOffset,
                            )
                            CinemaPill(
                                text = "+0.5s",
                                accent = chrome.stageAccent,
                                active = false,
                                onClick = { controller.adjustLyricsOffset(500L) },
                            )
                            CinemaPill(
                                text = "Share Poster",
                                accent = chrome.stageAccent,
                                active = false,
                                onClick = controller::openPosterStudio,
                            )
                            Spacer(Modifier.width(4.dp))
                            LiquidGlass(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable { controller.setCinemaStageOpen(false) }
                                    .pointerHoverIcon(PointerIcon.Hand),
                                shape = CircleShape,
                                tint = Color(0xFF14151D).copy(alpha = 0.52f),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DesktopIcons.Collapse,
                                    contentDescription = "Exit Cinema Stage",
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Split 2-column Monumental Album Sleeve + Giant 30.sp Feathered-Sweep Karaoke Lyrics.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(52.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left Monumental Hero Sleeve Column.
                    Column(
                        modifier = Modifier
                            .weight(0.43f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier.size(400.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            OrbitalSpectrumVisualizer(
                                spectrum = spectrum,
                                accent = chrome.stageAccent,
                                secondaryAccent = Color.White,
                                isPlaying = state.isPlaying,
                                showBottomBars = false,
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (track != null) {
                                NowPlayingArtworkCard(
                                    artwork = track.artwork,
                                    size = 272.dp,
                                    cornerRadius = 26.dp,
                                    isPlaying = state.isPlaying,
                                    audioEnergy = avgEnergy,
                                    pausedScale = 0.90f,
                                )
                            } else {
                                LiquidGlass(
                                    modifier = Modifier.size(272.dp),
                                    shape = RoundedCornerShape(26.dp),
                                    tint = Color(0xFF14151D).copy(alpha = 0.52f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SitaraLogoMark(modifier = Modifier.size(72.dp), color = chrome.stageAccent)
                                }
                            }
                        }

                        Spacer(Modifier.height(22.dp))

                        Row(
                            modifier = Modifier.widthIn(max = 412.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track?.title ?: "Nothing playing",
                                    color = Color.White,
                                    fontSize = 27.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.7).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = track?.let { "${it.artist} · ${it.album}" } ?: "Choose any song to begin",
                                    color = DesktopColors.StageSecondary.copy(alpha = 0.88f),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (track != null) {
                                val liked = track.id in state.likedTrackIds
                                BorderlessTransportButton(
                                    icon = if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
                                    contentDescription = "Like",
                                    tint = if (liked) chrome.stageAccent else Color.White.copy(alpha = 0.84f),
                                    iconSize = 23.dp,
                                    touchSize = 44.dp,
                                    onClick = { controller.toggleLike(track) },
                                )
                            }
                        }
                    }

                    // Right Giant 30.sp Editorial Karaoke Lyrics Column.
                    Box(
                        modifier = Modifier
                            .weight(0.57f)
                            .fillMaxHeight()
                            .padding(horizontal = 8.dp),
                    ) {
                        KaraokeLyricsView(
                            lyrics = state.lyrics,
                            transliteratedLines = state.transliteratedLines,
                            transliterationEnabled = state.transliterationEnabled,
                            positionMs = state.positionMs,
                            offsetMs = state.settings.lyricsOffsetMs,
                            accent = chrome.stageAccent,
                            isLoading = state.lyricsLoading,
                            cinemaMode = true,
                            onSeekToLine = controller::seekToLyricLine,
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // Auto-hiding single Floating Liquid Glass Cinema Transport Dock (zero duplicate controls).
                AnimatedVisibility(
                    visible = hudVisible,
                    enter = fadeIn(tween(220)),
                    exit = fadeOut(tween(420)),
                ) {
                    LiquidGlass(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp),
                        tint = Color(0xFF101119).copy(alpha = if (chrome.isPureBlack) 0.90f else 0.54f),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 26.dp, vertical = 14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Text(
                                    text = formatDuration(state.positionMs),
                                    color = DesktopColors.StageSecondary.copy(alpha = 0.84f),
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                                LiquidGlassScrubber(
                                    positionMs = state.positionMs,
                                    durationMs = state.durationMs,
                                    onSeek = controller::seekTo,
                                    darkSurface = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = formatDuration(state.durationMs),
                                    color = DesktopColors.StageSecondary.copy(alpha = 0.84f),
                                    fontSize = 11.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }

                            Spacer(Modifier.height(8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    modifier = Modifier.weight(0.28f),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    CinemaPill(
                                        text = String.format(Locale.US, "%.2gx", state.tuning.speed),
                                        accent = chrome.stageAccent,
                                        active = !state.tuning.isDefault,
                                        onClick = {
                                            val nextSpeed = when {
                                                state.tuning.speed < 0.99f -> 1f
                                                state.tuning.speed < 1.24f -> 1.25f
                                                state.tuning.speed < 1.49f -> 1.5f
                                                else -> 0.75f
                                            }
                                            controller.setPlaybackSpeed(nextSpeed)
                                        },
                                    )
                                    state.mixTransition?.let { mix ->
                                        CinemaPill(
                                            text = "AutoMix · ${mix.blend.fromBpm}→${mix.blend.toBpm}",
                                            accent = chrome.stageAccent,
                                            active = true,
                                            onClick = controller::openSignalPath,
                                        )
                                    }
                                    state.sleepTimerRemainingSeconds?.let { rem ->
                                        CinemaPill(
                                            text = "Sleep ${rem / 60}:${"%02d".format(rem % 60)}",
                                            accent = chrome.stageAccent,
                                            active = true,
                                            onClick = controller::cancelSleepTimer,
                                        )
                                    }
                                }

                                // Single centered borderless pure-white transport cluster.
                                Row(
                                    modifier = Modifier.weight(0.44f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                                ) {
                                    BorderlessTransportButton(
                                        icon = DesktopIcons.Shuffle,
                                        contentDescription = "Shuffle",
                                        tint = if (state.queue.shuffled) chrome.stageAccent else Color.White.copy(alpha = 0.62f),
                                        iconSize = 18.dp,
                                        touchSize = 38.dp,
                                        activeDotColor = if (state.queue.shuffled) chrome.stageAccent else null,
                                        onClick = { controller.toggleShuffle() },
                                    )
                                    BorderlessTransportButton(
                                        icon = DesktopIcons.Previous,
                                        contentDescription = "Previous",
                                        tint = Color.White,
                                        iconSize = 26.dp,
                                        touchSize = 44.dp,
                                        onClick = { controller.previous() },
                                    )
                                    BorderlessTransportButton(
                                        icon = if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play,
                                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        iconSize = 36.dp,
                                        touchSize = 54.dp,
                                        onClick = controller::togglePlayPause,
                                    )
                                    BorderlessTransportButton(
                                        icon = DesktopIcons.Next,
                                        contentDescription = "Next",
                                        tint = Color.White,
                                        iconSize = 26.dp,
                                        touchSize = 44.dp,
                                        onClick = controller::next,
                                    )
                                    BorderlessTransportButton(
                                        icon = DesktopIcons.Repeat,
                                        contentDescription = "Repeat",
                                        tint = if (state.queue.repeatMode != RepeatMode.OFF) {
                                            chrome.stageAccent
                                        } else {
                                            Color.White.copy(alpha = 0.62f)
                                        },
                                        iconSize = 18.dp,
                                        touchSize = 38.dp,
                                        activeDotColor = if (state.queue.repeatMode != RepeatMode.OFF) chrome.stageAccent else null,
                                        badgeText = if (state.queue.repeatMode == RepeatMode.ONE) "1" else null,
                                        onClick = controller::cycleRepeatMode,
                                    )
                                }

                                Row(
                                    modifier = Modifier.weight(0.28f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                                ) {
                                    BorderlessTransportButton(
                                        icon = if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume,
                                        contentDescription = "Mute",
                                        tint = Color.White.copy(alpha = 0.82f),
                                        iconSize = 18.dp,
                                        touchSize = 34.dp,
                                        onClick = controller::toggleMute,
                                    )
                                    LiquidGlassCapsuleSlider(
                                        value = if (state.muted) 0f else state.volume,
                                        onValueChange = controller::setVolume,
                                        darkSurface = true,
                                        restingHeight = 4.dp,
                                        activeHeight = 6.5.dp,
                                        modifier = Modifier.width(104.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaPill(
    text: String,
    accent: Color,
    active: Boolean,
    onClick: () -> Unit,
) {
    LiquidGlass(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        shape = RoundedCornerShape(999.dp),
        tint = if (active) Color.White.copy(alpha = 0.16f) else Color(0xFF14151D).copy(alpha = 0.48f),
        accentHighlight = if (active) accent else null,
        showSheen = false,
    ) {
        Text(
            text = text,
            color = if (active) Color.White else Color.White.copy(alpha = 0.82f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

/**
 * Spotlight-style Command Palette (`Cmd/Ctrl+K`) powered by `FuzzySearch`, rendered as a floating
 * Liquid Glass sheet with directional specular border and translucent active highlight.
 */
@Composable
fun CommandPaletteOverlay(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val focusRequester = remember { FocusRequester() }
    var selectedIdx by remember(state.commandResults) { mutableIntStateOf(0) }

    AnimatedVisibility(
        visible = state.isCommandPaletteOpen,
        enter = fadeIn(tween(150)) + scaleIn(initialScale = 0.96f, animationSpec = tween(160)),
        exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.97f, animationSpec = tween(120)),
    ) {
        LaunchedEffect(state.isCommandPaletteOpen) {
            if (state.isCommandPaletteOpen) {
                selectedIdx = 0
                focusRequester.requestFocus()
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = controller::closeCommandPalette,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            LiquidGlass(
                modifier = Modifier
                    .padding(top = 86.dp, start = 24.dp, end = 24.dp)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    )
                    .onPreviewKeyEvent { event ->
                        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                        when (event.key) {
                            Key.Escape -> {
                                controller.closeCommandPalette()
                                true
                            }
                            Key.DirectionDown -> {
                                if (state.commandResults.isNotEmpty()) {
                                    selectedIdx = (selectedIdx + 1) % state.commandResults.size
                                }
                                true
                            }
                            Key.DirectionUp -> {
                                if (state.commandResults.isNotEmpty()) {
                                    selectedIdx = (selectedIdx - 1 + state.commandResults.size) % state.commandResults.size
                                }
                                true
                            }
                            Key.Enter -> {
                                state.commandResults.getOrNull(selectedIdx)?.let(controller::executeCommand)
                                true
                            }
                            else -> false
                        }
                    },
                shape = RoundedCornerShape(22.dp),
                tint = if (chrome.isDark) {
                    Color(0xFF11121B).copy(alpha = if (chrome.isPureBlack) 0.95f else 0.78f)
                } else {
                    Color.White.copy(alpha = 0.88f)
                },
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Command search bar.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            imageVector = DesktopIcons.Search,
                            contentDescription = null,
                            tint = chrome.accent,
                            modifier = Modifier.size(18.dp),
                        )
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.commandQuery.isEmpty()) {
                                Text(
                                    text = "Search songs, albums, artists, palettes, or commands…",
                                    color = chrome.textMuted,
                                    fontSize = 15.sp,
                                )
                            }
                            BasicTextField(
                                value = state.commandQuery,
                                onValueChange = controller::updateCommandPaletteQuery,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = chrome.textPrimary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(chrome.accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .focusRequester(focusRequester),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(chrome.activeGlassFill)
                                .border(0.5.dp, chrome.hairline, RoundedCornerShape(7.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        ) {
                            Text("ESC", color = chrome.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(chrome.hairline))

                    // Fuzzy ranked results list.
                    if (state.commandResults.isEmpty()) {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "No matching commands or library items",
                                color = chrome.textSecondary,
                                fontSize = 13.5.sp,
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            contentPadding = PaddingValues(vertical = 8.dp, horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            itemsIndexed(state.commandResults, key = { _, item -> item.id }) { idx, entry ->
                                val selected = idx == selectedIdx
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) chrome.activeGlassFill else Color.Transparent)
                                        .clickable { controller.executeCommand(entry) }
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (selected) chrome.accent else chrome.activeGlassFill)
                                            .padding(horizontal = 7.dp, vertical = 3.dp),
                                    ) {
                                        Text(
                                            text = entry.category.label.uppercase(),
                                            color = if (selected) chrome.onAccent else chrome.textSecondary,
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.6.sp,
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = entry.title,
                                            color = chrome.textPrimary,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = entry.subtitle,
                                            color = chrome.textSecondary,
                                            fontSize = 11.5.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    entry.shortcutHint?.let { hint ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(chrome.activeGlassFill)
                                                .border(0.5.dp, chrome.hairline, RoundedCornerShape(6.dp))
                                                .padding(horizontal = 7.dp, vertical = 2.dp),
                                        ) {
                                            Text(
                                                text = hint,
                                                color = chrome.textSecondary,
                                                fontSize = 10.5.sp,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 5-Node Animated Photon Signal Path Modal with honest [BitExactVerdict] readout and 1-tap Pure Bypass A/B switch.
 * Visualizes live samples flowing from `Source -> Decoder -> Format -> DSP -> OS Audio Sink`.
 */
@Composable
fun PhotonSignalPathModal(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val reducedMotion = LocalDesktopReducedMotion.current
    val signalPath = state.signalPath
    val pure = signalPath.pureBypass

    val photonPhase = if (reducedMotion || !state.isPlaying) {
        0.38f
    } else {
        val transition = rememberInfiniteTransition(label = "photonBus")
        val phase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2_400, easing = LinearEasing),
                repeatMode = AnimationRepeatMode.Restart,
            ),
            label = "photonPulse",
        )
        phase
    }

    AnimatedVisibility(
        visible = state.isSignalPathOpen,
        enter = fadeIn(tween(170)) + scaleIn(initialScale = 0.96f, animationSpec = tween(190)),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.97f, animationSpec = tween(130)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = controller::closeSignalPath,
                ),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlass(
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(26.dp),
                tint = if (chrome.isDark) {
                    Color(0xFF0E1019).copy(alpha = if (chrome.isPureBlack) 0.98f else 0.95f)
                } else {
                    Color.White.copy(alpha = 0.92f)
                },
                accentHighlight = if (pure) DesktopColors.Success else chrome.accent,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    // Header with honest verdict + Close.
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(
                                        (if (pure) DesktopColors.Success else chrome.accent).copy(alpha = 0.18f),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DesktopIcons.SignalPath,
                                    contentDescription = null,
                                    tint = if (pure) DesktopColors.Success else chrome.accent,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                            Column {
                                Text(
                                    text = "Photon Signal Path",
                                    color = chrome.textPrimary,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.4).sp,
                                )
                                val verdictLabel = when (signalPath.verdict) {
                                    BitExactVerdict.PURE_PASSTHROUGH -> "PURE PASSTHROUGH · ${signalPath.sampleRateHz / 1000} kHz ${signalPath.bitDepthLabel}"
                                    BitExactVerdict.DSP_ACTIVE -> "STUDIO DSP ACTIVE · ${signalPath.sampleRateHz / 1000} kHz ${signalPath.bitDepthLabel}"
                                    BitExactVerdict.OS_RESAMPLED -> "OS RESAMPLED · ${signalPath.sampleRateHz / 1000} kHz ${signalPath.bitDepthLabel}"
                                    BitExactVerdict.LOSSY_TRANSPORT -> "LOSSY TRANSPORT · ${signalPath.sampleRateHz / 1000} kHz ${signalPath.bitDepthLabel}"
                                }
                                Text(
                                    text = verdictLabel,
                                    color = if (pure) DesktopColors.Success else chrome.accent,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(chrome.activeGlassFill)
                                .clickable(onClick = controller::closeSignalPath)
                                .pointerHoverIcon(PointerIcon.Hand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DesktopIcons.Close,
                                contentDescription = "Close Signal Path",
                                tint = chrome.textSecondary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }

                    // 1-Tap Pure Bypass A/B Studio Switch.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = RoundedCornerShape(16.dp),
                                tint = chrome.cardElevated,
                                accentHighlight = if (pure) DesktopColors.Success else chrome.accent,
                                showSheen = false,
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = DesktopIcons.Bolt,
                                contentDescription = null,
                                tint = if (pure) DesktopColors.Success else chrome.accent,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(
                                    text = "1-Tap Pure Bypass A/B",
                                    color = chrome.textPrimary,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = if (pure) {
                                        "Zero lavfi EQ, Spatial, or Warmth processing in path"
                                    } else {
                                        "Instant A/B compare against direct unshaped audio bus"
                                    },
                                    color = chrome.textSecondary,
                                    fontSize = 11.5.sp,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(chrome.activeGlassFill)
                                .border(0.6.dp, chrome.hairline, RoundedCornerShape(999.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            SignalAbPill(
                                label = "STUDIO DSP",
                                active = !pure,
                                activeColor = chrome.accent,
                                onClick = { controller.setPureBypass(false) },
                            )
                            SignalAbPill(
                                label = "PURE BYPASS",
                                active = pure,
                                activeColor = DesktopColors.Success,
                                onClick = { controller.setPureBypass(true) },
                            )
                        }
                    }

                    // 5-Node Animated Photon Conduit + Stage Cards.
                    val beamColor = if (pure) DesktopColors.Success else chrome.accent
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        signalPath.nodes.forEachIndexed { idx, node ->
                            SignalPathNodeRow(
                                index = idx,
                                node = node,
                                isLast = idx == signalPath.nodes.lastIndex,
                                beamColor = beamColor,
                                photonPhase = photonPhase,
                            )
                        }
                    }

                    // Honest Verdict Reason Footer + Quick EQ Link.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (chrome.isDark) Color.White.copy(alpha = 0.06f) else chrome.activeGlassFill.copy(alpha = 0.78f))
                            .border(0.6.dp, chrome.hairline, RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = signalPath.verdictReason,
                            color = chrome.textSecondary,
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.weight(1f).padding(end = 12.dp),
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(chrome.accent.copy(alpha = 0.18f))
                                .border(0.6.dp, chrome.accent.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                .clickable {
                                    controller.closeSignalPath()
                                    controller.navigate(DesktopDestination.EQUALIZER)
                                }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Open EQ →",
                                color = chrome.accent,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalAbPill(
    label: String,
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) activeColor else Color.Transparent)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (active) Color.Black else chrome.textSecondary,
            fontSize = 10.5.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.6.sp,
        )
    }
}

@Composable
private fun SignalPathNodeRow(
    index: Int,
    node: SignalNode,
    isLast: Boolean,
    beamColor: Color,
    photonPhase: Float,
) {
    val chrome = LocalDesktopChrome.current
    val statusColor = when (node.status) {
        SignalNodeStatus.PURE -> DesktopColors.Success
        SignalNodeStatus.ENHANCED -> chrome.accent
        SignalNodeStatus.PROCESSED -> Color(0xFF60A5FA)
        SignalNodeStatus.BYPASSED -> chrome.textMuted
    }
    val kindLabel = when (node.kind) {
        SignalNodeKind.SOURCE -> "01 SOURCE"
        SignalNodeKind.DECODER -> "02 DECODER"
        SignalNodeKind.FORMAT -> "03 FORMAT"
        SignalNodeKind.DSP -> "04 DSP CHAIN"
        SignalNodeKind.OUTPUT -> "05 AUDIO SINK"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Left animated photon rail & glowing status emitter node.
        Canvas(
            modifier = Modifier
                .width(26.dp)
                .height(64.dp),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val isBypassed = node.status == SignalNodeStatus.BYPASSED

            // Incoming rail from previous node.
            if (index > 0) {
                drawLine(
                    color = beamColor.copy(alpha = 0.34f),
                    start = Offset(cx, 0f),
                    end = Offset(cx, cy - 9f),
                    strokeWidth = 2.2f,
                    cap = StrokeCap.Round,
                )
            }
            // Outgoing rail to next node with animated photon pulse.
            if (!isLast) {
                drawLine(
                    color = beamColor.copy(alpha = if (isBypassed) 0.22f else 0.36f),
                    start = Offset(cx, cy + 9f),
                    end = Offset(cx, size.height),
                    strokeWidth = 2.2f,
                    pathEffect = if (isBypassed) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null,
                    cap = StrokeCap.Round,
                )
                val pulseFrac = ((photonPhase * 5f - index) % 1f + 1f) % 1f
                val py = (cy + 10f) + pulseFrac * (size.height - cy - 10f)
                drawCircle(color = beamColor.copy(alpha = 0.35f), radius = 6f, center = Offset(cx, py))
                drawCircle(color = Color.White, radius = 2.2f, center = Offset(cx, py))
            }

            // Glowing node orb.
            drawCircle(color = statusColor.copy(alpha = 0.26f), radius = 11f, center = Offset(cx, cy))
            if (isBypassed) {
                drawCircle(
                    color = statusColor,
                    radius = 5.5f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.8f),
                )
            } else {
                drawCircle(color = statusColor, radius = 5.5f, center = Offset(cx, cy))
                drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 2f, center = Offset(cx, cy))
            }
        }

        // Node telemetry glass card.
        Row(
            modifier = Modifier
                .weight(1f)
                .liquidGlass(
                    shape = RoundedCornerShape(15.dp),
                    tint = if (node.status == SignalNodeStatus.BYPASSED) {
                        chrome.cardSurface.copy(alpha = 0.34f)
                    } else {
                        chrome.cardSurface
                    },
                    accentHighlight = if (node.status == SignalNodeStatus.ENHANCED || node.kind == SignalNodeKind.DSP) statusColor else null,
                    showSheen = false,
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = kindLabel,
                        color = chrome.textMuted,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                    Text(
                        text = node.status.name,
                        color = statusColor,
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                    )
                }
                Text(
                    text = node.title,
                    color = if (node.status == SignalNodeStatus.BYPASSED) chrome.textSecondary else chrome.textPrimary,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = node.detail,
                    color = chrome.textSecondary,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (node.activeBadges.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    node.activeBadges.take(3).forEach { badge ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(statusColor.copy(alpha = 0.16f))
                                .border(0.5.dp, statusColor.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(
                                text = badge,
                                color = if (chrome.isDark) Color.White else chrome.textPrimary,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Interactive 4-Style Editorial Lyrics Poster Studio modal with live Skia preview, 1–4 line selector,
 * style picker (`Liquid Glass | Vinyl | Editorial Poster | Neon Mesh`), `4:5` / `9:16` toggle,
 * transliteration toggle, and 1-click Save PNG to `~/Pictures/Sitara/`.
 */
@Composable
fun LyricsPosterStudioModal(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val scope = rememberCoroutineScope()
    val track = state.currentTrack

    AnimatedVisibility(
        visible = state.isPosterStudioOpen && track != null,
        enter = fadeIn(tween(180)) + scaleIn(initialScale = 0.96f, animationSpec = tween(200)),
        exit = fadeOut(tween(130)) + scaleOut(targetScale = 0.97f, animationSpec = tween(130)),
    ) {
        val activeTrack = track ?: return@AnimatedVisibility
        val lines = state.lyrics.lines
        val activeLineIdx = remember(state.lyrics, state.positionMs, state.settings.lyricsOffsetMs) {
            controller.activeLyricIndex(state.positionMs).coerceAtLeast(0)
        }
        var selectedIndices by remember(activeTrack.id, lines.size) {
            val defaultCount = min(3, lines.size)
            val start = activeLineIdx.coerceIn(0, (lines.size - defaultCount).coerceAtLeast(0))
            mutableStateOf((start until (start + defaultCount)).toList())
        }
        var selectedStyle by remember { mutableStateOf(LyricsPosterStyle.LIQUID_GLASS) }
        var selectedAspect by remember { mutableStateOf(PosterAspect.PORTRAIT_4_5) }
        var includeTranslit by remember(state.transliterationEnabled) { mutableStateOf(state.transliterationEnabled) }

        val chosenLines = remember(selectedIndices, lines) {
            selectedIndices.sorted().mapNotNull { lines.getOrNull(it)?.text }.ifEmpty {
                listOf("Sitara, light the dark")
            }
        }
        val chosenTranslits = remember(selectedIndices, state.transliteratedLines) {
            selectedIndices.sorted().map { state.transliteratedLines[it] }
        }
        val request = remember(activeTrack, chosenLines, chosenTranslits, selectedStyle, selectedAspect, includeTranslit) {
            LyricsPosterRequest(
                track = activeTrack,
                lines = chosenLines,
                transliterations = chosenTranslits,
                style = selectedStyle,
                aspect = selectedAspect,
                includeTransliteration = includeTranslit,
            )
        }
        val previewBitmap = remember(request) {
            runCatching { DesktopPosterExporter.renderLyricsPosterPreview(request) }.getOrNull()
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.78f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = controller::closePosterStudio,
                ),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlass(
                modifier = Modifier
                    .padding(24.dp)
                    .widthIn(max = 960.dp)
                    .fillMaxWidth()
                    .heightIn(max = 700.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
                shape = RoundedCornerShape(26.dp),
                tint = if (chrome.isDark) {
                    Color(0xFF0E1019).copy(alpha = if (chrome.isPureBlack) 0.98f else 0.95f)
                } else {
                    Color.White.copy(alpha = 0.96f)
                },
                accentHighlight = chrome.accent,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(648.dp)
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    // Left: Live High-DPI Skia Poster Preview.
                    Box(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        val ratio = selectedAspect.width.toFloat() / selectedAspect.height.toFloat()
                        Box(
                            modifier = Modifier
                                .aspectRatio(ratio)
                                .clip(RoundedCornerShape(20.dp))
                                .border(1.dp, chrome.glassSpecularTop, RoundedCornerShape(20.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (previewBitmap != null) {
                                Image(
                                    bitmap = previewBitmap,
                                    contentDescription = "Lyrics Poster Preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text("Preview unavailable", color = chrome.textSecondary, fontSize = 13.sp)
                            }
                        }
                    }

                    // Right: Style Picker, Aspect Ratio, Line Selector, and Export Action.
                    Column(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    text = "Lyrics Poster Studio",
                                    color = chrome.textPrimary,
                                    fontSize = 21.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp,
                                )
                                Text(
                                    text = "${selectedAspect.width}×${selectedAspect.height} Hi-DPI Skia PNG · ${selectedStyle.label}",
                                    color = chrome.textSecondary,
                                    fontSize = 12.sp,
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(chrome.activeGlassFill)
                                    .clickable(onClick = controller::closePosterStudio)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = DesktopIcons.Close,
                                    contentDescription = "Close Poster Studio",
                                    tint = chrome.textSecondary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }

                        // 4 Style Cards (2x2 grid).
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "POSTER STYLE",
                                color = chrome.textMuted,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                            LyricsPosterStyle.entries.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    pair.forEach { style ->
                                        val active = selectedStyle == style
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .liquidGlass(
                                                    shape = RoundedCornerShape(14.dp),
                                                    tint = if (active) chrome.activeGlassFill else chrome.cardSurface,
                                                    accentHighlight = if (active) chrome.accent else null,
                                                    showSheen = false,
                                                )
                                                .clickable { selectedStyle = style }
                                                .pointerHoverIcon(PointerIcon.Hand)
                                                .padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            Text(
                                                text = style.label,
                                                color = if (active) chrome.accent else chrome.textPrimary,
                                                fontSize = 12.5.sp,
                                                fontWeight = FontWeight.Bold,
                                            )
                                            Text(
                                                text = style.tagline,
                                                color = chrome.textSecondary,
                                                fontSize = 10.5.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Aspect Ratio & Transliteration controls.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PosterAspect.entries.forEach { aspect ->
                                val active = selectedAspect == aspect
                                PosterToggleChip(
                                    label = "${aspect.label} (${aspect.width}×${aspect.height})",
                                    active = active,
                                    onClick = { selectedAspect = aspect },
                                )
                            }
                            PosterToggleChip(
                                label = if (includeTranslit) "Aa Romanized On" else "Aa Off",
                                active = includeTranslit,
                                onClick = { includeTranslit = !includeTranslit },
                            )
                        }

                        // Interactive 1–4 Lyric Line Selector.
                        Text(
                            text = "SELECT 1–4 LINES (${selectedIndices.size}/4)",
                            color = chrome.textMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(chrome.cardSurface.copy(alpha = 0.55f))
                                .border(0.6.dp, chrome.hairline, RoundedCornerShape(14.dp))
                                .verticalScroll(rememberScrollState())
                                .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            lines.forEachIndexed { idx, line ->
                                val isPicked = idx in selectedIndices
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (isPicked) chrome.accent.copy(alpha = 0.20f) else Color.Transparent)
                                        .clickable {
                                            selectedIndices = when {
                                                isPicked && selectedIndices.size > 1 -> selectedIndices - idx
                                                !isPicked && selectedIndices.size < 4 -> (selectedIndices + idx).sorted()
                                                !isPicked -> (selectedIndices.drop(1) + idx).sorted()
                                                else -> selectedIndices
                                            }
                                        }
                                        .pointerHoverIcon(PointerIcon.Hand)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clip(CircleShape)
                                            .background(if (isPicked) chrome.accent else chrome.activeGlassFill),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        if (isPicked) {
                                            Icon(
                                                imageVector = DesktopIcons.Check,
                                                contentDescription = null,
                                                tint = chrome.onAccent,
                                                modifier = Modifier.size(11.dp),
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = line.text,
                                            color = if (isPicked) chrome.textPrimary else chrome.textSecondary,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (isPicked) FontWeight.SemiBold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        state.transliteratedLines[idx]?.let { roman ->
                                            Text(
                                                text = roman,
                                                color = chrome.textMuted,
                                                fontSize = 10.5.sp,
                                                fontStyle = FontStyle.Italic,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Save PNG Footer Button.
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Saves to ~/Pictures/Sitara/",
                                color = chrome.textMuted,
                                fontSize = 11.5.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(chrome.accent)
                                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(999.dp))
                                    .clickable {
                                        scope.launch {
                                            val result = withContext(Dispatchers.IO) {
                                                runCatching {
                                                    val png = DesktopPosterExporter.renderLyricsPosterPng(request)
                                                    DesktopPosterExporter.savePng(png, "${activeTrack.title}-${selectedStyle.name}")
                                                }
                                            }
                                            result.onSuccess { path ->
                                                controller.notifyBanner("Saved poster: ${path.fileName}")
                                            }.onFailure { err ->
                                                controller.notifyBanner("Export failed: ${err.message ?: "error"}")
                                            }
                                        }
                                    }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = DesktopIcons.Export,
                                    contentDescription = null,
                                    tint = chrome.onAccent,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "Save PNG Poster",
                                    color = chrome.onAccent,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterToggleChip(
    label: String,
    active: Boolean,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier
            .liquidGlass(
                shape = RoundedCornerShape(999.dp),
                tint = if (active) chrome.accent.copy(alpha = 0.24f) else chrome.cardSurface,
                accentHighlight = if (active) chrome.accent else null,
                showSheen = false,
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (active) Color.White else chrome.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
