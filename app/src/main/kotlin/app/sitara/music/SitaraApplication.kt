package app.sitara.music

import android.app.Application
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.media3.datasource.cache.Cache
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sitara.music.core.data.SettingsCodec
import app.sitara.music.core.data.SettingsRepository
import app.sitara.music.core.data.backup.BackupException
import app.sitara.music.core.data.backup.BackupProblem
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.export.AudioContainer
import app.sitara.music.core.data.export.SongTags
import app.sitara.music.core.data.export.UnsupportedAudioException
import app.sitara.music.core.data.export.exportFileName
import app.sitara.music.core.data.export.isOpusWebm
import app.sitara.music.core.data.export.lrcFile
import app.sitara.music.core.data.export.sidecarName
import app.sitara.music.core.data.export.sniffContainer
import app.sitara.music.core.data.export.tagMp4
import app.sitara.music.core.data.export.webmOpusToOgg
import app.sitara.music.core.data.imports.ImportCatalogue
import app.sitara.music.core.data.imports.ImportFailedException
import app.sitara.music.core.data.imports.ImportSource
import app.sitara.music.core.data.imports.PlaylistImporter
import app.sitara.music.core.data.library.LibraryStore
import app.sitara.music.core.data.library.LyricsCacheRepository
import app.sitara.music.core.data.library.PlayHistoryRepository
import app.sitara.music.core.data.scrobble.ScrobbleAccounts
import app.sitara.music.core.data.scrobble.ScrobbleOutbox
import app.sitara.music.core.designsystem.loadCoverArt
import app.sitara.music.core.designsystem.sitaraImageLoader
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CachedLyrics
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.ExportFailure
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ExportSkipReason
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.LyricsTranslation
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongBeats
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.StreamFormat
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.scrobbleTargets
import app.sitara.music.core.model.streamQuality
import app.sitara.music.core.model.toScrobble
import app.sitara.music.core.player.ConnectCommandHandler
import app.sitara.music.core.player.ConnectServerStatus
import app.sitara.music.core.player.ConnectState
import app.sitara.music.core.player.ConnectStateProvider
import app.sitara.music.core.player.DownloadDependencies
import app.sitara.music.core.player.LibraryContent
import app.sitara.music.core.player.PlaybackDependencies
import app.sitara.music.core.player.PlaybackEngineRegistry
import app.sitara.music.core.player.PlayerController
import app.sitara.music.core.player.SitaraConnectServer
import app.sitara.music.core.player.SongDownloads
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.settings.BackupActions
import app.sitara.music.feature.settings.BackupFailure
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.feature.settings.ConnectStatus
import app.sitara.music.feature.settings.ScrobbleServiceState
import app.sitara.music.feature.settings.ScrobblingActions
import app.sitara.music.feature.settings.ScrobblingState
import app.sitara.music.feature.settings.SignInProblem
import app.sitara.music.feature.settings.SignInStep
import app.sitara.music.source.api.ResolvedStream
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import app.sitara.music.source.api.SponsorBlockSource
import app.sitara.music.source.api.StreamResolver
import app.sitara.music.source.lyrics.LyricsCache
import app.sitara.music.source.lyrics.LyricsChoices
import app.sitara.music.source.lyrics.LyricsSources
import app.sitara.music.source.lyrics.TranslationCache
import app.sitara.music.source.lyrics.kugouLyrics
import app.sitara.music.source.lyrics.lrclibLyrics
import app.sitara.music.source.lyrics.myMemoryTranslator
import app.sitara.music.source.scrobble.LastFmAuth
import app.sitara.music.source.scrobble.LastFmClient
import app.sitara.music.source.scrobble.LastFmKeys
import app.sitara.music.source.scrobble.ListenBrainzClient
import app.sitara.music.source.scrobble.SignIn
import app.sitara.music.source.scrobble.checkListenBrainzToken
import app.sitara.music.source.spotify.SpotifyEmbedReader
import app.sitara.music.source.spotify.SpotifyException
import app.sitara.music.source.spotify.isSpotifySongLink
import app.sitara.music.source.spotify.spotifyLinkFrom
import app.sitara.music.source.youtube.YouTubeMusicSource
import app.sitara.music.source.youtube.installNewPipe
import app.sitara.music.source.youtube.lyricsProvider
import app.sitara.music.source.youtube.playlistIdFromLink
import app.sitara.music.source.youtube.sponsorBlockClient
import app.sitara.music.source.youtube.videoIdFromLink
import app.sitara.music.source.youtube.youTubeStreamResolver
import app.sitara.music.widget.SitaraWidget
import app.sitara.music.widget.SitaraWidgetReceiver
import app.sitara.music.widget.WidgetState
import app.sitara.music.widget.shownWidgetStates
import app.sitara.music.widget.widgetState
import coil3.SingletonImageLoader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal suspend fun PlayHistoryRepository.recordUnlessPaused(listen: Listen, settings: Flow<SitaraSettings>) { if (!settings.first().pauseListeningHistory) record(listen) }
internal inline fun <T> runSafe(fallback: T, block: () -> T): T = try { block() } catch (e: Exception) { if (e is CancellationException) throw e; fallback }

