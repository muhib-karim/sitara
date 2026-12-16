package app.sitara.music.core.common

import app.sitara.music.core.model.HarmonicKey
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

object SitaraNativeCore {
    val isNativeActive: Boolean = runCatching {
        try { System.loadLibrary("sitara_core"); true } catch (_: UnsatisfiedLinkError) { loadBundledNative() }
    }.getOrDefault(false)

    val backendLabel: String get() = if (isNativeActive) "Rust Native SIMD" else "JVM Engine"

    private fun loadBundledNative(): Boolean {
        val stream = SitaraNativeCore::class.java.getResourceAsStream("/native/linux-x86_64/libsitara_core.so") ?: return false
        val tmp = File.createTempFile("libsitara_core-", ".so").apply { deleteOnExit() }
        stream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
        System.load(tmp.absolutePath)
        return true
    }

    @JvmStatic private external fun nativeSearchScore(query: String, title: String, artist: String, album: String): Float
    @JvmStatic private external fun nativeExtractOklchPalette(colors: IntArray, dark: Boolean): IntArray
    @JvmStatic private external fun nativeProcessSingCrossfeed(samples: FloatArray, frameCount: Int, sampleRate: Int, vocalCut: Float, crossfeedStrength: Float): Boolean
    @JvmStatic private external fun nativeTransliterate(text: String): String?
    @JvmStatic private external fun nativeDetectCamelotAndBpm(monoSamples: FloatArray, sampleRate: Int): String?

    fun searchScore(query: String, title: String, artist: String, album: String): Float {
        if (isNativeActive) runCatching { return nativeSearchScore(query, title, artist, album) }
        val st = FuzzySearch.score(query, title) / 10_000f
        val sa = (FuzzySearch.score(query, artist) / 10_000f) * 0.88f
        val sal = (FuzzySearch.score(query, album) / 10_000f) * 0.72f
        return max(st, max(sa, sal)).coerceIn(0f, 1f)
    }

    fun extractOklchPalette(colors: IntArray, dark: Boolean): OklchThemeColors {
        if (isNativeActive && colors.isNotEmpty()) {
            runCatching {
                val p = nativeExtractOklchPalette(colors, dark)
                if (p.size >= 9) return OklchThemeColors(p[0], p[1], p[2], p[3], p[4], p.copyOfRange(5, 9))
            }
        }
        return OklchPalette.themeFrom(colors.toList(), dark)
    }

    fun processSingAndCrossfeed(samples: FloatArray, frameCount: Int, sampleRate: Int, vocalCut: Float, crossfeedStrength: Float): Boolean =
        isNativeActive && frameCount > 0 && sampleRate > 0 &&
            runCatching { nativeProcessSingCrossfeed(samples, frameCount, sampleRate, vocalCut, crossfeedStrength) }.getOrDefault(false)

    fun transliterate(text: String, jvmFallback: (String) -> String?): String? =
        if (isNativeActive) runCatching { nativeTransliterate(text) }.getOrNull() ?: jvmFallback(text) else jvmFallback(text)

    fun detectCamelotAndBpm(monoSamples: FloatArray, sampleRate: Int): HarmonicKey? {
        if (sampleRate <= 0 || monoSamples.size < sampleRate / 2) return null
        if (isNativeActive) {
            runCatching {
                val parts = nativeDetectCamelotAndBpm(monoSamples, sampleRate)?.split('|')
                if (parts != null && parts.size == 3) parts[2].toIntOrNull()?.takeIf { it > 0 }?.let { return HarmonicKey(parts[0], parts[1], it) }
            }
        }
        return estimateHarmonicKeyJvm(monoSamples, sampleRate)
    }

    private fun estimateHarmonicKeyJvm(samples: FloatArray, sampleRate: Int): HarmonicKey? {
        var energy = 0.0; for (s in samples) if (s.isFinite()) energy += s * s
        if (sqrt(energy / samples.size) < 1e-4) return null
        val n = min(samples.size, sampleRate * 4); val chroma = DoubleArray(12)
        for (pc in 0 until 12) {
            for (oct in 0..2) {
                val freq = 110.0 * 2.0.pow((pc + 3) / 12.0 + oct); if (freq >= sampleRate * 0.45) continue
                val coeff = 2.0 * cos(2.0 * PI * freq / sampleRate); var q1 = 0.0; var q2 = 0.0
                for (i in 0 until n) { val q0 = coeff * q1 - q2 + samples[i]; q2 = q1; q1 = q0 }
                chroma[pc] += q1 * q1 + q2 * q2 - q1 * q2 * coeff
            }
        }
        val tonic = chroma.indices.maxByOrNull { chroma[it] } ?: 0
        val isMinor = chroma[(tonic + 3) % 12] > chroma[(tonic + 4) % 12]
        val hop = max(1, sampleRate / 100); val frames = samples.size / hop
        val env = FloatArray(frames) { f -> var e = 0f; val base = f * hop; for (k in 0 until hop) e += abs(samples[base + k]); e / hop }
        var bestLag = 50; var bestAc = -1.0
        for (lag in 34..86) { if (lag >= frames) break; var s = 0.0; for (t in 0 until frames - lag) s += env[t] * env[t + lag]; if (s > bestAc) { bestAc = s; bestLag = lag } }
        return HarmonicKey(if (isMinor) MINOR_CAMELOT[tonic] else MAJOR_CAMELOT[tonic], "${NOTE_NAMES[tonic]} ${if (isMinor) "minor" else "major"}", (6000.0 / bestLag).roundToInt().coerceIn(60, 185))
    }

    private val NOTE_NAMES = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val MAJOR_CAMELOT = arrayOf("8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B")
    private val MINOR_CAMELOT = arrayOf("5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A")
}
