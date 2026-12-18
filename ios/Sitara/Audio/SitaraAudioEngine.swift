import AVFoundation
import MediaPlayer
import Observation
import os
import UIKit

/// Snapshot of DSP, transport speed, gain, and A-B loop parameters pushed to the audio engine.
struct AudioEngineSettings: Sendable, Equatable {
    var eqEnabled: Bool = true
    var bandsDb: [Float] = Array(repeating: 0, count: 10)
    var preampDb: Float = 0, spatialWidth: Float = 0, bassWarmth: Float = 0, vocalCut: Float = 0, crossfeedStrength: Float = 0
    var pureBypass: Bool = false
    var speed: Float = 1.0, volume: Float = 0.85
    var muted: Bool = false
    var loopASec: Double? = nil, loopBSec: Double? = nil
}

/// Real-time 24-band FFT spectrum, loudness, harmonic key, and output route telemetry.
struct LiveAudioTelemetry: Sendable, Equatable {
    var bands: [Float] = Array(repeating: 0, count: 24)
    var bassEnergy: Float = 0, midEnergy: Float = 0, trebleEnergy: Float = 0, rms: Float = 0
    var lufs: Float = -70, truePeakDb: Float = -96, bpmEstimate: Float = 0
    var camelotKey: String = ""
    var sampleRateHz: Int = 48_000
    var outputRouteLabel: String = "Built-in Speaker"
    var isHardwareDac: Bool = false
}

/// Hybrid AVAudioEngine + AVPlayer audio engine backed by Rust SitaraStudioDspBridge & SitaraDspAnalyzerBridge.
@MainActor
@Observable
final class SitaraAudioEngine {
    var isPlaying: Bool = false
    var positionSec: Double = 0
    var durationSec: Double = 0
    var telemetry = LiveAudioTelemetry()
    var sleepRemainingSec: Int? = nil

    @ObservationIgnored var onTrackEnded: (() -> Void)?
    @ObservationIgnored var onRemoteNext: (() -> Void)?
    @ObservationIgnored var onRemotePrevious: (() -> Void)?

    @ObservationIgnored private let renderState = AudioRenderState()
    @ObservationIgnored private let decodeQueue = DispatchQueue(label: "app.sitara.ios.pcm-decoder", qos: .userInitiated)
    @ObservationIgnored private nonisolated(unsafe) var audioEngine: AVAudioEngine?
    @ObservationIgnored private nonisolated(unsafe) var sourceNode: AVAudioSourceNode?
    @ObservationIgnored private nonisolated(unsafe) var playbackTimer: Timer?
    @ObservationIgnored private nonisolated(unsafe) var routeObserver: NSObjectProtocol?
    @ObservationIgnored private nonisolated(unsafe) var playerEndObserver: NSObjectProtocol?
    @ObservationIgnored private nonisolated(unsafe) var playerTimeObserver: Any?
    @ObservationIgnored private nonisolated(unsafe) var remoteCommandTargets: [(command: MPRemoteCommand, token: Any)] = []

    private var engineRunning = false
    private var settings = AudioEngineSettings()
    private var currentTrack: SitaraTrack?
    private var currentTrackLiked = false
    private var activeStreamPlayer: AVPlayer?
    private var activeDecodeSession: LocalPcmDecoder?
    private var activeSecurityScopedURL: URL?
    private var inFlightDecodeJobs = 0
    private var didEmitTrackEnded = false
    private var sleepDeadline: Date?
    private var sleepGain: Float = 1.0
    private var lastFallbackTickDate: Date?
    private var streamVisualizerPhase: Double = 0

