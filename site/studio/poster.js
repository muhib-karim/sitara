/* Sitara v5.0: 4-Style High-DPI Editorial Lyrics Poster & Taste DNA PNG Studio */
(() => {
  "use strict";

  const F_DISP = '"InterDisplay", "Inter", system-ui, sans-serif';
  const F_BODY = '"Inter", system-ui, sans-serif';
  const DIMS = { "4:5": [1080, 1350], "9:16": [1080, 1920] };
  const S = () => window.SitaraShared;
  const rr = (ctx, x, y, w, h, r) => { ctx.beginPath(); ctx.roundRect ? ctx.roundRect(x, y, w, h, r) : ctx.rect(x, y, w, h); };
  const drawMark = (ctx, cx, cy, size, a = 0.94) => {
    if (S()?.drawSitaraMark) return S().drawSitaraMark(ctx, cx, cy, size, a, 0);
    ctx.save(); ctx.translate(cx, cy); ctx.fillStyle = `rgba(245,184,65,${a})`; ctx.beginPath(); ctx.arc(0, 0, size * 0.25, 0, Math.PI * 2); ctx.fill(); ctx.restore();
  };

  function drawCover(ctx, x, y, s, r, img, pal, coverStyle) {
    ctx.save(); rr(ctx, x, y, s, s, r); ctx.clip();
    if (img?.complete && img.naturalWidth > 0) ctx.drawImage(img, x, y, s, s);
    else if (S()?.drawProceduralCover) S().drawProceduralCover(ctx, x, y, s, pal, 0.14, 0, coverStyle);
    else { ctx.fillStyle = pal?.[0] || "#243B6B"; ctx.fillRect(x, y, s, s); }
    ctx.restore();
  }

  function wrapLines(ctx, text, maxW, maxLines = 4) {
    const words = String(text || "").trim().split(/\s+/).filter(Boolean);
    const out = []; let cur = "";
    for (const w of words) {
      const n = cur ? `${cur} ${w}` : w;
      if (ctx.measureText(n).width <= maxW || !cur) cur = n;
      else { out.push(cur); cur = w; if (out.length >= maxLines - 1) break; }
    }
    if (cur) out.push(cur);
    return out.length ? out.slice(0, maxLines) : [""];
  }

  function drawMeshBg(ctx, w, h, colors, paperTone = false) {
    const [a, b, c, d] = colors?.length >= 4 ? colors : ["#1D2D58", "#7B531B", "#3A1B38", "#0E111D"];
    const bg = ctx.createLinearGradient(0, 0, w * 0.8, h);
    bg.addColorStop(0, paperTone ? "#F4EFE4" : d);
    bg.addColorStop(1, paperTone ? "#E6DECE" : "#07080D");
    ctx.fillStyle = bg; ctx.fillRect(0, 0, w, h);
    const orbs = paperTone
      ? [[0.18, 0.20, 0.72, a, 0.14], [0.85, 0.78, 0.70, b, 0.18]]
      : [[0.20, 0.22, 0.85, a, 0.65], [0.82, 0.24, 0.72, b, 0.50], [0.46, 0.80, 0.82, c, 0.56]];
    for (const [fx, fy, fr, col, al] of orbs) {
      const g = ctx.createRadialGradient(w * fx, h * fy, 0, w * fx, h * fy, w * fr);
      g.addColorStop(0, col); g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.save(); ctx.globalAlpha = al; ctx.fillStyle = g; ctx.fillRect(0, 0, w, h); ctx.restore();
    }
    ctx.save();
    for (let i = 0; i < 650; i += 1) {
      const gx = ((i * 197 + 31) % w), gy = ((i * 419 + 73) % h);
      ctx.fillStyle = paperTone ? "rgba(25,20,12,0.035)" : "rgba(255,255,255,0.032)";
      ctx.fillRect(gx, gy, 2, 2);
    }
    ctx.restore();
  }

  function drawLyricsBlock(ctx, lines, box, opts) {
    const { dark = true, rtl = false, showTranslit = true } = opts;
    const count = lines.length;
    const baseSize = count <= 1 ? 82 : count === 2 ? 70 : count === 3 ? 58 : 50;
    const align = rtl ? "right" : "left", tx = rtl ? box.x + box.w : box.x;
    const blocks = lines.map((l) => {
      ctx.font = `800 ${baseSize}px ${F_DISP}`;
      const wrapped = wrapLines(ctx, l.text, box.w, 3);
      return { wrapped, rom: showTranslit && l.rom ? String(l.rom) : "" };
    });
    const lineH = Math.round(baseSize * 1.18), romH = Math.round(baseSize * 0.48), gap = count <= 2 ? 32 : 24;
    const totalH = blocks.reduce((acc, b, idx) => acc + b.wrapped.length * lineH + (b.rom ? romH + 10 : 0) + (idx ? gap : 0), 0);
    let y = box.y + Math.max(0, (box.h - totalH) * 0.46) + baseSize * 0.85;
    ctx.textAlign = align;
    for (const blk of blocks) {
      ctx.font = `800 ${baseSize}px ${F_DISP}`;
      ctx.fillStyle = dark ? "#F7F8FC" : "#15161B";
      for (const ln of blk.wrapped) {
        if (y > box.y + box.h - 24) break;
        ctx.fillText(ln, tx, y, box.w);
        y += lineH;
      }
      if (blk.rom && y <= box.y + box.h) {
        ctx.font = `500 ${Math.round(baseSize * 0.36)}px ${F_BODY}`;
        ctx.fillStyle = dark ? "rgba(245, 184, 65, 0.88)" : "#8C5205";
        ctx.fillText(blk.rom, tx, y - 4, box.w);
        y += romH;
      }
      y += gap - 8;
    }
    ctx.textAlign = "left";
  }

  function drawColophon(ctx, w, h, o, dark = true) {
    const padX = 84, fy = h - 104;
    ctx.strokeStyle = dark ? "rgba(255,255,255,0.14)" : "rgba(20,22,28,0.14)";
    ctx.lineWidth = 2;
    ctx.beginPath(); ctx.moveTo(padX, fy - 24); ctx.lineTo(w - padX, fy - 24); ctx.stroke();
    ctx.fillStyle = dark ? "#F5F6FA" : "#15161B";
    ctx.font = `700 28px ${F_DISP}`;
    ctx.fillText("Sitara v5.0", padX, fy + 16);
    ctx.fillStyle = dark ? "rgba(245, 246, 250, 0.66)" : "rgba(21, 22, 27, 0.64)";
    ctx.font = `500 21px ${F_BODY}`;
    ctx.fillText(`${o.artist || "Sitara"} · ${o.album || "Studio Edition"}`, padX, fy + 50, w - padX * 2 - 70);
    drawMark(ctx, w - padX - 22, fy + 20, 52, 0.96);
  }

  const STYLES = {
    glass(ctx, w, h, o) {
      drawMeshBg(ctx, w, h, o.mesh, false);
      const px = 56, py = 72, pw = w - 112, ph = h - 144;
      ctx.save(); rr(ctx, px, py, pw, ph, 52);
      ctx.fillStyle = "rgba(18, 22, 34, 0.60)"; ctx.fill();
      ctx.strokeStyle = "rgba(255, 255, 255, 0.24)"; ctx.lineWidth = 2; ctx.stroke();
      const rim = ctx.createLinearGradient(px, py, px, py + 120);
      rim.addColorStop(0, "rgba(255,255,255,0.18)"); rim.addColorStop(1, "rgba(255,255,255,0)");
      ctx.fillStyle = rim; ctx.fill(); ctx.restore();
      const ax = px + 56, ay = py + 58;
      drawCover(ctx, ax, ay, 168, 32, o.coverImg, o.palette, o.coverStyle);
      ctx.fillStyle = "#FFF8DF"; ctx.font = `800 42px ${F_DISP}`;
      ctx.fillText(o.title || "Sitara Studio", ax + 198, ay + 66, pw - 310);
      ctx.fillStyle = "rgba(245, 246, 250, 0.72)"; ctx.font = `600 27px ${F_BODY}`;
      ctx.fillText(`${o.artist || ""}${o.bpm ? ` · ${o.bpm} BPM` : ""}`, ax + 198, ay + 112, pw - 310);
      drawLyricsBlock(ctx, o.lines, { x: ax, y: ay + 216, w: pw - 112, h: h - ay - 410 }, { dark: true, rtl: o.rtl, showTranslit: o.showTranslit });
      drawColophon(ctx, w, h, o, true);
    },
    vinyl(ctx, w, h, o) {
      drawMeshBg(ctx, w, h, o.mesh, false);
      const art = Math.round(h * 0.27), ax = 84, ay = 84;
      ctx.save(); ctx.beginPath(); ctx.arc(ax + art * 0.94, ay + art * 0.5, art * 0.45, 0, Math.PI * 2);
      ctx.fillStyle = "#08090C"; ctx.fill();
      ctx.strokeStyle = "rgba(245,184,65,0.34)"; ctx.lineWidth = 2; ctx.stroke(); ctx.restore();
      drawCover(ctx, ax, ay, art, 28, o.coverImg, o.palette, o.coverStyle);
      const tx = ax + art + 42;
      ctx.fillStyle = "#F5B841"; ctx.font = `700 22px ${F_BODY}`;
      ctx.fillText("33 RPM EDITION", tx, ay + 54);
      ctx.fillStyle = "#FFFFFF"; ctx.font = `800 40px ${F_DISP}`;
      ctx.fillText(o.title || "", tx, ay + 108, w - tx - 72);
      ctx.fillStyle = "rgba(255,255,255,0.72)"; ctx.font = `500 26px ${F_BODY}`;
      ctx.fillText(o.artist || "", tx, ay + 150, w - tx - 72);
      drawLyricsBlock(ctx, o.lines, { x: 84, y: ay + art + 52, w: w - 168, h: h - (ay + art + 220) }, { dark: true, rtl: o.rtl, showTranslit: o.showTranslit });
      drawColophon(ctx, w, h, o, true);
    },
    editorial(ctx, w, h, o) {
      drawMeshBg(ctx, w, h, o.mesh, true);
      drawCover(ctx, 84, 88, 172, 22, o.coverImg, o.palette, o.coverStyle);
      ctx.fillStyle = "#8C5205"; ctx.font = `700 22px ${F_BODY}`;
      ctx.fillText("SITARA ARCHIVE", 286, 146);
      ctx.fillStyle = "#15161B"; ctx.font = `800 44px ${F_DISP}`;
      ctx.fillText(o.title || "", 286, 200, w - 360);
      ctx.fillStyle = "rgba(21,22,27,0.68)"; ctx.font = `500 26px ${F_BODY}`;
      ctx.fillText(o.artist || "", 286, 242, w - 360);
      ctx.strokeStyle = "rgba(21,22,27,0.18)"; ctx.lineWidth = 2;
      ctx.beginPath(); ctx.moveTo(84, 294); ctx.lineTo(w - 84, 294); ctx.stroke();
      drawLyricsBlock(ctx, o.lines, { x: 84, y: 326, w: w - 168, h: h - 490 }, { dark: false, rtl: o.rtl, showTranslit: o.showTranslit });
      drawColophon(ctx, w, h, o, false);
    },
    neon(ctx, w, h, o) {
      drawMeshBg(ctx, w, h, o.mesh, false);
      const art = Math.round(h * 0.25);
      drawCover(ctx, 84, 88, art, 30, o.coverImg, o.palette, o.coverStyle);
      ctx.fillStyle = "#FFFFFF"; ctx.font = `800 44px ${F_DISP}`;
      ctx.fillText(o.title || "", 84 + art + 38, 166, w - art - 196);
      ctx.fillStyle = "rgba(245,184,65,0.9)"; ctx.font = `600 26px ${F_BODY}`;
      ctx.fillText(o.artist || "", 84 + art + 38, 212, w - art - 196);
      ctx.strokeStyle = o.palette?.[1] || "#F5B841"; ctx.lineWidth = 5;
      ctx.beginPath(); ctx.moveTo(84, 88 + art + 36); ctx.lineTo(w - 84, 88 + art + 36); ctx.stroke();
      drawLyricsBlock(ctx, o.lines, { x: 84, y: 88 + art + 64, w: w - 168, h: h - (88 + art + 230) }, { dark: true, rtl: o.rtl, showTranslit: o.showTranslit });
      drawColophon(ctx, w, h, o, true);
    },
  };

  function downloadCanvasPng(canvas, filename) {
    return new Promise((resolve) => canvas.toBlob((blob) => {
      if (!blob) return resolve(false);
      const url = URL.createObjectURL(blob), a = document.createElement("a");
      a.href = url; a.download = filename; document.body.appendChild(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 1200); resolve(true);
    }, "image/png"));
  }

  function renderLyricsPoster(canvas, opts) {
    if (!canvas) return;
    const [w, h] = DIMS[opts.ratio === "9:16" ? "9:16" : "4:5"], ctx = canvas.getContext("2d");
    if (canvas.width !== w || canvas.height !== h) { canvas.width = w; canvas.height = h; }
    if (ctx) (STYLES[opts.style] || STYLES.glass)(ctx, w, h, { ...opts, lines: opts.lines?.length ? opts.lines.slice(0, 4) : [{ text: opts.title || "Sitara Studio", rom: "" }] });
  }
  const exportOffscreen = (fn, p, name) => { const c = document.createElement("canvas"); fn(c, p); return downloadCanvasPng(c, name); };
  const exportLyricsPoster = (o) => exportOffscreen(renderLyricsPoster, o, `sitara-poster-${String(o.title || "track").toLowerCase().replace(/[^a-z0-9]+/g, "-")}-${o.style || "glass"}-${o.ratio === "9:16" ? "9x16" : "4x5"}.png`);

  function renderTasteDnaPoster(canvas, r) {
    if (!canvas) return;
    if (canvas.width !== 1080 || canvas.height !== 1920) { canvas.width = 1080; canvas.height = 1920; }
    const ctx = canvas.getContext("2d"); if (!ctx) return;
    drawMeshBg(ctx, 1080, 1920, r.mesh || ["#1D2D58", "#7B531B", "#3A1B38", "#0E111D"], false);
    drawMark(ctx, 128, 128, 66, 0.96);
    ctx.fillStyle = "#F5B841"; ctx.font = `700 28px ${F_BODY}`; ctx.fillText("TASTE DNA TELEMETRY", 180, 120);
    ctx.fillStyle = "#FFFFFF"; ctx.font = `800 58px ${F_DISP}`; ctx.fillText(r.archetype || "Sonic Explorer", 96, 250, 888);
    ctx.fillStyle = "rgba(255,255,255,0.72)"; ctx.font = `500 28px ${F_BODY}`; ctx.fillText(r.chronotype || "Late-night listener", 96, 304, 888);
    ctx.fillStyle = "#F5B841"; ctx.font = `800 44px ${F_DISP}`;
    ctx.fillText(`${r.plays || 142} plays · ${r.hoursLabel || "9h 42m"} · ${r.eqBias || "Flat"}`, 96, 412, 888);
    let y = 510;
    (r.topTracks || []).slice(0, 5).forEach((tr, i) => {
      ctx.fillStyle = "rgba(255,255,255,0.08)"; rr(ctx, 96, y, 888, 118, 24); ctx.fill();
      drawCover(ctx, 116, y + 15, 88, 16, null, tr.palette, tr.coverStyle ?? i);
      ctx.fillStyle = "#FFFFFF"; ctx.font = `700 30px ${F_DISP}`; ctx.fillText(`${i + 1}. ${tr.title}`, 226, y + 54, 620);
      ctx.fillStyle = "rgba(255,255,255,0.68)"; ctx.font = `500 23px ${F_BODY}`; ctx.fillText(tr.artist || "", 226, y + 92, 620);
      y += 142;
    });
    drawColophon(ctx, 1080, 1920, { artist: "Sitara Web Studio", album: "2026 Replay" }, true);
  }
  const exportTasteDnaPoster = (report) => exportOffscreen(renderTasteDnaPoster, report, "sitara-taste-dna-replay-9x16.png");
  window.SitaraPoster = { renderLyricsPoster, exportLyricsPoster, renderTasteDnaPoster, exportTasteDnaPoster };
})();
