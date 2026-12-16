package app.sitara.music.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sitara.music.core.common.formatDuration
import app.sitara.music.core.model.Album
import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.BitExactVerdict
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.EqualiserSettings
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.Track

enum class TvSection(val label: String) {
    HOME("Home"),
    NOW_PLAYING("Now Playing"),
    EQUALIZER("Equalizer"),
}

enum class TvFocusZone {
    NAV,
    HERO,
    ALBUMS,
    TRACKS,
    TRANSPORT,
    EQ_CONTROLS,
}

data class TvNavState(
    val section: TvSection = TvSection.HOME,
    val zone: TvFocusZone = TvFocusZone.ALBUMS,
    val navIndex: Int = 0,
    val heroIndex: Int = 0,
    val albumIndex: Int = 0,
    val trackIndex: Int = 0,
    val transportIndex: Int = 1,
    val eqControlIndex: Int = 0,
) {
    fun moveUp(albumCount: Int, trackCount: Int): TvNavState = when (zone) {
        TvFocusZone.NAV -> {
            val nextIdx = (navIndex - 1).coerceAtLeast(0)
            val nextSec = TvSection.entries.getOrElse(nextIdx) { section }
            copy(navIndex = nextIdx, section = nextSec)
        }
        TvFocusZone.HERO -> this
        TvFocusZone.ALBUMS -> copy(zone = TvFocusZone.HERO)
        TvFocusZone.TRACKS -> if (trackIndex > 0) copy(trackIndex = trackIndex - 1) else copy(zone = if (albumCount > 0) TvFocusZone.ALBUMS else TvFocusZone.HERO)
        TvFocusZone.TRANSPORT, TvFocusZone.EQ_CONTROLS -> this
    }

    fun moveDown(albumCount: Int, trackCount: Int): TvNavState = when (zone) {
        TvFocusZone.NAV -> {
            val nextIdx = (navIndex + 1).coerceAtMost(3)
            val nextSec = TvSection.entries.getOrElse(nextIdx) { section }
            copy(navIndex = nextIdx, section = nextSec)
        }
        TvFocusZone.HERO -> when {
            albumCount > 0 -> copy(zone = TvFocusZone.ALBUMS, albumIndex = albumIndex.coerceIn(0, albumCount - 1))
            trackCount > 0 -> copy(zone = TvFocusZone.TRACKS, trackIndex = 0)
            else -> this
        }
        TvFocusZone.ALBUMS -> if (trackCount > 0) copy(zone = TvFocusZone.TRACKS, trackIndex = trackIndex.coerceIn(0, trackCount - 1)) else this
        TvFocusZone.TRACKS -> if (trackCount > 0) copy(trackIndex = (trackIndex + 1).coerceAtMost(trackCount - 1)) else this
        TvFocusZone.TRANSPORT, TvFocusZone.EQ_CONTROLS -> this
    }

    fun moveLeft(): TvNavState = when (zone) {
        TvFocusZone.NAV -> this
        TvFocusZone.HERO -> if (heroIndex > 0) copy(heroIndex = heroIndex - 1) else copy(zone = TvFocusZone.NAV)
        TvFocusZone.ALBUMS -> if (albumIndex > 0) copy(albumIndex = albumIndex - 1) else copy(zone = TvFocusZone.NAV)
        TvFocusZone.TRACKS -> copy(zone = TvFocusZone.NAV)
        TvFocusZone.TRANSPORT -> if (transportIndex > 0) copy(transportIndex = transportIndex - 1) else copy(zone = TvFocusZone.NAV)
        TvFocusZone.EQ_CONTROLS -> if (eqControlIndex > 0) copy(eqControlIndex = eqControlIndex - 1) else copy(zone = TvFocusZone.NAV)
    }

    fun moveRight(albumCount: Int): TvNavState = when (zone) {
        TvFocusZone.NAV -> when (section) {
            TvSection.HOME -> copy(zone = if (albumCount > 0) TvFocusZone.ALBUMS else TvFocusZone.HERO)
            TvSection.NOW_PLAYING -> copy(zone = TvFocusZone.TRANSPORT)
            TvSection.EQUALIZER -> copy(zone = TvFocusZone.EQ_CONTROLS)
        }
        TvFocusZone.HERO -> copy(heroIndex = (heroIndex + 1).coerceAtMost(1))
        TvFocusZone.ALBUMS -> if (albumCount > 0) copy(albumIndex = (albumIndex + 1).coerceAtMost(albumCount - 1)) else this
        TvFocusZone.TRACKS -> this
        TvFocusZone.TRANSPORT -> copy(transportIndex = (transportIndex + 1).coerceAtMost(3))
        TvFocusZone.EQ_CONTROLS -> copy(eqControlIndex = (eqControlIndex + 1).coerceAtMost(4))
    }

    fun selectSection(sec: TvSection): TvNavState = copy(
        section = sec,
        navIndex = sec.ordinal,
        zone = when (sec) {
            TvSection.HOME -> TvFocusZone.ALBUMS
            TvSection.NOW_PLAYING -> TvFocusZone.TRANSPORT
            TvSection.EQUALIZER -> TvFocusZone.EQ_CONTROLS
        },
    )
}

