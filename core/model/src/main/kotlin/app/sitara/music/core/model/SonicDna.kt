package app.sitara.music.core.model

import kotlin.math.roundToInt

data class SonicDna(
    val archetype: String,
    val chronotype: String,
    val soundSignature: String,
    val peakHourLabel: String,
    val diversityScore: Int,
    val topArtistSharePct: Int,
)

fun computeSonicDna(stats: ListeningStats, equaliser: EqualiserSettings = EqualiserSettings()): SonicDna {
    val peakHour = stats.peakHour
    val chronotype = when (peakHour) {
        null -> "Uncharted"
        in 5..10 -> "Dawn Listener"
        in 11..16 -> "Daytime Flow"
        in 17..20 -> "Golden Hour"
        else -> "Night Owl"
    }
    val peakHourLabel = if (peakHour == null) "—" else formatHourLabel(peakHour)
    val soundSignature = classifySoundSignature(equaliser)
    val totalPlays = stats.plays.coerceAtLeast(0)
    val topArtistPlays = stats.topArtists.firstOrNull()?.plays ?: 0
    val topArtistSharePct = if (totalPlays > 0) ((topArtistPlays * 100.0) / totalPlays).roundToInt().coerceIn(0, 100) else 0
    val diversityScore = if (totalPlays == 0) {
        0
    } else {
        ((stats.topArtists.size * 12).coerceAtMost(60) + (stats.topSongs.size * 4).coerceAtMost(40) + if (topArtistSharePct > 65) -15 else 0)
            .coerceIn(10, 100)
    }
    val isNight = peakHour != null && (peakHour >= 22 || peakHour <= 4)
    val archetype = when {
        stats.isEmpty -> "Fresh Canvas"
        soundSignature == "Bass-Sculpted" -> "Bass Architect"
        soundSignature == "Spatial Stage" -> "Soundstage Voyager"
        isNight && soundSignature == "Studio Flat" -> "Midnight Audiophile"
        isNight -> "Nocturne Listener"
        diversityScore >= 75 -> "Deep Explorer"
        topArtistSharePct >= 50 -> "Devoted Purist"
        peakHour != null && peakHour in 5..10 -> "Solar Voyager"
        soundSignature == "Studio Flat" -> "Acoustic Purist"
        else -> "Harmonic Curator"
    }
    return SonicDna(archetype, chronotype, soundSignature, peakHourLabel, diversityScore, topArtistSharePct)
}

private fun classifySoundSignature(eq: EqualiserSettings): String {
    if (!eq.enabled || eq.isFlat) return "Studio Flat"
    if (eq.spatialWidth >= 0.35f) return "Spatial Stage"
    val lowAvg = eq.bandsDb.take(3).average()
    val midAvg = eq.bandsDb.subList(3, 7).average()
    val highAvg = eq.bandsDb.takeLast(3).average()
    return when {
        lowAvg >= 2.0 || eq.bassWarmth >= 0.45f -> "Bass-Sculpted"
        highAvg >= 2.0 && lowAvg < 1.5 -> "Airy & Crisp"
        midAvg >= 2.0 -> "Vocal Focus"
        lowAvg <= -2.0 && highAvg <= -1.5 -> "Late-Night Soft"
        else -> "Custom Contour"
    }
}

private fun formatHourLabel(hour: Int): String = when (val h = ((hour % 24) + 24) % 24) {
    0 -> "12 AM"
    in 1..11 -> "$h AM"
    12 -> "12 PM"
    else -> "${h - 12} PM"
}
