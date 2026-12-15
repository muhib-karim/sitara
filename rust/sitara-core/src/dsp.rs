use std::f32::consts::PI;

const MIN_HZ: f64 = 40.0;
const MAX_HZ: f64 = 16_000.0;
const BASS_BAND_SHARE: f32 = 0.30;
const MID_END_SHARE: f32 = 0.70;
const ATTACK: f32 = 0.65;
const RELEASE: f32 = 0.22;
const NOISE_FLOOR_DB: f64 = -60.0;
const NOISE_FLOOR_LINEAR: f32 = 1e-3;
const SILENCE_SNAP: f32 = 1e-5;
const INV_PCM16_SCALE: f32 = 1.0 / 32_768.0;
const LUFS_GATE_MEAN_SQ: f64 = 1e-5; // -50 dBFS gate
const LUFS_OFFSET_DB: f64 = -0.691;  // BS.1770 reference offset

#[derive(Clone, Debug, PartialEq)]
pub struct SpectrumSnapshot {
    pub bands: Vec<f32>,
    pub bass: f32,
    pub mid: f32,
    pub treble: f32,
    pub rms: f32,
    pub lufs: f32,
    pub beat_energy: f32,
}

/// Zero-allocation-per-window streaming Radix-2 Cooley-Tukey FFT, perceptual band aggregator,
/// gated RMS-LUFS loudness estimator, and spectral-flux beat-energy tracker.
pub struct StreamingDsp {
    fft_size: usize,
    band_count: usize,
    ring_buffer: Vec<f32>,
    write_pos: usize,
    hann_window: Vec<f32>,
    bit_reversed: Vec<usize>,
    twiddle_re: Vec<f32>,
    twiddle_im: Vec<f32>,
    fft_re: Vec<f32>,
    fft_im: Vec<f32>,
    magnitudes: Vec<f32>,
    prev_magnitudes: Vec<f32>,
    configured_sample_rate: u32,
    band_start_bin: Vec<usize>,
    band_end_bin: Vec<usize>,
    smoothed_bands: Vec<f32>,
    bass_end: usize,
    mid_end: usize,
    smoothed_bass: f32,
    smoothed_mid: f32,
    smoothed_treble: f32,
    smoothed_rms: f32,
    gated_mean_sq: f64,
    lufs: f32,
    beat_flux_avg: f32,
    beat_energy: f32,
}

impl StreamingDsp {
    pub fn new(fft_size: usize, band_count: usize) -> Self {
        let fft_size = fft_size.next_power_of_two().clamp(64, 4096);
        let band_count = band_count.clamp(1, 128);
        let log2_n = fft_size.trailing_zeros();

        let hann_window: Vec<f32> = (0..fft_size)
            .map(|i| 0.5 - 0.5 * (2.0 * PI * i as f32 / fft_size as f32).cos())
            .collect();
        let bit_reversed: Vec<usize> = (0..fft_size)
            .map(|i| reverse_bits(i, log2_n))
            .collect();
        let half = fft_size / 2;
        let twiddle_re: Vec<f32> = (0..half)
            .map(|k| (-2.0 * std::f64::consts::PI * k as f64 / fft_size as f64).cos() as f32)
            .collect();
        let twiddle_im: Vec<f32> = (0..half)
            .map(|k| (-2.0 * std::f64::consts::PI * k as f64 / fft_size as f64).sin() as f32)
            .collect();

        let bass_end = if band_count >= 3 {
            ((band_count as f32 * BASS_BAND_SHARE).round() as usize).clamp(1, band_count - 2)
        } else {
            1
        };
        let mid_end = if band_count >= 3 {
            ((band_count as f32 * MID_END_SHARE).round() as usize).clamp(bass_end + 1, band_count - 1)
        } else {
            band_count
        };

        Self {
            fft_size,
            band_count,
            ring_buffer: vec![0.0; fft_size],
            write_pos: 0,
            hann_window,
            bit_reversed,
            twiddle_re,
            twiddle_im,
            fft_re: vec![0.0; fft_size],
            fft_im: vec![0.0; fft_size],
            magnitudes: vec![0.0; half + 1],
            prev_magnitudes: vec![0.0; half + 1],
            configured_sample_rate: 0,
            band_start_bin: vec![1; band_count],
            band_end_bin: vec![1; band_count],
            smoothed_bands: vec![0.0; band_count],
            bass_end,
            mid_end,
            smoothed_bass: 0.0,
            smoothed_mid: 0.0,
            smoothed_treble: 0.0,
            smoothed_rms: 0.0,
            gated_mean_sq: -1.0,
            lufs: -70.0,
            beat_flux_avg: 0.0,
            beat_energy: 0.0,
        }
    }

