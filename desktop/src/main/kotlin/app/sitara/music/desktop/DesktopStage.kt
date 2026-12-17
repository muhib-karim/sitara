package app.sitara.music.desktop

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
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
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.delay

private val RTL_SCRIPT = Regex("[\u0590-\u06FF\u0750-\u077F\u08A0-\u08FF]")

@Composable
internal fun TransportCluster(
    state: DesktopUiState,
    controller: DesktopController,
    primary: Color,
    inactive: Color,
    active: Color,
    spacing: Dp,
    auxIc: Dp,
    auxTouch: Dp,
    skipIc: Dp,
    skipTouch: Dp,
    playIc: Dp,
    playTouch: Dp,
    modifier: Modifier = Modifier,
) {
    val strings = LocalDesktopStrings.current
    val rep = state.queue.repeatMode != RepeatMode.OFF
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally)) {
        BorderlessTransportButton(DesktopIcons.Shuffle, strings.shuffle, controller::toggleShuffle, tint = if (state.queue.shuffled) active else inactive, iconSize = auxIc, touchSize = auxTouch, activeDotColor = if (state.queue.shuffled) DesktopColors.StarlightGold else null)
        BorderlessTransportButton(DesktopIcons.Previous, strings.actionPrevious, controller::previous, tint = primary, iconSize = skipIc, touchSize = skipTouch)
        BorderlessTransportButton(if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, if (state.isPlaying) strings.actionPause else strings.actionPlay, controller::togglePlayPause, tint = primary, iconSize = playIc, touchSize = playTouch)
        BorderlessTransportButton(DesktopIcons.Next, strings.actionNext, controller::next, tint = primary, iconSize = skipIc, touchSize = skipTouch)
        BorderlessTransportButton(DesktopIcons.Repeat, strings.actionRepeat, controller::cycleRepeatMode, tint = if (rep) active else inactive, iconSize = auxIc, touchSize = auxTouch, activeDotColor = if (rep) DesktopColors.StarlightGold else null, badgeText = if (state.queue.repeatMode == RepeatMode.ONE) "1" else null)
    }
}

