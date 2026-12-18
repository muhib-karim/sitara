/* tslint:disable */
/* eslint-disable */

export class WasmLibraryIndex {
    free(): void;
    [Symbol.dispose](): void;
    clear(): void;
    static from_packed_records(packed: string): WasmLibraryIndex;
    is_empty(): boolean;
    len(): number;
    constructor(packed: string);
    search(query: string, limit: number): Uint32Array;
    search_scored(query: string, limit: number): Uint32Array;
}

export class WasmSitaraDsp {
    free(): void;
    [Symbol.dispose](): void;
    analyze_spectrum_f32(samples: Float32Array | number[], channels: number, sample_rate: number): Float32Array;
    bands(): Float32Array;
    bpm(): number;
    camelot_key(): string;
    feed_f32(samples: Float32Array | number[], channels: number, sample_rate: number): boolean;
    /**
     * Returns `[bass, mid, treble, rms, lufs, beat_energy]`.
     */
    metrics(): Float32Array;
    constructor(fft_size: number, band_count: number);
    reset(): void;
    true_peak_db(): number;
}

export class WasmStudioDspChain {
    free(): void;
    [Symbol.dispose](): void;
    analyze_spectrum_f32(samples: Float32Array | number[], channels: number, sample_rate: number, band_count: number): Float32Array;
    constructor();
    process_f32(samples: Float32Array, sample_rate: number, bands_db: Float32Array | number[], preamp_db: number, spatial_width: number, bass_warmth: number, vocal_cut: number, crossfeed_strength: number, eq_enabled: boolean): void;
    reset(): void;
}

export function wasm_analyze_spectrum_f32(samples: Float32Array | number[], channels: number, sample_rate: number, band_count: number): Float32Array;

export function wasm_extract_oklch_palette(rgba: Uint8Array | number[], width: number, height: number, dark: boolean): Uint32Array;

export function wasm_find_active_line_i64(starts_ms: BigInt64Array | bigint[], position_ms: bigint): number;

export function wasm_find_active_line_ms(starts_ms: Float64Array | number[], position_ms: number): number;

export function wasm_parse_lrc_json(raw_text: string, track_duration_ms: number): string;

export function wasm_parse_lrc_packed(raw_text: string, track_duration_ms: number): string;

export function wasm_parse_ttml_json(xml: string): string;

export function wasm_parse_ttml_packed(xml: string): string;

export function wasm_process_sing_crossfeed(samples: Float32Array, sample_rate: number, vocal_cut: number, crossfeed: number): void;

export function wasm_process_studio_chain(samples: Float32Array, sample_rate: number, bands_db: Float32Array | number[], preamp_db: number, spatial_width: number, bass_warmth: number, vocal_cut: number, crossfeed_strength: number, eq_enabled: boolean): void;

export function wasm_search_library_indices(query: string, tracks_json: string, limit: number): Uint32Array;

/**
 * Fast flat-delimited library search avoiding JSON parsing overhead.
 */
export function wasm_search_packed_indices(query: string, packed: string, limit: number): Uint32Array;

export function wasm_transliterate(text: string): string;

export type InitInput = RequestInfo | URL | Response | BufferSource | WebAssembly.Module;

