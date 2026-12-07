package app.sitara.music.feature.player

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.Inter
import app.sitara.music.core.designsystem.LocalReducedMotion
import app.sitara.music.core.designsystem.LyricStyle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraMotion
import app.sitara.music.core.model.LyricVoice
import app.sitara.music.core.model.Lyrics
import app.sitara.music.source.lyrics.KaraokeSweep
import app.sitara.music.source.lyrics.LyricsCursor
import java.text.BreakIterator
import kotlin.math.abs
import kotlinx.coroutines.flow.first

// Text follows the app's layout direction unless told to read it from the text: a right-to-left line must start at the right.
private val LineStyle = LyricStyle.copy(textDirection = TextDirection.Content)
private val BackgroundVocalStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 20.sp,
    lineHeight = 26.sp,
    fontWeight = FontWeight.SemiBold,
    fontStyle = FontStyle.Italic,
    textDirection = TextDirection.Content,
)
private val BackgroundSubLineStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 17.sp,
    lineHeight = 23.sp,
    fontWeight = FontWeight.Medium,
    fontStyle = FontStyle.Italic,
    textDirection = TextDirection.Content,
)
private val PlainStyle = TextStyle(fontFamily = Inter, fontSize = 22.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, textDirection = TextDirection.Content)
private val TransliterationStyle = TextStyle(
    fontFamily = Inter,
    fontSize = 16.sp,
    lineHeight = 23.sp,
    fontWeight = FontWeight.Medium,
    fontStyle = FontStyle.Italic,
    textDirection = TextDirection.Content,
)
private val TranslationStyle = TextStyle(fontFamily = Inter, fontSize = 17.sp, lineHeight = 24.sp, fontWeight = FontWeight.Medium, textDirection = TextDirection.Content)
private const val LINE_CONTENT_TYPE = "lyric"
private const val ACTIVE_UNSUNG_ALPHA = 0.58f
private const val ADJACENT_LINE_ALPHA = 0.38f
private const val MID_LINE_ALPHA = 0.30f
private const val DISTANT_LINE_ALPHA = 0.24f
private const val UNPICKED_LINE_ALPHA = 0.30f

/**
 * Synced lyrics: the active line glows in crisp luminous white with feathered word-by-word sweep and gentle spring
 * lift, while inactive lines step cleanly down in opacity with zero blur smear. Supports TTML duet alignment
 * ([LyricVoice.OPPOSITE]) and parenthetical background vocals ([LyricVoice.BACKGROUND] / `backgroundText`).
 * Plain lyrics have no timing, so they are shown as static text with no highlight, scrolling or seeking.
 */
@Composable
fun LyricsPage(
    state: LyricsState,
    sources: List<String>,
    positionMs: Long,
    contentColor: Color,
    onSeek: (Long) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    translation: List<String>? = null,
    selection: IntRange? = null,
    onSelectionChange: (IntRange?) -> Unit = {},
    onShare: () -> Unit = {},
    offsetMs: Long = 0L,
    transliteration: List<String?>? = null,
) {
    when (state) {
        LyricsState.Loading -> LyricsMessage(stringResource(R.string.player_lyrics_loading), contentColor, modifier)
        LyricsState.NotFound -> LyricsMessage(notFoundText(sources), contentColor, modifier) {
            PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp))
        }
        LyricsState.Failed -> LyricsMessage(stringResource(R.string.player_lyrics_failed), contentColor, modifier) {
            PillButton(stringResource(R.string.player_try_again), onRetry, Modifier.padding(top = 16.dp))
        }
        is LyricsState.Found -> Box(modifier.fillMaxSize()) {
            val picking = LinePicking(selection, onSelectionChange)
            if (state.lyrics.synced) {
                SyncedLyrics(state.lyrics, transliteration, translation, positionMs, contentColor, onSeek, picking, offsetMs)
            } else {
                PlainLyrics(state.lyrics, transliteration, translation, contentColor, picking)
            }
            if (selection != null) {
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PillButton(stringResource(R.string.player_cancel), { onSelectionChange(null) }, primary = false)
                    val count = selection.last - selection.first + 1
                    PillButton(pluralStringResource(R.plurals.player_share_lines, count, count), onShare)
                }
            }
        }
    }
}