@Composable
internal fun ScrubberRow(
    posMs: Long,
    durMs: Long,
    onSeek: (Long) -> Unit,
    dark: Boolean,
    timeColor: Color,
    fontSize: Float = 11.5f,
    spacing: Dp = 10.dp,
) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
    Text(formatDuration(posMs), color = timeColor, fontSize = fontSize.sp, style = TabularNumStyle)
    LiquidGlassScrubber(posMs, durMs, onSeek, Modifier.weight(1f), dark)
    Text(formatDuration(durMs), color = timeColor, fontSize = fontSize.sp, style = TabularNumStyle)
}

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
    activeFontSizeSp: Float = if (cinemaMode) 38f else 21f,
    inactiveFontSizeSp: Float = if (cinemaMode) 23f else 17.5f,
) {
    val adjPos = LyricsCursor.offsetPosition(positionMs, offsetMs)
    val activeIdx = remember(lyrics, adjPos) { LyricsCursor.activeLineIndex(lyrics, adjPos) }
    val chrome = LocalDesktopChrome.current
    val rm = LocalDesktopReducedMotion.current
    val listState = rememberLazyListState((activeIdx - 1).coerceAtLeast(0))
    var lastScrolled by remember(lyrics) { mutableIntStateOf(activeIdx) }
    LaunchedEffect(activeIdx, lyrics.lines.size) {
        if (lastScrolled != activeIdx && activeIdx in lyrics.lines.indices) {
            lastScrolled = activeIdx
            (activeIdx - 1).coerceAtLeast(0).let { if (rm) listState.scrollToItem(it) else listState.animateScrollToItem(it) }
        }
    }
    if (lyrics.lines.isEmpty()) {
        Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SitaraLogoMark(Modifier.size(32.dp), if (cinemaMode || chrome.isDark) DesktopColors.IvoryPrimary.copy(alpha = if (isLoading) 0.9f else 0.45f) else chrome.textSecondary)
                Text(
                    if (isLoading) "Searching LRCLIB, KuGou & YouTube Music…" else "No synced lyrics for this track yet",
                    color = if (cinemaMode) Color.White else chrome.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        return
    }
    val base = if (cinemaMode || chrome.isDark) Color.White else chrome.textPrimary
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            drawRect(
                Brush.verticalGradient(
                    0f to Color.Transparent,
                    0.05f to Color.Black,
                    0.90f to Color.Black,
                    1f to Color.Transparent,
                ),
                blendMode = BlendMode.DstIn,
            )
        },
        contentPadding = PaddingValues(
            top = if (cinemaMode) 64.dp else 22.dp,
            bottom = if (cinemaMode) 128.dp else 72.dp,
            start = if (cinemaMode) 12.dp else 4.dp,
            end = if (cinemaMode) 12.dp else 4.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(if (cinemaMode) 26.dp else 18.dp),
    ) {
        itemsIndexed(lyrics.lines, key = { idx, line -> "$idx-${line.startMs}" }) { idx, line ->
            val act = lyrics.synced && idx == activeIdx
            val isPast = lyrics.synced && activeIdx >= 0 && idx < activeIdx
            val bg = line.voice == LyricVoice.BACKGROUND
            val rtl = RTL_SCRIPT.containsMatchIn(line.text)
            val align = if (rtl) TextAlign.End else TextAlign.Start
            val alpha = when {
                !lyrics.synced -> if (bg) 0.56f else 0.86f
                act && bg -> 0.88f
                act -> 1.0f
                isPast -> if (bg) 0.34f else 0.42f
                else -> if (bg) 0.40f else 0.48f
            }
            val (sz, lh) = when {
                bg && cinemaMode -> (inactiveFontSizeSp * 0.88f).sp to (inactiveFontSizeSp * 1.24f).sp
                bg -> 15.sp to 20.sp
                act -> activeFontSizeSp.sp to (activeFontSizeSp * 1.25f).sp
                else -> inactiveFontSizeSp.sp to (inactiveFontSizeSp * 1.32f).sp
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .clickableHand(enabled = lyrics.synced) { onSeekToLine(line) }
                    .padding(horizontal = if (cinemaMode) 12.dp else 6.dp, vertical = 4.dp)
                    .graphicsLayer {
                        val s = if (act && cinemaMode) 1.015f else 1.0f
                        scaleX = s
                        scaleY = s
                        transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f)
                    },
                horizontalAlignment = if (rtl) Alignment.End else Alignment.Start,
            ) {
                Box(Modifier.fillMaxWidth().clipToBounds()) {
                    Text(
                        styledLine(line, act, adjPos, base, alpha),
                        style = TextStyle(
                            fontSize = sz,
                            lineHeight = lh,
                            fontWeight = when {
                                bg -> FontWeight.Medium
                                act -> FontWeight.ExtraBold
                                else -> FontWeight.SemiBold
                            },
                            letterSpacing = if (act && !bg) (-0.9).sp else (-0.3).sp,
                            textAlign = align,
                            textDirection = TextDirection.Content,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                val subAlpha = when {
                    act -> 0.68f
                    isPast -> 0.32f
                    else -> 0.36f
                }
                line.backgroundText?.takeIf(String::isNotBlank)?.let {
                    LyricSubLine(it, base.copy(alpha = subAlpha), cinemaMode, align, 4.dp)
                }
                if (transliterationEnabled) {
                    transliteratedLines[idx]?.takeIf(String::isNotBlank)?.let {
                        LyricSubLine(it, base.copy(alpha = subAlpha), cinemaMode, align, 5.dp)
                    }
                }
            }
        }
        if (!lyrics.source.isNullOrBlank()) {
            val credit = listOfNotNull(
                lyrics.source,
                lyrics.licensor?.takeUnless { l -> l.equals(lyrics.source, ignoreCase = true) || l.contains(lyrics.source!!, ignoreCase = true) },
            ).joinToString(" · ")
            item(key = "lyrics-source-footer") {
                Text(
                    "Lyrics · $credit",
                    color = if (cinemaMode) Color.White.copy(alpha = 0.42f) else chrome.textMuted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                )
            }
        }
    }
}

private fun styledLine(line: LyricsLine, active: Boolean, adjPos: Long, base: Color, lineAlpha: Float): AnnotatedString {
    if (!active || !line.isWordSynced) {
        return buildAnnotatedString { withStyle(SpanStyle(color = base.copy(alpha = lineAlpha))) { append(line.text) } }
    }
    val s = LyricsCursor.sweep(line, adjPos)
    val full = line.text
    var as0 = s.activeStart.coerceIn(0, full.length)
    var ae = s.activeEnd.coerceIn(as0, full.length)
    if (ae > as0) {
        while (as0 > 0 && !full[as0 - 1].isWhitespace()) as0--
        if (!full[ae - 1].isWhitespace()) {
            while (ae < full.length && !full[ae].isWhitespace()) ae++
        }
    }
    return buildAnnotatedString {
        if (as0 > 0) withStyle(SpanStyle(color = base)) { append(full.substring(0, as0)) }
        if (ae > as0) {
            val wCol = lerp(base.copy(alpha = 0.54f), base, (0.30f + 0.70f * s.activeProgress).coerceIn(0f, 1f))
            withStyle(SpanStyle(color = wCol)) { append(full.substring(as0, ae)) }
        }
        if (ae < full.length) withStyle(SpanStyle(color = base.copy(alpha = 0.46f))) { append(full.substring(ae)) }
    }
}

@Composable
private fun LyricSubLine(text: String, color: Color, cinema: Boolean, align: TextAlign, topGap: Dp) {
    Spacer(Modifier.height(topGap))
    Text(
        text,
        color = color,
        fontSize = if (cinema) 16.5.sp else 13.sp,
        lineHeight = if (cinema) 22.sp else 18.sp,
        fontWeight = FontWeight.Normal,
        textAlign = align,
        style = TextStyle(textDirection = TextDirection.Content),
        modifier = Modifier.fillMaxWidth(),
    )
}

private enum class CinemaArtMode(val label: String) {
    SLEEVE("Sleeve"),
    FULL_BLEED("Full-Bleed"),
    VINYL("Vinyl"),
}

@Composable
fun FullScreenCinemaStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, autoHideHud: Boolean = true) {
    val chrome = LocalDesktopChrome.current
    val track = state.currentTrack
    val energy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    var hudTick by remember { mutableIntStateOf(0) }
    var hudVis by remember { mutableStateOf(true) }
    var moreOpen by remember { mutableStateOf(false) }
    var artMode by remember { mutableStateOf(CinemaArtMode.SLEEVE) }
    LaunchedEffect(hudTick, state.isPlaying, state.isCinemaStageOpen, autoHideHud, moreOpen) {
        hudVis = true
        if (autoHideHud && state.isCinemaStageOpen && state.isPlaying && !moreOpen) {
            delay(5_000L)
            hudVis = false
        }
    }

    FadeScaleVisibility(state.isCinemaStageOpen) {
        Box(
            Modifier.fillMaxSize()
                .background(DesktopColors.Obsidian)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(); hudTick += 1 } } }
                .onPreviewKeyEvent { hudTick += 1; false },
        ) {
            AtmosphericArtworkMesh(track?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), 1.35f, energy)
            Box(Modifier.fillMaxSize().background(Color(0xFF08080A).copy(alpha = 0.56f)))
            Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp)) {
                FadeVisibility(hudVis, 200, 420) {
                    SpaceBetweenRow {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SitaraLogoMark(Modifier.size(22.dp), DesktopColors.IvoryPrimary)
                            Text("SITARA CINEMA", color = Color.White.copy(alpha = 0.88f), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.0.sp)
                            val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH
                            val dotCol = if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold
                            Row(
                                Modifier.clip(PillShape).clickableHand(onClick = controller::openSignalPath).padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(Modifier.size(5.dp).clip(CircleShape).background(dotCol))
                                Text(
                                    "${state.signalPath.sampleRateHz / 1000} kHz · 32-BIT · ${state.signalPath.compactBadge}",
                                    color = Color.White.copy(alpha = 0.72f),
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                    style = TabularNumStyle,
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CinemaArtMode.entries.forEach { m -> StagePill(m.label, artMode == m, DesktopColors.IvoryPrimary, true) { artMode = m } }
                            Spacer(Modifier.width(4.dp))
                            listOf(
                                Triple(DesktopIcons.More, "Cinema Options", moreOpen) to { moreOpen = !moreOpen },
                                Triple(DesktopIcons.Collapse, "Exit Cinema Stage", false) to { moreOpen = false; controller.setCinemaStageOpen(false) },
                            ).forEach { (b, click) ->
                                Box(
                                    Modifier.size(34.dp).clip(CircleShape)
                                        .background(Color.White.copy(alpha = if (b.third) 0.22f else 0.10f))
                                        .clickableHand(onClick = click),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(b.first, b.second, tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.45f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        val artBoxSize = if (artMode == CinemaArtMode.FULL_BLEED) 388.dp else 360.dp
                        Box(Modifier.width(if (artMode == CinemaArtMode.VINYL) 416.dp else artBoxSize).height(artBoxSize), contentAlignment = Alignment.Center) {
                            if (artMode == CinemaArtMode.VINYL && track != null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
                                    Canvas(Modifier.size(310.dp)) {
                                        val vc = Offset(size.width / 2f, size.height / 2f)
                                        val vr = size.minDimension * 0.48f
                                        drawCircle(Color(0xFF09090C), vr, vc)
                                        for (k in 4..10) drawCircle(Color.White.copy(alpha = 0.08f), vr * (k * 0.09f), vc, style = Stroke(1.2f))
                                        drawCircle(Color(0xFF1F1F26), vr * 0.30f, vc)
                                        drawCircle(Color(0xFF08080A), vr * 0.07f, vc)
                                    }
                                    Box(Modifier.align(Alignment.CenterStart)) {
                                        NowPlayingArtworkCard(track.artwork, 336.dp, 20.dp, state.isPlaying, pausedScale = 0.96f, coverSeed = track.id, shadowElevation = 28.dp)
                                    }
                                }
                            } else if (track != null) {
                                val coverSz = if (artMode == CinemaArtMode.FULL_BLEED) 388.dp else 360.dp
                                val coverRad = if (artMode == CinemaArtMode.FULL_BLEED) 24.dp else 20.dp
                                NowPlayingArtworkCard(track.artwork, coverSz, coverRad, state.isPlaying, pausedScale = 0.96f, coverSeed = track.id, shadowElevation = 28.dp)
                            } else {
                                Box(
                                    Modifier.size(360.dp).shadow(28.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141418)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    SitaraLogoMark(Modifier.size(64.dp), DesktopColors.IvoryPrimary)
                                }
                            }
                        }
                        Spacer(Modifier.height(22.dp))
                        Row(Modifier.width(360.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(track?.title ?: "Nothing playing", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Spacer(Modifier.height(3.dp))
                                SingleLineText(track?.let { "${it.artist} · ${it.album}" } ?: "Choose any song to begin", DesktopColors.StageSecondary.copy(alpha = 0.86f), 14.5f, FontWeight.Medium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                track?.let { t ->
                                    val liked = t.id in state.likedTrackIds
                                    BorderlessTransportButton(
                                        if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
                                        "Like",
                                        { controller.toggleLike(t) },
                                        tint = if (liked) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.78f),
                                        iconSize = 20.dp,
                                        touchSize = 36.dp,
                                    )
                                }
                                BorderlessTransportButton(
                                    DesktopIcons.SignalPath,
                                    "Signal Path",
                                    controller::openSignalPath,
                                    tint = Color.White.copy(alpha = 0.72f),
                                    iconSize = 18.dp,
                                    touchSize = 36.dp,
                                )
                            }
                        }
                    }
                    Box(Modifier.weight(0.55f).fillMaxHeight().padding(horizontal = 8.dp)) {
                        KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, state.settings.lyricsOffsetMs, DesktopColors.IvoryPrimary, state.lyricsLoading, true, controller::seekToLyricLine)
                    }
                }
                Spacer(Modifier.height(14.dp))
                FadeVisibility(hudVis, 220, 420, Modifier.align(Alignment.CenterHorizontally)) {
                    Box(
                        Modifier.widthIn(max = 760.dp).fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color(0xFF0E0E12).copy(alpha = if (chrome.isPureBlack) 0.96f else 0.84f))
                            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, true, Color.White.copy(alpha = 0.72f), 11.5f, 12.dp)
                            SpaceBetweenRow {
                                Row(Modifier.weight(0.28f), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    state.loopRange?.let { StagePill("A-B Loop", true, DesktopColors.IvoryPrimary, true, controller::clearLoopRange) }
                                    state.mixTransition?.let {
                                        Row(Modifier.clickableHand(onClick = controller::openSignalPath), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Box(Modifier.size(5.dp).clip(CircleShape).background(DesktopColors.StarlightGold))
                                            Text("${it.blend.fromBpm}→${it.blend.toBpm}", color = Color.White.copy(alpha = 0.75f), fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                                        }
                                    }
                                    state.sleepTimerRemainingSeconds?.let { StagePill("Sleep ${formatCountdown(it)}", true, DesktopColors.IvoryPrimary, true, controller::cancelSleepTimer) }
                                }
                                TransportCluster(state, controller, Color.White, Color.White.copy(alpha = 0.60f), DesktopColors.IvoryPrimary, 18.dp, 16.dp, 34.dp, 24.dp, 40.dp, 34.dp, 50.dp)
                                Row(Modifier.weight(0.28f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                                    BorderlessTransportButton(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, "Mute", controller::toggleMute, tint = Color.White.copy(alpha = 0.82f), iconSize = 18.dp, touchSize = 32.dp)
                                    LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(96.dp), true, 4.dp, 6.dp)
                                }
                            }
                        }
                    }
                }
            }
            if (moreOpen) {
                Box(
                    Modifier.align(Alignment.TopEnd).padding(top = 74.dp, end = 48.dp).width(292.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF111114).copy(alpha = 0.96f))
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CinemaPopRow("Romanized Lyrics (Aa)") { StagePill(if (state.transliterationEnabled) "ON" else "OFF", state.transliterationEnabled, DesktopColors.IvoryPrimary, true, controller::toggleTransliteration) }
                        CinemaPopRow("Sync") { StagePill("−0.5s", false, DesktopColors.IvoryPrimary, true) { controller.adjustLyricsOffset(-500L) }; StagePill(formatLyricsOffset(state.settings.lyricsOffsetMs), state.settings.lyricsOffsetMs != 0L, DesktopColors.IvoryPrimary, true, controller::resetLyricsOffset); StagePill("+0.5s", false, DesktopColors.IvoryPrimary, true) { controller.adjustLyricsOffset(500L) } }
                        CinemaPopRow("Vocal Cut") { listOf(0f to "Off", 0.5f to "50%", 0.85f to "85%").forEach { (v, l) -> StagePill(l, abs(state.settings.vocalCut - v) < 0.08f, DesktopColors.IvoryPrimary, true) { controller.setVocalCut(v) } } }
                        CinemaPopRow("Loop A-B") { StagePill("A", state.pendingLoopStartMs != null || state.loopRange != null, DesktopColors.IvoryPrimary, true) { controller.setLoopPointA() }; StagePill("B", state.loopRange != null, DesktopColors.IvoryPrimary, true) { controller.setLoopPointB() }; if (state.loopRange != null || state.pendingLoopStartMs != null) StagePill("Clear", false, DesktopColors.IvoryPrimary, true, controller::clearLoopRange) }
                        CinemaPopRow("Share Poster") { StagePill("Export PNG", false, DesktopColors.IvoryPrimary, true) { moreOpen = false; controller.openPosterStudio() } }
                    }
                }
            }
        }
    }
}

