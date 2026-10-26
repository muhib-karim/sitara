package app.sitara.music

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.core.content.IntentCompat
import app.sitara.music.core.designsystem.shareQrCard
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.ShareTarget
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.Track
import app.sitara.music.feature.home.HomeFeed
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LibraryActions
import app.sitara.music.feature.library.LibraryState
import app.sitara.music.feature.player.PlayerActions
import app.sitara.music.feature.player.PlayerUiState
import app.sitara.music.feature.search.SearchState
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Sharing a song from its menu and an album from its page: the sheet with the QR code, and the link sent as text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ShareInteractionTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun render(
        playerActions: PlayerActions = PlayerActions.None,
        libraryActions: LibraryActions = LibraryActions.None,
        onPlay: (List<Track>, Int) -> Unit = { _, _ -> },
        writer: suspend (Context, ShareTarget) -> Unit = ::shareQrCard,
    ) {
        compose.setContent {
            SitaraShell(
                settings = SitaraSettings(darkMode = DarkMode.DARK, reducedMotion = true),
                home = HomeFeed(),
                library = LibraryState.Loading,
                query = "",
                searchFilter = SearchFilter.SONGS,
                search = SearchState.Idle,
                player = PlayerUiState(),
                actions = playerActions,
                libraryActions = libraryActions,
                details = FixedPage(DetailState.AlbumReady(Fixtures.album)),
                onQueryChange = {},
                onSearchFilterChange = {},
                onRetrySearch = {},
                onPlay = onPlay,
                onShuffle = {},
                onSettingsChange = {},
                initialTab = Tab.SEARCH,
                initialDetail = DetailRoute.Album(Fixtures.album.id),
                shareQrImage = writer,
            )
        }
    }

    private fun sentText(): String {
        val chooser = shadowOf(compose.activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        @Suppress("DEPRECATION")
        val send = chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)!!
        assertEquals(Intent.ACTION_SEND, send.action)
        return send.getStringExtra(Intent.EXTRA_TEXT)!!
    }

    @Test fun anAlbumPageSharesItsLinkWithAQrCode() {
        render()
        compose.onNodeWithContentDescription("Share Paper Lanterns").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithContentDescription("QR code for https://music.youtube.com/playlist?list=OLAK5uy_fixture").assertIsDisplayed()
        compose.onNodeWithText("Send link").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals("Paper Lanterns: https://music.youtube.com/playlist?list=OLAK5uy_fixture", sentText())
    }

    @Test fun aSongSharesFromItsMenu() {
        render()
        val song = Fixtures.album.tracks[1]
        compose.onNodeWithTag("detail-content").performScrollToNode(hasText(song.title))
        compose.onNodeWithContentDescription("More options for ${song.title}").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(hasText(song.album) and hasAnyAncestor(hasTestTag("song-actions"))).assertIsDisplayed()
        compose.onNodeWithText("Share").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        compose.onNodeWithTag("qr-code").assertIsDisplayed()
        compose.onNodeWithText("Send link").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue(sentText().endsWith("https://music.youtube.com/watch?v=${song.id}"))
    }
    @Test @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun aSlowQrWriterStillOpensTheChooserAfterTheShareSheetCloses() {
        val release = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        render { context, target ->
            started.complete(Unit)
            release.await()
            shareQrCard(context, target)
        }
        compose.onNodeWithContentDescription("Share Paper Lanterns").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Share QR image").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertTrue("writer started", started.isCompleted)
        compose.onNodeWithTag("qr-code").assertDoesNotExist()
        compose.runOnUiThread { release.complete(Unit) }
        compose.waitUntil(5_000) { shadowOf(compose.activity).peekNextStartedActivity() != null }
        val chooser = shadowOf(compose.activity).nextStartedActivity
        val send = IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java)!!
        assertEquals("image/png", send.type)
        val uri = IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java)!!
        val bitmap = compose.activity.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }!!
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(RGBLuminanceSource(bitmap.width, bitmap.height, pixels))))
        assertEquals("https://music.youtube.com/playlist?list=OLAK5uy_fixture", decoded.text)
    }

    @Test fun aQrWriteFailureIsWorded() {
        render { _, _ -> throw java.io.IOException("cache write failed") }
        compose.onNodeWithContentDescription("Share Paper Lanterns").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Share QR image").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("Couldn’t share the image. Try again.").assertIsDisplayed()
    }

    @Test fun aSongCanBePlayedLikedQueuedAndSavedThroughSemanticActions() {
        val song = Fixtures.album.tracks[1]
        val calls = mutableListOf<String>()
        render(
            playerActions = object : PlayerActions by PlayerActions.None {
                override fun addToQueue(track: Track) { calls += "queue:${track.id}" }
            },
            libraryActions = object : LibraryActions by LibraryActions.None {
                override fun setLiked(track: Track, liked: Boolean) { calls += "like:${track.id}:$liked" }
                override fun createPlaylist(name: String, tracks: List<Track>) { calls += "save:$name:${tracks.single().id}" }
            },
            onPlay = { tracks, index -> calls += "play:${tracks[index].id}" },
        )
        compose.onNodeWithTag("detail-content").performScrollToNode(hasText(song.title))
        compose.onNodeWithText(song.title).performSemanticsAction(SemanticsActions.OnClick)
        fun menu() {
            val actions = compose.onNodeWithContentDescription("${song.title} by ${song.artist}").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            compose.runOnIdle { assertTrue(actions.single { it.label == "More options" }.action()) }
        }
        menu()
        compose.onNodeWithText("Like").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        menu()
        compose.onNodeWithText("Add to queue").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        menu()
        compose.onNodeWithText("Add to playlist").performSemanticsAction(SemanticsActions.OnClick)
        compose.onNode(hasSetTextAction()).performTextInput("Evening")
        compose.onNodeWithText("Create").performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        assertEquals(listOf("play:${song.id}", "like:${song.id}:true", "queue:${song.id}", "save:Evening:${song.id}"), calls)
    }
}
