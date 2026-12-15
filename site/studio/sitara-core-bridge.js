/* Sitara Core Acceleration Bridge (Rust/WASM + 100%-parity pure-JS fallback)
 * Transparently loads ./pkg-web/sitara_core.js when built & present in browser,
 * or rust/sitara-core/pkg-node/sitara_core.js in Node; otherwise runs bit-exact pure JS.
 * Set window.SITARA_FORCE_JS = true (or env SITARA_FORCE_JS=1) to force pure-JS mode.
 */
(function (root, factory) {
  const api = factory(root);
  if (typeof module === "object" && module.exports) {
    module.exports = api;
  } else {
    root.SitaraCore = api;
  }
})(typeof globalThis !== "undefined" ? globalThis : window, function (root) {
  "use strict";

  const state = {
    wasm: null,
    backend: "js",
    initPromise: null,
    wasmIndex: null,
    indexedTracksRef: null,
    indexedLen: -1,
  };

  function forceJs() {
    if (root && root.SITARA_FORCE_JS) return true;
    if (typeof process !== "undefined" && process.env && process.env.SITARA_FORCE_JS === "1") return true;
    return false;
  }

  /* ---- Pure-JS O(log N) binary search for active lyric line ---- */
  function findActiveLyricIndexJs(lyricsOrStarts, positionSec, isMs = false) {
    const n = lyricsOrStarts ? lyricsOrStarts.length : 0;
    if (!n) return -1;
    let lo = 0;
    let hi = n;
    while (lo < hi) {
      const mid = (lo + hi) >>> 1;
      const item = lyricsOrStarts[mid];
      const val = typeof item === "number" ? item : (isMs ? item.start_ms : item.t);
      if (val <= positionSec) {
        lo = mid + 1;
      } else {
        hi = mid;
      }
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
    for (let i = 0; i < lines.length; i += 1) {
      arr[i] = Math.round(lines[i].t * 1000);
    }
    Object.defineProperty(lines, "_startsMsF64", {
      value: arr,
      enumerable: false,
      configurable: true,
      writable: true,
    });
    return lines;
  }

  /* ---- Pure-JS LRC + TTML Parsers (100% parity with rust/sitara-core) ---- */
  function parseLrcClockMs(s) {
    const colon = s.indexOf(":");
    if (colon <= 0 || colon > 3) return null;
    const minStr = s.slice(0, colon);
    if (!/^\d{1,3}$/.test(minStr)) return null;
    const rest = s.slice(colon + 1);
    const m = /^(\d{1,2})(?:[.:](\d{1,3}))?$/.exec(rest);
    if (!m) return null;
    const mins = Number(minStr);
    const secs = Number(m[1]);
    let ms = 0;
    if (m[2]) {
      if (m[2].length === 1) ms = Number(m[2]) * 100;
      else if (m[2].length === 2) ms = Number(m[2]) * 10;
      else ms = Number(m[2]);
    }
    return mins * 60000 + secs * 1000 + ms;
  }

  function parseLrcJs(rawText, transliterateFn, trackDurationMs) {
    const text = String(rawText || "");
    const rawLines = text.split(/\r?\n/);
    let offsetMs = 0;
    for (let i = 0; i < rawLines.length; i += 1) {
      const m = /^\[offset:\s*([+-]?\d+)\s*\]$/i.exec(rawLines[i].trim());
      if (m) {
        offsetMs = Number(m[1]) || 0;
        break;
      }
    }

    const entries = [];
    for (let i = 0; i < rawLines.length; i += 1) {
      const trimmed = rawLines[i].trim();
      if (!trimmed || /^\[offset:\s*([+-]?\d+)\s*\]$/i.test(trimmed)) continue;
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
      if (!body) continue;
      for (let j = 0; j < stamps.length; j += 1) {
        entries.push({ startMs: stamps[j], body });
      }
    }
    entries.sort((a, b) => a.startMs - b.startMs);
    const out = entries.map((e, idx) => {
      const endMs = idx + 1 < entries.length
        ? Math.max(e.startMs, entries[idx + 1].startMs)
        : Math.max(e.startMs, trackDurationMs || e.startMs + 4000);
      return {
        t: e.startMs / 1000,
        endT: endMs / 1000,
        text: e.body,
        rom: typeof transliterateFn === "function" ? transliterateFn(e.body) : "",
      };
    });
    return attachLyricsIndex(out);
  }

  function unpackWasmLines(packed, transliterateFn) {
    if (!packed) return attachLyricsIndex([]);
    const rows = packed.split("\n");
    const out = new Array(rows.length);
    for (let i = 0; i < rows.length; i += 1) {
      const row = rows[i];
      const t1 = row.indexOf("\t");
      const t2 = row.indexOf("\t", t1 + 1);
      const t3 = row.indexOf("\t", t2 + 1);
      const startMs = Number(row.slice(0, t1));
      const endMs = Number(row.slice(t1 + 1, t2));
      const voice = row.slice(t2 + 1, t3);
      const text = row.slice(t3 + 1);
      out[i] = {
        t: startMs / 1000,
        endT: endMs / 1000,
        voice,
        text,
        rom: typeof transliterateFn === "function" ? transliterateFn(text) : "",
      };
    }
    return attachLyricsIndex(out);
  }

  function parseLrc(rawText, transliterateFn, trackDurationMs) {
    if (state.wasm && typeof state.wasm.wasm_parse_lrc_packed === "function") {
      const packed = state.wasm.wasm_parse_lrc_packed(String(rawText || ""), trackDurationMs || 0);
      return unpackWasmLines(packed, transliterateFn);
    }
    return parseLrcJs(rawText, transliterateFn, trackDurationMs);
  }

  function parseTtmlTsMs(raw) {
    if (!raw) return null;
    const t = raw.trim();
    if (!t) return null;
    if (/ms$/i.test(t)) {
      const v = Number(t.slice(0, -2));
      return Number.isFinite(v) ? Math.max(0, Math.round(v)) : null;
    }
    if (/s$/i.test(t)) {
      const v = Number(t.slice(0, -1));
      return Number.isFinite(v) ? Math.max(0, Math.round(v * 1000)) : null;
    }
    const parts = t.split(":");
    if (parts.length === 1) {
      const v = Number(parts[0]);
      return Number.isFinite(v) ? Math.max(0, Math.round(v * 1000)) : null;
    }
    if (parts.length === 2) {
      const m = Number(parts[0]);
      const s = Number(parts[1]);
      return Number.isFinite(m) && Number.isFinite(s) ? Math.max(0, Math.round((m * 60 + s) * 1000)) : null;
    }
    if (parts.length === 3) {
      const h = Number(parts[0]);
      const m = Number(parts[1]);
      const s = Number(parts[2]);
      return Number.isFinite(h) && Number.isFinite(m) && Number.isFinite(s)
        ? Math.max(0, Math.round((h * 3600 + m * 60 + s) * 1000))
        : null;
    }
    return null;
  }

  function decodeXmlEntities(s) {
    return s
      .replace(/&amp;/g, "&")
      .replace(/&apos;/g, "'")
      .replace(/&#39;/g, "'")
      .replace(/&quot;/g, "\"")
      .replace(/&lt;/g, "<")
      .replace(/&gt;/g, ">");
  }

  function parseTtmlJs(xml, transliterateFn) {
    const raw = String(xml || "");
    if (!/<p[\s>]/i.test(raw)) return [];
    const lines = [];
    const pRe = /<p\b([^>]*)>([\s\S]*?)<\/p>/gi;
    const attrRe = /([a-zA-Z0-9:_-]+)\s*=\s*["']([^"']*)["']/g;
    let pm;
    while ((pm = pRe.exec(raw)) !== null) {
      const attrs = {};
      let am;
      attrRe.lastIndex = 0;
      while ((am = attrRe.exec(pm[1])) !== null) {
        attrs[am[1].toLowerCase()] = am[2];
      }
      const startMs = parseTtmlTsMs(attrs.begin);
      if (startMs === null) continue;
      const endMs = Math.max(startMs, parseTtmlTsMs(attrs.end) || startMs + 3000);
      const body = decodeXmlEntities(pm[2].replace(/<span\b[^>]*ttm:role=["']x-bg["'][^>]*>[\s\S]*?<\/span>/gi, "").replace(/<[^>]+>/g, " "))
        .replace(/\s+/g, " ")
        .trim();
      if (!body) continue;
      lines.push({
        t: startMs / 1000,
        endT: endMs / 1000,
        text: body,
        rom: typeof transliterateFn === "function" ? transliterateFn(body) : "",
      });
    }
    lines.sort((a, b) => a.t - b.t);
    return attachLyricsIndex(lines);
  }

  function parseTtml(xml, transliterateFn) {
    if (state.wasm && typeof state.wasm.wasm_parse_ttml_packed === "function") {
      const packed = state.wasm.wasm_parse_ttml_packed(String(xml || ""));
      return unpackWasmLines(packed, transliterateFn);
    }
    return parseTtmlJs(xml, transliterateFn);
  }

  /* ---- Pure-JS Fuzzy Library Search (100% parity with rust/sitara-core) ---- */
  function foldAscii(str) {
    return String(str || "")
      .normalize("NFD")
      .replace(/[\u0300-\u036f]/g, "")
      .toLowerCase()
      .replace(/\s+/g, " ")
      .trim();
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
    let qi = 0;
    let streak = 0;
    let maxStreak = 0;
    let firstPos = -1;
    let lastPos = 0;
    for (let i = 0; i < f.length && qi < q.length; i += 1) {
      if (f[i] === q[qi]) {
        if (firstPos === -1) firstPos = i;
        lastPos = i;
        qi += 1;
        streak += 1;
        if (streak > maxStreak) maxStreak = streak;
      } else {
        streak = 0;
      }
    }
    if (qi < q.length || qi === 0) return 0;
    const compactness = Math.min(1, q.length / (lastPos - firstPos + 1));
    const streakRatio = Math.min(1, maxStreak / q.length);
    const sc = 0.25 + compactness * 0.25 + streakRatio * 0.16;
    return sc >= 0.34 ? sc : 0;
  }

  function searchTracksJs(query, tracks, limit = 0) {
    const q = foldAscii(query);
    if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    const scored = [];
    for (let i = 0; i < tracks.length; i += 1) {
      const tr = tracks[i];
      const t = foldAscii(tr.title);
      const a = foldAscii(tr.artist);
      const al = foldAscii(tr.album);
      let s = Math.max(scoreFieldJs(q, t), scoreFieldJs(q, a) * 0.88, scoreFieldJs(q, al) * 0.72);
      if (s === 0 && q.includes(" ")) {
        const toks = q.split(" ").filter(Boolean);
        if (toks.length && toks.every((tok) => t.includes(tok) || a.includes(tok) || al.includes(tok))) {
          s = 0.68;
        }
      }
      if (s > 0) scored.push({ index: i, score: s });
    }
    scored.sort((a, b) => b.score - a.score || a.index - b.index);
    const maxN = limit > 0 ? Math.min(limit, scored.length) : scored.length;
    const out = new Array(maxN);
    for (let i = 0; i < maxN; i += 1) out[i] = tracks[scored[i].index];
    return out;
  }

  function ensureWasmLibraryIndex(tracks) {
    if (state.indexedTracksRef === tracks && state.indexedLen === tracks.length && state.wasmIndex) {
      return state.wasmIndex;
    }
    if (state.wasmIndex && typeof state.wasmIndex.free === "function") {
      state.wasmIndex.free();
    }
    const parts = new Array(tracks.length);
    for (let i = 0; i < tracks.length; i += 1) {
      const tr = tracks[i];
      const t = String(tr.title || "").replace(/[\t\n]/g, " ");
      const a = String(tr.artist || "").replace(/[\t\n]/g, " ");
      const al = String(tr.album || "").replace(/[\t\n]/g, " ");
      parts[i] = `${t}\t${a}\t${al}`;
    }
    state.wasmIndex = new state.wasm.WasmLibraryIndex(parts.join("\n"));
    state.indexedTracksRef = tracks;
    state.indexedLen = tracks.length;
    return state.wasmIndex;
  }

  function searchTracks(query, tracks, limit = 0) {
    const q = String(query || "").trim();
    if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    if (state.wasm && typeof state.wasm.WasmLibraryIndex === "function") {
      const idx = ensureWasmLibraryIndex(tracks);
      const indices = idx.search(q, limit);
      const out = new Array(indices.length);
      for (let i = 0; i < indices.length; i += 1) out[i] = tracks[indices[i]];
      return out;
    }
    return searchTracksJs(q, tracks, limit);
  }

  /* ---- Pure-JS Streaming Radix-2 FFT + LUFS + Beat Energy (100% parity) ---- */
  class JsSitaraDsp {
    constructor(fftSize = 256, bandCount = 24) {
      let n = 64;
      while (n < fftSize && n < 4096) n <<= 1;
      this.fftSize = n;
      this.bandCount = Math.max(1, Math.min(128, bandCount | 0));
      this.ring = new Float32Array(n);
      this.writePos = 0;
      this.hann = new Float32Array(n);
      this.bitRev = new Uint32Array(n);
      const log2n = Math.round(Math.log2(n));
      for (let i = 0; i < n; i += 1) {
        this.hann[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / n);
        let v = i;
        let r = 0;
        for (let b = 0; b < log2n; b += 1) {
          r = (r << 1) | (v & 1);
          v >>>= 1;
        }
        this.bitRev[i] = r;
      }
      const half = n >> 1;
      this.twRe = new Float32Array(half);
      this.twIm = new Float32Array(half);
      for (let k = 0; k < half; k += 1) {
        const ang = (-2 * Math.PI * k) / n;
        this.twRe[k] = Math.cos(ang);
        this.twIm[k] = Math.sin(ang);
      }
      this.re = new Float32Array(n);
      this.im = new Float32Array(n);
      this.mag = new Float32Array(half + 1);
      this.prevMag = new Float32Array(half + 1);
      this.bandStart = new Uint32Array(this.bandCount);
      this.bandEnd = new Uint32Array(this.bandCount);
      this.smoothedBands = new Float32Array(this.bandCount);
      this.configuredSr = 0;
      this.bassEnd = this.bandCount >= 3 ? Math.max(1, Math.min(this.bandCount - 2, Math.round(this.bandCount * 0.3))) : 1;
      this.midEnd = this.bandCount >= 3 ? Math.max(this.bassEnd + 1, Math.min(this.bandCount - 1, Math.round(this.bandCount * 0.7))) : this.bandCount;
      this.reset();
    }

    reset() {
      this.ring.fill(0);
      this.writePos = 0;
      this.prevMag.fill(0);
      this.smoothedBands.fill(0);
      this.bass = 0;
      this.mid = 0;
      this.treble = 0;
      this.rms = 0;
      this.gatedMeanSq = -1;
      this.lufs = -70;
      this.fluxAvg = 0;
      this.beatEnergy = 0;
    }

    _configure(sr) {
      if (this.configuredSr === sr) return;
      this.configuredSr = sr;
      const nyq = sr * 0.5;
      const maxHz = Math.max(41, Math.min(16000, nyq * 0.96));
      const minHz = Math.min(40, maxHz * 0.5);
      const ratio = maxHz / minHz;
      const maxBin = this.fftSize >> 1;
      for (let b = 0; b < this.bandCount; b += 1) {
        const fLo = minHz * Math.pow(ratio, b / this.bandCount);
        const fHi = minHz * Math.pow(ratio, (b + 1) / this.bandCount);
        const lo = Math.max(1, Math.min(maxBin, Math.floor((fLo * this.fftSize) / sr)));
        const hi = Math.max(lo, Math.min(maxBin, Math.ceil((fHi * this.fftSize) / sr)));
        this.bandStart[b] = lo;
        this.bandEnd[b] = hi;
      }
    }

    _smooth(cur, target) {
      const safe = Number.isFinite(target) ? Math.max(0, Math.min(1, target)) : 0;
      const coeff = safe >= cur ? 0.65 : 0.22;
      const next = cur + coeff * (safe - cur);
      return next < 1e-5 ? 0 : Math.max(0, Math.min(1, next));
    }

    _analyze(sr) {
      const n = this.fftSize;
      let sumSq = 0;
      for (let i = 0; i < n; i += 1) {
        const s = this.ring[i];
        sumSq += s * s;
        const dst = this.bitRev[i];
        this.re[dst] = s * this.hann[i];
        this.im[dst] = 0;
      }
      let halfSize = 1;
      let step = n >> 1;
      while (halfSize < n) {
        const size = halfSize << 1;
        for (let start = 0; start < n; start += size) {
          let tw = 0;
          for (let k = 0; k < halfSize; k += 1) {
            const a = start + k;
            const b = a + halfSize;
            const wRe = this.twRe[tw];
            const wIm = this.twIm[tw];
            const tRe = this.re[b] * wRe - this.im[b] * wIm;
            const tIm = this.re[b] * wIm + this.im[b] * wRe;
            this.re[b] = this.re[a] - tRe;
            this.im[b] = this.im[a] - tIm;
            this.re[a] += tRe;
            this.im[a] += tIm;
            tw += step;
          }
        }
        halfSize = size;
        step >>= 1;
      }
      const half = n >> 1;
      const scale = 4 / n;
      const fluxEnd = Math.max(4, Math.floor(half / 3));
      let posFlux = 0;
      for (let k = 0; k <= half; k += 1) {
        const m = Math.hypot(this.re[k], this.im[k]) * scale;
        if (k >= 1 && k <= fluxEnd && m > this.prevMag[k]) posFlux += m - this.prevMag[k];
        this.prevMag[k] = m;
        this.mag[k] = m;
      }
      this.fluxAvg = this.fluxAvg * 0.88 + posFlux * 0.12;
      const normFlux = this.fluxAvg > 1e-4 ? Math.max(0, Math.min(1, posFlux / (this.fluxAvg * 1.85) - 0.35)) : 0;
      this.beatEnergy = this._smooth(this.beatEnergy, normFlux);

      let bSq = 0, bCnt = 0, mSq = 0, mCnt = 0, tSq = 0, tCnt = 0;
      for (let b = 0; b < this.bandCount; b += 1) {
        let peak = 0;
        for (let k = this.bandStart[b]; k <= this.bandEnd[b]; k += 1) {
          if (this.mag[k] > peak) peak = this.mag[k];
        }
        const target = peak > 1e-3 ? Math.max(0, Math.min(1, (20 * Math.log10(peak) + 60) / 60)) : 0;
        this.smoothedBands[b] = this._smooth(this.smoothedBands[b], target);
        const sq = target * target;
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
        this.lufs = Math.max(-70, Math.min(0, -0.691 + 10 * Math.log10(this.gatedMeanSq)));
      }
    }

    feed_f32(samples, channels, sampleRate) {
      if (!samples || !samples.length || !channels || !sampleRate) return false;
      this._configure(sampleRate);
      const frames = Math.floor(samples.length / channels);
      const invCh = 1 / channels;
      let analyzed = false;
      for (let f = 0; f < frames; f += 1) {
        const base = f * channels;
        let mono = 0;
        for (let c = 0; c < channels; c += 1) {
          const s = samples[base + c];
          if (Number.isFinite(s)) mono += s;
        }
        this.ring[this.writePos++] = mono * invCh;
        if (this.writePos === this.fftSize) {
          this._analyze(sampleRate);
          this.writePos = 0;
          analyzed = true;
        }
      }
      return analyzed;
    }

    bands() {
      return this.smoothedBands;
    }

    metrics() {
      return [this.bass, this.mid, this.treble, this.rms, this.lufs, this.beatEnergy];
    }
  }

  function createDspEngine(fftSize = 256, bandCount = 24) {
    if (state.wasm && typeof state.wasm.WasmSitaraDsp === "function") {
      return new state.wasm.WasmSitaraDsp(fftSize, bandCount);
    }
    return new JsSitaraDsp(fftSize, bandCount);
  }

  async function initWasm(customUrl) {
    if (forceJs()) {
      state.wasm = null;
      state.backend = "js";
      return state.backend;
    }
    if (state.wasm) return state.backend;
    if (state.initPromise) return state.initPromise;

    state.initPromise = (async () => {
      try {
        if (typeof module === "object" && module.exports && typeof require === "function") {
          const path = require("path");
          const pkgPath = customUrl || path.resolve(__dirname, "../../rust/sitara-core/pkg-node/sitara_core.js");
          const mod = require(pkgPath);
          state.wasm = mod;
          state.backend = "wasm-node";
          return state.backend;
        }
        const url = customUrl || "./pkg-web/sitara_core.js";
        const mod = await import(url);
        if (typeof mod.default === "function") {
          await mod.default();
        }
        state.wasm = mod;
        state.backend = "wasm-web";
        return state.backend;
      } catch {
        state.wasm = null;
        state.backend = "js";
        return state.backend;
      }
    })();
    return state.initPromise;
  }

  return {
    initWasm,
    getBackend: () => state.backend,
    createDspEngine,
    parseLrc,
    parseLrcJs,
    parseTtml,
    parseTtmlJs,
    findActiveLyricIndex,
    findActiveLyricIndexJs,
    attachLyricsIndex,
    searchTracks,
    searchTracksJs,
    JsSitaraDsp,
  };
});
