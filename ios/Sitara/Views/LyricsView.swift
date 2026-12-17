import SwiftUI

/// Synchronized karaoke lyrics viewer with word-level sweep, offline 6-script transliteration, and RTL support.
struct LyricsView: View {
    @Environment(SitaraStore.self) private var store
    @Environment(\.sitaraTokens) private var tokens
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var onOpenPoster: (() -> Void)? = nil

    private var isRtlTrack: Bool {
        store.currentTrack?.isRtl ?? false
    }

    var body: some View {
        VStack(spacing: 12) {
            toolbarRow

            if store.activeLyrics.isEmpty {
                emptyLyricsView
            } else {
                ScrollViewReader { proxy in
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 14) {
                            ForEach(Array(store.activeLyrics.enumerated()), id: \.offset) { idx, line in
                                lyricLineRow(idx: idx, line: line)
                                    .id(idx)
                            }
                        }
                        .padding(.vertical, 10)
                    }
                    .scrollIndicators(.hidden)
                    .environment(\.layoutDirection, isRtlTrack ? .rightToLeft : .leftToRight)
                    .onChange(of: store.activeLyricIndex) { _, newIndex in
                        guard newIndex >= 0 && newIndex < store.activeLyrics.count else { return }
                        if reduceMotion {
                            proxy.scrollTo(newIndex, anchor: .center)
                        } else {
                            withAnimation(.easeInOut(duration: 0.25)) {
                                proxy.scrollTo(newIndex, anchor: .center)
                            }
                        }
                    }
                }
            }
        }
    }

    private var toolbarRow: some View {
        HStack(spacing: 10) {
            Toggle(
                isOn: Binding(
                    get: { store.transliterationEnabled },
                    set: { store.transliterationEnabled = $0 }
                )
            ) {
                Text(store.l("translit_toggle", en: "Transliterate", bn: "অফলাইন লিপ্যন্তর"))
                    .font(.caption.weight(.bold))
                    .foregroundStyle(tokens.textPrimary)
                    .lineLimit(1)
            }
            .toggleStyle(.switch)
            .tint(tokens.accent)
            .padding(.horizontal, 12)
            .frame(minHeight: 44)
            .background(tokens.elevatedSurface.opacity(0.85), in: Capsule())
            .overlay(Capsule().stroke(tokens.hairline, lineWidth: 1))
            .accessibilityIdentifier("lyrics-translit-toggle")

            Button {
                store.fetchOnlineLyricsForCurrentTrack()
            } label: {
                Image(systemName: "arrow.clockwise")
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(tokens.textPrimary)
                    .frame(width: 44, height: 44)
                    .background(tokens.elevatedSurface.opacity(0.85), in: Circle())
                    .overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("lyrics-fetch-btn")
            .accessibilityLabel(store.l("fetch_lyrics", en: "Fetch Lyrics", bn: "লিরিকস আনুন"))

            if let onOpenPoster {
                Button(action: onOpenPoster) {
                    Image(systemName: "square.and.arrow.up.on.square")
                        .font(.subheadline.weight(.semibold))
                        .foregroundStyle(tokens.textPrimary)
                        .frame(width: 44, height: 44)
                        .background(tokens.elevatedSurface.opacity(0.85), in: Circle())
                        .overlay(Circle().stroke(tokens.hairline, lineWidth: 1))
                }
                .buttonStyle(.plain)
                .accessibilityLabel(store.l("poster_studio", en: "Poster Studio", bn: "পোস্টার স্টুডিও"))
            }
        }
    }

    @ViewBuilder
    private func lyricLineRow(idx: Int, line: LyricLine) -> some View {
        let isActive = idx == store.activeLyricIndex
        let isOpposite = line.voice.lowercased() == "opposite"
        let translit = store.transliterationEnabled ? store.transliterated(line) : ""

        Button {
            store.seek(to: line.startSec)
        } label: {
            VStack(alignment: isOpposite ? .trailing : .leading, spacing: 5) {
                if isActive && !line.words.isEmpty {
                    wordTimedText(line: line)
                        .font(.title3.weight(.heavy))
                        .multilineTextAlignment(isOpposite ? .trailing : .leading)
                } else {
                    Text(line.text)
                        .font(isActive ? .title3.weight(.heavy) : .body.weight(.semibold))
                        .foregroundStyle(isActive ? tokens.textPrimary : tokens.textSecondary.opacity(0.75))
                        .multilineTextAlignment(isOpposite ? .trailing : .leading)
                }

                if let bg = line.backgroundText, !bg.isEmpty {
                    Text("(\(bg))")
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(tokens.textMuted)
                        .multilineTextAlignment(isOpposite ? .trailing : .leading)
                }

                if !translit.isEmpty && translit != line.text {
                    Text(translit)
                        .font(.subheadline.weight(.medium))
                        .foregroundStyle(isActive ? tokens.signalGold : tokens.textMuted)
                        .multilineTextAlignment(isOpposite ? .trailing : .leading)
                }
            }
            .frame(maxWidth: .infinity, alignment: isOpposite ? .trailing : .leading)
            .padding(.horizontal, 14)
            .padding(.vertical, 10)
            .frame(minHeight: 44)
            .background(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .fill(isActive ? tokens.elevatedSurface.opacity(0.92) : Color.clear)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 14, style: .continuous)
                    .stroke(isActive ? tokens.accent.opacity(0.35) : Color.clear, lineWidth: 1)
            )
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("lyrics-line-\(idx)")
        .accessibilityLabel(translit.isEmpty ? line.text : "\(line.text) — \(translit)")
    }

    private func wordTimedText(line: LyricLine) -> Text {
        let now = store.positionSec
        return line.words.reduce(Text("")) { partial, word in
            let sung = now >= word.startSec
            let piece = Text(word.text)
                .foregroundStyle(sung ? tokens.textPrimary : tokens.textSecondary.opacity(0.65))
            return partial + piece
        }
    }

    private var emptyLyricsView: some View {
        VStack(spacing: 12) {
            Spacer()
            Image(systemName: "text.quote")
                .font(.largeTitle)
                .foregroundStyle(tokens.textMuted)
            Text(store.l("no_lyrics_loaded", en: "No synced lyrics loaded for this track.", bn: "এই গানের জন্য কোনো সিঙ্কড লিরিকস নেই।"))
                .font(.subheadline)
                .foregroundStyle(tokens.textSecondary)
                .multilineTextAlignment(.center)
            Button {
                store.fetchOnlineLyricsForCurrentTrack()
            } label: {
                Text(store.l("fetch_lyrics", en: "Fetch LRCLIB", bn: "LRCLIB আনুন"))
                    .font(.subheadline.weight(.bold))
                    .foregroundStyle(tokens.onAccent)
                    .padding(.horizontal, 18)
                    .frame(minHeight: 44)
                    .background(tokens.accent, in: Capsule())
            }
            .buttonStyle(.plain)
            Spacer()
        }
        .frame(maxWidth: .infinity)
    }
}
