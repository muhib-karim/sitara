package app.sitara.music.feature.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.GlassSurface
import app.sitara.music.core.designsystem.Inter
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.LyricStyle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.core.model.LyricsLine
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCursor
import app.sitara.music.source.lyrics.LyricsMatch
import app.sitara.music.source.lyrics.LyricsTransliterator
import app.sitara.music.source.lyrics.TranslationProblem
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.first

private val LineStyle = LyricStyle.copy(textDirection = TextDirection.Content)
private val BackgroundVocalStyle = TextStyle(fontFamily = Inter, fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val BackgroundSubLineStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val PlainStyle = TextStyle(fontFamily = Inter, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content)
private val TransliterationStyle = TextStyle(fontFamily = Inter, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.Medium, fontStyle = FontStyle.Italic, textDirection = TextDirection.Content)
private val TranslationStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textDirection = TextDirection.Content)
private val COMMON_LANGUAGES = listOf("en", "bn", "hi", "ur", "ar", "es", "pt", "fr", "de", "it", "tr", "ru", "id", "ja", "ko", "zh-CN")
private val FADE_EDGE = 44.dp
private const val LINE_CONTENT_TYPE = "lyric"
private const val ACTIVE_UNSUNG_ALPHA = 0.58f
private const val ADJACENT_LINE_ALPHA = 0.38f
private const val MID_LINE_ALPHA = 0.30f
private const val DISTANT_LINE_ALPHA = 0.24f
private const val UNPICKED_LINE_ALPHA = 0.30f

@Composable
fun LyricsPage(
    state: LyricsState, sources: List<String>, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit,
    onRetry: () -> Unit, modifier: Modifier = Modifier, translation: List<String>? = null, selection: IntRange? = null,
    onSelectionChange: (IntRange?) -> Unit = {}, onShare: () -> Unit = {}, offsetMs: Long = 0L, transliteration: List<String?>? = null,
) = when (state) {
    LyricsState.Loading -> LyricsMessage(stringResource(R.string.player_lyrics_loading), contentColor, modifier)
    LyricsState.NotFound -> LyricsMessage(notFoundText(sources), contentColor, modifier) { PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp)) }
    LyricsState.Failed -> LyricsMessage(stringResource(R.string.player_lyrics_failed), contentColor, modifier) { PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp)) }
    is LyricsState.Found -> Box(modifier.fillMaxSize()) {
        val picking = LinePicking(selection, onSelectionChange)
        if (state.lyrics.synced) SyncedLyrics(state.lyrics, transliteration, translation, positionMs, contentColor, onSeek, picking, offsetMs) else PlainLyrics(state.lyrics, transliteration, translation, contentColor, picking)
        if (selection != null) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(stringResource(R.string.player_cancel), { onSelectionChange(null) }, primary = false)
                val count = selection.last - selection.first + 1
                PillButton(pluralStringResource(R.plurals.player_share_lines, count, count), onShare)
            }
        }
    }
}

@Composable
private fun notFoundText(sources: List<String>) = when (sources.size) {
    0 -> stringResource(R.string.player_lyrics_not_found)
    1 -> stringResource(R.string.player_lyrics_not_found_in, sources[0])
    else -> stringResource(R.string.player_lyrics_not_found_in_either, sources.dropLast(1).joinToString(", "), sources.last())
}

@Composable
private fun LyricsMessage(text: String, contentColor: Color, modifier: Modifier, action: @Composable () -> Unit = {}) = Column(modifier.fillMaxSize().padding(32.dp)) {
    Text(text, color = contentColor.copy(alpha = 0.7f))
    action()
}

private class LinePicking(val selection: IntRange?, val onChange: (IntRange?) -> Unit) {
    fun longPress(line: Int) = onChange(line..line)
    fun tap(line: Int): Boolean {
        onChange(extendSelection(selection ?: return false, line))
        return true
    }
}