    pub fn fft_size(&self) -> usize {
        self.fft_size
    }

    pub fn band_count(&self) -> usize {
        self.band_count
    }

    pub fn reset(&mut self) {
        self.ring_buffer.fill(0.0);
        self.write_pos = 0;
        self.prev_magnitudes.fill(0.0);
        self.smoothed_bands.fill(0.0);
        self.smoothed_bass = 0.0;
        self.smoothed_mid = 0.0;
        self.smoothed_treble = 0.0;
        self.smoothed_rms = 0.0;
        self.gated_mean_sq = -1.0;
        self.lufs = -70.0;
        self.beat_flux_avg = 0.0;
        self.beat_energy = 0.0;
    }

    pub fn feed_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32) -> bool {
        if samples.is_empty() || channels == 0 || sample_rate == 0 {
            return false;
        }
        self.ensure_configured(sample_rate);
        let frames = samples.len() / channels;
        if frames == 0 {
            return false;
        }
        let inv_ch = 1.0 / channels as f32;
        let mut analyzed = false;
        for f in 0..frames {
            let base = f * channels;
            let mut mono = 0.0f32;
            for c in 0..channels {
                let s = samples[base + c];
                if s.is_finite() {
                    mono += s;
                }
            }
            self.ring_buffer[self.write_pos] = mono * inv_ch;
            self.write_pos += 1;
            if self.write_pos == self.fft_size {
                self.analyze_window(sample_rate);
                self.write_pos = 0;
                analyzed = true;
            }
        }
        analyzed
    }

    pub fn feed_i16(&mut self, samples: &[i16], channels: usize, sample_rate: u32) -> bool {
        if samples.is_empty() || channels == 0 || sample_rate == 0 {
            return false;
        }
        self.ensure_configured(sample_rate);
        let frames = samples.len() / channels;
        if frames == 0 {
            return false;
        }
        let inv_ch = 1.0 / channels as f32;
        let mut analyzed = false;
        for f in 0..frames {
            let base = f * channels;
            let mut mono = 0.0f32;
            for c in 0..channels {
                mono += samples[base + c] as f32 * INV_PCM16_SCALE;
            }
            self.ring_buffer[self.write_pos] = mono * inv_ch;
            self.write_pos += 1;
            if self.write_pos == self.fft_size {
                self.analyze_window(sample_rate);
                self.write_pos = 0;
                analyzed = true;
            }
        }
        analyzed
    }

    pub fn bands(&self) -> &[f32] {
        &self.smoothed_bands
    }

    pub fn snapshot(&self) -> SpectrumSnapshot {
        SpectrumSnapshot {
            bands: self.smoothed_bands.clone(),
            bass: self.smoothed_bass,
            mid: self.smoothed_mid,
            treble: self.smoothed_treble,
            rms: self.smoothed_rms,
            lufs: self.lufs,
            beat_energy: self.beat_energy,
        }
    }

    pub fn bass(&self) -> f32 {
        self.smoothed_bass
    }

    pub fn mid(&self) -> f32 {
        self.smoothed_mid
    }

    pub fn treble(&self) -> f32 {
        self.smoothed_treble
    }

    pub fn rms(&self) -> f32 {
        self.smoothed_rms
    }

    pub fn lufs(&self) -> f32 {
        self.lufs
    }

    pub fn beat_energy(&self) -> f32 {
        self.beat_energy
    }

    fn ensure_configured(&mut self, sample_rate: u32) {
        if sample_rate == self.configured_sample_rate {
            return;
        }
        self.configured_sample_rate = sample_rate;
        let nyquist = sample_rate as f64 * 0.5;
        let max_hz = MAX_HZ.min(nyquist * 0.96).max(MIN_HZ + 1.0);
        let min_hz = MIN_HZ.min(max_hz * 0.5);
        let ratio = max_hz / min_hz;
        let max_bin = self.fft_size / 2;

        for b in 0..self.band_count {
            let f_lo = min_hz * ratio.powf(b as f64 / self.band_count as f64);
            let f_hi = min_hz * ratio.powf((b + 1) as f64 / self.band_count as f64);
            let lo = ((f_lo * self.fft_size as f64 / sample_rate as f64).floor() as usize)
                .clamp(1, max_bin);
            let hi = ((f_hi * self.fft_size as f64 / sample_rate as f64).ceil() as usize)
                .clamp(lo, max_bin);
            self.band_start_bin[b] = lo;
            self.band_end_bin[b] = hi;
        }
    }

    fn analyze_window(&mut self, sample_rate: u32) {
        let n = self.fft_size;
        let mut sum_sq = 0.0f64;
        for i in 0..n {
            let s = self.ring_buffer[i];
            sum_sq += (s as f64) * (s as f64);
            let dst = self.bit_reversed[i];
            self.fft_re[dst] = s * self.hann_window[i];
            self.fft_im[dst] = 0.0;
        }

        // In-place Radix-2 Cooley-Tukey DIT FFT
        let mut half_size = 1usize;
        let mut step = n >> 1;
        while half_size < n {
            let size = half_size << 1;
            let mut start = 0usize;
            while start < n {
                let mut tw = 0usize;
                for k in 0..half_size {
                    let a = start + k;
                    let b = a + half_size;
                    let w_re = self.twiddle_re[tw];
                    let w_im = self.twiddle_im[tw];
                    let b_re = self.fft_re[b];
                    let b_im = self.fft_im[b];
                    let t_re = b_re * w_re - b_im * w_im;
                    let t_im = b_re * w_im + b_im * w_re;
                    let a_re = self.fft_re[a];
                    let a_im = self.fft_im[a];
                    self.fft_re[b] = a_re - t_re;
                    self.fft_im[b] = a_im - t_im;
                    self.fft_re[a] = a_re + t_re;
                    self.fft_im[a] = a_im + t_im;
                    tw += step;
                }
                start += size;
            }
            half_size = size;
            step >>= 1;
        }

        let half = n / 2;
        let mag_scale = 4.0 / n as f32;
        let flux_end = (half / 3).max(4);
        let mut positive_flux = 0.0f32;
        for k in 0..=half {
            let re = self.fft_re[k];
            let im = self.fft_im[k];
            let mag = (re * re + im * im).sqrt() * mag_scale;
            if k >= 1 && k <= flux_end {
                let diff = mag - self.prev_magnitudes[k];
                if diff > 0.0 {
                    positive_flux += diff;
                }
            }
            self.prev_magnitudes[k] = mag;
            self.magnitudes[k] = mag;
        }

        // Spectral-flux beat energy tracker (adaptive running mean)
        self.beat_flux_avg = self.beat_flux_avg * 0.88 + positive_flux * 0.12;
        let norm_flux = if self.beat_flux_avg > 1e-4 {
            ((positive_flux / (self.beat_flux_avg * 1.85)) - 0.35).clamp(0.0, 1.0)
        } else {
            0.0
        };
        self.beat_energy = smooth_val(self.beat_energy, norm_flux);

        let mut bass_sq = 0.0f64;
        let mut bass_cnt = 0usize;
        let mut mid_sq = 0.0f64;
        let mut mid_cnt = 0usize;
        let mut treb_sq = 0.0f64;
        let mut treb_cnt = 0usize;

        for b in 0..self.band_count {
            let lo = self.band_start_bin[b];
            let hi = self.band_end_bin[b];
            let mut peak = 0.0f32;
            for &m in &self.magnitudes[lo..=hi] {
                if m > peak {
                    peak = m;
                }
            }
            let target = magnitude_to_unit(peak);
            self.smoothed_bands[b] = smooth_val(self.smoothed_bands[b], target);

            let sq = (target as f64) * (target as f64);
            if self.band_count == 1 {
                bass_sq += sq;
                bass_cnt += 1;
                mid_sq += sq;
                mid_cnt += 1;
                treb_sq += sq;
                treb_cnt += 1;
            } else if self.band_count == 2 {
                if b == 0 {
                    bass_sq += sq;
                    bass_cnt += 1;
                } else {
                    treb_sq += sq;
                    treb_cnt += 1;
                }
                mid_sq += sq;
                mid_cnt += 1;
            } else if b < self.bass_end {
                bass_sq += sq;
                bass_cnt += 1;
            } else if b < self.mid_end {
                mid_sq += sq;
                mid_cnt += 1;
            } else {
                treb_sq += sq;
                treb_cnt += 1;
            }
        }

        let target_bass = if bass_cnt > 0 { (bass_sq / bass_cnt as f64).sqrt() as f32 } else { 0.0 };
        let target_mid = if mid_cnt > 0 { (mid_sq / mid_cnt as f64).sqrt() as f32 } else { 0.0 };
        let target_treb = if treb_cnt > 0 { (treb_sq / treb_cnt as f64).sqrt() as f32 } else { 0.0 };
        let block_mean_sq = sum_sq / n as f64;
        let target_rms = block_mean_sq.sqrt().clamp(0.0, 1.0) as f32;

        self.smoothed_bass = smooth_val(self.smoothed_bass, target_bass);
        self.smoothed_mid = smooth_val(self.smoothed_mid, target_mid);
        self.smoothed_treble = smooth_val(self.smoothed_treble, target_treb);
        self.smoothed_rms = smooth_val(self.smoothed_rms, target_rms);

        // Gated exponential RMS-LUFS loudness tracker (matching LoudnessLeveller.kt time constant 3.0s)
        let block_sec = n as f64 / sample_rate as f64;
        if block_mean_sq > LUFS_GATE_MEAN_SQ {
            let alpha = 1.0 - (-block_sec / 3.0).exp();
            self.gated_mean_sq = if self.gated_mean_sq < 0.0 {
                block_mean_sq
            } else {
                self.gated_mean_sq + (block_mean_sq - self.gated_mean_sq) * alpha
            };
            self.lufs = (LUFS_OFFSET_DB + 10.0 * self.gated_mean_sq.log10()).clamp(-70.0, 0.0) as f32;
        }
    }
}

