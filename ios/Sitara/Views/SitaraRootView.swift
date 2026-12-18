import SwiftUI
import UIKit

/// Primary destinations across both iPhone floating dock and iPad sidebar navigation.
enum SitaraTab: String, CaseIterable, Identifiable {
    case home, search, library, equalizer, settings
    var id: String { rawValue }
    var accessibilityIdentifier: String { "nav-\(rawValue)" }

    var systemImage: String {
        switch self {
        case .home: "house.fill"
        case .search: "magnifyingglass"
        case .library: "music.note.list"
        case .equalizer: "slider.vertical.3"
        case .settings: "gearshape.fill"
        }
    }

    @MainActor func localizedTitle(in store: SitaraStore) -> String {
        switch self {
        case .home: store.l("nav_home", en: "Home", bn: "হোম")
        case .search: store.l("nav_search", en: "Search", bn: "খুঁজুন")
        case .library: store.l("nav_library", en: "Library", bn: "লাইব্রেরি")
        case .equalizer: store.l("nav_equalizer", en: "Equalizer", bn: "ইকুয়ালাইজার")
        case .settings: store.l("nav_settings", en: "Settings", bn: "সেটিংস")
        }
    }

    @MainActor func localizedCompactTitle(in store: SitaraStore) -> String {
        switch self {
        case .home: store.l("nav_home_short", en: "Home", bn: "হোম")
        case .search: store.l("nav_search_short", en: "Search", bn: "খুঁজুন")
        case .library: store.l("nav_library_short", en: "Library", bn: "লাইব্রেরি")
        case .equalizer: store.l("nav_eq_short", en: "EQ", bn: "ইকিউ")
        case .settings: store.l("nav_settings_short", en: "Settings", bn: "সেটিংস")
        }
    }
}

