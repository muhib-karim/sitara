package app.sitara.music.core.data.imports

import app.sitara.music.core.model.SourceSong
import java.net.URI

fun parsePlaylistFile(fileName: String, text: String): List<SourceSong> = when (fileName.substringAfterLast('.', "").lowercase()) {
    "m3u", "m3u8" -> parseM3u(text)
    "csv", "tsv", "txt" -> parseCsv(text)
    else -> if (lines(text).firstOrNull { it.isNotBlank() }?.trim()?.startsWith("#EXT") == true) parseM3u(text) else parseCsv(text)
}

fun parseM3u(text: String): List<SourceSong> {
    val songs = mutableListOf<SourceSong>()
    var info: String? = null
    for (raw in lines(text)) {
        val line = raw.trim()
        when {
            line.isEmpty() -> Unit
            line.startsWith("#EXTINF:", ignoreCase = true) -> info = line.substring("#EXTINF:".length)
            line.startsWith("#") -> Unit
            else -> {
                val web = isWebUrl(line)
                val seconds = info?.substringBefore(',')?.trim()?.substringBefore(' ')?.toLongOrNull()?.takeIf { it > 0 }
                val display = info?.substringAfter(',', "")?.trim()?.takeIf { it.isNotEmpty() } ?: if (web) "" else fileStem(line)
                val (artist, title) = splitArtistTitle(display)
                songs += SourceSong(title = title, artist = artist, durationMs = seconds?.times(1_000), link = line.takeIf { web })
                info = null
            }
        }
    }
    return songs
}

fun parseCsv(text: String): List<SourceSong> {
    val clean = text.removePrefix(BOM)
    val records = csvRecords(clean, delimiterOf(lines(clean).firstOrNull().orEmpty())).filter { r -> r.any { it.isNotBlank() } }
    val header = records.firstOrNull()?.map { it.lowercase().filter(Char::isLetter) }
    val columns = if (header != null && header.any { it in TITLE_HEADERS }) Columns.of(header) else null
    return records.drop(if (columns != null) 1 else 0).mapNotNull { (columns ?: Columns.POSITIONAL).song(it) }
}

private const val BOM = "\uFEFF"

private fun isWebUrl(s: String) = s.startsWith("http://", ignoreCase = true) || s.startsWith("https://", ignoreCase = true)

private fun lines(text: String): List<String> = text.removePrefix(BOM).split("\r\n", "\n", "\r")

private fun splitArtistTitle(display: String): Pair<String, String> = display.indexOf(" - ").let { at ->
    if (at < 0) "" to display else display.substring(0, at).trim() to display.substring(at + 3).trim()
}

private fun fileStem(location: String): String {
    val path = if (location.startsWith("file:", ignoreCase = true)) runCatching { URI(location).path }.getOrNull() ?: location else location
    val name = path.substringAfterLast('/').substringAfterLast('\\')
    return (if (name.substringAfterLast('.', "").length in 1..4) name.substringBeforeLast('.') else name).replace('_', ' ').trim()
}

private fun delimiterOf(firstLine: String): Char {
    var quoted = false
    val counts = mutableMapOf(',' to 0, ';' to 0, '\t' to 0)
    for (c in firstLine) {
        when {
            c == '"' -> quoted = !quoted
            !quoted && c in counts -> counts[c] = counts.getValue(c) + 1
        }
    }
    return counts.entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key ?: ','
}

private fun csvRecords(text: String, delimiter: Char): List<List<String>> {
    val records = mutableListOf<List<String>>()
    var record = mutableListOf<String>()
    val field = StringBuilder()
    var quoted = false
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            quoted && c == '"' && text.getOrNull(i + 1) == '"' -> field.append('"').also { i++ }
            c == '"' && quoted -> quoted = false
            c == '"' && field.isBlank() -> {
                field.clear()
                quoted = true
            }
            quoted -> field.append(c)
            c == delimiter -> record += field.toString().also { field.clear() }
            c == '\r' || c == '\n' -> {
                if (c == '\r' && text.getOrNull(i + 1) == '\n') i++
                record += field.toString().also { field.clear() }
                records += record
                record = mutableListOf()
            }
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || record.isNotEmpty()) records += record + field.toString()
    return records
}

private val TITLE_HEADERS = setOf("title", "track", "trackname", "tracktitle", "song", "songname", "songtitle", "name")
private val ARTIST_HEADERS = setOf("artist", "artists", "artistname", "artistnames", "performer")
private val ALBUM_HEADERS = setOf("album", "albumname", "albumtitle")
private val DURATION_MS_HEADERS = setOf("durationms", "lengthms")
private val DURATION_HEADERS = setOf("duration", "length", "time")
private val LINK_HEADERS = setOf("url", "link", "youtube", "youtubeurl", "youtubelink", "videourl")

private data class Columns(val title: Int, val artist: Int, val album: Int, val durationMs: Int, val duration: Int, val link: Int) {
    fun song(record: List<String>): SourceSong? {
        fun cell(i: Int) = record.getOrNull(i)?.trim().orEmpty()
        val title = cell(title)
        val link = cell(link).takeIf(::isWebUrl)
        if (title.isEmpty() && link == null) return null
        val ms = cell(durationMs).toLongOrNull()?.takeIf { it > 0 } ?: clockDurationMs(cell(duration))
        return SourceSong(title = title, artist = cell(artist), album = cell(album), durationMs = ms, link = link)
    }

    companion object {
        val POSITIONAL = Columns(0, 1, 2, -1, -1, -1)

        fun of(h: List<String>) = Columns(
            h.indexOfFirst { it in TITLE_HEADERS }, h.indexOfFirst { it in ARTIST_HEADERS }, h.indexOfFirst { it in ALBUM_HEADERS },
            h.indexOfFirst { it in DURATION_MS_HEADERS }, h.indexOfFirst { it in DURATION_HEADERS }, h.indexOfFirst { it in LINK_HEADERS },
        )
    }
}

private fun clockDurationMs(text: String): Long? {
    val parts = text.split(':').map { it.toLongOrNull() ?: return null }
    if (parts.size !in 1..3) return null
    return parts.fold(0L) { total, part -> total * 60 + part }.takeIf { it > 0 }?.times(1_000)
}
