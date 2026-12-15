package app.sitara.music.core.data.export

fun exportFileName(artist: String, title: String, extension: String, occurrence: Int = 1): String {
    require(occurrence > 0)
    val stem = listOf(artist, title).map(::clean).filter(String::isNotEmpty).joinToString(" - ").ifEmpty { "Untitled" }
    val suffix = if (occurrence == 1) "" else " ($occurrence)"
    val ending = "$suffix.$extension"
    val byteLimit = 240 - ending.toByteArray().size
    var end = 0
    var bytes = 0
    while (end < stem.length) {
        val next = end + Character.charCount(stem.codePointAt(end))
        val size = stem.substring(end, next).toByteArray().size
        if (next > MAX_NAME - suffix.length || bytes + size > byteLimit) break
        bytes += size
        end = next
    }
    return stem.substring(0, end).trimEnd(' ', '.', '-') + ending
}

fun sidecarName(fileName: String, extension: String): String = "${fileName.substringBeforeLast('.')}.$extension"

private fun clean(part: String) = part.map { if (it in RESERVED || it.code < 32) ' ' else it }.joinToString("").replace(SPACES, " ").trim(' ', '.')

fun lrcFile(tags: SongTags, synced: String): String {
    val lines = synced.lines()
    val present = lines.mapNotNull { HEADER.matchEntire(it.trim())?.groupValues?.get(1)?.lowercase() }.toSet()
    val headers = buildList {
        if ("ti" !in present && tags.title.isNotBlank()) add("[ti:${tags.title}]")
        if ("ar" !in present && tags.artist.isNotBlank()) add("[ar:${tags.artist}]")
        if ("al" !in present && tags.album.isNotBlank()) add("[al:${tags.album}]")
        if ("length" !in present && tags.durationMs > 0) add("[length:%02d:%02d]".format(tags.durationMs / 60_000, (tags.durationMs / 1000) % 60))
    }
    return (headers + lines.dropLastWhile(String::isBlank)).joinToString("\n", postfix = "\n")
}

private const val RESERVED = "\\/:*?\"<>|"
private const val MAX_NAME = 120
private val SPACES = Regex("\\s+")
private val HEADER = Regex("\\[([A-Za-z]+):.*]")
