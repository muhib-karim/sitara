import CryptoKit
import XCTest
@testable import Sitara

final class SitaraCoreTests: XCTestCase {

    // MARK: - 1. Rust SitaraStudioDspBridge

    func testStudioDspPureFlatPassthroughBounded() {
        let dsp = SitaraStudioDspBridge()
        let sr: UInt32 = 48_000
        let frameCount = 512
        var samples = [Float](repeating: 0, count: frameCount * 2)
        for i in 0..<frameCount {
            let s = 0.5 * sin(2.0 * .pi * 440.0 * Float(i) / Float(sr))
            samples[i * 2] = s
            samples[i * 2 + 1] = s
        }

        dsp.processInterleavedF32(
            &samples,
            sampleRate: sr,
            bandsDb: [Float](repeating: 0, count: 10),
            preampDb: 0,
            spatialWidth: 0,
            bassWarmth: 0,
            vocalCut: 0,
            crossfeedStrength: 0,
            eqEnabled: false
        )

        XCTAssertTrue(samples.allSatisfy { $0.isFinite && abs($0) <= 1.0 })
        let peak = samples.map { abs($0) }.max() ?? 0
        XCTAssertGreaterThan(peak, 0.40)
        XCTAssertLessThanOrEqual(peak, 0.55)
    }

    func testStudioDspPlus12DbEqBoostIncreasesRms() {
        let dspFlat = SitaraStudioDspBridge()
        let dspBoost = SitaraStudioDspBridge()
        let sr: UInt32 = 48_000
        let frameCount = 2_048
        var base = [Float](repeating: 0, count: frameCount * 2)
        for i in 0..<frameCount {
            let s = 0.15 * sin(2.0 * .pi * 1_000.0 * Float(i) / Float(sr))
            base[i * 2] = s
            base[i * 2 + 1] = s
        }

        var flat = base
        dspFlat.processInterleavedF32(
            &flat,
            sampleRate: sr,
            bandsDb: [Float](repeating: 0, count: 10),
            preampDb: 0,
            spatialWidth: 0,
            bassWarmth: 0,
            vocalCut: 0,
            crossfeedStrength: 0,
            eqEnabled: true
        )

        var boosted = base
        var bands = [Float](repeating: 0, count: 10)
        bands[5] = 12.0 // 1 kHz band
        dspBoost.processInterleavedF32(
            &boosted,
            sampleRate: sr,
            bandsDb: bands,
            preampDb: 0,
            spatialWidth: 0,
            bassWarmth: 0,
            vocalCut: 0,
            crossfeedStrength: 0,
            eqEnabled: true
        )

        let rmsFlat = sqrt(flat.map { $0 * $0 }.reduce(0, +) / Float(flat.count))
        let rmsBoost = sqrt(boosted.map { $0 * $0 }.reduce(0, +) / Float(boosted.count))
        XCTAssertGreaterThan(rmsBoost, rmsFlat * 2.0)
    }

    func testStudioDspSingVocalCutAttenuatesCentered1kHz() {
        let dsp = SitaraStudioDspBridge()
        let sr: UInt32 = 48_000
        let frameCount = 2_048
        var samples = [Float](repeating: 0, count: frameCount * 2)
        for i in 0..<frameCount {
            let s = 0.5 * sin(2.0 * .pi * 1_000.0 * Float(i) / Float(sr))
            samples[i * 2] = s
            samples[i * 2 + 1] = s
        }

        dsp.processInterleavedF32(
            &samples,
            sampleRate: sr,
            bandsDb: [Float](repeating: 0, count: 10),
            preampDb: 0,
            spatialWidth: 0,
            bassWarmth: 0,
            vocalCut: 1.0,
            crossfeedStrength: 0.5,
            eqEnabled: false
        )

        let tail = Array(samples.suffix(1_024))
        let tailRms = sqrt(tail.map { $0 * $0 }.reduce(0, +) / Float(tail.count))
        XCTAssertLessThan(tailRms, 0.12)
        XCTAssertTrue(samples.allSatisfy { $0.isFinite && abs($0) <= 1.0 })
    }