/** "No lyrics found in LRCLIB or YouTube Music". */
@Composable
private fun notFoundText(sources: List<String>): String = when (sources.size) {
    0 -> stringResource(R.string.player_lyrics_not_found)
    1 -> stringResource(R.string.player_lyrics_not_found_in, sources[0])
    else -> stringResource(R.string.player_lyrics_not_found_in_either, sources.dropLast(1).joinToString(", "), sources.last())
}

@Composable
private fun LyricsMessage(text: String, contentColor: Color, modifier: Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxSize().padding(32.dp)) {
        Text(text, color = contentColor.copy(alpha = 0.7f))
        action()
    }
}

/** The lines picked for a share card, null when none are; a long press on a line starts picking from it. */
private class LinePicking(val selection: IntRange?, val onChange: (IntRange?) -> Unit) {
    fun longPress(line: Int) = onChange(line..line)

    /** A tap while picking moves the run ([extendSelection]); false when not picking, so the tap does what it normally does. */
    fun tap(line: Int): Boolean {
        onChange(extendSelection(selection ?: return false, line))
        return true
    }
}

/** Phonetic Romanisation under a non-Latin line, above any translation; omitted when null or blank. */
@Composable
private fun TransliteratedLine(text: String?, contentColor: Color, focused: Boolean = true, textAlign: TextAlign = TextAlign.Unspecified) {
    if (text.isNullOrBlank()) return
    val color = if (focused) {
        lerp(contentColor, MaterialTheme.colorScheme.primary, 0.36f).copy(alpha = 0.90f)
    } else {
        contentColor.copy(alpha = 0.72f)
    }
    Text(
        text,
        style = TransliterationStyle.copy(textAlign = textAlign),
        color = color,
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
    )
}

