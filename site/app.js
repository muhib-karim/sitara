/* Sitara Star and Orbit v2 Homepage Interactive Runtime */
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
      title: "Starlight Drift",
      artist: "Orchid Lane · Nocturne Sessions",
      format: "Opus · 160 kbps · 118 BPM",
      bpm: 118,
      durationSec: 96,
      palette: ["#FF9F1C", "#FFD166", "#2B1806"],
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
        { t: 0, text: "Under a sky of amber glass and quiet gold", rom: "" },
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
      title: "মেঘলা আকাশ",
      artist: "Srabon Collective · Monsoon Letters",
      format: "Opus · 160 kbps · 96 BPM",
      bpm: 96,
      durationSec: 96,
      palette: ["#3FD6C2", "#9BF3E8", "#0A2428"],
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
      title: "شامِ ستارہ",
      artist: "Noor Ensemble · Indigo Ink",
      format: "Opus · 160 kbps · 104 BPM",
      bpm: 104,
      durationSec: 96,
      palette: ["#B79CFF", "#E0D4FF", "#1A1238"],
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
      title: "星空オービタル",
      artist: "Aoi Haru · Harbour Lights",
      format: "Opus · 160 kbps · 124 BPM",
      bpm: 124,
      durationSec: 96,
      palette: ["#6EB4FF", "#C2E0FF", "#0E1D38"],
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
   * 2. Web Audio Polyphonic Synthesizer + 10-Band EQ + Limiter + Analyser
   * ------------------------------------------------------------------------ */
  const audio = {
    ctx: null,
    masterGain: null,
    preampGain: null,
    filters: [],
    limiter: null,
    analyser: null,
    freqData: null,
    isPlaying: false,
    trackIdx: 0,
    positionSec: 12,
    stepIndex: 0,
    lastStepAt: 0,
    lastTickAt: 0,
    eqBands: [...EQ_PRESETS.flat],
    waveformBars: [],
  };

  function generateWaveformForTrack(idx) {
    const bars = [];
    const seed = (idx + 1) * 19.37;
    for (let i = 0; i < 72; i += 1) {
      const wave =
        0.38 +
        0.26 * Math.sin(i * 0.24 + seed) +
        0.18 * Math.cos(i * 0.61 + seed * 1.7) +
        0.14 * Math.sin(i * 1.13 + seed * 0.4);
      bars.push(Math.max(0.14, Math.min(0.95, wave)));
    }
    audio.waveformBars = bars;
  }

  function ensureAudioGraph() {
    if (audio.ctx) return;
    const AudioCtx = window.AudioContext || window.webkitAudioContext;
    if (!AudioCtx) return;

    const ctx = new AudioCtx();
    const masterGain = ctx.createGain();
    masterGain.gain.value = 0.42;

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

    const analyser = ctx.createAnalyser();
    analyser.fftSize = 128;
    analyser.smoothingTimeConstant = 0.82;

    masterGain.connect(preampGain);
    let node = preampGain;
    for (const filter of filters) {
      node.connect(filter);
      node = filter;
    }
    node.connect(limiter);
    limiter.connect(analyser);
    analyser.connect(ctx.destination);

    audio.ctx = ctx;
    audio.masterGain = masterGain;
    audio.preampGain = preampGain;
    audio.filters = filters;
    audio.limiter = limiter;
    audio.analyser = analyser;
    audio.freqData = new Uint8Array(analyser.frequencyBinCount);
    applyEqToGraph();
  }

  function applyEqToGraph() {
    const maxBoost = Math.max(0, ...audio.eqBands);
    const preampDb = -maxBoost;
    const readout = document.getElementById("stage-eq-readout");
    if (readout) {
      readout.textContent = `Preamp ${preampDb} dB · Limiter active`;
    }
    if (!audio.ctx) return;
    const now = audio.ctx.currentTime;
    audio.preampGain.gain.setTargetAtTime(Math.pow(10, preampDb / 20), now, 0.03);
    audio.filters.forEach((f, i) => {
      f.gain.setTargetAtTime(audio.eqBands[i], now, 0.03);
    });
  }

  function triggerSynthStep(track, step) {
    if (!audio.ctx || audio.ctx.state !== "running") return;
    const ctx = audio.ctx;
    const now = ctx.currentTime;
    const beatSec = 60 / track.bpm;
    const chordIdx = Math.floor(step / 8) % track.chords.length;
    const chord = track.chords[chordIdx];

    /* Warm chord pad on bar downbeat */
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

    /* Deep sub-bass pulse on steps 0 and 4 */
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

    /* Melodic bell / plucked arpeggio note */
    const noteIndex = track.arpPattern[step % track.arpPattern.length];
    const arpFreq = track.scale[noteIndex % track.scale.length];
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

    /* Subtle tactile pulse on off-beat */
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
   * 4. Hero Orbital Starlight Canvas (Reactive to AnalyserNode)
   * ------------------------------------------------------------------------ */
  const heroCanvas = document.getElementById("hero-canvas");
  const heroCtx = heroCanvas ? heroCanvas.getContext("2d") : null;
  const coverCanvas = document.getElementById("stage-cover");
  const coverCtx = coverCanvas ? coverCanvas.getContext("2d") : null;
  const waveCanvas = document.getElementById("stage-waveform");
  const waveCtx = waveCanvas ? waveCanvas.getContext("2d") : null;

  const stars = Array.from({ length: 48 }, (_, i) => ({
    x: ((i * 73.13) % 100) / 100,
    y: ((i * 41.79) % 100) / 100,
    r: 0.7 + ((i * 17) % 10) * 0.14,
    phase: i * 0.9,
  }));

  function resizeHeroCanvas() {
    if (!heroCanvas || !heroCtx) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    const rect = heroCanvas.getBoundingClientRect();
    heroCanvas.width = Math.max(1, Math.floor(rect.width * dpr));
    heroCanvas.height = Math.max(1, Math.floor(rect.height * dpr));
    heroCtx.setTransform(dpr, 0, 0, dpr, 0, 0);
  }

  window.addEventListener("resize", resizeHeroCanvas);
  resizeHeroCanvas();

  function getCssVar(name) {
    return getComputedStyle(document.documentElement).getPropertyValue(name).trim() || "#FF9F1C";
  }

  function drawHeroBackdrop(timeSec, energy) {
    if (!heroCanvas || !heroCtx) return;
    const w = heroCanvas.clientWidth;
    const h = heroCanvas.clientHeight;
    heroCtx.clearRect(0, 0, w, h);

    const accent = getCssVar("--accent");
    const bright = getCssVar("--accent-bright");
    const cx = w * 0.5;
    const cy = Math.min(h * 0.3, 270);

    /* Subtle starfield */
    stars.forEach((s) => {
      const alpha = isReducedMotion()
        ? 0.25
        : 0.16 + 0.18 * Math.sin(timeSec * 0.7 + s.phase) + energy * 0.18;
      heroCtx.fillStyle = `rgba(255, 248, 228, ${alpha.toFixed(3)})`;
      heroCtx.beginPath();
      heroCtx.arc(s.x * w, s.y * h, s.r, 0, Math.PI * 2);
      heroCtx.fill();
    });

    /* Precision tilted orbital arcs */
    heroCtx.save();
    heroCtx.translate(cx, cy);
    heroCtx.rotate((-22 * Math.PI) / 180);

    const rx1 = Math.min(w * 0.44, 540) * (1 + energy * 0.035);
    const ry1 = rx1 * 0.27;
    heroCtx.strokeStyle = accent;
    heroCtx.globalAlpha = 0.18 + energy * 0.22;
    heroCtx.lineWidth = 1.25;
    heroCtx.beginPath();
    heroCtx.ellipse(0, 0, rx1, ry1, 0, 0, Math.PI * 2);
    heroCtx.stroke();

    const rx2 = rx1 * 0.74;
    const ry2 = ry1 * 0.74;
    heroCtx.strokeStyle = bright;
    heroCtx.globalAlpha = 0.1 + energy * 0.16;
    heroCtx.lineWidth = 1;
    heroCtx.beginPath();
    heroCtx.ellipse(0, 0, rx2, ry2, 0, 0, Math.PI * 2);
    heroCtx.stroke();

    /* Moving orbital starlight satellite */
    const orbitAngle = isReducedMotion() ? -0.45 : timeSec * 0.24;
    const satX = Math.cos(orbitAngle) * rx1;
    const satY = Math.sin(orbitAngle) * ry1;
    heroCtx.globalAlpha = 0.85;
    heroCtx.fillStyle = bright;
    heroCtx.beginPath();
    heroCtx.arc(satX, satY, 3 + energy * 2.5, 0, Math.PI * 2);
    heroCtx.fill();
    heroCtx.restore();
  }

  function drawCoverArt(track, timeSec, energy) {
    if (!coverCtx || !coverCanvas) return;
    const size = coverCanvas.width;
    const [c1, c2, c3] = track.palette;

    const grad = coverCtx.createRadialGradient(size * 0.38, size * 0.35, 12, size * 0.5, size * 0.5, size * 0.78);
    grad.addColorStop(0, c1);
    grad.addColorStop(0.55, c3);
    grad.addColorStop(1, "#09090D");
    coverCtx.fillStyle = grad;
    coverCtx.fillRect(0, 0, size, size);

    /* Precision rings */
    coverCtx.save();
    coverCtx.translate(size / 2, size / 2);
    coverCtx.rotate((-22 * Math.PI) / 180 + (audio.isPlaying && !isReducedMotion() ? Math.sin(timeSec * 0.5) * 0.08 : 0));
    coverCtx.strokeStyle = c2;
    coverCtx.globalAlpha = 0.42 + energy * 0.35;
    coverCtx.lineWidth = 2;
    coverCtx.beginPath();
    coverCtx.ellipse(0, 0, 118, 38, 0, 0, Math.PI * 2);
    coverCtx.stroke();
    coverCtx.globalAlpha = 0.2;
    coverCtx.beginPath();
    coverCtx.ellipse(0, 0, 92, 28, 0, 0, Math.PI * 2);
    coverCtx.stroke();
    coverCtx.restore();

    /* Split star silhouette inside cover */
    coverCtx.save();
    coverCtx.translate(size / 2, size / 2);
    const scale = 2.05 * (1 + energy * 0.07);
    coverCtx.scale(scale, scale);
    coverCtx.translate(-54, -54);

    coverCtx.fillStyle = c2;
    coverCtx.beginPath();
    coverCtx.moveTo(54, 22);
    coverCtx.quadraticCurveTo(55, 38.74, 64.72, 46.76);
    coverCtx.quadraticCurveTo(51.65, 53.33, 37.67, 57.69);
    coverCtx.quadraticCurveTo(31.13, 54.54, 22, 54);
    coverCtx.quadraticCurveTo(52.2, 52.2, 54, 22);
    coverCtx.fill();

    coverCtx.fillStyle = c1;
    coverCtx.beginPath();
    coverCtx.moveTo(70.33, 50.31);
    coverCtx.quadraticCurveTo(76.87, 53.46, 86, 54);
    coverCtx.quadraticCurveTo(55.8, 55.8, 54, 86);
    coverCtx.quadraticCurveTo(53, 69.26, 43.28, 61.24);
    coverCtx.quadraticCurveTo(57.25, 56.89, 70.33, 50.31);
    coverCtx.fill();
    coverCtx.restore();
  }

  function drawWaveform(progress, energy) {
    if (!waveCtx || !waveCanvas) return;
    const w = waveCanvas.width;
    const h = waveCanvas.height;
    waveCtx.clearRect(0, 0, w, h);

    const accent = getCssVar("--accent");
    const bright = getCssVar("--accent-bright");
    const count = audio.waveformBars.length;
    const gap = 3;
    const barW = (w - gap * (count - 1)) / count;
    const midY = h * 0.5;

    for (let i = 0; i < count; i += 1) {
      const ratio = i / count;
      let amp = audio.waveformBars[i];
      if (audio.isPlaying && audio.freqData && !isReducedMotion()) {
        const bin = audio.freqData[i % audio.freqData.length] / 255;
        amp = Math.min(0.96, amp * 0.65 + bin * 0.55);
      }
      const barH = Math.max(8, amp * (h - 14));
      const x = i * (barW + gap);
      const y = midY - barH * 0.5;
      const isPlayed = ratio <= progress;

      waveCtx.fillStyle = isPlayed ? (ratio > progress - 0.04 ? bright : accent) : "rgba(255, 255, 255, 0.16)";
      waveCtx.beginPath();
      waveCtx.roundRect(x, y, barW, barH, barW * 0.5);
      waveCtx.fill();
    }

    /* Playhead accent indicator */
    const px = Math.max(2, Math.min(w - 2, progress * w));
    waveCtx.fillStyle = "#FFFFFF";
    waveCtx.fillRect(px - 1, 6, 2.5, h - 12);
    void energy;
  }

  /* --------------------------------------------------------------------------
   * 5. Player Stage UI Wiring (Tabs, Palettes, Tracks, Lyrics, 10-Band EQ)
   * ------------------------------------------------------------------------ */
  const stageTitle = document.getElementById("stage-title");
  const stageArtist = document.getElementById("stage-artist");
  const stageFormat = document.getElementById("stage-format");
  const stageElapsed = document.getElementById("stage-elapsed");
  const stageDuration = document.getElementById("stage-duration");
  const stageScrubber = document.getElementById("stage-scrubber");
  const stageLyricsTrack = document.getElementById("stage-lyrics-track");
  const stageLyricsList = document.getElementById("stage-lyrics-list");
  const stageRomanize = document.getElementById("stage-romanize");
  const btnPlay = document.getElementById("btn-play");
  const btnPrev = document.getElementById("btn-prev");
  const btnNext = document.getElementById("btn-next");

  function renderStageLyrics() {
    if (!stageLyricsList) return;
    const track = TRACKS[audio.trackIdx];
    const showRom = stageRomanize ? stageRomanize.checked : true;
    stageLyricsTrack.textContent = `${track.title} · ${track.artist}`;
    stageLyricsList.innerHTML = "";

    track.lyrics.forEach((line, idx) => {
      const btn = document.createElement("button");
      btn.type = "button";
      btn.className = "lyric-row" + (track.rtl ? " lyric-row--rtl" : "");
      btn.dataset.lyricIdx = String(idx);
      btn.lang = track.lang;

      const primary = document.createElement("span");
      primary.className = "lyric-row__primary";
      primary.textContent = line.text;
      btn.appendChild(primary);

      if (showRom && line.rom) {
        const rom = document.createElement("span");
        rom.className = "lyric-row__rom";
        rom.textContent = line.rom;
        btn.appendChild(rom);
      }

      btn.addEventListener("click", () => {
        audio.positionSec = line.t + 0.1;
        updateTimeUI();
      });

      stageLyricsList.appendChild(btn);
    });
    highlightActiveStageLyric();
  }

  function highlightActiveStageLyric() {
    if (!stageLyricsList) return;
    const track = TRACKS[audio.trackIdx];
    let activeIdx = 0;
    for (let i = 0; i < track.lyrics.length; i += 1) {
      if (audio.positionSec >= track.lyrics[i].t) activeIdx = i;
    }
    stageLyricsList.querySelectorAll(".lyric-row").forEach((el, idx) => {
      el.classList.toggle("is-active", idx === activeIdx);
    });
  }

  function updateTimeUI() {
    const track = TRACKS[audio.trackIdx];
    const progress = Math.min(1, audio.positionSec / track.durationSec);
    if (stageElapsed) stageElapsed.textContent = formatTime(audio.positionSec);
    if (stageDuration) stageDuration.textContent = formatTime(track.durationSec);
    if (stageScrubber) stageScrubber.value = String(Math.round(progress * 1000));
    highlightActiveStageLyric();
  }

  function selectTrack(idx, keepPlayState = true) {
    audio.trackIdx = (idx + TRACKS.length) % TRACKS.length;
    audio.positionSec = 0;
    audio.stepIndex = 0;
    const track = TRACKS[audio.trackIdx];
    generateWaveformForTrack(audio.trackIdx);

    if (stageTitle) {
      stageTitle.textContent = track.title;
      stageTitle.lang = track.lang;
    }
    if (stageArtist) stageArtist.textContent = track.artist;
    if (stageFormat) stageFormat.textContent = track.format;

    document.querySelectorAll("[data-track-idx]").forEach((btn) => {
      const active = Number(btn.dataset.trackIdx) === audio.trackIdx;
      btn.classList.toggle("is-active", active);
      btn.setAttribute("aria-checked", String(active));
    });

    renderStageLyrics();
    updateTimeUI();
    if (!keepPlayState) {
      audio.isPlaying = false;
      syncPlayButton();
    }
  }

  function syncPlayButton() {
    if (!btnPlay) return;
    btnPlay.classList.toggle("is-playing", audio.isPlaying);
    btnPlay.setAttribute("aria-label", audio.isPlaying ? "Pause showcase audio" : "Play showcase audio");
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
  }

  if (btnPlay) btnPlay.addEventListener("click", togglePlayback);
  if (btnPrev) btnPrev.addEventListener("click", () => selectTrack(audio.trackIdx - 1));
  if (btnNext) btnNext.addEventListener("click", () => selectTrack(audio.trackIdx + 1));

  document.querySelectorAll("[data-track-idx]").forEach((btn) => {
    btn.addEventListener("click", () => selectTrack(Number(btn.dataset.trackIdx)));
  });

  if (stageScrubber) {
    stageScrubber.addEventListener("input", () => {
      const track = TRACKS[audio.trackIdx];
      audio.positionSec = (Number(stageScrubber.value) / 1000) * track.durationSec;
      updateTimeUI();
    });
  }

  if (stageRomanize) {
    stageRomanize.addEventListener("change", renderStageLyrics);
  }

  /* Stage Tabs: Now Playing / Karaoke Lyrics / 10-Band EQ */
  document.querySelectorAll("[data-stage-tab]").forEach((tab) => {
    tab.addEventListener("click", () => {
      const target = tab.dataset.stageTab;
      document.querySelectorAll("[data-stage-tab]").forEach((t) => {
        const active = t.dataset.stageTab === target;
        t.classList.toggle("is-active", active);
        t.setAttribute("aria-selected", String(active));
      });
      ["playing", "lyrics", "eq"].forEach((id) => {
        const panel = document.getElementById(`panel-${id}`);
        if (panel) panel.hidden = id !== target;
      });
    });
  });

  /* Live Palette Switcher */
  document.querySelectorAll("[data-palette-pick]").forEach((btn) => {
    btn.addEventListener("click", () => {
      const pal = btn.dataset.palettePick;
      document.documentElement.dataset.palette = pal;
      document.querySelectorAll("[data-palette-pick]").forEach((b) => {
        const active = b.dataset.palettePick === pal;
        b.classList.toggle("is-active", active);
        b.setAttribute("aria-checked", String(active));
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
   * 6. Multi-Platform Interactive Switcher
   * ------------------------------------------------------------------------ */
  const PLATFORMS = {
    android: {
      heading: "Native Jetpack Compose and Media3",
      lead: "Built for phones, foldables, and tablets with an adaptive navigation rail, floating glass dock, Android Auto car browsing, and a two-row home widget.",
      bullets: [
        "Media3 background service keeps queue, Bluetooth, and lock-screen controls alive when the app closes.",
        "Download songs, albums, and playlists with optional storage caps and tagged Opus or M4A exports.",
        "Adaptive monochrome launcher icon, long-press shortcuts, and verified TalkBack support at 200% text scale.",
      ],
      ctaLabel: "Download Android APK",
      ctaHref: "https://github.com/muhib-karim/sitara/releases/latest",
      visual: `
        <div class="mock-device mock-android">
          <div class="mock-rail">
            <div class="mock-rail__dot mock-rail__dot--active"></div>
            <div class="mock-rail__dot"></div>
            <div class="mock-rail__dot"></div>
            <div class="mock-rail__dot"></div>
          </div>
          <div class="mock-main">
            <div class="mock-shelves">
              <div class="mock-tile" style="background:linear-gradient(135deg,#FF9F1C,#2D1A06)"></div>
              <div class="mock-tile" style="background:linear-gradient(135deg,#3FD6C2,#0A2428)"></div>
              <div class="mock-tile" style="background:linear-gradient(135deg,#B79CFF,#1A1238)"></div>
            </div>
            <div class="mock-dock">
              <div>
                <div class="mock-dock__meta">Starlight Drift</div>
                <div class="mock-dock__sub">Orchid Lane · Adaptive Rail</div>
              </div>
              <div class="mock-rail__dot mock-rail__dot--active" style="border-radius:50%"></div>
            </div>
          </div>
        </div>`,
    },
    desktop: {
      heading: "Native Compose Multiplatform for macOS, Windows, and Linux",
      lead: "Designed for wide screens and keyboard speed with a persistent multi-pane library, instant Cmd+K command palette, and hardware media key integration.",
      bullets: [
        "Press Cmd+K or Ctrl+K anywhere to jump between tracks, playlists, EQ presets, and appearance palettes.",
        "Spacious three-pane layout keeps your library, live karaoke lyrics, and Up Next queue visible side by side.",
        "Acts as a Sitara Connect LAN host so your phone or tablet can steer desktop playback across the room.",
      ],
      ctaLabel: "Explore Desktop releases",
      ctaHref: "https://github.com/muhib-karim/sitara/releases",
      visual: `
        <div class="mock-device mock-desktop">
          <div class="mock-desktop__top">
            <div class="mock-desktop__lights"><span></span><span></span><span></span></div>
            <span>Sitara Desktop · Cmd+K</span>
          </div>
          <div class="mock-desktop__body">
            <div class="mock-desktop__side">
              <span>Home</span>
              <span>Search</span>
              <span>Library</span>
              <span>Lyrics</span>
              <span>Equalizer</span>
            </div>
            <div class="mock-desktop__palette">
              <div class="mock-desktop__cmd">Switch palette or jump to track</div>
              <div class="mock-desktop__hit"><span>Play Starlight Drift</span><span>Enter</span></div>
              <div class="mock-desktop__hit"><span>Open 10-Band EQ</span><span>E</span></div>
              <div class="mock-desktop__hit"><span>Toggle Cinema Lyrics</span><span>F</span></div>
            </div>
          </div>
        </div>`,
    },
    web: {
      heading: "Installable Web Studio PWA with Web Audio DSP",
      lead: "Runs directly in Safari on iOS and iPadOS or any desktop browser, bringing Sitara's 10-band Biquad equalizer, local FLAC/MP3 playback, and LRCLIB lyrics anywhere.",
      bullets: [
        "Drag and drop local audio files and .lrc lyrics with in-browser ID3 cover parsing and zero server uploads.",
        "Real 10-band BiquadFilterNode equalizer, peak limiter, 60fps starlight spectrum, and sleep timer fade-out.",
        "Import or export Sitara schema v2 JSON backups and connect remotely to Android or Desktop over LAN.",
      ],
      ctaLabel: "Launch Web Studio",
      ctaHref: "studio/",
      visual: `
        <div class="mock-device mock-web">
          <div class="mock-web__bars">
            <span style="height:42%"></span>
            <span style="height:68%"></span>
            <span style="height:84%"></span>
            <span style="height:60%"></span>
            <span style="height:74%"></span>
            <span style="height:92%"></span>
            <span style="height:78%"></span>
            <span style="height:54%"></span>
            <span style="height:66%"></span>
            <span style="height:48%"></span>
            <span style="height:62%"></span>
            <span style="height:36%"></span>
          </div>
          <div class="mock-web__row">
            <span>Web Audio DSP · 10-Band Biquad EQ</span>
            <span>Offline PWA</span>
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
   * 7. Interactive Multi-Script Karaoke & Offline Transliteration Demo
   * ------------------------------------------------------------------------ */
  const SCRIPT_DEMOS = {
    en: {
      lang: "en",
      rtl: false,
      meta: "English · Word-level enhanced LRC · Click any line to jump",
      lines: [
        { text: "Under a sky of quiet saffron light", rom: "" },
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
      btn.className =
        "k-line" +
        (data.rtl ? " k-line--rtl" : "") +
        (lineIdx === demoActiveLine ? " is-active" : "");
      btn.lang = data.lang;

      const textSpan = document.createElement("span");
      textSpan.className = "k-line__text";
      const words = line.text.split(/\s+/);
      words.forEach((word, wIdx) => {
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
    if (demoTimer) {
      clearInterval(demoTimer);
      demoTimer = null;
    }
    if (demoSweepToggle) {
      demoSweepToggle.textContent = demoRunning ? "Pause sweep" : "Play sweep";
    }
    if (demoRunning && !isReducedMotion()) {
      demoTimer = setInterval(advanceDemoWord, 520);
    }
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
      { file: "home_dark.png", label: "Home", alt: "Sitara Home screen in dark mode with album shelves and floating glass dock" },
      { file: "player_dark.png", label: "Now Playing", alt: "Now Playing screen with artwork-tinted backdrop, white play disc, and thick scrubber" },
      { file: "lyrics_dark.png", label: "Karaoke Lyrics", alt: "Synced lyrics view with bright active line and distance-softened context" },
      { file: "automix_dark.png", label: "Automix", alt: "Now Playing during an Automix beat-matched transition showing tempo and bars" },
      { file: "equaliser_dark.png", label: "10-Band Equalizer", alt: "Built-in ten-band equalizer with presets and faders" },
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
      const img = document.createElement("img");
      img.src = `screenshots/${shot.file}`;
      img.alt = shot.alt;
      img.width = 270;
      img.height = 585;
      img.loading = "lazy";
      img.decoding = "async";
      const cap = document.createElement("figcaption");
      cap.textContent = shot.label;
      fig.appendChild(img);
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
   * 9. Main 60fps Animation & Audio Playback Loop
   * ------------------------------------------------------------------------ */
  selectTrack(0, false);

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
    }

    let energy = 0;
    if (audio.isPlaying && audio.analyser && audio.freqData) {
      audio.analyser.getByteFrequencyData(audio.freqData);
      let sum = 0;
      for (let i = 0; i < 16; i += 1) sum += audio.freqData[i];
      energy = sum / (16 * 255);
    }

    const progress = Math.min(1, audio.positionSec / track.durationSec);
    drawHeroBackdrop(timeSec, energy);
    drawCoverArt(track, timeSec, energy);
    drawWaveform(progress, energy);

    requestAnimationFrame(frame);
  }

  requestAnimationFrame(frame);
})();
