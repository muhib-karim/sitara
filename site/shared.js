/* Sitara v5.0 Shared Foundation: OKLCH Palettes, AutoEQ Profiles, 8-Style Sleeves, Camelot Wheel, DSP Routing & Karaoke */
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

  const AUTOEQ_PROFILES = [
    ["off", "Off / Direct", [0, 0, 0, 0, 0, 0, 0, 0, 0, 0]],
    ["harman-2019", "Harman Over-Ear 2019", [3, 2, 0, -1, 0, 1, 2, 2, 1, 0]],
    ["hd650", "Sennheiser HD 650", [4, 3, 1, -1, 0, 0, 1, 2, 2, 3]],
    ["hd600", "Sennheiser HD 600", [4, 3, 1, 0, 0, 0, 0, 1, 2, 2]],
    ["dt770", "Beyerdynamic DT 770 Pro", [2, 1, 0, 1, 1, 0, 1, -3, -4, -1]],
    ["ath-m50x", "Audio-Technica ATH-M50x", [-1, -2, -2, 0, 1, 2, 1, -2, 1, 2]],
    ["airpods-pro-2", "Apple AirPods Pro 2", [1, 1, 0, -1, 0, 1, 2, 1, 1, 2]],
    ["sony-xm5", "Sony WH-1000XM5", [-4, -3, -2, 0, 1, 2, 3, 2, 2, 3]],
    ["blessing-3", "Moondrop Blessing 3 IEM", [2, 1, 0, 0, 0, 0, -1, 1, 2, 1]],
    ["sundara", "HiFiMAN Sundara Planar", [4, 3, 1, 0, 0, 1, 2, 0, -1, 1]],
  ].map(([id, label, bands]) => ({ id, label, bands }));

  const CAMELOT_WHEEL = { "1A": "Abm", "1B": "B", "2A": "Ebm", "2B": "F#", "3A": "Bbm", "3B": "Db", "4A": "Fm", "4B": "Ab", "5A": "Cm", "5B": "Eb", "6A": "Gm", "6B": "Bb", "7A": "Dm", "7B": "F", "8A": "Am", "8B": "C", "9A": "Em", "9B": "G", "10A": "Bm", "10B": "D", "11A": "F#m", "11B": "A", "12A": "C#m", "12B": "E" };
  function camelotDistance(a, b) {
    const pa = /^(\d+)([AB])$/i.exec(String(a || "")), pb = /^(\d+)([AB])$/i.exec(String(b || ""));
    if (!pa || !pb) return 99;
    const na = Number(pa[1]), nb = Number(pb[1]), same = pa[2].toUpperCase() === pb[2].toUpperCase(), diff = Math.min((na - nb + 12) % 12, (nb - na + 12) % 12);
    return diff === 0 && same ? 0 : (diff === 0 && !same) || (diff === 1 && same) ? 1 : diff + (same ? 1 : 2);
  }

  const makeTrack = (d) => ({
    source: "synth", formatLabel: "OPUS 160K", codecDetail: "32-bit Float Synth PCM",
    durationSec: 214, year: 2026, rtl: false, camelot: "8A", coverStyle: 0, sponsorSegments: [],
    ...d,
    lyrics: d.lyrics.map(([t, text, rom = ""]) => ({ t, text, rom })),
  });

  const SHOWCASE_TRACKS = [
    makeTrack({
      id: "showcase-starlight", lang: "en", title: "Starlight Drift", artist: "Orchid Lane", album: "Nocturne Sessions", year: 2026,
      durationSec: 214, coverStyle: 0, scriptLabel: "English · TTML sweep", lyricsSource: "LRCLIB · Sitara Sync",
      bpm: 118, camelot: "8A", wave: "triangle", arp: [0, 2, 4, 6, 5, 4, 2, 7],
      palette: ["#243B6B", "#F5B841", "#121629"], mesh: ["#1D2D58", "#7B531B", "#3A1B38", "#0E111D"], glow: "rgba(245, 184, 65, 0.36)",
      sponsorSegments: [{ start: 0, end: 11, category: "intro", label: "Intro" }, { start: 196, end: 214, category: "outro", label: "Outro" }],
      scale: [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
      chords: [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63], [196, 246.94, 293.66, 392], [164.81, 246.94, 293.66, 329.63]],
      lyrics: [
        [0, "Under a sky of obsidian glass and quiet gold"],
        [12, "Every little star remembers how the chorus rose"],
        [26, "Spinning on an orbit built to carry every tone"],
        [42, "Nothing in the signal fades when midnight settles low"],
        [58, "Hold the tempo steady while the city drifts to sleep"],
        [76, "Warm acoustic embers glowing underneath the beat"],
        [94, "Every screen illuminates the rhythm in your hands"],
        [114, "Starlight keeps the melody alive across the night"],
      ],
    }),
    makeTrack({
      id: "showcase-meghla", lang: "bn", title: "মেঘলা আকাশ", artist: "Srabon Collective", album: "Monsoon Letters", year: 2025,
      durationSec: 247, coverStyle: 1, scriptLabel: "বাংলা · Offline transliteration sweep", lyricsSource: "LRCLIB · Bangla Sync",
      bpm: 96, camelot: "8B", wave: "sine", arp: [0, 1, 3, 4, 5, 4, 3, 2],
      palette: ["#146E6A", "#5EEAD4", "#0B2430"], mesh: ["#0E5C58", "#1F8A82", "#163554", "#091520"], glow: "rgba(45, 212, 191, 0.36)",
      scale: [261.63, 293.66, 329.63, 392, 440, 523.25, 587.33, 659.25],
      chords: [[196, 261.63, 329.63, 392], [174.61, 220, 293.66, 349.23], [164.81, 246.94, 329.63, 392], [146.83, 220, 261.63, 329.63]],
      lyrics: [
        [0, "মেঘলা আকাশে জমে থাকা সুর", "Meghla akashe jome thaka shur"],
        [16, "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", "Brishti photay baje ochena nupur"],
        [34, "জানালার পাশে নীরব সন্ধ্যাতারা", "Janalar pashe nirob shondhyatara"],
        [52, "ধীরে ধীরে ভেসে যায় গানের ধারা", "Dhire dhire bheshe jay ganer dhara"],
        [72, "আলোর রেখায় আঁকা মৃদু কম্পন", "Alor rekhay anka mridu kompon"],
        [94, "রাতের বুকে জাগে চেনা গুঞ্জন", "Rater buke jage chena gunjon"],
        [118, "তারার কক্ষপথে বাজে মনসুন গান", "Tarar kokkhopothe baje monsoon gaan"],
      ],
    }),
    makeTrack({
      id: "showcase-shaam", lang: "ur", rtl: true, title: "شامِ ستارہ", artist: "Noor Ensemble", album: "Indigo Ink", year: 2025,
      durationSec: 198, coverStyle: 2, scriptLabel: "اردو RTL · Offline transliteration", lyricsSource: "LRCLIB · Urdu RTL",
      bpm: 104, camelot: "9A", wave: "triangle", arp: [0, 2, 3, 4, 6, 5, 4, 2],
      palette: ["#5B3FA8", "#C4B5FD", "#1F1240"], mesh: ["#432C85", "#7B3A6B", "#26164D", "#100A24"], glow: "rgba(157, 130, 245, 0.36)",
      scale: [220, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440],
      chords: [[220, 277.18, 329.63, 415.3], [174.61, 220, 277.18, 349.23], [196, 233.08, 293.66, 349.23], [164.81, 220, 277.18, 329.63]],
      lyrics: [
        [0, "شام کے سائے میں چمکا ایک ستارہ", "Shaam ke saaye mein chamka ek sitara"],
        [14, "خاموش رات میں گونجا ساز تمہارا", "Khamosh raat mein goonja saaz tumhara"],
        [30, "ہلکی سی روشنی دل کے قریب آئی", "Halki si roshni dil ke qareeb aayi"],
        [48, "ہر ایک دھن نے نئی داستان سنائی", "Har ek dhun ne nayi dastaan sunayi"],
        [66, "تاروں کے مدار میں بہتی ہے صدا", "Taaron ke madaar mein behti hai sadaa"],
        [86, "رات کی گود میں جاگی میٹھی نوا", "Raat ki god mein jaagi meethi nawaa"],
        [108, "ستارہ روشن رہے صبح ہونے تک", "Sitara roshan rahe subah hone tak"],
      ],
    }),
    makeTrack({
      id: "showcase-hoshizora", lang: "ja", title: "星空オービタル", artist: "Aoi Haru", album: "Harbour Lights", year: 2026,
      durationSec: 312, coverStyle: 3, scriptLabel: "日本語 · Offline Romaji karaoke sweep", lyricsSource: "KuGou · Japanese",
      bpm: 124, camelot: "10B", wave: "sine", arp: [0, 3, 5, 7, 6, 4, 3, 5],
      palette: ["#1E5AA8", "#93C5FD", "#0D2044"], mesh: ["#18498E", "#1F7EA8", "#162A5E", "#0A1328"], glow: "rgba(88, 166, 255, 0.36)",
      sponsorSegments: [{ start: 142, end: 160, category: "sponsor", label: "Intermission" }],
      scale: [293.66, 329.63, 369.99, 440, 493.88, 587.33, 659.25, 739.99],
      chords: [[246.94, 293.66, 369.99, 440], [196, 246.94, 293.66, 369.99], [220, 277.18, 329.63, 440], [185, 220, 293.66, 369.99]],
      lyrics: [
        [0, "星空の軌道をなぞる静かなビート", "Hoshizora no kidou o nazoru shizuka na biito"],
        [18, "港の灯りがリズムに揺れている", "Minato no akari ga rizumu ni yurete iru"],
        [36, "夜風をすり抜けて響く透明な声", "Yokaze o surinukete hibiku toumei na koe"],
        [56, "光る言葉たちが今重なり合う", "Hikaru kotobatachi ga ima kasanariau"],
        [78, "途切れないメロディが街を包む", "Togirenai merodi ga machi o tsutsumu"],
        [102, "指先ひとつで音色がほどける", "Yubisaki hitotsu de neiro ga hodokeru"],
        [128, "朝焼けまで続く僕らのオービット", "Asayake made tsuzuku bokura no oobitto"],
      ],
    }),
    makeTrack({
      id: "showcase-velvet", lang: "en", title: "Velvet Horizon", artist: "Lumen Drift", album: "Afterglow Atlas", year: 2025,
      durationSec: 236, coverStyle: 4, scriptLabel: "English · Studio TTML", lyricsSource: "LRCLIB · Sitara Sync",
      bpm: 112, camelot: "7A", wave: "triangle", arp: [0, 2, 3, 5, 7, 5, 3, 1],
      palette: ["#8A2B5F", "#FF85B3", "#1A0D1C"], mesh: ["#6C214A", "#A84266", "#2E173B", "#100814"], glow: "rgba(255, 133, 179, 0.34)",
      scale: [220, 246.94, 293.66, 329.63, 392, 440, 493.88, 587.33],
      chords: [[220, 261.63, 329.63, 392], [196, 246.94, 293.66, 349.23], [174.61, 220, 261.63, 329.63], [164.81, 207.65, 246.94, 329.63]],
      lyrics: [
        [0, "Neon reflections trace the avenue in rose"],
        [14, "Basslines hum low beneath the evening glass"],
        [30, "Every quiet frequency lingers after dark"],
        [48, "Wait for the downbeat to pull the room alive"],
        [68, "Silhouettes shimmer across the midnight floor"],
      ],
    }),
    makeTrack({
      id: "showcase-paperboats", lang: "en", title: "Paper Boats", artist: "Ondine Vale", album: "Saltwater Letters", year: 2024,
      durationSec: 268, coverStyle: 5, scriptLabel: "English · Acoustic LRC", lyricsSource: "LRCLIB · Sitara Sync",
      bpm: 92, camelot: "6B", wave: "sine", arp: [0, 1, 2, 4, 5, 4, 2, 0],
      palette: ["#C85A32", "#FFD089", "#24130D"], mesh: ["#8C3B1E", "#C46D29", "#3B1E24", "#140B0A"], glow: "rgba(255, 208, 137, 0.34)",
      sponsorSegments: [{ start: 0, end: 9, category: "intro", label: "Intro" }],
      scale: [196, 220, 261.63, 293.66, 329.63, 392, 440, 523.25],
      chords: [[196, 246.94, 293.66, 392], [174.61, 220, 261.63, 349.23], [164.81, 196, 246.94, 329.63], [146.83, 196, 220, 293.66]],
      lyrics: [
        [0, "Fold a quiet letter before the tide rolls out"],
        [16, "Paper boats drift past the amber harbor light"],
        [34, "Strings hum softly where the cedar pier begins"],
        [52, "Every distant echo carries morning back to shore"],
      ],
    }),
    makeTrack({
      id: "showcase-safar", lang: "hi", title: "सपनों का सफ़र", artist: "Aarav & Mira", album: "Saffron Dusk", year: 2026,
      durationSec: 204, coverStyle: 6, scriptLabel: "हिन्दी · Offline Devanagari", lyricsSource: "LRCLIB · Hindi Sync",
      bpm: 108, camelot: "11B", wave: "triangle", arp: [0, 2, 4, 5, 6, 4, 2, 1],
      palette: ["#B55A14", "#FFC46B", "#1F140A"], mesh: ["#7A3B0D", "#AD631D", "#361C12", "#120B07"], glow: "rgba(255, 196, 107, 0.36)",
      scale: [246.94, 277.18, 329.63, 369.99, 415.3, 493.88, 554.37, 659.25],
      chords: [[246.94, 293.66, 369.99, 440], [220, 277.18, 329.63, 415.3], [196, 246.94, 293.66, 369.99], [185, 220, 277.18, 329.63]],
      lyrics: [
        [0, "रात के आँचल में जागा एक सितारा", "Raat ke aanchal mein jaaga ek sitara"],
        [15, "धीमे सुरों में बहे संगीत का किनारा", "Dheeme suron mein bahe sangeet ka kinaara"],
        [32, "हर धुन सुनाए नई रोशनी की कहानी", "Har dhun sunaaye nayi roshni ki kahaani"],
        [50, "चाँदनी रात में गूँजे मीठी रवानी", "Chaandni raat mein goonje meethi rawaani"],
      ],
    }),
    makeTrack({
      id: "showcase-transit", lang: "en", title: "Midnight Transit", artist: "Northbound Static", album: "Signal / Noise", year: 2025,
      durationSec: 285, coverStyle: 7, scriptLabel: "English · Electronic LRC", lyricsSource: "LRCLIB · Sitara Sync",
      bpm: 126, camelot: "9B", wave: "sawtooth", arp: [0, 4, 2, 5, 7, 4, 6, 3],
      palette: ["#2A6F4E", "#6CD460", "#0C1E17"], mesh: ["#1B4D36", "#358A52", "#183329", "#08120E"], glow: "rgba(108, 212, 96, 0.34)",
      sponsorSegments: [{ start: 262, end: 285, category: "outro", label: "Credits" }],
      scale: [220, 261.63, 329.63, 392, 440, 523.25, 659.25, 783.99],
      chords: [[220, 261.63, 329.63, 440], [196, 246.94, 293.66, 392], [174.61, 220, 261.63, 349.23], [164.81, 196, 246.94, 329.63]],
      lyrics: [
        [0, "Subway lanterns blur past silver window frames"],
        [16, "Pulse locked tightly to the midnight metro rails"],
        [34, "Static clears away inside the stereo field"],
        [52, "Every signal glowing green down the open line"],
      ],
    }),
  ];

  const cloneShowcaseTracks = () => SHOWCASE_TRACKS.map((t) => ({ ...t, palette: [...t.palette], mesh: [...t.mesh], sponsorSegments: (t.sponsorSegments || []).map((s) => ({ ...s })), lyrics: t.lyrics.map((l) => ({ ...l })) }));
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

  /* Canonical Starlight Gold Sitara star mark (#FFF8DF -> #F5B841 -> #B86B0A) */
  function drawSitaraMark(ctx, cx, cy, size, alpha = 0.96, orbitAngle = 0) {
    ctx.save(); ctx.translate(cx, cy); ctx.scale(size / 108, size / 108);
    ctx.save(); ctx.rotate((-22 * Math.PI) / 180 + orbitAngle); ctx.strokeStyle = `rgba(245, 184, 65, ${(alpha * 0.45).toFixed(3)})`; ctx.lineWidth = 2.0; ctx.beginPath(); ctx.ellipse(0, 0, 42, 13.5, 0, 0, Math.PI * 2); ctx.stroke(); ctx.restore();
    ctx.translate(-54, -54);
    const g = ctx.createLinearGradient(22, 22, 86, 86);
    g.addColorStop(0, `rgba(255, 248, 223, ${alpha.toFixed(3)})`);
    g.addColorStop(0.55, `rgba(245, 184, 65, ${alpha.toFixed(3)})`);
    g.addColorStop(1, `rgba(184, 107, 10, ${alpha.toFixed(3)})`);
    const ray = (m, pts) => { ctx.fillStyle = g; ctx.beginPath(); ctx.moveTo(m[0], m[1]); for (const [x1, y1, x2, y2] of pts) ctx.quadraticCurveTo(x1, y1, x2, y2); ctx.fill(); };
    ray([54, 22], [[55, 38.74, 64.72, 46.76], [51.65, 53.33, 37.67, 57.69], [31.13, 54.54, 22, 54], [52.2, 52.2, 54, 22]]);
    ray([70.33, 50.31], [[76.87, 53.46, 86, 54], [55.8, 55.8, 54, 86], [53, 69.26, 43.28, 61.24], [57.25, 56.89, 70.33, 50.31]]);
    ctx.restore();
  }

  function coverStyleIndex(palette, styleOrSeed) {
    if (typeof styleOrSeed === "number" && Number.isFinite(styleOrSeed)) return ((styleOrSeed | 0) % 8 + 8) % 8;
    const raw = String(styleOrSeed || (palette || []).join(","));
    let h = 2166136261;
    for (let i = 0; i < raw.length; i += 1) h = Math.imul(h ^ raw.charCodeAt(i), 16777619);
    return (h >>> 0) % 8;
  }

  /* 8 Distinct Art-Directed Editorial Cover Styles (eliminating repetitive star-in-circle clones) */
  function drawProceduralCover(ctx, x, y, s, palette, energy = 0, orbitAngle = 0, styleOrSeed = null) {
    const [c1, c2, c3] = palette?.length >= 3 ? palette : ["#243B6B", "#F5B841", "#121629"];
    const style = coverStyleIndex(palette, styleOrSeed), pulse = energy * 0.04;
    ctx.save(); ctx.translate(x, y); ctx.beginPath(); ctx.rect(0, 0, s, s); ctx.clip();
    const bg = ctx.createLinearGradient(0, 0, s, s); bg.addColorStop(0, c3); bg.addColorStop(0.55, c1); bg.addColorStop(1, "#090A0D");
    ctx.fillStyle = bg; ctx.fillRect(0, 0, s, s);

    if (style === 0) {
      // Celestial Orbit: luminous solar mist + tilted elliptical orbit + sculpted Sitara flare
      const glow = ctx.createRadialGradient(s * 0.68, s * 0.30, 0, s * 0.68, s * 0.30, s * 0.62);
      glow.addColorStop(0, c2); glow.addColorStop(1, "rgba(0,0,0,0)");
      ctx.globalAlpha = 0.36 + energy * 0.14; ctx.fillStyle = glow; ctx.fillRect(0, 0, s, s);
      ctx.globalAlpha = 1; drawSitaraMark(ctx, s * 0.5, s * 0.52, s * 0.34, 0.94, orbitAngle);
    } else if (style === 1) {
      // Vinyl Sleeve: matte offset disc + micro-grooves + warm foil center label
      const cx = s * 0.66, cy = s * 0.5, r = s * (0.38 + pulse * 0.3);
      ctx.fillStyle = "rgba(255,255,255,0.06)"; ctx.fillRect(s * 0.08, s * 0.08, s * 0.52, s * 0.84);
      ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fillStyle = "#0B0C10"; ctx.fill();
      for (let k = 0.48; k <= 0.92; k += 0.11) { ctx.beginPath(); ctx.arc(cx, cy, r * k, 0, Math.PI * 2); ctx.strokeStyle = "rgba(255,255,255,0.10)"; ctx.lineWidth = Math.max(1, s * 0.004); ctx.stroke(); }
      ctx.beginPath(); ctx.arc(cx, cy, r * 0.34, 0, Math.PI * 2); ctx.fillStyle = c2; ctx.fill();
      ctx.beginPath(); ctx.arc(cx, cy, r * 0.08, 0, Math.PI * 2); ctx.fillStyle = "#090A0D"; ctx.fill();
      ctx.fillStyle = "rgba(255,255,255,0.78)"; ctx.fillRect(s * 0.14, s * 0.16, s * 0.24, Math.max(2, s * 0.015));
    } else if (style === 2) {
      // Bauhaus Split: diagonal ink block + large geometric sun disc + razor rule
      ctx.fillStyle = c2; ctx.beginPath(); ctx.arc(s * 0.34, s * 0.36, s * (0.28 + pulse * 0.3), 0, Math.PI * 2); ctx.fill();
      ctx.fillStyle = "#090A0D"; ctx.beginPath(); ctx.moveTo(0, s * 0.66); ctx.lineTo(s, s * 0.38); ctx.lineTo(s, s); ctx.lineTo(0, s); ctx.closePath(); ctx.fill();
      ctx.strokeStyle = "rgba(255,255,255,0.34)"; ctx.lineWidth = Math.max(1.5, s * 0.009); ctx.beginPath(); ctx.moveTo(s * 0.08, s * 0.63); ctx.lineTo(s * 0.92, s * 0.40); ctx.stroke();
      ctx.fillStyle = "rgba(255,255,255,0.18)"; ctx.fillRect(s * 0.68, s * 0.66, s * 0.18, s * 0.18);
    } else if (style === 3) {
      // Topographic Wave: layered harmonic ribbons across horizon
      for (let row = 0; row < 6; row += 1) {
        const y0 = s * (0.28 + row * 0.11);
        ctx.beginPath(); ctx.moveTo(0, y0);
        for (let t = 0; t <= 12; t += 1) {
          const px = (t / 12) * s, py = y0 + Math.sin(t * 0.65 + row * 0.9 + orbitAngle * 2) * s * (0.055 + pulse * 0.4);
          ctx.lineTo(px, py);
        }
        ctx.lineTo(s, s); ctx.lineTo(0, s); ctx.closePath();
        ctx.fillStyle = row % 2 === 0 ? c2 : c1; ctx.globalAlpha = 0.16 + row * 0.08; ctx.fill();
      }
      ctx.globalAlpha = 1;
    } else if (style === 4) {
      // Prism Refraction: intersecting frosted glass blades + specular rim
      for (let i = 0; i < 4; i += 1) {
        ctx.save(); ctx.translate(s * (0.26 + i * 0.16), s * 0.5); ctx.rotate((-24 + i * 11) * Math.PI / 180 + orbitAngle * 0.4);
        const lg = ctx.createLinearGradient(-s * 0.14, -s * 0.45, s * 0.14, s * 0.45);
        lg.addColorStop(0, "rgba(255,255,255,0.34)"); lg.addColorStop(0.5, c2); lg.addColorStop(1, "rgba(255,255,255,0.04)");
        ctx.globalAlpha = 0.36 + (i % 2) * 0.16; ctx.fillStyle = lg;
        ctx.fillRect(-s * 0.12, -s * 0.44, s * 0.24, s * 0.88);
        ctx.strokeStyle = "rgba(255,255,255,0.38)"; ctx.lineWidth = Math.max(1, s * 0.006); ctx.strokeRect(-s * 0.12, -s * 0.44, s * 0.24, s * 0.88);
        ctx.restore();
      }
    } else if (style === 5) {
      // Nocturne Horizon: atmospheric sun-moon orb + rippled horizon mirror
      const hg = ctx.createRadialGradient(s * 0.5, s * 0.56, 0, s * 0.5, s * 0.56, s * 0.42);
      hg.addColorStop(0, "#FFF4D6"); hg.addColorStop(0.32, c2); hg.addColorStop(1, "rgba(0,0,0,0)");
      ctx.globalAlpha = 0.86; ctx.fillStyle = hg; ctx.beginPath(); ctx.arc(s * 0.5, s * 0.56, s * 0.30, Math.PI, 0); ctx.fill();
      ctx.globalAlpha = 0.92; ctx.fillStyle = "#090A0D"; ctx.fillRect(0, s * 0.56, s, s * 0.44);
      for (let i = 0; i < 6; i += 1) {
        const ry = s * (0.60 + i * 0.055), rw = s * (0.58 - i * 0.08);
        ctx.fillStyle = c2; ctx.globalAlpha = 0.52 - i * 0.07; ctx.fillRect((s - rw) * 0.5, ry, rw, Math.max(1.5, s * 0.014));
      }
    } else if (style === 6) {
      // Swiss Archival: clean grid hairline + high-contrast quadrant + architectural accent dot
      ctx.strokeStyle = "rgba(255,255,255,0.20)"; ctx.lineWidth = Math.max(1, s * 0.005);
      ctx.strokeRect(s * 0.1, s * 0.1, s * 0.8, s * 0.8);
      ctx.beginPath(); ctx.moveTo(s * 0.1, s * 0.42); ctx.lineTo(s * 0.9, s * 0.42); ctx.moveTo(s * 0.52, s * 0.1); ctx.lineTo(s * 0.52, s * 0.9); ctx.stroke();
      ctx.fillStyle = c2; ctx.fillRect(s * 0.14, s * 0.46, s * 0.34, s * 0.38);
      ctx.beginPath(); ctx.arc(s * 0.72, s * 0.26, s * 0.10, 0, Math.PI * 2); ctx.fillStyle = "rgba(255,255,255,0.88)"; ctx.fill();
    } else {
      // Kinetic Rings: off-center acoustic ripples + floating satellite
      const ox = s * 0.44, oy = s * 0.54;
      for (let i = 1; i <= 5; i += 1) {
        ctx.beginPath(); ctx.arc(ox, oy, s * (0.08 + i * 0.08 + pulse * 0.2), 0, Math.PI * 2);
        ctx.strokeStyle = i === 3 ? c2 : "rgba(255,255,255,0.22)"; ctx.lineWidth = Math.max(1.5, s * (i === 3 ? 0.016 : 0.007)); ctx.stroke();
      }
      ctx.beginPath(); ctx.arc(s * 0.74, s * 0.28, s * 0.065, 0, Math.PI * 2); ctx.fillStyle = c2; ctx.fill();
    }
    ctx.globalAlpha = 1;
    const sheen = ctx.createLinearGradient(0, 0, 0, s); sheen.addColorStop(0, "rgba(255,255,255,0.12)"); sheen.addColorStop(0.35, "rgba(255,255,255,0)"); sheen.addColorStop(1, "rgba(0,0,0,0.22)");
    ctx.fillStyle = sheen; ctx.fillRect(0, 0, s, s);
    ctx.restore();
  }

  function buildStarCoverSvgDataUrl(palette, styleOrSeed = null) {
    const [c1, c2, c3] = palette?.length >= 3 ? palette : ["#243B6B", "#F5B841", "#121629"];
    const style = coverStyleIndex(palette, styleOrSeed);
    let art = "";
    if (style === 0) art = `<circle cx="72" cy="34" r="38" fill="${c2}" fill-opacity="0.28"/><ellipse cx="54" cy="54" rx="34" ry="11" transform="rotate(-22 54 54)" fill="none" stroke="${c2}" stroke-opacity="0.65" stroke-width="1.6"/><path d="M54,32 Q55,44 61,49 Q52,54 42,57 Q37,54 32,54 Q52,52 54,32 Z" fill="#FFF8DF"/><path d="M65,51 Q70,54 76,54 Q56,56 54,76 Q53,64 47,59 Q56,55 65,51 Z" fill="#F5B841"/>`;
    else if (style === 1) art = `<rect x="10" y="10" width="54" height="88" rx="4" fill="#fff" fill-opacity="0.08"/><circle cx="72" cy="54" r="36" fill="#0B0C10"/><circle cx="72" cy="54" r="28" fill="none" stroke="#fff" stroke-opacity="0.14" stroke-width="1"/><circle cx="72" cy="54" r="13" fill="${c2}"/><circle cx="72" cy="54" r="3.2" fill="#090A0D"/>`;
    else if (style === 2) art = `<circle cx="38" cy="38" r="28" fill="${c2}"/><polygon points="0,72 108,40 108,108 0,108" fill="#090A0D"/><line x1="8" y1="69" x2="100" y2="42" stroke="#fff" stroke-opacity="0.38" stroke-width="1.6"/>`;
    else if (style === 3) art = `<path d="M0,40 Q27,28 54,42 T108,36 L108,108 L0,108 Z" fill="${c2}" fill-opacity="0.28"/><path d="M0,62 Q27,50 54,64 T108,58 L108,108 L0,108 Z" fill="${c1}" fill-opacity="0.55"/><path d="M0,82 Q27,72 54,84 T108,78 L108,108 L0,108 Z" fill="#090A0D" fill-opacity="0.65"/>`;
    else if (style === 4) art = `<g opacity="0.55" transform="rotate(-18 54 54)"><rect x="20" y="6" width="24" height="96" fill="#fff" fill-opacity="0.22" stroke="#fff" stroke-opacity="0.35"/><rect x="48" y="6" width="24" height="96" fill="${c2}" fill-opacity="0.45" stroke="#fff" stroke-opacity="0.35"/></g>`;
    else if (style === 5) art = `<path d="M22,60 A32,32 0 0,1 86,60 Z" fill="${c2}"/><rect x="0" y="60" width="108" height="48" fill="#090A0D" fill-opacity="0.88"/><rect x="24" y="68" width="60" height="3" rx="1.5" fill="${c2}" fill-opacity="0.6"/><rect x="34" y="76" width="40" height="2.5" rx="1.2" fill="${c2}" fill-opacity="0.4"/>`;
    else if (style === 6) art = `<rect x="12" y="12" width="84" height="84" fill="none" stroke="#fff" stroke-opacity="0.24" stroke-width="1.2"/><line x1="12" y1="46" x2="96" y2="46" stroke="#fff" stroke-opacity="0.24"/><line x1="56" y1="12" x2="56" y2="96" stroke="#fff" stroke-opacity="0.24"/><rect x="16" y="50" width="36" height="42" fill="${c2}"/><circle cx="78" cy="29" r="10" fill="#fff" fill-opacity="0.86"/>`;
    else art = `<circle cx="46" cy="58" r="14" fill="none" stroke="#fff" stroke-opacity="0.28" stroke-width="1.4"/><circle cx="46" cy="58" r="25" fill="none" stroke="${c2}" stroke-width="2.2"/><circle cx="46" cy="58" r="36" fill="none" stroke="#fff" stroke-opacity="0.18" stroke-width="1.2"/><circle cx="80" cy="28" r="7" fill="${c2}"/>`;
    return `url("data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${c3}"/><stop offset="55%" stop-color="${c1}"/><stop offset="100%" stop-color="#090A0D"/></linearGradient></defs><rect width="108" height="108" fill="url(#g)"/>${art}</svg>`)}")`;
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
      const wf = Math.max(0, Math.min(100, ((lineFrac - w.ws) / (w.we - w.ws)) * 100));
      const isSung = wf >= 99.9, isSweeping = wf > 0.1 && wf < 99.9;
      w.el.classList.toggle("is-sung", isSung);
      w.el.classList.toggle("is-sweeping", isSweeping);
      if (isSweeping) {
        w.el.style.setProperty("--wf-a", `${(wf * 1.48 - 48).toFixed(1)}%`);
        w.el.style.setProperty("--wf-b", `${(wf * 1.48).toFixed(1)}%`);
      }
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
    PALETTES, EQ_FREQS, EQ_LABELS, EQ_PRESETS, AUTOEQ_PROFILES, SHOWCASE_TRACKS, cloneShowcaseTracks, CAMELOT_WHEEL, camelotDistance,
    rgbToOklch: (r, g, b) => window.SitaraCore?.rgbToOklch(r, g, b), oklchToRgb: (l, c, h) => window.SitaraCore?.oklchToRgb(l, c, h),
    extractOklchPalette: (rgba, w, h) => window.SitaraCore?.extractOklchPalette(rgba, w, h),
    isRtlText, hasNonLatinScript, transliterateText, isReducedMotion, $, $$, el, setText, setHidden, toggleCls,
    bindEv, bindClick, bindClicks, bindChange, bindChanges, bindRange, bindRanges, bindRadioGroup, renderSeg, fillSelect, buildEqBands, renderSignalList, formatTime,
    createEqFilters, createLimiter, createDspCore, triggerSynthStep, drawSitaraMark, drawProceduralCover, buildStarCoverSvgDataUrl, applyTrackAtmosphere,
    buildKaraokeSpans, updateKaraokeSweep, clearKaraokeSweep, syncKaraokeSlot, buildLyricRows, stepLyricSlots,
  };
})();
