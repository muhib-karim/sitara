import fs from "node:fs";
import path from "node:path";
import { chromium, firefox, webkit } from "playwright";
import { auditWebPage, createFinding, finalizeAgentRun, loadPersonaContext, runJourney } from "./lib/ux-inspector.mjs";

const { repoRoot, args, persona, outDir, startedAt, llmStatus } = loadPersonaContext(import.meta.url, "Usage: node web-agent.mjs --persona <id> --base-url <url> --out-dir <dir>");
const baseUrl = (args["base-url"] || args.url || "http://localhost:4173/").replace(/\/+$/, "") + "/";
const videoDir = path.join(outDir, "video"); fs.mkdirSync(videoDir, { recursive: true });
const browserType = { chromium, firefox, webkit }[persona.browser];
if (!browserType) { console.error(`Unsupported browser "${persona.browser}" for persona ${persona.id}`); process.exit(2); }

const findings = [], falsePositives = [], journeys = [], replaySteps = [], artifacts = [], consoleErrors = [], pageErrors = [], failedRequests = [];
let offlineMode = false, stepNum = 0;
const step = (key, fn) => runJourney({ persona, journeys, findings, key, fn, titlePrefix: "User", includeRepro: true });
const has = (k) => (persona.journeys || []).includes(k);

async function snap(page, label, auditOpts = null) {
  stepNum += 1;
  const tag = `${String(stepNum).padStart(2, "0")}-${label.replace(/[^a-z0-9_-]+/gi, "-").toLowerCase()}`;
  const pngPath = path.join(outDir, `step-${tag}.png`);
  try { await page.screenshot({ path: pngPath, fullPage: false }); artifacts.push(path.relative(outDir, pngPath)); } catch (e) { consoleErrors.push(`Screenshot failed (${tag}): ${e?.message}`); }
  try { const aria = await page.locator("body").ariaSnapshot(); const ap = path.join(outDir, `aria-${tag}.txt`); fs.writeFileSync(ap, `${aria}\n`, "utf8"); artifacts.push(path.relative(outDir, ap)); } catch {}
  if (!auditOpts) return { pngPath, audit: null };
  const audit = await auditWebPage(page, { expectedLang: auditOpts.expectedLang || persona.expectedLang || "en", isTouch: Boolean(persona.isTouch), isTv: Boolean(persona.isTv), checkContrast: auditOpts.checkContrast ?? true, checkI18n: auditOpts.checkI18n ?? false, stepName: tag });
  const jKey = auditOpts.journeyKey || "general", ev = [path.relative(outDir, pngPath)];
  const addF = (idSuf, title, detail, opts = {}) => findings.push(createFinding({ id: `${persona.id}-${audit.stepName}-${idSuf}`, surface: persona.surface, personaId: persona.id, journeyKey: opts.journeyKey || jKey, title, detail, severity: opts.severity || "high", reproSteps: opts.reproSteps || [], evidence: ev }));
  if (audit.overflowDelta > 2) addF("overflow", `Horizontal layout overflow (+${audit.overflowDelta}px) on ${audit.stepName}`, `scrollWidth exceeds viewport ${audit.viewport.vw}px by ${audit.overflowDelta}px. Offenders: ${JSON.stringify(audit.overflowOffenders.slice(0, 3))}`, { reproSteps: [`Open ${persona.urlPath || "/"} on ${persona.viewport.width}x${persona.viewport.height}`, `Inspect step ${audit.stepName}`] });
  if (audit.brokenImages.length) addF("broken-img", `${audit.brokenImages.length} broken image(s) on ${audit.stepName}`, audit.brokenImages.map((i) => `${i.src} (alt="${i.alt}")`).join("; "), { reproSteps: [`Open ${persona.urlPath || "/"}`, `Check visible <img> elements at ${audit.stepName}`] });
  if (audit.unlabeledControls.length) addF("unlabeled", `${audit.unlabeledControls.length} interactive control(s) missing accessible name`, `Accessibility/screen-reader & agent-navigation blocker at ${audit.stepName}: ${audit.unlabeledControls.slice(0, 5).map((c) => `${c.tag}#${c.id || "?"} (${c.role}) [${c.parentHtml.slice(0, 90)}]`).join(" | ")}`, { reproSteps: [`Open ${persona.urlPath || "/"} and navigate to ${audit.stepName}`, "Inspect interactive controls without aria-label, visible text, or <label> text."] });
  if (audit.smallTouchTargets.length) addF("touch-targets", `${audit.smallTouchTargets.length} touch target(s) smaller than 36x36px`, `On touch viewport ${audit.viewport.vw}x${audit.viewport.vh} (${audit.stepName}): ${audit.smallTouchTargets.map((t) => `"${t.label}" (${t.width}x${t.height})`).join(", ")}`, { severity: "medium", reproSteps: [`Open ${persona.urlPath || "/"} on ${persona.viewport.width}x${persona.viewport.height}`, `Measure buttons at ${audit.stepName}`] });
  if (audit.clippedText.length) addF("clipped-text", `${audit.clippedText.length} clipped text label(s) without ellipsis`, audit.clippedText.map((c) => `"${c.text}" (${c.scrollW} > ${c.clientW})`).join("; "), { severity: "medium" });
  if (audit.contrastFailures.length) addF("contrast", `${audit.contrastFailures.length} WCAG contrast failure(s) (${audit.theme} theme)`, audit.contrastFailures.map((c) => `"${c.text}" (${c.ratio}:1 < ${c.minReq}:1)`).join("; "));
  if (audit.banglaLeaks.length) addF("bn-leaks", `${audit.banglaLeaks.length} untranslated English UI chrome label(s) in Bangla mode`, `Found on ${audit.stepName}: ${audit.banglaLeaks.slice(0, 12).map((l) => `"${l.text}"`).join(", ")}`, { journeyKey: "language_bn_parity", reproSteps: ["Open Settings -> Appearance, Material and Language -> Select বাংলা", `Navigate across views (${audit.stepName}) and inspect untranslated chrome.`] });
  for (const ti of audit.tvIssues) addF(ti.type, `TV focus/overscan issue (${ti.type}) at ${audit.stepName}`, ti.detail);
  return { pngPath, audit };
}

async function runHomeJourneys(page, targetUrl) {
  await step("onboarding_offline", async () => {
    await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 }); await page.waitForSelector("#hero-title", { state: "visible" });
    const title = await page.locator("#hero-title").innerText(); if (!title.trim()) throw new Error("Homepage hero title is empty.");
    replaySteps.push(`  // Land on Sitara homepage\n  await page.goto(${JSON.stringify(targetUrl)});`);
    await snap(page, "home-initial", { journeyKey: "onboarding_offline", checkContrast: true });
    const sl = page.locator('a.btn-primary[href="studio/"]').first();
    if (await sl.isVisible()) {
      await sl.click(); await page.waitForSelector("#home-hero-title", { state: "visible", timeout: 20_000 });
      await page.goBack({ waitUntil: "domcontentloaded", timeout: 20_000 }); await page.waitForSelector("#hero-title", { state: "visible", timeout: 20_000 });
      await page.goForward({ waitUntil: "domcontentloaded", timeout: 20_000 }); await page.waitForSelector("#home-hero-title", { state: "visible", timeout: 20_000 });
      await page.goBack({ waitUntil: "domcontentloaded", timeout: 20_000 }); await page.waitForSelector("#hero-title", { state: "visible", timeout: 20_000 });
    }
    return `Homepage loaded (${title.trim()}) + Back/Forward navigation verified.`;
  });
  if (has("playback_transport")) await step("playback_transport", async () => {
    const btn = page.getByRole("button", { name: "Play WebAudio showcase" }); await btn.click();
    replaySteps.push('  // Start WebAudio showcase playback\n  await page.getByRole("button", { name: "Play WebAudio showcase" }).click();');
    await page.waitForTimeout(350); if (!await btn.evaluate((el) => el.classList.contains("is-playing"))) throw new Error("Play button did not enter .is-playing state.");
    const before = await page.locator("#stage-title").innerText(); await page.getByRole("button", { name: "Next showcase track" }).click(); await page.waitForTimeout(200);
    const after = await page.locator("#stage-title").innerText(); if (after === before) throw new Error(`Next track did not advance from "${before}".`);
    await snap(page, "home-playing", { journeyKey: "playback_transport" });
    return `Played "${before}" and advanced to "${after}".`;
  });
  if (has("equalizer_pure_direct")) await step("equalizer_pure_direct", async () => {
    await page.getByRole("tab", { name: /Equalizer/i }).click(); await page.locator("#stage-eq-preset").selectOption("electronic"); await page.locator("#stage-autoeq").selectOption("harman-2019");
    const ro = await page.locator("#stage-eq-readout").innerText(); if (!/Electronic/i.test(ro)) throw new Error(`EQ readout did not update: "${ro}"`);
    await page.getByRole("tab", { name: "Signal Path" }).click(); await page.locator("#hero-pure-toggle").evaluate((el) => el.click());
    const v = await page.locator("#hero-signal-verdict").innerText(); if (!/Pure Direct/i.test(v)) throw new Error(`Pure Direct toggle failed: "${v}"`);
    await snap(page, "home-signal-pure", { journeyKey: "equalizer_pure_direct" });
    return `EQ (${ro}) & Signal Path Pure Direct (${v}) verified.`;
  });
  if (has("lyrics_karaoke_rtl")) await step("lyrics_karaoke_rtl", async () => {
    const tab = page.getByRole("tab", { name: "Listening" }); if (await tab.isVisible()) await tab.click();
    await page.locator('.track-tab[data-track-idx="2"]').click(); await page.waitForTimeout(250);
    const rtl = await page.evaluate(() => { const rows = [...document.querySelectorAll("#stage-lyrics-list .lyric-row")]; return { count: rows.length, dir: rows[0] ? getComputedStyle(rows[0]).direction : "none", text: rows[0]?.innerText || "" }; });
    if (!rtl.count) throw new Error("Urdu RTL lyrics failed to render in workbench.");
    if (rtl.dir !== "rtl") findings.push(createFinding({ id: `${persona.id}-home-rtl-dir`, surface: persona.surface, personaId: persona.id, journeyKey: "lyrics_karaoke_rtl", title: "Urdu lyrics row did not apply CSS direction: rtl", detail: `Computed direction was "${rtl.dir}" on "${rtl.text.slice(0, 60)}"`, severity: "high" }));
    const navT = page.getByRole("button", { name: /Open menu/i });
    if (persona.isTouch && await navT.isVisible()) { await navT.click(); await page.waitForTimeout(150); await snap(page, "home-mobile-menu", { journeyKey: "lyrics_karaoke_rtl" }); await navT.click(); }
    else await snap(page, "home-urdu-rtl", { journeyKey: "lyrics_karaoke_rtl" });
    return `Verified ${rtl.count} Urdu lyrics lines (computed dir=${rtl.dir}).`;
  });
  if (has("theme_dark_light")) await step("theme_dark_light", async () => {
    const bef = await page.evaluate(() => document.documentElement.dataset.theme || "dark"), tgt = bef === "light" ? "dark" : "light";
    await page.locator("#home-theme-toggle").click(); await page.waitForTimeout(250);
    const th = await page.evaluate(() => document.documentElement.dataset.theme); if (th !== tgt) throw new Error(`Expected ${tgt} theme, got "${th}".`);
    const sb = page.locator(`#shots-theme button[data-theme-shot="${tgt}"]`); if (await sb.isVisible()) await sb.click();
    await page.waitForTimeout(300); await snap(page, `home-${tgt}-theme`, { journeyKey: "theme_dark_light", checkContrast: true });
    return `Switched Homepage & gallery cleanly from ${bef} to ${tgt}.`;
  });
}

