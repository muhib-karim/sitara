import Foundation
import Observation

/// Central @Observable state store integrating Rust core, audio engine, YouTube Music, LRCLIB/SponsorBlock, and Schema v2 backups.
@MainActor
@Observable
final class SitaraStore {
    // MARK: - Catalog, Queue & Discovery

    var tracks: [SitaraTrack]
    var queue: [SitaraTrack]
    var currentTrack: SitaraTrack?
    var chartTracks: [SitaraTrack] = []
    var searchResults: [SitaraTrack] = []
    var playlists: [UserPlaylist]
    var likedIds: Set<String>
    var recentSearches: [String] = []
    var searchQuery: String = ""

    // MARK: - Appearance & Localization

    var language: SitaraLanguage = .en
    var themeMode: SitaraThemeMode = .dark
    var material: SurfaceMaterial = .liquidGlass
    var palette: SitaraPalette = .sitara
    var artStyle: PlayerArtStyle = .sleeve

    // MARK: - Studio DSP & Transport Controls

    var eqEnabled: Bool = true {
        didSet { syncEngineSettings() }
    }
    var eqBandsDb: [Float] = Array(repeating: 0, count: 10) {
        didSet { syncEngineSettings() }
    }
    var preampDb: Float = 0 {
        didSet { syncEngineSettings() }
    }
    var eqPreset: EqPreset = .flat
    var autoEq: AutoEqProfile = .off {
        didSet { syncEngineSettings() }
    }
    var spatialWidth: Float = 0 {
        didSet { syncEngineSettings() }
    }
    var bassWarmth: Float = 0 {
        didSet { syncEngineSettings() }
    }
    var vocalCut: Float = 0 {
        didSet { syncEngineSettings() }
    }
    var crossfeed: CrossfeedMode = .off {
        didSet { syncEngineSettings() }
    }
    var pureBypass: Bool = false {
        didSet { syncEngineSettings() }
    }
    var sponsorBlockEnabled: Bool = true
    var transliterationEnabled: Bool = true
    var shuffleEnabled: Bool = false {
        didSet {
            applyShuffleStateChange()
        }
    }
    var repeatMode: RepeatMode = .off
    var speed: Float = 1.0 {
        didSet { syncEngineSettings() }
    }
    var volume: Float = 0.85 {
        didSet { syncEngineSettings() }
    }
    var loopASec: Double? = nil {
        didSet { syncEngineSettings() }
    }
    var loopBSec: Double? = nil {
        didSet { syncEngineSettings() }
    }

    var isOfflineMode: Bool = false
    var statusMessage: String? = nil

    // MARK: - Engine-Backed Live Playback Properties

    var telemetry: LiveAudioTelemetry { audioEngine.telemetry }
    var isPlaying: Bool { audioEngine.isPlaying }
    var positionSec: Double { audioEngine.positionSec }
    var durationSec: Double {
        let engineDur = audioEngine.durationSec
        if engineDur > 0 { return engineDur }
        return currentTrack?.durationSec ?? 0
    }
    var sleepRemainingSec: Int? { audioEngine.sleepRemainingSec }

    // MARK: - Private Services & Tasks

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

    // MARK: - Initialization

    init() {
        let initialTracks = ShowcaseCatalog.tracks
        self.tracks = initialTracks
        self.queue = initialTracks
        self.currentTrack = initialTracks.first
        self.playlists = ShowcaseCatalog.defaultPlaylists
        self.likedIds = ShowcaseCatalog.defaultLikedIds
        self.libraryIndex = SitaraLibraryIndexBridge(tracks: initialTracks)

        let args = ProcessInfo.processInfo.arguments
        if args.contains("--uitest-offline=1") {
            self.isOfflineMode = true
        }
        if args.contains("--uitest-lang=bn") {
            self.language = .bn
        }
        if args.contains("--uitest-theme=light") {
            self.themeMode = .light
        } else if args.contains("--uitest-theme=dark") {
            self.themeMode = .dark
        }

        wireAudioEngineCallbacks()
        syncEngineSettings()

        if let first = initialTracks.first {
            audioEngine.loadTrack(first, resolvedStreamURL: nil, autoPlay: false)
            audioEngine.updateNowPlayingMetadata(track: first, liked: isLiked(first))
        }

        startSponsorMonitor()
        scheduleInitialChartsFetch()
    }

    deinit {
        searchTask?.cancel()
        playbackTask?.cancel()
        lyricsTask?.cancel()
        chartsTask?.cancel()
        sponsorMonitorTimer?.invalidate()
    }

    // MARK: - Computed Lyrics, EQ, Signal Path & Sonic DNA

    var activeLyrics: [LyricLine] {
        currentTrack?.lyrics ?? []
    }

    var activeLyricIndex: Int {
        let lines = activeLyrics
        guard !lines.isEmpty else { return -1 }
        let starts = lines.map(\.startMs)
        let posMs = Int64((positionSec * 1000.0).rounded())
        return SitaraCore.activeLyricLine(startsMs: starts, positionMs: posMs)
    }

