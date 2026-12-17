pub mod dsp;
pub mod ffi;
pub mod jni;
pub mod lyrics;
pub mod palette;
pub mod search;
pub mod translit;

#[cfg(feature = "wasm")]
pub mod wasm;

#[cfg(test)]
mod tests {
    use std::f32::consts::PI;
    use std::ffi::{c_char, CStr, CString};
    use std::ptr;
    use std::time::Instant;

    use crate::dsp::{analyze_pcm_frame, StreamingDsp, StudioDspChain, VocalCrossfeedProcessor};
    use crate::ffi::{
        sitara_dsp_bpm, sitara_dsp_camelot_key, sitara_dsp_copy_bands, sitara_dsp_feed_f32,
        sitara_dsp_feed_i16, sitara_dsp_free, sitara_dsp_metrics, sitara_dsp_new,
        sitara_dsp_true_peak_db, sitara_extract_oklch_palette, sitara_lyrics_active_line,
        sitara_search_score_utf8, sitara_transliterate_utf8, sitara_vocal_crossfeed_free,
        sitara_vocal_crossfeed_new, sitara_vocal_crossfeed_process_f32,
    };
    use crate::jni::{
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore,
        Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate, JArray, JBoolean,
        JByte, JByteArray, JFloat, JFloatArray, JInt, JIntArray, JSize, JString, JniEnv,
        JniNativeInterface,
    };
    use crate::lyrics::{find_active_line_index, parse_lrc, parse_ttml};
    use crate::palette::{
        contrast, extract_oklch_palette, oklch_to_srgb, relative_luminance, srgb_to_oklch,
    };
    use crate::search::{search_library, LibraryIndex, SearchScratch, TrackMeta};
    use crate::translit::transliterate_text;

    #[test]
    fn dsp_detects_sine_wave_spectrum_and_lufs() {
        let sr = 48_000u32;
        let mut samples = vec![0.0f32; 1024];
        for (i, s) in samples.iter_mut().enumerate() {
            *s = 0.5 * (2.0 * PI * 440.0 * i as f32 / sr as f32).sin();
        }
        let snap = analyze_pcm_frame(&samples, sr, 24);
        assert_eq!(snap.bands.len(), 24);
        assert!(snap.rms > 0.25 && snap.rms < 0.45, "rms={}", snap.rms);
        assert!(snap.lufs > -14.0 && snap.lufs < -5.0, "lufs={}", snap.lufs);
        assert!(snap.mid > snap.treble, "440Hz should energize low-mid more than treble");
    }

    #[test]
    fn dsp_beat_flux_rises_on_transient() {
        let sr = 48_000u32;
        let mut dsp = StreamingDsp::new(256, 24);
        let silence = vec![0.0f32; 512];
        let _ = dsp.feed_f32(&silence, 1, sr);
        assert_eq!(dsp.rms(), 0.0);
        assert!(dsp.true_peak_db() <= -90.0);

        let mut kick = vec![0.0f32; 512];
        for (i, s) in kick.iter_mut().enumerate() {
            *s = 0.9 * (2.0 * PI * 90.0 * i as f32 / sr as f32).sin();
        }
        assert!(dsp.feed_f32(&kick, 1, sr));
        assert!(dsp.bass() > 0.4, "bass={}", dsp.bass());
        assert!(dsp.beat_energy() > 0.2, "beat_energy={}", dsp.beat_energy());
        assert!(dsp.true_peak_db() > -1.5 && dsp.true_peak_db() < 0.2, "tp={}", dsp.true_peak_db());
    }

    #[test]
    fn dsp_camelot_bpm_and_vocal_crossfeed() {
        let sr = 48_000u32;
        // Feed 0.5s of C major triad (C4, E4, G4) into 1024-pt FFT
        let mut chord_dsp = StreamingDsp::new(1024, 24);
        let mut chord = vec![0.0f32; 24_576];
        for (i, s) in chord.iter_mut().enumerate() {
            let t = i as f32 / sr as f32;
            *s = 0.3 * (2.0 * PI * 261.63 * t).sin()
                + 0.3 * (2.0 * PI * 329.63 * t).sin()
                + 0.3 * (2.0 * PI * 392.00 * t).sin();
        }
        assert!(chord_dsp.feed_f32(&chord, 1, sr));
        assert_eq!(chord_dsp.camelot_key(), "8B");

        // Feed 3 seconds of 120 BPM kick pulse train (period = 0.5s = 24000 samples)
        let mut bpm_dsp = StreamingDsp::new(256, 24);
        let total = sr as usize * 3;
        let mut pulse = vec![0.0f32; total];
        for beat in 0..6 {
            let start = beat * (sr as usize / 2);
            for j in 0..1024 {
                if start + j < total {
                    let env = (-(j as f32) / 300.0).exp();
                    pulse[start + j] = 0.9 * env * (2.0 * PI * 100.0 * j as f32 / sr as f32).sin();
                }
            }
        }
        assert!(bpm_dsp.feed_f32(&pulse, 1, sr));
        let bpm = bpm_dsp.bpm_estimate();
        assert!((bpm - 120.0).abs() <= 4.0, "bpm={bpm}");

        // VocalCrossfeedProcessor: 100 Hz stereo diff becomes mono; 1 kHz center suppressed
        let mut proc = VocalCrossfeedProcessor::new();
        let mut bass_stereo = vec![0.0f32; 4096];
        for i in 0..2048 {
            let s = 0.5 * (2.0 * PI * 100.0 * i as f32 / sr as f32).sin();
            bass_stereo[i * 2] = s;
            bass_stereo[i * 2 + 1] = -s;
        }
        proc.process_interleaved_f32(&mut bass_stereo, sr, 0.0, 0.0);
        let tail_diff: f32 = bass_stereo[2048..]
            .chunks_exact(2)
            .map(|f| (f[0] - f[1]).abs())
            .fold(0.0f32, f32::max);
        assert!(tail_diff < 0.08, "100Hz side should be suppressed, max diff={tail_diff}");

        proc.reset();
        let mut vocal_center = vec![0.0f32; 4096];
        for i in 0..2048 {
            let s = 0.5 * (2.0 * PI * 1000.0 * i as f32 / sr as f32).sin();
            vocal_center[i * 2] = s;
            vocal_center[i * 2 + 1] = s;
        }
        proc.process_interleaved_f32(&mut vocal_center, sr, 1.0, 0.5);
        let vocal_rms: f32 = (vocal_center[2048..].iter().map(|v| v * v).sum::<f32>() / 2048.0).sqrt();
        assert!(vocal_rms < 0.08, "1kHz center vocal should be cut, rms={vocal_rms}");
        assert!(vocal_center.iter().all(|v| v.is_finite() && v.abs() <= 1.0));
    }

