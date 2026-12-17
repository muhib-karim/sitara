import SwiftUI
import UniformTypeIdentifiers

enum LibraryFilterTab: String, CaseIterable, Identifiable {
    case all
    case liked
    case local
    case playlists

    var id: String { rawValue }

    @MainActor
    func title(in store: SitaraStore) -> String {
        switch self {
        case .all: return store.l("lib_all", en: "All", bn: "সব গান")
        case .liked: return store.l("lib_liked", en: "Liked", bn: "পছন্দ")
        case .local: return store.l("lib_local", en: "Local", bn: "লোকাল")
        case .playlists: return store.l("lib_playlists", en: "Playlists", bn: "প্লেলিস্ট")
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
        var types: [UTType] = [.audio, .mp3, .mpeg4Audio, .wav, .aiff]
        for ext in ["flac", "ogg", "opus", "m4a", "lrc", "ttml"] {
            if let ut = UTType(filenameExtension: ext) {
                types.append(ut)
            }
        }
        return types
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                headerRow
                filterTabs
                if selectedFilter == .playlists {
                    playlistsSection
                } else {
                    trackListSection
                }
            }
            .padding(.horizontal, 20)
            .padding(.top, 12)
            .padding(.bottom, bottomInset)
        }
        .scrollIndicators(.hidden)
        .fileImporter(
            isPresented: $showFileImporter,
            allowedContentTypes: importContentTypes,
            allowsMultipleSelection: true
        ) { result in
            if case .success(let urls) = result {
                store.importLocalAudioFiles(urls: urls)
            }
        }
        .alert(store.l("new_playlist", en: "New Playlist", bn: "নতুন প্লেলিস্ট"), isPresented: $showNewPlaylistAlert) {
            TextField(store.l("playlist_name", en: "Playlist name", bn: "প্লেলিস্টের নাম"), text: $newPlaylistName)
            Button(store.l("create", en: "Create", bn: "তৈরি করুন")) {
                let clean = newPlaylistName.trimmingCharacters(in: .whitespacesAndNewlines)
                if !clean.isEmpty {
                    store.createPlaylist(name: clean, initialTrack: store.currentTrack)
                    newPlaylistName = ""
                }
            }
            Button(store.l("cancel", en: "Cancel", bn: "বাতিল"), role: .cancel) {
                newPlaylistName = ""
            }
        }
    }

    private var headerRow: some View {
        HStack {
            Text(store.l("nav_library", en: "Library", bn: "লাইব্রেরি"))
                .font(.title2.weight(.heavy))
                .foregroundStyle(tokens.textPrimary)

            Spacer()

            Button {
                showFileImporter = true
            } label: {
                HStack(spacing: 6) {
                    Image(systemName: "plus.circle.fill")
                    Text(store.l("import_audio", en: "Import", bn: "ইমপোর্ট"))
                        .font(.caption.weight(.bold))
                }
                .foregroundStyle(tokens.onAccent)
                .padding(.horizontal, 14)
                .frame(minHeight: 44)
                .background(tokens.accent, in: Capsule())
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("library-import-btn")
            .accessibilityLabel(store.l("import_audio_full", en: "Import local audio files", bn: "লোকাল অডিও ফাইল যোগ করুন"))
        }
    }

    private var filterTabs: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: 8) {
                ForEach(LibraryFilterTab.allCases) { tab in
                    let isSelected = selectedFilter == tab
                    Button {
                        selectedFilter = tab
                    } label: {
                        Text(tab.title(in: store))
                            .font(.subheadline.weight(isSelected ? .bold : .medium))
                            .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                            .padding(.horizontal, 16)
                            .frame(minHeight: 44)
                            .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                    }
                    .buttonStyle(.plain)
                    .accessibilityIdentifier("library-tab-\(tab.rawValue)")
                    .accessibilityLabel(tab.title(in: store))
                }
            }
        }
    }

    @ViewBuilder
    private var trackListSection: some View {
        let list = switch selectedFilter {
        case .all: store.tracks
        case .liked: store.tracks.filter { store.isLiked($0) }
        case .local: store.tracks.filter { $0.isLocal }
        case .playlists: store.tracks
        }

        if list.isEmpty {
            emptyHint(
                selectedFilter == .liked
                    ? store.l("empty_liked", en: "Tap the heart on any track to save it here.", bn: "পছন্দের গান এখানে দেখতে হার্ট আইকনে ট্যাপ করুন।")
                    : store.l("empty_local", en: "Import FLAC, MP3, WAV, M4A, or Opus files from Files.", bn: "ফাইল থেকে FLAC, MP3, WAV, M4A বা Opus গান যোগ করুন।")
            )
        } else {
            LazyVStack(spacing: 8) {
                ForEach(list) { track in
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
                        onPlay: { store.playTrack(track, inQueue: list) },
                        onToggleLike: { store.toggleLike(track) },
                        onAddToPlaylist: {
                            if let target = store.playlists.first {
                                store.addTrack(track, toPlaylist: target.id)
                            } else {
                                store.createPlaylist(name: store.l("favorites_mix", en: "Favorites Mix", bn: "পছন্দের মিক্স"), initialTrack: track)
                            }
                        }
                    )
                }
            }
        }
    }

    private var playlistsSection: some View {
        let activePlaylist = store.playlists.first { $0.id == selectedPlaylistId } ?? store.playlists.first
        let playlistTracks = activePlaylist?.tracks ?? []

        return VStack(alignment: .leading, spacing: 14) {
            HStack {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 8) {
                        ForEach(store.playlists) { pl in
                            let isSelected = activePlaylist?.id == pl.id
                            Button {
                                selectedPlaylistId = pl.id
                            } label: {
                                Text("\(pl.name) (\(pl.tracks.count))")
                                    .font(.caption.weight(.bold))
                                    .foregroundStyle(isSelected ? tokens.onAccent : tokens.textPrimary)
                                    .padding(.horizontal, 14)
                                    .frame(minHeight: 44)
                                    .background(isSelected ? tokens.accent : tokens.elevatedSurface, in: Capsule())
                                    .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }

                Button {
                    showNewPlaylistAlert = true
                } label: {
                    Image(systemName: "plus")
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(tokens.textPrimary)
                        .frame(width: 44, height: 44)
                        .background(tokens.elevatedSurface, in: Circle())
                        .overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityIdentifier("library-new-playlist-btn")
                .accessibilityLabel(store.l("new_playlist", en: "New Playlist", bn: "নতুন প্লেলিস্ট"))
            }

            if playlistTracks.isEmpty {
                emptyHint(store.l("empty_playlists", en: "Create a playlist or add songs from your library.", bn: "নতুন প্লেলিস্ট তৈরি করুন বা গান যোগ করুন।"))
            } else {
                LazyVStack(spacing: 8) {
                    ForEach(playlistTracks) { track in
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
                            onPlay: { store.playTrack(track, inQueue: playlistTracks) },
                            onToggleLike: { store.toggleLike(track) }
                        )
                    }
                }
            }
        }
    }

    private func emptyHint(_ text: String) -> some View {
        Text(text)
            .font(.subheadline)
            .foregroundStyle(tokens.textSecondary)
            .multilineTextAlignment(.center)
            .frame(maxWidth: .infinity)
            .padding(28)
            .background(tokens.surface.opacity(0.6), in: RoundedRectangle(cornerRadius: 16, style: .continuous))
            .overlay(RoundedRectangle(cornerRadius: 16, style: .continuous).stroke(tokens.hairline, lineWidth: 1))
    }
}
