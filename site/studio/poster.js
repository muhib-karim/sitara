/* Sitara Web Studio v3.0 APEX: 4-Style High-DPI Lyrics Poster & Taste DNA PNG Studio
 * Deterministic Canvas 2D renderer exporting 1080x1350 (4:5) & 1080x1920 (9:16) PNGs.
 */
(() => {
  "use strict";

  const F_DISP = '"Plus Jakarta Sans", "Inter", system-ui, -apple-system, sans-serif';
  const F_BODY = '"Inter", system-ui, -apple-system, sans-serif';
  const DIMS = { "4:5": [1080, 1350], "9:16": [1080, 1920] };
  const FALLBACK_MESH = ["#E4234A", "#F4861E", "#641A4E", "#1A1030"];
  const MESH_POOLS = {
    glass: [[0.22, 0.18, 0.85, 0, 0.66], [0.84, 0.26, 0.76, 1, 0.52], [0.36, 0.82, 0.86, 2, 0.64], [0.78, 0.78, 0.7, 3, 0.54]],
    vinyl: [[0.5, 0.28, 0.9, 0, 0.52], [0.2, 0.76, 0.8, 2, 0.55], [0.85, 0.82, 0.68, 3, 0.62]],
    neon: [[0.18, 0.18, 0.85, 0, 0.72], [0.85, 0.34, 0.78, 1, 0.62], [0.25, 0.84, 0.88, 2, 0.68], [0.82, 0.86, 0.72, 0, 0.44]],
  };

  const withCtx = (ctx, fn) => { ctx.save(); fn(); ctx.restore(); };
  const addStops = (g, stops) => { stops.forEach(([o, c]) => g.addColorStop(o, c)); return g; };
  const fillRect = (ctx, x, y, w, h, fill) => { ctx.fillStyle = fill; ctx.fillRect(x, y, w, h); };
  const fillCircle = (ctx, x, y, r, fill) => { ctx.beginPath(); ctx.arc(x, y, r, 0, Math.PI * 2); ctx.fillStyle = fill; ctx.fill(); };

  function rr(ctx, x, y, w, h, r) {
    const rad = Math.min(r, w * 0.5, h * 0.5);
    ctx.beginPath(); ctx.moveTo(x + rad, y);
    ctx.arcTo(x + w, y, x + w, y + h, rad); ctx.arcTo(x + w, y + h, x, y + h, rad);
    ctx.arcTo(x, y + h, x, y, rad); ctx.arcTo(x, y, x + w, y, rad); ctx.closePath();
  }

  function rgba(hex, a) {
    if (window.SitaraShader && window.SitaraShader.parseColorToRgb01) return window.SitaraShader.rgb01ToCss(window.SitaraShader.parseColorToRgb01(hex), a);
    const h = String(hex || "#FA2D48").replace("#", "").padEnd(6, "0");
    const n = parseInt(h.length === 3 ? h.replace(/(.)/g, "$1$1") : h.slice(0, 6), 16);
    return `rgba(${(n >> 16) & 255}, ${(n >> 8) & 255}, ${n & 255}, ${a})`;
  }

  const drawMark = (ctx, cx, cy, size, alpha = 0.92) =>
    window.SitaraShared && window.SitaraShared.drawSitaraMark ? window.SitaraShared.drawSitaraMark(ctx, cx, cy, size, alpha) : withCtx(ctx, () => fillCircle(ctx, cx, cy, size * 0.3, `rgba(255,255,255,${alpha})`));

  const drawText = (ctx, text, x, y, font, fill, align = "left", base = "top", glow = null) => withCtx(ctx, () => {
    ctx.font = font; ctx.fillStyle = fill; ctx.textAlign = align; ctx.textBaseline = base;
    if (glow) { ctx.shadowColor = glow; ctx.shadowBlur = 24; }
    ctx.fillText(text, x, y);
  });

  function drawCover(ctx, x, y, size, r, img, palette) {
    withCtx(ctx, () => { ctx.shadowColor = rgba((palette && palette[0]) || "#FA2D48", 0.42); ctx.shadowBlur = size * 0.28; ctx.shadowOffsetY = size * 0.08; rr(ctx, x, y, size, size, r); ctx.fillStyle = "#101018"; ctx.fill(); });
    withCtx(ctx, () => {
      rr(ctx, x, y, size, size, r); ctx.clip();
      if (img && img.complete && img.naturalWidth > 0) {
        const sc = Math.max(size / img.naturalWidth, size / img.naturalHeight), dw = img.naturalWidth * sc, dh = img.naturalHeight * sc;
        ctx.drawImage(img, x + (size - dw) * 0.5, y + (size - dh) * 0.5, dw, dh);
      } else if (window.SitaraShared && window.SitaraShared.drawProceduralCover) window.SitaraShared.drawProceduralCover(ctx, x, y, size, palette);
    });
    withCtx(ctx, () => { rr(ctx, x + 1, y + 1, size - 2, size - 2, r); ctx.strokeStyle = "rgba(255,255,255,0.28)"; ctx.lineWidth = 2; ctx.stroke(); });
  }

  function wrapLines(ctx, text, maxW) {
    const out = [];
    let cur = "";
    for (const word of String(text || "").trim().split(/\s+/).filter(Boolean)) {
      const cand = cur ? `${cur} ${word}` : word;
      if (ctx.measureText(cand).width <= maxW) cur = cand;
      else if (!cur) {
        let sl = "";
        for (const ch of Array.from(word)) { if (ctx.measureText(sl + ch).width > maxW && sl) { out.push(sl); sl = ch; } else sl += ch; }
        cur = sl;
      } else { out.push(cur); cur = word; }
    }
    if (cur) out.push(cur);
    return out;
  }

  function drawMeshBg(ctx, w, h, colors, variant = "glass") {
    const c = [0, 1, 2, 3].map((i) => (colors && colors[i]) || FALLBACK_MESH[i]);
    fillRect(ctx, 0, 0, w, h, "#07070C");
    for (const [px, py, rad, ci, a] of MESH_POOLS[variant] || MESH_POOLS.glass) {
      fillRect(ctx, 0, 0, w, h, addStops(ctx.createRadialGradient(w * px, h * py, 0, w * px, h * py, w * rad), [[0, rgba(c[ci], a)], [0.55, rgba(c[ci], a * 0.32)], [1, "rgba(0,0,0,0)"]]));
    }
    if (variant === "neon") withCtx(ctx, () => {
      ctx.translate(w * 0.5, h * 0.48); ctx.rotate(-0.56);
      fillRect(ctx, -w, -h * 0.22, w * 2, h * 0.44, addStops(ctx.createLinearGradient(0, -h * 0.22, 0, h * 0.22), [[0, "rgba(0,0,0,0)"], [0.5, rgba(c[1], 0.34)], [1, "rgba(0,0,0,0)"]]));
    });
    fillRect(ctx, 0, 0, w, h, addStops(ctx.createRadialGradient(w * 0.5, h * 0.42, w * 0.22, w * 0.5, h * 0.5, h * 0.82), [[0, "rgba(6,6,12,0.06)"], [1, "rgba(5,5,10,0.58)"]]));
  }

  function drawLyrics(ctx, lines, box, opts) {
    const { showTranslit, rtl, align = "left", textColor = "#FFFFFF", subColor = "rgba(255,255,255,0.72)", glow = null } = opts;
    let sz = [66, 56, 48, 42][Math.min(3, Math.max(0, lines.length - 1))];
    for (let attempt = 0; attempt < 6; attempt += 1, sz -= 5) {
      const romSz = Math.round(sz * 0.46), gap = Math.round(sz * 0.58);
      let totalH = 0;
      const blocks = lines.map((it) => {
        ctx.font = `800 ${sz}px ${F_DISP}`;
        const main = wrapLines(ctx, it.text, box.w);
        totalH += main.length * sz * 1.2;
        let rom = [];
        if (showTranslit && it.rom) { ctx.font = `500 ${romSz}px ${F_BODY}`; rom = wrapLines(ctx, it.rom, box.w); totalH += rom.length * romSz * 1.32 + 8; }
        totalH += gap;
        return { main, rom };
      });
      totalH -= gap;
      if (totalH <= box.h || sz <= 28) {
        let y = box.y + Math.max(0, (box.h - totalH) * 0.45);
        const x = align === "center" ? box.x + box.w * 0.5 : rtl ? box.x + box.w : box.x;
        return withCtx(ctx, () => {
          ctx.textAlign = align === "center" ? "center" : rtl ? "right" : "left"; ctx.textBaseline = "top";
          if (rtl) ctx.direction = "rtl";
          for (const blk of blocks) {
            ctx.font = `800 ${sz}px ${F_DISP}`; ctx.fillStyle = textColor;
            if (glow) { ctx.shadowColor = glow; ctx.shadowBlur = 24; }
            for (const row of blk.main) { ctx.fillText(row, x, y); y += sz * 1.2; }
            ctx.shadowBlur = 0;
            if (blk.rom.length) { y += 6; ctx.font = `500 ${romSz}px ${F_BODY}`; ctx.fillStyle = subColor; for (const row of blk.rom) { ctx.fillText(row, x, y); y += romSz * 1.32; } }
            y += gap;
          }
        });
      }
    }
  }

  /* ---- 4 Poster Styles ---- */
  const STYLES = {
    glass(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, pad = 76, cy = tall ? 176 : 96, ch = h - cy * 2, cw = w - pad * 2;
      drawMeshBg(ctx, w, h, mesh, "glass");
      withCtx(ctx, () => {
        rr(ctx, pad, cy, cw, ch, 52);
        ctx.fillStyle = addStops(ctx.createLinearGradient(pad, cy, pad, cy + ch), [[0, "rgba(255,255,255,0.16)"], [0.42, "rgba(24,24,34,0.44)"], [1, "rgba(14,14,22,0.58)"]]);
        ctx.shadowColor = "rgba(0,0,0,0.45)"; ctx.shadowBlur = 64; ctx.shadowOffsetY = 26; ctx.fill();
      });
      withCtx(ctx, () => {
        rr(ctx, pad + 1, cy + 1, cw - 2, ch - 2, 52);
        ctx.strokeStyle = addStops(ctx.createLinearGradient(pad, cy, pad + cw, cy + ch), [[0, "rgba(255,255,255,0.44)"], [0.45, "rgba(255,255,255,0.14)"], [1, "rgba(255,255,255,0.24)"]]);
        ctx.lineWidth = 2.2; ctx.stroke();
      });
      const ix = pad + 64, iw = cw - 128, art = tall ? 154 : 136, hy = cy + 66, mx = ix + art + 36, divY = hy + art + 48, fy = cy + ch - 64;
      drawCover(ctx, ix, hy, art, 26, o.coverImg, o.palette);
      ctx.font = `800 40px ${F_DISP}`;
      const tLines = wrapLines(ctx, o.title, iw - art - 36).slice(0, 2);
      tLines.forEach((ln, i) => drawText(ctx, ln, mx, hy + 14 + i * 48, `800 40px ${F_DISP}`, "#FFF"));
      drawText(ctx, o.artist, mx, hy + 24 + tLines.length * 48, `500 28px ${F_BODY}`, "rgba(255,255,255,0.72)");
      fillRect(ctx, ix, divY, iw, 1.5, "rgba(255,255,255,0.14)");
      drawLyrics(ctx, o.lines, { x: ix, y: divY + 44, w: iw, h: cy + ch - 112 - (divY + 56) }, { showTranslit: o.showTranslit, rtl: o.rtl, glow: "rgba(255,255,255,0.26)" });
      drawMark(ctx, ix + 20, fy, 40, 0.9);
      drawText(ctx, "Sitara Studio", ix + 52, fy, `700 24px ${F_DISP}`, "rgba(255,255,255,0.76)", "left", "middle");
      drawText(ctx, o.signalTag || "Liquid Glass", ix + iw, fy, `500 22px ${F_BODY}`, "rgba(255,255,255,0.48)", "right", "middle");
    },

    vinyl(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, sz = tall ? 430 : 356, sx = Math.round(w * 0.5 - sz * 0.66), sy = tall ? 210 : 124;
      const dr = sz * 0.47, dcx = sx + sz * 0.92, dcy = sy + sz * 0.5, padX = 96, ly = sy + sz + (tall ? 105 : 74), fy = h - 134;
      drawMeshBg(ctx, w, h, mesh, "vinyl");
      withCtx(ctx, () => { ctx.shadowColor = "rgba(0,0,0,0.65)"; ctx.shadowBlur = 48; ctx.shadowOffsetY = 20; fillCircle(ctx, dcx, dcy, dr, "#0E0E12"); });
      withCtx(ctx, () => {
        ctx.beginPath(); ctx.arc(dcx, dcy, dr, 0, Math.PI * 2); ctx.clip();
        fillRect(ctx, dcx - dr, dcy - dr, dr * 2, dr * 2, addStops(ctx.createConicGradient(0.4, dcx, dcy), [[0, "rgba(255,255,255,0.02)"], [0.14, "rgba(255,255,255,0.16)"], [0.28, "rgba(255,255,255,0.02)"], [0.62, "rgba(255,255,255,0.14)"], [0.76, "rgba(255,255,255,0.02)"], [1, "rgba(255,255,255,0.02)"]]));
        for (let r = dr * 0.42; r < dr * 0.96; r += 6) { ctx.beginPath(); ctx.arc(dcx, dcy, r, 0, Math.PI * 2); ctx.strokeStyle = r % 18 === 0 ? "rgba(255,255,255,0.09)" : "rgba(255,255,255,0.035)"; ctx.lineWidth = 1.2; ctx.stroke(); }
        fillCircle(ctx, dcx, dcy, dr * 0.34, addStops(ctx.createLinearGradient(dcx - dr * 0.34, dcy - dr * 0.34, dcx + dr * 0.34, dcy + dr * 0.34), [[0, mesh[0] || "#FA2D48"], [1, mesh[2] || "#4A122C"]]));
        fillCircle(ctx, dcx, dcy, dr * 0.055, "#0A0A0F");
      });
      drawCover(ctx, sx, sy, sz, 20, o.coverImg, o.palette);
      drawLyrics(ctx, o.lines, { x: padX, y: ly, w: w - padX * 2, h: fy - ly - 42 }, { showTranslit: o.showTranslit, rtl: o.rtl, glow: "rgba(255,255,255,0.18)" });
      fillRect(ctx, padX, fy - 22, w - padX * 2, 1.5, "rgba(255,255,255,0.16)");
      drawText(ctx, o.title, padX, fy, `800 32px ${F_DISP}`, "#FFF");
      drawText(ctx, `${o.artist} · ${o.album || "LP Pressing"}`, padX, fy + 42, `500 24px ${F_BODY}`, "rgba(255,255,255,0.65)");
      drawMark(ctx, w - padX - 24, fy + 32, 46, 0.88);
    },

    editorial(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, m = 64, bandH = tall ? 560 : 420;
      const art = tall ? 290 : 230, ax = m + 38, ay = m + 114, tx = ax + art + 40, fy = h - m - 90;
      fillRect(ctx, 0, 0, w, h, "#0B0B10");
      fillRect(ctx, 0, 0, w, bandH, addStops(ctx.createLinearGradient(0, 0, w, bandH), [[0, mesh[0] || "#FA2D48"], [0.68, mesh[2] || "#4A122C"], [1, "#161224"]]));
      ctx.strokeStyle = "rgba(255,255,255,0.22)"; ctx.lineWidth = 1.5; ctx.strokeRect(m, m, w - m * 2, h - m * 2);
      drawText(ctx, "SITARA EDITION", m + 34, m + 40, `700 22px ${F_DISP}`, "rgba(255,255,255,0.9)", "left", "middle");
      drawText(ctx, o.bpm ? `${o.bpm} BPM · ${o.durationLabel || "STUDIO"}` : "STUDIO EDITION", w - m - 34, m + 40, `600 22px ${F_BODY}`, "rgba(255,255,255,0.72)", "right", "middle");
      fillRect(ctx, m, m + 76, w - m * 2, 1.5, "rgba(255,255,255,0.22)"); fillRect(ctx, m, bandH, w - m * 2, 1.5, "rgba(255,255,255,0.22)");
      drawCover(ctx, ax, ay, art, 16, o.coverImg, o.palette);
      ctx.font = `800 54px ${F_DISP}`;
      const tLines = wrapLines(ctx, o.title, w - m - 38 - tx).slice(0, 3);
      tLines.forEach((ln, i) => drawText(ctx, ln, tx, ay + 12 + i * 62, `800 54px ${F_DISP}`, "#FFF"));
      drawText(ctx, o.artist, tx, ay + 24 + tLines.length * 62, `600 28px ${F_BODY}`, "rgba(255,255,255,0.84)");
      if (o.album) drawText(ctx, o.album, tx, ay + 64 + tLines.length * 62, `500 24px ${F_BODY}`, "rgba(255,255,255,0.62)");
      drawLyrics(ctx, o.lines, { x: m + 46, y: bandH + 64, w: w - (m + 46) * 2, h: fy - bandH - 104 }, { showTranslit: o.showTranslit, rtl: o.rtl, textColor: "#FAFAFC", subColor: "rgba(255,255,255,0.64)" });
      fillRect(ctx, m, fy, w - m * 2, 1.5, "rgba(255,255,255,0.18)");
      drawMark(ctx, m + 48, fy + 46, 38, 0.9);
      drawText(ctx, "Sitara v3.0 APEX", m + 82, fy + 46, `700 22px ${F_DISP}`, "rgba(255,255,255,0.8)", "left", "middle");
      drawText(ctx, "Lyrics Poster Studio", w - m - 34, fy + 46, `500 20px ${F_BODY}`, "rgba(255,255,255,0.52)", "right", "middle");
    },

    neon(ctx, w, h, o) {
      const tall = h > 1500, mesh = o.mesh || o.palette || FALLBACK_MESH, art = tall ? 310 : 244, ay = tall ? 156 : 104, waveY = h - 184, ly = ay + art + (tall ? 176 : 148);
      drawMeshBg(ctx, w, h, mesh, "neon");
      withCtx(ctx, () => {
        ctx.translate(w * 0.5, h * 0.34); ctx.rotate(-0.34);
        [[0.44, 0.14, "rgba(255,255,255,0.22)", 2.5], [0.34, 0.105, rgba(mesh[1] || "#FFD166", 0.36), 1.6]].forEach(([rx, ry, st, lw]) => { ctx.strokeStyle = st; ctx.lineWidth = lw; ctx.beginPath(); ctx.ellipse(0, 0, w * rx, w * ry, 0, 0, Math.PI * 2); ctx.stroke(); });
      });
      withCtx(ctx, () => {
        rr(ctx, 42, 42, w - 84, h - 84, 48);
        ctx.strokeStyle = addStops(ctx.createLinearGradient(0, 0, w, h), [[0, rgba(mesh[0] || "#FA2D48", 0.85)], [0.5, "rgba(255,255,255,0.36)"], [1, rgba(mesh[1] || "#FFD166", 0.85)]]);
        ctx.lineWidth = 3; ctx.stroke();
      });
      drawCover(ctx, Math.round((w - art) * 0.5), ay, art, 36, o.coverImg, o.palette);
      drawText(ctx, o.title, w * 0.5, ay + art + 34, `800 42px ${F_DISP}`, "#FFF", "center", "top", rgba(mesh[0] || "#FA2D48", 0.65));
      drawText(ctx, o.artist, w * 0.5, ay + art + 88, `500 26px ${F_BODY}`, "rgba(255,255,255,0.78)", "center");
      drawLyrics(ctx, o.lines, { x: 96, y: ly, w: w - 192, h: waveY - ly - 42 }, { showTranslit: o.showTranslit, rtl: o.rtl, align: "center", glow: rgba(mesh[1] || "#FFD166", 0.55) });
      const bars = 36, barW = (w - 220 - 10 * (bars - 1)) / bars;
      for (let i = 0; i < bars; i += 1) {
        const bh = 14 + (0.25 + 0.75 * Math.abs(Math.sin(i * 0.48 + 0.9) * Math.cos(i * 0.21))) * 42;
        ctx.fillStyle = i % 3 === 0 ? rgba(mesh[1] || "#FFD166", 0.78) : "rgba(255,255,255,0.42)";
        rr(ctx, 110 + i * (barW + 10), waveY - bh * 0.5, barW, bh, barW * 0.5); ctx.fill();
      }
      drawMark(ctx, w * 0.5 - 88, h - 98, 36, 0.92);
      drawText(ctx, "Sitara Studio", w * 0.5 - 56, h - 98, `700 24px ${F_DISP}`, "rgba(255,255,255,0.85)", "left", "middle");
    },
  };

  function renderLyricsPoster(canvas, opts) {
    if (!canvas) return;
    const [w, h] = DIMS[opts.ratio === "9:16" ? "9:16" : "4:5"], ctx = canvas.getContext("2d");
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    if (!ctx) return;
    const lines = Array.isArray(opts.lines) && opts.lines.length ? opts.lines.slice(0, 4) : [{ text: opts.title || "Sitara Studio", rom: "" }];
    (STYLES[opts.style] || STYLES.glass)(ctx, w, h, { ...opts, lines });
  }

  function downloadCanvasPng(canvas, filename) {
    return new Promise((resolve) => {
      const trigger = (href, revoke) => {
        const a = document.createElement("a"); a.href = href; a.download = filename; document.body.appendChild(a); a.click(); a.remove();
        if (revoke) setTimeout(() => URL.revokeObjectURL(href), 1200);
        resolve(true);
      };
      if (canvas.toBlob) canvas.toBlob((b) => (b ? trigger(URL.createObjectURL(b), true) : resolve(false)), "image/png");
      else trigger(canvas.toDataURL("image/png"), false);
    });
  }

  const exportOffscreen = (renderFn, payload, filename) => { const c = document.createElement("canvas"); renderFn(c, payload); return downloadCanvasPng(c, filename); };
  const exportLyricsPoster = (opts) => exportOffscreen(renderLyricsPoster, opts, `sitara-poster-${String(opts.title || "sitara").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "") || "track"}-${opts.style || "glass"}-${opts.ratio === "9:16" ? "9x16" : "4x5"}.png`);

  /* ---- Zero-Cloud Taste DNA / Replay 9:16 PNG Renderer ---- */
  function renderTasteDnaPoster(canvas, report) {
    if (!canvas || !report) return;
    const w = 1080, h = 1920, pad = 76, ctx = canvas.getContext("2d");
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    if (!ctx) return;
    const aura = report.auraColors || ["#FA2D48", "#FF9F1C", "#641A4E", "#1A1236"], ocx = w * 0.5, ocy = 468, or = 216, cardY = 954, cardW = w - pad * 2, ix = pad + 56, iw = cardW - 112, eqY = cardY + 518;
    drawMeshBg(ctx, w, h, aura, "neon");
    drawMark(ctx, pad + 26, 118, 52, 0.94);
    drawText(ctx, "Sitara Taste DNA", pad + 68, 118, `800 32px ${F_DISP}`, "#FFF", "left", "middle");
    drawText(ctx, "100% On-Device", w - pad, 118, `600 24px ${F_BODY}`, "rgba(255,255,255,0.65)", "right", "middle");
    withCtx(ctx, () => {
      fillCircle(ctx, ocx, ocy, or * 1.45, addStops(ctx.createRadialGradient(ocx, ocy, or * 0.25, ocx, ocy, or * 1.45), [[0, rgba(aura[0], 0.78)], [0.55, rgba(aura[1], 0.34)], [1, "rgba(0,0,0,0)"]]));
      fillCircle(ctx, ocx, ocy, or, addStops(ctx.createRadialGradient(ocx - 54, ocy - 54, 18, ocx, ocy, or), [[0, "#FFF"], [0.28, aura[1]], [0.68, aura[0]], [1, aura[2]]]));
      ctx.strokeStyle = "rgba(255,255,255,0.36)"; ctx.lineWidth = 2.5; ctx.beginPath(); ctx.ellipse(ocx, ocy, or * 1.24, or * 0.36, -0.34, 0, Math.PI * 2); ctx.stroke();
    });
    drawText(ctx, "Sonic Aura Archetype", ocx, 728, `600 26px ${F_BODY}`, "rgba(255,255,255,0.7)", "center");
    drawText(ctx, report.archetype || "Midnight Alchemist", ocx, 772, `800 68px ${F_DISP}`, "#FFF", "center");
    drawText(ctx, `${report.chronotype || "Nocturnal Listener"} · ${report.totalMinutes || 0} min · ${report.totalPlays || 0} plays`, ocx, 862, `500 28px ${F_BODY}`, "rgba(255,255,255,0.8)", "center");
    withCtx(ctx, () => { rr(ctx, pad, cardY, cardW, 770, 44); ctx.fillStyle = "rgba(20,20,30,0.52)"; ctx.fill(); ctx.strokeStyle = "rgba(255,255,255,0.2)"; ctx.lineWidth = 2; ctx.stroke(); });
    drawText(ctx, "Most Played Tracks", ix, cardY + 48, `700 24px ${F_DISP}`, "rgba(255,255,255,0.62)");
    (report.topTracks || []).slice(0, 4).forEach((tr, i) => {
      const ry = cardY + 104 + i * 96;
      ctx.fillStyle = "rgba(255,255,255,0.08)"; rr(ctx, ix, ry, iw, 78, 22); ctx.fill();
      drawText(ctx, String(i + 1), ix + 26, ry + 22, `800 30px ${F_DISP}`, "#FFF");
      drawText(ctx, tr.title.slice(0, 26), ix + 74, ry + 12, `700 28px ${F_DISP}`, "#FFF");
      drawText(ctx, tr.artist.slice(0, 32), ix + 74, ry + 45, `500 21px ${F_BODY}`, "rgba(255,255,255,0.65)");
      drawText(ctx, `${tr.plays} plays`, ix + iw - 26, ry + 26, `700 24px ${F_BODY}`, "rgba(255,255,255,0.85)", "right");
    });
    drawText(ctx, `Sound Signature · ${report.eqBiasLabel || "Balanced Studio"}`, ix, eqY, `700 24px ${F_DISP}`, "rgba(255,255,255,0.62)");
    [["Bass", report.bassPct || 50, aura[0]], ["Mids", report.midPct || 50, aura[1]], ["Air", report.treblePct || 50, "#7EC8FF"]].forEach(([lbl, val, col], i) => {
      const by = eqY + 54 + i * 54, bw = iw - 180;
      drawText(ctx, lbl, ix, by, `600 22px ${F_BODY}`, "rgba(255,255,255,0.82)");
      ctx.fillStyle = "rgba(255,255,255,0.14)"; rr(ctx, ix + 96, by + 6, bw, 16, 8); ctx.fill();
      ctx.fillStyle = col; rr(ctx, ix + 96, by + 6, Math.max(24, bw * (Math.min(100, Math.max(8, val)) / 100)), 16, 8); ctx.fill();
      drawText(ctx, `${Math.round(val)}%`, ix + iw, by, `600 22px ${F_BODY}`, "rgba(255,255,255,0.72)", "right");
    });
    drawText(ctx, "Zero-Cloud Replay · Computed Locally in Sitara Web Studio", ocx, h - 98, `500 22px ${F_BODY}`, "rgba(255,255,255,0.56)", "center", "middle");
  }

  const exportTasteDnaPoster = (report) => exportOffscreen(renderTasteDnaPoster, report, "sitara-taste-dna-replay-9x16.png");
  window.SitaraPoster = { renderLyricsPoster, exportLyricsPoster, renderTasteDnaPoster, exportTasteDnaPoster };
})();
