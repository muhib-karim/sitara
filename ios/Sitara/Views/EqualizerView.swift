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

                if store.pureBypass {
                    pureBypassBanner
                }

                pickerRow
                responseCurveCard
                fadersConsoleCard
                acousticStagingCard
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
    }

    private var headerRow: some View {
        HStack(spacing: 10) {
            VStack(alignment: .leading, spacing: 2) {
                Text(store.l("nav_equalizer", en: "Equalizer", bn: "ইকুয়ালাইজার"))
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(tokens.textPrimary)
                Text("31 Hz – 16 kHz · ±12 dB · \(String(format: "%.1f", store.telemetry.lufs)) LUFS")
                    .font(.caption.monospacedDigit())
                    .foregroundStyle(tokens.textSecondary)
            }

            Spacer()

            Button {
                store.resetEqualizer()
            } label: {
                Text(store.l("eq_reset", en: "Reset", bn: "রিসেট"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.textPrimary)
                    .padding(.horizontal, 14)
                    .frame(minHeight: 44)
                    .background(tokens.elevatedSurface, in: Capsule())
                    .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("eq-reset-btn")
            .accessibilityLabel(store.l("eq_reset", en: "Reset Equalizer", bn: "ইকুয়ালাইজার রিসেট"))
        }
    }

    private var pureBypassBanner: some View {
        HStack(spacing: 12) {
            Circle()
                .fill(tokens.pureEmerald)
                .frame(width: 8, height: 8)
            Text(store.l("pure_notice", en: "Pure Direct active. EQ, AutoEQ, Sing, and Crossfeed bypassed.", bn: "পিওর ডাইরেক্ট চালু আছে। ইকিউ, AutoEQ, সিং ও ক্রসফিড বাইপাসড।"))
                .font(.caption.weight(.medium))
                .foregroundStyle(tokens.textPrimary)
            Spacer()
            Button {
                store.togglePureBypass()
            } label: {
                Text(store.l("enable_dsp", en: "DSP", bn: "DSP"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.onAccent)
                    .padding(.horizontal, 12)
                    .frame(minHeight: 36)
                    .background(tokens.pureEmerald, in: Capsule())
            }
            .buttonStyle(.plain)
        }
        .padding(12)
        .background(tokens.pureEmerald.opacity(0.14), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.pureEmerald.opacity(0.45), lineWidth: 1))
    }

    private var pickerRow: some View {
        let presets = Array(type(of: store.eqPreset).allCases)
        let autoEqProfiles = Array(type(of: store.autoEq).allCases)

        return VStack(spacing: 10) {
            HStack(spacing: 10) {
                Toggle(
                    isOn: Binding(
                        get: { store.eqEnabled },
                        set: { store.eqEnabled = $0 }
                    )
                ) {
                    Text(store.l("eq_enable", en: "10-Band EQ", bn: "১০-ব্যান্ড ইকিউ"))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(tokens.textPrimary)
                }
                .tint(tokens.accent)
                .padding(.horizontal, 14)
                .frame(minHeight: 48)
                .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
                .accessibilityIdentifier("eq-enable-toggle")

                Toggle(
                    isOn: Binding(
                        get: { store.pureBypass },
                        set: { if $0 != store.pureBypass { store.togglePureBypass() } }
                    )
                ) {
                    Text(store.l("pure_direct", en: "Pure Direct", bn: "পিওর ডাইরেক্ট"))
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(tokens.textPrimary)
                }
                .tint(tokens.pureEmerald)
                .padding(.horizontal, 14)
                .frame(minHeight: 48)
                .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
                .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
                .accessibilityIdentifier("eq-pure-toggle")
            }

            HStack(spacing: 10) {
                Menu {
                    ForEach(presets, id: \.self) { preset in
                        Button(localizedPresetLabel(preset.label)) {
                            store.applyEqPreset(preset)
                        }
                    }
                } label: {
                    pickerChip(
                        caption: store.l("eq_preset", en: "Preset", bn: "প্রিসেট"),
                        value: localizedPresetLabel(store.eqPreset.label)
                    )
                }
                .accessibilityIdentifier("eq-preset-picker")
                .accessibilityLabel("\(store.l("eq_preset", en: "Preset", bn: "প্রিসেট")): \(localizedPresetLabel(store.eqPreset.label))")

                Menu {
                    ForEach(autoEqProfiles, id: \.self) { profile in
                        Button(localizedAutoEqLabel(profile.label)) {
                            store.applyAutoEq(profile)
                        }
                    }
                } label: {
                    pickerChip(
                        caption: "AutoEQ",
                        value: localizedAutoEqLabel(store.autoEq.label)
                    )
                }
                .accessibilityIdentifier("eq-autoeq-picker")
                .accessibilityLabel("AutoEQ: \(localizedAutoEqLabel(store.autoEq.label))")
            }
        }
    }

    private func pickerChip(caption: String, value: String) -> some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(caption)
                    .font(.caption2.weight(.bold))
                    .foregroundStyle(tokens.textMuted)
                Text(value)
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(tokens.textPrimary)
                    .lineLimit(1)
            }
            Spacer()
            Image(systemName: "chevron.up.chevron.down")
                .font(.caption.weight(.semibold))
                .foregroundStyle(tokens.textSecondary)
        }
        .padding(.horizontal, 14)
        .frame(maxWidth: .infinity, minHeight: 50)
        .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 14, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private var responseCurveCard: some View {
        let bands = store.combinedEqBandsDb
        let curveActive = !store.pureBypass && (store.eqEnabled || bands.contains { abs($0) > 0.01 })

        return VStack(alignment: .leading, spacing: 8) {
            HStack {
                HStack(spacing: 6) {
                    Circle()
                        .fill(store.pureBypass ? tokens.pureEmerald : (curveActive ? tokens.signalGold : tokens.textMuted))
                        .frame(width: 7, height: 7)
                    Text(
                        store.pureBypass
                            ? store.l("curve_pure", en: "PURE BYPASS (UNITY)", bn: "পিওর বাইপাস (ইউনিটি)")
                            : store.l("curve_active", en: "COMBINED RESPONSE CURVE", bn: "সমন্বিত রেসপন্স কার্ভ")
                    )
                    .font(.caption2.monospaced().weight(.bold))
                    .foregroundStyle(tokens.textSecondary)
                }
                Spacer()
                Text("\(store.l("preamp", en: "PREAMP", bn: "প্রি-অ্যাম্প")) \(store.preampDb >= 0 ? "+" : "")\(String(format: "%.1f", store.preampDb)) dB")
                    .font(.caption2.monospacedDigit().weight(.semibold))
                    .foregroundStyle(tokens.textSecondary)
            }

            Canvas { ctx, size in
                let padL: CGFloat = 26
                let padR: CGFloat = 10
                let padT: CGFloat = 10
                let padB: CGFloat = 22
                let plotW = max(40, size.width - padL - padR)
                let plotH = max(30, size.height - padT - padB)
                let midY = padT + plotH * 0.5

                for db in [12.0, 6.0, 0.0, -6.0, -12.0] {
                    let y = midY - CGFloat(db / 12.0) * (plotH * 0.44)
                    var line = Path()
                    line.move(to: CGPoint(x: padL, y: y))
                    line.addLine(to: CGPoint(x: size.width - padR, y: y))
                    let strokeStyle = db == 0 ? StrokeStyle(lineWidth: 1.2) : StrokeStyle(lineWidth: 0.8, dash: [3, 4])
                    ctx.stroke(line, with: .color(tokens.hairline), style: strokeStyle)
                }

                let spectrum = store.telemetry.bands
                if !spectrum.isEmpty {
                    let slot = plotW / CGFloat(spectrum.count)
                    let bw = max(2, slot * 0.44)
                    for (idx, ampRaw) in spectrum.enumerated() {
                        let amp = CGFloat(min(1, max(0.04, ampRaw)))
                        let bh = plotH * 0.42 * amp
                        let rect = CGRect(
                            x: padL + CGFloat(idx) * slot + (slot - bw) * 0.5,
                            y: padT + plotH - bh,
                            width: bw,
                            height: bh
                        )
                        ctx.fill(Path(roundedRect: rect, cornerRadius: 2), with: .color(tokens.textPrimary.opacity(0.09)))
                    }
                }

                let count = max(2, bandLabels.count)
                var points: [CGPoint] = []
                for i in 0..<count {
                    let x = padL + (CGFloat(i) / CGFloat(count - 1)) * plotW
                    let db = curveActive && i < bands.count ? Double(bands[i]) : 0.0
                    let y = midY - CGFloat(min(12, max(-12, db)) / 12.0) * (plotH * 0.44)
                    points.append(CGPoint(x: x, y: y))

                    var vLine = Path()
                    vLine.move(to: CGPoint(x: x, y: padT))
                    vLine.addLine(to: CGPoint(x: x, y: padT + plotH))
                    ctx.stroke(vLine, with: .color(tokens.hairline.opacity(0.6)), lineWidth: 0.7)
                }

                guard let first = points.first, let last = points.last else { return }
                var curve = Path()
                curve.move(to: first)
                for i in 0..<(points.count - 1) {
                    let p0 = points[i]
                    let p1 = points[i + 1]
                    let midX = (p0.x + p1.x) * 0.5
                    curve.addCurve(to: p1, control1: CGPoint(x: midX, y: p0.y), control2: CGPoint(x: midX, y: p1.y))
                }

                var fill = curve
                fill.addLine(to: CGPoint(x: last.x, y: midY))
                fill.addLine(to: CGPoint(x: first.x, y: midY))
                fill.closeSubpath()

                let curveColor = store.pureBypass ? tokens.pureEmerald : (curveActive ? tokens.signalGold : tokens.textMuted)
                ctx.fill(
                    fill,
                    with: .linearGradient(
                        Gradient(colors: [curveColor.opacity(0.20), .clear]),
                        startPoint: CGPoint(x: 0, y: padT),
                        endPoint: CGPoint(x: 0, y: padT + plotH)
                    )
                )
                ctx.stroke(curve, with: .color(curveColor), style: StrokeStyle(lineWidth: 2.4, lineCap: .round, lineJoin: .round))

                for pt in points {
                    ctx.fill(Path(ellipseIn: CGRect(x: pt.x - 3.5, y: pt.y - 3.5, width: 7, height: 7)), with: .color(tokens.background))
                    ctx.stroke(Path(ellipseIn: CGRect(x: pt.x - 3.5, y: pt.y - 3.5, width: 7, height: 7)), with: .color(curveColor), lineWidth: 1.6)
                }
            }
            .frame(height: 156)

            HStack {
                ForEach(bandLabels, id: \.self) { label in
                    Text(label)
                        .font(.system(size: 10, design: .monospaced))
                        .foregroundStyle(tokens.textMuted)
                        .frame(maxWidth: .infinity)
                }
            }
            .padding(.leading, 18)
        }
        .padding(14)
        .background(tokens.surface.opacity(0.92), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private var fadersConsoleCard: some View {
        VStack(alignment: .leading, spacing: 12) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 10) {
                    ForEach(0..<10, id: \.self) { idx in
                        let currentDb = idx < store.eqBandsDb.count ? store.eqBandsDb[idx] : 0
                        VerticalEqBandFader(
                            label: bandLabels[idx],
                            db: currentDb,
                            disabled: store.pureBypass || !store.eqEnabled,
                            tokens: tokens
                        ) { newDb in
                            store.setEqBand(index: idx, db: newDb)
                        }
                        .accessibilityIdentifier("eq-fader-\(idx)")
                    }
                }
                .padding(.horizontal, 4)
            }

            HStack(spacing: 12) {
                Text(store.l("preamp", en: "Preamp", bn: "প্রি-অ্যাম্প"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.textSecondary)
                Slider(
                    value: Binding(
                        get: { Double(store.preampDb) },
                        set: { store.preampDb = Float($0) }
                    ),
                    in: -12...12,
                    step: 1
                )
                .tint(tokens.accent)
                .accessibilityIdentifier("eq-preamp-slider")
                .accessibilityLabel(store.l("preamp", en: "Preamp", bn: "প্রি-অ্যাম্প"))
                Text("\(store.preampDb >= 0 ? "+" : "")\(Int(store.preampDb.rounded())) dB")
                    .font(.caption.monospacedDigit().weight(.bold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 52, alignment: .trailing)
            }
        }
        .padding(14)
        .background(tokens.surface.opacity(0.92), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private var acousticStagingCard: some View {
        let crossfeedModes = Array(type(of: store.crossfeed).allCases)

        return VStack(alignment: .leading, spacing: 14) {
            Text(store.l("acoustic_staging", en: "ACOUSTIC STAGING", bn: "অ্যাকুস্টিক স্টেজিং"))
                .font(.caption2.weight(.bold))
                .tracking(0.8)
                .foregroundStyle(tokens.textMuted)

            stagingSlider(
                title: store.l("sing_vocal_cut", en: "Sitara Sing Vocal Cut", bn: "সিতারা সিং ভোকাল কাট"),
                value: Binding(
                    get: { Double(store.vocalCut) },
                    set: { store.vocalCut = Float($0) }
                ),
                id: "eq-sing-slider"
            )

            stagingSlider(
                title: store.l("spatial_width", en: "Soundstage Width", bn: "সাউন্ডস্টেজ প্রস্থ"),
                value: Binding(
                    get: { Double(store.spatialWidth) },
                    set: { store.spatialWidth = Float($0) }
                ),
                id: "eq-spatial-slider"
            )

            stagingSlider(
                title: store.l("bass_warmth", en: "Bass Warmth", bn: "বেস উষ্ণতা"),
                value: Binding(
                    get: { Double(store.bassWarmth) },
                    set: { store.bassWarmth = Float($0) }
                ),
                id: "eq-warmth-slider"
            )

            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("crossfeed", en: "Bauer Crossfeed", bn: "ক্রসফিড"))
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(tokens.textPrimary)

                HStack(spacing: 6) {
                    ForEach(crossfeedModes, id: \.self) { mode in
                        let isSelected = store.crossfeed == mode
                        let title = localizedCrossfeedLabel(String(describing: mode).lowercased())
                        Button {
                            store.crossfeed = mode
                        } label: {
                            Text(title)
                                .font(.caption.weight(isSelected ? .bold : .medium))
                                .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                                .frame(maxWidth: .infinity, minHeight: 44)
                                .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 10, style: .continuous))
                                .overlay(RoundedRectangle(cornerRadius: 10, style: .continuous).stroke(tokens.hairline, lineWidth: 0.75))
                        }
                        .buttonStyle(.plain)
                        .accessibilityLabel("\(store.l("crossfeed", en: "Crossfeed", bn: "ক্রসফিড")): \(title)")
                    }
                }
            }
        }
        .padding(16)
        .background(tokens.surface.opacity(0.92), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private func stagingSlider(title: String, value: Binding<Double>, id: String) -> some View {
        VStack(spacing: 4) {
            HStack {
                Text(title)
                    .font(.subheadline.weight(.medium))
                    .foregroundStyle(tokens.textPrimary)
                Spacer()
                Text("\(Int((value.wrappedValue * 100).rounded()))%")
                    .font(.caption.monospacedDigit().weight(.bold))
                    .foregroundStyle(tokens.textSecondary)
            }
            Slider(value: value, in: 0...1)
                .tint(tokens.accent)
                .accessibilityIdentifier(id)
                .accessibilityLabel(title)
        }
    }

    private func localizedCrossfeedLabel(_ raw: String) -> String {
        if raw.contains("off") { return store.l("xf_off", en: "Off", bn: "বন্ধ") }
        if raw.contains("natural") { return store.l("xf_natural", en: "Natural", bn: "ন্যাচারাল") }
        if raw.contains("studio") { return store.l("xf_studio", en: "Studio", bn: "স্টুডিও") }
        return store.l("xf_open", en: "Open", bn: "ওপেন")
    }

    private func localizedPresetLabel(_ raw: String) -> String {
        guard store.language == .bn else { return raw }
        switch raw.lowercased() {
        case "flat": return "ফ্ল্যাট"
        case "bass boost": return "বেস বুস্ট"
        case "treble boost": return "ট্রেবল বুস্ট"
        case "vocal": return "ভোকাল"
        case "rock": return "রক"
        case "pop": return "পপ"
        case "classical": return "ক্লাসিক্যাল"
        case "electronic": return "ইলেকট্রনিক"
        case "acoustic": return "অ্যাকুস্টিক"
        case "late night": return "গভীর রাত"
        case "custom": return "কাস্টম"
        default: return raw
        }
    }

    private func localizedAutoEqLabel(_ raw: String) -> String {
        guard store.language == .bn else { return raw }
        let low = raw.lowercased()
        if low.contains("off") || low.contains("direct") {
            return "বন্ধ / ডাইরেক্ট"
        }
        if low.contains("studio monitor") {
            return "স্টুডিও মনিটর"
        }
        return raw
    }
}

