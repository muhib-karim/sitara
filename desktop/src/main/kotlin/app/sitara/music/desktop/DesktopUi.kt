package app.sitara.music.desktop

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.CrossfeedMode
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.ListeningStats
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.SearchFilter
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SonicDna
import app.sitara.music.core.model.StatsRange
import app.sitara.music.core.model.SurfaceMaterial
import app.sitara.music.core.model.Track
import java.io.File
import java.nio.file.Path as NioPath
import java.time.LocalTime
import java.util.Locale
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.filechooser.FileNameExtensionFilter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

@Composable
fun SitaraDesktopApp(controller: DesktopController, autoHideCinemaHud: Boolean = true) {
    val state by controller.state.collectAsState(); val spectrum by controller.spectrum.collectAsState()
    val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    SitaraDesktopTheme(state.settings, state.currentTrack?.artwork, state.language) {
        val chrome = LocalDesktopChrome.current
        Box(Modifier.fillMaxSize()) {
            AtmosphericArtworkMesh(state.currentTrack?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), audioEnergy = avgEnergy)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LeftGlassSidebar(state, controller, Modifier.width(236.dp).fillMaxHeight())
                    LiquidGlass(Modifier.weight(1f).fillMaxHeight(), RoundedCornerShape(22.dp), chrome.panelGlass) {
                        val open = state.openCollection
                        when { open != null -> CollectionDetailStage(open, state, controller); state.destination == DesktopDestination.HOME -> HomeStage(state, controller); state.destination == DesktopDestination.SEARCH -> SearchStage(state, controller); state.destination == DesktopDestination.LIBRARY -> LibraryStage(state, controller); state.destination == DesktopDestination.PLAYLISTS -> PlaylistsStage(state, controller); state.destination == DesktopDestination.EQUALIZER -> EqualizerStage(state, spectrum, controller); else -> SettingsStage(state, controller) }
                    }
                    SlideRightPanelVisibility(state.isRightPanelOpen) { RightContextPanel(state, spectrum, controller, Modifier.width(356.dp).fillMaxHeight()) }
                }
                BottomTransportDock(state, controller, Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 12.dp))
            }
            FadeVisibility(state.statusBanner != null, 160, 160, Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) {
                state.statusBanner?.let { b -> LiquidGlass(Modifier.clip(PillShape).clickableHand(onClick = controller::dismissBanner), PillShape, chrome.dockGlass, accentHighlight = chrome.accent) { Row(Modifier.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { SitaraLogoMark(Modifier.size(14.dp), chrome.accent); Text(b, color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold) } } }
            }
            FullScreenCinemaStage(state, spectrum, controller, autoHideCinemaHud); PhotonSignalPathModal(state, controller); LyricsPosterStudioModal(state, controller); CommandPaletteOverlay(state, controller)
        }
    }
}

@Composable
private fun LeftGlassSidebar(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; var creating by remember { mutableStateOf(false) }; var draft by remember { mutableStateOf("") }
    fun commit() { if (draft.isNotBlank()) { controller.createPlaylist(draft); draft = "" }; creating = false }
    LiquidGlass(modifier, RoundedCornerShape(20.dp), chrome.sidebarGlass) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 18.dp)) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { SitaraLogoMark(Modifier.size(25.dp), DesktopColors.StarlightGold); Text("Sitara", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp) }
            Spacer(Modifier.height(14.dp))
            val (sInt, sHov) = rememberHoverState()
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sHov) chrome.activeGlassFill else chrome.subtleFill()).border(0.5.dp, chrome.hairline, RoundedCornerShape(12.dp)).hoverable(sInt).clickableHand(onClick = controller::openCommandPalette).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { Icon(DesktopIcons.Search, null, tint = chrome.textSecondary, modifier = Modifier.size(14.dp)); SingleLineText(strings.commandTrigger, chrome.textSecondary, 12.5f, FontWeight.Medium) }
            Spacer(Modifier.height(16.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(Triple(DesktopDestination.HOME, strings.navHome, DesktopIcons.Home), Triple(DesktopDestination.LIBRARY, strings.navLibrary, DesktopIcons.Library), Triple(DesktopDestination.PLAYLISTS, strings.navPlaylists, DesktopIcons.Playlists), Triple(DesktopDestination.EQUALIZER, strings.navEqualizer, DesktopIcons.Equaliser), Triple(DesktopDestination.SETTINGS, strings.navSettings, DesktopIcons.Settings)).forEach { (dest, label, icon) ->
                    val badge = when { dest == DesktopDestination.EQUALIZER && state.settings.equaliser.enabled && !state.settings.pureBypass -> "ON"; dest == DesktopDestination.LIBRARY && state.likedTracks.isNotEmpty() -> state.likedTracks.size.toString(); else -> null }
                    SidebarNavItem(label, icon, state.destination == dest && state.openCollection == null, badge) { controller.navigate(dest) }
                }
            }
            Spacer(Modifier.height(14.dp)); HairlineDivider(); Spacer(Modifier.height(12.dp))
            SpaceBetweenRow(Modifier.padding(horizontal = 6.dp)) { OverlineLabel(strings.yourPlaylists.uppercase()); Box(Modifier.size(22.dp).clip(CircleShape).background(chrome.subtleFill(0.08f, 0.7f)).clickableHand { creating = !creating }, contentAlignment = Alignment.Center) { Icon(DesktopIcons.Add, strings.createPlaylist, tint = chrome.textSecondary, modifier = Modifier.size(13.dp)) } }
            if (creating) { Spacer(Modifier.height(8.dp)); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(chrome.subtleFill(0.08f, 0.75f)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { GlassTextInput(draft, { draft = it }, "Playlist name…", Modifier.weight(1f), 12f, onSubmit = { if (draft.isNotBlank()) commit() }); Icon(DesktopIcons.Check, "Save playlist", tint = chrome.accent, modifier = Modifier.size(16.dp).clickableHand(onClick = ::commit)) } }
            Spacer(Modifier.height(8.dp))
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (state.userPlaylists.isEmpty()) item { Text("Tap + to create a playlist or save any queue.", color = chrome.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(6.dp)) } else items(state.userPlaylists, key = { it.id }) { pl -> val act = state.destination == DesktopDestination.PLAYLISTS && state.selectedPlaylistId == pl.id; SpaceBetweenRow(Modifier.clip(RoundedCornerShape(10.dp)).background(if (act) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(horizontal = 10.dp, vertical = 7.dp)) { SingleLineText(pl.name, if (act) chrome.textPrimary else chrome.textSecondary, 12.5f, if (act) FontWeight.SemiBold else FontWeight.Medium, Modifier.weight(1f)); Text(pl.tracks.size.toString(), color = chrome.textMuted, fontSize = 11.sp, style = TabularNumStyle) } }
            }
            Spacer(Modifier.height(10.dp)); HairlineDivider(); Spacer(Modifier.height(10.dp))
            val dotColor = when (state.resolverStatus) { ResolverStatus.LIVE_YOUTUBE -> DesktopColors.PureEmerald; ResolverStatus.CONNECTING -> DesktopColors.StarlightGold; ResolverStatus.OFFLINE_DEMO -> DesktopColors.SlateNeutral }
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor)); SingleLineText(state.resolverStatus.label, chrome.textSecondary, 11f, FontWeight.Medium) }; Text(state.backendKind.label, color = chrome.textMuted, fontSize = 10.5.sp) }
        }
    }
}

