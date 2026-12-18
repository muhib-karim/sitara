/* Sitara v7.0.0: 4-Style High-DPI Editorial Lyrics Poster & Taste DNA PNG Studio */
(() => {
  "use strict";

  const F_DISP = '"InterDisplay", "Inter", system-ui, sans-serif', F_BODY = '"Inter", system-ui, sans-serif';
  const DIMS = { "4:5": [1080, 1350], "9:16": [1080, 1920] }, S = () => window.SitaraShared;
  const rr = (ctx, x, y, w, h, r) => { ctx.beginPath(); ctx.roundRect ? ctx.roundRect(x, y, w, h, r) : ctx.rect(x, y, w, h); };
  const drawMark = (ctx, cx, cy, size, a = 0.94, color = "#F5F5F7") => S()?.drawSitaraMark ? S().drawSitaraMark(ctx, cx, cy, size, a, 0, color) : (ctx.save(), ctx.translate(cx, cy), ctx.fillStyle = color, ctx.beginPath(), ctx.arc(0, 0, size * 0.25, 0, Math.PI * 2), ctx.fill(), ctx.restore());

  function drawCover(ctx, x, y, s, r, cover, pal, coverStyle) {
    const img = cover?.img || cover; ctx.save(); rr(ctx, x, y, s, s, r); ctx.clip();
    if (img?.complete && img.naturalWidth > 0) ctx.drawImage(img, x, y, s, s);
    else if (S()?.drawProceduralCover) S().drawProceduralCover(ctx, x, y, s, pal, 0.14, 0, coverStyle);
    else { ctx.fillStyle = pal?.[0] || "#47444A"; ctx.fillRect(x, y, s, s); }
    ctx.restore();
  }
  function wrapLines(ctx, text, maxW, maxLines = 4) {
    const words = String(text || "").trim().split(/\s+/).filter(Boolean), out = []; let cur = "";
    for (const w of words) { const n = cur ? `${cur} ${w}` : w; if (ctx.measureText(n).width <= maxW || !cur) cur = n; else { out.push(cur); cur = w; if (out.length >= maxLines - 1) break; } }
    if (cur) out.push(cur);
    return out.length ? out.slice(0, maxLines) : [""];
  }
  function drawMeshBg(ctx, w, h, colors, paper = false) {
    const [a, b, c, d] = colors?.length >= 4 ? colors : ["#2A211E", "#1F1E22", "#141213", "#08080A"];
    const bg = ctx.createLinearGradient(0, 0, w * 0.8, h); bg.addColorStop(0, paper ? "#F6F5F2" : d); bg.addColorStop(1, paper ? "#ECEAE4" : "#08080A");
    ctx.fillStyle = bg; ctx.fillRect(0, 0, w, h);
    for (const [fx, fy, fr, col, al] of (paper ? [[0.18, 0.20, 0.72, "#FFFFFF", 0.45], [0.85, 0.78, 0.70, "#ECEAE4", 0.35]] : [[0.20, 0.22, 0.85, a, 0.50], [0.82, 0.24, 0.72, b, 0.42], [0.46, 0.80, 0.82, c, 0.46]])) {
      const g = ctx.createRadialGradient(w * fx, h * fy, 0, w * fx, h * fy, w * fr); g.addColorStop(0, col); g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.save(); ctx.globalAlpha = al; ctx.fillStyle = g; ctx.fillRect(0, 0, w, h); ctx.restore();
    }
    ctx.save(); ctx.fillStyle = paper ? "rgba(17,17,19,0.025)" : "rgba(255,255,255,0.028)";
    for (let i = 0; i < 650; i += 1) ctx.fillRect((i * 197 + 31) % w, (i * 419 + 73) % h, 2, 2);
    ctx.restore();
  }
  function drawLyricsBlock(ctx, lines, box, { dark = true, rtl = false, showTranslit = true }) {
    const count = lines.length, sz = count <= 1 ? 82 : count === 2 ? 70 : count === 3 ? 58 : 50;
    const blocks = lines.map((l) => { ctx.font = `800 ${sz}px ${F_DISP}`; return { wrapped: wrapLines(ctx, l.text, box.w, 3), rom: showTranslit && l.rom ? String(l.rom) : "" }; });
    const lineH = Math.round(sz * 1.18), romH = Math.round(sz * 0.48), gap = count <= 2 ? 32 : 24;
    let y = box.y + Math.max(0, (box.h - blocks.reduce((acc, b, i) => acc + b.wrapped.length * lineH + (b.rom ? romH + 10 : 0) + (i ? gap : 0), 0)) * 0.46) + sz * 0.85;
    ctx.textAlign = rtl ? "right" : "left";
    const tx = rtl ? box.x + box.w : box.x;
    for (const blk of blocks) {
      ctx.font = `800 ${sz}px ${F_DISP}`; ctx.fillStyle = dark ? "#F5F5F7" : "#111113";
      for (const ln of blk.wrapped) { if (y > box.y + box.h - 24) break; ctx.fillText(ln, tx, y, box.w); y += lineH; }
      if (blk.rom && y <= box.y + box.h) { ctx.font = `500 ${Math.round(sz * 0.36)}px ${F_BODY}`; ctx.fillStyle = dark ? "rgba(245,245,247,0.68)" : "rgba(17,17,19,0.62)"; ctx.fillText(blk.rom, tx, y - 4, box.w); y += romH; }
      y += gap - 8;
    }
    ctx.textAlign = "left";
  }
  function drawColophon(ctx, w, h, o, dark = true) {
    const padX = 84, fy = h - 104, ink = dark ? "#F5F5F7" : "#111113";
    ctx.strokeStyle = dark ? "rgba(255,255,255,0.12)" : "rgba(17,17,19,0.12)"; ctx.lineWidth = 2;
    ctx.beginPath(); ctx.moveTo(padX, fy - 24); ctx.lineTo(w - padX, fy - 24); ctx.stroke();
    ctx.fillStyle = ink; ctx.font = `700 28px ${F_DISP}`; ctx.fillText("Sitara Studio · v7.0.0", padX, fy + 16);
    ctx.fillStyle = dark ? "rgba(245,245,247,0.64)" : "rgba(17,17,19,0.62)"; ctx.font = `500 21px ${F_BODY}`; ctx.fillText(`${o.artist || "Sitara"} · ${o.album || "Studio Edition"}`, padX, fy + 50, w - padX * 2 - 70);
    drawMark(ctx, w - padX - 22, fy + 20, 48, 0.96, ink);
  }

  const STYLE_BUILDERS = {
    glass: (_, w, h, o) => ({ dark: true, slab: true, ax: 112, ay: 130, art: 168, r: 18, sub: `${o.artist || ""}${o.bpm ? ` · ${o.bpm} BPM` : ""}`, ly: { x: 112, y: 346, w: w - 224, h: h - 540 } }),
    vinyl: (ctx, w, h) => {
      const art = Math.round(h * 0.27), ax = 84, ay = 84;
      ctx.save(); ctx.beginPath(); ctx.arc(ax + art * 0.94, ay + art * 0.5, art * 0.45, 0, Math.PI * 2); ctx.fillStyle = "#08080A"; ctx.fill(); ctx.strokeStyle = "rgba(255,255,255,0.16)"; ctx.lineWidth = 2; ctx.stroke(); ctx.restore();
      return { dark: true, ax, ay, art, r: 16, eyebrow: "33 RPM edition", ly: { x: 84, y: ay + art + 52, w: w - 168, h: h - ay - art - 220 } };
    },
    editorial: (_, w, h) => ({ dark: false, ax: 84, ay: 88, art: 172, r: 16, eyebrow: "Archival edition", ruleCol: "rgba(17,17,19,0.12)", ruleY: 294, ly: { x: 84, y: 326, w: w - 168, h: h - 490 } }),
    neon: (_, w, h, o) => { const art = Math.round(h * 0.25); return { dark: true, ax: 84, ay: 88, art, r: 18, ruleCol: o.palette?.[0] || "#F5B841", ruleY: 88 + art + 36, ly: { x: 84, y: 88 + art + 64, w: w - 168, h: h - 88 - art - 230 } }; },
  };
  function renderLyricsPoster(canvas, opts) {
    if (!canvas) return;
    const [w, h] = DIMS[opts.ratio === "9:16" ? "9:16" : "4:5"], ctx = canvas.getContext("2d");
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    if (!ctx) return;
    const o = { ...opts, lines: opts.lines?.length ? opts.lines.slice(0, 4) : [{ text: opts.title || "Sitara Studio", rom: "" }] };
    drawMeshBg(ctx, w, h, o.mesh, opts.style === "editorial");
    const c = (STYLE_BUILDERS[opts.style] || STYLE_BUILDERS.glass)(ctx, w, h, o);
    if (c.slab) { ctx.save(); rr(ctx, 56, 72, w - 112, h - 144, 22); ctx.fillStyle = "rgba(17, 17, 20, 0.74)"; ctx.fill(); ctx.strokeStyle = "rgba(255, 255, 255, 0.10)"; ctx.lineWidth = 2; ctx.stroke(); ctx.restore(); }
    drawCover(ctx, c.ax, c.ay, c.art, c.r, o.coverImg, o.palette, o.coverStyle);
    const tx = c.ax + c.art + 34, maxW = w - tx - (c.slab ? 112 : 72), ink = c.dark ? "#F5F5F7" : "#111113", muted = c.dark ? "rgba(245,245,247,0.68)" : "rgba(17,17,19,0.64)";
    if (c.eyebrow) { ctx.fillStyle = c.dark ? "rgba(245,245,247,0.58)" : "rgba(17,17,19,0.58)"; ctx.font = `600 20px ${F_BODY}`; ctx.fillText(c.eyebrow, tx, c.ay + 52, maxW); }
    ctx.fillStyle = ink; ctx.font = `800 42px ${F_DISP}`; ctx.fillText(o.title || "Sitara Studio", tx, c.ay + (c.eyebrow ? 104 : 74), maxW);
    ctx.fillStyle = muted; ctx.font = `500 26px ${F_BODY}`; ctx.fillText(c.sub || o.artist || "", tx, c.ay + (c.eyebrow ? 148 : 118), maxW);
    if (c.ruleCol) { ctx.strokeStyle = c.ruleCol; ctx.lineWidth = 2; ctx.beginPath(); ctx.moveTo(c.ax, c.ruleY); ctx.lineTo(w - c.ax, c.ruleY); ctx.stroke(); }
    drawLyricsBlock(ctx, o.lines, c.ly, { dark: c.dark, rtl: o.rtl, showTranslit: o.showTranslit });
    drawColophon(ctx, w, h, o, c.dark);
  }

  const downloadCanvasPng = (canvas, filename) => new Promise((res) => canvas.toBlob((blob) => {
    if (!blob) return res(false);
    const url = URL.createObjectURL(blob), a = document.createElement("a"); a.href = url; a.download = filename; document.body.appendChild(a); a.click(); a.remove();
    setTimeout(() => URL.revokeObjectURL(url), 1200); res(true);
  }, "image/png"));
  const exportOffscreen = (fn, p, name) => { const c = document.createElement("canvas"); fn(c, p); return downloadCanvasPng(c, name); };
  const exportLyricsPoster = (o) => exportOffscreen(renderLyricsPoster, o, `sitara-poster-${String(o.title || "track").toLowerCase().replace(/[^a-z0-9]+/g, "-")}-${o.style || "glass"}-${o.ratio === "9:16" ? "9x16" : "4x5"}.png`);

  function renderTasteDnaPoster(canvas, r) {
    if (!canvas) return;
    if (canvas.width !== 1080 || canvas.height !== 1920) { canvas.width = 1080; canvas.height = 1920; }
    const ctx = canvas.getContext("2d"); if (!ctx) return;
    drawMeshBg(ctx, 1080, 1920, r.mesh || ["#2A211E", "#1F1E22", "#141213", "#08080A"], false); drawMark(ctx, 124, 124, 58, 0.96, "#F5F5F7");
    ctx.fillStyle = "rgba(245,245,247,0.58)"; ctx.font = `600 24px ${F_BODY}`; ctx.fillText("Taste DNA telemetry", 174, 132);
    ctx.fillStyle = "#F5F5F7"; ctx.font = `800 58px ${F_DISP}`; ctx.fillText(r.archetype || "Sonic Explorer", 96, 250, 888);
    ctx.fillStyle = "rgba(245,245,247,0.68)"; ctx.font = `500 28px ${F_BODY}`; ctx.fillText(r.chronotype || "Nocturnal listener", 96, 304, 888);
    ctx.fillStyle = "#F5F5F7"; ctx.font = `800 42px ${F_DISP}`; ctx.fillText(`${r.plays || 142} plays · ${r.hoursLabel || "9h 42m"} · ${r.eqBias || "Flat"}`, 96, 412, 888);
    let y = 510;
    (r.topTracks || []).slice(0, 5).forEach((tr, i) => {
      ctx.fillStyle = "rgba(255,255,255,0.06)"; rr(ctx, 96, y, 888, 118, 16); ctx.fill();
      drawCover(ctx, 116, y + 15, 88, 10, tr.coverImg || null, tr.palette, tr.coverStyle ?? i);
      ctx.fillStyle = "#F5F5F7"; ctx.font = `700 30px ${F_DISP}`; ctx.fillText(`${i + 1}. ${tr.title}`, 226, y + 54, 620);
      ctx.fillStyle = "rgba(245,245,247,0.66)"; ctx.font = `500 23px ${F_BODY}`; ctx.fillText(tr.artist || "", 226, y + 92, 620); y += 142;
    });
    drawColophon(ctx, 1080, 1920, { artist: "Sitara Web Studio", album: "2026 Replay" }, true);
  }
  const exportTasteDnaPoster = (report) => exportOffscreen(renderTasteDnaPoster, report, "sitara-taste-dna-replay-9x16.png");
  window.SitaraPoster = { renderLyricsPoster, exportLyricsPoster, renderTasteDnaPoster, exportTasteDnaPoster };
})();