const studioNav = (page, view) => page.locator(`[data-view="${view}"]:visible`).first().click();
async function runStudioJourneys(page, context, targetUrl) {
  await step("onboarding_offline", async () => {
    await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 }); await page.waitForSelector("#home-hero-title", { state: "visible" });
    if (persona.expectedLang === "bn") { await studioNav(page, "connect"); await page.locator('[data-set-lang="bn"]').click(); await page.waitForTimeout(200); await studioNav(page, "home"); }
    await snap(page, "studio-home", { journeyKey: "onboarding_offline", checkI18n: persona.expectedLang === "bn" });
    return `Web Studio loaded cleanly (${await page.locator("#home-hero-title").innerText()}).`;
  });
  if (has("playback_transport")) await step("playback_transport", async () => {
    await page.locator("#btn-home-play").click(); await page.waitForSelector("#view-stage:not([hidden])");
    const first = await page.locator("#now-title").innerText(); await page.locator("#stage-mobile-next:visible, #dock-next:visible").first().click(); await page.waitForTimeout(200);
    const second = await page.locator("#now-title").innerText(); if (first === second) throw new Error("Next track did not advance in Studio.");
    await snap(page, "studio-stage", { journeyKey: "playback_transport", checkI18n: persona.expectedLang === "bn" });
    return `Now Playing stage works (${first} -> ${second}).`;
  });
  if (has("local_media_import")) await step("local_media_import", async () => {
    const mp3 = path.join(repoRoot, "tools/fixtures/local-audio/01 Saffron Morning.mp3"); if (!fs.existsSync(mp3)) throw new Error(`Missing fixture ${mp3}`);
    await page.locator("#file-picker").setInputFiles(mp3); await page.waitForFunction(() => document.getElementById("now-title")?.textContent?.includes("Saffron Morning"), null, { timeout: 10_000 });
    await studioNav(page, "library"); await page.waitForSelector("#view-library:not([hidden])"); await page.locator("#library-search").fill("Saffron"); await page.waitForTimeout(200);
    const badge = await page.locator("#search-bench-badge").innerText(); await snap(page, "studio-library-local", { journeyKey: "local_media_import" });
    await page.locator("#library-search").fill("zzzznohit999"); await page.waitForTimeout(200);
    const empty = await page.locator("#library-track-list").innerText(); if (!/No matching tracks yet/i.test(empty)) throw new Error(`Empty search state missing expected message: "${empty.slice(0, 80)}"`);
    await page.locator("#library-search").fill(""); await page.waitForTimeout(150);
    if (!await page.locator("#library-track-list .track-row").count()) throw new Error("Clearing empty search did not restore library tracks.");
    return `Uploaded local MP3 ("Saffron Morning"), searched index (${badge}), and verified empty-search recovery.`;
  });
  if (has("equalizer_pure_direct")) await step("equalizer_pure_direct", async () => {
    await studioNav(page, "eq"); await page.waitForSelector("#view-eq:not([hidden])");
    await page.locator("#eq-preset-select").selectOption("electronic"); await page.locator("#eq-autoeq").selectOption("harman-2019");
    await page.locator("#eq-pure-toggle").evaluate((el) => { el.checked = true; el.dispatchEvent(new Event("change", { bubbles: true })); });
    await page.waitForSelector("#eq-pure-notice:not([hidden])"); await snap(page, "studio-eq-pure", { journeyKey: "equalizer_pure_direct", checkI18n: persona.expectedLang === "bn" });
    await page.locator("#btn-eq-exit-pure").click();
    if (await page.locator("#dock-btn-signal").isVisible()) await page.locator("#dock-btn-signal").click();
    else { await studioNav(page, "stage"); await page.locator("#btn-signal-pill:visible").first().click(); }
    await page.waitForSelector("#signal-modal:not([hidden])"); await snap(page, "studio-signal-modal", { journeyKey: "equalizer_pure_direct", checkI18n: persona.expectedLang === "bn" });
    await page.keyboard.press("Escape"); return "EQ + AutoEQ + Pure Direct + Signal Path modal audited.";
  });
  if (has("lyrics_karaoke_rtl")) await step("lyrics_karaoke_rtl", async () => {
    await studioNav(page, "library"); await page.locator("#library-search").fill("شام"); await page.waitForTimeout(200);
    const ur = page.locator("#library-track-list .track-row").first(); if (!await ur.count()) throw new Error("Could not find Urdu track in Studio library.");
    await ur.click(); await page.locator("#library-search").fill(""); await studioNav(page, "stage");
    const db = page.locator("#btn-drawer-toggle"); if (await db.isVisible() && (await db.getAttribute("aria-expanded")) !== "true") await db.click();
    await page.locator('[data-drawer-tab="lyrics"]').click(); await page.waitForTimeout(150);
    const rtl = await page.evaluate(() => { const r = document.querySelector("#drawer-lyrics-list .d-lyric, #drawer-lyrics-list .lyric-row"); return { exists: Boolean(r), dir: r ? getComputedStyle(r).direction : "none" }; });
    if (!rtl.exists || rtl.dir !== "rtl") findings.push(createFinding({ id: `${persona.id}-studio-rtl`, surface: persona.surface, personaId: persona.id, journeyKey: "lyrics_karaoke_rtl", title: "Web Studio Urdu lyrics drawer lacks RTL alignment", detail: `exists=${rtl.exists}, computed direction=${rtl.dir}`, severity: "high" }));
    await page.locator('[data-drawer-tab="sing"]').click(); await page.locator("#btn-ab-set-a").click(); await page.locator("#btn-harmonic-sort").click();
    await page.locator("#dock-btn-poster:visible, #side-btn-poster:visible").first().click(); await page.waitForSelector("#poster-modal:not([hidden])"); await snap(page, "studio-poster-modal", { journeyKey: "lyrics_karaoke_rtl" }); await page.keyboard.press("Escape");
    await page.locator("#dock-btn-dna:visible, #side-btn-dna:visible").first().click(); await page.waitForSelector("#dna-modal:not([hidden])"); await snap(page, "studio-dna-modal", { journeyKey: "lyrics_karaoke_rtl" }); await page.keyboard.press("Escape");
    return `Verified Urdu RTL lyrics (dir=${rtl.dir}), Sing & DJ, Poster Studio, and Taste DNA.`;
  });
  if (has("keyboard_escape_recovery")) await step("keyboard_escape_recovery", async () => {
    try {
      await page.keyboard.press("Control+k"); await page.waitForSelector("#cmd-modal:not([hidden])"); await page.locator("#cmd-input").fill("Pure Direct"); await page.waitForTimeout(150);
      const pureCount = await page.locator("#cmd-results .cmd-row").count(); if (!pureCount) throw new Error("Command palette returned 0 results for 'Pure Direct'.");
      await page.locator("#cmd-input").fill("Equalizer"); await page.waitForTimeout(150);
      if (!await page.locator("#cmd-results .cmd-row").count()) findings.push(createFinding({ id: `${persona.id}-cmd-missing-equalizer`, surface: persona.surface, personaId: persona.id, journeyKey: "keyboard_escape_recovery", title: "Web Studio Command Palette omits Equalizer / Settings view commands", detail: "Searching 'Equalizer' in Ctrl+K returned 0 results on Web Studio, whereas Desktop Command Palette includes Equalizer navigation.", category: "cross_surface_gap", severity: "medium", reproSteps: ["Open Web Studio, press Ctrl+K, type 'Equalizer'."] }));
      await page.keyboard.press("Escape"); if (await page.evaluate(() => !document.getElementById("cmd-modal")?.hidden)) throw new Error("Escape did not close Command Palette.");
      await page.locator("#btn-cinema").click(); await page.waitForSelector("#cinema-overlay:not([hidden])"); await snap(page, "studio-cinema", { journeyKey: "keyboard_escape_recovery", checkContrast: false });
      await page.keyboard.press("Escape"); if (await page.evaluate(() => !document.getElementById("cinema-overlay")?.hidden)) throw new Error("Escape did not exit Cinema Mode.");
      return `Command palette (${pureCount} hit for 'Pure Direct'), Cinema Mode, and Escape recovery verified.`;
    } finally { await page.keyboard.press("Escape").catch(() => {}); await page.waitForTimeout(100); }
  });
  if (has("theme_dark_light")) await step("theme_dark_light", async () => {
    await studioNav(page, "connect"); await page.waitForSelector("#view-connect:not([hidden])");
    const tgt = persona.colorScheme === "light" ? "dark" : "light"; await page.locator(`[data-set-theme="${tgt}"]`).click(); await page.waitForTimeout(250);
    const actual = await page.evaluate(() => document.documentElement.dataset.theme); if (actual !== tgt) throw new Error(`Expected theme ${tgt}, got ${actual}`);
    await snap(page, `studio-theme-${tgt}`, { journeyKey: "theme_dark_light", checkContrast: true });
    return `Switched Studio theme cleanly to ${tgt}.`;
  });
  if (has("language_bn_parity")) await step("language_bn_parity", async () => {
    await studioNav(page, "connect"); await page.locator('[data-set-lang="bn"]').click(); await page.waitForTimeout(250); await snap(page, "studio-bangla-settings", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    await studioNav(page, "home"); await page.waitForTimeout(200); await snap(page, "studio-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    await studioNav(page, "connect"); await page.locator('[data-set-lang="en"]').click(); return "Audited Bangla UI completeness across Web Studio Settings & Home.";
  });
  if (has("backup_restore")) await step("backup_restore", async () => {
    await studioNav(page, "connect");
    const [dl] = await Promise.all([page.waitForEvent("download"), page.locator("#btn-backup-export").click()]);
    const dlPath = await dl.path(), json = JSON.parse(fs.readFileSync(dlPath, "utf8"));
    if (json.format !== "sitara-backup" || json.schemaVersion !== 2) throw new Error(`Unexpected backup JSON schema: ${json.format} v${json.schemaVersion}`);
    await page.locator("#backup-import-input").setInputFiles({ name: "broken.json", mimeType: "application/json", buffer: Buffer.from("{broken-json") }); await page.waitForTimeout(200);
    const errSt = await page.locator("#backup-status").innerText(); if (!/unreadable|unsupported/i.test(errSt)) throw new Error(`Corrupt backup import did not show error feedback: "${errSt}"`);
    await page.locator("#backup-import-input").setInputFiles(dlPath); await page.waitForTimeout(200);
    const okSt = await page.locator("#backup-status").innerText(); if (!/Restored/i.test(okSt)) throw new Error(`Valid backup restore did not succeed: "${okSt}"`);
    if (persona.network === "online+offline") {
      await page.waitForTimeout(600);
      if (await page.evaluate(async () => "serviceWorker" in navigator && Boolean((await navigator.serviceWorker.getRegistration())?.active))) {
        offlineMode = true; await context.setOffline(true); await page.reload({ waitUntil: "domcontentloaded", timeout: 25_000 });
        await page.waitForSelector("#home-hero-title", { state: "visible" }); await snap(page, "studio-pwa-offline", { journeyKey: "backup_restore" });
        await context.setOffline(false); offlineMode = false;
      }
    }
    return `Backup JSON v2 exported (${json.liked?.length || 0} likes, ${json.playlists?.length || 0} playlists).`;
  });
}

async function tvRail(page, targetId) {
  const order = ["tv-rail-home", "tv-rail-stage", "tv-rail-eq", "tv-rail-remote"];
  const active = () => page.evaluate(() => ({ id: document.activeElement?.id || "", group: document.activeElement?.dataset?.tvGroup || "" }));
  for (let i = 0; i < 8 && (await active()).group !== "rail"; i += 1) { await page.keyboard.press("ArrowLeft"); await page.waitForTimeout(110); }
  const start = await active(); if (start.group !== "rail") throw new Error(`D-Pad Left could not reach TV navigation rail (focused=${start.id || "none"}).`);
  const ti = order.indexOf(targetId);
  for (let s = 0; s < 6; s += 1) {
    const cur = (await active()).id; if (cur === targetId) break;
    await page.keyboard.press(order.indexOf(cur) !== -1 && ti !== -1 && order.indexOf(cur) > ti ? "ArrowUp" : "ArrowDown"); await page.waitForTimeout(110);
  }
  const fin = (await active()).id; if (fin !== targetId) throw new Error(`D-Pad rail navigation landed on "${fin}" instead of "${targetId}".`);
  await page.keyboard.press("Enter"); await page.waitForTimeout(180);
}

async function runTvJourneys(page, context, targetUrl) {
  await step("onboarding_offline", async () => { await page.goto(targetUrl, { waitUntil: "domcontentloaded", timeout: 45_000 }); await page.waitForSelector("#tv-hero-play", { state: "visible" }); await snap(page, "tv-home", { journeyKey: "onboarding_offline" }); return `Smart TV 10-foot interface loaded (${await page.locator("#tv-hero-title").innerText()}).`; });
  await step("tv_10ft_dpad", async () => {
    const s = await page.locator("#tv-hero-title").innerText(); await page.keyboard.press("ArrowDown"); await page.waitForTimeout(180); await page.keyboard.press("ArrowRight"); await page.waitForTimeout(250);
    const n = await page.locator("#tv-hero-title").innerText(); if (n === s) throw new Error(`D-Pad Down + Right on album shelf did not move preview from "${s}".`);
    await page.keyboard.press("Enter"); await page.waitForSelector("#tv-view-stage:not([hidden])"); await snap(page, "tv-stage-dpad", { journeyKey: "tv_10ft_dpad" });
    await page.keyboard.press("Escape"); await page.waitForSelector("#tv-view-home:not([hidden])");
    return `100% keyboard D-Pad navigation traversed Home -> Shelf ("${n}") -> Stage -> Back to Home.`;
  });
  await step("playback_transport", async () => {
    await page.keyboard.press("ArrowDown"); await page.waitForTimeout(120); await page.keyboard.press("Enter"); await page.waitForSelector("#tv-view-stage:not([hidden])");
    const bef = await page.locator("#tv-hud-play").evaluate((e) => e.classList.contains("is-playing")); await page.keyboard.press("Space"); await page.waitForTimeout(150);
    if (bef === await page.locator("#tv-hud-play").evaluate((e) => e.classList.contains("is-playing"))) throw new Error("Spacebar did not toggle TV playback state.");
    await page.keyboard.press("Space"); return "Media playback & Space toggle verified on Smart TV stage.";
  });
  if (has("equalizer_pure_direct")) await step("equalizer_pure_direct", async () => {
    await tvRail(page, "tv-rail-eq"); if (!await page.locator("#tv-view-eq").isVisible()) throw new Error("Could not reach Smart TV Equalizer via left-rail D-Pad navigation.");
    await page.keyboard.press("ArrowRight"); await page.waitForTimeout(120); await page.keyboard.press("Enter");
    const ro = await page.locator("#tv-eq-readout").innerText(); if (!/Pure Direct/i.test(ro)) throw new Error(`TV Pure Direct toggle failed: "${ro}"`);
    await snap(page, "tv-eq", { journeyKey: "equalizer_pure_direct" }); return `TV Equalizer & Pure Direct verified (${ro}).`;
  });
  if (has("lyrics_karaoke_rtl")) await step("lyrics_karaoke_rtl", async () => {
    await tvRail(page, "tv-rail-home"); await page.keyboard.press("ArrowRight"); await page.waitForTimeout(120); await page.keyboard.press("ArrowDown"); await page.waitForTimeout(150);
    let found = false;
    for (const k of ["ArrowRight", "ArrowLeft"]) for (let i = 0; i < 10 && !found; i += 1) { if ((await page.locator("#tv-hero-title").innerText()).includes("شام")) found = true; else { await page.keyboard.press(k); await page.waitForTimeout(120); } }
    if (!found) throw new Error("Could not navigate TV shelf via D-Pad to Urdu track 'شامِ لاہور'.");
    await page.keyboard.press("Enter"); await page.waitForSelector("#tv-view-stage:not([hidden])"); await page.waitForTimeout(180);
    const rtl = await page.evaluate(() => { const r = document.querySelector("#tv-lyrics-list .tv-lyric"); return { exists: Boolean(r), dir: r ? getComputedStyle(r).direction : "none" }; });
    if (!rtl.exists || rtl.dir !== "rtl") findings.push(createFinding({ id: `${persona.id}-tv-urdu-rtl`, surface: persona.surface, personaId: persona.id, journeyKey: "lyrics_karaoke_rtl", title: "Smart TV Web Urdu karaoke lyrics lack RTL alignment", detail: `exists=${rtl.exists}, computed direction=${rtl.dir}`, severity: "high" }));
    await snap(page, "tv-urdu-rtl-stage", { journeyKey: "lyrics_karaoke_rtl" });
    await page.keyboard.press("Escape"); await page.waitForSelector("#tv-view-home:not([hidden])"); await tvRail(page, "tv-rail-remote"); await page.waitForSelector("#tv-view-remote:not([hidden])");
    const sp = await context.newPage(); await sp.goto(new URL("../studio/", targetUrl).toString(), { waitUntil: "domcontentloaded", timeout: 30_000 });
    await sp.locator('[data-view="connect"]:visible').first().click(); await sp.locator("#btn-jam-host").click(); await page.locator("#tv-jam-sync").click(); await page.waitForTimeout(350);
    const status = await page.locator("#tv-remote-status").innerText(); await sp.close();
    if (!/Synced/i.test(status)) throw new Error(`BroadcastChannel LAN Jam sync failed: "${status}"`);
    await snap(page, "tv-remote-jam", { journeyKey: "lyrics_karaoke_rtl" });
    return `Smart TV Urdu RTL (dir=${rtl.dir}), Phone Remote & live cross-tab LAN Jam verified (${status}).`;
  });
  if (has("language_bn_parity")) await step("language_bn_parity", async () => {
    const lt = page.locator("#tv-lang-toggle");
    if (!await lt.count()) {
      findings.push(createFinding({ id: `${persona.id}-tv-no-lang-toggle`, surface: persona.surface, personaId: persona.id, journeyKey: "language_bn_parity", title: "Smart TV Web has no Bangla (বাংলা) language or theme switcher", detail: "Unlike Web Studio, Android Phone, Android TV, and Desktop, site/tv/ ships English-only UI with no language or Light/Dark setting.", category: "cross_surface_gap", severity: "medium", reproSteps: [`Open ${targetUrl} and inspect TV navigation rail and settings.`] }));
      throw new Error("Smart TV Web does not expose a language switcher (cross-surface gap vs Android TV / Web Studio / Desktop).");
    }
    await lt.click(); await page.waitForTimeout(200);
    const lang = await page.evaluate(() => document.documentElement.lang); if (lang !== "bn") throw new Error(`Smart TV language did not switch to bn (got ${lang}).`);
    await snap(page, "tv-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    await page.locator("#tv-theme-toggle").click(); await page.waitForTimeout(200);
    const th = await page.evaluate(() => document.documentElement.dataset.theme); if (th !== "light") throw new Error(`Smart TV theme did not switch to light (got ${th}).`);
    await snap(page, "tv-light-theme", { journeyKey: "language_bn_parity", expectedLang: "bn", checkContrast: true });
    await page.locator("#tv-theme-toggle").click(); await lt.click();
    return "Smart TV Bangla (বাংলা) localization & Archival Light theme parity verified.";
  });
}

async function main() {
  const targetUrl = new URL(persona.urlPath || "", baseUrl).toString();
  const launchOpts = { headless: true, ...(persona.browser === "chromium" ? { args: ["--no-sandbox", "--use-gl=angle", "--use-angle=swiftshader", "--enable-webgl", "--ignore-gpu-blocklist"] } : {}) };
  const browser = await browserType.launch(launchOpts);
  const context = await browser.newContext({ viewport: persona.viewport, locale: persona.locale, colorScheme: persona.colorScheme === "light" ? "light" : "dark", reducedMotion: persona.reducedMotion ? "reduce" : "no-preference", hasTouch: Boolean(persona.hasTouch), acceptDownloads: true, recordVideo: { dir: videoDir, size: persona.viewport } });
  if (persona.network === "slow-3g") await context.route("**/*", async (r) => { await new Promise((res) => setTimeout(res, 120)); await r.continue(); });
  const page = await context.newPage();
  if (persona.fontScale > 1.01) await page.addInitScript((s) => { const f = () => { if (document.documentElement) document.documentElement.style.fontSize = `${Math.round(s * 100)}%`; }; document.documentElement ? f() : document.addEventListener("DOMContentLoaded", f, { once: true }); }, persona.fontScale);
  page.on("pageerror", (e) => pageErrors.push(e?.message || String(e)));
  page.on("console", (m) => { if (m.type() === "error" && !offlineMode && !/Failed to load resource: net::ERR_INTERNET_DISCONNECTED/i.test(m.text())) consoleErrors.push(m.text()); });
  page.on("response", (r) => { if (!offlineMode && r.status() >= 400 && r.url().startsWith(baseUrl)) failedRequests.push(`${r.status()} ${r.url()}`); });
  try {
    if (persona.surface === "web-home") await runHomeJourneys(page, targetUrl);
    else if (persona.surface === "web-studio") await runStudioJourneys(page, context, targetUrl);
    else if (persona.surface === "web-tv") await runTvJourneys(page, context, targetUrl);
    else throw new Error(`Unsupported web surface: ${persona.surface}`);
  } finally { await page.close().catch(() => {}); await context.close().catch(() => {}); await browser.close().catch(() => {}); }

  if (pageErrors.length) findings.push(createFinding({ id: `${persona.id}-pageerror`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `${pageErrors.length} uncaught JavaScript exception(s)`, detail: pageErrors.slice(0, 5).join(" | "), severity: "blocker" }));
  if (failedRequests.length) findings.push(createFinding({ id: `${persona.id}-http-errors`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `${failedRequests.length} HTTP >= 400 asset/API failure(s) on first-party origin`, detail: failedRequests.slice(0, 6).join(" | "), severity: "high" }));
  if (consoleErrors.length) {
    const fp = consoleErrors.filter((e) => !/lrclib\.net|fonts\.googleapis/i.test(e));
    if (fp.length) findings.push(createFinding({ id: `${persona.id}-console-errors`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `${fp.length} console.error(s) during user session`, detail: fp.slice(0, 5).join(" | "), severity: "medium", confidence: "medium" }));
    else falsePositives.push({ reason: "Third-party optional API console error filtered", items: consoleErrors });
  }
  const rp = path.join(outDir, `replay-${persona.id}.spec.mjs`);
  fs.writeFileSync(rp, `// Compiled replay trace from autonomous persona ${persona.id} (${persona.name})\nimport { test } from "playwright/test";\n\ntest("${persona.id}", async ({ page }) => {\n${replaySteps.join("\n")}\n});\n`, "utf8");
  artifacts.push(path.relative(outDir, rp));
  const ledger = await finalizeAgentRun({ outDir, persona, runner: `${process.platform}-${process.arch}`, driver: `playwright-${persona.browser}`, startedAt, journeys, findings, falsePositives, artifacts, llmStatus, metrics: { browser: persona.browser, viewport: `${persona.viewport.width}x${persona.viewport.height}`, locale: persona.locale, network: persona.network, fontScale: persona.fontScale } });
  console.log(`[${persona.id}] journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`);
}

main().catch((err) => { console.error(`Fatal harness error for ${persona.id}:`, err); process.exit(1); });
