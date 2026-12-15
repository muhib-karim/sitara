/* Sitara Web Studio v3.0 APEX Runtime
 * WebGL2 Audio-Reactive Shader, Dual-Deck Equal-Power AutoMix, 5-Node Photon Signal Path
 * with Genuine 1-Tap Pure Bypass, Spatial Soundstage, Analog Warmth, 4-Style Lyrics Poster
 * PNG Studio, Zero-Cloud Taste DNA Replay, and 10-Foot Living Cinema Mode.
 */
(() => {
  "use strict";

  const reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");
  const isReducedMotion = () => reducedMotionQuery.matches;

  /* Register PWA Service Worker */
  if ("serviceWorker" in navigator) {
    window.addEventListener("load", () => {
      navigator.serviceWorker.register("./sw.js").catch(() => {});
    });
  }

  /* --------------------------------------------------------------------------
   * 1. Localization (English & Bangla) + Official 7 Palettes + 10 EQ Presets
   * ------------------------------------------------------------------------ */
  const I18N = {
    en: {
      navStage: "Now Playing",
      navStageShort: "Playing",
      navLibrary: "Library",
      navEq: "Equalizer",
      navEqShort: "EQ",
      navConnect: "Connect & Settings",
      navSettingsShort: "Settings",
      playlistsTitle: "Playlists",
      addFiles: "Add audio or LRC",
      cinemaBtn: "Cinema",
      cinemaBtnFull: "Cinema Mode (C)",
      drawerBtn: "Lyrics",
      ambientVisLabel: "Ambient visualizer",
      visOff: "Off",
      visOrbital: "Orbital",
      visBars: "Spectrum",
      speedLabel: "Speed",
      sleepLabel: "Sleep timer",
      addToPlaylist: "Add to active playlist",
      quickQueueHeading: "Tracks ready to play",
      importLocalShort: "Drop or pick local audio",
      dropTitle: "Drop MP3, FLAC, OGG, WAV, M4A, Opus, or LRC files here",
      dropSub: "Audio plays locally through Web Audio DSP with in-browser ID3 tag and cover extraction. Nothing is uploaded.",
      chooseFiles: "Choose local files",
      libAll: "All tracks",
      libLiked: "Liked",
      libLocal: "Local files",
      libPlaylists: "Playlists",
      newPlaylist: "New playlist",
      eqEnable: "10-band EQ",
      eqLimiter: "Peak limiter",
      preampLabel: "Preamp",
      resetBtn: "Reset flat",
      connectHeading: "Sitara Connect LAN Remote",
      connectDesc: "Control a running Sitara Android or Desktop SitaraConnectServer on your local Wi-Fi network with its six-digit pairing PIN.",
      connectUrlLabel: "Host address",
      connectPinLabel: "Six-digit PIN",
      connectBtn: "Pair and connect",
      disconnectBtn: "Disconnect",
      connectIdle: "Local Web Audio engine active.",
      backupHeading: "Sitara Library Backup (JSON)",
      backupDesc: "Export and restore likes, playlists, play history, and settings using Sitara's schema version 2 JSON format.",
      exportBackup: "Export backup JSON",
      importBackup: "Restore backup JSON",
      appearHeading: "Appearance and Language",
      appearDesc: "Pick any of Sitara's seven calibrated palettes, enable pure AMOLED black, or switch interface language between English and Bangla.",
      amoledLabel: "Pure Black AMOLED (suppress shader backdrop)",
      tabLyrics: "Lyrics",
      tabQueue: "Up Next",
      tabQuickEq: "EQ",
      translitToggle: "Offline transliteration",
      lrclibBtn: "Fetch LRCLIB",
      timingLabel: "Timing",
      shuffleRemaining: "Shuffle remaining",
      openFullEq: "Open 10-band faders",
    },
    bn: {
      navStage: "এখন চলছে",
      navStageShort: "চলছে",
      navLibrary: "লাইব্রেরি",
      navEq: "ইকুয়ালাইজার",
      navEqShort: "ইকিউ",
      navConnect: "কানেক্ট ও সেটিংস",
      navSettingsShort: "সেটিংস",
      playlistsTitle: "প্লেলিস্ট",
      addFiles: "অডিও বা LRC যোগ করুন",
      cinemaBtn: "সিনেমা",
      cinemaBtnFull: "সিনেমা মোড (C)",
      drawerBtn: "লিরিকস",
      ambientVisLabel: "ভিজ্যুয়ালাইজার",
      visOff: "বন্ধ",
      visOrbital: "কক্ষপথ",
      visBars: "স্পেকট্রাম",
      speedLabel: "গতি",
      sleepLabel: "স্লিপ টাইমার",
      addToPlaylist: "প্লেলিস্টে যোগ করুন",
      quickQueueHeading: "চালানোর জন্য প্রস্তুত গান",
      importLocalShort: "ফাইল বেছে নিন বা ছাড়ুন",
      dropTitle: "MP3, FLAC, OGG, WAV, M4A, Opus বা LRC ফাইল এখানে ছাড়ুন",
      dropSub: "সব অডিও ব্রাউজারের Web Audio DSP দিয়ে চলে। কোনো ফাইল সার্ভারে আপলোড হয় না।",
      chooseFiles: "লোকাল ফাইল বেছে নিন",
      libAll: "সব গান",
      libLiked: "পছন্দের গান",
      libLocal: "লোকাল ফাইল",
      libPlaylists: "প্লেলিস্ট",
      newPlaylist: "নতুন প্লেলিস্ট",
      eqEnable: "১০-ব্যান্ড ইকুয়ালাইজার",
      eqLimiter: "পিক লিমিটার",
      preampLabel: "প্রিঅ্যাম্প",
      resetBtn: "ফ্ল্যাট রিসেট",
      connectHeading: "Sitara Connect ল্যান রিমোট",
      connectDesc: "একই ওয়াই-ফাই নেটওয়ার্কে থাকা Sitara Android বা Desktop প্লেয়ার ছয় সংখ্যার পিন দিয়ে নিয়ন্ত্রণ করুন।",
      connectUrlLabel: "হোস্ট ঠিকানা",
      connectPinLabel: "ছয় সংখ্যার পিন",
      connectBtn: "পেয়ার ও সংযুক্ত করুন",
      disconnectBtn: "বিচ্ছিন্ন করুন",
      connectIdle: "লোকাল Web Audio ইঞ্জিন সক্রিয়।",
      backupHeading: "Sitara লাইব্রেরি ব্যাকআপ (JSON)",
      backupDesc: "Sitara স্কিমা সংস্করণ ২ JSON ফাইলে পছন্দের গান, প্লেলিস্ট এবং সেটিংস এক্সপোর্ট ও রিস্টোর করুন।",
      exportBackup: "ব্যাকআপ এক্সপোর্ট করুন",
      importBackup: "ব্যাকআপ রিস্টোর করুন",
      appearHeading: "চেহারা ও ভাষা",
      appearDesc: "Sitara-এর সাতটি প্যালেট, খাঁটি কালো AMOLED বা ইংরেজি ও বাংলা ভাষা বেছে নিন।",
      amoledLabel: "খাঁটি কালো AMOLED",
      tabLyrics: "লিরিকস",
      tabQueue: "পরবর্তী গান",
      tabQuickEq: "ইকিউ",
      translitToggle: "অফলাইন লিপ্যন্তর",
      lrclibBtn: "LRCLIB থেকে আনুন",
      timingLabel: "টাইমিং",
      shuffleRemaining: "বাকি গান এলোমেলো",
      openFullEq: "১০-ব্যান্ড ফেডার খুলুন",
    },
  };

  const PALETTES = [
    { id: "sitara", en: "Sitara", bn: "সিতারা", swatch: "#FA2D48", accent: "CRIMSON", tone: "NEUTRAL" },
    { id: "saffron-dusk", en: "Saffron dusk", bn: "জাফরানি গোধূলি", swatch: "#FF9F1C", accent: "SAFFRON", tone: "WARM" },
    { id: "lotus", en: "Lotus", bn: "পদ্ম", swatch: "#FF6B94", accent: "ROSE", tone: "WARM" },
    { id: "indigo-ink", en: "Indigo ink", bn: "নীল কালি", swatch: "#A685FF", accent: "VIOLET", tone: "INK" },
    { id: "harbour", en: "Harbour", bn: "বন্দর", swatch: "#4CA3FF", accent: "BLUE", tone: "COOL" },
    { id: "monsoon", en: "Monsoon", bn: "বর্ষা", swatch: "#2AD6C2", accent: "TEAL", tone: "COOL" },
    { id: "tea-garden", en: "Tea garden", bn: "চা বাগান", swatch: "#68D458", accent: "GREEN", tone: "GREEN" },
  ];

  const EQ_FREQS = [31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const EQ_LABELS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"];

  const EQ_PRESETS = [
    { id: "flat", en: "Flat", bn: "ফ্ল্যাট", bands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0] },
    { id: "bass", en: "Bass boost", bn: "বেস বুস্ট", bands: [6, 5, 4, 2, 0, 0, 0, 0, 0, 0] },
    { id: "treble", en: "Treble boost", bn: "ট্রেবল বুস্ট", bands: [0, 0, 0, 0, 0, 1, 2, 4, 5, 6] },
    { id: "vocal", en: "Vocal", bn: "ভোকাল", bands: [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1] },
    { id: "rock", en: "Rock", bn: "রক", bands: [4, 3, 1, -1, -2, -1, 1, 3, 4, 4] },
    { id: "pop", en: "Pop", bn: "পপ", bands: [-1, 0, 2, 3, 4, 3, 1, 0, -1, -1] },
    { id: "classical", en: "Classical", bn: "ক্লাসিক্যাল", bands: [3, 2, 1, 0, 0, 0, -1, 0, 2, 3] },
    { id: "electronic", en: "Electronic", bn: "ইলেকট্রনিক", bands: [5, 4, 1, 0, -2, 1, 0, 2, 4, 5] },
    { id: "acoustic", en: "Acoustic", bn: "অ্যাকুস্টিক", bands: [3, 2, 1, 1, 2, 2, 3, 3, 2, 1] },
    { id: "late-night", en: "Late night", bn: "গভীর রাত", bands: [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3] },
  ];

  /* --------------------------------------------------------------------------
   * 2. Offline Multi-Script Transliteration Engine (6 Scripts)
   * ------------------------------------------------------------------------ */
  const BN_IND = { "অ": "o", "আ": "a", "ই": "i", "ঈ": "ii", "উ": "u", "ঊ": "uu", "ঋ": "ri", "এ": "e", "ঐ": "oi", "ও": "o", "ঔ": "ou" };
  const BN_CON = {
    "ক": "k", "খ": "kh", "গ": "g", "ঘ": "gh", "ঙ": "ng", "চ": "ch", "ছ": "chh", "জ": "j", "ঝ": "jh", "ঞ": "n",
    "ট": "t", "ঠ": "th", "ড": "d", "ঢ": "dh", "ণ": "n", "ত": "t", "থ": "th", "দ": "d", "ধ": "dh", "ন": "n",
    "প": "p", "ফ": "ph", "ব": "b", "ভ": "bh", "ম": "m", "য": "j", "র": "r", "ল": "l", "শ": "sh", "ষ": "sh",
    "স": "s", "হ": "h", "ড়": "r", "ঢ়": "rh", "য়": "y", "ৎ": "t",
  };
  const BN_MATRA = { "া": "a", "ি": "i", "ী": "i", "ু": "u", "ূ": "u", "ৃ": "ri", "ে": "e", "ৈ": "oi", "ো": "o", "ৌ": "ou" };
  const BN_SIGN = { "ং": "ng", "ঃ": "h", "ঁ": "n" };

  const HI_IND = { "अ": "a", "आ": "aa", "इ": "i", "ई": "ee", "उ": "u", "ऊ": "oo", "ऋ": "ri", "ए": "e", "ऐ": "ai", "ओ": "o", "औ": "au" };
  const HI_CON = {
    "क": "k", "ख": "kh", "ग": "g", "घ": "gh", "ङ": "ng", "च": "ch", "छ": "chh", "ज": "j", "झ": "jh", "ञ": "n",
    "ट": "t", "ठ": "th", "ड": "d", "ढ": "dh", "ण": "n", "त": "t", "थ": "th", "द": "d", "ध": "dh", "न": "n",
    "प": "p", "फ": "ph", "ब": "b", "भ": "bh", "म": "m", "य": "y", "र": "r", "ल": "l", "व": "v", "श": "sh",
    "ष": "sh", "स": "s", "ह": "h", "ड़": "r", "ढ़": "rh", "क़": "q", "ख़": "kh", "ग़": "gh", "ज़": "z", "फ़": "f",
  };
  const HI_MATRA = { "ा": "aa", "ि": "i", "ी": "ee", "ु": "u", "ू": "oo", "ृ": "ri", "े": "e", "ै": "ai", "ो": "o", "ौ": "au" };
  const HI_SIGN = { "ं": "n", "ँ": "n", "ः": "h" };

  const URDU_MAP = {
    "ا": "a", "آ": "aa", "ب": "b", "پ": "p", "ت": "t", "ٹ": "t", "ث": "s", "ج": "j", "چ": "ch", "ح": "h",
    "خ": "kh", "د": "d", "ڈ": "d", "ذ": "z", "ر": "r", "ڑ": "r", "ز": "z", "ژ": "zh", "س": "s", "ش": "sh",
    "ص": "s", "ض": "z", "ط": "t", "ظ": "z", "ع": "a", "غ": "gh", "ف": "f", "ق": "q", "ک": "k", "ك": "k",
    "گ": "g", "ل": "l", "م": "m", "ن": "n", "ں": "n", "و": "o", "ہ": "h", "ھ": "h", "ء": "'", "ی": "i",
    "ي": "i", "ے": "e", "ِ": "e", "َ": "a", "ُ": "u",
  };

  const KANA_MAP = {
    "きゃ": "kya", "きゅ": "kyu", "きょ": "kyo", "しゃ": "sha", "しゅ": "shu", "しょ": "sho",
    "ちゃ": "cha", "ちゅ": "chu", "ちょ": "cho", "にゃ": "nya", "にゅ": "nyu", "にょ": "nyo",
    "ひゃ": "hya", "ひゅ": "hyu", "ひょ": "hyo", "みゃ": "mya", "みゅ": "myu", "みょ": "myo",
    "りゃ": "rya", "りゅ": "ryu", "りょ": "ryo", "ぎゃ": "gya", "ぎゅ": "gyu", "ぎょ": "gyo",
    "じゃ": "ja", "じゅ": "ju", "じょ": "jo", "びゃ": "bya", "びゅ": "byu", "びょ": "byo",
    "ぴゃ": "pya", "ぴゅ": "pyu", "ぴょ": "pyo",
    "あ": "a", "い": "i", "う": "u", "え": "e", "お": "o", "か": "ka", "き": "ki", "く": "ku", "け": "ke", "こ": "ko",
    "さ": "sa", "し": "shi", "す": "su", "せ": "se", "そ": "so", "た": "ta", "ち": "chi", "つ": "tsu", "て": "te", "と": "to",
    "な": "na", "に": "ni", "ぬ": "nu", "ね": "ne", "の": "no", "は": "ha", "ひ": "hi", "ふ": "fu", "へ": "he", "ほ": "ho",
    "ま": "ma", "み": "mi", "む": "mu", "め": "me", "も": "mo", "や": "ya", "ゆ": "yu", "よ": "yo",
    "ら": "ra", "り": "ri", "る": "ru", "れ": "re", "ろ": "ro", "わ": "wa", "を": "o", "ん": "n",
    "が": "ga", "ぎ": "gi", "ぐ": "gu", "げ": "ge", "ご": "go", "ざ": "za", "じ": "ji", "ず": "zu", "ぜ": "ze", "ぞ": "zo",
    "だ": "da", "ぢ": "ji", "づ": "zu", "で": "de", "ど": "do", "ば": "ba", "び": "bi", "ぶ": "bu", "べ": "be", "ぼ": "bo",
    "ぱ": "pa", "ぴ": "pi", "ぷ": "pu", "ぺ": "pe", "ぽ": "po", "ぁ": "a", "ぃ": "i", "ぅ": "u", "ぇ": "e", "ぉ": "o", "ー": "-",
  };

  const CYR_MAP = {
    "а": "a", "б": "b", "в": "v", "г": "g", "д": "d", "е": "e", "ё": "yo", "ж": "zh", "з": "z", "и": "i", "й": "y",
    "к": "k", "л": "l", "м": "m", "н": "n", "о": "o", "п": "p", "р": "r", "с": "s", "т": "t", "у": "u", "ф": "f",
    "х": "kh", "ц": "ts", "ч": "ch", "ш": "sh", "щ": "shch", "ъ": "", "ы": "y", "ь": "", "э": "e", "ю": "yu", "я": "ya",
  };

  const HANGUL_LEAD = ["g", "kk", "n", "d", "tt", "r", "m", "b", "pp", "s", "ss", "", "j", "jj", "ch", "k", "t", "p", "h"];
  const HANGUL_VOWEL = ["a", "ae", "ya", "yae", "eo", "e", "yeo", "ye", "o", "wa", "wae", "oe", "yo", "u", "wo", "we", "wi", "yu", "eu", "ui", "i"];
  const HANGUL_TAIL = ["", "k", "k", "k", "n", "n", "n", "t", "l", "l", "l", "l", "l", "l", "l", "l", "m", "p", "p", "t", "t", "ng", "t", "t", "k", "t", "p", "t"];

  function isRtlText(str) {
    return /[\u0600-\u06FF\u0590-\u05FF]/.test(str || "");
  }

  function hasNonLatinScript(str) {
    return /[\u0980-\u09FF\u0900-\u097F\u0600-\u06FF\u3040-\u30FF\uAC00-\uD7A3\u0400-\u04FF]/.test(str || "");
  }

  function transliterateIndic(text, ind, con, matra, sign, virama, inherent) {
    let out = "";
    const chars = Array.from(text);
    for (let i = 0; i < chars.length; i += 1) {
      const ch = chars[i];
      const next = chars[i + 1];
      if (ind[ch]) {
        out += ind[ch];
      } else if (con[ch]) {
        out += con[ch];
        if (next === virama) i += 1;
        else if (matra[next]) { out += matra[next]; i += 1; }
        else if (next && (con[next] || ind[next] || sign[next])) out += inherent;
      } else if (matra[ch]) out += matra[ch];
      else if (sign[ch]) out += sign[ch];
      else if (ch !== virama) out += ch;
    }
    return out;
  }

  function transliterateText(text) {
    if (!text || !hasNonLatinScript(text)) return "";
    if (/[\u0980-\u09FF]/.test(text)) return transliterateIndic(text, BN_IND, BN_CON, BN_MATRA, BN_SIGN, "্", "o").trim();
    if (/[\u0900-\u097F]/.test(text)) return transliterateIndic(text, HI_IND, HI_CON, HI_MATRA, HI_SIGN, "्", "a").trim();
    if (/[\u0600-\u06FF]/.test(text)) return Array.from(text).map((c) => (URDU_MAP[c] !== undefined ? URDU_MAP[c] : c)).join("").trim();
    if (/[\u3040-\u30FF]/.test(text)) {
      const hira = text.replace(/[\u30A1-\u30F6]/g, (c) => String.fromCharCode(c.charCodeAt(0) - 0x60));
      let out = "";
      for (let i = 0; i < hira.length; i += 1) {
        if (hira[i] === "っ") {
          const next = KANA_MAP[hira.slice(i + 1, i + 3)] || KANA_MAP[hira[i + 1]] || "";
          if (next) out += next[0];
          continue;
        }
        const pair = hira.slice(i, i + 2);
        if (KANA_MAP[pair]) { out += KANA_MAP[pair]; i += 1; }
        else if (KANA_MAP[hira[i]]) out += KANA_MAP[hira[i]];
        else out += hira[i];
      }
      return out.trim();
    }
    if (/[\uAC00-\uD7A3]/.test(text)) {
      let out = "";
      for (const ch of text) {
        const code = ch.charCodeAt(0);
        if (code >= 0xac00 && code <= 0xd7a3) {
          const idx = code - 0xac00;
          out += HANGUL_LEAD[Math.floor(idx / 588)] + HANGUL_VOWEL[Math.floor((idx % 588) / 28)] + HANGUL_TAIL[idx % 28];
        } else out += ch;
      }
      return out.trim();
    }
    if (/[\u0400-\u04FF]/.test(text)) {
      return Array.from(text).map((ch) => {
        const low = ch.toLowerCase();
        if (CYR_MAP[low] === undefined) return ch;
        const res = CYR_MAP[low];
        return ch !== low && res ? res[0].toUpperCase() + res.slice(1) : res;
      }).join("").trim();
    }
    return "";
  }

  /* --------------------------------------------------------------------------
   * 3. LRC Parser + ID3v2 Pure-JS Metadata & Cover Art Extractor
   * ------------------------------------------------------------------------ */
  const coreBridge = window.SitaraCore || null;
  if (coreBridge && typeof coreBridge.initWasm === "function") {
    coreBridge.initWasm().catch(() => {});
  }

  function parseLrc(rawText, durationSec = 0) {
    if (coreBridge && typeof coreBridge.parseLrc === "function") {
      return coreBridge.parseLrc(rawText, transliterateText, durationSec ? durationSec * 1000 : 0);
    }
    const lines = [];
    let offsetMs = 0;
    const rawLines = String(rawText || "").split(/\r?\n/);

    for (const raw of rawLines) {
      const offMatch = raw.match(/\[offset:\s*(-?\d+)\]/i);
      if (offMatch) { offsetMs = Number(offMatch[1]) || 0; continue; }
      const stamps = [...raw.matchAll(/\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]/g)];
      if (!stamps.length) continue;
      let body = raw.replace(/\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?\]/g, "").trim();
      body = body.replace(/<\d{1,3}:\d{2}(?:[.:]\d{1,3})?>/g, "").replace(/\s+/g, " ").trim();
      if (!body) continue;
      for (const m of stamps) {
        const min = Number(m[1]);
        const sec = Number(m[2]);
        const frac = m[3] ? Number(m[3].padEnd(3, "0")) / 1000 : 0;
        const timeSec = Math.max(0, min * 60 + sec + frac - offsetMs / 1000);
        lines.push({ t: timeSec, text: body, rom: transliterateText(body) });
      }
    }
    lines.sort((a, b) => a.t - b.t);
    return lines;
  }

  function parseTtml(rawXml) {
    if (coreBridge && typeof coreBridge.parseTtml === "function") {
      return coreBridge.parseTtml(rawXml, transliterateText);
    }
    return [];
  }

  function decodeId3Text(bytes, encoding) {
    try {
      if (encoding === 1 || encoding === 2) {
        const hasBom = bytes.length >= 2 && ((bytes[0] === 0xff && bytes[1] === 0xfe) || (bytes[0] === 0xfe && bytes[1] === 0xff));
        const label = encoding === 2 || (hasBom && bytes[0] === 0xfe) ? "utf-16be" : "utf-16le";
        return new TextDecoder(label).decode(hasBom ? bytes.slice(2) : bytes).replace(/\0+$/, "").trim();
      }
      if (encoding === 3) return new TextDecoder("utf-8").decode(bytes).replace(/\0+$/, "").trim();
      return new TextDecoder("iso-8859-1").decode(bytes).replace(/\0+$/, "").trim();
    } catch {
      return "";
    }
  }

  function parseId3v2(buffer) {
    const view = new DataView(buffer);
    const bytes = new Uint8Array(buffer);
    const meta = { title: "", artist: "", album: "", coverUrl: null };
    if (bytes.length < 10 || bytes[0] !== 0x49 || bytes[1] !== 0x44 || bytes[2] !== 0x33) return meta;
    const version = bytes[3];
    const tagSize = ((bytes[6] & 0x7f) << 21) | ((bytes[7] & 0x7f) << 14) | ((bytes[8] & 0x7f) << 7) | (bytes[9] & 0x7f);
    const limit = Math.min(bytes.length, 10 + tagSize);
    let offset = 10;

    while (offset + 10 < limit) {
      const id = String.fromCharCode(bytes[offset], bytes[offset + 1], bytes[offset + 2], bytes[offset + 3]);
      if (!/^[A-Z0-9]{4}$/.test(id)) break;
      const frameSize = version === 4
        ? ((bytes[offset + 4] & 0x7f) << 21) | ((bytes[offset + 5] & 0x7f) << 14) | ((bytes[offset + 6] & 0x7f) << 7) | (bytes[offset + 7] & 0x7f)
        : view.getUint32(offset + 4, false);
      if (frameSize <= 0 || offset + 10 + frameSize > limit) break;
      const payload = bytes.slice(offset + 10, offset + 10 + frameSize);

      if (id === "TIT2") meta.title = decodeId3Text(payload.slice(1), payload[0]);
      else if (id === "TPE1") meta.artist = decodeId3Text(payload.slice(1), payload[0]);
      else if (id === "TALB") meta.album = decodeId3Text(payload.slice(1), payload[0]);
      else if (id === "APIC" && !meta.coverUrl && payload.length > 16) {
        const enc = payload[0];
        let p = 1;
        let mime = "";
        while (p < payload.length && payload[p] !== 0) { mime += String.fromCharCode(payload[p]); p += 1; }
        p += 2;
        if (enc === 1 || enc === 2) {
          while (p + 1 < payload.length && !(payload[p] === 0 && payload[p + 1] === 0)) p += 2;
          p += 2;
        } else {
          while (p < payload.length && payload[p] !== 0) p += 1;
          p += 1;
        }
        if (p < payload.length) {
          const blob = new Blob([payload.slice(p)], { type: mime || "image/jpeg" });
          meta.coverUrl = URL.createObjectURL(blob);
        }
      }
      offset += 10 + frameSize;
    }
    return meta;
  }

  /* --------------------------------------------------------------------------
   * 4. Built-in Showcase Tracks (4-Pool Shader Palettes)
   * ------------------------------------------------------------------------ */
  const BUILTIN_TRACKS = [
    {
      id: "showcase-starlight",
      source: "synth",
      formatLabel: "WEB AUDIO",
      codecDetail: "32-bit Float Synth PCM",
      lang: "en",
      rtl: false,
      title: "Starlight Drift",
      artist: "Orchid Lane",
      album: "Nocturne Sessions",
      durationSec: 112,
      bpm: 118,
      palette: ["#FA2D48", "#FFD166", "#4A122C"],
      mesh: ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"],
      glow: "rgba(235, 58, 86, 0.56)",
      scale: [220.0, 261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33],
      chords: [
        [220.0, 261.63, 329.63, 392.0],
        [174.61, 220.0, 261.63, 329.63],
        [196.0, 246.94, 293.66, 392.0],
        [164.81, 246.94, 293.66, 329.63],
      ],
      arp: [0, 2, 4, 6, 5, 4, 2, 7],
      wave: "triangle",
      lyricsSource: "Built-in enhanced LRC",
      lyrics: [
        { t: 0, text: "Under a sky of crimson glass and quiet gold", rom: "" },
        { t: 14, text: "Every little star remembers how the chorus rose", rom: "" },
        { t: 28, text: "Spinning on an orbit built to carry every tone", rom: "" },
        { t: 42, text: "Nothing in the signal fades when midnight settles low", rom: "" },
        { t: 56, text: "Hold the tempo steady while the city drifts to sleep", rom: "" },
        { t: 70, text: "Warm acoustic embers glowing underneath the beat", rom: "" },
        { t: 84, text: "Every screen illuminates the rhythm in your hands", rom: "" },
        { t: 98, text: "Starlight keeps the melody alive across the night", rom: "" },
      ],
    },
    {
      id: "showcase-meghla",
      source: "synth",
      formatLabel: "WEB AUDIO",
      codecDetail: "32-bit Float Synth PCM",
      lang: "bn",
      rtl: false,
      title: "মেঘলা আকাশ",
      artist: "Srabon Collective",
      album: "Monsoon Letters",
      durationSec: 108,
      bpm: 96,
      palette: ["#2AD6C4", "#B8F8F0", "#0A3242"],
      mesh: ["#0E9F9B", "#2EE0CE", "#13426B", "#081C2E"],
      glow: "rgba(38, 212, 198, 0.52)",
      scale: [261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33, 659.25],
      chords: [
        [196.0, 261.63, 329.63, 392.0],
        [174.61, 220.0, 293.66, 349.23],
        [164.81, 246.94, 329.63, 392.0],
        [146.83, 220.0, 261.63, 329.63],
      ],
      arp: [0, 1, 3, 4, 5, 4, 3, 2],
      wave: "sine",
      lyricsSource: "Built-in enhanced LRC · Bangla",
      lyrics: [
        { t: 0, text: "মেঘলা আকাশে জমে থাকা সুর", rom: "Meghla akashe jome thaka shur" },
        { t: 15, text: "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", rom: "Brishti photay baje ochena nupur" },
        { t: 30, text: "জানালার পাশে নীরব সন্ধ্যাতারা", rom: "Janalar pashe nirob shondhyatara" },
        { t: 45, text: "ধীরে ধীরে ভেসে যায় গানের ধারা", rom: "Dhire dhire bheshe jay ganer dhara" },
        { t: 60, text: "আলোর রেখায় আঁকা মৃদু কম্পন", rom: "Alor rekhay anka mridu kompon" },
        { t: 75, text: "রাতের বুকে জাগে চেনা গুঞ্জন", rom: "Rater buke jage chena gunjon" },
        { t: 90, text: "তারার কক্ষপথে বাজে মনসুন গান", rom: "Tarar kokkhopothe baje monsoon gaan" },
      ],
    },
    {
      id: "showcase-shaam",
      source: "synth",
      formatLabel: "WEB AUDIO",
      codecDetail: "32-bit Float Synth PCM",
      lang: "ur",
      rtl: true,
      title: "شامِ ستارہ",
      artist: "Noor Ensemble",
      album: "Indigo Ink",
      durationSec: 108,
      bpm: 104,
      palette: ["#9B7BFF", "#F0D4FF", "#281352"],
      mesh: ["#784CE8", "#D9468F", "#2D1666", "#13092C"],
      glow: "rgba(155, 110, 255, 0.54)",
      scale: [220.0, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440.0],
      chords: [
        [220.0, 277.18, 329.63, 415.3],
        [174.61, 220.0, 277.18, 349.23],
        [196.0, 233.08, 293.66, 349.23],
        [164.81, 220.0, 277.18, 329.63],
      ],
      arp: [0, 2, 3, 4, 6, 5, 4, 2],
      wave: "triangle",
      lyricsSource: "Built-in enhanced LRC · Urdu RTL",
      lyrics: [
        { t: 0, text: "شام کے سائے میں چمکا ایک ستارہ", rom: "Shaam ke saaye mein chamka ek sitara" },
        { t: 15, text: "خاموش رات میں گونجا ساز تمہارا", rom: "Khamosh raat mein goonja saaz tumhara" },
        { t: 30, text: "ہلکی سی روشنی دل کے قریب آئی", rom: "Halki si roshni dil ke qareeb aayi" },
        { t: 45, text: "ہر ایک دھن نے نئی داستان سنائی", rom: "Har ek dhun ne nayi dastaan sunayi" },
        { t: 60, text: "تاروں کے مدار میں بہتی ہے صدا", rom: "Taaron ke madaar mein behti hai sadaa" },
        { t: 75, text: "رات کی گود میں جاگی میٹھی نوا", rom: "Raat ki god mein jaagi meethi nawaa" },
        { t: 90, text: "ستارہ روشن رہے صبح ہونے تک", rom: "Sitara roshan rahe subah hone tak" },
      ],
    },
    {
      id: "showcase-hoshizora",
      source: "synth",
      formatLabel: "WEB AUDIO",
      codecDetail: "32-bit Float Synth PCM",
      lang: "ja",
      rtl: false,
      title: "星空オービタル",
      artist: "Aoi Haru",
      album: "Harbour Lights",
      durationSec: 108,
      bpm: 124,
      palette: ["#4AA4FF", "#CDE8FF", "#10285A"],
      mesh: ["#2074F0", "#38D0FF", "#18337A", "#0A1538"],
      glow: "rgba(68, 162, 255, 0.54)",
      scale: [293.66, 329.63, 369.99, 440.0, 493.88, 587.33, 659.25, 739.99],
      chords: [
        [246.94, 293.66, 369.99, 440.0],
        [196.0, 246.94, 293.66, 369.99],
        [220.0, 277.18, 329.63, 440.0],
        [185.0, 220.0, 293.66, 369.99],
      ],
      arp: [0, 3, 5, 7, 6, 4, 3, 5],
      wave: "sine",
      lyricsSource: "Built-in enhanced LRC · Japanese",
      lyrics: [
        { t: 0, text: "星空の軌道をなぞる静かなビート", rom: "Hoshizora no kidou o nazoru shizuka na biito" },
        { t: 15, text: "港の灯りがリズムに揺れている", rom: "Minato no akari ga rizumu ni yurete iru" },
        { t: 30, text: "夜風をすり抜けて響く透明な声", rom: "Yokaze o surinukete hibiku toumei na koe" },
        { t: 45, text: "光る言葉たちが今重なり合う", rom: "Hikaru kotobatachi ga ima kasanariau" },
        { t: 60, text: "途切れないメロディが街を包む", rom: "Togirenai merodi ga machi o tsutsumu" },
        { t: 75, text: "指先ひとつで音色がほどける", rom: "Yubisaki hitotsu de neiro ga hodokeru" },
        { t: 90, text: "朝焼けまで続く僕らのオービット", rom: "Asayake made tsuzuku bokura no oobitto" },
      ],
    },
  ];

  /* --------------------------------------------------------------------------
   * 5. Application State, Persistence & Zero-Cloud Taste DNA Storage
   * ------------------------------------------------------------------------ */
  const STORAGE_KEY = "sitara_web_studio_v3";
  const DNA_STORAGE_KEY = "sitara_taste_dna_v3";

  const state = {
    lang: "en",
    palette: "sitara",
    amoled: false,
    view: "stage",
    visMode: "off",
    drawerTab: "lyrics",
    drawerOpen: window.innerWidth > 1120,
    tracks: BUILTIN_TRACKS.map((t) => ({ ...t })),
    queue: BUILTIN_TRACKS.map((t) => t.id),
    currentIdx: 0,
    likedIds: new Set(["showcase-starlight"]),
    playlists: [
      { id: "pl-midnight", name: "Midnight Orbit", trackIds: ["showcase-starlight", "showcase-hoshizora"] },
      { id: "pl-monsoon", name: "Monsoon Evenings", trackIds: ["showcase-meghla", "showcase-shaam"] },
    ],
    activePlaylistId: "pl-midnight",
    libFilter: "all",
    libQuery: "",
    history: [],
    isPlaying: false,
    positionSec: 15,
    shuffle: false,
    repeat: "off",
    speed: 1.0,
    volume: 0.8,
    muted: false,
    preMuteVolume: 0.8,
    pureBypass: false,
    spatialEnabled: false,
    warmthEnabled: false,
    automixSec: 6,
    eqEnabled: true,
    eqLimiter: true,
    eqBands: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
    eqPreamp: 0,
    eqPresetId: "flat",
    lyricsOffsetMs: 0,
    showTranslit: true,
    sleepMode: "0",
    sleepEndAt: 0,
    connect: { active: false, url: "", pin: "", pollId: null },
  };

  function createDemoTasteDna() {
    return {
      isDemo: true,
      tracks: {
        "showcase-starlight": { title: "Starlight Drift", artist: "Orchid Lane", lang: "en", plays: 14, seconds: 1480 },
        "showcase-meghla": { title: "মেঘলা আকাশ", artist: "Srabon Collective", lang: "bn", plays: 11, seconds: 1120 },
        "showcase-hoshizora": { title: "星空オービタル", artist: "Aoi Haru", lang: "ja", plays: 9, seconds: 940 },
        "showcase-shaam": { title: "شامِ ستارہ", artist: "Noor Ensemble", lang: "ur", plays: 7, seconds: 740 },
      },
      buckets: { dawn: 3, day: 8, dusk: 12, midnight: 18 },
      pureSeconds: 1820,
      dspSeconds: 2460,
      eqSamples: { bass: 2.4, mid: 1.1, treble: 1.6, count: 12 },
    };
  }

  let tasteDna = createDemoTasteDna();

  function loadPersistedState() {
    try {
      const raw = localStorage.getItem(STORAGE_KEY) || localStorage.getItem("sitara_web_studio_v2");
      if (raw) {
        const saved = JSON.parse(raw);
        if (saved.lang === "en" || saved.lang === "bn") state.lang = saved.lang;
        if (PALETTES.some((p) => p.id === saved.palette)) state.palette = saved.palette;
        if (typeof saved.amoled === "boolean") state.amoled = saved.amoled;
        if (Array.isArray(saved.likedIds)) state.likedIds = new Set(saved.likedIds);
        if (Array.isArray(saved.playlists) && saved.playlists.length) state.playlists = saved.playlists;
        if (Array.isArray(saved.eqBands) && saved.eqBands.length === 10) state.eqBands = saved.eqBands;
        if (typeof saved.eqPreamp === "number") state.eqPreamp = saved.eqPreamp;
        if (typeof saved.eqEnabled === "boolean") state.eqEnabled = saved.eqEnabled;
        if (typeof saved.eqLimiter === "boolean") state.eqLimiter = saved.eqLimiter;
        if (typeof saved.pureBypass === "boolean") state.pureBypass = saved.pureBypass;
        if (typeof saved.spatialEnabled === "boolean") state.spatialEnabled = saved.spatialEnabled;
        if (typeof saved.warmthEnabled === "boolean") state.warmthEnabled = saved.warmthEnabled;
        if (typeof saved.automixSec === "number") state.automixSec = saved.automixSec;
        if (typeof saved.lyricsOffsetMs === "number") state.lyricsOffsetMs = saved.lyricsOffsetMs;
        if (typeof saved.volume === "number") state.volume = saved.volume;
      }
      const rawDna = localStorage.getItem(DNA_STORAGE_KEY);
      if (rawDna) {
        const parsedDna = JSON.parse(rawDna);
        if (parsedDna && parsedDna.tracks && parsedDna.buckets) {
          tasteDna = parsedDna;
        }
      }
    } catch {
      /* Ignore corrupt storage */
    }
  }

  function savePersistedState() {
    try {
      localStorage.setItem(
        STORAGE_KEY,
        JSON.stringify({
          lang: state.lang,
          palette: state.palette,
          amoled: state.amoled,
          likedIds: [...state.likedIds],
          playlists: state.playlists,
          eqBands: state.eqBands,
          eqPreamp: state.eqPreamp,
          eqEnabled: state.eqEnabled,
          eqLimiter: state.eqLimiter,
          pureBypass: state.pureBypass,
          spatialEnabled: state.spatialEnabled,
          warmthEnabled: state.warmthEnabled,
          automixSec: state.automixSec,
          lyricsOffsetMs: state.lyricsOffsetMs,
          volume: state.volume,
        })
      );
    } catch {
      /* Ignore quota errors */
    }
  }

  function saveTasteDna() {
    try {
      localStorage.setItem(DNA_STORAGE_KEY, JSON.stringify(tasteDna));
    } catch {
      /* Ignore quota errors */
    }
  }

  function getHourBucket(hour) {
    if (hour >= 5 && hour < 11) return "dawn";
    if (hour >= 11 && hour < 17) return "day";
    if (hour >= 17 && hour < 22) return "dusk";
    return "midnight";
  }

  function recordDnaPlay(track) {
    if (!track) return;
    if (tasteDna.isDemo) {
      tasteDna = {
        isDemo: false,
        tracks: {},
        buckets: { dawn: 0, day: 0, dusk: 0, midnight: 0 },
        pureSeconds: 0,
        dspSeconds: 0,
        eqSamples: { bass: 0, mid: 0, treble: 0, count: 0 },
      };
    }
    const entry = tasteDna.tracks[track.id] || {
      title: track.title,
      artist: track.artist,
      lang: track.lang || "en",
      plays: 0,
      seconds: 0,
    };
    entry.title = track.title;
    entry.artist = track.artist;
    entry.plays += 1;
    tasteDna.tracks[track.id] = entry;
    const bucket = getHourBucket(new Date().getHours());
    tasteDna.buckets[bucket] = (tasteDna.buckets[bucket] || 0) + 1;
    saveTasteDna();
  }

  let dnaAccumSec = 0;
  function recordDnaListenTick(track, dt) {
    if (!track || dt <= 0) return;
    dnaAccumSec += dt;
    if (dnaAccumSec < 2) return;
    const chunk = dnaAccumSec;
    dnaAccumSec = 0;

    if (tasteDna.isDemo) return;
    const entry = tasteDna.tracks[track.id] || {
      title: track.title,
      artist: track.artist,
      lang: track.lang || "en",
      plays: 1,
      seconds: 0,
    };
    entry.seconds += chunk;
    tasteDna.tracks[track.id] = entry;
    if (state.pureBypass) tasteDna.pureSeconds += chunk;
    else tasteDna.dspSeconds += chunk;

    const bassAvg = (state.eqBands[0] + state.eqBands[1] + state.eqBands[2]) / 3;
    const midAvg = (state.eqBands[4] + state.eqBands[5] + state.eqBands[6]) / 3;
    const trebAvg = (state.eqBands[7] + state.eqBands[8] + state.eqBands[9]) / 3;
    tasteDna.eqSamples.bass += bassAvg;
    tasteDna.eqSamples.mid += midAvg;
    tasteDna.eqSamples.treble += trebAvg;
    tasteDna.eqSamples.count += 1;
    saveTasteDna();
  }

  function computeTasteDnaReport() {
    const entries = Object.values(tasteDna.tracks || {});
    entries.sort((a, b) => b.plays - a.plays || b.seconds - a.seconds);
    const totalPlays = entries.reduce((sum, e) => sum + (e.plays || 0), 0);
    const totalSeconds = entries.reduce((sum, e) => sum + (e.seconds || 0), 0);
    const totalMinutes = Math.max(1, Math.round(totalSeconds / 60));

    const b = tasteDna.buckets || { dawn: 0, day: 0, dusk: 0, midnight: 0 };
    const maxBucketKey = Object.keys(b).reduce((best, k) => (b[k] > b[best] ? k : best), "midnight");
    const chronoMap = {
      dawn: "Dawn Listener · Peak 05:00 to 10:00",
      day: "Daylight Listener · Peak 11:00 to 16:00",
      dusk: "Golden-Hour Listener · Peak 17:00 to 21:00",
      midnight: "Nocturnal Listener · Peak 22:00 to 02:00",
    };

    const totalAudioSec = Math.max(1, (tasteDna.pureSeconds || 0) + (tasteDna.dspSeconds || 0));
    const purePct = Math.round(((tasteDna.pureSeconds || 0) / totalAudioSec) * 100);
    const langs = new Set(entries.map((e) => e.lang || "en"));

    const eqCnt = Math.max(1, (tasteDna.eqSamples && tasteDna.eqSamples.count) || 1);
    const avgBass = ((tasteDna.eqSamples && tasteDna.eqSamples.bass) || 0) / eqCnt;
    const avgMid = ((tasteDna.eqSamples && tasteDna.eqSamples.mid) || 0) / eqCnt;
    const avgTreb = ((tasteDna.eqSamples && tasteDna.eqSamples.treble) || 0) / eqCnt;

    const mapDbToPct = (db) => Math.max(12, Math.min(96, Math.round(50 + db * 4.5)));
    const bassPct = mapDbToPct(avgBass);
    const midPct = mapDbToPct(avgMid);
    const treblePct = mapDbToPct(avgTreb);

    let eqBiasLabel = "Balanced Studio";
    if (purePct >= 65) eqBiasLabel = "Pure Bit-Clean Purist";
    else if (avgBass >= 2.2) eqBiasLabel = "Warm Sub-Bass Focus";
    else if (avgMid >= 2.0) eqBiasLabel = "Vocal Clarity Focus";
    else if (avgTreb >= 2.0) eqBiasLabel = "Crisp Air & Detail";

    let archetype = "Midnight Alchemist";
    if (purePct >= 65) archetype = "Velvet Audiophile";
    else if (langs.size >= 3) archetype = "Orbital Polyglot";
    else if (avgBass >= 2.5) archetype = "Bassline Architect";
    else if (maxBucketKey === "dawn") archetype = "Sunrise Horizon";
    else if (maxBucketKey === "dusk") archetype = "Monsoon Dreamer";

    const current = currentTrack();
    return {
      isDemo: Boolean(tasteDna.isDemo),
      archetype,
      chronotype: chronoMap[maxBucketKey],
      totalMinutes,
      totalPlays,
      purePct,
      scriptCount: Math.max(1, langs.size),
      topTracks: entries.slice(0, 4),
      buckets: b,
      bassPct,
      midPct,
      treblePct,
      eqBiasLabel,
      auraColors: (current && current.mesh) || ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"],
    };
  }

  loadPersistedState();

  /* --------------------------------------------------------------------------
   * 6. WebGL2 Ambient Shader Engine Setup
   * ------------------------------------------------------------------------ */
  const shaderCanvas = document.getElementById("shader-canvas");
  let shaderEngine = null;
  if (shaderCanvas && window.SitaraShader && window.SitaraShader.AmbientShaderEngine) {
    shaderEngine = new window.SitaraShader.AmbientShaderEngine(shaderCanvas);
  }

  /* --------------------------------------------------------------------------
   * 7. Dual-Deck Web Audio DSP Engine + Genuine 1-Tap Pure Bypass
   *    (Deck A/B -> Bus -> [Pure Bypass Branch | Preamp -> 10-Band EQ ->
   *     Spatial Soundstage -> Analog Warmth -> Limiter] -> Master -> Sleep -> Analyser)
   * ------------------------------------------------------------------------ */
  const audioDecks = [
    document.getElementById("local-audio-a"),
    document.getElementById("local-audio-b"),
  ];

  const dsp = {
    ctx: null,
    mediaSources: [null, null],
    deckGains: [null, null],
    activeDeck: 0,
    bus: null,
    pureGain: null,
    dspSendGain: null,
    preamp: null,
    filters: [],
    /* Spatial Soundstage nodes */
    spatialDry: null,
    spatialWet: null,
    spatialDelay: null,
    spatialFilter: null,
    spatialMerge: null,
    /* Analog Warmth nodes */
    warmthDry: null,
    warmthWet: null,
    warmthShaper: null,
    warmthShelf: null,
    warmthMerge: null,
    /* Limiter, Master, Sleep, Analyser */
    limiter: null,
    masterGain: null,
    sleepGain: null,
    analyser: null,
    freqData: null,
    lastTick: 0,
    lastStep: 0,
    stepIdx: 0,
    /* Active AutoMix Equal-Power Crossfade state */
    mix: {
      active: false,
      startMs: 0,
      durationMs: 6000,
      fromDeck: 0,
      toDeck: 1,
      fromTrack: null,
      fromStepIdx: 0,
      fromLastStep: 0,
      toTrack: null,
      progress: 0,
    },
  };

  function makeTubeWarmthCurve() {
    const samples = 512;
    const curve = new Float32Array(samples);
    const drive = 1.65;
    for (let i = 0; i < samples; i += 1) {
      const x = (i * 2) / samples - 1;
      curve[i] = Math.tanh(x * drive) / Math.tanh(drive);
    }
    return curve;
  }

  function initDsp() {
    if (dsp.ctx) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;

    const ctx = new AudioCtx();
    const bus = ctx.createGain();
    bus.gain.value = 1.0;

    const deckGainA = ctx.createGain();
    const deckGainB = ctx.createGain();
    deckGainA.gain.value = 1.0;
    deckGainB.gain.value = 0.0;
    deckGainA.connect(bus);
    deckGainB.connect(bus);

    /* Genuine Pure Bypass Branch */
    const pureGain = ctx.createGain();
    pureGain.gain.value = state.pureBypass ? 1.0 : 0.0;

    /* Studio DSP Branch */
    const dspSendGain = ctx.createGain();
    dspSendGain.gain.value = state.pureBypass ? 0.0 : 1.0;

    const preamp = ctx.createGain();
    const filters = EQ_FREQS.map((freq) => {
      const f = ctx.createBiquadFilter();
      f.type = "peaking";
      f.frequency.value = freq;
      f.Q.value = 1.4;
      f.gain.value = 0;
      return f;
    });

    /* Spatial Soundstage: Haas early-reflection stereo shimmer */
    const spatialDry = ctx.createGain();
    const spatialWet = ctx.createGain();
    const spatialDelay = ctx.createDelay(0.1);
    spatialDelay.delayTime.value = 0.017;
    const spatialFilter = ctx.createBiquadFilter();
    spatialFilter.type = "highshelf";
    spatialFilter.frequency.value = 3200;
    spatialFilter.gain.value = 3.0;
    const spatialMerge = ctx.createGain();

    /* Analog Warmth: Soft tanh tube saturator + 220Hz warm low shelf */
    const warmthDry = ctx.createGain();
    const warmthWet = ctx.createGain();
    const warmthShaper = ctx.createWaveShaper();
    warmthShaper.curve = makeTubeWarmthCurve();
    warmthShaper.oversample = "2x";
    const warmthShelf = ctx.createBiquadFilter();
    warmthShelf.type = "lowshelf";
    warmthShelf.frequency.value = 220;
    warmthShelf.gain.value = 2.6;
    const warmthMerge = ctx.createGain();

    const limiter = ctx.createDynamicsCompressor();
    limiter.threshold.value = -2;
    limiter.knee.value = 6;
    limiter.ratio.value = 12;
    limiter.attack.value = 0.003;
    limiter.release.value = 0.14;

    const masterGain = ctx.createGain();
    masterGain.gain.value = state.muted ? 0 : state.volume;

    const sleepGain = ctx.createGain();
    sleepGain.gain.value = 1.0;

    const analyser = ctx.createAnalyser();
    analyser.fftSize = 256;
    analyser.smoothingTimeConstant = 0.8;

    /* Wire both HTMLAudioElement decks into Deck A & Deck B gains */
    audioDecks.forEach((el, idx) => {
      try {
        if (el) {
          dsp.mediaSources[idx] = ctx.createMediaElementSource(el);
          dsp.mediaSources[idx].connect(idx === 0 ? deckGainA : deckGainB);
        }
      } catch {
        /* Already connected */
      }
    });

    /* Pure Bypass Path: bus -> pureGain -> masterGain */
    bus.connect(pureGain);
    pureGain.connect(masterGain);

    /* DSP Path: bus -> dspSendGain -> preamp -> 10 EQ -> Spatial -> Warmth -> Limiter -> masterGain */
    bus.connect(dspSendGain);
    dspSendGain.connect(preamp);
    let node = preamp;
    for (const f of filters) {
      node.connect(f);
      node = f;
    }

    node.connect(spatialDry);
    spatialDry.connect(spatialMerge);
    node.connect(spatialDelay);
    spatialDelay.connect(spatialFilter);
    spatialFilter.connect(spatialWet);
    spatialWet.connect(spatialMerge);

    spatialMerge.connect(warmthDry);
    warmthDry.connect(warmthMerge);
    spatialMerge.connect(warmthShaper);
    warmthShaper.connect(warmthShelf);
    warmthShelf.connect(warmthWet);
    warmthWet.connect(warmthMerge);

    warmthMerge.connect(limiter);
    limiter.connect(masterGain);

    masterGain.connect(sleepGain);
    sleepGain.connect(analyser);
    analyser.connect(ctx.destination);

    dsp.ctx = ctx;
    dsp.deckGains = [deckGainA, deckGainB];
    dsp.bus = bus;
    dsp.pureGain = pureGain;
    dsp.dspSendGain = dspSendGain;
    dsp.preamp = preamp;
    dsp.filters = filters;
    dsp.spatialDry = spatialDry;
    dsp.spatialWet = spatialWet;
    dsp.spatialDelay = spatialDelay;
    dsp.spatialFilter = spatialFilter;
    dsp.spatialMerge = spatialMerge;
    dsp.warmthDry = warmthDry;
    dsp.warmthWet = warmthWet;
    dsp.warmthShaper = warmthShaper;
    dsp.warmthShelf = warmthShelf;
    dsp.warmthMerge = warmthMerge;
    dsp.limiter = limiter;
    dsp.masterGain = masterGain;
    dsp.sleepGain = sleepGain;
    dsp.analyser = analyser;
    dsp.freqData = new Uint8Array(analyser.frequencyBinCount);

    applyDspSettings();
  }

  function formatSampleRateTag() {
    const sr = dsp.ctx ? dsp.ctx.sampleRate : 48000;
    const khz = sr % 1000 === 0 ? `${sr / 1000}kHz` : `${(sr / 1000).toFixed(1)}kHz`;
    return khz;
  }

  function updateSignalIndicators() {
    const track = currentTrack();
    const khz = formatSampleRateTag();
    const fmt = (track && track.formatLabel) || "WEB AUDIO";
    const modeTag = state.pureBypass ? "PURE" : "DSP";
    const pill = document.getElementById("btn-signal-pill");
    const pillText = document.getElementById("signal-pill-text");
    const dockSigBtn = document.getElementById("dock-btn-signal");
    const eqNotice = document.getElementById("eq-pure-notice");

    if (pill) pill.classList.toggle("is-pure", state.pureBypass);
    if (pillText) pillText.textContent = `${fmt} ${khz} · ${modeTag}`;
    if (dockSigBtn) dockSigBtn.classList.toggle("is-pure", state.pureBypass);
    if (eqNotice) eqNotice.hidden = !state.pureBypass;

    const statusEl = document.getElementById("dsp-status");
    if (statusEl) {
      if (state.pureBypass) {
        statusEl.textContent = `Pure Bypass · ${khz} · ${state.speed.toFixed(2).replace(/\.00$/, ".0")}x`;
      } else {
        const parts = [];
        parts.push(state.eqEnabled ? "10-Band EQ" : "EQ Off");
        if (state.spatialEnabled) parts.push("Spatial");
        if (state.warmthEnabled) parts.push("Warmth");
        if (state.eqLimiter) parts.push("Limiter");
        parts.push(`${state.speed.toFixed(2).replace(/\.00$/, ".0")}x`);
        statusEl.textContent = parts.join(" · ");
      }
    }

    const signalModal = document.getElementById("signal-modal");
    if (signalModal && !signalModal.hidden) {
      renderSignalPathModal();
    }
  }

  function applyDspSettings() {
    if (dsp.ctx) {
      const now = dsp.ctx.currentTime;
      /* Genuine 1-tap Pure Bypass live crossfade (25ms click-free) */
      dsp.pureGain.gain.setTargetAtTime(state.pureBypass ? 1.0 : 0.0, now, 0.015);
      dsp.dspSendGain.gain.setTargetAtTime(state.pureBypass ? 0.0 : 1.0, now, 0.015);

      const preampLinear = state.eqEnabled ? Math.pow(10, state.eqPreamp / 20) : 1.0;
      dsp.preamp.gain.setTargetAtTime(preampLinear, now, 0.025);
      dsp.filters.forEach((f, idx) => {
        f.gain.setTargetAtTime(state.eqEnabled ? state.eqBands[idx] : 0, now, 0.025);
      });

      /* Spatial Soundstage wet/dry */
      dsp.spatialDry.gain.setTargetAtTime(state.spatialEnabled ? 0.86 : 1.0, now, 0.03);
      dsp.spatialWet.gain.setTargetAtTime(state.spatialEnabled ? 0.28 : 0.0, now, 0.03);

      /* Analog Warmth wet/dry */
      dsp.warmthDry.gain.setTargetAtTime(state.warmthEnabled ? 0.65 : 1.0, now, 0.03);
      dsp.warmthWet.gain.setTargetAtTime(state.warmthEnabled ? 0.42 : 0.0, now, 0.03);

      dsp.limiter.ratio.setTargetAtTime(state.eqLimiter ? 12 : 1, now, 0.03);
      dsp.masterGain.gain.setTargetAtTime(state.muted ? 0 : state.volume, now, 0.02);
    }
    updateSignalIndicators();
    drawEqCurve();
  }

  function triggerSynthNoteOnDeck(track, step, deckIndex) {
    if (!dsp.ctx || dsp.ctx.state !== "running" || !track || !track.chords) return;
    const ctx = dsp.ctx;
    const targetDeckGain = dsp.deckGains[deckIndex] || dsp.bus;
    const now = ctx.currentTime;
    const beatSec = 60 / (track.bpm * state.speed);
    const chord = track.chords[Math.floor(step / 8) % track.chords.length];

    if (step % 8 === 0) {
      chord.forEach((freq, i) => {
        const osc = ctx.createOscillator();
        const g = ctx.createGain();
        const lp = ctx.createBiquadFilter();
        osc.type = i % 2 === 0 ? "sine" : track.wave;
        osc.frequency.setValueAtTime(freq, now);
        lp.type = "lowpass";
        lp.frequency.setValueAtTime(1500, now);
        g.gain.setValueAtTime(0.0001, now);
        g.gain.linearRampToValueAtTime(0.065, now + 0.12);
        g.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 3.8);
        osc.connect(lp);
        lp.connect(g);
        g.connect(targetDeckGain);
        osc.start(now);
        osc.stop(now + beatSec * 3.95);
      });
    }

    if (step % 4 === 0) {
      const sub = ctx.createOscillator();
      const sg = ctx.createGain();
      sub.type = "sine";
      sub.frequency.setValueAtTime(chord[0] * 0.5, now);
      sg.gain.setValueAtTime(0.0001, now);
      sg.gain.linearRampToValueAtTime(0.16, now + 0.025);
      sg.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 1.55);
      sub.connect(sg);
      sg.connect(targetDeckGain);
      sub.start(now);
      sub.stop(now + beatSec * 1.65);
    }

    const noteFreq = track.scale[track.arp[step % track.arp.length] % track.scale.length];
    const lead = ctx.createOscillator();
    const lg = ctx.createGain();
    lead.type = track.wave;
    lead.frequency.setValueAtTime(noteFreq, now);
    lg.gain.setValueAtTime(0.0001, now);
    lg.gain.linearRampToValueAtTime(0.085, now + 0.014);
    lg.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 0.8);
    lead.connect(lg);
    lg.connect(targetDeckGain);
    lead.start(now);
    lead.stop(now + beatSec * 0.9);

    if (step % 2 === 1) {
      const tick = ctx.createOscillator();
      const tg = ctx.createGain();
      tick.type = "triangle";
      tick.frequency.setValueAtTime(5400, now);
      tick.frequency.exponentialRampToValueAtTime(1600, now + 0.03);
      tg.gain.setValueAtTime(0.016, now);
      tg.gain.exponentialRampToValueAtTime(0.0001, now + 0.036);
      tick.connect(tg);
      tg.connect(targetDeckGain);
      tick.start(now);
      tick.stop(now + 0.04);
    }
  }

  /* --------------------------------------------------------------------------
   * 8. Helpers, Track Resolution & Shader Atmosphere Sync
   * ------------------------------------------------------------------------ */
  const trackIndexById = new Map();
  let trackIndexLen = -1;

  function ensureTrackIndex() {
    if (trackIndexLen === state.tracks.length) return;
    trackIndexById.clear();
    for (let i = 0; i < state.tracks.length; i += 1) {
      trackIndexById.set(state.tracks[i].id, state.tracks[i]);
    }
    trackIndexLen = state.tracks.length;
  }

  function getTrackById(id) {
    ensureTrackIndex();
    return trackIndexById.get(id) || state.tracks[0];
  }

  function currentTrack() {
    const id = state.queue[state.currentIdx] || state.queue[0];
    return getTrackById(id);
  }

  function activeAudioEl() {
    return audioDecks[dsp.activeDeck] || audioDecks[0];
  }

  function formatTime(sec) {
    const s = Math.max(0, Math.floor(sec || 0));
    const m = Math.floor(s / 60);
    const r = s % 60;
    return `${m}:${r < 10 ? "0" : ""}${r}`;
  }

  function getCssVar(name) {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || "#FA2D48";
  }

  function tStr(key) {
    return (I18N[state.lang] && I18N[state.lang][key]) || I18N.en[key] || key;
  }

  function applyTrackAtmosphere(track, immediate = false) {
    const root = document.documentElement.style;
    const mesh = track.mesh || ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"];
    root.setProperty("--mesh-1", mesh[0]);
    root.setProperty("--mesh-2", mesh[1]);
    root.setProperty("--mesh-3", mesh[2]);
    root.setProperty("--cover-glow", track.glow || "rgba(235, 58, 86, 0.54)");

    if (shaderEngine) {
      shaderEngine.setPalette(mesh, immediate);
    }
  }

  async function extractCoverAtmosphere(coverUrl, track) {
    if (!coverUrl || !window.SitaraShader || !window.SitaraShader.extractPaletteFromUrl) return;
    const result = await window.SitaraShader.extractPaletteFromUrl(coverUrl);
    if (!result) return;
    track.mesh = result.hex;
    track.palette = result.hex.slice(0, 3);
    track.glow = result.glow;
    if (currentTrack().id === track.id) {
      applyTrackAtmosphere(track);
    }
  }

  /* --------------------------------------------------------------------------
   * 9. Popover & Modal Controllers
   * ------------------------------------------------------------------------ */
  const popovers = [
    { btn: document.getElementById("btn-stage-more"), panel: document.getElementById("stage-more-popover") },
    { btn: document.getElementById("btn-lyrics-more"), panel: document.getElementById("lyrics-more-popover") },
  ];

  function closeAllPopovers() {
    popovers.forEach(({ btn, panel }) => {
      if (panel) panel.hidden = true;
      if (btn) btn.setAttribute("aria-expanded", "false");
    });
  }

  popovers.forEach(({ btn, panel }) => {
    if (!btn || !panel) return;
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      const willOpen = panel.hidden;
      closeAllPopovers();
      panel.hidden = !willOpen;
      btn.setAttribute("aria-expanded", String(willOpen));
    });
    panel.addEventListener("click", (e) => e.stopPropagation());
  });

  document.addEventListener("click", closeAllPopovers);

  const MODAL_IDS = ["signal-modal", "poster-modal", "dna-modal", "cmd-modal"];
  function closeAllModals() {
    MODAL_IDS.forEach((id) => {
      const m = document.getElementById(id);
      if (m) m.hidden = true;
    });
  }

  document.querySelectorAll("[data-close-modal]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const m = document.getElementById(btn.dataset.closeModal);
      if (m) m.hidden = true;
    });
  });

  MODAL_IDS.forEach((id) => {
    const m = document.getElementById(id);
    if (!m) return;
    m.addEventListener("click", (e) => {
      if (e.target === m) m.hidden = true;
    });
  });

  /* --------------------------------------------------------------------------
   * 10. Dual-Deck Equal-Power AutoMix Engine & Playback Control
   * ------------------------------------------------------------------------ */
  function syncAutomixUI() {
    const pill = document.getElementById("btn-automix-pill");
    const label = document.getElementById("automix-pill-label");
    const fill = document.getElementById("automix-pill-fill");
    const sel = document.getElementById("select-automix");
    if (sel) sel.value = String(state.automixSec);

    if (!pill || !label || !fill) return;
    if (dsp.mix.active) {
      const pct = Math.round(dsp.mix.progress * 100);
      const fromLbl = dsp.mix.fromDeck === 0 ? "A" : "B";
      const toLbl = dsp.mix.toDeck === 0 ? "A" : "B";
      pill.classList.add("is-armed", "is-mixing");
      pill.setAttribute("aria-pressed", "true");
      label.textContent = `${fromLbl} ⇄ ${toLbl} · ${pct}%`;
      fill.style.width = `${pct}%`;
    } else if (state.automixSec > 0) {
      pill.classList.add("is-armed");
      pill.classList.remove("is-mixing");
      pill.setAttribute("aria-pressed", "true");
      label.textContent = `AutoMix ${state.automixSec}s`;
      fill.style.width = "0%";
    } else {
      pill.classList.remove("is-armed", "is-mixing");
      pill.setAttribute("aria-pressed", "false");
      label.textContent = "AutoMix Off";
      fill.style.width = "0%";
    }
  }

  function finishAutomixTransition() {
    if (!dsp.mix.active) return;
    const oldDeckIdx = dsp.mix.fromDeck;
    const newDeckIdx = dsp.mix.toDeck;
    const oldEl = audioDecks[oldDeckIdx];
    if (oldEl) {
      oldEl.pause();
      oldEl.removeAttribute("src");
      oldEl.load();
    }
    if (dsp.ctx && dsp.deckGains[oldDeckIdx] && dsp.deckGains[newDeckIdx]) {
      const now = dsp.ctx.currentTime;
      dsp.deckGains[oldDeckIdx].gain.setTargetAtTime(0.0, now, 0.02);
      dsp.deckGains[newDeckIdx].gain.setTargetAtTime(1.0, now, 0.02);
    }
    dsp.mix.active = false;
    dsp.mix.fromTrack = null;
    dsp.mix.toTrack = null;
    dsp.mix.progress = 0;
    syncAutomixUI();
    updateSignalIndicators();
  }

  function startEqualPowerCrossfade(nextIdx) {
    initDsp();
    if (dsp.ctx && dsp.ctx.state === "suspended") dsp.ctx.resume();

    const fromTrack = currentTrack();
    const fromDeck = dsp.activeDeck;
    const toDeck = fromDeck === 0 ? 1 : 0;

    state.currentIdx = nextIdx;
    const toTrack = currentTrack();
    dsp.activeDeck = toDeck;
    state.positionSec = 0;

    const oldStepIdx = dsp.stepIdx;
    dsp.stepIdx = 0;
    dsp.lastTick = performance.now();
    dsp.lastStep = 0;

    /* Prepare incoming deck */
    const toEl = audioDecks[toDeck];
    if (toTrack.source === "file" && toTrack.objectUrl && toEl) {
      toEl.src = toTrack.objectUrl;
      toEl.playbackRate = state.speed;
      toEl.currentTime = 0;
      toEl.play().catch(() => {});
    } else if (toEl) {
      toEl.pause();
      toEl.removeAttribute("src");
      toEl.load();
    }

    if (dsp.ctx && dsp.deckGains[fromDeck] && dsp.deckGains[toDeck]) {
      const now = dsp.ctx.currentTime;
      dsp.deckGains[fromDeck].gain.setValueAtTime(1.0, now);
      dsp.deckGains[toDeck].gain.setValueAtTime(0.0, now);
    }

    dsp.mix = {
      active: true,
      startMs: performance.now(),
      durationMs: Math.max(2000, state.automixSec * 1000),
      fromDeck,
      toDeck,
      fromTrack,
      fromStepIdx: oldStepIdx,
      fromLastStep: 0,
      toTrack,
      progress: 0,
    };

    state.isPlaying = true;
    state.history.unshift({ trackId: toTrack.id, playedAt: Date.now(), listenedMs: 0 });
    state.history = state.history.slice(0, 60);
    recordDnaPlay(toTrack);

    applyTrackAtmosphere(toTrack);
    updateNowPlayingUI();
    renderLyricsUI();
    renderQueueUI();
    renderTrackLists();
    syncPlayButtons();
    syncAutomixUI();
    updateSignalIndicators();
  }

  function tickAutomix(nowMs) {
    if (!dsp.mix.active) return;
    const p = Math.max(0, Math.min(1, (nowMs - dsp.mix.startMs) / dsp.mix.durationMs));
    dsp.mix.progress = p;

    /* True equal-power cosine / sine crossfade law */
    const outGain = Math.cos(p * Math.PI * 0.5);
    const inGain = Math.sin(p * Math.PI * 0.5);

    if (dsp.ctx && dsp.deckGains[dsp.mix.fromDeck] && dsp.deckGains[dsp.mix.toDeck]) {
      const now = dsp.ctx.currentTime;
      dsp.deckGains[dsp.mix.fromDeck].gain.setTargetAtTime(outGain, now, 0.02);
      dsp.deckGains[dsp.mix.toDeck].gain.setTargetAtTime(inGain, now, 0.02);
    }

    /* Keep outgoing synth track playing while fading down */
    const fromTr = dsp.mix.fromTrack;
    if (state.isPlaying && fromTr && fromTr.source === "synth") {
      const stepMs = (60 / (fromTr.bpm * state.speed) / 2) * 1000;
      if (!dsp.mix.fromLastStep || nowMs - dsp.mix.fromLastStep >= stepMs) {
        dsp.mix.fromLastStep = nowMs;
        triggerSynthNoteOnDeck(fromTr, dsp.mix.fromStepIdx, dsp.mix.fromDeck);
        dsp.mix.fromStepIdx += 1;
      }
    }

    syncAutomixUI();
    if (p >= 1) {
      finishAutomixTransition();
    }
  }

  async function sendConnectCommand(path, body = null) {
    if (!state.connect.active) return null;
    try {
      const res = await fetch(`${state.connect.url.replace(/\/+$/, "")}${path}`, {
        method: body ? "POST" : "GET",
        headers: body
          ? { "Content-Type": "application/json", "X-Sitara-Pin": state.connect.pin }
          : { "X-Sitara-Pin": state.connect.pin },
        body: body ? JSON.stringify(body) : undefined,
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json().catch(() => ({}));
    } catch (err) {
      const status = document.getElementById("connect-status");
      if (status) status.textContent = `Connect request failed: ${err.message}`;
      return null;
    }
  }

  function applyRemoteState(remote) {
    if (!remote || typeof remote !== "object") return;
    if (typeof remote.isPlaying === "boolean") state.isPlaying = remote.isPlaying;
    if (typeof remote.shuffled === "boolean") { state.shuffle = remote.shuffled; syncShuffleUI(); }
    if (typeof remote.repeatMode === "string") { state.repeat = remote.repeatMode.toLowerCase(); syncRepeatUI(); }
    if (typeof remote.positionMs === "number") state.positionSec = remote.positionMs / 1000;
    if (remote.title) {
      ["now-title", "dock-title", "cinema-title"].forEach((id) => {
        const el = document.getElementById(id);
        if (el) el.textContent = remote.title;
      });
    }
    if (remote.artist) {
      const na = document.getElementById("now-artist");
      const da = document.getElementById("dock-artist");
      const ca = document.getElementById("cinema-artist");
      if (na) na.textContent = remote.album ? `${remote.artist} · ${remote.album}` : remote.artist;
      if (da) da.textContent = remote.artist;
      if (ca) ca.textContent = remote.artist;
    }
    if (typeof remote.durationMs === "number" && remote.durationMs > 0) {
      const durSec = remote.durationMs / 1000;
      const progress = Math.max(0, Math.min(1, state.positionSec / durSec));
      const remSec = Math.max(0, durSec - state.positionSec);
      const de = document.getElementById("dock-elapsed");
      const dd = document.getElementById("dock-duration");
      if (de) de.textContent = formatTime(state.positionSec);
      if (dd) dd.textContent = `−${formatTime(remSec)}`;
      syncScrubberBars(progress);
    }
    syncPlayButtons();
  }

  function loadCurrentTrack(autoPlay = false, initialPosSec = 0, immediatePalette = false) {
    if (dsp.mix.active) finishAutomixTransition();
    const track = currentTrack();
    state.positionSec = initialPosSec;
    dsp.stepIdx = 0;

    const activeEl = activeAudioEl();
    const otherEl = audioDecks[dsp.activeDeck === 0 ? 1 : 0];
    if (otherEl) {
      otherEl.pause();
      otherEl.removeAttribute("src");
      otherEl.load();
    }
    if (dsp.ctx && dsp.deckGains[0] && dsp.deckGains[1]) {
      const now = dsp.ctx.currentTime;
      dsp.deckGains[dsp.activeDeck].gain.setTargetAtTime(1.0, now, 0.015);
      dsp.deckGains[dsp.activeDeck === 0 ? 1 : 0].gain.setTargetAtTime(0.0, now, 0.015);
    }

    if (track.source === "file" && track.objectUrl && activeEl) {
      activeEl.src = track.objectUrl;
      activeEl.playbackRate = state.speed;
      activeEl.currentTime = 0;
      if (autoPlay) {
        initDsp();
        if (dsp.ctx && dsp.ctx.state === "suspended") dsp.ctx.resume();
        activeEl.play().catch(() => {});
        state.isPlaying = true;
      } else {
        activeEl.pause();
        state.isPlaying = false;
      }
    } else {
      if (activeEl) {
        activeEl.pause();
        activeEl.removeAttribute("src");
        activeEl.load();
      }
      if (autoPlay) {
        initDsp();
        if (dsp.ctx && dsp.ctx.state === "suspended") dsp.ctx.resume();
        state.isPlaying = true;
        dsp.lastTick = performance.now();
        dsp.lastStep = 0;
      } else {
        state.isPlaying = false;
      }
    }

    if (autoPlay) {
      state.history.unshift({ trackId: track.id, playedAt: Date.now(), listenedMs: 0 });
      state.history = state.history.slice(0, 60);
      recordDnaPlay(track);
    }

    applyTrackAtmosphere(track, immediatePalette);
    updateNowPlayingUI();
    updateSignalIndicators();
    renderLyricsUI();
    renderQueueUI();
    renderTrackLists();
    syncPlayButtons();
  }

  async function togglePlay() {
    if (state.connect.active) {
      await sendConnectCommand("/api/command", { command: "toggle_play" });
      state.isPlaying = !state.isPlaying;
      syncPlayButtons();
      return;
    }
    initDsp();
    if (dsp.ctx && dsp.ctx.state === "suspended") {
      await dsp.ctx.resume();
    }
    if (dsp.sleepGain) {
      dsp.sleepGain.gain.setTargetAtTime(1.0, dsp.ctx.currentTime, 0.05);
    }

    const track = currentTrack();
    const el = activeAudioEl();
    if (track.source === "file" && el) {
      if (el.paused) {
        await el.play().catch(() => {});
        state.isPlaying = true;
        recordDnaPlay(track);
      } else {
        el.pause();
        state.isPlaying = false;
      }
    } else {
      state.isPlaying = !state.isPlaying;
      dsp.lastTick = performance.now();
      dsp.lastStep = 0;
      if (state.isPlaying) recordDnaPlay(track);
    }
    updateSignalIndicators();
    syncPlayButtons();
  }

  function resolveNextIndex(fromEnded) {
    if (state.shuffle && state.queue.length > 1) {
      let next = state.currentIdx;
      while (next === state.currentIdx) {
        next = Math.floor(Math.random() * state.queue.length);
      }
      return next;
    }
    const next = state.currentIdx + 1;
    if (next >= state.queue.length) {
      return state.repeat === "all" || !fromEnded ? 0 : -1;
    }
    return next;
  }

  function playNext(fromEnded = false) {
    if (state.connect.active) {
      sendConnectCommand("/api/command", { command: "next" });
      return;
    }
    if (fromEnded && state.sleepMode === "end") {
      state.isPlaying = false;
      state.sleepMode = "0";
      const sleepSel = document.getElementById("select-sleep");
      if (sleepSel) sleepSel.value = "0";
      updateSleepUI();
      syncPlayButtons();
      return;
    }
    if (fromEnded && state.repeat === "one") {
      seekTo(0);
      const el = activeAudioEl();
      if (currentTrack().source === "file" && el) el.play().catch(() => {});
      return;
    }

    const nextIdx = resolveNextIndex(fromEnded);
    if (nextIdx === -1) {
      state.isPlaying = false;
      syncPlayButtons();
      return;
    }

    /* Engage real equal-power dual-deck AutoMix if enabled and currently playing */
    if (state.automixSec > 0 && state.isPlaying && state.queue.length > 1 && !dsp.mix.active) {
      startEqualPowerCrossfade(nextIdx);
      return;
    }

    state.currentIdx = nextIdx;
    loadCurrentTrack(true);
  }

  function playPrev() {
    if (state.connect.active) {
      sendConnectCommand("/api/command", { command: "previous" });
      return;
    }
    if (state.positionSec > 3) {
      seekTo(0);
      return;
    }
    state.currentIdx = (state.currentIdx - 1 + state.queue.length) % state.queue.length;
    loadCurrentTrack(state.isPlaying);
  }

  function seekTo(sec) {
    const track = currentTrack();
    const clamped = Math.max(0, Math.min(track.durationSec || 1, sec));
    state.positionSec = clamped;
    if (state.connect.active) {
      sendConnectCommand("/api/command", { command: "seek", positionMs: Math.round(clamped * 1000) });
      return;
    }
    const el = activeAudioEl();
    if (track.source === "file" && el && Number.isFinite(el.duration)) {
      el.currentTime = clamped;
    }
    updateTimeReadouts();
  }

  audioDecks.forEach((el, idx) => {
    if (!el) return;
    el.addEventListener("loadedmetadata", () => {
      if (idx !== dsp.activeDeck) return;
      const track = currentTrack();
      if (track.source === "file" && Number.isFinite(el.duration) && el.duration > 0) {
        track.durationSec = el.duration;
        if (track.fileSizeBytes) {
          const kbps = Math.round((track.fileSizeBytes * 8) / (el.duration * 1000));
          track.codecDetail = `${track.formatLabel} · ~${kbps} kbps local file`;
        }
        updateTimeReadouts();
        updateSignalIndicators();
        renderTrackLists();
      }
    });
    el.addEventListener("ended", () => {
      if (idx === dsp.activeDeck && !dsp.mix.active) {
        playNext(true);
      }
    });
  });

  /* --------------------------------------------------------------------------
   * 11. Sleep Timer with 8-Second Smooth Fade-Out
   * ------------------------------------------------------------------------ */
  const selectSleep = document.getElementById("select-sleep");
  const btnSleepExtend = document.getElementById("btn-sleep-extend");
  const sleepReadout = document.getElementById("sleep-readout");

  function setSleepTimer(val) {
    state.sleepMode = String(val);
    if (dsp.ctx && dsp.sleepGain) {
      dsp.sleepGain.gain.setTargetAtTime(1.0, dsp.ctx.currentTime, 0.08);
    }
    state.sleepEndAt = val === "0" || val === "end" ? 0 : Date.now() + Number(val) * 60 * 1000;
    updateSleepUI();
  }

  function updateSleepUI() {
    if (!sleepReadout || !btnSleepExtend) return;
    if (state.sleepMode === "0") {
      sleepReadout.hidden = true;
      btnSleepExtend.hidden = true;
      return;
    }
    sleepReadout.hidden = false;
    if (state.sleepMode === "end") {
      sleepReadout.textContent = "Sleep timer: pausing at end of current track";
      btnSleepExtend.hidden = true;
      return;
    }
    const remSec = Math.ceil(Math.max(0, state.sleepEndAt - Date.now()) / 1000);
    btnSleepExtend.hidden = false;
    sleepReadout.textContent = remSec <= 8
      ? `Sleep timer fading out: ${remSec}s`
      : `Sleep timer active: ${formatTime(remSec)} remaining`;
  }

  function tickSleepTimer() {
    if (state.sleepMode === "0" || state.sleepMode === "end" || !state.sleepEndAt) return;
    const remMs = state.sleepEndAt - Date.now();
    if (remMs <= 0) {
      state.sleepMode = "0";
      state.sleepEndAt = 0;
      if (selectSleep) selectSleep.value = "0";
      if (state.isPlaying) {
        const el = activeAudioEl();
        if (currentTrack().source === "file" && el) el.pause();
        state.isPlaying = false;
        syncPlayButtons();
      }
      if (dsp.ctx && dsp.sleepGain) {
        dsp.sleepGain.gain.setTargetAtTime(1.0, dsp.ctx.currentTime, 0.1);
      }
      updateSleepUI();
      return;
    }
    if (remMs <= 8000 && dsp.ctx && dsp.sleepGain) {
      dsp.sleepGain.gain.setTargetAtTime(Math.max(0.0001, remMs / 8000), dsp.ctx.currentTime, 0.06);
    }
    updateSleepUI();
  }

  if (selectSleep) selectSleep.addEventListener("change", () => setSleepTimer(selectSleep.value));
  if (btnSleepExtend) {
    btnSleepExtend.addEventListener("click", () => {
      state.sleepEndAt = Math.max(Date.now(), state.sleepEndAt) + 5 * 60 * 1000;
      if (dsp.ctx && dsp.sleepGain) dsp.sleepGain.gain.setTargetAtTime(1.0, dsp.ctx.currentTime, 0.06);
      updateSleepUI();
    });
  }

  /* --------------------------------------------------------------------------
   * 12. Local Audio & LRC File Ingestion (FLAC/MP3/WAV/Opus + ID3 + Palette)
   * ------------------------------------------------------------------------ */
  function detectFormatLabel(fileName) {
    const ext = (fileName.split(".").pop() || "").toUpperCase();
    if (["FLAC", "WAV", "MP3", "M4A", "OPUS", "OGG", "AAC", "WEBM"].includes(ext)) return ext;
    return "LOCAL";
  }

  async function handleFiles(fileList) {
    const files = Array.from(fileList || []);
    const lrcFiles = files.filter((f) => /\.(lrc|ttml)$/i.test(f.name));
    const audioFiles = files.filter((f) => !/\.(lrc|ttml)$/i.test(f.name));
    let firstAddedIdx = -1;

    for (const file of audioFiles) {
      const objectUrl = URL.createObjectURL(file);
      let meta = { title: "", artist: "", album: "", coverUrl: null };
      try {
        const slice = await file.slice(0, 512 * 1024).arrayBuffer();
        meta = parseId3v2(slice);
      } catch {
        /* Fallback to filename */
      }

      const cleanBase = file.name.replace(/\.[^.]+$/, "");
      const parts = cleanBase.split(" - ");
      const title = meta.title || (parts.length > 1 ? parts.slice(1).join(" - ").trim() : cleanBase);
      const artist = meta.artist || (parts.length > 1 ? parts[0].trim() : "Local File");
      const album = meta.album || "Local Library";
      const fmt = detectFormatLabel(file.name);
      const id = `local-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`;

      const track = {
        id,
        source: "file",
        formatLabel: fmt,
        codecDetail: `${fmt} local audio stream`,
        fileSizeBytes: file.size || 0,
        fileNameKey: cleanBase.toLowerCase(),
        objectUrl,
        coverUrl: meta.coverUrl,
        lang: "en",
        rtl: isRtlText(title),
        title,
        artist,
        album,
        durationSec: 0,
        palette: ["#FA2D48", "#FFD166", "#4A122C"],
        mesh: ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"],
        glow: "rgba(235, 58, 86, 0.54)",
        lyricsSource: "No lyrics loaded yet",
        lyrics: [],
      };

      if (track.coverUrl) {
        extractCoverAtmosphere(track.coverUrl, track);
      }

      state.tracks.push(track);
      state.queue.push(id);
      if (firstAddedIdx === -1) firstAddedIdx = state.queue.length - 1;
    }

    if (lrcFiles.length) {
      const byBase = new Map();
      for (let i = 0; i < state.tracks.length; i += 1) {
        const tr = state.tracks[i];
        if (tr.fileNameKey) byBase.set(tr.fileNameKey, tr);
        if (tr.title) byBase.set(tr.title.toLowerCase(), tr);
      }
      for (const lrc of lrcFiles) {
        const text = await lrc.text();
        const isTtml = /\.ttml$/i.test(lrc.name);
        const parsed = isTtml ? parseTtml(text) : parseLrc(text);
        if (!parsed.length) continue;
        const base = lrc.name.replace(/\.(lrc|ttml)$/i, "").toLowerCase();
        const target = byBase.get(base) || currentTrack();
        target.lyrics = parsed;
        target.rtl = parsed.some((l) => isRtlText(l.text));
        target.lyricsSource = `Loaded from ${lrc.name}`;
      }
    }

    if (firstAddedIdx !== -1) {
      state.currentIdx = firstAddedIdx;
      loadCurrentTrack(true);
    } else {
      renderLyricsUI();
      renderTrackLists();
      renderQueueUI();
    }
  }

  const filePicker = document.getElementById("file-picker");
  if (filePicker) {
    filePicker.addEventListener("change", () => {
      handleFiles(filePicker.files);
      filePicker.value = "";
    });
  }

  const dropzone = document.getElementById("dropzone");
  const workspaceEl = document.getElementById("workspace");
  [dropzone, workspaceEl].forEach((zone) => {
    if (!zone) return;
    zone.addEventListener("dragover", (e) => {
      e.preventDefault();
      if (dropzone) dropzone.classList.add("is-dragover");
    });
    zone.addEventListener("dragleave", () => {
      if (dropzone) dropzone.classList.remove("is-dragover");
    });
    zone.addEventListener("drop", (e) => {
      e.preventDefault();
      if (dropzone) dropzone.classList.remove("is-dragover");
      if (e.dataTransfer && e.dataTransfer.files.length) handleFiles(e.dataTransfer.files);
    });
  });

  /* --------------------------------------------------------------------------
   * 13. LRCLIB Synced Lyrics Fetch
   * ------------------------------------------------------------------------ */
  const btnLrclib = document.getElementById("btn-lrclib");
  const lyricsStatus = document.getElementById("lyrics-status");

  async function fetchLrclibForCurrent() {
    const track = currentTrack();
    if (!track || !lyricsStatus) return;
    lyricsStatus.textContent = `Querying LRCLIB for ${track.title}...`;

    try {
      const params = new URLSearchParams({ track_name: track.title, artist_name: track.artist });
      if (track.durationSec > 5) params.set("duration", String(Math.round(track.durationSec)));

      let match = null;
      const getRes = await fetch(`https://lrclib.net/api/get?${params.toString()}`);
      if (getRes.ok) {
        match = await getRes.json();
      } else {
        const searchRes = await fetch(`https://lrclib.net/api/search?${new URLSearchParams({ q: `${track.title} ${track.artist}` })}`);
        if (searchRes.ok) {
          const list = await searchRes.json();
          if (Array.isArray(list) && list.length) match = list.find((item) => item.syncedLyrics) || list[0];
        }
      }

      if (match && match.syncedLyrics) {
        const parsed = parseLrc(match.syncedLyrics);
        track.lyrics = parsed;
        track.rtl = parsed.some((l) => isRtlText(l.text));
        track.lyricsSource = "Synced lyrics from LRCLIB";
        renderLyricsUI();
      } else if (match && match.plainLyrics) {
        const lines = match.plainLyrics.split(/\r?\n/).filter((l) => l.trim()).map((l, idx) => ({
          t: idx * 4, text: l.trim(), rom: transliterateText(l.trim()),
        }));
        track.lyrics = lines;
        track.rtl = lines.some((l) => isRtlText(l.text));
        track.lyricsSource = "Plain lyrics from LRCLIB";
        renderLyricsUI();
      } else {
        lyricsStatus.textContent = "No matching lyrics found on LRCLIB.";
      }
    } catch {
      lyricsStatus.textContent = "LRCLIB unavailable offline. Drop a local .lrc file anytime.";
    }
  }

  if (btnLrclib) btnLrclib.addEventListener("click", fetchLrclibForCurrent);

  /* --------------------------------------------------------------------------
   * 14. Sitara Backup JSON Export/Import (Schema v2) & Connect LAN Remote
   * ------------------------------------------------------------------------ */
  const backupStatus = document.getElementById("backup-status");

  function exportSitaraBackup() {
    const palObj = PALETTES.find((p) => p.id === state.palette) || PALETTES[0];
    const toTrackJson = (tr) => ({
      id: tr.id,
      title: tr.title,
      artist: tr.artist,
      album: tr.album || "",
      durationMs: Math.round((tr.durationSec || 0) * 1000),
      artworkColors: [16395592, 4854316],
      artworkUrl: null,
      explicit: false,
      artistId: null,
    });

    const doc = {
      format: "sitara-backup",
      schemaVersion: 2,
      appVersion: "3.0.0-apex-web",
      createdAt: Date.now(),
      liked: [...state.likedIds].map((id) => ({ track: toTrackJson(getTrackById(id)), likedAt: Date.now() })),
      savedAlbums: [],
      savedArtists: [],
      playlists: state.playlists.map((pl) => ({
        name: pl.name,
        createdAt: Date.now(),
        updatedAt: Date.now(),
        songs: pl.trackIds.map((tid) => ({ track: toTrackJson(getTrackById(tid)), addedAt: Date.now() })),
      })),
      history: state.history.map((h) => ({
        track: toTrackJson(getTrackById(h.trackId)),
        playedAt: h.playedAt,
        listenedMs: h.listenedMs || 30000,
      })),
      songVolume: [],
      lyricsSource: [],
      settings: {
        dark_mode: "DARK",
        pure_black: String(state.amoled),
        accent: palObj.accent,
        surface_tone: palObj.tone,
        equaliser_on: String(state.eqEnabled),
        equaliser_bands: state.eqBands.join(","),
        equaliser_preamp: String(state.eqPreamp),
        lyrics_offset_ms: String(state.lyricsOffsetMs),
      },
    };

    const blob = new Blob([JSON.stringify(doc, null, 2)], { type: "application/json" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `sitara-backup-${new Date().toISOString().slice(0, 10)}.json`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    if (backupStatus) {
      backupStatus.textContent = `Exported ${doc.liked.length} liked tracks and ${doc.playlists.length} playlists (schema v2).`;
    }
  }

  async function importSitaraBackup(file) {
    if (!file || !backupStatus) return;
    try {
      const json = JSON.parse(await file.text());
      if (json.format !== "sitara-backup") { backupStatus.textContent = "Not a valid Sitara backup file."; return; }
      if (typeof json.schemaVersion !== "number" || json.schemaVersion < 1 || json.schemaVersion > 2) {
        backupStatus.textContent = `Unsupported backup schema version: ${json.schemaVersion}.`;
        return;
      }
      if (Array.isArray(json.liked)) {
        state.likedIds = new Set(json.liked.map((item) => item.track && item.track.id).filter(Boolean));
      }
      if (Array.isArray(json.playlists)) {
        state.playlists = json.playlists.map((pl, idx) => ({
          id: `pl-restored-${idx}`,
          name: pl.name || `Playlist ${idx + 1}`,
          trackIds: Array.isArray(pl.songs) ? pl.songs.map((s) => s.track && s.track.id).filter(Boolean) : [],
        }));
      }
      if (json.settings && typeof json.settings === "object") {
        const s = json.settings;
        if (s.pure_black !== undefined) state.amoled = s.pure_black === "true";
        const matchedPal = PALETTES.find((p) => p.accent === s.accent && p.tone === s.surface_tone)
          || (s.accent === "SAFFRON" && s.tone === "NEUTRAL" ? PALETTES[0] : null);
        if (matchedPal) state.palette = matchedPal.id;
        if (s.equaliser_on !== undefined) state.eqEnabled = s.equaliser_on === "true";
        if (typeof s.equaliser_bands === "string") {
          const parsed = s.equaliser_bands.split(",").map(Number);
          if (parsed.length === 10 && parsed.every(Number.isFinite)) state.eqBands = parsed;
        }
        if (s.equaliser_preamp !== undefined && Number.isFinite(Number(s.equaliser_preamp))) state.eqPreamp = Number(s.equaliser_preamp);
        if (s.lyrics_offset_ms !== undefined && Number.isFinite(Number(s.lyrics_offset_ms))) state.lyricsOffsetMs = Number(s.lyrics_offset_ms);
      }
      applyTheme();
      syncEqUI();
      applyDspSettings();
      renderPlaylistsSidebar();
      renderTrackLists();
      updateNowPlayingUI();
      savePersistedState();
      backupStatus.textContent = `Restored ${state.likedIds.size} likes, ${state.playlists.length} playlists, and settings.`;
    } catch {
      backupStatus.textContent = "Backup file is damaged or could not be read. Library unchanged.";
    }
  }

  const btnExport = document.getElementById("btn-backup-export");
  const inputImport = document.getElementById("backup-import-input");
  if (btnExport) btnExport.addEventListener("click", exportSitaraBackup);
  if (inputImport) {
    inputImport.addEventListener("change", () => {
      if (inputImport.files && inputImport.files[0]) importSitaraBackup(inputImport.files[0]);
      inputImport.value = "";
    });
  }

  const connectForm = document.getElementById("connect-form");
  const connectUrlInput = document.getElementById("connect-url");
  const connectPinInput = document.getElementById("connect-pin");
  const btnDisconnect = document.getElementById("btn-disconnect");
  const connectStatus = document.getElementById("connect-status");

  function disconnectLan() {
    if (state.connect.pollId) { clearInterval(state.connect.pollId); state.connect.pollId = null; }
    state.connect.active = false;
    if (btnDisconnect) btnDisconnect.hidden = true;
    if (connectStatus) connectStatus.textContent = tStr("connectIdle");
  }

  if (connectForm) {
    connectForm.addEventListener("submit", async (e) => {
      e.preventDefault();
      const url = ((connectUrlInput && connectUrlInput.value) || "").trim().replace(/\/+$/, "");
      const pin = ((connectPinInput && connectPinInput.value) || "").trim();
      if (!url || !/^\d{6}$/.test(pin)) {
        if (connectStatus) connectStatus.textContent = "Enter a valid http://<ip>:<port> address and 6-digit PIN.";
        return;
      }
      if (connectStatus) connectStatus.textContent = `Pairing with ${url}...`;
      try {
        const res = await fetch(`${url}/api/state`, { headers: { "X-Sitara-Pin": pin } });
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        const data = await res.json().catch(() => ({}));
        if (state.connect.pollId) { clearInterval(state.connect.pollId); }
        state.connect = { active: true, url, pin, pollId: null };
        applyRemoteState(data);
        if (btnDisconnect) btnDisconnect.hidden = false;
        if (connectStatus) connectStatus.textContent = `Connected to Sitara Connect at ${url}. Transport controls now steer the remote host.`;
        state.connect.pollId = setInterval(async () => {
          const st = await sendConnectCommand("/api/state");
          if (st) applyRemoteState(st);
        }, 2000);
      } catch (err) {
        if (connectStatus) connectStatus.textContent = `Could not reach SitaraConnectServer at ${url} (${err.message}).`;
      }
    });
  }
  if (btnDisconnect) btnDisconnect.addEventListener("click", disconnectLan);

  /* --------------------------------------------------------------------------
   * 15. Flagship Modals: 5-Node Signal Path, 4-Style Poster Studio & Taste DNA
   * ------------------------------------------------------------------------ */
  function renderSignalPathModal() {
    const track = currentTrack();
    const sr = dsp.ctx ? dsp.ctx.sampleRate : 48000;
    const latencyMs = dsp.ctx && typeof dsp.ctx.baseLatency === "number" && dsp.ctx.baseLatency > 0
      ? `${(dsp.ctx.baseLatency * 1000).toFixed(1)} ms base latency`
      : "Hardware buffer latency";
    const channels = dsp.ctx && dsp.ctx.destination ? dsp.ctx.destination.channelCount : 2;
    const renderer = shaderEngine ? shaderEngine.getRendererName() : "Canvas 2D";

    const teleEl = document.getElementById("signal-modal-telemetry");
    if (teleEl) {
      teleEl.textContent = `Web Audio ${sr.toLocaleString()} Hz · ${latencyMs} · ${renderer} Shader`;
    }

    const pureToggle = document.getElementById("toggle-pure-bypass");
    if (pureToggle) pureToggle.checked = state.pureBypass;
    const pureBar = document.getElementById("pure-bypass-bar");
    if (pureBar) pureBar.classList.toggle("is-pure", state.pureBypass);

    const verdictEl = document.getElementById("signal-verdict");
    const verdictText = document.getElementById("signal-verdict-text");
    const busEl = document.getElementById("photon-bus");
    if (verdictEl) verdictEl.classList.toggle("is-pure", state.pureBypass);
    if (busEl) busEl.classList.toggle("is-pure", state.pureBypass);

    const activeModules = [];
    if (state.eqEnabled) activeModules.push("10-Band Biquad EQ");
    if (state.spatialEnabled) activeModules.push("Spatial Soundstage");
    if (state.warmthEnabled) activeModules.push("Analog Warmth");
    if (state.eqLimiter) activeModules.push("Peak Limiter");

    if (verdictText) {
      verdictText.textContent = state.pureBypass
        ? `Pure Bit-Clean Path: ${track.formatLabel || "WEB AUDIO"} routed directly to ${channels}-ch Web Audio destination. All DSP nodes genuinely bypassed.`
        : activeModules.length
          ? `Studio DSP Active: 32-bit float Web Audio processing through ${activeModules.join(", ")}.`
          : `Clean Web Audio Path: All DSP modules currently flat or off at ${sr.toLocaleString()} Hz.`;
    }

    const activePreset = EQ_PRESETS.find((p) => p.id === state.eqPresetId);
    const activeBandCount = state.eqBands.filter((v) => v !== 0).length;

    const nodes = [
      {
        name: "1. Source Stream",
        detail: `${track.title} · ${track.codecDetail || "32-bit Float Web Audio"}`,
        state: track.formatLabel || "WEB AUDIO",
        mode: state.pureBypass ? "pure" : "active",
      },
      {
        name: "2. 10-Band Biquad Equalizer",
        detail: state.pureBypass
          ? "Bypassed via Pure Bypass bus"
          : state.eqEnabled
            ? `${activePreset ? activePreset.en : "Custom"} (${activeBandCount} active bands · Preamp ${state.eqPreamp} dB)`
            : "Switched off in Equalizer",
        state: state.pureBypass || !state.eqEnabled ? "BYPASSED" : "ACTIVE",
        mode: state.pureBypass || !state.eqEnabled ? "bypassed" : "active",
      },
      {
        name: "3. Spatial Soundstage & Analog Warmth",
        detail: state.pureBypass
          ? "Bypassed via Pure Bypass bus"
          : `${state.spatialEnabled ? "Haas Stereo Stage ON" : "Spatial OFF"} · ${state.warmthEnabled ? "Tube WaveShaper ON" : "Warmth OFF"}`,
        state: state.pureBypass || (!state.spatialEnabled && !state.warmthEnabled) ? "BYPASSED" : "ACTIVE",
        mode: state.pureBypass || (!state.spatialEnabled && !state.warmthEnabled) ? "bypassed" : "active",
      },
      {
        name: "4. Dynamics Limiter & Dual-Deck AutoMix",
        detail: state.pureBypass
          ? `Limiter bypassed · AutoMix ${state.automixSec > 0 ? `${state.automixSec}s equal-power` : "off"}`
          : `${state.eqLimiter ? "-2 dB Peak Protection (12:1)" : "Limiter off"} · AutoMix ${state.automixSec > 0 ? `${state.automixSec}s cos/sin` : "off"}`,
        state: dsp.mix.active ? "MIXING A⇄B" : state.pureBypass ? "PURE PASS" : state.eqLimiter ? "ACTIVE" : "BYPASSED",
        mode: state.pureBypass ? "pure" : state.eqLimiter || dsp.mix.active ? "active" : "bypassed",
      },
      {
        name: "5. Audio Output Destination",
        detail: `${channels}-channel Web Audio Destination · ${sr.toLocaleString()} Hz · ${latencyMs}`,
        state: dsp.ctx && dsp.ctx.state === "running" ? "RUNNING" : "READY",
        mode: state.pureBypass ? "pure" : "active",
      },
    ];

    const host = document.getElementById("signal-nodes");
    if (!host) return;
    host.innerHTML = "";
    nodes.forEach((n) => {
      const li = document.createElement("li");
      li.className = `signal-node${n.mode === "pure" ? " is-pure" : ""}${n.mode === "bypassed" ? " is-bypassed" : ""}`;
      li.innerHTML = `<div class="signal-node__info"><div class="signal-node__name"></div><div class="signal-node__detail"></div></div><span class="signal-node__state tabular"></span>`;
      li.querySelector(".signal-node__name").textContent = n.name;
      li.querySelector(".signal-node__detail").textContent = n.detail;
      li.querySelector(".signal-node__state").textContent = n.state;
      host.appendChild(li);
    });
  }

  function openSignalPathModal() {
    closeAllPopovers();
    closeAllModals();
    const modal = document.getElementById("signal-modal");
    if (!modal) return;
    renderSignalPathModal();
    modal.hidden = false;
  }

  function setPureBypass(enabled) {
    state.pureBypass = Boolean(enabled);
    applyDspSettings();
    savePersistedState();
  }

  /* 4-Style Lyrics Poster Studio Controller */
  const posterState = {
    style: "glass",
    ratio: "4:5",
    selectedIndices: [0, 1],
    showRom: true,
    coverImg: null,
  };

  function getActiveLyricIndex(track) {
    if (!track || !track.lyrics || !track.lyrics.length) return 0;
    const effectiveSec = state.positionSec + state.lyricsOffsetMs / 1000;
    if (coreBridge && typeof coreBridge.findActiveLyricIndex === "function") {
      return Math.max(0, coreBridge.findActiveLyricIndex(track.lyrics, effectiveSec));
    }
    let lo = 0;
    let hi = track.lyrics.length;
    while (lo < hi) {
      const mid = (lo + hi) >>> 1;
      if (track.lyrics[mid].t <= effectiveSec) lo = mid + 1;
      else hi = mid;
    }
    return lo === 0 ? 0 : lo - 1;
  }

  function buildPosterPayload() {
    const track = currentTrack();
    const lyrics = (track.lyrics && track.lyrics.length)
      ? track.lyrics
      : [{ t: 0, text: `${track.title} · ${track.artist}`, rom: "" }];
    const chosen = posterState.selectedIndices
      .filter((i) => i >= 0 && i < lyrics.length)
      .sort((a, b) => a - b)
      .slice(0, 4)
      .map((i) => ({
        text: lyrics[i].text,
        rom: lyrics[i].rom || transliterateText(lyrics[i].text),
      }));

    return {
      style: posterState.style,
      ratio: posterState.ratio,
      title: track.title,
      artist: track.artist,
      album: track.album || "",
      bpm: track.bpm || null,
      durationLabel: track.durationSec ? formatTime(track.durationSec) : "",
      palette: track.palette,
      mesh: track.mesh,
      rtl: track.rtl || chosen.some((l) => isRtlText(l.text)),
      showTranslit: posterState.showRom,
      lines: chosen.length ? chosen : [{ text: lyrics[0].text, rom: lyrics[0].rom || "" }],
      coverImg: posterState.coverImg,
      signalTag: state.pureBypass ? `Pure ${formatSampleRateTag()}` : `Web Audio ${formatSampleRateTag()}`,
    };
  }

  function refreshPosterPreview() {
    const canvas = document.getElementById("poster-preview-canvas");
    if (!canvas || !window.SitaraPoster) return;
    window.SitaraPoster.renderLyricsPoster(canvas, buildPosterPayload());
    const countEl = document.getElementById("poster-line-count");
    if (countEl) countEl.textContent = `${posterState.selectedIndices.length} / 4 selected`;
  }

  function renderPosterLinePicker() {
    const host = document.getElementById("poster-lines-picker");
    if (!host) return;
    const track = currentTrack();
    const lyrics = track.lyrics || [];
    host.innerHTML = "";

    if (!lyrics.length) {
      const p = document.createElement("p");
      p.className = "panel-note";
      p.textContent = "No synced lyrics loaded for this track yet. Fetch LRCLIB or drop an .lrc file.";
      host.appendChild(p);
      return;
    }

    lyrics.forEach((line, idx) => {
      const selected = posterState.selectedIndices.includes(idx);
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = `poster-line-opt${selected ? " is-selected" : ""}`;
      btn.innerHTML = `<span class="poster-line-opt__check">${selected ? "✓" : ""}</span><span></span>`;
      btn.children[1].textContent = line.text;
      btn.addEventListener("click", () => {
        const pos = posterState.selectedIndices.indexOf(idx);
        if (pos !== -1) {
          if (posterState.selectedIndices.length > 1) {
            posterState.selectedIndices.splice(pos, 1);
          }
        } else if (posterState.selectedIndices.length < 4) {
          posterState.selectedIndices.push(idx);
        } else {
          posterState.selectedIndices.shift();
          posterState.selectedIndices.push(idx);
        }
        renderPosterLinePicker();
        refreshPosterPreview();
      });
      host.appendChild(btn);
    });
  }

  function openPosterModal() {
    closeAllPopovers();
    closeAllModals();
    const modal = document.getElementById("poster-modal");
    if (!modal) return;

    const track = currentTrack();
    const activeIdx = getActiveLyricIndex(track);
    const total = (track.lyrics && track.lyrics.length) || 0;
    if (total >= 2) {
      posterState.selectedIndices = [activeIdx, Math.min(total - 1, activeIdx + 1)];
      if (posterState.selectedIndices[0] === posterState.selectedIndices[1]) {
        posterState.selectedIndices = [Math.max(0, activeIdx - 1), activeIdx];
      }
    } else {
      posterState.selectedIndices = [0];
    }

    const romChk = document.getElementById("poster-show-rom");
    if (romChk) {
      posterState.showRom = state.showTranslit;
      romChk.checked = posterState.showRom;
    }
    const status = document.getElementById("poster-status");
    if (status) status.textContent = "";

    posterState.coverImg = null;
    if (track.coverUrl) {
      const img = new Image();
      img.crossOrigin = "anonymous";
      img.onload = () => {
        posterState.coverImg = img;
        refreshPosterPreview();
      };
      img.src = track.coverUrl;
    }

    renderPosterLinePicker();
    modal.hidden = false;
    refreshPosterPreview();
  }

  document.querySelectorAll("[data-poster-style]").forEach((btn) => {
    btn.addEventListener("click", () => {
      posterState.style = btn.dataset.posterStyle;
      document.querySelectorAll("[data-poster-style]").forEach((b) => {
        const active = b.dataset.posterStyle === posterState.style;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
      });
      refreshPosterPreview();
    });
  });

  document.querySelectorAll("[data-poster-ratio]").forEach((btn) => {
    btn.addEventListener("click", () => {
      posterState.ratio = btn.dataset.posterRatio;
      document.querySelectorAll("[data-poster-ratio]").forEach((b) => {
        const active = b.dataset.posterRatio === posterState.ratio;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
      });
      refreshPosterPreview();
    });
  });

  const posterRomEl = document.getElementById("poster-show-rom");
  if (posterRomEl) {
    posterRomEl.addEventListener("change", () => {
      posterState.showRom = posterRomEl.checked;
      refreshPosterPreview();
    });
  }

  const btnPosterDownload = document.getElementById("btn-poster-download");
  if (btnPosterDownload) {
    btnPosterDownload.addEventListener("click", async () => {
      if (!window.SitaraPoster) return;
      const ok = await window.SitaraPoster.exportLyricsPoster(buildPosterPayload());
      const status = document.getElementById("poster-status");
      if (status) {
        status.textContent = ok
          ? `Exported crisp ${posterState.ratio === "9:16" ? "1080×1920" : "1080×1350"} PNG.`
          : "Could not export PNG.";
      }
    });
  }

  /* Zero-Cloud Taste DNA / Replay Modal */
  function renderTasteDnaModal() {
    const report = computeTasteDnaReport();
    const noteEl = document.getElementById("dna-source-note");
    if (noteEl) {
      noteEl.textContent = report.isDemo
        ? "Demo session preview active. Play any track to begin tracking your real 100% local Taste DNA."
        : "Live on-device listening history stored only in this browser. Zero cloud servers.";
    }
    const archEl = document.getElementById("dna-archetype");
    const chronoEl = document.getElementById("dna-chronotype");
    const statsEl = document.getElementById("dna-stats");
    const orbEl = document.getElementById("dna-aura-orb");
    if (archEl) archEl.textContent = report.archetype;
    if (chronoEl) chronoEl.textContent = report.chronotype;
    if (orbEl && report.auraColors) {
      orbEl.style.background = `radial-gradient(circle at 32% 30%, #ffffff 0%, ${report.auraColors[1]} 28%, ${report.auraColors[0]} 68%, ${report.auraColors[2]} 100%)`;
    }
    if (statsEl) {
      statsEl.innerHTML = `<span>${report.totalMinutes} min listened</span><span>${report.totalPlays} plays</span><span>${report.purePct}% Pure path</span><span>${report.scriptCount} scripts</span>`;
    }

    const topHost = document.getElementById("dna-top-tracks");
    if (topHost) {
      topHost.innerHTML = "";
      if (!report.topTracks.length) {
        const li = document.createElement("li");
        li.className = "panel-note";
        li.textContent = "Play tracks to build your local top list.";
        topHost.appendChild(li);
      } else {
        report.topTracks.forEach((tr, idx) => {
          const li = document.createElement("li");
          li.className = "dna-top-row";
          li.innerHTML = `<span class="dna-top-row__name"></span><span class="dna-top-row__meta tabular"></span>`;
          li.children[0].textContent = `${idx + 1}. ${tr.title}`;
          li.children[1].textContent = `${tr.plays} plays`;
          topHost.appendChild(li);
        });
      }
    }

    const circHost = document.getElementById("dna-circadian-bars");
    if (circHost) {
      const b = report.buckets;
      const maxVal = Math.max(1, b.dawn, b.day, b.dusk, b.midnight);
      const rows = [
        { label: "Dawn", val: b.dawn },
        { label: "Day", val: b.day },
        { label: "Dusk", val: b.dusk },
        { label: "Midnight", val: b.midnight },
      ];
      circHost.innerHTML = "";
      rows.forEach((r) => {
        const pct = Math.round((r.val / maxVal) * 100);
        const div = document.createElement("div");
        div.className = "dna-bar-row";
        div.innerHTML = `<span>${r.label}</span><div class="dna-bar-track"><div class="dna-bar-fill" style="width:${Math.max(8, pct)}%"></div></div><span class="tabular">${r.val}</span>`;
        circHost.appendChild(div);
      });
    }

    const eqHost = document.getElementById("dna-eq-bias");
    if (eqHost) {
      eqHost.innerHTML = "";
      const title = document.createElement("p");
      title.className = "panel-note";
      title.style.marginTop = "0.45rem";
      title.textContent = `EQ Bias: ${report.eqBiasLabel}`;
      eqHost.appendChild(title);
      [
        { label: "Bass", val: report.bassPct },
        { label: "Mids", val: report.midPct },
        { label: "Air", val: report.treblePct },
      ].forEach((b) => {
        const div = document.createElement("div");
        div.className = "dna-bar-row";
        div.innerHTML = `<span>${b.label}</span><div class="dna-bar-track"><div class="dna-bar-fill" style="width:${b.val}%"></div></div><span class="tabular">${b.val}%</span>`;
        eqHost.appendChild(div);
      });
    }
  }

  function openTasteDnaModal() {
    closeAllPopovers();
    closeAllModals();
    const modal = document.getElementById("dna-modal");
    if (!modal) return;
    const status = document.getElementById("dna-status");
    if (status) status.textContent = "";
    renderTasteDnaModal();
    modal.hidden = false;
  }

  const btnDnaExport = document.getElementById("btn-dna-export");
  if (btnDnaExport) {
    btnDnaExport.addEventListener("click", async () => {
      if (!window.SitaraPoster) return;
      const ok = await window.SitaraPoster.exportTasteDnaPoster(computeTasteDnaReport());
      const status = document.getElementById("dna-status");
      if (status) status.textContent = ok ? "Exported 1080×1920 Replay PNG." : "Export failed.";
    });
  }

  const btnDnaReset = document.getElementById("btn-dna-reset");
  if (btnDnaReset) {
    btnDnaReset.addEventListener("click", () => {
      tasteDna = {
        isDemo: false,
        tracks: {},
        buckets: { dawn: 0, day: 0, dusk: 0, midnight: 0 },
        pureSeconds: 0,
        dspSeconds: 0,
        eqSamples: { bass: 0, mid: 0, treble: 0, count: 0 },
      };
      saveTasteDna();
      renderTasteDnaModal();
      const status = document.getElementById("dna-status");
      if (status) status.textContent = "Local Taste DNA cleared.";
    });
  }

  /* --------------------------------------------------------------------------
   * 16. UI Rendering (Views, Drawer, Feathered Lyrics, Queue, Track Lists, EQ)
   * ------------------------------------------------------------------------ */
  const studioApp = document.getElementById("studio-app");
  const workspaceTitle = document.getElementById("workspace-title");

  function setView(viewName) {
    state.view = viewName;
    ["stage", "library", "eq", "connect"].forEach((v) => {
      const sec = document.getElementById(`view-${v}`);
      if (sec) sec.hidden = v !== viewName;
    });
    document.querySelectorAll("[data-view]").forEach((btn) => {
      btn.classList.toggle("is-active", btn.dataset.view === viewName);
    });
    const dockEqBtn = document.getElementById("dock-btn-eq");
    if (dockEqBtn) dockEqBtn.classList.toggle("is-active", viewName === "eq");

    const keyMap = { stage: "navStage", library: "navLibrary", eq: "navEq", connect: "navConnect" };
    if (workspaceTitle) workspaceTitle.textContent = tStr(keyMap[viewName] || "navStage");
    if (viewName === "eq") drawEqCurve();
  }

  document.querySelectorAll("[data-view]").forEach((btn) => {
    btn.addEventListener("click", () => setView(btn.dataset.view));
  });

  function setDrawerOpen(open) {
    state.drawerOpen = open;
    if (studioApp) studioApp.classList.toggle("is-drawer-collapsed", !open);
    const btn = document.getElementById("btn-drawer-toggle");
    if (btn) btn.setAttribute("aria-expanded", String(open));
  }

  const btnDrawerToggle = document.getElementById("btn-drawer-toggle");
  const btnDrawerClose = document.getElementById("btn-drawer-close");
  if (btnDrawerToggle) btnDrawerToggle.addEventListener("click", () => setDrawerOpen(!state.drawerOpen));
  if (btnDrawerClose) btnDrawerClose.addEventListener("click", () => setDrawerOpen(false));
  setDrawerOpen(state.drawerOpen);

  let lastWideViewport = window.innerWidth > 1120;
  window.addEventListener("resize", () => {
    if (shaderEngine) shaderEngine.resize();
    const isWide = window.innerWidth > 1120;
    if (isWide !== lastWideViewport) {
      lastWideViewport = isWide;
      setDrawerOpen(isWide);
    }
  });

  function setDrawerTab(tabName) {
    state.drawerTab = tabName;
    closeAllPopovers();
    ["lyrics", "queue", "qeq"].forEach((id) => {
      const panel = document.getElementById(`dpanel-${id}`);
      if (panel) panel.hidden = id !== tabName;
    });
    document.querySelectorAll("[data-drawer-tab]").forEach((btn) => {
      const active = btn.dataset.drawerTab === tabName;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-selected", String(active));
    });
    const lyricsAnchor = document.getElementById("lyrics-more-anchor");
    if (lyricsAnchor) lyricsAnchor.hidden = tabName !== "lyrics";
  }

  document.querySelectorAll("[data-drawer-tab]").forEach((btn) => {
    btn.addEventListener("click", () => setDrawerTab(btn.dataset.drawerTab));
  });

  function applyTheme() {
    document.documentElement.dataset.palette = state.palette;
    document.documentElement.dataset.amoled = String(state.amoled);
    document.documentElement.lang = state.lang;

    if (shaderEngine) shaderEngine.setAmoled(state.amoled);

    const amoledCheckbox = document.getElementById("toggle-amoled");
    if (amoledCheckbox) amoledCheckbox.checked = state.amoled;

    document.querySelectorAll("[data-set-lang]").forEach((btn) => {
      const active = btn.dataset.setLang === state.lang;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-checked", String(active));
    });

    document.querySelectorAll("[data-i18n]").forEach((el) => {
      el.textContent = tStr(el.dataset.i18n);
    });

    renderPalettePicker();
    renderEqPresets();
    setView(state.view);
    drawEqCurve();
  }

  function renderPalettePicker() {
    const host = document.getElementById("studio-palettes");
    if (!host) return;
    host.innerHTML = "";
    PALETTES.forEach((pal) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "pal-choice" + (pal.id === state.palette ? " is-active" : "");
      btn.setAttribute("role", "radio");
      btn.setAttribute("aria-checked", String(pal.id === state.palette));

      const dot = document.createElement("span");
      dot.className = "pal-dot";
      dot.style.background = pal.swatch;
      btn.appendChild(dot);

      const label = document.createElement("span");
      label.textContent = state.lang === "bn" ? pal.bn : pal.en;
      btn.appendChild(label);

      btn.addEventListener("click", () => {
        state.palette = pal.id;
        savePersistedState();
        applyTheme();
      });
      host.appendChild(btn);
    });
  }

  function buildStarCoverSvgDataUrl(palette) {
    const [c1, c2, c3] = palette || ["#FA2D48", "#FFD166", "#4A122C"];
    const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs><linearGradient id="bg" x1="0%" y1="0%" x2="100%" y2="100%"><stop offset="0%" stop-color="${c1}"/><stop offset="60%" stop-color="${c3}"/><stop offset="100%" stop-color="#0B0A12"/></linearGradient><radialGradient id="orb" cx="30%" cy="28%" r="62%"><stop offset="0%" stop-color="${c2}" stop-opacity="0.85"/><stop offset="100%" stop-color="${c1}" stop-opacity="0"/></radialGradient></defs><rect width="108" height="108" fill="url(#bg)"/><rect width="108" height="108" fill="url(#orb)"/><g transform="rotate(-22 54 54)"><ellipse cx="54" cy="54" rx="40" ry="13" fill="none" stroke="#FFFFFF" stroke-opacity="0.45" stroke-width="2"/></g><path d="M54,22 Q55,38.74 64.72,46.76 Q51.65,53.33 37.67,57.69 Q31.13,54.54 22,54 Q52.2,52.2 54,22 Z" fill="#FFFFFF" fill-opacity="0.94"/><path d="M70.33,50.31 Q76.87,53.46 86,54 Q55.8,55.8 54,86 Q53,69.26 43.28,61.24 Q57.25,56.89 70.33,50.31 Z" fill="#FFFFFF" fill-opacity="0.68"/></svg>`;
    return `url("data:image/svg+xml,${encodeURIComponent(svg)}")`;
  }

  function updateNowPlayingUI() {
    const track = currentTrack();
    const isLiked = state.likedIds.has(track.id);

    const nowTitle = document.getElementById("now-title");
    const nowArtist = document.getElementById("now-artist");
    const dockTitle = document.getElementById("dock-title");
    const dockArtist = document.getElementById("dock-artist");
    const cinemaTitle = document.getElementById("cinema-title");
    const cinemaArtist = document.getElementById("cinema-artist");
    const cinemaCaption = document.getElementById("cinema-caption");

    if (nowTitle) nowTitle.textContent = track.title;
    if (nowArtist) nowArtist.textContent = `${track.artist} · ${track.album}`;
    if (dockTitle) dockTitle.textContent = track.title;
    if (dockArtist) dockArtist.textContent = track.artist;
    if (cinemaTitle) cinemaTitle.textContent = track.title;
    if (cinemaArtist) cinemaArtist.textContent = `${track.artist} · ${track.album}`;
    if (cinemaCaption) cinemaCaption.textContent = `${track.artist} · ${track.album}`;

    const likeBtn = document.getElementById("btn-stage-like");
    if (likeBtn) {
      likeBtn.setAttribute("aria-pressed", String(isLiked));
      likeBtn.setAttribute("aria-label", isLiked ? "Unlike track" : "Like track");
    }

    const coverImg = document.getElementById("stage-cover-img");
    const coverCanvasEl = document.getElementById("stage-cover-canvas");
    const cinemaImg = document.getElementById("cinema-cover-img");
    const cinemaCanvasEl = document.getElementById("cinema-cover-canvas");
    const dockThumb = document.getElementById("dock-thumb");

    if (track.coverUrl) {
      if (coverImg) { coverImg.src = track.coverUrl; coverImg.hidden = false; }
      if (coverCanvasEl) coverCanvasEl.hidden = true;
      if (cinemaImg) { cinemaImg.src = track.coverUrl; cinemaImg.hidden = false; }
      if (cinemaCanvasEl) cinemaCanvasEl.hidden = true;
      if (dockThumb) dockThumb.style.backgroundImage = `url(${track.coverUrl})`;
    } else {
      if (coverImg) coverImg.hidden = true;
      if (coverCanvasEl) coverCanvasEl.hidden = false;
      if (cinemaImg) cinemaImg.hidden = true;
      if (cinemaCanvasEl) cinemaCanvasEl.hidden = false;
      if (dockThumb) dockThumb.style.backgroundImage = buildStarCoverSvgDataUrl(track.palette);
      drawCoverIntoCanvas(coverCanvas, coverCtx, track, 0);
      drawCoverIntoCanvas(cinemaCoverCanvas, cinemaCoverCtx, track, 0);
    }
    updateTimeReadouts();
  }

  function syncPlayButtons() {
    ["dock-play", "cinema-play"].forEach((id) => {
      const btn = document.getElementById(id);
      if (btn) {
        btn.classList.toggle("is-playing", state.isPlaying);
        btn.setAttribute("aria-label", state.isPlaying ? "Pause" : "Play");
      }
    });
    const coverWrap = document.getElementById("stage-cover-wrap");
    if (coverWrap) coverWrap.classList.toggle("is-playing", state.isPlaying);
  }

  function syncScrubberBars(progress) {
    const clamped = Math.max(0, Math.min(1, progress));
    const valStr = String(Math.round(clamped * 1000));
    const pctStr = clamped.toFixed(4);
    ["dock-scrubber", "cinema-scrubber"].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.value = valStr;
    });
    ["dock-scrubber-track", "cinema-scrubber-track", "dock-mobile-progress"].forEach((id) => {
      const el = document.getElementById(id);
      if (el) el.style.setProperty("--progress", pctStr);
    });
  }

  function updateTimeReadouts() {
    const track = currentTrack();
    const dur = track.durationSec || 1;
    const progress = Math.max(0, Math.min(1, state.positionSec / dur));
    const remSec = Math.max(0, dur - state.positionSec);

    const elapsedStr = formatTime(state.positionSec);
    const remStr = `−${formatTime(remSec)}`;

    const de = document.getElementById("dock-elapsed");
    const dd = document.getElementById("dock-duration");
    const ce = document.getElementById("cinema-elapsed");
    const cr = document.getElementById("cinema-remaining");

    if (de) de.textContent = elapsedStr;
    if (dd) dd.textContent = remStr;
    if (ce) ce.textContent = elapsedStr;
    if (cr) cr.textContent = remStr;

    syncScrubberBars(progress);
    highlightActiveLyrics();
  }

  const lyricsDomCache = {
    "drawer-lyrics-list": { host: null, rows: [], lastActive: -1 },
    "cinema-lines": { host: null, rows: [], lastActive: -1 },
  };
  let lastInlineLyricKey = "";

  function renderLyricsUI() {
    const track = currentTrack();
    const drawerHost = document.getElementById("drawer-lyrics-list");
    const cinemaHost = document.getElementById("cinema-lines");
    if (lyricsStatus) lyricsStatus.textContent = track.lyricsSource || "No lyrics loaded";
    lastInlineLyricKey = "";

    if (track.lyrics && track.lyrics.length && coreBridge && typeof coreBridge.attachLyricsIndex === "function") {
      coreBridge.attachLyricsIndex(track.lyrics);
    }

    const buildInto = (hostId, host, cls) => {
      const slot = lyricsDomCache[hostId];
      slot.host = host;
      slot.rows = [];
      slot.lastActive = -1;
      if (!host) return;
      host.innerHTML = "";
      if (!track.lyrics || !track.lyrics.length) {
        const p = document.createElement("p");
        p.className = "panel-note";
        p.style.padding = "1.5rem 0";
        p.textContent = "Open the options menu to fetch LRCLIB or drop a matching .lrc/.ttml file for synced lyrics.";
        host.appendChild(p);
        return;
      }
      const frag = document.createDocumentFragment();
      track.lyrics.forEach((line, idx) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = `${cls}` + (track.rtl || isRtlText(line.text) ? ` ${cls}--rtl` : "");
        btn.dataset.idx = String(idx);

        const main = document.createElement("span");
        main.className = `${cls}__main`;
        const tokens = line.text.split(/(\s+)/);
        const totalChars = Math.max(1, line.text.replace(/\s+/g, "").length);
        let charCursor = 0;
        const wordsMeta = [];
        tokens.forEach((tok) => {
          if (!tok) return;
          if (/^\s+$/.test(tok)) {
            main.appendChild(document.createTextNode(tok));
          } else {
            const w = document.createElement("span");
            w.className = "karaoke-word";
            w.textContent = tok;
            const startFrac = charCursor / totalChars;
            charCursor += tok.length;
            const endFrac = charCursor / totalChars;
            w.dataset.ws = startFrac.toFixed(4);
            w.dataset.we = endFrac.toFixed(4);
            wordsMeta.push({ el: w, ws: startFrac, we: Math.max(startFrac + 0.01, endFrac) });
            main.appendChild(w);
          }
        });
        btn.appendChild(main);

        const romText = line.rom || transliterateText(line.text);
        if (state.showTranslit && romText) {
          const rom = document.createElement("span");
          rom.className = `${cls}__rom`;
          rom.textContent = romText;
          btn.appendChild(rom);
        }

        btn.addEventListener("click", () => {
          seekTo(Math.max(0, line.t - state.lyricsOffsetMs / 1000 + 0.05));
        });
        slot.rows.push({ btn, words: wordsMeta });
        frag.appendChild(btn);
      });
      host.appendChild(frag);
    };

    buildInto("drawer-lyrics-list", drawerHost, "d-lyric");
    buildInto("cinema-lines", cinemaHost, "c-line");
    highlightActiveLyrics(true);
  }

  function highlightActiveLyrics(immediate = false) {
    const track = currentTrack();
    const inlineLine = document.getElementById("inline-lyric-text");
    const inlineRom = document.getElementById("inline-lyric-rom");

    if (!track.lyrics || !track.lyrics.length) {
      if (inlineLine) inlineLine.textContent = "Drop an .lrc/.ttml file or fetch synced lyrics via LRCLIB";
      if (inlineRom) inlineRom.hidden = true;
      return;
    }

    const effectiveSec = state.positionSec + state.lyricsOffsetMs / 1000;
    const activeIdx = getActiveLyricIndex(track);

    /* Smooth per-word sequential sweep progress 0..1 across active line */
    const startT = track.lyrics[activeIdx].t;
    const nextT = activeIdx + 1 < track.lyrics.length ? track.lyrics[activeIdx + 1].t : (track.durationSec || startT + 12);
    const span = Math.max(0.6, nextT - startT);
    const lineFrac = Math.max(0.06, Math.min(1, (effectiveSec - startT) / span));

    /* Update 1-line inline live lyric preview only when active line or translit mode changes */
    const curLine = track.lyrics[activeIdx];
    const inlineKey = `${track.id}:${activeIdx}:${state.showTranslit ? 1 : 0}`;
    if (inlineKey !== lastInlineLyricKey) {
      lastInlineLyricKey = inlineKey;
      if (inlineLine) inlineLine.textContent = curLine.text;
      if (inlineRom) {
        const rom = curLine.rom || transliterateText(curLine.text);
        if (state.showTranslit && rom) {
          inlineRom.textContent = rom;
          inlineRom.hidden = false;
        } else {
          inlineRom.hidden = true;
        }
      }
    }

    /* O(1) DOM delta updates via cached row & word references (zero per-frame querySelectorAll) */
    const hostIds = ["drawer-lyrics-list", "cinema-lines"];
    for (let h = 0; h < hostIds.length; h += 1) {
      const slot = lyricsDomCache[hostIds[h]];
      const host = slot.host;
      const rows = slot.rows;
      if (!host || !rows.length) continue;

      const prevIdx = slot.lastActive;
      const changed = prevIdx !== activeIdx;
      if (changed) {
        if (prevIdx >= 0 && prevIdx < rows.length) {
          const prevRow = rows[prevIdx];
          prevRow.btn.classList.remove("is-active");
          for (let w = 0; w < prevRow.words.length; w += 1) {
            prevRow.words[w].el.classList.remove("is-sung", "is-sweeping");
          }
          if (prevIdx > 0) rows[prevIdx - 1].btn.classList.remove("is-near");
          if (prevIdx + 1 < rows.length) rows[prevIdx + 1].btn.classList.remove("is-near");
        }
        if (activeIdx > 0) rows[activeIdx - 1].btn.classList.add("is-near");
        if (activeIdx + 1 < rows.length) rows[activeIdx + 1].btn.classList.add("is-near");
        rows[activeIdx].btn.classList.remove("is-near");
        rows[activeIdx].btn.classList.add("is-active");
        slot.lastActive = activeIdx;
      }

      const actRow = rows[activeIdx];
      for (let w = 0; w < actRow.words.length; w += 1) {
        const wm = actRow.words[w];
        const wf = Math.max(0, Math.min(100, ((lineFrac - wm.ws) / (wm.we - wm.ws)) * 100));
        const isSung = wf >= 99.9;
        const isSweeping = wf > 0.1 && wf < 99.9;
        wm.el.classList.toggle("is-sung", isSung);
        wm.el.classList.toggle("is-sweeping", isSweeping);
        if (isSweeping) {
          const a = wf * 1.18 - 18;
          const b = wf * 1.18;
          wm.el.style.setProperty("--wf-a", `${a.toFixed(1)}%`);
          wm.el.style.setProperty("--wf-b", `${b.toFixed(1)}%`);
        }
      }

      if ((changed || immediate) && host.offsetParent !== null) {
        const targetTop = Math.max(0, actRow.btn.offsetTop - host.clientHeight * 0.38);
        if (typeof host.scrollTo === "function") {
          host.scrollTo({ top: targetTop, behavior: immediate || isReducedMotion() ? "auto" : "smooth" });
        } else {
          host.scrollTop = targetTop;
        }
      }
    }
  }

  function renderQueueUI() {
    const host = document.getElementById("drawer-queue-list");
    const countEl = document.getElementById("queue-count");
    if (!host) return;
    if (countEl) countEl.textContent = `${state.queue.length} tracks`;
    host.innerHTML = "";

    state.queue.forEach((tid, idx) => {
      const tr = getTrackById(tid);
      const row = document.createElement("div");
      row.className = "queue-item" + (idx === state.currentIdx ? " is-current" : "");

      const art = document.createElement("div");
      art.className = "queue-item__art";
      art.style.backgroundImage = tr.coverUrl ? `url(${tr.coverUrl})` : buildStarCoverSvgDataUrl(tr.palette);

      const info = document.createElement("div");
      info.className = "queue-item__info";
      info.innerHTML = `<div class="queue-item__title"></div><div class="queue-item__artist"></div>`;
      info.querySelector(".queue-item__title").textContent = tr.title;
      info.querySelector(".queue-item__artist").textContent = tr.artist;
      info.addEventListener("click", () => {
        state.currentIdx = idx;
        loadCurrentTrack(true);
      });

      const btns = document.createElement("div");
      btns.className = "queue-item__btns";

      const up = document.createElement("button");
      up.type = "button";
      up.textContent = "↑";
      up.title = "Move up";
      up.addEventListener("click", () => {
        if (idx <= 0) return;
        [state.queue[idx - 1], state.queue[idx]] = [state.queue[idx], state.queue[idx - 1]];
        if (state.currentIdx === idx) state.currentIdx = idx - 1;
        else if (state.currentIdx === idx - 1) state.currentIdx = idx;
        renderQueueUI();
      });

      const del = document.createElement("button");
      del.type = "button";
      del.textContent = "×";
      del.title = "Remove from queue";
      del.addEventListener("click", () => {
        if (state.queue.length <= 1) return;
        state.queue.splice(idx, 1);
        if (state.currentIdx >= state.queue.length) state.currentIdx = state.queue.length - 1;
        renderQueueUI();
      });

      btns.appendChild(up);
      btns.appendChild(del);
      row.appendChild(art);
      row.appendChild(info);
      row.appendChild(btns);
      host.appendChild(row);
    });
  }

  function addTrackToActivePlaylist(trackId) {
    const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0];
    if (pl && !pl.trackIds.includes(trackId)) {
      pl.trackIds.push(trackId);
      savePersistedState();
      renderPlaylistsSidebar();
      if (state.libFilter === "playlist") renderTrackLists();
      return true;
    }
    return false;
  }

  function buildTrackRow(track) {
    const current = currentTrack();
    const liked = state.likedIds.has(track.id);
    const row = document.createElement("div");
    row.className = "track-row" + (current.id === track.id ? " is-current" : "");

    const art = document.createElement("div");
    art.className = "track-row__art";
    if (track.coverUrl) {
      const img = document.createElement("img");
      img.src = track.coverUrl;
      img.alt = "";
      art.appendChild(img);
    } else {
      art.style.backgroundImage = buildStarCoverSvgDataUrl(track.palette);
    }

    const info = document.createElement("div");
    info.className = "track-row__info";
    const tEl = document.createElement("div");
    tEl.className = "track-row__title";
    tEl.textContent = track.title;
    const sEl = document.createElement("div");
    sEl.className = "track-row__sub";
    sEl.textContent = `${track.artist} · ${track.album}`;
    info.appendChild(tEl);
    info.appendChild(sEl);

    const dur = document.createElement("span");
    dur.className = "track-row__dur tabular";
    dur.textContent = track.durationSec ? formatTime(track.durationSec) : "--:--";

    const actions = document.createElement("div");
    actions.className = "track-row__actions";

    const likeBtn = document.createElement("button");
    likeBtn.type = "button";
    likeBtn.className = "row-icon-btn";
    likeBtn.setAttribute("aria-pressed", String(liked));
    likeBtn.setAttribute("aria-label", liked ? "Unlike track" : "Like track");
    likeBtn.title = "Toggle like";
    likeBtn.innerHTML = `<svg class="heart-icon" viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M12 20.4 4.8 13.7a4.9 4.9 0 0 1 6.9-7l.3.3.3-.3a4.9 4.9 0 0 1 6.9 7L12 20.4z" fill="none" stroke="currentColor" stroke-width="1.9" stroke-linejoin="round"/></svg>`;
    likeBtn.addEventListener("click", (e) => {
      e.stopPropagation();
      toggleLike(track.id);
    });

    const addPl = document.createElement("button");
    addPl.type = "button";
    addPl.className = "row-icon-btn";
    addPl.setAttribute("aria-label", "Add to active playlist");
    addPl.title = "Add to active playlist";
    addPl.innerHTML = `<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M12 5v14M5 12h14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>`;
    addPl.addEventListener("click", (e) => {
      e.stopPropagation();
      addTrackToActivePlaylist(track.id);
      addPl.classList.add("is-done");
      addPl.innerHTML = `<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M5 13l4 4L19 7" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"/></svg>`;
      setTimeout(() => {
        addPl.classList.remove("is-done");
        addPl.innerHTML = `<svg viewBox="0 0 24 24" width="15" height="15" aria-hidden="true"><path d="M12 5v14M5 12h14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"/></svg>`;
      }, 1100);
    });

    actions.appendChild(likeBtn);
    actions.appendChild(addPl);
    row.appendChild(art);
    row.appendChild(info);
    row.appendChild(dur);
    row.appendChild(actions);

    row.addEventListener("click", () => {
      let qIdx = state.queue.indexOf(track.id);
      if (qIdx === -1) {
        state.queue.push(track.id);
        qIdx = state.queue.length - 1;
      }
      if (state.automixSec > 0 && state.isPlaying && qIdx !== state.currentIdx && !dsp.mix.active) {
        startEqualPowerCrossfade(qIdx);
      } else {
        state.currentIdx = qIdx;
        loadCurrentTrack(true);
      }
    });

    return row;
  }

  function renderTrackLists(libraryOnly = false) {
    if (!libraryOnly) {
      const stageHost = document.getElementById("stage-track-list");
      if (stageHost) {
        const frag = document.createDocumentFragment();
        state.tracks.forEach((tr) => frag.appendChild(buildTrackRow(tr)));
        stageHost.innerHTML = "";
        stageHost.appendChild(frag);
      }
    }

    const libHost = document.getElementById("library-track-list");
    const plHeader = document.getElementById("playlist-header");
    const plTitle = document.getElementById("active-playlist-title");
    if (!libHost) return;

    let list = [...state.tracks];
    if (state.libFilter === "liked") list = list.filter((tr) => state.likedIds.has(tr.id));
    else if (state.libFilter === "local") list = list.filter((tr) => tr.source === "file");
    else if (state.libFilter === "playlist") {
      const pl = state.playlists.find((p) => p.id === state.activePlaylistId) || state.playlists[0];
      if (plHeader) plHeader.hidden = false;
      if (plTitle && pl) plTitle.textContent = `${pl.name} (${pl.trackIds.length} tracks)`;
      list = pl ? pl.trackIds.map(getTrackById) : [];
    }
    if (state.libFilter !== "playlist" && plHeader) plHeader.hidden = true;

    if (state.libQuery.trim()) {
      if (coreBridge && typeof coreBridge.searchTracks === "function") {
        list = coreBridge.searchTracks(state.libQuery, list, 0);
      } else {
        const q = state.libQuery.trim().toLowerCase();
        list = list.filter((tr) =>
          tr.title.toLowerCase().includes(q) ||
          tr.artist.toLowerCase().includes(q) ||
          (tr.album || "").toLowerCase().includes(q)
        );
      }
    }

    libHost.innerHTML = "";
    if (!list.length) {
      const empty = document.createElement("p");
      empty.className = "panel-note";
      empty.style.padding = "1rem 0.5rem";
      empty.textContent = "No matching tracks here yet. Drop audio files above or pick another filter.";
      libHost.appendChild(empty);
      return;
    }
    const libFrag = document.createDocumentFragment();
    list.forEach((tr) => libFrag.appendChild(buildTrackRow(tr)));
    libHost.appendChild(libFrag);
  }

  function renderPlaylistsSidebar() {
    const host = document.getElementById("sidebar-playlists");
    if (!host) return;
    host.innerHTML = "";
    state.playlists.forEach((pl) => {
      const li = document.createElement("li");
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = pl.id === state.activePlaylistId && state.libFilter === "playlist" ? "is-active" : "";

      const nameSpan = document.createElement("span");
      nameSpan.textContent = pl.name;
      const countSpan = document.createElement("span");
      countSpan.className = "playlist-nav__count";
      countSpan.textContent = String(pl.trackIds.length);
      btn.appendChild(nameSpan);
      btn.appendChild(countSpan);

      btn.addEventListener("click", () => {
        state.activePlaylistId = pl.id;
        state.libFilter = "playlist";
        setView("library");
        syncLibraryTabs();
        renderTrackLists();
        renderPlaylistsSidebar();
      });
      li.appendChild(btn);
      host.appendChild(li);
    });
  }

  function createPlaylistFlow() {
    const name = window.prompt("New playlist name:", `Mix ${state.playlists.length + 1}`);
    if (!name || !name.trim()) return;
    const pl = { id: `pl-${Date.now()}`, name: name.trim(), trackIds: [currentTrack().id] };
    state.playlists.push(pl);
    state.activePlaylistId = pl.id;
    savePersistedState();
    renderPlaylistsSidebar();
    renderTrackLists();
  }

  function toggleLike(id) {
    if (state.connect.active) {
      sendConnectCommand("/api/command", { command: "toggle_like" });
      return;
    }
    if (state.likedIds.has(id)) state.likedIds.delete(id);
    else state.likedIds.add(id);
    savePersistedState();
    updateNowPlayingUI();
    renderTrackLists();
  }

  /* --------------------------------------------------------------------------
   * 17. Equalizer Faders, Curve Canvas & Spatial/Warmth Toggles
   * ------------------------------------------------------------------------ */
  function renderEqPresets() {
    const fullHost = document.getElementById("eq-presets");
    const quickHost = document.getElementById("quick-eq-presets");
    const summary = document.getElementById("quick-eq-summary");
    const activePreset = EQ_PRESETS.find((p) => p.id === state.eqPresetId);
    if (summary) {
      summary.textContent = state.pureBypass
        ? "Pure Bypass active · EQ bypassed"
        : `Preset: ${activePreset ? activePreset.en : "Custom"} · Preamp ${state.eqPreamp} dB`;
    }

    const populate = (host) => {
      if (!host) return;
      host.innerHTML = "";
      EQ_PRESETS.forEach((preset) => {
        const btn = document.createElement("button");
        btn.type = "button";
        btn.className = "preset-btn" + (state.eqPresetId === preset.id ? " is-active" : "");
        btn.setAttribute("role", "radio");
        btn.setAttribute("aria-checked", String(state.eqPresetId === preset.id));
        btn.textContent = state.lang === "bn" ? preset.bn : preset.en;
        btn.addEventListener("click", () => applyEqPreset(preset));
        host.appendChild(btn);
      });
    };

    populate(fullHost);
    populate(quickHost);
  }

  function applyEqPreset(preset) {
    state.eqEnabled = true;
    state.eqPresetId = preset.id;
    state.eqBands = [...preset.bands];
    state.eqPreamp = -Math.max(0, ...preset.bands);
    syncEqUI();
    applyDspSettings();
    savePersistedState();
  }

  function buildEqFaders() {
    const host = document.getElementById("eq-faders");
    if (!host) return;
    host.innerHTML = "";
    EQ_LABELS.forEach((hz, idx) => {
      const col = document.createElement("div");
      col.className = "eq-fader-col";

      const db = document.createElement("span");
      db.className = "eq-fader-db tabular";
      db.id = `eq-db-${idx}`;

      const wrap = document.createElement("div");
      wrap.className = "eq-fader-wrap";

      const range = document.createElement("input");
      range.type = "range";
      range.min = "-12";
      range.max = "12";
      range.step = "1";
      range.id = `eq-slider-${idx}`;
      range.setAttribute("aria-label", `${hz} Hz band gain`);
      range.addEventListener("input", () => {
        state.eqEnabled = true;
        state.eqPresetId = "custom";
        state.eqBands[idx] = Number(range.value);
        syncEqUI();
        applyDspSettings();
        savePersistedState();
      });

      const label = document.createElement("span");
      label.className = "eq-fader-hz tabular";
      label.textContent = hz;

      wrap.appendChild(range);
      col.appendChild(db);
      col.appendChild(wrap);
      col.appendChild(label);
      host.appendChild(col);
    });
  }

  function syncEqUI() {
    const enEl = document.getElementById("eq-enabled");
    const spEl = document.getElementById("dsp-spatial");
    const wmEl = document.getElementById("dsp-warmth");
    const limEl = document.getElementById("eq-limiter");
    const preEl = document.getElementById("eq-preamp-slider");
    const preVal = document.getElementById("eq-preamp-val");
    if (enEl) enEl.checked = state.eqEnabled;
    if (spEl) spEl.checked = state.spatialEnabled;
    if (wmEl) wmEl.checked = state.warmthEnabled;
    if (limEl) limEl.checked = state.eqLimiter;
    if (preEl) preEl.value = String(state.eqPreamp);
    if (preVal) preVal.textContent = `${state.eqPreamp > 0 ? "+" : ""}${state.eqPreamp} dB`;

    state.eqBands.forEach((val, idx) => {
      const sl = document.getElementById(`eq-slider-${idx}`);
      const db = document.getElementById(`eq-db-${idx}`);
      if (sl) sl.value = String(val);
      if (db) db.textContent = val > 0 ? `+${val}` : String(val);
    });
    renderEqPresets();
    drawEqCurve();
  }

  function drawEqCurve() {
    const canvas = document.getElementById("eq-curve-canvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);

    ctx.strokeStyle = "rgba(255,255,255,0.12)";
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(0, h / 2);
    ctx.lineTo(w, h / 2);
    ctx.stroke();

    const active = state.eqEnabled && !state.pureBypass;
    const accent = getCssVar("--accent");
    const bright = active ? getCssVar("--accent-bright") : "#34D399";
    const padX = 28;
    const stepX = (w - padX * 2) / (state.eqBands.length - 1);

    const pts = state.eqBands.map((db, i) => ({
      x: padX + i * stepX,
      y: h / 2 - (active ? db : 0) * ((h - 28) / 24),
    }));

    ctx.beginPath();
    ctx.moveTo(pts[0].x, h);
    ctx.lineTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i += 1) {
      const mx = (pts[i].x + pts[i + 1].x) * 0.5;
      const my = (pts[i].y + pts[i + 1].y) * 0.5;
      ctx.quadraticCurveTo(pts[i].x, pts[i].y, mx, my);
    }
    ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y);
    ctx.lineTo(pts[pts.length - 1].x, h);
    ctx.closePath();
    const areaGrad = ctx.createLinearGradient(0, 0, 0, h);
    areaGrad.addColorStop(0, "rgba(255, 255, 255, 0.2)");
    areaGrad.addColorStop(1, "rgba(255, 255, 255, 0)");
    ctx.fillStyle = areaGrad;
    ctx.fill();

    ctx.beginPath();
    ctx.moveTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i += 1) {
      const mx = (pts[i].x + pts[i + 1].x) * 0.5;
      const my = (pts[i].y + pts[i + 1].y) * 0.5;
      ctx.quadraticCurveTo(pts[i].x, pts[i].y, mx, my);
    }
    ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y);
    ctx.strokeStyle = bright;
    ctx.lineWidth = 2.5;
    ctx.stroke();

    pts.forEach((pt) => {
      ctx.fillStyle = "#ffffff";
      ctx.beginPath();
      ctx.arc(pt.x, pt.y, 4, 0, Math.PI * 2);
      ctx.fill();
      ctx.strokeStyle = active ? accent : "#34D399";
      ctx.lineWidth = 1.5;
      ctx.stroke();
    });
  }

  buildEqFaders();

  /* --------------------------------------------------------------------------
   * 18. 10-Foot Living Cinema Mode (5-Second Auto-Hiding Glass HUD) + Cmd+K
   * ------------------------------------------------------------------------ */
  const cmdModal = document.getElementById("cmd-modal");
  const cmdInput = document.getElementById("cmd-input");
  const cmdResults = document.getElementById("cmd-results");
  const cinemaOverlay = document.getElementById("cinema-overlay");
  let cinemaHudTimer = null;
  let cmdList = [];
  let cmdFocusIdx = 0;

  function wakeCinemaHud() {
    if (!cinemaOverlay || cinemaOverlay.hidden) return;
    cinemaOverlay.classList.remove("is-hud-hidden");
    if (cinemaHudTimer) clearTimeout(cinemaHudTimer);
    cinemaHudTimer = setTimeout(() => {
      if (cinemaOverlay && !cinemaOverlay.hidden) {
        cinemaOverlay.classList.add("is-hud-hidden");
      }
    }, 5000);
  }

  function toggleCinema(force) {
    if (!cinemaOverlay) return;
    closeAllPopovers();
    const open = typeof force === "boolean" ? force : cinemaOverlay.hidden;
    cinemaOverlay.hidden = !open;
    document.body.classList.toggle("is-cinema", open);
    if (shaderEngine) shaderEngine.setCinema(open);
    const dockCinemaBtn = document.getElementById("dock-btn-cinema");
    if (dockCinemaBtn) dockCinemaBtn.classList.toggle("is-active", open);
    if (open) {
      closeAllModals();
      highlightActiveLyrics(true);
      wakeCinemaHud();
    } else if (cinemaHudTimer) {
      clearTimeout(cinemaHudTimer);
      cinemaHudTimer = null;
      cinemaOverlay.classList.remove("is-hud-hidden");
    }
  }

  if (cinemaOverlay) {
    ["mousemove", "mousedown", "touchstart", "keydown"].forEach((evt) => {
      cinemaOverlay.addEventListener(evt, wakeCinemaHud, { passive: true });
    });
  }

  function buildCommands() {
    const items = [
      { label: state.isPlaying ? "Pause playback" : "Play current track", kind: "Playback", run: togglePlay },
      { label: "Next track (AutoMix if armed)", kind: "Playback", run: () => playNext(false) },
      { label: "Previous track", kind: "Playback", run: playPrev },
      { label: "Open 5-Node Photon Signal Path", kind: "Audio", run: openSignalPathModal },
      { label: state.pureBypass ? "Disable Pure Bypass (Resume DSP)" : "Enable 1-Tap Pure Bypass", kind: "Audio", run: () => setPureBypass(!state.pureBypass) },
      { label: "Open 4-Style Lyrics Poster Studio", kind: "Studio", run: openPosterModal },
      { label: "Open Zero-Cloud Taste DNA Replay", kind: "Replay", run: openTasteDnaModal },
      { label: "Open 10-Foot Living Cinema Mode (C)", kind: "View", run: () => toggleCinema(true) },
      { label: "Go to Now Playing", kind: "View", run: () => setView("stage") },
      { label: "Go to Library", kind: "View", run: () => setView("library") },
      { label: "Go to 10-Band Equalizer", kind: "View", run: () => setView("eq") },
      { label: "Go to Connect & Settings", kind: "View", run: () => setView("connect") },
      { label: "Fetch LRCLIB synced lyrics", kind: "Lyrics", run: fetchLrclibForCurrent },
      { label: "Export Sitara Backup JSON", kind: "Backup", run: exportSitaraBackup },
      { label: "Toggle Pure Black AMOLED", kind: "Theme", run: () => { state.amoled = !state.amoled; savePersistedState(); applyTheme(); } },
      { label: state.lang === "en" ? "Switch language to Bangla" : "Switch language to English", kind: "Language", run: () => { state.lang = state.lang === "en" ? "bn" : "en"; savePersistedState(); applyTheme(); } },
    ];
    state.tracks.forEach((tr) => {
      items.push({
        label: `Play ${tr.title} (${tr.artist})`,
        kind: "Track",
        run: () => {
          let idx = state.queue.indexOf(tr.id);
          if (idx === -1) { state.queue.push(tr.id); idx = state.queue.length - 1; }
          state.currentIdx = idx;
          loadCurrentTrack(true);
        },
      });
    });
    PALETTES.forEach((p) => {
      items.push({ label: `Palette: ${p.en}`, kind: "Palette", run: () => { state.palette = p.id; savePersistedState(); applyTheme(); } });
    });
    EQ_PRESETS.forEach((eq) => {
      items.push({ label: `EQ Preset: ${eq.en}`, kind: "EQ", run: () => applyEqPreset(eq) });
    });
    return items;
  }

  function renderCmdResults(query) {
    if (!cmdResults) return;
    const q = (query || "").trim().toLowerCase();
    cmdList = buildCommands().filter((it) => !q || it.label.toLowerCase().includes(q) || it.kind.toLowerCase().includes(q));
    cmdFocusIdx = 0;
    cmdResults.innerHTML = "";
    cmdList.slice(0, 14).forEach((item, idx) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "cmd-row" + (idx === 0 ? " is-focused" : "");
      btn.innerHTML = `<span></span><span class="cmd-row__kind"></span>`;
      btn.children[0].textContent = item.label;
      btn.children[1].textContent = item.kind;
      btn.addEventListener("click", () => {
        if (cmdModal) cmdModal.hidden = true;
        item.run();
      });
      cmdResults.appendChild(btn);
    });
  }

  function openCmdPalette() {
    if (!cmdModal || !cmdInput) return;
    closeAllPopovers();
    closeAllModals();
    cmdModal.hidden = false;
    cmdInput.value = "";
    renderCmdResults("");
    cmdInput.focus();
  }

  if (cmdInput) {
    cmdInput.addEventListener("input", () => renderCmdResults(cmdInput.value));
    cmdInput.addEventListener("keydown", (e) => {
      if (!cmdResults) return;
      const rows = cmdResults.querySelectorAll(".cmd-row");
      if (!rows.length) return;
      if (e.key === "ArrowDown") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx + 1) % rows.length; }
      else if (e.key === "ArrowUp") { e.preventDefault(); cmdFocusIdx = (cmdFocusIdx - 1 + rows.length) % rows.length; }
      else if (e.key === "Enter") {
        e.preventDefault();
        if (cmdList[cmdFocusIdx]) {
          if (cmdModal) cmdModal.hidden = true;
          cmdList[cmdFocusIdx].run();
        }
        return;
      }
      rows.forEach((r, i) => r.classList.toggle("is-focused", i === cmdFocusIdx));
    });
  }

  document.addEventListener("keydown", (e) => {
    const tag = (e.target && e.target.tagName) || "";
    const inField = tag === "INPUT" || tag === "TEXTAREA" || tag === "SELECT";

    if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === "k") {
      e.preventDefault();
      if (cmdModal && cmdModal.hidden) openCmdPalette();
      else if (cmdModal) cmdModal.hidden = true;
      return;
    }

    if (e.key === "Escape") {
      closeAllPopovers();
      closeAllModals();
      toggleCinema(false);
      return;
    }

    if (inField) return;
    const k = e.key.toLowerCase();
    if (e.code === "Space") { e.preventDefault(); togglePlay(); }
    else if (e.key === "ArrowRight") { e.preventDefault(); playNext(false); }
    else if (e.key === "ArrowLeft") { e.preventDefault(); playPrev(); }
    else if (k === "s") toggleShuffle();
    else if (k === "r") cycleRepeat();
    else if (k === "l") { setDrawerOpen(true); setDrawerTab("lyrics"); }
    else if (k === "e") setView("eq");
    else if (k === "c" || k === "f") toggleCinema();
    else if (k === "p") setPureBypass(!state.pureBypass);
  });

  /* --------------------------------------------------------------------------
   * 19. Controls, 3D Sleeve Hover Tilt & Event Wiring
   * ------------------------------------------------------------------------ */
  const stageCoverWrap = document.getElementById("stage-cover-wrap");
  if (stageCoverWrap) {
    stageCoverWrap.addEventListener("mousemove", (e) => {
      if (isReducedMotion()) return;
      const rect = stageCoverWrap.getBoundingClientRect();
      const nx = (e.clientX - rect.left) / rect.width;
      const ny = (e.clientY - rect.top) / rect.height;
      const tiltY = (nx - 0.5) * 12;
      const tiltX = (0.5 - ny) * 12;
      stageCoverWrap.classList.add("is-tilting");
      stageCoverWrap.style.setProperty("--tilt-x", `${tiltX.toFixed(2)}deg`);
      stageCoverWrap.style.setProperty("--tilt-y", `${tiltY.toFixed(2)}deg`);
      stageCoverWrap.style.setProperty("--glare-x", `${(nx * 100).toFixed(1)}%`);
      stageCoverWrap.style.setProperty("--glare-y", `${(ny * 100).toFixed(1)}%`);
    });
    stageCoverWrap.addEventListener("mouseleave", () => {
      stageCoverWrap.classList.remove("is-tilting");
      stageCoverWrap.style.setProperty("--tilt-x", "0deg");
      stageCoverWrap.style.setProperty("--tilt-y", "0deg");
    });
  }

  function syncShuffleUI() {
    const btn = document.getElementById("dock-shuffle");
    if (btn) btn.setAttribute("aria-pressed", String(state.shuffle));
  }

  function toggleShuffle() {
    if (state.connect.active) { sendConnectCommand("/api/command", { command: "toggle_shuffle" }); return; }
    state.shuffle = !state.shuffle;
    syncShuffleUI();
  }

  function syncRepeatUI() {
    const btn = document.getElementById("dock-repeat");
    if (btn) {
      btn.classList.toggle("is-active", state.repeat !== "off");
      btn.setAttribute("aria-label", `Repeat ${state.repeat}`);
      btn.title = `Repeat: ${state.repeat} (R)`;
    }
  }

  function cycleRepeat() {
    if (state.connect.active) { sendConnectCommand("/api/command", { command: "cycle_repeat" }); return; }
    const order = ["off", "all", "one"];
    state.repeat = order[(order.indexOf(state.repeat) + 1) % order.length];
    syncRepeatUI();
  }

  function syncLibraryTabs() {
    document.querySelectorAll("[data-lib-filter]").forEach((btn) => {
      const active = btn.dataset.libFilter === state.libFilter;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-selected", String(active));
    });
  }

  function setVisualizerMode(mode) {
    state.visMode = mode;
    const visEl = document.getElementById("studio-visualizer");
    if (visEl) visEl.classList.toggle("is-active", mode !== "off");
    document.querySelectorAll("[data-vis-mode]").forEach((b) => {
      const active = b.dataset.visMode === mode;
      b.classList.toggle("is-active", active);
      b.setAttribute("aria-checked", String(active));
    });
  }

  function bindClick(id, fn) {
    const el = document.getElementById(id);
    if (el) el.addEventListener("click", fn);
  }

  bindClick("btn-cmd-open", openCmdPalette);
  bindClick("btn-mobile-cmd", openCmdPalette);
  bindClick("btn-cinema", () => toggleCinema(true));
  bindClick("btn-stage-cinema", () => toggleCinema(true));
  bindClick("dock-btn-cinema", () => toggleCinema(true));
  bindClick("btn-cinema-close", () => toggleCinema(false));
  bindClick("cinema-signal-btn", () => { toggleCinema(false); openSignalPathModal(); });
  bindClick("cinema-poster-btn", () => { toggleCinema(false); openPosterModal(); });
  bindClick("cinema-play", togglePlay);
  bindClick("cinema-prev", playPrev);
  bindClick("cinema-next", () => playNext(false));

  bindClick("btn-signal-pill", openSignalPathModal);
  bindClick("dock-btn-signal", openSignalPathModal);
  bindClick("side-btn-signal", openSignalPathModal);
  bindClick("btn-eq-exit-pure", () => setPureBypass(false));

  bindClick("dock-btn-eq", () => setView(state.view === "eq" ? "stage" : "eq"));
  bindClick("dock-btn-poster", openPosterModal);
  bindClick("side-btn-poster", openPosterModal);
  bindClick("btn-stage-poster", openPosterModal);
  bindClick("btn-lyrics-poster", openPosterModal);

  bindClick("dock-btn-dna", openTasteDnaModal);
  bindClick("side-btn-dna", openTasteDnaModal);
  bindClick("btn-stage-dna", openTasteDnaModal);

  bindClick("dock-track-btn", () => setView("stage"));
  bindClick("btn-inline-lyric", () => {
    setDrawerOpen(true);
    setDrawerTab("lyrics");
  });

  bindClick("dock-play", togglePlay);
  bindClick("dock-prev", playPrev);
  bindClick("dock-next", () => playNext(false));
  bindClick("dock-shuffle", toggleShuffle);
  bindClick("dock-repeat", cycleRepeat);

  bindClick("btn-automix-pill", () => {
    state.automixSec = state.automixSec > 0 ? 0 : 6;
    savePersistedState();
    syncAutomixUI();
    updateSignalIndicators();
  });

  const selectAutomix = document.getElementById("select-automix");
  if (selectAutomix) {
    selectAutomix.addEventListener("change", () => {
      state.automixSec = Number(selectAutomix.value) || 0;
      savePersistedState();
      syncAutomixUI();
      updateSignalIndicators();
    });
  }

  const pureToggleEl = document.getElementById("toggle-pure-bypass");
  if (pureToggleEl) {
    pureToggleEl.addEventListener("change", () => setPureBypass(pureToggleEl.checked));
  }

  ["dock-scrubber", "cinema-scrubber"].forEach((id) => {
    const el = document.getElementById(id);
    if (!el) return;
    el.addEventListener("input", (e) => {
      const track = currentTrack();
      seekTo((Number(e.target.value) / 1000) * (track.durationSec || 1));
    });
  });

  const volInput = document.getElementById("dock-volume");
  const volTrack = document.getElementById("dock-vol-track");
  function syncVolumeUI() {
    const effective = state.muted ? 0 : state.volume;
    if (volInput) volInput.value = String(Math.round(effective * 100));
    if (volTrack) volTrack.style.setProperty("--progress", effective.toFixed(3));
  }
  if (volInput) {
    syncVolumeUI();
    volInput.addEventListener("input", () => {
      state.volume = Number(volInput.value) / 100;
      state.muted = state.volume <= 0.001;
      syncVolumeUI();
      applyDspSettings();
      savePersistedState();
    });
  }

  bindClick("dock-mute", () => {
    if (!state.muted) {
      state.preMuteVolume = Math.max(0.15, state.volume);
      state.muted = true;
    } else {
      state.muted = false;
      state.volume = state.preMuteVolume || 0.8;
    }
    syncVolumeUI();
    applyDspSettings();
  });

  bindClick("btn-stage-like", () => toggleLike(currentTrack().id));
  bindClick("btn-stage-add-pl", () => {
    addTrackToActivePlaylist(currentTrack().id);
    closeAllPopovers();
  });

  const speedSel = document.getElementById("select-speed");
  if (speedSel) {
    speedSel.addEventListener("change", (e) => {
      state.speed = Number(e.target.value) || 1.0;
      audioDecks.forEach((el) => { if (el) el.playbackRate = state.speed; });
      applyDspSettings();
    });
  }

  document.querySelectorAll("[data-vis-mode]").forEach((btn) => {
    btn.addEventListener("click", () => setVisualizerMode(btn.dataset.visMode));
  });

  document.querySelectorAll("[data-lib-filter]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.libFilter = btn.dataset.libFilter;
      syncLibraryTabs();
      renderTrackLists();
      renderPlaylistsSidebar();
    });
  });

  const libSearch = document.getElementById("library-search");
  if (libSearch) {
    libSearch.addEventListener("input", (e) => {
      state.libQuery = e.target.value;
      renderTrackLists(true);
    });
  }

  bindClick("btn-new-playlist", createPlaylistFlow);
  bindClick("btn-create-playlist-inline", createPlaylistFlow);

  const eqEnabledEl = document.getElementById("eq-enabled");
  if (eqEnabledEl) {
    eqEnabledEl.addEventListener("change", (e) => {
      state.eqEnabled = e.target.checked;
      applyDspSettings();
      savePersistedState();
    });
  }

  const dspSpatialEl = document.getElementById("dsp-spatial");
  if (dspSpatialEl) {
    dspSpatialEl.addEventListener("change", (e) => {
      state.spatialEnabled = e.target.checked;
      applyDspSettings();
      savePersistedState();
    });
  }

  const dspWarmthEl = document.getElementById("dsp-warmth");
  if (dspWarmthEl) {
    dspWarmthEl.addEventListener("change", (e) => {
      state.warmthEnabled = e.target.checked;
      applyDspSettings();
      savePersistedState();
    });
  }

  const eqLimiterEl = document.getElementById("eq-limiter");
  if (eqLimiterEl) {
    eqLimiterEl.addEventListener("change", (e) => {
      state.eqLimiter = e.target.checked;
      applyDspSettings();
      savePersistedState();
    });
  }

  const eqPreampEl = document.getElementById("eq-preamp-slider");
  if (eqPreampEl) {
    eqPreampEl.addEventListener("input", (e) => {
      state.eqPreamp = Number(e.target.value);
      state.eqPresetId = "custom";
      syncEqUI();
      applyDspSettings();
      savePersistedState();
    });
  }

  bindClick("eq-reset", () => applyEqPreset(EQ_PRESETS[0]));
  bindClick("btn-open-full-eq", () => setView("eq"));

  const lyricsTranslitEl = document.getElementById("lyrics-translit");
  if (lyricsTranslitEl) {
    lyricsTranslitEl.addEventListener("change", (e) => {
      state.showTranslit = e.target.checked;
      renderLyricsUI();
    });
  }

  function setLyricsOffset(ms) {
    state.lyricsOffsetMs = Math.max(-5000, Math.min(5000, ms));
    const el = document.getElementById("offset-reset");
    if (el) el.textContent = `${state.lyricsOffsetMs >= 0 ? "+" : ""}${(state.lyricsOffsetMs / 1000).toFixed(1)}s`;
    savePersistedState();
    highlightActiveLyrics();
  }

  bindClick("offset-minus", () => setLyricsOffset(state.lyricsOffsetMs - 500));
  bindClick("offset-reset", () => setLyricsOffset(0));
  bindClick("offset-plus", () => setLyricsOffset(state.lyricsOffsetMs + 500));

  bindClick("btn-queue-shuffle", () => {
    const head = state.queue.slice(0, state.currentIdx + 1);
    const tail = state.queue.slice(state.currentIdx + 1);
    for (let i = tail.length - 1; i > 0; i -= 1) {
      const j = Math.floor(Math.random() * (i + 1));
      [tail[i], tail[j]] = [tail[j], tail[i]];
    }
    state.queue = head.concat(tail);
    renderQueueUI();
  });

  const toggleAmoledEl = document.getElementById("toggle-amoled");
  if (toggleAmoledEl) {
    toggleAmoledEl.addEventListener("change", (e) => {
      state.amoled = e.target.checked;
      savePersistedState();
      applyTheme();
    });
  }

  document.querySelectorAll("[data-set-lang]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.lang = btn.dataset.setLang;
      savePersistedState();
      applyTheme();
    });
  });

  /* --------------------------------------------------------------------------
   * 20. Tactile Cover Art Renderer + Optional Background Ambient Visualizer
   * ------------------------------------------------------------------------ */
  const visCanvas = document.getElementById("studio-visualizer");
  const visCtx = visCanvas ? visCanvas.getContext("2d") : null;
  const coverCanvas = document.getElementById("stage-cover-canvas");
  const coverCtx = coverCanvas ? coverCanvas.getContext("2d") : null;
  const cinemaCoverCanvas = document.getElementById("cinema-cover-canvas");
  const cinemaCoverCtx = cinemaCoverCanvas ? cinemaCoverCanvas.getContext("2d") : null;

  function drawCoverIntoCanvas(canvas, ctx, track, energy) {
    if (!ctx || !canvas || track.coverUrl) return;
    const s = canvas.width;
    const [c1, c2, c3] = track.palette || ["#FA2D48", "#FFD166", "#4A122C"];

    const base = ctx.createLinearGradient(0, 0, s, s);
    base.addColorStop(0, c1);
    base.addColorStop(0.58, c3);
    base.addColorStop(1, "#0B0A12");
    ctx.fillStyle = base;
    ctx.fillRect(0, 0, s, s);

    const orbA = ctx.createRadialGradient(s * 0.28, s * 0.26, s * 0.04, s * 0.3, s * 0.28, s * 0.66);
    orbA.addColorStop(0, c2);
    orbA.addColorStop(0.45, c1);
    orbA.addColorStop(1, "rgba(0,0,0,0)");
    ctx.globalAlpha = 0.72;
    ctx.fillStyle = orbA;
    ctx.fillRect(0, 0, s, s);

    const orbB = ctx.createRadialGradient(s * 0.78, s * 0.76, s * 0.03, s * 0.76, s * 0.74, s * 0.54);
    orbB.addColorStop(0, c2);
    orbB.addColorStop(1, "rgba(0,0,0,0)");
    ctx.globalAlpha = 0.32 + energy * 0.16;
    ctx.fillStyle = orbB;
    ctx.fillRect(0, 0, s, s);
    ctx.globalAlpha = 1;

    ctx.save();
    ctx.translate(s / 2, s / 2);
    ctx.rotate((-22 * Math.PI) / 180);
    ctx.strokeStyle = "rgba(255, 255, 255, 0.44)";
    ctx.lineWidth = s * 0.0055;
    ctx.beginPath();
    ctx.ellipse(0, 0, s * 0.38, s * 0.12, 0, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();

    ctx.save();
    ctx.translate(s / 2, s / 2);
    const sc = (s / 160) * (1 + energy * 0.05);
    ctx.scale(sc, sc);
    ctx.translate(-54, -54);
    ctx.fillStyle = "rgba(255, 255, 255, 0.94)";
    ctx.beginPath();
    ctx.moveTo(54, 22);
    ctx.quadraticCurveTo(55, 38.74, 64.72, 46.76);
    ctx.quadraticCurveTo(51.65, 53.33, 37.67, 57.69);
    ctx.quadraticCurveTo(31.13, 54.54, 22, 54);
    ctx.quadraticCurveTo(52.2, 52.2, 54, 22);
    ctx.fill();

    ctx.fillStyle = "rgba(255, 255, 255, 0.68)";
    ctx.beginPath();
    ctx.moveTo(70.33, 50.31);
    ctx.quadraticCurveTo(76.87, 53.46, 86, 54);
    ctx.quadraticCurveTo(55.8, 55.8, 54, 86);
    ctx.quadraticCurveTo(53, 69.26, 43.28, 61.24);
    ctx.quadraticCurveTo(57.25, 56.89, 70.33, 50.31);
    ctx.fill();
    ctx.restore();
  }

  function drawAmbientVisualizer(timeSec, energy) {
    if (!visCtx || !visCanvas || state.visMode === "off" || state.amoled) return;
    const w = visCanvas.width;
    const h = visCanvas.height;
    visCtx.clearRect(0, 0, w, h);
    const bins = dsp.freqData;

    if (state.visMode === "bars") {
      const count = 48;
      const gap = 10;
      const barW = (w - 160 - gap * (count - 1)) / count;
      for (let i = 0; i < count; i += 1) {
        let val = 0.08 + 0.04 * Math.sin(timeSec * 1.4 + i * 0.35);
        if (state.isPlaying && bins) val = Math.max(0.06, bins[i % bins.length] / 255);
        const bh = Math.max(12, val * (h * 0.42));
        const x = 80 + i * (barW + gap);
        const y = h - 48 - bh;
        visCtx.fillStyle = "rgba(255, 255, 255, 0.22)";
        visCtx.beginPath();
        visCtx.roundRect(x, y, barW, bh, barW * 0.5);
        visCtx.fill();
      }
      return;
    }

    const cx = w * 0.5;
    const cy = h * 0.48;
    visCtx.save();
    visCtx.translate(cx, cy);
    visCtx.rotate((-18 * Math.PI) / 180);

    const rx = Math.min(w * 0.36, 460) * (1 + energy * 0.06);
    const ry = rx * 0.28;
    visCtx.strokeStyle = "rgba(255, 255, 255, 0.22)";
    visCtx.lineWidth = 1.6;
    visCtx.beginPath();
    visCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2);
    visCtx.stroke();

    const spokes = 36;
    for (let i = 0; i < spokes; i += 1) {
      const a = (i / spokes) * Math.PI * 2 + (isReducedMotion() ? 0 : timeSec * 0.14);
      const amp = state.isPlaying && bins ? bins[i % bins.length] / 255 : 0.08;
      visCtx.strokeStyle = `rgba(255, 255, 255, ${(0.12 + amp * 0.35).toFixed(3)})`;
      visCtx.lineWidth = 1.8;
      visCtx.beginPath();
      visCtx.moveTo(Math.cos(a) * rx, Math.sin(a) * ry);
      visCtx.lineTo(Math.cos(a) * (rx + 12 + amp * 42), Math.sin(a) * (ry + 5 + amp * 20));
      visCtx.stroke();
    }
    visCtx.restore();
  }

  /* --------------------------------------------------------------------------
   * 21. Boot & Main 60fps Audio / WebGL2 Shader Clock Loop
   * ------------------------------------------------------------------------ */
  applyTheme();
  syncEqUI();
  syncAutomixUI();
  setLyricsOffset(state.lyricsOffsetMs);
  renderPlaylistsSidebar();
  setVisualizerMode("off");
  loadCurrentTrack(false, 19, true);

  const hashView = window.location.hash.replace("#", "");
  if (["stage", "library", "eq", "connect"].includes(hashView)) {
    setView(hashView);
  }

  function tick(nowMs) {
    const timeSec = nowMs * 0.001;
    const track = currentTrack();

    if (state.isPlaying && !state.connect.active) {
      const dt = dsp.lastTick ? Math.min(0.25, (nowMs - dsp.lastTick) / 1000) : 0;
      dsp.lastTick = nowMs;
      recordDnaListenTick(track, dt);

      if (track.source === "file") {
        const el = activeAudioEl();
        if (el) {
          state.positionSec = el.currentTime || 0;
          const rem = (track.durationSec || 0) - state.positionSec;
          if (
            state.automixSec > 0 &&
            !dsp.mix.active &&
            state.repeat !== "one" &&
            state.sleepMode !== "end" &&
            track.durationSec > state.automixSec + 3 &&
            rem <= state.automixSec &&
            rem > 0.4
          ) {
            const nextIdx = resolveNextIndex(true);
            if (nextIdx !== -1 && nextIdx !== state.currentIdx) {
              startEqualPowerCrossfade(nextIdx);
            }
          }
          updateTimeReadouts();
        }
      } else {
        state.positionSec += dt * state.speed;
        const rem = track.durationSec - state.positionSec;
        if (
          state.automixSec > 0 &&
          !dsp.mix.active &&
          state.repeat !== "one" &&
          state.sleepMode !== "end" &&
          rem <= state.automixSec &&
          rem > 0.3
        ) {
          const nextIdx = resolveNextIndex(true);
          if (nextIdx !== -1 && nextIdx !== state.currentIdx) {
            startEqualPowerCrossfade(nextIdx);
          }
        } else if (state.positionSec >= track.durationSec) {
          playNext(true);
        } else {
          const stepMs = (60 / (track.bpm * state.speed) / 2) * 1000;
          if (!dsp.lastStep || nowMs - dsp.lastStep >= stepMs) {
            dsp.lastStep = nowMs;
            triggerSynthNoteOnDeck(track, dsp.stepIdx, dsp.activeDeck);
            dsp.stepIdx += 1;
          }
          updateTimeReadouts();
        }
      }
    }

    tickAutomix(nowMs);
    tickSleepTimer();

    let energy = 0;
    if (state.isPlaying && dsp.analyser && dsp.freqData) {
      dsp.analyser.getByteFrequencyData(dsp.freqData);
      let total = 0;
      for (let i = 0; i < 24; i += 1) total += dsp.freqData[i];
      energy = total / (24 * 255);
    }

    if (Math.abs(energy - lastCssAudioEnergy) >= 0.002) {
      lastCssAudioEnergy = energy;
      document.documentElement.style.setProperty("--audio-energy", energy.toFixed(3));
    }
    if (shaderEngine) shaderEngine.render(nowMs, energy);

    drawAmbientVisualizer(timeSec, energy);
    drawCoverIntoCanvas(coverCanvas, coverCtx, track, energy);
    if (cinemaOverlay && !cinemaOverlay.hidden) {
      drawCoverIntoCanvas(cinemaCoverCanvas, cinemaCoverCtx, track, energy);
    }

    rafId = requestAnimationFrame(tick);
  }

  let lastCssAudioEnergy = -1;
  let rafId = requestAnimationFrame(tick);

  window.addEventListener("beforeunload", () => {
    if (rafId) cancelAnimationFrame(rafId);
    disconnectLan();
    if (shaderEngine && typeof shaderEngine.dispose === "function") {
      shaderEngine.dispose();
    }
    for (let i = 0; i < state.tracks.length; i += 1) {
      const tr = state.tracks[i];
      if (tr.objectUrl && tr.objectUrl.startsWith("blob:")) URL.revokeObjectURL(tr.objectUrl);
      if (tr.coverUrl && tr.coverUrl.startsWith("blob:")) URL.revokeObjectURL(tr.coverUrl);
    }
  });
})();
