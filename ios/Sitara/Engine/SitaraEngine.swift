import AVFoundation
import CryptoKit
import Foundation
import MediaPlayer
import Observation
import os
import UIKit

struct AudioEngineSettings: Sendable, Equatable {
    var eqEnabled = true; var bandsDb = Array(repeating: Float(0), count: 10); var preampDb: Float = 0; var spatialWidth: Float = 0; var bassWarmth: Float = 0; var vocalCut: Float = 0; var crossfeedStrength: Float = 0
    var pureBypass = false; var speed: Float = 1.0; var volume: Float = 0.85; var muted = false; var loopASec: Double? = nil; var loopBSec: Double? = nil
}
struct LiveAudioTelemetry: Sendable, Equatable {
    var bands = Array(repeating: Float(0), count: 24); var bassEnergy: Float = 0; var midEnergy: Float = 0; var trebleEnergy: Float = 0; var rms: Float = 0; var lufs: Float = -70; var truePeakDb: Float = -96; var bpmEstimate: Float = 0
    var camelotKey = ""; var sampleRateHz = 48_000; var outputRouteLabel = "Built-in Speaker"; var isHardwareDac = false
}

@MainActor @Observable final class SitaraAudioEngine {
    var isPlaying = false
    var positionSec = 0.0
    var durationSec = 0.0
    var telemetry = LiveAudioTelemetry()
    var sleepRemainingSec: Int? = nil
    var outputSampleRateHz = 48_000
    var outputRouteLabel = "Built-in Speaker"
    var isHardwareDac = false
    var detectedCamelotKey = ""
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
    private var streamVisualizerPhase = 0.0

    init() {
        let s = AVAudioSession.sharedInstance(); _ = try? s.setCategory(.playback, mode: .default, options: []); _ = try? s.setActive(true)
        refreshAudioRouteTelemetry(); setupAudioEngineGraph(); registerRemoteCommands()
        routeObserver = NotificationCenter.default.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] _ in Task { @MainActor [weak self] in self?.refreshAudioRouteTelemetry() } }
        let t = Timer(timeInterval: 1.0 / 15.0, repeats: true) { [weak self] _ in Task { @MainActor [weak self] in self?.tick() } }; RunLoop.main.add(t, forMode: .common); playbackTimer = t
    }
    deinit {
        playbackTimer?.invalidate(); if let routeObserver { NotificationCenter.default.removeObserver(routeObserver) }; if let playerEndObserver { NotificationCenter.default.removeObserver(playerEndObserver) }
        remoteCommandTargets.forEach { $0.command.removeTarget($0.token) }; audioEngine?.stop(); renderState.setPlaying(false)
    }

    func loadTrack(_ track: SitaraTrack, resolvedStreamURL: URL? = nil, autoPlay: Bool) {
        currentTrack = track; currentTrackLiked = false; didEmitTrackEnded = false; positionSec = 0; lastFallbackTickDate = Date(); tearDownStreamPlayer(); releaseActiveLocalDecoder()
        let trackDur = max(0, track.durationSec); durationSec = trackDur
        if let u = resolvedStreamURL, !u.isFileURL { loadStreamPlayer(url: u, autoPlay: autoPlay) }
        else if let l = (resolvedStreamURL?.isFileURL == true ? resolvedStreamURL : nil) ?? track.localFileURL { prepareLocalFilePlayback(url: l, track: track, autoPlay: autoPlay) }
        else { let d = trackDur > 0 ? trackDur : 214.0; durationSec = d; renderState.configureSynth(config: SynthConfig(track: track), durationSec: d); renderState.applySettings(settings); if autoPlay { play() } else { pause() } }
        syncNowPlaying(track: track, liked: false)
    }
    func play() {
        guard let track = currentTrack else { return }; if didEmitTrackEnded || (durationSec > 0 && positionSec >= durationSec - 0.05) { seek(to: 0) }; didEmitTrackEnded = false; lastFallbackTickDate = Date()
        if let p = activeStreamPlayer { isPlaying = true; p.volume = effectiveOutputGain(); p.playImmediately(atRate: max(0.25, settings.speed)) }
        else { _ = try? AVAudioSession.sharedInstance().setActive(true); ensureEngineStarted(); renderState.setPlaying(true); isPlaying = true }
        syncNowPlaying(track: track, liked: currentTrackLiked)
    }
    func pause() { activeStreamPlayer?.pause(); renderState.setPlaying(false); isPlaying = false; lastFallbackTickDate = Date(); syncNowPlaying(track: nil, liked: currentTrackLiked) }
    func togglePlayPause() { isPlaying ? pause() : play() }
    func seek(to seconds: Double) {
        let c = durationSec > 0 ? max(0, min(durationSec, seconds)) : max(0, seconds); positionSec = c; didEmitTrackEnded = false; lastFallbackTickDate = Date()
        if let p = activeStreamPlayer { p.seek(to: CMTime(seconds: c, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero) }
        else if let dec = activeDecodeSession { scheduleLocalChunkFill(decoder: dec, targetSeekSec: c, generation: renderState.beginSeek(to: c)) } else { _ = renderState.beginSeek(to: c) }
        syncNowPlaying(track: nil, liked: currentTrackLiked)
    }
    func applySettings(_ settings: AudioEngineSettings) { self.settings = settings; renderState.applySettings(settings); if let p = activeStreamPlayer { p.volume = effectiveOutputGain(); if isPlaying { p.rate = max(0.25, settings.speed) } }; syncNowPlaying(track: nil, liked: currentTrackLiked) }
    func setSleepTimer(seconds: TimeInterval?) { if let seconds, seconds > 0 { sleepDeadline = Date().addingTimeInterval(seconds); sleepRemainingSec = Int(ceil(seconds)) } else { sleepDeadline = nil; sleepRemainingSec = nil }; sleepGain = 1.0; renderState.setSleepGain(1.0); activeStreamPlayer?.volume = effectiveOutputGain() }
    func updateNowPlayingMetadata(track: SitaraTrack, liked: Bool) { syncNowPlaying(track: track, liked: liked) }

    private func syncNowPlaying(track: SitaraTrack?, liked: Bool) {
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        if let track {
            currentTrackLiked = liked; info[MPMediaItemPropertyTitle] = track.title; info[MPMediaItemPropertyArtist] = track.artist; info[MPMediaItemPropertyAlbumTitle] = track.album
            if let a = track.coverAsset, !a.isEmpty, let img = UIImage(named: a), let png = img.pngData() { info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: img.size) { _ in UIImage(data: png) ?? UIImage() } }; MPRemoteCommandCenter.shared().likeCommand.isActive = liked
        }
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = positionSec; info[MPNowPlayingInfoPropertyPlaybackRate] = isPlaying ? Double(settings.speed) : 0.0; info[MPNowPlayingInfoPropertyDefaultPlaybackRate] = 1.0
        let dur = track.map { durationSec > 0 ? durationSec : $0.durationSec } ?? durationSec; if dur > 0 { info[MPMediaItemPropertyPlaybackDuration] = dur }; MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
    private func refreshAudioRouteTelemetry() {
        let s = AVAudioSession.sharedInstance(); let hw = Int(s.sampleRate.rounded()); let rate = hw >= 8_000 ? hw : 48_000; let out = s.currentRoute.outputs.first; let pt = out?.portType; let isDac = pt == .usbAudio
        let fb = isDac ? "USB DAC" : (pt == .bluetoothA2DP || pt == .bluetoothHFP || pt == .bluetoothLE) ? "Bluetooth Audio" : (pt == .headphones || pt == .lineOut) ? "Wired Headphones" : pt == .airPlay ? "AirPlay" : (pt == .HDMI || pt == .carAudio) ? "External Output" : "Built-in Speaker"
        let routeName = (out?.portName ?? "").nonEmpty ?? fb
        telemetry.sampleRateHz = rate; telemetry.outputRouteLabel = routeName; telemetry.isHardwareDac = isDac
        if outputSampleRateHz != rate { outputSampleRateHz = rate }
        if outputRouteLabel != routeName { outputRouteLabel = routeName }
        if isHardwareDac != isDac { isHardwareDac = isDac }
        renderState.setSampleRate(Double(rate))
    }
    private func setupAudioEngineGraph() {
        let e = AVAudioEngine(); let outR = e.outputNode.outputFormat(forBus: 0).sampleRate; let sessR = AVAudioSession.sharedInstance().sampleRate; let rate = outR >= 8_000 ? outR : (sessR >= 8_000 ? sessR : 48_000); renderState.setSampleRate(rate)
        guard let fmt = AVAudioFormat(standardFormatWithSampleRate: rate, channels: 2) else { audioEngine = e; return }; let state = renderState
        let node = AVAudioSourceNode(format: fmt) { _, _, fc, abl -> OSStatus in state.renderAudio(frameCount: Int(fc), sampleRate: rate, audioBufferList: abl); return noErr }; e.attach(node); e.connect(node, to: e.mainMixerNode, format: fmt); audioEngine = e; sourceNode = node
    }
    private func ensureEngineStarted() { guard let e = audioEngine else { return }; if e.isRunning { engineRunning = true; return }; do { try e.start(); engineRunning = true } catch { engineRunning = false } }
    private func prepareLocalFilePlayback(url: URL, track: SitaraTrack, autoPlay: Bool) {
        let acc = url.startAccessingSecurityScopedResource(); if acc { activeSecurityScopedURL = url }; let sr = Double(max(8_000, telemetry.sampleRateHz))
        do { let dec = try LocalPcmDecoder(url: url, targetSampleRate: sr); activeDecodeSession = dec; durationSec = dec.durationSec > 0 ? dec.durationSec : max(0, track.durationSec); let gen = renderState.configureLocalPcm(totalTargetFrames: dec.totalTargetFrames, durationSec: durationSec, sampleRate: sr); renderState.applySettings(settings); scheduleLocalChunkFill(decoder: dec, targetSeekSec: nil, generation: gen); if autoPlay { play() } else { pause() } }
        catch { if acc { url.stopAccessingSecurityScopedResource(); activeSecurityScopedURL = nil }; loadStreamPlayer(url: url, autoPlay: autoPlay) }
    }
    private func scheduleLocalChunkFill(decoder: LocalPcmDecoder, targetSeekSec: Double?, generation: UInt64) {
        guard inFlightDecodeJobs == 0 || targetSeekSec != nil else { return }; inFlightDecodeJobs += 1; let state = renderState
        decodeQueue.async { [weak self] in
            defer { Task { @MainActor [weak self] in self?.inFlightDecodeJobs = max(0, (self?.inFlightDecodeJobs ?? 1) - 1) } }
            guard state.currentPcmGeneration() == generation else { return }; if let s = targetSeekSec { decoder.seek(toSeconds: s) }
            var batch: [AudioRenderState.PcmChunk] = []; var eof = false; for _ in 0..<4 { if state.currentPcmGeneration() != generation { break }; if let c = decoder.readNextChunk(generation: generation) { batch.append(c) } else { eof = true; break } }; state.appendPcmChunks(batch, generation: generation, reachedEOF: eof)
        }
    }
    private func releaseActiveLocalDecoder() { activeDecodeSession = nil; inFlightDecodeJobs = 0; activeSecurityScopedURL?.stopAccessingSecurityScopedResource(); activeSecurityScopedURL = nil }
    private func loadStreamPlayer(url: URL, autoPlay: Bool) {
        renderState.configureIdle(); let item = AVPlayerItem(url: url); let p = AVPlayer(playerItem: item); p.automaticallyWaitsToMinimizeStalling = true; p.volume = effectiveOutputGain(); activeStreamPlayer = p
        playerTimeObserver = p.addPeriodicTimeObserver(forInterval: CMTime(seconds: 1.0 / 15.0, preferredTimescale: 600), queue: .main) { [weak self] t in Task { @MainActor [weak self] in self?.handleStreamPlayerTick(time: t) } }
        playerEndObserver = NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: item, queue: .main) { [weak self] _ in Task { @MainActor [weak self] in self?.handleStreamPlayerEnded() } }; if autoPlay { play() } else { pause() }
    }
    private func handleStreamPlayerTick(time: CMTime) {
        guard let p = activeStreamPlayer else { return }; if let item = p.currentItem { let dur = CMTimeGetSeconds(item.duration); if dur.isFinite, dur > 0, abs(dur - durationSec) > 0.25 { durationSec = dur } }
        let pos = CMTimeGetSeconds(time); if pos.isFinite, pos >= 0 { positionSec = pos }; if isPlaying, let a = settings.loopASec, let b = settings.loopBSec, b > a, positionSec >= b { seek(to: a) }
    }
    private func handleStreamPlayerEnded() { guard !didEmitTrackEnded else { return }; if let a = settings.loopASec, let b = settings.loopBSec, b > a { seek(to: a); play(); return }; didEmitTrackEnded = true; isPlaying = false; onTrackEnded?() }
    private func tearDownStreamPlayer() { if let p = activeStreamPlayer { p.pause(); if let o = playerTimeObserver { p.removeTimeObserver(o) } }; playerTimeObserver = nil; if let e = playerEndObserver { NotificationCenter.default.removeObserver(e); playerEndObserver = nil }; activeStreamPlayer = nil }
    private func tick() {
        updateSleepTimerState(); if activeStreamPlayer != nil { updateStreamTelemetryPulse(); return }
        let now = Date(); let dt = min(0.25, max(0.001, now.timeIntervalSince(lastFallbackTickDate ?? now))); lastFallbackTickDate = now
        if isPlaying { let n = DispatchTime.now().uptimeNanoseconds; let l = renderState.lastRenderTimestampNanos(); if !(engineRunning && l > 0 && n >= l && (n - l) < 250_000_000) { renderState.processFallbackTick(dt: dt) } }
        let snap = renderState.readSnapshot(base: telemetry); positionSec = snap.positionSec
        if let dec = activeDecodeSession { if let req = snap.pendingSeekRequest, req.generation == snap.pcmGeneration { scheduleLocalChunkFill(decoder: dec, targetSeekSec: req.sec, generation: req.generation) } else if snap.needsMoreChunks && !snap.pcmEndReachedByDecoder { scheduleLocalChunkFill(decoder: dec, targetSeekSec: nil, generation: snap.pcmGeneration) } }
        telemetry = snap.telemetry
        if detectedCamelotKey != snap.telemetry.camelotKey { detectedCamelotKey = snap.telemetry.camelotKey }
        if snap.reachedEnd && !didEmitTrackEnded { didEmitTrackEnded = true; isPlaying = false; syncNowPlaying(track: nil, liked: currentTrackLiked); onTrackEnded?() } else if !isPlaying { decayIdleVisualizerIfNeeded() }
    }
    private func updateStreamTelemetryPulse() {
        guard isPlaying else { decayIdleVisualizerIfNeeded(); return }; streamVisualizerPhase += 0.28; let base: Float = settings.muted ? 0.02 : max(0.08, min(0.55, settings.volume * sleepGain * 0.45))
        let bands: [Float] = (0..<24).map { i in let ph = streamVisualizerPhase + Double(i) * 0.42; return max(0.04, min(0.95, base * (0.45 + Float(0.5 + 0.5 * sin(ph) * cos(ph * 0.37)) * 0.9) * (1.0 - Float(i) * 0.022))) }
        telemetry.bands = bands; telemetry.bassEnergy = bands.prefix(7).reduce(0, +) / 7.0; telemetry.midEnergy = bands.dropFirst(7).prefix(10).reduce(0, +) / 10.0; telemetry.trebleEnergy = bands.suffix(7).reduce(0, +) / 7.0; telemetry.rms = base * 0.65; telemetry.lufs = settings.muted ? -70 : -16.5 + (settings.volume - 0.85) * 12.0; telemetry.truePeakDb = settings.muted ? -96 : -1.2
    }
    private func decayIdleVisualizerIfNeeded() { guard telemetry.rms > 0.002 else { return }; telemetry.bands = telemetry.bands.map { max(0, $0 * 0.62) }; telemetry.bassEnergy *= 0.62; telemetry.midEnergy *= 0.62; telemetry.trebleEnergy *= 0.62; telemetry.rms *= 0.55; if telemetry.rms <= 0.002 { telemetry.rms = 0; telemetry.lufs = -70; telemetry.truePeakDb = -96 } }
    private func updateSleepTimerState() {
        guard let dl = sleepDeadline else { return }; let rem = dl.timeIntervalSinceNow
        if rem <= 0 { sleepDeadline = nil; sleepRemainingSec = nil; sleepGain = 1.0; renderState.setSleepGain(1.0); if isPlaying { pause() }; activeStreamPlayer?.volume = effectiveOutputGain(); return }
        sleepRemainingSec = Int(ceil(rem)); sleepGain = rem <= 8.0 ? Float(max(0.0001, rem / 8.0)) : 1.0; renderState.setSleepGain(sleepGain); activeStreamPlayer?.volume = effectiveOutputGain()
    }
    private func effectiveOutputGain() -> Float { settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain }
    private func registerRemoteCommands() {
        let c = MPRemoteCommandCenter.shared(); bindRemote(c.playCommand) { $0.play() }; bindRemote(c.pauseCommand) { $0.pause() }; bindRemote(c.togglePlayPauseCommand) { $0.togglePlayPause() }
        bindRemote(c.nextTrackCommand) { ($0.onRemoteNext ?? $0.onTrackEnded)?() }; bindRemote(c.previousTrackCommand) { if $0.positionSec > 3.0 { $0.seek(to: 0) } else if let p = $0.onRemotePrevious { p() } else { $0.seek(to: 0) } }
        c.changePlaybackPositionCommand.isEnabled = true; let tok = c.changePlaybackPositionCommand.addTarget { [weak self] ev in guard let pos = (ev as? MPChangePlaybackPositionCommandEvent)?.positionTime else { return .commandFailed }; Task { @MainActor [weak self] in self?.seek(to: pos) }; return .success }; remoteCommandTargets.append((c.changePlaybackPositionCommand, tok))
    }
    private func bindRemote(_ cmd: MPRemoteCommand, _ act: @escaping @MainActor (SitaraAudioEngine) -> Void) { cmd.isEnabled = true; let tok = cmd.addTarget { [weak self] _ in Task { @MainActor [weak self] in if let self { act(self) } }; return .success }; remoteCommandTargets.append((cmd, tok)) }
}

