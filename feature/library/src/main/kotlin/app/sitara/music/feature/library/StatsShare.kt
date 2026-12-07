package app.sitara.music.feature.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraColors
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.computeSonicDna
import kotlinx.coroutines.launch

/** The card shows this many top songs. */
private const val CARD_SONGS = 5

/** The card as it will be shared, with Share image above it so it stays in reach on a short phone. */
@Composable
internal fun StatsShareSheet(
    stats: ListeningStats,
    range: StatsRange,
    equaliser: EqualiserSettings = EqualiserSettings(),
    onDismiss: () -> Unit,
) {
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
            StatsShareCard(
                stats, range,
                // What the card draws is recorded once more into a layer, which becomes the shared image.
                Modifier.drawWithContent {
                    card.record { this@drawWithContent.drawContent() }
                    drawLayer(card)
                },
                equaliser = equaliser,
            )
        }
    }
}

/**
 * A 9:16 card over the top song's cover, blurred and shaded like Now Playing so its white and grey text keeps 4.5:1:
 * the range, the Sonic DNA identity, the top song's cover, time heard, the top artist and the top five songs. TalkBack reads it as one summary.
 */
@Composable
fun StatsShareCard(
    stats: ListeningStats,
    range: StatsRange,
    modifier: Modifier = Modifier,
    equaliser: EqualiserSettings = EqualiserSettings(),
) {
    val top = stats.topSongs.take(CARD_SONGS)
    val artist = stats.topArtists.firstOrNull()
    val dna = remember(stats, equaliser) { computeSonicDna(stats, equaliser) }
    val heading = stringResource(R.string.library_share_heading, range.displayName())
    val summary = listOfNotNull(
        heading,
        stringResource(R.string.library_share_sonic_dna_summary, dna.archetype, dna.chronotype),
        stringResource(R.string.library_share_listened_summary, formatListening(stats.listenedMs)),
        artist?.let { stringResource(R.string.library_share_top_artist_summary, it.name) },
        stringResource(
            R.string.library_share_top_songs_summary,
            top.mapIndexed { i, song -> stringResource(R.string.library_share_song_entry, i + 1, song.track.title, song.track.artist) }.joinToString("; "),
        ),
    ).joinToString(". ")
    Box(
        modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(SitaraRadius.Artwork))
            .testTag("stats-share-card").clearAndSetSemantics { contentDescription = summary },
    ) {
        top.firstOrNull()?.let { ArtworkBackdrop(it.track.artwork, Modifier.fillMaxSize()) }
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(SitaraIcons.Star, null, tint = SitaraColors.StageContent, modifier = Modifier.size(16.dp))
                Text(heading, style = MaterialTheme.typography.labelLarge, color = SitaraColors.StageSecondary)
            }
            Row(
                Modifier
                    .padding(top = 8.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.12f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.28f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    dna.archetype,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = SitaraColors.StageContent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "· ${dna.chronotype} · ${dna.soundSignature}",
                    style = MaterialTheme.typography.labelSmall,
                    color = SitaraColors.StageSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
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
                    Text(
                        "${i + 1}", style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageSecondary,
                        textAlign = TextAlign.End, modifier = Modifier.width(20.dp).padding(end = 8.dp),
                    )
                    Column {
                        Text(song.track.title, style = MaterialTheme.typography.titleSmall, color = SitaraColors.StageContent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.track.artist, style = MaterialTheme.typography.bodySmall, color = SitaraColors.StageSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
