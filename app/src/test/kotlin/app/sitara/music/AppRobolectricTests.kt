package app.sitara.music

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.SettingsRepository
import app.sitara.music.core.data.backup.LibraryBackups
import app.sitara.music.core.data.imports.ImportCatalogue
import app.sitara.music.core.data.imports.ImportFailedException
import app.sitara.music.core.data.imports.ImportSource
import app.sitara.music.core.data.library.LibraryStore
import app.sitara.music.core.data.library.RoomPlaylists
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.Playlist
import app.sitara.music.core.model.SourceSong
import app.sitara.music.core.model.SourceSongList
import app.sitara.music.core.model.SpotifyLink
import app.sitara.music.core.model.Track
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.settings.BackupStatus
import io.mockk.coEvery
import io.mockk.mockk
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser

private fun appContext(): Context = ApplicationProvider.getApplicationContext()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupsTest {
    @Test fun settingsFailureReportsThatTheLibraryWasRestored() = runTest {
        val context = appContext(); val db = Room.inMemoryDatabaseBuilder(context, SitaraDatabase::class.java).allowMainThreadQueries().build()
        try {
            val playlists = RoomPlaylists(db.playlists()); playlists.create("In backup"); val backups = LibraryBackups(db.backup()); val text = backups.export(emptyMap(), "1.0.0").text; playlists.create("Replaced")
            val uri = Uri.parse("content://backup/restore"); shadowOf(context.contentResolver).registerInputStream(uri, text.byteInputStream())
            val settings = mockk<SettingsRepository>(); coEvery { settings.update(any()) } throws IOException("settings storage unavailable")
            val controller = Backups(this, backups, settings, context.contentResolver); controller.restore(uri.toString())
            val result = controller.state.first { it != BackupStatus.Working }; assertEquals(listOf("In backup"), playlists.all.first().map { it.name }); assertEquals(BackupStatus.LibraryRestoredSettingsFailed, result)
        } finally {
            db.close()
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LauncherShortcutsTest {
    private val context = appContext()
    private data class Shortcut(val id: String, val enabled: Boolean, val icon: Int, val shortLabel: Int, val longLabel: Int, val action: String, val targetPackage: String, val targetClass: String)
    private class Vector(val width: Float, val height: Float, val fills: List<String>, val points: List<Pair<Float, Float>>)
    private fun XmlPullParser.attr(name: String): String? = getAttributeValue(ANDROID, name) ?: getAttributeValue(null, name)
    private fun XmlPullParser.dimension(name: String): Float = attr(name)?.let { NUMBER.find(it)?.value?.toFloat() } ?: 0f
    private companion object { const val ANDROID = "http://schemas.android.com/apk/res/android"; val NUMBER = Regex("""-?\d+(\.\d+)?""") }

    @Test fun `each shortcut action maps to its target`() { assertEquals(ShortcutTarget.SEARCH, shortcutTarget(SHORTCUT_ACTION_SEARCH)); assertEquals(ShortcutTarget.LIKED_SONGS, shortcutTarget(SHORTCUT_ACTION_LIKED)); assertEquals(ShortcutTarget.NOW_PLAYING, shortcutTarget(SHORTCUT_ACTION_NOW_PLAYING)) }
    @Test fun `a plain launcher tap and unknown actions go nowhere special`() { assertNull(shortcutTarget(null)); assertNull(shortcutTarget(Intent.ACTION_MAIN)); assertNull(shortcutTarget("app.sitara.music.action.UNKNOWN")); assertNull(shortcutTarget("")) }
    @Test fun `the activity declares the shortcuts resource`() { val info = context.packageManager.getActivityInfo(ComponentName(context, MainActivity::class.java), PackageManager.GET_META_DATA); assertEquals(R.xml.shortcuts, info.metaData.getInt("android.app.shortcuts")); assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info.launchMode); assertTrue(info.exported) }
    @Test fun `the three static shortcuts are complete and explicit`() {
        val shortcuts = readShortcuts(); assertEquals(3, shortcuts.size); assertEquals(3, shortcuts.map { it.id }.distinct().size); assertEquals(setOf(SHORTCUT_ACTION_SEARCH, SHORTCUT_ACTION_LIKED, SHORTCUT_ACTION_NOW_PLAYING), shortcuts.map { it.action }.toSet())
        shortcuts.forEach { s -> assertTrue("${s.id} is enabled", s.enabled); assertTrue("${s.id} has a short label", context.getString(s.shortLabel).isNotBlank()); assertTrue("${s.id} has a long label", context.getString(s.longLabel).isNotBlank()); assertNotNull("${s.id} has an icon", context.getDrawable(s.icon)); assertEquals(context.packageName, s.targetPackage); assertEquals(MainActivity::class.java.name, s.targetClass); assertNotNull("${s.id} opens MainActivity", context.packageManager.getActivityInfo(ComponentName(s.targetPackage, s.targetClass), PackageManager.GET_META_DATA)) }
    }
    @Test fun `the adaptive icon ships a monochrome layer`() {
        val layers = childTags(R.mipmap.ic_launcher); assertTrue("background", layers.contains("background")); assertTrue("foreground", layers.contains("foreground")); assertTrue("monochrome", layers.contains("monochrome"))
        val monochrome = readVector(R.drawable.ic_launcher_monochrome); assertEquals(108f, monochrome.width); assertEquals(108f, monochrome.height); assertTrue("has at least one shape", monochrome.fills.isNotEmpty()); assertTrue("is a single-colour mask", monochrome.fills.all { it.equals("#FFFFFFFF", ignoreCase = true) }); assertTrue("art stays inside the 72dp safe zone", monochrome.points.all { (x, y) -> x in 18f..90f && y in 18f..90f })
    }
    private fun readShortcuts(): List<Shortcut> {
        val parser = context.resources.getXml(R.xml.shortcuts); val shortcuts = mutableListOf<Shortcut>(); var current: Shortcut? = null
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            when (parser.eventType) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "shortcut" -> current = Shortcut(parser.attr("shortcutId").orEmpty(), parser.getAttributeBooleanValue(ANDROID, "enabled", true), parser.getAttributeResourceValue(ANDROID, "icon", 0), parser.getAttributeResourceValue(ANDROID, "shortcutShortLabel", 0), parser.getAttributeResourceValue(ANDROID, "shortcutLongLabel", 0), "", "", "")
                    "intent" -> { val s = current ?: continue; current = s.copy(action = parser.attr("action").orEmpty(), targetPackage = parser.attr("targetPackage").orEmpty(), targetClass = parser.attr("targetClass").orEmpty()) }
                }
                XmlPullParser.END_TAG -> if (parser.name == "shortcut") { current?.let(shortcuts::add); current = null }
            }
        }
        return shortcuts
    }
    private fun childTags(res: Int): Set<String> { val parser = context.resources.getXml(res); val tags = mutableSetOf<String>(); var depth = 0; while (parser.next() != XmlPullParser.END_DOCUMENT) when (parser.eventType) { XmlPullParser.START_TAG -> { if (depth == 1) tags += parser.name; depth++ }; XmlPullParser.END_TAG -> depth-- }; return tags }
    private fun readVector(res: Int): Vector {
        val parser = context.resources.getXml(res); var width = 0f; var height = 0f; val fills = mutableListOf<String>(); val points = mutableListOf<Pair<Float, Float>>()
        while (parser.next() != XmlPullParser.END_DOCUMENT) {
            if (parser.eventType != XmlPullParser.START_TAG) continue
            when (parser.name) { "vector" -> { width = parser.dimension("width"); height = parser.dimension("height") }; "path" -> { parser.attr("fillColor")?.let(fills::add); parser.attr("pathData")?.let { NUMBER.findAll(it).map { m -> m.value.toFloat() }.toList() }?.chunked(2)?.filter { it.size == 2 }?.forEach { (x, y) -> points += x to y } } }
        }
        return Vector(width, height, fills, points)
    }
}

