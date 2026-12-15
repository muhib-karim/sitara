/* Sitara Web Studio v3.0 APEX Runtime
 * WebGL2 Shader, Rust/WASM Core, Dual-Deck Equal-Power AutoMix, 5-Node Photon Signal Path
 * with 1-Tap Pure Bypass, Spatial Soundstage, Analog Warmth, 4-Style Lyrics Poster PNG Studio,
 * Zero-Cloud Taste DNA Replay, and 10-Foot Living Cinema Mode.
 */
(() => {
  "use strict";

  const S = window.SitaraShared;
  const { $, $$, el, setText, setHidden, toggleCls, bindClicks, bindChanges, bindRanges, bindRadioGroup, formatTime, isReducedMotion, PALETTES, EQ_LABELS, EQ_PRESETS, isRtlText, transliterateText } = S;
  const core = window.SitaraCore || null;
  if (core && typeof core.initWasm === "function") core.initWasm().catch(() => {});
  if ("serviceWorker" in navigator) window.addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));

  /* ---- 1. Localization Table (English & Bangla) ---- */
  const I18N_PAIRS = [
    ["navStage", "Now Playing", "এখন চলছে"], ["navStageShort", "Playing", "চলছে"],
    ["navLibrary", "Library", "লাইব্রেরি"], ["navEq", "Equalizer", "ইকুয়ালাইজার"], ["navEqShort", "EQ", "ইকিউ"],
    ["navConnect", "Connect & Settings", "কানেক্ট ও সেটিংস"], ["navSettingsShort", "Settings", "সেটিংস"],
    ["playlistsTitle", "Playlists", "প্লেলিস্ট"], ["addFiles", "Add audio or LRC", "অডিও বা LRC যোগ করুন"],
    ["cinemaBtn", "Cinema", "সিনেমা"], ["cinemaBtnFull", "Cinema Mode (C)", "সিনেমা মোড (C)"], ["drawerBtn", "Lyrics", "লিরিকস"],
    ["ambientVisLabel", "Ambient visualizer", "ভিজ্যুয়ালাইজার"], ["visOff", "Off", "বন্ধ"], ["visOrbital", "Orbital", "কক্ষপথ"], ["visBars", "Spectrum", "স্পেকট্রাম"],
    ["speedLabel", "Speed", "গতি"], ["sleepLabel", "Sleep timer", "স্লিপ টাইমার"], ["addToPlaylist", "Add to active playlist", "প্লেলিস্টে যোগ করুন"],
    ["quickQueueHeading", "Tracks ready to play", "চালানোর জন্য প্রস্তুত গান"], ["importLocalShort", "Drop or pick local audio", "ফাইল বেছে নিন বা ছাড়ুন"],
    ["dropTitle", "Drop MP3, FLAC, OGG, WAV, M4A, Opus, or LRC files here", "MP3, FLAC, OGG, WAV, M4A, Opus বা LRC ফাইল এখানে ছাড়ুন"],
    ["dropSub", "Audio plays locally through Web Audio DSP with in-browser ID3 tag and cover extraction. Nothing is uploaded.", "সব অডিও ব্রাউজারের Web Audio DSP দিয়ে চলে। কোনো ফাইল সার্ভারে আপলোড হয় না।"],
    ["chooseFiles", "Choose local files", "লোকাল ফাইল বেছে নিন"], ["libAll", "All tracks", "সব গান"], ["libLiked", "Liked", "পছন্দের গান"],
    ["libLocal", "Local files", "লোকাল ফাইল"], ["libPlaylists", "Playlists", "প্লেলিস্ট"], ["newPlaylist", "New playlist", "নতুন প্লেলিস্ট"],
    ["eqEnable", "10-band EQ", "১০-ব্যান্ড ইকুয়ালাইজার"], ["eqLimiter", "Peak limiter", "পিক লিমিটার"], ["preampLabel", "Preamp", "প্রিঅ্যাম্প"], ["resetBtn", "Reset flat", "ফ্ল্যাট রিসেট"],
    ["connectHeading", "Sitara Connect LAN Remote", "Sitara Connect ল্যান রিমোট"],
    ["connectDesc", "Control a running Sitara Android or Desktop SitaraConnectServer on your local Wi-Fi network with its six-digit pairing PIN.", "একই ওয়াই-ফাই নেটওয়ার্কে থাকা Sitara Android বা Desktop প্লেয়ার ছয় সংখ্যার পিন দিয়ে নিয়ন্ত্রণ করুন।"],
    ["connectUrlLabel", "Host address", "হোস্ট ঠিকানা"], ["connectPinLabel", "Six-digit PIN", "ছয় সংখ্যার পিন"],
    ["connectBtn", "Pair and connect", "পেয়ার ও সংযুক্ত করুন"], ["disconnectBtn", "Disconnect", "বিচ্ছিন্ন করুন"], ["connectIdle", "Local Web Audio engine active.", "লোকাল Web Audio ইঞ্জিন সক্রিয়।"],
    ["backupHeading", "Sitara Library Backup (JSON)", "Sitara লাইব্রেরি ব্যাকআপ (JSON)"],
    ["backupDesc", "Export and restore likes, playlists, play history, and settings using Sitara's schema version 2 JSON format.", "Sitara স্কিমা সংস্করণ ২ JSON ফাইলে পছন্দের গান, প্লেলিস্ট এবং সেটিংস এক্সপোর্ট ও রিস্টোর করুন।"],
    ["exportBackup", "Export backup JSON", "ব্যাকআপ এক্সপোর্ট করুন"], ["importBackup", "Restore backup JSON", "ব্যাকআপ রিস্টোর করুন"],
    ["appearHeading", "Appearance and Language", "চেহারা ও ভাষা"],
    ["appearDesc", "Pick any of Sitara's seven calibrated palettes, enable pure AMOLED black, or switch interface language between English and Bangla.", "Sitara-এর সাতটি প্যালেট, খাঁটি কালো AMOLED বা ইংরেজি ও বাংলা ভাষা বেছে নিন।"],
    ["amoledLabel", "Pure Black AMOLED (suppress shader backdrop)", "খাঁটি কালো AMOLED"],
    ["tabLyrics", "Lyrics", "লিরিকস"], ["tabQueue", "Up Next", "পরবর্তী গান"], ["tabQuickEq", "EQ", "ইকিউ"],
    ["translitToggle", "Offline transliteration", "অফলাইন লিপ্যন্তর"], ["lrclibBtn", "Fetch LRCLIB", "LRCLIB থেকে আনুন"],
    ["timingLabel", "Timing", "টাইমিং"], ["shuffleRemaining", "Shuffle remaining", "বাকি গান এলোমেলো"], ["openFullEq", "Open 10-band faders", "১০-ব্যান্ড ফেডার খুলুন"],
  ];
  const I18N = { en: Object.fromEntries(I18N_PAIRS.map(([k, en]) => [k, en])), bn: Object.fromEntries(I18N_PAIRS.map(([k, , bn]) => [k, bn])) };
  const tStr = (key) => (I18N[state.lang] && I18N[state.lang][key]) || I18N.en[key] || key;

  /* ---- 2. ID3v2 Pure-JS Metadata & Cover Art Extractor ---- */
  function decodeId3Text(bytes, enc) {
    try {
      const utf16 = enc === 1 || enc === 2, bom = utf16 && bytes.length >= 2 && ((bytes[0] === 0xff && bytes[1] === 0xfe) || (bytes[0] === 0xfe && bytes[1] === 0xff));
      const label = utf16 ? (enc === 2 || (bom && bytes[0] === 0xfe) ? "utf-16be" : "utf-16le") : enc === 3 ? "utf-8" : "iso-8859-1";
      return new TextDecoder(label).decode(bom ? bytes.slice(2) : bytes).replace(/\0+$/, "").trim();
    } catch { return ""; }
  }

  function parseId3v2(buffer) {
    const view = new DataView(buffer), b = new Uint8Array(buffer), meta = { title: "", artist: "", album: "", coverUrl: null };
    if (b.length < 10 || b[0] !== 0x49 || b[1] !== 0x44 || b[2] !== 0x33) return meta;
    const syncsafe = (o) => ((b[o] & 0x7f) << 21) | ((b[o + 1] & 0x7f) << 14) | ((b[o + 2] & 0x7f) << 7) | (b[o + 3] & 0x7f);
    const ver = b[3], limit = Math.min(b.length, 10 + syncsafe(6)), tags = { TIT2: "title", TPE1: "artist", TALB: "album" };
    for (let off = 10; off + 10 < limit; ) {
      const id = String.fromCharCode(b[off], b[off + 1], b[off + 2], b[off + 3]);
      if (!/^[A-Z0-9]{4}$/.test(id)) break;
      const sz = ver === 4 ? syncsafe(off + 4) : view.getUint32(off + 4, false);
      if (sz <= 0 || off + 10 + sz > limit) break;
      const p = b.slice(off + 10, off + 10 + sz);
      if (tags[id]) meta[tags[id]] = decodeId3Text(p.slice(1), p[0]);
      else if (id === "APIC" && !meta.coverUrl && p.length > 16) {
        let i = 1, mime = "";
        while (i < p.length && p[i] !== 0) mime += String.fromCharCode(p[i++]);
        i += 2;
        if (p[0] === 1 || p[0] === 2) { while (i + 1 < p.length && (p[i] || p[i + 1])) i += 2; i += 2; }
        else { while (i < p.length && p[i] !== 0) i += 1; i += 1; }
        if (i < p.length) meta.coverUrl = URL.createObjectURL(new Blob([p.slice(i)], { type: mime || "image/jpeg" }));
      }
      off += 10 + sz;
    }
    return meta;
  }

  /* ---- 3. State, Persistence & Zero-Cloud Taste DNA ---- */
  const STORAGE_KEY = "sitara_web_studio_v3", DNA_KEY = "sitara_taste_dna_v3", initialTracks = S.cloneShowcaseTracks();
  const state = {
    lang: "en", palette: "sitara", amoled: false, view: "stage", visMode: "off", drawerTab: "lyrics",
    drawerOpen: window.innerWidth > 1120, tracks: initialTracks, queue: initialTracks.map((t) => t.id),
    currentIdx: 0, likedIds: new Set(["showcase-starlight"]),
    playlists: [{ id: "pl-midnight", name: "Midnight Orbit", trackIds: ["showcase-starlight", "showcase-hoshizora"] }, { id: "pl-monsoon", name: "Monsoon Evenings", trackIds: ["showcase-meghla", "showcase-shaam"] }],
    activePlaylistId: "pl-midnight", libFilter: "all", libQuery: "", history: [],
    isPlaying: false, positionSec: 15, shuffle: false, repeat: "off", speed: 1.0,
    volume: 0.8, muted: false, preMuteVolume: 0.8, pureBypass: false, spatialEnabled: false, warmthEnabled: false,
    automixSec: 6, eqEnabled: true, eqLimiter: true, eqBands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0], eqPreamp: 0, eqPresetId: "flat",
    lyricsOffsetMs: 0, showTranslit: true, sleepMode: "0", sleepEndAt: 0,
    connect: { active: false, url: "", pin: "", pollId: null },
  };

  const emptyDna = () => ({ isDemo: false, tracks: {}, buckets: { dawn: 0, day: 0, dusk: 0, midnight: 0 }, pureSeconds: 0, dspSeconds: 0, eqSamples: { bass: 0, mid: 0, treble: 0, count: 0 } });
  let tasteDna = {
    isDemo: true,
    tracks: Object.fromEntries(initialTracks.map((tr, i) => [tr.id, { title: tr.title, artist: tr.artist, lang: tr.lang, plays: [14, 11, 7, 9][i], seconds: [1480, 1120, 740, 940][i] }])),
    buckets: { dawn: 3, day: 8, dusk: 12, midnight: 18 }, pureSeconds: 1820, dspSeconds: 2460, eqSamples: { bass: 2.4, mid: 1.1, treble: 1.6, count: 12 },
  };

  const PERSIST_BOOLS = ["amoled", "eqEnabled", "eqLimiter", "pureBypass", "spatialEnabled", "warmthEnabled"];
  const PERSIST_NUMS = ["eqPreamp", "automixSec", "lyricsOffsetMs", "volume"];
  const saveTasteDna = () => { try { localStorage.setItem(DNA_KEY, JSON.stringify(tasteDna)); } catch { /* Ignore */ } };
  const hourBucket = (h) => (h >= 5 && h < 11 ? "dawn" : h >= 11 && h < 17 ? "day" : h >= 17 && h < 22 ? "dusk" : "midnight");
  const getDnaEntry = (tr, plays = 0) => (tasteDna.tracks[tr.id] ||= { title: tr.title, artist: tr.artist, lang: tr.lang || "en", plays, seconds: 0 });

  function loadPersistedState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem("sitara_web_studio_v2");
      if (raw) {
        const s = JSON.parse(raw);
        if (s.lang === "en" || s.lang === "bn") state.lang = s.lang;
        if (PALETTES.some((p) => p.id === s.palette)) state.palette = s.palette;
        if (Array.isArray(s.likedIds)) state.likedIds = new Set(s.likedIds);
        if (Array.isArray(s.playlists) && s.playlists.length) state.playlists = s.playlists;
        if (Array.isArray(s.eqBands) && s.eqBands.length === 10) state.eqBands = s.eqBands;
        PERSIST_BOOLS.forEach((k) => { if (typeof s[k] === "boolean") state[k] = s[k]; });
        PERSIST_NUMS.forEach((k) => { if (typeof s[k] === "number") state[k] = s[k]; });
      }
      const d = JSON.parse(localStorage.getItem(DNA_KEY) || "null");
      if (d && d.tracks && d.buckets) tasteDna = d;
    } catch { /* Ignore corrupt storage */ }
  }

  function savePersistedState() {
    try {
      const out = { lang: state.lang, palette: state.palette, likedIds: [...state.likedIds], playlists: state.playlists, eqBands: state.eqBands };
      [...PERSIST_BOOLS, ...PERSIST_NUMS].forEach((k) => { out[k] = state[k]; });
      localStorage.setItem(STORAGE_KEY, JSON.stringify(out));
    } catch { /* Ignore quota errors */ }
  }

  function recordDnaPlay(tr) {
    if (!tr) return;
    if (tasteDna.isDemo) tasteDna = emptyDna();
    const e = getDnaEntry(tr, 0);
    e.title = tr.title; e.artist = tr.artist; e.plays += 1;
    const b = hourBucket(new Date().getHours()); tasteDna.buckets[b] = (tasteDna.buckets[b] || 0) + 1;
    saveTasteDna();
  }

  let dnaAccumSec = 0;
  function recordDnaListenTick(tr, dt) {
    if (!tr || dt <= 0 || (dnaAccumSec += dt) < 2) return;
    const chunk = dnaAccumSec; dnaAccumSec = 0;
    if (tasteDna.isDemo) return;
    getDnaEntry(tr, 1).seconds += chunk;
    if (state.pureBypass) tasteDna.pureSeconds += chunk; else tasteDna.dspSeconds += chunk;
    const avg = (a, b, c) => (state.eqBands[a] + state.eqBands[b] + state.eqBands[c]) / 3;
    tasteDna.eqSamples.bass += avg(0, 1, 2); tasteDna.eqSamples.mid += avg(4, 5, 6); tasteDna.eqSamples.treble += avg(7, 8, 9); tasteDna.eqSamples.count += 1;
    saveTasteDna();
  }

  function computeTasteDnaReport() {
    const entries = Object.values(tasteDna.tracks || {}).sort((a, b) => b.plays - a.plays || b.seconds - a.seconds);
    const b = tasteDna.buckets || { dawn: 0, day: 0, dusk: 0, midnight: 0 }, topB = Object.keys(b).reduce((best, k) => (b[k] > b[best] ? k : best), "midnight");
    const chrono = { dawn: "Dawn Listener · Peak 05:00 to 10:00", day: "Daylight Listener · Peak 11:00 to 16:00", dusk: "Golden-Hour Listener · Peak 17:00 to 21:00", midnight: "Nocturnal Listener · Peak 22:00 to 02:00" };
    const pureSec = tasteDna.pureSeconds || 0, purePct = Math.round((pureSec / Math.max(1, pureSec + (tasteDna.dspSeconds || 0))) * 100);
    const langs = new Set(entries.map((e) => e.lang || "en")), eqs = tasteDna.eqSamples || {}, cnt = Math.max(1, eqs.count || 1);
    const avgBass = (eqs.bass || 0) / cnt, avgMid = (eqs.mid || 0) / cnt, avgTreb = (eqs.treble || 0) / cnt;
    const pct = (db) => Math.max(12, Math.min(96, Math.round(50 + db * 4.5))), cur = currentTrack();
    return {
      isDemo: Boolean(tasteDna.isDemo), chronotype: chrono[topB], buckets: b, purePct, scriptCount: Math.max(1, langs.size),
      totalPlays: entries.reduce((s, e) => s + (e.plays || 0), 0), totalMinutes: Math.max(1, Math.round(entries.reduce((s, e) => s + (e.seconds || 0), 0) / 60)),
      topTracks: entries.slice(0, 4), bassPct: pct(avgBass), midPct: pct(avgMid), treblePct: pct(avgTreb),
      eqBiasLabel: purePct >= 65 ? "Pure Bit-Clean Purist" : avgBass >= 2.2 ? "Warm Sub-Bass Focus" : avgMid >= 2 ? "Vocal Clarity Focus" : avgTreb >= 2 ? "Crisp Air & Detail" : "Balanced Studio",
      archetype: purePct >= 65 ? "Velvet Audiophile" : langs.size >= 3 ? "Orbital Polyglot" : avgBass >= 2.5 ? "Bassline Architect" : topB === "dawn" ? "Sunrise Horizon" : topB === "dusk" ? "Monsoon Dreamer" : "Midnight Alchemist",
      auraColors: (cur && cur.mesh) || ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"],
    };
  }
  loadPersistedState();

  /* ---- 4. WebGL2 Ambient Shader, Cover Canvases & Dual-Deck Web Audio DSP ---- */
  const shaderCanvas = $("shader-canvas");
  const shaderEngine = shaderCanvas && window.SitaraShader ? new window.SitaraShader.AmbientShaderEngine(shaderCanvas) : null;
  const visCanvas = $("studio-visualizer"), visCtx = visCanvas ? visCanvas.getContext("2d") : null;
  const coverCanvas = $("stage-cover-canvas"), coverCtx = coverCanvas ? coverCanvas.getContext("2d") : null;
  const cinemaCoverCanvas = $("cinema-cover-canvas"), cinemaCoverCtx = cinemaCoverCanvas ? cinemaCoverCanvas.getContext("2d") : null;
  const drawCover = (c, ctx, tr, energy) => { if (ctx && c && !tr.coverUrl) S.drawProceduralCover(ctx, 0, 0, c.width, tr.palette, energy); };
  const audioDecks = [$("local-audio-a"), $("local-audio-b")];
  const dsp = {
    ctx: null, mediaSources: [null, null], deckGains: [null, null], activeDeck: 0, bus: null,
    pureGain: null, dspSendGain: null, preamp: null, filters: [], spatialDry: null, spatialWet: null, warmthDry: null, warmthWet: null,
    limiter: null, masterGain: null, sleepGain: null, analyser: null, freqData: null, lastTick: 0, lastStep: 0, stepIdx: 0,
    mix: { active: false, startMs: 0, durationMs: 6000, fromDeck: 0, toDeck: 1, fromTrack: null, fromStepIdx: 0, fromLastStep: 0, toTrack: null, progress: 0 },
  };

  function initDsp() {
    if (dsp.ctx) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx(), g = (v = 1) => { const n = ctx.createGain(); n.gain.value = v; return n; };
    const bq = (type, freq, gain) => { const f = ctx.createBiquadFilter(); f.type = type; f.frequency.value = freq; f.gain.value = gain; return f; };
    const bus = g(), gA = g(), gB = g(0), pureGain = g(state.pureBypass ? 1 : 0), dspSendGain = g(state.pureBypass ? 0 : 1), preamp = g();
    const filters = S.createEqFilters(ctx), limiter = S.createLimiter(ctx, -2);
    const spatialDry = g(), spatialWet = g(), spatialDelay = ctx.createDelay(0.1), spatialFilter = bq("highshelf", 3200, 3), spatialMerge = g();
    spatialDelay.delayTime.value = 0.017;
    const warmthDry = g(), warmthWet = g(), warmthShaper = ctx.createWaveShaper(), warmthShelf = bq("lowshelf", 220, 2.6), warmthMerge = g();
    const curve = new Float32Array(512);
    for (let i = 0; i < 512; i += 1) curve[i] = Math.tanh(((i * 2) / 512 - 1) * 1.65) / Math.tanh(1.65);
    warmthShaper.curve = curve; warmthShaper.oversample = "2x";
    const masterGain = g(state.muted ? 0 : state.volume), sleepGain = g(), analyser = ctx.createAnalyser();
    analyser.fftSize = 256; analyser.smoothingTimeConstant = 0.8;

    gA.connect(bus); gB.connect(bus);
    audioDecks.forEach((d, idx) => { try { if (d) (dsp.mediaSources[idx] = ctx.createMediaElementSource(d)).connect(idx ? gB : gA); } catch { /* Connected */ } });
    bus.connect(pureGain).connect(masterGain);
    let node = bus.connect(dspSendGain).connect(preamp);
    for (const f of filters) node = node.connect(f);
    node.connect(spatialDry).connect(spatialMerge);
    node.connect(spatialDelay).connect(spatialFilter).connect(spatialWet).connect(spatialMerge);
    spatialMerge.connect(warmthDry).connect(warmthMerge);
    spatialMerge.connect(warmthShaper).connect(warmthShelf).connect(warmthWet).connect(warmthMerge);
    warmthMerge.connect(limiter).connect(masterGain).connect(sleepGain).connect(analyser).connect(ctx.destination);
    Object.assign(dsp, { ctx, deckGains: [gA, gB], bus, pureGain, dspSendGain, preamp, filters, spatialDry, spatialWet, warmthDry, warmthWet, limiter, masterGain, sleepGain, analyser, freqData: new Uint8Array(analyser.frequencyBinCount) });
    applyDspSettings();
  }

  const ensureAudioReady = () => { initDsp(); if (dsp.ctx && dsp.ctx.state === "suspended") dsp.ctx.resume(); };
  const formatSrTag = () => { const sr = dsp.ctx ? dsp.ctx.sampleRate : 48000; return sr % 1000 === 0 ? `${sr / 1000}kHz` : `${(sr / 1000).toFixed(1)}kHz`; };

  function updateSignalIndicators() {
    const tr = currentTrack(), khz = formatSrTag(), sp = `${state.speed.toFixed(2).replace(/\.00$/, ".0")}x`;
    ["btn-signal-pill", "dock-btn-signal"].forEach((id) => toggleCls(id, "is-pure", state.pureBypass));
    setText("signal-pill-text", `${(tr && tr.formatLabel) || "WEB AUDIO"} ${khz} · ${state.pureBypass ? "PURE" : "DSP"}`);
    setHidden("eq-pure-notice", !state.pureBypass);
    setText("dsp-status", state.pureBypass ? `Pure Bypass · ${khz} · ${sp}` : [state.eqEnabled ? "10-Band EQ" : "EQ Off", state.spatialEnabled && "Spatial", state.warmthEnabled && "Warmth", state.eqLimiter && "Limiter", sp].filter(Boolean).join(" · "));
    const sigModal = $("signal-modal");
    if (sigModal && !sigModal.hidden) renderSignalPathModal();
  }

  function applyDspSettings() {
    if (dsp.ctx) {
      const now = dsp.ctx.currentTime;
      [
        [dsp.pureGain.gain, state.pureBypass ? 1 : 0, 0.015], [dsp.dspSendGain.gain, state.pureBypass ? 0 : 1, 0.015],
        [dsp.preamp.gain, state.eqEnabled ? Math.pow(10, state.eqPreamp / 20) : 1, 0.025],
        [dsp.spatialDry.gain, state.spatialEnabled ? 0.86 : 1, 0.03], [dsp.spatialWet.gain, state.spatialEnabled ? 0.28 : 0, 0.03],
        [dsp.warmthDry.gain, state.warmthEnabled ? 0.65 : 1, 0.03], [dsp.warmthWet.gain, state.warmthEnabled ? 0.42 : 0, 0.03],
        [dsp.limiter.ratio, state.eqLimiter ? 12 : 1, 0.03], [dsp.masterGain.gain, state.muted ? 0 : state.volume, 0.02],
      ].forEach(([p, v, tc]) => p.setTargetAtTime(v, now, tc));
      dsp.filters.forEach((f, i) => f.gain.setTargetAtTime(state.eqEnabled ? state.eqBands[i] : 0, now, 0.025));
    }
    updateSignalIndicators(); drawEqCurve();
  }

  /* ---- 5. Track Resolution, Popovers & Modals ---- */
  const trackMap = new Map();
  let trackMapLen = -1;
  function getTrackById(id) {
    if (trackMapLen !== state.tracks.length) { trackMap.clear(); state.tracks.forEach((t) => trackMap.set(t.id, t)); trackMapLen = state.tracks.length; }
    return trackMap.get(id) || state.tracks[0];
  }
  const currentTrack = () => getTrackById(state.queue[state.currentIdx] || state.queue[0]);
  const activeAudioEl = () => audioDecks[dsp.activeDeck] || audioDecks[0];
  const getCssVar = (n) => getComputedStyle(document.documentElement).getPropertyValue(n).trim() || "#FA2D48";
  const clearDeckEl = (d) => { if (d) { d.pause(); d.removeAttribute("src"); d.load(); } };
  const recordPlayHistory = (tr) => { state.history = [{ trackId: tr.id, playedAt: Date.now(), listenedMs: 0 }, ...state.history].slice(0, 60); recordDnaPlay(tr); };
  const sendCmd = (command, extra) => sendConnectCommand("/api/command", { command, ...extra });
  const setDeckGains = (d0, g0, d1, g1, tc = 0.02) => {
    if (!dsp.ctx || !dsp.deckGains[d0] || !dsp.deckGains[d1]) return;
    const now = dsp.ctx.currentTime;
    if (tc === 0) { dsp.deckGains[d0].gain.setValueAtTime(g0, now); dsp.deckGains[d1].gain.setValueAtTime(g1, now); }
    else { dsp.deckGains[d0].gain.setTargetAtTime(g0, now, tc); dsp.deckGains[d1].gain.setTargetAtTime(g1, now, tc); }
  };
  const mountDeck = (elDeck, tr, play) => {
    if (tr.source === "file" && tr.objectUrl && elDeck) {
      elDeck.src = tr.objectUrl; elDeck.playbackRate = state.speed; elDeck.currentTime = 0;
      if (play) { ensureAudioReady(); elDeck.play().catch(() => {}); } else elDeck.pause();
    } else { clearDeckEl(elDeck); if (play) { ensureAudioReady(); dsp.lastTick = performance.now(); dsp.lastStep = 0; } }
  };

  const popovers = [["btn-stage-more", "stage-more-popover"], ["btn-lyrics-more", "lyrics-more-popover"]].map(([b, p]) => ({ btn: $(b), panel: $(p) }));
  const closeAllPopovers = () => popovers.forEach(({ btn, panel }) => { if (panel) panel.hidden = true; if (btn) btn.setAttribute("aria-expanded", "false"); });
  popovers.forEach(({ btn, panel }) => {
    if (!btn || !panel) return;
    btn.addEventListener("click", (e) => { e.stopPropagation(); const open = panel.hidden; closeAllPopovers(); panel.hidden = !open; btn.setAttribute("aria-expanded", String(open)); });
    panel.addEventListener("click", (e) => e.stopPropagation());
  });
  document.addEventListener("click", closeAllPopovers);

  const MODAL_IDS = ["signal-modal", "poster-modal", "dna-modal", "cmd-modal"];
  const closeAllModals = () => MODAL_IDS.forEach((id) => setHidden(id, true));
  const openModal = (id, renderFn) => { closeAllPopovers(); closeAllModals(); if (renderFn) renderFn(); setHidden(id, false); };
  $$("[data-close-modal]").forEach((btn) => btn.addEventListener("click", () => setHidden(btn.dataset.closeModal, true)));
  MODAL_IDS.forEach((id) => { const m = $(id); if (m) m.addEventListener("click", (e) => { if (e.target === m) m.hidden = true; }); });

  /* ---- 6. Dual-Deck Equal-Power AutoMix & Playback ---- */
  function syncAutomixUI() {
    const pill = $("btn-automix-pill"), label = $("automix-pill-label"), fill = $("automix-pill-fill"), sel = $("select-automix");
    if (sel) sel.value = String(state.automixSec);
    if (!pill || !label || !fill) return;
    const mixing = dsp.mix.active, armed = mixing || state.automixSec > 0, pct = mixing ? Math.round(dsp.mix.progress * 100) : 0;
    pill.classList.toggle("is-armed", armed); pill.classList.toggle("is-mixing", mixing); pill.setAttribute("aria-pressed", String(armed));
    label.textContent = mixing ? `${dsp.mix.fromDeck ? "B" : "A"} ⇄ ${dsp.mix.toDeck ? "B" : "A"} · ${pct}%` : armed ? `AutoMix ${state.automixSec}s` : "AutoMix Off";
    fill.style.width = `${pct}%`;
  }

  function finishAutomixTransition() {
    if (!dsp.mix.active) return;
    clearDeckEl(audioDecks[dsp.mix.fromDeck]); setDeckGains(dsp.mix.fromDeck, 0, dsp.mix.toDeck, 1, 0.02);
    Object.assign(dsp.mix, { active: false, fromTrack: null, toTrack: null, progress: 0 });
    syncAutomixUI(); updateSignalIndicators();
  }

  function startEqualPowerCrossfade(nextIdx) {
    ensureAudioReady();
    const fromTrack = currentTrack(), fromDeck = dsp.activeDeck, toDeck = fromDeck ? 0 : 1, oldStep = dsp.stepIdx;
    state.currentIdx = nextIdx;
    const toTrack = currentTrack();
    dsp.activeDeck = toDeck; state.positionSec = 0; dsp.stepIdx = 0;
    mountDeck(audioDecks[toDeck], toTrack, true); setDeckGains(fromDeck, 1, toDeck, 0, 0);
    dsp.mix = { active: true, startMs: performance.now(), durationMs: Math.max(2000, state.automixSec * 1000), fromDeck, toDeck, fromTrack, fromStepIdx: oldStep, fromLastStep: 0, toTrack, progress: 0 };
    state.isPlaying = true; recordPlayHistory(toTrack);
    S.applyTrackAtmosphere(toTrack, shaderEngine); refreshTrackView(); syncAutomixUI();
  }

  function tickAutomix(nowMs) {
    if (!dsp.mix.active) return;
    const p = Math.max(0, Math.min(1, (nowMs - dsp.mix.startMs) / dsp.mix.durationMs)), fromTr = dsp.mix.fromTrack;
    dsp.mix.progress = p;
    setDeckGains(dsp.mix.fromDeck, Math.cos(p * Math.PI * 0.5), dsp.mix.toDeck, Math.sin(p * Math.PI * 0.5), 0.02);
    if (state.isPlaying && fromTr && fromTr.source === "synth" && (!dsp.mix.fromLastStep || nowMs - dsp.mix.fromLastStep >= (60 / (fromTr.bpm * state.speed) / 2) * 1000)) {
      dsp.mix.fromLastStep = nowMs; S.triggerSynthStep(dsp.ctx, dsp.deckGains[dsp.mix.fromDeck] || dsp.bus, fromTr, dsp.mix.fromStepIdx++, state.speed);
    }
    syncAutomixUI();
    if (p >= 1) finishAutomixTransition();
  }

  const refreshTrackView = () => { updateNowPlayingUI(); updateSignalIndicators(); renderLyricsUI(); renderQueueUI(); renderTrackLists(); syncPlayButtons(); };

  function loadCurrentTrack(autoPlay = false, initialPosSec = 0, immediatePalette = false) {
    if (dsp.mix.active) finishAutomixTransition();
    const track = currentTrack(), otherIdx = dsp.activeDeck ? 0 : 1;
    state.positionSec = initialPosSec; dsp.stepIdx = 0;
    clearDeckEl(audioDecks[otherIdx]); setDeckGains(dsp.activeDeck, 1, otherIdx, 0, 0.015);
    mountDeck(activeAudioEl(), track, autoPlay);
    state.isPlaying = Boolean(autoPlay);
    if (autoPlay) recordPlayHistory(track);
    S.applyTrackAtmosphere(track, shaderEngine, immediatePalette); refreshTrackView();
  }

  function playTrackById(id, allowMix = false) {
    let qi = state.queue.indexOf(id);
    if (qi === -1) qi = state.queue.push(id) - 1;
    if (allowMix && state.automixSec > 0 && state.isPlaying && qi !== state.currentIdx && !dsp.mix.active) startEqualPowerCrossfade(qi);
    else { state.currentIdx = qi; loadCurrentTrack(true); }
  }

  async function togglePlay() {
    if (state.connect.active) { await sendCmd("toggle_play"); state.isPlaying = !state.isPlaying; return syncPlayButtons(); }
    initDsp();
    if (dsp.ctx && dsp.ctx.state === "suspended") await dsp.ctx.resume();
    if (dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.05);
    const track = currentTrack(), d = activeAudioEl();
    if (track.source === "file" && d) {
      if (d.paused) { await d.play().catch(() => {}); state.isPlaying = true; recordDnaPlay(track); }
      else { d.pause(); state.isPlaying = false; }
    } else { state.isPlaying = !state.isPlaying; dsp.lastTick = performance.now(); dsp.lastStep = 0; if (state.isPlaying) recordDnaPlay(track); }
    updateSignalIndicators(); syncPlayButtons();
  }

  function resolveNextIndex(fromEnded) {
    if (state.shuffle && state.queue.length > 1) { let n = state.currentIdx; while (n === state.currentIdx) n = Math.floor(Math.random() * state.queue.length); return n; }
    const n = state.currentIdx + 1;
    return n >= state.queue.length ? (state.repeat === "all" || !fromEnded ? 0 : -1) : n;
  }

  function playNext(fromEnded = false) {
    if (state.connect.active) return sendCmd("next");
    if (fromEnded && state.sleepMode === "end") { state.isPlaying = false; state.sleepMode = "0"; const sl = $("select-sleep"); if (sl) sl.value = "0"; updateSleepUI(); return syncPlayButtons(); }
    if (fromEnded && state.repeat === "one") { seekTo(0); const d = activeAudioEl(); if (currentTrack().source === "file" && d) d.play().catch(() => {}); return; }
    const nextIdx = resolveNextIndex(fromEnded);
    if (nextIdx === -1) { state.isPlaying = false; return syncPlayButtons(); }
    if (state.automixSec > 0 && state.isPlaying && state.queue.length > 1 && !dsp.mix.active) return startEqualPowerCrossfade(nextIdx);
    state.currentIdx = nextIdx; loadCurrentTrack(true);
  }

  function playPrev() {
    if (state.connect.active) return sendCmd("previous");
    if (state.positionSec > 3) return seekTo(0);
    state.currentIdx = (state.currentIdx - 1 + state.queue.length) % state.queue.length;
    loadCurrentTrack(state.isPlaying);
  }

  function seekTo(sec) {
    const tr = currentTrack(), clamped = Math.max(0, Math.min(tr.durationSec || 1, sec)), d = activeAudioEl();
    state.positionSec = clamped;
    if (state.connect.active) return sendCmd("seek", { positionMs: Math.round(clamped * 1000) });
    if (tr.source === "file" && d && Number.isFinite(d.duration)) d.currentTime = clamped;
    updateTimeReadouts();
  }

  audioDecks.forEach((d, idx) => {
    if (!d) return;
    d.addEventListener("loadedmetadata", () => {
      if (idx !== dsp.activeDeck) return;
      const tr = currentTrack();
      if (tr.source === "file" && Number.isFinite(d.duration) && d.duration > 0) {
        tr.durationSec = d.duration;
        if (tr.fileSizeBytes) tr.codecDetail = `${tr.formatLabel} · ~${Math.round((tr.fileSizeBytes * 8) / (d.duration * 1000))} kbps local file`;
        updateTimeReadouts(); updateSignalIndicators(); renderTrackLists();
      }
    });
    d.addEventListener("ended", () => { if (idx === dsp.activeDeck && !dsp.mix.active) playNext(true); });
  });

  /* ---- 7. Sleep Timer, Local File Ingestion & LRCLIB ---- */
  function updateSleepUI() {
    const sr = $("sleep-readout"), ext = $("btn-sleep-extend");
    if (!sr || !ext) return;
    if (state.sleepMode === "0") { sr.hidden = ext.hidden = true; return; }
    sr.hidden = false;
    if (state.sleepMode === "end") { sr.textContent = "Sleep timer: pausing at end of current track"; ext.hidden = true; return; }
    const rem = Math.ceil(Math.max(0, state.sleepEndAt - Date.now()) / 1000);
    ext.hidden = false; sr.textContent = rem <= 8 ? `Sleep timer fading out: ${rem}s` : `Sleep timer active: ${formatTime(rem)} remaining`;
  }

  function tickSleepTimer() {
    if (state.sleepMode === "0" || state.sleepMode === "end" || !state.sleepEndAt) return;
    const remMs = state.sleepEndAt - Date.now();
    if (remMs <= 0) {
      state.sleepMode = "0"; state.sleepEndAt = 0; const sel = $("select-sleep"); if (sel) sel.value = "0";
      if (state.isPlaying) { const d = activeAudioEl(); if (currentTrack().source === "file" && d) d.pause(); state.isPlaying = false; syncPlayButtons(); }
      if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.1);
      return updateSleepUI();
    }
    if (remMs <= 8000 && dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(Math.max(0.0001, remMs / 8000), dsp.ctx.currentTime, 0.06);
    updateSleepUI();
  }

  async function handleFiles(fileList) {
    const files = Array.from(fileList || []), isLrc = (f) => /\.(lrc|ttml)$/i.test(f.name);
    let firstIdx = -1;
    for (const file of files.filter((f) => !isLrc(f))) {
      let meta = { title: "", artist: "", album: "", coverUrl: null };
      try { meta = parseId3v2(await file.slice(0, 512 * 1024).arrayBuffer()); } catch { /* Fallback */ }
      const base = file.name.replace(/\.[^.]+$/, ""), parts = base.split(" - "), ext = (file.name.split(".").pop() || "").toUpperCase();
      const fmt = ["FLAC", "WAV", "MP3", "M4A", "OPUS", "OGG", "AAC", "WEBM"].includes(ext) ? ext : "LOCAL";
      const title = meta.title || (parts.length > 1 ? parts.slice(1).join(" - ").trim() : base);
      const track = {
        id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`, source: "file", formatLabel: fmt, codecDetail: `${fmt} local audio stream`,
        fileSizeBytes: file.size || 0, fileNameKey: base.toLowerCase(), objectUrl: URL.createObjectURL(file), coverUrl: meta.coverUrl,
        lang: "en", rtl: isRtlText(title), title, artist: meta.artist || (parts.length > 1 ? parts[0].trim() : "Local File"), album: meta.album || "Local Library",
        durationSec: 0, palette: ["#FA2D48", "#FFD166", "#4A122C"], mesh: ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"], glow: "rgba(235, 58, 86, 0.54)", lyricsSource: "No lyrics loaded yet", lyrics: [],
      };
      if (track.coverUrl && window.SitaraShader) window.SitaraShader.extractPaletteFromUrl(track.coverUrl).then((res) => { if (!res) return; track.mesh = res.hex; track.palette = res.hex.slice(0, 3); track.glow = res.glow; if (currentTrack().id === track.id) S.applyTrackAtmosphere(track, shaderEngine); });
      state.tracks.push(track); state.queue.push(track.id);
      if (firstIdx === -1) firstIdx = state.queue.length - 1;
    }
    const lrcFiles = files.filter(isLrc);
    if (lrcFiles.length) {
      const byBase = new Map();
      state.tracks.forEach((tr) => { if (tr.fileNameKey) byBase.set(tr.fileNameKey, tr); if (tr.title) byBase.set(tr.title.toLowerCase(), tr); });
      for (const f of lrcFiles) {
        const text = await f.text(), parsed = core ? (/\.ttml$/i.test(f.name) ? core.parseTtml(text, transliterateText) : core.parseLrc(text, transliterateText, 0)) : [];
        if (!parsed.length) continue;
        const target = byBase.get(f.name.replace(/\.(lrc|ttml)$/i, "").toLowerCase()) || currentTrack();
        target.lyrics = parsed; target.rtl = parsed.some((l) => isRtlText(l.text)); target.lyricsSource = `Loaded from ${f.name}`;
      }
    }
    if (firstIdx !== -1) { state.currentIdx = firstIdx; loadCurrentTrack(true); } else { renderLyricsUI(); renderTrackLists(); renderQueueUI(); }
  }

  [$("dropzone"), $("workspace")].forEach((zone) => {
    if (!zone) return;
    zone.addEventListener("dragover", (e) => { e.preventDefault(); toggleCls("dropzone", "is-dragover", true); });
    zone.addEventListener("dragleave", () => toggleCls("dropzone", "is-dragover", false));
    zone.addEventListener("drop", (e) => { e.preventDefault(); toggleCls("dropzone", "is-dragover", false); if (e.dataTransfer && e.dataTransfer.files.length) handleFiles(e.dataTransfer.files); });
  });

  async function fetchLrclibForCurrent() {
    const tr = currentTrack(); if (!tr) return;
    setText("lyrics-status", `Querying LRCLIB for ${tr.title}...`);
    try {
      const p = new URLSearchParams({ track_name: tr.title, artist_name: tr.artist });
      if (tr.durationSec > 5) p.set("duration", String(Math.round(tr.durationSec)));
      const r1 = await fetch(`https://lrclib.net/api/get?${p}`);
      let match = r1.ok ? await r1.json() : null;
      if (!match) {
        const r2 = await fetch(`https://lrclib.net/api/search?${new URLSearchParams({ q: `${tr.title} ${tr.artist}` })}`);
        const list = r2.ok ? await r2.json() : [];
        if (Array.isArray(list) && list.length) match = list.find((i) => i.syncedLyrics) || list[0];
      }
      if (match && (match.syncedLyrics || match.plainLyrics)) {
        tr.lyrics = match.syncedLyrics ? (core ? core.parseLrc(match.syncedLyrics, transliterateText, (tr.durationSec || 0) * 1000) : []) : match.plainLyrics.split(/\r?\n/).filter((l) => l.trim()).map((l, i) => ({ t: i * 4, text: l.trim(), rom: transliterateText(l.trim()) }));
        tr.rtl = tr.lyrics.some((l) => isRtlText(l.text)); tr.lyricsSource = `${match.syncedLyrics ? "Synced" : "Plain"} lyrics from LRCLIB`; renderLyricsUI();
      } else setText("lyrics-status", "No matching lyrics found on LRCLIB.");
    } catch { setText("lyrics-status", "LRCLIB unavailable offline. Drop a local .lrc file anytime."); }
  }

  /* ---- 8. Backup JSON v2 & Sitara Connect LAN Remote ---- */
  function exportSitaraBackup() {
    const pal = PALETTES.find((p) => p.id === state.palette) || PALETTES[0], now = Date.now();
    const toJson = (tr) => ({ id: tr.id, title: tr.title, artist: tr.artist, album: tr.album || "", durationMs: Math.round((tr.durationSec || 0) * 1000), artworkColors: [16395592, 4854316], artworkUrl: null, explicit: false, artistId: null });
    const doc = {
      format: "sitara-backup", schemaVersion: 2, appVersion: "3.0.0-apex-web", createdAt: now,
      liked: [...state.likedIds].map((id) => ({ track: toJson(getTrackById(id)), likedAt: now })), savedAlbums: [], savedArtists: [], songVolume: [], lyricsSource: [],
      playlists: state.playlists.map((pl) => ({ name: pl.name, createdAt: now, updatedAt: now, songs: pl.trackIds.map((id) => ({ track: toJson(getTrackById(id)), addedAt: now })) })),
      history: state.history.map((h) => ({ track: toJson(getTrackById(h.trackId)), playedAt: h.playedAt, listenedMs: h.listenedMs || 30000 })),
      settings: { dark_mode: "DARK", pure_black: String(state.amoled), accent: pal.accent, surface_tone: pal.tone, equaliser_on: String(state.eqEnabled), equaliser_bands: state.eqBands.join(","), equaliser_preamp: String(state.eqPreamp), lyrics_offset_ms: String(state.lyricsOffsetMs) },
    };
    const url = URL.createObjectURL(new Blob([JSON.stringify(doc, null, 2)], { type: "application/json" }));
    el("a", { href: url, download: `sitara-backup-${new Date().toISOString().slice(0, 10)}.json` }).click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    setText("backup-status", `Exported ${doc.liked.length} liked tracks and ${doc.playlists.length} playlists (schema v2).`);
  }

  async function importSitaraBackup(file) {
    if (!file) return;
    try {
      const json = JSON.parse(await file.text());
      if (json.format !== "sitara-backup") return setText("backup-status", "Not a valid Sitara backup file.");
      if (typeof json.schemaVersion !== "number" || json.schemaVersion < 1 || json.schemaVersion > 2) return setText("backup-status", `Unsupported backup schema version: ${json.schemaVersion}.`);
      if (Array.isArray(json.liked)) state.likedIds = new Set(json.liked.map((i) => i.track && i.track.id).filter(Boolean));
      if (Array.isArray(json.playlists)) state.playlists = json.playlists.map((pl, i) => ({ id: `pl-restored-${i}`, name: pl.name || `Playlist ${i + 1}`, trackIds: Array.isArray(pl.songs) ? pl.songs.map((s) => s.track && s.track.id).filter(Boolean) : [] }));
      const s = json.settings && typeof json.settings === "object" ? json.settings : null;
      if (s) {
        if (s.pure_black !== undefined) state.amoled = s.pure_black === "true";
        const mp = PALETTES.find((p) => p.accent === s.accent && p.tone === s.surface_tone) || (s.accent === "SAFFRON" && s.tone === "NEUTRAL" ? PALETTES[0] : null);
        if (mp) state.palette = mp.id;
        if (s.equaliser_on !== undefined) state.eqEnabled = s.equaliser_on === "true";
        if (typeof s.equaliser_bands === "string") { const a = s.equaliser_bands.split(",").map(Number); if (a.length === 10 && a.every(Number.isFinite)) state.eqBands = a; }
        if (Number.isFinite(Number(s.equaliser_preamp))) state.eqPreamp = Number(s.equaliser_preamp);
        if (Number.isFinite(Number(s.lyrics_offset_ms))) state.lyricsOffsetMs = Number(s.lyrics_offset_ms);
      }
      applyTheme(); syncEqUI(); applyDspSettings(); renderPlaylistsSidebar(); renderTrackLists(); updateNowPlayingUI(); savePersistedState();
      setText("backup-status", `Restored ${state.likedIds.size} likes, ${state.playlists.length} playlists, and settings.`);
    } catch { setText("backup-status", "Backup file is damaged or could not be read. Library unchanged."); }
  }

  async function sendConnectCommand(path, body = null) {
    if (!state.connect.active) return null;
    try {
      const res = await fetch(`${state.connect.url.replace(/\/+$/, "")}${path}`, { method: body ? "POST" : "GET", headers: { "X-Sitara-Pin": state.connect.pin, ...(body ? { "Content-Type": "application/json" } : {}) }, body: body ? JSON.stringify(body) : undefined });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json().catch(() => ({}));
    } catch (err) { setText("connect-status", `Connect request failed: ${err.message}`); return null; }
  }

  function applyRemoteState(r) {
    if (!r || typeof r !== "object") return;
    if (typeof r.isPlaying === "boolean") state.isPlaying = r.isPlaying;
    if (typeof r.shuffled === "boolean") { state.shuffle = r.shuffled; syncShuffleUI(); }
    if (typeof r.repeatMode === "string") { state.repeat = r.repeatMode.toLowerCase(); syncRepeatUI(); }
    if (typeof r.positionMs === "number") state.positionSec = r.positionMs / 1000;
    if (r.title) ["now-title", "dock-title", "cinema-title"].forEach((id) => setText(id, r.title));
    if (r.artist) { setText("now-artist", r.album ? `${r.artist} · ${r.album}` : r.artist); setText("dock-artist", r.artist); setText("cinema-artist", r.artist); }
    if (typeof r.durationMs === "number" && r.durationMs > 0) {
      const dur = r.durationMs / 1000;
      setText("dock-elapsed", formatTime(state.positionSec)); setText("dock-duration", `−${formatTime(Math.max(0, dur - state.positionSec))}`); syncScrubberBars(state.positionSec / dur);
    }
    syncPlayButtons();
  }

  function disconnectLan() {
    if (state.connect.pollId) { clearInterval(state.connect.pollId); state.connect.pollId = null; }
    state.connect.active = false; setHidden("btn-disconnect", true); setText("connect-status", tStr("connectIdle"));
  }

  const connectForm = $("connect-form");
  if (connectForm) connectForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    const url = (($("connect-url") && $("connect-url").value) || "").trim().replace(/\/+$/, ""), pin = (($("connect-pin") && $("connect-pin").value) || "").trim();
    if (!url || !/^\d{6}$/.test(pin)) return setText("connect-status", "Enter a valid http://<ip>:<port> address and 6-digit PIN.");
    setText("connect-status", `Pairing with ${url}...`);
    try {
      const res = await fetch(`${url}/api/state`, { headers: { "X-Sitara-Pin": pin } });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data = await res.json().catch(() => ({}));
      if (state.connect.pollId) clearInterval(state.connect.pollId);
      state.connect = { active: true, url, pin, pollId: null };
      applyRemoteState(data); setHidden("btn-disconnect", false);
      setText("connect-status", `Connected to Sitara Connect at ${url}. Transport controls now steer the remote host.`);
      state.connect.pollId = setInterval(async () => { const st = await sendConnectCommand("/api/state"); if (st) applyRemoteState(st); }, 2000);
    } catch (err) { setText("connect-status", `Could not reach SitaraConnectServer at ${url} (${err.message}).`); }
  });

  /* ---- 9. Flagship Modals: Signal Path, 4-Style Poster Studio, Taste DNA ---- */
  function renderSignalPathModal() {
    const tr = currentTrack(), sr = dsp.ctx ? dsp.ctx.sampleRate : 48000, pure = state.pureBypass;
    const lat = dsp.ctx && dsp.ctx.baseLatency > 0 ? `${(dsp.ctx.baseLatency * 1000).toFixed(1)} ms base latency` : "Hardware buffer latency";
    const ch = (dsp.ctx && dsp.ctx.destination && dsp.ctx.destination.channelCount) || 2, pt = $("toggle-pure-bypass"), host = $("signal-nodes");
    setText("signal-modal-telemetry", `Web Audio ${sr.toLocaleString()} Hz · ${lat} · ${shaderEngine ? shaderEngine.getRendererName() : "Canvas 2D"} Shader`);
    if (pt) pt.checked = pure;
    ["pure-bypass-bar", "signal-verdict", "photon-bus"].forEach((id) => toggleCls(id, "is-pure", pure));
    const mods = [state.eqEnabled && "10-Band Biquad EQ", state.spatialEnabled && "Spatial Soundstage", state.warmthEnabled && "Analog Warmth", state.eqLimiter && "Peak Limiter"].filter(Boolean);
    setText("signal-verdict-text", pure ? `Pure Bit-Clean Path: ${tr.formatLabel || "WEB AUDIO"} routed directly to ${ch}-ch Web Audio destination. All DSP nodes genuinely bypassed.` : mods.length ? `Studio DSP Active: 32-bit float Web Audio processing through ${mods.join(", ")}.` : `Clean Web Audio Path: All DSP modules currently flat or off at ${sr.toLocaleString()} Hz.`);
    const preset = EQ_PRESETS.find((p) => p.id === state.eqPresetId);
    const nodes = [
      ["1. Source Stream", `${tr.title} · ${tr.codecDetail || "32-bit Float Web Audio"}`, tr.formatLabel || "WEB AUDIO", pure ? "pure" : "active"],
      ["2. 10-Band Biquad Equalizer", pure ? "Bypassed via Pure Bypass bus" : state.eqEnabled ? `${preset ? preset.en : "Custom"} (${state.eqBands.filter(Boolean).length} active bands · Preamp ${state.eqPreamp} dB)` : "Switched off in Equalizer", pure || !state.eqEnabled ? "BYPASSED" : "ACTIVE", pure || !state.eqEnabled ? "bypassed" : "active"],
      ["3. Spatial Soundstage & Analog Warmth", pure ? "Bypassed via Pure Bypass bus" : `${state.spatialEnabled ? "Haas Stereo Stage ON" : "Spatial OFF"} · ${state.warmthEnabled ? "Tube WaveShaper ON" : "Warmth OFF"}`, pure || (!state.spatialEnabled && !state.warmthEnabled) ? "BYPASSED" : "ACTIVE", pure || (!state.spatialEnabled && !state.warmthEnabled) ? "bypassed" : "active"],
      ["4. Dynamics Limiter & Dual-Deck AutoMix", `${pure ? "Limiter bypassed" : state.eqLimiter ? "-2 dB Peak Protection (12:1)" : "Limiter off"} · AutoMix ${state.automixSec > 0 ? `${state.automixSec}s equal-power` : "off"}`, dsp.mix.active ? "MIXING A⇄B" : pure ? "PURE PASS" : state.eqLimiter ? "ACTIVE" : "BYPASSED", pure ? "pure" : state.eqLimiter || dsp.mix.active ? "active" : "bypassed"],
      ["5. Audio Output Destination", `${ch}-channel Web Audio Destination · ${sr.toLocaleString()} Hz · ${lat}`, dsp.ctx && dsp.ctx.state === "running" ? "RUNNING" : "READY", pure ? "pure" : "active"],
    ];
    if (host) host.replaceChildren(...nodes.map(([name, detail, st, mode]) => el("li", { class: `signal-node${mode === "pure" ? " is-pure" : mode === "bypassed" ? " is-bypassed" : ""}` }, el("div", { class: "signal-node__info" }, el("div", { class: "signal-node__name", text: name }), el("div", { class: "signal-node__detail", text: detail })), el("span", { class: "signal-node__state tabular", text: st }))));
  }

  const openSignalPathModal = () => openModal("signal-modal", renderSignalPathModal);
  const setPureBypass = (on) => { state.pureBypass = Boolean(on); applyDspSettings(); savePersistedState(); };

  /* 4-Style Lyrics Poster Studio */
  const posterState = { style: "glass", ratio: "4:5", selectedIndices: [0, 1], showRom: true, coverImg: null };
  const getActiveLyricIndex = (tr) => (tr && tr.lyrics && tr.lyrics.length && core ? Math.max(0, core.findActiveLyricIndex(tr.lyrics, state.positionSec + state.lyricsOffsetMs / 1000)) : 0);

  function buildPosterPayload() {
    const tr = currentTrack(), lyrics = tr.lyrics && tr.lyrics.length ? tr.lyrics : [{ t: 0, text: `${tr.title} · ${tr.artist}`, rom: "" }];
    const chosen = posterState.selectedIndices.filter((i) => i >= 0 && i < lyrics.length).sort((a, b) => a - b).slice(0, 4).map((i) => ({ text: lyrics[i].text, rom: lyrics[i].rom || transliterateText(lyrics[i].text) }));
    return {
      style: posterState.style, ratio: posterState.ratio, title: tr.title, artist: tr.artist, album: tr.album || "", bpm: tr.bpm || null,
      durationLabel: tr.durationSec ? formatTime(tr.durationSec) : "", palette: tr.palette, mesh: tr.mesh, rtl: tr.rtl || chosen.some((l) => isRtlText(l.text)),
      showTranslit: posterState.showRom, lines: chosen.length ? chosen : [{ text: lyrics[0].text, rom: lyrics[0].rom || "" }],
      coverImg: posterState.coverImg, signalTag: `${state.pureBypass ? "Pure" : "Web Audio"} ${formatSrTag()}`,
    };
  }

  function refreshPosterPreview() {
    const c = $("poster-preview-canvas");
    if (c && window.SitaraPoster) window.SitaraPoster.renderLyricsPoster(c, buildPosterPayload());
    setText("poster-line-count", `${posterState.selectedIndices.length} / 4 selected`);
  }

  function renderPosterLinePicker() {
    const host = $("poster-lines-picker"), lyrics = currentTrack().lyrics || [];
    if (!host) return;
    if (!lyrics.length) return host.replaceChildren(el("p", { class: "panel-note", text: "No synced lyrics loaded for this track yet. Fetch LRCLIB or drop an .lrc file." }));
    host.replaceChildren(...lyrics.map((line, i) => {
      const sel = posterState.selectedIndices.includes(i);
      return el("button", {
        type: "button", class: `poster-line-opt${sel ? " is-selected" : ""}`,
        onClick: () => {
          const p = posterState.selectedIndices.indexOf(i);
          if (p !== -1) { if (posterState.selectedIndices.length > 1) posterState.selectedIndices.splice(p, 1); }
          else { if (posterState.selectedIndices.length >= 4) posterState.selectedIndices.shift(); posterState.selectedIndices.push(i); }
          renderPosterLinePicker(); refreshPosterPreview();
        },
      }, el("span", { class: "poster-line-opt__check", text: sel ? "✓" : "" }), el("span", { text: line.text }));
    }));
  }

  function openPosterModal() {
    const tr = currentTrack(), ai = getActiveLyricIndex(tr), total = (tr.lyrics && tr.lyrics.length) || 0, chk = $("poster-show-rom");
    posterState.selectedIndices = total >= 2 ? (ai + 1 < total ? [ai, ai + 1] : [Math.max(0, ai - 1), ai]) : [0];
    posterState.showRom = state.showTranslit; posterState.coverImg = null;
    if (chk) chk.checked = posterState.showRom;
    setText("poster-status", "");
    if (tr.coverUrl) { const img = new Image(); img.crossOrigin = "anonymous"; img.onload = () => { posterState.coverImg = img; refreshPosterPreview(); }; img.src = tr.coverUrl; }
    openModal("poster-modal", () => { renderPosterLinePicker(); refreshPosterPreview(); });
  }

  /* Zero-Cloud Taste DNA Modal */
  function renderTasteDnaModal() {
    const r = computeTasteDnaReport(), orb = $("dna-aura-orb"), stats = $("dna-stats"), topHost = $("dna-top-tracks"), circ = $("dna-circadian-bars"), eqH = $("dna-eq-bias");
    const barRow = (lbl, pct, valText) => el("div", { class: "dna-bar-row" }, el("span", { text: lbl }), el("div", { class: "dna-bar-track" }, el("div", { class: "dna-bar-fill", style: { width: `${pct}%` } })), el("span", { class: "tabular", text: valText }));
    const b = r.buckets, maxB = Math.max(1, b.dawn, b.day, b.dusk, b.midnight);
    setText("dna-source-note", r.isDemo ? "Demo session preview active. Play any track to begin tracking your real 100% local Taste DNA." : "Live on-device listening history stored only in this browser. Zero cloud servers.");
    setText("dna-archetype", r.archetype); setText("dna-chronotype", r.chronotype);
    if (orb && r.auraColors) orb.style.background = `radial-gradient(circle at 32% 30%, #ffffff 0%, ${r.auraColors[1]} 28%, ${r.auraColors[0]} 68%, ${r.auraColors[2]} 100%)`;
    if (stats) stats.replaceChildren(...[`${r.totalMinutes} min listened`, `${r.totalPlays} plays`, `${r.purePct}% Pure path`, `${r.scriptCount} scripts`].map((t) => el("span", { text: t })));
    if (topHost) topHost.replaceChildren(...(r.topTracks.length ? r.topTracks.map((tr, i) => el("li", { class: "dna-top-row" }, el("span", { class: "dna-top-row__name", text: `${i + 1}. ${tr.title}` }), el("span", { class: "dna-top-row__meta tabular", text: `${tr.plays} plays` }))) : [el("li", { class: "panel-note", text: "Play tracks to build your local top list." })]));
    if (circ) circ.replaceChildren(...[["Dawn", b.dawn], ["Day", b.day], ["Dusk", b.dusk], ["Midnight", b.midnight]].map(([l, v]) => barRow(l, Math.max(8, Math.round((v / maxB) * 100)), String(v))));
    if (eqH) eqH.replaceChildren(el("p", { class: "panel-note", style: { marginTop: "0.45rem" }, text: `EQ Bias: ${r.eqBiasLabel}` }), ...[["Bass", r.bassPct], ["Mids", r.midPct], ["Air", r.treblePct]].map(([l, v]) => barRow(l, v, `${v}%`)));
  }
  const openTasteDnaModal = () => openModal("dna-modal", () => { setText("dna-status", ""); renderTasteDnaModal(); });

  /* ---- 10. Views, Drawer, Theme, Lyrics, Queue, Track Lists & EQ ---- */
  function setView(v) {
    state.view = v;
    ["stage", "library", "eq", "connect"].forEach((k) => setHidden(`view-${k}`, k !== v));
    $$("[data-view]").forEach((b) => b.classList.toggle("is-active", b.dataset.view === v));
    toggleCls("dock-btn-eq", "is-active", v === "eq");
    setText("workspace-title", tStr({ stage: "navStage", library: "navLibrary", eq: "navEq", connect: "navConnect" }[v] || "navStage"));
    if (v === "eq") drawEqCurve();
  }
  $$("[data-view]").forEach((b) => b.addEventListener("click", () => setView(b.dataset.view)));

  const setDrawerOpen = (open) => { state.drawerOpen = open; toggleCls("studio-app", "is-drawer-collapsed", !open); const btn = $("btn-drawer-toggle"); if (btn) btn.setAttribute("aria-expanded", String(open)); };
  setDrawerOpen(state.drawerOpen);

  let lastWide = window.innerWidth > 1120;
  window.addEventListener("resize", () => { if (shaderEngine) shaderEngine.resize(); const wide = window.innerWidth > 1120; if (wide !== lastWide) { lastWide = wide; setDrawerOpen(wide); } });

  const applyDrawerTab = (tab) => { state.drawerTab = tab; closeAllPopovers(); ["lyrics", "queue", "qeq"].forEach((id) => setHidden(`dpanel-${id}`, id !== tab)); setHidden("lyrics-more-anchor", tab !== "lyrics"); };
  const syncDrawerTabs = bindRadioGroup("[data-drawer-tab]", "drawerTab", applyDrawerTab, "aria-selected");
  const setDrawerTab = (tab) => { syncDrawerTabs(tab); applyDrawerTab(tab); };

  function applyTheme() {
    document.documentElement.dataset.palette = state.palette; document.documentElement.dataset.amoled = String(state.amoled); document.documentElement.lang = state.lang;
    if (shaderEngine) shaderEngine.setAmoled(state.amoled);
    const am = $("toggle-amoled"), palHost = $("studio-palettes");
    if (am) am.checked = state.amoled;
    syncLangBtns(state.lang);
    $$("[data-i18n]").forEach((n) => { n.textContent = tStr(n.dataset.i18n); });
    if (palHost) palHost.replaceChildren(...PALETTES.map((p) => el("button", {
      type: "button", class: `pal-choice${p.id === state.palette ? " is-active" : ""}`, attrs: { role: "radio", "aria-checked": p.id === state.palette },
      onClick: () => { state.palette = p.id; savePersistedState(); applyTheme(); },
    }, el("span", { class: "pal-dot", style: { background: p.swatch } }), el("span", { text: state.lang === "bn" ? p.bn : p.en }))));
    renderEqPresets(); setView(state.view); drawEqCurve();
  }

  function updateNowPlayingUI() {
    const tr = currentTrack(), liked = state.likedIds.has(tr.id), sub = `${tr.artist} · ${tr.album}`, hasImg = Boolean(tr.coverUrl), lb = $("btn-stage-like"), thumb = $("dock-thumb");
    ["now-title", "dock-title", "cinema-title"].forEach((id) => setText(id, tr.title));
    setText("now-artist", sub); setText("dock-artist", tr.artist); setText("cinema-artist", sub); setText("cinema-caption", sub);
    if (lb) { lb.setAttribute("aria-pressed", String(liked)); lb.setAttribute("aria-label", liked ? "Unlike track" : "Like track"); }
    [["stage-cover-img", "stage-cover-canvas"], ["cinema-cover-img", "cinema-cover-canvas"]].forEach(([iId, cId]) => { const im = $(iId); if (im) { if (hasImg) im.src = tr.coverUrl; im.hidden = !hasImg; } setHidden(cId, hasImg); });
    if (thumb) thumb.style.backgroundImage = hasImg ? `url(${tr.coverUrl})` : S.buildStarCoverSvgDataUrl(tr.palette);
    if (!hasImg) { drawCover(coverCanvas, coverCtx, tr, 0); drawCover(cinemaCoverCanvas, cinemaCoverCtx, tr, 0); }
    updateTimeReadouts();
  }

  const syncPlayButtons = () => {
    ["dock-play", "cinema-play"].forEach((id) => { const b = $(id); if (b) { b.classList.toggle("is-playing", state.isPlaying); b.setAttribute("aria-label", state.isPlaying ? "Pause" : "Play"); } });
    toggleCls("stage-cover-wrap", "is-playing", state.isPlaying);
  };

  function syncScrubberBars(p) {
    const c = Math.max(0, Math.min(1, p)), v = String(Math.round(c * 1000)), f = c.toFixed(4);
    ["dock-scrubber", "cinema-scrubber"].forEach((id) => { const n = $(id); if (n) n.value = v; });
    ["dock-scrubber-track", "cinema-scrubber-track", "dock-mobile-progress"].forEach((id) => { const n = $(id); if (n) n.style.setProperty("--progress", f); });
  }

  function updateTimeReadouts() {
    const dur = currentTrack().durationSec || 1, elStr = formatTime(state.positionSec), remStr = `−${formatTime(Math.max(0, dur - state.positionSec))}`;
    setText("dock-elapsed", elStr); setText("dock-duration", remStr); setText("cinema-elapsed", elStr); setText("cinema-remaining", remStr);
    syncScrubberBars(state.positionSec / dur); highlightActiveLyrics();
  }

  /* O(1) DOM-Cached Feathered Karaoke Sweep (Drawer + Cinema) */
  const lyricsSlots = [{ id: "drawer-lyrics-list", cls: "d-lyric", host: null, rows: [], lastActive: -1 }, { id: "cinema-lines", cls: "c-line", host: null, rows: [], lastActive: -1 }];
  let lastInlineKey = "";

  function renderLyricsUI() {
    const tr = currentTrack();
    setText("lyrics-status", tr.lyricsSource || "No lyrics loaded"); lastInlineKey = "";
    if (tr.lyrics && tr.lyrics.length && core) core.attachLyricsIndex(tr.lyrics);
    for (const slot of lyricsSlots) {
      slot.host = $(slot.id); slot.rows = []; slot.lastActive = -1;
      if (!slot.host) continue;
      if (!tr.lyrics || !tr.lyrics.length) { slot.host.replaceChildren(el("p", { class: "panel-note", style: { padding: "1.5rem 0" }, text: "Open the options menu to fetch LRCLIB or drop a matching .lrc/.ttml file for synced lyrics." })); continue; }
      const frag = document.createDocumentFragment();
      tr.lyrics.forEach((line, i) => {
        const main = el("span", { class: `${slot.cls}__main` }), words = S.buildKaraokeSpans(main, line.text), romText = line.rom || transliterateText(line.text);
        const btn = el("button", { type: "button", class: `${slot.cls}${tr.rtl || isRtlText(line.text) ? ` ${slot.cls}--rtl` : ""}`, dataset: { idx: String(i) }, onClick: () => seekTo(Math.max(0, line.t - state.lyricsOffsetMs / 1000 + 0.05)) }, main, state.showTranslit && romText ? el("span", { class: `${slot.cls}__rom`, text: romText }) : null);
        slot.rows.push({ btn, words }); frag.appendChild(btn);
      });
      slot.host.replaceChildren(frag);
    }
    highlightActiveLyrics(true);
  }

  function highlightActiveLyrics(immediate = false) {
    const tr = currentTrack();
    if (!tr.lyrics || !tr.lyrics.length) { setText("inline-lyric-text", "Drop an .lrc/.ttml file or fetch synced lyrics via LRCLIB"); return setHidden("inline-lyric-rom", true); }
    const effSec = state.positionSec + state.lyricsOffsetMs / 1000, ai = getActiveLyricIndex(tr), startT = tr.lyrics[ai].t, nextT = ai + 1 < tr.lyrics.length ? tr.lyrics[ai + 1].t : (tr.durationSec || startT + 12);
    const lineFrac = Math.max(0.06, Math.min(1, (effSec - startT) / Math.max(0.6, nextT - startT))), key = `${tr.id}:${ai}:${state.showTranslit ? 1 : 0}`;
    if (key !== lastInlineKey) {
      lastInlineKey = key;
      const cur = tr.lyrics[ai], rom = cur.rom || transliterateText(cur.text);
      setText("inline-lyric-text", cur.text);
      if (state.showTranslit && rom) { setText("inline-lyric-rom", rom); setHidden("inline-lyric-rom", false); } else setHidden("inline-lyric-rom", true);
    }
    for (const slot of lyricsSlots) S.syncKaraokeSlot(slot, ai, lineFrac, immediate, 0.38, -1);
  }

  function renderQueueUI() {
    const host = $("drawer-queue-list"); if (!host) return;
    setText("queue-count", `${state.queue.length} tracks`);
    host.replaceChildren(...state.queue.map((tid, idx) => {
      const tr = getTrackById(tid);
      return el("div", { class: `queue-item${idx === state.currentIdx ? " is-current" : ""}` },
        el("div", { class: "queue-item__art", style: { backgroundImage: tr.coverUrl ? `url(${tr.coverUrl})` : S.buildStarCoverSvgDataUrl(tr.palette) } }),
        el("div", { class: "queue-item__info", onClick: () => { state.currentIdx = idx; loadCurrentTrack(true); } }, el("div", { class: "queue-item__title", text: tr.title }), el("div", { class: "queue-item__artist", text: tr.artist })),
        el("div", { class: "queue-item__btns" },
          el("button", { type: "button", text: "↑", title: "Move up", onClick: () => { if (idx <= 0) return; [state.queue[idx - 1], state.queue[idx]] = [state.queue[idx], state.queue[idx - 1]]; if (state.currentIdx === idx) state.currentIdx = idx - 1; else if (state.currentIdx === idx - 1) state.currentIdx = idx; renderQueueUI(); } }),
          el("button", { type: "button", text: "×", title: "Remove from queue", onClick: () => { if (state.queue.length <= 1) return; state.queue.splice(idx, 1); if (state.currentIdx >= state.queue.length) state.currentIdx = state.queue.length - 1; renderQueueUI(); } })));
    }));
  }

  function addTrackToActivePlaylist(trackId) {
    const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0];
    if (!pl || pl.trackIds.includes(trackId)) return false;
    pl.trackIds.push(trackId); savePersistedState(); renderPlaylistsSidebar();
    if (state.libFilter === "playlist") renderTrackLists();
    return true;
  }

  const HEART_SVG = `<svg class="heart-icon" viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M12 20.4 4.8 13.7a4.9 4.9 0 0 1 6.9-7l.3.3.3-.3a4.9 4.9 0 0 1 6.9 7L12 20.4z" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round"/></svg>`;
  const PLUS_SVG = `<svg width="15" height="15" aria-hidden="true"><use href="#i-plus"/></svg>`;
  const CHECK_SVG = `<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M5 13l4 4L19 7" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"/></svg>`;

  function buildTrackRow(tr) {
    const liked = state.likedIds.has(tr.id), art = el("div", { class: "track-row__art" }, tr.coverUrl ? el("img", { src: tr.coverUrl, alt: "" }) : null);
    if (!tr.coverUrl) art.style.backgroundImage = S.buildStarCoverSvgDataUrl(tr.palette);
    const addBtn = el("button", { type: "button", class: "row-icon-btn", title: "Add to active playlist", html: PLUS_SVG, attrs: { "aria-label": "Add to active playlist" }, onClick: (e) => { e.stopPropagation(); addTrackToActivePlaylist(tr.id); addBtn.classList.add("is-done"); addBtn.innerHTML = CHECK_SVG; setTimeout(() => { addBtn.classList.remove("is-done"); addBtn.innerHTML = PLUS_SVG; }, 1100); } });
    return el("div", { class: `track-row${currentTrack().id === tr.id ? " is-current" : ""}`, onClick: () => playTrackById(tr.id, true) },
      art, el("div", { class: "track-row__info" }, el("div", { class: "track-row__title", text: tr.title }), el("div", { class: "track-row__sub", text: `${tr.artist} · ${tr.album}` })),
      el("span", { class: "track-row__dur tabular", text: tr.durationSec ? formatTime(tr.durationSec) : "--:--" }),
      el("div", { class: "track-row__actions" }, el("button", { type: "button", class: "row-icon-btn", title: "Toggle like", html: HEART_SVG, attrs: { "aria-pressed": liked, "aria-label": liked ? "Unlike track" : "Like track" }, onClick: (e) => { e.stopPropagation(); toggleLike(tr.id); } }), addBtn));
  }

  function renderTrackLists(libraryOnly = false) {
    if (!libraryOnly) { const sh = $("stage-track-list"); if (sh) sh.replaceChildren(...state.tracks.map(buildTrackRow)); }
    const lh = $("library-track-list"); if (!lh) return;
    let list = [...state.tracks];
    const isPl = state.libFilter === "playlist";
    setHidden("playlist-header", !isPl);
    if (state.libFilter === "liked") list = list.filter((tr) => state.likedIds.has(tr.id));
    else if (state.libFilter === "local") list = list.filter((tr) => tr.source === "file");
    else if (isPl) { const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0]; if (pl) setText("active-playlist-title", `${pl.name} (${pl.trackIds.length} tracks)`); list = pl ? pl.trackIds.map(getTrackById) : []; }
    if (state.libQuery.trim() && core) list = core.searchTracks(state.libQuery, list, 0);
    lh.replaceChildren(...(list.length ? list.map(buildTrackRow) : [el("p", { class: "panel-note", style: { padding: "1rem 0.5rem" }, text: "No matching tracks here yet. Drop audio files above or pick another filter." })]));
  }

  function renderPlaylistsSidebar() {
    const host = $("sidebar-playlists");
    if (host) host.replaceChildren(...state.playlists.map((pl) => el("li", null, el("button", {
      type: "button", class: pl.id === state.activePlaylistId && state.libFilter === "playlist" ? "is-active" : "",
      onClick: () => { state.activePlaylistId = pl.id; state.libFilter = "playlist"; setView("library"); syncLibTabs("playlist"); renderTrackLists(); renderPlaylistsSidebar(); },
    }, el("span", { text: pl.name }), el("span", { class: "playlist-nav__count", text: String(pl.trackIds.length) })))));
  }

  function createPlaylistFlow() {
    const name = window.prompt("New playlist name:", `Mix ${state.playlists.length + 1}`);
    if (!name || !name.trim()) return;
    const pl = { id: `pl-${Date.now()}`, name: name.trim(), trackIds: [currentTrack().id] };
    state.playlists.push(pl); state.activePlaylistId = pl.id; savePersistedState(); renderPlaylistsSidebar(); renderTrackLists();
  }

  function toggleLike(id) {
    if (state.connect.active) return sendCmd("toggle_like");
    if (state.likedIds.has(id)) state.likedIds.delete(id); else state.likedIds.add(id);
    savePersistedState(); updateNowPlayingUI(); renderTrackLists();
  }

  /* ---- 11. 10-Band EQ Faders & Bezier Curve ---- */
  function renderEqPresets() {
    const active = EQ_PRESETS.find((p) => p.id === state.eqPresetId);
    setText("quick-eq-summary", state.pureBypass ? "Pure Bypass active · EQ bypassed" : `Preset: ${active ? active.en : "Custom"} · Preamp ${state.eqPreamp} dB`);
    ["eq-presets", "quick-eq-presets"].forEach((id) => {
      const host = $(id);
      if (host) host.replaceChildren(...EQ_PRESETS.map((p) => el("button", { type: "button", class: `preset-btn${state.eqPresetId === p.id ? " is-active" : ""}`, attrs: { role: "radio", "aria-checked": state.eqPresetId === p.id }, text: state.lang === "bn" ? p.bn : p.en, onClick: () => applyEqPreset(p) })));
    });
  }

  const applyEqPreset = (p) => { state.eqEnabled = true; state.eqPresetId = p.id; state.eqBands = [...p.bands]; state.eqPreamp = -Math.max(0, ...p.bands); syncEqUI(); applyDspSettings(); savePersistedState(); };

  const eqHost = $("eq-faders");
  if (eqHost) eqHost.replaceChildren(...EQ_LABELS.map((hz, i) => el("div", { class: "eq-fader-col" },
    el("span", { class: "eq-fader-db tabular", id: `eq-db-${i}` }),
    el("div", { class: "eq-fader-wrap" }, el("input", { type: "range", min: "-12", max: "12", step: "1", id: `eq-slider-${i}`, attrs: { "aria-label": `${hz} Hz band gain` }, onInput: (e) => { state.eqEnabled = true; state.eqPresetId = "custom"; state.eqBands[i] = Number(e.target.value); syncEqUI(); applyDspSettings(); savePersistedState(); } })),
    el("span", { class: "eq-fader-hz tabular", text: hz }))));

  function syncEqUI() {
    [["eq-enabled", state.eqEnabled], ["dsp-spatial", state.spatialEnabled], ["dsp-warmth", state.warmthEnabled], ["eq-limiter", state.eqLimiter]].forEach(([id, v]) => { const n = $(id); if (n) n.checked = v; });
    const pre = $("eq-preamp-slider"); if (pre) pre.value = String(state.eqPreamp);
    setText("eq-preamp-val", `${state.eqPreamp > 0 ? "+" : ""}${state.eqPreamp} dB`);
    state.eqBands.forEach((v, i) => { const sl = $(`eq-slider-${i}`); if (sl) sl.value = String(v); setText(`eq-db-${i}`, v > 0 ? `+${v}` : String(v)); });
    renderEqPresets(); drawEqCurve();
  }

  function drawEqCurve() {
    const c = $("eq-curve-canvas"); if (!c) return;
    const ctx = c.getContext("2d"), w = c.width, h = c.height, active = state.eqEnabled && !state.pureBypass;
    const accent = getCssVar("--accent"), bright = active ? getCssVar("--accent-bright") : "#34D399", stepX = (w - 56) / (state.eqBands.length - 1);
    const pts = state.eqBands.map((db, i) => ({ x: 28 + i * stepX, y: h / 2 - (active ? db : 0) * ((h - 28) / 24) }));
    const trace = () => { for (let i = 0; i < pts.length - 1; i += 1) ctx.quadraticCurveTo(pts[i].x, pts[i].y, (pts[i].x + pts[i + 1].x) * 0.5, (pts[i].y + pts[i + 1].y) * 0.5); ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y); };
    ctx.clearRect(0, 0, w, h); ctx.strokeStyle = "rgba(255,255,255,0.12)"; ctx.lineWidth = 1; ctx.beginPath(); ctx.moveTo(0, h / 2); ctx.lineTo(w, h / 2); ctx.stroke();
    ctx.beginPath(); ctx.moveTo(pts[0].x, h); ctx.lineTo(pts[0].x, pts[0].y); trace(); ctx.lineTo(pts[pts.length - 1].x, h); ctx.closePath();
    const g = ctx.createLinearGradient(0, 0, 0, h); g.addColorStop(0, "rgba(255,255,255,0.2)"); g.addColorStop(1, "rgba(255,255,255,0)");
    ctx.fillStyle = g; ctx.fill();
    ctx.beginPath(); ctx.moveTo(pts[0].x, pts[0].y); trace(); ctx.strokeStyle = bright; ctx.lineWidth = 2.5; ctx.stroke();
    pts.forEach((p) => { ctx.fillStyle = "#fff"; ctx.beginPath(); ctx.arc(p.x, p.y, 4, 0, Math.PI * 2); ctx.fill(); ctx.strokeStyle = active ? accent : "#34D399"; ctx.lineWidth = 1.5; ctx.stroke(); });
  }

  /* ---- 12. 10-Foot Living Cinema Mode & Command Palette ---- */
  const cmdModal = $("cmd-modal"), cmdInput = $("cmd-input"), cmdResults = $("cmd-results"), cinemaOverlay = $("cinema-overlay");
  let cinemaHudTimer = null, cmdList = [], cmdFocusIdx = 0;

  function wakeCinemaHud() {
    if (!cinemaOverlay || cinemaOverlay.hidden) return;
    cinemaOverlay.classList.remove("is-hud-hidden");
    if (cinemaHudTimer) clearTimeout(cinemaHudTimer);
    cinemaHudTimer = setTimeout(() => { if (cinemaOverlay && !cinemaOverlay.hidden) cinemaOverlay.classList.add("is-hud-hidden"); }, 5000);
  }

  function toggleCinema(force) {
    if (!cinemaOverlay) return;
    closeAllPopovers();
    const open = typeof force === "boolean" ? force : cinemaOverlay.hidden;
    cinemaOverlay.hidden = !open; document.body.classList.toggle("is-cinema", open);
    if (shaderEngine) shaderEngine.setCinema(open);
    toggleCls("dock-btn-cinema", "is-active", open);
    if (open) { closeAllModals(); highlightActiveLyrics(true); wakeCinemaHud(); }
    else if (cinemaHudTimer) { clearTimeout(cinemaHudTimer); cinemaHudTimer = null; cinemaOverlay.classList.remove("is-hud-hidden"); }
  }
  if (cinemaOverlay) ["mousemove", "mousedown", "touchstart", "keydown"].forEach((ev) => cinemaOverlay.addEventListener(ev, wakeCinemaHud, { passive: true }));

  const buildCommands = () => [
    [state.isPlaying ? "Pause playback" : "Play current track", "Playback", togglePlay],
    ["Next track (AutoMix if armed)", "Playback", () => playNext(false)], ["Previous track", "Playback", playPrev],
    ["Open 5-Node Photon Signal Path", "Audio", openSignalPathModal],
    [state.pureBypass ? "Disable Pure Bypass (Resume DSP)" : "Enable 1-Tap Pure Bypass", "Audio", () => setPureBypass(!state.pureBypass)],
    ["Open 4-Style Lyrics Poster Studio", "Studio", openPosterModal], ["Open Zero-Cloud Taste DNA Replay", "Replay", openTasteDnaModal],
    ["Open 10-Foot Living Cinema Mode (C)", "View", () => toggleCinema(true)],
    ...[["Now Playing", "stage"], ["Library", "library"], ["10-Band Equalizer", "eq"], ["Connect & Settings", "connect"]].map(([l, v]) => [`Go to ${l}`, "View", () => setView(v)]),
    ["Fetch LRCLIB synced lyrics", "Lyrics", fetchLrclibForCurrent], ["Export Sitara Backup JSON", "Backup", exportSitaraBackup],
    ["Toggle Pure Black AMOLED", "Theme", () => { state.amoled = !state.amoled; savePersistedState(); applyTheme(); }],
    [state.lang === "en" ? "Switch language to Bangla" : "Switch language to English", "Language", () => { state.lang = state.lang === "en" ? "bn" : "en"; savePersistedState(); applyTheme(); }],
    ...state.tracks.map((tr) => [`Play ${tr.title} (${tr.artist})`, "Track", () => playTrackById(tr.id)]),
    ...PALETTES.map((p) => [`Palette: ${p.en}`, "Palette", () => { state.palette = p.id; savePersistedState(); applyTheme(); }]),
    ...EQ_PRESETS.map((eq) => [`EQ Preset: ${eq.en}`, "EQ", () => applyEqPreset(eq)]),
  ].map(([label, kind, run]) => ({ label, kind, run }));

  function renderCmdResults(query) {
    if (!cmdResults) return;
    const q = (query || "").trim().toLowerCase();
    cmdList = buildCommands().filter((it) => !q || it.label.toLowerCase().includes(q) || it.kind.toLowerCase().includes(q));
    cmdFocusIdx = 0;
    cmdResults.replaceChildren(...cmdList.slice(0, 14).map((it, i) => el("button", { type: "button", class: `cmd-row${i === 0 ? " is-focused" : ""}`, onClick: () => { setHidden("cmd-modal", true); it.run(); } }, el("span", { text: it.label }), el("span", { class: "cmd-row__kind", text: it.kind }))));
  }

  const openCmdPalette = () => { if (!cmdModal || !cmdInput) return; openModal("cmd-modal", () => { cmdInput.value = ""; renderCmdResults(""); }); cmdInput.focus(); };
  if (cmdInput) {
    cmdInput.addEventListener("input", () => renderCmdResults(cmdInput.value));
    cmdInput.addEventListener("keydown", (e) => {
      const rows = cmdResults ? $$(".cmd-row", cmdResults) : [];
      if (!rows.length) return;
      if (e.key === "ArrowDown") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx + 1) % rows.length; }
      else if (e.key === "ArrowUp") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx - 1 + rows.length) % rows.length; }
      else if (e.key === "Enter") { e.preventDefault(); if (cmdList[cmdFocusIdx]) { setHidden("cmd-modal", true); cmdList[cmdFocusIdx].run(); } return; }
      rows.forEach((r, i) => r.classList.toggle("is-focused", i === cmdFocusIdx));
    });
  }

  const syncShuffleUI = () => { const b = $("dock-shuffle"); if (b) b.setAttribute("aria-pressed", String(state.shuffle)); };
  const toggleShuffle = () => { if (state.connect.active) return sendCmd("toggle_shuffle"); state.shuffle = !state.shuffle; syncShuffleUI(); };
  const syncRepeatUI = () => { const b = $("dock-repeat"); if (b) { b.classList.toggle("is-active", state.repeat !== "off"); b.setAttribute("aria-label", `Repeat ${state.repeat}`); b.title = `Repeat: ${state.repeat} (R)`; } };
  const cycleRepeat = () => { if (state.connect.active) return sendCmd("cycle_repeat"); state.repeat = ["off", "all", "one"][(["off", "all", "one"].indexOf(state.repeat) + 1) % 3]; syncRepeatUI(); };

  const KEY_MAP = { s: toggleShuffle, r: cycleRepeat, l: () => { setDrawerOpen(true); setDrawerTab("lyrics"); }, e: () => setView("eq"), c: toggleCinema, f: toggleCinema, p: () => setPureBypass(!state.pureBypass) };
  document.addEventListener("keydown", (e) => {
    const tag = (e.target && e.target.tagName) || "";
    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") { e.preventDefault(); return cmdModal && cmdModal.hidden ? openCmdPalette() : setHidden("cmd-modal", true); }
    if (e.key === "Escape") { closeAllPopovers(); closeAllModals(); return toggleCinema(false); }
    if (tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT") return;
    if (e.code === "Space") { e.preventDefault(); togglePlay(); }
    else if (e.key === "ArrowRight") { e.preventDefault(); playNext(false); }
    else if (e.key === "ArrowLeft") { e.preventDefault(); playPrev(); }
    else if (KEY_MAP[e.key.toLowerCase()]) KEY_MAP[e.key.toLowerCase()]();
  });

  /* ---- 13. 3D Sleeve Tilt & Declarative Table-Driven Event Wiring ---- */
  const stageCoverWrap = $("stage-cover-wrap");
  if (stageCoverWrap) {
    stageCoverWrap.addEventListener("mousemove", (e) => {
      if (isReducedMotion()) return;
      const r = stageCoverWrap.getBoundingClientRect(), nx = (e.clientX - r.left) / r.width, ny = (e.clientY - r.top) / r.height;
      stageCoverWrap.classList.add("is-tilting");
      [["--tilt-x", `${((0.5 - ny) * 12).toFixed(2)}deg`], ["--tilt-y", `${((nx - 0.5) * 12).toFixed(2)}deg`], ["--glare-x", `${(nx * 100).toFixed(1)}%`], ["--glare-y", `${(ny * 100).toFixed(1)}%`]].forEach(([k, v]) => stageCoverWrap.style.setProperty(k, v));
    });
    stageCoverWrap.addEventListener("mouseleave", () => { stageCoverWrap.classList.remove("is-tilting"); stageCoverWrap.style.setProperty("--tilt-x", "0deg"); stageCoverWrap.style.setProperty("--tilt-y", "0deg"); });
  }

  const syncLibTabs = bindRadioGroup("[data-lib-filter]", "libFilter", (f) => { state.libFilter = f; renderTrackLists(); renderPlaylistsSidebar(); }, "aria-selected");
  const syncVisBtns = bindRadioGroup("[data-vis-mode]", "visMode", (m) => { state.visMode = m; toggleCls("studio-visualizer", "is-active", m !== "off"); });
  const syncLangBtns = bindRadioGroup("[data-set-lang]", "setLang", (l) => { state.lang = l; savePersistedState(); applyTheme(); });
  bindRadioGroup("[data-poster-style]", "posterStyle", (v) => { posterState.style = v; refreshPosterPreview(); });
  bindRadioGroup("[data-poster-ratio]", "posterRatio", (v) => { posterState.ratio = v; refreshPosterPreview(); });

  const setLyricsOffset = (ms) => { state.lyricsOffsetMs = Math.max(-5000, Math.min(5000, ms)); setText("offset-reset", `${state.lyricsOffsetMs >= 0 ? "+" : ""}${(state.lyricsOffsetMs / 1000).toFixed(1)}s`); savePersistedState(); highlightActiveLyrics(); };
  const volInput = $("dock-volume"), volTrack = $("dock-vol-track");
  const syncVolumeUI = () => { const eff = state.muted ? 0 : state.volume; if (volInput) volInput.value = String(Math.round(eff * 100)); if (volTrack) volTrack.style.setProperty("--progress", eff.toFixed(3)); };
  syncVolumeUI();

  const mapIds = (ids, fn) => ids.map((id) => [id, fn]);
  bindClicks([
    ...mapIds(["btn-cmd-open", "btn-mobile-cmd"], openCmdPalette),
    ...mapIds(["btn-cinema", "btn-stage-cinema", "dock-btn-cinema"], () => toggleCinema(true)),
    ...mapIds(["btn-signal-pill", "dock-btn-signal", "side-btn-signal"], openSignalPathModal),
    ...mapIds(["dock-btn-poster", "side-btn-poster", "btn-stage-poster", "btn-lyrics-poster"], openPosterModal),
    ...mapIds(["dock-btn-dna", "side-btn-dna", "btn-stage-dna"], openTasteDnaModal),
    ...mapIds(["btn-new-playlist", "btn-create-playlist-inline"], createPlaylistFlow),
    ...mapIds(["dock-play", "cinema-play"], togglePlay), ...mapIds(["dock-prev", "cinema-prev"], playPrev), ...mapIds(["dock-next", "cinema-next"], () => playNext(false)),
    ["btn-drawer-toggle", () => setDrawerOpen(!state.drawerOpen)], ["btn-drawer-close", () => setDrawerOpen(false)],
    ["btn-cinema-close", () => toggleCinema(false)], ["cinema-signal-btn", () => { toggleCinema(false); openSignalPathModal(); }], ["cinema-poster-btn", () => { toggleCinema(false); openPosterModal(); }],
    ["btn-eq-exit-pure", () => setPureBypass(false)], ["dock-btn-eq", () => setView(state.view === "eq" ? "stage" : "eq")],
    ["dock-track-btn", () => setView("stage")], ["btn-inline-lyric", () => { setDrawerOpen(true); setDrawerTab("lyrics"); }],
    ["dock-shuffle", toggleShuffle], ["dock-repeat", cycleRepeat], ["btn-lrclib", fetchLrclibForCurrent], ["btn-backup-export", exportSitaraBackup], ["btn-disconnect", disconnectLan],
    ["btn-automix-pill", () => { state.automixSec = state.automixSec > 0 ? 0 : 6; savePersistedState(); syncAutomixUI(); updateSignalIndicators(); }],
    ["btn-stage-like", () => toggleLike(currentTrack().id)], ["btn-stage-add-pl", () => { addTrackToActivePlaylist(currentTrack().id); closeAllPopovers(); }],
    ["btn-sleep-extend", () => { state.sleepEndAt = Math.max(Date.now(), state.sleepEndAt) + 300000; if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.06); updateSleepUI(); }],
    ["btn-poster-download", async () => { if (!window.SitaraPoster) return; const ok = await window.SitaraPoster.exportLyricsPoster(buildPosterPayload()); setText("poster-status", ok ? `Exported crisp ${posterState.ratio === "9:16" ? "1080×1920" : "1080×1350"} PNG.` : "Could not export PNG."); }],
    ["btn-dna-export", async () => { if (window.SitaraPoster) setText("dna-status", (await window.SitaraPoster.exportTasteDnaPoster(computeTasteDnaReport())) ? "Exported 1080×1920 Replay PNG." : "Export failed."); }],
    ["btn-dna-reset", () => { tasteDna = emptyDna(); saveTasteDna(); renderTasteDnaModal(); setText("dna-status", "Local Taste DNA cleared."); }],
    ["eq-reset", () => applyEqPreset(EQ_PRESETS[0])], ["btn-open-full-eq", () => setView("eq")],
    ["offset-minus", () => setLyricsOffset(state.lyricsOffsetMs - 500)], ["offset-reset", () => setLyricsOffset(0)], ["offset-plus", () => setLyricsOffset(state.lyricsOffsetMs + 500)],
    ["btn-queue-shuffle", () => { const tail = state.queue.slice(state.currentIdx + 1); for (let i = tail.length - 1; i > 0; i -= 1) { const j = Math.floor(Math.random() * (i + 1)); [tail[i], tail[j]] = [tail[j], tail[i]]; } state.queue = state.queue.slice(0, state.currentIdx + 1).concat(tail); renderQueueUI(); }],
    ["dock-mute", () => { if (!state.muted) { state.preMuteVolume = Math.max(0.15, state.volume); state.muted = true; } else { state.muted = false; state.volume = state.preMuteVolume || 0.8; } syncVolumeUI(); applyDspSettings(); }],
  ]);

  bindChanges([
    ["file-picker", (t) => { handleFiles(t.files); t.value = ""; }],
    ["backup-import-input", (t) => { if (t.files && t.files[0]) importSitaraBackup(t.files[0]); t.value = ""; }],
    ["select-sleep", (t) => { state.sleepMode = String(t.value); if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.08); state.sleepEndAt = t.value === "0" || t.value === "end" ? 0 : Date.now() + Number(t.value) * 60000; updateSleepUI(); }],
    ["select-automix", (t) => { state.automixSec = Number(t.value) || 0; savePersistedState(); syncAutomixUI(); updateSignalIndicators(); }],
    ["toggle-pure-bypass", (t) => setPureBypass(t.checked)],
    ["select-speed", (t) => { state.speed = Number(t.value) || 1; audioDecks.forEach((d) => { if (d) d.playbackRate = state.speed; }); applyDspSettings(); }],
    ["lyrics-translit", (t) => { state.showTranslit = t.checked; renderLyricsUI(); }],
    ["poster-show-rom", (t) => { posterState.showRom = t.checked; refreshPosterPreview(); }],
    ["toggle-amoled", (t) => { state.amoled = t.checked; savePersistedState(); applyTheme(); }],
    ...[["eq-enabled", "eqEnabled"], ["dsp-spatial", "spatialEnabled"], ["dsp-warmth", "warmthEnabled"], ["eq-limiter", "eqLimiter"]].map(([id, prop]) => [id, (t) => { state[prop] = t.checked; applyDspSettings(); savePersistedState(); }]),
  ]);

  bindRanges([
    ...mapIds(["dock-scrubber", "cinema-scrubber"], (t) => seekTo((Number(t.value) / 1000) * (currentTrack().durationSec || 1))),
    ["library-search", (t) => { state.libQuery = t.value; renderTrackLists(true); }],
    ["eq-preamp-slider", (t) => { state.eqPreamp = Number(t.value); state.eqPresetId = "custom"; syncEqUI(); applyDspSettings(); savePersistedState(); }],
    ["dock-volume", (t) => { state.volume = Number(t.value) / 100; state.muted = state.volume <= 0.001; syncVolumeUI(); applyDspSettings(); savePersistedState(); }],
  ]);

  /* ---- 14. Ambient Visualizer, Boot & Main 60fps Loop ---- */
  function drawAmbientVisualizer(timeSec, energy) {
    if (!visCtx || !visCanvas || state.visMode === "off" || state.amoled) return;
    const w = visCanvas.width, h = visCanvas.height, bins = dsp.freqData;
    visCtx.clearRect(0, 0, w, h);
    if (state.visMode === "bars") {
      const n = 48, barW = (w - 160 - 10 * (n - 1)) / n;
      visCtx.fillStyle = "rgba(255,255,255,0.22)";
      for (let i = 0; i < n; i += 1) {
        const val = state.isPlaying && bins ? Math.max(0.06, bins[i % bins.length] / 255) : 0.08 + 0.04 * Math.sin(timeSec * 1.4 + i * 0.35), bh = Math.max(12, val * h * 0.42);
        visCtx.beginPath(); visCtx.roundRect(80 + i * (barW + 10), h - 48 - bh, barW, bh, barW * 0.5); visCtx.fill();
      }
      return;
    }
    visCtx.save(); visCtx.translate(w * 0.5, h * 0.48); visCtx.rotate((-18 * Math.PI) / 180);
    const rx = Math.min(w * 0.36, 460) * (1 + energy * 0.06), ry = rx * 0.28;
    visCtx.strokeStyle = "rgba(255,255,255,0.22)"; visCtx.lineWidth = 1.6;
    visCtx.beginPath(); visCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2); visCtx.stroke();
    for (let i = 0; i < 36; i += 1) {
      const a = (i / 36) * Math.PI * 2 + (isReducedMotion() ? 0 : timeSec * 0.14), amp = state.isPlaying && bins ? bins[i % bins.length] / 255 : 0.08;
      visCtx.strokeStyle = `rgba(255,255,255,${(0.12 + amp * 0.35).toFixed(3)})`; visCtx.lineWidth = 1.8;
      visCtx.beginPath(); visCtx.moveTo(Math.cos(a) * rx, Math.sin(a) * ry); visCtx.lineTo(Math.cos(a) * (rx + 12 + amp * 42), Math.sin(a) * (ry + 5 + amp * 20)); visCtx.stroke();
    }
    visCtx.restore();
  }

  applyTheme(); syncEqUI(); syncAutomixUI(); setLyricsOffset(state.lyricsOffsetMs); renderPlaylistsSidebar();
  syncVisBtns("off"); toggleCls("studio-visualizer", "is-active", false); loadCurrentTrack(false, 19, true);
  const hashView = window.location.hash.replace("#", "");
  if (["stage", "library", "eq", "connect"].includes(hashView)) setView(hashView);

  let lastCssEnergy = -1, rafId = 0;
  function tick(nowMs) {
    const tr = currentTrack();
    if (state.isPlaying && !state.connect.active) {
      const dt = dsp.lastTick ? Math.min(0.25, (nowMs - dsp.lastTick) / 1000) : 0;
      dsp.lastTick = nowMs; recordDnaListenTick(tr, dt);
      const isFile = tr.source === "file", d = isFile ? activeAudioEl() : null;
      if (isFile && d) state.positionSec = d.currentTime || 0; else if (!isFile) state.positionSec += dt * state.speed;
      const rem = (tr.durationSec || 0) - state.positionSec;
      const canMix = state.automixSec > 0 && !dsp.mix.active && state.repeat !== "one" && state.sleepMode !== "end" && (!isFile || tr.durationSec > state.automixSec + 3) && rem <= state.automixSec && rem > 0.35;
      if (canMix) { const ni = resolveNextIndex(true); if (ni !== -1 && ni !== state.currentIdx) startEqualPowerCrossfade(ni); }
      else if (!isFile && state.positionSec >= tr.durationSec) playNext(true);
      else {
        if (!isFile && (!dsp.lastStep || nowMs - dsp.lastStep >= (60 / (tr.bpm * state.speed) / 2) * 1000)) { dsp.lastStep = nowMs; S.triggerSynthStep(dsp.ctx, dsp.deckGains[dsp.activeDeck] || dsp.bus, tr, dsp.stepIdx++, state.speed); }
        updateTimeReadouts();
      }
    }
    tickAutomix(nowMs); tickSleepTimer();
    let energy = 0;
    if (state.isPlaying && dsp.analyser && dsp.freqData) { dsp.analyser.getByteFrequencyData(dsp.freqData); for (let i = 0; i < 24; i += 1) energy += dsp.freqData[i]; energy /= 24 * 255; }
    if (Math.abs(energy - lastCssEnergy) >= 0.002) { lastCssEnergy = energy; document.documentElement.style.setProperty("--audio-energy", energy.toFixed(3)); }
    if (shaderEngine) shaderEngine.render(nowMs, energy);
    drawAmbientVisualizer(nowMs * 0.001, energy); drawCover(coverCanvas, coverCtx, tr, energy);
    if (cinemaOverlay && !cinemaOverlay.hidden) drawCover(cinemaCoverCanvas, cinemaCoverCtx, tr, energy);
    rafId = requestAnimationFrame(tick);
  }
  rafId = requestAnimationFrame(tick);

  window.addEventListener("beforeunload", () => {
    if (rafId) cancelAnimationFrame(rafId);
    disconnectLan();
    if (shaderEngine && typeof shaderEngine.dispose === "function") shaderEngine.dispose();
    state.tracks.forEach((tr) => { if (tr.objectUrl && tr.objectUrl.startsWith("blob:")) URL.revokeObjectURL(tr.objectUrl); if (tr.coverUrl && tr.coverUrl.startsWith("blob:")) URL.revokeObjectURL(tr.coverUrl); });
  });
})();
