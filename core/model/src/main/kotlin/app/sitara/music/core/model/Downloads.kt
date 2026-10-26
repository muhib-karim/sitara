package app.sitara.music.core.model

/** Where a song's download stands. */
enum class DownloadState {
    WAITING,
    WAITING_FOR_WIFI,
    WAITING_FOR_NETWORK,
    DOWNLOADING,
    DOWNLOADED,
    FAILED,
}

/**
 * A song kept, or on its way to being kept, on the device for offline play. [percent] is null until the size is known.
 * [startTimeMs] is Media3's download start time, the age order a storage cap evicts in.
 */
data class SongDownload(
    val track: Track,
    val state: DownloadState,
    val percent: Int?,
    val bytes: Long,
    val startTimeMs: Long = 0,
)

/** What a cap wants removed: [usedBytes] is the space whole, known-size downloads take now. */
data class DownloadBudget(
    val usedBytes: Long,
    val remove: List<SongDownload>,
) {
    val removeIds: List<String> get() = remove.map { it.track.id }
    val removeBytes: Long get() = remove.sumOf { it.bytes }
    val isNoop: Boolean get() = remove.isEmpty()
}

/**
 * The downloads to remove to bring [downloads] under [capBytes], oldest first. Incomplete and unknown-size
 * downloads are never chosen, and neither is [protectedTrackId] (the song playing now). A null, zero or negative cap
 * means no cap. Nothing is removed when the downloads already fit.
 */
fun evictionPlan(downloads: List<SongDownload>, capBytes: Long?, protectedTrackId: String? = null): DownloadBudget {
    val complete = downloads.filter { it.state == DownloadState.DOWNLOADED && it.bytes > 0 }
    val used = complete.sumOf { it.bytes }
    if (capBytes == null || capBytes <= 0 || used <= capBytes) return DownloadBudget(used, emptyList())

    val oldestFirst = complete.sortedWith(compareBy<SongDownload>({ it.startTimeMs }, { it.track.id }))
    var remaining = used
    val remove = buildList {
        for (download in oldestFirst) {
            if (remaining <= capBytes) break
            if (download.track.id == protectedTrackId) continue
            add(download)
            remaining -= download.bytes
        }
    }
    return DownloadBudget(used, remove)
}

/** The songs in this list that are neither downloaded nor on their way (a failed one is tried again), each once; songs on the phone are already there. */
fun List<Track>.toDownload(states: Map<String, DownloadState>): List<Track> =
    filter { !it.isLocal && states[it.id].let { state -> state == null || state == DownloadState.FAILED } }.distinctBy { it.id }

/** Downloads copied out as tagged files to a folder the listener picked. */
sealed interface DownloadExport {
    data object Idle : DownloadExport

    data class Working(val done: Int, val total: Int) : DownloadExport

    /**
     * [exported] files written, [withLyrics] of them with an .lrc beside them, [untagged] copied as they were (a format
     * the exporter cannot tag), [skipped] not exported because their download is not whole.
     */
    data class Done(val exported: Int, val withLyrics: Int, val untagged: Int, val skipped: Int, val failures: List<ExportFailure> = emptyList()) : DownloadExport

    data class Failed(val problem: ExportProblem) : DownloadExport
}

enum class ExportProblem { NOTHING_DOWNLOADED, FOLDER_UNWRITABLE }

/** Per-song failures do not stop the remaining songs from exporting. */
data class ExportFailure(val title: String, val reason: ExportSkipReason)
enum class ExportSkipReason { INCOMPLETE, DAMAGED, UNSUPPORTED, TOO_LARGE }
