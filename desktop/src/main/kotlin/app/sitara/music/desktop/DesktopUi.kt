package app.sitara.music.desktop

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.common.formatListening
import app.sitara.music.core.model.Artist
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.AudioQuality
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

/** Root 3-pane Studio Desktop application shell. */
@Composable
fun SitaraDesktopApp(controller: DesktopController, autoHideCinemaHud: Boolean = true) {
    val state by controller.state.collectAsState()
    val spectrum by controller.spectrum.collectAsState()
    val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }

    SitaraDesktopTheme(state.settings, state.currentTrack?.artwork, state.language) {
        val chrome = LocalDesktopChrome.current
        Box(Modifier.fillMaxSize()) {
            AtmosphericArtworkMesh(state.currentTrack?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), audioEnergy = avgEnergy)

            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().weight(1f).padding(start = 12.dp, end = 12.dp, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LeftGlassSidebar(state, controller, Modifier.width(244.dp).fillMaxHeight())
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        val open = state.openCollection
                        when {
                            open != null -> CollectionDetailStage(open, state, controller)
                            state.destination == DesktopDestination.HOME -> HomeStage(state, controller)
                            state.destination == DesktopDestination.SEARCH -> SearchStage(state, controller)
                            state.destination == DesktopDestination.LIBRARY -> LibraryStage(state, controller)
                            state.destination == DesktopDestination.PLAYLISTS -> PlaylistsStage(state, controller)
                            state.destination == DesktopDestination.EQUALIZER -> EqualizerStage(state, spectrum, controller)
                            else -> SettingsStage(state, controller)
                        }
                    }
                    AnimatedVisibility(state.isRightPanelOpen, enter = expandHorizontally(tween(220)) + fadeIn(tween(180)), exit = shrinkHorizontally(tween(180)) + fadeOut(tween(140))) {
                        RightContextPanel(state, spectrum, controller, Modifier.width(356.dp).fillMaxHeight())
                    }
                }
                AnimatedVisibility(state.mixTransition != null, enter = fadeIn(tween(180)), exit = fadeOut(tween(180)), modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                    state.mixTransition?.let { MixTransitionDeckPill(it, controller::openSignalPath) }
                }
                BottomTransportDock(state, controller, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp))
            }

            AnimatedVisibility(state.statusBanner != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(160)), modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) {
                state.statusBanner?.let { banner ->
                    LiquidGlass(Modifier.clip(PillShape).clickableHand(onClick = controller::dismissBanner), PillShape, chrome.dockGlass, accentHighlight = chrome.accent) {
                        Row(Modifier.padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SitaraLogoMark(Modifier.size(14.dp), chrome.accent)
                            Text(banner, color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
            FullScreenCinemaStage(state, spectrum, controller, autoHideHud = autoHideCinemaHud)
            PhotonSignalPathModal(state, controller)
            LyricsPosterStudioModal(state, controller)
            CommandPaletteOverlay(state, controller)
        }
    }
}

// --- Left Glass Sidebar ---

@Composable
private fun LeftGlassSidebar(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    var creatingPlaylist by remember { mutableStateOf(false) }; var newPlaylistName by remember { mutableStateOf("") }
    fun commitPlaylist() { if (newPlaylistName.isNotBlank()) { controller.createPlaylist(newPlaylistName); newPlaylistName = "" }; creatingPlaylist = false }

    LiquidGlass(modifier, RoundedCornerShape(20.dp), chrome.sidebarGlass) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 18.dp)) {
            Row(Modifier.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SitaraLogoMark(Modifier.size(26.dp), chrome.accent, showOrbitRing = true)
                Text("Sitara", color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
            }
            Spacer(Modifier.height(16.dp))

            val (searchInteraction, searchHovered) = rememberHoverState()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (searchHovered) chrome.activeGlassFill else chrome.subtleFill())
                    .border(0.6.dp, chrome.hairline, RoundedCornerShape(12.dp)).hoverable(searchInteraction).clickableHand(onClick = controller::openCommandPalette).padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(DesktopIcons.Search, null, tint = chrome.textSecondary, modifier = Modifier.size(14.dp))
                SingleLineText(strings.commandTrigger, chrome.textSecondary, 12.5f, FontWeight.Medium)
            }
            Spacer(Modifier.height(18.dp))

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(
                    Triple(DesktopDestination.HOME, strings.navHome, DesktopIcons.Home), Triple(DesktopDestination.SEARCH, strings.navSearch, DesktopIcons.Search),
                    Triple(DesktopDestination.LIBRARY, strings.navLibrary, DesktopIcons.Library), Triple(DesktopDestination.PLAYLISTS, strings.navPlaylists, DesktopIcons.Playlists),
                    Triple(DesktopDestination.EQUALIZER, strings.navEqualizer, DesktopIcons.Equaliser), Triple(DesktopDestination.SETTINGS, strings.navSettings, DesktopIcons.Settings),
                ).forEach { (dest, label, icon) ->
                    val badge = when { dest == DesktopDestination.EQUALIZER && state.settings.equaliser.enabled -> "ON"; dest == DesktopDestination.LIBRARY && state.likedTracks.isNotEmpty() -> state.likedTracks.size.toString(); else -> null }
                    SidebarNavItem(label, icon, state.destination == dest && state.openCollection == null, badge) { controller.navigate(dest) }
                }
            }

            Spacer(Modifier.height(16.dp)); HairlineDivider(); Spacer(Modifier.height(12.dp))
            SpaceBetweenRow(Modifier.padding(horizontal = 6.dp)) {
                OverlineLabel(strings.yourPlaylists.uppercase())
                Box(Modifier.size(22.dp).clip(CircleShape).background(chrome.activeGlassFill).clickableHand { creatingPlaylist = !creatingPlaylist }, contentAlignment = Alignment.Center) {
                    Icon(DesktopIcons.Add, strings.createPlaylist, tint = chrome.textSecondary, modifier = Modifier.size(13.dp))
                }
            }
            if (creatingPlaylist) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(10.dp), tint = chrome.cardSurface, accentHighlight = chrome.accent, showSheen = false).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassTextInput(newPlaylistName, { newPlaylistName = it }, "Playlist name…", Modifier.weight(1f), 12f, onSubmit = { if (newPlaylistName.isNotBlank()) commitPlaylist() })
                    Icon(DesktopIcons.Check, "Save playlist", tint = chrome.accent, modifier = Modifier.size(16.dp).clickableHand(onClick = ::commitPlaylist))
                }
            }
            Spacer(Modifier.height(8.dp))

            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (state.userPlaylists.isEmpty()) {
                    item { Text("Tap + to create a playlist or save any queue.", color = chrome.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(6.dp)) }
                } else {
                    items(state.userPlaylists, key = { it.id }) { pl ->
                        val active = state.destination == DesktopDestination.PLAYLISTS && state.selectedPlaylistId == pl.id
                        SpaceBetweenRow(Modifier.clip(RoundedCornerShape(10.dp)).background(if (active) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(horizontal = 10.dp, vertical = 7.dp)) {
                            SingleLineText(pl.name, if (active) chrome.textPrimary else chrome.textSecondary, 12.5f, if (active) FontWeight.SemiBold else FontWeight.Medium, Modifier.weight(1f))
                            Text(pl.tracks.size.toString(), color = chrome.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp)); HairlineDivider(); Spacer(Modifier.height(10.dp))
            val dotColor = when (state.resolverStatus) { ResolverStatus.LIVE_YOUTUBE -> DesktopColors.Success; ResolverStatus.CONNECTING -> DesktopColors.Warning; ResolverStatus.OFFLINE_DEMO -> chrome.accent }
            Column(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                    SingleLineText(state.resolverStatus.label, chrome.textSecondary, 11f, FontWeight.Medium)
                }
                Text(state.backendKind.label, color = chrome.textMuted, fontSize = 10.5.sp)
            }
        }
    }
}

