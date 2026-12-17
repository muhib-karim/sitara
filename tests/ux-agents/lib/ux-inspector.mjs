import fs from "node:fs";
import path from "node:path";

const DEFAULT_ALLOW_TOKENS = new Set([
  "sitara",
  "autoeq",
  "sponsorblock",
  "last.fm",
  "listenbrainz",
  "lrclib",
  "youtube",
  "spotify",
  "chrome",
  "firefox",
  "safari",
  "opus",
  "flac",
  "mp3",
  "ogg",
  "wav",
  "m4a",
  "aac",
  "webm",
  "lrc",
  "ttml",
  "json",
  "png",
  "oled",
  "dsp",
  "eq",
  "dac",
  "ldac",
  "usb",
  "lan",
  "pin",
  "bpm",
  "db",
  "hz",
  "khz",
  "lufs",
  "oklch",
  "simd128",
  "wasm",
  "kbps",
  "kb",
  "mb",
  "gb",
  "wi-fi",
  "wifi",
  "rgb",
  "dj",
  "tv",
  "off",
  "on",
  "pure",
  "live",
  "now",
  "aa",
  "pro",
  "max",
  "studio",
  "orbit",
  "harman",
  "sennheiser",
  "beyerdynamic",
  "audio-technica",
  "apple",
  "sony",
  "moondrop",
  "hifiman",
  "airpods",
  "hd",
  "iem",
  "a-b",
  "a–b",
  "sitara-room",
  "bit",
  "float",
  "audio",
  "connect",
  "simpmusic",
  "betterlyrics",
  "kugou",
  "csv",
  "m3u",
  "pls",
  "xspf",
  "android",
  "auto",
]);

export function createFinding({
  id,
  surface,
  personaId,
  journeyKey = "general",
  title,
  detail,
  category = "product_bug",
  severity = "medium",
  confidence = "high",
  reproSteps = [],
  evidence = [],
}) {
  return {
    id: id || `${surface}-${journeyKey}-${Math.random().toString(36).slice(2, 8)}`,
    surface,
    personaId,
    journeyKey,
    title,
    detail,
    category,
    severity,
    confidence,
    reproSteps,
    evidence,
  };
}

export function normalizeLedger(raw) {
  return {
    schemaVersion: 1,
    surface: raw.surface,
    personaId: raw.personaId,
    personaName: raw.personaName,
    runner: raw.runner || process.platform,
    driver: raw.driver || "unknown",
    llmStatus: raw.llmStatus || { enabled: false, provider: "accessibility-deterministic" },
    startedAt: raw.startedAt || new Date().toISOString(),
    finishedAt: raw.finishedAt || new Date().toISOString(),
    journeys: raw.journeys || [],
    findings: raw.findings || [],
    falsePositives: raw.falsePositives || [],
    artifacts: raw.artifacts || [],
    metrics: raw.metrics || {},
  };
}

export function writeJson(filePath, data) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  fs.writeFileSync(filePath, `${JSON.stringify(data, null, 2)}\n`, "utf8");
}

