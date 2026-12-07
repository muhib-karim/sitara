/* Sitara v3.0 APEX Homepage Runtime (WebGL2 Liquid Glass + Live Feathered Karaoke + 5-Node Signal Path) */
(() => {
  "use strict";

  const reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");
  const isReducedMotion = () => reducedMotionQuery.matches;

  /* --------------------------------------------------------------------------
   * 1. Showcase Tracks & Multi-Script Lyrics Data
   * ------------------------------------------------------------------------ */
  const TRACKS = [
    {
      id: "starlight-drift",
      lang: "en",
      rtl: false,
      scriptLabel: "English · Streaming TTML sweep",
      title: "Starlight Drift",
      artist: "Orchid Lane · Nocturne Sessions",
      bpm: 118,
      durationSec: 96,
      palette: ["#FA2D48", "#FFD166", "#4A122C"],
      mesh: ["#E4234A", "#F4861E", "#641A4E", "#1A0E2C"],
      glow: "rgba(235, 58, 86, 0.54)",
      scale: [220.0, 261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33],
      chords: [
        [220.0, 261.63, 329.63, 392.0],
        [174.61, 220.0, 261.63, 329.63],
        [196.0, 246.94, 293.66, 392.0],
        [164.81, 246.94, 293.66, 329.63],
      ],
      arpPattern: [0, 2, 4, 6, 5, 4, 2, 7],
      waveType: "triangle",
      lyrics: [
        { t: 0, text: "Under a sky of crimson glass and quiet gold", rom: "" },
        { t: 10, text: "Every little star remembers how the chorus rose", rom: "" },
        { t: 20, text: "Spinning on an orbit built to carry every tone", rom: "" },
        { t: 30, text: "Nothing in the signal fades when midnight settles low", rom: "" },
        { t: 42, text: "Hold the tempo steady while the city drifts to sleep", rom: "" },
        { t: 54, text: "Warm acoustic embers glowing underneath the beat", rom: "" },
        { t: 68, text: "Every screen illuminates the rhythm in your hands", rom: "" },
        { t: 82, text: "Starlight keeps the melody alive across the night", rom: "" },
      ],
    },
    {
      id: "meghla-akash",
      lang: "bn",
      rtl: false,
      scriptLabel: "বাংলা · Offline transliteration sweep",
      title: "মেঘলা আকাশ",
      artist: "Srabon Collective · Monsoon Letters",
      bpm: 96,
      durationSec: 96,
      palette: ["#2AD6C4", "#B8F8F0", "#0A3242"],
      mesh: ["#0E9F9B", "#2EE0CE", "#13426B", "#081C2E"],
      glow: "rgba(38, 212, 198, 0.5)",
      scale: [261.63, 293.66, 329.63, 392.0, 440.0, 523.25, 587.33, 659.25],
      chords: [
        [196.0, 261.63, 329.63, 392.0],
        [174.61, 220.0, 293.66, 349.23],
        [164.81, 246.94, 329.63, 392.0],
        [146.83, 220.0, 261.63, 329.63],
      ],
      arpPattern: [0, 1, 3, 4, 5, 4, 3, 2],
      waveType: "sine",
      lyrics: [
        { t: 0, text: "মেঘলা আকাশে জমে থাকা সুর", rom: "Meghla akashe jome thaka shur" },
        { t: 12, text: "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", rom: "Brishti photay baje ochena nupur" },
        { t: 24, text: "জানালার পাশে নীরব সন্ধ্যাতারা", rom: "Janalar pashe nirob shondhyatara" },
        { t: 36, text: "ধীরে ধীরে ভেসে যায় গানের ধারা", rom: "Dhire dhire bheshe jay ganer dhara" },
        { t: 48, text: "আলোর রেখায় আঁকা মৃদু কম্পন", rom: "Alor rekhay anka mridu kompon" },
        { t: 60, text: "রাতের বুকে জাগে চেনা গুঞ্জন", rom: "Rater buke jage chena gunjon" },
        { t: 74, text: "তারার কক্ষপথে বাজে মনসুন গান", rom: "Tarar kokkhopothe baje monsoon gaan" },
      ],
    },
    {
      id: "shaam-e-sitara",
      lang: "ur",
      rtl: true,
      scriptLabel: "اردو RTL · Right-aligned offline transliteration",
      title: "شامِ ستارہ",
      artist: "Noor Ensemble · Indigo Ink",
      bpm: 104,
      durationSec: 96,
      palette: ["#9B7BFF", "#F0D4FF", "#281352"],
      mesh: ["#784CE8", "#D9468F", "#2D1666", "#13092C"],
      glow: "rgba(155, 110, 255, 0.52)",
      scale: [220.0, 233.08, 277.18, 293.66, 329.63, 349.23, 415.3, 440.0],
      chords: [
        [220.0, 277.18, 329.63, 415.3],
        [174.61, 220.0, 277.18, 349.23],
        [196.0, 233.08, 293.66, 349.23],
        [164.81, 220.0, 277.18, 329.63],
      ],
      arpPattern: [0, 2, 3, 4, 6, 5, 4, 2],
      waveType: "triangle",
      lyrics: [
        { t: 0, text: "شام کے سائے میں چمکا ایک ستارہ", rom: "Shaam ke saaye mein chamka ek sitara" },
        { t: 12, text: "خاموش رات میں گونجا ساز تمہارا", rom: "Khamosh raat mein goonja saaz tumhara" },
        { t: 24, text: "ہلکی سی روشنی دل کے قریب آئی", rom: "Halki si roshni dil ke qareeb aayi" },
        { t: 36, text: "ہر ایک دھن نے نئی داستان سنائی", rom: "Har ek dhun ne nayi dastaan sunayi" },
        { t: 48, text: "تاروں کے مدار میں بہتی ہے صدا", rom: "Taaron ke madaar mein behti hai sadaa" },
        { t: 62, text: "رات کی گود میں جاگی میٹھی نوا", rom: "Raat ki god mein jaagi meethi nawaa" },
        { t: 76, text: "ستارہ روشن رہے صبح ہونے تک", rom: "Sitara roshan rahe subah hone tak" },
      ],
    },
    {
      id: "hoshizora-orbital",
      lang: "ja",
      rtl: false,
      scriptLabel: "日本語 · Offline Romaji karaoke sweep",
      title: "星空オービタル",
      artist: "Aoi Haru · Harbour Lights",
      bpm: 124,
      durationSec: 96,
      palette: ["#4AA4FF", "#CDE8FF", "#10285A"],
      mesh: ["#2074F0", "#38D0FF", "#18337A", "#0A1538"],
      glow: "rgba(68, 162, 255, 0.52)",
      scale: [293.66, 329.63, 369.99, 440.0, 493.88, 587.33, 659.25, 739.99],
      chords: [
        [246.94, 293.66, 369.99, 440.0],
        [196.0, 246.94, 293.66, 369.99],
        [220.0, 277.18, 329.63, 440.0],
        [185.0, 220.0, 293.66, 369.99],
      ],
      arpPattern: [0, 3, 5, 7, 6, 4, 3, 5],
      waveType: "sine",
      lyrics: [
        { t: 0, text: "星空の軌道をなぞる静かなビート", rom: "Hoshizora no kidou o nazoru shizuka na biito" },
        { t: 12, text: "港の灯りがリズムに揺れている", rom: "Minato no akari ga rizumu ni yurete iru" },
        { t: 24, text: "夜風をすり抜けて響く透明な声", rom: "Yokaze o surinukete hibiku toumei na koe" },
        { t: 36, text: "光る言葉たちが今重なり合う", rom: "Hikaru kotobatachi ga ima kasanariau" },
        { t: 48, text: "途切れないメロディが街を包む", rom: "Togirenai merodi ga machi o tsutsumu" },
        { t: 62, text: "指先ひとつで音色がほどける", rom: "Yubisaki hitotsu de neiro ga hodokeru" },
        { t: 76, text: "朝焼けまで続く僕らのオービット", rom: "Asayake made tsuzuku bokura no oobitto" },
      ],
    },
  ];

  const EQ_FREQS = [31.25, 62.5, 125, 250, 500, 1000, 2000, 4000, 8000, 16000];
  const EQ_LABELS = ["31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k"];
  const EQ_PRESETS = {
    flat: [0, 0, 0, 0, 0, 0, 0, 0, 0, 0],
    bass: [6, 5, 4, 2, 0, 0, 0, 0, 0, 0],
    vocal: [-2, -2, -1, 1, 3, 4, 3, 1, 0, -1],
    electronic: [5, 4, 1, 0, -2, 1, 0, 2, 4, 5],
    latenight: [-4, -3, -1, 0, 1, 2, 2, 0, -2, -3],
  };

  /* --------------------------------------------------------------------------
   * 2. Web Audio Polyphonic Synthesizer + 10-Band EQ + Pure Bypass + Analyser
   * ------------------------------------------------------------------------ */
  const audio = {
    ctx: null,
    masterGain: null,
    pureGain: null,
    dspSendGain: null,
    preampGain: null,
    filters: [],
    limiter: null,
    outGain: null,
    analyser: null,
    freqData: null,
    isPlaying: false,
    pureBypass: false,
    trackIdx: 0,
    positionSec: 12,
    stepIndex: 0,
    lastStepAt: 0,
    lastTickAt: 0,
    eqBands: [...EQ_PRESETS.flat],
  };

  function ensureAudioGraph() {
    if (audio.ctx) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;

    const ctx = new AudioCtx();
    const masterGain = ctx.createGain();
    masterGain.gain.value = 0.42;

    const pureGain = ctx.createGain();
    pureGain.gain.value = audio.pureBypass ? 1.0 : 0.0;

    const dspSendGain = ctx.createGain();
    dspSendGain.gain.value = audio.pureBypass ? 0.0 : 1.0;

    const preampGain = ctx.createGain();
    preampGain.gain.value = 1.0;

    const filters = EQ_FREQS.map((freq, idx) => {
      const f = ctx.createBiquadFilter();
      f.type = "peaking";
      f.frequency.value = freq;
      f.Q.value = 1.4;
      f.gain.value = audio.eqBands[idx];
      return f;
    });

    const limiter = ctx.createDynamicsCompressor();
    limiter.threshold.value = -3;
    limiter.knee.value = 6;
    limiter.ratio.value = 12;
    limiter.attack.value = 0.003;
    limiter.release.value = 0.14;

    const outGain = ctx.createGain();
    outGain.gain.value = 1.0;

    const analyser = ctx.createAnalyser();
    analyser.fftSize = 128;
    analyser.smoothingTimeConstant = 0.82;

    masterGain.connect(pureGain);
    pureGain.connect(outGain);

    masterGain.connect(dspSendGain);
    dspSendGain.connect(preampGain);
    let node = preampGain;
    for (const filter of filters) {
      node.connect(filter);
      node = filter;
    }
    node.connect(limiter);
    limiter.connect(outGain);
    outGain.connect(analyser);
    analyser.connect(ctx.destination);

    audio.ctx = ctx;
    audio.masterGain = masterGain;
    audio.pureGain = pureGain;
    audio.dspSendGain = dspSendGain;
    audio.preampGain = preampGain;
    audio.filters = filters;
    audio.limiter = limiter;
    audio.outGain = outGain;
    audio.analyser = analyser;
    audio.freqData = new Uint8Array(analyser.frequencyBinCount);
    applyEqToGraph();
  }

  function applyEqToGraph() {
    const maxBoost = Math.max(0, ...audio.eqBands);
    const preampDb = -maxBoost;
    const readout = document.getElementById("stage-eq-readout");
    if (readout) {
      readout.textContent = audio.pureBypass
        ? "Pure Bypass active · EQ bypassed"
        : `Preamp ${preampDb} dB · Limiter active`;
    }
    if (audio.ctx) {
      const now = audio.ctx.currentTime;
      audio.pureGain.gain.setTargetAtTime(audio.pureBypass ? 1.0 : 0.0, now, 0.02);
      audio.dspSendGain.gain.setTargetAtTime(audio.pureBypass ? 0.0 : 1.0, now, 0.02);
      audio.preampGain.gain.setTargetAtTime(Math.pow(10, preampDb / 20), now, 0.03);
      audio.filters.forEach((f, i) => {
        f.gain.setTargetAtTime(audio.eqBands[i], now, 0.03);
      });
    }
    renderHeroSignalChain();
  }

  function triggerSynthStep(track, step) {
    if (!audio.ctx || audio.ctx.state !== "running") return;
    const ctx = audio.ctx;
    const now = ctx.currentTime;
    const beatSec = 60 / track.bpm;
    const chord = track.chords[Math.floor(step / 8) % track.chords.length];

    if (step % 8 === 0) {
      chord.forEach((freq, idx) => {
        const osc = ctx.createOscillator();
        const gain = ctx.createGain();
        const lp = ctx.createBiquadFilter();
        osc.type = idx % 2 === 0 ? "sine" : track.waveType;
        osc.frequency.setValueAtTime(freq, now);
        lp.type = "lowpass";
        lp.frequency.setValueAtTime(1400, now);
        gain.gain.setValueAtTime(0.0001, now);
        gain.gain.linearRampToValueAtTime(0.075, now + 0.14);
        gain.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 3.85);
        osc.connect(lp);
        lp.connect(gain);
        gain.connect(audio.masterGain);
        osc.start(now);
        osc.stop(now + beatSec * 4.0);
      });
    }

    if (step % 4 === 0) {
      const bassOsc = ctx.createOscillator();
      const bassGain = ctx.createGain();
      bassOsc.type = "sine";
      bassOsc.frequency.setValueAtTime(chord[0] * 0.5, now);
      bassGain.gain.setValueAtTime(0.0001, now);
      bassGain.gain.linearRampToValueAtTime(0.18, now + 0.03);
      bassGain.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 1.65);
      bassOsc.connect(bassGain);
      bassGain.connect(audio.masterGain);
      bassOsc.start(now);
      bassOsc.stop(now + beatSec * 1.8);
    }

    const arpFreq = track.scale[track.arpPattern[step % track.arpPattern.length] % track.scale.length];
    const arpOsc = ctx.createOscillator();
    const arpGain = ctx.createGain();
    arpOsc.type = track.waveType;
    arpOsc.frequency.setValueAtTime(arpFreq, now);
    arpGain.gain.setValueAtTime(0.0001, now);
    arpGain.gain.linearRampToValueAtTime(0.095, now + 0.015);
    arpGain.gain.exponentialRampToValueAtTime(0.0001, now + beatSec * 0.85);
    arpOsc.connect(arpGain);
    arpGain.connect(audio.masterGain);
    arpOsc.start(now);
    arpOsc.stop(now + beatSec * 0.95);

    if (step % 2 === 1) {
      const hatOsc = ctx.createOscillator();
      const hatGain = ctx.createGain();
      hatOsc.type = "triangle";
      hatOsc.frequency.setValueAtTime(5200, now);
      hatOsc.frequency.exponentialRampToValueAtTime(1400, now + 0.035);
      hatGain.gain.setValueAtTime(0.018, now);
      hatGain.gain.exponentialRampToValueAtTime(0.0001, now + 0.04);
      hatOsc.connect(hatGain);
      hatGain.connect(audio.masterGain);
      hatOsc.start(now);
      hatOsc.stop(now + 0.045);
    }
  }

  function formatTime(sec) {
    const s = Math.max(0, Math.floor(sec));
    const m = Math.floor(s / 60);
    const rem = s % 60;
    return `${m}:${rem < 10 ? "0" : ""}${rem}`;
  }

  /* --------------------------------------------------------------------------
   * 3. Header Scroll State & Mobile Navigation
   * ------------------------------------------------------------------------ */
  const header = document.getElementById("site-header");
  const navToggle = document.getElementById("nav-toggle");
  const primaryNav = document.getElementById("primary-nav");

  function syncHeaderScroll() {
    if (!header) return;
    header.classList.toggle("is-scrolled", window.scrollY > 18);
  }
  window.addEventListener("scroll", syncHeaderScroll, { passive: true });
  syncHeaderScroll();

  if (navToggle && primaryNav) {
    navToggle.addEventListener("click", () => {
      const open = primaryNav.classList.toggle("is-open");
      navToggle.setAttribute("aria-expanded", String(open));
    });
    primaryNav.querySelectorAll("a").forEach((link) => {
      link.addEventListener("click", () => {
        primaryNav.classList.remove("is-open");
        navToggle.setAttribute("aria-expanded", "false");
      });
    });
  }

  /* --------------------------------------------------------------------------
   * 4. Hero WebGL2 Shader Backdrop + Orbital Starlight Canvas + Cover Art
   * ------------------------------------------------------------------------ */
  const heroShaderCanvas = document.getElementById("hero-shader-canvas");
  let heroShaderEngine = null;
  if (heroShaderCanvas && window.SitaraShader && window.SitaraShader.AmbientShaderEngine) {
    heroShaderEngine = new window.SitaraShader.AmbientShaderEngine(heroShaderCanvas);
  }

  const heroCanvas = document.getElementById("hero-canvas");
  const heroCtx = heroCanvas ? heroCanvas.getContext("2d") : null;
  const coverCanvas = document.getElementById("stage-cover");
  const coverCtx = coverCanvas ? coverCanvas.getContext("2d") : null;
  const coverWrap = document.getElementById("stage-cover-wrap");

  const stars = Array.from({ length: 38 }, (_, i) => ({
    x: ((i * 73.13) % 100) / 100,
    y: ((i * 41.79) % 100) / 100,
    r: 0.7 + ((i * 17) % 10) * 0.12,
    phase: i * 0.9,
  }));

  function resizeHeroCanvases() {
    if (heroShaderEngine) heroShaderEngine.resize();
    if (!heroCanvas || !heroCtx) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const rect = heroCanvas.getBoundingClientRect();
    heroCanvas.width = Math.max(1, Math.floor(rect.width * dpr));
    heroCanvas.height = Math.max(1, Math.floor(rect.height * dpr));
    heroCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  window.addEventListener("resize", resizeHeroCanvases);
  resizeHeroCanvases();

  function applyTrackAtmosphere(track, immediate = false) {
    const root = document.documentElement.style;
    root.setProperty("--mesh-1", track.mesh[0]);
    root.setProperty("--mesh-2", track.mesh[1]);
    root.setProperty("--mesh-3", track.mesh[2]);
    root.setProperty("--cover-glow", track.glow);
    if (heroShaderEngine) {
      heroShaderEngine.setPalette(track.mesh, immediate);
    }
  }

  function drawHeroBackdrop(timeSec, energy) {
    if (!heroCanvas || !heroCtx) return;
    const w = heroCanvas.clientWidth;
    const h = heroCanvas.clientHeight;
    heroCtx.clearRect(0, 0, w, h);

    stars.forEach((s) => {
      const alpha = isReducedMotion()
        ? 0.2
        : 0.12 + 0.16 * Math.sin(timeSec * 0.65 + s.phase) + energy * 0.16;
      heroCtx.fillStyle = `rgba(255, 250, 245, ${alpha.toFixed(3)})`;
      heroCtx.beginPath();
      heroCtx.arc(s.x * w, s.y * h, s.r, 0, Math.PI * 2);
      heroCtx.fill();
    });

    const cx = w * 0.5;
    const cy = Math.min(h * 0.26, 230);
    heroCtx.save();
    heroCtx.translate(cx, cy);
    heroCtx.rotate((-20 * Math.PI) / 180);

    const rx = Math.min(w * 0.44, 540) * (1 + energy * 0.03);
    const ry = rx * 0.24;
    heroCtx.strokeStyle = "rgba(255, 255, 255, 0.11)";
    heroCtx.lineWidth = 1;
    heroCtx.beginPath();
    heroCtx.ellipse(0, 0, rx, ry, 0, 0, Math.PI * 2);
    heroCtx.stroke();

    const orbitAngle = isReducedMotion() ? -0.45 : timeSec * 0.2;
    heroCtx.fillStyle = "rgba(255, 255, 255, 0.72)";
    heroCtx.beginPath();
    heroCtx.arc(Math.cos(orbitAngle) * rx, Math.sin(orbitAngle) * ry, 2.4 + energy * 2, 0, Math.PI * 2);
    heroCtx.fill();
    heroCtx.restore();
  }

  function drawCoverArt(track, timeSec, energy) {
    if (!coverCtx || !coverCanvas) return;
    const s = coverCanvas.width;
    const [c1, c2, c3] = track.palette;

    const base = coverCtx.createLinearGradient(0, 0, s, s);
    base.addColorStop(0, c1);
    base.addColorStop(0.58, c3);
    base.addColorStop(1, "#0B0A12");
    coverCtx.fillStyle = base;
    coverCtx.fillRect(0, 0, s, s);

    const orbA = coverCtx.createRadialGradient(s * 0.26, s * 0.24, s * 0.04, s * 0.3, s * 0.28, s * 0.65);
    orbA.addColorStop(0, c2);
    orbA.addColorStop(0.45, c1);
    orbA.addColorStop(1, "rgba(0,0,0,0)");
    coverCtx.globalAlpha = 0.72;
    coverCtx.fillStyle = orbA;
    coverCtx.fillRect(0, 0, s, s);

    const orbB = coverCtx.createRadialGradient(s * 0.78, s * 0.76, s * 0.03, s * 0.75, s * 0.74, s * 0.52);
    orbB.addColorStop(0, c2);
    orbB.addColorStop(1, "rgba(0,0,0,0)");
    coverCtx.globalAlpha = 0.32 + energy * 0.16;
    coverCtx.fillStyle = orbB;
    coverCtx.fillRect(0, 0, s, s);
    coverCtx.globalAlpha = 1;

    coverCtx.save();
    coverCtx.translate(s / 2, s / 2);
    coverCtx.rotate((-22 * Math.PI) / 180 + (audio.isPlaying && !isReducedMotion() ? Math.sin(timeSec * 0.45) * 0.06 : 0));
    coverCtx.strokeStyle = "rgba(255, 255, 255, 0.42)";
    coverCtx.lineWidth = s * 0.006;
    coverCtx.beginPath();
    coverCtx.ellipse(0, 0, s * 0.38, s * 0.12, 0, 0, Math.PI * 2);
    coverCtx.stroke();
    coverCtx.restore();

    coverCtx.save();
    coverCtx.translate(s / 2, s / 2);
    const scale = (s / 160) * (1 + energy * 0.05);
    coverCtx.scale(scale, scale);
    coverCtx.translate(-54, -54);

    coverCtx.fillStyle = "rgba(255, 255, 255, 0.94)";
    coverCtx.beginPath();
    coverCtx.moveTo(54, 22);
    coverCtx.quadraticCurveTo(55, 38.74, 64.72, 46.76);
    coverCtx.quadraticCurveTo(51.65, 53.33, 37.67, 57.69);
    coverCtx.quadraticCurveTo(31.13, 54.54, 22, 54);
    coverCtx.quadraticCurveTo(52.2, 52.2, 54, 22);
    coverCtx.fill();

    coverCtx.fillStyle = "rgba(255, 255, 255, 0.68)";
    coverCtx.beginPath();
    coverCtx.moveTo(70.33, 50.31);
    coverCtx.quadraticCurveTo(76.87, 53.46, 86, 54);
    coverCtx.quadraticCurveTo(55.8, 55.8, 54, 86);
    coverCtx.quadraticCurveTo(53, 69.26, 43.28, 61.24);
    coverCtx.quadraticCurveTo(57.25, 56.89, 70.33, 50.31);
    coverCtx.fill();
    coverCtx.restore();
  }

  /* --------------------------------------------------------------------------
   * 5. Hero Live Stage UI Wiring (Karaoke Sweep, 5-Node Signal Path & EQ)
   * ------------------------------------------------------------------------ */
  const stageTitle = document.getElementById("stage-title");
  const stageArtist = document.getElementById("stage-artist");
  const stageElapsed = document.getElementById("stage-elapsed");
  const stageRemaining = document.getElementById("stage-remaining");
  const stageScrubber = document.getElementById("stage-scrubber");
  const stageScrubberTrack = document.getElementById("stage-scrubber-track");
  const stageLyricsTrack = document.getElementById("stage-lyrics-track");
  const stageLyricsList = document.getElementById("stage-lyrics-list");
  const stageRomanize = document.getElementById("stage-romanize");
  const btnPlay = document.getElementById("btn-play");
  const btnPrev = document.getElementById("btn-prev");
  const btnNext = document.getElementById("btn-next");
  const heroSignalPill = document.getElementById("hero-signal-pill");
  const heroSignalPillText = document.getElementById("hero-signal-pill-text");
  const heroPureToggle = document.getElementById("hero-pure-toggle");

  function renderHeroSignalChain() {
    const sr = audio.ctx ? `${(audio.ctx.sampleRate / 1000).toFixed(audio.ctx.sampleRate % 1000 === 0 ? 0 : 1)}kHz` : "48kHz";
    const pure = audio.pureBypass;

    if (heroSignalPill) {
      heroSignalPill.classList.toggle("is-pure", pure);
      heroSignalPill.setAttribute("aria-pressed", String(pure));
    }
    if (heroSignalPillText) {
      heroSignalPillText.textContent = pure
        ? `FLAC / OPUS → PURE → ${sr}`
        : `FLAC / OPUS → DSP → PURE`;
    }
    if (heroPureToggle) heroPureToggle.checked = pure;

    const verdict = document.getElementById("hero-signal-verdict");
    if (verdict) {
      verdict.textContent = pure
        ? `Pure Bypass Active: Bit-clean Web Audio routed directly to ${sr} output.`
        : `5-Node Photon Signal Path: 32-bit float Web Audio DSP active at ${sr}.`;
    }

    const host = document.getElementById("hero-signal-chain");
    if (!host) return;
    const activeBands = audio.eqBands.filter((v) => v !== 0).length;
    const nodes = [
      { title: "1. Source", desc: "FLAC / OPUS / Web Audio PCM", status: pure ? "PURE" : "32-BIT FLOAT", mode: pure ? "pure" : "active" },
      { title: "2. 10-Band EQ", desc: `${activeBands} tuned bands`, status: pure ? "BYPASSED" : "ACTIVE", mode: pure ? "bypassed" : "active" },
      { title: "3. Spatial & Warmth", desc: "Haas stage + tube curve", status: pure ? "BYPASSED" : "STUDIO READY", mode: pure ? "bypassed" : "active" },
      { title: "4. Limiter & AutoMix", desc: "Equal-power cos/sin decks", status: pure ? "BYPASSED" : "PROTECTED", mode: pure ? "bypassed" : "active" },
      { title: "5. Audio Output", desc: `Stereo ${sr} Destination`, status: pure ? "BIT-CLEAN" : "RUNNING", mode: pure ? "pure" : "active" },
    ];
    host.innerHTML = "";
    nodes.forEach((n) => {
      const li = document.createElement("li");
      li.className = `hero-signal-node${n.mode === "pure" ? " is-pure" : ""}${n.mode === "bypassed" ? " is-bypassed" : ""}`;
      li.innerHTML = `<span class="hero-signal-node__title"></span><span class="hero-signal-node__desc"></span><span class="hero-signal-node__status tabular"></span>`;
      li.children[0].textContent = n.title;
      li.children[1].textContent = n.desc;
      li.children[2].textContent = n.status;
      host.appendChild(li);
    });
  }

  function toggleHeroPureBypass(force) {
    audio.pureBypass = typeof force === "boolean" ? force : !audio.pureBypass;
    applyEqToGraph();
  }

  if (heroSignalPill) heroSignalPill.addEventListener("click", () => toggleHeroPureBypass());
  if (heroPureToggle) heroPureToggle.addEventListener("change", () => toggleHeroPureBypass(heroPureToggle.checked));

  function renderStageLyrics() {
    if (!stageLyricsList) return;
    const track = TRACKS[audio.trackIdx];
    const showRom = stageRomanize ? stageRomanize.checked : true;
    if (stageLyricsTrack) stageLyricsTrack.textContent = track.scriptLabel;
    stageLyricsList.innerHTML = "";

    track.lyrics.forEach((line, idx) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "lyric-row" + (track.rtl ? " lyric-row--rtl" : "");
      btn.dataset.lyricIdx = String(idx);
      btn.lang = track.lang;

      const primary = document.createElement("span");
      primary.className = "lyric-row__primary";
      const tokens = line.text.split(/(\s+)/);
      const totalChars = Math.max(1, line.text.replace(/\s+/g, "").length);
      let charCursor = 0;
      tokens.forEach((tok) => {
        if (!tok) return;
        if (/^\s+$/.test(tok)) {
          primary.appendChild(document.createTextNode(tok));
        } else {
          const w = document.createElement("span");
          w.className = "karaoke-word";
          w.textContent = tok;
          const startFrac = charCursor / totalChars;
          charCursor += tok.length;
          const endFrac = charCursor / totalChars;
          w.dataset.ws = startFrac.toFixed(4);
          w.dataset.we = endFrac.toFixed(4);
          primary.appendChild(w);
        }
      });
      btn.appendChild(primary);

      if (showRom && line.rom) {
        const rom = document.createElement("span");
        rom.className = "lyric-row__rom";
        rom.textContent = line.rom;
        btn.appendChild(rom);
      }

      btn.addEventListener("click", () => {
        audio.positionSec = line.t + 0.1;
        updateTimeUI(true);
      });

      stageLyricsList.appendChild(btn);
    });
    highlightActiveStageLyric(true);
  }

  function highlightActiveStageLyric(immediate = false, previewTimeSec = null) {
    if (!stageLyricsList) return;
    const track = TRACKS[audio.trackIdx];
    const tPos = previewTimeSec !== null ? previewTimeSec : audio.positionSec;
    let activeIdx = 0;
    for (let i = 0; i < track.lyrics.length; i += 1) {
      if (tPos >= track.lyrics[i].t) activeIdx = i;
    }

    const startT = track.lyrics[activeIdx].t;
    const nextT = activeIdx + 1 < track.lyrics.length ? track.lyrics[activeIdx + 1].t : track.durationSec;
    const span = Math.max(0.6, nextT - startT);
    const lineFrac = Math.max(0.08, Math.min(1, (tPos - startT) / span));

    stageLyricsList.querySelectorAll(".lyric-row").forEach((el, idx) => {
      const isAct = idx === activeIdx;
      const isNear = Math.abs(idx - activeIdx) === 1;
      const wasAct = el.classList.contains("is-active");
      el.classList.toggle("is-active", isAct);
      el.classList.toggle("is-near", isNear);
      if (isAct) {
        el.querySelectorAll(".karaoke-word").forEach((wordEl) => {
          const ws = Number(wordEl.dataset.ws || 0);
          const we = Math.max(ws + 0.01, Number(wordEl.dataset.we || 1));
          const wf = Math.max(0, Math.min(100, ((lineFrac - ws) / (we - ws)) * 100));
          const isSung = wf >= 99.9;
          const isSweeping = wf > 0.1 && wf < 99.9;
          wordEl.classList.toggle("is-sung", isSung);
          wordEl.classList.toggle("is-sweeping", isSweeping);
          if (isSweeping) {
            const a = wf * 1.18 - 18;
            const b = wf * 1.18;
            wordEl.style.setProperty("--wf-a", `${a.toFixed(1)}%`);
            wordEl.style.setProperty("--wf-b", `${b.toFixed(1)}%`);
          }
        });
        if ((!wasAct || immediate) && el.offsetParent !== null) {
          const targetTop = activeIdx <= 1 ? 0 : Math.max(0, el.offsetTop - stageLyricsList.clientHeight * 0.34);
          if (typeof stageLyricsList.scrollTo === "function") {
            stageLyricsList.scrollTo({ top: targetTop, behavior: immediate || isReducedMotion() ? "auto" : "smooth" });
          } else {
            stageLyricsList.scrollTop = targetTop;
          }
        }
      } else if (wasAct) {
        el.querySelectorAll(".karaoke-word").forEach((wordEl) => {
          wordEl.classList.remove("is-sung", "is-sweeping");
        });
      }
    });
  }

  function updateTimeUI(immediate = false) {
    const track = TRACKS[audio.trackIdx];
    const progress = Math.max(0, Math.min(1, audio.positionSec / track.durationSec));
    const remSec = Math.max(0, track.durationSec - audio.positionSec);
    if (stageElapsed) stageElapsed.textContent = formatTime(audio.positionSec);
    if (stageRemaining) stageRemaining.textContent = `−${formatTime(remSec)}`;
    if (stageScrubber) stageScrubber.value = String(Math.round(progress * 1000));
    if (stageScrubberTrack) stageScrubberTrack.style.setProperty("--progress", progress.toFixed(4));
    highlightActiveStageLyric(immediate);
  }

  function selectTrack(idx, keepPlayState = true, immediatePalette = false) {
    audio.trackIdx = (idx + TRACKS.length) % TRACKS.length;
    audio.positionSec = keepPlayState ? 0 : 13.5;
    audio.stepIndex = 0;
    const track = TRACKS[audio.trackIdx];
    applyTrackAtmosphere(track, immediatePalette);

    if (stageTitle) {
      stageTitle.textContent = track.title;
      stageTitle.lang = track.lang;
    }
    if (stageArtist) stageArtist.textContent = track.artist;

    document.querySelectorAll("[data-track-idx]").forEach((btn) => {
      const active = Number(btn.dataset.trackIdx) === audio.trackIdx;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-checked", String(active));
    });

    const hasRom = Boolean(track.lyrics && track.lyrics.some((l) => l.rom));
    if (stageRomanize) {
      stageRomanize.checked = hasRom;
      const switchWrap = stageRomanize.closest(".ios-switch");
      if (switchWrap) switchWrap.hidden = !hasRom;
    }

    renderStageLyrics();
    updateTimeUI(true);
    if (!keepPlayState) {
      audio.isPlaying = false;
      syncPlayButton();
    }
  }

  function syncPlayButton() {
    if (btnPlay) {
      btnPlay.classList.toggle("is-playing", audio.isPlaying);
      btnPlay.setAttribute("aria-label", audio.isPlaying ? "Pause showcase audio" : "Play showcase audio");
    }
    if (coverWrap) coverWrap.classList.toggle("is-playing", audio.isPlaying);
  }

  async function togglePlayback() {
    ensureAudioGraph();
    if (audio.ctx && audio.ctx.state === "suspended") {
      await audio.ctx.resume();
    }
    audio.isPlaying = !audio.isPlaying;
    audio.lastTickAt = performance.now();
    audio.lastStepAt = 0;
    syncPlayButton();
    renderHeroSignalChain();
  }

  if (btnPlay) btnPlay.addEventListener("click", togglePlayback);
  if (btnPrev) btnPrev.addEventListener("click", () => selectTrack(audio.trackIdx - 1));
  if (btnNext) btnNext.addEventListener("click", () => selectTrack(audio.trackIdx + 1));

  document.querySelectorAll("[data-track-idx]").forEach((btn) => {
    btn.addEventListener("click", () => selectTrack(Number(btn.dataset.trackIdx), audio.isPlaying));
  });

  if (stageScrubber) {
    stageScrubber.addEventListener("input", () => {
      const track = TRACKS[audio.trackIdx];
      audio.positionSec = (Number(stageScrubber.value) / 1000) * track.durationSec;
      updateTimeUI();
    });
  }

  if (stageRomanize) stageRomanize.addEventListener("change", renderStageLyrics);

  document.querySelectorAll("[data-stage-tab]").forEach((tab) => {
    tab.addEventListener("click", () => {
      const target = tab.dataset.stageTab;
      document.querySelectorAll("[data-stage-tab]").forEach((t) => {
        const active = t.dataset.stageTab === target;
        t.classList.toggle("is-active", active);
        t.setAttribute("aria-selected", String(active));
      });
      ["playing", "eq", "signal"].forEach((id) => {
        const panel = document.getElementById(`panel-${id}`);
        if (panel) panel.hidden = id !== target;
      });
    });
  });

  /* Build 10-Band EQ Sliders */
  const eqBandsHost = document.getElementById("stage-eq-bands");
  const eqPresetButtons = document.querySelectorAll("[data-eq-preset]");

  function buildStageEq() {
    if (!eqBandsHost) return;
    eqBandsHost.innerHTML = "";
    EQ_LABELS.forEach((label, idx) => {
      const col = document.createElement("div");
      col.className = "eq-col";

      const dbText = document.createElement("span");
      dbText.className = "eq-col__db";
      dbText.id = `stage-eq-db-${idx}`;
      dbText.textContent = "0";

      const trackWrap = document.createElement("div");
      trackWrap.className = "eq-slider-track";

      const input = document.createElement("input");
      input.type = "range";
      input.className = "eq-slider";
      input.min = "-12";
      input.max = "12";
      input.step = "1";
      input.value = String(audio.eqBands[idx]);
      input.id = `stage-eq-in-${idx}`;
      input.setAttribute("aria-label", `${label} Hz gain in decibels`);

      input.addEventListener("input", () => {
        const val = Number(input.value);
        audio.eqBands[idx] = val;
        dbText.textContent = val > 0 ? `+${val}` : String(val);
        eqPresetButtons.forEach((b) => {
          b.classList.remove("is-active");
          b.setAttribute("aria-checked", "false");
        });
        applyEqToGraph();
      });

      const freqText = document.createElement("span");
      freqText.className = "eq-col__freq";
      freqText.textContent = label;

      trackWrap.appendChild(input);
      col.appendChild(dbText);
      col.appendChild(trackWrap);
      col.appendChild(freqText);
      eqBandsHost.appendChild(col);
    });
  }

  eqPresetButtons.forEach((btn) => {
    btn.addEventListener("click", () => {
      const key = btn.dataset.eqPreset;
      const preset = EQ_PRESETS[key];
      if (!preset) return;
      audio.eqBands = [...preset];
      preset.forEach((val, idx) => {
        const input = document.getElementById(`stage-eq-in-${idx}`);
        const dbText = document.getElementById(`stage-eq-db-${idx}`);
        if (input) input.value = String(val);
        if (dbText) dbText.textContent = val > 0 ? `+${val}` : String(val);
      });
      eqPresetButtons.forEach((b) => {
        const active = b.dataset.eqPreset === key;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
      });
      applyEqToGraph();
    });
  });

  buildStageEq();

  /* --------------------------------------------------------------------------
   * 6. Interactive 3-Platform Showcase (v3.0 APEX Capabilities)
   * ------------------------------------------------------------------------ */
  const PLATFORMS = {
    android: {
      heading: "AGSL RuntimeShader Liquid Glass on Jetpack Compose & Media3",
      lead: "Built for phones, foldables, and tablets with GPU-driven chromatic mesh backgrounds, 5-node Signal Path with 1-tap Pure Bypass, Android Auto, and home widgets.",
      bullets: [
        "AGSL RuntimeShader ambient canvas responds smoothly to real FFT playback energy while capping luminance for crisp legibility.",
        "Beat-matched AutoMix DJ transitions, 4-style Lyrics Poster PNG Studio, and Zero-Cloud Taste DNA run entirely on device.",
        "Streaming TTML karaoke lyrics with 6-script offline transliteration, Media3 background playback, and TalkBack support at 200% scale.",
      ],
      ctaLabel: "Download Android APK",
      ctaHref: "https://github.com/muhib-karim/sitara/releases/latest",
      visual: `
        <div class="mock-device mock-android-shots">
          <div class="mock-phone">
            <img src="screenshots/player_dark.png" alt="" width="270" height="585" loading="lazy">
          </div>
          <div class="mock-phone mock-phone--offset">
            <img src="screenshots/lyrics_dark.png" alt="" width="270" height="585" loading="lazy">
          </div>
        </div>`,
    },
    desktop: {
      heading: "SkSL RuntimeEffect Liquid Glass for macOS, Windows, and Linux",
      lead: "Engineered for keyboard-first workstations with a zero-stutter mpv JSON-IPC audio engine, Spatial Soundstage DSP, 5-Node Signal Path, and 10-foot Living Cinema Mode.",
      bullets: [
        "Press Cmd+K or Ctrl+K anywhere to jump tracks, toggle Pure Bypass, launch Cinema Mode, or switch calibrated palettes.",
        "SkSL RuntimeEffect chromatic mesh flows continuously behind a three-pane Library, Live Lyrics, and Up Next workspace.",
        "Hosts Sitara Connect over your local Wi-Fi so Web Studio or Android can control desktop playback with a 6-digit PIN.",
      ],
      ctaLabel: "Explore Desktop releases",
      ctaHref: "https://github.com/muhib-karim/sitara/releases",
      visual: `
        <div class="mock-device mock-desktop">
          <div class="mock-desktop__top">
            <div class="mock-desktop__lights"><span></span><span></span><span></span></div>
            <span>Sitara Desktop v3.0 · SkSL + mpv IPC</span>
          </div>
          <div class="mock-desktop__body">
            <div class="mock-desktop__side">
              <span>Now Playing</span>
              <span>Signal Path</span>
              <span>Library</span>
              <span>Lyrics</span>
              <span>Equalizer</span>
            </div>
            <div class="mock-desktop__palette">
              <div class="mock-desktop__cmd">Cmd+K · Jump anywhere</div>
              <div class="mock-desktop__hit"><span>Toggle 1-Tap Pure Bypass</span><span>P</span></div>
              <div class="mock-desktop__hit"><span>Open Living Cinema Mode</span><span>C</span></div>
              <div class="mock-desktop__hit"><span>Export 4-Style Lyrics Poster</span><span>PNG</span></div>
            </div>
          </div>
        </div>`,
    },
    web: {
      heading: "WebGL2 Audio-Reactive Web Studio PWA with Dual-Deck AutoMix",
      lead: "Installable straight from Safari, Chrome, or Firefox with a full-screen WebGL2 fragment shader, 5-node Photon Signal Path, 4-style 1080p Poster Studio, and Zero-Cloud Taste DNA.",
      bullets: [
        "Real WebGL2 fragment shader (with automatic WebGL1 & Canvas 2D fallback) extracts 4 anti-muddy hues from embedded ID3 artwork.",
        "Genuine 1-tap Pure Bypass routes audio around the 10-Band Biquad EQ, Spatial Soundstage, Analog Warmth, and Peak Limiter.",
        "Dual-deck equal-power AutoMix crossfade, local FLAC/MP3 playback, LRCLIB sync, and 9:16 Taste DNA Replay PNG exports offline.",
      ],
      ctaLabel: "Launch Web Studio",
      ctaHref: "studio/",
      visual: `
        <div class="mock-device mock-web">
          <div class="mock-web__curve">
            <span style="height:46%"></span>
            <span style="height:68%"></span>
            <span style="height:82%"></span>
            <span style="height:60%"></span>
            <span style="height:74%"></span>
            <span style="height:92%"></span>
            <span style="height:76%"></span>
            <span style="height:56%"></span>
            <span style="height:66%"></span>
            <span style="height:50%"></span>
          </div>
          <div class="mock-web__row">
            <span>WebGL2 Shader · 5-Node Signal Path · Pure Bypass</span>
            <span>Dual-Deck AutoMix PWA</span>
          </div>
        </div>`,
    },
  };

  const platformHeading = document.getElementById("platform-heading");
  const platformLead = document.getElementById("platform-lead");
  const platformBullets = document.getElementById("platform-bullets");
  const platformAction = document.getElementById("platform-action");
  const platformVisual = document.getElementById("platform-visual");
  const platformStage = document.getElementById("platform-stage");

  function renderPlatform(key) {
    const data = PLATFORMS[key];
    if (!data) return;
    if (platformHeading) platformHeading.textContent = data.heading;
    if (platformLead) platformLead.textContent = data.lead;
    if (platformBullets) {
      platformBullets.innerHTML = "";
      data.bullets.forEach((text) => {
        const li = document.createElement("li");
        li.textContent = text;
        platformBullets.appendChild(li);
      });
    }
    if (platformAction) {
      platformAction.textContent = data.ctaLabel;
      platformAction.href = data.ctaHref;
    }
    if (platformVisual) platformVisual.innerHTML = data.visual;
    if (platformStage) platformStage.setAttribute("aria-labelledby", `ptab-${key}`);

    document.querySelectorAll("[data-platform-tab]").forEach((btn) => {
      const active = btn.dataset.platformTab === key;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-selected", String(active));
    });
  }

  document.querySelectorAll("[data-platform-tab]").forEach((btn) => {
    btn.addEventListener("click", () => renderPlatform(btn.dataset.platformTab));
  });
  renderPlatform("android");

  /* --------------------------------------------------------------------------
   * 7. Interactive Multi-Script Karaoke & Offline Transliteration Section
   * ------------------------------------------------------------------------ */
  const SCRIPT_DEMOS = {
    en: {
      lang: "en",
      rtl: false,
      meta: "English · Streaming TTML & word-level enhanced LRC · Click any line to jump",
      lines: [
        { text: "Under a sky of crimson light and gold", rom: "" },
        { text: "Every little star remembers your name", rom: "" },
        { text: "And hums the chorus softly back tonight", rom: "" },
      ],
    },
    bn: {
      lang: "bn",
      rtl: false,
      meta: "বাংলা (Bangla) · Offline phonetic transliteration · Click any line to jump",
      lines: [
        { text: "মেঘলা আকাশে জমে থাকা সুর", rom: "Meghla akashe jome thaka shur" },
        { text: "বৃষ্টি ফোঁটায় বাজে অচেনা নূপুর", rom: "Brishti photay baje ochena nupur" },
        { text: "জানালার পাশে নীরব সন্ধ্যাতারা", rom: "Janalar pashe nirob shondhyatara" },
      ],
    },
    hi: {
      lang: "hi",
      rtl: false,
      meta: "हिन्दी (Hindi) · Offline Devanagari transliteration · Click any line to jump",
      lines: [
        { text: "रात के आँचल में जागा एक सितारा", rom: "Raat ke aanchal mein jaaga ek sitara" },
        { text: "धीमे सुरों में बहे संगीत का किनारा", rom: "Dheeme suron mein bahe sangeet ka kinara" },
        { text: "हर धुन सुनाए नई रोशनी की कहानी", rom: "Har dhun sunaaye nayi roshni ki kahaani" },
      ],
    },
    ur: {
      lang: "ur",
      rtl: true,
      meta: "اردو (Urdu RTL) · Right-aligned shaping + offline transliteration · Click any line to jump",
      lines: [
        { text: "شام کے سائے میں چمکا ایک ستارہ", rom: "Shaam ke saaye mein chamka ek sitara" },
        { text: "خاموش رات میں گونجا ساز تمہارا", rom: "Khamosh raat mein goonja saaz tumhara" },
        { text: "تاروں کے مدار میں بہتی ہے صدا", rom: "Taaron ke madaar mein behti hai sadaa" },
      ],
    },
    ja: {
      lang: "ja",
      rtl: false,
      meta: "日本語 (Japanese) · Offline Romaji sing-along · Click any line to jump",
      lines: [
        { text: "星空 の 軌道 を なぞる 静かな ビート", rom: "Hoshizora no kidou o nazoru shizuka na biito" },
        { text: "港 の 灯り が リズム に 揺れて いる", rom: "Minato no akari ga rizumu ni yurete iru" },
        { text: "朝焼け まで 続く 僕ら の オービット", rom: "Asayake made tsuzuku bokura no oobitto" },
      ],
    },
  };

  const karaokeLinesHost = document.getElementById("karaoke-lines");
  const karaokeMeta = document.getElementById("karaoke-meta");
  const demoRomanize = document.getElementById("demo-romanize");
  const demoSweepToggle = document.getElementById("demo-sweep-toggle");

  let demoScript = "en";
  let demoActiveLine = 1;
  let demoWordCursor = 2;
  let demoRunning = !isReducedMotion();
  let demoTimer = null;

  function renderKaraokeDemo() {
    if (!karaokeLinesHost) return;
    const data = SCRIPT_DEMOS[demoScript];
    const showRom = demoRomanize ? demoRomanize.checked : true;
    if (karaokeMeta) karaokeMeta.textContent = data.meta;
    karaokeLinesHost.innerHTML = "";

    data.lines.forEach((line, lineIdx) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "k-line" + (data.rtl ? " k-line--rtl" : "") + (lineIdx === demoActiveLine ? " is-active" : "");
      btn.lang = data.lang;

      const textSpan = document.createElement("span");
      textSpan.className = "k-line__text";
      line.text.split(/\s+/).forEach((word, wIdx) => {
        const w = document.createElement("span");
        w.className = "k-word";
        if (lineIdx === demoActiveLine) {
          if (wIdx < demoWordCursor) w.classList.add("is-sung");
          else if (wIdx === demoWordCursor) w.classList.add("is-current");
        }
        w.textContent = word;
        textSpan.appendChild(w);
      });
      btn.appendChild(textSpan);

      if (showRom && line.rom) {
        const romSpan = document.createElement("span");
        romSpan.className = "k-line__rom";
        romSpan.textContent = line.rom;
        btn.appendChild(romSpan);
      }

      btn.addEventListener("click", () => {
        demoActiveLine = lineIdx;
        demoWordCursor = 0;
        renderKaraokeDemo();
      });
      karaokeLinesHost.appendChild(btn);
    });
  }

  function advanceDemoWord() {
    const data = SCRIPT_DEMOS[demoScript];
    const words = data.lines[demoActiveLine].text.split(/\s+/);
    demoWordCursor += 1;
    if (demoWordCursor >= words.length) {
      demoWordCursor = 0;
      demoActiveLine = (demoActiveLine + 1) % data.lines.length;
    }
    renderKaraokeDemo();
  }

  function syncDemoTimer() {
    if (demoTimer) { clearInterval(demoTimer); demoTimer = null; }
    if (demoSweepToggle) demoSweepToggle.textContent = demoRunning ? "Pause sweep" : "Play sweep";
    if (demoRunning && !isReducedMotion()) demoTimer = setInterval(advanceDemoWord, 520);
  }

  document.querySelectorAll("[data-script]").forEach((btn) => {
    btn.addEventListener("click", () => {
      demoScript = btn.dataset.script;
      demoActiveLine = 0;
      demoWordCursor = 1;
      document.querySelectorAll("[data-script]").forEach((b) => {
        const active = b.dataset.script === demoScript;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
      });
      renderKaraokeDemo();
    });
  });

  if (demoRomanize) demoRomanize.addEventListener("change", renderKaraokeDemo);
  if (demoSweepToggle) {
    demoSweepToggle.addEventListener("click", () => {
      demoRunning = !demoRunning;
      syncDemoTimer();
    });
  }

  renderKaraokeDemo();
  syncDemoTimer();

  /* --------------------------------------------------------------------------
   * 8. Verified App Screenshots Filmstrip (Dark / Light Toggle)
   * ------------------------------------------------------------------------ */
  const SHOTS = {
    dark: [
      { file: "player_dark.png", label: "Now Playing", alt: "Now Playing screen with artwork-tinted backdrop, Liquid Glass controls, and continuous scrubber" },
      { file: "lyrics_dark.png", label: "Karaoke Lyrics", alt: "Synced lyrics view with luminous active stanza and depth context" },
      { file: "equaliser_dark.png", label: "10-Band Equalizer", alt: "Built-in ten-band equalizer with tuned presets and vertical faders" },
      { file: "automix_dark.png", label: "Automix", alt: "Now Playing during an Automix beat-matched transition showing tempo and bars" },
      { file: "home_dark.png", label: "Home", alt: "Sitara Home screen in dark mode with album shelves and floating glass dock" },
      { file: "stats_dark.png", label: "Listening Stats", alt: "Weekly listening stats with listening hours chart and top songs" },
      { file: "palette_indigo_ink_dark.png", label: "Indigo Ink Palette", alt: "Home screen styled with the Indigo Ink violet palette" },
      { file: "library_bn_device.png", label: "বাংলা Library", alt: "Library screen running in Bangla on Android" },
      { file: "album_rtl_dark.png", label: "Right-to-Left Layout", alt: "Album detail page mirrored cleanly for right-to-left scripts" },
    ],
    light: [
      { file: "home_light.png", label: "Home Light", alt: "Sitara Home screen in crisp light mode" },
      { file: "player_light.png", label: "Player Stage", alt: "Immersive dark player stage opened from light theme" },
      { file: "lyrics_light.png", label: "Lyrics Stage", alt: "Synced lyrics view in Sitara" },
      { file: "library_light.png", label: "Library Light", alt: "Library screen with pinned Liked Songs and Downloads in light mode" },
      { file: "search_light.png", label: "Search Light", alt: "Search screen with recent queries and mood tiles in light mode" },
      { file: "downloads_light.png", label: "Downloads Light", alt: "Offline downloads management in light mode" },
      { file: "settings_light.png", label: "Settings Light", alt: "Appearance settings with live preview in light mode" },
    ],
  };

  const shotsRail = document.getElementById("shots-rail");
  const shotsPrev = document.getElementById("shots-prev");
  const shotsNext = document.getElementById("shots-next");

  function renderShots(mode) {
    if (!shotsRail) return;
    const list = SHOTS[mode] || SHOTS.dark;
    shotsRail.innerHTML = "";
    list.forEach((shot) => {
      const card = document.createElement("div");
      card.className = "shot-item";
      const fig = document.createElement("figure");
      const frame = document.createElement("div");
      frame.className = "shot-frame";
      const img = document.createElement("img");
      img.src = `screenshots/${shot.file}`;
      img.alt = shot.alt;
      img.width = 270;
      img.height = 585;
      img.loading = "lazy";
      img.decoding = "async";
      frame.appendChild(img);
      const cap = document.createElement("figcaption");
      cap.textContent = shot.label;
      fig.appendChild(frame);
      fig.appendChild(cap);
      card.appendChild(fig);
      shotsRail.appendChild(card);
    });
    shotsRail.scrollTo({ left: 0, behavior: isReducedMotion() ? "auto" : "smooth" });
  }

  document.querySelectorAll("[data-shots-mode]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const mode = btn.dataset.shotsMode;
      document.querySelectorAll("[data-shots-mode]").forEach((b) => {
        const active = b.dataset.shotsMode === mode;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
      });
      renderShots(mode);
    });
  });

  if (shotsPrev && shotsRail) {
    shotsPrev.addEventListener("click", () => {
      shotsRail.scrollBy({ left: -320, behavior: isReducedMotion() ? "auto" : "smooth" });
    });
  }
  if (shotsNext && shotsRail) {
    shotsNext.addEventListener("click", () => {
      shotsRail.scrollBy({ left: 320, behavior: isReducedMotion() ? "auto" : "smooth" });
    });
  }

  renderShots("dark");

  /* --------------------------------------------------------------------------
   * 9. Main 60fps Animation, Ambient Karaoke Preview & WebGL2 Shader Loop
   * ------------------------------------------------------------------------ */
  selectTrack(0, false, true);
  renderHeroSignalChain();

  function frame(nowMs) {
    const timeSec = nowMs * 0.001;
    const track = TRACKS[audio.trackIdx];

    if (audio.isPlaying) {
      const dt = audio.lastTickAt ? Math.min(0.25, (nowMs - audio.lastTickAt) / 1000) : 0;
      audio.lastTickAt = nowMs;
      audio.positionSec += dt;
      if (audio.positionSec >= track.durationSec) {
        selectTrack(audio.trackIdx + 1, true);
      }

      const stepMs = (60 / track.bpm / 2) * 1000;
      if (!audio.lastStepAt || nowMs - audio.lastStepAt >= stepMs) {
        audio.lastStepAt = nowMs;
        triggerSynthStep(track, audio.stepIndex);
        audio.stepIndex += 1;
      }
      updateTimeUI();
    } else if (!isReducedMotion()) {
      /* Gentle live feathered sweep shimmer on active hero lyric line even before user hits play */
      const activeT = audio.positionSec;
      const startLine = track.lyrics.find((l, i) => {
        const nxt = track.lyrics[i + 1];
        return activeT >= l.t && (!nxt || activeT < nxt.t);
      }) || track.lyrics[0];
      const previewPos = startLine.t + ((timeSec * 1.4) % 9.5);
      highlightActiveStageLyric(false, previewPos);
    }

    let energy = 0;
    if (audio.isPlaying && audio.analyser && audio.freqData) {
      audio.analyser.getByteFrequencyData(audio.freqData);
      let sum = 0;
      for (let i = 0; i < 16; i += 1) sum += audio.freqData[i];
      energy = sum / (16 * 255);
    }

    if (heroShaderEngine) heroShaderEngine.render(nowMs, energy);
    drawHeroBackdrop(timeSec, energy);
    drawCoverArt(track, timeSec, energy);

    requestAnimationFrame(frame);
  }

  requestAnimationFrame(frame);
})();
