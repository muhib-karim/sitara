import SwiftUI

/// 10-band logarithmic mastering console, AutoEQ target picker, Sitara Sing vocal fader, and Bauer crossfeed.
struct EqualizerView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96
    private let bandLabels = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"]

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                headerRow
                if store.pureBypass { pureBypassBanner }
                controlsRow
                hardwareEqConsole
                CarbonHairlineDivider(tokens: tokens)
                acousticStagingSection
            }
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
    }

    private var headerRow: some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(store.l("nav_equalizer", en: "Equalizer", bn: "ইকুয়ালাইজার")).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                Text("31 Hz – 16 kHz · ±12 dB · \(String(format: "%.1f", store.telemetry.lufs)) LUFS")
                    .font(.caption.monospacedDigit()).foregroundStyle(tokens.textSecondary)
            }
            Spacer()
            CarbonPillButton(title: store.l("eq_reset", en: "Reset", bn: "রিসেট"), isProminent: false,
                             identifier: "eq-reset-btn",
                             accessibilityLabel: store.l("eq_reset", en: "Reset equalizer", bn: "ইকুয়ালাইজার রিসেট"),
                             tokens: tokens) { store.resetEqualizer() }
        }
    }

    private var pureBypassBanner: some View {
        HStack(spacing: 12) {
            Circle().fill(tokens.pureEmerald).frame(width: 8, height: 8)
            Text(store.l("pure_notice", en: "Pure Direct active. EQ, AutoEQ, Sing, and Crossfeed bypassed.", bn: "পিওর ডাইরেক্ট চালু আছে। ইকিউ, AutoEQ, সিং ও ক্রসফিড বাইপাসড।"))
                .font(.caption.weight(.medium)).foregroundStyle(tokens.textPrimary)
            Spacer()
            Button { store.togglePureBypass() } label: {
                Text(store.l("enable_dsp", en: "DSP", bn: "DSP")).font(.caption.weight(.bold)).foregroundStyle(tokens.onAccent)
                    .padding(.horizontal, 12).frame(minHeight: 36).background(tokens.pureEmerald, in: Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(12).background(tokens.pureEmerald.opacity(0.14), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.pureEmerald.opacity(0.45), lineWidth: 1))
    }

    private var controlsRow: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                toggleTile(Binding(get: { store.eqEnabled }, set: { store.eqEnabled = $0 }),
                           tokens.accent, "eq-enable-toggle", store.l("eq_enable", en: "10-band EQ", bn: "১০-ব্যান্ড ইকিউ"))
                toggleTile(Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }),
                           tokens.pureEmerald, "eq-pure-toggle", store.l("pure_direct", en: "Pure Direct", bn: "পিওর ডাইরেক্ট"))
            }
            HStack(spacing: 10) {
                Menu {
                    ForEach(EqPreset.allCases, id: \.self) { p in Button(localizedPresetLabel(p.label)) { store.applyEqPreset(p) } }
                } label: {
                    pickerChip(store.l("eq_preset", en: "Preset", bn: "প্রিসেট"), localizedPresetLabel(store.eqPreset.label))
                }
                .carbonAccessibility(id: "eq-preset-picker",
                                     label: "\(store.l("eq_preset", en: "Preset", bn: "প্রিসেট")): \(localizedPresetLabel(store.eqPreset.label))")

                Menu {
                    ForEach(AutoEqProfile.allCases, id: \.self) { p in Button(localizedAutoEqLabel(p.label)) { store.applyAutoEq(p) } }
                } label: {
                    pickerChip("AutoEQ", localizedAutoEqLabel(store.autoEq.label))
                }
                .carbonAccessibility(id: "eq-autoeq-picker", label: "AutoEQ: \(localizedAutoEqLabel(store.autoEq.label))")
            }
        }
    }

    private func toggleTile(_ isOn: Binding<Bool>, _ tint: Color, _ id: String, _ title: String) -> some View {
        CarbonToggleRow(isOn: isOn, tint: tint, identifier: id, accessibilityLabel: title) {
            Text(title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1).minimumScaleFactor(0.75)
        }
        .padding(.horizontal, 12).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)
    }

    private func pickerChip(_ caption: String, _ value: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(caption).font(.caption2.weight(.semibold)).foregroundStyle(tokens.textMuted)
                Text(value).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
            }
            Spacer()
            Image(systemName: "chevron.up.chevron.down").font(.caption.weight(.semibold)).foregroundStyle(tokens.textSecondary)
        }
        .padding(.horizontal, 14).frame(maxWidth: .infinity, minHeight: 50).carbonSurface(tokens, radius: 14, elevated: true)
    }

    private var hardwareEqConsole: some View {
        let bands = store.combinedEqBandsDb
        let curveActive = !store.pureBypass && (store.eqEnabled || bands.contains { abs($0) > 0.01 })
        let curveColor = store.pureBypass ? tokens.pureEmerald : (curveActive ? tokens.signalGold : tokens.textMuted)

        return VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 8) {
                HStack {
                    HStack(spacing: 6) {
                        Circle().fill(curveColor).frame(width: 7, height: 7)
                        Text(store.pureBypass ? store.l("curve_pure", en: "Pure bypass · unity", bn: "পিওর বাইপাস (ইউনিটি)")
                             : store.l("curve_active", en: "Combined response curve", bn: "সমন্বিত রেসপন্স কার্ভ"))
                            .font(.caption.monospaced().weight(.semibold)).foregroundStyle(tokens.textSecondary)
                    }
                    Spacer()
                    Text("\(store.l("preamp", en: "Preamp", bn: "প্রি-অ্যাম্প")) \(store.preampDb >= 0 ? "+" : "")\(String(format: "%.1f", store.preampDb)) dB")
                        .font(.caption2.monospacedDigit().weight(.semibold)).foregroundStyle(tokens.textSecondary)
                }

                Canvas { ctx, size in
                    let padL: CGFloat = 14, padR: CGFloat = 10, padT: CGFloat = 10, padB: CGFloat = 14
                    let plotW = max(40, size.width - padL - padR), plotH = max(30, size.height - padT - padB), midY = padT + plotH * 0.5
                    for db in [12.0, 6.0, 0.0, -6.0, -12.0] {
                        let y = midY - CGFloat(db / 12.0) * (plotH * 0.44)
                        var line = Path(); line.move(to: CGPoint(x: padL, y: y)); line.addLine(to: CGPoint(x: size.width - padR, y: y))
                        ctx.stroke(line, with: .color(tokens.hairline), style: db == 0 ? StrokeStyle(lineWidth: 1.2) : StrokeStyle(lineWidth: 0.8, dash: [3, 4]))
                    }
                    let spectrum = store.telemetry.bands
                    if !spectrum.isEmpty {
                        let slot = plotW / CGFloat(spectrum.count), bw = max(2, slot * 0.44)
                        for (idx, raw) in spectrum.enumerated() {
                            let bh = plotH * 0.42 * CGFloat(min(1, max(0.04, raw)))
                            ctx.fill(Path(roundedRect: CGRect(x: padL + CGFloat(idx) * slot + (slot - bw) * 0.5, y: padT + plotH - bh, width: bw, height: bh), cornerRadius: 2),
                                     with: .color(tokens.textPrimary.opacity(0.09)))
                        }
                    }
                    let points: [CGPoint] = (0..<bandLabels.count).map { i in
                        let x = padL + (CGFloat(i) / CGFloat(bandLabels.count - 1)) * plotW
                        let db = curveActive && i < bands.count ? Double(bands[i]) : 0.0
                        var vLine = Path(); vLine.move(to: CGPoint(x: x, y: padT)); vLine.addLine(to: CGPoint(x: x, y: padT + plotH))
                        ctx.stroke(vLine, with: .color(tokens.hairline.opacity(0.6)), lineWidth: 0.7)
                        return CGPoint(x: x, y: midY - CGFloat(min(12, max(-12, db)) / 12.0) * (plotH * 0.44))
                    }
                    guard let first = points.first, let last = points.last else { return }
                    var curve = Path(); curve.move(to: first)
                    for i in 0..<(points.count - 1) {
                        let p0 = points[i], p1 = points[i + 1], midX = (p0.x + p1.x) * 0.5
                        curve.addCurve(to: p1, control1: CGPoint(x: midX, y: p0.y), control2: CGPoint(x: midX, y: p1.y))
                    }
                    var fill = curve; fill.addLine(to: CGPoint(x: last.x, y: midY)); fill.addLine(to: CGPoint(x: first.x, y: midY)); fill.closeSubpath()
                    ctx.fill(fill, with: .linearGradient(Gradient(colors: [curveColor.opacity(0.20), .clear]), startPoint: CGPoint(x: 0, y: padT), endPoint: CGPoint(x: 0, y: padT + plotH)))
                    ctx.stroke(curve, with: .color(curveColor), style: StrokeStyle(lineWidth: 2.4, lineCap: .round, lineJoin: .round))
                    for pt in points {
                        let dot = Path(ellipseIn: CGRect(x: pt.x - 3.5, y: pt.y - 3.5, width: 7, height: 7))
                        ctx.fill(dot, with: .color(tokens.background)); ctx.stroke(dot, with: .color(curveColor), lineWidth: 1.6)
                    }
                }
                .frame(height: 152)

                HStack {
                    ForEach(bandLabels, id: \.self) { label in
                        Text(label).font(.system(size: 10, design: .monospaced)).foregroundStyle(tokens.textMuted).frame(maxWidth: .infinity)
                    }
                }
            }
            CarbonHairlineDivider(tokens: tokens)
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(0..<10, id: \.self) { idx in
                        VerticalEqBandFader(label: bandLabels[idx], db: idx < store.eqBandsDb.count ? store.eqBandsDb[idx] : 0,
                                            disabled: store.pureBypass || !store.eqEnabled, tokens: tokens) { store.setEqBand(index: idx, db: $0) }
                            .accessibilityIdentifier("eq-fader-\(idx)")
                    }
                }
                .padding(.horizontal, 4)
            }
            CarbonHairlineDivider(tokens: tokens)
            HStack(spacing: 12) {
                Text(store.l("preamp", en: "Preamp", bn: "প্রি-অ্যাম্প")).font(.caption.weight(.bold)).foregroundStyle(tokens.textSecondary)
                Slider(value: Binding(get: { Double(store.preampDb) }, set: { store.preampDb = Float($0) }), in: -12...12, step: 1)
                    .tint(tokens.accent).carbonAccessibility(id: "eq-preamp-slider", label: store.l("preamp", en: "Preamp", bn: "প্রি-অ্যাম্প"))
                Text("\(store.preampDb >= 0 ? "+" : "")\(Int(store.preampDb.rounded())) dB")
                    .font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textPrimary).frame(width: 52, alignment: .trailing)
            }
        }
        .padding(14).carbonSurface(tokens, radius: 16)
    }

    private var acousticStagingSection: some View {
        VStack(alignment: .leading, spacing: 14) {
            CarbonSectionHeader(title: store.l("acoustic_staging", en: "Acoustic staging", bn: "অ্যাকুস্টিক স্টেজিং"), compact: true, tokens: tokens)
            stagingSlider(store.l("sing_vocal_cut", en: "Sitara Sing vocal cut", bn: "সিতারা সিং ভোকাল কাট"),
                          Binding(get: { Double(store.vocalCut) }, set: { store.vocalCut = Float($0) }), "eq-sing-slider")
            stagingSlider(store.l("spatial_width", en: "Soundstage width", bn: "সাউন্ডস্টেজ প্রস্থ"),
                          Binding(get: { Double(store.spatialWidth) }, set: { store.spatialWidth = Float($0) }), "eq-spatial-slider")
            stagingSlider(store.l("bass_warmth", en: "Bass warmth", bn: "বেস উষ্ণতা"),
                          Binding(get: { Double(store.bassWarmth) }, set: { store.bassWarmth = Float($0) }), "eq-warmth-slider")
            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("crossfeed", en: "Bauer crossfeed", bn: "ক্রসফিড")).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                HStack(spacing: 6) {
                    ForEach(CrossfeedMode.allCases, id: \.self) { mode in
                        let title = localizedCrossfeedLabel(mode.rawValue)
                        CarbonActionChip(title: title, isSelected: store.crossfeed == mode, fullWidth: true, radius: 10,
                                         accessibilityLabel: "\(store.l("crossfeed", en: "Bauer crossfeed", bn: "ক্রসফিড")): \(title)",
                                         tokens: tokens) { store.crossfeed = mode }
                    }
                }
            }
        }
        .padding(16).carbonSurface(tokens, radius: 16)
    }

    private func stagingSlider(_ title: String, _ value: Binding<Double>, _ id: String) -> some View {
        VStack(spacing: 4) {
            HStack {
                Text(title).font(.subheadline.weight(.medium)).foregroundStyle(tokens.textPrimary)
                Spacer()
                Text("\(Int((value.wrappedValue * 100).rounded()))%").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textSecondary)
            }
            Slider(value: value, in: 0...1).tint(tokens.accent).carbonAccessibility(id: id, label: title)
        }
    }

    private func localizedCrossfeedLabel(_ raw: String) -> String {
        switch raw.lowercased() {
        case "off": store.l("xf_off", en: "Off", bn: "বন্ধ")
        case "natural": store.l("xf_natural", en: "Natural", bn: "ন্যাচারাল")
        case "studio": store.l("xf_studio", en: "Studio", bn: "স্টুডিও")
        default: store.l("xf_open", en: "Open", bn: "ওপেন")
        }
    }

    private func localizedPresetLabel(_ raw: String) -> String {
        guard store.language == .bn else { return raw }
        return ["flat": "ফ্ল্যাট", "bass boost": "বেস বুস্ট", "treble boost": "ট্রেবল বুস্ট", "vocal": "ভোকাল",
                "rock": "রক", "pop": "পপ", "classical": "ক্লাসিক্যাল", "electronic": "ইলেকট্রনিক",
                "acoustic": "অ্যাকুস্টিক", "late night": "গভীর রাত", "custom": "কাস্টম"][raw.lowercased()] ?? raw
    }

    private func localizedAutoEqLabel(_ raw: String) -> String {
        guard store.language == .bn else { return raw }
        let low = raw.lowercased()
        return (low.contains("off") || low.contains("direct")) ? "বন্ধ / ডাইরেক্ট"
            : (low.contains("studio monitor") ? "স্টুডিও মনিটর" : raw)
    }
}