    #[test]
    fn palette_oklch_roundtrip_aa_contrast_and_speed() {
        for &c in &[0xFFFA_2D48u32, 0xFF2A_D6C2, 0xFF4C_A3FF, 0xFFA6_85FF, 0xFFFF_9F1C] {
            let ok = srgb_to_oklch(c);
            let back = oklch_to_srgb(ok);
            for shift in [0, 8, 16] {
                let d = ((c >> shift) & 0xFF) as i32 - ((back >> shift) & 0xFF) as i32;
                assert!(d.abs() <= 2, "roundtrip mismatch for {c:#x} -> {back:#x}");
            }
        }
        assert!(relative_luminance(0xFFFF_FFFF) > 0.99);
        assert!(relative_luminance(0xFF00_0000) < 0.001);
        assert!(contrast(0xFFFF_FFFF, 0xFF00_0000) > 20.9);

        // 128x128 synthetic album art with crimson, amber, and violet regions
        let w = 128usize;
        let h = 128usize;
        let mut rgba = vec![0u8; w * h * 4];
        for y in 0..h {
            for x in 0..w {
                let i = (y * w + x) * 4;
                let (r, g, b) = if x < 64 && y < 64 {
                    (240, 45, 72)
                } else if x >= 64 && y < 64 {
                    (245, 165, 35)
                } else {
                    (110, 65, 220)
                };
                rgba[i] = r;
                rgba[i + 1] = g;
                rgba[i + 2] = b;
                rgba[i + 3] = 255;
            }
        }

        for dark in [true, false] {
            let theme = extract_oklch_palette(&rgba, w, h, dark);
            assert!(
                contrast(theme.accent, theme.on_accent) >= 4.5,
                "dark={dark} accent/onAccent contrast={}",
                contrast(theme.accent, theme.on_accent)
            );
            assert!(
                contrast(theme.accent, theme.backdrop_top) >= 4.5,
                "dark={dark} accent/backdropTop contrast={}",
                contrast(theme.accent, theme.backdrop_top)
            );
            for (mi, &m) in theme.mesh.iter().enumerate() {
                let ok = srgb_to_oklch(m);
                if dark {
                    assert!(
                        (0.11..=0.21).contains(&ok.l) && ok.c <= 0.11,
                        "dark mesh[{mi}] out of bounds: {:?}",
                        ok
                    );
                } else {
                    assert!(
                        (0.92..=0.97).contains(&ok.l) && (0.014..=0.041).contains(&ok.c),
                        "light mesh[{mi}] out of bounds: {:?}",
                        ok
                    );
                }
            }
        }

        // Near-achromatic (<12% chromatic) cover fallback check
        let grey = vec![140u8; w * h * 4];
        let grey_theme = extract_oklch_palette(&grey, w, h, true);
        assert!(contrast(grey_theme.accent, grey_theme.on_accent) >= 4.5);

        let iters = 200u32;
        let t0 = Instant::now();
        let mut sink = 0u32;
        for _ in 0..iters {
            sink = sink.wrapping_add(extract_oklch_palette(&rgba, w, h, true).accent);
        }
        let us_per_op = t0.elapsed().as_secs_f64() * 1_000_000.0 / iters as f64;
        assert_ne!(sink, 0);
        let budget_us = if cfg!(debug_assertions) { 2_500.0 } else { 100.0 };
        assert!(us_per_op < budget_us, "palette extraction took {us_per_op:.1} us");
    }

    #[test]
    fn translit_six_scripts_and_mixed_lines() {
        assert_eq!(transliterate_text(""), "");
        assert_eq!(transliterate_text("Hello sunshine 2026!"), "");
        assert_eq!(
            transliterate_text("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি"),
            "amar sonar bangla, ami tomay bhalobasi"
        );
        assert_eq!(transliterate_text("স্বপ্ন"), "swopno");
        assert_eq!(transliterate_text("তুমি"), "tumi");
        assert_eq!(transliterate_text("तुम ही हो"), "tum hi ho");
        assert_eq!(transliterate_text("क़यामत"), "qayamat");
        assert_eq!(transliterate_text("سِتارہ"), "sitara");
        assert_eq!(transliterate_text("مُحَبَّت"), "muhabbat");
        assert_eq!(transliterate_text("ずっと"), "zutto");
        assert_eq!(transliterate_text("コーヒー"), "koohii");
        assert_eq!(transliterate_text("사랑해"), "saranghae");
        assert_eq!(transliterate_text("안녕하세요"), "annyeonghaseyo");
        assert_eq!(transliterate_text("Привет, мир!"), "Privet, mir!");
        assert_eq!(transliterate_text("МОСКВА"), "MOSKVA");
        assert_eq!(
            transliterate_text("Baby আমার mon! (2026)"),
            "Baby amar mon! (2026)"
        );
    }

    #[test]
    fn lrc_enhanced_and_multi_timestamp_parsing() {
        let raw = "[offset:500]\n[00:10.00][00:30.50]Chorus line\n[00:15.25]<00:15.25>Star <00:16.00>light\n";
        let lines = parse_lrc(raw, Some(60_000));
        assert_eq!(lines.len(), 3);
        assert_eq!(lines[0].start_ms, 9_500);
        assert_eq!(lines[0].text, "Chorus line");
        assert_eq!(lines[1].start_ms, 14_750);
        assert_eq!(lines[1].words.len(), 2);
        assert_eq!(lines[1].words[0].text, "Star ");
        assert_eq!(lines[1].words[1].text, "light");
        assert_eq!(lines[2].start_ms, 30_000);
        assert_eq!(lines[2].end_ms, 60_000);
    }

