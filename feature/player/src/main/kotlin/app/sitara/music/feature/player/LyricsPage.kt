package app.sitara.music.feature.player

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.Inter
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.LyricStyle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraSwitch
import app.sitara.music.core.designsystem.animateArtworkColor
import app.sitara.music.core.designsystem.artworkChromaticGlow
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.rememberCoverLook
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.TranslationProblem
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val LineStyle = LyricStyle.copy(textDirection = TextDirection.Content)
private val BgVocalStyle = TextStyle(fontFamily = Inter, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val SubBgStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val PlainStyle = TextStyle(fontFamily = Inter, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content)
private val TranslitStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val TransStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textDirection = TextDirection.Content)
private val COMMON_LANGUAGES = listOf("en", "bn", "hi", "ur", "ar", "es", "pt", "fr", "de", "it", "tr", "ru", "id", "ja", "ko", "zh-CN")
internal const val MAX_CARD_LINES = 5
private val CardDensity = Density(3f, fontScale = 1f)
private val Paper = Color(0xFFF7F4EF)
private val PaperInk = Color(0xFF151515)
private val PaperSecondary = Color(0xFF555555)

@Composable fun LyricsPage(state: LyricsState, sources: List<String>, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit, onRetry: () -> Unit, modifier: Modifier = Modifier, translation: List<String>? = null, selection: IntRange? = null, onSelectionChange: (IntRange?) -> Unit = {}, onShare: () -> Unit = {}, offsetMs: Long = 0L, transliteration: List<String?>? = null) = when (state) {
    LyricsState.Loading -> Column(modifier.fillMaxSize().padding(32.dp)) { Text(stringResource(R.string.player_lyrics_loading), color = contentColor.copy(0.7f)) }
    LyricsState.NotFound, LyricsState.Failed -> Column(modifier.fillMaxSize().padding(32.dp)) { Text(if (state == LyricsState.Failed) stringResource(R.string.player_lyrics_failed) else notFoundText(sources), color = contentColor.copy(0.7f)); PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp)) }
    is LyricsState.Found -> Box(modifier.fillMaxSize()) {
        val picking = LinePicking(selection, onSelectionChange)
        if (state.lyrics.synced) SyncedLyrics(state.lyrics, transliteration, translation, positionMs, contentColor, onSeek, picking, offsetMs) else PlainLyrics(state.lyrics, transliteration, translation, contentColor, picking)
        if (selection != null) Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) { val count = selection.last - selection.first + 1; PillButton(stringResource(R.string.player_cancel), { onSelectionChange(null) }, primary = false); PillButton(pluralStringResource(R.plurals.player_share_lines, count, count), onShare) }
    }
}

@Composable private fun notFoundText(sources: List<String>) = when (sources.size) { 0 -> stringResource(R.string.player_lyrics_not_found); 1 -> stringResource(R.string.player_lyrics_not_found_in, sources[0]); else -> stringResource(R.string.player_lyrics_not_found_in_either, sources.dropLast(1).joinToString(", "), sources.last()) }
private class LinePicking(val selection: IntRange?, val onChange: (IntRange?) -> Unit) { fun longPress(line: Int) = onChange(line..line); fun tap(line: Int): Boolean { onChange(extendSelection(selection ?: return false, line)); return true } }

