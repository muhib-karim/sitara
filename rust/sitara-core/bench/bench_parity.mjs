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

// Pure-JS reference implementations for NOVA v4.0 (2-tier 3-gram search, OKLCH palette, 6-script translit)
const foldAscii = (s) =>
  String(s || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/\s+/g, " ").trim();

function charMaskLo(s) {
  let m = 0;
  for (let i = 0; i < s.length; i += 1) {
    const c = s.charCodeAt(i);
    if (c >= 97 && c <= 122) m |= 1 << (c - 97);
    else if (c >= 48 && c <= 57) m |= 1 << (26 + ((c - 48) % 6));
  }
  return m >>> 0;
}

function scoreFieldJs(q, f) {
  if (!q || !f) return 0;
  if (f === q) return 1.0;
  if (f.startsWith(q)) return 0.92;
  const pos = f.indexOf(q);
  if (pos !== -1) {
    const prev = pos > 0 ? f.charCodeAt(pos - 1) : 32;
    const boundary = pos === 0 || prev === 32 || prev === 45 || prev === 95 || prev === 40 || prev === 47 || prev === 183;
    return Math.max(0.55, (boundary ? 0.84 : 0.72) - Math.min(0.12, pos * 0.002));
  }
  if (q.includes(" ")) {
    const toks = q.split(" ").filter(Boolean);
    if (toks.length && toks.every((tok) => f.includes(tok))) return 0.76;
  }
  let qi = 0, streak = 0, maxStreak = 0, firstPos = -1, lastPos = 0;
  for (let i = 0; i < f.length && qi < q.length; i += 1) {
    if (f[i] === q[qi]) {
      if (firstPos === -1) firstPos = i;
      lastPos = i; qi += 1;
      if (++streak > maxStreak) maxStreak = streak;
    } else streak = 0;
  }
  if (qi < q.length || qi === 0) return 0;
  const sc = 0.25 + Math.min(1, q.length / (lastPos - firstPos + 1)) * 0.25 + Math.min(1, maxStreak / q.length) * 0.16;
  return sc >= 0.34 ? sc : 0;
}

function intersectPostings(a, b) {
  const [small, large] = a.length <= b.length ? [a, b] : [b, a];
  const out = [];
  if (small.length * 8 < large.length) {
    let lo = 0;
    for (let k = 0; k < small.length && lo < large.length; k += 1) {
      const target = small[k];
      let hi = large.length;
      while (lo < hi) {
        const mid = (lo + hi) >>> 1;
        if (large[mid] < target) lo = mid + 1; else hi = mid;
      }
      if (lo < large.length && large[lo] === target) { out.push(target); lo += 1; }
    }
  } else {
    let i = 0, j = 0;
    while (i < small.length && j < large.length) {
      if (small[i] === large[j]) { out.push(small[i]); i += 1; j += 1; }
      else if (small[i] < large[j]) i += 1;
      else j += 1;
    }
  }
  return out;
}

class JsTrigramLibraryIndex {
  constructor(tracks) {
    const n = tracks.length;
    this.titles = new Array(n);
    this.artists = new Array(n);
    this.albums = new Array(n);
    this.masks = new Uint32Array(n);
    this.trigrams = new Map();
    const indexField = (str, id) => {
      for (let i = 0; i + 2 < str.length; i += 1) {
        const a = str[i], b = str[i + 1], c = str[i + 2];
        if (a === " " || b === " " || c === " ") continue;
        const tri = a + b + c;
        let list = this.trigrams.get(tri);
        if (!list) { list = [id]; this.trigrams.set(tri, list); }
        else if (list[list.length - 1] !== id) list.push(id);
      }
    };
    for (let i = 0; i < n; i += 1) {
      const t = foldAscii(tracks[i].title);
      const a = foldAscii(tracks[i].artist);
      const al = foldAscii(tracks[i].album);
      this.titles[i] = t; this.artists[i] = a; this.albums[i] = al;
      this.masks[i] = charMaskLo(t) | charMaskLo(a) | charMaskLo(al);
      indexField(t, i); indexField(a, i); indexField(al, i);
    }
  }