@Composable
private fun SidebarNavItem(label: String, icon: ImageVector, selected: Boolean, badge: String?, onClick: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState(); val shape = RoundedCornerShape(11.dp)
    val bg = when { selected -> chrome.activeGlassFill; hovered -> chrome.subtleFill(0.07f, 0.50f); else -> Color.Transparent }
    Row(
        Modifier.fillMaxWidth().clip(shape).background(bg).then(if (selected) Modifier.border(0.5.dp, Brush.verticalGradient(0f to chrome.glassSpecularTop.copy(alpha = 0.24f), 1f to Color.Transparent), shape) else Modifier)
            .hoverable(interaction).clickableHand(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(icon, label, tint = if (selected) chrome.accent else chrome.textSecondary, modifier = Modifier.size(18.dp))
        Text(label, color = if (selected) chrome.textPrimary else chrome.textSecondary, fontSize = 13.5.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
        badge?.let { Box(Modifier.clip(PillShape).background(if (selected) chrome.accent.copy(alpha = 0.22f) else chrome.activeGlassFill).padding(horizontal = 7.dp, vertical = 2.dp)) { Text(it, color = if (selected) chrome.accent else chrome.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) } }
    }
}

// --- Home & Collection Detail Stages ---

@Composable
private fun HomeStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val greeting = remember(state.language) {
        val h = LocalTime.now().hour
        when (state.language) {
            DesktopLanguage.BENGALI -> when { h < 12 -> "সুপ্রভাত"; h < 17 -> "শুভ অপরাহ্ন"; else -> "শুভ সন্ধ্যা" }
            DesktopLanguage.ENGLISH -> when { h < 12 -> "Good morning"; h < 17 -> "Good afternoon"; else -> "Good evening" }
        }
    }
    val homeItems = remember(state.homePage) { state.homePage.shelves.flatMap { it.items } }
    val quickTracks = remember(homeItems, state.catalogTracks) { (homeItems.mapNotNull { (it as? HomeItem.Song)?.track } + state.catalogTracks).distinctBy { it.id }.take(8) }
    val albums = remember(homeItems, state.catalogAlbums) { (homeItems.mapNotNull { (it as? HomeItem.AlbumCard)?.album } + state.catalogAlbums).distinctBy { it.id } }
    val playlists = remember(homeItems, state.catalogPlaylists) { (homeItems.mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist } + state.catalogPlaylists).distinctBy { it.id } }
    val recentTracks = remember(state.playHistory) { state.playHistory.asReversed().map { it.track }.distinctBy { it.id }.take(6) }

    StageScrollColumn(spacing = 26.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpaceBetweenRow {
                Column { StageTitle(greeting, 30f, -0.8f); Text(if (state.homeLoading) "Syncing live shelves…" else "${state.catalogTracks.size} tracks ready · ${state.resolverStatus.label}", color = chrome.textSecondary, fontSize = 13.sp) }
                if (quickTracks.isNotEmpty()) StudioPillButton(strings.playAll, DesktopIcons.Play, primary = true) { controller.playTracks(quickTracks, 0) }
            }
            if (state.homePage.chips.isNotEmpty()) ChipStrip(state.homePage.chips, { it.title }, { state.selectedMoodChip?.params == it.params }, scrollable = true, onSelect = controller::selectMoodChip)
        }
        if (quickTracks.isNotEmpty()) {
            StageSection(strings.quickPicks, "Instant playback with hover actions") {
                TwoColumnGrid(quickTracks) { t, mod -> QuickPickCard(t, state.currentTrack?.id == t.id && state.isPlaying, state.currentTrack?.id == t.id, t.id in state.likedTrackIds, { controller.playTracks(quickTracks, quickTracks.indexOf(t)) }, { controller.toggleLike(t) }, { controller.playNext(t) }, mod) }
            }
        }
        if (albums.isNotEmpty()) {
            StageSection(strings.featuredAlbums) {
                MediaShelfRow(albums, { it.id }, { it.title }, { listOfNotNull(it.artist, it.year?.toString()).joinToString(" · ") }, { it.artwork }, controller::openAlbum, { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openAlbum(it) })
            }
        }
        if (playlists.isNotEmpty()) {
            StageSection(strings.curatedPlaylists) {
                MediaShelfRow(playlists, { it.id }, { it.title }, { it.description.ifBlank { it.curator.ifBlank { "${it.tracks.size} songs" } } }, { it.artwork }, controller::openCuratedPlaylist, { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openCuratedPlaylist(it) })
            }
        }
        val moodTiles = state.moodSections.flatMap { it.moods }.take(8)
        if (moodTiles.isNotEmpty()) {
            StageSection(strings.moods) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    moodTiles.forEach { mood ->
                        Row(Modifier.liquidGlass(RoundedCornerShape(14.dp), tint = chrome.cardSurface).clickableHand { controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(mood.title) }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(5.dp).height(42.dp).background(Color(mood.colorArgb))); Spacer(Modifier.width(12.dp))
                            Text(mood.title, color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (recentTracks.isNotEmpty()) StageSection(strings.recentlyPlayed, spacing = 10.dp) { recentTracks.forEach { StudioTrackRow(it, state, controller) } }
    }
}

@Composable
private fun QuickPickCard(track: Track, isPlayingThis: Boolean, isCurrent: Boolean, isLiked: Boolean, onPlay: () -> Unit, onToggleLike: () -> Unit, onPlayNext: () -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    val lift by animateDpAsState(if (hovered) (-2).dp else 0.dp, tween(140), label = "cardLift")
    Row(
        modifier.offset(y = lift).liquidGlass(RoundedCornerShape(16.dp), tint = when { isCurrent -> chrome.activeGlassFill; hovered -> chrome.cardElevated; else -> chrome.cardSurface }, accentHighlight = if (isCurrent) chrome.accent else null).hoverable(interaction).clickableHand(onClick = onPlay).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            DesktopArtworkSurface(track.artwork, 10.dp, Modifier.size(50.dp))
            if (hovered || isPlayingThis) LiquidGlass(Modifier.size(30.dp), CircleShape, Color.Black.copy(alpha = 0.54f), showSheen = false, contentAlignment = Alignment.Center) { Icon(if (isPlayingThis) DesktopIcons.Pause else DesktopIcons.Play, null, tint = Color.White, modifier = Modifier.size(14.dp)) }
        }
        Column(Modifier.weight(1f)) {
            SingleLineText(track.title, if (isCurrent) chrome.accent else chrome.textPrimary, 14f, FontWeight.SemiBold)
            SingleLineText("${track.artist} · ${formatDuration(track.durationMs)}", chrome.textSecondary, 12f)
        }
        if (hovered || isLiked) SmallIconAction(if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart, if (isLiked) chrome.accent else chrome.textSecondary, onToggleLike)
        if (hovered) SmallIconAction(DesktopIcons.Queue, chrome.textSecondary, onPlayNext)
    }
}

@Composable
private fun ArtworkShelfCard(title: String, subtitle: String, artwork: Artwork, onClick: () -> Unit, onQuickPlay: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    val lift by animateDpAsState(if (hovered) (-3).dp else 0.dp, tween(150), label = "shelfLift")
    Column(Modifier.width(170.dp).offset(y = lift).liquidGlass(RoundedCornerShape(18.dp), tint = if (hovered) chrome.cardElevated else chrome.cardSurface).hoverable(interaction).clickableHand(onClick = onClick).padding(11.dp)) {
        Box {
            DesktopArtworkSurface(artwork, 12.dp, Modifier.size(148.dp))
            if (hovered) LiquidGlass(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(36.dp).clip(CircleShape).clickableHand(onClick = onQuickPlay), CircleShape, Color.Black.copy(alpha = 0.56f), contentAlignment = Alignment.Center) { Icon(DesktopIcons.Play, "Play", tint = Color.White, modifier = Modifier.size(16.dp)) }
        }
        Spacer(Modifier.height(10.dp)); SingleLineText(title, chrome.textPrimary, 13.5f, FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp)); SingleLineText(subtitle, chrome.textSecondary, 11.5f)
    }
}

