use std::f32::consts::PI;

const MIN_HZ: f64 = 40.0;
const MAX_HZ: f64 = 16_000.0;
const ATTACK: f32 = 0.65;
const RELEASE: f32 = 0.22;
const NOISE_FLOOR_DB: f64 = -60.0;
const NOISE_FLOOR_LINEAR: f32 = 1e-3;
const SILENCE_SNAP: f32 = 1e-5;
const INV_PCM16_SCALE: f32 = 1.0 / 32_768.0;
const LUFS_GATE_MEAN_SQ: f64 = 1e-5;
const LUFS_OFFSET_DB: f64 = -0.691;
const ONSET_RING_LEN: usize = 256;
const CROSSFEED_DELAY_CAP: usize = 64;
const CHROMA_WIN_LEN: usize = 768;
const CHROMA_MIDI_NOTES: usize = 36;

const KRUMHANSL_MAJOR: [f32; 12] = [6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88];
const KRUMHANSL_MINOR: [f32; 12] = [6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17];
const CAMELOT_MAJOR: [&str; 12] = ["8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B"];
const CAMELOT_MINOR: [&str; 12] = ["5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A"];
const KEY_MAJOR: [&str; 12] = ["C major", "C# major", "D major", "Eb major", "E major", "F major", "F# major", "G major", "Ab major", "A major", "Bb major", "B major"];
const KEY_MINOR: [&str; 12] = ["C minor", "C# minor", "D minor", "Eb minor", "E minor", "F minor", "F# minor", "G minor", "Ab minor", "A minor", "Bb minor", "B minor"];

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

/// Zero-allocation-per-window streaming real-FFT (packed N/2 complex Radix-2), perceptual band
/// aggregator, gated RMS-LUFS meter, spectral-flux beat/BPM tracker, precomputed 36-bin Goertzel
/// Camelot Key estimator, and 4x cubic true-peak meter.
pub struct StreamingDsp {
    fft_size: usize,
    band_count: usize,
    write_pos: usize,
    configured_sample_rate: u32,
    bass_end: usize,
    mid_end: usize,
    spectrum_only: bool,
    ring_buffer: Vec<f32>,
    hann_window: Vec<f32>,
    bit_reversed: Vec<usize>,
    twiddle_re: Vec<f32>,
    twiddle_im: Vec<f32>,
    unpack_re: Vec<f32>,
    unpack_im: Vec<f32>,
    fft_re: Vec<f32>,
    fft_im: Vec<f32>,
    mag_sq: Vec<f32>,
    prev_magnitudes: Vec<f32>,
    band_start_bin: Vec<usize>,
    band_end_bin: Vec<usize>,
    smoothed_bands: Vec<f32>,
    smoothed_bass: f32,
    smoothed_mid: f32,
    smoothed_treble: f32,
    smoothed_rms: f32,
    gated_mean_sq: f64,
    lufs: f32,
    beat_flux_avg: f32,
    beat_energy: f32,
    chroma: [f32; 12],
    chroma_ring: Vec<f32>,
    chroma_hann: Vec<f32>,
    chroma_coeffs: [f32; CHROMA_MIDI_NOTES],
    chroma_active_count: usize,
    chroma_pos: usize,
    chroma_decim_acc: f32,
    chroma_decim_count: usize,
    chroma_decim: usize,
    onset_ring: Vec<f32>,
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
    pub fn new(fft_size: usize, band_count: usize) -> Self { Self::with_mode(fft_size, band_count, false) }
    pub fn new_spectrum_only(fft_size: usize, band_count: usize) -> Self { Self::with_mode(fft_size, band_count, true) }

    fn with_mode(fft_size: usize, band_count: usize, spectrum_only: bool) -> Self {
        let fft_size = fft_size.next_power_of_two().clamp(64, 4096);
        let band_count = band_count.clamp(1, 128);
        let (half, c_n) = (fft_size / 2, fft_size / 2);
        let (c_half, log2_cn) = (c_n / 2, c_n.trailing_zeros());
        let bass_end = if band_count >= 3 { ((band_count as f32 * 0.30).round() as usize).clamp(1, band_count - 2) } else { 1 };
        let mid_end = if band_count >= 3 { ((band_count as f32 * 0.70).round() as usize).clamp(bass_end + 1, band_count - 1) } else { band_count };

        let chroma_hann = if spectrum_only {
            Vec::new()
        } else {
            let inv = 1.0 / CHROMA_WIN_LEN as f32;
            (0..CHROMA_WIN_LEN).map(|i| 0.5 - 0.5 * (2.0 * PI * i as f32 * inv).cos()).collect()
        };

        Self {
            fft_size, band_count, write_pos: 0, configured_sample_rate: 0, bass_end, mid_end, spectrum_only,
            ring_buffer: vec![0.0; fft_size],
            hann_window: (0..fft_size).map(|i| 0.5 - 0.5 * (2.0 * PI * i as f32 / fft_size as f32).cos()).collect(),
            bit_reversed: (0..c_n).map(|i| reverse_bits(i, log2_cn)).collect(),
            twiddle_re: (0..c_half).map(|k| (-2.0 * std::f64::consts::PI * k as f64 / c_n as f64).cos() as f32).collect(),
            twiddle_im: (0..c_half).map(|k| (-2.0 * std::f64::consts::PI * k as f64 / c_n as f64).sin() as f32).collect(),
            unpack_re: (0..=c_half).map(|k| (-2.0 * std::f64::consts::PI * k as f64 / fft_size as f64).cos() as f32).collect(),
            unpack_im: (0..=c_half).map(|k| (-2.0 * std::f64::consts::PI * k as f64 / fft_size as f64).sin() as f32).collect(),
            fft_re: vec![0.0; c_n],
            fft_im: vec![0.0; c_n],
            mag_sq: vec![0.0; half + 1],
            prev_magnitudes: vec![0.0; (fft_size / 6).max(4) + 1],
            band_start_bin: vec![1; band_count],
            band_end_bin: vec![1; band_count],
            smoothed_bands: vec![0.0; band_count],
            smoothed_bass: 0.0, smoothed_mid: 0.0, smoothed_treble: 0.0, smoothed_rms: 0.0,
            gated_mean_sq: -1.0, lufs: -70.0, beat_flux_avg: 0.0, beat_energy: 0.0,
            chroma: [0.0; 12],
            chroma_ring: if spectrum_only { Vec::new() } else { vec![0.0; CHROMA_WIN_LEN] },
            chroma_hann,
            chroma_coeffs: [0.0; CHROMA_MIDI_NOTES],
            chroma_active_count: 0,
            chroma_pos: 0, chroma_decim_acc: 0.0, chroma_decim_count: 0, chroma_decim: 12,
            onset_ring: if spectrum_only { Vec::new() } else { vec![0.0; ONSET_RING_LEN] },
            onset_write: 0, onset_count: 0, onset_bucket_flux: 0.0, onset_bucket_samples: 0, onset_hz: 50.0,
            tp_hist: [0.0; 3], tp_count: 0, peak_linear: 0.0,
        }
    }

