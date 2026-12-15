package app.sitara.music.core.model

private const val LOCAL_ID_PREFIX = "local:"
private const val CONTENT_SCHEME = "content://"
private const val TOP_FOLDER = "Phone storage"

fun localTrackId(uri: String): String = LOCAL_ID_PREFIX + uri
fun localUriOf(trackId: String): String? = trackId.takeIf { it.startsWith(LOCAL_ID_PREFIX + CONTENT_SCHEME) }?.removePrefix(LOCAL_ID_PREFIX)
val Track.localUri: String? get() = localUriOf(id)
val Track.isLocal: Boolean get() = localUri != null

data class LocalSong(val track: Track, val folder: String?, val path: String, val trackNumber: Int?, val addedAt: Long)
data class LocalFolder(val uri: String, val name: String, val songCount: Int, val linked: Boolean)

fun List<LocalSong>.matching(query: String): List<Track> {
    val q = query.trim().ifEmpty { return emptyList() }
    return map { it.track }.filter { s -> listOf(s.title, s.artist, s.album).any { it.contains(q, ignoreCase = true) } }
}

data class LocalGroup(
    val key: String,
    val title: String,
    val subtitle: String,
    val artwork: Artwork,
    val songs: List<Track>,
    val addedAt: Long,
    val kind: Kind = Kind.ALBUM,
) {
    enum class Kind { ALBUM, ARTIST, FOLDER }
}

fun List<LocalSong>.albums(): List<LocalGroup> = grouped({ it.track.album.lowercase() }, { it.track.album }) { songs ->
    songs.map { it.track.artist.lowercase() }.distinct().singleOrNull()?.let { songs.first().track.artist } ?: "Various artists"
}

fun List<LocalSong>.artists(): List<LocalGroup> =
    grouped({ it.track.artist.lowercase() }, { it.track.artist }, LocalGroup.Kind.ARTIST) { songCount(it.size) }

fun List<LocalSong>.folders(): List<LocalGroup> = grouped(
    { it.path.substringBeforeLast('/', "").ifEmpty { TOP_FOLDER } },
    { it.path.substringBeforeLast('/', "").substringAfterLast('/').ifEmpty { TOP_FOLDER } },
    LocalGroup.Kind.FOLDER,
) { songCount(it.size) }

private fun songCount(count: Int) = if (count == 1) "1 song" else "$count songs"

private fun List<LocalSong>.grouped(
    key: (LocalSong) -> String,
    title: (LocalSong) -> String,
    kind: LocalGroup.Kind = LocalGroup.Kind.ALBUM,
    subtitle: (List<LocalSong>) -> String,
): List<LocalGroup> = groupBy(key).map { (k, members) ->
    val songs = members.sortedWith(compareBy<LocalSong>({ it.trackNumber ?: Int.MAX_VALUE }, { it.track.title.lowercase() }))
    LocalGroup(
        k, title(members.first()), subtitle(songs),
        songs.firstOrNull { it.track.artwork.imageUrl != null }?.track?.artwork ?: songs.first().track.artwork,
        songs.map { it.track }, members.maxOf { it.addedAt }, kind,
    )
}.sortedByDescending { it.addedAt }
