/* Sitara Web Studio v3.0 APEX: 4-Style High-DPI Lyrics Poster & Taste DNA PNG Studio
 * Deterministic Canvas 2D renderer exporting native 1080x1350 (4:5) & 1080x1920 (9:16) PNGs.
 * Styles: Liquid Glass, Vinyl, Editorial Poster, Neon Mesh + Zero-Cloud Taste DNA 9:16 Replay.
 */
(() => {
  "use strict";

  const FONT_DISPLAY = '"Plus Jakarta Sans", "Inter", system-ui, -apple-system, sans-serif';
  const FONT_BODY = '"Inter", system-ui, -apple-system, sans-serif';

  const RATIO_DIMENSIONS = {
    "4:5": { width: 1080, height: 1350 },
    "9:16": { width: 1080, height: 1920 },
  };

  function roundRectPath(ctx, x, y, w, h, r) {
    const rad = Math.min(r, w * 0.5, h * 0.5);
    ctx.beginPath();
    ctx.moveTo(x + rad, y);
    ctx.arcTo(x + w, y, x + w, y + h, rad);
    ctx.arcTo(x + w, y + h, x, y + h, rad);
    ctx.arcTo(x, y + h, x, y, rad);
    ctx.arcTo(x, y, x + w, y, rad);
    ctx.closePath();
  }

  function hexToRgba(hex, alpha) {
    if (window.SitaraShader && window.SitaraShader.parseColorToRgb01) {
      const rgb = window.SitaraShader.parseColorToRgb01(hex);
      return window.SitaraShader.rgb01ToCss(rgb, alpha);
    }
    const clean = String(hex || "#FA2D48").replace("#", "");
    const full = clean.length === 3 ? clean.split("").map((c) => c + c).join("") : clean.padEnd(6, "0");
    const n = parseInt(full.slice(0, 6), 16);
    const r = (n >> 16) & 255;
    const g = (n >> 8) & 255;
    const b = n & 255;
    return `rgba(${r}, ${g}, ${b}, ${alpha})`;
  }

  function drawSitaraMark(ctx, cx, cy, size, alpha = 0.92) {
    ctx.save();
    ctx.translate(cx, cy);
    const sc = size / 108;
    ctx.scale(sc, sc);
    ctx.translate(-54, -54);

    ctx.save();
    ctx.translate(54, 54);
    ctx.rotate((-22 * Math.PI) / 180);
    ctx.strokeStyle = `rgba(255, 255, 255, ${(alpha * 0.48).toFixed(3)})`;
    ctx.lineWidth = 2.4;
    ctx.beginPath();
    ctx.ellipse(0, 0, 42, 13.5, 0, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();

    ctx.fillStyle = `rgba(255, 255, 255, ${alpha.toFixed(3)})`;
    ctx.beginPath();
    ctx.moveTo(54, 22);
    ctx.quadraticCurveTo(55, 38.74, 64.72, 46.76);
    ctx.quadraticCurveTo(51.65, 53.33, 37.67, 57.69);
    ctx.quadraticCurveTo(31.13, 54.54, 22, 54);
    ctx.quadraticCurveTo(52.2, 52.2, 54, 22);
    ctx.fill();

    ctx.fillStyle = `rgba(255, 255, 255, ${(alpha * 0.7).toFixed(3)})`;
    ctx.beginPath();
    ctx.moveTo(70.33, 50.31);
    ctx.quadraticCurveTo(76.87, 53.46, 86, 54);
    ctx.quadraticCurveTo(55.8, 55.8, 54, 86);
    ctx.quadraticCurveTo(53, 69.26, 43.28, 61.24);
    ctx.quadraticCurveTo(57.25, 56.89, 70.33, 50.31);
    ctx.fill();

    ctx.restore();
  }

  function drawProceduralCover(ctx, x, y, size, palette) {
    const [c1, c2, c3] = palette && palette.length >= 3 ? palette : ["#FA2D48", "#FFD166", "#4A122C"];
    ctx.save();
    ctx.translate(x, y);

    const base = ctx.createLinearGradient(0, 0, size, size);
    base.addColorStop(0, c1);
    base.addColorStop(0.58, c3);
    base.addColorStop(1, "#0B0A12");
    ctx.fillStyle = base;
    ctx.fillRect(0, 0, size, size);

    const orbA = ctx.createRadialGradient(size * 0.28, size * 0.25, size * 0.04, size * 0.3, size * 0.28, size * 0.68);
    orbA.addColorStop(0, c2);
    orbA.addColorStop(0.45, c1);
    orbA.addColorStop(1, "rgba(0,0,0,0)");
    ctx.globalAlpha = 0.76;
    ctx.fillStyle = orbA;
    ctx.fillRect(0, 0, size, size);

    const orbB = ctx.createRadialGradient(size * 0.78, size * 0.76, size * 0.02, size * 0.76, size * 0.74, size * 0.56);
    orbB.addColorStop(0, c2);
    orbB.addColorStop(1, "rgba(0,0,0,0)");
    ctx.globalAlpha = 0.36;
    ctx.fillStyle = orbB;
    ctx.fillRect(0, 0, size, size);
    ctx.globalAlpha = 1;

    drawSitaraMark(ctx, size * 0.5, size * 0.5, size * 0.68, 0.94);
    ctx.restore();
  }

  function drawCoverRounded(ctx, x, y, size, radius, coverImg, palette) {
    ctx.save();
    ctx.shadowColor = hexToRgba((palette && palette[0]) || "#FA2D48", 0.42);
    ctx.shadowBlur = size * 0.28;
    ctx.shadowOffsetY = size * 0.08;
    roundRectPath(ctx, x, y, size, size, radius);
    ctx.fillStyle = "#101018";
    ctx.fill();
    ctx.restore();

    ctx.save();
    roundRectPath(ctx, x, y, size, size, radius);
    ctx.clip();
    if (coverImg && coverImg.complete && coverImg.naturalWidth > 0) {
      const iw = coverImg.naturalWidth;
      const ih = coverImg.naturalHeight;
      const scale = Math.max(size / iw, size / ih);
      const dw = iw * scale;
      const dh = ih * scale;
      ctx.drawImage(coverImg, x + (size - dw) * 0.5, y + (size - dh) * 0.5, dw, dh);
    } else {
      drawProceduralCover(ctx, x, y, size, palette);
    }
    ctx.restore();

    /* Crisp specular rim */
    ctx.save();
    roundRectPath(ctx, x + 1, y + 1, size - 2, size - 2, radius);
    ctx.strokeStyle = "rgba(255, 255, 255, 0.28)";
    ctx.lineWidth = 2;
    ctx.stroke();
    ctx.restore();
  }

  function wrapLines(ctx, text, maxWidth) {
    const clean = String(text || "").trim();
    if (!clean) return [];
    const words = clean.split(/\s+/);
    const out = [];
    let current = "";

    for (const word of words) {
      const candidate = current ? `${current} ${word}` : word;
      if (ctx.measureText(candidate).width <= maxWidth) {
        current = candidate;
      } else if (!current) {
        /* Handle CJK or very long tokens without spaces */
        let slice = "";
        for (const ch of Array.from(word)) {
          if (ctx.measureText(slice + ch).width > maxWidth && slice) {
            out.push(slice);
            slice = ch;
          } else {
            slice += ch;
          }
        }
        current = slice;
      } else {
        out.push(current);
        current = word;
      }
    }
    if (current) out.push(current);
    return out;
  }

  function drawMeshBackground(ctx, w, h, colors, variant = "glass") {
    const [c0, c1, c2, c3] = [
      colors[0] || "#E4234A",
      colors[1] || "#F4861E",
      colors[2] || "#641A4E",
      colors[3] || "#1C1030",
    ];

    ctx.fillStyle = variant === "editorial" ? "#0C0B11" : "#07070C";
    ctx.fillRect(0, 0, w, h);

    const drawPool = (px, py, rad, color, alpha) => {
      const g = ctx.createRadialGradient(px, py, 0, px, py, rad);
      g.addColorStop(0, hexToRgba(color, alpha));
      g.addColorStop(0.55, hexToRgba(color, alpha * 0.32));
      g.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = g;
      ctx.fillRect(0, 0, w, h);
    };

    if (variant === "neon") {
      drawPool(w * 0.18, h * 0.18, w * 0.85, c0, 0.72);
      drawPool(w * 0.85, h * 0.34, w * 0.78, c1, 0.62);
      drawPool(w * 0.25, h * 0.84, w * 0.88, c2, 0.68);
      drawPool(w * 0.82, h * 0.86, w * 0.72, c0, 0.44);

      /* Diagonal neon ribbon */
      ctx.save();
      ctx.translate(w * 0.5, h * 0.48);
      ctx.rotate(-0.56);
      const rg = ctx.createLinearGradient(0, -h * 0.22, 0, h * 0.22);
      rg.addColorStop(0, "rgba(0,0,0,0)");
      rg.addColorStop(0.5, hexToRgba(c1, 0.34));
      rg.addColorStop(1, "rgba(0,0,0,0)");
      ctx.fillStyle = rg;
      ctx.fillRect(-w, -h * 0.22, w * 2, h * 0.44);
      ctx.restore();
    } else if (variant === "vinyl") {
      drawPool(w * 0.5, h * 0.28, w * 0.9, c0, 0.52);
      drawPool(w * 0.2, h * 0.76, w * 0.8, c2, 0.55);
      drawPool(w * 0.85, h * 0.82, w * 0.68, c3, 0.62);
    } else {
      drawPool(w * 0.22, h * 0.18, w * 0.85, c0, 0.66);
      drawPool(w * 0.84, h * 0.26, w * 0.76, c1, 0.52);
      drawPool(w * 0.36, h * 0.82, w * 0.86, c2, 0.64);
      drawPool(w * 0.78, h * 0.78, w * 0.7, c3, 0.54);
    }

    /* Soft vignette ensuring bright white typography pops */
    const vig = ctx.createRadialGradient(w * 0.5, h * 0.42, w * 0.22, w * 0.5, h * 0.5, h * 0.82);
    vig.addColorStop(0, "rgba(6,6,12,0.06)");
    vig.addColorStop(1, "rgba(5,5,10,0.58)");
    ctx.fillStyle = vig;
    ctx.fillRect(0, 0, w, h);
  }

  function drawLyricBlock(ctx, lines, box, opts) {
    const { showTranslit, rtl, align = "left", textColor = "#FFFFFF", subColor = "rgba(255,255,255,0.72)", glowColor = null } = opts;
    const count = Math.max(1, lines.length);
    let mainSize = count === 1 ? 66 : count === 2 ? 56 : count === 3 ? 48 : 42;
    let romSize = Math.round(mainSize * 0.46);
    let rendered = [];

    /* Auto-fit font size deterministically inside box.h */
    for (let attempt = 0; attempt < 6; attempt += 1) {
      rendered = [];
      let totalH = 0;
      const lineGap = Math.round(mainSize * 0.58);
      for (const item of lines) {
        ctx.font = `800 ${mainSize}px ${FONT_DISPLAY}`;
        const mainWrapped = wrapLines(ctx, item.text, box.w);
        totalH += mainWrapped.length * (mainSize * 1.2);
        let romWrapped = [];
        if (showTranslit && item.rom) {
          ctx.font = `500 ${romSize}px ${FONT_BODY}`;
          romWrapped = wrapLines(ctx, item.rom, box.w);
          totalH += romWrapped.length * (romSize * 1.32) + 8;
        }
        rendered.push({ mainWrapped, romWrapped });
        totalH += lineGap;
      }
      totalH -= lineGap;
      if (totalH <= box.h || mainSize <= 28) {
        let cursorY = box.y + Math.max(0, (box.h - totalH) * 0.45);
        const drawX = align === "center" ? box.x + box.w * 0.5 : rtl ? box.x + box.w : box.x;

        ctx.save();
        ctx.textAlign = align === "center" ? "center" : rtl ? "right" : "left";
        ctx.textBaseline = "top";
        if (rtl) ctx.direction = "rtl";

        for (const block of rendered) {
          ctx.font = `800 ${mainSize}px ${FONT_DISPLAY}`;
          ctx.fillStyle = textColor;
          if (glowColor) {
            ctx.shadowColor = glowColor;
            ctx.shadowBlur = 24;
          }
          for (const row of block.mainWrapped) {
            ctx.fillText(row, drawX, cursorY);
            cursorY += mainSize * 1.2;
          }
          ctx.shadowBlur = 0;

          if (block.romWrapped.length) {
            cursorY += 6;
            ctx.font = `500 ${romSize}px ${FONT_BODY}`;
            ctx.fillStyle = subColor;
            for (const rRow of block.romWrapped) {
              ctx.fillText(rRow, drawX, cursorY);
              cursorY += romSize * 1.32;
            }
          }
          cursorY += lineGap;
        }
        ctx.restore();
        return;
      }
      mainSize -= 5;
      romSize = Math.round(mainSize * 0.46);
    }
  }

  /* --------------------------------------------------------------------------
   * Style 1: Liquid Glass
   * ------------------------------------------------------------------------ */
  function renderStyleLiquidGlass(ctx, w, h, opts) {
    const isTall = h > 1500;
    const mesh = opts.mesh || opts.palette || ["#E4234A", "#F4861E", "#641A4E", "#1A1030"];
    drawMeshBackground(ctx, w, h, mesh, "glass");

    const pad = 76;
    const cardY = isTall ? 176 : 96;
    const cardH = h - cardY * 2;
    const cardW = w - pad * 2;

    /* Translucent frosted glass slab */
    ctx.save();
    roundRectPath(ctx, pad, cardY, cardW, cardH, 52);
    const glassGrad = ctx.createLinearGradient(pad, cardY, pad, cardY + cardH);
    glassGrad.addColorStop(0, "rgba(255, 255, 255, 0.16)");
    glassGrad.addColorStop(0.42, "rgba(24, 24, 34, 0.44)");
    glassGrad.addColorStop(1, "rgba(14, 14, 22, 0.58)");
    ctx.fillStyle = glassGrad;
    ctx.shadowColor = "rgba(0, 0, 0, 0.45)";
    ctx.shadowBlur = 64;
    ctx.shadowOffsetY = 26;
    ctx.fill();
    ctx.restore();

    /* Specular glass rim */
    ctx.save();
    roundRectPath(ctx, pad + 1, cardY + 1, cardW - 2, cardH - 2, 52);
    const rim = ctx.createLinearGradient(pad, cardY, pad + cardW, cardY + cardH);
    rim.addColorStop(0, "rgba(255, 255, 255, 0.44)");
    rim.addColorStop(0.45, "rgba(255, 255, 255, 0.14)");
    rim.addColorStop(1, "rgba(255, 255, 255, 0.24)");
    ctx.strokeStyle = rim;
    ctx.lineWidth = 2.2;
    ctx.stroke();
    ctx.restore();

    /* Header: Artwork + Track Metadata */
    const innerX = pad + 64;
    const innerW = cardW - 128;
    const artSize = isTall ? 154 : 136;
    const headerY = cardY + 66;
    drawCoverRounded(ctx, innerX, headerY, artSize, 26, opts.coverImg, opts.palette);

    const metaX = innerX + artSize + 36;
    const metaW = innerW - artSize - 36;
    ctx.save();
    ctx.textAlign = "left";
    ctx.textBaseline = "top";
    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 40px ${FONT_DISPLAY}`;
    const titleLines = wrapLines(ctx, opts.title, metaW).slice(0, 2);
    titleLines.forEach((line, idx) => {
      ctx.fillText(line, metaX, headerY + 14 + idx * 48);
    });
    ctx.fillStyle = "rgba(255, 255, 255, 0.72)";
    ctx.font = `500 28px ${FONT_BODY}`;
    ctx.fillText(opts.artist, metaX, headerY + 24 + titleLines.length * 48);
    ctx.restore();

    /* Hairline divider */
    const divY = headerY + artSize + 48;
    ctx.fillStyle = "rgba(255, 255, 255, 0.14)";
    ctx.fillRect(innerX, divY, innerW, 1.5);

    /* Lyrics body */
    const footerH = 112;
    drawLyricBlock(
      ctx,
      opts.lines,
      {
        x: innerX,
        y: divY + 44,
        w: innerW,
        h: cardY + cardH - footerH - (divY + 56),
      },
      {
        showTranslit: opts.showTranslit,
        rtl: opts.rtl,
        glowColor: "rgba(255, 255, 255, 0.26)",
      }
    );

    /* Footer watermark */
    const footY = cardY + cardH - 64;
    drawSitaraMark(ctx, innerX + 20, footY, 40, 0.9);
    ctx.save();
    ctx.fillStyle = "rgba(255, 255, 255, 0.76)";
    ctx.font = `700 24px ${FONT_DISPLAY}`;
    ctx.textAlign = "left";
    ctx.textBaseline = "middle";
    ctx.fillText("Sitara Studio", innerX + 52, footY);
    ctx.textAlign = "right";
    ctx.fillStyle = "rgba(255, 255, 255, 0.48)";
    ctx.font = `500 22px ${FONT_BODY}`;
    ctx.fillText(opts.signalTag || "Liquid Glass", innerX + innerW, footY);
    ctx.restore();
  }

  /* --------------------------------------------------------------------------
   * Style 2: Vinyl
   * ------------------------------------------------------------------------ */
  function renderStyleVinyl(ctx, w, h, opts) {
    const isTall = h > 1500;
    const mesh = opts.mesh || opts.palette || ["#E4234A", "#F4861E", "#641A4E", "#1A1030"];
    drawMeshBackground(ctx, w, h, mesh, "vinyl");

    const sleeveSize = isTall ? 430 : 356;
    const sleeveX = Math.round(w * 0.5 - sleeveSize * 0.66);
    const sleeveY = isTall ? 210 : 124;

    /* 12-inch Vinyl Disc peeking to the right */
    const discR = sleeveSize * 0.47;
    const discCx = sleeveX + sleeveSize * 0.92;
    const discCy = sleeveY + sleeveSize * 0.5;

    ctx.save();
    ctx.shadowColor = "rgba(0, 0, 0, 0.65)";
    ctx.shadowBlur = 48;
    ctx.shadowOffsetY = 20;
    ctx.beginPath();
    ctx.arc(discCx, discCy, discR, 0, Math.PI * 2);
    ctx.fillStyle = "#0E0E12";
    ctx.fill();
    ctx.restore();

    /* Vinyl concentric micro-grooves */
    ctx.save();
    ctx.beginPath();
    ctx.arc(discCx, discCy, discR, 0, Math.PI * 2);
    ctx.clip();

    const sheen = ctx.createConicGradient(0.4, discCx, discCy);
    sheen.addColorStop(0, "rgba(255,255,255,0.02)");
    sheen.addColorStop(0.14, "rgba(255,255,255,0.16)");
    sheen.addColorStop(0.28, "rgba(255,255,255,0.02)");
    sheen.addColorStop(0.62, "rgba(255,255,255,0.14)");
    sheen.addColorStop(0.76, "rgba(255,255,255,0.02)");
    sheen.addColorStop(1, "rgba(255,255,255,0.02)");
    ctx.fillStyle = sheen;
    ctx.fillRect(discCx - discR, discCy - discR, discR * 2, discR * 2);

    for (let r = discR * 0.42; r < discR * 0.96; r += 6) {
      ctx.beginPath();
      ctx.arc(discCx, discCy, r, 0, Math.PI * 2);
      ctx.strokeStyle = r % 18 === 0 ? "rgba(255,255,255,0.09)" : "rgba(255,255,255,0.035)";
      ctx.lineWidth = 1.2;
      ctx.stroke();
    }

    /* Colored center vinyl label */
    const lblGrad = ctx.createLinearGradient(discCx - discR * 0.34, discCy - discR * 0.34, discCx + discR * 0.34, discCy + discR * 0.34);
    lblGrad.addColorStop(0, mesh[0] || "#FA2D48");
    lblGrad.addColorStop(1, mesh[2] || "#4A122C");
    ctx.beginPath();
    ctx.arc(discCx, discCy, discR * 0.34, 0, Math.PI * 2);
    ctx.fillStyle = lblGrad;
    ctx.fill();

    /* Spindle hole */
    ctx.beginPath();
    ctx.arc(discCx, discCy, discR * 0.055, 0, Math.PI * 2);
    ctx.fillStyle = "#0A0A0F";
    ctx.fill();
    ctx.restore();

    /* Sleeve in foreground */
    drawCoverRounded(ctx, sleeveX, sleeveY, sleeveSize, 20, opts.coverImg, opts.palette);

    /* Lyrics section below sleeve */
    const padX = 96;
    const lyricsTop = sleeveY + sleeveSize + (isTall ? 105 : 74);
    const footerY = h - 134;

    drawLyricBlock(
      ctx,
      opts.lines,
      {
        x: padX,
        y: lyricsTop,
        w: w - padX * 2,
        h: footerY - lyricsTop - 42,
      },
      {
        showTranslit: opts.showTranslit,
        rtl: opts.rtl,
        glowColor: "rgba(255,255,255,0.18)",
      }
    );

    /* Vinyl catalog footer */
    ctx.fillStyle = "rgba(255, 255, 255, 0.16)";
    ctx.fillRect(padX, footerY - 22, w - padX * 2, 1.5);

    ctx.save();
    ctx.textBaseline = "top";
    ctx.textAlign = "left";
    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 32px ${FONT_DISPLAY}`;
    ctx.fillText(opts.title, padX, footerY);
    ctx.fillStyle = "rgba(255, 255, 255, 0.65)";
    ctx.font = `500 24px ${FONT_BODY}`;
    ctx.fillText(`${opts.artist} · ${opts.album || "LP Pressing"}`, padX, footerY + 42);

    drawSitaraMark(ctx, w - padX - 24, footerY + 32, 46, 0.88);
    ctx.restore();
  }

  /* --------------------------------------------------------------------------
   * Style 3: Editorial Poster
   * ------------------------------------------------------------------------ */
  function renderStyleEditorial(ctx, w, h, opts) {
    const isTall = h > 1500;
    const mesh = opts.mesh || opts.palette || ["#E4234A", "#F4861E", "#641A4E", "#1A1030"];
    const accent = mesh[0] || "#FA2D48";

    /* Crisp dark museum paper canvas */
    ctx.fillStyle = "#0B0B10";
    ctx.fillRect(0, 0, w, h);

    /* Bold top chromatic color block */
    const bandH = isTall ? 560 : 420;
    const bandGrad = ctx.createLinearGradient(0, 0, w, bandH);
    bandGrad.addColorStop(0, accent);
    bandGrad.addColorStop(0.68, mesh[2] || "#4A122C");
    bandGrad.addColorStop(1, "#161224");
    ctx.fillStyle = bandGrad;
    ctx.fillRect(0, 0, w, bandH);

    /* Architectural margin frame */
    const m = 64;
    ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
    ctx.lineWidth = 1.5;
    ctx.strokeRect(m, m, w - m * 2, h - m * 2);

    /* Top editorial masthead row */
    ctx.save();
    ctx.fillStyle = "rgba(255, 255, 255, 0.9)";
    ctx.font = `700 22px ${FONT_DISPLAY}`;
    ctx.textBaseline = "middle";
    ctx.textAlign = "left";
    ctx.fillText("SITARA EDITION", m + 34, m + 40);
    ctx.textAlign = "right";
    ctx.fillStyle = "rgba(255, 255, 255, 0.72)";
    ctx.font = `600 22px ${FONT_BODY}`;
    ctx.fillText(opts.bpm ? `${opts.bpm} BPM · ${opts.durationLabel || "STUDIO"}` : "STUDIO EDITION", w - m - 34, m + 40);
    ctx.restore();

    ctx.fillStyle = "rgba(255, 255, 255, 0.22)";
    ctx.fillRect(m, m + 76, w - m * 2, 1.5);

    /* Cover inset + monumental title in chromatic header */
    const artSize = isTall ? 290 : 230;
    const artX = m + 38;
    const artY = m + 114;
    drawCoverRounded(ctx, artX, artY, artSize, 16, opts.coverImg, opts.palette);

    const textX = artX + artSize + 40;
    const textW = w - m - 38 - textX;
    ctx.save();
    ctx.textAlign = "left";
    ctx.textBaseline = "top";
    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 54px ${FONT_DISPLAY}`;
    const tLines = wrapLines(ctx, opts.title, textW).slice(0, 3);
    tLines.forEach((ln, idx) => {
      ctx.fillText(ln, textX, artY + 12 + idx * 62);
    });
    ctx.fillStyle = "rgba(255, 255, 255, 0.84)";
    ctx.font = `600 28px ${FONT_BODY}`;
    ctx.fillText(opts.artist, textX, artY + 24 + tLines.length * 62);
    if (opts.album) {
      ctx.fillStyle = "rgba(255, 255, 255, 0.62)";
      ctx.font = `500 24px ${FONT_BODY}`;
      ctx.fillText(opts.album, textX, artY + 64 + tLines.length * 62);
    }
    ctx.restore();

    /* Horizontal rule under chromatic band */
    ctx.fillStyle = "rgba(255, 255, 255, 0.22)";
    ctx.fillRect(m, bandH, w - m * 2, 1.5);

    /* Oversized editorial pull-quote lyrics */
    const lyricsX = m + 46;
    const lyricsY = bandH + 64;
    const footLineY = h - m - 90;

    drawLyricBlock(
      ctx,
      opts.lines,
      {
        x: lyricsX,
        y: lyricsY,
        w: w - (m + 46) * 2,
        h: footLineY - lyricsY - 40,
      },
      {
        showTranslit: opts.showTranslit,
        rtl: opts.rtl,
        textColor: "#FAFAFC",
        subColor: "rgba(255, 255, 255, 0.64)",
      }
    );

    /* Colophon bar */
    ctx.fillStyle = "rgba(255, 255, 255, 0.18)";
    ctx.fillRect(m, footLineY, w - m * 2, 1.5);
    drawSitaraMark(ctx, m + 48, footLineY + 46, 38, 0.9);
    ctx.save();
    ctx.fillStyle = "rgba(255, 255, 255, 0.8)";
    ctx.font = `700 22px ${FONT_DISPLAY}`;
    ctx.textBaseline = "middle";
    ctx.textAlign = "left";
    ctx.fillText("Sitara v3.0 APEX", m + 82, footLineY + 46);
    ctx.textAlign = "right";
    ctx.fillStyle = "rgba(255, 255, 255, 0.52)";
    ctx.font = `500 20px ${FONT_BODY}`;
    ctx.fillText("Lyrics Poster Studio", w - m - 34, footLineY + 46);
    ctx.restore();
  }

  /* --------------------------------------------------------------------------
   * Style 4: Neon Mesh
   * ------------------------------------------------------------------------ */
  function renderStyleNeonMesh(ctx, w, h, opts) {
    const isTall = h > 1500;
    const mesh = opts.mesh || opts.palette || ["#E4234A", "#F4861E", "#641A4E", "#1A1030"];
    drawMeshBackground(ctx, w, h, mesh, "neon");

    /* Luminous orbital ring backdrop */
    ctx.save();
    ctx.translate(w * 0.5, h * 0.34);
    ctx.rotate(-0.34);
    ctx.strokeStyle = "rgba(255, 255, 255, 0.22)";
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    ctx.ellipse(0, 0, w * 0.44, w * 0.14, 0, 0, Math.PI * 2);
    ctx.stroke();
    ctx.strokeStyle = hexToRgba(mesh[1] || "#FFD166", 0.36);
    ctx.lineWidth = 1.6;
    ctx.beginPath();
    ctx.ellipse(0, 0, w * 0.34, w * 0.105, 0, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();

    /* Outer luminous frame */
    ctx.save();
    roundRectPath(ctx, 42, 42, w - 84, h - 84, 48);
    const borderGrad = ctx.createLinearGradient(0, 0, w, h);
    borderGrad.addColorStop(0, hexToRgba(mesh[0] || "#FA2D48", 0.85));
    borderGrad.addColorStop(0.5, "rgba(255, 255, 255, 0.36)");
    borderGrad.addColorStop(1, hexToRgba(mesh[1] || "#FFD166", 0.85));
    ctx.strokeStyle = borderGrad;
    ctx.lineWidth = 3;
    ctx.stroke();
    ctx.restore();

    /* Centered glowing album artwork */
    const artSize = isTall ? 310 : 244;
    const artX = Math.round((w - artSize) * 0.5);
    const artY = isTall ? 156 : 104;
    drawCoverRounded(ctx, artX, artY, artSize, 36, opts.coverImg, opts.palette);

    /* Centered title & artist */
    ctx.save();
    ctx.textAlign = "center";
    ctx.textBaseline = "top";
    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 42px ${FONT_DISPLAY}`;
    ctx.shadowColor = hexToRgba(mesh[0] || "#FA2D48", 0.65);
    ctx.shadowBlur = 24;
    ctx.fillText(opts.title, w * 0.5, artY + artSize + 34);
    ctx.shadowBlur = 0;
    ctx.fillStyle = "rgba(255, 255, 255, 0.78)";
    ctx.font = `500 26px ${FONT_BODY}`;
    ctx.fillText(opts.artist, w * 0.5, artY + artSize + 88);
    ctx.restore();

    /* Centered glowing lyrics */
    const lyricsTop = artY + artSize + (isTall ? 176 : 148);
    const waveY = h - 184;
    drawLyricBlock(
      ctx,
      opts.lines,
      {
        x: 96,
        y: lyricsTop,
        w: w - 192,
        h: waveY - lyricsTop - 42,
      },
      {
        showTranslit: opts.showTranslit,
        rtl: opts.rtl,
        align: "center",
        glowColor: hexToRgba(mesh[1] || "#FFD166", 0.55),
      }
    );

    /* Deterministic harmonic waveform strip */
    const bars = 36;
    const barGap = 10;
    const totalW = w - 220;
    const barW = (totalW - barGap * (bars - 1)) / bars;
    const startX = 110;
    for (let i = 0; i < bars; i += 1) {
      const wave = 0.25 + 0.75 * Math.abs(Math.sin(i * 0.48 + 0.9) * Math.cos(i * 0.21));
      const bh = 14 + wave * 42;
      const bx = startX + i * (barW + barGap);
      ctx.fillStyle = i % 3 === 0 ? hexToRgba(mesh[1] || "#FFD166", 0.78) : "rgba(255, 255, 255, 0.42)";
      roundRectPath(ctx, bx, waveY - bh * 0.5, barW, bh, barW * 0.5);
      ctx.fill();
    }

    drawSitaraMark(ctx, w * 0.5 - 88, h - 98, 36, 0.92);
    ctx.save();
    ctx.fillStyle = "rgba(255, 255, 255, 0.85)";
    ctx.font = `700 24px ${FONT_DISPLAY}`;
    ctx.textAlign = "left";
    ctx.textBaseline = "middle";
    ctx.fillText("Sitara Studio", w * 0.5 - 56, h - 98);
    ctx.restore();
  }

  /* --------------------------------------------------------------------------
   * Public Lyrics Poster Renderer & Exporter
   * ------------------------------------------------------------------------ */
  function renderLyricsPoster(canvas, opts) {
    if (!canvas) return;
    const ratio = opts.ratio === "9:16" ? "9:16" : "4:5";
    const dim = RATIO_DIMENSIONS[ratio];
    if (canvas.width !== dim.width || canvas.height !== dim.height) {
      canvas.width = dim.width;
      canvas.height = dim.height;
    }
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const safeLines = Array.isArray(opts.lines) && opts.lines.length
      ? opts.lines.slice(0, 4)
      : [{ text: opts.title || "Sitara Studio", rom: "" }];

    const payload = { ...opts, lines: safeLines };
    switch (opts.style) {
      case "vinyl":
        renderStyleVinyl(ctx, dim.width, dim.height, payload);
        break;
      case "editorial":
        renderStyleEditorial(ctx, dim.width, dim.height, payload);
        break;
      case "neon":
        renderStyleNeonMesh(ctx, dim.width, dim.height, payload);
        break;
      case "glass":
      default:
        renderStyleLiquidGlass(ctx, dim.width, dim.height, payload);
        break;
    }
  }

  function triggerCanvasPngDownload(canvas, filename) {
    return new Promise((resolve) => {
      if (canvas.toBlob) {
        canvas.toBlob((blob) => {
          if (!blob) {
            resolve(false);
            return;
          }
          const url = URL.createObjectURL(blob);
          const a = document.createElement("a");
          a.href = url;
          a.download = filename;
          document.body.appendChild(a);
          a.click();
          a.remove();
          setTimeout(() => URL.revokeObjectURL(url), 1200);
          resolve(true);
        }, "image/png");
      } else {
        const a = document.createElement("a");
        a.href = canvas.toDataURL("image/png");
        a.download = filename;
        document.body.appendChild(a);
        a.click();
        a.remove();
        resolve(true);
      }
    });
  }

  function exportLyricsPoster(opts) {
    const offscreen = document.createElement("canvas");
    renderLyricsPoster(offscreen, opts);
    const slug = String(opts.title || "sitara")
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, "-")
      .replace(/^-|-$/g, "") || "track";
    const ratioTag = opts.ratio === "9:16" ? "9x16" : "4x5";
    const styleTag = opts.style || "glass";
    return triggerCanvasPngDownload(offscreen, `sitara-poster-${slug}-${styleTag}-${ratioTag}.png`);
  }

  /* --------------------------------------------------------------------------
   * Zero-Cloud Taste DNA / Replay 9:16 PNG Renderer & Exporter
   * ------------------------------------------------------------------------ */
  function renderTasteDnaPoster(canvas, report) {
    if (!canvas || !report) return;
    const w = 1080;
    const h = 1920;
    if (canvas.width !== w || canvas.height !== h) {
      canvas.width = w;
      canvas.height = h;
    }
    const ctx = canvas.getContext("2d");
    if (!ctx) return;

    const aura = report.auraColors || ["#FA2D48", "#FF9F1C", "#641A4E", "#1A1236"];
    drawMeshBackground(ctx, w, h, aura, "neon");

    /* Top Sitara Replay header */
    const pad = 76;
    drawSitaraMark(ctx, pad + 26, 118, 52, 0.94);
    ctx.save();
    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 32px ${FONT_DISPLAY}`;
    ctx.textBaseline = "middle";
    ctx.textAlign = "left";
    ctx.fillText("Sitara Taste DNA", pad + 68, 118);
    ctx.textAlign = "right";
    ctx.fillStyle = "rgba(255, 255, 255, 0.65)";
    ctx.font = `600 24px ${FONT_BODY}`;
    ctx.fillText("100% On-Device", w - pad, 118);
    ctx.restore();

    /* Central Sonic Aura Orb */
    const orbCx = w * 0.5;
    const orbCy = 468;
    const orbR = 216;
    ctx.save();
    const outerGlow = ctx.createRadialGradient(orbCx, orbCy, orbR * 0.25, orbCx, orbCy, orbR * 1.45);
    outerGlow.addColorStop(0, hexToRgba(aura[0], 0.78));
    outerGlow.addColorStop(0.55, hexToRgba(aura[1], 0.34));
    outerGlow.addColorStop(1, "rgba(0,0,0,0)");
    ctx.fillStyle = outerGlow;
    ctx.beginPath();
    ctx.arc(orbCx, orbCy, orbR * 1.45, 0, Math.PI * 2);
    ctx.fill();

    const core = ctx.createRadialGradient(orbCx - 54, orbCy - 54, 18, orbCx, orbCy, orbR);
    core.addColorStop(0, "#FFFFFF");
    core.addColorStop(0.28, aura[1]);
    core.addColorStop(0.68, aura[0]);
    core.addColorStop(1, aura[2]);
    ctx.beginPath();
    ctx.arc(orbCx, orbCy, orbR, 0, Math.PI * 2);
    ctx.fillStyle = core;
    ctx.fill();

    ctx.strokeStyle = "rgba(255, 255, 255, 0.36)";
    ctx.lineWidth = 2.5;
    ctx.beginPath();
    ctx.ellipse(orbCx, orbCy, orbR * 1.24, orbR * 0.36, -0.34, 0, Math.PI * 2);
    ctx.stroke();
    ctx.restore();

    /* Archetype & Chronotype Display */
    ctx.save();
    ctx.textAlign = "center";
    ctx.textBaseline = "top";
    ctx.fillStyle = "rgba(255, 255, 255, 0.7)";
    ctx.font = `600 26px ${FONT_BODY}`;
    ctx.fillText("Sonic Aura Archetype", w * 0.5, 728);

    ctx.fillStyle = "#FFFFFF";
    ctx.font = `800 68px ${FONT_DISPLAY}`;
    ctx.fillText(report.archetype || "Midnight Alchemist", w * 0.5, 772);

    ctx.fillStyle = "rgba(255, 255, 255, 0.8)";
    ctx.font = `500 28px ${FONT_BODY}`;
    ctx.fillText(
      `${report.chronotype || "Nocturnal Listener"} · ${report.totalMinutes || 0} min · ${report.totalPlays || 0} plays`,
      w * 0.5,
      862
    );
    ctx.restore();

    /* Frosted Glass Telemetry Card: Top Tracks + EQ Bias */
    const cardY = 954;
    const cardH = 770;
    const cardW = w - pad * 2;
    ctx.save();
    roundRectPath(ctx, pad, cardY, cardW, cardH, 44);
    ctx.fillStyle = "rgba(20, 20, 30, 0.52)";
    ctx.fill();
    ctx.strokeStyle = "rgba(255, 255, 255, 0.2)";
    ctx.lineWidth = 2;
    ctx.stroke();
    ctx.restore();

    const ix = pad + 56;
    const iw = cardW - 112;
    ctx.save();
    ctx.textAlign = "left";
    ctx.textBaseline = "top";
    ctx.fillStyle = "rgba(255, 255, 255, 0.62)";
    ctx.font = `700 24px ${FONT_DISPLAY}`;
    ctx.fillText("Most Played Tracks", ix, cardY + 48);

    const tracks = (report.topTracks || []).slice(0, 4);
    tracks.forEach((tr, idx) => {
      const ry = cardY + 104 + idx * 96;
      ctx.fillStyle = "rgba(255, 255, 255, 0.08)";
      roundRectPath(ctx, ix, ry, iw, 78, 22);
      ctx.fill();

      ctx.fillStyle = "#FFFFFF";
      ctx.font = `800 30px ${FONT_DISPLAY}`;
      ctx.textAlign = "left";
      ctx.fillText(`${idx + 1}`, ix + 26, ry + 22);

      ctx.font = `700 28px ${FONT_DISPLAY}`;
      ctx.fillText(tr.title.slice(0, 26), ix + 74, ry + 12);

      ctx.fillStyle = "rgba(255, 255, 255, 0.65)";
      ctx.font = `500 21px ${FONT_BODY}`;
      ctx.fillText(tr.artist.slice(0, 32), ix + 74, ry + 45);

      ctx.textAlign = "right";
      ctx.fillStyle = "rgba(255, 255, 255, 0.85)";
      ctx.font = `700 24px ${FONT_BODY}`;
      ctx.fillText(`${tr.plays} plays`, ix + iw - 26, ry + 26);
    });

    /* EQ Signature & Pure Ratio Bars */
    const eqY = cardY + 518;
    ctx.textAlign = "left";
    ctx.fillStyle = "rgba(255, 255, 255, 0.62)";
    ctx.font = `700 24px ${FONT_DISPLAY}`;
    ctx.fillText(`Sound Signature · ${report.eqBiasLabel || "Balanced Studio"}`, ix, eqY);

    const bars = [
      { label: "Bass", val: report.bassPct || 50, col: aura[0] },
      { label: "Mids", val: report.midPct || 50, col: aura[1] },
      { label: "Air", val: report.treblePct || 50, col: "#7EC8FF" },
    ];
    bars.forEach((b, idx) => {
      const by = eqY + 54 + idx * 54;
      ctx.fillStyle = "rgba(255, 255, 255, 0.82)";
      ctx.font = `600 22px ${FONT_BODY}`;
      ctx.textAlign = "left";
      ctx.fillText(b.label, ix, by);

      const barX = ix + 96;
      const barW = iw - 180;
      ctx.fillStyle = "rgba(255, 255, 255, 0.14)";
      roundRectPath(ctx, barX, by + 6, barW, 16, 8);
      ctx.fill();

      ctx.fillStyle = b.col;
      roundRectPath(ctx, barX, by + 6, Math.max(24, barW * (Math.min(100, Math.max(8, b.val)) / 100)), 16, 8);
      ctx.fill();

      ctx.textAlign = "right";
      ctx.fillStyle = "rgba(255, 255, 255, 0.72)";
      ctx.fillText(`${Math.round(b.val)}%`, ix + iw, by);
    });
    ctx.restore();

    /* Footer */
    ctx.save();
    ctx.textAlign = "center";
    ctx.textBaseline = "middle";
    ctx.fillStyle = "rgba(255, 255, 255, 0.56)";
    ctx.font = `500 22px ${FONT_BODY}`;
    ctx.fillText("Zero-Cloud Replay · Computed Locally in Sitara Web Studio", w * 0.5, h - 98);
    ctx.restore();
  }

  function exportTasteDnaPoster(report) {
    const offscreen = document.createElement("canvas");
    renderTasteDnaPoster(offscreen, report);
    return triggerCanvasPngDownload(offscreen, `sitara-taste-dna-replay-9x16.png`);
  }

  window.SitaraPoster = {
    renderLyricsPoster,
    exportLyricsPoster,
    renderTasteDnaPoster,
    exportTasteDnaPoster,
  };
})();
