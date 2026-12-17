import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { chromium, firefox, webkit } from "playwright";
import { detectLlmConfig, judgeRunWithLlm } from "./lib/llm-brain.mjs";
import { auditWebPage, createFinding, normalizeLedger, writeJson } from "./lib/ux-inspector.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "../..");
const PERSONAS_PATH = path.join(__dirname, "personas.json");

function parseArgs(argv) {
  const out = {};
  for (let i = 0; i < argv.length; i += 1) {
    if (argv[i].startsWith("--")) {
      const k = argv[i].slice(2);
      out[k] = argv[i + 1] && !argv[i + 1].startsWith("--") ? argv[++i] : "true";
    }
  }
  return out;
}

const args = parseArgs(process.argv.slice(2));
const personaId = args.persona;
const baseUrl = (args["base-url"] || "http://localhost:4173/").replace(/\/+$/, "") + "/";
const outDir = path.resolve(args["out-dir"] || `artifacts/ux-agents/${personaId || "web"}`);

if (!personaId) {
  console.error("Usage: node web-agent.mjs --persona <id> --base-url <url> --out-dir <dir>");
  process.exit(2);
}

const catalog = JSON.parse(fs.readFileSync(PERSONAS_PATH, "utf8"));
const persona = catalog.personas.find((p) => p.id === personaId);
if (!persona) {
  console.error(`Unknown persona: ${personaId}`);
  process.exit(2);
}

fs.mkdirSync(outDir, { recursive: true });
const videoDir = path.join(outDir, "video");
fs.mkdirSync(videoDir, { recursive: true });

const BROWSER_TYPES = { chromium, firefox, webkit };
const browserType = BROWSER_TYPES[persona.browser];
if (!browserType) {
  console.error(`Unsupported browser "${persona.browser}" for persona ${personaId}`);
  process.exit(2);
}

const findings = [];
const falsePositives = [];
const journeys = [];
const replaySteps = [];
const artifacts = [];
const consoleErrors = [];
const pageErrors = [];
const failedRequests = [];
let offlineMode = false;
let stepNum = 0;
let driverMode = `playwright-${persona.browser}`;

async function snap(page, label, auditOpts = null) {
  stepNum += 1;
  const tag = `${String(stepNum).padStart(2, "0")}-${label.replace(/[^a-z0-9_-]+/gi, "-").toLowerCase()}`;
  const pngPath = path.join(outDir, `step-${tag}.png`);
  try {
    await page.screenshot({ path: pngPath, fullPage: false });
    artifacts.push(path.relative(outDir, pngPath));
  } catch (err) {
    consoleErrors.push(`Screenshot failed (${tag}): ${err?.message}`);
  }
  try {
    const ariaText = await page.locator("body").ariaSnapshot();
    const ariaPath = path.join(outDir, `aria-${tag}.txt`);
    fs.writeFileSync(ariaPath, `${ariaText}\n`, "utf8");
    artifacts.push(path.relative(outDir, ariaPath));
  } catch {
    // Some browsers/states during navigation may briefly detach ariaSnapshot.
  }

  let audit = null;
  if (auditOpts) {
    audit = await auditWebPage(page, {
      expectedLang: auditOpts.expectedLang || persona.expectedLang || "en",
      isTouch: Boolean(persona.isTouch),
      isTv: Boolean(persona.isTv),
      checkContrast: auditOpts.checkContrast ?? true,
      checkI18n: auditOpts.checkI18n ?? false,
      stepName: tag,
    });
    ingestAudit(audit, auditOpts.journeyKey || "general", pngPath);
  }
  return { pngPath, audit };
}

