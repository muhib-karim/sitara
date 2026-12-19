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
    use crate::ffi::*;
    use crate::jni::*;
    use crate::lyrics::{find_active_line_index, parse_lrc, parse_lrc_packed, parse_ttml, parse_ttml_packed};
    use crate::palette::{contrast, extract_oklch_palette, oklch_to_srgb, relative_luminance, srgb_to_oklch};
    use crate::search::{search_library, LibraryIndex, SearchScratch, TrackMeta};
    use crate::translit::transliterate_text;

    #[repr(C)]
    struct MockArray<T> { len: JSize, data: Vec<T> }

    impl<T> MockArray<T> {
        fn into_raw(data: Vec<T>) -> JArray { Box::into_raw(Box::new(Self { len: data.len() as JSize, data })).cast() }
    }

    struct MockJniEnv {
        _table: Box<JniNativeInterface>,
        env_ptr: *const JniNativeInterface,
    }

    impl MockJniEnv {
        unsafe fn new() -> Self {
            unsafe extern "system" fn new_utf(_: JniEnv, u: *const c_char) -> JString { Box::into_raw(Box::new(CStr::from_ptr(u).to_string_lossy().into_owned())).cast() }
            unsafe extern "system" fn get_utf(_: JniEnv, s: JString, c: *mut JBoolean) -> *const c_char { if !c.is_null() { *c = 1; } CString::new((*(s as *const String)).as_str()).unwrap().into_raw() }
            unsafe extern "system" fn rel_utf(_: JniEnv, _: JString, c: *const c_char) { if !c.is_null() { drop(CString::from_raw(c as *mut c_char)); } }
            unsafe extern "system" fn arr_len(_: JniEnv, a: JArray) -> JSize { *(a as *const JSize) }
            unsafe extern "system" fn new_iarr(_: JniEnv, n: JSize) -> JIntArray { MockArray::into_raw(vec![0i32; n as usize]) }
            unsafe extern "system" fn new_farr(_: JniEnv, n: JSize) -> JFloatArray { MockArray::into_raw(vec![0.0f32; n as usize]) }
            unsafe extern "system" fn get_reg<T: Copy>(_: JniEnv, a: JArray, s: JSize, n: JSize, buf: *mut T) {
                let data = &raw const (*a.cast::<MockArray<T>>()).data;
                std::slice::from_raw_parts_mut(buf, n as usize).copy_from_slice(&(&*data)[s as usize..s as usize + n as usize]);
            }
            unsafe extern "system" fn set_reg<T: Copy>(_: JniEnv, a: JArray, s: JSize, n: JSize, buf: *const T) {
                let data = &raw mut (*a.cast::<MockArray<T>>()).data;
                (&mut *data)[s as usize..s as usize + n as usize].copy_from_slice(std::slice::from_raw_parts(buf, n as usize));
            }
            let mut t = Box::new(JniNativeInterface { slots: [ptr::null(); 233] });
            t.slots[167] = new_utf as *const _; t.slots[169] = get_utf as *const _; t.slots[170] = rel_utf as *const _;
            t.slots[171] = arr_len as *const _; t.slots[179] = new_iarr as *const _; t.slots[181] = new_farr as *const _;
            t.slots[200] = get_reg::<i8> as *const _; t.slots[203] = get_reg::<i32> as *const _; t.slots[205] = get_reg::<f32> as *const _;
            t.slots[211] = set_reg::<i32> as *const _; t.slots[213] = set_reg::<f32> as *const _;
            let env_ptr: *const JniNativeInterface = &*t;
            Self { _table: t, env_ptr }
        }
        fn env(&self) -> JniEnv { &self.env_ptr }
        fn jstr(s: &str) -> JString { Box::into_raw(Box::new(s.to_string())).cast() }
    }

    fn make_stereo_sine(frames: usize, sr: u32, freq: f32, l_amp: f32, r_amp: f32) -> Vec<f32> {
        let mut buf = vec![0.0f32; frames * 2];
        for i in 0..frames {
            let ph = 2.0 * PI * freq * i as f32 / sr as f32;
            buf[i * 2] = l_amp * ph.sin();
            buf[i * 2 + 1] = r_amp * ph.sin();
        }
        buf
    }

    fn rms_tail(buf: &[f32]) -> f32 {
        let tail = &buf[buf.len() / 2..];
        (tail.iter().map(|v| v * v).sum::<f32>() / tail.len() as f32).sqrt()
    }

    #[test]
    fn dsp_spectrum_lufs_beat_camelot_bpm_and_crossfeed() {
        let sr = 48_000u32;
        let samples: Vec<f32> = (0..1024).map(|i| 0.5 * (2.0 * PI * 440.0 * i as f32 / sr as f32).sin()).collect();
        let snap = analyze_pcm_frame(&samples, sr, 24);
        assert_eq!(snap.bands.len(), 24);
        assert!(snap.rms > 0.25 && snap.rms < 0.45 && snap.lufs > -14.0 && snap.lufs < -5.0 && snap.mid > snap.treble);

        let mut dsp = StreamingDsp::new(256, 24);
        let _ = dsp.feed_f32(&vec![0.0f32; 512], 1, sr);
        assert!(dsp.rms() == 0.0 && dsp.true_peak_db() <= -90.0);
        let kick: Vec<f32> = (0..512).map(|i| 0.9 * (2.0 * PI * 90.0 * i as f32 / sr as f32).sin()).collect();
        assert!(dsp.feed_f32(&kick, 1, sr) && dsp.bass() > 0.4 && dsp.beat_energy() > 0.2 && dsp.true_peak_db() > -1.5 && dsp.true_peak_db() < 0.2);

        let mut chord_dsp = StreamingDsp::new(1024, 24);
        let chord: Vec<f32> = (0..24_576).map(|i| {
            let t = i as f32 / sr as f32;
            0.3 * (2.0 * PI * 261.63 * t).sin() + 0.3 * (2.0 * PI * 329.63 * t).sin() + 0.3 * (2.0 * PI * 392.0 * t).sin()
        }).collect();
        assert!(chord_dsp.feed_f32(&chord, 1, sr) && chord_dsp.camelot_key() == "8B");

        let mut bpm_dsp = StreamingDsp::new(256, 24);
        let mut pulse = vec![0.0f32; sr as usize * 3];
        for beat in 0..6 {
            let start = beat * (sr as usize / 2);
            for j in 0..1024 { pulse[start + j] = 0.9 * (-(j as f32) / 300.0).exp() * (2.0 * PI * 100.0 * j as f32 / sr as f32).sin(); }
        }
        assert!(bpm_dsp.feed_f32(&pulse, 1, sr) && (bpm_dsp.bpm_estimate() - 120.0).abs() <= 4.0);

        let mut proc = VocalCrossfeedProcessor::new();
        let mut bass_stereo = make_stereo_sine(2048, sr, 100.0, 0.5, -0.5);
        proc.process_interleaved_f32(&mut bass_stereo, sr, 0.0, 0.0);
        assert!(bass_stereo[2048..].chunks_exact(2).map(|f| (f[0] - f[1]).abs()).fold(0.0f32, f32::max) < 0.08);
        proc.reset();
        let mut vocal_center = make_stereo_sine(2048, sr, 1000.0, 0.5, 0.5);
        proc.process_interleaved_f32(&mut vocal_center, sr, 1.0, 0.5);
        assert!(rms_tail(&vocal_center) < 0.08 && vocal_center.iter().all(|v| v.is_finite() && v.abs() <= 1.0));
    }

    #[test]
    fn palette_oklch_roundtrip_aa_contrast_and_speed() {
        for &c in &[0xFFFA_2D48u32, 0xFF2A_D6C2, 0xFF4C_A3FF, 0xFFA6_85FF, 0xFFFF_9F1C] {
            let back = oklch_to_srgb(srgb_to_oklch(c));
            for shift in [0, 8, 16] { assert!((((c >> shift) & 0xFF) as i32 - ((back >> shift) & 0xFF) as i32).abs() <= 2); }
        }
        assert!(relative_luminance(0xFFFF_FFFF) > 0.99 && relative_luminance(0xFF00_0000) < 0.001 && contrast(0xFFFF_FFFF, 0xFF00_0000) > 20.9);
        let (w, h) = (128usize, 128usize);
        let mut rgba = vec![0u8; w * h * 4];
        for y in 0..h {
            for x in 0..w {
                let (r, g, b) = if x < 64 && y < 64 { (240, 45, 72) } else if x >= 64 && y < 64 { (245, 165, 35) } else { (110, 65, 220) };
                let i = (y * w + x) * 4;
                (rgba[i], rgba[i + 1], rgba[i + 2], rgba[i + 3]) = (r, g, b, 255);
            }
        }
        for dark in [true, false] {
            let theme = extract_oklch_palette(&rgba, w, h, dark);
            assert!(contrast(theme.accent, theme.on_accent) >= 4.5 && contrast(theme.accent, theme.backdrop_top) >= 4.5);
            for &m in &theme.mesh {
                let ok = srgb_to_oklch(m);
                assert!(if dark { (0.11..=0.21).contains(&ok.l) && ok.c <= 0.11 } else { (0.92..=0.97).contains(&ok.l) && (0.014..=0.041).contains(&ok.c) });
            }
        }
        assert!(contrast(extract_oklch_palette(&vec![140u8; w * h * 4], w, h, true).accent, extract_oklch_palette(&vec![140u8; w * h * 4], w, h, true).on_accent) >= 4.5);
        let t0 = Instant::now();
        let mut sink = 0u32;
        for _ in 0..200 { sink = sink.wrapping_add(extract_oklch_palette(&rgba, w, h, true).accent); }
        let us = t0.elapsed().as_secs_f64() * 1_000_000.0 / 200.0;
        assert!(sink != 0 && us < if cfg!(debug_assertions) { 2_500.0 } else { 100.0 }, "palette took {us:.1} us");
    }

    #[test]
    fn translit_lyrics_and_fuzzy_search_100k() {
        for (src, exp) in [("", ""), ("Hello sunshine 2026!", ""), ("আমার সোনার বাংলা, আমি তোমায় ভালোবাসি", "amar sonar bangla, ami tomay bhalobasi"),
            ("স্বপ্ন", "swopno"), ("তুমি", "tumi"), ("तुम ही हो", "tum hi ho"), ("क़यामत", "qayamat"), ("سِتارہ", "sitara"),
            ("مُحَبَّت", "muhabbat"), ("ずっと", "zutto"), ("コーヒー", "koohii"), ("사랑해", "saranghae"), ("안녕하세요", "annyeonghaseyo"),
            ("Привет, мир!", "Privet, mir!"), ("МОСКВА", "MOSKVA"), ("Baby আমার mon! (2026)", "Baby amar mon! (2026)")] {
            assert_eq!(transliterate_text(src), exp);
        }

        let raw_lrc = "[offset:500]\n[00:10.00][00:30.50]Chorus line\n[00:15.25]<00:15.25>Star <00:16.00>light\n";
        let lrc = parse_lrc(raw_lrc, Some(60_000));
        assert!(lrc.len() == 3 && lrc[0].start_ms == 9_500 && lrc[0].text == "Chorus line" && lrc[1].words.len() == 2 && lrc[2].end_ms == 60_000);
        assert_eq!(parse_lrc_packed(raw_lrc, Some(60_000)), "9500\t14750\tlead\tChorus line\n14750\t30000\tlead\tStar light\n30000\t60000\tlead\tChorus line");

        let xml = r#"<tt><body><div><p begin="00:00:05.000" end="00:00:09.000" ttm:agent="v1"><span begin="5.0s" end="6.5s">Hello</span><span begin="6.5s" end="9.0s">world &amp; stars</span><span ttm:role="x-bg">(oh yeah)</span></p><p begin="00:10.00" end="00:13.00" ttm:agent="v2">Reply line</p></div></body></tt>"#;
        let ttml = parse_ttml(xml);
        assert!(ttml.len() == 2 && ttml[0].text == "Hello world & stars" && ttml[0].voice == "lead" && ttml[0].background_text.as_deref() == Some("oh yeah") && ttml[1].voice == "opposite");
        assert_eq!(parse_ttml_packed(xml), "5000\t9000\tlead\tHello world & stars\n10000\t13000\topposite\tReply line");

        let starts = [1_000i64, 5_000, 12_000, 12_000, 20_000];
        for (pos, exp) in [(0, -1), (999, -1), (1_000, 0), (4_999, 0), (5_000, 1), (12_000, 3), (99_999, 4)] {
            assert_eq!(find_active_line_index(&starts, pos), exp);
        }
        assert_eq!(find_active_line_index(&[], 1_000), -1);

        let tracks = [TrackMeta { title: "Café de Lune", artist: "Sora", album: "Night" }, TrackMeta { title: "Starlight Orbit", artist: "Sitara Ensemble", album: "APEX" }, TrackMeta { title: "Meghla Raat", artist: "Aarav", album: "Monsoon" }];
        assert_eq!(search_library("cafe", &tracks, 10)[0].index, 0);
        assert_eq!(search_library("strlght", &tracks, 10)[0].index, 1);
        assert_eq!(search_library("sitara orbit", &tracks, 10)[0].index, 1);

        let mut packed = String::with_capacity(100_000 * 44);
        for i in 0..100_000usize {
            if i == 77_777 { packed.push_str("Starlight Orbit Apex\tSitara Ensemble\tMidnight Orbit\n"); }
            else { packed.push_str(&format!("Track {i} Horizon Echo\tAarav Sen\tDawn Acoustic\n")); }
        }
        let idx = LibraryIndex::from_packed(&packed);
        assert!(idx.len() == 100_000 && idx.search("starlight apex", 20)[0].index == 77_777 && idx.search("tr", 10).len() == 10);

        let p_rec = "Café de Lune\x1FSora\x1FNight\x1EStarlight Orbit\x1FSitara Ensemble\x1FAPEX\x1EMeghla Raat\x1FAarav\x1FMonsoon\x1EDark Moon\x1FEchoes\x1FDusk\x1E";
        let r_idx = LibraryIndex::from_packed_records(p_rec);
        let mut sc = SearchScratch::new();
        assert_eq!(r_idx.search_with_scratch("cafe", 10, &mut sc)[0].index, 0);
        assert_eq!(r_idx.search_with_scratch("da", 10, &mut sc)[0].index, 3);
        assert_eq!(r_idx.search_with_scratch("sitara orbit", 10, &mut sc)[0].index, 1);
    }

    #[test]
    fn c_abi_ffi_and_studio_dsp_roundtrip() {
        unsafe {
            let h = sitara_dsp_new(256, 24);
            assert_eq!(sitara_dsp_feed_f32(h, vec![0.25f32; 512].as_ptr(), 512, 2, 48_000), 1);
            assert_eq!(sitara_dsp_feed_i16(h, vec![8_192i16; 512].as_ptr(), 512, 2, 48_000), 1);
            let mut bands = [0.0f32; 24];
            assert_eq!(sitara_dsp_copy_bands(h, bands.as_mut_ptr(), 24), 24);
            assert!(sitara_dsp_metrics(h).rms > 0.1 && sitara_dsp_true_peak_db(h) > -20.0);
            let mut kbuf = [0u8; 8];
            assert!(sitara_dsp_camelot_key(h, kbuf.as_mut_ptr(), 8) >= 2);
            let _ = sitara_dsp_bpm(h);
            sitara_dsp_free(h);

            let xfh = sitara_vocal_crossfeed_new();
            let mut st = vec![0.4f32; 128];
            sitara_vocal_crossfeed_process_f32(xfh, st.as_mut_ptr(), st.len(), 48_000, 0.8, 0.5);
            sitara_vocal_crossfeed_free(xfh);

            let rgba = vec![240u8, 45, 72, 255].repeat(256);
            let mut pal = [0u32; 8];
            assert_eq!(sitara_extract_oklch_palette(rgba.as_ptr(), rgba.len(), 16, 16, 1, pal.as_mut_ptr()), 8);
            assert!(contrast(pal[0], pal[1]) >= 4.5);

            let mut rom = [0u8; 32];
            let rl = sitara_transliterate_utf8("সিতারা".as_ptr(), "সিতারা".len(), rom.as_mut_ptr(), 32);
            assert_eq!(&rom[..rl], b"sitara");
            assert_eq!(sitara_lyrics_active_line([500i64, 2_500, 7_000].as_ptr(), 3, 2_600), 1);
            assert!(sitara_search_score_utf8(b"star".as_ptr(), 4, b"Starlight".as_ptr(), 9, b"Sitara".as_ptr(), 6, b"APEX".as_ptr(), 4) > 0.8);

            let sd = sitara_studio_dsp_new();
            let orig = make_stereo_sine(2048, 48_000, 1000.0, 0.25, 0.25);
            let mut flat = orig.clone();
            sitara_studio_dsp_process_f32(sd, flat.as_mut_ptr(), flat.len(), 48_000, ptr::null(), 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0);
            assert!(flat.iter().zip(&orig).all(|(a, b)| (a - b).abs() < 1e-6));
            sitara_studio_dsp_reset(sd);
            let mut boosted = orig.clone();
            let eq = [0.0f32, 0.0, 0.0, 0.0, 0.0, 6.0, 0.0, 0.0, 0.0, 0.0];
            sitara_studio_dsp_process_f32(sd, boosted.as_mut_ptr(), boosted.len(), 48_000, eq.as_ptr(), 10, 0.0, 0.0, 0.0, 0.0, 0.0, 1);
            assert!(rms_tail(&boosted) > rms_tail(&orig) * 1.5);
            sitara_studio_dsp_reset(sd);
            let mut vocal = orig.clone();
            sitara_studio_dsp_process_f32(sd, vocal.as_mut_ptr(), vocal.len(), 48_000, ptr::null(), 0, 0.0, 0.0, 0.0, 1.0, 0.5, 0);
            assert!(rms_tail(&vocal) < 0.05);
            let mut hot = vec![2.5f32; 512];
            sitara_studio_dsp_process_f32(sd, hot.as_mut_ptr(), 512, 48_000, eq.as_ptr(), 6, 12.0, 0.4, 0.3, 0.0, 0.2, 1);
            assert!(hot.iter().all(|v| v.is_finite() && v.abs() <= 0.999));
            sitara_studio_dsp_free(sd);

            let packed = "Café de Lune\x1FSora\x1FNight\x1EStarlight Orbit\x1FSitara Ensemble\x1FAPEX\x1E";
            let li = sitara_library_index_new_packed(packed.as_ptr(), packed.len());
            assert_eq!(sitara_library_index_len(li), 2);
            let (mut oi, mut os) = ([0u32; 4], [0.0f32; 4]);
            assert_eq!(sitara_library_index_query(li, b"cafe".as_ptr(), 4, 10, oi.as_mut_ptr(), os.as_mut_ptr(), 4), 1);
            assert!(oi[0] == 0 && os[0] > 0.85);
            sitara_library_index_free(li);

            let mut esc = String::new();
            push_json_str(&mut esc, "a\"b\\c\n\r\t\u{0008}\u{000C}\u{0001}");
            assert_eq!(esc, r#""a\"b\\c\n\r\t\b\f\u0001""#);
            let lrc_p = sitara_parse_lyrics_json("[offset:500]\n[00:10.00]Hi\n".as_ptr(), 27, 60_000, 0);
            assert_eq!(CStr::from_ptr(lrc_p).to_str().unwrap(), r#"[{"s":9500,"e":60000,"t":"Hi","v":"lead","bg":null,"w":[]}]"#);
            sitara_free_cstring(lrc_p);
            let emp = sitara_parse_lyrics_json(ptr::null(), 0, 0, 0);
            assert_eq!(CStr::from_ptr(emp).to_str().unwrap(), "[]");
            sitara_free_cstring(emp);
        }
    }

    #[test]
    fn jni_null_guards_and_full_roundtrip() {
        unsafe {
            assert_eq!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(ptr::null(), ptr::null_mut(), ptr::null_mut(), ptr::null_mut(), ptr::null_mut(), ptr::null_mut()), 0.0);
            assert!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(ptr::null(), ptr::null_mut(), ptr::null_mut(), 1).is_null());
            assert_eq!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed(ptr::null(), ptr::null_mut(), ptr::null_mut(), 512, 48_000, 1.0, 0.5), 0);
            assert!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(ptr::null(), ptr::null_mut(), ptr::null_mut()).is_null());
            assert!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm(ptr::null(), ptr::null_mut(), ptr::null_mut(), 48_000).is_null());
            assert_eq!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(ptr::null(), ptr::null_mut(), ptr::null_mut()), 0);
            assert!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(ptr::null(), ptr::null_mut(), ptr::null_mut(), 256, 1, 48_000, 24).is_null());

            let mock = MockJniEnv::new();
            let env = mock.env();
            let (q, t, a, al) = (MockJniEnv::jstr("star"), MockJniEnv::jstr("Starlight"), MockJniEnv::jstr("Sitara"), MockJniEnv::jstr("APEX"));
            assert!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(env, ptr::null_mut(), q, t, a, al) > 0.8);
            for p in [q, t, a, al] { drop(Box::from_raw(p as *mut String)); }

            let bn = MockJniEnv::jstr("সিতারা");
            let rom = Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(env, ptr::null_mut(), bn);
            assert_eq!(&*Box::from_raw(rom as *mut String), "sitara");
            drop(Box::from_raw(bn as *mut String));

            let cp = MockArray::into_raw(vec![0xFFF0_2D48u32 as i32, 0xFFF5_A523u32 as i32, 0xFF6E_41DCu32 as i32]);
            let pal = Box::from_raw(Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(env, ptr::null_mut(), cp, 1) as *mut MockArray<i32>);
            assert!(pal.data.len() == 9 && contrast(pal.data[0] as u32, pal.data[1] as u32) >= 4.5);
            drop(Box::from_raw(cp as *mut MockArray<i32>));

            let packed_bytes: Vec<i8> = "Track Zero\x1FArtist A\x1FAlbum 0\x1EStarlight Orbit\x1FSitara\x1FAPEX".bytes().map(|b| b as i8).collect();
            let pp = MockArray::into_raw(packed_bytes);
            let handle = Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(env, ptr::null_mut(), pp);
            assert!(handle >= 1);
            drop(Box::from_raw(pp as *mut MockArray<i8>));
            let jq = MockJniEnv::jstr("starlight orbit");
            let hits = Box::from_raw(Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(env, ptr::null_mut(), handle, jq, 10) as *mut MockArray<i32>);
            assert_eq!(hits.data, vec![1, 20_000]);
            drop(Box::from_raw(jq as *mut String));
            assert_eq!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(env, ptr::null_mut(), handle), 1);

            let sp = MockArray::into_raw(make_stereo_sine(512, 48_000, 440.0, 0.4, 0.4));
            let bp = MockArray::into_raw(vec![0.0f32, 0.0, 0.0, 0.0, 2.0, 3.0, 0.0, 0.0, 0.0, 0.0]);
            assert_eq!(Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain(env, ptr::null_mut(), sp, 512, 48_000, bp, -3.0, 0.3, 0.2, 0.4, 0.25, 1), 1);
            let spec = Box::from_raw(Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(env, ptr::null_mut(), sp, 512, 2, 48_000, 24) as *mut MockArray<f32>);
            assert!(spec.data.len() == 28 && spec.data.iter().all(|v| v.is_finite()));
            drop(Box::from_raw(sp as *mut MockArray<f32>));
            drop(Box::from_raw(bp as *mut MockArray<f32>));

            let mut chain = StudioDspChain::new();
            let spec_only = chain.analyze_spectrum_f32(&vec![0.5f32; 512], 1, 48_000, 24).unwrap();
            assert_eq!(spec_only.len(), 28);
        }
    }
}

