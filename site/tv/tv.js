/* Sitara TV v6.0 Runtime: Spatial D-Pad / MediaKeys / Gamepad Engine, Crossfading Hero & 44px Karaoke */
(() => {
  "use strict";
  const S = window.SitaraShared;
  if (!S) return;
  const { $, $$, el, setText, setHidden, formatTime, drawLogEqCurve, coverSrc, trackHasNonLatin, transliterateText, buildLyricRows, stepLyricSlots, createEqFilters, createLimiter, triggerSynthStep, SHOWCASE_TRACKS, EQ_PRESETS, AUTOEQ_PROFILES } = S;

  const PREFS_KEY = "sitara_tv_prefs_v6";
  const TV_I18N = {
    en: {
      navHome: "Home", navStage: "Now Playing", navEq: "Equalizer", navRemote: "Phone Remote", railStudio: "Web Studio",
      openStage: "Open Stage", playAlbum: "Play Album", pausePlayback: "Pause Playback", albumsHeading: "Albums", shelfHint: "Use Arrows · Enter to Play",
      eqConsoleTitle: "Acoustic Console", eqPresetsHeading: "Curve Preset", eqAutoEqHeading: "Headphone / Room Target",
      pureOn: "Pure Direct: On", pureOff: "Pure Direct: Off", pureReadout: "Pure Direct · 0.0 dB",
      remoteEyebrow: "SITARA CONNECT · LOCAL LAN", remoteHeading: "Pair Your Phone",
      remoteDesc: "Open Sitara on your phone or Web Studio on the same Wi-Fi network and enter this living-room pairing PIN.",
      jamSyncBtn: "Sync With Studio Tab", pinRefreshBtn: "New PIN", remoteGuideHeading: "Living-Room Controls",
      romOn: "Romanize: On", romOff: "Romanize: Off", langToggle: "বাংলা", themeLight: "Light", themeDark: "Dark",
      jamSynced: "Synced with Sitara Jam channel SITARA-ROOM.", jamListening: "Listening for phone controller on LAN & Jam channel SITARA-ROOM",
    },
    bn: {
      navHome: "হোম", navStage: "এখন চলছে", navEq: "ইকুয়ালাইজার", navRemote: "ফোন রিমোট", railStudio: "ওয়েব স্টুডিও",
      openStage: "স্টেজ খুলুন", playAlbum: "অ্যালবাম বাজান", pausePlayback: "বিরতি", albumsHeading: "অ্যালবাম", shelfHint: "অ্যারো ব্যবহার করুন · চালাতে Enter চাপুন",
      eqConsoleTitle: "অ্যাকুস্টিক কনসোল", eqPresetsHeading: "কার্ভ প্রিসেট", eqAutoEqHeading: "হেডফোন / রুম টার্গেট",
      pureOn: "পিওর ডাইরেক্ট: চালু", pureOff: "পিওর ডাইরেক্ট: বন্ধ", pureReadout: "পিওর ডাইরেক্ট · 0.0 dB",
      remoteEyebrow: "Sitara Connect · লোকাল LAN", remoteHeading: "ফোন পেয়ার করুন",
      remoteDesc: "একই Wi-Fi নেটওয়ার্কে ফোনে Sitara বা ওয়েব স্টুডিও খুলে এই ৬-সংখ্যার পিন লিখুন।",
      jamSyncBtn: "স্টুডিও ট্যাবের সাথে সিঙ্ক", pinRefreshBtn: "নতুন পিন", remoteGuideHeading: "লিভিং-রুম কন্ট্রোল",
      romOn: "লিপ্যন্তর: চালু", romOff: "লিপ্যন্তর: বন্ধ", langToggle: "English (ইংরেজি)", themeLight: "আর্কাইভাল লাইট", themeDark: "কার্বন ডার্ক",
      jamSynced: "Sitara জ্যাম চ্যানেল SITARA-ROOM-এ সিঙ্ক হয়েছে।", jamListening: "LAN ও SITARA-ROOM-এ ফোন কন্ট্রোলারের জন্য অপেক্ষায়",
    },
  };
  const tvStr = (k) => TV_I18N[state.lang]?.[k] || TV_I18N.en[k] || k;

  const tracks = S.cloneShowcaseTracks();
  const state = {
    view: "home",
    lang: "en",
    theme: "dark",
    focusedIdx: 0,
    playingIdx: 0,
    isPlaying: false,
    positionSec: 12,
    romanize: true,
    eqPreset: "flat",
    autoEqId: "off",
    eqBands: new Array(10).fill(0),
    pureMode: false,
    pin: "482910",
    jamCh: null,
    activeBgLayer: 0,
    hudTimer: null,
    audioCtx: null,
    masterGain: null,
    eqFilters: [],
    limiter: null,
    stepIdx: 0,
    lastStepAt: 0,
    lastRaf: performance.now(),
    gamepadRepeat: { dir: null, nextAt: 0, prevButtons: {} },
  };
  try {
    const saved = JSON.parse(localStorage.getItem(PREFS_KEY) || "null");
    if (saved) {
      if (saved.lang === "en" || saved.lang === "bn") state.lang = saved.lang;
      if (saved.theme === "dark" || saved.theme === "light") state.theme = saved.theme;
    }
  } catch { /* Ignore */ }
  const savePrefs = () => { try { localStorage.setItem(PREFS_KEY, JSON.stringify({ lang: state.lang, theme: state.theme })); } catch { /* Ignore */ } };

  const tvSlot = { host: $("tv-lyrics-list"), rows: [], lastActive: -1 };
  const curTrack = () => tracks[state.playingIdx] || tracks[0];
  const previewTrack = () => tracks[state.focusedIdx] || tracks[0];
  const curAutoEq = () => AUTOEQ_PROFILES.find((p) => p.id === state.autoEqId) || AUTOEQ_PROFILES[0];

  function effectiveBands() {
    if (state.pureMode) return new Array(10).fill(0);
    const ae = curAutoEq().bands;
    return state.eqBands.map((v, i) => Math.max(-12, Math.min(12, v + (ae[i] || 0))));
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
    let node = gain;
    for (const f of filters) { node.connect(f); node = f; }
    node.connect(limiter);
    limiter.connect(ctx.destination);
    state.audioCtx = ctx;
    state.masterGain = gain;
    state.eqFilters = filters;
    state.limiter = limiter;
    applyEq();
  }

  function applyEq() {
    const eff = effectiveBands();
    if (state.eqFilters.length && state.audioCtx) {
      state.eqFilters.forEach((f, i) => f.gain.setTargetAtTime(eff[i] || 0, state.audioCtx.currentTime, 0.025));
    }
    drawLogEqCurve($("tv-eq-curve"), eff, state.pureMode);
    const maxAbs = Math.max(...eff.map(Math.abs));
    const presetObj = EQ_PRESETS.find((p) => p.id === state.eqPreset);
    const presetName = state.lang === "bn" ? (presetObj?.bn || "কাস্টম") : (presetObj?.en || "Custom");
    const aeName = state.autoEqId === "off" ? "" : ` + ${curAutoEq().label.split(" ")[0]}`;
    setText("tv-eq-readout", state.pureMode ? tvStr("pureReadout") : `${presetName}${aeName} · ±${maxAbs.toFixed(1)} dB`);
    setText("tv-eq-pure", state.pureMode ? tvStr("pureOn") : tvStr("pureOff"));
    const tel = $("tv-stage-telemetry");
    if (tel) {
      tel.classList.toggle("is-pure", state.pureMode);
      setText("tv-stage-telemetry", state.pureMode ? "48 kHz · PURE DIRECT" : `${curTrack().formatLabel || "OPUS 160K"} · 48 kHz · ${state.autoEqId === "off" ? "DSP" : "AutoEQ"}`);
    }
  }

  function crossfadeBackdrop(url) {
    const imgA = $("tv-bg-a"), imgB = $("tv-bg-b");
    if (!imgA || !imgB || !url) return;
    const nextLayer = state.activeBgLayer === 0 ? 1 : 0;
    const incoming = nextLayer === 0 ? imgA : imgB;
    const outgoing = nextLayer === 0 ? imgB : imgA;
    if (incoming.getAttribute("src") === url && incoming.classList.contains("is-visible")) return;
    incoming.src = url;
    incoming.classList.add("is-visible");
    outgoing.classList.remove("is-visible");
    state.activeBgLayer = nextLayer;
  }

  function updateHero(tr) {
    if (!tr) return;
    setText("tv-hero-eyebrow", `${tr.album.toUpperCase()} · ${tr.bpm || 112} BPM`);
    setText("tv-hero-title", tr.title);
    setText("tv-hero-sub", `${tr.artist} · ${tr.year || 2026}`);
    setText("tv-hero-line", tr.lyrics?.[0]?.text || "");
    const heroImg = $("tv-hero-cover");
    if (heroImg) { heroImg.src = coverSrc(tr); heroImg.alt = `${tr.album} album cover`; }
    crossfadeBackdrop(coverSrc(tr));
  }

  function loadPlayingTrack(idx, autoPlay = true) {
    state.playingIdx = ((idx % tracks.length) + tracks.length) % tracks.length;
    state.focusedIdx = state.playingIdx;
    const tr = curTrack();
    state.positionSec = 2.0;
    const img = $("tv-stage-cover");
    if (img) { img.src = coverSrc(tr); img.alt = `${tr.title} sleeve`; }
    setText("tv-stage-title", tr.title);
    setText("tv-stage-artist", `${tr.artist} · ${tr.album}`);
    updateHero(tr);

    const hasNonLatin = trackHasNonLatin(tr);
    setHidden("tv-hud-rom", !hasNonLatin);
    setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff"));
    buildLyricRows(tvSlot, tr, "tv-lyric", hasNonLatin && state.romanize, transliterateText, (line) => {
      state.positionSec = line.t;
      syncTimeUI(true);
    });

    const sbLayer = $("tv-sb-layer");
    if (sbLayer) {
      const segs = tr.sponsorSegments || [];
      sbLayer.hidden = !segs.length;
      sbLayer.replaceChildren(...segs.map((seg) => el("div", {
        class: "scrubber-sb-band",
        dataset: { cat: seg.category || "sponsor" },
        style: { left: `${((seg.start / (tr.durationSec || 1)) * 100).toFixed(2)}%`, width: `${Math.max(1.2, ((seg.end - seg.start) / (tr.durationSec || 1)) * 100).toFixed(2)}%` },
      })));
    }

    if (autoPlay) {
      ensureAudio();
      state.isPlaying = true;
    }
    syncPlayUI();
    syncTimeUI(true);
    applyEq();
    updateMediaSession();
    broadcastJam();
  }

  function syncPlayUI() {
    const playBtn = $("tv-hud-play");
    if (playBtn) {
      playBtn.classList.toggle("is-playing", state.isPlaying);
      playBtn.setAttribute("aria-label", state.isPlaying ? "Pause" : "Play");
    }
    setText("tv-hero-play", state.isPlaying && state.focusedIdx === state.playingIdx ? tvStr("pausePlayback") : tvStr("playAlbum"));
  }

  function syncTimeUI(immediate = false) {
    const tr = curTrack(), dur = tr.durationSec || 1;
    const frac = Math.max(0, Math.min(1, state.positionSec / dur));
    $("tv-scrubber-track")?.style.setProperty("--progress", frac.toFixed(4));
    if ($("tv-scrubber")) $("tv-scrubber").value = String(Math.round(frac * 1000));
    setText("tv-elapsed", formatTime(state.positionSec));
    setText("tv-duration", formatTime(dur));
    stepLyricSlots([tvSlot], tr, state.positionSec, immediate, 0.38, -1, 0.06);
  }

  function wakeHud() {
    const hud = $("tv-stage-hud");
    if (!hud) return;
    hud.classList.remove("is-hidden");
    if (state.hudTimer) clearTimeout(state.hudTimer);
    if (state.view === "stage" && state.isPlaying) {
      state.hudTimer = setTimeout(() => {
        if (state.view === "stage" && state.isPlaying) hud.classList.add("is-hidden");
      }, 5000);
    }
  }

  function setView(viewName, focusTarget = null) {
    state.view = viewName;
    ["home", "stage", "eq", "remote"].forEach((k) => setHidden(`tv-view-${k}`, k !== viewName));
    $$("[data-tv-view]").forEach((b) => b.classList.toggle("is-active", b.dataset.tvView === viewName));
    if (viewName === "eq") drawLogEqCurve($("tv-eq-curve"), effectiveBands(), state.pureMode);
    if (viewName === "stage") {
      crossfadeBackdrop(coverSrc(curTrack()));
      syncTimeUI(true);
      wakeHud();
    } else if (viewName === "home") {
      updateHero(previewTrack());
    }
    if (focusTarget) focusElement(focusTarget);
  }

  /* ---- Spatial D-Pad Navigation Engine ---- */
  function getVisibleFocusables() {
    return Array.from($$("[data-tv-focus]")).filter((node) => {
      if (node.hidden || node.disabled) return false;
      let p = node;
      while (p && p !== document.body) {
        if (p.hidden || getComputedStyle(p).display === "none") return false;
        p = p.parentElement;
      }
      const r = node.getBoundingClientRect();
      return r.width > 0 && r.height > 0;
    });
  }

  function focusElement(node) {
    if (!node) return;
    $$(".is-tv-focused").forEach((n) => n.classList.remove("is-tv-focused"));
    node.classList.add("is-tv-focused");
    node.focus({ preventScroll: true });
    if (node.dataset.trackIdx !== undefined) {
      state.focusedIdx = Number(node.dataset.trackIdx);
      updateHero(tracks[state.focusedIdx]);
      syncPlayUI();
      node.scrollIntoView({ behavior: "smooth", inline: "center", block: "nearest" });
    }
    wakeHud();
  }

  function moveFocus(dir) {
    const items = getVisibleFocusables();
    if (!items.length) return;
    const cur = items.includes(document.activeElement) ? document.activeElement : (items.find((n) => n.classList.contains("is-tv-focused")) || items[0]);
    if (!cur) return focusElement(items[0]);

    const curGroup = cur.dataset.tvGroup;
    if (dir === "right" && curGroup === "rail") {
      const contentTarget = items.find((n) => n.dataset.tvGroup !== "rail" && (n.classList.contains("is-active") || n.id === "tv-hero-play" || n.id === "tv-hud-play" || n.id === "tv-eq-pure" || n.id === "tv-jam-sync")) || items.find((n) => n.dataset.tvGroup !== "rail");
      if (contentTarget) return focusElement(contentTarget);
    }

    const cr = cur.getBoundingClientRect();
    const cx = cr.left + cr.width * 0.5, cy = cr.top + cr.height * 0.5;
    let best = null, bestScore = Infinity;

    for (const cand of items) {
      if (cand === cur) continue;
      if (curGroup === "rail" && cand.dataset.tvGroup !== "rail" && (dir === "up" || dir === "down")) continue;
      const r = cand.getBoundingClientRect();
      const x = r.left + r.width * 0.5, y = r.top + r.height * 0.5;
      const dx = x - cx, dy = y - cy;
      let primary = 0, perp = 0;
      if (dir === "right") { if (dx <= 6) continue; primary = dx; perp = Math.abs(dy); }
      else if (dir === "left") { if (dx >= -6) continue; primary = -dx; perp = Math.abs(dy); }
      else if (dir === "down") { if (dy <= 6) continue; primary = dy; perp = Math.abs(dx); }
      else if (dir === "up") { if (dy >= -6) continue; primary = -dy; perp = Math.abs(dx); }
      const score = primary + perp * 2.4;
      if (score < bestScore) { bestScore = score; best = cand; }
    }

    if (!best && dir === "left" && curGroup !== "rail") {
      best = items.find((n) => n.dataset.tvGroup === "rail" && n.classList.contains("is-active")) || items.find((n) => n.dataset.tvGroup === "rail");
    }
    if (best) focusElement(best);
  }

  function handleBack() {
    if (state.view !== "home") {
      setView("home", $("tv-rail-home"));
    } else {
      focusElement($("tv-rail-home"));
    }
  }

  function activateFocused() {
    const cur = document.activeElement?.hasAttribute?.("data-tv-focus") ? document.activeElement : document.querySelector(".is-tv-focused");
    if (cur) cur.click();
  }

  function togglePlay() {
    ensureAudio();
    state.isPlaying = !state.isPlaying;
    syncPlayUI();
    wakeHud();
    updateMediaSession();
    broadcastJam();
  }

  function renderAlbumShelf() {
    const host = $("tv-album-shelf");
    if (!host) return;
    host.replaceChildren(...tracks.map((tr, i) => el("button", {
      type: "button",
      class: "tv-album-card",
      role: "listitem",
      dataset: { trackIdx: String(i), tvGroup: "home-shelf" },
      attrs: { "data-tv-focus": "" },
      onFocus: () => {
        state.focusedIdx = i;
        updateHero(tr);
        syncPlayUI();
      },
      onClick: () => {
        loadPlayingTrack(i, true);
        setView("stage", $("tv-hud-play"));
      },
    },
    el("div", { class: "tv-album-card__art" }, el("img", { src: coverSrc(tr), alt: tr.album })),
    el("span", { class: "tv-album-card__title", text: tr.album || tr.title }),
    el("span", { class: "tv-album-card__sub", text: tr.artist }),
    )));
  }

  function renderEqControls() {
    $("tv-eq-presets")?.replaceChildren(...EQ_PRESETS.slice(0, 8).map((p) => el("button", {
      type: "button",
      class: `tv-chip${state.eqPreset === p.id ? " is-active" : ""}`,
      dataset: { tvGroup: "eq-presets" },
      attrs: { "data-tv-focus": "" },
      text: state.lang === "bn" ? p.bn : p.en,
      onClick: () => {
        state.eqPreset = p.id;
        state.eqBands = [...p.bands];
        renderEqControls();
        applyEq();
      },
    })));
    $("tv-eq-autoeq")?.replaceChildren(...AUTOEQ_PROFILES.slice(0, 6).map((ae) => el("button", {
      type: "button",
      class: `tv-chip${state.autoEqId === ae.id ? " is-active" : ""}`,
      dataset: { tvGroup: "eq-autoeq" },
      attrs: { "data-tv-focus": "" },
      text: ae.label,
      onClick: () => {
        state.autoEqId = ae.id;
        renderEqControls();
        applyEq();
      },
    })));
  }

  function applyPrefs() {
    const root = document.documentElement;
    root.lang = state.lang;
    root.dataset.theme = state.theme;
    $("tv-meta-theme-color")?.setAttribute("content", state.theme === "light" ? "#F6F5F2" : "#08080A");
    $$("[data-tv-i18n]").forEach((n) => {
      n.textContent = tvStr(n.dataset.tvI18n);
    });
    const langBtn = $("tv-lang-toggle");
    if (langBtn) {
      langBtn.dataset.tvLang = state.lang === "bn" ? "en" : "bn";
      langBtn.setAttribute("aria-label", state.lang === "bn" ? "Switch language to English" : "Switch language to Bangla");
      const sp = langBtn.querySelector("span");
      if (sp) sp.textContent = tvStr("langToggle");
    }
    const themeBtn = $("tv-theme-toggle");
    if (themeBtn) {
      themeBtn.dataset.tvTheme = state.theme === "light" ? "dark" : "light";
      themeBtn.setAttribute("aria-label", state.theme === "light" ? "Switch to dark appearance" : "Switch to light appearance");
      const sp = themeBtn.querySelector("span");
      if (sp) sp.textContent = state.theme === "light" ? tvStr("themeDark") : tvStr("themeLight");
    }
    setText("tv-remote-status", state.jamCh ? tvStr("jamSynced") : tvStr("jamListening"));
    setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff"));
    renderEqControls();
    applyEq();
    syncPlayUI();
  }

  function broadcastJam() {
    if (!state.jamCh) return;
    state.jamCh.postMessage({ type: "sync", room: "SITARA-ROOM", trackId: curTrack().id, isPlaying: state.isPlaying, positionSec: state.positionSec, sentAt: Date.now() });
  }
  function connectJamSync() {
    if (typeof BroadcastChannel !== "function") return setText("tv-remote-status", "BroadcastChannel unavailable.");
    state.jamCh?.close?.();
    state.jamCh = new BroadcastChannel("sitara-jam-v5");
    state.jamCh.onmessage = (ev) => {
      const d = ev.data; if (!d || d.room !== "SITARA-ROOM") return;
      if (d.type === "hello") return broadcastJam();
      if (d.type === "sync") {
        if (d.trackId && curTrack().id !== d.trackId) {
          const i = tracks.findIndex((t) => t.id === d.trackId);
          if (i !== -1) loadPlayingTrack(i, Boolean(d.isPlaying));
        }
        if (typeof d.isPlaying === "boolean" && d.isPlaying !== state.isPlaying) {
          state.isPlaying = d.isPlaying; syncPlayUI();
        }
        if (typeof d.positionSec === "number" && Math.abs(state.positionSec - d.positionSec) > 1.5) {
          state.positionSec = d.positionSec; syncTimeUI(true);
        }
      }
    };
    state.jamCh.postMessage({ type: "hello", room: "SITARA-ROOM" });
    setText("tv-remote-status", tvStr("jamSynced"));
  }

  function updateMediaSession() {
    if (!("mediaSession" in navigator)) return;
    const tr = curTrack();
    try {
      navigator.mediaSession.metadata = new MediaMetadata({
        title: tr.title, artist: tr.artist, album: tr.album,
        artwork: [{ src: coverSrc(tr), sizes: "512x512", type: "image/jpeg" }],
      });
      navigator.mediaSession.playbackState = state.isPlaying ? "playing" : "paused";
      navigator.mediaSession.setActionHandler("play", () => { if (!state.isPlaying) togglePlay(); });
      navigator.mediaSession.setActionHandler("pause", () => { if (state.isPlaying) togglePlay(); });
      navigator.mediaSession.setActionHandler("previoustrack", () => loadPlayingTrack(state.playingIdx - 1, true));
      navigator.mediaSession.setActionHandler("nexttrack", () => loadPlayingTrack(state.playingIdx + 1, true));
    } catch { /* Ignore */ }
  }

  function pollGamepad(now) {
    const pads = navigator.getGamepads?.();
    if (!pads) return;
    const pad = Array.from(pads).find((p) => p && p.connected);
    if (!pad) return;
    const b = (idx) => Boolean(pad.buttons?.[idx]?.pressed);
    const axX = pad.axes?.[0] || 0, axY = pad.axes?.[1] || 0;
    const dir = b(12) || axY < -0.55 ? "up" : b(13) || axY > 0.55 ? "down" : b(14) || axX < -0.55 ? "left" : b(15) || axX > 0.55 ? "right" : null;
    if (dir) {
      if (state.gamepadRepeat.dir !== dir || now >= state.gamepadRepeat.nextAt) {
        moveFocus(dir);
        state.gamepadRepeat.nextAt = now + (state.gamepadRepeat.dir === dir ? 140 : 360);
        state.gamepadRepeat.dir = dir;
      }
    } else {
      state.gamepadRepeat.dir = null;
    }
    const edge = (idx, fn) => {
      const down = b(idx);
      if (down && !state.gamepadRepeat.prevButtons[idx]) fn();
      state.gamepadRepeat.prevButtons[idx] = down;
    };
    edge(0, activateFocused);
    edge(1, handleBack);
    edge(9, togglePlay);
    edge(2, togglePlay);
  }

  function frame(now) {
    const dt = Math.min(0.1, (now - state.lastRaf) / 1000);
    state.lastRaf = now;
    pollGamepad(now);

    if (state.isPlaying) {
      const tr = curTrack();
      state.positionSec += dt;
      if (state.positionSec >= tr.durationSec) loadPlayingTrack(state.playingIdx + 1, true);
      else {
        const stepMs = (60 / ((tr.bpm || 112) * 2)) * 1000;
        if (now - state.lastStepAt >= stepMs && state.audioCtx && state.masterGain) {
          state.lastStepAt = now;
          triggerSynthStep(state.audioCtx, state.masterGain, tr, state.stepIdx++);
        }
        syncTimeUI(false);
      }
    }
    requestAnimationFrame(frame);
  }

  function init() {
    renderAlbumShelf();
    renderEqControls();
    loadPlayingTrack(0, false);

    $$("[data-tv-view]").forEach((btn) => btn.addEventListener("click", () => {
      setView(btn.dataset.tvView, btn);
    }));

    $("tv-hero-play")?.addEventListener("click", () => {
      if (state.isPlaying && state.focusedIdx === state.playingIdx) togglePlay();
      else { loadPlayingTrack(state.focusedIdx, true); setView("stage", $("tv-hud-play")); }
    });
    $("tv-hero-open-stage")?.addEventListener("click", () => setView("stage", $("tv-hud-play")));
    $("tv-hud-play")?.addEventListener("click", togglePlay);
    $("tv-hud-prev")?.addEventListener("click", () => loadPlayingTrack(state.playingIdx - 1, true));
    $("tv-hud-next")?.addEventListener("click", () => loadPlayingTrack(state.playingIdx + 1, true));
    $("tv-hud-rom")?.addEventListener("click", () => {
      state.romanize = !state.romanize;
      setText("tv-hud-rom", state.romanize ? tvStr("romOn") : tvStr("romOff"));
      buildLyricRows(tvSlot, curTrack(), "tv-lyric", trackHasNonLatin(curTrack()) && state.romanize, transliterateText, (line) => {
        state.positionSec = line.t; syncTimeUI(true);
      });
      syncTimeUI(true);
    });
    $("tv-lang-toggle")?.addEventListener("click", () => {
      state.lang = state.lang === "bn" ? "en" : "bn";
      savePrefs();
      applyPrefs();
    });
    $("tv-theme-toggle")?.addEventListener("click", () => {
      state.theme = state.theme === "light" ? "dark" : "light";
      savePrefs();
      applyPrefs();
    });
    $("tv-scrubber")?.addEventListener("input", (e) => {
      state.positionSec = (Number(e.target.value) / 1000) * (curTrack().durationSec || 1);
      syncTimeUI(true); wakeHud();
    });
    $("tv-eq-pure")?.addEventListener("click", () => { state.pureMode = !state.pureMode; applyEq(); });
    $("tv-jam-sync")?.addEventListener("click", connectJamSync);
    $("tv-pin-refresh")?.addEventListener("click", () => {
      const code = String(Math.floor(100000 + Math.random() * 900000));
      state.pin = code;
      setText("tv-pair-pin", `${code.slice(0, 3)} ${code.slice(3)}`);
    });

    document.addEventListener("keydown", (e) => {
      wakeHud();
      if (e.key === "ArrowUp") { e.preventDefault(); moveFocus("up"); }
      else if (e.key === "ArrowDown") { e.preventDefault(); moveFocus("down"); }
      else if (e.key === "ArrowLeft") { e.preventDefault(); moveFocus("left"); }
      else if (e.key === "ArrowRight") { e.preventDefault(); moveFocus("right"); }
      else if (e.key === "Enter" || e.code === "Space") {
        if (e.code === "Space" && state.view === "stage") { e.preventDefault(); togglePlay(); return; }
        e.preventDefault(); activateFocused();
      } else if (e.key === "Backspace" || e.key === "Escape") {
        e.preventDefault(); handleBack();
      } else if (e.key === "MediaPlayPause") { e.preventDefault(); togglePlay(); }
      else if (e.key === "MediaTrackNext") { e.preventDefault(); loadPlayingTrack(state.playingIdx + 1, true); }
      else if (e.key === "MediaTrackPrevious") { e.preventDefault(); loadPlayingTrack(state.playingIdx - 1, true); }
    });

    ["mousemove", "mousedown", "touchstart"].forEach((ev) => document.addEventListener(ev, wakeHud, { passive: true }));
    window.addEventListener("gamepadconnected", () => setText("tv-input-status", "GAMEPAD · 48 kHz"));
    window.addEventListener("gamepaddisconnected", () => setText("tv-input-status", "D-PAD · 48 kHz"));
    window.addEventListener("resize", () => { if (state.view === "eq") drawLogEqCurve($("tv-eq-curve"), effectiveBands(), state.pureMode); });

    applyPrefs();
    focusElement($("tv-hero-play"));
    window.SitaraCore?.initWasm?.().catch(() => {});
    requestAnimationFrame(frame);
  }

  init();
})();
