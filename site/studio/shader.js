/* Sitara Web Studio v3.0 APEX: WebGL2 Ambient Mesh & Audio-Reactive Fragment Shader
 * Full-screen triangle shader with WebGL1 & Canvas 2D fallback, Rec.709 soft-knee luma cap,
 * 900ms cubic palette lerp, and 24-swatch anti-muddy HSL palette extractor.
 */
(() => {
  "use strict";

  const DEFAULT_PALETTE = [[0.89, 0.14, 0.29], [0.96, 0.53, 0.12], [0.39, 0.10, 0.31], [0.14, 0.08, 0.24]];
  const UNIFORM_NAMES = ["uResolution", "uTime", "uEnergy", "uReducedMotion", "uAmoled", "uCinema", "uColor0", "uColor1", "uColor2", "uColor3"];
  const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);

  function parseColorToRgb01(input) {
    if (Array.isArray(input) && input.length >= 3) {
      const k = Math.max(input[0], input[1], input[2]) > 1 ? 1 / 255 : 1;
      return [clamp01(input[0] * k), clamp01(input[1] * k), clamp01(input[2] * k)];
    }
    if (typeof input !== "string") return [0.89, 0.14, 0.29];
    const s = input.trim(), hm = s.match(/^#([0-9a-f]{3}|[0-9a-f]{6})$/i);
    if (hm) {
      const n = parseInt(hm[1].length === 3 ? hm[1].replace(/(.)/g, "$1$1") : hm[1], 16);
      return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255];
    }
    const rm = s.match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)/i);
    return rm ? [clamp01(rm[1] / 255), clamp01(rm[2] / 255), clamp01(rm[3] / 255)] : [0.89, 0.14, 0.29];
  }

  const rgb01ToCss = (rgb, alpha = 1) => {
    const [r, g, b] = rgb.map((v) => Math.round(clamp01(v) * 255));
    return alpha < 1 ? `rgba(${r}, ${g}, ${b}, ${alpha.toFixed(3)})` : `rgb(${r}, ${g}, ${b})`;
  };
  const rgb01ToHex = (rgb) => `#${rgb.map((v) => Math.round(clamp01(v) * 255).toString(16).padStart(2, "0")).join("")}`;
  const hueDistance = (a, b) => { const d = Math.abs(a - b) % 360; return d > 180 ? 360 - d : d; };

  function rgbToHsl(r, g, b) {
    const max = Math.max(r, g, b), min = Math.min(r, g, b), l = (max + min) * 0.5;
    if (max === min) return [0, 0, l];
    const d = max - min, s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    const h = max === r ? (g - b) / d + (g < b ? 6 : 0) : max === g ? (b - r) / d + 2 : (r - g) / d + 4;
    return [(h / 6) * 360, s, l];
  }

  function hslToRgb(h, s, l) {
    if (s === 0) return [l, l, l];
    const hn = (((h % 360) + 360) % 360) / 360, q = l < 0.5 ? l * (1 + s) : l + s - l * s, p = 2 * l - q;
    const ch = (t) => { const tt = (t + 1) % 1; return tt < 1 / 6 ? p + (q - p) * 6 * tt : tt < 0.5 ? q : tt < 2 / 3 ? p + (q - p) * (2 / 3 - tt) * 6 : p; };
    return [ch(hn + 1 / 3), ch(hn), ch(hn - 1 / 3)];
  }

  /* ---- Anti-Muddy 24-Swatch Artwork Palette Extractor ---- */
  let _sampleCanvas = null, _sampleCtx = null;

  function extractPaletteFromPixels(img) {
    try {
      if (!_sampleCanvas) {
        _sampleCanvas = document.createElement("canvas");
        _sampleCanvas.width = _sampleCanvas.height = 48;
        _sampleCtx = _sampleCanvas.getContext("2d", { willReadFrequently: true });
      }
      if (!_sampleCtx) return null;
      _sampleCtx.drawImage(img, 0, 0, 48, 48);
      const data = _sampleCtx.getImageData(0, 0, 48, 48).data, swatches = [];
      for (let gy = 0; gy < 4; gy += 1) {
        for (let gx = 0; gx < 6; gx += 1) {
          const cx = Math.floor(((gx + 0.5) / 6) * 48), cy = Math.floor(((gy + 0.5) / 4) * 48);
          let r = 0, g = 0, b = 0;
          for (let dy = -2; dy <= 2; dy += 1) {
            for (let dx = -2; dx <= 2; dx += 1) {
              const i = (Math.max(0, Math.min(47, cy + dy)) * 48 + Math.max(0, Math.min(47, cx + dx))) * 4;
              r += data[i]; g += data[i + 1]; b += data[i + 2];
            }
          }
          const [h, s, l] = rgbToHsl(r / 6375, g / 6375, b / 6375);
          let score = s * 1.4 + (1 - Math.abs(l - 0.45) * 1.6);
          if (h >= 20 && h <= 54 && s < 0.44 && l < 0.42) score -= 0.72;
          if (s < 0.14) score -= 0.85;
          if (l < 0.08 || l > 0.9) score -= 0.6;
          swatches.push({ h, s, l, score });
        }
      }
      swatches.sort((a, b) => b.score - a.score);
      const picked = [];
      for (const gap of [30, 14]) {
        for (const sw of swatches) {
          if (picked.length < 4 && picked.every((p) => hueDistance(p.h, sw.h) >= gap)) picked.push(sw);
        }
      }
      const anchor = picked[0] || { h: 352, s: 0.72, l: 0.46 }, offsets = [0, 34, -42, 168];
      while (picked.length < 4) {
        const i = picked.length;
        picked.push({ h: (anchor.h + offsets[i] + 360) % 360, s: Math.max(0.42, anchor.s), l: i === 3 ? 0.24 : 0.42 });
      }
      const targetL = [0.46, 0.5, 0.32, 0.22];
      const colors = picked.slice(0, 4).map((sw, i) => {
        const s = Math.min(0.94, Math.max(0.36, sw.s * 1.25));
        let h = sw.h;
        if (h >= 26 && h <= 48 && s < 0.55) h = h < 37 ? 16 : 56;
        return hslToRgb(h, s, clamp01(sw.l * 0.45 + targetL[i] * 0.55));
      });
      return { rgb: colors, hex: colors.map(rgb01ToHex), glow: rgb01ToCss(colors[0], 0.54) };
    } catch { return null; }
  }

  function extractPaletteFromUrl(url) {
    return new Promise((resolve) => {
      if (!url) return resolve(null);
      const img = new Image();
      img.crossOrigin = "anonymous";
      img.onload = () => resolve(extractPaletteFromPixels(img));
      img.onerror = () => resolve(null);
      img.src = url;
    });
  }

  function normalizeFourColors(list) {
    const out = (Array.isArray(list) ? list : []).map(parseColorToRgb01);
    while (out.length < 4) {
      if (out.length === 3) { const b = out[2] || out[0] || DEFAULT_PALETTE[3]; out.push([b[0] * 0.42, b[1] * 0.42, b[2] * 0.52]); }
      else out.push([...DEFAULT_PALETTE[out.length]]);
    }
    return out.slice(0, 4);
  }

  /* ---- Unified GLSL ES 3.00 (WebGL2) & ES 1.00 (WebGL1) Shaders ---- */
  const buildVert = (gl2) => `${gl2 ? "#version 300 es\nprecision highp float;\nin" : "attribute"} vec2 aPos;
${gl2 ? "out" : "varying"} vec2 vUv;
void main() { vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }`;

  const buildFrag = (gl2) => {
    const out = gl2 ? "fragColor" : "gl_FragColor";
    const header = gl2
      ? `#version 300 es\nprecision highp float;\nin vec2 vUv;\nout vec4 fragColor;\nfloat hash12(vec2 p){vec3 p3=fract(vec3(p.xyx)*0.1031);p3+=dot(p3,p3.yzx+33.33);return fract((p3.x+p3.y)*p3.z);}`
      : `precision mediump float;\nvarying vec2 vUv;`;
    return `${header}
uniform vec2 uResolution;
uniform float uTime, uEnergy, uReducedMotion, uAmoled, uCinema;
uniform vec3 uColor0, uColor1, uColor2, uColor3;
void main() {
  if (uAmoled > 0.5) { ${out} = vec4(0.0, 0.0, 0.0, 1.0); return; }
  vec2 uv = vUv;
  float aspect = uResolution.x / max(uResolution.y, 1.0);
  vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);
  float t = mix(uTime, 14.7, uReducedMotion), energy = clamp(uEnergy, 0.0, 1.0);
  float boost = 1.0 + energy * 0.26 + uCinema * 0.14;
  vec2 c0 = vec2(cos(t * 0.173205 + 0.4) * 0.42 * aspect, sin(t * 0.111803 + 0.9) * 0.34);
  vec2 c1 = vec2(sin(t * 0.141421 + 2.1) * 0.46 * aspect, cos(t * 0.161803 + 1.3) * 0.36);
  vec2 c2 = vec2(cos(t * 0.123606 + 4.2) * 0.44 * aspect, sin(t * 0.193185 + 3.1) * 0.38);
  vec2 c3 = vec2(sin(t * 0.097082 + 5.1) * 0.36 * aspect, cos(t * 0.131652 + 4.7) * 0.32);
  float s0 = 0.62 + energy * 0.08, s1 = 0.58 + energy * 0.07, s2 = 0.66 + energy * 0.06, s3 = 0.72;
  vec3 col = vec3(0.032, 0.030, 0.048) + uColor3 * 0.16;
  col += uColor0 * exp(-dot(p - c0, p - c0) / (s0 * s0)) * (0.66 * boost);
  col += uColor1 * exp(-dot(p - c1, p - c1) / (s1 * s1)) * (0.56 * boost);
  col += uColor2 * exp(-dot(p - c2, p - c2) / (s2 * s2)) * (0.60 * boost);
  col += uColor3 * exp(-dot(p - c3, p - c3) / (s3 * s3)) * 0.42;
  float diag = (uv.x * 0.84 - uv.y * 0.68) + 0.14 * sin(uv.y * 3.14159 + t * 0.271828) - (sin(t * 0.151803) * 0.28 + 0.08);
  float rMask = exp(-(diag * diag) / (0.042 + energy * 0.022));
  float shimmer = ${gl2 ? "0.68 + 0.32 * sin(uv.x * 4.2 + uv.y * 2.6 - t * 0.44)" : "1.0"};
  col += mix(uColor1, uColor0, 0.48 + 0.24 * sin(t * 0.23)) * 1.15 * rMask * shimmer * (0.24 + energy * 0.24 + uCinema * 0.08);
  ${gl2 ? "float pd = length(p - vec2(0.0, 0.04)); col += mix(uColor0, uColor1, 0.5) * exp(-(pd * pd) / 0.46) * (0.06 + energy * 0.16);" : ""}
  float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
  if (luma > 0.44) col *= (0.44 + (luma - 0.44) * 0.28) / max(luma, 0.0001);
  vec2 v = (uv - 0.5) * vec2(1.18, 1.12);
  col *= mix(0.56, 1.0, 1.0 - smoothstep(0.24, 0.96, dot(v, v)));
  ${gl2 ? "col += (hash12(gl_FragCoord.xy + fract(t) * 17.0) - 0.5) / 255.0;" : ""}
  ${out} = vec4(clamp(col, 0.0, 1.0), 1.0);
}`;
  };

  /* ---- AmbientShaderEngine (WebGL2 -> WebGL1 -> Canvas 2D Auto-Fallback) ---- */
  class AmbientShaderEngine {
    constructor(canvas) {
      Object.assign(this, {
        canvas, gl: null, ctx2d: null, program: null, vao: null, vbo: null, uniforms: {}, renderer: "Canvas 2D",
        currentColors: DEFAULT_PALETTE.map((c) => [...c]), fromColors: DEFAULT_PALETTE.map((c) => [...c]), targetColors: DEFAULT_PALETTE.map((c) => [...c]),
        lerpStartMs: 0, lerpDurationMs: 900, smoothedEnergy: 0, amoled: false, cinema: false,
        reducedMotionQuery: window.matchMedia("(prefers-reduced-motion: reduce)"),
      });
      this._initContext();
      this.resize();
      this._bindEvents();
    }

    _compile(gl, type, src) {
      const sh = gl.createShader(type);
      if (!sh) return null;
      gl.shaderSource(sh, src); gl.compileShader(sh);
      if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) { gl.deleteShader(sh); return null; }
      return sh;
    }

    _initWebGL(gl2) {
      const opts = { alpha: false, antialias: false, depth: false, stencil: false, preserveDrawingBuffer: false, powerPreference: "low-power" };
      const gl = gl2 ? this.canvas.getContext("webgl2", opts) : (this.canvas.getContext("webgl", opts) || this.canvas.getContext("experimental-webgl", opts));
      if (!gl) return false;
      const vs = this._compile(gl, gl.VERTEX_SHADER, buildVert(gl2)), fs = this._compile(gl, gl.FRAGMENT_SHADER, buildFrag(gl2));
      if (!vs || !fs) { if (vs) gl.deleteShader(vs); if (fs) gl.deleteShader(fs); return false; }

      const prog = gl.createProgram();
      gl.attachShader(prog, vs); gl.attachShader(prog, fs); gl.linkProgram(prog);
      gl.deleteShader(vs); gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) { gl.deleteProgram(prog); return false; }

      const vbo = gl.createBuffer(), posLoc = gl.getAttribLocation(prog, "aPos");
      gl.bindBuffer(gl.ARRAY_BUFFER, vbo);
      gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
      if (gl2) {
        this.vao = gl.createVertexArray();
        gl.bindVertexArray(this.vao);
        gl.enableVertexAttribArray(posLoc); gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);
        gl.bindVertexArray(null);
      } else {
        gl.enableVertexAttribArray(posLoc); gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);
      }
      Object.assign(this, {
        gl, program: prog, vbo, posLoc, isWebGL2: gl2, renderer: gl2 ? "WebGL2" : "WebGL1",
        uniforms: Object.fromEntries(UNIFORM_NAMES.map((name) => [name, gl.getUniformLocation(prog, name)])),
      });
      return true;
    }

    _initContext() {
      if (!this.canvas) return;
      try { if (this._initWebGL(true) || this._initWebGL(false)) return; } catch { /* 2D fallback */ }
      this.gl = null; this.ctx2d = this.canvas.getContext("2d"); this.renderer = "Canvas 2D";
    }

    _bindEvents() {
      if (!this.canvas) return;
      this._onLost = (e) => {
        e.preventDefault();
        this.gl = this.program = this.vbo = this.vao = null;
        this.ctx2d = this.canvas ? this.canvas.getContext("2d") : null;
        this.renderer = "Canvas 2D";
      };
      this._onRestored = () => { this._initContext(); this.resize(); };
      this.canvas.addEventListener("webglcontextlost", this._onLost);
      this.canvas.addEventListener("webglcontextrestored", this._onRestored);
    }

    dispose() {
      if (this.canvas) {
        if (this._onLost) this.canvas.removeEventListener("webglcontextlost", this._onLost);
        if (this._onRestored) this.canvas.removeEventListener("webglcontextrestored", this._onRestored);
      }
      if (this.gl) {
        try {
          if (this.isWebGL2 && this.vao) this.gl.deleteVertexArray(this.vao);
          if (this.vbo) this.gl.deleteBuffer(this.vbo);
          if (this.program) this.gl.deleteProgram(this.program);
        } catch { /* Ignore lost-context errors */ }
      }
      this.gl = this.ctx2d = this.program = this.vbo = this.vao = null;
    }

    resize() {
      if (!this.canvas) return;
      const vw = Math.max(1, window.innerWidth || this.canvas.clientWidth || 640);
      const vh = Math.max(1, window.innerHeight || this.canvas.clientHeight || 360);
      const scale = Math.min(1, 640 / Math.max(vw, vh));
      const w = Math.max(160, Math.round(vw * scale)), h = Math.max(120, Math.round(vh * scale));
      if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; }
      if (this.gl) this.gl.viewport(0, 0, w, h);
    }

    setPalette(colors, immediate = false) {
      const next = normalizeFourColors(colors);
      this.fromColors = (immediate ? next : this.currentColors).map((c) => [...c]);
      this.targetColors = next.map((c) => [...c]);
      if (immediate) { this.currentColors = next.map((c) => [...c]); this.lerpStartMs = 0; }
      else this.lerpStartMs = performance.now();
    }

    setAmoled(flag) { this.amoled = Boolean(flag); }
    setCinema(flag) { this.cinema = Boolean(flag); }
    getRendererName() { return this.renderer; }
    getCurrentPaletteHex() { return this.currentColors.map(rgb01ToHex); }

    _render2d(timeSec, energy, reduced) {
      const ctx = this.ctx2d;
      if (!ctx || !this.canvas) return;
      const w = this.canvas.width, h = this.canvas.height;
      if (this.amoled) { ctx.fillStyle = "#000"; ctx.fillRect(0, 0, w, h); return; }
      const t = reduced ? 14.7 : timeSec, m = Math.max(w, h);
      const cols = this.currentColors.map((rgb) => {
        const l = rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722;
        if (l <= 0.44) return rgb;
        const k = (0.44 + (l - 0.44) * 0.28) / Math.max(l, 1e-4);
        return [clamp01(rgb[0] * k), clamp01(rgb[1] * k), clamp01(rgb[2] * k)];
      });
      ctx.globalCompositeOperation = "source-over";
      ctx.fillStyle = "#09080E"; ctx.fillRect(0, 0, w, h);
      const pools = [
        [0.5 + Math.cos(t * 0.173205 + 0.4) * 0.34, 0.5 + Math.sin(t * 0.111803 + 0.9) * 0.32, 0.58 + energy * 0.08, 0.64],
        [0.5 + Math.sin(t * 0.141421 + 2.1) * 0.36, 0.5 + Math.cos(t * 0.161803 + 1.3) * 0.32, 0.54 + energy * 0.07, 0.52],
        [0.5 + Math.cos(t * 0.123606 + 4.2) * 0.34, 0.5 + Math.sin(t * 0.193185 + 3.1) * 0.34, 0.62, 0.58],
        [0.5 + Math.sin(t * 0.097082 + 5.1) * 0.28, 0.5 + Math.cos(t * 0.131652 + 4.7) * 0.28, 0.66, 0.45],
      ];
      ctx.globalCompositeOperation = "screen";
      pools.forEach(([px, py, r, a], i) => {
        const g = ctx.createRadialGradient(w * px, h * py, 0, w * px, h * py, m * r);
        g.addColorStop(0, rgb01ToCss(cols[i], a)); g.addColorStop(0.55, rgb01ToCss(cols[i], a * 0.34)); g.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = g; ctx.fillRect(0, 0, w, h);
      });
      ctx.save();
      ctx.translate(w * 0.5 + Math.sin(t * 0.151803) * w * 0.18, h * 0.5); ctx.rotate(-0.62);
      const rg = ctx.createLinearGradient(0, -h * 0.26, 0, h * 0.26);
      rg.addColorStop(0, "rgba(0,0,0,0)"); rg.addColorStop(0.5, rgb01ToCss(cols[1], 0.22 + energy * 0.18)); rg.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = rg; ctx.fillRect(-w, -h * 0.26, w * 2, h * 0.52);
      ctx.restore();
      ctx.globalCompositeOperation = "source-over";
      const vig = ctx.createRadialGradient(w * 0.5, h * 0.45, Math.min(w, h) * 0.2, w * 0.5, h * 0.5, m * 0.78);
      vig.addColorStop(0, "rgba(8,8,14,0.08)"); vig.addColorStop(1, "rgba(4,4,10,0.52)");
      ctx.fillStyle = vig; ctx.fillRect(0, 0, w, h);
    }

    render(nowMs, rawEnergy = 0) {
      if (this.lerpStartMs) {
        const raw = clamp01((nowMs - this.lerpStartMs) / this.lerpDurationMs), ease = 1 - Math.pow(1 - raw, 3);
        for (let i = 0; i < 4; i += 1) {
          for (let c = 0; c < 3; c += 1) this.currentColors[i][c] = this.fromColors[i][c] + (this.targetColors[i][c] - this.fromColors[i][c]) * ease;
        }
        if (raw >= 1) this.lerpStartMs = 0;
      }
      this.smoothedEnergy += (clamp01(rawEnergy) - this.smoothedEnergy) * 0.12;
      const reduced = this.reducedMotionQuery.matches ? 1.0 : 0.0, timeSec = nowMs * 0.001;
      if (!this.gl || !this.program) return this._render2d(timeSec, this.smoothedEnergy, reduced > 0.5);

      const gl = this.gl, u = this.uniforms;
      gl.useProgram(this.program);
      gl.uniform2f(u.uResolution, this.canvas.width, this.canvas.height);
      gl.uniform1f(u.uTime, timeSec); gl.uniform1f(u.uEnergy, this.smoothedEnergy);
      gl.uniform1f(u.uReducedMotion, reduced); gl.uniform1f(u.uAmoled, this.amoled ? 1 : 0); gl.uniform1f(u.uCinema, this.cinema ? 1 : 0);
      for (let i = 0; i < 4; i += 1) gl.uniform3fv(u[`uColor${i}`], this.currentColors[i]);
      if (this.isWebGL2 && this.vao) { gl.bindVertexArray(this.vao); gl.drawArrays(gl.TRIANGLES, 0, 3); gl.bindVertexArray(null); }
      else { gl.bindBuffer(gl.ARRAY_BUFFER, this.vbo); gl.enableVertexAttribArray(this.posLoc); gl.vertexAttribPointer(this.posLoc, 2, gl.FLOAT, false, 0, 0); gl.drawArrays(gl.TRIANGLES, 0, 3); }
    }
  }

  window.SitaraShader = { AmbientShaderEngine, extractPaletteFromPixels, extractPaletteFromUrl, parseColorToRgb01, rgb01ToHex, rgb01ToCss };
})();
