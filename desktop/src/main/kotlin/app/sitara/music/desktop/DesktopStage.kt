package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode as AnimationRepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.source.lyrics.LyricsCursor
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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

    val thumbRadiusScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.35f
            hovered -> 1.15f
            else -> 0.85f
        },
        animationSpec = tween(140),
        label = "scrubberThumb",
    )

    Box(
        modifier = modifier
            .height(28.dp)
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
            val totalW = size.width
            val count = waveformHeights.size
            val slot = totalW / count
            val barW = (slot * 0.54f).coerceIn(1.8f, 3.6f)
            val maxBarH = size.height * (if (hovered || isDragging) 0.72f else 0.56f)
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

            if (hovered || isDragging) {
                val radius = 5.5f * thumbRadiusScale
                drawCircle(
                    color = accent.copy(alpha = 0.28f),
                    radius = radius * 1.9f,
                    center = Offset(playedX, cy),
                )
                drawCircle(
                    color = Color.White,
                    radius = radius,
                    center = Offset(playedX, cy),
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
        val w = size.width
        val h = size.height
        val orbitHeight = if (showBottomBars) h * 0.64f else h
        val center = Offset(w / 2f, orbitHeight / 2f)
        val baseRadius = min(w, orbitHeight) * 0.29f
        val avgEnergy = if (spectrum.isEmpty()) 0.08f else spectrum.average().toFloat()

        // Ambient radial pulse behind orbit.
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    accent.copy(alpha = (0.14f + avgEnergy * 0.20f).coerceAtMost(0.40f)),
                    secondaryAccent.copy(alpha = 0.06f),
                    Color.Transparent,
                ),
                center = center,
                radius = baseRadius * 2.15f,
            ),
            radius = baseRadius * 2.15f,
            center = center,
        )

        // Concentric quiet Star & Orbit rings.
        drawCircle(
            color = Color.White.copy(alpha = 0.09f),
            radius = baseRadius * 0.88f,
            center = center,
            style = Stroke(width = 1f),
        )
        drawCircle(
            color = accent.copy(alpha = 0.24f),
            radius = baseRadius * 1.02f,
            center = center,
            style = Stroke(width = 1.4f),
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.06f),
            radius = baseRadius * 1.46f,
            center = center,
            style = Stroke(width = 0.9f),
        )

        // Rotating satellite dot on outer orbit.
        val satRad = Math.toRadians((if (isPlaying) orbitAngle else 35f).toDouble())
        val satPos = Offset(
            x = center.x + (cos(satRad) * baseRadius * 1.46f).toFloat(),
            y = center.y + (sin(satRad) * baseRadius * 1.46f).toFloat(),
        )
        drawCircle(color = accent.copy(alpha = 0.35f), radius = 9f, center = satPos)
        drawCircle(color = Color.White, radius = 3.5f, center = satPos)

        // 32 radial harmonic petals.
        val count = spectrum.size.coerceAtLeast(1)
        for (i in 0 until count) {
            val energy = spectrum[i].coerceIn(0.03f, 1f)
            val angleDeg = (i.toFloat() / count) * 360f + (if (isPlaying) orbitAngle * 0.25f else 0f)
            val rad = Math.toRadians(angleDeg.toDouble())
            val cosA = cos(rad).toFloat()
            val sinA = sin(rad).toFloat()
            val innerR = baseRadius * 1.05f
            val outerR = innerR + baseRadius * (0.08f + energy * 0.56f)
            val barColor = lerp(accent, secondaryAccent, i.toFloat() / count)
            drawLine(
                color = barColor.copy(alpha = (0.42f + energy * 0.58f).coerceIn(0f, 1f)),
                start = Offset(center.x + cosA * innerR, center.y + sinA * innerR),
                end = Offset(center.x + cosA * outerR, center.y + sinA * outerR),
                strokeWidth = (min(w, orbitHeight) * 0.014f).coerceIn(2.2f, 4.8f),
                cap = StrokeCap.Round,
            )
        }

        // Bottom 32-band harmonic bar analyzer.
        if (showBottomBars) {
            val barTop = h * 0.71f
            val barAreaH = h * 0.24f
            val padX = w * 0.06f
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val slot = usableW / count
            val barW = (slot * 0.62f).coerceIn(2.5f, 8f)

            for (i in 0 until count) {
                val energy = spectrum[i].coerceIn(0.04f, 1f)
                val barH = barAreaH * energy
                val x = padX + i * slot + (slot - barW) / 2f
                val y = barTop + (barAreaH - barH)
                val barColor = lerp(accent, secondaryAccent, i.toFloat() / count)
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(barColor, barColor.copy(alpha = 0.28f)),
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
 * Word-level synced karaoke lyrics viewport with inline offline Romanized transliteration
 * and tap-to-seek timing alignment.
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
    val listState = rememberLazyListState()
    val adjustedPos = LyricsCursor.offsetPosition(positionMs, offsetMs)
    val activeIndex = remember(lyrics, adjustedPos) {
        LyricsCursor.activeLineIndex(lyrics, adjustedPos)
    }

    LaunchedEffect(activeIndex, lyrics.lines.size) {
        if (activeIndex >= 0 && activeIndex < lyrics.lines.size) {
            val target = (activeIndex - 2).coerceAtLeast(0)
            listState.animateScrollToItem(target)
        }
    }

    if (isLoading && lyrics.lines.isEmpty()) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                    fontSize = 15.sp,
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

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = if (cinemaMode) 56.dp else 16.dp,
            bottom = if (cinemaMode) 120.dp else 48.dp,
            start = if (cinemaMode) 16.dp else 12.dp,
            end = if (cinemaMode) 16.dp else 12.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(if (cinemaMode) 22.dp else 14.dp),
    ) {
        itemsIndexed(lyrics.lines, key = { idx, line -> "$idx-${line.startMs}" }) { index, line ->
            val isActive = lyrics.synced && index == activeIndex
            val distance = if (activeIndex < 0) 1 else abs(index - activeIndex)
            val baseTextColor = if (cinemaMode || chrome.isDark) Color.White else chrome.textPrimary
            val inactiveAlpha = when {
                !lyrics.synced -> 0.88f
                distance == 1 -> 0.52f
                distance == 2 -> 0.36f
                else -> 0.24f
            }
            val lineText = if (isActive && line.isWordSynced) {
                val sweep = LyricsCursor.sweep(line, adjustedPos)
                val full = line.text
                val sungEnd = sweep.sungEnd.coerceIn(0, full.length)
                val actStart = sweep.activeStart.coerceIn(sungEnd, full.length)
                val actEnd = sweep.activeEnd.coerceIn(actStart, full.length)
                buildAnnotatedString {
                    if (sungEnd > 0) {
                        withStyle(SpanStyle(color = baseTextColor)) {
                            append(full.substring(0, sungEnd))
                        }
                    }
                    if (actEnd > actStart) {
                        val activeWordColor = lerp(baseTextColor.copy(alpha = 0.50f), accent, sweep.activeProgress)
                        withStyle(SpanStyle(color = activeWordColor)) {
                            append(full.substring(actStart, actEnd))
                        }
                    }
                    if (actEnd < full.length) {
                        withStyle(SpanStyle(color = baseTextColor.copy(alpha = 0.42f))) {
                            append(full.substring(actEnd))
                        }
                    }
                }
            } else {
                buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            color = if (isActive) baseTextColor else baseTextColor.copy(alpha = inactiveAlpha),
                        ),
                    ) {
                        append(line.text)
                    }
                }
            }

            val romanized = if (transliterationEnabled) transliteratedLines[index] else null
            val fontSize = when {
                cinemaMode && isActive -> 30.sp
                cinemaMode -> 24.sp
                isActive -> 20.sp
                else -> 15.5.sp
            }
            val lineHeight = when {
                cinemaMode && isActive -> 38.sp
                cinemaMode -> 31.sp
                isActive -> 26.sp
                else -> 22.sp
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isActive) accent.copy(alpha = if (cinemaMode) 0.12f else 0.10f) else Color.Transparent)
                    .clickable(enabled = lyrics.synced) { onSeekToLine(line) }
                    .pointerHoverIcon(if (lyrics.synced) PointerIcon.Hand else PointerIcon.Default)
                    .padding(horizontal = if (cinemaMode) 14.dp else 10.dp, vertical = if (cinemaMode) 10.dp else 7.dp),
            ) {
                Text(
                    text = lineText,
                    fontSize = fontSize,
                    lineHeight = lineHeight,
                    fontWeight = if (isActive) FontWeight.ExtraBold else FontWeight.SemiBold,
                    letterSpacing = if (isActive) (-0.5).sp else (-0.2).sp,
                )
                if (!romanized.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = romanized,
                        fontSize = if (cinemaMode) 15.sp else 12.5.sp,
                        lineHeight = if (cinemaMode) 21.sp else 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (isActive) accent else baseTextColor.copy(alpha = inactiveAlpha * 0.85f),
                    )
                }
            }
        }

        if (!lyrics.source.isNullOrBlank()) {
            item(key = "lyrics-source-footer") {
                val credit = listOfNotNull("Lyrics · ${lyrics.source}", lyrics.licensor).joinToString(" · ")
                Text(
                    text = credit,
                    color = if (cinemaMode) DesktopColors.StageSecondary.copy(alpha = 0.65f) else chrome.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/**
 * Edge-to-edge Full-Screen Cinema Stage with ambient artwork aurora backdrop, hero cover encircled
 * by the 60fps orbital visualizer ring, monumental karaoke lyrics, and minimal glass transport.
 */
@Composable
fun FullScreenCinemaStage(
    state: DesktopUiState,
    spectrum: FloatArray,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val track = state.currentTrack

    AnimatedVisibility(
        visible = state.isCinemaStageOpen,
        enter = fadeIn(tween(240)) + scaleIn(initialScale = 0.97f, animationSpec = tween(260)),
        exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180)),
    ) {
        val transition = rememberInfiniteTransition(label = "cinemaAurora")
        val drift by transition.animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
                repeatMode = AnimationRepeatMode.Restart,
            ),
            label = "auroraDrift",
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (chrome.isPureBlack) DesktopColors.PureBlack else DesktopColors.Stage),
        ) {
            if (!chrome.isPureBlack) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                chrome.stageTop.copy(alpha = 0.92f),
                                chrome.stageBottom.copy(alpha = 0.96f),
                                DesktopColors.Obsidian,
                            ),
                        ),
                    )
                    val orb1 = Offset(
                        x = size.width * (0.24f + 0.06f * cos(drift)),
                        y = size.height * (0.34f + 0.05f * sin(drift)),
                    )
                    val orb2 = Offset(
                        x = size.width * (0.76f + 0.05f * sin(drift * 0.8f)),
                        y = size.height * (0.64f + 0.06f * cos(drift * 0.8f)),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(chrome.stageAccent.copy(alpha = 0.24f), Color.Transparent),
                            center = orb1,
                            radius = size.maxDimension * 0.48f,
                        ),
                        radius = size.maxDimension * 0.48f,
                        center = orb1,
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(chrome.stageTop.copy(alpha = 0.34f), Color.Transparent),
                            center = orb2,
                            radius = size.maxDimension * 0.44f,
                        ),
                        radius = size.maxDimension * 0.44f,
                        center = orb2,
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 36.dp, vertical = 24.dp),
            ) {
                // Top Cinema Stage header bar.
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SitaraLogoMark(modifier = Modifier.size(26.dp), color = chrome.stageAccent, showOrbitRing = true)
                        Text(
                            text = "SITARA CINEMA STAGE",
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.6.sp,
                        )
                        state.streamFormat?.label?.let { fmt ->
                            CinemaPill(text = fmt, accent = chrome.stageAccent, active = false, onClick = {})
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CinemaPill(
                            text = if (state.transliterationEnabled) "Aa Translit ON" else "Aa Translit OFF",
                            accent = chrome.stageAccent,
                            active = state.transliterationEnabled,
                            onClick = controller::toggleTransliteration,
                        )
                        CinemaPill(
                            text = "-0.5s",
                            accent = chrome.stageAccent,
                            active = false,
                            onClick = { controller.adjustLyricsOffset(-500L) },
                        )
                        val offsetSec = state.settings.lyricsOffsetMs / 1_000.0
                        CinemaPill(
                            text = if (state.settings.lyricsOffsetMs == 0L) "Sync 0.0s" else String.format(Locale.US, "%+.1fs", offsetSec),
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
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.10f))
                                .border(0.5.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                                .clickable { controller.setCinemaStageOpen(false) }
                                .pointerHoverIcon(PointerIcon.Hand),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = DesktopIcons.Collapse,
                                contentDescription = "Exit Cinema Stage",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                // Split 2-column Hero Cover + Monumental Karaoke Lyrics.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(42.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Left Hero Column.
                    Column(
                        modifier = Modifier
                            .weight(0.44f)
                            .fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(360.dp),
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
                                DesktopArtworkSurface(
                                    artwork = track.artwork,
                                    cornerRadius = 22.dp,
                                    modifier = Modifier
                                        .size(216.dp)
                                        .aspectRatio(1f),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(216.dp)
                                        .clip(RoundedCornerShape(22.dp))
                                        .background(Color.White.copy(alpha = 0.08f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SitaraLogoMark(modifier = Modifier.size(64.dp), color = chrome.stageAccent)
                                }
                            }
                        }

                        Spacer(Modifier.height(20.dp))

                        Row(
                            modifier = Modifier.widthIn(max = 380.dp).fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track?.title ?: "Nothing playing",
                                    color = Color.White,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-0.5).sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = track?.let { "${it.artist} · ${it.album}" } ?: "Choose any song to begin",
                                    color = DesktopColors.StageSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (track != null) {
                                val liked = track.id in state.likedTrackIds
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable { controller.toggleLike(track) }
                                        .pointerHoverIcon(PointerIcon.Hand),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
                                        contentDescription = "Like",
                                        tint = if (liked) chrome.stageAccent else Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }

                    // Right Monumental Karaoke Lyrics Column.
                    Box(
                        modifier = Modifier
                            .weight(0.56f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color.Black.copy(alpha = 0.24f))
                            .border(0.5.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(24.dp))
                            .padding(horizontal = 18.dp, vertical = 12.dp),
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

                Spacer(Modifier.height(18.dp))

                // Minimal Glass Cinema Transport Bar.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Color.Black.copy(alpha = 0.42f))
                        .border(0.5.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(22.dp))
                        .padding(horizontal = 24.dp, vertical = 14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = formatDuration(state.positionMs),
                            color = DesktopColors.StageSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                        InteractiveWaveformScrubber(
                            positionMs = state.positionMs,
                            durationMs = state.durationMs,
                            trackSeed = track?.id?.hashCode() ?: 7,
                            accent = chrome.stageAccent,
                            inactiveColor = Color.White.copy(alpha = 0.20f),
                            onSeek = controller::seekTo,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatDuration(state.durationMs),
                            color = DesktopColors.StageSecondary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.Monospace,
                        )
                    }

                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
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
                            state.sleepTimerRemainingSeconds?.let { rem ->
                                CinemaPill(
                                    text = "Sleep ${rem / 60}:${"%02d".format(rem % 60)}",
                                    accent = chrome.stageAccent,
                                    active = true,
                                    onClick = controller::cancelSleepTimer,
                                )
                            }
                        }

                        // Core Transport Controls with iconic Sitara White Play Disc.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            CinemaIconAction(
                                icon = DesktopIcons.Shuffle,
                                tint = if (state.queue.shuffled) chrome.stageAccent else Color.White.copy(alpha = 0.72f),
                                onClick = { controller.toggleShuffle() },
                            )
                            CinemaIconAction(
                                icon = DesktopIcons.Previous,
                                tint = Color.White,
                                onClick = { controller.previous() },
                            )
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                                    .clickable(onClick = controller::togglePlayPause)
                                    .pointerHoverIcon(PointerIcon.Hand),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play,
                                    contentDescription = if (state.isPlaying) "Pause" else "Play",
                                    tint = Color.Black,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                            CinemaIconAction(
                                icon = DesktopIcons.Next,
                                tint = Color.White,
                                onClick = controller::next,
                            )
                            Box(contentAlignment = Alignment.Center) {
                                CinemaIconAction(
                                    icon = DesktopIcons.Repeat,
                                    tint = if (state.queue.repeatMode != RepeatMode.OFF) chrome.stageAccent else Color.White.copy(alpha = 0.72f),
                                    onClick = controller::cycleRepeatMode,
                                )
                                if (state.queue.repeatMode == RepeatMode.ONE) {
                                    Text(
                                        text = "1",
                                        color = chrome.stageAccent,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CinemaIconAction(
                                icon = if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume,
                                tint = Color.White.copy(alpha = 0.85f),
                                onClick = controller::toggleMute,
                            )
                            CinemaPill(
                                text = "${(if (state.muted) 0 else (state.volume * 100).toInt())}%",
                                accent = chrome.stageAccent,
                                active = false,
                                onClick = { controller.setVolume(if (state.volume > 0.6f) 0.5f else 0.9f) },
                            )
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
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) accent.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f))
            .border(
                width = 0.5.dp,
                color = if (active) accent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(999.dp),
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = text,
            color = if (active) accent else Color.White.copy(alpha = 0.88f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CinemaIconAction(
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

/**
 * Spotlight-style Command Palette (`Cmd/Ctrl+K`) powered by `FuzzySearch`, supporting instant
 * track playback, navigation, palette switching, equalizer, and queue actions.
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
                .background(Color.Black.copy(alpha = 0.62f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = controller::closeCommandPalette,
                ),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .padding(top = 86.dp, start = 24.dp, end = 24.dp)
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(chrome.dockGlass.copy(alpha = 0.98f))
                    .border(1.dp, chrome.hairline, RoundedCornerShape(20.dp))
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
            ) {
                // Command search bar.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = DesktopIcons.Command,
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
                            .clip(RoundedCornerShape(6.dp))
                            .background(chrome.cardElevated)
                            .border(0.5.dp, chrome.hairline, RoundedCornerShape(6.dp))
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
                                    .background(if (selected) chrome.accentSoft else Color.Transparent)
                                    .clickable { controller.executeCommand(entry) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (selected) chrome.accent else chrome.cardElevated)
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
                                            .background(chrome.cardElevated)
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
