/* Sitara v4.0 NOVA Homepage Runtime */
(() => {
  "use strict";

  const S = window.SitaraShared;
  const { $, $$, el, setText, setHidden, toggleCls, bindClicks, bindChanges, bindRange, bindRadioGroup, renderSeg, buildEqBands, formatTime, isReducedMotion } = S;
  const TRACKS = S.SHOWCASE_TRACKS;
  const PRESET_MAP = Object.fromEntries(S.EQ_PRESETS.filter((p) => ["flat", "bass", "vocal", "electronic", "late-night"].includes(p.id)).map((p) => [p.id.replace("-", ""), p.bands]));
  const audio = { ctx: null, masterGain: null, pureGain: null, dspSendGain: null, preampGain: null, filters: [], limiter: null, outGain: null, analyser: null, freqData: null, isPlaying: false, pureBypass: false, trackIdx: 0, positionSec: 12, stepIndex: 0, lastStepAt: 0, lastTickAt: 0, eqBands: [...PRESET_MAP.flat] };

  function ensureAudioGraph() {
    if (audio.ctx) return; const AudioCtx = window.AudioContext || window.webkitAudioContext; if (!AudioCtx) return;
    const ctx = new AudioCtx(), masterGain = ctx.createGain(), outGain = ctx.createGain(); masterGain.gain.value = 0.42;
    const core = S.createDspCore(ctx, masterGain, outGain, audio.eqBands, audio.pureBypass, 128, -3);
    core.eqTail.connect(core.limiter).connect(outGain).connect(core.analyser).connect(ctx.destination);
    Object.assign(audio, { ctx, masterGain, pureGain: core.pureGain, dspSendGain: core.dspSendGain, preampGain: core.preamp, filters: core.filters, limiter: core.limiter, outGain, analyser: core.analyser, freqData: new Uint8Array(core.analyser.frequencyBinCount) });
    applyEqToGraph();
  }
  function applyEqToGraph() {
    const preampDb = -Math.max(0, ...audio.eqBands);
    setText("stage-eq-readout", audio.pureBypass ? "Pure Bypass active · EQ bypassed" : `Preamp ${preampDb} dB · Limiter active`);
    if (audio.ctx) {
      const now = audio.ctx.currentTime;
      audio.pureGain.gain.setTargetAtTime(audio.pureBypass ? 1 : 0, now, 0.02); audio.dspSendGain.gain.setTargetAtTime(audio.pureBypass ? 0 : 1, now, 0.02);
      audio.preampGain.gain.setTargetAtTime(Math.pow(10, preampDb / 20), now, 0.03); audio.filters.forEach((f, i) => f.gain.setTargetAtTime(audio.eqBands[i], now, 0.03));
    }
    renderHeroSignalChain();
  }

  let isLight = false;
  const heroShaderEngine = $("hero-shader-canvas") && window.SitaraShader ? new window.SitaraShader.AmbientShaderEngine($("hero-shader-canvas")) : null;
  const heroCanvas = $("hero-canvas"), heroCtx = heroCanvas?.getContext("2d"), coverCanvas = $("stage-cover"), coverCtx = coverCanvas?.getContext("2d");
  const stars = Array.from({ length: 36 }, (_, i) => ({ x: ((i * 73.13) % 100) / 100, y: ((i * 41.79) % 100) / 100, r: 0.7 + ((i * 17) % 10) * 0.12, phase: i * 0.9 }));

  function syncHomeTheme() {
    const mat = new URLSearchParams(window.location.search).get("material") || document.documentElement.dataset.material || "glass";
    document.documentElement.dataset.theme = isLight ? "light" : "dark";
    if (["glass", "minimal", "oled"].includes(mat)) { document.documentElement.dataset.material = mat; heroShaderEngine?.setAmoled(mat === "oled"); }
    heroShaderEngine?.setLightMode(isLight); $("meta-theme-color")?.setAttribute("content", isLight ? "#FAF9F7" : "#090A0D");
    const btn = $("home-theme-toggle"); if (btn) { btn.textContent = isLight ? "Dark" : "Light"; btn.setAttribute("aria-pressed", String(isLight)); }
  }
  const syncHeaderScroll = () => toggleCls("site-header", "is-scrolled", window.scrollY > 18);
  window.addEventListener("scroll", syncHeaderScroll, { passive: true }); syncHeaderScroll();
  if ($("nav-toggle") && $("primary-nav")) {
    $("nav-toggle").addEventListener("click", () => $("nav-toggle").setAttribute("aria-expanded", String($("primary-nav").classList.toggle("is-open"))));
    $$("a", $("primary-nav")).forEach((l) => l.addEventListener("click", () => { $("primary-nav").classList.remove("is-open"); $("nav-toggle").setAttribute("aria-expanded", "false"); }));
  }

  function resizeHeroCanvases() {
    heroShaderEngine?.resize(); if (!heroCanvas || !heroCtx) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2), r = heroCanvas.getBoundingClientRect();
    heroCanvas.width = Math.max(1, Math.floor(r.width * dpr)); heroCanvas.height = Math.max(1, Math.floor(r.height * dpr)); heroCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }
  window.addEventListener("resize", resizeHeroCanvases); resizeHeroCanvases();
  function drawHeroBackdrop(timeSec, energy) {
    if (!heroCanvas || !heroCtx) return;
    const w = heroCanvas.clientWidth, h = heroCanvas.clientHeight, red = isReducedMotion(), ink = isLight ? "18, 20, 26" : "255, 250, 245";
    heroCtx.clearRect(0, 0, w, h);
    for (const s of stars) { heroCtx.fillStyle = `rgba(${ink}, ${(red ? 0.16 : 0.1 + 0.14 * Math.sin(timeSec * 0.65 + s.phase) + energy * 0.14).toFixed(3)})`; heroCtx.beginPath(); heroCtx.arc(s.x * w, s.y * h, s.r, 0, Math.PI * 2); heroCtx.fill(); }
    heroCtx.save(); heroCtx.translate(w * 0.5, Math.min(h * 0.26, 230)); heroCtx.rotate((-20 * Math.PI) / 180);
    const rx = Math.min(w * 0.44, 540) * (1 + energy * 0.03), ry = rx * 0.24, ang = red ? -0.45 : timeSec * 0.2;
    heroCtx.strokeStyle = `rgba(${ink}, 0.11)`; heroCtx.lineWidth = 1; heroCtx.beginPath(); heroCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2); heroCtx.stroke();
    heroCtx.fillStyle = `rgba(${ink}, 0.62)`; heroCtx.beginPath(); heroCtx.arc(Math.cos(ang) * rx, Math.sin(ang) * ry, 2.4 + energy * 2, 0, Math.PI * 2); heroCtx.fill(); heroCtx.restore();
  }

  const stageSlot = { host: $("stage-lyrics-list"), rows: [], lastActive: -1 };
  function renderHeroSignalChain() {
    const sr = audio.ctx ? `${(audio.ctx.sampleRate / 1000).toFixed(audio.ctx.sampleRate % 1000 === 0 ? 0 : 1)}kHz` : "48kHz", pure = audio.pureBypass, pill = $("hero-signal-pill");
    pill?.classList.toggle("is-pure", pure); pill?.setAttribute("aria-pressed", String(pure));
    setText("hero-signal-pill-text", pure ? `OPUS 160k · PURE · ${sr}` : `OPUS 160k · ${sr} DSP`);
    if ($("hero-pure-toggle")) $("hero-pure-toggle").checked = pure;
    setText("hero-signal-verdict", pure ? `Pure Bypass Active: Bit-clean audio routed directly to ${sr} output.` : `5-Node Photon Signal Path: 32-bit float Web Audio DSP active at ${sr}.`);
    const nodes = [["1. Source", "OPUS 160k / FLAC / PCM", pure ? "PURE" : "32-BIT FLOAT", pure ? "pure" : "active"], ["2. 10-Band EQ", `${audio.eqBands.filter(Boolean).length} tuned bands`, pure ? "BYPASSED" : "ACTIVE", pure ? "bypassed" : "active"], ["3. Sing & Crossfeed", "Mid-Side cut + Bauer 700Hz", pure ? "BYPASSED" : "STUDIO READY", pure ? "bypassed" : "active"], ["4. Limiter & AutoMix", "Equal-power cos/sin decks", pure ? "BYPASSED" : "PROTECTED", pure ? "bypassed" : "active"], ["5. Audio Output", `Stereo ${sr} Destination`, pure ? "BIT-CLEAN" : "RUNNING", pure ? "pure" : "active"]];
    S.renderSignalList("hero-signal-chain", nodes, "hero-signal-node");
  }
  const toggleHeroPureBypass = (force) => { audio.pureBypass = typeof force === "boolean" ? force : !audio.pureBypass; applyEqToGraph(); };

  function renderStageLyrics() {
    if (!stageSlot.host) return; const track = TRACKS[audio.trackIdx], showRom = $("stage-romanize")?.checked ?? true;
    setText("stage-lyrics-track", track.scriptLabel);
    S.buildLyricRows(stageSlot, track, "lyric-row", showRom, null, (line) => { audio.positionSec = line.t + 0.1; updateTimeUI(true); });
    highlightActiveStageLyric(true);
  }
  const highlightActiveStageLyric = (immediate = false, preview = null) => stageSlot.host && stageSlot.rows.length && S.stepLyricSlots([stageSlot], TRACKS[audio.trackIdx], preview !== null ? preview : audio.positionSec, immediate, 0.34, 1, 0.08);
  function updateTimeUI(immediate = false) {
    const track = TRACKS[audio.trackIdx], p = Math.max(0, Math.min(1, audio.positionSec / track.durationSec));
    setText("stage-elapsed", formatTime(audio.positionSec)); setText("stage-remaining", `−${formatTime(Math.max(0, track.durationSec - audio.positionSec))}`);
    if ($("stage-scrubber")) $("stage-scrubber").value = String(Math.round(p * 1000)); $("stage-scrubber-track")?.style.setProperty("--progress", p.toFixed(4)); highlightActiveStageLyric(immediate);
  }
  const syncPlayButton = () => { const b = $("btn-play"); if (b) { b.classList.toggle("is-playing", audio.isPlaying); b.setAttribute("aria-label", audio.isPlaying ? "Pause" : "Play"); } toggleCls("stage-cover-wrap", "is-playing", audio.isPlaying); };
  const syncTrackRadios = bindRadioGroup("[data-track-idx]", "trackIdx", (idx) => selectTrack(Number(idx), audio.isPlaying));
  function selectTrack(idx, keepPlayState = true, immediatePalette = false) {
    audio.trackIdx = (idx + TRACKS.length) % TRACKS.length; audio.positionSec = keepPlayState ? 0 : 13.5; audio.stepIndex = 0;
    const track = TRACKS[audio.trackIdx], titleEl = $("stage-title"), hasRom = Boolean(track.lyrics?.some((l) => l.rom));
    S.applyTrackAtmosphere(track, heroShaderEngine, immediatePalette); if (titleEl) { titleEl.textContent = track.title; titleEl.lang = track.lang; }
    setText("stage-artist", `${track.artist} · ${track.album}`); syncTrackRadios(audio.trackIdx);
    if ($("stage-romanize")) { $("stage-romanize").checked = hasRom; const w = $("stage-romanize").closest(".ios-switch"); if (w) w.hidden = !hasRom; }
    renderStageLyrics(); updateTimeUI(true); if (!keepPlayState) { audio.isPlaying = false; syncPlayButton(); }
  }

  const syncEqPresets = renderSeg("stage-eq-presets", [["flat", "Flat"], ["bass", "Bass boost"], ["vocal", "Vocal"], ["electronic", "Electronic"], ["latenight", "Late night"]], "eq-preset", "flat", "radio", (key) => {
    const p = PRESET_MAP[key]; if (!p) return; audio.eqBands = [...p];
    p.forEach((v, i) => { if ($(`stage-eq-in-${i}`)) $(`stage-eq-in-${i}`).value = String(v); setText(`stage-eq-db-${i}`, v > 0 ? `+${v}` : String(v)); }); applyEqToGraph();
  });
  buildEqBands("stage-eq-bands", { col: "eq-fader-col", db: "eq-fader-db", dbId: "stage-eq-db", wrap: "eq-fader-wrap", inId: "stage-eq-in", hz: "eq-fader-hz" }, audio.eqBands, (i, v) => {
    audio.eqBands[i] = v; setText(`stage-eq-db-${i}`, v > 0 ? `+${v}` : String(v)); syncEqPresets("__custom__"); applyEqToGraph();
  });

  const PLATFORMS = {
    android: ["AGSL RuntimeShader Liquid Glass on Jetpack Compose & Media3", "Built for phones, foldables, and tablets with OKLCH velvet shaders, 5-node Signal Path with Pure Bypass, Android Auto, and home widgets.", ["AGSL RuntimeShader clamps dark luma strictly under 0.21 with 1.5% grain dithering.", "Beat-matched AutoMix DJ, 4-style Lyrics Poster Studio, and Taste DNA run locally.", "Streaming TTML karaoke with 6-script offline transliteration and TalkBack support."], "Download Android APK", "https://github.com/muhib-karim/sitara/releases/latest", `<div class="mock-device mock-android-shots"><div class="mock-phone"><img src="screenshots/player_dark.png" alt="" width="270" height="585" loading="lazy"></div><div class="mock-phone mock-phone--offset"><img src="screenshots/lyrics_dark.png" alt="" width="270" height="585" loading="lazy"></div></div>`],
    desktop: ["SkSL RuntimeEffect Liquid Glass for macOS, Windows, and Linux", "Keyboard-first workstation with mpv JSON-IPC audio, Spatial Soundstage, 5-Node Signal Path, and 10-foot Living Cinema Mode.", ["Press Cmd+K or Ctrl+K to jump tracks, toggle Pure Bypass, or switch Obsidian/Alabaster themes.", "SkSL RuntimeEffect mesh flows behind a three-pane Library, Live Lyrics, and Sing & DJ workspace.", "Hosts Sitara Connect over Wi-Fi so Web Studio or Android can steer desktop playback with a 6-digit PIN."], "Explore Desktop releases", "https://github.com/muhib-karim/sitara/releases", `<div class="mock-device mock-desktop"><div class="mock-desktop__top"><div class="mock-desktop__lights"><span></span><span></span><span></span></div><span>Sitara Desktop v4.0 · SkSL + mpv IPC</span></div><div class="mock-desktop__body"><div class="mock-desktop__side"><span>Now Playing</span><span>Signal Path</span><span>Library</span><span>Lyrics</span><span>Equalizer</span></div><div class="mock-desktop__palette"><div class="mock-desktop__cmd">Cmd+K · Jump anywhere</div><div class="mock-desktop__hit"><span>1-Tap Pure Bypass</span><span>P</span></div><div class="mock-desktop__hit"><span>Living Cinema Mode</span><span>C</span></div><div class="mock-desktop__hit"><span>Export Poster PNG</span><span>PNG</span></div></div></div></div>`],
    web: ["WebGL2 + Rust SIMD128 Web Studio PWA with Sitara Sing & DJ", "Installable in your browser with OKLCH Liquid Glass, Rust SIMD128 acceleration, Mid-Side Sitara Sing, Bauer Crossfeed, A-B Practice Loop, and Dual-Deck AutoMix.", ["WebGL2 shader extracts 4 OKLCH hues from ID3 art with Warm Alabaster and Pure OLED support.", "Rust SIMD128 WASM core accelerates 10k-track search, lyrics, Camelot key detection, and FFT DSP.", "Mid-Side Sitara Sing fader, Bauer 700Hz crossfeed, A-B loop, and 1080p Poster PNG exports offline."], "Launch Web Studio", "studio/", `<div class="mock-device mock-web"><div class="mock-web__curve">${[46, 68, 82, 60, 74, 92, 76, 56, 66, 50].map((h) => `<span style="height:${h}%"></span>`).join("")}</div><div class="mock-web__row"><span>WebGL2 OKLCH · Rust SIMD128 · Sing &amp; DJ</span><span>Dual-Deck AutoMix PWA</span></div></div>`],
  };
  function renderPlatform(key) {
    const p = PLATFORMS[key]; if (!p) return;
    setText("platform-heading", p[0]); setText("platform-lead", p[1]); $("platform-bullets")?.replaceChildren(...p[2].map((text) => el("li", { text })));
    if ($("platform-action")) { $("platform-action").textContent = p[3]; $("platform-action").href = p[4]; }
    if ($("platform-visual")) $("platform-visual").innerHTML = p[5]; $("platform-stage")?.setAttribute("aria-labelledby", `ptab-${key}`);
  }
  $("craft-list")?.replaceChildren(...[
    ["Rust SIMD128 Acceleration Core", "Zero-dependency Rust compiles to WASM SIMD128 and native JNI/FFI, accelerating 10,000-track fuzzy search, O(log N) lyric lookups, OKLCH palette extraction, Camelot key detection, and FFT/LUFS DSP."],
    ["Velvet OKLCH Shaders & 3 Material Modes", "AGSL, SkSL, and WebGL2 shaders clamp dark luminance strictly under 0.21 with 1.5% grain dithering, paired with Warm Alabaster light mist, Studio Minimal, and Pure OLED."],
    ["Sitara Sing, Bauer Crossfeed & A-B Practice Loop", "Real Web Audio Mid-Side processing attenuates center vocals while preserving sub-180Hz bass mono, alongside Bauer 700Hz headphone crossfeed, A-B loop markers, and Camelot harmonic queue sorting."],
    ["Continuous Signal Path & 1-Tap Pure Bypass", "Inspect live Rust SIMD128 telemetry, sample rate, LUFS, true peak dB, and Camelot key on an unbroken luminous conduit, or tap Pure Bypass for bit-clean output."],
    ["4-Style High-DPI Lyrics Poster & Taste DNA PNG", "Export 1080x1350 and 1080x1920 posters in Liquid Glass, Vinyl, Editorial, and Neon Mesh styles plus local 9:16 Taste DNA Replay cards."],
  ].map(([t, d]) => el("div", { class: "craft-row" }, el("dt", { text: t }), el("dd", { text: d }))));
  $("compare-tbody")?.replaceChildren(...[
    ["Rust SIMD128 Acceleration Core", "WASM SIMD128 + Native FFI", "JS / Native", "Cloud search", "JS / Native", "JS only"],
    ["Velvet OKLCH Shaders & 3 Materials", "Glass, Minimal & Pure OLED", "Static blur", "Flat dark cards", "Flat dark cards", "CSS blur wash"],
    ["Continuous Signal Path + Pure Bypass", "Live telemetry + real bypass", "No", "No", "Badge only", "Badge only"],
    ["Sitara Sing + Bauer Crossfeed + A-B Loop", "Mid-Side, 700Hz XF & A-B", "Sing (iOS only)", "No", "No", "No"],
    ["Camelot Harmonic Queue + AutoMix DJ", "Cos/sin decks + Camelot sort", "App only", "Basic fade", "Basic fade", "No"],
    ["Streaming TTML + 6-Script Offline Engine", "6 scripts offline + RTL", "Limited scripts", "No offline engine", "No", "Plain LRC only"],
    ["4-Style Lyrics Poster + Local Taste DNA", "1080p & 9:16 PNG on-device", "Cloud Replay", "Annual cloud", "No", "No"],
    ["Local FLAC/OPUS + 10-Band EQ + License", "GPL-3.0 · Zero account", "Closed · Paid", "Closed · Paid", "Closed · Paid", "Proprietary"],
  ].map(([cap, s, am, sp, ti, bc]) => el("tr", null, el("th", { attrs: { scope: "row" }, text: cap }), el("td", { class: "col-sitara" }, el("span", { class: "cell-yes", text: s })), ...[am, sp, ti, bc].map((v) => el("td", { text: v })))));

  const SCRIPT_DEMOS = {
    en: ["en", false, "English · Streaming TTML & enhanced LRC", [["Under a sky of obsidian light and gold", ""], ["Every little star remembers your name", ""], ["And hums the chorus softly back tonight", ""]]],
    bn: ["bn", false, "বাংলা (Bangla) · Offline phonetic transliteration", [["মেঘলা আকাশে জমে থাকা সুর", "Meghla akashe jome thaka shur"], ["বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", "Brishti photay baje ochena nupur"], ["জানালার পাশে নীরব সন্ধ্যাতারা", "Janalar pashe nirob shondhyatara"]]],
    hi: ["hi", false, "हिन्दी (Hindi) · Offline Devanagari transliteration", [["रात के आँचल में जागा एक सितारा", "Raat ke aanchal mein jaaga ek sitara"], ["धीमे सुरों में बहे संगीत का किनारा", "Dheeme suron mein bahe sangeet ka kinaara"], ["हर धुन सुनाए नई रोशनी की कहानी", "Har dhun sunaaye nayi roshni ki kahaani"]]],
    ur: ["ur", true, "اردو (Urdu RTL) · Right-aligned shaping + transliteration", [["شام کے سائے میں چمکا ایک ستارہ", "Shaam ke saaye mein chamka ek sitara"], ["خاموش رات میں گونجا ساز تمہارا", "Khamosh raat mein goonja saaz tumhara"], ["تاروں کے مدار میں بہتی ہے صدا", "Taaron ke madaar mein behti hai sadaa"]]],
    ja: ["ja", false, "日本語 (Japanese) · Offline Romaji sing-along", [["星空 の 軌道 を なぞる 静かな ビート", "Hoshizora no kidou o nazoru shizuka na biito"], ["港 の 灯り が リズム に 揺れて いる", "Minato no akari ga rizumu ni yurete iru"], ["朝焼け まで 続く 僕ら の オービット", "Asayake made tsuzuku bokura no oobitto"]]],
  };
  let demoScript = "en", demoActiveLine = 1, demoWordCursor = 2, demoRunning = !isReducedMotion(), demoTimer = null;
  function renderKaraokeDemo() {
    const host = $("karaoke-lines"); if (!host) return;
    const [lang, rtl, meta, lines] = SCRIPT_DEMOS[demoScript], showRom = $("demo-romanize")?.checked ?? true;
    setText("karaoke-meta", meta);
    host.replaceChildren(...lines.map(([text, rom], li) => el("button", { type: "button", class: `k-line${rtl ? " k-line--rtl" : ""}${li === demoActiveLine ? " is-active" : ""}`, lang, onClick: () => { demoActiveLine = li; demoWordCursor = 0; renderKaraokeDemo(); } }, el("span", { class: "k-line__text" }, ...text.split(/\s+/).map((w, wi) => el("span", { class: `k-word${li === demoActiveLine ? (wi < demoWordCursor ? " is-sung" : wi === demoWordCursor ? " is-current" : "") : ""}`, text: w }))), showRom && rom ? el("span", { class: "k-line__rom", text: rom }) : null)));
  }
  function syncDemoTimer() {
    if (demoTimer) { clearInterval(demoTimer); demoTimer = null; } setText("demo-sweep-toggle", demoRunning ? "Pause sweep" : "Play sweep");
    if (demoRunning && !isReducedMotion()) demoTimer = setInterval(() => { if (++demoWordCursor >= SCRIPT_DEMOS[demoScript][3][demoActiveLine][0].split(/\s+/).length) { demoWordCursor = 0; demoActiveLine = (demoActiveLine + 1) % 3; } renderKaraokeDemo(); }, 520);
  }
  renderSeg("script-selector", [["en", "English", 0, "en"], ["bn", "বাংলা", 0, "bn"], ["hi", "हिन्दी", 0, "hi"], ["ur", "اردو", 0, "ur"], ["ja", "日本語", 0, "ja"]], "script", "en", "radio", (s) => { demoScript = s; demoActiveLine = 0; demoWordCursor = 1; renderKaraokeDemo(); });

  const SHOTS = { dark: [["player_dark.png", "Now Playing"], ["lyrics_dark.png", "Karaoke Lyrics"], ["equaliser_dark.png", "10-Band Equalizer"], ["automix_dark.png", "Automix"], ["home_dark.png", "Home"], ["stats_dark.png", "Listening Stats"], ["palette_indigo_ink_dark.png", "Indigo Ink"], ["library_bn_device.png", "বাংলা Library"], ["album_rtl_dark.png", "RTL Layout"]], light: [["home_light.png", "Home Light"], ["player_light.png", "Player Stage"], ["lyrics_light.png", "Lyrics Stage"], ["library_light.png", "Library Light"], ["search_light.png", "Search Light"], ["downloads_light.png", "Downloads Light"], ["settings_light.png", "Settings Light"]] };
  const shotsRail = $("shots-rail"), scrollBehavior = () => (isReducedMotion() ? "auto" : "smooth");
  function renderShots(mode) { if (!shotsRail) return; shotsRail.replaceChildren(...(SHOTS[mode] || SHOTS.dark).map(([file, label]) => el("div", { class: "shot-item" }, el("figure", null, el("div", { class: "shot-frame" }, el("img", { src: `screenshots/${file}`, alt: label, width: 270, height: 585, loading: "lazy", decoding: "async" })), el("figcaption", { text: label }))))); shotsRail.scrollTo({ left: 0, behavior: scrollBehavior() }); }

  bindClicks([
    ["home-theme-toggle", () => { isLight = !isLight; syncHomeTheme(); }], ["hero-signal-pill", () => toggleHeroPureBypass()],
    ["btn-play", async () => { ensureAudioGraph(); if (audio.ctx?.state === "suspended") await audio.ctx.resume(); audio.isPlaying = !audio.isPlaying; audio.lastTickAt = performance.now(); audio.lastStepAt = 0; syncPlayButton(); renderHeroSignalChain(); }],
    ["btn-prev", () => selectTrack(audio.trackIdx - 1)], ["btn-next", () => selectTrack(audio.trackIdx + 1)], ["demo-sweep-toggle", () => { demoRunning = !demoRunning; syncDemoTimer(); }],
    ["shots-prev", () => shotsRail?.scrollBy({ left: -320, behavior: scrollBehavior() })], ["shots-next", () => shotsRail?.scrollBy({ left: 320, behavior: scrollBehavior() })],
  ]);
  bindChanges([["hero-pure-toggle", (t) => toggleHeroPureBypass(t.checked)], ["stage-romanize", renderStageLyrics], ["demo-romanize", renderKaraokeDemo]]);
  bindRange("stage-scrubber", (t) => { audio.positionSec = (Number(t.value) / 1000) * TRACKS[audio.trackIdx].durationSec; updateTimeUI(); });
  bindRadioGroup("[data-stage-tab]", "stageTab", (target) => ["playing", "eq", "signal"].forEach((id) => setHidden(`panel-${id}`, id !== target)), "aria-selected");
  bindRadioGroup("[data-platform-tab]", "platformTab", renderPlatform, "aria-selected");
  bindRadioGroup("[data-shots-mode]", "shotsMode", renderShots);

  renderPlatform("android"); renderKaraokeDemo(); syncDemoTimer(); renderShots("dark"); selectTrack(0, false, true); renderHeroSignalChain(); syncHomeTheme();
  let rafId = 0;
  function frame(nowMs) {
    const timeSec = nowMs * 0.001, track = TRACKS[audio.trackIdx];
    if (audio.isPlaying) {
      const dt = audio.lastTickAt ? Math.min(0.25, (nowMs - audio.lastTickAt) / 1000) : 0; audio.lastTickAt = nowMs; audio.positionSec += dt;
      if (audio.positionSec >= track.durationSec) selectTrack(audio.trackIdx + 1, true);
      if (!audio.lastStepAt || nowMs - audio.lastStepAt >= (60 / track.bpm / 2) * 1000) { audio.lastStepAt = nowMs; S.triggerSynthStep(audio.ctx, audio.masterGain, track, audio.stepIndex++, 1, 1.05); }
      updateTimeUI();
    } else if (!isReducedMotion()) {
      const sl = track.lyrics.find((l, i) => audio.positionSec >= l.t && (!track.lyrics[i + 1] || audio.positionSec < track.lyrics[i + 1].t)) || track.lyrics[0];
      highlightActiveStageLyric(false, sl.t + ((timeSec * 1.4) % 9.5));
    }
    let energy = 0; if (audio.isPlaying && audio.analyser && audio.freqData) { audio.analyser.getByteFrequencyData(audio.freqData); for (let i = 0; i < 16; i += 1) energy += audio.freqData[i]; energy /= 16 * 255; }
    heroShaderEngine?.render(nowMs, energy); drawHeroBackdrop(timeSec, energy);
    if (coverCtx && coverCanvas) S.drawProceduralCover(coverCtx, 0, 0, coverCanvas.width, track.palette, energy, audio.isPlaying && !isReducedMotion() ? Math.sin(timeSec * 0.45) * 0.06 : 0);
    rafId = requestAnimationFrame(frame);
  }
  rafId = requestAnimationFrame(frame);
  window.addEventListener("beforeunload", () => { if (rafId) cancelAnimationFrame(rafId); if (demoTimer) clearInterval(demoTimer); heroShaderEngine?.dispose(); });
})();