@Composable
private fun SidebarNavItem(label: String, icon: ImageVector, selected: Boolean, badge: String?, onClick: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(when { selected -> chrome.activeGlassFill; hovered -> chrome.subtleFill(0.06f, 0.50f); else -> Color.Transparent }).hoverable(interaction).clickableHand(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
        Icon(icon, label, tint = if (selected) chrome.accent else chrome.textSecondary, modifier = Modifier.size(18.dp)); Text(label, color = if (selected) chrome.textPrimary else chrome.textSecondary, fontSize = 13.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
        badge?.let { Box(Modifier.clip(PillShape).background(if (selected) chrome.accentSoft else chrome.subtleFill(0.08f, 0.6f)).padding(horizontal = 7.dp, vertical = 2.dp)) { Text(it, color = if (selected) chrome.accent else chrome.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, style = TabularNumStyle) } }
    }
}

@Composable
private fun HomeStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val greeting = remember(state.language) { val h = LocalTime.now().hour; when (state.language) { DesktopLanguage.BENGALI -> when { h < 12 -> "সুপ্রভাত"; h < 17 -> "শুভ অপরাহ্ন"; else -> "শুভ সন্ধ্যা" }; DesktopLanguage.ENGLISH -> when { h < 12 -> "Good morning"; h < 17 -> "Good afternoon"; else -> "Good evening" } } }
    val items = remember(state.homePage) { state.homePage.shelves.flatMap { it.items } }
    val quick = remember(items, state.catalogTracks) { (items.mapNotNull { (it as? HomeItem.Song)?.track } + state.catalogTracks).distinctBy { it.id }.take(8) }
    val albums = remember(items, state.catalogAlbums) { (items.mapNotNull { (it as? HomeItem.AlbumCard)?.album } + state.catalogAlbums).distinctBy { it.id } }
    val playlists = remember(items, state.catalogPlaylists) { (items.mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist } + state.catalogPlaylists).distinctBy { it.id } }
    val recent = remember(state.playHistory) { state.playHistory.asReversed().map { it.track }.distinctBy { it.id }.take(6) }
    StageScrollColumn(spacing = 22.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpaceBetweenRow { Column { StageTitle(greeting, 30f, -0.8f); Text(if (state.homeLoading) "Syncing live shelves…" else "${state.catalogTracks.size} tracks ready · ${state.resolverStatus.label}", color = chrome.textSecondary, fontSize = 13.sp) }; if (quick.isNotEmpty()) StudioPillButton(strings.playAll, DesktopIcons.Play, true) { controller.playTracks(quick, 0) } }
            if (state.homePage.chips.isNotEmpty()) ChipStrip(state.homePage.chips, { it.title }, { state.selectedMoodChip?.params == it.params }, scrollable = true, onSelect = controller::selectMoodChip)
        }
        (state.currentTrack ?: quick.firstOrNull())?.let { hero -> HeroSpotlightCard(hero, state, controller) }
        if (quick.isNotEmpty()) StageSection(strings.quickPicks, "Instant playback with aligned favorites", 10.dp) { TwoColumnGrid(quick, 6.dp, 12.dp) { t, mod -> StudioTrackRow(t, state, controller, compactQuick = true, modifier = mod) { controller.playTracks(quick, quick.indexOf(t)) } } }
        if (albums.isNotEmpty()) PagedMediaShelf(strings.featuredAlbums, albums, { it.id }, { it.title }, { listOfNotNull(it.artist, it.year?.toString()).joinToString(" · ") }, { it.artwork }, controller::openAlbum) { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openAlbum(it) }
        if (playlists.isNotEmpty()) PagedMediaShelf(strings.curatedPlaylists, playlists, { it.id }, { it.title }, { it.description.ifBlank { it.curator.ifBlank { "${it.tracks.size} songs" } } }, { it.artwork }, controller::openCuratedPlaylist) { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openCuratedPlaylist(it) }
        val moods = state.moodSections.flatMap { it.moods }.take(8)
        if (moods.isNotEmpty()) StageSection(strings.moods) { HorizontalScrollRow(10.dp) { moods.forEach { m -> Row(Modifier.clip(RoundedCornerShape(12.dp)).background(chrome.subtleFill(0.06f, 0.72f)).clickableHand { controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(m.title) }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.width(4.dp).height(40.dp).background(Color(m.colorArgb))); Spacer(Modifier.width(12.dp)); Text(m.title, color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) } } } }
        if (recent.isNotEmpty()) StageSection(strings.recentlyPlayed, spacing = 8.dp) { recent.forEach { StudioTrackRow(it, state, controller) } }
    }
}

@Composable
private fun HeroSpotlightCard(track: Track, state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current
    val sigCol = if (state.settings.pureBypass) DesktopColors.PureEmerald else DesktopColors.StarlightGold
    LiquidGlass(Modifier.fillMaxWidth(), RoundedCornerShape(20.dp), chrome.cardSurface, accentHighlight = chrome.accent) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            NowPlayingArtworkCard(track.artwork, 88.dp, 14.dp, state.isPlaying && state.currentTrack?.id == track.id, coverSeed = track.id)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("FEATURED SPOTLIGHT", color = DesktopColors.StarlightGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                SingleLineText(track.title, chrome.textPrimary, 21f, FontWeight.ExtraBold)
                SingleLineText(listOf(track.artist, track.album, formatDuration(track.durationMs)).filter(String::isNotBlank).joinToString(" · "), chrome.textSecondary, 13f, FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioPillButton(if (state.isPlaying && state.currentTrack?.id == track.id) "Cinema" else "Play Now", if (state.isPlaying && state.currentTrack?.id == track.id) DesktopIcons.Fullscreen else DesktopIcons.Play, true) {
                    if (state.currentTrack?.id == track.id) controller.toggleCinemaStage() else controller.playTrack(track)
                }
                StudioChip("Signal Path", false) { controller.openSignalPath() }
                Box(Modifier.size(8.dp).clip(CircleShape).background(sigCol))
            }
        }
    }
}

@Composable
private fun <T> PagedMediaShelf(
    title: String,
    items: List<T>,
    key: (T) -> Any,
    titleOf: (T) -> String,
    subtitleOf: (T) -> String,
    artworkOf: (T) -> Artwork,
    onOpen: (T) -> Unit,
    onQuickPlay: (T) -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SpaceBetweenRow {
            SectionHeader(title)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallIconAction(DesktopIcons.Previous, chrome.textSecondary) {
                    scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex - 2).coerceAtLeast(0)) }
                }
                SmallIconAction(DesktopIcons.Next, chrome.textSecondary) {
                    scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex + 2).coerceAtMost((items.size - 1).coerceAtLeast(0))) }
                }
            }
        }
        LazyRow(
            state = listState,
            modifier = Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                drawContent()
                drawRect(Brush.horizontalGradient(0f to Color.Black, 0.90f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
            },
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            items(items, key = key) { item ->
                ArtworkShelfCard(titleOf(item), subtitleOf(item), artworkOf(item), key(item).toString(), { onOpen(item) }, { onQuickPlay(item) })
            }
        }
    }
}

@Composable
private fun ArtworkShelfCard(title: String, subtitle: String, artwork: Artwork, seedHint: String? = null, onClick: () -> Unit, onQuickPlay: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState(); val lift by animateDpAsState(if (hovered) (-3).dp else 0.dp, tween(150), label = "shelfLift")
    Column(Modifier.width(156.dp).offset(y = lift).hoverable(interaction).clickableHand(onClick = onClick)) {
        Box { DesktopArtworkSurface(artwork, 12.dp, Modifier.size(156.dp).shadow(if (hovered) 18.dp else 10.dp, RoundedCornerShape(12.dp), ambientColor = Color.Black.copy(alpha = 0.45f), spotColor = Color.Black.copy(alpha = 0.55f)), coverSeed = seedHint); if (hovered) LiquidGlass(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(CircleShape).clickableHand(onClick = onQuickPlay), CircleShape, Color.Black.copy(alpha = 0.62f), showSheen = false, contentAlignment = Alignment.Center) { Icon(DesktopIcons.Play, "Play", tint = Color.White, modifier = Modifier.size(15.dp)) } }
        Spacer(Modifier.height(9.dp)); SingleLineText(title, chrome.textPrimary, 13.5f, FontWeight.SemiBold); Spacer(Modifier.height(2.dp)); SingleLineText(subtitle, chrome.textSecondary, 11.5f)
    }
}

