import AVFoundation
import MediaPlayer
import Observation
import os
import UIKit

/// Snapshot of DSP, transport speed, gain, and A-B loop parameters pushed to the audio engine.
struct AudioEngineSettings: Sendable, Equatable {
    var eqEnabled: Bool = true
    var bandsDb: [Float] = Array(repeating: 0, count: 10)
    var preampDb: Float = 0
    var spatialWidth: Float = 0
    var bassWarmth: Float = 0
    var vocalCut: Float = 0
    var crossfeedStrength: Float = 0
    var pureBypass: Bool = false
    var speed: Float = 1.0
    var volume: Float = 0.85
    var muted: Bool = false
    var loopASec: Double? = nil
    var loopBSec: Double? = nil

    init(
        eqEnabled: Bool = true,
        bandsDb: [Float] = Array(repeating: 0, count: 10),
        preampDb: Float = 0,
        spatialWidth: Float = 0,
        bassWarmth: Float = 0,
        vocalCut: Float = 0,
        crossfeedStrength: Float = 0,
        pureBypass: Bool = false,
        speed: Float = 1.0,
        volume: Float = 0.85,
        muted: Bool = false,
        loopASec: Double? = nil,
        loopBSec: Double? = nil
    ) {
        self.eqEnabled = eqEnabled
        self.bandsDb = bandsDb
        self.preampDb = preampDb
        self.spatialWidth = spatialWidth
        self.bassWarmth = bassWarmth
        self.vocalCut = vocalCut
        self.crossfeedStrength = crossfeedStrength
        self.pureBypass = pureBypass
        self.speed = speed
        self.volume = volume
        self.muted = muted
        self.loopASec = loopASec
        self.loopBSec = loopBSec
    }
}

/// Real-time 24-band FFT spectrum, loudness, harmonic key, and output route telemetry.
struct LiveAudioTelemetry: Sendable, Equatable {
    var bands: [Float] = Array(repeating: 0, count: 24)
    var bassEnergy: Float = 0
    var midEnergy: Float = 0
    var trebleEnergy: Float = 0
    var rms: Float = 0
    var lufs: Float = -70
    var truePeakDb: Float = -96
    var bpmEstimate: Float = 0
    var camelotKey: String = ""
    var sampleRateHz: Int = 48_000
    var outputRouteLabel: String = "Built-in Speaker"
    var isHardwareDac: Bool = false

