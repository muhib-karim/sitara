pub mod dsp;
pub mod ffi;
pub mod lyrics;
pub mod search;

#[cfg(feature = "wasm")]
pub mod wasm;

#[cfg(test)]
mod tests {
    use std::f32::consts::PI;

    use crate::dsp::{analyze_pcm_frame, StreamingDsp};
    use crate::ffi::{
        sitara_dsp_copy_bands, sitara_dsp_feed_f32, sitara_dsp_feed_i16, sitara_dsp_free,
        sitara_dsp_metrics, sitara_dsp_new, sitara_lyrics_active_line, sitara_search_score_utf8,
    };
    use crate::lyrics::{find_active_line_index, parse_lrc, parse_ttml};
    use crate::search::{search_library, TrackMeta};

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

        let mut kick = vec![0.0f32; 512];
        for (i, s) in kick.iter_mut().enumerate() {
            *s = 0.9 * (2.0 * PI * 90.0 * i as f32 / sr as f32).sin();
        }
        assert!(dsp.feed_f32(&kick, 1, sr));
        assert!(dsp.bass() > 0.4, "bass={}", dsp.bass());
        assert!(dsp.beat_energy() > 0.2, "beat_energy={}", dsp.beat_energy());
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
    fn fuzzy_search_ranking_and_accent_folding() {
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
            sitara_dsp_free(h);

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
}
