package app.sitara.music.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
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
    val state by controller.state.collectAsState()
    val spectrum by controller.spectrum.collectAsState()
    val avgEnergy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }
    SitaraDesktopTheme(state.settings, state.currentTrack?.artwork, state.language) {
        val chrome = LocalDesktopChrome.current
        val rm = LocalDesktopReducedMotion.current
        val slideOffsetPx = with(LocalDensity.current) { 8.dp.roundToPx() }
        Box(Modifier.fillMaxSize().background(chrome.canvasBg)) {
            AtmosphericArtworkMesh(state.currentTrack?.artwork, state.isPlaying, state.settings.reducedMotion, Modifier.fillMaxSize(), intensity = (chrome.ambientIntensity * 0.65f).coerceAtLeast(0.35f), audioEnergy = avgEnergy)
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    LeftGlassSidebar(state, controller, Modifier.width(236.dp).fillMaxHeight())
                    VerticalHairline()
                    Box(Modifier.weight(1f).fillMaxHeight().background(chrome.stageBg)) {
                        AnimatedContent(
                            targetState = state.destination to state.openCollection?.title,
                            transitionSpec = {
                                val spec = studioTween<Float>(rm, 180)
                                (fadeIn(spec) + slideInVertically(studioTween(rm, 180)) { slideOffsetPx }) togetherWith fadeOut(spec)
                            },
                            label = "stageRoute",
                        ) { (dest, _) ->
                            val open = state.openCollection
                            when {
                                open != null -> CollectionDetailStage(open, state, controller)
                                dest == DesktopDestination.HOME -> HomeStage(state, controller)
                                dest == DesktopDestination.SEARCH -> SearchStage(state, controller)
                                dest == DesktopDestination.LIBRARY -> LibraryStage(state, controller)
                                dest == DesktopDestination.PLAYLISTS -> PlaylistsStage(state, controller)
                                dest == DesktopDestination.EQUALIZER -> EqualizerStage(state, spectrum, controller)
                                else -> SettingsStage(state, controller)
                            }
                        }
                    }
                    val showRight = state.isRightPanelOpen && state.destination != DesktopDestination.EQUALIZER && state.destination != DesktopDestination.SETTINGS && !state.isTvModeOpen
                    SlideRightPanelVisibility(showRight) {
                        Row(Modifier.fillMaxHeight()) {
                            VerticalHairline()
                            RightContextPanel(state, spectrum, controller, Modifier.width(340.dp).fillMaxHeight())
                        }
                    }
                }
                HairlineDivider()
                BottomTransportDock(state, controller, Modifier.fillMaxWidth())
            }
            FadeVisibility(state.statusBanner != null, 160, 160, Modifier.align(Alignment.TopCenter).padding(top = 18.dp)) {
                state.statusBanner?.let { b ->
                    Row(Modifier.clip(PillShape).background(chrome.cardElevated).border(1.dp, chrome.structuralHairline, PillShape).clickableHand(onClick = controller::dismissBanner).padding(horizontal = 18.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SitaraLogoMark(Modifier.size(14.dp), chrome.textPrimary)
                        Text(b, color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            FullScreenCinemaStage(state, spectrum, controller, autoHideCinemaHud)
            DesktopTvModeStage(state, spectrum, controller)
            PhotonSignalPathModal(state, controller)
            LyricsPosterStudioModal(state, controller)
            CommandPaletteOverlay(state, controller)
        }
    }
}

@Composable
private fun LeftGlassSidebar(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    var creating by remember { mutableStateOf(false) }; var draft by remember { mutableStateOf("") }
    fun commit() { if (draft.isNotBlank()) { controller.createPlaylist(draft); draft = "" }; creating = false }
    Column(modifier.background(chrome.sidebarGlass).padding(horizontal = 14.dp, vertical = 18.dp)) {
        Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SitaraLogoMark(Modifier.size(22.dp), chrome.textPrimary)
            Text("Sitara", color = chrome.textPrimary, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
        }
        Spacer(Modifier.height(14.dp))
        val (sInt, sHov) = rememberHoverState()
        Row(
            Modifier.fillMaxWidth().studioSurface(10.dp, if (sHov) chrome.activeGlassFill else chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline)
                .hoverable(sInt).clickableHand(onClick = controller::openCommandPalette).padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            Icon(DesktopIcons.Search, null, tint = chrome.textSecondary, modifier = Modifier.size(14.dp))
            SingleLineText(strings.commandTrigger, chrome.textSecondary, 12.5f, FontWeight.Medium)
        }
        Spacer(Modifier.height(14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(
                Triple(DesktopDestination.HOME, strings.navHome, DesktopIcons.Home),
                Triple(DesktopDestination.LIBRARY, strings.navLibrary, DesktopIcons.Library),
                Triple(DesktopDestination.PLAYLISTS, strings.navPlaylists, DesktopIcons.Playlists),
                Triple(DesktopDestination.EQUALIZER, strings.navEqualizer, DesktopIcons.Equaliser),
                Triple(DesktopDestination.SETTINGS, strings.navSettings, DesktopIcons.Settings),
            ).forEach { (dest, label, icon) ->
                val badge = if (dest == DesktopDestination.EQUALIZER && state.settings.equaliser.enabled && !state.settings.pureBypass) strings.onLabel else null
                val navActive = state.destination == dest && state.openCollection == null && (dest != DesktopDestination.LIBRARY || state.librarySection !in setOf(LibrarySection.LIKED, LibrarySection.ALBUMS, LibrarySection.STATS))
                SidebarRow(label, icon, navActive, badge) { controller.navigate(dest) }
            }
        }
        Spacer(Modifier.height(14.dp)); HairlineDivider(); Spacer(Modifier.height(12.dp))
        OverlineLabel(strings.quickAccess, Modifier.padding(horizontal = 8.dp)); Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            val isLib = state.destination == DesktopDestination.LIBRARY
            listOf(
                Triple(strings.quickLiked, DesktopIcons.Heart, state.likedTracks.size.takeIf { it > 0 }?.toString()) to ((isLib && state.librarySection == LibrarySection.LIKED) to { controller.navigate(DesktopDestination.LIBRARY); controller.selectLibrarySection(LibrarySection.LIKED) }),
                Triple(strings.quickLocal, DesktopIcons.Library, state.savedAlbums.size.takeIf { it > 0 }?.toString()) to ((isLib && state.librarySection == LibrarySection.ALBUMS) to { controller.navigate(DesktopDestination.LIBRARY); controller.selectLibrarySection(LibrarySection.ALBUMS) }),
                Triple(strings.quickStats, DesktopIcons.Dna, null) to ((isLib && state.librarySection == LibrarySection.STATS) to { controller.navigate(DesktopDestination.LIBRARY); controller.selectLibrarySection(LibrarySection.STATS) }),
                Triple(strings.quickTvMode, DesktopIcons.Tv, "F11") to (state.isTvModeOpen to controller::toggleTvMode),
            ).forEach { (meta, act) -> SidebarRow(meta.first, meta.second, act.first, meta.third, compact = true, onClick = act.second) }
        }
        Spacer(Modifier.height(14.dp)); HairlineDivider(); Spacer(Modifier.height(12.dp))
        SpaceBetweenRow(Modifier.padding(horizontal = 8.dp)) {
            OverlineLabel(strings.yourPlaylists)
            Box(Modifier.size(22.dp).clip(CircleShape).background(chrome.subtleFill(0.07f, 0.7f)).clickableHand { creating = !creating }, contentAlignment = Alignment.Center) {
                Icon(DesktopIcons.Add, strings.createPlaylist, tint = chrome.textSecondary, modifier = Modifier.size(13.dp))
            }
        }
        if (creating) {
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().studioSurface(8.dp, chrome.subtleFill(0.07f, 0.75f)).padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassTextInput(draft, { draft = it }, strings.playlistNameHint, Modifier.weight(1f), 12f, onSubmit = { if (draft.isNotBlank()) commit() })
                Icon(DesktopIcons.Check, strings.savePlaylist, tint = chrome.textPrimary, modifier = Modifier.size(16.dp).clickableHand(onClick = ::commit))
            }
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (state.userPlaylists.isEmpty()) {
                item { Text(strings.emptySidebarPlaylists, color = chrome.textMuted, fontSize = 11.5.sp, lineHeight = 16.sp, modifier = Modifier.padding(8.dp)) }
            } else {
                items(state.userPlaylists, key = { it.id }) { pl ->
                    val act = state.destination == DesktopDestination.PLAYLISTS && state.selectedPlaylistId == pl.id
                    SpaceBetweenRow(Modifier.clip(RoundedCornerShape(8.dp)).background(if (act) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        SingleLineText(pl.name, if (act) chrome.textPrimary else chrome.textSecondary, 12.5f, if (act) FontWeight.SemiBold else FontWeight.Medium, Modifier.weight(1f))
                        Text(pl.tracks.size.toString(), color = chrome.textMuted, fontSize = 11.sp, style = TabularNumStyle)
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp)); HairlineDivider(); Spacer(Modifier.height(10.dp))
        val dotColor = when (state.resolverStatus) { ResolverStatus.LIVE_YOUTUBE -> chrome.pureColor; ResolverStatus.CONNECTING -> chrome.signalGold; ResolverStatus.OFFLINE_DEMO -> DesktopColors.SlateNeutral }
        Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                SingleLineText(strings.resolverLabel(state.resolverStatus), chrome.textSecondary, 11f, FontWeight.Medium)
            }
            Text(strings.backendLabel(state.backendKind), color = chrome.textMuted, fontSize = 10.5.sp)
        }
    }
}

@Composable
private fun SidebarRow(label: String, icon: ImageVector, selected: Boolean, badge: String?, compact: Boolean = false, onClick: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(if (compact) 8.dp else 9.dp))
            .background(when { selected -> chrome.activeGlassFill; hovered -> chrome.subtleFill(0.05f, 0.50f); else -> Color.Transparent })
            .hoverable(interaction).clickableHand(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icon, label, tint = if (selected) {
            chrome.textPrimary
        } else if (compact) {
            chrome.textMuted
        } else {
            chrome.textSecondary
        }, modifier = Modifier.size(if (compact) 14.dp else 17.dp))
        Text(label, color = if (selected) chrome.textPrimary else chrome.textSecondary, fontSize = (if (compact) 12.5f else 13.5f).sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, modifier = Modifier.weight(1f))
        badge?.let { Text(it, color = if (selected && !compact) chrome.signalGold else chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = if (compact) FontWeight.Normal else FontWeight.Bold, style = TabularNumStyle) }
    }
}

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
    val items = remember(state.homePage) { state.homePage.shelves.flatMap { it.items } }
    val quick = remember(items, state.catalogTracks) { (items.mapNotNull { (it as? HomeItem.Song)?.track } + state.catalogTracks).distinctBy { it.id }.take(8) }
    val albums = remember(items, state.catalogAlbums) { (items.mapNotNull { (it as? HomeItem.AlbumCard)?.album } + state.catalogAlbums).distinctBy { it.id } }
    val playlists = remember(items, state.catalogPlaylists) { (items.mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist } + state.catalogPlaylists).distinctBy { it.id } }
    val recent = remember(state.playHistory) { state.playHistory.asReversed().map { it.track }.distinctBy { it.id }.take(6) }
    StageScrollColumn(spacing = 24.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SpaceBetweenRow {
                Column {
                    StageTitle(greeting, 28f, -0.7f)
                    Text(if (state.homeLoading) strings.syncingShelves else "${state.catalogTracks.size} ${strings.tracksReadySuffix} · ${strings.resolverLabel(state.resolverStatus)}", color = chrome.textSecondary, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (quick.isNotEmpty()) StudioPillButton(strings.playAll, DesktopIcons.Play, true) { controller.playTracks(quick, 0) }
                }
            }
            if (state.homePage.chips.isNotEmpty()) ChipStrip(state.homePage.chips, { it.title }, { state.selectedMoodChip?.params == it.params }, scrollable = true, onSelect = controller::selectMoodChip)
        }
        (state.currentTrack ?: quick.firstOrNull())?.let { HeroSpotlightCard(it, state, controller) }
        if (quick.isNotEmpty()) StageSection(strings.quickPicks, strings.quickPicksSub, 10.dp) { TwoColumnGrid(quick, 6.dp, 12.dp) { t, mod -> StudioTrackRow(t, state, controller, compactQuick = true, modifier = mod) { controller.playTracks(quick, quick.indexOf(t)) } } }
        if (albums.isNotEmpty()) PagedMediaShelf(strings.featuredAlbums, albums, { it.id }, { it.title }, { listOfNotNull(it.artist, it.year?.toString()).joinToString(" · ") }, { it.artwork }, controller::openAlbum) { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openAlbum(it) }
        if (playlists.isNotEmpty()) PagedMediaShelf(strings.curatedPlaylists, playlists, { it.id }, { it.title }, { it.description.ifBlank { it.curator.ifBlank { "${it.tracks.size} songs" } } }, { it.artwork }, controller::openCuratedPlaylist) { if (it.tracks.isNotEmpty()) controller.playTracks(it.tracks, 0) else controller.openCuratedPlaylist(it) }
        val moods = state.moodSections.flatMap { it.moods }.take(8)
        if (moods.isNotEmpty()) {
            StageSection(strings.moods) {
                HorizontalScrollRow(10.dp) {
                    moods.forEach { m ->
                        Row(Modifier.studioSurface(10.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).clickableHand { controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(m.title) }.padding(end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.width(4.dp).height(38.dp).background(Color(m.colorArgb))); Spacer(Modifier.width(12.dp))
                            Text(m.title, color = chrome.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) StageSection(strings.recentlyPlayed, spacing = 8.dp) { recent.forEach { StudioTrackRow(it, state, controller) } }
    }
}

@Composable
private fun HeroSpotlightCard(track: Track, state: DesktopUiState, controller: DesktopController) {
    val strings = LocalDesktopStrings.current; val chrome = LocalDesktopChrome.current
    val fallbackIdx = remember(track.artwork.imageUrl, track.id) { DesktopArtworkCache.fnvIndex(track.artwork.imageUrl ?: track.id) }
    val heroBitmap = rememberArtworkBitmap(track.artwork.imageUrl, fallbackIdx)
    val isCurrent = state.currentTrack?.id == track.id; val isActivelyPlaying = state.isPlaying && isCurrent
    Box(Modifier.fillMaxWidth().height(210.dp).studioSurface(16.dp, DesktopColors.GlassSurface, chrome.structuralHairline)) {
        if (heroBitmap != null) Image(heroBitmap, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color(0xFF0E0F12).copy(alpha = 0.94f), 0.52f to Color(0xFF0E0F12).copy(alpha = 0.80f), 1f to Color(0xFF0E0F12).copy(alpha = 0.25f))))
        Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            NowPlayingArtworkCard(track.artwork, 134.dp, 12.dp, isActivelyPlaying, pausedScale = 0.97f, coverSeed = track.id)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(if (isActivelyPlaying) strings.heroNowPlaying else strings.heroFeaturedTrack, color = if (isActivelyPlaying) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.72f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                SingleLineText(track.title, Color.White, 25f, FontWeight.ExtraBold)
                SingleLineText(listOf(track.artist, track.album, formatDuration(track.durationMs)).filter(String::isNotBlank).joinToString(" · "), Color.White.copy(alpha = 0.74f), 13.5f, FontWeight.Medium)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    StudioPill(if (isActivelyPlaying) strings.actionPause else strings.actionPlay, true, forceDark = true, icon = if (isActivelyPlaying) DesktopIcons.Pause else DesktopIcons.Play) { if (isCurrent) controller.togglePlayPause() else controller.playTrack(track) }
                    StudioPill(strings.actionCinema, false, forceDark = true, icon = DesktopIcons.Fullscreen) { controller.setCinemaStageOpen(true) }
                }
            }
        }
    }
}

