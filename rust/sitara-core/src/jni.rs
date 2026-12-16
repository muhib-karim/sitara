/// Raw `extern "system"` JNI 1.6+ bindings for `app.sitara.music.core.common.SitaraNativeCore`
/// without any external `jni` crate dependency.
/// Function pointer slot indices verified directly against OpenJDK / Android `jni.h` (`JNINativeInterface_`).

use std::borrow::Cow;
use std::collections::HashMap;
use std::ffi::{c_char, c_void, CStr};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::Mutex;

use crate::dsp::{StreamingDsp, StudioDspChain, VocalCrossfeedProcessor, STUDIO_EQ_BAND_COUNT};
use crate::palette::extract_oklch_palette;
use crate::search::{normalize_fold, score_track, LibraryIndex, SearchScratch};
use crate::translit::transliterate_text;

pub type JByte = i8;
pub type JInt = i32;
pub type JLong = i64;
pub type JSize = i32;
pub type JFloat = f32;
pub type JBoolean = u8;

pub type JObject = *mut c_void;
pub type JClass = JObject;
pub type JString = JObject;
pub type JArray = JObject;
pub type JByteArray = JArray;
pub type JIntArray = JArray;
pub type JFloatArray = JArray;

/// Binary-compatible layout of `struct JNINativeInterface_` (JNI 1.6+, slots 0..=232).
#[repr(C)]
pub struct JniNativeInterface {
    pub slots: [*const c_void; 233],
}

/// `JNIEnv *` is a pointer to `const struct JNINativeInterface_ *`.
pub type JniEnv = *const *const JniNativeInterface;

// Verified indices in `struct JNINativeInterface_` (`jni.h`):
#[allow(dead_code)]
const SLOT_FIND_CLASS: usize = 6;
const SLOT_NEW_STRING_UTF: usize = 167;
#[allow(dead_code)]
const SLOT_GET_STRING_UTF_LENGTH: usize = 168;
const SLOT_GET_STRING_UTF_CHARS: usize = 169;
const SLOT_RELEASE_STRING_UTF_CHARS: usize = 170;
const SLOT_GET_ARRAY_LENGTH: usize = 171;
const SLOT_NEW_INT_ARRAY: usize = 179;
const SLOT_NEW_FLOAT_ARRAY: usize = 181;
const SLOT_GET_BYTE_ARRAY_REGION: usize = 200;
const SLOT_GET_INT_ARRAY_REGION: usize = 203;
const SLOT_GET_FLOAT_ARRAY_REGION: usize = 205;
const SLOT_SET_INT_ARRAY_REGION: usize = 211;
const SLOT_SET_FLOAT_ARRAY_REGION: usize = 213;

struct NativeLibraryEntry {
    index: LibraryIndex,
    scratch: SearchScratch,
}

static JNI_SING_PROCESSOR: Mutex<VocalCrossfeedProcessor> =
    Mutex::new(VocalCrossfeedProcessor::new());
static JNI_STUDIO_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());
static JNI_SPECTRUM_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());
static NEXT_LIBRARY_HANDLE: AtomicI64 = AtomicI64::new(1);
static LIBRARY_INDEXES: Mutex<Option<HashMap<i64, NativeLibraryEntry>>> = Mutex::new(None);

type FnNewStringUtf = unsafe extern "system" fn(JniEnv, *const c_char) -> JString;
type FnGetStringUtfChars = unsafe extern "system" fn(JniEnv, JString, *mut JBoolean) -> *const c_char;
type FnReleaseStringUtfChars = unsafe extern "system" fn(JniEnv, JString, *const c_char);
type FnGetArrayLength = unsafe extern "system" fn(JniEnv, JArray) -> JSize;
type FnNewIntArray = unsafe extern "system" fn(JniEnv, JSize) -> JIntArray;
type FnNewFloatArray = unsafe extern "system" fn(JniEnv, JSize) -> JFloatArray;
type FnGetByteArrayRegion = unsafe extern "system" fn(JniEnv, JByteArray, JSize, JSize, *mut JByte);
type FnGetIntArrayRegion = unsafe extern "system" fn(JniEnv, JIntArray, JSize, JSize, *mut JInt);
type FnGetFloatArrayRegion = unsafe extern "system" fn(JniEnv, JFloatArray, JSize, JSize, *mut JFloat);
type FnSetIntArrayRegion = unsafe extern "system" fn(JniEnv, JIntArray, JSize, JSize, *const JInt);
type FnSetFloatArrayRegion = unsafe extern "system" fn(JniEnv, JFloatArray, JSize, JSize, *const JFloat);

