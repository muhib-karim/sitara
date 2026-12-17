import Metal
import SwiftUI

extension Color {
    init(argb: UInt32) {
        let a = Double((argb >> 24) & 0xFF) / 255.0
        let r = Double((argb >> 16) & 0xFF) / 255.0
        let g = Double((argb >> 8) & 0xFF) / 255.0
        let b = Double(argb & 0xFF) / 255.0
        self.init(.sRGB, red: r, green: g, blue: b, opacity: a)
    }

    func toArgbUInt32() -> UInt32 {
        let resolved = self.resolve(in: EnvironmentValues())
        let a = UInt32((max(0.0, min(1.0, Double(resolved.opacity))) * 255.0).rounded())
        let r = UInt32((max(0.0, min(1.0, Double(resolved.red))) * 255.0).rounded())
        let g = UInt32((max(0.0, min(1.0, Double(resolved.green))) * 255.0).rounded())
        let b = UInt32((max(0.0, min(1.0, Double(resolved.blue))) * 255.0).rounded())
        return (a << 24) | (r << 16) | (g << 8) | b
    }
}

struct CarbonTokens: Equatable {
    let isDark: Bool
    let isPureOled: Bool
    let material: SurfaceMaterial
    let canvasBg: Color
    let surfaceBg: Color
    let elevatedBg: Color
    let dockBg: Color
    let textPrimary: Color
    let textSecondary: Color
    let textMuted: Color
    let hairline: Color
    let primaryControl: Color
    let onPrimaryControl: Color
    let signalGold: Color
    let pureEmerald: Color
    let accent: Color
    let onAccent: Color
    let meshColors: [Color]

    // Convenience surface aliases matching view callers
    var background: Color { canvasBg }
    var surface: Color { surfaceBg }
    var elevatedSurface: Color { elevatedBg }

    static func resolve(
        themeMode: SitaraThemeMode,
        material: SurfaceMaterial,
        palette: SitaraPalette,
        systemScheme: ColorScheme,
        meshArgb: [UInt32]? = nil,
        darkOverride: Bool? = nil
    ) -> CarbonTokens {
        resolve(
            mode: themeMode,
            material: material,
            palette: palette,
            colorScheme: systemScheme,
            meshArgb: meshArgb,
            darkOverride: darkOverride
        )
    }

    static func resolve(
        mode: SitaraThemeMode = .dark,
        material: SurfaceMaterial = .liquidGlass,
        palette: SitaraPalette = .sitara,
        colorScheme: ColorScheme = .dark,
        meshArgb: [UInt32]? = nil,
        darkOverride: Bool? = nil
    ) -> CarbonTokens {
        let isDark: Bool
        if let darkOverride {
            isDark = darkOverride
        } else {
            switch mode {
            case .system:
                isDark = (colorScheme == .dark)
            case .light:
                isDark = false
            case .dark:
                isDark = true
            }
        }

        let isPureOled = isDark && material == .pureOled
        let pureEmeraldHex: UInt32 = 0xFF2DD4BF

        let canvasHex: UInt32
        let surfaceHex: UInt32
        let elevatedHex: UInt32
        let dockHex: UInt32
        let textPrimaryHex: UInt32
        let textSecondaryHex: UInt32
        let textMutedHex: UInt32
        let primaryControlHex: UInt32
        let onPrimaryControlHex: UInt32
        let signalGoldHex: UInt32
        let hairline: Color

        if isPureOled {
            canvasHex = 0xFF000000
            surfaceHex = 0xFF050507
            elevatedHex = 0xFF101013
            dockHex = 0xFF08080A
            textPrimaryHex = 0xFFF5F5F7
            textSecondaryHex = 0xFF9A9AA3
            textMutedHex = 0xFF71717A
            primaryControlHex = 0xFFF5F5F7
            onPrimaryControlHex = 0xFF08080A
            signalGoldHex = 0xFFF5B841
            hairline = Color.white.opacity(0.11)
        } else if isDark {
            canvasHex = 0xFF08080A
            surfaceHex = 0xFF111114
            elevatedHex = 0xFF18181C
            dockHex = 0xFF0E0E12
            textPrimaryHex = 0xFFF5F5F7
            textSecondaryHex = 0xFF9A9AA3
            textMutedHex = 0xFF71717A
            primaryControlHex = 0xFFF5F5F7
            onPrimaryControlHex = 0xFF08080A
            signalGoldHex = 0xFFF5B841
            hairline = Color.white.opacity(0.08)
        } else {
            canvasHex = 0xFFF6F5F2
            surfaceHex = 0xFFFFFFFF
            elevatedHex = 0xFFECEAE4
            dockHex = 0xFFFFFFFF
            textPrimaryHex = 0xFF111113
            textSecondaryHex = 0xFF5A5C66
            textMutedHex = 0xFF787A85
            primaryControlHex = 0xFF111113
            onPrimaryControlHex = 0xFFFFFFFF
            signalGoldHex = 0xFF874B00
            hairline = Color(argb: 0xFF111113).opacity(0.08)
        }

        let (accentHex, onAccentHex) = resolveAccentPair(
            palette: palette,
            isDark: isDark,
            backgrounds: [canvasHex, surfaceHex, elevatedHex]
        )

        let meshHexes = resolveMeshHexes(
            isDark: isDark,
            isPureOled: isPureOled,
            palette: palette,
            surfaceHex: surfaceHex,
            meshArgb: meshArgb
        )

        return CarbonTokens(
            isDark: isDark,
            isPureOled: isPureOled,
            material: material,
            canvasBg: Color(argb: canvasHex),
            surfaceBg: Color(argb: surfaceHex),
            elevatedBg: Color(argb: elevatedHex),
            dockBg: Color(argb: dockHex),
            textPrimary: Color(argb: textPrimaryHex),
            textSecondary: Color(argb: textSecondaryHex),
            textMuted: Color(argb: textMutedHex),
            hairline: hairline,
            primaryControl: Color(argb: primaryControlHex),
            onPrimaryControl: Color(argb: onPrimaryControlHex),
            signalGold: Color(argb: signalGoldHex),
            pureEmerald: Color(argb: pureEmeraldHex),
            accent: Color(argb: accentHex),
            onAccent: Color(argb: onAccentHex),
            meshColors: meshHexes.map { Color(argb: $0) }
        )
    }