@Composable
private fun <T> PagedMediaShelf(title: String, items: List<T>, key: (T) -> Any, titleOf: (T) -> String, subtitleOf: (T) -> String, artworkOf: (T) -> Artwork, onOpen: (T) -> Unit, onQuickPlay: (T) -> Unit) {
    val chrome = LocalDesktopChrome.current; val listState = rememberLazyListState(); val scope = rememberCoroutineScope()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SpaceBetweenRow {
            SectionHeader(title)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                SmallIconAction(DesktopIcons.Previous, chrome.textSecondary) { scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex - 2).coerceAtLeast(0)) } }
                SmallIconAction(DesktopIcons.Next, chrome.textSecondary) { scope.launch { listState.animateScrollToItem((listState.firstVisibleItemIndex + 2).coerceAtMost((items.size - 1).coerceAtLeast(0))) } }
            }
        }
        LazyRow(state = listState, modifier = Modifier.fillMaxWidth().edgeFade(false, 0f, 0.88f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(items, key = key) { item -> ArtworkShelfCard(titleOf(item), subtitleOf(item), artworkOf(item), key(item).toString(), { onOpen(item) }, { onQuickPlay(item) }) }
        }
    }
}

@Composable
private fun ArtworkShelfCard(title: String, subtitle: String, artwork: Artwork, seedHint: String? = null, onClick: () -> Unit, onQuickPlay: () -> Unit) {
    val chrome = LocalDesktopChrome.current; val rm = LocalDesktopReducedMotion.current; val (interaction, hovered) = rememberHoverState()
    val lift by animateDpAsState(if (hovered) (-2).dp else 0.dp, studioTween(rm, 150), label = "shelfLift")
    Column(Modifier.width(156.dp).offset(y = lift).hoverable(interaction).clickableHand(onClick = onClick)) {
        Box {
            DesktopArtworkSurface(artwork, 12.dp, Modifier.size(156.dp), coverSeed = seedHint, showBorder = true)
            if (hovered) {
                Box(Modifier.align(Alignment.BottomEnd).padding(8.dp).size(34.dp).clip(CircleShape).background(DesktopColors.IvoryPrimary).clickableHand(onClick = onQuickPlay), contentAlignment = Alignment.Center) {
                    Icon(DesktopIcons.Play, "Play", tint = DesktopColors.Obsidian, modifier = Modifier.size(15.dp))
                }
            }
        }
        Spacer(Modifier.height(9.dp)); SingleLineText(title, chrome.textPrimary, 13.5f, FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp)); SingleLineText(subtitle, chrome.textSecondary, 11.5f)
    }
}

