/* Sitara Core C-ABI Header (generated alongside rust/sitara-core)
 * License: GPL-3.0-or-later
 * Supports Android JNI (app.sitara.music.core.common.SitaraNativeCore) / Desktop FFM / native hosts.
 */
#ifndef SITARA_CORE_H
#define SITARA_CORE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct SitaraDspHandle SitaraDspHandle;
typedef struct SitaraVocalCrossfeedHandle SitaraVocalCrossfeedHandle;
typedef struct SitaraStudioDspHandle SitaraStudioDspHandle;
typedef struct SitaraLibraryIndexHandle SitaraLibraryIndexHandle;

typedef struct SitaraSpectrumMetrics {
    float bass;
    float mid;
    float treble;
    float rms;
    float lufs;
    float beat_energy;
} SitaraSpectrumMetrics;

SitaraDspHandle *sitara_dsp_new(size_t fft_size, size_t band_count);
void sitara_dsp_free(SitaraDspHandle *handle);
void sitara_dsp_reset(SitaraDspHandle *handle);

/* Feed interleaved float32 PCM samples. Returns 1 if a new FFT window was analyzed, else 0. */
int32_t sitara_dsp_feed_f32(
    SitaraDspHandle *handle,
    const float *samples,
    size_t count,
    uint32_t channels,
    uint32_t sample_rate
);

/* Feed interleaved int16 PCM samples. Returns 1 if a new FFT window was analyzed, else 0. */
int32_t sitara_dsp_feed_i16(
    SitaraDspHandle *handle,
    const int16_t *samples,
    size_t count,
    uint32_t channels,
    uint32_t sample_rate
);

/* Copy smoothed logarithmic spectrum bands into out_bands (returns count written). */
size_t sitara_dsp_copy_bands(const SitaraDspHandle *handle, float *out_bands, size_t capacity);

/* Read latest RMS / gated LUFS / beat flux metrics. */
SitaraSpectrumMetrics sitara_dsp_metrics(const SitaraDspHandle *handle);

/* Estimated tempo in BPM (60..190), or 0.0 if insufficient rhythmic energy. */
float sitara_dsp_bpm(const SitaraDspHandle *handle);

/* Measured 4x inter-sample True Peak in dBTP (-96.0..12.0). */
float sitara_dsp_true_peak_db(const SitaraDspHandle *handle);

/* Copy Camelot Wheel key code (e.g. "8A", "11B") into out_buf (returns byte length written). */
size_t sitara_dsp_camelot_key(const SitaraDspHandle *handle, uint8_t *out_buf, size_t capacity);

/* Stateful Sing Vocal-Cut + Bauer Delayed Crossfeed processor. */
SitaraVocalCrossfeedHandle *sitara_vocal_crossfeed_new(void);
void sitara_vocal_crossfeed_free(SitaraVocalCrossfeedHandle *handle);
void sitara_vocal_crossfeed_reset(SitaraVocalCrossfeedHandle *handle);
void sitara_vocal_crossfeed_process_f32(
    SitaraVocalCrossfeedHandle *handle,
    float *samples,
    size_t count,
    uint32_t sample_rate,
    float vocal_cut,
    float crossfeed
);

/* Extract 8 ARGB u32 colors [accent, onAccent, backdropTop, backdropBottom, mesh0..3]. Returns 8. */
int32_t sitara_extract_oklch_palette(
    const uint8_t *rgba_ptr,
    size_t rgba_len,
    size_t width,
    size_t height,
    int32_t dark,
    uint32_t *out_argb8
);

/* Zero-copy 6-script offline transliterator; copies UTF-8 to out_ptr and returns bytes written. */
size_t sitara_transliterate_utf8(
    const uint8_t *in_ptr,
    size_t in_len,
    uint8_t *out_ptr,
    size_t out_cap
);

/* O(log N) active lyric line index lookup over sorted start_ms array; returns -1 if before first line. */
int32_t sitara_lyrics_active_line(const int64_t *starts_ms, size_t len, int64_t position_ms);

/* Fast UTF-8 fuzzy match score (0.0..1.0+) between query and track title/artist/album. */
float sitara_search_score_utf8(
    const uint8_t *query_ptr,
    size_t query_len,
    const uint8_t *title_ptr,
    size_t title_len,
    const uint8_t *artist_ptr,
    size_t artist_len,
    const uint8_t *album_ptr,
    size_t album_len
);

/* Unified 10-band EQ + Bass/Spatial + Sing Vocal-Cut + BS2B Crossfeed + Soft Limiter chain. */
SitaraStudioDspHandle *sitara_studio_dsp_new(void);
void sitara_studio_dsp_free(SitaraStudioDspHandle *handle);
void sitara_studio_dsp_reset(SitaraStudioDspHandle *handle);
void sitara_studio_dsp_process_f32(
    SitaraStudioDspHandle *handle,
    float *samples,
    size_t count,
    uint32_t sample_rate,
    const float *bands_db,
    size_t bands_len,
    float preamp_db,
    float spatial_width,
    float bass_warmth,
    float vocal_cut,
    float crossfeed_strength,
    int32_t eq_enabled
);

/* Trigram + char-bitmask fuzzy track search index over \x1E/\x1F packed records. */
SitaraLibraryIndexHandle *sitara_library_index_new_packed(const uint8_t *packed_ptr, size_t packed_len);
void sitara_library_index_free(SitaraLibraryIndexHandle *handle);
size_t sitara_library_index_len(const SitaraLibraryIndexHandle *handle);
size_t sitara_library_index_query(
    const SitaraLibraryIndexHandle *handle,
    const uint8_t *query_ptr,
    size_t query_len,
    size_t limit,
    uint32_t *out_indices,
    float *out_scores,
    size_t capacity
);

/* Zero-dependency LRC / Apple Music TTML parser returning compact heap-allocated JSON string.
 * Caller must release non-NULL return pointers via sitara_free_cstring().
 */
char *sitara_parse_lyrics_json(
    const uint8_t *raw_ptr,
    size_t raw_len,
    int64_t duration_ms,
    int32_t is_ttml
);
void sitara_free_cstring(char *ptr);

#ifdef __cplusplus
}
#endif

#endif /* SITARA_CORE_H */
