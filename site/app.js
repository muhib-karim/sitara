/* Sitara v3.0 APEX Homepage Runtime (WebGL2 Liquid Glass + Live Feathered Karaoke + 5-Node Signal Path) */
(() => {
  "use strict";

  const S = window.SitaraShared;
  const { $, $$, el, setText, setHidden, toggleCls, bindClicks, bindChanges, bindRange, bindRadioGroup, formatTime, isReducedMotion, EQ_LABELS } = S;
  const TRACKS = S.SHOWCASE_TRACKS;
  const PRESET_MAP = Object.fromEntries(S.EQ_PRESETS.map((p) => [p.id.replace("-", ""), p.bands]));

  /* ---- 1. Web Audio Polyphonic Synth + 10-Band EQ + Pure Bypass + Analyser ---- */
  const audio = {
    ctx: null, masterGain: null, pureGain: null, dspSendGain: null, preampGain: null,
    filters: [], limiter: null, outGain: null, analyser: null, freqData: null,
    isPlaying: false, pureBypass: false, trackIdx: 0, positionSec: 12,
    stepIndex: 0, lastStepAt: 0, lastTickAt: 0, eqBands: [...PRESET_MAP.flat],
  };

  function ensureAudioGraph() {
    if (audio.ctx) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;
    const ctx = new AudioCtx(), masterGain = ctx.createGain(), pureGain = ctx.createGain(), dspSendGain = ctx.createGain(), preampGain = ctx.createGain();
    masterGain.gain.value = 0.42; pureGain.gain.value = audio.pureBypass ? 1 : 0; dspSendGain.gain.value = audio.pureBypass ? 0 : 1;
    const filters = S.createEqFilters(ctx, audio.eqBands), limiter = S.createLimiter(ctx, -3), outGain = ctx.createGain(), analyser = ctx.createAnalyser();
    analyser.fftSize = 128; analyser.smoothingTimeConstant = 0.82;
    masterGain.connect(pureGain).connect(outGain);
    let node = masterGain.connect(dspSendGain).connect(preampGain);
    for (const f of filters) node = node.connect(f);
    node.connect(limiter).connect(outGain).connect(analyser).connect(ctx.destination);
    Object.assign(audio, { ctx, masterGain, pureGain, dspSendGain, preampGain, filters, limiter, outGain, analyser, freqData: new Uint8Array(analyser.frequencyBinCount) });
    applyEqToGraph();
  }

  function applyEqToGraph() {
    const preampDb = -Math.max(0, ...audio.eqBands);
    setText("stage-eq-readout", audio.pureBypass ? "Pure Bypass active · EQ bypassed" : `Preamp ${preampDb} dB · Limiter active`);
    if (audio.ctx) {
      const now = audio.ctx.currentTime;
      audio.pureGain.gain.setTargetAtTime(audio.pureBypass ? 1 : 0, now, 0.02);
      audio.dspSendGain.gain.setTargetAtTime(audio.pureBypass ? 0 : 1, now, 0.02);
      audio.preampGain.gain.setTargetAtTime(Math.pow(10, preampDb / 20), now, 0.03);
      audio.filters.forEach((f, i) => f.gain.setTargetAtTime(audio.eqBands[i], now, 0.03));
    }
    renderHeroSignalChain();
  }

  /* ---- 2. Header Scroll, Mobile Nav & Hero Shader/Starlight Canvases ---- */
  const syncHeaderScroll = () => toggleCls("site-header", "is-scrolled", window.scrollY > 18);
  window.addEventListener("scroll", syncHeaderScroll, { passive: true });
  syncHeaderScroll();

  const navToggle = $("nav-toggle"), primaryNav = $("primary-nav");
  if (navToggle && primaryNav) {
    navToggle.addEventListener("click", () => navToggle.setAttribute("aria-expanded", String(primaryNav.classList.toggle("is-open"))));
    $$("a", primaryNav).forEach((link) => link.addEventListener("click", () => { primaryNav.classList.remove("is-open"); navToggle.setAttribute("aria-expanded", "false"); }));
  }

  const heroShaderCanvas = $("hero-shader-canvas");
  const heroShaderEngine = heroShaderCanvas && window.SitaraShader ? new window.SitaraShader.AmbientShaderEngine(heroShaderCanvas) : null;
  const heroCanvas = $("hero-canvas"), heroCtx = heroCanvas ? heroCanvas.getContext("2d") : null;
  const coverCanvas = $("stage-cover"), coverCtx = coverCanvas ? coverCanvas.getContext("2d") : null;
  const stars = Array.from({ length: 38 }, (_, i) => ({ x: ((i * 73.13) % 100) / 100, y: ((i * 41.79) % 100) / 100, r: 0.7 + ((i * 17) % 10) * 0.12, phase: i * 0.9 }));

  function resizeHeroCanvases() {
    if (heroShaderEngine) heroShaderEngine.resize();
    if (!heroCanvas || !heroCtx) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2), r = heroCanvas.getBoundingClientRect();
    heroCanvas.width = Math.max(1, Math.floor(r.width * dpr)); heroCanvas.height = Math.max(1, Math.floor(r.height * dpr));
    heroCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  window.addEventListener("resize", resizeHeroCanvases);
  resizeHeroCanvases();

  function drawHeroBackdrop(timeSec, energy) {
    if (!heroCanvas || !heroCtx) return;
    const w = heroCanvas.clientWidth, h = heroCanvas.clientHeight, reduced = isReducedMotion();
    heroCtx.clearRect(0, 0, w, h);
    for (const s of stars) {
      heroCtx.fillStyle = `rgba(255, 250, 245, ${(reduced ? 0.2 : 0.12 + 0.16 * Math.sin(timeSec * 0.65 + s.phase) + energy * 0.16).toFixed(3)})`;
      heroCtx.beginPath(); heroCtx.arc(s.x * w, s.y * h, s.r, 0, Math.PI * 2); heroCtx.fill();
    }
    heroCtx.save(); heroCtx.translate(w * 0.5, Math.min(h * 0.26, 230)); heroCtx.rotate((-20 * Math.PI) / 180);
    const rx = Math.min(w * 0.44, 540) * (1 + energy * 0.03), ry = rx * 0.24, ang = reduced ? -0.45 : timeSec * 0.2;
    heroCtx.strokeStyle = "rgba(255, 255, 255, 0.11)"; heroCtx.lineWidth = 1;
    heroCtx.beginPath(); heroCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2); heroCtx.stroke();
    heroCtx.fillStyle = "rgba(255, 255, 255, 0.72)";
    heroCtx.beginPath(); heroCtx.arc(Math.cos(ang) * rx, Math.sin(ang) * ry, 2.4 + energy * 2, 0, Math.PI * 2); heroCtx.fill();
    heroCtx.restore();
  }

  /* ---- 3. Hero Live Stage UI (Karaoke Sweep, 5-Node Signal Path & 10-Band EQ) ---- */
  const stageScrubber = $("stage-scrubber"), stageScrubberTrack = $("stage-scrubber-track"), stageRomanize = $("stage-romanize");
  const stageSlot = { host: $("stage-lyrics-list"), rows: [], lastActive: -1 };

  function renderHeroSignalChain() {
    const sr = audio.ctx ? `${(audio.ctx.sampleRate / 1000).toFixed(audio.ctx.sampleRate % 1000 === 0 ? 0 : 1)}kHz` : "48kHz";
    const pure = audio.pureBypass, pill = $("hero-signal-pill"), toggle = $("hero-pure-toggle"), host = $("hero-signal-chain");
    if (pill) { pill.classList.toggle("is-pure", pure); pill.setAttribute("aria-pressed", String(pure)); }
    setText("hero-signal-pill-text", pure ? `FLAC / OPUS → PURE → ${sr}` : "FLAC / OPUS → DSP → PURE");
    if (toggle) toggle.checked = pure;
    setText("hero-signal-verdict", pure ? `Pure Bypass Active: Bit-clean Web Audio routed directly to ${sr} output.` : `5-Node Photon Signal Path: 32-bit float Web Audio DSP active at ${sr}.`);
    if (!host) return;
    const nodes = [
      ["1. Source", "FLAC / OPUS / Web Audio PCM", pure ? "PURE" : "32-BIT FLOAT", pure ? "pure" : "active"],
      ["2. 10-Band EQ", `${audio.eqBands.filter(Boolean).length} tuned bands`, pure ? "BYPASSED" : "ACTIVE", pure ? "bypassed" : "active"],
      ["3. Spatial & Warmth", "Haas stage + tube curve", pure ? "BYPASSED" : "STUDIO READY", pure ? "bypassed" : "active"],
      ["4. Limiter & AutoMix", "Equal-power cos/sin decks", pure ? "BYPASSED" : "PROTECTED", pure ? "bypassed" : "active"],
      ["5. Audio Output", `Stereo ${sr} Destination`, pure ? "BIT-CLEAN" : "RUNNING", pure ? "pure" : "active"],
    ];
    host.replaceChildren(...nodes.map(([title, desc, status, mode]) => el("li", { class: `hero-signal-node${mode === "pure" ? " is-pure" : mode === "bypassed" ? " is-bypassed" : ""}` },
      el("span", { class: "hero-signal-node__title", text: title }), el("span", { class: "hero-signal-node__desc", text: desc }), el("span", { class: "hero-signal-node__status tabular", text: status }))));
  }

  const toggleHeroPureBypass = (force) => { audio.pureBypass = typeof force === "boolean" ? force : !audio.pureBypass; applyEqToGraph(); };

  function renderStageLyrics() {
    if (!stageSlot.host) return;
    const track = TRACKS[audio.trackIdx], showRom = stageRomanize ? stageRomanize.checked : true, frag = document.createDocumentFragment();
    setText("stage-lyrics-track", track.scriptLabel); stageSlot.rows = []; stageSlot.lastActive = -1;
    track.lyrics.forEach((line, idx) => {
      const primary = el("span", { class: "lyric-row__primary" }), words = S.buildKaraokeSpans(primary, line.text);
      const btn = el("button", {
        type: "button", class: `lyric-row${track.rtl ? " lyric-row--rtl" : ""}`, lang: track.lang, dataset: { lyricIdx: String(idx) },
        onClick: () => { audio.positionSec = line.t + 0.1; updateTimeUI(true); },
      }, primary, showRom && line.rom ? el("span", { class: "lyric-row__rom", text: line.rom }) : null);
      stageSlot.rows.push({ btn, words }); frag.appendChild(btn);
    });
    stageSlot.host.replaceChildren(frag); highlightActiveStageLyric(true);
  }

  function highlightActiveStageLyric(immediate = false, previewTimeSec = null) {
    if (!stageSlot.host || !stageSlot.rows.length) return;
    const track = TRACKS[audio.trackIdx], tPos = previewTimeSec !== null ? previewTimeSec : audio.positionSec;
    let ai = 0;
    for (let i = 0; i < track.lyrics.length; i += 1) if (tPos >= track.lyrics[i].t) ai = i;
    const startT = track.lyrics[ai].t, nextT = ai + 1 < track.lyrics.length ? track.lyrics[ai + 1].t : track.durationSec;
    S.syncKaraokeSlot(stageSlot, ai, Math.max(0.08, Math.min(1, (tPos - startT) / Math.max(0.6, nextT - startT))), immediate, 0.34, 1);
  }

  function updateTimeUI(immediate = false) {
    const track = TRACKS[audio.trackIdx], p = Math.max(0, Math.min(1, audio.positionSec / track.durationSec));
    setText("stage-elapsed", formatTime(audio.positionSec)); setText("stage-remaining", `−${formatTime(Math.max(0, track.durationSec - audio.positionSec))}`);
    if (stageScrubber) stageScrubber.value = String(Math.round(p * 1000));
    if (stageScrubberTrack) stageScrubberTrack.style.setProperty("--progress", p.toFixed(4));
    highlightActiveStageLyric(immediate);
  }

  const syncPlayButton = () => {
    const btn = $("btn-play");
    if (btn) { btn.classList.toggle("is-playing", audio.isPlaying); btn.setAttribute("aria-label", audio.isPlaying ? "Pause showcase audio" : "Play showcase audio"); }
    toggleCls("stage-cover-wrap", "is-playing", audio.isPlaying);
  };

  const syncTrackRadios = bindRadioGroup("[data-track-idx]", "trackIdx", (idx) => selectTrack(Number(idx), audio.isPlaying));

  function selectTrack(idx, keepPlayState = true, immediatePalette = false) {
    audio.trackIdx = (idx + TRACKS.length) % TRACKS.length; audio.positionSec = keepPlayState ? 0 : 13.5; audio.stepIndex = 0;
    const track = TRACKS[audio.trackIdx], titleEl = $("stage-title"), hasRom = Boolean(track.lyrics && track.lyrics.some((l) => l.rom));
    S.applyTrackAtmosphere(track, heroShaderEngine, immediatePalette);
    if (titleEl) { titleEl.textContent = track.title; titleEl.lang = track.lang; }
    setText("stage-artist", `${track.artist} · ${track.album}`); syncTrackRadios(audio.trackIdx);
    if (stageRomanize) { stageRomanize.checked = hasRom; const wrap = stageRomanize.closest(".ios-switch"); if (wrap) wrap.hidden = !hasRom; }
    renderStageLyrics(); updateTimeUI(true);
    if (!keepPlayState) { audio.isPlaying = false; syncPlayButton(); }
  }

  const syncEqPresets = bindRadioGroup("[data-eq-preset]", "eqPreset", (key) => {
    const preset = PRESET_MAP[key];
    if (!preset) return;
    audio.eqBands = [...preset];
    preset.forEach((v, i) => { const inp = $(`stage-eq-in-${i}`); if (inp) inp.value = String(v); setText(`stage-eq-db-${i}`, v > 0 ? `+${v}` : String(v)); });
    applyEqToGraph();
  });

  const eqBandsHost = $("stage-eq-bands");
  if (eqBandsHost) eqBandsHost.replaceChildren(...EQ_LABELS.map((label, i) => {
    const dbText = el("span", { class: "eq-col__db", id: `stage-eq-db-${i}`, text: "0" });
    return el("div", { class: "eq-col" }, dbText, el("div", { class: "eq-slider-track" }, el("input", {
      type: "range", class: "eq-slider", id: `stage-eq-in-${i}`, min: "-12", max: "12", step: "1", value: String(audio.eqBands[i]), attrs: { "aria-label": `${label} Hz gain in decibels` },
      onInput: (e) => { const v = Number(e.target.value); audio.eqBands[i] = v; dbText.textContent = v > 0 ? `+${v}` : String(v); syncEqPresets("__custom__"); applyEqToGraph(); },
    })), el("span", { class: "eq-col__freq", text: label }));
  }));

  /* ---- 4. Interactive 3-Platform Showcase & Multi-Script Karaoke Demo ---- */
  const PLATFORMS = {
    android: [
      "AGSL RuntimeShader Liquid Glass on Jetpack Compose & Media3",
      "Built for phones, foldables, and tablets with GPU-driven chromatic mesh backgrounds, 5-node Signal Path with 1-tap Pure Bypass, Android Auto, and home widgets.",
      ["AGSL RuntimeShader ambient canvas responds smoothly to real FFT playback energy while capping luminance for crisp legibility.", "Beat-matched AutoMix DJ transitions, 4-style Lyrics Poster PNG Studio, and Zero-Cloud Taste DNA run entirely on device.", "Streaming TTML karaoke lyrics with 6-script offline transliteration, Media3 background playback, and TalkBack support at 200% scale."],
      "Download Android APK", "https://github.com/muhib-karim/sitara/releases/latest",
      `<div class="mock-device mock-android-shots"><div class="mock-phone"><img src="screenshots/player_dark.png" alt="" width="270" height="585" loading="lazy"></div><div class="mock-phone mock-phone--offset"><img src="screenshots/lyrics_dark.png" alt="" width="270" height="585" loading="lazy"></div></div>`,
    ],
    desktop: [
      "SkSL RuntimeEffect Liquid Glass for macOS, Windows, and Linux",
      "Engineered for keyboard-first workstations with a zero-stutter mpv JSON-IPC audio engine, Spatial Soundstage DSP, 5-Node Signal Path, and 10-foot Living Cinema Mode.",
      ["Press Cmd+K or Ctrl+K anywhere to jump tracks, toggle Pure Bypass, launch Cinema Mode, or switch calibrated palettes.", "SkSL RuntimeEffect chromatic mesh flows continuously behind a three-pane Library, Live Lyrics, and Up Next workspace.", "Hosts Sitara Connect over your local Wi-Fi so Web Studio or Android can control desktop playback with a 6-digit PIN."],
      "Explore Desktop releases", "https://github.com/muhib-karim/sitara/releases",
      `<div class="mock-device mock-desktop"><div class="mock-desktop__top"><div class="mock-desktop__lights"><span></span><span></span><span></span></div><span>Sitara Desktop v3.0 · SkSL + mpv IPC</span></div><div class="mock-desktop__body"><div class="mock-desktop__side"><span>Now Playing</span><span>Signal Path</span><span>Library</span><span>Lyrics</span><span>Equalizer</span></div><div class="mock-desktop__palette"><div class="mock-desktop__cmd">Cmd+K · Jump anywhere</div><div class="mock-desktop__hit"><span>Toggle 1-Tap Pure Bypass</span><span>P</span></div><div class="mock-desktop__hit"><span>Open Living Cinema Mode</span><span>C</span></div><div class="mock-desktop__hit"><span>Export 4-Style Lyrics Poster</span><span>PNG</span></div></div></div></div>`,
    ],
    web: [
      "WebGL2 + Rust/WASM Web Studio PWA with Dual-Deck AutoMix",
      "Installable straight from Safari, Chrome, or Firefox with a WebGL2 fragment shader, Rust + WASM acceleration (61× search, 11× lyrics, 2.3× DSP), 5-node Signal Path, and Zero-Cloud Taste DNA.",
      ["Real WebGL2 fragment shader (with WebGL1 & Canvas 2D fallback) extracts 4 anti-muddy hues from embedded ID3 artwork.", "Zero-dependency Rust + WASM core accelerates 10k-track fuzzy search 61×, lyric lookups 11×, and FFT/LUFS DSP 2.3× with bit-exact JS fallback.", "Genuine 1-tap Pure Bypass, dual-deck equal-power AutoMix crossfade, local FLAC/MP3 playback, LRCLIB sync, and 1080p Poster PNG exports offline."],
      "Launch Web Studio", "studio/",
      `<div class="mock-device mock-web"><div class="mock-web__curve">${[46, 68, 82, 60, 74, 92, 76, 56, 66, 50].map((h) => `<span style="height:${h}%"></span>`).join("")}</div><div class="mock-web__row"><span>WebGL2 Shader · Rust/WASM Core · Pure Bypass</span><span>Dual-Deck AutoMix PWA</span></div></div>`,
    ],
  };

  function renderPlatform(key) {
    const p = PLATFORMS[key]; if (!p) return;
    const [heading, lead, bullets, ctaLabel, ctaHref, visual] = p, ul = $("platform-bullets"), cta = $("platform-action"), vis = $("platform-visual"), stg = $("platform-stage");
    setText("platform-heading", heading); setText("platform-lead", lead);
    if (ul) ul.replaceChildren(...bullets.map((text) => el("li", { text })));
    if (cta) { cta.textContent = ctaLabel; cta.href = ctaHref; }
    if (vis) vis.innerHTML = visual;
    if (stg) stg.setAttribute("aria-labelledby", `ptab-${key}`);
  }

  const SCRIPT_DEMOS = {
    en: ["en", false, "English · Streaming TTML & word-level enhanced LRC · Click any line to jump", [["Under a sky of crimson light and gold", ""], ["Every little star remembers your name", ""], ["And hums the chorus softly back tonight", ""]]],
    bn: ["bn", false, "বাংলা (Bangla) · Offline phonetic transliteration · Click any line to jump", [["মেঘলা আকাশে জমে থাকা সুর", "Meghla akashe jome thaka shur"], ["বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", "Brishti photay baje ochena nupur"], ["জানালার পাশে নীরব সন্ধ্যাতারা", "Janalar pashe nirob shondhyatara"]]],
    hi: ["hi", false, "हिन्दी (Hindi) · Offline Devanagari transliteration · Click any line to jump", [["रात के आँचल में जागा एक सितारा", "Raat ke aanchal mein jaaga ek sitara"], ["धीमे सुरों में बहे संगीत का किनारा", "Dheeme suron mein bahe sangeet ka kinara"], ["हर धुन सुनाए नई रोशनी की कहानी", "Har dhun sunaaye nayi roshni ki kahaani"]]],
    ur: ["ur", true, "اردو (Urdu RTL) · Right-aligned shaping + offline transliteration · Click any line to jump", [["شام کے سائے میں چمکا ایک ستارہ", "Shaam ke saaye mein chamka ek sitara"], ["خاموش رات میں گونجا ساز تمہارا", "Khamosh raat mein goonja saaz tumhara"], ["تاروں کے مدار میں بہتی ہے صدا", "Taaron ke madaar mein behti hai sadaa"]]],
    ja: ["ja", false, "日本語 (Japanese) · Offline Romaji sing-along · Click any line to jump", [["星空 の 軌道 を なぞる 静かな ビート", "Hoshizora no kidou o nazoru shizuka na biito"], ["港 の 灯り が リズム に 揺れて いる", "Minato no akari ga rizumu ni yurete iru"], ["朝焼け まで 続く 僕ら の オービット", "Asayake made tsuzuku bokura no oobitto"]]],
  };

  const karaokeLinesHost = $("karaoke-lines"), demoRomanize = $("demo-romanize");
  let demoScript = "en", demoActiveLine = 1, demoWordCursor = 2, demoRunning = !isReducedMotion(), demoTimer = null;

  function renderKaraokeDemo() {
    if (!karaokeLinesHost) return;
    const [lang, rtl, meta, lines] = SCRIPT_DEMOS[demoScript], showRom = demoRomanize ? demoRomanize.checked : true;
    setText("karaoke-meta", meta);
    karaokeLinesHost.replaceChildren(...lines.map(([text, rom], li) => el("button", {
      type: "button", class: `k-line${rtl ? " k-line--rtl" : ""}${li === demoActiveLine ? " is-active" : ""}`, lang,
      onClick: () => { demoActiveLine = li; demoWordCursor = 0; renderKaraokeDemo(); },
    }, el("span", { class: "k-line__text" }, ...text.split(/\s+/).map((w, wi) => el("span", { class: `k-word${li === demoActiveLine ? (wi < demoWordCursor ? " is-sung" : wi === demoWordCursor ? " is-current" : "") : ""}`, text: w }))), showRom && rom ? el("span", { class: "k-line__rom", text: rom }) : null)));
  }

  function syncDemoTimer() {
    if (demoTimer) { clearInterval(demoTimer); demoTimer = null; }
    setText("demo-sweep-toggle", demoRunning ? "Pause sweep" : "Play sweep");
    if (demoRunning && !isReducedMotion()) demoTimer = setInterval(() => {
      const lines = SCRIPT_DEMOS[demoScript][3];
      if (++demoWordCursor >= lines[demoActiveLine][0].split(/\s+/).length) { demoWordCursor = 0; demoActiveLine = (demoActiveLine + 1) % lines.length; }
      renderKaraokeDemo();
    }, 520);
  }

  /* ---- 5. Verified App Screenshots Filmstrip & Declarative Event Wiring ---- */
  const SHOTS = {
    dark: [
      ["player_dark.png", "Now Playing", "Now Playing screen with artwork-tinted backdrop, Liquid Glass controls, and continuous scrubber"],
      ["lyrics_dark.png", "Karaoke Lyrics", "Synced lyrics view with luminous active stanza and depth context"],
      ["equaliser_dark.png", "10-Band Equalizer", "Built-in ten-band equalizer with tuned presets and vertical faders"],
      ["automix_dark.png", "Automix", "Now Playing during an Automix beat-matched transition showing tempo and bars"],
      ["home_dark.png", "Home", "Sitara Home screen in dark mode with album shelves and floating glass dock"],
      ["stats_dark.png", "Listening Stats", "Weekly listening stats with listening hours chart and top songs"],
      ["palette_indigo_ink_dark.png", "Indigo Ink Palette", "Home screen styled with the Indigo Ink violet palette"],
      ["library_bn_device.png", "বাংলা Library", "Library screen running in Bangla on Android"],
      ["album_rtl_dark.png", "Right-to-Left Layout", "Album detail page mirrored cleanly for right-to-left scripts"],
    ],
    light: [
      ["home_light.png", "Home Light", "Sitara Home screen in crisp light mode"],
      ["player_light.png", "Player Stage", "Immersive dark player stage opened from light theme"],
      ["lyrics_light.png", "Lyrics Stage", "Synced lyrics view in Sitara"],
      ["library_light.png", "Library Light", "Library screen with pinned Liked Songs and Downloads in light mode"],
      ["search_light.png", "Search Light", "Search screen with recent queries and mood tiles in light mode"],
      ["downloads_light.png", "Downloads Light", "Offline downloads management in light mode"],
      ["settings_light.png", "Settings Light", "Appearance settings with live preview in light mode"],
    ],
  };

  const shotsRail = $("shots-rail"), scrollBehavior = () => (isReducedMotion() ? "auto" : "smooth");
  function renderShots(mode) {
    if (!shotsRail) return;
    shotsRail.replaceChildren(...(SHOTS[mode] || SHOTS.dark).map(([file, label, alt]) => el("div", { class: "shot-item" }, el("figure", null, el("div", { class: "shot-frame" }, el("img", { src: `screenshots/${file}`, alt, width: 270, height: 585, loading: "lazy", decoding: "async" })), el("figcaption", { text: label })))));
    shotsRail.scrollTo({ left: 0, behavior: scrollBehavior() });
  }

  bindClicks([
    ["hero-signal-pill", () => toggleHeroPureBypass()],
    ["btn-play", async () => { ensureAudioGraph(); if (audio.ctx && audio.ctx.state === "suspended") await audio.ctx.resume(); audio.isPlaying = !audio.isPlaying; audio.lastTickAt = performance.now(); audio.lastStepAt = 0; syncPlayButton(); renderHeroSignalChain(); }],
    ["btn-prev", () => selectTrack(audio.trackIdx - 1)], ["btn-next", () => selectTrack(audio.trackIdx + 1)],
    ["demo-sweep-toggle", () => { demoRunning = !demoRunning; syncDemoTimer(); }],
    ["shots-prev", () => shotsRail && shotsRail.scrollBy({ left: -320, behavior: scrollBehavior() })],
    ["shots-next", () => shotsRail && shotsRail.scrollBy({ left: 320, behavior: scrollBehavior() })],
  ]);
  bindChanges([["hero-pure-toggle", (t) => toggleHeroPureBypass(t.checked)], ["stage-romanize", renderStageLyrics], ["demo-romanize", renderKaraokeDemo]]);
  bindRange("stage-scrubber", (t) => { audio.positionSec = (Number(t.value) / 1000) * TRACKS[audio.trackIdx].durationSec; updateTimeUI(); });
  bindRadioGroup("[data-stage-tab]", "stageTab", (target) => ["playing", "eq", "signal"].forEach((id) => setHidden(`panel-${id}`, id !== target)), "aria-selected");
  bindRadioGroup("[data-platform-tab]", "platformTab", renderPlatform, "aria-selected");
  bindRadioGroup("[data-script]", "script", (s) => { demoScript = s; demoActiveLine = 0; demoWordCursor = 1; renderKaraokeDemo(); });
  bindRadioGroup("[data-shots-mode]", "shotsMode", renderShots);

  /* ---- 6. Boot & 60fps Animation / WebGL2 Shader Loop ---- */
  renderPlatform("android"); renderKaraokeDemo(); syncDemoTimer(); renderShots("dark");
  selectTrack(0, false, true); renderHeroSignalChain();

  let rafId = 0;
  function frame(nowMs) {
    const timeSec = nowMs * 0.001, track = TRACKS[audio.trackIdx];
    if (audio.isPlaying) {
      const dt = audio.lastTickAt ? Math.min(0.25, (nowMs - audio.lastTickAt) / 1000) : 0;
      audio.lastTickAt = nowMs; audio.positionSec += dt;
      if (audio.positionSec >= track.durationSec) selectTrack(audio.trackIdx + 1, true);
      if (!audio.lastStepAt || nowMs - audio.lastStepAt >= (60 / track.bpm / 2) * 1000) { audio.lastStepAt = nowMs; S.triggerSynthStep(audio.ctx, audio.masterGain, track, audio.stepIndex++, 1, 1.05); }
      updateTimeUI();
    } else if (!isReducedMotion()) {
      const startLine = track.lyrics.find((l, i) => audio.positionSec >= l.t && (!track.lyrics[i + 1] || audio.positionSec < track.lyrics[i + 1].t)) || track.lyrics[0];
      highlightActiveStageLyric(false, startLine.t + ((timeSec * 1.4) % 9.5));
    }
    let energy = 0;
    if (audio.isPlaying && audio.analyser && audio.freqData) {
      audio.analyser.getByteFrequencyData(audio.freqData);
      for (let i = 0; i < 16; i += 1) energy += audio.freqData[i];
      energy /= 16 * 255;
    }
    if (heroShaderEngine) heroShaderEngine.render(nowMs, energy);
    drawHeroBackdrop(timeSec, energy);
    if (coverCtx && coverCanvas) S.drawProceduralCover(coverCtx, 0, 0, coverCanvas.width, track.palette, energy, audio.isPlaying && !isReducedMotion() ? Math.sin(timeSec * 0.45) * 0.06 : 0);
    rafId = requestAnimationFrame(frame);
  }
  rafId = requestAnimationFrame(frame);
  window.addEventListener("beforeunload", () => { if (rafId) cancelAnimationFrame(rafId); if (demoTimer) clearInterval(demoTimer); if (heroShaderEngine) heroShaderEngine.dispose(); });
})();
