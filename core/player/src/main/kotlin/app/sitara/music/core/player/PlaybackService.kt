package app.sitara.music.core.player

import android.content.Context
import android.content.Intent
import android.media.audiofx.AudioEffect
import android.net.ConnectivityManager
import android.os.Bundle
import android.os.Process
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSession.MediaItemsWithStartPosition
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.isLocal
import app.sitara.music.core.player.automix.MediaCodecRegionDecoder
import app.sitara.music.core.player.automix.SongAnalyser
import app.sitara.music.core.player.automix.residualMatchDb
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class, ExperimentalCoroutinesApi::class)
class PlaybackService : MediaLibraryService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    internal var session: MediaLibrarySession? = null
        private set
    internal val callback = SessionCallback()
    private lateinit var libraryBrowser: LibraryBrowser
    private var engine: PlaybackEngine? = null
    private var currentLiked = false
    private lateinit var dependencies: PlaybackDependencies

    internal val leveller = LoudnessLeveller()
    private val tailLeveller = LoudnessLeveller()
    internal val equaliser = Equaliser()
    internal val tailEqualiser = Equaliser()
    private val soundProcessor = SoundAudioProcessor(leveller, equaliser, SpatialSoundstage(), PlaybackEngineRegistry.spectrumTap)
    private val tailSoundProcessor = SoundAudioProcessor(tailLeveller, tailEqualiser, SpatialSoundstage())
    private var equaliserChoice = EqualiserSettings()
    private var latestSettings = SitaraSettings()
    private var systemEqualiserAvailable = false
    private val systemEqualiser = SystemEqualiserSession { open, sessionId ->
        val action = if (open) AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION else AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION
        sendBroadcast(Intent(action).putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId).putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName).putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC))
    }
    internal lateinit var crossfader: Crossfader
    private lateinit var analyser: SongAnalyser
    internal lateinit var player: ExoPlayer
    internal lateinit var tail: ExoPlayer

    override fun onCreate() {
        super.onCreate()
        val deps = application as PlaybackDependencies
        dependencies = deps
        libraryBrowser = LibraryBrowser(deps.libraryContent, ResourceBrowseLabels(this))
        val streams = PrefetchingStreamResolver(deps.streamResolver, scope, ElapsedRealtimeTimeSource)
        lateinit var port: Media3PlayerPort
        val mediaSources = DefaultMediaSourceFactory(
            CacheDataSource.Factory().setCache(deps.downloadCache)
                .setUpstreamDataSourceFactory(ResolvingDataSource.Factory(DefaultDataSource.Factory(this), StreamUriResolver(streams) { port.track(it) }))
                .setCacheWriteDataSinkFactory(null),
        )
        val music = AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build()
        fun buildPlayer(proc: SoundAudioProcessor, focus: Boolean) = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSources).setRenderersFactory(SoundRenderersFactory(this, proc))
            .setAudioAttributes(music, focus).apply { if (focus) setHandleAudioBecomingNoisy(true) }.build()
        player = buildPlayer(soundProcessor, true)
        tail = buildPlayer(tailSoundProcessor, false)
        systemEqualiserAvailable = hasSystemEqualiser()
        player.addListener(EqualiserListener())
        port = Media3PlayerPort(player)
        val connectivity = getSystemService(ConnectivityManager::class.java)
        analyser = SongAnalyser(scope, deps.songBeats, MediaCodecRegionDecoder(this, streams, deps.downloadCache) { connectivity?.isActiveNetworkMetered == false })
        crossfader = Crossfader(
            player, tail, scope,
            trackOf = { it.localConfiguration?.uri?.lastPathSegment?.let(port::track) },
            beatsOf = analyser::beatsOf,
            processedMatchDb = { residualMatchDb(it, tailSoundProcessor.outputGainDb, soundProcessor.outputGainDb) },
            sleepGain = port.sleepGain,
            sharedMainGain = port.gain,
            onBlend = { p -> PlaybackEngineRegistry.showBlend(p?.outgoingGrid?.let { o -> p.incomingGrid?.let { AutomixBlend(o.bpm.roundToInt(), it.bpm.roundToInt(), p.bars) } }) },
        ) { tailLeveller.startFrom(leveller); tailEqualiser.trimDb = equaliser.trimDb }
        val eng = PlaybackEngine(port, scope, ElapsedRealtimeTimeSource, deps::onListened, deps::onPlayStarted) { track ->
            if (!deps.downloadCache.holdsWhole(StreamUriResolver.uriFor(track.id).toString())) streams.prepare(track)
        }
        player.addListener(EngineListener(eng))
        engine = eng
        session = MediaLibrarySession.Builder(this, WordedErrors(player) { getString(R.string.player_service_song_failed) }, callback).build()
        PlaybackEngineRegistry.attach(eng)
        observeEngineAndSettings(eng, deps)
    }

    private fun observeEngineAndSettings(engine: PlaybackEngine, deps: PlaybackDependencies) {
        scope.launch { restoreSavedQueue(engine); engine.markQueueRestored(); keepSaving(engine, deps::saveQueue) }
        val currentIdFlow = engine.state.map { it.queue.current?.id }.distinctUntilChanged()
        scope.launch { currentIdFlow.flatMapLatest { id -> id?.let(deps::songGainDb) ?: flowOf(0) }.catch { emit(0) }.collect { equaliser.trimDb = it } }
        scope.launch {
            val liked = currentIdFlow.flatMapLatest { id -> id?.let(deps::isLiked) ?: flowOf(false) }.catch { emit(false) }
            val modes = engine.state.map { it.queue.shuffled to it.queue.repeatMode }.distinctUntilChanged()
            combine(liked, modes) { isLiked, (s, r) -> Triple(isLiked, s, r) }.distinctUntilChanged().collect { (isLiked, s, r) ->
                currentLiked = isLiked
                session?.setMediaButtonPreferences(SessionActions.buttons(this@PlaybackService, isLiked, s, r))
            }
        }
        scope.launch {
            combine(engine.state.map { it.queue.current to it.queue.upNext.firstOrNull() }.distinctUntilChanged(), deps.playbackSettings.map { it.automix }) { songs, on -> songs to on }
                .collect { (songs, on) -> analyser.enabled = on; analyser.follow(songs.first, songs.second) }
        }
        scope.launch {
            deps.playbackSettings.collect { s ->
                latestSettings = s
                soundProcessor.pureBypass = s.pureBypass; tailSoundProcessor.pureBypass = s.pureBypass
                listOf(leveller, tailLeveller).forEach { it.enabled = s.normalisation && !s.pureBypass; it.targetLufs = s.targetLufs }
                equaliserChoice = s.equaliser; routeEqualiser()
                crossfader.windowMs = s.crossfadeSeconds * 1_000L; crossfader.automix = s.automix
                val skip = s.skipSilence && !s.pureBypass
                player.skipSilenceEnabled = skip; tail.skipSilenceEnabled = skip
                publishSignalPath()
            }
        }
    }

    private fun publishSignalPath() = PlaybackEngineRegistry.updateSignalPath(
        AudioSignalPathBuilder.build(null, latestSettings, soundProcessor.lastSampleRateHz, soundProcessor.lastChannelCount, soundProcessor.lastIsFloat, soundProcessor.outputGainDb, engine?.state?.value?.queue?.current?.isLocal == true),
    )

    private fun routeEqualiser() {
        val builtIn = equaliserChoice.builtIn(systemEqualiserAvailable)
        equaliser.settings = builtIn; tailEqualiser.settings = builtIn
        val w = if (builtIn.enabled) builtIn.spatialWidth else 0f; val b = if (builtIn.enabled) builtIn.bassWarmth else 0f
        listOf(soundProcessor, tailSoundProcessor).forEach { it.spatialWidth = w; it.bassWarmth = b }
        val active = player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING
        systemEqualiser.update(equaliserChoice.systemActive(systemEqualiserAvailable) && active, player.audioSessionId)
    }

    internal fun onSessionAction(action: String): Boolean {
        val eng = engine ?: return false
        when (action) {
            SessionActions.LIKE -> dependencies.setLiked(eng.state.value.queue.current ?: return false, !currentLiked)
            SessionActions.SHUFFLE -> eng.toggleShuffle()
            SessionActions.REPEAT -> eng.cycleRepeat()
            else -> return false
        }
        return true
    }

    private suspend fun restoreSavedQueue(engine: PlaybackEngine) {
        try { dependencies.savedQueue() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }?.let(engine::restore)
    }

    private fun Cache.holdsWhole(key: String) = ContentMetadata.getContentLength(getContentMetadata(key)).let { it > 0 && isCached(key, 0, it) }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        engine?.checkpointListening()
        engine?.savedQueue()?.let(dependencies::saveQueue)
        engine?.let(PlaybackEngineRegistry::detach); engine = null
        scope.cancel(); systemEqualiser.close()
        PlaybackEngineRegistry.audioSessionId = SystemEqualiserSession.NO_SESSION
        PlaybackEngineRegistry.updateSignalPath(null)
        crossfader.release(); player.release(); session?.release(); session = null
        super.onDestroy()
    }

    private class SoundRenderersFactory(context: Context, private val processor: SoundAudioProcessor) : DefaultRenderersFactory(context) {
        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink =
            DefaultAudioSink.Builder(context).setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams).setAudioProcessors(arrayOf(processor)).build()
    }

    private inner class EqualiserListener : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) = routeEqualiser()
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            tail.audioSessionId = audioSessionId; PlaybackEngineRegistry.audioSessionId = audioSessionId; routeEqualiser()
        }
    }

    private class EngineListener(private val engine: PlaybackEngine) : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { mediaItem?.mediaId?.toLongOrNull()?.let(engine::onItemTransition) }
        override fun onPlaybackStateChanged(playbackState: Int) = engine.onPlaybackStateChanged(ended = playbackState == Player.STATE_ENDED)
        override fun onIsPlayingChanged(isPlaying: Boolean) = engine.refresh()
        override fun onPlayerError(error: PlaybackException) = engine.onPlayerError()
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) engine.onPausedAtEndOfItem()
        }
    }

    private fun <T : Any> library(request: suspend () -> LibraryResult<T>): ListenableFuture<LibraryResult<T>> =
        SettableFuture.create<LibraryResult<T>>().also { result ->
            scope.launch {
                val answer = try {
                    request()
                } catch (e: CancellationException) {
                    result.cancel(false); throw e
                } catch (_: Exception) {
                    LibraryResult.ofError(SessionError(SessionError.ERROR_IO, getString(R.string.player_service_catalogue_unreachable)))
                }
                result.set(answer)
            }
        }

    private suspend fun queueFor(item: MediaItem): Pair<List<Track>, Int>? {
        val query = item.requestMetadata.searchQuery
        if (item.mediaId.isEmpty() && query != null) return libraryBrowser.voiceQueue(query).takeIf { it.isNotEmpty() }?.let { it to 0 }
        return (BrowseId.parse(item.mediaId) as? BrowseId.Song)?.let { libraryBrowser.queueFor(it) }
    }

    internal inner class SessionCallback : MediaLibrarySession.Callback {
        override fun onConnect(session: MediaSession, controller: MediaSession.ControllerInfo): MediaSession.ConnectionResult {
            val identity = ControllerIdentity(
                controller.packageName, controller.uid, controller.isTrusted,
                session.isMediaNotificationController(controller),
                session.isAutoCompanionController(controller) || session.isAutomotiveController(controller),
            )
            return when (ControllerPolicy.access(identity, Process.myUid())) {
                ControllerAccess.FULL -> MediaSession.ConnectionResult.AcceptedResultBuilder(session).build()
                ControllerAccess.PLAYBACK_ONLY -> MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.PLAYBACK_COMMANDS.toIntArray()).build())
                    .setAvailableSessionCommands(SessionActions.commands).build()
                ControllerAccess.BROWSE -> MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailablePlayerCommands(Player.Commands.Builder().addAll(*ControllerPolicy.BROWSE_COMMANDS.toIntArray()).build())
                    .setAvailableSessionCommands(MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon().addSessionCommands(SessionActions.commands.commands).build())
                    .build()
                ControllerAccess.REJECT -> MediaSession.ConnectionResult.reject()
            }
        }

        override fun onPlaybackResumption(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, isForPlayback: Boolean): ListenableFuture<MediaItemsWithStartPosition> =
            SettableFuture.create<MediaItemsWithStartPosition>().also { result ->
                scope.launch {
                    engine?.let { restoreSavedQueue(it) }
                    if (player.mediaItemCount == 0) {
                        result.setException(IllegalStateException("No saved queue to resume"))
                    } else {
                        result.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, player.currentPosition))
                    }
                }
            }

        override fun onCustomCommand(session: MediaSession, controller: MediaSession.ControllerInfo, customCommand: SessionCommand, args: Bundle) =
            Futures.immediateFuture(SessionResult(if (onSessionAction(customCommand.customAction)) SessionResult.RESULT_SUCCESS else SessionResult.RESULT_ERROR_NOT_SUPPORTED))

        override fun onGetLibraryRoot(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, params: LibraryParams?) =
            Futures.immediateFuture(LibraryResult.ofItem(libraryBrowser.root.toMediaItem(), LibraryParams.Builder().setExtras(defaultContentStyle()).build()))

        override fun onGetItem(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, mediaId: String) = library {
            BrowseId.parse(mediaId)?.let { libraryBrowser.item(it) }?.let { LibraryResult.ofItem(it.toMediaItem(), null) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onGetChildren(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, parentId: String, page: Int, pageSize: Int, params: LibraryParams?) = library {
            BrowseId.parse(parentId)?.let { libraryBrowser.children(it) }?.let { LibraryResult.ofItemList(it.page(page, pageSize).map(BrowseNode::toMediaItem), params) }
                ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
        }

        override fun onSearch(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, params: LibraryParams?) = library {
            session.notifySearchResultChanged(browser, query, libraryBrowser.search(query).size, params)
            LibraryResult.ofVoid()
        }

        override fun onGetSearchResult(session: MediaLibrarySession, browser: MediaSession.ControllerInfo, query: String, page: Int, pageSize: Int, params: LibraryParams?) = library {
            LibraryResult.ofItemList(libraryBrowser.search(query).page(page, pageSize).map(BrowseNode::toMediaItem), params)
        }

        override fun onSetMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>, startIndex: Int, startPositionMs: Long) =
            SettableFuture.create<MediaItemsWithStartPosition>().also { result ->
                scope.launch {
                    val picked = mediaItems.firstOrNull()
                    val queue = try { picked?.let { queueFor(it) } } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    val active = engine
                    if (queue == null || active == null) {
                        result.setException(IllegalArgumentException("Nothing to play for ${picked?.mediaId}"))
                    } else {
                        active.play(queue.first, queue.second)
                        result.set(MediaItemsWithStartPosition(List(player.mediaItemCount, player::getMediaItemAt), player.currentMediaItemIndex, C.TIME_UNSET))
                    }
                }
            }

        override fun onAddMediaItems(mediaSession: MediaSession, controller: MediaSession.ControllerInfo, mediaItems: MutableList<MediaItem>): ListenableFuture<MutableList<MediaItem>> =
            Futures.immediateFailedFuture(UnsupportedOperationException("Sitara does not accept external media items"))
    }
}
