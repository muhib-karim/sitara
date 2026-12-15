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

enum class DesktopBackupProblem { NOT_A_BACKUP, DAMAGED, NEWER_VERSION }
class DesktopBackupException(val problem: DesktopBackupProblem) : Exception(problem.name)
data class DesktopBackupSummary(val likedSongs: Int, val playlists: Int, val plays: Int)
data class DesktopBackupImport(val data: DesktopAppData, val summary: DesktopBackupSummary)

data class DesktopAppData(
    val likedTracks: List<Track> = emptyList(), val likedAtMs: Map<String, Long> = emptyMap(),
    val savedAlbums: List<Album> = emptyList(), val savedArtists: List<Artist> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(), val recentSearches: List<String> = emptyList(),
    val playHistory: List<Listen> = emptyList(), val settings: SitaraSettings = SitaraSettings(darkMode = DarkMode.DARK),
    val transliterationEnabled: Boolean = true, val languageCode: String = DesktopLanguage.ENGLISH.code,
    val volume: Float = 0.85f, val savedQueue: SavedQueue? = null,
) {
    val likedTrackIds: Set<String> get() = likedTracks.mapTo(LinkedHashSet()) { it.id }
}

/** Atomic local JSON persistence store + Android-compatible Sitara backup exporter/importer. */
class DesktopStore(val configDir: Path = defaultConfigDir(), private val clock: () -> Long = System::currentTimeMillis) {
    val stateFile: Path = configDir.resolve(STATE_FILE_NAME)

    fun load(): DesktopAppData {
        if (!Files.exists(stateFile)) return DesktopAppData()
        return try { parseStateJson(Files.readString(stateFile, StandardCharsets.UTF_8)) } catch (_: IOException) { DesktopAppData() }
    }

