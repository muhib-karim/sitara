package app.sitara.music.core.player

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.media.MediaDataSource
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Requirements
import androidx.media3.exoplayer.scheduler.Scheduler
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.evictionPlan
import app.sitara.music.source.api.StreamResolver
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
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

interface DownloadDependencies { val songDownloads: SongDownloads }

@OptIn(UnstableApi::class)
class SitaraDownloadService : DownloadService(2, DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL, "downloads", R.string.downloads_channel_name, 0) {
    private val notifications by lazy { DownloadNotificationHelper(this, "downloads") }
    private val openApp by lazy { packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) } }
    override fun getDownloadManager(): DownloadManager = (application as DownloadDependencies).songDownloads.manager
    override fun getScheduler(): Scheduler? = null
    override fun getForegroundNotification(downloads: List<Download>, notMetRequirements: Int): Notification = notifications.buildProgressNotification(this, R.drawable.ic_download_notification, openApp, null, downloads, notMetRequirements)
}

@OptIn(UnstableApi::class)
internal fun downloadState(state: Int, notMet: Int) = when (state) {
    Download.STATE_COMPLETED -> DownloadState.DOWNLOADED; Download.STATE_FAILED -> DownloadState.FAILED; Download.STATE_DOWNLOADING -> DownloadState.DOWNLOADING
    else -> when { (notMet and Requirements.NETWORK_UNMETERED) != 0 -> DownloadState.WAITING_FOR_WIFI; (notMet and Requirements.NETWORK) != 0 -> DownloadState.WAITING_FOR_NETWORK; else -> DownloadState.WAITING }
}
internal fun downloadPercent(pct: Float) = if (pct < 0) null else pct.toInt().coerceIn(0, 100)

internal object DownloadedTrack {
    fun encode(track: Track) = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { o ->
            o.writeByte(1); o.writeUTF(track.id); o.writeUTF(track.title); o.writeUTF(track.artist); o.writeUTF(track.album); o.writeLong(track.durationMs)
            o.writeInt(track.artwork.colors.size); track.artwork.colors.forEach(o::writeInt); o.writeOpt(track.artwork.imageUrl); o.writeBoolean(track.explicit); o.writeOpt(track.artistId)
        }
    }.toByteArray()
    fun decode(data: ByteArray): Track? = try {
        DataInputStream(ByteArrayInputStream(data)).use { inp ->
            if (inp.readByte().toInt() != 1) return null
            val id = inp.readUTF(); val title = inp.readUTF(); val artist = inp.readUTF(); val album = inp.readUTF(); val dur = inp.readLong(); val c = inp.readInt(); if (c !in 1..16) return null
            Track(id, title, artist, album, dur, Artwork(List(c) { inp.readInt() }, inp.readOpt()), explicit = inp.readBoolean(), artistId = inp.readOpt())
        }
    } catch (_: IOException) { null }
    private fun DataOutputStream.writeOpt(v: String?) { writeBoolean(v != null); if (v != null) writeUTF(v) }
    private fun DataInputStream.readOpt() = if (readBoolean()) readUTF() else null
}

@OptIn(UnstableApi::class)
fun readWholeDownload(cache: Cache, trackId: String): ByteArray? { val k = StreamUriResolver.uriFor(trackId).toString(); val l = wholeLength(cache, k)?.takeIf { it <= 160L * 1024 * 1024 } ?: return null; return ByteArray(l.toInt()).let { b -> b.takeIf { readCached(cache, k, 0, b, 0, b.size) == b.size } } }
@OptIn(UnstableApi::class)
fun cachedDownloadSource(cache: Cache, trackId: String): MediaDataSource? {
    val k = StreamUriResolver.uriFor(trackId).toString(); val l = wholeLength(cache, k) ?: return null
    return object : MediaDataSource() { override fun readAt(pos: Long, buf: ByteArray, off: Int, sz: Int) = if (pos >= l) -1 else readCached(cache, k, pos, buf, off, minOf(sz.toLong(), l - pos).toInt()); override fun getSize() = l; override fun close() = Unit }
}
@OptIn(UnstableApi::class) private fun wholeLength(cache: Cache, key: String) = ContentMetadata.getContentLength(cache.getContentMetadata(key)).takeIf { it > 0 && cache.isCached(key, 0, it) }
@OptIn(UnstableApi::class) private fun readCached(cache: Cache, key: String, pos: Long, into: ByteArray, off: Int, sz: Int): Int {
    val src = CacheDataSource(cache, null, CacheDataSource.FLAG_BLOCK_ON_CACHE)
    return try { src.open(DataSpec.Builder().setUri(key).setKey(key).setPosition(pos).setLength(sz.toLong()).build()); var d = 0; while (d < sz) { val r = src.read(into, off + d, sz - d); if (r == C.RESULT_END_OF_INPUT) break; d += r }; d } finally { src.close() }
}