#[inline]
fn magnitude_to_unit(magnitude: f32) -> f32 {
    if !magnitude.is_finite() || magnitude <= NOISE_FLOOR_LINEAR {
        return 0.0;
    }
    let db = 20.0 * (magnitude as f64).log10();
    (((db - NOISE_FLOOR_DB) / -NOISE_FLOOR_DB) as f32).clamp(0.0, 1.0)
}

#[inline]
fn smooth_val(current: f32, target: f32) -> f32 {
    let safe_target = if target.is_finite() { target.clamp(0.0, 1.0) } else { 0.0 };
    let coeff = if safe_target >= current { ATTACK } else { RELEASE };
    let next = current + coeff * (safe_target - current);
    if next < SILENCE_SNAP {
        0.0
    } else {
        next.clamp(0.0, 1.0)
    }
}

fn reverse_bits(mut v: usize, bits: u32) -> usize {
    let mut r = 0usize;
    for _ in 0..bits {
        r = (r << 1) | (v & 1);
        v >>= 1;
    }
    r
}

/// Stateless one-shot RMS / LUFS / peak / beat-energy analysis for a PCM frame buffer.
pub fn analyze_pcm_frame(samples: &[f32], sample_rate: u32, band_count: usize) -> SpectrumSnapshot {
    let mut dsp = StreamingDsp::new(256, band_count);
    let _ = dsp.feed_f32(samples, 1, sample_rate);
    dsp.snapshot()
}
