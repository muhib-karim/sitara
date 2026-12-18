import SwiftUI

enum NowPlayingMode: String, CaseIterable, Identifiable {
    case playing, lyrics, queue
    var id: String { rawValue }
    @MainActor func title(in store: SitaraStore) -> String {
        switch self {
        case .playing: store.l("mode_playing", en: "Playing", bn: "চলছে")
        case .lyrics: store.l("mode_lyrics", en: "Lyrics", bn: "লিরিকস")
        case .queue: store.l("mode_queue", en: "Queue", bn: "পরবর্তী")
        }
    }
}

/// Full-screen Carbon Studio Now Playing sheet with SponsorBlock scrubber, Signal Path, Lyrics, and Queue.
struct NowPlayingSheet: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    @State private var mode: NowPlayingMode = .playing
    @State private var showSignalPath = false
    @State private var showPosterStudio = false

    var body: some View {
        ZStack {
            AtmosphericBackdropView(tokens: tokens, energy: Double(store.telemetry.rms),
                                    reduceMotion: reduceMotion, isStatic: !store.isPlaying)
                .ignoresSafeArea()
            VStack(spacing: 14) {
                topBar
                switch mode {
                case .playing: playingStage
                case .lyrics: LyricsView(onOpenPoster: { showPosterStudio = true })
                case .queue: queueStage
                }
            }
            .padding(.horizontal, 20).padding(.top, 14).padding(.bottom, 20)
        }
        .sheet(isPresented: $showSignalPath) { SignalPathSheet().environment(store).environment(\.sitaraTokens, tokens) }
        .sheet(isPresented: $showPosterStudio) { PosterStudioView().environment(store).environment(\.sitaraTokens, tokens) }
    }

    private var topBar: some View {
        HStack(spacing: 10) {
            CarbonCircleIconButton(icon: "chevron.down", iconSize: 17, identifier: "player-dismiss",
                                   accessibilityLabel: store.l("dismiss_player", en: "Dismiss player", bn: "প্লেয়ার বন্ধ করুন"),
                                   tokens: tokens) { dismiss() }
            HStack(spacing: 4) {
                ForEach(NowPlayingMode.allCases) { item in
                    let sel = mode == item
                    Button { mode = item } label: {
                        Text(item.title(in: store)).font(.caption.weight(sel ? .bold : .medium))
                            .foregroundStyle(sel ? tokens.onAccent : tokens.textSecondary)
                            .frame(maxWidth: .infinity, minHeight: 38).background(Capsule().fill(sel ? tokens.accent : .clear))
                    }
                    .buttonStyle(.plain).carbonAccessibility(id: "player-mode-\(item.rawValue)", label: item.title(in: store))
                }
            }
            .padding(3).frame(maxWidth: .infinity)
            .background(tokens.elevatedSurface.opacity(0.85), in: Capsule())
            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            .accessibilityElement(children: .contain).accessibilityIdentifier("player-mode-selector")

            CarbonCircleIconButton(icon: "square.and.arrow.up.on.square", identifier: "player-poster-btn",
                                   accessibilityLabel: store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও"),
                                   tokens: tokens) { showPosterStudio = true }
        }
    }

    @ViewBuilder
    private var playingStage: some View {
        if let track = store.currentTrack {
            let sponsorBands = store.sponsorBlockEnabled
                ? track.sponsorSegments.map { ($0.startSec, $0.endSec, $0.category.lowercased()) } : []
            ScrollView {
                VStack(spacing: 18) {
                    artworkStage(track).padding(.top, 4)
                    HStack(alignment: .center, spacing: 12) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(track.title).font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                                .lineLimit(2).environment(\.layoutDirection, track.isRtl ? .rightToLeft : .leftToRight)
                            Text("\(track.artist) · \(track.album)").font(.subheadline).foregroundStyle(tokens.textSecondary).lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        let liked = store.isLiked(track)
                        Button { store.toggleLike(track) } label: {
                            Image(systemName: liked ? "heart.fill" : "heart").font(.system(size: 20, weight: .semibold))
                                .foregroundStyle(liked ? tokens.signalGold : tokens.textSecondary).frame(width: 44, height: 44)
                        }
                        .buttonStyle(CarbonPressButtonStyle())
                        .carbonAccessibility(id: "player-like",
                                             label: liked ? store.l("action_unlike", en: "Unlike", bn: "পছন্দ সরান") : store.l("action_like", en: "Like", bn: "পছন্দ করুন"))
                    }
                    signalPillRow
                    SponsorScrubberView(positionSec: store.positionSec, durationSec: max(1, store.durationSec),
                                        sponsorBands: sponsorBands, loopASec: store.loopASec, loopBSec: store.loopBSec,
                                        tokens: tokens) { store.seek(to: $0) }
                    HStack {
                        Text(store.formattedClock(store.positionSec))
                        Spacer()
                        Text("-\(store.formattedClock(max(0, store.durationSec - store.positionSec)))")
                    }
                    .font(.caption.monospacedDigit().weight(.medium)).foregroundStyle(tokens.textSecondary)
                    transportCluster
                    CarbonHairlineDivider(tokens: tokens)
                    utilityRow
                }
                .padding(.bottom, 12)
            }
            .scrollIndicators(.hidden)
        } else {
            Spacer()
            Text(store.l("no_track_selected", en: "Select a track to play.", bn: "শুনতে একটি গান বেছে নিন।")).foregroundStyle(tokens.textSecondary)
            Spacer()
        }
    }

    @ViewBuilder
    private func artworkStage(_ track: SitaraTrack) -> some View {
        let scale: CGFloat = store.isPlaying || reduceMotion ? 1.0 : 0.94
        Group {
            if store.artStyle == .vinyl {
                ZStack {
                    Circle().fill(Color(red: 0.05, green: 0.05, blue: 0.06)).frame(width: 248, height: 248)
                        .overlay(Circle().stroke(.white.opacity(0.14), lineWidth: 1))
                        .overlay(ForEach(1..<7, id: \.self) { Circle().stroke(.white.opacity(0.06), lineWidth: 0.75).padding(CGFloat($0) * 14) })
                    TrackArtworkView(track: track, tokens: tokens, size: 130, cornerRadius: 65)
                    Circle().fill(tokens.background).frame(width: 18, height: 18)
                }
            } else {
                TrackArtworkView(track: track, tokens: tokens, size: 268, cornerRadius: store.artStyle == .fullBleed ? 22 : 16)
            }
        }
        .scaleEffect(scale).shadow(color: .black.opacity(tokens.isDark ? 0.55 : 0.16), radius: 22, y: 10)
        .animation(reduceMotion ? nil : .spring(response: 0.45, dampingFraction: 0.8), value: store.isPlaying)
        .onTapGesture {
            let all = PlayerArtStyle.allCases
            if let idx = all.firstIndex(of: store.artStyle) { store.artStyle = all[(idx + 1) % all.count] }
        }
    }

    private var signalPillRow: some View {
        let path = store.signalPath, badge = store.pureBypass ? "PURE" : path.compactBadge
        let keyPart = path.camelotKey.flatMap { $0.isEmpty ? nil : " · \($0)" } ?? ""
        return HStack {
            Button { showSignalPath = true } label: {
                HStack(spacing: 7) {
                    Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 7, height: 7)
                    Text("\(path.bitDepthLabel) · \(path.sampleRateHz / 1000) kHz · \(badge)\(keyPart)")
                        .font(.caption.monospaced().weight(.semibold))
                        .foregroundStyle(store.pureBypass ? tokens.pureEmerald : tokens.textPrimary)
                    Image(systemName: "chevron.right").font(.caption2.weight(.bold)).foregroundStyle(tokens.textMuted)
                }
                .frame(minHeight: 44).contentShape(Rectangle())
            }
            .buttonStyle(CarbonPressButtonStyle())
            .carbonAccessibility(id: "player-signal-pill", label: store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ"))
            Spacer()
            CarbonActionChip(title: store.l("mode_lyrics", en: "Lyrics", bn: "লিরিকস"),
                             icon: "quote.bubble", identifier: "player-lyrics-btn", tokens: tokens) { mode = .lyrics }
        }
    }

    private var transportCluster: some View {
        HStack(spacing: 18) {
            Button { store.shuffleEnabled.toggle() } label: {
                Image(systemName: "shuffle").font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(store.shuffleEnabled ? tokens.signalGold : tokens.textSecondary).frame(width: 44, height: 44)
            }
            .buttonStyle(CarbonPressButtonStyle()).accessibilityLabel(store.l("shuffle", en: "Shuffle", bn: "শাফল"))

            Button { store.previousTrack() } label: {
                Image(systemName: "backward.fill").font(.system(size: 24, weight: .semibold)).foregroundStyle(tokens.textPrimary).frame(width: 52, height: 52)
            }
            .buttonStyle(CarbonPressButtonStyle())
            .carbonAccessibility(id: "player-prev", label: store.l("action_previous", en: "Previous track", bn: "আগের গান"))

            Button { store.togglePlayPause() } label: {
                Image(systemName: store.isPlaying ? "pause.fill" : "play.fill").font(.system(size: 28, weight: .bold))
                    .foregroundStyle(tokens.onAccent).frame(width: 68, height: 68).background(tokens.accent, in: Circle())
            }
            .buttonStyle(CarbonPressButtonStyle())
            .carbonAccessibility(id: "player-play", label: store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান"))

            Button { store.nextTrack() } label: {
                Image(systemName: "forward.fill").font(.system(size: 24, weight: .semibold)).foregroundStyle(tokens.textPrimary).frame(width: 52, height: 52)
            }
            .buttonStyle(CarbonPressButtonStyle())
            .carbonAccessibility(id: "player-next", label: store.l("action_next", en: "Next track", bn: "পরের গান"))

            Button {
                let all = RepeatMode.allCases
                if let idx = all.firstIndex(of: store.repeatMode) { store.repeatMode = all[(idx + 1) % all.count] }
            } label: {
                Image(systemName: store.repeatMode == .one ? "repeat.1" : "repeat").font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(store.repeatMode == .off ? tokens.textSecondary : tokens.signalGold).frame(width: 44, height: 44)
            }
            .buttonStyle(CarbonPressButtonStyle()).accessibilityLabel(store.l("repeat", en: "Repeat", bn: "রিপিট"))
        }
        .padding(.vertical, 4)
    }

    private var utilityRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                Menu {
                    ForEach([Float(0.75), 1.0, 1.25, 1.5, 2.0], id: \.self) { rate in Button("\(String(format: "%.2gx", rate))") { store.speed = rate } }
                } label: { utilityChipLabel("gauge.with.dots.needle.33percent", "\(String(format: "%.2gx", store.speed))") }
                .accessibilityLabel(store.l("speed_label", en: "Playback speed", bn: "প্লেব্যাক গতি"))

                Menu {
                    Button(store.l("off_label", en: "Off", bn: "বন্ধ")) { store.setSleepTimer(minutes: 0) }
                    ForEach([15, 30, 60], id: \.self) { min in Button("\(min)m") { store.setSleepTimer(minutes: min) } }
                } label: {
                    let sleepText = (store.sleepRemainingSec ?? 0) > 0 ? store.formattedClock(Double(store.sleepRemainingSec ?? 0)) : store.l("sleep_short", en: "Sleep", bn: "স্লিপ")
                    utilityChipLabel("moon.zzz.fill", sleepText)
                }
                .accessibilityLabel(store.l("sleep_timer", en: "Sleep timer", bn: "স্লিপ টাইমার"))

                CarbonActionChip(title: store.loopASec != nil && store.loopBSec == nil ? "A → B" : "A–B",
                                 icon: "arrow.triangle.2.circlepath", isHighlighted: store.loopASec != nil,
                                 accessibilityLabel: store.l("ab_loop", en: "A-B loop", bn: "A–B প্র্যাকটিস লুপ"), tokens: tokens) {
                    if store.loopASec == nil { store.setLoopPointA() }
                    else if store.loopBSec == nil { store.setLoopPointB() }
                    else { store.clearLoopPoints() }
                }
                CarbonActionChip(title: "SponsorBlock", icon: "forward.frame.fill", isHighlighted: store.sponsorBlockEnabled,
                                 accessibilityLabel: store.l("sponsorblock_toggle", en: "SponsorBlock auto-skip", bn: "SponsorBlock স্বয়ংক্রিয় স্কিপ"),
                                 tokens: tokens) { store.sponsorBlockEnabled.toggle() }
            }
        }
    }

    private func utilityChipLabel(_ icon: String, _ text: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: icon).font(.caption.weight(.semibold)); Text(text).font(.caption.weight(.semibold))
        }
        .foregroundStyle(tokens.textPrimary).padding(.horizontal, 12).frame(minHeight: 44)
        .background(tokens.elevatedSurface.opacity(0.85), in: Capsule()).overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
    }

    private var queueStage: some View {
        VStack(spacing: 12) {
            HStack(spacing: 8) {
                Text("\(store.queue.count) \(store.l("tracks_count", en: "tracks", bn: "টি গান"))")
                    .font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textSecondary)
                Spacer()
                CarbonActionChip(title: store.l("harmonic_sort", en: "Harmonic mix", bn: "হারমোনিক ক্রম"), tokens: tokens) { store.sortQueueHarmonic() }
                CarbonActionChip(title: store.l("shuffle", en: "Shuffle", bn: "শাফল"), tokens: tokens) { store.shuffleRemainingQueue() }
            }
            ScrollView {
                LazyVStack(spacing: 0) {
                    ForEach(store.queue) { track in
                        SitaraTrackRow(track: track, isCurrent: store.currentTrack?.id == track.id, isLiked: store.isLiked(track),
                                       onPlay: { store.playTrack(track, inQueue: store.queue) }, onToggleLike: { store.toggleLike(track) })
                    }
                }
            }
            .scrollIndicators(.hidden)
        }
    }
}

