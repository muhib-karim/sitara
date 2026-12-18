/// Raw `extern "system"` JNI 1.6+ bindings for `app.sitara.music.core.common.SitaraNativeCore`.

use std::borrow::Cow;
use std::collections::HashMap;
use std::ffi::{c_char, c_void, CStr};
use std::sync::atomic::{AtomicI64, Ordering};
use std::sync::Mutex;

use crate::dsp::{StreamingDsp, StudioDspChain, VocalCrossfeedProcessor, STUDIO_EQ_BAND_COUNT};
use crate::palette::extract_oklch_palette;
use crate::search::{normalize_fold, scale_hit_score, score_track, LibraryIndex, SearchScratch};
use crate::translit::transliterate_text;

pub type JByte = i8; pub type JInt = i32; pub type JLong = i64; pub type JSize = i32; pub type JFloat = f32; pub type JBoolean = u8;
pub type JObject = *mut c_void; pub type JClass = JObject; pub type JString = JObject; pub type JArray = JObject;
pub type JByteArray = JArray; pub type JIntArray = JArray; pub type JFloatArray = JArray;

#[repr(C)]
pub struct JniNativeInterface { pub slots: [*const c_void; 233] }
pub type JniEnv = *const *const JniNativeInterface;

const SLOT_NEW_STRING_UTF: usize = 167;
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

struct NativeLibraryEntry { index: LibraryIndex, scratch: SearchScratch }

static JNI_SING_PROCESSOR: Mutex<VocalCrossfeedProcessor> = Mutex::new(VocalCrossfeedProcessor::new());
static JNI_STUDIO_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());
static JNI_SPECTRUM_DSP: Mutex<StudioDspChain> = Mutex::new(StudioDspChain::new());
static NEXT_LIBRARY_HANDLE: AtomicI64 = AtomicI64::new(1);
static LIBRARY_INDEXES: Mutex<Option<HashMap<i64, NativeLibraryEntry>>> = Mutex::new(None);

type FnNewStringUtf = unsafe extern "system" fn(JniEnv, *const c_char) -> JString;
type FnGetStringUtfChars = unsafe extern "system" fn(JniEnv, JString, *mut JBoolean) -> *const c_char;
type FnReleaseStringUtfChars = unsafe extern "system" fn(JniEnv, JString, *const c_char);
type FnGetArrayLength = unsafe extern "system" fn(JniEnv, JArray) -> JSize;
type FnNewArray = unsafe extern "system" fn(JniEnv, JSize) -> JArray;
type FnGetByteRegion = unsafe extern "system" fn(JniEnv, JByteArray, JSize, JSize, *mut JByte);
type FnGetIntRegion = unsafe extern "system" fn(JniEnv, JIntArray, JSize, JSize, *mut JInt);
type FnGetFloatRegion = unsafe extern "system" fn(JniEnv, JFloatArray, JSize, JSize, *mut JFloat);
type FnSetIntRegion = unsafe extern "system" fn(JniEnv, JIntArray, JSize, JSize, *const JInt);
type FnSetFloatRegion = unsafe extern "system" fn(JniEnv, JFloatArray, JSize, JSize, *const JFloat);

#[inline] fn lock_unpoison<T>(m: &Mutex<T>) -> std::sync::MutexGuard<'_, T> { m.lock().unwrap_or_else(|p| p.into_inner()) }
#[inline] unsafe fn jni_slot(env: JniEnv, slot: usize) -> Option<*const c_void> {
    if env.is_null() { return None; }
    let vtable = *env;
    if vtable.is_null() { return None; }
    let ptr = *(*vtable).slots.get(slot)?;
    (!ptr.is_null()).then_some(ptr)
}
macro_rules! jni_fn { ($env:expr, $slot:expr, $ty:ty) => { std::mem::transmute::<*const c_void, $ty>(jni_slot($env, $slot)?) }; }