@Composable
fun DesktopTvModeStage(
    state: DesktopUiState,
    spectrum: FloatArray,
    controller: DesktopController,
) {
    val rm = LocalDesktopReducedMotion.current
    val focusRequester = remember { FocusRequester() }
    val items = remember(state.homePage) { state.homePage.shelves.flatMap { it.items } }
    val albums = remember(items, state.catalogAlbums) {
        (items.mapNotNull { (it as? HomeItem.AlbumCard)?.album } + state.catalogAlbums).distinctBy { it.id }
    }
    val tracks = remember(items, state.catalogTracks) {
        (items.mapNotNull { (it as? HomeItem.Song)?.track } + state.catalogTracks).distinctBy { it.id }.take(8)
    }
    var nav by remember { mutableStateOf(TvNavState()) }
    val albumListState = rememberLazyListState()

    LaunchedEffect(state.isTvModeOpen) {
        if (state.isTvModeOpen) {
            nav = TvNavState(
                section = TvSection.HOME,
                zone = if (albums.isNotEmpty()) TvFocusZone.ALBUMS else TvFocusZone.HERO,
                albumIndex = 0,
            )
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(nav.albumIndex, nav.zone, state.isTvModeOpen) {
        if (state.isTvModeOpen && nav.zone == TvFocusZone.ALBUMS && nav.albumIndex in albums.indices) {
            if (rm) albumListState.scrollToItem(nav.albumIndex) else albumListState.animateScrollToItem(nav.albumIndex)
        }
    }

    fun activateFocused() {
        when (nav.zone) {
            TvFocusZone.NAV -> {
                if (nav.navIndex == 3) {
                    controller.setTvModeOpen(false)
                } else {
                    val target = TvSection.entries.getOrElse(nav.navIndex) { TvSection.HOME }
                    nav = nav.selectSection(target)
                }
            }
            TvFocusZone.HERO -> {
                if (nav.heroIndex == 0) {
                    val heroTrack = state.currentTrack ?: tracks.firstOrNull()
                    if (state.currentTrack != null) controller.togglePlayPause() else heroTrack?.let(controller::playTrack)
                } else {
                    nav = nav.selectSection(TvSection.NOW_PLAYING)
                }
            }
            TvFocusZone.ALBUMS -> {
                albums.getOrNull(nav.albumIndex)?.let { album ->
                    if (album.tracks.isNotEmpty()) {
                        controller.playTracks(album.tracks, 0)
                    } else {
                        controller.openAlbum(album)
                    }
                    nav = nav.selectSection(TvSection.NOW_PLAYING)
                }
            }
            TvFocusZone.TRACKS -> {
                tracks.getOrNull(nav.trackIndex)?.let {
                    controller.playTracks(tracks, nav.trackIndex)
                }
            }
            TvFocusZone.TRANSPORT -> when (nav.transportIndex) {
                0 -> controller.previous()
                1 -> controller.togglePlayPause()
                2 -> controller.next()
                else -> state.currentTrack?.let(controller::toggleLike)
            }
            TvFocusZone.EQ_CONTROLS -> when (nav.eqControlIndex) {
                0 -> if (state.settings.pureBypass) controller.setPureBypass(false) else controller.setEqualiserEnabled(!state.settings.equaliser.enabled)
                1 -> {
                    val list = EqualiserPreset.entries
                    val cur = state.settings.equaliser.preset
                    val next = list[((cur?.ordinal ?: -1) + 1) % list.size]
                    controller.selectEqualiserPreset(next)
                }
                2 -> {
                    val list = AutoEqProfile.entries
                    val next = list[(state.autoEqProfile.ordinal + 1) % list.size]
                    controller.setAutoEqProfile(next)
                }
                3 -> controller.togglePureBypass()
                else -> controller.resetEqualiser()
            }
        }
    }

    FadeScaleVisibility(state.isTvModeOpen) {
        val ambientArtwork: Artwork? = remember(nav, albums, tracks, state.currentTrack) {
            when {
                nav.section == TvSection.HOME && nav.zone == TvFocusZone.ALBUMS -> albums.getOrNull(nav.albumIndex)?.artwork
                nav.section == TvSection.HOME && nav.zone == TvFocusZone.TRACKS -> tracks.getOrNull(nav.trackIndex)?.artwork
                else -> null
            } ?: state.currentTrack?.artwork
        }
        val energy = remember(spectrum) { if (spectrum.isEmpty()) 0f else spectrum.average().toFloat().coerceIn(0f, 1f) }

        Box(
            Modifier.fillMaxSize()
                .background(DesktopColors.Obsidian)
                .focusRequester(focusRequester)
                .focusable()
                .onPreviewKeyEvent { ev ->
                    if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                    when (ev.key) {
                        Key.Escape -> { controller.setTvModeOpen(false); true }
                        Key.Backspace -> {
                            if (nav.zone != TvFocusZone.NAV) nav = nav.copy(zone = TvFocusZone.NAV) else controller.setTvModeOpen(false)
                            true
                        }
                        Key.DirectionUp -> { nav = nav.moveUp(albums.size, tracks.size); true }
                        Key.DirectionDown -> { nav = nav.moveDown(albums.size, tracks.size); true }
                        Key.DirectionLeft -> { nav = nav.moveLeft(); true }
                        Key.DirectionRight -> { nav = nav.moveRight(albums.size); true }
                        Key.Enter, Key.NumPadEnter -> { activateFocused(); true }
                        Key.Spacebar, Key.MediaPlayPause -> { controller.togglePlayPause(); true }
                        Key.MediaPlay -> { controller.resume(); true }
                        Key.MediaPause -> { controller.pause(); true }
                        Key.MediaNext -> { controller.next(); true }
                        Key.MediaPrevious -> { controller.previous(); true }
                        else -> false
                    }
                },
        ) {
            // Ambient backdrop crossfading smoothly with focused tile / playing cover
            AtmosphericArtworkMesh(ambientArtwork, state.isPlaying, rm, Modifier.fillMaxSize(), 1.2f, energy)
            Crossfade(
                targetState = ambientArtwork?.imageUrl to ambientArtwork?.colors,
                animationSpec = tween(if (rm) 0 else 420),
                label = "tvBackdropFade",
            ) { (url, cols) ->
                val idx = remember(url, cols) { DesktopArtworkCache.fnvIndex(url ?: cols?.joinToString().orEmpty()) }
                val bmp = rememberArtworkBitmap(url, idx)
                if (bmp != null) {
                    Image(
                        bmp,
                        null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                            .graphicsLayer { scaleX = 1.24f; scaleY = 1.24f; alpha = 0.24f }
                            .blur(64.dp, BlurredEdgeTreatment.Unbounded),
                    )
                }
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.horizontalGradient(
                        0f to Color(0xFF08080A).copy(alpha = 0.90f),
                        0.45f to Color(0xFF08080A).copy(alpha = 0.72f),
                        1f to Color(0xFF08080A).copy(alpha = 0.78f),
                    ),
                ),
            )

            Column(Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 22.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    // Left 10-foot navigation column
                    Column(
                        Modifier.width(248.dp).fillMaxHeight().background(Color(0xFF0A0A0D).copy(alpha = 0.86f))
                            .padding(horizontal = 24.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Row(
                                Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SitaraLogoMark(Modifier.size(28.dp), DesktopColors.IvoryPrimary)
                                Column {
                                    Text("Sitara TV", color = DesktopColors.IvoryPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                                    Text("10-FOOT STUDIO", color = Color.White.copy(alpha = 0.45f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = 1.4.sp)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                val navItems = listOf(
                                    Triple(TvSection.HOME, "Home", DesktopIcons.Home),
                                    Triple(TvSection.NOW_PLAYING, "Now Playing", DesktopIcons.Lyrics),
                                    Triple(TvSection.EQUALIZER, "Equalizer", DesktopIcons.Equaliser),
                                )
                                navItems.forEachIndexed { idx, (sec, label, icon) ->
                                    val selected = nav.section == sec
                                    val focused = nav.zone == TvFocusZone.NAV && nav.navIndex == idx
                                    TvNavRow(
                                        label = label,
                                        icon = icon,
                                        selected = selected,
                                        focused = focused,
                                    ) {
                                        nav = nav.selectSection(sec)
                                    }
                                }
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            state.currentTrack?.let { cur ->
                                Row(
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.06f))
                                        .clickableHand { nav = nav.selectSection(TvSection.NOW_PLAYING) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    DesktopArtworkSurface(cur.artwork, 8.dp, Modifier.size(44.dp), coverSeed = cur.id)
                                    Column(Modifier.weight(1f)) {
                                        SingleLineText(cur.title, Color.White, 13.5f, FontWeight.SemiBold)
                                        SingleLineText(cur.artist, Color.White.copy(alpha = 0.60f), 11.5f)
                                    }
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (state.isPlaying) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.35f)))
                                }
                            }
                            val exitFocused = nav.zone == TvFocusZone.NAV && nav.navIndex == 3
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .background(if (exitFocused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.06f))
                                    .border(if (exitFocused) 2.dp else 1.dp, if (exitFocused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                                    .clickableHand { controller.setTvModeOpen(false) }
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(DesktopIcons.Collapse, null, tint = if (exitFocused) DesktopColors.Obsidian else Color.White.copy(alpha = 0.78f), modifier = Modifier.size(18.dp))
                                    Text("Exit TV Mode", color = if (exitFocused) DesktopColors.Obsidian else Color.White.copy(alpha = 0.88f), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text("ESC", color = if (exitFocused) DesktopColors.Obsidian.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.45f), fontSize = 10.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Box(Modifier.fillMaxHeight().width(1.dp).background(Color.White.copy(alpha = 0.08f)))

                    // Main 10-foot stage with overscan safe margin
                    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 36.dp, vertical = 24.dp)) {
                        when (nav.section) {
                            TvSection.HOME -> TvHomeContent(
                                state = state,
                                albums = albums,
                                tracks = tracks,
                                nav = nav,
                                albumListState = albumListState,
                                controller = controller,
                                onSelectHeroPlay = {
                                    if (state.currentTrack != null) controller.togglePlayPause() else tracks.firstOrNull()?.let(controller::playTrack)
                                },
                                onSelectNowPlaying = { nav = nav.selectSection(TvSection.NOW_PLAYING) },
                                onFocusAlbum = { idx -> nav = nav.copy(zone = TvFocusZone.ALBUMS, albumIndex = idx) },
                                onOpenAlbum = { album ->
                                    if (album.tracks.isNotEmpty()) controller.playTracks(album.tracks, 0) else controller.openAlbum(album)
                                    nav = nav.selectSection(TvSection.NOW_PLAYING)
                                },
                                onPlayTrack = { idx ->
                                    controller.playTracks(tracks, idx)
                                    nav = nav.copy(zone = TvFocusZone.TRACKS, trackIndex = idx)
                                },
                            )
                            TvSection.NOW_PLAYING -> TvNowPlayingContent(
                                state = state,
                                nav = nav,
                                controller = controller,
                            )
                            TvSection.EQUALIZER -> TvEqualizerContent(
                                state = state,
                                spectrum = spectrum,
                                nav = nav,
                                controller = controller,
                                onActivateControl = { idx ->
                                    nav = nav.copy(zone = TvFocusZone.EQ_CONTROLS, eqControlIndex = idx)
                                    activateFocused()
                                },
                            )
                        }
                    }
                }

                // Bottom 10-foot status & remote hint bar
                Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))
                Row(
                    Modifier.fillMaxWidth().height(54.dp).background(Color(0xFF0A0A0D).copy(alpha = 0.90f)).padding(horizontal = 40.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "←↑↓→  Navigate     ↵  Select / Play     Space  Play / Pause     F11 / Esc  Exit TV Mode",
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 14.sp,
                        fontFamily = FontFamily.Monospace,
                    )
                    val pure = state.settings.pureBypass || state.signalPath.verdict == BitExactVerdict.PURE_PASSTHROUGH
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(if (pure) DesktopColors.PureEmerald else DesktopColors.StarlightGold))
                        Text(
                            "${state.signalPath.sampleRateHz / 1000} kHz · 32-BIT · ${state.signalPath.compactBadge}",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            style = TabularNumStyle,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvNavRow(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val rm = LocalDesktopReducedMotion.current
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, if (rm) tween(0) else spring(0.76f, Spring.StiffnessMediumLow), label = "tvNavScale")
    val bg = when {
        focused -> DesktopColors.IvoryPrimary
        selected -> Color.White.copy(alpha = 0.12f)
        else -> Color.Transparent
    }
    val fg = when {
        focused -> DesktopColors.Obsidian
        selected -> DesktopColors.IvoryPrimary
        else -> Color.White.copy(alpha = 0.68f)
    }
    Row(
        Modifier.fillMaxWidth().height(54.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .clickableHand(onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, color = fg, fontSize = 17.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun TvHomeContent(
    state: DesktopUiState,
    albums: List<Album>,
    tracks: List<Track>,
    nav: TvNavState,
    albumListState: androidx.compose.foundation.lazy.LazyListState,
    controller: DesktopController,
    onSelectHeroPlay: () -> Unit,
    onSelectNowPlaying: () -> Unit,
    onFocusAlbum: (Int) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onPlayTrack: (Int) -> Unit,
) {
    val heroTrack = state.currentTrack ?: tracks.firstOrNull()
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        // Big-Picture Hero Banner
        heroTrack?.let { hero ->
            val idx = remember(hero.artwork.imageUrl, hero.id) { DesktopArtworkCache.fnvIndex(hero.artwork.imageUrl ?: hero.id) }
            val heroBmp = rememberArtworkBitmap(hero.artwork.imageUrl, idx)
            Box(
                Modifier.fillMaxWidth().height(216.dp)
                    .shadow(24.dp, RoundedCornerShape(20.dp))
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xFF141418)),
            ) {
                if (heroBmp != null) {
                    Image(heroBmp, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.horizontalGradient(
                            0f to Color(0xFF08080A).copy(alpha = 0.94f),
                            0.55f to Color(0xFF08080A).copy(alpha = 0.78f),
                            1f to Color(0xFF08080A).copy(alpha = 0.25f),
                        ),
                    ),
                )
                Row(
                    Modifier.fillMaxSize().padding(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    DesktopArtworkSurface(hero.artwork, 16.dp, Modifier.size(158.dp).shadow(20.dp, RoundedCornerShape(16.dp)), coverSeed = hero.id)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (state.isPlaying) "Now Playing" else "Featured Selection",
                            color = Color.White.copy(alpha = 0.65f),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(hero.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${hero.artist} · ${hero.album} · ${formatDuration(hero.durationMs)}", color = Color.White.copy(alpha = 0.74f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(
                                label = if (state.isPlaying) "Pause" else "Play Now",
                                icon = if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play,
                                primary = true,
                                focused = nav.zone == TvFocusZone.HERO && nav.heroIndex == 0,
                                onClick = onSelectHeroPlay,
                            )
                            TvActionButton(
                                label = "Cinema Lyrics",
                                icon = DesktopIcons.Lyrics,
                                primary = false,
                                focused = nav.zone == TvFocusZone.HERO && nav.heroIndex == 1,
                                onClick = onSelectNowPlaying,
                            )
                        }
                    }
                }
            }
        }

        // Featured Albums Shelf (210.dp tiles scaling 1.07x on focus)
        if (albums.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("Featured Albums", color = DesktopColors.IvoryPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                LazyRow(
                    state = albumListState,
                    contentPadding = PaddingValues(start = 8.dp, end = 52.dp, top = 10.dp, bottom = 10.dp),
                    modifier = Modifier.fillMaxWidth().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
                        drawContent()
                        drawRect(Brush.horizontalGradient(0f to Color.Black, 0.82f to Color.Black, 0.98f to Color.Transparent), blendMode = BlendMode.DstIn)
                    },
                    horizontalArrangement = Arrangement.spacedBy(26.dp),
                ) {
                    itemsIndexed(albums, key = { _, a -> a.id }) { idx, album ->
                        TvAlbumTile(
                            album = album,
                            focused = nav.zone == TvFocusZone.ALBUMS && nav.albumIndex == idx,
                            onClick = { onFocusAlbum(idx); onOpenAlbum(album) },
                        )
                    }
                }
            }
        }

        // Quick Picks 10-foot row
        if (tracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("Quick Picks", color = DesktopColors.IvoryPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    tracks.take(4).forEachIndexed { idx, track ->
                        val focused = nav.zone == TvFocusZone.TRACKS && nav.trackIndex == idx
                        val playing = state.currentTrack?.id == track.id
                        Row(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (focused) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f))
                                .border(if (focused) 2.dp else 1.dp, if (focused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.08f), RoundedCornerShape(14.dp))
                                .clickableHand { onPlayTrack(idx) }
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            DesktopArtworkSurface(track.artwork, 10.dp, Modifier.size(52.dp), coverSeed = track.id)
                            Column(Modifier.weight(1f)) {
                                SingleLineText(track.title, if (playing) DesktopColors.StarlightGold else Color.White, 16.5f, FontWeight.SemiBold)
                                SingleLineText(track.artist, Color.White.copy(alpha = 0.70f), 14f)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAlbumTile(
    album: Album,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val rm = LocalDesktopReducedMotion.current
    val scale by animateFloatAsState(
        targetValue = if (focused) 1.07f else 1.0f,
        animationSpec = if (rm) tween(0) else spring(0.70f, Spring.StiffnessMediumLow),
        label = "tvTileScale",
    )
    Column(
        Modifier.width(210.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clickableHand(onClick = onClick),
    ) {
        Box(
            Modifier.size(210.dp)
                .shadow(if (focused) 26.dp else 12.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black.copy(alpha = 0.65f), spotColor = Color.Black.copy(alpha = 0.75f))
                .clip(RoundedCornerShape(18.dp))
                .then(if (focused) Modifier.border(2.5.dp, DesktopColors.IvoryPrimary, RoundedCornerShape(18.dp)) else Modifier),
        ) {
            DesktopArtworkSurface(album.artwork, 18.dp, Modifier.fillMaxSize(), coverSeed = album.id, showBorder = false)
        }
        Spacer(Modifier.height(12.dp))
        SingleLineText(album.title, if (focused) Color.White else Color.White.copy(alpha = 0.88f), 17f, if (focused) FontWeight.Bold else FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp))
        SingleLineText(listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "), Color.White.copy(alpha = 0.56f), 13.5f)
    }
}

@Composable
private fun TvActionButton(
    label: String,
    icon: ImageVector,
    primary: Boolean,
    focused: Boolean,
    onClick: () -> Unit,
) {
    val rm = LocalDesktopReducedMotion.current
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, if (rm) tween(0) else spring(0.75f, Spring.StiffnessMediumLow), label = "tvBtnScale")
    val bg = when {
        primary -> DesktopColors.IvoryPrimary
        focused -> Color.White.copy(alpha = 0.24f)
        else -> Color.White.copy(alpha = 0.12f)
    }
    val fg = if (primary) DesktopColors.Obsidian else Color.White
    Row(
        Modifier.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(PillShape)
            .background(bg)
            .then(if (focused) Modifier.border(2.dp, DesktopColors.IvoryPrimary, PillShape) else Modifier)
            .clickableHand(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp))
        Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun TvNowPlayingContent(
    state: DesktopUiState,
    nav: TvNavState,
    controller: DesktopController,
) {
    val track = state.currentTrack
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(0.44f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (track != null) {
                NowPlayingArtworkCard(track.artwork, 360.dp, 20.dp, state.isPlaying, pausedScale = 0.96f, coverSeed = track.id, shadowElevation = 28.dp)
            } else {
                Box(Modifier.size(360.dp).shadow(28.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp)).background(Color(0xFF141418)), contentAlignment = Alignment.Center) {
                    SitaraLogoMark(Modifier.size(72.dp), DesktopColors.IvoryPrimary)
                }
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(track?.title ?: "Nothing playing", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track?.let { "${it.artist} · ${it.album}" } ?: "Select a track", color = Color.White.copy(alpha = 0.70f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, true, Color.White.copy(alpha = 0.72f), 12.5f, 12.dp)
                val liked = track != null && track.id in state.likedTrackIds
                val buttons = listOf(
                    Triple(DesktopIcons.Previous, "Previous", { controller.previous() }),
                    Triple(if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, if (state.isPlaying) "Pause" else "Play", { controller.togglePlayPause() }),
                    Triple(DesktopIcons.Next, "Next", { controller.next() }),
                    Triple(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { if (track != null) controller.toggleLike(track) }),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    buttons.forEachIndexed { idx, (icon, desc, action) ->
                        val focused = nav.zone == TvFocusZone.TRANSPORT && nav.transportIndex == idx
                        val isPlay = idx == 1
                        val bg = when {
                            focused -> DesktopColors.IvoryPrimary
                            isPlay -> Color.White.copy(alpha = 0.20f)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        val fg = when {
                            focused -> DesktopColors.Obsidian
                            idx == 3 && liked -> DesktopColors.StarlightGold
                            else -> Color.White
                        }
                        Box(
                            Modifier.size(if (isPlay) 58.dp else 48.dp)
                                .clip(CircleShape)
                                .background(bg)
                                .then(if (focused) Modifier.border(2.dp, DesktopColors.IvoryPrimary, CircleShape) else Modifier)
                                .clickableHand(onClick = action),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(icon, desc, tint = fg, modifier = Modifier.size(if (isPlay) 26.dp else 20.dp))
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(0.56f).fillMaxHeight()) {
            KaraokeLyricsView(
                lyrics = state.lyrics,
                transliteratedLines = state.transliteratedLines,
                transliterationEnabled = state.transliterationEnabled,
                positionMs = state.positionMs,
                offsetMs = state.settings.lyricsOffsetMs,
                accent = DesktopColors.IvoryPrimary,
                isLoading = state.lyricsLoading,
                cinemaMode = true,
                onSeekToLine = controller::seekToLyricLine,
                activeFontSizeSp = 42f,
                inactiveFontSizeSp = 25f,
            )
        }
    }
}

@Composable
private fun TvEqualizerContent(
    state: DesktopUiState,
    spectrum: FloatArray,
    nav: TvNavState,
    controller: DesktopController,
    onActivateControl: (Int) -> Unit,
) {
    val eq = state.settings.equaliser
    val active = !state.settings.pureBypass && (eq.enabled || state.autoEqProfile != AutoEqProfile.OFF)
    val effBands = remember(eq, state.autoEqProfile) { DesktopAudioFilterBuilder.effectiveBands(eq, state.autoEqProfile) }
    val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("10-Band Mastering Console", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
                Text("Preset: ${eq.preset?.label ?: "Custom"}  ·  AutoEQ: ${state.autoEqProfile.label}  ·  ${String.format(java.util.Locale.US, "%.1f", state.lufsEstimate)} LUFS", color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val ctrls = listOf(
                    if (eq.enabled && !state.settings.pureBypass) "DSP Active" else "Bypassed",
                    "Preset ↻",
                    "AutoEQ ↻",
                    if (state.settings.pureBypass) "Pure ON" else "Pure OFF",
                    "Reset",
                )
                ctrls.forEachIndexed { idx, label ->
                    val focused = nav.zone == TvFocusZone.EQ_CONTROLS && nav.eqControlIndex == idx
                    Box(
                        Modifier.clip(PillShape)
                            .background(if (focused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.10f))
                            .then(if (focused) Modifier.border(2.dp, DesktopColors.IvoryPrimary, PillShape) else Modifier)
                            .clickableHand { onActivateControl(idx) }
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                    ) {
                        Text(label, color = if (focused) DesktopColors.Obsidian else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Large 10-foot Frequency Curve Console
        Box(
            Modifier.fillMaxWidth().height(250.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0C0C0F))
                .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
                .padding(horizontal = 28.dp, vertical = 20.dp),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height; val mid = h / 2f
                listOf(0.08f, 0.29f, 0.5f, 0.71f, 0.92f).forEachIndexed { i, f ->
                    drawLine(Color.White.copy(alpha = if (i == 2) 0.16f else 0.06f), Offset(0f, h * f), Offset(w, h * f), if (i == 2) 1.5f else 1f)
                }
                if (spectrum.isNotEmpty()) {
                    val slot = w / spectrum.size; val bw = (slot * 0.44f).coerceAtLeast(3f)
                    spectrum.forEachIndexed { i, e ->
                        val bh = h * 0.45f * e.coerceIn(0.04f, 1f)
                        drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(i * slot + (slot - bw) / 2f, h - bh), Size(bw, bh), CornerRadius(3f))
                    }
                }
                val pts = effBands.mapIndexed { i, db ->
                    Offset((i.toFloat() / (EqualiserSettings.BAND_COUNT - 1)) * w, mid - ((if (active) (db + eq.preampDb * 0.35f).coerceIn(-12f, 12f) else 0f) / 12f) * (h * 0.40f))
                }
                val curve = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 0 until pts.lastIndex) {
                        val cx = (pts[i].x + pts[i + 1].x) * 0.5f
                        cubicTo(cx, pts[i].y, cx, pts[i + 1].y, pts[i + 1].x, pts[i + 1].y)
                    }
                }
                drawPath(Path().apply { addPath(curve); lineTo(pts.last().x, h); lineTo(pts.first().x, h); close() }, Brush.verticalGradient(listOf(Color.White.copy(alpha = if (active) 0.16f else 0.04f), Color.Transparent)))
                val lc = if (active) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.35f)
                drawPath(curve, lc, style = Stroke(3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                val peakIdx = effBands.indices.maxByOrNull { kotlin.math.abs(effBands[it]) } ?: 0
                pts.forEachIndexed { i, pt ->
                    val dotCol = if (active && i == peakIdx && effBands[i] != 0) DesktopColors.StarlightGold else lc
                    drawCircle(dotCol, 5.5f, pt)
                    drawCircle(Color(0xFF0C0C0F), 2.2f, pt)
                }
            }
        }

        // 10-band readout bars
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF0C0C0F)).border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(16.dp)).padding(20.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            effBands.forEachIndexed { idx, db ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (db > 0) "+$db.0" else "$db.0", color = if (db != 0) Color.White else Color.White.copy(alpha = 0.45f), fontSize = 13.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle, fontWeight = FontWeight.Bold)
                    Box(Modifier.width(6.dp).height(88.dp).clip(PillShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        val frac = ((db + 12f) / 24f).coerceIn(0f, 1f)
                        Box(Modifier.fillMaxWidth().fillMaxHeight(frac).align(Alignment.BottomCenter).clip(PillShape).background(if (db != 0) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.3f)))
                    }
                    Text(labels[idx], color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
