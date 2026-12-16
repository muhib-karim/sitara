/* Sitara v5.0 Homepage Controller: Workbench Audio, AutoEQ Curve, Screenshots, Script Lab, Platforms & Comparison */
(() => {
  "use strict";
  const S = window.SitaraShared;
  if (!S) return;
  const { $, $$, el, setText, setHidden, bindClick, bindClicks, bindChange, bindEv, renderSeg, fillSelect, buildEqBands, renderSignalList, formatTime, transliterateText, SHOWCASE_TRACKS, EQ_PRESETS, AUTOEQ_PROFILES, drawProceduralCover, applyTrackAtmosphere, buildLyricRows, stepLyricSlots, createEqFilters, createLimiter, triggerSynthStep } = S;

  const SHOTS = [
    { id: "desktop-home", title: "Desktop Home Stage", kind: "Desktop · 2880×1800", dark: "screenshots/desktop_home_stage.png", light: "screenshots/home_light.png", wide: true },
    { id: "desktop-cinema", title: "Desktop Cinema Mode", kind: "Desktop · SkSL Aurora", dark: "screenshots/desktop_cinema_lyrics.png", light: "screenshots/lyrics_light.png", wide: true },
    { id: "desktop-signal", title: "Signal Path & Equalizer", kind: "Desktop · lavfi DSP", dark: "screenshots/desktop_signal_path.png", light: "screenshots/equaliser_dark.png", wide: true },
    { id: "desktop-poster", title: "Editorial Poster Studio", kind: "Desktop · Skia Export", dark: "screenshots/desktop_poster_studio.png", light: "screenshots/lyric_card_vinyl_dark.png", wide: true },
    { id: "desktop-dna", title: "Taste DNA Telemetry", kind: "Desktop · 24h Matrix", dark: "screenshots/desktop_taste_dna.png", light: "screenshots/stats_dark.png", wide: true },
    { id: "android-player", title: "Android Liquid Player", kind: "Android · Compose + AGSL", dark: "screenshots/player_dark.png", light: "screenshots/player_light.png", wide: false },
    { id: "android-lyrics", title: "Multilingual Karaoke", kind: "Android · Word Sweep", dark: "screenshots/lyrics_dark.png", light: "screenshots/lyrics_light.png", wide: false },
    { id: "android-automix", title: "Camelot AutoMix Deck", kind: "Android · Dual Deck", dark: "screenshots/automix_dark.png", light: "screenshots/library_light.png", wide: false },
  ];

  const PLATFORMS = {
    android: {
      heading: "Material Liquid Glass built on C++ Oboe and JNI.",
      lead: "Native 10-band biquad EQ, AutoEQ headphone profiles, Pure bit-exact toggle, AGSL shaders, and offline YouTube + local FLAC library parity.",
      bullets: [
        "C++ NEON / biquad DSP pipeline with zero-allocation AudioTrack & Oboe ring buffers",
        "Six-script offline transliteration (Bangla, Hindi, Urdu RTL, Japanese, Korean, Cyrillic)",
        "Camelot harmonic AutoMix, SponsorBlock auto-skip, and 4 editorial poster themes",
      ],
      actionLabel: "Download Android APK",
      actionHref: "https://github.com/muhib-karim/sitara/releases/latest",
      shot: "screenshots/player_dark.png",
      caption: "Android player with AGSL artwork mesh and word-by-word karaoke sweep",
    },
    desktop: {
      heading: "Skiko Metal, Vulkan, and DirectX stage for macOS, Windows, and Linux.",
      lead: "Native Compose Multiplatform desktop client with mpv JSON-IPC audio, 12-band equalizer, AutoEQ, SponsorBlock skip, and Discord Rich Presence.",
      bullets: [
        "Real-time SkSL multi-chromatic aurora background reacting to spectrum energy",
        "Zero-overhead mpv IPC socket and Windows named pipe telemetry (time-pos, duration, lavfi)",
        "1080×1350 and 1080×1920 Skia poster exporter with grain, glass refraction, and Starlight Gold seal",
      ],
      actionLabel: "Get Desktop Builds",
      actionHref: "https://github.com/muhib-karim/sitara/releases/latest",
      shot: "screenshots/desktop_home_stage.png",
      caption: "Desktop multi-pane stage with optical glass containment and live spectrum",
    },
    web: {
      heading: "Installable Web Studio PWA running live in WebGL2 and Rust WASM.",
      lead: "Bring local audio files or test the multi-language synthesizer directly in the browser with Signal Path audit, AutoEQ, and LAN Jam Connect.",
      bullets: [
        "Pre-warmed Rust WebAssembly LRC/TTML parser, transliterator, and WasmLibraryIndex search",
        "WebAudio 10-band BiquadFilterNode graph + AutoEQ profiles + crossfeed and Pure bypass",
        "Floating Liquid Glass Cinema HUD with 60 fps harmonic WebGL2 shader atmosphere",
      ],
      actionLabel: "Launch Web Studio",
      actionHref: "studio/",
      shot: "screenshots/web_studio_cinema.png",
      caption: "Web Studio Cinema mode driven by live WebGL2 atmosphere shaders",
    },
    rust: {
      heading: "Zero-copy Rust sitara-core shared across Android JNI and WebAssembly.",
      lead: "Single memory-safe core powering fuzzy multi-field search, LRC/TTML parsing, OKLCH palette extraction, and FFT telemetry.",
      bullets: [
        "Pre-built WasmLibraryIndex ranks thousands of tracks in microseconds",
        "Perceptual OKLCH color clustering extracts four harmonic aurora swatches per sleeve",
        "Identical Rust algorithms compile cleanly to ARM64 JNI (.so) and wasm32-unknown-unknown",
      ],
      actionLabel: "Inspect in Web Studio",
      actionHref: "studio/",
      shot: "screenshots/desktop_taste_dna.png",
      caption: "Rust OKLCH and FFT telemetry powering Taste DNA and Cinema aurora",
    },
    dsp: {
      heading: "Transparent Signal Path with Pure Mode bypass and AutoEQ curves.",
      lead: "Verify sample rate, channel depth, equalizer summation, AutoEQ compensation, and true-peak limiter headroom at any moment.",
      bullets: [
        "Pure Mode collapses non-essential coloration while keeping safe replay-gain normalization",
        "10 built-in AutoEQ headphone targets from Harman Over-Ear 2019 to Moondrop Blessing 3",
        "SponsorBlock segment timelines skip intros, outros, and sponsor reads seamlessly",
      ],
      actionLabel: "Open Equalizer Lab",
      actionHref: "studio/",
      shot: "screenshots/desktop_signal_path.png",
      caption: "Signal Path inspector verifying stage latency and Pure bit-exact state",
    },
  };

  const CRAFT = [
    ["12 Editorial Cover Styles", "Generative geometric sleeves key each album's OKLCH palette when artwork is offline."],
    ["Pure Bit-Exact Bypass", "One click strips EQ, AutoEQ, and stereo crossfeed for uncolored reference playback."],
    ["Offline Script Transliteration", "Read Bangla, Hindi, Urdu RTL, Japanese, Korean, and Cyrillic phonetics without network calls."],
    ["SponsorBlock Timelines", "Optional community markers skip non-music intros, outros, and sponsor segments automatically."],
    ["Editorial Poster Export", "Render crisp 4:5 and 9:16 Skia and Canvas posters from any lyric line in seconds."],
    ["Honest Audio Telemetry", "Displays exact container, sample rate, DSP route, and headroom without upscaling myths."],
  ];

  const COMPARE_ROWS = [
    ["Platforms", "Android, macOS, Win, Linux, Web PWA", "Android", "Android", "Android, iOS", "All major", "All major", "All major"],
    ["10-Band EQ + AutoEQ", "Yes (C++ / lavfi / WebAudio + AutoEQ)", "Basic EQ", "System EQ", "Basic EQ", "5/6-band preset", "No built-in EQ", "System preset"],
    ["Pure Bit-Exact Bypass", "Yes (live Signal Path verify)", "No", "No", "No", "No", "Bit-perfect USB", "No"],
    ["6-Script Offline Karaoke", "Yes (Rust WASM + word sweep)", "No", "Synced LRC only", "Synced LRC", "Synced line only", "Line lyrics", "Syllable online"],
    ["Editorial Poster Export", "4 high-DPI themes (Skia / Canvas)", "No", "Basic card", "No", "Basic share", "Basic share", "No"],
    ["Audio Source Truth", "Local FLAC/ALAC lossless + standard AAC/Opus YT", "Local lossless", "YT standard streams", "Local + YT standard", "Lossy Vorbis/AAC", "FLAC/HiRes paid", "ALAC/Lossless paid"],
    ["License & Telemetry", "GPL-3.0 open source, zero trackers", "Proprietary", "GPL-3.0", "Open source", "Closed + ad tracking", "Closed", "Closed"],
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
    demoTrackIdx: 1,
    demoRomanize: true,
    demoSweep: true,
    demoPos: 16.4,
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

  function applyEqAudio() {
    const eff = effectiveBands();
    if (state.eqFilters.length) {
      state.eqFilters.forEach((f, i) => f.gain.setTargetAtTime(eff[i] || 0, state.audioCtx.currentTime, 0.025));
    }
    drawEqCurve();
    const maxAbs = Math.max(...eff.map(Math.abs));
    const presetLabel = EQ_PRESETS.find((p) => p.id === state.eqPreset)?.en || "Custom";
    const aeLabel = state.autoEqId === "off" ? "" : ` + ${curAutoEq().label.split(" ")[0]}`;
    setText("stage-eq-readout", state.pureMode ? "Pure Direct · 0.0 dB" : `${presetLabel}${aeLabel} · ±${maxAbs.toFixed(1)} dB`);
  }

  function drawEqCurve() {
    const canvas = $("stage-eq-curve");
    if (!canvas) return;
    const ctx = canvas.getContext("2d"), w = canvas.width, h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    const midY = h * 0.5;
    ctx.strokeStyle = "rgba(128,128,140,0.22)";
    ctx.lineWidth = 1;
    ctx.beginPath(); ctx.moveTo(16, midY); ctx.lineTo(w - 16, midY); ctx.stroke();

    const eff = effectiveBands();
    const pts = eff.map((db, i) => ({
      x: 24 + (i / 9) * (w - 48),
      y: midY - (db / 12) * (h * 0.38),
    }));
    const accent = getComputedStyle(document.documentElement).getPropertyValue("--accent-bright").trim() || "#F5B841";
    ctx.beginPath();
    ctx.moveTo(pts[0].x, pts[0].y);
    for (let i = 0; i < pts.length - 1; i += 1) {
      const mx = (pts[i].x + pts[i + 1].x) * 0.5;
      const my = (pts[i].y + pts[i + 1].y) * 0.5;
      ctx.quadraticCurveTo(pts[i].x, pts[i].y, mx, my);
    }
    ctx.lineTo(pts[pts.length - 1].x, pts[pts.length - 1].y);
    ctx.strokeStyle = state.pureMode ? "#2DD4BF" : accent;
    ctx.lineWidth = 2.6;
    ctx.stroke();

    for (const p of pts) {
      ctx.beginPath(); ctx.arc(p.x, p.y, 3.6, 0, Math.PI * 2);
      ctx.fillStyle = state.pureMode ? "#2DD4BF" : "#FFF8DF";
      ctx.fill();
    }
  }

  function renderSignalPanel() {
    const pure = state.pureMode;
    const tr = curTrack();
    $("hero-signal-pill")?.classList.toggle("is-pure", pure);
    const ae = curAutoEq();
    setText("hero-signal-pill-text", pure ? "Pure Direct · 48 kHz" : `${tr.formatLabel} · ${ae.id === "off" ? "DSP" : ae.label.split(" ")[0]}`);
    setText("hero-signal-verdict", pure ? "Pure direct path active" : "Sitara DSP + AutoEQ active");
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
    gain.gain.value = 0.55;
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
    state.trackIdx = ((idx % SHOWCASE_TRACKS.length) + SHOWCASE_TRACKS.length) % SHOWCASE_TRACKS.length;
    const tr = curTrack();
    state.position = Math.min(startPos, Math.max(0, tr.durationSec - 1));
    $$(".track-pill").forEach((b) => b.classList.toggle("is-active", Number(b.dataset.trackIdx) === state.trackIdx));
    setText("stage-title", tr.title);
    setText("stage-artist", `${tr.artist} · ${tr.album}`);
    setText("stage-lyrics-track", tr.scriptLabel);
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
    buildLyricRows(wbSlot, tr, "lyric-row", state.romanize, transliterateText, (line) => {
      state.position = line.t;
      syncPlaybackUi(true);
    });
    renderSignalPanel();
    syncPlaybackUi(true);
    drawCover(0.14);
  }

  function drawCover(energy = 0.12) {
    if (!coverCtx) return;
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
    setText("stage-remaining", `-${formatTime(Math.max(0, tr.durationSec - state.position))}`);
    $("btn-play")?.classList.toggle("is-playing", state.isPlaying);
    stepLyricSlots([wbSlot], tr, state.position, immediate, 0.36, 1, 0.06);
  }

  function renderShots() {
    const rail = $("shots-rail");
    if (!rail) return;
    rail.replaceChildren(...SHOTS.map((sh) => el("article", { class: `shot-card ${sh.wide ? "shot-card--wide" : "shot-card--phone"}` },
      el("img", { src: state.shotTheme === "light" ? sh.light : sh.dark, alt: `${sh.title} screenshot`, loading: "lazy" }),
      el("div", { class: "shot-card__meta" },
        el("span", { class: "shot-card__title", text: sh.title }),
        el("span", { class: "shot-card__kind", text: sh.kind }),
      ),
    )));
  }

  function loadDemoScript(idx) {
    state.demoTrackIdx = idx;
    const tr = SHOWCASE_TRACKS[idx] || SHOWCASE_TRACKS[1];
    state.demoPos = tr.lyrics[1]?.t ? tr.lyrics[1].t + 1.2 : 2;
    renderSeg("script-selector", SHOWCASE_TRACKS.slice(0, 4).map((t, i) => [
      String(i),
      t.lang === "en" ? "English" : t.lang === "bn" ? "বাংলা" : t.lang === "ur" ? "اردو" : "日本語",
    ]), "demo-lang", String(idx), "radio", (v) => loadDemoScript(Number(v)));
    buildLyricRows(demoSlot, tr, "d-lyric", state.demoRomanize, transliterateText, (line) => {
      state.demoPos = line.t + 0.4;
      stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0);
    });
    const backend = window.SitaraCore?.getBackend?.() || "js";
    setText("karaoke-meta", `${tr.scriptLabel} · ${tr.lyricsSource} · Transliterator: ${backend}`);
    stepLyricSlots([demoSlot], tr, state.demoPos, true, 0.42, 0);
  }

  function renderPlatform(key) {
    state.activePlatform = key;
    const p = PLATFORMS[key] || PLATFORMS.android;
    $$(".platform-tab").forEach((b) => {
      const on = b.dataset.platform === key;
      b.classList.toggle("is-active", on);
      b.setAttribute("aria-selected", String(on));
    });
    setText("platform-heading", p.heading);
    setText("platform-lead", p.lead);
    $("platform-bullets")?.replaceChildren(...p.bullets.map((txt) => el("li", { text: txt })));
    const act = $("platform-action");
    if (act) {
      act.textContent = p.actionLabel;
      act.href = p.actionHref;
      if (p.actionHref.startsWith("http")) { act.target = "_blank"; act.rel = "noopener"; }
      else { act.removeAttribute("target"); act.removeAttribute("rel"); }
    }
    $("platform-visual")?.replaceChildren(
      el("img", { src: p.shot, alt: p.caption, loading: "lazy" }),
      el("p", { class: "platform-visual__caption", text: p.caption }),
    );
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
    if (tab === "eq") drawEqCurve();
  }

  function frame(now) {
    const dt = Math.min(0.1, (now - state.lastRaf) / 1000);
    state.lastRaf = now;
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
      drawCover(energy);
    }
    if (state.demoSweep) {
      const dtr = SHOWCASE_TRACKS[state.demoTrackIdx] || SHOWCASE_TRACKS[1];
      const maxT = (dtr.lyrics[dtr.lyrics.length - 1]?.t || 80) + 10;
      state.demoPos += dt * 1.15;
      if (state.demoPos > maxT) state.demoPos = 0;
      stepLyricSlots([demoSlot], dtr, state.demoPos, false, 0.42, 0, 0.08);
    }
    shaderEngine?.render(now, energy);
    requestAnimationFrame(frame);
  }

  function init() {
    bindClicks([
      ["home-theme-toggle", () => {
        const next = document.documentElement.dataset.theme === "light" ? "dark" : "light";
        document.documentElement.dataset.theme = next;
        shaderEngine?.setLightMode(next === "light");
        drawEqCurve();
      }],
      ["nav-toggle", () => {
        const nav = $("primary-nav");
        const open = nav.classList.toggle("is-open");
        $("nav-toggle")?.setAttribute("aria-expanded", String(open));
      }],
      ["hero-signal-pill", () => setWbTab("signal")],
      ["btn-play", () => { ensureAudio(); state.isPlaying = !state.isPlaying; syncPlaybackUi(true); }],
      ["btn-prev", () => loadTrack(state.trackIdx - 1, 0)],
      ["btn-next", () => loadTrack(state.trackIdx + 1, 0)],
      ["shots-prev", () => $("shots-rail")?.scrollBy({ left: -360, behavior: "smooth" })],
      ["shots-next", () => $("shots-rail")?.scrollBy({ left: 360, behavior: "smooth" })],
      ["demo-sweep-toggle", () => {
        state.demoSweep = !state.demoSweep;
        setText("demo-sweep-toggle", state.demoSweep ? "Pause sweep" : "Resume sweep");
      }],
    ]);

    $$("#tab-playing, #tab-eq, #tab-signal").forEach((b) => b.addEventListener("click", () => setWbTab(b.dataset.tab)));
    $$(".track-pill").forEach((b) => b.addEventListener("click", () => loadTrack(Number(b.dataset.trackIdx), 0)));
    $$("#shots-theme .segmented__item").forEach((b) => b.addEventListener("click", () => {
      state.shotTheme = b.dataset.themeShot;
      $$("#shots-theme .segmented__item").forEach((x) => x.classList.toggle("is-active", x === b));
      renderShots();
    }));
    $$(".platform-tab").forEach((b) => b.addEventListener("click", () => renderPlatform(b.dataset.platform)));

    bindEv("stage-scrubber", "input", (t) => { state.position = Number(t.value); syncPlaybackUi(true); });
    bindChange("stage-romanize", (t) => { state.romanize = t.checked; loadTrack(state.trackIdx, state.position); });
    bindChange("hero-pure-toggle", (t) => { state.pureMode = t.checked; applyEqAudio(); renderSignalPanel(); });
    bindChange("stage-autoeq", (t) => { state.autoEqId = t.value; applyEqAudio(); renderSignalPanel(); });
    bindChange("demo-romanize", (t) => { state.demoRomanize = t.checked; loadDemoScript(state.demoTrackIdx); });

    renderSeg("stage-eq-presets", EQ_PRESETS.slice(0, 6).map((p) => [p.id, p.en]), "eq-preset", state.eqPreset, "radio", (id) => {
      state.eqPreset = id;
      const preset = EQ_PRESETS.find((p) => p.id === id);
      if (preset) {
        state.eqBands = [...preset.bands];
        state.eqBands.forEach((v, i) => {
          const inp = $(`hero-eq-${i}`);
          if (inp) inp.value = String(v);
          setText(`hero-db-${i}`, v > 0 ? `+${v}` : String(v));
        });
      }
      applyEqAudio();
    });
    fillSelect("stage-autoeq", AUTOEQ_PROFILES.map((p) => [p.id, p.label]), state.autoEqId);
    buildEqBands("stage-eq-bands", { col: "eq-fader-col", db: "eq-fader-db tabular", dbId: "hero-db", wrap: "eq-fader-wrap", inId: "hero-eq", hz: "eq-fader-hz tabular" }, state.eqBands, (i, v) => {
      state.eqPreset = "custom";
      state.eqBands[i] = v;
      setText(`hero-db-${i}`, v > 0 ? `+${v}` : String(v));
      applyEqAudio();
    });

    $("craft-list")?.replaceChildren(...CRAFT.map(([t, c]) => el("li", { class: "craft-item" },
      el("h3", { class: "craft-item__title", text: t }),
      el("p", { class: "craft-item__copy", text: c }),
    )));
    $("compare-tbody")?.replaceChildren(...COMPARE_ROWS.map((row) => el("tr", {},
      ...row.map((cell, i) => el(i === 0 ? "th" : "td", { class: i === 1 ? "is-sitara" : "", text: cell })),
    )));

    window.addEventListener("resize", () => shaderEngine?.resize());
    renderShots();
    loadTrack(0, 13.5);
    applyEqAudio();
    loadDemoScript(1);
    renderPlatform("android");

    window.SitaraCore?.initWasm?.().then(() => {
      renderSignalPanel();
      loadDemoScript(state.demoTrackIdx);
    }).catch(() => {});

    requestAnimationFrame(frame);
  }

  init();
})();