private final class AudioRenderState: @unchecked Sendable {
    struct PcmChunk { let startFrame: Int64; let frameCount: Int; let buffer: AVAudioPCMBuffer; let generation: UInt64 }
    struct Snapshot { let positionSec: Double; let reachedEnd: Bool; let telemetry: LiveAudioTelemetry; let needsMoreChunks: Bool; let pcmEndReachedByDecoder: Bool; let pcmGeneration: UInt64; let pendingSeekRequest: (sec: Double, generation: UInt64)? }
    private enum SourceMode { case none, synth(SynthConfig), pcmFile }
    private static let scratchFrames = 8_192; private static let sineLut: [Double] = (0...1024).map { sin(2.0 * Double.pi * Double($0) / 1024.0) }
    private let lock = OSAllocatedUnfairLock(); private let dsp = SitaraStudioDspBridge(); private let analyzer = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
    private var settings = AudioEngineSettings(); private var live = LiveAudioTelemetry(); private var sleepGain: Float = 1; private var isPlaying = false; private var reachedEnd = false; private var pcmEndReachedByDecoder = false
    private var sampleRateHz = 48_000.0; private var positionSec = 0.0; private var durationSec = 0.0; private var pcmFrameCursor = 0.0; private var lastRenderUptimeNs: UInt64 = 0
    private var pcmGeneration: UInt64 = 1; private var pcmTotalTargetFrames: Int64 = 0; private var pcmActiveChunkIdx = 0; private var mode: SourceMode = .none; private var synthState = SynthVoiceState()
    private var pcmChunks: [PcmChunk] = []; private var pendingSeekRequest: (sec: Double, generation: UInt64)?; private var interleavedScratch = [Float](repeating: 0, count: scratchFrames * 2); private var camelotBytes = [UInt8](repeating: 0, count: 16)

    func setSampleRate(_ r: Double) { lock.withLock { sampleRateHz = max(8_000, r) } }; func setPlaying(_ p: Bool) { lock.withLock { isPlaying = p } }
    func setSleepGain(_ g: Float) { lock.withLock { sleepGain = max(0, min(1, g)) } }; func currentPcmGeneration() -> UInt64 { lock.withLock { pcmGeneration } }; func lastRenderTimestampNanos() -> UInt64 { lock.withLock { lastRenderUptimeNs } }
    func applySettings(_ s: AudioEngineSettings) { lock.withLock { var n = s; if n.bandsDb.count != 10 { n.bandsDb = (0..<10).map { $0 < n.bandsDb.count ? n.bandsDb[$0] : 0 } }; settings = n } }
    func configureIdle() { lock.withLock { isPlaying = false; resetLocked(.none, duration: 0) } }
    func configureSynth(config: SynthConfig, durationSec: Double) { lock.withLock { resetLocked(.synth(config), duration: max(1, durationSec)); synthState = SynthVoiceState(); live = LiveAudioTelemetry() } }
    func configureLocalPcm(totalTargetFrames: Int64, durationSec: Double, sampleRate: Double) -> UInt64 { lock.withLock { sampleRateHz = max(8_000, sampleRate); resetLocked(.pcmFile, duration: durationSec); pcmFrameCursor = 0; pcmTotalTargetFrames = max(0, totalTargetFrames); pcmGeneration &+= 1; pcmEndReachedByDecoder = false; live = LiveAudioTelemetry(); return pcmGeneration } }
    private func resetLocked(_ m: SourceMode, duration: Double) { mode = m; durationSec = max(0, duration); positionSec = 0; reachedEnd = false; pcmActiveChunkIdx = 0; pcmChunks.removeAll(); pendingSeekRequest = nil; dsp.reset(); analyzer.reset() }
    func beginSeek(to s: Double) -> UInt64 { lock.withLock { positionSec = durationSec > 0 ? max(0, min(durationSec, s)) : max(0, s); reachedEnd = false; if case .pcmFile = mode { syncPcmCursorToPositionLocked(sampleRate: sampleRateHz) }; return pcmGeneration } }
    func appendPcmChunks(_ chunks: [PcmChunk], generation: UInt64, reachedEOF: Bool) { lock.withLock { guard generation == pcmGeneration else { return }; if pendingSeekRequest?.generation == generation { pendingSeekRequest = nil }; pcmChunks.append(contentsOf: chunks); if reachedEOF { pcmEndReachedByDecoder = true } } }

    func readSnapshot(base: LiveAudioTelemetry) -> Snapshot {
        lock.withLock {
            if case .pcmFile = mode { pruneConsumedChunksLocked(sampleRate: sampleRateHz) }
            let buf = pcmChunks.last.map { max(0, ($0.startFrame + Int64($0.frameCount)) - Int64(pcmFrameCursor)) } ?? 0; var more = false; if case .pcmFile = mode { more = !pcmEndReachedByDecoder && buf < Int64(sampleRateHz * 2.0) }
            var merged = live; merged.sampleRateHz = base.sampleRateHz; merged.outputRouteLabel = base.outputRouteLabel; merged.isHardwareDac = base.isHardwareDac
            return Snapshot(positionSec: positionSec, reachedEnd: reachedEnd, telemetry: merged, needsMoreChunks: more, pcmEndReachedByDecoder: pcmEndReachedByDecoder, pcmGeneration: pcmGeneration, pendingSeekRequest: pendingSeekRequest)
        }
    }
    func renderAudio(frameCount: Int, sampleRate: Double, audioBufferList: UnsafeMutablePointer<AudioBufferList>) {
        let abl = UnsafeMutableAudioBufferListPointer(audioBufferList); guard frameCount > 0 else { return }
        lock.withLock {
            lastRenderUptimeNs = DispatchTime.now().uptimeNanoseconds; sampleRateHz = max(8_000, sampleRate); let gain = settings.muted ? 0 : max(0, min(1, settings.volume)) * sleepGain; var off = 0
            while off < frameCount { let s = min(frameCount - off, Self.scratchFrames); if isPlaying, synthesizeAndProcessFramesLocked(frameCount: s, sampleRate: sampleRateHz) { writeInterleavedScratch(to: abl, frameOffset: off, frameCount: s, gain: gain) } else { zeroOutputBuffers(abl, frameOffset: off, frameCount: s) }; off += s }
        }
    }
    func processFallbackTick(dt: Double) { lock.withLock { guard isPlaying else { return }; _ = synthesizeAndProcessFramesLocked(frameCount: max(256, min(4_096, Int((dt * sampleRateHz).rounded()))), sampleRate: sampleRateHz) } }