@OptIn(ExperimentalCoroutinesApi::class)
class SitaraApplication : Application(), PlaybackDependencies, DownloadDependencies, SingletonImageLoader.Factory {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val youtube by lazy { YouTubeMusicSource() }; override val sponsorBlock: SponsorBlockSource by lazy { sponsorBlockClient() }; val settings by lazy { SettingsRepository(this) }; val library by lazy { LibraryStore(this) }
    private val lyricProviders by lazy { listOf(lrclibLyrics(lyricsCache("lrclib")), kugouLyrics(lyricsCache("kugou")), youtube.lyricsProvider(lyricsCache("youtube-music"))) }
    val lyrics: LyricsSources by lazy { LyricsSources(lyricProviders, object : LyricsChoices { override suspend fun get(trackId: String) = library.lyrics.choice(trackId); override suspend fun put(trackId: String, providerId: String) = library.lyrics.choose(trackId, providerId) }) }
    val translator by lazy { myMemoryTranslator(object : TranslationCache { override suspend fun get(trackId: String, providerId: String, language: String) = library.lyrics.translation(trackId, providerId, language); override suspend fun put(trackId: String, providerId: String, translation: LyricsTranslation) = library.lyrics.putTranslation(trackId, providerId, translation) }) }
    private fun lyricsCache(p: String) = object : LyricsCache { override suspend fun get(trackId: String) = library.lyrics.get(trackId, p); override suspend fun put(trackId: String, lyrics: CachedLyrics) = library.lyrics.put(trackId, p, lyrics) }
    private val currentSettings by lazy { settings.settings.stateIn(appScope, SharingStarted.Eagerly, SitaraSettings()) }
    private val recordingResolver by lazy { val conn = getSystemService(ConnectivityManager::class.java); FormatRecordingResolver(youTubeStreamResolver { streamQuality(currentSettings.value, conn.onWifi()) }) }
    override val streamResolver: StreamResolver get() = recordingResolver; val streamFormats: StateFlow<Map<String, StreamFormat>> get() = recordingResolver.formats
    override val songDownloads by lazy { SongDownloads(this, youTubeStreamResolver { AudioQuality.HIGH }, appScope, settings.settings.map { it.downloadOnWifiOnly }.distinctUntilChanged()) }
    override val downloadCache: Cache get() = songDownloads.cache; override val playbackSettings get() = settings.settings
    val player by lazy { PlayerController(this, appScope) }; val connect by lazy { SitaraConnectBridge(appScope) }
    val exports by lazy { DownloadExports(appScope, DownloadExporter(songDownloads::downloaded, songDownloads::readWhole, library.lyrics, lyricProviders.map { it.id }, ::exportCover)) { DocumentTreeFolder(contentResolver, Uri.parse(it)) } }
    val scrobbling by lazy { Scrobbling(this, ScrobbleAccounts(this), library.scrobbles, LastFmKeys(BuildConfig.LASTFM_API_KEY, BuildConfig.LASTFM_SHARED_SECRET).takeIf { it.apiKey.isNotBlank() && it.secret.isNotBlank() }) { it.id in library.likedSongs.ids.first() || library.playlists.inAnyPlaylist(it.id) } }
    val widgetStates: StateFlow<WidgetState> by lazy {
        val snaps = PlaybackEngineRegistry.engine.flatMapLatest { it?.state ?: flowOf(null) }; val liked = snaps.map { it?.queue?.current?.id }.distinctUntilChanged().flatMapLatest { it?.let(::isLiked) ?: flowOf(false) }.catch { emit(false) }
        val canResume = snaps.map { it?.queue?.current == null }.distinctUntilChanged().flatMapLatest { idle -> flow { emit(idle && savedQueue() != null) } }.catch { emit(false) }
        val st = combine(snaps, liked, canResume, ::widgetState).stateIn(appScope, SharingStarted.Eagerly, WidgetState.Idle(false))
        shownWidgetStates(st) { PlaybackEngineRegistry.engine.value?.refresh() }.stateIn(appScope, SharingStarted.Eagerly, st.value)
    }
    private val widgetUpdates by lazy { appScope.launch { widgetStates.collect { if (hasWidgets()) SitaraWidget().updateAll(this@SitaraApplication) } } }
    private fun hasWidgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, SitaraWidgetReceiver::class.java)).isNotEmpty()
    fun followPlayerOnWidgets() { widgetUpdates.start() }
    private suspend fun exportCover(track: Track) = loadCoverArt(this, track.artwork, 600)?.bitmap?.let { b -> withContext(Dispatchers.Default) { ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray() } }
    override val libraryContent: LibraryContent by lazy {
        object : LibraryContent {
            override suspend fun recentlyPlayed() = library.history.recent(100).first(); override suspend fun likedSongs() = library.likedSongs.tracks.first()
            override suspend fun downloadedSongs() = songDownloads.downloaded(); override suspend fun playlists() = library.playlists.all.first()
            override suspend fun playlistSongs(id: Long) = library.playlists.playlist(id).first()?.tracks.orEmpty(); override suspend fun savedAlbums() = library.saved.albums.first()
            override suspend fun savedArtists() = library.saved.artists.first(); override suspend fun albumSongs(id: String) = youtube.album(id)?.tracks.orEmpty()
            override suspend fun artistSongs(id: String) = youtube.artist(id)?.topSongs.orEmpty(); override suspend fun searchSongs(query: String) = youtube.search(query, SearchFilter.SONGS).tracks
        }
    }
    override fun newImageLoader(context: Context) = sitaraImageLoader(context); override fun songGainDb(trackId: String) = library.songGain.trimDb(trackId)
    override fun onListened(listen: Listen) { writeLibrary { library.history.recordUnlessPaused(listen, settings.settings) }; writeLibrary { scrobbling.onListened(listen) } }
    override fun onPlayStarted(track: Track) = writeLibrary { scrobbling.onPlayStarted(track) }; override fun isLiked(trackId: String) = library.likedSongs.ids.map { trackId in it }.distinctUntilChanged()
    override fun setLiked(track: Track, liked: Boolean) = writeLibrary { library.likedSongs.setLiked(track, liked) }; override suspend fun savedQueue(): SavedQueue? = library.queue.load()
    override fun saveQueue(queue: SavedQueue) = writeLibrary { library.queue.save(queue) }
    override val songBeats: SongBeatsStore by lazy { object : SongBeatsStore { override suspend fun get(trackId: String) = library.beats.get(trackId, SongAnalyser.VERSION); override suspend fun put(beats: SongBeats) = library.beats.put(beats, SongAnalyser.VERSION) } }
    fun writeLibrary(write: suspend () -> Unit) { appScope.launch { try { write() } catch (e: Exception) { if (e is CancellationException) throw e; Log.w("Sitara", "Library write failed", e) } } }
    override fun onCreate() { super.onCreate(); installNewPipe(); if (hasWidgets()) followPlayerOnWidgets() }
}

