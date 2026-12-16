/* Sitara v6.0 Shared Foundation: Carbon Palettes, AutoEQ Profiles, Photographic Sleeves, Camelot Wheel, DSP & Karaoke */
(() => {
  "use strict";

  const PALETTES = [
    ["sitara", "Carbon Studio", "কার্বন স্টুডিও", "#F5F5F7", "CARBON", "NEUTRAL"],
    ["saffron-dusk", "Signal Amber", "অ্যাম্বার", "#E8963A", "AMBER", "WARM"],
    ["lotus", "Rose", "গোলাপ", "#DC6B8E", "ROSE", "WARM"],
    ["indigo-ink", "Cobalt Slate", "স্ল্যাট", "#8B93F2", "COBALT", "COOL"],
    ["harbour", "Harbour Blue", "বন্দর", "#5FA8F5", "BLUE", "COOL"],
    ["monsoon", "Pure Emerald", "সবুজ", "#22C58B", "TEAL", "COOL"],
    ["tea-garden", "Sage", "চা পাতা", "#6CD460", "GREEN", "GREEN"],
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

  const assetPrefix = () => (typeof location !== "undefined" && /\/(studio|tv)(?:\/|$)/.test(location.pathname) ? "../" : "");
  const coverSrc = (tr, prefix = assetPrefix()) => (tr?.coverFile ? `${prefix}assets/covers/${tr.coverFile}` : tr?.coverUrl || "");

  const makeTrack = (d) => ({
    source: "synth", formatLabel: "OPUS 160K", codecDetail: "32-bit Float Synth PCM",
    durationSec: 214, year: 2026, rtl: false, camelot: "8A", coverStyle: 0, sponsorSegments: [],
    coverUrl: d.coverFile ? `${assetPrefix()}assets/covers/${d.coverFile}` : "",
    ...d,
    lyrics: d.lyrics.map(([t, text, rom = ""]) => ({ t, text, rom })),
  });

  const SHOWCASE_TRACKS = [
    makeTrack({
      id: "showcase-canal", lang: "en", title: "After Rain on Canal St.", artist: "Canal Quartet", album: "Late September", year: 2026,
      durationSec: 214, coverFile: "cover_01.jpg", coverStyle: 0, scriptLabel: "English · Synced TTML", lyricsSource: "LRCLIB · Studio Sync",
      bpm: 118, camelot: "8A", wave: "triangle", arp: [0, 2, 4, 6, 5, 4, 2, 7],
      palette: ["#BC866E", "#47444A", "#0C0C0C"], mesh: ["#2A211E", "#1F1E22", "#141213", "#08080A"], glow: "rgba(188, 134, 110, 0.24)",
      sponsorSegments: [{ start: 0, end: 11, category: "intro", label: "Intro" }, { start: 196, end: 214, category: "outro", label: "Outro" }],
      scale: [220, 261.63, 293.66, 329.63, 392, 440, 523.25, 587.33],
      chords: [[220, 261.63, 329.63, 392], [174.61, 220, 261.63, 329.63], [196, 246.94, 293.66, 392], [164.81, 246.94, 293.66, 329.63]],
      lyrics: [
        [0, "Wet cobblestones hold the sodium glow after nine"],
        [12, "A tenor saxophone answers a cab horn down the block"],
        [26, "Steam rises slow from the grate by the corner bakery"],
        [42, "Brushwork on snare keeps time with the awning drip"],
        [58, "Letters in a coat pocket dry beside the radiator"],
        [76, "Half-empty espresso cools near the fogged storefront glass"],
        [94, "Walk home past the iron bridge before the midnight train"],
        [114, "Late September leaves settle quiet on the avenue"],
      ],
    }),
    makeTrack({
      id: "showcase-meghla", lang: "bn", title: "বর্ষার চিঠি", artist: "Srabon Ensemble", album: "Padma Tapes", year: 2025,
      durationSec: 247, coverFile: "cover_02.jpg", coverStyle: 1, scriptLabel: "বাংলা · Offline transliteration", lyricsSource: "LRCLIB · Bangla Sync",
      bpm: 96, camelot: "8B", wave: "sine", arp: [0, 1, 3, 4, 5, 4, 3, 2],
      palette: ["#7B94AC", "#415156", "#0C0C0C"], mesh: ["#1B2229", "#171E22", "#0F1216", "#08080A"], glow: "rgba(123, 148, 172, 0.24)",
      scale: [261.63, 293.66, 329.63, 392, 440, 523.25, 587.33, 659.25],
      chords: [[196, 261.63, 329.63, 392], [174.61, 220, 293.66, 349.23], [164.81, 246.94, 329.63, 392], [146.83, 220, 261.63, 329.63]],
      lyrics: [
        [0, "পদ্মার তীরে জমেছে শ্রাবণের কালো মেঘ", "Padmar tire jomechhe shraboner kalo megh"],
        [16, "টিনের চালে ঝরে পড়ে অচেনা বৃষ্টির গান", "Tiner chale jhore pore ochena brishtir gaan"],
        [34, "হলুদ খামে বাঁধা আছে ভেজা বিকেলের চিঠি", "Holud khame bandha achhe bheja bikeler chithi"],
        [52, "নৌকার পালে লাগে ভেজা বাতাসের টান", "Noukar pale lage bheja batasher taan"],
        [72, "ঘাটের সিঁড়িতে জ্বলে ছোট্ট মাটির প্রদীপ", "Ghater shirite jwole chhotto matir prodip"],
        [94, "সন্ধ্যা নামলে শোনা যায় দূর থেকে বাঁশির সুর", "Shondhya namle shona jay dur theke banshir shur"],
        [118, "বৃষ্টি থেমে গেলে আকাশে ভাসে ধূসর আলো", "Brishti theme gele akashe bhase dhushor alo"],
      ],
    }),
    makeTrack({
      id: "showcase-lahore", lang: "ur", rtl: true, title: "شامِ لاہور", artist: "Noor & Ensemble", album: "Old City Courtyard", year: 2025,
      durationSec: 198, coverFile: "cover_03.jpg", coverStyle: 2, scriptLabel: "اردو RTL · Offline transliteration", lyricsSource: "LRCLIB · Urdu RTL",
      bpm: 104, camelot: "9A", wave: "triangle", arp: [0, 2, 3, 4, 6, 5, 4, 2],
      palette: ["#D7925D", "#A0785C", "#190C0C"], mesh: ["#2B1D15", "#241B16", "#160F0D", "#08080A"], glow: "rgba(215, 146, 93, 0.24)",
      scale: [220, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440],
      chords: [[220, 277.18, 329.63, 415.3], [174.61, 220, 277.18, 349.23], [196, 233.08, 293.66, 349.23], [164.81, 220, 277.18, 329.63]],
      lyrics: [
        [0, "پرانے آنگن میں ڈھلتی ہے لاہور کی شام", "Purane aangan mein dhalti hai Lahore ki shaam"],
        [14, "منڈیروں پر اترتا ہے سُرمئی سا سکون", "Munderon par utarta hai surmai sa sukoon"],
        [30, "تانپورے کے تاروں سے جاگتی ہے مدھم صدا", "Tanpure ke taaron se jaagti hai madham sadaa"],
        [48, "چائے کی پیالی میں ٹھہری ہے گزرے وقت کی بات", "Chai ki pyali mein thehri hai guzre waqt ki baat"],
        [66, "جھروکوں سے آتی ہے رات کی ٹھنڈی ہوا", "Jharokhon se aati hai raat ki thandi hawa"],
        [86, "خاموش گلیوں میں گونجتا ہے بانسری کا راگ", "Khamosh galiyon mein goonjta hai bansuri ka raag"],
        [108, "صبح تک جاگتی رہتی ہے محفل کی روشنی", "Subah tak jaagti rehti hai mehfil ki roshni"],
      ],
    }),
    makeTrack({
      id: "showcase-shinya", lang: "ja", title: "深夜電車", artist: "Haru Takahashi", album: "Chuo Line Studies", year: 2026,
      durationSec: 248, coverFile: "cover_04.jpg", coverStyle: 3, scriptLabel: "日本語 · Offline Romaji karaoke", lyricsSource: "KuGou · Japanese",
      bpm: 112, camelot: "10B", wave: "sine", arp: [0, 3, 5, 7, 6, 4, 3, 5],
      palette: ["#D8AC89", "#282721", "#0C0C0C"], mesh: ["#26201A", "#1C1B17", "#111110", "#08080A"], glow: "rgba(216, 172, 137, 0.22)",
      sponsorSegments: [{ start: 118, end: 132, category: "sponsor", label: "Intermission" }],
      scale: [293.66, 329.63, 369.99, 440, 493.88, 587.33, 659.25, 739.99],
      chords: [[246.94, 293.66, 369.99, 440], [196, 246.94, 293.66, 369.99], [220, 277.18, 329.63, 440], [185, 220, 293.66, 369.99]],
      lyrics: [
        [0, "深夜のホームで最終電車を待っている", "Shinya no hoomu de saishuu densha o matte iru"],
        [18, "窓ガラスに映る街の灯りが流れていく", "Madogarasu ni utsuru machi no akari ga nagarete iku"],
        [36, "高架線を渡る鉄の響きが夜に溶ける", "Koukasen o wataru tetsu no hibiki ga yoru ni tokeru"],
        [56, "誰もいない車両で古いカセットを巻き戻す", "Dare mo inai sharyou de furui kasetto o makimodosu"],
        [78, "遠い踏切の鐘が静かな風に揺れる", "Tooi fumikiri no kane ga shizuka na kaze ni yureru"],
        [102, "夜明け前の駅に白い息がほどけていく", "Yoake mae no eki ni shiroi iki ga hodokete iku"],
      ],
    }),
    makeTrack({
      id: "showcase-saebyeok", lang: "ko", title: "새벽 공기", artist: "Minho Park", album: "Taebaek Ridge", year: 2025,
      durationSec: 226, coverFile: "cover_05.jpg", coverStyle: 4, scriptLabel: "한국어 · Offline Hangul transliteration", lyricsSource: "LRCLIB · Korean Sync",
      bpm: 98, camelot: "7A", wave: "triangle", arp: [0, 2, 3, 5, 7, 5, 3, 1],
      palette: ["#70859F", "#9096A0", "#0C0C13"], mesh: ["#1A2029", "#20232B", "#111218", "#08080A"], glow: "rgba(112, 133, 159, 0.24)",
      scale: [220, 246.94, 293.66, 329.63, 392, 440, 493.88, 587.33],
      chords: [[220, 261.63, 329.63, 392], [196, 246.94, 293.66, 349.23], [174.61, 220, 261.63, 329.63], [164.81, 207.65, 246.94, 329.63]],
      lyrics: [
        [0, "태백의 능선 위로 푸른 새벽이 번진다"],
        [16, "차가운 밤공기 속에 소나무 향기가 흐른다"],
        [34, "멀리 계곡을 따라 안개가 천천히 깨어난다"],
        [52, "젖은 바위 틈으로 맑은 물소리가 울린다"],
        [72, "구름 너머로 옅은 아침 빛이 스며든다"],
      ],
    }),
    makeTrack({
      id: "showcase-belaya", lang: "ru", title: "Белая ночь", artist: "Elena Voronova", album: "Baltic Horizon", year: 2025,
      durationSec: 254, coverFile: "cover_06.jpg", coverStyle: 5, scriptLabel: "Кириллица · Offline Cyrillic transliteration", lyricsSource: "LRCLIB · Cyrillic Sync",
      bpm: 92, camelot: "6B", wave: "sine", arp: [0, 1, 2, 4, 5, 4, 2, 0],
      palette: ["#EAD9D4", "#9F9D9F", "#0C0C0C"], mesh: ["#272425", "#1F1E20", "#131214", "#08080A"], glow: "rgba(234, 217, 212, 0.18)",
      sponsorSegments: [{ start: 0, end: 9, category: "intro", label: "Intro" }],
      scale: [196, 220, 261.63, 293.66, 329.63, 392, 440, 523.25],
      chords: [[196, 246.94, 293.66, 392], [174.61, 220, 261.63, 349.23], [164.81, 196, 246.94, 329.63], [146.83, 196, 220, 293.66]],
      lyrics: [
        [0, "Над заливом не гаснет бледный северный свет"],
        [16, "Тёплый ветер листает страницы у открытых окон"],
        [34, "Мосты замерли в тихом отражении воды"],
        [54, "До самого утра звучит негромкий рояль"],
        [74, "Белая ночь бережёт шаги на пустой набережной"],
      ],
    }),
    makeTrack({
      id: "showcase-tape04", lang: "en", title: "Analog Tape Study 04", artist: "Klaus Richter", album: "Frankfurt Studio Works", year: 2024,
      durationSec: 232, coverFile: "cover_07.jpg", coverStyle: 6, scriptLabel: "English · Studio LRC", lyricsSource: "LRCLIB · Studio Sync",
      bpm: 108, camelot: "11B", wave: "triangle", arp: [0, 2, 4, 5, 6, 4, 2, 1],
      palette: ["#E6D1B6", "#57514A", "#0C0C0C"], mesh: ["#25221E", "#1D1B18", "#121110", "#08080A"], glow: "rgba(230, 209, 182, 0.20)",
      scale: [246.94, 277.18, 329.63, 369.99, 415.3, 493.88, 554.37, 659.25],
      chords: [[246.94, 293.66, 369.99, 440], [220, 277.18, 329.63, 415.3], [196, 246.94, 293.66, 369.99], [185, 220, 277.18, 329.63]],
      lyrics: [
        [0, "Quarter-inch oxide turns steady on brass reels"],
        [16, "Warm bias hum fills the oak control room"],
        [34, "Spring reverb trails decay into quiet wood"],
        [54, "Three microphones catch the felt hammers breathing"],
        [74, "Pencil marks trace splice edits along the score"],
      ],
    }),
    makeTrack({
      id: "showcase-pavilion", lang: "en", title: "Glass Pavilion", artist: "Claire Delacroix", album: "Pavillon de Verre", year: 2025,
      durationSec: 218, coverFile: "cover_08.jpg", coverStyle: 7, scriptLabel: "English · Acoustic LRC", lyricsSource: "LRCLIB · Studio Sync",
      bpm: 102, camelot: "9B", wave: "sine", arp: [0, 4, 2, 5, 7, 4, 6, 3],
      palette: ["#D7B685", "#AA9B86", "#303021"], mesh: ["#24211A", "#1E1D17", "#141410", "#08080A"], glow: "rgba(215, 182, 133, 0.20)",
      scale: [220, 261.63, 329.63, 392, 440, 523.25, 659.25, 783.99],
      chords: [[220, 261.63, 329.63, 440], [196, 246.94, 293.66, 392], [174.61, 220, 261.63, 349.23], [164.81, 196, 246.94, 329.63]],
      lyrics: [
        [0, "Afternoon sun slants across the limestone floor"],
        [15, "Cello harmonics linger near the tall steel frame"],
        [32, "Shadows of cypress trees lengthen on the terrace"],
        [50, "Water in the courtyard holds the pale sky still"],
        [70, "Evening settles softly inside the glass pavilion"],
      ],
    }),
    makeTrack({
      id: "showcase-saltwater", lang: "en", title: "Saltwater Radio", artist: "Tide & Copper", album: "North Atlantic", year: 2025,
      durationSec: 264, coverFile: "cover_09.jpg", coverStyle: 3, scriptLabel: "English · Broadcast LRC", lyricsSource: "LRCLIB · Studio Sync",
      bpm: 114, camelot: "5A", wave: "triangle", arp: [0, 2, 4, 6, 5, 3, 2, 1],
      palette: ["#8E8E8E", "#3A3A3A", "#0C0C0C"], mesh: ["#202022", "#18181A", "#101012", "#08080A"], glow: "rgba(160, 160, 168, 0.20)",
      sponsorSegments: [{ start: 242, end: 264, category: "outro", label: "Credits" }],
      scale: [196, 233.08, 261.63, 293.66, 349.23, 392, 466.16, 523.25],
      chords: [[196, 233.08, 293.66, 392], [174.61, 220, 261.63, 349.23], [155.56, 196, 233.08, 293.66], [146.83, 196, 220, 293.66]],
      lyrics: [
        [0, "Shortwave static drifts across the harbour buoy"],
        [16, "Shipping forecasts echo past the stone breakwater"],
        [36, "Salt crust dries pale along the copper antenna"],
        [56, "Midnight watch keeps the beacon turning steady"],
      ],
    }),
    makeTrack({
      id: "showcase-cedar", lang: "en", title: "Cedar & Brass", artist: "Kamal & Strings", album: "Acoustic Sessions IV", year: 2026,
      durationSec: 242, coverFile: "cover_10.jpg", coverStyle: 1, scriptLabel: "English · Chamber LRC", lyricsSource: "LRCLIB · Studio Sync",
      bpm: 94, camelot: "4B", wave: "sine", arp: [0, 1, 3, 5, 4, 3, 2, 0],
      palette: ["#AE9368", "#2B2924", "#0C0C0C"], mesh: ["#231F19", "#1B1916", "#11100E", "#08080A"], glow: "rgba(174, 147, 104, 0.22)",
      scale: [220, 246.94, 277.18, 329.63, 369.99, 440, 493.88, 554.37],
      chords: [[220, 277.18, 329.63, 415.3], [196, 246.94, 293.66, 369.99], [174.61, 220, 277.18, 329.63], [164.81, 220, 246.94, 329.63]],
      lyrics: [
        [0, "Rosined bow meets aged cedar in the small hall"],
        [15, "Muted flugelhorn answers from the back corner"],
        [33, "Wooden floorboards hold the resonance of low strings"],
        [52, "Every breath stays close inside the ribbon mic"],
      ],
    }),
  ];

  const cloneShowcaseTracks = () => SHOWCASE_TRACKS.map((t) => ({
    ...t,
    coverUrl: coverSrc(t),
    palette: [...t.palette],
    mesh: [...t.mesh],
    sponsorSegments: (t.sponsorSegments || []).map((s) => ({ ...s })),
    lyrics: t.lyrics.map((l) => ({ ...l })),
  }));

  const isRtlText = (s) => /[\u0600-\u06FF\u0590-\u05FF]/.test(s || "");
  const hasNonLatinScript = (s) => /[\u0980-\u09FF\u0900-\u097F\u0600-\u06FF\u3040-\u30FF\uAC00-\uD7A3\u0400-\u04FF]/.test(s || "");
  const trackHasNonLatin = (tr) => Boolean(tr && (["bn", "hi", "ur", "ja", "ko", "ru", "ar"].includes(tr.lang) || tr.lyrics?.some((l) => hasNonLatinScript(l.text))));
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

  /* High-DPI Logarithmic EQ Curve Renderer (shared across Homepage, Studio, TV) */
  function drawLogEqCurve(canvas, bands, isPure = false, gridOpts = {}) {
    if (!canvas) return;
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    const rect = canvas.getBoundingClientRect();
    const cssW = Math.max(320, Math.round(canvas.clientWidth || rect.width || canvas.width));
    const cssH = Math.max(80, Math.round(canvas.clientHeight || rect.height || canvas.height));
    const targetW = Math.round(cssW * dpr), targetH = Math.round(cssH * dpr);
    if (canvas.width !== targetW || canvas.height !== targetH) { canvas.width = targetW; canvas.height = targetH; }
    const ctx = canvas.getContext("2d"); if (!ctx) return;
    ctx.save(); ctx.scale(dpr, dpr);
    ctx.clearRect(0, 0, cssW, cssH);

    const isLight = document.documentElement.dataset.theme === "light";
    const padL = gridOpts.padL ?? 8, padR = gridOpts.padR ?? 8, padT = gridOpts.padT ?? 18, padB = gridOpts.padB ?? 24;
    const plotW = Math.max(100, cssW - padL - padR), plotH = Math.max(40, cssH - padT - padB);
    const midY = padT + plotH * 0.5;
    const faderCols = canvas.parentElement?.querySelectorAll(".eq-fader-col");
    let domCenters = null;
    if (faderCols && faderCols.length === EQ_FREQS.length && rect.width > 0) {
      const cLeft = rect.left + (canvas.clientLeft || 0);
      const cWidth = canvas.clientWidth || rect.width;
      const rects = Array.from(faderCols, (node) => node.getBoundingClientRect());
      if (rects.every((r) => r.width > 0) && Math.abs(rects[0].top - rects[rects.length - 1].top) < 8) {
        domCenters = rects.map((r) => Math.max(padL, Math.min(cWidth - padR, (r.left + r.width * 0.5) - cLeft)));
      }
    }
    const bandX = (idx) => {
      if (domCenters) return domCenters[idx];
      const gap = 7.2, colW = (cssW - (EQ_FREQS.length - 1) * gap) / EQ_FREQS.length;
      return idx * (colW + gap) + colW * 0.5;
    };

    ctx.strokeStyle = isLight ? "rgba(17, 17, 19, 0.08)" : "rgba(255, 255, 255, 0.08)";
    ctx.fillStyle = isLight ? "rgba(17, 17, 19, 0.54)" : "rgba(245, 245, 247, 0.48)";
    ctx.font = '500 10px ui-monospace, SFMono-Regular, Menlo, monospace';
    ctx.lineWidth = 1;

    for (const db of [12, 6, 0, -6, -12]) {
      const y = Math.round(midY - (db / 12) * (plotH * 0.44)) + 0.5;
      ctx.beginPath();
      if (db !== 0) ctx.setLineDash([3, 4]); else ctx.setLineDash([]);
      ctx.strokeStyle = db === 0 ? (isLight ? "rgba(17,17,19,0.16)" : "rgba(255,255,255,0.16)") : (isLight ? "rgba(17,17,19,0.06)" : "rgba(255,255,255,0.06)");
      ctx.moveTo(padL, y); ctx.lineTo(cssW - padR, y); ctx.stroke();
      if (db === 12 || db === 0 || db === -12) {
        ctx.textAlign = "left";
        ctx.fillText(db > 0 ? `+${db}` : String(db), 10, y - 4);
      }
    }
    ctx.setLineDash([]);

    EQ_FREQS.forEach((hz, idx) => {
      const x = Math.round(bandX(idx)) + 0.5;
      ctx.strokeStyle = isLight ? "rgba(17, 17, 19, 0.05)" : "rgba(255, 255, 255, 0.05)";
      ctx.beginPath(); ctx.moveTo(x, padT); ctx.lineTo(x, padT + plotH); ctx.stroke();
      ctx.textAlign = "center";
      ctx.fillText(EQ_LABELS[idx], x, cssH - 6);
    });

    const pts = EQ_FREQS.map((hz, i) => ({
      x: bandX(i),
      y: midY - ((isPure ? 0 : (bands[i] || 0)) / 12) * (plotH * 0.44),
    }));
    const strokeCol = isPure ? (isLight ? "#15803D" : "#22C58B") : (isLight ? "#C97B18" : "#F2A93B");

    // Subtle under-curve gradient fill
    ctx.beginPath();
    ctx.moveTo(padL, midY);
    ctx.lineTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i += 1) {
      const mx = (pts[i].x + pts[i + 1].x) * 0.5, my = (pts[i].y + pts[i + 1].y) * 0.5;
      ctx.quadraticCurveTo(pts[i].x, pts[i].y, mx, my);
    }
    ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y);
    ctx.lineTo(cssW - padR, midY);
    ctx.closePath();
    const fillGrad = ctx.createLinearGradient(0, padT, 0, padT + plotH);
    fillGrad.addColorStop(0, isPure ? "rgba(34, 197, 139, 0.14)" : "rgba(242, 169, 59, 0.14)");
    fillGrad.addColorStop(0.5, "rgba(0, 0, 0, 0)");
    fillGrad.addColorStop(1, isPure ? "rgba(34, 197, 139, 0.10)" : "rgba(242, 169, 59, 0.10)");
    ctx.fillStyle = fillGrad;
    ctx.fill();

    // Precision curve line
    ctx.beginPath();
    ctx.moveTo(padL, pts[0].y);
    ctx.lineTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i += 1) {
      const mx = (pts[i].x + pts[i + 1].x) * 0.5, my = (pts[i].y + pts[i + 1].y) * 0.5;
      ctx.quadraticCurveTo(pts[i].x, pts[i].y, mx, my);
    }
    ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y);
    ctx.lineTo(cssW - padR, pts[pts.length - 1].y);
    ctx.strokeStyle = strokeCol;
    ctx.lineWidth = 2.2;
    ctx.stroke();

    for (const p of pts) {
      ctx.beginPath(); ctx.arc(p.x, p.y, 3.2, 0, Math.PI * 2);
      ctx.fillStyle = isLight ? "#FFFFFF" : "#08080A";
      ctx.fill();
      ctx.strokeStyle = strokeCol;
      ctx.lineWidth = 1.6;
      ctx.stroke();
    }
    ctx.restore();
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

  /* Canonical Flat Geometric Sitara Brand Mark (2 arcs + central core) */
  function drawSitaraMark(ctx, cx, cy, size, alpha = 0.96, orbitAngle = 0, color = "#F5F5F7") {
    ctx.save();
    ctx.translate(cx, cy);
    ctx.scale(size / 68, size / 68);
    if (orbitAngle) ctx.rotate(orbitAngle);
    ctx.globalAlpha = alpha;
    ctx.fillStyle = color;
    const d2r = Math.PI / 180;
    const drawArc = (aStart, aEnd) => {
      ctx.beginPath();
      ctx.arc(0, 0, 28.5, aStart * d2r, aEnd * d2r, false);
      ctx.arc(0, 0, 19.0, aEnd * d2r, aStart * d2r, true);
      ctx.closePath();
      ctx.fill();
    };
    drawArc(160, -52);
    drawArc(-20, 128);
    ctx.beginPath();
    ctx.arc(0, 0, 8, 0, Math.PI * 2);
    ctx.fill();
    ctx.restore();
  }

  function coverStyleIndex(palette, styleOrSeed) {
    if (typeof styleOrSeed === "number" && Number.isFinite(styleOrSeed)) return ((styleOrSeed | 0) % 8 + 8) % 8;
    const raw = String(styleOrSeed || (palette || []).join(","));
    let h = 2166136261;
    for (let i = 0; i < raw.length; i += 1) h = Math.imul(h ^ raw.charCodeAt(i), 16777619);
    return (h >>> 0) % 8;
  }

  function drawProceduralCover(ctx, x, y, s, palette, energy = 0, orbitAngle = 0, styleOrSeed = null) {
    const [c1, c2, c3] = palette?.length >= 3 ? palette : ["#47444A", "#BC866E", "#0C0C0C"];
    const style = coverStyleIndex(palette, styleOrSeed), pulse = energy * 0.04;
    ctx.save(); ctx.translate(x, y); ctx.beginPath(); ctx.rect(0, 0, s, s); ctx.clip();
    const bg = ctx.createLinearGradient(0, 0, s, s); bg.addColorStop(0, c3); bg.addColorStop(0.55, c2); bg.addColorStop(1, "#08080A");
    ctx.fillStyle = bg; ctx.fillRect(0, 0, s, s);
    if (style % 2 === 0) {
      const glow = ctx.createRadialGradient(s * 0.68, s * 0.30, 0, s * 0.68, s * 0.30, s * 0.62);
      glow.addColorStop(0, c1); glow.addColorStop(1, "rgba(0,0,0,0)");
      ctx.globalAlpha = 0.28 + energy * 0.12; ctx.fillStyle = glow; ctx.fillRect(0, 0, s, s);
      ctx.globalAlpha = 1; drawSitaraMark(ctx, s * 0.5, s * 0.5, s * 0.42, 0.92, orbitAngle, "#F5F5F7");
    } else {
      const cx = s * 0.5, cy = s * 0.5, r = s * (0.36 + pulse * 0.3);
      ctx.beginPath(); ctx.arc(cx, cy, r, 0, Math.PI * 2); ctx.fillStyle = "#0D0D10"; ctx.fill();
      for (let k = 0.48; k <= 0.92; k += 0.14) { ctx.beginPath(); ctx.arc(cx, cy, r * k, 0, Math.PI * 2); ctx.strokeStyle = "rgba(245,245,247,0.10)"; ctx.lineWidth = Math.max(1, s * 0.004); ctx.stroke(); }
      ctx.beginPath(); ctx.arc(cx, cy, r * 0.30, 0, Math.PI * 2); ctx.fillStyle = c1; ctx.fill();
      ctx.beginPath(); ctx.arc(cx, cy, r * 0.08, 0, Math.PI * 2); ctx.fillStyle = "#08080A"; ctx.fill();
    }
    ctx.restore();
  }

  function buildStarCoverSvgDataUrl(palette, styleOrSeed = null) {
    const [c1, c2, c3] = palette?.length >= 3 ? palette : ["#BC866E", "#47444A", "#0C0C0C"];
    const style = coverStyleIndex(palette, styleOrSeed);
    const art = style % 2 === 0
      ? `<circle cx="72" cy="34" r="36" fill="${c1}" fill-opacity="0.24"/><path d="M 27.22,63.75 A 28.50,28.50 0 0,1 71.55,31.54 L 65.70,39.03 A 19.00,19.00 0 0,0 36.15,60.50 Z" fill="#F5F5F7"/><path d="M 80.78,44.25 A 28.50,28.50 0 0,1 36.45,76.46 L 42.30,68.97 A 19.00,19.00 0 0,0 71.85,47.50 Z" fill="#F5F5F7"/><circle cx="54" cy="54" r="8" fill="#F5F5F7"/>`
      : `<circle cx="54" cy="54" r="36" fill="#0B0B0E"/><circle cx="54" cy="54" r="24" fill="none" stroke="#F5F5F7" stroke-opacity="0.14" stroke-width="1"/><circle cx="54" cy="54" r="11" fill="${c1}"/><circle cx="54" cy="54" r="3" fill="#08080A"/>`;
    return `url("data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0%" stop-color="${c3}"/><stop offset="55%" stop-color="${c2}"/><stop offset="100%" stop-color="#08080A"/></linearGradient></defs><rect width="108" height="108" fill="url(#g)"/>${art}</svg>`)}")`;
  }

  function applyTrackAtmosphere(track, shaderEngine, immediate = false) {
    const root = document.documentElement.style;
    const isLight = document.documentElement.dataset.theme === "light";
    const mesh = isLight ? ["#F6F5F2", "#ECEAE4", "#F2F0EB", "#F6F5F2"] : (track?.mesh || ["#18181C", "#222228", "#101014", "#08080A"]);
    root.setProperty("--mesh-1", mesh[0]);
    root.setProperty("--mesh-2", mesh[1]);
    root.setProperty("--mesh-3", mesh[2]);
    root.setProperty("--cover-glow", isLight ? "rgba(17, 17, 19, 0.14)" : (track?.glow || "rgba(0, 0, 0, 0.50)"));
    shaderEngine?.setPalette(mesh, immediate);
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
    if (!slot.host || !slot.rows.length) return;
    const prev = slot.lastActive, changed = prev !== ai;
    if (changed) {
      slot.rows.forEach((row, i) => {
        row.btn.classList.toggle("is-active", i === ai);
        row.btn.classList.toggle("is-past", i < ai);
        row.btn.classList.toggle("is-upcoming", i > ai);
        row.btn.classList.toggle("is-near", Math.abs(i - ai) === 1);
        if (i !== ai) clearKaraokeSweep(row.words);
      });
      slot.lastActive = ai;
    }
    updateKaraokeSweep(slot.rows[ai].words, lineFrac);
    if ((changed || immediate) && slot.rows[ai].btn.offsetParent !== null && slot.host.offsetParent !== null) {
      const top = ai <= pinTop ? 0 : Math.max(0, slot.rows[ai].btn.offsetTop - slot.host.clientHeight * scrollBias);
      if (typeof slot.host.scrollTo === "function") slot.host.scrollTo({ top, behavior: immediate || isReducedMotion() ? "auto" : "smooth" });
      else slot.host.scrollTop = top;
    }
  }

  function buildLyricRows(slot, track, cls, showRom, trFn, onLineClick, emptyText = "") {
    if (!slot.host) return;
    slot.rows = [];
    slot.lastActive = -1;
    if (!track?.lyrics?.length) return emptyText ? slot.host.replaceChildren(el("p", { class: "panel-note", style: { padding: "1.5rem 0" }, text: emptyText })) : slot.host.replaceChildren();
    const allowRom = Boolean(showRom) && trackHasNonLatin(track);
    const frag = document.createDocumentFragment();
    track.lyrics.forEach((line, i) => {
      const main = el("span", { class: `${cls}__main` }), words = buildKaraokeSpans(main, line.text);
      const rom = allowRom ? (line.rom || (trFn ? trFn(line.text) : "")) : "";
      const btn = el("button", { type: "button", class: `${cls}${track.rtl || isRtlText(line.text) ? ` ${cls}--rtl` : ""}`, ...(track.lang ? { lang: track.lang } : {}), dataset: { idx: String(i) }, onClick: () => onLineClick(line, i) }, main, allowRom && rom ? el("span", { class: `${cls}__rom`, text: rom }) : null);
      slot.rows.push({ btn, words });
      frag.appendChild(btn);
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
    assetPrefix, coverSrc, trackHasNonLatin,
    rgbToOklch: (r, g, b) => window.SitaraCore?.rgbToOklch(r, g, b), oklchToRgb: (l, c, h) => window.SitaraCore?.oklchToRgb(l, c, h),
    extractOklchPalette: (rgba, w, h) => window.SitaraCore?.extractOklchPalette(rgba, w, h),
    isRtlText, hasNonLatinScript, transliterateText, isReducedMotion, $, $$, el, setText, setHidden, toggleCls,
    bindEv, bindClick, bindClicks, bindChange, bindChanges, bindRange, bindRanges, bindRadioGroup, renderSeg, fillSelect, buildEqBands, renderSignalList, drawLogEqCurve, formatTime,
    createEqFilters, createLimiter, createDspCore, triggerSynthStep, drawSitaraMark, drawProceduralCover, buildStarCoverSvgDataUrl, applyTrackAtmosphere,
    buildKaraokeSpans, updateKaraokeSweep, clearKaraokeSweep, syncKaraokeSlot, buildLyricRows, stepLyricSlots,
  };
})();
