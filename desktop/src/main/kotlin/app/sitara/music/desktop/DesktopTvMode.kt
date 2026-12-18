package app.sitara.music.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.foundation.lazy.LazyListState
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import app.sitara.music.core.model.EqualiserPreset
import app.sitara.music.core.model.HomeItem
import app.sitara.music.core.model.Track
import java.util.Locale

enum class TvSection(val label: String) { HOME("Home"), NOW_PLAYING("Now playing"), EQUALIZER("Equalizer") }
enum class TvFocusZone { NAV, HERO, ALBUMS, TRACKS, TRANSPORT, EQ_CONTROLS }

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
        TvFocusZone.NAV -> (navIndex - 1).coerceAtLeast(0).let { i -> copy(navIndex = i, section = TvSection.entries.getOrElse(i) { section }) }
        TvFocusZone.ALBUMS -> copy(zone = TvFocusZone.HERO)
        TvFocusZone.TRACKS -> if (trackIndex > 0) copy(trackIndex = trackIndex - 1) else copy(zone = if (albumCount > 0) TvFocusZone.ALBUMS else TvFocusZone.HERO)
        TvFocusZone.HERO, TvFocusZone.TRANSPORT, TvFocusZone.EQ_CONTROLS -> this
    }

    fun moveDown(albumCount: Int, trackCount: Int): TvNavState = when (zone) {
        TvFocusZone.NAV -> (navIndex + 1).coerceAtMost(3).let { i -> copy(navIndex = i, section = TvSection.entries.getOrElse(i) { section }) }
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
        section = sec, navIndex = sec.ordinal,
        zone = when (sec) { TvSection.HOME -> TvFocusZone.ALBUMS; TvSection.NOW_PLAYING -> TvFocusZone.TRANSPORT; TvSection.EQUALIZER -> TvFocusZone.EQ_CONTROLS },
    )
}

