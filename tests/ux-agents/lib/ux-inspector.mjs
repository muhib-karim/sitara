import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { detectLlmConfig, judgeRunWithLlm } from "./llm-brain.mjs";

const DEFAULT_ALLOW_TOKENS = new Set([
  "sitara", "autoeq", "sponsorblock", "last.fm", "listenbrainz", "lrclib", "youtube", "spotify", "chrome", "firefox", "safari",
  "opus", "flac", "mp3", "ogg", "wav", "m4a", "aac", "webm", "lrc", "ttml", "json", "png", "oled", "dsp", "eq", "dac", "ldac",
  "usb", "lan", "pin", "bpm", "db", "hz", "khz", "lufs", "oklch", "simd128", "wasm", "kbps", "kb", "mb", "gb", "wi-fi", "wifi",
  "rgb", "dj", "tv", "off", "on", "pure", "live", "now", "aa", "pro", "max", "studio", "orbit", "harman", "sennheiser",
  "beyerdynamic", "audio-technica", "apple", "sony", "moondrop", "hifiman", "airpods", "hd", "iem", "a-b", "a–b", "sitara-room",
  "bit", "float", "audio", "connect", "simpmusic", "betterlyrics", "kugou", "csv", "m3u", "pls", "xspf", "android", "auto",
]);

export function parseArgs(argv) {
  const out = {};
  for (let i = 0; i < argv.length; i += 1) {
    if (argv[i].startsWith("--")) out[argv[i].slice(2)] = argv[i + 1] && !argv[i + 1].startsWith("--") ? argv[++i] : "true";
  }
  return out;
}

export function loadPersonaContext(importMetaUrl, usage, argv = process.argv.slice(2)) {
  const dir = path.dirname(fileURLToPath(importMetaUrl)), repoRoot = path.resolve(dir, "../.."), args = parseArgs(argv);
  if (!args.persona) { console.error(usage); process.exit(2); }
  const persona = JSON.parse(fs.readFileSync(path.join(dir, "personas.json"), "utf8")).personas.find((p) => p.id === args.persona);
  if (!persona) { console.error(`Unknown persona: ${args.persona}`); process.exit(2); }
  const outDir = path.resolve(args["out-dir"] || `artifacts/ux-agents/${persona.id}`);
  fs.mkdirSync(outDir, { recursive: true });
  return { dir, repoRoot, args, persona, outDir, startedAt: new Date().toISOString(), llmStatus: detectLlmConfig() };
}

export function createFinding({ id, surface, personaId, journeyKey = "general", title, detail, category = "product_bug", severity = "medium", confidence = "high", reproSteps = [], evidence = [] }) {
  return { id: id || `${surface}-${journeyKey}-${Math.random().toString(36).slice(2, 8)}`, surface, personaId, journeyKey, title, detail, category, severity, confidence, reproSteps, evidence };
}

export function normalizeLedger(raw) {
  return {
    schemaVersion: 1, surface: raw.surface, personaId: raw.personaId, personaName: raw.personaName,
    runner: raw.runner || process.platform, driver: raw.driver || "unknown",
    llmStatus: raw.llmStatus || { enabled: false, provider: "accessibility-deterministic" },
    startedAt: raw.startedAt || new Date().toISOString(), finishedAt: raw.finishedAt || new Date().toISOString(),
    journeys: raw.journeys || [], findings: raw.findings || [], falsePositives: raw.falsePositives || [],
    artifacts: raw.artifacts || [], metrics: raw.metrics || {},
  };
}

export function writeJson(filePath, data) {
  fs.mkdirSync(path.dirname(filePath), { recursive: true });
  fs.writeFileSync(filePath, `${JSON.stringify(data, null, 2)}\n`, "utf8");
}

export async function runJourney({ persona, journeys, findings, key, fn, titlePrefix = "User", includeRepro = false }) {
  const start = Date.now();
  try { journeys.push({ key, status: "passed", durationMs: Date.now() - start, summary: (await fn()) || "Completed" }); }
  catch (err) {
    const msg = err?.message || String(err);
    journeys.push({ key, status: "failed", durationMs: Date.now() - start, summary: msg });
    findings.push(createFinding({
      id: `${persona.id}-${key}-blocked`, surface: persona.surface, personaId: persona.id, journeyKey: key,
      title: `${titlePrefix} journey "${key}" could not complete on ${persona.surface}`, detail: msg,
      category: "agent_confusion", severity: "high", confidence: "high",
      reproSteps: includeRepro ? [`Run persona ${persona.id} (${persona.name}) through journey ${key}`] : [],
    }));
  }
}

