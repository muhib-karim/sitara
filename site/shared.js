/* Sitara v3.0 APEX Shared Foundation: Catalog, 6-Script Transliterator, Synth, Cover Art & Karaoke */
(() => {
  "use strict";

  const PALETTES = [
    ["sitara", "Sitara", "সিতারা", "#FA2D48", "CRIMSON", "NEUTRAL"],
    ["saffron-dusk", "Saffron dusk", "জাফরানি গোধূলি", "#FF9F1C", "SAFFRON", "WARM"],
    ["lotus", "Lotus", "পদ্ম", "#FF6B94", "ROSE", "WARM"],
    ["indigo-ink", "Indigo ink", "নীল কালি", "#A685FF", "VIOLET", "INK"],
    ["harbour", "Harbour", "বন্দর", "#4CA3FF", "BLUE", "COOL"],
    ["monsoon", "Monsoon", "বর্ষা", "#2AD6C2", "TEAL", "COOL"],
    ["tea-garden", "Tea garden", "চা বাগান", "#68D458", "GREEN", "GREEN"],
  ].map(([id, en, bn, swatch, accent, tone]) => ({ id, en, bn, swatch, accent, tone }));

  const EQ_FREQS = [31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const EQ_LABELS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"];
  const EQ_PRESETS = [
    ["flat", "Flat", "ফ্ল্যাট", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]],
    ["bass", "Bass boost", "বেস বুস্ট", [6, 5, 4, 2, 0, 0, 0, 0, 0, 0]],
    ["treble", "Treble boost", "ট্রেবল বুস্ট", [0, 0, 0, 0, 0, 1, 2, 4, 5, 6]],
    ["vocal", "Vocal", "ভোকাল", [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1]],
    ["rock", "Rock", "রক", [4, 3, 1, -1, -2, -1, 1, 3, 4, 4]],
    ["pop", "Pop", "পপ", [-1, 0, 2, 3, 4, 3, 1, 0, -1, -1]],
    ["classical", "Classical", "ক্লাসিক্যাল", [3, 2, 1, 0, 0, 0, -1, 0, 2, 3]],
    ["electronic", "Electronic", "ইলেকট্রনিক", [5, 4, 1, 0, -2, 1, 0, 2, 4, 5]],
    ["acoustic", "Acoustic", "অ্যাকুস্টিক", [3, 2, 1, 1, 2, 2, 3, 3, 2, 1]],
    ["late-night", "Late night", "গভীর রাত", [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3]],
  ].map(([id, en, bn, bands]) => ({ id, en, bn, bands }));

  const makeTrack = (d) => ({
    source: "synth", formatLabel: "WEB AUDIO", codecDetail: "32-bit Float Synth PCM", durationSec: 96, rtl: false,
    ...d, lyrics: d.lyrics.map(([t, text, rom = ""]) => ({ t, text, rom })),
  });

  const SHOWCASE_TRACKS = [
    makeTrack({
      id: "showcase-starlight", lang: "en", title: "Starlight Drift", artist: "Orchid Lane", album: "Nocturne Sessions",
      scriptLabel: "English · Streaming TTML sweep", lyricsSource: "Built-in enhanced LRC", bpm: 118, wave: "triangle", arp: [0, 2, 4, 6, 5, 4, 2, 7],
      palette: ["#FA2D48", "#FFD166", "#4A122C"], mesh: ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"], glow: "rgba(235, 58, 86, 0.56)",
      scale: [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
      chords: [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63], [196, 246.94, 293.66, 392], [164.81, 246.94, 293.66, 329.63]],
      lyrics: [
        [0, "Under a sky of crimson glass and quiet gold"], [12, "Every little star remembers how the chorus rose"],
        [24, "Spinning on an orbit built to carry every tone"], [36, "Nothing in the signal fades when midnight settles low"],
        [48, "Hold the tempo steady while the city drifts to sleep"], [60, "Warm acoustic embers glowing underneath the beat"],
        [72, "Every screen illuminates the rhythm in your hands"], [84, "Starlight keeps the melody alive across the night"],
      ],
    }),
    makeTrack({
      id: "showcase-meghla", lang: "bn", title: "মেঘলা আকাশ", artist: "Srabon Collective", album: "Monsoon Letters",
      scriptLabel: "বাংলা · Offline transliteration sweep", lyricsSource: "Built-in enhanced LRC · Bangla", bpm: 96, wave: "sine", arp: [0, 1, 3, 4, 5, 4, 3, 2],
      palette: ["#2AD6C4", "#B8F8F0", "#0A3242"], mesh: ["#0E9F9B", "#2EE0CE", "#13426B", "#081C2E"], glow: "rgba(38, 212, 198, 0.52)",
      scale: [261.63, 293.66, 329.63, 392, 440, 523.25, 587.33, 659.25],
      chords: [[196, 261.63, 329.63, 392], [174.61, 220, 293.66, 349.23], [164.81, 246.94, 329.63, 392], [146.83, 220, 261.63, 329.63]],
      lyrics: [
        [0, "মেঘলা আকাশে জমে থাকা সুর", "Meghla akashe jome thaka shur"],
        [12, "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", "Brishti photay baje ochena nupur"],
        [24, "জানালার পাশে নীরব সন্ধ্যাতারা", "Janalar pashe nirob shondhyatara"],
        [36, "ধীরে ধীরে ভেসে যায় গানের ধারা", "Dhire dhire bheshe jay ganer dhara"],
        [48, "আলোর রেখায় আঁকা মৃদু কম্পন", "Alor rekhay anka mridu kompon"],
        [62, "রাতের বুকে জাগে চেনা গুঞ্জন", "Rater buke jage chena gunjon"],
        [76, "তারার কক্ষপথে বাজে মনসুন গান", "Tarar kokkhopothe baje monsoon gaan"],
      ],
    }),
    makeTrack({
      id: "showcase-shaam", lang: "ur", rtl: true, title: "شامِ ستارہ", artist: "Noor Ensemble", album: "Indigo Ink",
      scriptLabel: "اردو RTL · Right-aligned offline transliteration", lyricsSource: "Built-in enhanced LRC · Urdu RTL", bpm: 104, wave: "triangle", arp: [0, 2, 3, 4, 6, 5, 4, 2],
      palette: ["#9B7BFF", "#F0D4FF", "#281352"], mesh: ["#784CE8", "#D9468F", "#2D1666", "#13092C"], glow: "rgba(155, 110, 255, 0.54)",
      scale: [220, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440],
      chords: [[220, 277.18, 329.63, 415.3], [174.61, 220, 277.18, 349.23], [196, 233.08, 293.66, 349.23], [164.81, 220, 277.18, 329.63]],
      lyrics: [
        [0, "شام کے سائے میں چمکا ایک ستارہ", "Shaam ke saaye mein chamka ek sitara"],
        [12, "خاموش رات میں گونجا ساز تمہارا", "Khamosh raat mein goonja saaz tumhara"],
        [24, "ہلکی سی روشنی دل کے قریب آئی", "Halki si roshni dil ke qareeb aayi"],
        [36, "ہر ایک دھن نے نئی داستان سنائی", "Har ek dhun ne nayi dastaan sunayi"],
        [48, "تاروں کے مدار میں بہتی ہے صدا", "Taaron ke madaar mein behti hai sadaa"],
        [62, "رات کی گود میں جاگی میٹھی نوا", "Raat ki god mein jaagi meethi nawaa"],
        [76, "ستارہ روشن رہے صبح ہونے تک", "Sitara roshan rahe subah hone tak"],
      ],
    }),
    makeTrack({
      id: "showcase-hoshizora", lang: "ja", title: "星空オービタル", artist: "Aoi Haru", album: "Harbour Lights",
      scriptLabel: "日本語 · Offline Romaji karaoke sweep", lyricsSource: "Built-in enhanced LRC · Japanese", bpm: 124, wave: "sine", arp: [0, 3, 5, 7, 6, 4, 3, 5],
      palette: ["#4AA4FF", "#CDE8FF", "#10285A"], mesh: ["#2074F0", "#38D0FF", "#18337A", "#0A1538"], glow: "rgba(68, 162, 255, 0.54)",
      scale: [293.66, 329.63, 369.99, 440, 493.88, 587.33, 659.25, 739.99],
      chords: [[246.94, 293.66, 369.99, 440], [196, 246.94, 293.66, 369.99], [220, 277.18, 329.63, 440], [185, 220, 293.66, 369.99]],
      lyrics: [
        [0, "星空の軌道をなぞる静かなビート", "Hoshizora no kidou o nazoru shizuka na biito"],
        [12, "港の灯りがリズムに揺れている", "Minato no akari ga rizumu ni yurete iru"],
        [24, "夜風をすり抜けて響く透明な声", "Yokaze o surinukete hibiku toumei na koe"],
        [36, "光る言葉たちが今重なり合う", "Hikaru kotobatachi ga ima kasanariau"],
        [48, "途切れないメロディが街を包む", "Togirenai merodi ga machi o tsutsumu"],
        [62, "指先ひとつで音色がほどける", "Yubisaki hitotsu de neiro ga hodokeru"],
        [76, "朝焼けまで続く僕らのオービット", "Asayake made tsuzuku bokura no oobitto"],
      ],
    }),
  ];

  const cloneShowcaseTracks = () => SHOWCASE_TRACKS.map((t) => ({ ...t, palette: [...t.palette], mesh: [...t.mesh], lyrics: t.lyrics.map((l) => ({ ...l })) }));

  /* ---- Compact Data-Driven 6-Script Offline Transliterator ---- */
  const unpack = (str) => Object.assign(Object.create(null), Object.fromEntries(str.split(" ").map((p) => { const i = p.indexOf(":"); return [p.slice(0, i), p.slice(i + 1)]; })));
  const INDIC = {
    bn: {
      re: /[\u0980-\u09FF]/, virama: "্", inh: "o",
      ind: unpack("অ:o আ:a ই:i ঈ:ii উ:u ঊ:uu ঋ:ri এ:e ঐ:oi ও:o ঔ:ou"),
      con: unpack("ক:k খ:kh গ:g ঘ:gh ঙ:ng চ:ch ছ:chh জ:j ঝ:jh ঞ:n ট:t ঠ:th ড:d ঢ:dh ণ:n ত:t থ:th দ:d ধ:dh ন:n প:p ফ:ph ব:b ভ:bh ম:m য:j র:r ল:l শ:sh ষ:sh স:s হ:h ড়:r ঢ়:rh য়:y ৎ:t"),
      matra: unpack("া:a ি:i ী:i ু:u ূ:u ৃ:ri ে:e ৈ:oi ো:o ৌ:ou"), sign: unpack("ং:ng ঃ:h ঁ:n"),
    },
    hi: {
      re: /[\u0900-\u097F]/, virama: "्", inh: "a",
      ind: unpack("अ:a आ:aa इ:i ई:ee उ:u ऊ:oo ऋ:ri ए:e ऐ:ai ओ:o औ:au"),
      con: unpack("क:k ख:kh ग:g घ:gh ङ:ng च:ch छ:chh ज:j झ:jh ञ:n ट:t ठ:th ड:d ढ:dh ण:n त:t थ:th द:d ध:dh न:n प:p फ:ph ब:b भ:bh म:m य:y र:r ल:l व:v श:sh ष:sh स:s ह:h ड़:r ढ़:rh क़:q ख़:kh ग़:gh ज़:z फ़:f"),
      matra: unpack("ा:aa ि:i ी:ee ु:u ू:oo ृ:ri े:e ै:ai ो:o ौ:au"), sign: unpack("ं:n ँ:n ः:h"),
    },
  };
  const URDU = unpack("ا:a آ:aa ب:b پ:p ت:t ٹ:t ث:s ج:j چ:ch ح:h خ:kh د:d ڈ:d ذ:z ر:r ڑ:r ز:z ژ:zh س:s ش:sh ص:s ض:z ط:t ظ:z ع:a غ:gh ف:f ق:q ک:k ك:k گ:g ل:l م:m ن:n ں:n و:o ہ:h ھ:h ء:' ی:i ي:i ے:e ِ:e َ:a ُ:u");
  const KANA = unpack("きゃ:kya きゅ:kyu きょ:kyo しゃ:sha しゅ:shu しょ:sho ちゃ:cha ちゅ:chu ちょ:cho にゃ:nya にゅ:nyu にょ:nyo ひゃ:hya ひゅ:hyu ひょ:hyo みゃ:mya みゅ:myu みょ:myo りゃ:rya りゅ:ryu りょ:ryo ぎゃ:gya ぎゅ:gyu ぎょ:gyo じゃ:ja じゅ:ju じょ:jo びゃ:bya びゅ:byu びょ:byo ぴゃ:pya ぴゅ:pyu ぴょ:pyo あ:a い:i う:u え:e お:o か:ka き:ki く:ku け:ke こ:ko さ:sa し:shi す:su せ:se そ:so た:ta ち:chi つ:tsu て:te と:to な:na に:ni ぬ:nu ね:ne の:no は:ha ひ:hi ふ:fu へ:he ほ:ho ま:ma み:mi む:mu め:me も:mo や:ya ゆ:yu よ:yo ら:ra り:ri る:ru れ:re ろ:ro わ:wa を:o ん:n が:ga ぎ:gi ぐ:gu げ:ge ご:go ざ:za じ:ji ず:zu ぜ:ze ぞ:zo だ:da ぢ:ji づ:zu で:de ど:do ば:ba び:bi ぶ:bu べ:be ぼ:bo ぱ:pa ぴ:pi ぷ:pu ぺ:pe ぽ:po ぁ:a ぃ:i ぅ:u ぇ:e ぉ:o ー:-");
  const CYR = unpack("а:a б:b в:v г:g д:d е:e ё:yo ж:zh з:z и:i й:y к:k л:l м:m н:n о:o п:p р:r с:s т:t у:u ф:f х:kh ц:ts ч:ch ш:sh щ:shch ъ: ы:y ь: э:e ю:yu я:ya");
  const H_LEAD = "g,kk,n,d,tt,r,m,b,pp,s,ss,,j,jj,ch,k,t,p,h".split(",");
  const H_VOW = "a,ae,ya,yae,eo,e,yeo,ye,o,wa,wae,oe,yo,u,wo,we,wi,yu,eu,ui,i".split(",");
  const H_TAIL = ",k,k,k,n,n,n,t,l,l,l,l,l,l,l,l,m,p,p,t,t,ng,t,t,k,t,p,t".split(",");

  const isRtlText = (s) => /[\u0600-\u06FF\u0590-\u05FF]/.test(s || "");
  const hasNonLatinScript = (s) => /[\u0980-\u09FF\u0900-\u097F\u0600-\u06FF\u3040-\u30FF\uAC00-\uD7A3\u0400-\u04FF]/.test(s || "");

  function runIndic(text, cfg) {
    let out = "";
    const chars = Array.from(text);
    for (let i = 0; i < chars.length; i += 1) {
      const ch = chars[i], nx = chars[i + 1];
      if (cfg.ind[ch]) out += cfg.ind[ch];
      else if (cfg.con[ch]) {
        out += cfg.con[ch];
        if (nx === cfg.virama) i += 1;
        else if (cfg.matra[nx]) { out += cfg.matra[nx]; i += 1; }
        else if (nx && (cfg.con[nx] || cfg.ind[nx] || cfg.sign[nx])) out += cfg.inh;
      } else if (cfg.matra[ch] || cfg.sign[ch]) out += cfg.matra[ch] || cfg.sign[ch];
      else if (ch !== cfg.virama) out += ch;
    }
    return out.trim();
  }

  function transliterateText(text) {
    if (!text || !hasNonLatinScript(text)) return "";
    if (INDIC.bn.re.test(text)) return runIndic(text, INDIC.bn);
    if (INDIC.hi.re.test(text)) return runIndic(text, INDIC.hi);
    if (/[\u0600-\u06FF]/.test(text)) return Array.from(text, (c) => (c in URDU ? URDU[c] : c)).join("").trim();
    if (/[\u3040-\u30FF]/.test(text)) {
      const hira = text.replace(/[\u30A1-\u30F6]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0x60));
      let out = "";
      for (let i = 0; i < hira.length; i += 1) {
        if (hira[i] === "っ") { const nx = KANA[hira.slice(i + 1, i + 3)] || KANA[hira[i + 1]] || ""; if (nx) out += nx[0]; }
        else if (KANA[hira.slice(i, i + 2)]) { out += KANA[hira.slice(i, i + 2)]; i += 1; }
        else out += KANA[hira[i]] || hira[i];
      }
      return out.trim();
    }
    if (/[\uAC00-\uD7A3]/.test(text)) {
      return Array.from(text, (ch) => { const c = ch.charCodeAt(0), idx = c - 0xac00; return idx < 0 || c > 0xd7a3 ? ch : H_LEAD[Math.floor(idx / 588)] + H_VOW[Math.floor((idx % 588) / 28)] + H_TAIL[idx % 28]; }).join("").trim();
    }
    if (/[\u0400-\u04FF]/.test(text)) {
      return Array.from(text, (ch) => { const low = ch.toLowerCase(), r = CYR[low]; return !(low in CYR) ? ch : ch !== low && r ? r[0].toUpperCase() + r.slice(1) : r; }).join("").trim();
    }
    return "";
  }

  /* ---- DOM, Formatting, Motion & Audio Helpers ---- */
  const reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");
  const isReducedMotion = () => reducedMotionQuery.matches;
  const $ = (id) => document.getElementById(id);
  const $$ = (sel, root = document) => root.querySelectorAll(sel);
  const setText = (id, text) => { const n = $(id); if (n) n.textContent = text; };
  const setHidden = (id, hide) => { const n = $(id); if (n) n.hidden = Boolean(hide); };
  const toggleCls = (id, cls, on) => { const n = $(id); if (n) n.classList.toggle(cls, Boolean(on)); };
  const bindEv = (id, ev, fn) => { const n = $(id); if (n) n.addEventListener(ev, (e) => fn(e.target, e)); };
  const bindClick = (id, fn) => bindEv(id, "click", (_, e) => fn(e));
  const bindClicks = (pairs) => pairs.forEach(([id, fn]) => bindClick(id, fn));
  const bindChange = (id, fn) => bindEv(id, "change", fn);
  const bindChanges = (pairs) => pairs.forEach(([id, fn]) => bindChange(id, fn));
  const bindRange = (id, fn) => bindEv(id, "input", fn);
  const bindRanges = (pairs) => pairs.forEach(([id, fn]) => bindRange(id, fn));
  const formatTime = (sec) => { const s = Math.max(0, Math.floor(sec || 0)); return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`; };

  function el(tag, props = null, ...children) {
    const node = document.createElement(tag);
    if (props) for (const [k, v] of Object.entries(props)) {
      if (v == null) continue;
      if (k === "class" || k === "className") node.className = v;
      else if (k === "text") node.textContent = v;
      else if (k === "html") node.innerHTML = v;
      else if (k === "style" && typeof v === "object") Object.assign(node.style, v);
      else if (k === "dataset") Object.assign(node.dataset, v);
      else if (k === "attrs") for (const [ak, av] of Object.entries(v)) node.setAttribute(ak, String(av));
      else if (k.startsWith("on") && typeof v === "function") node.addEventListener(k.slice(2).toLowerCase(), v);
      else node[k] = v;
    }
    for (const c of children.flat()) if (c != null && c !== false) node.appendChild(typeof c === "object" ? c : document.createTextNode(String(c)));
    return node;
  }

  function bindRadioGroup(selector, dataProp, onSelect, ariaAttr = "aria-checked") {
    const nodes = $$(selector);
    const sync = (val) => nodes.forEach((b) => {
      const on = b.dataset[dataProp] === String(val);
      b.classList.toggle("is-active", on);
      if (ariaAttr) b.setAttribute(ariaAttr, String(on));
    });
    nodes.forEach((b) => b.addEventListener("click", () => { sync(b.dataset[dataProp]); onSelect(b.dataset[dataProp], b); }));
    return sync;
  }

  const createEqFilters = (ctx, gains) => EQ_FREQS.map((freq, i) => {
    const f = ctx.createBiquadFilter();
    f.type = "peaking"; f.frequency.value = freq; f.Q.value = 1.4;
    if (gains) f.gain.value = gains[i];
    return f;
  });

  const createLimiter = (ctx, threshold = -2) => {
    const lim = ctx.createDynamicsCompressor();
    lim.threshold.value = threshold; lim.knee.value = 6; lim.ratio.value = 12; lim.attack.value = 0.003; lim.release.value = 0.14;
    return lim;
  };

  /* ---- Web Audio Polyphonic Synth Step ---- */
  function triggerSynthStep(ctx, dest, track, step, speed = 1, scale = 1) {
    if (!ctx || ctx.state !== "running" || !dest || !track || !track.chords) return;
    const now = ctx.currentTime, beat = 60 / (track.bpm * speed), chord = track.chords[Math.floor(step / 8) % track.chords.length];
    const wave = track.wave || "triangle", arp = track.arp || [0, 2, 4, 6];
    const tone = (type, freq, peak, atk, rel, stopAt, lpHz, ramp) => {
      const osc = ctx.createOscillator(), g = ctx.createGain();
      osc.type = type; osc.frequency.setValueAtTime(freq, now);
      if (ramp) osc.frequency.exponentialRampToValueAtTime(ramp, now + rel);
      g.gain.setValueAtTime(atk ? 0.0001 : peak * scale, now);
      if (atk) g.gain.linearRampToValueAtTime(peak * scale, now + atk);
      g.gain.exponentialRampToValueAtTime(0.0001, now + rel);
      if (lpHz) { const lp = ctx.createBiquadFilter(); lp.type = "lowpass"; lp.frequency.setValueAtTime(lpHz, now); osc.connect(lp).connect(g); }
      else osc.connect(g);
      g.connect(dest); osc.start(now); osc.stop(now + stopAt);
    };
    if (step % 8 === 0) chord.forEach((f, i) => tone(i % 2 === 0 ? "sine" : wave, f, 0.07, 0.13, beat * 3.8, beat * 3.95, 1450));
    if (step % 4 === 0) tone("sine", chord[0] * 0.5, 0.17, 0.025, beat * 1.6, beat * 1.75);
    tone(wave, track.scale[arp[step % arp.length] % track.scale.length], 0.09, 0.014, beat * 0.82, beat * 0.92);
    if (step % 2 === 1) tone("triangle", 5300, 0.017, 0, 0.038, 0.044, 0, 1500);
  }

  /* ---- Sitara Star Mark, Procedural Cover Canvas & Atmosphere Sync ---- */
  function drawSitaraMark(ctx, cx, cy, size, alpha = 0.94, orbitAngle = 0) {
    ctx.save(); ctx.translate(cx, cy); ctx.scale(size / 108, size / 108);
    ctx.save(); ctx.rotate((-22 * Math.PI) / 180 + orbitAngle);
    ctx.strokeStyle = `rgba(255,255,255,${(alpha * 0.48).toFixed(3)})`; ctx.lineWidth = 2.4;
    ctx.beginPath(); ctx.ellipse(0, 0, 42, 13.5, 0, 0, Math.PI * 2); ctx.stroke(); ctx.restore();
    ctx.translate(-54, -54);
    const star = (a, m, pts) => { ctx.fillStyle = `rgba(255,255,255,${a.toFixed(3)})`; ctx.beginPath(); ctx.moveTo(m[0], m[1]); for (const [x1, y1, x2, y2] of pts) ctx.quadraticCurveTo(x1, y1, x2, y2); ctx.fill(); };
    star(alpha, [54, 22], [[55, 38.74, 64.72, 46.76], [51.65, 53.33, 37.67, 57.69], [31.13, 54.54, 22, 54], [52.2, 52.2, 54, 22]]);
    star(alpha * 0.72, [70.33, 50.31], [[76.87, 53.46, 86, 54], [55.8, 55.8, 54, 86], [53, 69.26, 43.28, 61.24], [57.25, 56.89, 70.33, 50.31]]);
    ctx.restore();
  }

  function drawProceduralCover(ctx, x, y, s, palette, energy = 0, orbitAngle = 0) {
    const [c1, c2, c3] = palette && palette.length >= 3 ? palette : ["#FA2D48", "#FFD166", "#4A122C"];
    ctx.save(); ctx.translate(x, y);
    const base = ctx.createLinearGradient(0, 0, s, s);
    base.addColorStop(0, c1); base.addColorStop(0.58, c3); base.addColorStop(1, "#0B0A12");
    ctx.fillStyle = base; ctx.fillRect(0, 0, s, s);
    [[0.28, 0.26, 0.04, 0.66, 0.74, true], [0.77, 0.75, 0.03, 0.54, 0.34 + energy * 0.16, false]].forEach(([cx, cy, r0, r1, a, mid]) => {
      const g = ctx.createRadialGradient(s * cx, s * cy, s * r0, s * cx, s * cy, s * r1);
      g.addColorStop(0, c2); if (mid) g.addColorStop(0.45, c1); g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.globalAlpha = a; ctx.fillStyle = g; ctx.fillRect(0, 0, s, s);
    });
    ctx.globalAlpha = 1; drawSitaraMark(ctx, s * 0.5, s * 0.5, s * 0.68 * (1 + energy * 0.05), 0.94, orbitAngle);
    ctx.restore();
  }

  function buildStarCoverSvgDataUrl(palette) {
    const [c1, c2, c3] = palette || ["#FA2D48", "#FFD166", "#4A122C"];
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="bg" x1="0%" y1="0%" x2="100%" y2="100%"><stop offset="0%" stop-color="${c1}"/><stop offset="60%" stop-color="${c3}"/><stop offset="100%" stop-color="#0B0A12"/></linearGradient><radialGradient id="orb" cx="30%" cy="28%" r="62%"><stop offset="0%" stop-color="${c2}" stop-opacity="0.85"/><stop offset="100%" stop-color="${c1}" stop-opacity="0"/></radialGradient></defs><rect width="108" height="108" fill="url(#bg)"/><rect width="108" height="108" fill="url(#orb)"/><g transform="rotate(-22 54 54)"><ellipse cx="54" cy="54" rx="40" ry="13" fill="none" stroke="#FFFFFF" stroke-opacity="0.45" stroke-width="2"/></g><path d="M54,22 Q55,38.74 64.72,46.76 Q51.65,53.33 37.67,57.69 Q31.13,54.54 22,54 Q52.2,52.2 54,22 Z" fill="#FFFFFF" fill-opacity="0.94"/><path d="M70.33,50.31 Q76.87,53.46 86,54 Q55.8,55.8 54,86 Q53,69.26 43.28,61.24 Q57.25,56.89 70.33,50.31 Z" fill="#FFFFFF" fill-opacity="0.68"/></svg>`;
    return `url("data:image/svg+xml,${encodeURIComponent(svg)}")`;
  }

  function applyTrackAtmosphere(track, shaderEngine, immediate = false) {
    const root = document.documentElement.style, mesh = (track && track.mesh) || ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"];
    root.setProperty("--mesh-1", mesh[0]); root.setProperty("--mesh-2", mesh[1]); root.setProperty("--mesh-3", mesh[2]);
    root.setProperty("--cover-glow", (track && track.glow) || "rgba(235, 58, 86, 0.54)");
    if (shaderEngine) shaderEngine.setPalette(mesh, immediate);
  }

  /* ---- Leak-Proof 3-State Sequential Per-Word Karaoke Sweep ---- */
  function buildKaraokeSpans(parentEl, text) {
    const str = String(text || ""), totalChars = Math.max(1, str.replace(/\s+/g, "").length), words = [];
    let cursor = 0;
    for (const tok of str.split(/(\s+)/)) {
      if (!tok) continue;
      if (/^\s+$/.test(tok)) { parentEl.appendChild(document.createTextNode(tok)); continue; }
      const ws = cursor / totalChars; cursor += tok.length;
      const we = Math.max(ws + 0.01, cursor / totalChars);
      const span = el("span", { class: "karaoke-word", text: tok, dataset: { ws: ws.toFixed(4), we: we.toFixed(4) } });
      parentEl.appendChild(span); words.push({ el: span, ws, we });
    }
    return words;
  }

  function updateKaraokeSweep(words, lineFrac) {
    for (const w of words) {
      const wf = Math.max(0, Math.min(100, ((lineFrac - w.ws) / (w.we - w.ws)) * 100));
      const isSung = wf >= 99.9, isSweeping = wf > 0.1 && wf < 99.9;
      w.el.classList.toggle("is-sung", isSung); w.el.classList.toggle("is-sweeping", isSweeping);
      if (isSweeping) { w.el.style.setProperty("--wf-a", `${(wf * 1.18 - 18).toFixed(1)}%`); w.el.style.setProperty("--wf-b", `${(wf * 1.18).toFixed(1)}%`); }
    }
  }

  const clearKaraokeSweep = (words) => words.forEach((w) => w.el.classList.remove("is-sung", "is-sweeping"));

  function syncKaraokeSlot(slot, ai, lineFrac, immediate = false, scrollBias = 0.38, pinTop = -1) {
    if (!slot.host || !slot.rows.length) return;
    const prev = slot.lastActive, changed = prev !== ai;
    if (changed) {
      if (prev >= 0 && prev < slot.rows.length) {
        slot.rows[prev].btn.classList.remove("is-active"); clearKaraokeSweep(slot.rows[prev].words);
        if (prev > 0) slot.rows[prev - 1].btn.classList.remove("is-near");
        if (prev + 1 < slot.rows.length) slot.rows[prev + 1].btn.classList.remove("is-near");
      }
      if (ai > 0) slot.rows[ai - 1].btn.classList.add("is-near");
      if (ai + 1 < slot.rows.length) slot.rows[ai + 1].btn.classList.add("is-near");
      slot.rows[ai].btn.classList.remove("is-near"); slot.rows[ai].btn.classList.add("is-active"); slot.lastActive = ai;
    }
    updateKaraokeSweep(slot.rows[ai].words, lineFrac);
    if ((changed || immediate) && slot.rows[ai].btn.offsetParent !== null && slot.host.offsetParent !== null) {
      const top = ai <= pinTop ? 0 : Math.max(0, slot.rows[ai].btn.offsetTop - slot.host.clientHeight * scrollBias);
      if (typeof slot.host.scrollTo === "function") slot.host.scrollTo({ top, behavior: immediate || isReducedMotion() ? "auto" : "smooth" });
      else slot.host.scrollTop = top;
    }
  }

  window.SitaraShared = {
    PALETTES, EQ_FREQS, EQ_LABELS, EQ_PRESETS, SHOWCASE_TRACKS, cloneShowcaseTracks,
    isRtlText, hasNonLatinScript, transliterateText, isReducedMotion,
    $, $$, el, setText, setHidden, toggleCls, bindEv, bindClick, bindClicks, bindChange, bindChanges, bindRange, bindRanges, bindRadioGroup, formatTime,
    createEqFilters, createLimiter, triggerSynthStep,
    drawSitaraMark, drawProceduralCover, buildStarCoverSvgDataUrl, applyTrackAtmosphere,
    buildKaraokeSpans, updateKaraokeSweep, clearKaraokeSweep, syncKaraokeSlot,
  };
})();
