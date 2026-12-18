import Foundation

enum SitaraLanguage: String, Codable, CaseIterable, Sendable { case en, bn }
enum SitaraThemeMode: String, Codable, CaseIterable, Sendable { case dark, light, system }
enum SurfaceMaterial: String, Codable, CaseIterable, Sendable { case liquidGlass, studioMinimal, pureOled }
enum PlayerArtStyle: String, Codable, CaseIterable, Sendable { case sleeve, fullBleed, vinyl }
enum RepeatMode: String, Codable, CaseIterable, Sendable { case off, all, one }
enum SignalNodeStatus: String, Codable, Equatable, Sendable { case pure, processed, bypassed }

enum SitaraPalette: String, Codable, CaseIterable, Identifiable, Sendable {
    case sitara, saffronDusk = "saffron-dusk", lotus, indigoInk = "indigo-ink", harbour, monsoon, teaGarden = "tea-garden"
    var id: String { rawValue }
    var accentHex: UInt32 { swatchHex }
    var swatchHex: UInt32 {
        switch self {
        case .sitara: return 0xFFF5F5F7
        case .saffronDusk: return 0xFFE8963A
        case .lotus: return 0xFFDC6B8E
        case .indigoInk: return 0xFF8B93F2
        case .harbour: return 0xFF5FA8F5
        case .monsoon: return 0xFF22C58B
        case .teaGarden: return 0xFF6CD460
        }
    }
}

enum CrossfeedMode: String, Codable, CaseIterable, Hashable, Sendable {
    case off, natural, studio, open
    var strength: Float {
        switch self {
        case .off: return 0
        case .natural: return 0.35
        case .studio: return 0.55
        case .open: return 0.72
        }
    }
    var label: String { rawValue.capitalized }
}

struct SponsorSegment: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id, category, label: String; let startSec, endSec: Double
    init(id: String? = nil, startSec: Double, endSec: Double, category: String, label: String? = nil) {
        self.id = id ?? "\(category)-\(Int((startSec * 1000).rounded()))-\(Int((endSec * 1000).rounded()))"
        self.startSec = startSec; self.endSec = endSec; self.category = category; self.label = label ?? category.capitalized
    }
    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.init(id: try c.decodeIfPresent(String.self, forKey: .id), startSec: try c.decode(Double.self, forKey: .startSec),
                  endSec: try c.decode(Double.self, forKey: .endSec), category: try c.decode(String.self, forKey: .category),
                  label: try c.decodeIfPresent(String.self, forKey: .label))
    }
}

struct LyricWord: Codable, Equatable, Hashable, Sendable {
    let text: String; let startMs, endMs: Int64
    var startSec: Double { Double(startMs) / 1000.0 }; var endSec: Double { Double(endMs) / 1000.0 }
}

struct LyricLine: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id, text, rom, voice: String; let startMs, endMs: Int64; let backgroundText: String?; let words: [LyricWord]
    var startSec: Double { Double(startMs) / 1000.0 }; var endSec: Double { Double(endMs) / 1000.0 }
    init(id: String? = nil, startMs: Int64, endMs: Int64, text: String, rom: String = "",
         voice: String = "lead", backgroundText: String? = nil, words: [LyricWord] = []) {
        self.id = id ?? "\(startMs)-\(text.prefix(16))"; self.startMs = startMs; self.endMs = max(startMs, endMs)
        self.text = text; self.rom = rom; self.voice = voice; self.backgroundText = backgroundText; self.words = words
    }
}

