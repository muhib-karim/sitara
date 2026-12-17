import SwiftUI

enum NowPlayingMode: String, CaseIterable, Identifiable {
    case playing
    case lyrics
    case queue

    var id: String { rawValue }

    @MainActor
    func title(in store: SitaraStore) -> String {
        switch self {
        case .playing: return store.l("mode_playing", en: "Playing", bn: "চলছে")
        case .lyrics: return store.l("mode_lyrics", en: "Lyrics", bn: "লিরিকস")
        case .queue: return store.l("mode_queue", en: "Queue", bn: "পরবর্তী")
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
            AtmosphericBackdropView(
                tokens: tokens,
                energy: Double(store.telemetry.rms),
                reduceMotion: reduceMotion
            )
            .ignoresSafeArea()

            VStack(spacing: 14) {
                topBar

                switch mode {
                case .playing:
                    playingStage
                case .lyrics:
                    LyricsView(onOpenPoster: { showPosterStudio = true })
                case .queue:
                    queueStage
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 14)
            .padding(.bottom, 20)
        }
        .sheet(isPresented: $showSignalPath) {
            SignalPathSheet()
                .environment(store)
                .environment(\.sitaraTokens, tokens)
        }
        .sheet(isPresented: $showPosterStudio) {
            PosterStudioView()
                .environment(store)
                .environment(\.sitaraTokens, tokens)
        }
    }

    private var topBar: some View {
        HStack(spacing: 10) {
            Button {
                dismiss()
            } label: {
                Image(systemName: "chevron.down")
                    .font(.system(size: 17, weight: .bold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 44, height: 44)
                    .background(tokens.elevatedSurface.opacity(0.82), in: Circle())
                    .overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-dismiss")
            .accessibilityLabel(store.l("dismiss_player", en: "Dismiss player", bn: "প্লেয়ার বন্ধ করুন"))

            HStack(spacing: 4) {
                ForEach(NowPlayingMode.allCases) { item in
                    let isSelected = mode == item
                    Button {
                        mode = item
                    } label: {
                        Text(item.title(in: store))
                            .font(.caption.weight(isSelected ? .bold : .medium))
                            .foregroundStyle(isSelected ? tokens.onAccent : tokens.textSecondary)
                            .frame(maxWidth: .infinity, minHeight: 38)
                            .background(
                                Capsule()
                                    .fill(isSelected ? tokens.accent : Color.clear)
                            )
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("player-mode-\(item.rawValue)")
                    .accessibilityLabel(item.title(in: store))
                }
            }
            .padding(3)
            .frame(maxWidth: .infinity)
            .background(tokens.elevatedSurface.opacity(0.85), in: Capsule())
            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            .accessibilityElement(children: .contain)
            .accessibilityIdentifier("player-mode-selector")

            Button {
                showPosterStudio = true
            } label: {
                Image(systemName: "square.and.arrow.up.on.square")
                    .font(.system(size: 15, weight: .semibold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 44, height: 44)
                    .background(tokens.elevatedSurface.opacity(0.82), in: Circle())
                    .overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-poster-btn")
            .accessibilityLabel(store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও"))
        }
    }

    @ViewBuilder
    private var playingStage: some View {
        if let track = store.currentTrack {
            let sponsorBands: [SponsorStripBand] = store.sponsorBlockEnabled
                ? track.sponsorSegments.map { seg in
                    SponsorStripBand(
                        startSec: seg.startSec,
                        endSec: seg.endSec,
                        categoryKey: String(describing: seg.category).lowercased()
                    )
                }
                : []

            ScrollView {
                VStack(spacing: 18) {
                    artworkStage(coverAsset: track.coverAsset, artworkUrl: track.artworkUrl)
                        .padding(.top, 4)

                    HStack(alignment: .center, spacing: 12) {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(track.title)
                                .font(.title2.weight(.heavy))
                                .foregroundStyle(tokens.textPrimary)
                                .lineLimit(2)
                                .environment(\.layoutDirection, track.isRtl ? .rightToLeft : .leftToRight)

                            Text("\(track.artist) · \(track.album)")
                                .font(.subheadline)
                                .foregroundStyle(tokens.textSecondary)
                                .lineLimit(1)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)

                        Button {
                            store.toggleLike(track)
                        } label: {
                            let liked = store.isLiked(track)
                            Image(systemName: liked ? "heart.fill" : "heart")
                                .font(.system(size: 20, weight: .semibold))
                                .foregroundStyle(liked ? tokens.signalGold : tokens.textSecondary)
                                .frame(width: 44, height: 44)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("player-like")
                        .accessibilityLabel(store.isLiked(track) ? store.l("action_unlike", en: "Unlike", bn: "পছন্দ সরান") : store.l("action_like", en: "Like", bn: "পছন্দ করুন"))
                    }

                    signalPillRow

                    SponsorScrubberView(
                        positionSec: store.positionSec,
                        durationSec: max(1, store.durationSec),
                        sponsorBands: sponsorBands,
                        loopASec: store.loopASec,
                        loopBSec: store.loopBSec,
                        tokens: tokens,
                        onSeek: { store.seek(to: $0) }
                    )

                    HStack {
                        Text(store.formattedClock(store.positionSec))
                        Spacer()
                        Text("-\(store.formattedClock(max(0, store.durationSec - store.positionSec)))")
                    }
                    .font(.caption.monospacedDigit().weight(.medium))
                    .foregroundStyle(tokens.textSecondary)

                    transportCluster

                    utilityRow
                }
                .padding(.bottom, 12)
            }
            .scrollIndicators(.hidden)
        } else {
            Spacer()
            Text(store.l("no_track_selected", en: "Select a track to play.", bn: "শুনতে একটি গান বেছে নিন।"))
                .foregroundStyle(tokens.textSecondary)
            Spacer()
        }
    }

    @ViewBuilder
    private func artworkStage(coverAsset: String?, artworkUrl: String?) -> some View {
        let scale: CGFloat = store.isPlaying || reduceMotion ? 1.0 : 0.94
        let styleKey = String(describing: store.artStyle).lowercased()
        let isVinyl = styleKey.contains("vinyl")
        let isFullBleed = styleKey.contains("full")

        Group {
            if isVinyl {
                ZStack {
                    Circle()
                        .fill(Color(red: 0.05, green: 0.05, blue: 0.06))
                        .frame(width: 248, height: 248)
                        .overlay(
                            Circle()
                                .stroke(Color.white.opacity(0.14), lineWidth: 1)
                        )
                        .overlay(
                            ForEach(1..<7, id: \.self) { ring in
                                Circle()
                                    .stroke(Color.white.opacity(0.06), lineWidth: 0.75)
                                    .padding(CGFloat(ring) * 14)
                            }
                        )
                    TrackArtworkView(
                        coverAsset: coverAsset,
                        artworkUrl: artworkUrl,
                        paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background],
                        size: 130,
                        cornerRadius: 65
                    )
                    Circle()
                        .fill(tokens.background)
                        .frame(width: 18, height: 18)
                }
            } else {
                TrackArtworkView(
                    coverAsset: coverAsset,
                    artworkUrl: artworkUrl,
                    paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background],
                    size: 268,
                    cornerRadius: isFullBleed ? 22 : 16
                )
            }
        }
        .scaleEffect(scale)
        .shadow(color: Color.black.opacity(tokens.isDark ? 0.55 : 0.16), radius: 22, y: 10)
        .animation(reduceMotion ? nil : .spring(response: 0.45, dampingFraction: 0.8), value: store.isPlaying)
        .onTapGesture {
            let all = Array(type(of: store.artStyle).allCases)
            if let idx = all.firstIndex(of: store.artStyle) {
                store.artStyle = all[(idx + 1) % all.count]
            }
        }
    }

    private var signalPillRow: some View {
        HStack {
            Button {
                showSignalPath = true
            } label: {
                HStack(spacing: 8) {
                    Circle()
                        .fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold)
                        .frame(width: 7, height: 7)
                    let path = store.signalPath
                    Text("\(path.bitDepthLabel) · \(path.sampleRateHz / 1000) kHz · \(store.pureBypass ? "PURE" : path.compactBadge)")
                        .font(.caption.monospaced().weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                    if let camelot = path.camelotKey, !camelot.isEmpty {
                        Text("· \(camelot)")
                            .font(.caption.monospaced())
                            .foregroundStyle(tokens.textSecondary)
                    }
                    Image(systemName: "chevron.right")
                        .font(.caption2.weight(.bold))
                        .foregroundStyle(tokens.textMuted)
                }
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(tokens.elevatedSurface.opacity(0.9), in: Capsule())
                .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-signal-pill")
            .accessibilityLabel(store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ"))

            Spacer()

            Button {
                mode = .lyrics
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "quote.bubble")
                    Text(store.l("mode_lyrics", en: "Lyrics", bn: "লিরিকস"))
                        .font(.caption.weight(.bold))
                }
                .foregroundStyle(tokens.textPrimary)
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(tokens.elevatedSurface.opacity(0.9), in: Capsule())
                .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-lyrics-btn")
            .accessibilityLabel(store.l("mode_lyrics", en: "Lyrics", bn: "লিরিকস"))
        }
    }

    private var transportCluster: some View {
        let repeatKey = String(describing: store.repeatMode).lowercased()
        let isRepeatOne = repeatKey == "one"
        let isRepeatOff = repeatKey == "off"

        return HStack(spacing: 18) {
            Button {
                store.shuffleEnabled.toggle()
            } label: {
                Image(systemName: "shuffle")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(store.shuffleEnabled ? tokens.signalGold : tokens.textSecondary)
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(store.l("shuffle", en: "Shuffle", bn: "শাফল"))

            Button {
                store.previousTrack()
            } label: {
                Image(systemName: "backward.fill")
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 52, height: 52)
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-prev")
            .accessibilityLabel(store.l("action_previous", en: "Previous", bn: "আগের গান"))

            Button {
                store.togglePlayPause()
            } label: {
                Image(systemName: store.isPlaying ? "pause.fill" : "play.fill")
                    .font(.system(size: 28, weight: .bold))
                    .foregroundStyle(tokens.onAccent)
                    .frame(width: 68, height: 68)
                    .background(tokens.accent, in: Circle())
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-play")
            .accessibilityLabel(store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান"))

            Button {
                store.nextTrack()
            } label: {
                Image(systemName: "forward.fill")
                    .font(.system(size: 24, weight: .semibold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 52, height: 52)
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("player-next")
            .accessibilityLabel(store.l("action_next", en: "Next", bn: "পরের গান"))

            Button {
                let all = Array(type(of: store.repeatMode).allCases)
                if let idx = all.firstIndex(of: store.repeatMode) {
                    store.repeatMode = all[(idx + 1) % all.count]
                }
            } label: {
                Image(systemName: isRepeatOne ? "repeat.1" : "repeat")
                    .font(.system(size: 17, weight: .semibold))
                    .foregroundStyle(isRepeatOff ? tokens.textSecondary : tokens.signalGold)
                    .frame(width: 44, height: 44)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(store.l("repeat", en: "Repeat", bn: "রিপিট"))
        }
        .padding(.vertical, 4)
    }

    private var utilityRow: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 10) {
                Menu {
                    ForEach([Float(0.75), 1.0, 1.25, 1.5, 2.0], id: \.self) { rate in
                        Button("\(String(format: "%.2gx", rate))") {
                            store.speed = rate
                        }
                    }
                } label: {
                    utilityPillLabel(icon: "gauge.with.dots.needle.33percent", text: "\(String(format: "%.2gx", store.speed))")
                }
                .accessibilityLabel(store.l("speed_label", en: "Playback Speed", bn: "প্লেব্যাক গতি"))

                Menu {
                    Button(store.l("off_label", en: "Off", bn: "বন্ধ")) { store.setSleepTimer(minutes: 0) }
                    Button("15m") { store.setSleepTimer(minutes: 15) }
                    Button("30m") { store.setSleepTimer(minutes: 30) }
                    Button("60m") { store.setSleepTimer(minutes: 60) }
                } label: {
                    let sleepText = (store.sleepRemainingSec ?? 0) > 0
                        ? store.formattedClock(Double(store.sleepRemainingSec ?? 0))
                        : store.l("sleep_short", en: "Sleep", bn: "স্লিপ")
                    utilityPillLabel(icon: "moon.zzz.fill", text: sleepText)
                }
                .accessibilityLabel(store.l("sleep_timer", en: "Sleep Timer", bn: "স্লিপ টাইমার"))

                Button {
                    if store.loopASec == nil {
                        store.setLoopPointA()
                    } else if store.loopBSec == nil {
                        store.setLoopPointB()
                    } else {
                        store.clearLoopPoints()
                    }
                } label: {
                    let loopLabel = store.loopASec != nil && store.loopBSec == nil ? "A → B" : "A–B"
                    utilityPillLabel(
                        icon: "arrow.triangle.2.circlepath",
                        text: loopLabel,
                        highlighted: store.loopASec != nil
                    )
                }
                .buttonStyle(.plain)
                .accessibilityLabel(store.l("ab_loop", en: "A-B Loop", bn: "A-B প্র্যাকটিস লুপ"))

                Button {
                    store.sponsorBlockEnabled.toggle()
                } label: {
                    utilityPillLabel(
                        icon: "forward.frame.fill",
                        text: "SponsorBlock",
                        highlighted: store.sponsorBlockEnabled
                    )
                }
                .buttonStyle(.plain)
                .accessibilityLabel(store.l("sponsorblock_toggle", en: "SponsorBlock Auto-Skip", bn: "SponsorBlock স্বয়ংক্রিয় স্কিপ"))
            }
        }
    }

    private func utilityPillLabel(icon: String, text: String, highlighted: Bool = false) -> some View {
        HStack(spacing: 6) {
            Image(systemName: icon)
                .font(.caption.weight(.semibold))
            Text(text)
                .font(.caption.weight(.semibold))
        }
        .foregroundStyle(highlighted ? tokens.signalGold : tokens.textPrimary)
        .padding(.horizontal, 12)
        .frame(minHeight: 44)
        .background(tokens.elevatedSurface.opacity(0.85), in: Capsule())
        .overlay(Capsule().stroke(highlighted ? tokens.signalGold.opacity(0.45) : tokens.hairline, lineWidth: 1))
    }

    private var queueStage: some View {
        VStack(spacing: 12) {
            HStack(spacing: 8) {
                Text("\(store.queue.count) \(store.l("tracks_count", en: "tracks", bn: "টি গান"))")
                    .font(.caption.monospacedDigit().weight(.bold))
                    .foregroundStyle(tokens.textSecondary)

                Spacer()

                Button {
                    store.sortQueueHarmonic()
                } label: {
                    Text(store.l("harmonic_sort", en: "Harmonic Mix", bn: "হারমোনিক ক্রম"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                        .padding(.horizontal, 12)
                        .frame(minHeight: 44)
                        .background(tokens.elevatedSurface, in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)

                Button {
                    store.shuffleRemainingQueue()
                } label: {
                    Text(store.l("shuffle", en: "Shuffle", bn: "শাফল"))
                        .font(.caption.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                        .padding(.horizontal, 12)
                        .frame(minHeight: 44)
                        .background(tokens.elevatedSurface, in: Capsule())
                        .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
            }

            ScrollView {
                LazyVStack(spacing: 8) {
                    ForEach(store.queue) { track in
                        SitaraTrackRow(
                            trackId: track.id,
                            title: track.title,
                            artist: track.artist,
                            album: track.album,
                            durationSec: track.durationSec,
                            coverAsset: track.coverAsset,
                            artworkUrl: track.artworkUrl,
                            isCurrent: store.currentTrack?.id == track.id,
                            isLiked: store.isLiked(track),
                            onPlay: { store.playTrack(track, inQueue: store.queue) },
                            onToggleLike: { store.toggleLike(track) }
                        )
                    }
                }
            }
            .scrollIndicators(.hidden)
        }
    }
}

private struct SponsorStripBand {
    let startSec: Double
    let endSec: Double
    let categoryKey: String
}

/// Interactive scrubber with proportional SponsorBlock segment strip and A-B loop highlight.
private struct SponsorScrubberView: View {
    let positionSec: Double
    let durationSec: Double
    let sponsorBands: [SponsorStripBand]
    let loopASec: Double?
    let loopBSec: Double?
    let tokens: CarbonTokens
    let onSeek: (Double) -> Void

    @State private var dragFraction: Double?

    private var activeFraction: Double {
        let base = durationSec > 0 ? positionSec / durationSec : 0
        return min(1, max(0, dragFraction ?? base))
    }

    var body: some View {
        GeometryReader { geo in
            let width = max(1, geo.size.width)
            let progressW = width * activeFraction

            ZStack(alignment: .leading) {
                Capsule()
                    .fill(tokens.hairline)
                    .frame(height: dragFraction != nil ? 8 : 6)

                ForEach(Array(sponsorBands.enumerated()), id: \.offset) { _, seg in
                    let startF = min(1, max(0, seg.startSec / max(1, durationSec)))
                    let endF = min(1, max(startF, seg.endSec / max(1, durationSec)))
                    let segW = max(4, (endF - startF) * width)
                    Capsule()
                        .fill(segmentColor(seg.categoryKey))
                        .frame(width: segW, height: dragFraction != nil ? 8 : 6)
                        .offset(x: startF * width)
                }

                if let a = loopASec, let b = loopBSec, b > a {
                    let aF = min(1, max(0, a / max(1, durationSec)))
                    let bF = min(1, max(aF, b / max(1, durationSec)))
                    Capsule()
                        .fill(tokens.signalGold.opacity(0.65))
                        .frame(width: max(4, (bF - aF) * width), height: 8)
                        .offset(x: aF * width)
                }

                Capsule()
                    .fill(tokens.accent)
                    .frame(width: max(0, progressW), height: dragFraction != nil ? 8 : 6)

                Circle()
                    .fill(tokens.textPrimary)
                    .frame(width: dragFraction != nil ? 16 : 12, height: dragFraction != nil ? 16 : 12)
                    .offset(x: min(max(0, progressW - 6), max(0, width - 12)))
            }
            .frame(height: 44)
            .contentShape(Rectangle())
            .gesture(
                DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        dragFraction = min(1, max(0, value.location.x / width))
                    }
                    .onEnded { value in
                        let finalFrac = min(1, max(0, value.location.x / width))
                        dragFraction = nil
                        onSeek(finalFrac * durationSec)
                    }
            )
        }
        .frame(height: 44)
        .accessibilityElement(children: .ignore)
        .accessibilityRepresentation {
            Slider(
                value: Binding(
                    get: { positionSec },
                    set: { onSeek($0) }
                ),
                in: 0...max(1, durationSec)
            )
            .accessibilityIdentifier("player-scrubber")
        }
    }

    private func segmentColor(_ key: String) -> Color {
        if key.contains("intro") || key.contains("outro") {
            return tokens.pureEmerald.opacity(0.85)
        }
        if key.contains("sponsor") || key.contains("promo") {
            return tokens.signalGold.opacity(0.9)
        }
        return Color.purple.opacity(0.85)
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
                            Circle()
                                .fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold)
                                .frame(width: 10, height: 10)
                            Text(path.verdictReason)
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(tokens.textPrimary)
                        }
                        Text("\(path.sampleRateHz) Hz · \(path.channelCount) ch · \(path.bitDepthLabel) · \(String(format: "%.1f", store.telemetry.lufs)) LUFS")
                            .font(.caption.monospaced())
                            .foregroundStyle(tokens.textSecondary)
                    }
                    .padding(16)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))

                    Toggle(
                        isOn: Binding(
                            get: { store.pureBypass },
                            set: { if $0 != store.pureBypass { store.togglePureBypass() } }
                        )
                    ) {
                        VStack(alignment: .leading, spacing: 3) {
                            Text(store.l("pure_bypass_title", en: "Pure Direct Bypass", bn: "পিওর ডাইরেক্ট বাইপাস"))
                                .font(.subheadline.weight(.bold))
                                .foregroundStyle(tokens.textPrimary)
                            Text(store.l("pure_bypass_sub", en: "Bypasses EQ, AutoEQ, Sing, Crossfeed, Spatial & Limiter.", bn: "ইকিউ, AutoEQ, সিং, ক্রসফিড, স্পেশাল ও লিমিটার বাইপাস করে।"))
                                .font(.caption)
                                .foregroundStyle(tokens.textSecondary)
                        }
                    }
                    .tint(tokens.pureEmerald)
                    .padding(14)
                    .frame(minHeight: 56)
                    .background(tokens.elevatedSurface, in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                    .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
                    .accessibilityIdentifier("signal-pure-toggle")

                    VStack(spacing: 10) {
                        ForEach(Array(path.nodes.enumerated()), id: \.offset) { idx, node in
                            let statusKey = String(describing: node.status).lowercased()
                            HStack(spacing: 12) {
                                Text("\(idx + 1)")
                                    .font(.caption.monospacedDigit().weight(.bold))
                                    .foregroundStyle(tokens.textMuted)
                                    .frame(width: 24)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text(node.title)
                                        .font(.subheadline.weight(.semibold))
                                        .foregroundStyle(tokens.textPrimary)
                                    Text(node.detail)
                                        .font(.caption)
                                        .foregroundStyle(tokens.textSecondary)
                                }

                                Spacer()

                                Text(nodeStatusLabel(statusKey))
                                    .font(.caption2.monospaced().weight(.bold))
                                    .foregroundStyle(nodeStatusColor(statusKey))
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(nodeStatusColor(statusKey).opacity(0.14), in: Capsule())
                            }
                            .padding(12)
                            .background(tokens.surface.opacity(0.75), in: RoundedRectangle(cornerRadius: 12, style: .continuous))
                            .overlay(RoundedRectangle(cornerRadius: 12, style: .continuous).stroke(tokens.hairline, lineWidth: 0.75))
                        }
                    }
                }
                .padding(20)
            }
            .background(tokens.background.ignoresSafeArea())
            .navigationTitle(store.l("signal_path", en: "Signal Path", bn: "সিগন্যাল পথ"))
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
        .accessibilityIdentifier("signal-path-sheet")
    }

    private func nodeStatusLabel(_ key: String) -> String {
        if key.contains("pure") {
            return store.l("status_pure", en: "PURE", bn: "পিওর")
        }
        if key.contains("bypass") {
            return store.l("status_bypassed", en: "BYPASSED", bn: "বন্ধ")
        }
        return store.l("status_active", en: "ACTIVE", bn: "সক্রিয়")
    }

    private func nodeStatusColor(_ key: String) -> Color {
        if key.contains("pure") { return tokens.pureEmerald }
        if key.contains("bypass") { return tokens.textMuted }
        return tokens.signalGold
    }
}
