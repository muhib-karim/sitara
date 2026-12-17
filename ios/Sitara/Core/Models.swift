import Foundation

enum SitaraLanguage: String, Codable, CaseIterable, Sendable {
    case en
    case bn
}

enum SitaraThemeMode: String, Codable, CaseIterable, Sendable {
    case dark
    case light
    case system
}

enum SurfaceMaterial: String, Codable, CaseIterable, Sendable {
    case liquidGlass
    case studioMinimal
    case pureOled
}

enum SitaraPalette: String, Codable, CaseIterable, Identifiable, Sendable {
    case sitara
    case saffronDusk = "saffron-dusk"
    case lotus
    case indigoInk = "indigo-ink"
    case harbour
    case monsoon
    case teaGarden = "tea-garden"

    var id: String { rawValue }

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

    var accentHex: UInt32 {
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

enum PlayerArtStyle: String, Codable, CaseIterable, Sendable {
    case sleeve
    case fullBleed
    case vinyl
}

enum CrossfeedMode: String, Codable, CaseIterable, Hashable, Sendable {
    case off
    case natural
    case studio
    case open

    var strength: Float {
        switch self {
        case .off: return 0.0
        case .natural: return 0.35
        case .studio: return 0.55
        case .open: return 0.72
        }
    }

    var label: String {
        switch self {
        case .off: return "Off"
        case .natural: return "Natural"
        case .studio: return "Studio"
        case .open: return "Open"
        }
    }
}

enum RepeatMode: String, Codable, CaseIterable, Sendable {
    case off
    case all
    case one
}

struct SponsorSegment: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String
    let startSec: Double
    let endSec: Double
    let category: String
    let label: String

    init(
        id: String? = nil,
        startSec: Double,
        endSec: Double,
        category: String,
        label: String? = nil
    ) {
        self.id = id ?? "\(category)-\(Int((startSec * 1000).rounded()))-\(Int((endSec * 1000).rounded()))"
        self.startSec = startSec
        self.endSec = endSec
        self.category = category
        self.label = label ?? category.capitalized
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        let startSec = try c.decode(Double.self, forKey: .startSec)
        let endSec = try c.decode(Double.self, forKey: .endSec)
        let category = try c.decode(String.self, forKey: .category)
        let id = try c.decodeIfPresent(String.self, forKey: .id)
        let label = try c.decodeIfPresent(String.self, forKey: .label)
        self.init(id: id, startSec: startSec, endSec: endSec, category: category, label: label)
    }
}

struct LyricWord: Codable, Equatable, Hashable, Sendable {
    let text: String
    let startMs: Int64
    let endMs: Int64

    var startSec: Double { Double(startMs) / 1000.0 }
    var endSec: Double { Double(endMs) / 1000.0 }
}

struct LyricLine: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String
    let startMs: Int64
    let endMs: Int64
    let text: String
    let rom: String
    let voice: String
    let backgroundText: String?
    let words: [LyricWord]

    var startSec: Double { Double(startMs) / 1000.0 }
    var endSec: Double { Double(endMs) / 1000.0 }

    init(
        id: String? = nil,
        startMs: Int64,
        endMs: Int64,
        text: String,
        rom: String = "",
        voice: String = "lead",
        backgroundText: String? = nil,
        words: [LyricWord] = []
    ) {
        self.id = id ?? "\(startMs)-\(text.prefix(16))"
        self.startMs = startMs
        self.endMs = max(startMs, endMs)
        self.text = text
        self.rom = rom
        self.voice = voice
        self.backgroundText = backgroundText
        self.words = words
    }
}