    func testStudioDspLimiterBoundsPeak() {
        let dsp = SitaraStudioDspBridge()
        let sr: UInt32 = 48_000
        let frameCount = 512
        var samples = [Float](repeating: 0, count: frameCount * 2)
        for i in 0..<frameCount {
            let s = 1.05 * sin(2.0 * .pi * 440.0 * Float(i) / Float(sr))
            samples[i * 2] = s
            samples[i * 2 + 1] = s
        }

        dsp.processInterleavedF32(
            &samples,
            sampleRate: sr,
            bandsDb: [Float](repeating: 0, count: 10),
            preampDb: 0,
            spatialWidth: 0,
            bassWarmth: 0,
            vocalCut: 0,
            crossfeedStrength: 0,
            eqEnabled: false
        )

        let peak = samples.map { abs($0) }.max() ?? 0
        XCTAssertLessThanOrEqual(peak, 0.99)
        XCTAssertGreaterThan(peak, 0.89)
    }

    // MARK: - 2. Rust SitaraDspAnalyzerBridge

    func testDspAnalyzer24BandsMidAndLufs() {
        let analyzer = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
        let sr: UInt32 = 48_000
        let samples = (0..<2_048).map { i in
            0.5 * sin(2.0 * .pi * 440.0 * Float(i) / Float(sr))
        }

        let analyzed = analyzer.feedF32(samples, channels: 1, sampleRate: sr)
        XCTAssertTrue(analyzed)
        let bands = analyzer.bands()
        XCTAssertEqual(bands.count, 24)

        let metrics = analyzer.metrics()
        XCTAssertGreaterThan(metrics.mid, 0.05)
        XCTAssertGreaterThan(metrics.mid, metrics.treble)
        XCTAssertTrue(metrics.lufs.isFinite)
        XCTAssertGreaterThan(metrics.lufs, -20.0)
        XCTAssertTrue(analyzer.truePeakDb().isFinite)
    }

    func testDspAnalyzerCamelotCMajorIs8B() {
        let analyzer = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
        let sr: UInt32 = 48_000
        let total = 24_576
        var chord = [Float](repeating: 0, count: total)
        for i in 0..<total {
            let t = Float(i) / Float(sr)
            chord[i] = 0.3 * sin(2.0 * .pi * 261.63 * t)
                + 0.3 * sin(2.0 * .pi * 329.63 * t)
                + 0.3 * sin(2.0 * .pi * 392.00 * t)
        }

        XCTAssertTrue(analyzer.feedF32(chord, channels: 1, sampleRate: sr))
        XCTAssertEqual(analyzer.camelotKey(), "8B")
    }

    // MARK: - 3. Rust SitaraLibraryIndexBridge

    func testLibraryIndex2000TracksAndFastQueries() {
        var entries: [(title: String, artist: String, album: String)] = [
            ("After Rain on Canal St.", "Canal Quartet", "Late September"),
            ("Barshar Chithi", "Srabon Ensemble", "Padma Tapes"),
        ]
        entries.reserveCapacity(2_000)
        for i in 2..<2_000 {
            entries.append(("Session Track \(i)", "Studio Artist \(i % 40)", "Archive Vol \(i % 12)"))
        }

        let index = SitaraLibraryIndexBridge(entries: entries)
        let rainHits = index.search(query: "After Rain", limit: 5)
        XCTAssertEqual(rainHits.first, 0)

        let barsharHits = index.search(query: "Barshar Chithi", limit: 5)
        XCTAssertEqual(barsharHits.first, 1)
    }

    // MARK: - 4. Rust SitaraCore.transliterate (All 6 Scripts)

    func testTransliterateSixScripts() {
        XCTAssertEqual(
            SitaraCore.transliterate("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি"),
            "amar sonar bangla, ami tomay bhalobasi"
        )
        XCTAssertEqual(SitaraCore.transliterate("तुम ही हो"), "tum hi ho")
        XCTAssertEqual(SitaraCore.transliterate("سِتارہ"), "sitara")
        XCTAssertEqual(SitaraCore.transliterate("ずっと"), "zutto")
        XCTAssertEqual(SitaraCore.transliterate("사랑해"), "saranghae")
        XCTAssertEqual(SitaraCore.transliterate("Привет, мир!"), "Privet, mir!")
        XCTAssertEqual(SitaraCore.transliterate("Hello sunshine 2026!"), "")
    }

    // MARK: - 5. Rust SitaraCore.extractOklchPalette