    // MARK: - Palette Contrast & Mesh Helpers

    private static func resolveAccentPair(
        palette: SitaraPalette,
        isDark: Bool,
        backgrounds: [UInt32]
    ) -> (UInt32, UInt32) {
        if palette == .sitara {
            return isDark ? (0xFFF5F5F7, 0xFF08080A) : (0xFF111113, 0xFFFFFFFF)
        }
        let seedHex: UInt32 = if !isDark && palette == .saffronDusk {
            0xFF874B00
        } else {
            palette.accentHex
        }
        let readable = ensureReadableAccent(seedHex, against: backgrounds, isDark: isDark)
        let darkInk: UInt32 = 0xFF08080A
        let lightInk: UInt32 = 0xFFFFFFFF
        let onAccent = wcagContrast(readable, lightInk) >= wcagContrast(readable, darkInk) ? lightInk : darkInk
        return (readable, onAccent)
    }

    private static func resolveMeshHexes(
        isDark: Bool,
        isPureOled: Bool,
        palette: SitaraPalette,
        surfaceHex: UInt32,
        meshArgb: [UInt32]?
    ) -> [UInt32] {
        if isPureOled {
            return [0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000]
        }
        if let meshArgb, meshArgb.count >= 4 {
            return meshArgb.prefix(4).map { raw in
                if isDark {
                    return blendArgb(surfaceHex, raw, t: 0.78)
                }
                let luma = relativeLuminance(raw)
                return luma < 0.45
                    ? blendArgb(0xFFF6F5F2, raw, t: 0.20)
                    : blendArgb(0xFFF6F5F2, raw, t: 0.72)
            }
        }
        if isDark {
            if palette == .sitara {
                return [0xFF1C1C24, 0xFF241E18, 0xFF15151B, 0xFF0B0B0F]
            }
            return [
                blendArgb(0xFF111114, palette.swatchHex, t: 0.34),
                blendArgb(0xFF18181C, palette.accentHex, t: 0.24),
                blendArgb(0xFF0E0E12, palette.swatchHex, t: 0.20),
                blendArgb(0xFF08080A, palette.swatchHex, t: 0.14)
            ]
        } else {
            if palette == .sitara {
                return [0xFFECEAE4, 0xFFF2EFE8, 0xFFE6E3DC, 0xFFF6F5F2]
            }
            return [
                blendArgb(0xFFF6F5F2, palette.swatchHex, t: 0.14),
                blendArgb(0xFFF6F5F2, palette.accentHex, t: 0.10),
                blendArgb(0xFFECEAE4, palette.swatchHex, t: 0.08),
                blendArgb(0xFFF6F5F2, palette.swatchHex, t: 0.05)
            ]
        }
    }

    private static func srgbChannelToLinear(_ channel: UInt32) -> Double {
        let c = Double(channel & 0xFF) / 255.0
        return c <= 0.04045 ? (c / 12.92) : pow((c + 0.055) / 1.055, 2.4)
    }