/// Root adaptive container switching cleanly between iPad NavigationSplitView and iPhone floating dock.
struct SitaraRootView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.horizontalSizeClass) private var horizontalSizeClass
    @Environment(\.colorScheme) private var systemColorScheme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var selectedTab: SitaraTab = .home
    @State private var showNowPlaying = false
    @State private var showCommandPalette = false
    @State private var showPosterStudio = false
    @State private var showSignalPath = false
    @State private var showTasteDna = false
    @State private var columnVisibility: NavigationSplitViewVisibility = .all

    private var resolvedTokens: CarbonTokens {
        CarbonTokens.resolve(themeMode: store.themeMode, material: store.material,
                             palette: store.palette, systemScheme: systemColorScheme)
    }
    private var preferredScheme: ColorScheme? {
        store.themeMode == .system ? nil : (store.themeMode == .dark ? .dark : .light)
    }

    var body: some View {
        let tokens = resolvedTokens
        ZStack {
            AtmosphericBackdropView(tokens: tokens, energy: Double(store.telemetry.rms),
                                    reduceMotion: reduceMotion, isStatic: !store.isPlaying)
                .ignoresSafeArea()
            if horizontalSizeClass == .regular { iPadSplitShell(tokens: tokens) } else { iPhoneCompactShell(tokens: tokens) }
            if let status = store.statusMessage, !status.isEmpty {
                VStack {
                    Button { store.statusMessage = nil } label: {
                        HStack(spacing: 8) {
                            SitaraOrbitalMark().frame(width: 14, height: 14).foregroundStyle(tokens.accent)
                            Text(status).font(.caption.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(2)
                        }
                        .padding(.horizontal, 16).padding(.vertical, 10)
                        .background(tokens.elevatedSurface.opacity(0.98), in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                        .shadow(color: .black.opacity(0.25), radius: 10, y: 4)
                    }
                    .buttonStyle(CarbonPressButtonStyle()).accessibilityLabel(status).padding(.top, 12)
                    Spacer()
                }
                .transition(.move(edge: .top).combined(with: .opacity)).zIndex(5)
            }
        }
        .environment(\.sitaraTokens, tokens).preferredColorScheme(preferredScheme)
        .sheet(isPresented: $showNowPlaying) { themed(NowPlayingSheet(), tokens: tokens) }
        .sheet(isPresented: $showPosterStudio) { themed(PosterStudioView(), tokens: tokens) }
        .sheet(isPresented: $showSignalPath) { themed(SignalPathSheet(), tokens: tokens) }
        .sheet(isPresented: $showTasteDna) { themed(TasteDnaSheet(), tokens: tokens) }
        .sheet(isPresented: $showCommandPalette) {
            themed(CommandPaletteSheet(selectedTab: $selectedTab, onOpenNowPlaying: { showNowPlaying = true },
                                       onOpenPoster: { showPosterStudio = true }, onOpenSignalPath: { showSignalPath = true },
                                       onOpenTasteDna: { showTasteDna = true }), tokens: tokens)
        }
        .onReceive(NotificationCenter.default.publisher(for: .sitaraToggleCommandPalette)) { _ in showCommandPalette.toggle() }
        .onReceive(NotificationCenter.default.publisher(for: .sitaraOpenNowPlaying)) { _ in showNowPlaying = true }
    }

    private func themed<V: View>(_ view: V, tokens: CarbonTokens) -> some View {
        view.environment(store).environment(\.sitaraTokens, tokens)
    }

    @ViewBuilder
    private func iPadSplitShell(tokens: CarbonTokens) -> some View {
        NavigationSplitView(columnVisibility: $columnVisibility) {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack(spacing: 10) {
                        SitaraOrbitalMark().frame(width: 24, height: 24).foregroundStyle(tokens.textPrimary)
                        Text("Sitara").font(.title3.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                        Spacer()
                        CarbonCircleIconButton(icon: "magnifyingglass", iconSize: 14, identifier: "sidebar-cmd-btn",
                                               accessibilityLabel: store.l("command_palette", en: "Command palette", bn: "কমান্ড প্যালেট"),
                                               tokens: tokens) { showCommandPalette = true }
                    }
                    VStack(spacing: 4) {
                        ForEach(SitaraTab.allCases) { tab in
                            let sel = selectedTab == tab
                            Button { selectedTab = tab } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: tab.systemImage).font(.system(size: 16, weight: .semibold)).frame(width: 22)
                                    Text(tab.localizedTitle(in: store)).font(.subheadline.weight(sel ? .bold : .medium))
                                    Spacer()
                                    if tab == .equalizer && (store.eqEnabled || store.pureBypass) {
                                        Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 7, height: 7)
                                    }
                                }
                                .foregroundStyle(sel ? tokens.onAccent : tokens.textPrimary)
                                .padding(.horizontal, 14).frame(minHeight: 44)
                                .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(sel ? tokens.accent : .clear))
                            }
                            .buttonStyle(CarbonPressButtonStyle())
                            .carbonAccessibility(id: tab.accessibilityIdentifier, label: tab.localizedTitle(in: store))
                        }
                    }
                    CarbonHairlineDivider(tokens: tokens)
                    VStack(alignment: .leading, spacing: 4) {
                        CarbonSectionHeader(title: store.l("studio_tools", en: "Studio tools", bn: "স্টুডিও টুলস"), compact: true, tokens: tokens).padding(.horizontal, 10)
                        sidebarRow("waveform.path.ecg", store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ"), tokens) { showSignalPath = true }
                        sidebarRow("square.and.arrow.up.on.square", store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও"), tokens) { showPosterStudio = true }
                        sidebarRow("sparkles", store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ"), tokens) { showTasteDna = true }
                    }
                    if !store.playlists.isEmpty {
                        CarbonHairlineDivider(tokens: tokens)
                        VStack(alignment: .leading, spacing: 4) {
                            CarbonSectionHeader(title: store.l("playlists", en: "Playlists", bn: "প্লেলিস্ট"), compact: true, tokens: tokens).padding(.horizontal, 10)
                            ForEach(store.playlists) { pl in
                                Button {
                                    selectedTab = .library; if let first = pl.tracks.first { store.playTrack(first, inQueue: pl.tracks) }
                                } label: {
                                    HStack {
                                        Image(systemName: "music.note").font(.caption).foregroundStyle(tokens.textSecondary)
                                        Text(pl.name).font(.subheadline).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                        Spacer()
                                        Text("\(pl.tracks.count)").font(.caption.monospacedDigit()).foregroundStyle(tokens.textMuted)
                                    }
                                    .padding(.horizontal, 10).frame(minHeight: 44)
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding(16)
            }
            .background(tokens.surface.opacity(tokens.material == .pureOled ? 1 : 0.88))
            .navigationSplitViewColumnWidth(min: 230, ideal: 264, max: 310)
        } detail: {
            ZStack(alignment: .bottom) {
                destinationView(bottomInset: store.currentTrack != nil ? 96 : 24).frame(maxWidth: .infinity, maxHeight: .infinity)
                if store.currentTrack != nil {
                    GlassMiniPlayerBar(tokens: tokens) { showNowPlaying = true }.padding(.horizontal, 20).padding(.bottom, 16)
                }
            }
        }
        .navigationSplitViewStyle(.balanced)
    }

    private func sidebarRow(_ icon: String, _ title: String, _ tokens: CarbonTokens, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 12) {
                Image(systemName: icon).font(.system(size: 15, weight: .semibold)).frame(width: 22).foregroundStyle(tokens.textSecondary)
                Text(title).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary); Spacer()
            }
            .padding(.horizontal, 14).frame(minHeight: 44)
        }
        .buttonStyle(.plain)
    }

    private func iPhoneCompactShell(tokens: CarbonTokens) -> some View {
        ZStack(alignment: .bottom) {
            destinationView(bottomInset: store.currentTrack != nil ? 152 : 92).frame(maxWidth: .infinity, maxHeight: .infinity)
            LinearGradient(colors: [tokens.background.opacity(0), tokens.background.opacity(0.92), tokens.background],
                           startPoint: .top, endPoint: .bottom)
                .frame(maxWidth: .infinity, maxHeight: store.currentTrack != nil ? 168 : 108)
                .ignoresSafeArea(edges: .bottom).allowsHitTesting(false)
            CompactFloatingDock(selectedTab: $selectedTab, tokens: tokens) { showNowPlaying = true }
                .padding(.horizontal, 12).padding(.bottom, 6)
        }
    }

    @ViewBuilder
    private func destinationView(bottomInset: CGFloat) -> some View {
        Group {
            switch selectedTab {
            case .home: HomeView(bottomInset: bottomInset) { showNowPlaying = true }
            case .search: SearchView(bottomInset: bottomInset)
            case .library: LibraryView(bottomInset: bottomInset)
            case .equalizer: EqualizerView(bottomInset: bottomInset)
            case .settings: SettingsView(bottomInset: bottomInset, onOpenPosterStudio: { showPosterStudio = true }, onOpenTasteDna: { showTasteDna = true })
            }
        }
        .transition(.opacity)
    }
}

