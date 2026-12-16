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

const KRUMHANSL_MAJOR: [f32; 12] = [
    6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88,
];
const KRUMHANSL_MINOR: [f32; 12] = [
    6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17,
];
const CAMELOT_MAJOR: [&str; 12] = [
    "8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B",
];
const CAMELOT_MINOR: [&str; 12] = [
    "5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A",
];
const KEY_MAJOR: [&str; 12] = [
    "C major", "C# major", "D major", "Eb major", "E major", "F major", "F# major", "G major",
    "Ab major", "A major", "Bb major", "B major",
];
const KEY_MINOR: [&str; 12] = [
    "C minor", "C# minor", "D minor", "Eb minor", "E minor", "F minor", "F# minor", "G minor",
    "Ab minor", "A minor", "Bb minor", "B minor",
];

const ONSET_RING_LEN: usize = 256;
const CROSSFEED_DELAY_CAP: usize = 64;
const CHROMA_WIN_LEN: usize = 768;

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
/// gated RMS-LUFS loudness estimator, spectral-flux beat-energy & BPM tracker,
/// 12-bin chromagram Camelot Wheel key estimator, and 4x cubic true-peak meter.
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
    chroma: [f32; 12],
    chroma_ring: [f32; CHROMA_WIN_LEN],
    chroma_pos: usize,
    chroma_decim_acc: f32,
    chroma_decim_count: usize,
    onset_ring: [f32; ONSET_RING_LEN],
    onset_write: usize,
    onset_count: usize,
    onset_bucket_flux: f32,
    onset_bucket_samples: usize,
    onset_hz: f32,
    tp_hist: [f32; 3],
    tp_count: u8,
    peak_linear: f32,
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
            chroma: [0.0; 12],
            chroma_ring: [0.0; CHROMA_WIN_LEN],
            chroma_pos: 0,
            chroma_decim_acc: 0.0,
            chroma_decim_count: 0,
            onset_ring: [0.0; ONSET_RING_LEN],
            onset_write: 0,
            onset_count: 0,
            onset_bucket_flux: 0.0,
            onset_bucket_samples: 0,
            onset_hz: 50.0,
            tp_hist: [0.0; 3],
            tp_count: 0,
            peak_linear: 0.0,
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
        self.chroma = [0.0; 12];
        self.chroma_ring = [0.0; CHROMA_WIN_LEN];
        self.chroma_pos = 0;
        self.chroma_decim_acc = 0.0;
        self.chroma_decim_count = 0;
        self.onset_ring = [0.0; ONSET_RING_LEN];
        self.onset_write = 0;
        self.onset_count = 0;
        self.onset_bucket_flux = 0.0;
        self.onset_bucket_samples = 0;
        self.tp_hist = [0.0; 3];
        self.tp_count = 0;
        self.peak_linear = 0.0;
    }

    #[inline]
    fn track_true_peak(&mut self, sample: f32) {
        let abs_s = sample.abs();
        if abs_s > self.peak_linear {
            self.peak_linear = abs_s;
        }
        if self.tp_count >= 3 {
            let x0 = self.tp_hist[0];
            let x1 = self.tp_hist[1];
            let x2 = self.tp_hist[2];
            let x3 = sample;
            // 4x Catmull-Rom cubic inter-sample interpolation at t = 0.25, 0.50, 0.75
            let a = -0.5 * x0 + 1.5 * x1 - 1.5 * x2 + 0.5 * x3;
            let b = x0 - 2.5 * x1 + 2.0 * x2 - 0.5 * x3;
            let c = -0.5 * x0 + 0.5 * x2;
            let d = x1;
            for &t in &[0.25f32, 0.5f32, 0.75f32] {
                let y = (((a * t + b) * t + c) * t + d).abs();
                if y > self.peak_linear {
                    self.peak_linear = y;
                }
            }
            self.tp_hist[0] = x1;
            self.tp_hist[1] = x2;
            self.tp_hist[2] = x3;
        } else {
            self.tp_hist[self.tp_count as usize] = sample;
            self.tp_count += 1;
        }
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
                    let abs_s = s.abs();
                    if abs_s > self.peak_linear {
                        self.peak_linear = abs_s;
                    }
                    mono += s;
                }
            }
            let mono_s = mono * inv_ch;
            self.track_true_peak(mono_s);
            self.feed_chroma_sample(mono_s, sample_rate);
            self.ring_buffer[self.write_pos] = mono_s;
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
                let s = samples[base + c] as f32 * INV_PCM16_SCALE;
                let abs_s = s.abs();
                if abs_s > self.peak_linear {
                    self.peak_linear = abs_s;
                }
                mono += s;
            }
            let mono_s = mono * inv_ch;
            self.track_true_peak(mono_s);
            self.feed_chroma_sample(mono_s, sample_rate);
            self.ring_buffer[self.write_pos] = mono_s;
            self.write_pos += 1;
            if self.write_pos == self.fft_size {
                self.analyze_window(sample_rate);
                self.write_pos = 0;
                analyzed = true;
            }
        }
        analyzed
    }

    #[inline]
    fn feed_chroma_sample(&mut self, sample: f32, sample_rate: u32) {
        let decim = (sample_rate / 4_000).clamp(1, 24) as usize;
        self.chroma_decim_acc += sample;
        self.chroma_decim_count += 1;
        if self.chroma_decim_count >= decim {
            self.chroma_ring[self.chroma_pos] = self.chroma_decim_acc / decim as f32;
            self.chroma_decim_acc = 0.0;
            self.chroma_decim_count = 0;
            self.chroma_pos += 1;
            if self.chroma_pos == CHROMA_WIN_LEN {
                self.update_chroma_goertzel(CHROMA_WIN_LEN, sample_rate as f32 / decim as f32);
                self.chroma_pos = 0;
            }
        }
    }

    fn update_chroma_goertzel(&mut self, len: usize, chroma_sr: f32) {
        if len < 64 || chroma_sr <= 200.0 {
            return;
        }
        let mut windowed = [0.0f32; CHROMA_WIN_LEN];
        let inv_n = 1.0 / len as f32;
        for i in 0..len {
            let win = 0.5 - 0.5 * (2.0 * PI * i as f32 * inv_n).cos();
            windowed[i] = self.chroma_ring[i] * win;
        }
        let mut frame = [0.0f32; 12];
        for midi in 48..84 {
            let freq = 440.0 * 2.0f32.powf((midi - 69) as f32 / 12.0);
            if freq >= chroma_sr * 0.45 {
                continue;
            }
            let coeff = 2.0 * (2.0 * PI * freq / chroma_sr).cos();
            let mut q1 = 0.0f32;
            let mut q2 = 0.0f32;
            for &x in &windowed[..len] {
                let q0 = coeff * q1 - q2 + x;
                q2 = q1;
                q1 = q0;
            }
            let power = (q1 * q1 + q2 * q2 - q1 * q2 * coeff).max(0.0);
            frame[(midi as usize) % 12] += power;
        }
        for pc in 0..12 {
            self.chroma[pc] = self.chroma[pc] * 0.96 + frame[pc];
        }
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

    /// Returns `(camelot_code, musical_key_name)`, e.g. `("8A", "A minor")`.
    pub fn camelot_and_musical_key(&self) -> (&'static str, &'static str) {
        let energy: f32 = self.chroma.iter().sum();
        if energy <= 1e-8 {
            return ("8A", "A minor");
        }
        let mut best_corr = -2.0f32;
        let mut best_cam = "8A";
        let mut best_mus = "A minor";
        for root in 0..12 {
            let maj = pearson_key_corr(&self.chroma, root, &KRUMHANSL_MAJOR);
            if maj > best_corr {
                best_corr = maj;
                best_cam = CAMELOT_MAJOR[root];
                best_mus = KEY_MAJOR[root];
            }
            let min = pearson_key_corr(&self.chroma, root, &KRUMHANSL_MINOR);
            if min > best_corr {
                best_corr = min;
                best_cam = CAMELOT_MINOR[root];
                best_mus = KEY_MINOR[root];
            }
        }
        (best_cam, best_mus)
    }

    /// Returns the estimated Camelot Wheel musical key (e.g. `"8A"`, `"11B"`)
    /// using the accumulated 12-bin chromagram + Krumhansl-Schmuckler key profiles.
    pub fn camelot_key(&self) -> &'static str {
        self.camelot_and_musical_key().0
    }

    /// Returns estimated tempo in BPM (`60.0..=190.0`), or `0.0` if insufficient rhythmic energy.
    pub fn bpm_estimate(&self) -> f32 {
        let m = self.onset_count.min(ONSET_RING_LEN);
        if m < 40 || self.onset_hz <= 1.0 {
            return 0.0;
        }
        let mut seq = [0.0f32; ONSET_RING_LEN];
        let start = if self.onset_count >= ONSET_RING_LEN {
            self.onset_write
        } else {
            0
        };
        let mut sum = 0.0f32;
        for i in 0..m {
            let v = self.onset_ring[(start + i) % ONSET_RING_LEN];
            seq[i] = v;
            sum += v;
        }
        let mean = sum / m as f32;
        let mut var = 0.0f32;
        for x in &mut seq[..m] {
            *x -= mean;
            var += *x * *x;
        }
        if var <= 1e-6 {
            return 0.0;
        }

        let min_lag = ((60.0 * self.onset_hz / 185.0).round() as usize).max(2);
        let max_lag = ((60.0 * self.onset_hz / 60.0).round() as usize).min(m / 2);
        if max_lag <= min_lag {
            return 0.0;
        }

        let mut scores = [0.0f32; ONSET_RING_LEN];
        let mut best_lag = min_lag;
        let mut best_score = f32::NEG_INFINITY;

        for lag in min_lag..=max_lag {
            let mut acc = 0.0f32;
            let count = m - lag;
            for i in 0..count {
                acc += seq[i] * seq[i + lag];
            }
            let acf = acc / count as f32;
            let cand_bpm = 60.0 * self.onset_hz / lag as f32;
            let ratio = (cand_bpm / 120.0).ln() / 0.65;
            let prior = (-0.5 * ratio * ratio).exp();
            let weighted = acf * prior;
            scores[lag] = weighted;
            if weighted > best_score {
                best_score = weighted;
                best_lag = lag;
            }
        }

        if best_score <= 0.0 {
            return 0.0;
        }

        let refined_lag = if best_lag > min_lag && best_lag < max_lag {
            let y0 = scores[best_lag - 1];
            let y1 = scores[best_lag];
            let y2 = scores[best_lag + 1];
            let denom = y0 - 2.0 * y1 + y2;
            if denom.abs() > 1e-12 {
                best_lag as f32 + (0.5 * (y0 - y2) / denom).clamp(-0.5, 0.5)
            } else {
                best_lag as f32
            }
        } else {
            best_lag as f32
        };

        (60.0 * self.onset_hz / refined_lag).clamp(60.0, 190.0)
    }

    /// Returns measured 4x inter-sample True Peak in dBTP (`-96.0..=12.0`).
    pub fn true_peak_db(&self) -> f32 {
        if self.peak_linear <= 1e-6 || !self.peak_linear.is_finite() {
            -96.0
        } else {
            (20.0 * self.peak_linear.log10()).clamp(-96.0, 12.0)
        }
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

        // 12-bin chromagram is updated via anti-aliased Goertzel bank inside `feed_chroma_sample`.
        let _ = sample_rate;

        // Quantized onset ring (~50 Hz) aligned to FFT window multiples for exact `onset_hz`
        let windows_per_bucket = ((sample_rate as f32 / 50.0) / n as f32).round().max(1.0) as usize;
        let bucket_target = windows_per_bucket * n;
        self.onset_hz = sample_rate as f32 / bucket_target as f32;
        self.onset_bucket_flux += positive_flux;
        self.onset_bucket_samples += n;
        if self.onset_bucket_samples >= bucket_target {
            self.onset_ring[self.onset_write] = self.onset_bucket_flux;
            self.onset_write = (self.onset_write + 1) % ONSET_RING_LEN;
            self.onset_count = self.onset_count.saturating_add(1);
            self.onset_bucket_flux = 0.0;
            self.onset_bucket_samples = 0;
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

#[derive(Clone, Copy, Debug)]
struct Biquad {
    b0: f32,
    b1: f32,
    b2: f32,
    a1: f32,
    a2: f32,
    z1: f32,
    z2: f32,
}

impl Biquad {
    const fn identity() -> Self {
        Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            z1: 0.0,
            z2: 0.0,
        }
    }

    fn reset(&mut self) {
        self.z1 = 0.0;
        self.z2 = 0.0;
    }

    fn set_lowpass(&mut self, cutoff_hz: f32, sample_rate: u32, q: f32) {
        let sr = sample_rate as f64;
        let fc = (cutoff_hz as f64).clamp(20.0, sr * 0.45);
        let w0 = 2.0 * std::f64::consts::PI * fc / sr;
        let cos_w0 = w0.cos();
        let alpha = w0.sin() / (2.0 * q as f64);
        let a0 = 1.0 + alpha;
        let inv_a0 = 1.0 / a0;
        self.b0 = (((1.0 - cos_w0) * 0.5) * inv_a0) as f32;
        self.b1 = ((1.0 - cos_w0) * inv_a0) as f32;
        self.b2 = self.b0;
        self.a1 = ((-2.0 * cos_w0) * inv_a0) as f32;
        self.a2 = ((1.0 - alpha) * inv_a0) as f32;
    }

    fn set_highpass(&mut self, cutoff_hz: f32, sample_rate: u32, q: f32) {
        let sr = sample_rate as f64;
        let fc = (cutoff_hz as f64).clamp(20.0, sr * 0.45);
        let w0 = 2.0 * std::f64::consts::PI * fc / sr;
        let cos_w0 = w0.cos();
        let alpha = w0.sin() / (2.0 * q as f64);
        let a0 = 1.0 + alpha;
        let inv_a0 = 1.0 / a0;
        self.b0 = (((1.0 + cos_w0) * 0.5) * inv_a0) as f32;
        self.b1 = (-(1.0 + cos_w0) * inv_a0) as f32;
        self.b2 = self.b0;
        self.a1 = ((-2.0 * cos_w0) * inv_a0) as f32;
        self.a2 = ((1.0 - alpha) * inv_a0) as f32;
    }

    #[inline]
    fn process(&mut self, x: f32) -> f32 {
        let y = self.b0 * x + self.z1;
        self.z1 = self.b1 * x - self.a1 * y + self.z2;
        self.z2 = self.b2 * x - self.a2 * y;
        y
    }
}

/// Zero-allocation realtime Sing vocal-cut & Bauer headphone crossfeed processor:
/// - 2nd-order 180 Hz Side high-pass crossover (keeps bass strictly mono)
/// - Mid-Side vocal center suppression (`250 Hz - 4.2 kHz` bandpass weighted subtraction)
/// - Bauer lowpass delayed crossfeed (`~700 Hz` + `~0.3 ms` ring delay)
/// - Smooth headroom-preserving soft clipper (`|x| > 0.85`).
pub struct VocalCrossfeedProcessor {
    sample_rate: u32,
    side_hp_180_a: Biquad,
    side_hp_180_b: Biquad,
    vocal_hp_250: Biquad,
    vocal_lp_4200: Biquad,
    xf_lp_l: Biquad,
    xf_lp_r: Biquad,
    delay_l: [f32; CROSSFEED_DELAY_CAP],
    delay_r: [f32; CROSSFEED_DELAY_CAP],
    delay_pos: usize,
    delay_samples: usize,
}

impl Default for VocalCrossfeedProcessor {
    fn default() -> Self {
        Self::new()
    }
}

impl VocalCrossfeedProcessor {
    pub const fn new() -> Self {
        Self {
            sample_rate: 0,
            side_hp_180_a: Biquad::identity(),
            side_hp_180_b: Biquad::identity(),
            vocal_hp_250: Biquad::identity(),
            vocal_lp_4200: Biquad::identity(),
            xf_lp_l: Biquad::identity(),
            xf_lp_r: Biquad::identity(),
            delay_l: [0.0; CROSSFEED_DELAY_CAP],
            delay_r: [0.0; CROSSFEED_DELAY_CAP],
            delay_pos: 0,
            delay_samples: 14,
        }
    }

    pub fn reset(&mut self) {
        self.side_hp_180_a.reset();
        self.side_hp_180_b.reset();
        self.vocal_hp_250.reset();
        self.vocal_lp_4200.reset();
        self.xf_lp_l.reset();
        self.xf_lp_r.reset();
        self.delay_l = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_r = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_pos = 0;
    }

    fn configure(&mut self, sample_rate: u32) {
        if self.sample_rate == sample_rate {
            return;
        }
        self.sample_rate = sample_rate;
        let q_butt = std::f32::consts::FRAC_1_SQRT_2;
        self.side_hp_180_a.set_highpass(190.0, sample_rate, q_butt);
        self.side_hp_180_b.set_highpass(190.0, sample_rate, q_butt);
        self.vocal_hp_250.set_highpass(250.0, sample_rate, q_butt);
        self.vocal_lp_4200.set_lowpass(4200.0, sample_rate, q_butt);
        self.xf_lp_l.set_lowpass(700.0, sample_rate, q_butt);
        self.xf_lp_r.set_lowpass(700.0, sample_rate, q_butt);
        self.delay_samples = ((sample_rate as f32 * 0.0003).round() as usize)
            .clamp(1, CROSSFEED_DELAY_CAP - 1);
    }

    pub fn process_interleaved_f32(
        &mut self,
        samples: &mut [f32],
        sample_rate: u32,
        vocal_cut: f32,
        crossfeed: f32,
    ) {
        if samples.len() < 2 || sample_rate < 8_000 {
            return;
        }
        self.configure(sample_rate);
        let vc = if vocal_cut.is_finite() { vocal_cut.clamp(0.0, 1.0) } else { 0.0 };
        let xf = if crossfeed.is_finite() { crossfeed.clamp(0.0, 1.0) } else { 0.0 };
        let direct_gain = 1.0 - xf * 0.18;
        let cross_gain = xf * 0.38;

        for frame in samples.chunks_exact_mut(2) {
            let l = if frame[0].is_finite() { frame[0] } else { 0.0 };
            let r = if frame[1].is_finite() { frame[1] } else { 0.0 };

            let mid = 0.5 * (l + r);
            let side = 0.5 * (l - r);

            // Linkwitz-Riley 4th-order (-24 dB/oct) elliptical bass crossover keeps bass strictly mono
            let side_hi = self.side_hp_180_b.process(self.side_hp_180_a.process(side));

            // Mid-Side vocal center suppression (250 Hz - 4.2 kHz)
            let vocal_band = self.vocal_lp_4200.process(self.vocal_hp_250.process(mid));
            let mid_out = mid - vc * 0.92 * vocal_band;

            let l_vc = mid_out + side_hi;
            let r_vc = mid_out - side_hi;

            // Bauer lowpass (~700 Hz) + ~0.3 ms delayed crossfeed
            let read_idx = (self.delay_pos + CROSSFEED_DELAY_CAP - self.delay_samples) % CROSSFEED_DELAY_CAP;
            let l_del = self.delay_l[read_idx];
            let r_del = self.delay_r[read_idx];
            self.delay_l[self.delay_pos] = l_vc;
            self.delay_r[self.delay_pos] = r_vc;
            self.delay_pos = (self.delay_pos + 1) % CROSSFEED_DELAY_CAP;

            let xf_l = self.xf_lp_l.process(l_del);
            let xf_r = self.xf_lp_r.process(r_del);

            frame[0] = soft_clip(l_vc * direct_gain + xf_r * cross_gain);
            frame[1] = soft_clip(r_vc * direct_gain + xf_l * cross_gain);
        }
    }
}

#[inline]
fn soft_clip(x: f32) -> f32 {
    if !x.is_finite() {
        return 0.0;
    }
    let ax = x.abs();
    if ax <= 0.85 {
        x
    } else {
        let excess = ax - 0.85;
        (0.85 + 0.15 * (excess / (0.15 + excess))).copysign(x)
    }
}

#[inline]
fn pearson_key_corr(chroma: &[f32; 12], root: usize, profile: &[f32; 12]) -> f32 {
    let mut sx = 0.0f32;
    let mut sy = 0.0f32;
    for i in 0..12 {
        sx += chroma[(root + i) % 12];
        sy += profile[i];
    }
    let mx = sx * (1.0 / 12.0);
    let my = sy * (1.0 / 12.0);
    let mut num = 0.0f32;
    let mut dx = 0.0f32;
    let mut dy = 0.0f32;
    for i in 0..12 {
        let a = chroma[(root + i) % 12] - mx;
        let b = profile[i] - my;
        num += a * b;
        dx += a * a;
        dy += b * b;
    }
    let denom = (dx * dy).sqrt();
    if denom > 1e-12 { num / denom } else { -1.0 }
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

pub const STUDIO_EQ_BAND_COUNT: usize = 10;
pub const STUDIO_BAND_CENTRES_HZ: [f64; STUDIO_EQ_BAND_COUNT] = [
    31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0,
];

#[derive(Clone, Copy, Debug)]
struct Biquad64 {
    b0: f64,
    b1: f64,
    b2: f64,
    a1: f64,
    a2: f64,
    z1: f64,
    z2: f64,
}

impl Biquad64 {
    const fn identity() -> Self {
        Self {
            b0: 1.0,
            b1: 0.0,
            b2: 0.0,
            a1: 0.0,
            a2: 0.0,
            z1: 0.0,
            z2: 0.0,
        }
    }

    fn reset(&mut self) {
        self.z1 = 0.0;
        self.z2 = 0.0;
    }

    fn set_peaking(&mut self, freq_hz: f64, sample_rate: u32, q: f64, gain_db: f64) {
        let sr = sample_rate as f64;
        let fc = freq_hz.clamp(10.0, sr * 0.45);
        let a = 10.0f64.powf(gain_db / 40.0);
        let w0 = 2.0 * std::f64::consts::PI * fc / sr;
        let cos_w0 = w0.cos();
        let alpha = w0.sin() / (2.0 * q);
        let a0 = 1.0 + alpha / a;
        let inv_a0 = 1.0 / a0;
        self.b0 = (1.0 + alpha * a) * inv_a0;
        self.b1 = (-2.0 * cos_w0) * inv_a0;
        self.b2 = (1.0 - alpha * a) * inv_a0;
        self.a1 = self.b1;
        self.a2 = (1.0 - alpha / a) * inv_a0;
    }

    fn set_shelf(&mut self, freq_hz: f64, sample_rate: u32, gain_db: f64, high: bool) {
        let sr = sample_rate as f64;
        let fc = freq_hz.clamp(10.0, sr * 0.45);
        let a = 10.0f64.powf(gain_db / 40.0);
        let w0 = 2.0 * std::f64::consts::PI * fc / sr;
        let cos_w0 = w0.cos();
        let sa = (2.0 * a).sqrt() * w0.sin();
        let ap1 = a + 1.0;
        let am1 = a - 1.0;
        let s = if high { -1.0 } else { 1.0 };
        let a0 = ap1 + s * am1 * cos_w0 + sa;
        let inv_a0 = 1.0 / a0;
        self.b0 = (a * (ap1 - s * am1 * cos_w0 + sa)) * inv_a0;
        self.b1 = (2.0 * s * a * (am1 - s * ap1 * cos_w0)) * inv_a0;
        self.b2 = (a * (ap1 - s * am1 * cos_w0 - sa)) * inv_a0;
        self.a1 = (-2.0 * s * (am1 + s * ap1 * cos_w0)) * inv_a0;
        self.a2 = (ap1 + s * am1 * cos_w0 - sa) * inv_a0;
    }

    #[inline]
    fn process(&mut self, x: f64) -> f64 {
        let y = self.b0 * x + self.z1;
        self.z1 = self.b1 * x - self.a1 * y + self.z2;
        self.z2 = self.b2 * x - self.a2 * y;
        y
    }
}

/// Unified zero-alloc stereo Studio DSP chain + streaming 256-pt FFT spectrum analyzer:
/// - 10-band RBJ peaking EQ (`31.25 Hz .. 16 kHz`) + preamp
/// - Mid/Side spatial width + 120 Hz bass mono-lock
/// - Sitara Sing LR4 190 Hz bass lock + 250 Hz..4.2 kHz vocal center suppression
/// - Warmth low (85 Hz) + high (10 kHz) shelves
/// - Bauer BS2B 700 Hz / 0.3 ms delayed headphone crossfeed
/// - Headroom-preserving soft limiter (`0.891` knee to `0.999` ceiling)
pub struct StudioDspChain {
    sample_rate: u32,
    eq_l: [Biquad64; STUDIO_EQ_BAND_COUNT],
    eq_r: [Biquad64; STUDIO_EQ_BAND_COUNT],
    band_gains_db: [f32; STUDIO_EQ_BAND_COUNT],
    band_active: [bool; STUDIO_EQ_BAND_COUNT],
    eq_was_enabled: bool,
    mono120_b0: f64,
    mono120_a1: f64,
    mono120_x1: f64,
    mono120_y1: f64,
    mono120_x2: f64,
    mono120_y2: f64,
    configured_warmth: f32,
    low_shelf_l: Biquad64,
    low_shelf_r: Biquad64,
    high_shelf_l: Biquad64,
    high_shelf_r: Biquad64,
    ls_active: bool,
    hs_active: bool,
    side_hp_190_a: Biquad,
    side_hp_190_b: Biquad,
    vocal_hp_250: Biquad,
    vocal_lp_4200: Biquad,
    xf_lp_l: Biquad,
    xf_lp_r: Biquad,
    delay_l: [f32; CROSSFEED_DELAY_CAP],
    delay_r: [f32; CROSSFEED_DELAY_CAP],
    delay_pos: usize,
    delay_samples: usize,
    prev_w_active: bool,
    prev_vc_active: bool,
    prev_xf_active: bool,
    spectrum_dsp: Option<StreamingDsp>,
}

impl Default for StudioDspChain {
    fn default() -> Self {
        Self::new()
    }
}

impl StudioDspChain {
    pub const fn new() -> Self {
        Self {
            sample_rate: 0,
            eq_l: [Biquad64::identity(); STUDIO_EQ_BAND_COUNT],
            eq_r: [Biquad64::identity(); STUDIO_EQ_BAND_COUNT],
            band_gains_db: [0.0; STUDIO_EQ_BAND_COUNT],
            band_active: [false; STUDIO_EQ_BAND_COUNT],
            eq_was_enabled: false,
            mono120_b0: 1.0,
            mono120_a1: 0.0,
            mono120_x1: 0.0,
            mono120_y1: 0.0,
            mono120_x2: 0.0,
            mono120_y2: 0.0,
            configured_warmth: -1.0,
            low_shelf_l: Biquad64::identity(),
            low_shelf_r: Biquad64::identity(),
            high_shelf_l: Biquad64::identity(),
            high_shelf_r: Biquad64::identity(),
            ls_active: false,
            hs_active: false,
            side_hp_190_a: Biquad::identity(),
            side_hp_190_b: Biquad::identity(),
            vocal_hp_250: Biquad::identity(),
            vocal_lp_4200: Biquad::identity(),
            xf_lp_l: Biquad::identity(),
            xf_lp_r: Biquad::identity(),
            delay_l: [0.0; CROSSFEED_DELAY_CAP],
            delay_r: [0.0; CROSSFEED_DELAY_CAP],
            delay_pos: 0,
            delay_samples: 14,
            prev_w_active: false,
            prev_vc_active: false,
            prev_xf_active: false,
            spectrum_dsp: None,
        }
    }

    pub fn reset(&mut self) {
        for b in 0..STUDIO_EQ_BAND_COUNT {
            self.eq_l[b].reset();
            self.eq_r[b].reset();
            self.band_gains_db[b] = 0.0;
            self.band_active[b] = false;
        }
        self.eq_was_enabled = false;
        self.mono120_x1 = 0.0;
        self.mono120_y1 = 0.0;
        self.mono120_x2 = 0.0;
        self.mono120_y2 = 0.0;
        self.configured_warmth = -1.0;
        self.low_shelf_l.reset();
        self.low_shelf_r.reset();
        self.high_shelf_l.reset();
        self.high_shelf_r.reset();
        self.ls_active = false;
        self.hs_active = false;
        self.side_hp_190_a.reset();
        self.side_hp_190_b.reset();
        self.vocal_hp_250.reset();
        self.vocal_lp_4200.reset();
        self.xf_lp_l.reset();
        self.xf_lp_r.reset();
        self.delay_l = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_r = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_pos = 0;
        self.prev_w_active = false;
        self.prev_vc_active = false;
        self.prev_xf_active = false;
        if let Some(dsp) = &mut self.spectrum_dsp {
            dsp.reset();
        }
    }

    fn configure_sample_rate(&mut self, sample_rate: u32) -> bool {
        if self.sample_rate == sample_rate {
            return false;
        }
        self.sample_rate = sample_rate;
        let sr = sample_rate as f64;
        let k = (std::f64::consts::PI * 120.0f64.min(sr * 0.45) / sr).tan();
        self.mono120_b0 = 1.0 / (1.0 + k);
        self.mono120_a1 = (1.0 - k) / (1.0 + k);
        self.mono120_x1 = 0.0;
        self.mono120_y1 = 0.0;
        self.mono120_x2 = 0.0;
        self.mono120_y2 = 0.0;

        let q_butt = std::f32::consts::FRAC_1_SQRT_2;
        self.side_hp_190_a.set_highpass(190.0, sample_rate, q_butt);
        self.side_hp_190_b.set_highpass(190.0, sample_rate, q_butt);
        self.vocal_hp_250.set_highpass(250.0, sample_rate, q_butt);
        self.vocal_lp_4200.set_lowpass(4200.0, sample_rate, q_butt);
        self.xf_lp_l.set_lowpass(700.0, sample_rate, q_butt);
        self.xf_lp_r.set_lowpass(700.0, sample_rate, q_butt);
        self.delay_samples = ((sample_rate as f32 * 0.0003).round() as usize)
            .clamp(1, CROSSFEED_DELAY_CAP - 1);
        self.side_hp_190_a.reset();
        self.side_hp_190_b.reset();
        self.vocal_hp_250.reset();
        self.vocal_lp_4200.reset();
        self.xf_lp_l.reset();
        self.xf_lp_r.reset();
        self.delay_l = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_r = [0.0; CROSSFEED_DELAY_CAP];
        self.delay_pos = 0;
        self.configured_warmth = -1.0;
        for b in 0..STUDIO_EQ_BAND_COUNT {
            self.eq_l[b].reset();
            self.eq_r[b].reset();
        }
        true
    }

    #[allow(clippy::too_many_arguments)]
    pub fn process_interleaved_f32(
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
        if samples.len() < 2 || sample_rate < 8_000 {
            return;
        }
        let sr_changed = self.configure_sample_rate(sample_rate);

        let w = if spatial_width.is_finite() {
            spatial_width.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let warmth = if bass_warmth.is_finite() {
            bass_warmth.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let vc = if vocal_cut.is_finite() {
            vocal_cut.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let xf = if crossfeed_strength.is_finite() {
            crossfeed_strength.clamp(0.0, 1.0)
        } else {
            0.0
        };
        let preamp = if eq_enabled && preamp_db.is_finite() {
            preamp_db.clamp(-12.0, 12.0) as f64
        } else {
            0.0
        };
        let preamp_linear = if preamp != 0.0 {
            10.0f64.powf(preamp / 20.0)
        } else {
            1.0
        };

        let mut target_bands = [0.0f32; STUDIO_EQ_BAND_COUNT];
        if eq_enabled {
            for (b, slot) in target_bands.iter_mut().enumerate() {
                if let Some(&g) = bands_db.get(b) {
                    if g.is_finite() {
                        *slot = g.clamp(-12.0, 12.0);
                    }
                }
            }
        }

        if eq_enabled {
            let eq_q = 1.0 / (2.0 * (0.5 * 2.0f64.ln()).sinh());
            let nyquist_guard = 0.45 * sample_rate as f64;
            for b in 0..STUDIO_EQ_BAND_COUNT {
                let g = target_bands[b];
                if sr_changed || !self.eq_was_enabled || (g - self.band_gains_db[b]).abs() > 1e-6 {
                    self.band_gains_db[b] = g;
                    if g != 0.0 && STUDIO_BAND_CENTRES_HZ[b] < nyquist_guard {
                        self.eq_l[b].set_peaking(STUDIO_BAND_CENTRES_HZ[b], sample_rate, eq_q, g as f64);
                        self.eq_r[b].set_peaking(STUDIO_BAND_CENTRES_HZ[b], sample_rate, eq_q, g as f64);
                        self.band_active[b] = true;
                    } else {
                        if self.band_active[b] {
                            self.eq_l[b].reset();
                            self.eq_r[b].reset();
                        }
                        self.band_active[b] = false;
                    }
                }
            }
            self.eq_was_enabled = true;
        } else if self.eq_was_enabled {
            for b in 0..STUDIO_EQ_BAND_COUNT {
                self.eq_l[b].reset();
                self.eq_r[b].reset();
                self.band_gains_db[b] = 0.0;
                self.band_active[b] = false;
            }
            self.eq_was_enabled = false;
        }

        if sr_changed || (warmth - self.configured_warmth).abs() > 1e-6 {
            self.configured_warmth = warmth;
            if warmth <= 0.0 {
                self.low_shelf_l.reset();
                self.low_shelf_r.reset();
                self.high_shelf_l.reset();
                self.high_shelf_r.reset();
                self.ls_active = false;
                self.hs_active = false;
            } else {
                let ls_hz = 85.0f64.min(sample_rate as f64 * 0.45);
                let ls_gain = warmth as f64 * 4.5;
                self.low_shelf_l.set_shelf(ls_hz, sample_rate, ls_gain, false);
                self.low_shelf_r.set_shelf(ls_hz, sample_rate, ls_gain, false);
                self.ls_active = true;
                if 10_000.0 < sample_rate as f64 * 0.45 {
                    let hs_gain = warmth as f64 * 2.5;
                    self.high_shelf_l.set_shelf(10_000.0, sample_rate, hs_gain, true);
                    self.high_shelf_r.set_shelf(10_000.0, sample_rate, hs_gain, true);
                    self.hs_active = true;
                } else {
                    self.high_shelf_l.reset();
                    self.high_shelf_r.reset();
                    self.hs_active = false;
                }
            }
        }

        let w_active = w > 0.0;
        let vc_active = vc > 0.0;
        let xf_active = xf > 0.0;

        if !w_active && self.prev_w_active {
            self.mono120_x1 = 0.0;
            self.mono120_y1 = 0.0;
            self.mono120_x2 = 0.0;
            self.mono120_y2 = 0.0;
        }
        if !vc_active && self.prev_vc_active {
            self.side_hp_190_a.reset();
            self.side_hp_190_b.reset();
            self.vocal_hp_250.reset();
            self.vocal_lp_4200.reset();
        }
        if !xf_active && self.prev_xf_active {
            self.xf_lp_l.reset();
            self.xf_lp_r.reset();
            self.delay_l = [0.0; CROSSFEED_DELAY_CAP];
            self.delay_r = [0.0; CROSSFEED_DELAY_CAP];
            self.delay_pos = 0;
        }
        self.prev_w_active = w_active;
        self.prev_vc_active = vc_active;
        self.prev_xf_active = xf_active;

        let any_eq_band = self.band_active.iter().any(|&a| a);
        let lock_depth = if w_active { (w as f64 * 4.0).min(1.0) } else { 0.0 };
        let side_gain = 1.0 + w as f64 * 0.80;
        let direct_gain = 1.0 - xf * 0.18;
        let cross_gain = xf * 0.38;

        for frame in samples.chunks_exact_mut(2) {
            let mut l = if frame[0].is_finite() { frame[0] as f64 } else { 0.0 };
            let mut r = if frame[1].is_finite() { frame[1] as f64 } else { 0.0 };

            if preamp_linear != 1.0 {
                l *= preamp_linear;
                r *= preamp_linear;
            }
            if any_eq_band {
                for b in 0..STUDIO_EQ_BAND_COUNT {
                    if self.band_active[b] {
                        l = self.eq_l[b].process(l);
                        r = self.eq_r[b].process(r);
                    }
                }
            }

            if w_active || vc_active {
                let mut mid = 0.5 * (l + r);
                let mut side = 0.5 * (l - r);

                if w_active {
                    let hp1 = self.mono120_b0 * (side - self.mono120_x1) + self.mono120_a1 * self.mono120_y1;
                    self.mono120_x1 = side;
                    self.mono120_y1 = hp1;
                    let hp2 = self.mono120_b0 * (hp1 - self.mono120_x2) + self.mono120_a1 * self.mono120_y2;
                    self.mono120_x2 = hp1;
                    self.mono120_y2 = hp2;
                    side = (side + lock_depth * (hp2 - side)) * side_gain;
                }

                if vc_active {
                    let side_hi = self
                        .side_hp_190_b
                        .process(self.side_hp_190_a.process(side as f32)) as f64;
                    let vocal_band = self
                        .vocal_lp_4200
                        .process(self.vocal_hp_250.process(mid as f32)) as f64;
                    mid -= (vc as f64) * 0.92 * vocal_band;
                    side = side_hi;
                }

                l = mid + side;
                r = mid - side;
            }

            if self.ls_active {
                l = self.low_shelf_l.process(l);
                r = self.low_shelf_r.process(r);
            }
            if self.hs_active {
                l = self.high_shelf_l.process(l);
                r = self.high_shelf_r.process(r);
            }

            let mut lf = l as f32;
            let mut rf = r as f32;

            if xf_active {
                let read_idx =
                    (self.delay_pos + CROSSFEED_DELAY_CAP - self.delay_samples) % CROSSFEED_DELAY_CAP;
                let l_del = self.delay_l[read_idx];
                let r_del = self.delay_r[read_idx];
                self.delay_l[self.delay_pos] = lf;
                self.delay_r[self.delay_pos] = rf;
                self.delay_pos = (self.delay_pos + 1) % CROSSFEED_DELAY_CAP;
                let xf_l = self.xf_lp_l.process(l_del);
                let xf_r = self.xf_lp_r.process(r_del);
                lf = lf * direct_gain + xf_r * cross_gain;
                rf = rf * direct_gain + xf_l * cross_gain;
            }

            frame[0] = soft_limit_0891(lf);
            frame[1] = soft_limit_0891(rf);
        }
    }

    /// Feeds PCM samples into a 256-sample streaming FFT analyzer and returns
    /// `[bands..., bass, mid, treble, rms]` when a 256-sample window completes.
    pub fn analyze_spectrum_f32(
        &mut self,
        samples: &[f32],
        channels: usize,
        sample_rate: u32,
        band_count: usize,
    ) -> Option<Vec<f32>> {
        if samples.is_empty() || channels == 0 || sample_rate == 0 || band_count == 0 {
            return None;
        }
        let clamped_bands = band_count.clamp(1, 128);
        let recreate = match &self.spectrum_dsp {
            Some(dsp) => dsp.band_count() != clamped_bands,
            None => true,
        };
        if recreate {
            self.spectrum_dsp = Some(StreamingDsp::new(256, clamped_bands));
        }
        let dsp = self.spectrum_dsp.as_mut()?;
        if !dsp.feed_f32(samples, channels, sample_rate) {
            return None;
        }
        let mut out = Vec::with_capacity(clamped_bands + 4);
        out.extend_from_slice(dsp.bands());
        out.push(dsp.bass());
        out.push(dsp.mid());
        out.push(dsp.treble());
        out.push(dsp.rms());
        Some(out)
    }
}

#[inline]
fn soft_limit_0891(x: f32) -> f32 {
    if !x.is_finite() {
        return 0.0;
    }
    let ax = x.abs();
    if ax <= 0.891 {
        x
    } else {
        const KNEE: f32 = 0.891;
        const CEIL: f32 = 0.999;
        const SPAN: f32 = CEIL - KNEE;
        (KNEE + SPAN * ((ax - KNEE) / SPAN).tanh()).copysign(x)
    }
}