class FormatRecordingResolver(private val upstream: StreamResolver) : StreamResolver {
    override val id: String get() = upstream.id; private val byLookup = LinkedHashMap<String, StreamFormat>()
    private val recorded = MutableStateFlow<Map<String, StreamFormat>>(emptyMap()); val formats: StateFlow<Map<String, StreamFormat>> = recorded.asStateFlow()
    override suspend fun resolve(track: Track): ResolvedStream = upstream.resolve(track).also { st -> synchronized(byLookup) { byLookup.remove(track.id); byLookup[track.id] = StreamFormat(st.codec, st.bitrateKbps); while (byLookup.size > 50) byLookup.remove(byLookup.keys.first()); recorded.value = byLookup.toMap() } }
}

fun ConnectivityManager.onWifi(): Boolean = getNetworkCapabilities(activeNetwork)?.let { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || it.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) } == true

class SitaraConnectBridge(private val scope: CoroutineScope, private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO, private val serverFactory: (ConnectStateProvider, ConnectCommandHandler) -> SitaraConnectServer = { p, h -> SitaraConnectServer(p, h, bindAddress = InetAddress.getByName("0.0.0.0")) }) {
    private val lock = Any(); private val stateRef = AtomicReference(ConnectStateProvider { ConnectState() }); private val commandRef = AtomicReference(ConnectCommandHandler {})
    private val _status = MutableStateFlow<ConnectStatus>(ConnectStatus.Off); val status: StateFlow<ConnectStatus> = _status; private var desiredEnabled = false; private var activeServer: SitaraConnectServer? = null; private var lifecycleJob: Job? = null
    fun attach(provider: ConnectStateProvider, handler: ConnectCommandHandler) { stateRef.set(provider); commandRef.set(handler) }
    fun detach() { stateRef.set(ConnectStateProvider { ConnectState() }); commandRef.set(ConnectCommandHandler {}) }
    fun stop() = setEnabled(false)
    fun setEnabled(enabled: Boolean) {
        val toClose: SitaraConnectServer?; val prevJob: Job?
        synchronized(lock) { if (enabled == desiredEnabled && ((enabled && (activeServer != null || lifecycleJob?.isActive == true)) || (!enabled && activeServer == null))) return; desiredEnabled = enabled; prevJob = lifecycleJob; lifecycleJob = null; toClose = if (!enabled) activeServer.also { activeServer = null } else null; _status.value = if (enabled) ConnectStatus.Starting else ConnectStatus.Off }
        prevJob?.cancel(); if (!enabled) { if (toClose != null) scope.launch(ioDispatcher) { runCatching { toClose.close() } }; return }
        val job = scope.launch(ioDispatcher) {
            var created: SitaraConnectServer? = null
            val server = try { serverFactory(ConnectStateProvider { stateRef.get().currentState() }, ConnectCommandHandler { commandRef.get().onCommand(it) }).also { created = it; it.start() } } catch (e: Exception) { created?.let { runCatching { it.close() } }; if (e is CancellationException) throw e; synchronized(lock) { if (desiredEnabled) _status.value = ConnectStatus.Failed }; return@launch }
            if (!synchronized(lock) { if (desiredEnabled) { activeServer = server; true } else false }) { runCatching { server.close() }; return@launch }
            try { server.status.collect { s -> synchronized(lock) { if (desiredEnabled && activeServer === server) _status.value = s.toUiStatus() } } } finally { synchronized(lock) { if (activeServer === server) activeServer = null }; runCatching { server.close() } }
        }
        synchronized(lock) { if (desiredEnabled) lifecycleJob = job else job.cancel() }
    }
}
internal fun ConnectServerStatus.toUiStatus(): ConnectStatus = if (running && url != null && pin != null) ConnectStatus.Running(url!!, pin!!) else ConnectStatus.Off

