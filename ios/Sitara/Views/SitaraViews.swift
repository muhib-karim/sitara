import SwiftUI
import UIKit
import UniformTypeIdentifiers

enum SitaraTab: String, CaseIterable, Identifiable {
    case home, search, library, equalizer, settings
    private static let specs: [Self: (icon: String, full: String, short: String)] = [
        .home: ("house.fill", "nav_home", "nav_home_short"), .search: ("magnifyingglass", "nav_search", "nav_search_short"),
        .library: ("music.note.list", "nav_library", "nav_library_short"), .equalizer: ("slider.vertical.3", "nav_equalizer", "nav_eq_short"), .settings: ("gearshape.fill", "nav_settings", "nav_settings_short"),
    ]
    var id: String { rawValue }; var accessibilityIdentifier: String { "nav-\(rawValue)" }; var systemImage: String { Self.specs[self]!.icon }
    @MainActor func localizedTitle(in s: SitaraStore) -> String { s.t(Self.specs[self]!.full) }; @MainActor func localizedCompactTitle(in s: SitaraStore) -> String { s.t(Self.specs[self]!.short) }
}
private struct SitaraIconBtn: View {
    let icon: String; let size: CGFloat; let box: CGFloat; let bold: Bool; let tint: Color; let id: String?; let label: String; let action: () -> Void
    init(_ icon: String, size: CGFloat = 16, box: CGFloat = 44, bold: Bool = false, tint: Color, id: String? = nil, label: String, action: @escaping () -> Void) {
        self.icon = icon; self.size = size; self.box = box; self.bold = bold; self.tint = tint; self.id = id; self.label = label; self.action = action
    }
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: size, weight: bold ? .bold : .semibold)).foregroundStyle(tint).frame(width: box, height: box).contentShape(Rectangle())
        }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: id, label: label)
    }
}
private struct SitaraPlayCircleBtn: View {
    let playing: Bool; let iconSize: CGFloat; let box: CGFloat; let id: String; let tokens: CarbonTokens; let store: SitaraStore
    var body: some View {
        Button { store.togglePlayPause() } label: {
            Image(systemName: playing ? "pause.fill" : "play.fill").font(.system(size: iconSize, weight: .bold)).foregroundStyle(tokens.onAccent).frame(width: box, height: box).background(tokens.accent, in: Circle())
        }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: id, label: store.t(playing ? "action_pause" : "action_play"))
    }
}
private struct SitaraModalShell<Content: View>: View {
    let title: String; let dismissLabel: String; let cancel: Bool; let tokens: CarbonTokens; let dismiss: DismissAction; @ViewBuilder let content: () -> Content
    var body: some View {
        NavigationStack {
            ScrollView { content().padding(20) }.background(tokens.background.ignoresSafeArea()).navigationTitle(title).navigationBarTitleDisplayMode(.inline)
                .toolbar { ToolbarItem(placement: cancel ? .cancellationAction : .confirmationAction) { Button(dismissLabel) { dismiss() } } }
        }
    }
}
private struct SitaraSectionBox<Content: View>: View {
    let title: String; var trailing: String? = nil; var compact: Bool = false; var spacing: CGFloat = 10; var divide: Bool = false; let tokens: CarbonTokens
    @ViewBuilder let content: () -> Content
    var body: some View {
        if divide { CarbonHairlineDivider(tokens: tokens) }
        VStack(alignment: .leading, spacing: spacing) {
            CarbonSectionHeader(title: title, trailing: trailing, compact: compact, tokens: tokens)
            content()
        }.frame(maxWidth: .infinity, alignment: .leading)
    }
}
private struct SitaraHRail<Content: View>: View {
    var spacing: CGFloat = 8; @ViewBuilder let content: () -> Content
    var body: some View { ScrollView(.horizontal, showsIndicators: false) { HStack(spacing: spacing) { content() } } }
}
private struct SitaraTabScroll<Content: View>: View {
    var bottomInset: CGFloat = 96; var spacing: CGFloat = 18; @ViewBuilder let content: () -> Content
    var body: some View { ScrollView { VStack(alignment: .leading, spacing: spacing) { content() }.padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset) }.scrollIndicators(.hidden) }
}
private struct SitaraKvRow: View {
    let left: String; let right: String; let lColor: Color; let rColor: Color; let lFont: Font; let rFont: Font
    init(_ left: String, _ right: String, lColor: Color, rColor: Color, lFont: Font = .caption, rFont: Font = .caption) { self.left = left; self.right = right; self.lColor = lColor; self.rColor = rColor; self.lFont = lFont; self.rFont = rFont }
    var body: some View {
        HStack {
            Text(left).font(lFont).foregroundStyle(lColor)
            Spacer()
            Text(right).font(rFont).foregroundStyle(rColor)
        }
    }
}
private struct SitaraTrackList: View {
    @Environment(SitaraStore.self) private var store; let list: [SitaraTrack]; var queueSource: [SitaraTrack]? = nil; var allowPlaylistAdd = false
    var body: some View {
        LazyVStack(spacing: 0) {
            ForEach(list) { track in
                SitaraTrackRow(track: track, isCurrent: store.currentTrack?.id == track.id, isLiked: store.isLiked(track), onPlay: { store.playTrack(track, inQueue: queueSource ?? list) }, onToggleLike: { store.toggleLike(track) },
                               onAddToPlaylist: allowPlaylistAdd ? { if let t = store.playlists.first { store.addTrack(track, toPlaylist: t.id) } else { store.createPlaylist(name: store.t("favorites_mix"), initialTrack: track) } } : nil)
            }
        }
    }
}
struct SitaraRootView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.horizontalSizeClass) private var hSize
    @Environment(\.colorScheme) private var sysScheme
    @Environment(\.accessibilityReduceMotion) private var redMotion
    @State private var selectedTab: SitaraTab = .home
    @State private var showNowPlaying = false
    @State private var showCmd = false
    @State private var showPoster = false
    @State private var showSig = false
    @State private var showDna = false
    @State private var colVis: NavigationSplitViewVisibility = .all
    private var resolvedTokens: CarbonTokens { CarbonTokens.resolve(themeMode: store.themeMode, material: store.material, palette: store.palette, systemScheme: sysScheme) }
    private var preferredScheme: ColorScheme? { store.themeMode == .system ? nil : (store.themeMode == .dark ? .dark : .light) }
    var body: some View {
        let tokens = resolvedTokens
        ZStack {
            AtmosphericBackdropView(tokens: tokens, energy: Double(store.telemetry.rms), reduceMotion: redMotion, isStatic: !store.isPlaying).ignoresSafeArea()
            if hSize == .regular { iPadSplitShell(tokens: tokens) } else { iPhoneCompactShell(tokens: tokens) }
            if let status = store.statusMessage, !status.isEmpty {
                VStack {
                    Button { store.statusMessage = nil } label: {
                        HStack(spacing: 8) {
                            SitaraOrbitalMark().frame(width: 14, height: 14).foregroundStyle(tokens.accent)
                            Text(status).font(.caption.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(2)
                        }.padding(.horizontal, 16).padding(.vertical, 10).carbonCard(tokens.elevatedSurface.opacity(0.98), stroke: tokens.hairline, radius: 999).shadow(color: .black.opacity(0.25), radius: 10, y: 4)
                    }.buttonStyle(CarbonPressButtonStyle()).accessibilityLabel(status).padding(.top, 12)
                    Spacer()
                }.transition(.move(edge: .top).combined(with: .opacity)).zIndex(5)
            }
        }
        .environment(\.sitaraTokens, tokens).preferredColorScheme(preferredScheme)
        .sheet(isPresented: $showNowPlaying) { themed(NowPlayingSheet(), tokens) }.sheet(isPresented: $showPoster) { themed(PosterStudioView(), tokens) }
        .sheet(isPresented: $showSig) { themed(SignalPathSheet(), tokens) }.sheet(isPresented: $showDna) { themed(TasteDnaSheet(), tokens) }
        .sheet(isPresented: $showCmd) { themed(CommandPaletteSheet(selectedTab: $selectedTab, onOpenNowPlaying: { showNowPlaying = true }, onOpenPoster: { showPoster = true }, onOpenSignalPath: { showSig = true }, onOpenTasteDna: { showDna = true }), tokens) }
        .onReceive(NotificationCenter.default.publisher(for: .sitaraToggleCommandPalette)) { _ in showCmd.toggle() }
        .onReceive(NotificationCenter.default.publisher(for: .sitaraOpenNowPlaying)) { _ in showNowPlaying = true }
    }
    private func themed<V: View>(_ v: V, _ t: CarbonTokens) -> some View { v.environment(store).environment(\.sitaraTokens, t) }
    @ViewBuilder private func iPadSplitShell(tokens: CarbonTokens) -> some View {
        NavigationSplitView(columnVisibility: $colVis) {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    HStack(spacing: 10) {
                        SitaraOrbitalMark().frame(width: 24, height: 24).foregroundStyle(tokens.textPrimary)
                        Text("Sitara").font(.title3.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                        Spacer()
                        CarbonCircleIconButton(icon: "magnifyingglass", iconSize: 14, identifier: "sidebar-cmd-btn", accessibilityLabel: store.t("command_palette"), tokens: tokens) { showCmd = true }
                    }
                    VStack(spacing: 4) {
                        ForEach(SitaraTab.allCases) { tab in
                            let sel = selectedTab == tab
                            Button { selectedTab = tab } label: {
                                HStack(spacing: 12) {
                                    Image(systemName: tab.systemImage).font(.system(size: 16, weight: .semibold)).frame(width: 22)
                                    Text(tab.localizedTitle(in: store)).font(.subheadline.weight(sel ? .bold : .medium))
                                    Spacer()
                                    if tab == .equalizer && (store.eqEnabled || store.pureBypass) { Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 7, height: 7) }
                                }.foregroundStyle(sel ? tokens.onAccent : tokens.textPrimary).padding(.horizontal, 14).frame(minHeight: 44).background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(sel ? tokens.accent : .clear))
                            }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: tab.accessibilityIdentifier, label: tab.localizedTitle(in: store))
                        }
                    }
                    SitaraSectionBox(title: store.t("studio_tools"), compact: true, spacing: 4, divide: true, tokens: tokens) {
                        ForEach([("waveform.path.ecg", store.t("signal_path"), { showSig = true }), ("square.and.arrow.up.on.square", store.t("poster_studio"), { showPoster = true }), ("sparkles", store.t("taste_dna"), { showDna = true })], id: \.0) { item in
                            Button(action: item.2) { Label(item.1, systemImage: item.0).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary).frame(maxWidth: .infinity, minHeight: 44, alignment: .leading).padding(.horizontal, 14) }.buttonStyle(.plain)
                        }
                    }
                    if !store.playlists.isEmpty {
                        SitaraSectionBox(title: store.t("playlists"), compact: true, spacing: 4, divide: true, tokens: tokens) {
                            ForEach(store.playlists) { pl in
                                Button { selectedTab = .library; if let f = pl.tracks.first { store.playTrack(f, inQueue: pl.tracks) } } label: {
                                    HStack {
                                        Image(systemName: "music.note").font(.caption).foregroundStyle(tokens.textSecondary)
                                        Text(pl.name).font(.subheadline).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                        Spacer()
                                        Text("\(pl.tracks.count)").font(.caption.monospacedDigit()).foregroundStyle(tokens.textMuted)
                                    }.padding(.horizontal, 10).frame(minHeight: 44)
                                }.buttonStyle(.plain)
                            }
                        }
                    }
                }.padding(16)
            }.background(tokens.surface.opacity(tokens.material == .pureOled ? 1 : 0.88)).navigationSplitViewColumnWidth(min: 230, ideal: 264, max: 310)
        } detail: {
            ZStack(alignment: .bottom) {
                destinationView(bottomInset: store.currentTrack != nil ? 96 : 24).frame(maxWidth: .infinity, maxHeight: .infinity)
                if store.currentTrack != nil { GlassMiniPlayerBar(tokens: tokens) { showNowPlaying = true }.padding(.horizontal, 20).padding(.bottom, 16) }
            }
        }.navigationSplitViewStyle(.balanced)
    }
    private func iPhoneCompactShell(tokens: CarbonTokens) -> some View {
        ZStack(alignment: .bottom) {
            destinationView(bottomInset: store.currentTrack != nil ? 152 : 92).frame(maxWidth: .infinity, maxHeight: .infinity)
            LinearGradient(colors: [tokens.background.opacity(0), tokens.background.opacity(0.92), tokens.background], startPoint: .top, endPoint: .bottom).frame(maxWidth: .infinity, maxHeight: store.currentTrack != nil ? 168 : 108).ignoresSafeArea(edges: .bottom).allowsHitTesting(false)
            CompactFloatingDock(selectedTab: $selectedTab, tokens: tokens) { showNowPlaying = true }.padding(.horizontal, 12).padding(.bottom, 6)
        }
    }
    @ViewBuilder private func destinationView(bottomInset: CGFloat) -> some View {
        Group {
            switch selectedTab {
            case .home: HomeView(bottomInset: bottomInset) { showNowPlaying = true }
            case .search: SearchView(bottomInset: bottomInset)
            case .library: LibraryView(bottomInset: bottomInset)
            case .equalizer: EqualizerView(bottomInset: bottomInset)
            case .settings: SettingsView(bottomInset: bottomInset, onOpenPosterStudio: { showPoster = true }, onOpenTasteDna: { showDna = true })
            }
        }.transition(.opacity)
    }
}
private struct CompactFloatingDock: View {
    @Environment(SitaraStore.self) private var store; @Binding var selectedTab: SitaraTab; let tokens: CarbonTokens; let onOpenNowPlaying: () -> Void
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
                            }.frame(maxWidth: .infinity, alignment: .leading)
                        }.frame(minHeight: 44).contentShape(Rectangle())
                    }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "mini-player-open", label: "\(store.t("open_now_playing")): \(track.title)")
                    SitaraIconBtn(store.isPlaying ? "pause.fill" : "play.fill", size: 17, bold: true, tint: tokens.textPrimary, id: "mini-player-play", label: store.t(store.isPlaying ? "action_pause" : "action_play")) { store.togglePlayPause() }
                    SitaraIconBtn("forward.fill", size: 15, tint: tokens.textSecondary, id: "mini-player-next", label: store.t("action_next")) { store.nextTrack() }
                }.padding(.horizontal, 12).padding(.vertical, 6)
                GeometryReader { geo in
                    ZStack(alignment: .leading) {
                        Rectangle().fill(tokens.hairline)
                        Rectangle().fill(store.pureBypass ? tokens.pureEmerald : tokens.accent).frame(width: geo.size.width * progress)
                    }
                }.frame(height: 1.5)
            }
            HStack(spacing: 2) {
                ForEach(SitaraTab.allCases) { tab in
                    let sel = selectedTab == tab
                    Button { selectedTab = tab } label: {
                        VStack(spacing: 3) {
                            Image(systemName: tab.systemImage).font(.system(size: 16, weight: sel ? .bold : .medium))
                            Text(tab.localizedCompactTitle(in: store)).font(.system(size: 10, weight: sel ? .bold : .medium)).lineLimit(1).minimumScaleFactor(0.75)
                        }.foregroundStyle(sel ? tokens.textPrimary : tokens.textSecondary).frame(maxWidth: .infinity, minHeight: 48).background(RoundedRectangle(cornerRadius: 14, style: .continuous).fill(sel ? tokens.textPrimary.opacity(tokens.isDark ? 0.11 : 0.08) : .clear)).contentShape(Rectangle())
                    }.buttonStyle(.plain).carbonAccessibility(id: tab.accessibilityIdentifier, label: tab.localizedTitle(in: store))
                }
            }.padding(.horizontal, 6).padding(.vertical, 4)
        }.carbonCard(tokens.surface.opacity(tokens.material == .pureOled ? 1.0 : 0.97), stroke: tokens.hairline, radius: 24).shadow(color: .black.opacity(tokens.isDark ? 0.45 : 0.12), radius: 18, y: 6)
    }
}
private struct GlassMiniPlayerBar: View {
    @Environment(SitaraStore.self) private var store; let tokens: CarbonTokens; let onOpen: () -> Void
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
                    }.frame(minHeight: 46).contentShape(Rectangle())
                }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "mini-player-open", label: "\(store.t("open_now_playing")): \(track.title)")
                CarbonSignalBadge(text: store.pureBypass ? "PURE" : "DSP", isPure: store.pureBypass, tokens: tokens)
                SitaraIconBtn("backward.fill", tint: tokens.textSecondary, label: store.t("action_previous")) { store.previousTrack() }
                SitaraPlayCircleBtn(playing: store.isPlaying, iconSize: 18, box: 44, id: "mini-player-play", tokens: tokens, store: store)
                SitaraIconBtn("forward.fill", tint: tokens.textSecondary, id: "mini-player-next", label: store.t("action_next")) { store.nextTrack() }
            }.padding(.horizontal, 14).padding(.vertical, 10).carbonCard(tokens.surface.opacity(tokens.material == .pureOled ? 1.0 : 0.96), stroke: tokens.hairline, radius: 20).shadow(color: .black.opacity(tokens.isDark ? 0.45 : 0.12), radius: 18, y: 6)
        }
    }
}
private struct CommandPaletteSheet: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens; @Environment(\.dismiss) private var dismiss
    @Binding var selectedTab: SitaraTab; let onOpenNowPlaying: () -> Void; let onOpenPoster: () -> Void; let onOpenSignalPath: () -> Void; let onOpenTasteDna: () -> Void
    @State private var query = ""
    var body: some View {
        let q = query.trimmingCharacters(in: .whitespacesAndNewlines)
        let matched = q.isEmpty ? Array(store.tracks.prefix(6)) : store.tracks.filter { $0.title.localizedCaseInsensitiveContains(q) || $0.artist.localizedCaseInsensitiveContains(q) || $0.album.localizedCaseInsensitiveContains(q) }
        NavigationStack {
            List {
                Section(store.t("quick_actions")) {
                    cmdRow(store.isPlaying ? "pause.fill" : "play.fill", store.t(store.isPlaying ? "action_pause" : "action_play")) { store.togglePlayPause(); dismiss() }
                    cmdRow("waveform.path.ecg", store.t("signal_path")) { dismiss(); onOpenSignalPath() }
                    cmdRow("bolt.shield.fill", store.t(store.pureBypass ? "disable_pure" : "enable_pure")) { store.togglePureBypass(); dismiss() }
                    cmdRow("square.and.arrow.up.on.square", store.t("poster_studio")) { dismiss(); onOpenPoster() }
                    cmdRow("sparkles", store.t("taste_dna")) { dismiss(); onOpenTasteDna() }
                    cmdRow("slider.vertical.3", store.t("nav_equalizer")) { selectedTab = .equalizer; dismiss() }
                }
                Section(store.t("tracks")) {
                    ForEach(matched) { track in
                        Button { store.playTrack(track, inQueue: store.tracks); dismiss(); onOpenNowPlaying() } label: {
                            HStack(spacing: 12) {
                                TrackArtworkView(track: track, tokens: tokens, size: 40, cornerRadius: 8)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(track.title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                                    Text(track.artist).font(.caption).foregroundStyle(tokens.textSecondary)
                                }
                                Spacer()
                            }.frame(minHeight: 44)
                        }
                    }
                }
            }.searchable(text: $query, prompt: store.t("cmd_placeholder")).navigationTitle(store.t("command_palette")).toolbar { ToolbarItem(placement: .cancellationAction) { Button(store.t("close")) { dismiss() } } }
        }
    }
    private func cmdRow(_ icon: String, _ title: String, action: @escaping () -> Void) -> some View { Button(action: action) { Label(title, systemImage: icon).frame(minHeight: 44) } }
}
struct TrackArtworkView: View {
    let coverAsset: String?; let artworkUrl: String?; let paletteColors: [Color]; var size: CGFloat? = nil; var cornerRadius: CGFloat = 10
    init(coverAsset: String?, artworkUrl: String?, paletteColors: [Color], size: CGFloat? = nil, cornerRadius: CGFloat = 10) { self.coverAsset = coverAsset; self.artworkUrl = artworkUrl; self.paletteColors = paletteColors; self.size = size; self.cornerRadius = cornerRadius }
    init(track: SitaraTrack, tokens: CarbonTokens, size: CGFloat? = nil, cornerRadius: CGFloat = 10) { self.init(coverAsset: track.coverAsset, artworkUrl: track.artworkUrl, paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background], size: size, cornerRadius: cornerRadius) }
    var body: some View {
        Group {
            if let a = coverAsset, !a.isEmpty, UIImage(named: a) != nil { Image(a).resizable().scaledToFill() }
            else if let raw = artworkUrl, raw.hasPrefix("http"), let url = URL(string: raw) { AsyncImage(url: url) { if case .success(let img) = $0 { img.resizable().scaledToFill() } else { fallbackPlaceholder } } }
            else { fallbackPlaceholder }
        }.frame(width: size, height: size).clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous)).overlay(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous).stroke(.white.opacity(0.10), lineWidth: 0.75))
    }
    private var fallbackPlaceholder: some View {
        ZStack {
            LinearGradient(colors: paletteColors.isEmpty ? [Color(white: 0.25), Color(white: 0.1)] : paletteColors, startPoint: .topLeading, endPoint: .bottomTrailing)
            SitaraOrbitalMark().frame(width: (size ?? 120) * 0.34, height: (size ?? 120) * 0.34).foregroundStyle(Color(red: 0.96, green: 0.96, blue: 0.97).opacity(0.85))
        }
    }
}
struct SitaraTrackRow: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    let track: SitaraTrack; let isCurrent: Bool; let isLiked: Bool; let onPlay: () -> Void; let onToggleLike: () -> Void; var onAddToPlaylist: (() -> Void)? = nil
    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 12) {
                Button(action: onPlay) {
                    HStack(spacing: 12) {
                        TrackArtworkView(track: track, tokens: tokens, size: 46, cornerRadius: 10)
                        VStack(alignment: .leading, spacing: 3) {
                            Text(track.title).font(.subheadline.weight(isCurrent ? .bold : .semibold)).foregroundStyle(isCurrent ? tokens.signalGold : tokens.textPrimary).lineLimit(1)
                            Text("\(track.artist) · \(track.album)").font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                        }.frame(maxWidth: .infinity, alignment: .leading)
                        Text(store.formattedClock(track.durationSec)).font(.caption.monospacedDigit()).foregroundStyle(isCurrent ? tokens.signalGold : tokens.textMuted)
                    }.padding(.vertical, 6).frame(minHeight: 54).contentShape(Rectangle())
                }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "track-row-\(track.id)", label: "\(track.title), \(track.artist)")
                SitaraIconBtn(isLiked ? "heart.fill" : "heart", tint: isLiked ? tokens.signalGold : tokens.textSecondary, id: "track-like-\(track.id)", label: store.t(isLiked ? "action_unlike" : "action_like"), action: onToggleLike)
                if let onAddToPlaylist { SitaraIconBtn("text.badge.plus", size: 15, tint: tokens.textSecondary, label: store.t("add_to_playlist"), action: onAddToPlaylist) }
            }.padding(.horizontal, 8).background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(isCurrent ? tokens.elevatedSurface.opacity(0.65) : .clear))
            if !isCurrent { CarbonHairlineDivider(tokens: tokens).padding(.leading, 66) }
        }
    }
}
struct HomeView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    var bottomInset: CGFloat = 96; let onOpenNowPlaying: () -> Void
    var body: some View {
        SitaraTabScroll(bottomInset: bottomInset, spacing: 24) {
            HStack(spacing: 12) {
                SitaraOrbitalMark().frame(width: 24, height: 24).foregroundStyle(tokens.textPrimary)
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.t("nav_home")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                    Text(store.t(store.isOfflineMode ? "offline_studio_badge" : "studio_ready_badge")).font(.caption).foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                CarbonSignalBadge(text: "\(max(8, store.telemetry.sampleRateHz / 1_000)) kHz · \(store.pureBypass ? "PURE" : "DSP")", isPure: store.pureBypass, bordered: true, tokens: tokens)
            }
            if let f = store.currentTrack ?? store.tracks.first { heroSessionCard(f) }
                SitaraSectionBox(title: store.t("editorial_albums"), trailing: "\(store.tracks.count)", spacing: 12, tokens: tokens) {
                SitaraHRail(spacing: 14) {
                    ForEach(store.tracks) { t in
                        Button { store.playTrack(t, inQueue: store.tracks) } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                TrackArtworkView(track: t, tokens: tokens, size: 138, cornerRadius: 14)
                                Text(t.album).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                Text(t.artist).font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                            }.frame(width: 138, alignment: .leading)
                        }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "album-card-\(t.id)", label: "\(t.album), \(t.artist)")
                    }
                }
            }
            SitaraSectionBox(title: store.t("quick_picks"), spacing: 8, divide: true, tokens: tokens) { SitaraTrackList(list: store.tracks, queueSource: store.tracks) }
            if !store.chartTracks.isEmpty { SitaraSectionBox(title: store.t("charts_heading"), spacing: 8, divide: true, tokens: tokens) { SitaraTrackList(list: store.chartTracks, queueSource: store.chartTracks) } }
        }
    }
    private func heroSessionCard(_ track: SitaraTrack) -> some View {
        ZStack(alignment: .bottomLeading) {
            TrackArtworkView(track: track, tokens: tokens, cornerRadius: 20).frame(maxWidth: .infinity).frame(height: 220).clipped()
                .overlay(LinearGradient(colors: [.black.opacity(0.22), .black.opacity(0.68), .black.opacity(0.90)], startPoint: .top, endPoint: .bottom).clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous)))
            VStack(alignment: .leading, spacing: 8) {
                Text(store.t("featured_session")).font(.caption.monospaced().weight(.semibold)).foregroundStyle(Color(red: 0.96, green: 0.72, blue: 0.25))
                Text(track.title).font(.title2.weight(.heavy)).foregroundStyle(.white).lineLimit(2)
                Text("\(track.artist) · \(track.album)").font(.subheadline).foregroundStyle(.white.opacity(0.84)).lineLimit(1)
                HStack(spacing: 10) {
                    Button { store.playTrack(track, inQueue: store.tracks); onOpenNowPlaying() } label: {
                        Label(store.t("play_session"), systemImage: "play.fill").font(.subheadline.weight(.bold)).foregroundStyle(Color(red: 0.03, green: 0.03, blue: 0.04)).padding(.horizontal, 18).frame(minHeight: 44).background(Color(red: 0.96, green: 0.96, blue: 0.97), in: Capsule())
                    }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "home-play-featured", label: store.t("play_session"))
                    Text(store.formattedClock(track.durationSec)).font(.caption.monospacedDigit().weight(.semibold)).foregroundStyle(.white.opacity(0.9)).padding(.horizontal, 12).frame(minHeight: 44).background(.white.opacity(0.14), in: Capsule())
                }.padding(.top, 4)
            }.padding(20)
        }.clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous)).overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }
}
struct SearchView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    var bottomInset: CGFloat = 96; @State private var queryDraft = ""
    var body: some View {
        let trimmed = queryDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        let displayed = trimmed.isEmpty ? store.tracks : store.searchResults
        SitaraTabScroll(bottomInset: bottomInset) {
            Text(store.t("nav_search")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass").font(.system(size: 16, weight: .semibold)).foregroundStyle(tokens.textSecondary)
                TextField(store.t("search_placeholder"), text: $queryDraft).font(.subheadline).foregroundStyle(tokens.textPrimary).textInputAutocapitalization(.never).autocorrectionDisabled().submitLabel(.search).accessibilityIdentifier("search-field")
                    .onChange(of: queryDraft) { _, val in store.searchQuery = val; store.performSearch(val) }.onSubmit { store.performSearch(queryDraft) }
                if !queryDraft.isEmpty { Button { queryDraft = ""; store.searchQuery = ""; store.performSearch("") } label: { Image(systemName: "xmark.circle.fill").font(.system(size: 16)).foregroundStyle(tokens.textMuted).frame(width: 44, height: 44) }.buttonStyle(.plain).carbonAccessibility(id: "search-clear-btn", label: store.t("clear")) }
            }.padding(.horizontal, 14).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)
            if trimmed.isEmpty && !store.recentSearches.isEmpty {
                CarbonSectionHeader(title: store.t("recent_searches"), compact: true, tokens: tokens)
                SitaraHRail { ForEach(store.recentSearches, id: \.self) { r in CarbonActionChip(title: r, tokens: tokens) { queryDraft = r; store.searchQuery = r; store.performSearch(r) } } }
            }
            CarbonSectionHeader(title: store.t(trimmed.isEmpty ? "indexed_catalogue" : "search_results"), trailing: "\(displayed.count)", tokens: tokens)
            if displayed.isEmpty {
                VStack(spacing: 8) {
                    Image(systemName: "waveform.magnifyingglass").font(.title2).foregroundStyle(tokens.textMuted)
                    Text(store.t("search_empty")).font(.subheadline).foregroundStyle(tokens.textSecondary)
                }.frame(maxWidth: .infinity).padding(.vertical, 36).carbonSurface(tokens, radius: 16)
            } else { SitaraTrackList(list: displayed, queueSource: displayed) }
        }.onAppear { queryDraft = store.searchQuery }
    }
}
enum LibraryFilterTab: String, CaseIterable, Identifiable {
    case all, liked, local, playlists; var id: String { rawValue }
    private static let keys: [Self: String] = [.all: "lib_all", .liked: "lib_liked", .local: "lib_local", .playlists: "lib_playlists"]
    @MainActor func title(in s: SitaraStore) -> String { s.t(Self.keys[self]!) }
}
struct LibraryView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    var bottomInset: CGFloat = 96; @State private var selectedFilter: LibraryFilterTab = .all; @State private var showImporter = false; @State private var showNewPl = false; @State private var newPlName = ""; @State private var selectedPlId: String?
    private var types: [UTType] { [.audio, .mp3, .mpeg4Audio, .wav, .aiff] + ["flac", "ogg", "opus", "m4a", "lrc", "ttml"].compactMap { UTType(filenameExtension: $0) } }
    var body: some View {
        SitaraTabScroll(bottomInset: bottomInset) {
            HStack {
                Text(store.t("nav_library")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                Spacer()
                CarbonPillButton(title: store.t("import_audio"), icon: "plus.circle.fill", identifier: "library-import-btn", accessibilityLabel: store.t("import_audio_full"), tokens: tokens) { showImporter = true }
            }
            SitaraHRail { ForEach(LibraryFilterTab.allCases) { tab in CarbonActionChip(title: tab.title(in: store), isSelected: selectedFilter == tab, identifier: "library-tab-\(tab.rawValue)", tokens: tokens) { selectedFilter = tab } } }
            if selectedFilter == .playlists { playlistsSection } else { trackListSection }
        }
        .fileImporter(isPresented: $showImporter, allowedContentTypes: types, allowsMultipleSelection: true) { if case .success(let urls) = $0 { store.importLocalAudioFiles(urls: urls) } }
        .alert(store.t("new_playlist"), isPresented: $showNewPl) {
            TextField(store.t("playlist_name"), text: $newPlName)
            Button(store.t("create")) { let c = newPlName.trimmingCharacters(in: .whitespacesAndNewlines); if !c.isEmpty { store.createPlaylist(name: c, initialTrack: store.currentTrack) }; newPlName = "" }
            Button(store.t("cancel"), role: .cancel) { newPlName = "" }
        }
    }
    @ViewBuilder private var trackListSection: some View {
        let list: [SitaraTrack] = selectedFilter == .liked ? store.tracks.filter { store.isLiked($0) } : (selectedFilter == .local ? store.tracks.filter(\.isLocal) : store.tracks)
        if list.isEmpty { emptyHint(store.t(selectedFilter == .liked ? "empty_liked" : "empty_local")) } else { SitaraTrackList(list: list, queueSource: list, allowPlaylistAdd: true) }
    }
    private var playlistsSection: some View {
        let active = store.playlists.first { $0.id == selectedPlId } ?? store.playlists.first; let tracks = active?.tracks ?? []
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                SitaraHRail { ForEach(store.playlists) { pl in CarbonActionChip(title: "\(pl.name) (\(pl.tracks.count))", isSelected: active?.id == pl.id, tokens: tokens) { selectedPlId = pl.id } } }
                CarbonCircleIconButton(icon: "plus", identifier: "library-new-playlist-btn", accessibilityLabel: store.t("new_playlist"), tokens: tokens) { showNewPl = true }
            }
            if tracks.isEmpty { emptyHint(store.t("empty_playlists")) } else { SitaraTrackList(list: tracks, queueSource: tracks) }
        }
    }
    private func emptyHint(_ text: String) -> some View { Text(text).font(.subheadline).foregroundStyle(tokens.textSecondary).multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(28).carbonSurface(tokens, radius: 16) }
}
struct EqualizerView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    var bottomInset: CGFloat = 96; private let labels = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"]
    var body: some View {
        SitaraTabScroll(bottomInset: bottomInset, spacing: 16) {
            HStack(spacing: 10) {
                VStack(alignment: .leading, spacing: 2) {
                    Text(store.t("nav_equalizer")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                    Text("31 Hz – 16 kHz · ±12 dB · \(String(format: "%.1f", store.telemetry.lufs)) LUFS").font(.caption.monospacedDigit()).foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                CarbonPillButton(title: store.t("eq_reset"), isProminent: false, identifier: "eq-reset-btn", accessibilityLabel: store.l("eq_reset", en: "Reset equalizer", bn: "ইকুয়ালাইজার রিসেট"), tokens: tokens) { store.resetEqualizer() }
            }
            if store.pureBypass {
                HStack(spacing: 12) {
                    Circle().fill(tokens.pureEmerald).frame(width: 8, height: 8)
                    Text(store.t("pure_notice")).font(.caption.weight(.medium)).foregroundStyle(tokens.textPrimary)
                    Spacer()
                    Button { store.togglePureBypass() } label: { Text(store.l("enable_dsp", en: "DSP", bn: "DSP")).font(.caption.weight(.bold)).foregroundStyle(tokens.onAccent).padding(.horizontal, 12).frame(minHeight: 36).background(tokens.pureEmerald, in: Capsule()) }.buttonStyle(.plain)
                }.padding(12).carbonCard(tokens.pureEmerald.opacity(0.14), stroke: tokens.pureEmerald.opacity(0.45), radius: 14)
            }
            VStack(spacing: 10) {
                HStack(spacing: 10) {
                    toggleTile(store.bind(\.eqEnabled), tokens.accent, "eq-enable-toggle", store.t("eq_enable"))
                    toggleTile(Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }), tokens.pureEmerald, "eq-pure-toggle", store.t("pure_direct"))
                }
                HStack(spacing: 10) {
                    Menu { ForEach(EqPreset.allCases, id: \.self) { p in Button(presetLbl(p.label)) { store.applyEqPreset(p) } } } label: { pickerChip(store.t("eq_preset"), presetLbl(store.eqPreset.label)) }
                        .carbonAccessibility(id: "eq-preset-picker", label: "\(store.t("eq_preset")): \(presetLbl(store.eqPreset.label))")
                    Menu { ForEach(AutoEqProfile.allCases, id: \.self) { p in Button(autoEqLbl(p.label)) { store.applyAutoEq(p) } } } label: { pickerChip("AutoEQ", autoEqLbl(store.autoEq.label)) }
                        .carbonAccessibility(id: "eq-autoeq-picker", label: "AutoEQ: \(autoEqLbl(store.autoEq.label))")
                }
            }
            hardwareEqConsole
            CarbonHairlineDivider(tokens: tokens)
            VStack(alignment: .leading, spacing: 14) {
                CarbonSectionHeader(title: store.t("acoustic_staging"), compact: true, tokens: tokens)
                stagingSlider(store.t("sing_vocal_cut"), store.dblBind(\.vocalCut), "eq-sing-slider")
                stagingSlider(store.t("spatial_width"), store.dblBind(\.spatialWidth), "eq-spatial-slider")
                stagingSlider(store.t("bass_warmth"), store.dblBind(\.bassWarmth), "eq-warmth-slider")
                VStack(alignment: .leading, spacing: 8) {
                    Text(store.t("crossfeed")).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                    HStack(spacing: 6) { ForEach(CrossfeedMode.allCases, id: \.self) { m in CarbonActionChip(title: xfLbl(m.rawValue), isSelected: store.crossfeed == m, fullWidth: true, radius: 10, accessibilityLabel: "\(store.t("crossfeed")): \(xfLbl(m.rawValue))", tokens: tokens) { store.crossfeed = m } } }
                }
            }.padding(16).carbonSurface(tokens, radius: 16)
        }
    }
    private func toggleTile(_ isOn: Binding<Bool>, _ tint: Color, _ id: String, _ title: String) -> some View {
        CarbonToggleRow(isOn: isOn, tint: tint, identifier: id, accessibilityLabel: title) { Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1).minimumScaleFactor(0.75) }.padding(.horizontal, 12).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)
    }
    private func pickerChip(_ caption: String, _ value: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(caption).font(.caption2.weight(.semibold)).foregroundStyle(tokens.textMuted)
                Text(value).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
            }
            Spacer()
            Image(systemName: "chevron.up.chevron.down").font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
        }.padding(.horizontal, 14).frame(maxWidth: .infinity, minHeight: 50).carbonSurface(tokens, radius: 14, elevated: true)
    }
    private var hardwareEqConsole: some View {
        let bands = store.combinedEqBandsDb; let active = !store.pureBypass && (store.eqEnabled || bands.contains { abs($0) > 0.01 }); let col = store.pureBypass ? tokens.pureEmerald : (active ? tokens.signalGold : tokens.textMuted)
        return VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    HStack(spacing: 6) {
                        Circle().fill(col).frame(width: 7, height: 7)
                        Text(store.t(store.pureBypass ? "curve_pure" : "curve_active")).font(.caption.monospaced().weight(.semibold)).foregroundStyle(tokens.textSecondary)
                    }
                    Spacer()
                    Text("\(store.t("preamp")) \(store.preampDb >= 0 ? "+" : "")\(String(format: "%.1f", store.preampDb)) dB").font(.caption2.monospacedDigit().weight(.semibold)).foregroundStyle(tokens.textSecondary)
                }
                Canvas { ctx, size in
                    let pL: CGFloat = 14; let pR: CGFloat = 10; let pT: CGFloat = 10; let pB: CGFloat = 14; let pw = max(40, size.width - pL - pR); let ph = max(30, size.height - pT - pB); let midY = pT + ph * 0.5
                    for db in [12.0, 6.0, 0.0, -6.0, -12.0] { let y = midY - CGFloat(db / 12) * (ph * 0.44); var l = Path(); l.move(to: CGPoint(x: pL, y: y)); l.addLine(to: CGPoint(x: size.width - pR, y: y)); ctx.stroke(l, with: .color(tokens.hairline), style: db == 0 ? StrokeStyle(lineWidth: 1.2) : StrokeStyle(lineWidth: 0.8, dash: [3, 4])) }
                    let spec = store.telemetry.bands; if !spec.isEmpty { let slot = pw / CGFloat(spec.count); let bw = max(2, slot * 0.44); for (i, raw) in spec.enumerated() { let bh = ph * 0.42 * CGFloat(min(1, max(0.04, raw))); ctx.fill(Path(roundedRect: CGRect(x: pL + CGFloat(i) * slot + (slot - bw) * 0.5, y: pT + ph - bh, width: bw, height: bh), cornerRadius: 2), with: .color(tokens.textPrimary.opacity(0.09))) } }
                    let pts: [CGPoint] = (0..<labels.count).map { i in let x = pL + (CGFloat(i) / CGFloat(labels.count - 1)) * pw; let db = active && i < bands.count ? Double(bands[i]) : 0; var vl = Path(); vl.move(to: CGPoint(x: x, y: pT)); vl.addLine(to: CGPoint(x: x, y: pT + ph)); ctx.stroke(vl, with: .color(tokens.hairline.opacity(0.6)), lineWidth: 0.7); return CGPoint(x: x, y: midY - CGFloat(min(12, max(-12, db)) / 12) * (ph * 0.44)) }
                    guard let first = pts.first, let last = pts.last else { return }; var curve = Path(); curve.move(to: first)
                    for i in 0..<(pts.count - 1) { let p0 = pts[i]; let p1 = pts[i + 1]; let mx = (p0.x + p1.x) * 0.5; curve.addCurve(to: p1, control1: CGPoint(x: mx, y: p0.y), control2: CGPoint(x: mx, y: p1.y)) }
                    var fill = curve; fill.addLine(to: CGPoint(x: last.x, y: midY)); fill.addLine(to: CGPoint(x: first.x, y: midY)); fill.closeSubpath()
                    ctx.fill(fill, with: .linearGradient(Gradient(colors: [col.opacity(0.20), .clear]), startPoint: CGPoint(x: 0, y: pT), endPoint: CGPoint(x: 0, y: pT + ph)))
                    ctx.stroke(curve, with: .color(col), style: StrokeStyle(lineWidth: 2.4, lineCap: .round, lineJoin: .round))
                    for pt in pts { let d = Path(ellipseIn: CGRect(x: pt.x - 3.5, y: pt.y - 3.5, width: 7, height: 7)); ctx.fill(d, with: .color(tokens.background)); ctx.stroke(d, with: .color(col), lineWidth: 1.6) }
                }.frame(height: 152)
                HStack { ForEach(labels, id: \.self) { Text($0).font(.system(size: 10, design: .monospaced)).foregroundStyle(tokens.textMuted).frame(maxWidth: .infinity) } }
            }
            CarbonHairlineDivider(tokens: tokens)
            SitaraHRail(spacing: 10) { ForEach(0..<10, id: \.self) { i in VerticalEqBandFader(label: labels[i], db: i < store.eqBandsDb.count ? store.eqBandsDb[i] : 0, disabled: store.pureBypass || !store.eqEnabled, tokens: tokens) { store.setEqBand(index: i, db: $0) }.accessibilityIdentifier("eq-fader-\(i)") } }.padding(.horizontal, 4)
            CarbonHairlineDivider(tokens: tokens)
            HStack(spacing: 12) {
                Text(store.t("preamp")).font(.caption.weight(.bold)).foregroundStyle(tokens.textSecondary)
                Slider(value: store.dblBind(\.preampDb), in: -12...12, step: 1).tint(tokens.accent).carbonAccessibility(id: "eq-preamp-slider", label: store.t("preamp"))
                Text("\(store.preampDb >= 0 ? "+" : "")\(Int(store.preampDb.rounded())) dB").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textPrimary).frame(width: 52, alignment: .trailing)
            }
        }.padding(14).carbonSurface(tokens, radius: 16)
    }
    private func stagingSlider(_ title: String, _ val: Binding<Double>, _ id: String) -> some View {
        VStack(spacing: 4) {
            SitaraKvRow(title, "\(Int((val.wrappedValue * 100).rounded()))%", lColor: tokens.textPrimary, rColor: tokens.textSecondary, lFont: .subheadline.weight(.medium), rFont: .caption.monospacedDigit().weight(.bold))
            Slider(value: val, in: 0...1).tint(tokens.accent).carbonAccessibility(id: id, label: title)
        }
    }
    private func xfLbl(_ r: String) -> String { store.t((["off": "xf_off", "natural": "xf_natural", "studio": "xf_studio"] as [String: String])[r.lowercased()] ?? "xf_open") }
    private func presetLbl(_ r: String) -> String { store.language != .bn ? r : (["flat": "ফ্ল্যাট", "bass boost": "বেস বুস্ট", "treble boost": "ট্রেবল বুস্ট", "vocal": "ভোকাল", "rock": "রক", "pop": "পপ", "classical": "ক্লাসিক্যাল", "electronic": "ইলেকট্রনিক", "acoustic": "অ্যাকুস্টিক", "late night": "গভীর রাত", "custom": "কাস্টম"][r.lowercased()] ?? r) }
    private func autoEqLbl(_ r: String) -> String { guard store.language == .bn else { return r }; let l = r.lowercased(); return (l.contains("off") || l.contains("direct")) ? "বন্ধ / ডাইরেক্ট" : (l.contains("studio monitor") ? "স্টুডিও মনিটর" : r) }
}
private struct VerticalEqBandFader: View {
    let label: String; let db: Float; let disabled: Bool; let tokens: CarbonTokens; let onChange: (Float) -> Void
    var body: some View {
        VStack(spacing: 6) {
            Text("\(db > 0 ? "+" : "")\(Int(db.rounded()))").font(.caption2.monospacedDigit().weight(.bold)).foregroundStyle(disabled ? tokens.textMuted : tokens.textPrimary).frame(height: 16)
            GeometryReader { g in
                let h = max(1, g.size.height); let ty = CGFloat((12 - min(12, max(-12, db))) / 24) * (h - 18) + 9; let my = h * 0.5
                ZStack {
                    Capsule().fill(tokens.hairline).frame(width: 4)
                    Rectangle().fill(tokens.hairline.opacity(0.95)).frame(width: 18, height: 1)
                    if !disabled && abs(ty - my) > 1 { Capsule().fill(tokens.signalGold.opacity(0.7)).frame(width: 4, height: abs(ty - my)).position(x: g.size.width * 0.5, y: (ty + my) * 0.5) }
                    Circle().fill(disabled ? tokens.textMuted : tokens.accent).frame(width: 18, height: 18).position(x: g.size.width * 0.5, y: ty)
                }.contentShape(Rectangle()).gesture(DragGesture(minimumDistance: 0).onChanged { onChange(min(12, max(-12, Float((1 - (min(max(0, $0.location.y), h) / h)) * 24 - 12).rounded()))) })
            }.frame(width: 44, height: 148)
            Text(label).font(.caption2.monospaced()).foregroundStyle(tokens.textMuted)
        }.accessibilityElement(children: .ignore).accessibilityLabel("\(label) Hz").accessibilityValue("\(Int(db.rounded())) dB").accessibilityAdjustableAction { if $0 == .increment { onChange(min(12, db + 1)) } else if $0 == .decrement { onChange(max(-12, db - 1)) } }
    }
}
enum NowPlayingMode: String, CaseIterable, Identifiable {
    case playing, lyrics, queue; var id: String { rawValue }
    private static let keys: [Self: String] = [.playing: "mode_playing", .lyrics: "mode_lyrics", .queue: "mode_queue"]
    @MainActor func title(in s: SitaraStore) -> String { s.t(Self.keys[self]!) }
}
private struct NowPlayingBackdrop: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.accessibilityReduceMotion) private var redMotion
    var body: some View {
        AtmosphericBackdropView(tokens: tokens, energy: Double(store.telemetry.rms), reduceMotion: redMotion, isStatic: !store.isPlaying).ignoresSafeArea()
    }
}
private struct NowPlayingScrubberCluster: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    let sponsorBands: [(start: Double, end: Double, category: String)]
    var body: some View {
        VStack(spacing: 18) {
            SponsorScrubberView(positionSec: store.positionSec, durationSec: max(1, store.durationSec), sponsorBands: sponsorBands, loopASec: store.loopASec, loopBSec: store.loopBSec, tokens: tokens) { store.seek(to: $0) }
            SitaraKvRow(store.formattedClock(store.positionSec), "-\(store.formattedClock(max(0, store.durationSec - store.positionSec)))", lColor: tokens.textSecondary, rColor: tokens.textSecondary, lFont: .caption.monospacedDigit().weight(.medium), rFont: .caption.monospacedDigit().weight(.medium))
        }
    }
}
struct NowPlayingSheet: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens; @Environment(\.dismiss) private var dismiss; @Environment(\.accessibilityReduceMotion) private var redMotion
    @State private var mode: NowPlayingMode = .playing; @State private var showSignalPath = false; @State private var showPosterStudio = false
    var body: some View {
        ZStack {
            NowPlayingBackdrop()
            VStack(spacing: 14) {
                HStack(spacing: 10) {
                    CarbonCircleIconButton(icon: "chevron.down", iconSize: 17, identifier: "player-dismiss", accessibilityLabel: store.t("dismiss_player"), tokens: tokens) { dismiss() }
                    HStack(spacing: 4) {
                        ForEach(NowPlayingMode.allCases) { item in
                            let sel = mode == item
                            Button { mode = item } label: { Text(item.title(in: store)).font(.caption.weight(sel ? .bold : .medium)).foregroundStyle(sel ? tokens.onAccent : tokens.textSecondary).frame(maxWidth: .infinity, minHeight: 38).background(Capsule().fill(sel ? tokens.accent : .clear)) }
                                .buttonStyle(.plain).carbonAccessibility(id: "player-mode-\(item.rawValue)", label: item.title(in: store))
                        }
                    }.padding(3).frame(maxWidth: .infinity).carbonCapsuleChrome(tokens).accessibilityElement(children: .contain).accessibilityIdentifier("player-mode-selector")
                    CarbonCircleIconButton(icon: "square.and.arrow.up.on.square", identifier: "player-poster-btn", accessibilityLabel: store.t("poster_studio"), tokens: tokens) { showPosterStudio = true }
                }
                switch mode {
                case .playing: playingStage
                case .lyrics: LyricsView(onOpenPoster: { showPosterStudio = true })
                case .queue: queueStage
                }
            }.padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 20)
        }.sheet(isPresented: $showSignalPath) { SignalPathSheet().environment(store).environment(\.sitaraTokens, tokens) }
            .sheet(isPresented: $showPosterStudio) { PosterStudioView().environment(store).environment(\.sitaraTokens, tokens) }
    }
    @ViewBuilder private var playingStage: some View {
        if let track = store.currentTrack {
            let sponsorBands = store.sponsorBlockEnabled ? track.sponsorSegments.map { ($0.startSec, $0.endSec, $0.category.lowercased()) } : []
            ScrollView {
                VStack(spacing: 18) {
                    artworkStage(track).padding(.top, 4)
                    HStack(alignment: .center, spacing: 12) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(track.title).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary).lineLimit(2).environment(\.layoutDirection, track.isRtl ? .rightToLeft : .leftToRight)
                            Text("\(track.artist) · \(track.album)").font(.subheadline).foregroundStyle(tokens.textSecondary).lineLimit(1)
                        }.frame(maxWidth: .infinity, alignment: .leading)
                        let liked = store.isLiked(track)
                        SitaraIconBtn(liked ? "heart.fill" : "heart", size: 20, tint: liked ? tokens.signalGold : tokens.textSecondary, id: "player-like", label: store.t(liked ? "action_unlike" : "action_like")) { store.toggleLike(track) }
                    }
                    signalPillRow
                    NowPlayingScrubberCluster(sponsorBands: sponsorBands)
                    transportCluster
                    CarbonHairlineDivider(tokens: tokens)
                    utilityRow
                }.padding(.bottom, 12)
            }.scrollIndicators(.hidden)
        } else {
            Spacer()
            Text(store.t("no_track_selected")).foregroundStyle(tokens.textSecondary)
            Spacer()
        }
    }
    @ViewBuilder private func artworkStage(_ track: SitaraTrack) -> some View {
        Group {
            if store.artStyle == .vinyl {
                ZStack {
                    Circle().fill(Color(red: 0.05, green: 0.05, blue: 0.06)).frame(width: 248, height: 248).overlay(Circle().stroke(.white.opacity(0.14), lineWidth: 1)).overlay(ForEach(1..<7, id: \.self) { Circle().stroke(.white.opacity(0.06), lineWidth: 0.75).padding(CGFloat($0) * 14) })
                    TrackArtworkView(track: track, tokens: tokens, size: 130, cornerRadius: 65)
                    Circle().fill(tokens.background).frame(width: 18, height: 18)
                }
            } else { TrackArtworkView(track: track, tokens: tokens, size: 268, cornerRadius: store.artStyle == .fullBleed ? 22 : 16) }
        }.scaleEffect(store.isPlaying || redMotion ? 1.0 : 0.94).shadow(color: .black.opacity(tokens.isDark ? 0.55 : 0.16), radius: 22, y: 10).animation(redMotion ? nil : .spring(response: 0.45, dampingFraction: 0.8), value: store.isPlaying)
            .onTapGesture { let all = PlayerArtStyle.allCases; if let i = all.firstIndex(of: store.artStyle) { store.artStyle = all[(i + 1) % all.count] } }
    }
    private var signalPillRow: some View {
        let path = store.signalPath; let badge = store.pureBypass ? "PURE" : path.compactBadge; let key = path.camelotKey.flatMap { $0.isEmpty ? nil : " · \($0)" } ?? ""
        return HStack {
            Button { showSignalPath = true } label: {
                HStack(spacing: 7) {
                    Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 7, height: 7)
                    Text("\(path.bitDepthLabel) · \(path.sampleRateHz / 1000) kHz · \(badge)\(key)").font(.caption.monospaced().weight(.semibold)).foregroundStyle(store.pureBypass ? tokens.pureEmerald : tokens.textPrimary)
                    Image(systemName: "chevron.right").font(.caption2.weight(.bold)).foregroundStyle(tokens.textMuted)
                }.frame(minHeight: 44).contentShape(Rectangle())
            }.buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: "player-signal-pill", label: store.t("signal_path"))
            Spacer()
            CarbonActionChip(title: store.t("mode_lyrics"), icon: "quote.bubble", identifier: "player-lyrics-btn", tokens: tokens) { mode = .lyrics }
        }
    }
    private var transportCluster: some View {
        HStack(spacing: 18) {
            SitaraIconBtn("shuffle", size: 17, tint: store.shuffleEnabled ? tokens.signalGold : tokens.textSecondary, label: store.t("shuffle")) { store.shuffleEnabled.toggle() }
            SitaraIconBtn("backward.fill", size: 24, box: 52, tint: tokens.textPrimary, id: "player-prev", label: store.t("action_previous")) { store.previousTrack() }
            SitaraPlayCircleBtn(playing: store.isPlaying, iconSize: 28, box: 68, id: "player-play", tokens: tokens, store: store)
            SitaraIconBtn("forward.fill", size: 24, box: 52, tint: tokens.textPrimary, id: "player-next", label: store.t("action_next")) { store.nextTrack() }
            SitaraIconBtn(store.repeatMode == .one ? "repeat.1" : "repeat", size: 17, tint: store.repeatMode == .off ? tokens.textSecondary : tokens.signalGold, label: store.t("repeat")) { let all = RepeatMode.allCases; if let i = all.firstIndex(of: store.repeatMode) { store.repeatMode = all[(i + 1) % all.count] } }
        }.padding(.vertical, 4)
    }
    private var utilityRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                Menu { ForEach([Float(0.75), 1.0, 1.25, 1.5, 2.0], id: \.self) { r in Button("\(String(format: "%.2gx", r))") { store.speed = r } } } label: { utilityChipLabel("gauge.with.dots.needle.33percent", "\(String(format: "%.2gx", store.speed))") }.accessibilityLabel(store.t("speed_label"))
                Menu {
                    Button(store.t("off_label")) { store.setSleepTimer(minutes: 0) }
                    ForEach([15, 30, 60], id: \.self) { m in Button("\(m)m") { store.setSleepTimer(minutes: m) } }
                } label: { utilityChipLabel("moon.zzz.fill", (store.sleepRemainingSec ?? 0) > 0 ? store.formattedClock(Double(store.sleepRemainingSec ?? 0)) : store.t("sleep_short")) }.accessibilityLabel(store.t("sleep_timer"))
                CarbonActionChip(title: store.loopASec != nil && store.loopBSec == nil ? "A → B" : "A–B", icon: "arrow.triangle.2.circlepath", isHighlighted: store.loopASec != nil, accessibilityLabel: store.t("ab_loop"), tokens: tokens) {
                    if store.loopASec == nil { store.setLoopPointA() } else if store.loopBSec == nil { store.setLoopPointB() } else { store.clearLoopPoints() }
                }
                CarbonActionChip(title: "SponsorBlock", icon: "forward.frame.fill", isHighlighted: store.sponsorBlockEnabled, accessibilityLabel: store.t("sponsorblock_toggle"), tokens: tokens) { store.sponsorBlockEnabled.toggle() }
            }
        }
    }
    private func utilityChipLabel(_ icon: String, _ text: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: icon).font(.caption.weight(.semibold))
            Text(text).font(.caption.weight(.semibold))
        }.foregroundStyle(tokens.textPrimary).padding(.horizontal, 12).frame(minHeight: 44).carbonCapsuleChrome(tokens)
    }
    private var queueStage: some View {
        VStack(spacing: 12) {
            HStack(spacing: 8) {
                Text("\(store.queue.count) \(store.t("tracks_count"))").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textSecondary)
                Spacer()
                CarbonActionChip(title: store.t("harmonic_sort"), tokens: tokens) { store.sortQueueHarmonic() }
                CarbonActionChip(title: store.t("shuffle"), tokens: tokens) { store.shuffleRemainingQueue() }
            }
            ScrollView { SitaraTrackList(list: store.queue, queueSource: store.queue) }.scrollIndicators(.hidden)
        }
    }
}
private struct SponsorScrubberView: View {
    let positionSec: Double; let durationSec: Double; let sponsorBands: [(start: Double, end: Double, category: String)]; let loopASec: Double?; let loopBSec: Double?; let tokens: CarbonTokens; let onSeek: (Double) -> Void
    @State private var dragFraction: Double?; private var activeFraction: Double { min(1, max(0, dragFraction ?? (durationSec > 0 ? positionSec / durationSec : 0))) }
    private func frac(_ sec: Double) -> Double { min(1, max(0, sec / max(1, durationSec))) }
    var body: some View { GeometryReader { renderScrubber($0) }.frame(height: 44).accessibilityElement(children: .ignore).accessibilityRepresentation { Slider(value: Binding(get: { positionSec }, set: { onSeek($0) }), in: 0...max(1, durationSec)).accessibilityIdentifier("player-scrubber") } }
    private func renderScrubber(_ g: GeometryProxy) -> some View {
        let w = max(1, g.size.width); let h: CGFloat = dragFraction != nil ? 6 : 3; let pw = w * activeFraction; let td: CGFloat = dragFraction != nil ? 14 : 10
        return ZStack(alignment: .leading) {
            Capsule().fill(tokens.hairline).frame(height: h)
            ForEach(Array(sponsorBands.enumerated()), id: \.offset) { _, seg in
                Capsule().fill((seg.category.contains("intro") || seg.category.contains("outro")) ? tokens.pureEmerald.opacity(0.85) : (seg.category.contains("sponsor") || seg.category.contains("promo") ? tokens.signalGold.opacity(0.9) : .purple.opacity(0.85))).frame(width: max(4, (max(frac(seg.start), frac(seg.end)) - frac(seg.start)) * w), height: h).offset(x: frac(seg.start) * w)
            }
            if let a = loopASec, let b = loopBSec, b > a {
                Capsule().fill(tokens.signalGold.opacity(0.65)).frame(width: max(4, (max(frac(a), frac(b)) - frac(a)) * w), height: h + 2).offset(x: frac(a) * w)
            }
            Capsule().fill(tokens.accent).frame(width: max(0, pw), height: h)
            Circle().fill(tokens.textPrimary).frame(width: td, height: td).offset(x: min(max(0, pw - td * 0.5), max(0, w - td)))
        }.frame(height: 44).contentShape(Rectangle()).gesture(DragGesture(minimumDistance: 0).onChanged { dragFraction = min(1, max(0, $0.location.x / w)) }.onEnded { let f = min(1, max(0, $0.location.x / w)); dragFraction = nil; onSeek(f * durationSec) })
    }
}
private struct SignalTelemetryCaption: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    let sampleRateHz: Int
    let channelCount: Int
    let bitDepthLabel: String
    var body: some View {
        Text("\(sampleRateHz) Hz · \(channelCount) ch · \(bitDepthLabel) · \(String(format: "%.1f", store.telemetry.lufs)) LUFS").font(.caption.monospaced()).foregroundStyle(tokens.textSecondary)
    }
}
struct SignalPathSheet: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss
    private func statusBadge(_ st: SignalNodeStatus) -> (Color, String) { st == .pure ? (tokens.pureEmerald, store.t("status_pure")) : (st == .bypassed ? (tokens.textMuted, store.t("status_bypassed")) : (tokens.signalGold, store.t("status_active"))) }
    var body: some View {
        let path = store.signalPath
        SitaraModalShell(title: store.t("signal_path"), dismissLabel: store.t("done"), cancel: false, tokens: tokens, dismiss: dismiss) {
            VStack(alignment: .leading, spacing: 16) {
                VStack(alignment: .leading, spacing: 8) {
                    HStack {
                        Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 10, height: 10)
                        Text(path.verdictReason).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                    }
                    SignalTelemetryCaption(sampleRateHz: path.sampleRateHz, channelCount: path.channelCount, bitDepthLabel: path.bitDepthLabel)
                }.padding(16).frame(maxWidth: .infinity, alignment: .leading).carbonSurface(tokens, radius: 16, elevated: true)
                CarbonToggleRow(isOn: Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }), tint: tokens.pureEmerald, identifier: "signal-pure-toggle", accessibilityLabel: store.t("pure_bypass_title")) {
                    VStack(alignment: .leading, spacing: 3) {
                        Text(store.t("pure_bypass_title")).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                        Text(store.t("pure_bypass_sub")).font(.caption).foregroundStyle(tokens.textSecondary)
                    }
                }.padding(14).frame(minHeight: 56).carbonSurface(tokens, radius: 16, elevated: true)
                VStack(spacing: 0) {
                    ForEach(Array(path.nodes.enumerated()), id: \.offset) { idx, node in
                        let (col, lbl) = statusBadge(node.status)
                        HStack(spacing: 12) {
                            Text("\(idx + 1)").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textMuted).frame(width: 22)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(node.title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                                Text(node.detail).font(.caption).foregroundStyle(tokens.textSecondary)
                            }
                            Spacer()
                            Text(lbl).font(.caption2.monospaced().weight(.bold)).foregroundStyle(col).padding(.horizontal, 8).padding(.vertical, 4).background(col.opacity(0.14), in: Capsule())
                        }.padding(.horizontal, 14).padding(.vertical, 12)
                        if idx < path.nodes.count - 1 { CarbonHairlineDivider(tokens: tokens).padding(.leading, 48) }
                    }
                }.carbonSurface(tokens, radius: 16)
            }
        }.accessibilityElement(children: .contain).accessibilityIdentifier("signal-path-sheet")
    }
}
struct LyricsView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens; @Environment(\.accessibilityReduceMotion) private var redMotion
    var onOpenPoster: (() -> Void)? = nil; private var isRtlTrack: Bool { store.currentTrack?.isRtl ?? false }
    var body: some View {
        VStack(spacing: 12) {
            HStack(spacing: 10) {
                CarbonToggleRow(isOn: store.bind(\.transliterationEnabled), tint: tokens.accent, identifier: "lyrics-translit-toggle", accessibilityLabel: store.t("translit_toggle")) {
                    Text(store.t("translit_toggle")).font(.caption.weight(.bold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                }.padding(.horizontal, 12).frame(minHeight: 44).carbonCapsuleChrome(tokens)
                CarbonCircleIconButton(icon: "arrow.clockwise", identifier: "lyrics-fetch-btn", accessibilityLabel: store.t("fetch_lyrics"), tokens: tokens) { store.fetchOnlineLyricsForCurrentTrack() }
                if let onOpenPoster { CarbonCircleIconButton(icon: "square.and.arrow.up.on.square", accessibilityLabel: store.t("poster_studio"), tokens: tokens, action: onOpenPoster) }
            }
            if store.activeLyrics.isEmpty {
                VStack(spacing: 12) {
                    Spacer()
                    Image(systemName: "text.quote").font(.largeTitle).foregroundStyle(tokens.textMuted)
                    Text(store.t("no_lyrics_loaded")).font(.subheadline).foregroundStyle(tokens.textSecondary).multilineTextAlignment(.center)
                    CarbonPillButton(title: store.t("fetch_lyrics"), tokens: tokens) { store.fetchOnlineLyricsForCurrentTrack() }
                    Spacer()
                }.frame(maxWidth: .infinity)
            } else {
                ScrollViewReader { proxy in
                    ScrollView { LazyVStack(alignment: .leading, spacing: 10) { ForEach(Array(store.activeLyrics.enumerated()), id: \.offset) { i, l in lyricRow(i, l).id(i) } }.padding(.vertical, 8) }
                        .scrollIndicators(.hidden).environment(\.layoutDirection, isRtlTrack ? .rightToLeft : .leftToRight)
                        .onChange(of: store.activeLyricIndex) { _, ni in guard (0..<store.activeLyrics.count).contains(ni) else { return }; if redMotion { proxy.scrollTo(ni, anchor: .center) } else { withAnimation(.easeInOut(duration: 0.25)) { proxy.scrollTo(ni, anchor: .center) } } }
                }
            }
        }
    }
    private func lyricRow(_ idx: Int, _ line: LyricLine) -> some View {
        let act = idx == store.activeLyricIndex; let opp = line.voice.lowercased() == "opposite"; let tr = store.transliterationEnabled ? store.transliterated(line) : ""
        return Button { store.seek(to: line.startSec) } label: {
            HStack(alignment: .center, spacing: 12) {
                if !opp { Capsule().fill(act ? tokens.signalGold : .clear).frame(width: 2) }
                VStack(alignment: opp ? .trailing : .leading, spacing: 4) {
                    if act && !line.words.isEmpty { wordText(line).font(.title3.weight(.heavy)).multilineTextAlignment(opp ? .trailing : .leading) }
                    else { Text(line.text).font(act ? .title3.weight(.heavy) : .body.weight(.semibold)).foregroundStyle(act ? tokens.textPrimary : tokens.textSecondary.opacity(0.68)).multilineTextAlignment(opp ? .trailing : .leading) }
                    if let bg = line.backgroundText, !bg.isEmpty { Text("(\(bg))").font(.subheadline.weight(.medium)).foregroundStyle(tokens.textMuted).multilineTextAlignment(opp ? .trailing : .leading) }
                    if !tr.isEmpty && tr != line.text { Text(tr).font(.subheadline.weight(.medium)).foregroundStyle(act ? tokens.signalGold : tokens.textMuted).multilineTextAlignment(opp ? .trailing : .leading) }
                }.frame(maxWidth: .infinity, alignment: opp ? .trailing : .leading)
                if opp { Capsule().fill(act ? tokens.signalGold : .clear).frame(width: 2) }
            }.fixedSize(horizontal: false, vertical: true).padding(.horizontal, 10).padding(.vertical, 8).frame(minHeight: 44).background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(act ? tokens.elevatedSurface.opacity(0.45) : .clear))
        }.buttonStyle(.plain).carbonAccessibility(id: "lyrics-line-\(idx)", label: tr.isEmpty ? line.text : "\(line.text) — \(tr)")
    }
    private func wordText(_ line: LyricLine) -> Text { let now = store.positionSec; return line.words.reduce(Text("")) { $0 + Text($1.text).foregroundStyle(now >= $1.startSec ? tokens.textPrimary : tokens.textSecondary.opacity(0.65)) } }
}
enum PosterCardStyle: String, CaseIterable, Identifiable {
    case glass, vinyl, editorial, neon; var id: String { rawValue }; private static let keys: [Self: String] = [.glass: "poster_glass", .vinyl: "poster_vinyl", .editorial: "poster_editorial", .neon: "poster_neon"]
    @MainActor func title(in s: SitaraStore) -> String { s.t(Self.keys[self]!) }
}
enum PosterAspectRatio: String, CaseIterable, Identifiable {
    case ratio4x5 = "4x5", ratio9x16 = "9x16"; var id: String { rawValue }; var label: String { self == .ratio4x5 ? "4:5" : "9:16" }
    var pixelSize: CGSize { self == .ratio4x5 ? CGSize(width: 1080, height: 1350) : CGSize(width: 1080, height: 1920) }
}
struct PosterStudioView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens; @Environment(\.dismiss) private var dismiss
    @State private var style: PosterCardStyle = .glass; @State private var aspect: PosterAspectRatio = .ratio4x5; @State private var selectedIndices = [0, 1]; @State private var includeTranslit = true; @State private var exportedUrl: URL?; @State private var exportStatus: String?
    private var chosenLines: [(text: String, rom: String)] {
        let t = store.currentTrack ?? store.tracks.first; let ls = store.activeLyrics; guard !ls.isEmpty else { return [(t.map { "\($0.title) · \($0.artist)" } ?? "Sitara Studio", "")] }
        let v = selectedIndices.filter { (0..<ls.count).contains($0) }.sorted().prefix(4); return (v.isEmpty ? [0] : Array(v)).map { let l = ls[$0]; let r = includeTranslit ? store.transliterated(l) : ""; return (l.text, r == l.text ? "" : r) }
    }
    var body: some View {
        let t = store.currentTrack ?? store.tracks.first
        let (title, artist, album, isRtl) = (t?.title ?? "Sitara Studio", t?.artist ?? "Sitara", t?.album ?? "Studio Edition", t?.isRtl ?? false)
        SitaraModalShell(title: store.t("poster_studio"), dismissLabel: store.t("close"), cancel: true, tokens: tokens, dismiss: dismiss) {
            VStack(alignment: .leading, spacing: 18) {
                PosterCardRenderView(title: title, artist: artist, album: album, coverAsset: t?.coverAsset, artworkUrl: t?.artworkUrl, lines: chosenLines, style: style, isRtl: isRtl, accent: tokens.accent)
                    .aspectRatio(aspect.pixelSize.width / aspect.pixelSize.height, contentMode: .fit).frame(maxWidth: 320).clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous)).shadow(color: .black.opacity(0.35), radius: 18, y: 8).frame(maxWidth: .infinity)
                SitaraSectionBox(title: store.t("poster_style"), compact: true, spacing: 8, tokens: tokens) { SitaraHRail { ForEach(PosterCardStyle.allCases) { i in CarbonActionChip(title: i.title(in: store), isSelected: style == i, identifier: "poster-style-\(i.id)", tokens: tokens) { style = i } } } }
                SitaraSectionBox(title: store.t("poster_aspect"), compact: true, spacing: 8, tokens: tokens) {
                    HStack(spacing: 10) { ForEach(PosterAspectRatio.allCases) { r in CarbonActionChip(title: "\(r.label) (\(Int(r.pixelSize.width))×\(Int(r.pixelSize.height)))", isSelected: aspect == r, fullWidth: true, identifier: "poster-aspect-\(r.id)", accessibilityLabel: r.label, tokens: tokens) { aspect = r } } }
                }
                SitaraSectionBox(title: store.t("poster_lines"), trailing: "\(selectedIndices.count) / 4", compact: true, spacing: 8, tokens: tokens) {
                    if store.activeLyrics.isEmpty { Text(store.t("no_lyrics_loaded")).font(.caption).foregroundStyle(tokens.textMuted) }
                    else {
                        LazyVStack(spacing: 6) {
                            ForEach(Array(store.activeLyrics.prefix(16).enumerated()), id: \.offset) { idx, line in
                                let sel = selectedIndices.contains(idx)
                                Button { if let p = selectedIndices.firstIndex(of: idx) { if selectedIndices.count > 1 { selectedIndices.remove(at: p) } } else { if selectedIndices.count >= 4 { selectedIndices.removeFirst() }; selectedIndices.append(idx) } } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: sel ? "checkmark.circle.fill" : "circle").foregroundStyle(sel ? tokens.accent : tokens.textMuted)
                                        Text(line.text).font(.caption.weight(.medium)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                        Spacer()
                                    }.padding(.horizontal, 12).frame(minHeight: 44).carbonCard(tokens.elevatedSurface.opacity(sel ? 0.95 : 0.6), stroke: sel ? tokens.accent.opacity(0.45) : tokens.hairline, radius: 12)
                                }.buttonStyle(.plain)
                            }
                        }
                    }
                }
                CarbonToggleRow(isOn: $includeTranslit, tint: tokens.accent, identifier: "poster-translit-toggle", accessibilityLabel: store.t("include_translit")) {
                    Text(store.t("include_translit")).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                }.padding(.horizontal, 14).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)
                HStack(spacing: 12) {
                    CarbonPillButton(title: store.t("poster_export"), icon: "photo.badge.arrow.down", fullWidth: true, minHeight: 48, identifier: "poster-export-btn", tokens: tokens) { exportPng(title, artist, album, t?.coverAsset, t?.artworkUrl, isRtl) }
                    if let exportedUrl { ShareLink(item: exportedUrl) { Image(systemName: "square.and.arrow.up").font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary).frame(width: 48, height: 48).background(tokens.elevatedSurface, in: Circle()).overlay(Circle().stroke(tokens.hairline, lineWidth: 1)) }.accessibilityLabel(store.t("share_poster")) }
                }
                if let exportStatus { Text(exportStatus).font(.caption.weight(.medium)).foregroundStyle(tokens.pureEmerald) }
            }
        }.onAppear { let ai = max(0, store.activeLyricIndex); let tot = store.activeLyrics.count; selectedIndices = tot >= 2 ? (ai + 1 < tot ? [ai, ai + 1] : [max(0, ai - 1), ai]) : [0]; includeTranslit = store.transliterationEnabled }
    }
    @MainActor private func exportPng(_ ti: String, _ ar: String, _ al: String, _ ca: String?, _ au: String?, _ rtl: Bool) {
        let sz = aspect.pixelSize; let rnd = ImageRenderer(content: PosterCardRenderView(title: ti, artist: ar, album: al, coverAsset: ca, artworkUrl: au, lines: chosenLines, style: style, isRtl: rtl, accent: tokens.accent, renderScale: 3).frame(width: sz.width, height: sz.height)); rnd.scale = 1
        guard let d = rnd.uiImage?.pngData() else { exportStatus = store.t("export_failed"); return }
        let out = FileManager.default.temporaryDirectory.appendingPathComponent("sitara-poster-\(style.rawValue)-\(aspect.rawValue).png")
        do { try d.write(to: out, options: .atomic); exportedUrl = out; exportStatus = "\(Int(sz.width))×\(Int(sz.height)) PNG · \(d.count / 1024) KB" } catch { exportStatus = error.localizedDescription }
    }
}
private struct PosterCardRenderView: View {
    let title: String; let artist: String; let album: String; let coverAsset: String?; let artworkUrl: String?; let lines: [(text: String, rom: String)]; let style: PosterCardStyle; let isRtl: Bool; let accent: Color; var renderScale: CGFloat = 1
    private var isPaper: Bool { style == .editorial }; private var inkP: Color { isPaper ? Color(red: 0.07, green: 0.07, blue: 0.08) : Color(red: 0.96, green: 0.96, blue: 0.97) }; private var inkS: Color { isPaper ? .black.opacity(0.62) : .white.opacity(0.68) }
    var body: some View {
        ZStack {
            if isPaper { LinearGradient(colors: [Color(red: 0.96, green: 0.96, blue: 0.95), Color(red: 0.92, green: 0.91, blue: 0.89)], startPoint: .topLeading, endPoint: .bottomTrailing) }
            else {
                LinearGradient(colors: [Color(red: 0.08, green: 0.08, blue: 0.10), Color(red: 0.03, green: 0.03, blue: 0.04)], startPoint: .topLeading, endPoint: .bottomTrailing)
                RadialGradient(colors: [accent.opacity(style == .neon ? 0.55 : 0.34), .clear], center: .topLeading, startRadius: 10, endRadius: 340 * renderScale)
            }
            VStack(alignment: .leading, spacing: 18 * renderScale) {
                HStack(spacing: 12 * renderScale) {
                    ZStack {
                        if style == .vinyl { Circle().fill(.black).frame(width: 56 * renderScale, height: 56 * renderScale).overlay(Circle().stroke(.white.opacity(0.2), lineWidth: 1 * renderScale)).offset(x: 24 * renderScale) }
                        TrackArtworkView(coverAsset: coverAsset, artworkUrl: artworkUrl, paletteColors: [accent, Color(white: 0.2), Color(white: 0.06)], size: 56 * renderScale, cornerRadius: 8 * renderScale)
                    }.padding(.trailing, style == .vinyl ? 22 * renderScale : 0)
                    VStack(alignment: .leading, spacing: 3 * renderScale) {
                        if style == .editorial || style == .vinyl { Text(style == .vinyl ? "33 rpm edition" : "Archival edition").font(.system(size: 8.5 * renderScale, weight: .semibold)).foregroundStyle(inkS) }
                        Text(title).font(.system(size: 14 * renderScale, weight: .heavy)).foregroundStyle(inkP).lineLimit(1)
                        Text(artist).font(.system(size: 11 * renderScale, weight: .medium)).foregroundStyle(inkS).lineLimit(1)
                    }
                    Spacer()
                }
                Spacer(minLength: 8 * renderScale)
                VStack(alignment: isRtl ? .trailing : .leading, spacing: 12 * renderScale) {
                    ForEach(Array(lines.enumerated()), id: \.offset) { _, it in
                        VStack(alignment: isRtl ? .trailing : .leading, spacing: 4 * renderScale) {
                            Text(it.text).font(.system(size: [26, 26, 22, 19, 16][min(lines.count, 4)] * renderScale, weight: .heavy)).foregroundStyle(inkP).multilineTextAlignment(isRtl ? .trailing : .leading)
                            if !it.rom.isEmpty { Text(it.rom).font(.system(size: 11 * renderScale, weight: .medium)).foregroundStyle(inkS).multilineTextAlignment(isRtl ? .trailing : .leading) }
                        }
                    }
                }.frame(maxWidth: .infinity, alignment: isRtl ? .trailing : .leading).environment(\.layoutDirection, isRtl ? .rightToLeft : .leftToRight)
                Spacer(minLength: 8 * renderScale)
                VStack(spacing: 8 * renderScale) {
                    Rectangle().fill((isPaper ? Color.black : .white).opacity(0.14)).frame(height: 1 * renderScale)
                    HStack {
                        VStack(alignment: .leading, spacing: 2 * renderScale) {
                            Text("Sitara Studio · 2026").font(.system(size: 10 * renderScale, weight: .bold)).foregroundStyle(inkP)
                            Text("\(artist) · \(album)").font(.system(size: 8.5 * renderScale, weight: .medium)).foregroundStyle(inkS).lineLimit(1)
                        }
                        Spacer()
                        SitaraOrbitalMark().frame(width: 18 * renderScale, height: 18 * renderScale).foregroundStyle(inkP)
                    }
                }
            }.padding(24 * renderScale).background {
                if style == .glass { RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).fill(Color(red: 0.07, green: 0.07, blue: 0.08).opacity(0.72)).overlay(RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).stroke(.white.opacity(0.14), lineWidth: 1 * renderScale)) }
                else if style == .neon { RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).stroke(accent.opacity(0.75), lineWidth: 1.5 * renderScale).padding(14 * renderScale) }
                else if style == .editorial { Rectangle().stroke(.black.opacity(0.65), lineWidth: 1 * renderScale).padding(14 * renderScale) }
            }.padding(style == .glass ? 16 * renderScale : 0)
        }
    }
}
struct SettingsView: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens
    var bottomInset: CGFloat = 96; var onOpenPosterStudio: (() -> Void)? = nil; var onOpenTasteDna: (() -> Void)? = nil
    private enum BackupStatus { case exported(Int), restored, invalid }
    @State private var showTasteDna = false; @State private var showBackupImporter = false; @State private var exportedBackupUrl: URL?; @State private var backupStatus: BackupStatus?
    var body: some View {
        SitaraTabScroll(bottomInset: bottomInset) {
            Text(store.t("nav_settings")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
            SitaraSectionBox(title: store.t("appearance"), tokens: tokens) {
                Text(store.t("theme_mode")).font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
                HStack(spacing: 8) { ForEach(SitaraThemeMode.allCases, id: \.self) { m in CarbonActionChip(title: store.t(m == .dark ? "theme_dark" : (m == .light ? "theme_light" : "theme_system")), isSelected: store.themeMode == m, fullWidth: true, identifier: "settings-theme-\(m.rawValue)", tokens: tokens) { store.themeMode = m } } }
                Text(store.t("surface_material")).font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
                HStack(spacing: 8) { ForEach(SurfaceMaterial.allCases, id: \.self) { m in CarbonActionChip(title: store.t(m == .liquidGlass ? "mat_glass" : (m == .studioMinimal ? "mat_minimal" : "mat_oled")), isSelected: store.material == m, fullWidth: true, identifier: "settings-material-\(m == .liquidGlass ? "glass" : (m == .studioMinimal ? "minimal" : "oled"))", tokens: tokens) { store.material = m } } }
            }
            SitaraSectionBox(title: store.t("palettes"), divide: true, tokens: tokens) { SitaraHRail(spacing: 10) { ForEach(SitaraPalette.allCases) { p in CarbonActionChip(title: paletteLabel(p), swatchColor: Color(argb: p.swatchHex), isSelected: store.palette == p, identifier: "settings-palette-\(p.rawValue)", tokens: tokens) { store.palette = p } } } }
            SitaraSectionBox(title: store.t("language"), divide: true, tokens: tokens) {
                HStack(spacing: 10) {
                    CarbonActionChip(title: store.language == .bn ? "English (ইংরেজি)" : "English", isSelected: store.language == .en, fullWidth: true, identifier: "settings-lang-en", accessibilityLabel: "English", tokens: tokens) { store.language = .en }
                    CarbonActionChip(title: "বাংলা", isSelected: store.language == .bn, fullWidth: true, identifier: "settings-lang-bn", accessibilityLabel: "বাংলা", tokens: tokens) { store.language = .bn }
                }
            }
            SitaraSectionBox(title: store.t("playback_audio"), divide: true, tokens: tokens) {
                settingsToggle(store.t("pure_bypass_title"), tokens.pureEmerald, "settings-pure-toggle", Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }))
                settingsToggle(store.t("sponsorblock_toggle"), tokens.accent, "settings-sponsorblock-toggle", store.bind(\.sponsorBlockEnabled))
                settingsToggle(store.t("transliteration"), tokens.accent, "settings-translit-toggle", store.bind(\.transliterationEnabled))
            }
            tasteDnaSection
            backupSection
            SitaraSectionBox(title: store.t("about_sitara"), divide: true, tokens: tokens) { Text(store.t("license_notice")).font(.caption).foregroundStyle(tokens.textSecondary) }
        }.sheet(isPresented: $showTasteDna) { TasteDnaSheet().environment(store).environment(\.sitaraTokens, tokens) }
            .fileImporter(isPresented: $showBackupImporter, allowedContentTypes: [.json]) { if case .success(let u) = $0 { let acc = u.startAccessingSecurityScopedResource(); defer { if acc { u.stopAccessingSecurityScopedResource() } }; if let d = try? Data(contentsOf: u) { backupStatus = store.importBackupJsonData(d) ? .restored : .invalid } } }
    }
    private func settingsToggle(_ title: String, _ tint: Color, _ id: String, _ isOn: Binding<Bool>) -> some View { CarbonToggleRow(isOn: isOn, tint: tint, identifier: id, accessibilityLabel: title) { Text(title).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary) } }
    private var tasteDnaSection: some View {
        let dna = store.sonicDnaReport
        return SitaraSectionBox(title: store.t("taste_dna"), divide: true, tokens: tokens) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(store.localizedDnaLabel(dna.archetype)).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                    Text("\(store.localizedDnaLabel(dna.chronotype)) · \(store.localizedDnaLabel(dna.soundSignature))").font(.caption).foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                CarbonPillButton(title: store.t("open_dna"), identifier: "settings-dna-btn", accessibilityLabel: store.t("taste_dna"), tokens: tokens) { if let onOpenTasteDna { onOpenTasteDna() } else { showTasteDna = true } }
            }
            if let onOpenPosterStudio {
                Button(action: onOpenPosterStudio) {
                    HStack {
                        Image(systemName: "square.and.arrow.up.on.square")
                        Text(store.t("poster_studio")).font(.subheadline.weight(.semibold))
                        Spacer()
                        Image(systemName: "chevron.right").font(.caption)
                    }.foregroundStyle(tokens.textPrimary).frame(minHeight: 44)
                }.buttonStyle(.plain)
            }
        }
    }
    private var backupSection: some View {
        SitaraSectionBox(title: store.t("backup_title"), divide: true, tokens: tokens) {
            Text(store.t("backup_sub")).font(.caption).foregroundStyle(tokens.textSecondary)
            HStack(spacing: 10) {
                CarbonPillButton(title: store.t("backup_export"), fullWidth: true, identifier: "settings-export-backup", tokens: tokens) { exportBackup() }
                CarbonPillButton(title: store.t("backup_import"), isProminent: false, fullWidth: true, identifier: "settings-import-backup", tokens: tokens) { showBackupImporter = true }
            }
            if let backupStatus {
                HStack {
                    Text(backupStatusLabel(backupStatus)).font(.caption.monospacedDigit()).foregroundStyle(tokens.pureEmerald)
                    Spacer()
                    if let exportedBackupUrl { ShareLink(item: exportedBackupUrl) { Image(systemName: "square.and.arrow.up").accessibilityHidden(true).frame(width: 44, height: 44) }.accessibilityLabel(store.t("share")) }
                }
            }
        }
    }
    private func paletteLabel(_ p: SitaraPalette) -> String { store.t(([.sitara: "pal_sitara", .saffronDusk: "pal_saffron", .lotus: "pal_lotus", .indigoInk: "pal_indigo", .harbour: "pal_harbour", .monsoon: "pal_monsoon", .teaGarden: "pal_tea"] as [SitaraPalette: String])[p]!) }
    private func backupStatusLabel(_ s: BackupStatus) -> String {
        switch s {
        case .exported(let b): "\(store.t("backup_exported")) · \(store.likedIds.count) / \(store.playlists.count) · \(max(1, b / 1024)) KB"
        case .restored: store.t("backup_restored")
        case .invalid: store.t("backup_invalid")
        }
    }
    private func exportBackup() { let d = store.exportBackupJsonData(); let u = FileManager.default.temporaryDirectory.appendingPathComponent("sitara-backup-v2.json"); _ = try? d.write(to: u, options: .atomic); exportedBackupUrl = u; backupStatus = .exported(d.count) }
}
struct TasteDnaSheet: View {
    @Environment(SitaraStore.self) private var store; @Environment(\.sitaraTokens) private var tokens; @Environment(\.dismiss) private var dismiss
    var body: some View {
        let r = store.sonicDnaReport
        SitaraModalShell(title: store.t("taste_dna"), dismissLabel: store.t("done"), cancel: false, tokens: tokens, dismiss: dismiss) {
            VStack(alignment: .leading, spacing: 18) {
                VStack(spacing: 10) {
                    SitaraOrbitalMark().frame(width: 44, height: 44).foregroundStyle(tokens.signalGold)
                    Text(store.localizedDnaLabel(r.archetype)).font(.title.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                    Text("\(store.localizedDnaLabel(r.chronotype)) · \(store.localizedDnaLabel(r.soundSignature))").font(.subheadline).foregroundStyle(tokens.textSecondary)
                }.frame(maxWidth: .infinity).padding(22).carbonSurface(tokens, radius: 18, elevated: true)
                HStack(spacing: 10) { ForEach([(store.t("dna_plays"), "\(r.totalPlays)"), (store.t("dna_diversity"), "\(r.diversityScore)%"), (store.t("dna_pure"), "\(r.pureRatioPct)%")], id: \.0) { dnaTile($0.0, $0.1) } }
                if !r.topArtists.isEmpty {
                    SitaraSectionBox(title: store.t("dna_top_artists"), spacing: 8, tokens: tokens) {
                        ForEach(Array(r.topArtists.enumerated()), id: \.offset) { idx, item in
                            SitaraKvRow("\(idx + 1). \(item.name)", "\(item.plays)", lColor: tokens.textPrimary, rColor: tokens.textSecondary, lFont: .subheadline.weight(.semibold), rFont: .caption.monospacedDigit().weight(.bold)).padding(.vertical, 6)
                            if idx < r.topArtists.count - 1 { CarbonHairlineDivider(tokens: tokens) }
                        }
                    }.padding(16).carbonSurface(tokens, radius: 16)
                }
            }
        }.accessibilityElement(children: .contain).accessibilityIdentifier("taste-dna-sheet")
    }
    private func dnaTile(_ l: String, _ v: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(l).font(.caption2.weight(.semibold)).foregroundStyle(tokens.textMuted)
            Text(v).font(.title3.monospacedDigit().weight(.heavy)).foregroundStyle(tokens.textPrimary)
        }.frame(maxWidth: .infinity, alignment: .leading).padding(12).carbonSurface(tokens, radius: 14, elevated: true)
    }
}
private extension SitaraStore {
    func bind<T>(_ kp: ReferenceWritableKeyPath<SitaraStore, T>) -> Binding<T> { Binding(get: { self[keyPath: kp] }, set: { self[keyPath: kp] = $0 }) }
    func dblBind(_ kp: ReferenceWritableKeyPath<SitaraStore, Float>) -> Binding<Double> { Binding(get: { Double(self[keyPath: kp]) }, set: { self[keyPath: kp] = Float($0) }) }
    func localizedDnaLabel(_ raw: String) -> String {
        guard language == .bn else { return raw }
        return ["fresh canvas": "নতুন ক্যানভাস", "bass architect": "বেস আর্কিটেক্ট", "soundstage voyager": "সাউন্ডস্টেজ অভিযাত্রী", "midnight audiophile": "মধ্যরাতের শ্রোতা", "nocturne listener": "রাতের সুরসাধক", "deep explorer": "গভীর অনুসন্ধানী", "devoted purist": "নিবেদিত বিশুদ্ধবাদী", "solar voyager": "প্রভাতী অভিযাত্রী", "acoustic purist": "অ্যাকুস্টিক বিশুদ্ধবাদী", "harmonic curator": "হারমোনিক সংগ্রাহক", "uncharted": "অনির্ধারিত", "dawn listener": "ভোরের শ্রোতা", "daytime flow": "দিনের প্রবাহ", "golden hour": "গোধূলিবেলা", "night owl": "রাতজাগা শ্রোতা", "studio flat": "স্টুডিও ফ্ল্যাট", "spatial stage": "স্পেশাল স্টেজ", "bass-sculpted": "বেস-সমৃদ্ধ", "airy & crisp": "স্বচ্ছ ও উজ্জ্বল", "vocal focus": "ভোকাল ফোকাস", "late-night soft": "গভীর রাতের কোমল", "custom contour": "কাস্টম টিউনিং"][raw.lowercased()] ?? raw
    }
}
