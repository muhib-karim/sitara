use std::ffi::{c_char, CString};
use std::fmt::Write as _;
use std::ptr;
use std::slice;
use std::str;

use crate::dsp::{StreamingDsp, StudioDspChain, VocalCrossfeedProcessor, STUDIO_EQ_BAND_COUNT};
use crate::lyrics::{find_active_line_index, parse_lrc, parse_ttml, LyricLine};
use crate::palette::extract_oklch_palette;
use crate::search::{normalize_fold, score_track, LibraryIndex};
use crate::translit::transliterate_text;

#[repr(C)]
pub struct SitaraDspHandle {
    inner: StreamingDsp,
}

#[repr(C)]
pub struct SitaraVocalCrossfeedHandle {
    inner: VocalCrossfeedProcessor,
}

#[repr(C)]
#[derive(Clone, Copy, Debug, Default)]
pub struct SitaraSpectrumMetrics {
    pub bass: f32,
    pub mid: f32,
    pub treble: f32,
    pub rms: f32,
    pub lufs: f32,
    pub beat_energy: f32,
}

#[no_mangle]
pub extern "C" fn sitara_dsp_new(fft_size: usize, band_count: usize) -> *mut SitaraDspHandle {
    let boxed = Box::new(SitaraDspHandle {
        inner: StreamingDsp::new(fft_size, band_count),
    });
    Box::into_raw(boxed)
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_free(handle: *mut SitaraDspHandle) {
    if !handle.is_null() {
        drop(Box::from_raw(handle));
    }
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_reset(handle: *mut SitaraDspHandle) {
    if let Some(h) = handle.as_mut() {
        h.inner.reset();
    }
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_feed_f32(
    handle: *mut SitaraDspHandle,
    samples: *const f32,
    count: usize,
    channels: u32,
    sample_rate: u32,
) -> i32 {
    let Some(h) = handle.as_mut() else {
        return 0;
    };
    if samples.is_null() || count == 0 || channels == 0 || sample_rate == 0 {
        return 0;
    }
    let slice = slice::from_raw_parts(samples, count);
    if h.inner.feed_f32(slice, channels as usize, sample_rate) {
        1
    } else {
        0
    }
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_feed_i16(
    handle: *mut SitaraDspHandle,
    samples: *const i16,
    count: usize,
    channels: u32,
    sample_rate: u32,
) -> i32 {
    let Some(h) = handle.as_mut() else {
        return 0;
    };
    if samples.is_null() || count == 0 || channels == 0 || sample_rate == 0 {
        return 0;
    }
    let slice = slice::from_raw_parts(samples, count);
    if h.inner.feed_i16(slice, channels as usize, sample_rate) {
        1
    } else {
        0
    }
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_copy_bands(
    handle: *const SitaraDspHandle,
    out_bands: *mut f32,
    capacity: usize,
) -> usize {
    let Some(h) = handle.as_ref() else {
        return 0;
    };
    if out_bands.is_null() || capacity == 0 {
        return 0;
    }
    let src = h.inner.bands();
    let n = src.len().min(capacity);
    let dst = slice::from_raw_parts_mut(out_bands, n);
    dst.copy_from_slice(&src[..n]);
    n
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_metrics(handle: *const SitaraDspHandle) -> SitaraSpectrumMetrics {
    let Some(h) = handle.as_ref() else {
        return SitaraSpectrumMetrics::default();
    };
    SitaraSpectrumMetrics {
        bass: h.inner.bass(),
        mid: h.inner.mid(),
        treble: h.inner.treble(),
        rms: h.inner.rms(),
        lufs: h.inner.lufs(),
        beat_energy: h.inner.beat_energy(),
    }
}

/// # Safety
/// Caller must pass a valid `SitaraDspHandle` pointer.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_bpm(handle: *const SitaraDspHandle) -> f32 {
    handle.as_ref().map_or(0.0, |h| h.inner.bpm_estimate())
}

/// # Safety
/// Caller must pass a valid `SitaraDspHandle` pointer.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_true_peak_db(handle: *const SitaraDspHandle) -> f32 {
    handle.as_ref().map_or(-96.0, |h| h.inner.true_peak_db())
}

/// # Safety
/// Caller must pass valid `SitaraDspHandle` and writable `out_buf` of at least `capacity` bytes.
#[no_mangle]
pub unsafe extern "C" fn sitara_dsp_camelot_key(
    handle: *const SitaraDspHandle,
    out_buf: *mut u8,
    capacity: usize,
) -> usize {
    let Some(h) = handle.as_ref() else {
        return 0;
    };
    if out_buf.is_null() || capacity == 0 {
        return 0;
    }
    let bytes = h.inner.camelot_key().as_bytes();
    let n = bytes.len().min(capacity);
    let dst = slice::from_raw_parts_mut(out_buf, capacity);
    dst[..n].copy_from_slice(&bytes[..n]);
    if n < capacity {
        dst[n] = 0;
    }
    n
}

#[no_mangle]
pub extern "C" fn sitara_vocal_crossfeed_new() -> *mut SitaraVocalCrossfeedHandle {
    Box::into_raw(Box::new(SitaraVocalCrossfeedHandle {
        inner: VocalCrossfeedProcessor::new(),
    }))
}

/// # Safety
/// Caller must pass a pointer previously allocated by `sitara_vocal_crossfeed_new` (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_vocal_crossfeed_free(handle: *mut SitaraVocalCrossfeedHandle) {
    if !handle.is_null() {
        drop(Box::from_raw(handle));
    }
}

/// # Safety
/// Caller must pass a valid `SitaraVocalCrossfeedHandle` pointer.
#[no_mangle]
pub unsafe extern "C" fn sitara_vocal_crossfeed_reset(handle: *mut SitaraVocalCrossfeedHandle) {
    if let Some(h) = handle.as_mut() {
        h.inner.reset();
    }
}

/// # Safety
/// Caller must pass valid `SitaraVocalCrossfeedHandle` and `samples` buffer of `count` f32s.
#[no_mangle]
pub unsafe extern "C" fn sitara_vocal_crossfeed_process_f32(
    handle: *mut SitaraVocalCrossfeedHandle,
    samples: *mut f32,
    count: usize,
    sample_rate: u32,
    vocal_cut: f32,
    crossfeed: f32,
) {
    let Some(h) = handle.as_mut() else {
        return;
    };
    if samples.is_null() || count < 2 || sample_rate < 8_000 {
        return;
    }
    let slice = slice::from_raw_parts_mut(samples, count);
    h.inner
        .process_interleaved_f32(slice, sample_rate, vocal_cut, crossfeed);
}

/// # Safety
/// `out_argb8` must point to a writable buffer of at least 8 `u32` elements (`[accent, onAccent, top, bottom, mesh0..3]`).
#[no_mangle]
pub unsafe extern "C" fn sitara_extract_oklch_palette(
    rgba_ptr: *const u8,
    rgba_len: usize,
    width: usize,
    height: usize,
    dark: i32,
    out_argb8: *mut u32,
) -> i32 {
    if out_argb8.is_null() {
        return 0;
    }
    let bytes = if rgba_ptr.is_null() || rgba_len == 0 {
        &[][..]
    } else {
        slice::from_raw_parts(rgba_ptr, rgba_len)
    };
    let theme = extract_oklch_palette(bytes, width, height, dark != 0);
    let out = slice::from_raw_parts_mut(out_argb8, 8);
    out.copy_from_slice(&theme.to_argb_array());
    8
}

/// # Safety
/// Caller must pass valid UTF-8 input slice and writable `out_ptr` of `out_cap` bytes.
#[no_mangle]
pub unsafe extern "C" fn sitara_transliterate_utf8(
    in_ptr: *const u8,
    in_len: usize,
    out_ptr: *mut u8,
    out_cap: usize,
) -> usize {
    if out_ptr.is_null() || out_cap == 0 {
        return 0;
    }
    let input = read_utf8(in_ptr, in_len);
    let out = transliterate_text(input);
    let bytes = out.as_bytes();
    let n = bytes.len().min(out_cap);
    let dst = slice::from_raw_parts_mut(out_ptr, out_cap);
    dst[..n].copy_from_slice(&bytes[..n]);
    if n < out_cap {
        dst[n] = 0;
    }
    n
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_lyrics_active_line(
    starts_ms: *const i64,
    len: usize,
    position_ms: i64,
) -> i32 {
    if starts_ms.is_null() || len == 0 {
        return -1;
    }
    let slice = slice::from_raw_parts(starts_ms, len);
    find_active_line_index(slice, position_ms)
}

/// # Safety
/// Caller must pass valid non-dangling pointers and accurate buffer lengths matching the C ABI.
#[no_mangle]
pub unsafe extern "C" fn sitara_search_score_utf8(
    query_ptr: *const u8,
    query_len: usize,
    title_ptr: *const u8,
    title_len: usize,
    artist_ptr: *const u8,
    artist_len: usize,
    album_ptr: *const u8,
    album_len: usize,
) -> f32 {
    let query = read_utf8(query_ptr, query_len);
    let title = read_utf8(title_ptr, title_len);
    let artist = read_utf8(artist_ptr, artist_len);
    let album = read_utf8(album_ptr, album_len);
    let q_norm = normalize_fold(query);
    score_track(&q_norm, title, artist, album)
}

unsafe fn read_utf8<'a>(ptr: *const u8, len: usize) -> &'a str {
    if ptr.is_null() || len == 0 {
        return "";
    }
    let bytes = slice::from_raw_parts(ptr, len);
    str::from_utf8(bytes).unwrap_or("")
}

#[repr(C)]
pub struct SitaraStudioDspHandle {
    inner: StudioDspChain,
}

#[no_mangle]
pub extern "C" fn sitara_studio_dsp_new() -> *mut SitaraStudioDspHandle {
    Box::into_raw(Box::new(SitaraStudioDspHandle {
        inner: StudioDspChain::new(),
    }))
}

/// # Safety
/// Caller must pass a pointer previously allocated by `sitara_studio_dsp_new` (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_studio_dsp_free(handle: *mut SitaraStudioDspHandle) {
    if !handle.is_null() {
        drop(Box::from_raw(handle));
    }
}

/// # Safety
/// Caller must pass a valid `SitaraStudioDspHandle` pointer (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_studio_dsp_reset(handle: *mut SitaraStudioDspHandle) {
    if let Some(h) = handle.as_mut() {
        h.inner.reset();
    }
}

/// # Safety
/// Caller must pass a valid `SitaraStudioDspHandle`, `samples` buffer of `count` interleaved stereo `f32`s,
/// and either null `bands_db` or a readable `bands_db` buffer of at least `bands_len` `f32`s.
#[no_mangle]
#[allow(clippy::too_many_arguments)]
pub unsafe extern "C" fn sitara_studio_dsp_process_f32(
    handle: *mut SitaraStudioDspHandle,
    samples: *mut f32,
    count: usize,
    sample_rate: u32,
    bands_db: *const f32,
    bands_len: usize,
    preamp_db: f32,
    spatial_width: f32,
    bass_warmth: f32,
    vocal_cut: f32,
    crossfeed_strength: f32,
    eq_enabled: i32,
) {
    let Some(h) = handle.as_mut() else {
        return;
    };
    if samples.is_null() || count < 2 || sample_rate < 8_000 {
        return;
    }
    let mut bands = [0.0f32; STUDIO_EQ_BAND_COUNT];
    if !bands_db.is_null() && bands_len > 0 {
        let copy_len = bands_len.min(STUDIO_EQ_BAND_COUNT);
        let src = slice::from_raw_parts(bands_db, copy_len);
        bands[..copy_len].copy_from_slice(src);
    }
    let pcm = slice::from_raw_parts_mut(samples, count);
    h.inner.process_interleaved_f32(
        pcm,
        sample_rate,
        &bands,
        preamp_db,
        spatial_width,
        bass_warmth,
        vocal_cut,
        crossfeed_strength,
        eq_enabled != 0,
    );
}

#[repr(C)]
pub struct SitaraLibraryIndexHandle {
    inner: LibraryIndex,
}

/// # Safety
/// Caller must pass a valid UTF-8 byte buffer of `packed_len` bytes (or null/0 for an empty index).
#[no_mangle]
pub unsafe extern "C" fn sitara_library_index_new_packed(
    packed_ptr: *const u8,
    packed_len: usize,
) -> *mut SitaraLibraryIndexHandle {
    let packed = read_utf8(packed_ptr, packed_len);
    Box::into_raw(Box::new(SitaraLibraryIndexHandle {
        inner: LibraryIndex::from_packed_records(packed),
    }))
}

/// # Safety
/// Caller must pass a pointer previously allocated by `sitara_library_index_new_packed` (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_library_index_free(handle: *mut SitaraLibraryIndexHandle) {
    if !handle.is_null() {
        drop(Box::from_raw(handle));
    }
}

/// # Safety
/// Caller must pass a valid `SitaraLibraryIndexHandle` pointer (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_library_index_len(handle: *const SitaraLibraryIndexHandle) -> usize {
    handle.as_ref().map_or(0, |h| h.inner.len())
}