    pub fn fft_size(&self) -> usize { self.fft_size }
    pub fn band_count(&self) -> usize { self.band_count }
    pub fn bands(&self) -> &[f32] { &self.smoothed_bands }
    pub fn bass(&self) -> f32 { self.smoothed_bass }
    pub fn mid(&self) -> f32 { self.smoothed_mid }
    pub fn treble(&self) -> f32 { self.smoothed_treble }
    pub fn rms(&self) -> f32 { self.smoothed_rms }
    pub fn lufs(&self) -> f32 { self.lufs }
    pub fn beat_energy(&self) -> f32 { self.beat_energy }

    pub fn snapshot(&self) -> SpectrumSnapshot {
        SpectrumSnapshot {
            bands: self.smoothed_bands.clone(), bass: self.smoothed_bass, mid: self.smoothed_mid,
            treble: self.smoothed_treble, rms: self.smoothed_rms, lufs: self.lufs, beat_energy: self.beat_energy,
        }
    }

    pub fn reset(&mut self) {
        self.ring_buffer.fill(0.0);
        self.prev_magnitudes.fill(0.0);
        self.smoothed_bands.fill(0.0);
        self.chroma.fill(0.0);
        self.chroma_ring.fill(0.0);
        self.onset_ring.fill(0.0);
        self.tp_hist.fill(0.0);
        (self.write_pos, self.chroma_pos, self.chroma_decim_count, self.onset_write, self.onset_count, self.onset_bucket_samples, self.tp_count) = (0, 0, 0, 0, 0, 0, 0);
        (self.smoothed_bass, self.smoothed_mid, self.smoothed_treble, self.smoothed_rms) = (0.0, 0.0, 0.0, 0.0);
        (self.gated_mean_sq, self.lufs, self.beat_flux_avg, self.beat_energy) = (-1.0, -70.0, 0.0, 0.0);
        (self.chroma_decim_acc, self.onset_bucket_flux, self.peak_linear) = (0.0, 0.0, 0.0);
    }

    #[inline(always)]
    fn track_true_peak(&mut self, sample: f32) {
        self.peak_linear = self.peak_linear.max(sample.abs());
        if self.tp_count >= 3 {
            let [x0, x1, x2] = self.tp_hist;
            let x3 = sample;
            let a = -0.5 * x0 + 1.5 * x1 - 1.5 * x2 + 0.5 * x3;
            let b = x0 - 2.5 * x1 + 2.0 * x2 - 0.5 * x3;
            let c = -0.5 * x0 + 0.5 * x2;
            for &t in &[0.25f32, 0.5f32, 0.75f32] {
                self.peak_linear = self.peak_linear.max((((a * t + b) * t + c) * t + x1).abs());
            }
            self.tp_hist = [x1, x2, x3];
        } else {
            self.tp_hist[self.tp_count as usize] = sample;
            self.tp_count += 1;
        }
    }

    #[inline(always)]
    fn push_mono_sample(&mut self, mono_s: f32, sample_rate: u32, analyzed: &mut bool) {
        if !self.spectrum_only {
            self.track_true_peak(mono_s);
            self.feed_chroma_sample(mono_s);
        }
        self.ring_buffer[self.write_pos] = mono_s;
        self.write_pos += 1;
        if self.write_pos == self.fft_size {
            self.analyze_window(sample_rate);
            self.write_pos = 0;
            *analyzed = true;
        }
    }

    fn feed_pcm<T: Copy>(&mut self, samples: &[T], channels: usize, sample_rate: u32, to_f32: impl Fn(T) -> f32) -> bool {
        if samples.is_empty() || channels == 0 || sample_rate == 0 { return false; }
        self.ensure_configured(sample_rate);
        let frames = samples.len() / channels;
        if frames == 0 { return false; }
        let mut analyzed = false;
        if channels == 1 {
            for &raw in &samples[..frames] {
                let s = to_f32(raw);
                self.push_mono_sample(if s.is_finite() { s } else { 0.0 }, sample_rate, &mut analyzed);
            }
        } else if channels == 2 {
            for pair in samples[..frames * 2].chunks_exact(2) {
                let (l, r) = (to_f32(pair[0]), to_f32(pair[1]));
                let lf = if l.is_finite() { if !self.spectrum_only { self.peak_linear = self.peak_linear.max(l.abs()); } l } else { 0.0 };
                let rf = if r.is_finite() { if !self.spectrum_only { self.peak_linear = self.peak_linear.max(r.abs()); } r } else { 0.0 };
                self.push_mono_sample((lf + rf) * 0.5, sample_rate, &mut analyzed);
            }
        } else {
            let inv_ch = 1.0 / channels as f32;
            for ch_slice in samples[..frames * channels].chunks_exact(channels) {
                let mut mono = 0.0f32;
                for &raw in ch_slice {
                    let s = to_f32(raw);
                    if s.is_finite() {
                        if !self.spectrum_only { self.peak_linear = self.peak_linear.max(s.abs()); }
                        mono += s;
                    }
                }
                self.push_mono_sample(mono * inv_ch, sample_rate, &mut analyzed);
            }
        }
        analyzed
    }

