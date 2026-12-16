/* Sitara v4.0 NOVA: 4-Style High-DPI Lyrics Poster & Taste DNA PNG Studio */
(() => {
  "use strict";

  const F_DISP = '"Plus Jakarta Sans", "Inter", system-ui, sans-serif', F_BODY = '"Inter", system-ui, sans-serif';
  const DIMS = { "4:5": [1080, 1350], "9:16": [1080, 1920] }, FALLBACK_MESH = ["#1D2D58", "#F5B841", "#3A1B38", "#0E111D"];
  const withCtx = (ctx, fn) => { ctx.save(); fn(); ctx.restore(); }, addStops = (g, s) => { s.forEach(([o, c]) => g.addColorStop(o, c)); return g; };
  const fillRect = (ctx, x, y, w, h, f) => { ctx.fillStyle = f; ctx.fillRect(x, y, w, h); }, fillCircle = (ctx, x, y, r, f) => { ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fillStyle = f; ctx.fill(); };
  const rgba = (hex, a) => (window.SitaraShader ? window.SitaraShader.rgb01ToCss(window.SitaraShader.parseColorToRgb01(hex), a) : `rgba(245,184,65,${a})`);
  const drawMark = (ctx, cx, cy, sz, a = 0.92) => window.SitaraShared?.drawSitaraMark?.(ctx, cx, cy, sz, a);
  const drawText = (ctx, t, x, y, font, fill, align = "left", base = "top") => withCtx(ctx, () => { ctx.font = font; ctx.fillStyle = fill; ctx.textAlign = align; ctx.textBaseline = base; ctx.fillText(t, x, y); });
  const rr = (ctx, x, y, w, h, r) => { const d = Math.min(r, w * 0.5, h * 0.5); ctx.beginPath(); ctx.moveTo(x + d, y); ctx.arcTo(x + w, y, x + w, y + h, d); ctx.arcTo(x + w, y + h, x, y + h, d); ctx.arcTo(x, y + h, x, y, d); ctx.arcTo(x, y, x + w, y, d); ctx.closePath(); };

  function drawCover(ctx, x, y, s, r, img, pal) {
    withCtx(ctx, () => { ctx.shadowColor = rgba(pal?.[0] || "#243B6B", 0.45); ctx.shadowBlur = s * 0.25; ctx.shadowOffsetY = s * 0.08; rr(ctx, x, y, s, s, r); ctx.fillStyle = "#090A0D"; ctx.fill(); });
    withCtx(ctx, () => { rr(ctx, x, y, s, s, r); ctx.clip(); if (img?.complete && img.naturalWidth > 0) { const sc = Math.max(s / img.naturalWidth, s / img.naturalHeight), dw = img.naturalWidth * sc, dh = img.naturalHeight * sc; ctx.drawImage(img, x + (s - dw) * 0.5, y + (s - dh) * 0.5, dw, dh); } else window.SitaraShared?.drawProceduralCover?.(ctx, x, y, s, pal); });
    withCtx(ctx, () => { rr(ctx, x + 1, y + 1, s - 2, s - 2, r); ctx.strokeStyle = "rgba(255,255,255,0.24)"; ctx.lineWidth = 2; ctx.stroke(); });
  }
  function wrapLines(ctx, text, maxW) {
    const out = []; let cur = "";
    for (const w of String(text || "").trim().split(/\s+/).filter(Boolean)) {
      const c = cur ? `${cur} ${w}` : w;
      if (ctx.measureText(c).width <= maxW) cur = c; else if (!cur) { let sl = ""; for (const ch of Array.from(w)) { if (ctx.measureText(sl + ch).width > maxW && sl) { out.push(sl); sl = ch; } else sl += ch; } cur = sl; } else { out.push(cur); cur = w; }
    }
    if (cur) out.push(cur); return out;
  }
  function drawMeshBg(ctx, w, h, colors) {
    const c = [0, 1, 2, 3].map((i) => colors?.[i] || FALLBACK_MESH[i]); fillRect(ctx, 0, 0, w, h, "#090A0D");
    for (const [px, py, rad, ci, a] of [[0.22, 0.2, 0.85, 0, 0.52], [0.84, 0.28, 0.78, 1, 0.42], [0.34, 0.82, 0.86, 2, 0.5]]) fillRect(ctx, 0, 0, w, h, addStops(ctx.createRadialGradient(w * px, h * py, 0, w * px, h * py, w * rad), [[0, rgba(c[ci], a)], [0.55, rgba(c[ci], a * 0.3)], [1, "rgba(0,0,0,0)"]]));
    fillRect(ctx, 0, 0, w, h, addStops(ctx.createRadialGradient(w * 0.5, h * 0.42, w * 0.22, w * 0.5, h * 0.5, h * 0.82), [[0, "rgba(9,10,13,0.12)"], [1, "rgba(6,7,10,0.68)"]]));
  }
  function drawLyrics(ctx, lines, box, opts) {
    const { showTranslit, rtl, align = "left", glow = null } = opts; let sz = [66, 56, 48, 42][Math.min(3, Math.max(0, lines.length - 1))];
    for (let k = 0; k < 6; k += 1, sz -= 5) {
      const romSz = Math.round(sz * 0.46), gap = Math.round(sz * 0.58); let totalH = 0;
      const blocks = lines.map((it) => { ctx.font = `800 ${sz}px ${F_DISP}`; const main = wrapLines(ctx, it.text, box.w); totalH += main.length * sz * 1.2; let rom = []; if (showTranslit && it.rom) { ctx.font = `500 ${romSz}px ${F_BODY}`; rom = wrapLines(ctx, it.rom, box.w); totalH += rom.length * romSz * 1.32 + 8; } totalH += gap; return { main, rom }; });
      if (totalH - gap <= box.h || sz <= 28) {
        let y = box.y + Math.max(0, (box.h - (totalH - gap)) * 0.45); const x = align === "center" ? box.x + box.w * 0.5 : rtl ? box.x + box.w : box.x;
        return withCtx(ctx, () => {
          ctx.textAlign = align === "center" ? "center" : rtl ? "right" : "left"; ctx.textBaseline = "top"; if (rtl) ctx.direction = "rtl";
          for (const blk of blocks) {
            ctx.font = `800 ${sz}px ${F_DISP}`; ctx.fillStyle = "#FFF"; if (glow) { ctx.shadowColor = glow; ctx.shadowBlur = 20; }
            for (const row of blk.main) { ctx.fillText(row, x, y); y += sz * 1.2; }
            ctx.shadowBlur = 0; if (blk.rom.length) { y += 6; ctx.font = `500 ${romSz}px ${F_BODY}`; ctx.fillStyle = "rgba(255,255,255,0.72)"; for (const row of blk.rom) { ctx.fillText(row, x, y); y += romSz * 1.32; } }
            y += gap;
          }
        });
      }
    }
  }
  const drawFooter = (ctx, x, y, sz, title, rightX = 0, tag = "") => {
    drawMark(ctx, x + sz * 0.5, y, sz, 0.9); drawText(ctx, title, x + sz + 12, y, `700 24px ${F_DISP}`, "rgba(255,255,255,0.84)", "left", "middle");
    if (tag) drawText(ctx, tag, rightX, y, `500 22px ${F_BODY}`, "rgba(255,255,255,0.5)", "right", "middle");
  };

  const STYLES = {
    glass(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, pad = 76, cy = tall ? 176 : 96, ch = h - cy * 2, cw = w - pad * 2, ix = pad + 64, iw = cw - 128, art = tall ? 154 : 136, hy = cy + 66, mx = ix + art + 36, divY = hy + art + 48, fy = cy + ch - 64;
      drawMeshBg(ctx, w, h, mesh);
      withCtx(ctx, () => { rr(ctx, pad, cy, cw, ch, 52); ctx.fillStyle = addStops(ctx.createLinearGradient(pad, cy, pad, cy + ch), [[0, "rgba(255,255,255,0.14)"], [0.45, "rgba(17,19,24,0.56)"], [1, "rgba(11,13,18,0.72)"]]); ctx.shadowColor = "rgba(0,0,0,0.48)"; ctx.shadowBlur = 64; ctx.fill(); ctx.strokeStyle = "rgba(255,255,255,0.22)"; ctx.lineWidth = 2; ctx.stroke(); });
      drawCover(ctx, ix, hy, art, 26, o.coverImg, o.palette); ctx.font = `800 40px ${F_DISP}`;
      const tLines = wrapLines(ctx, o.title, iw - art - 36).slice(0, 2); tLines.forEach((ln, i) => drawText(ctx, ln, mx, hy + 14 + i * 48, `800 40px ${F_DISP}`, "#FFF"));
      drawText(ctx, o.artist, mx, hy + 24 + tLines.length * 48, `500 28px ${F_BODY}`, "rgba(255,255,255,0.72)");
      fillRect(ctx, ix, divY, iw, 1.5, "rgba(255,255,255,0.14)");
      drawLyrics(ctx, o.lines, { x: ix, y: divY + 44, w: iw, h: cy + ch - 112 - (divY + 56) }, { showTranslit: o.showTranslit, rtl: o.rtl, glow: "rgba(255,255,255,0.2)" });
      drawFooter(ctx, ix, fy, 40, "Sitara Studio", ix + iw, o.signalTag || "Optical Liquid Glass");
    },
    vinyl(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, sz = tall ? 430 : 356, sx = Math.round(w * 0.5 - sz * 0.66), sy = tall ? 210 : 124, dr = sz * 0.47, dcx = sx + sz * 0.92, dcy = sy + sz * 0.5, padX = 96, ly = sy + sz + (tall ? 105 : 74), fy = h - 134;
      drawMeshBg(ctx, w, h, mesh); fillCircle(ctx, dcx, dcy, dr, "#090A0D");
      withCtx(ctx, () => { ctx.beginPath(); ctx.arc(dcx, dcy, dr, 0, Math.PI * 2); ctx.clip(); for (let r = dr * 0.42; r < dr * 0.96; r += 6) { ctx.beginPath(); ctx.arc(dcx, dcy, r, 0, Math.PI * 2); ctx.strokeStyle = "rgba(255,255,255,0.06)"; ctx.stroke(); } fillCircle(ctx, dcx, dcy, dr * 0.34, mesh[1] || "#F5B841"); fillCircle(ctx, dcx, dcy, dr * 0.055, "#090A0D"); });
      drawCover(ctx, sx, sy, sz, 20, o.coverImg, o.palette); drawLyrics(ctx, o.lines, { x: padX, y: ly, w: w - padX * 2, h: fy - ly - 42 }, { showTranslit: o.showTranslit, rtl: o.rtl });
      fillRect(ctx, padX, fy - 22, w - padX * 2, 1.5, "rgba(255,255,255,0.16)"); drawText(ctx, o.title, padX, fy, `800 32px ${F_DISP}`, "#FFF");
      drawText(ctx, `${o.artist} · ${o.album || "LP Pressing"}`, padX, fy + 42, `500 24px ${F_BODY}`, "rgba(255,255,255,0.65)"); drawMark(ctx, w - padX - 24, fy + 32, 46, 0.88);
    },
    editorial(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, m = 64, bandH = tall ? 560 : 420, art = tall ? 290 : 230, ax = m + 38, ay = m + 114, tx = ax + art + 40, fy = h - m - 90;
      fillRect(ctx, 0, 0, w, h, "#090A0D"); fillRect(ctx, 0, 0, w, bandH, addStops(ctx.createLinearGradient(0, 0, w, bandH), [[0, mesh[0] || "#1D2D58"], [0.68, mesh[2] || "#3A1B38"], [1, "#111318"]]));
      ctx.strokeStyle = "rgba(255,255,255,0.22)"; ctx.lineWidth = 1.5; ctx.strokeRect(m, m, w - m * 2, h - m * 2);
      drawText(ctx, "SITARA EDITION", m + 34, m + 40, `700 22px ${F_DISP}`, "rgba(255,255,255,0.9)", "left", "middle");
      drawText(ctx, o.bpm ? `${o.bpm} BPM · ${o.durationLabel || "STUDIO"}` : "STUDIO EDITION", w - m - 34, m + 40, `600 22px ${F_BODY}`, "rgba(255,255,255,0.72)", "right", "middle");
      fillRect(ctx, m, m + 76, w - m * 2, 1.5, "rgba(255,255,255,0.22)"); fillRect(ctx, m, bandH, w - m * 2, 1.5, "rgba(255,255,255,0.22)");
      drawCover(ctx, ax, ay, art, 16, o.coverImg, o.palette); ctx.font = `800 54px ${F_DISP}`;
      const tLines = wrapLines(ctx, o.title, w - m - 38 - tx).slice(0, 3); tLines.forEach((ln, i) => drawText(ctx, ln, tx, ay + 12 + i * 62, `800 54px ${F_DISP}`, "#FFF"));
      drawText(ctx, o.artist, tx, ay + 24 + tLines.length * 62, `600 28px ${F_BODY}`, "rgba(255,255,255,0.84)");
      drawLyrics(ctx, o.lines, { x: m + 46, y: bandH + 64, w: w - (m + 46) * 2, h: fy - bandH - 104 }, { showTranslit: o.showTranslit, rtl: o.rtl });
      fillRect(ctx, m, fy, w - m * 2, 1.5, "rgba(255,255,255,0.18)"); drawFooter(ctx, m + 28, fy + 46, 38, "Sitara v4.0 NOVA");
    },
    neon(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, art = tall ? 310 : 244, ay = tall ? 156 : 104, waveY = h - 184, ly = ay + art + (tall ? 176 : 148);
      drawMeshBg(ctx, w, h, mesh);
      withCtx(ctx, () => { rr(ctx, 42, 42, w - 84, h - 84, 48); ctx.strokeStyle = rgba(mesh[1] || "#F5B841", 0.55); ctx.lineWidth = 3; ctx.stroke(); });
      drawCover(ctx, Math.round((w - art) * 0.5), ay, art, 36, o.coverImg, o.palette);
      drawText(ctx, o.title, w * 0.5, ay + art + 34, `800 42px ${F_DISP}`, "#FFF", "center"); drawText(ctx, o.artist, w * 0.5, ay + art + 88, `500 26px ${F_BODY}`, "rgba(255,255,255,0.78)", "center");
      drawLyrics(ctx, o.lines, { x: 96, y: ly, w: w - 192, h: waveY - ly - 42 }, { showTranslit: o.showTranslit, rtl: o.rtl, align: "center" });
      for (let i = 0, bars = 36, bw = (w - 220 - 350) / 36; i < bars; i += 1) { const bh = 14 + (0.25 + 0.75 * Math.abs(Math.sin(i * 0.48 + 0.9) * Math.cos(i * 0.21))) * 42; ctx.fillStyle = i % 3 === 0 ? rgba(mesh[1] || "#F5B841", 0.78) : "rgba(255,255,255,0.38)"; rr(ctx, 110 + i * (bw + 10), waveY - bh * 0.5, bw, bh, bw * 0.5); ctx.fill(); }
      drawFooter(ctx, w * 0.5 - 106, h - 98, 36, "Sitara Studio");
    },
  };

  function renderLyricsPoster(canvas, opts) { if (!canvas) return; const [w, h] = DIMS[opts.ratio === "9:16" ? "9:16" : "4:5"], ctx = canvas.getContext("2d"); if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; } if (ctx) (STYLES[opts.style] || STYLES.glass)(ctx, w, h, { ...opts, lines: opts.lines?.length ? opts.lines.slice(0, 4) : [{ text: opts.title || "Sitara Studio", rom: "" }] }); }
  const downloadCanvasPng = (canvas, filename) => new Promise((res) => { const go = (href, rev) => { const a = document.createElement("a"); a.href = href; a.download = filename; document.body.appendChild(a); a.click(); a.remove(); rev && setTimeout(() => URL.revokeObjectURL(href), 1200); res(true); }; if (canvas.toBlob) canvas.toBlob((b) => (b ? go(URL.createObjectURL(b), true) : res(false)), "image/png"); else go(canvas.toDataURL("image/png"), false); });
  const exportOffscreen = (fn, p, name) => { const c = document.createElement("canvas"); fn(c, p); return downloadCanvasPng(c, name); };
  const exportLyricsPoster = (o) => exportOffscreen(renderLyricsPoster, o, `sitara-poster-${String(o.title || "track").toLowerCase().replace(/[^a-z0-9]+/g, "-")}-${o.style || "glass"}-${o.ratio === "9:16" ? "9x16" : "4x5"}.png`);

  function renderTasteDnaPoster(canvas, r) {
    if (!canvas || !r) return; const w = 1080, h = 1920, pad = 76, ctx = canvas.getContext("2d"); if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; } if (!ctx) return;
    const aura = r.auraColors || FALLBACK_MESH, ocx = w * 0.5, ocy = 468, or = 216, cardY = 954, cardW = w - pad * 2, ix = pad + 56, iw = cardW - 112, eqY = cardY + 518;
    drawMeshBg(ctx, w, h, aura); drawMark(ctx, pad + 26, 118, 52, 0.94); drawText(ctx, "Sitara Taste DNA", pad + 68, 118, `800 32px ${F_DISP}`, "#FFF", "left", "middle");
    fillCircle(ctx, ocx, ocy, or, addStops(ctx.createRadialGradient(ocx - 54, ocy - 54, 18, ocx, ocy, or), [[0, "#FFF"], [0.3, aura[1]], [0.7, aura[0]], [1, aura[2]]]));
    drawText(ctx, r.archetype || "Midnight Alchemist", ocx, 772, `800 68px ${F_DISP}`, "#FFF", "center");
    drawText(ctx, `${r.chronotype || "Nocturnal"} · ${r.totalMinutes || 0} min · ${r.totalPlays || 0} plays`, ocx, 862, `500 28px ${F_BODY}`, "rgba(255,255,255,0.8)", "center");
    withCtx(ctx, () => { rr(ctx, pad, cardY, cardW, 770, 44); ctx.fillStyle = "rgba(17,19,24,0.62)"; ctx.fill(); ctx.strokeStyle = "rgba(255,255,255,0.2)"; ctx.lineWidth = 2; ctx.stroke(); });
    drawText(ctx, "Most Played Tracks", ix, cardY + 48, `700 24px ${F_DISP}`, "rgba(255,255,255,0.62)");
    (r.topTracks || []).slice(0, 4).forEach((tr, i) => { const ry = cardY + 104 + i * 96; ctx.fillStyle = "rgba(255,255,255,0.08)"; rr(ctx, ix, ry, iw, 78, 22); ctx.fill(); drawText(ctx, `${i + 1}  ${tr.title.slice(0, 26)}`, ix + 26, ry + 14, `700 28px ${F_DISP}`, "#FFF"); drawText(ctx, `${tr.plays} plays`, ix + iw - 26, ry + 26, `700 24px ${F_BODY}`, "rgba(255,255,255,0.85)", "right"); });
    [["Bass", r.bassPct || 50, aura[0]], ["Mids", r.midPct || 50, aura[1]], ["Air", r.treblePct || 50, "#58A6FF"]].forEach(([lbl, val, col], i) => { const by = eqY + 54 + i * 54, bw = iw - 180; drawText(ctx, lbl, ix, by, `600 22px ${F_BODY}`, "rgba(255,255,255,0.82)"); ctx.fillStyle = "rgba(255,255,255,0.14)"; rr(ctx, ix + 96, by + 6, bw, 16, 8); ctx.fill(); ctx.fillStyle = col; rr(ctx, ix + 96, by + 6, Math.max(24, bw * (Math.min(100, Math.max(8, val)) / 100)), 16, 8); ctx.fill(); drawText(ctx, `${Math.round(val)}%`, ix + iw, by, `600 22px ${F_BODY}`, "rgba(255,255,255,0.72)", "right"); });
  }
  const exportTasteDnaPoster = (report) => exportOffscreen(renderTasteDnaPoster, report, "sitara-taste-dna-replay-9x16.png");
  window.SitaraPoster = { renderLyricsPoster, exportLyricsPoster, renderTasteDnaPoster, exportTasteDnaPoster };
})();