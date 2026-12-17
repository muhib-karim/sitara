import Foundation
import SitaraCoreFFI

/// Swift bindings for the native Rust `sitara-core` C-ABI static library (`SitaraCoreFFI`).
enum SitaraCore {
    private struct RawLyricWord: Decodable {
        let t: String
        let s: Int64
        let e: Int64
    }

    private struct RawLyricLine: Decodable {
        let s: Int64
        let e: Int64
        let t: String
        let v: String
        let bg: String?
        let w: [RawLyricWord]
    }

    /// Extracts 8 ARGB UInt32 colors `[accent, onAccent, backdropTop, backdropBottom, mesh0..3]`
    /// with WCAG 2.1 contrast enforcement via Rust OKLCH extraction.
    static func extractOklchPalette(rgba: [UInt8], width: Int, height: Int, dark: Bool) -> [UInt32] {
        var out = [UInt32](repeating: 0, count: 8)
        guard width > 0, height > 0 else { return out }
        out.withUnsafeMutableBufferPointer { dst in
            if rgba.isEmpty {
                _ = sitara_extract_oklch_palette(nil, 0, width, height, dark ? 1 : 0, dst.baseAddress)
            } else {
                rgba.withUnsafeBufferPointer { src in
                    _ = sitara_extract_oklch_palette(
                        src.baseAddress,
                        src.count,
                        width,
                        height,
                        dark ? 1 : 0,
                        dst.baseAddress
                    )
                }
            }
        }
        return out
    }

    /// Offline 6-script transliterator (Bangla, Devanagari, Urdu/Perso-Arabic, Japanese Kana, Korean Hangul, Cyrillic).
    /// Returns an empty string when input contains no transliterable non-Latin script.
    static func transliterate(_ text: String) -> String {
        guard !text.isEmpty else { return "" }
        let utf8 = Array(text.utf8)
        var cap = max(256, utf8.count * 6 + 32)
        while cap <= 1_048_576 {
            var out = [UInt8](repeating: 0, count: cap)
            let written = utf8.withUnsafeBufferPointer { src in
                out.withUnsafeMutableBufferPointer { dst in
                    sitara_transliterate_utf8(src.baseAddress, src.count, dst.baseAddress, dst.count)
                }
            }
            if written == 0 {
                return ""
            }
            if written < cap || cap >= 1_048_576 {
                return String(decoding: out[..<min(written, out.count)], as: UTF8.self)
            }
            cap *= 2
        }
        return ""
    }

    /// O(log N) binary search over sorted lyric start timestamps in milliseconds. Returns -1 before first line.
    static func activeLyricLine(startsMs: [Int64], positionMs: Int64) -> Int {
        guard !startsMs.isEmpty else { return -1 }
        return startsMs.withUnsafeBufferPointer { buf in
            Int(sitara_lyrics_active_line(buf.baseAddress, buf.count, positionMs))
        }
    }

    /// Parses LRC, enhanced word-timed LRC, or Apple Music TTML using the Rust zero-dependency parser.
    static func parseLyrics(_ raw: String, trackDurationSec: Double, isTtml: Bool? = nil) -> [LyricLine] {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return [] }
        let detectedTtml = isTtml ?? (
            trimmed.range(of: "<tt", options: .caseInsensitive) != nil
            || trimmed.range(of: "<p ", options: .caseInsensitive) != nil
            || trimmed.range(of: "<p>", options: .caseInsensitive) != nil
        )
        let durationMs: Int64 = trackDurationSec > 0 ? Int64((trackDurationSec * 1000.0).rounded()) : 0
        let utf8 = Array(raw.utf8)
        guard let cPtr = utf8.withUnsafeBufferPointer({ buf in
            sitara_parse_lyrics_json(buf.baseAddress, buf.count, durationMs, detectedTtml ? 1 : 0)
        }) else {
            return []
        }
        defer { sitara_free_cstring(cPtr) }

        let jsonStr = String(cString: cPtr)
        guard let data = jsonStr.data(using: .utf8),
              let decoded = try? JSONDecoder().decode([RawLyricLine].self, from: data) else {
            return []
        }

        return decoded.enumerated().map { idx, line in
            LyricLine(
                id: "\(idx)-\(line.s)",
                startMs: line.s,
                endMs: line.e,
                text: line.t,
                rom: "",
                voice: line.v,
                backgroundText: line.bg,
                words: line.w.map { LyricWord(text: $0.t, startMs: $0.s, endMs: $0.e) }
            )
        }
    }

    /// Computes Unicode-safe fuzzy match score between query and track metadata.
    static func searchScore(query: String, title: String, artist: String, album: String) -> Float {
        let q = Array(query.utf8)
        let t = Array(title.utf8)
        let a = Array(artist.utf8)
        let al = Array(album.utf8)
        return q.withUnsafeBufferPointer { qp in
            t.withUnsafeBufferPointer { tp in
                a.withUnsafeBufferPointer { ap in
                    al.withUnsafeBufferPointer { alp in
                        sitara_search_score_utf8(
                            qp.baseAddress, qp.count,
                            tp.baseAddress, tp.count,
                            ap.baseAddress, ap.count,
                            alp.baseAddress, alp.count
                        )
                    }
                }
            }
        }
    }
}

