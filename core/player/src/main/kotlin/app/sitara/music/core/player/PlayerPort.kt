package app.sitara.music.core.player

import app.sitara.music.core.model.PlaybackTuning
import app.sitara.music.core.model.RepeatMode

interface PlayerPort {
    val isPlaying: Boolean
    val positionMs: Long
    val durationMs: Long
    fun setQueue(entries: List<QueueEntry>, index: Int, play: Boolean)
    fun reorder(entries: List<QueueEntry>, index: Int)
    fun insert(index: Int, entries: List<QueueEntry>)
    fun move(from: Int, to: Int)
    fun remove(index: Int)
    fun seekToItem(index: Int, positionMs: Long)
    fun seekTo(positionMs: Long)
    fun play()
    fun pause()
    fun setRepeatMode(mode: RepeatMode)
    fun setPauseAtEndOfItem(enabled: Boolean)
    fun setTuning(tuning: PlaybackTuning)
    fun setSleepGain(gain: Float) {}
}