    private func synthesizeAndProcessFramesLocked(frameCount: Int, sampleRate: Double) -> Bool {
        let needed = min(frameCount, Self.scratchFrames) * 2
        switch mode {
        case .none: return false
        case .synth(let c): renderSynthLocked(config: c, frameCount: needed / 2, sampleRate: sampleRate)
        case .pcmFile: renderLocalPcmLocked(frameCount: needed / 2, sampleRate: sampleRate)
        }
        let srU32 = UInt32(max(8_000, min(384_000, Int(sampleRate.rounded()))))
        interleavedScratch.withUnsafeMutableBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return }
            if !settings.pureBypass { dsp.process(interleavedStereo: ptr, sampleCount: needed, sampleRate: srU32, bandsDb: settings.bandsDb, preampDb: settings.preampDb, spatialWidth: settings.spatialWidth, bassWarmth: settings.bassWarmth, vocalCut: settings.vocalCut, crossfeedStrength: settings.crossfeedStrength, eqEnabled: settings.eqEnabled) }
            if analyzer.feed(interleavedFloatSamples: ptr, count: needed, channels: 2, sampleRate: srU32) {
                live.bands.withUnsafeMutableBufferPointer { if let p = $0.baseAddress { _ = analyzer.copyBands(into: p, capacity: 24) } }
                let cl = camelotBytes.withUnsafeMutableBufferPointer { $0.baseAddress.map { analyzer.copyCamelotKey(into: $0, capacity: 16) } ?? 0 }
                live.camelotKey = cl > 0 ? String(decoding: camelotBytes[..<min(cl, camelotBytes.count)], as: UTF8.self) : ""
                let m = analyzer.metrics(); live.bassEnergy = m.bass; live.midEnergy = m.mid; live.trebleEnergy = m.treble; live.rms = m.rms; live.lufs = m.lufs; live.truePeakDb = analyzer.truePeakDb(); live.bpmEstimate = analyzer.bpm()
            }
        }; return true
    }
    @inline(__always) private func lutSin(_ phase: Double) -> Double { let p = (phase - floor(phase)) * 1024.0; let i = Int(p); return Self.sineLut[i] + (Self.sineLut[i + 1] - Self.sineLut[i]) * (p - Double(i)) }
    private func renderSynthLocked(config: SynthConfig, frameCount: Int, sampleRate: Double) {
        let speed = Double(max(0.25, min(3.0, settings.speed))); let invSr = 1.0 / sampleRate; let stepDur = (60.0 / (config.bpm * speed)) * 0.5
        for f in 0..<frameCount {
            let si = Int(floor(synthState.musicElapsedSec / max(0.05, stepDur))); if si != synthState.currentStepIdx { synthState.currentStepIdx = si; synthState.stepElapsedSec = 0; if si % 8 == 0 { synthState.chordChangeSec = 0 } }
            let chord = config.chordsHz[(si / 8) % config.chordsHz.count]; let arpF = config.scaleHz[abs(config.arpPattern[si % config.arpPattern.count]) % config.scaleHz.count]
            var left = 0.0; var right = 0.0; let padEnv = env(synthState.chordChangeSec, 0.12, max(0.5, stepDur * 7.6))
            for v in 0..<min(4, chord.count) { synthState.chordPhases[v] = adv(synthState.chordPhases[v], chord[v] * invSr); let o = wave(synthState.chordPhases[v], v % 2 == 0 ? .sine : config.wave); let pan = 0.35 + Double(v) * 0.10; left += o * padEnv * 0.08 * (1.0 - pan * 0.35); right += o * padEnv * 0.08 * (0.65 + pan * 0.35) }
            if si % 2 == 0 { let be = env(synthState.stepElapsedSec, 0.018, stepDur * 1.9); synthState.bassPhase = adv(synthState.bassPhase, chord[0] * 0.5 * invSr); let b = lutSin(synthState.bassPhase) * be * 0.17; left += b; right += b }
            let ae = env(synthState.stepElapsedSec, 0.012, stepDur * 0.92); synthState.arpPhase = adv(synthState.arpPhase, arpF * invSr); let a = wave(synthState.arpPhase, config.wave) * ae * 0.11; let ap = si % 2 == 0 ? 0.42 : 0.58; left += a * (1 - ap * 0.3); right += a * (0.7 + ap * 0.3)
            if si % 2 == 1, synthState.stepElapsedSec < 0.036 { let he = 1.0 - (synthState.stepElapsedSec / 0.036); synthState.hatPhase = adv(synthState.hatPhase, 4_200.0 * invSr); let h = lutSin(synthState.hatPhase) * he * he * 0.025; left += h * 0.85; right += h * 1.15 }
            interleavedScratch[f * 2] = Float(max(-0.92, min(0.92, left))); interleavedScratch[f * 2 + 1] = Float(max(-0.92, min(0.92, right)))
            synthState.stepElapsedSec += invSr; synthState.chordChangeSec += invSr; synthState.musicElapsedSec += invSr; positionSec += invSr * speed
            if advanceLoopOrEndLocked(isPcm: false, sampleRate: sampleRate) { zeroTail(f + 1, frameCount); break }
        }
    }
    private func renderLocalPcmLocked(frameCount: Int, sampleRate: Double) {
        let speed = Double(max(0.25, min(3.0, settings.speed)))
        for f in 0..<frameCount {
            let cur = Int64(floor(pcmFrameCursor)); let frac = Float(pcmFrameCursor - Double(cur))
            if let pair = samplePcmChunksLocked(frameIndex: cur, frac: frac) { interleavedScratch[f * 2] = pair.0; interleavedScratch[f * 2 + 1] = pair.1; pcmFrameCursor += speed; positionSec = pcmFrameCursor / sampleRate; if advanceLoopOrEndLocked(isPcm: true, sampleRate: sampleRate) { zeroTail(f + 1, frameCount); break } }
            else { zeroTail(f, frameCount); if pcmEndReachedByDecoder { if let a = settings.loopASec, let b = settings.loopBSec, b > a { positionSec = max(0, a); syncPcmCursorToPositionLocked(sampleRate: sampleRate) } else { reachedEnd = true; isPlaying = false } }; break }
        }
    }
    private func advanceLoopOrEndLocked(isPcm: Bool, sampleRate: Double) -> Bool {
        if let a = settings.loopASec, let b = settings.loopBSec, b > a, positionSec >= b { positionSec = max(0, a); if isPcm { syncPcmCursorToPositionLocked(sampleRate: sampleRate) }; return false }
        if durationSec > 0, positionSec >= durationSec { positionSec = durationSec; reachedEnd = true; isPlaying = false; return true }; return false
    }
    private func syncPcmCursorToPositionLocked(sampleRate: Double) {
        let t = positionSec * sampleRate; pcmFrameCursor = t
        if let idx = pcmChunks.firstIndex(where: { t >= Double($0.startFrame) && t < Double($0.startFrame + Int64($0.frameCount)) }) { pcmActiveChunkIdx = idx }
        else { pcmGeneration &+= 1; pcmActiveChunkIdx = 0; pcmChunks.removeAll(keepingCapacity: true); pcmEndReachedByDecoder = false; pendingSeekRequest = (positionSec, pcmGeneration) }
    }
    private func samplePcmChunksLocked(frameIndex: Int64, frac: Float) -> (Float, Float)? {
        guard !pcmChunks.isEmpty else { return nil }; var idx = min(max(0, pcmActiveChunkIdx), pcmChunks.count - 1); if frameIndex < pcmChunks[idx].startFrame { idx = 0 }
        while idx < pcmChunks.count {
            let c = pcmChunks[idx]; let local = Int(frameIndex - c.startFrame); if local >= c.frameCount { idx += 1; continue }
            guard local >= 0, let ch = c.buffer.floatChannelData else { return nil }; pcmActiveChunkIdx = idx
            let lp = ch[0]; let rp = c.buffer.format.channelCount > 1 ? ch[1] : ch[0]; let l0 = lp[local]; let r0 = rp[local]; if frac < 0.0001 { return (l0, r0) }
            var l1 = l0; var r1 = r0; if local + 1 < c.frameCount { l1 = lp[local + 1]; r1 = rp[local + 1] }
            else if idx + 1 < pcmChunks.count, pcmChunks[idx + 1].startFrame == c.startFrame + Int64(c.frameCount), pcmChunks[idx + 1].frameCount > 0, let nch = pcmChunks[idx + 1].buffer.floatChannelData { l1 = nch[0][0]; r1 = (pcmChunks[idx + 1].buffer.format.channelCount > 1 ? nch[1] : nch[0])[0] }
            return (l0 + (l1 - l0) * frac, r0 + (r1 - r0) * frac)
        }; return nil
    }
    private func pruneConsumedChunksLocked(sampleRate: Double) { let base = settings.loopBSec != nil ? min(Int64(pcmFrameCursor), Int64(max(0, settings.loopASec ?? 0) * sampleRate)) : Int64(pcmFrameCursor); let ret = base - 16_384; var rem = 0; while let f = pcmChunks.first, (f.startFrame + Int64(f.frameCount)) < ret { pcmChunks.removeFirst(); rem += 1 }; if rem > 0 { pcmActiveChunkIdx = max(0, pcmActiveChunkIdx - rem) } }
    private func zeroTail(_ from: Int, _ to: Int) { if from < to { for i in (from * 2)..<(to * 2) { interleavedScratch[i] = 0 } } }
    private func writeInterleavedScratch(to abl: UnsafeMutableAudioBufferListPointer, frameOffset: Int, frameCount: Int, gain: Float) {
        if abl.count >= 2, let l = abl[0].mData?.assumingMemoryBound(to: Float.self), let r = abl[1].mData?.assumingMemoryBound(to: Float.self) { for f in 0..<frameCount { l[frameOffset + f] = interleavedScratch[f * 2] * gain; r[frameOffset + f] = interleavedScratch[f * 2 + 1] * gain } }
        else if abl.count == 1, let d = abl[0].mData?.assumingMemoryBound(to: Float.self) { if abl[0].mNumberChannels >= 2 { let b = frameOffset * 2; for i in 0..<(frameCount * 2) { d[b + i] = interleavedScratch[i] * gain } } else { for f in 0..<frameCount { d[frameOffset + f] = 0.5 * (interleavedScratch[f * 2] + interleavedScratch[f * 2 + 1]) * gain } } }
    }
    private func zeroOutputBuffers(_ abl: UnsafeMutableAudioBufferListPointer, frameOffset: Int, frameCount: Int) { for i in 0..<abl.count { guard let p = abl[i].mData?.assumingMemoryBound(to: Float.self) else { continue }; let ch = max(1, Int(abl[i].mNumberChannels)); p.advanced(by: frameOffset * ch).initialize(repeating: 0, count: frameCount * ch) } }
    @inline(__always) private func adv(_ p: Double, _ inc: Double) -> Double { let n = p + inc; return n >= 1.0 ? n - floor(n) : n }
    @inline(__always) private func env(_ el: Double, _ a: Double, _ d: Double) -> Double { if el < 0 { return 0 }; if el < a { return el / max(0.001, a) }; let dec = (el - a) / max(0.02, d); return dec >= 1.0 ? 0.0 : exp(-3.4 * dec) * (1.0 - dec) }
    @inline(__always) private func wave(_ p: Double, _ k: SynthWaveform) -> Double {
        switch k {
        case .sine: lutSin(p)
        case .triangle: (p < 0.5 ? (4 * p - 1) : (3 - 4 * p)) * 0.85 + 0.15 * lutSin(p)
        case .sawtooth: { let x = (2 * p - 1) * 1.4; return (x * (27 + x * x) / (27 + 9 * x * x)) * 0.65 }()
        case .square: (p < 0.5 ? 1 : -1) * 0.35 + 0.65 * lutSin(p)
        }
    }
}
private enum SynthWaveform { case sine, triangle, sawtooth, square; init(_ r: String) { self = (["triangle": .triangle, "sawtooth": .sawtooth, "saw": .sawtooth, "square": .square] as [String: Self])[r.lowercased()] ?? .sine } }
private struct SynthConfig {
    let bpm: Double; let wave: SynthWaveform; let scaleHz: [Double]; let chordsHz: [[Double]]; let arpPattern: [Int]
    init(track: SitaraTrack) {
        bpm = max(50, min(220, track.bpm > 0 ? track.bpm : 112)); wave = SynthWaveform(track.waveKind); let s = track.scaleHz.filter { $0.isFinite && $0 > 20 }; scaleHz = s.isEmpty ? [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33] : s
        let c = track.chordsHz.map { $0.filter { $0.isFinite && $0 > 20 } }.filter { !$0.isEmpty }; chordsHz = c.isEmpty ? [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63]] : c; arpPattern = track.arpPattern.isEmpty ? [0, 2, 4, 6] : track.arpPattern
    }
}
private struct SynthVoiceState { var musicElapsedSec = 0.0; var stepElapsedSec = 0.0; var chordChangeSec = 0.0; var currentStepIdx = -1; var chordPhases = [0.0, 0, 0, 0]; var bassPhase = 0.0; var arpPhase = 0.0; var hatPhase = 0.0 }
private final class LocalPcmDecoder: @unchecked Sendable {
    private let audioFile: AVAudioFile; private let converter: AVAudioConverter; private let sourceFormat: AVAudioFormat; private let targetFormat: AVAudioFormat; private var nextTargetStartFrame: Int64 = 0; let durationSec: Double; let totalTargetFrames: Int64
    init(url: URL, targetSampleRate: Double) throws {
        let f = try AVAudioFile(forReading: url); let src = f.processingFormat; guard let dst = AVAudioFormat(standardFormatWithSampleRate: targetSampleRate, channels: 2), let conv = AVAudioConverter(from: src, to: dst) else { throw NSError(domain: "app.sitara.ios.audio", code: -1) }
        audioFile = f; sourceFormat = src; targetFormat = dst; converter = conv; let sec = Double(f.length) / max(1, src.sampleRate); durationSec = sec.isFinite && sec > 0 ? sec : 0; totalTargetFrames = Int64((durationSec * targetSampleRate).rounded())
    }
    func seek(toSeconds s: Double) { let c = max(0, min(durationSec, s)); audioFile.framePosition = max(0, min(audioFile.length, AVAudioFramePosition((c * max(1, sourceFormat.sampleRate)).rounded()))); converter.reset(); nextTargetStartFrame = Int64((c * targetFormat.sampleRate).rounded()) }
    func readNextChunk(generation: UInt64) -> AudioRenderState.PcmChunk? {
        guard let out = AVAudioPCMBuffer(pcmFormat: targetFormat, frameCapacity: 32_768), let rd = AVAudioPCMBuffer(pcmFormat: sourceFormat, frameCapacity: 8_192) else { return nil }; var eof = false; var err: NSError?; let file = audioFile
        let st = converter.convert(to: out, error: &err) { n, os in if eof { os.pointee = .endOfStream; return nil }; rd.frameLength = 0; guard (try? file.read(into: rd, frameCount: min(n, rd.frameCapacity))) != nil, rd.frameLength > 0 else { eof = true; os.pointee = .endOfStream; return nil }; os.pointee = .haveData; return rd }
        guard st != .error, err == nil, out.frameLength > 0 else { return nil }; let fr = Int(out.frameLength); let start = nextTargetStartFrame; nextTargetStartFrame += Int64(fr); return AudioRenderState.PcmChunk(startFrame: start, frameCount: fr, buffer: out, generation: generation)
    }
}

