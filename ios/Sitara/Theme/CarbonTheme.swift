import Metal
import SwiftUI

extension Color {
    init(argb: UInt32) {
        self.init(.sRGB, red: Double((argb >> 16) & 0xFF) / 255.0,
                  green: Double((argb >> 8) & 0xFF) / 255.0,
                  blue: Double(argb & 0xFF) / 255.0,
                  opacity: Double((argb >> 24) & 0xFF) / 255.0)
    }

    func toArgbUInt32() -> UInt32 {
        let r = resolve(in: EnvironmentValues())
        let c = [r.opacity, r.red, r.green, r.blue].map { UInt32((max(0, min(1, Double($0))) * 255.0).rounded()) }
        return (c[0] << 24) | (c[1] << 16) | (c[2] << 8) | c[3]
    }
}

struct CarbonTokens: Equatable {
    let isDark, isPureOled: Bool
    let material: SurfaceMaterial
    let canvasBg, surfaceBg, elevatedBg, dockBg, textPrimary, textSecondary, textMuted, hairline: Color
    let primaryControl, onPrimaryControl, signalGold, pureEmerald, accent, onAccent: Color
    let meshColors: [Color]

    var background: Color { canvasBg }
    var surface: Color { surfaceBg }
    var elevatedSurface: Color { elevatedBg }

    static func resolve(
        themeMode: SitaraThemeMode, material: SurfaceMaterial, palette: SitaraPalette,
        systemScheme: ColorScheme, meshArgb: [UInt32]? = nil, darkOverride: Bool? = nil
    ) -> CarbonTokens {
        resolve(mode: themeMode, material: material, palette: palette,
                colorScheme: systemScheme, meshArgb: meshArgb, darkOverride: darkOverride)
    }

    static func resolve(
        mode: SitaraThemeMode = .dark, material: SurfaceMaterial = .liquidGlass,
        palette: SitaraPalette = .sitara, colorScheme: ColorScheme = .dark,
        meshArgb: [UInt32]? = nil, darkOverride: Bool? = nil
    ) -> CarbonTokens {
        let isDark = darkOverride ?? (mode == .system ? colorScheme == .dark : mode == .dark)
        let isOled = isDark && material == .pureOled
        let (cHex, sHex, eHex, dHex): (UInt32, UInt32, UInt32, UInt32) = isOled
            ? (0xFF000000, 0xFF050507, 0xFF101013, 0xFF08080A)
            : isDark ? (0xFF08080A, 0xFF111114, 0xFF18181C, 0xFF0E0E12)
            : (0xFFF6F5F2, 0xFFFFFFFF, 0xFFECEAE4, 0xFFFFFFFF)
        let tpHex: UInt32 = isDark ? 0xFFF5F5F7 : 0xFF111113, tsHex: UInt32 = isDark ? 0xFF9A9AA3 : 0xFF5A5C66
        let tmHex: UInt32 = isDark ? 0xFF71717A : 0xFF6E707A, pHex: UInt32 = isDark ? 0xFFF5F5F7 : 0xFF111113
        let opHex: UInt32 = isDark ? 0xFF08080A : 0xFFFFFFFF, goldHex: UInt32 = isDark ? 0xFFF5B841 : 0xFF874B00
        let pureHex: UInt32 = isDark ? 0xFF22C58B : 0xFF15803D
        let hairline = isOled ? Color.white.opacity(0.11) : isDark ? Color.white.opacity(0.08) : Color(argb: 0xFF111113).opacity(0.09)
        let (accHex, onAccHex) = resolveAccentPair(palette: palette, isDark: isDark, bgs: [cHex, sHex, eHex])
        let meshHexes = resolveMeshHexes(isDark: isDark, isOled: isOled, palette: palette, surfaceHex: sHex, meshArgb: meshArgb)

        return CarbonTokens(
            isDark: isDark, isPureOled: isOled, material: material,
            canvasBg: Color(argb: cHex), surfaceBg: Color(argb: sHex), elevatedBg: Color(argb: eHex), dockBg: Color(argb: dHex),
            textPrimary: Color(argb: tpHex), textSecondary: Color(argb: tsHex), textMuted: Color(argb: tmHex), hairline: hairline,
            primaryControl: Color(argb: pHex), onPrimaryControl: Color(argb: opHex),
            signalGold: Color(argb: goldHex), pureEmerald: Color(argb: pureHex),
            accent: Color(argb: accHex), onAccent: Color(argb: onAccHex), meshColors: meshHexes.map { Color(argb: $0) }
        )
    }

