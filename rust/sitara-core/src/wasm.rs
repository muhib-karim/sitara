use std::cell::RefCell;
use std::sync::{Mutex, MutexGuard};

use wasm_bindgen::prelude::*;

use crate::dsp::{StreamingDsp, StudioDspChain, VocalCrossfeedProcessor};
use crate::lyrics::{find_active_line_index, parse_lrc_packed, parse_ttml_packed};
use crate::palette::extract_oklch_palette;
use crate::search::{scale_hit_score, LibraryIndex, SearchHit, SearchScratch};
use crate::translit::transliterate_text;

static WASM_SING_PROCESSOR: Mutex<VocalCrossfeedProcessor> = Mutex::new(VocalCrossfeedProcessor::new());
static WASM_STUDIO_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());
static WASM_SPECTRUM_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());

#[inline]
fn lock_unpoison<T>(m: &Mutex<T>) -> MutexGuard<'_, T> {
    m.lock().unwrap_or_else(|p| p.into_inner())
}

#[inline]
fn opt_dur(ms: f64) -> Option<i64> {
    if ms.is_finite() && ms > 0.0 { Some(ms as i64) } else { None }
}

#[wasm_bindgen]
pub struct WasmSitaraDsp {
    inner: StreamingDsp,
}

#[wasm_bindgen]
impl WasmSitaraDsp {
    #[wasm_bindgen(constructor)]
    pub fn new(fft_size: usize, band_count: usize) -> Self {
        Self { inner: StreamingDsp::new(fft_size, band_count) }
    }

    pub fn reset(&mut self) { self.inner.reset(); }

    pub fn feed_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32) -> bool {
        self.inner.feed_f32(samples, channels, sample_rate)
    }

    pub fn bands(&self) -> Vec<f32> { self.inner.bands().to_vec() }

    /// Returns `[bass, mid, treble, rms, lufs, beat_energy]`.
    pub fn metrics(&self) -> Vec<f32> {
        vec![
            self.inner.bass(), self.inner.mid(), self.inner.treble(),
            self.inner.rms(), self.inner.lufs(), self.inner.beat_energy(),
        ]
    }

    pub fn camelot_key(&self) -> String { self.inner.camelot_key().to_string() }
    pub fn bpm(&self) -> f32 { self.inner.bpm_estimate() }
    pub fn true_peak_db(&self) -> f32 { self.inner.true_peak_db() }
}

#[wasm_bindgen]
pub struct WasmStudioDspChain {
    inner: StudioDspChain,
}

impl Default for WasmStudioDspChain {
    fn default() -> Self { Self::new() }
}

#[wasm_bindgen]
impl WasmStudioDspChain {
    #[wasm_bindgen(constructor)]
    pub fn new() -> Self { Self { inner: StudioDspChain::new() } }

    pub fn reset(&mut self) { self.inner.reset(); }

    #[allow(clippy::too_many_arguments)]
    pub fn process_f32(
        &mut self,
        samples: &mut [f32],
        sample_rate: u32,
        bands_db: &[f32],
        preamp_db: f32,
        spatial_width: f32,
        bass_warmth: f32,
        vocal_cut: f32,
        crossfeed_strength: f32,
        eq_enabled: bool,
    ) {
        self.inner.process_interleaved_f32(
            samples, sample_rate, bands_db, preamp_db, spatial_width,
            bass_warmth, vocal_cut, crossfeed_strength, eq_enabled,
        );
    }

    pub fn analyze_spectrum_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32, band_count: usize) -> Vec<f32> {
        self.inner.analyze_spectrum_f32(samples, channels, sample_rate, band_count).unwrap_or_default()
    }
}

#[wasm_bindgen]
pub struct WasmLibraryIndex {
    inner: LibraryIndex,
    scratch: RefCell<SearchScratch>,
}

impl WasmLibraryIndex {
    fn from_index(inner: LibraryIndex) -> Self {
        Self { inner, scratch: RefCell::new(SearchScratch::new()) }
    }

