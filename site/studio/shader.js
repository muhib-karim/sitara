/* Sitara Web Studio v3.0 APEX: WebGL2 Ambient Mesh & Audio-Reactive Fragment Shader
 * Full-screen triangle shader with automatic WebGL1 and Canvas 2D fallback,
 * Rec.709 soft-knee luma cap, 900ms palette lerp, and anti-muddy HSL palette extractor.
 */
(() => {
  "use strict";

  const DEFAULT_PALETTE = [
    [0.89, 0.14, 0.29],
    [0.96, 0.53, 0.12],
    [0.39, 0.10, 0.31],
    [0.14, 0.08, 0.24],
  ];

  /* --------------------------------------------------------------------------
   * Color Math & Anti-Muddy Artwork Palette Extractor (24 Swatches -> 4 Hues)
   * ------------------------------------------------------------------------ */
  function clamp01(v) {
    return v < 0 ? 0 : v > 1 ? 1 : v;
  }

  function parseColorToRgb01(input) {
    if (Array.isArray(input) && input.length >= 3) {
      const maxVal = Math.max(input[0], input[1], input[2]);
      return maxVal > 1
        ? [clamp01(input[0] / 255), clamp01(input[1] / 255), clamp01(input[2] / 255)]
        : [clamp01(input[0]), clamp01(input[1]), clamp01(input[2])];
    }
    if (typeof input !== "string") return [0.89, 0.14, 0.29];
    const s = input.trim();
    const hexMatch = s.match(/^#([0-9a-f]{3}|[0-9a-f]{6})$/i);
    if (hexMatch) {
      let hex = hexMatch[1];
      if (hex.length === 3) {
        hex = hex[0] + hex[0] + hex[1] + hex[1] + hex[2] + hex[2];
      }
      const n = parseInt(hex, 16);
      return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255];
    }
    const rgbMatch = s.match(/rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)/i);
    if (rgbMatch) {
      return [
        clamp01(Number(rgbMatch[1]) / 255),
        clamp01(Number(rgbMatch[2]) / 255),
        clamp01(Number(rgbMatch[3]) / 255),
      ];
    }
    return [0.89, 0.14, 0.29];
  }

  function rgb01ToCss(rgb, alpha = 1) {
    const r = Math.round(clamp01(rgb[0]) * 255);
    const g = Math.round(clamp01(rgb[1]) * 255);
    const b = Math.round(clamp01(rgb[2]) * 255);
    return alpha < 1 ? `rgba(${r}, ${g}, ${b}, ${alpha.toFixed(3)})` : `rgb(${r}, ${g}, ${b})`;
  }

  function rgb01ToHex(rgb) {
    const hex = (v) => Math.round(clamp01(v) * 255).toString(16).padStart(2, "0");
    return `#${hex(rgb[0])}${hex(rgb[1])}${hex(rgb[2])}`;
  }

  function rgbToHsl(r, g, b) {
    const max = Math.max(r, g, b);
    const min = Math.min(r, g, b);
    const l = (max + min) * 0.5;
    if (max === min) return [0, 0, l];
    const d = max - min;
    const s = l > 0.5 ? d / (2 - max - min) : d / (max + min);
    let h = 0;
    if (max === r) h = (g - b) / d + (g < b ? 6 : 0);
    else if (max === g) h = (b - r) / d + 2;
    else h = (r - g) / d + 4;
    return [(h / 6) * 360, s, l];
  }

  function hslToRgb(h, s, l) {
    const hn = (((h % 360) + 360) % 360) / 360;
    if (s === 0) return [l, l, l];
    const q = l < 0.5 ? l * (1 + s) : l + s - l * s;
    const p = 2 * l - q;
    const hue2rgb = (t) => {
      let tt = t;
      if (tt < 0) tt += 1;
      if (tt > 1) tt -= 1;
      if (tt < 1 / 6) return p + (q - p) * 6 * tt;
      if (tt < 1 / 2) return q;
      if (tt < 2 / 3) return p + (q - p) * (2 / 3 - tt) * 6;
      return p;
    };
    return [hue2rgb(hn + 1 / 3), hue2rgb(hn), hue2rgb(hn - 1 / 3)];
  }

  function hueDistance(h1, h2) {
    const d = Math.abs(h1 - h2) % 360;
    return d > 180 ? 360 - d : d;
  }

  /**
   * Anti-muddy palette extractor from album artwork.
   * Samples 24 swatches (6x4 grid), filters grey-brown muddy drift, boosts
   * saturation by 1.25x, and deduplicates 4 distinct luminous hues.
   */
  let _sharedSampleCanvas = null;
  let _sharedSampleCtx = null;

  function extractPaletteFromPixels(imageSource) {
    try {
      if (!_sharedSampleCanvas) {
        _sharedSampleCanvas = document.createElement("canvas");
        _sharedSampleCanvas.width = 48;
        _sharedSampleCanvas.height = 48;
        _sharedSampleCtx = _sharedSampleCanvas.getContext("2d", { willReadFrequently: true });
      }
      const ctx = _sharedSampleCtx;
      if (!ctx) return null;
      ctx.drawImage(imageSource, 0, 0, 48, 48);
      const imgData = ctx.getImageData(0, 0, 48, 48).data;

      /* Sample 24 swatches across a 6x4 interior grid */
      const swatches = [];
      const cols = 6;
      const rows = 4;
      for (let gy = 0; gy < rows; gy += 1) {
        for (let gx = 0; gx < cols; gx += 1) {
          const cx = Math.floor(((gx + 0.5) / cols) * 48);
          const cy = Math.floor(((gy + 0.5) / rows) * 48);
          let rSum = 0;
          let gSum = 0;
          let bSum = 0;
          let count = 0;
          for (let dy = -2; dy <= 2; dy += 1) {
            for (let dx = -2; dx <= 2; dx += 1) {
              const px = Math.max(0, Math.min(47, cx + dx));
              const py = Math.max(0, Math.min(47, cy + dy));
              const idx = (py * 48 + px) * 4;
              rSum += imgData[idx];
              gSum += imgData[idx + 1];
              bSum += imgData[idx + 2];
              count += 1;
            }
          }
          const r = rSum / (count * 255);
          const g = gSum / (count * 255);
          const b = bSum / (count * 255);
          const [h, s, l] = rgbToHsl(r, g, b);

          /* Penalize muddy grey-brown and extreme dark/white swatches */
          const isMuddyBrown = h >= 20 && h <= 54 && s < 0.44 && l < 0.42;
          const isGrey = s < 0.14;
          const isExtremeLuma = l < 0.08 || l > 0.9;
          let score = s * 1.4 + (1 - Math.abs(l - 0.45) * 1.6);
          if (isMuddyBrown) score -= 0.72;
          if (isGrey) score -= 0.85;
          if (isExtremeLuma) score -= 0.6;

          swatches.push({ h, s, l, score });
        }
      }

      swatches.sort((a, b) => b.score - a.score);

      const picked = [];
      const minHueGap = 30;
      for (const sw of swatches) {
        if (picked.length >= 4) break;
        if (picked.every((p) => hueDistance(p.h, sw.h) >= minHueGap)) {
          picked.push(sw);
        }
      }

      /* Secondary pass with tighter gap if artwork is monochromatic */
      if (picked.length < 4) {
        for (const sw of swatches) {
          if (picked.length >= 4) break;
          if (picked.every((p) => hueDistance(p.h, sw.h) >= 14)) {
            picked.push(sw);
          }
        }
      }

      /* Synthesize rich analogous harmonic fills if still fewer than 4 */
      const anchor = picked[0] || { h: 352, s: 0.72, l: 0.46 };
      const offsets = [0, 34, -42, 168];
      while (picked.length < 4) {
        const idx = picked.length;
        picked.push({
          h: (anchor.h + offsets[idx] + 360) % 360,
          s: Math.max(0.42, anchor.s),
          l: idx === 3 ? 0.24 : 0.42,
        });
      }

      /* Boost saturation 1.25x and normalize luminance into crisp jewel tones */
      const targetLightness = [0.46, 0.50, 0.32, 0.22];
      const colors = picked.slice(0, 4).map((sw, idx) => {
        const boostedS = Math.min(0.94, Math.max(0.36, sw.s * 1.25));
        let cleanH = sw.h;
        /* Nudge residual muddy brown toward warm amber or coral */
        if (cleanH >= 26 && cleanH <= 48 && boostedS < 0.55) {
          cleanH = cleanH < 37 ? 16 : 56;
        }
        const balancedL = clamp01(sw.l * 0.45 + targetLightness[idx] * 0.55);
        return hslToRgb(cleanH, boostedS, balancedL);
      });

      return {
        rgb: colors,
        hex: colors.map(rgb01ToHex),
        glow: rgb01ToCss(colors[0], 0.54),
      };
    } catch {
      return null;
    }
  }

  function extractPaletteFromUrl(url) {
    return new Promise((resolve) => {
      if (!url) {
        resolve(null);
        return;
      }
      const img = new Image();
      img.crossOrigin = "anonymous";
      img.onload = () => resolve(extractPaletteFromPixels(img));
      img.onerror = () => resolve(null);
      img.src = url;
    });
  }

  function normalizeFourColors(list) {
    const parsed = (Array.isArray(list) ? list : []).map(parseColorToRgb01);
    while (parsed.length < 4) {
      if (parsed.length === 3) {
        const base = parsed[2] || parsed[0] || DEFAULT_PALETTE[3];
        parsed.push([base[0] * 0.42, base[1] * 0.42, base[2] * 0.52]);
      } else {
        parsed.push([...DEFAULT_PALETTE[parsed.length]]);
      }
    }
    return parsed.slice(0, 4);
  }

  /* --------------------------------------------------------------------------
   * GLSL Shaders (WebGL2 GLSL ES 3.00 + WebGL1 GLSL ES 1.00)
   * ------------------------------------------------------------------------ */
  const VERT_GL2 = `#version 300 es
precision highp float;
in vec2 aPos;
out vec2 vUv;
void main() {
  vUv = aPos * 0.5 + 0.5;
  gl_Position = vec4(aPos, 0.0, 1.0);
}`;

  const FRAG_GL2 = `#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;

uniform vec2 uResolution;
uniform float uTime;
uniform float uEnergy;
uniform float uReducedMotion;
uniform float uAmoled;
uniform float uCinema;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;
uniform vec3 uColor3;

float hash12(vec2 p) {
  vec3 p3 = fract(vec3(p.xyx) * 0.1031);
  p3 += dot(p3, p3.yzx + 33.33);
  return fract((p3.x + p3.y) * p3.z);
}

void main() {
  if (uAmoled > 0.5) {
    fragColor = vec4(0.0, 0.0, 0.0, 1.0);
    return;
  }

  vec2 uv = vUv;
  float aspect = uResolution.x / max(uResolution.y, 1.0);
  vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);

  float t = mix(uTime, 14.7, uReducedMotion);
  float energy = clamp(uEnergy, 0.0, 1.0);
  float boost = 1.0 + energy * 0.26 + uCinema * 0.14;

  /* 4 orbiting Gaussian color pools driven by irrational frequency ratios */
  vec2 c0 = vec2(
    cos(t * 0.173205 + 0.4) * 0.42 * aspect,
    sin(t * 0.111803 + 0.9) * 0.34
  );
  vec2 c1 = vec2(
    sin(t * 0.141421 + 2.1) * 0.46 * aspect,
    cos(t * 0.161803 + 1.3) * 0.36
  );
  vec2 c2 = vec2(
    cos(t * 0.123606 + 4.2) * 0.44 * aspect,
    sin(t * 0.193185 + 3.1) * 0.38
  );
  vec2 c3 = vec2(
    sin(t * 0.097082 + 5.1) * 0.36 * aspect,
    cos(t * 0.131652 + 4.7) * 0.32
  );

  float s0 = 0.62 + energy * 0.08;
  float s1 = 0.58 + energy * 0.07;
  float s2 = 0.66 + energy * 0.06;
  float s3 = 0.72;

  float w0 = exp(-dot(p - c0, p - c0) / (s0 * s0));
  float w1 = exp(-dot(p - c1, p - c1) / (s1 * s1));
  float w2 = exp(-dot(p - c2, p - c2) / (s2 * s2));
  float w3 = exp(-dot(p - c3, p - c3) / (s3 * s3));

  /* Deep ambient base tinted by dark pool */
  vec3 baseCol = vec3(0.032, 0.030, 0.048) + uColor3 * 0.16;
  vec3 col = baseCol;
  col += uColor0 * w0 * (0.66 * boost);
  col += uColor1 * w1 * (0.56 * boost);
  col += uColor2 * w2 * (0.60 * boost);
  col += uColor3 * w3 * 0.42;

  /* 1 sweeping luminous diagonal ribbon */
  float diagCoord = (uv.x * 0.84 - uv.y * 0.68) + 0.14 * sin(uv.y * 3.14159 + t * 0.271828);
  float ribbonCenter = sin(t * 0.151803) * 0.28 + 0.08;
  float ribbonDist = diagCoord - ribbonCenter;
  float ribbonMask = exp(-(ribbonDist * ribbonDist) / (0.042 + energy * 0.022));
  float ribbonShimmer = 0.68 + 0.32 * sin(uv.x * 4.2 + uv.y * 2.6 - t * 0.44);
  vec3 ribbonCol = mix(uColor1, uColor0, 0.48 + 0.24 * sin(t * 0.23)) * 1.15;
  col += ribbonCol * ribbonMask * ribbonShimmer * (0.24 + energy * 0.24 + uCinema * 0.08);

  /* Gentle audio-energy radial pulse from upper center */
  float pulseDist = length(p - vec2(0.0, 0.04));
  float pulseGlow = exp(-(pulseDist * pulseDist) / 0.46) * (0.06 + energy * 0.16);
  col += mix(uColor0, uColor1, 0.5) * pulseGlow;

  /* Rec.709 soft-knee luma cap for razor-sharp white Liquid Glass text contrast */
  float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
  if (luma > 0.44) {
    float capped = 0.44 + (luma - 0.44) * 0.28;
    col *= capped / max(luma, 0.0001);
  }

  /* Radial vignette */
  vec2 vigUv = (uv - 0.5) * vec2(1.18, 1.12);
  float vig = 1.0 - smoothstep(0.24, 0.96, dot(vigUv, vigUv));
  col *= mix(0.56, 1.0, vig);

  /* Micro-dither to eliminate 8-bit banding */
  float dither = (hash12(gl_FragCoord.xy + fract(t) * 17.0) - 0.5) / 255.0;
  col = clamp(col + dither, 0.0, 1.0);

  fragColor = vec4(col, 1.0);
}`;

  const VERT_GL1 = `
attribute vec2 aPos;
varying vec2 vUv;
void main() {
  vUv = aPos * 0.5 + 0.5;
  gl_Position = vec4(aPos, 0.0, 1.0);
}`;

  const FRAG_GL1 = `
precision mediump float;
varying vec2 vUv;

uniform vec2 uResolution;
uniform float uTime;
uniform float uEnergy;
uniform float uReducedMotion;
uniform float uAmoled;
uniform float uCinema;
uniform vec3 uColor0;
uniform vec3 uColor1;
uniform vec3 uColor2;
uniform vec3 uColor3;

void main() {
  if (uAmoled > 0.5) {
    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
    return;
  }

  vec2 uv = vUv;
  float aspect = uResolution.x / max(uResolution.y, 1.0);
  vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);

  float t = mix(uTime, 14.7, uReducedMotion);
  float energy = clamp(uEnergy, 0.0, 1.0);
  float boost = 1.0 + energy * 0.26 + uCinema * 0.14;

  vec2 c0 = vec2(cos(t * 0.173205 + 0.4) * 0.42 * aspect, sin(t * 0.111803 + 0.9) * 0.34);
  vec2 c1 = vec2(sin(t * 0.141421 + 2.1) * 0.46 * aspect, cos(t * 0.161803 + 1.3) * 0.36);
  vec2 c2 = vec2(cos(t * 0.123606 + 4.2) * 0.44 * aspect, sin(t * 0.193185 + 3.1) * 0.38);
  vec2 c3 = vec2(sin(t * 0.097082 + 5.1) * 0.36 * aspect, cos(t * 0.131652 + 4.7) * 0.32);

  float s0 = 0.62 + energy * 0.08;
  float s1 = 0.58 + energy * 0.07;
  float s2 = 0.66 + energy * 0.06;
  float s3 = 0.72;

  float w0 = exp(-dot(p - c0, p - c0) / (s0 * s0));
  float w1 = exp(-dot(p - c1, p - c1) / (s1 * s1));
  float w2 = exp(-dot(p - c2, p - c2) / (s2 * s2));
  float w3 = exp(-dot(p - c3, p - c3) / (s3 * s3));

  vec3 col = vec3(0.032, 0.030, 0.048) + uColor3 * 0.16;
  col += uColor0 * w0 * (0.66 * boost);
  col += uColor1 * w1 * (0.56 * boost);
  col += uColor2 * w2 * (0.60 * boost);
  col += uColor3 * w3 * 0.42;

  float diagCoord = (uv.x * 0.84 - uv.y * 0.68) + 0.14 * sin(uv.y * 3.14159 + t * 0.271828);
  float ribbonCenter = sin(t * 0.151803) * 0.28 + 0.08;
  float ribbonDist = diagCoord - ribbonCenter;
  float ribbonMask = exp(-(ribbonDist * ribbonDist) / (0.042 + energy * 0.022));
  vec3 ribbonCol = mix(uColor1, uColor0, 0.5) * 1.15;
  col += ribbonCol * ribbonMask * (0.24 + energy * 0.24 + uCinema * 0.08);

  float luma = dot(col, vec3(0.2126, 0.7152, 0.0722));
  if (luma > 0.44) {
    float capped = 0.44 + (luma - 0.44) * 0.28;
    col *= capped / max(luma, 0.0001);
  }

  vec2 vigUv = (uv - 0.5) * vec2(1.18, 1.12);
  float vig = 1.0 - smoothstep(0.24, 0.96, dot(vigUv, vigUv));
  col *= mix(0.56, 1.0, vig);

  gl_FragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
}`;

  /* --------------------------------------------------------------------------
   * AmbientShaderEngine Class (WebGL2 -> WebGL1 -> Canvas 2D Auto-Fallback)
   * ------------------------------------------------------------------------ */
  class AmbientShaderEngine {
    constructor(canvas) {
      this.canvas = canvas;
      this.gl = null;
      this.ctx2d = null;
      this.program = null;
      this.uniforms = {};
      this.vao = null;
      this.vbo = null;
      this.renderer = "Canvas 2D";

      this.currentColors = DEFAULT_PALETTE.map((c) => [...c]);
      this.fromColors = DEFAULT_PALETTE.map((c) => [...c]);
      this.targetColors = DEFAULT_PALETTE.map((c) => [...c]);
      this.lerpStartMs = 0;
      this.lerpDurationMs = 900;

      this.smoothedEnergy = 0;
      this.amoled = false;
      this.cinema = false;
      this.reducedMotionQuery = window.matchMedia("(prefers-reduced-motion: reduce)");

      this._initContext();
      this.resize();
      this._bindEvents();
    }

    _compileShader(gl, type, src) {
      const sh = gl.createShader(type);
      if (!sh) return null;
      gl.shaderSource(sh, src);
      gl.compileShader(sh);
      if (!gl.getShaderParameter(sh, gl.COMPILE_STATUS)) {
        gl.deleteShader(sh);
        return null;
      }
      return sh;
    }

    _initWebGL(isWebGL2) {
      const opts = {
        alpha: false,
        antialias: false,
        depth: false,
        stencil: false,
        preserveDrawingBuffer: false,
        powerPreference: "low-power",
      };
      const gl = isWebGL2
        ? this.canvas.getContext("webgl2", opts)
        : this.canvas.getContext("webgl", opts) || this.canvas.getContext("experimental-webgl", opts);
      if (!gl) return false;

      const vs = this._compileShader(gl, gl.VERTEX_SHADER, isWebGL2 ? VERT_GL2 : VERT_GL1);
      const fs = this._compileShader(gl, gl.FRAGMENT_SHADER, isWebGL2 ? FRAG_GL2 : FRAG_GL1);
      if (!vs || !fs) {
        if (vs) gl.deleteShader(vs);
        if (fs) gl.deleteShader(fs);
        return false;
      }

      const prog = gl.createProgram();
      gl.attachShader(prog, vs);
      gl.attachShader(prog, fs);
      gl.linkProgram(prog);
      gl.deleteShader(vs);
      gl.deleteShader(fs);
      if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) {
        gl.deleteProgram(prog);
        return false;
      }

      /* Full-screen single triangle covering clip space [-1,-1, 3,-1, -1,3] */
      const verts = new Float32Array([-1, -1, 3, -1, -1, 3]);
      const vbo = gl.createBuffer();
      gl.bindBuffer(gl.ARRAY_BUFFER, vbo);
      gl.bufferData(gl.ARRAY_BUFFER, verts, gl.STATIC_DRAW);

      const posLoc = gl.getAttribLocation(prog, "aPos");
      if (isWebGL2) {
        const vao = gl.createVertexArray();
        gl.bindVertexArray(vao);
        gl.enableVertexAttribArray(posLoc);
        gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);
        gl.bindVertexArray(null);
        this.vao = vao;
      } else {
        gl.enableVertexAttribArray(posLoc);
        gl.vertexAttribPointer(posLoc, 2, gl.FLOAT, false, 0, 0);
      }

      this.gl = gl;
      this.program = prog;
      this.vbo = vbo;
      this.posLoc = posLoc;
      this.isWebGL2 = isWebGL2;
      this.renderer = isWebGL2 ? "WebGL2" : "WebGL1";

      const uNames = [
        "uResolution",
        "uTime",
        "uEnergy",
        "uReducedMotion",
        "uAmoled",
        "uCinema",
        "uColor0",
        "uColor1",
        "uColor2",
        "uColor3",
      ];
      this.uniforms = {};
      uNames.forEach((name) => {
        this.uniforms[name] = gl.getUniformLocation(prog, name);
      });
      return true;
    }

    _initContext() {
      if (!this.canvas) return;
      try {
        if (this._initWebGL(true)) return;
        if (this._initWebGL(false)) return;
      } catch {
        /* Fall through cleanly to Canvas 2D */
      }
      this.gl = null;
      this.ctx2d = this.canvas.getContext("2d");
      this.renderer = "Canvas 2D";
    }

    _bindEvents() {
      if (!this.canvas) return;
      this._onContextLost = (e) => {
        e.preventDefault();
        this.gl = null;
        this.program = null;
        this.vbo = null;
        this.vao = null;
        this.ctx2d = this.canvas ? this.canvas.getContext("2d") : null;
        this.renderer = "Canvas 2D";
      };
      this._onContextRestored = () => {
        this._initContext();
        this.resize();
      };
      this.canvas.addEventListener("webglcontextlost", this._onContextLost);
      this.canvas.addEventListener("webglcontextrestored", this._onContextRestored);
    }

    dispose() {
      if (this.canvas) {
        if (this._onContextLost) this.canvas.removeEventListener("webglcontextlost", this._onContextLost);
        if (this._onContextRestored) this.canvas.removeEventListener("webglcontextrestored", this._onContextRestored);
      }
      if (this.gl) {
        try {
          if (this.isWebGL2 && this.vao) this.gl.deleteVertexArray(this.vao);
          if (this.vbo) this.gl.deleteBuffer(this.vbo);
          if (this.program) this.gl.deleteProgram(this.program);
        } catch {
          /* Ignore context-already-lost cleanup errors */
        }
      }
      this.gl = null;
      this.ctx2d = null;
      this.program = null;
      this.vbo = null;
      this.vao = null;
    }

    resize() {
      if (!this.canvas) return;
      const vw = Math.max(1, window.innerWidth || this.canvas.clientWidth || 640);
      const vh = Math.max(1, window.innerHeight || this.canvas.clientHeight || 360);
      /* Cap internal render resolution for low power: smooth Gaussian field needs <= 640px */
      const maxDim = 640;
      const scale = Math.min(1, maxDim / Math.max(vw, vh));
      const w = Math.max(160, Math.round(vw * scale));
      const h = Math.max(120, Math.round(vh * scale));
      if (this.canvas.width !== w || this.canvas.height !== h) {
        this.canvas.width = w;
        this.canvas.height = h;
      }
      if (this.gl) {
        this.gl.viewport(0, 0, w, h);
      }
    }

    setPalette(colors, immediate = false) {
      const next = normalizeFourColors(colors);
      if (immediate) {
        this.currentColors = next.map((c) => [...c]);
        this.fromColors = next.map((c) => [...c]);
        this.targetColors = next.map((c) => [...c]);
        this.lerpStartMs = 0;
        return;
      }
      this.fromColors = this.currentColors.map((c) => [...c]);
      this.targetColors = next.map((c) => [...c]);
      this.lerpStartMs = performance.now();
    }

    setAmoled(flag) {
      this.amoled = Boolean(flag);
    }

    setCinema(flag) {
      this.cinema = Boolean(flag);
    }

    getRendererName() {
      return this.renderer;
    }

    getCurrentPaletteHex() {
      return this.currentColors.map(rgb01ToHex);
    }

    _updateColorLerp(nowMs) {
      if (!this.lerpStartMs) return;
      const elapsed = nowMs - this.lerpStartMs;
      const raw = clamp01(elapsed / this.lerpDurationMs);
      /* Smooth cubic ease-out 900ms interpolation */
      const ease = 1 - Math.pow(1 - raw, 3);
      for (let i = 0; i < 4; i += 1) {
        for (let ch = 0; ch < 3; ch += 1) {
          this.currentColors[i][ch] =
            this.fromColors[i][ch] + (this.targetColors[i][ch] - this.fromColors[i][ch]) * ease;
        }
      }
      if (raw >= 1) {
        this.lerpStartMs = 0;
      }
    }

    _applySoftKneeCap(rgb) {
      const luma = rgb[0] * 0.2126 + rgb[1] * 0.7152 + rgb[2] * 0.0722;
      if (luma <= 0.44) return rgb;
      const capped = 0.44 + (luma - 0.44) * 0.28;
      const k = capped / Math.max(luma, 0.0001);
      return [clamp01(rgb[0] * k), clamp01(rgb[1] * k), clamp01(rgb[2] * k)];
    }

    _render2d(timeSec, energy, reduced) {
      const ctx = this.ctx2d;
      if (!ctx || !this.canvas) return;
      const w = this.canvas.width;
      const h = this.canvas.height;

      if (this.amoled) {
        ctx.fillStyle = "#000000";
        ctx.fillRect(0, 0, w, h);
        return;
      }

      const t = reduced ? 14.7 : timeSec;
      const c0 = this._applySoftKneeCap(this.currentColors[0]);
      const c1 = this._applySoftKneeCap(this.currentColors[1]);
      const c2 = this._applySoftKneeCap(this.currentColors[2]);
      const c3 = this._applySoftKneeCap(this.currentColors[3]);

      ctx.globalCompositeOperation = "source-over";
      ctx.fillStyle = "#09080E";
      ctx.fillRect(0, 0, w, h);

      const pools = [
        {
          x: w * (0.5 + Math.cos(t * 0.173205 + 0.4) * 0.34),
          y: h * (0.5 + Math.sin(t * 0.111803 + 0.9) * 0.32),
          r: Math.max(w, h) * (0.58 + energy * 0.08),
          col: c0,
          a: 0.64,
        },
        {
          x: w * (0.5 + Math.sin(t * 0.141421 + 2.1) * 0.36),
          y: h * (0.5 + Math.cos(t * 0.161803 + 1.3) * 0.32),
          r: Math.max(w, h) * (0.54 + energy * 0.07),
          col: c1,
          a: 0.52,
        },
        {
          x: w * (0.5 + Math.cos(t * 0.123606 + 4.2) * 0.34),
          y: h * (0.5 + Math.sin(t * 0.193185 + 3.1) * 0.34),
          r: Math.max(w, h) * 0.62,
          col: c2,
          a: 0.58,
        },
        {
          x: w * (0.5 + Math.sin(t * 0.097082 + 5.1) * 0.28),
          y: h * (0.5 + Math.cos(t * 0.131652 + 4.7) * 0.28),
          r: Math.max(w, h) * 0.66,
          col: c3,
          a: 0.45,
        },
      ];

      ctx.globalCompositeOperation = "screen";
      for (const p of pools) {
        const g = ctx.createRadialGradient(p.x, p.y, 0, p.x, p.y, p.r);
        g.addColorStop(0, rgb01ToCss(p.col, p.a));
        g.addColorStop(0.55, rgb01ToCss(p.col, p.a * 0.34));
        g.addColorStop(1, "rgba(0,0,0,0)");
        ctx.fillStyle = g;
        ctx.fillRect(0, 0, w, h);
      }

      /* Sweeping luminous diagonal ribbon */
      ctx.save();
      const ribbonShift = Math.sin(t * 0.151803) * w * 0.18;
      ctx.translate(w * 0.5 + ribbonShift, h * 0.5);
      ctx.rotate(-0.62);
      const rg = ctx.createLinearGradient(0, -h * 0.26, 0, h * 0.26);
      rg.addColorStop(0, "rgba(0,0,0,0)");
      rg.addColorStop(0.5, rgb01ToCss(c1, 0.22 + energy * 0.18));
      rg.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = rg;
      ctx.fillRect(-w, -h * 0.26, w * 2, h * 0.52);
      ctx.restore();

      /* Soft contrast vignette */
      ctx.globalCompositeOperation = "source-over";
      const vig = ctx.createRadialGradient(
        w * 0.5,
        h * 0.45,
        Math.min(w, h) * 0.2,
        w * 0.5,
        h * 0.5,
        Math.max(w, h) * 0.78
      );
      vig.addColorStop(0, "rgba(8,8,14,0.08)");
      vig.addColorStop(1, "rgba(4,4,10,0.52)");
      ctx.fillStyle = vig;
      ctx.fillRect(0, 0, w, h);
    }

    render(nowMs, rawEnergy = 0) {
      this._updateColorLerp(nowMs);
      this.smoothedEnergy += (clamp01(rawEnergy) - this.smoothedEnergy) * 0.12;
      const reduced = this.reducedMotionQuery.matches ? 1.0 : 0.0;
      const timeSec = nowMs * 0.001;

      if (!this.gl || !this.program) {
        this._render2d(timeSec, this.smoothedEnergy, reduced > 0.5);
        return;
      }

      const gl = this.gl;
      gl.useProgram(this.program);
      gl.uniform2f(this.uniforms.uResolution, this.canvas.width, this.canvas.height);
      gl.uniform1f(this.uniforms.uTime, timeSec);
      gl.uniform1f(this.uniforms.uEnergy, this.smoothedEnergy);
      gl.uniform1f(this.uniforms.uReducedMotion, reduced);
      gl.uniform1f(this.uniforms.uAmoled, this.amoled ? 1.0 : 0.0);
      gl.uniform1f(this.uniforms.uCinema, this.cinema ? 1.0 : 0.0);
      gl.uniform3fv(this.uniforms.uColor0, this.currentColors[0]);
      gl.uniform3fv(this.uniforms.uColor1, this.currentColors[1]);
      gl.uniform3fv(this.uniforms.uColor2, this.currentColors[2]);
      gl.uniform3fv(this.uniforms.uColor3, this.currentColors[3]);

      if (this.isWebGL2 && this.vao) {
        gl.bindVertexArray(this.vao);
        gl.drawArrays(gl.TRIANGLES, 0, 3);
        gl.bindVertexArray(null);
      } else {
        gl.bindBuffer(gl.ARRAY_BUFFER, this.vbo);
        gl.enableVertexAttribArray(this.posLoc);
        gl.vertexAttribPointer(this.posLoc, 2, gl.FLOAT, false, 0, 0);
        gl.drawArrays(gl.TRIANGLES, 0, 3);
      }
    }
  }

  window.SitaraShader = {
    AmbientShaderEngine,
    extractPaletteFromPixels,
    extractPaletteFromUrl,
    parseColorToRgb01,
    rgb01ToHex,
    rgb01ToCss,
  };
})();