    init(
        bands: [Float] = Array(repeating: 0, count: 24),
        bassEnergy: Float = 0,
        midEnergy: Float = 0,
        trebleEnergy: Float = 0,
        rms: Float = 0,
        lufs: Float = -70,
        truePeakDb: Float = -96,
        bpmEstimate: Float = 0,
        camelotKey: String = "",
        sampleRateHz: Int = 48_000,
        outputRouteLabel: String = "Built-in Speaker",
        isHardwareDac: Bool = false
    ) {
        self.bands = bands
        self.bassEnergy = bassEnergy
        self.midEnergy = midEnergy
        self.trebleEnergy = trebleEnergy
        self.rms = rms
        self.lufs = lufs
        self.truePeakDb = truePeakDb
        self.bpmEstimate = bpmEstimate
        self.camelotKey = camelotKey
        self.sampleRateHz = sampleRateHz
        self.outputRouteLabel = outputRouteLabel
        self.isHardwareDac = isHardwareDac
    }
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
        configureAudioSession()
        setupAudioEngineGraph()
        registerRemoteCommands()
        observeAudioRouteChanges()
        startTelemetryTimer()
    }

    deinit {
        playbackTimer?.invalidate()
        if let routeObserver {
            NotificationCenter.default.removeObserver(routeObserver)
        }
        if let playerEndObserver {
            NotificationCenter.default.removeObserver(playerEndObserver)
        }
        for entry in remoteCommandTargets {
            entry.command.removeTarget(entry.token)
        }
        audioEngine?.stop()
        renderState.setPlaying(false)
    }

    // MARK: - Public Transport & DSP Controls

    func loadTrack(_ track: SitaraTrack, resolvedStreamURL: URL? = nil, autoPlay: Bool) {
        currentTrack = track
        currentTrackLiked = false
        didEmitTrackEnded = false
        positionSec = 0
        lastFallbackTickDate = Date()

        tearDownStreamPlayer()
        releaseActiveLocalDecoder()

        let trackDuration = max(0, track.durationSec)
        durationSec = trackDuration

        if let streamURL = resolvedStreamURL, !streamURL.isFileURL {
            loadStreamPlayer(url: streamURL, track: track, autoPlay: autoPlay)
            updateNowPlayingMetadata(track: track, liked: false)
            return
        }

        if let localURL = (resolvedStreamURL?.isFileURL == true ? resolvedStreamURL : nil) ?? track.localFileURL {
            if prepareLocalFilePlayback(url: localURL, track: track, autoPlay: autoPlay) {
                updateNowPlayingMetadata(track: track, liked: false)
                return
            }
        }

        // Default to real-time stereo harmonic synth rendered through Rust DSP + FFT analyzer.
        let synthDuration = trackDuration > 0 ? trackDuration : 214.0
        durationSec = synthDuration
        let synthConfig = SynthConfig(track: track)
        renderState.configureSynth(config: synthConfig, durationSec: synthDuration)
        renderState.applySettings(settings)

        if autoPlay {
            play()
        } else {
            pause()
        }
        updateNowPlayingMetadata(track: track, liked: false)
    }

    func play() {
        guard let track = currentTrack else { return }

        if didEmitTrackEnded || (durationSec > 0 && positionSec >= durationSec - 0.05) {
            seek(to: 0)
        }
        didEmitTrackEnded = false
        lastFallbackTickDate = Date()

        if let player = activeStreamPlayer {
            isPlaying = true
            player.volume = effectiveOutputGain()
            player.playImmediately(atRate: max(0.25, settings.speed))
        } else {
            ensureAudioSessionActive()
            ensureEngineStarted()
            renderState.setPlaying(true)
            isPlaying = true
        }

        updateNowPlayingMetadata(track: track, liked: currentTrackLiked)
    }

    func pause() {
        if let player = activeStreamPlayer {
            player.pause()
        }
        renderState.setPlaying(false)
        isPlaying = false
        lastFallbackTickDate = Date()
        updateNowPlayingPlaybackPosition()
    }

    func togglePlayPause() {
        if isPlaying {
            pause()
        } else {
            play()
        }
    }

    func seek(to seconds: Double) {
        let clamped: Double
        if durationSec > 0 {
            clamped = max(0, min(durationSec, seconds))
        } else {
            clamped = max(0, seconds)
        }
        positionSec = clamped
        didEmitTrackEnded = false
        lastFallbackTickDate = Date()

        if let player = activeStreamPlayer {
            let target = CMTime(seconds: clamped, preferredTimescale: 600)
            player.seek(to: target, toleranceBefore: .zero, toleranceAfter: .zero)
        } else if let decoder = activeDecodeSession {
            let generation = renderState.beginSeek(to: clamped)
            scheduleLocalChunkFill(decoder: decoder, targetSeekSec: clamped, generation: generation)
        } else {
            _ = renderState.beginSeek(to: clamped)
        }

        updateNowPlayingPlaybackPosition()
    }

    func applySettings(_ settings: AudioEngineSettings) {
        self.settings = settings
        renderState.applySettings(settings)

        if let player = activeStreamPlayer {
            player.volume = effectiveOutputGain()
            if isPlaying {
                player.rate = max(0.25, settings.speed)
            }
        }
        updateNowPlayingPlaybackPosition()
    }

    func setSleepTimer(seconds: TimeInterval?) {
        guard let seconds, seconds > 0 else {
            sleepDeadline = nil
            sleepRemainingSec = nil
            sleepGain = 1.0
            renderState.setSleepGain(1.0)
            activeStreamPlayer?.volume = effectiveOutputGain()
            return
        }

        sleepDeadline = Date().addingTimeInterval(seconds)
        sleepRemainingSec = Int(ceil(seconds))
        sleepGain = 1.0
        renderState.setSleepGain(1.0)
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

        if let asset = track.coverAsset,
           !asset.isEmpty,
           let image = UIImage(named: asset),
           let pngData = image.pngData() {
            let boundsSize = image.size
            info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: boundsSize) { _ in
                UIImage(data: pngData) ?? UIImage()
            }
        }

        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
        MPRemoteCommandCenter.shared().likeCommand.isActive = liked
    }

    // MARK: - AVAudioSession & Audio Route

    private func configureAudioSession() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playback, mode: .default, options: [])
            try session.setActive(true)
        } catch {
            // Headless CI simulators may lack an audio device; keep engine operational.
        }
        refreshAudioRouteTelemetry()
    }

    private func ensureAudioSessionActive() {
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setActive(true)
        } catch {
            // Safe no-op on headless runners.
        }
    }

    private func refreshAudioRouteTelemetry() {
        let session = AVAudioSession.sharedInstance()
        let hwRate = Int(session.sampleRate.rounded())
        let resolvedRate = hwRate >= 8_000 ? hwRate : 48_000

        let output = session.currentRoute.outputs.first
        let label: String
        let isDac: Bool

        if let output {
            switch output.portType {
            case .usbAudio:
                isDac = true
                label = output.portName.isEmpty ? "USB DAC" : output.portName
            case .bluetoothA2DP, .bluetoothHFP, .bluetoothLE:
                isDac = false
                label = output.portName.isEmpty ? "Bluetooth Audio" : output.portName
            case .headphones, .lineOut:
                isDac = false
                label = output.portName.isEmpty ? "Wired Headphones" : output.portName
            case .airPlay:
                isDac = false
                label = output.portName.isEmpty ? "AirPlay" : output.portName
            case .HDMI, .carAudio:
                isDac = false
                label = output.portName.isEmpty ? "External Output" : output.portName
            default:
                isDac = false
                label = output.portName.isEmpty ? "Built-in Speaker" : output.portName
            }
        } else {
            isDac = false
            label = "Built-in Speaker"
        }

        telemetry.sampleRateHz = resolvedRate
        telemetry.outputRouteLabel = label
        telemetry.isHardwareDac = isDac
        renderState.setSampleRate(Double(resolvedRate))
    }

    private func observeAudioRouteChanges() {
        routeObserver = NotificationCenter.default.addObserver(
            forName: AVAudioSession.routeChangeNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.refreshAudioRouteTelemetry()
            }
        }
    }

    // MARK: - AVAudioEngine Setup

    private func setupAudioEngineGraph() {
        let engine = AVAudioEngine()
        let sessionRate = AVAudioSession.sharedInstance().sampleRate
        let outputRate = engine.outputNode.outputFormat(forBus: 0).sampleRate
        let targetRate = outputRate >= 8_000 ? outputRate : (sessionRate >= 8_000 ? sessionRate : 48_000)
        renderState.setSampleRate(targetRate)

        guard let format = AVAudioFormat(standardFormatWithSampleRate: targetRate, channels: 2) else {
            audioEngine = engine
            return
        }

        let state = renderState
        let node = AVAudioSourceNode(format: format) { _, _, frameCount, audioBufferList -> OSStatus in
            state.renderAudio(
                frameCount: Int(frameCount),
                sampleRate: targetRate,
                audioBufferList: audioBufferList
            )
            return noErr
        }

        engine.attach(node)
        engine.connect(node, to: engine.mainMixerNode, format: format)

        audioEngine = engine
        sourceNode = node
    }

    private func ensureEngineStarted() {
        guard let engine = audioEngine else { return }
        if engine.isRunning {
            engineRunning = true
            return
        }
        do {
            try engine.start()
            engineRunning = true
        } catch {
            engineRunning = false
        }
    }

    // MARK: - Local File Decoding (AVAudioFile -> Chunked AVAudioPCMBuffer)

    private func prepareLocalFilePlayback(url: URL, track: SitaraTrack, autoPlay: Bool) -> Bool {
        let accessed = url.startAccessingSecurityScopedResource()
        if accessed {
            activeSecurityScopedURL = url
        }

        let targetRate = Double(max(8_000, telemetry.sampleRateHz))
        do {
            let decoder = try LocalPcmDecoder(url: url, targetSampleRate: targetRate)
            activeDecodeSession = decoder
            let resolvedDuration = decoder.durationSec > 0 ? decoder.durationSec : max(0, track.durationSec)
            durationSec = resolvedDuration

            let generation = renderState.configureLocalPcm(
                totalTargetFrames: decoder.totalTargetFrames,
                durationSec: resolvedDuration,
                sampleRate: targetRate
            )
            renderState.applySettings(settings)

            scheduleLocalChunkFill(decoder: decoder, targetSeekSec: nil, generation: generation)

            if autoPlay {
                play()
            } else {
                pause()
            }
            return true
        } catch {
            if accessed {
                url.stopAccessingSecurityScopedResource()
                activeSecurityScopedURL = nil
            }
            // Fall back to AVPlayer if AVAudioFile cannot open this container directly.
            loadStreamPlayer(url: url, track: track, autoPlay: autoPlay)
            return true
        }
    }

    private func scheduleLocalChunkFill(decoder: LocalPcmDecoder, targetSeekSec: Double?, generation: UInt64) {
        guard inFlightDecodeJobs == 0 || targetSeekSec != nil else { return }
        inFlightDecodeJobs += 1

        let state = renderState
        decodeQueue.async { [weak self] in
            defer {
                Task { @MainActor [weak self] in
                    guard let self else { return }
                    self.inFlightDecodeJobs = max(0, self.inFlightDecodeJobs - 1)
                }
            }
            guard state.currentPcmGeneration() == generation else { return }

            if let seekSec = targetSeekSec {
                decoder.seek(toSeconds: seekSec)
            }

            var batch: [AudioRenderState.PcmChunk] = []
            var reachedEOF = false
            for _ in 0..<4 {
                if state.currentPcmGeneration() != generation {
                    break
                }
                if let chunk = decoder.readNextChunk(generation: generation) {
                    batch.append(chunk)
                } else {
                    reachedEOF = true
                    break
                }
            }

            state.appendPcmChunks(batch, generation: generation, reachedEOF: reachedEOF)
        }
    }

    private func releaseActiveLocalDecoder() {
        activeDecodeSession = nil
        inFlightDecodeJobs = 0
        if let scopedURL = activeSecurityScopedURL {
            scopedURL.stopAccessingSecurityScopedResource()
            activeSecurityScopedURL = nil
        }
    }

    // MARK: - AVPlayer HTTPS Stream Fallback

    private func loadStreamPlayer(url: URL, track: SitaraTrack, autoPlay: Bool) {
        renderState.setPlaying(false)
        renderState.configureIdle()

        let item = AVPlayerItem(url: url)
        let player = AVPlayer(playerItem: item)
        player.automaticallyWaitsToMinimizeStalling = true
        player.volume = effectiveOutputGain()
        activeStreamPlayer = player

        let interval = CMTime(seconds: 0.05, preferredTimescale: 600)
        playerTimeObserver = player.addPeriodicTimeObserver(forInterval: interval, queue: .main) { [weak self] time in
            Task { @MainActor [weak self] in
                self?.handleStreamPlayerTick(time: time)
            }
        }

        playerEndObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.handleStreamPlayerEnded()
            }
        }

        if autoPlay {
            play()
        } else {
            pause()
        }
    }

    private func handleStreamPlayerTick(time: CMTime) {
        guard let player = activeStreamPlayer else { return }

        if let item = player.currentItem {
            let rawDuration = CMTimeGetSeconds(item.duration)
            if rawDuration.isFinite, rawDuration > 0, abs(rawDuration - durationSec) > 0.25 {
                durationSec = rawDuration
            }
        }

        let pos = CMTimeGetSeconds(time)
        if pos.isFinite, pos >= 0 {
            positionSec = pos
        }

        if isPlaying,
           let loopA = settings.loopASec,
           let loopB = settings.loopBSec,
           loopB > loopA,
           positionSec >= loopB {
            seek(to: loopA)
        }
    }

    private func handleStreamPlayerEnded() {
        guard !didEmitTrackEnded else { return }
        if let loopA = settings.loopASec,
           let loopB = settings.loopBSec,
           loopB > loopA {
            seek(to: loopA)
            play()
            return
        }
        didEmitTrackEnded = true
        isPlaying = false
        onTrackEnded?()
    }

    private func tearDownStreamPlayer() {
        if let player = activeStreamPlayer {
            player.pause()
            if let observer = playerTimeObserver {
                player.removeTimeObserver(observer)
            }
        }
        playerTimeObserver = nil
        if let endObs = playerEndObserver {
            NotificationCenter.default.removeObserver(endObs)
            playerEndObserver = nil
        }
        activeStreamPlayer = nil
    }

    // MARK: - Display & Fallback Telemetry Timer

    private func startTelemetryTimer() {
        let timer = Timer(timeInterval: 1.0 / 30.0, repeats: true) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.tick()
            }
        }
        RunLoop.main.add(timer, forMode: .common)
        playbackTimer = timer
    }

    private func tick() {
        updateSleepTimerState()

        if activeStreamPlayer != nil {
            updateStreamTelemetryPulse()
            return
        }

        let now = Date()
        let dt = min(0.25, max(0.001, now.timeIntervalSince(lastFallbackTickDate ?? now)))
        lastFallbackTickDate = now

        if isPlaying {
            let nowNanos = DispatchTime.now().uptimeNanoseconds
            let lastAudioRenderNanos = renderState.lastRenderTimestampNanos()
            let audioThreadActive = engineRunning
                && lastAudioRenderNanos > 0
                && nowNanos >= lastAudioRenderNanos
                && (nowNanos - lastAudioRenderNanos) < 250_000_000

            if !audioThreadActive {
                renderState.processFallbackTick(dt: dt)
            }
        }

        let snapshot = renderState.readSnapshot()
        positionSec = snapshot.positionSec

        if let decoder = activeDecodeSession {
            if let seekRequest = snapshot.pendingSeekRequest, seekRequest.generation == snapshot.pcmGeneration {
                scheduleLocalChunkFill(decoder: decoder, targetSeekSec: seekRequest.sec, generation: seekRequest.generation)
            } else if snapshot.needsMoreChunks && !snapshot.pcmEndReachedByDecoder {
                scheduleLocalChunkFill(decoder: decoder, targetSeekSec: nil, generation: snapshot.pcmGeneration)
            }
        }

        telemetry.bands = snapshot.bands
        telemetry.bassEnergy = snapshot.bass
        telemetry.midEnergy = snapshot.mid
        telemetry.trebleEnergy = snapshot.treble
        telemetry.rms = snapshot.rms
        telemetry.lufs = snapshot.lufs
        telemetry.truePeakDb = snapshot.truePeakDb
        telemetry.bpmEstimate = snapshot.bpm
        telemetry.camelotKey = snapshot.camelotKey

        if snapshot.reachedEnd && !didEmitTrackEnded {
            didEmitTrackEnded = true
            isPlaying = false
            updateNowPlayingPlaybackPosition()
            onTrackEnded?()
        } else if !isPlaying {
            decayIdleVisualizerIfNeeded()
        }
    }

    private func updateStreamTelemetryPulse() {
        guard isPlaying else {
            decayIdleVisualizerIfNeeded()
            return
        }
        streamVisualizerPhase += 0.14
        let energyBase: Float = settings.muted ? 0.02 : max(0.08, min(0.55, settings.volume * sleepGain * 0.45))
        var bands = [Float](repeating: 0, count: 24)
        for i in 0..<24 {
            let phase = streamVisualizerPhase + Double(i) * 0.42
            let wave = Float(0.5 + 0.5 * sin(phase) * cos(phase * 0.37))
            let tilt = 1.0 - Float(i) * 0.022
            bands[i] = max(0.04, min(0.95, energyBase * (0.45 + wave * 0.9) * tilt))
        }
        telemetry.bands = bands
        telemetry.bassEnergy = bands.prefix(7).reduce(0, +) / 7.0
        telemetry.midEnergy = bands.dropFirst(7).prefix(10).reduce(0, +) / 10.0
        telemetry.trebleEnergy = bands.suffix(7).reduce(0, +) / 7.0
        telemetry.rms = energyBase * 0.65
        telemetry.lufs = settings.muted ? -70 : -16.5 + (settings.volume - 0.85) * 12.0
        telemetry.truePeakDb = settings.muted ? -96 : -1.2
    }

    private func decayIdleVisualizerIfNeeded() {
        guard telemetry.rms > 0.002 else { return }
        telemetry.bands = telemetry.bands.map { max(0, $0 * 0.78) }
        telemetry.bassEnergy *= 0.78
        telemetry.midEnergy *= 0.78
        telemetry.trebleEnergy *= 0.78
        telemetry.rms *= 0.72
        if telemetry.rms <= 0.002 {
            telemetry.rms = 0
            telemetry.lufs = -70
            telemetry.truePeakDb = -96
        }
    }

    private func updateSleepTimerState() {
        guard let deadline = sleepDeadline else { return }
        let remaining = deadline.timeIntervalSinceNow
        if remaining <= 0 {
            sleepDeadline = nil
            sleepRemainingSec = nil
            sleepGain = 1.0
            renderState.setSleepGain(1.0)
            if isPlaying {
                pause()
            }
            activeStreamPlayer?.volume = effectiveOutputGain()
            return
        }

        sleepRemainingSec = Int(ceil(remaining))
        if remaining <= 8.0 {
            sleepGain = Float(max(0.0001, remaining / 8.0))
        } else {
            sleepGain = 1.0
        }
        renderState.setSleepGain(sleepGain)
        activeStreamPlayer?.volume = effectiveOutputGain()
    }

    private func effectiveOutputGain() -> Float {
        settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain
    }

    // MARK: - MediaPlayer Remote Controls

    private func registerRemoteCommands() {
        let center = MPRemoteCommandCenter.shared()

        center.playCommand.isEnabled = true
        remoteCommandTargets.append((
            center.playCommand,
            center.playCommand.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    self?.play()
                }
                return .success
            }
        ))

        center.pauseCommand.isEnabled = true
        remoteCommandTargets.append((
            center.pauseCommand,
            center.pauseCommand.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    self?.pause()
                }
                return .success
            }
        ))

        center.togglePlayPauseCommand.isEnabled = true
        remoteCommandTargets.append((
            center.togglePlayPauseCommand,
            center.togglePlayPauseCommand.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    self?.togglePlayPause()
                }
                return .success
            }
        ))

        center.nextTrackCommand.isEnabled = true
        remoteCommandTargets.append((
            center.nextTrackCommand,
            center.nextTrackCommand.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    guard let self else { return }
                    if let onRemoteNext = self.onRemoteNext {
                        onRemoteNext()
                    } else {
                        self.onTrackEnded?()
                    }
                }
                return .success
            }
        ))

        center.previousTrackCommand.isEnabled = true
        remoteCommandTargets.append((
            center.previousTrackCommand,
            center.previousTrackCommand.addTarget { [weak self] _ in
                Task { @MainActor [weak self] in
                    guard let self else { return }
                    if self.positionSec > 3.0 {
                        self.seek(to: 0)
                    } else if let onRemotePrevious = self.onRemotePrevious {
                        onRemotePrevious()
                    } else {
                        self.seek(to: 0)
                    }
                }
                return .success
            }
        ))

        center.changePlaybackPositionCommand.isEnabled = true
        remoteCommandTargets.append((
            center.changePlaybackPositionCommand,
            center.changePlaybackPositionCommand.addTarget { [weak self] event in
                guard let positionEvent = event as? MPChangePlaybackPositionCommandEvent else {
                    return .commandFailed
                }
                let targetSec = positionEvent.positionTime
                Task { @MainActor [weak self] in
                    self?.seek(to: targetSec)
                }
                return .success
            }
        ))
    }

    private func updateNowPlayingPlaybackPosition() {
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = positionSec
        info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? Double(settings.speed) : 0.0
        if durationSec > 0 {
            info[MPMediaItemPropertyPlaybackDuration] = durationSec
        }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}

