package app.sitara.music.feature.library

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatBytes
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.designsystem.ArtworkBackdrop
import app.sitara.music.core.designsystem.ArtworkImage
import app.sitara.music.core.designsystem.ArtworkTile
import app.sitara.music.core.designsystem.CollectionRow
import app.sitara.music.core.designsystem.EmptyCollectionArtwork
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.dragHandle
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.designsystem.previewOnLongClick
import app.sitara.music.core.designsystem.rememberReorderState
import app.sitara.music.core.designsystem.reorderableRow
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.ArtistPage
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.model.shareTarget
import app.sitara.music.core.model.toDownload
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private const val PREVIEW_SONGS = 5
private enum class PlaylistDialog { NONE, RENAME, DELETE }

sealed interface DetailState {
    data object Loading : DetailState
    data object Failed : DetailState
    data class ArtistReady(val page: ArtistPage) : DetailState
    data class AlbumReady(val album: Album) : DetailState
    data class PlaylistReady(val playlist: Playlist) : DetailState
    data class LikedReady(val tracks: List<Track>) : DetailState
    data class UserPlaylistReady(val playlist: UserPlaylist) : DetailState
    data object Gone : DetailState
}

fun DetailState.songs(): List<Track>? = when (this) { is DetailState.AlbumReady -> album.tracks; is DetailState.PlaylistReady -> playlist.tracks; is DetailState.ArtistReady -> page.topSongs; is DetailState.UserPlaylistReady -> playlist.tracks; is DetailState.LikedReady -> tracks; else -> null }