/// Fused glass mini-player and compact bottom dock for iPhone.
private struct CompactFloatingDock: View {
    @Environment(SitaraStore.self) private var store
    @Binding var selectedTab: SitaraTab
    let tokens: CarbonTokens
    let onOpenNowPlaying: () -> Void

    var body: some View {
        VStack(spacing: 0) {
            if let track = store.currentTrack {
                let progress = store.durationSec > 0 ? min(1, max(0, store.positionSec / store.durationSec)) : 0
                HStack(spacing: 10) {
                    Button(action: onOpenNowPlaying) {
                        HStack(spacing: 10) {
                            TrackArtworkView(track: track, tokens: tokens, size: 40, cornerRadius: 8)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(track.title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                HStack(spacing: 6) {
                                    Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 6, height: 6)
                                    Text(track.artist).font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                                }
                            }
                            .frame(maxWidth: .infinity, alignment: .leading)
                        }
                        .frame(minHeight: 44).contentShape(Rectangle())
                    }
                    .buttonStyle(CarbonPressButtonStyle())
                    .carbonAccessibility(id: "mini-player-open", label: "\(store.l("open_now_playing", en: "Now playing", bn: "এখন চলছে")): \(track.title)")

                    dockBtn(store.isPlaying ? "pause.fill" : "play.fill", size: 17, bold: true, id: "mini-player-play",
                            label: store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান"),
                            color: tokens.textPrimary) { store.togglePlayPause() }
                    dockBtn("forward.fill", size: 15, bold: false, id: "mini-player-next",
                            label: store.l("action_next", en: "Next track", bn: "পরের গান"),
                            color: tokens.textSecondary) { store.nextTrack() }
                }
                .padding(.horizontal, 12).padding(.vertical, 6)

                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(tokens.hairline)
                        Rectangle().fill(store.pureBypass ? tokens.pureEmerald : tokens.accent).frame(width: geo.size.width * progress)
                    }
                }
                .frame(height: 1.5)
            }

            HStack(spacing: 2) {
                ForEach(SitaraTab.allCases) { tab in
                    let sel = selectedTab == tab
                    Button { selectedTab = tab } label: {
                        VStack(spacing: 3) {
                            Image(systemName: tab.systemImage).font(.system(size: 16, weight: sel ? .bold : .medium))
                            Text(tab.localizedCompactTitle(in: store)).font(.system(size: 10, weight: sel ? .bold : .medium))
                                .lineLimit(1).minimumScaleFactor(0.75)
                        }
                        .foregroundStyle(sel ? tokens.textPrimary : tokens.textSecondary)
                        .frame(maxWidth: .infinity, minHeight: 48)
                        .background(RoundedRectangle(cornerRadius: 14, style: .continuous)
                            .fill(sel ? tokens.textPrimary.opacity(tokens.isDark ? 0.11 : 0.08) : .clear))
                        .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .carbonAccessibility(id: tab.accessibilityIdentifier, label: tab.localizedTitle(in: store))
                }
            }
            .padding(.horizontal, 6).padding(.vertical, 4)
        }
        .background(RoundedRectangle(cornerRadius: 24, style: .continuous).fill(tokens.surface.opacity(tokens.material == .pureOled ? 1.0 : 0.97)))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
        .shadow(color: .black.opacity(tokens.isDark ? 0.45 : 0.12), radius: 18, y: 6)
    }

    private func dockBtn(_ icon: String, size: CGFloat, bold: Bool, id: String, label: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: size, weight: bold ? .bold : .semibold))
                .foregroundStyle(color).frame(width: 44, height: 44).contentShape(Rectangle())
        }
        .buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: id, label: label)
    }
}