    private static func relativeLuminance(_ argb: UInt32) -> Double {
        let r = srgbChannelToLinear((argb >> 16) & 0xFF)
        let g = srgbChannelToLinear((argb >> 8) & 0xFF)
        let b = srgbChannelToLinear(argb & 0xFF)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }

    private static func wcagContrast(_ a: UInt32, _ b: UInt32) -> Double {
        let la = relativeLuminance(a)
        let lb = relativeLuminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private static func blendArgb(_ a: UInt32, _ b: UInt32, t: Double) -> UInt32 {
        let u = max(0.0, min(1.0, t))
        let ar = Double((a >> 16) & 0xFF), ag = Double((a >> 8) & 0xFF), ab = Double(a & 0xFF)
        let br = Double((b >> 16) & 0xFF), bg = Double((b >> 8) & 0xFF), bb = Double(b & 0xFF)
        let r = UInt32((ar + (br - ar) * u).rounded()) & 0xFF
        let g = UInt32((ag + (bg - ag) * u).rounded()) & 0xFF
        let bl = UInt32((ab + (bb - ab) * u).rounded()) & 0xFF
        return 0xFF00_0000 | (r << 16) | (g << 8) | bl
    }

    private static func ensureReadableAccent(
        _ hex: UInt32,
        against backgrounds: [UInt32],
        isDark: Bool
    ) -> UInt32 {
        func isReadable(_ candidate: UInt32) -> Bool {
            let bestInk: UInt32 = wcagContrast(candidate, 0xFFFFFFFF) >= wcagContrast(candidate, 0xFF08080A)
                ? 0xFFFFFFFF
                : 0xFF08080A
            return backgrounds.allSatisfy { wcagContrast(candidate, $0) >= 4.5 }
                && wcagContrast(candidate, bestInk) >= 4.5
        }
        if isReadable(hex) { return hex }
        let target: UInt32 = isDark ? 0xFFF5F5F7 : 0xFF111113
        for step in 1...24 {
            let candidate = blendArgb(hex, target, t: Double(step) / 24.0)
            if isReadable(candidate) { return candidate }
        }
        return target
    }
}

private struct SitaraTokensKey: EnvironmentKey {
    static let defaultValue: CarbonTokens = CarbonTokens.resolve()
}

extension EnvironmentValues {
    var sitaraTokens: CarbonTokens {
        get { self[SitaraTokensKey.self] }
        set { self[SitaraTokensKey.self] = newValue }
    }
}

/// Canonical flat geometric Sitara split-orbital acoustic mark (`viewBox 20..88`).
struct SitaraOrbitalMark: Shape {
    func path(in rect: CGRect) -> Path {
        let side = min(rect.width, rect.height)
        guard side > 0 else { return Path() }

        // Normalize SVG coordinates in viewBox (20, 20, 68, 68) centered at (54, 54).
        let scale = side / 68.0
        let center = CGPoint(x: rect.midX, y: rect.midY)
        let rOut = 28.5 * scale
        let rIn = 19.0 * scale
        let rCore = 8.0 * scale

        func point(angleDegrees: Double, radius: CGFloat) -> CGPoint {
            let rad = angleDegrees * (.pi / 180.0)
            return CGPoint(
                x: center.x + radius * CGFloat(cos(rad)),
                y: center.y + radius * CGFloat(sin(rad))
            )
        }

        var path = Path()

        // Upper-left split orbital arc: (27.22, 63.75) -> (71.55, 31.54), 160°..308°
        path.move(to: point(angleDegrees: 160.0, radius: rOut))
        path.addArc(
            center: center,
            radius: rOut,
            startAngle: .degrees(160.0),
            endAngle: .degrees(308.0),
            clockwise: false
        )
        path.addArc(
            center: center,
            radius: rIn,
            startAngle: .degrees(308.0),
            endAngle: .degrees(160.0),
            clockwise: true
        )
        path.closeSubpath()

        // Lower-right split orbital arc: (80.78, 44.25) -> (36.45, 76.46), -20°..128°
        path.move(to: point(angleDegrees: -20.0, radius: rOut))
        path.addArc(
            center: center,
            radius: rOut,
            startAngle: .degrees(-20.0),
            endAngle: .degrees(128.0),
            clockwise: false
        )
        path.addArc(
            center: center,
            radius: rIn,
            startAngle: .degrees(128.0),
            endAngle: .degrees(-20.0),
            clockwise: true
        )
        path.closeSubpath()

        // Central acoustic core circle: cx=54, cy=54, r=8
        path.addEllipse(in: CGRect(
            x: center.x - rCore,
            y: center.y - rCore,
            width: rCore * 2.0,
            height: rCore * 2.0
        ))

        return path
    }
}

struct AtmosphericBackdropView: View {
    let tokens: CarbonTokens
    let energy: Float
    let reduceMotion: Bool