    init() {
        let session = AVAudioSession.sharedInstance()
        _ = try? session.setCategory(.playback, mode: .default, options: [])
        _ = try? session.setActive(true)
        refreshAudioRouteTelemetry()
        setupAudioEngineGraph()
        registerRemoteCommands()
        routeObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main
        ) { [weak self] _ in Task { @MainActor [weak self] in self?.refreshAudioRouteTelemetry() } }
        let timer = Timer(timeInterval: 1.0 / 15.0, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in self?.tick() }
        }
        RunLoop.main.add(timer, forMode: .common)
        playbackTimer = timer
    }

    deinit {
        playbackTimer?.invalidate()
        if let routeObserver { NotificationCenter.default.removeObserver(routeObserver) }
        if let playerEndObserver { NotificationCenter.default.removeObserver(playerEndObserver) }
        remoteCommandTargets.forEach { $0.command.removeTarget($0.token) }
        audioEngine?.stop()
        renderState.setPlaying(false)
    }

    func loadTrack(_ track: SitaraTrack, resolvedStreamURL: URL? = nil, autoPlay: Bool) {
        currentTrack = track; currentTrackLiked = false; didEmitTrackEnded = false
        positionSec = 0; lastFallbackTickDate = Date()
        tearDownStreamPlayer(); releaseActiveLocalDecoder()

        let trackDuration = max(0, track.durationSec)
        durationSec = trackDuration

        if let streamURL = resolvedStreamURL, !streamURL.isFileURL {
            loadStreamPlayer(url: streamURL, autoPlay: autoPlay)
        } else if let localURL = (resolvedStreamURL?.isFileURL == true ? resolvedStreamURL : nil) ?? track.localFileURL {
            prepareLocalFilePlayback(url: localURL, track: track, autoPlay: autoPlay)
        } else {
            let synthDur = trackDuration > 0 ? trackDuration : 214.0
            durationSec = synthDur
            renderState.configureSynth(config: SynthConfig(track: track), durationSec: synthDur)
            renderState.applySettings(settings)
            if autoPlay { play() } else { pause() }
        }
        updateNowPlayingMetadata(track: track, liked: false)
    }

    func play() {
        guard let track = currentTrack else { return }
        if didEmitTrackEnded || (durationSec > 0 && positionSec >= durationSec - 0.05) { seek(to: 0) }
        didEmitTrackEnded = false; lastFallbackTickDate = Date()
        if let player = activeStreamPlayer {
            isPlaying = true; player.volume = effectiveOutputGain(); player.playImmediately(atRate: max(0.25, settings.speed))
        } else {
            _ = try? AVAudioSession.sharedInstance().setActive(true)
            ensureEngineStarted(); renderState.setPlaying(true); isPlaying = true
        }
        updateNowPlayingMetadata(track: track, liked: currentTrackLiked)
    }

    func pause() {
        activeStreamPlayer?.pause(); renderState.setPlaying(false)
        isPlaying = false; lastFallbackTickDate = Date(); updateNowPlayingPlaybackPosition()
    }

    func togglePlayPause() { isPlaying ? pause() : play() }

    func seek(to seconds: Double) {
        let clamped = durationSec > 0 ? max(0, min(durationSec, seconds)) : max(0, seconds)
        positionSec = clamped; didEmitTrackEnded = false; lastFallbackTickDate = Date()
        if let player = activeStreamPlayer {
            player.seek(to: CMTime(seconds: clamped, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
        } else if let decoder = activeDecodeSession {
            let gen = renderState.beginSeek(to: clamped)
            scheduleLocalChunkFill(decoder: decoder, targetSeekSec: clamped, generation: gen)
        } else {
            _ = renderState.beginSeek(to: clamped)
        }
        updateNowPlayingPlaybackPosition()
    }

    func applySettings(_ settings: AudioEngineSettings) {
        self.settings = settings; renderState.applySettings(settings)
        if let player = activeStreamPlayer {
            player.volume = effectiveOutputGain()
            if isPlaying { player.rate = max(0.25, settings.speed) }
        }
        updateNowPlayingPlaybackPosition()
    }

    func setSleepTimer(seconds: TimeInterval?) {
        if let seconds, seconds > 0 {
            sleepDeadline = Date().addingTimeInterval(seconds); sleepRemainingSec = Int(ceil(seconds))
        } else {
            sleepDeadline = nil; sleepRemainingSec = nil
        }
        sleepGain = 1.0; renderState.setSleepGain(1.0); activeStreamPlayer?.volume = effectiveOutputGain()
    }

    func updateNowPlayingMetadata(track: SitaraTrack, liked: Bool) {
        currentTrackLiked = liked
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        info[MPMediaItemPropertyTitle] = track.title
        info[MPMediaItemPropertyArtist] = track.artist
        info[MPMediaItemPropertyAlbumTitle] = track.album
        info[MPMediaItemPropertyPlaybackDuration] = durationSec > 0 ? durationSec : track.durationSec
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = positionSec
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? Double(settings.speed) : 0.0
        info[MPNowPlayingInfoPropertyDefaultPlaybackRate] = 1.0
        if let asset = track.coverAsset, !asset.isEmpty, let img = UIImage(named: asset), let png = img.pngData() {
            info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: img.size) { _ in UIImage(data: png) ?? UIImage() }
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPRemoteCommandCenter.shared().likeCommand.isActive = liked
    }

    private func refreshAudioRouteTelemetry() {
        let session = AVAudioSession.sharedInstance()
        let hwRate = Int(session.sampleRate.rounded()), resolvedRate = hwRate >= 8_000 ? hwRate : 48_000
        let output = session.currentRoute.outputs.first
        var isDac = false, fallback = "Built-in Speaker"
        if let port = output?.portType {
            switch port {
            case .usbAudio: isDac = true; fallback = "USB DAC"
            case .bluetoothA2DP, .bluetoothHFP, .bluetoothLE: fallback = "Bluetooth Audio"
            case .headphones, .lineOut: fallback = "Wired Headphones"
            case .airPlay: fallback = "AirPlay"
            case .HDMI, .carAudio: fallback = "External Output"
            default: break
            }
        }
        telemetry.sampleRateHz = resolvedRate
        let port = output?.portName ?? ""
        telemetry.outputRouteLabel = port.isEmpty ? fallback : port
        telemetry.isHardwareDac = isDac
        renderState.setSampleRate(Double(resolvedRate))
    }

    private func setupAudioEngineGraph() {
        let engine = AVAudioEngine()
        let outRate = engine.outputNode.outputFormat(forBus: 0).sampleRate
        let sessRate = AVAudioSession.sharedInstance().sampleRate
        let targetRate = outRate >= 8_000 ? outRate : (sessRate >= 8_000 ? sessRate : 48_000)
        renderState.setSampleRate(targetRate)
        guard let format = AVAudioFormat(standardFormatWithSampleRate: targetRate, channels: 2) else { audioEngine = engine; return }
        let state = renderState
        let node = AVAudioSourceNode(format: format) { _, _, frameCount, audioBufferList -> OSStatus in
            state.renderAudio(frameCount: Int(frameCount), sampleRate: targetRate, audioBufferList: audioBufferList)
            return noErr
        }
        engine.attach(node); engine.connect(node, to: engine.mainMixerNode, format: format)
        audioEngine = engine; sourceNode = node
    }

    private func ensureEngineStarted() {
        guard let engine = audioEngine else { return }
        if engine.isRunning { engineRunning = true; return }
        do { try engine.start(); engineRunning = true } catch { engineRunning = false }
    }

    private func prepareLocalFilePlayback(url: URL, track: SitaraTrack, autoPlay: Bool) {
        let accessed = url.startAccessingSecurityScopedResource()
        if accessed { activeSecurityScopedURL = url }
        let targetRate = Double(max(8_000, telemetry.sampleRateHz))
        do {
            let decoder = try LocalPcmDecoder(url: url, targetSampleRate: targetRate)
            activeDecodeSession = decoder
            durationSec = decoder.durationSec > 0 ? decoder.durationSec : max(0, track.durationSec)
            let gen = renderState.configureLocalPcm(totalTargetFrames: decoder.totalTargetFrames, durationSec: durationSec, sampleRate: targetRate)
            renderState.applySettings(settings)
            scheduleLocalChunkFill(decoder: decoder, targetSeekSec: nil, generation: gen)
            if autoPlay { play() } else { pause() }
        } catch {
            if accessed { url.stopAccessingSecurityScopedResource(); activeSecurityScopedURL = nil }
            loadStreamPlayer(url: url, autoPlay: autoPlay)
        }
    }

    private func scheduleLocalChunkFill(decoder: LocalPcmDecoder, targetSeekSec: Double?, generation: UInt64) {
        guard inFlightDecodeJobs == 0 || targetSeekSec != nil else { return }
        inFlightDecodeJobs += 1
        let state = renderState
        decodeQueue.async { [weak self] in
            defer { Task { @MainActor [weak self] in self?.inFlightDecodeJobs = max(0, (self?.inFlightDecodeJobs ?? 1) - 1) } }
            guard state.currentPcmGeneration() == generation else { return }
            if let seekSec = targetSeekSec { decoder.seek(toSeconds: seekSec) }
            var batch: [AudioRenderState.PcmChunk] = []; var reachedEOF = false
            for _ in 0..<4 {
                if state.currentPcmGeneration() != generation { break }
                if let chunk = decoder.readNextChunk(generation: generation) { batch.append(chunk) } else { reachedEOF = true; break }
            }
            state.appendPcmChunks(batch, generation: generation, reachedEOF: reachedEOF)
        }
    }

    private func releaseActiveLocalDecoder() {
        activeDecodeSession = nil; inFlightDecodeJobs = 0
        activeSecurityScopedURL?.stopAccessingSecurityScopedResource(); activeSecurityScopedURL = nil
    }

    private func loadStreamPlayer(url: URL, autoPlay: Bool) {
        renderState.configureIdle()
        let item = AVPlayerItem(url: url), player = AVPlayer(playerItem: item)
        player.automaticallyWaitsToMinimizeStalling = true; player.volume = effectiveOutputGain()
        activeStreamPlayer = player
        playerTimeObserver = player.addPeriodicTimeObserver(forInterval: CMTime(seconds: 1.0 / 15.0, preferredTimescale: 600), queue: .main) { [weak self] time in
            Task { @MainActor [weak self] in self?.handleStreamPlayerTick(time: time) }
        }
        playerEndObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in
            Task { @MainActor [weak self] in self?.handleStreamPlayerEnded() }
        }
        if autoPlay { play() } else { pause() }
    }

    private func handleStreamPlayerTick(time: CMTime) {
        guard let player = activeStreamPlayer else { return }
        if let item = player.currentItem {
            let dur = CMTimeGetSeconds(item.duration)
            if dur.isFinite, dur > 0, abs(dur - durationSec) > 0.25 { durationSec = dur }
        }
        let pos = CMTimeGetSeconds(time)
        if pos.isFinite, pos >= 0 { positionSec = pos }
        if isPlaying, let a = settings.loopASec, let b = settings.loopBSec, b > a, positionSec >= b { seek(to: a) }
    }

    private func handleStreamPlayerEnded() {
        guard !didEmitTrackEnded else { return }
        if let a = settings.loopASec, let b = settings.loopBSec, b > a { seek(to: a); play(); return }
        didEmitTrackEnded = true; isPlaying = false; onTrackEnded?()
    }

    private func tearDownStreamPlayer() {
        if let player = activeStreamPlayer { player.pause(); if let obs = playerTimeObserver { player.removeTimeObserver(obs) } }
        playerTimeObserver = nil
        if let endObs = playerEndObserver { NotificationCenter.default.removeObserver(endObs); playerEndObserver = nil }
        activeStreamPlayer = nil
    }

    private func tick() {
        updateSleepTimerState()
        if activeStreamPlayer != nil { updateStreamTelemetryPulse(); return }

        let now = Date(), dt = min(0.25, max(0.001, now.timeIntervalSince(lastFallbackTickDate ?? now)))
        lastFallbackTickDate = now
        if isPlaying {
            let nowNs = DispatchTime.now().uptimeNanoseconds, lastNs = renderState.lastRenderTimestampNanos()
            if !(engineRunning && lastNs > 0 && nowNs >= lastNs && (nowNs - lastNs) < 250_000_000) {
                renderState.processFallbackTick(dt: dt)
            }
        }

        let snap = renderState.readSnapshot()
        positionSec = snap.positionSec
        if let decoder = activeDecodeSession {
            if let req = snap.pendingSeekRequest, req.generation == snap.pcmGeneration {
                scheduleLocalChunkFill(decoder: decoder, targetSeekSec: req.sec, generation: req.generation)
            } else if snap.needsMoreChunks && !snap.pcmEndReachedByDecoder {
                scheduleLocalChunkFill(decoder: decoder, targetSeekSec: nil, generation: snap.pcmGeneration)
            }
        }
        telemetry.bands = snap.bands; telemetry.bassEnergy = snap.bass; telemetry.midEnergy = snap.mid
        telemetry.trebleEnergy = snap.treble; telemetry.rms = snap.rms; telemetry.lufs = snap.lufs
        telemetry.truePeakDb = snap.truePeakDb; telemetry.bpmEstimate = snap.bpm; telemetry.camelotKey = snap.camelotKey

        if snap.reachedEnd && !didEmitTrackEnded {
            didEmitTrackEnded = true; isPlaying = false; updateNowPlayingPlaybackPosition(); onTrackEnded?()
        } else if !isPlaying {
            decayIdleVisualizerIfNeeded()
        }
    }

    private func updateStreamTelemetryPulse() {
        guard isPlaying else { decayIdleVisualizerIfNeeded(); return }
        streamVisualizerPhase += 0.28
        let base: Float = settings.muted ? 0.02 : max(0.08, min(0.55, settings.volume * sleepGain * 0.45))
        let bands: [Float] = (0..<24).map { i in
            let ph = streamVisualizerPhase + Double(i) * 0.42
            return max(0.04, min(0.95, base * (0.45 + Float(0.5 + 0.5 * sin(ph) * cos(ph * 0.37)) * 0.9) * (1.0 - Float(i) * 0.022)))
        }
        telemetry.bands = bands; telemetry.bassEnergy = bands.prefix(7).reduce(0, +) / 7.0
        telemetry.midEnergy = bands.dropFirst(7).prefix(10).reduce(0, +) / 10.0; telemetry.trebleEnergy = bands.suffix(7).reduce(0, +) / 7.0
        telemetry.rms = base * 0.65; telemetry.lufs = settings.muted ? -70 : -16.5 + (settings.volume - 0.85) * 12.0
        telemetry.truePeakDb = settings.muted ? -96 : -1.2
    }

    private func decayIdleVisualizerIfNeeded() {
        guard telemetry.rms > 0.002 else { return }
        telemetry.bands = telemetry.bands.map { max(0, $0 * 0.62) }
        telemetry.bassEnergy *= 0.62; telemetry.midEnergy *= 0.62; telemetry.trebleEnergy *= 0.62; telemetry.rms *= 0.55
        if telemetry.rms <= 0.002 { telemetry.rms = 0; telemetry.lufs = -70; telemetry.truePeakDb = -96 }
    }

    private func updateSleepTimerState() {
        guard let deadline = sleepDeadline else { return }
        let rem = deadline.timeIntervalSinceNow
        if rem <= 0 {
            sleepDeadline = nil; sleepRemainingSec = nil; sleepGain = 1.0; renderState.setSleepGain(1.0)
            if isPlaying { pause() }; activeStreamPlayer?.volume = effectiveOutputGain(); return
        }
        sleepRemainingSec = Int(ceil(rem))
        sleepGain = rem <= 8.0 ? Float(max(0.0001, rem / 8.0)) : 1.0
        renderState.setSleepGain(sleepGain); activeStreamPlayer?.volume = effectiveOutputGain()
    }

    private func effectiveOutputGain() -> Float { settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain }

    private func registerRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()
        bindRemote(center.playCommand) { $0.play() }
        bindRemote(center.pauseCommand) { $0.pause() }
        bindRemote(center.togglePlayPauseCommand) { $0.togglePlayPause() }
        bindRemote(center.nextTrackCommand) { ($0.onRemoteNext ?? $0.onTrackEnded)?() }
        bindRemote(center.previousTrackCommand) {
            if $0.positionSec > 3.0 { $0.seek(to: 0) } else if let prev = $0.onRemotePrevious { prev() } else { $0.seek(to: 0) }
        }
        center.changePlaybackPositionCommand.isEnabled = true
        let seekToken = center.changePlaybackPositionCommand.addTarget { [weak self] event in
            guard let pos = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime else { return .commandFailed }
            Task { @MainActor [weak self] in self?.seek(to: pos) }
            return .success
        }
        remoteCommandTargets.append((center.changePlaybackPositionCommand, seekToken))
    }

    private func bindRemote(_ command: MPRemoteCommand, _ action: @escaping @MainActor (SitaraAudioEngine) -> Void) {
        command.isEnabled = true
        let token = command.addTarget { [weak self] _ in
            Task { @MainActor [weak self] in if let self { action(self) } }
            return .success
        }
        remoteCommandTargets.append((command, token))
    }

    private func updateNowPlayingPlaybackPosition() {
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = positionSec
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? Double(settings.speed) : 0.0
        if durationSec > 0 { info[MPMediaItemPropertyPlaybackDuration] = durationSec }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}