#[cfg(all(test, feature = "wasm"))]
mod wasm_tests {
    use std::f32::consts::PI;
    use crate::wasm::*;

    #[test]
    fn wasm_library_index_and_studio_dsp_roundtrip() {
        let mut idx = WasmLibraryIndex::from_packed_records("Café de Lune\x1FSora\x1FNight\x1EStarlight Orbit\x1FSitara\x1FAPEX");
        assert!(idx.len() == 2 && idx.search("starlight", 5) == vec![1] && idx.search_scored("starlight orbit", 5) == vec![1, 20_000]);
        idx.clear();
        assert!(idx.is_empty());

        let mut chain = WasmStudioDspChain::new();
        let (mut buf, bands) = (vec![0.4f32; 512], [0.0f32; 10]);
        chain.process_f32(&mut buf, 48_000, &bands, 0.0, 0.2, 0.1, 0.5, 0.3, true);
        assert!(buf.iter().all(|v| v.is_finite() && v.abs() <= 0.999) && chain.analyze_spectrum_f32(&buf, 2, 48_000, 16).len() == 20);

        let mut global: Vec<f32> = (0..1024).map(|i| 0.5 * (2.0 * PI * 1000.0 * (i / 2) as f32 / 48_000.0).sin()).collect();
        wasm_process_studio_chain(&mut global, 48_000, &bands, 0.0, 0.0, 0.0, 1.0, 0.0, false);
        assert!(global.iter().all(|v| v.is_finite() && v.abs() <= 0.999) && wasm_analyze_spectrum_f32(&global, 2, 48_000, 24).len() == 28);
        assert!(wasm_parse_lrc_packed("[00:10.00]Line 1", 20_000.0).contains("10000\t20000\tlead\tLine 1"));
    }
}
