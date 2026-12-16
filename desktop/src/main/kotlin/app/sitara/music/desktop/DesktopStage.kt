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
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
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
import androidx.compose.ui.text.font.FontStyle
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
import kotlin.math.abs
import kotlin.math.min
import kotlinx.coroutines.delay

private val RTL_SCRIPT = Regex("[\u0590-\u06FF\u0750-\u077F\u08A0-\u08FF]")

@Composable
internal fun TransportCluster(state: DesktopUiState, controller: DesktopController, primary: Color, inactive: Color, active: Color, spacing: Dp, auxIc: Dp, auxTouch: Dp, skipIc: Dp, skipTouch: Dp, playIc: Dp, playTouch: Dp, modifier: Modifier = Modifier) {
    val rep = state.queue.repeatMode != RepeatMode.OFF
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing, Alignment.CenterHorizontally)) {
        BorderlessTransportButton(DesktopIcons.Shuffle, "Shuffle", controller::toggleShuffle, tint = if (state.queue.shuffled) active else inactive, iconSize = auxIc, touchSize = auxTouch, activeDotColor = if (state.queue.shuffled) active else null)
        BorderlessTransportButton(DesktopIcons.Previous, "Previous", controller::previous, tint = primary, iconSize = skipIc, touchSize = skipTouch)
        BorderlessTransportButton(if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, if (state.isPlaying) "Pause" else "Play", controller::togglePlayPause, tint = primary, iconSize = playIc, touchSize = playTouch)
        BorderlessTransportButton(DesktopIcons.Next, "Next", controller::next, tint = primary, iconSize = skipIc, touchSize = skipTouch)
        BorderlessTransportButton(DesktopIcons.Repeat, "Repeat", controller::cycleRepeatMode, tint = if (rep) active else inactive, iconSize = auxIc, touchSize = auxTouch, activeDotColor = if (rep) active else null, badgeText = if (state.queue.repeatMode == RepeatMode.ONE) "1" else null)
    }
}

@Composable
internal fun ScrubberRow(posMs: Long, durMs: Long, onSeek: (Long) -> Unit, dark: Boolean, timeColor: Color, fontSize: Float = 11.5f, spacing: Dp = 10.dp) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(spacing)) {
    Text(formatDuration(posMs), color = timeColor, fontSize = fontSize.sp, style = TabularNumStyle); LiquidGlassScrubber(posMs, durMs, onSeek, Modifier.weight(1f), dark); Text(formatDuration(durMs), color = timeColor, fontSize = fontSize.sp, style = TabularNumStyle)
}

