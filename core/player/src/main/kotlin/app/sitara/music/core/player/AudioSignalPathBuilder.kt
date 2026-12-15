package app.sitara.music.core.player

import app.sitara.music.core.model.AudioSignalPath
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.SignalNode
import app.sitara.music.core.model.SignalNodeKind
import app.sitara.music.core.model.SignalNodeStatus
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.StreamFormat
import java.util.Locale

object AudioSignalPathBuilder {
    private val LOSSLESS_CODECS = setOf("FLAC", "ALAC", "WAV", "PCM", "AIFF")

    fun build(
        stream: StreamFormat?,
        settings: SitaraSettings,
        sampleRateHz: Int = 48_000,
        channelCount: Int = 2,
        isFloat: Boolean = true,
        outputGainDb: Float = 0f,
        isLocal: Boolean = false,
        bluetoothOutput: Boolean = false,
    ): AudioSignalPath {
        val safeRate = sampleRateHz.takeIf { it > 0 } ?: 48_000
        val safeChannels = channelCount.takeIf { it > 0 } ?: 2
        val rateKhz = if (safeRate % 1_000 == 0) "${safeRate / 1_000} kHz" else String.format(Locale.US, "%.1f kHz", safeRate / 1_000.0)
        val bitDepthLabel = if (isFloat) "32-bit float" else "16-bit PCM"
        val channelLabel = when (safeChannels) { 1 -> "Mono"; 2 -> "Stereo"; else -> "${safeChannels}ch" }

        val codec = stream?.codec?.uppercase(Locale.ROOT)
        val bitrate = stream?.bitrateKbps ?: 0
        val isLosslessCodec = codec in LOSSLESS_CODECS
        val origin = if (isLocal) "Local file" else "Direct stream"
        val sourceDetail = when {
            codec != null && bitrate > 0 -> "$codec · $bitrate kbps · $origin"
            codec != null -> "$codec · $origin"
            isLocal -> "Local audio file"
            else -> "Adaptive network stream"
        }
        val decoderDetail = when (codec) {
            "OPUS" -> "Media3 Opus / libopus float decoder"
            "FLAC" -> "Media3 lossless FLAC decoder"
            "AAC", "MP4A" -> "Media3 AAC hardware/software decoder"
            else -> "Media3 native audio decoder"
        }
        val activeDspBadges = buildList {
            if (settings.normalisation) add("ReplayGain ${settings.targetLufs.toInt()} LUFS")
            if (settings.equaliser.enabled && !settings.equaliser.isFlat) {
                if (settings.equaliser.bandsDb.any { it != 0 } || settings.equaliser.preampDb != 0) add("10-Band EQ")
                if (settings.equaliser.spatialWidth > 0f) add("Spatial ${(settings.equaliser.spatialWidth * 100).toInt()}%")
                if (settings.equaliser.bassWarmth > 0f) add("Warmth ${(settings.equaliser.bassWarmth * 100).toInt()}%")
            }
            when {
                settings.automix -> add("AutoMix DJ")
                settings.crossfadeSeconds > 0 -> add("Crossfade ${settings.crossfadeSeconds}s")
            }
            if (settings.skipSilence) add("Skip silence")
        }
        val pureBypass = settings.pureBypass
        val dspActive = !pureBypass && activeDspBadges.isNotEmpty()
        val dspNode = SignalNode(
            SignalNodeKind.DSP, "Sitara Studio DSP",
            when {
                pureBypass -> "Pure bypass active — zero-copy passthrough"
                dspActive -> "${activeDspBadges.size} stage${if (activeDspBadges.size == 1) "" else "s"} active"
                else -> "Unity gain — bit-exact passthrough"
            },
            when {
                pureBypass -> SignalNodeStatus.BYPASSED
                dspActive -> SignalNodeStatus.ENHANCED
                else -> SignalNodeStatus.PURE
            },
            if (pureBypass) listOf("Bypassed") else activeDspBadges,
        )
        val outputDetail = when {
            bluetoothOutput -> "Bluetooth A2DP transport (lossy wireless link)"
            pureBypass -> "Android AudioTrack · Direct PCM output"
            else -> "Android AudioTrack · $rateKhz system mixer"
        }
        val outputStatus = if (!bluetoothOutput && pureBypass) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED
        val (verdict, verdictReason) = when {
            bluetoothOutput -> BitExactVerdict.LOSSY_TRANSPORT to "Bluetooth wireless transport re-encodes audio before reaching your headphones."
            dspActive -> BitExactVerdict.DSP_ACTIVE to "Shaped cleanly in 32-bit float by ${activeDspBadges.first()}."
            pureBypass -> BitExactVerdict.PURE_PASSTHROUGH to "Pure Bypass engaged — Sitara DSP skipped with zero-copy PCM handoff."
            else -> BitExactVerdict.OS_RESAMPLED to "Unity Sitara DSP; handed cleanly to the system AudioTrack mixer."
        }
        val nodes = listOf(
            SignalNode(SignalNodeKind.SOURCE, "Source Stream", sourceDetail, if (isLosslessCodec) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED),
            SignalNode(SignalNodeKind.DECODER, "Audio Decoder", decoderDetail, SignalNodeStatus.PURE),
            SignalNode(SignalNodeKind.FORMAT, "PCM Pipeline", "$rateKhz · $bitDepthLabel · $channelLabel", if (safeRate == 48_000 || isLosslessCodec) SignalNodeStatus.PURE else SignalNodeStatus.PROCESSED),
            dspNode,
            SignalNode(SignalNodeKind.OUTPUT, "Output Sink", outputDetail, outputStatus),
        )
        return AudioSignalPath(nodes, verdict, verdictReason, pureBypass, if (pureBypass) 0f else outputGainDb, safeRate, safeChannels, bitDepthLabel)
    }
}
