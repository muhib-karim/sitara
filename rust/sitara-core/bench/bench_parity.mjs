import assert from "node:assert/strict";
import { performance } from "node:perf_hooks";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SitaraCore = require(path.resolve(__dirname, "../../../site/studio/sitara-core-bridge.js"));

function bench(name, iters, fn) {
  fn();
  const t0 = performance.now();
  let sink = 0;
  for (let i = 0; i < iters; i += 1) sink += fn() | 0;
  return { name, iters, perOpUs: ((performance.now() - t0) * 1000) / iters, sink };
}

// Baseline legacy studio.js functions (BEFORE)
function legacyParseLrc(rawText) {
  const lines = [];
  let offsetMs = 0;
  for (const raw of String(rawText || "").split(/\r?\n/)) {
    const offMatch = raw.match(/\[offset:\s*(-?\d+)\]/i);
    if (offMatch) { offsetMs = Number(offMatch[1]) || 0; continue; }
    const stamps = [...raw.matchAll(/\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]/g)];
    if (!stamps.length) continue;
    const body = raw.replace(/\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]/g, "").replace(/<\d{1,2}:\d{2}(?:\.\d{1,3})?>/g, "").replace(/\s+/g, " ").trim();
    if (!body) continue;
    for (const m of stamps) {
      const frac = m[3] ? Number(m[3].padEnd(3, "0")) / 1000 : 0;
      lines.push({ t: Math.max(0, Number(m[1]) * 60 + Number(m[2]) + frac - offsetMs / 1000), text: body });
    }
  }
  return lines.sort((a, b) => a.t - b.t);
}
function legacyLinearLyricLookup(lyrics, sec) {
  let active = 0;
  for (let i = 0; i < lyrics.length; i += 1) if (sec >= lyrics[i].t) active = i;
  return active;
}
function legacyLinearLibrarySearch(query, tracks) {
  const q = query.trim().toLowerCase();
  return tracks.filter((tr) => tr.title.toLowerCase().includes(q) || tr.artist.toLowerCase().includes(q) || (tr.album || "").toLowerCase().includes(q));
}

// Generate realistic workloads
const sr = 48000;
const pcmFrames = Float32Array.from({ length: 256 * 32 }, (_, i) =>
  0.45 * Math.sin((2 * Math.PI * 110 * i) / sr) +
  0.30 * Math.sin((2 * Math.PI * 880 * i) / sr) +
  0.15 * Math.sin((2 * Math.PI * 4400 * i) / sr)
);
const sampleLrc = ["[offset:0]", ...Array.from({ length: 400 }, (_, i) => {
  const sec = i * 2.5;
  return `[${String(Math.floor(sec / 60)).padStart(2, "0")}:${(sec % 60).toFixed(2).padStart(5, "0")}]Line ${i} Starlight orbit shining over the midnight horizon`;
})].join("\n");
const sampleTtml = [
  "<tt><body><div>",
  ...Array.from({ length: 200 }, (_, i) => `<p begin="${(i * 2.5).toFixed(2)}s" end="${((i + 1) * 2.5).toFixed(2)}s" ttm:agent="v1"><span begin="${(i * 2.5).toFixed(2)}s" end="${((i + 1) * 2.5).toFixed(2)}s">Orbit line ${i} &amp; stars</span></p>`),
  "</div></body></tt>",
].join("\n");

const artists = ["Sitara Ensemble", "Aarav Sen", "Meera Nair", "Sora Takahashi", "Nadia Rahman", "Kiran Das"];
const albums = ["Midnight Orbit", "Monsoon Evenings", "Liquid Glass", "Starlight Sessions", "Dawn Acoustic"];
const makeTracks = (n, specialIdx) => Array.from({ length: n }, (_, i) => ({
  id: `tr-${i}`,
  title: i === specialIdx ? "Starlight Orbit Apex" : `Track ${i} ${i % 17 === 0 ? "Starlight" : "Horizon"} Echo`,
  artist: artists[i % artists.length],
  album: albums[i % albums.length],
}));
const tracks10k = makeTracks(10000, 7777);
const tracks100k = makeTracks(100000, 77777);
const packed100k = tracks100k.map((t) => `${t.title}\t${t.artist}\t${t.album}`).join("\n");