@Composable
private fun CollectionDetailStage(col: DesktopCollectionView, state: DesktopUiState, controller: DesktopController) = StageScrollColumn(verticalPadding = 22.dp) {
    StudioChip("← Back", false, onClick = controller::closeCollection)
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) { NowPlayingArtworkCard(col.artwork, 168.dp, 18.dp, true); Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { StageTitle(col.title); Text("${col.subtitle} · ${col.tracks.size} songs", color = LocalDesktopChrome.current.textSecondary, fontSize = 13.5.sp); Spacer(Modifier.height(6.dp)); PlayShuffleRow(LocalDesktopStrings.current, col.tracks, controller) } }
    IndexedTrackList(col.tracks, state, controller)
}

@Composable
private fun SearchStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    StageScrollColumn {
        StageTitle(strings.navSearch)
        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(14.dp), tint = chrome.cardSurface, showSheen = false).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Icon(DesktopIcons.Search, null, tint = chrome.accent, modifier = Modifier.size(18.dp)); GlassTextInput(state.searchQuery, controller::updateSearchQuery, strings.searchPlaceholder, Modifier.weight(1f), 14.5f, FontWeight.Medium) { controller.submitSearch(state.searchQuery) }; if (state.searchQuery.isNotEmpty()) SmallIconAction(DesktopIcons.Close, chrome.textSecondary) { controller.updateSearchQuery("") } }
        ChipStrip(SearchFilter.entries, { it.label }, { state.searchFilter == it }, onSelect = controller::selectSearchFilter)
        if (state.searchQuery.isBlank()) { if (state.recentSearches.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { SpaceBetweenRow { SectionHeader(strings.recentSearches); StudioChip("Clear", false, onClick = controller::clearRecentSearches) }; ChipStrip(state.recentSearches, { it }, { false }, scrollable = true, onSelect = controller::submitSearch) } } else {
            if (state.localSearchResults.tracks.isNotEmpty()) StageSection("Instant library & native matches", spacing = 8.dp) { state.localSearchResults.tracks.take(6).forEach { StudioTrackRow(it, state, controller) } }
            StageSection(if (state.searchLoading) "Searching ${state.resolverStatus.label}…" else "Catalogue results · ${state.searchFilter.label}", spacing = 10.dp) {
                val r = state.remoteSearchResults; val l = state.localSearchResults
                when (state.searchFilter) {
                    SearchFilter.SONGS -> if (r.tracks.isEmpty() && !state.searchLoading) EmptyStageHint("No song matches yet — try another phrase or paste a URL.") else r.tracks.forEachIndexed { i, t -> StudioTrackRow(t, state, controller) { controller.playTracks(r.tracks, i) } }
                    SearchFilter.ALBUMS -> NonEmptyOrHint((r.albums + l.albums).distinctBy { it.id }, "No matching albums found.") { MediaShelfRow(it, { a -> a.id }, { a -> a.title }, { a -> a.artist }, { a -> a.artwork }, controller::openAlbum, spacing = 14.dp) }
                    SearchFilter.ARTISTS -> NonEmptyOrHint((r.artists + l.artists).distinctBy { it.id }, "No matching artists found.") { ArtistList(it, { a -> state.savedArtists.any { s -> s.id == a.id } }, { a -> controller.submitSearch(a.name) }, controller::toggleSaveArtist) }
                    SearchFilter.PLAYLISTS -> NonEmptyOrHint((r.playlists + l.playlists).distinctBy { it.id }, "No matching playlists found.") { MediaShelfRow(it, { p -> p.id }, { p -> p.title }, { p -> p.description.ifBlank { p.curator } }, { p -> p.artwork }, controller::openCuratedPlaylist, spacing = 14.dp) }
                }
            }
        }
    }
}

@Composable
private fun LibraryStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val tabs = listOf(LibrarySection.LIKED to "${strings.likedSongs} (${state.likedTracks.size})", LibrarySection.ALBUMS to "${strings.savedAlbums} (${state.savedAlbums.size})", LibrarySection.ARTISTS to "${strings.artists} (${state.savedArtists.size})", LibrarySection.PLAYLISTS to "${strings.yourPlaylists} (${state.userPlaylists.size})", LibrarySection.STATS to strings.listeningStats)
    StageScrollColumn {
        SpaceBetweenRow { StageTitle(strings.navLibrary); BackupActionButtons(strings, controller) }; ChipStrip(tabs, { it.second }, { state.librarySection == it.first }) { controller.selectLibrarySection(it.first) }
        when (state.librarySection) {
            LibrarySection.LIKED -> NonEmptyOrHint(state.likedTracks, "Heart any song to build your Liked Songs collection.") { PlayShuffleRow(strings, it, controller); IndexedTrackList(it, state, controller) }
            LibrarySection.ALBUMS -> NonEmptyOrHint(state.savedAlbums, "No saved albums yet.") { MediaShelfRow(it, { a -> a.id }, { a -> a.title }, { a -> a.artist }, { a -> a.artwork }, controller::openAlbum) }
            LibrarySection.ARTISTS -> NonEmptyOrHint(state.savedArtists, "No saved artists yet.") { ArtistList(it, { true }, { a -> controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(a.name) }, controller::toggleSaveArtist) }
            LibrarySection.PLAYLISTS -> NonEmptyOrHint(state.userPlaylists, "Create playlists from the sidebar or save your active queue.") { list -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { list.forEach { pl -> SpaceBetweenRow(Modifier.clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.06f, 0.72f)).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(14.dp)) { Column { Text(pl.name, color = chrome.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text("${pl.tracks.size} songs", color = chrome.textSecondary, fontSize = 12.sp) }; StudioPillButton(strings.playAll, DesktopIcons.Play, false) { if (pl.tracks.isNotEmpty()) controller.playTracks(pl.tracks, 0) } } } } }
            LibrarySection.STATS -> ListeningStatsPanel(state, controller)
        }
    }
}

@Composable
private fun ListeningStatsPanel(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val stats = state.listeningStats; val dna = state.sonicDna; val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ChipStrip(StatsRange.entries, { it.label }, { state.statsRange == it }, onSelect = controller::selectStatsRange)
        SonicDnaHeroCard(dna, stats, state.statsRange.label) { scope.exportPngWithBanner(controller, "Saved Sonic DNA PNG", "DNA export failed") { DesktopPosterExporter.savePng(DesktopPosterExporter.renderTasteDnaPng(TasteDnaCardRequest(dna, stats, state.statsRange.label, chrome.accent.toArgb(), PosterAspect.PORTRAIT_4_5)), "sonic-dna-${dna.archetype}") } }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) { listOf("Total plays" to stats.plays.toString(), "Listening time" to formatListening(stats.listenedMs), "Peak hour" to (stats.peakHour?.let { "%02d:00".format(it) } ?: "—")).forEach { (lbl, v) -> Column(Modifier.weight(1f).liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardSurface, showSheen = false).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(lbl, color = chrome.textSecondary, fontSize = 12.sp); Text(v, color = chrome.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, style = TabularNumStyle) } } }
        GlassCard(cornerRadius = 18.dp, padding = 16.dp, spacing = 10.dp) {
            Text("24-hour listening activity", color = chrome.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(92.dp)) { val maxV = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L; val slot = size.width / 24f; val bw = (slot * 0.56f).coerceAtLeast(3f); stats.listenedByHour.forEachIndexed { hr, ms -> val h = size.height * (0.08f + (ms.toFloat() / maxV).coerceIn(0f, 1f) * 0.92f); drawRoundRect(if (ms > 0L) DesktopColors.StarlightGold else chrome.hairline, Offset(hr * slot + (slot - bw) / 2f, size.height - h), Size(bw, h), CornerRadius(6f)) } }
            SpaceBetweenRow { listOf("00:00", "06:00", "12:00", "18:00", "24:00").forEach { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, style = TabularNumStyle) } }
        }
        Spacer(Modifier.height(2.dp))
        if (stats.topSongs.isNotEmpty()) { SectionHeader("Top tracks"); Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { stats.topSongs.forEachIndexed { idx, t -> StudioTrackRow(t.track, state, controller, idx + 1, "${t.plays} plays") } } }
    }
}