    pub fn feed_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32) -> bool { self.feed_pcm(samples, channels, sample_rate, |s| s) }
    pub fn feed_i16(&mut self, samples: &[i16], channels: usize, sample_rate: u32) -> bool { self.feed_pcm(samples, channels, sample_rate, |s| s as f32 * INV_PCM16_SCALE) }

    #[inline(always)]
    fn feed_chroma_sample(&mut self, sample: f32) {
        self.chroma_decim_acc += sample;
        self.chroma_decim_count += 1;
        if self.chroma_decim_count >= self.chroma_decim {
            self.chroma_ring[self.chroma_pos] = self.chroma_decim_acc / self.chroma_decim as f32;
            self.chroma_decim_acc = 0.0;
            self.chroma_decim_count = 0;
            self.chroma_pos += 1;
            if self.chroma_pos == CHROMA_WIN_LEN {
                self.update_chroma_goertzel();
                self.chroma_pos = 0;
            }
        }
    }

    fn update_chroma_goertzel(&mut self) {
        let active = self.chroma_active_count;
        if active == 0 || self.chroma_ring.len() < CHROMA_WIN_LEN { return; }
        let mut windowed = [0.0f32; CHROMA_WIN_LEN];
        for i in 0..CHROMA_WIN_LEN { windowed[i] = self.chroma_ring[i] * self.chroma_hann[i]; }
        let mut frame = [0.0f32; 12];
        let mut m = 0usize;
        while m + 4 <= active {
            let c = [self.chroma_coeffs[m], self.chroma_coeffs[m + 1], self.chroma_coeffs[m + 2], self.chroma_coeffs[m + 3]];
            let (mut q1, mut q2) = ([0.0f32; 4], [0.0f32; 4]);
            for &x in &windowed {
                for k in 0..4 { let q0 = c[k] * q1[k] - q2[k] + x; q2[k] = q1[k]; q1[k] = q0; }
            }
            for k in 0..4 { frame[(m + k) % 12] += (q1[k] * q1[k] + q2[k] * q2[k] - q1[k] * q2[k] * c[k]).max(0.0); }
            m += 4;
        }
        while m < active {
            let coeff = self.chroma_coeffs[m];
            let (mut q1, mut q2) = (0.0f32, 0.0f32);
            for &x in &windowed { let q0 = coeff * q1 - q2 + x; q2 = q1; q1 = q0; }
            frame[m % 12] += (q1 * q1 + q2 * q2 - q1 * q2 * coeff).max(0.0);
            m += 1;
        }
        for pc in 0..12 { self.chroma[pc] = self.chroma[pc] * 0.96 + frame[pc]; }
    }

    pub fn camelot_and_musical_key(&self) -> (&'static str, &'static str) {
        if self.chroma.iter().sum::<f32>() <= 1e-8 { return ("8A", "A minor"); }
        let (mut best_corr, mut best_cam, mut best_mus) = (-2.0f32, "8A", "A minor");
        for root in 0..12 {
            for (profile, cam, mus) in [(&KRUMHANSL_MAJOR, CAMELOT_MAJOR[root], KEY_MAJOR[root]), (&KRUMHANSL_MINOR, CAMELOT_MINOR[root], KEY_MINOR[root])] {
                let c = pearson_key_corr(&self.chroma, root, profile);
                if c > best_corr { (best_corr, best_cam, best_mus) = (c, cam, mus); }
            }
        }
        (best_cam, best_mus)
    }

    pub fn camelot_key(&self) -> &'static str { self.camelot_and_musical_key().0 }

    pub fn bpm_estimate(&self) -> f32 {
        let m = self.onset_count.min(self.onset_ring.len());
        if m < 40 || self.onset_hz <= 1.0 { return 0.0; }
        let mut seq = [0.0f32; ONSET_RING_LEN];
        let start = if self.onset_count >= ONSET_RING_LEN { self.onset_write } else { 0 };
        let mut sum = 0.0f32;
        for i in 0..m { let v = self.onset_ring[(start + i) % ONSET_RING_LEN]; seq[i] = v; sum += v; }
        let mean = sum / m as f32;
        let mut var = 0.0f32;
        for x in &mut seq[..m] { *x -= mean; var += *x * *x; }
        if var <= 1e-6 { return 0.0; }
        let min_lag = ((60.0 * self.onset_hz / 185.0).round() as usize).max(2);
        let max_lag = ((60.0 * self.onset_hz / 60.0).round() as usize).min(m / 2);
        if max_lag <= min_lag { return 0.0; }

        let mut scores = [0.0f32; ONSET_RING_LEN];
        let (mut best_lag, mut best_score) = (min_lag, f32::NEG_INFINITY);
        for lag in min_lag..=max_lag {
            let count = m - lag;
            let acc: f32 = seq[..count].iter().zip(&seq[lag..m]).map(|(a, b)| a * b).sum();
            let ratio = ((60.0 * self.onset_hz / lag as f32) / 120.0).ln() / 0.65;
            let weighted = (acc / count as f32) * (-0.5 * ratio * ratio).exp();
            scores[lag] = weighted;
            if weighted > best_score { (best_score, best_lag) = (weighted, lag); }
        }
        if best_score <= 0.0 { return 0.0; }
        let refined = if best_lag > min_lag && best_lag < max_lag {
            let (y0, y1, y2) = (scores[best_lag - 1], scores[best_lag], scores[best_lag + 1]);
            let denom = y0 - 2.0 * y1 + y2;
            if denom.abs() > 1e-12 { best_lag as f32 + (0.5 * (y0 - y2) / denom).clamp(-0.5, 0.5) } else { best_lag as f32 }
        } else { best_lag as f32 };
        (60.0 * self.onset_hz / refined).clamp(60.0, 190.0)
    }

    pub fn true_peak_db(&self) -> f32 {
        if self.peak_linear <= 1e-6 || !self.peak_linear.is_finite() { -96.0 } else { (20.0 * self.peak_linear.log10()).clamp(-96.0, 12.0) }
    }

    fn ensure_configured(&mut self, sample_rate: u32) {
        if sample_rate == self.configured_sample_rate { return; }
        self.configured_sample_rate = sample_rate;
        let max_hz = MAX_HZ.min(sample_rate as f64 * 0.48).max(MIN_HZ + 1.0);
        let min_hz = MIN_HZ.min(max_hz * 0.5);
        let (ratio, max_bin) = (max_hz / min_hz, self.fft_size / 2);
        for b in 0..self.band_count {
            let lo = ((min_hz * ratio.powf(b as f64 / self.band_count as f64) * self.fft_size as f64 / sample_rate as f64).floor() as usize).clamp(1, max_bin);
            let hi = ((min_hz * ratio.powf((b + 1) as f64 / self.band_count as f64) * self.fft_size as f64 / sample_rate as f64).ceil() as usize).clamp(lo, max_bin);
            (self.band_start_bin[b], self.band_end_bin[b]) = (lo, hi);
        }
        if !self.spectrum_only {
            self.chroma_decim = (sample_rate / 4_000).clamp(1, 24) as usize;
            let chroma_sr = sample_rate as f64 / self.chroma_decim as f64;
            let (mut freq, nyquist, mut active) = (130.81278265029932f64, chroma_sr * 0.45, 0usize);
            for slot in 0..CHROMA_MIDI_NOTES {
                if freq < nyquist && chroma_sr > 200.0 {
                    self.chroma_coeffs[slot] = (2.0 * (2.0 * std::f64::consts::PI * freq / chroma_sr).cos()) as f32;
                    active = slot + 1;
                } else {
                    self.chroma_coeffs[slot] = 0.0;
                }
                freq *= 1.0594630943592953;
            }
            self.chroma_active_count = active;
        }
    }

    fn analyze_window(&mut self, sample_rate: u32) {
        let (n, c_n) = (self.fft_size, self.fft_size / 2);
        let mut sum_sq = 0.0f64;
        for i in 0..c_n {
            let (e_raw, o_raw) = (self.ring_buffer[i * 2], self.ring_buffer[i * 2 + 1]);
            sum_sq += (e_raw as f64) * (e_raw as f64) + (o_raw as f64) * (o_raw as f64);
            let dst = self.bit_reversed[i];
            self.fft_re[dst] = e_raw * self.hann_window[i * 2];
            self.fft_im[dst] = o_raw * self.hann_window[i * 2 + 1];
        }

        let (mut half_size, mut step) = (1usize, c_n >> 1);
        while half_size < c_n {
            let size = half_size << 1;
            for start in (0..c_n).step_by(size) {
                let mut tw = 0usize;
                for k in 0..half_size {
                    let (a, b) = (start + k, start + k + half_size);
                    let (w_re, w_im, b_re, b_im) = (self.twiddle_re[tw], self.twiddle_im[tw], self.fft_re[b], self.fft_im[b]);
                    let (t_re, t_im) = (b_re * w_re - b_im * w_im, b_re * w_im + b_im * w_re);
                    let (a_re, a_im) = (self.fft_re[a], self.fft_im[a]);
                    (self.fft_re[b], self.fft_im[b]) = (a_re - t_re, a_im - t_im);
                    (self.fft_re[a], self.fft_im[a]) = (a_re + t_re, a_im + t_im);
                    tw += step;
                }
            }
            half_size = size;
            step >>= 1;
        }

        // Unpack N/2 complex spectrum -> N-point real-FFT magnitudes squared
        let mag_scale = 4.0 / n as f32;
        let mag_scale_sq = mag_scale * mag_scale;
        let (dc, nyq) = (self.fft_re[0] + self.fft_im[0], self.fft_re[0] - self.fft_im[0]);
        self.mag_sq[0] = dc * dc * mag_scale_sq;
        self.mag_sq[c_n] = nyq * nyq * mag_scale_sq;
        let half_cn = c_n / 2;
        for k in 1..half_cn {
            let (zr_k, zi_k, zr_m, zi_m) = (self.fft_re[k], self.fft_im[k], self.fft_re[c_n - k], self.fft_im[c_n - k]);
            let (xr, xi) = ((zr_k + zr_m) * 0.5, (zi_k - zi_m) * 0.5);
            let (yr, yi) = ((zi_k + zi_m) * 0.5, (zr_m - zr_k) * 0.5);
            let (w_re, w_im) = (self.unpack_re[k], self.unpack_im[k]);
            let (tr, ti) = (yr * w_re - yi * w_im, yr * w_im + yi * w_re);
            let (r1, i1, r2, i2) = (xr + tr, xi + ti, xr - tr, -(xi - ti));
            self.mag_sq[k] = (r1 * r1 + i1 * i1) * mag_scale_sq;
            self.mag_sq[c_n - k] = (r2 * r2 + i2 * i2) * mag_scale_sq;
        }
        let (xm_r, xm_i) = (self.fft_re[half_cn], self.fft_im[half_cn]);
        self.mag_sq[half_cn] = (xm_r * xm_r + xm_i * xm_i) * mag_scale_sq;

        if !self.spectrum_only {
            let flux_end = (n / 6).max(4);
            let mut positive_flux = 0.0f32;
            for k in 1..=flux_end {
                let mag = self.mag_sq[k].sqrt();
                positive_flux += (mag - self.prev_magnitudes[k]).max(0.0);
                self.prev_magnitudes[k] = mag;
            }
            let bucket_target = (((sample_rate as f32 / 50.0) / n as f32).round().max(1.0) as usize) * n;
            self.onset_hz = sample_rate as f32 / bucket_target as f32;
            self.onset_bucket_flux += positive_flux;
            self.onset_bucket_samples += n;
            if self.onset_bucket_samples >= bucket_target {
                self.onset_ring[self.onset_write] = self.onset_bucket_flux;
                self.onset_write = (self.onset_write + 1) % ONSET_RING_LEN;
                self.onset_count = self.onset_count.saturating_add(1);
                (self.onset_bucket_flux, self.onset_bucket_samples) = (0.0, 0);
            }
            self.beat_flux_avg = self.beat_flux_avg * 0.88 + positive_flux * 0.12;
            let norm_flux = if self.beat_flux_avg > 1e-4 { ((positive_flux / (self.beat_flux_avg * 1.85)) - 0.35).clamp(0.0, 1.0) } else { 0.0 };
            self.beat_energy = smooth_val(self.beat_energy, norm_flux);
        }

        let (mut sq_acc, mut cnt_acc) = ([0.0f64; 3], [0usize; 3]);
        for b in 0..self.band_count {
            let peak_sq = self.mag_sq[self.band_start_bin[b]..=self.band_end_bin[b]].iter().copied().fold(0.0f32, f32::max);
            let target = mag_sq_to_unit(peak_sq);
            self.smoothed_bands[b] = smooth_val(self.smoothed_bands[b], target);
            let sq = (target as f64) * (target as f64);
            if self.band_count == 1 {
                for slot in 0..3 { sq_acc[slot] += sq; cnt_acc[slot] += 1; }
            } else if self.band_count == 2 {
                let s = usize::from(b != 0) * 2;
                sq_acc[s] += sq; cnt_acc[s] += 1;
                sq_acc[1] += sq; cnt_acc[1] += 1;
            } else {
                let s = if b < self.bass_end { 0 } else if b < self.mid_end { 1 } else { 2 };
                sq_acc[s] += sq; cnt_acc[s] += 1;
            }
        }
        let rms_band = |i: usize| if cnt_acc[i] > 0 { (sq_acc[i] / cnt_acc[i] as f64).sqrt() as f32 } else { 0.0 };
        self.smoothed_bass = smooth_val(self.smoothed_bass, rms_band(0));
        self.smoothed_mid = smooth_val(self.smoothed_mid, rms_band(1));
        self.smoothed_treble = smooth_val(self.smoothed_treble, rms_band(2));

        let block_mean_sq = sum_sq / n as f64;
        self.smoothed_rms = smooth_val(self.smoothed_rms, block_mean_sq.sqrt().clamp(0.0, 1.0) as f32);
        if !self.spectrum_only && block_mean_sq > LUFS_GATE_MEAN_SQ {
            let alpha = 1.0 - (-(n as f64 / sample_rate as f64) / 3.0).exp();
            self.gated_mean_sq = if self.gated_mean_sq < 0.0 { block_mean_sq } else { self.gated_mean_sq + (block_mean_sq - self.gated_mean_sq) * alpha };
            self.lufs = (LUFS_OFFSET_DB + 10.0 * self.gated_mean_sq.log10()).clamp(-70.0, 0.0) as f32;
        }
    }
}

