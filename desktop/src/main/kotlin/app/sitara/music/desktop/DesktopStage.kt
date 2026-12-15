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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.PathEffect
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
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
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.delay

/** Shared continuous pure-white Liquid Glass capsule track (`4.dp` resting -> `7.dp` hover/drag). */
@Composable
private fun LiquidGlassCapsuleTrack(
    fraction: Float, onFractionChange: (Float) -> Unit, onFractionCommit: ((Float) -> Unit)? = null,
    modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark,
    restingHeight: Dp = 4.dp, activeHeight: Dp = 7.dp, showHoverGlow: Boolean = false,
) {
    val reducedMotion = LocalDesktopReducedMotion.current
    val latestChange by rememberUpdatedState(onFractionChange)
    val latestCommit by rememberUpdatedState(onFractionCommit)
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(fraction) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val (interaction, hovered) = rememberHoverState()
    val active = hovered || isDragging
    val display = (if (isDragging && onFractionCommit != null) dragFraction else fraction).coerceIn(0f, 1f)
    val barHeight by animateDpAsState(if (active) activeHeight else restingHeight, if (reducedMotion) tween(0) else spring(0.72f, Spring.StiffnessMedium), label = "capsuleBarHeight")
    val trackColor = if (darkSurface) Color.White.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.13f)
    val rimColor = if (darkSurface) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.55f)
    val fillColor = if (darkSurface) Color.White.copy(alpha = if (active) 1f else 0.88f) else Color(0xFF141418).copy(alpha = if (active) 0.96f else 0.82f)
    val glowColor = if (darkSurface) Color.White.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.10f)
    fun frac(x: Float) = (x / widthPx).coerceIn(0f, 1f)

    Box(
        modifier.height(22.dp).hoverable(interaction).pointerHoverIcon(PointerIcon.Hand).onSizeChanged { widthPx = it.width.coerceAtLeast(1).toFloat() }
            .pointerInput(Unit) { detectTapGestures { (latestCommit ?: latestChange)(frac(it.x)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { isDragging = true; dragFraction = frac(it.x); if (latestCommit == null) latestChange(dragFraction) },
                    onHorizontalDrag = { ch, _ -> ch.consume(); dragFraction = frac(ch.position.x); if (latestCommit == null) latestChange(dragFraction) },
                    onDragEnd = { latestCommit?.invoke(dragFraction); isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width.coerceAtLeast(1f); val h = barHeight.toPx().coerceAtLeast(2f)
            val top = (size.height - h) / 2f; val r = CornerRadius(h / 2f, h / 2f); val filledW = (w * display).coerceIn(0f, w)
            drawRoundRect(trackColor, Offset(0f, top), Size(w, h), r)
            drawRoundRect(rimColor, Offset(0f, top), Size(w, h), r, style = Stroke(0.6f))
            if (filledW > 0.5f) {
                val capW = filledW.coerceIn(min(h, w), w)
                if (showHoverGlow && active) { val gp = 3.dp.toPx(); drawRoundRect(glowColor, Offset(0f, top - gp * 0.45f), Size(capW, h + gp * 0.9f), CornerRadius((h + gp) / 2f, (h + gp) / 2f)) }
                drawRoundRect(fillColor, Offset(0f, top), Size(capW, h), r)
            }
        }
    }
}

/** Sleek continuous pure-white Liquid Glass capsule scrubber (`4.dp` resting -> `7.dp` hover/drag). */
@Composable
fun LiquidGlassScrubber(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark) {
    val safeDur = durationMs.coerceAtLeast(1L)
    LiquidGlassCapsuleTrack((positionMs.toFloat() / safeDur.toFloat()).coerceIn(0f, 1f), {}, { onSeek((it * safeDur).toLong()) }, modifier, darkSurface, showHoverGlow = true)
}

/** Sleek continuous pure-white Liquid Glass capsule value slider for volume and DSP controls. */
@Composable
fun LiquidGlassCapsuleSlider(value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier, darkSurface: Boolean = LocalDesktopChrome.current.isDark, restingHeight: Dp = 4.dp, activeHeight: Dp = 7.dp) =
    LiquidGlassCapsuleTrack(value, onValueChange, null, modifier, darkSurface, restingHeight, activeHeight)

/** Borderless floating transport glyph with spring hover/press scale physics and soft hover halo. */
@Composable
fun BorderlessTransportButton(
    icon: ImageVector, contentDescription: String?, onClick: () -> Unit, modifier: Modifier = Modifier,
    tint: Color = Color.White, iconSize: Dp = 20.dp, touchSize: Dp = 38.dp, activeDotColor: Color? = null, badgeText: String? = null,
) {
    val reducedMotion = LocalDesktopReducedMotion.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState(); val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(when { pressed -> 0.86f; hovered -> 1.13f; else -> 1f }, if (reducedMotion) tween(0) else spring(0.58f, Spring.StiffnessMedium), label = "transportGlyphScale")
    val haloAlpha by animateFloatAsState(when { pressed -> 0.14f; hovered -> 0.08f; else -> 0f }, tween(if (reducedMotion) 0 else 130), label = "transportHaloAlpha")
    Box(modifier.size(touchSize).clip(CircleShape).background(tint.copy(alpha = haloAlpha)).hoverable(interaction).clickableHand(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription, tint = if (hovered) tint.copy(alpha = 1f) else tint, modifier = Modifier.size(iconSize).graphicsLayer { scaleX = scale; scaleY = scale })
        if (badgeText != null) Text(badgeText, color = tint, fontSize = 8.5.sp, fontWeight = FontWeight.ExtraBold)
        if (activeDotColor != null) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(4.dp).clip(CircleShape).background(activeDotColor))
    }
}

/** Shared 5-button Shuffle / Prev / Play-Pause / Next / Repeat cluster used in both Cinema Stage and Bottom Dock. */
@Composable
internal fun TransportCluster(
    state: DesktopUiState, controller: DesktopController, primaryTint: Color, inactiveTint: Color, activeTint: Color,
    spacing: Dp, auxIconSize: Dp, auxTouchSize: Dp, skipIconSize: Dp, skipTouchSize: Dp, playIconSize: Dp, playTouchSize: Dp, modifier: Modifier = Modifier,
) {
    val repeatOn = state.queue.repeatMode != RepeatMode.OFF
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally)) {
        BorderlessTransportButton(DesktopIcons.Shuffle, "Shuffle", controller::toggleShuffle, tint = if (state.queue.shuffled) activeTint else inactiveTint, iconSize = auxIconSize, touchSize = auxTouchSize, activeDotColor = if (state.queue.shuffled) activeTint else null)
        BorderlessTransportButton(DesktopIcons.Previous, "Previous", controller::previous, tint = primaryTint, iconSize = skipIconSize, touchSize = skipTouchSize)
        BorderlessTransportButton(if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, if (state.isPlaying) "Pause" else "Play", controller::togglePlayPause, tint = primaryTint, iconSize = playIconSize, touchSize = playTouchSize)
        BorderlessTransportButton(DesktopIcons.Next, "Next", controller::next, tint = primaryTint, iconSize = skipIconSize, touchSize = skipTouchSize)
        BorderlessTransportButton(DesktopIcons.Repeat, "Repeat", controller::cycleRepeatMode, tint = if (repeatOn) activeTint else inactiveTint, iconSize = auxIconSize, touchSize = auxTouchSize, activeDotColor = if (repeatOn) activeTint else null, badgeText = if (state.queue.repeatMode == RepeatMode.ONE) "1" else null)
    }
}