@Composable
private fun CollectionDetailStage(collection: DesktopCollectionView, state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    StageScrollColumn(verticalPadding = 22.dp) {
        StudioChip("← Back", selected = false, onClick = controller::closeCollection)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) {
            NowPlayingArtworkCard(collection.artwork, 168.dp, 20.dp, isPlaying = true)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StageTitle(collection.title)
                Text("${collection.subtitle} · ${collection.tracks.size} songs", color = chrome.textSecondary, fontSize = 13.5.sp)
                Spacer(Modifier.height(6.dp)); PlayShuffleRow(strings, collection.tracks, controller)
            }
        }
        IndexedTrackList(collection.tracks, state, controller)
    }
}

// --- Search Stage ---

@Composable
private fun SearchStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    StageScrollColumn {
        StageTitle(strings.navSearch)
        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardSurface).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(DesktopIcons.Search, null, tint = chrome.accent, modifier = Modifier.size(18.dp))
            GlassTextInput(state.searchQuery, controller::updateSearchQuery, strings.searchPlaceholder, Modifier.weight(1f), 14.5f, FontWeight.Medium) { controller.submitSearch(state.searchQuery) }
            if (state.searchQuery.isNotEmpty()) SmallIconAction(DesktopIcons.Close, chrome.textSecondary) { controller.updateSearchQuery("") }
        }
        ChipStrip(SearchFilter.entries, { it.label }, { state.searchFilter == it }, onSelect = controller::selectSearchFilter)

        if (state.searchQuery.isBlank()) {
            if (state.recentSearches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpaceBetweenRow { SectionHeader(strings.recentSearches); StudioChip("Clear", selected = false, onClick = controller::clearRecentSearches) }
                    ChipStrip(state.recentSearches, { it }, { false }, scrollable = true, onSelect = controller::submitSearch)
                }
            }
        } else {
            if (state.localSearchResults.tracks.isNotEmpty()) {
                StageSection("Instant library & fuzzy matches", "Ranked live with Sitara FuzzySearch", spacing = 8.dp) {
                    state.localSearchResults.tracks.take(6).forEach { StudioTrackRow(it, state, controller) }
                }
            }
            StageSection(if (state.searchLoading) "Searching ${state.resolverStatus.label}…" else "Catalogue results · ${state.searchFilter.label}", spacing = 10.dp) {
                val remote = state.remoteSearchResults; val local = state.localSearchResults
                when (state.searchFilter) {
                    SearchFilter.SONGS -> if (remote.tracks.isEmpty() && !state.searchLoading) {
                        EmptyStageHint("No song matches yet — try another phrase or paste a YouTube URL.")
                    } else {
                        remote.tracks.forEachIndexed { i, t -> StudioTrackRow(t, state, controller) { controller.playTracks(remote.tracks, i) } }
                    }
                    SearchFilter.ALBUMS -> NonEmptyOrHint((remote.albums + local.albums).distinctBy { it.id }, "No matching albums found.") { MediaShelfRow(it, { a -> a.id }, { a -> a.title }, { a -> a.artist }, { a -> a.artwork }, controller::openAlbum, spacing = 14.dp) }
                    SearchFilter.ARTISTS -> NonEmptyOrHint((remote.artists + local.artists).distinctBy { it.id }, "No matching artists found.") { ArtistList(it, { a -> state.savedArtists.any { s -> s.id == a.id } }, { a -> controller.submitSearch(a.name) }, controller::toggleSaveArtist) }
                    SearchFilter.PLAYLISTS -> NonEmptyOrHint((remote.playlists + local.playlists).distinctBy { it.id }, "No matching playlists found.") { MediaShelfRow(it, { p -> p.id }, { p -> p.title }, { p -> p.description.ifBlank { p.curator } }, { p -> p.artwork }, controller::openCuratedPlaylist, spacing = 14.dp) }
                }
            }
        }
    }
}

// --- Library & Zero-Cloud Sonic DNA Stats Stage ---

@Composable
private fun LibraryStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val tabs = listOf(
        LibrarySection.LIKED to "${strings.likedSongs} (${state.likedTracks.size})", LibrarySection.ALBUMS to "${strings.savedAlbums} (${state.savedAlbums.size})",
        LibrarySection.ARTISTS to "${strings.artists} (${state.savedArtists.size})", LibrarySection.PLAYLISTS to "${strings.yourPlaylists} (${state.userPlaylists.size})",
        LibrarySection.STATS to strings.listeningStats,
    )
    StageScrollColumn {
        SpaceBetweenRow { StageTitle(strings.navLibrary); BackupActionButtons(strings, controller) }
        ChipStrip(tabs, { it.second }, { state.librarySection == it.first }) { controller.selectLibrarySection(it.first) }
        when (state.librarySection) {
            LibrarySection.LIKED -> NonEmptyOrHint(state.likedTracks, "Heart any song to build your Liked Songs collection.") { PlayShuffleRow(strings, it, controller); IndexedTrackList(it, state, controller) }
            LibrarySection.ALBUMS -> NonEmptyOrHint(state.savedAlbums, "No saved albums yet.") { MediaShelfRow(it, { a -> a.id }, { a -> a.title }, { a -> a.artist }, { a -> a.artwork }, controller::openAlbum) }
            LibrarySection.ARTISTS -> NonEmptyOrHint(state.savedArtists, "No saved artists yet.") { ArtistList(it, { true }, { a -> controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(a.name) }, controller::toggleSaveArtist) }
            LibrarySection.PLAYLISTS -> NonEmptyOrHint(state.userPlaylists, "Create playlists from the sidebar or save your active play queue.") { list ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { pl ->
                        SpaceBetweenRow(Modifier.liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardSurface).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(14.dp)) {
                            Column { Text(pl.name, color = chrome.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text("${pl.tracks.size} songs", color = chrome.textSecondary, fontSize = 12.sp) }
                            StudioPillButton(strings.playAll, DesktopIcons.Play, primary = false) { if (pl.tracks.isNotEmpty()) controller.playTracks(pl.tracks, 0) }
                        }
                    }
                }
            }
            LibrarySection.STATS -> ListeningStatsPanel(state, controller)
        }
    }
}