@Composable
private fun SonicDnaHeroCard(dna: SonicDna, stats: ListeningStats, rangeLabel: String, onExportPng: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val sec = remember(stats.topArtists, chrome.meshSecondary) { stats.topArtists.firstOrNull()?.artwork?.colors?.firstOrNull()?.let(::Color) ?: chrome.meshSecondary }
    LiquidGlass(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp), tint = chrome.cardSurface, accentHighlight = chrome.accent) {
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f); val baseR = size.minDimension * 0.25f; val maxMs = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                    drawCircle(Brush.radialGradient(listOf(DesktopColors.StarlightGold.copy(alpha = 0.26f), DesktopColors.PureEmerald.copy(alpha = 0.14f), Color.Transparent), c, size.minDimension * 0.50f), size.minDimension * 0.50f, c)
                    drawCircle(DesktopColors.StarlightGold.copy(alpha = 0.34f), baseR * 1.12f, c, style = Stroke(1.3f))
                    drawCircle(Color.White.copy(alpha = if (chrome.isDark) 0.16f else 0.35f), baseR * 1.56f, c, style = Stroke(0.9f))
                    val poly = Path()
                    stats.listenedByHour.forEachIndexed { hr, ms ->
                        val f = (ms.toFloat() / maxMs).coerceIn(0.14f, 1f)
                        val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0
                        val r0 = baseR * 1.16f; val r1 = r0 + baseR * (0.14f + f * 0.62f)
                        val p0 = Offset(c.x + (cos(ang) * r0).toFloat(), c.y + (sin(ang) * r0).toFloat())
                        val p1 = Offset(c.x + (cos(ang) * r1).toFloat(), c.y + (sin(ang) * r1).toFloat())
                        if (hr == 0) poly.moveTo(p1.x, p1.y) else poly.lineTo(p1.x, p1.y)
                        val spokeCol = lerp(DesktopColors.StarlightGold, DesktopColors.PureEmerald, hr / 24f).copy(alpha = (0.42f + f * 0.56f).coerceIn(0f, 1f))
                        drawLine(spokeCol, p0, p1, 3.4f, StrokeCap.Round)
                    }
                    poly.close()
                    drawPath(poly, DesktopColors.StarlightGold.copy(alpha = 0.28f), style = Stroke(1.2f))
                }
                SitaraLogoMark(Modifier.size(34.dp), DesktopColors.StarlightGold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceBetweenRow { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Icon(DesktopIcons.Dna, null, tint = chrome.accent, modifier = Modifier.size(15.dp)); Text("ZERO-CLOUD SONIC DNA · ${rangeLabel.uppercase(Locale.US)}", color = chrome.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp) }; StudioPillButton("Export DNA Card PNG", DesktopIcons.Export, true, onClick = onExportPng) }
                Text(dna.archetype, color = chrome.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
                FlowTagWrap(8.dp) { listOf("Chronotype" to "${dna.chronotype} (${dna.peakHourLabel})", "Sound" to dna.soundSignature, "Diversity" to "${dna.diversityScore}/100", "Top Loyalty" to "${dna.topArtistSharePct}%").forEach { (k, v) -> Row(Modifier.clip(RoundedCornerShape(10.dp)).background(chrome.subtleFill(0.08f, 0.85f)).padding(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Text(k, color = chrome.textMuted, fontSize = 11.sp); Text(v, color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold) } } }
                if (stats.topArtists.isNotEmpty()) { FlowTagWrap(8.dp, centerV = true) { Text("TOP ARTISTS", color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp); stats.topArtists.take(3).forEachIndexed { idx, a -> Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.08f, 0.9f)).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(8.dp).clip(CircleShape).background(a.artwork.colors.firstOrNull()?.let(::Color) ?: chrome.accent)); Text("${idx + 1}. ${a.name}", color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold); Text("${a.plays}", color = chrome.textMuted, fontSize = 10.5.sp, style = TabularNumStyle) } } } }
            }
        }
    }
}

@Composable
private fun PlaylistsStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; var draftName by remember { mutableStateOf("") }
    val selected = state.userPlaylists.firstOrNull { it.id == state.selectedPlaylistId } ?: state.userPlaylists.firstOrNull()
    fun submitDraft() { if (draftName.isNotBlank()) { controller.createPlaylist(draftName); draftName = "" } }
    StageScrollColumn {
        StageTitle(strings.navPlaylists)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f).liquidGlass(RoundedCornerShape(14.dp), tint = chrome.cardSurface, showSheen = false).padding(horizontal = 14.dp, vertical = 10.dp)) { GlassTextInput(draftName, { draftName = it }, "Name a new playlist…", fontSize = 13.5f, onSubmit = ::submitDraft) }; StudioPillButton(strings.createPlaylist, DesktopIcons.Add, true, onClick = ::submitDraft); StudioPillButton(strings.saveAsPlaylist, DesktopIcons.Queue, false) { controller.saveQueueAsPlaylist("Queue Mix") } }
        if (state.userPlaylists.isNotEmpty()) ChipStrip(state.userPlaylists, { "${it.name} (${it.tracks.size})" }, { selected?.id == it.id }, scrollable = true) { controller.selectUserPlaylist(it.id) }
        if (selected == null) {
            EmptyStageHint("No playlists created yet. Enter a name above or save your active queue.")
        } else {
            SpaceBetweenRow(Modifier.clip(RoundedCornerShape(16.dp)).background(chrome.subtleFill(0.06f, 0.72f)).padding(16.dp)) { Column { Text(selected.name, color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text("${selected.tracks.size} songs", color = chrome.textSecondary, fontSize = 13.sp) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { StudioPillButton(strings.playAll, DesktopIcons.Play, true) { if (selected.tracks.isNotEmpty()) controller.playTracks(selected.tracks, 0) }; StudioPillButton("Delete", DesktopIcons.Delete, false) { controller.deletePlaylist(selected.id) } } }
            NonEmptyOrHint(selected.tracks, "This playlist is empty — add songs from your library or current queue.") { tracks -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { tracks.forEachIndexed { idx, t -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { StudioTrackRow(t, state, controller, idx + 1) { controller.playTracks(tracks, idx) } }; SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeTrackFromPlaylist(selected.id, idx) } } } } }
        }
    }
}

