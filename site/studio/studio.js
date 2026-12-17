/* Sitara Web Studio v6.0 Runtime: Separated Home & Now Playing, Hardware EQ, Auto-Collapsing Drawer & Carbon Cinema */
(() => {
  "use strict";

  const S = window.SitaraShared;
  const { $, $$, el, setText, setHidden, toggleCls, bindClicks, bindChanges, bindRanges, renderSeg, fillSelect, buildEqBands, renderSignalList, drawLogEqCurve, formatTime, isReducedMotion, PALETTES, EQ_LABELS, EQ_PRESETS, AUTOEQ_PROFILES, isRtlText, trackHasNonLatin, transliterateText, camelotDistance, coverSrc } = S;
  const core = window.SitaraCore || null, dspEngine = core?.createDspEngine?.(256, 24) || null;
  core?.initWasm?.().then(() => { rebuildTrackSearchIndex(); renderTrackLists(true); updateSignalIndicators(); }).catch(() => {});
  if ("serviceWorker" in navigator) window.addEventListener("load", () => navigator.serviceWorker.register("./sw.js").catch(() => {}));

  const sprite = $("sitara-sprite");
  if (sprite) {
    const p = (d, sw = 1.85) => `<path d="${d}" fill="none" stroke="currentColor" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round"/>`;
    sprite.innerHTML = [
      ["brand", "20 20 68 68", `<path d="M 27.22,63.75 A 28.50,28.50 0 0,1 71.55,31.54 L 65.70,39.03 A 19.00,19.00 0 0,0 36.15,60.50 Z" fill="currentColor"/><path d="M 80.78,44.25 A 28.50,28.50 0 0,1 36.45,76.46 L 42.30,68.97 A 19.00,19.00 0 0,0 71.85,47.50 Z" fill="currentColor"/><circle cx="54" cy="54" r="8" fill="currentColor"/>`],
      ["search", 0, `<circle cx="11" cy="11" r="6.5" fill="none" stroke="currentColor" stroke-width="1.9"/>${p("M19.5 19.5l-3.6-3.6", 1.9)}`],
      ["home", 0, p("M3.5 10.5 12 3.8l8.5 6.7V20a1 1 0 0 1-1 1h-5v-6h-5v6h-5a1 1 0 0 1-1-1z", 1.8)],
      ["stage", 0, `<circle cx="12" cy="12" r="8.5" fill="none" stroke="currentColor" stroke-width="1.8"/><path d="M10.2 8.7a.7.7 0 0 1 1-.6l5.2 3.3a.7.7 0 0 1 0 1.2l-5.2 3.3a.7.7 0 0 1-1-.6V8.7z" fill="currentColor"/>`],
      ["library", 0, p("M4 6.5h16M4 12h16M4 17.5h11", 1.8)],
      ["eq", 0, `${p("M5 19V9M12 19V5M19 19v-7")}<circle cx="5" cy="9" r="2.1" fill="currentColor"/><circle cx="12" cy="5" r="2.1" fill="currentColor"/><circle cx="19" cy="12" r="2.1" fill="currentColor"/>`],
      ["connect", 0, `${p("M4 7h16M4 12h16M4 17h16", 1.8)}<circle cx="9" cy="7" r="2" fill="currentColor"/><circle cx="15" cy="12" r="2" fill="currentColor"/><circle cx="10" cy="17" r="2" fill="currentColor"/>`],
      ["signal", 0, `${p("M12 3v18M12 6l4 2.5M12 12l-4 2.5", 1.8)}<circle cx="12" cy="5" r="2" fill="currentColor"/><circle cx="12" cy="12" r="2" fill="currentColor"/><circle cx="12" cy="19" r="2" fill="currentColor"/>`],
      ["poster", 0, `<rect x="4" y="3.5" width="16" height="17" rx="3" fill="none" stroke="currentColor" stroke-width="1.8"/>${p("M8 9h8M8 13h5M8 17h7", 1.8)}`],
      ["dna", 0, `<circle cx="12" cy="12" r="7.5" fill="none" stroke="currentColor" stroke-width="1.8"/><ellipse cx="12" cy="12" rx="10" ry="3.5" transform="rotate(-24 12 12)" fill="none" stroke="currentColor" stroke-width="1.5"/>`],
      ["tv", 0, `<rect x="3" y="4.5" width="18" height="12.5" rx="2.2" fill="none" stroke="currentColor" stroke-width="1.8"/>${p("M8.5 20h7", 1.8)}`],
      ["plus", 0, p("M12 5v14M5 12h14", 2)],
      ["upload", 0, p("M12 16V4m0 0-4 4m4-4 4 4M4 17v2a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-2", 1.85)],
      ["cinema", 0, p("M4 9V5h4M20 9V5h-4M4 15v4h4M20 15v4h-4")],
      ["lyrics", 0, p("M5 7h14M5 12h10M5 17h12")],
      ["more", 0, `<circle cx="6" cy="12" r="1.7" fill="currentColor"/><circle cx="12" cy="12" r="1.7" fill="currentColor"/><circle cx="18" cy="12" r="1.7" fill="currentColor"/>`],
      ["close", 0, p("M6 6l12 12M18 6L6 18", 2)],
      ["refresh", 0, p("M21 12a9 9 0 1 1-2.64-6.36M21 4v5h-5")],
      ["shuffle", 0, p("M16 3h5v5M4 20 21 3M21 16v5h-5M15 15l6 6M4 4l5 5")],
      ["prev", 0, `<path d="M5.5 6.2a1.1 1.1 0 0 1 2.2 0v11.6a1.1 1.1 0 0 1-2.2 0V6.2zm4.2 6.6a1.1 1.1 0 0 1 0-1.8l8-5.2a1.1 1.1 0 0 1 1.7.9v10.6a1.1 1.1 0 0 1-1.7.9l-8-5.4z" fill="currentColor"/>`],
      ["play", 0, `<path d="M7 4.9a1.4 1.4 0 0 1 2.1-1.2l11.6 7a1.4 1.4 0 0 1 0 2.4l-11.6 7A1.4 1.4 0 0 1 7 18.9V4.9z" fill="currentColor"/>`],
      ["pause", 0, `<rect x="5.5" y="4.5" width="4.5" height="15" rx="1.6" fill="currentColor"/><rect x="14" y="4.5" width="4.5" height="15" rx="1.6" fill="currentColor"/>`],
      ["next", 0, `<path d="M16.3 6.2a1.1 1.1 0 0 1 2.2 0v11.6a1.1 1.1 0 0 1-2.2 0V6.2zm-2 4.8a1.1 1.1 0 0 1 0 1.8l-8 5.4a1.1 1.1 0 0 1-1.7-.9V6.7a1.1 1.1 0 0 1 1.7-.9l8 5.2z" fill="currentColor"/>`],
      ["repeat", 0, p("M17 2l4 4-4 4M3 11V9a4 4 0 0 1 4-4h14M7 22l-4-4 4-4M21 13v2a4 4 0 0 1-4 4H3")],
      ["vol", 0, p("M11 5L6 9H2v6h4l5 4V5zM15.5 8.5a5 5 0 0 1 0 7M18.5 5.5a9 9 0 0 1 0 13", 1.8)],
    ].map(([id, vb, body]) => `<symbol id="i-${id}" viewBox="${vb || "0 0 24 24"}">${body}</symbol>`).join("");
  }

  const EN_I18N = {}, BN_I18N = Object.fromEntries(
    ("navHome:হোম|navHomeShort:হোম|navStage:এখন চলছে|navStageShort:চলছে|navLibrary:লাইব্রেরি|navEq:ইকুয়ালাইজার|navEqShort:ইকিউ|navConnect:সেটিংস|navSettingsShort:সেটিংস|"
      + "sideSignal:সিগন্যাল পথ|sidePoster:পোস্টার স্টুডিও|sideDna:টেস্ট ডিএনএ|sideTv:স্মার্ট টিভি মোড|"
      + "playlistsTitle:প্লেলিস্ট|addFiles:অডিও যোগ করুন|cinemaBtn:সিনেমা|cinemaBtnFull:সিনেমা মোড|drawerBtn:লিরিকস|ambientVisLabel:ভিজ্যুয়ালাইজার|visOff:বন্ধ|visOrbital:কক্ষপথ|visBars:স্পেকট্রাম|"
      + "speedLabel:গতি|sleepLabel:স্লিপ টাইমার|automixLabel:অটোমিক্স|sponsorSkip:SponsorBlock স্কিপ|sleepExtend:+৫ মিনিট টাইমার|addToPlaylist:প্লেলিস্টে যোগ|posterModalTitle:লিরিকস পোস্টার স্টুডিও|dnaReplay:টেস্ট ডিএনএ রিপ্লে|"
      + "featuredSession:নির্বাচিত সেশন|playSession:এখনই শুনুন|openStage:লিসেনিং রুম খুলুন|editorialAlbums:নির্বাচিত অ্যালবাম|quickQueueHeading:কুইক পিকস|importLocalShort:ফাইল বেছে নিন|"
      + "dropTitle:অডিও বা LRC ফাইল এখানে ছাড়ুন|dropSub:সব অডিও ব্রাউজারে চলে।|chooseFiles:ফাইল বেছে নিন|libAll:সব গান|libLiked:পছন্দ|libLocal:লোকাল|libPlaylists:প্লেলিস্ট|newPlaylist:নতুন প্লেলিস্ট|"
      + "pureNotice:পিওর ডাইরেক্ট চালু আছে। ইকিউ, AutoEQ, ভোকাল কাট, ক্রসফিড, স্পেশাল ও লিমিটার বাইপাস করা হয়েছে।|enableDsp:DSP চালু করুন|"
      + "eqPresetLabel:প্রিসেট|eqAutoeqLabel:AutoEQ টার্গেট|eqEnable:১০-ব্যান্ড ইকিউ|dspSpatial:স্পেশাল|dspWarmth:উষ্ণতা|eqLimiter:লিমিটার|dspPureDirect:পিওর ডাইরেক্ট|preampLabel:প্রিঅ্যাম্প|resetBtn:ফ্ল্যাট|"
      + "connectHeading:Sitara Connect রিমোট|connectDesc:একই ওয়াই-ফাইয়ে ৬-সংখ্যার পিন দিয়ে নিয়ন্ত্রণ করুন।|connectUrlLabel:হোস্ট ঠিকানা|connectPinLabel:৬-সংখ্যার পিন|connectBtn:সংযুক্ত করুন|disconnectBtn:বিচ্ছিন্ন করুন|connectIdle:লোকাল ইঞ্জিন সক্রিয়।|"
      + "jamHeading:LAN জ্যাম সেশন|jamDesc:একই নেটওয়ার্কে ট্যাব, স্টুডিও বা স্মার্ট টিভির মধ্যে কিউ ও প্লেব্যাক সিঙ্ক করুন।|jamRoomCode:রুম কোড|jamHost:হোস্ট করুন|jamJoin:যোগ দিন|jamLeave:বের হন|jamIdle:জ্যাম নিষ্ক্রিয়।|"
      + "backupHeading:লাইব্রেরি ব্যাকআপ (JSON)|backupDesc:ব্যাকআপ এক্সপোর্ট ও রিস্টোর করুন।|exportBackup:ব্যাকআপ এক্সপোর্ট|importBackup:ব্যাকআপ রিস্টোর|"
      + "appearHeading:থিম, ম্যাটেরিয়াল ও ভাষা|appearDesc:থিম, ম্যাটেরিয়াল, প্যালেট ও ভাষা বেছে নিন।|themeDark:কার্বন ডার্ক|themeLight:আর্কাইভাল পেপার|matGlass:অপটিক্যাল গ্লাস|matMinimal:স্টুডিও মিনিমাল|matOled:পিওর OLED|"
      + "tabLyrics:লিরিকস|tabQueue:পরবর্তী গান|tabSing:সিং ও ডিজে|translitToggle:অফলাইন লিপ্যন্তর|lrclibBtn:LRCLIB আনুন|shareLyricsPoster:লিরিকস পোস্টার শেয়ার|timingLabel:টাইমিং|shuffleRemaining:এলোমেলো|"
      + "singHeading:Sitara সিং ভোকাল ফেডার|singDesc:১৮০ Hz-এর নিচের বেজ অটুট রেখে ভোকাল কমায়।|abLoopHeading:A–B প্র্যাকটিস লুপ|abSetA:বিন্দু A|abSetB:বিন্দু B|abClear:মুছুন|crossfeedHeading:ক্রসফিড|xfOff:বন্ধ|xfNatural:ন্যাচারাল|xfStudio:স্টুডিও|xfOpen:ওপেন|"
      + "harmonicHeading:হ্যারমনিক মিক্স|harmonicSort:হ্যারমনিক ক্রম|pureBypassTitle:পিওর ডাইরেক্ট বাইপাস|pureBypassSub:ইকিউ, AutoEQ, ভোকাল কাট, ক্রসফিড, স্পেশাল ও লিমিটার বাইপাস করে।|"
      + "posterModalSub:১০৮০×১৩৫০ বা ১০৮০×১৯২০ PNG কার্ড এক্সপোর্ট করুন।|posterStyleLabel:কার্ড ধরন|posterFormatLabel:আকার|posterLinesLabel:১ থেকে ৪টি লাইন বাছুন|includeTranslit:লিপ্যন্তর দেখান|posterDownload:PNG ডাউনলোড|"
      + "dnaModalTitle:জিরো-ক্লাউড টেস্ট ডিএনএ|dnaTopTracks:শীর্ষ গান|dnaCircadian:শোনার সময় ও ইকিউ|dnaExport:৯:১৬ কার্ড এক্সপোর্ট|dnaReset:ইতিহাস মুছুন|cmdFoot:স্পেস প্লে · S শাফল · R রিপিট · L লিরিকস · E ইকিউ · C সিনেমা · P পিওর|posterShort:পোস্টার|exitBtn:বন্ধ")
      .split("|").map((p) => { const i = p.indexOf(":"); return [p.slice(0, i), p.slice(i + 1)]; })
  );
  const tStr = (k) => (state.lang === "bn" ? BN_I18N[k] : EN_I18N[k]) || EN_I18N[k] || k;

  function parseId3v2(buffer) {
    const view = new DataView(buffer), b = new Uint8Array(buffer), meta = { title: "", artist: "", album: "", coverUrl: null };
    if (b.length < 10 || b[0] !== 0x49 || b[1] !== 0x44 || b[2] !== 0x33) return meta;
    const ss = (o) => ((b[o] & 0x7f) << 21) | ((b[o + 1] & 0x7f) << 14) | ((b[o + 2] & 0x7f) << 7) | (b[o + 3] & 0x7f), ver = b[3], limit = Math.min(b.length, 10 + ss(6)), tags = { TIT2: "title", TPE1: "artist", TALB: "album" };
    const dec = (bytes, enc) => { try { const u = enc === 1 || enc === 2, bom = u && bytes.length >= 2 && ((bytes[0] === 0xff && bytes[1] === 0xfe) || (bytes[0] === 0xfe && bytes[1] === 0xff)); return new TextDecoder(u ? (enc === 2 || (bom && bytes[0] === 0xfe) ? "utf-16be" : "utf-16le") : enc === 3 ? "utf-8" : "iso-8859-1").decode(bom ? bytes.slice(2) : bytes).replace(/\0+$/, "").trim(); } catch { return ""; } };
    for (let off = 10; off + 10 < limit; ) {
      const id = String.fromCharCode(b[off], b[off + 1], b[off + 2], b[off + 3]); if (!/^[A-Z0-9]{4}$/.test(id)) break;
      const sz = ver === 4 ? ss(off + 4) : view.getUint32(off + 4, false); if (sz <= 0 || off + 10 + sz > limit) break;
      const p = b.slice(off + 10, off + 10 + sz);
      if (tags[id]) meta[tags[id]] = dec(p.slice(1), p[0]);
      else if (id === "APIC" && !meta.coverUrl && p.length > 16) { let i = 1, mime = ""; while (i < p.length && p[i] !== 0) mime += String.fromCharCode(p[i++]); i += 2; if (p[0] === 1 || p[0] === 2) { while (i + 1 < p.length && (p[i] || p[i + 1])) i += 2; i += 2; } else { while (i < p.length && p[i] !== 0) i += 1; i += 1; } if (i < p.length) meta.coverUrl = URL.createObjectURL(new Blob([p.slice(i)], { type: mime || "image/jpeg" })); }
      off += 10 + sz;
    }
    return meta;
  }

  const STORAGE_KEY = "sitara_web_studio_v6", DNA_KEY = "sitara_taste_dna_v4", initialTracks = S.cloneShowcaseTracks();
  const state = {
    lang: "en", theme: "dark", material: "glass", palette: "sitara", view: "home", visMode: "off", drawerTab: "lyrics",
    drawerOpen: window.innerWidth > 1120, drawerPrefWide: window.innerWidth > 1120,
    tracks: initialTracks, queue: initialTracks.map((t) => t.id), currentIdx: 0,
    likedIds: new Set(["showcase-canal", "showcase-shinya"]),
    playlists: [
      { id: "pl-night", name: "Late Night", trackIds: ["showcase-canal", "showcase-shinya", "showcase-pavilion"] },
      { id: "pl-monsoon", name: "Padma & Courtyard", trackIds: ["showcase-meghla", "showcase-lahore", "showcase-cedar"] },
    ],
    activePlaylistId: "pl-night", libFilter: "all", libQuery: "", history: [], isPlaying: false, positionSec: 0,
    shuffle: false, repeat: "off", speed: 1.0, volume: 0.8, muted: false, preMuteVolume: 0.8,
    pureBypass: false, spatialEnabled: false, warmthEnabled: false, vocalCut: 0, crossfeed: "off", loopA: null, loopB: null,
    automixSec: 6, eqEnabled: true, eqLimiter: true, eqBands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0], eqPreamp: 0, eqPresetId: "flat", autoEqId: "off",
    sponsorBlockEnabled: true, lyricsOffsetMs: 0, showTranslit: true, sleepMode: "0", sleepEndAt: 0,
    connect: { active: false, url: "", pin: "", pollId: null },
  };

  const emptyDna = () => ({ isDemo: false, tracks: {}, buckets: { dawn: 0, day: 0, dusk: 0, midnight: 0 }, pureSeconds: 0, dspSeconds: 0, eqSamples: { bass: 0, mid: 0, treble: 0, count: 0 } });
  let tasteDna = { isDemo: true, tracks: Object.fromEntries(initialTracks.map((tr, i) => [tr.id, { title: tr.title, artist: tr.artist, lang: tr.lang, plays: [31, 24, 18, 21, 16, 12, 11, 9, 8, 7][i] || 8, seconds: [7440, 5880, 4120, 5400, 3980, 3120, 2640, 2340, 2100, 1800][i] || 1800 }])), buckets: { dawn: 12, day: 28, dusk: 44, midnight: 58 }, pureSeconds: 15840, dspSeconds: 19080, eqSamples: { bass: 2.4, mid: 1.1, treble: 1.6, count: 24 } };
  const P_BOOLS = ["eqEnabled", "eqLimiter", "pureBypass", "spatialEnabled", "warmthEnabled", "sponsorBlockEnabled"], P_NUMS = ["eqPreamp", "automixSec", "lyricsOffsetMs", "volume", "vocalCut"];
  const saveTasteDna = () => { try { localStorage.setItem(DNA_KEY, JSON.stringify(tasteDna)); } catch { /* Ignore */ } };
  const getDnaEntry = (tr, plays = 0) => (tasteDna.tracks[tr.id] ||= { title: tr.title, artist: tr.artist, lang: tr.lang || "en", plays, seconds: 0 });
  (function loadPersisted() {
    try {
      const s = JSON.parse(localStorage.getItem(STORAGE_KEY) || "null");
      if (s) {
        if (s.lang === "en" || s.lang === "bn") state.lang = s.lang; if (s.theme === "dark" || s.theme === "light") state.theme = s.theme;
        if (["glass", "minimal", "oled"].includes(s.material)) state.material = s.material; else if (s.amoled === true) state.material = "oled";
        if (["off", "natural", "studio", "open"].includes(s.crossfeed)) state.crossfeed = s.crossfeed; if (PALETTES.some((p) => p.id === s.palette)) state.palette = s.palette;
        if (AUTOEQ_PROFILES?.some((a) => a.id === s.autoEqId)) state.autoEqId = s.autoEqId;
        if (Array.isArray(s.likedIds)) state.likedIds = new Set(s.likedIds); if (Array.isArray(s.playlists) && s.playlists.length) state.playlists = s.playlists;
        if (Array.isArray(s.eqBands) && s.eqBands.length === 10) state.eqBands = s.eqBands;
        P_BOOLS.forEach((k) => { if (typeof s[k] === "boolean") state[k] = s[k]; }); P_NUMS.forEach((k) => { if (typeof s[k] === "number") state[k] = s[k]; });
      }
      const d = JSON.parse(localStorage.getItem(DNA_KEY) || "null"); if (d?.tracks && d?.buckets) tasteDna = d;
    } catch { /* Ignore */ }
  })();
  const savePersistedState = () => { try { const out = { lang: state.lang, theme: state.theme, material: state.material, palette: state.palette, crossfeed: state.crossfeed, autoEqId: state.autoEqId, likedIds: [...state.likedIds], playlists: state.playlists, eqBands: state.eqBands }; [...P_BOOLS, ...P_NUMS].forEach((k) => { out[k] = state[k]; }); localStorage.setItem(STORAGE_KEY, JSON.stringify(out)); } catch { /* Ignore */ } };

  let dnaAccumSec = 0;
  function recordDnaPlay(tr) {
    if (!tr) return; if (tasteDna.isDemo) tasteDna = emptyDna(); const e = getDnaEntry(tr, 0); e.title = tr.title; e.artist = tr.artist; e.plays += 1;
    const h = new Date().getHours(); tasteDna.buckets[h >= 5 && h < 11 ? "dawn" : h >= 11 && h < 17 ? "day" : h >= 17 && h < 22 ? "dusk" : "midnight"] += 1; saveTasteDna();
  }
  function recordDnaListenTick(tr, dt) {
    if (!tr || dt <= 0 || (dnaAccumSec += dt) < 2) return; const chunk = dnaAccumSec; dnaAccumSec = 0; if (tasteDna.isDemo) return;
    getDnaEntry(tr, 1).seconds += chunk; if (state.pureBypass) tasteDna.pureSeconds += chunk; else tasteDna.dspSeconds += chunk;
    const avg = (a, b, c) => (state.eqBands[a] + state.eqBands[b] + state.eqBands[c]) / 3;
    tasteDna.eqSamples.bass += avg(0, 1, 2); tasteDna.eqSamples.mid += avg(4, 5, 6); tasteDna.eqSamples.treble += avg(7, 8, 9); tasteDna.eqSamples.count += 1; saveTasteDna();
  }
  function computeTasteDnaReport() {
    const entries = Object.values(tasteDna.tracks || {}).sort((a, b) => b.plays - a.plays || b.seconds - a.seconds), b = tasteDna.buckets || { dawn: 0, day: 0, dusk: 0, midnight: 0 };
    const topB = Object.keys(b).reduce((best, k) => (b[k] > b[best] ? k : best), "midnight"), chrono = { dawn: "Dawn · 05:00-10:00", day: "Daylight · 11:00-16:00", dusk: "Golden-Hour · 17:00-21:00", midnight: "Nocturnal · 22:00-02:00" };
    const pureSec = tasteDna.pureSeconds || 0, purePct = Math.round((pureSec / Math.max(1, pureSec + (tasteDna.dspSeconds || 0))) * 100), langs = new Set(entries.map((e) => e.lang || "en"));
    const eqs = tasteDna.eqSamples || {}, cnt = Math.max(1, eqs.count || 1), pct = (db) => Math.max(12, Math.min(96, Math.round(50 + db * 4.5))), ab = (eqs.bass || 0) / cnt, am = (eqs.mid || 0) / cnt, at = (eqs.treble || 0) / cnt;
    return { isDemo: Boolean(tasteDna.isDemo), chronotype: chrono[topB], buckets: b, purePct, scriptCount: Math.max(1, langs.size), totalPlays: entries.reduce((s, e) => s + (e.plays || 0), 0), totalMinutes: Math.max(1, Math.round(entries.reduce((s, e) => s + (e.seconds || 0), 0) / 60)), topTracks: entries.slice(0, 4), bassPct: pct(ab), midPct: pct(am), treblePct: pct(at), eqBiasLabel: purePct >= 65 ? "Pure Bit-Clean" : ab >= 2.2 ? "Warm Sub-Bass" : am >= 2 ? "Vocal Clarity" : at >= 2 ? "Crisp Air" : "Balanced Studio", archetype: purePct >= 65 ? "Velvet Audiophile" : langs.size >= 3 ? "Orbital Polyglot" : ab >= 2.5 ? "Bassline Architect" : topB === "dawn" ? "Sunrise Horizon" : topB === "dusk" ? "Monsoon Dreamer" : "Midnight Alchemist", auraColors: currentTrack()?.mesh || ["#2A211E", "#BC866E", "#141213", "#08080A"] };
  }

  /* ---- WebGL2 Shader & Dual-Deck Web Audio DSP ---- */
  const shaderEngine = $("shader-canvas") && window.SitaraShader ? new window.SitaraShader.AmbientShaderEngine($("shader-canvas")) : null;
  const visCanvas = $("studio-visualizer"), visCtx = visCanvas?.getContext("2d"), coverCanvas = $("stage-cover-canvas"), coverCtx = coverCanvas?.getContext("2d"), cinemaCoverCanvas = $("cinema-cover-canvas"), cinemaCoverCtx = cinemaCoverCanvas?.getContext("2d");
  const drawCover = (c, ctx, tr, energy) => { if (ctx && c && !coverSrc(tr)) S.drawProceduralCover(ctx, 0, 0, c.width, tr.palette, energy, performance.now() * 0.0003, tr.coverStyle ?? tr.id); };
  const audioDecks = [$("local-audio-a"), $("local-audio-b")], XF_GAINS = { off: 0, natural: 0.22, studio: 0.34, open: 0.14 };
  const dsp = { ctx: null, mediaSources: [null, null], deckGains: [null, null], activeDeck: 0, bus: null, pureGain: null, dspSendGain: null, preamp: null, filters: [], singMidDry: null, singMidBass: null, singMidUpper: null, xfDryL: null, xfDryR: null, xfWetL: null, xfWetR: null, spatialDry: null, spatialWet: null, warmthDry: null, warmthWet: null, limiter: null, masterGain: null, sleepGain: null, analyser: null, freqData: null, pcmBuf: null, lastTick: 0, lastStep: 0, stepIdx: 0, mix: { active: false, startMs: 0, durationMs: 6000, fromDeck: 0, toDeck: 1, fromTrack: null, fromStepIdx: 0, fromLastStep: 0, toTrack: null, progress: 0 } };

  function initDsp() {
    if (dsp.ctx) return; const AudioCtx = window.AudioContext || window.webkitAudioContext; if (!AudioCtx) return;
    const ctx = new AudioCtx(), bus = ctx.createGain(), masterGain = ctx.createGain(), sleepGain = ctx.createGain(), bq = (t, f, q = 0.707, gain = 0) => { const n = ctx.createBiquadFilter(); n.type = t; n.frequency.value = f; n.Q.value = q; n.gain.value = gain; return n; };
    masterGain.gain.value = state.muted ? 0 : state.volume;
    const { g, pureGain, dspSendGain, preamp, filters, limiter, analyser, eqTail } = S.createDspCore(ctx, bus, masterGain, state.eqBands, state.pureBypass, 256, -2);
    const wirePar = (src, wetFn) => { const dry = g(), wet = g(), merge = g(); src.connect(dry).connect(merge); wetFn(src).connect(wet).connect(merge); return { dry, wet, merge }; };
    const gA = g(), gB = g(0); gA.connect(bus); gB.connect(bus); audioDecks.forEach((d, i) => { try { if (d) (dsp.mediaSources[i] = ctx.createMediaElementSource(d)).connect(i ? gB : gA); } catch { /* Connected */ } });
    const singSplit = ctx.createChannelSplitter(2), singMerge = ctx.createChannelMerger(2), midSum = g(), sideSum = g(), midOut = g(), singMidDry = g(1), singMidBass = g(0), singMidUpper = g(0);
    eqTail.connect(singSplit); singSplit.connect(g(0.5), 0).connect(midSum); singSplit.connect(g(0.5), 1).connect(midSum); singSplit.connect(g(0.5), 0).connect(sideSum); singSplit.connect(g(-0.5), 1).connect(sideSum);
    midSum.connect(singMidDry).connect(midOut); midSum.connect(bq("lowpass", 180)).connect(singMidBass).connect(midOut); midSum.connect(bq("highpass", 180)).connect(bq("peaking", 1100, 0.5, -30)).connect(singMidUpper).connect(midOut);
    midOut.connect(singMerge, 0, 0); midOut.connect(singMerge, 0, 1); sideSum.connect(singMerge, 0, 0); sideSum.connect(g(-1)).connect(singMerge, 0, 1);
    const xfSplit = ctx.createChannelSplitter(2), xfMerge = ctx.createChannelMerger(2), xfDryL = g(1), xfDryR = g(1), xfWetL = g(0), xfWetR = g(0), xfDelL = ctx.createDelay(0.01), xfDelR = ctx.createDelay(0.01);
    xfDelL.delayTime.value = xfDelR.delayTime.value = 0.0003; singMerge.connect(xfSplit); xfSplit.connect(xfDryL, 0).connect(xfMerge, 0, 0); xfSplit.connect(xfDryR, 1).connect(xfMerge, 0, 1);
    xfSplit.connect(xfDelL, 0).connect(bq("lowpass", 700)).connect(xfWetL).connect(xfMerge, 0, 1); xfSplit.connect(xfDelR, 1).connect(bq("lowpass", 700)).connect(xfWetR).connect(xfMerge, 0, 0);
    const spatialDelay = ctx.createDelay(0.1), warmthShaper = ctx.createWaveShaper(), curve = new Float32Array(512);
    spatialDelay.delayTime.value = 0.017; for (let i = 0; i < 512; i += 1) curve[i] = Math.tanh(((i * 2) / 512 - 1) * 1.65) / Math.tanh(1.65); warmthShaper.curve = curve; warmthShaper.oversample = "2x";
    const sp = wirePar(xfMerge, (s) => s.connect(spatialDelay).connect(bq("highshelf", 3200, 0.7, 3)));
    const wm = wirePar(sp.merge, (s) => s.connect(warmthShaper).connect(bq("lowshelf", 220, 0.7, 2.6)));
    wm.merge.connect(limiter).connect(masterGain).connect(sleepGain).connect(analyser).connect(ctx.destination);
    Object.assign(dsp, { ctx, deckGains: [gA, gB], bus, pureGain, dspSendGain, preamp, filters, singMidDry, singMidBass, singMidUpper, xfDryL, xfDryR, xfWetL, xfWetR, spatialDry: sp.dry, spatialWet: sp.wet, warmthDry: wm.dry, warmthWet: wm.wet, limiter, masterGain, sleepGain, analyser, freqData: new Uint8Array(analyser.frequencyBinCount), pcmBuf: new Float32Array(analyser.fftSize) });
    applyDspSettings();
  }

  const ensureAudioReady = () => { initDsp(); if (dsp.ctx?.state === "suspended") dsp.ctx.resume(); }, formatSrTag = () => { const sr = dsp.ctx ? dsp.ctx.sampleRate : 48000; return sr % 1000 === 0 ? `${sr / 1000}kHz` : `${(sr / 1000).toFixed(1)}kHz`; };
  const activeAutoEq = () => (AUTOEQ_PROFILES || []).find((a) => a.id === state.autoEqId) || { id: "off", label: "Off / Direct", bands: new Array(10).fill(0) };
  const combinedEqBands = () => { const ae = activeAutoEq().bands; return state.eqBands.map((v, i) => Math.max(-12, Math.min(12, v + (ae[i] || 0)))); };
  function updateSignalIndicators() {
    const tr = currentTrack(), khz = formatSrTag(), sp = `${state.speed.toFixed(2).replace(/\.00$/, ".0")}x`, ae = activeAutoEq();
    ["btn-signal-pill", "dock-btn-signal"].forEach((id) => toggleCls(id, "is-pure", state.pureBypass));
    setText("signal-pill-text", `${tr.formatLabel || "OPUS 160K"} · ${khz} · ${state.pureBypass ? "PURE" : ae.id !== "off" ? "AutoEQ" : "DSP"}`);
    setHidden("eq-pure-notice", !state.pureBypass);
    if ($("eq-pure-toggle")) $("eq-pure-toggle").checked = state.pureBypass;
    setText("dsp-status", state.pureBypass ? `Pure Direct · ${khz} · ${sp}` : [state.eqEnabled ? "10-Band EQ" : "EQ Off", ae.id !== "off" && ae.label.split(" ")[0], state.vocalCut > 0 && `Sing ${state.vocalCut}%`, state.crossfeed !== "off" && `XF ${state.crossfeed}`, state.spatialEnabled && "Spatial", sp].filter(Boolean).join(" · "));
    if (!$("signal-modal")?.hidden) renderSignalPathModal();
  }
  function applyDspSettings() {
    if (dsp.ctx) {
      const now = dsp.ctx.currentTime, cut = state.vocalCut / 100, xf = XF_GAINS[state.crossfeed] || 0, eff = combinedEqBands();
      [[dsp.pureGain.gain, state.pureBypass ? 1 : 0, 0.015], [dsp.dspSendGain.gain, state.pureBypass ? 0 : 1, 0.015], [dsp.preamp.gain, state.eqEnabled ? Math.pow(10, state.eqPreamp / 20) : 1, 0.025], [dsp.singMidDry.gain, 1 - cut, 0.025], [dsp.singMidBass.gain, cut, 0.025], [dsp.singMidUpper.gain, cut * 0.14, 0.025], [dsp.xfDryL.gain, 1 - xf * 0.25, 0.025], [dsp.xfDryR.gain, 1 - xf * 0.25, 0.025], [dsp.xfWetL.gain, xf, 0.025], [dsp.xfWetR.gain, xf, 0.025], [dsp.spatialDry.gain, state.spatialEnabled ? 0.86 : 1, 0.03], [dsp.spatialWet.gain, state.spatialEnabled ? 0.28 : 0, 0.03], [dsp.warmthDry.gain, state.warmthEnabled ? 0.65 : 1, 0.03], [dsp.warmthWet.gain, state.warmthEnabled ? 0.42 : 0, 0.03], [dsp.limiter.ratio, state.eqLimiter ? 12 : 1, 0.03], [dsp.masterGain.gain, state.muted ? 0 : state.volume, 0.02]].forEach(([p, v, tc]) => p.setTargetAtTime(v, now, tc));
      dsp.filters.forEach((f, i) => f.gain.setTargetAtTime(state.eqEnabled ? eff[i] : 0, now, 0.025));
    }
    updateSignalIndicators(); drawEqCurve();
  }

  /* ---- Track Helpers, Modals, AutoMix & Playback ---- */
  const trackMap = new Map(); let trackMapLen = -1;
  const getTrackById = (id) => { if (trackMapLen !== state.tracks.length) { trackMap.clear(); state.tracks.forEach((t) => trackMap.set(t.id, t)); trackMapLen = state.tracks.length; } return trackMap.get(id) || state.tracks[0]; };
  const currentTrack = () => getTrackById(state.queue[state.currentIdx] || state.queue[0]), activeAudioEl = () => audioDecks[dsp.activeDeck] || audioDecks[0];
  const clearDeckEl = (d) => { if (d) { d.pause(); d.removeAttribute("src"); d.load(); } }, sendCmd = (command, extra) => sendConnectCommand("/api/command", { command, ...extra });
  const setDeckGains = (d0, g0, d1, g1, tc = 0.02) => { if (!dsp.ctx) return; const now = dsp.ctx.currentTime; [[d0, g0], [d1, g1]].forEach(([d, v]) => dsp.deckGains[d] && (tc ? dsp.deckGains[d].gain.setTargetAtTime(v, now, tc) : dsp.deckGains[d].gain.setValueAtTime(v, now))); };
  const mountDeck = (d, tr, play) => { if (tr.source === "file" && tr.objectUrl && d) { d.src = tr.objectUrl; d.playbackRate = state.speed; d.currentTime = 0; if (play) { ensureAudioReady(); d.play().catch(() => {}); } else d.pause(); } else { clearDeckEl(d); if (play) { ensureAudioReady(); dsp.lastTick = performance.now(); dsp.lastStep = 0; } } };

  const popovers = [["btn-stage-more", "stage-more-popover"], ["btn-lyrics-more", "lyrics-more-popover"]].map(([b, p]) => ({ btn: $(b), panel: $(p) }));
  const closeAllPopovers = () => popovers.forEach(({ btn, panel }) => { if (panel) panel.hidden = true; btn?.setAttribute("aria-expanded", "false"); });
  popovers.forEach(({ btn, panel }) => { if (!btn || !panel) return; btn.addEventListener("click", (e) => { e.stopPropagation(); const open = panel.hidden; closeAllPopovers(); panel.hidden = !open; btn.setAttribute("aria-expanded", String(open)); }); panel.addEventListener("click", (e) => e.stopPropagation()); });
  document.addEventListener("click", closeAllPopovers);

  const MODAL_IDS = ["signal-modal", "poster-modal", "dna-modal", "cmd-modal"], closeAllModals = () => MODAL_IDS.forEach((id) => setHidden(id, true)), openModal = (id, fn) => { closeAllPopovers(); closeAllModals(); fn?.(); setHidden(id, false); };
  $$("[data-close-modal]").forEach((b) => b.addEventListener("click", () => setHidden(b.dataset.closeModal, true)));
  MODAL_IDS.forEach((id) => $(id)?.addEventListener("click", (e) => { if (e.target === $(id)) $(id).hidden = true; }));

  function syncAutomixUI() {
    const pill = $("btn-automix-pill"), label = $("automix-pill-label"), fill = $("automix-pill-fill"); if ($("select-automix")) $("select-automix").value = String(state.automixSec); if (!pill || !label || !fill) return;
    const mixing = dsp.mix.active, armed = mixing || state.automixSec > 0, pct = mixing ? Math.round(dsp.mix.progress * 100) : 0;
    pill.classList.toggle("is-armed", armed); pill.classList.toggle("is-mixing", mixing); pill.setAttribute("aria-pressed", String(armed));
    label.textContent = mixing ? `${dsp.mix.fromDeck ? "B" : "A"} <-> ${dsp.mix.toDeck ? "B" : "A"} · ${pct}%` : armed ? `AutoMix ${state.automixSec}s` : "AutoMix Off"; fill.style.width = `${pct}%`;
  }
  const finishAutomixTransition = () => { if (!dsp.mix.active) return; clearDeckEl(audioDecks[dsp.mix.fromDeck]); setDeckGains(dsp.mix.fromDeck, 0, dsp.mix.toDeck, 1, 0.02); Object.assign(dsp.mix, { active: false, fromTrack: null, toTrack: null, progress: 0 }); syncAutomixUI(); updateSignalIndicators(); };
  function startEqualPowerCrossfade(nextIdx) {
    ensureAudioReady(); const fromTrack = currentTrack(), fromDeck = dsp.activeDeck, toDeck = fromDeck ? 0 : 1, oldStep = dsp.stepIdx;
    state.currentIdx = nextIdx; state.loopA = state.loopB = null; const toTrack = currentTrack(); dsp.activeDeck = toDeck; state.positionSec = 0; dsp.stepIdx = 0;
    mountDeck(audioDecks[toDeck], toTrack, true); setDeckGains(fromDeck, 1, toDeck, 0, 0);
    dsp.mix = { active: true, startMs: performance.now(), durationMs: Math.max(2000, state.automixSec * 1000), fromDeck, toDeck, fromTrack, fromStepIdx: oldStep, fromLastStep: 0, toTrack, progress: 0 };
    state.isPlaying = true; state.history = [{ trackId: toTrack.id, playedAt: Date.now() }, ...state.history].slice(0, 60); recordDnaPlay(toTrack); S.applyTrackAtmosphere(toTrack, shaderEngine); refreshTrackView(); syncAutomixUI();
  }
  function tickAutomix(nowMs) {
    if (!dsp.mix.active) return; const p = Math.max(0, Math.min(1, (nowMs - dsp.mix.startMs) / dsp.mix.durationMs)), fTr = dsp.mix.fromTrack;
    dsp.mix.progress = p; setDeckGains(dsp.mix.fromDeck, Math.cos(p * Math.PI * 0.5), dsp.mix.toDeck, Math.sin(p * Math.PI * 0.5), 0.02);
    if (state.isPlaying && fTr?.source === "synth" && (!dsp.mix.fromLastStep || nowMs - dsp.mix.fromLastStep >= (60 / (fTr.bpm * state.speed) / 2) * 1000)) { dsp.mix.fromLastStep = nowMs; S.triggerSynthStep(dsp.ctx, dsp.deckGains[dsp.mix.fromDeck] || dsp.bus, fTr, dsp.mix.fromStepIdx++, state.speed); }
    syncAutomixUI(); if (p >= 1) finishAutomixTransition();
  }

  let trackSearchIndex = null, skippedSegKeys = new Set(), sponsorToastTimer = null;
  function rebuildTrackSearchIndex() { trackSearchIndex?.free?.(); trackSearchIndex = core?.createIndex ? core.createIndex(state.tracks) : null; }
  function renderSponsorMarkers() {
    const tr = currentTrack(), dur = tr.durationSec || 1, segs = state.sponsorBlockEnabled ? (tr.sponsorSegments || []) : [];
    ["stage-mobile-sb-layer", "dock-sb-layer", "cinema-sb-layer"].forEach((id) => {
      const box = $(id); if (!box) return;
      box.hidden = !segs.length;
      if (segs.length) box.replaceChildren(...segs.map((seg) => el("div", { class: "scrubber-sb-band", dataset: { cat: seg.category || "sponsor" }, style: { left: `${((seg.start / dur) * 100).toFixed(2)}%`, width: `${Math.max(1.2, ((seg.end - seg.start) / dur) * 100).toFixed(2)}%` } })));
      else box.replaceChildren();
    });
  }
  function showSponsorToast(msg) {
    const t = $("sponsor-toast"); if (!t) return;
    t.textContent = msg; t.hidden = false;
    if (sponsorToastTimer) clearTimeout(sponsorToastTimer);
    sponsorToastTimer = setTimeout(() => { if ($("sponsor-toast")) $("sponsor-toast").hidden = true; }, 2800);
  }
  const jam = { ch: null, role: "idle", room: "", suppressBroadcast: false };
  function broadcastJamState() {
    if (!jam.ch || jam.role !== "host" || jam.suppressBroadcast) return;
    jam.ch.postMessage({ type: "sync", room: jam.room, trackId: currentTrack().id, isPlaying: state.isPlaying, positionSec: state.positionSec, sentAt: Date.now() });
  }
  function leaveJam() {
    jam.ch?.close?.(); jam.ch = null; jam.role = "idle"; jam.room = "";
    setHidden("btn-jam-leave", true); setText("jam-status", "Jam idle.");
  }
  function startJam(role) {
    leaveJam();
    const room = ($("jam-room-input")?.value || "SITARA-ROOM").trim() || "SITARA-ROOM";
    if (typeof BroadcastChannel !== "function") return setText("jam-status", "BroadcastChannel unavailable in this browser.");
    jam.role = role; jam.room = room; jam.ch = new BroadcastChannel("sitara-jam-v5");
    jam.ch.onmessage = (ev) => {
      const d = ev.data; if (!d || d.room !== jam.room) return;
      if (d.type === "hello" && jam.role === "host") return broadcastJamState();
      if (d.type === "sync" && jam.role === "guest") {
        jam.suppressBroadcast = true;
        if (d.trackId && currentTrack().id !== d.trackId) { const qi = state.queue.indexOf(d.trackId); if (qi !== -1) { state.currentIdx = qi; loadCurrentTrack(Boolean(d.isPlaying), d.positionSec || 0); } }
        if (typeof d.isPlaying === "boolean" && d.isPlaying !== state.isPlaying) { state.isPlaying = d.isPlaying; syncPlayButtons(); }
        if (typeof d.positionSec === "number" && Math.abs(state.positionSec - d.positionSec) > 1.2) seekTo(d.positionSec);
        jam.suppressBroadcast = false;
      }
    };
    setHidden("btn-jam-leave", false);
    if (role === "host") { broadcastJamState(); setText("jam-status", `Hosting Jam "${room}". Open another tab or Smart TV and click Join.`); }
    else { jam.ch.postMessage({ type: "hello", room }); setText("jam-status", `Joined Jam "${room}", listening for host updates.`); }
  }

  const refreshTrackView = () => { updateNowPlayingUI(); updateSignalIndicators(); renderLyricsUI(); renderQueueUI(); renderAlbumShelf(); renderTrackLists(); renderSingPanel(); syncPlayButtons(); };
  function loadCurrentTrack(autoPlay = false, initialPos = 0, immediatePal = false) {
    if (dsp.mix.active) finishAutomixTransition(); state.loopA = state.loopB = null; skippedSegKeys.clear();
    const track = currentTrack(), otherIdx = dsp.activeDeck ? 0 : 1; state.positionSec = initialPos; dsp.stepIdx = 0;
    clearDeckEl(audioDecks[otherIdx]); setDeckGains(dsp.activeDeck, 1, otherIdx, 0, 0.015); mountDeck(activeAudioEl(), track, autoPlay); state.isPlaying = Boolean(autoPlay);
    if (autoPlay) { state.history = [{ trackId: track.id, playedAt: Date.now() }, ...state.history].slice(0, 60); recordDnaPlay(track); }
    S.applyTrackAtmosphere(track, shaderEngine, immediatePal); refreshTrackView(); broadcastJamState();
  }
  const playTrackById = (id, allowMix = false) => { let qi = state.queue.indexOf(id); if (qi === -1) qi = state.queue.push(id) - 1; if (allowMix && state.automixSec > 0 && state.isPlaying && qi !== state.currentIdx && !dsp.mix.active) startEqualPowerCrossfade(qi); else { state.currentIdx = qi; loadCurrentTrack(true); } };

  async function togglePlay() {
    if (state.connect.active) { await sendCmd("toggle_play"); state.isPlaying = !state.isPlaying; return syncPlayButtons(); }
    initDsp(); if (dsp.ctx?.state === "suspended") await dsp.ctx.resume(); if (dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.05);
    const tr = currentTrack(), d = activeAudioEl();
    if (tr.source === "file" && d) { if (d.paused) { await d.play().catch(() => {}); state.isPlaying = true; recordDnaPlay(tr); } else { d.pause(); state.isPlaying = false; } }
    else { state.isPlaying = !state.isPlaying; dsp.lastTick = performance.now(); dsp.lastStep = 0; if (state.isPlaying) recordDnaPlay(tr); }
    updateSignalIndicators(); syncPlayButtons(); broadcastJamState();
  }
  const resolveNextIndex = (fromEnded) => (state.shuffle && state.queue.length > 1 ? (() => { let n = state.currentIdx; while (n === state.currentIdx) n = Math.floor(Math.random() * state.queue.length); return n; })() : (state.currentIdx + 1 >= state.queue.length ? (state.repeat === "all" || !fromEnded ? 0 : -1) : state.currentIdx + 1));
  function playNext(fromEnded = false) {
    if (state.connect.active) return sendCmd("next");
    if (fromEnded && state.sleepMode === "end") { state.isPlaying = false; state.sleepMode = "0"; if ($("select-sleep")) $("select-sleep").value = "0"; updateSleepUI(); return syncPlayButtons(); }
    if (fromEnded && state.repeat === "one") { seekTo(0); if (currentTrack().source === "file") activeAudioEl()?.play().catch(() => {}); return; }
    const ni = resolveNextIndex(fromEnded); if (ni === -1) { state.isPlaying = false; return syncPlayButtons(); }
    if (state.automixSec > 0 && state.isPlaying && state.queue.length > 1 && !dsp.mix.active) return startEqualPowerCrossfade(ni);
    state.currentIdx = ni; loadCurrentTrack(true);
  }
  const playPrev = () => (state.connect.active ? sendCmd("previous") : state.positionSec > 3 ? seekTo(0) : ((state.currentIdx = (state.currentIdx - 1 + state.queue.length) % state.queue.length), loadCurrentTrack(state.isPlaying)));
  const seekTo = (sec) => { const tr = currentTrack(), cl = Math.max(0, Math.min(tr.durationSec || 1, sec)), d = activeAudioEl(); state.positionSec = cl; if (state.connect.active) return sendCmd("seek", { positionMs: Math.round(cl * 1000) }); if (tr.source === "file" && d && Number.isFinite(d.duration)) d.currentTime = cl; updateTimeReadouts(); broadcastJamState(); };

  audioDecks.forEach((d, idx) => {
    d?.addEventListener("loadedmetadata", () => { if (idx === dsp.activeDeck && currentTrack().source === "file" && Number.isFinite(d.duration) && d.duration > 0) { currentTrack().durationSec = d.duration; updateTimeReadouts(); updateSignalIndicators(); renderTrackLists(); } });
    d?.addEventListener("ended", () => { if (idx === dsp.activeDeck && !dsp.mix.active) playNext(true); });
  });
  function updateSleepUI() {
    const sr = $("sleep-readout"), ext = $("btn-sleep-extend"); if (!sr || !ext) return;
    if (state.sleepMode === "0") { sr.hidden = ext.hidden = true; return; }
    sr.hidden = false; if (state.sleepMode === "end") { sr.textContent = "Sleep timer: end of track"; ext.hidden = true; return; }
    const rem = Math.ceil(Math.max(0, state.sleepEndAt - Date.now()) / 1000); ext.hidden = false; sr.textContent = rem <= 8 ? `Fading: ${rem}s` : `Sleep: ${formatTime(rem)}`;
  }
  function tickSleepTimer() {
    if (state.sleepMode === "0" || state.sleepMode === "end" || !state.sleepEndAt) return; const remMs = state.sleepEndAt - Date.now();
    if (remMs <= 0) { state.sleepMode = "0"; state.sleepEndAt = 0; if ($("select-sleep")) $("select-sleep").value = "0"; if (state.isPlaying) { if (currentTrack().source === "file") activeAudioEl()?.pause(); state.isPlaying = false; syncPlayButtons(); } if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.1); return updateSleepUI(); }
    if (remMs <= 8000 && dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(Math.max(0.0001, remMs / 8000), dsp.ctx.currentTime, 0.06); updateSleepUI();
  }

  async function handleFiles(fileList) {
    const files = Array.from(fileList || []), isLrc = (f) => /\.(lrc|ttml)$/i.test(f.name); let firstIdx = -1;
    for (const file of files.filter((f) => !isLrc(f))) {
      let meta = { title: "", artist: "", album: "", coverUrl: null }; try { meta = parseId3v2(await file.slice(0, 512 * 1024).arrayBuffer()); } catch { /* Fallback */ }
      const base = file.name.replace(/\.[^.]+$/, ""), parts = base.split(" - "), ext = (file.name.split(".").pop() || "").toUpperCase();
      const fmt = ["FLAC", "WAV", "MP3", "M4A", "OPUS", "OGG", "AAC", "WEBM"].includes(ext) ? ext : "LOCAL", title = meta.title || (parts.length > 1 ? parts.slice(1).join(" - ").trim() : base);
      const track = { id: `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`, source: "file", formatLabel: fmt, codecDetail: `${fmt} local audio`, camelot: "8A", bpm: 120, fileNameKey: base.toLowerCase(), objectUrl: URL.createObjectURL(file), coverUrl: meta.coverUrl, lang: "en", rtl: isRtlText(title), title, artist: meta.artist || (parts.length > 1 ? parts[0].trim() : "Local File"), album: meta.album || "Local Library", durationSec: 0, palette: ["#BC866E", "#47444A", "#0C0C0C"], mesh: ["#2A211E", "#1F1E22", "#141213", "#08080A"], glow: "rgba(0, 0, 0, 0.45)", lyricsSource: "No lyrics", lyrics: [] };
      if (track.coverUrl && window.SitaraShader) window.SitaraShader.extractPaletteFromUrl(track.coverUrl).then((res) => { if (!res) return; track.mesh = res.hex; track.palette = res.hex.slice(0, 3); track.glow = res.glow; if (currentTrack().id === track.id) S.applyTrackAtmosphere(track, shaderEngine); });
      state.tracks.push(track); state.queue.push(track.id); if (firstIdx === -1) firstIdx = state.queue.length - 1;
    }
    const lrcFiles = files.filter(isLrc);
    if (lrcFiles.length) {
      const byBase = new Map(); state.tracks.forEach((tr) => { if (tr.fileNameKey) byBase.set(tr.fileNameKey, tr); if (tr.title) byBase.set(tr.title.toLowerCase(), tr); });
      for (const f of lrcFiles) { const parsed = core ? (/\.ttml$/i.test(f.name) ? core.parseTtml(await f.text(), transliterateText) : core.parseLrc(await f.text(), transliterateText, 0)) : []; if (parsed.length) { const tgt = byBase.get(f.name.replace(/\.(lrc|ttml)$/i, "").toLowerCase()) || currentTrack(); tgt.lyrics = parsed; tgt.rtl = parsed.some((l) => isRtlText(l.text)); tgt.lyricsSource = `Loaded from ${f.name}`; } }
    }
    if (firstIdx !== -1) { rebuildTrackSearchIndex(); state.currentIdx = firstIdx; loadCurrentTrack(true); } else { rebuildTrackSearchIndex(); renderLyricsUI(); renderAlbumShelf(); renderTrackLists(); renderQueueUI(); }
  }
  [$("dropzone"), $("workspace")].forEach((z) => { z?.addEventListener("dragover", (e) => { e.preventDefault(); toggleCls("dropzone", "is-dragover", true); }); z?.addEventListener("dragleave", () => toggleCls("dropzone", "is-dragover", false)); z?.addEventListener("drop", (e) => { e.preventDefault(); toggleCls("dropzone", "is-dragover", false); if (e.dataTransfer?.files.length) handleFiles(e.dataTransfer.files); }); });

  async function fetchLrclibForCurrent() {
    const tr = currentTrack(); if (!tr) return; setText("lyrics-status", "Querying LRCLIB...");
    try {
      const p = new URLSearchParams({ track_name: tr.title, artist_name: tr.artist }); if (tr.durationSec > 5) p.set("duration", String(Math.round(tr.durationSec)));
      const r1 = await fetch(`https://lrclib.net/api/get?${p}`); let match = r1.ok ? await r1.json() : null;
      if (!match) { const list = await (await fetch(`https://lrclib.net/api/search?${new URLSearchParams({ q: `${tr.title} ${tr.artist}` })}`)).json().catch(() => []); if (Array.isArray(list)) match = list.find((i) => i.syncedLyrics) || list[0]; }
      if (match && (match.syncedLyrics || match.plainLyrics)) {
        tr.lyrics = match.syncedLyrics ? (core ? core.parseLrc(match.syncedLyrics, transliterateText, (tr.durationSec || 0) * 1000) : []) : match.plainLyrics.split(/\r?\n/).filter((l) => l.trim()).map((l, i) => ({ t: i * 4, text: l.trim(), rom: transliterateText(l.trim()) }));
        tr.rtl = tr.lyrics.some((l) => isRtlText(l.text)); tr.lyricsSource = `${match.syncedLyrics ? "Synced" : "Plain"} LRCLIB`; renderLyricsUI();
      } else setText("lyrics-status", "No match on LRCLIB.");
    } catch { setText("lyrics-status", "LRCLIB unavailable offline."); }
  }

  function exportSitaraBackup() {
    const pal = PALETTES.find((p) => p.id === state.palette) || PALETTES[0], now = Date.now(), toJson = (tr) => ({ id: tr.id, title: tr.title, artist: tr.artist, album: tr.album || "", durationMs: Math.round((tr.durationSec || 0) * 1000), artworkColors: [16395592, 4854316] });
    const doc = { format: "sitara-backup", schemaVersion: 2, appVersion: "6.0.0-web", createdAt: now, liked: [...state.likedIds].map((id) => ({ track: toJson(getTrackById(id)), likedAt: now })), playlists: state.playlists.map((pl) => ({ name: pl.name, createdAt: now, updatedAt: now, songs: pl.trackIds.map((id) => ({ track: toJson(getTrackById(id)), addedAt: now })) })), history: state.history.map((h) => ({ track: toJson(getTrackById(h.trackId)), playedAt: h.playedAt, listenedMs: 30000 })), settings: { dark_mode: state.theme === "light" ? "LIGHT" : "DARK", pure_black: String(state.material === "oled"), accent: pal.accent, surface_tone: pal.tone, equaliser_on: String(state.eqEnabled), equaliser_bands: state.eqBands.join(","), equaliser_preamp: String(state.eqPreamp), lyrics_offset_ms: String(state.lyricsOffsetMs) } };
    const url = URL.createObjectURL(new Blob([JSON.stringify(doc, null, 2)], { type: "application/json" })); el("a", { href: url, download: `sitara-backup-${new Date().toISOString().slice(0, 10)}.json` }).click();
    setTimeout(() => URL.revokeObjectURL(url), 1000); setText("backup-status", `Exported ${doc.liked.length} likes and ${doc.playlists.length} playlists.`);
  }
  async function importSitaraBackup(file) {
    if (!file) return;
    try {
      const json = JSON.parse(await file.text()); if (json.format !== "sitara-backup" || typeof json.schemaVersion !== "number" || json.schemaVersion > 2) return setText("backup-status", "Unsupported backup.");
      if (Array.isArray(json.liked)) state.likedIds = new Set(json.liked.map((i) => i.track?.id).filter(Boolean));
      if (Array.isArray(json.playlists)) state.playlists = json.playlists.map((pl, i) => ({ id: `pl-restored-${i}`, name: pl.name || `Playlist ${i + 1}`, trackIds: (pl.songs || []).map((s) => s.track?.id).filter(Boolean) }));
      const s = json.settings; if (s) {
        if (s.dark_mode) state.theme = s.dark_mode === "LIGHT" ? "light" : "dark"; if (s.pure_black === "true") state.material = "oled";
        const mp = PALETTES.find((p) => p.accent === s.accent && p.tone === s.surface_tone); if (mp) state.palette = mp.id;
        if (s.equaliser_on !== undefined) state.eqEnabled = s.equaliser_on === "true";
        if (typeof s.equaliser_bands === "string") { const a = s.equaliser_bands.split(",").map(Number); if (a.length === 10 && a.every(Number.isFinite)) state.eqBands = a; }
        if (Number.isFinite(Number(s.equaliser_preamp))) state.eqPreamp = Number(s.equaliser_preamp); if (Number.isFinite(Number(s.lyrics_offset_ms))) state.lyricsOffsetMs = Number(s.lyrics_offset_ms);
      }
      applyTheme(); syncEqUI(); applyDspSettings(); renderPlaylistsSidebar(); renderTrackLists(); updateNowPlayingUI(); savePersistedState();
      setText("backup-status", `Restored ${state.likedIds.size} likes and ${state.playlists.length} playlists.`);
    } catch { setText("backup-status", "Backup file unreadable."); }
  }

  async function sendConnectCommand(path, body = null) {
    if (!state.connect.active) return null;
    try { const res = await fetch(`${state.connect.url.replace(/\/+$/, "")}${path}`, { method: body ? "POST" : "GET", headers: { "X-Sitara-Pin": state.connect.pin, ...(body ? { "Content-Type": "application/json" } : {}) }, body: body ? JSON.stringify(body) : undefined }); return res.ok ? await res.json().catch(() => ({})) : null; }
    catch (err) { setText("connect-status", `Connect error: ${err.message}`); return null; }
  }
  function applyRemoteState(r) {
    if (!r) return; if (typeof r.isPlaying === "boolean") state.isPlaying = r.isPlaying; if (typeof r.shuffled === "boolean") { state.shuffle = r.shuffled; syncShuffleUI(); }
    if (typeof r.repeatMode === "string") { state.repeat = r.repeatMode.toLowerCase(); syncRepeatUI(); } if (typeof r.positionMs === "number") state.positionSec = r.positionMs / 1000;
    if (r.title) ["now-title", "dock-title", "cinema-title"].forEach((id) => setText(id, r.title));
    if (r.artist) { setText("now-artist", r.album ? `${r.artist} · ${r.album}` : r.artist); setText("dock-artist", r.artist); setText("cinema-artist", r.artist); }
    if (r.durationMs > 0) { const dur = r.durationMs / 1000; setText("dock-elapsed", formatTime(state.positionSec)); setText("dock-duration", `-${formatTime(Math.max(0, dur - state.positionSec))}`); syncScrubberBars(state.positionSec / dur); }
    syncPlayButtons();
  }
  const disconnectLan = () => { if (state.connect.pollId) clearInterval(state.connect.pollId); state.connect = { active: false, url: "", pin: "", pollId: null }; setHidden("btn-disconnect", true); setText("connect-status", tStr("connectIdle")); };
  $("connect-form")?.addEventListener("submit", async (e) => {
    e.preventDefault(); const url = ($("connect-url")?.value || "").trim().replace(/\/+$/, ""), pin = ($("connect-pin")?.value || "").trim();
    if (!url || !/^\d{6}$/.test(pin)) return setText("connect-status", "Enter host URL and 6-digit PIN.");
    try {
      const res = await fetch(`${url}/api/state`, { headers: { "X-Sitara-Pin": pin } }); if (!res.ok) throw new Error(`HTTP ${res.status}`);
      if (state.connect.pollId) clearInterval(state.connect.pollId); state.connect = { active: true, url, pin, pollId: setInterval(async () => applyRemoteState(await sendConnectCommand("/api/state")), 2000) };
      applyRemoteState(await res.json().catch(() => ({}))); setHidden("btn-disconnect", false); setText("connect-status", `Connected to ${url}.`);
    } catch (err) { setText("connect-status", `Connect failed (${err.message}).`); }
  });

  /* ---- Signal Path, Poster, Taste DNA, Drawer, Sing & DJ, Theme ---- */
  function renderSignalPathModal() {
    const tr = currentTrack(), sr = dsp.ctx ? dsp.ctx.sampleRate : 48000, pure = state.pureBypass, m = dspEngine?.metrics() || [0, 0, 0, 0, -18, 0];
    const bn = state.lang === "bn", cam = (dspEngine && dspEngine.bpm() > 0 ? dspEngine.camelot_key() : tr.camelot) || "8A", backend = core?.getBackend() === "wasm-web" ? (bn ? "রাস্ট WASM SIMD128" : "Rust WASM SIMD128") : (bn ? "JS প্যারিটি" : "Pure-JS Parity");
    setText("signal-modal-telemetry", `${backend} · ${sr.toLocaleString()} Hz · ${(m[4] || -18).toFixed(1)} LUFS · ${cam}`);
    if ($("toggle-pure-bypass")) $("toggle-pure-bypass").checked = pure; ["pure-bypass-bar", "signal-verdict", "photon-bus"].forEach((id) => toggleCls(id, "is-pure", pure));
    setText("signal-verdict-text", pure ? (bn ? `পিওর ডাইরেক্ট পথ: ${tr.formatLabel || "OPUS 160K"} সরাসরি আউটপুটে যাচ্ছে।` : `Pure Direct Path: ${tr.formatLabel || "OPUS 160K"} routed straight to output.`) : (bn ? `স্টুডিও DSP সক্রিয়: ${sr.toLocaleString()} Hz-এ ৩২-বিট ফ্লোট চেইন।` : `Studio DSP Active: 32-bit float chain at ${sr.toLocaleString()} Hz.`));
    const preset = EQ_PRESETS.find((p) => p.id === state.eqPresetId), singXf = state.vocalCut > 0 || state.crossfeed !== "off", ae = activeAutoEq();
    const stOn = bn ? "সক্রিয়" : "ACTIVE", stOff = bn ? "বন্ধ" : "BYPASSED", stPure = bn ? "পিওর" : "PURE";
    renderSignalList("signal-nodes", [
      [bn ? "১. সোর্স স্ট্রিম" : "1. Source Stream", `${tr.title} · ${tr.codecDetail || "32-bit Float"}`, tr.formatLabel || "OPUS 160K", pure ? "pure" : "active"],
      [bn ? "২. AutoEQ টার্গেট" : "2. AutoEQ Target", pure ? (bn ? "বাইপাসড" : "Bypassed") : ae.id === "off" ? (bn ? "বন্ধ" : "Off (Direct response)") : `${ae.label}`, pure || ae.id === "off" ? stOff : stOn, pure || ae.id === "off" ? "bypassed" : "active"],
      [bn ? "৩. ১০-ব্যান্ড বাইকোয়াড EQ" : "3. 10-Band Biquad EQ", pure ? (bn ? "বাইপাসড" : "Bypassed") : state.eqEnabled ? `${preset ? (bn ? preset.bn : preset.en) : (bn ? "কাস্টম" : "Custom")} (${state.eqBands.filter(Boolean).length} · ${state.eqPreamp} dB)` : (bn ? "বন্ধ" : "Off"), pure || !state.eqEnabled ? stOff : stOn, pure || !state.eqEnabled ? "bypassed" : "active"],
      [bn ? "৪. সিং ও ক্রসফিড" : "4. Sitara Sing & Bauer Crossfeed", pure ? (bn ? "বাইপাসড" : "Bypassed") : `${bn ? "সিং" : "Sing"} ${state.vocalCut}% · ${state.crossfeed}`, pure || !singXf ? stOff : stOn, pure || !singXf ? "bypassed" : "active"],
      [bn ? "৫. স্পেশাল, উষ্ণতা ও লিমিটার" : "5. Spatial, Warmth & Limiter", `${state.spatialEnabled ? (bn ? "স্পেশাল চালু" : "Spatial ON") : (bn ? "স্পেশাল বন্ধ" : "Spatial OFF")} · ${state.warmthEnabled ? (bn ? "উষ্ণতা চালু" : "Warmth ON") : (bn ? "উষ্ণতা বন্ধ" : "Warmth OFF")}`, pure ? stOff : state.eqLimiter || state.spatialEnabled || state.warmthEnabled ? stOn : stOff, pure ? "pure" : state.eqLimiter ? "active" : "bypassed"],
      [bn ? "৬. অডিও আউটপুট" : "6. Audio Destination", `${sr.toLocaleString()} Hz · ${(dspEngine?.true_peak_db() ?? -1.2).toFixed(1)} dB · ${cam}`, pure ? stPure : stOn, pure ? "pure" : "active"],
    ]);
  }
  const openSignalPathModal = () => openModal("signal-modal", renderSignalPathModal), setPureBypass = (on) => { state.pureBypass = Boolean(on); applyDspSettings(); savePersistedState(); };

  const posterState = { style: "glass", ratio: "4:5", selectedIndices: [0, 1], showRom: true, coverImg: null };
  const getActiveLyricIndex = (tr) => (tr?.lyrics?.length && core ? Math.max(0, core.findActiveLyricIndex(tr.lyrics, state.positionSec + state.lyricsOffsetMs / 1000)) : 0);
  function buildPosterPayload() {
    const tr = currentTrack(), lyrics = tr.lyrics?.length ? tr.lyrics : [{ t: 0, text: `${tr.title} · ${tr.artist}`, rom: "" }];
    const chosen = posterState.selectedIndices.filter((i) => i >= 0 && i < lyrics.length).sort((a, b) => a - b).slice(0, 4).map((i) => ({ text: lyrics[i].text, rom: trackHasNonLatin(tr) ? (lyrics[i].rom || transliterateText(lyrics[i].text)) : "" }));
    return { style: posterState.style, ratio: posterState.ratio, title: tr.title, artist: tr.artist, album: tr.album || "", bpm: tr.bpm || null, durationLabel: tr.durationSec ? formatTime(tr.durationSec) : "", palette: tr.palette, mesh: tr.mesh, coverStyle: tr.coverStyle ?? tr.id, rtl: tr.rtl || chosen.some((l) => isRtlText(l.text)), showTranslit: posterState.showRom && trackHasNonLatin(tr), lines: chosen.length ? chosen : [lyrics[0]], coverImg: posterState.coverImg, signalTag: `${state.pureBypass ? "Pure" : "Web Audio"} ${formatSrTag()}` };
  }
  const refreshPosterPreview = () => { window.SitaraPoster?.renderLyricsPoster($("poster-preview-canvas"), buildPosterPayload()); setText("poster-line-count", `${posterState.selectedIndices.length} / 4 selected`); };
  function renderPosterLinePicker() {
    const host = $("poster-lines-picker"), lyrics = currentTrack().lyrics || []; if (!host) return;
    if (!lyrics.length) return host.replaceChildren(el("p", { class: "panel-note", text: "No synced lyrics loaded." }));
    host.replaceChildren(...lyrics.map((ln, i) => { const sel = posterState.selectedIndices.includes(i); return el("button", { type: "button", class: `poster-line-opt${sel ? " is-selected" : ""}`, onClick: () => { const p = posterState.selectedIndices.indexOf(i); if (p !== -1) { if (posterState.selectedIndices.length > 1) posterState.selectedIndices.splice(p, 1); } else { if (posterState.selectedIndices.length >= 4) posterState.selectedIndices.shift(); posterState.selectedIndices.push(i); } renderPosterLinePicker(); refreshPosterPreview(); } }, el("span", { class: "poster-line-opt__check", text: sel ? "✓" : "" }), el("span", { text: ln.text })); }));
  }
  function openPosterModal() {
    const tr = currentTrack(), ai = getActiveLyricIndex(tr), total = tr.lyrics?.length || 0;
    posterState.selectedIndices = total >= 2 ? (ai + 1 < total ? [ai, ai + 1] : [Math.max(0, ai - 1), ai]) : [0];
    posterState.showRom = state.showTranslit && trackHasNonLatin(tr);
    posterState.coverImg = null;
    if ($("poster-show-rom")) $("poster-show-rom").checked = posterState.showRom;
    setText("poster-status", "");
    const cUrl = coverSrc(tr);
    if (cUrl) { const img = new Image(); img.crossOrigin = "anonymous"; img.onload = () => { posterState.coverImg = img; refreshPosterPreview(); }; img.src = cUrl; }
    openModal("poster-modal", () => { renderPosterLinePicker(); refreshPosterPreview(); });
  }
  function renderTasteDnaModal() {
    const r = computeTasteDnaReport(), b = r.buckets, maxB = Math.max(1, b.dawn, b.day, b.dusk, b.midnight), bn = state.lang === "bn", bar = (l, pct, v) => el("div", { class: "dna-bar-row" }, el("span", { text: l }), el("div", { class: "dna-bar-track" }, el("div", { class: "dna-bar-fill", style: { width: `${pct}%` } })), el("span", { class: "tabular", text: v }));
    setText("dna-source-note", r.isDemo ? (bn ? "ডেমো প্রিভিউ সক্রিয়।" : "Demo preview active.") : (bn ? "সম্পূর্ণ অফলাইন ও ডিভাইসে গণনা।" : "Live on-device history.")); setText("dna-archetype", r.archetype); setText("dna-chronotype", r.chronotype);
    if ($("dna-aura-orb") && r.auraColors) $("dna-aura-orb").style.background = `radial-gradient(circle at 32% 30%, #F5F5F7 0%, ${r.auraColors[1]} 34%, ${r.auraColors[0]} 70%, ${r.auraColors[2]} 100%)`;
    $("dna-stats")?.replaceChildren(...(bn ? [`${r.totalMinutes} মি`, `${r.totalPlays} প্লে`, `${r.purePct}% পিওর`, `${r.scriptCount} লিপি`] : [`${r.totalMinutes} min`, `${r.totalPlays} plays`, `${r.purePct}% Pure`, `${r.scriptCount} scripts`]).map((t) => el("span", { text: t })));
    $("dna-top-tracks")?.replaceChildren(...(r.topTracks.length ? r.topTracks.map((tr, i) => el("li", { class: "dna-top-row" }, el("span", { text: `${i + 1}. ${tr.title}` }), el("span", { class: "dna-top-row__meta tabular", text: `${tr.plays}` }))) : [el("li", { class: "panel-note", text: bn ? "হিসাব দেখতে গান বাজান।" : "Play tracks to populate." })]));
    $("dna-circadian-bars")?.replaceChildren(...[[bn ? "ভোর" : "Dawn", b.dawn], [bn ? "দিন" : "Day", b.day], [bn ? "সন্ধ্যা" : "Dusk", b.dusk], [bn ? "রাত" : "Midnight", b.midnight]].map(([l, v]) => bar(l, Math.max(8, Math.round((v / maxB) * 100)), String(v))));
    $("dna-eq-bias")?.replaceChildren(el("p", { class: "panel-note", text: `${bn ? "EQ ঝোঁক" : "EQ Bias"}: ${r.eqBiasLabel}` }), ...[[bn ? "বেস" : "Bass", r.bassPct], [bn ? "মিডস" : "Mids", r.midPct], [bn ? "ট্রেবল" : "Air", r.treblePct]].map(([l, v]) => bar(l, v, `${v}%`)));
  }
  const openTasteDnaModal = () => openModal("dna-modal", () => { setText("dna-status", ""); renderTasteDnaModal(); });

  const setDrawerOpen = (open, isManual = false) => {
    state.drawerOpen = open;
    if (isManual && window.innerWidth > 1120) state.drawerPrefWide = open;
    toggleCls("studio-app", "is-drawer-collapsed", !open);
    $("btn-drawer-toggle")?.setAttribute("aria-expanded", String(open));
  };

  function setView(v) {
    state.view = v;
    ["home", "stage", "library", "eq", "connect"].forEach((k) => setHidden(`view-${k}`, k !== v));
    $$("[data-view]").forEach((b) => b.classList.toggle("is-active", b.dataset.view === v));
    toggleCls("dock-btn-eq", "is-active", v === "eq");
    setText("workspace-title", tStr({ home: "navHome", stage: "navStage", library: "navLibrary", eq: "navEq", connect: "navConnect" }[v] || "navHome"));
    if ($("workspace")) $("workspace").scrollTop = 0;

    // Auto-collapse right Lyrics drawer when navigating to Equalizer or Settings; restore on Home/Now Playing
    if (v === "eq" || v === "connect") {
      setDrawerOpen(false);
    } else if (window.innerWidth > 1120) {
      setDrawerOpen(state.drawerPrefWide);
    }
    if (v === "eq") drawEqCurve();
  }

  $$("[data-view]").forEach((b) => b.addEventListener("click", () => setView(b.dataset.view)));
  setDrawerOpen(state.drawerOpen);
  let lastWide = window.innerWidth > 1120;
  window.addEventListener("resize", () => {
    shaderEngine?.resize();
    const wide = window.innerWidth > 1120;
    if (wide !== lastWide) {
      lastWide = wide;
      if (state.view === "eq" || state.view === "connect") setDrawerOpen(false);
      else setDrawerOpen(wide ? state.drawerPrefWide : false);
    }
    if (state.view === "eq") drawEqCurve();
  });

  fillSelect("select-speed", [[0.75, "0.75x"], [0.85, "0.85x"], [1, "1.0x"], [1.25, "1.25x"], [1.5, "1.5x"]], 1);
  fillSelect("select-automix", [[0, "Off"], [4, "4 sec"], [6, "6 sec"], [8, "8 sec"]], state.automixSec);
  fillSelect("select-sleep", [[0, "Off"], [1, "1 min"], [15, "15 min"], [30, "30 min"], [60, "60 min"], ["end", "Track end"]], "0");
  fillSelect("eq-preset-select", [...EQ_PRESETS.map((p) => [p.id, p.en]), ["custom", "Custom"]], state.eqPresetId);
  fillSelect("eq-autoeq", (AUTOEQ_PROFILES || []).map((p) => [p.id, p.label]), state.autoEqId);

  const syncLibTabs = renderSeg("library-tabs", [["all", "All tracks", "libAll"], ["liked", "Liked", "libLiked"], ["local", "Local files", "libLocal"], ["playlist", "Playlists", "libPlaylists"]], "lib-filter", "all", "tab", (f) => { state.libFilter = f; renderTrackLists(); renderPlaylistsSidebar(); });
  const syncVisBtns = renderSeg("vis-mode-seg", [["off", "Off", "visOff"], ["orbital", "Orbital", "visOrbital"], ["bars", "Spectrum", "visBars"]], "vis-mode", "off", "radio", (m) => { state.visMode = m; toggleCls("studio-visualizer", "is-active", m !== "off"); });
  const syncThemeBtns = renderSeg("theme-seg", [["dark", "Carbon Dark", "themeDark"], ["light", "Archival Paper", "themeLight"]], "set-theme", state.theme, "radio", (t) => { state.theme = t; savePersistedState(); applyTheme(); });
  const syncMaterialBtns = renderSeg("material-seg", [["glass", "Optical Glass", "matGlass"], ["minimal", "Studio Minimal", "matMinimal"], ["oled", "Pure OLED", "matOled"]], "set-material", state.material, "radio", (m) => { state.material = m; savePersistedState(); applyTheme(); });
  const syncLangBtns = renderSeg("lang-seg", [["en", "English"], ["bn", "বাংলা", 0, "bn"]], "set-lang", state.lang, "radio", (l) => { state.lang = l; savePersistedState(); applyTheme(); });
  const applyDrawerTab = (tab) => { state.drawerTab = tab; closeAllPopovers(); ["lyrics", "queue", "sing"].forEach((id) => setHidden(`dpanel-${id}`, id !== tab)); setHidden("lyrics-more-anchor", tab !== "lyrics"); if (tab === "sing") renderSingPanel(); };
  const syncDrawerTabs = renderSeg("drawer-tabs-seg", [["lyrics", "Lyrics", "tabLyrics"], ["queue", "Up Next", "tabQueue"], ["sing", "Sing & DJ", "tabSing"]], "drawer-tab", "lyrics", "tab", applyDrawerTab), setDrawerTab = (t) => { syncDrawerTabs(t); applyDrawerTab(t); };
  const syncCrossfeedBtns = renderSeg("crossfeed-seg", [["off", "Off", "xfOff"], ["natural", "Natural", "xfNatural"], ["studio", "Studio", "xfStudio"], ["open", "Open", "xfOpen"]], "crossfeed", state.crossfeed, "radio", (c) => { state.crossfeed = c; savePersistedState(); applyDspSettings(); renderSingPanel(); });
  renderSeg("poster-style-picker", [["glass", "Liquid Glass"], ["vinyl", "Vinyl"], ["editorial", "Editorial"], ["neon", "Neon Mesh"]], "poster-style", "glass", "radio", (v) => { posterState.style = v; refreshPosterPreview(); });
  renderSeg("poster-ratio-picker", [["4:5", "4:5 Feed"], ["9:16", "9:16 Story"]], "poster-ratio", "4:5", "radio", (v) => { posterState.ratio = v; refreshPosterPreview(); });
  $$("[data-i18n]").forEach((n) => { EN_I18N[n.dataset.i18n] ||= n.textContent; });

  function syncAbLoopUI() {
    const dur = currentTrack().durationSec || 1, hasA = state.loopA !== null, hasB = state.loopB !== null;
    setText("ab-loop-readout", hasA && hasB ? `${formatTime(state.loopA)} – ${formatTime(state.loopB)}` : hasA ? `A ${formatTime(state.loopA)} · Set B` : "Off");
    ["dock-ab-band", "stage-mobile-ab-band"].forEach((id) => { const b = $(id); if (!b) return; b.hidden = !(hasA && hasB); if (hasA && hasB) { b.style.left = `${((state.loopA / dur) * 100).toFixed(2)}%`; b.style.width = `${(((state.loopB - state.loopA) / dur) * 100).toFixed(2)}%`; } });
  }
  function renderSingPanel() {
    const tr = currentTrack(), cam = tr.camelot || "8A", tail = state.queue.slice(state.currentIdx + 1).map(getTrackById);
    setText("sing-vocal-val", `${state.vocalCut}%`); if ($("sing-vocal-slider")) $("sing-vocal-slider").value = String(state.vocalCut);
    setText("crossfeed-val", state.crossfeed[0].toUpperCase() + state.crossfeed.slice(1)); syncCrossfeedBtns(state.crossfeed); syncAbLoopUI(); setText("sing-camelot-badge", `${cam} · ${tr.bpm || 118} BPM`);
    $("sing-harmonic-list")?.replaceChildren(...(tail.length ? tail.slice(0, 5).map((nt) => { const d = camelotDistance(cam, nt.camelot || "8A"); return el("div", { class: "harmonic-row" }, el("span", { text: nt.title }), el("span", { class: "harmonic-badge tabular", text: `${nt.camelot || "8A"} · ${d <= 1 ? "Match" : `Δ${d}`}` })); }) : [el("p", { class: "panel-note", text: "Queue another track for harmonic match." })]));
  }
  function applyTheme() {
    const root = document.documentElement, bn = state.lang === "bn"; root.dataset.theme = state.theme; root.dataset.material = state.material; root.dataset.palette = state.palette; root.dataset.amoled = String(state.material === "oled"); root.lang = state.lang;
    shaderEngine?.setLightMode(state.theme === "light"); shaderEngine?.setAmoled(state.material === "oled");
    S.applyTrackAtmosphere(currentTrack(), shaderEngine, true);
    $("meta-theme-color")?.setAttribute("content", state.material === "oled" && state.theme !== "light" ? "#000000" : state.theme === "light" ? "#F6F5F2" : "#08080A");
    syncThemeBtns(state.theme); syncMaterialBtns(state.material); syncLangBtns(state.lang); $$("[data-i18n]").forEach((n) => { n.textContent = tStr(n.dataset.i18n); });
    $("studio-palettes")?.replaceChildren(...PALETTES.map((p) => el("button", { type: "button", class: `pal-choice${p.id === state.palette ? " is-active" : ""}`, attrs: { role: "radio", "aria-checked": p.id === state.palette }, onClick: () => { state.palette = p.id; savePersistedState(); applyTheme(); } }, el("span", { class: "pal-dot", style: { background: p.swatch } }), el("span", { text: bn ? p.bn : p.en }))));
    fillSelect("eq-preset-select", [...EQ_PRESETS.map((p) => [p.id, bn ? p.bn : p.en]), ["custom", bn ? "কাস্টম" : "Custom"]], state.eqPresetId);
    renderAlbumShelf(); renderTrackLists(); renderSingPanel();
    if (!$("signal-modal")?.hidden) renderSignalPathModal();
    setView(state.view); drawEqCurve();
  }

  function updateNowPlayingUI() {
    const tr = currentTrack(), liked = state.likedIds.has(tr.id), sub = `${tr.artist} · ${tr.album}`, cUrl = coverSrc(tr), hasImg = Boolean(cUrl), lb = $("btn-stage-like"), thumb = $("dock-thumb");
    ["now-title", "dock-title", "cinema-title", "home-hero-title"].forEach((id) => setText(id, tr.title));
    setText("now-artist", sub); setText("home-hero-sub", sub); setText("dock-artist", tr.artist); setText("cinema-artist", sub); setText("cinema-caption", sub);
    if (lb) { lb.setAttribute("aria-pressed", String(liked)); lb.setAttribute("aria-label", liked ? "Unlike" : "Like"); }
    [["stage-cover-img", "stage-cover-canvas"], ["cinema-cover-img", "cinema-cover-canvas"]].forEach(([iId, cId]) => { const im = $(iId); if (im) { if (hasImg) im.src = cUrl; im.hidden = !hasImg; } setHidden(cId, hasImg); });
    if (hasImg) {
      if ($("home-hero-art")) $("home-hero-art").src = cUrl;
      if ($("home-hero-bg")) $("home-hero-bg").src = cUrl;
    }
    if (thumb) thumb.style.backgroundImage = hasImg ? `url(${cUrl})` : S.buildStarCoverSvgDataUrl(tr.palette, tr.coverStyle ?? tr.id);
    if (!hasImg) { drawCover(coverCanvas, coverCtx, tr, 0); drawCover(cinemaCoverCanvas, cinemaCoverCtx, tr, 0); }
    renderSponsorMarkers(); updateTimeReadouts(); syncAbLoopUI();
  }
  const syncPlayButtons = () => { ["dock-play", "cinema-play", "stage-mobile-play"].forEach((id) => { const b = $(id); if (b) { b.classList.toggle("is-playing", state.isPlaying); b.setAttribute("aria-label", state.isPlaying ? "Pause" : "Play"); } }); toggleCls("stage-cover-wrap", "is-playing", state.isPlaying); };
  const syncScrubberBars = (p) => { const c = Math.max(0, Math.min(1, p)), v = String(Math.round(c * 1000)), f = c.toFixed(4); ["dock-scrubber", "cinema-scrubber", "stage-mobile-scrubber"].forEach((id) => { if ($(id)) $(id).value = v; }); ["dock-scrubber-track", "cinema-scrubber-track", "stage-mobile-scrubber-track", "dock-mobile-progress"].forEach((id) => $(id)?.style.setProperty("--progress", f)); };
  const updateTimeReadouts = () => { const dur = currentTrack().durationSec || 1, e = formatTime(state.positionSec), r = `-${formatTime(Math.max(0, dur - state.positionSec))}`; ["dock-elapsed", "cinema-elapsed", "stage-mobile-elapsed"].forEach((id) => setText(id, e)); ["dock-duration", "cinema-remaining", "stage-mobile-remaining"].forEach((id) => setText(id, r)); syncScrubberBars(state.positionSec / dur); highlightActiveLyrics(); };

  const lyricsSlots = [{ id: "drawer-lyrics-list", cls: "d-lyric", host: null, rows: [], lastActive: -1 }, { id: "cinema-lines", cls: "c-line", host: null, rows: [], lastActive: -1 }]; let lastInlineKey = "";
  function renderLyricsUI() {
    const tr = currentTrack(), hasNonLatin = trackHasNonLatin(tr);
    setText("lyrics-status", tr.lyricsSource || "No lyrics");
    setHidden("lyrics-translit-row", !hasNonLatin);
    if ($("lyrics-translit")) $("lyrics-translit").checked = hasNonLatin ? state.showTranslit : false;
    lastInlineKey = "";
    if (tr.lyrics?.length && core) core.attachLyricsIndex(tr.lyrics);
    for (const slot of lyricsSlots) {
      slot.host = $(slot.id);
      S.buildLyricRows(slot, tr, slot.cls, hasNonLatin && state.showTranslit, transliterateText, (ln) => seekTo(Math.max(0, ln.t - state.lyricsOffsetMs / 1000 + 0.05)), "Fetch LRCLIB or drop an .lrc/.ttml file.");
    }
    highlightActiveLyrics(true);
  }
  function highlightActiveLyrics(immediate = false) {
    const tr = currentTrack(); if (!tr.lyrics?.length) { setText("inline-lyric-text", "Drop an .lrc/.ttml file or fetch LRCLIB"); return setHidden("inline-lyric-rom", true); }
    const hasNonLatin = trackHasNonLatin(tr);
    S.stepLyricSlots(lyricsSlots, tr, state.positionSec + state.lyricsOffsetMs / 1000, immediate, 0.38, -1, 0.06, (ai, c) => {
      const key = `${tr.id}:${ai}:${state.showTranslit ? 1 : 0}`; if (key === lastInlineKey) return;
      lastInlineKey = key; const rom = hasNonLatin && state.showTranslit ? (c.rom || transliterateText(c.text)) : "";
      setText("inline-lyric-text", c.text);
      if (rom) { setText("inline-lyric-rom", rom); setHidden("inline-lyric-rom", false); } else setHidden("inline-lyric-rom", true);
    });
  }
  function renderQueueUI() {
    const host = $("drawer-queue-list"); if (!host) return; setText("queue-count", `${state.queue.length} tracks`);
    host.replaceChildren(...state.queue.map((tid, idx) => { const tr = getTrackById(tid), cUrl = coverSrc(tr), bn = state.lang === "bn"; return el("div", { class: `queue-item${idx === state.currentIdx ? " is-current" : ""}` }, el("div", { class: "queue-item__art", style: { backgroundImage: cUrl ? `url(${cUrl})` : S.buildStarCoverSvgDataUrl(tr.palette, tr.coverStyle ?? tr.id) } }), el("div", { class: "queue-item__info", onClick: () => { state.currentIdx = idx; loadCurrentTrack(true); } }, el("div", { class: "queue-item__title", text: tr.title }), el("div", { class: "queue-item__artist", text: `${tr.artist} · ${tr.camelot || "8A"}` })), el("div", { class: "queue-item__btns" }, el("button", { type: "button", text: "↑", attrs: { "aria-label": bn ? `${tr.title} উপরে নিন` : `Move ${tr.title} up` }, onClick: () => { if (idx > 0) { [state.queue[idx - 1], state.queue[idx]] = [state.queue[idx], state.queue[idx - 1]]; if (state.currentIdx === idx) state.currentIdx = idx - 1; else if (state.currentIdx === idx - 1) state.currentIdx = idx; renderQueueUI(); } } }), el("button", { type: "button", text: "×", attrs: { "aria-label": bn ? `${tr.title} কিউ থেকে সরান` : `Remove ${tr.title} from queue` }, onClick: () => { if (state.queue.length > 1) { state.queue.splice(idx, 1); if (state.currentIdx >= state.queue.length) state.currentIdx = state.queue.length - 1; renderQueueUI(); } } }))); }));
  }

  function addTrackToActivePlaylist(trackId) { const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0]; if (!pl || pl.trackIds.includes(trackId)) return; pl.trackIds.push(trackId); savePersistedState(); renderPlaylistsSidebar(); if (state.libFilter === "playlist") renderTrackLists(); }
  const HEART_SVG = `<svg class="heart-icon" viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M12 20.4 4.8 13.7a4.9 4.9 0 0 1 6.9-7l.3.3.3-.3a4.9 4.9 0 0 1 6.9 7L12 20.4z" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round"/></svg>`, PLUS_SVG = `<svg width="15" height="15" aria-hidden="true"><use href="#i-plus"/></svg>`, CHECK_SVG = `<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M5 13l4 4L19 7" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round"/></svg>`;
  function renderAlbumShelf() {
    const shelf = $("stage-album-shelf"); if (!shelf) return;
    const seen = new Set(), albums = [];
    for (const tr of state.tracks) { const key = `${tr.album}::${tr.artist}`; if (!seen.has(key)) { seen.add(key); albums.push(tr); } }
    setText("album-shelf-count", state.lang === "bn" ? `${albums.length}টি অ্যালবাম` : `${albums.length} releases`);
    const activeAlbum = currentTrack().album;
    shelf.replaceChildren(...albums.map((tr) => {
      const cUrl = coverSrc(tr);
      const art = el("div", { class: "album-card__art" }, cUrl ? el("img", { src: cUrl, alt: tr.album || tr.title, loading: "lazy" }) : null);
      if (!cUrl) art.style.backgroundImage = S.buildStarCoverSvgDataUrl(tr.palette, tr.coverStyle ?? tr.id);
      return el("button", { type: "button", class: `album-card${tr.album === activeAlbum ? " is-current" : ""}`, role: "listitem", onClick: () => playTrackById(tr.id, true) },
        art,
        el("span", { class: "album-card__title", text: tr.album || tr.title }),
        el("span", { class: "album-card__sub", text: tr.artist }),
      );
    }));
  }
  function buildTrackRow(tr) {
    const liked = state.likedIds.has(tr.id), bn = state.lang === "bn", cUrl = coverSrc(tr), art = el("div", { class: "track-row__art" }, cUrl ? el("img", { src: cUrl, alt: "" }) : null);
    if (!cUrl) art.style.backgroundImage = S.buildStarCoverSvgDataUrl(tr.palette, tr.coverStyle ?? tr.id);
    const likeLabel = bn ? (liked ? `${tr.title} পছন্দ থেকে সরান` : `${tr.title} পছন্দ করুন`) : (liked ? `Unlike ${tr.title}` : `Like ${tr.title}`);
    const addLabel = bn ? `${tr.title} প্লেলিস্টে যোগ করুন` : `Add ${tr.title} to playlist`;
    const addBtn = el("button", { type: "button", class: "row-icon-btn", html: PLUS_SVG, attrs: { "aria-label": addLabel }, onClick: (e) => { e.stopPropagation(); addTrackToActivePlaylist(tr.id); addBtn.classList.add("is-done"); addBtn.innerHTML = CHECK_SVG; setTimeout(() => { addBtn.classList.remove("is-done"); addBtn.innerHTML = PLUS_SVG; }, 1100); } });
    return el("div", { class: `track-row${currentTrack().id === tr.id ? " is-current" : ""}`, onClick: () => playTrackById(tr.id, true) }, art, el("div", { class: "track-row__info" }, el("div", { class: "track-row__title", text: tr.title }), el("div", { class: "track-row__sub", text: `${tr.artist} · ${tr.album}` })), el("span", { class: "track-row__dur mono", text: tr.durationSec ? formatTime(tr.durationSec) : "--:--" }), el("div", { class: "track-row__actions" }, el("button", { type: "button", class: "row-icon-btn", html: HEART_SVG, attrs: { "aria-pressed": liked, "aria-label": likeLabel }, onClick: (e) => { e.stopPropagation(); toggleLike(tr.id); } }), addBtn));
  }
  function renderTrackLists(libOnly = false) {
    if (!libOnly) $("stage-track-list")?.replaceChildren(...state.tracks.map(buildTrackRow));
    const lh = $("library-track-list"); if (!lh) return; let list = [...state.tracks]; const isPl = state.libFilter === "playlist"; setHidden("playlist-header", !isPl);
    if (state.libFilter === "liked") list = list.filter((tr) => state.likedIds.has(tr.id)); else if (state.libFilter === "local") list = list.filter((tr) => tr.source === "file");
    else if (isPl) { const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0]; if (pl) setText("active-playlist-title", `${pl.name} (${pl.trackIds.length})`); list = pl ? pl.trackIds.map(getTrackById) : []; }
    if (state.libQuery.trim() && core) {
      if (!trackSearchIndex || trackSearchIndex.len !== state.tracks.length) rebuildTrackSearchIndex();
      if (state.libFilter === "all" && core.searchIndex) {
        const res = core.searchIndex(trackSearchIndex, state.libQuery, 0);
        list = res.items;
        setText("search-bench-badge", `${list.length} hits · ${res.elapsedUs.toFixed(0)} us · ${res.backend}`);
      } else {
        const t0 = performance.now();
        list = core.searchTracks(state.libQuery, list, 0);
        setText("search-bench-badge", `${list.length} hits · ${Math.max(1, Math.round((performance.now() - t0) * 1000))} us`);
      }
    } else setText("search-bench-badge", `${list.length} tracks · ${core?.getBackend?.() || "js"}`);
    lh.replaceChildren(...(list.length ? list.map(buildTrackRow) : [el("p", { class: "panel-note", text: "No matching tracks yet." })]));
  }
  const renderPlaylistsSidebar = () => $("sidebar-playlists")?.replaceChildren(...state.playlists.map((pl) => el("li", null, el("button", { type: "button", class: pl.id === state.activePlaylistId && state.libFilter === "playlist" ? "is-active" : "", onClick: () => { state.activePlaylistId = pl.id; state.libFilter = "playlist"; setView("library"); syncLibTabs("playlist"); renderTrackLists(); renderPlaylistsSidebar(); } }, el("span", { text: pl.name }), el("span", { class: "playlist-nav__count", text: String(pl.trackIds.length) })))));
  const toggleLike = (id) => { if (state.connect.active) return sendCmd("toggle_like"); if (state.likedIds.has(id)) state.likedIds.delete(id); else state.likedIds.add(id); savePersistedState(); updateNowPlayingUI(); renderTrackLists(); };

  const applyEqPreset = (p) => { state.eqEnabled = true; state.eqPresetId = p.id; state.eqBands = [...p.bands]; state.eqPreamp = -Math.max(0, ...p.bands); syncEqUI(); applyDspSettings(); savePersistedState(); };
  buildEqBands("eq-faders", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "eq-db", wrap: "eq-fader-wrap", inId: "eq-slider", hz: "eq-fader-hz tabular" }, state.eqBands, (i, v) => { state.eqEnabled = true; state.eqPresetId = "custom"; state.eqBands[i] = v; syncEqUI(); applyDspSettings(); savePersistedState(); });
  function syncEqUI() {
    [["eq-enabled", state.eqEnabled], ["dsp-spatial", state.spatialEnabled], ["dsp-warmth", state.warmthEnabled], ["eq-limiter", state.eqLimiter], ["eq-pure-toggle", state.pureBypass], ["toggle-sponsorblock", state.sponsorBlockEnabled]].forEach(([id, v]) => { if ($(id)) $(id).checked = v; });
    if ($("eq-preset-select")) $("eq-preset-select").value = state.eqPresetId;
    if ($("eq-autoeq")) $("eq-autoeq").value = state.autoEqId;
    if ($("eq-preamp-slider")) $("eq-preamp-slider").value = String(state.eqPreamp);
    setText("eq-preamp-val", `${state.eqPreamp > 0 ? "+" : ""}${state.eqPreamp} dB`);
    state.eqBands.forEach((v, i) => { if ($(`eq-slider-${i}`)) $(`eq-slider-${i}`).value = String(v); setText(`eq-db-${i}`, v > 0 ? `+${v}` : String(v)); });
    drawEqCurve();
  }
  function drawEqCurve() {
    const c = $("eq-curve-canvas"); if (!c) return;
    drawLogEqCurve(c, combinedEqBands(), state.pureBypass || !state.eqEnabled);
  }

  /* ---- Cinema Mode, Command Palette & Wiring ---- */
  const cmdModal = $("cmd-modal"), cmdInput = $("cmd-input"), cmdResults = $("cmd-results"), cinemaOverlay = $("cinema-overlay"); let cinemaHudTimer = null, cmdList = [], cmdFocusIdx = 0;
  const wakeCinemaHud = () => { if (!cinemaOverlay || cinemaOverlay.hidden) return; cinemaOverlay.classList.remove("is-hud-hidden"); if (cinemaHudTimer) clearTimeout(cinemaHudTimer); cinemaHudTimer = setTimeout(() => { if (cinemaOverlay && !cinemaOverlay.hidden) cinemaOverlay.classList.add("is-hud-hidden"); }, 5000); };
  function toggleCinema(force) { if (!cinemaOverlay) return; closeAllPopovers(); const open = typeof force === "boolean" ? force : cinemaOverlay.hidden; cinemaOverlay.hidden = !open; document.body.classList.toggle("is-cinema", open); shaderEngine?.setCinema(open); toggleCls("dock-btn-cinema", "is-active", open); if (open) { closeAllModals(); highlightActiveLyrics(true); wakeCinemaHud(); } else if (cinemaHudTimer) { clearTimeout(cinemaHudTimer); cinemaHudTimer = null; cinemaOverlay.classList.remove("is-hud-hidden"); } }
  if (cinemaOverlay) ["mousemove", "mousedown", "touchstart", "keydown"].forEach((ev) => cinemaOverlay.addEventListener(ev, wakeCinemaHud, { passive: true }));

  const buildCommands = () => [[state.isPlaying ? "Pause" : "Play", "Playback", togglePlay], ["Next track", "Playback", () => playNext(false)], ["Previous track", "Playback", playPrev], ["Go to Home", "View", () => setView("home")], ["Go to Now Playing", "View", () => setView("stage")], ["Go to Library", "View", () => setView("library")], ["Go to Equalizer & DSP", "View", () => setView("eq")], ["Go to Settings", "View", () => setView("connect")], ["Open Smart TV Mode", "View", () => { window.location.href = "../tv/"; }], ["Signal Path", "Audio", openSignalPathModal], [state.pureBypass ? "Disable Pure Direct" : "Enable Pure Direct Bypass", "Audio", () => setPureBypass(!state.pureBypass)], ["Sing & DJ Drawer", "Audio", () => { setDrawerOpen(true, true); setDrawerTab("sing"); }], ["Lyrics Poster Studio", "Studio", openPosterModal], ["Taste DNA Replay", "Replay", openTasteDnaModal], ["Cinema Mode", "View", () => toggleCinema(true)], [state.theme === "dark" ? "Archival Paper Light" : "Carbon Dark", "Theme", () => { state.theme = state.theme === "dark" ? "light" : "dark"; savePersistedState(); applyTheme(); }], ["Language: English", "Language", () => { state.lang = "en"; savePersistedState(); applyTheme(); }], ["Language: বাংলা (Bangla)", "Language", () => { state.lang = "bn"; savePersistedState(); applyTheme(); }], ...["glass", "minimal", "oled"].map((m) => [`Material: ${m}`, "Material", () => { state.material = m; savePersistedState(); applyTheme(); }]), ...state.tracks.map((tr) => [`Play ${tr.title}`, "Track", () => playTrackById(tr.id)]), ...PALETTES.map((p) => [`Palette: ${p.en}`, "Palette", () => { state.palette = p.id; savePersistedState(); applyTheme(); }])].map(([label, kind, run]) => ({ label, kind, run }));
  function renderCmdResults(q) {
    if (!cmdResults) return;
    const raw = (q || "").trim(), ql = raw.toLowerCase();
    let trackHits = []; let benchTxt = `${state.tracks.length} indexed · ${core?.getBackend?.() || "js"}`;
    if (ql && core?.searchIndex) {
      if (!trackSearchIndex || trackSearchIndex.len !== state.tracks.length) rebuildTrackSearchIndex();
      const res = core.searchIndex(trackSearchIndex, raw, 6);
      trackHits = res.items.map((tr) => ({ label: `Play ${tr.title} (${tr.artist})`, kind: tr.album || "Track", run: () => playTrackById(tr.id, true) }));
      benchTxt = `${res.elapsedUs.toFixed(0)} us · ${res.backend}`;
    }
    setText("cmd-bench-badge", benchTxt);
    const cmds = buildCommands().filter((it) => (!ql || it.label.toLowerCase().includes(ql) || it.kind.toLowerCase().includes(ql)) && !(trackHits.length && it.kind === "Track"));
    cmdList = [...trackHits, ...cmds]; cmdFocusIdx = 0;
    cmdResults.replaceChildren(...cmdList.slice(0, 14).map((it, i) => el("button", { type: "button", class: `cmd-row${i === 0 ? " is-focused" : ""}`, onClick: () => { setHidden("cmd-modal", true); it.run(); } }, el("span", { text: it.label }), el("span", { class: "cmd-row__kind", text: it.kind }))));
  }
  const openCmdPalette = () => { if (!cmdModal || !cmdInput) return; openModal("cmd-modal", () => { cmdInput.value = ""; renderCmdResults(""); }); cmdInput.focus(); };
  cmdInput?.addEventListener("input", () => renderCmdResults(cmdInput.value));
  cmdInput?.addEventListener("keydown", (e) => { const rows = cmdResults ? $$(".cmd-row", cmdResults) : []; if (!rows.length) return; if (e.key === "ArrowDown") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx + 1) % rows.length; } else if (e.key === "ArrowUp") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx - 1 + rows.length) % rows.length; } else if (e.key === "Enter") { e.preventDefault(); cmdList[cmdFocusIdx]?.run(); return setHidden("cmd-modal", true); } rows.forEach((r, i) => r.classList.toggle("is-focused", i === cmdFocusIdx)); });

  const syncShuffleUI = () => $("dock-shuffle")?.setAttribute("aria-pressed", String(state.shuffle)), toggleShuffle = () => { if (state.connect.active) return sendCmd("toggle_shuffle"); state.shuffle = !state.shuffle; syncShuffleUI(); };
  const syncRepeatUI = () => { const b = $("dock-repeat"); if (b) { b.classList.toggle("is-active", state.repeat !== "off"); b.setAttribute("aria-label", `Repeat ${state.repeat}`); } }, cycleRepeat = () => { if (state.connect.active) return sendCmd("cycle_repeat"); state.repeat = ["off", "all", "one"][(["off", "all", "one"].indexOf(state.repeat) + 1) % 3]; syncRepeatUI(); };
  const KEY_MAP = { s: toggleShuffle, r: cycleRepeat, l: () => { setDrawerOpen(true, true); setDrawerTab("lyrics"); }, e: () => setView("eq"), c: toggleCinema, f: toggleCinema, p: () => setPureBypass(!state.pureBypass) };
  document.addEventListener("keydown", (e) => { if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") { e.preventDefault(); return cmdModal?.hidden ? openCmdPalette() : setHidden("cmd-modal", true); } if (e.key === "Escape") { closeAllPopovers(); closeAllModals(); return toggleCinema(false); } if (["INPUT", "TEXTAREA", "SELECT"].includes(e.target?.tagName)) return; if (e.code === "Space") { e.preventDefault(); togglePlay(); } else if (e.key === "ArrowRight") { e.preventDefault(); playNext(false); } else if (e.key === "ArrowLeft") { e.preventDefault(); playPrev(); } else KEY_MAP[e.key.toLowerCase()]?.(); });

  const stageCoverWrap = $("stage-cover-wrap");
  stageCoverWrap?.addEventListener("mousemove", (e) => { if (isReducedMotion()) return; const r = stageCoverWrap.getBoundingClientRect(), nx = (e.clientX - r.left) / r.width, ny = (e.clientY - r.top) / r.height; [["--tilt-x", `${((0.5 - ny) * 10).toFixed(2)}deg`], ["--tilt-y", `${((nx - 0.5) * 10).toFixed(2)}deg`]].forEach(([k, v]) => stageCoverWrap.style.setProperty(k, v)); });
  stageCoverWrap?.addEventListener("mouseleave", () => { stageCoverWrap.style.setProperty("--tilt-x", "0deg"); stageCoverWrap.style.setProperty("--tilt-y", "0deg"); });

  const setLyricsOffset = (ms) => { state.lyricsOffsetMs = Math.max(-5000, Math.min(5000, ms)); setText("offset-reset", `${state.lyricsOffsetMs >= 0 ? "+" : ""}${(state.lyricsOffsetMs / 1000).toFixed(1)}s`); savePersistedState(); highlightActiveLyrics(); };
  const syncVolumeUI = () => { const eff = state.muted ? 0 : state.volume; if ($("dock-volume")) $("dock-volume").value = String(Math.round(eff * 100)); $("dock-vol-track")?.style.setProperty("--progress", eff.toFixed(3)); }; syncVolumeUI();
  const mapIds = (ids, fn) => ids.map((id) => [id, fn]);

  bindClicks([
    ...mapIds(["btn-cmd-open", "btn-mobile-cmd"], openCmdPalette), ...mapIds(["btn-cinema", "btn-stage-cinema", "dock-btn-cinema"], () => toggleCinema(true)),
    ...mapIds(["btn-signal-pill", "dock-btn-signal", "side-btn-signal"], openSignalPathModal), ...mapIds(["dock-btn-poster", "side-btn-poster", "btn-stage-poster", "btn-lyrics-poster"], openPosterModal),
    ...mapIds(["dock-btn-dna", "side-btn-dna", "btn-stage-dna"], openTasteDnaModal), ...mapIds(["dock-play", "cinema-play", "stage-mobile-play"], togglePlay),
    ...mapIds(["dock-prev", "cinema-prev", "stage-mobile-prev"], playPrev), ...mapIds(["dock-next", "cinema-next", "stage-mobile-next"], () => playNext(false)),
    ...mapIds(["btn-new-playlist", "btn-create-playlist-inline"], () => { const n = window.prompt("New playlist name:", `Mix ${state.playlists.length + 1}`); if (!n?.trim()) return; const pl = { id: `pl-${Date.now()}`, name: n.trim(), trackIds: [currentTrack().id] }; state.playlists.push(pl); state.activePlaylistId = pl.id; savePersistedState(); renderPlaylistsSidebar(); renderTrackLists(); }),
    ["btn-home-play", () => { playTrackById(currentTrack().id, false); setView("stage"); }],
    ["btn-home-open-stage", () => setView("stage")],
    ["btn-drawer-toggle", () => setDrawerOpen(!state.drawerOpen, true)], ["btn-drawer-close", () => setDrawerOpen(false, true)],
    ["btn-mobile-upnext", () => { setDrawerOpen(true, true); setDrawerTab("queue"); }], ["btn-mobile-library", () => setView("library")],
    ["btn-cinema-close", () => toggleCinema(false)], ["cinema-signal-btn", () => { toggleCinema(false); openSignalPathModal(); }], ["cinema-poster-btn", () => { toggleCinema(false); openPosterModal(); }],
    ["btn-eq-exit-pure", () => setPureBypass(false)], ["dock-btn-eq", () => setView(state.view === "eq" ? "stage" : "eq")], ["dock-track-btn", () => setView("stage")], ["btn-inline-lyric", () => { setDrawerOpen(true, true); setDrawerTab("lyrics"); }],
    ["dock-shuffle", toggleShuffle], ["dock-repeat", cycleRepeat], ["btn-lrclib", fetchLrclibForCurrent], ["btn-backup-export", exportSitaraBackup], ["btn-disconnect", disconnectLan],
    ["btn-automix-pill", () => { state.automixSec = state.automixSec > 0 ? 0 : 6; savePersistedState(); syncAutomixUI(); updateSignalIndicators(); }],
    ["btn-stage-like", () => toggleLike(currentTrack().id)], ["btn-stage-add-pl", () => { addTrackToActivePlaylist(currentTrack().id); closeAllPopovers(); }],
    ["btn-sleep-extend", () => { state.sleepEndAt = Math.max(Date.now(), state.sleepEndAt) + 300000; if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.06); updateSleepUI(); }],
    ["btn-poster-download", async () => { if (window.SitaraPoster) setText("poster-status", (await window.SitaraPoster.exportLyricsPoster(buildPosterPayload())) ? "Exported PNG." : "Export failed."); }],
    ["btn-dna-export", async () => { if (window.SitaraPoster) setText("dna-status", (await window.SitaraPoster.exportTasteDnaPoster(computeTasteDnaReport())) ? "Exported 9:16 PNG." : "Export failed."); }],
    ["btn-dna-reset", () => { tasteDna = emptyDna(); saveTasteDna(); renderTasteDnaModal(); setText("dna-status", "History cleared."); }], ["eq-reset", () => applyEqPreset(EQ_PRESETS[0])],
    ["offset-minus", () => setLyricsOffset(state.lyricsOffsetMs - 500)], ["offset-reset", () => setLyricsOffset(0)], ["offset-plus", () => setLyricsOffset(state.lyricsOffsetMs + 500)],
    ["btn-queue-shuffle", () => { const tail = state.queue.slice(state.currentIdx + 1); for (let i = tail.length - 1; i > 0; i -= 1) { const j = Math.floor(Math.random() * (i + 1)); [tail[i], tail[j]] = [tail[j], tail[i]]; } state.queue = state.queue.slice(0, state.currentIdx + 1).concat(tail); renderQueueUI(); }],
    ["dock-mute", () => { if (!state.muted) { state.preMuteVolume = Math.max(0.15, state.volume); state.muted = true; } else { state.muted = false; state.volume = state.preMuteVolume || 0.8; } syncVolumeUI(); applyDspSettings(); }],
    ["btn-ab-set-a", () => { state.loopA = state.positionSec; if (state.loopB !== null && state.loopB <= state.loopA + 0.2) state.loopB = null; syncAbLoopUI(); }],
    ["btn-ab-set-b", () => { if (state.loopA === null) state.loopA = 0; state.loopB = Math.max(state.loopA + 0.5, state.positionSec); syncAbLoopUI(); }], ["btn-ab-clear", () => { state.loopA = state.loopB = null; syncAbLoopUI(); }],
    ["btn-harmonic-sort", () => { const cam = currentTrack().camelot || "8A", tail = state.queue.slice(state.currentIdx + 1); tail.sort((a, b) => camelotDistance(cam, getTrackById(a).camelot) - camelotDistance(cam, getTrackById(b).camelot)); state.queue = state.queue.slice(0, state.currentIdx + 1).concat(tail); renderQueueUI(); renderSingPanel(); }],
    ["btn-jam-host", () => startJam("host")], ["btn-jam-join", () => startJam("guest")], ["btn-jam-leave", leaveJam],
  ]);
  bindChanges([
    ["file-picker", (t) => { handleFiles(t.files); t.value = ""; }], ["backup-import-input", (t) => { if (t.files?.[0]) importSitaraBackup(t.files[0]); t.value = ""; }],
    ["select-sleep", (t) => { state.sleepMode = String(t.value); if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1, dsp.ctx.currentTime, 0.08); state.sleepEndAt = t.value === "0" || t.value === "end" ? 0 : Date.now() + Number(t.value) * 60000; updateSleepUI(); }],
    ["select-automix", (t) => { state.automixSec = Number(t.value) || 0; savePersistedState(); syncAutomixUI(); updateSignalIndicators(); }],
    ["toggle-pure-bypass", (t) => setPureBypass(t.checked)],
    ["eq-pure-toggle", (t) => setPureBypass(t.checked)],
    ["eq-preset-select", (t) => { const p = EQ_PRESETS.find((x) => x.id === t.value); if (p) applyEqPreset(p); }],
    ["eq-autoeq", (t) => { state.autoEqId = String(t.value || "off"); savePersistedState(); applyDspSettings(); }],
    ["toggle-sponsorblock", (t) => { state.sponsorBlockEnabled = t.checked; savePersistedState(); renderSponsorMarkers(); }],
    ["select-speed", (t) => { state.speed = Number(t.value) || 1; audioDecks.forEach((d) => { if (d) d.playbackRate = state.speed; }); applyDspSettings(); }],
    ["lyrics-translit", (t) => { state.showTranslit = t.checked; renderLyricsUI(); }], ["poster-show-rom", (t) => { posterState.showRom = t.checked; refreshPosterPreview(); }],
    ...[["eq-enabled", "eqEnabled"], ["dsp-spatial", "spatialEnabled"], ["dsp-warmth", "warmthEnabled"], ["eq-limiter", "eqLimiter"]].map(([id, prop]) => [id, (t) => { state[prop] = t.checked; applyDspSettings(); savePersistedState(); }]),
  ]);
  bindRanges([
    ...mapIds(["dock-scrubber", "cinema-scrubber", "stage-mobile-scrubber"], (t) => seekTo((Number(t.value) / 1000) * (currentTrack().durationSec || 1))),
    ["library-search", (t) => { state.libQuery = t.value; renderTrackLists(true); }],
    ["eq-preamp-slider", (t) => { state.eqPreamp = Number(t.value); state.eqPresetId = "custom"; syncEqUI(); applyDspSettings(); savePersistedState(); }],
    ["dock-volume", (t) => { state.volume = Number(t.value) / 100; state.muted = state.volume <= 0.001; syncVolumeUI(); applyDspSettings(); savePersistedState(); }],
    ["sing-vocal-slider", (t) => { state.vocalCut = Number(t.value); applyDspSettings(); savePersistedState(); renderSingPanel(); }],
  ]);

  function drawAmbientVisualizer(timeSec, energy) {
    if (!visCtx || !visCanvas || state.visMode === "off" || state.material === "oled") return;
    const w = visCanvas.width, h = visCanvas.height, bins = dsp.freqData; visCtx.clearRect(0, 0, w, h);
    if (state.visMode === "bars") { visCtx.fillStyle = "rgba(245,245,247,0.18)"; for (let i = 0, bw = (w - 630) / 48; i < 48; i += 1) { const bh = Math.max(12, (state.isPlaying && bins ? Math.max(0.06, bins[i % bins.length] / 255) : 0.08 + 0.04 * Math.sin(timeSec * 1.4 + i * 0.35)) * h * 0.42); visCtx.beginPath(); visCtx.roundRect(80 + i * (bw + 10), h - 48 - bh, bw, bh, bw * 0.5); visCtx.fill(); } return; }
    visCtx.save(); visCtx.translate(w * 0.5, h * 0.48); visCtx.rotate((-18 * Math.PI) / 180); const rx = Math.min(w * 0.36, 460) * (1 + energy * 0.06), ry = rx * 0.28;
    visCtx.strokeStyle = "rgba(245,245,247,0.18)"; visCtx.lineWidth = 1.6; visCtx.beginPath(); visCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2); visCtx.stroke();
    for (let i = 0; i < 36; i += 1) { const a = (i / 36) * Math.PI * 2 + (isReducedMotion() ? 0 : timeSec * 0.14), amp = state.isPlaying && bins ? bins[i % bins.length] / 255 : 0.08; visCtx.strokeStyle = `rgba(245,245,247,${(0.10 + amp * 0.30).toFixed(3)})`; visCtx.beginPath(); visCtx.moveTo(Math.cos(a) * rx, Math.sin(a) * ry); visCtx.lineTo(Math.cos(a) * (rx + 12 + amp * 42), Math.sin(a) * (ry + 5 + amp * 20)); visCtx.stroke(); }
    visCtx.restore();
  }

  rebuildTrackSearchIndex();
  applyTheme(); syncEqUI(); syncAutomixUI(); syncVisBtns("off"); setLyricsOffset(state.lyricsOffsetMs); renderPlaylistsSidebar(); renderSingPanel(); toggleCls("studio-visualizer", "is-active", false); loadCurrentTrack(false, 0, true);
  if (["home", "stage", "library", "eq", "connect"].includes(window.location.hash.replace("#", ""))) setView(window.location.hash.replace("#", ""));

  let lastCssEnergy = -1, rafId = 0;
  function tick(nowMs) {
    const tr = currentTrack();
    if (state.isPlaying && !state.connect.active) {
      const dt = dsp.lastTick ? Math.min(0.25, (nowMs - dsp.lastTick) / 1000) : 0; dsp.lastTick = nowMs; recordDnaListenTick(tr, dt);
      const isFile = tr.source === "file", d = isFile ? activeAudioEl() : null;
      if (isFile && d) state.positionSec = d.currentTime || 0; else if (!isFile) state.positionSec += dt * state.speed;
      if (state.sponsorBlockEnabled && tr.sponsorSegments?.length) {
        const hit = tr.sponsorSegments.find((s) => state.positionSec >= s.start && state.positionSec < s.end - 0.3 && !skippedSegKeys.has(`${s.start}:${s.end}`));
        if (hit) { skippedSegKeys.add(`${hit.start}:${hit.end}`); seekTo(hit.end); showSponsorToast(`Skipped ${hit.label || hit.category || "segment"} · SponsorBlock`); }
      }
      if (state.loopA !== null && state.loopB !== null && state.positionSec >= state.loopB) seekTo(state.loopA);
      const rem = (tr.durationSec || 0) - state.positionSec;
      if (state.automixSec > 0 && !dsp.mix.active && state.repeat !== "one" && state.sleepMode !== "end" && (!isFile || tr.durationSec > state.automixSec + 3) && rem <= state.automixSec && rem > 0.35) { const ni = resolveNextIndex(true); if (ni !== -1 && ni !== state.currentIdx) startEqualPowerCrossfade(ni); }
      else if (!isFile && state.positionSec >= tr.durationSec) playNext(true);
      else { if (!isFile && (!dsp.lastStep || nowMs - dsp.lastStep >= (60 / (tr.bpm * state.speed) / 2) * 1000)) { dsp.lastStep = nowMs; S.triggerSynthStep(dsp.ctx, dsp.deckGains[dsp.activeDeck] || dsp.bus, tr, dsp.stepIdx++, state.speed); } updateTimeReadouts(); }
    }
    tickAutomix(nowMs); tickSleepTimer();
    let energy = 0; if (state.isPlaying && dsp.analyser && dsp.freqData) { dsp.analyser.getByteFrequencyData(dsp.freqData); for (let i = 0; i < 24; i += 1) energy += dsp.freqData[i]; energy /= 24 * 255; if (dspEngine && dsp.pcmBuf && dsp.analyser.getFloatTimeDomainData) { dsp.analyser.getFloatTimeDomainData(dsp.pcmBuf); dspEngine.feed_f32(dsp.pcmBuf, 1, dsp.ctx?.sampleRate || 48000); } }
    if (Math.abs(energy - lastCssEnergy) >= 0.002) { lastCssEnergy = energy; document.documentElement.style.setProperty("--audio-energy", energy.toFixed(3)); }
    shaderEngine?.render(nowMs, energy); drawAmbientVisualizer(nowMs * 0.001, energy); drawCover(coverCanvas, coverCtx, tr, energy); if (cinemaOverlay && !cinemaOverlay.hidden) drawCover(cinemaCoverCanvas, cinemaCoverCtx, tr, energy);
    rafId = requestAnimationFrame(tick);
  }
  rafId = requestAnimationFrame(tick);
  window.addEventListener("beforeunload", () => { if (rafId) cancelAnimationFrame(rafId); leaveJam(); trackSearchIndex?.free?.(); disconnectLan(); shaderEngine?.dispose(); state.tracks.forEach((tr) => { if (tr.objectUrl?.startsWith("blob:")) URL.revokeObjectURL(tr.objectUrl); if (tr.coverUrl?.startsWith("blob:")) URL.revokeObjectURL(tr.coverUrl); }); });
})();
