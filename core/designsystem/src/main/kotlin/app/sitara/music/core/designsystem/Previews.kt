package app.sitara.music.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.CollectionPreview
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.PlaylistSummary

val LocalCollectionPreview = staticCompositionLocalOf<(CollectionPreview) -> Unit> { {} }

fun Album.preview() = CollectionPreview(CollectionPreview.Kind.ALBUM, id, title, byline, artwork)

@Composable
fun Playlist.preview() = CollectionPreview(CollectionPreview.Kind.PLAYLIST, id, title, curator.ifEmpty { stringResource(R.string.ds_playlist) }, artwork)

@Composable
fun Artist.preview() = CollectionPreview(CollectionPreview.Kind.ARTIST, id, name, stringResource(R.string.ds_artist), artwork)

@Composable
fun PlaylistSummary.preview() = CollectionPreview(CollectionPreview.Kind.OWN_PLAYLIST, id.toString(), name, stringResource(R.string.ds_your_playlist), covers.firstOrNull() ?: EmptyCollectionArtwork)

@Composable
fun previewOnLongClick(preview: CollectionPreview): () -> Unit = LocalCollectionPreview.current.let { open -> { open(preview) } }