enum SitaraNet {
    static func url(_ base: String, query: [(String, String)] = []) -> URL? { guard var c = URLComponents(string: base) else { return nil }; if !query.isEmpty { c.queryItems = query.map { URLQueryItem(name: $0.0, value: $0.1) } }; return c.url }
    static func fetch(session: URLSession, url: URL, method: String = "GET", headers: [String: String] = [:], body: Data? = nil, timeout: TimeInterval = 15) async throws -> (Data, Int) {
        var r = URLRequest(url: url); r.httpMethod = method; r.timeoutInterval = timeout; r.setValue("application/json", forHTTPHeaderField: "Accept"); for (k, v) in headers { r.setValue(v, forHTTPHeaderField: k) }; if let body { r.httpBody = body }
        let (d, resp) = try await session.data(for: r); return (d, (resp as? HTTPURLResponse)?.statusCode ?? -1)
    }
    static func jsonDict(_ data: Data) -> [String: Any]? { try? JSONSerialization.jsonObject(with: data) as? [String: Any] }
    static func cleanArtist(_ raw: String) -> String { let t = raw.trimmingCharacters(in: .whitespacesAndNewlines); return t.hasSuffix(" - Topic") ? String(t.dropLast(8)).trimmingCharacters(in: .whitespacesAndNewlines) : t }
}
extension String { var nonEmpty: String? { isEmpty ? nil : self } }
private struct LruCache<Value> { private let limit = 128; private var map: [String: Value] = [:]; private var order: [String] = []; subscript(k: String) -> Value? { map[k] }; mutating func set(_ v: Value, forKey k: String) { if map[k] == nil { order.append(k) }; map[k] = v; while order.count > limit { map.removeValue(forKey: order.removeFirst()) } } }
enum YouTubeMusicClientError: LocalizedError, Sendable {
    case invalidVideoId(String), invalidRequestURL, invalidResponsePayload, noPlayableAudioStream, httpError(statusCode: Int, endpoint: String), unplayableStream(status: String, reason: String?)
    var errorDescription: String? {
        switch self {
        case .invalidVideoId(let r): "Invalid YouTube video identifier: \(r)"
        case .invalidRequestURL: "Could not construct YouTube Music API URL."
        case .invalidResponsePayload: "YouTube Music returned an unreadable JSON payload."
        case .httpError(let c, let e): "YouTube Music \(e) returned HTTP \(c)."
        case .unplayableStream(let s, let r): r.flatMap(\.nonEmpty).map { "YouTube stream unavailable (\(s)): \($0)" } ?? "YouTube stream unavailable (\(s))."
        case .noPlayableAudioStream: "No playable HTTPS audio stream found in YouTube player response."
        }
    }
}