    #[test]
    fn ttml_duet_and_background_parsing() {
        let xml = r#"<tt><body><div>
            <p begin="00:00:05.000" end="00:00:09.000" ttm:agent="v1">
                <span begin="5.0s" end="6.5s">Hello</span>
                <span begin="6.5s" end="9.0s">world &amp; stars</span>
                <span ttm:role="x-bg">(oh yeah)</span>
            </p>
            <p begin="00:10.00" end="00:13.00" ttm:agent="v2">Reply line</p>
        </div></body></tt>"#;
        let lines = parse_ttml(xml);
        assert_eq!(lines.len(), 2);
        assert_eq!(lines[0].start_ms, 5_000);
        assert_eq!(lines[0].text, "Hello world & stars");
        assert_eq!(lines[0].voice, "lead");
        assert_eq!(lines[0].background_text.as_deref(), Some("oh yeah"));
        assert_eq!(lines[0].words.len(), 2);
        assert_eq!(lines[1].start_ms, 10_000);
        assert_eq!(lines[1].voice, "opposite");
    }

    #[test]
    fn lyrics_binary_search_edges() {
        let starts = [1_000i64, 5_000, 12_000, 12_000, 20_000];
        assert_eq!(find_active_line_index(&[], 1_000), -1);
        assert_eq!(find_active_line_index(&starts, 0), -1);
        assert_eq!(find_active_line_index(&starts, 999), -1);
        assert_eq!(find_active_line_index(&starts, 1_000), 0);
        assert_eq!(find_active_line_index(&starts, 4_999), 0);
        assert_eq!(find_active_line_index(&starts, 5_000), 1);
        assert_eq!(find_active_line_index(&starts, 12_000), 3);
        assert_eq!(find_active_line_index(&starts, 99_999), 4);
    }

    #[test]
    fn fuzzy_search_ranking_and_accent_folding_and_trigram_100k() {
        let tracks = [
            TrackMeta { title: "Café de Lune", artist: "Sora", album: "Night" },
            TrackMeta { title: "Starlight Orbit", artist: "Sitara Ensemble", album: "APEX" },
            TrackMeta { title: "Meghla Raat", artist: "Aarav", album: "Monsoon" },
        ];
        let hits = search_library("cafe", &tracks, 10);
        assert_eq!(hits.len(), 1);
        assert_eq!(hits[0].index, 0);

        let hits2 = search_library("strlght", &tracks, 10);
        assert_eq!(hits2.len(), 1);
        assert_eq!(hits2[0].index, 1);

        let hits3 = search_library("sitara orbit", &tracks, 10);
        assert_eq!(hits3.len(), 1);
        assert_eq!(hits3[0].index, 1);

        // 100k track trigram index correctness & 2-char fallback
        let mut packed = String::with_capacity(100_000 * 44);
        for i in 0..100_000usize {
            if i == 77_777 {
                packed.push_str("Starlight Orbit Apex\tSitara Ensemble\tMidnight Orbit\n");
            } else {
                packed.push_str("Track ");
                packed.push_str(&i.to_string());
                packed.push_str(" Horizon Echo\tAarav Sen\tDawn Acoustic\n");
            }
        }
        let idx = LibraryIndex::from_packed(&packed);
        assert_eq!(idx.len(), 100_000);
        let h_apex = idx.search("starlight apex", 20);
        assert_eq!(h_apex.len(), 1);
        assert_eq!(h_apex[0].index, 77_777);
        let h_short = idx.search("tr", 10);
        assert_eq!(h_short.len(), 10);
    }

    #[test]
    fn c_abi_ffi_roundtrip() {
        unsafe {
            let h = sitara_dsp_new(256, 24);
            assert!(!h.is_null());
            let pcm_f32 = vec![0.25f32; 512];
            assert_eq!(sitara_dsp_feed_f32(h, pcm_f32.as_ptr(), pcm_f32.len(), 2, 48_000), 1);
            let pcm_i16 = vec![8_192i16; 512];
            assert_eq!(sitara_dsp_feed_i16(h, pcm_i16.as_ptr(), pcm_i16.len(), 2, 48_000), 1);
            let mut bands = [0.0f32; 24];
            assert_eq!(sitara_dsp_copy_bands(h, bands.as_mut_ptr(), bands.len()), 24);
            let m = sitara_dsp_metrics(h);
            assert!(m.rms > 0.1);
            assert!(sitara_dsp_true_peak_db(h) > -20.0);
            let _ = sitara_dsp_bpm(h);
            let mut key_buf = [0u8; 8];
            let key_len = sitara_dsp_camelot_key(h, key_buf.as_mut_ptr(), key_buf.len());
            assert!(key_len >= 2);
            sitara_dsp_free(h);

            let xfh = sitara_vocal_crossfeed_new();
            assert!(!xfh.is_null());
            let mut stereo = vec![0.4f32; 128];
            sitara_vocal_crossfeed_process_f32(xfh, stereo.as_mut_ptr(), stereo.len(), 48_000, 0.8, 0.5);
            sitara_vocal_crossfeed_free(xfh);

            let rgba = vec![240u8, 45, 72, 255].repeat(16 * 16);
            let mut pal = [0u32; 8];
            assert_eq!(sitara_extract_oklch_palette(rgba.as_ptr(), rgba.len(), 16, 16, 1, pal.as_mut_ptr()), 8);
            assert!(contrast(pal[0], pal[1]) >= 4.5);

            let bn = "সিতারা".as_bytes();
            let mut rom = [0u8; 32];
            let rom_len = sitara_transliterate_utf8(bn.as_ptr(), bn.len(), rom.as_mut_ptr(), rom.len());
            assert_eq!(&rom[..rom_len], b"sitara");

            let starts = [500i64, 2_500, 7_000];
            assert_eq!(sitara_lyrics_active_line(starts.as_ptr(), starts.len(), 2_600), 1);

            let q = b"star";
            let t = b"Starlight";
            let a = b"Sitara";
            let al = b"APEX";
            let score = sitara_search_score_utf8(
                q.as_ptr(), q.len(),
                t.as_ptr(), t.len(),
                a.as_ptr(), a.len(),
                al.as_ptr(), al.len(),
            );
            assert!(score > 0.8);
        }
    }