// MARK: - Lock-Protected Real-Time Audio Render State

private final class AudioRenderState: @unchecked Sendable {
    struct PcmChunk {
        let startFrame: Int64
        let frameCount: Int
        let buffer: AVAudioPCMBuffer
        let generation: UInt64
    }

    struct TelemetrySnapshot {
        let positionSec: Double
        let reachedEnd: Bool
        let bands: [Float]
        let bass: Float
        let mid: Float
        let treble: Float
        let rms: Float
        let lufs: Float
        let truePeakDb: Float
        let bpm: Float
        let camelotKey: String
        let needsMoreChunks: Bool
        let pcmEndReachedByDecoder: Bool
        let pcmGeneration: UInt64
        let pendingSeekRequest: (sec: Double, generation: UInt64)?
    }

    private enum SourceMode {
        case none
        case synth(SynthConfig)
        case pcmFile
    }

    private let lock = OSAllocatedUnfairLock()
    private let dsp = SitaraStudioDspBridge()
    private let analyzer = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)

    private var settings = AudioEngineSettings()
    private var sleepGain: Float = 1.0
    private var isPlaying = false
    private var sampleRateHz: Double = 48_000
    private var mode: SourceMode = .none
    private var positionSec: Double = 0
    private var durationSec: Double = 0
    private var reachedEnd = false
    private var lastRenderUptimeNs: UInt64 = 0

    private var synthState = SynthVoiceState()
    private var pcmChunks: [PcmChunk] = []
    private var pcmFrameCursor: Double = 0
    private var pcmTotalTargetFrames: Int64 = 0
    private var pcmGeneration: UInt64 = 1
    private var pcmEndReachedByDecoder = false
    private var pendingSeekRequest: (sec: Double, generation: UInt64)?

    private var interleavedScratch = [Float](repeating: 0, count: 8_192)
    private var latestBands = [Float](repeating: 0, count: 24)
    private var latestBass: Float = 0
    private var latestMid: Float = 0
    private var latestTreble: Float = 0
    private var latestRms: Float = 0
    private var latestLufs: Float = -70
    private var latestTruePeakDb: Float = -96
    private var latestBpm: Float = 0
    private var latestCamelot: String = ""

    func setSampleRate(_ rate: Double) {
        lock.withLock {
            sampleRateHz = max(8_000, rate)
        }
    }

    func setPlaying(_ playing: Bool) {
        lock.withLock {
            isPlaying = playing
        }
    }

    func setSleepGain(_ gain: Float) {
        lock.withLock {
            sleepGain = max(0, min(1, gain))
        }
    }

    func applySettings(_ newSettings: AudioEngineSettings) {
        lock.withLock {
            var normalized = newSettings
            if normalized.bandsDb.count != 10 {
                var fixed = [Float](repeating: 0, count: 10)
                for i in 0..<min(10, normalized.bandsDb.count) {
                    fixed[i] = normalized.bandsDb[i]
                }
                normalized.bandsDb = fixed
            }
            settings = normalized
        }
    }

    func configureIdle() {
        lock.withLock {
            mode = .none
            isPlaying = false
            positionSec = 0
            durationSec = 0
            reachedEnd = false
            pcmChunks.removeAll()
            pendingSeekRequest = nil
            dsp.reset()
            analyzer.reset()
        }
    }

    func configureSynth(config: SynthConfig, durationSec: Double) {
        lock.withLock {
            mode = .synth(config)
            self.durationSec = max(1, durationSec)
            positionSec = 0
            reachedEnd = false
            pcmChunks.removeAll()
            pendingSeekRequest = nil
            synthState = SynthVoiceState()
            dsp.reset()
            analyzer.reset()
            latestBands = [Float](repeating: 0, count: 24)
            latestBass = 0
            latestMid = 0
            latestTreble = 0
            latestRms = 0
            latestLufs = -70
            latestTruePeakDb = -96
            latestBpm = 0
            latestCamelot = ""
        }
    }

    func configureLocalPcm(totalTargetFrames: Int64, durationSec: Double, sampleRate: Double) -> UInt64 {
        lock.withLock {
            mode = .pcmFile
            sampleRateHz = max(8_000, sampleRate)
            self.durationSec = max(0, durationSec)
            positionSec = 0
            reachedEnd = false
            pcmFrameCursor = 0
            pcmTotalTargetFrames = max(0, totalTargetFrames)
            pcmGeneration &+= 1
            pcmChunks.removeAll()
            pcmEndReachedByDecoder = false
            pendingSeekRequest = nil
            dsp.reset()
            analyzer.reset()
            return pcmGeneration
        }
    }

    func beginSeek(to seconds: Double) -> UInt64 {
        lock.withLock {
            let clamped = durationSec > 0 ? max(0, min(durationSec, seconds)) : max(0, seconds)
            positionSec = clamped
            reachedEnd = false

            if case .pcmFile = mode {
                let targetFrame = clamped * sampleRateHz
                pcmFrameCursor = targetFrame
                let covered = pcmChunks.contains { chunk in
                    let start = Double(chunk.startFrame)
                    let end = Double(chunk.startFrame + Int64(chunk.frameCount))
                    return targetFrame >= start && targetFrame < end
                }
                if !covered {
                    pcmGeneration &+= 1
                    pcmChunks.removeAll()
                    pcmEndReachedByDecoder = false
                    pendingSeekRequest = (clamped, pcmGeneration)
                }
            }
            return pcmGeneration
        }
    }

    func currentPcmGeneration() -> UInt64 {
        lock.withLock { pcmGeneration }
    }

    func appendPcmChunks(_ chunks: [PcmChunk], generation: UInt64, reachedEOF: Bool) {
        lock.withLock {
            guard generation == pcmGeneration else { return }
            if pendingSeekRequest?.generation == generation {
                pendingSeekRequest = nil
            }
            pcmChunks.append(contentsOf: chunks)
            if reachedEOF {
                pcmEndReachedByDecoder = true
            }
        }
    }

    func lastRenderTimestampNanos() -> UInt64 {
        lock.withLock { lastRenderUptimeNs }
    }

    func readSnapshot() -> TelemetrySnapshot {
        lock.withLock {
            let bufferedFrames: Int64
            if let last = pcmChunks.last {
                bufferedFrames = max(0, (last.startFrame + Int64(last.frameCount)) - Int64(pcmFrameCursor))
            } else {
                bufferedFrames = 0
            }
            let needsMore: Bool
            if case .pcmFile = mode {
                needsMore = !pcmEndReachedByDecoder && bufferedFrames < Int64(sampleRateHz * 2.0)
            } else {
                needsMore = false
            }

            return TelemetrySnapshot(
                positionSec: positionSec,
                reachedEnd: reachedEnd,
                bands: latestBands,
                bass: latestBass,
                mid: latestMid,
                treble: latestTreble,
                rms: latestRms,
                lufs: latestLufs,
                truePeakDb: latestTruePeakDb,
                bpm: latestBpm,
                camelotKey: latestCamelot,
                needsMoreChunks: needsMore,
                pcmEndReachedByDecoder: pcmEndReachedByDecoder,
                pcmGeneration: pcmGeneration,
                pendingSeekRequest: pendingSeekRequest
            )
        }
    }

    func renderAudio(
        frameCount: Int,
        sampleRate: Double,
        audioBufferList: UnsafeMutablePointer<AudioBufferList>
    ) {
        let abl = UnsafeMutableAudioBufferListPointer(audioBufferList)
        guard frameCount > 0 else { return }

        lock.withLock {
            lastRenderUptimeNs = DispatchTime.now().uptimeNanoseconds
            sampleRateHz = max(8_000, sampleRate)
            guard isPlaying,
                  synthesizeAndProcessFramesLocked(frameCount: frameCount, sampleRate: sampleRateHz) else {
                zeroOutputBuffers(abl, frameCount: frameCount)
                return
            }
            let outGain = settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain
            writeInterleavedScratch(to: abl, frameCount: frameCount, gain: outGain)
        }
    }

    func processFallbackTick(dt: Double) {
        lock.withLock {
            guard isPlaying else { return }
            let frameCount = max(256, min(2_048, Int((dt * sampleRateHz).rounded())))
            _ = synthesizeAndProcessFramesLocked(frameCount: frameCount, sampleRate: sampleRateHz)
        }
    }

    // MARK: - Locked Audio Synthesis + Rust DSP + Analyzer

    private func synthesizeAndProcessFramesLocked(frameCount: Int, sampleRate: Double) -> Bool {
        let neededFloats = frameCount * 2
        if interleavedScratch.count < neededFloats {
            interleavedScratch = [Float](repeating: 0, count: neededFloats)
        }

        switch mode {
        case .none:
            return false

        case .synth(let config):
            renderSynthLocked(config: config, frameCount: frameCount, sampleRate: sampleRate)

        case .pcmFile:
            let ok = renderLocalPcmLocked(frameCount: frameCount, sampleRate: sampleRate)
            if !ok {
                for i in 0..<neededFloats {
                    interleavedScratch[i] = 0
                }
                return true
            }
        }

        let srU32 = UInt32(max(8_000, min(384_000, Int(sampleRate.rounded()))))
        interleavedScratch.withUnsafeMutableBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return }
            if !settings.pureBypass {
                dsp.process(
                    interleavedStereo: ptr,
                    sampleCount: neededFloats,
                    sampleRate: srU32,
                    bandsDb: settings.bandsDb,
                    preampDb: settings.preampDb,
                    spatialWidth: settings.spatialWidth,
                    bassWarmth: settings.bassWarmth,
                    vocalCut: settings.vocalCut,
                    crossfeedStrength: settings.crossfeedStrength,
                    eqEnabled: settings.eqEnabled
                )
            }

            if analyzer.feed(
                interleavedFloatSamples: ptr,
                count: neededFloats,
                channels: 2,
                sampleRate: srU32
            ) {
                let b = analyzer.bands()
                if b.count == 24 {
                    latestBands = b
                } else if !b.isEmpty {
                    var resized = [Float](repeating: 0, count: 24)
                    for i in 0..<min(24, b.count) {
                        resized[i] = b[i]
                    }
                    latestBands = resized
                }
                let m = analyzer.metrics()
                latestBass = m.bass
                latestMid = m.mid
                latestTreble = m.treble
                latestRms = m.rms
                latestLufs = m.lufs
                latestTruePeakDb = analyzer.truePeakDb()
                latestBpm = analyzer.bpm()
                latestCamelot = analyzer.camelotKey()
            }
        }

        return true
    }

    private func renderSynthLocked(config: SynthConfig, frameCount: Int, sampleRate: Double) {
        let speed = Double(max(0.25, min(3.0, settings.speed)))
        let invSr = 1.0 / sampleRate
        let stepDurationSec = (60.0 / (config.bpm * speed)) * 0.5
        let twoPi = 2.0 * Double.pi

        for f in 0..<frameCount {
            let stepIdx = Int(floor(synthState.musicElapsedSec / max(0.05, stepDurationSec)))
            if stepIdx != synthState.currentStepIdx {
                synthState.currentStepIdx = stepIdx
                synthState.stepElapsedSec = 0
                synthState.chordElapsedSec = 0
                if stepIdx % 8 == 0 {
                    synthState.chordChangeSec = 0
                }
            }

            let chordIdx = (stepIdx / 8) % config.chordsHz.count
            let chord = config.chordsHz[chordIdx]
            let arpStep = config.arpPattern[stepIdx % config.arpPattern.count]
            let arpFreq = config.scaleHz[abs(arpStep) % config.scaleHz.count]
            let bassFreq = chord[0] * 0.5

            // Smooth pad chord voices with stereo spread.
            var left: Double = 0
            var right: Double = 0
            let padRelease = max(0.5, stepDurationSec * 7.6)
            let padEnv = smoothAttackDecay(elapsed: synthState.chordChangeSec, attack: 0.12, decay: padRelease)
            for vIdx in 0..<min(4, chord.count) {
                let freq = chord[vIdx]
                let phaseInc = freq * invSr
                synthState.chordPhases[vIdx] += phaseInc
                if synthState.chordPhases[vIdx] >= 1.0 {
                    synthState.chordPhases[vIdx] -= 1.0
                }
                let osc = sampleWaveform(
                    phase: synthState.chordPhases[vIdx],
                    kind: vIdx % 2 == 0 ? .sine : config.wave
                )
                let pan = 0.35 + Double(vIdx) * 0.10
                left += osc * padEnv * 0.08 * (1.0 - pan * 0.35)
                right += osc * padEnv * 0.08 * (0.65 + pan * 0.35)
            }

            // Warm sub-bass pulse on even steps (quarter notes).
            if stepIdx % 2 == 0 {
                let bassEnv = smoothAttackDecay(elapsed: synthState.stepElapsedSec, attack: 0.018, decay: stepDurationSec * 1.9)
                synthState.bassPhase += bassFreq * invSr
                if synthState.bassPhase >= 1.0 {
                    synthState.bassPhase -= 1.0
                }
                let bassSample = sin(twoPi * synthState.bassPhase) * bassEnv * 0.17
                left += bassSample
                right += bassSample
            }

            // Melodic arpeggio voice with gentle stereo ping-pong.
            let arpEnv = smoothAttackDecay(elapsed: synthState.stepElapsedSec, attack: 0.012, decay: stepDurationSec * 0.92)
            synthState.arpPhase += arpFreq * invSr
            if synthState.arpPhase >= 1.0 {
                synthState.arpPhase -= 1.0
            }
            let arpRaw = sampleWaveform(phase: synthState.arpPhase, kind: config.wave) * arpEnv * 0.11
            let arpPan = (stepIdx % 2 == 0) ? 0.42 : 0.58
            left += arpRaw * (1.0 - arpPan * 0.3)
            right += arpRaw * (0.7 + arpPan * 0.3)

            // Soft brush tick on offbeats for rhythmic onset clarity.
            if stepIdx % 2 == 1, synthState.stepElapsedSec < 0.036 {
                let tickEnv = 1.0 - (synthState.stepElapsedSec / 0.036)
                synthState.hatPhase += 4_200.0 * invSr
                if synthState.hatPhase >= 1.0 {
                    synthState.hatPhase -= 1.0
                }
                let hatSample = sin(twoPi * synthState.hatPhase) * tickEnv * tickEnv * 0.025
                left += hatSample * 0.85
                right += hatSample * 1.15
            }

            interleavedScratch[f * 2] = Float(max(-0.92, min(0.92, left)))
            interleavedScratch[f * 2 + 1] = Float(max(-0.92, min(0.92, right)))

            synthState.stepElapsedSec += invSr
            synthState.chordElapsedSec += invSr
            synthState.chordChangeSec += invSr
            synthState.musicElapsedSec += invSr
            positionSec += invSr * speed

            if let loopA = settings.loopASec,
               let loopB = settings.loopBSec,
               loopB > loopA,
               positionSec >= loopB {
                positionSec = loopA
            } else if durationSec > 0, positionSec >= durationSec {
                positionSec = durationSec
                reachedEnd = true
                isPlaying = false
                for rem in (f + 1)..<frameCount {
                    interleavedScratch[rem * 2] = 0
                    interleavedScratch[rem * 2 + 1] = 0
                }
                break
            }
        }
    }

    private func renderLocalPcmLocked(frameCount: Int, sampleRate: Double) -> Bool {
        let speed = Double(max(0.25, min(3.0, settings.speed)))

        for f in 0..<frameCount {
            let cursorInt = Int64(floor(pcmFrameCursor))
            let frac = Float(pcmFrameCursor - Double(cursorInt))

            if let samplePair = samplePcmChunksLocked(frameIndex: cursorInt, frac: frac) {
                interleavedScratch[f * 2] = samplePair.left
                interleavedScratch[f * 2 + 1] = samplePair.right
                pcmFrameCursor += speed
                positionSec = pcmFrameCursor / sampleRate
            } else {
                if pcmEndReachedByDecoder {
                    for rem in f..<frameCount {
                        interleavedScratch[rem * 2] = 0
                        interleavedScratch[rem * 2 + 1] = 0
                    }
                    if let loopA = settings.loopASec,
                       let loopB = settings.loopBSec,
                       loopB > loopA {
                        wrapLocalPcmToLoopStartLocked(loopASec: loopA, sampleRate: sampleRate)
                    } else {
                        reachedEnd = true
                        isPlaying = false
                    }
                } else {
                    for rem in f..<frameCount {
                        interleavedScratch[rem * 2] = 0
                        interleavedScratch[rem * 2 + 1] = 0
                    }
                }
                break
            }

            if let loopA = settings.loopASec,
               let loopB = settings.loopBSec,
               loopB > loopA,
               positionSec >= loopB {
                wrapLocalPcmToLoopStartLocked(loopASec: loopA, sampleRate: sampleRate)
            } else if durationSec > 0, positionSec >= durationSec {
                positionSec = durationSec
                reachedEnd = true
                isPlaying = false
                for rem in (f + 1)..<frameCount {
                    interleavedScratch[rem * 2] = 0
                    interleavedScratch[rem * 2 + 1] = 0
                }
                break
            }
        }

        pruneConsumedChunksLocked(sampleRate: sampleRate)
        return true
    }

    private func wrapLocalPcmToLoopStartLocked(loopASec: Double, sampleRate: Double) {
        positionSec = max(0, loopASec)
        pcmFrameCursor = positionSec * sampleRate
        let targetFrame = Int64(floor(pcmFrameCursor))
        let hasLoopChunk = pcmChunks.contains { chunk in
            targetFrame >= chunk.startFrame && targetFrame < (chunk.startFrame + Int64(chunk.frameCount))
        }
        if !hasLoopChunk {
            pcmGeneration &+= 1
            pcmChunks.removeAll()
            pcmEndReachedByDecoder = false
            pendingSeekRequest = (positionSec, pcmGeneration)
        }
    }

    private func samplePcmChunksLocked(frameIndex: Int64, frac: Float) -> (left: Float, right: Float)? {
        for idx in pcmChunks.indices {
            let chunk = pcmChunks[idx]
            let localIdx = Int(frameIndex - chunk.startFrame)
            guard localIdx >= 0, localIdx < chunk.frameCount,
                  let chData = chunk.buffer.floatChannelData else {
                continue
            }

            let leftPtr = chData[0]
            let rightPtr = chunk.buffer.format.channelCount > 1 ? chData[1] : chData[0]
            let l0 = leftPtr[localIdx]
            let r0 = rightPtr[localIdx]

            if frac < 0.0001 {
                return (l0, r0)
            }

            let l1: Float
            let r1: Float
            if localIdx + 1 < chunk.frameCount {
                l1 = leftPtr[localIdx + 1]
                r1 = rightPtr[localIdx + 1]
            } else if idx + 1 < pcmChunks.count,
                      pcmChunks[idx + 1].startFrame == chunk.startFrame + Int64(chunk.frameCount),
                      pcmChunks[idx + 1].frameCount > 0,
                      let nextCh = pcmChunks[idx + 1].buffer.floatChannelData {
                l1 = nextCh[0][0]
                r1 = (pcmChunks[idx + 1].buffer.format.channelCount > 1 ? nextCh[1] : nextCh[0])[0]
            } else {
                l1 = l0
                r1 = r0
            }

            return (l0 + (l1 - l0) * frac, r0 + (r1 - r0) * frac)
        }
        return nil
    }

    private func pruneConsumedChunksLocked(sampleRate: Double) {
        let minRetainFrame: Int64
        if let loopA = settings.loopASec, settings.loopBSec != nil {
            minRetainFrame = min(Int64(pcmFrameCursor), Int64(max(0, loopA) * sampleRate)) - 16_384
        } else {
            minRetainFrame = Int64(pcmFrameCursor) - 16_384
        }
        while let first = pcmChunks.first,
              (first.startFrame + Int64(first.frameCount)) < minRetainFrame {
            pcmChunks.removeFirst()
        }
    }

    private func writeInterleavedScratch(
        to abl: UnsafeMutableAudioBufferListPointer,
        frameCount: Int,
        gain: Float
    ) {
        if abl.count >= 2,
           let leftDst = abl[0].mData?.assumingMemoryBound(to: Float.self),
           let rightDst = abl[1].mData?.assumingMemoryBound(to: Float.self) {
            for f in 0..<frameCount {
                leftDst[f] = interleavedScratch[f * 2] * gain
                rightDst[f] = interleavedScratch[f * 2 + 1] * gain
            }
        } else if abl.count == 1,
                  let dst = abl[0].mData?.assumingMemoryBound(to: Float.self) {
            if abl[0].mNumberChannels >= 2 {
                for i in 0..<(frameCount * 2) {
                    dst[i] = interleavedScratch[i] * gain
                }
            } else {
                for f in 0..<frameCount {
                    dst[f] = 0.5 * (interleavedScratch[f * 2] + interleavedScratch[f * 2 + 1]) * gain
                }
            }
        }
    }

    private func zeroOutputBuffers(_ abl: UnsafeMutableAudioBufferListPointer, frameCount: Int) {
        for i in 0..<abl.count {
            guard let ptr = abl[i].mData?.assumingMemoryBound(to: Float.self) else { continue }
            let ch = max(1, Int(abl[i].mNumberChannels))
            let total = frameCount * ch
            ptr.initialize(repeating: 0, count: total)
        }
    }

    private func smoothAttackDecay(elapsed: Double, attack: Double, decay: Double) -> Double {
        if elapsed < 0 { return 0 }
        if elapsed < attack {
            return elapsed / max(0.001, attack)
        }
        let dec = (elapsed - attack) / max(0.02, decay)
        return dec >= 1.0 ? 0.0 : exp(-3.4 * dec) * (1.0 - dec)
    }

    private func sampleWaveform(phase: Double, kind: SynthWaveform) -> Double {
        let twoPi = 2.0 * Double.pi
        switch kind {
        case .sine:
            return sin(twoPi * phase)
        case .triangle:
            let t = phase < 0.5 ? (4.0 * phase - 1.0) : (3.0 - 4.0 * phase)
            return t * 0.85 + 0.15 * sin(twoPi * phase)
        case .sawtooth:
            let saw = 2.0 * phase - 1.0
            return tanh(saw * 1.4) * 0.65
        case .square:
            let sq = phase < 0.5 ? 1.0 : -1.0
            return sq * 0.35 + 0.65 * sin(twoPi * phase)
        }
    }
}