/// # Safety
/// Caller must pass valid `handle`, `query_ptr` of `query_len` UTF-8 bytes, and
/// non-null writable output buffers of at least `capacity` elements.
#[no_mangle]
pub unsafe extern "C" fn sitara_library_index_query(
    handle: *const SitaraLibraryIndexHandle,
    query_ptr: *const u8,
    query_len: usize,
    limit: usize,
    out_indices: *mut u32,
    out_scores: *mut f32,
    capacity: usize,
) -> usize {
    let Some(h) = handle.as_ref() else {
        return 0;
    };
    if capacity == 0 || (out_indices.is_null() && out_scores.is_null()) {
        return 0;
    }
    let query = read_utf8(query_ptr, query_len);
    let effective_limit = if limit == 0 {
        capacity
    } else {
        limit.min(capacity)
    };
    let hits = h.inner.search(query, effective_limit);
    let n = hits.len().min(capacity);
    if n == 0 {
        return 0;
    }
    if !out_indices.is_null() {
        let dst = slice::from_raw_parts_mut(out_indices, n);
        for (i, hit) in hits[..n].iter().enumerate() {
            dst[i] = hit.index as u32;
        }
    }
    if !out_scores.is_null() {
        let dst = slice::from_raw_parts_mut(out_scores, n);
        for (i, hit) in hits[..n].iter().enumerate() {
            dst[i] = hit.score;
        }
    }
    n
}