/** Shared timestamped [LiquidGlassScrubber] row used by Cinema Stage and Bottom Dock. */
@Composable
internal fun ScrubberRow(positionMs: Long, durationMs: Long, onSeek: (Long) -> Unit, darkSurface: Boolean, timeColor: Color, fontSize: Float, spacing: Dp) =
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
        Text(formatDuration(positionMs), color = timeColor, fontSize = fontSize.sp, fontFamily = FontFamily.Monospace)
        LiquidGlassScrubber(positionMs, durationMs, onSeek, Modifier.weight(1f), darkSurface)
        Text(formatDuration(durationMs), color = timeColor, fontSize = fontSize.sp, fontFamily = FontFamily.Monospace)
    }

/** 60fps Star & Orbit audio visualizer combining an orbital starlight ring and harmonic bar spectrum. */
@Composable
fun OrbitalSpectrumVisualizer(spectrum: FloatArray, accent: Color, secondaryAccent: Color, isPlaying: Boolean, modifier: Modifier = Modifier, showBottomBars: Boolean = true) {
    val orbitAngle by rememberInfiniteTransition(label = "orbit").animateFloat(0f, 360f, infiniteRepeatable(tween(18_000, easing = LinearEasing), AnimationRepeatMode.Restart), label = "orbitAngle")
    Canvas(modifier) {
        val w = size.width.coerceAtLeast(1f); val h = size.height.coerceAtLeast(1f); val orbitH = if (showBottomBars) h * 0.68f else h
        val center = Offset(w / 2f, orbitH / 2f); val baseR = (min(w, orbitH) * 0.30f).coerceAtLeast(1f)
        val avgEnergy = if (spectrum.isEmpty()) 0.08f else spectrum.average().toFloat(); val pulseR = (baseR * 2.15f).coerceAtLeast(1f)
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = (0.14f + avgEnergy * 0.20f).coerceAtMost(0.38f)), secondaryAccent.copy(alpha = 0.06f), Color.Transparent), center, pulseR), pulseR, center)
        listOf(Triple(0.90f, 1f, Color.White.copy(alpha = 0.09f)), Triple(1.04f, 1.3f, accent.copy(alpha = 0.24f)), Triple(1.46f, 0.85f, Color.White.copy(alpha = 0.06f))).forEach { (m, sw, col) -> drawCircle(col, baseR * m, center, style = Stroke(sw)) }

        val satRad = Math.toRadians((if (isPlaying) orbitAngle else 35f).toDouble())
        val satPos = Offset(center.x + (cos(satRad) * baseR * 1.46f).toFloat(), center.y + (sin(satRad) * baseR * 1.46f).toFloat())
        drawCircle(accent.copy(alpha = 0.32f), 8.5f, satPos); drawCircle(Color.White, 3.2f, satPos)

        val count = spectrum.size.coerceAtLeast(1); val petalStroke = (min(w, orbitH) * 0.013f).coerceIn(2f, 4.4f)
        for (i in 0 until count) {
            val e = spectrum[i].coerceIn(0.03f, 1f)
            val rad = Math.toRadians(((i.toFloat() / count) * 360f + if (isPlaying) orbitAngle * 0.25f else 0f).toDouble())
            val cosA = cos(rad).toFloat(); val sinA = sin(rad).toFloat(); val r0 = baseR * 1.07f; val r1 = r0 + baseR * (0.07f + e * 0.50f)
            drawLine(lerp(accent, secondaryAccent, i.toFloat() / count).copy(alpha = (0.36f + e * 0.58f).coerceIn(0f, 1f)), Offset(center.x + cosA * r0, center.y + sinA * r0), Offset(center.x + cosA * r1, center.y + sinA * r1), petalStroke, StrokeCap.Round)
        }
        if (showBottomBars) {
            val barTop = h * 0.74f; val barAreaH = h * 0.21f; val padX = w * 0.06f
            val slot = (w - padX * 2f).coerceAtLeast(1f) / count; val barW = (slot * 0.60f).coerceIn(2.5f, 7.5f)
            for (i in 0 until count) {
                val barH = barAreaH * spectrum[i].coerceIn(0.04f, 1f); val x = padX + i * slot + (slot - barW) / 2f; val y = barTop + (barAreaH - barH)
                val c = lerp(Color.White, accent, i.toFloat() / count)
                drawRoundRect(Brush.verticalGradient(listOf(c.copy(alpha = 0.90f), c.copy(alpha = 0.22f)), y, barTop + barAreaH), Offset(x, y), Size(barW, barH), CornerRadius(barW / 2f))
            }
        }
    }
}

