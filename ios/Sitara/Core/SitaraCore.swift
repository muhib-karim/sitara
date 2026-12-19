import Foundation
import SitaraCoreFFI

enum SitaraLanguage: String, Codable, CaseIterable, Sendable { case en, bn }
enum SitaraThemeMode: String, Codable, CaseIterable, Sendable { case dark, light, system }
enum SurfaceMaterial: String, Codable, CaseIterable, Sendable { case liquidGlass, studioMinimal, pureOled }
enum PlayerArtStyle: String, Codable, CaseIterable, Sendable { case sleeve, fullBleed, vinyl }
enum RepeatMode: String, Codable, CaseIterable, Sendable { case off, all, one }
enum SignalNodeStatus: String, Codable, Equatable, Sendable { case pure, processed, bypassed }

enum SitaraPalette: String, Codable, CaseIterable, Identifiable, Sendable {
    case sitara, saffronDusk = "saffron-dusk", lotus, indigoInk = "indigo-ink", harbour, monsoon, teaGarden = "tea-garden"
    var id: String { rawValue }; var accentHex: UInt32 { swatchHex }
    var swatchHex: UInt32 { ([.sitara: 0xFFF5F5F7, .saffronDusk: 0xFFE8963A, .lotus: 0xFFDC6B8E, .indigoInk: 0xFF8B93F2, .harbour: 0xFF5FA8F5, .monsoon: 0xFF22C58B, .teaGarden: 0xFF6CD460] as [Self: UInt32])[self] ?? 0xFFF5F5F7 }
}
enum CrossfeedMode: String, Codable, CaseIterable, Hashable, Sendable {
    case off, natural, studio, open
    var strength: Float { ([.off: 0, .natural: 0.35, .studio: 0.55, .open: 0.72] as [Self: Float])[self] ?? 0 }
    var label: String { rawValue.capitalized }
}
struct SponsorSegment: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String; let category: String; let label: String; let startSec: Double; let endSec: Double
    init(id: String? = nil, startSec: Double, endSec: Double, category: String, label: String? = nil) {
        self.id = id ?? "\(category)-\(Int((startSec * 1000).rounded()))-\(Int((endSec * 1000).rounded()))"; self.startSec = startSec; self.endSec = endSec; self.category = category; self.label = label ?? category.capitalized
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.init(id: try c.decodeIfPresent(String.self, forKey: .id), startSec: try c.decode(Double.self, forKey: .startSec), endSec: try c.decode(Double.self, forKey: .endSec), category: try c.decode(String.self, forKey: .category), label: try c.decodeIfPresent(String.self, forKey: .label))
    }
}
struct LyricWord: Codable, Equatable, Hashable, Sendable {
    let text: String; let startMs: Int64; let endMs: Int64
    var startSec: Double { Double(startMs) / 1000.0 }; var endSec: Double { Double(endMs) / 1000.0 }
}
struct LyricLine: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String; let text: String; let rom: String; let voice: String; let startMs: Int64; let endMs: Int64; let backgroundText: String?; let words: [LyricWord]
    var startSec: Double { Double(startMs) / 1000.0 }; var endSec: Double { Double(endMs) / 1000.0 }
    init(id: String? = nil, startMs: Int64, endMs: Int64, text: String, rom: String = "", voice: String = "lead", backgroundText: String? = nil, words: [LyricWord] = []) {
        self.id = id ?? "\(startMs)-\(text.prefix(16))"; self.startMs = startMs; self.endMs = max(startMs, endMs); self.text = text; self.rom = rom; self.voice = voice; self.backgroundText = backgroundText; self.words = words
    }
}
struct SitaraTrack: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String; let title: String; let artist: String; let album: String; let lang: String; let waveKind: String; let camelotKey: String; let formatLabel: String; let codecDetail: String; let scriptLabel: String; let lyricsSource: String
    let durationSec: Double; let bpm: Double; let year: Int; let isRtl: Bool; let isLocal: Bool; let isYouTube: Bool; let explicit: Bool; let localFileURL: URL?; let coverAsset: String?; let artworkUrl: String?; let artistId: String?
    let paletteArgb: [UInt32]; let meshArgb: [UInt32]; let scaleHz: [Double]; let chordsHz: [[Double]]; let arpPattern: [Int]; var lyrics: [LyricLine]; var sponsorSegments: [SponsorSegment]
    init(id: String, title: String, artist: String, album: String = "", durationSec: Double = 0, year: Int = 2026, lang: String = "en", isRtl: Bool = false, isLocal: Bool? = nil, isYouTube: Bool = false,
         localFileURL: URL? = nil, coverAsset: String? = nil, artworkUrl: String? = nil, paletteArgb: [UInt32] = [0xFFF5B841, 0xFF08080A, 0xFF141418], meshArgb: [UInt32] = [0xFF1C1C24, 0xFF241E18, 0xFF15151B, 0xFF08080A],
         waveKind: String = "triangle", bpm: Double = 110, camelotKey: String = "8A", scaleHz: [Double] = [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
         chordsHz: [[Double]] = [[220, 261.63, 329.63, 392]], arpPattern: [Int] = [0, 2, 4, 6], formatLabel: String = "OPUS 160K", codecDetail: String = "32-bit Float Synth PCM",
         scriptLabel: String = "", lyricsSource: String = "", lyrics: [LyricLine] = [], sponsorSegments: [SponsorSegment] = [], explicit: Bool = false, artistId: String? = nil) {
        self.id = id; self.title = title; self.artist = artist; self.album = album; self.durationSec = durationSec; self.year = year; self.lang = lang; self.isRtl = isRtl
        self.isLocal = isLocal ?? (localFileURL != nil); self.isYouTube = isYouTube; self.localFileURL = localFileURL; self.coverAsset = coverAsset; self.artworkUrl = artworkUrl
        self.paletteArgb = paletteArgb; self.meshArgb = meshArgb; self.waveKind = waveKind; self.bpm = bpm; self.camelotKey = camelotKey; self.scaleHz = scaleHz; self.chordsHz = chordsHz
        self.arpPattern = arpPattern; self.formatLabel = formatLabel; self.codecDetail = codecDetail; self.scriptLabel = scriptLabel; self.lyricsSource = lyricsSource
        self.lyrics = lyrics; self.sponsorSegments = sponsorSegments; self.explicit = explicit; self.artistId = artistId
    }
}
struct UserPlaylist: Identifiable, Codable, Equatable, Hashable, Sendable { let id: String; var name: String; var tracks: [SitaraTrack] }
enum EqPreset: String, Codable, CaseIterable, Hashable, Sendable {
    case flat, bassBoost, trebleBoost, vocal, rock, pop, classical, electronic, acoustic, lateNight, custom
    private static let specs: [Self: (String, [Float])] = [
        .flat: ("Flat", [0,0,0,0,0,0,0,0,0,0]), .bassBoost: ("Bass boost", [6,5,4,2,0,0,0,0,0,0]), .trebleBoost: ("Treble boost", [0,0,0,0,0,1,2,4,5,6]),
        .vocal: ("Vocal", [-2,-2,-1,1,3,4,3,1,0,-1]), .rock: ("Rock", [4,3,1,-1,-2,-1,1,3,4,4]), .pop: ("Pop", [-1,0,2,3,4,3,1,0,-1,-1]),
        .classical: ("Classical", [3,2,1,0,0,0,-1,0,2,3]), .electronic: ("Electronic", [5,4,1,0,-2,1,0,2,4,5]), .acoustic: ("Acoustic", [3,2,1,1,2,2,3,3,2,1]),
        .lateNight: ("Late night", [-4,-3,-1,0,1,2,2,0,-2,-3]), .custom: ("Custom", [0,0,0,0,0,0,0,0,0,0]),
    ]
    var label: String { Self.specs[self]?.0 ?? "Flat" }; var bandsDb: [Float] { Self.specs[self]?.1 ?? Array(repeating: 0, count: 10) }; var preampDb: Float { -max(0, bandsDb.max() ?? 0) }
}
enum AutoEqProfile: String, Codable, CaseIterable, Hashable, Sendable {
    case off, harmanReference, airpodsPro2, sonyWh1000Xm5, sennheiserHd600, sennheiserHd650, moondropBlessing3, appleEarpods, beyerDt770, athM50x, hifimanSundara
    private static let specs: [Self: (String, [Float], Float)] = [
        .off: ("Off / Direct", [0,0,0,0,0,0,0,0,0,0], 0), .harmanReference: ("Harman Over-Ear 2019", [3,4,2,0,-1,0,2,3,2,1], -4),
        .airpodsPro2: ("Apple AirPods Pro 2", [2,1,-1,-2,0,1,2,3,2,3], -3), .sonyWh1000Xm5: ("Sony WH-1000XM5", [-4,-5,-4,-2,1,2,3,4,2,3], -4),
        .sennheiserHd600: ("Sennheiser HD 600", [5,4,1,0,-1,-1,-1,0,1,2], -5), .sennheiserHd650: ("Sennheiser HD 650", [5,3,-1,-2,-1,0,2,3,2,2], -5),
        .moondropBlessing3: ("Moondrop Blessing 3 IEM", [3,2,1,0,0,-1,-1,1,0,1], -3), .appleEarpods: ("Apple EarPods", [6,5,2,-1,-2,-1,1,3,4,5], -6),
        .beyerDt770: ("Beyerdynamic DT 770 Pro", [2,1,0,1,1,0,1,-3,-4,-1], -2), .athM50x: ("Audio-Technica ATH-M50x", [-1,-2,-2,0,1,2,1,-2,1,2], -2),
        .hifimanSundara: ("HiFiMAN Sundara Planar", [4,3,1,0,0,1,2,0,-1,1], -4),
    ]
    var label: String { Self.specs[self]?.0 ?? "Off / Direct" }; var bandsDb: [Float] { Self.specs[self]?.1 ?? Array(repeating: 0, count: 10) }; var preampDb: Float { Self.specs[self]?.2 ?? 0 }
}
struct SignalNode: Identifiable, Codable, Equatable, Sendable {
    let id: String; let title: String; let detail: String; let status: SignalNodeStatus
    init(id: String? = nil, title: String, detail: String, status: SignalNodeStatus) { self.id = id ?? title; self.title = title; self.detail = detail; self.status = status }
}
struct AudioSignalPath: Equatable, Sendable { let verdictReason: String; let bitDepthLabel: String; let compactBadge: String; let sampleRateHz: Int; let channelCount: Int; let camelotKey: String?; let nodes: [SignalNode] }
struct SonicArtistStat: Identifiable, Equatable, Sendable { var id: String { name }; let name: String; let plays: Int }
struct SonicDnaReport: Equatable, Sendable { let archetype: String; let chronotype: String; let soundSignature: String; let totalPlays: Int; let diversityScore: Int; let pureRatioPct: Int; let topArtists: [SonicArtistStat] }
enum SitaraBackupError: Error, Equatable { case notABackup, damaged, unsupportedVersion(Int) }
struct SitaraBackupTrackPayload: Codable, Equatable {
    let id: String; let title: String; let artist: String; let album: String; let durationMs: Int64; let artworkColors: [Int64]; let artworkUrl: String?; let artistId: String?; let explicit: Bool
    init(from track: SitaraTrack) {
        id = track.id; title = track.title; artist = track.artist; album = track.album; durationMs = max(0, Int64((track.durationSec * 1000.0).rounded()))
        artworkColors = (track.paletteArgb.isEmpty ? [0xFFF5B841, 0xFF090A0D] : track.paletteArgb).map { Int64(Int32(bitPattern: $0)) }; artworkUrl = track.artworkUrl; explicit = track.explicit; artistId = track.artistId
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id); title = try c.decode(String.self, forKey: .title)
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""; album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0; artworkColors = try c.decodeIfPresent([Int64].self, forKey: .artworkColors) ?? []
        artworkUrl = try c.decodeIfPresent(String.self, forKey: .artworkUrl); explicit = try c.decodeIfPresent(Bool.self, forKey: .explicit) ?? false; artistId = try c.decodeIfPresent(String.self, forKey: .artistId)
    }
    func toSitaraTrack() -> SitaraTrack {
        let argb = artworkColors.map { UInt32(truncatingIfNeeded: $0) }
        return SitaraTrack(id: id, title: title, artist: artist, album: album, durationSec: Double(durationMs) / 1000.0, artworkUrl: artworkUrl, paletteArgb: argb.isEmpty ? [0xFFF5B841, 0xFF08080A, 0xFF141418] : argb, explicit: explicit, artistId: artistId)
    }
}
struct SitaraBackupLikedEntry: Codable, Equatable { let track: SitaraBackupTrackPayload; let likedAt: Int64 }
struct SitaraBackupPlaylistSongEntry: Codable, Equatable { let track: SitaraBackupTrackPayload; let addedAt: Int64 }
struct SitaraBackupPlaylistEntry: Codable, Equatable { let name: String; let createdAt: Int64; let updatedAt: Int64; let songs: [SitaraBackupPlaylistSongEntry] }
struct SitaraBackupHistoryEntry: Codable, Equatable { let track: SitaraBackupTrackPayload; let playedAt: Int64; let listenedMs: Int64? }
struct SitaraBackupV2: Codable, Equatable {
    static let expectedFormat = "sitara-backup"; static let currentSchemaVersion = 2
    let format: String; let schemaVersion: Int; let appVersion: String?; let createdAt: Int64?; let liked: [SitaraBackupLikedEntry]; let playlists: [SitaraBackupPlaylistEntry]; let history: [SitaraBackupHistoryEntry]; let settings: [String: String]
    static func decode(_ data: Data) throws -> SitaraBackupV2 {
        guard let raw = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { throw SitaraBackupError.damaged }
        guard (raw["format"] as? String) == expectedFormat else { throw SitaraBackupError.notABackup }
        guard let version = raw["schemaVersion"] as? Int else { throw SitaraBackupError.damaged }
        if version > currentSchemaVersion { throw SitaraBackupError.unsupportedVersion(version) } else if version < 1 { throw SitaraBackupError.damaged }
        guard let decoded = try? JSONDecoder().decode(SitaraBackupV2.self, from: data), decoded.format == expectedFormat, (1...currentSchemaVersion).contains(decoded.schemaVersion) else { throw SitaraBackupError.damaged }; return decoded
    }
}
enum SitaraCore {
    private struct RawWord: Decodable { let t: String; let s: Int64; let e: Int64 }
    private struct RawLine: Decodable { let s: Int64; let e: Int64; let t: String; let v: String; let bg: String?; let w: [RawWord] }
    static func extractOklchPalette(rgba: [UInt8], width: Int, height: Int, dark: Bool) -> [UInt32] {
        var out = [UInt32](repeating: 0, count: 8); guard width > 0, height > 0 else { return out }
        out.withUnsafeMutableBufferPointer { dst in if rgba.isEmpty { _ = sitara_extract_oklch_palette(nil, 0, width, height, dark ? 1 : 0, dst.baseAddress) } else { rgba.withUnsafeBufferPointer { _ = sitara_extract_oklch_palette($0.baseAddress, $0.count, width, height, dark ? 1 : 0, dst.baseAddress) } } }; return out
    }
    static func transliterate(_ text: String) -> String {
        guard !text.isEmpty else { return "" }; let utf8 = Array(text.utf8); var cap = max(256, utf8.count * 6 + 32)
        while cap <= 1_048_576 {
            var out = [UInt8](repeating: 0, count: cap); let w = utf8.withUnsafeBufferPointer { src in out.withUnsafeMutableBufferPointer { sitara_transliterate_utf8(src.baseAddress, src.count, $0.baseAddress, $0.count) } }
            if w == 0 { return "" }; if w < cap || cap >= 1_048_576 { return String(decoding: out[..<min(w, out.count)], as: UTF8.self) }; cap *= 2
        }; return ""
    }
    static func activeLyricLine(startsMs: [Int64], positionMs: Int64) -> Int { startsMs.isEmpty ? -1 : startsMs.withUnsafeBufferPointer { Int(sitara_lyrics_active_line($0.baseAddress, $0.count, positionMs)) } }
    static func parseLyrics(_ raw: String, trackDurationSec: Double, isTtml: Bool? = nil) -> [LyricLine] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines); guard !trimmed.isEmpty else { return [] }
        let ttml = isTtml ?? ["<tt", "<p ", "<p>"].contains { trimmed.range(of: $0, options: .caseInsensitive) != nil }; let durMs = trackDurationSec > 0 ? Int64((trackDurationSec * 1000.0).rounded()) : 0
        guard let cPtr = Array(raw.utf8).withUnsafeBufferPointer({ sitara_parse_lyrics_json($0.baseAddress, $0.count, durMs, ttml ? 1 : 0) }) else { return [] }; defer { sitara_free_cstring(cPtr) }
        guard let data = String(cString: cPtr).data(using: .utf8), let decoded = try? JSONDecoder().decode([RawLine].self, from: data) else { return [] }
        return decoded.enumerated().map { idx, l in LyricLine(id: "\(idx)-\(l.s)", startMs: l.s, endMs: l.e, text: l.t, rom: "", voice: l.v, backgroundText: l.bg, words: l.w.map { LyricWord(text: $0.t, startMs: $0.s, endMs: $0.e) }) }
    }
    static func searchScore(query: String, title: String, artist: String, album: String) -> Float {
        let q = Array(query.utf8); let t = Array(title.utf8); let a = Array(artist.utf8); let al = Array(album.utf8)
        return q.withUnsafeBufferPointer { qp in t.withUnsafeBufferPointer { tp in a.withUnsafeBufferPointer { ap in al.withUnsafeBufferPointer { alp in sitara_search_score_utf8(qp.baseAddress, qp.count, tp.baseAddress, tp.count, ap.baseAddress, ap.count, alp.baseAddress, alp.count) } } } }
    }
}
final class SitaraStudioDspBridge: @unchecked Sendable {
    private let handle: OpaquePointer?; init() { handle = sitara_studio_dsp_new() }; deinit { if let handle { sitara_studio_dsp_free(handle) } }
    func reset() { if let handle { sitara_studio_dsp_reset(handle) } }
    func process(interleavedStereo: UnsafeMutablePointer<Float>, sampleCount: Int, sampleRate: UInt32, bandsDb: [Float], preampDb: Float = 0, spatialWidth: Float = 0, bassWarmth: Float = 0, vocalCut: Float = 0, crossfeedStrength: Float = 0, eqEnabled: Bool = true) {
        guard let handle, sampleCount >= 2, sampleRate >= 8_000 else { return }; let eq: Int32 = eqEnabled ? 1 : 0
        if bandsDb.isEmpty { sitara_studio_dsp_process_f32(handle, interleavedStereo, sampleCount, sampleRate, nil, 0, preampDb, spatialWidth, bassWarmth, vocalCut, crossfeedStrength, eq) }
        else { bandsDb.withUnsafeBufferPointer { sitara_studio_dsp_process_f32(handle, interleavedStereo, sampleCount, sampleRate, $0.baseAddress, $0.count, preampDb, spatialWidth, bassWarmth, vocalCut, crossfeedStrength, eq) } }
    }
    func processInterleavedF32(_ samples: inout [Float], sampleRate: UInt32, bandsDb: [Float], preampDb: Float = 0, spatialWidth: Float = 0, bassWarmth: Float = 0, vocalCut: Float = 0, crossfeedStrength: Float = 0, eqEnabled: Bool = true) {
        let count = samples.count; guard count >= 2 else { return }
        samples.withUnsafeMutableBufferPointer { buf in if let ptr = buf.baseAddress { process(interleavedStereo: ptr, sampleCount: count, sampleRate: sampleRate, bandsDb: bandsDb, preampDb: preampDb, spatialWidth: spatialWidth, bassWarmth: bassWarmth, vocalCut: vocalCut, crossfeedStrength: crossfeedStrength, eqEnabled: eqEnabled) } }
    }
}
final class SitaraDspAnalyzerBridge: @unchecked Sendable {
    private let handle: OpaquePointer?; let bandCount: Int
    init(fftSize: Int = 256, bandCount: Int = 24) { self.bandCount = max(1, min(128, bandCount)); self.handle = sitara_dsp_new(max(64, fftSize), self.bandCount) }
    deinit { if let handle { sitara_dsp_free(handle) } }; func reset() { if let handle { sitara_dsp_reset(handle) } }
    @discardableResult func feedF32(_ samples: [Float], channels: UInt32, sampleRate: UInt32) -> Bool { !samples.isEmpty && samples.withUnsafeBufferPointer { $0.baseAddress.map { feed(interleavedFloatSamples: $0, count: samples.count, channels: channels, sampleRate: sampleRate) } ?? false } }
    @discardableResult func feed(interleavedFloatSamples: UnsafePointer<Float>, count: Int, channels: UInt32, sampleRate: UInt32) -> Bool { guard let handle, count > 0, channels > 0, sampleRate > 0 else { return false }; return sitara_dsp_feed_f32(handle, interleavedFloatSamples, count, channels, sampleRate) != 0 }
    @discardableResult func copyBands(into dst: UnsafeMutablePointer<Float>, capacity: Int) -> Int { guard let handle, capacity > 0 else { return 0 }; return sitara_dsp_copy_bands(handle, dst, capacity) }
    func bands() -> [Float] { var out = [Float](repeating: 0, count: bandCount); let w = out.withUnsafeMutableBufferPointer { $0.baseAddress.map { copyBands(into: $0, capacity: bandCount) } ?? 0 }; for i in w..<bandCount { out[i] = 0 }; return out }
    func metrics() -> (bass: Float, mid: Float, treble: Float, rms: Float, lufs: Float, beatEnergy: Float) { guard let handle else { return (0, 0, 0, 0, -70, 0) }; let m = sitara_dsp_metrics(handle); return (m.bass, m.mid, m.treble, m.rms, m.lufs, m.beat_energy) }
    func truePeakDb() -> Float { handle.map { sitara_dsp_true_peak_db($0) } ?? -96.0 }; func bpm() -> Float { handle.map { sitara_dsp_bpm($0) } ?? 0.0 }
    @discardableResult func copyCamelotKey(into dst: UnsafeMutablePointer<UInt8>, capacity: Int) -> Int { guard let handle, capacity > 0 else { return 0 }; return sitara_dsp_camelot_key(handle, dst, capacity) }
    func camelotKey() -> String { var buf = [UInt8](repeating: 0, count: 16); let len = buf.withUnsafeMutableBufferPointer { $0.baseAddress.map { copyCamelotKey(into: $0, capacity: 16) } ?? 0 }; return len > 0 ? String(decoding: buf[..<min(len, 16)], as: UTF8.self) : "" }
}
final class SitaraLibraryIndexBridge: @unchecked Sendable {
    private let handle: OpaquePointer?
    init(entries: [(title: String, artist: String, album: String)]) {
        if entries.isEmpty { handle = sitara_library_index_new_packed(nil, 0); return }
        let cl: (String) -> String = { $0.replacingOccurrences(of: "\u{1E}", with: " ").replacingOccurrences(of: "\u{1F}", with: " ") }
        handle = Array(entries.map { "\(cl($0.title))\u{1F}\(cl($0.artist))\u{1F}\(cl($0.album))" }.joined(separator: "\u{1E}").utf8).withUnsafeBufferPointer { sitara_library_index_new_packed($0.baseAddress, $0.count) }
    }
    convenience init(tracks: [SitaraTrack]) { self.init(entries: tracks.map { ($0.title, $0.artist, $0.album) }) }
    deinit { if let handle { sitara_library_index_free(handle) } }
    var count: Int { handle.map { Int(sitara_library_index_len($0)) } ?? 0 }
    func search(query: String, limit: Int = 50) -> [Int] { searchScored(query: query, limit: limit).map(\.index) }
    func searchScored(query: String, limit: Int = 50) -> [(index: Int, score: Float)] {
        guard let handle, limit > 0, count > 0 else { return [] }; let cap = min(limit, count); var indices = [UInt32](repeating: 0, count: cap); var scores = [Float](repeating: 0, count: cap)
        let hits = Array(query.utf8).withUnsafeBufferPointer { qb in indices.withUnsafeMutableBufferPointer { ib in scores.withUnsafeMutableBufferPointer { sb in sitara_library_index_query(handle, qb.baseAddress, qb.count, limit, ib.baseAddress, sb.baseAddress, cap) } } }
        return hits > 0 ? (0..<min(hits, cap)).map { (index: Int(indices[$0]), score: scores[$0]) } : []
    }
}
enum ShowcaseCatalog {
    static let tracks: [SitaraTrack] = [
        make("showcase-canal", "en", title: "After Rain on Canal St.", artist: "Canal Quartet", album: "Late September", year: 2026, dur: 214, cover: "cover_01", script: "English · Synced TTML", src: "LRCLIB · Studio Sync", bpm: 118, key: "8A", wave: "triangle", arp: [0,2,4,6,5,4,2,7], pal: [0xFFBC866E, 0xFF47444A, 0xFF0C0C0C], mesh: [0xFF2A211E, 0xFF1F1E22, 0xFF141213, 0xFF08080A], sponsors: [.init(id: "canal-intro", startSec: 0, endSec: 11, category: "intro"), .init(id: "canal-outro", startSec: 196, endSec: 214, category: "outro")], scale: [220,261.63,293.66,329.63,392,440,523.25,587.33], chords: [[220,261.63,329.63,392],[174.61,220,261.63,329.63],[196,246.94,293.66,392],[164.81,246.94,293.66,329.63]], lyrics: [(0,"Wet cobblestones hold the sodium glow after nine",""),(12,"A tenor saxophone answers a cab horn down the block",""),(26,"Steam rises slow from the grate by the corner bakery",""),(42,"Brushwork on snare keeps time with the awning drip",""),(58,"Letters in a coat pocket dry beside the radiator",""),(76,"Half-empty espresso cools near the fogged storefront glass",""),(94,"Walk home past the iron bridge before the midnight train",""),(114,"Late September leaves settle quiet on the avenue","")]),
        make("showcase-meghla", "bn", title: "বর্ষার চিঠি", artist: "Srabon Ensemble", album: "Padma Tapes", year: 2025, dur: 247, cover: "cover_02", script: "বাংলা · Offline transliteration", src: "LRCLIB · Bangla Sync", bpm: 96, key: "8B", wave: "sine", arp: [0,1,3,4,5,4,3,2], pal: [0xFF7B94AC, 0xFF415156, 0xFF0C0C0C], mesh: [0xFF1B2229, 0xFF171E22, 0xFF0F1216, 0xFF08080A], scale: [261.63,293.66,329.63,392,440,523.25,587.33,659.25], chords: [[196,261.63,329.63,392],[174.61,220,293.66,349.23],[164.81,246.94,329.63,392],[146.83,220,261.63,329.63]], lyrics: [(0,"পদ্মার তীরে জমেছে শ্রাবণের কালো মেঘ","Padmar tire jomechhe shraboner kalo megh"),(16,"টিনের চালে ঝরে পড়ে অচেনা বৃষ্টির গান","Tiner chale jhore pore ochena brishtir gaan"),(34,"হলুদ খামে বাঁধা আছে ভেজা বিকেলের চিঠি","Holud khame bandha achhe bheja bikeler chithi"),(52,"নৌকার পালে লাগে ভেজা বাতাসের টান","Noukar pale lage bheja batasher taan"),(72,"ঘাটের সিঁড়িতে জ্বলে ছোট্ট মাটির প্রদীপ","Ghater shirite jwole chhotto matir prodip"),(94,"সন্ধ্যা নামলে শোনা যায় দূর থেকে বাঁশির সুর","Shondhya namle shona jay dur theke banshir shur"),(118,"বৃষ্টি থেমে গেলে আকাশে ভাসে ধূসর আলো","Brishti theme gele akashe bhase dhushor alo")]),
        make("showcase-lahore", "ur", rtl: true, title: "شامِ لاہور", artist: "Noor & Ensemble", album: "Old City Courtyard", year: 2025, dur: 198, cover: "cover_03", script: "اردو RTL · Offline transliteration", src: "LRCLIB · Urdu RTL", bpm: 104, key: "9A", wave: "triangle", arp: [0,2,3,4,6,5,4,2], pal: [0xFFD7925D, 0xFFA0785C, 0xFF190C0C], mesh: [0xFF2B1D15, 0xFF241B16, 0xFF160F0D, 0xFF08080A], scale: [220,233.08,277.18,293.66,329.63,349.23,415.3,440], chords: [[220,277.18,329.63,415.3],[174.61,220,277.18,349.23],[196,233.08,293.66,349.23],[164.81,220,277.18,329.63]], lyrics: [(0,"پرانے آنگن میں ڈھلتی ہے لاہور کی شام","Purane aangan mein dhalti hai Lahore ki shaam"),(14,"منڈیروں پر اترتا ہے سُرمئی سا سکون","Munderon par utarta hai surmai sa sukoon"),(30,"تانپورے کے تاروں سے جاگتی ہے مدھم صدا","Tanpure ke taaron se jaagti hai madham sadaa"),(48,"چائے کی پیالی میں ٹھہری ہے گزرے وقت کی بات","Chai ki pyali mein thehri hai guzre waqt ki baat"),(66,"جھروکوں سے آتی ہے رات کی ٹھنڈی ہوا","Jharokhon se aati hai raat ki thandi hawa"),(86,"خاموش گلیوں میں گونجتا ہے بانسری کا راگ","Khamosh galiyon mein goonjta hai bansuri ka raag"),(108,"صبح تک جاگتی رہتی ہے محفل کی روشنی","Subah tak jaagti rehti hai mehfil ki roshni")]),
        make("showcase-shinya", "ja", title: "深夜電車", artist: "Haru Takahashi", album: "Chuo Line Studies", year: 2026, dur: 248, cover: "cover_04", script: "日本語 · Offline Romaji karaoke", src: "KuGou · Japanese", bpm: 112, key: "10B", wave: "sine", arp: [0,3,5,7,6,4,3,5], pal: [0xFFD8AC89, 0xFF282721, 0xFF0C0C0C], mesh: [0xFF26201A, 0xFF1C1B17, 0xFF111110, 0xFF08080A], sponsors: [.init(id: "shinya-intermission", startSec: 118, endSec: 132, category: "sponsor")], scale: [293.66,329.63,369.99,440,493.88,587.33,659.25,739.99], chords: [[246.94,293.66,369.99,440],[196,246.94,293.66,369.99],[220,277.18,329.63,440],[185,220,293.66,369.99]], lyrics: [(0,"深夜のホームで最終電車を待っている","Shinya no hoomu de saishuu densha o matte iru"),(18,"窓ガラスに映る街の灯りが流れていく","Madogarasu ni utsuru machi no akari ga nagarete iku"),(36,"高架線を渡る鉄の響きが夜に溶ける","Koukasen o wataru tetsu no hibiki ga yoru ni tokeru"),(56,"誰もいない車両で古いカセットを巻き戻す","Dare mo inai sharyou de furui kasetto o makimodosu"),(78,"遠い踏切の鐘が静かな風に揺れる","Tooi fumikiri no kane ga shizuka na kaze ni yureru"),(102,"夜明け前の駅に白い息がほどけていく","Yoake mae no eki ni shiroi iki ga hodokete iku")]),
        make("showcase-saebyeok", "ko", title: "새벽 공기", artist: "Minho Park", album: "Taebaek Ridge", year: 2025, dur: 226, cover: "cover_05", script: "한국어 · Offline Hangul transliteration", src: "LRCLIB · Korean Sync", bpm: 98, key: "7A", wave: "triangle", arp: [0,2,3,5,7,5,3,1], pal: [0xFF70859F, 0xFF9096A0, 0xFF0C0C13], mesh: [0xFF1A2029, 0xFF20232B, 0xFF111218, 0xFF08080A], scale: [220,246.94,293.66,329.63,392,440,493.88,587.33], chords: [[220,261.63,329.63,392],[196,246.94,293.66,349.23],[174.61,220,261.63,329.63],[164.81,207.65,246.94,329.63]], lyrics: [(0,"태백의 능선 위로 푸른 새벽이 번진다",""),(16,"차가운 밤공기 속에 소나무 향기가 흐른다",""),(34,"멀리 계곡을 따라 안개가 천천히 깨어난다",""),(52,"젖은 바위 틈으로 맑은 물소리가 울린다",""),(72,"구름 너머로 옅은 아침 빛이 스며든다","")]),
        make("showcase-belaya", "ru", title: "Белая ночь", artist: "Elena Voronova", album: "Baltic Horizon", year: 2025, dur: 254, cover: "cover_06", script: "Кириллица · Offline Cyrillic transliteration", src: "LRCLIB · Cyrillic Sync", bpm: 92, key: "6B", wave: "sine", arp: [0,1,2,4,5,4,2,0], pal: [0xFFEAD9D4, 0xFF9F9D9F, 0xFF0C0C0C], mesh: [0xFF272425, 0xFF1F1E20, 0xFF131214, 0xFF08080A], sponsors: [.init(id: "belaya-intro", startSec: 0, endSec: 9, category: "intro")], scale: [196,220,261.63,293.66,329.63,392,440,523.25], chords: [[196,246.94,293.66,392],[174.61,220,261.63,349.23],[164.81,196,246.94,329.63],[146.83,196,220,293.66]], lyrics: [(0,"Над заливом не гаснет бледный северный свет",""),(16,"Тёплый ветер листает страницы у открытых окон",""),(34,"Мосты замерли в тихом отражении воды",""),(54,"До самого утра звучит негромкий рояль",""),(74,"Белая ночь бережёт шаги на пустой набережной","")]),
        make("showcase-tape04", "en", title: "Analog Tape Study 04", artist: "Klaus Richter", album: "Frankfurt Studio Works", year: 2024, dur: 232, cover: "cover_07", script: "English · Studio LRC", src: "LRCLIB · Studio Sync", bpm: 108, key: "11B", wave: "triangle", arp: [0,2,4,5,6,4,2,1], pal: [0xFFE6D1B6, 0xFF57514A, 0xFF0C0C0C], mesh: [0xFF25221E, 0xFF1D1B18, 0xFF121110, 0xFF08080A], scale: [246.94,277.18,329.63,369.99,415.3,493.88,554.37,659.25], chords: [[246.94,293.66,369.99,440],[220,277.18,329.63,415.3],[196,246.94,293.66,369.99],[185,220,277.18,329.63]], lyrics: [(0,"Quarter-inch oxide turns steady on brass reels",""),(16,"Warm bias hum fills the oak control room",""),(34,"Spring reverb trails decay into quiet wood",""),(54,"Three microphones catch the felt hammers breathing",""),(74,"Pencil marks trace splice edits along the score","")]),
        make("showcase-pavilion", "en", title: "Glass Pavilion", artist: "Claire Delacroix", album: "Pavillon de Verre", year: 2025, dur: 218, cover: "cover_08", script: "English · Acoustic LRC", src: "LRCLIB · Studio Sync", bpm: 102, key: "9B", wave: "sine", arp: [0,4,2,5,7,4,6,3], pal: [0xFFD7B685, 0xFFAA9B86, 0xFF303021], mesh: [0xFF24211A, 0xFF1E1D17, 0xFF141410, 0xFF08080A], scale: [220,261.63,329.63,392,440,523.25,659.25,783.99], chords: [[220,261.63,329.63,440],[196,246.94,293.66,392],[174.61,220,261.63,349.23],[164.81,196,246.94,329.63]], lyrics: [(0,"Afternoon sun slants across the limestone floor",""),(15,"Cello harmonics linger near the tall steel frame",""),(32,"Shadows of cypress trees lengthen on the terrace",""),(50,"Water in the courtyard holds the pale sky still",""),(70,"Evening settles softly inside the glass pavilion","")]),
        make("showcase-saltwater", "en", title: "Saltwater Radio", artist: "Tide & Copper", album: "North Atlantic", year: 2025, dur: 264, cover: "cover_09", script: "English · Broadcast LRC", src: "LRCLIB · Studio Sync", bpm: 114, key: "5A", wave: "triangle", arp: [0,2,4,6,5,3,2,1], pal: [0xFF8E8E8E, 0xFF3A3A3A, 0xFF0C0C0C], mesh: [0xFF202022, 0xFF18181A, 0xFF101012, 0xFF08080A], sponsors: [.init(id: "saltwater-outro", startSec: 242, endSec: 264, category: "outro")], scale: [196,233.08,261.63,293.66,349.23,392,466.16,523.25], chords: [[196,233.08,293.66,392],[174.61,220,261.63,349.23],[155.56,196,233.08,293.66],[146.83,196,220,293.66]], lyrics: [(0,"Shortwave static drifts across the harbour buoy",""),(16,"Shipping forecasts echo past the stone breakwater",""),(36,"Salt crust dries pale along the copper antenna",""),(56,"Midnight watch keeps the beacon turning steady","")]),
        make("showcase-cedar", "en", title: "Cedar & Brass", artist: "Kamal & Strings", album: "Acoustic Sessions IV", year: 2026, dur: 242, cover: "cover_10", script: "English · Chamber LRC", src: "LRCLIB · Studio Sync", bpm: 94, key: "4B", wave: "sine", arp: [0,1,3,5,4,3,2,0], pal: [0xFFAE9368, 0xFF2B2924, 0xFF0C0C0C], mesh: [0xFF231F19, 0xFF1B1916, 0xFF11100E, 0xFF08080A], scale: [220,246.94,277.18,329.63,369.99,440,493.88,554.37], chords: [[220,277.18,329.63,415.3],[196,246.94,293.66,369.99],[174.61,220,277.18,329.63],[164.81,220,246.94,329.63]], lyrics: [(0,"Rosined bow meets aged cedar in the small hall",""),(15,"Muted flugelhorn answers from the back corner",""),(33,"Wooden floorboards hold the resonance of low strings",""),(52,"Every breath stays close inside the ribbon mic","")]),
    ]
    static var defaultPlaylists: [UserPlaylist] { let m = Dictionary(uniqueKeysWithValues: tracks.map { ($0.id, $0) }); return [UserPlaylist(id: "pl-night", name: "Late Night", tracks: ["showcase-canal","showcase-shinya","showcase-pavilion"].compactMap { m[$0] }), UserPlaylist(id: "pl-monsoon", name: "Padma & Courtyard", tracks: ["showcase-meghla","showcase-lahore","showcase-cedar"].compactMap { m[$0] })] }
    static let defaultLikedIds: Set<String> = ["showcase-canal", "showcase-shinya"]
    private static func make(_ id: String, _ lang: String, rtl: Bool = false, title: String, artist: String, album: String, year: Int, dur: Double, cover: String, script: String, src: String, bpm: Double, key: String, wave: String, arp: [Int], pal: [UInt32], mesh: [UInt32], sponsors: [SponsorSegment] = [], scale: [Double], chords: [[Double]], lyrics raw: [(Double, String, String)]) -> SitaraTrack {
        let totalMs = Int64((dur * 1000.0).rounded())
        let built = raw.enumerated().map { i, x in LyricLine(id: "\(id)-line-\(i)", startMs: Int64((x.0 * 1000.0).rounded()), endMs: i + 1 < raw.count ? Int64((raw[i + 1].0 * 1000.0).rounded()) : max(Int64((x.0 * 1000.0).rounded()) + 4_000, totalMs), text: x.1, rom: x.2) }
        return SitaraTrack(id: id, title: title, artist: artist, album: album, durationSec: dur, year: year, lang: lang, isRtl: rtl, isLocal: false, coverAsset: cover, paletteArgb: pal, meshArgb: mesh, waveKind: wave, bpm: bpm, camelotKey: key, scaleHz: scale, chordsHz: chords, arpPattern: arp, scriptLabel: script, lyricsSource: src, lyrics: built, sponsorSegments: sponsors)
    }
}
enum S {
    private static let table: [String: (en: String, bn: String)] = [
        "nav_home": ("Home", "হোম"), "nav_search": ("Search", "খুঁজুন"), "nav_library": ("Library", "লাইব্রেরি"), "nav_equalizer": ("Equalizer", "ইকুয়ালাইজার"), "nav_settings": ("Settings", "সেটিংস"),
        "nav_home_short": ("Home", "হোম"), "nav_search_short": ("Search", "খুঁজুন"), "nav_library_short": ("Library", "লাইব্রেরি"), "nav_eq_short": ("EQ", "ইকিউ"), "nav_settings_short": ("Settings", "সেটিংস"),
        "command_palette": ("Command palette", "কমান্ড প্যালেট"), "cmd_placeholder": ("Jump to track or studio action", "গান বা স্টুডিও কাজ খুঁজুন"), "playback_menu": ("Playback", "প্লেব্যাক"),
        "quick_actions": ("Actions", "দ্রুত কাজ"), "studio_tools": ("Studio tools", "স্টুডিও টুলস"), "playlists": ("Playlists", "প্লেলিস্ট"), "tracks": ("Tracks", "গান"),
        "close": ("Close", "বন্ধ করুন"), "done": ("Done", "সম্পন্ন"), "cancel": ("Cancel", "বাতিল"), "create": ("Create", "তৈরি করুন"), "clear": ("Clear", "মুছুন"), "off_label": ("Off", "বন্ধ"),
        "action_play": ("Play", "বাজান"), "action_pause": ("Pause", "বিরতি"), "action_next": ("Next track", "পরের গান"), "action_previous": ("Previous track", "আগের গান"),
        "action_like": ("Like", "পছন্দ করুন"), "action_unlike": ("Unlike", "পছন্দ সরান"), "add_to_playlist": ("Add to playlist", "প্লেলিস্টে যোগ করুন"),
        "open_now_playing": ("Now playing", "এখন চলছে"), "dismiss_player": ("Dismiss player", "প্লেয়ার বন্ধ করুন"), "no_track_selected": ("Select a track to play.", "শুনতে একটি গান বেছে নিন।"),
        "mode_playing": ("Playing", "চলছে"), "mode_lyrics": ("Lyrics", "লিরিকস"), "mode_queue": ("Queue", "পরবর্তী"), "shuffle": ("Shuffle", "শাফল"), "repeat": ("Repeat", "রিপিট"),
        "speed_label": ("Playback speed", "প্লেব্যাক গতি"), "sleep_short": ("Sleep", "স্লিপ"), "sleep_timer": ("Sleep timer", "স্লিপ টাইমার"), "ab_loop": ("A-B loop", "A–B প্র্যাকটিস লুপ"),
        "sponsorblock_toggle": ("SponsorBlock auto-skip", "SponsorBlock স্বয়ংক্রিয় স্কিপ"), "tracks_count": ("tracks", "টি গান"), "harmonic_sort": ("Harmonic mix", "হারমোনিক ক্রম"),
        "offline_studio_badge": ("Offline studio · 10 tracks", "অফলাইন স্টুডিও · ১০টি গান"), "studio_ready_badge": ("Sitara Studio", "সিতারা স্টুডিও"), "featured_session": ("Featured session", "নির্বাচিত সেশন"),
        "play_session": ("Play session", "এখনই শুনুন"), "editorial_albums": ("Editorial releases", "নির্বাচিত অ্যালবাম"), "quick_picks": ("Quick picks", "দ্রুত পছন্দ"),
        "charts_heading": ("Trending charts", "জনপ্রিয় তালিকা"), "indexed_catalogue": ("Indexed catalogue", "সংরক্ষিত তালিকা"), "search_results": ("Results", "ফলাফল"),
        "search_empty": ("No matching tracks found.", "কোনো গান পাওয়া যায়নি।"), "search_placeholder": ("Search songs, artists, or albums", "গান, শিল্পী বা অ্যালবাম খুঁজুন"), "recent_searches": ("Recent searches", "সাম্প্রতিক অনুসন্ধান"),
        "lib_all": ("All", "সব গান"), "lib_liked": ("Liked", "পছন্দ"), "lib_local": ("Local", "লোকাল"), "lib_playlists": ("Playlists", "প্লেলিস্ট"),
        "new_playlist": ("New playlist", "নতুন প্লেলিস্ট"), "playlist_name": ("Playlist name", "প্লেলিস্টের নাম"), "import_audio": ("Import", "ইমপোর্ট"), "import_audio_full": ("Import local audio files", "লোকাল অডিও ফাইল যোগ করুন"),
        "empty_liked": ("Tap the heart on any track to save it here.", "পছন্দের গান এখানে দেখতে হার্ট আইকনে ট্যাপ করুন।"), "empty_local": ("Import FLAC, MP3, WAV, M4A, or Opus files from Files.", "ফাইল থেকে FLAC, MP3, WAV, M4A বা Opus গান যোগ করুন।"),
        "favorites_mix": ("Favorites mix", "পছন্দের মিক্স"), "empty_playlists": ("Create a playlist or add songs from your library.", "নতুন প্লেলিস্ট তৈরি করুন বা গান যোগ করুন।"),
        "eq_reset": ("Reset", "রিসেট"), "pure_direct": ("Pure Direct", "পিওর ডাইরেক্ট"), "disable_pure": ("Disable Pure Direct", "পিওর ডাইরেক্ট বন্ধ করুন"), "enable_pure": ("Enable Pure Direct", "পিওর ডাইরেক্ট চালু করুন"),
        "pure_notice": ("Pure Direct active. EQ, AutoEQ, Sing, and Crossfeed bypassed.", "পিওর ডাইরেক্ট চালু আছে। ইকিউ, AutoEQ, সিং ও ক্রসফিড বাইপাসড।"),
        "enable_dsp": ("DSP", "DSP চালু করুন"), "eq_enable": ("10-band EQ", "১০-ব্যান্ড ইকিউ"), "eq_preset": ("Preset", "প্রিসেট"),
        "curve_pure": ("Pure bypass · unity", "পিওর বাইপাস (ইউনিটি)"), "curve_active": ("Combined response curve", "সমন্বিত রেসপন্স কার্ভ"),
        "preamp": ("Preamp", "প্রি-অ্যাম্প"), "acoustic_staging": ("Acoustic staging", "অ্যাকুস্টিক স্টেজিং"), "sing_vocal_cut": ("Sitara Sing vocal cut", "সিতারা সিং ভোকাল কাট"),
        "spatial_width": ("Soundstage width", "সাউন্ডস্টেজ প্রস্থ"), "bass_warmth": ("Bass warmth", "বেস উষ্ণতা"), "crossfeed": ("Bauer crossfeed", "ক্রসফিড"),
        "xf_off": ("Off", "বন্ধ"), "xf_natural": ("Natural", "ন্যাচারাল"), "xf_studio": ("Studio", "স্টুডিও"), "xf_open": ("Open", "ওপেন"), "signal_path": ("Signal Path", "সিগন্যাল পথ"),
        "pure_bypass_title": ("Pure Direct bypass", "পিওর ডাইরেক্ট বাইপাস"), "pure_bypass_sub": ("Bypasses EQ, AutoEQ, Sing, Crossfeed, Spatial & Limiter.", "ইকিউ, AutoEQ, সিং, ক্রসফিড, স্পেশাল ও লিমিটার বাইপাস করে।"),
        "status_pure": ("PURE", "পিওর"), "status_bypassed": ("BYPASSED", "বন্ধ"), "status_active": ("ACTIVE", "সক্রিয়"),
        "translit_toggle": ("Transliterate", "অফলাইন লিপ্যন্তর"), "transliteration": ("Offline transliteration", "অফলাইন লিপ্যন্তর"), "fetch_lyrics": ("Fetch lyrics", "লিরিকস আনুন"),
        "no_lyrics_loaded": ("No synced lyrics loaded for this track.", "এই গানের জন্য কোনো সিঙ্কড লিরিকস নেই।"), "poster_studio": ("Poster Studio", "পোস্টার স্টুডিও"),
        "poster_glass": ("Liquid glass", "লিকুইড গ্লাস"), "poster_vinyl": ("Vinyl", "ভিনাইল"), "poster_editorial": ("Editorial", "এডিটোরিয়াল"), "poster_neon": ("Neon mesh", "নিয়ন মেশ"),
        "include_translit": ("Include transliteration", "লিপ্যন্তর দেখান"), "poster_style": ("Card style", "কার্ড ধরন"), "poster_aspect": ("Aspect ratio", "আকার"),
        "poster_lines": ("Select 1 to 4 lines", "১ থেকে ৪টি লাইন বাছুন"), "poster_export": ("Export PNG", "PNG এক্সপোর্ট"), "share_poster": ("Share PNG", "শেয়ার করুন"), "export_failed": ("Could not render PNG.", "PNG তৈরি করা যায়নি।"),
        "appearance": ("Appearance", "চেহারা"), "theme_mode": ("Theme mode", "থিম মোড"), "theme_dark": ("Dark", "ডার্ক"), "theme_light": ("Light", "লাইট"), "theme_system": ("System", "সিস্টেম"),
        "surface_material": ("Surface material", "সারফেস মেটেরিয়াল"), "mat_glass": ("Glass", "গ্লাস"), "mat_minimal": ("Minimal", "মিনিমাল"), "mat_oled": ("OLED", "পিওর OLED"),
        "palettes": ("Sitara palettes", "Sitara প্যালেট"), "pal_sitara": ("Carbon", "কার্বন"), "pal_saffron": ("Amber", "জাফরান"), "pal_lotus": ("Lotus", "পদ্ম"),
        "pal_indigo": ("Indigo", "নীল কালি"), "pal_harbour": ("Harbour", "বন্দর"), "pal_monsoon": ("Monsoon", "বর্ষা"), "pal_tea": ("Tea", "চা বাগান"),
        "language": ("Language", "ভাষা"), "playback_audio": ("Audio & playback", "অডিও ও প্লেব্যাক"), "taste_dna": ("Taste DNA", "টেস্ট ডিএনএ"), "open_dna": ("Inspect", "দেখুন"),
        "dna_plays": ("Plays", "মোট প্লে"), "dna_diversity": ("Diversity", "বৈচিত্র্য"), "dna_pure": ("Pure ratio", "পিওর অনুপাত"), "dna_top_artists": ("Top artists", "শীর্ষ শিল্পী"),
        "backup_title": ("Library backup (JSON v2)", "লাইব্রেরি ব্যাকআপ (JSON)"), "backup_sub": ("Export or restore likes, playlists, history, and settings.", "পছন্দ, প্লেলিস্ট, ইতিহাস ও সেটিংস এক্সপোর্ট বা রিস্টোর করুন।"),
        "backup_export": ("Export JSON", "ব্যাকআপ এক্সপোর্ট"), "backup_import": ("Restore JSON", "ব্যাকআপ ইমপোর্ট"), "backup_exported": ("Exported v2 JSON", "ব্যাকআপ JSON প্রস্তুত"),
        "share": ("Share", "শেয়ার"), "backup_restored": ("Backup restored cleanly.", "ব্যাকআপ সফলভাবে রিস্টোর হয়েছে।"), "backup_invalid": ("Invalid or unsupported backup file.", "ব্যাকআপ ফাইলটি সঠিক নয়।"),
        "about_sitara": ("Sitara v8.1.0", "সিতারা v8.1.0"), "license_notice": ("Open source under GNU GPL-3.0 · Zero cloud telemetry · Rust Core DSP.", "GNU GPL-3.0 মুক্ত উৎস · কোনো ক্লাউড ট্র্যাকিং নেই · Rust Core DSP।"),
        "status_sponsor_skipped": ("Skipped segment via SponsorBlock", "SponsorBlock অংশ বাদ দেওয়া হয়েছে"),
        "status_pure_on": ("Pure Direct enabled", "পিওর ডাইরেক্ট চালু হয়েছে"), "status_pure_off": ("Studio DSP enabled", "স্টুডিও DSP চালু হয়েছে"),
        "status_eq_reset": ("Equalizer reset to flat", "ইকুয়ালাইজার ফ্ল্যাট করা হয়েছে"), "status_lyrics_loaded": ("Synced lyrics updated", "সিঙ্কড লিরিকস যুক্ত হয়েছে"),
        "status_lyrics_unavailable": ("No synced lyrics found", "সিঙ্কড লিরিকস পাওয়া যায়নি"), "status_imported_audio": ("Local audio imported", "লোকাল অডিও যোগ হয়েছে"),
    ]
    static let allKeys: [String] = Array(table.keys).sorted()
    static func string(_ key: String, language: SitaraLanguage) -> String { guard let p = table[key] else { return key }; return language == .bn ? p.bn : p.en }
    static func t(_ key: String, _ language: SitaraLanguage) -> String { string(key, language: language) }
}