/** A line's translation under it, smaller and dimmer; nothing for a line left untranslated. */
@Composable
private fun TranslatedLine(text: String?, contentColor: Color, textAlign: TextAlign = TextAlign.Unspecified) {
    if (text.isNullOrEmpty()) return
    Text(text, style = TranslationStyle.copy(textAlign = textAlign), color = contentColor.copy(alpha = 0.76f), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
}

/** Parenthetical background vocal sub-line (TTML `ttm:role="x-bg"`). */
@Composable
private fun BackgroundSubLine(text: String?, contentColor: Color, focused: Boolean, textAlign: TextAlign = TextAlign.Unspecified) {
    if (text.isNullOrBlank()) return
    val formatted = if (text.startsWith("(") && text.endsWith(")")) text else "($text)"
    Text(
        formatted,
        style = BackgroundSubLineStyle.copy(textAlign = textAlign),
        color = contentColor.copy(alpha = if (focused) 0.78f else 0.62f),
        modifier = Modifier.fillMaxWidth().padding(top = 3.dp),
    )
}

/**
 * Word-by-word karaoke sweep styling for an active word-synced line:
 * `[0, sungEnd)` renders in pure [contentColor], `[activeStart, activeEnd)` smoothly illuminates from
 * `0.65f` to `1.0f` with a warm [accentColor] highlight, and `[activeEnd, length)` sits at [unsungAlpha] (`0.50f` default).
 */
internal fun buildKaraokeLine(
    text: String,
    sweep: KaraokeSweep,
    contentColor: Color,
    accentColor: Color,
    unsungAlpha: Float = 0.50f,
): AnnotatedString {
    val len = text.length
    val sungEnd = sweep.sungEnd.coerceIn(0, len)
    val activeStart = sweep.activeStart.coerceIn(sungEnd, len)
    val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val progress = sweep.activeProgress.coerceIn(0f, 1f)
    val activeAlpha = 0.65f + 0.35f * progress
    val activeColor = lerp(accentColor, contentColor, 0.45f + 0.55f * progress).copy(alpha = activeAlpha)
    val unsungColor = contentColor.copy(alpha = unsungAlpha)
    return buildAnnotatedString {
        append(text)
        if (sungEnd > 0) {
            addStyle(SpanStyle(color = contentColor), 0, sungEnd)
        }
        if (activeEnd > activeStart) {
            addStyle(SpanStyle(color = activeColor), activeStart, activeEnd)
        }
        if (activeEnd < len) {
            addStyle(SpanStyle(color = unsungColor), activeEnd, len)
        }
    }
}

/**
 * Feathered horizontal karaoke sweep for the active editorial line: splits the active word only along
 * grapheme-cluster boundaries (safe for Indic, Arabic, Urdu, and CJK scripts) so illumination feathers
 * smoothly across the word with a soft luminous halo while unsung text remains crisp at [ACTIVE_UNSUNG_ALPHA].
 */
private fun buildFeatheredKaraokeLine(
    text: String,
    sweep: KaraokeSweep,
    contentColor: Color,
    accentColor: Color,
    unsungAlpha: Float = ACTIVE_UNSUNG_ALPHA,
): AnnotatedString {
    val len = text.length
    val sungEnd = sweep.sungEnd.coerceIn(0, len)
    val activeStart = sweep.activeStart.coerceIn(sungEnd, len)
    val activeEnd = sweep.activeEnd.coerceIn(activeStart, len)
    val progress = sweep.activeProgress.coerceIn(0f, 1f)
    val glowColor = lerp(accentColor, Color.White, 0.55f)
    val unsungColor = contentColor.copy(alpha = unsungAlpha)
    return buildAnnotatedString {
        append(text)
        if (sungEnd > 0) {
            addStyle(
                SpanStyle(
                    color = contentColor,
                    shadow = Shadow(color = glowColor.copy(alpha = 0.44f), offset = Offset.Zero, blurRadius = 18f),
                ),
                0,
                sungEnd,
            )
        }
        if (activeEnd > activeStart) {
            val word = text.substring(activeStart, activeEnd)
            val clusters = graphemeBounds(word)
            val count = clusters.size.coerceAtLeast(1)
            val feather = 0.42f
            clusters.forEachIndexed { idx, (relStart, relEnd) ->
                val center = (idx + 0.5f) / count
                val raw = ((progress - (center - feather * 0.5f)) / feather).coerceIn(0f, 1f)
                val smooth = raw * raw * (3f - 2f * raw)
                val alpha = unsungAlpha + (1f - unsungAlpha) * smooth
                val edgeTint = (1f - abs(2f * smooth - 1f)) * 0.40f
                val charColor = lerp(contentColor, lerp(accentColor, contentColor, 0.65f), edgeTint).copy(alpha = alpha)
                val shadow = if (smooth > 0.25f) {
                    Shadow(color = glowColor.copy(alpha = 0.44f * smooth), offset = Offset.Zero, blurRadius = 18f)
                } else {
                    null
                }
                addStyle(SpanStyle(color = charColor, shadow = shadow), activeStart + relStart, activeStart + relEnd)
            }
        }
        if (activeEnd < len) {
            addStyle(SpanStyle(color = unsungColor), activeEnd, len)
        }
    }
}

private fun graphemeBounds(word: String): List<Pair<Int, Int>> {
    val iter = BreakIterator.getCharacterInstance()
    iter.setText(word)
    val result = ArrayList<Pair<Int, Int>>(word.length)
    var start = iter.first()
    var end = iter.next()
    while (end != BreakIterator.DONE) {
        result.add(start to end)
        start = end
        end = iter.next()
    }
    return result
}

/**
 * Whether [text] reads right to left (Urdu, Arabic, Hebrew): its first character with a strong direction does, as
 * [TextDirection.Content] decides for the line's layout; this tells the focus scale where to grow from.
 */
internal fun isRightToLeft(text: String): Boolean {
    for (char in text) {
        when (Character.getDirectionality(char)) {
            Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> return true
            Character.DIRECTIONALITY_LEFT_TO_RIGHT -> return false
        }
    }
    return false
}

/** "Lyrics from LRCLIB", under the last line. */
@Composable
private fun SourceCredit(source: String?, contentColor: Color) {
    if (source == null) return
    Text(
        stringResource(R.string.player_lyrics_credit, source),
        style = MaterialTheme.typography.labelLarge,
        color = contentColor.copy(alpha = 0.56f),
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
    )
}

@Composable
private fun PlainLyrics(
    lyrics: Lyrics,
    transliteration: List<String?>?,
    translation: List<String>?,
    contentColor: Color,
    picking: LinePicking,
) {
    val notSynced = stringResource(R.string.player_lyrics_not_synced)
    val pickLabel = stringResource(R.string.player_pick_for_card)
    LazyColumn(Modifier.fillMaxSize().fadingEdges(), contentPadding = PaddingValues(top = 16.dp, bottom = 220.dp)) {
        item(contentType = "caption") {
            Text(
                notSynced,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> LINE_CONTENT_TYPE }) { i, line ->
            val align = if (line.voice == LyricVoice.OPPOSITE) TextAlign.End else TextAlign.Unspecified
            val picked = picking.selection == null || i in picking.selection
            // Plain lines have nothing to seek to: a tap starts picking lines for a card, like a long press.
            Column(
                Modifier.fillMaxWidth()
                    .combinedClickable(onClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) { if (!picking.tap(i)) picking.longPress(i) }
                    .graphicsLayer { alpha = if (picked) 1f else UNPICKED_LINE_ALPHA }
                    .padding(
                        start = if (line.voice == LyricVoice.OPPOSITE) 48.dp else 24.dp,
                        end = if (line.voice == LyricVoice.OPPOSITE) 24.dp else 28.dp,
                        top = 6.dp,
                        bottom = 6.dp,
                    ),
            ) {
                val displayText = if (line.voice == LyricVoice.BACKGROUND && !line.text.startsWith("(")) "(${line.text})" else line.text
                val baseStyle = if (line.voice == LyricVoice.BACKGROUND) BackgroundVocalStyle else PlainStyle
                Text(displayText, style = baseStyle.copy(textAlign = align), color = contentColor, modifier = Modifier.fillMaxWidth())
                BackgroundSubLine(line.backgroundText, contentColor, focused = picked, textAlign = align)
                TransliteratedLine(transliteration?.getOrNull(i), contentColor, focused = picked, textAlign = align)
                TranslatedLine(translation?.getOrNull(i), contentColor, textAlign = align)
            }
        }
        item(contentType = "credit") { SourceCredit(lyrics.source, contentColor) }
    }
}

@Composable
private fun SyncedLyrics(
    lyrics: Lyrics,
    transliteration: List<String?>?,
    translation: List<String>?,
    positionMs: Long,
    contentColor: Color,
    onSeek: (Long) -> Unit,
    picking: LinePicking,
    offsetMs: Long,
) {
    // The highlight and a tapped line's seek share this one offset.
    val active = LyricsCursor.activeLineIndex(lyrics, LyricsCursor.offsetPosition(positionMs, offsetMs))
    val accentColor = MaterialTheme.colorScheme.primary
    val glowColor = remember(accentColor) { lerp(accentColor, Color.White, 0.55f) }
    val listState = rememberLazyListState()
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val liftPx = remember(density) { with(density) { (-2).dp.toPx() } }
    val pickLabel = stringResource(R.string.player_pick_for_card)
    // A hand scroll means the listener is reading elsewhere: stop following until they ask to come back.
    var following by remember(lyrics) { mutableStateOf(true) }
    LaunchedEffect(listState) {
        listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) following = false }
    }
    // Picking lines for a card holds the list still.
    val isPicking = picking.selection != null
    LaunchedEffect(lyrics, active, reduced, following, isPicking) {
        if (following && !isPicking && active >= 0) {
            // Await measurement, then keep enough preceding context above the active line.
            val viewport = snapshotFlow { listState.layoutInfo.viewportSize.height }.first { it > 0 }
            val offset = -(viewport * 0.32f).toInt()
            if (reduced) listState.scrollToItem(active, offset) else listState.animateScrollToItem(active, offset)
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportHeight = maxHeight
        LazyColumn(
            Modifier.fillMaxSize().fadingEdges(),
            state = listState,
            contentPadding = PaddingValues(top = 16.dp, bottom = viewportHeight * 0.62f),
        ) {
            itemsIndexed(lyrics.lines, key = { i, _ -> i }, contentType = { _, _ -> LINE_CONTENT_TYPE }) { i, line ->
                val rtl = isRightToLeft(line.text)
                val opposite = line.voice == LyricVoice.OPPOSITE
                val background = line.voice == LyricVoice.BACKGROUND
                val align = if (opposite) TextAlign.End else TextAlign.Unspecified
                // While picking, the picked lines are the ones in focus.
                val focused = picking.selection?.contains(i) ?: (i == active)
                val distance = if (isPicking || active < 0) (if (focused) 0 else 2) else abs(i - active)
                val targetAlpha = when {
                    focused -> if (background) 0.88f else 1f
                    isPicking -> UNPICKED_LINE_ALPHA
                    distance == 1 -> ADJACENT_LINE_ALPHA
                    distance == 2 -> MID_LINE_ALPHA
                    else -> DISTANT_LINE_ALPHA
                }
                val focusSpring = SitaraMotion.orReduced<Float>(reduced, spring<Float>(dampingRatio = 0.80f, stiffness = 360f))
                val scale by animateFloatAsState(if (focused && !background) 1.035f else 1f, focusSpring, label = "lineScale")
                val lift by animateFloatAsState(if (focused && !isPicking && !reduced) liftPx else 0f, focusSpring, label = "lineLift")
                val alpha by animateFloatAsState(targetAlpha, SitaraMotion.orReduced(reduced, SitaraMotion.fade(SitaraMotion.LYRIC_FOCUS_MS)), label = "lineAlpha")
                val pivotX = when {
                    opposite -> if (rtl) 0f else 1f
                    rtl -> 1f
                    else -> 0f
                }
                val activeGlowModifier = if (focused && !isPicking && !reduced) {
                    Modifier.drawBehind {
                        drawRect(
                            Brush.radialGradient(
                                colors = listOf(glowColor.copy(alpha = 0.14f), Color.Transparent),
                                center = Offset(if (pivotX > 0.5f) size.width * 0.72f else size.width * 0.28f, size.height * 0.5f),
                                radius = size.width * 0.65f,
                            ),
                        )
                    }
                } else {
                    Modifier
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(activeGlowModifier)
                        .combinedClickable(role = Role.Button, onLongClickLabel = pickLabel, onLongClick = { picking.longPress(i) }) {
                            if (!picking.tap(i)) onSeek(LyricsCursor.seekPosition(line.startMs, offsetMs))
                        }
                        .semantics { selected = i == active }
                        .padding(
                            start = when {
                                opposite -> 48.dp
                                background -> 34.dp
                                else -> 24.dp
                            },
                            end = if (opposite) 24.dp else 28.dp,
                            top = if (background) 6.dp else 10.dp,
                            bottom = if (background) 6.dp else 10.dp,
                        )
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationY = lift
                            this.alpha = alpha
                            transformOrigin = TransformOrigin(pivotX, 0.5f)
                        },
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        val baseStyle = (if (background) BackgroundVocalStyle else LineStyle).copy(
                            textAlign = align,
                            shadow = if (focused && !isPicking) {
                                Shadow(color = glowColor.copy(alpha = 0.36f), offset = Offset.Zero, blurRadius = 16f)
                            } else {
                                null
                            },
                        )
                        if (line.isWordSynced && i == active && !isPicking) {
                            val sweep = LyricsCursor.sweep(line, positionMs, offsetMs)
                            Text(
                                buildFeatheredKaraokeLine(line.text, sweep, contentColor, accentColor),
                                style = baseStyle.copy(shadow = null),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            val displayText = if (background && !line.text.startsWith("(")) "(${line.text})" else line.text
                            Text(displayText, style = baseStyle, color = contentColor, modifier = Modifier.fillMaxWidth())
                        }
                        BackgroundSubLine(line.backgroundText, contentColor, focused = focused, textAlign = align)
                        TransliteratedLine(transliteration?.getOrNull(i), contentColor, focused = focused, textAlign = align)
                        TranslatedLine(translation?.getOrNull(i), contentColor, textAlign = align)
                    }
                }
            }
            item(contentType = "credit") { SourceCredit(lyrics.source, contentColor) }
        }
        if (!following && !isPicking) {
            PillButton(stringResource(R.string.player_back_to_current_line), { following = true }, Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp))
        }
    }
}

/** Lines dissolve into the backdrop at the top and bottom instead of being cut off by the page edge. */
private fun Modifier.fadingEdges(): Modifier = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = FADE_EDGE.toPx()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, (fade / size.height.coerceAtLeast(1f)).coerceIn(0f, 0.5f) to Color.Black), blendMode = BlendMode.DstIn)
        drawRect(
            Brush.verticalGradient(((size.height - fade) / size.height.coerceAtLeast(1f)).coerceIn(0.5f, 1f) to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

private val FADE_EDGE = 44.dp