#[derive(Clone, Copy, Debug)]
struct Biquad { b0: f64, b1: f64, b2: f64, a1: f64, a2: f64, z1: f64, z2: f64 }

impl Biquad {
    const fn identity() -> Self { Self { b0: 1.0, b1: 0.0, b2: 0.0, a1: 0.0, a2: 0.0, z1: 0.0, z2: 0.0 } }
    fn reset(&mut self) { self.z1 = 0.0; self.z2 = 0.0; }
    fn set_lp_hp(&mut self, cutoff_hz: f64, sample_rate: u32, q: f64, highpass: bool) {
        let sr = sample_rate as f64;
        let (sin_w0, cos_w0) = (2.0 * std::f64::consts::PI * cutoff_hz.clamp(20.0, sr * 0.45) / sr).sin_cos();
        let (alpha, sign) = (sin_w0 / (2.0 * q), if highpass { 1.0 } else { -1.0 });
        let inv_a0 = 1.0 / (1.0 + alpha);
        self.b0 = ((1.0 + sign * cos_w0) * 0.5) * inv_a0;
        self.b1 = -(sign + cos_w0) * inv_a0;
        self.b2 = self.b0;
        self.a1 = (-2.0 * cos_w0) * inv_a0;
        self.a2 = (1.0 - alpha) * inv_a0;
    }
    #[inline(always)]
    fn process(&mut self, x: f64) -> f64 {
        let y = self.b0 * x + self.z1;
        self.z1 = self.b1 * x - self.a1 * y + self.z2;
        self.z2 = self.b2 * x - self.a2 * y;
        y
    }
}