// MARK: - Lock-Protected Zero-Alloc Audio Render State

private final class AudioRenderState: @unchecked Sendable {
    struct PcmChunk { let startFrame: Int64; let frameCount: Int; let buffer: AVAudioPCMBuffer; let generation: UInt64 }
    struct TelemetrySnapshot {
        let positionSec: Double; let reachedEnd: Bool; let bands: [Float]
        let bass, mid, treble, rms, lufs, truePeakDb, bpm: Float; let camelotKey: String
        let needsMoreChunks, pcmEndReachedByDecoder: Bool; let pcmGeneration: UInt64
        let pendingSeekRequest: (sec: Double, generation: UInt64)?
    }
    private enum SourceMode { case none, synth(SynthConfig), pcmFile }

    private static let scratchFrames = 8_192
    private let lock = OSAllocatedUnfairLock()
    private let dsp = SitaraStudioDspBridge()
    private let analyzer = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
    private var settings = AudioEngineSettings()
    private var sleepGain: Float = 1.0, latestBass: Float = 0, latestMid: Float = 0, latestTreble: Float = 0
    private var latestRms: Float = 0, latestLufs: Float = -70, latestTruePeakDb: Float = -96, latestBpm: Float = 0
    private var isPlaying = false, reachedEnd = false, pcmEndReachedByDecoder = false
    private var sampleRateHz: Double = 48_000, positionSec: Double = 0, durationSec: Double = 0, pcmFrameCursor: Double = 0
    private var lastRenderUptimeNs: UInt64 = 0, pcmGeneration: UInt64 = 1
    private var pcmTotalTargetFrames: Int64 = 0
    private var mode: SourceMode = .none
    private var synthState = SynthVoiceState()
    private var pcmChunks: [PcmChunk] = []
    private var pendingSeekRequest: (sec: Double, generation: UInt64)?
    private var interleavedScratch = [Float](repeating: 0, count: scratchFrames * 2)
    private var latestBands = [Float](repeating: 0, count: 24)
    private var camelotBytes = [UInt8](repeating: 0, count: 16)
    private var camelotLen: Int = 0