@Composable
fun KaraokeLyricsView(lyrics: Lyrics, transliteratedLines: Map<Int, String>, transliterationEnabled: Boolean, positionMs: Long, offsetMs: Long, accent: Color, isLoading: Boolean, cinemaMode: Boolean, onSeekToLine: (LyricsLine) -> Unit, modifier: Modifier = Modifier) {
    val adjPos = LyricsCursor.offsetPosition(positionMs, offsetMs); val activeIdx = remember(lyrics, adjPos) { LyricsCursor.activeLineIndex(lyrics, adjPos) }
    val chrome = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current; val listState = rememberLazyListState((activeIdx - 1).coerceAtLeast(0))
    var lastScrolled by remember(lyrics) { mutableIntStateOf(activeIdx) }
    LaunchedEffect(activeIdx, lyrics.lines.size) { if (lastScrolled != activeIdx && activeIdx in lyrics.lines.indices) { lastScrolled = activeIdx; (activeIdx - 1).coerceAtLeast(0).let { if (rm) listState.scrollToItem(it) else listState.animateScrollToItem(it) } } }
    if (lyrics.lines.isEmpty()) { Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) { SitaraLogoMark(Modifier.size(34.dp), if (isLoading) accent else accent.copy(alpha = 0.55f), isLoading); Text(if (isLoading) "Searching LRCLIB, KuGou & YouTube Music…" else "No synced lyrics for this track yet", color = if (cinemaMode) Color.White else chrome.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold) } }; return }
    val warm = remember(accent) { lerp(Color(0xFFFFDFB0), accent, 0.35f) }; val base = if (cinemaMode || chrome.isDark) Color.White else chrome.textPrimary
    LazyColumn(state = listState, modifier = modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to if (cinemaMode) Color.Black.copy(alpha = 0.78f) else Color.Transparent, 0.03f to Color.Black, 0.92f to Color.Black, 1f to if (cinemaMode) Color.Black.copy(alpha = 0.78f) else Color.Transparent), blendMode = BlendMode.DstIn) }, contentPadding = PaddingValues(top = if (cinemaMode) 72.dp else 28.dp, bottom = if (cinemaMode) 140.dp else 80.dp, start = if (cinemaMode) 12.dp else 6.dp, end = if (cinemaMode) 12.dp else 6.dp), verticalArrangement = Arrangement.spacedBy(if (cinemaMode) 28.dp else 20.dp)) {
        itemsIndexed(lyrics.lines, key = { idx, line -> "$idx-${line.startMs}" }) { idx, line ->
            val act = lyrics.synced && idx == activeIdx; val bg = line.voice == LyricVoice.BACKGROUND; val rtl = RTL_SCRIPT.containsMatchIn(line.text)
            val align = if (rtl) TextAlign.End else TextAlign.Start; val dist = if (lyrics.synced && activeIdx >= 0) abs(idx - activeIdx) else 0
            val blurDp = if (!cinemaMode || rm || !lyrics.synced || activeIdx < 0) 0.dp else when { act -> 0.dp; dist == 1 -> 0.8.dp; else -> 1.4.dp }
            val alpha = when { !lyrics.synced -> if (bg) 0.74f else 0.90f; act && bg -> 0.88f; act -> 1.0f; bg -> 0.68f; dist == 1 -> 0.78f; else -> 0.72f }
            val (sz, lh) = when { bg && cinemaMode -> 21.sp to 29.sp; bg -> 15.5.sp to 21.sp; cinemaMode && act -> 44.sp to 55.sp; cinemaMode -> 24.sp to 33.sp; act -> 23.sp to 31.sp; else -> 19.sp to 26.sp }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickableHand(enabled = lyrics.synced) { onSeekToLine(line) }.padding(horizontal = if (cinemaMode) 12.dp else 8.dp, vertical = 4.dp).graphicsLayer { val s = if (act) 1.02f else 0.99f; scaleX = s; scaleY = s; transformOrigin = TransformOrigin(if (rtl) 1f else 0f, 0.5f) }, horizontalAlignment = if (rtl) Alignment.End else Alignment.Start) {
                Box(Modifier.fillMaxWidth().clipToBounds()) {
                    val textMod = if (blurDp > 0.dp) Modifier.fillMaxWidth().blur(blurDp, BlurredEdgeTreatment.Unbounded) else Modifier.fillMaxWidth()
                    Text(styledLine(line, act, adjPos, base, alpha), style = TextStyle(fontSize = sz, lineHeight = lh, fontWeight = when { bg -> FontWeight.SemiBold; act -> FontWeight.ExtraBold; else -> FontWeight.Bold }, fontStyle = if (bg) FontStyle.Italic else FontStyle.Normal, letterSpacing = if (act && !bg) (-1.0).sp else (-0.35).sp, textAlign = align, textDirection = TextDirection.Content, shadow = if (cinemaMode && act) Shadow(DesktopColors.StarlightGold.copy(alpha = 0.36f), Offset.Zero, 18f) else null), modifier = textMod)
                }
                line.backgroundText?.takeIf(String::isNotBlank)?.let { LyricSubLine(it, base.copy(alpha = if (act) 0.76f else 0.62f), cinemaMode, align, 4.dp) }
                if (transliterationEnabled) transliteratedLines[idx]?.takeIf(String::isNotBlank)?.let { LyricSubLine(it, warm.copy(alpha = if (act) 0.94f else 0.68f), cinemaMode, align, 6.dp) }
            }
        }
        if (!lyrics.source.isNullOrBlank()) {
            val credit = listOfNotNull(lyrics.source, lyrics.licensor?.takeUnless { l -> l.equals(lyrics.source, ignoreCase = true) || l.contains(lyrics.source!!, ignoreCase = true) }).joinToString(" · ")
            item(key = "lyrics-source-footer") { Text("Lyrics · $credit", color = if (cinemaMode) DesktopColors.StageSecondary.copy(alpha = 0.78f) else chrome.textSecondary, fontSize = 11.5.sp, modifier = Modifier.padding(10.dp)) }
        }
    }
}

