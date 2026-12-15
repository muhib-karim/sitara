package app.sitara.music.core.player

import androidx.media3.datasource.cache.Cache
import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.AutomixBlend
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.core.player.automix.SongBeatsStore
import app.sitara.music.source.api.StreamResolver
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object PlaybackEngineRegistry {
    private val _engine = MutableStateFlow<PlaybackEngine?>(null)
    val engine: StateFlow<PlaybackEngine?> = _engine.asStateFlow()
    private val _blend = MutableStateFlow<AutomixBlend?>(null)
    val blend: StateFlow<AutomixBlend?> = _blend.asStateFlow()
    internal val spectrumTap = AudioSpectrumTap()
    val spectrum: StateFlow<SpectrumFrame> get() = spectrumTap.spectrum
    private val _signalPath = MutableStateFlow<AudioSignalPath?>(null)
    val signalPath: StateFlow<AudioSignalPath?> = _signalPath.asStateFlow()

    @Volatile var audioSessionId = SystemEqualiserSession.NO_SESSION
        internal set

    internal fun attach(engine: PlaybackEngine) { _engine.value = engine }
    internal fun detach(engine: PlaybackEngine) { _engine.compareAndSet(engine, null) }
    internal fun showBlend(blend: AutomixBlend?) { _blend.value = blend }
    internal fun updateSignalPath(path: AudioSignalPath?) { _signalPath.value = path }
}

interface PlaybackDependencies {
    val streamResolver: StreamResolver
    val downloadCache: Cache
    val playbackSettings: Flow<SitaraSettings>
    val libraryContent: LibraryContent
    val songBeats: SongBeatsStore? get() = null
    fun onListened(listen: Listen)
    fun onPlayStarted(track: Track)
    fun songGainDb(trackId: String): Flow<Int>
    fun isLiked(trackId: String): Flow<Boolean>
    fun setLiked(track: Track, liked: Boolean)
    suspend fun savedQueue(): SavedQueue?
    fun saveQueue(queue: SavedQueue)
}
