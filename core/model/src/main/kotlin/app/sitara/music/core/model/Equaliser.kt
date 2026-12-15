package app.sitara.music.core.model

import kotlin.math.pow

data class EqualiserSettings(
    val enabled: Boolean = false,
    val bandsDb: List<Int> = List(BAND_COUNT) { 0 },
    val preampDb: Int = 0,
    val useSystem: Boolean = false,
    val spatialWidth: Float = 0f,
    val bassWarmth: Float = 0f,
) {
    init {
        require(bandsDb.size == BAND_COUNT) { "expected $BAND_COUNT bands, got ${bandsDb.size}" }
        require(bandsDb.all { it in -MAX_GAIN_DB..MAX_GAIN_DB }) { "band gain out of range: $bandsDb" }
        require(preampDb in -MAX_GAIN_DB..MAX_GAIN_DB) { "preamp out of range: $preampDb" }
        require(spatialWidth.isFinite() && spatialWidth in 0f..1f) { "spatialWidth out of range: $spatialWidth" }
        require(bassWarmth.isFinite() && bassWarmth in 0f..1f) { "bassWarmth out of range: $bassWarmth" }
    }

    val isFlat: Boolean get() = !enabled || (preampDb == 0 && bandsDb.all { it == 0 } && spatialWidth == 0f && bassWarmth == 0f)
    val preset: EqualiserPreset? get() = EqualiserPreset.entries.firstOrNull { it.bandsDb == bandsDb && it.preampDb == preampDb }

    fun withPreset(preset: EqualiserPreset) = copy(enabled = true, bandsDb = preset.bandsDb, preampDb = preset.preampDb)
    fun withBand(index: Int, db: Int) = copy(enabled = true, bandsDb = bandsDb.toMutableList().apply { set(index, db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB)) })
    fun withPreamp(db: Int) = copy(enabled = true, preampDb = db.coerceIn(-MAX_GAIN_DB, MAX_GAIN_DB))
    fun withSpatialWidth(width: Float) = copy(enabled = true, spatialWidth = if (width.isFinite()) width.coerceIn(0f, 1f) else 0f)
    fun withBassWarmth(warmth: Float) = copy(enabled = true, bassWarmth = if (warmth.isFinite()) warmth.coerceIn(0f, 1f) else 0f)
    fun reset() = copy(bandsDb = EqualiserPreset.FLAT.bandsDb, preampDb = 0, spatialWidth = 0f, bassWarmth = 0f)
    fun systemActive(systemAvailable: Boolean) = useSystem && systemAvailable
    fun builtIn(systemAvailable: Boolean) = if (systemActive(systemAvailable)) copy(enabled = false) else this

    companion object {
        const val BAND_COUNT = 10
        const val MAX_GAIN_DB = 12
        val BAND_CENTRES_HZ: List<Double> = List(BAND_COUNT) { 1_000.0 * 2.0.pow(it - 5) }
    }
}

enum class EqualiserPreset(val label: String, val bandsDb: List<Int>) {
    FLAT("Flat", listOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0)),
    BASS_BOOST("Bass boost", listOf(6, 5, 4, 2, 0, 0, 0, 0, 0, 0)),
    TREBLE_BOOST("Treble boost", listOf(0, 0, 0, 0, 0, 1, 2, 4, 5, 6)),
    VOCAL("Vocal", listOf(-2, -2, -1, 1, 3, 4, 3, 1, 0, -1)),
    ROCK("Rock", listOf(4, 3, 1, -1, -2, -1, 1, 3, 4, 4)),
    POP("Pop", listOf(-1, 0, 2, 3, 4, 3, 1, 0, -1, -1)),
    CLASSICAL("Classical", listOf(3, 2, 1, 0, 0, 0, -1, 0, 2, 3)),
    ELECTRONIC("Electronic", listOf(5, 4, 1, 0, -2, 1, 0, 2, 4, 5)),
    ACOUSTIC("Acoustic", listOf(3, 2, 1, 1, 2, 2, 3, 3, 2, 1)),
    LATE_NIGHT("Late night", listOf(-4, -3, -1, 0, 1, 2, 2, 0, -2, -3)),
    ;

    val preampDb: Int get() = -maxOf(0, bandsDb.max())
}

object SongGain {
    const val MAX_TRIM_DB = 6
}