private fun styledLine(line: LyricsLine, active: Boolean, adjPos: Long, base: Color, lineAlpha: Float): AnnotatedString {
    if (!active || !line.isWordSynced) return buildAnnotatedString { withStyle(SpanStyle(color = base.copy(alpha = lineAlpha))) { append(line.text) } }
    val s = LyricsCursor.sweep(line, adjPos); val full = line.text; val se = s.sungEnd.coerceIn(0, full.length); val as0 = s.activeStart.coerceIn(se, full.length); val ae = s.activeEnd.coerceIn(as0, full.length); val f = as0 + (ae - as0) * s.activeProgress.coerceIn(0f, 1f)
    return buildAnnotatedString { if (se > 0) withStyle(SpanStyle(color = base)) { append(full.substring(0, se)) }; for (c in as0 until ae) withStyle(SpanStyle(color = lerp(base.copy(alpha = 0.58f), base, (1f - ((c.toFloat() - f + 1.2f) / 3.2f)).coerceIn(0f, 1f)))) { append(full[c]) }; if (ae < full.length) withStyle(SpanStyle(color = base.copy(alpha = 0.58f))) { append(full.substring(ae)) } }
}

@Composable private fun LyricSubLine(text: String, color: Color, cinema: Boolean, align: TextAlign, topGap: Dp) { Spacer(Modifier.height(topGap)); Text(text, color = color, fontSize = if (cinema) 17.sp else 13.5.sp, lineHeight = if (cinema) 23.sp else 19.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textAlign = align, style = TextStyle(textDirection = TextDirection.Content), modifier = Modifier.fillMaxWidth()) }

private enum class CinemaArtMode(val label: String) {
    SLEEVE("Sleeve"),
    FULL_BLEED("Full-Bleed"),
    VINYL("Vinyl"),
}

