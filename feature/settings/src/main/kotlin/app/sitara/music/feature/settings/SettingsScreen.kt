package app.sitara.music.feature.settings

import android.app.LocaleManager
import android.os.Build
import android.os.LocaleList
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.sitara.music.core.common.formatBytes
import app.sitara.music.core.designsystem.ArtworkPalette
import app.sitara.music.core.designsystem.GlassIconButton
import app.sitara.music.core.designsystem.LargeTitle
import app.sitara.music.core.designsystem.PillButton
import app.sitara.music.core.designsystem.SectionHeader
import app.sitara.music.core.designsystem.SitaraIcons
import app.sitara.music.core.designsystem.SitaraRadius
import app.sitara.music.core.designsystem.SitaraSheet
import app.sitara.music.core.designsystem.SitaraSpacing
import app.sitara.music.core.designsystem.accentTone
import app.sitara.music.core.designsystem.displayName
import app.sitara.music.core.designsystem.exportFailure
import app.sitara.music.core.designsystem.exportSummary
import app.sitara.music.core.designsystem.sitaraColorScheme
import app.sitara.music.core.designsystem.surfaceTint
import app.sitara.music.core.model.AccentColor
import app.sitara.music.core.model.AudioQuality
import app.sitara.music.core.model.DarkMode
import app.sitara.music.core.model.DownloadCap
import app.sitara.music.core.model.DownloadExport
import app.sitara.music.core.model.DownloadState
import app.sitara.music.core.model.Palette
import app.sitara.music.core.model.ScrobbleAccount
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.SitaraSettings
import app.sitara.music.core.model.SongDownload
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

sealed interface ConnectStatus {
    data object Off : ConnectStatus
    data object Starting : ConnectStatus
    data class Running(val url: String, val pin: String) : ConnectStatus
    data object Failed : ConnectStatus
}

enum class BackupFailure { NOT_A_BACKUP, DAMAGED, NEWER_VERSION, UNREADABLE, UNWRITABLE }

sealed interface BackupStatus {
    data object Idle : BackupStatus
    data object Working : BackupStatus
    data class BackedUp(val likedSongs: Int, val playlists: Int, val plays: Int) : BackupStatus
    data class Restored(val likedSongs: Int, val playlists: Int, val plays: Int) : BackupStatus
    data object LibraryRestoredSettingsFailed : BackupStatus
    data class Failed(val failure: BackupFailure) : BackupStatus
}

interface BackupActions {
    fun backUp(uri: String) = Unit
    fun restore(uri: String) = Unit
    object None : BackupActions
}

sealed interface SignInStep {
    data object Idle : SignInStep
    data object Checking : SignInStep
    data object InBrowser : SignInStep
    data class Failed(val problem: SignInProblem) : SignInStep
}

enum class SignInProblem { REFUSED, OFFLINE }

data class ScrobbleServiceState(
    val service: ScrobbleService, val account: ScrobbleAccount? = null, val pending: Int = 0,
    val lastSentAt: Long? = null, val available: Boolean = true, val signIn: SignInStep = SignInStep.Idle,
)

data class ScrobblingState(val paused: Boolean = false, val services: List<ScrobbleServiceState> = ScrobbleService.entries.map(::ScrobbleServiceState)) {
    val summary: String
        @Composable get() {
            val connected = services.filter { it.account != null }
            return when {
                connected.isEmpty() -> stringResource(R.string.settings_off)
                paused -> stringResource(R.string.settings_status_paused)
                else -> connected.map { it.service.displayName() }.joinToString(" · ")
            }
        }
}

interface ScrobblingActions {
    fun connectListenBrainz(token: String) = Unit
    fun signInToLastFm() = Unit
    fun finishLastFmSignIn() = Unit
    fun cancelSignIn(service: ScrobbleService) = Unit
    fun sendNow() = Unit
    fun disconnect(service: ScrobbleService) = Unit
    fun setLibraryOnly(service: ScrobbleService, libraryOnly: Boolean) = Unit
    fun setPaused(paused: Boolean) = Unit
    object None : ScrobblingActions
}