    private static func resolveAccentPair(palette: SitaraPalette, isDark: Bool, bgs: [UInt32]) -> (UInt32, UInt32) {
        if palette == .sitara { return isDark ? (0xFFF5F5F7, 0xFF08080A) : (0xFF111113, 0xFFFFFFFF) }
        let seed: UInt32 = (!isDark && palette == .saffronDusk) ? 0xFF874B00 : palette.accentHex
        let target: UInt32 = isDark ? 0xFFF5F5F7 : 0xFF111113
        func readable(_ c: UInt32) -> Bool {
            let ink: UInt32 = wcag(c, 0xFFFFFFFF) >= wcag(c, 0xFF08080A) ? 0xFFFFFFFF : 0xFF08080A
            return bgs.allSatisfy { wcag(c, $0) >= 4.5 } && wcag(c, ink) >= 4.5
        }
        var chosen = target
        if readable(seed) { chosen = seed }
        else if let step = (1...24).map({ blend(seed, target, t: Double($0) / 24.0) }).first(where: readable) { chosen = step }
        let onAcc: UInt32 = wcag(chosen, 0xFFFFFFFF) >= wcag(chosen, 0xFF08080A) ? 0xFFFFFFFF : 0xFF08080A
        return (chosen, onAcc)
    }

    private static func resolveMeshHexes(isDark: Bool, isOled: Bool, palette: SitaraPalette, surfaceHex: UInt32, meshArgb: [UInt32]?) -> [UInt32] {
        if isOled { return [0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000] }
        if let meshArgb, meshArgb.count >= 4 {
            return meshArgb.prefix(4).map { raw in
                isDark ? blend(surfaceHex, raw, t: 0.78) : blend(0xFFF6F5F2, raw, t: luma(raw) < 0.45 ? 0.20 : 0.72)
            }
        }
        if palette == .sitara {
            return isDark ? [0xFF1C1C24, 0xFF241E18, 0xFF15151B, 0xFF0B0B0F] : [0xFFECEAE4, 0xFFF2EFE8, 0xFFE6E3DC, 0xFFF6F5F2]
        }
        let specs: [(UInt32, UInt32, Double)] = isDark
            ? [(0xFF111114, palette.swatchHex, 0.34), (0xFF18181C, palette.accentHex, 0.24),
               (0xFF0E0E12, palette.swatchHex, 0.20), (0xFF08080A, palette.swatchHex, 0.14)]
            : [(0xFFF6F5F2, palette.swatchHex, 0.14), (0xFFF6F5F2, palette.accentHex, 0.10),
               (0xFFECEAE4, palette.swatchHex, 0.08), (0xFFF6F5F2, palette.swatchHex, 0.05)]
        return specs.map { blend($0.0, $0.1, t: $0.2) }
    }