@Composable
private fun HarmonicRibbonSpectrum(
    spectrum: FloatArray,
    primaryGlow: Color,
    secondaryGlow: Color,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
) = Canvas(modifier) {
    val w = size.width.coerceAtLeast(1f)
    val h = size.height.coerceAtLeast(1f)
    val count = spectrum.size.coerceAtLeast(4)
    val pts = List(count) { i ->
        val raw = if (isPlaying) spectrum[i].coerceIn(0.06f, 1f) else 0.10f
        val x = (i.toFloat() / (count - 1)) * w
        val y = h * (0.90f - raw * 0.72f)
        Offset(x, y)
    }
    val linePath = Path().apply {
        moveTo(pts.first().x, pts.first().y)
        for (i in 0 until pts.lastIndex) {
            val cx = (pts[i].x + pts[i + 1].x) * 0.5f
            cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
        }
    }
    val fillPath = Path().apply {
        addPath(linePath)
        lineTo(w, h)
        lineTo(0f, h)
        close()
    }
    drawPath(
        fillPath,
        Brush.verticalGradient(listOf(primaryGlow.copy(alpha = 0.28f), secondaryGlow.copy(alpha = 0.08f), Color.Transparent)),
    )
    drawPath(
        linePath,
        Brush.horizontalGradient(listOf(primaryGlow.copy(alpha = 0.30f), primaryGlow.copy(alpha = 0.65f), secondaryGlow.copy(alpha = 0.55f), primaryGlow.copy(alpha = 0.30f))),
        style = Stroke(7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        linePath,
        Brush.horizontalGradient(listOf(primaryGlow, DesktopColors.StarlightCream, secondaryGlow, primaryGlow)),
        style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

@Composable
fun FullScreenCinemaStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, autoHideHud: Boolean = true) {
    val chrome = LocalDesktopChrome.current; val track = state.currentTrack; val energy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    var hudTick by remember { mutableIntStateOf(0) }; var hudVis by remember { mutableStateOf(true) }; var moreOpen by remember { mutableStateOf(false) }; var artMode by remember { mutableStateOf(CinemaArtMode.SLEEVE) }
    LaunchedEffect(hudTick, state.isPlaying, state.isCinemaStageOpen, autoHideHud, moreOpen) { hudVis = true; if (autoHideHud && state.isCinemaStageOpen && state.isPlaying && !moreOpen) { delay(5_000L); hudVis = false } }

    FadeScaleVisibility(state.isCinemaStageOpen) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(); hudTick += 1 } } }.onPreviewKeyEvent { hudTick += 1; false }) {
            AtmosphericArtworkMesh(track?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), 1.80f, energy)
            Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 26.dp)) {
                FadeVisibility(hudVis, 200, 420) {
                    SpaceBetweenRow {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            SitaraLogoMark(Modifier.size(24.dp), DesktopColors.StarlightGold); Text("SITARA CINEMA", color = Color.White.copy(alpha = 0.92f), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.2.sp)
                            val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH
                            StagePill(DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath), true, if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold, true, controller::openSignalPath)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            CinemaArtMode.entries.forEach { m -> StagePill(m.label, artMode == m, DesktopColors.StarlightGold, true) { artMode = m } }
                            Spacer(Modifier.width(4.dp))
                            listOf(Triple(DesktopIcons.More, "Cinema Options", moreOpen) to { moreOpen = !moreOpen }, Triple(DesktopIcons.Collapse, "Exit Cinema Stage", false) to { moreOpen = false; controller.setCinemaStageOpen(false) }).forEach { (b, click) -> LiquidGlass(Modifier.size(36.dp).clip(CircleShape).clickableHand(onClick = click), CircleShape, Color(0xFF111318).copy(alpha = if (b.third) 0.86f else 0.56f), accentHighlight = if (b.third) DesktopColors.StarlightGold else null, showSheen = false, contentAlignment = Alignment.Center) { Icon(b.first, b.second, tint = Color.White, modifier = Modifier.size(16.dp)) } }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(52.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(0.45f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Box(Modifier.size(426.dp), contentAlignment = Alignment.Center) {
                            RadialGlowDisc(chrome.stageAccent, 0.36f + energy * 0.20f, Modifier.fillMaxSize())
                            if (artMode == CinemaArtMode.VINYL && track != null) {
                                Box(Modifier.width(412.dp).height(344.dp), contentAlignment = Alignment.CenterEnd) {
                                    Canvas(Modifier.size(316.dp)) {
                                        val vc = Offset(size.width / 2f, size.height / 2f); val vr = size.minDimension * 0.48f
                                        drawCircle(Color(0xFF0A0B10), vr, vc)
                                        for (k in 4..10) drawCircle(Color.White.copy(alpha = 0.08f), vr * (k * 0.09f), vc, style = Stroke(1.2f))
                                        drawCircle(DesktopColors.StarlightGold.copy(alpha = 0.88f), vr * 0.30f, vc)
                                        drawCircle(Color(0xFF090A0D), vr * 0.07f, vc)
                                    }
                                    Box(Modifier.align(Alignment.CenterStart)) {
                                        NowPlayingArtworkCard(track.artwork, 336.dp, 24.dp, state.isPlaying, audioEnergy = energy, pausedScale = 0.96f, coverSeed = track.id)
                                    }
                                }
                            } else if (track != null) {
                                val coverSz = if (artMode == CinemaArtMode.FULL_BLEED) 400.dp else 372.dp
                                val coverRad = if (artMode == CinemaArtMode.FULL_BLEED) 30.dp else 26.dp
                                NowPlayingArtworkCard(track.artwork, coverSz, coverRad, state.isPlaying, audioEnergy = energy, pausedScale = 0.95f, coverSeed = track.id)
                            } else {
                                LiquidGlass(Modifier.size(372.dp), RoundedCornerShape(26.dp), Color(0xFF111318).copy(alpha = 0.65f), contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(72.dp), DesktopColors.StarlightGold) }
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        SpaceBetweenRow(Modifier.widthIn(max = 412.dp)) {
                            Column(Modifier.weight(1f)) { Text(track?.title ?: "Nothing playing", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis); Spacer(Modifier.height(4.dp)); SingleLineText(track?.let { "${it.artist} · ${it.album}" } ?: "Choose any song to begin", DesktopColors.StageSecondary.copy(alpha = 0.88f), 15f, FontWeight.Medium) }
                            track?.let { t -> val liked = t.id in state.likedTrackIds; BorderlessTransportButton(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { controller.toggleLike(t) }, tint = if (liked) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.84f), iconSize = 22.dp, touchSize = 42.dp) }
                        }
                    }
                    Box(Modifier.weight(0.55f).fillMaxHeight().padding(horizontal = 8.dp)) { KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, state.settings.lyricsOffsetMs, DesktopColors.StarlightGold, state.lyricsLoading, true, controller::seekToLyricLine) }
                }
                HarmonicRibbonSpectrum(spectrum, DesktopColors.StarlightGold, chrome.stageAccent, state.isPlaying, Modifier.widthIn(max = 760.dp).fillMaxWidth().height(28.dp).align(Alignment.CenterHorizontally)); Spacer(Modifier.height(10.dp))
                FadeVisibility(hudVis, 220, 420, Modifier.align(Alignment.CenterHorizontally)) {
                    LiquidGlass(Modifier.widthIn(max = 760.dp).fillMaxWidth(), RoundedCornerShape(22.dp), Color(0xFF0E1015).copy(alpha = if (chrome.isPureBlack) 0.94f else 0.72f)) {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, true, Color.White.copy(alpha = 0.78f), 11.5f, 12.dp)
                            SpaceBetweenRow {
                                Row(Modifier.weight(0.28f), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { state.loopRange?.let { StagePill("A-B Loop", true, DesktopColors.StarlightGold, true, controller::clearLoopRange) }; state.mixTransition?.let { StagePill("AutoMix · ${it.blend.fromBpm}→${it.blend.toBpm}", true, chrome.stageAccent, true, controller::openSignalPath) }; state.sleepTimerRemainingSeconds?.let { StagePill("Sleep ${formatCountdown(it)}", true, chrome.stageAccent, true, controller::cancelSleepTimer) } }
                                TransportCluster(state, controller, Color.White, Color.White.copy(alpha = 0.62f), chrome.stageAccent, 18.dp, 16.dp, 34.dp, 24.dp, 40.dp, 34.dp, 50.dp)
                                Row(Modifier.weight(0.28f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) { BorderlessTransportButton(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, "Mute", controller::toggleMute, tint = Color.White.copy(alpha = 0.82f), iconSize = 18.dp, touchSize = 32.dp); LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(96.dp), true, 4.dp, 6.5.dp) }
                            }
                        }
                    }
                }
            }
            if (moreOpen) {
                LiquidGlass(Modifier.align(Alignment.TopEnd).padding(top = 74.dp, end = 48.dp).width(292.dp), RoundedCornerShape(18.dp), Color(0xFF111318).copy(alpha = 0.94f)) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CinemaPopRow("Romanized Lyrics (Aa)") { StagePill(if (state.transliterationEnabled) "ON" else "OFF", state.transliterationEnabled, chrome.stageAccent, true, controller::toggleTransliteration) }
                        CinemaPopRow("Sync") { StagePill("−0.5s", false, chrome.stageAccent, true) { controller.adjustLyricsOffset(-500L) }; StagePill(formatLyricsOffset(state.settings.lyricsOffsetMs), state.settings.lyricsOffsetMs != 0L, chrome.stageAccent, true, controller::resetLyricsOffset); StagePill("+0.5s", false, chrome.stageAccent, true) { controller.adjustLyricsOffset(500L) } }
                        CinemaPopRow("Sing Cut") { listOf(0f to "Off", 0.5f to "50%", 0.85f to "85%").forEach { (v, l) -> StagePill(l, abs(state.settings.vocalCut - v) < 0.08f, DesktopColors.StarlightGold, true) { controller.setVocalCut(v) } } }
                        CinemaPopRow("Loop A-B") { StagePill("A", state.pendingLoopStartMs != null || state.loopRange != null, chrome.stageAccent, true) { controller.setLoopPointA() }; StagePill("B", state.loopRange != null, chrome.stageAccent, true) { controller.setLoopPointB() }; if (state.loopRange != null || state.pendingLoopStartMs != null) StagePill("Clear", false, chrome.stageAccent, true, controller::clearLoopRange) }
                        CinemaPopRow("Share Poster") { StagePill("Export PNG", false, chrome.stageAccent, true) { moreOpen = false; controller.openPosterStudio() } }
                    }
                }
            }
        }
    }
}

