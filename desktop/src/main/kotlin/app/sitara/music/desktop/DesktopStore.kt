package app.sitara.music.desktop

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.LibraryLayout
import app.sitara.music.core.model.LibrarySort
import app.sitara.music.core.model.Listen
import app.sitara.music.core.model.RepeatMode
import app.sitara.music.core.model.SavedQueue
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SurfaceTone
import app.sitara.music.core.model.Track
import app.sitara.music.core.model.UserPlaylist
import com.grack.nanojson.JsonArray
import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import com.grack.nanojson.JsonParserException
import com.grack.nanojson.JsonWriter
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import java.nio.file.StandardCopyOption

/** Reason a Sitara JSON backup could not be imported. */
enum class DesktopBackupProblem { NOT_A_BACKUP, DAMAGED, NEWER_VERSION }

class DesktopBackupException(val problem: DesktopBackupProblem) : Exception(problem.name)

/** Summary of items included in an exported or imported Sitara backup. */
data class DesktopBackupSummary(
    val likedSongs: Int,
    val playlists: Int,
    val plays: Int,
)

/** Result of importing a Sitara JSON backup into desktop state. */
data class DesktopBackupImport(
    val data: DesktopAppData,
    val summary: DesktopBackupSummary,
)

/** Full persistent state of Sitara Desktop stored in local JSON. */
data class DesktopAppData(
    val likedTracks: List<Track> = emptyList(),
    val likedAtMs: Map<String, Long> = emptyMap(),
    val savedAlbums: List<Album> = emptyList(),
    val savedArtists: List<Artist> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val playHistory: List<Listen> = emptyList(),
    val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK),
    val transliterationEnabled: Boolean = true,
    val languageCode: String = DesktopLanguage.ENGLISH.code,
    val volume: Float = 0.85f,
    val savedQueue: SavedQueue? = null,
) {
    val likedTrackIds: Set<String> get() = likedTracks.mapTo(LinkedHashSet()) { it.id }
}

/**
 * Local JSON persistence store for Sitara Desktop using `nanojson`.
 *
 * State lives in the OS-standard user configuration directory (`~/.config/sitara` on Linux,
 * `~/Library/Application Support/Sitara` on macOS, `%APPDATA%/Sitara` on Windows), and may be
 * overridden with any temporary directory for deterministic testing.
 */