/// Persistent floating glass mini-player bar for iPad split layout.
private struct GlassMiniPlayerBar: View {
    @Environment(SitaraStore.self) private var store
    let tokens: CarbonTokens
    let onOpen: () -> Void

    var body: some View {
        if let track = store.currentTrack {
            HStack(spacing: 14) {
                Button(action: onOpen) {
                    HStack(spacing: 12) {
                        TrackArtworkView(track: track, tokens: tokens, size: 46, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 2) {
                            Text(track.title).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                            Text("\(track.artist) · \(track.album)").font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                        }
                        Spacer(minLength: 8)
                    }
                    .frame(minHeight: 46).contentShape(Rectangle())
                }
                .buttonStyle(CarbonPressButtonStyle())
                .carbonAccessibility(id: "mini-player-open", label: "\(store.l("open_now_playing", en: "Now playing", bn: "এখন চলছে")): \(track.title)")

                CarbonSignalBadge(text: store.pureBypass ? "PURE" : "DSP", isPure: store.pureBypass, tokens: tokens)

                Button { store.previousTrack() } label: {
                    Image(systemName: "backward.fill").font(.system(size: 16, weight: .semibold)).foregroundStyle(tokens.textSecondary).frame(width: 44, height: 44)
                }
                .buttonStyle(CarbonPressButtonStyle()).accessibilityLabel(store.l("action_previous", en: "Previous track", bn: "আগের গান"))

                Button { store.togglePlayPause() } label: {
                    Image(systemName: store.isPlaying ? "pause.fill" : "play.fill").font(.system(size: 18, weight: .bold))
                        .foregroundStyle(tokens.onAccent).frame(width: 44, height: 44).background(tokens.accent, in: Circle())
                }
                .buttonStyle(CarbonPressButtonStyle())
                .carbonAccessibility(id: "mini-player-play",
                                     label: store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান"))

                Button { store.nextTrack() } label: {
                    Image(systemName: "forward.fill").font(.system(size: 16, weight: .semibold)).foregroundStyle(tokens.textSecondary).frame(width: 44, height: 44)
                }
                .buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "mini-player-next", label: store.l("action_next", en: "Next track", bn: "পরের গান"))
            }
            .padding(.horizontal, 14).padding(.vertical, 10)
            .background(RoundedRectangle(cornerRadius: 20, style: .continuous).fill(tokens.surface.opacity(tokens.material == .pureOled ? 1.0 : 0.96)))
            .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
            .shadow(color: .black.opacity(tokens.isDark ? 0.45 : 0.12), radius: 18, y: 6)
        }
    }
}