@Composable private fun LyricSubLines(line: LyricsLine, transliteration: String?, translation: String?, contentColor: Color, focused: Boolean, textAlign: TextAlign) {
    line.backgroundText?.takeIf { it.isNotBlank() }?.let { bg -> Text(if (bg.startsWith("(") && bg.endsWith(")")) bg else "($bg)", style = SubBgStyle.copy(textAlign = textAlign), color = contentColor.copy(if (focused) 0.78f else 0.62f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp)) }
    if (!transliteration.isNullOrBlank()) Text(transliteration, style = TranslitStyle.copy(textAlign = textAlign), color = if (focused) lerp(contentColor, MaterialTheme.colorScheme.primary, 0.36f).copy(0.90f) else contentColor.copy(0.72f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    if (!translation.isNullOrEmpty()) Text(translation, style = TransStyle.copy(textAlign = textAlign), color = contentColor.copy(0.76f), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

internal fun buildKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, accentColor: Color, unsungAlpha: Float = 0.50f): AnnotatedString {
    val len = text.length; val sungEnd = sweep.sungEnd.coerceIn(0, len); val activeStart = sweep.activeStart.coerceIn(sungEnd, len); val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val p = sweep.activeProgress.coerceIn(0f, 1f); val activeColor = lerp(accentColor, contentColor, 0.45f + 0.55f * p).copy(alpha = 0.65f + 0.35f * p)
    return buildAnnotatedString { append(text); if (sungEnd > 0) addStyle(SpanStyle(color = contentColor), 0, sungEnd); if (activeEnd > activeStart) addStyle(SpanStyle(color = activeColor), activeStart, activeEnd); if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(alpha = unsungAlpha)), activeEnd, len) }
}

private fun buildFeatheredKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, accentColor: Color, unsungAlpha: Float = 0.58f): AnnotatedString {
    val len = text.length; val sungEnd = sweep.sungEnd.coerceIn(0, len); val activeStart = sweep.activeStart.coerceIn(sungEnd, len); val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val p = sweep.activeProgress.coerceIn(0f, 1f); val glow = lerp(accentColor, Color.White, 0.58f)
    return buildAnnotatedString {
        append(text); if (sungEnd > 0) addStyle(SpanStyle(color = contentColor, shadow = Shadow(glow.copy(0.56f), Offset.Zero, 22f)), 0, sungEnd)
        if (activeEnd > activeStart) {
            val iter = BreakIterator.getCharacterInstance().apply { setText(text.substring(activeStart, activeEnd)) }
            val clusters = buildList { var s = iter.first(); var e = iter.next(); while (e != BreakIterator.DONE) { add(s to e); s = e; e = iter.next() } }
            val count = clusters.size.coerceAtLeast(1)
            clusters.forEachIndexed { idx, (rs, re) ->
                val raw = ((p - ((idx + 0.5f) / count - 0.21f)) / 0.42f).coerceIn(0f, 1f); val sm = raw * raw * (3f - 2f * raw)
                val cc = lerp(contentColor, lerp(accentColor, contentColor, 0.65f), (1f - abs(2f * sm - 1f)) * 0.42f).copy(alpha = unsungAlpha + (1f - unsungAlpha) * sm)
                addStyle(SpanStyle(color = cc, shadow = if (sm > 0.20f) Shadow(glow.copy(0.62f * sm), Offset.Zero, 24f * sm + 4f) else null), activeStart + rs, activeStart + re)
            }
        }
        if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(alpha = unsungAlpha)), activeEnd, len)
    }
}

internal fun isRightToLeft(text: String): Boolean { for (c in text) when (Character.getDirectionality(c)) { Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true; Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false }; return false }

@Composable private fun PlainLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, contentColor: Color, picking: LinePicking) {
    val notSynced = stringResource(R.string.player_lyrics_not_synced); val pickLabel = stringResource(R.string.player_pick_for_card)
    LazyColumn(Modifier.fillMaxSize().fadingEdges(), contentPadding = PaddingValues(top = 16.dp, bottom = 220.dp)) {
        item(contentType = "caption") { Text(notSynced, style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.6f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> "lyric" }) { i, line ->
            val opp = line.voice == LyricVoice.OPPOSITE; val align = if (opp) TextAlign.End else TextAlign.Unspecified; val picked = picking.selection == null || i in picking.selection
            Column(Modifier.fillMaxWidth().combinedClickable(onClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) picking.longPress(i) }.graphicsLayer { alpha = if (picked) 1f else 0.30f }.padding(start = if (opp) 48.dp else 24.dp, end = if (opp) 24.dp else 28.dp, top = 6.dp, bottom = 6.dp)) {
                Text(if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text, style = (if (line.voice == LyricVoice.BACKGROUND) BgVocalStyle else PlainStyle).copy(textAlign = align), color = contentColor, modifier = Modifier.fillMaxWidth())
                LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, picked, align)
            }
        }
        lyrics.source?.let { src -> item(contentType = "credit") { Text(stringResource(R.string.player_lyrics_credit, src), style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.56f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) } }
    }
}