@Composable private fun CinemaPopRow(label: String, content: @Composable RowScope.() -> Unit) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Text(label, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f)); content() }

@Composable
private fun StagePill(text: String, active: Boolean, accent: Color, forceDark: Boolean = LocalDesktopChrome.current.isDark, onClick: () -> Unit) = with(LocalDesktopChrome.current) {
    val bg = when { active -> accent.copy(alpha = 0.22f); forceDark -> Color.White.copy(alpha = 0.08f); else -> subtleFill(0.06f, 0.75f) }
    val rim = when { active -> accent.copy(alpha = 0.65f); forceDark -> Color.White.copy(alpha = 0.16f); else -> hairline }
    val fg = when { active && forceDark -> Color.White; active -> accent; forceDark -> Color.White.copy(alpha = 0.84f); else -> textSecondary }
    Box(Modifier.clip(PillShape).background(bg).border(0.5.dp, rim, PillShape).clickableHand(onClick = onClick).padding(horizontal = 10.dp, vertical = 5.dp)) { Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun CommandPaletteOverlay(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val focusRequester = remember { FocusRequester() }; var selIdx by remember(state.commandResults) { mutableIntStateOf(0) }
    GlassModalShell(state.isCommandPaletteOpen, controller::closeCommandPalette, 640.dp, 0.56f, 0.88f, 0.92f, 22.dp, alignment = Alignment.TopCenter, outerModifier = Modifier.padding(top = 86.dp, start = 24.dp, end = 24.dp), cardModifier = Modifier.onPreviewKeyEvent { ev -> if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false; val n = state.commandResults.size; when (ev.key) { Key.Escape -> { controller.closeCommandPalette(); true }; Key.DirectionDown -> { if (n > 0) selIdx = (selIdx + 1) % n; true }; Key.DirectionUp -> { if (n > 0) selIdx = (selIdx - 1 + n) % n; true }; Key.Enter -> { state.commandResults.getOrNull(selIdx)?.let(controller::executeCommand); true }; else -> false } }) {
        LaunchedEffect(state.isCommandPaletteOpen) { if (state.isCommandPaletteOpen) { selIdx = 0; focusRequester.requestFocus() } }
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(DesktopIcons.Search, null, tint = chrome.accent, modifier = Modifier.size(18.dp)); GlassTextInput(state.commandQuery, controller::updateCommandPaletteQuery, "Search songs, albums, artists, palettes, or commands…", Modifier.weight(1f), 15f, FontWeight.Medium, focusRequester); KeycapBadge("ESC") }
            HairlineDivider()
            if (state.commandResults.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { Text("No matching commands or library items", color = chrome.textSecondary, fontSize = 13.5.sp) }
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp), contentPadding = PaddingValues(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    itemsIndexed(state.commandResults, key = { _, item -> item.id }) { idx, e ->
                        val sel = idx == selIdx; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sel) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.executeCommand(e) }.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(Modifier.clip(RoundedCornerShape(6.dp)).background(if (sel) chrome.accent else chrome.activeGlassFill).padding(horizontal = 7.dp, vertical = 3.dp)) { Text(e.category.label.uppercase(), color = if (sel) chrome.onAccent else chrome.textSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.6.sp) }; Column(Modifier.weight(1f)) { SingleLineText(e.title, chrome.textPrimary, 13.5f, FontWeight.SemiBold); SingleLineText(e.subtitle, chrome.textSecondary, 11.5f) }; e.shortcutHint?.let { KeycapBadge(it) } }
                    }
                }
            }
        }
    }
}