/// Interactive hairline scrubber with proportional SponsorBlock ticks and A-B loop band.
private struct SponsorScrubberView: View {
    let positionSec, durationSec: Double; let sponsorBands: [(start: Double, end: Double, category: String)]
    let loopASec, loopBSec: Double?; let tokens: CarbonTokens; let onSeek: (Double) -> Void
    @State private var dragFraction: Double?
    private var activeFraction: Double { min(1, max(0, dragFraction ?? (durationSec > 0 ? positionSec / durationSec : 0))) }

    var body: some View {
        GeometryReader { geo in
            let w = max(1, geo.size.width), h: CGFloat = dragFraction != nil ? 6 : 3
            let progressW = w * activeFraction, thumbD: CGFloat = dragFraction != nil ? 14 : 10
            ZStack(alignment: .leading) {
                Capsule().fill(tokens.hairline).frame(height: h)
                ForEach(Array(sponsorBands.enumerated()), id: \.offset) { _, seg in
                    let s = min(1, max(0, seg.start / max(1, durationSec))), e = min(1, max(s, seg.end / max(1, durationSec)))
                    let color: Color = (seg.category.contains("intro") || seg.category.contains("outro")) ? tokens.pureEmerald.opacity(0.85)
                        : (seg.category.contains("sponsor") || seg.category.contains("promo") ? tokens.signalGold.opacity(0.9) : .purple.opacity(0.85))
                    Capsule().fill(color).frame(width: max(4, (e - s) * w), height: h).offset(x: s * w)
                }
                if let a = loopASec, let b = loopBSec, b > a {
                    let aF = min(1, max(0, a / max(1, durationSec))), bF = min(1, max(aF, b / max(1, durationSec)))
                    Capsule().fill(tokens.signalGold.opacity(0.65)).frame(width: max(4, (bF - aF) * w), height: h + 2).offset(x: aF * w)
                }
                Capsule().fill(tokens.accent).frame(width: max(0, progressW), height: h)
                Circle().fill(tokens.textPrimary).frame(width: thumbD, height: thumbD)
                    .offset(x: min(max(0, progressW - thumbD * 0.5), max(0, w - thumbD)))
            }
            .frame(height: 44).contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { dragFraction = min(1, max(0, $0.location.x / w)) }
                .onEnded { let f = min(1, max(0, $0.location.x / w)); dragFraction = nil; onSeek(f * durationSec) })
        }
        .frame(height: 44).accessibilityElement(children: .ignore)
        .accessibilityRepresentation {
            Slider(value: Binding(get: { positionSec }, set: { onSeek($0) }), in: 0...max(1, durationSec)).accessibilityIdentifier("player-scrubber")
        }
    }
}