@Composable
private fun EqualizerStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val eq = state.settings.equaliser; val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    fun quant(v: Float) = (v * 20f).roundToInt() / 20f
    val effBands = remember(eq, state.autoEqProfile) { DesktopAudioFilterBuilder.effectiveBands(eq, state.autoEqProfile) }
    StageScrollColumn(spacing = 10.dp, verticalPadding = 12.dp) {
        SpaceBetweenRow { Column(Modifier.weight(1f).padding(end = 12.dp)) { StageTitle(strings.equalizerTitle, 23f); Text("31.25 Hz – 16 kHz · ±12 dB · ${eq.preset?.label ?: "Custom"} · ${state.autoEqProfile.shortLabel}", color = chrome.textSecondary, fontSize = 12.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis) }; Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { StudioChip("Signal Path", state.isSignalPathOpen, onClick = controller::openSignalPath); StudioTogglePill(if (state.settings.pureBypass) "PURE" else "Pure Bypass", state.settings.pureBypass, controller::togglePureBypass); StudioChip(strings.reset, false, onClick = controller::resetEqualiser); StudioTogglePill(if (eq.enabled && !state.settings.pureBypass) "Active" else "Bypass", eq.enabled && !state.settings.pureBypass) { if (state.settings.pureBypass) controller.setPureBypass(false) else controller.setEqualiserEnabled(!eq.enabled) } } }
        GlassCard(cornerRadius = 16.dp, padding = 11.dp, spacing = 6.dp) {
            SpaceBetweenRow { OverlineLabel("PRESETS"); OverlineLabel("10-BAND TARGET", chrome.accent) }
            FlowTagWrap(7.dp) { EqualiserPreset.entries.forEach { p -> StudioChip(p.label, eq.enabled && eq.preset == p, compact = true) { controller.selectEqualiserPreset(p) } } }
            HairlineDivider()
            SpaceBetweenRow { OverlineLabel("AUTOEQ HEADPHONE PROFILE"); Text(state.autoEqProfile.label, color = chrome.accent, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold) }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { AutoEqProfile.entries.chunked(5).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { row.forEach { p -> StudioChip(p.shortLabel, state.autoEqProfile == p, compact = true) { controller.setAutoEqProfile(p) } } } } }
        }
        Box(Modifier.fillMaxWidth().height(76.dp).liquidGlass(RoundedCornerShape(18.dp), tint = chrome.cardSurface, showSheen = false).padding(horizontal = 18.dp, vertical = 8.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val mid = h / 2f; listOf(0.05f, 0.275f, 0.5f, 0.725f, 0.95f).forEachIndexed { i, f -> drawLine(if (i == 2) chrome.hairline else chrome.hairline.copy(alpha = 0.45f), Offset(0f, h * f), Offset(w, h * f), if (i == 2) 1.2f else 0.7f) }
                if (spectrum.isNotEmpty()) { val slot = w / spectrum.size; val bw = (slot * 0.45f).coerceAtLeast(2f); spectrum.forEachIndexed { i, e -> val bh = h * 0.40f * e.coerceIn(0.04f, 1f); drawRoundRect(chrome.accent.copy(alpha = 0.14f), Offset(i * slot + (slot - bw) / 2f, h - bh), Size(bw, bh), CornerRadius(2f)) } }
                val active = !state.settings.pureBypass && (eq.enabled || state.autoEqProfile != AutoEqProfile.OFF)
                val pts = effBands.mapIndexed { i, db -> Offset((i.toFloat() / (EqualiserSettings.BAND_COUNT - 1)) * w, mid - ((if (active) (db + eq.preampDb * 0.35f).coerceIn(-12f, 12f) else 0f) / 12f) * (h * 0.42f)) }
                val curve = Path().apply { moveTo(pts.first().x, pts.first().y); for (i in 0 until pts.lastIndex) { val cx = (pts[i].x + pts[i + 1].x) / 2f; cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y) } }
                drawPath(Path().apply { addPath(curve); lineTo(pts.last().x, h); lineTo(pts.first().x, h); close() }, Brush.verticalGradient(listOf(chrome.accent.copy(alpha = if (active) 0.26f else 0.08f), Color.Transparent)))
                val lc = if (active) chrome.accent else chrome.textMuted; drawPath(curve, lc, style = Stroke(2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)); pts.forEach { drawCircle(lc, 4f, it); drawCircle(chrome.cardSurface, 1.8f, it) }
            }
        }
        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(18.dp), tint = chrome.cardSurface, showSheen = false).padding(horizontal = 16.dp, vertical = 9.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VerticalGainFader(strings.preamp, eq.preampDb, chrome.accent, true, controller::setEqualiserPreamp, Modifier.weight(1.1f))
            Box(Modifier.padding(horizontal = 8.dp).width(0.6.dp).height(114.dp).background(chrome.hairline))
            eq.bandsDb.forEachIndexed { idx, db -> VerticalGainFader(labels[idx], db, chrome.accent, false, { controller.setEqualiserBand(idx, it) }, Modifier.weight(1f)) }
        }
        GlassCard(cornerRadius = 18.dp, padding = 12.dp, spacing = 9.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(20.dp)) { listOf(Triple("Stereo Soundstage", eq.spatialWidth, { v: Float -> controller.setEqualiserSpatialWidth(quant(v)) }), Triple("Analog Warmth", eq.bassWarmth, { v: Float -> controller.setEqualiserBassWarmth(quant(v)) }), Triple(strings.vocalCut, state.settings.vocalCut, { v: Float -> controller.setVocalCut(quant(v)) })).forEach { (lbl, valF, setter) -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { SpaceBetweenRow { Text(lbl, color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text("${(valF * 100f).roundToInt()}%", color = chrome.accent, fontSize = 12.sp, style = TabularNumStyle) }; LiquidGlassCapsuleSlider(valF, setter, Modifier.fillMaxWidth(), chrome.isDark) } } }
            HairlineDivider(); SpaceBetweenRow { Text("${strings.crossfeed} (Bauer bs2b)", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); ChipStrip(CrossfeedMode.entries, { it.label }, { state.settings.crossfeed == it }, spacing = 6.dp, onSelect = controller::setCrossfeed) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassCard(Modifier.weight(1.2f), padding = 11.dp, spacing = 7.dp) {
                SpaceBetweenRow { Text("Speed, Pitch & ${strings.loopAb}", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold); if (!state.tuning.isDefault) StudioChip("Reset", false, onClick = controller::resetPlaybackTuning) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Text("Speed", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(46.dp)); ChipStrip(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f), { "${it}x" }, { abs(state.tuning.speed - it) < 0.02f }, spacing = 6.dp, onSelect = controller::setPlaybackSpeed) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) { Text("Pitch", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(46.dp)); StudioChip("-1 st", false) { controller.setPitchSemitones(state.tuning.semitones - 1) }; Text(if (state.tuning.semitones == 0) "0 st" else String.format(Locale.US, "%+d st", state.tuning.semitones), color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, style = TabularNumStyle); StudioChip("+1 st", false) { controller.setPitchSemitones(state.tuning.semitones + 1) }; Spacer(Modifier.weight(1f)); StudioChip("Set A", state.pendingLoopStartMs != null || state.loopRange != null, true) { controller.setLoopPointA() }; StudioChip("Set B", state.loopRange != null, true) { controller.setLoopPointB() }; state.loopRange?.let { r -> StudioChip("${formatDuration(r.startMs)}–${formatDuration(r.endMs)} ×", true, true, onClick = controller::clearLoopRange) } }
            }
            GlassCard(Modifier.weight(0.9f), padding = 11.dp, spacing = 7.dp) {
                SpaceBetweenRow { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Icon(DesktopIcons.Timer, null, tint = chrome.accent, modifier = Modifier.size(16.dp)); Text("Sleep Timer", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }; state.sleepTimerRemainingSeconds?.let { Text(formatCountdown(it), color = chrome.accent, fontSize = 13.sp, style = TabularNumStyle, fontWeight = FontWeight.Bold) } }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { StudioChip("Off", state.sleepTimerRemainingSeconds == null, onClick = controller::cancelSleepTimer); ChipStrip(listOf(15, 30, 45, 60), { "${it}m" }, { false }, spacing = 6.dp, onSelect = controller::startSleepTimer) }
            }
        }
        Spacer(Modifier.height(2.dp))
    }
}

