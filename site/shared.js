/* Sitara v4.0 NOVA Shared Foundation: OKLCH Palettes, Camelot Wheel, DSP Routing, Sleeves & Karaoke */
(() => {
  "use strict";

  const PALETTES = [
    ["sitara", "Starlight Gold", "তারা সোনা", "#F5B841", "SAFFRON", "NEUTRAL"],
    ["saffron-dusk", "Saffron dusk", "জাফরানি গোধূলি", "#E88B2A", "SAFFRON", "WARM"],
    ["lotus", "Lotus", "পদ্ম", "#D95B82", "ROSE", "WARM"],
    ["indigo-ink", "Indigo ink", "নীল কালি", "#9D82F5", "VIOLET", "INK"],
    ["harbour", "Harbour", "বন্দর", "#58A6FF", "BLUE", "COOL"],
    ["monsoon", "Monsoon", "বর্ষা", "#2DD4BF", "TEAL", "COOL"],
    ["tea-garden", "Tea garden", "চা বাগান", "#6CD460", "GREEN", "GREEN"],
  ].map(([id, en, bn, swatch, accent, tone]) => ({ id, en, bn, swatch, accent, tone }));

  const EQ_FREQS = [31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const EQ_LABELS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"];
  const EQ_PRESETS = [
    ["flat", "Flat", "ফ্ল্যাট", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]], ["bass", "Bass boost", "বেস বুস্ট", [6, 5, 4, 2, 0, 0, 0, 0, 0, 0]],
    ["treble", "Treble boost", "ট্রেবল বুস্ট", [0, 0, 0, 0, 0, 1, 2, 4, 5, 6]], ["vocal", "Vocal", "ভোকাল", [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1]],
    ["rock", "Rock", "রক", [4, 3, 1, -1, -2, -1, 1, 3, 4, 4]], ["pop", "Pop", "পপ", [-1, 0, 2, 3, 4, 3, 1, 0, -1, -1]],
    ["classical", "Classical", "ক্লাসিক্যাল", [3, 2, 1, 0, 0, 0, -1, 0, 2, 3]], ["electronic", "Electronic", "ইলেকট্রনিক", [5, 4, 1, 0, -2, 1, 0, 2, 4, 5]],
    ["acoustic", "Acoustic", "অ্যাকুস্টিক", [3, 2, 1, 1, 2, 2, 3, 3, 2, 1]], ["late-night", "Late night", "গভীর রাত", [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3]],
  ].map(([id, en, bn, bands]) => ({ id, en, bn, bands }));

  const CAMELOT_WHEEL = { "1A": "Abm", "1B": "B", "2A": "Ebm", "2B": "F#", "3A": "Bbm", "3B": "Db", "4A": "Fm", "4B": "Ab", "5A": "Cm", "5B": "Eb", "6A": "Gm", "6B": "Bb", "7A": "Dm", "7B": "F", "8A": "Am", "8B": "C", "9A": "Em", "9B": "G", "10A": "Bm", "10B": "D", "11A": "F#m", "11B": "A", "12A": "C#m", "12B": "E" };
  function camelotDistance(a, b) {
    const pa = /^(\d+)([AB])$/i.exec(String(a || "")), pb = /^(\d+)([AB])$/i.exec(String(b || ""));
    if (!pa || !pb) return 99;
    const na = Number(pa[1]), nb = Number(pb[1]), same = pa[2].toUpperCase() === pb[2].toUpperCase(), diff = Math.min((na - nb + 12) % 12, (nb - na + 12) % 12);
    return diff === 0 && same ? 0 : (diff === 0 && !same) || (diff === 1 && same) ? 1 : diff + (same ? 1 : 2);
  }

  const makeTrack = (d) => ({ source: "synth", formatLabel: "OPUS 160K", codecDetail: "32-bit Float Synth PCM", durationSec: 96, rtl: false, camelot: "8A", ...d, lyrics: d.lyrics.map(([t, text, rom = ""]) => ({ t, text, rom })) });
  const SHOWCASE_TRACKS = [
    makeTrack({ id: "showcase-starlight", lang: "en", title: "Starlight Drift", artist: "Orchid Lane", album: "Nocturne Sessions", scriptLabel: "English · Streaming TTML sweep", lyricsSource: "Built-in enhanced LRC", bpm: 118, camelot: "8A", wave: "triangle", arp: [0, 2, 4, 6, 5, 4, 2, 7], palette: ["#243B6B", "#F5B841", "#121629"], mesh: ["#1D2D58", "#7B531B", "#3A1B38", "#0E111D"], glow: "rgba(245, 184, 65, 0.34)", scale: [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33], chords: [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63], [196, 246.94, 293.66, 392], [164.81, 246.94, 293.66, 329.63]], lyrics: [[0, "Under a sky of obsidian glass and quiet gold"], [12, "Every little star remembers how the chorus rose"], [24, "Spinning on an orbit built to carry every tone"], [36, "Nothing in the signal fades when midnight settles low"], [48, "Hold the tempo steady while the city drifts to sleep"], [60, "Warm acoustic embers glowing underneath the beat"], [72, "Every screen illuminates the rhythm in your hands"], [84, "Starlight keeps the melody alive across the night"]] }),
    makeTrack({ id: "showcase-meghla", lang: "bn", title: "মেঘলা আকাশ", artist: "Srabon Collective", album: "Monsoon Letters", scriptLabel: "বাংলা · Offline transliteration sweep", lyricsSource: "Built-in enhanced LRC · Bangla", bpm: 96, camelot: "8B", wave: "sine", arp: [0, 1, 3, 4, 5, 4, 3, 2], palette: ["#146E6A", "#5EEAD4", "#0B2430"], mesh: ["#0E5C58", "#1F8A82", "#163554", "#091520"], glow: "rgba(45, 212, 191, 0.34)", scale: [261.63, 293.66, 329.63, 392, 440, 523.25, 587.33, 659.25], chords: [[196, 261.63, 329.63, 392], [174.61, 220, 293.66, 349.23], [164.81, 246.94, 329.63, 392], [146.83, 220, 261.63, 329.63]], lyrics: [[0, "মেঘলা আকাশে জমে থাকা সুর", "Meghla akashe jome thaka shur"], [12, "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", "Brishti photay baje ochena nupur"], [24, "জানালার পাশে নীরব সন্ধ্যাতারা", "Janalar pashe nirob shondhyatara"], [36, "ধীরে ধীরে ভেসে যায় গানের ধারা", "Dhire dhire bheshe jay ganer dhara"], [48, "আলোর রেখায় আঁকা মৃদু কম্পন", "Alor rekhay anka mridu kompon"], [62, "রাতের বুকে জাগে চেনা গুঞ্জন", "Rater buke jage chena gunjon"], [76, "তারার কক্ষপথে বাজে মনসুন গান", "Tarar kokkhopothe baje monsoon gaan"]] }),
    makeTrack({ id: "showcase-shaam", lang: "ur", rtl: true, title: "شامِ ستارہ", artist: "Noor Ensemble", album: "Indigo Ink", scriptLabel: "اردو RTL · Offline transliteration", lyricsSource: "Built-in enhanced LRC · Urdu RTL", bpm: 104, camelot: "9A", wave: "triangle", arp: [0, 2, 3, 4, 6, 5, 4, 2], palette: ["#5B3FA8", "#C4B5FD", "#1F1240"], mesh: ["#432C85", "#7B3A6B", "#26164D", "#100A24"], glow: "rgba(157, 130, 245, 0.34)", scale: [220, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440], chords: [[220, 277.18, 329.63, 415.3], [174.61, 220, 277.18, 349.23], [196, 233.08, 293.66, 349.23], [164.81, 220, 277.18, 329.63]], lyrics: [[0, "شام کے سائے میں چمکا ایک ستارہ", "Shaam ke saaye mein chamka ek sitara"], [12, "خاموش رات میں گونجا ساز تمہارا", "Khamosh raat mein goonja saaz tumhara"], [24, "ہلکی سی روشنی دل کے قریب آئی", "Halki si roshni dil ke qareeb aayi"], [36, "ہر ایک دھن نے نئی داستان سنائی", "Har ek dhun ne nayi dastaan sunayi"], [48, "تاروں کے مدار میں بہتی ہے صدا", "Taaron ke madaar mein behti hai sadaa"], [62, "رات کی گود میں جاگی میٹھی نوا", "Raat ki god mein jaagi meethi nawaa"], [76, "ستارہ روشن رہے صبح ہونے تک", "Sitara roshan rahe subah hone tak"]] }),
    makeTrack({ id: "showcase-hoshizora", lang: "ja", title: "星空オービタル", artist: "Aoi Haru", album: "Harbour Lights", scriptLabel: "日本語 · Offline Romaji karaoke sweep", lyricsSource: "Built-in enhanced LRC · Japanese", bpm: 124, camelot: "10B", wave: "sine", arp: [0, 3, 5, 7, 6, 4, 3, 5], palette: ["#1E5AA8", "#93C5FD", "#0D2044"], mesh: ["#18498E", "#1F7EA8", "#162A5E", "#0A1328"], glow: "rgba(88, 166, 255, 0.34)", scale: [293.66, 329.63, 369.99, 440, 493.88, 587.33, 659.25, 739.99], chords: [[246.94, 293.66, 369.99, 440], [196, 246.94, 293.66, 369.99], [220, 277.18, 329.63, 440], [185, 220, 293.66, 369.99]], lyrics: [[0, "星空の軌道をなぞる静かなビート", "Hoshizora no kidou o nazoru shizuka na biito"], [12, "港の灯りがリズムに揺れている", "Minato no akari ga rizumu ni yurete iru"], [24, "夜風をすり抜けて響く透明な声", "Yokaze o surinukete hibiku toumei na koe"], [36, "光る言葉たちが今重なり合う", "Hikaru kotobatachi ga ima kasanariau"], [48, "途切れないメロディが街を包む", "Togirenai merodi ga machi o tsutsumu"], [62, "指先ひとつで音色がほどける", "Yubisaki hitotsu de neiro ga hodokeru"], [76, "朝焼けまで続く僕らのオービット", "Asayake made tsuzuku bokura no oobitto"]] }),
  ];

  const cloneShowcaseTracks = () => SHOWCASE_TRACKS.map((t) => ({ ...t, palette: [...t.palette], mesh: [...t.mesh], lyrics: t.lyrics.map((l) => ({ ...l })) }));
  const isRtlText = (s) => /[\u0600-\u06FF\u0590-\u05FF]/.test(s || "");
  const hasNonLatinScript = (s) => /[\u0980-\u09FF\u0900-\u097F\u0600-\u06FF\u3040-\u30FF\uAC00-\uD7A3\u0400-\u04FF]/.test(s || "");
  const transliterateText = (text) => window.SitaraCore?.transliterate?.(text) || "";
  const reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)"), isReducedMotion = () => reducedMotionQuery.matches;
  const $ = (id) => document.getElementById(id), $$ = (sel, root = document) => root.querySelectorAll(sel);
  const setText = (id, text) => { const n = $(id); if (n) n.textContent = text; }, setHidden = (id, hide) => { const n = $(id); if (n) n.hidden = Boolean(hide); }, toggleCls = (id, cls, on) => $(id)?.classList.toggle(cls, Boolean(on));
  const bindEv = (id, ev, fn) => $(id)?.addEventListener(ev, (e) => fn(e.target, e)), bindClick = (id, fn) => bindEv(id, "click", (_, e) => fn(e)), bindClicks = (pairs) => pairs.forEach(([id, fn]) => bindClick(id, fn));
  const bindChange = (id, fn) => bindEv(id, "change", fn), bindChanges = (pairs) => pairs.forEach(([id, fn]) => bindChange(id, fn));
  const bindRange = (id, fn) => bindEv(id, "input", fn), bindRanges = (pairs) => pairs.forEach(([id, fn]) => bindRange(id, fn));
  const formatTime = (sec) => { const s = Math.max(0, Math.floor(sec || 0)); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`; };

  function el(tag, props = null, ...children) {
    const node = document.createElement(tag);
    if (props) for (const [k, v] of Object.entries(props)) {
      if (v == null) continue;
      if (k === "class" || k === "className") node.className = v; else if (k === "text") node.textContent = v; else if (k === "html") node.innerHTML = v;
      else if (k === "style" && typeof v === "object") Object.assign(node.style, v); else if (k === "dataset") Object.assign(node.dataset, v);
      else if (k === "attrs") for (const [ak, av] of Object.entries(v)) node.setAttribute(ak, String(av));
      else if (k.startsWith("on") && typeof v === "function") node.addEventListener(k.slice(2).toLowerCase(), v); else node[k] = v;
    }
    for (const c of children.flat()) if (c != null && c !== false) node.appendChild(typeof c === "object" ? c : document.createTextNode(String(c)));
    return node;
  }
  function bindRadioGroup(selector, dataProp, onSelect, ariaAttr = "aria-checked") {
    const nodes = $$(selector);
    const sync = (val) => nodes.forEach((b) => { const on = b.dataset[dataProp] === String(val); b.classList.toggle("is-active", on); if (ariaAttr) b.setAttribute(ariaAttr, String(on)); });
    nodes.forEach((b) => b.addEventListener("click", () => { sync(b.dataset[dataProp]); onSelect(b.dataset[dataProp], b); }));
    return sync;
  }
  function renderSeg(hostId, items, attrName, activeVal, role = "radio", onSelect = null) {
    const host = typeof hostId === "string" ? $(hostId) : hostId; if (!host) return () => {};
    const prop = attrName.replace(/-([a-z])/g, (_, c) => c.toUpperCase()), aria = role === "tab" ? "aria-selected" : "aria-checked";
    host.replaceChildren(...items.map(([v, label, i18n, lang], idx) => el("button", { type: "button", class: `segmented__item${(activeVal !== undefined ? v === String(activeVal) : idx === 0) ? " is-active" : ""}`, dataset: { [prop]: v, ...(i18n ? { i18n } : {}) }, ...(lang ? { lang } : {}), attrs: { role, [aria]: activeVal !== undefined ? v === String(activeVal) : idx === 0 }, text: label })));
    return onSelect ? bindRadioGroup(`[data-${attrName}]`, prop, onSelect, aria) : () => {};
  }
  function fillSelect(id, opts, selected) { $(id)?.replaceChildren(...opts.map(([v, label]) => el("option", { value: String(v), selected: String(v) === String(selected), text: label }))); }
  function buildEqBands(hostId, cls, vals, onInput) {
    $(hostId)?.replaceChildren(...EQ_LABELS.map((hz, i) => el("div", { class: cls.col }, el("span", { class: cls.db, id: `${cls.dbId}-${i}`, text: vals[i] > 0 ? `+${vals[i]}` : String(vals[i]) }), el("div", { class: cls.wrap }, el("input", { type: "range", class: cls.slider || "", id: `${cls.inId}-${i}`, min: "-12", max: "12", step: "1", value: String(vals[i]), attrs: { "aria-label": `${hz} Hz` }, onInput: (e) => onInput(i, Number(e.target.value)) })), el("span", { class: cls.hz, text: hz }))));
  }
  function renderSignalList(hostId, nodes, extraCls = "") {
    $(hostId)?.replaceChildren(...nodes.map(([name, detail, st, mode]) => el("li", { class: `signal-node${extraCls ? ` ${extraCls}` : ""}${mode === "pure" ? " is-pure" : mode === "bypassed" ? " is-bypassed" : ""}` }, el("div", { class: "signal-node__info" }, el("div", { class: "signal-node__name", text: name }), el("div", { class: "signal-node__detail", text: detail })), el("span", { class: "signal-node__state tabular", text: st }))));
  }

  const createEqFilters = (ctx, gains) => EQ_FREQS.map((freq, i) => { const f = ctx.createBiquadFilter(); f.type = "peaking"; f.frequency.value = freq; f.Q.value = 1.4; if (gains) f.gain.value = gains[i]; return f; });
  const createLimiter = (ctx, threshold = -2) => { const l = ctx.createDynamicsCompressor(); l.threshold.value = threshold; l.knee.value = 6; l.ratio.value = 12; l.attack.value = 0.003; l.release.value = 0.14; return l; };
  function createDspCore(ctx, bus, outNode, eqBands, pureBypass, fftSize = 256, limiterThresh = -2) {
    const g = (v = 1) => { const n = ctx.createGain(); n.gain.value = v; return n; };
    const pureGain = g(pureBypass ? 1 : 0), dspSendGain = g(pureBypass ? 0 : 1), preamp = g(), filters = createEqFilters(ctx, eqBands), limiter = createLimiter(ctx, limiterThresh), analyser = ctx.createAnalyser();
    analyser.fftSize = fftSize; analyser.smoothingTimeConstant = 0.8; bus.connect(pureGain).connect(outNode);
    let eqTail = bus.connect(dspSendGain).connect(preamp); for (const f of filters) eqTail = eqTail.connect(f);
    return { g, pureGain, dspSendGain, preamp, filters, limiter, analyser, eqTail };
  }
  function triggerSynthStep(ctx, dest, track, step, speed = 1, scale = 1) {
    if (!ctx || ctx.state !== "running" || !dest || !track?.chords) return;
    const now = ctx.currentTime, beat = 60 / (track.bpm * speed), chord = track.chords[Math.floor(step / 8) % track.chords.length], wave = track.wave || "triangle", arp = track.arp || [0, 2, 4, 6];
    const tone = (type, freq, peak, atk, rel, stopAt, lpHz, ramp) => {
      const osc = ctx.createOscillator(), g = ctx.createGain(); osc.type = type; osc.frequency.setValueAtTime(freq, now);
      if (ramp) osc.frequency.exponentialRampToValueAtTime(ramp, now + rel);
      g.gain.setValueAtTime(atk ? 0.0001 : peak * scale, now); if (atk) g.gain.linearRampToValueAtTime(peak * scale, now + atk); g.gain.exponentialRampToValueAtTime(0.0001, now + rel);
      if (lpHz) { const lp = ctx.createBiquadFilter(); lp.type = "lowpass"; lp.frequency.setValueAtTime(lpHz, now); osc.connect(lp).connect(g); } else osc.connect(g);
      g.connect(dest); osc.start(now); osc.stop(now + stopAt);
    };
    if (step % 8 === 0) chord.forEach((f, i) => tone(i % 2 === 0 ? "sine" : wave, f, 0.07, 0.13, beat * 3.8, beat * 3.95, 1450));
    if (step % 4 === 0) tone("sine", chord[0] * 0.5, 0.17, 0.025, beat * 1.6, beat * 1.75);
    tone(wave, track.scale[arp[step % arp.length] % track.scale.length], 0.09, 0.014, beat * 0.82, beat * 0.92);
    if (step % 2 === 1) tone("triangle", 5300, 0.017, 0, 0.038, 0.044, 0, 1500);
  }

  function drawSitaraMark(ctx, cx, cy, size, alpha = 0.92, orbitAngle = 0) {
    ctx.save(); ctx.translate(cx, cy); ctx.scale(size / 108, size / 108);
    ctx.save(); ctx.rotate((-22 * Math.PI) / 180 + orbitAngle); ctx.strokeStyle = `rgba(255,255,255,${(alpha * 0.42).toFixed(3)})`; ctx.lineWidth = 2.2; ctx.beginPath(); ctx.ellipse(0, 0, 42, 13.5, 0, 0, Math.PI * 2); ctx.stroke(); ctx.restore();
    ctx.translate(-54, -54);
    const star = (a, m, pts) => { ctx.fillStyle = `rgba(255,255,255,${a.toFixed(3)})`; ctx.beginPath(); ctx.moveTo(m[0], m[1]); for (const [x1, y1, x2, y2] of pts) ctx.quadraticCurveTo(x1, y1, x2, y2); ctx.fill(); };
    star(alpha, [54, 22], [[55, 38.74, 64.72, 46.76], [51.65, 53.33, 37.67, 57.69], [31.13, 54.54, 22, 54], [52.2, 52.2, 54, 22]]);
    star(alpha * 0.72, [70.33, 50.31], [[76.87, 53.46, 86, 54], [55.8, 55.8, 54, 86], [53, 69.26, 43.28, 61.24], [57.25, 56.89, 70.33, 50.31]]);
    ctx.restore();
  }
  function drawProceduralCover(ctx, x, y, s, palette, energy = 0, orbitAngle = 0) {
    const [c1, c2, c3] = palette?.length >= 3 ? palette : ["#243B6B", "#F5B841", "#121629"];
    ctx.save(); ctx.translate(x, y);
    const bg = ctx.createLinearGradient(0, 0, s, s); bg.addColorStop(0, c3); bg.addColorStop(0.55, c1); bg.addColorStop(1, "#090A0D");
    ctx.fillStyle = bg; ctx.fillRect(0, 0, s, s);
    ctx.beginPath(); ctx.arc(s * 0.68, s * 0.34, s * 0.44, 0, Math.PI * 2); ctx.fillStyle = c2; ctx.globalAlpha = 0.22 + energy * 0.08; ctx.fill();
    ctx.globalAlpha = 0.92; ctx.beginPath(); ctx.arc(s * 0.5, s * 0.5, s * (0.28 + energy * 0.015), 0, Math.PI * 2); ctx.strokeStyle = c2; ctx.lineWidth = Math.max(1.5, s * 0.008); ctx.stroke();
    ctx.strokeStyle = "rgba(255,255,255,0.18)"; ctx.lineWidth = Math.max(1, s * 0.004);
    ctx.beginPath(); ctx.arc(s * 0.5, s * 0.5, s * 0.39, -0.8 + orbitAngle, 2.1 + orbitAngle); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(s * 0.14, s * 0.82); ctx.lineTo(s * 0.86, s * 0.18); ctx.stroke();
    ctx.globalAlpha = 1; drawSitaraMark(ctx, s * 0.5, s * 0.5, s * 0.28, 0.95, orbitAngle); ctx.restore();
  }
  function buildStarCoverSvgDataUrl(palette) {
    const [c1, c2, c3] = palette || ["#243B6B", "#F5B841", "#121629"];
    return `url("data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${c3}"/><stop offset="55%" stop-color="${c1}"/><stop offset="100%" stop-color="#090A0D"/></linearGradient></defs><rect width="108" height="108" fill="url(#g)"/><circle cx="72" cy="36" r="42" fill="${c2}" fill-opacity="0.22"/><circle cx="54" cy="54" r="29" fill="none" stroke="${c2}" stroke-width="1.2"/><line x1="16" y1="88" x2="92" y2="20" stroke="#fff" stroke-opacity="0.16" stroke-width="0.9"/><path d="M54,36 Q54.5,45.5 60,50 Q52.6,53.6 44.8,56 Q41.1,54.3 36,54 Q53,53 54,36 Z" fill="#fff" fill-opacity="0.94"/><path d="M63.2,51.9 Q66.9,53.7 72,54 Q55,55 54,72 Q53.5,62.5 48,58 Q55.8,55.6 63.2,51.9 Z" fill="#fff" fill-opacity="0.72"/></svg>`)}")`;
  }
  function applyTrackAtmosphere(track, shaderEngine, immediate = false) {
    const root = document.documentElement.style, mesh = track?.mesh || ["#1D2D58", "#7B531B", "#3A1B38", "#0E111D"];
    root.setProperty("--mesh-1", mesh[0]); root.setProperty("--mesh-2", mesh[1]); root.setProperty("--mesh-3", mesh[2]);
    root.setProperty("--cover-glow", track?.glow || "rgba(245, 184, 65, 0.34)"); shaderEngine?.setPalette(mesh, immediate);
  }
  function buildKaraokeSpans(parentEl, text) {
    const str = String(text || ""), totalChars = Math.max(1, str.replace(/\s+/g, "").length), words = []; let cursor = 0;
    for (const tok of str.split(/(\s+)/)) {
      if (!tok) continue; if (/^\s+$/.test(tok)) { parentEl.appendChild(document.createTextNode(tok)); continue; }
      const ws = cursor / totalChars; cursor += tok.length; const we = Math.max(ws + 0.01, cursor / totalChars);
      const span = el("span", { class: "karaoke-word", text: tok, dataset: { ws: ws.toFixed(4), we: we.toFixed(4) } });
      parentEl.appendChild(span); words.push({ el: span, ws, we });
    }
    return words;
  }
  function updateKaraokeSweep(words, lineFrac) {
    for (const w of words) {
      const wf = Math.max(0, Math.min(100, ((lineFrac - w.ws) / (w.we - w.ws)) * 100)), isSung = wf >= 99.9, isSweeping = wf > 0.1 && wf < 99.9;
      w.el.classList.toggle("is-sung", isSung); w.el.classList.toggle("is-sweeping", isSweeping);
      if (isSweeping) { w.el.style.setProperty("--wf-a", `${(wf * 1.18 - 18).toFixed(1)}%`); w.el.style.setProperty("--wf-b", `${(wf * 1.18).toFixed(1)}%`); }
    }
  }
  const clearKaraokeSweep = (words) => words.forEach((w) => w.el.classList.remove("is-sung", "is-sweeping"));
  function syncKaraokeSlot(slot, ai, lineFrac, immediate = false, scrollBias = 0.38, pinTop = -1) {
    if (!slot.host || !slot.rows.length) return; const prev = slot.lastActive, changed = prev !== ai;
    if (changed) {
      if (prev >= 0 && prev < slot.rows.length) { slot.rows[prev].btn.classList.remove("is-active"); clearKaraokeSweep(slot.rows[prev].words); if (prev > 0) slot.rows[prev - 1].btn.classList.remove("is-near"); if (prev + 1 < slot.rows.length) slot.rows[prev + 1].btn.classList.remove("is-near"); }
      if (ai > 0) slot.rows[ai - 1].btn.classList.add("is-near"); if (ai + 1 < slot.rows.length) slot.rows[ai + 1].btn.classList.add("is-near");
      slot.rows[ai].btn.classList.remove("is-near"); slot.rows[ai].btn.classList.add("is-active"); slot.lastActive = ai;
    }
    updateKaraokeSweep(slot.rows[ai].words, lineFrac);
    if ((changed || immediate) && slot.rows[ai].btn.offsetParent !== null && slot.host.offsetParent !== null) {
      const top = ai <= pinTop ? 0 : Math.max(0, slot.rows[ai].btn.offsetTop - slot.host.clientHeight * scrollBias);
      if (typeof slot.host.scrollTo === "function") slot.host.scrollTo({ top, behavior: immediate || isReducedMotion() ? "auto" : "smooth" }); else slot.host.scrollTop = top;
    }
  }

  function buildLyricRows(slot, track, cls, showRom, trFn, onLineClick, emptyText = "") {
    if (!slot.host) return; slot.rows = []; slot.lastActive = -1;
    if (!track?.lyrics?.length) return emptyText ? slot.host.replaceChildren(el("p", { class: "panel-note", style: { padding: "1.5rem 0" }, text: emptyText })) : slot.host.replaceChildren();
    const frag = document.createDocumentFragment();
    track.lyrics.forEach((line, i) => {
      const main = el("span", { class: `${cls}__main` }), words = buildKaraokeSpans(main, line.text), rom = line.rom || (trFn ? trFn(line.text) : "");
      const btn = el("button", { type: "button", class: `${cls}${track.rtl || isRtlText(line.text) ? ` ${cls}--rtl` : ""}`, ...(track.lang ? { lang: track.lang } : {}), dataset: { idx: String(i) }, onClick: () => onLineClick(line, i) }, main, showRom && rom ? el("span", { class: `${cls}__rom`, text: rom }) : null);
      slot.rows.push({ btn, words }); frag.appendChild(btn);
    });
    slot.host.replaceChildren(frag);
  }
  function stepLyricSlots(slots, track, effPos, immediate = false, scrollBias = 0.38, pinTop = -1, minFrac = 0.06, onLine = null) {
    if (!track?.lyrics?.length) return;
    const ai = Math.max(0, window.SitaraCore?.findActiveLyricIndex?.(track.lyrics, effPos) ?? track.lyrics.reduce((a, l, i) => (effPos >= l.t ? i : a), 0));
    const sT = track.lyrics[ai].t, nT = ai + 1 < track.lyrics.length ? track.lyrics[ai + 1].t : (track.durationSec || sT + 12);
    const frac = Math.max(minFrac, Math.min(1, (effPos - sT) / Math.max(0.6, nT - sT)));
    onLine?.(ai, track.lyrics[ai]);
    for (const slot of slots) syncKaraokeSlot(slot, ai, frac, immediate, scrollBias, pinTop);
  }

  window.SitaraShared = {
    PALETTES, EQ_FREQS, EQ_LABELS, EQ_PRESETS, SHOWCASE_TRACKS, cloneShowcaseTracks, CAMELOT_WHEEL, camelotDistance,
    rgbToOklch: (r, g, b) => window.SitaraCore?.rgbToOklch(r, g, b), oklchToRgb: (l, c, h) => window.SitaraCore?.oklchToRgb(l, c, h),
    extractOklchPalette: (rgba, w, h) => window.SitaraCore?.extractOklchPalette(rgba, w, h),
    isRtlText, hasNonLatinScript, transliterateText, isReducedMotion, $, $$, el, setText, setHidden, toggleCls,
    bindEv, bindClick, bindClicks, bindChange, bindChanges, bindRange, bindRanges, bindRadioGroup, renderSeg, fillSelect, buildEqBands, renderSignalList, formatTime,
    createEqFilters, createLimiter, createDspCore, triggerSynthStep, drawSitaraMark, drawProceduralCover, buildStarCoverSvgDataUrl, applyTrackAtmosphere,
    buildKaraokeSpans, updateKaraokeSweep, clearKaraokeSweep, syncKaraokeSlot, buildLyricRows, stepLyricSlots,
  };
})();