@Composable
private fun ListeningStatsPanel(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val stats = state.listeningStats; val dna = state.sonicDna; val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        ChipStrip(StatsRange.entries, { it.label }, { state.statsRange == it }, onSelect = controller::selectStatsRange)
        SonicDnaHeroCard(dna, stats, state.statsRange.label) {
            scope.exportPngWithBanner(controller, "Saved Sonic DNA PNG", "DNA export failed") {
                DesktopPosterExporter.savePng(DesktopPosterExporter.renderTasteDnaPng(TasteDnaCardRequest(dna, stats, state.statsRange.label, chrome.accent.toArgb(), PosterAspect.PORTRAIT_4_5)), "sonic-dna-${dna.archetype}")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            listOf("Total plays" to stats.plays.toString(), "Listening time" to formatListening(stats.listenedMs), "Peak hour" to (stats.peakHour?.let { "%02d:00".format(it) } ?: "—")).forEach { (lbl, value) ->
                Column(Modifier.weight(1f).liquidGlass(RoundedCornerShape(18.dp), tint = chrome.cardSurface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(lbl, color = chrome.textSecondary, fontSize = 12.sp)
                    Text(value, color = chrome.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace)
                }
            }
        }
        GlassCard(cornerRadius = 18.dp, padding = 16.dp, spacing = 10.dp) {
            Text("24-hour listening activity", color = chrome.textPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(92.dp)) {
                val maxVal = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L; val slot = size.width / 24f; val barW = (slot * 0.58f).coerceAtLeast(3f)
                stats.listenedByHour.forEachIndexed { hour, ms ->
                    val h = size.height * (0.08f + (ms.toFloat() / maxVal).coerceIn(0f, 1f) * 0.92f)
                    drawRoundRect(if (ms > 0L) chrome.accent else chrome.hairline, Offset(hour * slot + (slot - barW) / 2f, size.height - h), Size(barW, h), CornerRadius(3f))
                }
            }
            SpaceBetweenRow { listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace) } }
        }
        if (stats.topSongs.isNotEmpty()) {
            SectionHeader("Top tracks")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { stats.topSongs.forEachIndexed { idx, total -> StudioTrackRow(total.track, state, controller, index = idx + 1, trailingMeta = "${total.plays} plays") } }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SonicDnaHeroCard(dna: SonicDna, stats: ListeningStats, rangeLabel: String, onExportPng: () -> Unit) {
    val chrome = LocalDesktopChrome.current
    val secondaryAura = remember(stats.topArtists, chrome.meshSecondary) { stats.topArtists.firstOrNull()?.artwork?.colors?.firstOrNull()?.let(::Color) ?: chrome.meshSecondary }
    LiquidGlass(Modifier.fillMaxWidth(), RoundedCornerShape(22.dp), tint = chrome.cardSurface, accentHighlight = chrome.accent) {
        Row(Modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(22.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(156.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f); val baseR = size.minDimension * 0.28f
                    drawCircle(Brush.radialGradient(listOf(chrome.accent.copy(alpha = 0.34f), secondaryAura.copy(alpha = 0.14f), Color.Transparent), c, size.minDimension * 0.50f), size.minDimension * 0.50f, c)
                    drawCircle(chrome.accent.copy(alpha = 0.30f), baseR * 1.12f, c, style = Stroke(1.4f))
                    drawCircle(Color.White.copy(alpha = if (chrome.isDark) 0.14f else 0.35f), baseR * 1.56f, c, style = Stroke(0.9f))
                    val maxMs = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                    stats.listenedByHour.forEachIndexed { hr, ms ->
                        val f = (ms.toFloat() / maxMs).coerceIn(0.08f, 1f); val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0
                        val r0 = baseR * 1.18f; val r1 = r0 + baseR * (0.10f + f * 0.54f)
                        drawLine(lerp(chrome.accent, secondaryAura, hr / 24f).copy(alpha = (0.30f + f * 0.68f).coerceIn(0f, 1f)), Offset(c.x + (cos(ang) * r0).toFloat(), c.y + (sin(ang) * r0).toFloat()), Offset(c.x + (cos(ang) * r1).toFloat(), c.y + (sin(ang) * r1).toFloat()), 3.2f, StrokeCap.Round)
                    }
                }
                SitaraLogoMark(Modifier.size(34.dp), chrome.textPrimary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SpaceBetweenRow {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(DesktopIcons.Dna, null, tint = chrome.accent, modifier = Modifier.size(15.dp))
                        Text("ZERO-CLOUD SONIC DNA · ${rangeLabel.uppercase(Locale.US)}", color = chrome.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
                    }
                    StudioPillButton("Export DNA Card PNG", DesktopIcons.Export, primary = true, onClick = onExportPng)
                }
                Text(dna.archetype, color = chrome.textPrimary, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Chronotype" to "${dna.chronotype} (${dna.peakHourLabel})", "Sound" to dna.soundSignature, "Diversity" to "${dna.diversityScore}/100", "Top Loyalty" to "${dna.topArtistSharePct}%").forEach { (k, v) ->
                        Row(Modifier.clip(RoundedCornerShape(10.dp)).background(chrome.subtleFill(0.08f, 0.85f)).border(0.6.dp, chrome.hairline, RoundedCornerShape(10.dp)).padding(horizontal = 10.dp, vertical = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(k, color = chrome.textMuted, fontSize = 11.sp); Text(v, color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                if (stats.topArtists.isNotEmpty()) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                        Text("TOP ARTISTS", color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                        stats.topArtists.take(3).forEachIndexed { idx, artist ->
                            Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.09f, 1f)).border(0.6.dp, chrome.hairline, PillShape).padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(artist.artwork.colors.firstOrNull()?.let(::Color) ?: chrome.accent))
                                Text("${idx + 1}. ${artist.name}", color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("${artist.plays}", color = chrome.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Playlists, Equalizer & Settings Stages ---

@Composable
private fun PlaylistsStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    var draftName by remember { mutableStateOf("") }
    val selected = state.userPlaylists.firstOrNull { it.id == state.selectedPlaylistId } ?: state.userPlaylists.firstOrNull()
    fun submitDraft() { if (draftName.isNotBlank()) { controller.createPlaylist(draftName); draftName = "" } }

    StageScrollColumn {
        StageTitle(strings.navPlaylists)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).liquidGlass(RoundedCornerShape(14.dp), tint = chrome.cardSurface).padding(horizontal = 14.dp, vertical = 10.dp)) { GlassTextInput(draftName, { draftName = it }, "Name a new playlist…", fontSize = 13.5f, onSubmit = ::submitDraft) }
            StudioPillButton(strings.createPlaylist, DesktopIcons.Add, primary = true, onClick = ::submitDraft)
            StudioPillButton(strings.saveAsPlaylist, DesktopIcons.Queue, primary = false) { controller.saveQueueAsPlaylist("Queue Mix") }
        }
        if (state.userPlaylists.isNotEmpty()) ChipStrip(state.userPlaylists, { "${it.name} (${it.tracks.size})" }, { selected?.id == it.id }, scrollable = true) { controller.selectUserPlaylist(it.id) }

        if (selected == null) {
            EmptyStageHint("No playlists created yet. Enter a name above or save your active queue.")
        } else {
            SpaceBetweenRow(Modifier.liquidGlass(RoundedCornerShape(18.dp), tint = chrome.cardSurface).padding(18.dp)) {
                Column { Text(selected.name, color = chrome.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold); Text("${selected.tracks.size} songs", color = chrome.textSecondary, fontSize = 13.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton(strings.playAll, DesktopIcons.Play, primary = true) { if (selected.tracks.isNotEmpty()) controller.playTracks(selected.tracks, 0) }
                    StudioPillButton("Delete", DesktopIcons.Delete, primary = false) { controller.deletePlaylist(selected.id) }
                }
            }
            NonEmptyOrHint(selected.tracks, "This playlist is empty — add songs from your library or current queue.") { tracks ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tracks.forEachIndexed { idx, track ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { StudioTrackRow(track, state, controller, index = idx + 1) { controller.playTracks(tracks, idx) } }
                            SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeTrackFromPlaylist(selected.id, idx) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EqualizerStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val eq = state.settings.equaliser
    val bandLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    StageScrollColumn {
        SpaceBetweenRow {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                StageTitle(strings.equalizerTitle, size = 24f)
                SingleLineText("31.25 Hz – 16 kHz · ±12 dB peaking bands · ${eq.preset?.label ?: "Custom curve"}", chrome.textSecondary, 13f)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioChip("Signal Path", state.isSignalPathOpen, onClick = controller::openSignalPath)
                StudioTogglePill(if (state.settings.pureBypass) "PURE BYPASS" else "Pure Bypass", state.settings.pureBypass, controller::togglePureBypass)
                StudioChip(strings.reset, selected = false, onClick = controller::resetEqualiser)
                StudioTogglePill(if (eq.enabled && !state.settings.pureBypass) "Active" else "Bypass", eq.enabled && !state.settings.pureBypass) {
                    if (state.settings.pureBypass) controller.setPureBypass(false) else controller.setEqualiserEnabled(!eq.enabled)
                }
            }
        }
        ChipStrip(EqualiserPreset.entries, { it.label }, { eq.enabled && eq.preset == it }, scrollable = true, onSelect = controller::selectEqualiserPreset)

        Box(Modifier.fillMaxWidth().height(148.dp).liquidGlass(RoundedCornerShape(20.dp), tint = chrome.cardSurface).padding(horizontal = 18.dp, vertical = 14.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val midY = h / 2f
                listOf(0.05f, 0.275f, 0.5f, 0.725f, 0.95f).forEachIndexed { i, f -> drawLine(if (i == 2) chrome.hairline else chrome.hairline.copy(alpha = 0.45f), Offset(0f, h * f), Offset(w, h * f), if (i == 2) 1.2f else 0.7f) }
                if (spectrum.isNotEmpty()) {
                    val slot = w / spectrum.size; val bw = (slot * 0.45f).coerceAtLeast(2f)
                    spectrum.forEachIndexed { i, e -> val bh = h * 0.42f * e.coerceIn(0.04f, 1f); drawRoundRect(chrome.accent.copy(alpha = 0.14f), Offset(i * slot + (slot - bw) / 2f, h - bh), Size(bw, bh), CornerRadius(2f)) }
                }
                val pts = eq.bandsDb.mapIndexed { i, db ->
                    val eff = if (eq.enabled) (db + eq.preampDb * 0.35f).coerceIn(-12f, 12f) else 0f
                    Offset((i.toFloat() / (EqualiserSettings.BAND_COUNT - 1)) * w, midY - (eff / 12f) * (h * 0.42f))
                }
                val curve = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) { val cx = (pts[i].x + pts[i + 1].x) / 2f; cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y) }
                }
                drawPath(Path().apply { addPath(curve); lineTo(pts.last().x, h); lineTo(pts.first().x, h); close() }, Brush.verticalGradient(listOf(chrome.accent.copy(alpha = if (eq.enabled) 0.28f else 0.08f), Color.Transparent)))
                val lineColor = if (eq.enabled) chrome.accent else chrome.textMuted
                drawPath(curve, lineColor, style = Stroke(2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                pts.forEach { drawCircle(lineColor, 4.2f, it); drawCircle(chrome.cardSurface, 1.8f, it) }
            }
        }

        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(20.dp), tint = chrome.cardSurface).padding(horizontal = 16.dp, vertical = 18.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            VerticalGainFader(strings.preamp, eq.preampDb, chrome.accent, true, controller::setEqualiserPreamp, Modifier.weight(1.1f))
            Box(Modifier.padding(horizontal = 8.dp).width(0.6.dp).height(172.dp).background(chrome.hairline))
            eq.bandsDb.forEachIndexed { idx, db -> VerticalGainFader(bandLabels[idx], db, chrome.accent, false, { controller.setEqualiserBand(idx, it) }, Modifier.weight(1f)) }
        }

        Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(20.dp), tint = chrome.cardSurface).padding(horizontal = 20.dp, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
            DspSliderItem("Stereo Soundstage", eq.spatialWidth, { controller.setEqualiserSpatialWidth((it * 20f).roundToInt() / 20f) }, Modifier.weight(1f))
            DspSliderItem("Analog Warmth", eq.bassWarmth, { controller.setEqualiserBassWarmth((it * 20f).roundToInt() / 20f) }, Modifier.weight(1f))
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            GlassCard(Modifier.weight(1.2f)) {
                SpaceBetweenRow { Text("Speed & Pitch", color = chrome.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold); if (!state.tuning.isDefault) StudioChip("Reset", false, onClick = controller::resetPlaybackTuning) }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    ChipStrip(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f), { "${it}x" }, { abs(state.tuning.speed - it) < 0.02f }, spacing = 6.dp, onSelect = controller::setPlaybackSpeed)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pitch", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    StudioChip("-1 st", false) { controller.setPitchSemitones(state.tuning.semitones - 1) }
                    Text(if (state.tuning.semitones == 0) "0 semitones" else String.format(Locale.US, "%+d semitones", state.tuning.semitones), color = chrome.textPrimary, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                    StudioChip("+1 st", false) { controller.setPitchSemitones(state.tuning.semitones + 1) }
                }
            }
            GlassCard(Modifier.weight(1f)) {
                SpaceBetweenRow {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Icon(DesktopIcons.Timer, null, tint = chrome.accent, modifier = Modifier.size(16.dp)); Text("Sleep Timer", color = chrome.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold) }
                    state.sleepTimerRemainingSeconds?.let { Text(formatCountdown(it), color = chrome.accent, fontSize = 13.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip("Off", state.sleepTimerRemainingSeconds == null, onClick = controller::cancelSleepTimer)
                    ChipStrip(listOf(15, 30, 45, 60), { "${it}m" }, { false }, spacing = 6.dp, onSelect = controller::startSleepTimer)
                }
            }
        }
    }
}

@Composable
private fun DspSliderItem(label: String, value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier) = with(LocalDesktopChrome.current) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SpaceBetweenRow { Text(label, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); Text("${(value * 100f).roundToInt()}%", color = accent, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace) }
        LiquidGlassCapsuleSlider(value, onChange, Modifier.fillMaxWidth(), darkSurface = isDark)
    }
}

@Composable
private fun VerticalGainFader(label: String, valueDb: Int, accent: Color, highlighted: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; var trackH by remember { mutableFloatStateOf(160f) }
    fun yToDb(y: Float) = (((1f - (y / trackH).coerceIn(0f, 1f)) * 24f) - 12f).roundToInt().coerceIn(-EqualiserSettings.MAX_GAIN_DB, EqualiserSettings.MAX_GAIN_DB)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(if (valueDb > 0) "+$valueDb" else valueDb.toString(), color = if (valueDb != 0) accent else chrome.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
        Box(
            Modifier.width(34.dp).height(156.dp).pointerHoverIcon(PointerIcon.Hand).onSizeChanged { trackH = it.height.coerceAtLeast(1).toFloat() }
                .pointerInput(Unit) { detectTapGestures { onChange(yToDb(it.y)) } }.pointerInput(Unit) { detectVerticalDragGestures { ch, _ -> ch.consume(); onChange(yToDb(ch.position.y)) } },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f; val top = 10f; val bottom = size.height - 10f; val midY = (top + bottom) / 2f
                val thumbY = bottom - ((valueDb + 12f) / 24f).coerceIn(0f, 1f) * (bottom - top)
                drawLine(if (chrome.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f), Offset(cx, top), Offset(cx, bottom), 4.5f, StrokeCap.Round)
                drawLine(chrome.textMuted.copy(alpha = 0.45f), Offset(cx - 8f, midY), Offset(cx + 8f, midY), 1f)
                drawLine(if (highlighted) accent.copy(alpha = 0.90f) else Color.White.copy(alpha = if (chrome.isDark) 0.86f else 0.78f), Offset(cx, midY), Offset(cx, thumbY), 4.5f, StrokeCap.Round)
                drawRoundRect(if (highlighted && valueDb != 0) accent else chrome.textPrimary, Offset(cx - 10f, thumbY - 5.5f), Size(20f, 11f), CornerRadius(5.5f))
            }
        }
        Text(label, color = if (highlighted) chrome.textPrimary else chrome.textSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SettingsStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val settings = state.settings
    val shortcuts = listOf(
        "Space" to "Play / Pause playback", "⌘K / Ctrl+K" to "Open Spotlight Command Palette", "← / →" to "Seek backward / forward 5 seconds",
        "L" to "Open Karaoke Lyrics panel", "Q" to "Open Up Next Queue panel", "E" to "Open 10-Band Studio Equalizer",
        "F" to "Toggle Full-Screen Cinema Stage", "S" to "Toggle Queue Shuffle", "R" to "Cycle Repeat (Off / All / One)",
        "M" to "Mute / Unmute audio", "Esc" to "Close Command Palette or Cinema Stage",
    )
    StageScrollColumn(spacing = 22.dp) {
        StageTitle(strings.settingsTitle)
        SettingsCard(strings.appearance) {
            SettingsRow("Theme mode", "Dark obsidian, warm daylight, or system") { ChipStrip(listOf(DarkMode.DARK to "Dark", DarkMode.LIGHT to "Light", DarkMode.SYSTEM to "System"), { it.second }, { settings.darkMode == it.first }, spacing = 6.dp) { controller.setDarkMode(it.first) } }
            SettingsToggleRow("Pure Black AMOLED", "True #000000 canvas & suppresses backdrop washes", settings.pureBlack) { controller.setPureBlack(!settings.pureBlack) }
            SettingsToggleRow("Dynamic artwork surfaces", "Subtly tint desktop chrome from the playing cover", settings.artworkColorsAcrossApp) { controller.setArtworkColorsAcrossApp(!settings.artworkColorsAcrossApp) }
            SettingsToggleRow("Reduced motion", "Snaps colour washes and panel transitions", settings.reducedMotion) { controller.setReducedMotion(!settings.reducedMotion) }
        }
        SettingsCard(strings.palettes) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Palette.entries.forEach { palette ->
                    val selected = state.activePalette == palette; val (surfaceSwatch, accentSwatch) = palettePreviewSwatch(palette, chrome.isDark)
                    Column(Modifier.width(124.dp).liquidGlass(RoundedCornerShape(16.dp), tint = if (selected) chrome.activeGlassFill else chrome.cardElevated, accentHighlight = if (selected) chrome.accent else null).clickableHand { controller.selectPalette(palette) }.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(surfaceSwatch).border(0.8.dp, chrome.hairline, CircleShape))
                            Box(Modifier.size(22.dp).clip(CircleShape).background(accentSwatch))
                        }
                        SingleLineText(palette.label, if (selected) chrome.accent else chrome.textPrimary, 12.5f, FontWeight.SemiBold)
                    }
                }
            }
        }
        SettingsCard(strings.playbackAudio) {
            SettingsRow("Streaming audio quality", "Applies to YouTube Music audio resolution") { ChipStrip(AudioQuality.entries, { it.label }, { settings.wifiQuality == it }, spacing = 6.dp, onSelect = controller::setAudioQuality) }
            SettingsToggleRow("Pure Bypass · Direct Signal Path", "Bypasses all Sitara lavfi EQ, Spatial Soundstage, Analog Warmth, and AutoMix filters", settings.pureBypass, onLabel = "PURE", onToggle = controller::togglePureBypass)
            SettingsToggleRow("Automix", "Tempo and loudness-matched transitions between tracks", settings.automix) { controller.setAutomix(!settings.automix) }
            SettingsRow("Crossfade", "${settings.crossfadeSeconds}s overlap between songs") { ChipStrip(listOf(0, 3, 6, 9, SitaraSettings.MAX_CROSSFADE_SECONDS), { if (it == 0) "Off" else "${it}s" }, { settings.crossfadeSeconds == it }, spacing = 6.dp, onSelect = controller::setCrossfadeSeconds) }
            SettingsToggleRow(strings.transliteration, "Show offline Romanized reading beneath non-Latin lyrics", state.transliterationEnabled, onToggle = controller::toggleTransliteration)
        }
        SettingsCard("${strings.language} & Backup") {
            SettingsRow(strings.language, "Updates navigation and studio labels immediately") { ChipStrip(DesktopLanguage.entries, { it.nativeLabel }, { state.language == it }, onSelect = controller::setLanguage) }
            SettingsRow("Sitara Android-compatible JSON backup", "Export or restore likes, playlists, play history, and settings") { BackupActionButtons(strings, controller) }
        }
        SettingsCard(strings.shortcuts) {
            TwoColumnGrid(shortcuts, rowSpacing = 8.dp, colSpacing = 14.dp) { (keys, desc), mod ->
                SpaceBetweenRow(mod.clip(RoundedCornerShape(12.dp)).background(chrome.subtleFill(0.07f, 0.80f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(desc, color = chrome.textSecondary, fontSize = 12.sp); KeycapBadge(keys, accentText = true, bg = chrome.cardSurface)
                }
            }
        }
    }
}

@Composable private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) = GlassCard(padding = 18.dp, spacing = 14.dp) { Text(title, color = LocalDesktopChrome.current.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold); content() }
@Composable private fun SettingsRow(title: String, subtitle: String, trailing: @Composable () -> Unit) = with(LocalDesktopChrome.current) {
    SpaceBetweenRow { Column(Modifier.weight(1f).padding(end = 16.dp)) { Text(title, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = textSecondary, fontSize = 12.sp) }; trailing() }
}
@Composable private fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, onLabel: String = "ON", onToggle: () -> Unit) = SettingsRow(title, subtitle) { StudioTogglePill(if (checked) onLabel else "OFF", checked, onToggle) }

// --- Right Collapsible Context Panel & Bottom Floating Transport Dock ---

@Composable
private fun RightContextPanel(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }

    LiquidGlass(modifier, RoundedCornerShape(20.dp), chrome.panelGlass) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopGlassSegmentedTabs(
                listOf(GlassTabItem(RightPanelTab.LYRICS, strings.lyricsTab, DesktopIcons.Lyrics), GlassTabItem(RightPanelTab.QUEUE, strings.queueTab, DesktopIcons.Queue), GlassTabItem(RightPanelTab.VISUALIZER, strings.visualizerTab, DesktopIcons.Visualizer)),
                state.rightPanelTab, controller::selectRightPanelTab,
            )
            when (state.rightPanelTab) {
                RightPanelTab.LYRICS -> {
                    val offsetMs = state.settings.lyricsOffsetMs; val stepMod = Modifier.clip(CircleShape).padding(horizontal = 7.dp, vertical = 3.dp)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        StudioChip(if (state.transliterationEnabled) "Aa On" else "Aa", state.transliterationEnabled, compact = true, onClick = controller::toggleTransliteration)
                        Row(Modifier.liquidGlass(PillShape, tint = chrome.subtleFill(0.08f, 0.72f), accentHighlight = if (offsetMs != 0L) chrome.accent else null, showSheen = false).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("−", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = stepMod.clickableHand { controller.adjustLyricsOffset(-500L) })
                            Text(formatLyricsOffset(offsetMs), color = if (offsetMs != 0L) chrome.accent else chrome.textPrimary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(PillShape).clickableHand(onClick = controller::resetLyricsOffset).padding(horizontal = 5.dp, vertical = 3.dp))
                            Text("+", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = stepMod.clickableHand { controller.adjustLyricsOffset(500L) })
                        }
                        StudioChip("Poster", state.isPosterStudioOpen, compact = true, onClick = controller::openPosterStudio)
                        if (state.lyricsMatches.size > 1) {
                            val idx = state.lyricsMatches.indexOfFirst { it.lyrics.source == state.lyrics.source }.coerceAtLeast(0)
                            val active = state.lyricsMatches[idx]; val next = state.lyricsMatches[(idx + 1) % state.lyricsMatches.size]
                            StudioChip("${active.lyrics.source ?: active.providerId} ↻", false, compact = true) { controller.selectLyricsProvider(next.providerId) }
                        }
                    }
                    KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, offsetMs, chrome.accent, state.lyricsLoading, cinemaMode = false, onSeekToLine = controller::seekToLyricLine, modifier = Modifier.weight(1f))
                }
                RightPanelTab.QUEUE -> {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StudioChip(strings.shuffle, state.queue.shuffled, compact = true, onClick = controller::shuffleUpNext)
                        StudioChip(strings.dedupe, false, compact = true, onClick = controller::dedupeQueue)
                        StudioChip(strings.saveAsPlaylist, false, compact = true) { controller.saveQueueAsPlaylist("Queue Mix") }
                        state.currentTrack?.let { cur -> StudioChip("Radio", false, compact = true) { controller.startRadio(cur) } }
                    }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        itemsIndexed(state.queue.entries, key = { _, e -> e.uid }) { idx, entry ->
                            val isCurrent = idx == state.queue.currentIndex
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (isCurrent) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.jumpToQueueIndex(idx) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                DesktopArtworkSurface(entry.track.artwork, 8.dp, Modifier.size(38.dp))
                                Column(Modifier.weight(1f)) {
                                    SingleLineText(entry.track.title, if (isCurrent) chrome.accent else chrome.textPrimary, 12.5f, if (isCurrent) FontWeight.Bold else FontWeight.Medium)
                                    SingleLineText(entry.track.artist + if (entry.fromRadio) " · Radio" else "", chrome.textSecondary, 11f)
                                }
                                if (idx > 0) SmallIconAction(DesktopIcons.ArrowUp, chrome.textMuted) { controller.moveQueueItem(idx, idx - 1) }
                                SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeFromQueue(idx) }
                            }
                        }
                    }
                }
                RightPanelTab.VISUALIZER -> {
                    Box(Modifier.fillMaxWidth().weight(1f).liquidGlass(RoundedCornerShape(20.dp), tint = if (chrome.isPureBlack) DesktopColors.PureBlack else Color(0xFF0A0B12).copy(alpha = 0.48f)), contentAlignment = Alignment.Center) {
                        OrbitalSpectrumVisualizer(spectrum, chrome.accent, chrome.stageAccent, state.isPlaying, Modifier.fillMaxSize(), showBottomBars = true)
                        state.currentTrack?.let { current ->
                            Column(Modifier.fillMaxSize()) {
                                Box(Modifier.fillMaxWidth().weight(0.68f), contentAlignment = Alignment.Center) { NowPlayingArtworkCard(current.artwork, 128.dp, 18.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), audioEnergy = avgEnergy, pausedScale = 0.92f) }
                                Spacer(Modifier.weight(0.32f))
                            }
                        }
                    }
                    Column(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(16.dp), tint = chrome.cardSurface, accentHighlight = if (state.settings.pureBypass) DesktopColors.Success else null).clickableHand(onClick = controller::openSignalPath).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        SpaceBetweenRow {
                            SingleLineText(state.currentTrack?.title ?: "Standby", chrome.textPrimary, 13f, FontWeight.Bold, Modifier.weight(1f))
                            Text(state.signalPath.compactBadge, color = if (state.settings.pureBypass) DesktopColors.Success else chrome.accent, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold)
                        }
                        val dspText = when { state.settings.pureBypass -> "Pure Bypass"; state.settings.equaliser.enabled -> "EQ ${state.settings.equaliser.preset?.label ?: "Custom"}"; else -> "EQ Flat" }
                        Text("${DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath)} · ${state.backendKind.label} · $dspText", color = chrome.textSecondary, fontSize = 11.sp, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable
private fun MixTransitionDeckPill(transition: DesktopMixTransition, onInspectSignalPath: () -> Unit) {
    val chrome = LocalDesktopChrome.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LiquidGlass(Modifier.clip(PillShape).clickableHand(onClick = onInspectSignalPath), PillShape, chrome.dockGlass, accentHighlight = chrome.accent, showSheen = false) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(DesktopIcons.Mix, null, tint = chrome.accent, modifier = Modifier.size(15.dp))
                Text("AUTOMIX · ${transition.blend.fromBpm} → ${transition.blend.toBpm} BPM · ${transition.blend.bars} BARS", color = chrome.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp)
                SingleLineText("${transition.outgoingTitle} ⇄ ${transition.incomingTitle}", chrome.textPrimary, 11.5f, FontWeight.SemiBold)
                Canvas(Modifier.width(56.dp).height(12.dp)) {
                    val p = transition.progress.coerceIn(0f, 1f); val cy = size.height / 2f
                    drawLine(chrome.textMuted.copy(alpha = 0.35f), Offset(0f, cy), Offset(size.width, cy), 3f, StrokeCap.Round)
                    drawLine(chrome.accent, Offset(0f, cy), Offset(size.width * p, cy), 3.5f, StrokeCap.Round)
                    drawCircle(Color.White, 3.5f, Offset(size.width * p, cy))
                }
            }
        }
    }
}