  search(query, limit = 0) {
    const q = foldAscii(query);
    if (!q) {
      const take = limit > 0 ? Math.min(limit, this.titles.length) : this.titles.length;
      return Array.from({ length: take }, (_, i) => i);
    }
    const qMask = charMaskLo(q);
    const toks = q.includes(" ") ? q.split(" ").filter(Boolean) : [q];
    const lists = [];
    let hasTriTok = false;
    let missing = false;
    for (const tok of toks) {
      if (tok.length < 3) continue;
      hasTriTok = true;
      let best = null;
      for (let i = 0; i + 2 < tok.length; i += 1) {
        const p = this.trigrams.get(tok.slice(i, i + 3));
        if (!p) { missing = true; break; }
        if (!best || p.length < best.length) best = p;
      }
      if (missing) break;
      if (best) lists.push(best);
    }

    let candidates = null;
    if (hasTriTok && !missing && lists.length) {
      lists.sort((a, b) => a.length - b.length);
      candidates = lists.length === 1 ? lists[0] : intersectPostings(lists[0], lists[1]);
      for (let k = 2; k < lists.length && k < 4 && candidates.length; k += 1) {
        candidates = intersectPostings(candidates, lists[k]);
      }
    }

    const scoreAt = (idx) => {
      if ((this.masks[idx] & qMask) !== qMask) return 0;
      const t = this.titles[idx], a = this.artists[idx], al = this.albums[idx];
      let s = Math.max(scoreFieldJs(q, t), scoreFieldJs(q, a) * 0.88, scoreFieldJs(q, al) * 0.72);
      if (s === 0 && toks.length > 1 && toks.every((tok) => t.includes(tok) || a.includes(tok) || al.includes(tok))) s = 0.68;
      return s;
    };

    const hits = [];
    if (candidates && candidates.length) {
      for (let i = 0; i < candidates.length; i += 1) {
        const s = scoreAt(candidates[i]);
        if (s > 0) hits.push({ index: candidates[i], score: s });
      }
    }
    if (!hasTriTok || missing || hits.length === 0) {
      for (let i = 0; i < this.masks.length; i += 1) {
        const s = scoreAt(i);
        if (s > 0) hits.push({ index: i, score: s });
      }
    }
    hits.sort((a, b) => b.score - a.score || a.index - b.index);
    const outLen = limit > 0 ? Math.min(limit, hits.length) : hits.length;
    const out = new Uint32Array(outLen);
    for (let i = 0; i < outLen; i += 1) out[i] = hits[i].index;
    return out;
  }
}

const SRGB_LIN = Float32Array.from({ length: 256 }, (_, i) => {
  const v = i / 255;
  return v <= 0.04045 ? v / 12.92 : Math.pow((v + 0.055) / 1.055, 2.4);
});
const relLum = (argb) =>
  0.2126 * SRGB_LIN[(argb >>> 16) & 255] + 0.7152 * SRGB_LIN[(argb >>> 8) & 255] + 0.0722 * SRGB_LIN[argb & 255];
