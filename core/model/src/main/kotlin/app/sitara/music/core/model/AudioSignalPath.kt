package app.sitara.music.core.model

enum class SignalNodeKind { SOURCE, DECODER, FORMAT, DSP, OUTPUT }
enum class SignalNodeStatus { PURE, PROCESSED, ENHANCED, BYPASSED }
enum class BitExactVerdict { PURE_PASSTHROUGH, DSP_ACTIVE, OS_RESAMPLED, LOSSY_TRANSPORT }

data class SignalNode(
    val kind: SignalNodeKind,
    val title: String,
    val detail: String,
    val status: SignalNodeStatus = SignalNodeStatus.PURE,
    val activeBadges: List<String> = emptyList(),
)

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
    val compactBadge: String get() = when {
        pureBypass -> "PURE"
        verdict == BitExactVerdict.DSP_ACTIVE -> "DSP"
        verdict == BitExactVerdict.PURE_PASSTHROUGH -> "PURE"
        else -> "MIX"
    }
}