    private static func luma(_ argb: UInt32) -> Double {
        func lin(_ c: UInt32) -> Double { let s = Double(c & 0xFF) / 255.0; return s <= 0.04045 ? (s / 12.92) : pow((s + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(argb >> 16) + 0.7152 * lin(argb >> 8) + 0.0722 * lin(argb)
    }

    private static func wcag(_ a: UInt32, _ b: UInt32) -> Double {
        let la = luma(a), lb = luma(b); return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private static func blend(_ a: UInt32, _ b: UInt32, t: Double) -> UInt32 {
        let u = max(0, min(1, t))
        func mix(_ s: UInt32) -> UInt32 { UInt32((Double((a >> s) & 0xFF) + (Double((b >> s) & 0xFF) - Double((a >> s) & 0xFF)) * u).rounded()) & 0xFF }
        return 0xFF00_0000 | (mix(16) << 16) | (mix(8) << 8) | mix(0)
    }
}

private struct SitaraTokensKey: EnvironmentKey { static let defaultValue = CarbonTokens.resolve() }
extension EnvironmentValues {
    var sitaraTokens: CarbonTokens { get { self[SitaraTokensKey.self] } set { self[SitaraTokensKey.self] = newValue } }
}

/// Canonical flat geometric Sitara split-orbital acoustic mark (`viewBox 20..88`).
struct SitaraOrbitalMark: Shape {
    func path(in rect: CGRect) -> Path {
        let side = min(rect.width, rect.height); guard side > 0 else { return Path() }
        let scale = side / 68.0, center = CGPoint(x: rect.midX, y: rect.midY)
        let rOut = 28.5 * scale, rIn = 19.0 * scale, rCore = 8.0 * scale
        func pt(_ d: Double, _ r: CGFloat) -> CGPoint {
            CGPoint(x: center.x + r * CGFloat(cos(d * .pi / 180.0)), y: center.y + r * CGFloat(sin(d * .pi / 180.0)))
        }
        var path = Path()
        for (s, e) in [(160.0, 308.0), (-20.0, 128.0)] {
            path.move(to: pt(s, rOut))
            path.addArc(center: center, radius: rOut, startAngle: .degrees(s), endAngle: .degrees(e), clockwise: false)
            path.addArc(center: center, radius: rIn, startAngle: .degrees(e), endAngle: .degrees(s), clockwise: true)
            path.closeSubpath()
        }
        path.addEllipse(in: CGRect(x: center.x - rCore, y: center.y - rCore, width: rCore * 2, height: rCore * 2))
        return path
    }
}

struct AtmosphericBackdropView: View {
    let tokens: CarbonTokens; let energy: Float; let reduceMotion: Bool; var isStatic: Bool = false
    private static let isUiTestOffline = ProcessInfo.processInfo.arguments.contains("--uitest-offline=1")
    private static let supportsMetalShader = ProcessInfo.processInfo.environment["XCODE_RUNNING_FOR_PREVIEWS"] != "1" && MTLCreateSystemDefaultDevice() != nil

    init(tokens: CarbonTokens, energy: Float = 0, reduceMotion: Bool = false, isStatic: Bool = false) {
        self.tokens = tokens; self.energy = energy; self.reduceMotion = reduceMotion; self.isStatic = isStatic
    }
    init(tokens: CarbonTokens, energy: Double, reduceMotion: Bool = false, isStatic: Bool = false) {
        self.init(tokens: tokens, energy: Float(energy), reduceMotion: reduceMotion, isStatic: isStatic)
    }

    var body: some View {
        Group {
            if tokens.isPureOled { tokens.canvasBg }
            else if !reduceMotion && !isStatic && !Self.isUiTestOffline && Self.supportsMetalShader {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { ctx in
                    metalBackdrop(elapsed: Float(ctx.date.timeIntervalSince1970.truncatingRemainder(dividingBy: 3600.0)))
                }
            } else if Self.supportsMetalShader && !reduceMotion { metalBackdrop(elapsed: 14.7) }
            else { fallbackMeshView }
        }
        .ignoresSafeArea()
    }

    private func metalBackdrop(elapsed: Float) -> some View {
        GeometryReader { proxy in
            let w = max(Float(proxy.size.width), 1), h = max(Float(proxy.size.height), 1), c = tokens.meshColors
            Rectangle().fill(tokens.canvasBg).colorEffect(ShaderLibrary.sitaraAtmosphere(
                .float2(w, h), .float(elapsed), .float(min(max(energy, 0), 1)), .float(tokens.isDark ? 1 : 0),
                .color(tokens.canvasBg), .color(c.indices.contains(0) ? c[0] : tokens.surfaceBg),
                .color(c.indices.contains(1) ? c[1] : tokens.elevatedBg), .color(c.indices.contains(2) ? c[2] : tokens.surfaceBg),
                .color(c.indices.contains(3) ? c[3] : tokens.canvasBg)
            ))
        }
    }

    private var fallbackMeshView: some View {
        Canvas { ctx, size in
            let w = max(size.width, 1), h = max(size.height, 1), maxDim = max(w, h)
            let pulse = CGFloat(1.0 + min(max(energy, 0), 1) * 0.14), rect = CGRect(origin: .zero, size: size)
            ctx.fill(Path(rect), with: .color(tokens.canvasBg))
            let anchors: [(CGFloat, CGFloat, CGFloat, Double)] = [
                (0.18, 0.20, 0.68, tokens.isDark ? 0.34 : 0.22), (0.82, 0.26, 0.62, tokens.isDark ? 0.30 : 0.18),
                (0.46, 0.88, 0.56, tokens.isDark ? 0.24 : 0.16), (0.84, 0.77, 0.58, tokens.isDark ? 0.26 : 0.16),
            ]
            for (idx, sp) in anchors.enumerated() {
                let col = tokens.meshColors.indices.contains(idx) ? tokens.meshColors[idx] : tokens.surfaceBg
                let center = CGPoint(x: w * sp.0, y: h * sp.1), radius = maxDim * sp.2 * pulse
                let grad = Gradient(stops: [.init(color: col.opacity(sp.3), location: 0),
                                            .init(color: col.opacity(sp.3 * 0.4), location: 0.5), .init(color: .clear, location: 1)])
                ctx.fill(Path(ellipseIn: CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2)),
                         with: .radialGradient(grad, center: center, startRadius: 0, endRadius: radius))
            }
            if tokens.isDark {
                ctx.fill(Path(rect), with: .linearGradient(
                    Gradient(stops: [.init(color: .black.opacity(0.12), location: 0), .init(color: .black.opacity(0.32), location: 1)]),
                    startPoint: .zero, endPoint: CGPoint(x: 0, y: h)
                ))
            }
        }
    }
}

/// Tactile hardware press button style matching DESIGN.md (`scale 0.97` in 150ms ease-out).
struct CarbonPressButtonStyle: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label.scaleEffect(configuration.isPressed ? 0.97 : 1.0)
            .opacity(configuration.isPressed ? 0.90 : 1.0).animation(.easeOut(duration: 0.15), value: configuration.isPressed)
    }
}

/// Accessible switch row isolating the UISwitch hit frame for reliable touch & XCUITest tapping.
struct CarbonToggleRow<LabelContent: View>: View {
    @Binding var isOn: Bool; let tint: Color; var identifier: String? = nil
    let accessibilityLabel: String; @ViewBuilder let label: () -> LabelContent
    var body: some View {
        HStack(spacing: 12) {
            label(); Spacer(minLength: 8)
            Toggle("", isOn: $isOn).labelsHidden().tint(tint).frame(minWidth: 51, minHeight: 44)
                .carbonAccessibility(id: identifier, label: accessibilityLabel)
        }
    }
}

extension View {
    @ViewBuilder func carbonAccessibility(id: String? = nil, label: String? = nil) -> some View {
        switch (id, label) {
        case (.some(let id), .some(let label)): self.accessibilityIdentifier(id).accessibilityLabel(label)
        case (.some(let id), .none): self.accessibilityIdentifier(id)
        case (.none, .some(let label)): self.accessibilityLabel(label)
        case (.none, .none): self
        }
    }
    func carbonSurface(_ tokens: CarbonTokens, radius: CGFloat = 16, elevated: Bool = false, bordered: Bool = true) -> some View {
        self.background(RoundedRectangle(cornerRadius: radius, style: .continuous)
            .fill((elevated ? tokens.elevatedBg : tokens.surfaceBg).opacity(elevated ? 0.92 : 0.88)))
            .overlay(RoundedRectangle(cornerRadius: radius, style: .continuous).stroke(bordered ? tokens.hairline : .clear, lineWidth: bordered ? 1 : 0))
    }
}

struct CarbonHairlineDivider: View {
    let tokens: CarbonTokens
    var body: some View { Rectangle().fill(tokens.hairline).frame(height: 1) }
}

struct CarbonSectionHeader: View {
    let title: String; var trailing: String? = nil; var compact: Bool = false; let tokens: CarbonTokens
    var body: some View {
        HStack(alignment: .firstTextBaseline) {
            Text(title).font(compact ? .caption.weight(.semibold) : .headline.weight(.bold))
                .foregroundStyle(compact ? tokens.textMuted : tokens.textPrimary)
            Spacer()
            if let trailing { Text(trailing).font(.caption.monospacedDigit().weight(.semibold)).foregroundStyle(tokens.textMuted) }
        }
    }
}

struct CarbonPillButton: View {
    let title: String; var icon: String? = nil; var isProminent: Bool = true; var fullWidth: Bool = false
    var minHeight: CGFloat = 44; var identifier: String? = nil; var accessibilityLabel: String? = nil
    let tokens: CarbonTokens; let action: () -> Void
    var body: some View {
        Button(action: action) {
            HStack(spacing: 7) {
                if let icon { Image(systemName: icon).font(.caption.weight(.bold)) }
                Text(title).font(.subheadline.weight(.semibold)).lineLimit(1)
            }
            .foregroundStyle(isProminent ? tokens.onPrimaryControl : tokens.textPrimary).padding(.horizontal, 16)
            .frame(maxWidth: fullWidth ? .infinity : nil, minHeight: minHeight)
            .background(isProminent ? tokens.primaryControl : tokens.elevatedBg, in: Capsule())
            .overlay(Capsule().stroke(isProminent ? .clear : tokens.hairline, lineWidth: 1)).contentShape(Capsule())
        }
        .buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: identifier, label: accessibilityLabel ?? title)
    }
}