export async function finalizeAgentRun({ outDir, persona, runner, driver, startedAt, journeys, findings, falsePositives, artifacts, metrics, llmStatus }) {
  const screenshots = artifacts.filter((a) => a.endsWith(".png")).map((a) => path.join(outDir, a));
  const judge = await judgeRunWithLlm({ surface: persona.surface, persona, journeys, findings, screenshotPaths: screenshots.slice(-4) });
  for (const extra of judge.additionalFindings) {
    findings.push(createFinding({
      surface: persona.surface, personaId: persona.id, journeyKey: extra.journeyKey || "general",
      title: `[LLM Judge] ${extra.title}`, detail: extra.detail,
      category: extra.category || "product_bug", severity: extra.severity || "medium", confidence: extra.confidence || "medium",
    }));
  }
  const ledger = normalizeLedger({
    surface: persona.surface, personaId: persona.id, personaName: persona.name, runner, driver,
    llmStatus: { ...llmStatus, judgeExecuted: judge.executed, judgeNote: judge.reason },
    startedAt, finishedAt: new Date().toISOString(), journeys, findings, falsePositives, artifacts,
    metrics: { ...metrics, screenshotsCaptured: screenshots.length },
  });
  writeJson(path.join(outDir, "ledger.json"), ledger);
  return ledger;
}

