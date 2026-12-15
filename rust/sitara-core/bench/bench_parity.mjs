import assert from "node:assert/strict";
import { performance } from "node:perf_hooks";
import { createRequire } from "node:module";
import path from "node:path";
import { fileURLToPath } from "node:url";

const require = createRequire(import.meta.url);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const bridgePath = path.resolve(__dirname, "../../../site/studio/sitara-core-bridge.js");
const SitaraCore = require(bridgePath);

function bench(name, iters, fn) {
  fn(); // warmup
  const t0 = performance.now();
  let sink = 0;
  for (let i = 0; i < iters; i += 1) sink += fn() | 0;
  const dt = performance.now() - t0;
  return { name, iters, totalMs: dt, perOpUs: (dt * 1000) / iters, sink };
}

// Baseline legacy studio.js functions (BEFORE)
function legacyParseLrc(rawText) {
  const lines = [];
  let offsetMs = 0;
  const rawLines = String(rawText || "").split(/\r?\n/);
  for (const raw of rawLines) {
    const offMatch = raw.match(/\[offset:\s*(-?\d+)\]/i);
    if (offMatch) { offsetMs = Number(offMatch[1]) || 0; continue; }
    const stamps = [...raw.matchAll(/\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]/g)];
    if (!stamps.length) continue;
    let body = raw.replace(/\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?\]/g, "").trim();
    body = body.replace(/<\d{1,2}:\d{2}(?:\.\d{1,3})?>/g, "").replace(/\s+/g, " ").trim();
    if (!body) continue;
    for (const m of stamps) {
      const min = Number(m[1]);
      const sec = Number(m[2]);
      const frac = m[3] ? Number(m[3].padEnd(3, "0")) / 1000 : 0;
      const timeSec = Math.max(0, min * 60 + sec + frac - offsetMs / 1000);
      lines.push({ t: timeSec, text: body });
    }
  }
  lines.sort((a, b) => a.t - b.t);
  return lines;
}

function legacyLinearLyricLookup(lyrics, sec) {
  let activeIdx = 0;
  for (let i = 0; i < lyrics.length; i += 1) {
    if (sec >= lyrics[i].t) activeIdx = i;
  }
  return activeIdx;
}

function legacyLinearLibrarySearch(query, tracks) {
  const q = query.trim().toLowerCase();
  return tracks.filter(
    (tr) =>
      tr.title.toLowerCase().includes(q) ||
      tr.artist.toLowerCase().includes(q) ||
      (tr.album || "").toLowerCase().includes(q)
  );
}

// Generate realistic workloads
const sr = 48000;
const pcmFrames = new Float32Array(256 * 32); // 32 FFT windows (~170ms stereo/mono)
for (let i = 0; i < pcmFrames.length; i += 1) {
  pcmFrames[i] =
    0.45 * Math.sin((2 * Math.PI * 110 * i) / sr) +
    0.30 * Math.sin((2 * Math.PI * 880 * i) / sr) +
    0.15 * Math.sin((2 * Math.PI * 4400 * i) / sr);
}

const lrcParts = ["[offset:0]"];
for (let i = 0; i < 400; i += 1) {
  const totalSec = i * 2.5;
  const m = String(Math.floor(totalSec / 60)).padStart(2, "0");
  const s = (totalSec % 60).toFixed(2).padStart(5, "0");
  lrcParts.push(`[${m}:${s}]Line ${i} Starlight orbit shining over the midnight horizon`);
}
const sampleLrc = lrcParts.join("\n");

const ttmlParts = ["<tt><body><div>"];
for (let i = 0; i < 200; i += 1) {
  const b = (i * 2.5).toFixed(2);
  const e = ((i + 1) * 2.5).toFixed(2);
  ttmlParts.push(`<p begin="${b}s" end="${e}s" ttm:agent="v1"><span begin="${b}s" end="${e}s">Orbit line ${i} &amp; stars</span></p>`);
}
ttmlParts.push("</div></body></tt>");
const sampleTtml = ttmlParts.join("\n");

const tracks10k = [];
const artists = ["Sitara Ensemble", "Aarav Sen", "Meera Nair", "Sora Takahashi", "Nadia Rahman", "Kiran Das"];
const albums = ["Midnight Orbit", "Monsoon Evenings", "Liquid Glass", "Starlight Sessions", "Dawn Acoustic"];
for (let i = 0; i < 10000; i += 1) {
  tracks10k.push({
    id: `tr-${i}`,
    title: i === 7777 ? "Starlight Orbit Apex" : `Track ${i} ${i % 17 === 0 ? "Starlight" : "Horizon"} Echo`,
    artist: artists[i % artists.length],
    album: albums[i % albums.length],
  });
}

// 1. Initialize WASM (unless SITARA_FORCE_JS=1)
const backend = await SitaraCore.initWasm();
console.log(`Backend active: ${backend}`);