@Composable
private fun CinemaPopRow(label: String, content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(label, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
    content()
}

@Composable
private fun StagePill(text: String, active: Boolean, accent: Color, forceDark: Boolean = LocalDesktopChrome.current.isDark, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    val bg = when {
        active && forceDark -> DesktopColors.IvoryPrimary
        active -> primaryControl
        forceDark -> Color.White.copy(alpha = 0.10f)
        else -> subtleFill(0.06f, 0.75f)
    }
    val fg = when {
        active && forceDark -> DesktopColors.Obsidian
        active -> onPrimaryControl
        forceDark -> Color.White.copy(alpha = 0.84f)
        else -> textSecondary
    }
    Box(Modifier.clip(PillShape).background(bg).clickableHand(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp)) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun CommandPaletteOverlay(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current
    val focusRequester = remember { FocusRequester() }
    var selIdx by remember(state.commandResults) { mutableIntStateOf(0) }
    GlassModalShell(
        state.isCommandPaletteOpen,
        controller::closeCommandPalette,
        640.dp,
        0.58f,
        0.96f,
        0.98f,
        16.dp,
        alignment = Alignment.TopCenter,
        outerModifier = Modifier.padding(top = 86.dp, start = 24.dp, end = 24.dp),
        cardModifier = Modifier.onPreviewKeyEvent { ev ->
            if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val n = state.commandResults.size
            when (ev.key) {
                Key.Escape -> { controller.closeCommandPalette(); true }
                Key.DirectionDown -> { if (n > 0) selIdx = (selIdx + 1) % n; true }
                Key.DirectionUp -> { if (n > 0) selIdx = (selIdx - 1 + n) % n; true }
                Key.Enter -> { state.commandResults.getOrNull(selIdx)?.let(controller::executeCommand); true }
                else -> false
            }
        },
    ) {
        LaunchedEffect(state.isCommandPaletteOpen) { if (state.isCommandPaletteOpen) { selIdx = 0; focusRequester.requestFocus() } }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(DesktopIcons.Search, null, tint = chrome.textPrimary, modifier = Modifier.size(18.dp))
                GlassTextInput(state.commandQuery, controller::updateCommandPaletteQuery, "Search songs, albums, artists, palettes, or commands…", Modifier.weight(1f), 15f, FontWeight.Medium, focusRequester)
                KeycapBadge("ESC")
            }
            HairlineDivider()
            if (state.commandResults.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Text("No matching commands or library items", color = chrome.textSecondary, fontSize = 13.5.sp) }
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(state.commandResults, key = { _, item -> item.id }) { idx, e ->
                        val sel = idx == selIdx
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                                .background(if (sel) chrome.activeGlassFill else Color.Transparent)
                                .clickableHand { controller.executeCommand(e) }
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (sel) chrome.primaryControl else chrome.subtleFill(0.08f, 0.7f)).padding(horizontal = 7.dp, vertical = 3.dp)) {
                                Text(e.category.label.uppercase(), color = if (sel) chrome.onPrimaryControl else chrome.textSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp)
                            }
                            Column(Modifier.weight(1f)) {
                                SingleLineText(e.title, chrome.textPrimary, 13.5f, FontWeight.SemiBold)
                                SingleLineText(e.subtitle, chrome.textSecondary, 11.5f)
                            }
                            e.shortcutHint?.let { KeycapBadge(it) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PhotonSignalPathModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current
    val sp = state.signalPath
    val pure = sp.pureBypass || sp.verdict == BitExactVerdict.PURE_PASSTHROUGH
    val beam = if (pure) DesktopColors.PureEmerald else chrome.signalGold
    val phase = rememberLoopPhase(2_400, state.isPlaying, 0.4f)
    GlassModalShell(state.isSignalPathOpen, controller::closeSignalPath, 640.dp, 0.80f, 0.97f, 0.98f, accentHighlight = null) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SpaceBetweenRow {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(36.dp).clip(CircleShape).background(chrome.subtleFill(0.08f, 0.72f)), contentAlignment = Alignment.Center) {
                        Icon(DesktopIcons.SignalPath, null, tint = beam, modifier = Modifier.size(18.dp))
                    }
                    Column {
                        Text("Photon Signal Path", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(beam))
                            Text(
                                "${if (pure) "PURE PASSTHROUGH" else "STUDIO DSP ACTIVE"} · ${sp.sampleRateHz / 1000} kHz ${sp.bitDepthLabel}${sp.camelotKey?.let { " · $it" }.orEmpty()}${sp.nativeEngine?.let { " · $it" }.orEmpty()}",
                                color = chrome.textSecondary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }
                GlassCloseButton("Close Signal Path", controller::closeSignalPath)
            }
            SpaceBetweenRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(chrome.subtleFill(0.05f, 0.72f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Pure Bypass A/B", color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(if (sp.pureBypass) "Zero EQ, AutoEQ, Vocal Cut, or Crossfeed in chain" else "Instant compare against bit-transparent passthrough", color = chrome.textSecondary, fontSize = 11.5.sp)
                }
                Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.08f, 0.80f)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(Triple("STUDIO DSP", !sp.pureBypass, chrome.primaryControl) to false, Triple("PURE BYPASS", sp.pureBypass, chrome.primaryControl) to true).forEach { (m, target) ->
                        Box(Modifier.clip(PillShape).background(if (m.second) m.third else Color.Transparent).clickableHand { controller.setPureBypass(target) }.padding(horizontal = 11.dp, vertical = 5.dp)) {
                            Text(m.first, color = if (m.second) chrome.onPrimaryControl else chrome.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.5.sp)
                        }
                    }
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(chrome.subtleFill(0.05f, 0.72f)).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SpaceBetweenRow {
                    Text("LUFS & HEADROOM", color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp)
                    Text("${String.format(Locale.US, "%.1f", state.lufsEstimate)} LUFS  ·  +${String.format(Locale.US, "%.1f", state.headroomDb)} dB headroom", color = chrome.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, style = TabularNumStyle)
                }
                val lufsFill = ((state.lufsEstimate + 28f) / 20f).coerceIn(0.08f, 1f)
                Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                    drawRoundRect(chrome.structuralHairline, Offset.Zero, size, CornerRadius(size.height / 2f))
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(DesktopColors.PureEmerald, DesktopColors.StarlightGold, DesktopColors.CrimsonBright)),
                        Offset.Zero,
                        Size(size.width * lufsFill, size.height),
                        CornerRadius(size.height / 2f),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.cardElevated).border(1.dp, chrome.structuralHairline, RoundedCornerShape(14.dp)).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Canvas(Modifier.matchParentSize()) {
                    val cx = 11.dp.toPx(); val topY = 28.dp.toPx(); val botY = (size.height - 28.dp.toPx()).coerceAtLeast(topY + 1f); val py = topY + phase * (botY - topY)
                    drawLine(beam.copy(alpha = if (pure) 0.36f else 0.45f), Offset(cx, topY), Offset(cx, botY), 2.0f, StrokeCap.Round, pathEffect = if (pure) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null)
                    drawCircle(beam.copy(alpha = 0.45f), 4.5f, Offset(cx, py))
                    drawCircle(Color.White, 2f, Offset(cx, py))
                }
                Column(Modifier.fillMaxWidth()) {
                    sp.nodes.forEachIndexed { i, node ->
                        SignalPathNodeRow(node)
                        if (i < sp.nodes.lastIndex) HairlineDivider(Modifier.padding(start = 34.dp))
                    }
                }
            }
            SpaceBetweenRow {
                Text(sp.verdictReason, color = chrome.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f).padding(end = 12.dp))
                StudioPillButton("Open DSP", DesktopIcons.Equaliser, true) { controller.closeSignalPath(); controller.navigate(DesktopDestination.EQUALIZER) }
            }
        }
    }
}