@Composable
private fun BottomTransportDock(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val track = state.currentTrack; val pure = state.settings.pureBypass
    val signalColor = if (pure) DesktopColors.Success else chrome.accent

    LiquidGlass(modifier.height(86.dp), RoundedCornerShape(24.dp), tint = chrome.dockGlass) {
        Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.weight(0.25f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (track != null) {
                    NowPlayingArtworkCard(track.artwork, 52.dp, 12.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), pausedScale = 0.92f)
                } else {
                    LiquidGlass(Modifier.size(52.dp), RoundedCornerShape(12.dp), chrome.activeGlassFill, showSheen = false, contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(22.dp), chrome.accent) }
                }
                Column(Modifier.weight(1f)) {
                    SingleLineText(track?.title ?: "Sitara Desktop", chrome.textPrimary, 14f, FontWeight.Bold, Modifier.clickableHand(track != null, controller::toggleCinemaStage))
                    SingleLineText(track?.artist ?: "Select any track to listen", chrome.textSecondary, 12f)
                }
                track?.let { t ->
                    val liked = t.id in state.likedTrackIds
                    BorderlessTransportButton(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { controller.toggleLike(t) }, tint = if (liked) chrome.accent else chrome.textSecondary, iconSize = 17.dp, touchSize = 34.dp)
                }
            }
            Column(Modifier.weight(0.39f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                TransportCluster(state, controller, if (chrome.isDark) Color.White else chrome.textPrimary, chrome.textSecondary, chrome.accent, 18.dp, 16.dp, 34.dp, 21.dp, 38.dp, 28.dp, 44.dp)
                ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, chrome.isDark, chrome.textMuted, 10.5f, 10.dp)
            }
            Row(Modifier.weight(0.36f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                Row(Modifier.padding(end = 8.dp).liquidGlass(PillShape, tint = chrome.activeGlassFill, accentHighlight = signalColor, showSheen = false).clickableHand(onClick = controller::openSignalPath).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(signalColor))
                    Text(DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath), color = chrome.textPrimary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                state.sleepTimerRemainingSeconds?.let { rem ->
                    Box(Modifier.padding(end = 6.dp).clip(PillShape).background(chrome.accentSoft).clickableHand(onClick = controller::cancelSleepTimer).padding(horizontal = 8.dp, vertical = 3.dp)) {
                        Text(formatCountdown(rem), color = chrome.accent, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                }
                BorderlessTransportButton(DesktopIcons.Equaliser, "Equalizer", { controller.navigate(DesktopDestination.EQUALIZER) }, tint = if ((state.settings.equaliser.enabled && !pure) || state.destination == DesktopDestination.EQUALIZER) chrome.accent else chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp)
                Spacer(Modifier.width(2.dp))
                BorderlessTransportButton(DesktopIcons.PanelRight, "Toggle Context Panel", controller::toggleRightPanel, tint = if (state.isRightPanelOpen) chrome.accent else chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp)
                Spacer(Modifier.width(3.dp))
                BorderlessTransportButton(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, "Mute", controller::toggleMute, tint = chrome.textSecondary, iconSize = 16.dp, touchSize = 30.dp)
                Spacer(Modifier.width(3.dp))
                LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(74.dp), chrome.isDark, 4.dp, 6.5.dp)
                Spacer(Modifier.width(8.dp))
                LiquidGlass(Modifier.size(34.dp).clip(CircleShape).clickableHand(onClick = controller::toggleCinemaStage), CircleShape, chrome.activeGlassFill, showSheen = false, contentAlignment = Alignment.Center) { Icon(DesktopIcons.Fullscreen, "Full-Screen Cinema Stage", tint = chrome.textPrimary, modifier = Modifier.size(15.dp)) }
            }
        }
    }
}