@OptIn(UnstableApi::class)
class SongDownloads(private val context: Context, resolver: StreamResolver, private val scope: CoroutineScope, wifiOnly: Flow<Boolean>) {
    private val database = StandaloneDatabaseProvider(context); val cache: Cache = SimpleCache(File(context.filesDir, "downloads"), NoOpCacheEvictor(), database)
    val manager: DownloadManager = DownloadManager(context, database, cache, ResolvingDataSource.Factory(DefaultDataSource.Factory(context), StreamUriResolver(resolver, ::storedTrack)), Executor(Runnable::run)).apply { requirements = reqFor(true) }
    private val _songs = MutableStateFlow<List<SongDownload>>(emptyList()); val songs: StateFlow<List<SongDownload>> = _songs.asStateFlow()
    private var downloads = emptyMap<String, Download>(); private var progressJob: Job? = null
    init {
        manager.addListener(object : DownloadManager.Listener {
            override fun onInitialized(m: DownloadManager) { scope.launch { val s = withContext(Dispatchers.IO) { m.downloadIndex.getDownloads().use { c -> buildMap { while (c.moveToNext()) put(c.download.request.id, c.download) } } }; update(s + downloads) } }
            override fun onDownloadChanged(m: DownloadManager, d: Download, ex: Exception?) = update(downloads + (d.request.id to d))
            override fun onDownloadRemoved(m: DownloadManager, d: Download) = update(downloads - d.request.id)
            override fun onRequirementsStateChanged(m: DownloadManager, r: Requirements, notMet: Int) = publish()
        })
        scope.launch { wifiOnly.collect { manager.requirements = reqFor(it) } }
    }
    fun download(tracks: List<Track>) = tracks.forEach { t -> DownloadService.sendAddDownload(context, SitaraDownloadService::class.java, DownloadRequest.Builder(t.id, StreamUriResolver.uriFor(t.id)).setData(DownloadedTrack.encode(t)).build(), false) }
    fun remove(trackId: String) = DownloadService.sendRemoveDownload(context, SitaraDownloadService::class.java, trackId, false)
    fun removeAll() = DownloadService.sendRemoveAllDownloads(context, SitaraDownloadService::class.java, false)
    suspend fun enforceCap(capBytes: Long?, protectedTrackId: String?) { val p = evictionPlan(_songs.value, capBytes, protectedTrackId); if (!p.isNoop) { p.removeIds.forEach(::remove); update(downloads - p.removeIds.toSet()) } }
    suspend fun downloaded(): List<Track> = withContext(Dispatchers.IO) { manager.downloadIndex.getDownloads(Download.STATE_COMPLETED).use { c -> buildList { while (c.moveToNext()) add(c.download) } } }.sortedByDescending { it.startTimeMs }.mapNotNull { DownloadedTrack.decode(it.request.data) }
    suspend fun readWhole(trackId: String) = withContext(Dispatchers.IO) { readWholeDownload(cache, trackId) }
    fun resumeUnfinished() = DownloadService.start(context, SitaraDownloadService::class.java)
    private fun update(next: Map<String, Download>) {
        downloads = next; publish(); val active = next.values.any { it.state == Download.STATE_DOWNLOADING }
        if (active && progressJob == null) {
            progressJob = scope.launch { while (true) { delay(1_000L); downloads = downloads + manager.currentDownloads.associateBy { it.request.id }; publish() } }
        } else if (!active) { progressJob?.cancel(); progressJob = null }
    }
    private fun publish() { val nm = manager.notMetRequirements; _songs.value = downloads.values.filter { it.state != Download.STATE_REMOVING }.sortedByDescending { it.startTimeMs }.mapNotNull { d -> DownloadedTrack.decode(d.request.data)?.let { SongDownload(it, downloadState(d.state, nm), downloadPercent(d.percentDownloaded), d.bytesDownloaded, d.startTimeMs) } } }
    private fun storedTrack(id: String) = manager.downloadIndex.getDownload(id)?.request?.data?.let(DownloadedTrack::decode)
    private fun reqFor(wifiOnly: Boolean) = Requirements(if (wifiOnly) Requirements.NETWORK_UNMETERED else Requirements.NETWORK)
}