@Composable
private fun VerticalGainFader(label: String, valueDb: Int, accent: Color, highlighted: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; var trackH by remember { mutableFloatStateOf(160f) }
    fun yToDb(y: Float) = (((1f - (y / trackH).coerceIn(0f, 1f)) * 24f) - 12f).roundToInt().coerceIn(-EqualiserSettings.MAX_GAIN_DB, EqualiserSettings.MAX_GAIN_DB)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (valueDb > 0) "+$valueDb" else valueDb.toString(), color = if (valueDb != 0) accent else chrome.textSecondary, fontSize = 11.sp, style = TabularNumStyle, fontWeight = FontWeight.Bold)
        Box(Modifier.width(34.dp).height(82.dp).pointerHoverIcon(PointerIcon.Hand).onSizeChanged { trackH = it.height.coerceAtLeast(1).toFloat() }.pointerInput(Unit) { detectTapGestures { onChange(yToDb(it.y)) } }.pointerInput(Unit) { detectVerticalDragGestures { ch, _ -> ch.consume(); onChange(yToDb(ch.position.y)) } }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { val cx = size.width / 2f; val top = 10f; val bot = size.height - 10f; val mid = (top + bot) / 2f; val thumb = bot - ((valueDb + 12f) / 24f).coerceIn(0f, 1f) * (bot - top); drawLine(if (chrome.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f), Offset(cx, top), Offset(cx, bot), 4.5f, StrokeCap.Round); drawLine(chrome.textMuted.copy(alpha = 0.45f), Offset(cx - 8f, mid), Offset(cx + 8f, mid), 1f); drawLine(if (highlighted) accent.copy(alpha = 0.90f) else Color.White.copy(alpha = if (chrome.isDark) 0.86f else 0.78f), Offset(cx, mid), Offset(cx, thumb), 4.5f, StrokeCap.Round); drawRoundRect(if (highlighted && valueDb != 0) accent else chrome.textPrimary, Offset(cx - 10f, thumb - 5.5f), Size(20f, 11f), CornerRadius(5.5f)) }
        }
        Text(label, color = if (highlighted) chrome.textPrimary else chrome.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingsStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val s = state.settings
    val shortcuts = listOf("Space" to "Play / Pause", "⌘K / Ctrl+K" to "Command Palette", "← / →" to "Seek ±5s", "L" to "Lyrics Panel", "Q" to "Up Next", "E" to "Equalizer", "F" to "Cinema", "S" to "Shuffle", "R" to "Repeat", "M" to "Mute", "Esc" to "Dismiss")
    StageScrollColumn(spacing = 20.dp) {
        StageTitle(strings.settingsTitle)
        SettingsCard(strings.appearance) {
            SettingsRow("Theme mode", "Dark obsidian, Alabaster daylight, or system") { ChipStrip(listOf(DarkMode.DARK to "Dark", DarkMode.LIGHT to "Light", DarkMode.SYSTEM to "System"), { it.second }, { s.darkMode == it.first }, spacing = 6.dp) { controller.setDarkMode(it.first) } }
            SettingsRow(strings.surfaceMaterial, "Refractive Liquid Glass, Studio Minimal, or Pure OLED") { ChipStrip(SurfaceMaterial.entries, { it.label }, { s.surfaceMaterial == it }, spacing = 6.dp, onSelect = controller::setSurfaceMaterial) }
            SettingsRow(strings.ambientGlow, "Atmospheric backdrop wash depth (${(s.ambientIntensity * 100f).roundToInt()}%)") { LiquidGlassCapsuleSlider((s.ambientIntensity - 0.25f) / 1.15f, { controller.setAmbientIntensity(0.25f + it * 1.15f) }, Modifier.width(150.dp), chrome.isDark) }
            listOf(
                Triple("Dynamic artwork surfaces", "Subtly tint desktop chrome from playing cover", s.artworkColorsAcrossApp to controller::setArtworkColorsAcrossApp),
                Triple("Reduced motion", "Snaps colour washes and panel transitions", s.reducedMotion to controller::setReducedMotion),
            ).forEach { (title, sub, pair) -> SettingsToggleRow(title, sub, pair.first) { pair.second(!pair.first) } }
        }
        SettingsCard(strings.palettes) { HorizontalScrollRow(10.dp) { Palette.entries.forEach { p -> val sel = state.activePalette == p; val (sw, ac) = palettePreviewSwatch(p, chrome.isDark); Column(Modifier.width(120.dp).clip(RoundedCornerShape(14.dp)).background(if (sel) chrome.accentSoft else chrome.subtleFill(0.05f, 0.72f)).border(0.6.dp, if (sel) chrome.accent.copy(alpha = 0.65f) else chrome.hairline, RoundedCornerShape(14.dp)).clickableHand { controller.selectPalette(p) }.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(20.dp).clip(CircleShape).background(sw).border(0.8.dp, chrome.hairline, CircleShape)); Box(Modifier.size(20.dp).clip(CircleShape).background(ac)) }; SingleLineText(p.label, if (sel) chrome.accent else chrome.textPrimary, 12.5f, FontWeight.SemiBold) } } } }
        SettingsCard(strings.playbackAudio) {
            SettingsRow("Streaming audio quality", "YouTube Music stream resolution") { ChipStrip(AudioQuality.entries, { it.label }, { s.wifiQuality == it }, spacing = 6.dp, onSelect = controller::setAudioQuality) }
            SettingsToggleRow("Pure Bypass · Direct Signal Path", "Bypasses Sitara lavfi EQ, Sing, Crossfeed & AutoMix", s.pureBypass, "PURE", controller::togglePureBypass)
            SettingsToggleRow("Automix", "Tempo, Camelot key, and loudness-matched transitions", s.automix) { controller.setAutomix(!s.automix) }
            SettingsRow("Crossfade", "${s.crossfadeSeconds}s overlap between songs") { ChipStrip(listOf(0, 3, 6, 9, SitaraSettings.MAX_CROSSFADE_SECONDS), { if (it == 0) "Off" else "${it}s" }, { s.crossfadeSeconds == it }, spacing = 6.dp, onSelect = controller::setCrossfadeSeconds) }
            SettingsToggleRow(strings.transliteration, "Offline Romanized reading beneath non-Latin lyrics", state.transliterationEnabled, onToggle = controller::toggleTransliteration)
            SettingsToggleRow("SponsorBlock auto-skip", "Automatically skip intro, outro, and sponsor intervals", state.sponsorBlockEnabled) { controller.setSponsorBlockEnabled(!state.sponsorBlockEnabled) }
            SettingsToggleRow("Discord Rich Presence", "Publish active track telemetry to local Discord IPC", state.discordRpcEnabled) { controller.setDiscordRpcEnabled(!state.discordRpcEnabled) }
        }
        SettingsCard("${strings.language} & Backup") { SettingsRow(strings.language, "Updates interface labels immediately") { ChipStrip(DesktopLanguage.entries, { it.nativeLabel }, { state.language == it }, onSelect = controller::setLanguage) }; SettingsRow("Sitara Android-compatible JSON backup", "Export or restore likes, playlists, history, and settings") { BackupActionButtons(strings, controller) } }
        SettingsCard(strings.shortcuts) { TwoColumnGrid(shortcuts, 8.dp, 14.dp) { (k, d), mod -> SpaceBetweenRow(mod.clip(RoundedCornerShape(10.dp)).background(chrome.subtleFill(0.06f, 0.78f)).padding(horizontal = 12.dp, vertical = 8.dp)) { Text(d, color = chrome.textSecondary, fontSize = 12.sp); KeycapBadge(k, accentText = true, bg = chrome.cardSurface) } } }
    }
}

@Composable private fun SettingsCard(title: String, content: @Composable () -> Unit) = GlassCard(padding = 18.dp, spacing = 12.dp) { Text(title, color = LocalDesktopChrome.current.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold); content() }
@Composable private fun SettingsRow(title: String, subtitle: String, trailing: @Composable () -> Unit) = with(LocalDesktopChrome.current) { SpaceBetweenRow { Column(Modifier.weight(1f).padding(end = 16.dp)) { Text(title, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = textSecondary, fontSize = 12.sp) }; trailing() } }
@Composable private fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, onLabel: String = "ON", onToggle: () -> Unit) = SettingsRow(title, subtitle) { StudioTogglePill(if (checked) onLabel else "OFF", checked, onToggle) }

