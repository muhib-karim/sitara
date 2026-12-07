package app.sitara.music.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.Inter
import app.sitara.music.core.designsystem.InterDisplay
import app.sitara.music.core.designsystem.LocalArtworkWash
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.rememberArtworkTheme
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.designsystem.tactilePressScale
import app.sitara.music.core.model.Track
import app.sitara.music.source.lyrics.LyricsTransliterator
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** A card holds at most this many lines. */
internal const val MAX_CARD_LINES = 5

// Laid out at 360 dp wide at three pixels to the dp (1080 x 1350 Post or 1080 x 1920 Story), whatever the phone's density.
private val CardDensity = Density(3f, fontScale = 1f)

/** Export aspect ratio for Editorial Lyrics Poster Studio: 4:5 Post (1080×1350) or 9:16 Story (1080×1920). */
enum class LyricCardAspect(val widthDp: Int, val heightDp: Int, val widthPx: Int, val heightPx: Int) {
    POST(360, 450, 1080, 1350),
    STORY(360, 640, 1080, 1920),
}

/** Four editorial poster styles: Liquid Glass artwork frame, Neon Mesh colour, archival Editorial light, and Vinyl sleeve. */
enum class LyricCardStyle(val label: String) {
    ARTWORK("Artwork"),
    COLOUR("Colour"),
    LIGHT("Light"),
    VINYL("Vinyl"),
}

/** [LyricCardStyle.label] in the app's language. */
@Composable
private fun LyricCardStyle.displayName(): String = stringResource(
    when (this) {
        LyricCardStyle.ARTWORK -> R.string.player_card_style_artwork
        LyricCardStyle.COLOUR -> R.string.player_card_style_colour
        LyricCardStyle.LIGHT -> R.string.player_card_style_light
        LyricCardStyle.VINYL -> R.string.player_card_style_vinyl
    },
)

/**
 * The lines picked for a card after a tap on [tapped]: a tap beyond the run reaches to it (keeping at most five lines,
 * ending at the tapped one), a tap on an end lets that line go, a tap inside ends the run there. The last line stays.
 */
internal fun extendSelection(run: IntRange, tapped: Int): IntRange = when {
    tapped > run.last -> maxOf(run.first, tapped - MAX_CARD_LINES + 1)..tapped
    tapped < run.first -> tapped..minOf(run.last, tapped + MAX_CARD_LINES - 1)
    run.first == run.last -> run
    tapped == run.first -> run.first + 1..run.last
    tapped == run.last -> run.first..run.last - 1
    else -> run.first..tapped
}

/** Editorial Lyrics Poster Studio: 4 styles, 4:5 Post / 9:16 Story ratio toggle, optional Romanisation, and Share image. */
@Composable
internal fun LyricShareSheet(
    lines: List<String>,
    track: Track,
    credit: String,
    initialTransliteration: Boolean = false,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val card = rememberGraphicsLayer()
    var style by rememberSaveable { mutableStateOf(LyricCardStyle.ARTWORK) }
    var aspect by rememberSaveable { mutableStateOf(LyricCardAspect.POST) }
    val canTransliterate = remember(lines) { lines.any { LyricsTransliterator.hasTransliterableScript(it) } }
    var showPhonetic by rememberSaveable { mutableStateOf(initialTransliteration && canTransliterate) }
    val transliterations = remember(lines, showPhonetic) {
        if (showPhonetic) lines.map { LyricsTransliterator.transliterateLine(it) } else null
    }
    val shareTitle = stringResource(R.string.player_share_lyrics)
    SitaraSheet(onDismiss) { close ->
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(shareTitle, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                PillButton(
                    stringResource(R.string.player_share_image),
                    { scope.launch { shareImage(context, card.toImageBitmap().asAndroidBitmap(), "sitara-lyrics.png", shareTitle); close {} } },
                )
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup().padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LyricCardStyle.entries.forEach { option ->
                    StyleChip(option.displayName(), option == style) { style = option }
                }
            }
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StyleChip(stringResource(R.string.player_card_aspect_post), aspect == LyricCardAspect.POST) { aspect = LyricCardAspect.POST }
                    StyleChip(stringResource(R.string.player_card_aspect_story), aspect == LyricCardAspect.STORY) { aspect = LyricCardAspect.STORY }
                }
                if (canTransliterate) {
                    PhoneticChip(showPhonetic) { showPhonetic = !showPhonetic }
                }
            }
            Box(
                Modifier.clip(RoundedCornerShape(SitaraRadius.Artwork)).fittedCard(aspect)
                    // What the card draws is recorded once more into a layer at its full size, which becomes the shared image.
                    .drawWithContent {
                        card.record { this@drawWithContent.drawContent() }
                        drawLayer(card)
                    },
            ) {
                LyricShareCard(style, lines, track, credit, aspect = aspect, transliterations = transliterations)
            }
        }
    }
}