struct SitaraTrack: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String
    let title: String
    let artist: String
    let album: String
    let durationSec: Double
    let year: Int
    let lang: String
    let isRtl: Bool
    let isLocal: Bool
    let isYouTube: Bool
    let localFileURL: URL?
    let coverAsset: String?
    let artworkUrl: String?
    let paletteArgb: [UInt32]
    let meshArgb: [UInt32]
    let waveKind: String
    let bpm: Double
    let camelotKey: String
    let scaleHz: [Double]
    let chordsHz: [[Double]]
    let arpPattern: [Int]
    let formatLabel: String
    let codecDetail: String
    let scriptLabel: String
    let lyricsSource: String
    var lyrics: [LyricLine]
    var sponsorSegments: [SponsorSegment]
    let explicit: Bool
    let artistId: String?

    init(
        id: String,
        title: String,
        artist: String,
        album: String = "",
        durationSec: Double = 0,
        year: Int = 2026,
        lang: String = "en",
        isRtl: Bool = false,
        isLocal: Bool? = nil,
        isYouTube: Bool = false,
        localFileURL: URL? = nil,
        coverAsset: String? = nil,
        artworkUrl: String? = nil,
        paletteArgb: [UInt32] = [0xFFF5B841, 0xFF08080A, 0xFF141418],
        meshArgb: [UInt32] = [0xFF1C1C24, 0xFF241E18, 0xFF15151B, 0xFF08080A],
        waveKind: String = "triangle",
        bpm: Double = 110,
        camelotKey: String = "8A",
        scaleHz: [Double] = [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
        chordsHz: [[Double]] = [[220, 261.63, 329.63, 392]],
        arpPattern: [Int] = [0, 2, 4, 6],
        formatLabel: String = "OPUS 160K",
        codecDetail: String = "32-bit Float Synth PCM",
        scriptLabel: String = "",
        lyricsSource: String = "",
        lyrics: [LyricLine] = [],
        sponsorSegments: [SponsorSegment] = [],
        explicit: Bool = false,
        artistId: String? = nil
    ) {
        self.id = id
        self.title = title
        self.artist = artist
        self.album = album
        self.durationSec = durationSec
        self.year = year
        self.lang = lang
        self.isRtl = isRtl
        self.isLocal = isLocal ?? (localFileURL != nil)
        self.isYouTube = isYouTube
        self.localFileURL = localFileURL
        self.coverAsset = coverAsset
        self.artworkUrl = artworkUrl
        self.paletteArgb = paletteArgb
        self.meshArgb = meshArgb
        self.waveKind = waveKind
        self.bpm = bpm
        self.camelotKey = camelotKey
        self.scaleHz = scaleHz
        self.chordsHz = chordsHz
        self.arpPattern = arpPattern
        self.formatLabel = formatLabel
        self.codecDetail = codecDetail
        self.scriptLabel = scriptLabel
        self.lyricsSource = lyricsSource
        self.lyrics = lyrics
        self.sponsorSegments = sponsorSegments
        self.explicit = explicit
        self.artistId = artistId
    }
}

struct UserPlaylist: Identifiable, Codable, Equatable, Hashable, Sendable {
    let id: String
    var name: String
    var tracks: [SitaraTrack]
}

enum EqPreset: String, Codable, CaseIterable, Hashable, Sendable {
    case flat
    case bassBoost
    case trebleBoost
    case vocal
    case rock
    case pop
    case classical
    case electronic
    case acoustic
    case lateNight
    case custom

    var label: String {
        switch self {
        case .flat: return "Flat"
        case .bassBoost: return "Bass boost"
        case .trebleBoost: return "Treble boost"
        case .vocal: return "Vocal"
        case .rock: return "Rock"
        case .pop: return "Pop"
        case .classical: return "Classical"
        case .electronic: return "Electronic"
        case .acoustic: return "Acoustic"
        case .lateNight: return "Late night"
        case .custom: return "Custom"
        }
    }

    var bandsDb: [Float] {
        switch self {
        case .flat, .custom: return [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
        case .bassBoost: return [6, 5, 4, 2, 0, 0, 0, 0, 0, 0]
        case .trebleBoost: return [0, 0, 0, 0, 0, 1, 2, 4, 5, 6]
        case .vocal: return [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1]
        case .rock: return [4, 3, 1, -1, -2, -1, 1, 3, 4, 4]
        case .pop: return [-1, 0, 2, 3, 4, 3, 1, 0, -1, -1]
        case .classical: return [3, 2, 1, 0, 0, 0, -1, 0, 2, 3]
        case .electronic: return [5, 4, 1, 0, -2, 1, 0, 2, 4, 5]
        case .acoustic: return [3, 2, 1, 1, 2, 2, 3, 3, 2, 1]
        case .lateNight: return [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3]
        }
    }

    var preampDb: Float {
        let peak = bandsDb.max() ?? 0
        return -max(0, peak)
    }
}

enum AutoEqProfile: String, Codable, CaseIterable, Hashable, Sendable {
    case off
    case harmanReference
    case airpodsPro2
    case sonyWh1000Xm5
    case sennheiserHd600
    case sennheiserHd650
    case moondropBlessing3
    case appleEarpods
    case beyerDt770
    case athM50x
    case hifimanSundara