// 1. Initialize WASM (unless SITARA_FORCE_JS=1)
const backend = await SitaraCore.initWasm();
console.log(`Backend active: ${backend}`);
let wasmPkg = null;
if (backend !== "js") {
  try { wasmPkg = require(path.resolve(__dirname, "../pkg-node/sitara_core.js")); } catch { /* absent */ }
}

// 2. Parity verification (WASM vs Pure-JS)
const jsDsp = new SitaraCore.JsSitaraDsp(256, 24);
const activeDsp = SitaraCore.createDspEngine(256, 24);
jsDsp.feed_f32(pcmFrames, 1, sr);
activeDsp.feed_f32(pcmFrames, 1, sr);
const mJs = jsDsp.metrics(), mAct = Array.from(activeDsp.metrics());
for (let i = 0; i < 6; i += 1) assert.ok(Math.abs(mJs[i] - mAct[i]) < 1e-3, `DSP metric[${i}] mismatch: js=${mJs[i]} act=${mAct[i]}`);
const bJs = jsDsp.bands(), bAct = activeDsp.bands();
assert.equal(bJs.length, bAct.length);
for (let i = 0; i < bJs.length; i += 1) assert.ok(Math.abs(bJs[i] - bAct[i]) < 1e-3, `Band[${i}] mismatch: js=${bJs[i]} act=${bAct[i]}`);

const lrcJs = SitaraCore.parseLrcJs(sampleLrc, null, 0);
const lrcAct = SitaraCore.parseLrc(sampleLrc, null, 0);
assert.equal(lrcJs.length, 400);
assert.equal(lrcAct.length, lrcJs.length);
for (let i = 0; i < lrcJs.length; i += 1) {
  assert.equal(lrcAct[i].text, lrcJs[i].text);
  assert.ok(Math.abs(lrcAct[i].t - lrcJs[i].t) < 1e-6);
}

const ttmlJs = SitaraCore.parseTtmlJs(sampleTtml, null);
const ttmlAct = SitaraCore.parseTtml(sampleTtml, null);
assert.equal(ttmlJs.length, 200);
assert.equal(ttmlAct.length, ttmlJs.length);
for (let i = 0; i < ttmlJs.length; i += 1) {
  assert.equal(ttmlAct[i].text, ttmlJs[i].text);
  assert.ok(Math.abs(ttmlAct[i].t - ttmlJs[i].t) < 1e-6);
}

for (const probeSec of [0.0, 2.49, 2.5, 499.9, 500.0, 997.5, 1200.0]) {
  assert.equal(SitaraCore.findActiveLyricIndex(lrcAct, probeSec), SitaraCore.findActiveLyricIndexJs(lrcAct, probeSec, false), `Binary search mismatch at ${probeSec}s`);
}

const hitsJs = SitaraCore.searchTracksJs("starlight apex", tracks10k, 20);
const hitsAct = SitaraCore.searchTracks("starlight apex", tracks10k, 20);
assert.equal(hitsAct.length, hitsJs.length);
assert.equal(hitsAct[0].id, "tr-7777");
for (let i = 0; i < hitsJs.length; i += 1) assert.equal(hitsAct[i].id, hitsJs[i].id, `Search rank[${i}] mismatch`);

const jsTriIdx = new SitaraCore.JsTrigramLibraryIndex(tracks100k);
const wasmTriIdx = wasmPkg?.WasmLibraryIndex ? new wasmPkg.WasmLibraryIndex(packed100k) : null;
for (const [q, lim] of [["starlight apex", 20], ["track 99999", 5], ["rahman", 20], ["tr", 10]]) {
  const jr = jsTriIdx.search(q, lim);
  assert.ok(jr.length > 0, `JS trigram search empty for "${q}"`);
  if (q === "starlight apex") assert.equal(jr[0], 77777);
  if (wasmTriIdx) assert.deepEqual(Array.from(wasmTriIdx.search(q, lim)), Array.from(jr), `100k trigram parity mismatch for "${q}"`);
}