/** Editorial word-level synced karaoke lyrics viewport with duet alignment and offline transliteration. */
@Composable
fun KaraokeLyricsView(
    lyrics: Lyrics, transliteratedLines: Map<Int, String>, transliterationEnabled: Boolean, positionMs: Long,
    offsetMs: Long, accent: Color, isLoading: Boolean, cinemaMode: Boolean, onSeekToLine: (LyricsLine) -> Unit, modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current; val reducedMotion = LocalDesktopReducedMotion.current
    val listState = rememberLazyListState()
    val adjustedPos = LyricsCursor.offsetPosition(positionMs, offsetMs)
    val activeIndex = remember(lyrics, adjustedPos) { LyricsCursor.activeLineIndex(lyrics, adjustedPos) }
    LaunchedEffect(activeIndex, lyrics.lines.size) {
        if (activeIndex in lyrics.lines.indices) (activeIndex - 1).coerceAtLeast(0).let { if (reducedMotion) listState.scrollToItem(it) else listState.animateScrollToItem(it) }
    }

    if (lyrics.lines.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (isLoading) 12.dp else 8.dp)) {
                SitaraLogoMark(Modifier.size(if (isLoading) 36.dp else 34.dp), if (isLoading) accent else accent.copy(alpha = 0.55f), showOrbitRing = isLoading)
                if (isLoading) {
                    Text("Searching LRCLIB, KuGou & YouTube Music…", color = if (cinemaMode) DesktopColors.StageSecondary else chrome.textSecondary, fontSize = 13.sp)
                } else {
                    Text("No synced lyrics for this track yet", color = if (cinemaMode) Color.White else chrome.textPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("Play any song to sync karaoke lines automatically.", color = if (cinemaMode) DesktopColors.StageSecondary else chrome.textSecondary, fontSize = 12.5.sp)
                }
            }
        }
        return
    }

    val warmTranslit = remember(accent) { lerp(Color(0xFFFFCF9E), accent, 0.45f) }
    val baseColor = if (cinemaMode || chrome.isDark) Color.White else chrome.textPrimary

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 0.07f to Color.Black, 0.88f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
        },
        contentPadding = PaddingValues(top = if (cinemaMode) 68.dp else 36.dp, bottom = if (cinemaMode) 156.dp else 92.dp, start = if (cinemaMode) 14.dp else 6.dp, end = if (cinemaMode) 14.dp else 6.dp),
        verticalArrangement = Arrangement.spacedBy(if (cinemaMode) 28.dp else 22.dp),
    ) {
        itemsIndexed(lyrics.lines, key = { idx, line -> "$idx-${line.startMs}" }) { index, line ->
            val isActive = lyrics.synced && index == activeIndex; val isBg = line.voice == LyricVoice.BACKGROUND; val isDuet = line.voice == LyricVoice.OPPOSITE
            val (interaction, hovered) = rememberHoverState()
            val targetAlpha = when { !lyrics.synced -> if (isBg) 0.64f else 0.88f; isActive && isBg -> 0.78f; isActive -> 1.0f; hovered -> 0.62f; isBg -> 0.24f; else -> 0.32f }
            val lineAlpha by animateFloatAsState(targetAlpha, tween(if (reducedMotion) 0 else 220), label = "lyricAlpha")
            val focusScale by animateFloatAsState(if (isActive) 1.03f else 0.985f, if (reducedMotion) tween(0) else spring(0.78f, Spring.StiffnessMediumLow), label = "lyricScale")
            val (fontSize, lineHeight) = when { isBg && cinemaMode -> 20.sp to 28.sp; isBg -> 16.sp to 22.sp; cinemaMode && isActive -> 30.sp to 41.sp; cinemaMode -> 24.sp to 33.sp; isActive -> 24.sp to 32.sp; else -> 20.sp to 27.sp }
            val textAlign = if (isDuet) TextAlign.End else TextAlign.Start

            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(if (hovered && !isActive) baseColor.copy(alpha = 0.055f) else Color.Transparent)
                    .hoverable(interaction).clickableHand(enabled = lyrics.synced) { onSeekToLine(line) }
                    .padding(start = when { isDuet && cinemaMode -> 52.dp; isDuet -> 28.dp; cinemaMode -> 12.dp; else -> 8.dp }, end = when { isDuet && cinemaMode -> 12.dp; cinemaMode -> 36.dp; else -> 8.dp }, top = 4.dp, bottom = 4.dp)
                    .graphicsLayer { scaleX = focusScale; scaleY = focusScale; transformOrigin = TransformOrigin(if (isDuet) 1f else 0f, 0.5f) },
                horizontalAlignment = if (isDuet) Alignment.End else Alignment.Start,
            ) {
                Text(
                    styledKaraokeLine(line, isActive, adjustedPos, baseColor, lineAlpha), fontSize = fontSize, lineHeight = lineHeight,
                    fontWeight = when { isBg -> FontWeight.SemiBold; isActive -> FontWeight.ExtraBold; else -> FontWeight.Bold },
                    fontStyle = if (isBg) FontStyle.Italic else FontStyle.Normal, letterSpacing = if (isActive && !isBg) (-0.75).sp else (-0.35).sp,
                    textAlign = textAlign, modifier = Modifier.fillMaxWidth(),
                )
                line.backgroundText?.takeIf(String::isNotBlank)?.let { LyricSubLine(it, baseColor.copy(alpha = if (isActive) 0.64f else 0.24f), cinemaMode, textAlign, 4.dp) }
                if (transliterationEnabled) {
                    transliteratedLines[index]?.takeIf(String::isNotBlank)?.let { LyricSubLine(it, warmTranslit.copy(alpha = if (isActive) 0.94f else (lineAlpha * 0.92f).coerceIn(0.24f, 0.60f)), cinemaMode, textAlign, 6.dp) }
                }
            }
        }
        if (!lyrics.source.isNullOrBlank()) {
            item(key = "lyrics-source-footer") {
                Text(listOfNotNull("Lyrics · ${lyrics.source}", lyrics.licensor).joinToString(" · "), color = if (cinemaMode) DesktopColors.StageSecondary.copy(alpha = 0.58f) else chrome.textMuted, fontSize = 11.5.sp, modifier = Modifier.padding(10.dp))
            }
        }
    }
}