private struct VerticalEqBandFader: View {
    let label: String
    let db: Float
    let disabled: Bool
    let tokens: CarbonTokens
    let onChange: (Float) -> Void

    var body: some View {
        VStack(spacing: 6) {
            Text("\(db > 0 ? "+" : "")\(Int(db.rounded()))")
                .font(.caption2.monospacedDigit().weight(.bold))
                .foregroundStyle(disabled ? tokens.textMuted : tokens.textPrimary)
                .frame(height: 16)

            GeometryReader { geo in
                let h = max(1, geo.size.height)
                let norm = CGFloat((12.0 - min(12, max(-12, db))) / 24.0)
                let thumbY = norm * (h - 18) + 9

                ZStack {
                    Capsule()
                        .fill(tokens.hairline)
                        .frame(width: 4)

                    Rectangle()
                        .fill(tokens.hairline.opacity(0.9))
                        .frame(width: 18, height: 1)

                    Circle()
                        .fill(disabled ? tokens.textMuted : tokens.accent)
                        .frame(width: 18, height: 18)
                        .position(x: geo.size.width * 0.5, y: thumbY)
                }
                .contentShape(Rectangle())
                .gesture(
                    DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            let clampedY = min(max(0, value.location.y), h)
                            let ratio = 1.0 - (clampedY / h)
                            let rawDb = Float(ratio * 24.0 - 12.0).rounded()
                            onChange(min(12, max(-12, rawDb)))
                        }
                )
            }
            .frame(width: 44, height: 148)

            Text(label)
                .font(.caption2.monospaced())
                .foregroundStyle(tokens.textMuted)
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel("\(label) Hz")
        .accessibilityValue("\(Int(db.rounded())) dB")
        .accessibilityAdjustableAction { direction in
            switch direction {
            case .increment:
                onChange(min(12, db + 1))
            case .decrement:
                onChange(max(-12, db - 1))
            @unknown default:
                break
            }
        }
    }
}