@Composable private fun SyncedLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit, picking: LinePicking, offsetMs: Long) {
    val active = LyricsCursor.activeLineIndex(lyrics, LyricsCursor.offsetPosition(positionMs, offsetMs)); val accent = MaterialTheme.colorScheme.primary
    val glow = remember(accent) { lerp(accent, Color.White, 0.55f) }; val listState = rememberLazyListState(); val red = LocalReducedMotion.current
    val liftPx = with(LocalDensity.current) { (-2).dp.toPx() }; val pickLabel = stringResource(R.string.player_pick_for_card); var following by remember(lyrics) { mutableStateOf(true) }
    LaunchedEffect(listState) { listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false } }
    val isPicking = picking.selection != null
    LaunchedEffect(lyrics, active, red, following, isPicking) { if (following && !isPicking && active >= 0) { val o = -(snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 } * 0.32f).toInt(); if (red) listState.scrollToItem(active, o) else listState.animateScrollToItem(active, o) } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().fadingEdges(), state = listState, contentPadding = PaddingValues(top = 16.dp, bottom = maxHeight * 0.62f)) {
            itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> "lyric" }) { i, line ->
                val rtl = isRightToLeft(line.text); val opp = line.voice == LyricVoice.OPPOSITE; val bg = line.voice == LyricVoice.BACKGROUND
                val align = if (opp) TextAlign.End else TextAlign.Unspecified; val focused = picking.selection?.contains(i) ?: (i == active)
                val dist = if (isPicking || active < 0) (if (focused) 0 else 2) else abs(i - active)
                val blurDp = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !red && !isPicking) {
                    when {
                        dist == 0 -> 0.dp; dist == 1 -> 0.8.dp; dist == 2 -> 1.5.dp; else -> 2.1.dp
                    }
                } else {
                    0.dp
                }
                val fs = SitaraMotion.orReduced<Float>(red, spring(0.80f, 360f))
                val scale by animateFloatAsState(when { focused && !bg -> 1.04f; !isPicking && !red && dist >= 2 -> 0.96f; else -> 1f }, fs, label = "lineScale")
                val lift by animateFloatAsState(if (focused && !isPicking && !red) liftPx else 0f, fs, label = "lineLift")
                val alpha by animateFloatAsState(when { focused -> if (bg) 0.92f else 1f; isPicking -> 0.48f; dist == 1 -> 0.78f; dist == 2 -> 0.70f; else -> 0.64f }, SitaraMotion.orReduced(red, SitaraMotion.fade(SitaraMotion.LYRIC_FOCUS_MS)), label = "lineAlpha")
                val px = if (opp) (if (rtl) 0f else 1f) else (if (rtl) 1f else 0f)
                val gm = if (focused && !isPicking && !red) Modifier.drawBehind { drawRect(Brush.radialGradient(listOf(glow.copy(0.14f), Color.Transparent), Offset(if (px > 0.5f) size.width * 0.72f else size.width * 0.28f, size.height * 0.5f), size.width * 0.65f)) } else Modifier
                Column(Modifier.fillMaxWidth().then(gm).combinedClickable(role = Role.Button, onLongClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) onSeek(LyricsCursor.seekPosition(line.startMs, offsetMs)) }.semantics { selected = i == active }.padding(start = when { opp -> 48.dp; bg -> 34.dp; else -> 24.dp }, end = if (opp) 24.dp else 28.dp, top = if (bg) 6.dp else 10.dp, bottom = if (bg) 6.dp else 10.dp).graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift; this.alpha = alpha; transformOrigin = TransformOrigin(px, 0.5f) }.then(if (blurDp > 0.dp) Modifier.blur(blurDp) else Modifier)) {
                    val base = (if (bg) BgVocalStyle else LineStyle).copy(textAlign = align, shadow = if (focused && !isPicking) Shadow(glow.copy(0.40f), Offset.Zero, 18f) else null)
                    if (line.isWordSynced && i == active && !isPicking) {
                        Text(buildFeatheredKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs, offsetMs), contentColor, accent), style = base.copy(shadow = null), modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(if (bg && !line.text.startsWith("(")) "(${line.text})" else line.text, style = base, color = contentColor, modifier = Modifier.fillMaxWidth())
                    }
                    LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, focused, align)
                }
            }
            lyrics.source?.let { src -> item(contentType = "credit") { Text(stringResource(R.string.player_lyrics_credit, src), style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.56f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)) } }
        }
        if (!following && !isPicking) PillButton(stringResource(R.string.player_back_to_current_line), { following = true }, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
    }
}

private fun Modifier.fadingEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent(); val fade = 58.dp.toPx(); val h = size.height.coerceAtLeast(1f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, (fade * 0.45f / h).coerceIn(0f, 0.25f) to Color.Black.copy(0.55f), (fade / h).coerceIn(0f, 0.5f) to Color.Black), blendMode = BlendMode.DstIn)
    drawRect(Brush.verticalGradient(((size.height - fade) / h).coerceIn(0.5f, 1f) to Color.Black, ((size.height - fade * 0.45f) / h).coerceIn(0.75f, 1f) to Color.Black.copy(0.55f), 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable internal fun LyricsToolbar(state: PlayerUiState, actions: PlayerActions, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val found = state.lyrics as? LyricsState.Found ?: return; val canTrans = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    var picking by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (canTrans) LyricsPillToggle(stringResource(R.string.player_romanize), state.showTransliteration, actions::toggleTransliteration, Modifier.defaultMinSize(minWidth = SitaraSpacing.TouchTarget).testTag("romanize-toggle"))
            LyricsPillToggle(stringResource(R.string.player_translate), state.translation != TranslationState.Off, actions::toggleTranslation); Spacer(Modifier.weight(1f))
            GlassIconButton(SitaraIcons.Lyrics, stringResource(R.string.player_lyrics_source), { picking = true }, tint = SitaraColors.StageContent)
            GlassIconButton(SitaraIcons.Share, stringResource(R.string.player_share_lyrics), onShare, tint = SitaraColors.StageContent)
        }
        TranslationStatus(state.translation, actions)
    }
    if (picking) SitaraSheet({ picking = false }) { close -> LyricsSourceList(state, actions::setLyricsOffset, actions::toggleTransliteration) { id -> close { actions.chooseLyrics(id) } } }
}