// MARK: - Synth Configuration & Local AVAudioFile Decoder

private enum SynthWaveform {
    case sine
    case triangle
    case sawtooth
    case square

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
    let bpm: Double
    let wave: SynthWaveform
    let scaleHz: [Double]
    let chordsHz: [[Double]]
    let arpPattern: [Int]

    init(track: SitaraTrack) {
        self.bpm = max(50, min(220, track.bpm > 0 ? track.bpm : 112))
        self.wave = SynthWaveform(track.waveKind)

        let defaultScale: [Double] = [220.0, 261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33]
        let validScale = track.scaleHz.filter { $0.isFinite && $0 > 20 }
        self.scaleHz = validScale.isEmpty ? defaultScale : validScale

        let defaultChords: [[Double]] = [
            [220.0, 261.63, 329.63, 392.0],
            [174.61, 220.0, 261.63, 329.63],
            [196.0, 246.94, 293.66, 392.0],
            [164.81, 246.94, 293.66, 329.63],
        ]
        let validChords = track.chordsHz
            .map { $0.filter { $0.isFinite && $0 > 20 } }
            .filter { !$0.isEmpty }
        self.chordsHz = validChords.isEmpty ? defaultChords : validChords

        self.arpPattern = track.arpPattern.isEmpty ? [0, 2, 4, 6] : track.arpPattern
    }
}