function ingestAudit(audit, journeyKey, pngPath) {
  const ev = [path.relative(outDir, pngPath)];
  if (audit.overflowDelta > 2) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-overflow`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `Horizontal layout overflow (+${audit.overflowDelta}px) on ${audit.stepName}`,
        detail: `scrollWidth exceeds viewport ${audit.viewport.vw}px by ${audit.overflowDelta}px. Offenders: ${JSON.stringify(audit.overflowOffenders.slice(0, 3))}`,
        category: "product_bug",
        severity: "high",
        confidence: "high",
        reproSteps: [`Open ${persona.urlPath || "/"} on ${persona.viewport.width}x${persona.viewport.height}`, `Inspect step ${audit.stepName}`],
        evidence: ev,
      })
    );
  }
  if (audit.brokenImages.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-broken-img`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `${audit.brokenImages.length} broken image(s) on ${audit.stepName}`,
        detail: audit.brokenImages.map((i) => `${i.src} (alt="${i.alt}")`).join("; "),
        category: "product_bug",
        severity: "high",
        confidence: "high",
        reproSteps: [`Open ${persona.urlPath || "/"}`, `Check visible <img> elements at ${audit.stepName}`],
        evidence: ev,
      })
    );
  }
  if (audit.unlabeledControls.length > 0) {
    const sample = audit.unlabeledControls
      .slice(0, 5)
      .map((c) => `${c.tag}#${c.id || "?"} (${c.role}) [${c.parentHtml.slice(0, 90)}]`)
      .join(" | ");
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-unlabeled`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `${audit.unlabeledControls.length} interactive control(s) missing accessible name`,
        detail: `Accessibility/screen-reader & agent-navigation blocker at ${audit.stepName}: ${sample}`,
        category: "product_bug",
        severity: "high",
        confidence: "high",
        reproSteps: [`Open ${persona.urlPath || "/"} and navigate to ${audit.stepName}`, "Inspect interactive controls without aria-label, visible text, or <label> text."],
        evidence: ev,
      })
    );
  }
  if (audit.smallTouchTargets.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-touch-targets`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `${audit.smallTouchTargets.length} touch target(s) smaller than 36x36px`,
        detail: `On touch viewport ${audit.viewport.vw}x${audit.viewport.vh} (${audit.stepName}): ${audit.smallTouchTargets.map((t) => `"${t.label}" (${t.width}x${t.height})`).join(", ")}`,
        category: "product_bug",
        severity: "medium",
        confidence: "high",
        reproSteps: [`Open ${persona.urlPath || "/"} on ${persona.viewport.width}x${persona.viewport.height}`, `Measure buttons at ${audit.stepName}`],
        evidence: ev,
      })
    );
  }
  if (audit.clippedText.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-clipped-text`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `${audit.clippedText.length} clipped text label(s) without ellipsis`,
        detail: audit.clippedText.map((c) => `"${c.text}" (${c.scrollW} > ${c.clientW})`).join("; "),
        category: "product_bug",
        severity: "medium",
        confidence: "high",
        evidence: ev,
      })
    );
  }
  if (audit.contrastFailures.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-contrast`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey,
        title: `${audit.contrastFailures.length} WCAG contrast failure(s) (${audit.theme} theme)`,
        detail: audit.contrastFailures.map((c) => `"${c.text}" (${c.ratio}:1 < ${c.minReq}:1)`).join("; "),
        category: "product_bug",
        severity: "high",
        confidence: "high",
        evidence: ev,
      })
    );
  }
  if (audit.banglaLeaks.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-${audit.stepName}-bn-leaks`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: "language_bn_parity",
        title: `${audit.banglaLeaks.length} untranslated English UI chrome label(s) in Bangla mode`,
        detail: `Found on ${audit.stepName}: ${audit.banglaLeaks.slice(0, 12).map((l) => `"${l.text}"`).join(", ")}`,
        category: "product_bug",
        severity: "high",
        confidence: "high",
        reproSteps: ["Open Settings -> Appearance, Material and Language -> Select বাংলা", `Navigate across views (${audit.stepName}) and inspect untranslated chrome.`],
        evidence: ev,
      })
    );
  }
  if (audit.tvIssues.length > 0) {
    for (const ti of audit.tvIssues) {
      findings.push(
        createFinding({
          id: `${persona.id}-${audit.stepName}-${ti.type}`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey,
          title: `TV focus/overscan issue (${ti.type}) at ${audit.stepName}`,
          detail: ti.detail,
          category: "product_bug",
          severity: "high",
          confidence: "high",
          evidence: ev,
        })
      );
    }
  }
}

async function runJourney(key, fn) {
  const start = Date.now();
  try {
    const summary = await fn();
    journeys.push({ key, status: "passed", durationMs: Date.now() - start, summary: summary || "Completed" });
  } catch (err) {
    const msg = err?.message || String(err);
    journeys.push({ key, status: "failed", durationMs: Date.now() - start, summary: msg });
    findings.push(
      createFinding({
        id: `${persona.id}-${key}-blocked`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: key,
        title: `User journey "${key}" could not complete on ${persona.surface}`,
        detail: msg,
        category: "agent_confusion",
        severity: "high",
        confidence: "high",
        reproSteps: [`Run persona ${persona.id} (${persona.name}) through journey ${key}`],
      })
    );
  }
}

function recordReplay(comment, codeLine) {
  replaySteps.push(`  // ${comment}\n  ${codeLine}`);
}

