/* Sitara Core Acceleration Bridge (Rust/WASM + 100%-parity pure-JS fallback)
 * Loads ./pkg/sitara_core.js (or ./pkg-web/sitara_core.js) in browser, or
 * rust/sitara-core/pkg-node/sitara_core.js in Node; falls back cleanly to bit-exact JS.
 * Set window.SITARA_FORCE_JS = true (or env SITARA_FORCE_JS=1) to force pure-JS mode.
 */
((root, factory) => {
  const api = factory(root);
  if (typeof module === "object" && module.exports) module.exports = api;
  else root.SitaraCore = api;
})(typeof globalThis !== "undefined" ? globalThis : window, (root) => {
  "use strict";

  const state = { wasm: null, backend: "js", initPromise: null, wasmIndex: null, indexedTracksRef: null, indexedLen: -1 };
  const clamp = (v, lo, hi) => (v < lo ? lo : v > hi ? hi : v);
  const forceJs = () => Boolean((root && root.SITARA_FORCE_JS) || (typeof process !== "undefined" && process.env && process.env.SITARA_FORCE_JS === "1"));

  /* ---- O(log N) Active Lyric Binary Search ---- */
  function findActiveLyricIndexJs(list, pos, isMs = false) {
    let lo = 0, hi = list ? list.length : 0;
    if (!hi) return -1;
    while (lo < hi) {
      const mid = (lo + hi) >>> 1, it = list[mid];
      const val = typeof it === "number" ? it : (isMs ? it.start_ms : it.t);
      if (val <= pos) lo = mid + 1; else hi = mid;
    }
    return lo === 0 ? -1 : lo - 1;
  }

  function findActiveLyricIndex(lyrics, positionSec) {
    if (!lyrics || !lyrics.length) return -1;
    if (state.wasm && lyrics._startsMsF64 instanceof Float64Array && lyrics._startsMsF64.length === lyrics.length) {
      return state.wasm.wasm_find_active_line_ms(lyrics._startsMsF64, positionSec * 1000);
    }
    return findActiveLyricIndexJs(lyrics, positionSec, false);
  }

  function attachLyricsIndex(lines) {
    const arr = new Float64Array(lines.length);
    for (let i = 0; i < lines.length; i += 1) arr[i] = Math.round(lines[i].t * 1000);
    Object.defineProperty(lines, "_startsMsF64", { value: arr, enumerable: false, configurable: true, writable: true });
    return lines;
  }

  /* ---- LRC & TTML Parsers (100% Parity with rust/sitara-core) ---- */
  function parseLrcClockMs(s) {
    const colon = s.indexOf(":");
    if (colon <= 0 || colon > 3) return null;
    const minStr = s.slice(0, colon);
    if (!/^\d{1,3}$/.test(minStr)) return null;
    const m = /^(\d{1,2})(?:[.:](\d{1,3}))?$/.exec(s.slice(colon + 1));
    if (!m) return null;
    const frac = m[2] ? Number(m[2]) * (m[2].length === 1 ? 100 : m[2].length === 2 ? 10 : 1) : 0;
    return Number(minStr) * 60000 + Number(m[1]) * 1000 + frac;
  }

  function parseLrcJs(rawText, transliterateFn, trackDurationMs) {
    const rawLines = String(rawText || "").split(/\r?\n/), offRe = /^\[offset:\s*([+-]?\d+)\s*\]$/i;
    let offsetMs = 0;
    for (const ln of rawLines) { const m = offRe.exec(ln.trim()); if (m) { offsetMs = Number(m[1]) || 0; break; } }
    const entries = [];
    for (const ln of rawLines) {
      const trimmed = ln.trim();
      if (!trimmed || offRe.test(trimmed)) continue;
      const stamps = [];
      let rest = trimmed;
      while (rest.startsWith("[")) {
        const close = rest.indexOf("]");
        if (close < 0) break;
        const ms = parseLrcClockMs(rest.slice(1, close));
        if (ms === null) break;
        stamps.push(Math.max(0, ms - offsetMs));
        rest = rest.slice(close + 1);
      }
      if (!stamps.length) continue;
      const body = rest.replace(/<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>/g, "").replace(/\s+/g, " ").trim();
      if (body) for (const startMs of stamps) entries.push({ startMs, body });
    }
    entries.sort((a, b) => a.startMs - b.startMs);
    const hasTr = typeof transliterateFn === "function";
    return attachLyricsIndex(entries.map((e, i) => {
      const endMs = i + 1 < entries.length ? Math.max(e.startMs, entries[i + 1].startMs) : Math.max(e.startMs, trackDurationMs || e.startMs + 4000);
      return { t: e.startMs / 1000, endT: endMs / 1000, text: e.body, rom: hasTr ? transliterateFn(e.body) : "" };
    }));
  }

  function unpackWasmLines(packed, transliterateFn) {
    if (!packed) return attachLyricsIndex([]);
    const rows = packed.split("\n"), hasTr = typeof transliterateFn === "function", out = new Array(rows.length);
    for (let i = 0; i < rows.length; i += 1) {
      const row = rows[i], t1 = row.indexOf("\t"), t2 = row.indexOf("\t", t1 + 1), t3 = row.indexOf("\t", t2 + 1), text = row.slice(t3 + 1);
      out[i] = { t: Number(row.slice(0, t1)) / 1000, endT: Number(row.slice(t1 + 1, t2)) / 1000, voice: row.slice(t2 + 1, t3), text, rom: hasTr ? transliterateFn(text) : "" };
    }
    return attachLyricsIndex(out);
  }

  const parseLrc = (rawText, transliterateFn, trackDurationMs) =>
    state.wasm && typeof state.wasm.wasm_parse_lrc_packed === "function"
      ? unpackWasmLines(state.wasm.wasm_parse_lrc_packed(String(rawText || ""), trackDurationMs || 0), transliterateFn)
      : parseLrcJs(rawText, transliterateFn, trackDurationMs);

  function parseTtmlTsMs(raw) {
    const t = String(raw || "").trim();
    if (!t) return null;
    if (/ms$/i.test(t)) { const v = Number(t.slice(0, -2)); return Number.isFinite(v) ? Math.max(0, Math.round(v)) : null; }
    if (/s$/i.test(t)) { const v = Number(t.slice(0, -1)); return Number.isFinite(v) ? Math.max(0, Math.round(v * 1000)) : null; }
    const parts = t.split(":").map(Number);
    if (parts.length > 3 || parts.some((v) => !Number.isFinite(v))) return null;
    const secs = parts.length === 1 ? parts[0] : parts.length === 2 ? parts[0] * 60 + parts[1] : parts[0] * 3600 + parts[1] * 60 + parts[2];
    return Math.max(0, Math.round(secs * 1000));
  }

  const XML_ENT = { "&amp;": "&", "&apos;": "'", "&#39;": "'", "&quot;": '"', "&lt;": "<", "&gt;": ">" };
  const decodeXml = (s) => s.replace(/&(?:amp|apos|#39|quot|lt|gt);/g, (m) => XML_ENT[m] || m);

  function parseTtmlJs(xml, transliterateFn) {
    const raw = String(xml || "");
    if (!/<p[\s>]/i.test(raw)) return [];
    const lines = [], pRe = /<p\b([^>]*)>([\s\S]*?)<\/p>/gi, attrRe = /([a-zA-Z0-9:_-]+)\s*=\s*["']([^"']*)["']/g;
    const hasTr = typeof transliterateFn === "function";
    for (let pm; (pm = pRe.exec(raw)) !== null; ) {
      const attrs = {};
      attrRe.lastIndex = 0;
      for (let am; (am = attrRe.exec(pm[1])) !== null; ) attrs[am[1].toLowerCase()] = am[2];
      const startMs = parseTtmlTsMs(attrs.begin);
      if (startMs === null) continue;
      const endMs = Math.max(startMs, parseTtmlTsMs(attrs.end) || startMs + 3000);
      const body = decodeXml(pm[2].replace(/<span\b[^>]*ttm:role=["']x-bg["'][^>]*>[\s\S]*?<\/span>/gi, "").replace(/<[^>]+>/g, " ")).replace(/\s+/g, " ").trim();
      if (body) lines.push({ t: startMs / 1000, endT: endMs / 1000, text: body, rom: hasTr ? transliterateFn(body) : "" });
    }
    lines.sort((a, b) => a.t - b.t);
    return attachLyricsIndex(lines);
  }

  const parseTtml = (xml, transliterateFn) =>
    state.wasm && typeof state.wasm.wasm_parse_ttml_packed === "function"
      ? unpackWasmLines(state.wasm.wasm_parse_ttml_packed(String(xml || "")), transliterateFn)
      : parseTtmlJs(xml, transliterateFn);

  /* ---- Fuzzy Library Search (100% Parity with rust/sitara-core) ---- */
  const foldAscii = (s) => String(s || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/\s+/g, " ").trim();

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

  function searchTracksJs(query, tracks, limit = 0) {
    const q = foldAscii(query);
    if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    const toks = q.includes(" ") ? q.split(" ").filter(Boolean) : null, scored = [];
    for (let i = 0; i < tracks.length; i += 1) {
      const tr = tracks[i], t = foldAscii(tr.title), a = foldAscii(tr.artist), al = foldAscii(tr.album);
      let s = Math.max(scoreFieldJs(q, t), scoreFieldJs(q, a) * 0.88, scoreFieldJs(q, al) * 0.72);
      if (s === 0 && toks && toks.length && toks.every((tok) => t.includes(tok) || a.includes(tok) || al.includes(tok))) s = 0.68;
      if (s > 0) scored.push({ index: i, score: s });
    }
    scored.sort((a, b) => b.score - a.score || a.index - b.index);
    const maxN = limit > 0 ? Math.min(limit, scored.length) : scored.length, out = new Array(maxN);
    for (let i = 0; i < maxN; i += 1) out[i] = tracks[scored[i].index];
    return out;
  }

  function ensureWasmLibraryIndex(tracks) {
    if (state.indexedTracksRef === tracks && state.indexedLen === tracks.length && state.wasmIndex) return state.wasmIndex;
    if (state.wasmIndex && typeof state.wasmIndex.free === "function") state.wasmIndex.free();
    const clean = (s) => String(s || "").replace(/[\t\n]/g, " ");
    state.wasmIndex = new state.wasm.WasmLibraryIndex(tracks.map((tr) => `${clean(tr.title)}\t${clean(tr.artist)}\t${clean(tr.album)}`).join("\n"));
    state.indexedTracksRef = tracks; state.indexedLen = tracks.length;
    return state.wasmIndex;
  }

  function searchTracks(query, tracks, limit = 0) {
    const q = String(query || "").trim();
    if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    if (state.wasm && typeof state.wasm.WasmLibraryIndex === "function") {
      const indices = ensureWasmLibraryIndex(tracks).search(q, limit), out = new Array(indices.length);
      for (let i = 0; i < indices.length; i += 1) out[i] = tracks[indices[i]];
      return out;
    }
    return searchTracksJs(q, tracks, limit);
  }

  /* ---- Streaming Radix-2 FFT + LUFS + Beat Energy (100% Parity) ---- */
  class JsSitaraDsp {
    constructor(fftSize = 256, bandCount = 24) {
      let n = 64;
      while (n < fftSize && n < 4096) n <<= 1;
      const half = n >> 1, log2n = Math.round(Math.log2(n)), bc = clamp(bandCount | 0, 1, 128);
      Object.assign(this, {
        fftSize: n, bandCount: bc, ring: new Float32Array(n), hann: new Float32Array(n), bitRev: new Uint32Array(n),
        twRe: new Float32Array(half), twIm: new Float32Array(half), re: new Float32Array(n), im: new Float32Array(n),
        mag: new Float32Array(half + 1), prevMag: new Float32Array(half + 1),
        bandStart: new Uint32Array(bc), bandEnd: new Uint32Array(bc), smoothedBands: new Float32Array(bc), configuredSr: 0,
      });
      for (let i = 0; i < n; i += 1) {
        this.hann[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / n);
        let v = i, r = 0;
        for (let b = 0; b < log2n; b += 1) { r = (r << 1) | (v & 1); v >>>= 1; }
        this.bitRev[i] = r;
      }
      for (let k = 0; k < half; k += 1) { const ang = (-2 * Math.PI * k) / n; this.twRe[k] = Math.cos(ang); this.twIm[k] = Math.sin(ang); }
      this.bassEnd = bc >= 3 ? clamp(Math.round(bc * 0.3), 1, bc - 2) : 1;
      this.midEnd = bc >= 3 ? clamp(Math.round(bc * 0.7), this.bassEnd + 1, bc - 1) : bc;
      this.reset();
    }

    reset() {
      this.ring.fill(0); this.prevMag.fill(0); this.smoothedBands.fill(0);
      this.writePos = this.bass = this.mid = this.treble = this.rms = this.fluxAvg = this.beatEnergy = 0;
      this.gatedMeanSq = -1; this.lufs = -70;
    }

    _configure(sr) {
      if (this.configuredSr === sr) return;
      this.configuredSr = sr;
      const maxHz = clamp(sr * 0.48, 41, 16000), minHz = Math.min(40, maxHz * 0.5), ratio = maxHz / minHz, maxBin = this.fftSize >> 1;
      for (let b = 0; b < this.bandCount; b += 1) {
        const lo = clamp(Math.floor((minHz * Math.pow(ratio, b / this.bandCount) * this.fftSize) / sr), 1, maxBin);
        this.bandStart[b] = lo;
        this.bandEnd[b] = clamp(Math.ceil((minHz * Math.pow(ratio, (b + 1) / this.bandCount) * this.fftSize) / sr), lo, maxBin);
      }
    }

    _smooth(cur, target) {
      const safe = Number.isFinite(target) ? clamp(target, 0, 1) : 0;
      const next = cur + (safe >= cur ? 0.65 : 0.22) * (safe - cur);
      return next < 1e-5 ? 0 : clamp(next, 0, 1);
    }

    _analyze(sr) {
      const n = this.fftSize, half = n >> 1;
      let sumSq = 0;
      for (let i = 0; i < n; i += 1) {
        const s = this.ring[i], dst = this.bitRev[i];
        sumSq += s * s; this.re[dst] = s * this.hann[i]; this.im[dst] = 0;
      }
      for (let halfSize = 1, step = half; halfSize < n; halfSize <<= 1, step >>= 1) {
        const size = halfSize << 1;
        for (let start = 0; start < n; start += size) {
          for (let k = 0, tw = 0; k < halfSize; k += 1, tw += step) {
            const a = start + k, b = a + halfSize, wRe = this.twRe[tw], wIm = this.twIm[tw];
            const tRe = this.re[b] * wRe - this.im[b] * wIm, tIm = this.re[b] * wIm + this.im[b] * wRe;
            this.re[b] = this.re[a] - tRe; this.im[b] = this.im[a] - tIm;
            this.re[a] += tRe; this.im[a] += tIm;
          }
        }
      }
      const scale = 4 / n, fluxEnd = Math.max(4, Math.floor(half / 3));
      let posFlux = 0;
      for (let k = 0; k <= half; k += 1) {
        const m = Math.hypot(this.re[k], this.im[k]) * scale;
        if (k >= 1 && k <= fluxEnd && m > this.prevMag[k]) posFlux += m - this.prevMag[k];
        this.prevMag[k] = this.mag[k] = m;
      }
      this.fluxAvg = this.fluxAvg * 0.88 + posFlux * 0.12;
      this.beatEnergy = this._smooth(this.beatEnergy, this.fluxAvg > 1e-4 ? clamp(posFlux / (this.fluxAvg * 1.85) - 0.35, 0, 1) : 0);

      let bSq = 0, bCnt = 0, mSq = 0, mCnt = 0, tSq = 0, tCnt = 0;
      for (let b = 0; b < this.bandCount; b += 1) {
        let peak = 0;
        for (let k = this.bandStart[b]; k <= this.bandEnd[b]; k += 1) if (this.mag[k] > peak) peak = this.mag[k];
        const target = peak > 1e-3 ? clamp((20 * Math.log10(peak) + 60) / 60, 0, 1) : 0, sq = target * target;
        this.smoothedBands[b] = this._smooth(this.smoothedBands[b], target);
        if (this.bandCount === 1) { bSq += sq; bCnt += 1; mSq += sq; mCnt += 1; tSq += sq; tCnt += 1; }
        else if (this.bandCount === 2) { if (b === 0) { bSq += sq; bCnt += 1; } else { tSq += sq; tCnt += 1; } mSq += sq; mCnt += 1; }
        else if (b < this.bassEnd) { bSq += sq; bCnt += 1; }
        else if (b < this.midEnd) { mSq += sq; mCnt += 1; }
        else { tSq += sq; tCnt += 1; }
      }
      this.bass = this._smooth(this.bass, bCnt ? Math.sqrt(bSq / bCnt) : 0);
      this.mid = this._smooth(this.mid, mCnt ? Math.sqrt(mSq / mCnt) : 0);
      this.treble = this._smooth(this.treble, tCnt ? Math.sqrt(tSq / tCnt) : 0);
      const meanSq = sumSq / n;
      this.rms = this._smooth(this.rms, Math.min(1, Math.sqrt(meanSq)));
      if (meanSq > 1e-5) {
        const alpha = 1 - Math.exp(-(n / sr) / 3.0);
        this.gatedMeanSq = this.gatedMeanSq < 0 ? meanSq : this.gatedMeanSq + (meanSq - this.gatedMeanSq) * alpha;
        this.lufs = clamp(-0.691 + 10 * Math.log10(this.gatedMeanSq), -70, 0);
      }
    }

    feed_f32(samples, channels, sampleRate) {
      if (!samples || !samples.length || !channels || !sampleRate) return false;
      this._configure(sampleRate);
      const frames = Math.floor(samples.length / channels), invCh = 1 / channels;
      let analyzed = false;
      for (let f = 0; f < frames; f += 1) {
        let mono = 0;
        for (let c = 0, base = f * channels; c < channels; c += 1) { const s = samples[base + c]; if (Number.isFinite(s)) mono += s; }
        this.ring[this.writePos++] = mono * invCh;
        if (this.writePos === this.fftSize) { this._analyze(sampleRate); this.writePos = 0; analyzed = true; }
      }
      return analyzed;
    }

    bands() { return this.smoothedBands; }
    metrics() { return [this.bass, this.mid, this.treble, this.rms, this.lufs, this.beatEnergy]; }
  }

  const createDspEngine = (fftSize = 256, bandCount = 24) =>
    state.wasm && typeof state.wasm.WasmSitaraDsp === "function" ? new state.wasm.WasmSitaraDsp(fftSize, bandCount) : new JsSitaraDsp(fftSize, bandCount);

  async function initWasm(customUrl) {
    if (forceJs()) { state.wasm = null; state.backend = "js"; return state.backend; }
    if (state.wasm) return state.backend;
    if (state.initPromise) return state.initPromise;
    state.initPromise = (async () => {
      try {
        if (typeof module === "object" && module.exports && typeof require === "function") {
          const path = require("path");
          state.wasm = require(customUrl || path.resolve(__dirname, "../../rust/sitara-core/pkg-node/sitara_core.js"));
          return (state.backend = "wasm-node");
        }
        for (const url of customUrl ? [customUrl] : ["./pkg/sitara_core.js", "./pkg-web/sitara_core.js"]) {
          try {
            const mod = await import(url);
            if (typeof mod.default === "function") await mod.default();
            state.wasm = mod;
            return (state.backend = "wasm-web");
          } catch { /* Try next candidate */ }
        }
      } catch { /* Pure-JS fallback */ }
      state.wasm = null;
      return (state.backend = "js");
    })();
    return state.initPromise;
  }

  return {
    initWasm, getBackend: () => state.backend, createDspEngine,
    parseLrc, parseLrcJs, parseTtml, parseTtmlJs,
    findActiveLyricIndex, findActiveLyricIndexJs, attachLyricsIndex,
    searchTracks, searchTracksJs, JsSitaraDsp,
  };
});