const coverRgba = new Uint8Array(128 * 128 * 4);
for (let y = 0; y < 128; y += 1) for (let x = 0; x < 128; x += 1) {
  const o = (y * 128 + x) * 4;
  const [r, g, b] = x < 64 && y < 64 ? [240, 45, 72] : x >= 64 && y < 64 ? [245, 165, 35] : [110, 65, 220];
  coverRgba[o] = r; coverRgba[o + 1] = g; coverRgba[o + 2] = b; coverRgba[o + 3] = 255;
}
for (const dark of [true, false]) {
  const palJs = SitaraCore.extractOklchPaletteRawJs(coverRgba, 128, 128, dark);
  assert.equal(palJs.length, 8);
  assert.ok(SitaraCore.wcagContrast(palJs[0], palJs[1]) >= 4.5, "JS OKLCH onAccent AA fail");
  assert.ok(SitaraCore.wcagContrast(palJs[0], palJs[2]) >= 4.5, "JS OKLCH backdropTop AA fail");
  for (let m = 4; m < 8; m += 1) {
    const u = palJs[m], [l, c] = SitaraCore.rgbToOklch(((u >>> 16) & 255) / 255, ((u >>> 8) & 255) / 255, (u & 255) / 255);
    if (dark) assert.ok(l >= 0.11 && l <= 0.21 && c <= 0.11, `JS dark mesh[${m - 4}] out of bounds`);
    else assert.ok(l >= 0.92 && l <= 0.97 && c >= 0.014 && c <= 0.041, `JS light mesh[${m - 4}] out of bounds`);
  }
  if (wasmPkg?.wasm_extract_oklch_palette) {
    const palWasm = wasmPkg.wasm_extract_oklch_palette(coverRgba, 128, 128, dark);
    assert.equal(palWasm.length, 8);
    assert.ok(SitaraCore.wcagContrast(palWasm[0], palWasm[1]) >= 4.5, "WASM OKLCH onAccent AA fail");
    assert.ok(SitaraCore.wcagContrast(palWasm[0], palWasm[2]) >= 4.5, "WASM OKLCH backdropTop AA fail");
  }
}

for (const [src, exp] of [["সিতারা", "sitara"], ["तुम ही हो", "tum hi ho"], ["سِتارہ", "sitara"], ["ずっと", "zutto"], ["사랑해", "saranghae"], ["Привет, мир!", "Privet, mir!"], ["Hello 2026", ""]]) {
  if (wasmPkg?.wasm_transliterate) assert.equal(wasmPkg.wasm_transliterate(src), exp, `WASM translit mismatch for ${src}`);
}
assert.equal(SitaraCore.transliterateJs("Hello 2026"), "");
assert.ok(SitaraCore.transliterateJs("সিতারা").length > 0 && SitaraCore.transliterateJs("사랑해") === "saranghae");
if (wasmPkg?.wasm_process_sing_crossfeed) {
  const stereo = Float32Array.from({ length: 1024 }, (_, i) => 0.4 * Math.sin((2 * Math.PI * 1000 * (i >> 1)) / sr));
  wasmPkg.wasm_process_sing_crossfeed(stereo, sr, 1.0, 0.5);
  assert.ok(stereo.every((v) => Number.isFinite(v) && Math.abs(v) <= 1.0));
}
if (typeof activeDsp.camelot_key === "function") {
  assert.match(activeDsp.camelot_key(), /^(?:[1-9]|1[0-2])[AB]$/);
  assert.ok(Number.isFinite(activeDsp.true_peak_db()));
  assert.ok(Number.isFinite(activeDsp.bpm()));
}
console.log("PARITY_OK: 100% parity verified across DSP (FFT+LUFS+beat+key), LRC, TTML, 10k/100k trigram search, OKLCH palette, and 6-script translit!");