actor YouTubeMusicClient {
    private static let base = "https://music.youtube.com/youtubei/v1"; private static let webVer = "1.20250101.01.00"; private static let iosVer = "20.10.4"
    private static let iosUA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"; private static let browserUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    private static let watchHosts: Set<String> = ["youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"]; private static let shortHosts: Set<String> = ["youtu.be", "www.youtu.be"]
    private let session: URLSession; private var visitorData: String?; init(session: URLSession = .shared) { self.session = session }
    func searchSongs(query: String) async throws -> [SitaraTrack] { let t = query.trimmingCharacters(in: .whitespacesAndNewlines); guard !t.isEmpty else { return [] }; if let id = Self.videoIdFromLink(t) { return [try await fetchSingleTrackDetails(videoId: id)] }; return Self.parseBrowseSongs(from: try await postWebRemix("search", ["context": webRemixContext(cc()), "query": t, "params": "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"])) }
    func trendingCharts(countryCode: String = "US") async throws -> [SitaraTrack] {
        let c = Self.normCC(countryCode); let d = try await postWebRemix("browse", ["context": webRemixContext(c), "browseId": "FEmusic_charts"]); let direct = Self.parseBrowseSongs(from: d); if !direct.isEmpty { return direct }
        guard let plId = Self.extractChartPlaylistBrowseId(from: d) else { return [] }; return Self.parseBrowseSongs(from: try await postWebRemix("browse", ["context": webRemixContext(c), "browseId": plId]))
    }
    func resolveAudioStream(videoId: String) async throws -> URL {
        let t = videoId.trimmingCharacters(in: .whitespacesAndNewlines); let id: String; if Self.isVid(t) { id = t } else if let p = Self.videoIdFromLink(t) { id = p } else { throw YouTubeMusicClientError.invalidVideoId(videoId) }
        return try Self.extractBestAudioStreamUrl(fromPlayerResponse: try await fetchPlayerResponse(videoId: id))
    }
    static func extractBestAudioStreamUrl(fromPlayerResponse data: Data) throws -> URL {
        guard let root = SitaraNet.jsonDict(data) else { throw YouTubeMusicClientError.invalidResponsePayload }
        if let p = pathDict(root, "playabilityStatus"), let s = p["status"] as? String, s.caseInsensitiveCompare("OK") != .orderedSame { throw YouTubeMusicClientError.unplayableStream(status: s, reason: p["reason"] as? String) }
        guard let st = pathDict(root, "streamingData") else { throw YouTubeMusicClientError.noPlayableAudioStream }
        for k in ["adaptiveFormats", "formats"] { if let best = pickBestAudioURL(from: st[k] as? [[String: Any]] ?? []) { return best } }
        if let hls = st["hlsManifestUrl"] as? String, hls.hasPrefix("https://"), let url = URL(string: hls) { return url }; throw YouTubeMusicClientError.noPlayableAudioStream
    }
    static func parseBrowseSongs(from data: Data) -> [SitaraTrack] {
        guard let root = SitaraNet.jsonDict(data) else { return [] }; var out: [SitaraTrack] = []; var seen = Set<String>()
        func add(_ t: SitaraTrack?) { guard let t, !t.id.isEmpty, seen.insert(t.id).inserted else { return }; out.append(t) }
        for sec in extractSectionLists(from: root) { parseSectionObject(sec, append: add) }; if out.isEmpty { walkItems(root, append: add) }; return out
    }
    static func videoIdFromLink(_ input: String) -> String? { input.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: .whitespacesAndNewlines).lazy.compactMap { $0.isEmpty ? nil : vidFromToken($0) }.first }
    private func fetchPlayerResponse(videoId: String) async throws -> Data { try await postJSON("player", ["context": ["client": ["clientName": "IOS", "clientVersion": Self.iosVer, "deviceMake": "Apple", "deviceModel": "iPhone16,2", "osName": "iOS", "osVersion": "18.3.1.22D72", "hl": langCode(), "gl": cc()]], "videoId": videoId, "cpn": Self.cpn(), "contentCheckOk": true, "racyCheckOk": true], ["User-Agent": Self.iosUA, "X-YouTube-Client-Name": "5", "X-YouTube-Client-Version": Self.iosVer]) }
    private func fetchSingleTrackDetails(videoId: String) async throws -> SitaraTrack {
        guard let r = SitaraNet.jsonDict(try await fetchPlayerResponse(videoId: videoId)) else { throw YouTubeMusicClientError.invalidResponsePayload }
        let d = Self.pathDict(r, "videoDetails") ?? [:]; let ti = (d["title"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty ?? "YouTube Track"
        return Self.ytTrack(videoId, ti, SitaraNet.cleanArtist(d["author"] as? String ?? "").nonEmpty ?? "YouTube Music", "YouTube Music", max(0, Double(d["lengthSeconds"] as? String ?? "") ?? 0), Self.largestArt(Self.pathArr(d, "thumbnail", "thumbnails") ?? []))
    }
    private func postWebRemix(_ ep: String, _ body: [String: Any]) async throws -> Data {
        var h = ["User-Agent": Self.browserUA, "Origin": "https://music.youtube.com", "Referer": "https://music.youtube.com/", "X-YouTube-Client-Name": "67", "X-YouTube-Client-Version": Self.webVer]; if let visitorData, !visitorData.isEmpty { h["X-Goog-Visitor-Id"] = visitorData }
        let d = try await postJSON(ep, body, h); if let v = (Self.pathDict(SitaraNet.jsonDict(d), "responseContext")?["visitorData"] as? String)?.nonEmpty { visitorData = v }; return d
    }
    private func postJSON(_ ep: String, _ body: [String: Any], _ headers: [String: String]) async throws -> Data {
        guard let url = URL(string: "\(Self.base)/\(ep)?prettyPrint=false") else { throw YouTubeMusicClientError.invalidRequestURL }; var h = headers; h["Content-Type"] = "application/json; charset=utf-8"
        let (data, st) = try await SitaraNet.fetch(session: session, url: url, method: "POST", headers: h, body: try JSONSerialization.data(withJSONObject: body), timeout: 15); guard (200...299).contains(st) else { throw YouTubeMusicClientError.httpError(statusCode: st, endpoint: ep) }; return data
    }
    private func webRemixContext(_ cc: String) -> [String: Any] { var c: [String: Any] = ["clientName": "WEB_REMIX", "clientVersion": Self.webVer, "hl": langCode(), "gl": cc]; if let visitorData, !visitorData.isEmpty { c["visitorData"] = visitorData }; return ["client": c] }
    private func langCode() -> String { Locale.current.language.languageCode?.identifier.nonEmpty ?? "en" }; private func cc() -> String { Self.normCC(Locale.current.region?.identifier ?? "US") }
    private static func normCC(_ c: String) -> String { let s = c.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(); return s.count == 2 ? s : "US" }
    private static func cpn() -> String { let ch = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"); return String((0..<16).compactMap { _ in ch.randomElement() }) }
    private static func pickBestAudioURL(from formats: [[String: Any]]) -> URL? {
        struct Cand { let url: URL; let br: Int; let rank: Int; let pref: Bool; let def: Bool; let pri: Bool }
        let items: [Cand] = formats.compactMap { f in
            guard let raw = f["url"] as? String, raw.hasPrefix("https://"), let url = URL(string: raw) else { return nil }; let ct = ((f["mimeType"] as? String ?? "").lowercased().split(separator: ";", maxSplits: 1).first.map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) }) ?? ""; guard ct.hasPrefix("audio/") else { return nil }
            let (rk, pr) = ct == "audio/webm" ? (2, true) : (ct == "audio/mp4" ? (1, true) : (0, false)); let tt = (f["audioTrackType"] as? String)?.uppercased() ?? ""; let avg = (f["averageBitrate"] as? NSNumber)?.intValue ?? 0; let br = avg > 0 ? avg : ((f["bitrate"] as? NSNumber)?.intValue ?? 0)
            return Cand(url: url, br: br, rank: rk, pref: pr, def: (pathDict(f, "audioTrack")?["audioIsDefault"] as? Bool) ?? true, pri: tt != "DUBBED" && tt != "DESCRIPTIVE")
        }
        guard !items.isEmpty else { return nil }; let pri = items.filter { $0.def && $0.pri }; let defs = items.filter(\.def); let pool = !pri.isEmpty ? pri : (!defs.isEmpty ? defs : items)
        return pool.max { ($0.pref != $1.pref) ? (!$0.pref && $1.pref) : ($0.br != $1.br ? $0.br < $1.br : $0.rank < $1.rank) }?.url
    }
    private static func pathVal<T>(_ root: Any?, _ path: [String]) -> T? { var cur: Any? = root; for k in path { guard let m = cur as? [String: Any] else { return nil }; cur = m[k] }; return cur as? T }
    private static func pathDict(_ r: Any?, _ p: String...) -> [String: Any]? { pathVal(r, p) }; private static func pathArr(_ r: Any?, _ p: String...) -> [[String: Any]]? { pathVal(r, p) }
    private static func extractSectionLists(from root: [String: Any]) -> [[String: Any]] {
        var secs: [[String: Any]] = []; if let c = pathDict(root, "contents") { for k in ["singleColumnBrowseResultsRenderer", "twoColumnBrowseResultsRenderer", "tabbedSearchResultsRenderer"] { secs += (pathArr(c, k, "tabs") ?? []).flatMap { pathArr($0, "tabRenderer", "content", "sectionListRenderer", "contents") ?? [] } }; secs += pathArr(c, "twoColumnBrowseResultsRenderer", "secondaryContents", "sectionListRenderer", "contents") ?? [] }
        if let cc = pathDict(root, "continuationContents") { secs += pathArr(cc, "sectionListContinuation", "contents") ?? []; if let s = pathDict(cc, "musicShelfContinuation") { secs.append(["musicShelfRenderer": s]) }; if let p = pathDict(cc, "musicPlaylistShelfContinuation") { secs.append(["musicPlaylistShelfRenderer": p]) } }; return secs
    }
    private static func parseSectionObject(_ sec: [String: Any], append: (SitaraTrack?) -> Void) {
        for k in ["musicShelfRenderer", "musicPlaylistShelfRenderer", "musicCarouselShelfRenderer"] { for i in pathArr(sec, k, "contents") ?? [] { parseItem(i, append: append) } }
        for i in pathArr(sec, "gridRenderer", "items") ?? [] { parseItem(i, append: append) }; for n in pathArr(sec, "itemSectionRenderer", "contents") ?? [] { parseSectionObject(n, append: append); parseItem(n, append: append) }
    }
    private static func parseItem(_ item: [String: Any], append: (SitaraTrack?) -> Void) { if let r = pathDict(item, "musicResponsiveListItemRenderer") { append(parseResp(r)) }; if let t = pathDict(item, "musicTwoRowItemRenderer") { append(parseTwoRow(t)) } }
    private static func walkItems(_ node: Any, append: (SitaraTrack?) -> Void) { if let m = node as? [String: Any] { parseItem(m, append: append); m.values.forEach { walkItems($0, append: append) } } else if let l = node as? [Any] { l.forEach { walkItems($0, append: append) } } }
    private static func parseResp(_ r: [String: Any]) -> SitaraTrack? {
        guard let vid = vidFromResp(r) else { return nil }
        let cols: [[[String: Any]]] = (r["flexColumns"] as? [[String: Any]] ?? []).map { let t = pathDict($0, "musicResponsiveListItemFlexColumnRenderer", "text"); return (t?["runs"] as? [[String: Any]]) ?? (t?["simpleText"] as? String).map { [["text": $0]] } ?? [] }
        let title = joinRuns(cols.first ?? []).trimmingCharacters(in: .whitespacesAndNewlines); guard !title.isEmpty else { return nil }
        let by = cols.count > 1 ? cols[1] : []; let artist = SitaraNet.cleanArtist(beforeSep(by)).nonEmpty ?? "YouTube Music"; var album = ""
        if cols.count > 2 { let th = cols[2]; album = (th.first { (pathDict($0, "navigationEndpoint", "browseEndpoint")?["browseId"] as? String)?.hasPrefix("MPREb_") == true }?["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines); if album.isEmpty { let cd = beforeSep(th).trimmingCharacters(in: .whitespacesAndNewlines); if !cd.isEmpty, parseClock(cd) == nil { album = cd } } }
        if album.isEmpty { album = afterSep(by).lazy.compactMap { let t = ($0["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines); return ((pathDict($0, "navigationEndpoint", "browseEndpoint")?["browseId"] as? String)?.hasPrefix("MPREb_") == true && !t.isEmpty) ? t : nil }.first ?? "YouTube Music" }
        var dur = durFromRuns(by); if dur <= 0 { for c in (r["fixedColumns"] as? [[String: Any]] ?? []) { let p = durFromRuns(pathArr(c, "musicResponsiveListItemFixedColumnRenderer", "text", "runs") ?? []); if p > 0 { dur = p; break } } }
        return ytTrack(vid, title, artist, album, dur, largestArt(pathArr(r, "thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails") ?? []))
    }
    private static func parseTwoRow(_ r: [String: Any]) -> SitaraTrack? {
        guard let vid = pathDict(r, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String, isVid(vid) else { return nil }; let ti = joinRuns(pathArr(r, "title", "runs") ?? []).trimmingCharacters(in: .whitespacesAndNewlines); guard !ti.isEmpty else { return nil }; let sr = pathArr(r, "subtitle", "runs") ?? []
        return ytTrack(vid, ti, SitaraNet.cleanArtist(beforeSep(sr)).nonEmpty ?? "YouTube Music", "YouTube Music", durFromRuns(sr), largestArt(pathArr(r, "thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails") ?? []))
    }
    private static func extractChartPlaylistBrowseId(from data: Data) -> String? {
        guard let root = SitaraNet.jsonDict(data) else { return nil }; var found: String?
        func inspect(_ n: Any) {
            guard found == nil else { return }
            if let m = n as? [String: Any] {
                if let br = pathDict(m, "musicTwoRowItemRenderer", "navigationEndpoint", "browseEndpoint"), let id = br["browseId"] as? String, (id.hasPrefix("VL") && id.count > 2) || (pathDict(br, "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig")?["pageType"] as? String) == "MUSIC_PAGE_TYPE_PLAYLIST" { found = id.hasPrefix("VL") ? id : "VL\(id)"; return }
                if let id = pathDict(m, "moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint")?["browseId"] as? String, id.hasPrefix("VL") { found = id; return }; m.values.forEach(inspect)
            } else if let a = n as? [Any] { a.forEach(inspect) }
        }; inspect(root); return found
    }
    private static func vidFromResp(_ r: [String: Any]) -> String? {
        if let d = [pathDict(r, "playlistItemData")?["videoId"] as? String, pathDict(r, "overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint")?["videoId"] as? String, pathDict(r, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String].compactMap({ $0 }).first(where: isVid) { return d }
        return (r["flexColumns"] as? [[String: Any]]).flatMap { pathArr($0.first, "musicResponsiveListItemFlexColumnRenderer", "text", "runs") }?.compactMap { pathDict($0, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String }.first(where: isVid)
    }
    private static func largestArt(_ ts: [[String: Any]]) -> String? {
        func px(_ m: [String: Any]) -> Int64 {
            let w = (m["width"] as? NSNumber)?.int64Value ?? 0
            let h = (m["height"] as? NSNumber)?.int64Value ?? 0
            return w * h
        }
        guard let best = ts.max(by: { px($0) < px($1) }),
              var raw = (best["url"] as? String)?.nonEmpty else { return nil }
        if let r = raw.range(of: #"=w\d+-h\d+"#, options: .regularExpression) { raw.replaceSubrange(r, with: "=w544-h544") }
        if let r = raw.range(of: #"=s\d+(?=-|$)"#, options: .regularExpression) { raw.replaceSubrange(r, with: "=s544") }
        return raw
    }
    private static func joinRuns(_ r: [[String: Any]]) -> String { r.compactMap { $0["text"] as? String }.joined() }
    private static func beforeSep(_ runs: [[String: Any]]) -> String { var o = ""; for r in runs { let tx = r["text"] as? String ?? ""; let t = tx.trimmingCharacters(in: .whitespaces); if t == "•" || t == "·" || tx == " • " { break }; o += tx }; return o.trimmingCharacters(in: .whitespacesAndNewlines) }
    private static func afterSep(_ runs: [[String: Any]]) -> [[String: Any]] { guard let i = runs.firstIndex(where: { let t = ($0["text"] as? String ?? "").trimmingCharacters(in: .whitespaces); return t == "•" || t == "·" }) else { return [] }; return Array(runs.dropFirst(i + 1)) }
    private static func durFromRuns(_ r: [[String: Any]]) -> Double { r.reversed().compactMap { parseClock(($0["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)) }.first ?? 0 }
    private static func parseClock(_ s: String) -> Double? { let n = s.split(separator: ":").compactMap { Int($0) }; return n.count == 2 ? Double(n[0] * 60 + n[1]) : (n.count == 3 ? Double(n[0] * 3600 + n[1] * 60 + n[2]) : nil) }
    private static func vidFromToken(_ tok: String) -> String? {
        let cl = tok.trimmingCharacters(in: CharacterSet(charactersIn: "()[]<>.,;\"'")); guard !cl.isEmpty, let c = URLComponents(string: cl.contains("://") ? cl : "https://\(cl)"), let sc = c.scheme?.lowercased(), sc == "http" || sc == "https", let h = c.host?.lowercased() else { return nil }
        if shortHosts.contains(h) { let cd = c.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).split(separator: "/").first.map(String.init) ?? ""; return isVid(cd) ? cd : nil }
        guard watchHosts.contains(h) else { return nil }; if c.path == "/watch" || c.path.isEmpty { let v = c.queryItems?.first(where: { $0.name == "v" })?.value ?? ""; return isVid(v) ? v : nil }
        let sg = c.path.split(separator: "/").map(String.init); return sg.count >= 2 && ["shorts", "embed", "live", "v"].contains(sg[0]) && isVid(sg[1]) ? sg[1] : nil
    }
    private static func isVid(_ id: String) -> Bool { id.count == 11 && id.unicodeScalars.allSatisfy { let v = $0.value; return (48...57).contains(v) || (65...90).contains(v) || (97...122).contains(v) || v == 95 || v == 45 } }
    private static func ytTrack(_ id: String, _ t: String, _ a: String, _ al: String, _ d: Double, _ art: String?) -> SitaraTrack { SitaraTrack(id: id, title: t, artist: a, album: al, durationSec: d, isYouTube: true, artworkUrl: art, formatLabel: "YT AUDIO", codecDetail: "Adaptive AAC / Opus Stream") }
}

actor LyricsAndSponsorClient {
    private static let lrclibBase = "https://lrclib.net"; private static let sponsorBase = "https://sponsor.ajay.app"; private static let userAgent = "Sitara (https://github.com/muhib-karim/sitara)"
    private static let sponsorCategories = #"["sponsor","selfpromo","interaction","intro","outro","music_offtopic"]"#
    private static let categoryMap: [String: (String, String)] = ["sponsor": ("sponsor", "Sponsor"), "selfpromo": ("selfpromo", "Self-Promo"), "self_promo": ("selfpromo", "Self-Promo"), "interaction": ("interaction", "Interaction"), "intro": ("intro", "Intro"), "outro": ("outro", "Outro"), "music_offtopic": ("music_offtopic", "Non-Music")]
    private let session: URLSession; private var sponsorCache = LruCache<[SponsorSegment]>(); private var lyricsCache = LruCache<[LyricLine]>(); init(session: URLSession = .shared) { self.session = session }
    func fetchLyrics(title: String, artist: String, durationSec: Double) async -> [LyricLine] {
        let qs = Self.buildLyricsQueries(title: title, artist: artist); guard !qs.isEmpty else { return [] }; let key = "\(qs[0].0.lowercased())|\(qs[0].1.lowercased())|\(Int(durationSec.rounded()))"; if let c = lyricsCache[key] { return c }
        for (t, a) in qs { if let hit = await fetchLrclibGet(t, a, durationSec) { lyricsCache.set(hit, forKey: key); return hit }; if let hit = await fetchLrclibSearch(t, a, durationSec) { lyricsCache.set(hit, forKey: key); return hit } }; return []
    }
    func fetchSponsorSegments(videoId: String) async -> [SponsorSegment] {
        let cid = videoId.trimmingCharacters(in: .whitespacesAndNewlines); guard !cid.isEmpty, !cid.hasPrefix("local:"), !cid.hasPrefix("showcase-") else { return [] }
        if let c = sponsorCache[cid] { return c }; guard let url = SitaraNet.url("\(Self.sponsorBase)/api/skipSegments/\(Self.sha256Prefix4(cid))", query: [("categories", Self.sponsorCategories)]) else { return [] }
        do { let (d, st) = try await SitaraNet.fetch(session: session, url: url, headers: ["User-Agent": Self.userAgent], timeout: 3.0); if st == 404 { sponsorCache.set([], forKey: cid); return [] }; guard (200...299).contains(st) else { return [] }; let p = Self.parseSponsorSegments(videoId: cid, jsonData: d); sponsorCache.set(p, forKey: cid); return p } catch { return [] }
    }
    func loadLocalAudioMetadata(url: URL) async -> SitaraTrack? {
        let ext = url.pathExtension.lowercased(); guard ext != "lrc", ext != "ttml" else { return nil }; var isDir: ObjCBool = false; if url.isFileURL, FileManager.default.fileExists(atPath: url.path, isDirectory: &isDir), isDir.boolValue { return nil }
        let acc = url.startAccessingSecurityScopedResource(); defer { if acc { url.stopAccessingSecurityScopedResource() } }
        var (artist, title) = Self.splitFn(url.deletingPathExtension().lastPathComponent); var album = "Local Library"; var dur = 0.0; let asset = AVURLAsset(url: url)
        if let (d, meta) = try? await asset.load(.duration, .commonMetadata) { let sec = CMTimeGetSeconds(d); if sec.isFinite, sec > 0 { dur = sec }; for item in meta { guard let k = item.commonKey, let v = (try? await item.load(.stringValue))?.trimmingCharacters(in: .whitespacesAndNewlines), !v.isEmpty else { continue }; if k == .commonKeyTitle { title = v } else if k == .commonKeyArtist { artist = v } else if k == .commonKeyAlbumName { album = v } } }
        let fmt = ext.isEmpty ? "LOCAL" : ext.uppercased()
        return SitaraTrack(id: "local:\(Self.sha256Hex(url.standardizedFileURL.path).prefix(16))", title: title.isEmpty ? "Untitled Track" : title, artist: artist.isEmpty ? "Local Audio" : artist, album: album, durationSec: dur, isLocal: true, isYouTube: false, localFileURL: url, formatLabel: fmt, codecDetail: "\(fmt) Local Audio")
    }
    static func sha256Prefix4(_ text: String) -> String { String(sha256Hex(text).prefix(4)) }
    static func parseSponsorSegments(videoId: String, jsonData data: Data) -> [SponsorSegment] {
        guard let entries = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }; var out: [SponsorSegment] = []
        for e in entries where (e["videoID"] as? String) == videoId { for s in (e["segments"] as? [[String: Any]] ?? []) { if let act = s["actionType"] as? String, act != "skip" { continue }; guard let rc = s["category"] as? String, let (cat, lbl) = categoryMap[rc.lowercased()], let b = s["segment"] as? [Any], b.count >= 2, let ss = dval(b[0]), let ee = dval(b[1]), ss.isFinite, ee.isFinite else { continue }; let st = max(0, ss); if ee > st { out.append(SponsorSegment(startSec: st, endSec: ee, category: cat, label: lbl)) } } }
        return out.sorted { $0.startSec < $1.startSec }
    }
    static func parseLrclibResponse(_ data: Data, durationSec: Double) -> [LyricLine] {
        guard let json = try? JSONSerialization.jsonObject(with: data), let item = (json as? [String: Any]) ?? (json as? [[String: Any]]).flatMap({ bestMatch($0, durationSec) }) else { return [] }
        let dur = durationSec > 0 ? durationSec : max(0, dval(item["duration"]) ?? 0)
        if let s = (item["syncedLyrics"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !s.isEmpty { let p = SitaraCore.parseLyrics(s, trackDurationSec: dur); if !p.isEmpty { return p } }
        if let pl = item["plainLyrics"] as? String {
            let ls = pl.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }; guard !ls.isEmpty else { return [] }; let step = dur > 0 ? max(2.0, min(6.0, dur / Double(ls.count))) : 4.0
            return SitaraCore.parseLyrics(ls.enumerated().map { i, tx in let cs = Int((Double(i) * step * 100).rounded()); return String(format: "[%02d:%02d.%02d]%@", cs / 6000, (cs % 6000) / 100, cs % 100, tx) }.joined(separator: "\n"), trackDurationSec: dur)
        }; return []
    }
    private func lrclib(_ u: String, _ q: [(String, String)], _ dur: Double) async -> [LyricLine]? { guard let url = SitaraNet.url("\(Self.lrclibBase)\(u)", query: q), let (d, st) = try? await SitaraNet.fetch(session: session, url: url, headers: ["User-Agent": Self.userAgent], timeout: 10.0), (200...299).contains(st) else { return nil }; let p = Self.parseLrclibResponse(d, durationSec: dur); return p.isEmpty ? nil : p }
    private func fetchLrclibGet(_ t: String, _ a: String, _ dur: Double) async -> [LyricLine]? { var q = [("track_name", t), ("artist_name", a)]; if dur > 1 { q.append(("duration", String(Int(dur.rounded())))) }; return await lrclib("/api/get", q, dur) }
    private func fetchLrclibSearch(_ t: String, _ a: String, _ dur: Double) async -> [LyricLine]? {
        var q = [("track_name", t)]
        if !a.isEmpty { q.append(("artist_name", a)) }
        if let hit = await lrclib("/api/search", q, dur) { return hit }
        return await lrclib("/api/search", [("q", [t, a].filter { !$0.isEmpty }.joined(separator: " "))], dur)
    }
    private static func sha256Hex(_ t: String) -> String { SHA256.hash(data: Data(t.utf8)).map { String(format: "%02x", $0) }.joined() }
    private static func dval(_ v: Any?) -> Double? { (v as? NSNumber)?.doubleValue ?? (v as? String).flatMap(Double.init) }
    private static func bestMatch(_ rs: [[String: Any]], _ dur: Double) -> [String: Any]? { let near = dur > 0 ? rs.filter { ($0["duration"].flatMap(dval)).map { $0 > 0 && abs($0 - dur) <= 2.0 } ?? false } : []; let pool = near.isEmpty ? rs : near; return pool.first { !(($0["syncedLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) } ?? pool.first { !(($0["plainLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) } }
    private static func buildLyricsQueries(title: String, artist: String) -> [(String, String)] {
        let rt = title.trimmingCharacters(in: .whitespacesAndNewlines); guard !rt.isEmpty else { return [] }; var ca = SitaraNet.cleanArtist(artist); if ca.hasSuffix("VEVO") { ca = String(ca.dropLast(4)).trimmingCharacters(in: .whitespacesAndNewlines) }; var ct = rt
        for (p, o) in [(#"\s+\|.*$"#, NSString.CompareOptions.regularExpression), (#"\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]"#, [.regularExpression, .caseInsensitive]), (#"\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]"#, [.regularExpression, .caseInsensitive]), (#"\s+(?:feat\.?|ft\.?|featuring)\s.*$"#, [.regularExpression, .caseInsensitive])] as [(String, NSString.CompareOptions)] { ct = ct.replacingOccurrences(of: p, with: "", options: o) }
        ct = ct.trimmingCharacters(in: .whitespacesAndNewlines); let pr = (ct.isEmpty ? rt : ct, ca); let fb = (rt, artist.trimmingCharacters(in: .whitespacesAndNewlines)); return pr == fb ? [pr] : [pr, fb]
    }
    private static func splitFn(_ b: String) -> (String, String) { let p = b.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: " - "); if p.count >= 2 { let a = p[0].trimmingCharacters(in: .whitespacesAndNewlines); let t = p.dropFirst().joined(separator: " - ").trimmingCharacters(in: .whitespacesAndNewlines); if !a.isEmpty, !t.isEmpty { return (a, t) } }; return ("Local Audio", b.trimmingCharacters(in: .whitespacesAndNewlines)) }
}

@MainActor @Observable final class SitaraStore {
    var tracks: [SitaraTrack]
    var queue: [SitaraTrack]
    var currentTrack: SitaraTrack?
    var chartTracks: [SitaraTrack] = []
    var searchResults: [SitaraTrack] = []
    var playlists: [UserPlaylist]
    var likedIds: Set<String>
    var recentSearches: [String] = []
    var searchQuery = ""
    var language: SitaraLanguage = .en
    var themeMode: SitaraThemeMode = .dark
    var material: SurfaceMaterial = .liquidGlass
    var palette: SitaraPalette = .sitara
    var artStyle: PlayerArtStyle = .sleeve
    var eqEnabled = true { didSet { syncEngineSettings() } }
    var eqBandsDb = Array(repeating: Float(0), count: 10) { didSet { syncEngineSettings() } }
    var preampDb: Float = 0 { didSet { syncEngineSettings() } }
    var eqPreset: EqPreset = .flat
    var autoEq: AutoEqProfile = .off { didSet { syncEngineSettings() } }
    var spatialWidth: Float = 0 { didSet { syncEngineSettings() } }
    var bassWarmth: Float = 0 { didSet { syncEngineSettings() } }
    var vocalCut: Float = 0 { didSet { syncEngineSettings() } }
    var crossfeed: CrossfeedMode = .off { didSet { syncEngineSettings() } }
    var pureBypass = false { didSet { syncEngineSettings() } }
    var sponsorBlockEnabled = true
    var transliterationEnabled = true
    var shuffleEnabled = false { didSet { applyShuffleStateChange() } }
    var repeatMode: RepeatMode = .off
    var speed: Float = 1 { didSet { syncEngineSettings() } }
    var volume: Float = 0.85 { didSet { syncEngineSettings() } }
    var loopASec: Double? = nil { didSet { syncEngineSettings() } }
    var loopBSec: Double? = nil { didSet { syncEngineSettings() } }
    var isOfflineMode = false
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
    @ObservationIgnored private var skippedSponsorIds: Set<String> = []
    @ObservationIgnored private var translitCache: [String: String] = [:]
    @ObservationIgnored private var originalQueueOrder: [SitaraTrack] = []
    @ObservationIgnored private var listenHistory: [SitaraBackupHistoryEntry] = []
    @ObservationIgnored private nonisolated(unsafe) var searchTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var playbackTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var lyricsTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var chartsTask: Task<Void, Never>?
    @ObservationIgnored private nonisolated(unsafe) var sponsorMonitorTimer: Timer?
    @ObservationIgnored private var purePlayCount = 0
    @ObservationIgnored private var totalPlayCount = 0
    @ObservationIgnored private var cachedLyricKey = ""
    @ObservationIgnored private var cachedLyricStarts: [Int64] = []
    @ObservationIgnored private var cachedDnaKey: (Int, Int, Int, String)?
    @ObservationIgnored private var cachedDnaReport: SonicDnaReport?

    init() {
        let initial = ShowcaseCatalog.tracks; tracks = initial; queue = initial; currentTrack = initial.first; playlists = ShowcaseCatalog.defaultPlaylists; likedIds = ShowcaseCatalog.defaultLikedIds; libraryIndex = SitaraLibraryIndexBridge(tracks: initial)
        let args = ProcessInfo.processInfo.arguments; if args.contains("--uitest-offline=1") { isOfflineMode = true }; if args.contains("--uitest-lang=bn") { language = .bn }; if args.contains("--uitest-theme=light") { themeMode = .light } else if args.contains("--uitest-theme=dark") { themeMode = .dark }
        audioEngine.onTrackEnded = { [weak self] in self?.handleEngineTrackEnded() }; audioEngine.onRemoteNext = { [weak self] in self?.nextTrack() }; audioEngine.onRemotePrevious = { [weak self] in self?.previousTrack() }; syncEngineSettings()
        if let first = initial.first { audioEngine.loadTrack(first, resolvedStreamURL: nil, autoPlay: false); audioEngine.updateNowPlayingMetadata(track: first, liked: isLiked(first)) }
        let timer = Timer(timeInterval: 0.25, repeats: true) { [weak self] _ in Task { @MainActor [weak self] in self?.evaluateSponsorBlockSkip() } }; RunLoop.main.add(timer, forMode: .common); sponsorMonitorTimer = timer; scheduleInitialChartsFetch()
    }
    deinit { searchTask?.cancel(); playbackTask?.cancel(); lyricsTask?.cancel(); chartsTask?.cancel(); sponsorMonitorTimer?.invalidate() }

    var activeLyrics: [LyricLine] { currentTrack?.lyrics ?? [] }
    var activeLyricIndex: Int { let l = activeLyrics; guard !l.isEmpty else { return -1 }; let k = "\(currentTrack?.id ?? "")|\(l.count)|\(l.first?.startMs ?? -1)"; if cachedLyricKey != k { cachedLyricKey = k; cachedLyricStarts = l.map(\.startMs) }; return SitaraCore.activeLyricLine(startsMs: cachedLyricStarts, positionMs: Int64((positionSec * 1000.0).rounded())) }
    var combinedEqBandsDb: [Float] { (0..<10).map { i in max(-12, min(12, ((eqEnabled && i < eqBandsDb.count) ? eqBandsDb[i] : 0) + (i < autoEq.bandsDb.count ? autoEq.bandsDb[i] : 0))) } }
    var signalPath: AudioSignalPath {
        let t = currentTrack; let hz = audioEngine.outputSampleRateHz > 0 ? audioEngine.outputSampleRateHz : 48_000; let khz = hz % 1_000 == 0 ? "\(hz / 1_000) kHz" : String(format: "%.1f kHz", Double(hz) / 1_000); let route = audioEngine.outputRouteLabel; let bt = route.lowercased().contains("bluetooth") || route.lowercased().contains("airpods"); let loc = t?.isLocal ?? false; let yt = t?.isYouTube ?? false; var st: [String] = []
        if eqEnabled && (eqBandsDb.contains { abs($0) > 0.05 } || abs(preampDb) > 0.05) { st.append("10-band EQ") }; if autoEq != .off { st.append("AutoEQ") }; if spatialWidth > 0.01 { st.append("Spatial \(Int((spatialWidth * 100).rounded()))%") }; if bassWarmth > 0.01 { st.append("Warmth \(Int((bassWarmth * 100).rounded()))%") }; if vocalCut > 0.01 { st.append("Sing \(Int((vocalCut * 100).rounded()))%") }; if crossfeed != .off { st.append("Crossfeed \(crossfeed.label)") }
        let active = !pureBypass && !st.isEmpty; let badge = pureBypass ? "PURE" : (active ? "DSP" : "UNITY")
        let reason: String
        if bt { reason = "Bluetooth wireless transport re-encodes audio before reaching your headphones." }
        else if active { reason = "Shaped cleanly in 32-bit float by \(st.joined(separator: ", "))." }
        else if pureBypass { reason = audioEngine.isHardwareDac ? "Pure Direct USB DAC passthrough active." : "Pure Direct engaged — Sitara DSP bypassed cleanly." }
        else { reason = "Unity Sitara Studio DSP; handed cleanly to \(route)." }
        return AudioSignalPath(verdictReason: reason, bitDepthLabel: "32-bit", compactBadge: badge, sampleRateHz: hz, channelCount: 2, camelotKey: audioEngine.detectedCamelotKey.isEmpty ? t?.camelotKey : audioEngine.detectedCamelotKey, nodes: [
            SignalNode(title: "Source · \(t?.formatLabel ?? "OPUS 160K")", detail: loc ? "Local PCM / Files source" : (yt ? "YouTube Music adaptive stream" : "Studio waveform synthesizer"), status: loc ? .pure : .processed), SignalNode(title: "Audio decoder", detail: loc ? "AVAudioFile float32 converter" : (yt ? "AVPlayer adaptive media decoder" : "Real-time harmonic oscillator"), status: .pure),
            SignalNode(title: "PCM pipeline", detail: "\(khz) · 32-bit float · Stereo", status: .pure), SignalNode(title: "Sitara Studio DSP", detail: pureBypass ? "Pure bypass active — zero-copy passthrough" : (active ? st.joined(separator: " · ") : "Unity gain — bit-exact passthrough"), status: pureBypass ? .bypassed : (active ? .processed : .pure)),
            SignalNode(title: "Output sink", detail: route, status: (!bt && (pureBypass || audioEngine.isHardwareDac)) ? .pure : .processed)])
    }
    var sonicDnaReport: SonicDnaReport {
        let total = max(totalPlayCount, listenHistory.count); let sig = classifySoundSignature(); let key = (listenHistory.count, totalPlayCount, purePlayCount, sig); if let ck = cachedDnaKey, ck == key, let cr = cachedDnaReport { return cr }; let report: SonicDnaReport
        if total == 0 { report = SonicDnaReport(archetype: "Fresh Canvas", chronotype: "Uncharted", soundSignature: sig, totalPlays: 0, diversityScore: 0, pureRatioPct: pureBypass ? 100 : 0, topArtists: []) } else {
            var ac: [String: Int] = [:]; var uids = Set<String>(); var hb: [Int: Int] = [:]
            for e in listenHistory { let n = e.track.artist.trimmingCharacters(in: .whitespacesAndNewlines); if !n.isEmpty { ac[n, default: 0] += 1 }; uids.insert(e.track.id); hb[Calendar.current.component(.hour, from: Date(timeIntervalSince1970: TimeInterval(e.playedAt) / 1000)), default: 0] += 1 }
            let top = ac.map { SonicArtistStat(name: $0.key, plays: $0.value) }.sorted { $0.plays != $1.plays ? $0.plays > $1.plays : $0.name < $1.name }.prefix(5); let peak = hb.max { $0.value < $1.value }?.key
            let chrono = peak.map { (5...10).contains($0) ? "Dawn Listener" : (11...16).contains($0) ? "Daytime Flow" : (17...20).contains($0) ? "Golden Hour" : "Night Owl" } ?? "Uncharted"
            let share = Int((Double(top.first?.plays ?? 0) * 100 / Double(max(1, total))).rounded()); let div = max(10, min(100, min(60, ac.count * 12) + min(40, uids.count * 4) - (share > 65 ? 15 : 0)))
            let pure = max(0, min(100, Int((Double(purePlayCount) * 100 / Double(max(1, total))).rounded()))); let night = peak.map { $0 >= 22 || $0 <= 4 } ?? false
            let isDawn = peak.map { (5...10).contains($0) } ?? false
            let arch: String
            if sig == "Bass-Sculpted" { arch = "Bass Architect" }
            else if sig == "Spatial Stage" { arch = "Soundstage Voyager" }
            else if night && sig == "Studio Flat" { arch = "Midnight Audiophile" }
            else if night { arch = "Nocturne Listener" }
            else if div >= 75 { arch = "Deep Explorer" }
            else if share >= 50 { arch = "Devoted Purist" }
            else if isDawn { arch = "Solar Voyager" }
            else if sig == "Studio Flat" { arch = "Acoustic Purist" }
            else { arch = "Harmonic Curator" }
            report = SonicDnaReport(archetype: arch, chronotype: chrono, soundSignature: sig, totalPlays: total, diversityScore: div, pureRatioPct: pure, topArtists: Array(top))
        }; cachedDnaKey = key; cachedDnaReport = report; return report
    }

    func t(_ key: String) -> String { S.string(key, language: language) }
    func l(_ key: String, en: String, bn: String) -> String { let tr = t(key); if tr != key, language != .bn || tr.unicodeScalars.contains(where: { (0x0980...0x09FF).contains($0.value) }) { return tr }; return language == .bn ? bn : en }
    func formattedClock(_ seconds: Double) -> String { let c = max(0, Int(seconds.rounded(.down))); return "\(c / 60):\(String(format: "%02d", c % 60))" }
    func transliterated(_ line: LyricLine) -> String { if !line.rom.isEmpty { return line.rom }; if let c = translitCache[line.text] { return c }; let r = SitaraCore.transliterate(line.text); translitCache[line.text] = r; return r }

    func playTrack(_ track: SitaraTrack, inQueue customQueue: [SitaraTrack]? = nil) {
        if let q = customQueue, !q.isEmpty { queue = q; originalQueueOrder = q; if shuffleEnabled { applyShuffleKeeping(track) } } else if !queue.contains(where: { $0.id == track.id }) { queue.append(track); originalQueueOrder = queue }
        currentTrack = track; skippedSponsorIds.removeAll(); loopASec = nil; loopBSec = nil; recordPlay(track); playbackTask?.cancel(); lyricsTask?.cancel()
        if track.isYouTube && !isOfflineMode {
            audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: false); audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track)); let id = track.id
            playbackTask = Task { [weak self] in guard let self else { return }; let url = try? await self.ytClient.resolveAudioStream(videoId: id); guard !Task.isCancelled, self.currentTrack?.id == id else { return }; self.audioEngine.loadTrack(track, resolvedStreamURL: url, autoPlay: true); self.audioEngine.updateNowPlayingMetadata(track: track, liked: self.isLiked(track)) }
        } else { audioEngine.loadTrack(track, resolvedStreamURL: nil, autoPlay: true); audioEngine.updateNowPlayingMetadata(track: track, liked: isLiked(track)) }
        if !isOfflineMode { if track.lyrics.isEmpty { fetchLyricsSilently(for: track) }; if track.isYouTube && track.sponsorSegments.isEmpty { fetchSponsorSegmentsSilently(for: track) } }
    }
    func togglePlayPause() { if currentTrack == nil, let f = queue.first ?? tracks.first { playTrack(f, inQueue: tracks); return }; audioEngine.togglePlayPause(); if let currentTrack { audioEngine.updateNowPlayingMetadata(track: currentTrack, liked: isLiked(currentTrack)) } }
    func nextTrack() { advanceTrack(automatic: false) }
    func previousTrack() {
        if positionSec > 3.0 { seek(to: 0); return }; guard !queue.isEmpty else { return }; guard let cur = currentTrack, let idx = queue.firstIndex(where: { $0.id == cur.id }) else { if let f = queue.first { playTrack(f, inQueue: queue) }; return }
        if idx > 0 { playTrack(queue[idx - 1], inQueue: queue) } else if repeatMode == .all, let last = queue.last { playTrack(last, inQueue: queue) } else { seek(to: 0) }
    }
    func seek(to seconds: Double) { audioEngine.seek(to: seconds) }
    func sortQueueHarmonic() {
        guard !queue.isEmpty else { return }; let anchor = currentTrack ?? queue[0]; let ai = queue.firstIndex(where: { $0.id == anchor.id }) ?? 0; let prefix = Array(queue.prefix(ai + 1)); var pool = Array(queue.dropFirst(ai + 1)); guard pool.count > 1 else { return }
        var tail: [SitaraTrack] = []; var cur = anchor; while !pool.isEmpty { let bi = pool.indices.min { (Double(Self.camelotDistance(cur.camelotKey, pool[$0].camelotKey)) * 100 + abs(cur.bpm - pool[$0].bpm)) < (Double(Self.camelotDistance(cur.camelotKey, pool[$1].camelotKey)) * 100 + abs(cur.bpm - pool[$1].bpm)) } ?? 0; let nxt = pool.remove(at: bi); tail.append(nxt); cur = nxt }
        queue = prefix + tail
    }
    func shuffleRemainingQueue() { guard !queue.isEmpty else { return }; let idx = currentTrack.flatMap { c in queue.firstIndex(where: { $0.id == c.id }) } ?? 0; queue = Array(queue.prefix(idx + 1)) + Array(queue.dropFirst(idx + 1)).shuffled() }
    func toggleLike(_ t: SitaraTrack) { toggleLike(t.id) }; func isLiked(_ t: SitaraTrack) -> Bool { likedIds.contains(t.id) }; func isLiked(_ id: String) -> Bool { likedIds.contains(id) }
    func toggleLike(_ id: String) { if likedIds.contains(id) { likedIds.remove(id) } else { likedIds.insert(id) }; if let c = currentTrack, c.id == id { audioEngine.updateNowPlayingMetadata(track: c, liked: likedIds.contains(id)) } }
    func createPlaylist(name: String, initialTrack: SitaraTrack? = nil) { let c = name.trimmingCharacters(in: .whitespacesAndNewlines); guard !c.isEmpty else { return }; playlists.append(UserPlaylist(id: "pl-\(UUID().uuidString.prefix(8).lowercased())", name: c, tracks: initialTrack.map { [$0] } ?? [])) }
    func addTrack(_ track: SitaraTrack, toPlaylist playlistId: String) { guard let i = playlists.firstIndex(where: { $0.id == playlistId }), !playlists[i].tracks.contains(where: { $0.id == track.id }) else { return }; playlists[i].tracks.append(track) }
    func applyEqPreset(_ p: EqPreset) { eqPreset = p; if p != .custom { eqBandsDb = p.bandsDb; preampDb = p.preampDb }; eqEnabled = true }; func applyAutoEq(_ p: AutoEqProfile) { autoEq = p }
    func setEqBand(index: Int, db: Float) { guard (0..<10).contains(index) else { return }; var u = eqBandsDb.count == 10 ? eqBandsDb : Array(repeating: 0, count: 10); u[index] = max(-12, min(12, db.rounded())); eqBandsDb = u; eqEnabled = true; eqPreset = EqPreset.allCases.first { $0 != .custom && $0.bandsDb == u } ?? .custom }
    func resetEqualizer() { eqBandsDb = EqPreset.flat.bandsDb; preampDb = 0; eqPreset = .flat; autoEq = .off; spatialWidth = 0; bassWarmth = 0; vocalCut = 0; crossfeed = .off; eqEnabled = true; showTransientStatus(t("status_eq_reset")) }
    func togglePureBypass() { pureBypass.toggle(); showTransientStatus(t(pureBypass ? "status_pure_on" : "status_pure_off")) }
    func setLoopPointA() { let p = max(0, positionSec); loopASec = p; if let b = loopBSec, b <= p { loopBSec = nil } }; func setLoopPointB() { let p = max(0, positionSec); if let a = loopASec, p > a + 0.1 { loopBSec = p } else { loopBSec = p; loopBSec = nil } }
    func clearLoopPoints() { loopASec = nil; loopBSec = nil }; func setSleepTimer(minutes: Int) { audioEngine.setSleepTimer(seconds: minutes > 0 ? TimeInterval(minutes * 60) : nil) }

    func performSearch(_ query: String) {
        searchQuery = query; searchTask?.cancel(); let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines); guard !trimmed.isEmpty else { searchResults = []; return }
        var local = libraryIndex.search(query: trimmed, limit: 40).compactMap { tracks.indices.contains($0) ? tracks[$0] : nil }
        if local.isEmpty { local = tracks.filter { $0.title.localizedCaseInsensitiveContains(trimmed) || $0.artist.localizedCaseInsensitiveContains(trimmed) || $0.album.localizedCaseInsensitiveContains(trimmed) } }
        searchResults = local; guard !isOfflineMode else { if trimmed.count >= 2 { recordRecentSearch(trimmed) }; return }
        searchTask = Task { [weak self] in do { try await Task.sleep(nanoseconds: 280_000_000) } catch { return }; guard let self, !Task.isCancelled else { return }; self.recordRecentSearch(trimmed); guard let remote = try? await self.ytClient.searchSongs(query: trimmed), !Task.isCancelled else { return }; var combined = local; var seen = Set(combined.map(\.id)); for item in remote where seen.insert(item.id).inserted { combined.append(item) }; if self.searchQuery.trimmingCharacters(in: .whitespacesAndNewlines) == trimmed { self.searchResults = combined } }
    }
    func fetchOnlineLyricsForCurrentTrack() {
        guard let t = currentTrack else { return }; guard !isOfflineMode else { showTransientStatus(self.t("status_lyrics_unavailable")); return }; lyricsTask?.cancel()
        lyricsTask = Task { [weak self] in guard let self else { return }; let f = await self.lyricsClient.fetchLyrics(title: t.title, artist: t.artist, durationSec: t.durationSec); guard !Task.isCancelled else { return }; if f.isEmpty { self.showTransientStatus(self.t("status_lyrics_unavailable")) } else { self.mutateTrack(id: t.id) { $0.lyrics = f }; self.showTransientStatus(self.t("status_lyrics_loaded")) } }
    }
    func importLocalAudioFiles(urls: [URL]) {
        guard !urls.isEmpty else { return }
        Task { [weak self] in
            guard let self else { return }; var added: [SitaraTrack] = []; var sidecars: [(stem: String, raw: String)] = []
            for url in urls { let ext = url.pathExtension.lowercased(); if ext == "lrc" || ext == "ttml" { let acc = url.startAccessingSecurityScopedResource(); defer { if acc { url.stopAccessingSecurityScopedResource() } }; if let raw = try? String(contentsOf: url, encoding: .utf8) { sidecars.append((url.deletingPathExtension().lastPathComponent, raw)) } } else if let imp = await self.lyricsClient.loadLocalAudioMetadata(url: url), !self.tracks.contains(where: { $0.id == imp.id }) { self.tracks.insert(imp, at: 0); added.append(imp) } }
            for sc in sidecars { if let tgt = self.tracks.first(where: { $0.title.localizedCaseInsensitiveContains(sc.stem) || ($0.localFileURL?.deletingPathExtension().lastPathComponent.caseInsensitiveCompare(sc.stem) == .orderedSame) }) ?? self.currentTrack { let p = SitaraCore.parseLyrics(sc.raw, trackDurationSec: tgt.durationSec); if !p.isEmpty { self.mutateTrack(id: tgt.id) { $0.lyrics = p } } } }
            if !added.isEmpty { self.libraryIndex = SitaraLibraryIndexBridge(tracks: self.tracks); self.showTransientStatus(self.t("status_imported_audio")); self.playTrack(added[0], inQueue: self.tracks) } else if !sidecars.isEmpty { self.showTransientStatus(self.t("status_lyrics_loaded")) }
        }
    }
    func exportBackupJsonData() -> Data {
        let nowMs = Int64((Date().timeIntervalSince1970 * 1000).rounded()); let byId = Dictionary(uniqueKeysWithValues: tracks.map { ($0.id, $0) })
        let liked = likedIds.sorted().compactMap { id -> SitaraBackupLikedEntry? in (byId[id] ?? (currentTrack?.id == id ? currentTrack : nil)).map { SitaraBackupLikedEntry(track: SitaraBackupTrackPayload(from: $0), likedAt: nowMs) } }
        let pls = playlists.map { pl in SitaraBackupPlaylistEntry(name: pl.name, createdAt: nowMs, updatedAt: nowMs, songs: pl.tracks.map { SitaraBackupPlaylistSongEntry(track: SitaraBackupTrackPayload(from: $0), addedAt: nowMs) }) }
        let cfg = ["ios_language": language.rawValue, "theme_mode": themeMode.rawValue, "surface_material": material.rawValue, "palette": palette.rawValue, "art_style": artStyle.rawValue, "equaliser_on": String(eqEnabled), "equaliser_bands": eqBandsDb.map { String(Int($0.rounded())) }.joined(separator: ","), "equaliser_preamp": String(Int(preampDb.rounded())), "equaliser_spatial_width": String(spatialWidth), "equaliser_bass_warmth": String(bassWarmth), "vocal_cut": String(vocalCut), "crossfeed": crossfeed.rawValue, "pure_bypass": String(pureBypass), "auto_eq_profile": autoEq.rawValue, "sponsor_block_enabled": String(sponsorBlockEnabled), "show_transliteration": String(transliterationEnabled), "recent_searches": recentSearches.joined(separator: "\n")]
        let enc = JSONEncoder(); enc.outputFormatting = [.sortedKeys]; return (try? enc.encode(SitaraBackupV2(format: SitaraBackupV2.expectedFormat, schemaVersion: SitaraBackupV2.currentSchemaVersion, appVersion: "8.1.1", createdAt: nowMs, liked: liked, playlists: pls, history: listenHistory, settings: cfg))) ?? Data(#"{"format":"sitara-backup","schemaVersion":2}"#.utf8)
    }
    @discardableResult func importBackupJsonData(_ data: Data) -> Bool {
        guard let b = try? SitaraBackupV2.decode(data) else { return false }; var known = Set(tracks.map(\.id)); func res(_ p: SitaraBackupTrackPayload) -> SitaraTrack { if let e = tracks.first(where: { $0.id == p.id }) { return e }; let built = p.toSitaraTrack(); if known.insert(built.id).inserted { tracks.append(built) }; return built }
        likedIds = Set(b.liked.map { res($0.track).id }); if !b.playlists.isEmpty { playlists = b.playlists.enumerated().map { UserPlaylist(id: "pl-restored-\($0 + 1)", name: $1.name, tracks: $1.songs.map { res($0.track) }) } }; listenHistory = b.history; totalPlayCount = max(totalPlayCount, b.history.count)
        let cfg = b.settings; func flt(_ k: String) -> Float? { cfg[k].flatMap { Float($0) } }; func flg(_ k: String) -> Bool? { cfg[k].flatMap { Bool($0) } }
        if let v = cfg["ios_language"].flatMap(SitaraLanguage.init) { language = v }; if let v = cfg["theme_mode"].flatMap(SitaraThemeMode.init) { themeMode = v }; if let v = cfg["surface_material"].flatMap(SurfaceMaterial.init) { material = v }; if let v = cfg["palette"].flatMap(SitaraPalette.init) { palette = v }; if let v = cfg["art_style"].flatMap(PlayerArtStyle.init) { artStyle = v }; if let v = cfg["crossfeed"].flatMap(CrossfeedMode.init) { crossfeed = v }; if let v = cfg["auto_eq_profile"].flatMap(AutoEqProfile.init) { autoEq = v }
        if let v = flg("equaliser_on") { eqEnabled = v }; if let v = flg("pure_bypass") { pureBypass = v }; if let v = flg("sponsor_block_enabled") { sponsorBlockEnabled = v }; if let v = flg("show_transliteration") { transliterationEnabled = v }; if let bands = cfg["equaliser_bands"]?.split(separator: ",").compactMap({ Float($0.trimmingCharacters(in: .whitespaces)) }), bands.count == 10 { eqBandsDb = bands.map { max(-12, min(12, $0)) } }
        if let v = flt("equaliser_preamp") { preampDb = max(-12, min(12, v)) }; if let v = flt("equaliser_spatial_width") { spatialWidth = max(0, min(1, v)) }; if let v = flt("equaliser_bass_warmth") { bassWarmth = max(0, min(1, v)) }; if let v = flt("vocal_cut") { vocalCut = max(0, min(1, v)) }; if let r = cfg["recent_searches"] { recentSearches = r.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty } }
        libraryIndex = SitaraLibraryIndexBridge(tracks: tracks); syncEngineSettings(); return true
    }
    private func syncEngineSettings() { audioEngine.applySettings(AudioEngineSettings(eqEnabled: eqEnabled || autoEq != .off, bandsDb: combinedEqBandsDb, preampDb: max(-12, min(12, preampDb + (autoEq == .off ? 0 : autoEq.preampDb))), spatialWidth: spatialWidth, bassWarmth: bassWarmth, vocalCut: vocalCut, crossfeedStrength: crossfeed.strength, pureBypass: pureBypass, speed: speed, volume: volume, muted: false, loopASec: loopASec, loopBSec: loopBSec)) }
    private func handleEngineTrackEnded() { if repeatMode == .one, let c = currentTrack { seek(to: 0); audioEngine.play(); audioEngine.updateNowPlayingMetadata(track: c, liked: isLiked(c)); return }; advanceTrack(automatic: true) }
    private func advanceTrack(automatic: Bool) { guard !queue.isEmpty else { return }; guard let cur = currentTrack, let idx = queue.firstIndex(where: { $0.id == cur.id }) else { if let f = queue.first { playTrack(f, inQueue: queue) }; return }; if idx + 1 < queue.count { playTrack(queue[idx + 1], inQueue: queue) } else if repeatMode == .all || !automatic, let f = queue.first { playTrack(f, inQueue: queue) } }
    private func applyShuffleStateChange() { guard !queue.isEmpty else { return }; if shuffleEnabled { originalQueueOrder = queue; if let c = currentTrack { applyShuffleKeeping(c) } else { queue.shuffle() } } else if !originalQueueOrder.isEmpty { queue = originalQueueOrder } }
    private func applyShuffleKeeping(_ a: SitaraTrack) { queue = [a] + queue.filter { $0.id != a.id }.shuffled() }
    private func evaluateSponsorBlockSkip() { guard isPlaying, sponsorBlockEnabled, let t = currentTrack, !t.sponsorSegments.isEmpty else { return }; let pos = positionSec; if let seg = t.sponsorSegments.first(where: { !skippedSponsorIds.contains($0.id) && pos >= $0.startSec && pos < $0.endSec - 0.35 }) { skippedSponsorIds.insert(seg.id); seek(to: seg.endSec); showTransientStatus(self.t("status_sponsor_skipped")) } }
    private func scheduleInitialChartsFetch() { chartsTask = Task { [weak self] in await Task.yield(); guard let self, !Task.isCancelled, !self.isOfflineMode, let ch = try? await self.ytClient.trendingCharts(countryCode: "US"), !Task.isCancelled, !self.isOfflineMode, !ch.isEmpty else { return }; self.chartTracks = Array(ch.prefix(20)) } }
    private func fetchLyricsSilently(for t: SitaraTrack) { lyricsTask = Task { [weak self] in guard let self else { return }; let f = await self.lyricsClient.fetchLyrics(title: t.title, artist: t.artist, durationSec: t.durationSec); guard !Task.isCancelled, !f.isEmpty else { return }; self.mutateTrack(id: t.id) { $0.lyrics = f } } }
    private func fetchSponsorSegmentsSilently(for t: SitaraTrack) { Task { [weak self] in guard let self else { return }; let s = await self.lyricsClient.fetchSponsorSegments(videoId: t.id); guard !s.isEmpty else { return }; self.mutateTrack(id: t.id) { $0.sponsorSegments = s } } }
    private func mutateTrack(id: String, _ apply: (inout SitaraTrack) -> Void) { if var c = currentTrack, c.id == id { apply(&c); currentTrack = c }; for i in tracks.indices where tracks[i].id == id { apply(&tracks[i]) }; for i in queue.indices where queue[i].id == id { apply(&queue[i]) } }
    private func recordPlay(_ t: SitaraTrack) { listenHistory.append(SitaraBackupHistoryEntry(track: SitaraBackupTrackPayload(from: t), playedAt: Int64((Date().timeIntervalSince1970 * 1000).rounded()), listenedMs: max(0, Int64((t.durationSec * 1000).rounded())))); if listenHistory.count > 2_000 { listenHistory.removeFirst(listenHistory.count - 2_000) }; totalPlayCount += 1; if pureBypass { purePlayCount += 1 } }
    private func recordRecentSearch(_ q: String) { let c = q.trimmingCharacters(in: .whitespacesAndNewlines); guard c.count >= 2 else { return }; recentSearches.removeAll { $0.caseInsensitiveCompare(c) == .orderedSame }; recentSearches.insert(c, at: 0); if recentSearches.count > 10 { recentSearches = Array(recentSearches.prefix(10)) } }
    private func showTransientStatus(_ msg: String) { statusMessage = msg; Task { [weak self] in _ = try? await Task.sleep(nanoseconds: 2_600_000_000); if self?.statusMessage == msg { self?.statusMessage = nil } } }
    private func classifySoundSignature() -> String { let b = combinedEqBandsDb; if pureBypass || (!eqEnabled && autoEq == .off) || (b.allSatisfy { abs($0) < 0.05 } && spatialWidth < 0.05 && bassWarmth < 0.05) { return "Studio Flat" }; if spatialWidth >= 0.35 { return "Spatial Stage" }; let low = b.prefix(3).reduce(0, +) / 3; let mid = b.dropFirst(3).prefix(4).reduce(0, +) / 4; let high = b.suffix(3).reduce(0, +) / 3; return low >= 2 || bassWarmth >= 0.45 ? "Bass-Sculpted" : (high >= 2 && low < 1.5) ? "Airy & Crisp" : mid >= 2 ? "Vocal Focus" : (low <= -2 && high <= -1.5) ? "Late-Night Soft" : "Custom Contour" }
    private static func camelotDistance(_ a: String, _ b: String) -> Int {
        func parse(_ r: String) -> (Int, Character)? { let c = r.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(); guard let l = c.last, l == "A" || l == "B", let n = Int(c.dropLast()), (1...12).contains(n) else { return nil }; return (n, l) }
        guard let pa = parse(a), let pb = parse(b) else { return 99 }; let diff = min((pa.0 - pb.0 + 12) % 12, (pb.0 - pa.0 + 12) % 12); let same = pa.1 == pb.1; return (diff == 0 && same) ? 0 : ((diff == 0 && !same) || (diff == 1 && same) ? 1 : diff + (same ? 1 : 2))
    }
}
