package app.sitara.music

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.core.content.IntentCompat
import app.sitara.music.core.designsystem.shareImage
import app.sitara.music.core.designsystem.shareQrCard
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.ExportProblem
import app.sitara.music.core.model.ImportProblem
import app.sitara.music.core.model.ImportResult
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import app.sitara.music.core.model.Track
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.ImportActions
import app.sitara.music.feature.library.ImportState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.library.SavedIds
import app.sitara.music.feature.library.SavedLibrary
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.settings.BackupFailure
import app.sitara.music.feature.settings.BackupStatus
import app.sitara.music.source.fake.SampleCatalog
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class DownloadCapInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true, downloadCap = DownloadCap.GB2))
    private fun render(cap: DownloadCap = DownloadCap.GB2) { settings.value = settings.value.copy(downloadCap = cap); compose.setContent { TestShell(settings = settings.value, onSettingsChange = { settings.value = it }, initialSettingsOpen = true, downloads = Fixtures.downloads) } }
    private fun openCap() { compose.scrollText("settings-content", "Storage used"); compose.onNodeWithTag("download-storage").performClick() }

    @Test fun theSheetNamesWhatIsUsedAndTheCap() { render(); openCap(); compose.onNodeWithTag("download-cap-used").assertTextEquals("Used 8.5 MB of 2 GB · 4 songs"); compose.onNodeWithTag("download-cap-description").assertTextEquals("When the cap is reached, the oldest downloads are removed first."); compose.onNodeWithTag("download-cap-keep").assertTextEquals("The song playing now stays downloaded.") }
    @Test fun choosingTwoGigabytesWritesTheSetting() { render(cap = DownloadCap.OFF); openCap(); compose.onNodeWithText("2 GB").performClick(); compose.waitForIdle(); assertEquals(DownloadCap.GB2, settings.value.downloadCap); compose.onNodeWithText("Cap: 2 GB").assertIsDisplayed() }
    @Test fun everyChoiceIsNamedAndSelectableForTalkBack() { render(); openCap(); DownloadCap.entries.forEach { cap -> val label = if (cap.bytes == null) "No cap" else "${cap.bytes!! / 1_000_000_000L} GB"; compose.tabChip(label).assertIsDisplayed() } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class LikedDownloadInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val settings = mutableStateOf(SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true)); private val likedIds = Fixtures.downloads.map { it.track.id }.toSet()
    private fun render(liked: Set<String> = likedIds) = compose.setContent { TestShell(settings = settings.value, onSettingsChange = { settings.value = it }, initialSettingsOpen = true, downloads = Fixtures.downloads, savedIds = SavedIds(tracks = liked)) }
    private fun scrollToLiked() = compose.scrollText("settings-content", "Download liked songs")

    @Test fun turningItOnWritesTheSettingAndShowsHowManyLikesAreOffline() { render(); scrollToLiked(); compose.onNodeWithTag("download-liked").performClick(); compose.waitForIdle(); assertEquals(true, settings.value.downloadLikedSongs); compose.onNodeWithTag("download-liked-count").assertIsDisplayed().assertTextEquals("Downloaded 1 of 4 liked songs") }
    @Test fun turningItOffWritesTheSettingAndHidesTheCount() { settings.value = settings.value.copy(downloadLikedSongs = true); render(); scrollToLiked(); compose.onNodeWithTag("download-liked").performClick(); compose.waitForIdle(); assertEquals(false, settings.value.downloadLikedSongs); assertTrue(compose.onAllNodesWithTag("download-liked-count").fetchSemanticsNodes().isEmpty()) }
    @Test fun withNoLikesTheCountSaysSoInsteadOfZero() { settings.value = settings.value.copy(downloadLikedSongs = true); render(liked = emptySet()); scrollToLiked(); compose.onNodeWithTag("download-liked-count").assertTextEquals("No liked songs yet") }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ExportInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val result = mutableStateOf<DownloadExport>(DownloadExport.Idle)
    private fun render(export: DownloadExport = DownloadExport.Idle, downloads: List<SongDownload> = Fixtures.downloads, settingsOpen: Boolean = true) { result.value = export; compose.setContent { TestShell(initialSettingsOpen = settingsOpen, downloads = downloads, export = result.value) } }
    private fun shows(text: String) = compose.scrollText("settings-content", text)

    @Test fun exportAsksForAFolder() { render(); shows("Export to a folder"); compose.onNodeWithText("Export").clickAction(); assertEquals(Intent.ACTION_OPEN_DOCUMENT_TREE, shadowOf(compose.activity).nextStartedActivity.action) }
    @Test fun beforeAnExportTheRowSaysWhatItWrites() { render(); shows("Tagged files with their covers, and .lrc lyrics where there are synced lyrics, for any music app") }
    @Test fun aFolderThatCannotBeWrittenIsWorded() { render(DownloadExport.Failed(ExportProblem.FOLDER_UNWRITABLE)); shows("Couldn't write to that folder. Pick another and try again.") }
    @Test fun withNothingDownloadedThereIsNoExportButton() { render(downloads = emptyList()); shows("Export to a folder"); compose.onNodeWithText("Export").assertDoesNotExist() }
    @Test fun exportCompletionAnnouncesTheResultAfterLeavingSettings() { render(DownloadExport.Working(0, 1), settingsOpen = false); compose.runOnIdle { result.value = DownloadExport.Done(1, 0, 0, 0) }; compose.onNodeWithText("Exported 1 song").assertIsDisplayed() }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BackupInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun render(status: BackupStatus = BackupStatus.Idle, route: DetailRoute? = DetailRoute.Backup) = compose.setContent { TestShell(initialSettingsOpen = true, initialDetail = route, backup = status) }
    private fun tap(text: String) { compose.scrollText("backup-content", text); compose.onNodeWithText(text).clickAction(); compose.waitForIdle() }

    @Test fun settingsOpensBackupAndRestore() { render(route = null); compose.scrollText("settings-content", "Backup and restore"); compose.onNodeWithText("Backup and restore").clickAction(); compose.scrollText("backup-content", "Back up to a file") }
    @Test fun backingUpAsksWhereToSaveAJsonFileNamedForToday() { render(); tap("Back up to a file"); val picker = shadowOf(compose.activity).nextStartedActivity; assertEquals(Intent.ACTION_CREATE_DOCUMENT, picker.action); assertEquals("application/json", picker.type); assertTrue(picker.getStringExtra(Intent.EXTRA_TITLE)!!.matches(Regex("""sitara-backup-\d{4}-\d{2}-\d{2}\.json"""))) }
    @Test fun restoringSaysWhatItReplacesBeforeAnyFileIsPicked() { render(); tap("Restore from a file"); assertEquals(null, shadowOf(compose.activity).nextStartedActivity); compose.onNodeWithText("Replace your library with a backup?", substring = true).assertIsDisplayed(); tap("Choose a backup"); assertEquals(Intent.ACTION_OPEN_DOCUMENT, shadowOf(compose.activity).nextStartedActivity.action) }
    @Test fun cancellingTheRestorePicksNothing() { render(); tap("Restore from a file"); tap("Cancel"); assertEquals(null, shadowOf(compose.activity).nextStartedActivity); compose.onNodeWithText("Restore from a file").assertIsDisplayed() }
    @Test fun aDamagedBackupSaysNothingChanged() { render(BackupStatus.Failed(BackupFailure.DAMAGED)); compose.scrollText("backup-content", "That backup is damaged or incomplete, so nothing was changed. Try another copy.") }
    @Test fun aRestoreSaysWhatCameBack() { render(BackupStatus.Restored(likedSongs = 1_000, playlists = 3, plays = 1)); compose.scrollText("backup-content", "Restored 1,000 liked songs, 3 playlists and 1 play, and your settings.") }
    @Test fun whileWorkingNeitherButtonCanStartAnother() { render(BackupStatus.Working); compose.scrollText("backup-content", "Working on it…"); assertThrows(AssertionError::class.java) { compose.onNodeWithText("Back up to a file").assertIsDisplayed() }; assertThrows(AssertionError::class.java) { compose.onNodeWithText("Restore from a file").assertIsDisplayed() } }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ImportInteractionTest {
    @get:Rule val compose = createComposeRule()
    private val calls = mutableListOf<String>()
    private val actions = object : ImportActions { override fun setLink(text: String) { calls += "link $text" }; override fun importLink() { calls += "import link" }; override fun importFile(uri: String) { calls += "file $uri" }; override fun resume() { calls += "resume" }; override fun cancel() { calls += "cancel" }; override fun choose(position: Int, track: Track) { calls += "choose $position ${track.id}" }; override fun skip(position: Int) { calls += "skip $position" }; override fun finish() { calls += "finish" }; override fun close() { calls += "close" } }
    private fun render(state: ImportState, initialDetail: DetailRoute? = DetailRoute.Import) = compose.setContent { TestShell(library = LibraryState.Ready(SavedLibrary(SampleCatalog.tracks.take(2), recent = emptyList(), playlists = emptyList(), albums = emptyList(), artists = emptyList())), initialTab = Tab.LIBRARY, initialDetail = initialDetail, imports = state, importActions = actions) }
    private val content get() = compose.onNodeWithTag("import-content")
    private fun tap(text: String) { compose.scrollText("import-content", text); compose.onAllNodesWithText(text)[0].clickAction() }

    @Test fun finishedPartialSpotifyImportStillExplainsHowToImportTheRest() { render(ImportState.Done(ImportResult(1, "Partial playlist", 100, false, mayHaveMore = true), 0)); content.performScrollToNode(hasText("Spotify shows only the first 100 songs of a playlist without an account. For the rest, export the playlist as a CSV file and import it too.")) }
    @Test fun finishingHidesCompletionAndReviewActionsUntilTheTransactionReturns() { render(ImportState.Running(Fixtures.importReview, finishing = true)); compose.onNodeWithText("Finish import").assertDoesNotExist(); compose.onNodeWithText("Cancel import").assertDoesNotExist(); compose.onNodeWithText("Use this").assertDoesNotExist() }
    @Test fun libraryOpensImportPlaylist() { render(ImportState.Start(), initialDetail = null); compose.scrollText("library-content", "Import playlist"); compose.onNodeWithText("Import playlist").clickAction(); content.performScrollToNode(hasText("Choose a file")); assertEquals(emptyList<String>(), calls) }
    @Test fun aPastedLinkIsImported() { render(ImportState.Start()); compose.onNodeWithTag("import-link").performTextInput("https://music.youtube.com/playlist?list=PL123abc"); tap("Import link"); assertEquals(listOf("link https://music.youtube.com/playlist?list=PL123abc", "import link"), calls) }
    @Test fun aProblemIsWordedAndOfflineOffersTryAgain() { render(ImportState.Start("https://music.youtube.com/playlist?list=PL123abc", problem = ImportProblem.OFFLINE)); content.performScrollToNode(hasText("Couldn’t reach the playlist or YouTube Music. Check your connection and try again.")); tap("Try again"); assertEquals(listOf("import link"), calls) }
    @Test fun anUnfinishedImportCanBeResumedOrDiscarded() { render(ImportState.Start(unfinished = Fixtures.importMatching)); content.performScrollToNode(hasText("37 of 120 songs checked")); tap("Resume"); tap("Discard"); assertEquals(listOf("resume", "cancel"), calls) }
    @Test fun lookingSongsUpShowsTheCountsAndCancels() { render(ImportState.Running(Fixtures.importMatching)); content.performScrollToNode(hasText("Not found")); tap("Cancel import"); assertEquals(listOf("cancel"), calls) }
    @Test fun reviewTakesTheMatchAnotherCandidateOrSkips() { render(ImportState.Running(Fixtures.importReview)); val row = Fixtures.importReview.review.first(); tap("Use this"); tap("Other matches"); compose.onNodeWithText(row.candidates[1].title).clickAction(); compose.waitForIdle(); assertEquals(listOf("choose 4 ${row.match!!.id}", "choose 4 ${row.candidates[1].id}"), calls) }
    @Test fun finishingAddsTheFoundSongs() { render(ImportState.Running(Fixtures.importReview)); content.performScrollToNode(hasText("109 songs ready", substring = true)); tap("Finish"); assertEquals(listOf("finish"), calls) }
    @Test fun aFinishedImportOpensItsPlaylist() { render(ImportState.Done(ImportResult(playlistId = 1, name = "Road trip", added = 109, updated = false), leftOut = 11)); content.performScrollToNode(hasText("109 songs · 11 left out")); tap("Open playlist"); assertEquals(listOf("close"), calls) }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ShareInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private fun render(playerActions: PlayerActions = PlayerActions.None, libraryActions: LibraryActions = LibraryActions.None, onPlay: (List<Track>, Int) -> Unit = { _, _ -> }, writer: suspend (Context, ShareTarget) -> Unit = ::shareQrCard) = compose.setContent { TestShell(actions = playerActions, libraryActions = libraryActions, details = FixedPage(DetailState.AlbumReady(Fixtures.album)), onPlay = onPlay, initialTab = Tab.SEARCH, initialDetail = DetailRoute.Album(Fixtures.album.id), shareQrImage = writer) }
    private fun sentText(): String { val chooser = shadowOf(compose.activity).nextStartedActivity; assertEquals(Intent.ACTION_CHOOSER, chooser.action); @Suppress("DEPRECATION") val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!; assertEquals(Intent.ACTION_SEND, send.action); return send.getStringExtra(Intent.EXTRA_TEXT)!! }

    @Test fun anAlbumPageSharesItsLinkWithAQrCode() { render(); compose.onNodeWithContentDescription("Share Paper Lanterns").clickAction(); compose.onNodeWithContentDescription("QR code for https://music.youtube.com/playlist?list=OLAK5uy_fixture").assertIsDisplayed(); compose.onNodeWithText("Send link").clickAction(); compose.waitForIdle(); assertEquals("Paper Lanterns: https://music.youtube.com/playlist?list=OLAK5uy_fixture", sentText()) }
    @Test fun aSongSharesFromItsMenu() { render(); val song = Fixtures.album.tracks[1]; compose.scrollText("detail-content", song.title); compose.onNodeWithContentDescription("More options for ${song.title}").clickAction(); compose.onNode(hasText(song.album) and hasAnyAncestor(hasTestTag("song-actions"))).assertIsDisplayed(); compose.onNodeWithText("Share").clickAction(); compose.waitForIdle(); compose.onNodeWithTag("qr-code").assertIsDisplayed(); compose.onNodeWithText("Send link").clickAction(); compose.waitForIdle(); assertTrue(sentText().endsWith("https://music.youtube.com/watch?v=${song.id}")) }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE) fun aSlowQrWriterStillOpensTheChooserAfterTheShareSheetCloses() {
        val release = CompletableDeferred<Unit>(); val started = CompletableDeferred<Unit>(); render { context, target -> started.complete(Unit); release.await(); shareQrCard(context, target) }
        compose.onNodeWithContentDescription("Share Paper Lanterns").clickAction(); compose.onNodeWithText("Share QR image").clickAction(); compose.waitForIdle(); assertTrue("writer started", started.isCompleted); compose.onNodeWithTag("qr-code").assertDoesNotExist()
        compose.runOnUiThread { release.complete(Unit) }; compose.waitUntil(5_000) { shadowOf(compose.activity).peekNextStartedActivity() != null }
        val send = IntentCompat.getParcelableExtra(shadowOf(compose.activity).nextStartedActivity, Intent.EXTRA_INTENT, Intent::class.java)!!; assertEquals("image/png", send.type); val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        val bitmap = compose.activity.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }!!; val pixels = IntArray(bitmap.width * bitmap.height); bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        assertEquals("https://music.youtube.com/playlist?list=OLAK5uy_fixture", QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels)))).text)
    }
    @Test fun aQrWriteFailureIsWorded() { render { _, _ -> throw IOException("cache write failed") }; compose.onNodeWithContentDescription("Share Paper Lanterns").clickAction(); compose.onNodeWithText("Share QR image").clickAction(); compose.onNodeWithText("Couldn’t share the image. Try again.").assertIsDisplayed() }
    @Test fun aSongCanBePlayedLikedQueuedAndSavedThroughSemanticActions() {
        val song = Fixtures.album.tracks[1]; val calls = mutableListOf<String>()
        render(playerActions = object : PlayerActions by PlayerActions.None { override fun addToQueue(track: Track) { calls += "queue:${track.id}" } }, libraryActions = object : LibraryActions by LibraryActions.None { override fun setLiked(track: Track, liked: Boolean) { calls += "like:${track.id}:$liked" }; override fun createPlaylist(name: String, tracks: List<Track>) { calls += "save:$name:${tracks.single().id}" } }, onPlay = { tracks, index -> calls += "play:${tracks[index].id}" })
        compose.scrollText("detail-content", song.title); compose.onNodeWithText(song.title).clickAction()
        fun menu() { val actions = compose.onNodeWithContentDescription("${song.title} by ${song.artist}").fetchSemanticsNode().config[SemanticsActions.CustomActions]; compose.runOnIdle { assertTrue(actions.single { it.label == "More options" }.action()) } }
        menu(); compose.onNodeWithText("Like").clickAction(); compose.waitForIdle(); menu(); compose.onNodeWithText("Add to queue").clickAction(); compose.waitForIdle(); menu(); compose.onNodeWithText("Add to playlist").clickAction()
        compose.onNode(hasSetTextAction()).performTextInput("Evening"); compose.onNodeWithText("Create").clickAction(); compose.waitForIdle(); assertEquals(listOf("play:${song.id}", "like:${song.id}:true", "queue:${song.id}", "save:Evening:${song.id}"), calls)
    }
}

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35])
class ShareImageTest {
    @Test fun anImageIsSharedFromTheCacheThroughTheAppsFileProvider() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        runBlocking { shareImage(activity, Bitmap.createBitmap(90, 160, Bitmap.Config.ARGB_8888), "sitara-lyrics.png", "Share lyrics") }
        val chooser = shadowOf(activity).nextStartedActivity; assertEquals(Intent.ACTION_CHOOSER, chooser.action); assertEquals("Share lyrics", chooser.getCharSequenceExtra(Intent.EXTRA_TITLE))
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!; assertEquals(Intent.ACTION_SEND, send.action); assertEquals("image/png", send.type)
        assertTrue("the receiving app may read it", send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!; assertEquals("content", uri.scheme); assertEquals("${activity.packageName}.files", uri.authority)
        assertTrue("written to the cache, no storage permission needed", File(activity.cacheDir, "shared/sitara-lyrics.png").length() > 0)
    }
}