#[derive(Clone, Copy, Debug)]
struct StereoBiquad { b0: f64, b1: f64, b2: f64, a1: f64, a2: f64, z1: [f64; 2], z2: [f64; 2] }

impl StereoBiquad {
    const fn identity() -> Self { Self { b0: 1.0, b1: 0.0, b2: 0.0, a1: 0.0, a2: 0.0, z1: [0.0; 2], z2: [0.0; 2] } }
    fn reset(&mut self) { self.z1 = [0.0; 2]; self.z2 = [0.0; 2]; }
    fn set_peaking(&mut self, freq_hz: f64, sr: u32, q: f64, db: f64) {
        let (a, (sin_w0, cos_w0)) = (10.0f64.powf(db / 40.0), (2.0 * std::f64::consts::PI * freq_hz.clamp(10.0, sr as f64 * 0.45) / sr as f64).sin_cos());
        let alpha = sin_w0 / (2.0 * q);
        let inv_a0 = 1.0 / (1.0 + alpha / a);
        (self.b0, self.b1, self.b2, self.a1, self.a2) = ((1.0 + alpha * a) * inv_a0, (-2.0 * cos_w0) * inv_a0, (1.0 - alpha * a) * inv_a0, (-2.0 * cos_w0) * inv_a0, (1.0 - alpha / a) * inv_a0);
    }
    fn set_shelf(&mut self, freq_hz: f64, sr: u32, db: f64, high: bool) {
        let (a, (sin_w0, cos_w0)) = (10.0f64.powf(db / 40.0), (2.0 * std::f64::consts::PI * freq_hz.clamp(10.0, sr as f64 * 0.45) / sr as f64).sin_cos());
        let (sa, ap1, am1, s) = ((2.0 * a).sqrt() * sin_w0, a + 1.0, a - 1.0, if high { -1.0 } else { 1.0 });
        let inv_a0 = 1.0 / (ap1 + s * am1 * cos_w0 + sa);
        (self.b0, self.b1, self.b2) = ((a * (ap1 - s * am1 * cos_w0 + sa)) * inv_a0, (2.0 * s * a * (am1 - s * ap1 * cos_w0)) * inv_a0, (a * (ap1 - s * am1 * cos_w0 - sa)) * inv_a0);
        (self.a1, self.a2) = ((-2.0 * s * (am1 + s * ap1 * cos_w0)) * inv_a0, (ap1 + s * am1 * cos_w0 - sa) * inv_a0);
    }
    fn set_lowpass(&mut self, freq_hz: f64, sr: u32, q: f64) {
        let mut tmp = Biquad::identity();
        tmp.set_lp_hp(freq_hz, sr, q, false);
        (self.b0, self.b1, self.b2, self.a1, self.a2) = (tmp.b0, tmp.b1, tmp.b2, tmp.a1, tmp.a2);
    }
    #[inline(always)]
    fn process(&mut self, l: f64, r: f64) -> (f64, f64) {
        let yl = self.b0 * l + self.z1[0];
        let yr = self.b0 * r + self.z1[1];
        self.z1 = [self.b1 * l - self.a1 * yl + self.z2[0], self.b1 * r - self.a1 * yr + self.z2[1]];
        self.z2 = [self.b2 * l - self.a2 * yl, self.b2 * r - self.a2 * yr];
        (yl, yr)
    }
}

