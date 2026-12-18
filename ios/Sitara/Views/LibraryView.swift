import SwiftUI
import UniformTypeIdentifiers

enum LibraryFilterTab: String, CaseIterable, Identifiable {
    case all, liked, local, playlists
    var id: String { rawValue }

    @MainActor func title(in store: SitaraStore) -> String {
        switch self {
        case .all: store.l("lib_all", en: "All", bn: "সব গান")
        case .liked: store.l("lib_liked", en: "Liked", bn: "পছন্দ")
        case .local: store.l("lib_local", en: "Local", bn: "লোকাল")
        case .playlists: store.l("lib_playlists", en: "Playlists", bn: "প্লেলিস্ট")
        }
    }
}

/// Library hub for liked songs, local audio/LRC file import, and user playlists.
struct LibraryView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens

    var bottomInset: CGFloat = 96
    @State private var selectedFilter: LibraryFilterTab = .all
    @State private var showFileImporter = false
    @State private var showNewPlaylistAlert = false
    @State private var newPlaylistName = ""
    @State private var selectedPlaylistId: String?

    private var importContentTypes: [UTType] {
        [.audio, .mp3, .mpeg4Audio, .wav, .aiff]
            + ["flac", "ogg", "opus", "m4a", "lrc", "ttml"].compactMap { UTType(filenameExtension: $0) }
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    Text(store.l("nav_library", en: "Library", bn: "লাইব্রেরি"))
                        .font(.title2.weight(.heavy)).foregroundStyle(tokens.textPrimary)
                    Spacer()
                    CarbonPillButton(
                        title: store.l("import_audio", en: "Import", bn: "ইমপোর্ট"),
                        icon: "plus.circle.fill",
                        identifier: "library-import-btn",
                        accessibilityLabel: store.l("import_audio_full", en: "Import local audio files", bn: "লোকাল অডিও ফাইল যোগ করুন"),
                        tokens: tokens
                    ) { showFileImporter = true }
                }

                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(LibraryFilterTab.allCases) { tab in
                            CarbonActionChip(
                                title: tab.title(in: store), isSelected: selectedFilter == tab,
                                identifier: "library-tab-\(tab.rawValue)", tokens: tokens
                            ) { selectedFilter = tab }
                        }
                    }
                }

                if selectedFilter == .playlists { playlistsSection } else { trackListSection }
            }
            .padding(.horizontal, 20).padding(.top, 12).padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .fileImporter(isPresented: $showFileImporter, allowedContentTypes: importContentTypes, allowsMultipleSelection: true) {
            if case .success(let urls) = $0 { store.importLocalAudioFiles(urls: urls) }
        }
        .alert(store.l("new_playlist", en: "New playlist", bn: "নতুন প্লেলিস্ট"), isPresented: $showNewPlaylistAlert) {
            TextField(store.l("playlist_name", en: "Playlist name", bn: "প্লেলিস্টের নাম"), text: $newPlaylistName)
            Button(store.l("create", en: "Create", bn: "তৈরি করুন")) {
                let clean = newPlaylistName.trimmingCharacters(in: .whitespacesAndNewlines)
                if !clean.isEmpty { store.createPlaylist(name: clean, initialTrack: store.currentTrack) }
                newPlaylistName = ""
            }
            Button(store.l("cancel", en: "Cancel", bn: "বাতিল"), role: .cancel) { newPlaylistName = "" }
        }
    }

    @ViewBuilder
    private var trackListSection: some View {
        let list: [SitaraTrack] = switch selectedFilter {
        case .all: store.tracks
        case .liked: store.tracks.filter { store.isLiked($0) }
        case .local: store.tracks.filter(\.isLocal)
        case .playlists: store.tracks
        }

        if list.isEmpty {
            emptyHint(selectedFilter == .liked
                      ? store.l("empty_liked", en: "Tap the heart on any track to save it here.", bn: "পছন্দের গান এখানে দেখতে হার্ট আইকনে ট্যাপ করুন।")
                      : store.l("empty_local", en: "Import FLAC, MP3, WAV, M4A, or Opus files from Files.", bn: "ফাইল থেকে FLAC, MP3, WAV, M4A বা Opus গান যোগ করুন।"))
        } else {
            LazyVStack(spacing: 0) {
                ForEach(list) { track in
                    SitaraTrackRow(
                        track: track,
                        isCurrent: store.currentTrack?.id == track.id,
                        isLiked: store.isLiked(track),
                        onPlay: { store.playTrack(track, inQueue: list) },
                        onToggleLike: { store.toggleLike(track) },
                        onAddToPlaylist: {
                            if let target = store.playlists.first { store.addTrack(track, toPlaylist: target.id) }
                            else { store.createPlaylist(name: store.l("favorites_mix", en: "Favorites mix", bn: "পছন্দের মিক্স"), initialTrack: track) }
                        }
                    )
                }
            }
        }
    }

    private var playlistsSection: some View {
        let active = store.playlists.first { $0.id == selectedPlaylistId } ?? store.playlists.first
        let tracks = active?.tracks ?? []
        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(store.playlists) { pl in
                            CarbonActionChip(title: "\(pl.name) (\(pl.tracks.count))",
                                             isSelected: active?.id == pl.id, tokens: tokens) { selectedPlaylistId = pl.id }
                        }
                    }
                }
                CarbonCircleIconButton(
                    icon: "plus", identifier: "library-new-playlist-btn",
                    accessibilityLabel: store.l("new_playlist", en: "New playlist", bn: "নতুন প্লেলিস্ট"),
                    tokens: tokens
                ) { showNewPlaylistAlert = true }
            }

            if tracks.isEmpty {
                emptyHint(store.l("empty_playlists", en: "Create a playlist or add songs from your library.", bn: "নতুন প্লেলিস্ট তৈরি করুন বা গান যোগ করুন।"))
            } else {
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

    private func emptyHint(_ text: String) -> some View {
        Text(text).font(.subheadline).foregroundStyle(tokens.textSecondary)
            .multilineTextAlignment(.center).frame(maxWidth: .infinity).padding(28).carbonSurface(tokens, radius: 16)
    }
}