async function runHomeJourneys(page, targetUrl) {
  await runJourney("onboarding_offline", async () => {
    await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 });
    await page.waitForSelector("#hero-title", { state: "visible" });
    const title = await page.locator("#hero-title").innerText();
    if (!title.trim()) throw new Error("Homepage hero title is empty.");
    recordReplay("Land on Sitara homepage", `await page.goto(${JSON.stringify(targetUrl)});`);
    await snap(page, "home-initial", { journeyKey: "onboarding_offline", checkContrast: true });
    const studioLink = page.locator('a.btn-primary[href="studio/"]').first();
    if (await studioLink.isVisible()) {
      await studioLink.click();
      await page.waitForSelector("#home-hero-title", { state: "visible", timeout: 20_000 });
      await page.goBack({ waitUntil: "domcontentloaded", timeout: 20_000 });
      await page.waitForSelector("#hero-title", { state: "visible", timeout: 20_000 });
      await page.goForward({ waitUntil: "domcontentloaded", timeout: 20_000 });
      await page.waitForSelector("#home-hero-title", { state: "visible", timeout: 20_000 });
      await page.goBack({ waitUntil: "domcontentloaded", timeout: 20_000 });
      await page.waitForSelector("#hero-title", { state: "visible", timeout: 20_000 });
    }
    return `Homepage loaded (${title.trim()}) + Back/Forward navigation verified.`;
  });

  if (persona.journeys.includes("playback_transport")) {
    await runJourney("playback_transport", async () => {
      const playBtn = page.getByRole("button", { name: "Play WebAudio showcase" });
      await playBtn.click();
      recordReplay("Start WebAudio showcase playback", `await page.getByRole("button", { name: "Play WebAudio showcase" }).click();`);
      await page.waitForTimeout(350);
      const isPlaying = await playBtn.evaluate((el) => el.classList.contains("is-playing"));
      if (!isPlaying) throw new Error("Play button did not enter .is-playing state.");
      const beforeTitle = await page.locator("#stage-title").innerText();
      await page.getByRole("button", { name: "Next showcase track" }).click();
      await page.waitForTimeout(200);
      const afterTitle = await page.locator("#stage-title").innerText();
      if (afterTitle === beforeTitle) throw new Error(`Next track did not advance from "${beforeTitle}".`);
      await snap(page, "home-playing", { journeyKey: "playback_transport" });
      return `Played "${beforeTitle}" and advanced to "${afterTitle}".`;
    });
  }

  if (persona.journeys.includes("equalizer_pure_direct")) {
    await runJourney("equalizer_pure_direct", async () => {
      await page.getByRole("tab", { name: /Equalizer/i }).click();
      await page.locator("#stage-eq-preset").selectOption("electronic");
      await page.locator("#stage-autoeq").selectOption("harman-2019");
      const readout = await page.locator("#stage-eq-readout").innerText();
      if (!/Electronic/i.test(readout)) throw new Error(`EQ readout did not update: "${readout}"`);
      await page.getByRole("tab", { name: "Signal Path" }).click();
      await page.locator("#hero-pure-toggle").evaluate((el) => el.click());
      const verdict = await page.locator("#hero-signal-verdict").innerText();
      if (!/Pure Direct/i.test(verdict)) throw new Error(`Pure Direct toggle failed: "${verdict}"`);
      await snap(page, "home-signal-pure", { journeyKey: "equalizer_pure_direct" });
      return `EQ (${readout}) & Signal Path Pure Direct (${verdict}) verified.`;
    });
  }

  if (persona.journeys.includes("lyrics_karaoke_rtl")) {
    await runJourney("lyrics_karaoke_rtl", async () => {
      const tabPlaying = page.getByRole("tab", { name: "Listening" });
      if (await tabPlaying.isVisible()) await tabPlaying.click();
      await page.locator('.track-tab[data-track-idx="2"]').click();
      await page.waitForTimeout(250);
      const rtlInfo = await page.evaluate(() => {
        const rows = Array.from(document.querySelectorAll("#stage-lyrics-list .lyric-row"));
        const first = rows[0];
        return { count: rows.length, dir: first ? getComputedStyle(first).direction : "none", text: first?.innerText || "" };
      });
      if (!rtlInfo.count) throw new Error("Urdu RTL lyrics failed to render in workbench.");
      if (rtlInfo.dir !== "rtl") {
        findings.push(
          createFinding({
            id: `${persona.id}-home-rtl-dir`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "lyrics_karaoke_rtl",
            title: "Urdu lyrics row did not apply CSS direction: rtl",
            detail: `Computed direction was "${rtlInfo.dir}" on "${rtlInfo.text.slice(0, 60)}"`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
          })
        );
      }
      if (persona.isTouch) {
        const navToggle = page.getByRole("button", { name: /Open menu/i });
        if (await navToggle.isVisible()) {
          await navToggle.click();
          await page.waitForTimeout(150);
          await snap(page, "home-mobile-menu", { journeyKey: "lyrics_karaoke_rtl" });
          await navToggle.click();
        }
      } else {
        await snap(page, "home-urdu-rtl", { journeyKey: "lyrics_karaoke_rtl" });
      }
      return `Verified ${rtlInfo.count} Urdu lyrics lines (computed dir=${rtlInfo.dir}).`;
    });
  }

  if (persona.journeys.includes("theme_dark_light")) {
    await runJourney("theme_dark_light", async () => {
      const beforeTheme = await page.evaluate(() => document.documentElement.dataset.theme || "dark");
      const targetTheme = beforeTheme === "light" ? "dark" : "light";
      await page.locator("#home-theme-toggle").click();
      await page.waitForTimeout(250);
      const theme = await page.evaluate(() => document.documentElement.dataset.theme);
      if (theme !== targetTheme) throw new Error(`Expected ${targetTheme} theme, got "${theme}".`);
      const shotBtn = page.locator(`#shots-theme button[data-theme-shot="${targetTheme}"]`);
      if (await shotBtn.isVisible()) await shotBtn.click();
      await page.waitForTimeout(300);
      await snap(page, `home-${targetTheme}-theme`, { journeyKey: "theme_dark_light", checkContrast: true });
      return `Switched Homepage & gallery cleanly from ${beforeTheme} to ${targetTheme}.`;
    });
  }
}

async function clickStudioNav(page, view) {
  await page.locator(`[data-view="${view}"]:visible`).first().click();
}

