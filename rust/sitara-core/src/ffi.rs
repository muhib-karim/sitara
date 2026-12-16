use std::slice;
use std::str;

use crate::dsp::{StreamingDsp, VocalCrossfeedProcessor};
use crate::lyrics::find_active_line_index;
use crate::palette::extract_oklch_palette;
use crate::search::{normalize_fold, score_track};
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