private struct SynthVoiceState {
    var musicElapsedSec: Double = 0
    var stepElapsedSec: Double = 0
    var chordElapsedSec: Double = 0
    var chordChangeSec: Double = 0
    var currentStepIdx: Int = -1
    var chordPhases: [Double] = [0, 0, 0, 0]
    var bassPhase: Double = 0
    var arpPhase: Double = 0
    var hatPhase: Double = 0
}

/// Serially accessed exclusively on `SitaraAudioEngine.decodeQueue` after creation.
private final class LocalPcmDecoder: @unchecked Sendable {
    private let audioFile: AVAudioFile
    private let converter: AVAudioConverter
    private let sourceFormat: AVAudioFormat
    private let targetFormat: AVAudioFormat
    private let chunkFrameCapacity: AVAudioFrameCount = 32_768
    private var nextTargetStartFrame: Int64 = 0

    let durationSec: Double
    let totalTargetFrames: Int64

    init(url: URL, targetSampleRate: Double) throws {
        let file = try AVAudioFile(forReading: url)
        let srcFormat = file.processingFormat
        guard let dstFormat = AVAudioFormat(standardFormatWithSampleRate: targetSampleRate, channels: 2),
              let conv = AVAudioConverter(from: srcFormat, to: dstFormat) else {
            throw NSError(domain: "app.sitara.ios.audio", code: -1, userInfo: [
                NSLocalizedDescriptionKey: "Unable to initialize AVAudioConverter for local audio.",
            ])
        }
        self.audioFile = file
        self.sourceFormat = srcFormat
        self.targetFormat = dstFormat
        self.converter = conv

        let srcRate = max(1.0, srcFormat.sampleRate)
        let sec = Double(file.length) / srcRate
        self.durationSec = sec.isFinite && sec > 0 ? sec : 0
        self.totalTargetFrames = Int64((self.durationSec * targetSampleRate).rounded())
    }

