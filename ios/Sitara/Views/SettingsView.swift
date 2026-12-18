import SwiftUI
import UniformTypeIdentifiers

/// Appearance, Material, Palette, Language (EN/BN), Backup v2 JSON, and Zero-Cloud Taste DNA settings.
struct SettingsView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96
    var onOpenPosterStudio: (() -> Void)? = nil
    var onOpenTasteDna: (() -> Void)? = nil

    private enum BackupStatus { case exported(Int), restored, invalid }

    @State private var showTasteDna = false
    @State private var showBackupImporter = false
    @State private var exportedBackupUrl: URL?
    @State private var backupStatus: BackupStatus?

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text(store.l("nav_settings", en: "Settings", bn: "সেটিংস")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                appearanceSection
                CarbonHairlineDivider(tokens: tokens)
                palettesSection
                CarbonHairlineDivider(tokens: tokens)
                languageSection
                CarbonHairlineDivider(tokens: tokens)
                audioPreferencesSection
                CarbonHairlineDivider(tokens: tokens)
                tasteDnaSection
                CarbonHairlineDivider(tokens: tokens)
                backupSection
                CarbonHairlineDivider(tokens: tokens)
                sectionBlock(store.l("about_sitara", en: "Sitara v7.0.0", bn: "সিতারা v7.0.0")) {
                    Text(store.l("license_notice", en: "Open source under GNU GPL-3.0 · Zero cloud telemetry · Rust Core DSP.", bn: "GNU GPL-3.0 মুক্ত উৎস · কোনো ক্লাউড ট্র্যাকিং নেই · Rust Core DSP।"))
                        .font(.caption).foregroundStyle(tokens.textSecondary)
                }
            }
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .sheet(isPresented: $showTasteDna) { TasteDnaSheet().environment(store).environment(\.sitaraTokens, tokens) }
        .fileImporter(isPresented: $showBackupImporter, allowedContentTypes: [.json]) { result in
            if case .success(let url) = result {
                let acc = url.startAccessingSecurityScopedResource(); defer { if acc { url.stopAccessingSecurityScopedResource() } }
                if let data = try? Data(contentsOf: url) {
                    backupStatus = store.importBackupJsonData(data) ? .restored : .invalid
                }
            }
        }
    }

    private var appearanceSection: some View {
        sectionBlock(store.l("appearance", en: "Appearance", bn: "চেহারা")) {
            Text(store.l("theme_mode", en: "Theme mode", bn: "থিম মোড")).font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
            HStack(spacing: 8) {
                ForEach(SitaraThemeMode.allCases, id: \.self) { mode in
                    let title = mode == .dark ? store.l("theme_dark", en: "Dark", bn: "ডার্ক")
                        : (mode == .light ? store.l("theme_light", en: "Light", bn: "লাইট") : store.l("theme_system", en: "System", bn: "সিস্টেম"))
                    CarbonActionChip(title: title, isSelected: store.themeMode == mode, fullWidth: true,
                                     identifier: "settings-theme-\(mode.rawValue)", tokens: tokens) { store.themeMode = mode }
                }
            }
            Text(store.l("surface_material", en: "Surface material", bn: "সারফেস মেটেরিয়াল")).font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
            HStack(spacing: 8) {
                ForEach(SurfaceMaterial.allCases, id: \.self) { mat in
                    let id = mat == .liquidGlass ? "glass" : (mat == .studioMinimal ? "minimal" : "oled")
                    let title = mat == .liquidGlass ? store.l("mat_glass", en: "Glass", bn: "গ্লাস")
                        : (mat == .studioMinimal ? store.l("mat_minimal", en: "Minimal", bn: "মিনিমাল") : store.l("mat_oled", en: "OLED", bn: "পিওর OLED"))
                    CarbonActionChip(title: title, isSelected: store.material == mat, fullWidth: true,
                                     identifier: "settings-material-\(id)", tokens: tokens) { store.material = mat }
                }
            }
        }
    }

    private var palettesSection: some View {
        sectionBlock(store.l("palettes", en: "Sitara palettes", bn: "Sitara প্যালেট")) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(SitaraPalette.allCases) { p in
                        CarbonActionChip(title: paletteLabel(p), swatchColor: Color(argb: p.swatchHex),
                                         isSelected: store.palette == p, identifier: "settings-palette-\(p.rawValue)", tokens: tokens) { store.palette = p }
                    }
                }
            }
        }
    }

    private var languageSection: some View {
        sectionBlock(store.l("language", en: "Language", bn: "ভাষা")) {
            HStack(spacing: 10) {
                CarbonActionChip(title: store.language == .bn ? "English (ইংরেজি)" : "English", isSelected: store.language == .en,
                                 fullWidth: true, identifier: "settings-lang-en", accessibilityLabel: "English", tokens: tokens) { store.language = .en }
                CarbonActionChip(title: "বাংলা", isSelected: store.language == .bn, fullWidth: true,
                                 identifier: "settings-lang-bn", accessibilityLabel: "বাংলা", tokens: tokens) { store.language = .bn }
            }
        }
    }

    private var audioPreferencesSection: some View {
        sectionBlock(store.l("playback_audio", en: "Audio & playback", bn: "অডিও ও প্লেব্যাক")) {
            CarbonToggleRow(isOn: Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }),
                            tint: tokens.pureEmerald, identifier: "settings-pure-toggle",
                            accessibilityLabel: store.l("pure_bypass_title", en: "Pure Direct bypass", bn: "পিওর ডাইরেক্ট বাইপাস")) {
                Text(store.l("pure_bypass_title", en: "Pure Direct bypass", bn: "পিওর ডাইরেক্ট বাইপাস")).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary)
            }
            CarbonToggleRow(isOn: Binding(get: { store.sponsorBlockEnabled }, set: { store.sponsorBlockEnabled = $0 }),
                            tint: tokens.accent, identifier: "settings-sponsorblock-toggle",
                            accessibilityLabel: store.l("sponsorblock_toggle", en: "SponsorBlock auto-skip", bn: "SponsorBlock স্বয়ংক্রিয় স্কিপ")) {
                Text(store.l("sponsorblock_toggle", en: "SponsorBlock auto-skip", bn: "SponsorBlock স্বয়ংক্রিয় স্কিপ")).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary)
            }
            CarbonToggleRow(isOn: Binding(get: { store.transliterationEnabled }, set: { store.transliterationEnabled = $0 }),
                            tint: tokens.accent, identifier: "settings-translit-toggle",
                            accessibilityLabel: store.l("transliteration", en: "Offline transliteration", bn: "অফলাইন লিপ্যন্তর")) {
                Text(store.l("transliteration", en: "Offline transliteration", bn: "অফলাইন লিপ্যন্তর")).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary)
            }
        }
    }

    private var tasteDnaSection: some View {
        let dna = store.sonicDnaReport
        return sectionBlock(store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ")) {
            HStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 3) {
                    Text(store.localizedDnaLabel(dna.archetype)).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                    Text("\(store.localizedDnaLabel(dna.chronotype)) · \(store.localizedDnaLabel(dna.soundSignature))")
                        .font(.caption).foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                CarbonPillButton(title: store.l("open_dna", en: "Inspect", bn: "দেখুন"), identifier: "settings-dna-btn",
                                 accessibilityLabel: store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ"),
                                 tokens: tokens) { if let onOpenTasteDna { onOpenTasteDna() } else { showTasteDna = true } }
            }
            if let onOpenPosterStudio {
                Button(action: onOpenPosterStudio) {
                    HStack {
                        Image(systemName: "square.and.arrow.up.on.square")
                        Text(store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও")).font(.subheadline.weight(.semibold))
                        Spacer(); Image(systemName: "chevron.right").font(.caption)
                    }
                    .foregroundStyle(tokens.textPrimary).frame(minHeight: 44)
                }
                .buttonStyle(.plain)
            }
        }
    }

    private var backupSection: some View {
        sectionBlock(store.l("backup_title", en: "Library backup (JSON v2)", bn: "লাইব্রেরি ব্যাকআপ (JSON)")) {
            Text(store.l("backup_sub", en: "Export or restore likes, playlists, history, and settings.", bn: "পছন্দ, প্লেলিস্ট, ইতিহাস ও সেটিংস এক্সপোর্ট বা রিস্টোর করুন।"))
                .font(.caption).foregroundStyle(tokens.textSecondary)
            HStack(spacing: 10) {
                CarbonPillButton(title: store.l("backup_export", en: "Export JSON", bn: "ব্যাকআপ এক্সপোর্ট"), fullWidth: true,
                                 identifier: "settings-export-backup", tokens: tokens) { exportBackup() }
                CarbonPillButton(title: store.l("backup_import", en: "Restore JSON", bn: "ব্যাকআপ ইমপোর্ট"), isProminent: false,
                                 fullWidth: true, identifier: "settings-import-backup", tokens: tokens) { showBackupImporter = true }
            }
            if let backupStatus {
                HStack {
                    Text(backupStatusLabel(backupStatus)).font(.caption.monospacedDigit()).foregroundStyle(tokens.pureEmerald)
                    Spacer()
                    if let exportedBackupUrl {
                        ShareLink(item: exportedBackupUrl) {
                            Image(systemName: "square.and.arrow.up")
                                .accessibilityHidden(true)
                                .frame(width: 44, height: 44)
                        }
                        .accessibilityLabel(store.l("share", en: "Share", bn: "শেয়ার"))
                    }
                }
            }
        }
    }

    private func sectionBlock<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            CarbonSectionHeader(title: title, tokens: tokens); content()
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func paletteLabel(_ palette: SitaraPalette) -> String {
        switch palette {
        case .sitara: store.l("pal_sitara", en: "Carbon", bn: "কার্বন")
        case .saffronDusk: store.l("pal_saffron", en: "Amber", bn: "জাফরান")
        case .lotus: store.l("pal_lotus", en: "Lotus", bn: "পদ্ম")
        case .indigoInk: store.l("pal_indigo", en: "Indigo", bn: "নীল কালি")
        case .harbour: store.l("pal_harbour", en: "Harbour", bn: "বন্দর")
        case .monsoon: store.l("pal_monsoon", en: "Monsoon", bn: "বর্ষা")
        case .teaGarden: store.l("pal_tea", en: "Tea", bn: "চা বাগান")
        }
    }

    private func backupStatusLabel(_ status: BackupStatus) -> String {
        switch status {
        case .exported(let bytes):
            return "\(store.l("backup_exported", en: "Exported v2 JSON", bn: "ব্যাকআপ JSON প্রস্তুত")) · \(store.likedIds.count) / \(store.playlists.count) · \(max(1, bytes / 1024)) KB"
        case .restored:
            return store.l("backup_restored", en: "Backup restored cleanly.", bn: "ব্যাকআপ সফলভাবে রিস্টোর হয়েছে।")
        case .invalid:
            return store.l("backup_invalid", en: "Invalid or unsupported backup file.", bn: "ব্যাকআপ ফাইলটি সঠিক নয়।")
        }
    }

    private func exportBackup() {
        let data = store.exportBackupJsonData()
        let outUrl = FileManager.default.temporaryDirectory.appendingPathComponent("sitara-backup-v2.json")
        _ = try? data.write(to: outUrl, options: .atomic); exportedBackupUrl = outUrl
        backupStatus = .exported(data.count)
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
                        SitaraOrbitalMark().frame(width: 44, height: 44).foregroundStyle(tokens.signalGold)
                        Text(store.localizedDnaLabel(report.archetype)).font(.title.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                        Text("\(store.localizedDnaLabel(report.chronotype)) · \(store.localizedDnaLabel(report.soundSignature))")
                            .font(.subheadline).foregroundStyle(tokens.textSecondary)
                    }
                    .frame(maxWidth: .infinity).padding(22).carbonSurface(tokens, radius: 18, elevated: true)

                    HStack(spacing: 10) {
                        dnaStatTile(store.l("dna_plays", en: "Plays", bn: "মোট প্লে"), "\(report.totalPlays)")
                        dnaStatTile(store.l("dna_diversity", en: "Diversity", bn: "বৈচিত্র্য"), "\(report.diversityScore)%")
                        dnaStatTile(store.l("dna_pure", en: "Pure ratio", bn: "পিওর অনুপাত"), "\(report.pureRatioPct)%")
                    }

                    if !report.topArtists.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            CarbonSectionHeader(title: store.l("dna_top_artists", en: "Top artists", bn: "শীর্ষ শিল্পী"), tokens: tokens)
                            ForEach(Array(report.topArtists.enumerated()), id: \.offset) { idx, item in
                                HStack {
                                    Text("\(idx + 1). \(item.name)").font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                                    Spacer()
                                    Text("\(item.plays)").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textSecondary)
                                }
                                .padding(.vertical, 6)
                                if idx < report.topArtists.count - 1 { CarbonHairlineDivider(tokens: tokens) }
                            }
                        }
                        .padding(16).carbonSurface(tokens, radius: 16)
                    }
                }
                .padding(20)
            }
            .background(tokens.background.ignoresSafeArea())
            .navigationTitle(store.l("taste_dna", en: "Taste DNA", bn: "টেস্ট ডিএনএ")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button(store.l("done", en: "Done", bn: "সম্পন্ন")) { dismiss() } } }
        }
        .accessibilityElement(children: .contain).accessibilityIdentifier("taste-dna-sheet")
    }

    private func dnaStatTile(_ label: String, _ value: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label).font(.caption2.weight(.semibold)).foregroundStyle(tokens.textMuted)
            Text(value).font(.title3.monospacedDigit().weight(.heavy)).foregroundStyle(tokens.textPrimary)
        }
        .frame(maxWidth: .infinity, alignment: .leading).padding(12).carbonSurface(tokens, radius: 14, elevated: true)
    }
}