    func testExtractOklchPaletteDarkAndLightContrast() {
        let w = 128
        let h = 128
        var rgba = [UInt8](repeating: 0, count: w * h * 4)
        for y in 0..<h {
            for x in 0..<w {
                let i = (y * w + x) * 4
                let (r, g, b): (UInt8, UInt8, UInt8) = if x < 64 && y < 64 {
                    (240, 45, 72)
                } else if x >= 64 && y < 64 {
                    (245, 165, 35)
                } else {
                    (110, 65, 220)
                }
                rgba[i] = r
                rgba[i + 1] = g
                rgba[i + 2] = b
                rgba[i + 3] = 255
            }
        }

        for dark in [true, false] {
            let colors = SitaraCore.extractOklchPalette(rgba: rgba, width: w, height: h, dark: dark)
            XCTAssertEqual(colors.count, 8)
            XCTAssertGreaterThanOrEqual(wcagContrast(colors[0], colors[1]), 4.5)
            XCTAssertGreaterThanOrEqual(wcagContrast(colors[0], colors[2]), 4.5)
        }
    }

    // MARK: - 6. Rust SitaraCore.parseLyrics (Enhanced LRC + TTML Duet/Background)

    func testParseEnhancedLrcAndAppleMusicTtml() {
        let lrc = "[offset:500]\n[00:10.00][00:30.50]Chorus line\n[00:15.25]<00:15.25>Star <00:16.00>light\n"
        let lrcLines = SitaraCore.parseLyrics(lrc, trackDurationSec: 60.0)
        XCTAssertEqual(lrcLines.count, 3)
        XCTAssertEqual(lrcLines[0].text, "Chorus line")
        XCTAssertEqual(lrcLines[1].words.count, 2)
        XCTAssertEqual(lrcLines[1].words[0].text, "Star ")
        XCTAssertEqual(lrcLines[1].words[1].text, "light")

        let ttml = """
        <tt><body><div>
            <p begin="00:00:05.000" end="00:00:09.000" ttm:agent="v1">
                <span begin="5.0s" end="6.5s">Hello</span>
                <span begin="6.5s" end="9.0s">world &amp; stars</span>
                <span ttm:role="x-bg">(oh yeah)</span>
            </p>
            <p begin="00:10.00" end="00:13.00" ttm:agent="v2">Reply line</p>
        </div></body></tt>
        """
        let ttmlLines = SitaraCore.parseLyrics(ttml, trackDurationSec: 30.0)
        XCTAssertEqual(ttmlLines.count, 2)
        XCTAssertEqual(ttmlLines[0].text, "Hello world & stars")
        XCTAssertEqual(ttmlLines[0].voice, "lead")
        XCTAssertEqual(ttmlLines[0].backgroundText, "oh yeah")
        XCTAssertEqual(ttmlLines[0].words.count, 2)
        XCTAssertEqual(ttmlLines[1].voice, "opposite")
    }

    // MARK: - 7. SitaraBackupV2 Schema v2 Round-Trip & Rejection