    func setSampleRate(_ rate: Double) { lock.withLock { sampleRateHz = max(8_000, rate) } }
    func setPlaying(_ playing: Bool) { lock.withLock { isPlaying = playing } }
    func setSleepGain(_ gain: Float) { lock.withLock { sleepGain = max(0, min(1, gain)) } }
    func currentPcmGeneration() -> UInt64 { lock.withLock { pcmGeneration } }
    func lastRenderTimestampNanos() -> UInt64 { lock.withLock { lastRenderUptimeNs } }

    func applySettings(_ newSettings: AudioEngineSettings) {
        lock.withLock {
            var n = newSettings
            if n.bandsDb.count != 10 { n.bandsDb = (0..<10).map { $0 < n.bandsDb.count ? n.bandsDb[$0] : 0 } }
            settings = n
        }
    }

    func configureIdle() {
        lock.withLock {
            mode = .none; isPlaying = false; positionSec = 0; durationSec = 0; reachedEnd = false
            pcmChunks.removeAll(); pendingSeekRequest = nil; dsp.reset(); analyzer.reset()
        }
    }

    func configureSynth(config: SynthConfig, durationSec: Double) {
        lock.withLock {
            mode = .synth(config); self.durationSec = max(1, durationSec); positionSec = 0; reachedEnd = false
            pcmChunks.removeAll(); pendingSeekRequest = nil; synthState = SynthVoiceState()
            dsp.reset(); analyzer.reset(); resetTelemetryLocked()
        }
    }