private extension SitaraStore {
    func localizedDnaLabel(_ raw: String) -> String {
        guard language == .bn else { return raw }
        return ["fresh canvas": "নতুন ক্যানভাস", "bass architect": "বেস আর্কিটেক্ট",
                "soundstage voyager": "সাউন্ডস্টেজ অভিযাত্রী", "midnight audiophile": "মধ্যরাতের শ্রোতা",
                "nocturne listener": "রাতের সুরসাধক", "deep explorer": "গভীর অনুসন্ধানী",
                "devoted purist": "নিবেদিত বিশুদ্ধবাদী", "solar voyager": "প্রভাতী অভিযাত্রী",
                "acoustic purist": "অ্যাকুস্টিক বিশুদ্ধবাদী", "harmonic curator": "হারমোনিক সংগ্রাহক",
                "uncharted": "অনির্ধারিত", "dawn listener": "ভোরের শ্রোতা", "daytime flow": "দিনের প্রবাহ",
                "golden hour": "গোধূলিবেলা", "night owl": "রাতজাগা শ্রোতা", "studio flat": "স্টুডিও ফ্ল্যাট",
                "spatial stage": "স্পেশাল স্টেজ", "bass-sculpted": "বেস-সমৃদ্ধ", "airy & crisp": "স্বচ্ছ ও উজ্জ্বল",
                "vocal focus": "ভোকাল ফোকাস", "late-night soft": "গভীর রাতের কোমল", "custom contour": "কাস্টম টিউনিং"
        ][raw.lowercased()] ?? raw
    }
}