@Composable
fun SettingsScreen(
    settings: SitaraSettings, onChange: (SitaraSettings) -> Unit, downloads: List<SongDownload>, onRemoveAllDownloads: () -> Unit,
    onBack: () -> Unit, modifier: Modifier = Modifier, likedIds: Set<String> = emptySet(),
    equaliserSummary: String = stringResource(R.string.settings_off), onOpenEqualiser: () -> Unit = {}, onOpenStats: () -> Unit = {},
    onClearHistory: () -> Unit = {}, onImportPlaylist: () -> Unit = {}, onOpenBackup: () -> Unit = {},
    scrobblingSummary: String = stringResource(R.string.settings_off), onOpenScrobbling: () -> Unit = {},
    contentPadding: PaddingValues = PaddingValues(), export: DownloadExport = DownloadExport.Idle,
    onExportDownloads: () -> Unit = {}, connectStatus: ConnectStatus = ConnectStatus.Off,
) = LazyColumn(modifier.fillMaxSize().testTag("settings-content"), contentPadding = contentPadding) {
    item("title") { SettingsHeader(R.string.settings_title, onBack) }
    item("appearance") { AppearanceSettings(settings, onChange) }
    item("motion") { SettingsGroup(R.string.settings_motion) { switch(R.string.settings_reduced_motion, R.string.settings_reduced_motion_description, settings.reducedMotion) { onChange(settings.copy(reducedMotion = it)) } } }
    item("playback") { PlaybackSettings(settings, onChange) }
    item("sound") {
        SettingsGroup(R.string.settings_sound) {
            link(R.string.settings_equaliser, equaliserSummary, onOpenEqualiser)
            switch(R.string.settings_normalise_loudness, R.string.settings_normalise_loudness_description, settings.normalisation) { onChange(settings.copy(normalisation = it)) }
            switch(R.string.settings_skip_silence, R.string.settings_skip_silence_description, settings.skipSilence) { onChange(settings.copy(skipSilence = it)) }
            row { CrossfadeRow(settings.crossfadeSeconds) { onChange(settings.copy(crossfadeSeconds = it)) } }
            switch(R.string.settings_automix, R.string.settings_automix_description, settings.automix) { onChange(settings.copy(automix = it)) }
        }
    }
    item("library") {
        SettingsGroup(R.string.settings_library) {
            link(R.string.settings_import_playlist, stringResource(R.string.settings_import_playlist_value), onImportPlaylist)
            link(R.string.settings_backup_and_restore, stringResource(R.string.settings_backup_and_restore_value), onOpenBackup)
        }
    }
    item("history") { HistorySettings(settings, onChange, onOpenStats, onClearHistory, scrobblingSummary, onOpenScrobbling) }
    item("downloads") { DownloadSettings(settings, onChange, downloads, likedIds, onRemoveAllDownloads, export, onExportDownloads) }
    item("experience") {
        SettingsGroup(R.string.settings_experience) {
            switch(R.string.settings_ambient_canvas, R.string.settings_ambient_canvas_description, settings.ambientCanvas, "setting-ambient-canvas") { onChange(settings.copy(ambientCanvas = it)) }
            switch(R.string.settings_waveform_scrubber, R.string.settings_waveform_scrubber_description, settings.waveformScrubber, "setting-waveform-scrubber") { onChange(settings.copy(waveformScrubber = it)) }
            switch(R.string.settings_transliterate_lyrics, R.string.settings_transliterate_lyrics_description, settings.showTransliteration, "setting-transliterate-lyrics") { onChange(settings.copy(showTransliteration = it)) }
        }
    }
    item("connect") { ConnectSettings(settings, onChange, connectStatus) }
}