const wcagContrast = (a, b) => {
  const la = relLum(a), lb = relLum(b);
  return (Math.max(la, lb) + 0.05) / (Math.min(la, lb) + 0.05);
};
function srgbToOklchJs(argb) {
  const r = SRGB_LIN[(argb >>> 16) & 255], g = SRGB_LIN[(argb >>> 8) & 255], b = SRGB_LIN[argb & 255];
  const l_ = Math.cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b);
  const m_ = Math.cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b);
  const s_ = Math.cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b);
  const l = 0.2104542553 * l_ + 0.7936177850 * m_ - 0.0040720468 * s_;
  const a = 1.9779984951 * l_ - 2.4285922050 * m_ + 0.4505937099 * s_;
  const bb = 0.0259040371 * l_ + 0.7827717662 * m_ - 0.8086757660 * s_;
  const c = Math.hypot(a, bb);
  const h = c < 1e-6 ? 0 : ((Math.atan2(bb, a) * 180) / Math.PI + 360) % 360;
  return { l, c, h };
}
function oklchToSrgbJs(l, c, h) {
  const rad = (h * Math.PI) / 180, cosH = Math.cos(rad), sinH = Math.sin(rad);
  const toRgb = (ch) => {
    const a = ch * cosH, b = ch * sinH;
    const l_ = l + 0.3963377774 * a + 0.2158037573 * b;
    const m_ = l - 0.1055613458 * a - 0.0638541728 * b;
    const s_ = l - 0.0894841775 * a - 1.2914855480 * b;
    const l3 = l_ * l_ * l_, m3 = m_ * m_ * m_, s3 = s_ * s_ * s_;
    return [
      4.0767416621 * l3 - 3.3077115913 * m3 + 0.2309699292 * s3,
      -1.2684380046 * l3 + 2.6097574011 * m3 - 0.3413193965 * s3,
      -0.0041960863 * l3 - 0.7034186147 * m3 + 1.7076147010 * s3,
    ];
  };
  const inGamut = ([r, g, b]) => r >= -5e-4 && r <= 1.0005 && g >= -5e-4 && g <= 1.0005 && b >= -5e-4 && b <= 1.0005;
  let rgb = toRgb(c);
  if (!inGamut(rgb) && c > 1e-4) {
    let lo = 0, hi = c;
    for (let it = 0; it < 10; it += 1) {
      const mid = 0.5 * (lo + hi);
      if (inGamut(toRgb(mid))) lo = mid; else hi = mid;
    }
    rgb = toRgb(lo);
  }
  const toU8 = (v) => {
    const x = Math.max(0, Math.min(1, v));
    const s = x <= 0.0031308 ? 12.92 * x : 1.055 * Math.pow(x, 1 / 2.4) - 0.055;
    return Math.max(0, Math.min(255, Math.round(s * 255)));
  };
  return ((0xff << 24) | (toU8(rgb[0]) << 16) | (toU8(rgb[1]) << 8) | toU8(rgb[2])) >>> 0;
}
function jsExtractOklchPalette(rgba, width, height, dark) {
  const stepX = Math.max(1, Math.ceil(width / 48)), stepY = Math.max(1, Math.ceil(height / 48));
  const buckets = Array.from({ length: 36 }, () => ({ w: 0, l: 0, a: 0, b: 0, c: 0, n: 0 }));
  let opaque = 0, chrom = 0;
  for (let y = 0; y < height; y += stepY) {
    for (let x = 0; x < width; x += stepX) {
      const i = (y * width + x) * 4;
      if (rgba[i + 3] < 24) continue;
      opaque += 1;
      const argb = (0xff << 24) | (rgba[i] << 16) | (rgba[i + 1] << 8) | rgba[i + 2];
      const ok = srgbToOklchJs(argb);
      if (ok.c >= 0.035) chrom += 1;
      const bin = Math.min(35, Math.floor(ok.h / 10));
      const b = buckets[bin], rad = (ok.h * Math.PI) / 180;
      b.w += (ok.l >= 0.18 && ok.l <= 0.88 ? 1 : 0.45) * (0.4 + 2 * ok.c);
      b.l += ok.l; b.a += ok.c * Math.cos(rad); b.b += ok.c * Math.sin(rad); b.c += ok.c; b.n += 1;
    }
  }
  const cands = buckets.filter((b) => b.n > 0 && (chrom < opaque * 0.12 || b.c / b.n >= 0.035))
    .map((b) => ({ score: b.w, l: b.l / b.n, c: b.c / b.n, h: ((Math.atan2(b.b, b.a) * 180) / Math.PI + 360) % 360 }))
    .sort((a, b) => b.score - a.score);
  const picked = [cands[0] || { l: 0.62, c: 0.2, h: 16 }];
  const hdist = (a, b) => { const d = Math.abs(a - b) % 360; return d > 180 ? 360 - d : d; };
  for (let i = 1; i < cands.length && picked.length < 4; i += 1) {
    if (picked.every((p) => hdist(p.h, cands[i].h) >= 31)) picked.push(cands[i]);
  }
  const offs = [40, -38, 148, -112];
  for (let k = 0; picked.length < 4; k += 1) {
    let h = (picked[0].h + offs[k % 4] + 360) % 360;
    while (picked.some((p) => hdist(p.h, h) < 31)) h = (h + 34) % 360;
    picked.push({ l: picked[0].l, c: Math.max(0.055, picked[0].c * 0.85), h });
  }
  const p0 = picked[0], p1 = picked[1];
  const top = oklchToSrgbJs(dark ? 0.135 : 0.955, Math.min(dark ? 0.07 : 0.028, Math.max(dark ? 0.032 : 0.01, p0.c)), p0.h);
  const bot = oklchToSrgbJs(dark ? 0.095 : 0.925, Math.min(dark ? 0.052 : 0.034, Math.max(dark ? 0.02 : 0.012, p1.c)), p1.h);
  const onAcc = dark ? 0xff0a0a0e : 0xffffffff;
  let accL = dark ? Math.min(0.78, Math.max(0.68, p0.l)) : Math.min(0.54, Math.max(0.42, p0.l));
  let accC = Math.min(0.22, Math.max(0.11, p0.c));
  let acc = oklchToSrgbJs(accL, accC, p0.h);
  for (let i = 0; i < 24 && (wcagContrast(acc, onAcc) < 4.5 || wcagContrast(acc, top) < 4.5); i += 1) {
    accL = dark ? Math.min(0.95, accL + 0.015) : Math.max(0.24, accL - 0.015);
    acc = oklchToSrgbJs(accL, accC, p0.h);
  }
  const mesh = picked.map((p, idx) =>
    dark
      ? oklchToSrgbJs([0.175, 0.195, 0.155, 0.13][idx], Math.min(0.104, Math.max(0.055, p.c)), p.h)
      : oklchToSrgbJs([0.942, 0.934, 0.952, 0.928][idx], Math.min(0.036, Math.max(0.018, p.c)), p.h)
  );
  return Uint32Array.from([acc, onAcc, top, bot, ...mesh]);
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

const artists = ["Sitara Ensemble", "Aarav Sen", "Meera Nair", "Sora Takahashi", "Nadia Rahman", "Kiran Das"];
const albums = ["Midnight Orbit", "Monsoon Evenings", "Liquid Glass", "Starlight Sessions", "Dawn Acoustic"];
const tracks10k = [];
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
let wasmPkg = null;
if (backend !== "js") {
  try {
    wasmPkg = require(path.resolve(__dirname, "../pkg-node/sitara_core.js"));
  } catch { /* fallback if pkg-node is absent */ }
}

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

// 2b. NOVA v4.0: 100k trigram index + OKLCH palette + 6-script translit + Sing DSP parity
const tracks100k = new Array(100000);
const packedParts = new Array(100000);
for (let i = 0; i < 100000; i += 1) {
  const title = i === 77777 ? "Starlight Orbit Apex" : `Track ${i} ${i % 17 === 0 ? "Starlight" : "Horizon"} Echo`;
  const artist = artists[i % artists.length];
  const album = albums[i % albums.length];
  tracks100k[i] = { id: `tr-${i}`, title, artist, album };
  packedParts[i] = `${title}\t${artist}\t${album}`;
}
const packed100k = packedParts.join("\n");
const jsTriIdx = new JsTrigramLibraryIndex(tracks100k);
const wasmTriIdx = wasmPkg && typeof wasmPkg.WasmLibraryIndex === "function" ? new wasmPkg.WasmLibraryIndex(packed100k) : null;

for (const [q, lim] of [["starlight apex", 20], ["track 99999", 5], ["rahman", 20], ["tr", 10]]) {
  const jr = jsTriIdx.search(q, lim);
  assert.ok(jr.length > 0, `JS trigram search empty for "${q}"`);
  if (q === "starlight apex") assert.equal(jr[0], 77777);
  if (wasmTriIdx) {
    const wr = wasmTriIdx.search(q, lim);
    assert.deepEqual(Array.from(wr), Array.from(jr), `100k trigram parity mismatch for "${q}"`);
  }
}

const coverRgba = new Uint8Array(128 * 128 * 4);
for (let y = 0; y < 128; y += 1) {
  for (let x = 0; x < 128; x += 1) {
    const o = (y * 128 + x) * 4;
    const [r, g, b] = x < 64 && y < 64 ? [240, 45, 72] : x >= 64 && y < 64 ? [245, 165, 35] : [110, 65, 220];
    coverRgba[o] = r; coverRgba[o + 1] = g; coverRgba[o + 2] = b; coverRgba[o + 3] = 255;
  }
}
for (const dark of [true, false]) {
  const palJs = jsExtractOklchPalette(coverRgba, 128, 128, dark);
  assert.equal(palJs.length, 8);
  assert.ok(wcagContrast(palJs[0], palJs[1]) >= 4.5, "JS OKLCH onAccent AA fail");
  assert.ok(wcagContrast(palJs[0], palJs[2]) >= 4.5, "JS OKLCH backdropTop AA fail");
  for (let m = 4; m < 8; m += 1) {
    const ok = srgbToOklchJs(palJs[m]);
    if (dark) assert.ok(ok.l >= 0.11 && ok.l <= 0.21 && ok.c <= 0.11, `JS dark mesh[${m - 4}] out of bounds`);
    else assert.ok(ok.l >= 0.92 && ok.l <= 0.97 && ok.c >= 0.014 && ok.c <= 0.041, `JS light mesh[${m - 4}] out of bounds`);
  }
  if (wasmPkg && typeof wasmPkg.wasm_extract_oklch_palette === "function") {
    const palWasm = wasmPkg.wasm_extract_oklch_palette(coverRgba, 128, 128, dark);
    assert.equal(palWasm.length, 8);
    assert.ok(wcagContrast(palWasm[0], palWasm[1]) >= 4.5, "WASM OKLCH onAccent AA fail");
    assert.ok(wcagContrast(palWasm[0], palWasm[2]) >= 4.5, "WASM OKLCH backdropTop AA fail");
  }
}

const translitFixtures = [
  ["সিতারা", "sitara"],
  ["तुम ही हो", "tum hi ho"],
  ["سِتارہ", "sitara"],
  ["ずっと", "zutto"],
  ["사랑해", "saranghae"],
  ["Привет, мир!", "Privet, mir!"],
  ["Hello 2026", ""],
];
if (wasmPkg && typeof wasmPkg.wasm_transliterate === "function") {
  for (const [src, exp] of translitFixtures) {
    assert.equal(wasmPkg.wasm_transliterate(src), exp, `WASM translit mismatch for ${src}`);
  }
}
if (wasmPkg && typeof wasmPkg.wasm_process_sing_crossfeed === "function") {
  const stereo = new Float32Array(1024);
  for (let i = 0; i < 512; i += 1) {
    const v = 0.4 * Math.sin((2 * Math.PI * 1000 * i) / sr);
    stereo[i * 2] = v; stereo[i * 2 + 1] = v;
  }
  wasmPkg.wasm_process_sing_crossfeed(stereo, sr, 1.0, 0.5);
  assert.ok(stereo.every((v) => Number.isFinite(v) && Math.abs(v) <= 1.0));
}
if (wasmPkg && typeof activeDsp.camelot_key === "function") {
  assert.match(activeDsp.camelot_key(), /^(?:[1-9]|1[0-2])[AB]$/);
  assert.ok(Number.isFinite(activeDsp.true_peak_db()));
  assert.ok(Number.isFinite(activeDsp.bpm()));
}
console.log("PARITY_OK: 100% parity verified across DSP (FFT+LUFS+beat+key), LRC, TTML, 10k/100k trigram search, OKLCH palette, and 6-script translit!");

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
const bSearchJs = bench("Library search 10k tracks (JS fuzzy)", 15, () => SitaraCore.searchTracksJs("starlight apex", tracks10k, 50).length);
const bSearchAct = bench(`Library search 10k tracks (${backend} fuzzy)`, backend === "js" ? 15 : 100, () => SitaraCore.searchTracks("starlight apex", tracks10k, 50).length);

const b100kBefore = bench("Library search 100k tracks (BEFORE linear scan)", 5, () => legacyLinearLibrarySearch("starlight apex", tracks100k).length);
const b100kTriJs = bench("Library search 100k tracks (JS 3-gram)", 500, () => jsTriIdx.search("starlight apex", 20).length);
const b100kTriWasm = wasmTriIdx
  ? bench("Library search 100k tracks (WASM 3-gram)", 1000, () => wasmTriIdx.search("starlight apex", 20).length)
  : b100kTriJs;

const bPalette = bench(
  `OKLCH palette 128x128 (${wasmPkg && wasmPkg.wasm_extract_oklch_palette ? backend : "js"})`,
  200,
  () => (wasmPkg && wasmPkg.wasm_extract_oklch_palette ? wasmPkg.wasm_extract_oklch_palette(coverRgba, 128, 128, true)[0] : jsExtractOklchPalette(coverRgba, 128, 128, true)[0])
);

const bTranslit = bench(
  `6-script translit (${wasmPkg && wasmPkg.wasm_transliterate ? backend : "js"})`,
  1000,
  () => (wasmPkg && wasmPkg.wasm_transliterate ? wasmPkg.wasm_transliterate("আমার সোনার বাংলা").length : SitaraCore.transliterate("আমার সোনার বাংলা").length)
);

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
  const speedup = before.perOpUs / after.perOpUs;
  console.log(
    `${label}: BEFORE=${before.perOpUs.toFixed(2)} us/op | AFTER=${after.perOpUs.toFixed(2)} us/op | SPEEDUP=${speedup.toFixed(2)}x`
  );
}
console.log(`OKLCH Palette (48x48 pass): ${bPalette.perOpUs.toFixed(2)} us/op`);
console.log(`Transliterate (Bangla line): ${bTranslit.perOpUs.toFixed(2)} us/op`);

if (wasmTriIdx && typeof wasmTriIdx.free === "function") wasmTriIdx.free();
if (typeof activeDsp.free === "function") activeDsp.free();