export interface InitOutput {
    readonly memory: WebAssembly.Memory;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum: (a: number, b: number, c: number, d: number, e: number, f: number, g: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex: (a: number, b: number, c: number) => bigint;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm: (a: number, b: number, c: number, d: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette: (a: number, b: number, c: number, d: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex: (a: number, b: number, c: bigint) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed: (a: number, b: number, c: number, d: number, e: number, f: number, g: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain: (a: number, b: number, c: number, d: number, e: number, f: number, g: number, h: number, i: number, j: number, k: number, l: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex: (a: number, b: number, c: bigint, d: number, e: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore: (a: number, b: number, c: number, d: number, e: number, f: number) => number;
    readonly Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate: (a: number, b: number, c: number) => number;
    readonly __wbg_wasmlibraryindex_free: (a: number, b: number) => void;
    readonly __wbg_wasmsitaradsp_free: (a: number, b: number) => void;
    readonly __wbg_wasmstudiodspchain_free: (a: number, b: number) => void;
    readonly sitara_dsp_bpm: (a: number) => number;
    readonly sitara_dsp_camelot_key: (a: number, b: number, c: number) => number;
    readonly sitara_dsp_copy_bands: (a: number, b: number, c: number) => number;
    readonly sitara_dsp_feed_f32: (a: number, b: number, c: number, d: number, e: number) => number;
    readonly sitara_dsp_feed_i16: (a: number, b: number, c: number, d: number, e: number) => number;
    readonly sitara_dsp_free: (a: number) => void;
    readonly sitara_dsp_metrics: (a: number, b: number) => void;
    readonly sitara_dsp_new: (a: number, b: number) => number;
    readonly sitara_dsp_reset: (a: number) => void;
    readonly sitara_dsp_true_peak_db: (a: number) => number;
    readonly sitara_extract_oklch_palette: (a: number, b: number, c: number, d: number, e: number, f: number) => number;
    readonly sitara_free_cstring: (a: number) => void;
    readonly sitara_library_index_free: (a: number) => void;
    readonly sitara_library_index_len: (a: number) => number;
    readonly sitara_library_index_new_packed: (a: number, b: number) => number;
    readonly sitara_library_index_query: (a: number, b: number, c: number, d: number, e: number, f: number, g: number) => number;
    readonly sitara_lyrics_active_line: (a: number, b: number, c: bigint) => number;
    readonly sitara_parse_lyrics_json: (a: number, b: number, c: bigint, d: number) => number;
    readonly sitara_search_score_utf8: (a: number, b: number, c: number, d: number, e: number, f: number, g: number, h: number) => number;
    readonly sitara_studio_dsp_free: (a: number) => void;
    readonly sitara_studio_dsp_new: () => number;
    readonly sitara_studio_dsp_process_f32: (a: number, b: number, c: number, d: number, e: number, f: number, g: number, h: number, i: number, j: number, k: number, l: number) => void;
    readonly sitara_studio_dsp_reset: (a: number) => void;
    readonly sitara_transliterate_utf8: (a: number, b: number, c: number, d: number) => number;
    readonly sitara_vocal_crossfeed_free: (a: number) => void;
    readonly sitara_vocal_crossfeed_new: () => number;
    readonly sitara_vocal_crossfeed_process_f32: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly sitara_vocal_crossfeed_reset: (a: number) => void;
    readonly wasm_analyze_spectrum_f32: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly wasm_extract_oklch_palette: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly wasm_find_active_line_i64: (a: number, b: number, c: bigint) => number;
    readonly wasm_find_active_line_ms: (a: number, b: number, c: number) => number;
    readonly wasm_parse_lrc_json: (a: number, b: number, c: number, d: number) => void;
    readonly wasm_parse_lrc_packed: (a: number, b: number, c: number, d: number) => void;
    readonly wasm_parse_ttml_json: (a: number, b: number, c: number) => void;
    readonly wasm_parse_ttml_packed: (a: number, b: number, c: number) => void;
    readonly wasm_process_sing_crossfeed: (a: number, b: number, c: any, d: number, e: number, f: number) => void;
    readonly wasm_process_studio_chain: (a: number, b: number, c: any, d: number, e: number, f: number, g: number, h: number, i: number, j: number, k: number, l: number) => void;
    readonly wasm_search_library_indices: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly wasm_search_packed_indices: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly wasm_transliterate: (a: number, b: number, c: number) => void;
    readonly wasmlibraryindex_clear: (a: number) => void;
    readonly wasmlibraryindex_from_packed_records: (a: number, b: number) => number;
    readonly wasmlibraryindex_is_empty: (a: number) => number;
    readonly wasmlibraryindex_len: (a: number) => number;
    readonly wasmlibraryindex_new: (a: number, b: number) => number;
    readonly wasmlibraryindex_search: (a: number, b: number, c: number, d: number, e: number) => void;
    readonly wasmlibraryindex_search_scored: (a: number, b: number, c: number, d: number, e: number) => void;
    readonly wasmsitaradsp_analyze_spectrum_f32: (a: number, b: number, c: number, d: number, e: number, f: number) => void;
    readonly wasmsitaradsp_bands: (a: number, b: number) => void;
    readonly wasmsitaradsp_bpm: (a: number) => number;
    readonly wasmsitaradsp_camelot_key: (a: number, b: number) => void;
    readonly wasmsitaradsp_feed_f32: (a: number, b: number, c: number, d: number, e: number) => number;
    readonly wasmsitaradsp_metrics: (a: number, b: number) => void;
    readonly wasmsitaradsp_new: (a: number, b: number) => number;
    readonly wasmsitaradsp_reset: (a: number) => void;
    readonly wasmsitaradsp_true_peak_db: (a: number) => number;
    readonly wasmstudiodspchain_analyze_spectrum_f32: (a: number, b: number, c: number, d: number, e: number, f: number, g: number) => void;
    readonly wasmstudiodspchain_new: () => number;
    readonly wasmstudiodspchain_process_f32: (a: number, b: number, c: number, d: any, e: number, f: number, g: number, h: number, i: number, j: number, k: number, l: number, m: number) => void;
    readonly wasmstudiodspchain_reset: (a: number) => void;
    readonly __wbindgen_externrefs: WebAssembly.Table;
    readonly __wbindgen_add_to_stack_pointer: (a: number) => number;
    readonly __wbindgen_export: (a: number, b: number) => number;
    readonly __wbindgen_export2: (a: number, b: number, c: number) => void;
    readonly __wbindgen_export3: (a: number, b: number, c: number, d: number) => number;
    readonly __wbindgen_start: () => void;
}

export type SyncInitInput = BufferSource | WebAssembly.Module;

/**
 * Instantiates the given `module`, which can either be bytes or
 * a precompiled `WebAssembly.Module`.
 *
 * @param {{ module: SyncInitInput }} module - Passing `SyncInitInput` directly is deprecated.
 *
 * @returns {InitOutput}
 */
export function initSync(module: { module: SyncInitInput } | SyncInitInput): InitOutput;

/**
 * If `module_or_path` is {RequestInfo} or {URL}, makes a request and
 * for everything else, calls `WebAssembly.instantiate` directly.
 *
 * @param {{ module_or_path: InitInput | Promise<InitInput> }} module_or_path - Passing `InitInput` directly is deprecated.
 *
 * @returns {Promise<InitOutput>}
 */
export default function __wbg_init (module_or_path?: { module_or_path: InitInput | Promise<InitInput> } | InitInput | Promise<InitInput>): Promise<InitOutput>;