/** The import screen's controller over the real on-device store and a catalogue that answers from fixed lists. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PlaylistImportsTest {
    private val store = LibraryStore(appContext()); private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val song = Track("x7kGuhlXmFI", "Niye Jabe Ki", "Xefer", "", 200_000, Artwork(listOf(0))); private val other = Track("other", "Niye Jabe Ki", "Someone Else", "", 200_000, Artwork(listOf(0)))
    private inner class Catalogue : ImportCatalogue {
        var calls = 0; var offline = false; var gate: CompletableDeferred<Unit>? = null; var searchCancelled = false
        override suspend fun playlist(id: String): Playlist { calls++; if (offline) throw IOException("offline"); if (id != "PL123abc") throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE); return Playlist(id, "Road trip", "", Artwork(listOf(0)), listOf(song)) }
        override suspend fun song(link: String): Track? = null
        override suspend fun search(query: String): List<Track> { calls++; try { gate?.await() } catch (e: CancellationException) { searchCancelled = true; throw e }; return listOf(other) }
    }
    private val catalogue = Catalogue(); private val spotifyLists = mutableMapOf<String, SourceSongList>()
    private val spotify: suspend (SpotifyLink) -> SourceSongList = { link -> spotifyLists[link.id] ?: throw ImportFailedException(ImportProblem.PLAYLIST_UNAVAILABLE) }
    private val imports = PlaylistImports(scope, store.importer(catalogue, spotify)) { uri -> ImportSource.PlaylistFile("${uri.substringAfterLast('/')}.csv", "title,artist\nNiye Jabe Ki,Xefer\n") }
    @After fun stop() = scope.cancel()
    private fun <T> await(block: suspend () -> T): T = runBlocking { withTimeout(10_000) { block() } }
    private inline fun <reified S : ImportState> next(): S = await { imports.state.first { it is S } as S }

    @Test fun `opening the screen reads nothing from the network`() { assertNull(next<ImportState.Start>().problem); assertEquals(0, catalogue.calls) }
    @Test fun `a link that is not a playlist link is worded without asking the network`() { imports.setLink("https://example.com/my-playlist"); imports.importLink(); assertEquals(ImportProblem.LINK_NOT_RECOGNISED, await { imports.state.first { (it as? ImportState.Start)?.problem != null } as ImportState.Start }.problem); assertEquals(0, catalogue.calls) }
    @Test fun `a playlist link is imported straight into a playlist`() { imports.setLink("Listen to this https://music.youtube.com/playlist?list=PL123abc&si=x"); imports.importLink(); val done = next<ImportState.Done>(); assertEquals("Road trip", done.result.name); assertEquals(1, done.result.added); assertEquals(listOf(song), await { store.playlists.playlist(done.result.playlistId).first()!!.tracks }) }
    @Test fun `a Spotify playlist link is read from Spotify and its songs looked up in YouTube Music`() { spotifyLists["37i9dQZF1DXcBWIGoYBM5M"] = SourceSongList("Monsoon Evenings", listOf(SourceSong("Niye Jabe Ki", "Xefer", durationMs = 200_000))); imports.setLink("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=abc"); imports.importLink(); val running = await { imports.state.first { (it as? ImportState.Running)?.job?.review?.isNotEmpty() == true } as ImportState.Running }; assertEquals("Monsoon Evenings", running.job.name); assertTrue(running.job.fromSpotify); assertEquals(SourceSong("Niye Jabe Ki", "Xefer", durationMs = 200_000), running.job.review.single().source) }
    @Test fun `a Spotify link to one song is worded without asking the network`() { imports.setLink("https://open.spotify.com/track/6OmhkSOpvYBokMKQxpIGx2"); imports.importLink(); assertEquals(ImportProblem.SPOTIFY_SONG_LINK, await { imports.state.first { (it as? ImportState.Start)?.problem != null } as ImportState.Start }.problem); assertEquals(0, catalogue.calls) }
    @Test fun `offline and private playlists are worded, and the link stays for another try`() { catalogue.offline = true; imports.setLink("https://www.youtube.com/playlist?list=PL123abc"); imports.importLink(); val offline = await { imports.state.first { (it as? ImportState.Start)?.problem != null } as ImportState.Start }; assertEquals(ImportProblem.OFFLINE, offline.problem); assertEquals("https://www.youtube.com/playlist?list=PL123abc", offline.link); catalogue.offline = false; imports.setLink("https://www.youtube.com/playlist?list=PLprivate"); imports.importLink(); await { imports.state.first { (it as? ImportState.Start)?.problem == ImportProblem.PLAYLIST_UNAVAILABLE } } }
    @Test fun `an uncertain match waits for review, then finishing adds the chosen song`() { imports.importFile("content://picked/favourites"); val running = await { imports.state.first { (it as? ImportState.Running)?.job?.review?.isNotEmpty() == true } as ImportState.Running }; val row = running.job.review.single(); assertEquals(other, row.match); imports.choose(row.position, other); await { imports.state.first { (it as? ImportState.Running)?.job?.matched == 1 } }; imports.finish(); val done = next<ImportState.Done>(); assertEquals("favourites", done.result.name); assertEquals(listOf(other), await { store.playlists.playlist(done.result.playlistId).first()!!.tracks }) }
    @Test fun `repeated finish and cancel taps cannot interrupt completion or create another playlist`() { imports.importFile("content://picked/favourites"); val running = await { imports.state.first { (it as? ImportState.Running)?.job?.review?.isNotEmpty() == true } as ImportState.Running }; imports.choose(running.job.review.single().position, other); await { imports.state.first { (it as? ImportState.Running)?.job?.matched == 1 } }; imports.finish(); imports.finish(); imports.cancel(); val done = next<ImportState.Done>(); imports.cancel(); await { delay(50) }; assertTrue(imports.state.value is ImportState.Done); assertEquals(listOf(other), await { store.playlists.playlist(done.result.playlistId).first()!!.tracks }); assertEquals(1, await { store.playlists.all.first().size }) }
    @Test fun `cancel stops the search under way and forgets the import`() { catalogue.gate = CompletableDeferred(); imports.importFile("content://picked/favourites"); await { imports.state.first { it is ImportState.Running } }; await { while (catalogue.calls == 0) delay(10) }; imports.cancel(); val start = await { imports.state.first { it is ImportState.Start && it.unfinished == null } }; assertTrue(start is ImportState.Start); assertTrue(catalogue.searchCancelled); assertNull(await { store.importer(catalogue, spotify).unfinished.first() }) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpotifyIntentTest {
    private val context = appContext()
    private fun resolves(url: String): Boolean = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName), PackageManager.MATCH_DEFAULT_ONLY).any { it.activityInfo.name == MainActivity::class.java.name }

    @Test fun spotifyPlaylistAndAlbumViewsReachTheValidatedImportRoute() {
        for (kind in listOf("playlist", "album")) { val url = "https://open.spotify.com/$kind/37i9dQZF1DXcBWIGoYBM5M"; assertTrue(url, resolves(url)); assertEquals(url, sharedPlaylistLink(Intent.ACTION_VIEW, "$url?si=tracking", null)) }
        for (url in listOf("https://open.spotify.com/track/37i9dQZF1DXcBWIGoYBM5M", "https://open.spotify.com.evil/playlist/37i9dQZF1DXcBWIGoYBM5M", "https://example.org/album/37i9dQZF1DXcBWIGoYBM5M")) { assertFalse(url, resolves(url)); assertEquals(null, sharedPlaylistLink(Intent.ACTION_VIEW, url, null)) }
    }
}