@Composable
private fun RightContextPanel(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH
    LiquidGlass(modifier, RoundedCornerShape(20.dp), chrome.panelGlass) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopGlassSegmentedTabs(listOf(GlassTabItem(RightPanelTab.LYRICS, strings.lyricsTab, DesktopIcons.Lyrics), GlassTabItem(RightPanelTab.QUEUE, strings.queueTab, DesktopIcons.Queue), GlassTabItem(RightPanelTab.VISUALIZER, strings.visualizerTab, DesktopIcons.Visualizer)), state.rightPanelTab, controller::selectRightPanelTab)
            when (state.rightPanelTab) {
                RightPanelTab.LYRICS -> {
                    val off = state.settings.lyricsOffsetMs; val step = Modifier.clip(CircleShape).padding(horizontal = 7.dp, vertical = 3.dp)
                    HorizontalScrollRow(6.dp, Modifier.fillMaxWidth()) {
                        StudioChip(if (state.transliterationEnabled) "Aa On" else "Aa", state.transliterationEnabled, true, onClick = controller::toggleTransliteration)
                        Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.08f, 0.72f)).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) { Text("−", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = step.clickableHand { controller.adjustLyricsOffset(-500L) }); Text(formatLyricsOffset(off), color = if (off != 0L) chrome.accent else chrome.textPrimary, fontSize = 11.sp, style = TabularNumStyle, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(PillShape).clickableHand(onClick = controller::resetLyricsOffset).padding(horizontal = 5.dp, vertical = 3.dp)); Text("+", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = step.clickableHand { controller.adjustLyricsOffset(500L) }) }
                        StudioChip("Poster", state.isPosterStudioOpen, true, onClick = controller::openPosterStudio)
                        if (state.lyricsMatches.size > 1) { val i = state.lyricsMatches.indexOfFirst { it.lyrics.source == state.lyrics.source }.coerceAtLeast(0); StudioChip("${state.lyricsMatches[i].lyrics.source ?: state.lyricsMatches[i].providerId} ↻", false, true) { controller.selectLyricsProvider(state.lyricsMatches[(i + 1) % state.lyricsMatches.size].providerId) } }
                    }
                    KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, off, chrome.accent, state.lyricsLoading, false, controller::seekToLyricLine, Modifier.weight(1f))
                }
                RightPanelTab.QUEUE -> {
                    HorizontalScrollRow(6.dp, Modifier.fillMaxWidth()) { StudioChip(strings.harmonic, false, true, onClick = controller::sortQueueHarmonically); StudioChip(strings.shuffle, state.queue.shuffled, true, onClick = controller::shuffleUpNext); StudioChip(strings.dedupe, false, true, onClick = controller::dedupeQueue); StudioChip(strings.saveAsPlaylist, false, true) { controller.saveQueueAsPlaylist("Queue Mix") }; state.currentTrack?.let { cur -> StudioChip("Radio", false, true) { controller.startRadio(cur) } } }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { itemsIndexed(state.queue.entries, key = { _, e -> e.uid }) { idx, entry -> val cur = idx == state.queue.currentIndex; val key = remember(entry.track.id) { DesktopAutoMixMath.camelotForSeed(entry.track.id.hashCode()) }; Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (cur) chrome.accentSoft else Color.Transparent).clickableHand { controller.jumpToQueueIndex(idx) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) { DesktopArtworkSurface(entry.track.artwork, 8.dp, Modifier.size(38.dp)); Column(Modifier.weight(1f)) { SingleLineText(entry.track.title, if (cur) chrome.accent else chrome.textPrimary, 12.5f, if (cur) FontWeight.Bold else FontWeight.Medium); SingleLineText("${entry.track.artist} · $key" + if (entry.fromRadio) " · Radio" else "", chrome.textSecondary, 11f) }; if (idx > 0) SmallIconAction(DesktopIcons.ArrowUp, chrome.textMuted) { controller.moveQueueItem(idx, idx - 1) }; SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeFromQueue(idx) } } } }
                }
                RightPanelTab.VISUALIZER -> {
                    Column(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(18.dp)).background(if (chrome.isPureBlack) DesktopColors.PureBlack else Color(0xFF0A0B10).copy(alpha = 0.56f)).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) { Spacer(Modifier.height(8.dp)); state.currentTrack?.let { current -> Box(contentAlignment = Alignment.Center) { RadialGlowDisc(chrome.accent, 0.24f + avgEnergy * 0.14f, Modifier.size(164.dp)); NowPlayingArtworkCard(current.artwork, 138.dp, 16.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), avgEnergy, 0.94f) } } ?: Spacer(Modifier.size(138.dp)); WhisperSpectrumBarStrip(spectrum, chrome.accent, Color.White, state.isPlaying, Modifier.fillMaxWidth().height(34.dp)) }
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(chrome.subtleFill(0.06f, 0.72f)).clickableHand(onClick = controller::openSignalPath).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { SpaceBetweenRow { SingleLineText(state.currentTrack?.title ?: "Standby", chrome.textPrimary, 13f, FontWeight.Bold, Modifier.weight(1f)); Text(state.signalPath.compactBadge, color = if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold) }; val dspText = when { state.settings.pureBypass -> "Pure Bypass"; state.settings.equaliser.enabled -> "EQ ${state.settings.equaliser.preset?.label ?: "Custom"}"; else -> "EQ Flat" }; Text("${DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath)}${state.currentCamelotKey?.let { " · $it" }.orEmpty()} · ${state.backendKind.label} · $dspText", color = chrome.textSecondary, fontSize = 11.sp, maxLines = 2) }
                }
            }
        }
    }
}

@Composable
private fun BottomTransportDock(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val track = state.currentTrack; val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH; val sigCol = if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold
    LiquidGlass(modifier, RoundedCornerShape(22.dp), tint = chrome.dockGlass) {
        Column(Modifier.fillMaxWidth()) {
            state.mixTransition?.let { mix ->
                Box(Modifier.fillMaxWidth().height(3.dp).background(chrome.hairline)) {
                    Box(Modifier.fillMaxWidth(mix.progress.coerceIn(0.02f, 1f)).fillMaxHeight().background(Brush.horizontalGradient(listOf(chrome.accent, DesktopColors.StarlightGold))))
                }
            }
            Row(Modifier.fillMaxWidth().height(72.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.weight(0.26f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    if (track != null) NowPlayingArtworkCard(track.artwork, 46.dp, 10.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), pausedScale = 0.94f, coverSeed = track.id) else Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(chrome.subtleFill(0.08f, 0.7f)), contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(20.dp), DesktopColors.StarlightGold) }
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Column(Modifier.weight(1f, fill = false).widthIn(max = 176.dp)) { SingleLineText(track?.title ?: "Sitara Desktop", chrome.textPrimary, 14f, FontWeight.Bold, Modifier.clickableHand(track != null, controller::toggleCinemaStage)); SingleLineText(track?.artist ?: "Select any track to listen", chrome.textSecondary, 12f) }; track?.let { t -> val liked = t.id in state.likedTrackIds; BorderlessTransportButton(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { controller.toggleLike(t) }, tint = if (liked) chrome.accent else chrome.textSecondary, iconSize = 16.dp, touchSize = 28.dp) } }
                }
                Column(Modifier.weight(0.40f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp)) { TransportCluster(state, controller, if (chrome.isDark) Color.White else chrome.textPrimary, chrome.textSecondary, chrome.accent, 18.dp, 15.dp, 32.dp, 20.dp, 36.dp, 26.dp, 40.dp); ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, chrome.isDark, chrome.textSecondary.copy(alpha = 0.78f), 11f, 10.dp) }
                Row(Modifier.weight(0.34f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    state.mixTransition?.let { mix ->
                        Row(Modifier.padding(end = 6.dp).clip(PillShape).background(DesktopColors.StarlightGold.copy(alpha = 0.16f)).border(0.5.dp, DesktopColors.StarlightGold.copy(alpha = 0.45f), PillShape).clickableHand(onClick = controller::openSignalPath).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(DesktopIcons.Mix, null, tint = DesktopColors.StarlightGold, modifier = Modifier.size(11.dp))
                            Text("${mix.blend.fromBpm}→${mix.blend.toBpm}", color = DesktopColors.StarlightGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                        }
                    }
                    Row(Modifier.padding(end = 8.dp).clip(PillShape).background(sigCol.copy(alpha = 0.14f)).border(0.5.dp, sigCol.copy(alpha = 0.42f), PillShape).clickableHand(onClick = controller::openSignalPath).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Box(Modifier.size(6.dp).clip(CircleShape).background(sigCol)); Text(DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath), color = chrome.textPrimary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1) }
                    state.loopRange?.let { Box(Modifier.padding(end = 6.dp).clip(PillShape).background(chrome.accentSoft).clickableHand(onClick = controller::clearLoopRange).padding(horizontal = 7.dp, vertical = 3.dp)) { Text("A-B", color = chrome.accent, fontSize = 10.sp, style = TabularNumStyle, fontWeight = FontWeight.Bold) } }
                    state.sleepTimerRemainingSeconds?.let { rem -> Box(Modifier.padding(end = 6.dp).clip(PillShape).background(chrome.accentSoft).clickableHand(onClick = controller::cancelSleepTimer).padding(horizontal = 7.dp, vertical = 3.dp)) { Text(formatCountdown(rem), color = chrome.accent, fontSize = 10.5.sp, style = TabularNumStyle, fontWeight = FontWeight.Bold) } }
                    BorderlessTransportButton(DesktopIcons.Equaliser, "Equalizer", { controller.navigate(DesktopDestination.EQUALIZER) }, tint = if ((state.settings.equaliser.enabled && !state.settings.pureBypass) || state.destination == DesktopDestination.EQUALIZER) chrome.accent else chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp); BorderlessTransportButton(DesktopIcons.PanelRight, "Toggle Context Panel", controller::toggleRightPanel, tint = if (state.isRightPanelOpen) chrome.accent else chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp); BorderlessTransportButton(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, "Mute", controller::toggleMute, tint = chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp)
                    Spacer(Modifier.width(3.dp)); LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(72.dp), chrome.isDark, 4.dp, 6.5.dp); Spacer(Modifier.width(8.dp)); LiquidGlass(Modifier.size(32.dp).clip(CircleShape).clickableHand(onClick = controller::toggleCinemaStage), CircleShape, chrome.subtleFill(0.10f, 0.75f), showSheen = false, contentAlignment = Alignment.Center) { Icon(DesktopIcons.Fullscreen, "Cinema Stage", tint = chrome.textPrimary, modifier = Modifier.size(14.dp)) }
                }
            }
        }
    }
}