    func configureLocalPcm(totalTargetFrames: Int64, durationSec: Double, sampleRate: Double) -> UInt64 {
        lock.withLock {
            mode = .pcmFile; sampleRateHz = max(8_000, sampleRate); self.durationSec = max(0, durationSec)
            positionSec = 0; reachedEnd = false; pcmFrameCursor = 0; pcmTotalTargetFrames = max(0, totalTargetFrames)
            pcmGeneration &+= 1; pcmChunks.removeAll(); pcmEndReachedByDecoder = false; pendingSeekRequest = nil
            dsp.reset(); analyzer.reset(); resetTelemetryLocked()
            return pcmGeneration
        }
    }

    func beginSeek(to seconds: Double) -> UInt64 {
        lock.withLock {
            positionSec = durationSec > 0 ? max(0, min(durationSec, seconds)) : max(0, seconds)
            reachedEnd = false
            if case .pcmFile = mode { syncPcmCursorToPositionLocked(sampleRate: sampleRateHz) }
            return pcmGeneration
        }
    }

    func appendPcmChunks(_ chunks: [PcmChunk], generation: UInt64, reachedEOF: Bool) {
        lock.withLock {
            guard generation == pcmGeneration else { return }
            if pendingSeekRequest?.generation == generation { pendingSeekRequest = nil }
            pcmChunks.append(contentsOf: chunks)
            if reachedEOF { pcmEndReachedByDecoder = true }
        }
    }

    func readSnapshot() -> TelemetrySnapshot {
        lock.withLock {
            if case .pcmFile = mode { pruneConsumedChunksLocked(sampleRate: sampleRateHz) }
            let buffered = pcmChunks.last.map { max(0, ($0.startFrame + Int64($0.frameCount)) - Int64(pcmFrameCursor)) } ?? 0
            var needsMore = false
            if case .pcmFile = mode { needsMore = !pcmEndReachedByDecoder && buffered < Int64(sampleRateHz * 2.0) }
            let camelot = camelotLen > 0 ? String(decoding: camelotBytes[..<min(camelotLen, camelotBytes.count)], as: UTF8.self) : ""
            return TelemetrySnapshot(
                positionSec: positionSec, reachedEnd: reachedEnd, bands: latestBands, bass: latestBass,
                mid: latestMid, treble: latestTreble, rms: latestRms, lufs: latestLufs, truePeakDb: latestTruePeakDb,
                bpm: latestBpm, camelotKey: camelot, needsMoreChunks: needsMore, pcmEndReachedByDecoder: pcmEndReachedByDecoder,
                pcmGeneration: pcmGeneration, pendingSeekRequest: pendingSeekRequest
            )
        }
    }

    func renderAudio(frameCount: Int, sampleRate: Double, audioBufferList: UnsafeMutablePointer<AudioBufferList>) {
        let abl = UnsafeMutableAudioBufferListPointer(audioBufferList)
        guard frameCount > 0 else { return }
        lock.withLock {
            lastRenderUptimeNs = DispatchTime.now().uptimeNanoseconds; sampleRateHz = max(8_000, sampleRate)
            let gain = settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain
            var offset = 0
            while offset < frameCount {
                let slice = min(frameCount - offset, Self.scratchFrames)
                if isPlaying, synthesizeAndProcessFramesLocked(frameCount: slice, sampleRate: sampleRateHz) {
                    writeInterleavedScratch(to: abl, frameOffset: offset, frameCount: slice, gain: gain)
                } else {
                    zeroOutputBuffers(abl, frameOffset: offset, frameCount: slice)
                }
                offset += slice
            }
        }
    }