    fn with_hits<R>(&self, query: &str, limit: usize, f: impl FnOnce(&[SearchHit]) -> R) -> R {
        if let Ok(mut scratch) = self.scratch.try_borrow_mut() {
            f(self.inner.search_with_scratch(query, limit, &mut scratch))
        } else {
            f(&self.inner.search(query, limit))
        }
    }
}

#[wasm_bindgen]
impl WasmLibraryIndex {
    #[wasm_bindgen(constructor)]
    pub fn new(packed: &str) -> Self { Self::from_index(LibraryIndex::from_packed(packed)) }

    pub fn from_packed_records(packed: &str) -> Self { Self::from_index(LibraryIndex::from_packed_records(packed)) }

    pub fn len(&self) -> usize { self.inner.len() }
    pub fn is_empty(&self) -> bool { self.inner.is_empty() }
    pub fn clear(&mut self) { self.inner = LibraryIndex::default(); }

    pub fn search(&self, query: &str, limit: usize) -> Vec<u32> {
        self.with_hits(query, limit, |hits| hits.iter().map(|h| h.index as u32).collect())
    }

    pub fn search_scored(&self, query: &str, limit: usize) -> Vec<u32> {
        self.with_hits(query, limit, |hits| {
            let mut out = Vec::with_capacity(hits.len() * 2);
            for h in hits {
                out.push(h.index as u32);
                out.push(scale_hit_score(h.score));
            }
            out
        })
    }
}

#[wasm_bindgen]
pub fn wasm_extract_oklch_palette(rgba: &[u8], width: usize, height: usize, dark: bool) -> Vec<u32> {
    extract_oklch_palette(rgba, width, height, dark).to_argb_array().to_vec()
}

#[wasm_bindgen]
pub fn wasm_transliterate(text: &str) -> String { transliterate_text(text) }

#[wasm_bindgen]
pub fn wasm_process_sing_crossfeed(samples: &mut [f32], sample_rate: u32, vocal_cut: f32, crossfeed: f32) {
    if samples.len() >= 2 && sample_rate >= 8_000 {
        lock_unpoison(&WASM_SING_PROCESSOR).process_interleaved_f32(samples, sample_rate, vocal_cut, crossfeed);
    }
}

#[wasm_bindgen]
#[allow(clippy::too_many_arguments)]
pub fn wasm_process_studio_chain(
    samples: &mut [f32],
    sample_rate: u32,
    bands_db: &[f32],
    preamp_db: f32,
    spatial_width: f32,
    bass_warmth: f32,
    vocal_cut: f32,
    crossfeed_strength: f32,
    eq_enabled: bool,
) {
    if samples.len() >= 2 && sample_rate >= 8_000 {
        lock_unpoison(&WASM_STUDIO_DSP).process_interleaved_f32(
            samples, sample_rate, bands_db, preamp_db, spatial_width,
            bass_warmth, vocal_cut, crossfeed_strength, eq_enabled,
        );
    }
}

#[wasm_bindgen]
pub fn wasm_analyze_spectrum_f32(samples: &[f32], channels: usize, sample_rate: u32, band_count: usize) -> Vec<f32> {
    lock_unpoison(&WASM_SPECTRUM_DSP).analyze_spectrum_f32(samples, channels, sample_rate, band_count).unwrap_or_default()
}

#[wasm_bindgen]
pub fn wasm_parse_lrc_packed(raw_text: &str, track_duration_ms: f64) -> String {
    parse_lrc_packed(raw_text, opt_dur(track_duration_ms))
}

#[wasm_bindgen]
pub fn wasm_parse_ttml_packed(xml: &str) -> String { parse_ttml_packed(xml) }

#[wasm_bindgen]
pub fn wasm_find_active_line_ms(starts_ms: &[f64], position_ms: f64) -> i32 {
    let _ = find_active_line_index(&[], 0);
    starts_ms.partition_point(|&t| t <= position_ms) as i32 - 1
}