    func testBackupV2RoundTripAndRejections() async throws {
        let store = await MainActor.run { SitaraStore() }
        let exportedData = await MainActor.run { store.exportBackupJsonData() }
        let rawObj = try JSONSerialization.jsonObject(with: exportedData) as? [String: Any]
        XCTAssertEqual(rawObj?["format"] as? String, "sitara-backup")
        XCTAssertEqual(rawObj?["schemaVersion"] as? Int, 2)

        let decoded = try SitaraBackupV2.decode(exportedData)
        XCTAssertEqual(decoded.format, "sitara-backup")
        XCTAssertEqual(decoded.schemaVersion, 2)

        let futureVersionJson = Data(#"{"format":"sitara-backup","schemaVersion":99,"liked":[],"playlists":[],"history":[],"settings":{}}"#.utf8)
        XCTAssertThrowsError(try SitaraBackupV2.decode(futureVersionJson))

        let nonBackupJson = Data(#"{"hello":"world"}"#.utf8)
        XCTAssertThrowsError(try SitaraBackupV2.decode(nonBackupJson))
    }

    // MARK: - 8. S.allKeys 100% English & Bangla Parity

    func testLocalizationEnglishAndBanglaParity() {
        XCTAssertFalse(S.allKeys.isEmpty)
        for key in S.allKeys {
            let en = S.string(key, language: .en).trimmingCharacters(in: .whitespacesAndNewlines)
            let bn = S.string(key, language: .bn).trimmingCharacters(in: .whitespacesAndNewlines)
            XCTAssertFalse(en.isEmpty, "Missing English value for key: \(key)")
            XCTAssertFalse(bn.isEmpty, "Missing Bangla value for key: \(key)")
            XCTAssertNotEqual(en, key, "Key fell back to raw key in English: \(key)")
            XCTAssertNotEqual(bn, key, "Key fell back to raw key in Bangla: \(key)")
        }
    }

    // MARK: - 9. YouTubeMusicClient & LyricsAndSponsorClient Static Parsers

    func testYouTubeMusicClientBrowseAndIosStreamParsing() throws {
        let iosJson = Data(#"""
        {
          "playabilityStatus": { "status": "OK" },
          "streamingData": {
            "adaptiveFormats": [
              {
                "itag": 251,
                "url": "https://rr1---sn-example.googlevideo.com/videoplayback?expire=1900000000&mime=audio/webm",
                "mimeType": "audio/webm; codecs=\"opus\"",
                "bitrate": 160000,
                "averageBitrate": 158000,
                "audioTrack": { "audioIsDefault": true }
              },
              {
                "itag": 140,
                "url": "https://rr1---sn-example.googlevideo.com/videoplayback?expire=1900000000&mime=audio/mp4",
                "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                "bitrate": 128000,
                "audioTrack": { "audioIsDefault": true }
              }
            ]
          }
        }
        """#.utf8)

        let extractedUrl = try YouTubeMusicClient.extractBestAudioStreamUrl(fromPlayerResponse: iosJson)
        XCTAssertTrue(extractedUrl.absoluteString.contains("mime=audio/webm"))

        let browseJson = Data(#"""
        {
          "contents": {
            "singleColumnBrowseResultsRenderer": {
              "tabs": [{
                "tabRenderer": {
                  "content": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "dQw4w9WgXcQ" },
                              "flexColumns": [
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Canal Midnight" }] } } },
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Canal Quartet" }] } } }
                              ]
                            }
                          }]
                        }
                      }]
                    }
                  }
                }
              }]
            }
          }
        }
        """#.utf8)

        let browseTracks = YouTubeMusicClient.parseBrowseSongs(from: browseJson)
        XCTAssertEqual(browseTracks.first?.id, "dQw4w9WgXcQ")
        XCTAssertEqual(browseTracks.first?.title, "Canal Midnight")
        XCTAssertEqual(browseTracks.first?.artist, "Canal Quartet")
    }

    func testLyricsAndSponsorClientSha256PrefixAndParsers() throws {
        let videoId = "dQw4w9WgXcQ"
        let prefix = LyricsAndSponsorClient.sha256Prefix4(videoId)
        let digest = SHA256.hash(data: Data(videoId.utf8))
        let expected = digest.map { String(format: "%02x", $0) }.joined().prefix(4)
        XCTAssertEqual(prefix, String(expected))

        let sponsorJson = Data(#"""
        [
          {
            "videoID": "dQw4w9WgXcQ",
            "segments": [
              { "category": "intro", "actionType": "skip", "segment": [0.0, 11.5] },
              { "category": "sponsor", "actionType": "skip", "segment": [45.0, 62.25] }
            ]
          }
        ]
        """#.utf8)
        let segments = LyricsAndSponsorClient.parseSponsorSegments(videoId: videoId, jsonData: sponsorJson)
        XCTAssertEqual(segments.count, 2)
        XCTAssertEqual(segments[0].startSec, 0.0, accuracy: 0.01)
        XCTAssertEqual(segments[1].endSec, 62.25, accuracy: 0.01)

        let lrclibJson = Data(#"""
        {
          "trackName": "After Rain on Canal St.",
          "artistName": "Canal Quartet",
          "duration": 214,
          "syncedLyrics": "[00:00.00]Wet cobblestones hold the sodium glow\n[00:12.00]A tenor saxophone answers"
        }
        """#.utf8)
        let parsedLyrics = LyricsAndSponsorClient.parseLrclibResponse(lrclibJson, durationSec: 214)
        XCTAssertEqual(parsedLyrics.count, 2)
        XCTAssertEqual(parsedLyrics[0].text, "Wet cobblestones hold the sodium glow")
    }

    // MARK: - WCAG Contrast Helper

    private func wcagContrast(_ a: UInt32, _ b: UInt32) -> Double {
        let l1 = relativeLuminance(a)
        let l2 = relativeLuminance(b)
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }

    private func relativeLuminance(_ argb: UInt32) -> Double {
        func linearize(_ c: UInt32) -> Double {
            let s = Double(c & 0xFF) / 255.0
            return s <= 0.03928 ? s / 12.92 : pow((s + 0.055) / 1.055, 2.4)
        }
        let r = linearize(argb >> 16)
        let g = linearize(argb >> 8)
        let b = linearize(argb)
        return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
}
