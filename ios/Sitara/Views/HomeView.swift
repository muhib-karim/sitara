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
                    heroSessionCard(
                        title: featured.title,
                        artist: featured.artist,
                        album: featured.album,
                        durationSec: featured.durationSec,
                        coverAsset: featured.coverAsset,
                        artworkUrl: featured.artworkUrl
                    ) {
                        store.playTrack(featured, inQueue: store.tracks)
                        onOpenNowPlaying()
                    }
                }

                editorialShelf
                quickPicksSection

                if !store.chartTracks.isEmpty {
                    chartsSection
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
    }

    private var headerBar: some View {
        HStack(spacing: 12) {
            SitaraOrbitalMark()
                .frame(width: 24, height: 24)
                .foregroundStyle(tokens.textPrimary)

            VStack(alignment: .leading, spacing: 2) {
                Text(store.l("nav_home", en: "Home", bn: "হোম"))
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(tokens.textPrimary)
                Text(
                    store.isOfflineMode
                        ? store.l("offline_studio_badge", en: "Offline Studio · 10 Tracks", bn: "অফলাইন স্টুডিও · ১০টি গান")
                        : store.l("studio_ready_badge", en: "Sitara Studio", bn: "সিতারা স্টুডিও")
                )
                .font(.caption)
                .foregroundStyle(tokens.textSecondary)
            }

            Spacer()

            HStack(spacing: 6) {
                Circle()
                    .fill(store.pureBypass ? tokens.pureEmerald : tokens.signalGold)
                    .frame(width: 7, height: 7)
                Text(store.pureBypass ? "PURE" : "DSP")
                    .font(.caption2.monospaced().weight(.bold))
                    .foregroundStyle(tokens.textPrimary)
            }
            .padding(.horizontal, 12)
            .frame(minHeight: 36)
            .background(tokens.elevatedSurface.opacity(0.9), in: Capsule())
            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
        }
    }

    private func heroSessionCard(
        title: String,
        artist: String,
        album: String,
        durationSec: Double,
        coverAsset: String?,
        artworkUrl: String?,
        onPlay: @escaping () -> Void
    ) -> some View {
        ZStack(alignment: .bottomLeading) {
            TrackArtworkView(
                coverAsset: coverAsset,
                artworkUrl: artworkUrl,
                paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background],
                cornerRadius: 20
            )
            .frame(maxWidth: .infinity)
            .frame(height: 220)
            .clipped()
            .overlay(
                LinearGradient(
                    colors: [
                        Color.black.opacity(0.22),
                        Color.black.opacity(0.68),
                        Color.black.opacity(0.90),
                    ],
                    startPoint: .top,
                    endPoint: .bottom
                )
                .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
            )

            VStack(alignment: .leading, spacing: 8) {
                Text(store.l("featured_session", en: "FEATURED SESSION", bn: "নির্বাচিত সেশন"))
                    .font(.caption2.monospaced().weight(.bold))
                    .tracking(1.1)
                    .foregroundStyle(Color(red: 0.96, green: 0.72, blue: 0.25))

                Text(title)
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(Color.white)
                    .lineLimit(2)

                Text("\(artist) · \(album)")
                    .font(.subheadline)
                    .foregroundStyle(Color.white.opacity(0.84))
                    .lineLimit(1)

                HStack(spacing: 10) {
                    Button(action: onPlay) {
                        HStack(spacing: 8) {
                            Image(systemName: "play.fill")
                                .font(.caption.weight(.bold))
                            Text(store.l("play_session", en: "Play Session", bn: "এখনই শুনুন"))
                                .font(.subheadline.weight(.bold))
                        }
                        .foregroundStyle(Color(red: 0.03, green: 0.03, blue: 0.04))
                        .padding(.horizontal, 18)
                        .frame(minHeight: 44)
                        .background(Color(red: 0.96, green: 0.96, blue: 0.97), in: Capsule())
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("home-play-featured")
                    .accessibilityLabel(store.l("play_session", en: "Play Session", bn: "এখনই শুনুন"))

                    Text(store.formattedClock(durationSec))
                        .font(.caption.monospacedDigit().weight(.semibold))
                        .foregroundStyle(Color.white.opacity(0.9))
                        .padding(.horizontal, 12)
                        .frame(minHeight: 44)
                        .background(Color.white.opacity(0.14), in: Capsule())
                }
                .padding(.top, 4)
            }
            .padding(20)
        }
        .clipShape(RoundedRectangle(cornerRadius: 20, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 20, style: .continuous)
                .stroke(tokens.hairline, lineWidth: 1)
        )
    }

    private var editorialShelf: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                Text(store.l("editorial_albums", en: "Editorial Releases", bn: "নির্বাচিত অ্যালবাম"))
                    .font(.headline.weight(.bold))
                    .foregroundStyle(tokens.textPrimary)
                Spacer()
                Text("\(store.tracks.count)")
                    .font(.caption.monospacedDigit().weight(.semibold))
                    .foregroundStyle(tokens.textMuted)
            }

            ScrollView(.horizontal, showsIndicators: false) {
                LazyHStack(spacing: 14) {
                    ForEach(store.tracks) { track in
                        Button {
                            store.playTrack(track, inQueue: store.tracks)
                        } label: {
                            VStack(alignment: .leading, spacing: 8) {
                                TrackArtworkView(
                                    coverAsset: track.coverAsset,
                                    artworkUrl: track.artworkUrl,
                                    paletteColors: [tokens.accent, tokens.elevatedSurface, tokens.background],
                                    size: 138,
                                    cornerRadius: 14
                                )
                                Text(track.album)
                                    .font(.subheadline.weight(.semibold))
                                    .foregroundStyle(tokens.textPrimary)
                                    .lineLimit(1)
                                Text(track.artist)
                                    .font(.caption)
                                    .foregroundStyle(tokens.textSecondary)
                                    .lineLimit(1)
                            }
                            .frame(width: 138, alignment: .leading)
                        }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("album-card-\(track.id)")
                        .accessibilityLabel("\(track.album), \(track.artist)")
                    }
                }
            }
        }
    }

    private var quickPicksSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(store.l("quick_picks", en: "Quick Picks", bn: "দ্রুত পছন্দ"))
                .font(.headline.weight(.bold))
                .foregroundStyle(tokens.textPrimary)

            LazyVStack(spacing: 8) {
                ForEach(store.tracks) { track in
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
                        onPlay: { store.playTrack(track, inQueue: store.tracks) },
                        onToggleLike: { store.toggleLike(track) }
                    )
                }
            }
        }
    }

    private var chartsSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(store.l("charts_heading", en: "Trending Charts", bn: "জনপ্রিয় তালিকা"))
                .font(.headline.weight(.bold))
                .foregroundStyle(tokens.textPrimary)

            LazyVStack(spacing: 8) {
                ForEach(store.chartTracks) { track in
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
                        onPlay: { store.playTrack(track, inQueue: store.chartTracks) },
                        onToggleLike: { store.toggleLike(track) }
                    )
                }
            }
        }
    }
}