async function runStudioJourneys(page, context, targetUrl) {
  await runJourney("onboarding_offline", async () => {
    await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 });
    await page.waitForSelector("#home-hero-title", { state: "visible" });
    if (persona.expectedLang === "bn") {
      await clickStudioNav(page, "connect");
      await page.locator('[data-set-lang="bn"]').click();
      await page.waitForTimeout(200);
      await clickStudioNav(page, "home");
    }
    await snap(page, "studio-home", { journeyKey: "onboarding_offline", checkI18n: persona.expectedLang === "bn" });
    return `Web Studio loaded cleanly (${await page.locator("#home-hero-title").innerText()}).`;
  });

  if (persona.journeys.includes("playback_transport")) {
    await runJourney("playback_transport", async () => {
      await page.locator("#btn-home-play").click();
      await page.waitForSelector("#view-stage:not([hidden])");
      const firstTitle = await page.locator("#now-title").innerText();
      await page.locator("#stage-mobile-next:visible, #dock-next:visible").first().click();
      await page.waitForTimeout(200);
      const secondTitle = await page.locator("#now-title").innerText();
      if (firstTitle === secondTitle) throw new Error("Next track did not advance in Studio.");
      await snap(page, "studio-stage", { journeyKey: "playback_transport", checkI18n: persona.expectedLang === "bn" });
      return `Now Playing stage works (${firstTitle} -> ${secondTitle}).`;
    });
  }

  if (persona.journeys.includes("local_media_import")) {
    await runJourney("local_media_import", async () => {
      const mp3Path = path.join(REPO_ROOT, "tools/fixtures/local-audio/01 Saffron Morning.mp3");
      if (!fs.existsSync(mp3Path)) throw new Error(`Missing fixture ${mp3Path}`);
      await page.locator("#file-picker").setInputFiles(mp3Path);
      await page.waitForFunction(() => document.getElementById("now-title")?.textContent?.includes("Saffron Morning"), null, { timeout: 10_000 });
      await clickStudioNav(page, "library");
      await page.waitForSelector("#view-library:not([hidden])");
      await page.locator("#library-search").fill("Saffron");
      await page.waitForTimeout(200);
      const badge = await page.locator("#search-bench-badge").innerText();
      await snap(page, "studio-library-local", { journeyKey: "local_media_import" });
      await page.locator("#library-search").fill("zzzznohit999");
      await page.waitForTimeout(200);
      const emptyText = await page.locator("#library-track-list").innerText();
      if (!/No matching tracks yet/i.test(emptyText)) {
        throw new Error(`Empty search state missing expected message: "${emptyText.slice(0, 80)}"`);
      }
      await page.locator("#library-search").fill("");
      await page.waitForTimeout(150);
      const restoredCount = await page.locator("#library-track-list .track-row").count();
      if (restoredCount === 0) throw new Error("Clearing empty search did not restore library tracks.");
      return `Uploaded local MP3 ("Saffron Morning"), searched index (${badge}), and verified empty-search recovery.`;
    });
  }

  if (persona.journeys.includes("equalizer_pure_direct")) {
    await runJourney("equalizer_pure_direct", async () => {
      await clickStudioNav(page, "eq");
      await page.waitForSelector("#view-eq:not([hidden])");
      await page.locator("#eq-preset-select").selectOption("electronic");
      await page.locator("#eq-autoeq").selectOption("harman-2019");
      await page.locator("#eq-pure-toggle").evaluate((el) => {
        el.checked = true;
        el.dispatchEvent(new Event("change", { bubbles: true }));
      });
      await page.waitForSelector("#eq-pure-notice:not([hidden])");
      await snap(page, "studio-eq-pure", { journeyKey: "equalizer_pure_direct", checkI18n: persona.expectedLang === "bn" });
      await page.locator("#btn-eq-exit-pure").click();
      const dockSignal = page.locator("#dock-btn-signal");
      if (await dockSignal.isVisible()) {
        await dockSignal.click();
      } else {
        await clickStudioNav(page, "stage");
        await page.locator("#btn-signal-pill:visible").first().click();
      }
      await page.waitForSelector("#signal-modal:not([hidden])");
      await snap(page, "studio-signal-modal", { journeyKey: "equalizer_pure_direct", checkI18n: persona.expectedLang === "bn" });
      await page.keyboard.press("Escape");
      return "EQ + AutoEQ + Pure Direct + Signal Path modal audited.";
    });
  }

  if (persona.journeys.includes("lyrics_karaoke_rtl")) {
    await runJourney("lyrics_karaoke_rtl", async () => {
      await clickStudioNav(page, "library");
      await page.locator("#library-search").fill("شام");
      await page.waitForTimeout(200);
      const urRow = page.locator("#library-track-list .track-row").first();
      if ((await urRow.count()) === 0) throw new Error("Could not find Urdu track in Studio library.");
      await urRow.click();
      await page.locator("#library-search").fill("");
      await clickStudioNav(page, "stage");
      const drawerBtn = page.locator("#btn-drawer-toggle");
      if ((await drawerBtn.isVisible()) && (await drawerBtn.getAttribute("aria-expanded")) !== "true") {
        await drawerBtn.click();
      }
      await page.locator('[data-drawer-tab="lyrics"]').click();
      await page.waitForTimeout(150);
      const rtlCheck = await page.evaluate(() => {
        const row = document.querySelector("#drawer-lyrics-list .d-lyric, #drawer-lyrics-list .lyric-row");
        return { exists: Boolean(row), dir: row ? getComputedStyle(row).direction : "none" };
      });
      if (!rtlCheck.exists || rtlCheck.dir !== "rtl") {
        findings.push(
          createFinding({
            id: `${persona.id}-studio-rtl`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "lyrics_karaoke_rtl",
            title: "Web Studio Urdu lyrics drawer lacks RTL alignment",
            detail: `exists=${rtlCheck.exists}, computed direction=${rtlCheck.dir}`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
          })
        );
      }
      await page.locator('[data-drawer-tab="sing"]').click();
      await page.locator("#btn-ab-set-a").click();
      await page.locator("#btn-harmonic-sort").click();
      await page.locator("#dock-btn-poster:visible, #side-btn-poster:visible").first().click();
      await page.waitForSelector("#poster-modal:not([hidden])");
      await snap(page, "studio-poster-modal", { journeyKey: "lyrics_karaoke_rtl" });
      await page.keyboard.press("Escape");
      await page.locator("#dock-btn-dna:visible, #side-btn-dna:visible").first().click();
      await page.waitForSelector("#dna-modal:not([hidden])");
      await snap(page, "studio-dna-modal", { journeyKey: "lyrics_karaoke_rtl" });
      await page.keyboard.press("Escape");
      return `Verified Urdu RTL lyrics (dir=${rtlCheck.dir}), Sing & DJ, Poster Studio, and Taste DNA.`;
    });
  }

  if (persona.journeys.includes("keyboard_escape_recovery")) {
    await runJourney("keyboard_escape_recovery", async () => {
      try {
        await page.keyboard.press("Control+k");
        await page.waitForSelector("#cmd-modal:not([hidden])");
        await page.locator("#cmd-input").fill("Pure Direct");
        await page.waitForTimeout(150);
        const pureCount = await page.locator("#cmd-results .cmd-row").count();
        if (pureCount === 0) throw new Error("Command palette returned 0 results for 'Pure Direct'.");

        await page.locator("#cmd-input").fill("Equalizer");
        await page.waitForTimeout(150);
        const eqCount = await page.locator("#cmd-results .cmd-row").count();
        if (eqCount === 0) {
          findings.push(
            createFinding({
              id: `${persona.id}-cmd-missing-equalizer`,
              surface: persona.surface,
              personaId: persona.id,
              journeyKey: "keyboard_escape_recovery",
              title: "Web Studio Command Palette omits Equalizer / Settings view commands",
              detail: "Searching 'Equalizer' in Ctrl+K returned 0 results on Web Studio, whereas Desktop Command Palette includes Equalizer navigation.",
              category: "cross_surface_gap",
              severity: "medium",
              confidence: "high",
              reproSteps: ["Open Web Studio, press Ctrl+K, type 'Equalizer'."],
            })
          );
        }

        await page.keyboard.press("Escape");
        const cmdStillOpen = await page.evaluate(() => !document.getElementById("cmd-modal")?.hidden);
        if (cmdStillOpen) throw new Error("Escape did not close Command Palette.");
        await page.locator("#btn-cinema").click();
        await page.waitForSelector("#cinema-overlay:not([hidden])");
        await snap(page, "studio-cinema", { journeyKey: "keyboard_escape_recovery", checkContrast: false });
        await page.keyboard.press("Escape");
        const cinemaStillOpen = await page.evaluate(() => !document.getElementById("cinema-overlay")?.hidden);
        if (cinemaStillOpen) throw new Error("Escape did not exit Cinema Mode.");
        return `Command palette (${pureCount} hit for 'Pure Direct'), Cinema Mode, and Escape recovery verified.`;
      } finally {
        await page.keyboard.press("Escape").catch(() => {});
        await page.waitForTimeout(100);
      }
    });
  }

  if (persona.journeys.includes("theme_dark_light")) {
    await runJourney("theme_dark_light", async () => {
      await clickStudioNav(page, "connect");
      await page.waitForSelector("#view-connect:not([hidden])");
      const targetTheme = persona.colorScheme === "light" ? "dark" : "light";
      await page.locator(`[data-set-theme="${targetTheme}"]`).click();
      await page.waitForTimeout(250);
      const actual = await page.evaluate(() => document.documentElement.dataset.theme);
      if (actual !== targetTheme) throw new Error(`Expected theme ${targetTheme}, got ${actual}`);
      await snap(page, `studio-theme-${targetTheme}`, { journeyKey: "theme_dark_light", checkContrast: true });
      return `Switched Studio theme cleanly to ${targetTheme}.`;
    });
  }

  if (persona.journeys.includes("language_bn_parity")) {
    await runJourney("language_bn_parity", async () => {
      await clickStudioNav(page, "connect");
      await page.locator('[data-set-lang="bn"]').click();
      await page.waitForTimeout(250);
      await snap(page, "studio-bangla-settings", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
      await clickStudioNav(page, "home");
      await page.waitForTimeout(200);
      await snap(page, "studio-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
      await clickStudioNav(page, "connect");
      await page.locator('[data-set-lang="en"]').click();
      return "Audited Bangla UI completeness across Web Studio Settings & Home.";
    });
  }

  if (persona.journeys.includes("backup_restore")) {
    await runJourney("backup_restore", async () => {
      await clickStudioNav(page, "connect");
      const [download] = await Promise.all([page.waitForEvent("download"), page.locator("#btn-backup-export").click()]);
      const dlPath = await download.path();
      const json = JSON.parse(fs.readFileSync(dlPath, "utf8"));
      if (json.format !== "sitara-backup" || json.schemaVersion !== 2) {
        throw new Error(`Unexpected backup JSON schema: ${json.format} v${json.schemaVersion}`);
      }
      await page.locator("#backup-import-input").setInputFiles({
        name: "broken.json",
        mimeType: "application/json",
        buffer: Buffer.from("{broken-json"),
      });
      await page.waitForTimeout(200);
      const errStatus = await page.locator("#backup-status").innerText();
      if (!/unreadable|unsupported/i.test(errStatus)) {
        throw new Error(`Corrupt backup import did not show error feedback: "${errStatus}"`);
      }
      await page.locator("#backup-import-input").setInputFiles(dlPath);
      await page.waitForTimeout(200);
      const okStatus = await page.locator("#backup-status").innerText();
      if (!/Restored/i.test(okStatus)) {
        throw new Error(`Valid backup restore did not succeed: "${okStatus}"`);
      }
      if (persona.network === "online+offline") {
        await page.waitForTimeout(600);
        const swReady = await page.evaluate(async () => {
          if (!("serviceWorker" in navigator)) return false;
          const reg = await navigator.serviceWorker.getRegistration();
          return Boolean(reg?.active);
        });
        if (swReady) {
          offlineMode = true;
          await context.setOffline(true);
          await page.reload({ waitUntil: "domcontentloaded", timeout: 25_000 });
          await page.waitForSelector("#home-hero-title", { state: "visible" });
          await snap(page, "studio-pwa-offline", { journeyKey: "backup_restore" });
          await context.setOffline(false);
          offlineMode = false;
        }
      }
      return `Backup JSON v2 exported (${json.liked?.length || 0} likes, ${json.playlists?.length || 0} playlists).`;
    });
  }
}

async function tvNavigateToRail(page, targetId) {
  const railOrder = ["tv-rail-home", "tv-rail-stage", "tv-rail-eq", "tv-rail-remote"];
  for (let i = 0; i < 8; i += 1) {
    const info = await page.evaluate(() => ({
      id: document.activeElement?.id || "",
      group: document.activeElement?.dataset?.tvGroup || "",
    }));
    if (info.group === "rail") break;
    await page.keyboard.press("ArrowLeft");
    await page.waitForTimeout(110);
  }
  const startInfo = await page.evaluate(() => ({
    id: document.activeElement?.id || "",
    group: document.activeElement?.dataset?.tvGroup || "",
  }));
  if (startInfo.group !== "rail") {
    throw new Error(`D-Pad Left could not reach TV navigation rail (focused=${startInfo.id || "none"}).`);
  }
  const targetIdx = railOrder.indexOf(targetId);
  for (let step = 0; step < 6; step += 1) {
    const curId = await page.evaluate(() => document.activeElement?.id || "");
    if (curId === targetId) break;
    const curIdx = railOrder.indexOf(curId);
    const key = curIdx !== -1 && targetIdx !== -1 && curIdx > targetIdx ? "ArrowUp" : "ArrowDown";
    await page.keyboard.press(key);
    await page.waitForTimeout(110);
  }
  const finalId = await page.evaluate(() => document.activeElement?.id || "");
  if (finalId !== targetId) {
    throw new Error(`D-Pad rail navigation landed on "${finalId}" instead of "${targetId}".`);
  }
  await page.keyboard.press("Enter");
  await page.waitForTimeout(180);
}

async function runTvJourneys(page, context, targetUrl) {
  await runJourney("onboarding_offline", async () => {
    await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 });
    await page.waitForSelector("#tv-hero-play", { state: "visible" });
    await snap(page, "tv-home", { journeyKey: "onboarding_offline" });
    return `Smart TV 10-foot interface loaded (${await page.locator("#tv-hero-title").innerText()}).`;
  });

  await runJourney("tv_10ft_dpad", async () => {
    const startHero = await page.locator("#tv-hero-title").innerText();
    await page.keyboard.press("ArrowDown");
    await page.waitForTimeout(180);
    await page.keyboard.press("ArrowRight");
    await page.waitForTimeout(250);
    const nextHero = await page.locator("#tv-hero-title").innerText();
    if (nextHero === startHero) {
      throw new Error(`D-Pad Down + Right on album shelf did not move preview from "${startHero}".`);
    }
    await page.keyboard.press("Enter");
    await page.waitForSelector("#tv-view-stage:not([hidden])");
    await snap(page, "tv-stage-dpad", { journeyKey: "tv_10ft_dpad" });
    await page.keyboard.press("Escape");
    await page.waitForSelector("#tv-view-home:not([hidden])");
    return `100% keyboard D-Pad navigation traversed Home -> Shelf ("${nextHero}") -> Stage -> Back to Home.`;
  });

  await runJourney("playback_transport", async () => {
    await page.keyboard.press("ArrowDown");
    await page.waitForTimeout(120);
    await page.keyboard.press("Enter");
    await page.waitForSelector("#tv-view-stage:not([hidden])");
    const playingBefore = await page.locator("#tv-hud-play").evaluate((e) => e.classList.contains("is-playing"));
    await page.keyboard.press("Space");
    await page.waitForTimeout(150);
    const playingAfter = await page.locator("#tv-hud-play").evaluate((e) => e.classList.contains("is-playing"));
    if (playingBefore === playingAfter) throw new Error("Spacebar did not toggle TV playback state.");
    await page.keyboard.press("Space");
    return "Media playback & Space toggle verified on Smart TV stage.";
  });

  if (persona.journeys.includes("equalizer_pure_direct")) {
    await runJourney("equalizer_pure_direct", async () => {
      await tvNavigateToRail(page, "tv-rail-eq");
      const eqVisible = await page.locator("#tv-view-eq").isVisible();
      if (!eqVisible) throw new Error("Could not reach Smart TV Equalizer via left-rail D-Pad navigation.");
      await page.keyboard.press("ArrowRight");
      await page.waitForTimeout(120);
      await page.keyboard.press("Enter");
      const readout = await page.locator("#tv-eq-readout").innerText();
      if (!/Pure Direct/i.test(readout)) throw new Error(`TV Pure Direct toggle failed: "${readout}"`);
      await snap(page, "tv-eq", { journeyKey: "equalizer_pure_direct" });
      return `TV Equalizer & Pure Direct verified (${readout}).`;
    });
  }

  if (persona.journeys.includes("lyrics_karaoke_rtl")) {
    await runJourney("lyrics_karaoke_rtl", async () => {
      // Navigate to Home shelf via D-Pad, select Urdu track, check RTL stage lyrics, then test Phone Remote LAN Jam sync
      await tvNavigateToRail(page, "tv-rail-home");
      await page.keyboard.press("ArrowRight");
      await page.waitForTimeout(120);
      await page.keyboard.press("ArrowDown");
      await page.waitForTimeout(150);
      let foundUrdu = false;
      for (const dirKey of ["ArrowRight", "ArrowLeft"]) {
        for (let step = 0; step < 10; step += 1) {
          const title = await page.locator("#tv-hero-title").innerText();
          if (title.includes("شام")) {
            foundUrdu = true;
            break;
          }
          await page.keyboard.press(dirKey);
          await page.waitForTimeout(120);
        }
        if (foundUrdu) break;
      }
      if (!foundUrdu) throw new Error("Could not navigate TV shelf via D-Pad to Urdu track 'شامِ لاہور'.");
      await page.keyboard.press("Enter");
      await page.waitForSelector("#tv-view-stage:not([hidden])");
      await page.waitForTimeout(180);
      const rtlCheck = await page.evaluate(() => {
        const row = document.querySelector("#tv-lyrics-list .tv-lyric");
        return { exists: Boolean(row), dir: row ? getComputedStyle(row).direction : "none" };
      });
      if (!rtlCheck.exists || rtlCheck.dir !== "rtl") {
        findings.push(
          createFinding({
            id: `${persona.id}-tv-urdu-rtl`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "lyrics_karaoke_rtl",
            title: "Smart TV Web Urdu karaoke lyrics lack RTL alignment",
            detail: `exists=${rtlCheck.exists}, computed direction=${rtlCheck.dir}`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
          })
        );
      }
      await snap(page, "tv-urdu-rtl-stage", { journeyKey: "lyrics_karaoke_rtl" });

      await page.keyboard.press("Escape");
      await page.waitForSelector("#tv-view-home:not([hidden])");
      await tvNavigateToRail(page, "tv-rail-remote");
      await page.waitForSelector("#tv-view-remote:not([hidden])");
      const studioUrl = new URL("../studio/", targetUrl).toString();
      const studioPage = await context.newPage();
      await studioPage.goto(studioUrl, { waitUntil: "domcontentloaded", timeout: 30_000 });
      await studioPage.locator('[data-view="connect"]:visible').first().click();
      await studioPage.locator("#btn-jam-host").click();
      await page.locator("#tv-jam-sync").click();
      await page.waitForTimeout(350);
      const status = await page.locator("#tv-remote-status").innerText();
      await studioPage.close();
      if (!/Synced/i.test(status)) throw new Error(`BroadcastChannel LAN Jam sync failed: "${status}"`);
      await snap(page, "tv-remote-jam", { journeyKey: "lyrics_karaoke_rtl" });
      return `Smart TV Urdu RTL (dir=${rtlCheck.dir}), Phone Remote & live cross-tab LAN Jam verified (${status}).`;
    });
  }

  if (persona.journeys.includes("language_bn_parity")) {
    await runJourney("language_bn_parity", async () => {
      const langToggle = page.locator("#tv-lang-toggle");
      if ((await langToggle.count()) === 0) {
        findings.push(
          createFinding({
            id: `${persona.id}-tv-no-lang-toggle`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "language_bn_parity",
            title: "Smart TV Web has no Bangla (বাংলা) language or theme switcher",
            detail: "Unlike Web Studio, Android Phone, Android TV, and Desktop, site/tv/ ships English-only UI with no language or Light/Dark setting.",
            category: "cross_surface_gap",
            severity: "medium",
            confidence: "high",
            reproSteps: [`Open ${targetUrl} and inspect TV navigation rail and settings.`],
          })
        );
        throw new Error("Smart TV Web does not expose a language switcher (cross-surface gap vs Android TV / Web Studio / Desktop).");
      }
      await langToggle.click();
      await page.waitForTimeout(200);
      const lang = await page.evaluate(() => document.documentElement.lang);
      if (lang !== "bn") throw new Error(`Smart TV language did not switch to bn (got ${lang}).`);
      await snap(page, "tv-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });

      await page.locator("#tv-theme-toggle").click();
      await page.waitForTimeout(200);
      const theme = await page.evaluate(() => document.documentElement.dataset.theme);
      if (theme !== "light") throw new Error(`Smart TV theme did not switch to light (got ${theme}).`);
      await snap(page, "tv-light-theme", { journeyKey: "language_bn_parity", expectedLang: "bn", checkContrast: true });

      await page.locator("#tv-theme-toggle").click();
      await page.locator("#tv-lang-toggle").click();
      return "Smart TV Bangla (বাংলা) localization & Archival Light theme parity verified.";
    });
  }
}