@Composable private fun LyricsPillToggle(label: String, on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) =
    Row(modifier.defaultMinSize(minWidth = SitaraSpacing.TouchTarget, minHeight = SitaraSpacing.TouchTarget).tactilePressScale(0.95f).toggleable(on, role = Role.Switch, onValueChange = { onToggle() }), verticalAlignment = Alignment.CenterVertically) {
        GlassSurface(shape = CircleShape, tint = if (on) SitaraColors.StageContent else MaterialTheme.colorScheme.surfaceContainerHigh) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) SitaraColors.Stage else SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) }
    }

@Composable private fun TranslationStatus(translation: TranslationState, actions: PlayerActions) {
    val (lang, msg, retry) = when (translation) {
        TranslationState.Off -> return
        is TranslationState.Translating -> Triple(translation.language, stringResource(R.string.player_translating_to, languageName(translation.language)), false)
        is TranslationState.Translated -> Triple(translation.translation.toLanguage, translation.translation.fromLanguage?.let { stringResource(R.string.player_translated_from, languageName(it)) } ?: stringResource(R.string.player_translated), false)
        is TranslationState.Failed -> Triple(translation.language, stringResource(when (translation.problem) { TranslationProblem.OFFLINE -> R.string.player_translation_offline; TranslationProblem.DAILY_LIMIT -> R.string.player_translation_daily_limit; TranslationProblem.SAME_LANGUAGE -> R.string.player_translation_same_language; TranslationProblem.SERVICE -> R.string.player_translation_service }, languageName(translation.language)), translation.problem == TranslationProblem.OFFLINE || translation.problem == TranslationProblem.SERVICE)
    }
    var choosing by rememberSaveable { mutableStateOf(false) }; val name = languageName(lang); val chg = stringResource(R.string.player_translate_into_change, name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(msg, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, modifier = Modifier.weight(1f))
        if (retry) PillButton(stringResource(R.string.player_try_again), actions::retryTranslation, primary = false)
        Row(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clickable(role = Role.Button) { choosing = true }.semantics { contentDescription = chg }, verticalAlignment = Alignment.CenterVertically) { GlassSurface(shape = CircleShape) { Text(name, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageContent, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) } }
    }
    if (choosing) SitaraSheet({ choosing = false }) { close -> TranslationLanguages(lang) { c -> close { actions.setTranslationLanguage(c) } } }
}

@Composable fun TranslationLanguages(current: String, onChoose: (language: String) -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_translate_into), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        (listOf(Locale.getDefault().toLanguageTag().substringBefore('-')) + COMMON_LANGUAGES).distinct().forEach { code ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(code == current, role = Role.RadioButton) { onChoose(code) }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) { Text(languageName(code), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); if (code == current) Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary) }
        }
    }