private fun styledKaraokeLine(line: LyricsLine, isActive: Boolean, adjustedPos: Long, baseColor: Color, lineAlpha: Float): AnnotatedString {
    if (!isActive || !line.isWordSynced) return buildAnnotatedString { withStyle(SpanStyle(color = baseColor.copy(alpha = lineAlpha))) { append(line.text) } }
    val sweep = LyricsCursor.sweep(line, adjustedPos); val full = line.text
    val sungEnd = sweep.sungEnd.coerceIn(0, full.length); val actStart = sweep.activeStart.coerceIn(sungEnd, full.length); val actEnd = sweep.activeEnd.coerceIn(actStart, full.length)
    val feather = actStart + (actEnd - actStart) * sweep.activeProgress.coerceIn(0f, 1f)
    return buildAnnotatedString {
        if (sungEnd > 0) withStyle(SpanStyle(color = baseColor)) { append(full.substring(0, sungEnd)) }
        for (c in actStart until actEnd) withStyle(SpanStyle(color = lerp(baseColor.copy(alpha = 0.44f), baseColor, (1f - ((c.toFloat() - feather + 1.2f) / 3.2f)).coerceIn(0f, 1f)))) { append(full[c]) }
        if (actEnd < full.length) withStyle(SpanStyle(color = baseColor.copy(alpha = 0.38f))) { append(full.substring(actEnd)) }
    }
}

@Composable
private fun LyricSubLine(text: String, color: Color, cinemaMode: Boolean, textAlign: TextAlign, topGap: Dp) {
    Spacer(Modifier.height(topGap))
    Text(text, color = color, fontSize = if (cinemaMode) 16.sp else 13.5.sp, lineHeight = if (cinemaMode) 22.sp else 19.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textAlign = textAlign, modifier = Modifier.fillMaxWidth())
}