/// Stateful Rust Studio DSP chain: 10-band EQ + Preamp + Spatial + Bass Warmth + Sing Vocal-Cut + BS2B Crossfeed + Limiter.
final class SitaraStudioDspBridge: @unchecked Sendable {
    private let handle: OpaquePointer?

    init() {
        self.handle = sitara_studio_dsp_new()
    }

    deinit {
        if let handle {
            sitara_studio_dsp_free(handle)
        }
    }

    func reset() {
        guard let handle else { return }
        sitara_studio_dsp_reset(handle)
    }

    /// Processes interleaved stereo Float32 samples in place via a raw pointer (audio render thread safe).
    func process(
        interleavedStereo: UnsafeMutablePointer<Float>,
        sampleCount: Int,
        sampleRate: UInt32,
        bandsDb: [Float],
        preampDb: Float = 0,
        spatialWidth: Float = 0,
        bassWarmth: Float = 0,
        vocalCut: Float = 0,
        crossfeedStrength: Float = 0,
        eqEnabled: Bool = true
    ) {
        guard let handle, sampleCount >= 2, sampleRate >= 8_000 else { return }
        if bandsDb.isEmpty {
            sitara_studio_dsp_process_f32(
                handle,
                interleavedStereo,
                sampleCount,
                sampleRate,
                nil,
                0,
                preampDb,
                spatialWidth,
                bassWarmth,
                vocalCut,
                crossfeedStrength,
                eqEnabled ? 1 : 0
            )
        } else {
            bandsDb.withUnsafeBufferPointer { bandsBuf in
                sitara_studio_dsp_process_f32(
                    handle,
                    interleavedStereo,
                    sampleCount,
                    sampleRate,
                    bandsBuf.baseAddress,
                    bandsBuf.count,
                    preampDb,
                    spatialWidth,
                    bassWarmth,
                    vocalCut,
                    crossfeedStrength,
                    eqEnabled ? 1 : 0
                )
            }
        }
    }

    /// Processes an interleaved stereo Float32 array in place.
    func processInterleavedF32(
        _ samples: inout [Float],
        sampleRate: UInt32,
        bandsDb: [Float],
        preampDb: Float = 0,
        spatialWidth: Float = 0,
        bassWarmth: Float = 0,
        vocalCut: Float = 0,
        crossfeedStrength: Float = 0,
        eqEnabled: Bool = true
    ) {
        let count = samples.count
        guard count >= 2 else { return }
        samples.withUnsafeMutableBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return }
            process(
                interleavedStereo: ptr,
                sampleCount: count,
                sampleRate: sampleRate,
                bandsDb: bandsDb,
                preampDb: preampDb,
                spatialWidth: spatialWidth,
                bassWarmth: bassWarmth,
                vocalCut: vocalCut,
                crossfeedStrength: crossfeedStrength,
                eqEnabled: eqEnabled
            )
        }
    }
}

/// Real-time Rust FFT spectrum, gated LUFS, 4x true-peak, BPM, and Camelot Wheel key analyzer.
final class SitaraDspAnalyzerBridge: @unchecked Sendable {
    private let handle: OpaquePointer?
    let bandCount: Int

    init(fftSize: Int = 256, bandCount: Int = 24) {
        let clampedBands = max(1, min(128, bandCount))
        let clampedFft = max(64, fftSize)
        self.bandCount = clampedBands
        self.handle = sitara_dsp_new(clampedFft, clampedBands)
    }

    deinit {
        if let handle {
            sitara_dsp_free(handle)
        }
    }

    func reset() {
        guard let handle else { return }
        sitara_dsp_reset(handle)
    }

    @discardableResult
    func feedF32(_ samples: [Float], channels: UInt32, sampleRate: UInt32) -> Bool {
        guard !samples.isEmpty else { return false }
        return samples.withUnsafeBufferPointer { buf in
            guard let ptr = buf.baseAddress else { return false }
            return feed(interleavedFloatSamples: ptr, count: buf.count, channels: channels, sampleRate: sampleRate)
        }
    }

