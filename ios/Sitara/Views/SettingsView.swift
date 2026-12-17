import SwiftUI
import UniformTypeIdentifiers

/// Appearance, Material, Palette, Language (EN/BN), Backup v2 JSON, and Zero-Cloud Taste DNA settings.
struct SettingsView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96
    var onOpenPosterStudio: (() -> Void)? = nil
    var onOpenTasteDna: (() -> Void)? = nil

    @State private var showTasteDna = false
    @State private var showBackupImporter = false
    @State private var exportedBackupUrl: URL?
    @State private var backupSummaryText: String?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text(store.l("nav_settings", en: "Settings", bn: "সেটিংস"))
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(tokens.textPrimary)

                appearanceSection
                palettesSection
                languageSection
                audioPreferencesSection
                tasteDnaSection
                backupSection
                aboutSection
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .sheet(isPresented: $showTasteDna) {
            TasteDnaSheet()
                .environment(store)
                .environment(\.sitaraTokens, tokens)
        }
        .fileImporter(
            isPresented: $showBackupImporter,
            allowedContentTypes: [.json]
        ) { result in
            if case .success(let url) = result {
                let accessed = url.startAccessingSecurityScopedResource()
                defer { if accessed { url.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: url) {
                    let ok = store.importBackupJsonData(data)
                    backupSummaryText = ok
                        ? store.l("backup_restored", en: "Backup restored cleanly.", bn: "ব্যাকআপ সফলভাবে রিস্টোর হয়েছে।")
                        : store.l("backup_invalid", en: "Invalid or unsupported backup file.", bn: "ব্যাকআপ ফাইলটি সঠিক নয়।")
                }
            }
        }
    }

    private var appearanceSection: some View {
        settingsCard(title: store.l("appearance", en: "Appearance", bn: "চেহারা")) {
            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("theme_mode", en: "Theme Mode", bn: "থিম মোড"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.textSecondary)

                HStack(spacing: 8) {
                    themeChip(.dark, id: "dark", title: store.l("theme_dark", en: "Dark", bn: "ডার্ক"))
                    themeChip(.light, id: "light", title: store.l("theme_light", en: "Light", bn: "লাইট"))
                    themeChip(.system, id: "system", title: store.l("theme_system", en: "System", bn: "সিস্টেম"))
                }
            }

            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("surface_material", en: "Surface Material", bn: "সারফেস মেটেরিয়াল"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.textSecondary)

                HStack(spacing: 8) {
                    materialChip(.liquidGlass, id: "glass", title: store.l("mat_glass", en: "Glass", bn: "গ্লাস"))
                    materialChip(.studioMinimal, id: "minimal", title: store.l("mat_minimal", en: "Minimal", bn: "মিনিমাল"))
                    materialChip(.pureOled, id: "oled", title: store.l("mat_oled", en: "OLED", bn: "পিওর OLED"))
                }
            }
        }
    }

    private var palettesSection: some View {
        settingsCard(title: store.l("palettes", en: "Sitara Palettes", bn: "Sitara প্যালেট")) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(SitaraPalette.allCases, id: \.self) { palette in
                        let isSelected = store.palette == palette
                        Button {
                            store.palette = palette
                        } label: {
                            HStack(spacing: 8) {
                                Circle()
                                    .fill(Color(argb: palette.swatchHex))
                                    .frame(width: 16, height: 16)
                                    .overlay(Circle().stroke(tokens.hairline, lineWidth: 0.75))
                                Text(paletteLabel(palette))
                                    .font(.caption.weight(isSelected ? .bold : .medium))
                                    .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                            }
                            .padding(.horizontal, 14)
                            .frame(minHeight: 44)
                            .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("settings-palette-\(palette.rawValue)")
                        .accessibilityLabel(paletteLabel(palette))
                    }
                }
            }
        }
    }

    private var languageSection: some View {
        settingsCard(title: store.l("language", en: "Language", bn: "ভাষা")) {
            HStack(spacing: 10) {
                Button {
                    store.language = .en
                } label: {
                    Text(store.language == .bn ? "English (ইংরেজি)" : "English")
                        .font(.subheadline.weight(store.language == .en ? .bold : .medium))
                        .foregroundStyle(store.language == .en ? tokens.onAccent : tokens.textPrimary)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(store.language == .en ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("settings-lang-en")
                .accessibilityLabel("English")

                Button {
                    store.language = .bn
                } label: {
                    Text("বাংলা")
                        .font(.subheadline.weight(store.language == .bn ? .bold : .medium))
                        .foregroundStyle(store.language == .bn ? tokens.onAccent : tokens.textPrimary)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(store.language == .bn ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("settings-lang-bn")
                .accessibilityLabel("বাংলা")
            }
        }
    }

    private var audioPreferencesSection: some View {
        settingsCard(title: store.l("playback_audio", en: "Audio & Playback", bn: "অডিও ও প্লেব্যাক")) {
            Toggle(
                isOn: Binding(
                    get: { store.pureBypass },
                    set: { if $0 != store.pureBypass { store.togglePureBypass() } }
                )
            ) {
                Text(store.l("pure_direct", en: "Pure Direct Bypass", bn: "পিওর ডাইরেক্ট বাইপাস"))
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(tokens.textPrimary)
            }
            .tint(tokens.pureEmerald)

            Toggle(
                isOn: Binding(
                    get: { store.sponsorBlockEnabled },
                    set: { store.sponsorBlockEnabled = $0 }
                )
            ) {
                Text(store.l("sponsorblock_toggle", en: "SponsorBlock Auto-Skip", bn: "SponsorBlock স্বয়ংক্রিয় স্কিপ"))
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(tokens.textPrimary)
            }
            .tint(tokens.accent)

            Toggle(
                isOn: Binding(
                    get: { store.transliterationEnabled },
                    set: { store.transliterationEnabled = $0 }
                )
            ) {
                Text(store.l("transliteration", en: "Offline Transliteration", bn: "অফলাইন লিপ্যন্তর"))
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(tokens.textPrimary)
            }
            .tint(tokens.accent)
        }
    }

    private var tasteDnaSection: some View {
        settingsCard(title: store.l("taste_dna", en: "Zero-Cloud Taste DNA", bn: "জিরো-ক্লাউড টেস্ট ডিএনএ")) {
            let dna = store.sonicDnaReport
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(localizedDnaLabel(dna.archetype))
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                    Text("\(localizedDnaLabel(dna.chronotype)) · \(localizedDnaLabel(dna.soundSignature))")
                        .font(.caption)
                        .foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                Button {
                    if let onOpenTasteDna {
                        onOpenTasteDna()
                    } else {
                        showTasteDna = true
                    }
                } label: {
                    Text(store.l("open_dna", en: "Inspect", bn: "দেখুন"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tokens.onAccent)
                        .padding(.horizontal, 14)
                        .frame(minHeight: 44)
                        .background(tokens.accent, in: Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("settings-dna-btn")
                .accessibilityLabel(store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ"))
            }

            if let onOpenPosterStudio {
                Button(action: onOpenPosterStudio) {
                    HStack {
                        Image(systemName: "square.and.arrow.up.on.square")
                        Text(store.l("poster_studio", en: "Lyrics Poster Studio", bn: "লিরিকস পোস্টার স্টুডিও"))
                            .font(.subheadline.weight(.semibold))
                        Spacer()
                        Image(systemName: "chevron.right")
                            .font(.caption)
                    }
                    .foregroundStyle(tokens.textPrimary)
                    .frame(minHeight: 44)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var backupSection: some View {
        settingsCard(title: store.l("backup_title", en: "Library Backup (JSON v2)", bn: "লাইব্রেরি ব্যাকআপ (JSON)")) {
            Text(store.l("backup_sub", en: "Export or restore likes, playlists, history, and settings.", bn: "পছন্দ, প্লেলিস্ট, ইতিহাস ও সেটিংস এক্সপোর্ট বা রিস্টোর করুন।"))
                .font(.caption)
                .foregroundStyle(tokens.textSecondary)

            HStack(spacing: 10) {
                Button {
                    exportBackup()
                } label: {
                    Text(store.l("backup_export", en: "Export JSON", bn: "ব্যাকআপ এক্সপোর্ট"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tokens.onAccent)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(tokens.accent, in: Capsule())
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("settings-export-backup")
                .accessibilityLabel(store.l("backup_export", en: "Export Backup", bn: "ব্যাকআপ এক্সপোর্ট"))

                Button {
                    showBackupImporter = true
                } label: {
                    Text(store.l("backup_import", en: "Restore JSON", bn: "ব্যাকআপ ইমপোর্ট"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                        .frame(maxWidth: .infinity, minHeight: 44)
                        .background(tokens.elevatedSurface, in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("settings-import-backup")
                .accessibilityLabel(store.l("backup_import", en: "Import Backup", bn: "ব্যাকআপ ইমপোর্ট"))
            }

            if let backupSummaryText {
                HStack {
                    Text(backupSummaryText)
                        .font(.caption.monospacedDigit())
                        .foregroundStyle(tokens.pureEmerald)
                    Spacer()
                    if let exportedBackupUrl {
                        ShareLink(item: exportedBackupUrl) {
                            Image(systemName: "square.and.arrow.up")
                                .frame(width: 44, height: 44)
                        }
                    }
                }
            }
        }
    }

    private var aboutSection: some View {
        settingsCard(title: store.l("about_sitara", en: "Sitara v7.0.0", bn: "Sitara v7.0.0")) {
            Text(store.l("license_notice", en: "Open source under GNU GPL-3.0 · Zero cloud telemetry · Rust Core DSP.", bn: "GNU GPL-3.0 মুক্ত উৎস · কোনো ক্লাউড ট্র্যাকিং নেই · Rust Core DSP।"))
                .font(.caption)
                .foregroundStyle(tokens.textSecondary)
        }
    }

    private func themeChip(_ mode: SitaraThemeMode, id: String, title: String) -> some View {
        let isSelected = store.themeMode == mode
        return Button {
            store.themeMode = mode
        } label: {
            Text(title)
                .font(.caption.weight(isSelected ? .bold : .medium))
                .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("settings-theme-\(id)")
        .accessibilityLabel(title)
    }

    private func materialChip(_ mat: SurfaceMaterial, id: String, title: String) -> some View {
        let isSelected = store.material == mat
        return Button {
            store.material = mat
        } label: {
            Text(title)
                .font(.caption.weight(isSelected ? .bold : .medium))
                .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                .frame(maxWidth: .infinity, minHeight: 44)
                .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("settings-material-\(id)")
        .accessibilityLabel(title)
    }

    private func paletteLabel(_ palette: SitaraPalette) -> String {
        switch palette {
        case .sitara: return store.l("pal_sitara", en: "Carbon", bn: "কার্বন")
        case .saffronDusk: return store.l("pal_saffron", en: "Amber", bn: "জাফরান")
        case .lotus: return store.l("pal_lotus", en: "Lotus", bn: "পদ্ম")
        case .indigoInk: return store.l("pal_indigo", en: "Indigo", bn: "নীল কালি")
        case .harbour: return store.l("pal_harbour", en: "Harbour", bn: "বন্দর")
        case .monsoon: return store.l("pal_monsoon", en: "Monsoon", bn: "বর্ষা")
        case .teaGarden: return store.l("pal_tea", en: "Tea", bn: "চা বাগান")
        }
    }

    private func localizedDnaLabel(_ raw: String) -> String {
        guard store.language == .bn else { return raw }
        switch raw.lowercased() {
        case "fresh canvas": return "নতুন ক্যানভাস"
        case "bass architect": return "বেস আর্কিটেক্ট"
        case "soundstage voyager": return "সাউন্ডস্টেজ অভিযাত্রী"
        case "midnight audiophile": return "মধ্যরাতের শ্রোতা"
        case "nocturne listener": return "রাতের সুরসাধক"
        case "deep explorer": return "গভীর অনুসন্ধানী"
        case "devoted purist": return "নিবেদিত বিশুদ্ধবাদী"
        case "solar voyager": return "প্রভাতী অভিযাত্রী"
        case "acoustic purist": return "অ্যাকুস্টিক বিশুদ্ধবাদী"
        case "harmonic curator": return "হারমোনিক সংগ্রাহক"
        case "uncharted": return "অনির্ধারিত"
        case "dawn listener": return "ভোরের শ্রোতা"
        case "daytime flow": return "দিনের প্রবাহ"
        case "golden hour": return "গোধূলিবেলা"
        case "night owl": return "রাতজাগা শ্রোতা"
        case "studio flat": return "স্টুডিও ফ্ল্যাট"
        case "spatial stage": return "স্পেশাল স্টেজ"
        case "bass-sculpted": return "বেস-সমৃদ্ধ"
        case "airy & crisp": return "স্বচ্ছ ও উজ্জ্বল"
        case "vocal focus": return "ভোকাল ফোকাস"
        case "late-night soft": return "গভীর রাতের কোমল"
        case "custom contour": return "কাস্টম টিউনিং"
        default: return raw
        }
    }

    private func settingsCard<Content: View>(title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title)
                .font(.headline.weight(.bold))
                .foregroundStyle(tokens.textPrimary)
            content()
        }
        .padding(16)
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(tokens.surface.opacity(0.92), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private func exportBackup() {
        let data = store.exportBackupJsonData()
        let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("sitara-backup-v2.json")
        try? data.write(to: outUrl, options: .atomic)
        exportedBackupUrl = outUrl
        backupSummaryText = "\(store.l("backup_exported", en: "Exported v2 JSON", bn: "ব্যাকআপ JSON প্রস্তুত")) · \(store.likedIds.count) / \(store.playlists.count) · \(max(1, data.count / 1024)) KB"
    }
}

/// Zero-cloud Sonic Taste DNA sheet computed entirely on-device from local listening telemetry.
struct TasteDnaSheet: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let report = store.sonicDnaReport
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 18) {
                    VStack(spacing: 10) {
                        SitaraOrbitalMark()
                            .frame(width: 44, height: 44)
                            .foregroundStyle(tokens.signalGold)
                        Text(report.archetype)
                            .font(.title.weight(.heavy))
                            .foregroundStyle(tokens.textPrimary)
                        Text("\(report.chronotype) · \(report.soundSignature)")
                            .font(.subheadline)
                            .foregroundStyle(tokens.textSecondary)
                    }
                    .frame(maxWidth: .infinity)
                    .padding(22)
                    .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 18, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 18, style: .continuous).stroke(tokens.hairline, lineWidth: 1))

                    HStack(spacing: 10) {
                        dnaStatTile(
                            label: store.l("dna_plays", en: "PLAYS", bn: "মোট প্লে"),
                            value: "\(report.totalPlays)"
                        )
                        dnaStatTile(
                            label: store.l("dna_diversity", en: "DIVERSITY", bn: "বৈচিত্র্য"),
                            value: "\(report.diversityScore)%"
                        )
                        dnaStatTile(
                            label: store.l("dna_pure", en: "PURE RATIO", bn: "পিওর অনুপাত"),
                            value: "\(report.pureRatioPct)%"
                        )
                    }

                    if !report.topArtists.isEmpty {
                        VStack(alignment: .leading, spacing: 10) {
                            Text(store.l("dna_top_artists", en: "Top Artists", bn: "শীর্ষ শিল্পী"))
                                .font(.headline.weight(.bold))
                                .foregroundStyle(tokens.textPrimary)

                            ForEach(Array(report.topArtists.enumerated()), id: \.offset) { idx, item in
                                HStack {
                                    Text("\(idx + 1). \(item.name)")
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(tokens.textPrimary)
                                    Spacer()
                                    Text("\(item.plays)")
                                        .font(.caption.monospacedDigit().weight(.bold))
                                        .foregroundStyle(tokens.textSecondary)
                                }
                                .padding(.vertical, 4)
                            }
                        }
                        .padding(16)
                        .background(tokens.surface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
                    }
                }
                .padding(20)
            }
            .background(tokens.background.ignoresSafeArea())
            .navigationTitle(store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(store.l("done", en: "Done", bn: "সম্পন্ন")) {
                        dismiss()
                    }
                }
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("taste-dna-sheet")
    }

    private func dnaStatTile(label: String, value: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label)
                .font(.caption2.weight(.bold))
                .foregroundStyle(tokens.textMuted)
            Text(value)
                .font(.title3.monospacedDigit().weight(.heavy))
                .foregroundStyle(tokens.textPrimary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(12)
        .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }
}
