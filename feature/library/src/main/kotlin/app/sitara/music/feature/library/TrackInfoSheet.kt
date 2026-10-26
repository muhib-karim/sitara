package app.sitara.music.feature.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatBytes
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/**
 * What the song info sheet says about one song, already worded: every value is ready to show and
 * a null row is left out. The sheet therefore knows nothing about repositories or formats.
 */
data class TrackFacts(
    val title: String,
    val artist: String,
    val album: String? = null,
    val source: String,
    val format: String? = null,
    val size: String? = null,
    val plays: String? = null,
    val lastPlayed: String? = null,
)

/**
 * [track]'s facts: [source] names the service or says the song is on this phone, [format] is what
 * the stream reports, [sizeBytes] is the downloaded copy's size, and [plays]/[lastPlayed] are
 * already-worded history. Blank or unknown values become null, never "null" or a raw byte count.
 */
fun trackFacts(
    track: Track,
    source: String,
    format: StreamFormat? = null,
    sizeBytes: Long? = null,
    plays: String? = null,
    lastPlayed: String? = null,
): TrackFacts = TrackFacts(
    title = track.title.trim(),
    artist = track.artist.trim(),
    album = track.album.trim().ifBlank { null },
    source = source.trim(),
    format = format?.label?.trim()?.ifBlank { null },
    size = sizeBytes?.takeIf { it > 0 }?.let(::formatBytes),
    plays = plays?.trim()?.ifBlank { null },
    lastPlayed = lastPlayed?.trim()?.ifBlank { null },
)

/** Where a song plays from, named for the listener: a catalogue service or this phone. */
@Composable
fun songSourceLabel(local: Boolean): String =
    stringResource(if (local) R.string.library_info_on_this_phone else R.string.library_info_youtube_music)

/** How often a song was played, e.g. "9 plays", in the listener's language. */
@Composable
fun playsLabel(count: Int): String = pluralStringResource(R.plurals.library_play_count, count, count)

/** A played-at time as a date in the listener's language, e.g. "26 Oct 2026". */
fun lastPlayedLabel(atMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
    Instant.ofEpochMilli(atMs).atZone(zone).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

/** A song's facts, one label and value per row; rows with nothing to say are left out. */
@Composable
fun TrackInfoSheet(facts: TrackFacts) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-info-sheet"),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp)) {
            Text(
                facts.title,
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(facts.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        facts.album?.let { InfoRow(R.string.library_info_album, it, "album") }
        InfoRow(R.string.library_info_source, facts.source, "source")
        facts.format?.let { InfoRow(R.string.library_info_format, it, "format") }
        facts.size?.let { InfoRow(R.string.library_info_size, it, "size") }
        if (facts.plays != null) {
            InfoRow(R.string.library_info_plays, facts.plays, "plays")
        } else if (facts.lastPlayed == null) {
            InfoRow(R.string.library_info_plays, stringResource(R.string.library_info_not_played), "plays")
        }
        facts.lastPlayed?.let { InfoRow(R.string.library_info_last_played, it, "last-played") }
    }
}

@Composable
private fun InfoRow(label: Int, value: String, tag: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp).testTag("song-info-$tag"),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            stringResource(label),
            Modifier.width(104.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            value,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
        )
    }
}