export function findUntranslatedEnglishChrome(labels, extraAllow = []) {
  const allow = new Set([...DEFAULT_ALLOW_TOKENS, ...extraAllow.map((s) => s.toLowerCase())]);
  const leaks = [];
  for (const raw of labels) {
    const text = String(raw || "").trim();
    if (!text) continue;
    const words = text.match(/[A-Za-z][A-Za-z0-9'-]{2,}/g) || [];
    const leaked = words.filter((w) => {
      const lw = w.toLowerCase();
      return !allow.has(lw) && !/^[0-9]+(x|s|ms|hz|khz|db|k|gb|mb|p)$/i.test(lw) && !/^(v?\d+\.\d+|x\d+)$/i.test(lw);
    });
    if (leaked.length > 0 && (!/[\u0980-\u09FF]/.test(text) || leaked.length >= 2)) {
      leaks.push({ text: text.slice(0, 120), englishTokens: [...new Set(leaked)] });
    }
  }
  return leaks;
}

export async function auditWebPage(page, options = {}) {
  const { expectedLang = "en", isTouch = false, isTv = false, checkContrast = true, checkI18n = false, stepName = "page" } = options;
  const raw = await page.evaluate((opts) => {
    const isVisible = (el) => {
      if (!el || el.nodeType !== 1) return false;
      for (let c = el; c && c.nodeType === 1; c = c.parentElement) {
        if (c.hidden) return false;
        const st = getComputedStyle(c);
        if (st.display === "none" || st.visibility === "hidden" || parseFloat(st.opacity) < 0.05) return false;
      }
      const r = el.getBoundingClientRect();
      return r.width > 0.5 && r.height > 0.5;
    };
    const labelTextFor = (el) => {
      const aria = el.getAttribute("aria-label")?.trim();
      if (aria) return aria;
      const lb = el.getAttribute("aria-labelledby");
      if (lb) { const j = lb.split(/\s+/).map((id) => document.getElementById(id)?.innerText?.trim() || "").filter(Boolean).join(" "); if (j) return j; }
      if (el.id) { const lbl = document.querySelector(`label[for="${CSS.escape(el.id)}"]`)?.innerText?.trim(); if (lbl) return lbl; }
      const pLbl = el.closest("label");
      if (pLbl) { const cl = pLbl.cloneNode(true); cl.querySelectorAll("input,select,textarea").forEach((n) => n.remove()); const t = (cl.textContent || "").trim(); if (t) return t; }
      const txt = (el.innerText || el.textContent || "").replace(/\s+/g, " ").trim();
      return txt || el.getAttribute("title")?.trim() || el.getAttribute("placeholder")?.trim() ||
        el.querySelector("img[alt]")?.getAttribute("alt")?.trim() || el.querySelector("svg title")?.textContent?.trim() || "";
    };
    const docEl = document.documentElement, vw = docEl.clientWidth || window.innerWidth, vh = docEl.clientHeight || window.innerHeight;
    const overflowDelta = Math.round(docEl.scrollWidth - vw), overflowOffenders = [];
    if (overflowDelta > 2) {
      for (const el of document.querySelectorAll("body *")) {
        if (!isVisible(el)) continue;
        const r = el.getBoundingClientRect();
        if (r.right > vw + 2) {
          overflowOffenders.push({ tag: el.tagName.toLowerCase(), id: el.id || "", cls: String(el.className || "").slice(0, 60), right: Math.round(r.right), vw, text: (el.innerText || "").trim().slice(0, 60) });
          if (overflowOffenders.length >= 6) break;
        }
      }
    }
    const brokenImages = [...document.querySelectorAll("img")].filter((i) => isVisible(i) && i.complete && i.naturalWidth === 0).map((i) => ({ src: i.getAttribute("src") || "", alt: i.getAttribute("alt") || "" }));
    const unlabeledControls = [], seenUn = new Set();
    for (const el of document.querySelectorAll('button, a[href], input:not([type="hidden"]), select, textarea, [role="button"], [role="tab"], [role="switch"], [role="slider"]')) {
      if (!isVisible(el) || el.getAttribute("aria-hidden") === "true" || el.disabled || labelTextFor(el)) continue;
      const key = `${el.tagName}#${el.id}.${el.className}`;
      if (seenUn.has(key)) continue;
      seenUn.add(key);
      const r = el.getBoundingClientRect();
      unlabeledControls.push({ tag: el.tagName.toLowerCase(), type: el.getAttribute("type") || "", id: el.id || "", cls: String(el.className || "").slice(0, 60), role: el.getAttribute("role") || el.tagName.toLowerCase(), rect: [Math.round(r.left), Math.round(r.top), Math.round(r.width), Math.round(r.height)], parentHtml: (el.parentElement?.outerHTML || el.outerHTML).slice(0, 160) });
    }
    const smallTouchTargets = [];
    if (opts.isTouch) {
      for (const el of document.querySelectorAll('button, a[href], [role="tab"], [role="button"]')) {
        if (!isVisible(el) || el.disabled) continue;
        const r = el.getBoundingClientRect();
        if (r.width > 0 && r.height > 0 && (r.width < 36 || r.height < 36)) {
          smallTouchTargets.push({ label: labelTextFor(el).slice(0, 50) || el.id || el.className, width: Math.round(r.width), height: Math.round(r.height) });
          if (smallTouchTargets.length >= 10) break;
        }
      }
    }
    const clippedText = [];
    for (const el of document.querySelectorAll("h1,h2,h3,h4,button,a,[role='tab'],.tv-btn-primary,.tv-btn-ghost")) {
      if (!isVisible(el)) continue;
      const st = getComputedStyle(el);
      if ((st.overflowX === "hidden" || st.overflow === "hidden") && el.scrollWidth > el.clientWidth + 10 && st.textOverflow !== "ellipsis") {
        clippedText.push({ text: (el.innerText || "").trim().slice(0, 60), scrollW: el.scrollWidth, clientW: el.clientWidth });
        if (clippedText.length >= 6) break;
      }
    }
    const parseRgba = (s) => { const m = /rgba?\(\s*(\d+)\s*,\s*(\d+)\s*,\s*(\d+)(?:\s*,\s*([\d.]+))?\s*\)/i.exec(s || ""); return m ? [+m[1], +m[2], +m[3], m[4] === undefined ? 1 : +m[4]] : null; };
    const compOver = (fg, bg) => { const a = fg[3] + bg[3] * (1 - fg[3]); return a <= 0 ? [0, 0, 0, 0] : [0, 1, 2].map((i) => (fg[i] * fg[3] + bg[i] * bg[3] * (1 - fg[3])) / a).concat(a); };
    const relLum = ([r, g, b]) => [r, g, b].reduce((acc, c, idx) => { const s = c / 255; return acc + [0.2126, 0.7152, 0.0722][idx] * (s <= 0.03928 ? s / 12.92 : ((s + 0.055) / 1.055) ** 2.4); }, 0);
    const ratio = (c1, c2) => { const l1 = relLum(c1), l2 = relLum(c2); return (Math.max(l1, l2) + 0.05) / (Math.min(l1, l2) + 0.05); };
    const contrastFailures = [];
    if (opts.checkContrast) {
      for (const el of document.querySelectorAll("h1,h2,h3,p,button,a,label,dt,dd,.panel-block__desc,.hero__sub")) {
        if (!isVisible(el) || el.closest(".home-hero-card, .cinema-overlay, .tv-backdrop, .hero__bg")) continue;
        const text = (el.innerText || "").replace(/\s+/g, " ").trim();
        if (text.length < 3) continue;
        const st = getComputedStyle(el), fg = parseRgba(st.color);
        if (!fg || fg[3] < 0.7) continue;
        const chain = []; let hasBgImg = false;
        for (let cur = el; cur && cur.nodeType === 1; cur = cur.parentElement) {
          const cst = getComputedStyle(cur);
          if (cst.backgroundImage && cst.backgroundImage !== "none") { hasBgImg = true; break; }
          const bg = parseRgba(cst.backgroundColor); if (bg && bg[3] > 0) chain.push(bg);
        }
        if (hasBgImg || !chain.length) continue;
        let bg = document.documentElement.dataset.theme === "light" ? [246, 245, 242, 1] : [8, 8, 10, 1];
        for (let i = chain.length - 1; i >= 0; i -= 1) bg = compOver(chain[i], bg);
        const r = ratio(compOver(fg, bg), bg), px = parseFloat(st.fontSize) || 14, wt = Number(st.fontWeight) || 400;
        const minReq = (px >= 24 || (px >= 18.66 && wt >= 700)) ? 3.0 : 4.5;
        if (r < minReq - 0.15) { contrastFailures.push({ text: text.slice(0, 60), ratio: Number(r.toFixed(2)), minReq, fg: st.color }); if (contrastFailures.length >= 6) break; }
      }
    }
    const chromeLabels = [];
    if (opts.checkI18n) {
      for (const el of document.querySelectorAll("nav a, nav button, aside button, header h1, main h1, main h2, main h3, .section-bar h3, .panel-block__title, .panel-block__desc, .studio-modal__title, .studio-modal__sub, .library-toolbar button, .appear-toggles button, label > span, button[data-i18n], [data-i18n], .tv-panel-title, .tv-panel-sub, .tv-btn-primary, .tv-btn-ghost, .tv-shelf-head h2")) {
        if (!isVisible(el) || el.closest(".playlist-nav, .dna-top-list, .track-list, .queue-list") || ["home-hero-title", "now-title", "tv-hero-title", "tv-stage-title"].includes(el.id) || el.matches('[data-set-lang="en"]')) continue;
        const txt = (el.innerText || "").replace(/\s+/g, " ").trim();
        if (txt) chromeLabels.push(txt);
      }
    }
    const tvIssues = [];
    if (opts.isTv) {
      const fn = document.querySelector(".is-tv-focused") || document.activeElement;
      if (!fn || fn === document.body) tvIssues.push({ type: "lost_focus", detail: "No visible TV element holds focus." });
      else {
        const r = fn.getBoundingClientRect();
        if (r.left < 24 || r.right > vw - 24 || r.top < 20 || r.bottom > vh - 20) tvIssues.push({ type: "overscan_violation", detail: `Focused control "${(fn.innerText || fn.id || "").trim()}" touches TV overscan edge (${Math.round(r.left)},${Math.round(r.top)}..${Math.round(r.right)},${Math.round(r.bottom)} in ${vw}x${vh}).` });
      }
      for (const el of document.querySelectorAll("[data-tv-focus]")) {
        if (!isVisible(el) || el.closest(".tv-shelf")) continue;
        const r = el.getBoundingClientRect();
        if (r.bottom > vh - 24) { tvIssues.push({ type: "tv_bottom_overscan", detail: `Interactive TV control "${(el.innerText || el.id || "").trim()}" sits below 24px overscan bottom margin (${Math.round(r.bottom)}/${vh}).` }); break; }
      }
    }
    return { stepName: opts.stepName, viewport: { vw, vh }, theme: document.documentElement.dataset.theme || "unknown", overflowDelta, overflowOffenders, brokenImages, unlabeledControls, smallTouchTargets, clippedText, contrastFailures, chromeLabels, tvIssues };
  }, { expectedLang, isTouch, isTv, checkContrast, checkI18n, stepName });
  return { ...raw, banglaLeaks: checkI18n && expectedLang === "bn" ? findUntranslatedEnglishChrome(raw.chromeLabels) : [] };
}
