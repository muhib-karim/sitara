import Foundation
import SitaraCoreFFI

/// Swift bindings for the native Rust `sitara-core` C-ABI static library (`SitaraCoreFFI`).
enum SitaraCore {
    private struct RawWord: Decodable { let t: String; let s, e: Int64 }
    private struct RawLine: Decodable { let s, e: Int64; let t, v: String; let bg: String?; let w: [RawWord] }

    /// Extracts 8 ARGB UInt32 colors `[accent, onAccent, backdropTop, backdropBottom, mesh0..3]` via Rust OKLCH.
    static func extractOklchPalette(rgba: [UInt8], width: Int, height: Int, dark: Bool) -> [UInt32] {
        var out = [UInt32](repeating: 0, count: 8)
        guard width > 0, height > 0 else { return out }
        out.withUnsafeMutableBufferPointer { dst in
            if rgba.isEmpty { _ = sitara_extract_oklch_palette(nil, 0, width, height, dark ? 1 : 0, dst.baseAddress) }
            else { rgba.withUnsafeBufferPointer { _ = sitara_extract_oklch_palette($0.baseAddress, $0.count, width, height, dark ? 1 : 0, dst.baseAddress) } }
        }
        return out
    }

    /// Offline 6-script transliterator (Bangla, Devanagari, Urdu/Perso-Arabic, Kana, Hangul, Cyrillic).
    static func transliterate(_ text: String) -> String {
        guard !text.isEmpty else { return "" }
        let utf8 = Array(text.utf8); var cap = max(256, utf8.count * 6 + 32)
        while cap <= 1_048_576 {
            var out = [UInt8](repeating: 0, count: cap)
            let written = utf8.withUnsafeBufferPointer { src in
                out.withUnsafeMutableBufferPointer { sitara_transliterate_utf8(src.baseAddress, src.count, $0.baseAddress, $0.count) }
            }
            if written == 0 { return "" }
            if written < cap || cap >= 1_048_576 { return String(decoding: out[..<min(written, out.count)], as: UTF8.self) }
            cap *= 2
        }
        return ""
    }

    /// O(log N) binary search over sorted lyric start timestamps in milliseconds. Returns -1 before first line.
    static func activeLyricLine(startsMs: [Int64], positionMs: Int64) -> Int {
        startsMs.isEmpty ? -1 : startsMs.withUnsafeBufferPointer { Int(sitara_lyrics_active_line($0.baseAddress, $0.count, positionMs)) }
    }

    /// Parses LRC, enhanced word-timed LRC, or Apple Music TTML using the Rust zero-dependency parser.
    static func parseLyrics(_ raw: String, trackDurationSec: Double, isTtml: Bool? = nil) -> [LyricLine] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        let ttml = isTtml ?? ["<tt", "<p ", "<p>"].contains { trimmed.range(of: $0, options: .caseInsensitive) != nil }
        let durMs = trackDurationSec > 0 ? Int64((trackDurationSec * 1000.0).rounded()) : 0
        let utf8 = Array(raw.utf8)
        guard let cPtr = utf8.withUnsafeBufferPointer({ sitara_parse_lyrics_json($0.baseAddress, $0.count, durMs, ttml ? 1 : 0) }) else { return [] }
        defer { sitara_free_cstring(cPtr) }
        guard let data = String(cString: cPtr).data(using: .utf8),
              let decoded = try? JSONDecoder().decode([RawLine].self, from: data) else { return [] }
        return decoded.enumerated().map { idx, l in
            LyricLine(id: "\(idx)-\(l.s)", startMs: l.s, endMs: l.e, text: l.t, rom: "", voice: l.v,
                      backgroundText: l.bg, words: l.w.map { LyricWord(text: $0.t, startMs: $0.s, endMs: $0.e) })
        }
    }

    /// Computes Unicode-safe fuzzy match score between query and track metadata.
    static func searchScore(query: String, title: String, artist: String, album: String) -> Float {
        let q = Array(query.utf8), t = Array(title.utf8), a = Array(artist.utf8), al = Array(album.utf8)
        return q.withUnsafeBufferPointer { qp in t.withUnsafeBufferPointer { tp in
            a.withUnsafeBufferPointer { ap in al.withUnsafeBufferPointer { alp in
                sitara_search_score_utf8(qp.baseAddress, qp.count, tp.baseAddress, tp.count,
                                         ap.baseAddress, ap.count, alp.baseAddress, alp.count)
            } }
        } }
    }
}