struct SitaraTrack: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id, title, artist, album, lang, waveKind, camelotKey, formatLabel, codecDetail, scriptLabel, lyricsSource: String
    let durationSec, bpm: Double; let year: Int; let isRtl, isLocal, isYouTube, explicit: Bool
    let localFileURL: URL?; let coverAsset, artworkUrl, artistId: String?
    let paletteArgb, meshArgb: [UInt32]; let scaleHz: [Double]; let chordsHz: [[Double]]; let arpPattern: [Int]
    var lyrics: [LyricLine]; var sponsorSegments: [SponsorSegment]

    init(
        id: String, title: String, artist: String, album: String = "", durationSec: Double = 0, year: Int = 2026,
        lang: String = "en", isRtl: Bool = false, isLocal: Bool? = nil, isYouTube: Bool = false,
        localFileURL: URL? = nil, coverAsset: String? = nil, artworkUrl: String? = nil,
        paletteArgb: [UInt32] = [0xFFF5B841, 0xFF08080A, 0xFF141418],
        meshArgb: [UInt32] = [0xFF1C1C24, 0xFF241E18, 0xFF15151B, 0xFF08080A],
        waveKind: String = "triangle", bpm: Double = 110, camelotKey: String = "8A",
        scaleHz: [Double] = [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
        chordsHz: [[Double]] = [[220, 261.63, 329.63, 392]], arpPattern: [Int] = [0, 2, 4, 6],
        formatLabel: String = "OPUS 160K", codecDetail: String = "32-bit Float Synth PCM",
        scriptLabel: String = "", lyricsSource: String = "", lyrics: [LyricLine] = [],
        sponsorSegments: [SponsorSegment] = [], explicit: Bool = false, artistId: String? = nil
    ) {
        self.id = id; self.title = title; self.artist = artist; self.album = album; self.durationSec = durationSec
        self.year = year; self.lang = lang; self.isRtl = isRtl; self.isLocal = isLocal ?? (localFileURL != nil)
        self.isYouTube = isYouTube; self.localFileURL = localFileURL; self.coverAsset = coverAsset; self.artworkUrl = artworkUrl
        self.paletteArgb = paletteArgb; self.meshArgb = meshArgb; self.waveKind = waveKind; self.bpm = bpm
        self.camelotKey = camelotKey; self.scaleHz = scaleHz; self.chordsHz = chordsHz; self.arpPattern = arpPattern
        self.formatLabel = formatLabel; self.codecDetail = codecDetail; self.scriptLabel = scriptLabel
        self.lyricsSource = lyricsSource; self.lyrics = lyrics; self.sponsorSegments = sponsorSegments
        self.explicit = explicit; self.artistId = artistId
    }
}

struct UserPlaylist: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String; var name: String; var tracks: [SitaraTrack]
}

enum EqPreset: String, Codable, CaseIterable, Hashable, Sendable {
    case flat, bassBoost, trebleBoost, vocal, rock, pop, classical, electronic, acoustic, lateNight, custom
    private var spec: (label: String, bands: [Float]) {
        switch self {
        case .flat: ("Flat", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0])
        case .bassBoost: ("Bass boost", [6, 5, 4, 2, 0, 0, 0, 0, 0, 0])
        case .trebleBoost: ("Treble boost", [0, 0, 0, 0, 0, 1, 2, 4, 5, 6])
        case .vocal: ("Vocal", [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1])
        case .rock: ("Rock", [4, 3, 1, -1, -2, -1, 1, 3, 4, 4])
        case .pop: ("Pop", [-1, 0, 2, 3, 4, 3, 1, 0, -1, -1])
        case .classical: ("Classical", [3, 2, 1, 0, 0, 0, -1, 0, 2, 3])
        case .electronic: ("Electronic", [5, 4, 1, 0, -2, 1, 0, 2, 4, 5])
        case .acoustic: ("Acoustic", [3, 2, 1, 1, 2, 2, 3, 3, 2, 1])
        case .lateNight: ("Late night", [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3])
        case .custom: ("Custom", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0])
        }
    }
    var label: String { spec.label }; var bandsDb: [Float] { spec.bands }
    var preampDb: Float { -max(0, bandsDb.max() ?? 0) }
}

enum AutoEqProfile: String, Codable, CaseIterable, Hashable, Sendable {
    case off, harmanReference, airpodsPro2, sonyWh1000Xm5, sennheiserHd600
    case sennheiserHd650, moondropBlessing3, appleEarpods, beyerDt770, athM50x, hifimanSundara
    private var spec: (label: String, bands: [Float], preamp: Float) {
        switch self {
        case .off: ("Off / Direct", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0], 0)
        case .harmanReference: ("Harman Over-Ear 2019", [3, 4, 2, 0, -1, 0, 2, 3, 2, 1], -4)
        case .airpodsPro2: ("Apple AirPods Pro 2", [2, 1, -1, -2, 0, 1, 2, 3, 2, 3], -3)
        case .sonyWh1000Xm5: ("Sony WH-1000XM5", [-4, -5, -4, -2, 1, 2, 3, 4, 2, 3], -4)
        case .sennheiserHd600: ("Sennheiser HD 600", [5, 4, 1, 0, -1, -1, -1, 0, 1, 2], -5)
        case .sennheiserHd650: ("Sennheiser HD 650", [5, 3, -1, -2, -1, 0, 2, 3, 2, 2], -5)
        case .moondropBlessing3: ("Moondrop Blessing 3 IEM", [3, 2, 1, 0, 0, -1, -1, 1, 0, 1], -3)
        case .appleEarpods: ("Apple EarPods", [6, 5, 2, -1, -2, -1, 1, 3, 4, 5], -6)
        case .beyerDt770: ("Beyerdynamic DT 770 Pro", [2, 1, 0, 1, 1, 0, 1, -3, -4, -1], -2)
        case .athM50x: ("Audio-Technica ATH-M50x", [-1, -2, -2, 0, 1, 2, 1, -2, 1, 2], -2)
        case .hifimanSundara: ("HiFiMAN Sundara Planar", [4, 3, 1, 0, 0, 1, 2, 0, -1, 1], -4)
        }
    }
    var label: String { spec.label }; var bandsDb: [Float] { spec.bands }; var preampDb: Float { spec.preamp }
}

