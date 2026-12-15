/* Sitara Core C-ABI Header (generated alongside rust/sitara-core)
 * License: GPL-3.0-or-later
 * Supports Android JNI / Desktop FFM/JNA / native audio hosts.
 */
#ifndef SITARA_CORE_H
#define SITARA_CORE_H

#include <stddef.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef struct SitaraDspHandle SitaraDspHandle;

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

#ifdef __cplusplus
}
#endif

#endif /* SITARA_CORE_H */