    func processFallbackTick(dt: Double) {
        lock.withLock {
            guard isPlaying else { return }
            _ = synthesizeAndProcessFramesLocked(frameCount: max(256, min(4_096, Int((dt * sampleRateHz).rounded()))), sampleRate: sampleRateHz)
        }
    }

    private func resetTelemetryLocked() {
        for i in 0..<24 { latestBands[i] = 0 }
        camelotLen = 0; latestBass = 0; latestMid = 0; latestTreble = 0
        latestRms = 0; latestLufs = -70; latestTruePeakDb = -96; latestBpm = 0
    }

    private func synthesizeAndProcessFramesLocked(frameCount: Int, sampleRate: Double) -> Bool {
        let needed = min(frameCount, Self.scratchFrames) * 2
        switch mode {
        case .none: return false
        case .synth(let cfg): renderSynthLocked(config: cfg, frameCount: needed / 2, sampleRate: sampleRate)
        case .pcmFile: renderLocalPcmLocked(frameCount: needed / 2, sampleRate: sampleRate)
        }
        let srU32 = UInt32(max(8_000, min(384_000, Int(sampleRate.rounded()))))
        interleavedScratch.withUnsafeMutableBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return }
            if !settings.pureBypass {
                dsp.process(interleavedStereo: ptr, sampleCount: needed, sampleRate: srU32,
                            bandsDb: settings.bandsDb, preampDb: settings.preampDb,
                            spatialWidth: settings.spatialWidth, bassWarmth: settings.bassWarmth,
                            vocalCut: settings.vocalCut, crossfeedStrength: settings.crossfeedStrength,
                            eqEnabled: settings.eqEnabled)
            }
            if analyzer.feed(interleavedFloatSamples: ptr, count: needed, channels: 2, sampleRate: srU32) {
                latestBands.withUnsafeMutableBufferPointer { if let p = $0.baseAddress { _ = analyzer.copyBands(into: p, capacity: 24) } }
                camelotBytes.withUnsafeMutableBufferPointer { if let p = $0.baseAddress { camelotLen = analyzer.copyCamelotKey(into: p, capacity: 16) } }
                let m = analyzer.metrics()
                latestBass = m.bass; latestMid = m.mid; latestTreble = m.treble; latestRms = m.rms
                latestLufs = m.lufs; latestTruePeakDb = analyzer.truePeakDb(); latestBpm = analyzer.bpm()
            }
        }
        return true
    }

    private func renderSynthLocked(config: SynthConfig, frameCount: Int, sampleRate: Double) {
        let speed = Double(max(0.25, min(3.0, settings.speed))), invSr = 1.0 / sampleRate
        let stepDur = (60.0 / (config.bpm * speed)) * 0.5, twoPi = 2.0 * Double.pi
        for f in 0..<frameCount {
            let stepIdx = Int(floor(synthState.musicElapsedSec / max(0.05, stepDur)))
            if stepIdx != synthState.currentStepIdx {
                synthState.currentStepIdx = stepIdx; synthState.stepElapsedSec = 0
                if stepIdx % 8 == 0 { synthState.chordChangeSec = 0 }
            }
            let chord = config.chordsHz[(stepIdx / 8) % config.chordsHz.count]
            let arpFreq = config.scaleHz[abs(config.arpPattern[stepIdx % config.arpPattern.count]) % config.scaleHz.count]
            var left = 0.0, right = 0.0
            let padEnv = smoothAttackDecay(elapsed: synthState.chordChangeSec, attack: 0.12, decay: max(0.5, stepDur * 7.6))
            for v in 0..<min(4, chord.count) {
                synthState.chordPhases[v] = advancePhase(synthState.chordPhases[v], inc: chord[v] * invSr)
                let osc = sampleWaveform(phase: synthState.chordPhases[v], kind: v % 2 == 0 ? .sine : config.wave)
                let pan = 0.35 + Double(v) * 0.10
                left += osc * padEnv * 0.08 * (1.0 - pan * 0.35); right += osc * padEnv * 0.08 * (0.65 + pan * 0.35)
            }
            if stepIdx % 2 == 0 {
                let bEnv = smoothAttackDecay(elapsed: synthState.stepElapsedSec, attack: 0.018, decay: stepDur * 1.9)
                synthState.bassPhase = advancePhase(synthState.bassPhase, inc: (chord[0] * 0.5) * invSr)
                let bass = sin(twoPi * synthState.bassPhase) * bEnv * 0.17
                left += bass; right += bass
            }
            let arpEnv = smoothAttackDecay(elapsed: synthState.stepElapsedSec, attack: 0.012, decay: stepDur * 0.92)
            synthState.arpPhase = advancePhase(synthState.arpPhase, inc: arpFreq * invSr)
            let arp = sampleWaveform(phase: synthState.arpPhase, kind: config.wave) * arpEnv * 0.11
            let pan = (stepIdx % 2 == 0) ? 0.42 : 0.58
            left += arp * (1.0 - pan * 0.3); right += arp * (0.7 + pan * 0.3)
            if stepIdx % 2 == 1, synthState.stepElapsedSec < 0.036 {
                let env = 1.0 - (synthState.stepElapsedSec / 0.036)
                synthState.hatPhase = advancePhase(synthState.hatPhase, inc: 4_200.0 * invSr)
                let hat = sin(twoPi * synthState.hatPhase) * env * env * 0.025
                left += hat * 0.85; right += hat * 1.15
            }
            interleavedScratch[f * 2] = Float(max(-0.92, min(0.92, left)))
            interleavedScratch[f * 2 + 1] = Float(max(-0.92, min(0.92, right)))
            synthState.stepElapsedSec += invSr; synthState.chordChangeSec += invSr
            synthState.musicElapsedSec += invSr; positionSec += invSr * speed
            if advanceLoopOrEndLocked(isPcm: false, sampleRate: sampleRate) {
                zeroScratchTailLocked(fromFrame: f + 1, toFrame: frameCount); break
            }
        }
    }

    private func renderLocalPcmLocked(frameCount: Int, sampleRate: Double) {
        let speed = Double(max(0.25, min(3.0, settings.speed)))
        for f in 0..<frameCount {
            let cur = Int64(floor(pcmFrameCursor)), frac = Float(pcmFrameCursor - Double(cur))
            if let pair = samplePcmChunksLocked(frameIndex: cur, frac: frac) {
                interleavedScratch[f * 2] = pair.0; interleavedScratch[f * 2 + 1] = pair.1
                pcmFrameCursor += speed; positionSec = pcmFrameCursor / sampleRate
                if advanceLoopOrEndLocked(isPcm: true, sampleRate: sampleRate) {
                    zeroScratchTailLocked(fromFrame: f + 1, toFrame: frameCount); break
                }
            } else {
                zeroScratchTailLocked(fromFrame: f, toFrame: frameCount)
                if pcmEndReachedByDecoder {
                    if let a = settings.loopASec, let b = settings.loopBSec, b > a {
                        positionSec = max(0, a); syncPcmCursorToPositionLocked(sampleRate: sampleRate)
                    } else { reachedEnd = true; isPlaying = false }
                }
                break
            }
        }
    }

    private func advanceLoopOrEndLocked(isPcm: Bool, sampleRate: Double) -> Bool {
        if let a = settings.loopASec, let b = settings.loopBSec, b > a, positionSec >= b {
            positionSec = max(0, a)
            if isPcm { syncPcmCursorToPositionLocked(sampleRate: sampleRate) }
            return false
        }
        if durationSec > 0, positionSec >= durationSec {
            positionSec = durationSec; reachedEnd = true; isPlaying = false; return true
        }
        return false
    }

    private func syncPcmCursorToPositionLocked(sampleRate: Double) {
        let target = positionSec * sampleRate
        pcmFrameCursor = target
        let covered = pcmChunks.contains { target >= Double($0.startFrame) && target < Double($0.startFrame + Int64($0.frameCount)) }
        if !covered {
            pcmGeneration &+= 1; pcmChunks.removeAll(keepingCapacity: true)
            pcmEndReachedByDecoder = false; pendingSeekRequest = (positionSec, pcmGeneration)
        }
    }

    private func samplePcmChunksLocked(frameIndex: Int64, frac: Float) -> (Float, Float)? {
        for idx in pcmChunks.indices {
            let c = pcmChunks[idx], local = Int(frameIndex - c.startFrame)
            guard (0..<c.frameCount).contains(local), let ch = c.buffer.floatChannelData else { continue }
            let lPtr = ch[0], rPtr = c.buffer.format.channelCount > 1 ? ch[1] : ch[0]
            let l0 = lPtr[local], r0 = rPtr[local]
            if frac < 0.0001 { return (l0, r0) }
            var l1 = l0, r1 = r0
            if local + 1 < c.frameCount { l1 = lPtr[local + 1]; r1 = rPtr[local + 1] }
            else if idx + 1 < pcmChunks.count, pcmChunks[idx + 1].startFrame == c.startFrame + Int64(c.frameCount),
                    pcmChunks[idx + 1].frameCount > 0, let nCh = pcmChunks[idx + 1].buffer.floatChannelData {
                l1 = nCh[0][0]; r1 = (pcmChunks[idx + 1].buffer.format.channelCount > 1 ? nCh[1] : nCh[0])[0]
            }
            return (l0 + (l1 - l0) * frac, r0 + (r1 - r0) * frac)
        }
        return nil
    }

    private func pruneConsumedChunksLocked(sampleRate: Double) {
        let base = settings.loopBSec != nil ? min(Int64(pcmFrameCursor), Int64(max(0, settings.loopASec ?? 0) * sampleRate)) : Int64(pcmFrameCursor)
        let retain = base - 16_384
        while let first = pcmChunks.first, (first.startFrame + Int64(first.frameCount)) < retain { pcmChunks.removeFirst() }
    }

    private func zeroScratchTailLocked(fromFrame: Int, toFrame: Int) {
        guard fromFrame < toFrame else { return }
        for i in (fromFrame * 2)..<(toFrame * 2) { interleavedScratch[i] = 0 }
    }

    private func writeInterleavedScratch(to abl: UnsafeMutableAudioBufferListPointer, frameOffset: Int, frameCount: Int, gain: Float) {
        if abl.count >= 2, let lDst = abl[0].mData?.assumingMemoryBound(to: Float.self), let rDst = abl[1].mData?.assumingMemoryBound(to: Float.self) {
            for f in 0..<frameCount { lDst[frameOffset + f] = interleavedScratch[f * 2] * gain; rDst[frameOffset + f] = interleavedScratch[f * 2 + 1] * gain }
        } else if abl.count == 1, let dst = abl[0].mData?.assumingMemoryBound(to: Float.self) {
            if abl[0].mNumberChannels >= 2 {
                let base = frameOffset * 2
                for i in 0..<(frameCount * 2) { dst[base + i] = interleavedScratch[i] * gain }
            } else {
                for f in 0..<frameCount { dst[frameOffset + f] = 0.5 * (interleavedScratch[f * 2] + interleavedScratch[f * 2 + 1]) * gain }
            }
        }
    }

    private func zeroOutputBuffers(_ abl: UnsafeMutableAudioBufferListPointer, frameOffset: Int, frameCount: Int) {
        for i in 0..<abl.count {
            guard let ptr = abl[i].mData?.assumingMemoryBound(to: Float.self) else { continue }
            let ch = max(1, Int(abl[i].mNumberChannels))
            ptr.advanced(by: frameOffset * ch).initialize(repeating: 0, count: frameCount * ch)
        }
    }

    private func advancePhase(_ phase: Double, inc: Double) -> Double {
        let next = phase + inc; return next >= 1.0 ? next - floor(next) : next
    }

    private func smoothAttackDecay(elapsed: Double, attack: Double, decay: Double) -> Double {
        if elapsed < 0 { return 0 }
        if elapsed < attack { return elapsed / max(0.001, attack) }
        let dec = (elapsed - attack) / max(0.02, decay)
        return dec >= 1.0 ? 0.0 : exp(-3.4 * dec) * (1.0 - dec)
    }

    private func sampleWaveform(phase: Double, kind: SynthWaveform) -> Double {
        let twoPi = 2.0 * Double.pi
        switch kind {
        case .sine: return sin(twoPi * phase)
        case .triangle: return (phase < 0.5 ? (4.0 * phase - 1.0) : (3.0 - 4.0 * phase)) * 0.85 + 0.15 * sin(twoPi * phase)
        case .sawtooth: return tanh((2.0 * phase - 1.0) * 1.4) * 0.65
        case .square: return (phase < 0.5 ? 1.0 : -1.0) * 0.35 + 0.65 * sin(twoPi * phase)
        }
    }
}