#[inline]
unsafe fn jni_slot(env: JniEnv, slot: usize) -> Option<*const c_void> {
    if env.is_null() {
        return None;
    }
    let vtable = *env;
    if vtable.is_null() {
        return None;
    }
    let ptr = *(*vtable).slots.get(slot)?;
    if ptr.is_null() { None } else { Some(ptr) }
}

unsafe fn jstring_to_string(env: JniEnv, jstr: JString) -> String {
    if jstr.is_null() {
        return String::new();
    }
    let Some(get_ptr) = jni_slot(env, SLOT_GET_STRING_UTF_CHARS) else {
        return String::new();
    };
    let Some(rel_ptr) = jni_slot(env, SLOT_RELEASE_STRING_UTF_CHARS) else {
        return String::new();
    };
    let get_fn: FnGetStringUtfChars = std::mem::transmute(get_ptr);
    let rel_fn: FnReleaseStringUtfChars = std::mem::transmute(rel_ptr);

    let mut is_copy: JBoolean = 0;
    let chars = get_fn(env, jstr, &mut is_copy);
    if chars.is_null() {
        return String::new();
    }
    let raw = CStr::from_ptr(chars).to_bytes();
    let out = match std::str::from_utf8(raw) {
        Ok(s) => s.to_owned(),
        Err(_) => decode_mutf8(raw),
    };
    rel_fn(env, jstr, chars);
    out
}

unsafe fn string_to_jstring(env: JniEnv, text: &str) -> JString {
    let Some(new_ptr) = jni_slot(env, SLOT_NEW_STRING_UTF) else {
        return std::ptr::null_mut();
    };
    let new_fn: FnNewStringUtf = std::mem::transmute(new_ptr);
    let mut mutf8 = Vec::with_capacity(text.len() + 4);
    for ch in text.chars() {
        let code = ch as u32;
        if code == 0 {
            mutf8.push(0xC0);
            mutf8.push(0x80);
        } else if code <= 0xFFFF {
            let mut buf = [0u8; 4];
            mutf8.extend_from_slice(ch.encode_utf8(&mut buf).as_bytes());
        } else {
            let u = code - 0x1_0000;
            let hi = 0xD800 + (u >> 10);
            let lo = 0xDC00 + (u & 0x3FF);
            for cp in [hi, lo] {
                mutf8.push((0xE0 | (cp >> 12)) as u8);
                mutf8.push((0x80 | ((cp >> 6) & 0x3F)) as u8);
                mutf8.push((0x80 | (cp & 0x3F)) as u8);
            }
        }
    }
    mutf8.push(0);
    new_fn(env, mutf8.as_ptr().cast())
}

