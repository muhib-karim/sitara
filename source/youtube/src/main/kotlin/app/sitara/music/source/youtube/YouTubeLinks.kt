package app.sitara.music.source.youtube

import java.net.URI

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
private val PLAYLIST_ID = Regex("[A-Za-z0-9_-]+")
private val SPACES = Regex("\\s+")
private val WATCH_HOSTS = setOf("youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com")
private val SHORT_HOSTS = setOf("youtu.be", "www.youtu.be")

fun isVideoId(id: String): Boolean = VIDEO_ID.matches(id)

fun isChannelId(id: String): Boolean = CHANNEL_ID.matches(id)

fun isPlaylistId(id: String): Boolean = PLAYLIST_ID.matches(id)

fun videoIdFromLink(text: String): String? = text.trim().split(SPACES).firstNotNullOfOrNull(::videoIdFromUrl)

fun playlistIdFromLink(text: String): String? = text.trim().split(SPACES).firstNotNullOfOrNull(::playlistIdFromToken)

private fun playlistIdFromToken(token: String): String? {
    val uri = webUri(token) ?: return null
    val host = uri.host.lowercase()
    val playlistPage = host in WATCH_HOSTS && (uri.path == "/playlist" || uri.path == "/watch") || host in SHORT_HOSTS
    return if (playlistPage) queryParam(uri.rawQuery, "list")?.takeIf(::isPlaylistId) else null
}

private fun webUri(token: String): URI? = runCatching { URI(if ("://" in token) token else "https://$token") }.getOrNull()
    ?.takeIf { it.scheme?.lowercase() in setOf("http", "https") && it.host != null }

private fun videoIdFromUrl(token: String): String? {
    val uri = webUri(token) ?: return null
    val host = uri.host.lowercase()
    return when {
        host in SHORT_HOSTS -> uri.path.orEmpty().removePrefix("/")
        host in WATCH_HOSTS && uri.path == "/watch" -> queryParam(uri.rawQuery, "v")
        else -> null
    }?.takeIf(::isVideoId)
}

internal fun queryParam(query: String?, key: String): String? = query?.split('&')?.firstOrNull { it.startsWith("$key=") }?.substringAfter('=')

internal fun channelIdFromUrl(url: String?): String? = url?.substringAfter("/channel/", "")?.substringBefore('/')?.substringBefore('?')?.takeIf(::isChannelId)

internal fun playlistIdFromUrl(url: String): String? = queryParam(url.substringAfter('?', ""), "list")?.takeIf(::isPlaylistId)