@Composable
fun PhotonSignalPathModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val sp = state.signalPath
    val pure = sp.pureBypass || sp.verdict == BitExactVerdict.PURE_PASSTHROUGH; val beam = if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold
    val phase = rememberLoopPhase(2_400, state.isPlaying, 0.4f)
    GlassModalShell(state.isSignalPathOpen, controller::closeSignalPath, 640.dp, 0.84f, 0.96f, 0.97f, accentHighlight = beam) {
        Column(Modifier.fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SpaceBetweenRow {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Box(Modifier.size(36.dp).clip(CircleShape).background(beam.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) { Icon(DesktopIcons.SignalPath, null, tint = beam, modifier = Modifier.size(18.dp)) }; Column { Text("Photon Signal Path", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp); Text("${if (pure) "PURE PASSTHROUGH" else "STUDIO DSP ACTIVE"} · ${sp.sampleRateHz / 1000} kHz ${sp.bitDepthLabel}${sp.camelotKey?.let { " · $it" }.orEmpty()}${sp.nativeEngine?.let { " · $it" }.orEmpty()}", color = beam, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) } }
                GlassCloseButton("Close Signal Path", controller::closeSignalPath)
            }
            SpaceBetweenRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.05f, 0.72f)).padding(horizontal = 14.dp, vertical = 10.dp)) {
                Column(Modifier.weight(1f)) { Text("1-Tap Pure Bypass A/B", color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold); Text(if (sp.pureBypass) "Zero EQ, AutoEQ, Sing, or Crossfeed in chain" else "Instant compare against bit-transparent passthrough", color = chrome.textSecondary, fontSize = 11.5.sp) }
                Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.08f, 0.80f)).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) { listOf(Triple("STUDIO DSP", !sp.pureBypass, DesktopColors.StarlightGold) to false, Triple("PURE BYPASS", sp.pureBypass, DesktopColors.PureEmerald) to true).forEach { (m, target) -> Box(Modifier.clip(PillShape).background(if (m.second) m.third else Color.Transparent).clickableHand { controller.setPureBypass(target) }.padding(horizontal = 11.dp, vertical = 5.dp)) { Text(m.first, color = if (m.second) DesktopColors.Obsidian else chrome.textSecondary, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp) } } }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.05f, 0.72f)).padding(horizontal = 14.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SpaceBetweenRow {
                    Text("LIVE LUFS & HEADROOM METER", color = chrome.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    Text("${String.format(java.util.Locale.US, "%.1f", state.lufsEstimate)} LUFS  ·  +${String.format(java.util.Locale.US, "%.1f", state.headroomDb)} dB headroom", color = beam, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = TabularNumStyle)
                }
                val lufsFill = ((state.lufsEstimate + 28f) / 20f).coerceIn(0.08f, 1f)
                Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                    drawRoundRect(chrome.hairline, Offset.Zero, size, CornerRadius(size.height / 2f))
                    drawRoundRect(
                        Brush.horizontalGradient(listOf(DesktopColors.PureEmerald, DesktopColors.StarlightGold, DesktopColors.CrimsonBright)),
                        Offset.Zero,
                        Size(size.width * lufsFill, size.height),
                        CornerRadius(size.height / 2f),
                    )
                }
            }
            Box(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardElevated, showSheen = false).padding(horizontal = 16.dp, vertical = 8.dp)) {
                Canvas(Modifier.matchParentSize()) { val cx = 11.dp.toPx(); val topY = 28.dp.toPx(); val botY = (size.height - 28.dp.toPx()).coerceAtLeast(topY + 1f); val py = topY + phase * (botY - topY); drawLine(beam.copy(alpha = if (pure) 0.36f else 0.45f), Offset(cx, topY), Offset(cx, botY), 2.2f, StrokeCap.Round, pathEffect = if (pure) PathEffect.dashPathEffect(floatArrayOf(5f, 5f)) else null); drawCircle(beam.copy(alpha = 0.42f), 5f, Offset(cx, py)); drawCircle(Color.White, 2f, Offset(cx, py)) }
                Column(Modifier.fillMaxWidth()) { sp.nodes.forEachIndexed { i, node -> SignalPathNodeRow(node); if (i < sp.nodes.lastIndex) HairlineDivider(Modifier.padding(start = 34.dp)) } }
            }
            SpaceBetweenRow { Text(sp.verdictReason, color = chrome.textSecondary, fontSize = 12.sp, lineHeight = 16.sp, modifier = Modifier.weight(1f).padding(end = 12.dp)); Box(Modifier.clip(PillShape).background(DesktopColors.StarlightGold.copy(alpha = 0.16f)).border(0.5.dp, DesktopColors.StarlightGold.copy(alpha = 0.45f), PillShape).clickableHand { controller.closeSignalPath(); controller.navigate(DesktopDestination.EQUALIZER) }.padding(horizontal = 12.dp, vertical = 6.dp)) { Text("Open DSP →", color = DesktopColors.StarlightGold, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) } }
        }
    }
}

