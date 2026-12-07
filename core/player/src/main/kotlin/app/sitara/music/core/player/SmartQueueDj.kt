package app.sitara.music.core.player

import app.sitara.music.core.model.Track
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Pairs a queued [track] with its analyzed tempo in [bpm], or `null` when not yet analyzed. */
data class TrackTempo(
    val track: Track,
    val bpm: Float?,
)

/**
 * DJ-grade tempo and flow queue optimizer that eliminates jarring BPM whiplash across upcoming
 * tracks while respecting harmonic half-time and double-time mixing compatibility.
 */
object SmartQueueDj {
    private val SQRT_2 = sqrt(2.0).toFloat()
    private const val BRIDGE_MIN_GAP_BPM = 8f

    private class IndexedKnown(
        val originalIndex: Int,
        val track: Track,
        val bpm: Float,
    )

    private class BridgeSlot(
        val slotIndex: Int,
        val gapBpm: Float,
    )

    /**
     * Symmetric harmonic tempo distance in BPM between [a] and [b].
     *
     * Treats half-time and double-time ratios (e.g. 70 BPM <-> 140 BPM) as zero-distance harmonic
     * transitions, matching real DJ beat-matching. Returns [Float.POSITIVE_INFINITY] for invalid
     * (non-positive or non-finite) tempos.
     */
    fun tempoDistance(a: Float, b: Float): Float {
        if (!a.isFinite() || !b.isFinite() || a <= 0f || b <= 0f) return Float.POSITIVE_INFINITY
        val lo = min(a, b)
        val hi = max(a, b)
        val direct = hi - lo
        val halfDouble = abs(hi - 2f * lo) / SQRT_2
        return min(direct, halfDouble)
    }

    /**
     * Returns [upcoming] reordered for smooth DJ tempo flow starting from [current] (which stays
     * fixed as the anchor and is not included in the returned list).
     *
     * Known-BPM tracks are sequenced by greedy nearest-harmonic-tempo neighbor; tracks without an
     * analyzed BPM (`null` or invalid) are placed cleanly at the largest natural transition bridges
     * (or at the tail when no large tempo jump exists) with every input track preserved once.
     */
    fun smoothOrder(current: TrackTempo, upcoming: List<TrackTempo>): List<Track> {
        if (upcoming.size <= 1) return upcoming.map { it.track }

        val known = ArrayList<IndexedKnown>(upcoming.size)
        val unknown = ArrayList<Track>()
        for (i in upcoming.indices) {
            val item = upcoming[i]
            val validBpm = item.bpm.validBpm()
            if (validBpm != null) {
                known.add(IndexedKnown(originalIndex = i, track = item.track, bpm = validBpm))
            } else {
                unknown.add(item.track)
            }
        }
        if (known.isEmpty()) return upcoming.map { it.track }

        val remaining = ArrayList(known)
        val orderedKnown = ArrayList<IndexedKnown>(known.size)
        val currentBpm = current.bpm.validBpm()
        var anchorBpm = if (currentBpm != null) {
            currentBpm
        } else {
            val first = remaining.removeAt(0)
            orderedKnown.add(first)
            first.bpm
        }

        while (remaining.isNotEmpty()) {
            var bestIdx = 0
            var bestHarmonic = Float.POSITIVE_INFINITY
            var bestDirect = Float.POSITIVE_INFINITY
            var bestOriginal = Int.MAX_VALUE

            for (i in remaining.indices) {
                val candidate = remaining[i]
                val harmonic = tempoDistance(anchorBpm, candidate.bpm)
                val direct = abs(anchorBpm - candidate.bpm)
                val better = harmonic < bestHarmonic ||
                    (harmonic == bestHarmonic && direct < bestDirect) ||
                    (harmonic == bestHarmonic && direct == bestDirect && candidate.originalIndex < bestOriginal)
                if (better) {
                    bestIdx = i
                    bestHarmonic = harmonic
                    bestDirect = direct
                    bestOriginal = candidate.originalIndex
                }
            }

            val chosen = remaining.removeAt(bestIdx)
            orderedKnown.add(chosen)
            anchorBpm = chosen.bpm
        }

        if (unknown.isEmpty()) return orderedKnown.map { it.track }

        val bridgeSlots = ArrayList<BridgeSlot>()
        if (currentBpm != null) {
            val leadGap = tempoDistance(currentBpm, orderedKnown[0].bpm)
            if (leadGap >= BRIDGE_MIN_GAP_BPM) {
                bridgeSlots.add(BridgeSlot(slotIndex = 0, gapBpm = leadGap))
            }
        }
        for (i in 1 until orderedKnown.size) {
            val gap = tempoDistance(orderedKnown[i - 1].bpm, orderedKnown[i].bpm)
            if (gap >= BRIDGE_MIN_GAP_BPM) {
                bridgeSlots.add(BridgeSlot(slotIndex = i, gapBpm = gap))
            }
        }
        bridgeSlots.sortWith(compareByDescending<BridgeSlot> { it.gapBpm }.thenBy { it.slotIndex })

        val bridgedCount = min(unknown.size, bridgeSlots.size)
        val bridgeBySlot = HashMap<Int, Track>(bridgedCount)
        for (k in 0 until bridgedCount) {
            bridgeBySlot[bridgeSlots[k].slotIndex] = unknown[k]
        }

        val result = ArrayList<Track>(upcoming.size)
        for (i in orderedKnown.indices) {
            bridgeBySlot[i]?.let { result.add(it) }
            result.add(orderedKnown[i].track)
        }
        for (k in bridgedCount until unknown.size) {
            result.add(unknown[k])
        }
        return result
    }

    /**
     * Mean harmonic BPM jump across consecutive tracks in [sequence] whose tempos are both valid.
     * Returns `0f` when fewer than two adjacent tracks have analyzed BPMs.
     */
    fun averageTransitionJumpBpm(sequence: List<TrackTempo>): Float {
        if (sequence.size < 2) return 0f
        var totalJump = 0.0
        var transitions = 0
        for (i in 0 until sequence.lastIndex) {
            val a = sequence[i].bpm.validBpm()
            val b = sequence[i + 1].bpm.validBpm()
            if (a != null && b != null) {
                totalJump += tempoDistance(a, b)
                transitions++
            }
        }
        return if (transitions == 0) 0f else (totalJump / transitions).toFloat()
    }

    private fun Float?.validBpm(): Float? = this?.takeIf { it.isFinite() && it > 0f }
}
