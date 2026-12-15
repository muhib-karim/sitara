package app.sitara.music.core.player

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.Track

@OptIn(UnstableApi::class)
class Media3PlayerPort(private val player: ExoPlayer) : PlayerPort {
    internal val sleepGain = SleepGain()
    internal val gain = PlayerGain(sleepGain) { player.volume = it }

    @Volatile
    private var tracks: Map<String, Track> = emptyMap()

    fun track(id: String): Track? = tracks[id]

    override val isPlaying: Boolean get() = player.isPlaying
    override val positionMs: Long get() = player.currentPosition
    override val durationMs: Long get() = player.duration.takeIf { it != C.TIME_UNSET } ?: 0

    override fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean) {
        tracks = entries.associate { it.track.id to it.track }
        player.setMediaItems(entries.map(::toMediaItem), index, 0)
        player.prepare()
        player.playWhenReady = play
    }

    override fun reorder(entries: List<QueueEntry>, index: Int) {
        val current = player.currentMediaItemIndex
        val count = player.mediaItemCount
        if (current + 1 < count) player.removeMediaItems(current + 1, count)
        if (current > 0) player.removeMediaItems(0, current)
        player.addMediaItems(0, entries.take(index).map(::toMediaItem))
        player.addMediaItems(entries.drop(index + 1).map(::toMediaItem))
    }

    override fun insert(index: Int, entries: List<QueueEntry>) {
        tracks = tracks + entries.associate { it.track.id to it.track }
        player.addMediaItems(index, entries.map(::toMediaItem))
    }

    override fun move(from: Int, to: Int) = player.moveMediaItem(from, to)
    override fun remove(index: Int) = player.removeMediaItem(index)
    override fun seekToItem(index: Int, positionMs: Long) = player.seekTo(index, positionMs)
    override fun seekTo(positionMs: Long) = player.seekTo(positionMs)

    override fun play() {
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    override fun pause() = player.pause()

    override fun setRepeatMode(mode: RepeatMode) {
        player.repeatMode = when (mode) {
            RepeatMode.OFF -> Player.REPEAT_MODE_OFF
            RepeatMode.ALL -> Player.REPEAT_MODE_ALL
            RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        }
    }

    override fun setPauseAtEndOfItem(enabled: Boolean) { player.pauseAtEndOfMediaItems = enabled }
    override fun setTuning(tuning: PlaybackTuning) { player.playbackParameters = PlaybackParameters(tuning.speed, tuning.pitch) }
    override fun setSleepGain(gain: Float) = sleepGain.set(gain)

    private fun toMediaItem(entry: QueueEntry): MediaItem = MediaItem.Builder()
        .setMediaId(entry.uid.toString())
        .setUri(StreamUriResolver.uriFor(entry.track.id))
        .setMediaMetadata(
            MediaMetadata.Builder().setTitle(entry.track.title).setArtist(entry.track.artist)
                .setAlbumTitle(entry.track.album).setArtworkUri(entry.track.artwork.imageUrl?.toUri()).build(),
        ).build()
}
