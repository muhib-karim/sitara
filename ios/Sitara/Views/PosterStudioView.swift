import SwiftUI
import UIKit

enum PosterCardStyle: String, CaseIterable, Identifiable {
    case glass, vinyl, editorial, neon
    var id: String { rawValue }
    @MainActor func title(in store: SitaraStore) -> String {
        switch self {
        case .glass: store.l("poster_glass", en: "Liquid glass", bn: "লিকুইড গ্লাস")
        case .vinyl: store.l("poster_vinyl", en: "Vinyl", bn: "ভিনাইল")
        case .editorial: store.l("poster_editorial", en: "Editorial", bn: "এডিটোরিয়াল")
        case .neon: store.l("poster_neon", en: "Neon mesh", bn: "নিয়ন মেশ")
        }
    }
}

enum PosterAspectRatio: String, CaseIterable, Identifiable {
    case ratio4x5 = "4x5", ratio9x16 = "9x16"
    var id: String { rawValue }
    var label: String { self == .ratio4x5 ? "4:5" : "9:16" }
    var pixelSize: CGSize { self == .ratio4x5 ? CGSize(width: 1080, height: 1350) : CGSize(width: 1080, height: 1920) }
}

/// 4-style 1080x1350 / 1080x1920 editorial lyrics poster studio powered by SwiftUI ImageRenderer.
struct PosterStudioView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss

    @State private var style: PosterCardStyle = .glass
    @State private var aspect: PosterAspectRatio = .ratio4x5
    @State private var selectedIndices: [Int] = [0, 1]
    @State private var includeTranslit = true
    @State private var exportedUrl: URL?
    @State private var exportStatus: String?

    private var chosenLines: [(text: String, rom: String)] {
        let track = store.currentTrack ?? store.tracks.first, lyrics = store.activeLyrics
        guard !lyrics.isEmpty else { return [(track.map { "\($0.title) · \($0.artist)" } ?? "Sitara Studio", "")] }
        let valid = selectedIndices.filter { (0..<lyrics.count).contains($0) }.sorted().prefix(4)
        return (valid.isEmpty ? [0] : Array(valid)).map { idx in
            let line = lyrics[idx], rom = includeTranslit ? store.transliterated(line) : ""
            return (line.text, rom == line.text ? "" : rom)
        }
    }

    var body: some View {
        let track = store.currentTrack ?? store.tracks.first
        let title = track?.title ?? "Sitara Studio", artist = track?.artist ?? "Sitara"
        let album = track?.album ?? "Studio Edition", isRtl = track?.isRtl ?? false

        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    PosterCardRenderView(title: title, artist: artist, album: album, coverAsset: track?.coverAsset,
                                         artworkUrl: track?.artworkUrl, lines: chosenLines, style: style, isRtl: isRtl, accent: tokens.accent)
                        .aspectRatio(aspect.pixelSize.width / aspect.pixelSize.height, contentMode: .fit)
                        .frame(maxWidth: 320).clipShape(RoundedRectangle(cornerRadius: 18, style: .continuous))
                        .shadow(color: .black.opacity(0.35), radius: 18, y: 8).frame(maxWidth: .infinity)

                    VStack(alignment: .leading, spacing: 8) {
                        CarbonSectionHeader(title: store.l("poster_style", en: "Card style", bn: "কার্ড ধরন"), compact: true, tokens: tokens)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(PosterCardStyle.allCases) { item in
                                    CarbonActionChip(title: item.title(in: store), isSelected: style == item,
                                                     identifier: "poster-style-\(item.id)", tokens: tokens) { style = item }
                                }
                            }
                        }
                    }

                    VStack(alignment: .leading, spacing: 8) {
                        CarbonSectionHeader(title: store.l("poster_aspect", en: "Aspect ratio", bn: "আকার"), compact: true, tokens: tokens)
                        HStack(spacing: 10) {
                            ForEach(PosterAspectRatio.allCases) { ratio in
                                CarbonActionChip(title: "\(ratio.label) (\(Int(ratio.pixelSize.width))×\(Int(ratio.pixelSize.height)))",
                                                 isSelected: aspect == ratio, fullWidth: true,
                                                 identifier: "poster-aspect-\(ratio.id)", accessibilityLabel: ratio.label, tokens: tokens) { aspect = ratio }
                            }
                        }
                    }

                    linePickerSection

                    CarbonToggleRow(isOn: $includeTranslit, tint: tokens.accent, identifier: "poster-translit-toggle",
                                    accessibilityLabel: store.l("include_translit", en: "Include transliteration", bn: "লিপ্যন্তর দেখান")) {
                        Text(store.l("include_translit", en: "Include transliteration", bn: "লিপ্যন্তর দেখান"))
                            .font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                    }
                    .padding(.horizontal, 14).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)

                    HStack(spacing: 12) {
                        CarbonPillButton(title: store.l("poster_export", en: "Export PNG", bn: "PNG এক্সপোর্ট"),
                                         icon: "photo.badge.arrow.down", fullWidth: true, minHeight: 48,
                                         identifier: "poster-export-btn", tokens: tokens) {
                            renderAndExportPng(title: title, artist: artist, album: album,
                                               coverAsset: track?.coverAsset, artworkUrl: track?.artworkUrl, isRtl: isRtl)
                        }
                        if let exportedUrl {
                            ShareLink(item: exportedUrl) {
                                Image(systemName: "square.and.arrow.up").font(.subheadline.weight(.bold))
                                    .foregroundStyle(tokens.textPrimary).frame(width: 48, height: 48)
                                    .background(tokens.elevatedSurface, in: Circle()).overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
                            }
                            .accessibilityLabel(store.l("share_poster", en: "Share PNG", bn: "শেয়ার করুন"))
                        }
                    }

                    if let exportStatus { Text(exportStatus).font(.caption.weight(.medium)).foregroundStyle(tokens.pureEmerald) }
                }
                .padding(20)
            }
            .background(tokens.background.ignoresSafeArea())
            .navigationTitle(store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button(store.l("close", en: "Close", bn: "বন্ধ করুন")) { dismiss() } } }
            .onAppear {
                let ai = max(0, store.activeLyricIndex), total = store.activeLyrics.count
                selectedIndices = total >= 2 ? (ai + 1 < total ? [ai, ai + 1] : [max(0, ai - 1), ai]) : [0]
                includeTranslit = store.transliterationEnabled
            }
        }
    }

    private var linePickerSection: some View {
        VStack(alignment: .leading, spacing: 8) {
            CarbonSectionHeader(title: store.l("poster_lines", en: "Select 1 to 4 lines", bn: "১ থেকে ৪টি লাইন বাছুন"),
                                trailing: "\(selectedIndices.count) / 4", compact: true, tokens: tokens)
            if store.activeLyrics.isEmpty {
                Text(store.l("no_lyrics_loaded", en: "No synced lyrics loaded for this track.", bn: "এই গানের জন্য কোনো সিঙ্কড লিরিকস নেই।"))
                    .font(.caption).foregroundStyle(tokens.textMuted)
            } else {
                LazyVStack(spacing: 6) {
                    ForEach(Array(store.activeLyrics.prefix(16).enumerated()), id: \.offset) { idx, line in
                        let sel = selectedIndices.contains(idx)
                        Button {
                            if let pos = selectedIndices.firstIndex(of: idx) { if selectedIndices.count > 1 { selectedIndices.remove(at: pos) } }
                            else { if selectedIndices.count >= 4 { selectedIndices.removeFirst() }; selectedIndices.append(idx) }
                        } label: {
                            HStack(spacing: 10) {
                                Image(systemName: sel ? "checkmark.circle.fill" : "circle").foregroundStyle(sel ? tokens.accent : tokens.textMuted)
                                Text(line.text).font(.caption.weight(.medium)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                Spacer()
                            }
                            .padding(.horizontal, 12).frame(minHeight: 44)
                            .background(tokens.elevatedSurface.opacity(sel ? 0.95 : 0.6), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(sel ? tokens.accent.opacity(0.45) : tokens.hairline, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }

    @MainActor
    private func renderAndExportPng(title: String, artist: String, album: String, coverAsset: String?, artworkUrl: String?, isRtl: Bool) {
        let size = aspect.pixelSize
        let card = PosterCardRenderView(title: title, artist: artist, album: album, coverAsset: coverAsset, artworkUrl: artworkUrl,
                                        lines: chosenLines, style: style, isRtl: isRtl, accent: tokens.accent, renderScale: 3.0)
            .frame(width: size.width, height: size.height)
        let renderer = ImageRenderer(content: card); renderer.scale = 1.0
        guard let data = renderer.uiImage?.pngData() else { exportStatus = store.l("export_failed", en: "Could not render PNG.", bn: "PNG তৈরি করা যায়নি।"); return }
        let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("sitara-poster-\(style.rawValue)-\(aspect.rawValue).png")
        do { try data.write(to: outUrl, options: .atomic); exportedUrl = outUrl; exportStatus = "\(Int(size.width))×\(Int(size.height)) PNG · \(data.count / 1024) KB" }
        catch { exportStatus = error.localizedDescription }
    }
}

private struct PosterCardRenderView: View {
    let title, artist, album: String; let coverAsset, artworkUrl: String?
    let lines: [(text: String, rom: String)]; let style: PosterCardStyle; let isRtl: Bool; let accent: Color; var renderScale: CGFloat = 1.0
    private var isPaper: Bool { style == .editorial }
    private var inkPrimary: Color { isPaper ? Color(red: 0.07, green: 0.07, blue: 0.08) : Color(red: 0.96, green: 0.96, blue: 0.97) }
    private var inkSecondary: Color { isPaper ? .black.opacity(0.62) : .white.opacity(0.68) }

    var body: some View {
        ZStack {
            if isPaper {
                LinearGradient(colors: [Color(red: 0.96, green: 0.96, blue: 0.95), Color(red: 0.92, green: 0.91, blue: 0.89)],
                               startPoint: .topLeading, endPoint: .bottomTrailing)
            } else {
                LinearGradient(colors: [Color(red: 0.08, green: 0.08, blue: 0.10), Color(red: 0.03, green: 0.03, blue: 0.04)],
                               startPoint: .topLeading, endPoint: .bottomTrailing)
                RadialGradient(colors: [accent.opacity(style == .neon ? 0.55 : 0.34), .clear],
                               center: .topLeading, startRadius: 10, endRadius: 340 * renderScale)
            }

            VStack(alignment: .leading, spacing: 18 * renderScale) {
                headerBlock
                Spacer(minLength: 8 * renderScale)
                VStack(alignment: isRtl ? .trailing : .leading, spacing: 12 * renderScale) {
                    ForEach(Array(lines.enumerated()), id: \.offset) { _, item in
                        VStack(alignment: isRtl ? .trailing : .leading, spacing: 4 * renderScale) {
                            Text(item.text).font(.system(size: [26, 26, 22, 19, 16][min(lines.count, 4)] * renderScale, weight: .heavy))
                                .foregroundStyle(inkPrimary).multilineTextAlignment(isRtl ? .trailing : .leading)
                            if !item.rom.isEmpty {
                                Text(item.rom).font(.system(size: 11 * renderScale, weight: .medium))
                                    .foregroundStyle(inkSecondary).multilineTextAlignment(isRtl ? .trailing : .leading)
                            }
                        }
                    }
                }
                .frame(maxWidth: .infinity, alignment: isRtl ? .trailing : .leading)
                .environment(\.layoutDirection, isRtl ? .rightToLeft : .leftToRight)
                Spacer(minLength: 8 * renderScale)
                VStack(spacing: 8 * renderScale) {
                    Rectangle().fill((isPaper ? Color.black : .white).opacity(0.14)).frame(height: 1 * renderScale)
                    HStack {
                        VStack(alignment: .leading, spacing: 2 * renderScale) {
                            Text("Sitara Studio · 2026").font(.system(size: 10 * renderScale, weight: .bold)).foregroundStyle(inkPrimary)
                            Text("\(artist) · \(album)").font(.system(size: 8.5 * renderScale, weight: .medium)).foregroundStyle(inkSecondary).lineLimit(1)
                        }
                        Spacer()
                        SitaraOrbitalMark().frame(width: 18 * renderScale, height: 18 * renderScale).foregroundStyle(inkPrimary)
                    }
                }
            }
            .padding(24 * renderScale)
            .background {
                if style == .glass {
                    RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).fill(Color(red: 0.07, green: 0.07, blue: 0.08).opacity(0.72))
                        .overlay(RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).stroke(.white.opacity(0.14), lineWidth: 1 * renderScale))
                } else if style == .neon {
                    RoundedRectangle(cornerRadius: 16 * renderScale, style: .continuous).stroke(accent.opacity(0.75), lineWidth: 1.5 * renderScale).padding(14 * renderScale)
                } else if style == .editorial {
                    Rectangle().stroke(.black.opacity(0.65), lineWidth: 1 * renderScale).padding(14 * renderScale)
                }
            }
            .padding(style == .glass ? 16 * renderScale : 0)
        }
    }

    private var headerBlock: some View {
        HStack(spacing: 12 * renderScale) {
            ZStack {
                if style == .vinyl {
                    Circle().fill(.black).frame(width: 56 * renderScale, height: 56 * renderScale)
                        .overlay(Circle().stroke(.white.opacity(0.2), lineWidth: 1 * renderScale)).offset(x: 24 * renderScale)
                }
                TrackArtworkView(coverAsset: coverAsset, artworkUrl: artworkUrl, paletteColors: [accent, Color(white: 0.2), Color(white: 0.06)],
                                 size: 56 * renderScale, cornerRadius: 8 * renderScale)
            }
            .padding(.trailing, style == .vinyl ? 22 * renderScale : 0)
            VStack(alignment: .leading, spacing: 3 * renderScale) {
                if style == .editorial || style == .vinyl {
                    Text(style == .vinyl ? "33 rpm edition" : "Archival edition").font(.system(size: 8.5 * renderScale, weight: .semibold)).foregroundStyle(inkSecondary)
                }
                Text(title).font(.system(size: 14 * renderScale, weight: .heavy)).foregroundStyle(inkPrimary).lineLimit(1)
                Text(artist).font(.system(size: 11 * renderScale, weight: .medium)).foregroundStyle(inkSecondary).lineLimit(1)
            }
            Spacer()
        }
    }
}