struct SingCrossfeedStage {
    sample_rate: u32,
    side_hp_190_a: Biquad, side_hp_190_b: Biquad, vocal_hp_250: Biquad, vocal_lp_4200: Biquad,
    xf_lp: StereoBiquad,
    delay_l: [f32; CROSSFEED_DELAY_CAP], delay_r: [f32; CROSSFEED_DELAY_CAP],
    delay_pos: usize, delay_samples: usize,
}

impl SingCrossfeedStage {
    const fn new() -> Self {
        Self {
            sample_rate: 0, side_hp_190_a: Biquad::identity(), side_hp_190_b: Biquad::identity(),
            vocal_hp_250: Biquad::identity(), vocal_lp_4200: Biquad::identity(), xf_lp: StereoBiquad::identity(),
            delay_l: [0.0; CROSSFEED_DELAY_CAP], delay_r: [0.0; CROSSFEED_DELAY_CAP], delay_pos: 0, delay_samples: 14,
        }
    }
    fn reset_vocal(&mut self) { self.side_hp_190_a.reset(); self.side_hp_190_b.reset(); self.vocal_hp_250.reset(); self.vocal_lp_4200.reset(); }
    fn reset_crossfeed(&mut self) { self.xf_lp.reset(); self.delay_l.fill(0.0); self.delay_r.fill(0.0); self.delay_pos = 0; }
    fn reset(&mut self) { self.reset_vocal(); self.reset_crossfeed(); }
    fn configure(&mut self, sample_rate: u32) -> bool {
        if self.sample_rate == sample_rate { return false; }
        self.sample_rate = sample_rate;
        let q = std::f64::consts::FRAC_1_SQRT_2;
        self.side_hp_190_a.set_lp_hp(190.0, sample_rate, q, true);
        (self.side_hp_190_b.b0, self.side_hp_190_b.b1, self.side_hp_190_b.b2, self.side_hp_190_b.a1, self.side_hp_190_b.a2) = (self.side_hp_190_a.b0, self.side_hp_190_a.b1, self.side_hp_190_a.b2, self.side_hp_190_a.a1, self.side_hp_190_a.a2);
        self.vocal_hp_250.set_lp_hp(250.0, sample_rate, q, true);
        self.vocal_lp_4200.set_lp_hp(4200.0, sample_rate, q, false);
        self.xf_lp.set_lowpass(700.0, sample_rate, q);
        self.delay_samples = ((sample_rate as f32 * 0.0003).round() as usize).clamp(1, CROSSFEED_DELAY_CAP - 1);
        self.reset();
        true
    }
    #[inline(always)]
    fn apply_sing(&mut self, mid: f64, side: f64, vc: f64) -> (f64, f64) {
        let side_hi = self.side_hp_190_b.process(self.side_hp_190_a.process(side));
        let mid_out = if vc > 0.0 { mid - vc * 0.92 * self.vocal_lp_4200.process(self.vocal_hp_250.process(mid)) } else { mid };
        (mid_out, side_hi)
    }
    #[inline(always)]
    fn apply_crossfeed(&mut self, l: f32, r: f32, direct_gain: f32, cross_gain: f32) -> (f32, f32) {
        let read_idx = (self.delay_pos + CROSSFEED_DELAY_CAP - self.delay_samples) & (CROSSFEED_DELAY_CAP - 1);
        let (l_del, r_del) = (self.delay_l[read_idx], self.delay_r[read_idx]);
        (self.delay_l[self.delay_pos], self.delay_r[self.delay_pos]) = (l, r);
        self.delay_pos = (self.delay_pos + 1) & (CROSSFEED_DELAY_CAP - 1);
        let (xf_l, xf_r) = self.xf_lp.process(l_del as f64, r_del as f64);
        (l * direct_gain + (xf_r as f32) * cross_gain, r * direct_gain + (xf_l as f32) * cross_gain)
    }
}

pub struct VocalCrossfeedProcessor { stage: SingCrossfeedStage, prev_xf_active: bool }
impl Default for VocalCrossfeedProcessor { fn default() -> Self { Self::new() } }
impl VocalCrossfeedProcessor {
    pub const fn new() -> Self { Self { stage: SingCrossfeedStage::new(), prev_xf_active: false } }
    pub fn reset(&mut self) { self.stage.reset(); self.prev_xf_active = false; }
    pub fn process_interleaved_f32(&mut self, samples: &mut [f32], sample_rate: u32, vocal_cut: f32, crossfeed: f32) {
        if samples.len() < 2 || sample_rate < 8_000 { return; }
        self.stage.configure(sample_rate);
        let (vc, xf) = (clamp_unit(vocal_cut) as f64, clamp_unit(crossfeed));
        let xf_active = xf > 0.0;
        if !xf_active && self.prev_xf_active { self.stage.reset_crossfeed(); }
        self.prev_xf_active = xf_active;
        let (direct_gain, cross_gain) = (1.0 - xf * 0.18, xf * 0.38);
        for frame in samples.chunks_exact_mut(2) {
            let (l, r) = (if frame[0].is_finite() { frame[0] as f64 } else { 0.0 }, if frame[1].is_finite() { frame[1] as f64 } else { 0.0 });
            let (mid_out, side_hi) = self.stage.apply_sing(0.5 * (l + r), 0.5 * (l - r), vc);
            let (mut lo, mut ro) = ((mid_out + side_hi) as f32, (mid_out - side_hi) as f32);
            if xf_active { (lo, ro) = self.stage.apply_crossfeed(lo, ro, direct_gain, cross_gain); }
            (frame[0], frame[1]) = (soft_clip(lo), soft_clip(ro));
        }
    }
}

#[inline(always)] fn clamp_unit(v: f32) -> f32 { if v.is_finite() { v.clamp(0.0, 1.0) } else { 0.0 } }
#[inline] fn soft_clip(x: f32) -> f32 { if !x.is_finite() { 0.0 } else { let ax = x.abs(); if ax <= 0.85 { x } else { let ex = ax - 0.85; (0.85 + 0.15 * (ex / (0.15 + ex))).copysign(x) } } }

