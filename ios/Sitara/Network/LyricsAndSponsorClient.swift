import AVFoundation
import CryptoKit
import Foundation

/// Shared Foundation URL/JSON helpers used across Sitara network actors.
enum SitaraNet {
    static func url(_ base: String, query: [(String, String)] = []) -> URL? {
        guard var components = URLComponents(string: base) else { return nil }
        if !query.isEmpty { components.queryItems = query.map { URLQueryItem(name: $0.0, value: $0.1) } }
        return components.url
    }

    static func fetch(
        session: URLSession, url: URL, method: String = "GET",
        headers: [String: String] = [:], body: Data? = nil, timeout: TimeInterval = 15
    ) async throws -> (Data, Int) {
        var req = URLRequest(url: url)
        req.httpMethod = method; req.timeoutInterval = timeout
        req.setValue("application/json", forHTTPHeaderField: "Accept")
        for (k, v) in headers { req.setValue(v, forHTTPHeaderField: k) }
        if let body { req.httpBody = body }
        let (data, response) = try await session.data(for: req)
        return (data, (response as? HTTPURLResponse)?.statusCode ?? -1)
    }

    static func jsonDict(_ data: Data) -> [String: Any]? { try? JSONSerialization.jsonObject(with: data) as? [String: Any] }

    static func cleanArtist(_ raw: String) -> String {
        let t = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        return t.hasSuffix(" - Topic") ? String(t.dropLast(8)).trimmingCharacters(in: .whitespacesAndNewlines) : t
    }
}

extension String { var nonEmpty: String? { isEmpty ? nil : self } }

private struct LruCache<Value> {
    private let limit = 128; private var map: [String: Value] = [:]; private var order: [String] = []
    subscript(key: String) -> Value? { map[key] }
    mutating func set(_ value: Value, forKey key: String) {
        if map[key] == nil { order.append(key) }
        map[key] = value
        while order.count > limit { map.removeValue(forKey: order.removeFirst()) }
    }
}