@Composable
private fun LyricSubLines(line: LyricsLine, transliteration: String?, translation: String?, contentColor: Color, focused: Boolean, textAlign: TextAlign) {
    line.backgroundText?.takeIf { it.isNotBlank() }?.let { bg ->
        Text(if (bg.startsWith("(") && bg.endsWith(")")) bg else "($bg)", style = BackgroundSubLineStyle.copy(textAlign = textAlign), color = contentColor.copy(if (focused) 0.78f else 0.62f), modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    }
    if (!transliteration.isNullOrBlank()) {
        val color = if (focused) lerp(contentColor, MaterialTheme.colorScheme.primary, 0.36f).copy(0.90f) else contentColor.copy(0.72f)
        Text(transliteration, style = TransliterationStyle.copy(textAlign = textAlign), color = color, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
    }
    if (!translation.isNullOrEmpty()) {
        Text(translation, style = TranslationStyle.copy(textAlign = textAlign), color = contentColor.copy(0.76f), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    }
}

internal fun buildKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, accentColor: Color, unsungAlpha: Float = 0.50f): AnnotatedString {
    val len = text.length
    val sungEnd = sweep.sungEnd.coerceIn(0, len)
    val activeStart = sweep.activeStart.coerceIn(sungEnd, len)
    val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val progress = sweep.activeProgress.coerceIn(0f, 1f)
    val activeColor = lerp(accentColor, contentColor, 0.45f + 0.55f * progress).copy(alpha = 0.65f + 0.35f * progress)
    return buildAnnotatedString {
        append(text)
        if (sungEnd > 0) addStyle(SpanStyle(color = contentColor), 0, sungEnd)
        if (activeEnd > activeStart) addStyle(SpanStyle(color = activeColor), activeStart, activeEnd)
        if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(alpha = unsungAlpha)), activeEnd, len)
    }
}

private fun buildFeatheredKaraokeLine(text: String, sweep: KaraokeSweep, contentColor: Color, accentColor: Color, unsungAlpha: Float = ACTIVE_UNSUNG_ALPHA): AnnotatedString {
    val len = text.length
    val sungEnd = sweep.sungEnd.coerceIn(0, len)
    val activeStart = sweep.activeStart.coerceIn(sungEnd, len)
    val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val progress = sweep.activeProgress.coerceIn(0f, 1f)
    val glowColor = lerp(accentColor, Color.White, 0.55f)
    return buildAnnotatedString {
        append(text)
        if (sungEnd > 0) addStyle(SpanStyle(color = contentColor, shadow = Shadow(glowColor.copy(0.44f), Offset.Zero, 18f)), 0, sungEnd)
        if (activeEnd > activeStart) {
            val clusters = graphemeBounds(text.substring(activeStart, activeEnd))
            val count = clusters.size.coerceAtLeast(1)
            clusters.forEachIndexed { idx, (relStart, relEnd) ->
                val raw = ((progress - ((idx + 0.5f) / count - 0.21f)) / 0.42f).coerceIn(0f, 1f)
                val smooth = raw * raw * (3f - 2f * raw)
                val charColor = lerp(contentColor, lerp(accentColor, contentColor, 0.65f), (1f - abs(2f * smooth - 1f)) * 0.40f).copy(alpha = unsungAlpha + (1f - unsungAlpha) * smooth)
                val shadow = if (smooth > 0.25f) Shadow(glowColor.copy(0.44f * smooth), Offset.Zero, 18f) else null
                addStyle(SpanStyle(color = charColor, shadow = shadow), activeStart + relStart, activeStart + relEnd)
            }
        }
        if (activeEnd < len) addStyle(SpanStyle(color = contentColor.copy(alpha = unsungAlpha)), activeEnd, len)
    }
}

private fun graphemeBounds(word: String): List<Pair<Int, Int>> = buildList(word.length) {
    val iter = BreakIterator.getCharacterInstance().apply { setText(word) }
    var start = iter.first()
    var end = iter.next()
    while (end != BreakIterator.DONE) {
        add(start to end)
        start = end
        end = iter.next()
    }
}

