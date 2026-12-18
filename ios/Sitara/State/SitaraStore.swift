import Foundation
import Observation

/// Central @Observable state store integrating Rust core, audio engine, YouTube Music, LRCLIB/SponsorBlock, and Schema v2 backups.
@MainActor
@Observable
final class SitaraStore {
    var tracks: [SitaraTrack]
    var queue: [SitaraTrack]
    var currentTrack: SitaraTrack?
    var chartTracks: [SitaraTrack] = []
    var searchResults: [SitaraTrack] = []
    var playlists: [UserPlaylist]
    var likedIds: Set<String>
    var recentSearches: [String] = []
    var searchQuery: String = ""

    var language: SitaraLanguage = .en
    var themeMode: SitaraThemeMode = .dark
    var material: SurfaceMaterial = .liquidGlass
    var palette: SitaraPalette = .sitara
    var artStyle: PlayerArtStyle = .sleeve

    var eqEnabled: Bool = true { didSet { syncEngineSettings() } }
    var eqBandsDb: [Float] = Array(repeating: 0, count: 10) { didSet { syncEngineSettings() } }
    var preampDb: Float = 0 { didSet { syncEngineSettings() } }
    var eqPreset: EqPreset = .flat
    var autoEq: AutoEqProfile = .off { didSet { syncEngineSettings() } }
    var spatialWidth: Float = 0 { didSet { syncEngineSettings() } }
    var bassWarmth: Float = 0 { didSet { syncEngineSettings() } }
    var vocalCut: Float = 0 { didSet { syncEngineSettings() } }
    var crossfeed: CrossfeedMode = .off { didSet { syncEngineSettings() } }
    var pureBypass: Bool = false { didSet { syncEngineSettings() } }
    var sponsorBlockEnabled: Bool = true
    var transliterationEnabled: Bool = true
    var shuffleEnabled: Bool = false { didSet { applyShuffleStateChange() } }
    var repeatMode: RepeatMode = .off
    var speed: Float = 1.0 { didSet { syncEngineSettings() } }
    var volume: Float = 0.85 { didSet { syncEngineSettings() } }
    var loopASec: Double? = nil { didSet { syncEngineSettings() } }
    var loopBSec: Double? = nil { didSet { syncEngineSettings() } }
    var isOfflineMode: Bool = false
    var statusMessage: String? = nil

    var telemetry: LiveAudioTelemetry { audioEngine.telemetry }
    var isPlaying: Bool { audioEngine.isPlaying }
    var positionSec: Double { audioEngine.positionSec }
    var durationSec: Double { audioEngine.durationSec > 0 ? audioEngine.durationSec : (currentTrack?.durationSec ?? 0) }
    var sleepRemainingSec: Int? { audioEngine.sleepRemainingSec }

    @ObservationIgnored private let audioEngine = SitaraAudioEngine()
    @ObservationIgnored private let ytClient = YouTubeMusicClient()
    @ObservationIgnored private let lyricsClient = LyricsAndSponsorClient()
    @ObservationIgnored private var libraryIndex: SitaraLibraryIndexBridge
    @ObservationIgnored private nonisolated(unsafe) var searchTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var playbackTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var lyricsTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var chartsTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var sponsorMonitorTimer: Timer?
    @ObservationIgnored private var skippedSponsorIds: Set<String> = []
    @ObservationIgnored private var translitCache: [String: String] = [:]
    @ObservationIgnored private var originalQueueOrder: [SitaraTrack] = []
    @ObservationIgnored private var listenHistory: [SitaraBackupHistoryEntry] = []
    @ObservationIgnored private var purePlayCount: Int = 0
    @ObservationIgnored private var totalPlayCount: Int = 0

