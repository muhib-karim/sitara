/* Sitara Flagship Homepage Controller: Listening Stage, 220px Console, Gallery, Script Lab & Benchmarks */
(() => {
  "use strict";
  const S = window.SitaraShared;
  if (!S) return;
  const { $, $$, el, setText, setHidden, bindEv, bindClicks, bindChange, renderSeg, fillSelect, buildEqBands, renderSignalList, drawLogEqCurve, formatTime, transliterateText, trackHasNonLatin, coverSrc, SHOWCASE_TRACKS, EQ_PRESETS, AUTOEQ_PROFILES, getAutoEq, combineEqBands, applyEqFilters, eqReadout, renderSponsorBands, drawProceduralCover, applyTrackAtmosphere, buildLyricRows, stepLyricSlots, createEqFilters, createLimiter, triggerSynthStep, createRenderLoop } = S;
  const shotFallback = (path) => (e) => { const im = e.currentTarget; if (im && !im.dataset.fallbackTried) { im.dataset.fallbackTried = "1"; im.src = `../docs/${path}`; } };
  const SHOTS = [
    ["phone", "Phone", "Android · Compose", "phone", "screenshots/home_dark.png", "screenshots/home_light.png"],
    ["web-studio", "Web Studio", "Browser PWA + WASM", "wide", "screenshots/web_studio_desktop.png", "screenshots/web_studio_light.png"],
    ["smart-tv", "Smart TV", "10-Foot Living Room", "wide", "screenshots/tv_web_home_1080p.png", "screenshots/tv_web_light_1080p.png", "tv/"],
    ["iphone", "iPhone", "iOS 17 · SwiftUI + Metal", "phone", "screenshots/ios_home_dark.png", "screenshots/ios_settings_light.png"],
    ["phone-lyrics", "Karaoke", "Android · Lyrics", "phone", "screenshots/lyrics_dark.png", "screenshots/lyrics_light.png"],
    ["desktop", "Desktop", "macOS · Windows · Linux", "wide", "screenshots/desktop_home_stage.png", "screenshots/desktop_home_stage.png"],
    ["tablet", "Tablet", "Adaptive 2-Pane Rail", "tablet", "screenshots/tablet_home_dark.png", "screenshots/tablet_home_dark.png"],
    ["android-tv", "Android TV", "Leanback D-Pad Focus", "wide", "screenshots/tv_home_dark.png", "screenshots/tv_cinema_dark.png", "tv/"],
    ["desktop-eq", "Console", "Desktop · AutoEQ + DSP", "wide", "screenshots/desktop_equalizer.png", "screenshots/desktop_signal_path.png"],
  ].map(([id, title, kind, wide, dark, light, href]) => ({ id, title, kind, wide, dark, light, href }));
  const PLATFORMS = Object.fromEntries([
    ["ios", "Native SwiftUI + Metal player built on Rust SitaraCoreFFI.", "Zero-allocation 15 Hz CoreAudio tap, 10-band EQ, AutoEQ headphone targets, SponsorBlock markers, Backup v2, and adaptive iPhone & iPadOS split layout.", [["Native Core", "SitaraCore.xcframework (arm64 + simulator) via static C-ABI module SitaraCoreFFI"], ["Audio Engine", "AVAudioEngine + AVPlayer hybrid graph, Pure Direct bypass, Bauer crossfeed, A–B loop"], ["Distribution", "Unsigned Release .ipa + official AltStore / SideStore feed (site/altstore.json)"]], "Open AltStore Feed", "altstore.json", "screenshots/ios_player_dark.png", "Native iPhone 16 Pro Max Now Playing with Rust SitaraCoreFFI, SponsorBlock, and Signal Path"],
    ["android", "Material Liquid Glass built on Kotlin, Media3, and Rust JNI.", "Native 10-band biquad EQ, AutoEQ headphone compensation, Pure Direct bypass, AGSL shaders, and local FLAC plus YouTube library parity.", [["Audio Engine", "Media3 ExoPlayer with Rust JNI StudioDspChain (10-band EQ, Sing, Crossfeed) and USB DAC routing"], ["Karaoke Core", "Six-script offline transliteration in Rust JNI with word-level sweep"], ["Library & Mix", "Camelot harmonic AutoMix, SponsorBlock skip, and four editorial poster styles"]], "Download Android APK", "https://github.com/muhib-karim/sitara/releases/latest", "screenshots/player_dark.png", "Android player with AGSL artwork atmosphere and synchronized word sweep"],
    ["tablet", "Adaptive split-rail ergonomics for tablets and Android Auto.", "Responsive multi-column panes keep album sleeves, queue order, and glanceable car or dash transport within a single tap.", [["Adaptive Panes", "Side navigation rail pairs persistent queue and lyrics without modal clutter"], ["Android Auto", "Template-compliant voice browse, instant queue jump, and Pure mode badge"], ["Foldables", "Posture-aware hinge split separating cover controls from live lyric timing"]], "Open Web Studio", "studio/", "screenshots/tablet_home_dark.png", "Adaptive tablet stage balancing cover controls, album sleeves, and queue state"],
    ["desktop", "Skiko Metal, Vulkan, and DirectX workstation for macOS, Windows, and Linux.", "Compose Multiplatform desktop client with mpv JSON-IPC audio, 10-band equalizer, AutoEQ, SponsorBlock, and Discord Rich Presence.", [["Audio Backend", "mpv Unix socket and Windows named pipe telemetry with lavfi DSP chains"], ["Shader Stage", "Real-time SkSL multi-chromatic ambient field scaled by live FFT energy"], ["Poster Export", "Pure-Skia 1080x1350 and 1080x1920 editorial cards with custom typography"]], "Get Desktop Builds", "https://github.com/muhib-karim/sitara/releases/latest", "screenshots/desktop_home_stage.png", "Desktop multi-pane workspace with optical containment and live signal path"],
    ["tv", "10-foot living-room stage driven by D-Pad, remote, and Gamepad.", "Designed for 1920x1080 and 4K displays with 5% overscan-safe margins, dynamic hero crossfades, and Sitara Connect phone control.", [["Focus Engine", "Spatial D-Pad arrow navigation, MediaKeys, Backspace backstack, and HTML5 Gamepad"], ["Cinema Lyrics", "44px kinetic word-sweep lyrics engineered for sofa-distance readability"], ["Phone Remote", "LAN PIN pairing and BroadcastChannel sync let a phone steer TV playback"]], "Launch Smart TV Mode", "tv/", "screenshots/tv_web_home_1080p.png", "Sitara TV 10-foot experience built for remotes, televisions, and living rooms"],
    ["web", "Zero-install Web Studio PWA powered by WebGL2 and Rust WASM.", "Play local FLAC, Opus, MP3, or WAV files in desktop, mobile, and iOS/iPadOS Safari browsers with Signal Path verification, AutoEQ, LAN Jam, and Poster Studio.", [["WASM Core", "Pre-warmed Rust trigram index searches 100k tracks in microseconds"], ["WebAudio Graph", "10-band peaking filters, Bauer crossfeed, Mid-Side vocal cut, and Pure bypass"], ["Offline Ready", "Service worker caches fonts, cover sleeves, shaders, and WASM locally"]], "Open Web Studio", "studio/", "screenshots/web_studio_desktop.png", "Web Studio PWA with edge-to-edge transport dock and live WebAudio DSP"],
    ["rust", "Zero-copy Rust sitara-core shared across Android JNI and WebAssembly.", "One memory-safe engine driving fuzzy search, LRC and TTML parsing, OKLCH palette clustering, and streaming FFT telemetry.", [["Search Speed", "3-gram inverted posting lists with ASCII fold and bitmask pre-filtering"], ["Color Science", "Perceptual OKLCH clustering extracts WCAG-checked foreground and mesh tones"], ["Single Source", "Compiles identically to ARM64 JNI (.so), desktop libs, and SIMD128 WASM"]], "Inspect in Web Studio", "studio/", "screenshots/desktop_taste_dna.png", "Rust OKLCH and FFT telemetry powering Taste DNA and ambient shaders"],
  ].map(([k, heading, lead, specs, actionLabel, actionHref, shot, caption]) => [k, { heading, lead, specs, actionLabel, actionHref, shot, caption }]));
  const CRAFT = [
    ["Pure Direct Bypass", "A single toggle removes EQ, AutoEQ, crossfeed, and dynamics processing for uncolored reference monitoring."],
    ["Offline Six-Script Karaoke", "Read Bangla, Hindi, Urdu RTL, Japanese, Korean, and Cyrillic phonetics without network calls."],
    ["SponsorBlock Markers", "Subtle timeline ticks mark non-music intros, outros, and intermissions with optional auto-skip."],
    ["Editorial Poster Export", "Render crisp 4:5 and 9:16 high-DPI lyric cards directly from Skia or Canvas 2D."],
    ["Photographic Sleeve Fidelity", "Real album covers anchor OKLCH atmosphere extraction without synthetic glow mud in light mode."],
    ["Honest Audio Telemetry", "Displays exact container, sample rate, DSP route, and limiter headroom without upscaling myths."],
  ];
  const REL = "https://github.com/muhib-karim/sitara/releases/download/v8.1.1";
  const OBT_REDIRECT = "https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22app.sitara.music%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fmuhib-karim%2Fsitara%22%2C%22author%22%3A%22muhib-karim%22%2C%22name%22%3A%22Sitara%22%2C%22additionalSettings%22%3A%22%7B%5C%22apkFilterRegEx%5C%22%3A%5C%22sitara-v.%2A%5C%5C%5C%5C.apk%24%5C%22%7D%22%7D";
  const DL_ICONS = {
    ios: "M15 2H9a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h6a2 2 0 0 0 2-2V4a2 2 0 0 0-2-2Zm-3 17h.01",
    android: "M7 10v7a1 1 0 0 0 1 1h8a1 1 0 0 0 1-1v-7M5 10h14M8.5 7 7 4.5M15.5 7 17 4.5",
    macos: "M4 6h16v10H4zM8 20h8M12 16v4",
    windows: "M4 4h7v7H4zM13 4h7v7h-7zM4 13h7v7H4zM13 13h7v7h-7z",
    linux: "M4 5h16v14H4zM8 10l2.5 2L8 14M13 14h3",
    web: "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18ZM3 12h18M12 3a13.5 13.5 0 0 1 0 18M12 3a13.5 13.5 0 0 0 0 18",
  };
  const DOWNLOADS = [
    ["ios", "iOS & iPadOS", "iOS 17.0+ · Unsigned arm64 IPA (Metal + Rust XCFramework) via AltStore / SideStore.", "Download iOS IPA", `${REL}/Sitara-v8.1.1-unsigned.ipa`, "AltStore Feed", "altstore.json"],
    ["android", "Android & Android TV", "API 26+ · Signed & F-Droid-reproducible 16KB-aligned APK for phone, tablet, Auto & TV.", "Download Signed APK", `${REL}/sitara-v8.1.1.apk`, "1-Tap Obtainium", OBT_REDIRECT],
    ["macos", "macOS", "DMG installer with bundled static ffmpeg + Rust DSP (homebrew-sitara tap) & ARM64 JAR.", "Download macOS DMG", `${REL}/Sitara-8.1.1.dmg`, "Homebrew Tap", "https://github.com/muhib-karim/homebrew-sitara"],
    ["windows", "Windows", "x86_64 MSI installer with bundled mpv.exe (scoop-sitara bucket & WinGet PR) & JAR.", "Download Windows MSI", `${REL}/Sitara-8.1.1.msi`, "Scoop Bucket", "https://github.com/muhib-karim/scoop-sitara"],
    ["linux", "Linux", "amd64 DEB with bundled runnable ffmpeg + Rust DSP (Recommends: mpv), Snap & Flatpak.", "Download Linux DEB", `${REL}/sitara_8.1.1_amd64.deb`, "Linux JAR", `${REL}/Sitara-linux-x64-8.1.1.jar`],
    ["web", "Web Studio & Smart TV", "Zero-install offline PWA (SW v15, 256 KB WASM) and 10-foot D-Pad TV stage.", "Launch Web Studio", "studio/", "Launch Smart TV", "tv/"],
  ];
  const SDK_LINKS = [
    ["SHA256SUMS", `${REL}/SHA256SUMS`], ["SHA256SUMS.ios", `${REL}/SHA256SUMS.ios`],
    ["WASM Core", `${REL}/sitara-core-wasm-v8.1.1.tar.gz`], ["Native JNI/C-ABI", `${REL}/sitara-core-native-v8.1.1.tar.gz`],
    ["iOS XCFramework", `${REL}/sitara-core-ios-xcframework-v8.1.1.tar.gz`],
  ];
  const BENCHMARKS = [
    ["100k Index 3-Gram Search", "4,781×", "10,473 µs linear → 2.19 µs Rust CSR WASM (PARITY_OK)"],
    ["10k Fuzzy Library Search", "4,512×", "15,971 µs pure JS → 3.54 µs Rust CSR WASM"],
    ["48×48 OKLCH Palette Pass", "26.23 µs", "20.9× faster than JS (547.0 µs) via sRGB linear LUT"],
    ["32×256 FFT + LUFS + Beat", "215.17 µs", "N/2 real-FFT + Goertzel chroma (2.38× vs JS)"],
    ["SIMD128 WASM Payload", "262,573 B", "Binaryen v134 -O4 SIMD (−17.2% vs 317,250 B)"],
    ["Full-Codebase Compaction", "−52.1%", "68,509 → 32,789 LOC across 353 → 168 files"],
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
  const DEMO_SCRIPTS = [
    { label: "বাংলা", track: SHOWCASE_TRACKS[1] },
    { label: "हिन्दी", track: { id: "demo-hi", lang: "hi", rtl: false, scriptLabel: "हिन्दी · Offline Devanagari", lyricsSource: "Rust WASM Transliterator", durationSec: 120, lyrics: [{ t: 0, text: "रात के साए में जागती है कोई सदा" }, { t: 14, text: "धीमे सुरों में बहे हवा का किनारा" }, { t: 28, text: "हर धुन सुनाए नई रोशनी की कहानी" }, { t: 42, text: "सन्नाटे में गूँजे बाँसुरी की रवानी" }] } },
    { label: "اردو", track: SHOWCASE_TRACKS[2] }, { label: "日本語", track: SHOWCASE_TRACKS[3] },
    { label: "한국어", track: SHOWCASE_TRACKS[4] }, { label: "Кириллица", track: SHOWCASE_TRACKS[5] },
  ];

  const state = { trackIdx: 0, isPlaying: false, position: 13.5, romanize: true, eqPreset: "flat", autoEqId: "off", eqBands: new Array(10).fill(0), pureMode: false, shotTheme: "dark", demoScriptIdx: 0, demoRomanize: true, demoSweep: true, demoPos: 15.2, activePlatform: "android", synthStepIdx: 0, lastRaf: performance.now(), lastStepAt: 0, audioCtx: null, masterGain: null, eqFilters: [], limiter: null, analyser: null, fftBins: null };
  const wbSlot = { host: $("stage-lyrics-list"), rows: [], lastActive: -1 }, demoSlot = { host: $("karaoke-lines"), rows: [], lastActive: -1 };
  const shaderEngine = window.SitaraShader?.AmbientShaderEngine ? new window.SitaraShader.AmbientShaderEngine($("hero-shader-canvas")) : null;
  const coverCtx = $("hero-canvas")?.getContext("2d"), curTrack = () => SHOWCASE_TRACKS[state.trackIdx], effectiveBands = () => combineEqBands(state.eqBands, state.autoEqId, state.pureMode);

  function syncEqInputs() {
    state.eqBands.forEach((v, i) => { const txt = v > 0 ? `+${v}` : String(v); [["hero-eq", "hero-db"], ["con-eq", "con-db"]].forEach(([inP, dbP]) => { const inp = $(`${inP}-${i}`); if (inp) inp.value = String(v); setText(`${dbP}-${i}`, txt); }); });
    ["stage-eq-preset", "console-preset"].forEach((id) => { const s = $(id); if (s && s.value !== state.eqPreset) s.value = state.eqPreset; });
    ["stage-autoeq", "console-autoeq"].forEach((id) => { const s = $(id); if (s && s.value !== state.autoEqId) s.value = state.autoEqId; });
    ["hero-pure-toggle", "console-pure-toggle"].forEach((id) => { if ($(id)) $(id).checked = state.pureMode; });
  }
  const drawAllEqCurves = () => { const eff = effectiveBands(); ["stage-eq-curve", "console-eq-curve"].forEach((id) => drawLogEqCurve($(id), eff, state.pureMode)); };
  function applyEqAudio() {
    const eff = effectiveBands(); applyEqFilters(state.audioCtx, state.eqFilters, eff, true); drawAllEqCurves();
    const readout = eqReadout(state.eqPreset, state.autoEqId, eff, state.pureMode, "en");
    setText("stage-eq-readout", readout); setText("console-eq-readout", readout);
  }
  function renderSignalPanel() {
    const pure = state.pureMode, tr = curTrack(), ae = getAutoEq(state.autoEqId), backend = window.SitaraCore?.getBackend?.() || "js";
    $("hero-signal-pill")?.classList.toggle("is-pure", pure);
    setText("hero-signal-pill-text", pure ? "PURE DIRECT · 48 kHz" : `48 kHz · 32-BIT · ${ae.id === "off" ? "DSP" : ae.label.split(" ")[0].toUpperCase()}`);
    setText("hero-signal-verdict", pure ? "Pure Direct path active" : "Sitara DSP + AutoEQ active");
    renderSignalList("hero-signal-chain", [
      ["01 Source Container", `${tr.formatLabel} · ${tr.codecDetail}`, "Active", "active"],
      ["02 AutoEQ Target", ae.id === "off" ? "No headphone profile applied" : ae.label, pure ? "Bypassed" : ae.id === "off" ? "Off" : "Compensated", pure || ae.id === "off" ? "bypassed" : "active"],
      ["03 10-Band Biquad EQ", `${EQ_PRESETS.find((p) => p.id === state.eqPreset)?.en || "Custom"} curve · Zero-ringing`, pure ? "Bypassed" : "48 kHz Float", pure ? "bypassed" : "active"],
      ["04 SitaraCore Bridge", `OKLCH palette + LRC index · ${backend}`, pure ? "Bit-Direct" : "Active", pure ? "pure" : "active"],
    ]);
  }
  function ensureAudio() {
    if (state.audioCtx) return state.audioCtx.state === "suspended" && state.audioCtx.resume().catch(() => {});
    const Ctx = window.AudioContext || window.webkitAudioContext; if (!Ctx) return;
    const ctx = new Ctx(), gain = ctx.createGain(), filters = createEqFilters(ctx), limiter = createLimiter(ctx), analyser = ctx.createAnalyser();
    gain.gain.value = 0.52; analyser.fftSize = 64; let node = gain; for (const f of filters) node = node.connect(f);
    node.connect(limiter); limiter.connect(analyser); analyser.connect(ctx.destination);
    Object.assign(state, { audioCtx: ctx, masterGain: gain, eqFilters: filters, limiter, analyser, fftBins: new Uint8Array(analyser.frequencyBinCount) });
    applyEqAudio();
  }
  const drawCover = (energy = 0.12) => { if (coverCtx && !$("hero-canvas")?.hidden) drawProceduralCover(coverCtx, 0, 0, 224, curTrack().palette, energy, performance.now() * 0.00035, curTrack().coverStyle); };
  function syncPlaybackUi(immediate = false) {
    const tr = curTrack(), frac = tr.durationSec ? Math.max(0, Math.min(1, state.position / tr.durationSec)) : 0;
    $("stage-scrubber-track")?.style.setProperty("--progress", frac.toFixed(4));
    const scrub = $("stage-scrubber"); if (scrub) scrub.value = String(state.position);
    setText("stage-elapsed", formatTime(state.position)); setText("stage-remaining", formatTime(tr.durationSec));
    $("btn-play")?.classList.toggle("is-playing", state.isPlaying); stepLyricSlots([wbSlot], tr, state.position, immediate, 0.36, 1, 0.06);
  }
  function loadTrack(idx, startPos = 0) {
    state.trackIdx = ((idx % 6) + 6) % 6;
    const tr = curTrack(), hasNL = trackHasNonLatin(tr), img = $("stage-cover-img"), scrub = $("stage-scrubber");
    state.position = Math.min(startPos, Math.max(0, tr.durationSec - 1));
    $$(".track-tab").forEach((b) => b.classList.toggle("is-active", Number(b.dataset.trackIdx) === state.trackIdx));
    setText("stage-title", tr.title); setText("stage-artist", `${tr.artist} · ${tr.album}`); setText("stage-lyrics-track", tr.scriptLabel);
    setHidden("stage-romanize-wrap", !hasNL); if ($("stage-romanize")) $("stage-romanize").checked = hasNL ? state.romanize : false;
    if (img) { img.hidden = false; setHidden("hero-canvas", true); img.src = coverSrc(tr); img.alt = `${tr.title} cover art`; img.onerror = () => { img.hidden = true; setHidden("hero-canvas", false); drawCover(0.14); }; }
    if (scrub) { scrub.max = String(tr.durationSec); scrub.value = String(state.position); }
    renderSponsorBands("stage-sb-layer", tr.sponsorSegments, tr.durationSec, true); applyTrackAtmosphere(tr, shaderEngine);
    buildLyricRows(wbSlot, tr, "lyric-row", hasNL && state.romanize, transliterateText, (line) => { state.position = line.t; syncPlaybackUi(true); });
    renderSignalPanel(); syncPlaybackUi(true);
  }
  const renderShots = () => $("shots-rail")?.replaceChildren(...SHOTS.map((sh) => {
    const src = state.shotTheme === "light" ? sh.light : sh.dark;
    const card = el("article", { class: `shot-card ${sh.wide === "phone" ? "shot-card--phone" : sh.wide === "tablet" ? "shot-card--tablet" : "shot-card--wide"}` }, el("div", { class: "shot-card__media" }, el("img", { src, alt: `${sh.title} screen preview`, decoding: "async", onError: shotFallback(src) })), el("div", { class: "shot-card__meta" }, el("span", { class: "shot-card__title", text: sh.title }), el("span", { class: "shot-card__kind", text: sh.kind })));
    return sh.href ? el("a", { href: sh.href, class: "shot-card-link" }, card) : card;
  }));
  function loadDemoScript(idx) {
    state.demoScriptIdx = idx; const tr = (DEMO_SCRIPTS[idx] || DEMO_SCRIPTS[0]).track, l1 = tr.lyrics[1]?.t, l2 = tr.lyrics[2]?.t;
    state.demoPos = l1 != null ? (l2 != null ? l1 + (l2 - l1) * 0.55 : l1 + 2.5) : 2;
    renderSeg("script-selector", DEMO_SCRIPTS.map((d, i) => [String(i), d.label]), "demo-lang", String(idx), "radio", (v) => loadDemoScript(Number(v)));
    buildLyricRows(demoSlot, tr, "d-lyric", state.demoRomanize, transliterateText, (line) => { state.demoPos = line.t + 0.4; stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0); });
    setText("karaoke-meta", `${tr.scriptLabel} · ${tr.lyricsSource} · Transliterator: ${window.SitaraCore?.getBackend?.() || "js"}`);
    stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0, 0.12);
  }
  function renderPlatform(key) {
    state.activePlatform = key; const p = PLATFORMS[key] || PLATFORMS.android;
    $$("#platform-tabs .segmented__item").forEach((b) => { const on = b.dataset.platform === key; b.classList.toggle("is-active", on); b.setAttribute("aria-selected", String(on)); });
    setText("platform-heading", p.heading); setText("platform-lead", p.lead);
    $("platform-specs")?.replaceChildren(...p.specs.map(([l, v]) => el("div", { class: "spec-row" }, el("dt", { text: l }), el("dd", { text: v }))));
    const act = $("platform-action"); if (act) { act.textContent = p.actionLabel; act.href = p.actionHref; if (p.actionHref.startsWith("http")) { act.target = "_blank"; act.rel = "noopener"; } else { act.removeAttribute("target"); act.removeAttribute("rel"); } }
    $("platform-visual")?.replaceChildren(el("img", { src: p.shot, alt: p.caption, decoding: "async", onError: shotFallback(p.shot) }), el("p", { class: "platform-visual__caption", text: p.caption }));
  }
  function setWbTab(tab) { $$("#tab-playing, #tab-eq, #tab-signal").forEach((b) => { const on = b.dataset.tab === tab; b.classList.toggle("is-active", on); b.setAttribute("aria-selected", String(on)); }); ["playing", "eq", "signal"].forEach((k) => setHidden(`panel-${k}`, k !== tab)); if (tab === "eq") drawAllEqCurves(); }
  const applyPresetChoice = (id) => { state.eqPreset = id; const p = EQ_PRESETS.find((x) => x.id === id); if (p) state.eqBands = [...p.bands]; syncEqInputs(); applyEqAudio(); };

  function stepShowcase(dt, now, allowVisuals) {
    let energy = 0.14;
    if (state.isPlaying) {
      const tr = curTrack(); state.position += dt; if (state.position >= tr.durationSec) loadTrack(state.trackIdx + 1, 0);
      if (now - state.lastStepAt >= (60 / ((tr.bpm || 112) * 2)) * 1000 && state.audioCtx && state.masterGain) { state.lastStepAt = now; triggerSynthStep(state.audioCtx, state.masterGain, tr, state.synthStepIdx++); }
      if (state.analyser && state.fftBins) { state.analyser.getByteFrequencyData(state.fftBins); let sum = 0; for (let i = 0; i < 8; i += 1) sum += state.fftBins[i]; energy = Math.min(1, 0.2 + (sum / 2040) * 0.9); }
      else energy = 0.42 + 0.18 * Math.sin(now * 0.005);
      syncPlaybackUi(false); if (allowVisuals) drawCover(energy);
    }
    if (state.demoSweep) { const dtr = (DEMO_SCRIPTS[state.demoScriptIdx] || DEMO_SCRIPTS[0]).track, maxT = (dtr.lyrics[dtr.lyrics.length - 1]?.t || 60) + 10; state.demoPos += dt * 1.15; const w = state.demoPos > maxT; if (w) state.demoPos = 0; stepLyricSlots([demoSlot], dtr, state.demoPos, w, 0.42, 0, 0.12); }
    return energy;
  }
  const loop = createRenderLoop({ shouldAnimate: () => (state.isPlaying || Boolean(shaderEngine?.isTransitioning?.())) && shaderEngine && !shaderEngine.isPaused(), shouldTick: () => state.isPlaying || state.demoSweep, onFrame: (now) => { const dt = Math.min(0.1, (now - state.lastRaf) / 1000); state.lastRaf = now; shaderEngine?.render(now, stepShowcase(dt, now, true)); }, onTick: (now) => { const dt = Math.min(0.15, (now - state.lastRaf) / 1000); state.lastRaf = now; stepShowcase(dt, now, false); }, onStatic: () => shaderEngine?.render(performance.now(), 0.14) });

  bindClicks([
    ["home-theme-toggle", () => { const next = document.documentElement.dataset.theme === "light" ? "dark" : "light"; document.documentElement.dataset.theme = next; $("home-theme-toggle")?.setAttribute("aria-label", next === "light" ? "Switch to dark appearance" : "Switch to light appearance"); shaderEngine?.setLightMode(next === "light"); applyTrackAtmosphere(curTrack(), shaderEngine, true); drawAllEqCurves(); loop.wake(); }],
    ["nav-toggle", () => { const open = $("primary-nav").classList.toggle("is-open"); $("nav-toggle")?.setAttribute("aria-expanded", String(open)); }],
    ["hero-signal-pill", () => setWbTab("signal")], ["btn-prev", () => loadTrack(state.trackIdx - 1, 0)], ["btn-next", () => loadTrack(state.trackIdx + 1, 0)],
    ["btn-play", () => { ensureAudio(); state.isPlaying = !state.isPlaying; shaderEngine?.setPlaying(state.isPlaying); state.lastRaf = performance.now(); syncPlaybackUi(true); loop.wake(); }],
    ["shots-prev", () => $("shots-rail")?.scrollBy({ left: -380, behavior: "smooth" })], ["shots-next", () => $("shots-rail")?.scrollBy({ left: 380, behavior: "smooth" })],
    ["console-reset", () => applyPresetChoice("flat")], ["demo-sweep-toggle", () => { state.demoSweep = !state.demoSweep; state.lastRaf = performance.now(); setText("demo-sweep-toggle", state.demoSweep ? "Pause sweep" : "Resume sweep"); loop.wake(); }],
  ]);
  $$("#tab-playing, #tab-eq, #tab-signal").forEach((b) => b.addEventListener("click", () => setWbTab(b.dataset.tab)));
  $$(".track-tab").forEach((b) => b.addEventListener("click", () => loadTrack(Number(b.dataset.trackIdx), 0)));
  $$("#shots-theme .segmented__item").forEach((b) => b.addEventListener("click", () => { state.shotTheme = b.dataset.themeShot; $$("#shots-theme .segmented__item").forEach((x) => x.classList.toggle("is-active", x === b)); renderShots(); }));
  $$("#platform-tabs .segmented__item").forEach((b) => b.addEventListener("click", () => renderPlatform(b.dataset.platform)));
  bindEv("stage-scrubber", "input", (t) => { state.position = Number(t.value); syncPlaybackUi(true); });
  bindChange("stage-romanize", (t) => { state.romanize = t.checked; loadTrack(state.trackIdx, state.position); });
  bindChange("demo-romanize", (t) => { state.demoRomanize = t.checked; loadDemoScript(state.demoScriptIdx); });
  ["hero-pure-toggle", "console-pure-toggle"].forEach((id) => bindChange(id, (t) => { state.pureMode = t.checked; syncEqInputs(); applyEqAudio(); renderSignalPanel(); }));
  ["stage-eq-preset", "console-preset"].forEach((id) => bindChange(id, (t) => applyPresetChoice(t.value)));
  ["stage-autoeq", "console-autoeq"].forEach((id) => bindChange(id, (t) => { state.autoEqId = t.value; syncEqInputs(); applyEqAudio(); renderSignalPanel(); }));

  const presetOpts = [...EQ_PRESETS.map((p) => [p.id, p.en]), ["custom", "Custom"]], aeOpts = AUTOEQ_PROFILES.map((p) => [p.id, p.label]);
  ["stage-eq-preset", "console-preset"].forEach((id) => fillSelect(id, presetOpts, state.eqPreset));
  ["stage-autoeq", "console-autoeq"].forEach((id) => fillSelect(id, aeOpts, state.autoEqId));
  const onBandInput = (i, v) => { state.eqPreset = "custom"; state.eqBands[i] = v; syncEqInputs(); applyEqAudio(); };
  buildEqBands("stage-eq-bands", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "hero-db", wrap: "eq-fader-wrap", inId: "hero-eq", hz: "eq-fader-hz tabular" }, state.eqBands, onBandInput);
  buildEqBands("console-eq-bands", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "con-db", wrap: "eq-fader-wrap", inId: "con-eq", hz: "eq-fader-hz tabular" }, state.eqBands, onBandInput);
  function detectOsKey() {
    const ua = navigator.userAgent || "";
    if (/iPhone|iPad|iPod/i.test(ua)) return "ios";
    if (/Android/i.test(ua)) return "android";
    if (/Win/i.test(ua)) return "windows";
    if (/Mac/i.test(ua)) return "macos";
    if (/Linux/i.test(ua)) return "linux";
    return "web";
  }
  function dlIcon(key) {
    const s = document.createElementNS("http://www.w3.org/2000/svg", "svg");
    s.setAttribute("viewBox", "0 0 24 24"); s.setAttribute("width", "18"); s.setAttribute("height", "18");
    s.setAttribute("fill", "none"); s.setAttribute("stroke", "currentColor"); s.setAttribute("stroke-width", "1.8");
    s.setAttribute("stroke-linecap", "round"); s.setAttribute("stroke-linejoin", "round"); s.setAttribute("aria-hidden", "true");
    const p = document.createElementNS("http://www.w3.org/2000/svg", "path"); p.setAttribute("d", DL_ICONS[key] || DL_ICONS.web); s.appendChild(p); return s;
  }
  function dlLink(label, href, cls) {
    const a = el("a", { class: `dl-btn ${cls}`, href, text: label });
    if (href.startsWith("http")) { a.target = "_blank"; a.rel = "noopener noreferrer"; }
    return a;
  }
  function renderDownloads() {
    const osKey = detectOsKey(), hit = DOWNLOADS.find((d) => d[0] === osKey);
    if (hit) setText("downloads-os-hint", `Recommended for ${hit[1]}`);
    $("download-grid")?.replaceChildren(...DOWNLOADS.map(([k, title, desc, pLabel, pHref, sLabel, sHref]) => el("article", { class: `dl-card${k === osKey ? " is-recommended" : ""}` },
      el("div", { class: "dl-card__head" }, el("div", { class: "dl-card__id" }, el("span", { class: "dl-card__icon" }, dlIcon(k)), el("h3", { class: "dl-card__title", text: title })), k === osKey ? el("span", { class: "dl-card__badge mono", text: "This device" }) : null),
      el("p", { class: "dl-card__desc", text: desc }),
      el("footer", { class: "dl-card__actions" }, dlLink(pLabel, pHref, "dl-btn--primary"), dlLink(sLabel, sHref, "dl-btn--secondary")),
    )));
    $("dl-sdk-bar")?.replaceChildren(
      el("div", { class: "dl-sdk-links" }, ...SDK_LINKS.map(([lbl, href]) => el("a", { href, target: "_blank", rel: "noopener noreferrer", text: lbl }))),
      el("code", { class: "dl-sdk-cmd mono", text: "gh attestation verify <file> --repo muhib-karim/sitara" }),
    );
  }
  const STORE_STATUS_LABELS = { live: "Live", "auto-on-secret": "Auto on secret", manual: "Vendor console", na: "Not a store" };
  const STORE_GROUPS = [
    ["zero-gate", "Ships on every tag push"],
    ["auto-secret", "Submits itself when its secret exists"],
    ["vendor-console", "Vendor console required"],
  ];
  async function renderStores() {
    const host = $("stores-grid"); if (!host) return;
    try {
      const res = await fetch("stores.json", { cache: "no-cache" });
      if (!res.ok) throw new Error(String(res.status));
      const data = await res.json(), stores = Array.isArray(data.stores) ? data.stores : [];
      host.replaceChildren(...STORE_GROUPS.map(([tier, heading]) => {
        const list = stores.filter((s) => s.tier === tier); if (!list.length) return null;
        return el("div", { class: "stores-group" }, el("h3", { class: "stores-group__title", text: heading }),
          el("div", { class: "stores-group__grid" }, ...list.map((s) => el("a", { class: `store-card store-card--${s.status}`, href: s.url, target: "_blank", rel: "noopener noreferrer" },
            el("div", { class: "store-card__head" }, el("span", { class: "store-card__name", text: s.name }), el("span", { class: "store-card__status mono", text: STORE_STATUS_LABELS[s.status] || s.status })),
            el("span", { class: "store-card__platforms mono", text: s.platforms }),
            el("p", { class: "store-card__note", text: s.note }),
            s.secret && s.status !== "live" ? el("span", { class: "store-card__secret mono", text: `secret: ${s.secret}` }) : null,
          ))));
      }).filter(Boolean));
      const others = stores.filter((s) => s.tier === "not-a-store"), foot = $("stores-footnote");
      if (foot) foot.textContent = others.map((s) => `${s.name}: ${s.note}`).join(" ");
    } catch {
      host.replaceChildren(el("p", { class: "stores-fallback", text: "Channel registry unavailable offline — see stores.json or docs/DISTRIBUTION.md." }));
    }
  }
  $("craft-ledger")?.replaceChildren(...CRAFT.map(([t, c]) => el("div", { class: "craft-row" }, el("dt", { text: t }), el("dd", { text: c }))));
  $("bench-ledger")?.replaceChildren(...BENCHMARKS.map(([l, v, m]) => el("div", { class: "bench-item" }, el("div", { class: "bench-item__label", text: l }), el("div", { class: "bench-item__val" }, el("strong", { text: v })), el("div", { class: "bench-item__meta", text: m }))));
  $("compare-tbody")?.replaceChildren(...COMPARE_ROWS.map((r) => el("tr", {}, ...r.map((cell, i) => el(i === 0 ? "th" : "td", i === 0 ? { scope: "row", text: cell } : { class: i === 1 ? "is-sitara" : "", text: cell })))));
  document.querySelectorAll(".visual-plate img").forEach((im) => im.addEventListener("error", shotFallback(im.getAttribute("src") || "")));
  window.addEventListener("resize", () => { shaderEngine?.resize(); drawAllEqCurves(); });
  renderShots(); renderDownloads(); renderStores(); loadTrack(0, 13.5); syncEqInputs(); applyEqAudio(); loadDemoScript(0); renderPlatform("android");
  window.SitaraCore?.initWasm?.().then(() => { renderSignalPanel(); loadDemoScript(state.demoScriptIdx); }).catch(() => {});
  shaderEngine?.render(performance.now(), 0.14); loop.wake();
})();