internal fun isRightToLeft(text: String): Boolean {
    for (char in text) {
        when (Character.getDirectionality(char)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
        }
    }
    return false
}

@Composable
private fun SourceCredit(source: String?, contentColor: Color) {
    if (source != null) Text(stringResource(R.string.player_lyrics_credit, source), style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.56f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp))
}

@Composable
private fun PlainLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, contentColor: Color, picking: LinePicking) {
    val notSynced = stringResource(R.string.player_lyrics_not_synced)
    val pickLabel = stringResource(R.string.player_pick_for_card)
    LazyColumn(Modifier.fillMaxSize().fadingEdges(), contentPadding = PaddingValues(top = 16.dp, bottom = 220.dp)) {
        item(contentType = "caption") { Text(notSynced, style = MaterialTheme.typography.labelLarge, color = contentColor.copy(0.6f), modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) }
        itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> LINE_CONTENT_TYPE }) { i, line ->
            val align = if (line.voice == LyricVoice.OPPOSITE) TextAlign.End else TextAlign.Unspecified
            val picked = picking.selection == null || i in picking.selection
            Column(
                Modifier.fillMaxWidth().combinedClickable(onClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) picking.longPress(i) }
                    .graphicsLayer { alpha = if (picked) 1f else UNPICKED_LINE_ALPHA }
                    .padding(start = if (line.voice == LyricVoice.OPPOSITE) 48.dp else 24.dp, end = if (line.voice == LyricVoice.OPPOSITE) 24.dp else 28.dp, top = 6.dp, bottom = 6.dp),
            ) {
                val displayText = if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text
                Text(displayText, style = (if (line.voice == LyricVoice.BACKGROUND) BackgroundVocalStyle else PlainStyle).copy(textAlign = align), color = contentColor, modifier = Modifier.fillMaxWidth())
                LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, picked, align)
            }
        }
        item(contentType = "credit") { SourceCredit(lyrics.source, contentColor) }
    }
}

