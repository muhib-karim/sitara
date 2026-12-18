/* Sitara TV v7.0.0 Runtime: Spatial D-Pad / MediaKeys / Gamepad Engine, Crossfading Hero & 44px Karaoke */
(() => {
  "use strict";
  const S = window.SitaraShared;
  if (!S) return;
  const { $, $$, el, setText, setHidden, readJson, writeJson, bindClicks, bindRange, formatTime, drawLogEqCurve, coverSrc, trackHasNonLatin, transliterateText, buildLyricRows, stepLyricSlots, combineEqBands, applyEqFilters, eqReadout, renderSponsorBands, buildAlbumCard, syncPlayBtns, syncScrubbers, createJamChannel, createRenderLoop, createDspCore, triggerSynthStep, isReducedMotion, EQ_PRESETS, AUTOEQ_PROFILES } = S;

  const PREFS_KEY = "sitara_tv_prefs_v7", parseDict = (s) => Object.fromEntries(s.split("|").map((p) => { const i = p.indexOf(":"); return [p.slice(0, i), p.slice(i + 1)]; }));
  const TV_I18N = {
    en: parseDict("navHome:Home|navStage:Now playing|navEq:Equalizer|navRemote:Phone remote|railStudio:Web Studio|openStage:Open stage|playAlbum:Play album|pausePlayback:Pause playback|albumsHeading:Albums|shelfHint:Use arrows · Enter to play|eqConsoleTitle:Acoustic console|eqPresetsHeading:Curve preset|eqAutoEqHeading:Headphone / room target|pureOn:Pure Direct: On|pureOff:Pure Direct: Off|pureReadout:Pure Direct · 0.0 dB|remoteEyebrow:Sitara Connect · Local LAN|remoteHeading:Pair your phone|remoteDesc:Open Sitara on your phone or Web Studio on the same Wi-Fi network and enter this living-room pairing PIN.|jamSyncBtn:Sync with Studio tab|pinRefreshBtn:New PIN|remoteGuideHeading:Living-room controls|romOn:Romanize: On|romOff:Romanize: Off|langToggle:বাংলা|themeLight:Light|themeDark:Dark|jamSynced:Synced with Sitara Jam channel SITARA-ROOM.|jamListening:Listening for phone controller on LAN & Jam channel SITARA-ROOM"),
    bn: parseDict("navHome:হোম|navStage:এখন চলছে|navEq:ইকুয়ালাইজার|navRemote:ফোন রিমোট|railStudio:ওয়েব স্টুডিও|openStage:স্টেজ খুলুন|playAlbum:অ্যালবাম বাজান|pausePlayback:বিরতি|albumsHeading:অ্যালবাম|shelfHint:অ্যারো ব্যবহার করুন · চালাতে Enter চাপুন|eqConsoleTitle:অ্যাকুস্টিক কনসোল|eqPresetsHeading:কার্ভ প্রিসেট|eqAutoEqHeading:হেডফোন / রুম টার্গেট|pureOn:পিওর ডাইরেক্ট: চালু|pureOff:পিওর ডাইরেক্ট: বন্ধ|pureReadout:পিওর ডাইরেক্ট · 0.0 dB|remoteEyebrow:Sitara Connect · লোকাল LAN|remoteHeading:ফোন পেয়ার করুন|remoteDesc:একই Wi-Fi নেটওয়ার্কে ফোনে Sitara বা ওয়েব স্টুডিও খুলে এই ৬-সংখ্যার পিন লিখুন।|jamSyncBtn:স্টুডিও ট্যাবের সাথে সিঙ্ক|pinRefreshBtn:নতুন পিন|remoteGuideHeading:লিভিং-রুম কন্ট্রোল|romOn:লিপ্যন্তর: চালু|romOff:লিপ্যন্তর: বন্ধ|langToggle:English (ইংরেজি)|themeLight:আর্কাইভাল লাইট|themeDark:কার্বন ডার্ক|jamSynced:Sitara জ্যাম চ্যানেল SITARA-ROOM-এ সিঙ্ক হয়েছে।|jamListening:LAN ও SITARA-ROOM-এ ফোন কন্ট্রোলারের জন্য অপেক্ষায়"),
  };
  const tvStr = (k) => TV_I18N[state.lang]?.[k] || TV_I18N.en[k] || k, tracks = S.cloneShowcaseTracks();
  const state = {
    view: "home", lang: "en", theme: "dark", focusedIdx: 0, playingIdx: 0, isPlaying: false, positionSec: 12,
    romanize: true, eqPreset: "flat", autoEqId: "off", eqBands: new Array(10).fill(0), pureMode: false,
    pin: "482910", jam: null, activeBgLayer: 0, hudTimer: null, audioCtx: null, masterGain: null, pureGain: null, dspSendGain: null, eqFilters: [], limiter: null,
    stepIdx: 0, lastStepAt: 0, lastRaf: 0, hasGamepad: false, gamepadRepeat: { dir: null, nextAt: 0, prevButtons: {} },
  };
  const saved = readJson(PREFS_KEY, "sitara_tv_prefs_v6");
  if (saved) { if (saved.lang === "en" || saved.lang === "bn") state.lang = saved.lang; if (saved.theme === "dark" || saved.theme === "light") state.theme = saved.theme; }
  const savePrefs = () => writeJson(PREFS_KEY, { lang: state.lang, theme: state.theme });

  const tvSlot = { host: $("tv-lyrics-list"), rows: [], lastActive: -1 }, curTrack = () => tracks[state.playingIdx] || tracks[0], previewTrack = () => tracks[state.focusedIdx] || tracks[0];
  const effectiveBands = () => combineEqBands(state.eqBands, state.autoEqId, state.pureMode);

  function ensureAudio() {
    if (state.audioCtx) { if (state.audioCtx.state === "suspended") state.audioCtx.resume().catch(() => {}); return; }
    const Ctx = window.AudioContext || window.webkitAudioContext; if (!Ctx) return;
    const ctx = new Ctx(), bus = ctx.createGain(); bus.gain.value = 0.55;
    const core = createDspCore(ctx, bus, ctx.destination, effectiveBands(), state.pureMode, 64, -2);
    core.eqTail.connect(core.limiter).connect(ctx.destination);
    Object.assign(state, { audioCtx: ctx, masterGain: bus, pureGain: core.pureGain, dspSendGain: core.dspSendGain, eqFilters: core.filters, limiter: core.limiter });
    applyEq();
  }
  function applyEq() {
    const eff = effectiveBands();
    if (state.audioCtx) { const now = state.audioCtx.currentTime; state.pureGain?.gain.setTargetAtTime(state.pureMode ? 1 : 0, now, 0.015); state.dspSendGain?.gain.setTargetAtTime(state.pureMode ? 0 : 1, now, 0.015); applyEqFilters(state.audioCtx, state.eqFilters, eff, !state.pureMode); }
    drawLogEqCurve($("tv-eq-curve"), eff, state.pureMode);
    setText("tv-eq-readout", eqReadout(state.eqPreset, state.autoEqId, eff, state.pureMode, state.lang));
    setText("tv-eq-pure", state.pureMode ? tvStr("pureOn") : tvStr("pureOff"));
    const tel = $("tv-stage-telemetry");
    if (tel) { tel.classList.toggle("is-pure", state.pureMode); tel.textContent = state.pureMode ? "48 kHz · 32-BIT · PURE DIRECT" : `${curTrack().formatLabel || "OPUS 160K"} · 48 kHz · ${state.autoEqId === "off" ? "DSP" : "AutoEQ"}`; }
  }
  function crossfadeBackdrop(url) {
    const imgA = $("tv-bg-a"), imgB = $("tv-bg-b"); if (!imgA || !imgB || !url) return;
    const nextLayer = state.activeBgLayer === 0 ? 1 : 0, incoming = nextLayer === 0 ? imgA : imgB, outgoing = nextLayer === 0 ? imgB : imgA;
    if (incoming.getAttribute("src") === url && incoming.classList.contains("is-visible")) return;
    incoming.src = url; incoming.classList.add("is-visible"); outgoing.classList.remove("is-visible"); state.activeBgLayer = nextLayer;
  }
  function updateHero(tr) {
    if (!tr) return;
    setText("tv-hero-eyebrow", `${tr.album} · ${tr.bpm || 112} BPM`); setText("tv-hero-title", tr.title); setText("tv-hero-sub", `${tr.artist} · ${tr.year || 2026}`); setText("tv-hero-line", tr.lyrics?.[0]?.text || "");
    const heroImg = $("tv-hero-cover"); if (heroImg) { heroImg.src = coverSrc(tr); heroImg.alt = `${tr.album} album cover`; }
    crossfadeBackdrop(coverSrc(tr));
  }
  function loadPlayingTrack(idx, autoPlay = true) {
    state.playingIdx = ((idx % tracks.length) + tracks.length) % tracks.length; state.focusedIdx = state.playingIdx;
    const tr = curTrack(), img = $("tv-stage-cover"); state.positionSec = 2.0;
    if (img) { img.src = coverSrc(tr); img.alt = `${tr.title} sleeve`; }
    setText("tv-stage-title", tr.title); setText("tv-stage-artist", `${tr.artist} · ${tr.album}`); updateHero(tr);
    const hasNonLatin = trackHasNonLatin(tr); setHidden("tv-hud-rom", !hasNonLatin); setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff"));
    buildLyricRows(tvSlot, tr, "tv-lyric", hasNonLatin && state.romanize, transliterateText, (line) => { state.positionSec = line.t; syncTimeUI(true); });
    renderSponsorBands("tv-sb-layer", tr.sponsorSegments, tr.durationSec, true);
    if (autoPlay) { ensureAudio(); state.isPlaying = true; state.lastRaf = performance.now(); }
    syncPlayUI(); syncTimeUI(true); applyEq(); updateMediaSession(); state.jam?.broadcast(); loop.wake();
  }
  const syncPlayUI = () => { syncPlayBtns(["tv-hud-play"], state.isPlaying); setText("tv-hero-play", state.isPlaying && state.focusedIdx === state.playingIdx ? tvStr("pausePlayback") : tvStr("playAlbum")); };
  function syncTimeUI(immediate = false) {
    const tr = curTrack(), dur = tr.durationSec || 1;
    syncScrubbers(["tv-scrubber"], ["tv-scrubber-track"], state.positionSec / dur);
    setText("tv-elapsed", formatTime(state.positionSec)); setText("tv-duration", formatTime(dur));
    stepLyricSlots([tvSlot], tr, state.positionSec, immediate, 0.38, -1, 0.06);
  }
  function wakeHud() {
    const hud = $("tv-stage-hud"); if (!hud) return; hud.classList.remove("is-hidden"); if (state.hudTimer) clearTimeout(state.hudTimer);
    if (state.view === "stage" && state.isPlaying) state.hudTimer = setTimeout(() => { if (state.view === "stage" && state.isPlaying) hud.classList.add("is-hidden"); }, 5000);
  }
  function setView(viewName, focusTarget = null) {
    state.view = viewName; ["home", "stage", "eq", "remote"].forEach((k) => setHidden(`tv-view-${k}`, k !== viewName));
    $$("[data-tv-view]").forEach((b) => b.classList.toggle("is-active", b.dataset.tvView === viewName));
    if (viewName === "eq") drawLogEqCurve($("tv-eq-curve"), effectiveBands(), state.pureMode);
    if (viewName === "stage") { crossfadeBackdrop(coverSrc(curTrack())); syncTimeUI(true); wakeHud(); } else if (viewName === "home") updateHero(previewTrack());
    if (focusTarget) focusElement(focusTarget);
  }

  /* ---- Spatial D-Pad Navigation Engine ---- */
  function getVisibleFocusables() {
    return Array.from($$("[data-tv-focus]")).filter((node) => {
      if (node.hidden || node.disabled) return false;
      for (let p = node; p && p !== document.body; p = p.parentElement) if (p.hidden || getComputedStyle(p).display === "none") return false;
      const r = node.getBoundingClientRect(); return r.width > 0 && r.height > 0;
    });
  }
  function focusElement(node) {
    if (!node) return; $$(".is-tv-focused").forEach((n) => n.classList.remove("is-tv-focused")); node.classList.add("is-tv-focused"); node.focus({ preventScroll: true });
    if (node.dataset.trackIdx !== undefined) { state.focusedIdx = Number(node.dataset.trackIdx); updateHero(tracks[state.focusedIdx]); syncPlayUI(); node.scrollIntoView({ behavior: isReducedMotion() ? "auto" : "smooth", inline: "center", block: "nearest" }); }
    wakeHud();
  }
  const DIRS = { right: [1, 0], left: [-1, 0], down: [0, 1], up: [0, -1] };
  function moveFocus(dir) {
    const items = getVisibleFocusables(); if (!items.length) return;
    const cur = items.includes(document.activeElement) ? document.activeElement : (items.find((n) => n.classList.contains("is-tv-focused")) || items[0]);
    if (!cur) return focusElement(items[0]);
    const curGroup = cur.dataset.tvGroup, [vx, vy] = DIRS[dir] || [0, 0];
    if (dir === "right" && curGroup === "rail") {
      const tgt = items.find((n) => n.dataset.tvGroup !== "rail" && (n.classList.contains("is-active") || ["tv-hero-play", "tv-hud-play", "tv-eq-pure", "tv-jam-sync"].includes(n.id))) || items.find((n) => n.dataset.tvGroup !== "rail");
      if (tgt) return focusElement(tgt);
    }
    const cr = cur.getBoundingClientRect(), cx = cr.left + cr.width * 0.5, cy = cr.top + cr.height * 0.5; let best = null, bestScore = Infinity;
    for (const cand of items) {
      if (cand === cur || (curGroup === "rail" && cand.dataset.tvGroup !== "rail" && (dir === "up" || dir === "down"))) continue;
      const r = cand.getBoundingClientRect(), dx = (r.left + r.width * 0.5) - cx, dy = (r.top + r.height * 0.5) - cy;
      const primary = dx * vx + dy * vy, perp = Math.abs(dx * vy + dy * vx);
      if (primary > 6 && primary + perp * 2.4 < bestScore) { bestScore = primary + perp * 2.4; best = cand; }
    }
    if (!best && dir === "left" && curGroup !== "rail") best = items.find((n) => n.dataset.tvGroup === "rail" && n.classList.contains("is-active")) || items.find((n) => n.dataset.tvGroup === "rail");
    if (best) focusElement(best);
  }
  const handleBack = () => (state.view !== "home" ? setView("home", $("tv-rail-home")) : focusElement($("tv-rail-home")));
  const activateFocused = () => (document.activeElement?.hasAttribute?.("data-tv-focus") ? document.activeElement : document.querySelector(".is-tv-focused"))?.click();
  function togglePlay() { ensureAudio(); state.isPlaying = !state.isPlaying; state.lastRaf = state.isPlaying ? performance.now() : 0; syncPlayUI(); wakeHud(); updateMediaSession(); state.jam?.broadcast(); loop.wake(); }

  const renderAlbumShelf = () => $("tv-album-shelf")?.replaceChildren(...tracks.map((tr, i) => buildAlbumCard(tr, "tv-album-card", { dataset: { trackIdx: String(i), tvGroup: "home-shelf" }, attrs: { "data-tv-focus": "" }, onFocus: () => { state.focusedIdx = i; updateHero(tr); syncPlayUI(); }, onClick: () => { loadPlayingTrack(i, true); setView("stage", $("tv-hud-play")); } })));
  const renderChipGroup = (hostId, list, group, isAct, labelFn, onPick) => $(hostId)?.replaceChildren(...list.map((it) => el("button", { type: "button", class: `tv-chip${isAct(it) ? " is-active" : ""}`, dataset: { tvGroup: group }, attrs: { "data-tv-focus": "" }, text: labelFn(it), onClick: () => { onPick(it); renderEqControls(); applyEq(); } })));
  const renderEqControls = () => {
    renderChipGroup("tv-eq-presets", EQ_PRESETS.slice(0, 8), "eq-presets", (p) => state.eqPreset === p.id, (p) => (state.lang === "bn" ? p.bn : p.en), (p) => { state.eqPreset = p.id; state.eqBands = [...p.bands]; });
    renderChipGroup("tv-eq-autoeq", AUTOEQ_PROFILES.slice(0, 6), "eq-autoeq", (ae) => state.autoEqId === ae.id, (ae) => ae.label, (ae) => { state.autoEqId = ae.id; });
  };
  function applyPrefs() {
    const root = document.documentElement; root.lang = state.lang; root.dataset.theme = state.theme;
    $("tv-meta-theme-color")?.setAttribute("content", state.theme === "light" ? "#F6F5F2" : "#08080A");
    $$("[data-tv-i18n]").forEach((n) => { n.textContent = tvStr(n.dataset.tvI18n); });
    const langBtn = $("tv-lang-toggle"), themeBtn = $("tv-theme-toggle");
    if (langBtn) { langBtn.dataset.tvLang = state.lang === "bn" ? "en" : "bn"; langBtn.setAttribute("aria-label", state.lang === "bn" ? "Switch language to English" : "Switch language to Bangla"); const sp = langBtn.querySelector("span"); if (sp) sp.textContent = tvStr("langToggle"); }
    if (themeBtn) { themeBtn.dataset.tvTheme = state.theme === "light" ? "dark" : "light"; themeBtn.setAttribute("aria-label", state.theme === "light" ? "Switch to dark appearance" : "Switch to light appearance"); const sp = themeBtn.querySelector("span"); if (sp) sp.textContent = state.theme === "light" ? tvStr("themeDark") : tvStr("themeLight"); }
    setText("tv-remote-status", state.jam ? tvStr("jamSynced") : tvStr("jamListening")); setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff"));
    renderEqControls(); applyEq(); syncPlayUI();
  }
  function connectJamSync() {
    state.jam?.close?.();
    state.jam = createJamChannel({
      room: "SITARA-ROOM", role: "peer", getState: () => ({ trackId: curTrack().id, isPlaying: state.isPlaying, positionSec: state.positionSec }),
      onSync: (d) => {
        if (d.trackId && curTrack().id !== d.trackId) { const i = tracks.findIndex((t) => t.id === d.trackId); if (i !== -1) loadPlayingTrack(i, Boolean(d.isPlaying)); }
        if (typeof d.isPlaying === "boolean" && d.isPlaying !== state.isPlaying) { state.isPlaying = d.isPlaying; syncPlayUI(); loop.wake(); }
        if (typeof d.positionSec === "number" && Math.abs(state.positionSec - d.positionSec) > 1.5) { state.positionSec = d.positionSec; syncTimeUI(true); }
      },
    });
    setText("tv-remote-status", state.jam ? tvStr("jamSynced") : "BroadcastChannel unavailable.");
  }
  function updateMediaSession() {
    if (!("mediaSession" in navigator)) return; const tr = curTrack();
    try {
      navigator.mediaSession.metadata = new MediaMetadata({ title: tr.title, artist: tr.artist, album: tr.album, artwork: [{ src: coverSrc(tr), sizes: "512x512", type: "image/jpeg" }] });
      navigator.mediaSession.playbackState = state.isPlaying ? "playing" : "paused";
      [["play", () => !state.isPlaying && togglePlay()], ["pause", () => state.isPlaying && togglePlay()], ["previoustrack", () => loadPlayingTrack(state.playingIdx - 1, true)], ["nexttrack", () => loadPlayingTrack(state.playingIdx + 1, true)]].forEach(([a, fn]) => navigator.mediaSession.setActionHandler(a, fn));
    } catch { /* Ignore */ }
  }
  function pollGamepad(now) {
    const pad = Array.from(navigator.getGamepads?.() || []).find((p) => p && p.connected);
    if (!pad) { state.hasGamepad = false; return; }
    state.hasGamepad = true;
    const b = (idx) => Boolean(pad.buttons?.[idx]?.pressed), axX = pad.axes?.[0] || 0, axY = pad.axes?.[1] || 0;
    const dir = b(12) || axY < -0.55 ? "up" : b(13) || axY > 0.55 ? "down" : b(14) || axX < -0.55 ? "left" : b(15) || axX > 0.55 ? "right" : null;
    if (dir) { if (state.gamepadRepeat.dir !== dir || now >= state.gamepadRepeat.nextAt) { moveFocus(dir); state.gamepadRepeat.nextAt = now + (state.gamepadRepeat.dir === dir ? 140 : 360); state.gamepadRepeat.dir = dir; } }
    else state.gamepadRepeat.dir = null;
    [[0, activateFocused], [1, handleBack], [9, togglePlay], [2, togglePlay]].forEach(([idx, fn]) => { const down = b(idx); if (down && !state.gamepadRepeat.prevButtons[idx]) fn(); state.gamepadRepeat.prevButtons[idx] = down; });
  }
  function stepTv(now) {
    const dt = state.lastRaf ? Math.min(0.1, (now - state.lastRaf) / 1000) : 0; state.lastRaf = now; pollGamepad(now);
    if (state.isPlaying) {
      const tr = curTrack(); state.positionSec += dt;
      if (state.positionSec >= tr.durationSec) loadPlayingTrack(state.playingIdx + 1, true);
      else { if (now - state.lastStepAt >= (60 / ((tr.bpm || 112) * 2)) * 1000 && state.audioCtx && state.masterGain) { state.lastStepAt = now; triggerSynthStep(state.audioCtx, state.masterGain, tr, state.stepIdx++); } syncTimeUI(false); }
    }
  }
  const loop = createRenderLoop({ shouldAnimate: () => false, shouldTick: () => state.isPlaying || state.hasGamepad, onTick: stepTv, onFrame: stepTv });
  document.addEventListener("visibilitychange", () => { if (document.hidden) state.lastRaf = 0; });

  function init() {
    renderAlbumShelf(); renderEqControls(); loadPlayingTrack(0, false);
    $$("[data-tv-view]").forEach((btn) => btn.addEventListener("click", () => setView(btn.dataset.tvView, btn)));
    bindClicks([
      ["tv-hero-play", () => { if (state.isPlaying && state.focusedIdx === state.playingIdx) togglePlay(); else { loadPlayingTrack(state.focusedIdx, true); setView("stage", $("tv-hud-play")); } }],
      ["tv-hero-open-stage", () => setView("stage", $("tv-hud-play"))], ["tv-hud-play", togglePlay],
      ["tv-hud-prev", () => loadPlayingTrack(state.playingIdx - 1, true)], ["tv-hud-next", () => loadPlayingTrack(state.playingIdx + 1, true)],
      ["tv-hud-rom", () => { state.romanize = !state.romanize; setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff")); buildLyricRows(tvSlot, curTrack(), "tv-lyric", trackHasNonLatin(curTrack()) && state.romanize, transliterateText, (line) => { state.positionSec = line.t; syncTimeUI(true); }); syncTimeUI(true); }],
      ["tv-lang-toggle", () => { state.lang = state.lang === "bn" ? "en" : "bn"; savePrefs(); applyPrefs(); }],
      ["tv-theme-toggle", () => { state.theme = state.theme === "light" ? "dark" : "light"; savePrefs(); applyPrefs(); }],
      ["tv-eq-pure", () => { state.pureMode = !state.pureMode; applyEq(); }], ["tv-jam-sync", connectJamSync],
      ["tv-pin-refresh", () => { const code = String(Math.floor(100000 + Math.random() * 900000)); state.pin = code; setText("tv-pair-pin", `${code.slice(0, 3)} ${code.slice(3)}`); }],
    ]);
    bindRange("tv-scrubber", (t) => { state.positionSec = (Number(t.value) / 1000) * (curTrack().durationSec || 1); syncTimeUI(true); wakeHud(); });
    const TV_KEYS = { ArrowUp: () => moveFocus("up"), ArrowDown: () => moveFocus("down"), ArrowLeft: () => moveFocus("left"), ArrowRight: () => moveFocus("right"), Backspace: handleBack, Escape: handleBack, MediaPlayPause: togglePlay, MediaTrackNext: () => loadPlayingTrack(state.playingIdx + 1, true), MediaTrackPrevious: () => loadPlayingTrack(state.playingIdx - 1, true) };
    document.addEventListener("keydown", (e) => {
      wakeHud();
      if (e.code === "Space" && state.view === "stage") { e.preventDefault(); return togglePlay(); }
      if (e.key === "Enter" || e.code === "Space") { e.preventDefault(); return activateFocused(); }
      if (TV_KEYS[e.key]) { e.preventDefault(); TV_KEYS[e.key](); }
    });
    ["mousemove", "mousedown", "touchstart"].forEach((ev) => document.addEventListener(ev, wakeHud, { passive: true }));
    window.addEventListener("gamepadconnected", () => { state.hasGamepad = true; setText("tv-input-status", "GAMEPAD · 48 kHz"); loop.wake(); });
    window.addEventListener("gamepaddisconnected", () => { state.hasGamepad = false; setText("tv-input-status", "D-PAD · 48 kHz"); loop.wake(); });
    window.addEventListener("resize", () => { if (state.view === "eq") drawLogEqCurve($("tv-eq-curve"), effectiveBands(), state.pureMode); });
    window.addEventListener("beforeunload", () => { loop.stop(); state.jam?.close?.(); });
    document.addEventListener("focusin", (e) => {
      const f = e.target?.closest?.("[data-tv-focus]");
      if (!f) return;
      $$(".is-tv-focused").forEach((n) => { if (n !== f) n.classList.remove("is-tv-focused"); });
      f.classList.add("is-tv-focused");
    });
    applyPrefs(); focusElement($("tv-hero-play")); window.SitaraCore?.initWasm?.().catch(() => {}); loop.wake();
  }
  init();
})();