private val webmOpusToOggFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> webmOpusToOgg(b, o, t) }
private val mp4TaggerFn: (ByteArray, OutputStream, SongTags) -> Unit = { b, o, t -> tagMp4(b, t, o) }
private fun readCappedBytes(input: InputStream, maxBytes: Int, chunkSize: Int): ByteArray? { val out = ByteArrayOutputStream(); val buf = ByteArray(chunkSize); while (true) { val n = input.read(buf); if (n < 0) return out.toByteArray(); out.write(buf, 0, n); if (out.size() > maxBytes) return null } }

interface ExportFolder { fun names(): Set<String>; fun write(name: String, content: (OutputStream) -> Unit); fun remove(name: String) }
class DownloadExporter(private val downloaded: suspend () -> List<Track>, private val readWhole: suspend (String) -> ByteArray?, private val lyrics: LyricsCacheRepository, private val lyricSources: List<String>, private val cover: suspend (Track) -> ByteArray?) {
    suspend fun export(folder: ExportFolder, progress: (done: Int, total: Int) -> Unit): DownloadExport {
        val songs = downloaded().ifEmpty { return DownloadExport.Failed(ExportProblem.NOTHING_DOWNLOADED) }; var exported = 0; var withLyrics = 0; var untagged = 0; val failures = mutableListOf<ExportFailure>()
        withContext(Dispatchers.IO) { folder.names() }; val taken = mutableSetOf<String>()
        songs.forEachIndexed { idx, track -> progress(idx, songs.size); try { exportOne(track, folder, taken).also { exported++; if (it.first) withLyrics++; if (!it.second) untagged++ } } catch (e: ExportSkip) { failures += ExportFailure(track.title, e.reason) } catch (_: OutOfMemoryError) { failures += ExportFailure(track.title, ExportSkipReason.TOO_LARGE) } }
        progress(songs.size, songs.size); return DownloadExport.Done(exported, withLyrics, untagged, failures.size, failures)
    }
    private suspend fun exportOne(track: Track, folder: ExportFolder, taken: MutableSet<String>): Pair<Boolean, Boolean> {
        val bytes = try { readWhole(track.id) ?: throw ExportSkip(ExportSkipReason.INCOMPLETE) } catch (_: IOException) { throw ExportSkip(ExportSkipReason.INCOMPLETE) }; val staged = withContext(Dispatchers.IO) { File.createTempFile("sitara-export-", ".audio") }
        try {
            val (synced, plain) = lyricsOf(track.id); val tags = SongTags(track.title, track.artist, track.album, track.durationMs, cover(track), "image/jpeg", plain)
            val (ext, tagger) = try { when (sniffContainer(bytes.copyOf(16))) { AudioContainer.WEBM -> if (withContext(Dispatchers.Default) { isOpusWebm(bytes) }) "opus" to webmOpusToOggFn else "webm" to null; AudioContainer.MP4 -> "m4a" to mp4TaggerFn; AudioContainer.UNKNOWN -> throw ExportSkip(ExportSkipReason.UNSUPPORTED) }.also { (_, fn) -> withContext(Dispatchers.IO) { staged.outputStream().buffered().use { out -> fn?.invoke(bytes, out, tags) ?: out.write(bytes) } } } } catch (e: Exception) { if (e is UnsupportedAudioException || e is IndexOutOfBoundsException || e is IllegalArgumentException) throw ExportSkip(ExportSkipReason.DAMAGED) else throw e }
            val name = generateSequence(1) { it + 1 }.map { exportFileName(track.artist, track.title, ext, it) }.first { it.substringBeforeLast('.').lowercase() !in taken }; taken += name.substringBeforeLast('.').lowercase()
            withContext(Dispatchers.IO) { folder.write(name) { out -> staged.inputStream().use { it.copyTo(out) } }; val s = sidecarName(name, "lrc"); if (synced != null) folder.write(s) { it.write(lrcFile(tags, synced).toByteArray()) } else folder.remove(s) }
            return (synced != null) to (tagger != null)
        } finally { withContext(Dispatchers.IO + NonCancellable) { staged.delete() } }
    }
    private suspend fun lyricsOf(id: String): Pair<String?, String?> {
        val pref = lyrics.choice(id)?.let { lyrics.get(id, it) }; val rows = lyricSources.distinct().mapNotNull { lyrics.get(id, it) }
        val row = pref?.takeIf { !it.synced.isNullOrBlank() || !it.plain.isNullOrBlank() } ?: rows.firstOrNull { !it.synced.isNullOrBlank() } ?: rows.firstOrNull { !it.plain.isNullOrBlank() }; return row?.synced?.takeIf(String::isNotBlank) to row?.plain?.takeIf(String::isNotBlank)
    }
}
private class ExportSkip(val reason: ExportSkipReason) : Exception()
class DownloadExports(private val scope: CoroutineScope, private val exporter: DownloadExporter, private val folderOf: (String) -> ExportFolder) {
    private val status = MutableStateFlow<DownloadExport>(DownloadExport.Idle); val state: StateFlow<DownloadExport> = status
    fun export(treeUri: String) { if (status.value is DownloadExport.Working) return; status.value = DownloadExport.Working(0, 0); scope.launch { status.value = runSafe(DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE)) { exporter.export(folderOf(treeUri)) { d, t -> status.value = DownloadExport.Working(d, t) } } } }
}
class DocumentTreeFolder(private val resolver: ContentResolver, tree: Uri) : ExportFolder {
    private val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); private val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree)); private val known = mutableMapOf<String, Uri>()
    override fun names(): Set<String> { resolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c -> while (c.moveToNext()) known[c.getString(1)] = DocumentsContract.buildDocumentUriUsingTree(parent, c.getString(0)) } ?: throw IOException("Folder cannot be listed"); return known.keys }
    override fun write(name: String, content: (OutputStream) -> Unit) { val u = known[name] ?: DocumentsContract.createDocument(resolver, parent, "application/octet-stream", name)?.also { known[name] = it } ?: throw IOException("Cannot create $name"); resolver.openOutputStream(u, "wt")?.use { it.buffered().also(content).flush() } ?: throw IOException("Cannot write $name") }
    override fun remove(name: String) { val u = known[name] ?: return; if (!DocumentsContract.deleteDocument(resolver, u)) throw IOException("Cannot remove $name"); known.remove(name) }
}
class Backups(private val scope: CoroutineScope, private val backups: LibraryBackups, private val settings: SettingsRepository, private val resolver: ContentResolver) : BackupActions {
    private val status = MutableStateFlow<BackupStatus>(BackupStatus.Idle); val state: StateFlow<BackupStatus> = status
    override fun backUp(uri: String) = job(BackupFailure.UNWRITABLE) { val f = backups.export(SettingsCodec.encode(settings.settings.first()), BuildConfig.VERSION_NAME); withContext(Dispatchers.IO) { resolver.openOutputStream(Uri.parse(uri), "wt")?.use { it.write(f.text.toByteArray()) } ?: throw IOException("No stream") }; f.summary.run { BackupStatus.BackedUp(likedSongs, playlists, plays) } }
    override fun restore(uri: String) = job(BackupFailure.UNREADABLE) { val text = withContext(Dispatchers.IO) { resolver.openInputStream(Uri.parse(uri))?.use { readCappedBytes(it, 64 * 1024 * 1024, 64 * 1024)?.decodeToString() ?: "" } ?: throw IOException("No stream") }; val r = try { backups.restore(text) } catch (e: BackupException) { return@job BackupStatus.Failed(when (e.problem) { BackupProblem.NOT_A_BACKUP -> BackupFailure.NOT_A_BACKUP; BackupProblem.DAMAGED -> BackupFailure.DAMAGED; BackupProblem.NEWER_VERSION -> BackupFailure.NEWER_VERSION }) }; try { settings.update { SettingsCodec.decode(r.settings) } } catch (e: Exception) { if (e is CancellationException) throw e; return@job BackupStatus.LibraryRestoredSettingsFailed }; r.summary.run { BackupStatus.Restored(likedSongs, playlists, plays) } }
    private fun job(failure: BackupFailure, work: suspend () -> BackupStatus) { if (status.value == BackupStatus.Working) return; status.value = BackupStatus.Working; scope.launch { status.value = runSafe(BackupStatus.Failed(failure)) { work() } } }
}
class PlaylistImports(private val scope: CoroutineScope, private val importer: PlaylistImporter, private val readFile: suspend (uri: String) -> ImportSource.PlaylistFile) : ImportActions {
    private sealed interface Phase { data class Start(val problem: ImportProblem? = null) : Phase; data object Reading : Phase; data class Running(val id: Long, val problem: ImportProblem? = null) : Phase; data class Finishing(val id: Long) : Phase; data class Done(val result: ImportResult, val leftOut: Int) : Phase }
    private val phase = MutableStateFlow<Phase>(Phase.Start()); private val link = MutableStateFlow(""); private var work: Job? = null
    @OptIn(ExperimentalCoroutinesApi::class) val state: StateFlow<ImportState> = phase.flatMapLatest { p -> when (p) { is Phase.Start -> combine(link, importer.unfinished) { t, u -> ImportState.Start(t, u, p.problem) }; Phase.Reading -> flowOf(ImportState.Reading); is Phase.Running -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, p.problem) }; is Phase.Finishing -> importer.job(p.id).filterNotNull().map { ImportState.Running(it, finishing = true) }; is Phase.Done -> flowOf(ImportState.Done(p.result, p.leftOut)) } }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ImportState.Start())
    fun prefill(text: String) { if (phase.value !is Phase.Reading && phase.value !is Phase.Running && phase.value !is Phase.Finishing) { link.value = text; phase.value = Phase.Start() } }; override fun setLink(text: String) { link.value = text }
    override fun importLink() { val t = link.value; val sp = spotifyLinkFrom(t); val id = playlistIdFromLink(t); when { sp != null -> start { importer.open(ImportSource.SpotifyList(sp)) }; id != null -> start { importer.open(ImportSource.CataloguePlaylist(id)) }; isSpotifySongLink(t) -> phase.value = Phase.Start(ImportProblem.SPOTIFY_SONG_LINK); else -> phase.value = Phase.Start(ImportProblem.LINK_NOT_RECOGNISED) } }
    override fun importFile(uri: String) = start { importer.open(readFile(uri)) }; override fun resume() { activeJobId()?.let { id -> start { id } } }; override fun choose(position: Int, track: Track) = onJob { importer.choose(it, position, track) }
    override fun skip(position: Int) = onJob { importer.skip(it, position) }; override fun close() { link.value = ""; phase.value = Phase.Start() }
    override fun cancel() { if (phase.value is Phase.Finishing) return; val id = activeJobId(); val r = work; scope.launch { r?.cancelAndJoin(); id?.let { importer.discard(it) }; phase.value = Phase.Start() } }
    override fun finish() { val r = phase.value as? Phase.Running ?: return; val j = (state.value as? ImportState.Running)?.job ?: return; if (j.pending > 0 || j.matched == 0 || !phase.compareAndSet(r, Phase.Finishing(r.id))) return; work = scope.launch { phase.value = Phase.Done(importer.finish(r.id), j.total - j.matched) } }
    private fun activeJobId() = (phase.value as? Phase.Running)?.id ?: (state.value as? ImportState.Start)?.unfinished?.id
    private fun start(open: suspend () -> Long) { work?.cancel(); work = scope.launch { phase.value = Phase.Reading; val id = try { open() } catch (e: ImportFailedException) { phase.value = Phase.Start(e.problem); return@launch } catch (_: IOException) { phase.value = Phase.Start(ImportProblem.OFFLINE); return@launch }; phase.value = Phase.Running(id); try { importer.match(id) } catch (_: IOException) { phase.value = Phase.Running(id, ImportProblem.OFFLINE); return@launch }; val j = importer.job(id).first() ?: return@launch; if (j.review.isEmpty() && j.matched > 0) { phase.value = Phase.Finishing(id); phase.value = Phase.Done(importer.finish(id), j.total - j.matched) } } }
    private fun onJob(block: suspend (Long) -> Unit) { (phase.value as? Phase.Running)?.id?.let { id -> scope.launch { block(id) } } }
}
class YouTubeImportCatalogue(private val youtube: YouTubeMusicSource) : ImportCatalogue {
    override suspend fun playlist(id: String): Playlist = try { youtube.wholePlaylist(id, PlaylistImporter.MAX_SONGS) ?: throw ImportFailedException(ImportProblem.LINK_NOT_RECOGNISED) } catch (e: Exception) { if (e is CancellationException || e is IOException || e is ImportFailedException) throw e else throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE, e) }
    override suspend fun song(link: String): Track? = videoIdFromLink(link)?.let { id -> runSafe(null) { youtube.search("https://music.youtube.com/watch?v=$id", SearchFilter.SONGS).tracks.firstOrNull() } }
    override suspend fun search(query: String): List<Track> = try { youtube.search(query, SearchFilter.SONGS).tracks } catch (e: Exception) { if (e is CancellationException || e is IOException) throw e else throw IOException("YouTube Music search failed", e) }
}
suspend fun readSpotifyList(reader: SpotifyEmbedReader, link: SpotifyLink): SourceSongList = try { reader.read(link) } catch (e: SpotifyException) { throw ImportFailedException(if (e.reason == SpotifyException.Reason.NOT_FOUND) ImportProblem.PLAYLIST_UNAVAILABLE else ImportProblem.SPOTIFY_UNREADABLE, e) }
suspend fun readPlaylistFile(resolver: ContentResolver, uri: Uri, fallbackName: String = "Imported playlist"): ImportSource.PlaylistFile = withContext(Dispatchers.IO) {
    try { val n = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }; val b = resolver.openInputStream(uri)?.use { readCappedBytes(it, 4 * 1024 * 1024, 8 * 1024) ?: throw ImportFailedException(ImportProblem.FILE_TOO_LARGE) } ?: throw ImportFailedException(ImportProblem.FILE_UNREADABLE); ImportSource.PlaylistFile(n ?: uri.lastPathSegment ?: fallbackName, b.decodeToString()) } catch (e: Exception) { if (e is IOException || e is SecurityException) throw ImportFailedException(ImportProblem.FILE_UNREADABLE, e) else throw e }
}
class Scrobbling(private val context: Context, val accounts: ScrobbleAccounts, val outbox: ScrobbleOutbox, private val lastFmKeys: LastFmKeys?, private val inLibrary: suspend (Track) -> Boolean) {
    fun available(service: ScrobbleService) = service == ScrobbleService.LISTENBRAINZ || lastFmKeys != null
    suspend fun onPlayStarted(track: Track) { val st = accounts.setup.first(); if (!st.paused) for (a in st.accounts) if (!a.signInNeeded && (!a.libraryOnly || inLibrary(track))) client(a.service)?.nowPlaying(track) }
    suspend fun onListened(listen: Listen) { val st = accounts.setup.first(); val tg = scrobbleTargets(listen, st.accounts, st.paused, st.accounts.any { it.libraryOnly } && inLibrary(listen.track)); if (tg.isNotEmpty() && outbox.add(listen.toScrobble(), tg)) send(false) }
    fun send(now: Boolean) { WorkManager.getInstance(context).enqueueUniqueWork("scrobble", if (now) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP, OneTimeWorkRequestBuilder<ScrobbleWorker>().setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30L, TimeUnit.SECONDS).build()) }
    suspend fun sendWaiting(): Boolean { var r = false; for (a in accounts.setup.first().accounts.filterNot { it.signInNeeded }) when (client(a.service)?.let { outbox.send(a.service, it) } ?: SendOutcome.SIGN_IN_AGAIN) { SendOutcome.SIGN_IN_AGAIN -> accounts.signInNeeded(a.service); SendOutcome.TRY_LATER -> r = true; SendOutcome.SENT, SendOutcome.REFUSED -> Unit }; return !r }
    suspend fun connectListenBrainz(token: String) = connect(ScrobbleService.LISTENBRAINZ, checkListenBrainzToken(token.trim()))
    suspend fun startLastFmSignIn(): Pair<String, String>? = LastFmAuth(lastFmKeys ?: return null).let { a -> a.requestToken()?.let { it to a.browserUrl(it) } }
    suspend fun finishLastFmSignIn(token: String): SignIn = connect(ScrobbleService.LASTFM, LastFmAuth(lastFmKeys ?: return SignIn.Refused).session(token))
    private suspend fun connect(s: ScrobbleService, r: SignIn) = r.also { if (it is SignIn.Done) { accounts.connect(s, it.userName, it.secret); send(true) } }
    suspend fun disconnect(service: ScrobbleService) { accounts.disconnect(service); outbox.forget(service) }
    private suspend fun client(s: ScrobbleService): ScrobbleClient? = accounts.secret(s)?.let { sec -> when (s) { ScrobbleService.LISTENBRAINZ -> ListenBrainzClient(sec); ScrobbleService.LASTFM -> lastFmKeys?.let { LastFmClient(it, sec) } } }
}
class ScrobbleWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try { if ((applicationContext as SitaraApplication).scrobbling.sendWaiting()) Result.success() else Result.retry() } catch (e: Exception) { if (e is CancellationException) throw e; Log.w("Sitara", "Scrobble send failed", e); Result.retry() }
}
@OptIn(ExperimentalCoroutinesApi::class)
class ScrobblingSettings(private val scope: CoroutineScope, private val scrobbling: Scrobbling, private val openUrl: (String) -> Unit) : ScrobblingActions {
    private val steps = MutableStateFlow(mapOf<ScrobbleService, SignInStep>()); private var lastFmToken: String? = null
    val state: StateFlow<ScrobblingState> = scrobbling.accounts.setup.flatMapLatest { setup -> combine(ScrobbleService.entries.map { s -> combine(scrobbling.outbox.pendingCount(s), scrobbling.outbox.lastSentAt(s), steps) { p, ls, st -> ScrobbleServiceState(s, setup.accounts.firstOrNull { it.service == s }, p, ls, scrobbling.available(s), st[s] ?: SignInStep.Idle) } }) { ScrobblingState(setup.paused, it.toList()) } }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), ScrobblingState())
    override fun connectListenBrainz(token: String) = signIn(ScrobbleService.LISTENBRAINZ) { scrobbling.connectListenBrainz(token) }
    override fun signInToLastFm() { step(ScrobbleService.LASTFM, SignInStep.Checking); scope.launch { val (t, u) = scrobbling.startLastFmSignIn() ?: return@launch step(ScrobbleService.LASTFM, SignInStep.Failed(SignInProblem.OFFLINE)); lastFmToken = t; step(ScrobbleService.LASTFM, SignInStep.InBrowser); openUrl(u) } }
    override fun finishLastFmSignIn() { val t = lastFmToken ?: return; signIn(ScrobbleService.LASTFM) { scrobbling.finishLastFmSignIn(t).also { if (it !is SignIn.Waiting) lastFmToken = null } } }
    override fun cancelSignIn(service: ScrobbleService) { if (service == ScrobbleService.LASTFM) lastFmToken = null; step(service, SignInStep.Idle) }
    override fun sendNow() = scrobbling.send(true); override fun disconnect(service: ScrobbleService) { scope.launch { scrobbling.disconnect(service) } }
    override fun setLibraryOnly(service: ScrobbleService, libraryOnly: Boolean) { scope.launch { scrobbling.accounts.setLibraryOnly(service, libraryOnly) } }; override fun setPaused(paused: Boolean) { scope.launch { scrobbling.accounts.setPaused(paused) } }
    private fun signIn(s: ScrobbleService, attempt: suspend () -> SignIn) { step(s, SignInStep.Checking); scope.launch { step(s, when (attempt()) { is SignIn.Done -> SignInStep.Idle; SignIn.Refused -> SignInStep.Failed(SignInProblem.REFUSED); SignIn.Unreachable -> SignInStep.Failed(SignInProblem.OFFLINE); SignIn.Waiting -> SignInStep.InBrowser }) } }
    private fun step(s: ScrobbleService, st: SignInStep) = steps.update { it + (s to st) }
}