#[inline]
fn pearson_key_corr(chroma: &[f32; 12], root: usize, profile: &[f32; 12]) -> f32 {
    let (mut sx, mut sy) = (0.0f32, 0.0f32);
    for i in 0..12 { sx += chroma[(root + i) % 12]; sy += profile[i]; }
    let (mx, my) = (sx * (1.0 / 12.0), sy * (1.0 / 12.0));
    let (mut num, mut dx, mut dy) = (0.0f32, 0.0f32, 0.0f32);
    for i in 0..12 { let (a, b) = (chroma[(root + i) % 12] - mx, profile[i] - my); num += a * b; dx += a * a; dy += b * b; }
    let denom = (dx * dy).sqrt();
    if denom > 1e-12 { num / denom } else { -1.0 }
}

#[inline]
fn mag_sq_to_unit(mag_sq: f32) -> f32 {
    if !mag_sq.is_finite() || mag_sq <= NOISE_FLOOR_LINEAR * NOISE_FLOOR_LINEAR { return 0.0; }
    (((10.0 * (mag_sq as f64).log10() - NOISE_FLOOR_DB) / -NOISE_FLOOR_DB) as f32).clamp(0.0, 1.0)
}

#[inline]
fn smooth_val(current: f32, target: f32) -> f32 {
    let safe = clamp_unit(target);
    let next = current + (if safe >= current { ATTACK } else { RELEASE }) * (safe - current);
    if next < SILENCE_SNAP { 0.0 } else { next.clamp(0.0, 1.0) }
}

fn reverse_bits(mut v: usize, bits: u32) -> usize {
    let mut r = 0usize;
    for _ in 0..bits { r = (r << 1) | (v & 1); v >>= 1; }
    r
}

pub fn analyze_pcm_frame(samples: &[f32], sample_rate: u32, band_count: usize) -> SpectrumSnapshot {
    let mut dsp = StreamingDsp::new(256, band_count);
    let _ = dsp.feed_f32(samples, 1, sample_rate);
    dsp.snapshot()
}

pub const STUDIO_EQ_BAND_COUNT: usize = 10;
pub const STUDIO_BAND_CENTRES_HZ: [f64; STUDIO_EQ_BAND_COUNT] = [31.25, 62.5, 125.0, 250.0, 500.0, 1000.0, 2000.0, 4000.0, 8000.0, 16000.0];

pub struct StudioDspChain {
    eq: [StereoBiquad; STUDIO_EQ_BAND_COUNT],
    band_gains_db: [f32; STUDIO_EQ_BAND_COUNT],
    active_bands: [usize; STUDIO_EQ_BAND_COUNT],
    active_band_count: usize,
    active_band_mask: u16,
    eq_was_enabled: bool,
    mono120_b0: f64, mono120_a1: f64, mono120_state: [f64; 4],
    configured_warmth: f32,
    low_shelf: StereoBiquad, high_shelf: StereoBiquad,
    ls_active: bool, hs_active: bool,
    sing_xf: SingCrossfeedStage,
    prev_w_active: bool, prev_vc_active: bool, prev_xf_active: bool,
    spectrum_dsp: Option<StreamingDsp>,
}

impl Default for StudioDspChain { fn default() -> Self { Self::new() } }

impl StudioDspChain {
    pub const fn new() -> Self {
        Self {
            eq: [StereoBiquad::identity(); STUDIO_EQ_BAND_COUNT], band_gains_db: [0.0; STUDIO_EQ_BAND_COUNT],
            active_bands: [0; STUDIO_EQ_BAND_COUNT], active_band_count: 0, active_band_mask: 0, eq_was_enabled: false,
            mono120_b0: 1.0, mono120_a1: 0.0, mono120_state: [0.0; 4], configured_warmth: -1.0,
            low_shelf: StereoBiquad::identity(), high_shelf: StereoBiquad::identity(), ls_active: false, hs_active: false,
            sing_xf: SingCrossfeedStage::new(), prev_w_active: false, prev_vc_active: false, prev_xf_active: false, spectrum_dsp: None,
        }
    }

    pub fn reset(&mut self) {
        for band in &mut self.eq { band.reset(); }
        self.band_gains_db.fill(0.0);
        (self.active_band_count, self.active_band_mask, self.eq_was_enabled, self.configured_warmth) = (0, 0, false, -1.0);
        self.mono120_state = [0.0; 4];
        self.low_shelf.reset(); self.high_shelf.reset();
        (self.ls_active, self.hs_active) = (false, false);
        self.sing_xf.reset();
        (self.prev_w_active, self.prev_vc_active, self.prev_xf_active) = (false, false, false);
        if let Some(dsp) = &mut self.spectrum_dsp { dsp.reset(); }
    }

    fn configure_sample_rate(&mut self, sample_rate: u32) -> bool {
        if !self.sing_xf.configure(sample_rate) { return false; }
        let sr = sample_rate as f64;
        let k = (std::f64::consts::PI * 120.0f64.min(sr * 0.45) / sr).tan();
        (self.mono120_b0, self.mono120_a1, self.mono120_state, self.configured_warmth) = (1.0 / (1.0 + k), (1.0 - k) / (1.0 + k), [0.0; 4], -1.0);
        for band in &mut self.eq { band.reset(); }
        true
    }

