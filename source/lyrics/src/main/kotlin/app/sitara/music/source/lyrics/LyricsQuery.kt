package app.sitara.music.source.lyrics

import app.sitara.music.core.model.Track

data class LyricsQuery(val title: String, val artist: String)

private val VIDEO_LABEL = Regex("""\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val BRACKETED_FEATURE = Regex("""\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)
private val TRAILING_FEATURE = Regex("""\s+(?:feat\.?|ft\.?|featuring)\s.*$""", RegexOption.IGNORE_CASE)
private val PIPE_SUFFIX = Regex("""\s+\|.*$""")
private val ARTIST_DASH = Regex("""\s+[-–—]\s+""")
private val VERSION = Regex("""^(remaster|live|version|edit|mix|radio|acoustic|demo|mono|stereo)""", RegexOption.IGNORE_CASE)
private val JOINED_WORDS = Regex("""(?<=\p{Ll})(?=\p{Lu})""")

fun lyricsQuery(track: Track): LyricsQuery {
    val title = track.title.replace(PIPE_SUFFIX, "").replace(VIDEO_LABEL, "").replace(BRACKETED_FEATURE, "").trim()
    val channel = track.artist.removeSuffix(" - Topic").trim()
    val artist = if (channel.endsWith("VEVO")) channel.removeSuffix("VEVO").trim().let { if (' ' in it) it else it.replace(JOINED_WORDS, " ") } else channel
    val parts = title.split(ARTIST_DASH, limit = 2)
    return if (parts.size == 2 && parts.all { it.isNotBlank() } && !VERSION.containsMatchIn(parts[1])) {
        LyricsQuery(parts[1].withoutFeature(), parts[0].withoutFeature())
    } else {
        LyricsQuery(title.withoutFeature(), artist)
    }
}

private fun String.withoutFeature(): String = replace(TRAILING_FEATURE, "").trim()