fn decode_mutf8(bytes: &[u8]) -> String {
    let mut out = String::with_capacity(bytes.len());
    let mut i = 0usize;
    while i < bytes.len() {
        let b0 = bytes[i];
        if b0 < 0x80 {
            out.push(b0 as char);
            i += 1;
        } else if (b0 & 0xE0) == 0xC0 && i + 1 < bytes.len() {
            let b1 = bytes[i + 1];
            let cp = (((b0 & 0x1F) as u32) << 6) | ((b1 & 0x3F) as u32);
            out.push(char::from_u32(cp).unwrap_or('\u{FFFD}'));
            i += 2;
        } else if (b0 & 0xF0) == 0xE0 && i + 2 < bytes.len() {
            let b1 = bytes[i + 1];
            let b2 = bytes[i + 2];
            let cp = (((b0 & 0x0F) as u32) << 12) | (((b1 & 0x3F) as u32) << 6) | ((b2 & 0x3F) as u32);
            if (0xD800..=0xDBFF).contains(&cp) && i + 5 < bytes.len() && (bytes[i + 3] & 0xF0) == 0xE0 {
                let lo = (((bytes[i + 3] & 0x0F) as u32) << 12)
                    | (((bytes[i + 4] & 0x3F) as u32) << 6)
                    | ((bytes[i + 5] & 0x3F) as u32);
                if (0xDC00..=0xDFFF).contains(&lo) {
                    let full = 0x1_0000 + (((cp - 0xD800) << 10) | (lo - 0xDC00));
                    out.push(char::from_u32(full).unwrap_or('\u{FFFD}'));
                    i += 6;
                    continue;
                }
            }
            out.push(char::from_u32(cp).unwrap_or('\u{FFFD}'));
            i += 3;
        } else {
            out.push('\u{FFFD}');
            i += 1;
        }
    }
    out
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeSearchScore(query: String, title: String, artist: String, album: String): Float`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(
    env: JniEnv,
    _cls: JClass,
    query: JString,
    title: JString,
    artist: JString,
    album: JString,
) -> JFloat {
    if env.is_null() {
        return 0.0;
    }
    let q = jstring_to_string(env, query);
    let t = jstring_to_string(env, title);
    let a = jstring_to_string(env, artist);
    let al = jstring_to_string(env, album);
    let q_norm = normalize_fold(&q);
    score_track(&q_norm, &t, &a, &al)
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeExtractOklchPalette(colors: IntArray, dark: Boolean): IntArray`
/// Returns 9 ARGB ints: `[accent, onAccent, backdropTop, backdropBottom, content, mesh0..3]`.
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(
    env: JniEnv,
    _cls: JClass,
    colors: JIntArray,
    dark: JBoolean,
) -> JIntArray {
    if env.is_null() {
        return std::ptr::null_mut();
    }
    let Some(new_int_arr_ptr) = jni_slot(env, SLOT_NEW_INT_ARRAY) else {
        return std::ptr::null_mut();
    };
    let Some(set_int_reg_ptr) = jni_slot(env, SLOT_SET_INT_ARRAY_REGION) else {
        return std::ptr::null_mut();
    };
    let new_int_arr: FnNewIntArray = std::mem::transmute(new_int_arr_ptr);
    let set_int_reg: FnSetIntArrayRegion = std::mem::transmute(set_int_reg_ptr);

    let is_dark = dark != 0;
    let theme = if !colors.is_null() {
        let arr_len = jni_slot(env, SLOT_GET_ARRAY_LENGTH).map_or(0, |p| {
            let len_fn: FnGetArrayLength = std::mem::transmute(p);
            len_fn(env, colors).max(0) as usize
        });
        let read_len = arr_len.min(256 * 256);
        if read_len > 0 {
            if let Some(get_ints_ptr) = jni_slot(env, SLOT_GET_INT_ARRAY_REGION) {
                let get_ints: FnGetIntArrayRegion = std::mem::transmute(get_ints_ptr);
                let mut argb_buf = vec![0i32; read_len];
                get_ints(env, colors, 0, read_len as JSize, argb_buf.as_mut_ptr());
                let step = ((read_len + 2303) / 2304).max(1);
                let mut rgba = Vec::with_capacity(((read_len + step - 1) / step) * 4);
                let mut idx = 0usize;
                while idx < read_len {
                    let c = argb_buf[idx] as u32;
                    rgba.push(((c >> 16) & 0xFF) as u8);
                    rgba.push(((c >> 8) & 0xFF) as u8);
                    rgba.push((c & 0xFF) as u8);
                    rgba.push(((c >> 24) & 0xFF) as u8);
                    idx += step;
                }
                extract_oklch_palette(&rgba, rgba.len() / 4, 1, is_dark)
            } else {
                extract_oklch_palette(&[], 0, 0, is_dark)
            }
        } else {
            extract_oklch_palette(&[], 0, 0, is_dark)
        }
    } else {
        extract_oklch_palette(&[], 0, 0, is_dark)
    };

    let out_arr = new_int_arr(env, 9);
    if out_arr.is_null() {
        return std::ptr::null_mut();
    }
    let content = if is_dark { 0xFFFF_FFFFu32 } else { 0xFF08_0808u32 };
    let c8 = theme.to_argb_array();
    let packed: [JInt; 9] = [
        c8[0] as JInt,
        c8[1] as JInt,
        c8[2] as JInt,
        c8[3] as JInt,
        content as JInt,
        c8[4] as JInt,
        c8[5] as JInt,
        c8[6] as JInt,
        c8[7] as JInt,
    ];
    set_int_reg(env, out_arr, 0, 9, packed.as_ptr());
    out_arr
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeProcessSingCrossfeed(samples: FloatArray, frameCount: Int, sampleRate: Int, vocalCut: Float, crossfeedStrength: Float): Boolean`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed(
    env: JniEnv,
    _cls: JClass,
    samples: JFloatArray,
    frame_count: JInt,
    sample_rate: JInt,
    vocal_cut: JFloat,
    crossfeed_strength: JFloat,
) -> JBoolean {
    if env.is_null() || samples.is_null() || frame_count <= 0 || sample_rate < 8_000 {
        return 0;
    }
    let Some(len_ptr) = jni_slot(env, SLOT_GET_ARRAY_LENGTH) else {
        return 0;
    };
    let Some(get_f_ptr) = jni_slot(env, SLOT_GET_FLOAT_ARRAY_REGION) else {
        return 0;
    };
    let Some(set_f_ptr) = jni_slot(env, SLOT_SET_FLOAT_ARRAY_REGION) else {
        return 0;
    };
    let len_fn: FnGetArrayLength = std::mem::transmute(len_ptr);
    let get_f: FnGetFloatArrayRegion = std::mem::transmute(get_f_ptr);
    let set_f: FnSetFloatArrayRegion = std::mem::transmute(set_f_ptr);

    let arr_len = len_fn(env, samples);
    let needed = (frame_count as usize).saturating_mul(2);
    if arr_len < 2 || (arr_len as usize) < needed || needed > 16 * 1024 * 1024 {
        return 0;
    }

    let mut stack_buf = [0.0f32; 1024];
    let mut heap_buf = Vec::new();
    let buf: &mut [f32] = if needed <= stack_buf.len() {
        &mut stack_buf[..needed]
    } else {
        heap_buf.resize(needed, 0.0);
        heap_buf.as_mut_slice()
    };
    get_f(env, samples, 0, needed as JSize, buf.as_mut_ptr());
    {
        let mut proc = JNI_SING_PROCESSOR
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        proc.process_interleaved_f32(buf, sample_rate as u32, vocal_cut, crossfeed_strength);
    }
    set_f(env, samples, 0, needed as JSize, buf.as_ptr());
    1
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeTransliterate(text: String): String?`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(
    env: JniEnv,
    _cls: JClass,
    text: JString,
) -> JString {
    if env.is_null() || text.is_null() {
        return std::ptr::null_mut();
    }
    let input = jstring_to_string(env, text);
    let rom = transliterate_text(&input);
    if rom.is_empty() {
        std::ptr::null_mut()
    } else {
        string_to_jstring(env, &rom)
    }
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeDetectCamelotAndBpm(monoSamples: FloatArray, sampleRate: Int): String?`
/// Returns `"<camelot>|<musicalKey>|<bpmInt>"` (e.g. `"8A|A minor|126"`), or `null` if silence/undetected.
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm(
    env: JniEnv,
    _cls: JClass,
    mono_samples: JFloatArray,
    sample_rate: JInt,
) -> JString {
    if env.is_null() || mono_samples.is_null() || sample_rate <= 0 {
        return std::ptr::null_mut();
    }
    let Some(len_ptr) = jni_slot(env, SLOT_GET_ARRAY_LENGTH) else {
        return std::ptr::null_mut();
    };
    let Some(get_f_ptr) = jni_slot(env, SLOT_GET_FLOAT_ARRAY_REGION) else {
        return std::ptr::null_mut();
    };
    let len_fn: FnGetArrayLength = std::mem::transmute(len_ptr);
    let get_f: FnGetFloatArrayRegion = std::mem::transmute(get_f_ptr);

    let count = len_fn(env, mono_samples);
    if count <= 0 || count > 16 * 1024 * 1024 {
        return std::ptr::null_mut();
    }
    let mut buf = vec![0.0f32; count as usize];
    get_f(env, mono_samples, 0, count, buf.as_mut_ptr());

    let fft_size = if count as usize >= 1024 { 1024 } else { 256 };
    let mut dsp = StreamingDsp::new(fft_size, 24);
    let _ = dsp.feed_f32(&buf, 1, sample_rate as u32);
    let bpm = dsp.bpm_estimate().round() as i32;
    if bpm <= 0 {
        return std::ptr::null_mut();
    }
    let (camelot, musical) = dsp.camelot_and_musical_key();
    let out = format!("{camelot}|{musical}|{bpm}");
    string_to_jstring(env, &out)
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeCreateLibraryIndex(packedUtf8: ByteArray): Long`
/// Parses `\x1E`-separated records with `\x1F`-separated fields (`title\x1Fartist\x1Falbum`).
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(
    env: JniEnv,
    _cls: JClass,
    packed_utf8: JByteArray,
) -> JLong {
    if env.is_null() || packed_utf8.is_null() {
        return 0;
    }
    let Some(len_ptr) = jni_slot(env, SLOT_GET_ARRAY_LENGTH) else {
        return 0;
    };
    let Some(get_b_ptr) = jni_slot(env, SLOT_GET_BYTE_ARRAY_REGION) else {
        return 0;
    };
    let len_fn: FnGetArrayLength = std::mem::transmute(len_ptr);
    let get_b: FnGetByteArrayRegion = std::mem::transmute(get_b_ptr);

    let len = len_fn(env, packed_utf8);
    if len < 0 || len > 128 * 1024 * 1024 {
        return 0;
    }
    let index = if len == 0 {
        LibraryIndex::default()
    } else {
        let mut raw = vec![0u8; len as usize];
        get_b(env, packed_utf8, 0, len, raw.as_mut_ptr().cast::<JByte>());
        let text: Cow<'_, str> = match std::str::from_utf8(&raw) {
            Ok(s) => Cow::Borrowed(s),
            Err(_) => String::from_utf8_lossy(&raw),
        };
        LibraryIndex::from_packed_records(&text)
    };

    let handle = NEXT_LIBRARY_HANDLE.fetch_add(1, Ordering::Relaxed);
    let entry = NativeLibraryEntry {
        index,
        scratch: SearchScratch::new(),
    };
    let mut table = LIBRARY_INDEXES
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    table.get_or_insert_with(HashMap::new).insert(handle, entry);
    handle
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeQueryLibraryIndex(handle: Long, query: String, limit: Int): IntArray?`
/// Returns interleaved `[idx0, score0, idx1, score1, ...]` with scores scaled to `0..=20_000`.
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(
    env: JniEnv,
    _cls: JClass,
    handle: JLong,
    query: JString,
    limit: JInt,
) -> JIntArray {
    if env.is_null() || handle <= 0 {
        return std::ptr::null_mut();
    }
    let Some(new_int_arr_ptr) = jni_slot(env, SLOT_NEW_INT_ARRAY) else {
        return std::ptr::null_mut();
    };
    let Some(set_int_reg_ptr) = jni_slot(env, SLOT_SET_INT_ARRAY_REGION) else {
        return std::ptr::null_mut();
    };
    let new_int_arr: FnNewIntArray = std::mem::transmute(new_int_arr_ptr);
    let set_int_reg: FnSetIntArrayRegion = std::mem::transmute(set_int_reg_ptr);

    if limit <= 0 || query.is_null() {
        return new_int_arr(env, 0);
    }
    let q = jstring_to_string(env, query);
    if normalize_fold(&q).is_empty() {
        return new_int_arr(env, 0);
    }

    let packed: Option<Vec<JInt>> = {
        let mut table = LIBRARY_INDEXES
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        table.as_mut().and_then(|map| {
            map.get_mut(&handle).map(|entry| {
                let hits = entry
                    .index
                    .search_with_scratch(&q, limit as usize, &mut entry.scratch);
                let mut out = Vec::with_capacity(hits.len() * 2);
                for hit in hits {
                    let scaled = if hit.score <= 0.0 {
                        0
                    } else {
                        ((hit.score.clamp(0.0, 1.0) * 20_000.0).round() as JInt).clamp(1, 20_000)
                    };
                    out.push(hit.index as JInt);
                    out.push(scaled);
                }
                out
            })
        })
    };

    let Some(packed) = packed else {
        return std::ptr::null_mut();
    };
    let out_arr = new_int_arr(env, packed.len() as JSize);
    if out_arr.is_null() {
        return std::ptr::null_mut();
    }
    if !packed.is_empty() {
        set_int_reg(env, out_arr, 0, packed.len() as JSize, packed.as_ptr());
    }
    out_arr
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeFreeLibraryIndex(handle: Long): Boolean`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*`.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(
    _env: JniEnv,
    _cls: JClass,
    handle: JLong,
) -> JBoolean {
    if handle <= 0 {
        return 0;
    }
    let mut table = LIBRARY_INDEXES
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    let removed = table
        .as_mut()
        .and_then(|map| map.remove(&handle))
        .is_some();
    if removed { 1 } else { 0 }
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeProcessStudioChain(samples: FloatArray, frameCount: Int, sampleRate: Int, bandsDb: FloatArray, preampDb: Float, spatialWidth: Float, bassWarmth: Float, vocalCut: Float, crossfeedStrength: Float, eqEnabled: Boolean): Boolean`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain(
    env: JniEnv,
    _cls: JClass,
    samples: JFloatArray,
    frame_count: JInt,
    sample_rate: JInt,
    bands_db: JFloatArray,
    preamp_db: JFloat,
    spatial_width: JFloat,
    bass_warmth: JFloat,
    vocal_cut: JFloat,
    crossfeed_strength: JFloat,
    eq_enabled: JBoolean,
) -> JBoolean {
    if env.is_null() || samples.is_null() || frame_count <= 0 || sample_rate < 8_000 {
        return 0;
    }
    let Some(len_ptr) = jni_slot(env, SLOT_GET_ARRAY_LENGTH) else {
        return 0;
    };
    let Some(get_f_ptr) = jni_slot(env, SLOT_GET_FLOAT_ARRAY_REGION) else {
        return 0;
    };
    let Some(set_f_ptr) = jni_slot(env, SLOT_SET_FLOAT_ARRAY_REGION) else {
        return 0;
    };
    let len_fn: FnGetArrayLength = std::mem::transmute(len_ptr);
    let get_f: FnGetFloatArrayRegion = std::mem::transmute(get_f_ptr);
    let set_f: FnSetFloatArrayRegion = std::mem::transmute(set_f_ptr);

    let arr_len = len_fn(env, samples);
    let needed = (frame_count as usize).saturating_mul(2);
    if arr_len < 2 || (arr_len as usize) < needed || needed > 16 * 1024 * 1024 {
        return 0;
    }

    let mut bands = [0.0f32; STUDIO_EQ_BAND_COUNT];
    if !bands_db.is_null() {
        let bands_len = (len_fn(env, bands_db).max(0) as usize).min(STUDIO_EQ_BAND_COUNT);
        if bands_len > 0 {
            get_f(env, bands_db, 0, bands_len as JSize, bands.as_mut_ptr());
        }
    }

    let mut stack_buf = [0.0f32; 2048];
    let mut heap_buf = Vec::new();
    let buf: &mut [f32] = if needed <= stack_buf.len() {
        &mut stack_buf[..needed]
    } else {
        heap_buf.resize(needed, 0.0);
        heap_buf.as_mut_slice()
    };
    get_f(env, samples, 0, needed as JSize, buf.as_mut_ptr());
    {
        let mut chain = JNI_STUDIO_DSP
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        chain.process_interleaved_f32(
            buf,
            sample_rate as u32,
            &bands,
            preamp_db,
            spatial_width,
            bass_warmth,
            vocal_cut,
            crossfeed_strength,
            eq_enabled != 0,
        );
    }
    set_f(env, samples, 0, needed as JSize, buf.as_ptr());
    1
}

/// Kotlin signature (`app.sitara.music.core.common.SitaraNativeCore`):
/// `external fun nativeAnalyzeSpectrum(samples: FloatArray, frameCount: Int, channels: Int, sampleRate: Int, bandCount: Int): FloatArray?`
///
/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(
    env: JniEnv,
    _cls: JClass,
    samples: JFloatArray,
    frame_count: JInt,
    channels: JInt,
    sample_rate: JInt,
    band_count: JInt,
) -> JFloatArray {
    if env.is_null()
        || samples.is_null()
        || frame_count <= 0
        || channels <= 0
        || sample_rate <= 0
        || band_count <= 0
    {
        return std::ptr::null_mut();
    }
    let Some(len_ptr) = jni_slot(env, SLOT_GET_ARRAY_LENGTH) else {
        return std::ptr::null_mut();
    };
    let Some(get_f_ptr) = jni_slot(env, SLOT_GET_FLOAT_ARRAY_REGION) else {
        return std::ptr::null_mut();
    };
    let Some(new_f_ptr) = jni_slot(env, SLOT_NEW_FLOAT_ARRAY) else {
        return std::ptr::null_mut();
    };
    let Some(set_f_ptr) = jni_slot(env, SLOT_SET_FLOAT_ARRAY_REGION) else {
        return std::ptr::null_mut();
    };
    let len_fn: FnGetArrayLength = std::mem::transmute(len_ptr);
    let get_f: FnGetFloatArrayRegion = std::mem::transmute(get_f_ptr);
    let new_f: FnNewFloatArray = std::mem::transmute(new_f_ptr);
    let set_f: FnSetFloatArrayRegion = std::mem::transmute(set_f_ptr);

    let arr_len = len_fn(env, samples);
    let needed = (frame_count as usize).saturating_mul(channels as usize);
    if arr_len <= 0 || needed == 0 || (arr_len as usize) < needed || needed > 16 * 1024 * 1024 {
        return std::ptr::null_mut();
    }

    let mut stack_buf = [0.0f32; 2048];
    let mut heap_buf = Vec::new();
    let buf: &mut [f32] = if needed <= stack_buf.len() {
        &mut stack_buf[..needed]
    } else {
        heap_buf.resize(needed, 0.0);
        heap_buf.as_mut_slice()
    };
    get_f(env, samples, 0, needed as JSize, buf.as_mut_ptr());

    let result = {
        let mut chain = JNI_SPECTRUM_DSP
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner());
        chain.analyze_spectrum_f32(
            buf,
            channels as usize,
            sample_rate as u32,
            band_count as usize,
        )
    };

    let Some(vals) = result else {
        return std::ptr::null_mut();
    };
    let out_arr = new_f(env, vals.len() as JSize);
    if out_arr.is_null() {
        return std::ptr::null_mut();
    }
    if !vals.is_empty() {
        set_f(env, out_arr, 0, vals.len() as JSize, vals.as_ptr());
    }
    out_arr
}
