package app.sitara.music.core.model

/** Stage in Sitara's transparent end-to-end audio signal bus. */
enum class SignalNodeKind { SOURCE, DECODER, FORMAT, DSP, OUTPUT }

/** Visual and technical integrity state for a single stage in the signal chain. */
enum class SignalNodeStatus { PURE, PROCESSED, ENHANCED, BYPASSED }

/** Honest audiophile verdict naming whether samples reach the sink unaltered or where processing happens. */
enum class BitExactVerdict { PURE_PASSTHROUGH, DSP_ACTIVE, OS_RESAMPLED, LOSSY_TRANSPORT }

/** One live telemetry node in Sitara's 5-stage Signal Path card. */
data class SignalNode(
    val kind: SignalNodeKind,
    val title: String,
    val detail: String,
    val status: SignalNodeStatus = SignalNodeStatus.PURE,
    val activeBadges: List<String> = emptyList(),
)

/**
 * Complete snapshot of Sitara's live audio pipeline from source stream through DSP to hardware sink.
 * Pure Kotlin so Android, Compose Desktop, and tests share the exact same honest telemetry model.
 */
data class AudioSignalPath(
    val nodes: List<SignalNode>,
    val verdict: BitExactVerdict,
    val verdictReason: String,
    val pureBypass: Boolean = false,
    val outputGainDb: Float = 0f,
    val sampleRateHz: Int = 48_000,
    val channelCount: Int = 2,
    val bitDepthLabel: String = "32-bit float",
) {
    /** Compact 1-word status pill shown alongside codec/bitrate in Now Playing and Desktop dock. */
    val compactBadge: String
        get() = when {
            pureBypass -> "PURE"
            verdict == BitExactVerdict.DSP_ACTIVE -> "DSP"
            verdict == BitExactVerdict.PURE_PASSTHROUGH -> "PURE"
            else -> "MIX"
        }
}