@Composable
private fun CollectionDetailStage(col: DesktopCollectionView, state: DesktopUiState, controller: DesktopController) = StageScrollColumn(verticalPadding = 22.dp) {
    StudioChip("← Back", false, onClick = controller::closeCollection)
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.Bottom) {
        NowPlayingArtworkCard(col.artwork, 168.dp, 16.dp, true, coverSeed = col.title)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            StageTitle(col.title)
            Text("${col.subtitle} · ${col.tracks.size} songs", color = LocalDesktopChrome.current.textSecondary, fontSize = 13.5.sp)
            Spacer(Modifier.height(6.dp)); PlayShuffleRow(LocalDesktopStrings.current, col.tracks, controller)
        }
    }
    IndexedTrackList(col.tracks, state, controller)
}

@Composable
private fun SearchStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    StageScrollColumn {
        StageTitle(strings.navSearch)
        Row(Modifier.fillMaxWidth().studioSurface(12.dp, chrome.cardSurface, chrome.structuralHairline).padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(DesktopIcons.Search, null, tint = chrome.textPrimary, modifier = Modifier.size(18.dp))
            GlassTextInput(state.searchQuery, controller::updateSearchQuery, strings.searchPlaceholder, Modifier.weight(1f), 14.5f, FontWeight.Medium) { controller.submitSearch(state.searchQuery) }
            if (state.searchQuery.isNotEmpty()) SmallIconAction(DesktopIcons.Close, chrome.textSecondary) { controller.updateSearchQuery("") }
        }
        ChipStrip(SearchFilter.entries, { it.label }, { state.searchFilter == it }, onSelect = controller::selectSearchFilter)
        if (state.searchQuery.isBlank()) {
            if (state.recentSearches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SpaceBetweenRow { SectionHeader(strings.recentSearches); StudioChip("Clear", false, onClick = controller::clearRecentSearches) }
                    ChipStrip(state.recentSearches, { it }, { false }, scrollable = true, onSelect = controller::submitSearch)
                }
            }
        } else {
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
        SpaceBetweenRow { StageTitle(strings.navLibrary); BackupActionButtons(strings, controller) }
        ChipStrip(tabs, { it.second }, { state.librarySection == it.first }) { controller.selectLibrarySection(it.first) }
        when (state.librarySection) {
            LibrarySection.LIKED -> NonEmptyOrHint(state.likedTracks, "Heart any song to build your Liked Songs collection.") { PlayShuffleRow(strings, it, controller); IndexedTrackList(it, state, controller) }
            LibrarySection.ALBUMS -> NonEmptyOrHint(state.savedAlbums, "No saved albums yet.") { MediaShelfRow(it, { a -> a.id }, { a -> a.title }, { a -> a.artist }, { a -> a.artwork }, controller::openAlbum) }
            LibrarySection.ARTISTS -> NonEmptyOrHint(state.savedArtists, "No saved artists yet.") { ArtistList(it, { true }, { a -> controller.navigate(DesktopDestination.SEARCH); controller.submitSearch(a.name) }, controller::toggleSaveArtist) }
            LibrarySection.PLAYLISTS -> NonEmptyOrHint(state.userPlaylists, "Create playlists from the sidebar or save your active queue.") { list ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.forEach { pl ->
                        SpaceBetweenRow(Modifier.studioSurface(12.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).clickableHand { controller.selectUserPlaylist(pl.id) }.padding(14.dp)) {
                            Column { Text(pl.name, color = chrome.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text("${pl.tracks.size} songs", color = chrome.textSecondary, fontSize = 12.sp) }
                            StudioPillButton(strings.playAll, DesktopIcons.Play, false) { if (pl.tracks.isNotEmpty()) controller.playTracks(pl.tracks, 0) }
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
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ChipStrip(StatsRange.entries, { it.label }, { state.statsRange == it }, onSelect = controller::selectStatsRange)
        SonicDnaHeroCard(dna, stats, state.statsRange.label) {
            scope.exportPngWithBanner(controller, "Saved Sonic DNA PNG", "DNA export failed") {
                DesktopPosterExporter.savePng(DesktopPosterExporter.renderTasteDnaPng(TasteDnaCardRequest(dna, stats, state.statsRange.label, chrome.signalGold.toArgb(), PosterAspect.PORTRAIT_4_5)), "sonic-dna-${dna.archetype}")
            }
        }
        HairlineDivider()
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            val metrics = listOf("Total plays" to stats.plays.toString(), "Listening time" to formatListening(stats.listenedMs), "Peak hour" to (stats.peakHour?.let { "%02d:00".format(it) } ?: "—"))
            metrics.forEachIndexed { idx, (lbl, v) ->
                Column(Modifier.weight(1f).padding(horizontal = if (idx == 0) 0.dp else 16.dp, vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(lbl, color = chrome.textSecondary, fontSize = 11.5.sp)
                    Text(v, color = chrome.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                }
                if (idx < metrics.lastIndex) VerticalHairline()
            }
        }
        HairlineDivider()
        Column(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("24-hour listening activity", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Canvas(Modifier.fillMaxWidth().height(58.dp)) {
                val maxV = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L; val slot = size.width / 24f; val bw = (slot * 0.54f).coerceAtLeast(3f); val peakHr = stats.peakHour
                stats.listenedByHour.forEachIndexed { hr, ms ->
                    val h = size.height * (0.08f + (ms.toFloat() / maxV).coerceIn(0f, 1f) * 0.92f)
                    val barCol = when { ms <= 0L -> chrome.structuralHairline; hr == peakHr -> chrome.signalGold; else -> chrome.primaryControl.copy(alpha = 0.72f) }
                    drawRoundRect(barCol, Offset(hr * slot + (slot - bw) / 2f, size.height - h), Size(bw, h), CornerRadius(5f))
                }
            }
            SpaceBetweenRow { listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { Text(it, color = chrome.textMuted, fontSize = 10.5.sp, style = TabularNumStyle) } }
        }
        HairlineDivider()
        if (stats.topSongs.isNotEmpty()) { SectionHeader("Top tracks"); Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { stats.topSongs.forEachIndexed { idx, t -> StudioTrackRow(t.track, state, controller, idx + 1, "${t.plays} plays") } } }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SonicDnaHeroCard(dna: SonicDna, stats: ListeningStats, rangeLabel: String, onExportPng: () -> Unit) {
    val chrome = LocalDesktopChrome.current
    GlassCard(cornerRadius = 16.dp, padding = 14.dp, spacing = 0.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2f, size.height / 2f); val baseR = size.minDimension * 0.25f; val maxMs = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                    drawCircle(chrome.structuralHairline, baseR * 1.12f, c, style = Stroke(1.2f)); drawCircle(chrome.structuralHairline, baseR * 1.56f, c, style = Stroke(0.9f))
                    val poly = Path(); val peakHr = stats.peakHour
                    stats.listenedByHour.forEachIndexed { hr, ms ->
                        val f = (ms.toFloat() / maxMs).coerceIn(0.14f, 1f); val ang = (hr / 24.0) * 2.0 * PI - PI / 2.0; val r0 = baseR * 1.16f; val r1 = r0 + baseR * (0.14f + f * 0.62f)
                        val p0 = Offset(c.x + (cos(ang) * r0).toFloat(), c.y + (sin(ang) * r0).toFloat()); val p1 = Offset(c.x + (cos(ang) * r1).toFloat(), c.y + (sin(ang) * r1).toFloat())
                        if (hr == 0) poly.moveTo(p1.x, p1.y) else poly.lineTo(p1.x, p1.y)
                        drawLine(if (hr == peakHr) chrome.signalGold else chrome.primaryControl.copy(alpha = (0.28f + f * 0.56f).coerceIn(0f, 1f)), p0, p1, 3.2f, StrokeCap.Round)
                    }
                    poly.close(); drawPath(poly, chrome.primaryControl.copy(alpha = 0.24f), style = Stroke(1.2f))
                }
                SitaraLogoMark(Modifier.size(30.dp), chrome.textPrimary)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                SpaceBetweenRow {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(DesktopIcons.Dna, null, tint = chrome.signalGold, modifier = Modifier.size(15.dp))
                        Text("Zero-cloud Sonic DNA · $rangeLabel", color = chrome.textSecondary, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                    }
                    StudioPillButton("Export DNA Card PNG", DesktopIcons.Export, true, onClick = onExportPng)
                }
                Text(dna.archetype, color = chrome.textPrimary, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.6).sp)
                FlowTagWrap(14.dp) {
                    listOf("Chronotype" to "${dna.chronotype} (${dna.peakHourLabel})", "Sound" to dna.soundSignature, "Diversity" to "${dna.diversityScore}/100", "Loyalty" to "${dna.topArtistSharePct}%").forEach { (k, v) ->
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(k, color = chrome.textMuted, fontSize = 11.sp); Text(v, color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                if (stats.topArtists.isNotEmpty()) {
                    val artistDots = listOf(chrome.signalGold, chrome.pureColor, chrome.textSecondary)
                    FlowTagWrap(12.dp, centerV = true) {
                        Text("Top artists", color = chrome.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                        stats.topArtists.take(3).forEachIndexed { idx, a ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                Box(Modifier.size(6.dp).clip(CircleShape).background(artistDots.getOrElse(idx) { chrome.textSecondary }))
                                Text("${idx + 1}. ${a.name}", color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                                Text("${a.plays}", color = chrome.textMuted, fontSize = 10.5.sp, style = TabularNumStyle)
                            }
                        }
                    }
                }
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).studioSurface(10.dp, chrome.cardSurface, chrome.structuralHairline).padding(horizontal = 14.dp, vertical = 10.dp)) { GlassTextInput(draftName, { draftName = it }, "Name a new playlist…", fontSize = 13.5f, onSubmit = ::submitDraft) }
            StudioPillButton(strings.createPlaylist, DesktopIcons.Add, true, onClick = ::submitDraft)
            StudioPillButton(strings.saveAsPlaylist, DesktopIcons.Queue, false) { controller.saveQueueAsPlaylist("Queue Mix") }
        }
        if (state.userPlaylists.isNotEmpty()) ChipStrip(state.userPlaylists, { "${it.name} (${it.tracks.size})" }, { selected?.id == it.id }, scrollable = true) { controller.selectUserPlaylist(it.id) }
        if (selected == null) {
            EmptyStageHint("No playlists created yet. Enter a name above or save your active queue.")
        } else {
            SpaceBetweenRow(Modifier.studioSurface(12.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).padding(16.dp)) {
                Column { Text(selected.name, color = chrome.textPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold); Text("${selected.tracks.size} songs", color = chrome.textSecondary, fontSize = 13.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton(strings.playAll, DesktopIcons.Play, true) { if (selected.tracks.isNotEmpty()) controller.playTracks(selected.tracks, 0) }
                    StudioPillButton("Delete", DesktopIcons.Delete, false) { controller.deletePlaylist(selected.id) }
                }
            }
            NonEmptyOrHint(selected.tracks, "This playlist is empty — add songs from your library or current queue.") { tracks ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    tracks.forEachIndexed { idx, t -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.weight(1f)) { StudioTrackRow(t, state, controller, idx + 1) { controller.playTracks(tracks, idx) } }; SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeTrackFromPlaylist(selected.id, idx) } } }
                }
            }
        }
    }
}

@Composable
private fun EqualizerStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val eq = state.settings.equaliser
    val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    fun quant(v: Float) = (v * 20f).roundToInt() / 20f
    val effBands = remember(eq, state.autoEqProfile) { DesktopAudioFilterBuilder.effectiveBands(eq, state.autoEqProfile) }
    val consoleBg = if (chrome.isDark && !chrome.isPureBlack) DesktopColors.GlassSurface.copy(alpha = 0.95f) else chrome.cardSurface
    val eqIsActive = eq.enabled && !state.settings.pureBypass
    val curveIsActive = !state.settings.pureBypass && (eq.enabled || state.autoEqProfile != AutoEqProfile.OFF)

    StageScrollColumn(spacing = 11.dp, verticalPadding = 14.dp) {
        SpaceBetweenRow {
            Column(Modifier.weight(1f).padding(end = 16.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                StageTitle(strings.equalizerTitle, 26f, -0.6f)
                Text(
                    if (state.settings.pureBypass) "Pure Bypass active · All DSP filters disengaged" else "31.25 Hz – 16 kHz · ±12 dB · ${String.format(Locale.US, "%.1f", state.lufsEstimate)} LUFS · +${String.format(Locale.US, "%.1f", state.headroomDb)} dB headroom",
                    color = chrome.textSecondary, fontSize = 12.5.sp, style = TabularNumStyle, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                ConsoleSegmentedBar(listOf(true to "Active", false to "Bypass"), { it.second }, { eqIsActive == it.first }, Modifier.width(126.dp)) { (target, _) ->
                    if (target) { if (state.settings.pureBypass) controller.setPureBypass(false); controller.setEqualiserEnabled(true) } else controller.setEqualiserEnabled(false)
                }
                EqDropdownChip("Preset:", eq.preset?.label ?: "Custom", EqualiserPreset.entries, { it.label }, { eq.enabled && eq.preset == it }, 190.dp) {
                    if (state.settings.pureBypass) controller.setPureBypass(false); controller.selectEqualiserPreset(it)
                }
                EqDropdownChip("AutoEQ:", state.autoEqProfile.label, AutoEqProfile.entries, { it.label }, { state.autoEqProfile == it }, 220.dp) {
                    if (state.settings.pureBypass) controller.setPureBypass(false); controller.setAutoEqProfile(it)
                }
                Text(strings.reset, color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickableHand(onClick = controller::resetEqualiser).padding(horizontal = 10.dp, vertical = 6.dp))
            }
        }
        Column(Modifier.fillMaxWidth().height(168.dp).studioSurface(14.dp, consoleBg, chrome.structuralHairline).padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.SpaceBetween) {
            SpaceBetweenRow {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(when { state.settings.pureBypass -> chrome.pureColor; curveIsActive -> chrome.signalGold; else -> chrome.textMuted }))
                    Text(if (state.settings.pureBypass) {
                        "Pure Direct unity"
                    } else if (curveIsActive) {
                        "Combined response curve"
                    } else {
                        "Bypassed (unity)"
                    }, color = chrome.textMuted, fontSize = 11.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                }
                Text("Preamp ${if (eq.preampDb > 0) "+${eq.preampDb}.0" else "${eq.preampDb}.0"} dB", color = chrome.textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
            }
            Row(Modifier.fillMaxWidth().weight(1f).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1.1f).fillMaxHeight().padding(end = 6.dp), horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.SpaceBetween) {
                    Text("+12", color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                    Text("0 dB", color = chrome.textSecondary, fontSize = 10.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                    Text("-12", color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                }
                Spacer(Modifier.width(17.dp))
                EqualizerCurveCanvas(effBands, eq.preampDb, spectrum, curveIsActive, state.settings.pureBypass, consoleBg, Modifier.weight(10f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1.1f))
                Spacer(Modifier.width(17.dp))
                Row(Modifier.weight(10f)) {
                    labels.forEachIndexed { idx, lbl ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            Text(if (idx == labels.lastIndex) "$lbl Hz" else lbl, color = chrome.textMuted, fontSize = 10.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().studioSurface(14.dp, consoleBg, chrome.structuralHairline).padding(horizontal = 16.dp, vertical = 10.dp)) {
            Box(Modifier.fillMaxWidth().padding(top = 68.dp).height(1.dp).background(if (chrome.isDark) Color(0xFF3E424D) else chrome.structuralHairline))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
                VerticalGainFader(strings.preamp, eq.preampDb, true, controller::setEqualiserPreamp, Modifier.weight(1.1f))
                Box(Modifier.padding(top = 24.dp, start = 8.dp, end = 8.dp).width(1.dp).height(88.dp).background(chrome.structuralHairline))
                eq.bandsDb.forEachIndexed { idx, db -> VerticalGainFader(labels[idx], db, false, { controller.setEqualiserBand(idx, it) }, Modifier.weight(1f)) }
            }
        }
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).studioSurface(14.dp, consoleBg, chrome.structuralHairline)) {
            Column(Modifier.weight(1.1f).padding(13.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OverlineLabel("Acoustic staging")
                listOf(Triple("Soundstage", eq.spatialWidth, { v: Float -> controller.setEqualiserSpatialWidth(quant(v)) }), Triple("Warmth", eq.bassWarmth, { v: Float -> controller.setEqualiserBassWarmth(quant(v)) }), Triple(strings.vocalCut, state.settings.vocalCut, { v: Float -> controller.setVocalCut(quant(v)) })).forEach { (lbl, valF, setter) ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        SpaceBetweenRow { Text(lbl, color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium); Text("${(valF * 100f).roundToInt()}%", color = chrome.textSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle) }
                        LiquidGlassCapsuleSlider(valF, setter, Modifier.fillMaxWidth(), chrome.isDark)
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(strings.crossfeed, color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    ConsoleSegmentedBar(CrossfeedMode.entries, { when (it) { CrossfeedMode.OFF -> "Off"; CrossfeedMode.NATURAL -> "Natural"; CrossfeedMode.STUDIO -> "Studio"; CrossfeedMode.OPEN_BACK -> "Open" } }, { state.settings.crossfeed == it }, onSelect = controller::setCrossfeed)
                }
            }
            VerticalHairline()
            Column(Modifier.weight(1.0f).padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SpaceBetweenRow { OverlineLabel("Speed & pitch · A–B loop"); if (!state.tuning.isDefault) Text("Reset", color = chrome.textSecondary, fontSize = 11.sp, modifier = Modifier.clickableHand(onClick = controller::resetPlaybackTuning)) }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Speed", color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    ConsoleSegmentedBar(listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f), { "${it}x" }, { abs(state.tuning.speed - it) < 0.02f }, onSelect = controller::setPlaybackSpeed)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Pitch", color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).studioSurface(8.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).padding(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickableHand { controller.setPitchSemitones(state.tuning.semitones - 1) }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) { Text("-1 st", color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium) }
                        VerticalHairline(Modifier.padding(vertical = 3.dp))
                        Box(Modifier.weight(1.1f).padding(vertical = 5.dp), contentAlignment = Alignment.Center) { Text(if (state.tuning.semitones == 0) "0 st" else String.format(Locale.US, "%+d st", state.tuning.semitones), color = chrome.textPrimary, fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = TabularNumStyle) }
                        VerticalHairline(Modifier.padding(vertical = 3.dp))
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickableHand { controller.setPitchSemitones(state.tuning.semitones + 1) }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) { Text("+1 st", color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium) }
                    }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SpaceBetweenRow { Text(strings.loopAb, color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium); state.loopRange?.let { r -> Text("${formatDuration(r.startMs)}–${formatDuration(r.endMs)}", color = chrome.signalGold, fontSize = 11.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle) } }
                    val aActive = state.pendingLoopStartMs != null || state.loopRange != null; val bActive = state.loopRange != null
                    ConsoleSegmentedBar(listOf(Triple("Set A", aActive, { controller.setLoopPointA() }), Triple("Set B", bActive, { controller.setLoopPointB() }), Triple("Clear", false, { controller.clearLoopRange() })), { it.first }, { it.second }) { it.third() }
                }
            }
            VerticalHairline()
            Column(Modifier.weight(0.95f).padding(13.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                SpaceBetweenRow { OverlineLabel("Sleep timer & output"); state.sleepTimerRemainingSeconds?.let { Text(formatCountdown(it), color = chrome.signalGold, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, style = TabularNumStyle) } }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Sleep timer", color = chrome.textSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                    ConsoleSegmentedBar(listOf(0, 15, 30, 45, 60), { if (it == 0) "Off" else "${it}m" }, { if (it == 0) state.sleepTimerRemainingSeconds == null else state.sleepTimerRemainingSeconds?.let { rem -> abs((rem + 59) / 60 - it) <= 1 } == true }) { mins -> if (mins == 0) controller.cancelSleepTimer() else controller.startSleepTimer(mins) }
                }
                HairlineDivider()
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpaceBetweenRow { Text("Pure Bypass", color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium); StudioTogglePill(if (state.settings.pureBypass) "Pure" else "Off", state.settings.pureBypass, controller::togglePureBypass) }
                    SpaceBetweenRow { Text("${state.signalPath.sampleRateHz / 1000} kHz · ${state.signalPath.bitDepthLabel}", color = chrome.textSecondary, fontSize = 11.5.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle); Text("Signal Path →", color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickableHand(onClick = controller::openSignalPath)) }
                    Text(state.backendKind.label, color = chrome.textMuted, fontSize = 11.sp)
                }
            }
        }
    }
}

@Composable
private fun <T> EqDropdownChip(prefix: String, value: String, entries: List<T>, label: (T) -> String, selected: (T) -> Boolean, minMenuWidth: Dp, onSelect: (T) -> Unit) {
    val chrome = LocalDesktopChrome.current; var open by remember { mutableStateOf(false) }; val (interaction, hovered) = rememberHoverState()
    Box {
        Row(Modifier.studioSurface(9.dp, if (hovered) chrome.activeGlassFill else chrome.subtleFill(0.06f, 0.72f), chrome.structuralHairline).hoverable(interaction).clickableHand { open = true }.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(prefix, color = chrome.textMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            Text(value, color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("▾", color = chrome.textSecondary, fontSize = 11.sp)
        }
        DropdownMenu(open, { open = false }, modifier = Modifier.background(chrome.cardElevated).widthIn(min = minMenuWidth)) {
            entries.forEach { item ->
                val sel = selected(item)
                DropdownMenuItem(text = { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Text(label(item), color = chrome.textPrimary, fontSize = 12.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal); if (sel) Box(Modifier.size(6.dp).clip(CircleShape).background(chrome.signalGold)) } }, onClick = { onSelect(item); open = false })
            }
        }
    }
}

@Composable
private fun <T> ConsoleSegmentedBar(items: List<T>, label: (T) -> String, selected: (T) -> Boolean, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    val chrome = LocalDesktopChrome.current
    Row(modifier.fillMaxWidth().studioSurface(8.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        items.forEach { item ->
            val sel = selected(item)
            Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).background(if (sel) chrome.primaryControl else Color.Transparent).clickableHand { onSelect(item) }.padding(vertical = 5.dp), contentAlignment = Alignment.Center) {
                Text(label(item), color = if (sel) chrome.onPrimaryControl else chrome.textSecondary, fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium, maxLines = 1, softWrap = false)
            }
        }
    }
}

@Composable
private fun VerticalGainFader(label: String, valueDb: Int, isPreamp: Boolean, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; var trackH by remember { mutableFloatStateOf(88f) }
    fun yToDb(y: Float) = (((1f - (y / trackH).coerceIn(0f, 1f)) * 24f) - 12f).roundToInt().coerceIn(-EqualiserSettings.MAX_GAIN_DB, EqualiserSettings.MAX_GAIN_DB)
    val formatted = when { valueDb > 0 -> "+$valueDb.0"; valueDb < 0 -> "$valueDb.0"; else -> "0.0" }
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.height(18.dp), contentAlignment = Alignment.Center) { Text(formatted, color = if (valueDb != 0) chrome.textPrimary else chrome.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle, fontWeight = if (valueDb != 0) FontWeight.Bold else FontWeight.Medium) }
        Box(Modifier.width(36.dp).height(88.dp).pointerHoverIcon(PointerIcon.Hand).onSizeChanged { trackH = it.height.coerceAtLeast(1).toFloat() }.pointerInput(Unit) { detectTapGestures { onChange(yToDb(it.y)) } }.pointerInput(Unit) { detectVerticalDragGestures { ch, _ -> ch.consume(); onChange(yToDb(ch.position.y)) } }, contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f; val top = 8f; val bot = size.height - 8f; val mid = (top + bot) / 2f; val thumbY = bot - ((valueDb + 12f) / 24f).coerceIn(0f, 1f) * (bot - top)
                val grooveCol = if (chrome.isDark) Color(0xFF23262E) else Color(0xFFE4E2DA)
                drawLine(grooveCol, Offset(cx, top), Offset(cx, bot), 4.dp.toPx(), StrokeCap.Round)
                if (valueDb != 0) drawLine(chrome.primaryControl.copy(alpha = 0.85f), Offset(cx, mid), Offset(cx, thumbY), 4.dp.toPx(), StrokeCap.Round)
                val capW = 24.dp.toPx(); val capH = 10.dp.toPx()
                drawRoundRect(chrome.primaryControl, Offset(cx - capW / 2f, thumbY - capH / 2f), Size(capW, capH), CornerRadius(3.dp.toPx()))
                drawLine(if (isPreamp || valueDb != 0) chrome.signalGold else chrome.onPrimaryControl.copy(alpha = 0.55f), Offset(cx - capW * 0.30f, thumbY), Offset(cx + capW * 0.30f, thumbY), 1.6f, StrokeCap.Round)
            }
        }
        Text(label, color = if (isPreamp) chrome.textPrimary else chrome.textSecondary, fontSize = 11.sp, fontWeight = if (isPreamp) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun SettingsStage(state: DesktopUiState, controller: DesktopController) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val s = state.settings
    val shortcuts = listOf(strings.keySpace to strings.shortcutPlayPause, "⌘K / Ctrl+K" to strings.shortcutCommandPalette, "F11 / Ctrl+T" to strings.shortcutTvMode, "← / →" to strings.shortcutSeek, "L" to strings.shortcutLyrics, "Q" to strings.shortcutUpNext, "E" to strings.shortcutEqualizer, "F" to strings.shortcutCinema, "S" to strings.shortcutShuffle, "R" to strings.shortcutRepeat, "M" to strings.shortcutMute, strings.keyEsc to strings.shortcutDismiss)
    StageScrollColumn(spacing = 20.dp) {
        StageTitle(strings.settingsTitle)
        SettingsCard(strings.appearance) {
            SettingsRow(strings.themeMode, strings.themeModeSub) { ChipStrip(listOf(DarkMode.DARK to strings.themeDark, DarkMode.LIGHT to strings.themeLight, DarkMode.SYSTEM to strings.themeSystem), { it.second }, { s.darkMode == it.first }, spacing = 6.dp) { controller.setDarkMode(it.first) } }
            SettingsRow(strings.surfaceMaterial, strings.surfaceMaterialSub) { ChipStrip(SurfaceMaterial.entries, { strings.materialLabel(it) }, { s.surfaceMaterial == it }, spacing = 6.dp, onSelect = controller::setSurfaceMaterial) }
            SettingsRow(strings.ambientGlow, "${strings.ambientGlowSub} (${(s.ambientIntensity * 100f).roundToInt()}%)") { LiquidGlassCapsuleSlider((s.ambientIntensity - 0.25f) / 1.15f, { controller.setAmbientIntensity(0.25f + it * 1.15f) }, Modifier.width(150.dp), chrome.isDark) }
            SettingsToggleRow(strings.dynamicArtwork, strings.dynamicArtworkSub, s.artworkColorsAcrossApp) { controller.setArtworkColorsAcrossApp(!s.artworkColorsAcrossApp) }
            SettingsToggleRow(strings.reducedMotion, strings.reducedMotionSub, s.reducedMotion) { controller.setReducedMotion(!s.reducedMotion) }
        }
        SettingsCard(strings.palettes) {
            HorizontalScrollRow(10.dp) {
                Palette.entries.forEach { p ->
                    val sel = state.activePalette == p; val (sw, ac) = palettePreviewSwatch(p, chrome.isDark)
                    Column(Modifier.width(120.dp).studioSurface(10.dp, if (sel) chrome.activeGlassFill else chrome.subtleFill(0.05f, 0.72f), if (sel) chrome.primaryControl.copy(alpha = 0.65f) else chrome.structuralHairline).clickableHand { controller.selectPalette(p) }.padding(11.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(18.dp).clip(CircleShape).background(sw).border(0.8.dp, chrome.structuralHairline, CircleShape)); Box(Modifier.size(18.dp).clip(CircleShape).background(ac)) }
                        SingleLineText(strings.paletteLabel(p), chrome.textPrimary, 12.5f, if (sel) FontWeight.Bold else FontWeight.SemiBold)
                    }
                }
            }
        }
        SettingsCard(strings.playbackAudio) {
            SettingsRow(strings.streamingQuality, strings.streamingQualitySub) { ChipStrip(AudioQuality.entries, { strings.audioQualityLabel(it) }, { s.wifiQuality == it }, spacing = 6.dp, onSelect = controller::setAudioQuality) }
            SettingsToggleRow(strings.pureBypassTitle, strings.pureBypassSub, s.pureBypass, strings.pureLabel, controller::togglePureBypass)
            SettingsToggleRow(strings.automixTitle, strings.automixSub, s.automix) { controller.setAutomix(!s.automix) }
            SettingsRow(strings.crossfadeTitle, "${s.crossfadeSeconds}${strings.crossfadeSubSuffix}") { ChipStrip(listOf(0, 3, 6, 9, SitaraSettings.MAX_CROSSFADE_SECONDS), { if (it == 0) strings.offLabel else "${it}s" }, { s.crossfadeSeconds == it }, spacing = 6.dp, onSelect = controller::setCrossfadeSeconds) }
            SettingsToggleRow(strings.transliteration, strings.transliterationSub, state.transliterationEnabled, onToggle = controller::toggleTransliteration)
            SettingsToggleRow(strings.sponsorBlockTitle, strings.sponsorBlockSub, state.sponsorBlockEnabled) { controller.setSponsorBlockEnabled(!state.sponsorBlockEnabled) }
            SettingsToggleRow(strings.discordRpcTitle, strings.discordRpcSub, state.discordRpcEnabled) { controller.setDiscordRpcEnabled(!state.discordRpcEnabled) }
        }
        SettingsCard(strings.languageAndBackup) {
            SettingsRow(strings.language, strings.languageSub) { ChipStrip(DesktopLanguage.entries, { if (state.language == DesktopLanguage.BENGALI && it == DesktopLanguage.ENGLISH) "English (ইংরেজি)" else it.nativeLabel }, { state.language == it }, onSelect = controller::setLanguage) }
            SettingsRow(strings.backupTitle, strings.backupSub) { BackupActionButtons(strings, controller) }
        }
        SettingsCard(strings.shortcuts) {
            TwoColumnGrid(shortcuts, 8.dp, 14.dp) { (k, d), mod ->
                SpaceBetweenRow(mod.clip(RoundedCornerShape(8.dp)).background(chrome.subtleFill(0.05f, 0.78f)).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(d, color = chrome.textSecondary, fontSize = 12.sp); KeycapBadge(k, accentText = true, bg = chrome.cardSurface)
                }
            }
        }
    }
}

@Composable private fun SettingsCard(title: String, content: @Composable () -> Unit) = GlassCard(padding = 18.dp, spacing = 12.dp) { Text(title, color = LocalDesktopChrome.current.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold); content() }
@Composable private fun SettingsRow(title: String, subtitle: String, trailing: @Composable () -> Unit) = with(LocalDesktopChrome.current) { SpaceBetweenRow { Column(Modifier.weight(1f).padding(end = 16.dp)) { Text(title, color = textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = textSecondary, fontSize = 12.sp) }; trailing() } }
@Composable private fun SettingsToggleRow(title: String, subtitle: String, checked: Boolean, onLabel: String = LocalDesktopStrings.current.onLabel, onToggle: () -> Unit) = with(LocalDesktopStrings.current) { SettingsRow(title, subtitle) { StudioTogglePill(if (checked) onLabel else offLabel, checked, onToggle) } }

@Composable
private fun RightContextPanel(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current
    val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH
    Column(modifier.background(chrome.panelGlass).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DesktopGlassSegmentedTabs(listOf(GlassTabItem(RightPanelTab.LYRICS, strings.lyricsTab, DesktopIcons.Lyrics), GlassTabItem(RightPanelTab.QUEUE, strings.queueTab, DesktopIcons.Queue), GlassTabItem(RightPanelTab.VISUALIZER, strings.visualizerTab, DesktopIcons.Visualizer)), state.rightPanelTab, controller::selectRightPanelTab)
        when (state.rightPanelTab) {
            RightPanelTab.LYRICS -> {
                val off = state.settings.lyricsOffsetMs; val step = Modifier.clip(CircleShape).padding(horizontal = 7.dp, vertical = 3.dp)
                HorizontalScrollRow(6.dp, Modifier.fillMaxWidth()) {
                    StudioChip(if (state.transliterationEnabled) "Aa On" else "Aa", state.transliterationEnabled, true, onClick = controller::toggleTransliteration)
                    Row(Modifier.clip(PillShape).background(chrome.subtleFill(0.06f, 0.72f)).padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("−", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = step.clickableHand { controller.adjustLyricsOffset(-500L) })
                        Text(formatLyricsOffset(off), color = if (off != 0L) chrome.signalGold else chrome.textPrimary, fontSize = 11.sp, style = TabularNumStyle, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(PillShape).clickableHand(onClick = controller::resetLyricsOffset).padding(horizontal = 5.dp, vertical = 3.dp))
                        Text("+", color = chrome.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = step.clickableHand { controller.adjustLyricsOffset(500L) })
                    }
                    StudioChip("Poster", state.isPosterStudioOpen, true, onClick = controller::openPosterStudio)
                    if (state.lyricsMatches.size > 1) {
                        val i = state.lyricsMatches.indexOfFirst { it.lyrics.source == state.lyrics.source }.coerceAtLeast(0)
                        StudioChip("${state.lyricsMatches[i].lyrics.source ?: state.lyricsMatches[i].providerId} ↻", false, true) { controller.selectLyricsProvider(state.lyricsMatches[(i + 1) % state.lyricsMatches.size].providerId) }
                    }
                }
                KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, off, chrome.primaryControl, state.lyricsLoading, false, controller::seekToLyricLine, Modifier.weight(1f))
            }
            RightPanelTab.QUEUE -> {
                HorizontalScrollRow(6.dp, Modifier.fillMaxWidth()) {
                    StudioChip(strings.harmonic, false, true, onClick = controller::sortQueueHarmonically)
                    StudioChip(strings.shuffle, state.queue.shuffled, true, onClick = controller::shuffleUpNext)
                    StudioChip(strings.dedupe, false, true, onClick = controller::dedupeQueue)
                    StudioChip(strings.saveAsPlaylist, false, true) { controller.saveQueueAsPlaylist("Queue Mix") }
                    state.currentTrack?.let { cur -> StudioChip("Radio", false, true) { controller.startRadio(cur) } }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(state.queue.entries, key = { _, e -> e.uid }) { idx, entry ->
                        val cur = idx == state.queue.currentIndex; val key = remember(entry.track.id) { DesktopAutoMixMath.camelotForSeed(entry.track.id.hashCode()) }
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(if (cur) chrome.activeGlassFill else Color.Transparent).clickableHand { controller.jumpToQueueIndex(idx) }.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            DesktopArtworkSurface(entry.track.artwork, 8.dp, Modifier.size(38.dp), coverSeed = entry.track.id)
                            Column(Modifier.weight(1f)) {
                                SingleLineText(entry.track.title, if (cur) chrome.signalGold else chrome.textPrimary, 12.5f, if (cur) FontWeight.Bold else FontWeight.Medium)
                                SingleLineText("${entry.track.artist} · $key" + if (entry.fromRadio) " · Radio" else "", chrome.textSecondary, 11f)
                            }
                            if (idx > 0) SmallIconAction(DesktopIcons.ArrowUp, chrome.textMuted) { controller.moveQueueItem(idx, idx - 1) }
                            SmallIconAction(DesktopIcons.Close, chrome.textMuted) { controller.removeFromQueue(idx) }
                        }
                    }
                }
            }
            RightPanelTab.VISUALIZER -> {
                Column(Modifier.fillMaxWidth().weight(1f).studioSurface(14.dp, if (chrome.isPureBlack) DesktopColors.PureBlack else chrome.subtleFill(0.04f, 0.72f), chrome.structuralHairline).padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                    Spacer(Modifier.height(8.dp))
                    state.currentTrack?.let { current -> NowPlayingArtworkCard(current.artwork, 148.dp, 14.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), pausedScale = 0.95f, coverSeed = current.id) } ?: Spacer(Modifier.size(148.dp))
                    WhisperSpectrumBarStrip(spectrum, chrome.primaryControl, chrome.signalGold, state.isPlaying, Modifier.fillMaxWidth().height(34.dp))
                }
                Column(Modifier.fillMaxWidth().studioSurface(12.dp, chrome.subtleFill(0.05f, 0.72f), chrome.structuralHairline).clickableHand(onClick = controller::openSignalPath).padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SpaceBetweenRow {
                        SingleLineText(state.currentTrack?.title ?: "Standby", chrome.textPrimary, 13f, FontWeight.Bold, Modifier.weight(1f))
                        Text(state.signalPath.compactBadge, color = if (pure) chrome.pureColor else chrome.signalGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                    }
                    val dspText = when { state.settings.pureBypass -> "Pure Bypass"; state.settings.equaliser.enabled -> "EQ ${state.settings.equaliser.preset?.label ?: "Custom"}"; else -> "EQ Flat" }
                    Text("${DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath)}${state.currentCamelotKey?.let { " · $it" }.orEmpty()} · ${state.backendKind.label} · $dspText", color = chrome.textSecondary, fontSize = 11.sp, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun BottomTransportDock(state: DesktopUiState, controller: DesktopController, modifier: Modifier = Modifier) {
    val chrome = LocalDesktopChrome.current; val strings = LocalDesktopStrings.current; val track = state.currentTrack
    Row(modifier.fillMaxWidth().height(74.dp).background(chrome.dockGlass).padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(Modifier.weight(0.26f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (track != null) {
                NowPlayingArtworkCard(track.artwork, 46.dp, 8.dp, state.isPlaying, Modifier.clickableHand(onClick = controller::toggleCinemaStage), pausedScale = 0.96f, coverSeed = track.id)
            } else {
                Box(Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(chrome.subtleFill(0.06f, 0.7f)), contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(20.dp), chrome.textPrimary) }
            }
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.weight(1f, fill = false).widthIn(max = 180.dp)) {
                    SingleLineText(track?.title ?: strings.studioTitle, chrome.textPrimary, 13.5f, FontWeight.SemiBold, Modifier.clickableHand(track != null, controller::toggleCinemaStage))
                    SingleLineText(track?.artist ?: strings.selectTrackHint, chrome.textSecondary, 12f)
                }
                track?.let { t ->
                    val liked = t.id in state.likedTrackIds
                    BorderlessTransportButton(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, strings.actionLike, { controller.toggleLike(t) }, tint = if (liked) chrome.signalGold else chrome.textSecondary, iconSize = 15.dp, touchSize = 28.dp)
                }
            }
        }
        Column(Modifier.weight(0.39f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            TransportCluster(state, controller, chrome.textPrimary, chrome.textSecondary, chrome.textPrimary, 16.dp, 15.dp, 30.dp, 19.dp, 34.dp, 26.dp, 38.dp)
            ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, chrome.isDark, chrome.textMuted, 10.5f, 10.dp)
        }
        Row(Modifier.weight(0.35f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            state.mixTransition?.let { mix ->
                Row(Modifier.padding(end = 8.dp).clickableHand(onClick = controller::openSignalPath), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.size(5.dp).clip(CircleShape).background(chrome.signalGold))
                    Text("${mix.blend.fromBpm}→${mix.blend.toBpm} BPM", color = chrome.textSecondary, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle)
                }
            }
            SignalTelemetryPill(state, controller::openSignalPath, compact = true, modifier = Modifier.padding(end = 6.dp))
            state.loopRange?.let { Text("A–B", color = chrome.signalGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.padding(end = 6.dp).clickableHand(onClick = controller::clearLoopRange)) }
            state.sleepTimerRemainingSeconds?.let { rem -> Text(formatCountdown(rem), color = chrome.signalGold, fontSize = 10.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle, modifier = Modifier.padding(end = 6.dp).clickableHand(onClick = controller::cancelSleepTimer)) }
            listOf(
                Triple(DesktopIcons.Tv, strings.quickTvMode, state.isTvModeOpen to controller::toggleTvMode),
                Triple(DesktopIcons.Equaliser, strings.navEqualizer, (state.destination == DesktopDestination.EQUALIZER) to { controller.navigate(DesktopDestination.EQUALIZER) }),
                Triple(DesktopIcons.PanelRight, strings.actionTogglePanel, state.isRightPanelOpen to controller::toggleRightPanel),
                Triple(if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume, strings.actionMute, false to controller::toggleMute),
            ).forEach { (ic, desc, act) ->
                BorderlessTransportButton(ic, desc, act.second, tint = if (act.first) chrome.textPrimary else chrome.textSecondary, iconSize = 16.dp, touchSize = 28.dp)
            }
            Spacer(Modifier.width(4.dp)); LiquidGlassCapsuleSlider(if (state.muted) 0f else state.volume, controller::setVolume, Modifier.width(58.dp), chrome.isDark)
            Spacer(Modifier.width(4.dp)); BorderlessTransportButton(DesktopIcons.Fullscreen, strings.actionCinema, controller::toggleCinemaStage, tint = chrome.textPrimary, iconSize = 16.dp, touchSize = 28.dp)
        }
    }
}

@Composable private fun <T> NonEmptyOrHint(items: List<T>, emptyHint: String, content: @Composable (List<T>) -> Unit) = if (items.isEmpty()) EmptyStageHint(emptyHint) else content(items)
@Composable private fun PlayShuffleRow(strings: DesktopStrings, tracks: List<Track>, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { StudioPillButton(strings.playAll, DesktopIcons.Play, true) { controller.playTracks(tracks, 0) }; StudioPillButton(strings.shuffle, DesktopIcons.Shuffle, false) { controller.playTracks(tracks.shuffled(), 0) } }
@Composable private fun IndexedTrackList(tracks: List<Track>, state: DesktopUiState, controller: DesktopController) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) { tracks.forEachIndexed { idx, t -> StudioTrackRow(t, state, controller, idx + 1) { controller.playTracks(tracks, idx) } } }
@Composable private fun <T> MediaShelfRow(items: List<T>, key: (T) -> Any, title: (T) -> String, subtitle: (T) -> String, artwork: (T) -> Artwork, onOpen: (T) -> Unit, onQuickPlay: (T) -> Unit = onOpen, spacing: Dp = 16.dp) = LazyRow(horizontalArrangement = Arrangement.spacedBy(spacing)) { items(items, key = key) { item -> ArtworkShelfCard(title(item), subtitle(item), artwork(item), key(item).toString(), { onOpen(item) }, { onQuickPlay(item) }) } }
@Composable private fun BackupActionButtons(strings: DesktopStrings, controller: DesktopController) = Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { StudioPillButton(strings.backupExport, DesktopIcons.Export, false) { pickBackupFile(true) { controller.exportBackup(it) } }; StudioPillButton(strings.backupImport, DesktopIcons.Import, false) { pickBackupFile(false) { controller.importBackup(it) } } }
@Composable private fun ArtistList(artists: List<Artist>, isSaved: (Artist) -> Boolean, onSearch: (Artist) -> Unit, onToggleSave: (Artist) -> Unit) = with(LocalDesktopChrome.current) { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { artists.forEach { a -> val saved = isSaved(a); Row(Modifier.fillMaxWidth().studioSurface(12.dp, subtleFill(0.05f, 0.72f), structuralHairline).clickableHand { onSearch(a) }.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { DesktopArtworkSurface(a.artwork, 24.dp, Modifier.size(44.dp), coverSeed = a.id); Text(a.name, color = textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); StudioChip(if (saved) "Following" else "Follow", saved) { onToggleSave(a) } } } } }

@Composable
private fun StudioTrackRow(track: Track, state: DesktopUiState, controller: DesktopController, index: Int? = null, trailingMeta: String? = null, compactQuick: Boolean = false, modifier: Modifier = Modifier, onPlay: () -> Unit = { controller.playTrack(track) }) {
    val chrome = LocalDesktopChrome.current; val (interaction, hovered) = rememberHoverState()
    val isCur = state.currentTrack?.id == track.id; val isPlay = state.isPlaying && isCur; val isLiked = track.id in state.likedTrackIds
    val heartTint = when { isLiked -> chrome.signalGold; compactQuick -> chrome.textSecondary; else -> chrome.textMuted }
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
            .background(when { isCur -> chrome.activeGlassFill; hovered -> chrome.subtleFill(0.05f, 0.65f); else -> Color.Transparent })
            .hoverable(interaction).clickableHand(onClick = onPlay).padding(horizontal = if (compactQuick) 8.dp else 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index != null) Text(index.toString(), color = if (isCur) chrome.signalGold else chrome.textMuted, fontSize = 12.sp, style = TabularNumStyle, modifier = Modifier.width(22.dp))
        Box(contentAlignment = Alignment.Center) {
            DesktopArtworkSurface(track.artwork, if (compactQuick) 8.dp else 7.dp, Modifier.size(if (compactQuick) 46.dp else 40.dp), coverSeed = track.id, showBorder = true)
            if (compactQuick && (hovered || isPlay)) {
                Box(Modifier.size(26.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.66f)), contentAlignment = Alignment.Center) {
                    Icon(if (isPlay) DesktopIcons.Pause else DesktopIcons.Play, null, tint = if (isPlay) DesktopColors.StarlightGold else Color.White, modifier = Modifier.size(12.dp))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            SingleLineText(track.title, if (isCur) chrome.signalGold else chrome.textPrimary, 13.5f, if (isCur) FontWeight.Bold else FontWeight.SemiBold)
            SingleLineText(if (compactQuick) "${track.artist} · ${formatDuration(track.durationMs)}" else listOf(track.artist, track.album).filter(String::isNotBlank).joinToString(" · "), chrome.textSecondary, 12f)
        }
        if (hovered && !compactQuick) {
            SmallIconAction(DesktopIcons.Radio, chrome.textSecondary) { controller.startRadio(track) }
            SmallIconAction(DesktopIcons.Add, chrome.textSecondary) { controller.addToQueue(track) }
        }
        if (hovered) SmallIconAction(DesktopIcons.Queue, chrome.textSecondary) { controller.playNext(track) }
        Box(Modifier.alpha(if (isLiked || hovered || !compactQuick) 1f else 0.42f)) { SmallIconAction(if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart, heartTint) { controller.toggleLike(track) } }
        if (!compactQuick) {
            Text(trailingMeta ?: if (isPlay) "Now" else formatDuration(track.durationMs), color = if (isPlay) chrome.signalGold else chrome.textMuted, fontSize = 11.5.sp, style = TabularNumStyle, fontWeight = if (isPlay) FontWeight.Bold else FontWeight.Medium)
        }
    }
}

private fun pickBackupFile(save: Boolean, onSelected: (NioPath) -> Unit) = SwingUtilities.invokeLater {
    val c = JFileChooser().apply {
        dialogTitle = if (save) "Export Sitara JSON Backup" else "Import Sitara JSON Backup"
        fileFilter = FileNameExtensionFilter("Sitara JSON Backup (*.json)", "json")
        if (save) selectedFile = File("sitara-backup.json")
    }
    if ((if (save) c.showSaveDialog(null) else c.showOpenDialog(null)) == JFileChooser.APPROVE_OPTION) {
        c.selectedFile.let { f -> onSelected((if (save && !f.name.endsWith(".json", true)) File("${f.path}.json") else f).toPath()) }
    }
}