struct SignalNode: Identifiable, Codable, Equatable, Sendable {
    let id, title, detail: String; let status: SignalNodeStatus
    init(id: String? = nil, title: String, detail: String, status: SignalNodeStatus) {
        self.id = id ?? title; self.title = title; self.detail = detail; self.status = status
    }
}

struct AudioSignalPath: Equatable, Sendable {
    let verdictReason, bitDepthLabel, compactBadge: String; let sampleRateHz, channelCount: Int
    let camelotKey: String?; let nodes: [SignalNode]
}

struct SonicArtistStat: Identifiable, Equatable, Sendable {
    var id: String { name }; let name: String; let plays: Int
}

struct SonicDnaReport: Equatable, Sendable {
    let archetype, chronotype, soundSignature: String; let totalPlays, diversityScore, pureRatioPct: Int
    let topArtists: [SonicArtistStat]
}

enum SitaraBackupError: Error, Equatable {
    case notABackup, damaged
    case unsupportedVersion(Int)
}

struct SitaraBackupTrackPayload: Codable, Equatable {
    let id, title, artist, album: String; let durationMs: Int64; let artworkColors: [Int64]
    let artworkUrl, artistId: String?; let explicit: Bool

    init(from track: SitaraTrack) {
        id = track.id; title = track.title; artist = track.artist; album = track.album
        durationMs = max(0, Int64((track.durationSec * 1000.0).rounded()))
        let colors = track.paletteArgb.isEmpty ? [0xFFF5B841, 0xFF090A0D] : track.paletteArgb
        artworkColors = colors.map { Int64(Int32(bitPattern: $0)) }
        artworkUrl = track.artworkUrl; explicit = track.explicit; artistId = track.artistId
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        id = try c.decode(String.self, forKey: .id); title = try c.decode(String.self, forKey: .title)
        artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        artworkColors = try c.decodeIfPresent([Int64].self, forKey: .artworkColors) ?? []
        artworkUrl = try c.decodeIfPresent(String.self, forKey: .artworkUrl)
        explicit = try c.decodeIfPresent(Bool.self, forKey: .explicit) ?? false
        artistId = try c.decodeIfPresent(String.self, forKey: .artistId)
    }

    func toSitaraTrack() -> SitaraTrack {
        let argb = artworkColors.map { UInt32(truncatingIfNeeded: $0) }
        return SitaraTrack(id: id, title: title, artist: artist, album: album, durationSec: Double(durationMs) / 1000.0,
                           artworkUrl: artworkUrl, paletteArgb: argb.isEmpty ? [0xFFF5B841, 0xFF08080A, 0xFF141418] : argb,
                           explicit: explicit, artistId: artistId)
    }
}

struct SitaraBackupLikedEntry: Codable, Equatable { let track: SitaraBackupTrackPayload; let likedAt: Int64 }
struct SitaraBackupPlaylistSongEntry: Codable, Equatable { let track: SitaraBackupTrackPayload; let addedAt: Int64 }
struct SitaraBackupPlaylistEntry: Codable, Equatable {
    let name: String; let createdAt, updatedAt: Int64; let songs: [SitaraBackupPlaylistSongEntry]
}
struct SitaraBackupHistoryEntry: Codable, Equatable {
    let track: SitaraBackupTrackPayload; let playedAt: Int64; let listenedMs: Int64?
}

struct SitaraBackupV2: Codable, Equatable {
    static let expectedFormat = "sitara-backup", currentSchemaVersion = 2
    let format: String; let schemaVersion: Int; let appVersion: String?; let createdAt: Int64?
    let liked: [SitaraBackupLikedEntry]; let playlists: [SitaraBackupPlaylistEntry]
    let history: [SitaraBackupHistoryEntry]; let settings: [String: String]

    static func decode(_ data: Data) throws -> SitaraBackupV2 {
        guard let raw = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { throw SitaraBackupError.damaged }
        guard (raw["format"] as? String) == expectedFormat else { throw SitaraBackupError.notABackup }
        guard let version = raw["schemaVersion"] as? Int else { throw SitaraBackupError.damaged }
        if version > currentSchemaVersion { throw SitaraBackupError.unsupportedVersion(version) }
        if version < 1 { throw SitaraBackupError.damaged }
        guard let decoded = try? JSONDecoder().decode(SitaraBackupV2.self, from: data),
              decoded.format == expectedFormat, (1...currentSchemaVersion).contains(decoded.schemaVersion) else {
            throw SitaraBackupError.damaged
        }
        return decoded
    }
}