/** 10-Foot Living Cinema Stage with full-bleed SkSL artwork mesh, hero sleeve, giant karaoke lyrics, and auto-hiding HUD. */
@Composable
fun FullScreenCinemaStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, autoHideHud: Boolean = true) {
    val chrome = LocalDesktopChrome.current; val track = state.currentTrack
    val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    var hudTick by remember { mutableIntStateOf(0) }; var hudVisible by remember { mutableStateOf(true) }
    LaunchedEffect(hudTick, state.isPlaying, state.isCinemaStageOpen, autoHideHud) {
        hudVisible = true
        if (autoHideHud && state.isCinemaStageOpen && state.isPlaying) { delay(5_000L); hudVisible = false }
    }

    AnimatedVisibility(state.isCinemaStageOpen, enter = fadeIn(tween(260)) + scaleIn(initialScale = 0.97f, animationSpec = tween(280)), exit = fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180))) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(); hudTick += 1 } } }.onPreviewKeyEvent { hudTick += 1; false }) {
            AtmosphericArtworkMesh(track?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), 1.34f, avgEnergy)

            Column(Modifier.fillMaxSize().padding(horizontal = 44.dp, vertical = 26.dp)) {
                AnimatedVisibility(hudVisible, enter = fadeIn(tween(200)), exit = fadeOut(tween(420))) {
                    SpaceBetweenRow {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SitaraLogoMark(Modifier.size(24.dp), chrome.stageAccent, showOrbitRing = true)
                            Text("SITARA CINEMA", color = Color.White.copy(alpha = 0.90f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                            CinemaPill(DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath), if (state.settings.pureBypass) DesktopColors.Success else chrome.stageAccent, true, controller::openSignalPath)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CinemaPill(if (state.transliterationEnabled) "Aa On" else "Aa", chrome.stageAccent, state.transliterationEnabled, controller::toggleTransliteration)
                            CinemaPill("−0.5s", chrome.stageAccent, false) { controller.adjustLyricsOffset(-500L) }
                            CinemaPill(formatLyricsOffset(state.settings.lyricsOffsetMs), chrome.stageAccent, state.settings.lyricsOffsetMs != 0L, controller::resetLyricsOffset)
                            CinemaPill("+0.5s", chrome.stageAccent, false) { controller.adjustLyricsOffset(500L) }
                            CinemaPill("Share Poster", chrome.stageAccent, false, controller::openPosterStudio)
                            Spacer(Modifier.width(4.dp))
                            LiquidGlass(Modifier.size(38.dp).clip(CircleShape).clickableHand { controller.setCinemaStageOpen(false) }, CircleShape, Color(0xFF14151D).copy(alpha = 0.52f), contentAlignment = Alignment.Center) {
                                Icon(DesktopIcons.Collapse, "Exit Cinema Stage", tint = Color.White, modifier = Modifier.size(17.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))

                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.43f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.size(400.dp), contentAlignment = Alignment.Center) {
                            OrbitalSpectrumVisualizer(spectrum, chrome.stageAccent, Color.White, state.isPlaying, Modifier.fillMaxSize(), showBottomBars = false)
                            if (track != null) {
                                NowPlayingArtworkCard(track.artwork, 272.dp, 26.dp, state.isPlaying, audioEnergy = avgEnergy, pausedScale = 0.90f)
                            } else {
                                LiquidGlass(Modifier.size(272.dp), RoundedCornerShape(26.dp), Color(0xFF14151D).copy(alpha = 0.52f), contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(72.dp), chrome.stageAccent) }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        SpaceBetweenRow(Modifier.widthIn(max = 412.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(track?.title ?: "Nothing playing", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(4.dp))
                                SingleLineText(track?.let { "${it.artist} · ${it.album}" } ?: "Choose any song to begin", DesktopColors.StageSecondary.copy(alpha = 0.88f), 15f, FontWeight.Medium)
                            }
                            track?.let { t ->
                                val liked = t.id in state.likedTrackIds
                                BorderlessTransportButton(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { controller.toggleLike(t) }, tint = if (liked) chrome.stageAccent else Color.White.copy(alpha = 0.84f), iconSize = 23.dp, touchSize = 44.dp)
                            }
                        }
                    }
                    Box(Modifier.weight(0.57f).fillMaxHeight().padding(horizontal = 8.dp)) {
                        KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, state.settings.lyricsOffsetMs, chrome.stageAccent, state.lyricsLoading, cinemaMode = true, onSeekToLine = controller::seekToLyricLine)
                    }
                }
                Spacer(Modifier.height(14.dp))

                AnimatedVisibility(hudVisible, enter = fadeIn(tween(220)), exit = fadeOut(tween(420))) {
                    LiquidGlass(Modifier.fillMaxWidth(), RoundedCornerShape(24.dp), Color(0xFF101119).copy(alpha = if (chrome.isPureBlack) 0.90f else 0.54f)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 14.dp)) {
                            ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, true, DesktopColors.StageSecondary.copy(alpha = 0.84f), 11.5f, 14.dp)
                            Spacer(Modifier.height(8.dp))
                            SpaceBetweenRow {
                                Row(Modifier.weight(0.28f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    CinemaPill(String.format(Locale.US, "%.2gx", state.tuning.speed), chrome.stageAccent, !state.tuning.isDefault) {
                                        val spd = state.tuning.speed
                                        controller.setPlaybackSpeed(when { spd < 0.99f -> 1f; spd < 1.24f -> 1.25f; spd < 1.49f -> 1.5f; else -> 0.75f })
                                    }
                                    state.mixTransition?.let { CinemaPill("AutoMix · ${it.blend.fromBpm}→${it.blend.toBpm}", chrome.stageAccent, true, controller::openSignalPath) }
                                    state.sleepTimerRemainingSeconds?.let { CinemaPill("Sleep ${formatCountdown(it)}", chrome.stageAccent, true, controller::cancelSleepTimer) }
                                }
                                TransportCluster(state, controller, Color.White, Color.White.copy(alpha = 0.62f), chrome.stageAccent, 24.dp, 18.dp, 38.dp, 26.dp, 44.dp, 36.dp, 54.dp, Modifier.weight(0.44f))
                                Row(Modifier.weight(0.28f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                    BorderlessTransportButton(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, "Mute", controller::toggleMute, tint = Color.White.copy(alpha = 0.82f), iconSize = 18.dp, touchSize = 34.dp)
                                    LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(104.dp), true, 4.dp, 6.5.dp)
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
private fun CinemaPill(text: String, accent: Color, active: Boolean, onClick: () -> Unit) =
    LiquidGlass(Modifier.clip(PillShape).clickableHand(onClick = onClick), PillShape, if (active) Color.White.copy(alpha = 0.16f) else Color(0xFF14151D).copy(alpha = 0.48f), accentHighlight = if (active) accent else null, showSheen = false) {
        Text(text, color = if (active) Color.White else Color.White.copy(alpha = 0.82f), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }

/** Spotlight-style Command Palette (`Cmd/Ctrl+K`) powered by `FuzzySearch`. */
@Composable
fun CommandPaletteOverlay(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current
    val focusRequester = remember { FocusRequester() }
    var selectedIdx by remember(state.commandResults) { mutableIntStateOf(0) }

    GlassModalShell(
        state.isCommandPaletteOpen, controller::closeCommandPalette, 640.dp, scrimAlpha = 0.50f, darkTintAlpha = 0.78f, lightTintAlpha = 0.88f, cornerRadius = 22.dp,
        alignment = Alignment.TopCenter, outerModifier = Modifier.padding(top = 86.dp, start = 24.dp, end = 24.dp),
        cardModifier = Modifier.onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val size = state.commandResults.size
            when (ev.key) {
                Key.Escape -> { controller.closeCommandPalette(); true }
                Key.DirectionDown -> { if (size > 0) selectedIdx = (selectedIdx + 1) % size; true }
                Key.DirectionUp -> { if (size > 0) selectedIdx = (selectedIdx - 1 + size) % size; true }
                Key.Enter -> { state.commandResults.getOrNull(selectedIdx)?.let(controller::executeCommand); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(state.isCommandPaletteOpen) { if (state.isCommandPaletteOpen) { selectedIdx = 0; focusRequester.requestFocus() } }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(DesktopIcons.Search, null, tint = chrome.accent, modifier = Modifier.size(18.dp))
                GlassTextInput(state.commandQuery, controller::updateCommandPaletteQuery, "Search songs, albums, artists, palettes, or commands…", Modifier.weight(1f), 15f, FontWeight.Medium, focusRequester)
                KeycapBadge("ESC")
            }
            HairlineDivider()
            if (state.commandResults.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Text("No matching commands or library items", color = chrome.textSecondary, fontSize = 13.5.sp) }
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(state.commandResults, key = { _, item -> item.id }) { idx, entry ->
                        val selected = idx == selectedIdx
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (selected) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.executeCommand(entry) }.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (selected) chrome.accent else chrome.activeGlassFill).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                Text(entry.category.label.uppercase(), color = if (selected) chrome.onAccent else chrome.textSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                SingleLineText(entry.title, chrome.textPrimary, 13.5f, FontWeight.SemiBold)
                                SingleLineText(entry.subtitle, chrome.textSecondary, 11.5f)
                            }
                            entry.shortcutHint?.let { KeycapBadge(it) }
                        }
                    }
                }
            }
        }
    }
}

/** 5-Node Animated Photon Signal Path Modal with honest [BitExactVerdict] readout and 1-tap Pure Bypass A/B switch. */
@Composable
fun PhotonSignalPathModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val reducedMotion = LocalDesktopReducedMotion.current
    val signalPath = state.signalPath; val pure = signalPath.pureBypass
    val beamColor = if (pure) DesktopColors.Success else chrome.accent
    val photonPhase = if (reducedMotion || !state.isPlaying) 0.38f else rememberInfiniteTransition(label = "photonBus").animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing), AnimationRepeatMode.Restart), label = "photonPulse").value

    GlassModalShell(state.isSignalPathOpen, controller::closeSignalPath, 680.dp, scrimAlpha = 0.84f, darkTintAlpha = 0.97f, lightTintAlpha = 0.97f, accentHighlight = beamColor) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            SpaceBetweenRow {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(38.dp).clip(CircleShape).background(beamColor.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) { Icon(DesktopIcons.SignalPath, null, tint = beamColor, modifier = Modifier.size(20.dp)) }
                    Column {
                        Text("Photon Signal Path", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
                        val prefix = when (signalPath.verdict) { BitExactVerdict.PURE_PASSTHROUGH -> "PURE PASSTHROUGH"; BitExactVerdict.DSP_ACTIVE -> "STUDIO DSP ACTIVE"; BitExactVerdict.OS_RESAMPLED -> "OS RESAMPLED"; BitExactVerdict.LOSSY_TRANSPORT -> "LOSSY TRANSPORT" }
                        Text("$prefix · ${signalPath.sampleRateHz / 1000} kHz ${signalPath.bitDepthLabel}", color = beamColor, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
                GlassCloseButton("Close Signal Path", controller::closeSignalPath)
            }

            SpaceBetweenRow(Modifier.liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardElevated, accentHighlight = beamColor, showSheen = false).padding(horizontal = 16.dp, vertical = 12.dp)) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Icon(DesktopIcons.Bolt, null, tint = beamColor, modifier = Modifier.size(18.dp))
                    Column {
                        Text("1-Tap Pure Bypass A/B", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
                        Text(if (pure) "Zero lavfi EQ, Spatial, or Warmth processing in path" else "Instant A/B compare against direct unshaped audio bus", color = chrome.textSecondary, fontSize = 11.5.sp)
                    }
                }
                Row(Modifier.clip(PillShape).background(chrome.activeGlassFill).border(0.6.dp, chrome.hairline, PillShape).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SignalAbPill("STUDIO DSP", !pure, chrome.accent) { controller.setPureBypass(false) }
                    SignalAbPill("PURE BYPASS", pure, DesktopColors.Success) { controller.setPureBypass(true) }
                }
            }

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                signalPath.nodes.forEachIndexed { idx, node -> SignalPathNodeRow(idx, node, idx == signalPath.nodes.lastIndex, beamColor, photonPhase) }
            }

            SpaceBetweenRow(Modifier.clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.06f, 0.78f)).border(0.6.dp, chrome.hairline, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 11.dp)) {
                Text(signalPath.verdictReason, color = chrome.textSecondary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
                Box(Modifier.clip(PillShape).background(chrome.accent.copy(alpha = 0.18f)).border(0.6.dp, chrome.accent.copy(alpha = 0.45f), PillShape).clickableHand { controller.closeSignalPath(); controller.navigate(DesktopDestination.EQUALIZER) }.padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text("Open EQ →", color = chrome.accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun SignalAbPill(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) =
    Box(Modifier.clip(PillShape).background(if (active) activeColor else Color.Transparent).clickableHand(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp)) {
        Text(label, color = if (active) Color.Black else LocalDesktopChrome.current.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
    }

@Composable
private fun SignalPathNodeRow(index: Int, node: SignalNode, isLast: Boolean, beamColor: Color, photonPhase: Float) {
    val chrome = LocalDesktopChrome.current
    val statusColor = when (node.status) { SignalNodeStatus.PURE -> DesktopColors.Success; SignalNodeStatus.ENHANCED -> chrome.accent; SignalNodeStatus.PROCESSED -> Color(0xFF60A5FA); SignalNodeStatus.BYPASSED -> chrome.textMuted }
    val kindLabel = when (node.kind) { SignalNodeKind.SOURCE -> "01 SOURCE"; SignalNodeKind.DECODER -> "02 DECODER"; SignalNodeKind.FORMAT -> "03 FORMAT"; SignalNodeKind.DSP -> "04 DSP CHAIN"; SignalNodeKind.OUTPUT -> "05 AUDIO SINK" }
    val isBypassed = node.status == SignalNodeStatus.BYPASSED

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.width(26.dp).height(64.dp)) {
            val cx = size.width / 2f; val cy = size.height / 2f
            if (index > 0) drawLine(beamColor.copy(alpha = 0.34f), Offset(cx, 0f), Offset(cx, cy - 9f), 2.2f, StrokeCap.Round)
            if (!isLast) {
                drawLine(beamColor.copy(alpha = if (isBypassed) 0.22f else 0.36f), Offset(cx, cy + 9f), Offset(cx, size.height), 2.2f, StrokeCap.Round, pathEffect = if (isBypassed) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null)
                val py = (cy + 10f) + (((photonPhase * 5f - index) % 1f + 1f) % 1f) * (size.height - cy - 10f)
                drawCircle(beamColor.copy(alpha = 0.35f), 6f, Offset(cx, py)); drawCircle(Color.White, 2.2f, Offset(cx, py))
            }
            drawCircle(statusColor.copy(alpha = 0.26f), 11f, Offset(cx, cy))
            if (isBypassed) {
                drawCircle(statusColor, 5.5f, Offset(cx, cy), style = Stroke(1.8f))
            } else {
                drawCircle(statusColor, 5.5f, Offset(cx, cy)); drawCircle(Color.White.copy(alpha = 0.9f), 2f, Offset(cx, cy))
            }
        }
        SpaceBetweenRow(Modifier.weight(1f).liquidGlass(RoundedCornerShape(15.dp), tint = if (isBypassed) chrome.cardSurface.copy(alpha = 0.34f) else chrome.cardSurface, accentHighlight = if (node.status == SignalNodeStatus.ENHANCED || node.kind == SignalNodeKind.DSP) statusColor else null, showSheen = false).padding(horizontal = 14.dp, vertical = 10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(kindLabel, color = chrome.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Text(node.status.name, color = statusColor, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold)
                }
                SingleLineText(node.title, if (isBypassed) chrome.textSecondary else chrome.textPrimary, 13.5f, FontWeight.Bold)
                SingleLineText(node.detail, chrome.textSecondary, 11.5f)
            }
            if (node.activeBadges.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                    node.activeBadges.take(3).forEach { badge ->
                        Box(Modifier.clip(PillShape).background(statusColor.copy(alpha = 0.16f)).border(0.5.dp, statusColor.copy(alpha = 0.38f), PillShape).padding(horizontal = 8.dp, vertical = 3.dp)) {
                            Text(badge, color = if (chrome.isDark) Color.White else chrome.textPrimary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

/** Interactive 4-Style Editorial Lyrics Poster Studio modal with live Skia preview and 1-click Save PNG. */
@Composable
fun LyricsPosterStudioModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val scope = rememberCoroutineScope(); val track = state.currentTrack

    GlassModalShell(state.isPosterStudioOpen && track != null, controller::closePosterStudio, 960.dp, scrimAlpha = 0.84f, darkTintAlpha = 0.97f, lightTintAlpha = 0.97f, accentHighlight = chrome.accent, maxHeight = 700.dp) {
        val activeTrack = track ?: return@GlassModalShell
        val lines = state.lyrics.lines
        val activeLineIdx = remember(state.lyrics, state.positionMs, state.settings.lyricsOffsetMs) { controller.activeLyricIndex(state.positionMs).coerceAtLeast(0) }
        var selectedIndices by remember(activeTrack.id, lines.size) {
            val count = min(3, lines.size); val start = activeLineIdx.coerceIn(0, (lines.size - count).coerceAtLeast(0))
            mutableStateOf((start until (start + count)).toList())
        }
        var selectedStyle by remember { mutableStateOf(LyricsPosterStyle.LIQUID_GLASS) }
        var selectedAspect by remember { mutableStateOf(PosterAspect.PORTRAIT_4_5) }
        var includeTranslit by remember(state.transliterationEnabled) { mutableStateOf(state.transliterationEnabled) }

        val request = remember(activeTrack, selectedIndices, lines, state.transliteratedLines, selectedStyle, selectedAspect, includeTranslit) {
            val sorted = selectedIndices.sorted()
            LyricsPosterRequest(activeTrack, sorted.mapNotNull { lines.getOrNull(it)?.text }.ifEmpty { listOf("Sitara, light the dark") }, sorted.map { state.transliteratedLines[it] }, selectedStyle, selectedAspect, includeTranslit)
        }
        val previewBitmap = remember(request) { runCatching { DesktopPosterExporter.renderLyricsPosterPreview(request) }.getOrNull() }

        Row(Modifier.fillMaxWidth().height(648.dp).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.44f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Box(Modifier.aspectRatio(selectedAspect.width.toFloat() / selectedAspect.height.toFloat()).clip(RoundedCornerShape(20.dp)).border(1.dp, chrome.glassSpecularTop, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    if (previewBitmap != null) {
                        Image(previewBitmap, "Lyrics Poster Preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else {
                        Text("Preview unavailable", color = chrome.textSecondary, fontSize = 13.sp)
                    }
                }
            }
            Column(Modifier.weight(0.56f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SpaceBetweenRow {
                    Column {
                        Text("Lyrics Poster Studio", color = chrome.textPrimary, fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                        Text("${selectedAspect.width}×${selectedAspect.height} Hi-DPI Skia PNG · ${selectedStyle.label}", color = chrome.textSecondary, fontSize = 12.sp)
                    }
                    GlassCloseButton("Close Poster Studio", controller::closePosterStudio)
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OverlineLabel("POSTER STYLE")
                    TwoColumnGrid(LyricsPosterStyle.entries, rowSpacing = 8.dp, colSpacing = 8.dp) { style, cellMod ->
                        val active = selectedStyle == style
                        Column(cellMod.liquidGlass(RoundedCornerShape(14.dp), tint = if (active) chrome.activeGlassFill else chrome.cardSurface, accentHighlight = if (active) chrome.accent else null, showSheen = false).clickableHand { selectedStyle = style }.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(style.label, color = if (active) chrome.accent else chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                            Text(style.tagline, color = chrome.textSecondary, fontSize = 10.5.sp, lineHeight = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    PosterAspect.entries.forEach { aspect -> PosterToggleChip("${aspect.label} (${aspect.width}×${aspect.height})", selectedAspect == aspect) { selectedAspect = aspect } }
                    PosterToggleChip(if (includeTranslit) "Aa Romanized On" else "Aa Off", includeTranslit) { includeTranslit = !includeTranslit }
                }
                OverlineLabel("SELECT 1–4 LINES (${selectedIndices.size}/4)")
                Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.cardSurface.copy(alpha = 0.55f)).border(0.6.dp, chrome.hairline, RoundedCornerShape(14.dp)).verticalScroll(rememberScrollState()).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEachIndexed { idx, line ->
                        val picked = idx in selectedIndices
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (picked) chrome.accent.copy(alpha = 0.20f) else Color.Transparent).clickableHand {
                                selectedIndices = when { picked && selectedIndices.size > 1 -> selectedIndices - idx; !picked && selectedIndices.size < 4 -> (selectedIndices + idx).sorted(); !picked -> (selectedIndices.drop(1) + idx).sorted(); else -> selectedIndices }
                            }.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(18.dp).clip(CircleShape).background(if (picked) chrome.accent else chrome.activeGlassFill), contentAlignment = Alignment.Center) {
                                if (picked) Icon(DesktopIcons.Check, null, tint = chrome.onAccent, modifier = Modifier.size(11.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                SingleLineText(line.text, if (picked) chrome.textPrimary else chrome.textSecondary, 12.5f, if (picked) FontWeight.SemiBold else FontWeight.Normal)
                                state.transliteratedLines[idx]?.let { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                }
                SpaceBetweenRow {
                    Text("Saves to ~/Pictures/Sitara/", color = chrome.textMuted, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    StudioPillButton("Save PNG Poster", DesktopIcons.Export, primary = true) {
                        scope.exportPngWithBanner(controller, "Saved poster", "Export failed") {
                            DesktopPosterExporter.savePng(DesktopPosterExporter.renderLyricsPosterPng(request), "${activeTrack.title}-${selectedStyle.name}")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PosterToggleChip(label: String, active: Boolean, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    Box(Modifier.liquidGlass(PillShape, tint = if (active) accent.copy(alpha = 0.24f) else cardSurface, accentHighlight = if (active) accent else null, showSheen = false).clickableHand(onClick = onClick).padding(horizontal = 11.dp, vertical = 6.dp)) {
        Text(label, color = if (active) Color.White else textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