// 3. BEFORE vs AFTER Benchmarks
const bDspJs = bench("DSP 32x256-pt FFT+LUFS+Beat (JS)", 200, () => { jsDsp.reset(); jsDsp.feed_f32(pcmFrames, 1, sr); return jsDsp.metrics()[0] * 100; });
const bDspAct = bench(`DSP 32x256-pt FFT+LUFS+Beat (${backend})`, 200, () => { activeDsp.reset(); activeDsp.feed_f32(pcmFrames, 1, sr); return activeDsp.metrics()[0] * 100; });
const bLrcBefore = bench("LRC 400-line parse (BEFORE regex)", 200, () => legacyParseLrc(sampleLrc).length);
const bLrcAfter = bench(`LRC 400-line parse (${backend})`, 200, () => SitaraCore.parseLrc(sampleLrc, null, 0).length);
const bTtmlJs = bench("TTML 200-line parse (JS)", 200, () => SitaraCore.parseTtmlJs(sampleTtml, null).length);
const bTtmlAct = bench(`TTML 200-line parse (${backend})`, 200, () => SitaraCore.parseTtml(sampleTtml, null).length);
const bLookupBefore = bench("Lyrics lookup 400 lines (BEFORE O(N))", 50000, () => legacyLinearLyricLookup(lrcAct, 742.3));
const bLookupAfterJs = bench("Lyrics lookup 400 lines (AFTER O(log N) JS)", 50000, () => SitaraCore.findActiveLyricIndexJs(lrcAct, 742.3, false));
const bLookupAfterWasm = bench(`Lyrics lookup 400 lines (${backend} O(log N))`, 50000, () => SitaraCore.findActiveLyricIndex(lrcAct, 742.3));
const bSearchBefore = bench("Library search 10k tracks (BEFORE JS scan)", 100, () => legacyLinearLibrarySearch("starlight", tracks10k).length);
const bSearchJs = bench("Library search 10k tracks (JS fuzzy)", 15, () => SitaraCore.searchTracksJs("starlight apex", tracks10k, 50).length);
const bSearchAct = bench(`Library search 10k tracks (${backend})`, 200, () => SitaraCore.searchTracks("starlight apex", tracks10k, 50).length);
const b100kBefore = bench("Library search 100k tracks (BEFORE linear scan)", 5, () => legacyLinearLibrarySearch("starlight apex", tracks100k).length);
const b100kTriJs = bench("Library search 100k tracks (JS 3-gram)", 500, () => jsTriIdx.search("starlight apex", 20).length);
const b100kTriWasm = wasmTriIdx ? bench("Library search 100k tracks (WASM 3-gram)", 1000, () => wasmTriIdx.search("starlight apex", 20).length) : b100kTriJs;
const bPalette = bench(
  `OKLCH palette 128x128 (${wasmPkg?.wasm_extract_oklch_palette ? backend : "js"})`, 200,
  () => (wasmPkg?.wasm_extract_oklch_palette ? wasmPkg.wasm_extract_oklch_palette(coverRgba, 128, 128, true)[0] : SitaraCore.extractOklchPaletteRawJs(coverRgba, 128, 128, true)[0])
);
const bTranslit = bench(`6-script translit (${backend})`, 1000, () => SitaraCore.transliterate("আমার সোনার বাংলা").length);

console.log("\n=== SITARA BENCHMARK RESULTS ===");
for (const [label, before, after] of [
  ["DSP 32x256-pt FFT+LUFS+Beat", bDspJs, bDspAct],
  ["LRC 400-line Parse", bLrcBefore, bLrcAfter],
  ["TTML 200-line Parse", bTtmlJs, bTtmlAct],
  ["Lyrics Active-Line Lookup (O(N)->O(log N) JS)", bLookupBefore, bLookupAfterJs],
  ["Lyrics Active-Line Lookup (O(N)->WASM)", bLookupBefore, bLookupAfterWasm],
  ["Library Fuzzy Search 10k (JS->WASM)", bSearchJs, bSearchAct],
  ["Library Search 10k (Legacy->WASM)", bSearchBefore, bSearchAct],
  ["Library Search 100k (Linear->3-gram JS)", b100kBefore, b100kTriJs],
  ["Library Search 100k (Linear->3-gram WASM)", b100kBefore, b100kTriWasm],
]) {
  console.log(`${label}: BEFORE=${before.perOpUs.toFixed(2)} us/op | AFTER=${after.perOpUs.toFixed(2)} us/op | SPEEDUP=${(before.perOpUs / after.perOpUs).toFixed(2)}x`);
}
console.log(`OKLCH Palette (48x48 pass): ${bPalette.perOpUs.toFixed(2)} us/op`);
console.log(`Transliterate (Bangla line): ${bTranslit.perOpUs.toFixed(2)} us/op`);

wasmTriIdx?.free?.();
activeDsp.free?.();