private struct VerticalEqBandFader: View {
    let label: String; let db: Float; let disabled: Bool; let tokens: CarbonTokens; let onChange: (Float) -> Void
    var body: some View {
        VStack(spacing: 6) {
            Text("\(db > 0 ? "+" : "")\(Int(db.rounded()))").font(.caption2.monospacedDigit().weight(.bold))
                .foregroundStyle(disabled ? tokens.textMuted : tokens.textPrimary).frame(height: 16)
            GeometryReader { geo in
                let h = max(1, geo.size.height), norm = CGFloat((12.0 - min(12, max(-12, db))) / 24.0)
                let thumbY = norm * (h - 18) + 9, midY = h * 0.5
                ZStack {
                    Capsule().fill(tokens.hairline).frame(width: 4)
                    Rectangle().fill(tokens.hairline.opacity(0.95)).frame(width: 18, height: 1)
                    if !disabled && abs(thumbY - midY) > 1 {
                        Capsule().fill(tokens.signalGold.opacity(0.7)).frame(width: 4, height: abs(thumbY - midY))
                            .position(x: geo.size.width * 0.5, y: (thumbY + midY) * 0.5)
                    }
                    Circle().fill(disabled ? tokens.textMuted : tokens.accent).frame(width: 18, height: 18)
                        .position(x: geo.size.width * 0.5, y: thumbY)
                }
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0).onChanged { val in
                    onChange(min(12, max(-12, Float((1.0 - (min(max(0, val.location.y), h) / h)) * 24.0 - 12.0).rounded())))
                })
            }
            .frame(width: 44, height: 148)
            Text(label).font(.caption2.monospaced()).foregroundStyle(tokens.textMuted)
        }
        .accessibilityElement(children: .ignore).accessibilityLabel("\(label) Hz").accessibilityValue("\(Int(db.rounded())) dB")
        .accessibilityAdjustableAction { if $0 == .increment { onChange(min(12, db + 1)) } else if $0 == .decrement { onChange(max(-12, db - 1)) } }
    }
}