// 2. Parity verification (WASM vs Pure-JS)
const jsDsp = new SitaraCore.JsSitaraDsp(256, 24);
const activeDsp = SitaraCore.createDspEngine(256, 24);
jsDsp.feed_f32(pcmFrames, 1, sr);
activeDsp.feed_f32(pcmFrames, 1, sr);
const mJs = jsDsp.metrics();
const mAct = Array.from(activeDsp.metrics());
for (let i = 0; i < 6; i += 1) {
  assert.ok(Math.abs(mJs[i] - mAct[i]) < 1e-3, `DSP metric[${i}] mismatch: js=${mJs[i]} act=${mAct[i]}`);
}
const bJs = jsDsp.bands();
const bAct = activeDsp.bands();
assert.equal(bJs.length, bAct.length);
for (let i = 0; i < bJs.length; i += 1) {
  assert.ok(Math.abs(bJs[i] - bAct[i]) < 1e-3, `Band[${i}] mismatch: js=${bJs[i]} act=${bAct[i]}`);
}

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
  const idxJs = SitaraCore.findActiveLyricIndexJs(lrcAct, probeSec, false);
  const idxAct = SitaraCore.findActiveLyricIndex(lrcAct, probeSec);
  assert.equal(idxAct, idxJs, `Binary search mismatch at ${probeSec}s`);
}

const hitsJs = SitaraCore.searchTracksJs("starlight apex", tracks10k, 20);
const hitsAct = SitaraCore.searchTracks("starlight apex", tracks10k, 20);
assert.equal(hitsAct.length, hitsJs.length);
assert.equal(hitsAct[0].id, "tr-7777");
for (let i = 0; i < hitsJs.length; i += 1) {
  assert.equal(hitsAct[i].id, hitsJs[i].id, `Search rank[${i}] mismatch`);
}
console.log("PARITY_OK: 100% parity verified across DSP (FFT+LUFS+beat), LRC, TTML, binary cursor, and 10k fuzzy search!");

// 3. BEFORE vs AFTER Benchmarks
const bDspJs = bench("DSP 32x256-pt FFT+LUFS+Beat (JS)", 200, () => {
  jsDsp.reset();
  jsDsp.feed_f32(pcmFrames, 1, sr);
  return jsDsp.metrics()[0] * 100;
});
const bDspAct = bench(`DSP 32x256-pt FFT+LUFS+Beat (${backend})`, 200, () => {
  activeDsp.reset();
  activeDsp.feed_f32(pcmFrames, 1, sr);
  return activeDsp.metrics()[0] * 100;
});

const bLrcBefore = bench("LRC 400-line parse (BEFORE regex)", 200, () => legacyParseLrc(sampleLrc).length);
const bLrcAfter = bench(`LRC 400-line parse (${backend})`, 200, () => SitaraCore.parseLrc(sampleLrc, null, 0).length);

const bTtmlJs = bench("TTML 200-line parse (JS)", 200, () => SitaraCore.parseTtmlJs(sampleTtml, null).length);
const bTtmlAct = bench(`TTML 200-line parse (${backend})`, 200, () => SitaraCore.parseTtml(sampleTtml, null).length);

const bLookupBefore = bench("Lyrics lookup 400 lines (BEFORE O(N))", 50000, () => legacyLinearLyricLookup(lrcAct, 742.3));
const bLookupAfterJs = bench("Lyrics lookup 400 lines (AFTER O(log N) JS)", 50000, () => SitaraCore.findActiveLyricIndexJs(lrcAct, 742.3, false));
const bLookupAfterWasm = bench(`Lyrics lookup 400 lines (${backend} O(log N))`, 50000, () => SitaraCore.findActiveLyricIndex(lrcAct, 742.3));

const bSearchBefore = bench("Library search 10k tracks (BEFORE JS scan)", 100, () => legacyLinearLibrarySearch("starlight", tracks10k).length);
const bSearchJs = bench("Library search 10k tracks (JS fuzzy)", 100, () => SitaraCore.searchTracksJs("starlight apex", tracks10k, 50).length);
const bSearchAct = bench(`Library search 10k tracks (${backend} fuzzy)`, 100, () => SitaraCore.searchTracks("starlight apex", tracks10k, 50).length);

console.log("\n=== SITARA BENCHMARK RESULTS ===");
for (const [label, before, after] of [
  ["DSP 32x256-pt FFT+LUFS+Beat", bDspJs, bDspAct],
  ["LRC 400-line Parse", bLrcBefore, bLrcAfter],
  ["TTML 200-line Parse", bTtmlJs, bTtmlAct],
  ["Lyrics Active-Line Lookup (O(N)->O(log N) JS)", bLookupBefore, bLookupAfterJs],
  ["Lyrics Active-Line Lookup (O(N)->WASM)", bLookupBefore, bLookupAfterWasm],
  ["Library Fuzzy Search 10k (JS->WASM)", bSearchJs, bSearchAct],
  ["Library Search 10k (Legacy->WASM)", bSearchBefore, bSearchAct],
]) {
  const speedup = before.perOpUs / after.perOpUs;
  console.log(
    `${label}: BEFORE=${before.perOpUs.toFixed(2)} us/op | AFTER=${after.perOpUs.toFixed(2)} us/op | SPEEDUP=${speedup.toFixed(2)}x`
  );
}