pub(crate) fn push_json_str(out: &mut String, s: &str) {
    out.push('"');
    for ch in s.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\u{0008}' => out.push_str("\\b"),
            '\u{000C}' => out.push_str("\\f"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if (c as u32) < 0x20 => {
                let _ = write!(out, "\\u{:04x}", c as u32);
            }
            c => out.push(c),
        }
    }
    out.push('"');
}

fn format_lyrics_json(lines: &[LyricLine]) -> String {
    let mut out = String::with_capacity(lines.len().saturating_mul(96) + 2);
    out.push('[');
    for (i, line) in lines.iter().enumerate() {
        if i > 0 {
            out.push(',');
        }
        let _ = write!(out, "{{\"s\":{},\"e\":{},\"t\":", line.start_ms, line.end_ms);
        push_json_str(&mut out, &line.text);
        out.push_str(",\"v\":");
        push_json_str(&mut out, &line.voice);
        out.push_str(",\"bg\":");
        match line.background_text.as_deref() {
            Some(bg) => push_json_str(&mut out, bg),
            None => out.push_str("null"),
        }
        out.push_str(",\"w\":[");
        for (wi, w) in line.words.iter().enumerate() {
            if wi > 0 {
                out.push(',');
            }
            out.push_str("{\"t\":");
            push_json_str(&mut out, &w.text);
            let _ = write!(out, ",\"s\":{},\"e\":{}}}", w.start_ms, w.end_ms);
        }
        out.push_str("]}");
    }
    out.push(']');
    out
}