@Composable fun DetailScreen(state: DetailState, settings: SitaraSettings, saved: SavedIds, library: LibraryActions, onBack: () -> Unit, onRetry: () -> Unit, onPlay: (tracks: List<Track>, index: Int) -> Unit, onShuffle: (List<Track>) -> Unit, onArtist: (artistId: String) -> Unit, onAlbum: (albumId: String) -> Unit, onTrackMenu: (Track) -> Unit, contentPadding: PaddingValues, onShare: (ShareTarget) -> Unit = {}) {
    var dialog by rememberSaveable { mutableStateOf(PlaylistDialog.NONE) }; val reorder = rememberReorderState()
    var entries by remember(state) { mutableStateOf((state as? DetailState.UserPlaylistReady)?.playlist?.let { it.entryIds.zip(it.tracks) }.orEmpty()) }
    if (state is DetailState.UserPlaylistReady) {
        when (dialog) {
            PlaylistDialog.NONE -> Unit
            PlaylistDialog.RENAME -> PlaylistNameSheet(stringResource(R.string.library_rename_playlist), state.playlist.name, stringResource(R.string.library_save), { dialog = PlaylistDialog.NONE; library.renamePlaylist(state.playlist.id, it) }) { dialog = PlaylistDialog.NONE }
            PlaylistDialog.DELETE -> DeletePlaylistSheet(state.playlist.name, { dialog = PlaylistDialog.NONE; onBack(); library.deletePlaylist(state.playlist.id) }) { dialog = PlaylistDialog.NONE }
        }
    }
    LazyColumn(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).testTag("detail-content"), contentPadding = contentPadding) {
        when (state) {
            DetailState.Loading -> item("loading") { PageMessage(stringResource(R.string.library_page_loading), onBack) }
            DetailState.Failed -> item("failed") { PageMessage(stringResource(R.string.library_page_failed), onBack) { PillButton(stringResource(R.string.library_try_again), onRetry) } }
            DetailState.Gone -> item("gone") { PageMessage(stringResource(R.string.library_playlist_gone), onBack) }
            is DetailState.ArtistReady -> {
                val p = state.page; val songs = p.topSongs
                item("header") { DetailHeader(p.artist.artwork, p.artist.name, stringResource(R.string.library_artist), artistSummary(p), null, songs, settings, onBack, onPlay, onShuffle, true, p.artist.shareTarget(), onShare) { val s = p.artist.id in saved.artists; SaveButton(s) { library.setSaved(p.artist, !s) } } }
                if (songs.isEmpty() && p.releases.isEmpty()) item("empty") { EmptyMessage(stringResource(R.string.library_artist_empty)) }
                if (songs.isNotEmpty()) { item("songs-heading") { SectionHeader(stringResource(R.string.library_top_songs), Modifier.padding(top = 16.dp)) }; trackRows(songs, saved.downloads, onPlay, onTrackMenu) }
                if (p.releases.isNotEmpty()) {
                    item("releases-heading") { SectionHeader(stringResource(R.string.library_albums_and_singles), Modifier.padding(top = 16.dp)) }
                    item("releases") { LazyRow(contentPadding = PaddingValues(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) { items(p.releases, key = { it.id }) { a -> ArtworkTile(a.title, a.year?.toString() ?: stringResource(R.string.library_album), a.artwork, { onAlbum(a.id) }, Modifier.width(156.dp), onLongClick = previewOnLongClick(a.preview())) } } }
                }
            }
            is DetailState.AlbumReady -> { val a = state.album; item("header") { DetailHeader(a.artwork, a.title, listOfNotNull(stringResource(R.string.library_album), a.year?.toString()).joinToString(" · "), a.artist, a.artistId?.let { id -> { onArtist(id) } }, a.tracks, settings, onBack, onPlay, onShuffle, share = a.shareTarget(), onShare = onShare) { val s = a.id in saved.albums; SaveButton(s) { library.setSaved(a, !s) }; DownloadAllButton(a.tracks, saved.downloads, library) } }; collectionTracks(a.tracks, saved.downloads, R.string.library_album_empty, onPlay, onTrackMenu) }
            is DetailState.PlaylistReady -> { val p = state.playlist; item("header") { DetailHeader(p.artwork, p.title, stringResource(R.string.library_playlist), p.curator.ifEmpty { p.description }, null, p.tracks, settings, onBack, onPlay, onShuffle, share = p.shareTarget(), onShare = onShare) { DownloadAllButton(p.tracks, saved.downloads, library) } }; collectionTracks(p.tracks, saved.downloads, R.string.library_playlist_empty, onPlay, onTrackMenu) }
            is DetailState.LikedReady -> item("header") { DetailHeader(state.tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, stringResource(R.string.library_liked_songs), stringResource(R.string.library_your_library), "", null, state.tracks, settings, onBack, onPlay, onShuffle) { DownloadAllButton(state.tracks, saved.downloads, library) } }.also { collectionTracks(state.tracks, saved.downloads, R.string.library_liked_empty, onPlay, onTrackMenu) }
            is DetailState.UserPlaylistReady -> {
                val p = state.playlist; val tracks = entries.map { it.second }
                item("header") { DetailHeader(tracks.firstOrNull()?.artwork ?: EmptyCollectionArtwork, p.name, stringResource(R.string.library_your_playlist), "", null, tracks, settings, onBack, onPlay, onShuffle) { PillButton(stringResource(R.string.library_rename), { dialog = PlaylistDialog.RENAME }, primary = false); PillButton(stringResource(R.string.library_delete), { dialog = PlaylistDialog.DELETE }, primary = false); DownloadAllButton(tracks, saved.downloads, library) } }
                if (entries.isEmpty()) {
                    item("empty") { EmptyMessage(stringResource(R.string.library_user_playlist_empty)) }
                } else {
                    songsHeading(tracks); val move = { from: Int, to: Int -> entries = entries.toMutableList().apply { add(to, removeAt(from)) }; library.movePlaylistEntry(p.id, from, to) }
                    itemsIndexed(entries, key = { _, e -> "entry-${e.first}" }) { i, (entryId, track) ->
                        TrackRow(track, { onPlay(tracks, i) }, Modifier.reorderableRow(reorder, i, entries.size, move), onMore = { onTrackMenu(track) }) {
                            if (saved.downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge()
                            IconButton({ library.removePlaylistEntry(p.id, entryId) }) { Icon(SitaraIcons.Close, stringResource(R.string.library_remove_from_playlist, track.title), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                            Icon(SitaraIcons.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(48.dp).dragHandle(reorder, i, entries.size, move).padding(12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun SaveButton(saved: Boolean, onToggle: () -> Unit) { val st = stringResource(if (saved) R.string.library_in_your_library else R.string.library_not_in_your_library); PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onToggle, Modifier.semantics { stateDescription = st }, primary = false) }
@Composable private fun DownloadAllButton(tracks: List<Track>, downloads: Map<String, DownloadState>, library: LibraryActions) { if (tracks.toDownload(downloads).isNotEmpty()) PillButton(stringResource(R.string.library_download_all), { library.download(tracks) }, primary = false) }
@Composable private fun DownloadedBadge() = Icon(SitaraIcons.Downloaded, stringResource(R.string.library_downloaded), Modifier.padding(horizontal = 4.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
@Composable private fun artistSummary(page: ArtistPage) = listOfNotNull(page.topSongs.size.takeIf { it > 0 }?.let { songCount(it) }, page.releases.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.library_release_count, it, it) }).joinToString(" · ")
private fun LazyListScope.collectionTracks(tracks: List<Track>, downloads: Map<String, DownloadState>, @StringRes emptyText: Int, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) { if (tracks.isEmpty()) item("empty") { EmptyMessage(stringResource(emptyText)) } else { songsHeading(tracks); trackRows(tracks, downloads, onPlay, onTrackMenu) } }
private fun LazyListScope.songsHeading(tracks: List<Track>) = item("songs-heading") { SectionHeader(stringResource(R.string.library_songs), subtitle = stringResource(R.string.library_joined, songCount(tracks.size), formatDuration(tracks.sumOf { it.durationMs })), modifier = Modifier.padding(top = 16.dp)) }
private fun LazyListScope.trackRows(tracks: List<Track>, downloads: Map<String, DownloadState>, onPlay: (List<Track>, Int) -> Unit, onTrackMenu: (Track) -> Unit) = itemsIndexed(tracks, key = { i, t -> "track-${t.id}-$i" }) { index, track -> TrackRow(track, { onPlay(tracks, index) }, onMore = { onTrackMenu(track) }) { if (downloads[track.id] == DownloadState.DOWNLOADED) DownloadedBadge(); if (track.durationMs > 0) Text(formatDuration(track.durationMs), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) } }

@OptIn(ExperimentalLayoutApi::class)
@Composable private fun DetailHeader(artwork: Artwork, title: String, kind: String, subtitle: String, onSubtitle: (() -> Unit)?, tracks: List<Track>, settings: SitaraSettings, onBack: () -> Unit, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, round: Boolean = false, share: ShareTarget? = null, onShare: (ShareTarget) -> Unit = {}, actions: @Composable () -> Unit = {}) = SitaraTheme(settings, nowPlaying = artwork, dark = true) {
    Box(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter).clip(RoundedCornerShape(SitaraRadius.Artwork))) {
        ArtworkBackdrop(artwork, Modifier.matchParentSize())
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth()) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack); Spacer(Modifier.weight(1f)); if (share != null) GlassIconButton(SitaraIcons.Share, stringResource(R.string.library_share_page, title), { onShare(share) }) }
            ArtworkImage(artwork, Modifier.size(152.dp).align(Alignment.CenterHorizontally), cornerRadius = if (round) 76.dp else SitaraRadius.Tile)
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.semantics { heading() }); Text(kind, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
            if (subtitle.isNotEmpty()) { val open = stringResource(R.string.library_open_artist); Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium, modifier = onSubtitle?.let { Modifier.minimumInteractiveComponentSize().clickable(role = Role.Button, onClickLabel = open, onClick = it) } ?: Modifier) }
            LibraryFlowRow(gap = 12.dp) { if (tracks.isNotEmpty()) { PillButton(stringResource(R.string.library_play_all), { onPlay(tracks, 0) }); PillButton(stringResource(R.string.library_shuffle), { onShuffle(tracks) }, primary = false) }; actions() }
        }
    } }

@Composable private fun PageMessage(message: String, onBack: () -> Unit, action: @Composable () -> Unit = {}) = Column(Modifier.padding(horizontal = 12.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) { GlassIconButton(SitaraIcons.Back, stringResource(R.string.library_back), onBack); Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() }); Box(Modifier.padding(horizontal = 8.dp)) { action() } }
@Composable private fun EmptyMessage(text: String) = Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(SitaraSpacing.Gutter))

@OptIn(ExperimentalLayoutApi::class)
@Composable fun CollectionPreviewSheet(preview: CollectionPreview, state: DetailState, onPlay: (List<Track>, Int) -> Unit, onShuffle: (List<Track>) -> Unit, onOpen: () -> Unit, onRetry: () -> Unit, onShare: (() -> Unit)?, saved: Boolean = false, onSave: (() -> Unit)? = null) {
    val songs = state.songs()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("collection-preview")) {
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            ArtworkImage(preview.artwork, Modifier.size(72.dp), cornerRadius = if (preview.kind == CollectionPreview.Kind.ARTIST) 36.dp else SitaraRadius.Cover); Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) { Text(preview.title, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { heading() }); Text(preview.subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        LibraryFlowRow(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), gap = 12.dp) {
            if (!songs.isNullOrEmpty()) { PillButton(stringResource(R.string.library_play), { onPlay(songs, 0) }); PillButton(stringResource(R.string.library_shuffle), { onShuffle(songs) }, primary = false) }
            if (onSave != null) PillButton(stringResource(if (saved) R.string.library_saved else R.string.library_save), onSave, primary = false)
            PillButton(stringResource(R.string.library_open), onOpen, primary = false); if (onShare != null) PillButton(stringResource(R.string.library_share), onShare, primary = false)
        }
        when {
            state == DetailState.Gone -> Text(stringResource(R.string.library_preview_gone), modifier = Modifier.padding(SitaraSpacing.Gutter), color = MaterialTheme.colorScheme.onSurfaceVariant)
            state == DetailState.Failed -> Column(Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text(stringResource(R.string.library_preview_failed), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); PillButton(stringResource(R.string.library_try_again), onRetry, primary = false) }
            songs == null || songs.isEmpty() -> Text(stringResource(if (songs == null) R.string.library_preview_loading else R.string.library_preview_empty), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 12.dp))
            else -> songs.take(PREVIEW_SONGS).forEachIndexed { i, t -> TrackRow(t, { onPlay(songs, i) }, moreButton = false) }
        }
        if (songs != null && songs.size > PREVIEW_SONGS) Text(stringResource(R.string.library_preview_more, songs.size - PREVIEW_SONGS), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
    }
}

private data class MenuAction(val icon: ImageVector, @StringRes val label: Int, val onClick: () -> Unit, val tag: String? = null)

@Composable fun SongActions(track: Track, liked: Boolean, download: DownloadState?, onToggleLike: () -> Unit, onPlayNext: () -> Unit, onAddToQueue: () -> Unit, onAddToPlaylist: () -> Unit, onDownload: () -> Unit, onRemoveDownload: () -> Unit, onShare: () -> Unit = {}, onInfo: () -> Unit = {}) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-actions")) {
        SheetTrackHeading(track)
        listOfNotNull(
            MenuAction(if (liked) SitaraIcons.HeartFilled else SitaraIcons.Heart, if (liked) R.string.library_unlike else R.string.library_like, onToggleLike),
            MenuAction(SitaraIcons.Next, R.string.library_play_next, onPlayNext), MenuAction(SitaraIcons.Queue, R.string.library_add_to_queue, onAddToQueue), MenuAction(SitaraIcons.Add, R.string.library_add_to_playlist, onAddToPlaylist),
            if (track.isLocal) null else when (download) { null, DownloadState.FAILED -> MenuAction(SitaraIcons.Download, R.string.library_download, onDownload); DownloadState.DOWNLOADED -> MenuAction(SitaraIcons.Delete, R.string.library_remove_download, onRemoveDownload); else -> MenuAction(SitaraIcons.Close, R.string.library_cancel_download, onRemoveDownload) },
            if (track.isLocal) null else MenuAction(SitaraIcons.Share, R.string.library_share, onShare),
            MenuAction(SitaraIcons.Info, R.string.library_song_info, onInfo, "song-info"),
        ).forEach { a -> Row((a.tag?.let { Modifier.testTag(it) } ?: Modifier).fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button, onClick = a.onClick).padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) { Icon(a.icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant); Text(stringResource(a.label), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface) } }
    }