/// Spotlight-like command palette for iPad hardware keyboards and quick navigation.
private struct CommandPaletteSheet: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss

    @Binding var selectedTab: SitaraTab
    let onOpenNowPlaying, onOpenPoster, onOpenSignalPath, onOpenTasteDna: () -> Void
    @State private var query = ""

    var body: some View {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let matched = q.isEmpty ? Array(store.tracks.prefix(6))
            : store.tracks.filter { $0.title.localizedCaseInsensitiveContains(q) || $0.artist.localizedCaseInsensitiveContains(q) || $0.album.localizedCaseInsensitiveContains(q) }
        NavigationStack {
            List {
                Section(store.l("quick_actions", en: "Actions", bn: "দ্রুত কাজ")) {
                    cmdRow(store.isPlaying ? "pause.fill" : "play.fill", store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান")) { store.togglePlayPause(); dismiss() }
                    cmdRow("waveform.path.ecg", store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ")) { dismiss(); onOpenSignalPath() }
                    cmdRow("bolt.shield.fill", store.pureBypass ? store.l("disable_pure", en: "Disable Pure Direct", bn: "পিওর ডাইরেক্ট বন্ধ করুন") : store.l("enable_pure", en: "Enable Pure Direct", bn: "পিওর ডাইরেক্ট চালু করুন")) { store.togglePureBypass(); dismiss() }
                    cmdRow("square.and.arrow.up.on.square", store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও")) { dismiss(); onOpenPoster() }
                    cmdRow("sparkles", store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ")) { dismiss(); onOpenTasteDna() }
                    cmdRow("slider.vertical.3", store.l("nav_equalizer", en: "Equalizer", bn: "ইকুয়ালাইজার")) { selectedTab = .equalizer; dismiss() }
                }
                Section(store.l("tracks", en: "Tracks", bn: "গান")) {
                    ForEach(matched) { track in
                        Button { store.playTrack(track, inQueue: store.tracks); dismiss(); onOpenNowPlaying() } label: {
                            HStack(spacing: 12) {
                                TrackArtworkView(track: track, tokens: tokens, size: 40, cornerRadius: 8)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(track.title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                                    Text(track.artist).font(.caption).foregroundStyle(tokens.textSecondary)
                                }
                                Spacer()
                            }
                            .frame(minHeight: 44)
                        }
                    }
                }
            }
            .searchable(text: $query, prompt: store.l("cmd_placeholder", en: "Jump to track or studio action", bn: "গান বা স্টুডিও কাজ খুঁজুন"))
            .navigationTitle(store.l("command_palette", en: "Command palette", bn: "কমান্ড প্যালেট"))
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(store.l("close", en: "Close", bn: "বন্ধ করুন")) { dismiss() } } }
        }
    }

    private func cmdRow(_ icon: String, _ title: String, action: @escaping () -> Void) -> some View {
        Button(action: action) { Label(title, systemImage: icon).frame(minHeight: 44) }
    }
}

/// Renders bundled Asset Catalog covers (`cover_01`..`cover_10`) when available, or a Sitara palette gradient + mark.
struct TrackArtworkView: View {
    let coverAsset: String?; let artworkUrl: String?; let paletteColors: [Color]
    var size: CGFloat? = nil; var cornerRadius: CGFloat = 10

    init(coverAsset: String?, artworkUrl: String?, paletteColors: [Color], size: CGFloat? = nil, cornerRadius: CGFloat = 10) {
        self.coverAsset = coverAsset; self.artworkUrl = artworkUrl; self.paletteColors = paletteColors; self.size = size; self.cornerRadius = cornerRadius
    }
    init(track: SitaraTrack, tokens: CarbonTokens, size: CGFloat? = nil, cornerRadius: CGFloat = 10) {
        self.init(coverAsset: track.coverAsset, artworkUrl: track.artworkUrl,
                  paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background], size: size, cornerRadius: cornerRadius)
    }

    var body: some View {
        Group {
            if let asset = coverAsset, !asset.isEmpty, UIImage(named: asset) != nil { Image(asset).resizable().scaledToFill() }
            else if let raw = artworkUrl, raw.hasPrefix("http"), let url = URL(string: raw) {
                AsyncImage(url: url) { phase in if case .success(let image) = phase { image.resizable().scaledToFill() } else { fallbackPlaceholder } }
            } else { fallbackPlaceholder }
        }
        .frame(width: size, height: size).clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).stroke(.white.opacity(0.10), lineWidth: 0.75))
    }

    private var fallbackPlaceholder: some View {
        let colors = paletteColors.isEmpty ? [Color(white: 0.25), Color(white: 0.1)] : paletteColors
        return ZStack {
            LinearGradient(colors: colors, startPoint: .topLeading, endPoint: .bottomTrailing)
            SitaraOrbitalMark().frame(width: (size ?? 120) * 0.34, height: (size ?? 120) * 0.34)
                .foregroundStyle(Color(red: 0.96, green: 0.96, blue: 0.97).opacity(0.85))
        }
    }
}

