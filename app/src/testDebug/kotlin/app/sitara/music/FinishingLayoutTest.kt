package app.sitara.music

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.sitara.music.core.designsystem.ShareSheetContent
import app.sitara.music.core.designsystem.SitaraTheme
import app.sitara.music.core.designsystem.TrackRow
import app.sitara.music.core.designsystem.preview
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.LocalSong
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.albums
import app.sitara.music.core.model.artists
import app.sitara.music.core.model.folders
import app.sitara.music.core.model.shareTarget
import app.sitara.music.feature.library.CollectionPreviewSheet
import app.sitara.music.feature.library.DetailState
import app.sitara.music.feature.library.LocalGroupScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w320dp-h640dp-xxhdpi")
class FinishingLayoutTest {
    @get:Rule val compose = createComposeRule()

    private fun narrow(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.setContent {
            SitaraTheme(SitaraSettings(reducedMotion = true, dynamicColor = false)) {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    Box(Modifier.width(320.dp).height(400.dp)) { content() }
                }
            }
        }
    }

    @Test fun shareImageRemainsReachableInANarrowSheetAtDoubleTextSize() {
        var shared = false
        narrow { ShareSheetContent(Fixtures.album.shareTarget()!!, {}, { shared = true }) }
        compose.onNodeWithText("Share QR image").performScrollTo().assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(shared)
    }

    @Test fun previewSongsRemainReachableInANarrowSheetAtDoubleTextSize() {
        var played = false
        narrow { CollectionPreviewSheet(Fixtures.album.preview(), DetailState.AlbumReady(Fixtures.album), { _, _ -> played = true }, {}, {}, {}, {}) }
        compose.onNodeWithText(Fixtures.album.tracks.last().title).performScrollTo().assertIsDisplayed().performSemanticsAction(SemanticsActions.OnClick)
        assertTrue(played)
    }

    @Test fun aSongHasAnExplicitAccessibilityActionToOpenItsMenu() {
        var opened = false
        narrow { TrackRow(Fixtures.album.tracks.first(), {}, onMore = { opened = true }) }
        val song = Fixtures.album.tracks.first()
        val actions = compose.onNodeWithContentDescription("${song.title} by ${song.artist}").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        compose.runOnIdle { assertTrue(actions.single { it.label == "More options" }.action()) }
        assertTrue(opened)
    }

    private val local = LocalSong(Fixtures.album.tracks.first(), null, "voice.mp3", null, 0)
    private fun group(group: app.sitara.music.core.model.LocalGroup) = narrow {
        LocalGroupScreen(group, {}, { _, _ -> }, {}, {}, PaddingValues())
    }

    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi")
    fun localArtistCountsUseBanglaResources() {
        group(listOf(local).artists().single())
        compose.onNodeWithText("১টি গান").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi")
    fun localRootFolderUsesTheTranslatedName() {
        group(listOf(local).folders().single())
        compose.onNodeWithText("ফোনের স্টোরেজ").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi")
    fun compilationAlbumsUseTheTranslatedArtistLabel() {
        group(listOf(local, local.copy(track = local.track.copy(id = "guest", artist = "Guest"))).albums().single())
        compose.onNodeWithText("বিভিন্ন শিল্পী").assertIsDisplayed()
    }

    @Test @Config(qualifiers = "bn-w320dp-h640dp-xxhdpi")
    fun artistShareSubtitleUsesBanglaResources() {
        narrow { ShareSheetContent(Artist("UC1", "Orchid Lane", Fixtures.album.artwork).shareTarget(), {}, {}) }
        compose.onNodeWithText("শিল্পী").assertIsDisplayed()
    }
}
