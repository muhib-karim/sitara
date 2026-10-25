package app.sitara.music.core.data.export

import java.util.Locale

/**
 * "Artist - Title.ext" made safe for any folder: characters file systems refuse become spaces, runs of spaces and
 * dots at the ends go, and the name is cut to [MAX_NAME_BYTES] bytes of UTF-8 before the extension (file systems count
 * bytes, and a Bangla letter takes three), never inside a character. A [suffix] (" (2)" for a second song of one
 * name) goes after the cut, so a long name keeps it.
 */
fun exportFileName(artist: String, title: String, extension: String, suffix: String = ""): String {
    val stem = listOf(artist, title).map(::clean).filter { it.isNotEmpty() }.joinToString(" - ").ifEmpty { "Untitled" }
    val cut = stem.takeUtf8(MAX_NAME_BYTES - suffix.toByteArray().size).trimEnd(' ', '.', '-')
    return "$cut$suffix.$extension"
}

/** As many whole characters (code points) from the start as fit in [bytes] bytes of UTF-8. */
private fun String.takeUtf8(bytes: Int): String {
    var used = 0
    var end = 0
    while (end < length) {
        val point = codePointAt(end)
        val size = String(Character.toChars(point)).toByteArray().size
        if (used + size > bytes) break
        used += size
        end += Character.charCount(point)
    }
    return substring(0, end)
}

/** The same name with another extension, for the .lrc beside a song. */
fun sidecarName(fileName: String, extension: String): String = fileName.substringBeforeLast('.') + "." + extension

private fun clean(part: String): String = part
    .map { c -> if (c in RESERVED || c.code < 32 || c.code == 127) ' ' else c }
    .joinToString("")
    .replace(Regex("\\s+"), " ")
    .trim(' ', '.')

private const val RESERVED = "\\/:*?\"<>|"
// Room for an extension and a suffix within the 255 bytes most file systems allow a name.
private const val MAX_NAME_BYTES = 200

/**
 * An .lrc file for synced lyrics: `[ti:]`, `[ar:]`, `[al:]` and `[length:]` headers added unless the lyrics carry
 * their own, then the lines as they were stored.
 */
fun lrcFile(tags: SongTags, synced: String): String {
    val lines = synced.lines()
    val present = lines.mapNotNull { HEADER.matchEntire(it.trim())?.groupValues?.get(1)?.lowercase() }.toSet()
    val headers = buildList {
        if ("ti" !in present && tags.title.isNotBlank()) add("[ti:${tags.title}]")
        if ("ar" !in present && tags.artist.isNotBlank()) add("[ar:${tags.artist}]")
        if ("al" !in present && tags.album.isNotBlank()) add("[al:${tags.album}]")
        if ("length" !in present && tags.durationMs > 0) {
            val seconds = tags.durationMs / 1000
            // ASCII digits whatever the phone's language: LRC readers do not read Bengali ones.
            add(String.format(Locale.ROOT, "[length:%02d:%02d]", seconds / 60, seconds % 60))
        }
    }
    return (headers + lines.dropLastWhile { it.isBlank() }).joinToString("\n", postfix = "\n")
}

private val HEADER = Regex("\\[([A-Za-z]+):.*]")