    private static let supportsMetalShader: Bool = {
        ProcessInfo.processInfo.environment["XCODE_RUNNING_FOR_PREVIEWS"] != "1"
            && MTLCreateSystemDefaultDevice() != nil
    }()

    init(tokens: CarbonTokens, energy: Float = 0, reduceMotion: Bool = false) {
        self.tokens = tokens
        self.energy = energy
        self.reduceMotion = reduceMotion
    }

    init(tokens: CarbonTokens, energy: Double, reduceMotion: Bool = false) {
        self.tokens = tokens
        self.energy = Float(energy)
        self.reduceMotion = reduceMotion
    }

    var body: some View {
        Group {
            if tokens.isPureOled {
                tokens.canvasBg
            } else if !reduceMotion && Self.supportsMetalShader {
                TimelineView(.animation(minimumInterval: 1.0 / 30.0)) { context in
                    GeometryReader { proxy in
                        let width = max(Float(proxy.size.width), 1.0)
                        let height = max(Float(proxy.size.height), 1.0)
                        let elapsed = Float(context.date.timeIntervalSince1970.truncatingRemainder(dividingBy: 3600.0))
                        let clampedEnergy = min(max(energy, 0.0), 1.0)
                        let c = tokens.meshColors
                        let c1 = c.indices.contains(0) ? c[0] : tokens.surfaceBg
                        let c2 = c.indices.contains(1) ? c[1] : tokens.elevatedBg
                        let c3 = c.indices.contains(2) ? c[2] : tokens.surfaceBg
                        let c4 = c.indices.contains(3) ? c[3] : tokens.canvasBg

                        Rectangle()
                            .fill(tokens.canvasBg)
                            .colorEffect(
                                ShaderLibrary.sitaraAtmosphere(
                                    .float2(width, height),
                                    .float(elapsed),
                                    .float(clampedEnergy),
                                    .float(tokens.isDark ? 1.0 : 0.0),
                                    .color(tokens.canvasBg),
                                    .color(c1),
                                    .color(c2),
                                    .color(c3),
                                    .color(c4)
                                )
                            )
                    }
                }
            } else {
                fallbackMeshView
            }
        }
        .ignoresSafeArea()
    }

    private var fallbackMeshView: some View {
        Canvas { ctx, size in
            let w = max(size.width, 1)
            let h = max(size.height, 1)
            let maxDim = max(w, h)
            let pulse = CGFloat(1.0 + min(max(energy, 0), 1) * 0.14)
            let rect = CGRect(origin: .zero, size: size)

            ctx.fill(Path(rect), with: .color(tokens.canvasBg))

            let colors = tokens.meshColors
            let anchors: [(CGFloat, CGFloat, CGFloat, Double)] = [
                (0.18, 0.20, 0.68, tokens.isDark ? 0.34 : 0.22),
                (0.82, 0.26, 0.62, tokens.isDark ? 0.30 : 0.18),
                (0.46, 0.88, 0.56, tokens.isDark ? 0.24 : 0.16),
                (0.84, 0.77, 0.58, tokens.isDark ? 0.26 : 0.16)
            ]

            for (idx, spec) in anchors.enumerated() {
                let col = colors.indices.contains(idx) ? colors[idx] : tokens.surfaceBg
                let center = CGPoint(x: w * spec.0, y: h * spec.1)
                let radius = maxDim * spec.2 * pulse
                let gradient = Gradient(stops: [
                    .init(color: col.opacity(spec.3), location: 0.0),
                    .init(color: col.opacity(spec.3 * 0.4), location: 0.5),
                    .init(color: .clear, location: 1.0)
                ])
                ctx.fill(
                    Path(ellipseIn: CGRect(
                        x: center.x - radius,
                        y: center.y - radius,
                        width: radius * 2,
                        height: radius * 2
                    )),
                    with: .radialGradient(gradient, center: center, startRadius: 0, endRadius: radius)
                )
            }

            if tokens.isDark {
                let scrim = Gradient(stops: [
                    .init(color: Color.black.opacity(0.12), location: 0),
                    .init(color: Color.black.opacity(0.32), location: 1)
                ])
                ctx.fill(
                    Path(rect),
                    with: .linearGradient(scrim, startPoint: .zero, endPoint: CGPoint(x: 0, y: h))
                )
            }
        }
    }
}
