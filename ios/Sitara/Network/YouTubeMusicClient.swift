import Foundation

enum YouTubeMusicClientError: LocalizedError, Sendable {
    case invalidVideoId(String)
    case invalidRequestURL
    case invalidResponsePayload
    case httpError(statusCode: Int, endpoint: String)
    case unplayableStream(status: String, reason: String?)
    case noPlayableAudioStream

    var errorDescription: String? {
        switch self {
        case .invalidVideoId(let raw):
            return "Invalid YouTube video identifier: \(raw)"
        case .invalidRequestURL:
            return "Could not construct YouTube Music API URL."
        case .invalidResponsePayload:
            return "YouTube Music returned an unreadable JSON payload."
        case .httpError(let statusCode, let endpoint):
            return "YouTube Music \(endpoint) returned HTTP \(statusCode)."
        case .unplayableStream(let status, let reason):
            if let reason, !reason.isEmpty {
                return "YouTube stream unavailable (\(status)): \(reason)"
            }
            return "YouTube stream unavailable (\(status))."
        case .noPlayableAudioStream:
            return "No playable HTTPS audio stream found in YouTube player response."
        }
    }
}

/// Pure Foundation URLSession client for YouTube Music search, charts browse, and iOS stream resolution.
actor YouTubeMusicClient {
    private static let browseURLString = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false"
    private static let searchURLString = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
    private static let playerURLString = "https://music.youtube.com/youtubei/v1/player?prettyPrint=false"

    private static let webRemixClientName = "WEB_REMIX"
    private static let webRemixClientVersion = "1.20250101.01.00"
    private static let songsSearchParams = "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
    private static let chartsBrowseId = "FEmusic_charts"

    private static let iosClientName = "IOS"
    private static let iosClientVersion = "20.10.4"
    private static let iosDeviceMake = "Apple"
    private static let iosDeviceModel = "iPhone16,2"
    private static let iosOSVersion = "18.3.1.22D72"
    private static let iosUserAgent = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"
    private static let browserUserAgent = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"

    private static let watchHosts: Set<String> = [
        "youtube.com",
        "www.youtube.com",
        "m.youtube.com",
        "music.youtube.com",
    ]
    private static let shortHosts: Set<String> = [
        "youtu.be",
        "www.youtu.be",
    ]

    private let session: URLSession
    private var visitorData: String?

    init(session: URLSession = .shared) {
        self.session = session
    }

    // MARK: - Network API

    func searchSongs(query: String) async throws -> [SitaraTrack] {
        let trimmed = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }

        if let directId = Self.videoIdFromLink(trimmed) {
            let track = try await fetchSingleTrackDetails(videoId: directId)
            return [track]
        }

        let body: [String: Any] = [
            "context": webRemixContext(countryCode: currentCountryCode()),
            "query": trimmed,
            "params": Self.songsSearchParams,
        ]
        let data = try await postJSON(
            urlString: Self.searchURLString,
            endpointName: "search",
            body: body,
            headers: webRemixHeaders()
        )
        captureVisitorData(from: data)
        return Self.parseBrowseSongs(from: data)
    }

    func trendingCharts(countryCode: String = "US") async throws -> [SitaraTrack] {
        let normalizedCountry = Self.normalizedCountryCode(countryCode)
        let chartsData = try await postJSON(
            urlString: Self.browseURLString,
            endpointName: "browse",
            body: [
                "context": webRemixContext(countryCode: normalizedCountry),
                "browseId": Self.chartsBrowseId,
            ],
            headers: webRemixHeaders()
        )
        captureVisitorData(from: chartsData)

        let directSongs = Self.parseBrowseSongs(from: chartsData)
        if !directSongs.isEmpty {
            return directSongs
        }

        guard let playlistBrowseId = Self.extractChartPlaylistBrowseId(from: chartsData) else {
            return []
        }

        let playlistData = try await postJSON(
            urlString: Self.browseURLString,
            endpointName: "browse",
            body: [
                "context": webRemixContext(countryCode: normalizedCountry),
                "browseId": playlistBrowseId,
            ],
            headers: webRemixHeaders()
        )
        captureVisitorData(from: playlistData)
        return Self.parseBrowseSongs(from: playlistData)
    }

    func resolveAudioStream(videoId: String) async throws -> URL {
        let resolvedId = try normalizedVideoId(from: videoId)
        let data = try await fetchPlayerResponse(videoId: resolvedId)
        return try Self.extractBestAudioStreamUrl(fromPlayerResponse: data)
    }

    // MARK: - Static Parsers

    static func extractBestAudioStreamUrl(fromPlayerResponse data: Data) throws -> URL {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw YouTubeMusicClientError.invalidResponsePayload
        }

        if let playability = root["playabilityStatus"] as? [String: Any],
           let status = playability["status"] as? String,
           status.caseInsensitiveCompare("OK") != .orderedSame {
            throw YouTubeMusicClientError.unplayableStream(
                status: status,
                reason: playability["reason"] as? String
            )
        }

        guard let streamingData = root["streamingData"] as? [String: Any] else {
            throw YouTubeMusicClientError.noPlayableAudioStream
        }

        let adaptive = streamingData["adaptiveFormats"] as? [[String: Any]] ?? []
        let muxed = streamingData["formats"] as? [[String: Any]] ?? []

        if let adaptiveBest = pickBestAudioURL(from: adaptive) {
            return adaptiveBest
        }
        if let muxedBest = pickBestAudioURL(from: muxed) {
            return muxedBest
        }
        if let hlsRaw = streamingData["hlsManifestUrl"] as? String,
           hlsRaw.hasPrefix("https://"),
           let hlsUrl = URL(string: hlsRaw) {
            return hlsUrl
        }

        throw YouTubeMusicClientError.noPlayableAudioStream
    }

    static func parseBrowseSongs(from data: Data) -> [SitaraTrack] {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return []
        }

        var tracks: [SitaraTrack] = []
        var seenIds = Set<String>()

        func appendUnique(_ track: SitaraTrack?) {
            guard let track, !track.id.isEmpty, seenIds.insert(track.id).inserted else { return }
            tracks.append(track)
        }

        let sectionContainers = extractSectionLists(from: root)
        for section in sectionContainers {
            parseSectionObject(section, append: appendUnique)
        }

        if tracks.isEmpty {
            walkForMusicItems(in: root, append: appendUnique)
        }

        return tracks
    }

    static func videoIdFromLink(_ input: String) -> String? {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return nil }

        for token in trimmed.components(separatedBy: .whitespacesAndNewlines) where !token.isEmpty {
            if let extracted = extractVideoIdFromURLToken(token) {
                return extracted
            }
        }
        return nil
    }

    // MARK: - Private Network Helpers

    private func fetchPlayerResponse(videoId: String) async throws -> Data {
        let body: [String: Any] = [
            "context": [
                "client": [
                    "clientName": Self.iosClientName,
                    "clientVersion": Self.iosClientVersion,
                    "deviceMake": Self.iosDeviceMake,
                    "deviceModel": Self.iosDeviceModel,
                    "osName": "iOS",
                    "osVersion": Self.iosOSVersion,
                    "hl": currentLanguageCode(),
                    "gl": currentCountryCode(),
                ],
            ],
            "videoId": videoId,
            "cpn": Self.randomContentPlaybackNonce(),
            "contentCheckOk": true,
            "racyCheckOk": true,
        ]

        let headers: [String: String] = [
            "User-Agent": Self.iosUserAgent,
            "X-YouTube-Client-Name": "5",
            "X-YouTube-Client-Version": Self.iosClientVersion,
        ]

        return try await postJSON(
            urlString: Self.playerURLString,
            endpointName: "player",
            body: body,
            headers: headers
        )
    }

    private func fetchSingleTrackDetails(videoId: String) async throws -> SitaraTrack {
        let data = try await fetchPlayerResponse(videoId: videoId)
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            throw YouTubeMusicClientError.invalidResponsePayload
        }

        let details = root["videoDetails"] as? [String: Any] ?? [:]
        let title = (details["title"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines)
            .nonEmpty ?? "YouTube Track"
        let rawAuthor = (details["author"] as? String) ?? ""
        let artist = Self.cleanArtistName(rawAuthor).nonEmpty ?? "YouTube Music"
        let lengthSec = Double(details["lengthSeconds"] as? String ?? "") ?? 0
        let thumbs = (details["thumbnail"] as? [String: Any])?["thumbnails"] as? [[String: Any]] ?? []
        let artworkUrl = Self.largestArtworkURL(from: thumbs)

        return Self.makeYouTubeTrack(
            id: videoId,
            title: title,
            artist: artist,
            album: "YouTube Music",
            durationSec: max(0, lengthSec),
            artworkUrl: artworkUrl
        )
    }

    private func postJSON(
        urlString: String,
        endpointName: String,
        body: [String: Any],
        headers: [String: String]
    ) async throws -> Data {
        guard let url = URL(string: urlString) else {
            throw YouTubeMusicClientError.invalidRequestURL
        }

        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.timeoutInterval = 15
        request.setValue("application/json; charset=utf-8", forHTTPHeaderField: "Content-Type")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        for (key, value) in headers {
            request.setValue(value, forHTTPHeaderField: key)
        }
        request.httpBody = try JSONSerialization.data(withJSONObject: body)

        let (data, response) = try await session.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw YouTubeMusicClientError.httpError(statusCode: http.statusCode, endpoint: endpointName)
        }
        return data
    }

    private func webRemixContext(countryCode: String) -> [String: Any] {
        var client: [String: Any] = [
            "clientName": Self.webRemixClientName,
            "clientVersion": Self.webRemixClientVersion,
            "hl": currentLanguageCode(),
            "gl": countryCode,
        ]
        if let visitorData, !visitorData.isEmpty {
            client["visitorData"] = visitorData
        }
        return ["client": client]
    }

    private func webRemixHeaders() -> [String: String] {
        var headers: [String: String] = [
            "User-Agent": Self.browserUserAgent,
            "Origin": "https://music.youtube.com",
            "Referer": "https://music.youtube.com/",
            "X-YouTube-Client-Name": "67",
            "X-YouTube-Client-Version": Self.webRemixClientVersion,
        ]
        if let visitorData, !visitorData.isEmpty {
            headers["X-Goog-Visitor-Id"] = visitorData
        }
        return headers
    }

    private func captureVisitorData(from data: Data) {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let context = root["responseContext"] as? [String: Any],
              let visitor = context["visitorData"] as? String,
              !visitor.isEmpty else {
            return
        }
        visitorData = visitor
    }

    private func normalizedVideoId(from input: String) throws -> String {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        if Self.isValidVideoId(trimmed) {
            return trimmed
        }
        if let parsed = Self.videoIdFromLink(trimmed) {
            return parsed
        }
        throw YouTubeMusicClientError.invalidVideoId(input)
    }

    private func currentLanguageCode() -> String {
        let code = Locale.current.language.languageCode?.identifier ?? "en"
        return code.isEmpty ? "en" : code
    }

    private func currentCountryCode() -> String {
        let region = Locale.current.region?.identifier ?? "US"
        return Self.normalizedCountryCode(region)
    }

    private static func normalizedCountryCode(_ code: String) -> String {
        let clean = code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return clean.count == 2 ? clean : "US"
    }

    private static func randomContentPlaybackNonce() -> String {
        let alphabet = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_")
        return String((0..<16).compactMap { _ in alphabet.randomElement() })
    }

    // MARK: - Private Stream Selection

    private struct AudioCandidate {
        let url: URL
        let bitrate: Int
        let containerRank: Int
        let isPreferredContainer: Bool
        let isDefaultTrack: Bool
        let isPrimaryType: Bool
    }

    private static func pickBestAudioURL(from formats: [[String: Any]]) -> URL? {
        let candidates: [AudioCandidate] = formats.compactMap { format in
            guard let urlString = format["url"] as? String,
                  urlString.hasPrefix("https://"),
                  let url = URL(string: urlString) else {
                return nil
            }

            let mimeType = (format["mimeType"] as? String ?? "").lowercased()
            let container = mimeType.split(separator: ";", maxSplits: 1).first
                .map { String($0).trimmingCharacters(in: .whitespacesAndNewlines) } ?? ""
            guard container.hasPrefix("audio/") else {
                return nil
            }

            let containerRank: Int
            let isPreferredContainer: Bool
            switch container {
            case "audio/webm":
                containerRank = 2
                isPreferredContainer = true
            case "audio/mp4":
                containerRank = 1
                isPreferredContainer = true
            default:
                containerRank = 0
                isPreferredContainer = false
            }

            let audioTrack = format["audioTrack"] as? [String: Any]
            let isDefaultTrack = (audioTrack?["audioIsDefault"] as? Bool) ?? true
            let trackType = (format["audioTrackType"] as? String)?.uppercased() ?? ""
            let isPrimaryType = trackType != "DUBBED" && trackType != "DESCRIPTIVE"

            let avgBitrate = (format["averageBitrate"] as? NSNumber)?.intValue ?? 0
            let rawBitrate = (format["bitrate"] as? NSNumber)?.intValue ?? 0
            let bitrate = avgBitrate > 0 ? avgBitrate : rawBitrate

            return AudioCandidate(
                url: url,
                bitrate: bitrate,
                containerRank: containerRank,
                isPreferredContainer: isPreferredContainer,
                isDefaultTrack: isDefaultTrack,
                isPrimaryType: isPrimaryType
            )
        }

        guard !candidates.isEmpty else { return nil }

        let primaryDefaults = candidates.filter { $0.isDefaultTrack && $0.isPrimaryType }
        let defaultsOnly = candidates.filter(\.isDefaultTrack)
        let pool = !primaryDefaults.isEmpty ? primaryDefaults : (!defaultsOnly.isEmpty ? defaultsOnly : candidates)

        return pool.max { lhs, rhs in
            if lhs.isPreferredContainer != rhs.isPreferredContainer {
                return !lhs.isPreferredContainer && rhs.isPreferredContainer
            }
            if lhs.bitrate != rhs.bitrate {
                return lhs.bitrate < rhs.bitrate
            }
            return lhs.containerRank < rhs.containerRank
        }?.url
    }

    // MARK: - Private Browse/Search JSON Parsers

    private static func extractSectionLists(from root: [String: Any]) -> [[String: Any]] {
        var sections: [[String: Any]] = []

        if let contents = root["contents"] as? [String: Any] {
            if let single = contents["singleColumnBrowseResultsRenderer"] as? [String: Any],
               let tabs = single["tabs"] as? [[String: Any]] {
                sections.append(contentsOf: sectionsFromTabs(tabs))
            }

            if let twoCol = contents["twoColumnBrowseResultsRenderer"] as? [String: Any] {
                if let secondary = twoCol["secondaryContents"] as? [String: Any],
                   let secList = secondary["sectionListRenderer"] as? [String: Any],
                   let listContents = secList["contents"] as? [[String: Any]] {
                    sections.append(contentsOf: listContents)
                }
                if let tabs = twoCol["tabs"] as? [[String: Any]] {
                    sections.append(contentsOf: sectionsFromTabs(tabs))
                }
            }

            if let tabbedSearch = contents["tabbedSearchResultsRenderer"] as? [String: Any],
               let tabs = tabbedSearch["tabs"] as? [[String: Any]] {
                sections.append(contentsOf: sectionsFromTabs(tabs))
            }
        }

        if let cont = root["continuationContents"] as? [String: Any] {
            if let sectionCont = cont["sectionListContinuation"] as? [String: Any],
               let listContents = sectionCont["contents"] as? [[String: Any]] {
                sections.append(contentsOf: listContents)
            }
            if let shelfCont = cont["musicShelfContinuation"] as? [String: Any] {
                sections.append(["musicShelfRenderer": shelfCont])
            }
            if let playlistCont = cont["musicPlaylistShelfContinuation"] as? [String: Any] {
                sections.append(["musicPlaylistShelfRenderer": playlistCont])
            }
        }

        return sections
    }

    private static func sectionsFromTabs(_ tabs: [[String: Any]]) -> [[String: Any]] {
        var out: [[String: Any]] = []
        for tab in tabs {
            guard let tabRenderer = tab["tabRenderer"] as? [String: Any],
                  let content = tabRenderer["content"] as? [String: Any],
                  let sectionList = content["sectionListRenderer"] as? [String: Any],
                  let listContents = sectionList["contents"] as? [[String: Any]] else {
                continue
            }
            out.append(contentsOf: listContents)
        }
        return out
    }

    private static func parseSectionObject(_ section: [String: Any], append: (SitaraTrack?) -> Void) {
        for shelfKey in ["musicShelfRenderer", "musicPlaylistShelfRenderer", "musicCarouselShelfRenderer"] {
            if let shelf = section[shelfKey] as? [String: Any],
               let items = shelf["contents"] as? [[String: Any]] {
                for item in items {
                    parseItemObject(item, append: append)
                }
            }
        }

        if let grid = section["gridRenderer"] as? [String: Any],
           let items = grid["items"] as? [[String: Any]] {
            for item in items {
                parseItemObject(item, append: append)
            }
        }

        if let itemSection = section["itemSectionRenderer"] as? [String: Any],
           let contents = itemSection["contents"] as? [[String: Any]] {
            for nested in contents {
                parseSectionObject(nested, append: append)
                parseItemObject(nested, append: append)
            }
        }
    }

    private static func parseItemObject(_ item: [String: Any], append: (SitaraTrack?) -> Void) {
        if let responsive = item["musicResponsiveListItemRenderer"] as? [String: Any] {
            append(parseResponsiveListItem(responsive))
        }
        if let twoRow = item["musicTwoRowItemRenderer"] as? [String: Any] {
            append(parseTwoRowItem(twoRow))
        }
    }

    private static func walkForMusicItems(in node: Any, append: (SitaraTrack?) -> Void) {
        if let dict = node as? [String: Any] {
            if let responsive = dict["musicResponsiveListItemRenderer"] as? [String: Any] {
                append(parseResponsiveListItem(responsive))
            }
            if let twoRow = dict["musicTwoRowItemRenderer"] as? [String: Any] {
                append(parseTwoRowItem(twoRow))
            }
            for value in dict.values {
                walkForMusicItems(in: value, append: append)
            }
        } else if let array = node as? [Any] {
            for element in array {
                walkForMusicItems(in: element, append: append)
            }
        }
    }

    private static func parseResponsiveListItem(_ renderer: [String: Any]) -> SitaraTrack? {
        guard let videoId = extractVideoId(fromResponsiveItem: renderer) else {
            return nil
        }

        let flexColumns = renderer["flexColumns"] as? [[String: Any]] ?? []
        let columnRuns: [[[String: Any]]] = flexColumns.map { col in
            let inner = col["musicResponsiveListItemFlexColumnRenderer"] as? [String: Any] ?? [:]
            let text = inner["text"] as? [String: Any] ?? [:]
            if let runs = text["runs"] as? [[String: Any]] {
                return runs
            }
            if let simple = text["simpleText"] as? String {
                return [["text": simple]]
            }
            return []
        }

        let titleRuns = columnRuns.first ?? []
        let rawTitle = joinRunsText(titleRuns).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !rawTitle.isEmpty else { return nil }

        let byRuns = columnRuns.count > 1 ? columnRuns[1] : []
        let artistRaw = runsTextBeforeSeparator(byRuns).trimmingCharacters(in: .whitespacesAndNewlines)
        let artist = cleanArtistName(artistRaw).nonEmpty ?? "YouTube Music"

        var album = ""
        if columnRuns.count > 2 {
            let thirdRuns = columnRuns[2]
            if let albumRun = thirdRuns.first(where: { browseId(ofRun: $0)?.hasPrefix("MPREb_") == true }) {
                album = (albumRun["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            }
            if album.isEmpty {
                let candidate = runsTextBeforeSeparator(thirdRuns).trimmingCharacters(in: .whitespacesAndNewlines)
                if !candidate.isEmpty, parseClockDuration(candidate) == nil {
                    album = candidate
                }
            }
        }
        if album.isEmpty {
            let trailing = runsAfterSeparator(byRuns)
            for run in trailing {
                let text = (run["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                if browseId(ofRun: run)?.hasPrefix("MPREb_") == true, !text.isEmpty {
                    album = text
                    break
                }
            }
        }
        if album.isEmpty {
            album = "YouTube Music"
        }

        var durationSec = parseDurationFromRuns(byRuns)
        if durationSec <= 0,
           let fixedColumns = renderer["fixedColumns"] as? [[String: Any]] {
            for col in fixedColumns {
                let fixed = col["musicResponsiveListItemFixedColumnRenderer"] as? [String: Any] ?? [:]
                let runs = (fixed["text"] as? [String: Any])?["runs"] as? [[String: Any]] ?? []
                let parsed = parseDurationFromRuns(runs)
                if parsed > 0 {
                    durationSec = parsed
                    break
                }
            }
        }

        let thumbs = extractThumbnails(from: renderer["thumbnail"] as? [String: Any])
        let artworkUrl = largestArtworkURL(from: thumbs)

        return makeYouTubeTrack(
            id: videoId,
            title: rawTitle,
            artist: artist,
            album: album,
            durationSec: durationSec,
            artworkUrl: artworkUrl
        )
    }

    private static func parseTwoRowItem(_ renderer: [String: Any]) -> SitaraTrack? {
        guard let nav = renderer["navigationEndpoint"] as? [String: Any],
              let watch = nav["watchEndpoint"] as? [String: Any],
              let videoId = watch["videoId"] as? String,
              isValidVideoId(videoId) else {
            return nil
        }

        let titleRuns = (renderer["title"] as? [String: Any])?["runs"] as? [[String: Any]] ?? []
        let title = joinRunsText(titleRuns).trimmingCharacters(in: .whitespacesAndNewlines)
        guard !title.isEmpty else { return nil }

        let subRuns = (renderer["subtitle"] as? [String: Any])?["runs"] as? [[String: Any]] ?? []
        let artist = cleanArtistName(runsTextBeforeSeparator(subRuns)).nonEmpty ?? "YouTube Music"
        let durationSec = parseDurationFromRuns(subRuns)
        let thumbs = extractThumbnails(from: renderer["thumbnailRenderer"] as? [String: Any])
        let artworkUrl = largestArtworkURL(from: thumbs)

        return makeYouTubeTrack(
            id: videoId,
            title: title,
            artist: artist,
            album: "YouTube Music",
            durationSec: durationSec,
            artworkUrl: artworkUrl
        )
    }

    private static func extractChartPlaylistBrowseId(from data: Data) -> String? {
        guard let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return nil
        }
        var foundId: String?

        func inspect(_ node: Any) {
            guard foundId == nil else { return }
            if let dict = node as? [String: Any] {
                if let twoRow = dict["musicTwoRowItemRenderer"] as? [String: Any],
                   let nav = twoRow["navigationEndpoint"] as? [String: Any],
                   let browse = nav["browseEndpoint"] as? [String: Any],
                   let browseId = browse["browseId"] as? String,
                   isChartPlaylistBrowseId(browseId, browseEndpoint: browse) {
                    foundId = browseId.hasPrefix("VL") ? browseId : "VL\(browseId)"
                    return
                }
                if let moreBtn = dict["moreContentButton"] as? [String: Any],
                   let btn = moreBtn["buttonRenderer"] as? [String: Any],
                   let nav = btn["navigationEndpoint"] as? [String: Any],
                   let browse = nav["browseEndpoint"] as? [String: Any],
                   let browseId = browse["browseId"] as? String,
                   browseId.hasPrefix("VL") {
                    foundId = browseId
                    return
                }
                for value in dict.values {
                    inspect(value)
                }
            } else if let array = node as? [Any] {
                for element in array {
                    inspect(element)
                }
            }
        }

        inspect(root)
        return foundId
    }

    private static func isChartPlaylistBrowseId(_ browseId: String, browseEndpoint: [String: Any]) -> Bool {
        if browseId.hasPrefix("VL") && browseId.count > 2 {
            return true
        }
        let configs = browseEndpoint["browseEndpointContextSupportedConfigs"] as? [String: Any]
        let musicConfig = configs?["browseEndpointContextMusicConfig"] as? [String: Any]
        return (musicConfig?["pageType"] as? String) == "MUSIC_PAGE_TYPE_PLAYLIST"
    }

    private static func extractVideoId(fromResponsiveItem renderer: [String: Any]) -> String? {
        if let playlistItemData = renderer["playlistItemData"] as? [String: Any],
           let vid = playlistItemData["videoId"] as? String,
           isValidVideoId(vid) {
            return vid
        }
        if let overlay = renderer["overlay"] as? [String: Any],
           let thumbOverlay = overlay["musicItemThumbnailOverlayRenderer"] as? [String: Any],
           let content = thumbOverlay["content"] as? [String: Any],
           let playBtn = content["musicPlayButtonRenderer"] as? [String: Any],
           let playNav = playBtn["playNavigationEndpoint"] as? [String: Any],
           let watch = playNav["watchEndpoint"] as? [String: Any],
           let vid = watch["videoId"] as? String,
           isValidVideoId(vid) {
            return vid
        }
        if let nav = renderer["navigationEndpoint"] as? [String: Any],
           let watch = nav["watchEndpoint"] as? [String: Any],
           let vid = watch["videoId"] as? String,
           isValidVideoId(vid) {
            return vid
        }
        if let flexColumns = renderer["flexColumns"] as? [[String: Any]],
           let first = flexColumns.first?["musicResponsiveListItemFlexColumnRenderer"] as? [String: Any],
           let text = first["text"] as? [String: Any],
           let runs = text["runs"] as? [[String: Any]] {
            for run in runs {
                if let nav = run["navigationEndpoint"] as? [String: Any],
                   let watch = nav["watchEndpoint"] as? [String: Any],
                   let vid = watch["videoId"] as? String,
                   isValidVideoId(vid) {
                    return vid
                }
            }
        }
        return nil
    }

    private static func extractThumbnails(from container: [String: Any]?) -> [[String: Any]] {
        guard let container,
              let musicThumb = container["musicThumbnailRenderer"] as? [String: Any],
              let thumb = musicThumb["thumbnail"] as? [String: Any],
              let thumbs = thumb["thumbnails"] as? [[String: Any]] else {
            return []
        }
        return thumbs
    }

    private static func largestArtworkURL(from thumbnails: [[String: Any]]) -> String? {
        let best = thumbnails.max { lhs, rhs in
            let lw = (lhs["width"] as? NSNumber)?.int64Value ?? 0
            let lh = (lhs["height"] as? NSNumber)?.int64Value ?? 0
            let rw = (rhs["width"] as? NSNumber)?.int64Value ?? 0
            let rh = (rhs["height"] as? NSNumber)?.int64Value ?? 0
            return (lw * lh) < (rw * rh)
        }
        guard var rawUrl = best?["url"] as? String, !rawUrl.isEmpty else {
            return nil
        }
        if let sizeRange = rawUrl.range(of: #"=w\d+-h\d+"#, options: .regularExpression) {
            rawUrl.replaceSubrange(sizeRange, with: "=w544-h544")
        }
        if let avatarRange = rawUrl.range(of: #"=s\d+(?=-|$)"#, options: .regularExpression) {
            rawUrl.replaceSubrange(avatarRange, with: "=s544")
        }
        return rawUrl
    }

    private static func browseId(ofRun run: [String: Any]) -> String? {
        guard let nav = run["navigationEndpoint"] as? [String: Any],
              let browse = nav["browseEndpoint"] as? [String: Any] else {
            return nil
        }
        return browse["browseId"] as? String
    }

    private static func joinRunsText(_ runs: [[String: Any]]) -> String {
        runs.compactMap { $0["text"] as? String }.joined()
    }

    private static func runsTextBeforeSeparator(_ runs: [[String: Any]]) -> String {
        var collected = ""
        for run in runs {
            let text = run["text"] as? String ?? ""
            let trimmed = text.trimmingCharacters(in: .whitespaces)
            if trimmed == "•" || trimmed == "·" || text == " • " {
                break
            }
            collected += text
        }
        return collected
    }

    private static func runsAfterSeparator(_ runs: [[String: Any]]) -> [[String: Any]] {
        var seenSeparator = false
        var trailing: [[String: Any]] = []
        for run in runs {
            if seenSeparator {
                trailing.append(run)
            } else {
                let text = (run["text"] as? String ?? "").trimmingCharacters(in: .whitespaces)
                if text == "•" || text == "·" {
                    seenSeparator = true
                }
            }
        }
        return trailing
    }

    private static func parseDurationFromRuns(_ runs: [[String: Any]]) -> Double {
        for run in runs.reversed() {
            let text = (run["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if let seconds = parseClockDuration(text) {
                return seconds
            }
        }
        return 0
    }

    private static func parseClockDuration(_ text: String) -> Double? {
        let parts = text.split(separator: ":").map(String.init)
        guard parts.count == 2 || parts.count == 3 else { return nil }
        let nums = parts.compactMap { Int($0) }
        guard nums.count == parts.count else { return nil }
        if nums.count == 2 {
            return Double(nums[0] * 60 + nums[1])
        }
        return Double(nums[0] * 3600 + nums[1] * 60 + nums[2])
    }

    private static func cleanArtistName(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasSuffix(" - Topic") {
            return String(trimmed.dropLast(" - Topic".count)).trimmingCharacters(in: .whitespacesAndNewlines)
        }
        return trimmed
    }

    private static func extractVideoIdFromURLToken(_ token: String) -> String? {
        let cleaned = token.trimmingCharacters(in: CharacterSet(charactersIn: "()[]<>.,;\"'"))
        guard !cleaned.isEmpty else { return nil }
        let normalized = cleaned.contains("://") ? cleaned : "https://\(cleaned)"
        guard let components = URLComponents(string: normalized),
              let scheme = components.scheme?.lowercased(),
              scheme == "http" || scheme == "https",
              let host = components.host?.lowercased() else {
            return nil
        }

        if shortHosts.contains(host) {
            let candidate = components.path
                .trimmingCharacters(in: CharacterSet(charactersIn: "/"))
                .split(separator: "/")
                .first
                .map(String.init) ?? ""
            return isValidVideoId(candidate) ? candidate : nil
        }

        guard watchHosts.contains(host) else { return nil }
        if components.path == "/watch" || components.path.isEmpty {
            let vid = components.queryItems?.first(where: { $0.name == "v" })?.value ?? ""
            return isValidVideoId(vid) ? vid : nil
        }

        let segments = components.path.split(separator: "/").map(String.init)
        if segments.count >= 2, ["shorts", "embed", "live", "v"].contains(segments[0]) {
            return isValidVideoId(segments[1]) ? segments[1] : nil
        }
        return nil
    }

    private static func isValidVideoId(_ id: String) -> Bool {
        guard id.count == 11 else { return false }
        return id.unicodeScalars.allSatisfy { scalar in
            let v = scalar.value
            return (v >= 48 && v <= 57) // 0-9
                || (v >= 65 && v <= 90) // A-Z
                || (v >= 97 && v <= 122) // a-z
                || v == 95 // _
                || v == 45 // -
        }
    }

    private static func makeYouTubeTrack(
        id: String,
        title: String,
        artist: String,
        album: String,
        durationSec: Double,
        artworkUrl: String?
    ) -> SitaraTrack {
        SitaraTrack(
            id: id,
            title: title,
            artist: artist,
            album: album,
            durationSec: durationSec,
            isYouTube: true,
            artworkUrl: artworkUrl,
            formatLabel: "YT AUDIO",
            codecDetail: "Adaptive AAC / Opus Stream"
        )
    }
}

private extension String {
    var nonEmpty: String? {
        isEmpty ? nil : self
    }
}