/// Pure Foundation + CryptoKit + AVFoundation client for LRCLIB lyrics, SponsorBlock skip segments, and local file metadata.
actor LyricsAndSponsorClient {
    private static let lrclibBase = "https://lrclib.net"
    private static let sponsorBase = "https://sponsor.ajay.app"
    private static let userAgent = "Sitara (https://github.com/muhib-karim/sitara)"
    private static let sponsorCategories = #"["sponsor","selfpromo","interaction","intro","outro","music_offtopic"]"#
    private static let categoryMap: [String: (String, String)] = [
        "sponsor": ("sponsor", "Sponsor"), "selfpromo": ("selfpromo", "Self-Promo"),
        "self_promo": ("selfpromo", "Self-Promo"), "interaction": ("interaction", "Interaction"),
        "intro": ("intro", "Intro"), "outro": ("outro", "Outro"), "music_offtopic": ("music_offtopic", "Non-Music"),
    ]

    private let session: URLSession
    private var sponsorCache = LruCache<[SponsorSegment]>()
    private var lyricsCache = LruCache<[LyricLine]>()

    init(session: URLSession = .shared) { self.session = session }

    func fetchLyrics(title: String, artist: String, durationSec: Double) async -> [LyricLine] {
        let queries = Self.buildLyricsQueries(title: title, artist: artist)
        guard !queries.isEmpty else { return [] }
        let key = "\(queries[0].0.lowercased())|\(queries[0].1.lowercased())|\(Int(durationSec.rounded()))"
        if let cached = lyricsCache[key] { return cached }
        for (t, a) in queries {
            if let hit = await fetchLrclibGet(title: t, artist: a, durationSec: durationSec) {
                lyricsCache.set(hit, forKey: key); return hit
            }
            if let hit = await fetchLrclibSearch(title: t, artist: a, durationSec: durationSec) {
                lyricsCache.set(hit, forKey: key); return hit
            }
        }
        return []
    }

    func fetchSponsorSegments(videoId: String) async -> [SponsorSegment] {
        let cleanId = videoId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty, !cleanId.hasPrefix("local:"), !cleanId.hasPrefix("showcase-") else { return [] }
        if let cached = sponsorCache[cleanId] { return cached }
        guard let url = SitaraNet.url("\(Self.sponsorBase)/api/skipSegments/\(Self.sha256Prefix4(cleanId))",
                                      query: [("categories", Self.sponsorCategories)]) else { return [] }
        do {
            let (data, status) = try await SitaraNet.fetch(session: session, url: url,
                                                             headers: ["User-Agent": Self.userAgent], timeout: 3.0)
            if status == 404 { sponsorCache.set([], forKey: cleanId); return [] }
            guard (200...299).contains(status) else { return [] }
            let parsed = Self.parseSponsorSegments(videoId: cleanId, jsonData: data)
            sponsorCache.set(parsed, forKey: cleanId); return parsed
        } catch { return [] }
    }

    func loadLocalAudioMetadata(url: URL) async -> SitaraTrack? {
        let ext = url.pathExtension.lowercased()
        guard ext != "lrc", ext != "ttml" else { return nil }
        var isDir: ObjCBool = false
        if url.isFileURL, FileManager.default.fileExists(atPath: url.path, isDirectory: &isDir), isDir.boolValue { return nil }
        let accessed = url.startAccessingSecurityScopedResource()
        defer { if accessed { url.stopAccessingSecurityScopedResource() } }

        var (artist, title) = Self.splitFilenameArtistTitle(url.deletingPathExtension().lastPathComponent)
        var album = "Local Library", durationSec = 0.0
        let asset = AVURLAsset(url: url)
        if let (dur, meta) = try? await asset.load(.duration, .commonMetadata) {
            let sec = CMTimeGetSeconds(dur); if sec.isFinite, sec > 0 { durationSec = sec }
            for item in meta {
                guard let key = item.commonKey,
                      let val = (try? await item.load(.stringValue))?.trimmingCharacters(in: .whitespacesAndNewlines),
                      !val.isEmpty else { continue }
                if key == .commonKeyTitle { title = val }
                else if key == .commonKeyArtist { artist = val }
                else if key == .commonKeyAlbumName { album = val }
            }
        }
        let fmt = ext.isEmpty ? "LOCAL" : ext.uppercased()
        return SitaraTrack(id: "local:\(Self.sha256Hex(url.standardizedFileURL.path).prefix(16))",
                           title: title.isEmpty ? "Untitled Track" : title, artist: artist.isEmpty ? "Local Audio" : artist,
                           album: album, durationSec: durationSec, isLocal: true, isYouTube: false,
                           localFileURL: url, formatLabel: fmt, codecDetail: "\(fmt) Local Audio")
    }

    static func sha256Prefix4(_ text: String) -> String { String(sha256Hex(text).prefix(4)) }

    static func parseSponsorSegments(videoId: String, jsonData data: Data) -> [SponsorSegment] {
        guard let entries = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }
        var out: [SponsorSegment] = []
        for entry in entries where (entry["videoID"] as? String) == videoId {
            for seg in (entry["segments"] as? [[String: Any]] ?? []) {
                if let action = seg["actionType"] as? String, action != "skip" { continue }
                guard let rawCat = seg["category"] as? String, let (cat, label) = categoryMap[rawCat.lowercased()],
                      let bounds = seg["segment"] as? [Any], bounds.count >= 2,
                      let s = doubleVal(bounds[0]), let e = doubleVal(bounds[1]), s.isFinite, e.isFinite else { continue }
                let startSec = max(0, s)
                if e > startSec { out.append(SponsorSegment(startSec: startSec, endSec: e, category: cat, label: label)) }
            }
        }
        return out.sorted { $0.startSec < $1.startSec }
    }

    static func parseLrclibResponse(_ data: Data, durationSec: Double) -> [LyricLine] {
        guard let json = try? JSONSerialization.jsonObject(with: data) else { return [] }
        let match = (json as? [String: Any]) ?? (json as? [[String: Any]]).flatMap { bestLrclibMatch(from: $0, durationSec: durationSec) }
        guard let item = match else { return [] }
        let dur = durationSec > 0 ? durationSec : max(0, doubleVal(item["duration"]) ?? 0)
        if let synced = (item["syncedLyrics"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !synced.isEmpty {
            let parsed = SitaraCore.parseLyrics(synced, trackDurationSec: dur)
            if !parsed.isEmpty { return parsed }
        }
        if let plain = item["plainLyrics"] as? String {
            let lines = plain.components(separatedBy: .newlines).map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
            guard !lines.isEmpty else { return [] }
            let step = dur > 0 ? max(2.0, min(6.0, dur / Double(lines.count))) : 4.0
            let lrc = lines.enumerated().map { i, text in
                let cs = Int((Double(i) * step * 100.0).rounded())
                return String(format: "[%02d:%02d.%02d]%@", cs / 6000, (cs % 6000) / 100, cs % 100, text)
            }.joined(separator: "\n")
            return SitaraCore.parseLyrics(lrc, trackDurationSec: dur)
        }
        return []
    }

    private func fetchLrclibGet(title: String, artist: String, durationSec: Double) async -> [LyricLine]? {
        var q = [("track_name", title), ("artist_name", artist)]
        if durationSec > 1 { q.append(("duration", String(Int(durationSec.rounded())))) }
        return await queryLrclib("\(Self.lrclibBase)/api/get", query: q, durationSec: durationSec)
    }

    private func fetchLrclibSearch(title: String, artist: String, durationSec: Double) async -> [LyricLine]? {
        var q = [("track_name", title)]
        if !artist.isEmpty { q.append(("artist_name", artist)) }
        if let hit = await queryLrclib("\(Self.lrclibBase)/api/search", query: q, durationSec: durationSec) { return hit }
        return await queryLrclib("\(Self.lrclibBase)/api/search",
                                 query: [("q", [title, artist].filter { !$0.isEmpty }.joined(separator: " "))],
                                 durationSec: durationSec)
    }

    private func queryLrclib(_ base: String, query: [(String, String)], durationSec: Double) async -> [LyricLine]? {
        guard let url = SitaraNet.url(base, query: query),
              let (data, status) = try? await SitaraNet.fetch(session: session, url: url,
                                                               headers: ["User-Agent": Self.userAgent], timeout: 10.0),
              (200...299).contains(status) else { return nil }
        let parsed = Self.parseLrclibResponse(data, durationSec: durationSec)
        return parsed.isEmpty ? nil : parsed
    }

    private static func sha256Hex(_ text: String) -> String { SHA256.hash(data: Data(text.utf8)).map { String(format: "%02x", $0) }.joined() }
    private static func doubleVal(_ v: Any?) -> Double? { (v as? NSNumber)?.doubleValue ?? (v as? String).flatMap(Double.init) }

    private static func bestLrclibMatch(from results: [[String: Any]], durationSec: Double) -> [String: Any]? {
        let near = durationSec > 0
            ? results.filter { ($0["duration"].flatMap(doubleVal)).map { $0 > 0 && abs($0 - durationSec) <= 2.0 } ?? false }
            : []
        let pool = near.isEmpty ? results : near
        return pool.first { !(($0["syncedLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) }
            ?? pool.first { !(($0["plainLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty) }
    }

    private static func buildLyricsQueries(title: String, artist: String) -> [(String, String)] {
        let rawTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !rawTitle.isEmpty else { return [] }
        var cleanArtist = SitaraNet.cleanArtist(artist)
        if cleanArtist.hasSuffix("VEVO") { cleanArtist = String(cleanArtist.dropLast(4)).trimmingCharacters(in: .whitespacesAndNewlines) }
        var cleanTitle = rawTitle
        for (pat, opts) in [
            (#"\s+\|.*$"#, NSString.CompareOptions.regularExpression),
            (#"\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]"#, [.regularExpression, .caseInsensitive]),
            (#"\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]"#, [.regularExpression, .caseInsensitive]),
            (#"\s+(?:feat\.?|ft\.?|featuring)\s.*$"#, [.regularExpression, .caseInsensitive]),
        ] as [(String, NSString.CompareOptions)] {
            cleanTitle = cleanTitle.replacingOccurrences(of: pat, with: "", options: opts)
        }
        cleanTitle = cleanTitle.trimmingCharacters(in: .whitespacesAndNewlines)
        let primary = (cleanTitle.isEmpty ? rawTitle : cleanTitle, cleanArtist)
        let fallback = (rawTitle, artist.trimmingCharacters(in: .whitespacesAndNewlines))
        return primary == fallback ? [primary] : [primary, fallback]
    }

    private static func splitFilenameArtistTitle(_ baseName: String) -> (String, String) {
        let parts = baseName.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: " - ")
        if parts.count >= 2 {
            let a = parts[0].trimmingCharacters(in: .whitespacesAndNewlines)
            let t = parts.dropFirst().joined(separator: " - ").trimmingCharacters(in: .whitespacesAndNewlines)
            if !a.isEmpty, !t.isEmpty { return (a, t) }
        }
        return ("Local Audio", baseName.trimmingCharacters(in: .whitespacesAndNewlines))
    }
}
