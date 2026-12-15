package app.sitara.music.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.PlaceholderBlock
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.rememberPlaceholderPulse
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.SongTotal
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.computeSonicDna
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.launch

private const val CARD_SONGS = 5

sealed interface StatsState {
    data object Loading : StatsState
    data object Failed : StatsState
    data class Ready(val stats: ListeningStats) : StatsState
}

@Composable
fun StatsScreen(
    state: StatsState, range: StatsRange, historyPaused: Boolean, onRange: (StatsRange) -> Unit, onBack: () -> Unit,
    onPlay: (tracks: List<Track>, index: Int) -> Unit, onArtist: (artistId: String) -> Unit, contentPadding: PaddingValues,
    equaliser: EqualiserSettings = EqualiserSettings(),
) {
    var sharing by rememberSaveable { mutableStateOf(false) }
    val shareable = (state as? StatsState.Ready)?.stats?.takeUnless { it.isEmpty }
    if (sharing && shareable != null) StatsShareSheet(shareable, range, equaliser) { sharing = false }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("stats-content"), contentPadding = contentPadding) {
        item("header") {
            LibraryPageHeader(stringResource(R.string.library_your_stats), onBack) {
                if (shareable != null) GlassIconButton(SitaraIcons.Share, stringResource(R.string.library_stats_share), { sharing = true })
            }
        }
        item("ranges") {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                StatsRange.entries.forEach { RangePill(it.displayName(), it == range) { onRange(it) } }
            }
        }
        if (historyPaused) item("paused") { StatsMessage(stringResource(R.string.library_stats_paused)) }
        when (state) {
            StatsState.Loading -> item("loading", "skeleton") { StatsSkeleton() }
            StatsState.Failed -> item("failed") { StatsMessage(stringResource(R.string.library_stats_failed)) }
            is StatsState.Ready -> if (state.stats.isEmpty) {
                item("empty") {
                    val emptyRes = when (range) {
                        StatsRange.WEEK -> R.string.library_stats_nothing_week
                        StatsRange.MONTH -> R.string.library_stats_nothing_month
                        StatsRange.YEAR -> R.string.library_stats_nothing_year
                        StatsRange.ALL_TIME -> R.string.library_stats_not_enough
                    }
                    EmptyState(stringResource(emptyRes), stringResource(R.string.library_stats_empty_body))
                }
            } else {
                statsSections(state.stats, range, equaliser, onPlay, onArtist)
            }
        }
    }
}

@Composable
private fun RangePill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Text(
        label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
        modifier = Modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape)
            .background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .selectable(selected, role = Role.Tab, onClick = onClick).padding(horizontal = 14.dp, vertical = 14.dp),
    )
}

private fun LazyListScope.statsSections(stats: ListeningStats, range: StatsRange, equaliser: EqualiserSettings, onPlay: (List<Track>, Int) -> Unit, onArtist: (String) -> Unit) {
    item("sonic-dna") { SonicDnaHeroCard(remember(stats, equaliser) { computeSonicDna(stats, equaliser) }) }
    item("totals") { Totals(stats, range) }
    item("hours-heading") { SectionHeader(stringResource(R.string.library_stats_when), Modifier.padding(top = 12.dp), subtitle = stats.peakHour?.let { stringResource(R.string.library_stats_peak, hourLabel(it)) }) }
    item("hours") { HourChart(stats) }
    item("songs-heading") { SectionHeader(stringResource(R.string.library_top_songs), Modifier.padding(top = 12.dp)) }
    val tracks = stats.topSongs.map { it.track }
    itemsIndexed(stats.topSongs, key = { _, song -> "song-${song.track.id}" }) { i, song -> RankedSong(i + 1, song) { onPlay(tracks, i) } }
    item("artists-heading") { SectionHeader(stringResource(R.string.library_stats_top_artists), Modifier.padding(top = 12.dp)) }
    item("artists") { StatRail(stats.topArtists, { it.artistId ?: it.name }) { a -> StatTile(a.name, playsAndTime(a.plays, a.listenedMs), a.artwork, true, a.artistId?.let { id -> { onArtist(id) } }) } }
    if (stats.topAlbums.isNotEmpty()) {
        item("albums-heading") { SectionHeader(stringResource(R.string.library_stats_top_albums), Modifier.padding(top = 12.dp)) }
        item("albums") { StatRail(stats.topAlbums, { "${it.title}|${it.artist}" }) { a -> StatTile(a.title, stringResource(R.string.library_joined, a.artist, playsAndTime(a.plays, a.listenedMs)), a.artwork, false, null) } }
    }
}