unsafe fn jstring_to_string(env: JniEnv, jstr: JString) -> String {
    if jstr.is_null() { return String::new(); }
    let (Some(gp), Some(rp)) = (jni_slot(env, SLOT_GET_STRING_UTF_CHARS), jni_slot(env, SLOT_RELEASE_STRING_UTF_CHARS)) else { return String::new() };
    let (get_fn, rel_fn): (FnGetStringUtfChars, FnReleaseStringUtfChars) = (std::mem::transmute(gp), std::mem::transmute(rp));
    let mut is_copy: JBoolean = 0;
    let chars = get_fn(env, jstr, &mut is_copy);
    if chars.is_null() { return String::new(); }
    let raw = CStr::from_ptr(chars).to_bytes();
    let out = match std::str::from_utf8(raw) { Ok(s) => s.to_owned(), Err(_) => decode_mutf8(raw) };
    rel_fn(env, jstr, chars);
    out
}

unsafe fn string_to_jstring(env: JniEnv, text: &str) -> JString {
    let Some(np) = jni_slot(env, SLOT_NEW_STRING_UTF) else { return std::ptr::null_mut() };
    let new_fn: FnNewStringUtf = std::mem::transmute(np);
    if text.is_ascii() && !text.as_bytes().contains(&0) {
        if text.len() < 512 {
            let mut stack = [0u8; 512];
            stack[..text.len()].copy_from_slice(text.as_bytes());
            return new_fn(env, stack.as_ptr().cast());
        }
        let mut buf = Vec::with_capacity(text.len() + 1);
        buf.extend_from_slice(text.as_bytes()); buf.push(0);
        return new_fn(env, buf.as_ptr().cast());
    }
    let mut mutf8 = Vec::with_capacity(text.len() + 4);
    for ch in text.chars() {
        let code = ch as u32;
        if code == 0 { mutf8.extend_from_slice(&[0xC0, 0x80]); }
        else if code <= 0xFFFF { mutf8.extend_from_slice(ch.encode_utf8(&mut [0u8; 4]).as_bytes()); }
        else {
            let u = code - 0x1_0000;
            for cp in [0xD800 + (u >> 10), 0xDC00 + (u & 0x3FF)] {
                mutf8.extend_from_slice(&[(0xE0 | (cp >> 12)) as u8, (0x80 | ((cp >> 6) & 0x3F)) as u8, (0x80 | (cp & 0x3F)) as u8]);
            }
        }
    }
    mutf8.push(0);
    new_fn(env, mutf8.as_ptr().cast())
}

fn decode_mutf8(bytes: &[u8]) -> String {
    let (mut out, mut i) = (String::with_capacity(bytes.len()), 0usize);
    while i < bytes.len() {
        let b0 = bytes[i];
        if b0 < 0x80 { out.push(b0 as char); i += 1; }
        else if (b0 & 0xE0) == 0xC0 && i + 1 < bytes.len() {
            out.push(char::from_u32((((b0 & 0x1F) as u32) << 6) | ((bytes[i + 1] & 0x3F) as u32)).unwrap_or('\u{FFFD}'));
            i += 2;
        } else if (b0 & 0xF0) == 0xE0 && i + 2 < bytes.len() {
            let cp = (((b0 & 0x0F) as u32) << 12) | (((bytes[i + 1] & 0x3F) as u32) << 6) | ((bytes[i + 2] & 0x3F) as u32);
            if (0xD800..=0xDBFF).contains(&cp) && i + 5 < bytes.len() && (bytes[i + 3] & 0xF0) == 0xE0 {
                let lo = (((bytes[i + 3] & 0x0F) as u32) << 12) | (((bytes[i + 4] & 0x3F) as u32) << 6) | ((bytes[i + 5] & 0x3F) as u32);
                if (0xDC00..=0xDFFF).contains(&lo) { out.push(char::from_u32(0x1_0000 + (((cp - 0xD800) << 10) | (lo - 0xDC00))).unwrap_or('\u{FFFD}')); i += 6; continue; }
            }
            out.push(char::from_u32(cp).unwrap_or('\u{FFFD}'));
            i += 3;
        } else { out.push('\u{FFFD}'); i += 1; }
    }
    out
}