@Composable
private fun ConnectSettings(settings: SitaraSettings, onChange: (SitaraSettings) -> Unit, status: ConnectStatus) = SettingsGroup(R.string.settings_connect_section) {
    row {
        SwitchRow(R.string.settings_lan_connect, R.string.settings_lan_connect_description, settings.lanConnectEnabled, Modifier.testTag("setting-lan-connect")) { onChange(settings.copy(lanConnectEnabled = it)) }
        if (settings.lanConnectEnabled) {
            val colors = MaterialTheme.colorScheme
            val (text, color) = when (status) {
                is ConnectStatus.Running -> stringResource(R.string.settings_lan_connect_running, status.url, status.pin) to colors.primary
                ConnectStatus.Failed -> stringResource(R.string.settings_lan_connect_failed) to colors.error
                ConnectStatus.Starting, ConnectStatus.Off -> stringResource(R.string.settings_lan_connect_starting) to colors.onSurfaceVariant
            }
            SubText(text, color, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp).testTag("lan-connect-status").semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun AppearanceSettings(settings: SitaraSettings, onChange: (SitaraSettings) -> Unit) {
    val wallpaperAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val wallpaper = wallpaperAvailable && settings.dynamicColor
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pick: (AccentColor) -> Unit = { onChange(settings.copy(accent = it, dynamicColor = false)) }
    SettingsGroup(R.string.settings_appearance) {
        row {
            AppearancePreview()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(DarkMode.SYSTEM to R.string.settings_theme_system, DarkMode.LIGHT to R.string.settings_theme_light, DarkMode.DARK to R.string.settings_theme_dark).forEach { (mode, res) ->
                    Segment(stringResource(res), settings.darkMode == mode, Modifier.weight(1f)) { onChange(settings.copy(darkMode = mode)) }
                }
            }
        }
        switch(R.string.settings_pure_black, R.string.settings_pure_black_description, settings.pureBlack) { onChange(settings.copy(pureBlack = it)) }
        if (wallpaperAvailable) switch(R.string.settings_wallpaper_colours, R.string.settings_wallpaper_colours_description, settings.dynamicColor) { onChange(settings.copy(dynamicColor = it)) }
        row {
            Column(Modifier.selectableGroup()) {
                LabelBlock(stringResource(R.string.settings_palette), stringResource(R.string.settings_palette_description), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                val current = Palette.of(settings.accent, settings.surfaceTone).takeIf { !wallpaper }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp)) {
                    Palette.entries.forEach { p -> PaletteCard(p, dark, p == current) { onChange(settings.copy(accent = p.accent, surfaceTone = p.tone, dynamicColor = false)) } }
                }
            }
        }
        row {
            Column(Modifier.selectableGroup()) {
                LabelBlock(
                    stringResource(R.string.settings_accent),
                    stringResource(if (wallpaper) R.string.settings_accent_description_wallpaper else R.string.settings_accent_description),
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    AccentColor.entries.forEach { a -> accentTone(a, dark)?.let { Swatch(a.displayName(), it, !wallpaper && settings.accent == a) { pick(a) } } }
                }
                Choice(AccentColor.ARTWORK.displayName(), !wallpaper && settings.accent == AccentColor.ARTWORK, stringResource(R.string.settings_accent_artwork_description)) { pick(AccentColor.ARTWORK) }
            }
        }
        switch(R.string.settings_artwork_colours, R.string.settings_artwork_colours_description, settings.artworkColorsAcrossApp) { onChange(settings.copy(artworkColorsAcrossApp = it)) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) row { LanguageRow() }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(LocaleManager::class.java) }
    var current by remember { mutableStateOf(manager?.applicationLocales?.toLanguageTags().orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val choices = listOf("" to stringResource(R.string.settings_language_system), "en" to "English", "bn" to "বাংলা")
    LinkRow(R.string.settings_language, choices.firstOrNull { current.startsWith(it.first) && it.first.isNotEmpty() }?.second ?: choices[0].second) { picking = true }
    if (picking) {
        SitaraSheet({ picking = false }) { close ->
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp).selectableGroup()) {
                choices.forEach { (tag, label) ->
                    Choice(label, if (tag.isEmpty()) current.isEmpty() else current.startsWith(tag)) {
                        close { current = tag; manager?.applicationLocales = if (tag.isEmpty()) LocaleList.getEmptyLocaleList() else LocaleList.forLanguageTags(tag) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppearancePreview() {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.settings_preview_description)
    Column(
        Modifier.padding(16.dp).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(colors.background).padding(12.dp)
            .testTag("appearance-preview").clearAndSetSemantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(R.string.settings_preview_chill to true, R.string.settings_preview_focus to false, R.string.settings_preview_party to false).forEach { (res, sel) ->
                Text(
                    stringResource(res), style = MaterialTheme.typography.labelLarge, color = if (sel) colors.onPrimary else colors.onSurfaceVariant,
                    modifier = Modifier.clip(CircleShape).background(if (sel) colors.primary else colors.surfaceContainerHigh).padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(colors.surfaceContainerHigh).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(48.dp).clip(RoundedCornerShape(SitaraRadius.Cover)).background(Brush.linearGradient(listOf(colors.primary, colors.surfaceContainerHighest))))
                LabelBlock(stringResource(R.string.settings_preview_song_title), stringResource(R.string.settings_preview_artist), Modifier.weight(1f).padding(horizontal = 12.dp))
                Box(Modifier.size(40.dp).clip(CircleShape).background(colors.primary), contentAlignment = Alignment.Center) {
                    Icon(SitaraIcons.Play, null, tint = colors.onPrimary, modifier = Modifier.size(20.dp))
                }
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(colors.surfaceContainerHighest)) { Box(Modifier.fillMaxWidth(0.4f).fillMaxHeight().background(colors.primary)) }
        }
    }
}

@Composable
private fun Segment(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier.heightIn(min = SitaraSpacing.TouchTarget).clip(CircleShape).background(if (selected) colors.primary else colors.surfaceContainerHigh)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 8.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = MaterialTheme.typography.labelLarge, color = if (selected) colors.onPrimary else colors.onSurface) }
}

@Composable
private fun PaletteCard(palette: Palette, dark: Boolean, selected: Boolean, onClick: () -> Unit) {
    val scheme = sitaraColorScheme(dark, accent = accentTone(palette.accent, dark), tint = surfaceTint(palette.tone))
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.width(76.dp).clip(RoundedCornerShape(SitaraRadius.Cover)).selectable(selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 8.dp).semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
            if (selected) Box(Modifier.size(52.dp).border(2.dp, colors.onSurface, CircleShape))
            Row(Modifier.size(42.dp).clip(CircleShape).border(1.dp, colors.outlineVariant, CircleShape)) {
                Box(Modifier.weight(1f).fillMaxHeight().background(scheme.surfaceContainerHigh))
                Box(Modifier.weight(1f).fillMaxHeight().background(scheme.primary))
            }
            if (selected) Icon(SitaraIcons.Check, null, tint = colors.onSurface, modifier = Modifier.size(18.dp).offset(16.dp, 16.dp))
        }
        Text(palette.displayName(), style = MaterialTheme.typography.labelMedium, color = colors.onSurface, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun Swatch(label: String, tone: Color, selected: Boolean, onClick: () -> Unit) = Box(
    Modifier.size(SitaraSpacing.TouchTarget).clip(CircleShape).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = label },
    contentAlignment = Alignment.Center,
) {
    if (selected) Box(Modifier.size(46.dp).border(2.dp, MaterialTheme.colorScheme.onSurface, CircleShape))
    Box(Modifier.size(36.dp).clip(CircleShape).background(tone), contentAlignment = Alignment.Center) {
        if (selected) Icon(SitaraIcons.Check, null, tint = Color(ArtworkPalette.inkOn(tone.toArgb())), modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun PlaybackSettings(settings: SitaraSettings, onChange: (SitaraSettings) -> Unit) {
    var picking by rememberSaveable { mutableStateOf<Boolean?>(null) }
    SettingsGroup(R.string.settings_playback) {
        link(R.string.settings_quality_wifi, settings.wifiQuality.displayName()) { picking = true }
        link(R.string.settings_quality_mobile, settings.mobileQuality.displayName()) { picking = false }
    }
    picking?.let { wifi ->
        val current = if (wifi) settings.wifiQuality else settings.mobileQuality
        SitaraSheet({ picking = null }) { close ->
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(vertical = 8.dp).selectableGroup()) {
                Text(
                    stringResource(if (wifi) R.string.settings_quality_wifi else R.string.settings_quality_mobile),
                    style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
                AudioQuality.entries.forEach { quality ->
                    val descRes = when (quality) {
                        AudioQuality.AUTO -> if (wifi) R.string.settings_quality_auto_wifi else R.string.settings_quality_auto_mobile
                        AudioQuality.HIGH -> R.string.settings_quality_high_description
                        AudioQuality.NORMAL -> R.string.settings_quality_normal_description
                        AudioQuality.DATA_SAVER -> R.string.settings_quality_data_saver_description
                    }
                    Choice(quality.displayName(), quality == current, stringResource(descRes)) {
                        close { onChange(if (wifi) settings.copy(wifiQuality = quality) else settings.copy(mobileQuality = quality)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistorySettings(settings: SitaraSettings, onChange: (SitaraSettings) -> Unit, onOpenStats: () -> Unit, onClear: () -> Unit, scrobblingSummary: String, onOpenScrobbling: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    SettingsGroup(R.string.settings_listening_history) {
        link(R.string.settings_your_stats, stringResource(R.string.settings_your_stats_value), onOpenStats)
        link(R.string.settings_scrobbling, scrobblingSummary, onOpenScrobbling)
        switch(R.string.settings_pause_history, R.string.settings_pause_history_description, settings.pauseListeningHistory) { onChange(settings.copy(pauseListeningHistory = it)) }
        row {
            if (confirming) {
                ConfirmBlock(stringResource(R.string.settings_clear_history_confirm), R.string.settings_clear_history_button, R.string.settings_keep_history, { confirming = false; onClear() }, { confirming = false }, Modifier.fillMaxWidth().padding(16.dp))
            } else {
                LabelBlock(stringResource(R.string.settings_clear_history), stringResource(R.string.settings_clear_history_description), Modifier.fillMaxWidth().clickable(role = Role.Button) { confirming = true }.padding(16.dp))
            }
        }
    }
}

@Composable
private fun DownloadSettings(
    settings: SitaraSettings, onChange: (SitaraSettings) -> Unit, downloads: List<SongDownload>, likedIds: Set<String>,
    onRemoveAll: () -> Unit, export: DownloadExport, onExport: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    var pickingCap by rememberSaveable { mutableStateOf(false) }
    val usedBytes = downloads.sumOf { it.bytes }
    val cap = downloadCapLabel(settings.downloadCap)
    val downloadedIds = downloads.filter { it.state == DownloadState.DOWNLOADED }.mapTo(HashSet()) { it.track.id }
    val summary = if (downloads.isEmpty()) stringResource(R.string.settings_nothing_downloaded) else storageSummary(usedBytes, downloads.size, settings.downloadCap)
    SettingsGroup(R.string.settings_downloads) {
        switch(R.string.settings_wifi_only, R.string.settings_wifi_only_description, settings.downloadOnWifiOnly) { onChange(settings.copy(downloadOnWifiOnly = it)) }
        row {
            SwitchRow(R.string.settings_download_liked, R.string.settings_download_liked_description, settings.downloadLikedSongs, Modifier.testTag("download-liked")) { onChange(settings.copy(downloadLikedSongs = it)) }
            if (settings.downloadLikedSongs) {
                val likedText = if (likedIds.isEmpty()) stringResource(R.string.settings_download_liked_none) else pluralStringResource(R.plurals.settings_download_liked_count, likedIds.size, likedIds.count { it in downloadedIds }, likedIds.size)
                SubText(likedText, MaterialTheme.colorScheme.primary, Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp).testTag("download-liked-count"))
            }
        }
        row {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { pickingCap = true }.padding(16.dp).testTag("download-storage"), verticalAlignment = Alignment.CenterVertically) {
                LabelBlock(stringResource(R.string.settings_storage_used), summary, Modifier.weight(1f).padding(end = 12.dp)) {
                    Text(stringResource(R.string.settings_download_cap_value, cap), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
                if (downloads.isNotEmpty() && !confirming) PillButton(stringResource(R.string.settings_remove_all), { confirming = true }, primary = false)
            }
        }
        row {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    TitleText(stringResource(R.string.settings_export_folder))
                    SubText(
                        exportSummary(export) ?: stringResource(R.string.settings_export_description),
                        if (export is DownloadExport.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (downloadedIds.isNotEmpty() && export !is DownloadExport.Working) PillButton(stringResource(R.string.settings_export), onExport, primary = false)
            }
            if (export is DownloadExport.Done && export.failures.isNotEmpty()) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) { export.failures.forEach { SubText(exportFailure(it)) } }
            }
            if (downloads.isNotEmpty() && confirming) {
                ConfirmBlock(pluralStringResource(R.plurals.settings_remove_all_confirm, downloads.size, downloads.size), R.string.settings_remove_all_downloads, R.string.settings_keep, { confirming = false; onRemoveAll() }, { confirming = false }, Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
            }
        }
    }
    if (pickingCap) SitaraSheet({ pickingCap = false }) { close -> DownloadCapSheet(usedBytes, downloads.size, settings.downloadCap) { picked -> close { onChange(settings.copy(downloadCap = picked)) } } }
}

@Composable
fun DownloadCapSheet(usedBytes: Long, songs: Int, selected: DownloadCap, onSelect: (DownloadCap) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
    val colors = MaterialTheme.colorScheme
    Text(stringResource(R.string.settings_download_cap), style = MaterialTheme.typography.headlineSmall, color = colors.onSurface)
    BodyText(storageSummary(usedBytes, songs, selected), modifier = Modifier.padding(top = 4.dp).testTag("download-cap-used"))
    SubText(stringResource(R.string.settings_download_cap_description), modifier = Modifier.padding(vertical = 8.dp).testTag("download-cap-description"))
    Column(Modifier.selectableGroup()) {
        DownloadCap.entries.forEachIndexed { index, cap ->
            if (index > 0) InsetDivider()
            Choice(downloadCapLabel(cap), cap == selected) { onSelect(cap) }
        }
    }
    SubText(stringResource(R.string.settings_download_cap_keep_playing), modifier = Modifier.padding(top = 8.dp, bottom = 16.dp).testTag("download-cap-keep"))
}

@Composable
fun BackupScreen(status: BackupStatus, onBackUp: () -> Unit, onRestore: () -> Unit, onBack: () -> Unit, contentPadding: PaddingValues = PaddingValues()) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val working = status == BackupStatus.Working
    LazyColumn(Modifier.fillMaxSize().testTag("backup-content"), contentPadding = contentPadding) {
        item("title") { SettingsHeader(R.string.settings_backup_and_restore, onBack, R.string.settings_backup_intro) }
        item("back-up") { SettingsGroup(R.string.settings_back_up) { row { BackupActionRow(R.string.settings_back_up_description, R.string.settings_back_up_button, !working, true, onBackUp) } } }
        item("restore") {
            SettingsGroup(R.string.settings_restore) {
                row {
                    if (confirming) {
                        ConfirmBlock(stringResource(R.string.settings_restore_confirm), R.string.settings_choose_backup, R.string.settings_cancel, { confirming = false; onRestore() }, { confirming = false }, Modifier.fillMaxWidth().padding(16.dp))
                    } else {
                        BackupActionRow(R.string.settings_restore_description, R.string.settings_restore_button, !working, false) { confirming = true }
                    }
                }
            }
        }
        if (status != BackupStatus.Idle) item("status") { BackupStatusCard(status) }
    }
}

@Composable
private fun BackupActionRow(@StringRes descRes: Int, @StringRes btnRes: Int, showButton: Boolean, primary: Boolean, onClick: () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SubText(stringResource(descRes))
        if (showButton) PillButton(stringResource(btnRes), onClick, primary = primary)
    }

@Composable
private fun BackupStatusCard(status: BackupStatus) = Column(
    Modifier.padding(horizontal = SitaraSpacing.Gutter).fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    val colors = MaterialTheme.colorScheme
    @Composable fun summary(@StringRes res: Int, liked: Int, playlists: Int, plays: Int) = BodyText(
        stringResource(res, counted(R.plurals.settings_backup_liked_songs, liked), counted(R.plurals.settings_backup_playlists, playlists), counted(R.plurals.settings_backup_plays, plays)),
        colors.onSurface,
    )
    when (status) {
        BackupStatus.Idle -> Unit
        BackupStatus.Working -> { BodyText(stringResource(R.string.settings_working), colors.onSurface); LinearProgressIndicator(Modifier.fillMaxWidth()) }
        is BackupStatus.BackedUp -> summary(R.string.settings_backed_up, status.likedSongs, status.playlists, status.plays)
        is BackupStatus.Restored -> summary(R.string.settings_restored, status.likedSongs, status.playlists, status.plays)
        BackupStatus.LibraryRestoredSettingsFailed -> BodyText(stringResource(R.string.settings_backup_settings_failed), colors.error)
        is BackupStatus.Failed -> BodyText(
            stringResource(
                when (status.failure) {
                    BackupFailure.NOT_A_BACKUP -> R.string.settings_backup_not_a_backup
                    BackupFailure.DAMAGED -> R.string.settings_backup_damaged
                    BackupFailure.NEWER_VERSION -> R.string.settings_backup_newer_version
                    BackupFailure.UNREADABLE -> R.string.settings_backup_unreadable
                    BackupFailure.UNWRITABLE -> R.string.settings_backup_unwritable
                },
            ),
            colors.error,
        )
    }
}

@Composable
fun ScrobblingScreen(
    state: ScrobblingState, actions: ScrobblingActions, onBack: () -> Unit, modifier: Modifier = Modifier,
    zone: ZoneId = ZoneId.systemDefault(), nowMs: Long = System.currentTimeMillis(), contentPadding: PaddingValues = PaddingValues(),
) = LazyColumn(modifier.fillMaxSize().testTag("scrobbling-content"), contentPadding = contentPadding) {
    item("title") { SettingsHeader(R.string.settings_scrobbling, onBack, R.string.settings_scrobbling_intro) }
    if (state.services.any { it.account != null }) item("pause") { SettingsGroup(R.string.settings_all_services) { switch(R.string.settings_pause_scrobbling, R.string.settings_pause_scrobbling_description, state.paused, onChange = actions::setPaused) } }
    state.services.forEach { service -> item(service.service.name) { ServiceGroup(service, state.paused, actions, zone, nowMs) } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ServiceGroup(state: ScrobbleServiceState, paused: Boolean, actions: ScrobblingActions, zone: ZoneId, nowMs: Long) {
    val account = state.account
    SettingsGroup(state.service.displayName()) {
        row {
            FlowRow(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
                TitleText(
                    when {
                        account != null -> stringResource(R.string.settings_signed_in_as, account.userName)
                        !state.available -> stringResource(R.string.settings_needs_api_key)
                        state.service == ScrobbleService.LISTENBRAINZ -> stringResource(R.string.settings_connect_token)
                        else -> stringResource(R.string.settings_connect_lastfm)
                    },
                    Modifier.padding(end = 12.dp),
                )
                StatusChip(state, paused)
            }
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    !state.available -> BodyText(stringResource(R.string.settings_no_api_key_description))
                    account == null || account.signInNeeded -> SignInForm(state, actions)
                    else -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BodyText(lastSent(state.lastSentAt, zone, nowMs), modifier = Modifier.weight(1f).padding(end = 12.dp))
                            if (state.pending > 0) PendingBadge(state.pending)
                        }
                        ConnectedActions(state, actions)
                    }
                }
            }
        }
        if (account != null && !account.signInNeeded) {
            switch(R.string.settings_library_only, R.string.settings_library_only_description, account.libraryOnly) { actions.setLibraryOnly(state.service, it) }
        }
    }
}

@Composable
private fun ConnectedActions(state: ScrobbleServiceState, actions: ScrobblingActions) {
    var confirming by rememberSaveable(state.service) { mutableStateOf(false) }
    if (confirming) {
        val service = state.service.displayName()
        BodyText(if (state.pending > 0) pluralStringResource(R.plurals.settings_disconnect_confirm_pending, state.pending, state.pending, service) else stringResource(R.string.settings_disconnect_confirm, service), MaterialTheme.colorScheme.onSurface)
        ActionFlowRow {
            PillButton(stringResource(R.string.settings_disconnect), { confirming = false; actions.disconnect(state.service) })
            PillButton(stringResource(R.string.settings_stay_connected), { confirming = false }, primary = false)
        }
    } else {
        ActionFlowRow {
            if (state.pending > 0) PillButton(stringResource(R.string.settings_send_now), actions::sendNow)
            PillButton(stringResource(R.string.settings_disconnect), { confirming = true }, primary = false)
        }
    }
}

@Composable
private fun SignInForm(state: ScrobbleServiceState, actions: ScrobblingActions) {
    val step = state.signIn
    if (state.account?.signInNeeded == true) {
        val service = state.service.displayName()
        BodyText(if (state.pending > 0) pluralStringResource(R.plurals.settings_sign_in_ended_pending, state.pending, state.pending, service) else stringResource(R.string.settings_sign_in_ended, service))
    }
    when (state.service) {
        ScrobbleService.LISTENBRAINZ -> {
            var token by remember { mutableStateOf("") }
            val problem = (step as? SignInStep.Failed)?.problem
            val problemText = problem?.let { problemWords(state.service, it) }
            OutlinedTextField(
                token, { token = it; if (problem != null) actions.cancelSignIn(state.service) }, Modifier.fillMaxWidth().testTag("listenbrainz-token"),
                label = { Text(stringResource(R.string.settings_user_token)) }, singleLine = true, enabled = step != SignInStep.Checking,
                visualTransformation = PasswordVisualTransformation(), isError = problem != null,
                supportingText = { Text(problemText ?: stringResource(R.string.settings_token_help), Modifier.semantics { if (problem != null) liveRegion = LiveRegionMode.Polite }) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (token.isNotBlank()) actions.connectListenBrainz(token) }),
            )
            when {
                step == SignInStep.Checking -> BodyText(stringResource(R.string.settings_checking_token))
                token.isNotBlank() -> PillButton(stringResource(R.string.settings_connect), { actions.connectListenBrainz(token) })
            }
        }
        ScrobbleService.LASTFM -> when (step) {
            SignInStep.InBrowser -> {
                BodyText(stringResource(R.string.settings_lastfm_allow))
                ActionFlowRow {
                    PillButton(stringResource(R.string.settings_allowed_it), actions::finishLastFmSignIn)
                    PillButton(stringResource(R.string.settings_cancel), { actions.cancelSignIn(state.service) }, primary = false)
                }
            }
            SignInStep.Checking -> BodyText(stringResource(R.string.settings_checking_lastfm))
            else -> {
                BodyText((step as? SignInStep.Failed)?.problem?.let { problemWords(state.service, it) } ?: stringResource(R.string.settings_lastfm_sign_in_help))
                PillButton(stringResource(if (state.account == null) R.string.settings_sign_in_lastfm else R.string.settings_sign_in_again), actions::signInToLastFm)
            }
        }
    }
}

@Composable
private fun StatusChip(state: ScrobbleServiceState, paused: Boolean) {
    val colors = MaterialTheme.colorScheme
    val account = state.account
    val (labelRes, dot) = when {
        !state.available -> R.string.settings_status_unavailable to colors.outline
        account == null -> R.string.settings_status_not_connected to colors.outline
        account.signInNeeded -> R.string.settings_sign_in_again to colors.error
        paused -> R.string.settings_status_paused to colors.outline
        else -> R.string.settings_status_connected to colors.primary
    }
    val label = stringResource(labelRes)
    val desc = stringResource(R.string.settings_status_description, state.service.displayName(), label)
    Row(Modifier.clip(CircleShape).background(colors.surfaceContainerHighest).padding(horizontal = 10.dp, vertical = 6.dp).semantics(mergeDescendants = true) { contentDescription = desc }, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
        Text(label, style = MaterialTheme.typography.labelMedium, color = colors.onSurface, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
    }
}

@Composable
private fun PendingBadge(count: Int) {
    val spoken = pluralStringResource(R.plurals.settings_plays_waiting, count, count)
    Text(
        pluralStringResource(R.plurals.settings_pending_badge, count, count), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimary, maxLines = 1,
        modifier = Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.primary).padding(horizontal = 10.dp, vertical = 4.dp).clearAndSetSemantics { contentDescription = spoken },
    )
}

@Composable
private fun problemWords(service: ScrobbleService, problem: SignInProblem) = when (problem) {
    SignInProblem.OFFLINE -> stringResource(R.string.settings_problem_offline, service.displayName())
    SignInProblem.REFUSED -> stringResource(if (service == ScrobbleService.LISTENBRAINZ) R.string.settings_problem_refused_listenbrainz else R.string.settings_problem_refused_lastfm)
}

@Composable
private fun lastSent(sentAt: Long?, zone: ZoneId, nowMs: Long): String {
    sentAt ?: return stringResource(R.string.settings_nothing_sent)
    val sent = Instant.ofEpochMilli(sentAt).atZone(zone)
    return if (sent.toLocalDate() == Instant.ofEpochMilli(nowMs).atZone(zone).toLocalDate()) {
        stringResource(R.string.settings_last_sent_today, sent.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)))
    } else {
        stringResource(R.string.settings_last_sent, sent.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))
    }
}

@Composable
private fun counted(plural: Int, count: Int) = pluralStringResource(plural, count, "%,d".format(count))

@Composable
private fun storageSummary(usedBytes: Long, songs: Int, cap: DownloadCap): String {
    val songText = pluralStringResource(R.plurals.settings_songs, songs, songs)
    val used = formatBytes(usedBytes)
    return if (cap == DownloadCap.OFF) stringResource(R.string.settings_storage_summary, songText, used) else stringResource(R.string.settings_download_cap_summary, used, downloadCapLabel(cap), songText)
}

@Composable
internal fun downloadCapLabel(cap: DownloadCap) = cap.bytes?.let { stringResource(R.string.settings_download_cap_gb, (it / 1_000_000_000L).toInt()) } ?: stringResource(R.string.settings_download_cap_off)

@Composable
private fun CrossfadeRow(seconds: Int, onChange: (Int) -> Unit) {
    val off = stringResource(R.string.settings_off)
    val title = stringResource(R.string.settings_crossfade)
    val spoken = if (seconds == 0) off else pluralStringResource(R.plurals.settings_crossfade_seconds, seconds, seconds)
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TitleText(title, Modifier.weight(1f))
            BodyText(if (seconds == 0) off else stringResource(R.string.settings_crossfade_value, seconds))
        }
        SubText(stringResource(R.string.settings_crossfade_description))
        Slider(
            seconds.toFloat(), { it.roundToInt().let { picked -> if (picked != seconds) onChange(picked) } },
            valueRange = 0f..SitaraSettings.MAX_CROSSFADE_SECONDS.toFloat(), steps = SitaraSettings.MAX_CROSSFADE_SECONDS - 1,
            colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.semantics { contentDescription = title; stateDescription = spoken },
        )
    }
}

private class SettingsGroupScope(private val col: ColumnScope) {
    private var count = 0

    @Composable fun row(content: @Composable ColumnScope.() -> Unit) { if (count++ > 0) InsetDivider(); col.content() }
    @Composable fun switch(@StringRes title: Int, @StringRes desc: Int, checked: Boolean, tag: String? = null, onChange: (Boolean) -> Unit) = row { SwitchRow(title, desc, checked, if (tag != null) Modifier.testTag(tag) else Modifier, onChange) }
    @Composable fun link(@StringRes title: Int, value: String, onClick: () -> Unit) = row { LinkRow(title, value, onClick) }
}

@Composable
private fun SettingsHeader(@StringRes titleRes: Int, onBack: () -> Unit, @StringRes introRes: Int? = null) {
    GlassIconButton(SitaraIcons.Back, stringResource(R.string.settings_back), onBack, Modifier.padding(start = 12.dp, top = 8.dp))
    LargeTitle(stringResource(titleRes))
    if (introRes != null) BodyText(stringResource(introRes), modifier = Modifier.padding(start = SitaraSpacing.Gutter, end = SitaraSpacing.Gutter, bottom = 20.dp))
}

@Composable
private fun ConfirmBlock(prompt: String, @StringRes confirmRes: Int, @StringRes cancelRes: Int, onConfirm: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) =
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BodyText(prompt, MaterialTheme.colorScheme.onSurface)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PillButton(stringResource(confirmRes), onConfirm)
            PillButton(stringResource(cancelRes), onCancel, primary = false)
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActionFlowRow(content: @Composable FlowRowScope.() -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun TitleText(text: String, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = modifier)

@Composable
private fun BodyText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.bodyMedium, color = color, modifier = modifier)

@Composable
private fun SubText(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, modifier: Modifier = Modifier) = Text(text, style = MaterialTheme.typography.bodySmall, color = color, modifier = modifier)

@Composable
private fun LabelBlock(title: String, subtitle: String, modifier: Modifier = Modifier, extra: (@Composable ColumnScope.() -> Unit)? = null) = Column(modifier) {
    TitleText(title)
    SubText(subtitle)
    extra?.invoke(this)
}

@Composable
private fun LinkRow(@StringRes titleRes: Int, value: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).clickable(role = Role.Button, onClick = onClick).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        TitleText(stringResource(titleRes), Modifier.weight(1f).padding(end = 12.dp))
        BodyText(value)
        Icon(SitaraIcons.Back, null, tint = colors.onSurfaceVariant, modifier = Modifier.padding(start = 8.dp).size(20.dp).graphicsLayer { rotationZ = 180f })
    }
}

@Composable
private fun SwitchRow(@StringRes titleRes: Int, @StringRes descRes: Int, checked: Boolean, modifier: Modifier = Modifier, onCheckedChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onCheckedChange).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        LabelBlock(stringResource(titleRes), stringResource(descRes), Modifier.weight(1f).padding(end = 12.dp))
        Switch(checked, null, colors = SwitchDefaults.colors(checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary))
    }
}

@Composable
private fun SettingsGroup(@StringRes titleRes: Int, content: @Composable SettingsGroupScope.() -> Unit) = SettingsGroup(stringResource(titleRes), content)

@Composable
private fun SettingsGroup(title: String, content: @Composable SettingsGroupScope.() -> Unit) = Column(Modifier.padding(bottom = 20.dp)) {
    SectionHeader(title)
    Column(Modifier.padding(horizontal = SitaraSpacing.Gutter).fillMaxWidth().clip(RoundedCornerShape(SitaraRadius.Tile)).background(MaterialTheme.colorScheme.surfaceContainer)) { SettingsGroupScope(this).content() }
}

@Composable
private fun InsetDivider() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)

@Composable
private fun Choice(label: String, selected: Boolean, description: String? = null, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().defaultMinSize(minHeight = 56.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            description?.let { SubText(it) }
        }
        RadioButton(selected, null, colors = RadioButtonDefaults.colors(selectedColor = colors.primary, unselectedColor = colors.onSurfaceVariant))
    }
}