@Composable
private fun SonicDnaHeroCard(dna: SonicDna) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val primary = colors.primary
    val secondaryAura = if (dark) Color(0xFF7C6BFF) else Color(0xFF5D4EE0)
    val shape = RoundedCornerShape(SitaraRadius.Artwork)
    val rim = Brush.verticalGradient(0f to Color.White.copy(if (dark) 0.28f else 0.72f), 0.5f to primary.copy(0.20f), 1f to Color.White.copy(if (dark) 0.14f else 0.42f))
    Column(
        Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(shape).background(colors.surfaceContainerHigh).drawWithCache {
            val g1 = Brush.radialGradient(listOf(primary.copy(if (dark) 0.28f else 0.16f), Color.Transparent), Offset(size.width * 0.18f, size.height * 0.16f), size.maxDimension * 0.78f)
            val g2 = Brush.radialGradient(listOf(secondaryAura.copy(if (dark) 0.22f else 0.12f), Color.Transparent), Offset(size.width * 0.88f, size.height * 0.86f), size.maxDimension * 0.68f)
            val sheen = Brush.verticalGradient(0f to Color.White.copy(if (dark) 0.08f else 0.32f), 0.45f to Color.Transparent)
            onDrawBehind { drawRect(g1); drawRect(g2); drawRect(sheen) }
        }.border(0.75.dp, rim, shape).semantics(mergeDescendants = true) {}.padding(18.dp).testTag("sonic-dna-card"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(SitaraIcons.Star, null, tint = primary, modifier = Modifier.size(16.dp))
            Text(stringResource(R.string.library_sonic_dna), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = primary, modifier = Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(colors.onSurface.copy(if (dark) 0.10f else 0.06f)).padding(horizontal = 9.dp, vertical = 3.dp)) {
                Text(stringResource(R.string.library_sonic_dna_local), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1)
            }
        }
        Text(dna.archetype, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold), color = colors.onSurface)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SonicDnaMetric(stringResource(R.string.library_sonic_dna_chronotype), dna.chronotype, Modifier.weight(1f))
            SonicDnaMetric(stringResource(R.string.library_sonic_dna_peak_hour), dna.peakHourLabel, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SonicDnaMetric(stringResource(R.string.library_sonic_dna_diversity), stringResource(R.string.library_sonic_dna_diversity_value, dna.diversityScore), Modifier.weight(1f))
            SonicDnaMetric(stringResource(R.string.library_sonic_dna_signature), dna.soundSignature, Modifier.weight(1f))
        }
    }
}