@Composable
fun DesktopTvModeStage(state: DesktopUiState, spectrum: FloatArray, controller: DesktopController) {
    val rm = LocalDesktopReducedMotion.current
    val focusRequester = remember { FocusRequester() }
    val items = remember(state.homePage) { state.homePage.shelves.flatMap { it.items } }
    val albums = remember(items, state.catalogAlbums) { (items.mapNotNull { (it as? HomeItem.AlbumCard)?.album } + state.catalogAlbums).distinctBy { it.id } }
    val tracks = remember(items, state.catalogTracks) { (items.mapNotNull { (it as? HomeItem.Song)?.track } + state.catalogTracks).distinctBy { it.id }.take(8) }
    var nav by remember { mutableStateOf(TvNavState()) }
    val albumListState = rememberLazyListState()

    LaunchedEffect(state.isTvModeOpen) {
        if (state.isTvModeOpen) {
            nav = TvNavState(TvSection.HOME, if (albums.isNotEmpty()) TvFocusZone.ALBUMS else TvFocusZone.HERO)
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
            TvFocusZone.NAV -> if (nav.navIndex == 3) controller.setTvModeOpen(false) else nav = nav.selectSection(TvSection.entries.getOrElse(nav.navIndex) { TvSection.HOME })
            TvFocusZone.HERO -> if (nav.heroIndex == 0) {
                if (state.currentTrack != null) controller.togglePlayPause() else tracks.firstOrNull()?.let(controller::playTrack)
            } else {
                nav = nav.selectSection(TvSection.NOW_PLAYING)
            }
            TvFocusZone.ALBUMS -> albums.getOrNull(nav.albumIndex)?.let { album ->
                if (album.tracks.isNotEmpty()) controller.playTracks(album.tracks, 0) else controller.openAlbum(album)
                nav = nav.selectSection(TvSection.NOW_PLAYING)
            }
            TvFocusZone.TRACKS -> tracks.getOrNull(nav.trackIndex)?.let { controller.playTracks(tracks, nav.trackIndex) }
            TvFocusZone.TRANSPORT -> when (nav.transportIndex) { 0 -> controller.previous(); 1 -> controller.togglePlayPause(); 2 -> controller.next(); else -> state.currentTrack?.let(controller::toggleLike) }
            TvFocusZone.EQ_CONTROLS -> when (nav.eqControlIndex) {
                0 -> if (state.settings.pureBypass) controller.setPureBypass(false) else controller.setEqualiserEnabled(!state.settings.equaliser.enabled)
                1 -> EqualiserPreset.entries.let { list -> controller.selectEqualiserPreset(list[((state.settings.equaliser.preset?.ordinal ?: -1) + 1) % list.size]) }
                2 -> AutoEqProfile.entries.let { list -> controller.setAutoEqProfile(list[(state.autoEqProfile.ordinal + 1) % list.size]) }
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
            Modifier.fillMaxSize().background(DesktopColors.Obsidian).focusRequester(focusRequester).focusable().onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (ev.key) {
                    Key.Escape -> { controller.setTvModeOpen(false); true }
                    Key.Backspace -> { if (nav.zone != TvFocusZone.NAV) nav = nav.copy(zone = TvFocusZone.NAV) else controller.setTvModeOpen(false); true }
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
            AtmosphericArtworkMesh(ambientArtwork, state.isPlaying, rm, Modifier.fillMaxSize(), 1.2f, energy)
            Crossfade(ambientArtwork?.imageUrl to ambientArtwork?.colors, animationSpec = studioTween(rm, 320), label = "tvBackdropFade") { (url, cols) ->
                val idx = remember(url, cols) { DesktopArtworkCache.fnvIndex(url ?: cols?.joinToString().orEmpty()) }
                rememberArtworkBitmap(url, idx)?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = 1.24f; scaleY = 1.24f; alpha = 0.22f }.blur(64.dp, BlurredEdgeTreatment.Unbounded)) }
            }
            Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to DesktopColors.Obsidian.copy(alpha = 0.92f), 0.45f to DesktopColors.Obsidian.copy(alpha = 0.74f), 1f to DesktopColors.Obsidian.copy(alpha = 0.80f))))
            Column(Modifier.fillMaxSize().padding(horizontal = 64.dp, vertical = 48.dp)) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    Column(Modifier.width(248.dp).fillMaxHeight().background(DesktopColors.ObsidianRail.copy(alpha = 0.92f)).padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
                        Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                            Row(Modifier.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                SitaraLogoMark(Modifier.size(28.dp), DesktopColors.IvoryPrimary)
                                Column {
                                    Text("Sitara TV", color = DesktopColors.IvoryPrimary, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp)
                                    Text("10-foot studio", color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp, fontFamily = FontFamily.Monospace)
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(Triple(TvSection.HOME, "Home", DesktopIcons.Home), Triple(TvSection.NOW_PLAYING, "Now playing", DesktopIcons.Lyrics), Triple(TvSection.EQUALIZER, "Equalizer", DesktopIcons.Equaliser)).forEachIndexed { idx, (sec, label, icon) ->
                                    TvNavRow(label, icon, nav.section == sec, nav.zone == TvFocusZone.NAV && nav.navIndex == idx) { nav = nav.selectSection(sec) }
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            state.currentTrack?.let { cur ->
                                Row(Modifier.fillMaxWidth().studioSurface(12.dp, Color.White.copy(alpha = 0.06f), DesktopColors.Hairline).clickableHand { nav = nav.selectSection(TvSection.NOW_PLAYING) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    DesktopArtworkSurface(cur.artwork, 8.dp, Modifier.size(44.dp), coverSeed = cur.id)
                                    Column(Modifier.weight(1f)) { SingleLineText(cur.title, Color.White, 14.5f, FontWeight.SemiBold); SingleLineText(cur.artist, Color.White.copy(alpha = 0.72f), 13f) }
                                    Box(Modifier.size(6.dp).clip(CircleShape).background(if (state.isPlaying) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.45f)))
                                }
                            }
                            val exitFocused = nav.zone == TvFocusZone.NAV && nav.navIndex == 3
                            Row(Modifier.fillMaxWidth().studioSurface(12.dp, if (exitFocused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.06f), if (exitFocused) DesktopColors.StarlightGold else DesktopColors.Hairline, if (exitFocused) 2.5.dp else 1.dp).clickableHand { controller.setTvModeOpen(false) }.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(DesktopIcons.Collapse, null, tint = if (exitFocused) DesktopColors.Obsidian else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(18.dp))
                                    Text("Exit TV mode", color = if (exitFocused) DesktopColors.Obsidian else Color.White.copy(alpha = 0.92f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Text("Esc", color = if (exitFocused) DesktopColors.Obsidian.copy(alpha = 0.75f) else Color.White.copy(alpha = 0.65f), fontSize = 12.sp, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    Box(Modifier.fillMaxHeight().width(1.dp).background(DesktopColors.Hairline))
                    Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 36.dp, vertical = 14.dp)) {
                        when (nav.section) {
                            TvSection.HOME -> TvHomeContent(state, albums, tracks, nav, albumListState, { if (state.currentTrack != null) controller.togglePlayPause() else tracks.firstOrNull()?.let(controller::playTrack) }, { nav = nav.selectSection(TvSection.NOW_PLAYING) }, { idx -> nav = nav.copy(zone = TvFocusZone.ALBUMS, albumIndex = idx) }, { album -> if (album.tracks.isNotEmpty()) controller.playTracks(album.tracks, 0) else controller.openAlbum(album); nav = nav.selectSection(TvSection.NOW_PLAYING) }, { idx -> controller.playTracks(tracks, idx); nav = nav.copy(zone = TvFocusZone.TRACKS, trackIndex = idx) })
                            TvSection.NOW_PLAYING -> TvNowPlayingContent(state, nav, controller)
                            TvSection.EQUALIZER -> TvEqualizerContent(state, spectrum, nav) { idx -> nav = nav.copy(zone = TvFocusZone.EQ_CONTROLS, eqControlIndex = idx); activateFocused() }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(DesktopColors.Hairline))
                Row(Modifier.fillMaxWidth().height(54.dp).background(DesktopColors.ObsidianRail.copy(alpha = 0.94f)).padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("←↑↓→ Navigate   ↵ Select / Play   Space Play / Pause   Esc Exit", color = Color.White.copy(alpha = 0.82f), fontSize = 15.5.sp, fontFamily = FontFamily.Monospace)
                    SignalTelemetryPill(state, controller::openSignalPath, forceDark = true)
                }
            }
        }
    }
}

@Composable
private fun TvNavRow(label: String, icon: ImageVector, selected: Boolean, focused: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, studioTween(LocalDesktopReducedMotion.current, 150), label = "tvNavScale")
    val bg = when { focused -> DesktopColors.IvoryPrimary; selected -> Color.White.copy(alpha = 0.12f); else -> Color.Transparent }
    val fg = when { focused -> DesktopColors.Obsidian; selected -> DesktopColors.IvoryPrimary; else -> Color.White.copy(alpha = 0.68f) }
    Row(Modifier.fillMaxWidth().height(54.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(14.dp)).background(bg).then(if (focused) Modifier.border(2.5.dp, DesktopColors.StarlightGold, RoundedCornerShape(14.dp)) else Modifier).clickableHand(onClick = onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Icon(icon, label, tint = fg, modifier = Modifier.size(22.dp))
        Text(label, color = fg, fontSize = 17.sp, fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun TvHomeContent(state: DesktopUiState, albums: List<Album>, tracks: List<Track>, nav: TvNavState, albumListState: LazyListState, onSelectHeroPlay: () -> Unit, onSelectNowPlaying: () -> Unit, onFocusAlbum: (Int) -> Unit, onOpenAlbum: (Album) -> Unit, onPlayTrack: (Int) -> Unit) {
    val heroTrack = state.currentTrack ?: tracks.firstOrNull()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        heroTrack?.let { hero ->
            val idx = remember(hero.artwork.imageUrl, hero.id) { DesktopArtworkCache.fnvIndex(hero.artwork.imageUrl ?: hero.id) }
            val heroBmp = rememberArtworkBitmap(hero.artwork.imageUrl, idx)
            Box(Modifier.fillMaxWidth().height(216.dp).studioSurface(20.dp, DesktopColors.GlassSurface, DesktopColors.Hairline)) {
                heroBmp?.let { Image(it, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to DesktopColors.Obsidian.copy(alpha = 0.94f), 0.55f to DesktopColors.Obsidian.copy(alpha = 0.78f), 1f to DesktopColors.Obsidian.copy(alpha = 0.25f))))
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    DesktopArtworkSurface(hero.artwork, 16.dp, Modifier.size(164.dp), coverSeed = hero.id)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(if (state.isPlaying) "Now playing" else "Featured selection", color = if (state.isPlaying) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.78f), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(hero.title, color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.8).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${hero.artist} · ${hero.album} · ${formatDuration(hero.durationMs)}", color = Color.White.copy(alpha = 0.74f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            TvActionButton(if (state.isPlaying) "Pause" else "Play now", if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, true, nav.zone == TvFocusZone.HERO && nav.heroIndex == 0, onSelectHeroPlay)
                            TvActionButton("Cinema lyrics", DesktopIcons.Lyrics, false, nav.zone == TvFocusZone.HERO && nav.heroIndex == 1, onSelectNowPlaying)
                        }
                    }
                }
            }
        }
        if (albums.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Featured albums", color = DesktopColors.IvoryPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                LazyRow(state = albumListState, contentPadding = PaddingValues(start = 8.dp, end = 52.dp, top = 8.dp, bottom = 8.dp), modifier = Modifier.fillMaxWidth().edgeFade(false, 0f, 0.82f), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                    itemsIndexed(albums, key = { _, a -> a.id }) { idx, album -> TvAlbumTile(album, nav.zone == TvFocusZone.ALBUMS && nav.albumIndex == idx) { onFocusAlbum(idx); onOpenAlbum(album) } }
                }
            }
        }
        if (tracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Quick picks", color = DesktopColors.IvoryPrimary, fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    tracks.take(4).forEachIndexed { idx, track ->
                        val focused = nav.zone == TvFocusZone.TRACKS && nav.trackIndex == idx; val playing = state.currentTrack?.id == track.id
                        Row(Modifier.weight(1f).studioSurface(14.dp, if (focused) Color.White.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.06f), if (focused) DesktopColors.StarlightGold else DesktopColors.Hairline, if (focused) 2.5.dp else 1.dp).clickableHand { onPlayTrack(idx) }.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            DesktopArtworkSurface(track.artwork, 10.dp, Modifier.size(48.dp), coverSeed = track.id)
                            Column(Modifier.weight(1f)) { SingleLineText(track.title, if (playing) DesktopColors.StarlightGold else Color.White, 16.5f, FontWeight.SemiBold); SingleLineText(track.artist, Color.White.copy(alpha = 0.76f), 15f) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvAlbumTile(album: Album, focused: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.07f else 1.0f, studioTween(LocalDesktopReducedMotion.current, 160), label = "tvTileScale")
    Column(Modifier.width(188.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clickableHand(onClick = onClick)) {
        Box(Modifier.size(188.dp).studioSurface(18.dp, Color.Transparent, if (focused) DesktopColors.StarlightGold else DesktopColors.Hairline, if (focused) 3.dp else 1.dp)) {
            DesktopArtworkSurface(album.artwork, 18.dp, Modifier.fillMaxSize(), coverSeed = album.id, showBorder = false)
        }
        Spacer(Modifier.height(10.dp)); SingleLineText(album.title, if (focused) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.90f), 17f, if (focused) FontWeight.Bold else FontWeight.SemiBold)
        Spacer(Modifier.height(2.dp)); SingleLineText(listOfNotNull(album.artist, album.year?.toString()).joinToString(" · "), Color.White.copy(alpha = 0.68f), 14.5f)
    }
}

@Composable
private fun TvActionButton(label: String, icon: ImageVector, primary: Boolean, focused: Boolean, onClick: () -> Unit) {
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, studioTween(LocalDesktopReducedMotion.current, 150), label = "tvBtnScale")
    val bg = when { primary -> DesktopColors.IvoryPrimary; focused -> Color.White.copy(alpha = 0.24f); else -> Color.White.copy(alpha = 0.14f) }
    val fg = if (primary) DesktopColors.Obsidian else Color.White
    val borderMod = when {
        focused -> Modifier.border(2.5.dp, DesktopColors.StarlightGold, PillShape)
        !primary -> Modifier.border(1.dp, DesktopColors.Hairline, PillShape)
        else -> Modifier
    }
    Row(Modifier.height(44.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(PillShape).background(bg).then(borderMod).clickableHand(onClick = onClick).padding(horizontal = 22.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(18.dp)); Text(label, color = fg, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun TvNowPlayingContent(state: DesktopUiState, nav: TvNavState, controller: DesktopController) {
    val track = state.currentTrack
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(52.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(0.44f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (track != null) {
                NowPlayingArtworkCard(track.artwork, 360.dp, 20.dp, state.isPlaying, pausedScale = 0.96f, coverSeed = track.id)
            } else {
                Box(Modifier.size(360.dp).studioSurface(20.dp, DesktopColors.GlassSurface, DesktopColors.Hairline), contentAlignment = Alignment.Center) { SitaraLogoMark(Modifier.size(72.dp), DesktopColors.IvoryPrimary) }
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.width(360.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(track?.title ?: "Nothing playing", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track?.let { "${it.artist} · ${it.album}" } ?: "Select a track", color = Color.White.copy(alpha = 0.70f), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                ScrubberRow(state.positionMs, state.durationMs, controller::seekTo, true, Color.White.copy(alpha = 0.72f), 12.5f, 12.dp)
                val liked = track != null && track.id in state.likedTrackIds
                val buttons = listOf(Triple(DesktopIcons.Previous, "Previous", { controller.previous() }), Triple(if (state.isPlaying) DesktopIcons.Pause else DesktopIcons.Play, if (state.isPlaying) "Pause" else "Play", { controller.togglePlayPause() }), Triple(DesktopIcons.Next, "Next", { controller.next() }), Triple(if (liked) DesktopIcons.HeartFilled else DesktopIcons.Heart, "Like", { if (track != null) controller.toggleLike(track) }))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    buttons.forEachIndexed { idx, (icon, desc, action) ->
                        val focused = nav.zone == TvFocusZone.TRANSPORT && nav.transportIndex == idx; val isPlay = idx == 1
                        val bg = when { focused -> DesktopColors.IvoryPrimary; isPlay -> Color.White.copy(alpha = 0.20f); else -> Color.White.copy(alpha = 0.08f) }
                        val fg = when { focused -> DesktopColors.Obsidian; idx == 3 && liked -> DesktopColors.StarlightGold; else -> Color.White }
                        Box(Modifier.size(if (isPlay) 58.dp else 48.dp).clip(CircleShape).background(bg).then(if (focused) Modifier.border(2.5.dp, DesktopColors.StarlightGold, CircleShape) else Modifier).clickableHand(onClick = action), contentAlignment = Alignment.Center) {
                            Icon(icon, desc, tint = fg, modifier = Modifier.size(if (isPlay) 26.dp else 20.dp))
                        }
                    }
                }
            }
        }
        Box(Modifier.weight(0.56f).fillMaxHeight()) { KaraokeLyricsView(state.lyrics, state.transliteratedLines, state.transliterationEnabled, state.positionMs, state.settings.lyricsOffsetMs, DesktopColors.IvoryPrimary, state.lyricsLoading, true, controller::seekToLyricLine, activeFontSizeSp = 42f, inactiveFontSizeSp = 25f) }
    }
}

@Composable
private fun TvEqualizerContent(state: DesktopUiState, spectrum: FloatArray, nav: TvNavState, onActivateControl: (Int) -> Unit) {
    val eq = state.settings.equaliser; val active = !state.settings.pureBypass && (eq.enabled || state.autoEqProfile != AutoEqProfile.OFF)
    val effBands = remember(eq, state.autoEqProfile) { DesktopAudioFilterBuilder.effectiveBands(eq, state.autoEqProfile) }
    val labels = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")
    val consoleBg = DesktopColors.GlassSurface

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(22.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column {
                Text("10-band mastering console", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.7).sp)
                Text("Preset: ${eq.preset?.label ?: "Custom"}  ·  AutoEQ: ${state.autoEqProfile.label}  ·  ${String.format(Locale.US, "%.1f", state.lufsEstimate)} LUFS", color = Color.White.copy(alpha = 0.65f), fontSize = 15.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                listOf(if (eq.enabled && !state.settings.pureBypass) "DSP active" else "Bypassed", "Preset ↻", "AutoEQ ↻", if (state.settings.pureBypass) "Pure on" else "Pure off", "Reset").forEachIndexed { idx, label ->
                    val focused = nav.zone == TvFocusZone.EQ_CONTROLS && nav.eqControlIndex == idx
                    Box(Modifier.clip(PillShape).background(if (focused) DesktopColors.IvoryPrimary else Color.White.copy(alpha = 0.10f)).then(if (focused) Modifier.border(2.5.dp, DesktopColors.StarlightGold, PillShape) else Modifier).clickableHand { onActivateControl(idx) }.padding(horizontal = 18.dp, vertical = 10.dp)) {
                        Text(label, color = if (focused) DesktopColors.Obsidian else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(250.dp).studioSurface(18.dp, consoleBg, DesktopColors.Hairline).padding(horizontal = 28.dp, vertical = 20.dp)) {
            EqualizerCurveCanvas(effBands, eq.preampDb, spectrum, active, state.settings.pureBypass, consoleBg, Modifier.fillMaxSize())
        }
        Row(Modifier.fillMaxWidth().studioSurface(16.dp, consoleBg, DesktopColors.Hairline).padding(20.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            effBands.forEachIndexed { idx, db ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (db > 0) "+$db.0" else "$db.0", color = if (db != 0) Color.White else Color.White.copy(alpha = 0.45f), fontSize = 13.sp, fontFamily = FontFamily.Monospace, style = TabularNumStyle, fontWeight = FontWeight.Bold)
                    Box(Modifier.width(6.dp).height(88.dp).clip(PillShape).background(Color.White.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
                        Box(Modifier.fillMaxWidth().fillMaxHeight(((db + 12f) / 24f).coerceIn(0f, 1f)).align(Alignment.BottomCenter).clip(PillShape).background(if (db != 0) DesktopColors.StarlightGold else Color.White.copy(alpha = 0.3f)))
                    }
                    Text(labels[idx], color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