@Composable
private fun SyncedLyrics(lyrics: Lyrics, transliteration: List<String?>?, translation: List<String>?, positionMs: Long, contentColor: Color, onSeek: (Long) -> Unit, picking: LinePicking, offsetMs: Long) {
    val active = LyricsCursor.activeLineIndex(lyrics, LyricsCursor.offsetPosition(positionMs, offsetMs))
    val accentColor = MaterialTheme.colorScheme.primary
    val glowColor = remember(accentColor) { lerp(accentColor, Color.White, 0.55f) }
    val listState = rememberLazyListState()
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val liftPx = remember(density) { with(density) { (-2).dp.toPx() } }
    val pickLabel = stringResource(R.string.player_pick_for_card)
    var following by remember(lyrics) { mutableStateOf(true) }
    LaunchedEffect(listState) { listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false } }
    val isPicking = picking.selection != null
    LaunchedEffect(lyrics, active, reduced, following, isPicking) {
        if (following && !isPicking && active >= 0) {
            val offset = -(snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 } * 0.32f).toInt()
            if (reduced) listState.scrollToItem(active, offset) else listState.animateScrollToItem(active, offset)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().fadingEdges(), state = listState, contentPadding = PaddingValues(top = 16.dp, bottom = maxHeight * 0.62f)) {
            itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> LINE_CONTENT_TYPE }) { i, line ->
                val rtl = isRightToLeft(line.text)
                val opposite = line.voice == LyricVoice.OPPOSITE
                val background = line.voice == LyricVoice.BACKGROUND
                val align = if (opposite) TextAlign.End else TextAlign.Unspecified
                val focused = picking.selection?.contains(i) ?: (i == active)
                val distance = if (isPicking || active < 0) (if (focused) 0 else 2) else abs(i - active)
                val targetAlpha = when {
                    focused -> if (background) 0.88f else 1f
                    isPicking -> UNPICKED_LINE_ALPHA
                    distance == 1 -> ADJACENT_LINE_ALPHA
                    distance == 2 -> MID_LINE_ALPHA
                    else -> DISTANT_LINE_ALPHA
                }
                val focusSpring = SitaraMotion.orReduced<Float>(reduced, spring(0.80f, 360f))
                val scale by animateFloatAsState(if (focused && !background) 1.035f else 1f, focusSpring, label = "lineScale")
                val lift by animateFloatAsState(if (focused && !isPicking && !reduced) liftPx else 0f, focusSpring, label = "lineLift")
                val alpha by animateFloatAsState(targetAlpha, SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.LYRIC_FOCUS_MS)), label = "lineAlpha")
                val pivotX = if (opposite) (if (rtl) 0f else 1f) else (if (rtl) 1f else 0f)
                val glowMod = if (focused && !isPicking && !reduced) {
                    Modifier.drawBehind {
                        drawRect(Brush.radialGradient(listOf(glowColor.copy(0.14f), Color.Transparent), Offset(if (pivotX > 0.5f) size.width * 0.72f else size.width * 0.28f, size.height * 0.5f), size.width * 0.65f))
                    }
                } else {
                    Modifier
                }
                val padStart = when { opposite -> 48.dp; background -> 34.dp; else -> 24.dp }
                val padVert = if (background) 6.dp else 10.dp
                Box(
                    Modifier.fillMaxWidth().then(glowMod)
                        .combinedClickable(role = Role.Button, onLongClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) {
                            if (!picking.tap(i)) onSeek(LyricsCursor.seekPosition(line.startMs, offsetMs))
                        }.semantics { selected = i == active }.padding(start = padStart, end = if (opposite) 24.dp else 28.dp, top = padVert, bottom = padVert)
                        .graphicsLayer { scaleX = scale; scaleY = scale; translationY = lift; this.alpha = alpha; transformOrigin = TransformOrigin(pivotX, 0.5f) },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        val baseStyle = (if (background) BackgroundVocalStyle else LineStyle).copy(
                            textAlign = align, shadow = if (focused && !isPicking) Shadow(glowColor.copy(0.36f), Offset.Zero, 16f) else null,
                        )
                        if (line.isWordSynced && i == active && !isPicking) {
                            Text(buildFeatheredKaraokeLine(line.text, LyricsCursor.sweep(line, positionMs, offsetMs), contentColor, accentColor), style = baseStyle.copy(shadow = null), modifier = Modifier.fillMaxWidth())
                        } else {
                            val displayText = if (background && !line.text.startsWith("(")) "(${line.text})" else line.text
                            Text(displayText, style = baseStyle, color = contentColor, modifier = Modifier.fillMaxWidth())
                        }
                        LyricSubLines(line, transliteration?.getOrNull(i), translation?.getOrNull(i), contentColor, focused, align)
                    }
                }
            }
            item(contentType = "credit") { SourceCredit(lyrics.source, contentColor) }
        }
        if (!following && !isPicking) PillButton(stringResource(R.string.player_back_to_current_line), { following = true }, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
    }
}