private enum SynthWaveform {
    case sine, triangle, sawtooth, square
    init(_ raw: String) {
        switch raw.lowercased() {
        case "triangle": self = .triangle
        case "sawtooth", "saw": self = .sawtooth
        case "square": self = .square
        default: self = .sine
        }
    }
}

private struct SynthConfig {
    let bpm: Double; let wave: SynthWaveform; let scaleHz: [Double]; let chordsHz: [[Double]]; let arpPattern: [Int]
    init(track: SitaraTrack) {
        bpm = max(50, min(220, track.bpm > 0 ? track.bpm : 112))
        wave = SynthWaveform(track.waveKind)
        let s = track.scaleHz.filter { $0.isFinite && $0 > 20 }
        scaleHz = s.isEmpty ? [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33] : s
        let c = track.chordsHz.map { $0.filter { $0.isFinite && $0 > 20 } }.filter { !$0.isEmpty }
        chordsHz = c.isEmpty ? [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63]] : c
        arpPattern = track.arpPattern.isEmpty ? [0, 2, 4, 6] : track.arpPattern
    }
}

private struct SynthVoiceState {
    var musicElapsedSec: Double = 0, stepElapsedSec: Double = 0, chordChangeSec: Double = 0
    var currentStepIdx: Int = -1
    var chordPhases: [Double] = [0, 0, 0, 0]
    var bassPhase: Double = 0, arpPhase: Double = 0, hatPhase: Double = 0
}