@Composable
private fun SignalPathNodeRow(node: SignalNode) {
    val chrome = LocalDesktopChrome.current
    val bypass = node.status == SignalNodeStatus.BYPASSED
    val statusColor = if (node.status == SignalNodeStatus.PURE || bypass) DesktopColors.PureEmerald else chrome.signalGold
    val kind = when (node.kind) {
        SignalNodeKind.SOURCE -> "01 SOURCE"
        SignalNodeKind.DECODER -> "02 DECODER"
        SignalNodeKind.FORMAT -> "03 FORMAT"
        SignalNodeKind.DSP -> "04 DSP"
        SignalNodeKind.OUTPUT -> "05 OUTPUT"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.width(22.dp).height(46.dp)) {
            val cx = size.width / 2f; val cy = size.height / 2f
            drawCircle(chrome.cardElevated, 7f, Offset(cx, cy))
            if (bypass) drawCircle(statusColor, 4.5f, Offset(cx, cy), style = Stroke(1.6f)) else drawCircle(statusColor, 4.5f, Offset(cx, cy))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(kind, color = chrome.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                Text(node.status.name, color = statusColor, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
            SingleLineText(node.title, if (bypass) chrome.textSecondary else chrome.textPrimary, 13f, FontWeight.SemiBold)
            SingleLineText("${node.detail}${if (node.activeBadges.isNotEmpty()) " · ${node.activeBadges.take(3).joinToString(" · ")}" else ""}", chrome.textSecondary, 11.5f)
        }
    }
}

@Composable
fun LyricsPosterStudioModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current
    val scope = rememberCoroutineScope()
    val track = state.currentTrack
    GlassModalShell(state.isPosterStudioOpen && track != null, controller::closePosterStudio, 940.dp, 0.80f, 0.97f, 0.98f, accentHighlight = null, maxHeight = 680.dp) {
        val activeTrack = track ?: return@GlassModalShell
        val lines = state.lyrics.lines
        val activeIdx = remember(state.lyrics, state.positionMs, state.settings.lyricsOffsetMs) { controller.activeLyricIndex(state.positionMs).coerceAtLeast(0) }
        var selected by remember(activeTrack.id, lines.size) { val c = min(3, lines.size); val s = activeIdx.coerceIn(0, (lines.size - c).coerceAtLeast(0)); mutableStateOf((s until (s + c)).toList()) }
        var style by remember { mutableStateOf(LyricsPosterStyle.LIQUID_GLASS) }
        var aspect by remember { mutableStateOf(PosterAspect.PORTRAIT_4_5) }
        var translit by remember(state.transliterationEnabled) { mutableStateOf(state.transliterationEnabled) }
        val request = remember(activeTrack, selected, lines, state.transliteratedLines, style, aspect, translit) {
            selected.sorted().let { s ->
                LyricsPosterRequest(activeTrack, s.mapNotNull { lines.getOrNull(it)?.text }.ifEmpty { listOf("After rain along the river quay") }, s.map { state.transliteratedLines[it] }, style, aspect, translit)
            }
        }
        val preview = remember(request) { runCatching { DesktopPosterExporter.renderLyricsPosterPreview(request) }.getOrNull() }
        Row(Modifier.fillMaxWidth().height(632.dp).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.44f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.aspectRatio(aspect.width.toFloat() / aspect.height.toFloat()).shadow(22.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (preview != null) {
                        Image(preview, "Lyrics Poster Preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                    } else {
                        Text("Preview unavailable", color = chrome.textSecondary, fontSize = 13.sp)
                    }
                }
            }
            Column(Modifier.weight(0.56f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SpaceBetweenRow {
                    Column {
                        Text("Lyrics Poster Studio", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                        Text("${aspect.width}×${aspect.height} Hi-DPI Skia PNG · ${style.label}", color = chrome.textSecondary, fontSize = 12.sp)
                    }
                    GlassCloseButton("Close Poster Studio", controller::closePosterStudio)
                }
                TwoColumnGrid(LyricsPosterStyle.entries, 8.dp, 8.dp) { s, cellMod ->
                    val act = style == s
                    Column(
                        cellMod.clip(RoundedCornerShape(10.dp))
                            .background(if (act) chrome.activeGlassFill else chrome.subtleFill(0.05f, 0.7f))
                            .border(1.dp, if (act) chrome.primaryControl.copy(alpha = 0.55f) else chrome.structuralHairline, RoundedCornerShape(10.dp))
                            .clickableHand { style = s }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                    ) {
                        Text(s.label, color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = if (act) FontWeight.Bold else FontWeight.SemiBold)
                        Text(s.tagline, color = chrome.textSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PosterAspect.entries.forEach { a -> StagePill("${a.label} (${a.width}×${a.height})", aspect == a, chrome.primaryControl) { aspect = a } }
                    StagePill(if (translit) "Aa Romanized On" else "Aa Off", translit, chrome.primaryControl) { translit = !translit }
                }
                OverlineLabel("SELECT 1–4 LINES (${selected.size}/4)")
                VerticalScrollCol(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(chrome.subtleFill(0.04f, 0.7f))
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                        .drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }
                        .padding(8.dp),
                ) {
                    lines.forEachIndexed { idx, line ->
                        val picked = idx in selected
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                .background(if (picked) chrome.activeGlassFill else Color.Transparent)
                                .border(1.dp, if (picked) chrome.primaryControl.copy(alpha = 0.45f) else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickableHand {
                                    selected = when {
                                        picked && selected.size > 1 -> selected - idx
                                        !picked && selected.size < 4 -> (selected + idx).sorted()
                                        !picked -> (selected.drop(1) + idx).sorted()
                                        else -> selected
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.size(16.dp).clip(CircleShape).background(if (picked) chrome.primaryControl else chrome.subtleFill(0.08f, 0.7f)), contentAlignment = Alignment.Center) {
                                if (picked) Icon(DesktopIcons.Check, null, tint = chrome.onPrimaryControl, modifier = Modifier.size(10.dp))
                            }
                            Column(Modifier.weight(1f)) {
                                SingleLineText(line.text, if (picked) chrome.textPrimary else chrome.textSecondary, 12.5f, if (picked) FontWeight.SemiBold else FontWeight.Normal)
                                state.transliteratedLines[idx]?.let { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                }
                SpaceBetweenRow {
                    Text("Saves to ~/Pictures/Sitara/", color = chrome.textMuted, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace)
                    StudioPillButton("Save PNG Poster", DesktopIcons.Export, true) {
                        scope.exportPngWithBanner(controller, "Saved poster", "Export failed") {
                            DesktopPosterExporter.savePng(DesktopPosterExporter.renderLyricsPosterPng(request), "${activeTrack.title}-${style.name}")
                        }
                    }
                }
            }
        }
    }
}