@Composable
private fun SonicDnaMetric(label: String, value: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(colors.onSurface.copy(if (dark) 0.07f else 0.05f))
            .border(0.75.dp, colors.onSurface.copy(if (dark) 0.12f else 0.08f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"), color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Totals(stats: ListeningStats, range: StatsRange) {
    val colors = MaterialTheme.colorScheme
    val inRes = when (range) {
        StatsRange.WEEK -> R.string.library_stats_listened_week
        StatsRange.MONTH -> R.string.library_stats_listened_month
        StatsRange.YEAR -> R.string.library_stats_listened_year
        StatsRange.ALL_TIME -> R.string.library_stats_listened_all_time
    }
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Artwork)).background(colors.surfaceContainerHigh).semantics(mergeDescendants = true) {}.padding(20.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(formatListening(stats.listenedMs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.SemiBold, color = colors.primary)
        Text(stringResource(inRes), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
        Text(plays(stats.plays), style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
private fun HourChart(stats: ListeningStats) {
    val hours = stats.listenedByHour
    val peakHour = stats.peakHour
    val busiest = hours.indices.filter { hours[it] > 0 }.sortedByDescending { hours[it] }.take(3)
    val summary = stringResource(R.string.library_stats_hours_summary, busiest.map { stringResource(R.string.library_stats_hour_entry, hourLabel(it), formatListening(hours[it])) }.joinToString("; "))
    val peak = MaterialTheme.colorScheme.primary
    val rest = peak.copy(alpha = 0.45f)
    val baseline = MaterialTheme.colorScheme.outlineVariant
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).clearAndSetSemantics { contentDescription = summary }) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val most = hours.max().coerceAtLeast(1)
            val slot = size.width / hours.size
            val bar = slot * 0.62f
            val floor = 3.dp.toPx()
            hours.forEachIndexed { hour, ms ->
                val height = if (ms == 0L) floor else maxOf(floor, size.height * ms / most)
                val color = when { ms == 0L -> baseline; hour == peakHour -> peak; else -> rest }
                drawRoundRect(color, Offset(hour * slot + (slot - bar) / 2, size.height - height), Size(bar, height), CornerRadius(bar / 2))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            listOf(0, 6, 12, 18).forEach { Text(hourLabel(it), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun RankedSong(rank: Int, song: SongTotal, onClick: () -> Unit) {
    val track = song.track
    val detail = playsAndTime(song.plays, song.listenedMs)
    val desc = stringResource(R.string.library_stats_ranked_song, rank, track.title, track.artist, detail)
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).semantics(mergeDescendants = true) { contentDescription = desc }.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("$rank", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
        ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
        Column(Modifier.weight(1f)) {
            Text(track.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.library_joined, track.artist, detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun <T> StatRail(items: List<T>, key: (T) -> Any, tile: @Composable (T) -> Unit) =
    LazyRow(contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(TileGap)) {
        items(items, key = key) { Column(Modifier.width(TileWidth)) { tile(it) } }
    }

@Composable
private fun StatTile(title: String, subtitle: String, artwork: Artwork, round: Boolean, onClick: (() -> Unit)?) = Column(
    Modifier.clip(RoundedCornerShape(topStart = SitaraRadius.Tile, topEnd = SitaraRadius.Tile)).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
        .semantics(mergeDescendants = true) { contentDescription = "$title, $subtitle" },
    verticalArrangement = Arrangement.spacedBy(4.dp),
) {
    ArtworkImage(artwork, Modifier.fillMaxWidth(), cornerRadius = if (round) 500.dp else SitaraRadius.Tile)
    Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun StatsMessage(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(SitaraSpacing.Gutter))

@Composable
private fun StatsSkeleton() {
    val pulse = rememberPlaceholderPulse()
    val loading = stringResource(R.string.library_stats_loading)
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp).clearAndSetSemantics { contentDescription = loading }, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PlaceholderBlock(pulse, Modifier.fillMaxWidth().height(132.dp), RoundedCornerShape(SitaraRadius.Artwork))
        PlaceholderBlock(pulse, Modifier.fillMaxWidth().height(120.dp), RoundedCornerShape(SitaraRadius.Tile))
        repeat(3) { PlaceholderBlock(pulse, Modifier.fillMaxWidth().height(48.dp), CircleShape) }
    }
}

@Composable
private fun StatsShareSheet(stats: ListeningStats, range: StatsRange, equaliser: EqualiserSettings = EqualiserSettings(), onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val card = rememberGraphicsLayer()
    val title = stringResource(R.string.library_stats_share)
    SitaraSheet(onDismiss) { close ->
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
                PillButton(stringResource(R.string.library_share_image), { scope.launch { shareImage(context, card.toImageBitmap().asAndroidBitmap(), "sitara-stats.png", title); close {} } })
            }
            StatsShareCard(stats, range, Modifier.drawWithContent { card.record { this@drawWithContent.drawContent() }; drawLayer(card) }, equaliser = equaliser)
        }
    }
}

@Composable
fun StatsShareCard(stats: ListeningStats, range: StatsRange, modifier: Modifier = Modifier, equaliser: EqualiserSettings = EqualiserSettings()) {
    val top = stats.topSongs.take(CARD_SONGS)
    val artist = stats.topArtists.firstOrNull()
    val dna = remember(stats, equaliser) { computeSonicDna(stats, equaliser) }
    val heading = stringResource(R.string.library_share_heading, range.displayName())
    val summary = listOfNotNull(
        heading, stringResource(R.string.library_share_sonic_dna_summary, dna.archetype, dna.chronotype),
        stringResource(R.string.library_share_listened_summary, formatListening(stats.listenedMs)),
        artist?.let { stringResource(R.string.library_share_top_artist_summary, it.name) },
        stringResource(R.string.library_share_top_songs_summary, top.mapIndexed { i, s -> stringResource(R.string.library_share_song_entry, i + 1, s.track.title, s.track.artist) }.joinToString("; ")),
    ).joinToString(". ")
    Box(modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(SitaraRadius.Artwork)).testTag("stats-share-card").clearAndSetSemantics { contentDescription = summary }) {
        top.firstOrNull()?.let { ArtworkBackdrop(it.track.artwork, Modifier.fillMaxSize()) }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(SitaraIcons.Star, null, tint = SitaraColors.StageContent, modifier = Modifier.size(16.dp))
                Text(heading, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageSecondary)
            }
            Row(Modifier.padding(top = 8.dp).clip(CircleShape).background(Color.White.copy(0.12f)).border(0.75.dp, Color.White.copy(0.28f), CircleShape).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(dna.archetype, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("· ${dna.chronotype} · ${dna.soundSignature}", style = MaterialTheme.typography.labelSmall, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            top.firstOrNull()?.let { ArtworkImage(it.track.artwork, Modifier.padding(top = 12.dp).fillMaxWidth(0.38f), cornerRadius = SitaraRadius.Tile) }
            Spacer(Modifier.weight(1f))
            Text(formatListening(stats.listenedMs), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold, color = SitaraColors.StageContent)
            Text(stringResource(R.string.library_share_listened), style = MaterialTheme.typography.titleMedium, color = SitaraColors.StageSecondary)
            artist?.let {
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ArtworkImage(it.artwork, Modifier.size(44.dp), cornerRadius = 500.dp)
                    Column {
                        Text(stringResource(R.string.library_share_top_artist), style = MaterialTheme.typography.labelMedium, color = SitaraColors.StageSecondary)
                        Text(it.name, style = MaterialTheme.typography.titleMedium, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Text(stringResource(R.string.library_top_songs), style = MaterialTheme.typography.labelMedium, color = SitaraColors.StageSecondary, modifier = Modifier.padding(top = 16.dp))
            top.forEachIndexed { i, song ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageSecondary, textAlign = TextAlign.End, modifier = Modifier.width(20.dp).padding(end = 8.dp))
                    Column {
                        Text(song.track.title, style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.track.artist, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun plays(count: Int) = pluralStringResource(R.plurals.library_play_count, count, count)

@Composable
private fun playsAndTime(count: Int, ms: Long) = stringResource(R.string.library_joined, plays(count), formatListening(ms))

private fun hourLabel(hour: Int) = LocalTime.of(hour, 0).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