    var label: String {
        switch self {
        case .off: return "Off / Direct"
        case .harmanReference: return "Harman Over-Ear 2019"
        case .airpodsPro2: return "Apple AirPods Pro 2"
        case .sonyWh1000Xm5: return "Sony WH-1000XM5"
        case .sennheiserHd600: return "Sennheiser HD 600"
        case .sennheiserHd650: return "Sennheiser HD 650"
        case .moondropBlessing3: return "Moondrop Blessing 3 IEM"
        case .appleEarpods: return "Apple EarPods"
        case .beyerDt770: return "Beyerdynamic DT 770 Pro"
        case .athM50x: return "Audio-Technica ATH-M50x"
        case .hifimanSundara: return "HiFiMAN Sundara Planar"
        }
    }

    var bandsDb: [Float] {
        switch self {
        case .off: return [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]
        case .harmanReference: return [3, 4, 2, 0, -1, 0, 2, 3, 2, 1]
        case .airpodsPro2: return [2, 1, -1, -2, 0, 1, 2, 3, 2, 3]
        case .sonyWh1000Xm5: return [-4, -5, -4, -2, 1, 2, 3, 4, 2, 3]
        case .sennheiserHd600: return [5, 4, 1, 0, -1, -1, -1, 0, 1, 2]
        case .sennheiserHd650: return [5, 3, -1, -2, -1, 0, 2, 3, 2, 2]
        case .moondropBlessing3: return [3, 2, 1, 0, 0, -1, -1, 1, 0, 1]
        case .appleEarpods: return [6, 5, 2, -1, -2, -1, 1, 3, 4, 5]
        case .beyerDt770: return [2, 1, 0, 1, 1, 0, 1, -3, -4, -1]
        case .athM50x: return [-1, -2, -2, 0, 1, 2, 1, -2, 1, 2]
        case .hifimanSundara: return [4, 3, 1, 0, 0, 1, 2, 0, -1, 1]
        }
    }

    var preampDb: Float {
        switch self {
        case .off: return 0
        case .harmanReference: return -4
        case .airpodsPro2: return -3
        case .sonyWh1000Xm5: return -4
        case .sennheiserHd600: return -5
        case .sennheiserHd650: return -5
        case .moondropBlessing3: return -3
        case .appleEarpods: return -6
        case .beyerDt770: return -2
        case .athM50x: return -2
        case .hifimanSundara: return -4
        }
    }
}

enum SignalNodeStatus: String, Codable, Equatable, Sendable {
    case pure
    case processed
    case bypassed
}

struct SignalNode: Identifiable, Codable, Equatable, Sendable {
    let id: String
    let title: String
    let detail: String
    let status: SignalNodeStatus

    init(id: String? = nil, title: String, detail: String, status: SignalNodeStatus) {
        self.id = id ?? title
        self.title = title
        self.detail = detail
        self.status = status
    }
}

struct AudioSignalPath: Equatable, Sendable {
    let verdictReason: String
    let sampleRateHz: Int
    let channelCount: Int
    let bitDepthLabel: String
    let camelotKey: String?
    let compactBadge: String
    let nodes: [SignalNode]
}

struct SonicArtistStat: Identifiable, Equatable, Sendable {
    var id: String { name }
    let name: String
    let plays: Int
}

struct SonicDnaReport: Equatable, Sendable {
    let archetype: String
    let chronotype: String
    let soundSignature: String
    let totalPlays: Int
    let diversityScore: Int
    let pureRatioPct: Int
    let topArtists: [SonicArtistStat]
}

enum SitaraBackupError: Error, Equatable {
    case notABackup
    case unsupportedVersion(Int)
    case damaged
}

struct SitaraBackupTrackPayload: Codable, Equatable {
    let id: String
    let title: String
    let artist: String
    let album: String
    let durationMs: Int64
    let artworkColors: [Int64]
    let artworkUrl: String?
    let explicit: Bool
    let artistId: String?