private fun languageName(code: String) = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable fun LyricsSourceList(state: PlayerUiState, onOffsetChange: (offsetMs: Long) -> Unit = {}, onToggleTransliteration: () -> Unit = {}, onChoose: (providerId: String) -> Unit) {
    val found = state.lyrics as? LyricsState.Found ?: return; val songMs = state.track?.durationMs ?: 0; val c = MaterialTheme.colorScheme
    val canTrans = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_lyrics_source), style = MaterialTheme.typography.titleLarge, color = c.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        found.matches.forEach { m -> SourceRow(m, m.lyrics == found.lyrics, songMs) { onChoose(m.providerId) } }
        if (found.lyrics.synced) {
            val limit = SitaraSettings.MAX_LYRICS_OFFSET_MS
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(stringResource(R.string.player_lyrics_timing), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(R.string.player_lyrics_timing_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                Text(offsetLabel(state.lyricsOffsetMs), style = MaterialTheme.typography.labelLarge, color = c.primary, modifier = Modifier.testTag("lyrics_offset_value"))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.player_lyrics_offset_earlier), { onOffsetChange((state.lyricsOffsetMs - 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_earlier"), primary = false)
                PillButton(stringResource(R.string.player_lyrics_offset_later), { onOffsetChange((state.lyricsOffsetMs + 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_later"), primary = false)
                PillButton(stringResource(R.string.player_reset), { onOffsetChange(0) }, Modifier.testTag("lyrics_offset_reset"), primary = false)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (canTrans) {
            Row(Modifier.fillMaxWidth().heightIn(min = SitaraSpacing.TouchTarget).toggleable(state.showTransliteration, role = Role.Switch, onValueChange = { onToggleTransliteration() }).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) { Text(stringResource(R.string.player_transliteration), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(stringResource(R.string.player_transliteration_hint), style = MaterialTheme.typography.bodySmall, color = c.onSurfaceVariant) }
                SitaraSwitch(state.showTransliteration)
            }
        }
        state.lyricsSources.filter { n -> found.matches.none { it.lyrics.source == n } }.forEach { Text(stringResource(R.string.player_source_has_none, it), style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp)) }
    }
}

internal fun offsetLabel(offsetMs: Long): String = if (offsetMs == 0L) String.format(Locale.getDefault(), "0.0 s") else String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1000.0)

@Composable private fun SourceRow(match: LyricsMatch, selected: Boolean, songMs: Long, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val l = match.lyrics; val d = listOfNotNull(stringResource(if (l.synced) R.string.player_synced else R.string.player_plain), pluralStringResource(R.plurals.player_line_count, l.lines.size, l.lines.size), lengthLabel(l.matched?.durationMs, songMs)).joinToString(" · ")
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) { Text(listOfNotNull(l.source, l.licensor).joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = c.onSurface); Text(d, style = MaterialTheme.typography.bodyMedium, color = c.onSurfaceVariant); Text(l.lines.take(2).joinToString("\n") { it.text }, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = c.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp)) }
        if (selected) Icon(SitaraIcons.Check, null, tint = c.primary, modifier = Modifier.size(24.dp)) else Spacer(Modifier.width(24.dp))
    }
}

@Composable internal fun lengthLabel(matchedMs: Long?, songMs: Long): String? { if (matchedMs == null || matchedMs <= 0 || songMs <= 0) return null; val s = (matchedMs - songMs) / 1_000; return when { s == 0L -> stringResource(R.string.player_same_length); s > 0 -> stringResource(R.string.player_seconds_longer, s); else -> stringResource(R.string.player_seconds_shorter, -s) } }

enum class LyricCardAspect(val widthDp: Int, val heightDp: Int, val widthPx: Int, val heightPx: Int) { POST(360, 450, 1080, 1350), STORY(360, 640, 1080, 1920) }
enum class LyricCardStyle(val label: String) { ARTWORK("Artwork"), COLOUR("Colour"), LIGHT("Light"), VINYL("Vinyl") }

internal fun extendSelection(run: IntRange, tapped: Int): IntRange = when {
    tapped > run.last -> maxOf(run.first, tapped - MAX_CARD_LINES + 1)..tapped; tapped < run.first -> tapped..minOf(run.last, tapped + MAX_CARD_LINES - 1)
    run.first == run.last -> run; tapped == run.first -> run.first + 1..run.last; tapped == run.last -> run.first..run.last - 1; else -> run.first..tapped
}

@Composable internal fun LyricShareSheet(lines: List<String>, track: Track, credit: String, initialTransliteration: Boolean = false, onDismiss: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope(); val card = rememberGraphicsLayer(); var style by rememberSaveable { mutableStateOf(LyricCardStyle.ARTWORK) }; var aspect by rememberSaveable { mutableStateOf(LyricCardAspect.POST) }
    val canTrans = remember(lines) { lines.any { LyricsTransliterator.hasTransliterableScript(it) } }; var phonetic by rememberSaveable { mutableStateOf(initialTransliteration && canTrans) }; val translits = remember(lines, phonetic) { if (phonetic) lines.map { LyricsTransliterator.transliterateLine(it) } else null }; val title = stringResource(R.string.player_share_lyrics)
    SitaraSheet(onDismiss) { close ->
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) { Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f)); PillButton(stringResource(R.string.player_share_image), { scope.launch { shareImage(ctx, card.toImageBitmap().asAndroidBitmap(), "sitara-lyrics.png", title); close {} } }) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) { LyricCardStyle.entries.forEach { s -> CardChip(stringResource(when (s) { LyricCardStyle.ARTWORK -> R.string.player_card_style_artwork; LyricCardStyle.COLOUR -> R.string.player_card_style_colour; LyricCardStyle.LIGHT -> R.string.player_card_style_light; LyricCardStyle.VINYL -> R.string.player_card_style_vinyl }), s == style, Role.RadioButton) { style = s } } }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { CardChip(stringResource(R.string.player_card_aspect_post), aspect == LyricCardAspect.POST, Role.RadioButton) { aspect = LyricCardAspect.POST }; CardChip(stringResource(R.string.player_card_aspect_story), aspect == LyricCardAspect.STORY, Role.RadioButton) { aspect = LyricCardAspect.STORY } }
                if (canTrans) CardChip(stringResource(R.string.player_romanize), phonetic, Role.Switch, true) { phonetic = !phonetic }
            }
            Box(Modifier.clip(RoundedCornerShape(SitaraRadius.Artwork)).fittedCard(aspect).drawWithContent { card.record { this@drawWithContent.drawContent() }; drawLayer(card) }) { LyricShareCard(style, lines, track, credit, aspect = aspect, transliterations = translits) }
        }
    }
}

@Composable private fun CardChip(label: String, selected: Boolean, role: Role, accent: Boolean = false, onClick: () -> Unit) = MaterialTheme.colorScheme.let { c ->
    val act = if (role == Role.Switch) Modifier.toggleable(selected, role = role) { onClick() } else Modifier.selectable(selected, role = Role.RadioButton, onClick = onClick)
    Box(Modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).tactilePressScale(0.95f).clip(CircleShape).background(when { selected && accent -> c.primary; selected -> c.onSurface; else -> c.surfaceContainerHigh }).then(act).padding(horizontal = 14.dp, vertical = 12.dp), Alignment.Center) { Text(label, style = MaterialTheme.typography.labelLarge, color = when { selected && accent -> c.onPrimary; selected -> c.surface; else -> c.onSurface }, maxLines = 1) }
}

