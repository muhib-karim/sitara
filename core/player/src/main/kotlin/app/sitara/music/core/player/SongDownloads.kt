package app.sitara.music.core.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.evictionPlan
import app.sitara.music.source.api.StreamResolver
import java.io.File
import java.util.concurrent.Executor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
class SongDownloads(private val context: Context, resolver: StreamResolver, private val scope: CoroutineScope, wifiOnly: Flow<Boolean>) {
    private val database = StandaloneDatabaseProvider(context)
    val cache: Cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), database)
    val manager: DownloadManager = DownloadManager(
        context, database, cache,
        ResolvingDataSource.Factory(DefaultDataSource.Factory(context), StreamUriResolver(resolver, ::storedTrack)), Executor(Runnable::run),
    ).apply { requirements = requirementsFor(true) }

    private val _songs = MutableStateFlow<List<SongDownload>>(emptyList())
    val songs: StateFlow<List<SongDownload>> = _songs.asStateFlow()
    private var downloads = emptyMap<String, Download>()
    private var progressJob: Job? = null

    init {
        manager.addListener(
            object : DownloadManager.Listener {
                override fun onInitialized(downloadManager: DownloadManager) { scope.launch { loadStored() } }
                override fun onDownloadChanged(downloadManager: DownloadManager, download: Download, finalException: Exception?) = update(downloads + (download.request.id to download))
                override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) = update(downloads - download.request.id)
                override fun onRequirementsStateChanged(downloadManager: DownloadManager, requirements: Requirements, notMetRequirements: Int) = publish()
            },
        )
        scope.launch { wifiOnly.collect { manager.requirements = requirementsFor(it) } }
    }

    fun download(tracks: List<Track>) = tracks.forEach { t ->
        val req = DownloadRequest.Builder(t.id, StreamUriResolver.uriFor(t.id)).setData(DownloadedTrack.encode(t)).build()
        DownloadService.sendAddDownload(context, SitaraDownloadService::class.java, req, false)
    }

    fun remove(trackId: String) = DownloadService.sendRemoveDownload(context, SitaraDownloadService::class.java, trackId, false)
    fun removeAll() = DownloadService.sendRemoveAllDownloads(context, SitaraDownloadService::class.java, false)

    suspend fun enforceCap(capBytes: Long?, protectedTrackId: String?) {
        val plan = evictionPlan(_songs.value, capBytes, protectedTrackId)
        if (!plan.isNoop) { plan.removeIds.forEach(::remove); update(downloads - plan.removeIds.toSet()) }
    }

    suspend fun downloaded(): List<Track> = withContext(Dispatchers.IO) {
        manager.downloadIndex.getDownloads(Download.STATE_COMPLETED).use { c -> buildList { while (c.moveToNext()) add(c.download) } }
    }.sortedByDescending { it.startTimeMs }.mapNotNull { DownloadedTrack.decode(it.request.data) }

    suspend fun readWhole(trackId: String): ByteArray? = withContext(Dispatchers.IO) { readWholeDownload(cache, trackId) }
    fun resumeUnfinished() = DownloadService.start(context, SitaraDownloadService::class.java)

    private suspend fun loadStored() {
        val stored = withContext(Dispatchers.IO) {
            manager.downloadIndex.getDownloads().use { c -> buildMap { while (c.moveToNext()) put(c.download.request.id, c.download) } }
        }
        update(stored + downloads)
    }

    private fun update(next: Map<String, Download>) {
        downloads = next; publish()
        val downloading = next.values.any { it.state == Download.STATE_DOWNLOADING }
        if (downloading && progressJob == null) {
            progressJob = scope.launch {
                while (true) { delay(1_000L); downloads = downloads + manager.currentDownloads.associateBy { it.request.id }; publish() }
            }
        } else if (!downloading) {
            progressJob?.cancel(); progressJob = null
        }
    }

    private fun publish() {
        val notMet = manager.notMetRequirements
        _songs.value = downloads.values.filter { it.state != Download.STATE_REMOVING }.sortedByDescending { it.startTimeMs }.mapNotNull { d ->
            DownloadedTrack.decode(d.request.data)?.let { SongDownload(it, downloadState(d.state, notMet), downloadPercent(d.percentDownloaded), d.bytesDownloaded, d.startTimeMs) }
        }
    }

    private fun storedTrack(id: String): Track? = manager.downloadIndex.getDownload(id)?.request?.data?.let(DownloadedTrack::decode)
    private fun requirementsFor(wifiOnly: Boolean) = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
}