private final class LocalPcmDecoder: @unchecked Sendable {
    private let audioFile: AVAudioFile; private let converter: AVAudioConverter
    private let sourceFormat, targetFormat: AVAudioFormat
    private var nextTargetStartFrame: Int64 = 0
    let durationSec: Double; let totalTargetFrames: Int64

    init(url: URL, targetSampleRate: Double) throws {
        let file = try AVAudioFile(forReading: url), src = file.processingFormat
        guard let dst = AVAudioFormat(standardFormatWithSampleRate: targetSampleRate, channels: 2),
              let conv = AVAudioConverter(from: src, to: dst) else {
            throw NSError(domain: "app.sitara.ios.audio", code: -1, userInfo: [NSLocalizedDescriptionKey: "AVAudioConverter init failed."])
        }
        audioFile = file; sourceFormat = src; targetFormat = dst; converter = conv
        let sec = Double(file.length) / max(1.0, src.sampleRate)
        durationSec = sec.isFinite && sec > 0 ? sec : 0
        totalTargetFrames = Int64((durationSec * targetSampleRate).rounded())
    }

    func seek(toSeconds seconds: Double) {
        let clamped = max(0, min(durationSec, seconds))
        audioFile.framePosition = max(0, min(audioFile.length, AVAudioFramePosition((clamped * max(1.0, sourceFormat.sampleRate)).rounded())))
        converter.reset()
        nextTargetStartFrame = Int64((clamped * targetFormat.sampleRate).rounded())
    }

    func readNextChunk(generation: UInt64) -> AudioRenderState.PcmChunk? {
        guard let outBuf = AVAudioPCMBuffer(pcmFormat: targetFormat, frameCapacity: 32_768),
              let readBuf = AVAudioPCMBuffer(pcmFormat: sourceFormat, frameCapacity: 8_192) else { return nil }
        var reachedEOF = false, convError: NSError?
        let file = audioFile
        let status = converter.convert(to: outBuf, error: &convError) { inNumPackets, outStatus in
            if reachedEOF { outStatus.pointee = .endOfStream; return nil }
            readBuf.frameLength = 0
            guard (try? file.read(into: readBuf, frameCount: min(inNumPackets, readBuf.frameCapacity))) != nil,
                  readBuf.frameLength > 0 else { reachedEOF = true; outStatus.pointee = .endOfStream; return nil }
            outStatus.pointee = .haveData
            return readBuf
        }
        guard status != .error, convError == nil, outBuf.frameLength > 0 else { return nil }
        let frames = Int(outBuf.frameLength), start = nextTargetStartFrame
        nextTargetStartFrame += Int64(frames)
        return AudioRenderState.PcmChunk(startFrame: start, frameCount: frames, buffer: outBuf, generation: generation)
    }
}
