use std::sync::Mutex;

use serde::Deserialize;
use wasm_bindgen::prelude::*;

use crate::dsp::{StreamingDsp, VocalCrossfeedProcessor};
use crate::lyrics::{find_active_line_index, parse_lrc, parse_ttml, LyricLine};
use crate::palette::extract_oklch_palette;
use crate::search::{search_library, LibraryIndex, TrackMeta};
use crate::translit::transliterate_text;

static WASM_SING_PROCESSOR: Mutex<VocalCrossfeedProcessor> =
    Mutex::new(VocalCrossfeedProcessor::new());

#[wasm_bindgen]
pub struct WasmSitaraDsp {
    inner: StreamingDsp,
}

#[wasm_bindgen]
impl WasmSitaraDsp {
    #[wasm_bindgen(constructor)]
    pub fn new(fft_size: usize, band_count: usize) -> Self {
        Self {
            inner: StreamingDsp::new(fft_size, band_count),
        }
    }

    pub fn reset(&mut self) {
        self.inner.reset();
    }

    pub fn feed_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32) -> bool {
        self.inner.feed_f32(samples, channels, sample_rate)
    }

    pub fn bands(&self) -> Vec<f32> {
        self.inner.bands().to_vec()
    }

    /// Returns `[bass, mid, treble, rms, lufs, beat_energy]`.
    pub fn metrics(&self) -> Vec<f32> {
        vec![
            self.inner.bass(),
            self.inner.mid(),
            self.inner.treble(),
            self.inner.rms(),
            self.inner.lufs(),
            self.inner.beat_energy(),
        ]
    }

    pub fn camelot_key(&self) -> String {
        self.inner.camelot_key().to_string()
    }

    pub fn bpm(&self) -> f32 {
        self.inner.bpm_estimate()
    }

    pub fn true_peak_db(&self) -> f32 {
        self.inner.true_peak_db()
    }
}

#[wasm_bindgen]
pub struct WasmLibraryIndex {
    inner: LibraryIndex,
}

#[wasm_bindgen]
impl WasmLibraryIndex {
    #[wasm_bindgen(constructor)]
    pub fn new(packed: &str) -> Self {
        Self {
            inner: LibraryIndex::from_packed(packed),
        }
    }

    pub fn len(&self) -> usize {
        self.inner.len()
    }

    pub fn is_empty(&self) -> bool {
        self.inner.is_empty()
    }

    pub fn search(&self, query: &str, limit: usize) -> Vec<u32> {
        self.inner
            .search(query, limit)
            .into_iter()
            .map(|h| h.index as u32)
            .collect()
    }
}

#[wasm_bindgen]
pub fn wasm_extract_oklch_palette(rgba: &[u8], width: usize, height: usize, dark: bool) -> Vec<u32> {
    extract_oklch_palette(rgba, width, height, dark)
        .to_argb_array()
        .to_vec()
}

#[wasm_bindgen]
pub fn wasm_transliterate(text: &str) -> String {
    transliterate_text(text)
}

#[wasm_bindgen]
pub fn wasm_process_sing_crossfeed(
    samples: &mut [f32],
    sample_rate: u32,
    vocal_cut: f32,
    crossfeed: f32,
) {
    if samples.len() < 2 || sample_rate < 8_000 {
        return;
    }
    let mut proc = WASM_SING_PROCESSOR
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    proc.process_interleaved_f32(samples, sample_rate, vocal_cut, crossfeed);
}

fn pack_lines(lines: &[LyricLine]) -> String {
    let mut out = String::with_capacity(lines.len() * 48);
    for (i, l) in lines.iter().enumerate() {
        if i > 0 {
            out.push('\n');
        }
        use std::fmt::Write;
        let _ = write!(out, "{}\t{}\t{}\t", l.start_ms, l.end_ms, l.voice);
        for ch in l.text.chars() {
            if ch == '\t' || ch == '\n' || ch == '\r' {
                out.push(' ');
            } else {
                out.push(ch);
            }
        }
    }
    out
}

#[wasm_bindgen]
pub fn wasm_parse_lrc_packed(raw_text: &str, track_duration_ms: f64) -> String {
    let dur = if track_duration_ms.is_finite() && track_duration_ms > 0.0 {
        Some(track_duration_ms as i64)
    } else {
        None
    };
    let parsed = parse_lrc(raw_text, dur);
    pack_lines(&parsed)
}

#[wasm_bindgen]
pub fn wasm_parse_ttml_packed(xml: &str) -> String {
    let parsed = parse_ttml(xml);
    pack_lines(&parsed)
}

#[wasm_bindgen]
pub fn wasm_parse_lrc_json(raw_text: &str, track_duration_ms: f64) -> String {
    let dur = if track_duration_ms.is_finite() && track_duration_ms > 0.0 {
        Some(track_duration_ms as i64)
    } else {
        None
    };
    let parsed = parse_lrc(raw_text, dur);
    serde_json::to_string(&parsed).unwrap_or_else(|_| "[]".to_string())
}

#[wasm_bindgen]
pub fn wasm_parse_ttml_json(xml: &str) -> String {
    let parsed = parse_ttml(xml);
    serde_json::to_string(&parsed).unwrap_or_else(|_| "[]".to_string())
}

#[wasm_bindgen]
pub fn wasm_find_active_line_ms(starts_ms: &[f64], position_ms: f64) -> i32 {
    if starts_ms.is_empty() {
        return -1;
    }
    let mut lo: usize = 0;
    let mut hi: usize = starts_ms.len();
    while lo < hi {
        let mid = lo + ((hi - lo) >> 1);
        if starts_ms[mid] <= position_ms {
            lo = mid + 1;
        } else {
            hi = mid;
        }
    }
    if lo == 0 { -1 } else { (lo - 1) as i32 }
}

#[wasm_bindgen]
pub fn wasm_find_active_line_i64(starts_ms: &[i64], position_ms: i64) -> i32 {
    find_active_line_index(starts_ms, position_ms)
}

#[derive(Deserialize)]
struct JsTrackItem<'a> {
    title: &'a str,
    artist: &'a str,
    #[serde(default)]
    album: &'a str,
}

#[wasm_bindgen]
pub fn wasm_search_library_indices(query: &str, tracks_json: &str, limit: usize) -> Vec<u32> {
    let Ok(items) = serde_json::from_str::<Vec<JsTrackItem<'_>>>(tracks_json) else {
        return Vec::new();
    };
    let metas: Vec<TrackMeta<'_>> = items
        .iter()
        .map(|it| TrackMeta {
            title: it.title,
            artist: it.artist,
            album: it.album,
        })
        .collect();
    search_library(query, &metas, limit)
        .into_iter()
        .map(|h| h.index as u32)
        .collect()
}

/// Fast flat-delimited library search avoiding JSON parsing overhead.
#[wasm_bindgen]
pub fn wasm_search_packed_indices(query: &str, packed: &str, limit: usize) -> Vec<u32> {
    LibraryIndex::from_packed(packed)
        .search(query, limit)
        .into_iter()
        .map(|h| h.index as u32)
        .collect()
}