    func seek(toSeconds seconds: Double) {
        let srcRate = max(1.0, sourceFormat.sampleRate)
        let clampedSec = max(0, min(durationSec, seconds))
        let targetSourceFrame = AVAudioFramePosition((clampedSec * srcRate).rounded())
        audioFile.framePosition = max(0, min(audioFile.length, targetSourceFrame))
        converter.reset()
        nextTargetStartFrame = Int64((clampedSec * targetFormat.sampleRate).rounded())
    }

    func readNextChunk(generation: UInt64) -> AudioRenderState.PcmChunk? {
        guard let outBuffer = AVAudioPCMBuffer(pcmFormat: targetFormat, frameCapacity: chunkFrameCapacity),
              let readBuffer = AVAudioPCMBuffer(pcmFormat: sourceFormat, frameCapacity: 8_192) else {
            return nil
        }

        var reachedEOF = false
        var convError: NSError?
        let file = audioFile
        let status = converter.convert(to: outBuffer, error: &convError) { inNumPackets, outStatus in
            if reachedEOF {
                outStatus.pointee = .endOfStream
                return nil
            }
            let cap = min(inNumPackets, readBuffer.frameCapacity)
            readBuffer.frameLength = 0
            do {
                try file.read(into: readBuffer, frameCount: cap)
            } catch {
                reachedEOF = true
                outStatus.pointee = .endOfStream
                return nil
            }
            if readBuffer.frameLength == 0 {
                reachedEOF = true
                outStatus.pointee = .endOfStream
                return nil
            }
            outStatus.pointee = .haveData
            return readBuffer
        }

        if status == .error || convError != nil || outBuffer.frameLength == 0 {
            return nil
        }

        let frames = Int(outBuffer.frameLength)
        let start = nextTargetStartFrame
        nextTargetStartFrame += Int64(frames)
        return AudioRenderState.PcmChunk(
            startFrame: start,
            frameCount: frames,
            buffer: outBuffer,
            generation: generation
        )
    }
}
