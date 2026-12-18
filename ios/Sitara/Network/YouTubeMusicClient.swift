import Foundation

enum YouTubeMusicClientError: LocalizedError, Sendable {
    case invalidVideoId(String), invalidRequestURL, invalidResponsePayload, noPlayableAudioStream
    case httpError(statusCode: Int, endpoint: String)
    case unplayableStream(status: String, reason: String?)

    var errorDescription: String? {
        switch self {
        case .invalidVideoId(let raw): "Invalid YouTube video identifier: \(raw)"
        case .invalidRequestURL: "Could not construct YouTube Music API URL."
        case .invalidResponsePayload: "YouTube Music returned an unreadable JSON payload."
        case .httpError(let code, let ep): "YouTube Music \(ep) returned HTTP \(code)."
        case .unplayableStream(let st, let rsn):
            rsn.flatMap(\.nonEmpty).map { "YouTube stream unavailable (\(st)): \($0)" } ?? "YouTube stream unavailable (\(st))."
        case .noPlayableAudioStream: "No playable HTTPS audio stream found in YouTube player response."
        }
    }
}

/// Pure Foundation URLSession client for YouTube Music search, charts browse, and iOS stream resolution.
actor YouTubeMusicClient {
    private static let base = "https://music.youtube.com/youtubei/v1"
    private static let webVer = "1.20250101.01.00", iosVer = "20.10.4"
    private static let iosUA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"
    private static let browserUA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    private static let watchHosts: Set<String> = ["youtube.com", "www.youtube.com", "m.youtube.com", "music.youtube.com"]
    private static let shortHosts: Set<String> = ["youtu.be", "www.youtu.be"]

    private let session: URLSession
    private var visitorData: String?

    init(session: URLSession = .shared) { self.session = session }

    func searchSongs(query: String) async throws -> [SitaraTrack] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        if let directId = Self.videoIdFromLink(trimmed) { return [try await fetchSingleTrackDetails(videoId: directId)] }
        let data = try await postWebRemix(endpoint: "search", body: [
            "context": webRemixContext(countryCode: currentCountryCode()),
            "query": trimmed, "params": "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D",
        ])
        return Self.parseBrowseSongs(from: data)
    }

    func trendingCharts(countryCode: String = "US") async throws -> [SitaraTrack] {
        let cc = Self.normalizedCountryCode(countryCode)
        let chartsData = try await postWebRemix(endpoint: "browse", body: ["context": webRemixContext(countryCode: cc), "browseId": "FEmusic_charts"])
        let direct = Self.parseBrowseSongs(from: chartsData)
        if !direct.isEmpty { return direct }
        guard let playlistId = Self.extractChartPlaylistBrowseId(from: chartsData) else { return [] }
        return Self.parseBrowseSongs(from: try await postWebRemix(endpoint: "browse", body: ["context": webRemixContext(countryCode: cc), "browseId": playlistId]))
    }

    func resolveAudioStream(videoId: String) async throws -> URL {
        let trimmed = videoId.trimmingCharacters(in: .whitespacesAndNewlines)
        let resolvedId: String
        if Self.isValidVideoId(trimmed) { resolvedId = trimmed }
        else if let parsed = Self.videoIdFromLink(trimmed) { resolvedId = parsed }
        else { throw YouTubeMusicClientError.invalidVideoId(videoId) }
        return try Self.extractBestAudioStreamUrl(fromPlayerResponse: try await fetchPlayerResponse(videoId: resolvedId))
    }

    static func extractBestAudioStreamUrl(fromPlayerResponse data: Data) throws -> URL {
        guard let root = SitaraNet.jsonDict(data) else { throw YouTubeMusicClientError.invalidResponsePayload }
        if let playability = dict(root, "playabilityStatus"), let status = playability["status"] as? String,
           status.caseInsensitiveCompare("OK") != .orderedSame {
            throw YouTubeMusicClientError.unplayableStream(status: status, reason: playability["reason"] as? String)
        }
        guard let streaming = dict(root, "streamingData") else { throw YouTubeMusicClientError.noPlayableAudioStream }
        for key in ["adaptiveFormats", "formats"] {
            if let best = pickBestAudioURL(from: streaming[key] as? [[String: Any]] ?? []) { return best }
        }
        if let hls = streaming["hlsManifestUrl"] as? String, hls.hasPrefix("https://"), let url = URL(string: hls) { return url }
        throw YouTubeMusicClientError.noPlayableAudioStream
    }

    static func parseBrowseSongs(from data: Data) -> [SitaraTrack] {
        guard let root = SitaraNet.jsonDict(data) else { return [] }
        var tracks: [SitaraTrack] = []; var seen = Set<String>()
        func appendUnique(_ track: SitaraTrack?) {
            guard let track, !track.id.isEmpty, seen.insert(track.id).inserted else { return }
            tracks.append(track)
        }
        for section in extractSectionLists(from: root) { parseSectionObject(section, append: appendUnique) }
        if tracks.isEmpty { walkForMusicItems(in: root, append: appendUnique) }
        return tracks
    }

    static func videoIdFromLink(_ input: String) -> String? {
        input.trimmingCharacters(in: .whitespacesAndNewlines).components(separatedBy: .whitespacesAndNewlines)
            .lazy.compactMap { $0.isEmpty ? nil : extractVideoIdFromURLToken($0) }.first
    }

    private func fetchPlayerResponse(videoId: String) async throws -> Data {
        let body: [String: Any] = [
            "context": ["client": [
                "clientName": "IOS", "clientVersion": Self.iosVer, "deviceMake": "Apple", "deviceModel": "iPhone16,2",
                "osName": "iOS", "osVersion": "18.3.1.22D72", "hl": currentLanguageCode(), "gl": currentCountryCode(),
            ]],
            "videoId": videoId, "cpn": Self.randomCpn(), "contentCheckOk": true, "racyCheckOk": true,
        ]
        return try await postJSON(endpoint: "player", body: body, headers: [
            "User-Agent": Self.iosUA, "X-YouTube-Client-Name": "5", "X-YouTube-Client-Version": Self.iosVer,
        ])
    }

    private func fetchSingleTrackDetails(videoId: String) async throws -> SitaraTrack {
        let data = try await fetchPlayerResponse(videoId: videoId)
        guard let root = SitaraNet.jsonDict(data) else { throw YouTubeMusicClientError.invalidResponsePayload }
        let details = Self.dict(root, "videoDetails") ?? [:]
        let title = (details["title"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).nonEmpty ?? "YouTube Track"
        let artist = SitaraNet.cleanArtist(details["author"] as? String ?? "").nonEmpty ?? "YouTube Music"
        let length = Double(details["lengthSeconds"] as? String ?? "") ?? 0
        let thumbs = Self.array(details, "thumbnail", "thumbnails") ?? []
        return Self.makeYouTubeTrack(id: videoId, title: title, artist: artist, album: "YouTube Music",
                                    durationSec: max(0, length), artworkUrl: Self.largestArtworkURL(from: thumbs))
    }

    private func postWebRemix(endpoint: String, body: [String: Any]) async throws -> Data {
        var headers: [String: String] = [
            "User-Agent": Self.browserUA, "Origin": "https://music.youtube.com",
            "Referer": "https://music.youtube.com/", "X-YouTube-Client-Name": "67", "X-YouTube-Client-Version": Self.webVer,
        ]
        if let visitorData, !visitorData.isEmpty { headers["X-Goog-Visitor-Id"] = visitorData }
        let data = try await postJSON(endpoint: endpoint, body: body, headers: headers)
        if let visitor = (Self.dict(SitaraNet.jsonDict(data), "responseContext")?["visitorData"] as? String)?.nonEmpty {
            visitorData = visitor
        }
        return data
    }

    private func postJSON(endpoint: String, body: [String: Any], headers: [String: String]) async throws -> Data {
        guard let url = URL(string: "\(Self.base)/\(endpoint)?prettyPrint=false") else { throw YouTubeMusicClientError.invalidRequestURL }
        var h = headers; h["Content-Type"] = "application/json; charset=utf-8"
        let (data, status) = try await SitaraNet.fetch(session: session, url: url, method: "POST",
                                                         headers: h, body: try JSONSerialization.data(withJSONObject: body), timeout: 15)
        guard (200...299).contains(status) else { throw YouTubeMusicClientError.httpError(statusCode: status, endpoint: endpoint) }
        return data
    }

    private func webRemixContext(countryCode: String) -> [String: Any] {
        var client: [String: Any] = ["clientName": "WEB_REMIX", "clientVersion": Self.webVer, "hl": currentLanguageCode(), "gl": countryCode]
        if let visitorData, !visitorData.isEmpty { client["visitorData"] = visitorData }
        return ["client": client]
    }

    private func currentLanguageCode() -> String { Locale.current.language.languageCode?.identifier.nonEmpty ?? "en" }
    private func currentCountryCode() -> String { Self.normalizedCountryCode(Locale.current.region?.identifier ?? "US") }
    private static func normalizedCountryCode(_ code: String) -> String {
        let c = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased(); return c.count == 2 ? c : "US"
    }
    private static func randomCpn() -> String {
        let chars = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_")
        return String((0..<16).compactMap { _ in chars.randomElement() })
    }

    private static func pickBestAudioURL(from formats: [[String: Any]]) -> URL? {
        struct Candidate { let url: URL; let bitrate, rank: Int; let preferred, isDefault, isPrimary: Bool }
        let items: [Candidate] = formats.compactMap { f in
            guard let raw = f["url"] as? String, raw.hasPrefix("https://"), let url = URL(string: raw) else { return nil }
            let container = ((f["mimeType"] as? String ?? "").lowercased().split(separator: ";", maxSplits: 1).first
                .map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) }) ?? ""
            guard container.hasPrefix("audio/") else { return nil }
            let (rank, pref) = container == "audio/webm" ? (2, true) : (container == "audio/mp4" ? (1, true) : (0, false))
            let isDefault = (dict(f, "audioTrack")?["audioIsDefault"] as? Bool) ?? true
            let trackType = (f["audioTrackType"] as? String)?.uppercased() ?? ""
            let avg = (f["averageBitrate"] as? NSNumber)?.intValue ?? 0, rawRate = (f["bitrate"] as? NSNumber)?.intValue ?? 0
            return Candidate(url: url, bitrate: avg > 0 ? avg : rawRate, rank: rank, preferred: pref,
                             isDefault: isDefault, isPrimary: trackType != "DUBBED" && trackType != "DESCRIPTIVE")
        }
        guard !items.isEmpty else { return nil }
        let primary = items.filter { $0.isDefault && $0.isPrimary }, defaults = items.filter(\.isDefault)
        let pool = !primary.isEmpty ? primary : (!defaults.isEmpty ? defaults : items)
        return pool.max {
            ($0.preferred != $1.preferred) ? (!$0.preferred && $1.preferred)
                : ($0.bitrate != $1.bitrate ? $0.bitrate < $1.bitrate : $0.rank < $1.rank)
        }?.url
    }

    private static func dict(_ root: Any?, _ path: String...) -> [String: Any]? {
        var cur: Any? = root
        for key in path { guard let map = cur as? [String: Any] else { return nil }; cur = map[key] }
        return cur as? [String: Any]
    }

    private static func array(_ root: Any?, _ path: String...) -> [[String: Any]]? {
        var cur: Any? = root
        for key in path { guard let map = cur as? [String: Any] else { return nil }; cur = map[key] }
        return cur as? [[String: Any]]
    }

    private static func extractSectionLists(from root: [String: Any]) -> [[String: Any]] {
        var sections: [[String: Any]] = []
        if let contents = dict(root, "contents") {
            for key in ["singleColumnBrowseResultsRenderer", "twoColumnBrowseResultsRenderer", "tabbedSearchResultsRenderer"] {
                if let tabs = array(contents, key, "tabs") {
                    sections += tabs.flatMap { array($0, "tabRenderer", "content", "sectionListRenderer", "contents") ?? [] }
                }
            }
            if let list = array(contents, "twoColumnBrowseResultsRenderer", "secondaryContents", "sectionListRenderer", "contents") { sections += list }
        }
        if let cont = dict(root, "continuationContents") {
            if let list = array(cont, "sectionListContinuation", "contents") { sections += list }
            if let shelf = dict(cont, "musicShelfContinuation") { sections.append(["musicShelfRenderer": shelf]) }
            if let pl = dict(cont, "musicPlaylistShelfContinuation") { sections.append(["musicPlaylistShelfRenderer": pl]) }
        }
        return sections
    }

    private static func parseSectionObject(_ section: [String: Any], append: (SitaraTrack?) -> Void) {
        for key in ["musicShelfRenderer", "musicPlaylistShelfRenderer", "musicCarouselShelfRenderer"] {
            for item in array(section, key, "contents") ?? [] { parseItemObject(item, append: append) }
        }
        for item in array(section, "gridRenderer", "items") ?? [] { parseItemObject(item, append: append) }
        for nested in array(section, "itemSectionRenderer", "contents") ?? [] {
            parseSectionObject(nested, append: append); parseItemObject(nested, append: append)
        }
    }

    private static func parseItemObject(_ item: [String: Any], append: (SitaraTrack?) -> Void) {
        if let r = dict(item, "musicResponsiveListItemRenderer") { append(parseResponsiveListItem(r)) }
        if let t = dict(item, "musicTwoRowItemRenderer") { append(parseTwoRowItem(t)) }
    }

    private static func walkForMusicItems(in node: Any, append: (SitaraTrack?) -> Void) {
        if let map = node as? [String: Any] {
            parseItemObject(map, append: append); map.values.forEach { walkForMusicItems(in: $0, append: append) }
        } else if let list = node as? [Any] { list.forEach { walkForMusicItems(in: $0, append: append) } }
    }

    private static func parseResponsiveListItem(_ renderer: [String: Any]) -> SitaraTrack? {
        guard let videoId = extractVideoId(fromResponsiveItem: renderer) else { return nil }
        let columns: [[[String: Any]]] = (renderer["flexColumns"] as? [[String: Any]] ?? []).map { col in
            let text = dict(col, "musicResponsiveListItemFlexColumnRenderer", "text")
            if let runs = text?["runs"] as? [[String: Any]] { return runs }
            return (text?["simpleText"] as? String).map { [["text": $0]] } ?? []
        }
        let rawTitle = joinRunsText(columns.first ?? []).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !rawTitle.isEmpty else { return nil }
        let byRuns = columns.count > 1 ? columns[1] : []
        let artist = SitaraNet.cleanArtist(runsTextBeforeSeparator(byRuns)).nonEmpty ?? "YouTube Music"

        var album = ""
        if columns.count > 2 {
            let third = columns[2]
            album = (third.first { browseId(ofRun: $0)?.hasPrefix("MPREb_") == true }?["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if album.isEmpty {
                let cand = runsTextBeforeSeparator(third).trimmingCharacters(in: .whitespacesAndNewlines)
                if !cand.isEmpty, parseClockDuration(cand) == nil { album = cand }
            }
        }
        if album.isEmpty {
            album = runsAfterSeparator(byRuns).lazy.compactMap { run in
                let text = (run["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                return (browseId(ofRun: run)?.hasPrefix("MPREb_") == true && !text.isEmpty) ? text : nil
            }.first ?? "YouTube Music"
        }

        var durationSec = parseDurationFromRuns(byRuns)
        if durationSec <= 0 {
            for col in (renderer["fixedColumns"] as? [[String: Any]] ?? []) {
                let parsed = parseDurationFromRuns(array(col, "musicResponsiveListItemFixedColumnRenderer", "text", "runs") ?? [])
                if parsed > 0 { durationSec = parsed; break }
            }
        }
        let thumbs = array(renderer, "thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails") ?? []
        return makeYouTubeTrack(id: videoId, title: rawTitle, artist: artist, album: album,
                                durationSec: durationSec, artworkUrl: largestArtworkURL(from: thumbs))
    }

    private static func parseTwoRowItem(_ renderer: [String: Any]) -> SitaraTrack? {
        guard let vid = dict(renderer, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String, isValidVideoId(vid) else { return nil }
        let title = joinRunsText(array(renderer, "title", "runs") ?? []).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !title.isEmpty else { return nil }
        let subRuns = array(renderer, "subtitle", "runs") ?? []
        let artist = SitaraNet.cleanArtist(runsTextBeforeSeparator(subRuns)).nonEmpty ?? "YouTube Music"
        let thumbs = array(renderer, "thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails") ?? []
        return makeYouTubeTrack(id: vid, title: title, artist: artist, album: "YouTube Music",
                                durationSec: parseDurationFromRuns(subRuns), artworkUrl: largestArtworkURL(from: thumbs))
    }

    private static func extractChartPlaylistBrowseId(from data: Data) -> String? {
        guard let root = SitaraNet.jsonDict(data) else { return nil }
        var found: String?
        func inspect(_ node: Any) {
            guard found == nil else { return }
            if let map = node as? [String: Any] {
                if let br = dict(map, "musicTwoRowItemRenderer", "navigationEndpoint", "browseEndpoint"),
                   let id = br["browseId"] as? String,
                   (id.hasPrefix("VL") && id.count > 2) ||
                   (dict(br, "browseEndpointContextSupportedConfigs", "browseEndpointContextMusicConfig")?["pageType"] as? String) == "MUSIC_PAGE_TYPE_PLAYLIST" {
                    found = id.hasPrefix("VL") ? id : "VL\(id)"; return
                }
                if let id = dict(map, "moreContentButton", "buttonRenderer", "navigationEndpoint", "browseEndpoint")?["browseId"] as? String,
                   id.hasPrefix("VL") { found = id; return }
                map.values.forEach(inspect)
            } else if let arr = node as? [Any] { arr.forEach(inspect) }
        }
        inspect(root)
        return found
    }

    private static func extractVideoId(fromResponsiveItem r: [String: Any]) -> String? {
        if let direct = [
            dict(r, "playlistItemData")?["videoId"] as? String,
            dict(r, "overlay", "musicItemThumbnailOverlayRenderer", "content", "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint")?["videoId"] as? String,
            dict(r, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String,
        ].compactMap({ $0 }).first(where: isValidVideoId) { return direct }
        if let cols = r["flexColumns"] as? [[String: Any]],
           let firstRuns = array(cols.first, "musicResponsiveListItemFlexColumnRenderer", "text", "runs") {
            return firstRuns.compactMap { dict($0, "navigationEndpoint", "watchEndpoint")?["videoId"] as? String }.first(where: isValidVideoId)
        }
        return nil
    }

    private static func largestArtworkURL(from thumbnails: [[String: Any]]) -> String? {
        let best = thumbnails.max {
            let lw = ($0["width"] as? NSNumber)?.int64Value ?? 0, lh = ($0["height"] as? NSNumber)?.int64Value ?? 0
            let rw = ($1["width"] as? NSNumber)?.int64Value ?? 0, rh = ($1["height"] as? NSNumber)?.int64Value ?? 0
            return (lw * lh) < (rw * rh)
        }
        guard var raw = (best?["url"] as? String)?.nonEmpty else { return nil }
        if let r = raw.range(of: #"=w\d+-h\d+"#, options: .regularExpression) { raw.replaceSubrange(r, with: "=w544-h544") }
        if let r = raw.range(of: #"=s\d+(?=-|$)"#, options: .regularExpression) { raw.replaceSubrange(r, with: "=s544") }
        return raw
    }

    private static func browseId(ofRun run: [String: Any]) -> String? { dict(run, "navigationEndpoint", "browseEndpoint")?["browseId"] as? String }
    private static func joinRunsText(_ runs: [[String: Any]]) -> String { runs.compactMap { $0["text"] as? String }.joined() }

    private static func runsTextBeforeSeparator(_ runs: [[String: Any]]) -> String {
        var out = ""
        for run in runs {
            let text = run["text"] as? String ?? "", t = text.trimmingCharacters(in: .whitespaces)
            if t == "•" || t == "·" || text == " • " { break }
            out += text
        }
        return out.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    private static func runsAfterSeparator(_ runs: [[String: Any]]) -> [[String: Any]] {
        guard let idx = runs.firstIndex(where: { let t = ($0["text"] as? String ?? "").trimmingCharacters(in: .whitespaces); return t == "•" || t == "·" }) else { return [] }
        return Array(runs.dropFirst(idx + 1))
    }

    private static func parseDurationFromRuns(_ runs: [[String: Any]]) -> Double {
        runs.reversed().compactMap { parseClockDuration(($0["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)) }.first ?? 0
    }

    private static func parseClockDuration(_ text: String) -> Double? {
        let nums = text.split(separator: ":").compactMap { Int($0) }
        return nums.count == 2 ? Double(nums[0] * 60 + nums[1]) : (nums.count == 3 ? Double(nums[0] * 3600 + nums[1] * 60 + nums[2]) : nil)
    }

    private static func extractVideoIdFromURLToken(_ token: String) -> String? {
        let cleaned = token.trimmingCharacters(in: CharacterSet(charactersIn: "()[]<>.,;\"'"))
        guard !cleaned.isEmpty, let comps = URLComponents(string: cleaned.contains("://") ? cleaned : "https://\(cleaned)"),
              let scheme = comps.scheme?.lowercased(), scheme == "http" || scheme == "https",
              let host = comps.host?.lowercased() else { return nil }
        if shortHosts.contains(host) {
            let cand = comps.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).split(separator: "/").first.map(String.init) ?? ""
            return isValidVideoId(cand) ? cand : nil
        }
        guard watchHosts.contains(host) else { return nil }
        if comps.path == "/watch" || comps.path.isEmpty {
            let vid = comps.queryItems?.first(where: { $0.name == "v" })?.value ?? ""
            return isValidVideoId(vid) ? vid : nil
        }
        let segs = comps.path.split(separator: "/").map(String.init)
        return segs.count >= 2 && ["shorts", "embed", "live", "v"].contains(segs[0]) && isValidVideoId(segs[1]) ? segs[1] : nil
    }

    private static func isValidVideoId(_ id: String) -> Bool {
        id.count == 11 && id.unicodeScalars.allSatisfy {
            let v = $0.value; return (48...57).contains(v) || (65...90).contains(v) || (97...122).contains(v) || v == 95 || v == 45
        }
    }

    private static func makeYouTubeTrack(id: String, title: String, artist: String, album: String, durationSec: Double, artworkUrl: String?) -> SitaraTrack {
        SitaraTrack(id: id, title: title, artist: artist, album: album, durationSec: durationSec,
                    isYouTube: true, artworkUrl: artworkUrl, formatLabel: "YT AUDIO", codecDetail: "Adaptive AAC / Opus Stream")
    }
}
