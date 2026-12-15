package app.sitara.music.core.designsystem

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artwork

val EmptyCollectionArtwork = Artwork(listOf(0xFF34303F.toInt(), 0xFF17151D.toInt()))
val Album.byline: String get() = listOfNotNull(artist, year?.toString()).joinToString(" · ")

@Composable
fun SelectionPill(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val c = MaterialTheme.colorScheme
    Text(
        label,
        modifier.defaultMinSize(minHeight = SitaraSpacing.TouchTarget).clip(CircleShape)
            .background(if (selected) c.primary else c.surfaceContainerHigh).selectable(selected, role = Role.Tab, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        color = if (selected) c.onPrimary else c.onSurfaceVariant, style = MaterialTheme.typography.labelLarge,
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ArtworkTile(
    title: String, subtitle: String, artwork: Artwork, onClick: () -> Unit, modifier: Modifier = Modifier,
    round: Boolean = false, enabled: Boolean = true, onLongClick: (() -> Unit)? = null, covers: List<Artwork>? = null,
) {
    val more = stringResource(R.string.ds_more_options)
    Column(
        modifier.clip(RoundedCornerShape(topStart = SitaraRadius.Tile, topEnd = SitaraRadius.Tile))
            .combinedClickable(enabled, onClick = onClick, role = Role.Button, onLongClickLabel = onLongClick?.let { more }, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {},
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (covers != null) PlaylistCover(covers, Modifier.fillMaxWidth(), SitaraRadius.Tile) else ArtworkImage(artwork, Modifier.fillMaxWidth(), cornerRadius = if (round) 500.dp else SitaraRadius.Tile)
        Text(title, Modifier.padding(top = 4.dp), color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectionRow(
    title: String, subtitle: String, artwork: Artwork, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, covers: List<Artwork>? = null, onLongClick: (() -> Unit)? = null,
) {
    val preview = stringResource(R.string.ds_preview)
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Cover))
            .combinedClickable(enabled, onClick = onClick, role = Role.Button, onLongClickLabel = onLongClick?.let { preview }, onLongClick = onLongClick)
            .semantics(mergeDescendants = true) {}.padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (covers != null) PlaylistCover(covers, Modifier.size(48.dp), SitaraRadius.Cover) else ArtworkImage(artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
        Column(Modifier.weight(1f)) {
            Text(title, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun PlaylistCover(covers: List<Artwork>, modifier: Modifier, cornerRadius: Dp) {
    if (covers.size < 4) {
        ArtworkImage(covers.firstOrNull() ?: EmptyCollectionArtwork, modifier, cornerRadius = cornerRadius)
        return
    }
    Column(modifier.aspectRatio(1f).clip(RoundedCornerShape(cornerRadius)).testTag("collage")) {
        covers.take(4).chunked(2).forEach { pair -> Row(Modifier.weight(1f)) { pair.forEach { ArtworkImage(it, Modifier.weight(1f), cornerRadius = 0.dp) } } }
    }
}