    #[test]
    fn jni_null_guards_and_mock_table_roundtrip() {
        unsafe {
            // Null env must never crash
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                ),
                0.0
            );
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    1,
                )
                .is_null()
            );
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    512,
                    48_000,
                    1.0,
                    0.5,
                ),
                0
            );
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                )
                .is_null()
            );
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    48_000,
                )
                .is_null()
            );

            // Mock JNI table exercising verified slots 167, 169, 170, 171, 179, 200, 205, 211, 213
            unsafe extern "system" fn mock_new_string_utf(_env: JniEnv, utf: *const c_char) -> JString {
                let s = CStr::from_ptr(utf).to_string_lossy().into_owned();
                Box::into_raw(Box::new(s)).cast()
            }
            unsafe extern "system" fn mock_get_string_utf_chars(
                _env: JniEnv,
                jstr: JString,
                is_copy: *mut JBoolean,
            ) -> *const c_char {
                if !is_copy.is_null() {
                    *is_copy = 1;
                }
                let s = &*(jstr as *const String);
                CString::new(s.as_str()).unwrap().into_raw()
            }
            unsafe extern "system" fn mock_release_string_utf_chars(
                _env: JniEnv,
                _jstr: JString,
                chars: *const c_char,
            ) {
                if !chars.is_null() {
                    drop(CString::from_raw(chars as *mut c_char));
                }
            }
            #[repr(C)]
            struct MockArray<T> {
                len: JSize,
                data: Vec<T>,
            }
            unsafe extern "system" fn mock_get_array_len(_env: JniEnv, arr: JArray) -> JSize {
                *(arr as *const JSize)
            }
            unsafe extern "system" fn mock_new_int_array(_env: JniEnv, len: JSize) -> JIntArray {
                let b = Box::new(MockArray {
                    len,
                    data: vec![0i32; len as usize],
                });
                Box::into_raw(b).cast()
            }
            unsafe extern "system" fn mock_set_int_region(
                _env: JniEnv,
                arr: JIntArray,
                start: JSize,
                len: JSize,
                buf: *const JInt,
            ) {
                let m = &mut *(arr as *mut MockArray<i32>);
                let src = std::slice::from_raw_parts(buf, len as usize);
                m.data[start as usize..start as usize + len as usize].copy_from_slice(src);
            }
            unsafe extern "system" fn mock_get_int_region(
                _env: JniEnv,
                arr: JIntArray,
                start: JSize,
                len: JSize,
                buf: *mut JInt,
            ) {
                let m = &*(arr as *const MockArray<i32>);
                let dst = std::slice::from_raw_parts_mut(buf, len as usize);
                dst.copy_from_slice(&m.data[start as usize..start as usize + len as usize]);
            }
            unsafe extern "system" fn mock_get_float_region(
                _env: JniEnv,
                arr: JFloatArray,
                start: JSize,
                len: JSize,
                buf: *mut JFloat,
            ) {
                let m = &*(arr as *const MockArray<f32>);
                let dst = std::slice::from_raw_parts_mut(buf, len as usize);
                dst.copy_from_slice(&m.data[start as usize..start as usize + len as usize]);
            }
            unsafe extern "system" fn mock_set_float_region(
                _env: JniEnv,
                arr: JFloatArray,
                start: JSize,
                len: JSize,
                buf: *const JFloat,
            ) {
                let m = &mut *(arr as *mut MockArray<f32>);
                let src = std::slice::from_raw_parts(buf, len as usize);
                m.data[start as usize..start as usize + len as usize].copy_from_slice(src);
            }

            let mut table = JniNativeInterface {
                slots: [ptr::null(); 233],
            };
            table.slots[167] = mock_new_string_utf as *const _;
            table.slots[169] = mock_get_string_utf_chars as *const _;
            table.slots[170] = mock_release_string_utf_chars as *const _;
            table.slots[171] = mock_get_array_len as *const _;
            table.slots[179] = mock_new_int_array as *const _;
            table.slots[203] = mock_get_int_region as *const _;
            table.slots[205] = mock_get_float_region as *const _;
            table.slots[211] = mock_set_int_region as *const _;
            table.slots[213] = mock_set_float_region as *const _;
            let env_ptr: *const JniNativeInterface = &table;
            let env: JniEnv = &env_ptr;

            let q = Box::into_raw(Box::new("star".to_string())).cast();
            let t = Box::into_raw(Box::new("Starlight".to_string())).cast();
            let a = Box::into_raw(Box::new("Sitara".to_string())).cast();
            let al = Box::into_raw(Box::new("APEX".to_string())).cast();
            let sc = Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(
                env,
                ptr::null_mut(),
                q,
                t,
                a,
                al,
            );
            assert!(sc > 0.8);
            for p in [q, t, a, al] {
                drop(Box::from_raw(p as *mut String));
            }

            let bn_in = Box::into_raw(Box::new("সিতারা".to_string())).cast();
            let rom_out = Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(
                env,
                ptr::null_mut(),
                bn_in,
            );
            let rom_str = Box::from_raw(rom_out as *mut String);
            assert_eq!(&*rom_str, "sitara");
            drop(Box::from_raw(bn_in as *mut String));

            let en_in = Box::into_raw(Box::new("Hello".to_string())).cast();
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(
                    env,
                    ptr::null_mut(),
                    en_in,
                )
                .is_null()
            );
            drop(Box::from_raw(en_in as *mut String));

            let raw_colors = vec![0xFFF0_2D48u32 as i32, 0xFFF5_A523u32 as i32, 0xFF6E_41DCu32 as i32];
            let colors_ptr = Box::into_raw(Box::new(MockArray {
                len: raw_colors.len() as JSize,
                data: raw_colors,
            }))
            .cast();
            let pal_ptr = Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(
                env,
                ptr::null_mut(),
                colors_ptr,
                1,
            );
            let pal = Box::from_raw(pal_ptr as *mut MockArray<i32>);
            assert_eq!(pal.data.len(), 9);
            assert!(contrast(pal.data[0] as u32, pal.data[1] as u32) >= 4.5);
            drop(Box::from_raw(colors_ptr as *mut MockArray<i32>));

            let frame_count = 1024usize;
            let mut pcm_data = vec![0.0f32; frame_count * 2];
            for i in 0..frame_count {
                let s = 0.4 * (2.0 * PI * 440.0 * i as f32 / 48_000.0).sin();
                pcm_data[i * 2] = s;
                pcm_data[i * 2 + 1] = s;
            }
            let pcm_ptr = Box::into_raw(Box::new(MockArray {
                len: pcm_data.len() as JSize,
                data: pcm_data,
            }))
            .cast();
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed(
                    env,
                    ptr::null_mut(),
                    pcm_ptr,
                    frame_count as JInt,
                    48_000,
                    0.7,
                    0.4,
                ),
                1
            );
            drop(Box::from_raw(pcm_ptr as *mut MockArray<f32>));

            let total_mono = 48_000 * 3;
            let mut mono_pulse = vec![0.0f32; total_mono];
            for beat in 0..6 {
                let start = beat * 24_000;
                for j in 0..1024 {
                    let env_v = (-(j as f32) / 300.0).exp();
                    mono_pulse[start + j] = 0.9 * env_v * (2.0 * PI * 100.0 * j as f32 / 48_000.0).sin();
                }
            }
            let mono_ptr = Box::into_raw(Box::new(MockArray {
                len: mono_pulse.len() as JSize,
                data: mono_pulse,
            }))
            .cast();
            let cam_ptr = Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm(
                env,
                ptr::null_mut(),
                mono_ptr,
                48_000,
            );
            assert!(!cam_ptr.is_null());
            let cam_str = Box::from_raw(cam_ptr as *mut String);
            let parts: Vec<&str> = cam_str.split('|').collect();
            assert_eq!(parts.len(), 3, "camelot|musical|bpm={}", &*cam_str);
            assert!(parts[2].parse::<i32>().unwrap_or(0) > 0);
            drop(Box::from_raw(mono_ptr as *mut MockArray<f32>));
        }
    }

    #[test]
    fn library_index_packed_records_and_scratch_reuse() {
        let packed = concat!(
            "Café de Lune\x1FSora\x1FNight\x1E",
            "Starlight Orbit\x1FSitara Ensemble\x1FAPEX\x1E",
            "Meghla Raat\x1FAarav\x1FMonsoon\x1E",
            "Dark Moon\x1FEchoes\x1FDusk\x1E"
        );
        let idx = LibraryIndex::from_packed_records(packed);
        assert_eq!(idx.len(), 4);

        let mut scratch = SearchScratch::new();
        let h_cafe = idx.search_with_scratch("cafe", 10, &mut scratch);
        assert_eq!(h_cafe.len(), 1);
        assert_eq!(h_cafe[0].index, 0);

        let h_subseq = idx.search_with_scratch("strlght", 10, &mut scratch);
        assert_eq!(h_subseq.len(), 1);
        assert_eq!(h_subseq[0].index, 1);

        let h_short = idx.search_with_scratch("da", 10, &mut scratch);
        assert_eq!(h_short.len(), 1);
        assert_eq!(h_short[0].index, 3);

        let h_multi = idx.search_with_scratch("sitara orbit", 10, &mut scratch);
        assert_eq!(h_multi.len(), 1);
        assert_eq!(h_multi[0].index, 1);
    }

    #[test]
    fn studio_dsp_chain_eq_sing_crossfeed_limiter_and_spectrum() {
        let sr = 48_000u32;
        let frames = 2048usize;
        let make_stereo = |freq: f32, amp: f32, right_amp: f32| -> Vec<f32> {
            let mut buf = vec![0.0f32; frames * 2];
            for i in 0..frames {
                let ph = 2.0 * PI * freq * i as f32 / sr as f32;
                buf[i * 2] = amp * ph.sin();
                buf[i * 2 + 1] = right_amp * ph.sin();
            }
            buf
        };
        let rms_tail = |buf: &[f32]| -> f32 {
            let tail = &buf[buf.len() / 2..];
            (tail.iter().map(|v| v * v).sum::<f32>() / tail.len() as f32).sqrt()
        };

        // 1. Flat / disabled bypass invariance (<= 0.891)
        let mut chain = StudioDspChain::new();
        let orig = make_stereo(1000.0, 0.4, 0.4);
        let mut flat = orig.clone();
        let zero_bands = [0.0f32; 10];
        chain.process_interleaved_f32(&mut flat, sr, &zero_bands, 0.0, 0.0, 0.0, 0.0, 0.0, false);
        assert!(flat.iter().zip(orig.iter()).all(|(a, b)| (a - b).abs() < 1e-6));

        // 2. 10-band RBJ peaking EQ at 1 kHz (band 5)
        chain.reset();
        let mut boosted = make_stereo(1000.0, 0.25, 0.25);
        let mut cut = boosted.clone();
        let base_rms = rms_tail(&boosted);
        let mut boost_bands = [0.0f32; 10];
        boost_bands[5] = 6.0;
        chain.process_interleaved_f32(&mut boosted, sr, &boost_bands, 0.0, 0.0, 0.0, 0.0, 0.0, true);
        assert!(rms_tail(&boosted) > base_rms * 1.5, "1kHz boost should raise RMS");

        chain.reset();
        let mut cut_bands = [0.0f32; 10];
        cut_bands[5] = -6.0;
        chain.process_interleaved_f32(&mut cut, sr, &cut_bands, 0.0, 0.0, 0.0, 0.0, 0.0, true);
        assert!(rms_tail(&cut) < base_rms * 0.7, "1kHz cut should lower RMS");

        // 3. Sitara Sing LR4 vocal cut suppresses 1kHz centered vocal
        chain.reset();
        let mut vocal = make_stereo(1000.0, 0.5, 0.5);
        chain.process_interleaved_f32(&mut vocal, sr, &zero_bands, 0.0, 0.0, 0.0, 1.0, 0.5, false);
        assert!(rms_tail(&vocal) < 0.09, "Sing vocal cut rms={}", rms_tail(&vocal));

        // 4. Bauer BS2B crossfeed bleeds left channel into silent right channel
        chain.reset();
        let mut left_only = make_stereo(400.0, 0.5, 0.0);
        chain.process_interleaved_f32(&mut left_only, sr, &zero_bands, 0.0, 0.0, 0.0, 0.0, 0.9, false);
        let right_peak = left_only[frames..]
            .chunks_exact(2)
            .map(|f| f[1].abs())
            .fold(0.0f32, f32::max);
        assert!(right_peak > 0.05, "Crossfeed should energize silent right channel, peak={right_peak}");

        // 5. Soft limiter (0.891 knee to 0.999 ceiling)
        chain.reset();
        let mut hot = vec![2.5f32; 512];
        chain.process_interleaved_f32(&mut hot, sr, &zero_bands, 12.0, 0.4, 0.3, 0.0, 0.2, true);
        assert!(hot.iter().all(|v| v.is_finite() && v.abs() <= 0.999));

        // 6. Streaming 256-pt FFT analyze_spectrum_f32
        chain.reset();
        let partial = vec![0.25f32; 128];
        assert!(chain.analyze_spectrum_f32(&partial, 1, sr, 24).is_none());
        let sine_440: Vec<f32> = (0..512)
            .map(|i| 0.5 * (2.0 * PI * 440.0 * i as f32 / sr as f32).sin())
            .collect();
        let spec = chain
            .analyze_spectrum_f32(&sine_440, 1, sr, 24)
            .expect("256-sample FFT window should complete");
        assert_eq!(spec.len(), 28);
        assert!(spec[25] > spec[26], "440Hz mid={} should exceed treble={}", spec[25], spec[26]);
        assert!(spec[27] > 0.2 && spec[27] < 0.5, "rms={}", spec[27]);
    }

    #[test]
    fn jni_v5_library_index_and_studio_dsp_roundtrip() {
        unsafe {
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                ),
                0
            );
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(
                    ptr::null(),
                    ptr::null_mut(),
                    1,
                    ptr::null_mut(),
                    10,
                )
                .is_null()
            );
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(
                    ptr::null(),
                    ptr::null_mut(),
                    0,
                ),
                0
            );
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    256,
                    48_000,
                    ptr::null_mut(),
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    0,
                ),
                0
            );
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(
                    ptr::null(),
                    ptr::null_mut(),
                    ptr::null_mut(),
                    256,
                    1,
                    48_000,
                    24,
                )
                .is_null()
            );

            #[repr(C)]
            struct MockArray<T> {
                len: JSize,
                data: Vec<T>,
            }
            unsafe extern "system" fn mock_get_string_utf_chars(
                _env: JniEnv,
                jstr: JString,
                is_copy: *mut JBoolean,
            ) -> *const c_char {
                if !is_copy.is_null() {
                    *is_copy = 1;
                }
                let s = &*(jstr as *const String);
                CString::new(s.as_str()).unwrap().into_raw()
            }
            unsafe extern "system" fn mock_release_string_utf_chars(
                _env: JniEnv,
                _jstr: JString,
                chars: *const c_char,
            ) {
                if !chars.is_null() {
                    drop(CString::from_raw(chars as *mut c_char));
                }
            }
            unsafe extern "system" fn mock_get_array_len(_env: JniEnv, arr: JArray) -> JSize {
                *(arr as *const JSize)
            }
            unsafe extern "system" fn mock_new_int_array(_env: JniEnv, len: JSize) -> JIntArray {
                Box::into_raw(Box::new(MockArray {
                    len,
                    data: vec![0i32; len as usize],
                }))
                .cast()
            }
            unsafe extern "system" fn mock_new_float_array(_env: JniEnv, len: JSize) -> JFloatArray {
                Box::into_raw(Box::new(MockArray {
                    len,
                    data: vec![0.0f32; len as usize],
                }))
                .cast()
            }
            unsafe extern "system" fn mock_get_byte_region(
                _env: JniEnv,
                arr: JByteArray,
                start: JSize,
                len: JSize,
                buf: *mut JByte,
            ) {
                let m = &*(arr as *const MockArray<i8>);
                let dst = std::slice::from_raw_parts_mut(buf, len as usize);
                dst.copy_from_slice(&m.data[start as usize..start as usize + len as usize]);
            }
            unsafe extern "system" fn mock_get_float_region(
                _env: JniEnv,
                arr: JFloatArray,
                start: JSize,
                len: JSize,
                buf: *mut JFloat,
            ) {
                let m = &*(arr as *const MockArray<f32>);
                let dst = std::slice::from_raw_parts_mut(buf, len as usize);
                dst.copy_from_slice(&m.data[start as usize..start as usize + len as usize]);
            }
            unsafe extern "system" fn mock_set_int_region(
                _env: JniEnv,
                arr: JIntArray,
                start: JSize,
                len: JSize,
                buf: *const JInt,
            ) {
                let m = &mut *(arr as *mut MockArray<i32>);
                let src = std::slice::from_raw_parts(buf, len as usize);
                m.data[start as usize..start as usize + len as usize].copy_from_slice(src);
            }
            unsafe extern "system" fn mock_set_float_region(
                _env: JniEnv,
                arr: JFloatArray,
                start: JSize,
                len: JSize,
                buf: *const JFloat,
            ) {
                let m = &mut *(arr as *mut MockArray<f32>);
                let src = std::slice::from_raw_parts(buf, len as usize);
                m.data[start as usize..start as usize + len as usize].copy_from_slice(src);
            }

            let mut table = JniNativeInterface {
                slots: [ptr::null(); 233],
            };
            table.slots[169] = mock_get_string_utf_chars as *const _;
            table.slots[170] = mock_release_string_utf_chars as *const _;
            table.slots[171] = mock_get_array_len as *const _;
            table.slots[179] = mock_new_int_array as *const _;
            table.slots[181] = mock_new_float_array as *const _;
            table.slots[200] = mock_get_byte_region as *const _;
            table.slots[205] = mock_get_float_region as *const _;
            table.slots[211] = mock_set_int_region as *const _;
            table.slots[213] = mock_set_float_region as *const _;
            let env_ptr: *const JniNativeInterface = &table;
            let env: JniEnv = &env_ptr;

            let packed_bytes: Vec<i8> =
                "Track Zero\x1FArtist A\x1FAlbum 0\x1EStarlight Orbit\x1FSitara\x1FAPEX"
                    .as_bytes()
                    .iter()
                    .map(|&b| b as i8)
                    .collect();
            let packed_ptr = Box::into_raw(Box::new(MockArray {
                len: packed_bytes.len() as JSize,
                data: packed_bytes,
            }))
            .cast();
            let handle = Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(
                env,
                ptr::null_mut(),
                packed_ptr,
            );
            assert!(handle >= 1);
            drop(Box::from_raw(packed_ptr as *mut MockArray<i8>));

            let q = Box::into_raw(Box::new("starlight orbit".to_string())).cast();
            let hits_ptr = Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(
                env,
                ptr::null_mut(),
                handle,
                q,
                10,
            );
            assert!(!hits_ptr.is_null());
            let hits_arr = Box::from_raw(hits_ptr as *mut MockArray<i32>);
            assert_eq!(hits_arr.data, vec![1, 20_000]);
            drop(Box::from_raw(q as *mut String));

            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(
                    env,
                    ptr::null_mut(),
                    handle,
                ),
                1
            );
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(
                    env,
                    ptr::null_mut(),
                    handle,
                ),
                0
            );

            let q2 = Box::into_raw(Box::new("star".to_string())).cast();
            assert!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(
                    env,
                    ptr::null_mut(),
                    handle,
                    q2,
                    10,
                )
                .is_null()
            );
            drop(Box::from_raw(q2 as *mut String));

            let frame_count = 512usize;
            let mut stereo = vec![0.0f32; frame_count * 2];
            for i in 0..frame_count {
                let s = 0.4 * (2.0 * PI * 440.0 * i as f32 / 48_000.0).sin();
                stereo[i * 2] = s;
                stereo[i * 2 + 1] = s;
            }
            let stereo_ptr = Box::into_raw(Box::new(MockArray {
                len: stereo.len() as JSize,
                data: stereo,
            }))
            .cast();
            let bands_ptr = Box::into_raw(Box::new(MockArray {
                len: 10,
                data: vec![0.0f32, 0.0, 0.0, 0.0, 2.0, 3.0, 0.0, 0.0, 0.0, 0.0],
            }))
            .cast();
            assert_eq!(
                Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain(
                    env,
                    ptr::null_mut(),
                    stereo_ptr,
                    frame_count as JInt,
                    48_000,
                    bands_ptr,
                    -3.0,
                    0.3,
                    0.2,
                    0.4,
                    0.25,
                    1,
                ),
                1
            );
            let spec_ptr = Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(
                env,
                ptr::null_mut(),
                stereo_ptr,
                frame_count as JInt,
                2,
                48_000,
                24,
            );
            assert!(!spec_ptr.is_null());
            let spec_arr = Box::from_raw(spec_ptr as *mut MockArray<f32>);
            assert_eq!(spec_arr.data.len(), 28);
            assert!(spec_arr.data.iter().all(|v| v.is_finite()));
            drop(Box::from_raw(stereo_ptr as *mut MockArray<f32>));
            drop(Box::from_raw(bands_ptr as *mut MockArray<f32>));
        }
    }

    #[test]
    fn c_abi_studio_dsp_roundtrip() {
        use crate::ffi::{
            sitara_studio_dsp_free, sitara_studio_dsp_new, sitara_studio_dsp_process_f32,
            sitara_studio_dsp_reset,
        };

        unsafe {
            sitara_studio_dsp_free(ptr::null_mut());
            sitara_studio_dsp_reset(ptr::null_mut());
            sitara_studio_dsp_process_f32(
                ptr::null_mut(),
                ptr::null_mut(),
                0,
                48_000,
                ptr::null(),
                0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0,
            );

            let h = sitara_studio_dsp_new();
            assert!(!h.is_null());

            let sr = 48_000u32;
            let frames = 2048usize;
            let mut orig = vec![0.0f32; frames * 2];
            for i in 0..frames {
                let s = 0.25 * (2.0 * PI * 1000.0 * i as f32 / sr as f32).sin();
                orig[i * 2] = s;
                orig[i * 2 + 1] = s;
            }
            let rms_tail = |buf: &[f32]| -> f32 {
                let tail = &buf[buf.len() / 2..];
                (tail.iter().map(|v| v * v).sum::<f32>() / tail.len() as f32).sqrt()
            };

            let mut flat = orig.clone();
            sitara_studio_dsp_process_f32(
                h,
                flat.as_mut_ptr(),
                flat.len(),
                sr,
                ptr::null(),
                0,
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                0,
            );
            assert!(flat.iter().zip(orig.iter()).all(|(a, b)| (a - b).abs() < 1e-6));

            sitara_studio_dsp_reset(h);
            let mut boosted = orig.clone();
            let base_rms = rms_tail(&boosted);
            let mut bands = [0.0f32; 10];
            bands[5] = 6.0;
            sitara_studio_dsp_process_f32(
                h,
                boosted.as_mut_ptr(),
                boosted.len(),
                sr,
                bands.as_ptr(),
                bands.len(),
                0.0,
                0.0,
                0.0,
                0.0,
                0.0,
                1,
            );
            assert!(rms_tail(&boosted) > base_rms * 1.5);

            sitara_studio_dsp_reset(h);
            let mut vocal = orig.clone();
            sitara_studio_dsp_process_f32(
                h,
                vocal.as_mut_ptr(),
                vocal.len(),
                sr,
                ptr::null(),
                0,
                0.0,
                0.0,
                0.0,
                1.0,
                0.5,
                0,
            );
            assert!(rms_tail(&vocal) < 0.05);

            let mut hot = vec![2.5f32; 512];
            sitara_studio_dsp_process_f32(
                h,
                hot.as_mut_ptr(),
                hot.len(),
                sr,
                bands.as_ptr(),
                6,
                12.0,
                0.4,
                0.3,
                0.0,
                0.2,
                1,
            );
            assert!(hot.iter().all(|v| v.is_finite() && v.abs() <= 0.999));

            sitara_studio_dsp_free(h);
        }
    }

    #[test]
    fn c_abi_library_index_roundtrip() {
        use crate::ffi::{
            sitara_library_index_free, sitara_library_index_len, sitara_library_index_new_packed,
            sitara_library_index_query,
        };

        unsafe {
            sitara_library_index_free(ptr::null_mut());
            assert_eq!(sitara_library_index_len(ptr::null()), 0);
            assert_eq!(
                sitara_library_index_query(
                    ptr::null(),
                    ptr::null(),
                    0,
                    10,
                    ptr::null_mut(),
                    ptr::null_mut(),
                    0,
                ),
                0
            );

            let empty = sitara_library_index_new_packed(ptr::null(), 0);
            assert!(!empty.is_null());
            assert_eq!(sitara_library_index_len(empty), 0);
            sitara_library_index_free(empty);

            let packed = concat!(
                "Café de Lune\x1FSora\x1FNight\x1E",
                "Starlight Orbit\x1FSitara Ensemble\x1FAPEX\x1E",
                "Meghla Raat\x1FAarav\x1FMonsoon\x1E",
                "Dark Moon\x1FEchoes\x1FDusk\x1E"
            );
            let idx = sitara_library_index_new_packed(packed.as_ptr(), packed.len());
            assert!(!idx.is_null());
            assert_eq!(sitara_library_index_len(idx), 4);

            let mut out_idx = [0u32; 8];
            let mut out_scores = [0.0f32; 8];
            let q1 = b"cafe";
            let n1 = sitara_library_index_query(
                idx,
                q1.as_ptr(),
                q1.len(),
                10,
                out_idx.as_mut_ptr(),
                out_scores.as_mut_ptr(),
                out_idx.len(),
            );
            assert_eq!(n1, 1);
            assert_eq!(out_idx[0], 0);
            assert!(out_scores[0] > 0.85);

            let q2 = b"sitara orbit";
            let n2 = sitara_library_index_query(
                idx,
                q2.as_ptr(),
                q2.len(),
                10,
                out_idx.as_mut_ptr(),
                ptr::null_mut(),
                out_idx.len(),
            );
            assert_eq!(n2, 1);
            assert_eq!(out_idx[0], 1);

            let n3 = sitara_library_index_query(
                idx,
                ptr::null(),
                0,
                0,
                out_idx.as_mut_ptr(),
                out_scores.as_mut_ptr(),
                2,
            );
            assert_eq!(n3, 2);
            assert_eq!(&out_idx[..2], &[0, 1]);

            sitara_library_index_free(idx);
        }
    }

    #[test]
    fn c_abi_lyrics_json_lrc_and_ttml() {
        use crate::ffi::{push_json_str, sitara_free_cstring, sitara_parse_lyrics_json};

        let mut esc = String::new();
        push_json_str(&mut esc, "a\"b\\c\n\r\t\u{0008}\u{000C}\u{0001}");
        assert_eq!(esc, r#""a\"b\\c\n\r\t\b\f\u0001""#);

        unsafe {
            sitara_free_cstring(ptr::null_mut());

            let empty_ptr = sitara_parse_lyrics_json(ptr::null(), 0, 0, 0);
            assert!(!empty_ptr.is_null());
            assert_eq!(CStr::from_ptr(empty_ptr).to_str().unwrap(), "[]");
            sitara_free_cstring(empty_ptr);

            let lrc = "[offset:500]\n[00:10.00]Say \"hi\" \\ now\u{0007}\n[00:15.25]<00:15.25>Star <00:16.00>light\n";
            let lrc_ptr = sitara_parse_lyrics_json(lrc.as_ptr(), lrc.len(), 60_000, 0);
            assert!(!lrc_ptr.is_null());
            let lrc_json = CStr::from_ptr(lrc_ptr).to_str().unwrap().to_owned();
            sitara_free_cstring(lrc_ptr);
            assert_eq!(
                lrc_json,
                r#"[{"s":9500,"e":14750,"t":"Say \"hi\" \\ now\u0007","v":"lead","bg":null,"w":[]},{"s":14750,"e":60000,"t":"Star light","v":"lead","bg":null,"w":[{"t":"Star ","s":14750,"e":15500},{"t":"light","s":15500,"e":60000}]}]"#
            );

            let xml = r#"<tt><body><div>
                <p begin="00:00:05.000" end="00:00:09.000" ttm:agent="v1">
                    <span begin="5.0s" end="6.5s">Hello</span>
                    <span begin="6.5s" end="9.0s">world &amp; &quot;stars&quot;</span>
                    <span ttm:role="x-bg">(oh yeah)</span>
                </p>
                <p begin="00:10.00" end="00:13.00" ttm:agent="v2">Reply line</p>
            </div></body></tt>"#;
            let ttml_ptr = sitara_parse_lyrics_json(xml.as_ptr(), xml.len(), 0, 1);
            assert!(!ttml_ptr.is_null());
            let ttml_json = CStr::from_ptr(ttml_ptr).to_str().unwrap().to_owned();
            sitara_free_cstring(ttml_ptr);
            assert_eq!(
                ttml_json,
                r#"[{"s":5000,"e":9000,"t":"Hello world & \"stars\"","v":"lead","bg":"oh yeah","w":[{"t":"Hello","s":5000,"e":6500},{"t":"world & \"stars\"","s":6500,"e":9000}]},{"s":10000,"e":13000,"t":"Reply line","v":"opposite","bg":null,"w":[]}]"#
            );
        }
    }
}

