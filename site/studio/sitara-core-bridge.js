/* Sitara v5.0 Core Acceleration Bridge (Pre-Warmed Zero-Copy Rust/WASM + 100%-Parity Pure-JS Fallback) */
((root, factory) => {
  const api = factory(root);
  if (typeof module === "object" && module.exports) module.exports = api; else root.SitaraCore = api;
})(typeof globalThis !== "undefined" ? globalThis : window, (root) => {
  "use strict";

  const state = {
    wasm: null,
    backend: "js",
    initPromise: null,
    wasmIndex: null,
    indexedTracksRef: null,
    indexedLen: -1,
    prewarmed: false,
    rgbaScratch: new Uint8Array(48 * 48 * 4),
    pcmScratch: new Float32Array(2048),
    lrcWarmSample: new Float64Array([0, 1000]),
  };
  const scriptBase = typeof document !== "undefined" && document.currentScript?.src ? document.currentScript.src : null;
  const clamp = (v, lo, hi) => (v < lo ? lo : v > hi ? hi : v), clamp01 = (v) => clamp(v, 0, 1);
  const forceJs = () => Boolean(root?.SITARA_FORCE_JS || (typeof process !== "undefined" && process.env?.SITARA_FORCE_JS === "1"));
  const nowUs = () => (typeof performance !== "undefined" && performance.now ? performance.now() * 1000 : Date.now() * 1000);

  /* ---- 1. O(log N) Active Lyric Binary Search ---- */
  function findActiveLyricIndexJs(list, pos, isMs = false) {
    let lo = 0, hi = list?.length || 0;
    while (lo < hi) { const m = (lo + hi) >>> 1, it = list[m]; if ((typeof it === "number" ? it : isMs ? it.start_ms : it.t) <= pos) lo = m + 1; else hi = m; }
    return lo === 0 ? -1 : lo - 1;
  }
  const findActiveLyricIndex = (lyrics, sec) => (!lyrics?.length ? -1 : state.wasm && lyrics._startsMsF64 instanceof Float64Array && lyrics._startsMsF64.length === lyrics.length ? state.wasm.wasm_find_active_line_ms(lyrics._startsMsF64, sec * 1000) : findActiveLyricIndexJs(lyrics, sec, false));
  const attachLyricsIndex = (lines) => { const a = new Float64Array(lines.length); for (let i = 0; i < lines.length; i += 1) a[i] = Math.round(lines[i].t * 1000); Object.defineProperty(lines, "_startsMsF64", { value: a, enumerable: false, configurable: true, writable: true }); return lines; };

  /* ---- 2. LRC & TTML Parsers ---- */
  function parseLrcClockMs(s) {
    const c = s.indexOf(":"); if (c <= 0 || c > 3) return null;
    const ms = s.slice(0, c), m = /^\d{1,3}$/.test(ms) && /^(\d{1,2})(?:[.:](\d{1,3}))?$/.exec(s.slice(c + 1));
    return m ? Number(ms) * 60000 + Number(m[1]) * 1000 + (m[2] ? Number(m[2]) * (m[2].length === 1 ? 100 : m[2].length === 2 ? 10 : 1) : 0) : null;
  }
  function parseLrcJs(rawText, trFn, trackDurationMs) {
    const rawLines = String(rawText || "").split(/\r?\n/), offRe = /^\[offset:\s*([+-]?\d+)\s*\]$/i, entries = []; let offsetMs = 0;
    for (const ln of rawLines) { const m = offRe.exec(ln.trim()); if (m) { offsetMs = Number(m[1]) || 0; break; } }
    for (const ln of rawLines) {
      let rest = ln.trim(); if (!rest || offRe.test(rest)) continue; const stamps = [];
      while (rest.startsWith("[")) { const cl = rest.indexOf("]"), ms = cl > 0 ? parseLrcClockMs(rest.slice(1, cl)) : null; if (ms === null) break; stamps.push(Math.max(0, ms - offsetMs)); rest = rest.slice(cl + 1); }
      const body = stamps.length ? rest.replace(/<\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?>/g, "").replace(/\s+/g, " ").trim() : "";
      if (body) for (const startMs of stamps) entries.push({ startMs, body });
    }
    entries.sort((a, b) => a.startMs - b.startMs);
    return attachLyricsIndex(entries.map((e, i) => ({ t: e.startMs / 1000, endT: (i + 1 < entries.length ? Math.max(e.startMs, entries[i + 1].startMs) : Math.max(e.startMs, trackDurationMs || e.startMs + 4000)) / 1000, text: e.body, rom: trFn ? trFn(e.body) : "" })));
  }
  const unpackWasmLines = (packed, trFn) => attachLyricsIndex(packed ? packed.split("\n").map((row) => { const [s, e, v, ...rest] = row.split("\t"), text = rest.join("\t"); return { t: Number(s) / 1000, endT: Number(e) / 1000, voice: v, text, rom: trFn ? trFn(text) : "" }; }) : []);
  const parseLrc = (raw, tr, dur) => (state.wasm?.wasm_parse_lrc_packed ? unpackWasmLines(state.wasm.wasm_parse_lrc_packed(String(raw || ""), dur || 0), tr) : parseLrcJs(raw, tr, dur));

  function parseTtmlTsMs(raw) {
    const t = String(raw || "").trim(); if (!t) return null;
    if (/ms$/i.test(t)) { const v = Number(t.slice(0, -2)); return Number.isFinite(v) ? Math.max(0, Math.round(v)) : null; }
    if (/s$/i.test(t)) { const v = Number(t.slice(0, -1)); return Number.isFinite(v) ? Math.max(0, Math.round(v * 1000)) : null; }
    const p = t.split(":").map(Number); if (p.length > 3 || p.some((v) => !Number.isFinite(v))) return null;
    return Math.max(0, Math.round((p.length === 1 ? p[0] : p.length === 2 ? p[0] * 60 + p[1] : p[0] * 3600 + p[1] * 60 + p[2]) * 1000));
  }
  const XML_ENT = { "&amp;": "&", "&apos;": "'", "&#39;": "'", "&quot;": '"', "&lt;": "<", "&gt;": ">" };
  function parseTtmlJs(xml, trFn) {
    const raw = String(xml || ""); if (!/<p[\s>]/i.test(raw)) return [];
    const lines = [], pRe = /<p\b([^>]*)>([\s\S]*?)<\/p>/gi, attrRe = /([a-zA-Z0-9:_-]+)\s*=\s*["']([^"']*)["']/g;
    for (let pm; (pm = pRe.exec(raw)) !== null; ) {
      const attrs = {}; attrRe.lastIndex = 0; for (let am; (am = attrRe.exec(pm[1])) !== null; ) attrs[am[1].toLowerCase()] = am[2];
      const startMs = parseTtmlTsMs(attrs.begin); if (startMs === null) continue;
      const body = pm[2].replace(/<span\b[^>]*ttm:role=["']x-bg["'][^>]*>[\s\S]*?<\/span>/gi, "").replace(/<[^>]+>/g, " ").replace(/&(?:amp|apos|#39|quot|lt|gt);/g, (m) => XML_ENT[m] || m).replace(/\s+/g, " ").trim();
      if (body) lines.push({ t: startMs / 1000, endT: Math.max(startMs, parseTtmlTsMs(attrs.end) || startMs + 3000) / 1000, text: body, rom: trFn ? trFn(body) : "" });
    }
    return attachLyricsIndex(lines.sort((a, b) => a.t - b.t));
  }
  const parseTtml = (xml, tr) => (state.wasm?.wasm_parse_ttml_packed ? unpackWasmLines(state.wasm.wasm_parse_ttml_packed(String(xml || "")), tr) : parseTtmlJs(xml, tr));

  /* ---- 3. Fuzzy Library Search + Pre-Built WasmLibraryIndex ---- */
  const foldAscii = (s) => String(s || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().replace(/\s+/g, " ").trim();
  function scoreFieldJs(q, f) {
    if (!q || !f) return 0; if (f === q) return 1.0; if (f.startsWith(q)) return 0.92;
    const pos = f.indexOf(q); if (pos !== -1) { const prev = pos > 0 ? f.charCodeAt(pos - 1) : 32; return Math.max(0.55, ([0, 32, 45, 95, 40, 47, 183].includes(prev) || pos === 0 ? 0.84 : 0.72) - Math.min(0.12, pos * 0.002)); }
    if (q.includes(" ") && q.split(" ").filter(Boolean).every((t) => f.includes(t))) return 0.76;
    let qi = 0, st = 0, maxSt = 0, first = -1, last = 0;
    for (let i = 0; i < f.length && qi < q.length; i += 1) if (f[i] === q[qi]) { if (first === -1) first = i; last = i; qi += 1; if (++st > maxSt) maxSt = st; } else st = 0;
    if (qi < q.length || !qi) return 0;
    const sc = 0.25 + Math.min(1, q.length / (last - first + 1)) * 0.25 + Math.min(1, maxSt / q.length) * 0.16; return sc >= 0.34 ? sc : 0;
  }
  function searchTracksJs(query, tracks, limit = 0) {
    const q = foldAscii(query); if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    const toks = q.includes(" ") ? q.split(" ").filter(Boolean) : null, scored = [];
    for (let i = 0; i < tracks.length; i += 1) {
      const tr = tracks[i], t = foldAscii(tr.title), a = foldAscii(tr.artist), al = foldAscii(tr.album);
      let s = Math.max(scoreFieldJs(q, t), scoreFieldJs(q, a) * 0.88, scoreFieldJs(q, al) * 0.72);
      if (!s && toks?.length && toks.every((tok) => t.includes(tok) || a.includes(tok) || al.includes(tok))) s = 0.68;
      if (s > 0) scored.push({ index: i, score: s });
    }
    scored.sort((a, b) => b.score - a.score || a.index - b.index); return scored.slice(0, limit > 0 ? limit : scored.length).map((h) => tracks[h.index]);
  }
  const cleanCol = (s) => String(s || "").replace(/[\t\n\r]/g, " ");
  function createIndex(tracks) {
    const list = Array.isArray(tracks) ? tracks : [];
    const packed = list.map((tr) => `${cleanCol(tr.title)}\t${cleanCol(tr.artist)}\t${cleanCol(tr.album)}`).join("\n");
    const wasmIdx = state.wasm?.WasmLibraryIndex ? new state.wasm.WasmLibraryIndex(packed) : null;
    return {
      tracks: list,
      len: list.length,
      wasmIndex: wasmIdx,
      backend: wasmIdx ? state.backend : "js",
      free() { this.wasmIndex?.free?.(); this.wasmIndex = null; },
    };
  }
  function searchIndex(indexOrTracks, query, limit = 0) {
    const q = String(query || "").trim();
    const isHandle = indexOrTracks && !Array.isArray(indexOrTracks) && Array.isArray(indexOrTracks.tracks);
    const tracks = isHandle ? indexOrTracks.tracks : (Array.isArray(indexOrTracks) ? indexOrTracks : []);
    if (!q) {
      const items = limit > 0 ? tracks.slice(0, limit) : tracks.slice();
      return { items, indices: items.map((_, i) => i), elapsedUs: 0.2, backend: isHandle ? indexOrTracks.backend : state.backend };
    }
    if (isHandle && state.wasm?.WasmLibraryIndex && !indexOrTracks.wasmIndex) {
      const packed = tracks.map((tr) => `${cleanCol(tr.title)}\t${cleanCol(tr.artist)}\t${cleanCol(tr.album)}`).join("\n");
      indexOrTracks.wasmIndex = new state.wasm.WasmLibraryIndex(packed);
      indexOrTracks.backend = state.backend;
    }
    const t0 = nowUs();
    if (isHandle && indexOrTracks.wasmIndex) {
      const idxArr = indexOrTracks.wasmIndex.search(q, limit);
      const items = new Array(idxArr.length);
      for (let i = 0; i < idxArr.length; i += 1) items[i] = tracks[idxArr[i]];
      return { items, indices: idxArr, elapsedUs: Math.max(0.1, nowUs() - t0), backend: state.backend };
    }
    const items = searchTracksJs(q, tracks, limit);
    return { items, indices: [], elapsedUs: Math.max(0.1, nowUs() - t0), backend: "js" };
  }
  function searchTracks(query, tracks, limit = 0) {
    const q = String(query || "").trim(); if (!q) return limit > 0 ? tracks.slice(0, limit) : tracks.slice();
    if (state.wasm?.WasmLibraryIndex) {
      if (state.indexedTracksRef !== tracks || state.indexedLen !== tracks.length || !state.wasmIndex) {
        state.wasmIndex?.free?.();
        state.wasmIndex = new state.wasm.WasmLibraryIndex(tracks.map((tr) => `${cleanCol(tr.title)}\t${cleanCol(tr.artist)}\t${cleanCol(tr.album)}`).join("\n"));
        state.indexedTracksRef = tracks; state.indexedLen = tracks.length;
      }
      return Array.from(state.wasmIndex.search(q, limit), (i) => tracks[i]);
    }
    return searchTracksJs(q, tracks, limit);
  }

  /* ---- 4. 6-Script Transliterator (wasm_transliterate + JS) ---- */
  const unpack = (s) => Object.assign(Object.create(null), Object.fromEntries(s.split(" ").map((p) => { const i = p.indexOf(":"); return [p.slice(0, i), p.slice(i + 1)]; })));
  const INDIC = {
    bn: { re: /[\u0980-\u09FF]/, v: "্", inh: "o", ind: unpack("অ:o আ:a ই:i ঈ:ii উ:u ঊ:uu ঋ:ri এ:e ঐ:oi ও:o ঔ:ou"), con: unpack("ক:k খ:kh গ:g ঘ:gh ঙ:ng চ:ch ছ:chh জ:j ঝ:jh ঞ:n ট:t ঠ:th ড:d ঢ:dh ণ:n ত:t থ:th দ:d ধ:dh ন:n প:p ফ:ph ব:b ভ:bh ম:m য:j র:r ল:l শ:sh ষ:sh স:s হ:h ড়:r ঢ়:rh য়:y ৎ:t"), m: unpack("া:a ি:i ী:i ু:u ূ:u ৃ:ri ে:e ৈ:oi ো:o ৌ:ou"), s: unpack("ং:ng ঃ:h ঁ:n") },
    hi: { re: /[\u0900-\u097F]/, v: "्", inh: "a", ind: unpack("अ:a आ:aa इ:i ई:ee उ:u ऊ:oo ऋ:ri ए:e ऐ:ai ओ:o औ:au"), con: unpack("क:k ख:kh ग:g घ:gh ङ:ng च:ch छ:chh ज:j झ:jh ञ:n ट:t ठ:th ड:d ढ:dh ण:n त:t थ:th द:d ध:dh न:n प:p फ:ph ब:b भ:bh म:m य:y र:r ल:l व:v श:sh ष:sh स:s ह:h ड़:r ढ़:rh क़:q ख़:kh ग़:gh ज़:z फ़:f"), m: unpack("ा:aa ि:i ी:ee ु:u ू:oo ृ:ri े:e ै:ai ो:o ौ:au"), s: unpack("ं:n ँ:n ः:h") },
  };
  const URDU = unpack("ا:a آ:aa ب:b پ:p ت:t ٹ:t ث:s ج:j چ:ch ح:h خ:kh د:d ڈ:d ذ:z ر:r ڑ:r ز:z ژ:zh س:s ش:sh ص:s ض:z ط:t ظ:z ع:a غ:gh ف:f ق:q ک:k ك:k گ:g ل:l م:m ن:n ں:n و:o ہ:h ھ:h ء:' ی:i ي:i ے:e ِ:e َ:a ُ:u");
  const KANA = unpack("きゃ:kya きゅ:kyu きょ:kyo しゃ:sha しゅ:shu しょ:sho ちゃ:cha ちゅ:chu ちょ:cho にゃ:nya にゅ:nyu にょ:nyo ひゃ:hya ひゅ:hyu ひょ:hyo みゃ:mya みゅ:myu みょ:myo りゃ:rya りゅ:ryu りょ:ryo ぎゃ:gya ぎゅ:gyu ぎょ:gyo じゃ:ja じゅ:ju じょ:jo びゃ:bya びゅ:byu びょ:byo ぴゃ:pya ぴゅ:pyu ぴょ:pyo あ:a い:i う:u え:e お:o か:ka き:ki く:ku け:ke こ:ko さ:sa し:shi す:su せ:se そ:so た:ta ち:chi つ:tsu て:te と:to な:na に:ni ぬ:nu ね:ne の:no は:ha ひ:hi ふ:fu へ:he ほ:ho ま:ma み:mi む:mu め:me も:mo や:ya ゆ:yu よ:yo ら:ra り:ri る:ru れ:re ろ:ro わ:wa を:o ん:n が:ga ぎ:gi ぐ:gu げ:ge ご:go ざ:za じ:ji ず:zu ぜ:ze ぞ:zo だ:da ぢ:ji づ:zu で:de ど:do ば:ba び:bi ぶ:bu べ:be ぼ:bo ぱ:pa ぴ:pi ぷ:pu ぺ:pe ぽ:po ぁ:a ぃ:i ぅ:u ぇ:e ぉ:o ー:-");
  const CYR = unpack("а:a б:b в:v г:g д:d е:e ё:yo ж:zh з:z и:i й:y к:k л:l м:m н:n о:o п:p р:r с:s т:t у:u ф:f х:kh ц:ts ч:ch ш:sh щ:shch ъ: ы:y ь: э:e ю:yu я:ya");
  const H_L = "g,kk,n,d,tt,r,m,b,pp,s,ss,,j,jj,ch,k,t,p,h".split(","), H_V = "a,ae,ya,yae,eo,e,yeo,ye,o,wa,wae,oe,yo,u,wo,we,wi,yu,eu,ui,i".split(","), H_T = ",k,k,k,n,n,n,t,l,l,l,l,l,l,l,l,m,p,p,t,t,ng,t,t,k,t,p,t".split(",");

  function runIndic(text, c) {
    let out = ""; const chars = Array.from(text);
    for (let i = 0; i < chars.length; i += 1) {
      const ch = chars[i], nx = chars[i + 1];
      if (c.ind[ch]) out += c.ind[ch]; else if (c.con[ch]) { out += c.con[ch]; if (nx === c.v) i += 1; else if (c.m[nx]) { out += c.m[nx]; i += 1; } else if (nx && (c.con[nx] || c.ind[nx] || c.s[nx])) out += c.inh; }
      else if (c.m[ch] || c.s[ch]) out += c.m[ch] || c.s[ch]; else if (ch !== c.v) out += ch;
    }
    return out.trim();
  }
  function transliterateJs(text) {
    if (!text || !/[\u0980-\u09FF\u0900-\u097F\u0600-\u06FF\u3040-\u30FF\uAC00-\uD7A3\u0400-\u04FF]/.test(text)) return "";
    if (INDIC.bn.re.test(text)) return runIndic(text, INDIC.bn); if (INDIC.hi.re.test(text)) return runIndic(text, INDIC.hi);
    if (/[\u0600-\u06FF]/.test(text)) return Array.from(text, (c) => (c in URDU ? URDU[c] : c)).join("").trim();
    if (/[\u3040-\u30FF]/.test(text)) { const h = text.replace(/[\u30A1-\u30F6]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0x60)); let out = ""; for (let i = 0; i < h.length; i += 1) { if (h[i] === "っ") out += (KANA[h.slice(i + 1, i + 3)] || KANA[h[i + 1]] || "")[0] || ""; else if (KANA[h.slice(i, i + 2)]) { out += KANA[h.slice(i, i + 2)]; i += 1; } else out += KANA[h[i]] || h[i]; } return out.trim(); }
    if (/[\uAC00-\uD7A3]/.test(text)) return Array.from(text, (ch) => { const c = ch.charCodeAt(0), idx = c - 0xac00; return idx < 0 || c > 0xd7a3 ? ch : H_L[Math.floor(idx / 588)] + H_V[Math.floor((idx % 588) / 28)] + H_T[idx % 28]; }).join("").trim();
    return Array.from(text, (ch) => { const low = ch.toLowerCase(), r = CYR[low]; return !(low in CYR) ? ch : ch !== low && r ? r[0].toUpperCase() + r.slice(1) : r; }).join("").trim();
  }
  const transliterate = (text) => (state.wasm?.wasm_transliterate ? state.wasm.wasm_transliterate(String(text || "")) : transliterateJs(text));

  /* ---- 5. OKLCH Palette & Sing/Crossfeed Kernels (Reused Typed Buffers) ---- */
  const lin = (c) => (c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4)), gam = (c) => (c <= 0.0031308 ? 12.92 * c : 1.055 * Math.pow(Math.max(0, c), 1 / 2.4) - 0.055);
  function rgbToOklch(r, g, b) {
    const lr = lin(r), lg = lin(g), lb = lin(b), l = Math.cbrt(0.41222147 * lr + 0.53633254 * lg + 0.05144599 * lb), m = Math.cbrt(0.2119035 * lr + 0.68069955 * lg + 0.10739696 * lb), s = Math.cbrt(0.08830246 * lr + 0.28171884 * lg + 0.6299787 * lb);
    const A = 1.9779985 * l - 2.4285922 * m + 0.4505937 * s, B = 0.02590404 * l + 0.78277177 * m - 0.80867577 * s;
    return [0.21045426 * l + 0.79361779 * m - 0.00407205 * s, Math.hypot(A, B), ((Math.atan2(B, A) * 180) / Math.PI + 360) % 360];
  }
  function oklchToRgb(L, C, hDeg) {
    const rad = (hDeg * Math.PI) / 180, A = C * Math.cos(rad), B = C * Math.sin(rad), l = Math.pow(L + 0.39633778 * A + 0.21580376 * B, 3), m = Math.pow(L - 0.10556135 * A - 0.06385417 * B, 3), s = Math.pow(L - 0.08948418 * A - 1.29148555 * B, 3);
    return [clamp01(gam(4.07674166 * l - 3.30771159 * m + 0.23096993 * s)), clamp01(gam(-1.268438 * l + 2.6097574 * m - 0.3413194 * s)), clamp01(gam(-0.00419609 * l - 0.70341861 * m + 1.7076147 * s))];
  }
  const rgbToHex = (rgb) => `#${rgb.map((v) => Math.round(clamp01(v) * 255).toString(16).padStart(2, "0")).join("")}`, hueDist = (a, b) => { const d = Math.abs(a - b) % 360; return d > 180 ? 360 - d : d; };
  function extractOklchPaletteJs(rgba, width = 48, height = 48) {
    if (!rgba || rgba.length < 4) return null; const sw = [], picked = [];
    for (let gy = 0; gy < 4; gy += 1) for (let gx = 0; gx < 6; gx += 1) {
      const cx = Math.floor(((gx + 0.5) / 6) * width), cy = Math.floor(((gy + 0.5) / 4) * height); let r = 0, g = 0, b = 0, cnt = 0;
      for (let dy = -2; dy <= 2; dy += 1) for (let dx = -2; dx <= 2; dx += 1) { const i = (clamp(cy + dy, 0, height - 1) * width + clamp(cx + dx, 0, width - 1)) * 4; if (i + 2 < rgba.length) { r += rgba[i]; g += rgba[i + 1]; b += rgba[i + 2]; cnt += 1; } }
      const [L, C, h] = rgbToOklch(r / (cnt * 255), g / (cnt * 255), b / (cnt * 255)); let sc = C * 2.1 + (1 - Math.abs(L - 0.52) * 1.4);
      if (h >= 35 && h <= 78 && C < 0.11) sc -= 0.7; if (C < 0.035) sc -= 0.85; if (L < 0.16 || L > 0.92) sc -= 0.55; sw.push({ L, C, h, sc });
    }
    sw.sort((a, b) => b.sc - a.sc); for (const gap of [32, 15]) for (const s of sw) if (picked.length < 4 && picked.every((p) => hueDist(p.h, s.h) >= gap)) picked.push(s);
    const anc = picked[0] || { L: 0.44, C: 0.12, h: 255 }, offs = [0, 34, -44, 165], tgtL = [0.42, 0.48, 0.34, 0.24];
    while (picked.length < 4) { const i = picked.length; picked.push({ L: i === 3 ? 0.28 : 0.42, C: Math.max(0.08, anc.C), h: (anc.h + offs[i] + 360) % 360 }); }
    const rgb = picked.slice(0, 4).map((p, i) => oklchToRgb(clamp(p.L * 0.4 + tgtL[i] * 0.6, 0.22, 0.56), clamp(p.C * 1.1, 0.06, 0.17), p.h));
    return { rgb, hex: rgb.map(rgbToHex), glow: `rgba(${rgb[0].map((v) => Math.round(v * 255)).join(",")},0.40)` };
  }
  function extractOklchPalette(rgba, w = 48, h = 48, dark = true) {
    if (state.wasm?.wasm_extract_oklch_palette && rgba?.length) {
      try {
        let bytes;
        if (rgba instanceof Uint8Array) bytes = rgba;
        else if (rgba instanceof Uint8ClampedArray) bytes = new Uint8Array(rgba.buffer, rgba.byteOffset, rgba.byteLength);
        else {
          if (state.rgbaScratch.length < rgba.length) state.rgbaScratch = new Uint8Array(rgba.length);
          state.rgbaScratch.set(rgba);
          bytes = state.rgbaScratch.subarray(0, rgba.length);
        }
        const argb = state.wasm.wasm_extract_oklch_palette(bytes, w, h, Boolean(dark));
        if (argb?.length >= 8) { const rgb = Array.from(argb.slice(4, 8), (u) => [((u >>> 16) & 255) / 255, ((u >>> 8) & 255) / 255, (u & 255) / 255]); return { rgb, hex: rgb.map(rgbToHex), accent: rgbToHex([((argb[0] >>> 16) & 255) / 255, ((argb[0] >>> 8) & 255) / 255, (argb[0] & 255) / 255]), glow: `rgba(${rgb[0].map((v) => Math.round(v * 255)).join(",")},0.40)` }; }
      } catch { /* Fallback */ }
    }
    return extractOklchPaletteJs(rgba, w, h);
  }
  function processSingCrossfeedJs(stereoF32, vocalCut = 0, crossfeed = 0, sr = 48000) {
    const out = stereoF32 instanceof Float32Array ? stereoF32 : new Float32Array(stereoF32 || []), cut = clamp01(vocalCut), xf = clamp01(crossfeed), dLen = clamp(Math.round(0.0003 * sr), 1, 64);
    const lpA = 1 - Math.exp((-2 * Math.PI * 700) / Math.max(8000, sr)), bA = 1 - Math.exp((-2 * Math.PI * 180) / Math.max(8000, sr)), dL = new Float32Array(dLen), dR = new Float32Array(dLen), norm = 1 / (1 + 0.32 * xf);
    for (let i = 0, lpL = 0, lpR = 0, bassMid = 0, di = 0; i + 1 < out.length; i += 2) {
      let l = out[i], r = out[i + 1];
      if (cut > 0) { const mid = 0.5 * (l + r), side = 0.5 * (l - r); bassMid += bA * (mid - bassMid); const adj = mid * (1 - cut) + (bassMid + (mid - bassMid) * 0.15) * cut; l = adj + side; r = adj - side; }
      if (xf > 0) { lpL += lpA * (l - lpL); lpR += lpA * (r - lpR); dL[di] = lpL; dR[di] = lpR; const ni = (di + 1) % dLen; l = (l + xf * dR[ni]) * norm; r = (r + xf * dL[ni]) * norm; di = ni; }
      out[i] = l; out[i + 1] = r;
    }
    return out;
  }
  function processSingCrossfeed(pcm, cut = 0, xf = 0, sr = 48000) {
    let buf = pcm;
    if (!(buf instanceof Float32Array)) {
      const len = pcm?.length || 0;
      if (state.pcmScratch.length < len) state.pcmScratch = new Float32Array(len);
      if (len) state.pcmScratch.set(pcm);
      buf = state.pcmScratch.subarray(0, len);
    }
    if (!state.wasm?.wasm_process_sing_crossfeed) return processSingCrossfeedJs(buf, cut, xf, sr);
    state.wasm.wasm_process_sing_crossfeed(buf, sr, cut, xf);
    return buf;
  }

  /* ---- 6. Streaming Radix-2 FFT + LUFS + Beat + Camelot Key + BPM + True Peak ---- */
  const CAM_MAJ = ["8B", "3B", "10B", "5B", "12B", "7B", "2B", "9B", "4B", "11B", "6B", "1B"], CAM_MIN = ["5A", "12A", "7A", "2A", "9A", "4A", "11A", "6A", "1A", "8A", "3A", "10A"];
  const KK_MAJ = [6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88], KK_MIN = [6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17];
  class JsSitaraDsp {
    constructor(fftSize = 256, bandCount = 24) {
      let n = 64; while (n < fftSize && n < 4096) n <<= 1; const half = n >> 1, log2n = Math.round(Math.log2(n)), bc = clamp(bandCount | 0, 1, 128);
      Object.assign(this, { fftSize: n, bandCount: bc, ring: new Float32Array(n), hann: new Float32Array(n), bitRev: new Uint32Array(n), twRe: new Float32Array(half), twIm: new Float32Array(half), re: new Float32Array(n), im: new Float32Array(n), mag: new Float32Array(half + 1), prevMag: new Float32Array(half + 1), chroma: new Float32Array(12), bandStart: new Uint32Array(bc), bandEnd: new Uint32Array(bc), smoothedBands: new Float32Array(bc), metricsBuf: new Float32Array(6), configuredSr: 0 });
      for (let i = 0; i < n; i += 1) { this.hann[i] = 0.5 - 0.5 * Math.cos((2 * Math.PI * i) / n); let v = i, r = 0; for (let b = 0; b < log2n; b += 1) { r = (r << 1) | (v & 1); v >>>= 1; } this.bitRev[i] = r; }
      for (let k = 0; k < half; k += 1) { const ang = (-2 * Math.PI * k) / n; this.twRe[k] = Math.cos(ang); this.twIm[k] = Math.sin(ang); }
      this.bassEnd = bc >= 3 ? clamp(Math.round(bc * 0.3), 1, bc - 2) : 1; this.midEnd = bc >= 3 ? clamp(Math.round(bc * 0.7), this.bassEnd + 1, bc - 1) : bc; this.reset();
    }
    reset() { this.ring.fill(0); this.prevMag.fill(0); this.smoothedBands.fill(0); this.chroma.fill(0); this.writePos = this.bass = this.mid = this.treble = this.rms = this.fluxAvg = this.beatEnergy = this.peakAbs = this.bpmEst = this.framesSeen = 0; this.lastBeatFrame = -1; this.gatedMeanSq = -1; this.lufs = -70; }
    _configure(sr) { if (this.configuredSr === sr) return; this.configuredSr = sr; const maxHz = clamp(sr * 0.48, 41, 16000), minHz = Math.min(40, maxHz * 0.5), ratio = maxHz / minHz, maxBin = this.fftSize >> 1; for (let b = 0; b < this.bandCount; b += 1) { const lo = clamp(Math.floor((minHz * Math.pow(ratio, b / this.bandCount) * this.fftSize) / sr), 1, maxBin); this.bandStart[b] = lo; this.bandEnd[b] = clamp(Math.ceil((minHz * Math.pow(ratio, (b + 1) / this.bandCount) * this.fftSize) / sr), lo, maxBin); } }
    _smooth(cur, t) { const x = Number.isFinite(t) ? clamp01(t) : 0, n = cur + (x >= cur ? 0.65 : 0.22) * (x - cur); return n < 1e-5 ? 0 : clamp01(n); }
    _analyze(sr) {
      const n = this.fftSize, half = n >> 1; let sumSq = 0;
      for (let i = 0; i < n; i += 1) { const s = this.ring[i], d = this.bitRev[i]; sumSq += s * s; this.re[d] = s * this.hann[i]; this.im[d] = 0; }
      for (let hs = 1, step = half; hs < n; hs <<= 1, step >>= 1) for (let st = 0; st < n; st += hs << 1) for (let k = 0, tw = 0; k < hs; k += 1, tw += step) {
        const a = st + k, b = a + hs, wr = this.twRe[tw], wi = this.twIm[tw], tr = this.re[b] * wr - this.im[b] * wi, ti = this.re[b] * wi + this.im[b] * wr;
        this.re[b] = this.re[a] - tr; this.im[b] = this.im[a] - ti; this.re[a] += tr; this.im[a] += ti;
      }
      const scale = 4 / n, fluxEnd = Math.max(4, Math.floor(half / 3)), prevBeat = this.beatEnergy; let posFlux = 0;
      for (let k = 0; k <= half; k += 1) {
        const m = Math.hypot(this.re[k], this.im[k]) * scale; if (k >= 1 && k <= fluxEnd && m > this.prevMag[k]) posFlux += m - this.prevMag[k]; this.prevMag[k] = this.mag[k] = m;
        if (k >= 1) { const freq = (k * sr) / n; if (freq >= 65 && freq <= 2000) this.chroma[((Math.round(12 * Math.log2(freq / 440) + 69) % 12) + 12) % 12] += m * m; }
      }
      this.fluxAvg = this.fluxAvg * 0.88 + posFlux * 0.12; this.beatEnergy = this._smooth(this.beatEnergy, this.fluxAvg > 1e-4 ? clamp01(posFlux / (this.fluxAvg * 1.85) - 0.35) : 0);
      if (this.beatEnergy > 0.42 && prevBeat <= 0.42) { if (this.lastBeatFrame >= 0) { const dt = (this.framesSeen - this.lastBeatFrame) / sr; if (dt >= 0.3 && dt <= 1.2) { const inst = 60 / dt; this.bpmEst = this.bpmEst ? this.bpmEst * 0.8 + inst * 0.2 : inst; } } this.lastBeatFrame = this.framesSeen; }
      let bSq = 0, bC = 0, mSq = 0, mC = 0, tSq = 0, tC = 0;
      for (let b = 0; b < this.bandCount; b += 1) {
        let pk = 0; for (let k = this.bandStart[b]; k <= this.bandEnd[b]; k += 1) if (this.mag[k] > pk) pk = this.mag[k];
        const tgt = pk > 1e-3 ? clamp01((20 * Math.log10(pk) + 60) / 60) : 0, sq = tgt * tgt; this.smoothedBands[b] = this._smooth(this.smoothedBands[b], tgt);
        if (this.bandCount === 1) { bSq += sq; bC += 1; mSq += sq; mC += 1; tSq += sq; tC += 1; } else if (this.bandCount === 2) { if (!b) { bSq += sq; bC += 1; } else { tSq += sq; tC += 1; } mSq += sq; mC += 1; } else if (b < this.bassEnd) { bSq += sq; bC += 1; } else if (b < this.midEnd) { mSq += sq; mC += 1; } else { tSq += sq; tC += 1; }
      }
      this.bass = this._smooth(this.bass, bC ? Math.sqrt(bSq / bC) : 0); this.mid = this._smooth(this.mid, mC ? Math.sqrt(mSq / mC) : 0); this.treble = this._smooth(this.treble, tC ? Math.sqrt(tSq / tC) : 0);
      const meanSq = sumSq / n; this.rms = this._smooth(this.rms, Math.min(1, Math.sqrt(meanSq)));
      if (meanSq > 1e-5) { const alpha = 1 - Math.exp(-(n / sr) / 3.0); this.gatedMeanSq = this.gatedMeanSq < 0 ? meanSq : this.gatedMeanSq + (meanSq - this.gatedMeanSq) * alpha; this.lufs = clamp(-0.691 + 10 * Math.log10(this.gatedMeanSq), -70, 0); }
    }
    feed_f32(samples, channels, sr) {
      if (!samples?.length || !channels || !sr) return false; this._configure(sr); const frames = Math.floor(samples.length / channels), inv = 1 / channels; let analyzed = false;
      for (let f = 0; f < frames; f += 1) {
        let mono = 0; for (let c = 0, base = f * channels; c < channels; c += 1) { const s = samples[base + c]; if (Number.isFinite(s)) { mono += s; const a = Math.abs(s); if (a > this.peakAbs) this.peakAbs = a; } }
        this.framesSeen += 1; this.ring[this.writePos++] = mono * inv; if (this.writePos === this.fftSize) { this._analyze(sr); this.writePos = 0; analyzed = true; }
      }
      return analyzed;
    }
    bands() { return this.smoothedBands; }
    metrics() { const m = this.metricsBuf; m[0] = this.bass; m[1] = this.mid; m[2] = this.treble; m[3] = this.rms; m[4] = this.lufs; m[5] = this.beatEnergy; return m; }
    true_peak_db() { return this.peakAbs > 1e-6 ? clamp(20 * Math.log10(this.peakAbs), -70, 6) : -70; }
    bpm() { return this.bpmEst > 0 ? Math.round(this.bpmEst * 10) / 10 : 0; }
    camelot_key() { let best = -1, code = "8A"; for (let r = 0; r < 12; r += 1) { let maj = 0, min = 0; for (let i = 0; i < 12; i += 1) { const c = this.chroma[(r + i) % 12]; maj += c * KK_MAJ[i]; min += c * KK_MIN[i]; } if (maj > best) { best = maj; code = CAM_MAJ[r]; } if (min > best) { best = min; code = CAM_MIN[r]; } } return best > 1e-6 ? code : "8A"; }
  }
  function createDspEngine(fftSize = 256, bandCount = 24) {
    if (!state.wasm?.WasmSitaraDsp) return new JsSitaraDsp(fftSize, bandCount);
    const w = new state.wasm.WasmSitaraDsp(fftSize, bandCount);
    if (typeof w.camelot_key === "function") return w;
    const aux = new JsSitaraDsp(fftSize, bandCount);
    return { reset: () => { w.reset(); aux.reset(); }, feed_f32: (s, c, sr) => { aux.feed_f32(s, c, sr); return w.feed_f32(s, c, sr); }, bands: () => w.bands(), metrics: () => w.metrics(), camelot_key: () => aux.camelot_key(), bpm: () => aux.bpm(), true_peak_db: () => aux.true_peak_db(), free: () => w.free?.() };
  }

  function prewarmWasm() {
    if (state.prewarmed || !state.wasm) return;
    state.prewarmed = true;
    try {
      state.wasm.wasm_find_active_line_ms?.(state.lrcWarmSample, 500);
      state.wasm.wasm_transliterate?.("সিতারা");
    } catch { /* Ignore */ }
  }

  async function initWasm(customUrl) {
    if (forceJs()) { state.wasm = null; return (state.backend = "js"); }
    if (state.wasm) return state.backend;
    if (state.initPromise) return state.initPromise;
    state.initPromise = (async () => {
      try {
        if (typeof module === "object" && module.exports && typeof require === "function") {
          state.wasm = require(customUrl || require("path").resolve(__dirname, "../../rust/sitara-core/pkg-node/sitara_core.js"));
          prewarmWasm();
          return (state.backend = "wasm-node");
        }
        const candidates = customUrl ? [customUrl] : [];
        if (scriptBase) candidates.push(new URL("./pkg/sitara_core.js", scriptBase).href);
        candidates.push("./pkg/sitara_core.js", "./studio/pkg/sitara_core.js", "./pkg-web/sitara_core.js");
        for (const url of candidates) {
          try {
            const mod = await import(url);
            if (typeof mod.default === "function") await mod.default();
            state.wasm = mod;
            prewarmWasm();
            return (state.backend = "wasm-web");
          } catch { /* Next */ }
        }
      } catch { /* Fallback */ }
      state.wasm = null;
      return (state.backend = "js");
    })();
    return state.initPromise;
  }

  // Pre-warm WASM automatically after browser boot without blocking initial paint
  if (typeof window !== "undefined" && typeof document !== "undefined" && !forceJs()) {
    const bootWarm = () => { initWasm().catch(() => {}); };
    if (typeof requestIdleCallback === "function") requestIdleCallback(bootWarm, { timeout: 120 });
    else setTimeout(bootWarm, 0);
  }

  return {
    initWasm, getBackend: () => state.backend, isPrewarmed: () => state.prewarmed,
    createDspEngine, JsSitaraDsp, parseLrc, parseLrcJs, parseTtml, parseTtmlJs,
    findActiveLyricIndex, findActiveLyricIndexJs, attachLyricsIndex,
    createIndex, searchIndex, searchTracks, searchTracksJs,
    transliterate, transliterateJs, rgbToOklch, oklchToRgb, extractOklchPalette, extractOklchPaletteJs,
    processSingCrossfeed, processSingCrossfeedJs,
    wasm_extract_oklch_palette: (r, w, h, d = true) => extractOklchPalette(r, w, h, d),
    wasm_transliterate: (t) => transliterate(t),
    wasm_process_sing_crossfeed: (p, c, x, s) => processSingCrossfeed(p, c, x, s),
  };
});