unsafe fn with_float_buf<R>(env: JniEnv, arr: JFloatArray, needed: usize, write_back: bool, f: impl FnOnce(&mut [f32]) -> R) -> Option<R> {
    if env.is_null() || arr.is_null() || needed == 0 || needed > 16 * 1024 * 1024 { return None; }
    let (len_fn, get_f) = (jni_fn!(env, SLOT_GET_ARRAY_LENGTH, FnGetArrayLength), jni_fn!(env, SLOT_GET_FLOAT_ARRAY_REGION, FnGetFloatRegion));
    let set_f = if write_back { Some(jni_fn!(env, SLOT_SET_FLOAT_ARRAY_REGION, FnSetFloatRegion)) } else { None };
    let arr_len = len_fn(env, arr);
    if arr_len <= 0 || (arr_len as usize) < needed { return None; }
    let (mut stack_buf, mut heap_buf) = ([0.0f32; 2048], Vec::new());
    let buf: &mut [f32] = if needed <= stack_buf.len() { &mut stack_buf[..needed] } else { heap_buf.resize(needed, 0.0); &mut heap_buf };
    get_f(env, arr, 0, needed as JSize, buf.as_mut_ptr());
    let res = f(buf);
    if let Some(sf) = set_f { sf(env, arr, 0, needed as JSize, buf.as_ptr()); }
    Some(res)
}

unsafe fn new_int_array_from(env: JniEnv, vals: &[JInt]) -> Option<JIntArray> {
    let arr = jni_fn!(env, SLOT_NEW_INT_ARRAY, FnNewArray)(env, vals.len() as JSize);
    if arr.is_null() { return None; }
    if !vals.is_empty() { jni_fn!(env, SLOT_SET_INT_ARRAY_REGION, FnSetIntRegion)(env, arr, 0, vals.len() as JSize, vals.as_ptr()); }
    Some(arr)
}