    fun save(data: DesktopAppData) {
        Files.createDirectories(configDir)
        val tmp = configDir.resolve("$STATE_FILE_NAME.tmp")
        Files.writeString(tmp, encodeStateJson(data), StandardCharsets.UTF_8)
        try {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: IOException) {
            Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING)
        }
    }

    fun exportBackup(data: DesktopAppData, appVersion: String = APP_VERSION): Pair<String, DesktopBackupSummary> {
        val now = clock()
        val root = jsonObj(
            "format" to BACKUP_FORMAT, "schemaVersion" to BACKUP_SCHEMA_VERSION, "appVersion" to appVersion, "createdAt" to now,
            "liked" to data.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (data.likedAtMs[it.id] ?: now)) },
            "savedAlbums" to data.savedAlbums.toJsonArray { it.toJson(savedAt = now) },
            "savedArtists" to data.savedArtists.toJsonArray { it.toJson(savedAt = now) },
            "playlists" to data.playlists.toJsonArray { pl -> jsonObj("name" to pl.name, "createdAt" to now, "updatedAt" to now, "songs" to pl.tracks.toJsonArray { jsonObj("track" to it.toJson(), "addedAt" to now) }) },
            "history" to data.playHistory.toJsonArray { jsonObj("track" to it.track.toJson(), "playedAt" to it.startedAtMs, "listenedMs" to it.listenedMs) },
            "songVolume" to JsonArray(), "lyricsSource" to JsonArray(),
            "settings" to JsonObject().apply {
                encodeSettingsMap(data.settings, data.recentSearches).forEach(::put)
                put(KEY_DESKTOP_TRANSLITERATION, data.transliterationEnabled.toString())
                put(KEY_DESKTOP_LANGUAGE, data.languageCode)
            },
        )
        return JsonWriter.string(root) to DesktopBackupSummary(data.likedTracks.size, data.playlists.size, data.playHistory.size)
    }

    fun exportBackupToFile(target: Path, data: DesktopAppData): DesktopBackupSummary {
        target.parent?.let(Files::createDirectories)
        val (text, summary) = exportBackup(data)
        Files.writeString(target, text, StandardCharsets.UTF_8)
        return summary
    }

    fun importBackup(jsonText: String, current: DesktopAppData = DesktopAppData()): DesktopBackupImport {
        val root = try {
            JsonParser.`object`().from(jsonText)
        } catch (_: JsonParserException) {
            throw DesktopBackupException(if (jsonText.contains("\"$BACKUP_FORMAT\"")) DesktopBackupProblem.DAMAGED else DesktopBackupProblem.NOT_A_BACKUP)
        }
        if (root["format"] != BACKUP_FORMAT) throw DesktopBackupException(DesktopBackupProblem.NOT_A_BACKUP)
        val version = (root["schemaVersion"] as? Number)?.toInt() ?: damaged()
        if (version > BACKUP_SCHEMA_VERSION) throw DesktopBackupException(DesktopBackupProblem.NEWER_VERSION)
        if (version < 1) damaged()

        val e = parseEntities(root, strict = true, likedKey = "liked", historyKey = "history", playedAtKey = "playedAt")
        val settingsObj = root["settings"] as? JsonObject ?: damaged()
        val settingsMap = settingsObj.entries.associate { (k, v) -> k to (v as? String ?: damaged()) }
        val decoded = decodeSettingsMap(settingsMap)
        val updated = current.copy(
            likedTracks = e.liked.map { it.first }, likedAtMs = e.liked.associate { it.first.id to it.second },
            savedAlbums = e.albums, savedArtists = e.artists, playlists = e.playlists, playHistory = e.history,
            recentSearches = decoded.recentSearches.ifEmpty { current.recentSearches }, settings = decoded,
            transliterationEnabled = settingsMap[KEY_DESKTOP_TRANSLITERATION]?.toBooleanStrictOrNull() ?: current.transliterationEnabled,
            languageCode = settingsMap[KEY_DESKTOP_LANGUAGE]?.takeIf { it.isNotBlank() } ?: current.languageCode,
        )
        return DesktopBackupImport(updated, DesktopBackupSummary(updated.likedTracks.size, updated.playlists.size, updated.playHistory.size))
    }

    fun importBackupFromFile(source: Path, current: DesktopAppData = DesktopAppData()): DesktopBackupImport =
        importBackup(Files.readString(source, StandardCharsets.UTF_8), current)

    private fun encodeStateJson(data: DesktopAppData): String {
        val root = jsonObj(
            "version" to STATE_SCHEMA_VERSION, "transliterationEnabled" to data.transliterationEnabled,
            "languageCode" to data.languageCode, "volume" to data.volume.toDouble(),
            "likedTracks" to data.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (data.likedAtMs[it.id] ?: 0L)) },
            "savedAlbums" to data.savedAlbums.toJsonArray { it.toJson() },
            "savedArtists" to data.savedArtists.toJsonArray { it.toJson() },
            "playlists" to data.playlists.toJsonArray { pl -> jsonObj("id" to pl.id, "name" to pl.name, "tracks" to pl.tracks.toJsonArray { it.toJson() }) },
            "recentSearches" to data.recentSearches.take(MAX_RECENT_SEARCHES).toJsonArray { it },
            "playHistory" to data.playHistory.takeLast(MAX_HISTORY_ENTRIES).toJsonArray { jsonObj("track" to it.track.toJson(), "startedAtMs" to it.startedAtMs, "listenedMs" to it.listenedMs) },
            "settings" to JsonObject().apply { encodeSettingsMap(data.settings, data.recentSearches).forEach(::put) },
        )
        data.savedQueue?.let { q ->
            root["savedQueue"] = jsonObj(
                "currentIndex" to q.currentIndex, "positionMs" to q.positionMs, "repeatMode" to q.repeatMode.name,
                "tracks" to q.tracks.toJsonArray { it.toJson() }, "unshuffledOrder" to q.unshuffledOrder?.toJsonArray { it },
            )
        }
        return JsonWriter.string(root)
    }

    private fun parseStateJson(text: String): DesktopAppData {
        val root = try { JsonParser.`object`().from(text) } catch (_: JsonParserException) { return DesktopAppData() }
        val e = parseEntities(root, strict = false, likedKey = "likedTracks", historyKey = "playHistory", playedAtKey = "startedAtMs")
        val recent = root.optArr("recentSearches").mapNotNull { it as? String }.filter(String::isNotBlank).distinct().take(MAX_RECENT_SEARCHES)
        val settingsMap = (root["settings"] as? JsonObject)?.entries?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap().orEmpty()
        val settings = decodeSettingsMap(settingsMap).let { if (recent.isNotEmpty()) it.copy(recentSearches = recent) else it }
        val savedQueue = (root["savedQueue"] as? JsonObject)?.let { q ->
            val tracks = q.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }
            if (tracks.isEmpty()) return@let null
            SavedQueue(
                tracks = tracks,
                currentIndex = ((q["currentIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, tracks.lastIndex),
                positionMs = ((q["positionMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L),
                repeatMode = enumByName(q["repeatMode"] as? String, RepeatMode.entries, RepeatMode.OFF),
                unshuffledOrder = (q["unshuffledOrder"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.size == tracks.size },
            )
        }
        return DesktopAppData(
            likedTracks = e.liked.map { it.first }, likedAtMs = e.liked.associate { it.first.id to it.second },
            savedAlbums = e.albums, savedArtists = e.artists, playlists = e.playlists, playHistory = e.history,
            recentSearches = recent.ifEmpty { settings.recentSearches }, settings = settings,
            transliterationEnabled = root["transliterationEnabled"] as? Boolean ?: true,
            languageCode = root.optStr("languageCode") ?: DesktopLanguage.ENGLISH.code,
            volume = ((root["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f),
            savedQueue = savedQueue,
        )
    }

    private data class ParsedEntities(val liked: List<Pair<Track, Long>>, val albums: List<Album>, val artists: List<Artist>, val playlists: List<UserPlaylist>, val history: List<Listen>)

    private fun parseEntities(root: JsonObject, strict: Boolean, likedKey: String, historyKey: String, playedAtKey: String): ParsedEntities {
        fun arr(k: String): List<Any?> = if (strict) root.reqArr(k) else root.optArr(k)
        fun <T> parseList(k: String, map: (Int, JsonObject) -> T?): List<T> = arr(k).mapIndexedNotNull { idx, item ->
            val obj = (item as? JsonObject) ?: if (strict) damaged() else return@mapIndexedNotNull null
            map(idx, obj)
        }
        val liked = parseList(likedKey) { _, obj ->
            val track = (obj["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@parseList null
            track to obj.nonNegLong("likedAt", strict)
        }.distinctBy { it.first.id }
        val albums = parseList("savedAlbums") { _, obj ->
            val id = obj.optStr("id") ?: if (strict) damaged() else return@parseList null
            val title = obj.optStr("title") ?: if (strict) damaged() else return@parseList null
            Album(id, title, (obj["artist"] as? String).reqOr(strict, ""), (obj["year"] as? Number)?.toInt(), Artwork(obj.artworkColors(strict), obj.optStr("artworkUrl")), emptyList(), obj.optStr("artistId"))
        }.distinctBy { it.id }
        val artists = parseList("savedArtists") { _, obj ->
            val id = obj.optStr("id") ?: if (strict) damaged() else return@parseList null
            val name = obj.optStr("name") ?: if (strict) damaged() else return@parseList null
            Artist(id, name, Artwork(obj.artworkColors(strict), obj.optStr("artworkUrl")))
        }.distinctBy { it.id }
        val playlists = parseList("playlists") { idx, obj ->
            val name = obj.optStr("name") ?: if (strict) damaged() else return@parseList null
            val id = if (strict) (idx + 1).toLong() else (obj["id"] as? Number)?.toLong() ?: (idx + 1).toLong()
            val tracks = if (strict) obj.reqArr("songs").map { ((it as? JsonObject ?: damaged())["track"] as? JsonObject ?: damaged()).toTrack(true)!! } else obj.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }
            UserPlaylist(id, name, tracks)
        }
        val history = parseList(historyKey) { _, obj ->
            val track = (obj["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@parseList null
            Listen(track, obj.nonNegLong(playedAtKey, strict), (obj["listenedMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L)
        }
        return ParsedEntities(liked, albums, artists, playlists, history)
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

        fun defaultConfigDir(
            osName: String = System.getProperty("os.name").orEmpty(),
            userHome: String = System.getProperty("user.home").orEmpty(),
            env: Map<String, String> = System.getenv(),
        ): Path = when {
            osName.contains("mac", ignoreCase = true) -> Paths.get(userHome, "Library", "Application Support", "Sitara")
            osName.contains("win", ignoreCase = true) -> env["APPDATA"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "Sitara") } ?: Paths.get(userHome, "AppData", "Roaming", "Sitara")
            else -> env["XDG_CONFIG_HOME"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "sitara") } ?: Paths.get(userHome, ".config", "sitara")
        }
    }
}

private fun damaged(): Nothing = throw DesktopBackupException(DesktopBackupProblem.DAMAGED)
private fun <T> T?.reqOr(strict: Boolean, fallback: T): T = this ?: if (strict) damaged() else fallback
private fun jsonObj(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject().apply { pairs.forEach { (k, v) -> if (v != null) put(k, v) } }
private inline fun <T> Iterable<T>.toJsonArray(transform: (T) -> Any?): JsonArray = JsonArray().apply { this@toJsonArray.forEach { add(transform(it)) } }

private fun Track.toJson(): JsonObject = jsonObj(
    "id" to id, "title" to title, "artist" to artist, "album" to album, "durationMs" to durationMs,
    "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "explicit" to explicit, "artistId" to artistId,
)
private fun Album.toJson(savedAt: Long? = null): JsonObject = jsonObj(
    "id" to id, "title" to title, "artist" to artist, "year" to year,
    "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "artistId" to artistId, "savedAt" to savedAt,
)
private fun Artist.toJson(savedAt: Long? = null): JsonObject = jsonObj(
    "id" to id, "name" to name, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "savedAt" to savedAt,
)

private fun JsonObject.optArr(k: String): List<Any?> = (this[k] as? JsonArray).orEmpty()
private fun JsonObject.optStr(k: String): String? = (this[k] as? String)?.takeIf(String::isNotBlank)
private fun JsonObject.reqArr(k: String): JsonArray = this[k] as? JsonArray ?: damaged()
private fun JsonObject.nonNegLong(k: String, strict: Boolean): Long = (this[k] as? Number)?.toLong()?.takeIf { it >= 0L }.reqOr(strict, 0L)
private fun JsonObject.artworkColors(strict: Boolean): List<Int> = if (strict) {
    reqArr("artworkColors").takeIf { it.isNotEmpty() }?.map { (it as? Number)?.toInt() ?: damaged() } ?: damaged()
} else {
    (this["artworkColors"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.isNotEmpty() } ?: listOf(0xFFFF9F1C.toInt(), 0xFF14141A.toInt())
}

private fun JsonObject.toTrack(strict: Boolean): Track? {
    val id = optStr("id") ?: if (strict) damaged() else return null
    val title = optStr("title") ?: if (strict) damaged() else return null
    return Track(
        id, title, (this["artist"] as? String).reqOr(strict, ""), (this["album"] as? String).reqOr(strict, ""),
        nonNegLong("durationMs", strict), Artwork(artworkColors(strict), optStr("artworkUrl")),
        (this["explicit"] as? Boolean).reqOr(strict, false), optStr("artistId"),
    )
}

private fun <E : Enum<E>> enumByName(name: String?, entries: List<E>, fallback: E): E = entries.firstOrNull { it.name == name } ?: fallback

/** Encodes [SitaraSettings] using Android Sitara's exact `SettingsCodec` keys for backup portability. */
private fun encodeSettingsMap(s: SitaraSettings, recentSearches: List<String>): Map<String, String> = mapOf(
    "dark_mode" to s.darkMode.name, "pure_black" to s.pureBlack.toString(), "dynamic_color" to s.dynamicColor.toString(),
    "accent" to s.accent.name, "artwork_colors_across_app" to s.artworkColorsAcrossApp.toString(),
    "surface_tone" to s.surfaceTone.name, "reduced_motion" to s.reducedMotion.toString(),
    "crossfade_seconds" to s.crossfadeSeconds.toString(), "normalisation" to s.normalisation.toString(),
    "target_lufs" to s.targetLufs.toString(), "download_wifi_only" to s.downloadOnWifiOnly.toString(),
    "download_cap" to s.downloadCap.name, "download_liked_songs" to s.downloadLikedSongs.toString(),
    "skip_silence" to s.skipSilence.toString(), "automix" to s.automix.toString(),
    "equaliser_on" to s.equaliser.enabled.toString(), "equaliser_bands" to s.equaliser.bandsDb.joinToString(","),
    "equaliser_preamp" to s.equaliser.preampDb.toString(), "equaliser_system" to s.equaliser.useSystem.toString(),
    "equaliser_spatial_width" to s.equaliser.spatialWidth.toString(), "equaliser_bass_warmth" to s.equaliser.bassWarmth.toString(),
    "search_filter" to s.searchFilter.name, "recent_searches" to recentSearches.joinToString("\n"),
    "library_layout" to s.libraryLayout.name, "library_sort" to s.librarySort.name,
    "pause_listening_history" to s.pauseListeningHistory.toString(), "wifi_quality" to s.wifiQuality.name,
    "mobile_quality" to s.mobileQuality.name, "translation_language" to s.translationLanguage.orEmpty(),
    "lyrics_offset_ms" to s.lyricsOffsetMs.toString(), "pure_bypass" to s.pureBypass.toString(),
)

private fun decodeSettingsMap(map: Map<String, String>): SitaraSettings {
    val d = SitaraSettings(darkMode = DarkMode.DARK)
    val gain = EqualiserSettings.MAX_GAIN_DB
    fun bool(k: String, def: Boolean) = map[k]?.toBooleanStrictOrNull() ?: def
    fun <E : Enum<E>> en(k: String, entries: List<E>, def: E) = enumByName(map[k], entries, def)
    fun unit(k: String, def: Float) = map[k]?.toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: def
    fun int(k: String, range: IntRange, def: Int) = map[k]?.toIntOrNull()?.coerceIn(range.first, range.last) ?: def
    val bands = map["equaliser_bands"]?.split(',')?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-gain, gain) }?.takeIf { it.size == EqualiserSettings.BAND_COUNT } ?: d.equaliser.bandsDb
    return SitaraSettings(
        darkMode = en("dark_mode", DarkMode.entries, d.darkMode), pureBlack = bool("pure_black", d.pureBlack),
        dynamicColor = bool("dynamic_color", d.dynamicColor), accent = en("accent", AccentColor.entries, d.accent),
        artworkColorsAcrossApp = bool("artwork_colors_across_app", d.artworkColorsAcrossApp), surfaceTone = en("surface_tone", SurfaceTone.entries, d.surfaceTone),
        reducedMotion = bool("reduced_motion", d.reducedMotion), crossfadeSeconds = int("crossfade_seconds", 0..SitaraSettings.MAX_CROSSFADE_SECONDS, d.crossfadeSeconds),
        normalisation = bool("normalisation", d.normalisation), targetLufs = map["target_lufs"]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs,
        downloadOnWifiOnly = bool("download_wifi_only", d.downloadOnWifiOnly), downloadCap = en("download_cap", DownloadCap.entries, d.downloadCap),
        downloadLikedSongs = bool("download_liked_songs", d.downloadLikedSongs), skipSilence = bool("skip_silence", d.skipSilence),
        automix = bool("automix", d.automix),
        equaliser = EqualiserSettings(bool("equaliser_on", d.equaliser.enabled), bands, int("equaliser_preamp", -gain..gain, d.equaliser.preampDb), bool("equaliser_system", d.equaliser.useSystem), unit("equaliser_spatial_width", d.equaliser.spatialWidth), unit("equaliser_bass_warmth", d.equaliser.bassWarmth)),
        searchFilter = en("search_filter", SearchFilter.entries, d.searchFilter),
        recentSearches = map["recent_searches"]?.lines()?.filter(String::isNotBlank) ?: d.recentSearches,
        libraryLayout = en("library_layout", LibraryLayout.entries, d.libraryLayout), librarySort = en("library_sort", LibrarySort.entries, d.librarySort),
        pauseListeningHistory = bool("pause_listening_history", d.pauseListeningHistory),
        wifiQuality = en("wifi_quality", AudioQuality.entries, d.wifiQuality), mobileQuality = en("mobile_quality", AudioQuality.entries, d.mobileQuality),
        translationLanguage = map["translation_language"]?.takeIf(String::isNotBlank),
        lyricsOffsetMs = map["lyrics_offset_ms"]?.toLongOrNull()?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS) ?: d.lyricsOffsetMs,
        pureBypass = bool("pure_bypass", d.pureBypass),
    )
}