    @discardableResult
    func feed(
        interleavedFloatSamples: UnsafePointer<Float>,
        count: Int,
        channels: UInt32,
        sampleRate: UInt32
    ) -> Bool {
        guard let handle, count > 0, channels > 0, sampleRate > 0 else { return false }
        return sitara_dsp_feed_f32(handle, interleavedFloatSamples, count, channels, sampleRate) != 0
    }

    func bands() -> [Float] {
        guard let handle else { return [Float](repeating: 0, count: bandCount) }
        var out = [Float](repeating: 0, count: bandCount)
        let written = out.withUnsafeMutableBufferPointer { buf in
            sitara_dsp_copy_bands(handle, buf.baseAddress, buf.count)
        }
        if written == bandCount {
            return out
        }
        if written == 0 {
            return [Float](repeating: 0, count: bandCount)
        }
        return Array(out.prefix(written)) + [Float](repeating: 0, count: max(0, bandCount - written))
    }

    func metrics() -> (bass: Float, mid: Float, treble: Float, rms: Float, lufs: Float, beatEnergy: Float) {
        guard let handle else {
            return (bass: 0, mid: 0, treble: 0, rms: 0, lufs: -70, beatEnergy: 0)
        }
        let m = sitara_dsp_metrics(handle)
        return (
            bass: m.bass,
            mid: m.mid,
            treble: m.treble,
            rms: m.rms,
            lufs: m.lufs,
            beatEnergy: m.beat_energy
        )
    }

    func truePeakDb() -> Float {
        guard let handle else { return -96.0 }
        return sitara_dsp_true_peak_db(handle)
    }

    func bpm() -> Float {
        guard let handle else { return 0.0 }
        return sitara_dsp_bpm(handle)
    }

    func camelotKey() -> String {
        guard let handle else { return "" }
        var buf = [UInt8](repeating: 0, count: 16)
        let len = buf.withUnsafeMutableBufferPointer { dst in
            sitara_dsp_camelot_key(handle, dst.baseAddress, dst.count)
        }
        guard len > 0 else { return "" }
        return String(decoding: buf[..<min(len, buf.count)], as: UTF8.self)
    }
}

/// Native Rust 3-gram inverted index + 64-bit ASCII bitmask library search bridge.
final class SitaraLibraryIndexBridge: @unchecked Sendable {
    private let handle: OpaquePointer?

    init(entries: [(title: String, artist: String, album: String)]) {
        if entries.isEmpty {
            self.handle = sitara_library_index_new_packed(nil, 0)
            return
        }
        let packed = entries.map { entry in
            let cleanTitle = entry.title.replacingOccurrences(of: "\u{1E}", with: " ").replacingOccurrences(of: "\u{1F}", with: " ")
            let cleanArtist = entry.artist.replacingOccurrences(of: "\u{1E}", with: " ").replacingOccurrences(of: "\u{1F}", with: " ")
            let cleanAlbum = entry.album.replacingOccurrences(of: "\u{1E}", with: " ").replacingOccurrences(of: "\u{1F}", with: " ")
            return "\(cleanTitle)\u{1F}\(cleanArtist)\u{1F}\(cleanAlbum)"
        }.joined(separator: "\u{1E}")

        let utf8 = Array(packed.utf8)
        self.handle = utf8.withUnsafeBufferPointer { buf in
            sitara_library_index_new_packed(buf.baseAddress, buf.count)
        }
    }

    convenience init(tracks: [SitaraTrack]) {
        self.init(entries: tracks.map { ($0.title, $0.artist, $0.album) })
    }

    deinit {
        if let handle {
            sitara_library_index_free(handle)
        }
    }

    var count: Int {
        guard let handle else { return 0 }
        return Int(sitara_library_index_len(handle))
    }

    func search(query: String, limit: Int = 50) -> [Int] {
        searchScored(query: query, limit: limit).map(\.index)
    }

    func searchScored(query: String, limit: Int = 50) -> [(index: Int, score: Float)] {
        guard let handle, limit > 0 else { return [] }
        let total = count
        guard total > 0 else { return [] }
        let cap = min(limit, total)
        var indices = [UInt32](repeating: 0, count: cap)
        var scores = [Float](repeating: 0, count: cap)
        let qBytes = Array(query.utf8)

        let hitCount = qBytes.withUnsafeBufferPointer { qBuf in
            indices.withUnsafeMutableBufferPointer { idxBuf in
                scores.withUnsafeMutableBufferPointer { scoreBuf in
                    sitara_library_index_query(
                        handle,
                        qBuf.baseAddress,
                        qBuf.count,
                        limit,
                        idxBuf.baseAddress,
                        scoreBuf.baseAddress,
                        cap
                    )
                }
            }
        }

        guard hitCount > 0 else { return [] }
        return (0..<min(hitCount, cap)).map { i in
            (index: Int(indices[i]), score: scores[i])
        }
    }
}