/// Signal Path inspection modal displaying every DSP node and Pure Direct Bypass toggle.
struct SignalPathSheet: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.dismiss) private var dismiss

    var body: some View {
        let path = store.signalPath
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Circle().fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold).frame(width: 10, height: 10)
                            Text(path.verdictReason).font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                        }
                        Text("\(path.sampleRateHz) Hz · \(path.channelCount) ch · \(path.bitDepthLabel) · \(String(format: "%.1f", store.telemetry.lufs)) LUFS")
                            .font(.caption.monospaced()).foregroundStyle(tokens.textSecondary)
                    }
                    .padding(16).frame(maxWidth: .infinity, alignment: .leading).carbonSurface(tokens, radius: 16, elevated: true)

                    CarbonToggleRow(
                        isOn: Binding(get: { store.pureBypass }, set: { if $0 != store.pureBypass { store.togglePureBypass() } }),
                        tint: tokens.pureEmerald, identifier: "signal-pure-toggle",
                        accessibilityLabel: store.l("pure_bypass_title", en: "Pure Direct bypass", bn: "পিওর ডাইরেক্ট বাইপাস")
                    ) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(store.l("pure_bypass_title", en: "Pure Direct bypass", bn: "পিওর ডাইরেক্ট বাইপাস"))
                                .font(.subheadline.weight(.bold)).foregroundStyle(tokens.textPrimary)
                            Text(store.l("pure_bypass_sub", en: "Bypasses EQ, AutoEQ, Sing, Crossfeed, Spatial & Limiter.", bn: "ইকিউ, AutoEQ, সিং, ক্রসফিড, স্পেশাল ও লিমিটার বাইপাস করে।"))
                                .font(.caption).foregroundStyle(tokens.textSecondary)
                        }
                    }
                    .padding(14).frame(minHeight: 56).carbonSurface(tokens, radius: 16, elevated: true)

                    VStack(spacing: 0) {
                        ForEach(Array(path.nodes.enumerated()), id: \.offset) { idx, node in
                            let color: Color = node.status == .pure ? tokens.pureEmerald : (node.status == .bypassed ? tokens.textMuted : tokens.signalGold)
                            let statusLabel = node.status == .pure ? store.l("status_pure", en: "PURE", bn: "পিওর")
                                : (node.status == .bypassed ? store.l("status_bypassed", en: "BYPASSED", bn: "বন্ধ") : store.l("status_active", en: "ACTIVE", bn: "সক্রিয়"))
                            HStack(spacing: 12) {
                                Text("\(idx + 1)").font(.caption.monospacedDigit().weight(.bold)).foregroundStyle(tokens.textMuted).frame(width: 22)
                                VStack(alignment: .leading, spacing: 2) {
                                    Text(node.title).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary)
                                    Text(node.detail).font(.caption).foregroundStyle(tokens.textSecondary)
                                }
                                Spacer()
                                Text(statusLabel).font(.caption2.monospaced().weight(.bold)).foregroundStyle(color)
                                    .padding(.horizontal, 8).padding(.vertical, 4).background(color.opacity(0.14), in: Capsule())
                            }
                            .padding(.horizontal, 14).padding(.vertical, 12)
                            if idx < path.nodes.count - 1 { CarbonHairlineDivider(tokens: tokens).padding(.leading, 48) }
                        }
                    }
                    .carbonSurface(tokens, radius: 16)
                }
                .padding(20)
            }
            .background(tokens.background.ignoresSafeArea())
            .navigationTitle(store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ")).navigationBarTitleDisplayMode(.inline)
            .toolbar { ToolbarItem(placement: .confirmationAction) { Button(store.l("done", en: "Done", bn: "সম্পন্ন")) { dismiss() } } }
        }
        .accessibilityElement(children: .contain).accessibilityIdentifier("signal-path-sheet")
    }
}
