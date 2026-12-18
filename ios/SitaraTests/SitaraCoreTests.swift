import CryptoKit
import XCTest
@testable import Sitara

final class SitaraCoreTests: XCTestCase {
    private func sine(_ n: Int, f: Float, sr: UInt32 = 48_000, a: Float = 0.5, st: Bool = true) -> [Float] {
        if !st { return (0..<n).map { a * sin(2 * .pi * f * Float($0) / Float(sr)) } }
        var out = [Float](repeating: 0, count: n * 2); for i in 0..<n { let s = a * sin(2 * .pi * f * Float(i) / Float(sr)); out[i * 2] = s; out[i * 2 + 1] = s }; return out
    }
    private func rms(_ xs: [Float]) -> Float { sqrt(xs.map { $0 * $0 }.reduce(0, +) / Float(xs.count)) }
    private func proc(_ d: SitaraStudioDspBridge, _ xs: inout [Float], b: [Float] = [Float](repeating: 0, count: 10), v: Float = 0, xf: Float = 0, eq: Bool = false) {
        d.processInterleavedF32(&xs, sampleRate: 48_000, bandsDb: b, preampDb: 0, spatialWidth: 0, bassWarmth: 0, vocalCut: v, crossfeedStrength: xf, eqEnabled: eq)
    }
    func testStudioDspPureFlatPassthroughBounded() {
        var s = sine(512, f: 440); proc(SitaraStudioDspBridge(), &s); XCTAssertTrue(s.allSatisfy { $0.isFinite && abs($0) <= 1.0 })
        let peak = s.map { abs($0) }.max() ?? 0; XCTAssertGreaterThan(peak, 0.40); XCTAssertLessThanOrEqual(peak, 0.55)
    }
    func testStudioDspPlus12DbEqBoostIncreasesRms() {
        let base = sine(2_048, f: 1_000, a: 0.15); var flat = base; var boosted = base; var b = [Float](repeating: 0, count: 10); b[5] = 12
        proc(SitaraStudioDspBridge(), &flat, eq: true); proc(SitaraStudioDspBridge(), &boosted, b: b, eq: true); XCTAssertGreaterThan(rms(boosted), rms(flat) * 2)
    }
    func testStudioDspSingVocalCutAttenuatesCentered1kHz() {
        var s = sine(2_048, f: 1_000); proc(SitaraStudioDspBridge(), &s, v: 1.0, xf: 0.5)
        XCTAssertLessThan(rms(Array(s.suffix(1_024))), 0.12); XCTAssertTrue(s.allSatisfy { $0.isFinite && abs($0) <= 1.0 })
    }
    func testStudioDspLimiterBoundsPeak() {
        var s = sine(512, f: 440, a: 1.05); proc(SitaraStudioDspBridge(), &s)
        let peak = s.map { abs($0) }.max() ?? 0; XCTAssertLessThanOrEqual(peak, 0.99); XCTAssertGreaterThan(peak, 0.89)
    }
    func testDspAnalyzer24BandsMidAndLufs() {
        let an = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
        XCTAssertTrue(an.feedF32(sine(2_048, f: 440, st: false), channels: 1, sampleRate: 48_000)); XCTAssertEqual(an.bands().count, 24)
        let m = an.metrics(); XCTAssertGreaterThan(m.mid, 0.05); XCTAssertGreaterThan(m.mid, m.treble); XCTAssertTrue(m.lufs.isFinite); XCTAssertGreaterThan(m.lufs, -20.0); XCTAssertTrue(an.truePeakDb().isFinite)
    }
    func testDspAnalyzerCamelotCMajorIs8B() {
        let an = SitaraDspAnalyzerBridge(fftSize: 1024, bandCount: 24)
        let chord = (0..<24_576).map { i -> Float in let t = Float(i) / 48_000; return 0.3 * sin(2 * .pi * 261.63 * t) + 0.3 * sin(2 * .pi * 329.63 * t) + 0.3 * sin(2 * .pi * 392 * t) }
        XCTAssertTrue(an.feedF32(chord, channels: 1, sampleRate: 48_000)); XCTAssertEqual(an.camelotKey(), "8B")
    }
    func testLibraryIndex2000TracksAndFastQueries() {
        var e: [(title: String, artist: String, album: String)] = [("After Rain on Canal St.", "Canal Quartet", "Late September"), ("Barshar Chithi", "Srabon Ensemble", "Padma Tapes")]; e.reserveCapacity(2_000)
        for i in 2..<2_000 { e.append(("Session Track \(i)", "Studio Artist \(i % 40)", "Archive Vol \(i % 12)")) }
        let idx = SitaraLibraryIndexBridge(entries: e); XCTAssertEqual(idx.search(query: "After Rain", limit: 5).first, 0); XCTAssertEqual(idx.search(query: "Barshar Chithi", limit: 5).first, 1)
    }
    func testTransliterateSixScripts() {
        XCTAssertEqual(SitaraCore.transliterate("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি"), "amar sonar bangla, ami tomay bhalobasi"); XCTAssertEqual(SitaraCore.transliterate("तुम ही हो"), "tum hi ho")
        XCTAssertEqual(SitaraCore.transliterate("سِتارہ"), "sitara"); XCTAssertEqual(SitaraCore.transliterate("ずっと"), "zutto"); XCTAssertEqual(SitaraCore.transliterate("사랑해"), "saranghae")
        XCTAssertEqual(SitaraCore.transliterate("Привет, мир!"), "Privet, mir!"); XCTAssertEqual(SitaraCore.transliterate("Hello sunshine 2026!"), "")
    }
    func testExtractOklchPaletteDarkAndLightContrast() {
        let w = 128; let h = 128; var rgba = [UInt8](repeating: 255, count: w * h * 4)
        for y in 0..<h { for x in 0..<w { let i = (y * w + x) * 4; let (r, g, b): (UInt8, UInt8, UInt8) = x < 64 && y < 64 ? (240, 45, 72) : (x >= 64 && y < 64 ? (245, 165, 35) : (110, 65, 220)); rgba[i] = r; rgba[i + 1] = g; rgba[i + 2] = b } }
        for dark in [true, false] {
            let cs = SitaraCore.extractOklchPalette(rgba: rgba, width: w, height: h, dark: dark)
            XCTAssertEqual(cs.count, 8); XCTAssertGreaterThanOrEqual(wcag(cs[0], cs[1]), 4.5); XCTAssertGreaterThanOrEqual(wcag(cs[0], cs[2]), 4.5)
        }
    }
    func testParseEnhancedLrcAndAppleMusicTtml() {
        let lrc = SitaraCore.parseLyrics("[offset:500]\n[00:10.00][00:30.50]Chorus line\n[00:15.25]<00:15.25>Star <00:16.00>light\n", trackDurationSec: 60)
        XCTAssertEqual(lrc.count, 3); XCTAssertEqual(lrc[0].text, "Chorus line"); XCTAssertEqual(lrc[1].words.count, 2); XCTAssertEqual(lrc[1].words[0].text, "Star "); XCTAssertEqual(lrc[1].words[1].text, "light")
        let ttml = SitaraCore.parseLyrics("<tt><body><div><p begin=\"00:00:05.000\" end=\"00:00:09.000\" ttm:agent=\"v1\"><span begin=\"5.0s\" end=\"6.5s\">Hello</span><span begin=\"6.5s\" end=\"9.0s\">world &amp; stars</span><span ttm:role=\"x-bg\">(oh yeah)</span></p><p begin=\"00:10.00\" end=\"00:13.00\" ttm:agent=\"v2\">Reply line</p></div></body></tt>", trackDurationSec: 30)
        XCTAssertEqual(ttml.count, 2); XCTAssertEqual(ttml[0].text, "Hello world & stars"); XCTAssertEqual(ttml[0].voice, "lead"); XCTAssertEqual(ttml[0].backgroundText, "oh yeah"); XCTAssertEqual(ttml[0].words.count, 2); XCTAssertEqual(ttml[1].voice, "opposite")
    }
    func testBackupV2RoundTripAndRejections() async throws {
        let data = await MainActor.run { SitaraStore().exportBackupJsonData() }
        let raw = try JSONSerialization.jsonObject(with: data) as? [String: Any]; XCTAssertEqual(raw?["format"] as? String, "sitara-backup"); XCTAssertEqual(raw?["schemaVersion"] as? Int, 2)
        let dec = try SitaraBackupV2.decode(data); XCTAssertEqual(dec.format, "sitara-backup"); XCTAssertEqual(dec.schemaVersion, 2)
        XCTAssertThrowsError(try SitaraBackupV2.decode(Data(#"{"format":"sitara-backup","schemaVersion":99,"liked":[],"playlists":[],"history":[],"settings":{}}"#.utf8)))
        XCTAssertThrowsError(try SitaraBackupV2.decode(Data(#"{"hello":"world"}"#.utf8)))
    }
    func testLocalizationEnglishAndBanglaParity() {
        XCTAssertFalse(S.allKeys.isEmpty)
        for k in S.allKeys {
            let en = S.string(k, language: .en).trimmingCharacters(in: .whitespacesAndNewlines); let bn = S.string(k, language: .bn).trimmingCharacters(in: .whitespacesAndNewlines)
            XCTAssertFalse(en.isEmpty, "Missing en: \(k)"); XCTAssertFalse(bn.isEmpty, "Missing bn: \(k)"); XCTAssertNotEqual(en, k); XCTAssertNotEqual(bn, k)
        }
    }
    func testYouTubeMusicClientBrowseAndIosStreamParsing() throws {
        let ios = Data(#"{"playabilityStatus":{"status":"OK"},"streamingData":{"adaptiveFormats":[{"itag":251,"url":"https://rr1---sn-example.googlevideo.com/videoplayback?expire=1900000000&mime=audio/webm","mimeType":"audio/webm; codecs=\"opus\"","bitrate":160000,"averageBitrate":158000,"audioTrack":{"audioIsDefault":true}},{"itag":140,"url":"https://rr1---sn-example.googlevideo.com/videoplayback?expire=1900000000&mime=audio/mp4","mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,"audioTrack":{"audioIsDefault":true}}]}}"#.utf8)
        XCTAssertTrue(try YouTubeMusicClient.extractBestAudioStreamUrl(fromPlayerResponse: ios).absoluteString.contains("mime=audio/webm"))
        let br = Data(#"{"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[{"musicShelfRenderer":{"contents":[{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"dQw4w9WgXcQ"},"flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Canal Midnight"}]}}},{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"Canal Quartet"}]}}}]}}]}}]}}}}]}}}"#.utf8)
        let ts = YouTubeMusicClient.parseBrowseSongs(from: br); XCTAssertEqual(ts.first?.id, "dQw4w9WgXcQ"); XCTAssertEqual(ts.first?.title, "Canal Midnight"); XCTAssertEqual(ts.first?.artist, "Canal Quartet")
    }
    func testLyricsAndSponsorClientSha256PrefixAndParsers() throws {
        let vid = "dQw4w9WgXcQ"; let exp = SHA256.hash(data: Data(vid.utf8)).map { String(format: "%02x", $0) }.joined().prefix(4)
        XCTAssertEqual(LyricsAndSponsorClient.sha256Prefix4(vid), String(exp))
        let segs = LyricsAndSponsorClient.parseSponsorSegments(videoId: vid, jsonData: Data(#"[{"videoID":"dQw4w9WgXcQ","segments":[{"category":"intro","actionType":"skip","segment":[0.0,11.5]},{"category":"sponsor","actionType":"skip","segment":[45.0,62.25]}]}]"#.utf8))
        XCTAssertEqual(segs.count, 2); XCTAssertEqual(segs[0].startSec, 0, accuracy: 0.01); XCTAssertEqual(segs[1].endSec, 62.25, accuracy: 0.01)
        let lyr = LyricsAndSponsorClient.parseLrclibResponse(Data(#"{"trackName":"After Rain on Canal St.","artistName":"Canal Quartet","duration":214,"syncedLyrics":"[00:00.00]Wet cobblestones hold the sodium glow\n[00:12.00]A tenor saxophone answers"}"#.utf8), durationSec: 214)
        XCTAssertEqual(lyr.count, 2); XCTAssertEqual(lyr[0].text, "Wet cobblestones hold the sodium glow")
    }
    private func wcag(_ a: UInt32, _ b: UInt32) -> Double { let l1 = lum(a); let l2 = lum(b); return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05) }
    private func lum(_ argb: UInt32) -> Double { func l(_ c: UInt32) -> Double { let s = Double(c & 0xFF) / 255.0; return s <= 0.03928 ? s / 12.92 : pow((s + 0.055) / 1.055, 2.4) }; return 0.2126 * l(argb >> 16) + 0.7152 * l(argb >> 8) + 0.0722 * l(argb) }
}