/// Hairline-separated track row ensuring >= 44pt tap targets and sibling accessibility buttons.
struct SitaraTrackRow: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    let track: SitaraTrack; let isCurrent: Bool; let isLiked: Bool
    let onPlay: () -> Void; let onToggleLike: () -> Void; var onAddToPlaylist: (() -> Void)? = nil

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button(action: onPlay) {
                    HStack(spacing: 12) {
                        TrackArtworkView(track: track, tokens: tokens, size: 46, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(track.title).font(.subheadline.weight(isCurrent ? .bold : .semibold))
                                .foregroundStyle(isCurrent ? tokens.signalGold : tokens.textPrimary).lineLimit(1)
                            Text("\(track.artist) · \(track.album)").font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        Text(store.formattedClock(track.durationSec)).font(.caption.monospacedDigit())
                            .foregroundStyle(isCurrent ? tokens.signalGold : tokens.textMuted)
                    }
                    .padding(.vertical, 6).frame(minHeight: 54).contentShape(Rectangle())
                }
                .buttonStyle(CarbonPressButtonStyle())
                .carbonAccessibility(id: "track-row-\(track.id)", label: "\(track.title), \(track.artist)")

                Button(action: onToggleLike) {
                    Image(systemName: isLiked ? "heart.fill" : "heart").font(.system(size: 16, weight: .medium))
                        .foregroundStyle(isLiked ? tokens.signalGold : tokens.textSecondary).frame(width: 44, height: 44).contentShape(Rectangle())
                }
                .buttonStyle(CarbonPressButtonStyle())
                .carbonAccessibility(id: "track-like-\(track.id)",
                                     label: isLiked ? store.l("action_unlike", en: "Unlike", bn: "পছন্দ সরান") : store.l("action_like", en: "Like", bn: "পছন্দ করুন"))

                if let onAddToPlaylist {
                    Button(action: onAddToPlaylist) {
                        Image(systemName: "text.badge.plus").font(.system(size: 15, weight: .medium))
                            .foregroundStyle(tokens.textSecondary).frame(width: 44, height: 44).contentShape(Rectangle())
                    }
                    .buttonStyle(CarbonPressButtonStyle())
                    .accessibilityLabel(store.l("add_to_playlist", en: "Add to playlist", bn: "প্লেলিস্টে যোগ করুন"))
                }
            }
            .padding(.horizontal, 8)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(isCurrent ? tokens.elevatedSurface.opacity(0.65) : .clear))
            if !isCurrent { CarbonHairlineDivider(tokens: tokens).padding(.leading, 66) }
        }
    }
}