private fun Modifier.fittedCard(aspect: LyricCardAspect) = layout { m, c -> val p = m.measure(Constraints.fixed(aspect.widthPx, aspect.heightPx)); val s = c.maxWidth / aspect.widthPx.toFloat(); layout(c.maxWidth, (aspect.heightPx * s).roundToInt()) { p.placeWithLayer(0, 0) { scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0f, 0f) } } }

@Composable fun LyricShareCard(style: LyricCardStyle, lines: List<String>, track: Track, credit: String, modifier: Modifier = Modifier, aspect: LyricCardAspect = LyricCardAspect.POST, transliterations: List<String?>? = null) {
    val theme = rememberArtworkTheme(track.artwork); val accent = Color(theme.accent); val backdrop = Color(theme.backdropTop)
    val (ink, secondary) = when (style) { LyricCardStyle.ARTWORK, LyricCardStyle.VINYL -> SitaraColors.StageContent to SitaraColors.StageSecondary; LyricCardStyle.COLOUR -> Color(theme.onAccent) to Color(theme.onAccent).copy(0.80f); LyricCardStyle.LIGHT -> PaperInk to PaperSecondary }
    val lyricSize = when { lines.sumOf { it.length } <= 60 -> if (aspect == LyricCardAspect.STORY) 31.sp else 29.sp; lines.sumOf { it.length } <= 140 -> 24.sp; else -> 20.sp }
    val lyricStyle = TextStyle(fontFamily = InterDisplay, fontWeight = FontWeight.ExtraBold, fontSize = lyricSize, lineHeight = lyricSize * 1.2f, letterSpacing = (-0.4).sp, textDirection = TextDirection.Content)
    val phoneStyle = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, fontSize = 14.sp, lineHeight = 19.sp, textDirection = TextDirection.Content)
    val desc = stringResource(R.string.player_lyric_card_description, lines.joinToString(" / "), track.title, track.artist, credit)
    CompositionLocalProvider(LocalDensity provides CardDensity, LocalArtworkWash provides true) {
        Box(modifier.size(aspect.widthDp.dp, aspect.heightDp.dp).testTag("lyric-share-card").clearAndSetSemantics { contentDescription = desc }) {
            when (style) {
                LyricCardStyle.ARTWORK -> { ArtworkBackdrop(track.artwork, Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().padding(14.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(0.07f)).border(0.75.dp, Brush.verticalGradient(0f to Color.White.copy(0.34f), 0.5f to Color.White.copy(0.08f), 1f to Color.White.copy(0.22f)), RoundedCornerShape(22.dp))) }
                LyricCardStyle.COLOUR -> Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(lerp(accent, Color.White, 0.14f), accent, lerp(accent, backdrop, 0.42f))))) { Canvas(Modifier.fillMaxSize()) { drawCircle(Brush.radialGradient(listOf(Color.White.copy(0.24f), Color.Transparent), Offset(size.width * 0.16f, size.height * 0.14f), size.maxDimension * 0.55f)); drawCircle(Brush.radialGradient(listOf(backdrop.copy(0.36f), Color.Transparent), Offset(size.width * 0.88f, size.height * 0.84f), size.maxDimension * 0.62f)) } }
                LyricCardStyle.LIGHT -> Box(Modifier.fillMaxSize().background(Paper)) { Box(Modifier.fillMaxSize().padding(14.dp).border(0.75.dp, PaperInk.copy(0.12f), RoundedCornerShape(18.dp))) }
                LyricCardStyle.VINYL -> Box(Modifier.fillMaxSize().background(Color(0xFF0A0A0E))) { Canvas(Modifier.fillMaxSize()) { drawRect(Brush.radialGradient(listOf(accent.copy(0.28f), accent.copy(0.08f), Color.Transparent), Offset(size.width * 0.5f, size.height * 0.24f), size.maxDimension * 0.68f)) } }
            }
            Column(Modifier.fillMaxSize().padding(28.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (style == LyricCardStyle.VINYL) {
                        Box(Modifier.width(100.dp).height(70.dp), Alignment.CenterStart) {
                            Canvas(Modifier.size(66.dp).offset(x = 30.dp)) { val r = size.minDimension / 2f; val c = Offset(r, r); drawCircle(Color(0xFF0E0E11), r, c); drawCircle(Color.White.copy(0.14f), r, c, style = Stroke(1.dp.toPx())); listOf(0.84f, 0.72f, 0.60f, 0.48f).forEach { drawCircle(Color.White.copy(0.08f), r * it, c, style = Stroke(0.75.dp.toPx())) }; drawCircle(accent, r * 0.34f, c); drawCircle(Color(0xFF0E0E11), r * 0.10f, c) }
                            ArtworkImage(track.artwork, Modifier.size(68.dp).border(0.75.dp, Color.White.copy(0.28f), RoundedCornerShape(8.dp)), cornerRadius = 8.dp)
                        }
                    } else {
                        ArtworkImage(track.artwork, Modifier.size(50.dp).border(0.75.dp, Color.White.copy(if (style == LyricCardStyle.LIGHT) 0f else 0.28f), RoundedCornerShape(10.dp)), cornerRadius = 10.dp)
                    }
                    Column(Modifier.padding(start = 12.dp)) { Text(track.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                if (style == LyricCardStyle.LIGHT) Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(PaperInk.copy(0.10f)))
                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { lines.forEachIndexed { idx, t -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text(t, style = lyricStyle, color = ink, modifier = Modifier.fillMaxWidth()); transliterations?.getOrNull(idx)?.takeIf { it.isNotBlank() }?.let { Text(it, style = phoneStyle, color = secondary, modifier = Modifier.fillMaxWidth()) } } } }
                Spacer(Modifier.weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically) { Text(credit, style = MaterialTheme.typography.labelMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)); Icon(if (style == LyricCardStyle.VINYL) SitaraIcons.Vinyl else SitaraIcons.Star, null, tint = if (style == LyricCardStyle.VINYL) accent else ink, modifier = Modifier.padding(start = 12.dp).size(14.dp)); Text("Sitara", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(start = 4.dp)) }
            }
        }
    }
}