// --- Local Stage Helpers & Native File Picker ---

@Composable private fun StageScrollColumn(spacing: Dp = 20.dp, verticalPadding: Dp = 24.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = verticalPadding), verticalArrangement = Arrangement.spacedBy(spacing), content = content)
@Composable private fun StageSection(title: String, subtitle: String? = null, spacing: Dp = 12.dp, content: @Composable ColumnScope.() -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(spacing)) { SectionHeader(title, subtitle); content() }
@Composable private fun <T> NonEmptyOrHint(items: List<T>, emptyHint: String, content: @Composable (List<T>) -> Unit) = if (items.isEmpty()) EmptyStageHint(emptyHint) else content(items)
@Composable private fun StageTitle(text: String, size: Float = 28f, letterSpacing: Float = -0.6f) = Text(text, color = LocalDesktopChrome.current.textPrimary, fontSize = size.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = letterSpacing.sp)
@Composable private fun PlayShuffleRow(strings: DesktopStrings, tracks: List<Track>, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    StudioPillButton(strings.playAll, DesktopIcons.Play, primary = true) { controller.playTracks(tracks, 0) }
    StudioPillButton(strings.shuffle, DesktopIcons.Shuffle, primary = false) { controller.playTracks(tracks.shuffled(), 0) }
}
@Composable private fun IndexedTrackList(tracks: List<Track>, state: DesktopUiState, controller: DesktopController) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    tracks.forEachIndexed { idx, track -> StudioTrackRow(track, state, controller, index = idx + 1) { controller.playTracks(tracks, idx) } }
}
@Composable private fun <T> MediaShelfRow(items: List<T>, key: (T) -> Any, title: (T) -> String, subtitle: (T) -> String, artwork: (T) -> Artwork, onOpen: (T) -> Unit, onQuickPlay: (T) -> Unit = onOpen, spacing: Dp = 16.dp) =
    LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) { items(items, key = key) { item -> ArtworkShelfCard(title(item), subtitle(item), artwork(item), { onOpen(item) }, { onQuickPlay(item) }) } }