    var combinedEqBandsDb: [Float] {
        let manual = eqBandsDb
        let target = autoEq.bandsDb
        return (0..<10).map { i in
            let m = (eqEnabled && i < manual.count) ? manual[i] : 0
            let a = i < target.count ? target[i] : 0
            return max(-12, min(12, m + a))
        }
    }

    var signalPath: AudioSignalPath {
        let track = currentTrack
        let rateHz = telemetry.sampleRateHz > 0 ? telemetry.sampleRateHz : 48_000
        let rateKhz = rateHz % 1_000 == 0
            ? "\(rateHz / 1_000) kHz"
            : String(format: "%.1f kHz", Double(rateHz) / 1_000.0)
        let routeLabel = telemetry.outputRouteLabel
        let lowerRoute = routeLabel.lowercased()
        let isBluetooth = lowerRoute.contains("bluetooth") || lowerRoute.contains("airpods")
        let isLocal = track?.isLocal ?? false
        let isYouTube = track?.isYouTube ?? false

        var activeStages: [String] = []
        if eqEnabled && (eqBandsDb.contains(where: { abs($0) > 0.05 }) || abs(preampDb) > 0.05) {
            activeStages.append("10-Band EQ")
        }
        if autoEq != .off {
            activeStages.append("AutoEQ")
        }
        if spatialWidth > 0.01 {
            activeStages.append("Spatial \(Int((spatialWidth * 100).rounded()))%")
        }
        if bassWarmth > 0.01 {
            activeStages.append("Warmth \(Int((bassWarmth * 100).rounded()))%")
        }
        if vocalCut > 0.01 {
            activeStages.append("Sing \(Int((vocalCut * 100).rounded()))%")
        }
        if crossfeed != .off {
            activeStages.append("Crossfeed \(crossfeed.label)")
        }

        let dspActive = !pureBypass && !activeStages.isEmpty
        let compactBadge: String = if pureBypass {
            "PURE"
        } else if dspActive {
            "DSP"
        } else {
            "UNITY"
        }

        let srcTitle = track?.formatLabel ?? "OPUS 160K"
        let srcDetail = if isLocal {
            "Local PCM / Files source"
        } else if isYouTube {
            "YouTube Music adaptive stream"
        } else {
            "Studio waveform synthesizer"
        }

        let decDetail = if isLocal {
            "AVAudioFile float32 converter"
        } else if isYouTube {
            "AVPlayer adaptive media decoder"
        } else {
            "Real-time harmonic oscillator"
        }

        let dspDetail = if pureBypass {
            "Pure bypass active — zero-copy passthrough"
        } else if dspActive {
            activeStages.joined(separator: " · ")
        } else {
            "Unity gain — bit-exact passthrough"
        }

        let outStatus: SignalNodeStatus = (!isBluetooth && (pureBypass || telemetry.isHardwareDac))
            ? .pure
            : .processed

        let reason: String
        if isBluetooth {
            reason = "Bluetooth wireless transport re-encodes audio before reaching your headphones."
        } else if dspActive {
            reason = "Shaped cleanly in 32-bit float by \(activeStages.joined(separator: ", "))."
        } else if pureBypass {
            reason = telemetry.isHardwareDac
                ? "Pure Direct USB DAC passthrough active."
                : "Pure Direct engaged — Sitara DSP bypassed cleanly."
        } else {
            reason = "Unity Sitara Studio DSP; handed cleanly to \(routeLabel)."
        }

        let camelot = telemetry.camelotKey.isEmpty ? track?.camelotKey : telemetry.camelotKey

        return AudioSignalPath(
            verdictReason: reason,
            sampleRateHz: rateHz,
            channelCount: 2,
            bitDepthLabel: "32-bit float",
            camelotKey: camelot,
            compactBadge: compactBadge,
            nodes: [
                SignalNode(
                    title: "Source · \(srcTitle)",
                    detail: srcDetail,
                    status: isLocal ? .pure : .processed
                ),
                SignalNode(
                    title: "Audio Decoder",
                    detail: decDetail,
                    status: .pure
                ),
                SignalNode(
                    title: "PCM Pipeline",
                    detail: "\(rateKhz) · 32-bit float · Stereo",
                    status: .pure
                ),
                SignalNode(
                    title: "Sitara Studio DSP",
                    detail: dspDetail,
                    status: pureBypass ? .bypassed : (dspActive ? .processed : .pure)
                ),
                SignalNode(
                    title: "Output Sink",
                    detail: routeLabel,
                    status: outStatus
                ),
            ]
        )
    }