/// Stateful Rust Studio DSP chain: 10-band EQ + Preamp + Spatial + Bass Warmth + Sing Vocal-Cut + BS2B Crossfeed + Limiter.
final class SitaraStudioDspBridge: @unchecked Sendable {
    private let handle: OpaquePointer?
    init() { handle = sitara_studio_dsp_new() }
    deinit { if let handle { sitara_studio_dsp_free(handle) } }
    func reset() { if let handle { sitara_studio_dsp_reset(handle) } }

    func process(
        interleavedStereo: UnsafeMutablePointer<Float>, sampleCount: Int, sampleRate: UInt32,
        bandsDb: [Float], preampDb: Float = 0, spatialWidth: Float = 0, bassWarmth: Float = 0,
        vocalCut: Float = 0, crossfeedStrength: Float = 0, eqEnabled: Bool = true
    ) {
        guard let handle, sampleCount >= 2, sampleRate >= 8_000 else { return }
        let eq: Int32 = eqEnabled ? 1 : 0
        if bandsDb.isEmpty {
            sitara_studio_dsp_process_f32(handle, interleavedStereo, sampleCount, sampleRate, nil, 0,
                                          preampDb, spatialWidth, bassWarmth, vocalCut, crossfeedStrength, eq)
        } else {
            bandsDb.withUnsafeBufferPointer {
                sitara_studio_dsp_process_f32(handle, interleavedStereo, sampleCount, sampleRate, $0.baseAddress, $0.count,
                                              preampDb, spatialWidth, bassWarmth, vocalCut, crossfeedStrength, eq)
            }
        }
    }

    func processInterleavedF32(
        _ samples: inout [Float], sampleRate: UInt32, bandsDb: [Float], preampDb: Float = 0,
        spatialWidth: Float = 0, bassWarmth: Float = 0, vocalCut: Float = 0,
        crossfeedStrength: Float = 0, eqEnabled: Bool = true
    ) {
        let count = samples.count
        guard count >= 2 else { return }
        samples.withUnsafeMutableBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return }
            process(interleavedStereo: ptr, sampleCount: count, sampleRate: sampleRate, bandsDb: bandsDb,
                    preampDb: preampDb, spatialWidth: spatialWidth, bassWarmth: bassWarmth,
                    vocalCut: vocalCut, crossfeedStrength: crossfeedStrength, eqEnabled: eqEnabled)
        }
    }
}

/// Real-time Rust FFT spectrum, gated LUFS, 4x true-peak, BPM, and Camelot Wheel key analyzer.
final class SitaraDspAnalyzerBridge: @unchecked Sendable {
    private let handle: OpaquePointer?
    let bandCount: Int

    init(fftSize: Int = 256, bandCount: Int = 24) {
        self.bandCount = max(1, min(128, bandCount))
        self.handle = sitara_dsp_new(max(64, fftSize), self.bandCount)
    }
    deinit { if let handle { sitara_dsp_free(handle) } }
    func reset() { if let handle { sitara_dsp_reset(handle) } }

    @discardableResult
    func feedF32(_ samples: [Float], channels: UInt32, sampleRate: UInt32) -> Bool {
        !samples.isEmpty && samples.withUnsafeBufferPointer {
            $0.baseAddress.map { feed(interleavedFloatSamples: $0, count: samples.count, channels: channels, sampleRate: sampleRate) } ?? false
        }
    }

    @discardableResult
    func feed(interleavedFloatSamples: UnsafePointer<Float>, count: Int, channels: UInt32, sampleRate: UInt32) -> Bool {
        guard let handle, count > 0, channels > 0, sampleRate > 0 else { return false }
        return sitara_dsp_feed_f32(handle, interleavedFloatSamples, count, channels, sampleRate) != 0
    }