@Composable
private fun StyleChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val fill = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.heightIn(min = SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 0.95f)
            .clip(CircleShape)
            .background(fill)
            .selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

@Composable
private fun PhoneticChip(enabled: Boolean, onToggle: () -> Unit) {
    val fill = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh
    val ink = if (enabled) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(
        Modifier.heightIn(min = SitaraSpacing.TouchTarget)
            .tactilePressScale(pressedScale = 0.95f)
            .clip(CircleShape)
            .background(fill)
            .toggleable(enabled, role = Role.Switch, onValueChange = { onToggle() })
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.player_romanize), style = MaterialTheme.typography.labelLarge, color = ink, maxLines = 1)
    }
}

/** Lays the card out at its full pixel size and shows it scaled to the width it is given. */
private fun Modifier.fittedCard(aspect: LyricCardAspect): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints.fixed(aspect.widthPx, aspect.heightPx))
    val scale = constraints.maxWidth / aspect.widthPx.toFloat()
    layout(constraints.maxWidth, (aspect.heightPx * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/**
 * Editorial lyric poster of [lines] in big heavy type, with the song, optional phonetic [transliterations],
 * the lyrics' [credit] and Sitara's mark, in [style] and [aspect] (1080×1350 Post by default, or 1080×1920 Story).
 */
@Composable
fun LyricShareCard(
    style: LyricCardStyle,
    lines: List<String>,
    track: Track,
    credit: String,
    modifier: Modifier = Modifier,
    aspect: LyricCardAspect = LyricCardAspect.POST,
    transliterations: List<String?>? = null,
) {
    val theme = rememberArtworkTheme(track.artwork)
    val accentColor = Color(theme.accent)
    val backdropColor = Color(theme.backdropTop)
    val (ink, secondary) = when (style) {
        LyricCardStyle.ARTWORK -> SitaraColors.StageContent to SitaraColors.StageSecondary
        LyricCardStyle.COLOUR -> Color(theme.onAccent) to Color(theme.onAccent).copy(alpha = 0.80f)
        LyricCardStyle.LIGHT -> PaperInk to PaperSecondary
        LyricCardStyle.VINYL -> SitaraColors.StageContent to SitaraColors.StageSecondary
    }
    val characters = lines.sumOf { it.length }
    val size = when {
        characters <= 60 -> if (aspect == LyricCardAspect.STORY) 31.sp else 29.sp
        characters <= 140 -> 24.sp
        else -> 20.sp
    }
    val lyricStyle = TextStyle(
        fontFamily = InterDisplay,
        fontWeight = FontWeight.ExtraBold,
        fontSize = size,
        lineHeight = size * 1.2f,
        letterSpacing = (-0.4).sp,
        textDirection = TextDirection.Content,
    )
    val phoneticStyle = TextStyle(
        fontFamily = Inter,
        fontWeight = FontWeight.Medium,
        fontStyle = FontStyle.Italic,
        fontSize = 14.sp,
        lineHeight = 19.sp,
        textDirection = TextDirection.Content,
    )
    val description = stringResource(R.string.player_lyric_card_description, lines.joinToString(" / "), track.title, track.artist, credit)
    val specularFrame = Brush.verticalGradient(
        0f to Color.White.copy(alpha = 0.34f),
        0.5f to Color.White.copy(alpha = 0.08f),
        1f to Color.White.copy(alpha = 0.22f),
    )

    CompositionLocalProvider(LocalDensity provides CardDensity, LocalArtworkWash provides true) {
        Box(
            modifier.size(aspect.widthDp.dp, aspect.heightDp.dp).testTag("lyric-share-card")
                .clearAndSetSemantics { contentDescription = description },
        ) {
            when (style) {
                LyricCardStyle.ARTWORK -> {
                    ArtworkBackdrop(track.artwork, Modifier.fillMaxSize())
                    Box(
                        Modifier
                            .fillMaxSize()
                            .padding(14.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Color.White.copy(alpha = 0.07f))
                            .border(0.75.dp, specularFrame, RoundedCornerShape(22.dp)),
                    )
                }
                LyricCardStyle.COLOUR -> {
                    val meshTop = lerp(accentColor, Color.White, 0.14f)
                    val meshMid = accentColor
                    val meshBottom = lerp(accentColor, backdropColor, 0.42f)
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(Brush.linearGradient(listOf(meshTop, meshMid, meshBottom))),
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                                    center = Offset(this.size.width * 0.16f, this.size.height * 0.14f),
                                    radius = this.size.maxDimension * 0.55f,
                                ),
                            )
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(backdropColor.copy(alpha = 0.36f), Color.Transparent),
                                    center = Offset(this.size.width * 0.88f, this.size.height * 0.84f),
                                    radius = this.size.maxDimension * 0.62f,
                                ),
                            )
                        }
                    }
                }
                LyricCardStyle.LIGHT -> {
                    Box(Modifier.fillMaxSize().background(Paper)) {
                        Box(
                            Modifier
                                .fillMaxSize()
                                .padding(14.dp)
                                .border(0.75.dp, PaperInk.copy(alpha = 0.12f), RoundedCornerShape(18.dp)),
                        )
                    }
                }
                LyricCardStyle.VINYL -> {
                    Box(Modifier.fillMaxSize().background(VinylStudioBg)) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(
                                brush = Brush.radialGradient(
                                    colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.08f), Color.Transparent),
                                    center = Offset(this.size.width * 0.5f, this.size.height * 0.24f),
                                    radius = this.size.maxDimension * 0.68f,
                                ),
                            )
                        }
                    }
                }
            }

            Column(Modifier.fillMaxSize().padding(28.dp)) {
                if (style == LyricCardStyle.VINYL) {
                    VinylSleeveHeader(track, accentColor, ink, secondary)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ArtworkImage(
                            track.artwork,
                            Modifier
                                .size(50.dp)
                                .border(0.75.dp, Color.White.copy(alpha = if (style == LyricCardStyle.LIGHT) 0f else 0.28f), RoundedCornerShape(10.dp)),
                            cornerRadius = 10.dp,
                        )
                        Column(Modifier.padding(start = 12.dp)) {
                            Text(track.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (style == LyricCardStyle.LIGHT) {
                    Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(1.dp).background(PaperInk.copy(alpha = 0.10f)))
                }

                Spacer(Modifier.weight(1f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    lines.forEachIndexed { index, text ->
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(text, style = lyricStyle, color = ink, modifier = Modifier.fillMaxWidth())
                            val phonetic = transliterations?.getOrNull(index)
                            if (!phonetic.isNullOrBlank()) {
                                Text(phonetic, style = phoneticStyle, color = secondary, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    }
                }
                Spacer(Modifier.weight(1f))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(credit, style = MaterialTheme.typography.labelMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    val badgeIcon = if (style == LyricCardStyle.VINYL) SitaraIcons.Vinyl else SitaraIcons.Star
                    Icon(badgeIcon, null, tint = if (style == LyricCardStyle.VINYL) accentColor else ink, modifier = Modifier.padding(start = 12.dp).size(14.dp))
                    Text("Sitara", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = ink, modifier = Modifier.padding(start = 4.dp))
                }
            }
        }
    }
}

@Composable
private fun VinylSleeveHeader(track: Track, accent: Color, ink: Color, secondary: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(100.dp).height(70.dp), contentAlignment = Alignment.CenterStart) {
            // Grooved vinyl record peeking from the right side of the album sleeve.
            Canvas(Modifier.size(66.dp).offset(x = 30.dp)) {
                val r = size.minDimension / 2f
                val center = Offset(r, r)
                drawCircle(Color(0xFF0E0E11), radius = r, center = center)
                drawCircle(Color.White.copy(alpha = 0.14f), radius = r, center = center, style = Stroke(width = 1.dp.toPx()))
                listOf(0.84f, 0.72f, 0.60f, 0.48f).forEach { ring ->
                    drawCircle(Color.White.copy(alpha = 0.08f), radius = r * ring, center = center, style = Stroke(width = 0.75.dp.toPx()))
                }
                drawCircle(accent, radius = r * 0.34f, center = center)
                drawCircle(Color(0xFF0E0E11), radius = r * 0.10f, center = center)
            }
            ArtworkImage(
                track.artwork,
                Modifier
                    .size(68.dp)
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), RoundedCornerShape(8.dp)),
                cornerRadius = 8.dp,
            )
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodyMedium, color = secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val Paper = Color(0xFFF7F4EF)
private val PaperInk = Color(0xFF151515)
private val PaperSecondary = Color(0xFF555555)
private val VinylStudioBg = Color(0xFF0A0A0E)
