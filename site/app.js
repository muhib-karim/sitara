/* Sitara v7.0.0 Flagship Homepage Controller: Listening Stage, 220px Console, Gallery, Script Lab & Benchmarks */
(() => {
  "use strict";
  const S = window.SitaraShared;
  if (!S) return;
  const { $, $$, el, setText, setHidden, bindEv, bindClicks, bindChange, renderSeg, fillSelect, buildEqBands, renderSignalList, drawLogEqCurve, formatTime, transliterateText, trackHasNonLatin, coverSrc, SHOWCASE_TRACKS, EQ_PRESETS, AUTOEQ_PROFILES, drawProceduralCover, applyTrackAtmosphere, buildLyricRows, stepLyricSlots, createEqFilters, createLimiter, triggerSynthStep, createRenderLoop } = S;

  const shotFallback = (path) => (e) => {
    const im = e.currentTarget;
    if (im && !im.dataset.fallbackTried) {
      im.dataset.fallbackTried = "1";
      im.src = `../docs/${path}`;
    }
  };

  const SHOTS = [
    { id: "phone", title: "Phone", kind: "Android · Compose", wide: "phone", dark: "screenshots/home_dark.png", light: "screenshots/home_light.png" },
    { id: "web-studio", title: "Web Studio", kind: "Browser PWA + WASM", wide: "wide", dark: "screenshots/web_studio_desktop.png", light: "screenshots/web_studio_light.png" },
    { id: "smart-tv", title: "Smart TV", kind: "10-Foot Living Room", wide: "wide", dark: "screenshots/tv_web_home_1080p.png", light: "screenshots/tv_web_light_1080p.png", href: "tv/" },
    { id: "iphone", title: "iPhone", kind: "iOS 17 · SwiftUI + Metal", wide: "phone", dark: "screenshots/ios_home_dark.png", light: "screenshots/ios_settings_light.png" },
    { id: "phone-lyrics", title: "Karaoke", kind: "Android · Lyrics", wide: "phone", dark: "screenshots/lyrics_dark.png", light: "screenshots/lyrics_light.png" },
    { id: "desktop", title: "Desktop", kind: "macOS · Windows · Linux", wide: "wide", dark: "screenshots/desktop_home_stage.png", light: "screenshots/desktop_home_stage.png" },
    { id: "tablet", title: "Tablet", kind: "Adaptive 2-Pane Rail", wide: "tablet", dark: "screenshots/tablet_home_dark.png", light: "screenshots/tablet_home_dark.png" },
    { id: "android-tv", title: "Android TV", kind: "Leanback D-Pad Focus", wide: "wide", dark: "screenshots/tv_home_dark.png", light: "screenshots/tv_cinema_dark.png", href: "tv/" },
    { id: "desktop-eq", title: "Console", kind: "Desktop · AutoEQ + DSP", wide: "wide", dark: "screenshots/desktop_equalizer.png", light: "screenshots/desktop_signal_path.png" },
  ];

  const PLATFORMS = {
    ios: {
      heading: "Native SwiftUI + Metal player built on Rust SitaraCoreFFI.",
      lead: "Zero-allocation 15 Hz CoreAudio tap, 10-band EQ, AutoEQ headphone targets, SponsorBlock markers, Backup v2, and adaptive iPhone & iPadOS split layout.",
      specs: [
        ["Native Core", "SitaraCore.xcframework (arm64 + simulator) via static C-ABI module SitaraCoreFFI"],
        ["Audio Engine", "AVAudioEngine + AVPlayer hybrid graph, Pure Direct bypass, Bauer crossfeed, A–B loop"],
        ["Distribution", "Unsigned Release .ipa + official AltStore / SideStore feed (site/altstore.json)"],
      ],
      actionLabel: "Open AltStore Feed",
      actionHref: "altstore.json",
      shot: "screenshots/ios_player_dark.png",
      caption: "Native iPhone 16 Pro Max Now Playing with Rust SitaraCoreFFI, SponsorBlock, and Signal Path",
    },
    android: {
      heading: "Material Liquid Glass built on Kotlin, Media3, and Rust JNI.",
      lead: "Native 10-band biquad EQ, AutoEQ headphone compensation, Pure Direct bypass, AGSL shaders, and local FLAC plus YouTube library parity.",
      specs: [
        ["Audio Engine", "Media3 ExoPlayer with Rust JNI StudioDspChain (10-band EQ, Sing, Crossfeed) and USB DAC routing"],
        ["Karaoke Core", "Six-script offline transliteration in Rust JNI with word-level sweep"],
        ["Library & Mix", "Camelot harmonic AutoMix, SponsorBlock skip, and four editorial poster styles"],
      ],
      actionLabel: "Download Android APK",
      actionHref: "https://github.com/muhib-karim/sitara/releases/latest",
      shot: "screenshots/player_dark.png",
      caption: "Android player with AGSL artwork atmosphere and synchronized word sweep",
    },
    tablet: {
      heading: "Adaptive split-rail ergonomics for tablets and Android Auto.",
      lead: "Responsive multi-column panes keep album sleeves, queue order, and glanceable car or dash transport within a single tap.",
      specs: [
        ["Adaptive Panes", "Side navigation rail pairs persistent queue and lyrics without modal clutter"],
        ["Android Auto", "Template-compliant voice browse, instant queue jump, and Pure mode badge"],
        ["Foldables", "Posture-aware hinge split separating cover controls from live lyric timing"],
      ],
      actionLabel: "Open Web Studio",
      actionHref: "studio/",
      shot: "screenshots/tablet_home_dark.png",
      caption: "Adaptive tablet stage balancing cover controls, album sleeves, and queue state",
    },
    desktop: {
      heading: "Skiko Metal, Vulkan, and DirectX workstation for macOS, Windows, and Linux.",
      lead: "Compose Multiplatform desktop client with mpv JSON-IPC audio, 10-band equalizer, AutoEQ, SponsorBlock, and Discord Rich Presence.",
      specs: [
        ["Audio Backend", "mpv Unix socket and Windows named pipe telemetry with lavfi DSP chains"],
        ["Shader Stage", "Real-time SkSL multi-chromatic ambient field scaled by live FFT energy"],
        ["Poster Export", "Pure-Skia 1080x1350 and 1080x1920 editorial cards with custom typography"],
      ],
      actionLabel: "Get Desktop Builds",
      actionHref: "https://github.com/muhib-karim/sitara/releases/latest",
      shot: "screenshots/desktop_home_stage.png",
      caption: "Desktop multi-pane workspace with optical containment and live signal path",
    },
    tv: {
      heading: "10-foot living-room stage driven by D-Pad, remote, and Gamepad.",
      lead: "Designed for 1920x1080 and 4K displays with 5% overscan-safe margins, dynamic hero crossfades, and Sitara Connect phone control.",
      specs: [
        ["Focus Engine", "Spatial D-Pad arrow navigation, MediaKeys, Backspace backstack, and HTML5 Gamepad"],
        ["Cinema Lyrics", "44px kinetic word-sweep lyrics engineered for sofa-distance readability"],
        ["Phone Remote", "LAN PIN pairing and BroadcastChannel sync let a phone steer TV playback"],
      ],
      actionLabel: "Launch Smart TV Mode",
      actionHref: "tv/",
      shot: "screenshots/tv_web_home_1080p.png",
      caption: "Sitara TV 10-foot experience built for remotes, televisions, and living rooms",
    },
    web: {
      heading: "Zero-install Web Studio PWA powered by WebGL2 and Rust WASM.",
      lead: "Play local FLAC, Opus, MP3, or WAV files in desktop, mobile, and iOS/iPadOS Safari browsers with Signal Path verification, AutoEQ, LAN Jam, and Poster Studio.",
      specs: [
        ["WASM Core", "Pre-warmed Rust trigram index searches 100k tracks in microseconds"],
        ["WebAudio Graph", "10-band peaking filters, Bauer crossfeed, Mid-Side vocal cut, and Pure bypass"],
        ["Offline Ready", "Service worker caches fonts, cover sleeves, shaders, and WASM locally"],
      ],
      actionLabel: "Open Web Studio",
      actionHref: "studio/",
      shot: "screenshots/web_studio_desktop.png",
      caption: "Web Studio PWA with edge-to-edge transport dock and live WebAudio DSP",
    },
    rust: {
      heading: "Zero-copy Rust sitara-core shared across Android JNI and WebAssembly.",
      lead: "One memory-safe engine driving fuzzy search, LRC and TTML parsing, OKLCH palette clustering, and streaming FFT telemetry.",
      specs: [
        ["Search Speed", "3-gram inverted posting lists with ASCII fold and bitmask pre-filtering"],
        ["Color Science", "Perceptual OKLCH clustering extracts WCAG-checked foreground and mesh tones"],
        ["Single Source", "Compiles identically to ARM64 JNI (.so), desktop libs, and SIMD128 WASM"],
      ],
      actionLabel: "Inspect in Web Studio",
      actionHref: "studio/",
      shot: "screenshots/desktop_taste_dna.png",
      caption: "Rust OKLCH and FFT telemetry powering Taste DNA and ambient shaders",
    },
  };

  const CRAFT = [
    ["Pure Direct Bypass", "A single toggle removes EQ, AutoEQ, crossfeed, and dynamics processing for uncolored reference monitoring."],
    ["Offline Six-Script Karaoke", "Read Bangla, Hindi, Urdu RTL, Japanese, Korean, and Cyrillic phonetics without network calls."],
    ["SponsorBlock Markers", "Subtle timeline ticks mark non-music intros, outros, and intermissions with optional auto-skip."],
    ["Editorial Poster Export", "Render crisp 4:5 and 9:16 high-DPI lyric cards directly from Skia or Canvas 2D."],
    ["Photographic Sleeve Fidelity", "Real album covers anchor OKLCH atmosphere extraction without synthetic glow mud in light mode."],
    ["Honest Audio Telemetry", "Displays exact container, sample rate, DSP route, and limiter headroom without upscaling myths."],
  ];

  const BENCHMARKS = [
    ["10k Fuzzy Library Search", "7,203.6×", "42,428.43 µs pure JS -> 5.89 µs Rust CSR WASM (Colab Xeon)"],
    ["100k Index 3-Gram Search", "3,030.6×", "19,526.85 µs linear -> 6.44 µs Rust CSR WASM (PARITY_OK)"],
    ["48×48 OKLCH Palette Pass", "36.81 µs", "34.9× faster than JS (1,283.83 µs) · 3.3× faster than v6 WASM"],
    ["TTML 200-Line Parser", "682.58 µs", "Zero-copy byte scan (1.81× faster than v6 WASM 1,232.89 µs)"],
    ["32×256 FFT + LUFS + Beat", "659.88 µs", "1.98× faster than pure-JS analyzer (1,309.25 µs)"],
    ["Ponytail Audited Code", "−37.5%", "30,379 -> 18,987 LOC across Swift (−48.8%), Kotlin (−31.6%), Rust (−29.5%), JS (−36.7%)"],
  ];

  const COMPARE_ROWS = [
    ["Platforms", "iOS & iPadOS (.ipa + AltStore), Android, Tablet & Auto, Android TV, Desktop (macOS/Win/Linux + TV), Web PWA, Smart TV Web", "Android, Android TV", "Android, iOS (.ipa), Desktop", "Android, iOS (.ipa), Desktop", "Android, iOS (.ipa), Desktop", "Android", "All major", "All major", "All major"],
    ["10-Band EQ + AutoEQ", "Yes (Rust JNI / lavfi / WebAudio + AutoEQ)", "10-band EQ", "System EQ", "Custom EQ", "10-band EQ + AutoEQ", "System EQ", "5/6-band preset", "No built-in EQ", "System preset"],
    ["Pure Direct Bypass", "Yes (live Signal Path audit)", "No", "No", "No", "No", "No", "No", "Bit-perfect USB", "No"],
    ["6-Script Offline Karaoke", "Yes (Rust WASM + word sweep)", "No", "Synced LRC", "Synced LRC", "Synced LRC", "Synced LRC", "Line lyrics", "Line lyrics", "Syllable online"],
    ["Smart TV 10-Foot Mode", "Yes (Android TV + Desktop TV + Smart TV Web)", "Yes (BitChordTV)", "No", "No", "No", "No", "TV app", "TV app", "Apple TV app"],
    ["Editorial Poster Export", "4 high-DPI styles (Skia / Canvas)", "No", "Basic card", "No", "Basic share", "Basic share", "Basic share", "Basic share", "No"],
    ["Audio Source Truth", "Local FLAC/ALAC + standard AAC/Opus YT", "Local lossless", "YT standard", "Local + YT", "YT standard", "YT standard", "Lossy Vorbis/AAC", "FLAC/HiRes paid", "ALAC/Lossless paid"],
    ["License & Telemetry", "GPL-3.0 open source, zero trackers", "GPL-3.0", "GPL-3.0", "GPL-3.0", "GPL-3.0", "GPL-3.0", "Closed + tracking", "Closed", "Closed"],
  ];

  /* 6 Non-Latin Scripts for Live Transliteration Lab */
  const DEMO_SCRIPTS = [
    { label: "বাংলা", track: SHOWCASE_TRACKS[1] },
    {
      label: "हिन्दी",
      track: {
        id: "demo-hi",
        lang: "hi",
        rtl: false,
        scriptLabel: "हिन्दी · Offline Devanagari",
        lyricsSource: "Rust WASM Transliterator",
        durationSec: 120,
        lyrics: [
          { t: 0, text: "रात के साए में जागती है कोई सदा" },
          { t: 14, text: "धीमे सुरों में बहे हवा का किनारा" },
          { t: 28, text: "हर धुन सुनाए नई रोशनी की कहानी" },
          { t: 42, text: "सन्नाटे में गूँजे बाँसुरी की रवानी" },
        ],
      },
    },
    { label: "اردو", track: SHOWCASE_TRACKS[2] },
    { label: "日本語", track: SHOWCASE_TRACKS[3] },
    { label: "한국어", track: SHOWCASE_TRACKS[4] },
    { label: "Кириллица", track: SHOWCASE_TRACKS[5] },
  ];

  const state = {
    trackIdx: 0,
    isPlaying: false,
    position: 13.5,
    romanize: true,
    eqPreset: "flat",
    autoEqId: "off",
    eqBands: new Array(10).fill(0),
    pureMode: false,
    shotTheme: "dark",
    demoScriptIdx: 0,
    demoRomanize: true,
    demoSweep: true,
    demoPos: 15.2,
    activePlatform: "android",
    synthStepIdx: 0,
    lastRaf: performance.now(),
    lastStepAt: 0,
    audioCtx: null,
    masterGain: null,
    eqFilters: [],
    limiter: null,
    analyser: null,
    fftBins: null,
  };

  const wbSlot = { host: $("stage-lyrics-list"), rows: [], lastActive: -1 };
  const demoSlot = { host: $("karaoke-lines"), rows: [], lastActive: -1 };
  const shaderEngine = window.SitaraShader?.AmbientShaderEngine ? new window.SitaraShader.AmbientShaderEngine($("hero-shader-canvas")) : null;
  const coverCtx = $("hero-canvas")?.getContext("2d");

  const curTrack = () => SHOWCASE_TRACKS[state.trackIdx];
  const curAutoEq = () => AUTOEQ_PROFILES.find((p) => p.id === state.autoEqId) || AUTOEQ_PROFILES[0];

  function effectiveBands() {
    if (state.pureMode) return new Array(10).fill(0);
    const ae = curAutoEq().bands;
    return state.eqBands.map((v, i) => Math.max(-12, Math.min(12, v + (ae[i] || 0))));
  }

  function syncEqInputs() {
    state.eqBands.forEach((v, i) => {
      const text = v > 0 ? `+${v}` : String(v);
      [["hero-eq", "hero-db"], ["con-eq", "con-db"]].forEach(([inPrefix, dbPrefix]) => {
        const inp = $(`${inPrefix}-${i}`);
        if (inp) inp.value = String(v);
        setText(`${dbPrefix}-${i}`, text);
      });
    });
    ["stage-eq-preset", "console-preset"].forEach((id) => {
      const s = $(id);
      if (s && s.value !== state.eqPreset) s.value = state.eqPreset;
    });
    ["stage-autoeq", "console-autoeq"].forEach((id) => {
      const s = $(id);
      if (s && s.value !== state.autoEqId) s.value = state.autoEqId;
    });
    if ($("hero-pure-toggle")) $("hero-pure-toggle").checked = state.pureMode;
    if ($("console-pure-toggle")) $("console-pure-toggle").checked = state.pureMode;
  }

  function applyEqAudio() {
    const eff = effectiveBands();
    if (state.eqFilters.length && state.audioCtx) {
      state.eqFilters.forEach((f, i) => f.gain.setTargetAtTime(eff[i] || 0, state.audioCtx.currentTime, 0.025));
    }
    drawAllEqCurves();
    const maxAbs = Math.max(...eff.map(Math.abs));
    const presetLabel = EQ_PRESETS.find((p) => p.id === state.eqPreset)?.en || "Custom";
    const aeLabel = state.autoEqId === "off" ? "" : ` + ${curAutoEq().label.split(" ")[0]}`;
    const readout = state.pureMode ? "Pure Direct · 0.0 dB" : `${presetLabel}${aeLabel} · ±${maxAbs.toFixed(1)} dB`;
    setText("stage-eq-readout", readout);
    setText("console-eq-readout", readout);
  }

  function drawAllEqCurves() {
    const eff = effectiveBands();
    drawLogEqCurve($("stage-eq-curve"), eff, state.pureMode);
    drawLogEqCurve($("console-eq-curve"), eff, state.pureMode);
  }

  function renderSignalPanel() {
    const pure = state.pureMode;
    const tr = curTrack();
    $("hero-signal-pill")?.classList.toggle("is-pure", pure);
    const ae = curAutoEq();
    setText("hero-signal-pill-text", pure ? "PURE DIRECT · 48 kHz" : `48 kHz · 32-BIT · ${ae.id === "off" ? "DSP" : ae.label.split(" ")[0].toUpperCase()}`);
    setText("hero-signal-verdict", pure ? "Pure Direct path active" : "Sitara DSP + AutoEQ active");
    const backend = window.SitaraCore?.getBackend?.() || "js";
    renderSignalList("hero-signal-chain", [
      ["01 Source Container", `${tr.formatLabel} · ${tr.codecDetail}`, "Active", "active"],
      ["02 AutoEQ Target", ae.id === "off" ? "No headphone profile applied" : ae.label, pure ? "Bypassed" : ae.id === "off" ? "Off" : "Compensated", pure || ae.id === "off" ? "bypassed" : "active"],
      ["03 10-Band Biquad EQ", `${EQ_PRESETS.find((p) => p.id === state.eqPreset)?.en || "Custom"} curve · Zero-ringing`, pure ? "Bypassed" : "48 kHz Float", pure ? "bypassed" : "active"],
      ["04 SitaraCore Bridge", `OKLCH palette + LRC index · ${backend}`, pure ? "Bit-Direct" : "Active", pure ? "pure" : "active"],
    ]);
  }

  function ensureAudio() {
    if (state.audioCtx) {
      if (state.audioCtx.state === "suspended") state.audioCtx.resume().catch(() => {});
      return;
    }
    const Ctx = window.AudioContext || window.webkitAudioContext;
    if (!Ctx) return;
    const ctx = new Ctx();
    const gain = ctx.createGain();
    gain.gain.value = 0.52;
    const filters = createEqFilters(ctx);
    const limiter = createLimiter(ctx);
    const analyser = ctx.createAnalyser();
    analyser.fftSize = 64;
    let node = gain;
    for (const f of filters) { node.connect(f); node = f; }
    node.connect(limiter);
    limiter.connect(analyser);
    analyser.connect(ctx.destination);
    state.audioCtx = ctx;
    state.masterGain = gain;
    state.eqFilters = filters;
    state.limiter = limiter;
    state.analyser = analyser;
    state.fftBins = new Uint8Array(analyser.frequencyBinCount);
    applyEqAudio();
  }

  function loadTrack(idx, startPos = 0) {
    state.trackIdx = ((idx % 6) + 6) % 6;
    const tr = curTrack();
    state.position = Math.min(startPos, Math.max(0, tr.durationSec - 1));
    $$(".track-tab").forEach((b) => b.classList.toggle("is-active", Number(b.dataset.trackIdx) === state.trackIdx));
    setText("stage-title", tr.title);
    setText("stage-artist", `${tr.artist} · ${tr.album}`);
    setText("stage-lyrics-track", tr.scriptLabel);

    const hasNonLatin = trackHasNonLatin(tr);
    setHidden("stage-romanize-wrap", !hasNonLatin);
    const romInput = $("stage-romanize");
    if (romInput) romInput.checked = hasNonLatin ? state.romanize : false;

    const img = $("stage-cover-img");
    if (img) {
      img.hidden = false;
      setHidden("hero-canvas", true);
      img.src = coverSrc(tr);
      img.alt = `${tr.title} cover art`;
      img.onerror = () => {
        img.hidden = true;
        setHidden("hero-canvas", false);
        drawCover(0.14);
      };
    }

    const scrub = $("stage-scrubber");
    if (scrub) { scrub.max = String(tr.durationSec); scrub.value = String(state.position); }
    const sbLayer = $("stage-sb-layer");
    if (sbLayer) {
      sbLayer.replaceChildren(...(tr.sponsorSegments || []).map((seg) => el("div", {
        class: "scrubber-sb-band",
        dataset: { cat: seg.category || "sponsor" },
        style: { left: `${(seg.start / tr.durationSec) * 100}%`, width: `${Math.max(1.5, ((seg.end - seg.start) / tr.durationSec) * 100)}%` },
      })));
    }
    applyTrackAtmosphere(tr, shaderEngine);
    buildLyricRows(wbSlot, tr, "lyric-row", hasNonLatin && state.romanize, transliterateText, (line) => {
      state.position = line.t;
      syncPlaybackUi(true);
    });
    renderSignalPanel();
    syncPlaybackUi(true);
  }

  function drawCover(energy = 0.12) {
    if (!coverCtx || $("hero-canvas")?.hidden) return;
    const tr = curTrack();
    drawProceduralCover(coverCtx, 0, 0, 224, tr.palette, energy, performance.now() * 0.00035, tr.coverStyle);
  }

  function syncPlaybackUi(immediate = false) {
    const tr = curTrack();
    const frac = tr.durationSec ? Math.max(0, Math.min(1, state.position / tr.durationSec)) : 0;
    $("stage-scrubber-track")?.style.setProperty("--progress", frac.toFixed(4));
    const scrub = $("stage-scrubber");
    if (scrub) scrub.value = String(state.position);
    setText("stage-elapsed", formatTime(state.position));
    setText("stage-remaining", formatTime(tr.durationSec));
    $("btn-play")?.classList.toggle("is-playing", state.isPlaying);
    stepLyricSlots([wbSlot], tr, state.position, immediate, 0.36, 1, 0.06);
  }

  function renderShots() {
    const rail = $("shots-rail");
    if (!rail) return;
    rail.replaceChildren(...SHOTS.map((sh) => {
      const sizeCls = sh.wide === "phone" ? "shot-card--phone" : sh.wide === "tablet" ? "shot-card--tablet" : "shot-card--wide";
      const src = state.shotTheme === "light" ? sh.light : sh.dark;
      const media = el("img", { src, alt: `${sh.title} screen preview`, decoding: "async", onError: shotFallback(src) });
      const wrap = el("article", { class: `shot-card ${sizeCls}` },
        el("div", { class: "shot-card__media" }, media),
        el("div", { class: "shot-card__meta" },
          el("span", { class: "shot-card__title", text: sh.title }),
          el("span", { class: "shot-card__kind", text: sh.kind }),
        ),
      );
      if (sh.href) {
        return el("a", { href: sh.href, class: "shot-card-link" }, wrap);
      }
      return wrap;
    }));
  }

  function loadDemoScript(idx) {
    state.demoScriptIdx = idx;
    const item = DEMO_SCRIPTS[idx] || DEMO_SCRIPTS[0];
    const tr = item.track;
    const l1 = tr.lyrics[1]?.t, l2 = tr.lyrics[2]?.t;
    state.demoPos = l1 != null ? (l2 != null ? l1 + (l2 - l1) * 0.55 : l1 + 2.5) : 2;
    renderSeg("script-selector", DEMO_SCRIPTS.map((d, i) => [String(i), d.label]), "demo-lang", String(idx), "radio", (v) => loadDemoScript(Number(v)));
    buildLyricRows(demoSlot, tr, "d-lyric", state.demoRomanize, transliterateText, (line) => {
      state.demoPos = line.t + 0.4;
      stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0);
    });
    const backend = window.SitaraCore?.getBackend?.() || "js";
    setText("karaoke-meta", `${tr.scriptLabel} · ${tr.lyricsSource} · Transliterator: ${backend}`);
    stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0, 0.12);
  }

  function renderPlatform(key) {
    state.activePlatform = key;
    const p = PLATFORMS[key] || PLATFORMS.android;
    $$("#platform-tabs .segmented__item").forEach((b) => {
      const on = b.dataset.platform === key;
      b.classList.toggle("is-active", on);
      b.setAttribute("aria-selected", String(on));
    });
    setText("platform-heading", p.heading);
    setText("platform-lead", p.lead);
    $("platform-specs")?.replaceChildren(...p.specs.map(([label, val]) => el("div", { class: "spec-row" },
      el("dt", { text: label }),
      el("dd", { text: val }),
    )));
    const act = $("platform-action");
    if (act) {
      act.textContent = p.actionLabel;
      act.href = p.actionHref;
      if (p.actionHref.startsWith("http")) { act.target = "_blank"; act.rel = "noopener"; }
      else { act.removeAttribute("target"); act.removeAttribute("rel"); }
    }
    const vis = $("platform-visual");
    if (vis) {
      const media = el("img", { src: p.shot, alt: p.caption, decoding: "async", onError: shotFallback(p.shot) });
      vis.replaceChildren(media, el("p", { class: "platform-visual__caption", text: p.caption }));
    }
  }

  function setWbTab(tab) {
    $$("#tab-playing, #tab-eq, #tab-signal").forEach((b) => {
      const on = b.dataset.tab === tab;
      b.classList.toggle("is-active", on);
      b.setAttribute("aria-selected", String(on));
    });
    setHidden("panel-playing", tab !== "playing");
    setHidden("panel-eq", tab !== "eq");
    setHidden("panel-signal", tab !== "signal");
    if (tab === "eq") drawAllEqCurves();
  }

  function applyPresetChoice(id) {
    state.eqPreset = id;
    const preset = EQ_PRESETS.find((p) => p.id === id);
    if (preset) state.eqBands = [...preset.bands];
    syncEqInputs();
    applyEqAudio();
  }

  function stepShowcase(dt, now, allowVisuals) {
    let energy = 0.14;
    if (state.isPlaying) {
      const tr = curTrack();
      state.position += dt;
      if (state.position >= tr.durationSec) { loadTrack(state.trackIdx + 1, 0); }
      const stepSec = 60 / ((tr.bpm || 112) * 2);
      if (now - state.lastStepAt >= stepSec * 1000 && state.audioCtx && state.masterGain) {
        state.lastStepAt = now;
        triggerSynthStep(state.audioCtx, state.masterGain, tr, state.synthStepIdx++);
      }
      if (state.analyser && state.fftBins) {
        state.analyser.getByteFrequencyData(state.fftBins);
        let sum = 0; for (let i = 0; i < 8; i += 1) sum += state.fftBins[i];
        energy = Math.min(1, 0.2 + (sum / (8 * 255)) * 0.9);
      } else energy = 0.42 + 0.18 * Math.sin(now * 0.005);
      syncPlaybackUi(false);
      if (allowVisuals) drawCover(energy);
    }
    if (state.demoSweep) {
      const dtr = (DEMO_SCRIPTS[state.demoScriptIdx] || DEMO_SCRIPTS[0]).track;
      const maxT = (dtr.lyrics[dtr.lyrics.length - 1]?.t || 60) + 10;
      state.demoPos += dt * 1.15;
      const wrapped = state.demoPos > maxT;
      if (wrapped) state.demoPos = 0;
      stepLyricSlots([demoSlot], dtr, state.demoPos, wrapped, 0.42, 0, 0.12);
    }
    return energy;
  }

  const loop = createRenderLoop({
    shouldAnimate: () => state.isPlaying && shaderEngine && !shaderEngine.isPaused(),
    shouldTick: () => state.isPlaying || state.demoSweep,
    onFrame: (now) => {
      const dt = Math.min(0.1, (now - state.lastRaf) / 1000);
      state.lastRaf = now;
      const energy = stepShowcase(dt, now, true);
      shaderEngine?.render(now, energy);
    },
    onTick: (now) => {
      const dt = Math.min(0.15, (now - state.lastRaf) / 1000);
      state.lastRaf = now;
      stepShowcase(dt, now, false);
    },
    onStatic: () => { shaderEngine?.render(performance.now(), 0.14); },
  });

  function init() {
    bindClicks([
      ["home-theme-toggle", () => {
        const next = document.documentElement.dataset.theme === "light" ? "dark" : "light";
        document.documentElement.dataset.theme = next;
        $("home-theme-toggle")?.setAttribute("aria-label", next === "light" ? "Switch to dark appearance" : "Switch to light appearance");
        shaderEngine?.setLightMode(next === "light");
        applyTrackAtmosphere(curTrack(), shaderEngine, true);
        drawAllEqCurves();
        loop.wake();
      }],
      ["nav-toggle", () => {
        const nav = $("primary-nav");
        const open = nav.classList.toggle("is-open");
        $("nav-toggle")?.setAttribute("aria-expanded", String(open));
      }],
      ["hero-signal-pill", () => setWbTab("signal")],
      ["btn-play", () => { ensureAudio(); state.isPlaying = !state.isPlaying; state.lastRaf = performance.now(); syncPlaybackUi(true); loop.wake(); }],
      ["btn-prev", () => loadTrack(state.trackIdx - 1, 0)],
      ["btn-next", () => loadTrack(state.trackIdx + 1, 0)],
      ["shots-prev", () => $("shots-rail")?.scrollBy({ left: -380, behavior: "smooth" })],
      ["shots-next", () => $("shots-rail")?.scrollBy({ left: 380, behavior: "smooth" })],
      ["console-reset", () => applyPresetChoice("flat")],
      ["demo-sweep-toggle", () => {
        state.demoSweep = !state.demoSweep;
        state.lastRaf = performance.now();
        setText("demo-sweep-toggle", state.demoSweep ? "Pause sweep" : "Resume sweep");
        loop.wake();
      }],
    ]);

    $$("#tab-playing, #tab-eq, #tab-signal").forEach((b) => b.addEventListener("click", () => setWbTab(b.dataset.tab)));
    $$(".track-tab").forEach((b) => b.addEventListener("click", () => loadTrack(Number(b.dataset.trackIdx), 0)));
    $$("#shots-theme .segmented__item").forEach((b) => b.addEventListener("click", () => {
      state.shotTheme = b.dataset.themeShot;
      $$("#shots-theme .segmented__item").forEach((x) => x.classList.toggle("is-active", x === b));
      renderShots();
    }));
    $$("#platform-tabs .segmented__item").forEach((b) => b.addEventListener("click", () => renderPlatform(b.dataset.platform)));

    bindEv("stage-scrubber", "input", (t) => { state.position = Number(t.value); syncPlaybackUi(true); });
    bindChange("stage-romanize", (t) => { state.romanize = t.checked; loadTrack(state.trackIdx, state.position); });
    bindChange("hero-pure-toggle", (t) => { state.pureMode = t.checked; syncEqInputs(); applyEqAudio(); renderSignalPanel(); });
    bindChange("console-pure-toggle", (t) => { state.pureMode = t.checked; syncEqInputs(); applyEqAudio(); renderSignalPanel(); });
    bindChange("stage-eq-preset", (t) => applyPresetChoice(t.value));
    bindChange("console-preset", (t) => applyPresetChoice(t.value));
    bindChange("stage-autoeq", (t) => { state.autoEqId = t.value; syncEqInputs(); applyEqAudio(); renderSignalPanel(); });
    bindChange("console-autoeq", (t) => { state.autoEqId = t.value; syncEqInputs(); applyEqAudio(); renderSignalPanel(); });
    bindChange("demo-romanize", (t) => { state.demoRomanize = t.checked; loadDemoScript(state.demoScriptIdx); });

    const presetOpts = [...EQ_PRESETS.map((p) => [p.id, p.en]), ["custom", "Custom"]];
    fillSelect("stage-eq-preset", presetOpts, state.eqPreset);
    fillSelect("console-preset", presetOpts, state.eqPreset);
    const aeOpts = AUTOEQ_PROFILES.map((p) => [p.id, p.label]);
    fillSelect("stage-autoeq", aeOpts, state.autoEqId);
    fillSelect("console-autoeq", aeOpts, state.autoEqId);

    const onBandInput = (i, v) => {
      state.eqPreset = "custom";
      state.eqBands[i] = v;
      syncEqInputs();
      applyEqAudio();
    };
    buildEqBands("stage-eq-bands", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "hero-db", wrap: "eq-fader-wrap", inId: "hero-eq", hz: "eq-fader-hz tabular" }, state.eqBands, onBandInput);
    buildEqBands("console-eq-bands", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "con-db", wrap: "eq-fader-wrap", inId: "con-eq", hz: "eq-fader-hz tabular" }, state.eqBands, onBandInput);

    $("craft-ledger")?.replaceChildren(...CRAFT.map(([t, c]) => el("div", { class: "craft-row" },
      el("dt", { text: t }),
      el("dd", { text: c }),
    )));
    $("bench-ledger")?.replaceChildren(...BENCHMARKS.map(([label, val, meta]) => el("div", { class: "bench-item" },
      el("div", { class: "bench-item__label", text: label }),
      el("div", { class: "bench-item__val" }, el("strong", { text: val })),
      el("div", { class: "bench-item__meta", text: meta }),
    )));
    $("compare-tbody")?.replaceChildren(...COMPARE_ROWS.map((row) => el("tr", {},
      ...row.map((cell, i) => el(i === 0 ? "th" : "td", { class: i === 1 ? "is-sitara" : "", text: cell })),
    )));

    window.addEventListener("resize", () => { shaderEngine?.resize(); drawAllEqCurves(); });
    renderShots();
    loadTrack(0, 13.5);
    syncEqInputs();
    applyEqAudio();
    loadDemoScript(0);
    renderPlatform("android");

    window.SitaraCore?.initWasm?.().then(() => {
      renderSignalPanel();
      loadDemoScript(state.demoScriptIdx);
    }).catch(() => {});

    shaderEngine?.render(performance.now(), 0.14);
    loop.wake();
  }

  init();
})();