export function findUntranslatedEnglishChrome(labels, extraAllow = []) {
  const allow = new Set([...DEFAULT_ALLOW_TOKENS, ...extraAllow.map((s) => s.toLowerCase())]);
  const leaks = [];
  for (const raw of labels) {
    const text = String(raw || "").trim();
    if (!text) continue;
    // Skip strings that already carry Bengali script unless substantial English UI words appear alongside.
    const words = text.match(/[A-Za-z][A-Za-z0-9'-]{2,}/g) || [];
    const leakedWords = words.filter((w) => {
      const lw = w.toLowerCase();
      if (allow.has(lw)) return false;
      if (/^[0-9]+(x|s|ms|hz|khz|db|k|gb|mb|p)$/i.test(lw)) return false;
      if (/^(v?\d+\.\d+|x\d+)$/i.test(lw)) return false;
      return true;
    });
    const hasBengali = /[\u0980-\u09FF]/.test(text);
    if (leakedWords.length > 0 && (!hasBengali || leakedWords.length >= 2)) {
      leaks.push({ text: text.slice(0, 120), englishTokens: [...new Set(leakedWords)] });
    }
  }
  return leaks;
}

export async function auditWebPage(page, options = {}) {
  const {
    expectedLang = "en",
    isTouch = false,
    isTv = false,
    checkContrast = true,
    checkI18n = false,
    stepName = "page",
  } = options;

  const raw = await page.evaluate((opts) => {
    const isVisible = (el) => {
      if (!el || el.nodeType !== 1) return false;
      let cur = el;
      while (cur && cur.nodeType === 1) {
        if (cur.hidden) return false;
        const st = getComputedStyle(cur);
        if (st.display === "none" || st.visibility === "hidden" || parseFloat(st.opacity) < 0.05) return false;
        cur = cur.parentElement;
      }
      const r = el.getBoundingClientRect();
      return r.width > 0.5 && r.height > 0.5;
    };

    const labelTextFor = (el) => {
      const aria = el.getAttribute("aria-label");
      if (aria && aria.trim()) return aria.trim();
      const labelledBy = el.getAttribute("aria-labelledby");
      if (labelledBy) {
        const joined = labelledBy
          .split(/\s+/)
          .map((id) => document.getElementById(id)?.innerText?.trim() || "")
          .filter(Boolean)
          .join(" ");
        if (joined) return joined;
      }
      if (el.id) {
        const lbl = document.querySelector(`label[for="${CSS.escape(el.id)}"]`);
        if (lbl && lbl.innerText.trim()) return lbl.innerText.trim();
      }
      const parentLabel = el.closest("label");
      if (parentLabel) {
        const clone = parentLabel.cloneNode(true);
        clone.querySelectorAll("input,select,textarea").forEach((n) => n.remove());
        const t = (clone.textContent || "").trim();
        if (t) return t;
      }
      const txt = (el.innerText || el.textContent || "").replace(/\s+/g, " ").trim();
      if (txt) return txt;
      if (el.getAttribute("title")?.trim()) return el.getAttribute("title").trim();
      if (el.getAttribute("placeholder")?.trim()) return el.getAttribute("placeholder").trim();
      const imgAlt = el.querySelector("img[alt]")?.getAttribute("alt")?.trim();
      if (imgAlt) return imgAlt;
      const svgTitle = el.querySelector("svg title")?.textContent?.trim();
      if (svgTitle) return svgTitle;
      return "";
    };

    const docEl = document.documentElement;
    const vw = docEl.clientWidth || window.innerWidth;
    const vh = docEl.clientHeight || window.innerHeight;
    const overflowDelta = Math.round(docEl.scrollWidth - vw);
    const overflowOffenders = [];
    if (overflowDelta > 2) {
      for (const el of document.querySelectorAll("body *")) {
        if (!isVisible(el)) continue;
        const r = el.getBoundingClientRect();
        if (r.right > vw + 2) {
          overflowOffenders.push({
            tag: el.tagName.toLowerCase(),
            id: el.id || "",
            cls: String(el.className || "").slice(0, 60),
            right: Math.round(r.right),
            vw,
            text: (el.innerText || "").trim().slice(0, 60),
          });
          if (overflowOffenders.length >= 6) break;
        }
      }
    }

    const brokenImages = [];
    for (const img of document.querySelectorAll("img")) {
      if (!isVisible(img)) continue;
      if (img.complete && img.naturalWidth === 0) {
        brokenImages.push({ src: img.getAttribute("src") || "", alt: img.getAttribute("alt") || "" });
      }
    }

    const unlabeledControls = [];
    const seenUnlabeled = new Set();
    const interactiveSel =
      'button, a[href], input:not([type="hidden"]), select, textarea, [role="button"], [role="tab"], [role="switch"], [role="slider"]';
    for (const el of document.querySelectorAll(interactiveSel)) {
      if (!isVisible(el)) continue;
      if (el.getAttribute("aria-hidden") === "true" || el.disabled) continue;
      const name = labelTextFor(el);
      if (!name) {
        const key = `${el.tagName}#${el.id}.${el.className}`;
        if (!seenUnlabeled.has(key)) {
          seenUnlabeled.add(key);
          const r = el.getBoundingClientRect();
          unlabeledControls.push({
            tag: el.tagName.toLowerCase(),
            type: el.getAttribute("type") || "",
            id: el.id || "",
            cls: String(el.className || "").slice(0, 60),
            role: el.getAttribute("role") || el.tagName.toLowerCase(),
            rect: [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)],
            parentHtml: (el.parentElement?.outerHTML || el.outerHTML).slice(0, 160),
          });
        }
      }
    }

    const smallTouchTargets = [];
    if (opts.isTouch) {
      for (const el of document.querySelectorAll('button, a[href], [role="tab"], [role="button"]')) {
        if (!isVisible(el) || el.disabled) continue;
        const r = el.getBoundingClientRect();
        if (r.width > 0 && r.height > 0 && (r.width < 36 || r.height < 36)) {
          smallTouchTargets.push({
            label: labelTextFor(el).slice(0, 50) || el.id || el.className,
            width: Math.round(r.width),
            height: Math.round(r.height),
          });
          if (smallTouchTargets.length >= 10) break;
        }
      }
    }

    const clippedText = [];
    for (const el of document.querySelectorAll("h1,h2,h3,h4,button,a,[role='tab'],.tv-btn-primary,.tv-btn-ghost")) {
      if (!isVisible(el)) continue;
      const st = getComputedStyle(el);
      if ((st.overflowX === "hidden" || st.overflow === "hidden") && el.scrollWidth > el.clientWidth + 10) {
        if (st.textOverflow !== "ellipsis") {
          clippedText.push({
            text: (el.innerText || "").trim().slice(0, 60),
            scrollW: el.scrollWidth,
            clientW: el.clientWidth,
          });
          if (clippedText.length >= 6) break;
        }
      }
    }

    const parseRgba = (str) => {
      const m = /rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\s*\)/i.exec(str || "");
      if (!m) return null;
      return [Number(m[1]), Number(m[2]), Number(m[3]), m[4] === undefined ? 1 : Number(m[4])];
    };
    const compositeOver = (fg, bg) => {
      const a = fg[3] + bg[3] * (1 - fg[3]);
      if (a <= 0) return [0, 0, 0, 0];
      return [
        (fg[0] * fg[3] + bg[0] * bg[3] * (1 - fg[3])) / a,
        (fg[1] * fg[3] + bg[1] * bg[3] * (1 - fg[3])) / a,
        (fg[2] * fg[3] + bg[2] * bg[3] * (1 - fg[3])) / a,
        a,
      ];
    };
    const relLum = ([r, g, b]) => {
      const f = (c) => {
        const s = c / 255;
        return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
      };
      return 0.2126 * f(r) + 0.7152 * f(g) + 0.0722 * f(b);
    };
    const contrastRatio = (c1, c2) => {
      const l1 = relLum(c1), l2 = relLum(c2);
      return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05);
    };

    const contrastFailures = [];
    if (opts.checkContrast) {
      for (const el of document.querySelectorAll("h1,h2,h3,p,button,a,label,dt,dd,.panel-block__desc,.hero__sub")) {
        if (!isVisible(el)) continue;
        const text = (el.innerText || "").replace(/\s+/g, " ").trim();
        if (text.length < 3) continue;
        if (el.closest(".home-hero-card, .cinema-overlay, .tv-backdrop, .hero__bg")) continue;
        const st = getComputedStyle(el);
        const fg = parseRgba(st.color);
        if (!fg || fg[3] < 0.7) continue;
        const chain = [];
        let cur = el;
        let hasBgImage = false;
        while (cur && cur.nodeType === 1) {
          const cst = getComputedStyle(cur);
          if (cst.backgroundImage && cst.backgroundImage !== "none") {
            hasBgImage = true;
            break;
          }
          const bg = parseRgba(cst.backgroundColor);
          if (bg && bg[3] > 0) chain.push(bg);
          cur = cur.parentElement;
        }
        if (hasBgImage || !chain.length) continue;
        let bg = document.documentElement.dataset.theme === "light" ? [246, 245, 242, 1] : [8, 8, 10, 1];
        for (let i = chain.length - 1; i >= 0; i -= 1) {
          bg = compositeOver(chain[i], bg);
        }
        const fgSolid = compositeOver(fg, bg);
        const ratio = contrastRatio(fgSolid, bg);
        const fontPx = parseFloat(st.fontSize) || 14;
        const weight = Number(st.fontWeight) || 400;
        const isLarge = fontPx >= 24 || (fontPx >= 18.66 && weight >= 700);
        const minReq = isLarge ? 3.0 : 4.5;
        if (ratio < minReq - 0.15) {
          contrastFailures.push({
            text: text.slice(0, 60),
            ratio: Number(ratio.toFixed(2)),
            minReq,
            fg: st.color,
          });
          if (contrastFailures.length >= 6) break;
        }
      }
    }

    const chromeLabels = [];
    if (opts.checkI18n) {
      const i18nNodes = document.querySelectorAll(
        "nav a, nav button, aside button, header h1, main h1, main h2, main h3, .section-bar h3, .panel-block__title, .panel-block__desc, .studio-modal__title, .studio-modal__sub, .library-toolbar button, .appear-toggles button, label > span, button[data-i18n], [data-i18n], .tv-panel-title, .tv-panel-sub, .tv-btn-primary, .tv-btn-ghost, .tv-shelf-head h2"
      );
      for (const el of i18nNodes) {
        if (!isVisible(el)) continue;
        if (el.closest(".playlist-nav, .dna-top-list, .track-list, .queue-list")) continue;
        if (["home-hero-title", "now-title", "tv-hero-title", "tv-stage-title"].includes(el.id)) continue;
        if (el.matches('[data-set-lang="en"]')) continue;
        const txt = (el.innerText || "").replace(/\s+/g, " ").trim();
        if (txt) chromeLabels.push(txt);
      }
    }

    const tvIssues = [];
    if (opts.isTv) {
      const focusNode = document.querySelector(".is-tv-focused") || document.activeElement;
      if (!focusNode || focusNode === document.body) {
        tvIssues.push({ type: "lost_focus", detail: "No visible TV element holds focus." });
      } else {
        const r = focusNode.getBoundingClientRect();
        if (r.left < 24 || r.right > vw - 24 || r.top < 20 || r.bottom > vh - 20) {
          tvIssues.push({
            type: "overscan_violation",
            detail: `Focused control "${(focusNode.innerText || focusNode.id || "").trim()}" touches TV overscan edge (${Math.round(r.left)},${Math.round(r.top)}..${Math.round(r.right)},${Math.round(r.bottom)} in ${vw}x${vh}).`,
          });
        }
      }
      for (const el of document.querySelectorAll("[data-tv-focus]")) {
        if (!isVisible(el) || el.closest(".tv-shelf")) continue;
        const r = el.getBoundingClientRect();
        if (r.bottom > vh - 24) {
          tvIssues.push({
            type: "tv_bottom_overscan",
            detail: `Interactive TV control "${(el.innerText || el.id || "").trim()}" sits below 24px overscan bottom margin (${Math.round(r.bottom)}/${vh}).`,
          });
          break;
        }
      }
    }

    return {
      stepName: opts.stepName,
      viewport: { vw, vh },
      theme: document.documentElement.dataset.theme || "unknown",
      overflowDelta,
      overflowOffenders,
      brokenImages,
      unlabeledControls,
      smallTouchTargets,
      clippedText,
      contrastFailures,
      chromeLabels,
      tvIssues,
    };
  }, { expectedLang, isTouch, isTv, checkContrast, checkI18n, stepName });

  const banglaLeaks = checkI18n && expectedLang === "bn" ? findUntranslatedEnglishChrome(raw.chromeLabels) : [];
  return { ...raw, banglaLeaks };
}
