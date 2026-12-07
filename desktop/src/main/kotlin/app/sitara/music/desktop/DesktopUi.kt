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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.BasicTextField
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import app.sitara.music.core.model.RepeatMode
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Root 3-pane Studio Desktop application shell. */
@Composable
fun SitaraDesktopApp(
    controller: DesktopController,
    autoHideCinemaHud: Boolean = true,
) {
    val state by controller.state.collectAsState()
    val spectrum by controller.spectrum.collectAsState()
    val avgEnergy = remember(spectrum) {
        if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f)
    }

    SitaraDesktopTheme(
        settings = state.settings,
        nowPlaying = state.currentTrack?.artwork,
        language = state.language,
    ) {
        val chrome = LocalDesktopChrome.current
        Box(modifier = Modifier.fillMaxSize()) {
            // Full-window SkSL 4-node flowing artwork mesh + sweeping ribbon spanning behind all glass surfaces.
            AtmosphericArtworkMesh(
                artwork = state.currentTrack?.artwork,
                isPlaying = state.isPlaying,
                reducedMotion = state.settings.reducedMotion,
                audioEnergy = avgEnergy,
                modifier = Modifier.fillMaxSize(),
            )

            Column(modifier = Modifier.fillMaxSize()) {
                // Top 3-pane floating Liquid Glass workspace.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(start = 12.dp, end = 12.dp, top = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LeftGlassSidebar(
                        state = state,
                        controller = controller,
                        modifier = Modifier
                            .width(244.dp)
                            .fillMaxHeight(),
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    ) {
                        val openCollection = state.openCollection
                        if (openCollection != null) {
                            CollectionDetailStage(
                                collection = openCollection,
                                state = state,
                                controller = controller,
                            )
                        } else {
                            when (state.destination) {
                                DesktopDestination.HOME -> HomeStage(state, controller)
                                DesktopDestination.SEARCH -> SearchStage(state, controller)
                                DesktopDestination.LIBRARY -> LibraryStage(state, controller)
                                DesktopDestination.PLAYLISTS -> PlaylistsStage(state, controller)
                                DesktopDestination.EQUALIZER -> EqualizerStage(state, spectrum, controller)
                                DesktopDestination.SETTINGS -> SettingsStage(state, controller)
                            }
                        }
                    }

                    AnimatedVisibility(
                        visible = state.isRightPanelOpen,
                        enter = expandHorizontally(tween(220)) + fadeIn(tween(180)),
                        exit = shrinkHorizontally(tween(180)) + fadeOut(tween(140)),
                    ) {
                        RightContextPanel(
                            state = state,
                            spectrum = spectrum,
                            controller = controller,
                            modifier = Modifier
                                .width(356.dp)
                                .fillMaxHeight(),
                        )
                    }
                }

                // Animated Mix-Transition Deck Pill floating cleanly above the dock when AutoMix is blending.
                AnimatedVisibility(
                    visible = state.mixTransition != null,
                    enter = fadeIn(tween(180)),
                    exit = fadeOut(tween(180)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp),
                ) {
                    state.mixTransition?.let { transition ->
                        MixTransitionDeckPill(
                            transition = transition,
                            onInspectSignalPath = controller::openSignalPath,
                        )
                    }
                }

                // Bottom Floating Liquid Glass Transport Capsule.
                BottomTransportDock(
                    state = state,
                    controller = controller,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 14.dp),
                )
            }

            // Floating feedback toast pill.
            AnimatedVisibility(
                visible = state.statusBanner != null,
                enter = fadeIn(tween(160)),
                exit = fadeOut(tween(160)),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 18.dp),
            ) {
                state.statusBanner?.let { banner ->
                    LiquidGlass(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable(onClick = controller::dismissBanner),
                        shape = RoundedCornerShape(999.dp),
                        tint = chrome.dockGlass,
                        accentHighlight = chrome.accent,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SitaraLogoMark(modifier = Modifier.size(14.dp), color = chrome.accent)
                            Text(
                                text = banner,
                                color = chrome.textPrimary,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }

            // Edge-to-edge 10-Foot Living Cinema Stage overlay.
            FullScreenCinemaStage(
                state = state,
                spectrum = spectrum,
                controller = controller,
                autoHideHud = autoHideCinemaHud,
            )

            // 5-Node Animated Photon Signal Path & 1-Tap Pure Bypass Modal.
            PhotonSignalPathModal(
                state = state,
                controller = controller,
            )

            // 4-Style High-DPI Editorial Lyrics Poster Studio Modal.
            LyricsPosterStudioModal(
                state = state,
                controller = controller,
            )

            // Spotlight Command Palette overlay (Cmd/Ctrl+K).
            CommandPaletteOverlay(
                state = state,
                controller = controller,
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Left Glass Sidebar
// ---------------------------------------------------------------------------

@Composable
private fun LeftGlassSidebar(
    state: DesktopUiState,
    controller: DesktopController,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    var creatingPlaylist by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }

    LiquidGlass(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        tint = chrome.sidebarGlass,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp, vertical = 18.dp),
        ) {
            // Minimal Apple Music-inspired Sitara Brand Header.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(horizontal = 6.dp),
            ) {
                SitaraLogoMark(
                    modifier = Modifier.size(26.dp),
                    color = chrome.accent,
                    showOrbitRing = true,
                )
                Text(
                    text = "Sitara",
                    color = chrome.textPrimary,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                )
            }

            Spacer(Modifier.height(16.dp))

            // Clean subtle Liquid Glass search trigger (opens Spotlight Command Palette).
            val searchInteraction = remember { MutableInteractionSource() }
            val searchHovered by searchInteraction.collectIsHoveredAsState()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (searchHovered) {
                            chrome.activeGlassFill
                        } else if (chrome.isDark) {
                            Color.White.copy(alpha = 0.07f)
                        } else {
                            chrome.activeGlassFill.copy(alpha = 0.72f)
                        },
                    )
                    .border(0.6.dp, chrome.hairline, RoundedCornerShape(12.dp))
                    .hoverable(searchInteraction)
                    .clickable(onClick = controller::openCommandPalette)
                    .pointerHoverIcon(PointerIcon.Hand)
                    .padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp),
            ) {
                Icon(
                    imageVector = DesktopIcons.Search,
                    contentDescription = null,
                    tint = chrome.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = strings.commandTrigger,
                    color = chrome.textSecondary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Spacer(Modifier.height(18.dp))

            // Primary Navigation items.
            val navItems = listOf(
                Triple(DesktopDestination.HOME, strings.navHome, DesktopIcons.Home),
                Triple(DesktopDestination.SEARCH, strings.navSearch, DesktopIcons.Search),
                Triple(DesktopDestination.LIBRARY, strings.navLibrary, DesktopIcons.Library),
                Triple(DesktopDestination.PLAYLISTS, strings.navPlaylists, DesktopIcons.Playlists),
                Triple(DesktopDestination.EQUALIZER, strings.navEqualizer, DesktopIcons.Equaliser),
                Triple(DesktopDestination.SETTINGS, strings.navSettings, DesktopIcons.Settings),
            )
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                navItems.forEach { (dest, label, icon) ->
                    val selected = state.destination == dest && state.openCollection == null
                    SidebarNavItem(
                        label = label,
                        icon = icon,
                        selected = selected,
                        badge = when {
                            dest == DesktopDestination.EQUALIZER && state.settings.equaliser.enabled -> "ON"
                            dest == DesktopDestination.LIBRARY && state.likedTracks.isNotEmpty() -> state.likedTracks.size.toString()
                            else -> null
                        },
                        onClick = { controller.navigate(dest) },
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(chrome.hairline))
            Spacer(Modifier.height(12.dp))

            // Quick Playlists section.
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = strings.yourPlaylists.uppercase(),
                    color = chrome.textMuted,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                )
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(chrome.activeGlassFill)
                        .clickable { creatingPlaylist = !creatingPlaylist }
                        .pointerHoverIcon(PointerIcon.Hand),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DesktopIcons.Add,
                        contentDescription = strings.createPlaylist,
                        tint = chrome.textSecondary,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }

            if (creatingPlaylist) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .liquidGlass(
                            shape = RoundedCornerShape(10.dp),
                            tint = chrome.cardSurface,
                            accentHighlight = chrome.accent,
                            showSheen = false,
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BasicTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        singleLine = true,
                        textStyle = TextStyle(color = chrome.textPrimary, fontSize = 12.sp),
                        cursorBrush = SolidColor(chrome.accent),
                        modifier = Modifier
                            .weight(1f)
                            .onPreviewKeyEvent { ev ->
                                if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                    if (newPlaylistName.isNotBlank()) {
                                        controller.createPlaylist(newPlaylistName)
                                        newPlaylistName = ""
                                        creatingPlaylist = false
                                    }
                                    true
                                } else {
                                    false
                                }
                            },
                    )
                    Icon(
                        imageVector = DesktopIcons.Check,
                        contentDescription = "Save playlist",
                        tint = chrome.accent,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable {
                                if (newPlaylistName.isNotBlank()) {
                                    controller.createPlaylist(newPlaylistName)
                                    newPlaylistName = ""
                                }
                                creatingPlaylist = false
                            }
                            .pointerHoverIcon(PointerIcon.Hand),
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (state.userPlaylists.isEmpty()) {
                    item {
                        Text(
                            text = "Tap + to create a playlist or save any queue.",
                            color = chrome.textMuted,
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                        )
                    }
                } else {
                    items(state.userPlaylists, key = { it.id }) { pl ->
                        val active = state.destination == DesktopDestination.PLAYLISTS && state.selectedPlaylistId == pl.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) chrome.activeGlassFill else Color.Transparent)
                                .clickable { controller.selectUserPlaylist(pl.id) }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = pl.name,
                                color = if (active) chrome.textPrimary else chrome.textSecondary,
                                fontSize = 12.5.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = pl.tracks.size.toString(),
                                color = chrome.textMuted,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Box(modifier = Modifier.fillMaxWidth().height(0.5.dp).background(chrome.hairline))
            Spacer(Modifier.height(10.dp))

            // Subtle translucent engine status whisper.
            val dotColor = when (state.resolverStatus) {
                ResolverStatus.LIVE_YOUTUBE -> DesktopColors.Success
                ResolverStatus.CONNECTING -> DesktopColors.Warning
                ResolverStatus.OFFLINE_DEMO -> chrome.accent
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Text(
                        text = state.resolverStatus.label,
                        color = chrome.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = state.backendKind.label,
                    color = chrome.textMuted,
                    fontSize = 10.5.sp,
                )
            }
        }
    }
}

