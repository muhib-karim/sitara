package app.sitara.music.desktop

import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.CrossfeedMode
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
import app.sitara.music.core.model.SurfaceMaterial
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
    val autoEqProfile: AutoEqProfile = AutoEqProfile.OFF, val sponsorBlockEnabled: Boolean = true,
    val discordRpcEnabled: Boolean = false,
) {
    val likedTrackIds: Set<String> get() = likedTracks.mapTo(LinkedHashSet()) { it.id }
}

class DesktopStore(val configDir: Path = defaultConfigDir(), private val clock: () -> Long = System::currentTimeMillis) {
    val stateFile: Path = configDir.resolve(STATE_FILE_NAME)

    fun load(): DesktopAppData = if (!Files.exists(stateFile)) DesktopAppData() else try { parseStateJson(Files.readString(stateFile, StandardCharsets.UTF_8)) } catch (_: IOException) { DesktopAppData() }

    fun save(data: DesktopAppData) {
        Files.createDirectories(configDir)
        val tmp = configDir.resolve("$STATE_FILE_NAME.tmp")
        Files.writeString(tmp, encodeStateJson(data), StandardCharsets.UTF_8)
        try { Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE) } catch (_: IOException) { Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING) }
    }

    fun exportBackup(data: DesktopAppData, appVersion: String = APP_VERSION): Pair<String, DesktopBackupSummary> {
        val now = clock()
        val root = jsonObj(
            "format" to BACKUP_FORMAT, "schemaVersion" to BACKUP_SCHEMA_VERSION, "appVersion" to appVersion, "createdAt" to now,
            "liked" to data.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (data.likedAtMs[it.id] ?: now)) },
            "savedAlbums" to data.savedAlbums.toJsonArray { it.toJson(now) }, "savedArtists" to data.savedArtists.toJsonArray { it.toJson(now) },
            "playlists" to data.playlists.toJsonArray { pl -> jsonObj("name" to pl.name, "createdAt" to now, "updatedAt" to now, "songs" to pl.tracks.toJsonArray { jsonObj("track" to it.toJson(), "addedAt" to now) }) },
            "history" to data.playHistory.toJsonArray { jsonObj("track" to it.track.toJson(), "playedAt" to it.startedAtMs, "listenedMs" to it.listenedMs) },
            "songVolume" to JsonArray(), "lyricsSource" to JsonArray(),
            "settings" to JsonObject().apply { encodeSettingsMap(data.settings, data.recentSearches).forEach(::put); put(KEY_TRANSLIT, data.transliterationEnabled.toString()); put(KEY_LANG, data.languageCode); put(KEY_AUTOEQ, data.autoEqProfile.name); put(KEY_SPONSORBLOCK, data.sponsorBlockEnabled.toString()); put(KEY_DISCORD_RPC, data.discordRpcEnabled.toString()) },
        )
        return JsonWriter.string(root) to DesktopBackupSummary(data.likedTracks.size, data.playlists.size, data.playHistory.size)
    }

    fun exportBackupToFile(target: Path, data: DesktopAppData): DesktopBackupSummary { target.parent?.let(Files::createDirectories); return exportBackup(data).let { (t, s) -> Files.writeString(target, t, StandardCharsets.UTF_8); s } }

    fun importBackup(jsonText: String, current: DesktopAppData = DesktopAppData()): DesktopBackupImport {
        val root = try { JsonParser.`object`().from(jsonText) } catch (_: JsonParserException) { throw DesktopBackupException(if (jsonText.contains("\"$BACKUP_FORMAT\"")) DesktopBackupProblem.DAMAGED else DesktopBackupProblem.NOT_A_BACKUP) }
        if (root["format"] != BACKUP_FORMAT) throw DesktopBackupException(DesktopBackupProblem.NOT_A_BACKUP)
        val version = (root["schemaVersion"] as? Number)?.toInt() ?: damaged()
        when { version > BACKUP_SCHEMA_VERSION -> throw DesktopBackupException(DesktopBackupProblem.NEWER_VERSION); version < 1 -> damaged() }
        val e = parseEntities(root, true, "liked", "history", "playedAt")
        val sMap = (root["settings"] as? JsonObject ?: damaged()).entries.associate { (k, v) -> k to (v as? String ?: damaged()) }
        val dec = decodeSettingsMap(sMap)
        val out = current.copy(likedTracks = e.liked.map { it.first }, likedAtMs = e.liked.associate { it.first.id to it.second }, savedAlbums = e.albums, savedArtists = e.artists, playlists = e.playlists, playHistory = e.history, recentSearches = dec.recentSearches.ifEmpty { current.recentSearches }, settings = dec, transliterationEnabled = sMap[KEY_TRANSLIT]?.toBooleanStrictOrNull() ?: current.transliterationEnabled, languageCode = sMap[KEY_LANG]?.takeIf(String::isNotBlank) ?: current.languageCode, autoEqProfile = enumByName(sMap[KEY_AUTOEQ], AutoEqProfile.entries, current.autoEqProfile), sponsorBlockEnabled = sMap[KEY_SPONSORBLOCK]?.toBooleanStrictOrNull() ?: current.sponsorBlockEnabled, discordRpcEnabled = sMap[KEY_DISCORD_RPC]?.toBooleanStrictOrNull() ?: current.discordRpcEnabled)
        return DesktopBackupImport(out, DesktopBackupSummary(out.likedTracks.size, out.playlists.size, out.playHistory.size))
    }

    fun importBackupFromFile(source: Path, current: DesktopAppData = DesktopAppData()) = importBackup(Files.readString(source, StandardCharsets.UTF_8), current)

    private fun encodeStateJson(data: DesktopAppData): String = JsonWriter.string(
        jsonObj(
            "version" to 1, "transliterationEnabled" to data.transliterationEnabled, "languageCode" to data.languageCode, "volume" to data.volume.toDouble(),
            "autoEqProfile" to data.autoEqProfile.name, "sponsorBlockEnabled" to data.sponsorBlockEnabled, "discordRpcEnabled" to data.discordRpcEnabled,
            "likedTracks" to data.likedTracks.toJsonArray { jsonObj("track" to it.toJson(), "likedAt" to (data.likedAtMs[it.id] ?: 0L)) },
            "savedAlbums" to data.savedAlbums.toJsonArray { it.toJson() }, "savedArtists" to data.savedArtists.toJsonArray { it.toJson() },
            "playlists" to data.playlists.toJsonArray { pl -> jsonObj("id" to pl.id, "name" to pl.name, "tracks" to pl.tracks.toJsonArray { it.toJson() }) },
            "recentSearches" to data.recentSearches.take(20).toJsonArray { it },
            "playHistory" to data.playHistory.takeLast(2_000).toJsonArray { jsonObj("track" to it.track.toJson(), "startedAtMs" to it.startedAtMs, "listenedMs" to it.listenedMs) },
            "settings" to JsonObject().apply { encodeSettingsMap(data.settings, data.recentSearches).forEach(::put) },
            "savedQueue" to data.savedQueue?.let { q -> jsonObj("currentIndex" to q.currentIndex, "positionMs" to q.positionMs, "repeatMode" to q.repeatMode.name, "tracks" to q.tracks.toJsonArray { it.toJson() }, "unshuffledOrder" to q.unshuffledOrder?.toJsonArray { it }) },
        ),
    )

    private fun parseStateJson(text: String): DesktopAppData {
        val root = try { JsonParser.`object`().from(text) } catch (_: JsonParserException) { return DesktopAppData() }
        val e = parseEntities(root, false, "likedTracks", "playHistory", "startedAtMs")
        val recent = root.optArr("recentSearches").mapNotNull { it as? String }.filter(String::isNotBlank).distinct().take(20)
        val sMap = (root["settings"] as? JsonObject)?.entries?.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }?.toMap().orEmpty()
        val settings = decodeSettingsMap(sMap).let { if (recent.isNotEmpty()) it.copy(recentSearches = recent) else it }
        val sq = (root["savedQueue"] as? JsonObject)?.let { q -> q.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }.takeIf { it.isNotEmpty() }?.let { tracks -> SavedQueue(tracks, ((q["currentIndex"] as? Number)?.toInt() ?: 0).coerceIn(0, tracks.lastIndex), ((q["positionMs"] as? Number)?.toLong() ?: 0L).coerceAtLeast(0L), enumByName(q["repeatMode"] as? String, RepeatMode.entries, RepeatMode.OFF), (q["unshuffledOrder"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.size == tracks.size }) } }
        return DesktopAppData(e.liked.map { it.first }, e.liked.associate { it.first.id to it.second }, e.albums, e.artists, e.playlists, recent.ifEmpty { settings.recentSearches }, e.history, settings, root["transliterationEnabled"] as? Boolean ?: true, root.optStr("languageCode") ?: DesktopLanguage.ENGLISH.code, ((root["volume"] as? Number)?.toFloat() ?: 0.85f).coerceIn(0f, 1f), sq, enumByName(root.optStr("autoEqProfile"), AutoEqProfile.entries, AutoEqProfile.OFF), root["sponsorBlockEnabled"] as? Boolean ?: true, root["discordRpcEnabled"] as? Boolean ?: false)
    }

    private data class ParsedEntities(val liked: List<Pair<Track, Long>>, val albums: List<Album>, val artists: List<Artist>, val playlists: List<UserPlaylist>, val history: List<Listen>)

    private fun parseEntities(root: JsonObject, strict: Boolean, likedKey: String, historyKey: String, playedAtKey: String): ParsedEntities {
        fun <T> list(k: String, map: (Int, JsonObject) -> T?) = (if (strict) root.reqArr(k) else root.optArr(k)).mapIndexedNotNull { i, item -> map(i, (item as? JsonObject) ?: if (strict) damaged() else return@mapIndexedNotNull null) }
        val liked = list(likedKey) { _, o -> ((o["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@list null) to o.nonNegLong("likedAt", strict) }.distinctBy { it.first.id }
        val albums = list("savedAlbums") { _, o -> val id = o.optStr("id") ?: if (strict) damaged() else return@list null; val t = o.optStr("title") ?: if (strict) damaged() else return@list null; Album(id, t, (o["artist"] as? String).reqOr(strict, ""), (o["year"] as? Number)?.toInt(), Artwork(o.artworkColors(strict), o.optStr("artworkUrl")), emptyList(), o.optStr("artistId")) }.distinctBy { it.id }
        val artists = list("savedArtists") { _, o -> val id = o.optStr("id") ?: if (strict) damaged() else return@list null; val n = o.optStr("name") ?: if (strict) damaged() else return@list null; Artist(id, n, Artwork(o.artworkColors(strict), o.optStr("artworkUrl"))) }.distinctBy { it.id }
        val playlists = list("playlists") { i, o -> val n = o.optStr("name") ?: if (strict) damaged() else return@list null; val id = if (strict) (i + 1).toLong() else (o["id"] as? Number)?.toLong() ?: (i + 1).toLong(); val ts = if (strict) o.reqArr("songs").map { ((it as? JsonObject ?: damaged())["track"] as? JsonObject ?: damaged()).toTrack(true)!! } else o.optArr("tracks").mapNotNull { (it as? JsonObject)?.toTrack(false) }; UserPlaylist(id, n, ts) }
        val history = list(historyKey) { _, o -> Listen((o["track"] as? JsonObject)?.toTrack(strict) ?: if (strict) damaged() else return@list null, o.nonNegLong(playedAtKey, strict), (o["listenedMs"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L) }
        return ParsedEntities(liked, albums, artists, playlists, history)
    }

    companion object {
        const val APP_VERSION = "7.0.0"; const val BACKUP_FORMAT = "sitara-backup"; const val BACKUP_SCHEMA_VERSION = 2; const val STATE_FILE_NAME = "sitara-desktop-state.json"
        private const val KEY_TRANSLIT = "desktop_transliteration"; private const val KEY_LANG = "desktop_language"
        private const val KEY_AUTOEQ = "auto_eq_profile"; private const val KEY_SPONSORBLOCK = "sponsor_block_enabled"; private const val KEY_DISCORD_RPC = "discord_rpc_enabled"
        fun defaultConfigDir(osName: String = System.getProperty("os.name").orEmpty(), userHome: String = System.getProperty("user.home").orEmpty(), env: Map<String, String> = System.getenv()): Path = when { osName.contains("mac", true) -> Paths.get(userHome, "Library", "Application Support", "Sitara"); osName.contains("win", true) -> env["APPDATA"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "Sitara") } ?: Paths.get(userHome, "AppData", "Roaming", "Sitara"); else -> env["XDG_CONFIG_HOME"]?.takeIf(String::isNotBlank)?.let { Paths.get(it, "sitara") } ?: Paths.get(userHome, ".config", "sitara") }
    }
}

private fun damaged(): Nothing = throw DesktopBackupException(DesktopBackupProblem.DAMAGED)
private fun <T> T?.reqOr(strict: Boolean, fallback: T) = this ?: if (strict) damaged() else fallback
private fun jsonObj(vararg pairs: Pair<String, Any?>) = JsonObject().apply { pairs.forEach { (k, v) -> if (v != null) put(k, v) } }
private inline fun <T> Iterable<T>.toJsonArray(transform: (T) -> Any?) = JsonArray().apply { this@toJsonArray.forEach { add(transform(it)) } }
private fun Track.toJson() = jsonObj("id" to id, "title" to title, "artist" to artist, "album" to album, "durationMs" to durationMs, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "explicit" to explicit, "artistId" to artistId)
private fun Album.toJson(savedAt: Long? = null) = jsonObj("id" to id, "title" to title, "artist" to artist, "year" to year, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "artistId" to artistId, "savedAt" to savedAt)
private fun Artist.toJson(savedAt: Long? = null) = jsonObj("id" to id, "name" to name, "artworkColors" to artwork.colors.toJsonArray { it }, "artworkUrl" to artwork.imageUrl, "savedAt" to savedAt)
private fun JsonObject.optArr(k: String): List<Any?> = (this[k] as? JsonArray).orEmpty()
private fun JsonObject.optStr(k: String): String? = (this[k] as? String)?.takeIf(String::isNotBlank)
private fun JsonObject.reqArr(k: String) = this[k] as? JsonArray ?: damaged()
private fun JsonObject.nonNegLong(k: String, strict: Boolean) = (this[k] as? Number)?.toLong()?.takeIf { it >= 0L }.reqOr(strict, 0L)
private fun JsonObject.artworkColors(strict: Boolean): List<Int> = if (strict) { reqArr("artworkColors").takeIf { it.isNotEmpty() }?.map { (it as? Number)?.toInt() ?: damaged() } ?: damaged() } else { (this["artworkColors"] as? JsonArray)?.mapNotNull { (it as? Number)?.toInt() }?.takeIf { it.isNotEmpty() } ?: listOf(0xFFF5B841.toInt(), 0xFF090A0D.toInt()) }
private fun JsonObject.toTrack(strict: Boolean) = (optStr("id") ?: if (strict) damaged() else null)?.let { id -> (optStr("title") ?: if (strict) damaged() else null)?.let { title -> Track(id, title, (this["artist"] as? String).reqOr(strict, ""), (this["album"] as? String).reqOr(strict, ""), nonNegLong("durationMs", strict), Artwork(artworkColors(strict), optStr("artworkUrl")), (this["explicit"] as? Boolean).reqOr(strict, false), optStr("artistId")) } }
private fun <E : Enum<E>> enumByName(name: String?, entries: List<E>, fallback: E) = entries.firstOrNull { it.name == name } ?: fallback

private fun encodeSettingsMap(s: SitaraSettings, recent: List<String>) = mapOf(
    "dark_mode" to s.darkMode.name, "pure_black" to s.pureBlack.toString(), "dynamic_color" to s.dynamicColor.toString(), "accent" to s.accent.name,
    "artwork_colors_across_app" to s.artworkColorsAcrossApp.toString(), "surface_tone" to s.surfaceTone.name, "reduced_motion" to s.reducedMotion.toString(),
    "crossfade_seconds" to s.crossfadeSeconds.toString(), "normalisation" to s.normalisation.toString(), "target_lufs" to s.targetLufs.toString(),
    "download_wifi_only" to s.downloadOnWifiOnly.toString(), "download_cap" to s.downloadCap.name, "download_liked_songs" to s.downloadLikedSongs.toString(),
    "skip_silence" to s.skipSilence.toString(), "automix" to s.automix.toString(), "equaliser_on" to s.equaliser.enabled.toString(),
    "equaliser_bands" to s.equaliser.bandsDb.joinToString(","), "equaliser_preamp" to s.equaliser.preampDb.toString(), "equaliser_system" to s.equaliser.useSystem.toString(),
    "equaliser_spatial_width" to s.equaliser.spatialWidth.toString(), "equaliser_bass_warmth" to s.equaliser.bassWarmth.toString(),
    "search_filter" to s.searchFilter.name, "recent_searches" to recent.joinToString("\n"), "library_layout" to s.libraryLayout.name,
    "library_sort" to s.librarySort.name, "pause_listening_history" to s.pauseListeningHistory.toString(), "wifi_quality" to s.wifiQuality.name,
    "mobile_quality" to s.mobileQuality.name, "translation_language" to s.translationLanguage.orEmpty(), "lyrics_offset_ms" to s.lyricsOffsetMs.toString(),
    "ambient_canvas" to s.ambientCanvas.toString(), "waveform_scrubber" to s.waveformScrubber.toString(), "show_transliteration" to s.showTransliteration.toString(),
    "pure_bypass" to s.pureBypass.toString(), "surface_material" to s.surfaceMaterial.name, "ambient_intensity" to s.ambientIntensity.toString(),
    "vocal_cut" to s.vocalCut.toString(), "crossfeed" to s.crossfeed.name,
)

private fun decodeSettingsMap(map: Map<String, String>): SitaraSettings {
    val d = SitaraSettings(darkMode = DarkMode.DARK); val g = EqualiserSettings.MAX_GAIN_DB
    fun b(k: String, def: Boolean) = map[k]?.toBooleanStrictOrNull() ?: def
    fun <E : Enum<E>> en(k: String, e: List<E>, def: E) = enumByName(map[k], e, def)
    fun u(k: String, def: Float) = map[k]?.toFloatOrNull()?.takeIf(Float::isFinite)?.coerceIn(0f, 1f) ?: def
    fun i(k: String, r: IntRange, def: Int) = map[k]?.toIntOrNull()?.coerceIn(r.first, r.last) ?: def
    val bands = map["equaliser_bands"]?.split(',')?.mapNotNull { it.trim().toIntOrNull()?.coerceIn(-g, g) }?.takeIf { it.size == EqualiserSettings.BAND_COUNT } ?: d.equaliser.bandsDb
    return SitaraSettings(en("dark_mode", DarkMode.entries, d.darkMode), b("pure_black", d.pureBlack), b("dynamic_color", d.dynamicColor), en("accent", AccentColor.entries, d.accent), b("artwork_colors_across_app", d.artworkColorsAcrossApp), en("surface_tone", SurfaceTone.entries, d.surfaceTone), b("reduced_motion", d.reducedMotion), i("crossfade_seconds", 0..SitaraSettings.MAX_CROSSFADE_SECONDS, d.crossfadeSeconds), b("normalisation", d.normalisation), map["target_lufs"]?.toFloatOrNull()?.takeIf { it in -30f..-5f } ?: d.targetLufs, b("download_wifi_only", d.downloadOnWifiOnly), en("download_cap", DownloadCap.entries, d.downloadCap), b("download_liked_songs", d.downloadLikedSongs), b("skip_silence", d.skipSilence), b("automix", d.automix), EqualiserSettings(b("equaliser_on", d.equaliser.enabled), bands, i("equaliser_preamp", -g..g, d.equaliser.preampDb), b("equaliser_system", d.equaliser.useSystem), u("equaliser_spatial_width", d.equaliser.spatialWidth), u("equaliser_bass_warmth", d.equaliser.bassWarmth)), en("search_filter", SearchFilter.entries, d.searchFilter), map["recent_searches"]?.lines()?.filter(String::isNotBlank) ?: d.recentSearches, en("library_layout", LibraryLayout.entries, d.libraryLayout), en("library_sort", LibrarySort.entries, d.librarySort), b("pause_listening_history", d.pauseListeningHistory), en("wifi_quality", AudioQuality.entries, d.wifiQuality), en("mobile_quality", AudioQuality.entries, d.mobileQuality), map["translation_language"]?.takeIf(String::isNotBlank), map["lyrics_offset_ms"]?.toLongOrNull()?.coerceIn(-SitaraSettings.MAX_LYRICS_OFFSET_MS, SitaraSettings.MAX_LYRICS_OFFSET_MS) ?: d.lyricsOffsetMs, b("ambient_canvas", d.ambientCanvas), b("waveform_scrubber", d.waveformScrubber), b("show_transliteration", d.showTransliteration), false, b("pure_bypass", d.pureBypass), en("surface_material", SurfaceMaterial.entries, d.surfaceMaterial), u("ambient_intensity", d.ambientIntensity), u("vocal_cut", d.vocalCut), en("crossfeed", CrossfeedMode.entries, d.crossfeed))
}
