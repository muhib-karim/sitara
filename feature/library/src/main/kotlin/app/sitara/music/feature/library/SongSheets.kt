package app.sitara.music.feature.library

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.CollectionRow
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal

/** What can be done with one song: like it, queue it, put it in a playlist, download it ([download] is where its download stands), share it or see its info. */
@Composable
fun SongActions(
    track: Track,
    liked: Boolean,
    download: DownloadState?,
    onToggleLike: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDownload: () -> Unit,
    onRemoveDownload: () -> Unit,
    onShare: () -> Unit = {},
    onInfo: () -> Unit = {},
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-actions")) {
        SheetTrackHeading(track)
        SheetAction(if (liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, stringResource(if (liked) R.string.library_unlike else R.string.library_like), onToggleLike)
        SheetAction(SitaraIcons.Next, stringResource(R.string.library_play_next), onPlayNext)
        SheetAction(SitaraIcons.Queue, stringResource(R.string.library_add_to_queue), onAddToQueue)
        SheetAction(SitaraIcons.Add, stringResource(R.string.library_add_to_playlist), onAddToPlaylist)
        // A song on the phone is already a file; there is nothing to download.
        if (!track.isLocal) {
            when (download) {
                null, DownloadState.FAILED -> SheetAction(SitaraIcons.Download, stringResource(R.string.library_download), onDownload)
                DownloadState.DOWNLOADED -> SheetAction(SitaraIcons.Delete, stringResource(R.string.library_remove_download), onRemoveDownload)
                else -> SheetAction(SitaraIcons.Close, stringResource(R.string.library_cancel_download), onRemoveDownload)
            }
            SheetAction(SitaraIcons.Share, stringResource(R.string.library_share), onShare)
        }
        SheetAction(SitaraIcons.Info, stringResource(R.string.library_song_info), onInfo, Modifier.testTag("song-info"))
    }
}

/** Picks a playlist for [track], or names a new one that starts with it. */
@Composable
fun AddToPlaylist(track: Track, playlists: List<PlaylistSummary>, onPick: (PlaylistSummary) -> Unit, onCreate: (name: String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp).testTag("playlist-picker")) {
        SheetTrackHeading(track)
        Text(stringResource(R.string.library_add_to_playlist), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedTextField(name, { name = it.take(MAX_NAME_LENGTH) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.library_new_playlist)) })
            if (name.isNotBlank()) PillButton(stringResource(R.string.library_create), { onCreate(name.trim()) })
        }
        if (playlists.isEmpty()) {
            LibraryMessage(stringResource(R.string.library_no_playlists))
        } else {
            LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                items(playlists, key = { it.id }) { playlist ->
                    CollectionRow(
                        playlist.name, songCount(playlist.songCount), EmptyCollectionArtwork, { onPick(playlist) },
                        Modifier.padding(horizontal = SitaraSpacing.Gutter), covers = playlist.covers,
                    )
                }
            }
        }
    }
}

@Composable
private fun SheetTrackHeading(track: Track) {
    Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(track.title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (track.album.isNotBlank()) Text(track.album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun SheetAction(icon: ImageVector, label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = SitaraSpacing.Gutter),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
    }
}