private fun Modifier.fadingEdges() = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val fade = FADE_EDGE.toPx()
    val h = size.height.coerceAtLeast(1f)
    drawRect(Brush.verticalGradient(0f to Color.Transparent, (fade / h).coerceIn(0f, 0.5f) to Color.Black), blendMode = BlendMode.DstIn)
    drawRect(Brush.verticalGradient(((size.height - fade) / h).coerceIn(0.5f, 1f) to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
}

@Composable
internal fun LyricsToolbar(state: PlayerUiState, actions: PlayerActions, onShare: () -> Unit, modifier: Modifier = Modifier) {
    val found = state.lyrics as? LyricsState.Found ?: return
    val canTransliterate = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    var picking by rememberSaveable { mutableStateOf(false) }
    val sourceLabel = stringResource(if (found.lyrics.synced) R.string.player_source_synced else R.string.player_source_plain, found.lyrics.source ?: stringResource(R.string.player_source_unknown))
    val sourceChip: @Composable () -> Unit = {
        Row(Modifier.heightIn(min = SitaraSpacing.TouchTarget).tactilePressScale(0.96f).clickable(role = Role.Button) { picking = true }, verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(shape = CircleShape) {
                Text(sourceLabel, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { sourceChip() }
            if (!canTransliterate) LyricsPillToggle(stringResource(R.string.player_translate), state.translation != TranslationState.Off, actions::toggleTranslation)
            GlassIconButton(SitaraIcons.Share, stringResource(R.string.player_share_lyrics), onShare, tint = SitaraColors.StageContent)
        }
        if (canTransliterate) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LyricsPillToggle(stringResource(R.string.player_romanize), state.showTransliteration, actions::toggleTransliteration, Modifier.defaultMinSize(minWidth = SitaraSpacing.TouchTarget).testTag("romanize-toggle"))
                LyricsPillToggle(stringResource(R.string.player_translate), state.translation != TranslationState.Off, actions::toggleTranslation)
            }
        }
        TranslationStatus(state.translation, actions)
    }
    if (picking) {
        SitaraSheet({ picking = false }) { close ->
            LyricsSourceList(state, actions::setLyricsOffset, actions::toggleTransliteration) { id -> close { actions.chooseLyrics(id) } }
        }
    }
}

@Composable
private fun LyricsPillToggle(label: String, on: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) = Row(
    modifier.heightIn(min = SitaraSpacing.TouchTarget).tactilePressScale(0.95f).toggleable(on, role = Role.Switch, onValueChange = { onToggle() }),
    verticalAlignment = Alignment.CenterVertically,
) {
    GlassSurface(shape = CircleShape, tint = if (on) SitaraColors.StageContent else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) SitaraColors.Stage else SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

@Composable
private fun TranslationStatus(translation: TranslationState, actions: PlayerActions) {
    val (language, message, retry) = when (translation) {
        TranslationState.Off -> return
        is TranslationState.Translating -> Triple(translation.language, stringResource(R.string.player_translating_to, languageName(translation.language)), false)
        is TranslationState.Translated -> Triple(
            translation.translation.toLanguage,
            translation.translation.fromLanguage?.let { stringResource(R.string.player_translated_from, languageName(it)) } ?: stringResource(R.string.player_translated),
            false,
        )
        is TranslationState.Failed -> when (translation.problem) {
            TranslationProblem.OFFLINE -> Triple(translation.language, stringResource(R.string.player_translation_offline), true)
            TranslationProblem.DAILY_LIMIT -> Triple(translation.language, stringResource(R.string.player_translation_daily_limit), false)
            TranslationProblem.SAME_LANGUAGE -> Triple(translation.language, stringResource(R.string.player_translation_same_language, languageName(translation.language)), false)
            TranslationProblem.SERVICE -> Triple(translation.language, stringResource(R.string.player_translation_service), true)
        }
    }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val name = languageName(language)
    val changeLanguage = stringResource(R.string.player_translate_into_change, name)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(message, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, modifier = Modifier.weight(1f))
        if (retry) PillButton(stringResource(R.string.player_try_again), actions::retryTranslation, primary = false)
        Row(Modifier.heightIn(min = SitaraSpacing.TouchTarget).clickable(role = Role.Button) { choosing = true }.semantics { contentDescription = changeLanguage }, verticalAlignment = Alignment.CenterVertically) {
            GlassSurface(shape = CircleShape) { Text(name, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageContent, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) }
        }
    }
    if (choosing) SitaraSheet({ choosing = false }) { close -> TranslationLanguages(language) { code -> close { actions.setTranslationLanguage(code) } } }
}

@Composable
fun TranslationLanguages(current: String, onChoose: (language: String) -> Unit) {
    val appLanguage = Locale.getDefault().toLanguageTag().substringBefore('-')
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_translate_into), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        (listOf(appLanguage) + COMMON_LANGUAGES).distinct().forEach { code ->
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(code == current, role = Role.RadioButton) { onChoose(code) }.padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically) {
                Text(languageName(code), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                if (code == current) Icon(SitaraIcons.Check, null, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private fun languageName(code: String) = Locale.forLanguageTag(code).getDisplayLanguage(Locale.getDefault()).replaceFirstChar { it.titlecase(Locale.getDefault()) }

@Composable
fun LyricsSourceList(state: PlayerUiState, onOffsetChange: (offsetMs: Long) -> Unit = {}, onToggleTransliteration: () -> Unit = {}, onChoose: (providerId: String) -> Unit) {
    val found = state.lyrics as? LyricsState.Found ?: return
    val songMs = state.track?.durationMs ?: 0
    val missing = state.lyricsSources.filter { name -> found.matches.none { it.lyrics.source == name } }
    val canTransliterate = remember(found.lyrics) { found.lyrics.lines.any { LyricsTransliterator.hasTransliterableScript(it.text) } }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
        Text(stringResource(R.string.player_lyrics_source), style = MaterialTheme.typography.titleLarge, color = colors.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        found.matches.forEach { match -> SourceRow(match, match.lyrics == found.lyrics, songMs) { onChoose(match.providerId) } }
        if (found.lyrics.synced) {
            val limit = SitaraSettings.MAX_LYRICS_OFFSET_MS
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.player_lyrics_timing), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Text(stringResource(R.string.player_lyrics_timing_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Text(offsetLabel(state.lyricsOffsetMs), style = MaterialTheme.typography.labelLarge, color = colors.primary, modifier = Modifier.testTag("lyrics_offset_value"))
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton(stringResource(R.string.player_lyrics_offset_earlier), { onOffsetChange((state.lyricsOffsetMs - 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_earlier"), primary = false)
                PillButton(stringResource(R.string.player_lyrics_offset_later), { onOffsetChange((state.lyricsOffsetMs + 500).coerceIn(-limit, limit)) }, Modifier.testTag("lyrics_offset_later"), primary = false)
                PillButton(stringResource(R.string.player_reset), { onOffsetChange(0) }, Modifier.testTag("lyrics_offset_reset"), primary = false)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (canTransliterate) {
            Row(Modifier.fillMaxWidth().toggleable(state.showTransliteration, role = Role.Switch, onValueChange = { onToggleTransliteration() }).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.player_transliteration), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
                    Text(stringResource(R.string.player_transliteration_hint), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Switch(state.showTransliteration, null, colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary))
            }
        }
        missing.forEach { Text(stringResource(R.string.player_source_has_none, it), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp)) }
    }
}

internal fun offsetLabel(offsetMs: Long): String =
    if (offsetMs == 0L) String.format(Locale.getDefault(), "0.0 s") else String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1000.0)

@Composable
private fun SourceRow(match: LyricsMatch, selected: Boolean, songMs: Long, onClick: () -> Unit) {
    val lyrics = match.lyrics
    val details = listOfNotNull(
        stringResource(if (lyrics.synced) R.string.player_synced else R.string.player_plain),
        pluralStringResource(R.plurals.player_line_count, lyrics.lines.size, lyrics.lines.size),
        lengthLabel(lyrics.matched?.durationMs, songMs),
    ).joinToString(" · ")
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(Modifier.weight(1f)) {
            Text(listOfNotNull(lyrics.source, lyrics.licensor).joinToString(" · "), style = MaterialTheme.typography.titleMedium, color = colors.onSurface)
            Text(details, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            Text(lyrics.lines.take(2).joinToString("\n") { it.text }, style = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Content), color = colors.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        }
        if (selected) Icon(SitaraIcons.Check, null, tint = colors.primary, modifier = Modifier.size(24.dp)) else Spacer(Modifier.width(24.dp))
    }
}

@Composable
internal fun lengthLabel(matchedMs: Long?, songMs: Long): String? {
    if (matchedMs == null || matchedMs <= 0 || songMs <= 0) return null
    val seconds = (matchedMs - songMs) / 1_000
    return when {
        seconds == 0L -> stringResource(R.string.player_same_length)
        seconds > 0 -> stringResource(R.string.player_seconds_longer, seconds)
        else -> stringResource(R.string.player_seconds_shorter, -seconds)
    }
}