async function main() {
  const startedAt = new Date().toISOString();
  const llmStatus = detectLlmConfig();
  const targetUrl = new URL(persona.urlPath || "", baseUrl).toString();
  const launchOpts = { headless: true };
  if (persona.browser === "chromium") {
    launchOpts.args = [
      "--no-sandbox",
      "--use-gl=angle",
      "--use-angle=swiftshader",
      "--enable-webgl",
      "--ignore-gpu-blocklist",
    ];
  }
  const browser = await browserType.launch(launchOpts);
  const context = await browser.newContext({
    viewport: persona.viewport,
    locale: persona.locale,
    colorScheme: persona.colorScheme === "light" ? "light" : "dark",
    reducedMotion: persona.reducedMotion ? "reduce" : "no-preference",
    hasTouch: Boolean(persona.hasTouch),
    acceptDownloads: true,
    recordVideo: { dir: videoDir, size: persona.viewport },
  });

  if (persona.network === "slow-3g") {
    await context.route("**/*", async (route) => {
      await new Promise((r) => setTimeout(r, 120));
      await route.continue();
    });
  }

  const page = await context.newPage();
  if (persona.fontScale && persona.fontScale > 1.01) {
    await page.addInitScript((scale) => {
      const apply = () => {
        if (document.documentElement) {
          document.documentElement.style.fontSize = `${Math.round(scale * 100)}%`;
        }
      };
      if (document.documentElement) apply();
      else document.addEventListener("DOMContentLoaded", apply, { once: true });
    }, persona.fontScale);
  }

  page.on("pageerror", (err) => {
    pageErrors.push(err?.message || String(err));
  });
  page.on("console", (msg) => {
    if (msg.type() === "error") {
      const text = msg.text();
      if (!offlineMode && !/Failed to load resource: net::ERR_INTERNET_DISCONNECTED/i.test(text)) {
        consoleErrors.push(text);
      }
    }
  });
  page.on("response", (res) => {
    if (!offlineMode && res.status() >= 400 && res.url().startsWith(baseUrl)) {
      failedRequests.push(`${res.status()} ${res.url()}`);
    }
  });

  try {
    if (persona.surface === "web-home") await runHomeJourneys(page, targetUrl);
    else if (persona.surface === "web-studio") await runStudioJourneys(page, context, targetUrl);
    else if (persona.surface === "web-tv") await runTvJourneys(page, context, targetUrl);
    else throw new Error(`Unsupported web surface: ${persona.surface}`);
  } finally {
    await page.close().catch(() => {});
    await context.close().catch(() => {});
    await browser.close().catch(() => {});
  }

  if (pageErrors.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-pageerror`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: "onboarding_offline",
        title: `${pageErrors.length} uncaught JavaScript exception(s)`,
        detail: pageErrors.slice(0, 5).join(" | "),
        category: "product_bug",
        severity: "blocker",
        confidence: "high",
      })
    );
  }
  if (failedRequests.length > 0) {
    findings.push(
      createFinding({
        id: `${persona.id}-http-errors`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: "onboarding_offline",
        title: `${failedRequests.length} HTTP >= 400 asset/API failure(s) on first-party origin`,
        detail: failedRequests.slice(0, 6).join(" | "),
        category: "product_bug",
        severity: "high",
        confidence: "high",
      })
    );
  }
  if (consoleErrors.length > 0) {
    const firstPartyErrs = consoleErrors.filter((e) => !/lrclib\.net|fonts\.googleapis/i.test(e));
    if (firstPartyErrs.length > 0) {
      findings.push(
        createFinding({
          id: `${persona.id}-console-errors`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "onboarding_offline",
          title: `${firstPartyErrs.length} console.error(s) during user session`,
          detail: firstPartyErrs.slice(0, 5).join(" | "),
          category: "product_bug",
          severity: "medium",
          confidence: "medium",
        })
      );
    } else {
      falsePositives.push({ reason: "Third-party optional API console error filtered", items: consoleErrors });
    }
  }

  const replayPath = path.join(outDir, `replay-${persona.id}.spec.mjs`);
  fs.writeFileSync(
    replayPath,
    `// Compiled replay trace from autonomous persona ${persona.id} (${persona.name})\nimport { test } from "playwright/test";\n\ntest("${persona.id}", async ({ page }) => {\n${replaySteps.join("\n")}\n});\n`,
    "utf8"
  );
  artifacts.push(path.relative(outDir, replayPath));

  const screenshots = artifacts.filter((a) => a.endsWith(".png")).map((a) => path.join(outDir, a));
  const judge = await judgeRunWithLlm({
    surface: persona.surface,
    persona,
    journeys,
    findings,
    screenshotPaths: screenshots.slice(-4),
  });
  for (const extra of judge.additionalFindings) {
    findings.push(
      createFinding({
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: extra.journeyKey || "general",
        title: `[LLM Judge] ${extra.title}`,
        detail: extra.detail,
        category: extra.category || "product_bug",
        severity: extra.severity || "medium",
        confidence: extra.confidence || "medium",
      })
    );
  }

  const ledger = normalizeLedger({
    surface: persona.surface,
    personaId: persona.id,
    personaName: persona.name,
    runner: `${process.platform}-${process.arch}`,
    driver: driverMode,
    llmStatus: { ...llmStatus, judgeExecuted: judge.executed, judgeNote: judge.reason },
    startedAt,
    finishedAt: new Date().toISOString(),
    journeys,
    findings,
    falsePositives,
    artifacts,
    metrics: {
      browser: persona.browser,
      viewport: `${persona.viewport.width}x${persona.viewport.height}`,
      locale: persona.locale,
      network: persona.network,
      fontScale: persona.fontScale,
      screenshotsCaptured: screenshots.length,
    },
  });

  writeJson(path.join(outDir, "ledger.json"), ledger);
  console.log(
    `[${persona.id}] journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`
  );
}

main().catch((err) => {
  console.error(`Fatal harness error for ${personaId}:`, err);
  process.exit(1);
});