struct CarbonActionChip: View {
    let title: String; var icon: String? = nil; var swatchColor: Color? = nil
    var isSelected: Bool = false; var isHighlighted: Bool = false; var fullWidth: Bool = false
    var radius: CGFloat? = nil; var minHeight: CGFloat = 44; var identifier: String? = nil
    var accessibilityLabel: String? = nil; let tokens: CarbonTokens; let action: () -> Void
    var body: some View {
        let shape = RoundedRectangle(cornerRadius: radius ?? 999, style: .continuous)
        let fg: Color = isSelected ? tokens.onAccent : (isHighlighted ? tokens.signalGold : tokens.textPrimary)
        let bg: Color = isSelected ? tokens.accent : tokens.elevatedBg.opacity(0.9)
        let border: Color = isHighlighted && !isSelected ? tokens.signalGold.opacity(0.45) : tokens.hairline
        Button(action: action) {
            HStack(spacing: 7) {
                if let swatchColor { Circle().fill(swatchColor).frame(width: 14, height: 14).overlay(Circle().stroke(tokens.hairline, lineWidth: 0.75)) }
                if let icon { Image(systemName: icon).font(.caption.weight(.semibold)) }
                Text(title).font(.caption.weight(isSelected ? .bold : .semibold)).lineLimit(1)
            }
            .foregroundStyle(fg).padding(.horizontal, fullWidth ? 10 : 14)
            .frame(maxWidth: fullWidth ? .infinity : nil, minHeight: minHeight)
            .background(bg, in: shape).overlay(shape.stroke(isSelected ? .clear : border, lineWidth: 1)).contentShape(shape)
        }
        .buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: identifier, label: accessibilityLabel ?? title)
    }
}