    #[allow(clippy::too_many_arguments)]
    pub fn process_interleaved_f32(&mut self, samples: &mut [f32], sample_rate: u32, bands_db: &[f32], preamp_db: f32, spatial_width: f32, bass_warmth: f32, vocal_cut: f32, crossfeed_strength: f32, eq_enabled: bool) {
        if samples.len() < 2 || sample_rate < 8_000 { return; }
        let sr_changed = self.configure_sample_rate(sample_rate);
        let (w, warmth, vc, xf) = (clamp_unit(spatial_width), clamp_unit(bass_warmth), clamp_unit(vocal_cut), clamp_unit(crossfeed_strength));
        let preamp_linear = if eq_enabled && preamp_db.is_finite() && preamp_db != 0.0 { 10.0f64.powf(preamp_db.clamp(-12.0, 12.0) as f64 / 20.0) } else { 1.0 };

        if eq_enabled {
            let (eq_q, nyquist_guard) = (1.0 / (2.0 * (0.5 * 2.0f64.ln()).sinh()), 0.45 * sample_rate as f64);
            let mut dirty = sr_changed || !self.eq_was_enabled;
            for b in 0..STUDIO_EQ_BAND_COUNT {
                let g = bands_db.get(b).copied().filter(|v| v.is_finite()).map_or(0.0, |v| v.clamp(-12.0, 12.0));
                if sr_changed || !self.eq_was_enabled || (g - self.band_gains_db[b]).abs() > 1e-6 {
                    self.band_gains_db[b] = g;
                    let bit = 1u16 << b;
                    if g != 0.0 && STUDIO_BAND_CENTRES_HZ[b] < nyquist_guard {
                        self.eq[b].set_peaking(STUDIO_BAND_CENTRES_HZ[b], sample_rate, eq_q, g as f64);
                        self.active_band_mask |= bit;
                    } else {
                        if (self.active_band_mask & bit) != 0 { self.eq[b].reset(); }
                        self.active_band_mask &= !bit;
                    }
                    dirty = true;
                }
            }
            if dirty {
                let mut n = 0;
                for b in 0..STUDIO_EQ_BAND_COUNT { if (self.active_band_mask & (1u16 << b)) != 0 { self.active_bands[n] = b; n += 1; } }
                self.active_band_count = n;
            }
            self.eq_was_enabled = true;
        } else if self.eq_was_enabled {
            for band in &mut self.eq { band.reset(); }
            self.band_gains_db.fill(0.0);
            (self.active_band_count, self.active_band_mask, self.eq_was_enabled) = (0, 0, false);
        }

        if sr_changed || (warmth - self.configured_warmth).abs() > 1e-6 {
            self.configured_warmth = warmth;
            if warmth <= 0.0 {
                self.low_shelf.reset(); self.high_shelf.reset(); (self.ls_active, self.hs_active) = (false, false);
            } else {
                self.low_shelf.set_shelf(85.0f64.min(sample_rate as f64 * 0.45), sample_rate, warmth as f64 * 4.5, false);
                self.ls_active = true;
                self.hs_active = 10_000.0 < sample_rate as f64 * 0.45;
                if self.hs_active { self.high_shelf.set_shelf(10_000.0, sample_rate, warmth as f64 * 2.5, true); } else { self.high_shelf.reset(); }
            }
        }

        let (w_active, vc_active, xf_active) = (w > 0.0, vc > 0.0, xf > 0.0);
        if !w_active && self.prev_w_active { self.mono120_state = [0.0; 4]; }
        if !vc_active && self.prev_vc_active { self.sing_xf.reset_vocal(); }
        if !xf_active && self.prev_xf_active { self.sing_xf.reset_crossfeed(); }
        (self.prev_w_active, self.prev_vc_active, self.prev_xf_active) = (w_active, vc_active, xf_active);

        if self.active_band_count == 0 && preamp_linear == 1.0 && !w_active && !vc_active && !xf_active && !self.ls_active && !self.hs_active {
            let even_len = samples.len() & !1;
            for s in &mut samples[..even_len] { *s = soft_limit_0891(*s); }
            return;
        }

        let (lock_depth, side_gain) = (if w_active { (w as f64 * 4.0).min(1.0) } else { 0.0 }, 1.0 + w as f64 * 0.80);
        let (direct_gain, cross_gain, n_bands) = (1.0 - xf * 0.18, xf * 0.38, self.active_band_count);

        for frame in samples.chunks_exact_mut(2) {
            let (mut l, mut r) = (if frame[0].is_finite() { frame[0] as f64 } else { 0.0 }, if frame[1].is_finite() { frame[1] as f64 } else { 0.0 });
            if preamp_linear != 1.0 { l *= preamp_linear; r *= preamp_linear; }
            for idx in 0..n_bands { (l, r) = self.eq[self.active_bands[idx]].process(l, r); }
            if w_active || vc_active {
                let (mut mid, mut side) = (0.5 * (l + r), 0.5 * (l - r));
                if w_active {
                    let [x1, y1, x2, y2] = self.mono120_state;
                    let hp1 = self.mono120_b0 * (side - x1) + self.mono120_a1 * y1;
                    let hp2 = self.mono120_b0 * (hp1 - x2) + self.mono120_a1 * y2;
                    self.mono120_state = [side, hp1, hp1, hp2];
                    side = (side + lock_depth * (hp2 - side)) * side_gain;
                }
                if vc_active { (mid, side) = self.sing_xf.apply_sing(mid, side, vc as f64); }
                (l, r) = (mid + side, mid - side);
            }
            if self.ls_active { (l, r) = self.low_shelf.process(l, r); }
            if self.hs_active { (l, r) = self.high_shelf.process(l, r); }
            let (mut lf, mut rf) = (l as f32, r as f32);
            if xf_active { (lf, rf) = self.sing_xf.apply_crossfeed(lf, rf, direct_gain, cross_gain); }
            (frame[0], frame[1]) = (soft_limit_0891(lf), soft_limit_0891(rf));
        }
    }

    pub fn analyze_spectrum_f32(&mut self, samples: &[f32], channels: usize, sample_rate: u32, band_count: usize) -> Option<Vec<f32>> {
        if samples.is_empty() || channels == 0 || sample_rate == 0 || band_count == 0 { return None; }
        let clamped = band_count.clamp(1, 128);
        if self.spectrum_dsp.as_ref().map_or(true, |d| d.band_count() != clamped) {
            self.spectrum_dsp = Some(StreamingDsp::new_spectrum_only(256, clamped));
        }
        let dsp = self.spectrum_dsp.as_mut()?;
        if !dsp.feed_f32(samples, channels, sample_rate) { return None; }
        let mut out = Vec::with_capacity(clamped + 4);
        out.extend_from_slice(dsp.bands());
        out.extend_from_slice(&[dsp.bass(), dsp.mid(), dsp.treble(), dsp.rms()]);
        Some(out)
    }
}

#[inline]
fn soft_limit_0891(x: f32) -> f32 {
    if !x.is_finite() { 0.0 } else { let ax = x.abs(); if ax <= 0.891 { x } else { const K: f32 = 0.891; const S: f32 = 0.999 - K; (K + S * ((ax - K) / S).tanh()).copysign(x) } }
}
