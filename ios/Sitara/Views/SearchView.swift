import SwiftUI

/// Rust-indexed local search + YouTube Music discovery when online.
struct SearchView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96

    @State private var queryDraft: String = ""

    var body: some View {
        let trimmed = queryDraft.trimmingCharacters(in: .whitespacesAndNewlines)
        let displayed = trimmed.isEmpty ? store.tracks : store.searchResults

        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                Text(store.l("nav_search", en: "Search", bn: "খুঁজুন"))
                    .font(.title2.weight(.heavy))
                    .foregroundStyle(tokens.textPrimary)

                searchBar

                if trimmed.isEmpty && !store.recentSearches.isEmpty {
                    recentSearchesSection
                }

                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text(
                            trimmed.isEmpty
                                ? store.l("indexed_catalogue", en: "Indexed Catalogue", bn: "সংরক্ষিত তালিকা")
                                : store.l("search_results", en: "Results", bn: "ফলাফল")
                        )
                        .font(.headline.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)

                        Spacer()

                        Text("\(displayed.count)")
                            .font(.caption.monospacedDigit().weight(.semibold))
                            .foregroundStyle(tokens.textMuted)
                    }

                    if displayed.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "waveform.magnifyingglass")
                                .font(.title2)
                                .foregroundStyle(tokens.textMuted)
                            Text(store.l("search_empty", en: "No matching tracks found.", bn: "কোনো গান পাওয়া যায়নি।"))
                                .font(.subheadline)
                                .foregroundStyle(tokens.textSecondary)
                        }
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 36)
                        .background(tokens.surface.opacity(0.6), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
                        .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
                    } else {
                        LazyVStack(spacing: 8) {
                            ForEach(displayed) { track in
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
                                    onPlay: { store.playTrack(track, inQueue: displayed) },
                                    onToggleLike: { store.toggleLike(track) }
                                )
                            }
                        }
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .onAppear {
            queryDraft = store.searchQuery
        }
    }

    private var searchBar: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass")
                .font(.system(size: 16, weight: .semibold))
                .foregroundStyle(tokens.textSecondary)

            TextField(
                store.l("search_placeholder", en: "Search songs, artists, or albums", bn: "গান, শিল্পী বা অ্যালবাম খুঁজুন"),
                text: $queryDraft
            )
            .font(.subheadline)
            .foregroundStyle(tokens.textPrimary)
            .textInputAutocapitalization(.never)
            .autocorrectionDisabled()
            .submitLabel(.search)
            .accessibilityIdentifier("search-field")
            .onChange(of: queryDraft) { _, newValue in
                store.searchQuery = newValue
                store.performSearch(newValue)
            }
            .onSubmit {
                store.performSearch(queryDraft)
            }

            if !queryDraft.isEmpty {
                Button {
                    queryDraft = ""
                    store.searchQuery = ""
                    store.performSearch("")
                } label: {
                    Image(systemName: "xmark.circle.fill")
                        .font(.system(size: 16))
                        .foregroundStyle(tokens.textMuted)
                        .frame(width: 44, height: 44)
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("search-clear-btn")
                .accessibilityLabel(store.l("clear", en: "Clear", bn: "মুছুন"))
            }
        }
        .padding(.horizontal, 14)
        .frame(minHeight: 48)
        .background(tokens.elevatedSurface.opacity(0.92), in: RoundedRectangle(cornerRadius: 14, style: .continuous))
        .overlay(
            RoundedRectangle(cornerRadius: 14, style: .continuous)
                .stroke(tokens.hairline, lineWidth: 1)
        )
    }

    private var recentSearchesSection: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(store.l("recent_searches", en: "Recent Searches", bn: "সাম্প্রতিক অনুসন্ধান"))
                .font(.subheadline.weight(.bold))
                .foregroundStyle(tokens.textSecondary)

            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(store.recentSearches, id: \.self) { recent in
                        Button {
                            queryDraft = recent
                            store.searchQuery = recent
                            store.performSearch(recent)
                        } label: {
                            Text(recent)
                                .font(.caption.weight(.semibold))
                                .foregroundStyle(tokens.textPrimary)
                                .padding(.horizontal, 14)
                                .frame(minHeight: 44)
                                .background(tokens.elevatedSurface, in: Capsule())
                                .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                        }
                        .buttonStyle(.plain)
                    }
                }
            }
        }
    }
}