@Composable internal fun CinemaStage(state: PlayerUiState, actions: PlayerActions, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.track ?: return; val red = LocalReducedMotion.current; val look = rememberCoverLook(track.artwork); val theme = rememberArtworkTheme(track.artwork, look = look); val accent = animateArtworkColor(theme.accent, "cinema accent")
    var hud by remember { mutableStateOf(true) }; var nonce by remember { mutableIntStateOf(0) }
    LaunchedEffect(hud, nonce, state.isPlaying, red) { if (hud && state.isPlaying && !red) { delay(5_000L); hud = false } }; BackHandler(onBack = onClose)
    val found = (state.lyrics as? LyricsState.Found)?.lyrics?.takeIf { it.synced && it.lines.isNotEmpty() }; val lines = found?.lines
    val activeIdx = remember(found, state.positionMs, state.lyricsOffsetMs) { if (found != null) LyricsCursor.activeLineIndex(found, LyricsCursor.offsetPosition(state.positionMs, state.lyricsOffsetMs)).coerceAtLeast(0) else -1 }
    val scale by animateFloatAsState(if (state.isPlaying) 1f else 0.93f, SitaraMotion.orReduced(red, spring(0.74f, 260f)), label = "cinemaScale"); val hudFade = SitaraMotion.orReduced(red, SitaraMotion.fade<Float>())
    Box(modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { hud = !hud; nonce++ } }.testTag("cinema-stage")) {
        ArtworkBackdrop(track.artwork, Modifier.fillMaxSize(), look, theme, ambientCanvas = true, isPlaying = state.isPlaying)
        BoxWithConstraints(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 28.dp, vertical = 24.dp)) {
            val w = maxWidth; val h = maxHeight
            if (w > h) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(36.dp)) {
                    Column(Modifier.weight(0.45f), horizontalAlignment = Alignment.CenterHorizontally) { CinemaSleeve(track, minOf(h * 0.64f, w * 0.36f, 340.dp), scale, accent, true) }
                    Box(Modifier.weight(0.55f).fillMaxSize(), Alignment.CenterStart) { if (lines != null && activeIdx >= 0) CinemaLyricsShowcase(lines, activeIdx, state.positionMs, state.lyricsOffsetMs, accent, false) else track.album.ifBlank { track.artist }.takeIf { it.isNotBlank() }?.let { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Box(Modifier.size(32.dp, 3.dp).clip(CircleShape).background(accent)); Text(it, style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White.copy(0.72f), maxLines = 2, overflow = TextOverflow.Ellipsis) } } }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Spacer(Modifier.weight(0.6f)); CinemaSleeve(track, minOf(w * 0.72f, h * 0.36f, 300.dp), scale, accent, false); Spacer(Modifier.height(28.dp))
                    if (lines != null && activeIdx >= 0) CinemaLyricsShowcase(lines, activeIdx, state.positionMs, state.lyricsOffsetMs, accent, true); Spacer(Modifier.weight(1f))
                }
            }
        }
        AnimatedVisibility(hud, Modifier.align(Alignment.TopCenter).statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) { GlassSurface(shape = CircleShape, tint = Color.Black.copy(0.34f)) { Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Icon(SitaraIcons.Cinema, null, tint = accent, modifier = Modifier.size(16.dp)); Text(stringResource(R.string.player_cinema_stage), style = MaterialTheme.typography.labelLarge, color = Color.White) } }; GlassIconButton(SitaraIcons.Close, stringResource(R.string.player_cinema_exit), onClose, tint = Color.White) }
        }
        AnimatedVisibility(hud, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp), fadeIn(hudFade), fadeOut(hudFade)) {
            GlassSurface(Modifier.widthIn(max = 320.dp).fillMaxWidth(), shape = CircleShape, tint = Color.Black.copy(0.38f)) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ nonce++; actions.previous() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Previous, stringResource(R.string.player_previous_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                        val tl = stringResource(if (state.isPlaying) R.string.player_pause else R.string.player_play)
                        Box(Modifier.size(56.dp).tactilePressScale(0.86f).clip(CircleShape).clickable(role = Role.Button) { nonce++; actions.togglePlay() }.semantics { contentDescription = tl }, Alignment.Center) { Icon(if (state.isPlaying) SitaraIcons.Pause else SitaraIcons.Play, null, tint = Color.White, modifier = Modifier.size(34.dp)) }
                        IconButton({ nonce++; actions.next() }, Modifier.size(52.dp).tactilePressScale(0.86f)) { Icon(SitaraIcons.Next, stringResource(R.string.player_next_track), tint = Color.White, modifier = Modifier.size(28.dp)) }
                    }
                    val f = if (state.durationMs > 0) (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
                    Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(0.20f))) { Box(Modifier.fillMaxWidth(f).height(3.dp).clip(CircleShape).background(Color.White.copy(0.92f))) }
                }
            }
        }
    }
}