#[cfg(all(test, feature = "wasm"))]
mod wasm_tests {
    use std::f32::consts::PI;

    use crate::wasm::{
        wasm_analyze_spectrum_f32, wasm_process_studio_chain, WasmLibraryIndex,
        WasmStudioDspChain,
    };

    #[test]
    fn wasm_library_index_and_studio_dsp_roundtrip() {
        let packed = "Café de Lune\x1FSora\x1FNight\x1EStarlight Orbit\x1FSitara\x1FAPEX";
        let mut idx = WasmLibraryIndex::from_packed_records(packed);
        assert_eq!(idx.len(), 2);
        assert_eq!(idx.search("starlight", 5), vec![1]);
        assert_eq!(idx.search_scored("starlight orbit", 5), vec![1, 20_000]);
        idx.clear();
        assert!(idx.is_empty());

        let mut chain = WasmStudioDspChain::new();
        let mut buf = vec![0.4f32; 512];
        let bands = [0.0f32; 10];
        chain.process_f32(&mut buf, 48_000, &bands, 0.0, 0.2, 0.1, 0.5, 0.3, true);
        assert!(buf.iter().all(|v| v.is_finite() && v.abs() <= 0.999));

        let spec = chain.analyze_spectrum_f32(&buf, 2, 48_000, 16);
        assert_eq!(spec.len(), 20);

        let mut global_buf: Vec<f32> = (0..1024)
            .map(|i| 0.5 * (2.0 * PI * 1000.0 * (i / 2) as f32 / 48_000.0).sin())
            .collect();
        wasm_process_studio_chain(&mut global_buf, 48_000, &bands, 0.0, 0.0, 0.0, 1.0, 0.0, false);
        assert!(global_buf.iter().all(|v| v.is_finite() && v.abs() <= 0.999));

        let g_spec = wasm_analyze_spectrum_f32(&global_buf, 2, 48_000, 24);
        assert_eq!(g_spec.len(), 28);
    }
}