@Composable private fun <T> NonEmptyOrHint(items: List<T>, emptyHint: String, content: @Composable (List<T>) -> Unit) = if (items.isEmpty()) EmptyStageHint(emptyHint) else content(items)
@Composable private fun PlayShuffleRow(strings: DesktopStrings, tracks: List<Track>, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StudioPillButton(strings.playAll, DesktopIcons.Play, true) { controller.playTracks(tracks, 0) }; StudioPillButton(strings.shuffle, DesktopIcons.Shuffle, false) { controller.playTracks(tracks.shuffled(), 0) } }
@Composable private fun IndexedTrackList(tracks: List<Track>, state: DesktopUiState, controller: DesktopController) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { tracks.forEachIndexed { idx, t -> StudioTrackRow(t, state, controller, idx + 1) { controller.playTracks(tracks, idx) } } }
@Composable private fun <T> MediaShelfRow(items: List<T>, key: (T) -> Any, title: (T) -> String, subtitle: (T) -> String, artwork: (T) -> Artwork, onOpen: (T) -> Unit, onQuickPlay: (T) -> Unit = onOpen, spacing: Dp = 16.dp) = LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) { items(items, key = key) { item -> ArtworkShelfCard(title(item), subtitle(item), artwork(item), key(item).toString(), { onOpen(item) }, { onQuickPlay(item) }) } }
@Composable private fun BackupActionButtons(strings: DesktopStrings, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { StudioPillButton(strings.backupExport, DesktopIcons.Export, false) { pickBackupFile(true) { controller.exportBackup(it) } }; StudioPillButton(strings.backupImport, DesktopIcons.Import, false) { pickBackupFile(false) { controller.importBackup(it) } } }
@Composable private fun ArtistList(artists: List<Artist>, isSaved: (Artist) -> Boolean, onSearch: (Artist) -> Unit, onToggleSave: (Artist) -> Unit) = with(LocalDesktopChrome.current) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { artists.forEach { a -> val saved = isSaved(a); Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(subtleFill(0.05f, 0.72f)).clickableHand { onSearch(a) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { DesktopArtworkSurface(a.artwork, 24.dp, Modifier.size(44.dp)); Text(a.name, color = textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); StudioChip(if (saved) "Following" else "Follow", saved) { onToggleSave(a) } } } } }

@Composable
private fun StudioTrackRow(track: Track, state: DesktopUiState, controller: DesktopController, index: Int? = null, trailingMeta: String? = null, compactQuick: Boolean = false, modifier: Modifier = Modifier, onPlay: () -> Unit = { controller.playTrack(track) }) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState(); val isCur = state.currentTrack?.id == track.id; val isPlay = state.isPlaying && isCur; val isLiked = track.id in state.likedTrackIds
    val heartTint = when { isLiked -> chrome.accent; compactQuick -> chrome.textSecondary; else -> chrome.textMuted }
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(when { isCur -> chrome.accentSoft; hovered -> chrome.subtleFill(); else -> Color.Transparent }).hoverable(interaction).clickableHand(onClick = onPlay).padding(horizontal = if (compactQuick) 8.dp else 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (index != null) Text(index.toString(), color = if (isCur) chrome.accent else chrome.textMuted, fontSize = 12.sp, style = TabularNumStyle, modifier = Modifier.width(22.dp))
        Box(contentAlignment = Alignment.Center) { DesktopArtworkSurface(track.artwork, if (compactQuick) 9.dp else 8.dp, Modifier.size(if (compactQuick) 48.dp else 42.dp), coverSeed = track.id); if (compactQuick && (hovered || isPlay)) Box(Modifier.size(28.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.56f)), contentAlignment = Alignment.Center) { Icon(if (isPlay) DesktopIcons.Pause else DesktopIcons.Play, null, tint = Color.White, modifier = Modifier.size(13.dp)) } }
        Column(Modifier.weight(1f)) { SingleLineText(track.title, if (isCur) chrome.accent else chrome.textPrimary, 14f, FontWeight.SemiBold); SingleLineText(if (compactQuick) "${track.artist} · ${formatDuration(track.durationMs)}" else listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · "), chrome.textSecondary, 12f) }
        if (hovered && !compactQuick) { SmallIconAction(DesktopIcons.Radio, chrome.textSecondary) { controller.startRadio(track) }; SmallIconAction(DesktopIcons.Add, chrome.textSecondary) { controller.addToQueue(track) } }
        if (hovered) SmallIconAction(DesktopIcons.Queue, chrome.textSecondary) { controller.playNext(track) }
        Box(Modifier.alpha(if (isLiked || hovered || !compactQuick) 1f else 0.42f)) { SmallIconAction(if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart, heartTint) { controller.toggleLike(track) } }
        if (!compactQuick) { Text(trailingMeta ?: if (isPlay) "NOW" else formatDuration(track.durationMs), color = if (isPlay) chrome.accent else chrome.textMuted, fontSize = 11.5.sp, style = TabularNumStyle, fontWeight = if (isPlay) FontWeight.Bold else FontWeight.Medium) }
    }
}

private fun pickBackupFile(save: Boolean, onSelected: (NioPath) -> Unit) = SwingUtilities.invokeLater {
    val c = JFileChooser().apply { dialogTitle = if (save) "Export Sitara JSON Backup" else "Import Sitara JSON Backup"; fileFilter = FileNameExtensionFilter("Sitara JSON Backup (*.json)", "json"); if (save) selectedFile = File("sitara-backup.json") }
    if ((if (save) c.showSaveDialog(null) else c.showOpenDialog(null)) == JFileChooser.APPROVE_OPTION) c.selectedFile.let { f -> onSelected((if (save && !f.name.endsWith(".json", true)) File("${f.path}.json") else f).toPath()) }
}
