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
                    .font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)

                searchBar

                if trimmed.isEmpty && !store.recentSearches.isEmpty {
                    VStack(alignment: .leading, spacing: 10) {
                        CarbonSectionHeader(title: store.l("recent_searches", en: "Recent searches", bn: "সাম্প্রতিক অনুসন্ধান"),
                                            compact: true, tokens: tokens)
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(store.recentSearches, id: \.self) { recent in
                                    CarbonActionChip(title: recent, tokens: tokens) {
                                        queryDraft = recent; store.searchQuery = recent; store.performSearch(recent)
                                    }
                                }
                            }
                        }
                    }
                }

                VStack(alignment: .leading, spacing: 10) {
                    CarbonSectionHeader(
                        title: trimmed.isEmpty
                            ? store.l("indexed_catalogue", en: "Indexed catalogue", bn: "সংরক্ষিত তালিকা")
                            : store.l("search_results", en: "Results", bn: "ফলাফল"),
                        trailing: "\(displayed.count)", tokens: tokens
                    )

                    if displayed.isEmpty {
                        VStack(spacing: 8) {
                            Image(systemName: "waveform.magnifyingglass").font(.title2).foregroundStyle(tokens.textMuted)
                            Text(store.l("search_empty", en: "No matching tracks found.", bn: "কোনো গান পাওয়া যায়নি।"))
                                .font(.subheadline).foregroundStyle(tokens.textSecondary)
                        }
                        .frame(maxWidth: .infinity).padding(.vertical, 36).carbonSurface(tokens, radius: 16)
                    } else {
                        LazyVStack(spacing: 0) {
                            ForEach(displayed) { track in
                                SitaraTrackRow(
                                    track: track,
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
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .onAppear { queryDraft = store.searchQuery }
    }

    private var searchBar: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").font(.system(size: 16, weight: .semibold)).foregroundStyle(tokens.textSecondary)
            TextField(store.l("search_placeholder", en: "Search songs, artists, or albums", bn: "গান, শিল্পী বা অ্যালবাম খুঁজুন"),
                      text: $queryDraft)
                .font(.subheadline).foregroundStyle(tokens.textPrimary)
                .textInputAutocapitalization(.never).autocorrectionDisabled().submitLabel(.search)
                .accessibilityIdentifier("search-field")
                .onChange(of: queryDraft) { _, val in store.searchQuery = val; store.performSearch(val) }
                .onSubmit { store.performSearch(queryDraft) }

            if !queryDraft.isEmpty {
                Button {
                    queryDraft = ""; store.searchQuery = ""; store.performSearch("")
                } label: {
                    Image(systemName: "xmark.circle.fill").font(.system(size: 16))
                        .foregroundStyle(tokens.textMuted).frame(width: 44, height: 44)
                }
                .buttonStyle(.plain)
                .carbonAccessibility(id: "search-clear-btn", label: store.l("clear", en: "Clear", bn: "মুছুন"))
            }
        }
        .padding(.horizontal, 14).frame(minHeight: 48).carbonSurface(tokens, radius: 14, elevated: true)
    }
}
