package app.sitara.music.source.spotify

import app.sitara.music.core.model.SpotifyLink
import java.net.URI

fun spotifyLinkFrom(text: String): SpotifyLink? = text.trim().split(SPACES).firstNotNullOfOrNull(::fromToken)

fun isSpotifySongLink(text: String): Boolean = text.trim().split(SPACES).any { token ->
    token.startsWith("spotify:track:") || pathOf(token)?.let { kindAndId(it)?.first == "track" } == true
}

private fun fromToken(token: String): SpotifyLink? {
    if (token.startsWith("spotify:")) {
        val parts = token.split(':')
        return if (parts.size == 3) link(parts[1], parts[2]) else null
    }
    return pathOf(token)?.let(::kindAndId)?.let { (k, id) -> link(k, id) }
}

private fun pathOf(token: String): List<String>? {
    val uri = runCatching { URI(if (token.startsWith("http")) token else "https://$token") }.getOrNull() ?: return null
    if (uri.host != "open.spotify.com" && uri.host != "play.spotify.com") return null
    return uri.path.orEmpty().split('/').filter(String::isNotEmpty)
}

private fun kindAndId(path: List<String>): Pair<String, String>? =
    path.dropWhile { it.startsWith("intl-") || it == "embed" }.takeIf { it.size >= 2 }?.let { it[0] to it[1] }

private fun link(kind: String, id: String): SpotifyLink? = when {
    !ID.matches(id) -> null
    kind == "playlist" -> SpotifyLink(SpotifyLink.Kind.PLAYLIST, id)
    kind == "album" -> SpotifyLink(SpotifyLink.Kind.ALBUM, id)
    else -> null
}

private val ID = Regex("[A-Za-z0-9]{22}")
private val SPACES = Regex("\\s+")
