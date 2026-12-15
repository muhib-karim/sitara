package app.sitara.music.core.player

import app.sitara.music.core.model.Track
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class TrackTempo(val track: Track, val bpm: Float?)

object SmartQueueDj {
    private val SQRT_2 = sqrt(2.0).toFloat()
    private class IndexedKnown(val originalIndex: Int, val track: Track, val bpm: Float)
    private class BridgeSlot(val slotIndex: Int, val gapBpm: Float)

    fun tempoDistance(a: Float, b: Float): Float =
        if (!a.isFinite() || !b.isFinite() || a <= 0f || b <= 0f) Float.POSITIVE_INFINITY else min(max(a, b) - min(a, b), abs(max(a, b) - 2f * min(a, b)) / SQRT_2)

    fun smoothOrder(current: TrackTempo, upcoming: List<TrackTempo>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.track }
        val known = ArrayList<IndexedKnown>(upcoming.size); val unknown = ArrayList<Track>()
        upcoming.forEachIndexed { i, it -> val b = it.bpm.validBpm(); if (b != null) known.add(IndexedKnown(i, it.track, b)) else unknown.add(it.track) }
        if (known.isEmpty()) return upcoming.map { it.track }
        val remaining = ArrayList(known); val ordered = ArrayList<IndexedKnown>(known.size)
        val currentBpm = current.bpm.validBpm()
        var anchor = currentBpm ?: remaining.removeAt(0).also(ordered::add).bpm
        while (remaining.isNotEmpty()) {
            val bestIdx = remaining.indices.minWith(compareBy({ tempoDistance(anchor, remaining[it].bpm) }, { abs(anchor - remaining[it].bpm) }, { remaining[it].originalIndex }))
            anchor = remaining.removeAt(bestIdx).also(ordered::add).bpm
        }
        if (unknown.isEmpty()) return ordered.map { it.track }
        val slots = buildList {
            if (currentBpm != null) tempoDistance(currentBpm, ordered[0].bpm).takeIf { it >= 8f }?.let { add(BridgeSlot(0, it)) }
            for (i in 1 until ordered.size) tempoDistance(ordered[i - 1].bpm, ordered[i].bpm).takeIf { it >= 8f }?.let { add(BridgeSlot(i, it)) }
        }.sortedWith(compareByDescending<BridgeSlot> { it.gapBpm }.thenBy { it.slotIndex })
        val bridged = min(unknown.size, slots.size)
        val bySlot = (0 until bridged).associate { slots[it].slotIndex to unknown[it] }
        return buildList(upcoming.size) {
            ordered.forEachIndexed { i, it -> bySlot[i]?.let(::add); add(it.track) }
            for (k in bridged until unknown.size) add(unknown[k])
        }
    }

    fun averageTransitionJumpBpm(sequence: List<TrackTempo>): Float {
        if (sequence.size < 2) return 0f
        var total = 0.0; var count = 0
        for (i in 0 until sequence.lastIndex) {
            val a = sequence[i].bpm.validBpm(); val b = sequence[i + 1].bpm.validBpm()
            if (a != null && b != null) { total += tempoDistance(a, b); count++ }
        }
        return if (count == 0) 0f else (total / count).toFloat()
    }

    private fun Float?.validBpm(): Float? = this?.takeIf { it.isFinite() && it > 0f }
}
