package app.sitara.music.core.model

enum class DownloadState { WAITING, WAITING_FOR_WIFI, WAITING_FOR_NETWORK, DOWNLOADING, DOWNLOADED, FAILED }

data class SongDownload(val track: Track, val state: DownloadState, val percent: Int?, val bytes: Long, val startTimeMs: Long = 0)

data class DownloadBudget(val usedBytes: Long, val remove: List<SongDownload>) {
    val removeIds: List<String> get() = remove.map { it.track.id }
    val removeBytes: Long get() = remove.sumOf { it.bytes }
    val isNoop: Boolean get() = remove.isEmpty()
}

fun evictionPlan(downloads: List<SongDownload>, capBytes: Long?, protectedTrackId: String? = null): DownloadBudget {
    val complete = downloads.filter { it.state == DownloadState.DOWNLOADED && it.bytes > 0 }
    val used = complete.sumOf { it.bytes }
    if (capBytes == null || capBytes <= 0 || used <= capBytes) return DownloadBudget(used, emptyList())
    var remaining = used
    val remove = buildList {
        for (download in complete.sortedWith(compareBy<SongDownload>({ it.startTimeMs }, { it.track.id }))) {
            if (remaining <= capBytes) break
            if (download.track.id == protectedTrackId) continue
            add(download); remaining -= download.bytes
        }
    }
    return DownloadBudget(used, remove)
}

fun List<Track>.toDownload(states: Map<String, DownloadState>): List<Track> =
    filter { !it.isLocal && states[it.id].let { s -> s == null || s == DownloadState.FAILED } }.distinctBy { it.id }

sealed interface DownloadExport {
    data object Idle : DownloadExport
    data class Working(val done: Int, val total: Int) : DownloadExport
    data class Done(val exported: Int, val withLyrics: Int, val untagged: Int, val skipped: Int, val failures: List<ExportFailure> = emptyList()) : DownloadExport
    data class Failed(val problem: ExportProblem) : DownloadExport
}

enum class ExportProblem { NOTHING_DOWNLOADED, FOLDER_UNWRITABLE }
data class ExportFailure(val title: String, val reason: ExportSkipReason)
enum class ExportSkipReason { INCOMPLETE, DAMAGED, UNSUPPORTED, TOO_LARGE }