@Composable private fun CinemaSleeve(track: Track, size: Dp, playScale: Float, accent: Color, landscape: Boolean) {
    ArtworkImage(track.artwork, Modifier.size(size).graphicsLayer { scaleX = playScale; scaleY = playScale }.artworkChromaticGlow(accent, SitaraRadius.Artwork, 0.56f), cornerRadius = SitaraRadius.Artwork)
    Spacer(Modifier.height(if (landscape) 18.dp else 20.dp)); Text(track.title, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = Color.White, maxLines = if (landscape) 1 else 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    Text(track.artist, style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

@Composable private fun CinemaLyricsShowcase(lines: List<LyricsLine>, activeIndex: Int, positionMs: Long, offsetMs: Long, accent: Color, centered: Boolean) {
    val red = LocalReducedMotion.current; val cur = lines.getOrNull(activeIndex) ?: return; val glow = lerp(accent, Color.White, 0.55f)
    AnimatedContent(activeIndex, transitionSpec = { if (red) SitaraMotion.orReduced<Float>(true, SitaraMotion.fade()).let { fadeIn(it) togetherWith fadeOut(it) } else (fadeIn(SitaraMotion.fade(260)) + slideInVertically { it / 5 }) togetherWith (fadeOut(SitaraMotion.fade(200)) + slideOutVertically { -it / 6 }) }, label = "cinemaLyric") { idx ->
        val l = lines.getOrNull(idx) ?: cur; val align = when { centered -> TextAlign.Center; l.voice == LyricVoice.OPPOSITE -> TextAlign.End; else -> TextAlign.Start }
        val actStyle = MaterialTheme.typography.headlineLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 30.sp else 36.sp, lineHeight = if (centered) 36.sp else 44.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp, textDirection = TextDirection.Content, textAlign = align, shadow = Shadow(glow.copy(0.48f), Offset.Zero, 22f))
        val flank = MaterialTheme.typography.titleLarge.copy(fontFamily = InterDisplay, fontSize = if (centered) 19.sp else 22.sp, lineHeight = if (centered) 25.sp else 28.sp, fontWeight = FontWeight.Bold, textDirection = TextDirection.Content, textAlign = align)
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start) {
            if (!centered) lines.getOrNull(activeIndex - 1)?.let { Text(it.text, style = flank, color = Color.White.copy(0.30f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()) }
            if (l.isWordSynced) Text(buildKaraokeLine(l.text, LyricsCursor.sweep(l, positionMs, offsetMs), Color.White, accent, 0.58f), style = actStyle, modifier = Modifier.fillMaxWidth()) else Text(if (l.voice == LyricVoice.BACKGROUND && !l.text.startsWith("(")) "(${l.text})" else l.text, style = if (l.voice == LyricVoice.BACKGROUND) actStyle.copy(fontStyle = FontStyle.Italic, fontSize = 26.sp) else actStyle, color = Color.White, modifier = Modifier.fillMaxWidth())
            if (!l.backgroundText.isNullOrBlank()) Text("(${l.backgroundText})", style = flank.copy(fontStyle = FontStyle.Italic, fontWeight = FontWeight.Medium), color = Color.White.copy(0.68f), modifier = Modifier.fillMaxWidth())
            lines.getOrNull(activeIndex + 1)?.let { Text(it.text, style = flank, color = Color.White.copy(0.34f), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth()) }
        }
    }
}