    init() {
        let initial = ShowcaseCatalog.tracks
        tracks = initial; queue = initial; currentTrack = initial.first
        playlists = ShowcaseCatalog.defaultPlaylists; likedIds = ShowcaseCatalog.defaultLikedIds
        libraryIndex = SitaraLibraryIndexBridge(tracks: initial)

        let args = ProcessInfo.processInfo.arguments
        if args.contains("--uitest-offline=1") { isOfflineMode = true }
        if args.contains("--uitest-lang=bn") { language = .bn }
        if args.contains("--uitest-theme=light") { themeMode = .light }
        else if args.contains("--uitest-theme=dark") { themeMode = .dark }

        audioEngine.onTrackEnded = { [weak self] in self?.handleEngineTrackEnded() }
        audioEngine.onRemoteNext = { [weak self] in self?.nextTrack() }
        audioEngine.onRemotePrevious = { [weak self] in self?.previousTrack() }
        syncEngineSettings()

        if let first = initial.first {
            audioEngine.loadTrack(first, resolvedStreamURL: nil, autoPlay: false)
            audioEngine.updateNowPlayingMetadata(track: first, liked: isLiked(first))
        }
        let timer = Timer(timeInterval: 0.25, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in self?.evaluateSponsorBlockSkip() }
        }
        RunLoop.main.add(timer, forMode: .common)
        sponsorMonitorTimer = timer
        scheduleInitialChartsFetch()
    }

    deinit {
        searchTask?.cancel(); playbackTask?.cancel(); lyricsTask?.cancel(); chartsTask?.cancel()
        sponsorMonitorTimer?.invalidate()
    }

    var activeLyrics: [LyricLine] { currentTrack?.lyrics ?? [] }
    var activeLyricIndex: Int {
        activeLyrics.isEmpty ? -1 : SitaraCore.activeLyricLine(startsMs: activeLyrics.map(\.startMs), positionMs: Int64((positionSec * 1000.0).rounded()))
    }
    var combinedEqBandsDb: [Float] {
        (0..<10).map { i in
            let m = (eqEnabled && i < eqBandsDb.count) ? eqBandsDb[i] : 0
            let a = i < autoEq.bandsDb.count ? autoEq.bandsDb[i] : 0
            return max(-12, min(12, m + a))
        }
    }

    var signalPath: AudioSignalPath {
        let track = currentTrack
        let rateHz = telemetry.sampleRateHz > 0 ? telemetry.sampleRateHz : 48_000
        let rateKhz = rateHz % 1_000 == 0 ? "\(rateHz / 1_000) kHz" : String(format: "%.1f kHz", Double(rateHz) / 1_000.0)
        let route = telemetry.outputRouteLabel, isBt = route.lowercased().contains("bluetooth") || route.lowercased().contains("airpods")
        let isLocal = track?.isLocal ?? false, isYt = track?.isYouTube ?? false

        var stages: [String] = []
        if eqEnabled && (eqBandsDb.contains { abs($0) > 0.05 } || abs(preampDb) > 0.05) { stages.append("10-band EQ") }
        if autoEq != .off { stages.append("AutoEQ") }
        if spatialWidth > 0.01 { stages.append("Spatial \(Int((spatialWidth * 100).rounded()))%") }
        if bassWarmth > 0.01 { stages.append("Warmth \(Int((bassWarmth * 100).rounded()))%") }
        if vocalCut > 0.01 { stages.append("Sing \(Int((vocalCut * 100).rounded()))%") }
        if crossfeed != .off { stages.append("Crossfeed \(crossfeed.label)") }

        let dspActive = !pureBypass && !stages.isEmpty
        let badge = pureBypass ? "PURE" : (dspActive ? "DSP" : "UNITY")
        let reason = isBt ? "Bluetooth wireless transport re-encodes audio before reaching your headphones."
            : dspActive ? "Shaped cleanly in 32-bit float by \(stages.joined(separator: ", "))."
            : pureBypass ? (telemetry.isHardwareDac ? "Pure Direct USB DAC passthrough active." : "Pure Direct engaged — Sitara DSP bypassed cleanly.")
            : "Unity Sitara Studio DSP; handed cleanly to \(route)."

        return AudioSignalPath(
            verdictReason: reason, bitDepthLabel: "32-bit", compactBadge: badge, sampleRateHz: rateHz, channelCount: 2,
            camelotKey: telemetry.camelotKey.isEmpty ? track?.camelotKey : telemetry.camelotKey,
            nodes: [
                SignalNode(title: "Source · \(track?.formatLabel ?? "OPUS 160K")",
                           detail: isLocal ? "Local PCM / Files source" : (isYt ? "YouTube Music adaptive stream" : "Studio waveform synthesizer"),
                           status: isLocal ? .pure : .processed),
                SignalNode(title: "Audio decoder",
                           detail: isLocal ? "AVAudioFile float32 converter" : (isYt ? "AVPlayer adaptive media decoder" : "Real-time harmonic oscillator"),
                           status: .pure),
                SignalNode(title: "PCM pipeline", detail: "\(rateKhz) · 32-bit float · Stereo", status: .pure),
                SignalNode(title: "Sitara Studio DSP",
                           detail: pureBypass ? "Pure bypass active — zero-copy passthrough" : (dspActive ? stages.joined(separator: " · ") : "Unity gain — bit-exact passthrough"),
                           status: pureBypass ? .bypassed : (dspActive ? .processed : .pure)),
                SignalNode(title: "Output sink", detail: route, status: (!isBt && (pureBypass || telemetry.isHardwareDac)) ? .pure : .processed),
            ]
        )
    }

    var sonicDnaReport: SonicDnaReport {
        let total = max(totalPlayCount, listenHistory.count), signature = classifySoundSignature()
        guard total > 0 else {
            return SonicDnaReport(archetype: "Fresh Canvas", chronotype: "Uncharted", soundSignature: signature,
                                  totalPlays: 0, diversityScore: 0, pureRatioPct: pureBypass ? 100 : 0, topArtists: [])
        }
        var artistCounts: [String: Int] = [:], uniqueIds = Set<String>(), hourBuckets: [Int: Int] = [:]
        for entry in listenHistory {
            let name = entry.track.artist.trimmingCharacters(in: .whitespacesAndNewlines)
            if !name.isEmpty { artistCounts[name, default: 0] += 1 }
            uniqueIds.insert(entry.track.id)
            let hour = Calendar.current.component(.hour, from: Date(timeIntervalSince1970: TimeInterval(entry.playedAt) / 1000.0))
            hourBuckets[hour, default: 0] += 1
        }
        let topArtists = artistCounts.map { SonicArtistStat(name: $0.key, plays: $0.value) }
            .sorted { $0.plays != $1.plays ? $0.plays > $1.plays : $0.name < $1.name }.prefix(5)
        let peakHour = hourBuckets.max { $0.value < $1.value }?.key
        let chronotype: String = switch peakHour {
        case .some(5...10): "Dawn Listener"
        case .some(11...16): "Daytime Flow"
        case .some(17...20): "Golden Hour"
        case .some: "Night Owl"
        case .none: "Uncharted"
        }
        let topShare = Int((Double(topArtists.first?.plays ?? 0) * 100.0 / Double(max(1, total))).rounded())
        let diversity = max(10, min(100, min(60, artistCounts.count * 12) + min(40, uniqueIds.count * 4) - (topShare > 65 ? 15 : 0)))
        let purePct = max(0, min(100, Int((Double(purePlayCount) * 100.0 / Double(max(1, total))).rounded())))
        let isNight = peakHour.map { $0 >= 22 || $0 <= 4 } ?? false
        let archetype = signature == "Bass-Sculpted" ? "Bass Architect"
            : signature == "Spatial Stage" ? "Soundstage Voyager"
            : isNight && signature == "Studio Flat" ? "Midnight Audiophile"
            : isNight ? "Nocturne Listener" : diversity >= 75 ? "Deep Explorer"
            : topShare >= 50 ? "Devoted Purist" : (peakHour.map { (5...10).contains($0) } ?? false) ? "Solar Voyager"
            : signature == "Studio Flat" ? "Acoustic Purist" : "Harmonic Curator"
        return SonicDnaReport(archetype: archetype, chronotype: chronotype, soundSignature: signature,
                              totalPlays: total, diversityScore: diversity, pureRatioPct: purePct, topArtists: Array(topArtists))
    }

    func t(_ key: String) -> String { S.string(key, language: language) }

    func l(_ key: String, en: String, bn: String) -> String {
        let translated = t(key)
        if translated != key, language != .bn || translated.unicodeScalars.contains(where: { (0x0980...0x09FF).contains($0.value) }) {
            return translated
        }
        return language == .bn ? bn : en
    }

    func formattedClock(_ seconds: Double) -> String {
        let c = max(0, Int(seconds.rounded(.down))); return "\(c / 60):\(String(format: "%02d", c % 60))"
    }

    func transliterated(_ line: LyricLine) -> String {
        if !line.rom.isEmpty { return line.rom }
        if let cached = translitCache[line.text] { return cached }
        let rom = SitaraCore.transliterate(line.text); translitCache[line.text] = rom; return rom
    }

    func playTrack(_ track: SitaraTrack, inQueue customQueue: [SitaraTrack]? = nil) {
        if let customQueue, !customQueue.isEmpty {
            queue = customQueue; originalQueueOrder = customQueue; if shuffleEnabled { applyShuffleKeeping(track) }
        } else if !queue.contains(where: { $0.id == track.id }) {
            queue.append(track); originalQueueOrder = queue
        }
        currentTrack = track; skippedSponsorIds.removeAll(); loopASec = nil; loopBSec = nil
        recordPlay(track); playbackTask?.cancel(); lyricsTask?.cancel()

        if track.isYouTube && !isOfflineMode {
            audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: false)
            audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track))
            let targetId = track.id
            playbackTask = Task { [weak self] in
                guard let self else { return }
                let streamUrl = try? await self.ytClient.resolveAudioStream(videoId: targetId)
                guard !Task.isCancelled, self.currentTrack?.id == targetId else { return }
                self.audioEngine.loadTrack(track, resolvedStreamURL: streamUrl, autoPlay: true)
                self.audioEngine.updateNowPlayingMetadata(track: track, liked: self.isLiked(track))
            }
        } else {
            audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: true)
            audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track))
        }
        if !isOfflineMode {
            if track.lyrics.isEmpty { fetchLyricsSilently(for: track) }
            if track.isYouTube && track.sponsorSegments.isEmpty { fetchSponsorSegmentsSilently(for: track) }
        }
    }

    func togglePlayPause() {
        if currentTrack == nil, let first = queue.first ?? tracks.first { playTrack(first, inQueue: tracks); return }
        audioEngine.togglePlayPause()
        if let currentTrack { audioEngine.updateNowPlayingMetadata(track: currentTrack, liked: isLiked(currentTrack)) }
    }

    func nextTrack() { advanceTrack(automatic: false) }

    func previousTrack() {
        if positionSec > 3.0 { seek(to: 0); return }
        guard !queue.isEmpty else { return }
        guard let cur = currentTrack, let idx = queue.firstIndex(where: { $0.id == cur.id }) else {
            if let first = queue.first { playTrack(first, inQueue: queue) }; return
        }
        if idx > 0 { playTrack(queue[idx - 1], inQueue: queue) }
        else if repeatMode == .all, let last = queue.last { playTrack(last, inQueue: queue) }
        else { seek(to: 0) }
    }

    func seek(to seconds: Double) { audioEngine.seek(to: seconds) }

    func sortQueueHarmonic() {
        guard !queue.isEmpty else { return }
        let anchor = currentTrack ?? queue[0], anchorIdx = queue.firstIndex(where: { $0.id == anchor.id }) ?? 0
        let prefix = Array(queue.prefix(anchorIdx + 1)); var pool = Array(queue.dropFirst(anchorIdx + 1))
        guard pool.count > 1 else { return }
        var tail: [SitaraTrack] = [], cur = anchor
        while !pool.isEmpty {
            let bestIdx = pool.indices.min {
                (Double(Self.camelotDistance(cur.camelotKey, pool[$0].camelotKey)) * 100.0 + abs(cur.bpm - pool[$0].bpm))
                < (Double(Self.camelotDistance(cur.camelotKey, pool[$1].camelotKey)) * 100.0 + abs(cur.bpm - pool[$1].bpm))
            } ?? 0
            let next = pool.remove(at: bestIdx); tail.append(next); cur = next
        }
        queue = prefix + tail
    }

    func shuffleRemainingQueue() {
        guard !queue.isEmpty else { return }
        let idx = currentTrack.flatMap { cur in queue.firstIndex(where: { $0.id == cur.id }) } ?? 0
        queue = Array(queue.prefix(idx + 1)) + Array(queue.dropFirst(idx + 1)).shuffled()
    }

    func toggleLike(_ track: SitaraTrack) { toggleLike(track.id) }
    func toggleLike(_ id: String) {
        if likedIds.contains(id) { likedIds.remove(id) } else { likedIds.insert(id) }
        if let cur = currentTrack, cur.id == id { audioEngine.updateNowPlayingMetadata(track: cur, liked: likedIds.contains(id)) }
    }
    func isLiked(_ track: SitaraTrack) -> Bool { likedIds.contains(track.id) }
    func isLiked(_ id: String) -> Bool { likedIds.contains(id) }

    func createPlaylist(name: String, initialTrack: SitaraTrack? = nil) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines); guard !clean.isEmpty else { return }
        playlists.append(UserPlaylist(id: "pl-\(UUID().uuidString.prefix(8).lowercased())", name: clean, tracks: initialTrack.map { [$0] } ?? []))
    }

    func addTrack(_ track: SitaraTrack, toPlaylist playlistId: String) {
        guard let idx = playlists.firstIndex(where: { $0.id == playlistId }),
              !playlists[idx].tracks.contains(where: { $0.id == track.id }) else { return }
        playlists[idx].tracks.append(track)
    }

    func applyEqPreset(_ preset: EqPreset) {
        eqPreset = preset; if preset != .custom { eqBandsDb = preset.bandsDb; preampDb = preset.preampDb }; eqEnabled = true
    }
    func applyAutoEq(_ profile: AutoEqProfile) { autoEq = profile }

    func setEqBand(index: Int, db: Float) {
        guard (0..<10).contains(index) else { return }
        var updated = eqBandsDb.count == 10 ? eqBandsDb : Array(repeating: 0, count: 10)
        updated[index] = max(-12, min(12, db.rounded()))
        eqBandsDb = updated; eqEnabled = true
        eqPreset = EqPreset.allCases.first { $0 != .custom && $0.bandsDb == updated } ?? .custom
    }

    func resetEqualizer() {
        eqBandsDb = EqPreset.flat.bandsDb; preampDb = 0; eqPreset = .flat; autoEq = .off
        spatialWidth = 0; bassWarmth = 0; vocalCut = 0; crossfeed = .off; eqEnabled = true
        showTransientStatus(t("status_eq_reset"))
    }

    func togglePureBypass() { pureBypass.toggle(); showTransientStatus(pureBypass ? t("status_pure_on") : t("status_pure_off")) }
    func setLoopPointA() { let pos = max(0, positionSec); loopASec = pos; if let b = loopBSec, b <= pos { loopBSec = nil } }
    func setLoopPointB() { let pos = max(0, positionSec); if let a = loopASec, pos > a + 0.1 { loopBSec = pos } else { loopASec = pos; loopBSec = nil } }
    func clearLoopPoints() { loopASec = nil; loopBSec = nil }
    func setSleepTimer(minutes: Int) { audioEngine.setSleepTimer(seconds: minutes > 0 ? TimeInterval(minutes * 60) : nil) }

    func performSearch(_ query: String) {
        searchQuery = query; searchTask?.cancel()
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { searchResults = []; return }
        var local = libraryIndex.search(query: trimmed, limit: 40).compactMap { tracks.indices.contains($0) ? tracks[$0] : nil }
        if local.isEmpty {
            local = tracks.filter {
                $0.title.localizedCaseInsensitiveContains(trimmed) || $0.artist.localizedCaseInsensitiveContains(trimmed) || $0.album.localizedCaseInsensitiveContains(trimmed)
            }
        }
        searchResults = local
        guard !isOfflineMode else { if trimmed.count >= 2 { recordRecentSearch(trimmed) }; return }
        searchTask = Task { [weak self] in
            do { try await Task.sleep(nanoseconds: 280_000_000) } catch { return }
            guard let self, !Task.isCancelled else { return }
            self.recordRecentSearch(trimmed)
            guard let remote = try? await self.ytClient.searchSongs(query: trimmed), !Task.isCancelled else { return }
            var combined = local; var seen = Set(combined.map(\.id))
            for item in remote where seen.insert(item.id).inserted { combined.append(item) }
            if self.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines) == trimmed { self.searchResults = combined }
        }
    }

    func fetchOnlineLyricsForCurrentTrack() {
        guard let track = currentTrack else { return }
        guard !isOfflineMode else { showTransientStatus(t("status_lyrics_unavailable")); return }
        lyricsTask?.cancel()
        lyricsTask = Task { [weak self] in
            guard let self else { return }
            let fetched = await self.lyricsClient.fetchLyrics(title: track.title, artist: track.artist, durationSec: track.durationSec)
            guard !Task.isCancelled else { return }
            if fetched.isEmpty { self.showTransientStatus(self.t("status_lyrics_unavailable")) }
            else { self.mutateTrack(id: track.id) { $0.lyrics = fetched }; self.showTransientStatus(self.t("status_lyrics_loaded")) }
        }
    }

    func importLocalAudioFiles(urls: [URL]) {
        guard !urls.isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }
            var added: [SitaraTrack] = [], sidecars: [(stem: String, raw: String)] = []
            for url in urls {
                let ext = url.pathExtension.lowercased()
                if ext == "lrc" || ext == "ttml" {
                    let acc = url.startAccessingSecurityScopedResource()
                    defer { if acc { url.stopAccessingSecurityScopedResource() } }
                    if let raw = try? String(contentsOf: url, encoding: .utf8) { sidecars.append((url.deletingPathExtension().lastPathComponent, raw)) }
                } else if let imported = await self.lyricsClient.loadLocalAudioMetadata(url: url),
                          !self.tracks.contains(where: { $0.id == imported.id }) {
                    self.tracks.insert(imported, at: 0); added.append(imported)
                }
            }
            for sc in sidecars {
                if let target = self.tracks.first(where: {
                    $0.title.localizedCaseInsensitiveContains(sc.stem)
                        || ($0.localFileURL?.deletingPathExtension().lastPathComponent.caseInsensitiveCompare(sc.stem) == .orderedSame)
                }) ?? self.currentTrack {
                    let parsed = SitaraCore.parseLyrics(sc.raw, trackDurationSec: target.durationSec)
                    if !parsed.isEmpty { self.mutateTrack(id: target.id) { $0.lyrics = parsed } }
                }
            }
            if !added.isEmpty {
                self.libraryIndex = SitaraLibraryIndexBridge(tracks: self.tracks)
                self.showTransientStatus(self.t("status_imported_audio")); self.playTrack(added[0], inQueue: self.tracks)
            } else if !sidecars.isEmpty { self.showTransientStatus(self.t("status_lyrics_loaded")) }
        }
    }

    func exportBackupJsonData() -> Data {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let byId = Dictionary(uniqueKeysWithValues: tracks.map { ($0.id, $0) })
        let liked = likedIds.sorted().compactMap { id -> SitaraBackupLikedEntry? in
            guard let tr = byId[id] ?? (currentTrack?.id == id ? currentTrack : nil) else { return nil }
            return SitaraBackupLikedEntry(track: SitaraBackupTrackPayload(from: tr), likedAt: nowMs)
        }
        let plEntries = playlists.map { pl in
            SitaraBackupPlaylistEntry(name: pl.name, createdAt: nowMs, updatedAt: nowMs,
                                      songs: pl.tracks.map { SitaraBackupPlaylistSongEntry(track: SitaraBackupTrackPayload(from: $0), addedAt: nowMs) })
        }
        let cfg: [String: String] = [
            "ios_language": language.rawValue, "theme_mode": themeMode.rawValue, "surface_material": material.rawValue,
            "palette": palette.rawValue, "art_style": artStyle.rawValue, "equaliser_on": String(eqEnabled),
            "equaliser_bands": eqBandsDb.map { String(Int($0.rounded())) }.joined(separator: ","),
            "equaliser_preamp": String(Int(preampDb.rounded())), "equaliser_spatial_width": String(spatialWidth),
            "equaliser_bass_warmth": String(bassWarmth), "vocal_cut": String(vocalCut), "crossfeed": crossfeed.rawValue,
            "pure_bypass": String(pureBypass), "auto_eq_profile": autoEq.rawValue,
            "sponsor_block_enabled": String(sponsorBlockEnabled), "show_transliteration": String(transliterationEnabled),
            "recent_searches": recentSearches.joined(separator: "\n"),
        ]
        let backup = SitaraBackupV2(format: SitaraBackupV2.expectedFormat, schemaVersion: SitaraBackupV2.currentSchemaVersion,
                                    appVersion: "7.0.0", createdAt: nowMs, liked: liked, playlists: plEntries,
                                    history: listenHistory, settings: cfg)
        let enc = JSONEncoder(); enc.outputFormatting = [.sortedKeys]
        return (try? enc.encode(backup)) ?? Data(#"{"format":"sitara-backup","schemaVersion":2}"#.utf8)
    }

    @discardableResult
    func importBackupJsonData(_ data: Data) -> Bool {
        guard let backup = try? SitaraBackupV2.decode(data) else { return false }
        var knownIds = Set(tracks.map(\.id))
        func resolveTrack(_ p: SitaraBackupTrackPayload) -> SitaraTrack {
            if let existing = tracks.first(where: { $0.id == p.id }) { return existing }
            let built = p.toSitaraTrack(); if knownIds.insert(built.id).inserted { tracks.append(built) }; return built
        }
        likedIds = Set(backup.liked.map { resolveTrack($0.track).id })
        if !backup.playlists.isEmpty {
            playlists = backup.playlists.enumerated().map { UserPlaylist(id: "pl-restored-\($0 + 1)", name: $1.name, tracks: $1.songs.map { resolveTrack($0.track) }) }
        }
        listenHistory = backup.history; totalPlayCount = max(totalPlayCount, backup.history.count)

        let cfg = backup.settings
        if let v = cfg["ios_language"].flatMap(SitaraLanguage.init(rawValue:)) { language = v }
        if let v = cfg["theme_mode"].flatMap(SitaraThemeMode.init(rawValue:)) { themeMode = v }
        if let v = cfg["surface_material"].flatMap(SurfaceMaterial.init(rawValue:)) { material = v }
        if let v = cfg["palette"].flatMap(SitaraPalette.init(rawValue:)) { palette = v }
        if let v = cfg["art_style"].flatMap(PlayerArtStyle.init(rawValue:)) { artStyle = v }
        if let v = cfg["equaliser_on"].flatMap({ Bool($0) }) { eqEnabled = v }
        if let bands = cfg["equaliser_bands"]?.split(separator: ",").compactMap({ Float($0.trimmingCharacters(in: .whitespaces)) }),
           bands.count == 10 { eqBandsDb = bands.map { max(-12, min(12, $0)) } }
        if let v = cfg["equaliser_preamp"].flatMap({ Float($0) }) { preampDb = max(-12, min(12, v)) }
        if let v = cfg["equaliser_spatial_width"].flatMap({ Float($0) }) { spatialWidth = max(0, min(1, v)) }
        if let v = cfg["equaliser_bass_warmth"].flatMap({ Float($0) }) { bassWarmth = max(0, min(1, v)) }
        if let v = cfg["vocal_cut"].flatMap({ Float($0) }) { vocalCut = max(0, min(1, v)) }
        if let v = cfg["crossfeed"].flatMap(CrossfeedMode.init(rawValue:)) { crossfeed = v }
        if let v = cfg["pure_bypass"].flatMap({ Bool($0) }) { pureBypass = v }
        if let v = cfg["auto_eq_profile"].flatMap(AutoEqProfile.init(rawValue:)) { autoEq = v }
        if let v = cfg["sponsor_block_enabled"].flatMap({ Bool($0) }) { sponsorBlockEnabled = v }
        if let v = cfg["show_transliteration"].flatMap({ Bool($0) }) { transliterationEnabled = v }
        if let recent = cfg["recent_searches"] {
            recentSearches = recent.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
        }
        libraryIndex = SitaraLibraryIndexBridge(tracks: tracks); syncEngineSettings(); return true
    }

    private func syncEngineSettings() {
        audioEngine.applySettings(AudioEngineSettings(
            eqEnabled: eqEnabled || autoEq != .off, bandsDb: combinedEqBandsDb,
            preampDb: max(-12, min(12, preampDb + (autoEq == .off ? 0 : autoEq.preampDb))),
            spatialWidth: spatialWidth, bassWarmth: bassWarmth, vocalCut: vocalCut,
            crossfeedStrength: crossfeed.strength, pureBypass: pureBypass, speed: speed,
            volume: volume, muted: false, loopASec: loopASec, loopBSec: loopBSec
        ))
    }

    private func handleEngineTrackEnded() {
        if repeatMode == .one, let currentTrack {
            seek(to: 0); audioEngine.play(); audioEngine.updateNowPlayingMetadata(track: currentTrack, liked: isLiked(currentTrack)); return
        }
        advanceTrack(automatic: true)
    }

    private func advanceTrack(automatic: Bool) {
        guard !queue.isEmpty else { return }
        guard let cur = currentTrack, let idx = queue.firstIndex(where: { $0.id == cur.id }) else {
            if let first = queue.first { playTrack(first, inQueue: queue) }; return
        }
        if idx + 1 < queue.count { playTrack(queue[idx + 1], inQueue: queue) }
        else if repeatMode == .all || !automatic, let first = queue.first { playTrack(first, inQueue: queue) }
    }

    private func applyShuffleStateChange() {
        guard !queue.isEmpty else { return }
        if shuffleEnabled {
            originalQueueOrder = queue
            if let cur = currentTrack { applyShuffleKeeping(cur) } else { queue.shuffle() }
        } else if !originalQueueOrder.isEmpty { queue = originalQueueOrder }
    }

    private func applyShuffleKeeping(_ anchor: SitaraTrack) { queue = [anchor] + queue.filter { $0.id != anchor.id }.shuffled() }

    private func evaluateSponsorBlockSkip() {
        guard isPlaying, sponsorBlockEnabled, let track = currentTrack, !track.sponsorSegments.isEmpty else { return }
        let pos = positionSec
        if let seg = track.sponsorSegments.first(where: { !skippedSponsorIds.contains($0.id) && pos >= $0.startSec && pos < $0.endSec - 0.35 }) {
            skippedSponsorIds.insert(seg.id); seek(to: seg.endSec); showTransientStatus(t("status_sponsor_skipped"))
        }
    }

    private func scheduleInitialChartsFetch() {
        chartsTask = Task { [weak self] in
            await Task.yield()
            guard let self, !Task.isCancelled, !self.isOfflineMode,
                  let charts = try? await self.ytClient.trendingCharts(countryCode: "US"),
                  !Task.isCancelled, !self.isOfflineMode, !charts.isEmpty else { return }
            self.chartTracks = Array(charts.prefix(20))
        }
    }

    private func fetchLyricsSilently(for track: SitaraTrack) {
        lyricsTask = Task { [weak self] in
            guard let self else { return }
            let fetched = await self.lyricsClient.fetchLyrics(title: track.title, artist: track.artist, durationSec: track.durationSec)
            guard !Task.isCancelled, !fetched.isEmpty else { return }
            self.mutateTrack(id: track.id) { $0.lyrics = fetched }
        }
    }

    private func fetchSponsorSegmentsSilently(for track: SitaraTrack) {
        Task { [weak self] in
            guard let self else { return }
            let segments = await self.lyricsClient.fetchSponsorSegments(videoId: track.id)
            guard !segments.isEmpty else { return }
            self.mutateTrack(id: track.id) { $0.sponsorSegments = segments }
        }
    }

    private func mutateTrack(id: String, _ apply: (inout SitaraTrack) -> Void) {
        if var cur = currentTrack, cur.id == id { apply(&cur); currentTrack = cur }
        for i in tracks.indices where tracks[i].id == id { apply(&tracks[i]) }
        for i in queue.indices where queue[i].id == id { apply(&queue[i]) }
    }

    private func recordPlay(_ track: SitaraTrack) {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        listenHistory.append(SitaraBackupHistoryEntry(
            track: SitaraBackupTrackPayload(from: track), playedAt: nowMs,
            listenedMs: max(0, Int64((track.durationSec * 1000.0).rounded()))
        ))
        if listenHistory.count > 2_000 { listenHistory.removeFirst(listenHistory.count - 2_000) }
        totalPlayCount += 1; if pureBypass { purePlayCount += 1 }
    }

    private func recordRecentSearch(_ query: String) {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines); guard clean.count >= 2 else { return }
        recentSearches.removeAll { $0.caseInsensitiveCompare(clean) == .orderedSame }
        recentSearches.insert(clean, at: 0)
        if recentSearches.count > 10 { recentSearches = Array(recentSearches.prefix(10)) }
    }

    private func showTransientStatus(_ message: String) {
        statusMessage = message
        Task { [weak self] in
            _ = try? await Task.sleep(nanoseconds: 2_600_000_000)
            if self?.statusMessage == message { self?.statusMessage = nil }
        }
    }

    private func classifySoundSignature() -> String {
        let bands = combinedEqBandsDb
        if pureBypass || (!eqEnabled && autoEq == .off) || (bands.allSatisfy { abs($0) < 0.05 } && spatialWidth < 0.05 && bassWarmth < 0.05) {
            return "Studio Flat"
        }
        if spatialWidth >= 0.35 { return "Spatial Stage" }
        let low = bands.prefix(3).reduce(0, +) / 3.0, mid = bands.dropFirst(3).prefix(4).reduce(0, +) / 4.0, high = bands.suffix(3).reduce(0, +) / 3.0
        if low >= 2.0 || bassWarmth >= 0.45 { return "Bass-Sculpted" }
        if high >= 2.0 && low < 1.5 { return "Airy & Crisp" }
        if mid >= 2.0 { return "Vocal Focus" }
        return (low <= -2.0 && high <= -1.5) ? "Late-Night Soft" : "Custom Contour"
    }

    private static func camelotDistance(_ a: String, _ b: String) -> Int {
        func parse(_ raw: String) -> (Int, Character)? {
            let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard let last = clean.last, last == "A" || last == "B", let num = Int(clean.dropLast()), (1...12).contains(num) else { return nil }
            return (num, last)
        }
        guard let pa = parse(a), let pb = parse(b) else { return 99 }
        let diff = min((pa.0 - pb.0 + 12) % 12, (pb.0 - pa.0 + 12) % 12), same = pa.1 == pb.1
        return (diff == 0 && same) ? 0 : ((diff == 0 && !same) || (diff == 1 && same) ? 1 : diff + (same ? 1 : 2))
    }
}
