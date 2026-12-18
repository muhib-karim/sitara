/* Sitara WebGL2 Carbon Studio & Archival Paper Ambient Shader Engine */
(() => {
  "use strict";

  const DEFAULT_PALETTE = [[0.114, 0.176, 0.345], [0.482, 0.325, 0.106], [0.227, 0.106, 0.22], [0.055, 0.067, 0.114]];
  const UNIFORM_NAMES = ["uResolution", "uTime", "uEnergy", "uReducedMotion", "uAmoled", "uCinema", "uLightMode", "uColor0", "uColor1", "uColor2", "uColor3"];
  const clamp01 = (v) => (v < 0 ? 0 : v > 1 ? 1 : v);

  function parseColorToRgb01(input) {
    if (Array.isArray(input) && input.length >= 3) { const k = Math.max(input[0], input[1], input[2]) > 1 ? 1 / 255 : 1; return [clamp01(input[0] * k), clamp01(input[1] * k), clamp01(input[2] * k)]; }
    if (typeof input !== "string") return DEFAULT_PALETTE[0];
    const s = input.trim(), hm = /^#([0-9a-f]{3}|[0-9a-f]{6})$/i.exec(s);
    if (hm) { const n = parseInt(hm[1].length === 3 ? hm[1].replace(/(.)/g, "$1$1") : hm[1], 16); return [((n >> 16) & 255) / 255, ((n >> 8) & 255) / 255, (n & 255) / 255]; }
    const rm = /rgba?\(\s*([\d.]+)\s*,\s*([\d.]+)\s*,\s*([\d.]+)/i.exec(s);
    return rm ? [clamp01(rm[1] / 255), clamp01(rm[2] / 255), clamp01(rm[3] / 255)] : DEFAULT_PALETTE[0];
  }
  const rgb01ToCss = (rgb, alpha = 1) => { const [r, g, b] = rgb.map((v) => Math.round(clamp01(v) * 255)); return alpha < 1 ? `rgba(${r},${g},${b},${alpha.toFixed(3)})` : `rgb(${r},${g},${b})`; };
  const rgb01ToHex = (rgb) => `#${rgb.map((v) => Math.round(clamp01(v) * 255).toString(16).padStart(2, "0")).join("")}`;

  let _sc = null, _sctx = null;
  function extractPaletteFromPixels(img) {
    try {
      if (!_sc) { _sc = document.createElement("canvas"); _sc.width = _sc.height = 48; _sctx = _sc.getContext("2d", { willReadFrequently: true }); }
      if (!_sctx) return null; _sctx.drawImage(img, 0, 0, 48, 48);
      return window.SitaraCore?.extractOklchPalette(_sctx.getImageData(0, 0, 48, 48).data, 48, 48, document.documentElement.dataset.theme !== "light") || null;
    } catch { return null; }
  }
  const extractPaletteFromUrl = (url) => new Promise((res) => { if (!url) return res(null); const im = new Image(); im.crossOrigin = "anonymous"; im.onload = () => res(extractPaletteFromPixels(im)); im.onerror = () => res(null); im.src = url; });

  const buildVert = (gl2) => `${gl2 ? "#version 300 es\nprecision highp float;\nin" : "attribute"} vec2 aPos; ${gl2 ? "out" : "varying"} vec2 vUv; void main(){ vUv = aPos * 0.5 + 0.5; gl_Position = vec4(aPos, 0.0, 1.0); }`;
  const buildFrag = (gl2) => `${gl2 ? "#version 300 es\nprecision highp float;\nin vec2 vUv;\nout vec4 fragColor;" : "precision mediump float;\nvarying vec2 vUv;"}
float hash12(vec2 p){vec3 p3=fract(vec3(p.xyx)*0.1031);p3+=dot(p3,p3.yzx+33.33);return fract((p3.x+p3.y)*p3.z);}
uniform vec2 uResolution; uniform float uTime,uEnergy,uReducedMotion,uAmoled,uCinema,uLightMode; uniform vec3 uColor0,uColor1,uColor2,uColor3;
void main(){
  if(uAmoled>0.5){${gl2 ? "fragColor" : "gl_FragColor"}=vec4(vec3(uLightMode>0.5?1.0:0.0),1.0);return;}
  vec2 uv=vUv; float aspect=uResolution.x/max(uResolution.y,1.0), t=mix(uTime,14.7,uReducedMotion), en=clamp(uEnergy,0.0,1.0), boost=1.0+en*0.28+uCinema*0.44;
  vec2 p=vec2((uv.x-0.5)*aspect,uv.y-0.5), c0=vec2(cos(t*0.173+0.4)*0.42*aspect,sin(t*0.112+0.9)*0.34), c1=vec2(sin(t*0.141+2.1)*0.46*aspect,cos(t*0.162+1.3)*0.36), c2=vec2(cos(t*0.124+4.2)*0.44*aspect,sin(t*0.193+3.1)*0.38), c3=vec2(sin(t*0.097+5.1)*0.36*aspect,cos(t*0.132+4.7)*0.32);
  vec3 field=uColor0*exp(-dot(p-c0,p-c0)/(0.42+en*0.08))*(0.38*boost)+uColor1*exp(-dot(p-c1,p-c1)/(0.38+en*0.07))*(0.32*boost)+uColor2*exp(-dot(p-c2,p-c2)/(0.46+en*0.06))*(0.34*boost)+uColor3*exp(-dot(p-c3,p-c3)/0.54)*0.24;
  float diag=(uv.x*0.84-uv.y*0.68)+0.14*sin(uv.y*3.14159+t*0.27)-(sin(t*0.15)*0.28+0.08);
  field+=mix(uColor1,uColor0,0.5+0.2*sin(t*0.23))*exp(-(diag*diag)/(0.045+en*0.02))*(0.14+en*0.14);
  float grain=(hash12(gl_FragCoord.xy+fract(t)*19.3)-0.5)*0.015;
  if(uLightMode>0.5){ vec3 mist=mix(vec3(0.980,0.976,0.969),clamp(field*1.35+0.48,0.0,1.0),0.16); float pl=dot(mist,vec3(0.2126,0.7152,0.0722)); mist*=clamp(pl,0.92,0.97)/max(pl,1e-4); ${gl2 ? "fragColor" : "gl_FragColor"}=vec4(clamp(mist+grain*0.8,0.0,1.0),1.0); return; }
  vec3 col=vec3(0.035,0.039,0.051)+uColor3*0.10+field; float luma=dot(col,vec3(0.2126,0.7152,0.0722)), ceilL=mix(0.12,0.22,uCinema), knee=mix(0.09,0.20,uCinema);
  if(luma>ceilL) col*=(ceilL+knee*(1.0-exp(-(luma-ceilL)/0.18)))/max(luma,1e-4);
  vec2 v=(uv-0.5)*vec2(1.18,1.12); col*=mix(0.62,1.0,1.0-smoothstep(0.24,0.96,dot(v,v))); ${gl2 ? "fragColor" : "gl_FragColor"}=vec4(clamp(col+grain,0.0,1.0),1.0);
}`;

  class AmbientShaderEngine {
    constructor(canvas) {
      Object.assign(this, { canvas, gl: null, ctx2d: null, program: null, vao: null, vbo: null, uniforms: {}, renderer: "Canvas 2D", currentColors: DEFAULT_PALETTE.map((c) => [...c]), fromColors: DEFAULT_PALETTE.map((c) => [...c]), targetColors: DEFAULT_PALETTE.map((c) => [...c]), lerpStartMs: 0, lerpDurationMs: 900, smoothedEnergy: 0, amoled: false, cinema: false, lightMode: false, playing: false, _dirty: true, reducedMotionQuery: window.matchMedia("(prefers-reduced-motion: reduce)") });
      this._initContext(); this.resize(); this._markDirty = () => { if (!document.hidden) this._dirty = true; };
      document.addEventListener("visibilitychange", this._markDirty); this.reducedMotionQuery.addEventListener?.("change", this._markDirty);
      if (canvas) {
        this._onLost = (e) => { e.preventDefault(); this.gl = this.program = this.vbo = this.vao = null; this.ctx2d = canvas.getContext("2d"); this.renderer = "Canvas 2D"; };
        this._onRestored = () => { this._initContext(); this.resize(); this._dirty = true; };
        canvas.addEventListener("webglcontextlost", this._onLost); canvas.addEventListener("webglcontextrestored", this._onRestored);
      }
    }
    _compile(gl, type, src) { const s = gl.createShader(type); if (!s) return null; gl.shaderSource(s, src); gl.compileShader(s); if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) { gl.deleteShader(s); return null; } return s; }
    _initWebGL(gl2) {
      const o = { alpha: false, antialias: false, depth: false, stencil: false, preserveDrawingBuffer: false, powerPreference: "low-power" };
      const gl = gl2 ? this.canvas.getContext("webgl2", o) : (this.canvas.getContext("webgl", o) || this.canvas.getContext("experimental-webgl", o)); if (!gl) return false;
      const vs = this._compile(gl, gl.VERTEX_SHADER, buildVert(gl2)), fs = this._compile(gl, gl.FRAGMENT_SHADER, buildFrag(gl2)); if (!vs || !fs) { vs && gl.deleteShader(vs); fs && gl.deleteShader(fs); return false; }
      const p = gl.createProgram(); gl.attachShader(p, vs); gl.attachShader(p, fs); gl.linkProgram(p); gl.deleteShader(vs); gl.deleteShader(fs); if (!gl.getProgramParameter(p, gl.LINK_STATUS)) { gl.deleteProgram(p); return false; }
      const vbo = gl.createBuffer(), pos = gl.getAttribLocation(p, "aPos"); gl.bindBuffer(gl.ARRAY_BUFFER, vbo); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
      if (gl2) { this.vao = gl.createVertexArray(); gl.bindVertexArray(this.vao); gl.enableVertexAttribArray(pos); gl.vertexAttribPointer(pos, 2, gl.FLOAT, false, 0, 0); gl.bindVertexArray(null); }
      else { gl.enableVertexAttribArray(pos); gl.vertexAttribPointer(pos, 2, gl.FLOAT, false, 0, 0); }
      Object.assign(this, { gl, program: p, vbo, posLoc: pos, isWebGL2: gl2, renderer: gl2 ? "WebGL2" : "WebGL1", uniforms: Object.fromEntries(UNIFORM_NAMES.map((n) => [n, gl.getUniformLocation(p, n)])) });
      return true;
    }
    _initContext() { if (!this.canvas) return; try { if (this._initWebGL(true) || this._initWebGL(false)) return; } catch { /* 2D */ } this.gl = null; this.ctx2d = this.canvas.getContext("2d"); this.renderer = "Canvas 2D"; }
    dispose() { document.removeEventListener("visibilitychange", this._markDirty); this.reducedMotionQuery.removeEventListener?.("change", this._markDirty); if (this.canvas) { this.canvas.removeEventListener("webglcontextlost", this._onLost); this.canvas.removeEventListener("webglcontextrestored", this._onRestored); } try { if (this.gl) { this.isWebGL2 && this.vao && this.gl.deleteVertexArray(this.vao); this.vbo && this.gl.deleteBuffer(this.vbo); this.program && this.gl.deleteProgram(this.program); } } catch { /* Ignore */ } this.gl = this.ctx2d = this.program = this.vbo = this.vao = null; }
    resize() { if (!this.canvas) return; const vw = Math.max(1, window.innerWidth || 640), vh = Math.max(1, window.innerHeight || 360), sc = Math.min(1, 640 / Math.max(vw, vh)), w = Math.max(160, Math.round(vw * sc)), h = Math.max(120, Math.round(vh * sc)); if (this.canvas.width !== w || this.canvas.height !== h) { this.canvas.width = w; this.canvas.height = h; this._dirty = true; } this.gl?.viewport(0, 0, w, h); }
    setPalette(colors, immediate = false) { const out = (Array.isArray(colors) ? colors : []).map(parseColorToRgb01); while (out.length < 4) out.push([...DEFAULT_PALETTE[out.length]]); const next = out.slice(0, 4); this.fromColors = (immediate || this.reducedMotionQuery.matches ? next : this.currentColors).map((c) => [...c]); this.targetColors = next.map((c) => [...c]); this._dirty = true; if (immediate || this.reducedMotionQuery.matches) { this.currentColors = next.map((c) => [...c]); this.lerpStartMs = 0; } else this.lerpStartMs = performance.now(); }
    setPlaying(flag) { const v = Boolean(flag); if (this.playing !== v) { this.playing = v; this._dirty = true; } }
    setAmoled(flag) { const v = Boolean(flag); if (this.amoled !== v) { this.amoled = v; this._dirty = true; } }
    setCinema(flag) { const v = Boolean(flag); if (this.cinema !== v) { this.cinema = v; this._dirty = true; } }
    setLightMode(flag) { const v = Boolean(flag); if (this.lightMode !== v) { this.lightMode = v; this._dirty = true; } }
    isPaused() { return Boolean(document.hidden || this.reducedMotionQuery.matches); }
    isTransitioning() { return Boolean(this._dirty || this.lerpStartMs || this.smoothedEnergy >= 0.002); }
    getRendererName() { return this.renderer; }
    getCurrentPaletteHex() { return this.currentColors.map(rgb01ToHex); }
    _render2d(t, en, red) {
      const ctx = this.ctx2d; if (!ctx || !this.canvas) return; const w = this.canvas.width, h = this.canvas.height, m = Math.max(w, h), tm = red ? 14.7 : t; ctx.globalCompositeOperation = "source-over";
      if (this.amoled) { ctx.fillStyle = this.lightMode ? "#fff" : "#000"; ctx.fillRect(0, 0, w, h); return; }
      ctx.fillStyle = this.lightMode ? "#F6F5F2" : "#08080A"; ctx.fillRect(0, 0, w, h); ctx.globalCompositeOperation = this.lightMode ? "multiply" : "screen";
      [[0.5 + Math.cos(tm * 0.173) * 0.34, 0.5 + Math.sin(tm * 0.112) * 0.32, 0.58 + en * 0.08, 0], [0.5 + Math.sin(tm * 0.141 + 2) * 0.36, 0.5 + Math.cos(tm * 0.162 + 1) * 0.32, 0.54 + en * 0.07, 1], [0.5 + Math.cos(tm * 0.124 + 4) * 0.34, 0.5 + Math.sin(tm * 0.193 + 3) * 0.34, 0.62, 2]].forEach(([px, py, r, i]) => { const g = ctx.createRadialGradient(w * px, h * py, 0, w * px, h * py, m * r); g.addColorStop(0, rgb01ToCss(this.currentColors[i], this.lightMode ? 0.08 : 0.32)); g.addColorStop(1, "rgba(0,0,0,0)"); ctx.fillStyle = g; ctx.fillRect(0, 0, w, h); });
      ctx.globalCompositeOperation = "source-over";
    }
    render(nowMs, rawEnergy = 0, force = false) {
      if (document.hidden) return false;
      const red = this.reducedMotionQuery.matches, enIn = clamp01(rawEnergy);
      if (red) { if (!force && !this._dirty) return false; this.currentColors = this.targetColors.map((c) => [...c]); this.lerpStartMs = 0; this.smoothedEnergy = 0; }
      else {
        if (!force && !this._dirty && !this.lerpStartMs && (this.amoled || (!this.playing && enIn < 0.002 && this.smoothedEnergy < 0.002))) return false;
        if (this.lerpStartMs) { const raw = clamp01((nowMs - this.lerpStartMs) / this.lerpDurationMs), ease = 1 - Math.pow(1 - raw, 3); for (let i = 0; i < 4; i += 1) for (let c = 0; c < 3; c += 1) this.currentColors[i][c] = this.fromColors[i][c] + (this.targetColors[i][c] - this.fromColors[i][c]) * ease; if (raw >= 1) this.lerpStartMs = 0; }
        this.smoothedEnergy += (enIn - this.smoothedEnergy) * 0.12; if (this.smoothedEnergy < 0.001 && enIn < 0.001) this.smoothedEnergy = 0;
      }
      this._dirty = false; const tSec = nowMs * 0.001; if (!this.gl || !this.program) { this._render2d(tSec, this.smoothedEnergy, red); return true; }
      const gl = this.gl, u = this.uniforms; gl.useProgram(this.program);
      gl.uniform2f(u.uResolution, this.canvas.width, this.canvas.height); gl.uniform1f(u.uTime, tSec); gl.uniform1f(u.uEnergy, this.smoothedEnergy);
      gl.uniform1f(u.uReducedMotion, red ? 1 : 0); gl.uniform1f(u.uAmoled, this.amoled ? 1 : 0); gl.uniform1f(u.uCinema, this.cinema ? 1 : 0); gl.uniform1f(u.uLightMode, this.lightMode ? 1 : 0);
      for (let i = 0; i < 4; i += 1) gl.uniform3fv(u[`uColor${i}`], this.currentColors[i]);
      if (this.isWebGL2 && this.vao) { gl.bindVertexArray(this.vao); gl.drawArrays(gl.TRIANGLES, 0, 3); gl.bindVertexArray(null); }
      else { gl.bindBuffer(gl.ARRAY_BUFFER, this.vbo); gl.enableVertexAttribArray(this.posLoc); gl.vertexAttribPointer(this.posLoc, 2, gl.FLOAT, false, 0, 0); gl.drawArrays(gl.TRIANGLES, 0, 3); }
      return true;
    }
  }
  window.SitaraShader = { AmbientShaderEngine, extractPaletteFromPixels, extractPaletteFromUrl, parseColorToRgb01, rgb01ToHex, rgb01ToCss };
})();