class DesktopStore(
    val configDir: Path = defaultConfigDir(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    val stateFile: Path = configDir.resolve(STATE_FILE_NAME)

    /** Loads persisted desktop state; corrupt or missing files fall back cleanly to defaults. */
    fun load(): DesktopAppData {
        if (!Files.exists(stateFile)) return DesktopAppData()
        val text = try {
            Files.readString(stateFile, StandardCharsets.UTF_8)
        } catch (_: IOException) {
            return DesktopAppData()
        }
        return parseStateJson(text)
    }

    /** Atomically writes [data] to [stateFile] so sudden exits never leave truncated JSON. */
    fun save(data: DesktopAppData) {
        Files.createDirectories(configDir)
        val jsonText = encodeStateJson(data)
        val tmp = configDir.resolve("$STATE_FILE_NAME.tmp")
        Files.writeString(tmp, jsonText, StandardCharsets.UTF_8)
        try {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Exports [data] as an Android-Sitara-compatible versioned JSON backup (`sitara-backup` v2). */
    fun exportBackup(
        data: DesktopAppData,
        appVersion: String = APP_VERSION,
    ): Pair<String, DesktopBackupSummary> {
        val now = clock()
        val root = JsonObject().apply {
            put("format", BACKUP_FORMAT)
            put("schemaVersion", BACKUP_SCHEMA_VERSION)
            put("appVersion", appVersion)
            put("createdAt", now)
            put(
                "liked",
                JsonArray().apply {
                    data.likedTracks.forEach { track ->
                        add(
                            JsonObject().apply {
                                put("track", track.toBackupJson())
                                put("likedAt", data.likedAtMs[track.id] ?: now)
                            },
                        )
                    }
                },
            )
            put(
                "savedAlbums",
                JsonArray().apply {
                    data.savedAlbums.forEach { album ->
                        add(
                            JsonObject().apply {
                                put("id", album.id)
                                put("title", album.title)
                                put("artist", album.artist)
                                album.year?.let { put("year", it) }
                                put("artworkColors", album.artwork.colors.toIntJsonArray())
                                album.artwork.imageUrl?.let { put("artworkUrl", it) }
                                album.artistId?.let { put("artistId", it) }
                                put("savedAt", now)
                            },
                        )
                    }
                },
            )
            put(
                "savedArtists",
                JsonArray().apply {
                    data.savedArtists.forEach { artist ->
                        add(
                            JsonObject().apply {
                                put("id", artist.id)
                                put("name", artist.name)
                                put("artworkColors", artist.artwork.colors.toIntJsonArray())
                                artist.artwork.imageUrl?.let { put("artworkUrl", it) }
                                put("savedAt", now)
                            },
                        )
                    }
                },
            )
            put(
                "playlists",
                JsonArray().apply {
                    data.playlists.forEach { playlist ->
                        add(
                            JsonObject().apply {
                                put("name", playlist.name)
                                put("createdAt", now)
                                put("updatedAt", now)
                                put(
                                    "songs",
                                    JsonArray().apply {
                                        playlist.tracks.forEach { track ->
                                            add(
                                                JsonObject().apply {
                                                    put("track", track.toBackupJson())
                                                    put("addedAt", now)
                                                },
                                            )
                                        }
                                    },
                                )
                            },
                        )
                    }
                },
            )
            put(
                "history",
                JsonArray().apply {
                    data.playHistory.forEach { listen ->
                        add(
                            JsonObject().apply {
                                put("track", listen.track.toBackupJson())
                                put("playedAt", listen.startedAtMs)
                                put("listenedMs", listen.listenedMs)
                            },
                        )
                    }
                },
            )
            put("songVolume", JsonArray())
            put("lyricsSource", JsonArray())
            put(
                "settings",
                JsonObject().apply {
                    encodeSettingsMap(data.settings, data.recentSearches).forEach { (k, v) -> put(k, v) }
                    put(KEY_DESKTOP_TRANSLITERATION, data.transliterationEnabled.toString())
                    put(KEY_DESKTOP_LANGUAGE, data.languageCode)
                },
            )
        }
        val summary = DesktopBackupSummary(
            likedSongs = data.likedTracks.size,
            playlists = data.playlists.size,
            plays = data.playHistory.size,
        )
        return JsonWriter.string(root) to summary
    }

    /** Writes a Sitara backup file to [target] and returns its summary. */
    fun exportBackupToFile(target: Path, data: DesktopAppData): DesktopBackupSummary {
        target.parent?.let { Files.createDirectories(it) }
        val (text, summary) = exportBackup(data)
        Files.writeString(target, text, StandardCharsets.UTF_8)
        return summary
    }

    /** Imports an Android or Desktop Sitara JSON backup and returns updated [DesktopAppData]. */
    fun importBackup(jsonText: String, current: DesktopAppData = DesktopAppData()): DesktopBackupImport {
        val root = try {
            JsonParser.`object`().from(jsonText)
        } catch (_: JsonParserException) {
            val problem = if (jsonText.contains("\"$BACKUP_FORMAT\"")) {
                DesktopBackupProblem.DAMAGED
            } else {
                DesktopBackupProblem.NOT_A_BACKUP
            }
            throw DesktopBackupException(problem)
        }
        if (root["format"] != BACKUP_FORMAT) {
            throw DesktopBackupException(DesktopBackupProblem.NOT_A_BACKUP)
        }
        val version = (root["schemaVersion"] as? Number)?.toInt()
            ?: throw DesktopBackupException(DesktopBackupProblem.DAMAGED)
        if (version > BACKUP_SCHEMA_VERSION) {
            throw DesktopBackupException(DesktopBackupProblem.NEWER_VERSION)
        }
        if (version < 1) {
            throw DesktopBackupException(DesktopBackupProblem.DAMAGED)
        }

        val likedPairs = requireArray(root, "liked").map { item ->
            val obj = item as? JsonObject ?: damaged()
            val track = requireTrack(obj, "track")
            val likedAt = (obj["likedAt"] as? Number)?.toLong()?.takeIf { it >= 0L } ?: damaged()
            track to likedAt
        }.distinctBy { it.first.id }

        val albums = requireArray(root, "savedAlbums").map { item ->
            val obj = item as? JsonObject ?: damaged()
            Album(
                id = requireNonBlankString(obj, "id"),
                title = requireNonBlankString(obj, "title"),
                artist = requireString(obj, "artist"),
                year = (obj["year"] as? Number)?.toInt(),
                artwork = Artwork(
                    colors = requireColors(obj, "artworkColors"),
                    imageUrl = optionalString(obj, "artworkUrl"),
                ),
                tracks = emptyList(),
                artistId = optionalString(obj, "artistId"),
            )
        }.distinctBy { it.id }

        val artists = requireArray(root, "savedArtists").map { item ->
            val obj = item as? JsonObject ?: damaged()
            Artist(
                id = requireNonBlankString(obj, "id"),
                name = requireNonBlankString(obj, "name"),
                artwork = Artwork(
                    colors = requireColors(obj, "artworkColors"),
                    imageUrl = optionalString(obj, "artworkUrl"),
                ),
            )
        }.distinctBy { it.id }

        val playlists = requireArray(root, "playlists").mapIndexed { index, item ->
            val obj = item as? JsonObject ?: damaged()
            val name = requireNonBlankString(obj, "name")
            val tracks = requireArray(obj, "songs").map { songItem ->
                val songObj = songItem as? JsonObject ?: damaged()
                requireTrack(songObj, "track")
            }
            UserPlaylist(id = (index + 1).toLong(), name = name, tracks = tracks)
        }

        val history = requireArray(root, "history").map { item ->
            val obj = item as? JsonObject ?: damaged()
            val track = requireTrack(obj, "track")
            val playedAt = (obj["playedAt"] as? Number)?.toLong()?.takeIf { it >= 0L } ?: damaged()
            val listenedMs = (obj["listenedMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            Listen(track = track, startedAtMs = playedAt, listenedMs = listenedMs)
        }

        val settingsObj = root["settings"] as? JsonObject ?: damaged()
        val settingsMap = LinkedHashMap<String, String>()
        settingsObj.forEach { (key, value) ->
            if (value !is String) damaged()
            settingsMap[key] = value
        }
        val decodedSettings = decodeSettingsMap(settingsMap)
        val restoredTranslit = settingsMap[KEY_DESKTOP_TRANSLITERATION]?.toBooleanStrictOrNull()
            ?: current.transliterationEnabled
        val restoredLanguage = settingsMap[KEY_DESKTOP_LANGUAGE]?.takeIf { it.isNotBlank() }
            ?: current.languageCode

        val updated = current.copy(
            likedTracks = likedPairs.map { it.first },
            likedAtMs = likedPairs.associate { it.first.id to it.second },
            savedAlbums = albums,
            savedArtists = artists,
            playlists = playlists,
            recentSearches = decodedSettings.recentSearches.ifEmpty { current.recentSearches },
            playHistory = history,
            settings = decodedSettings,
            transliterationEnabled = restoredTranslit,
            languageCode = restoredLanguage,
        )
        return DesktopBackupImport(
            data = updated,
            summary = DesktopBackupSummary(
                likedSongs = updated.likedTracks.size,
                playlists = updated.playlists.size,
                plays = updated.playHistory.size,
            ),
        )
    }

    /** Reads and imports a Sitara JSON backup file from [source]. */
    fun importBackupFromFile(source: Path, current: DesktopAppData = DesktopAppData()): DesktopBackupImport {
        val text = Files.readString(source, StandardCharsets.UTF_8)
        return importBackup(text, current)
    }

    private fun encodeStateJson(data: DesktopAppData): String {
        val root = JsonObject().apply {
            put("version", STATE_SCHEMA_VERSION)
            put("transliterationEnabled", data.transliterationEnabled)
            put("languageCode", data.languageCode)
            put("volume", data.volume.toDouble())
            put(
                "likedTracks",
                JsonArray().apply {
                    data.likedTracks.forEach { track ->
                        add(
                            JsonObject().apply {
                                put("track", track.toBackupJson())
                                put("likedAt", data.likedAtMs[track.id] ?: 0L)
                            },
                        )
                    }
                },
            )
            put(
                "savedAlbums",
                JsonArray().apply {
                    data.savedAlbums.forEach { album ->
                        add(
                            JsonObject().apply {
                                put("id", album.id)
                                put("title", album.title)
                                put("artist", album.artist)
                                album.year?.let { put("year", it) }
                                put("artworkColors", album.artwork.colors.toIntJsonArray())
                                album.artwork.imageUrl?.let { put("artworkUrl", it) }
                                album.artistId?.let { put("artistId", it) }
                            },
                        )
                    }
                },
            )
            put(
                "savedArtists",
                JsonArray().apply {
                    data.savedArtists.forEach { artist ->
                        add(
                            JsonObject().apply {
                                put("id", artist.id)
                                put("name", artist.name)
                                put("artworkColors", artist.artwork.colors.toIntJsonArray())
                                artist.artwork.imageUrl?.let { put("artworkUrl", it) }
                            },
                        )
                    }
                },
            )
            put(
                "playlists",
                JsonArray().apply {
                    data.playlists.forEach { playlist ->
                        add(
                            JsonObject().apply {
                                put("id", playlist.id)
                                put("name", playlist.name)
                                put(
                                    "tracks",
                                    JsonArray().apply {
                                        playlist.tracks.forEach { add(it.toBackupJson()) }
                                    },
                                )
                            },
                        )
                    }
                },
            )
            put(
                "recentSearches",
                JsonArray().apply {
                    data.recentSearches.take(MAX_RECENT_SEARCHES).forEach { add(it) }
                },
            )
            put(
                "playHistory",
                JsonArray().apply {
                    data.playHistory.takeLast(MAX_HISTORY_ENTRIES).forEach { listen ->
                        add(
                            JsonObject().apply {
                                put("track", listen.track.toBackupJson())
                                put("startedAtMs", listen.startedAtMs)
                                put("listenedMs", listen.listenedMs)
                            },
                        )
                    }
                },
            )
            put(
                "settings",
                JsonObject().apply {
                    encodeSettingsMap(data.settings, data.recentSearches).forEach { (k, v) -> put(k, v) }
                },
            )
            data.savedQueue?.let { queue ->
                put(
                    "savedQueue",
                    JsonObject().apply {
                        put("currentIndex", queue.currentIndex)
                        put("positionMs", queue.positionMs)
                        put("repeatMode", queue.repeatMode.name)
                        put(
                            "tracks",
                            JsonArray().apply {
                                queue.tracks.forEach { add(it.toBackupJson()) }
                            },
                        )
                        queue.unshuffledOrder?.let { order ->
                            put("unshuffledOrder", order.toIntJsonArray())
                        }
                    },
                )
            }
        }
        return JsonWriter.string(root)
    }

    private fun parseStateJson(text: String): DesktopAppData {
        val root = try {
            JsonParser.`object`().from(text)
        } catch (_: JsonParserException) {
            return DesktopAppData()
        }

        val likedPairs = (root["likedTracks"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val track = (obj["track"] as? JsonObject)?.toTrackOrNull() ?: return@mapNotNull null
            val likedAt = (obj["likedAt"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            track to likedAt
        }.distinctBy { it.first.id }

        val albums = (root["savedAlbums"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val title = (obj["title"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val colors = (obj["artworkColors"] as? JsonArray).toColorListOrDefault()
            Album(
                id = id,
                title = title,
                artist = (obj["artist"] as? String).orEmpty(),
                year = (obj["year"] as? Number)?.toInt(),
                artwork = Artwork(colors, optionalString(obj, "artworkUrl")),
                tracks = emptyList(),
                artistId = optionalString(obj, "artistId"),
            )
        }.distinctBy { it.id }

        val artists = (root["savedArtists"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val id = (obj["id"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val name = (obj["name"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val colors = (obj["artworkColors"] as? JsonArray).toColorListOrDefault()
            Artist(id = id, name = name, artwork = Artwork(colors, optionalString(obj, "artworkUrl")))
        }.distinctBy { it.id }

        val playlists = (root["playlists"] as? JsonArray).orEmpty().mapIndexedNotNull { index, entry ->
            val obj = entry as? JsonObject ?: return@mapIndexedNotNull null
            val name = (obj["name"] as? String)?.takeIf { it.isNotBlank() } ?: return@mapIndexedNotNull null
            val id = (obj["id"] as? Number)?.toLong() ?: (index + 1).toLong()
            val tracks = (obj["tracks"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toTrackOrNull() }
            UserPlaylist(id = id, name = name, tracks = tracks)
        }

        val recentSearches = (root["recentSearches"] as? JsonArray).orEmpty()
            .mapNotNull { it as? String }
            .filter { it.isNotBlank() }
            .distinct()
            .take(MAX_RECENT_SEARCHES)

        val playHistory = (root["playHistory"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val track = (obj["track"] as? JsonObject)?.toTrackOrNull() ?: return@mapNotNull null
            val started = (obj["startedAtMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            val listened = (obj["listenedMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
            Listen(track = track, startedAtMs = started, listenedMs = listened)
        }

        val settingsMap = (root["settings"] as? JsonObject)?.entries
            ?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }
            ?.toMap()
            .orEmpty()
        val settings = decodeSettingsMap(settingsMap).let {
            if (recentSearches.isNotEmpty()) it.copy(recentSearches = recentSearches) else it
        }

        val savedQueue = (root["savedQueue"] as? JsonObject)?.let { qObj ->
            val tracks = (qObj["tracks"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.toTrackOrNull() }
            if (tracks.isEmpty()) {
                null
            } else {
                val idx = ((qObj["currentIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, tracks.lastIndex)
                val pos = ((qObj["positionMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
                val repeat = (qObj["repeatMode"] as? String)
                    ?.let { name -> RepeatMode.entries.firstOrNull { it.name == name } }
                    ?: RepeatMode.OFF
                val unshuffled = (qObj["unshuffledOrder"] as? JsonArray)
                    ?.mapNotNull { (it as? Number)?.toInt() }
                    ?.takeIf { it.size == tracks.size }
                SavedQueue(tracks, idx, pos, repeat, unshuffled)
            }
        }

        val translit = root["transliterationEnabled"] as? Boolean ?: true
        val language = (root["languageCode"] as? String)?.takeIf { it.isNotBlank() } ?: DesktopLanguage.ENGLISH.code
        val volume = ((root["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f)

        return DesktopAppData(
            likedTracks = likedPairs.map { it.first },
            likedAtMs = likedPairs.associate { it.first.id to it.second },
            savedAlbums = albums,
            savedArtists = artists,
            playlists = playlists,
            recentSearches = recentSearches.ifEmpty { settings.recentSearches },
            playHistory = playHistory,
            settings = settings,
            transliterationEnabled = translit,
            languageCode = language,
            volume = volume,
            savedQueue = savedQueue,
        )
    }

    companion object {
        const val APP_VERSION = "3.0.0"
        const val BACKUP_FORMAT = "sitara-backup"
        const val BACKUP_SCHEMA_VERSION = 2
        const val STATE_FILE_NAME = "sitara-desktop-state.json"
        private const val STATE_SCHEMA_VERSION = 1
        private const val MAX_RECENT_SEARCHES = 20
        private const val MAX_HISTORY_ENTRIES = 2_000
        private const val KEY_DESKTOP_TRANSLITERATION = "desktop_transliteration"
        private const val KEY_DESKTOP_LANGUAGE = "desktop_language"

        /** Resolves OS-standard Sitara config directory for Linux, macOS, and Windows. */
        fun defaultConfigDir(
            osName: String = System.getProperty("os.name").orEmpty(),
            userHome: String = System.getProperty("user.home").orEmpty(),
            env: Map<String, String> = System.getenv(),
        ): Path {
            val lowerOs = osName.lowercase()
            return when {
                lowerOs.contains("mac") -> Paths.get(userHome, "Library", "Application Support", "Sitara")
                lowerOs.contains("win") -> {
                    val appData = env["APPDATA"]?.takeIf { it.isNotBlank() }
                    if (appData != null) {
                        Paths.get(appData, "Sitara")
                    } else {
                        Paths.get(userHome, "AppData", "Roaming", "Sitara")
                    }
                }
                else -> {
                    val xdg = env["XDG_CONFIG_HOME"]?.takeIf { it.isNotBlank() }
                    if (xdg != null) {
                        Paths.get(xdg, "sitara")
                    } else {
                        Paths.get(userHome, ".config", "sitara")
                    }
                }
            }
        }
    }
}

private fun damaged(): Nothing = throw DesktopBackupException(DesktopBackupProblem.DAMAGED)

private fun List<Int>.toIntJsonArray(): JsonArray = JsonArray().apply { this@toIntJsonArray.forEach { add(it) } }

private fun Track.toBackupJson(): JsonObject = JsonObject().apply {
    put("id", id)
    put("title", title)
    put("artist", artist)
    put("album", album)
    put("durationMs", durationMs)
    put("artworkColors", artwork.colors.toIntJsonArray())
    artwork.imageUrl?.let { put("artworkUrl", it) }
    put("explicit", explicit)
    artistId?.let { put("artistId", it) }
}

private fun JsonObject.toTrackOrNull(): Track? {
    val id = (this["id"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val title = (this["title"] as? String)?.takeIf { it.isNotBlank() } ?: return null
    val artist = (this["artist"] as? String).orEmpty()
    val album = (this["album"] as? String).orEmpty()
    val durationMs = ((this["durationMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L)
    val colors = (this["artworkColors"] as? JsonArray).toColorListOrDefault()
    val artworkUrl = optionalString(this, "artworkUrl")
    val explicit = this["explicit"] as? Boolean ?: false
    val artistId = optionalString(this, "artistId")
    return Track(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = durationMs,
        artwork = Artwork(colors, artworkUrl),
        explicit = explicit,
        artistId = artistId,
    )
}

private fun JsonArray?.toColorListOrDefault(): List<Int> =
    this?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.isNotEmpty() }
        ?: listOf(0xFFFF9F1C.toInt(), 0xFF14141A.toInt())

private fun requireArray(obj: JsonObject, key: String): JsonArray =
    obj[key] as? JsonArray ?: damaged()

private fun requireString(obj: JsonObject, key: String): String =
    obj[key] as? String ?: damaged()

private fun requireNonBlankString(obj: JsonObject, key: String): String =
    requireString(obj, key).takeIf { it.isNotBlank() } ?: damaged()

private fun optionalString(obj: JsonObject, key: String): String? =
    (obj[key] as? String)?.takeIf { it.isNotBlank() }

private fun requireColors(obj: JsonObject, key: String): List<Int> {
    val array = requireArray(obj, key)
    if (array.isEmpty()) damaged()
    return array.map { (it as? Number)?.toInt() ?: damaged() }
}

private fun requireTrack(parent: JsonObject, key: String): Track {
    val obj = parent[key] as? JsonObject ?: damaged()
    val duration = (obj["durationMs"] as? Number)?.toLong()?.takeIf { it >= 0L } ?: damaged()
    val explicit = obj["explicit"] as? Boolean ?: damaged()
    return Track(
        id = requireNonBlankString(obj, "id"),
        title = requireNonBlankString(obj, "title"),
        artist = requireString(obj, "artist"),
        album = requireString(obj, "album"),
        durationMs = duration,
        artwork = Artwork(
            colors = requireColors(obj, "artworkColors"),
            imageUrl = optionalString(obj, "artworkUrl"),
        ),
        explicit = explicit,
        artistId = optionalString(obj, "artistId"),
    )
}

/** Encodes [SitaraSettings] using Android Sitara's exact `SettingsCodec` keys for backup portability. */
private fun encodeSettingsMap(s: SitaraSettings, recentSearches: List<String>): Map<String, String> = mapOf(
    "dark_mode" to s.darkMode.name,
    "pure_black" to s.pureBlack.toString(),
    "dynamic_color" to s.dynamicColor.toString(),
    "accent" to s.accent.name,
    "artwork_colors_across_app" to s.artworkColorsAcrossApp.toString(),
    "surface_tone" to s.surfaceTone.name,
    "reduced_motion" to s.reducedMotion.toString(),
    "crossfade_seconds" to s.crossfadeSeconds.toString(),
    "normalisation" to s.normalisation.toString(),
    "target_lufs" to s.targetLufs.toString(),
    "download_wifi_only" to s.downloadOnWifiOnly.toString(),
    "download_cap" to s.downloadCap.name,
    "download_liked_songs" to s.downloadLikedSongs.toString(),
    "skip_silence" to s.skipSilence.toString(),
    "automix" to s.automix.toString(),
    "equaliser_on" to s.equaliser.enabled.toString(),
    "equaliser_bands" to s.equaliser.bandsDb.joinToString(","),
    "equaliser_preamp" to s.equaliser.preampDb.toString(),
    "equaliser_system" to s.equaliser.useSystem.toString(),
    "equaliser_spatial_width" to s.equaliser.spatialWidth.toString(),
    "equaliser_bass_warmth" to s.equaliser.bassWarmth.toString(),
    "search_filter" to s.searchFilter.name,
    "recent_searches" to recentSearches.joinToString("\n"),
    "library_layout" to s.libraryLayout.name,
    "library_sort" to s.librarySort.name,
    "pause_listening_history" to s.pauseListeningHistory.toString(),
    "wifi_quality" to s.wifiQuality.name,
    "mobile_quality" to s.mobileQuality.name,
    "translation_language" to s.translationLanguage.orEmpty(),
    "lyrics_offset_ms" to s.lyricsOffsetMs.toString(),
    "pure_bypass" to s.pureBypass.toString(),
)

private fun decodeSettingsMap(map: Map<String, String>): SitaraSettings {
    val d = SitaraSettings(darkMode = DarkMode.DARK)
    val gain = EqualiserSettings.MAX_GAIN_DB
    val bands = map["equaliser_bands"]
        ?.split(',')
        ?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-gain, gain) }
        ?.takeIf { it.size == EqualiserSettings.BAND_COUNT }
        ?: d.equaliser.bandsDb
    return SitaraSettings(
        darkMode = map["dark_mode"]?.let { v -> DarkMode.entries.firstOrNull { it.name == v } } ?: d.darkMode,
        pureBlack = map["pure_black"]?.toBooleanStrictOrNull() ?: d.pureBlack,
        dynamicColor = map["dynamic_color"]?.toBooleanStrictOrNull() ?: d.dynamicColor,
        accent = map["accent"]?.let { v -> AccentColor.entries.firstOrNull { it.name == v } } ?: d.accent,
        artworkColorsAcrossApp = map["artwork_colors_across_app"]?.toBooleanStrictOrNull() ?: d.artworkColorsAcrossApp,
        surfaceTone = map["surface_tone"]?.let { v -> SurfaceTone.entries.firstOrNull { it.name == v } } ?: d.surfaceTone,
        reducedMotion = map["reduced_motion"]?.toBooleanStrictOrNull() ?: d.reducedMotion,
        crossfadeSeconds = map["crossfade_seconds"]?.toIntOrNull()?.coerceIn(0, SitaraSettings.MAX_CROSSFADE_SECONDS) ?: d.crossfadeSeconds,
        normalisation = map["normalisation"]?.toBooleanStrictOrNull() ?: d.normalisation,
        targetLufs = map["target_lufs"]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs,
        downloadOnWifiOnly = map["download_wifi_only"]?.toBooleanStrictOrNull() ?: d.downloadOnWifiOnly,
        downloadCap = map["download_cap"]?.let { v -> DownloadCap.entries.firstOrNull { it.name == v } } ?: d.downloadCap,
        downloadLikedSongs = map["download_liked_songs"]?.toBooleanStrictOrNull() ?: d.downloadLikedSongs,
        skipSilence = map["skip_silence"]?.toBooleanStrictOrNull() ?: d.skipSilence,
        automix = map["automix"]?.toBooleanStrictOrNull() ?: d.automix,
        equaliser = EqualiserSettings(
            enabled = map["equaliser_on"]?.toBooleanStrictOrNull() ?: d.equaliser.enabled,
            bandsDb = bands,
            preampDb = map["equaliser_preamp"]?.toIntOrNull()?.coerceIn(-gain, gain) ?: d.equaliser.preampDb,
            useSystem = map["equaliser_system"]?.toBooleanStrictOrNull() ?: d.equaliser.useSystem,
            spatialWidth = map["equaliser_spatial_width"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: d.equaliser.spatialWidth,
            bassWarmth = map["equaliser_bass_warmth"]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: d.equaliser.bassWarmth,
        ),
        searchFilter = map["search_filter"]?.let { v -> SearchFilter.entries.firstOrNull { it.name == v } } ?: d.searchFilter,
        recentSearches = map["recent_searches"]?.lines()?.filter { it.isNotBlank() } ?: d.recentSearches,
        libraryLayout = map["library_layout"]?.let { v -> LibraryLayout.entries.firstOrNull { it.name == v } } ?: d.libraryLayout,
        librarySort = map["library_sort"]?.let { v -> LibrarySort.entries.firstOrNull { it.name == v } } ?: d.librarySort,
        pauseListeningHistory = map["pause_listening_history"]?.toBooleanStrictOrNull() ?: d.pauseListeningHistory,
        wifiQuality = map["wifi_quality"]?.let { v -> AudioQuality.entries.firstOrNull { it.name == v } } ?: d.wifiQuality,
        mobileQuality = map["mobile_quality"]?.let { v -> AudioQuality.entries.firstOrNull { it.name == v } } ?: d.mobileQuality,
        translationLanguage = map["translation_language"]?.takeIf { it.isNotBlank() },
        lyricsOffsetMs = map["lyrics_offset_ms"]?.toLongOrNull()
            ?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS)
            ?: d.lyricsOffsetMs,
        pureBypass = map["pure_bypass"]?.toBooleanStrictOrNull() ?: d.pureBypass,
    )
}