    var sonicDnaReport: SonicDnaReport {
        let total = max(totalPlayCount, listenHistory.count)
        let signature = classifySoundSignature()

        if total == 0 {
            return SonicDnaReport(
                archetype: "Fresh Canvas",
                chronotype: "Uncharted",
                soundSignature: signature,
                totalPlays: 0,
                diversityScore: 0,
                pureRatioPct: pureBypass ? 100 : 0,
                topArtists: []
            )
        }

        var artistCounts: [String: Int] = [:]
        var uniqueSongIds: Set<String> = []
        var hourBuckets: [Int: Int] = [:]
        let calendar = Calendar.current

        for entry in listenHistory {
            let artistName = entry.track.artist.trimmingCharacters(in: .whitespacesAndNewlines)
            if !artistName.isEmpty {
                artistCounts[artistName, default: 0] += 1
            }
            uniqueSongIds.insert(entry.track.id)
            let date = Date(timeIntervalSince1970: TimeInterval(entry.playedAt) / 1000.0)
            let hour = calendar.component(.hour, from: date)
            hourBuckets[hour, default: 0] += 1
        }

        let topArtists = artistCounts
            .map { SonicArtistStat(name: $0.key, plays: $0.value) }
            .sorted { lhs, rhs in
                if lhs.plays != rhs.plays { return lhs.plays > rhs.plays }
                return lhs.name < rhs.name
            }
            .prefix(5)

        let peakHour = hourBuckets.max { $0.value < $1.value }?.key
        let chronotype: String
        if let hour = peakHour {
            switch hour {
            case 5...10: chronotype = "Dawn Listener"
            case 11...16: chronotype = "Daytime Flow"
            case 17...20: chronotype = "Golden Hour"
            default: chronotype = "Night Owl"
            }
        } else {
            chronotype = "Uncharted"
        }

        let topArtistPlays = topArtists.first?.plays ?? 0
        let topShare = Int((Double(topArtistPlays) * 100.0 / Double(max(1, total))).rounded())
        let rawDiversity = min(60, artistCounts.count * 12) + min(40, uniqueSongIds.count * 4) - (topShare > 65 ? 15 : 0)
        let diversityScore = max(10, min(100, rawDiversity))
        let purePct = Int((Double(purePlayCount) * 100.0 / Double(max(1, total))).rounded())

        let isNight = peakHour.map { $0 >= 22 || $0 <= 4 } ?? false
        let archetype: String = if signature == "Bass-Sculpted" {
            "Bass Architect"
        } else if signature == "Spatial Stage" {
            "Soundstage Voyager"
        } else if isNight && signature == "Studio Flat" {
            "Midnight Audiophile"
        } else if isNight {
            "Nocturne Listener"
        } else if diversityScore >= 75 {
            "Deep Explorer"
        } else if topShare >= 50 {
            "Devoted Purist"
        } else if let h = peakHour, (5...10).contains(h) {
            "Solar Voyager"
        } else if signature == "Studio Flat" {
            "Acoustic Purist"
        } else {
            "Harmonic Curator"
        }

        return SonicDnaReport(
            archetype: archetype,
            chronotype: chronotype,
            soundSignature: signature,
            totalPlays: total,
            diversityScore: diversityScore,
            pureRatioPct: max(0, min(100, purePct)),
            topArtists: Array(topArtists)
        )
    }

    // MARK: - Localization & Transliteration

    func t(_ key: String) -> String {
        S.string(key, language: language)
    }

    func transliterated(_ line: LyricLine) -> String {
        if !line.rom.isEmpty {
            return line.rom
        }
        if let cached = translitCache[line.text] {
            return cached
        }
        let rom = SitaraCore.transliterate(line.text)
        translitCache[line.text] = rom
        return rom
    }

    // MARK: - Playback & Queue Actions