@Composable
private fun SidebarNavItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    badge: String?,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(11.dp))
            .background(
                when {
                    selected -> chrome.activeGlassFill
                    hovered -> if (chrome.isDark) Color.White.copy(alpha = 0.07f) else chrome.activeGlassFill.copy(alpha = 0.50f)
                    else -> Color.Transparent
                },
            )
            .then(
                if (selected) {
                    Modifier.border(
                        width = 0.5.dp,
                        brush = Brush.verticalGradient(
                            0.0f to chrome.glassSpecularTop.copy(alpha = 0.24f),
                            1.0f to Color.Transparent,
                        ),
                        shape = RoundedCornerShape(11.dp),
                    )
                } else {
                    Modifier
                },
            )
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (selected) chrome.accent else chrome.textSecondary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = label,
            color = if (selected) chrome.textPrimary else chrome.textSecondary,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier.weight(1f),
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (selected) chrome.accent.copy(alpha = 0.22f) else chrome.activeGlassFill)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
            ) {
                Text(
                    text = badge,
                    color = if (selected) chrome.accent else chrome.textSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Home Stage
// ---------------------------------------------------------------------------

@Composable
private fun HomeStage(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    val greeting = remember(state.language) {
        val hour = LocalTime.now().hour
        when (state.language) {
            DesktopLanguage.BENGALI -> when {
                hour < 12 -> "সুপ্রভাত"
                hour < 17 -> "শুভ অপরাহ্ন"
                else -> "শুভ সন্ধ্যা"
            }
            DesktopLanguage.ENGLISH -> when {
                hour < 12 -> "Good morning"
                hour < 17 -> "Good afternoon"
                else -> "Good evening"
            }
        }
    }

    val quickTracks = remember(state.homePage, state.catalogTracks) {
        val fromHome = state.homePage.shelves.flatMap { it.items }.mapNotNull { (it as? HomeItem.Song)?.track }
        (fromHome + state.catalogTracks).distinctBy { it.id }.take(8)
    }
    val albums = remember(state.homePage, state.catalogAlbums) {
        val fromHome = state.homePage.shelves.flatMap { it.items }.mapNotNull { (it as? HomeItem.AlbumCard)?.album }
        (fromHome + state.catalogAlbums).distinctBy { it.id }
    }
    val playlists = remember(state.homePage, state.catalogPlaylists) {
        val fromHome = state.homePage.shelves.flatMap { it.items }.mapNotNull { (it as? HomeItem.PlaylistCard)?.playlist }
        (fromHome + state.catalogPlaylists).distinctBy { it.id }
    }
    val recentTracks = remember(state.playHistory) {
        state.playHistory.asReversed().map { it.track }.distinctBy { it.id }.take(6)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(26.dp),
    ) {
        // Header + Mood Filter Chips.
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = greeting,
                        color = chrome.textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.8).sp,
                    )
                    Text(
                        text = if (state.homeLoading) "Syncing live shelves…" else "${state.catalogTracks.size} tracks ready · ${state.resolverStatus.label}",
                        color = chrome.textSecondary,
                        fontSize = 13.sp,
                    )
                }
                if (quickTracks.isNotEmpty()) {
                    StudioPillButton(
                        label = strings.playAll,
                        icon = DesktopIcons.Play,
                        primary = true,
                        onClick = { controller.playTracks(quickTracks, 0) },
                    )
                }
            }

            if (state.homePage.chips.isNotEmpty()) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    state.homePage.chips.forEach { chip ->
                        val active = state.selectedMoodChip?.params == chip.params
                        StudioChip(
                            label = chip.title,
                            selected = active,
                            onClick = { controller.selectMoodChip(chip) },
                        )
                    }
                }
            }
        }

        // Quick Picks 2-column studio grid.
        if (quickTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = strings.quickPicks, subtitle = "Instant playback with hover actions")
                val rows = quickTracks.chunked(2)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    rows.forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { track ->
                                QuickPickCard(
                                    track = track,
                                    isPlayingThis = state.currentTrack?.id == track.id && state.isPlaying,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isLiked = track.id in state.likedTrackIds,
                                    onPlay = { controller.playTracks(quickTracks, quickTracks.indexOf(track)) },
                                    onToggleLike = { controller.toggleLike(track) },
                                    onPlayNext = { controller.playNext(track) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Featured Albums shelf.
        if (albums.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = strings.featuredAlbums)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(albums, key = { it.id }) { album ->
                        ArtworkShelfCard(
                            title = album.title,
                            subtitle = listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "),
                            artwork = album.artwork,
                            onClick = { controller.openAlbum(album) },
                            onQuickPlay = {
                                if (album.tracks.isNotEmpty()) {
                                    controller.playTracks(album.tracks, 0)
                                } else {
                                    controller.openAlbum(album)
                                }
                            },
                        )
                    }
                }
            }
        }

        // Curated Playlists shelf.
        if (playlists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = strings.curatedPlaylists)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    items(playlists, key = { it.id }) { playlist ->
                        ArtworkShelfCard(
                            title = playlist.title,
                            subtitle = playlist.description.ifBlank { playlist.curator.ifBlank { "${playlist.tracks.size} songs" } },
                            artwork = playlist.artwork,
                            onClick = { controller.openCuratedPlaylist(playlist) },
                            onQuickPlay = {
                                if (playlist.tracks.isNotEmpty()) {
                                    controller.playTracks(playlist.tracks, 0)
                                } else {
                                    controller.openCuratedPlaylist(playlist)
                                }
                            },
                        )
                    }
                }
            }
        }

        // Moods & Focus colorful cards.
        val moodTiles = state.moodSections.flatMap { it.moods }.take(8)
        if (moodTiles.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionHeader(title = strings.moods)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    moodTiles.forEach { mood ->
                        val stripe = Color(mood.colorArgb)
                        Row(
                            modifier = Modifier
                                .liquidGlass(shape = RoundedCornerShape(14.dp), tint = chrome.cardSurface)
                                .clickable {
                                    controller.navigate(DesktopDestination.SEARCH)
                                    controller.submitSearch(mood.title)
                                }
                                .pointerHoverIcon(PointerIcon.Hand)
                                .padding(end = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(5.dp)
                                    .height(42.dp)
                                    .background(stripe),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = mood.title,
                                color = chrome.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // Recently Played strip.
        if (recentTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = strings.recentlyPlayed)
                recentTracks.forEach { track ->
                    StudioTrackRow(
                        track = track,
                        index = null,
                        isCurrent = state.currentTrack?.id == track.id,
                        isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                        isLiked = track.id in state.likedTrackIds,
                        onPlay = { controller.playTrack(track) },
                        onToggleLike = { controller.toggleLike(track) },
                        onPlayNext = { controller.playNext(track) },
                        onAddToQueue = { controller.addToQueue(track) },
                        onStartRadio = { controller.startRadio(track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPickCard(
    track: Track,
    isPlayingThis: Boolean,
    isCurrent: Boolean,
    isLiked: Boolean,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onPlayNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lift by animateDpAsState(if (hovered) (-2).dp else 0.dp, tween(140), label = "cardLift")

    Row(
        modifier = modifier
            .offset(y = lift)
            .liquidGlass(
                shape = RoundedCornerShape(16.dp),
                tint = when {
                    isCurrent -> chrome.activeGlassFill
                    hovered -> chrome.cardElevated
                    else -> chrome.cardSurface
                },
                accentHighlight = if (isCurrent) chrome.accent else null,
            )
            .hoverable(interaction)
            .clickable(onClick = onPlay)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            DesktopArtworkSurface(
                artwork = track.artwork,
                cornerRadius = 10.dp,
                modifier = Modifier.size(50.dp),
            )
            if (hovered || isPlayingThis) {
                LiquidGlass(
                    modifier = Modifier.size(30.dp),
                    shape = CircleShape,
                    tint = Color.Black.copy(alpha = 0.54f),
                    showSheen = false,
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isPlayingThis) DesktopIcons.Pause else DesktopIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) chrome.accent else chrome.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${formatDuration(track.durationMs)}",
                color = chrome.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hovered || isLiked) {
            SmallIconAction(
                icon = if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
                tint = if (isLiked) chrome.accent else chrome.textSecondary,
                onClick = onToggleLike,
            )
        }
        if (hovered) {
            SmallIconAction(
                icon = DesktopIcons.Queue,
                tint = chrome.textSecondary,
                onClick = onPlayNext,
            )
        }
    }
}

@Composable
private fun ArtworkShelfCard(
    title: String,
    subtitle: String,
    artwork: Artwork,
    onClick: () -> Unit,
    onQuickPlay: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val lift by animateDpAsState(if (hovered) (-3).dp else 0.dp, tween(150), label = "shelfLift")

    Column(
        modifier = Modifier
            .width(170.dp)
            .offset(y = lift)
            .liquidGlass(
                shape = RoundedCornerShape(18.dp),
                tint = if (hovered) chrome.cardElevated else chrome.cardSurface,
            )
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(11.dp),
    ) {
        Box {
            DesktopArtworkSurface(
                artwork = artwork,
                cornerRadius = 12.dp,
                modifier = Modifier.size(148.dp),
            )
            if (hovered) {
                LiquidGlass(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onQuickPlay),
                    shape = CircleShape,
                    tint = Color.Black.copy(alpha = 0.56f),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DesktopIcons.Play,
                        contentDescription = "Play",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = title,
            color = chrome.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            color = chrome.textSecondary,
            fontSize = 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Collection Detail Stage (Album / Curated Playlist)
// ---------------------------------------------------------------------------

@Composable
private fun CollectionDetailStage(
    collection: DesktopCollectionView,
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        StudioChip(
            label = "← Back",
            selected = false,
            onClick = controller::closeCollection,
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            NowPlayingArtworkCard(
                artwork = collection.artwork,
                size = 168.dp,
                cornerRadius = 20.dp,
                isPlaying = true,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = collection.title,
                    color = chrome.textPrimary,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    text = "${collection.subtitle} · ${collection.tracks.size} songs",
                    color = chrome.textSecondary,
                    fontSize = 13.5.sp,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StudioPillButton(
                        label = strings.playAll,
                        icon = DesktopIcons.Play,
                        primary = true,
                        onClick = { controller.playTracks(collection.tracks, 0) },
                    )
                    StudioPillButton(
                        label = strings.shuffle,
                        icon = DesktopIcons.Shuffle,
                        primary = false,
                        onClick = {
                            controller.playTracks(collection.tracks.shuffled(), 0)
                        },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            collection.tracks.forEachIndexed { idx, track ->
                StudioTrackRow(
                    track = track,
                    index = idx + 1,
                    isCurrent = state.currentTrack?.id == track.id,
                    isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                    isLiked = track.id in state.likedTrackIds,
                    onPlay = { controller.playTracks(collection.tracks, idx) },
                    onToggleLike = { controller.toggleLike(track) },
                    onPlayNext = { controller.playNext(track) },
                    onAddToQueue = { controller.addToQueue(track) },
                    onStartRadio = { controller.startRadio(track) },
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Search Stage (Instant Local FuzzySearch + Live YouTube Music)
// ---------------------------------------------------------------------------

@Composable
private fun SearchStage(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = strings.navSearch,
            color = chrome.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
        )

        // Search input box.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(shape = RoundedCornerShape(16.dp), tint = chrome.cardSurface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = DesktopIcons.Search,
                contentDescription = null,
                tint = chrome.accent,
                modifier = Modifier.size(18.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                if (state.searchQuery.isEmpty()) {
                    Text(
                        text = strings.searchPlaceholder,
                        color = chrome.textMuted,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = state.searchQuery,
                    onValueChange = controller::updateSearchQuery,
                    singleLine = true,
                    textStyle = TextStyle(color = chrome.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Medium),
                    cursorBrush = SolidColor(chrome.accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onPreviewKeyEvent { ev ->
                            if (ev.type == KeyEventType.KeyDown && ev.key == Key.Enter) {
                                controller.submitSearch(state.searchQuery)
                                true
                            } else {
                                false
                            }
                        },
                )
            }
            if (state.searchQuery.isNotEmpty()) {
                SmallIconAction(
                    icon = DesktopIcons.Close,
                    tint = chrome.textSecondary,
                    onClick = { controller.updateSearchQuery("") },
                )
            }
        }

        // Filter pills.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SearchFilter.entries.forEach { filter ->
                StudioChip(
                    label = filter.label,
                    selected = state.searchFilter == filter,
                    onClick = { controller.selectSearchFilter(filter) },
                )
            }
        }

        if (state.searchQuery.isBlank()) {
            if (state.recentSearches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(title = strings.recentSearches)
                        StudioChip(label = "Clear", selected = false, onClick = controller::clearRecentSearches)
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.recentSearches.forEach { term ->
                            StudioChip(
                                label = term,
                                selected = false,
                                onClick = { controller.submitSearch(term) },
                            )
                        }
                    }
                }
            }
        } else {
            // Instant Local Fuzzy Matches.
            val localTracks = state.localSearchResults.tracks
            if (localTracks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionHeader(title = "Instant library & fuzzy matches", subtitle = "Ranked live with Sitara FuzzySearch")
                    localTracks.take(6).forEach { track ->
                        StudioTrackRow(
                            track = track,
                            index = null,
                            isCurrent = state.currentTrack?.id == track.id,
                            isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                            isLiked = track.id in state.likedTrackIds,
                            onPlay = { controller.playTrack(track) },
                            onToggleLike = { controller.toggleLike(track) },
                            onPlayNext = { controller.playNext(track) },
                            onAddToQueue = { controller.addToQueue(track) },
                            onStartRadio = { controller.startRadio(track) },
                        )
                    }
                }
            }

            // Live YouTube Music / Catalog Search Results.
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(
                    title = if (state.searchLoading) "Searching ${state.resolverStatus.label}…" else "Catalogue results · ${state.searchFilter.label}",
                )
                val remote = state.remoteSearchResults
                when (state.searchFilter) {
                    SearchFilter.SONGS -> {
                        if (remote.tracks.isEmpty() && !state.searchLoading) {
                            EmptyStageHint("No song matches yet — try another phrase or paste a YouTube URL.")
                        } else {
                            remote.tracks.forEach { track ->
                                StudioTrackRow(
                                    track = track,
                                    index = null,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                                    isLiked = track.id in state.likedTrackIds,
                                    onPlay = { controller.playTracks(remote.tracks, remote.tracks.indexOf(track)) },
                                    onToggleLike = { controller.toggleLike(track) },
                                    onPlayNext = { controller.playNext(track) },
                                    onAddToQueue = { controller.addToQueue(track) },
                                    onStartRadio = { controller.startRadio(track) },
                                )
                            }
                        }
                    }
                    SearchFilter.ALBUMS -> {
                        val list = (remote.albums + state.localSearchResults.albums).distinctBy { it.id }
                        if (list.isEmpty()) {
                            EmptyStageHint("No matching albums found.")
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(list, key = { it.id }) { album ->
                                    ArtworkShelfCard(
                                        title = album.title,
                                        subtitle = album.artist,
                                        artwork = album.artwork,
                                        onClick = { controller.openAlbum(album) },
                                        onQuickPlay = { controller.openAlbum(album) },
                                    )
                                }
                            }
                        }
                    }
                    SearchFilter.ARTISTS -> {
                        val list = (remote.artists + state.localSearchResults.artists).distinctBy { it.id }
                        if (list.isEmpty()) {
                            EmptyStageHint("No matching artists found.")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                list.forEach { artist ->
                                    ArtistCardRow(
                                        artist = artist,
                                        saved = state.savedArtists.any { it.id == artist.id },
                                        onSearch = { controller.submitSearch(artist.name) },
                                        onToggleSave = { controller.toggleSaveArtist(artist) },
                                    )
                                }
                            }
                        }
                    }
                    SearchFilter.PLAYLISTS -> {
                        val list = (remote.playlists + state.localSearchResults.playlists).distinctBy { it.id }
                        if (list.isEmpty()) {
                            EmptyStageHint("No matching playlists found.")
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                items(list, key = { it.id }) { pl ->
                                    ArtworkShelfCard(
                                        title = pl.title,
                                        subtitle = pl.description.ifBlank { pl.curator },
                                        artwork = pl.artwork,
                                        onClick = { controller.openCuratedPlaylist(pl) },
                                        onQuickPlay = { controller.openCuratedPlaylist(pl) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Library Stage (Liked, Albums, Artists, Playlists, Stats + JSON Backup)
// ---------------------------------------------------------------------------

@Composable
private fun LibraryStage(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = strings.navLibrary,
                color = chrome.textPrimary,
                fontSize = 28.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-0.6).sp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StudioPillButton(
                    label = strings.backupExport,
                    icon = DesktopIcons.Export,
                    primary = false,
                    onClick = { pickBackupFile(save = true) { path -> controller.exportBackup(path) } },
                )
                StudioPillButton(
                    label = strings.backupImport,
                    icon = DesktopIcons.Import,
                    primary = false,
                    onClick = { pickBackupFile(save = false) { path -> controller.importBackup(path) } },
                )
            }
        }

        // Sub-section pills.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val tabs = listOf(
                LibrarySection.LIKED to "${strings.likedSongs} (${state.likedTracks.size})",
                LibrarySection.ALBUMS to "${strings.savedAlbums} (${state.savedAlbums.size})",
                LibrarySection.ARTISTS to "${strings.artists} (${state.savedArtists.size})",
                LibrarySection.PLAYLISTS to "${strings.yourPlaylists} (${state.userPlaylists.size})",
                LibrarySection.STATS to strings.listeningStats,
            )
            tabs.forEach { (section, label) ->
                StudioChip(
                    label = label,
                    selected = state.librarySection == section,
                    onClick = { controller.selectLibrarySection(section) },
                )
            }
        }

        when (state.librarySection) {
            LibrarySection.LIKED -> {
                if (state.likedTracks.isEmpty()) {
                    EmptyStageHint("Heart any song to build your Liked Songs collection.")
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        StudioPillButton(
                            label = strings.playAll,
                            icon = DesktopIcons.Play,
                            primary = true,
                            onClick = { controller.playTracks(state.likedTracks, 0) },
                        )
                        StudioPillButton(
                            label = strings.shuffle,
                            icon = DesktopIcons.Shuffle,
                            primary = false,
                            onClick = { controller.playTracks(state.likedTracks.shuffled(), 0) },
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        state.likedTracks.forEachIndexed { idx, track ->
                            StudioTrackRow(
                                track = track,
                                index = idx + 1,
                                isCurrent = state.currentTrack?.id == track.id,
                                isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                                isLiked = true,
                                onPlay = { controller.playTracks(state.likedTracks, idx) },
                                onToggleLike = { controller.toggleLike(track) },
                                onPlayNext = { controller.playNext(track) },
                                onAddToQueue = { controller.addToQueue(track) },
                                onStartRadio = { controller.startRadio(track) },
                            )
                        }
                    }
                }
            }

            LibrarySection.ALBUMS -> {
                if (state.savedAlbums.isEmpty()) {
                    EmptyStageHint("No saved albums yet.")
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(state.savedAlbums, key = { it.id }) { album ->
                            ArtworkShelfCard(
                                title = album.title,
                                subtitle = album.artist,
                                artwork = album.artwork,
                                onClick = { controller.openAlbum(album) },
                                onQuickPlay = { controller.openAlbum(album) },
                            )
                        }
                    }
                }
            }

            LibrarySection.ARTISTS -> {
                if (state.savedArtists.isEmpty()) {
                    EmptyStageHint("No saved artists yet.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.savedArtists.forEach { artist ->
                            ArtistCardRow(
                                artist = artist,
                                saved = true,
                                onSearch = {
                                    controller.navigate(DesktopDestination.SEARCH)
                                    controller.submitSearch(artist.name)
                                },
                                onToggleSave = { controller.toggleSaveArtist(artist) },
                            )
                        }
                    }
                }
            }

            LibrarySection.PLAYLISTS -> {
                if (state.userPlaylists.isEmpty()) {
                    EmptyStageHint("Create playlists from the sidebar or save your active play queue.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.userPlaylists.forEach { pl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .liquidGlass(shape = RoundedCornerShape(16.dp), tint = chrome.cardSurface)
                                    .clickable { controller.selectUserPlaylist(pl.id) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(pl.name, color = chrome.textPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                    Text("${pl.tracks.size} songs", color = chrome.textSecondary, fontSize = 12.sp)
                                }
                                StudioPillButton(
                                    label = strings.playAll,
                                    icon = DesktopIcons.Play,
                                    primary = false,
                                    onClick = { if (pl.tracks.isNotEmpty()) controller.playTracks(pl.tracks, 0) },
                                )
                            }
                        }
                    }
                }
            }

            LibrarySection.STATS -> {
                ListeningStatsPanel(state = state, controller = controller)
            }
        }
    }
}

@Composable
private fun ListeningStatsPanel(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val stats = state.listeningStats
    val dna = state.sonicDna
    val scope = rememberCoroutineScope()

    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatsRange.entries.forEach { range ->
                StudioChip(
                    label = range.label,
                    selected = state.statsRange == range,
                    onClick = { controller.selectStatsRange(range) },
                )
            }
        }

        // Zero-Cloud Taste DNA / Sonic Aura Hero Card.
        SonicDnaHeroCard(
            dna = dna,
            stats = stats,
            rangeLabel = state.statsRange.label,
            onExportPng = {
                scope.launch {
                    val result = withContext(Dispatchers.IO) {
                        runCatching {
                            val req = TasteDnaCardRequest(
                                dna = dna,
                                stats = stats,
                                rangeLabel = state.statsRange.label,
                                accentArgb = chrome.accent.toArgb(),
                                aspect = PosterAspect.PORTRAIT_4_5,
                            )
                            val bytes = DesktopPosterExporter.renderTasteDnaPng(req)
                            DesktopPosterExporter.savePng(bytes, "sonic-dna-${dna.archetype}")
                        }
                    }
                    result.onSuccess { path ->
                        controller.notifyBanner("Saved Sonic DNA PNG: ${path.fileName}")
                    }.onFailure { err ->
                        controller.notifyBanner("DNA export failed: ${err.message ?: "error"}")
                    }
                }
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatMetricCard(
                label = "Total plays",
                value = stats.plays.toString(),
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                label = "Listening time",
                value = formatListening(stats.listenedMs),
                modifier = Modifier.weight(1f),
            )
            StatMetricCard(
                label = "Peak hour",
                value = stats.peakHour?.let { "%02d:00".format(it) } ?: "—",
                modifier = Modifier.weight(1f),
            )
        }

        // 24-hour listening distribution Canvas chart.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(shape = RoundedCornerShape(18.dp), tint = chrome.cardSurface)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "24-hour listening activity",
                color = chrome.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(92.dp),
            ) {
                val maxVal = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                val slot = size.width / 24f
                val barW = (slot * 0.58f).coerceAtLeast(3f)
                stats.listenedByHour.forEachIndexed { hour, ms ->
                    val frac = (ms.toFloat() / maxVal.toFloat()).coerceIn(0f, 1f)
                    val h = (size.height * (0.08f + frac * 0.92f))
                    val x = hour * slot + (slot - barW) / 2f
                    drawRoundRect(
                        color = if (ms > 0L) chrome.accent else chrome.hairline,
                        topLeft = Offset(x, size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:00").forEach { label ->
                    Text(label, color = chrome.textMuted, fontSize = 10.5.sp, fontFamily = FontFamily.Monospace)
                }
            }
        }

        if (stats.topSongs.isNotEmpty()) {
            SectionHeader(title = "Top tracks")
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                stats.topSongs.forEachIndexed { idx, songTotal ->
                    StudioTrackRow(
                        track = songTotal.track,
                        index = idx + 1,
                        isCurrent = state.currentTrack?.id == songTotal.track.id,
                        isPlaying = state.isPlaying && state.currentTrack?.id == songTotal.track.id,
                        isLiked = songTotal.track.id in state.likedTrackIds,
                        trailingMeta = "${songTotal.plays} plays",
                        onPlay = { controller.playTrack(songTotal.track) },
                        onToggleLike = { controller.toggleLike(songTotal.track) },
                        onPlayNext = { controller.playNext(songTotal.track) },
                        onAddToQueue = { controller.addToQueue(songTotal.track) },
                        onStartRadio = { controller.startRadio(songTotal.track) },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    Column(
        modifier = modifier
            .liquidGlass(shape = RoundedCornerShape(18.dp), tint = chrome.cardSurface)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(label, color = chrome.textSecondary, fontSize = 12.sp)
        Text(
            text = value,
            color = chrome.textPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.ExtraBold,
            fontFamily = FontFamily.Monospace,
        )
    }
}

@Composable
private fun SonicDnaHeroCard(
    dna: SonicDna,
    stats: ListeningStats,
    rangeLabel: String,
    onExportPng: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    val secondaryAura = remember(stats.topArtists, chrome.meshSecondary) {
        stats.topArtists.firstOrNull()?.artwork?.colors?.firstOrNull()?.let(::Color) ?: chrome.meshSecondary
    }

    LiquidGlass(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        tint = chrome.cardSurface,
        accentHighlight = chrome.accent,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Luminous 24-hour Sonic Aura Mandala Canvas.
            Box(
                modifier = Modifier.size(156.dp),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val baseR = size.minDimension * 0.28f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                chrome.accent.copy(alpha = 0.34f),
                                secondaryAura.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                            center = Offset(cx, cy),
                            radius = size.minDimension * 0.50f,
                        ),
                        radius = size.minDimension * 0.50f,
                        center = Offset(cx, cy),
                    )
                    drawCircle(
                        color = chrome.accent.copy(alpha = 0.30f),
                        radius = baseR * 1.12f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 1.4f),
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = if (chrome.isDark) 0.14f else 0.35f),
                        radius = baseR * 1.56f,
                        center = Offset(cx, cy),
                        style = Stroke(width = 0.9f),
                    )
                    val maxMs = stats.listenedByHour.maxOrNull()?.coerceAtLeast(1L) ?: 1L
                    stats.listenedByHour.forEachIndexed { hour, ms ->
                        val frac = (ms.toFloat() / maxMs.toFloat()).coerceIn(0.08f, 1f)
                        val angle = (hour / 24.0) * 2.0 * PI - PI / 2.0
                        val r0 = baseR * 1.18f
                        val r1 = r0 + baseR * (0.10f + frac * 0.54f)
                        val petalColor = lerp(chrome.accent, secondaryAura, hour / 24f)
                        drawLine(
                            color = petalColor.copy(alpha = (0.30f + frac * 0.68f).coerceIn(0f, 1f)),
                            start = Offset(cx + (cos(angle) * r0).toFloat(), cy + (sin(angle) * r0).toFloat()),
                            end = Offset(cx + (cos(angle) * r1).toFloat(), cy + (sin(angle) * r1).toFloat()),
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round,
                        )
                    }
                }
                SitaraLogoMark(
                    modifier = Modifier.size(34.dp),
                    color = chrome.textPrimary,
                )
            }

            // Sonic DNA Archetype, Chronotype, Diversity & Export Action.
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(
                            imageVector = DesktopIcons.Dna,
                            contentDescription = null,
                            tint = chrome.accent,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = "ZERO-CLOUD SONIC DNA · ${rangeLabel.uppercase(Locale.US)}",
                            color = chrome.accent,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.2.sp,
                        )
                    }
                    StudioPillButton(
                        label = "Export DNA Card PNG",
                        icon = DesktopIcons.Export,
                        primary = true,
                        onClick = onExportPng,
                    )
                }

                Text(
                    text = dna.archetype,
                    color = chrome.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                )

                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DnaMetaBadge(label = "Chronotype", value = "${dna.chronotype} (${dna.peakHourLabel})")
                    DnaMetaBadge(label = "Sound", value = dna.soundSignature)
                    DnaMetaBadge(label = "Diversity", value = "${dna.diversityScore}/100")
                    DnaMetaBadge(label = "Top Loyalty", value = "${dna.topArtistSharePct}%")
                }

                if (stats.topArtists.isNotEmpty()) {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TOP ARTISTS",
                            color = chrome.textMuted,
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        )
                        stats.topArtists.take(3).forEachIndexed { idx, artist ->
                            val swatch = artist.artwork.colors.firstOrNull()?.let(::Color) ?: chrome.accent
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (chrome.isDark) Color.White.copy(alpha = 0.09f) else chrome.activeGlassFill)
                                    .border(0.6.dp, chrome.hairline, RoundedCornerShape(999.dp))
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                                Text(
                                    text = "${idx + 1}. ${artist.name}",
                                    color = chrome.textPrimary,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${artist.plays}",
                                    color = chrome.textMuted,
                                    fontSize = 10.5.sp,
                                    fontFamily = FontFamily.Monospace,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DnaMetaBadge(
    label: String,
    value: String,
) {
    val chrome = LocalDesktopChrome.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (chrome.isDark) Color.White.copy(alpha = 0.08f) else chrome.activeGlassFill.copy(alpha = 0.85f))
            .border(0.6.dp, chrome.hairline, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = chrome.textMuted, fontSize = 11.sp)
        Text(text = value, color = chrome.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
    }
}

// ---------------------------------------------------------------------------
// Playlists Stage
// ---------------------------------------------------------------------------

@Composable
private fun PlaylistsStage(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    var draftName by remember { mutableStateOf("") }
    val selected = state.userPlaylists.firstOrNull { it.id == state.selectedPlaylistId }
        ?: state.userPlaylists.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text(
            text = strings.navPlaylists,
            color = chrome.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
        )

        // Create playlist inline bar.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .liquidGlass(shape = RoundedCornerShape(14.dp), tint = chrome.cardSurface)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) {
                if (draftName.isEmpty()) {
                    Text("Name a new playlist…", color = chrome.textMuted, fontSize = 13.5.sp)
                }
                BasicTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    textStyle = TextStyle(color = chrome.textPrimary, fontSize = 13.5.sp),
                    cursorBrush = SolidColor(chrome.accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            StudioPillButton(
                label = strings.createPlaylist,
                icon = DesktopIcons.Add,
                primary = true,
                onClick = {
                    if (draftName.isNotBlank()) {
                        controller.createPlaylist(draftName)
                        draftName = ""
                    }
                },
            )
            StudioPillButton(
                label = strings.saveAsPlaylist,
                icon = DesktopIcons.Queue,
                primary = false,
                onClick = { controller.saveQueueAsPlaylist("Queue Mix") },
            )
        }

        if (state.userPlaylists.isNotEmpty()) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.userPlaylists.forEach { pl ->
                    StudioChip(
                        label = "${pl.name} (${pl.tracks.size})",
                        selected = selected?.id == pl.id,
                        onClick = { controller.selectUserPlaylist(pl.id) },
                    )
                }
            }
        }

        if (selected == null) {
            EmptyStageHint("No playlists created yet. Enter a name above or save your active queue.")
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(shape = RoundedCornerShape(18.dp), tint = chrome.cardSurface)
                    .padding(18.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(selected.name, color = chrome.textPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("${selected.tracks.size} songs", color = chrome.textSecondary, fontSize = 13.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton(
                        label = strings.playAll,
                        icon = DesktopIcons.Play,
                        primary = true,
                        onClick = { if (selected.tracks.isNotEmpty()) controller.playTracks(selected.tracks, 0) },
                    )
                    StudioPillButton(
                        label = "Delete",
                        icon = DesktopIcons.Delete,
                        primary = false,
                        onClick = { controller.deletePlaylist(selected.id) },
                    )
                }
            }

            if (selected.tracks.isEmpty()) {
                EmptyStageHint("This playlist is empty — add songs from your library or current queue.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    selected.tracks.forEachIndexed { idx, track ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.weight(1f)) {
                                StudioTrackRow(
                                    track = track,
                                    index = idx + 1,
                                    isCurrent = state.currentTrack?.id == track.id,
                                    isPlaying = state.isPlaying && state.currentTrack?.id == track.id,
                                    isLiked = track.id in state.likedTrackIds,
                                    onPlay = { controller.playTracks(selected.tracks, idx) },
                                    onToggleLike = { controller.toggleLike(track) },
                                    onPlayNext = { controller.playNext(track) },
                                    onAddToQueue = { controller.addToQueue(track) },
                                    onStartRadio = { controller.startRadio(track) },
                                )
                            }
                            SmallIconAction(
                                icon = DesktopIcons.Close,
                                tint = chrome.textMuted,
                                onClick = { controller.removeTrackFromPlaylist(selected.id, idx) },
                            )
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 10-Band Studio Equalizer Stage
// ---------------------------------------------------------------------------

@Composable
private fun EqualizerStage(
    state: DesktopUiState,
    spectrum: FloatArray,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    val eq = state.settings.equaliser
    val bandLabels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Header + Master Toggle + Reset.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = strings.equalizerTitle,
                    color = chrome.textPrimary,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.6).sp,
                )
                Text(
                    text = "31.25 Hz – 16 kHz · ±12 dB peaking bands · ${eq.preset?.label ?: "Custom curve"}",
                    color = chrome.textSecondary,
                    fontSize = 13.sp,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                StudioChip(
                    label = "Signal Path",
                    selected = state.isSignalPathOpen,
                    onClick = controller::openSignalPath,
                )
                StudioTogglePill(
                    label = if (state.settings.pureBypass) "PURE BYPASS" else "Pure Bypass",
                    checked = state.settings.pureBypass,
                    onToggle = controller::togglePureBypass,
                )
                StudioChip(
                    label = strings.reset,
                    selected = false,
                    onClick = controller::resetEqualiser,
                )
                StudioTogglePill(
                    label = if (eq.enabled && !state.settings.pureBypass) "Active" else "Bypass",
                    checked = eq.enabled && !state.settings.pureBypass,
                    onToggle = {
                        if (state.settings.pureBypass) {
                            controller.setPureBypass(false)
                        } else {
                            controller.setEqualiserEnabled(!eq.enabled)
                        }
                    },
                )
            }
        }

        // Preset selector strip.
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            EqualiserPreset.entries.forEach { preset ->
                StudioChip(
                    label = preset.label,
                    selected = eq.enabled && eq.preset == preset,
                    onClick = { controller.selectEqualiserPreset(preset) },
                )
            }
        }

        // Live reactive frequency response curve + harmonic backdrop.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
                .padding(horizontal = 18.dp, vertical = 14.dp),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Studio dB graticule (+12, +6, 0, -6, -12).
                listOf(0.05f, 0.275f, 0.5f, 0.725f, 0.95f).forEachIndexed { idx, frac ->
                    val y = h * frac
                    drawLine(
                        color = if (idx == 2) chrome.hairline else chrome.hairline.copy(alpha = 0.45f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (idx == 2) 1.2f else 0.7f,
                    )
                }

                // Subtle real-time spectrum shadow behind curve.
                if (spectrum.isNotEmpty()) {
                    val slot = w / spectrum.size
                    val bw = (slot * 0.45f).coerceAtLeast(2f)
                    spectrum.forEachIndexed { idx, e ->
                        val bh = h * 0.42f * e.coerceIn(0.04f, 1f)
                        drawRoundRect(
                            color = chrome.accent.copy(alpha = 0.14f),
                            topLeft = Offset(idx * slot + (slot - bw) / 2f, h - bh),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(2f, 2f),
                        )
                    }
                }

                // Smooth spline curve across the 10 bands + preamp.
                val points = eq.bandsDb.mapIndexed { idx, db ->
                    val x = (idx.toFloat() / (EqualiserSettings.BAND_COUNT - 1)) * w
                    val effective = if (eq.enabled) (db + eq.preampDb * 0.35f).coerceIn(-12f, 12f) else 0f
                    val y = midY - (effective / 12f) * (h * 0.42f)
                    Offset(x, y)
                }

                val curvePath = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val cx = (p0.x + p1.x) / 2f
                        cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                    }
                }

                val fillPath = Path().apply {
                    addPath(curvePath)
                    lineTo(points.last().x, h)
                    lineTo(points.first().x, h)
                    close()
                }

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            chrome.accent.copy(alpha = if (eq.enabled) 0.28f else 0.08f),
                            Color.Transparent,
                        ),
                    ),
                )
                drawPath(
                    path = curvePath,
                    color = if (eq.enabled) chrome.accent else chrome.textMuted,
                    style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                )
                points.forEach { pt ->
                    drawCircle(
                        color = if (eq.enabled) chrome.accent else chrome.textMuted,
                        radius = 4.2f,
                        center = pt,
                    )
                    drawCircle(color = chrome.cardSurface, radius = 1.8f, center = pt)
                }
            }
        }

        // Interactive 10-Band Vertical Faders + Preamp Console.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
                .padding(horizontal = 16.dp, vertical = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            VerticalGainFader(
                label = strings.preamp,
                valueDb = eq.preampDb,
                accent = chrome.accent,
                highlighted = true,
                onChange = controller::setEqualiserPreamp,
                modifier = Modifier.weight(1.1f),
            )
            Box(
                modifier = Modifier
                    .padding(horizontal = 8.dp)
                    .width(0.6.dp)
                    .height(172.dp)
                    .background(chrome.hairline),
            )
            eq.bandsDb.forEachIndexed { index, db ->
                VerticalGainFader(
                    label = bandLabels[index],
                    valueDb = db,
                    accent = chrome.accent,
                    highlighted = false,
                    onChange = { controller.setEqualiserBand(index, it) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Spatial Soundstage & Analog Warmth Studio Rack.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Stereo Soundstage", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${(eq.spatialWidth * 100f).roundToInt()}%", color = chrome.accent, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                }
                LiquidGlassCapsuleSlider(
                    value = eq.spatialWidth,
                    onValueChange = { controller.setEqualiserSpatialWidth((it * 20f).roundToInt() / 20f) },
                    darkSurface = chrome.isDark,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Analog Warmth", color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
                    Text("${(eq.bassWarmth * 100f).roundToInt()}%", color = chrome.accent, fontSize = 12.5.sp, fontFamily = FontFamily.Monospace)
                }
                LiquidGlassCapsuleSlider(
                    value = eq.bassWarmth,
                    onValueChange = { controller.setEqualiserBassWarmth((it * 20f).roundToInt() / 20f) },
                    darkSurface = chrome.isDark,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // Playback Speed, Pitch Semitones & Sleep Timer Studio Rack.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Speed & Pitch card.
            Column(
                modifier = Modifier
                    .weight(1.2f)
                    .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Speed & Pitch", color = chrome.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    if (!state.tuning.isDefault) {
                        StudioChip(label = "Reset", selected = false, onClick = controller::resetPlaybackTuning)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Speed", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    listOf(0.75f, 1.0f, 1.25f, 1.5f, 2.0f).forEach { spd ->
                        StudioChip(
                            label = "${spd}x",
                            selected = abs(state.tuning.speed - spd) < 0.02f,
                            onClick = { controller.setPlaybackSpeed(spd) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Pitch", color = chrome.textSecondary, fontSize = 12.sp, modifier = Modifier.width(48.dp))
                    StudioChip(
                        label = "-1 st",
                        selected = false,
                        onClick = { controller.setPitchSemitones(state.tuning.semitones - 1) },
                    )
                    Text(
                        text = if (state.tuning.semitones == 0) "0 semitones" else String.format(Locale.US, "%+d semitones", state.tuning.semitones),
                        color = chrome.textPrimary,
                        fontSize = 12.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.SemiBold,
                    )
                    StudioChip(
                        label = "+1 st",
                        selected = false,
                        onClick = { controller.setPitchSemitones(state.tuning.semitones + 1) },
                    )
                }
            }

            // Sleep Timer card.
            Column(
                modifier = Modifier
                    .weight(1f)
                    .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Icon(DesktopIcons.Timer, contentDescription = null, tint = chrome.accent, modifier = Modifier.size(16.dp))
                        Text("Sleep Timer", color = chrome.textPrimary, fontSize = 14.5.sp, fontWeight = FontWeight.Bold)
                    }
                    state.sleepTimerRemainingSeconds?.let { rem ->
                        Text(
                            text = "${rem / 60}:${"%02d".format(rem % 60)}",
                            color = chrome.accent,
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    StudioChip(
                        label = "Off",
                        selected = state.sleepTimerRemainingSeconds == null,
                        onClick = controller::cancelSleepTimer,
                    )
                    listOf(15, 30, 45, 60).forEach { mins ->
                        StudioChip(
                            label = "${mins}m",
                            selected = false,
                            onClick = { controller.startSleepTimer(mins) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VerticalGainFader(
    label: String,
    valueDb: Int,
    accent: Color,
    highlighted: Boolean,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    var trackHeightPx by remember { mutableFloatStateOf(160f) }

    fun yToDb(y: Float): Int {
        val frac = (1f - (y / trackHeightPx).coerceIn(0f, 1f))
        return ((frac * 24f) - 12f).roundToInt().coerceIn(-EqualiserSettings.MAX_GAIN_DB, EqualiserSettings.MAX_GAIN_DB)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = if (valueDb > 0) "+$valueDb" else valueDb.toString(),
            color = if (valueDb != 0) accent else chrome.textSecondary,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier = Modifier
                .width(34.dp)
                .height(156.dp)
                .pointerHoverIcon(PointerIcon.Hand)
                .onSizeChanged { trackHeightPx = it.height.coerceAtLeast(1).toFloat() }
                .pointerInput(Unit) {
                    detectTapGestures { offset -> onChange(yToDb(offset.y)) }
                }
                .pointerInput(Unit) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        onChange(yToDb(change.position.y))
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val pad = 10f
                val top = pad
                val bottom = size.height - pad
                val midY = (top + bottom) / 2f
                val norm = ((valueDb + 12f) / 24f).coerceIn(0f, 1f)
                val thumbY = bottom - norm * (bottom - top)

                // Translucent glass groove.
                drawLine(
                    color = if (chrome.isDark) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.12f),
                    start = Offset(cx, top),
                    end = Offset(cx, bottom),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round,
                )
                // Zero-dB tick.
                drawLine(
                    color = chrome.textMuted.copy(alpha = 0.45f),
                    start = Offset(cx - 8f, midY),
                    end = Offset(cx + 8f, midY),
                    strokeWidth = 1f,
                )
                // Active gain fill from 0 dB center to knob.
                drawLine(
                    color = if (highlighted) accent.copy(alpha = 0.90f) else Color.White.copy(alpha = if (chrome.isDark) 0.86f else 0.78f),
                    start = Offset(cx, midY),
                    end = Offset(cx, thumbY),
                    strokeWidth = 4.5f,
                    cap = StrokeCap.Round,
                )
                // Tactile Liquid Glass fader cap.
                drawRoundRect(
                    color = if (highlighted && valueDb != 0) accent else chrome.textPrimary,
                    topLeft = Offset(cx - 10f, thumbY - 5.5f),
                    size = Size(20f, 11f),
                    cornerRadius = CornerRadius(5.5f, 5.5f),
                )
            }
        }
        Text(
            text = label,
            color = if (highlighted) chrome.textPrimary else chrome.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------------------
// Settings Stage
// ---------------------------------------------------------------------------

@Composable
private fun SettingsStage(
    state: DesktopUiState,
    controller: DesktopController,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    val settings = state.settings

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Text(
            text = strings.settingsTitle,
            color = chrome.textPrimary,
            fontSize = 28.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-0.6).sp,
        )

        // Appearance card.
        SettingsCard(title = strings.appearance) {
            SettingsRow(title = "Theme mode", subtitle = "Dark obsidian, warm daylight, or system") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(DarkMode.DARK to "Dark", DarkMode.LIGHT to "Light", DarkMode.SYSTEM to "System").forEach { (mode, label) ->
                        StudioChip(
                            label = label,
                            selected = settings.darkMode == mode,
                            onClick = { controller.setDarkMode(mode) },
                        )
                    }
                }
            }
            SettingsRow(title = "Pure Black AMOLED", subtitle = "True #000000 canvas & suppresses backdrop washes") {
                StudioTogglePill(
                    label = if (settings.pureBlack) "ON" else "OFF",
                    checked = settings.pureBlack,
                    onToggle = { controller.setPureBlack(!settings.pureBlack) },
                )
            }
            SettingsRow(title = "Dynamic artwork surfaces", subtitle = "Subtly tint desktop chrome from the playing cover") {
                StudioTogglePill(
                    label = if (settings.artworkColorsAcrossApp) "ON" else "OFF",
                    checked = settings.artworkColorsAcrossApp,
                    onToggle = { controller.setArtworkColorsAcrossApp(!settings.artworkColorsAcrossApp) },
                )
            }
            SettingsRow(title = "Reduced motion", subtitle = "Snaps colour washes and panel transitions") {
                StudioTogglePill(
                    label = if (settings.reducedMotion) "ON" else "OFF",
                    checked = settings.reducedMotion,
                    onToggle = { controller.setReducedMotion(!settings.reducedMotion) },
                )
            }
        }

        // All 7 Sitara Palettes with live dual-tone swatches.
        SettingsCard(title = strings.palettes) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Palette.entries.forEach { palette ->
                    val selected = state.activePalette == palette
                    val (surfaceSwatch, accentSwatch) = palettePreviewSwatch(palette, chrome.isDark)
                    Column(
                        modifier = Modifier
                            .width(124.dp)
                            .liquidGlass(
                                shape = RoundedCornerShape(16.dp),
                                tint = if (selected) chrome.activeGlassFill else chrome.cardElevated,
                                accentHighlight = if (selected) chrome.accent else null,
                            )
                            .clickable { controller.selectPalette(palette) }
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(surfaceSwatch)
                                    .border(0.8.dp, chrome.hairline, CircleShape),
                            )
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(accentSwatch),
                            )
                        }
                        Text(
                            text = palette.label,
                            color = if (selected) chrome.accent else chrome.textPrimary,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Audio & Playback card.
        SettingsCard(title = strings.playbackAudio) {
            SettingsRow(title = "Streaming audio quality", subtitle = "Applies to YouTube Music audio resolution") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AudioQuality.entries.forEach { quality ->
                        StudioChip(
                            label = quality.label,
                            selected = settings.wifiQuality == quality,
                            onClick = { controller.setAudioQuality(quality) },
                        )
                    }
                }
            }
            SettingsRow(
                title = "Pure Bypass · Direct Signal Path",
                subtitle = "Bypasses all Sitara lavfi EQ, Spatial Soundstage, Analog Warmth, and AutoMix filters",
            ) {
                StudioTogglePill(
                    label = if (settings.pureBypass) "PURE" else "OFF",
                    checked = settings.pureBypass,
                    onToggle = controller::togglePureBypass,
                )
            }
            SettingsRow(title = "Automix", subtitle = "Tempo and loudness-matched transitions between tracks") {
                StudioTogglePill(
                    label = if (settings.automix) "ON" else "OFF",
                    checked = settings.automix,
                    onToggle = { controller.setAutomix(!settings.automix) },
                )
            }
            SettingsRow(title = "Crossfade", subtitle = "${settings.crossfadeSeconds}s overlap between songs") {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(0, 3, 6, 9, SitaraSettings.MAX_CROSSFADE_SECONDS).forEach { sec ->
                        StudioChip(
                            label = if (sec == 0) "Off" else "${sec}s",
                            selected = settings.crossfadeSeconds == sec,
                            onClick = { controller.setCrossfadeSeconds(sec) },
                        )
                    }
                }
            }
            SettingsRow(title = strings.transliteration, subtitle = "Show offline Romanized reading beneath non-Latin lyrics") {
                StudioTogglePill(
                    label = if (state.transliterationEnabled) "ON" else "OFF",
                    checked = state.transliterationEnabled,
                    onToggle = controller::toggleTransliteration,
                )
            }
        }

        // Language & Backup card.
        SettingsCard(title = "${strings.language} & Backup") {
            SettingsRow(title = strings.language, subtitle = "Updates navigation and studio labels immediately") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DesktopLanguage.entries.forEach { lang ->
                        StudioChip(
                            label = lang.nativeLabel,
                            selected = state.language == lang,
                            onClick = { controller.setLanguage(lang) },
                        )
                    }
                }
            }
            SettingsRow(
                title = "Sitara Android-compatible JSON backup",
                subtitle = "Export or restore likes, playlists, play history, and settings",
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudioPillButton(
                        label = strings.backupExport,
                        icon = DesktopIcons.Export,
                        primary = false,
                        onClick = { pickBackupFile(save = true) { path -> controller.exportBackup(path) } },
                    )
                    StudioPillButton(
                        label = strings.backupImport,
                        icon = DesktopIcons.Import,
                        primary = false,
                        onClick = { pickBackupFile(save = false) { path -> controller.importBackup(path) } },
                    )
                }
            }
        }

        // Keyboard Shortcuts Reference Grid.
        SettingsCard(title = strings.shortcuts) {
            val shortcuts = listOf(
                "Space" to "Play / Pause playback",
                "⌘K / Ctrl+K" to "Open Spotlight Command Palette",
                "← / →" to "Seek backward / forward 5 seconds",
                "L" to "Open Karaoke Lyrics panel",
                "Q" to "Open Up Next Queue panel",
                "E" to "Open 10-Band Studio Equalizer",
                "F" to "Toggle Full-Screen Cinema Stage",
                "S" to "Toggle Queue Shuffle",
                "R" to "Cycle Repeat (Off / All / One)",
                "M" to "Mute / Unmute audio",
                "Esc" to "Close Command Palette or Cinema Stage",
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                shortcuts.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        pair.forEach { (keys, desc) ->
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (chrome.isDark) Color.White.copy(alpha = 0.07f) else chrome.activeGlassFill.copy(alpha = 0.8f))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(desc, color = chrome.textSecondary, fontSize = 12.sp)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(chrome.cardSurface)
                                        .border(0.5.dp, chrome.hairline, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Text(
                                        text = keys,
                                        color = chrome.accent,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(20.dp), tint = chrome.cardSurface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(title, color = chrome.textPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.Bold)
        content()
    }
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    trailing: @Composable () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, color = chrome.textPrimary, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = chrome.textSecondary, fontSize = 12.sp)
        }
        trailing()
    }
}

// ---------------------------------------------------------------------------
// Right Collapsible Context Panel (Karaoke Lyrics | Up Next | Orbit Visualizer)
// ---------------------------------------------------------------------------

@Composable
private fun RightContextPanel(
    state: DesktopUiState,
    spectrum: FloatArray,
    controller: DesktopController,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    val strings = LocalDesktopStrings.current
    val avgEnergy = remember(spectrum) {
        if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f)
    }

    LiquidGlass(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        tint = chrome.panelGlass,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Travelling Desktop Liquid Glass Tab Lens with spring offset & elastic stretch.
            DesktopGlassSegmentedTabs(
                items = listOf(
                    GlassTabItem(RightPanelTab.LYRICS, strings.lyricsTab, DesktopIcons.Lyrics),
                    GlassTabItem(RightPanelTab.QUEUE, strings.queueTab, DesktopIcons.Queue),
                    GlassTabItem(RightPanelTab.VISUALIZER, strings.visualizerTab, DesktopIcons.Visualizer),
                ),
                selected = state.rightPanelTab,
                onSelect = controller::selectRightPanelTab,
            )

            when (state.rightPanelTab) {
                RightPanelTab.LYRICS -> {
                    // Ultra-clean single-row Liquid Glass toggle chip header (zero stacked toolbars).
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CompactGlassToggleChip(
                            label = if (state.transliterationEnabled) "Aa On" else "Aa",
                            selected = state.transliterationEnabled,
                            onClick = controller::toggleTransliteration,
                        )

                        // Unified single-capsule timing offset adjuster.
                        Row(
                            modifier = Modifier
                                .liquidGlass(
                                    shape = RoundedCornerShape(999.dp),
                                    tint = if (chrome.isDark) Color.White.copy(alpha = 0.08f) else chrome.activeGlassFill.copy(alpha = 0.72f),
                                    accentHighlight = if (state.settings.lyricsOffsetMs != 0L) chrome.accent else null,
                                    showSheen = false,
                                )
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "−",
                                color = chrome.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { controller.adjustLyricsOffset(-500L) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                            val sec = state.settings.lyricsOffsetMs / 1_000.0
                            Text(
                                text = if (state.settings.lyricsOffsetMs == 0L) "0.0s" else String.format(Locale.US, "%+.1fs", sec),
                                color = if (state.settings.lyricsOffsetMs != 0L) chrome.accent else chrome.textPrimary,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = controller::resetLyricsOffset)
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                            )
                            Text(
                                text = "+",
                                color = chrome.textSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { controller.adjustLyricsOffset(500L) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 7.dp, vertical = 3.dp),
                            )
                        }

                        CompactGlassToggleChip(
                            label = "Poster",
                            selected = state.isPosterStudioOpen,
                            onClick = controller::openPosterStudio,
                        )

                        if (state.lyricsMatches.size > 1) {
                            val currentIdx = state.lyricsMatches.indexOfFirst {
                                it.lyrics.source == state.lyrics.source
                            }.coerceAtLeast(0)
                            val activeMatch = state.lyricsMatches[currentIdx]
                            val nextMatch = state.lyricsMatches[(currentIdx + 1) % state.lyricsMatches.size]
                            CompactGlassToggleChip(
                                label = "${activeMatch.lyrics.source ?: activeMatch.providerId} ↻",
                                selected = false,
                                onClick = { controller.selectLyricsProvider(nextMatch.providerId) },
                            )
                        }
                    }

                    KaraokeLyricsView(
                        lyrics = state.lyrics,
                        transliteratedLines = state.transliteratedLines,
                        transliterationEnabled = state.transliterationEnabled,
                        positionMs = state.positionMs,
                        offsetMs = state.settings.lyricsOffsetMs,
                        accent = chrome.accent,
                        isLoading = state.lyricsLoading,
                        cinemaMode = false,
                        onSeekToLine = controller::seekToLyricLine,
                        modifier = Modifier.weight(1f),
                    )
                }

                RightPanelTab.QUEUE -> {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CompactGlassToggleChip(label = strings.shuffle, selected = state.queue.shuffled, onClick = { controller.shuffleUpNext() })
                        CompactGlassToggleChip(label = strings.dedupe, selected = false, onClick = { controller.dedupeQueue() })
                        CompactGlassToggleChip(label = strings.saveAsPlaylist, selected = false, onClick = { controller.saveQueueAsPlaylist("Queue Mix") })
                        state.currentTrack?.let { current ->
                            CompactGlassToggleChip(label = "Radio", selected = false, onClick = { controller.startRadio(current) })
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        itemsIndexed(state.queue.entries, key = { _, entry -> entry.uid }) { idx, entry ->
                            val isCurrent = idx == state.queue.currentIndex
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCurrent) chrome.activeGlassFill else Color.Transparent)
                                    .clickable { controller.jumpToQueueIndex(idx) }
                                    .pointerHoverIcon(PointerIcon.Hand)
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                DesktopArtworkSurface(
                                    artwork = entry.track.artwork,
                                    cornerRadius = 8.dp,
                                    modifier = Modifier.size(38.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.track.title,
                                        color = if (isCurrent) chrome.accent else chrome.textPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = entry.track.artist + if (entry.fromRadio) " · Radio" else "",
                                        color = chrome.textSecondary,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (idx > 0) {
                                    SmallIconAction(
                                        icon = DesktopIcons.ArrowUp,
                                        tint = chrome.textMuted,
                                        onClick = { controller.moveQueueItem(idx, idx - 1) },
                                    )
                                }
                                SmallIconAction(
                                    icon = DesktopIcons.Close,
                                    tint = chrome.textMuted,
                                    onClick = { controller.removeFromQueue(idx) },
                                )
                            }
                        }
                    }
                }

                RightPanelTab.VISUALIZER -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .liquidGlass(
                                shape = RoundedCornerShape(20.dp),
                                tint = if (chrome.isPureBlack) DesktopColors.PureBlack else Color(0xFF0A0B12).copy(alpha = 0.48f),
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        OrbitalSpectrumVisualizer(
                            spectrum = spectrum,
                            accent = chrome.accent,
                            secondaryAccent = chrome.stageAccent,
                            isPlaying = state.isPlaying,
                            showBottomBars = true,
                            modifier = Modifier.fillMaxSize(),
                        )
                        state.currentTrack?.let { current ->
                            Column(modifier = Modifier.fillMaxSize()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(0.68f),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    NowPlayingArtworkCard(
                                        artwork = current.artwork,
                                        size = 128.dp,
                                        cornerRadius = 18.dp,
                                        isPlaying = state.isPlaying,
                                        audioEnergy = avgEnergy,
                                        pausedScale = 0.92f,
                                        modifier = Modifier
                                            .clickable(onClick = controller::toggleCinemaStage)
                                            .pointerHoverIcon(PointerIcon.Hand),
                                    )
                                }
                                Spacer(Modifier.weight(0.32f))
                            }
                        }
                    }

                    // Audio Telemetry & Signal Path Readout Card.
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .liquidGlass(
                                shape = RoundedCornerShape(16.dp),
                                tint = chrome.cardSurface,
                                accentHighlight = if (state.settings.pureBypass) DesktopColors.Success else null,
                            )
                            .clickable(onClick = controller::openSignalPath)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = state.currentTrack?.title ?: "Standby",
                                color = chrome.textPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = state.signalPath.compactBadge,
                                color = if (state.settings.pureBypass) DesktopColors.Success else chrome.accent,
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                            )
                        }
                        Text(
                            text = listOfNotNull(
                                DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath),
                                state.backendKind.label,
                                if (state.settings.pureBypass) {
                                    "Pure Bypass"
                                } else if (state.settings.equaliser.enabled) {
                                    "EQ ${state.settings.equaliser.preset?.label ?: "Custom"}"
                                } else {
                                    "EQ Flat"
                                },
                            ).joinToString(" · "),
                            color = chrome.textSecondary,
                            fontSize = 11.sp,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactGlassToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier
            .liquidGlass(
                shape = RoundedCornerShape(999.dp),
                tint = when {
                    selected -> chrome.accent.copy(alpha = 0.22f)
                    chrome.isDark -> Color.White.copy(alpha = 0.07f)
                    else -> chrome.activeGlassFill.copy(alpha = 0.65f)
                },
                accentHighlight = if (selected) chrome.accent else null,
                showSheen = false,
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(
            text = label,
            color = if (selected) chrome.accent else chrome.textSecondary,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

// ---------------------------------------------------------------------------
// Bottom Floating Liquid Glass Transport Capsule
// ---------------------------------------------------------------------------

@Composable
private fun MixTransitionDeckPill(
    transition: DesktopMixTransition,
    onInspectSignalPath: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        LiquidGlass(
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .clickable(onClick = onInspectSignalPath)
                .pointerHoverIcon(PointerIcon.Hand),
            shape = RoundedCornerShape(999.dp),
            tint = chrome.dockGlass,
            accentHighlight = chrome.accent,
            showSheen = false,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = DesktopIcons.Mix,
                    contentDescription = null,
                    tint = chrome.accent,
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "AUTOMIX · ${transition.blend.fromBpm} → ${transition.blend.toBpm} BPM · ${transition.blend.bars} BARS",
                    color = chrome.accent,
                    fontSize = 10.5.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.6.sp,
                )
                Text(
                    text = "${transition.outgoingTitle} ⇄ ${transition.incomingTitle}",
                    color = chrome.textPrimary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Dual crossing equal-power curve mini indicator.
                Canvas(modifier = Modifier.width(56.dp).height(12.dp)) {
                    val w = size.width
                    val h = size.height
                    val p = transition.progress.coerceIn(0f, 1f)
                    drawLine(
                        color = chrome.textMuted.copy(alpha = 0.35f),
                        start = Offset(0f, h / 2f),
                        end = Offset(w, h / 2f),
                        strokeWidth = 3f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = chrome.accent,
                        start = Offset(0f, h / 2f),
                        end = Offset(w * p, h / 2f),
                        strokeWidth = 3.5f,
                        cap = StrokeCap.Round,
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 3.5f,
                        center = Offset(w * p, h / 2f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomTransportDock(
    state: DesktopUiState,
    controller: DesktopController,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalDesktopChrome.current
    val track = state.currentTrack
    val transportGlyphColor = if (chrome.isDark) Color.White else chrome.textPrimary
    val pure = state.settings.pureBypass
    val signalBadgeText = DesktopSignalPathBuilder.dockBadgeText(state.streamFormat, state.signalPath)

    LiquidGlass(
        modifier = modifier.height(86.dp),
        shape = RoundedCornerShape(24.dp),
        tint = chrome.dockGlass,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Left: Now Playing Cover (with subtle ambient glow & spring scale) + Meta + Like.
            Row(
                modifier = Modifier.weight(0.25f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (track != null) {
                    NowPlayingArtworkCard(
                        artwork = track.artwork,
                        size = 52.dp,
                        cornerRadius = 12.dp,
                        isPlaying = state.isPlaying,
                        pausedScale = 0.92f,
                        modifier = Modifier
                            .clickable(onClick = controller::toggleCinemaStage)
                            .pointerHoverIcon(PointerIcon.Hand),
                    )
                } else {
                    LiquidGlass(
                        modifier = Modifier.size(52.dp),
                        shape = RoundedCornerShape(12.dp),
                        tint = chrome.activeGlassFill,
                        showSheen = false,
                        contentAlignment = Alignment.Center,
                    ) {
                        SitaraLogoMark(modifier = Modifier.size(22.dp), color = chrome.accent)
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track?.title ?: "Sitara Desktop",
                        color = chrome.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .clickable { if (track != null) controller.toggleCinemaStage() }
                            .pointerHoverIcon(PointerIcon.Hand),
                    )
                    Text(
                        text = track?.artist ?: "Select any track to listen",
                        color = chrome.textSecondary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                if (track != null) {
                    val liked = track.id in state.likedTrackIds
                    BorderlessTransportButton(
                        icon = if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
                        contentDescription = "Like",
                        tint = if (liked) chrome.accent else chrome.textSecondary,
                        iconSize = 17.dp,
                        touchSize = 34.dp,
                        onClick = { controller.toggleLike(track) },
                    )
                }
            }

            // Center: Borderless pure-white floating transport glyphs + Liquid Glass capsule scrubber.
            Column(
                modifier = Modifier.weight(0.39f),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    BorderlessTransportButton(
                        icon = DesktopIcons.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.queue.shuffled) chrome.accent else chrome.textSecondary,
                        iconSize = 16.dp,
                        touchSize = 34.dp,
                        activeDotColor = if (state.queue.shuffled) chrome.accent else null,
                        onClick = { controller.toggleShuffle() },
                    )
                    BorderlessTransportButton(
                        icon = DesktopIcons.Previous,
                        contentDescription = "Previous",
                        tint = transportGlyphColor,
                        iconSize = 21.dp,
                        touchSize = 38.dp,
                        onClick = { controller.previous() },
                    )
                    BorderlessTransportButton(
                        icon = if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play,
                        contentDescription = if (state.isPlaying) "Pause" else "Play",
                        tint = transportGlyphColor,
                        iconSize = 28.dp,
                        touchSize = 44.dp,
                        onClick = controller::togglePlayPause,
                    )
                    BorderlessTransportButton(
                        icon = DesktopIcons.Next,
                        contentDescription = "Next",
                        tint = transportGlyphColor,
                        iconSize = 21.dp,
                        touchSize = 38.dp,
                        onClick = controller::next,
                    )
                    BorderlessTransportButton(
                        icon = DesktopIcons.Repeat,
                        contentDescription = "Repeat",
                        tint = if (state.queue.repeatMode != RepeatMode.OFF) chrome.accent else chrome.textSecondary,
                        iconSize = 16.dp,
                        touchSize = 34.dp,
                        activeDotColor = if (state.queue.repeatMode != RepeatMode.OFF) chrome.accent else null,
                        badgeText = if (state.queue.repeatMode == RepeatMode.ONE) "1" else null,
                        onClick = controller::cycleRepeatMode,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = formatDuration(state.positionMs),
                        color = chrome.textMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    LiquidGlassScrubber(
                        positionMs = state.positionMs,
                        durationMs = state.durationMs,
                        onSeek = controller::seekTo,
                        darkSurface = chrome.isDark,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = formatDuration(state.durationMs),
                        color = chrome.textMuted,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                }
            }

            // Right: Tappable Signal-Path Badge, Sleep timer, EQ, Panel Toggle, Volume Capsule, Cinema Stage Expand.
            Row(
                modifier = Modifier.weight(0.36f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                // Tappable Liquid Glass Signal-Path badge (`OPUS 160k · DSP` / `PURE`).
                Row(
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .liquidGlass(
                            shape = RoundedCornerShape(999.dp),
                            tint = chrome.activeGlassFill,
                            accentHighlight = if (pure) DesktopColors.Success else chrome.accent,
                            showSheen = false,
                        )
                        .clickable(onClick = controller::openSignalPath)
                        .pointerHoverIcon(PointerIcon.Hand)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (pure) DesktopColors.Success else chrome.accent),
                    )
                    Text(
                        text = signalBadgeText,
                        color = chrome.textPrimary,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                state.sleepTimerRemainingSeconds?.let { rem ->
                    Box(
                        modifier = Modifier
                            .padding(end = 6.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .background(chrome.accentSoft)
                            .clickable(onClick = controller::cancelSleepTimer)
                            .pointerHoverIcon(PointerIcon.Hand)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = "${rem / 60}:${"%02d".format(rem % 60)}",
                            color = chrome.accent,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                BorderlessTransportButton(
                    icon = DesktopIcons.Equaliser,
                    contentDescription = "Equalizer",
                    tint = if ((state.settings.equaliser.enabled && !pure) || state.destination == DesktopDestination.EQUALIZER) {
                        chrome.accent
                    } else {
                        chrome.textSecondary
                    },
                    iconSize = 16.dp,
                    touchSize = 30.dp,
                    onClick = { controller.navigate(DesktopDestination.EQUALIZER) },
                )
                Spacer(Modifier.width(2.dp))
                BorderlessTransportButton(
                    icon = DesktopIcons.PanelRight,
                    contentDescription = "Toggle Context Panel",
                    tint = if (state.isRightPanelOpen) chrome.accent else chrome.textSecondary,
                    iconSize = 16.dp,
                    touchSize = 30.dp,
                    onClick = controller::toggleRightPanel,
                )
                Spacer(Modifier.width(3.dp))
                BorderlessTransportButton(
                    icon = if (state.muted || state.volume == 0f) DesktopIcons.VolumeMute else DesktopIcons.Volume,
                    contentDescription = "Mute",
                    tint = chrome.textSecondary,
                    iconSize = 16.dp,
                    touchSize = 30.dp,
                    onClick = controller::toggleMute,
                )
                Spacer(Modifier.width(3.dp))
                LiquidGlassCapsuleSlider(
                    value = if (state.muted) 0f else state.volume,
                    onValueChange = controller::setVolume,
                    darkSurface = chrome.isDark,
                    restingHeight = 4.dp,
                    activeHeight = 6.5.dp,
                    modifier = Modifier.width(74.dp),
                )
                Spacer(Modifier.width(8.dp))
                LiquidGlass(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .clickable(onClick = controller::toggleCinemaStage)
                        .pointerHoverIcon(PointerIcon.Hand),
                    shape = CircleShape,
                    tint = chrome.activeGlassFill,
                    showSheen = false,
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = DesktopIcons.Fullscreen,
                        contentDescription = "Full-Screen Cinema Stage",
                        tint = chrome.textPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Shared Star & Orbit Micro-Components
// ---------------------------------------------------------------------------

@Composable
private fun SectionHeader(title: String, subtitle: String? = null) {
    val chrome = LocalDesktopChrome.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = title,
            color = chrome.textPrimary,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.3).sp,
        )
        if (subtitle != null) {
            Text(text = subtitle, color = chrome.textMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun StudioTrackRow(
    track: Track,
    index: Int?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    trailingMeta: String? = null,
    onPlay: () -> Unit,
    onToggleLike: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onStartRadio: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(
                when {
                    isCurrent -> chrome.activeGlassFill
                    hovered -> if (chrome.isDark) Color.White.copy(alpha = 0.07f) else chrome.activeGlassFill.copy(alpha = 0.72f)
                    else -> Color.Transparent
                },
            )
            .hoverable(interaction)
            .clickable(onClick = onPlay)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (index != null) {
            Text(
                text = index.toString(),
                color = if (isCurrent) chrome.accent else chrome.textMuted,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.width(22.dp),
            )
        }
        DesktopArtworkSurface(
            artwork = track.artwork,
            cornerRadius = 8.dp,
            modifier = Modifier.size(42.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) chrome.accent else chrome.textPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                color = chrome.textSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hovered) {
            SmallIconAction(icon = DesktopIcons.Radio, tint = chrome.textSecondary, onClick = onStartRadio)
            SmallIconAction(icon = DesktopIcons.Add, tint = chrome.textSecondary, onClick = onAddToQueue)
            SmallIconAction(icon = DesktopIcons.Queue, tint = chrome.textSecondary, onClick = onPlayNext)
        }
        SmallIconAction(
            icon = if (isLiked) DesktopIcons.HeartFilled else DesktopIcons.Heart,
            tint = if (isLiked) chrome.accent else chrome.textMuted,
            onClick = onToggleLike,
        )
        Text(
            text = trailingMeta ?: if (isPlaying) "NOW" else formatDuration(track.durationMs),
            color = if (isPlaying) chrome.accent else chrome.textMuted,
            fontSize = 11.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = if (isPlaying) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

@Composable
private fun ArtistCardRow(
    artist: Artist,
    saved: Boolean,
    onSearch: () -> Unit,
    onToggleSave: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(16.dp), tint = chrome.cardSurface)
            .clickable(onClick = onSearch)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DesktopArtworkSurface(artwork = artist.artwork, cornerRadius = 24.dp, modifier = Modifier.size(44.dp))
        Text(
            text = artist.name,
            color = chrome.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        StudioChip(label = if (saved) "Following" else "Follow", selected = saved, onClick = onToggleSave)
    }
}

@Composable
private fun StudioChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier
            .liquidGlass(
                shape = RoundedCornerShape(999.dp),
                tint = if (selected) chrome.activeGlassFill else chrome.cardSurface,
                accentHighlight = if (selected) chrome.accent else null,
                showSheen = false,
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            text = label,
            color = if (selected) chrome.accent else chrome.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun StudioPillButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    onClick: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Row(
        modifier = Modifier
            .then(
                if (primary) {
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(chrome.accent)
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                } else {
                    Modifier.liquidGlass(
                        shape = RoundedCornerShape(999.dp),
                        tint = chrome.cardElevated,
                        showSheen = false,
                    )
                },
            )
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (primary) chrome.onAccent else chrome.textPrimary,
            modifier = Modifier.size(14.dp),
        )
        Text(
            text = label,
            color = if (primary) chrome.onAccent else chrome.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun StudioTogglePill(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    val chrome = LocalDesktopChrome.current
    Row(
        modifier = Modifier
            .then(
                if (checked) {
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(chrome.accent)
                        .border(0.75.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(999.dp))
                } else {
                    Modifier.liquidGlass(
                        shape = RoundedCornerShape(999.dp),
                        tint = chrome.cardSurface,
                        showSheen = false,
                    )
                },
            )
            .clickable(onClick = onToggle)
            .pointerHoverIcon(PointerIcon.Hand)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(if (checked) chrome.onAccent else chrome.textMuted),
        )
        Text(
            text = label,
            color = if (checked) chrome.onAccent else chrome.textSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
private fun SmallIconAction(
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(if (hovered) tint.copy(alpha = 0.10f) else Color.Transparent)
            .hoverable(interaction)
            .clickable(onClick = onClick)
            .pointerHoverIcon(PointerIcon.Hand),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun EmptyStageHint(message: String) {
    val chrome = LocalDesktopChrome.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlass(shape = RoundedCornerShape(18.dp), tint = chrome.cardSurface)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = message, color = chrome.textSecondary, fontSize = 13.sp)
    }
}

/** Opens a native OS file picker on the Swing EDT for exporting/importing Sitara JSON backups. */
private fun pickBackupFile(save: Boolean, onSelected: (NioPath) -> Unit) {
    SwingUtilities.invokeLater {
        val chooser = JFileChooser().apply {
            dialogTitle = if (save) "Export Sitara JSON Backup" else "Import Sitara JSON Backup"
            fileFilter = FileNameExtensionFilter("Sitara JSON Backup (*.json)", "json")
            if (save) {
                selectedFile = File("sitara-backup.json")
            }
        }
        val result = if (save) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
        if (result == JFileChooser.APPROVE_OPTION) {
            val file = chooser.selectedFile
            val normalized = if (save && !file.name.endsWith(".json", ignoreCase = true)) {
                File("${file.path}.json")
            } else {
                file
            }
            onSelected(normalized.toPath())
        }
    }
}