struct CarbonCircleIconButton: View {
    let icon: String; var iconSize: CGFloat = 15; var size: CGFloat = 44; var filled: Bool = true
    var identifier: String? = nil; let accessibilityLabel: String; let tokens: CarbonTokens; let action: () -> Void
    var body: some View {
        Button(action: action) {
            Image(systemName: icon).font(.system(size: iconSize, weight: .semibold)).foregroundStyle(tokens.textPrimary)
                .frame(width: size, height: size).background(filled ? tokens.elevatedBg.opacity(0.85) : Color.clear, in: Circle())
                .overlay(Circle().stroke(filled ? tokens.hairline : .clear, lineWidth: 1)).contentShape(Circle())
        }
        .buttonStyle(CarbonPressButtonStyle()).carbonAccessibility(id: identifier, label: accessibilityLabel)
    }
}

struct CarbonSignalBadge: View {
    let text: String; let isPure: Bool; var bordered: Bool = false; let tokens: CarbonTokens
    var body: some View {
        HStack(spacing: 6) {
            Circle().fill(isPure ? tokens.pureEmerald : tokens.signalGold).frame(width: 7, height: 7)
            Text(text).font(.caption2.monospaced().weight(.bold)).foregroundStyle(isPure ? tokens.pureEmerald : tokens.textSecondary)
        }
        .padding(.horizontal, bordered ? 10 : 0).frame(minHeight: bordered ? 32 : 24)
        .background(bordered ? tokens.elevatedBg.opacity(0.9) : Color.clear, in: Capsule())
        .overlay(Capsule().stroke(bordered ? tokens.hairline : .clear, lineWidth: 1))
    }
}
