package app.sitara.music.core.designsystem

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.model.Track

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    if (action == null) {
        SectionTitle(title, subtitle, modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    } else {
        Row(modifier.padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SectionTitle(title, subtitle, Modifier.weight(1f)); action()
        }
    }
}

@Composable
fun HeaderAction(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, description: String? = null) = Text(
    label,
    modifier.defaultMinSize(SitaraSpacing.TouchTarget, SitaraSpacing.TouchTarget).clip(CircleShape)
        .clickable(role = Role.Button, onClick = onClick).semantics { if (description != null) contentDescription = description }
        .padding(horizontal = 12.dp, vertical = 14.dp),
    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge,
)

@Composable
private fun SectionTitle(title: String, subtitle: String?, modifier: Modifier) = Column(modifier) {
    Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onBackground, style = SectionStyle)
    if (subtitle != null) Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun LargeTitle(title: String, modifier: Modifier = Modifier) = Text(
    title,
    modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.displaySmall,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(
    track: Track, onClick: () -> Unit, modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
    onMore: (() -> Unit)? = null, moreButton: Boolean = true, trailing: (@Composable () -> Unit)? = null,
) {
    val more = stringResource(R.string.ds_more_options)
    val desc = stringResource(R.string.ds_track_by, track.title, track.artist)
    Row(
        modifier.combinedClickable(role = Role.Button, onClick = onClick, onLongClickLabel = onMore?.let { more }, onLongClick = onMore)
            .semantics(mergeDescendants = true) {
                contentDescription = desc
                if (onMore != null) customActions = listOf(CustomAccessibilityAction(more) { onMore(); true })
            }.padding(contentPadding),
        horizontalArrangement = Arrangement.Start, verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = 8.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
            Text(track.artist, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        trailing?.invoke()
        if (onMore != null && moreButton) IconButton(onClick = onMore) { Icon(SitaraIcons.More, stringResource(R.string.ds_more_options_for, track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