    @discardableResult
    func copyBands(into dst: UnsafeMutablePointer<Float>, capacity: Int) -> Int {
        guard let handle, capacity > 0 else { return 0 }
        return sitara_dsp_copy_bands(handle, dst, capacity)
    }

    func bands() -> [Float] {
        var out = [Float](repeating: 0, count: bandCount)
        let written = out.withUnsafeMutableBufferPointer { $0.baseAddress.map { copyBands(into: $0, capacity: bandCount) } ?? 0 }
        for i in written..<bandCount { out[i] = 0 }
        return out
    }

    func metrics() -> (bass: Float, mid: Float, treble: Float, rms: Float, lufs: Float, beatEnergy: Float) {
        guard let handle else { return (0, 0, 0, 0, -70, 0) }
        let m = sitara_dsp_metrics(handle)
        return (m.bass, m.mid, m.treble, m.rms, m.lufs, m.beat_energy)
    }

    func truePeakDb() -> Float { handle.map { sitara_dsp_true_peak_db($0) } ?? -96.0 }
    func bpm() -> Float { handle.map { sitara_dsp_bpm($0) } ?? 0.0 }

    @discardableResult
    func copyCamelotKey(into dst: UnsafeMutablePointer<UInt8>, capacity: Int) -> Int {
        guard let handle, capacity > 0 else { return 0 }
        return sitara_dsp_camelot_key(handle, dst, capacity)
    }

    func camelotKey() -> String {
        var buf = [UInt8](repeating: 0, count: 16)
        let len = buf.withUnsafeMutableBufferPointer { $0.baseAddress.map { copyCamelotKey(into: $0, capacity: 16) } ?? 0 }
        return len > 0 ? String(decoding: buf[..<min(len, 16)], as: UTF8.self) : ""
    }
}

/// Native Rust 3-gram inverted index + 64-bit ASCII bitmask library search bridge.
final class SitaraLibraryIndexBridge: @unchecked Sendable {
    private let handle: OpaquePointer?

    init(entries: [(title: String, artist: String, album: String)]) {
        if entries.isEmpty { handle = sitara_library_index_new_packed(nil, 0); return }
        let clean: (String) -> String = { $0.replacingOccurrences(of: "\u{1E}", with: " ").replacingOccurrences(of: "\u{1F}", with: " ") }
        let packed = entries.map { "\(clean($0.title))\u{1F}\(clean($0.artist))\u{1F}\(clean($0.album))" }.joined(separator: "\u{1E}")
        let utf8 = Array(packed.utf8)
        handle = utf8.withUnsafeBufferPointer { sitara_library_index_new_packed($0.baseAddress, $0.count) }
    }

    convenience init(tracks: [SitaraTrack]) { self.init(entries: tracks.map { ($0.title, $0.artist, $0.album) }) }
    deinit { if let handle { sitara_library_index_free(handle) } }
    var count: Int { handle.map { Int(sitara_library_index_len($0)) } ?? 0 }

    func search(query: String, limit: Int = 50) -> [Int] { searchScored(query: query, limit: limit).map(\.index) }

    func searchScored(query: String, limit: Int = 50) -> [(index: Int, score: Float)] {
        guard let handle, limit > 0 else { return [] }
        let total = count
        guard total > 0 else { return [] }
        let cap = min(limit, total)
        var indices = [UInt32](repeating: 0, count: cap), scores = [Float](repeating: 0, count: cap)
        let qBytes = Array(query.utf8)
        let hits = qBytes.withUnsafeBufferPointer { qb in
            indices.withUnsafeMutableBufferPointer { ib in
                scores.withUnsafeMutableBufferPointer { sb in
                    sitara_library_index_query(handle, qb.baseAddress, qb.count, limit, ib.baseAddress, sb.baseAddress, cap)
                }
            }
        }
        guard hits > 0 else { return [] }
        return (0..<min(hits, cap)).map { (index: Int(indices[$0]), score: scores[$0]) }
    }
}