@Composable private fun SignalPathNodeRow(node: SignalNode) {
    val chrome = LocalDesktopChrome.current; val bypass = node.status == SignalNodeStatus.BYPASSED; val statusColor = if (node.status == SignalNodeStatus.PURE || bypass) DesktopColors.PureEmerald else DesktopColors.StarlightGold; val kind = when (node.kind) { SignalNodeKind.SOURCE -> "01 SOURCE"; SignalNodeKind.DECODER -> "02 DECODER"; SignalNodeKind.FORMAT -> "03 FORMAT"; SignalNodeKind.DSP -> "04 DSP"; SignalNodeKind.OUTPUT -> "05 OUTPUT" }
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.width(22.dp).height(48.dp)) { val cx = size.width / 2f; val cy = size.height / 2f; drawCircle(chrome.cardElevated, 7.5f, Offset(cx, cy)); if (bypass) drawCircle(statusColor, 5f, Offset(cx, cy), style = Stroke(1.8f)) else drawCircle(statusColor, 5f, Offset(cx, cy)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Text(kind, color = chrome.textMuted, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold); Text(node.status.name, color = statusColor, fontSize = 9.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold) }; SingleLineText(node.title, if (bypass) chrome.textSecondary else chrome.textPrimary, 13f, FontWeight.Bold); SingleLineText("${node.detail}${if (node.activeBadges.isNotEmpty()) " · ${node.activeBadges.take(3).joinToString(" · ")}" else ""}", chrome.textSecondary, 11.5f) }
    }
}