@Composable private fun BackupActionButtons(strings: DesktopStrings, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    StudioPillButton(strings.backupExport, DesktopIcons.Export, primary = false) { pickBackupFile(save = true) { controller.exportBackup(it) } }
    StudioPillButton(strings.backupImport, DesktopIcons.Import, primary = false) { pickBackupFile(save = false) { controller.importBackup(it) } }
}

@Composable
private fun ArtistList(artists: List<Artist>, isSaved: (Artist) -> Boolean, onSearch: (Artist) -> Unit, onToggleSave: (Artist) -> Unit) = with(LocalDesktopChrome.current) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        artists.forEach { artist ->
            val saved = isSaved(artist)
            Row(Modifier.fillMaxWidth().liquidGlass(RoundedCornerShape(16.dp), tint = cardSurface).clickableHand { onSearch(artist) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                DesktopArtworkSurface(artist.artwork, 24.dp, Modifier.size(44.dp))
                Text(artist.name, color = textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                StudioChip(if (saved) "Following" else "Follow", saved) { onToggleSave(artist) }
            }
        }
    }
}

@Composable
private fun StudioTrackRow(track: Track, state: DesktopUiState, controller: DesktopController, index: Int? = null, trailingMeta: String? = null, onPlay: () -> Unit = { controller.playTrack(track) }) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    val isCurrent = state.currentTrack?.id == track.id; val isPlaying = state.isPlaying && isCurrent; val isLiked = track.id in state.likedTrackIds
    val rowBg = when { isCurrent -> chrome.activeGlassFill; hovered -> chrome.subtleFill(); else -> Color.Transparent }

    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(rowBg).hoverable(interaction).clickableHand(onClick = onPlay).padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index != null) Text(index.toString(), color = if (isCurrent) chrome.accent else chrome.textMuted, fontSize = 12.sp, fontFamily = FontFamily.Monospace, modifier = Modifier.width(22.dp))
        DesktopArtworkSurface(track.artwork, 8.dp, Modifier.size(42.dp))
        Column(Modifier.weight(1f)) {
            SingleLineText(track.title, if (isCurrent) chrome.accent else chrome.textPrimary, 14f, FontWeight.SemiBold)
            SingleLineText(listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · "), chrome.textSecondary, 12f)
        }
        if (hovered) {
            SmallIconAction(DesktopIcons.Radio, chrome.textSecondary) { controller.startRadio(track) }
            SmallIconAction(DesktopIcons.Add, chrome.textSecondary) { controller.addToQueue(track) }
            SmallIconAction(DesktopIcons.Queue, chrome.textSecondary) { controller.playNext(track) }
        }
        SmallIconAction(if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart, if (isLiked) chrome.accent else chrome.textMuted) { controller.toggleLike(track) }
        Text(trailingMeta ?: if (isPlaying) "NOW" else formatDuration(track.durationMs), color = if (isPlaying) chrome.accent else chrome.textMuted, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium)
    }
}

/** Opens a native OS file picker on the Swing EDT for exporting/importing Sitara JSON backups. */
private fun pickBackupFile(save: Boolean, onSelected: (NioPath) -> Unit) = SwingUtilities.invokeLater {
    val chooser = JFileChooser().apply {
        dialogTitle = if (save) "Export Sitara JSON Backup" else "Import Sitara JSON Backup"
        fileFilter = FileNameExtensionFilter("Sitara JSON Backup (*.json)", "json")
        if (save) selectedFile = File("sitara-backup.json")
    }
    if ((if (save) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)) == JFileChooser.APPROVE_OPTION) {
        val file = chooser.selectedFile
        onSelected((if (save && !file.name.endsWith(".json", ignoreCase = true)) File("${file.path}.json") else file).toPath())
    }
}