    init(from track: SitaraTrack) {
        self.id = track.id
        self.title = track.title
        self.artist = track.artist
        self.album = track.album
        self.durationMs = max(0, Int64((track.durationSec * 1000.0).rounded()))
        let colors = track.paletteArgb.isEmpty ? [0xFFF5B841, 0xFF090A0D] : track.paletteArgb
        self.artworkColors = colors.map { Int64(Int32(bitPattern: $0)) }
        self.artworkUrl = track.artworkUrl
        self.explicit = track.explicit
        self.artistId = track.artistId
    }

    init(from decoder: Decoder) throws {
        let c = try decoder.container(keyedBy: CodingKeys.self)
        self.id = try c.decode(String.self, forKey: .id)
        self.title = try c.decode(String.self, forKey: .title)
        self.artist = try c.decodeIfPresent(String.self, forKey: .artist) ?? ""
        self.album = try c.decodeIfPresent(String.self, forKey: .album) ?? ""
        self.durationMs = try c.decodeIfPresent(Int64.self, forKey: .durationMs) ?? 0
        self.artworkColors = try c.decodeIfPresent([Int64].self, forKey: .artworkColors) ?? []
        self.artworkUrl = try c.decodeIfPresent(String.self, forKey: .artworkUrl)
        self.explicit = try c.decodeIfPresent(Bool.self, forKey: .explicit) ?? false
        self.artistId = try c.decodeIfPresent(String.self, forKey: .artistId)
    }

    func toSitaraTrack() -> SitaraTrack {
        let argb = artworkColors.map { UInt32(truncatingIfNeeded: $0) }
        return SitaraTrack(
            id: id,
            title: title,
            artist: artist,
            album: album,
            durationSec: Double(durationMs) / 1000.0,
            artworkUrl: artworkUrl,
            paletteArgb: argb.isEmpty ? [0xFFF5B841, 0xFF08080A, 0xFF141418] : argb,
            explicit: explicit,
            artistId: artistId
        )
    }
}

struct SitaraBackupLikedEntry: Codable, Equatable {
    let track: SitaraBackupTrackPayload
    let likedAt: Int64
}

struct SitaraBackupPlaylistSongEntry: Codable, Equatable {
    let track: SitaraBackupTrackPayload
    let addedAt: Int64
}

struct SitaraBackupPlaylistEntry: Codable, Equatable {
    let name: String
    let createdAt: Int64
    let updatedAt: Int64
    let songs: [SitaraBackupPlaylistSongEntry]
}

struct SitaraBackupHistoryEntry: Codable, Equatable {
    let track: SitaraBackupTrackPayload
    let playedAt: Int64
    let listenedMs: Int64?
}

struct SitaraBackupV2: Codable, Equatable {
    static let expectedFormat = "sitara-backup"
    static let currentSchemaVersion = 2

    let format: String
    let schemaVersion: Int
    let appVersion: String?
    let createdAt: Int64?
    let liked: [SitaraBackupLikedEntry]
    let playlists: [SitaraBackupPlaylistEntry]
    let history: [SitaraBackupHistoryEntry]
    let settings: [String: String]

    static func decode(_ data: Data) throws -> SitaraBackupV2 {
        guard let rawObj = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw SitaraBackupError.damaged
        }
        guard let fmt = rawObj["format"] as? String, fmt == expectedFormat else {
            throw SitaraBackupError.notABackup
        }
        guard let version = rawObj["schemaVersion"] as? Int else {
            throw SitaraBackupError.damaged
        }
        if version > currentSchemaVersion {
            throw SitaraBackupError.unsupportedVersion(version)
        }
        if version < 1 {
            throw SitaraBackupError.damaged
        }
        do {
            let decoded = try JSONDecoder().decode(SitaraBackupV2.self, from: data)
            guard decoded.format == expectedFormat,
                  decoded.schemaVersion >= 1,
                  decoded.schemaVersion <= currentSchemaVersion else {
                throw SitaraBackupError.damaged
            }
            return decoded
        } catch let error as SitaraBackupError {
            throw error
        } catch {
            throw SitaraBackupError.damaged
        }
    }
}
