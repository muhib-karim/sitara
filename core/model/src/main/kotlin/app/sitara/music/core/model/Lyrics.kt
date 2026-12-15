package app.sitara.music.core.model

enum class LyricVoice { LEAD, OPPOSITE, BACKGROUND }
data class LyricsWord(val text: String, val startMs: Long, val endMs: Long)

data class LyricsLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<LyricsWord> = emptyList(),
    val voice: LyricVoice = LyricVoice.LEAD,
    val backgroundText: String? = null,
) {
    val isWordSynced: Boolean get() = words.isNotEmpty()
}

data class LyricsSong(val title: String, val artist: String, val durationMs: Long)

data class Lyrics(
    val lines: List<LyricsLine>,
    val synced: Boolean,
    val source: String? = null,
    val licensor: String? = null,
    val matched: LyricsSong? = null,
) {
    companion object {
        val Empty = Lyrics(emptyList(), synced = false)
    }
}

data class CachedLyrics(
    val synced: String?,
    val plain: String?,
    val fetchedAtMs: Long,
    val matched: LyricsSong? = null,
    val licensor: String? = null,
)

data class LyricsTranslation(val lines: List<String>, val fromLanguage: String?, val toLanguage: String)
