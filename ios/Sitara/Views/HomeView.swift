import SwiftUI

/// Carbon Studio showcase home featuring hero session card, editorial album shelf, and quick picks.
struct HomeView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96
    var onOpenNowPlaying: () -> Void

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 24) {
                headerBar

                if let featured = store.currentTrack ?? store.tracks.first {
                    heroSessionCard(featured)
                }

                editorialShelf
                CarbonHairlineDivider(tokens: tokens)
                trackListSection(title: store.l("quick_picks", en: "Quick picks", bn: "দ্রুত পছন্দ"),
                                 tracks: store.tracks)

                if !store.chartTracks.isEmpty {
                    CarbonHairlineDivider(tokens: tokens)
                    trackListSection(title: store.l("charts_heading", en: "Trending charts", bn: "জনপ্রিয় তালিকা"),
                                     tracks: store.chartTracks)
                }
            }
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
    }

    private var headerBar: some View {
        HStack(spacing: 12) {
            SitaraOrbitalMark().frame(width: 24, height: 24).foregroundStyle(tokens.textPrimary)
            VStack(alignment: .leading, spacing: 2) {
                Text(store.l("nav_home", en: "Home", bn: "হোম"))
                    .font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                Text(store.isOfflineMode
                     ? store.l("offline_studio_badge", en: "Offline studio · 10 tracks", bn: "অফলাইন স্টুডিও · ১০টি গান")
                     : store.l("studio_ready_badge", en: "Sitara Studio", bn: "সিতারা স্টুডিও"))
                    .font(.caption).foregroundStyle(tokens.textSecondary)
            }
            Spacer()
            let rate = max(8, store.telemetry.sampleRateHz / 1_000)
            CarbonSignalBadge(text: "\(rate) kHz · \(store.pureBypass ? "PURE" : "DSP")",
                              isPure: store.pureBypass, bordered: true, tokens: tokens)
        }
    }

    private func heroSessionCard(_ track: SitaraTrack) -> some View {
        ZStack(alignment: .bottomLeading) {
            TrackArtworkView(track: track, tokens: tokens, cornerRadius: 20)
                .frame(maxWidth: .infinity).frame(height: 220).clipped()
                .overlay(
                    LinearGradient(colors: [.black.opacity(0.22), .black.opacity(0.68), .black.opacity(0.90)],
                                   startPoint: .top, endPoint: .bottom)
                        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
                )

            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("featured_session", en: "Featured session", bn: "নির্বাচিত সেশন"))
                    .font(.caption.monospaced().weight(.semibold))
                    .foregroundStyle(Color(red: 0.96, green: 0.72, blue: 0.25))
                Text(track.title).font(.title2.weight(.heavy)).foregroundStyle(.white).lineLimit(2)
                Text("\(track.artist) · \(track.album)")
                    .font(.subheadline).foregroundStyle(.white.opacity(0.84)).lineLimit(1)

                HStack(spacing: 10) {
                    Button {
                        store.playTrack(track, inQueue: store.tracks)
                        onOpenNowPlaying()
                    } label: {
                        HStack(spacing: 8) {
                            Image(systemName: "play.fill").font(.caption.weight(.bold))
                            Text(store.l("play_session", en: "Play session", bn: "এখনই শুনুন")).font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(Color(red: 0.03, green: 0.03, blue: 0.04))
                        .padding(.horizontal, 18).frame(minHeight: 44)
                        .background(Color(red: 0.96, green: 0.96, blue: 0.97), in: Capsule())
                    }
                    .buttonStyle(CarbonPressButtonStyle())
                    .carbonAccessibility(id: "home-play-featured",
                                         label: store.l("play_session", en: "Play session", bn: "এখনই শুনুন"))

                    Text(store.formattedClock(track.durationSec))
                        .font(.caption.monospacedDigit().weight(.semibold))
                        .foregroundStyle(.white.opacity(0.9))
                        .padding(.horizontal, 12).frame(minHeight: 44)
                        .background(.white.opacity(0.14), in: Capsule())
                }
                .padding(.top, 4)
            }
            .padding(20)
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 20, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }

    private var editorialShelf: some View {
        VStack(alignment: .leading, spacing: 12) {
            CarbonSectionHeader(title: store.l("editorial_albums", en: "Editorial releases", bn: "নির্বাচিত অ্যালবাম"),
                                trailing: "\(store.tracks.count)", tokens: tokens)
            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 14) {
                    ForEach(store.tracks) { track in
                        Button { store.playTrack(track, inQueue: store.tracks) } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                TrackArtworkView(track: track, tokens: tokens, size: 138, cornerRadius: 14)
                                Text(track.album).font(.subheadline.weight(.semibold)).foregroundStyle(tokens.textPrimary).lineLimit(1)
                                Text(track.artist).font(.caption).foregroundStyle(tokens.textSecondary).lineLimit(1)
                            }
                            .frame(width: 138, alignment: .leading)
                        }
                        .buttonStyle(CarbonPressButtonStyle())
                        .carbonAccessibility(id: "album-card-\(track.id)", label: "\(track.album), \(track.artist)")
                    }
                }
            }
        }
    }

    private func trackListSection(title: String, tracks: [SitaraTrack]) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            CarbonSectionHeader(title: title, tokens: tokens)
            LazyVStack(spacing: 0) {
                ForEach(tracks) { track in
                    SitaraTrackRow(
                        track: track,
                        isCurrent: store.currentTrack?.id == track.id,
                        isLiked: store.isLiked(track),
                        onPlay: { store.playTrack(track, inQueue: tracks) },
                        onToggleLike: { store.toggleLike(track) }
                    )
                }
            }
        }
    }
}