unsafe fn new_float_array_from(env: JniEnv, vals: &[JFloat]) -> JFloatArray {
    let Some((new_f, set_f)) = (|| Some((jni_fn!(env, SLOT_NEW_FLOAT_ARRAY, FnNewArray), jni_fn!(env, SLOT_SET_FLOAT_ARRAY_REGION, FnSetFloatRegion))))() else { return std::ptr::null_mut() };
    let arr = new_f(env, vals.len() as JSize);
    if !arr.is_null() && !vals.is_empty() { set_f(env, arr, 0, vals.len() as JSize, vals.as_ptr()); }
    arr
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeSearchScore(env: JniEnv, _cls: JClass, query: JString, title: JString, artist: JString, album: JString) -> JFloat {
    if env.is_null() { return 0.0; }
    score_track(&normalize_fold(&jstring_to_string(env, query)), &jstring_to_string(env, title), &jstring_to_string(env, artist), &jstring_to_string(env, album))
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeExtractOklchPalette(env: JniEnv, _cls: JClass, colors: JIntArray, dark: JBoolean) -> JIntArray {
    if env.is_null() { return std::ptr::null_mut(); }
    let is_dark = dark != 0;
    let theme = (|| {
        if colors.is_null() { return None; }
        let (len_fn, get_ints) = (jni_fn!(env, SLOT_GET_ARRAY_LENGTH, FnGetArrayLength), jni_fn!(env, SLOT_GET_INT_ARRAY_REGION, FnGetIntRegion));
        let read_len = (len_fn(env, colors).max(0) as usize).min(256 * 256);
        if read_len == 0 { return None; }
        let (mut stack, mut heap) = ([0i32; 2304], Vec::new());
        let buf: &mut [i32] = if read_len <= stack.len() { &mut stack[..read_len] } else { heap.resize(read_len, 0); &mut heap };
        get_ints(env, colors, 0, read_len as JSize, buf.as_mut_ptr());
        let step = ((read_len + 2303) / 2304).max(1);
        let (mut rgba, mut idx, mut px) = ([0u8; 2304 * 4], 0usize, 0usize);
        while idx < read_len && px < 2304 {
            let c = buf[idx] as u32; let o = px * 4;
            (rgba[o], rgba[o + 1], rgba[o + 2], rgba[o + 3]) = (((c >> 16) & 0xFF) as u8, ((c >> 8) & 0xFF) as u8, (c & 0xFF) as u8, ((c >> 24) & 0xFF) as u8);
            idx += step; px += 1;
        }
        Some(extract_oklch_palette(&rgba[..px * 4], px, 1, is_dark))
    })().unwrap_or_else(|| extract_oklch_palette(&[], 0, 0, is_dark));
    let (content, c8) = (if is_dark { 0xFFFF_FFFFu32 } else { 0xFF08_0808u32 }, theme.to_argb_array());
    new_int_array_from(env, &[c8[0] as JInt, c8[1] as JInt, c8[2] as JInt, c8[3] as JInt, content as JInt, c8[4] as JInt, c8[5] as JInt, c8[6] as JInt, c8[7] as JInt]).unwrap_or(std::ptr::null_mut())
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessSingCrossfeed(env: JniEnv, _cls: JClass, samples: JFloatArray, frame_count: JInt, sample_rate: JInt, vocal_cut: JFloat, crossfeed_strength: JFloat) -> JBoolean {
    if frame_count <= 0 || sample_rate < 8_000 { return 0; }
    u8::from(with_float_buf(env, samples, (frame_count as usize).saturating_mul(2), true, |buf| {
        lock_unpoison(&JNI_SING_PROCESSOR).process_interleaved_f32(buf, sample_rate as u32, vocal_cut, crossfeed_strength);
    }).is_some())
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeTransliterate(env: JniEnv, _cls: JClass, text: JString) -> JString {
    if env.is_null() || text.is_null() { return std::ptr::null_mut(); }
    let rom = transliterate_text(&jstring_to_string(env, text));
    if rom.is_empty() { std::ptr::null_mut() } else { string_to_jstring(env, &rom) }
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeDetectCamelotAndBpm(env: JniEnv, _cls: JClass, mono_samples: JFloatArray, sample_rate: JInt) -> JString {
    if env.is_null() || mono_samples.is_null() || sample_rate <= 0 { return std::ptr::null_mut(); }
    let Some(len_fn) = (|| Some(jni_fn!(env, SLOT_GET_ARRAY_LENGTH, FnGetArrayLength)))() else { return std::ptr::null_mut() };
    let count = len_fn(env, mono_samples);
    if count <= 0 || count > 16 * 1024 * 1024 { return std::ptr::null_mut(); }
    with_float_buf(env, mono_samples, count as usize, false, |buf| {
        let mut dsp = StreamingDsp::new(if buf.len() >= 1024 { 1024 } else { 256 }, 24);
        let _ = dsp.feed_f32(buf, 1, sample_rate as u32);
        let bpm = dsp.bpm_estimate().round() as i32;
        if bpm <= 0 { return None; }
        let (camelot, musical) = dsp.camelot_and_musical_key();
        Some(format!("{camelot}|{musical}|{bpm}"))
    }).flatten().map_or(std::ptr::null_mut(), |s| string_to_jstring(env, &s))
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeCreateLibraryIndex(env: JniEnv, _cls: JClass, packed_utf8: JByteArray) -> JLong {
    if env.is_null() || packed_utf8.is_null() { return 0; }
    let Some((len_fn, get_b)) = (|| Some((jni_fn!(env, SLOT_GET_ARRAY_LENGTH, FnGetArrayLength), jni_fn!(env, SLOT_GET_BYTE_ARRAY_REGION, FnGetByteRegion))))() else { return 0 };
    let len = len_fn(env, packed_utf8);
    if len < 0 || len > 128 * 1024 * 1024 { return 0; }
    let index = if len == 0 {
        LibraryIndex::default()
    } else {
        let mut raw = vec![0u8; len as usize];
        get_b(env, packed_utf8, 0, len, raw.as_mut_ptr().cast::<JByte>());
        let text: Cow<'_, str> = match std::str::from_utf8(&raw) { Ok(s) => Cow::Borrowed(s), Err(_) => String::from_utf8_lossy(&raw) };
        LibraryIndex::from_packed_records(&text)
    };
    let handle = NEXT_LIBRARY_HANDLE.fetch_add(1, Ordering::Relaxed);
    lock_unpoison(&LIBRARY_INDEXES).get_or_insert_with(HashMap::new).insert(handle, NativeLibraryEntry { index, scratch: SearchScratch::new() });
    handle
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeQueryLibraryIndex(env: JniEnv, _cls: JClass, handle: JLong, query: JString, limit: JInt) -> JIntArray {
    if env.is_null() || handle <= 0 { return std::ptr::null_mut(); }
    if limit <= 0 || query.is_null() { return new_int_array_from(env, &[]).unwrap_or(std::ptr::null_mut()); }
    let q = jstring_to_string(env, query);
    if normalize_fold(&q).is_empty() { return new_int_array_from(env, &[]).unwrap_or(std::ptr::null_mut()); }
    lock_unpoison(&LIBRARY_INDEXES).as_mut().and_then(|map| map.get_mut(&handle).map(|entry| {
        let hits = entry.index.search_with_scratch(&q, limit as usize, &mut entry.scratch);
        let mut out = Vec::with_capacity(hits.len() * 2);
        for hit in hits { out.push(hit.index as JInt); out.push(scale_hit_score(hit.score) as JInt); }
        out
    })).and_then(|vals| new_int_array_from(env, &vals)).unwrap_or(std::ptr::null_mut())
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*`.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeFreeLibraryIndex(_env: JniEnv, _cls: JClass, handle: JLong) -> JBoolean {
    if handle <= 0 { 0 } else { u8::from(lock_unpoison(&LIBRARY_INDEXES).as_mut().and_then(|m| m.remove(&handle)).is_some()) }
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeProcessStudioChain(env: JniEnv, _cls: JClass, samples: JFloatArray, frame_count: JInt, sample_rate: JInt, bands_db: JFloatArray, preamp_db: JFloat, spatial_width: JFloat, bass_warmth: JFloat, vocal_cut: JFloat, crossfeed_strength: JFloat, eq_enabled: JBoolean) -> JBoolean {
    if env.is_null() || frame_count <= 0 || sample_rate < 8_000 { return 0; }
    let mut bands = [0.0f32; STUDIO_EQ_BAND_COUNT];
    if !bands_db.is_null() {
        if let Some((len_fn, get_f)) = (|| Some((jni_fn!(env, SLOT_GET_ARRAY_LENGTH, FnGetArrayLength), jni_fn!(env, SLOT_GET_FLOAT_ARRAY_REGION, FnGetFloatRegion))))() {
            let blen = (len_fn(env, bands_db).max(0) as usize).min(STUDIO_EQ_BAND_COUNT);
            if blen > 0 { get_f(env, bands_db, 0, blen as JSize, bands.as_mut_ptr()); }
        }
    }
    u8::from(with_float_buf(env, samples, (frame_count as usize).saturating_mul(2), true, |buf| {
        lock_unpoison(&JNI_STUDIO_DSP).process_interleaved_f32(buf, sample_rate as u32, &bands, preamp_db, spatial_width, bass_warmth, vocal_cut, crossfeed_strength, eq_enabled != 0);
    }).is_some())
}

/// # Safety
/// Must be called by JVM/ART with a valid `JNIEnv*` and JNI local references.
#[no_mangle]
pub unsafe extern "system" fn Java_app_sitara_music_core_common_SitaraNativeCore_nativeAnalyzeSpectrum(env: JniEnv, _cls: JClass, samples: JFloatArray, frame_count: JInt, channels: JInt, sample_rate: JInt, band_count: JInt) -> JFloatArray {
    if env.is_null() || frame_count <= 0 || channels <= 0 || sample_rate <= 0 || band_count <= 0 { return std::ptr::null_mut(); }
    with_float_buf(env, samples, (frame_count as usize).saturating_mul(channels as usize), false, |buf| {
        lock_unpoison(&JNI_SPECTRUM_DSP).analyze_spectrum_f32(buf, channels as usize, sample_rate as u32, band_count as usize)
    }).flatten().map_or(std::ptr::null_mut(), |vals| new_float_array_from(env, &vals))
}