    func playTrack(_ track: SitaraTrack, inQueue customQueue: [SitaraTrack]? = nil) {
        if let customQueue, !customQueue.isEmpty {
            queue = customQueue
            originalQueueOrder = customQueue
            if shuffleEnabled {
                applyShuffleKeeping(track)
            }
        } else if !queue.contains(where: { $0.id == track.id }) {
            queue.append(track)
            originalQueueOrder = queue
        }

        currentTrack = track
        skippedSponsorIds.removeAll()
        loopASec = nil
        loopBSec = nil
        recordPlay(track)

        playbackTask?.cancel()
        lyricsTask?.cancel()

        if track.isYouTube && !isOfflineMode {
            audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: false)
            audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track))

            let targetId = track.id
            playbackTask = Task { [weak self] in
                guard let self else { return }
                do {
                    let streamUrl = try await self.ytClient.resolveAudioStream(videoId: targetId)
                    guard !Task.isCancelled, self.currentTrack?.id == targetId else { return }
                    self.audioEngine.loadTrack(track, resolvedStreamURL: streamUrl, autoPlay: true)
                    self.audioEngine.updateNowPlayingMetadata(track: track, liked: self.isLiked(track))
                } catch {
                    guard !Task.isCancelled, self.currentTrack?.id == targetId else { return }
                    self.audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: true)
                }
            }
        } else {
            audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: true)
            audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track))
        }

        if !isOfflineMode {
            if track.lyrics.isEmpty {
                fetchLyricsSilently(for: track)
            }
            if track.isYouTube && track.sponsorSegments.isEmpty {
                fetchSponsorSegmentsSilently(for: track)
            }
        }
    }

    func togglePlayPause() {
        if currentTrack == nil, let first = queue.first ?? tracks.first {
            playTrack(first, inQueue: tracks)
            return
        }
        audioEngine.togglePlayPause()
        if let currentTrack {
            audioEngine.updateNowPlayingMetadata(track: currentTrack, liked: isLiked(currentTrack))
        }
    }

    func nextTrack() {
        advanceTrack(automatic: false)
    }

    func previousTrack() {
        if positionSec > 3.0 {
            seek(to: 0)
            return
        }
        guard !queue.isEmpty else { return }
        guard let current = currentTrack,
              let idx = queue.firstIndex(where: { $0.id == current.id }) else {
            if let first = queue.first {
                playTrack(first, inQueue: queue)
            }
            return
        }

        if idx > 0 {
            playTrack(queue[idx - 1], inQueue: queue)
        } else if repeatMode == .all, let last = queue.last {
            playTrack(last, inQueue: queue)
        } else {
            seek(to: 0)
        }
    }

    func seek(to seconds: Double) {
        audioEngine.seek(to: seconds)
    }

    func sortQueueHarmonic() {
        guard !queue.isEmpty else { return }
        let anchor = currentTrack ?? queue[0]
        let anchorIdx = queue.firstIndex(where: { $0.id == anchor.id }) ?? 0
        let prefix = Array(queue.prefix(anchorIdx + 1))
        var pool = Array(queue.dropFirst(anchorIdx + 1))
        guard pool.count > 1 else { return }

        var sortedTail: [SitaraTrack] = []
        var cur = anchor
        while !pool.isEmpty {
            var bestIdx = 0
            var bestScore = Double.greatestFiniteMagnitude
            for (idx, candidate) in pool.enumerated() {
                let harmonicDist = Double(Self.camelotDistance(cur.camelotKey, candidate.camelotKey))
                let bpmDiff = abs(cur.bpm - candidate.bpm)
                let score = harmonicDist * 100.0 + bpmDiff
                if score < bestScore {
                    bestScore = score
                    bestIdx = idx
                }
            }
            let next = pool.remove(at: bestIdx)
            sortedTail.append(next)
            cur = next
        }

        queue = prefix + sortedTail
    }

    func shuffleRemainingQueue() {
        guard !queue.isEmpty else { return }
        let anchorIdx = currentTrack.flatMap { cur in queue.firstIndex(where: { $0.id == cur.id }) } ?? 0
        let prefix = Array(queue.prefix(anchorIdx + 1))
        let tail = Array(queue.dropFirst(anchorIdx + 1)).shuffled()
        queue = prefix + tail
    }

    // MARK: - Likes & Playlists

    func toggleLike(_ track: SitaraTrack) {
        toggleLike(track.id)
    }

    func toggleLike(_ id: String) {
        if likedIds.contains(id) {
            likedIds.remove(id)
        } else {
            likedIds.insert(id)
        }
        if let current = currentTrack, current.id == id {
            audioEngine.updateNowPlayingMetadata(track: current, liked: likedIds.contains(id))
        }
    }

    func isLiked(_ track: SitaraTrack) -> Bool {
        isLiked(track.id)
    }

    func isLiked(_ id: String) -> Bool {
        likedIds.contains(id)
    }

    func createPlaylist(name: String, initialTrack: SitaraTrack? = nil) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        let id = "pl-\(UUID().uuidString.prefix(8).lowercased())"
        let items = initialTrack.map { [$0] } ?? []
        playlists.append(UserPlaylist(id: id, name: clean, tracks: items))
    }

    func addTrack(_ track: SitaraTrack, toPlaylist playlistId: String) {
        guard let idx = playlists.firstIndex(where: { $0.id == playlistId }) else { return }
        if !playlists[idx].tracks.contains(where: { $0.id == track.id }) {
            playlists[idx].tracks.append(track)
        }
    }

    // MARK: - Equalizer, DSP, A-B Loop & Sleep Timer

    func applyEqPreset(_ preset: EqPreset) {
        eqPreset = preset
        if preset != .custom {
            eqBandsDb = preset.bandsDb
            preampDb = preset.preampDb
        }
        eqEnabled = true
    }

    func applyAutoEq(_ profile: AutoEqProfile) {
        autoEq = profile
    }

    func setEqBand(index: Int, db: Float) {
        guard index >= 0 && index < 10 else { return }
        var updated = eqBandsDb
        if updated.count != 10 {
            updated = Array(repeating: 0, count: 10)
        }
        let clamped = max(-12, min(12, db.rounded()))
        updated[index] = clamped
        eqBandsDb = updated
        eqEnabled = true
        eqPreset = EqPreset.allCases.first(where: { $0 != .custom && $0.bandsDb == updated }) ?? .custom
    }

    func resetEqualizer() {
        eqBandsDb = EqPreset.flat.bandsDb
        preampDb = 0
        eqPreset = .flat
        autoEq = .off
        spatialWidth = 0
        bassWarmth = 0
        vocalCut = 0
        crossfeed = .off
        eqEnabled = true
        showTransientStatus(t("status_eq_reset"))
    }

    func togglePureBypass() {
        pureBypass.toggle()
        showTransientStatus(pureBypass ? t("status_pure_on") : t("status_pure_off"))
    }

    func setLoopPointA() {
        let pos = max(0, positionSec)
        loopASec = pos
        if let b = loopBSec, b <= pos {
            loopBSec = nil
        }
    }

    func setLoopPointB() {
        let pos = max(0, positionSec)
        if let a = loopASec, pos > a + 0.1 {
            loopBSec = pos
        } else {
            loopASec = pos
            loopBSec = nil
        }
    }

    func clearLoopPoints() {
        loopASec = nil
        loopBSec = nil
    }

    func setSleepTimer(minutes: Int) {
        if minutes <= 0 {
            audioEngine.setSleepTimer(seconds: nil)
        } else {
            audioEngine.setSleepTimer(seconds: TimeInterval(minutes * 60))
        }
    }

    // MARK: - Search, Online Lyrics & Local File Import

    func performSearch(_ query: String) {
        searchQuery = query
        searchTask?.cancel()

        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            searchResults = []
            return
        }

        let localIndices = libraryIndex.search(query: trimmed, limit: 40)
        var localMatches: [SitaraTrack] = localIndices.compactMap { idx in
            tracks.indices.contains(idx) ? tracks[idx] : nil
        }

        if localMatches.isEmpty {
            localMatches = tracks.filter {
                $0.title.localizedCaseInsensitiveContains(trimmed)
                    || $0.artist.localizedCaseInsensitiveContains(trimmed)
                    || $0.album.localizedCaseInsensitiveContains(trimmed)
            }
        }
        searchResults = localMatches

        guard !isOfflineMode else {
            if trimmed.count >= 2 {
                recordRecentSearch(trimmed)
            }
            return
        }

        searchTask = Task { [weak self] in
            do {
                try await Task.sleep(nanoseconds: 280_000_000)
            } catch {
                return
            }
            guard let self, !Task.isCancelled else { return }
            self.recordRecentSearch(trimmed)

            do {
                let remote = try await self.ytClient.searchSongs(query: trimmed)
                guard !Task.isCancelled else { return }
                var combined = localMatches
                var seen = Set(combined.map(\.id))
                for item in remote where seen.insert(item.id).inserted {
                    combined.append(item)
                }
                if self.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines) == trimmed {
                    self.searchResults = combined
                }
            } catch {
                // Keep instant Rust local results on network error.
            }
        }
    }

    func fetchOnlineLyricsForCurrentTrack() {
        guard let track = currentTrack else { return }
        if isOfflineMode {
            showTransientStatus(t("status_lyrics_unavailable"))
            return
        }
        lyricsTask?.cancel()
        lyricsTask = Task { [weak self] in
            guard let self else { return }
            let fetched = await self.lyricsClient.fetchLyrics(
                title: track.title,
                artist: track.artist,
                durationSec: track.durationSec
            )
            guard !Task.isCancelled else { return }
            if fetched.isEmpty {
                self.showTransientStatus(self.t("status_lyrics_unavailable"))
            } else {
                self.applyLyrics(fetched, toTrackId: track.id)
                self.showTransientStatus(self.t("status_lyrics_loaded"))
            }
        }
    }

    func importLocalAudioFiles(urls: [URL]) {
        guard !urls.isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }
            var addedTracks: [SitaraTrack] = []
            var sidecarLyrics: [(stem: String, raw: String)] = []

            for url in urls {
                let ext = url.pathExtension.lowercased()
                if ext == "lrc" || ext == "ttml" {
                    let accessed = url.startAccessingSecurityScopedResource()
                    defer {
                        if accessed { url.stopAccessingSecurityScopedResource() }
                    }
                    if let raw = try? String(contentsOf: url, encoding: .utf8) {
                        sidecarLyrics.append((url.deletingPathExtension().lastPathComponent, raw))
                    }
                } else if let imported = await self.lyricsClient.loadLocalAudioMetadata(url: url) {
                    if !self.tracks.contains(where: { $0.id == imported.id }) {
                        self.tracks.insert(imported, at: 0)
                        addedTracks.append(imported)
                    }
                }
            }

            if !sidecarLyrics.isEmpty {
                for item in sidecarLyrics {
                    if let matchIdx = self.tracks.firstIndex(where: {
                        $0.title.localizedCaseInsensitiveContains(item.stem)
                            || ($0.localFileURL?.deletingPathExtension().lastPathComponent.caseInsensitiveCompare(item.stem) == .orderedSame)
                    }) {
                        let parsed = SitaraCore.parseLyrics(item.raw, trackDurationSec: self.tracks[matchIdx].durationSec)
                        if !parsed.isEmpty {
                            self.applyLyrics(parsed, toTrackId: self.tracks[matchIdx].id)
                        }
                    } else if let cur = self.currentTrack {
                        let parsed = SitaraCore.parseLyrics(item.raw, trackDurationSec: cur.durationSec)
                        if !parsed.isEmpty {
                            self.applyLyrics(parsed, toTrackId: cur.id)
                        }
                    }
                }
            }

            if !addedTracks.isEmpty {
                self.rebuildSearchIndex()
                self.showTransientStatus(self.t("status_imported_audio"))
                if let firstNew = addedTracks.first {
                    self.playTrack(firstNew, inQueue: self.tracks)
                }
            } else if !sidecarLyrics.isEmpty {
                self.showTransientStatus(self.t("status_lyrics_loaded"))
            }
        }
    }

    // MARK: - Schema v2 Backup Export & Restore

    func exportBackupJsonData() -> Data {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let tracksById = Dictionary(uniqueKeysWithValues: tracks.map { ($0.id, $0) })

        let likedEntries: [SitaraBackupLikedEntry] = likedIds.sorted().compactMap { id in
            guard let track = tracksById[id] ?? (currentTrack?.id == id ? currentTrack : nil) else {
                return nil
            }
            return SitaraBackupLikedEntry(track: SitaraBackupTrackPayload(from: track), likedAt: nowMs)
        }

        let playlistEntries: [SitaraBackupPlaylistEntry] = playlists.map { pl in
            SitaraBackupPlaylistEntry(
                name: pl.name,
                createdAt: nowMs,
                updatedAt: nowMs,
                songs: pl.tracks.map {
                    SitaraBackupPlaylistSongEntry(track: SitaraBackupTrackPayload(from: $0), addedAt: nowMs)
                }
            )
        }

        let settingsMap: [String: String] = [
            "ios_language": language.rawValue,
            "theme_mode": themeMode.rawValue,
            "surface_material": material.rawValue,
            "palette": palette.rawValue,
            "art_style": artStyle.rawValue,
            "equaliser_on": String(eqEnabled),
            "equaliser_bands": eqBandsDb.map { String(Int($0.rounded())) }.joined(separator: ","),
            "equaliser_preamp": String(Int(preampDb.rounded())),
            "equaliser_spatial_width": String(spatialWidth),
            "equaliser_bass_warmth": String(bassWarmth),
            "vocal_cut": String(vocalCut),
            "crossfeed": crossfeed.rawValue,
            "pure_bypass": String(pureBypass),
            "auto_eq_profile": autoEq.rawValue,
            "sponsor_block_enabled": String(sponsorBlockEnabled),
            "show_transliteration": String(transliterationEnabled),
            "recent_searches": recentSearches.joined(separator: "\n"),
        ]

        let backup = SitaraBackupV2(
            format: SitaraBackupV2.expectedFormat,
            schemaVersion: SitaraBackupV2.currentSchemaVersion,
            appVersion: "7.0.0",
            createdAt: nowMs,
            liked: likedEntries,
            playlists: playlistEntries,
            history: listenHistory,
            settings: settingsMap
        )

        let encoder = JSONEncoder()
        encoder.outputFormatting = [.sortedKeys]
        return (try? encoder.encode(backup)) ?? Data(#"{"format":"sitara-backup","schemaVersion":2}"#.utf8)
    }

    @discardableResult
    func importBackupJsonData(_ data: Data) -> Bool {
        guard let backup = try? SitaraBackupV2.decode(data) else {
            return false
        }

        var existingIds = Set(tracks.map(\.id))
        func ensureTrackInLibrary(_ payload: SitaraBackupTrackPayload) -> SitaraTrack {
            if let existing = tracks.first(where: { $0.id == payload.id }) {
                return existing
            }
            let built = payload.toSitaraTrack()
            if existingIds.insert(built.id).inserted {
                tracks.append(built)
            }
            return built
        }

        var restoredLikes = Set<String>()
        for item in backup.liked {
            let tr = ensureTrackInLibrary(item.track)
            restoredLikes.insert(tr.id)
        }
        likedIds = restoredLikes

        if !backup.playlists.isEmpty {
            playlists = backup.playlists.enumerated().map { idx, pl in
                UserPlaylist(
                    id: "pl-restored-\(idx + 1)",
                    name: pl.name,
                    tracks: pl.songs.map { ensureTrackInLibrary($0.track) }
                )
            }
        }

        listenHistory = backup.history
        totalPlayCount = max(totalPlayCount, backup.history.count)

        let cfg = backup.settings
        if let langRaw = cfg["ios_language"], let parsedLang = SitaraLanguage(rawValue: langRaw) {
            language = parsedLang
        }
        if let themeRaw = cfg["theme_mode"], let parsedTheme = SitaraThemeMode(rawValue: themeRaw) {
            themeMode = parsedTheme
        }
        if let matRaw = cfg["surface_material"], let parsedMat = SurfaceMaterial(rawValue: matRaw) {
            material = parsedMat
        }
        if let palRaw = cfg["palette"], let parsedPal = SitaraPalette(rawValue: palRaw) {
            palette = parsedPal
        }
        if let artRaw = cfg["art_style"], let parsedArt = PlayerArtStyle(rawValue: artRaw) {
            artStyle = parsedArt
        }
        if let eqOn = cfg["equaliser_on"], let val = Bool(eqOn) {
            eqEnabled = val
        }
        if let bandsRaw = cfg["equaliser_bands"] {
            let parsedBands = bandsRaw.split(separator: ",").compactMap { Float($0.trimmingCharacters(in: .whitespaces)) }
            if parsedBands.count == 10 {
                eqBandsDb = parsedBands.map { max(-12, min(12, $0)) }
            }
        }
        if let preRaw = cfg["equaliser_preamp"], let val = Float(preRaw) {
            preampDb = max(-12, min(12, val))
        }
        if let spRaw = cfg["equaliser_spatial_width"], let val = Float(spRaw) {
            spatialWidth = max(0, min(1, val))
        }
        if let bwRaw = cfg["equaliser_bass_warmth"], let val = Float(bwRaw) {
            bassWarmth = max(0, min(1, val))
        }
        if let vcRaw = cfg["vocal_cut"], let val = Float(vcRaw) {
            vocalCut = max(0, min(1, val))
        }
        if let xfRaw = cfg["crossfeed"], let parsedXf = CrossfeedMode(rawValue: xfRaw) {
            crossfeed = parsedXf
        }
        if let pureRaw = cfg["pure_bypass"], let val = Bool(pureRaw) {
            pureBypass = val
        }
        if let autoRaw = cfg["auto_eq_profile"], let parsedAuto = AutoEqProfile(rawValue: autoRaw) {
            autoEq = parsedAuto
        }
        if let sbRaw = cfg["sponsor_block_enabled"], let val = Bool(sbRaw) {
            sponsorBlockEnabled = val
        }
        if let trRaw = cfg["show_transliteration"], let val = Bool(trRaw) {
            transliterationEnabled = val
        }
        if let recentRaw = cfg["recent_searches"] {
            recentSearches = recentRaw
                .components(separatedBy: .newlines)
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
        }

        rebuildSearchIndex()
        syncEngineSettings()
        return true
    }

    // MARK: - Private Helpers

    private func wireAudioEngineCallbacks() {
        audioEngine.onTrackEnded = { [weak self] in
            self?.handleEngineTrackEnded()
        }
        audioEngine.onRemoteNext = { [weak self] in
            self?.nextTrack()
        }
        audioEngine.onRemotePrevious = { [weak self] in
            self?.previousTrack()
        }
    }

    private func syncEngineSettings() {
        let engineSettings = AudioEngineSettings(
            eqEnabled: eqEnabled || autoEq != .off,
            bandsDb: combinedEqBandsDb,
            preampDb: max(-12, min(12, preampDb + (autoEq == .off ? 0 : autoEq.preampDb))),
            spatialWidth: spatialWidth,
            bassWarmth: bassWarmth,
            vocalCut: vocalCut,
            crossfeedStrength: crossfeed.strength,
            pureBypass: pureBypass,
            speed: speed,
            volume: volume,
            muted: false,
            loopASec: loopASec,
            loopBSec: loopBSec
        )
        audioEngine.applySettings(engineSettings)
    }

    private func handleEngineTrackEnded() {
        if repeatMode == .one, let currentTrack {
            seek(to: 0)
            audioEngine.play()
            audioEngine.updateNowPlayingMetadata(track: currentTrack, liked: isLiked(currentTrack))
            return
        }
        advanceTrack(automatic: true)
    }

    private func advanceTrack(automatic: Bool) {
        guard !queue.isEmpty else { return }
        guard let current = currentTrack,
              let idx = queue.firstIndex(where: { $0.id == current.id }) else {
            if let first = queue.first {
                playTrack(first, inQueue: queue)
            }
            return
        }

        if idx + 1 < queue.count {
            playTrack(queue[idx + 1], inQueue: queue)
        } else if repeatMode == .all, let first = queue.first {
            playTrack(first, inQueue: queue)
        } else if !automatic, let first = queue.first {
            playTrack(first, inQueue: queue)
        }
    }

    private func applyShuffleStateChange() {
        guard !queue.isEmpty else { return }
        if shuffleEnabled {
            originalQueueOrder = queue
            if let cur = currentTrack {
                applyShuffleKeeping(cur)
            } else {
                queue.shuffle()
            }
        } else if !originalQueueOrder.isEmpty {
            queue = originalQueueOrder
        }
    }

    private func applyShuffleKeeping(_ anchor: SitaraTrack) {
        let rest = queue.filter { $0.id != anchor.id }.shuffled()
        queue = [anchor] + rest
    }

    private func startSponsorMonitor() {
        let timer = Timer(timeInterval: 0.25, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.evaluateSponsorBlockSkip()
            }
        }
        RunLoop.main.add(timer, forMode: .common)
        sponsorMonitorTimer = timer
    }

    private func evaluateSponsorBlockSkip() {
        guard isPlaying,
              sponsorBlockEnabled,
              let track = currentTrack,
              !track.sponsorSegments.isEmpty else {
            return
        }
        let pos = positionSec
        for seg in track.sponsorSegments {
            if !skippedSponsorIds.contains(seg.id),
               pos >= seg.startSec,
               pos < seg.endSec - 0.35 {
                skippedSponsorIds.insert(seg.id)
                seek(to: seg.endSec)
                showTransientStatus(t("status_sponsor_skipped"))
                break
            }
        }
    }

    private func scheduleInitialChartsFetch() {
        chartsTask = Task { [weak self] in
            await Task.yield()
            guard let self, !Task.isCancelled, !self.isOfflineMode else { return }
            do {
                let charts = try await self.ytClient.trendingCharts(countryCode: "US")
                guard !Task.isCancelled, !self.isOfflineMode, !charts.isEmpty else { return }
                self.chartTracks = Array(charts.prefix(20))
            } catch {
                // Offline / unreachable network leaves showcase catalog intact.
            }
        }
    }

    private func fetchLyricsSilently(for track: SitaraTrack) {
        lyricsTask = Task { [weak self] in
            guard let self else { return }
            let fetched = await self.lyricsClient.fetchLyrics(
                title: track.title,
                artist: track.artist,
                durationSec: track.durationSec
            )
            guard !Task.isCancelled, !fetched.isEmpty else { return }
            self.applyLyrics(fetched, toTrackId: track.id)
        }
    }

    private func fetchSponsorSegmentsSilently(for track: SitaraTrack) {
        Task { [weak self] in
            guard let self else { return }
            let segments = await self.lyricsClient.fetchSponsorSegments(videoId: track.id)
            guard !segments.isEmpty else { return }
            self.applySponsorSegments(segments, toTrackId: track.id)
        }
    }

    private func applyLyrics(_ lines: [LyricLine], toTrackId id: String) {
        if var cur = currentTrack, cur.id == id {
            cur.lyrics = lines
            currentTrack = cur
        }
        for i in tracks.indices where tracks[i].id == id {
            tracks[i].lyrics = lines
        }
        for i in queue.indices where queue[i].id == id {
            queue[i].lyrics = lines
        }
    }

    private func applySponsorSegments(_ segments: [SponsorSegment], toTrackId id: String) {
        if var cur = currentTrack, cur.id == id {
            cur.sponsorSegments = segments
            currentTrack = cur
        }
        for i in tracks.indices where tracks[i].id == id {
            tracks[i].sponsorSegments = segments
        }
        for i in queue.indices where queue[i].id == id {
            queue[i].sponsorSegments = segments
        }
    }

    private func recordPlay(_ track: SitaraTrack) {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000.0).rounded())
        let listenedMs = max(0, Int64((track.durationSec * 1000.0).rounded()))
        listenHistory.append(
            SitaraBackupHistoryEntry(
                track: SitaraBackupTrackPayload(from: track),
                playedAt: nowMs,
                listenedMs: listenedMs
            )
        )
        if listenHistory.count > 2_000 {
            listenHistory.removeFirst(listenHistory.count - 2_000)
        }
        totalPlayCount += 1
        if pureBypass {
            purePlayCount += 1
        }
    }

    private func recordRecentSearch(_ query: String) {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard clean.count >= 2 else { return }
        recentSearches.removeAll { $0.caseInsensitiveCompare(clean) == .orderedSame }
        recentSearches.insert(clean, at: 0)
        if recentSearches.count > 10 {
            recentSearches = Array(recentSearches.prefix(10))
        }
    }

    private func rebuildSearchIndex() {
        libraryIndex = SitaraLibraryIndexBridge(tracks: tracks)
    }

    private func showTransientStatus(_ message: String) {
        statusMessage = message
        Task { [weak self] in
            try? await Task.sleep(nanoseconds: 2_600_000_000)
            guard let self else { return }
            if self.statusMessage == message {
                self.statusMessage = nil
            }
        }
    }

    private func classifySoundSignature() -> String {
        let bands = combinedEqBandsDb
        let isFlat = pureBypass
            || (!eqEnabled && autoEq == .off)
            || (bands.allSatisfy { abs($0) < 0.05 } && spatialWidth < 0.05 && bassWarmth < 0.05)
        if isFlat {
            return "Studio Flat"
        }
        if spatialWidth >= 0.35 {
            return "Spatial Stage"
        }
        let lowAvg = bands.prefix(3).reduce(0, +) / 3.0
        let midAvg = bands.dropFirst(3).prefix(4).reduce(0, +) / 4.0
        let highAvg = bands.suffix(3).reduce(0, +) / 3.0

        if lowAvg >= 2.0 || bassWarmth >= 0.45 {
            return "Bass-Sculpted"
        }
        if highAvg >= 2.0 && lowAvg < 1.5 {
            return "Airy & Crisp"
        }
        if midAvg >= 2.0 {
            return "Vocal Focus"
        }
        if lowAvg <= -2.0 && highAvg <= -1.5 {
            return "Late-Night Soft"
        }
        return "Custom Contour"
    }

    private static func camelotDistance(_ a: String, _ b: String) -> Int {
        func parse(_ raw: String) -> (num: Int, mode: Character)? {
            let clean = raw.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
            guard let last = clean.last, last == "A" || last == "B",
                  let num = Int(clean.dropLast()), (1...12).contains(num) else {
                return nil
            }
            return (num, last)
        }
        guard let pa = parse(a), let pb = parse(b) else { return 99 }
        let diff = min((pa.num - pb.num + 12) % 12, (pb.num - pa.num + 12) % 12)
        let same = pa.mode == pb.mode
        if diff == 0 && same { return 0 }
        if (diff == 0 && !same) || (diff == 1 && same) { return 1 }
        return diff + (same ? 1 : 2)
    }
}