@Composable fun AddToPlaylist(track: Track, playlists: List<PlaylistSummary>, onPick: (PlaylistSummary) -> Unit, onCreate: (name: String) -> Unit) = rememberSaveable { mutableStateOf("") }.let { name ->
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 8.dp).testTag("playlist-picker")) {
        SheetTrackHeading(track); Text(stringResource(R.string.library_add_to_playlist), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { OutlinedTextField(name.value, { name.value = it.take(MAX_NAME_LENGTH) }, Modifier.weight(1f), singleLine = true, label = { Text(stringResource(R.string.library_new_playlist)) }); if (name.value.isNotBlank()) PillButton(stringResource(R.string.library_create), { onCreate(name.value.trim()) }) }
        if (playlists.isEmpty()) LibraryMessage(stringResource(R.string.library_no_playlists)) else LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) { items(playlists, key = { it.id }) { p -> CollectionRow(p.name, songCount(p.songCount), EmptyCollectionArtwork, { onPick(p) }, Modifier.padding(horizontal = SitaraSpacing.Gutter), covers = p.covers) } }
    }
}

@Composable private fun SheetTrackHeading(track: Track) = Row(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    ArtworkImage(track.artwork, Modifier.size(48.dp), cornerRadius = SitaraRadius.Cover); Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) { Text(track.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(track.artist, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis); if (track.album.isNotBlank()) Text(track.album, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

data class TrackFacts(val title: String, val artist: String, val album: String? = null, val source: String, val format: String? = null, val size: String? = null, val plays: String? = null, val lastPlayed: String? = null)
fun trackFacts(track: Track, source: String, format: StreamFormat? = null, sizeBytes: Long? = null, plays: String? = null, lastPlayed: String? = null) = TrackFacts(track.title.trim(), track.artist.trim(), track.album.trim().ifBlank { null }, source.trim(), format?.label?.trim()?.ifBlank { null }, sizeBytes?.takeIf { it > 0 }?.let(::formatBytes), plays?.trim()?.ifBlank { null }, lastPlayed?.trim()?.ifBlank { null })
@Composable fun songSourceLabel(local: Boolean) = stringResource(if (local) R.string.library_info_on_this_phone else R.string.library_info_youtube_music)
@Composable fun playsLabel(count: Int) = pluralStringResource(R.plurals.library_play_count, count, count)
fun lastPlayedLabel(atMs: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String = Instant.ofEpochMilli(atMs).atZone(zone).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))

@Composable fun TrackInfoSheet(facts: TrackFacts) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 8.dp).testTag("song-info-sheet")) {
    Column(Modifier.fillMaxWidth().padding(horizontal = SitaraSpacing.Gutter, vertical = 8.dp)) { Text(facts.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface); Text(facts.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    listOfNotNull(
        facts.album?.let { Triple(R.string.library_info_album, it, "album") }, Triple(R.string.library_info_source, facts.source, "source"),
        facts.format?.let { Triple(R.string.library_info_format, it, "format") }, facts.size?.let { Triple(R.string.library_info_size, it, "size") },
        (facts.plays ?: if (facts.lastPlayed == null) stringResource(R.string.library_info_not_played) else null)?.let { Triple(R.string.library_info_plays, it, "plays") },
        facts.lastPlayed?.let { Triple(R.string.library_info_last_played, it, "last-played") },
    ).forEach { (l, v, tag) -> Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}.padding(horizontal = SitaraSpacing.Gutter, vertical = 10.dp).testTag("song-info-$tag"), horizontalArrangement = Arrangement.spacedBy(16.dp)) { Text(stringResource(l), Modifier.width(104.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.End) } }
}
