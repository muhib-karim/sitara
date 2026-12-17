import AVFoundation
import CryptoKit
import Foundation

/// Pure Foundation + CryptoKit + AVFoundation client for LRCLIB lyrics, SponsorBlock skip segments, and local file metadata.
actor LyricsAndSponsorClient {
    private static let lrclibBaseURL = "https://lrclib.net"
    private static let sponsorBlockBaseURL = "https://sponsor.ajay.app"
    private static let userAgent = "Sitara (https://github.com/muhib-karim/sitara)"
    private static let sponsorCategoriesQuery = #"["sponsor","selfpromo","interaction","intro","outro","music_offtopic"]"#
    private static let durationToleranceSec = 2.0
    private static let cacheLimit = 128

    private let session: URLSession
    private var sponsorCache: [String: [SponsorSegment]] = [:]
    private var sponsorCacheOrder: [String] = []
    private var lyricsCache: [String: [LyricLine]] = [:]
    private var lyricsCacheOrder: [String] = []

    init(session: URLSession = .shared) {
        self.session = session
    }

    // MARK: - Network API

    func fetchLyrics(title: String, artist: String, durationSec: Double) async -> [LyricLine] {
        let queries = Self.buildLyricsQueries(title: title, artist: artist)
        guard !queries.isEmpty else { return [] }

        let cacheKey = "\(queries[0].title.lowercased())|\(queries[0].artist.lowercased())|\(Int(durationSec.rounded()))"
        if let cached = lyricsCache[cacheKey] {
            return cached
        }

        for query in queries {
            if let exact = await fetchLrclibGet(title: query.title, artist: query.artist, durationSec: durationSec),
               !exact.isEmpty {
                storeLyricsCache(exact, forKey: cacheKey)
                return exact
            }
            if let searched = await fetchLrclibSearch(title: query.title, artist: query.artist, durationSec: durationSec),
               !searched.isEmpty {
                storeLyricsCache(searched, forKey: cacheKey)
                return searched
            }
        }

        return []
    }

    func fetchSponsorSegments(videoId: String) async -> [SponsorSegment] {
        let cleanId = videoId.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !cleanId.isEmpty,
              !cleanId.hasPrefix("local:"),
              !cleanId.hasPrefix("showcase-") else {
            return []
        }

        if let cached = sponsorCache[cleanId] {
            return cached
        }

        let prefix4 = Self.sha256Prefix4(cleanId)
        guard var components = URLComponents(string: "\(Self.sponsorBlockBaseURL)/api/skipSegments/\(prefix4)") else {
            return []
        }
        components.queryItems = [
            URLQueryItem(name: "categories", value: Self.sponsorCategoriesQuery),
        ]
        guard let url = components.url else { return [] }

        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = 3.0
        request.setValue(Self.userAgent, forHTTPHeaderField: "User-Agent")

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse else { return [] }
            if http.statusCode == 404 {
                storeSponsorCache([], forKey: cleanId)
                return []
            }
            guard (200...299).contains(http.statusCode) else { return [] }

            let parsed = Self.parseSponsorSegments(videoId: cleanId, jsonData: data)
            storeSponsorCache(parsed, forKey: cleanId)
            return parsed
        } catch {
            return []
        }
    }

    func loadLocalAudioMetadata(url: URL) async -> SitaraTrack? {
        let ext = url.pathExtension.lowercased()
        if ext == "lrc" || ext == "ttml" {
            return nil
        }

        var isDirectory: ObjCBool = false
        if url.isFileURL,
           FileManager.default.fileExists(atPath: url.path, isDirectory: &isDirectory),
           isDirectory.boolValue {
            return nil
        }

        let accessed = url.startAccessingSecurityScopedResource()
        defer {
            if accessed {
                url.stopAccessingSecurityScopedResource()
            }
        }

        let baseName = url.deletingPathExtension().lastPathComponent
        let (fallbackArtist, fallbackTitle) = Self.splitFilenameArtistTitle(baseName)

        let asset = AVURLAsset(url: url)
        var resolvedTitle = fallbackTitle
        var resolvedArtist = fallbackArtist
        var resolvedAlbum = "Local Library"
        var resolvedDurationSec = 0.0

        do {
            let (duration, commonMetadata) = try await asset.load(.duration, .commonMetadata)
            let seconds = CMTimeGetSeconds(duration)
            if seconds.isFinite, seconds > 0 {
                resolvedDurationSec = seconds
            }

            for item in commonMetadata {
                guard let key = item.commonKey else { continue }
                let raw = (try? await item.load(.stringValue))?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
                guard !raw.isEmpty else { continue }
                switch key {
                case .commonKeyTitle:
                    resolvedTitle = raw
                case .commonKeyArtist:
                    resolvedArtist = raw
                case .commonKeyAlbumName:
                    resolvedAlbum = raw
                default:
                    break
                }
            }
        } catch {
            // Fall back cleanly to filename metadata when a codec container lacks readable tags.
        }

        let idHash = Self.sha256Hex(url.standardizedFileURL.path).prefix(16)
        let trackId = "local:\(idHash)"
        let formatLabel = ext.isEmpty ? "LOCAL" : ext.uppercased()
        let codecDetail = "\(formatLabel) Local Audio"

        return makeLocalTrack(
            id: trackId,
            title: resolvedTitle.isEmpty ? "Untitled Track" : resolvedTitle,
            artist: resolvedArtist.isEmpty ? "Local Audio" : resolvedArtist,
            album: resolvedAlbum,
            durationSec: resolvedDurationSec,
            localFileURL: url,
            formatLabel: formatLabel,
            codecDetail: codecDetail
        )
    }

    // MARK: - Static Helpers & Parsers

    static func sha256Prefix4(_ text: String) -> String {
        String(sha256Hex(text).prefix(4))
    }

    static func parseSponsorSegments(videoId: String, jsonData data: Data) -> [SponsorSegment] {
        guard let entries = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return []
        }

        var segments: [SponsorSegment] = []
        for entry in entries {
            guard (entry["videoID"] as? String) == videoId,
                  let rawSegments = entry["segments"] as? [[String: Any]] else {
                continue
            }

            for seg in rawSegments {
                if let action = seg["actionType"] as? String, action != "skip" {
                    continue
                }
                guard let rawCategory = seg["category"] as? String,
                      let (category, label) = normalizedSponsorCategory(rawCategory),
                      let bounds = seg["segment"] as? [Any],
                      bounds.count >= 2,
                      let startRaw = doubleValue(bounds[0]),
                      let endRaw = doubleValue(bounds[1]),
                      startRaw.isFinite,
                      endRaw.isFinite else {
                    continue
                }

                let startSec = max(0, startRaw)
                guard endRaw > startSec else { continue }
                segments.append(
                    SponsorSegment(
                        startSec: startSec,
                        endSec: endRaw,
                        category: category,
                        label: label
                    )
                )
            }
        }

        return segments.sorted { $0.startSec < $1.startSec }
    }

    static func parseLrclibResponse(_ data: Data, durationSec: Double) -> [LyricLine] {
        guard let json = try? JSONSerialization.jsonObject(with: data) else {
            return []
        }

        let match: [String: Any]?
        if let object = json as? [String: Any] {
            match = object
        } else if let array = json as? [[String: Any]] {
            match = bestLrclibMatch(from: array, durationSec: durationSec)
        } else {
            match = nil
        }

        guard let item = match else { return [] }

        let responseDuration = doubleValue(item["duration"]) ?? 0
        let effectiveDuration = durationSec > 0 ? durationSec : max(0, responseDuration)

        if let synced = item["syncedLyrics"] as? String {
            let trimmed = synced.trimmingCharacters(in: .whitespacesAndNewlines)
            if !trimmed.isEmpty {
                let parsed = SitaraCore.parseLyrics(trimmed, trackDurationSec: effectiveDuration)
                if !parsed.isEmpty {
                    return parsed
                }
            }
        }

        if let plain = item["plainLyrics"] as? String {
            let lines = plain
                .components(separatedBy: .newlines)
                .map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
                .filter { !$0.isEmpty }
            guard !lines.isEmpty else { return [] }

            let stepSec = effectiveDuration > 0
                ? max(2.0, min(6.0, effectiveDuration / Double(lines.count)))
                : 4.0

            let syntheticLrc = lines.enumerated().map { idx, text in
                let t = Double(idx) * stepSec
                let totalCs = Int((t * 100.0).rounded())
                let mins = totalCs / 6000
                let secs = (totalCs % 6000) / 100
                let cs = totalCs % 100
                return String(format: "[%02d:%02d.%02d]%@", mins, secs, cs, text)
            }.joined(separator: "\n")

            return SitaraCore.parseLyrics(syntheticLrc, trackDurationSec: effectiveDuration)
        }

        return []
    }

    // MARK: - Private Networking

    private func fetchLrclibGet(title: String, artist: String, durationSec: Double) async -> [LyricLine]? {
        guard var components = URLComponents(string: "\(Self.lrclibBaseURL)/api/get") else {
            return nil
        }
        var items = [
            URLQueryItem(name: "track_name", value: title),
            URLQueryItem(name: "artist_name", value: artist),
        ]
        if durationSec > 1 {
            items.append(URLQueryItem(name: "duration", value: String(Int(durationSec.rounded()))))
        }
        components.queryItems = items
        guard let url = components.url else { return nil }

        guard let data = await performGet(url: url, timeout: 10.0) else { return nil }
        let parsed = Self.parseLrclibResponse(data, durationSec: durationSec)
        return parsed.isEmpty ? nil : parsed
    }

    private func fetchLrclibSearch(title: String, artist: String, durationSec: Double) async -> [LyricLine]? {
        guard var components = URLComponents(string: "\(Self.lrclibBaseURL)/api/search") else {
            return nil
        }
        var items = [URLQueryItem(name: "track_name", value: title)]
        if !artist.isEmpty {
            items.append(URLQueryItem(name: "artist_name", value: artist))
        }
        components.queryItems = items
        if let url = components.url,
           let data = await performGet(url: url, timeout: 10.0) {
            let parsed = Self.parseLrclibResponse(data, durationSec: durationSec)
            if !parsed.isEmpty {
                return parsed
            }
        }

        guard var fallbackComponents = URLComponents(string: "\(Self.lrclibBaseURL)/api/search") else {
            return nil
        }
        let combinedQuery = [title, artist].filter { !$0.isEmpty }.joined(separator: " ")
        fallbackComponents.queryItems = [URLQueryItem(name: "q", value: combinedQuery)]
        guard let fallbackURL = fallbackComponents.url,
              let fallbackData = await performGet(url: fallbackURL, timeout: 10.0) else {
            return nil
        }
        let parsed = Self.parseLrclibResponse(fallbackData, durationSec: durationSec)
        return parsed.isEmpty ? nil : parsed
    }

    private func performGet(url: URL, timeout: TimeInterval) async -> Data? {
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.timeoutInterval = timeout
        request.setValue(Self.userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("application/json", forHTTPHeaderField: "Accept")

        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
                return nil
            }
            return data
        } catch {
            return nil
        }
    }

    // MARK: - Private Helpers

    private func storeSponsorCache(_ segments: [SponsorSegment], forKey key: String) {
        if sponsorCache[key] == nil {
            sponsorCacheOrder.append(key)
        }
        sponsorCache[key] = segments
        while sponsorCacheOrder.count > Self.cacheLimit {
            let evicted = sponsorCacheOrder.removeFirst()
            sponsorCache.removeValue(forKey: evicted)
        }
    }

    private func storeLyricsCache(_ lines: [LyricLine], forKey key: String) {
        if lyricsCache[key] == nil {
            lyricsCacheOrder.append(key)
        }
        lyricsCache[key] = lines
        while lyricsCacheOrder.count > Self.cacheLimit {
            let evicted = lyricsCacheOrder.removeFirst()
            lyricsCache.removeValue(forKey: evicted)
        }
    }

    private static func sha256Hex(_ text: String) -> String {
        let digest = SHA256.hash(data: Data(text.utf8))
        return digest.map { String(format: "%02x", $0) }.joined()
    }

    private static func doubleValue(_ value: Any?) -> Double? {
        if let num = value as? NSNumber {
            return num.doubleValue
        }
        if let str = value as? String {
            return Double(str)
        }
        return nil
    }

    private static func bestLrclibMatch(from results: [[String: Any]], durationSec: Double) -> [String: Any]? {
        let candidates: [[String: Any]]
        if durationSec > 0 {
            let withinTolerance = results.filter { item in
                guard let dur = doubleValue(item["duration"]), dur > 0 else { return false }
                return abs(dur - durationSec) <= durationToleranceSec
            }
            candidates = withinTolerance.isEmpty ? results : withinTolerance
        } else {
            candidates = results
        }

        if let synced = candidates.first(where: {
            !(($0["syncedLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        }) {
            return synced
        }
        return candidates.first(where: {
            !(($0["plainLyrics"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        })
    }

    private static func normalizedSponsorCategory(_ raw: String) -> (category: String, label: String)? {
        switch raw.lowercased() {
        case "sponsor":
            return ("sponsor", "Sponsor")
        case "selfpromo", "self_promo":
            return ("selfpromo", "Self-Promo")
        case "interaction":
            return ("interaction", "Interaction")
        case "intro":
            return ("intro", "Intro")
        case "outro":
            return ("outro", "Outro")
        case "music_offtopic":
            return ("music_offtopic", "Non-Music")
        default:
            return nil
        }
    }

    private struct QueryPair: Equatable {
        let title: String
        let artist: String
    }

    private static func buildLyricsQueries(title: String, artist: String) -> [QueryPair] {
        let rawTitle = title.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !rawTitle.isEmpty else { return [] }

        var cleanArtist = artist.trimmingCharacters(in: .whitespacesAndNewlines)
        if cleanArtist.hasSuffix(" - Topic") {
            cleanArtist = String(cleanArtist.dropLast(" - Topic".count)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        if cleanArtist.hasSuffix("VEVO") {
            cleanArtist = String(cleanArtist.dropLast("VEVO".count)).trimmingCharacters(in: .whitespacesAndNewlines)
        }

        var cleanTitle = rawTitle
        cleanTitle = cleanTitle.replacingOccurrences(of: #"\s+\|.*$"#, with: "", options: .regularExpression)
        cleanTitle = cleanTitle.replacingOccurrences(
            of: #"\s*[(\[][^)\]]*\b(official|video|audio|lyrics?|visuali[sz]er|mv|m/v|hd|hq|4k|explicit)\b[^)\]]*[)\]]"#,
            with: "",
            options: [.regularExpression, .caseInsensitive]
        )
        cleanTitle = cleanTitle.replacingOccurrences(
            of: #"\s*[(\[]\s*(?:feat\.?|ft\.?|featuring)\s[^)\]]*[)\]]"#,
            with: "",
            options: [.regularExpression, .caseInsensitive]
        )
        cleanTitle = cleanTitle.replacingOccurrences(
            of: #"\s+(?:feat\.?|ft\.?|featuring)\s.*$"#,
            with: "",
            options: [.regularExpression, .caseInsensitive]
        )
        cleanTitle = cleanTitle.trimmingCharacters(in: .whitespacesAndNewlines)

        let primary = QueryPair(
            title: cleanTitle.isEmpty ? rawTitle : cleanTitle,
            artist: cleanArtist
        )
        let fallback = QueryPair(
            title: rawTitle,
            artist: artist.trimmingCharacters(in: .whitespacesAndNewlines)
        )
        return primary == fallback ? [primary] : [primary, fallback]
    }

    private static func splitFilenameArtistTitle(_ baseName: String) -> (artist: String, title: String) {
        let trimmed = baseName.trimmingCharacters(in: .whitespacesAndNewlines)
        let parts = trimmed.components(separatedBy: " - ")
        if parts.count >= 2 {
            let artist = parts[0].trimmingCharacters(in: .whitespacesAndNewlines)
            let title = parts.dropFirst().joined(separator: " - ").trimmingCharacters(in: .whitespacesAndNewlines)
            if !artist.isEmpty && !title.isEmpty {
                return (artist, title)
            }
        }
        return ("Local Audio", trimmed)
    }

    private func makeLocalTrack(
        id: String,
        title: String,
        artist: String,
        album: String,
        durationSec: Double,
        localFileURL: URL,
        formatLabel: String,
        codecDetail: String
    ) -> SitaraTrack {
        SitaraTrack(
            id: id,
            title: title,
            artist: artist,
            album: album,
            durationSec: durationSec,
            isLocal: true,
            isYouTube: false,
            localFileURL: localFileURL,
            formatLabel: formatLabel,
            codecDetail: codecDetail
        )
    }
}