@Composable
fun LyricsPosterStudioModal(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val scope = rememberCoroutineScope(); val track = state.currentTrack
    GlassModalShell(state.isPosterStudioOpen && track != null, controller::closePosterStudio, 940.dp, 0.84f, 0.96f, 0.97f, accentHighlight = chrome.accent, maxHeight = 680.dp) {
        val activeTrack = track ?: return@GlassModalShell; val lines = state.lyrics.lines; val activeIdx = remember(state.lyrics, state.positionMs, state.settings.lyricsOffsetMs) { controller.activeLyricIndex(state.positionMs).coerceAtLeast(0) }
        var selected by remember(activeTrack.id, lines.size) { val c = min(3, lines.size); val s = activeIdx.coerceIn(0, (lines.size - c).coerceAtLeast(0)); mutableStateOf((s until (s + c)).toList()) }
        var style by remember { mutableStateOf(LyricsPosterStyle.LIQUID_GLASS) }; var aspect by remember { mutableStateOf(PosterAspect.PORTRAIT_4_5) }; var translit by remember(state.transliterationEnabled) { mutableStateOf(state.transliterationEnabled) }
        val request = remember(activeTrack, selected, lines, state.transliteratedLines, style, aspect, translit) { selected.sorted().let { s -> LyricsPosterRequest(activeTrack, s.mapNotNull { lines.getOrNull(it)?.text }.ifEmpty { listOf("Sitara, light the dark") }, s.map { state.transliteratedLines[it] }, style, aspect, translit) } }
        val preview = remember(request) { runCatching { DesktopPosterExporter.renderLyricsPosterPreview(request) }.getOrNull() }
        Row(Modifier.fillMaxWidth().height(632.dp).padding(24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Box(Modifier.weight(0.44f).fillMaxHeight(), contentAlignment = Alignment.Center) { Box(Modifier.aspectRatio(aspect.width.toFloat() / aspect.height.toFloat()).clip(RoundedCornerShape(20.dp)).border(0.8.dp, chrome.glassSpecularTop, RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) { if (preview != null) Image(preview, "Lyrics Poster Preview", contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize()) else Text("Preview unavailable", color = chrome.textSecondary, fontSize = 13.sp) } }
            Column(Modifier.weight(0.56f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SpaceBetweenRow { Column { Text("Lyrics Poster Studio", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp); Text("${aspect.width}×${aspect.height} Hi-DPI Skia PNG · ${style.label}", color = chrome.textSecondary, fontSize = 12.sp) }; GlassCloseButton("Close Poster Studio", controller::closePosterStudio) }
                TwoColumnGrid(LyricsPosterStyle.entries, 8.dp, 8.dp) { s, cellMod -> val act = style == s; Column(cellMod.clip(RoundedCornerShape(12.dp)).background(if (act) chrome.accentSoft else chrome.subtleFill(0.05f, 0.7f)).border(0.6.dp, if (act) chrome.accent.copy(alpha = 0.55f) else chrome.hairline, RoundedCornerShape(12.dp)).clickableHand { style = s }.padding(horizontal = 12.dp, vertical = 9.dp)) { Text(s.label, color = if (act) chrome.accent else chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold); Text(s.tagline, color = chrome.textSecondary, fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { PosterAspect.entries.forEach { a -> StagePill("${a.label} (${a.width}×${a.height})", aspect == a, chrome.accent) { aspect = a } }; StagePill(if (translit) "Aa Romanized On" else "Aa Off", translit, chrome.accent) { translit = !translit } }
                OverlineLabel("SELECT 1–4 LINES (${selected.size}/4)")
                VerticalScrollCol(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.04f, 0.7f)).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent { drawContent(); drawRect(Brush.verticalGradient(0f to Color.Black, 0.86f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn) }.padding(8.dp)) {
                    lines.forEachIndexed { idx, line -> val picked = idx in selected; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (picked) Color.White.copy(alpha = 0.11f) else Color.Transparent).border(0.8.dp, if (picked) DesktopColors.StarlightGold.copy(alpha = 0.55f) else Color.Transparent, RoundedCornerShape(10.dp)).clickableHand { selected = when { picked && selected.size > 1 -> selected - idx; !picked && selected.size < 4 -> (selected + idx).sorted(); !picked -> (selected.drop(1) + idx).sorted(); else -> selected } }.padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Box(Modifier.width(3.dp).height(18.dp).clip(PillShape).background(if (picked) DesktopColors.StarlightGold else Color.Transparent)); Box(Modifier.size(16.dp).clip(CircleShape).background(if (picked) DesktopColors.StarlightGold else chrome.activeGlassFill), contentAlignment = Alignment.Center) { if (picked) Icon(DesktopIcons.Check, null, tint = DesktopColors.Obsidian, modifier = Modifier.size(10.dp)) }; Column(Modifier.weight(1f)) { SingleLineText(line.text, if (picked) chrome.textPrimary else chrome.textSecondary, 12.5f, if (picked) FontWeight.SemiBold else FontWeight.Normal); state.transliteratedLines[idx]?.let { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis) } } } }
                    Spacer(Modifier.height(14.dp))
                }
                SpaceBetweenRow { Text("Saves to ~/Pictures/Sitara/", color = chrome.textMuted, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace); StudioPillButton("Save PNG Poster", DesktopIcons.Export, true) { scope.exportPngWithBanner(controller, "Saved poster", "Export failed") { DesktopPosterExporter.savePng(DesktopPosterExporter.renderLyricsPosterPng(request), "${activeTrack.title}-${style.name}") } } }
            }
        }
    }
}