/// # Safety
/// Caller must pass a valid UTF-8 byte buffer of `raw_len` bytes (or null/0) and free any
/// non-null return pointer with `sitara_free_cstring`.
#[no_mangle]
pub unsafe extern "C" fn sitara_parse_lyrics_json(
    raw_ptr: *const u8,
    raw_len: usize,
    duration_ms: i64,
    is_ttml: i32,
) -> *mut c_char {
    let raw = read_utf8(raw_ptr, raw_len);
    let lines = if is_ttml != 0 {
        parse_ttml(raw)
    } else {
        parse_lrc(raw, if duration_ms > 0 { Some(duration_ms) } else { None })
    };
    let json = format_lyrics_json(&lines);
    match CString::new(json) {
        Ok(c) => c.into_raw(),
        Err(err) => {
            let filtered: Vec<u8> = err.into_vec().into_iter().filter(|&b| b != 0).collect();
            CString::new(filtered).map_or(ptr::null_mut(), CString::into_raw)
        }
    }
}

/// # Safety
/// Caller must pass a pointer previously returned by `sitara_parse_lyrics_json` (or null).
#[no_mangle]
pub unsafe extern "C" fn sitara_free_cstring(ptr: *mut c_char) {
    if !ptr.is_null() {
        drop(CString::from_raw(ptr));
    }
}
