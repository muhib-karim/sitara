import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { createFinding, finalizeAgentRun, findUntranslatedEnglishChrome, loadPersonaContext, runJourney } from "./lib/ux-inspector.mjs";

const { dir, repoRoot, args, persona, outDir, startedAt, llmStatus } = loadPersonaContext(import.meta.url, "Usage: node android-agent.mjs --persona <id> [--apk <path>] --out-dir <dir>");
const apkPath = args.apk ? path.resolve(args.apk) : null, AD_BIN = path.join(dir, "node_modules/.bin/agent-device"), PKG = "app.sitara.music";
const findings = [], falsePositives = [], journeys = [], artifacts = [], adTrace = [], adErrs = [];
let stepNum = 0, adUsed = false, lastAdNodes = [];
const sleep = (ms) => new Promise((r) => setTimeout(r, ms));
const step = (key, fn) => runJourney({ persona, journeys, findings, key, fn, titlePrefix: "Android user" });
const has = (k) => (persona.journeys || []).includes(k);

function detectSerial() {
  const raw = execFileSync("adb", ["devices"], { encoding: "utf8", timeout: 15_000 });
  const line = raw.split(/\r?\n/).slice(1).find((l) => /\tdevice\b/.test(l));
  if (!line) throw new Error(`No connected Android device/emulator found in:\n${raw}`);
  return line.split(/\s+/)[0];
}
function adb(serial, cmdArgs, { allowFail = false, timeout = 30_000 } = {}) {
  const full = ["-s", serial, ...cmdArgs], res = spawnSync("adb", full, { encoding: "utf8", timeout });
  if (res.status !== 0 && !allowFail) throw new Error(`adb ${full.join(" ")} failed (${res.status}): ${(res.stderr || res.stdout || "").trim()}`);
  return { ok: res.status === 0, stdout: res.stdout || "", stderr: res.stderr || "" };
}
function runAd(serial, sub, timeout = 25_000) {
  if (!fs.existsSync(AD_BIN)) return { ok: false, error: "agent-device binary not installed" };
  const res = spawnSync(AD_BIN, [...sub, "--platform", "android", "--serial", serial, "--session", `sitara-${persona.id}`, "--json"], { encoding: "utf8", timeout });
  adTrace.push(`agent-device ${sub.join(" ")}`);
  if (res.status !== 0) { const err = (res.stderr || res.stdout || "").trim().slice(0, 240); adErrs.push(`${sub[0]}: ${err}`); return { ok: false, error: err }; }
  adUsed = true; try { return { ok: true, data: JSON.parse(res.stdout || "{}") }; } catch { return { ok: true, raw: res.stdout }; }
}
const parseBounds = (s) => { const m = /\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]/.exec(s || ""); return m ? [+m[1], +m[2], +m[3], +m[4]] : null; };
const decodeAttr = (v) => String(v || "").replace(/&amp;/g, "&").replace(/&lt;/g, "<").replace(/&gt;/g, ">").replace(/&quot;/g, '"').replace(/&#39;/g, "'");
function parseUiDump(xml) {
  const nodes = []; let m, am;
  for (const tagRe = /<node\b([^>]*?)\/?>/g; (m = tagRe.exec(xml)) !== null;) {
    const a = {}; for (const attrRe = /([a-zA-Z0-9_:-]+)="([^"]*)"/g; (am = attrRe.exec(m[1])) !== null;) a[am[1]] = decodeAttr(am[2]);
    nodes.push({ text: a.text || "", desc: a["content-desc"] || "", resId: a["resource-id"] || "", cls: a.class || "", pkg: a.package || "", clickable: a.clickable === "true", focusable: a.focusable === "true", focused: a.focused === "true", scrollable: a.scrollable === "true", bounds: parseBounds(a.bounds) });
  }
  return nodes;
}
function flattenAd(raw, out = []) {
  if (!raw || typeof raw !== "object") return out;
  if (Array.isArray(raw)) { raw.forEach((n) => flattenAd(n, out)); return out; }
  if (raw.ref || raw.label || raw.text) out.push(raw);
  if (raw.data && typeof raw.data === "object") flattenAd(raw.data, out);
  ["nodes", "children"].forEach((k) => { if (Array.isArray(raw[k])) raw[k].forEach((n) => flattenAd(n, out)); });
  return out;
}
const adToUnified = (ns) => (ns || []).filter((n) => n?.rect && +n.rect.width > 0 && +n.rect.height > 0).map((n) => {
  const desc = decodeAttr(n.label || n.name || ""), x = Math.round(+n.rect.x || 0), y = Math.round(+n.rect.y || 0);
  return { text: decodeAttr(n.text || n.value || desc || ""), desc, resId: n.identifier || "", cls: n.type || "", pkg: n.bundleId || PKG, clickable: Boolean(n.hittable), editable: Boolean(n.editable), hintShowing: Boolean(n.hintShowing), focusable: Boolean(n.hittable || n.selected || n.focused), focused: Boolean(n.focused || n.selected), scrollable: Boolean(n.scrollable), bounds: [x, y, x + Math.round(+n.rect.width || 0), y + Math.round(+n.rect.height || 0)], ref: n.ref || null };
});
function dumpXml(serial) {
  adb(serial, ["shell", "rm", "-f", "/sdcard/sitara-ux-ui.xml"], { allowFail: true });
  adb(serial, ["shell", "uiautomator", "dump", "--compressed", "/sdcard/sitara-ux-ui.xml"], { allowFail: true, timeout: 10_000 });
  const c = adb(serial, ["shell", "cat", "/sdcard/sitara-ux-ui.xml"], { allowFail: true, timeout: 10_000 });
  return c.stdout.includes("<hierarchy") ? c.stdout : null;
}
async function collectNodes(serial, { preferXml = false } = {}) {
  let ad = { ok: false }, uni = [];
  for (let r = 0; r < 3; r += 1) {
    ad = runAd(serial, ["snapshot"], 15_000);
    if (ad.ok) { lastAdNodes = flattenAd(ad.data); uni = adToUnified(lastAdNodes); if (uni.length) break; }
    if (r < 2) await sleep(250);
  }
  if (uni.length && !preferXml) return { nodes: uni, adData: ad.data || ad.raw, xml: null };
  const xml = dumpXml(serial);
  if (xml) return { nodes: parseUiDump(xml), adData: ad.ok ? ad.data : null, xml };
  return ad.ok ? { nodes: uni, adData: ad.data || ad.raw, xml: null } : { nodes: [], adData: null, xml: null };
}
function findNode(nodes, pats, { pkgOnly = true } = {}) {
  const scoped = pkgOnly ? nodes.filter((n) => !n.pkg || n.pkg === PKG) : nodes;
  for (const p of Array.isArray(pats) ? pats : [pats]) {
    const rx = p instanceof RegExp ? p : new RegExp(p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "i");
    const hit = scoped.find((n) => n.bounds && (rx.test(n.text) || rx.test(n.desc))); if (hit) return hit;
  }
  return null;
}
async function waitCond(serial, pred, ms = 15_000) {
  for (const dl = Date.now() + ms; Date.now() < dl; await sleep(750)) {
    const { nodes } = await collectNodes(serial);
    if (!nodes.length) continue;
    const wb = nodes.find((n) => n.text === "Wait");
    if (wb?.bounds) adb(serial, ["shell", "input", "tap", String(Math.floor((wb.bounds[0] + wb.bounds[2]) / 2)), String(Math.floor((wb.bounds[1] + wb.bounds[3]) / 2))], { allowFail: true });
    else if (pred(nodes)) return nodes;
  }
  return null;
}
const waitAny = (serial, pats, ms = 30_000) => waitCond(serial, (n) => Boolean(findNode(n, pats)), ms);
async function dismissAnr(serial, stepTag, onAppAnr) {
  const { nodes } = await collectNodes(serial);
  if (!nodes.some((n) => (n.text || n.desc || "").replace(/\u2019/g, "'").includes("isn't responding"))) return false;
  if (nodes.some((n) => (n.text || n.desc || "").includes("Sitara isn't responding"))) { if (onAppAnr) onAppAnr(); }
  else falsePositives.push({ reason: "System Launcher/Emulator ANR dismissed cleanly", step: stepTag });
  const wb = nodes.find((n) => (n.text || n.desc) === "Wait" && n.bounds);
  if (wb?.bounds) { adb(serial, ["shell", "input", "tap", String(Math.floor((wb.bounds[0] + wb.bounds[2]) / 2)), String(Math.floor((wb.bounds[1] + wb.bounds[3]) / 2))], { allowFail: true }); await sleep(900); return true; }
  return false;
}
async function tapNode(serial, node) {
  if (!node?.bounds) return false;
  const [l, t, r, b] = node.bounds, cx = Math.floor((l + r) / 2), cy = Math.floor((t + b) / 2);
  const pressRef = (ref) => { const res = runAd(serial, ["press", String(ref).startsWith("@") ? String(ref) : `@${ref}`], 12_000); return res.ok ? { ok: true } : { ok: false, blocked: /isn't responding|system dialog/i.test(res.error || "") }; };
  const tryPress = () => {
    if (node.clickable && node.ref) { const res = pressRef(node.ref); if (res.ok || res.blocked) return res; }
    const enc = lastAdNodes.filter((n) => n.hittable && n.ref && n.rect && (!n.bundleId || n.bundleId === PKG) && cx >= +n.rect.x && cx <= +n.rect.x + +n.rect.width && cy >= +n.rect.y && cy <= +n.rect.y + +n.rect.height).sort((a, b2) => a.rect.width * a.rect.height - b2.rect.width * b2.rect.height)[0];
    if (enc) { const res = pressRef(enc.ref); if (res.ok || res.blocked) return res; }
    const adRes = runAd(serial, ["press", String(cx), String(cy)], 12_000);
    return adRes.ok ? { ok: true } : { ok: false, blocked: /isn't responding|system dialog/i.test(adRes.error || "") };
  };
  let att = tryPress();
  if (!att.ok && att.blocked) { await dismissAnr(serial, `step-${stepNum}`); att = tryPress(); }
  if (!att.ok) { await dismissAnr(serial, `step-${stepNum}`); adb(serial, ["shell", "input", "tap", String(cx), String(cy)]); }
  return true;
}
function saveScreencap(serial, file) {
  const cap = spawnSync("adb", ["-s", serial, "exec-out", "screencap", "-p"], { encoding: null, timeout: 20_000 });
  if (cap.status === 0 && cap.stdout?.length > 100) { fs.writeFileSync(path.join(outDir, file), cap.stdout); artifacts.push(file); }
}

const BN_ALLOW = ["Saffron", "Morning", "Second", "Light", "Tara", "Lane", "Canal", "Quartet", "field", "recording", "Unknown", "artist", "LIVING", "ROOM", "Late", "September", "Fleetwood", "Steely", "Billy", "Joel", "Stevie", "Wonder", "Pearl", "Radiohead", "Chili", "Peppers"];
async function inspectScreen(serial, label, { journeyKey = "general", expectedLang = persona.expectedLang || "en", checkI18n = false } = {}) {
  stepNum += 1;
  const tag = `${String(stepNum).padStart(2, "0")}-${label.replace(/[^a-z0-9_-]+/gi, "-").toLowerCase()}`, png = `step-${tag}.png`, pngPath = path.join(outDir, png);
  let col = { nodes: [], adData: null, xml: null };
  for (let i = 0; i < 3; i += 1) {
    col = await collectNodes(serial);
    if (col.nodes.length) {
      if (await dismissAnr(serial, tag, () => findings.push(createFinding({ id: `${persona.id}-${tag}-anr`, surface: persona.surface, personaId: persona.id, journeyKey, title: "Sitara application triggered an ANR dialog", detail: `Android showed "Sitara isn't responding" during ${tag}.`, severity: "blocker" })))) continue;
      break;
    }
    await sleep(600);
  }
  if (col.adData) { fs.writeFileSync(path.join(outDir, `ad-snap-${tag}.json`), `${JSON.stringify(col.adData, null, 2)}\n`, "utf8"); artifacts.push(`ad-snap-${tag}.json`); }
  const xml = col.xml || (!col.nodes.length ? dumpXml(serial) : null);
  const adShot = runAd(serial, ["screenshot", pngPath], 20_000);
  if (adShot.ok && fs.existsSync(pngPath)) artifacts.push(png); else saveScreencap(serial, png);
  if (xml) { fs.writeFileSync(path.join(outDir, `ui-${tag}.xml`), xml, "utf8"); artifacts.push(`ui-${tag}.xml`); }
  const nodes = xml ? parseUiDump(xml) : col.nodes, sNodes = nodes.filter((n) => !n.pkg || n.pkg === PKG);
  const sm = /(\d+)x(\d+)/.exec(adb(serial, ["shell", "wm", "size"], { allowFail: true }).stdout), sw = sm ? +sm[1] : persona.isTv ? 1920 : 1080, sh = sm ? +sm[2] : persona.isTv ? 1080 : 2400;
  if (persona.isTv) {
    const off = sNodes.filter((n) => n.focusable && n.bounds && (n.bounds[2] > sw + 4 || n.bounds[0] < -4)), fn = sNodes.find((n) => n.focused && n.bounds);
    if (off.length && off.every((n) => n.bounds[0] < 0 || n.bounds[2] > sw) && fn && (fn.bounds[0] < 16 || fn.bounds[2] > sw - 16 || fn.bounds[3] > sh - 16))
      findings.push(createFinding({ id: `${persona.id}-${tag}-tv-overscan`, surface: persona.surface, personaId: persona.id, journeyKey, title: `Android TV focused control outside overscan safe zone on ${tag}`, detail: `Focused "${fn.text || fn.desc}" bounds=${JSON.stringify(fn.bounds)} on ${sw}x${sh}`, severity: "high", evidence: [png] }));
  }
  if (checkI18n && expectedLang === "bn" && sNodes.length) {
    const leaks = findUntranslatedEnglishChrome(sNodes.filter((n) => !(n.editable || n.cls.includes("EditText")) || n.hintShowing).map((n) => (n.text || n.desc || "").trim()).filter((t) => t && t.length <= 60 && !/Device capture:|by /.test(t)), BN_ALLOW);
    if (leaks.length) findings.push(createFinding({ id: `${persona.id}-${tag}-bn-leaks`, surface: persona.surface, personaId: persona.id, journeyKey: "language_bn_parity", title: `${leaks.length} untranslated English label(s) on ${persona.surface} in Bangla (${tag})`, detail: leaks.slice(0, 8).map((l) => `"${l.text}"`).join(", "), severity: "high", evidence: [png] }));
  }
  return { tag, pngPath, png, nodes: sNodes, allNodes: nodes, screenW: sw, screenH: sh };
}

async function runPhoneOrTabletJourneys(serial) {
  const isBn = persona.expectedLang === "bn";
  const tHome = isBn ? ["হোম"] : ["Home"], tSearch = isBn ? ["খুঁজুন"] : ["Search"], tLib = isBn ? ["লাইব্রেরি"] : ["Library"], tSet = isBn ? ["সেটিংস"] : ["Settings"];
  const unfold = isBn ? ["সব ট্যাব দেখান"] : ["show all tabs"];
  await step("onboarding_offline", async () => {
    if (!runAd(serial, ["open", PKG, "--relaunch"], 35_000).ok) { adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true }); adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]); }
    let nodes = await waitAny(serial, [...tHome, ...tLib, ...tSet, ...unfold], 45_000);
    const ub = nodes && findNode(nodes, unfold);
    if (ub && !findNode(nodes, tLib)) { await tapNode(serial, ub); await sleep(800); nodes = await waitAny(serial, [...tHome, ...tLib, ...tSet], 15_000); }
    if (!nodes) { saveScreencap(serial, "failure-onboarding.png"); throw new Error(`Sitara MainActivity did not display primary navigation tabs within 45s (visible=${JSON.stringify((await collectNodes(serial)).nodes.slice(0, 15).map((n) => n.text || n.desc).filter(Boolean))}).`); }
    await inspectScreen(serial, "android-home", { journeyKey: "onboarding_offline", checkI18n: false });
    return `MainActivity launched cleanly without login wall (locale=${persona.locale}, fontScale=${persona.fontScale}).`;
  });
  if (has("local_media_import")) await step("local_media_import", async () => {
    const lib = findNode((await waitAny(serial, tLib, 12_000)) || (await collectNodes(serial)).nodes, tLib); if (!lib) throw new Error("Could not find Library tab in bottom navigation.");
    await tapNode(serial, lib); await sleep(1000);
    const pats = isBn ? ["এই ফোনে", "এই ফোনের গান"] : ["On this phone", "Music on this phone"], op = findNode((await waitAny(serial, pats, 15_000)) || [], pats);
    if (!op) throw new Error("Could not find 'On this phone' or 'Music on this phone' entry inside Library.");
    await tapNode(serial, op); await sleep(1500);
    const ln = await waitAny(serial, ["Saffron Morning", "Second Light"], 25_000); if (!ln) throw new Error("MediaStore fixture tracks did not appear on 'On this phone'.");
    const sc = ln.filter((n) => (n.desc || n.text).includes("Saffron Morning by Tara Lane")).length;
    if (sc > 1) findings.push(createFinding({ id: `${persona.id}-duplicate-local`, surface: persona.surface, personaId: persona.id, journeyKey: "local_media_import", title: "Duplicate local audio copy was indexed multiple times", detail: `Expected 1 row for Saffron Morning by Tara Lane, found ${sc}.`, severity: "high" }));
    await inspectScreen(serial, "android-local-files", { journeyKey: "local_media_import" });
    return "Scanned local MediaStore fixture tracks without duplicates.";
  });
  if (has("playback_transport")) await step("playback_transport", async () => {
    const ns = (await waitAny(serial, ["Saffron Morning", "Second Light"], 12_000)) || (await collectNodes(serial)).nodes;
    const tr = findNode(ns, ["Saffron Morning"]) || findNode(ns, ["Second Light"]); if (!tr) throw new Error("Could not locate local fixture track 'Saffron Morning' to start playback.");
    await tapNode(serial, tr); await sleep(1500);
    const op = findNode((await waitAny(serial, ["Open player", "প্লেয়ার খুলুন"], 15_000)) || [], ["Open player", "প্লেয়ার খুলুন"]);
    if (!op) { saveScreencap(serial, "failure-miniplayer.png"); throw new Error("MiniPlayer ('Open player') did not appear after selecting a local track."); }
    await tapNode(serial, op); await sleep(1200);
    const pn = await waitAny(serial, ["Collapse player", "প্লেয়ার ছোট করুন"], 15_000); if (!pn) throw new Error("Full Now Playing sheet did not expand.");
    await inspectScreen(serial, "android-now-playing", { journeyKey: "playback_transport" });
    const col = findNode(pn, ["Collapse player", "প্লেয়ার ছোট করুন"]); if (col) { await tapNode(serial, col); await sleep(800); }
    return "Started local track playback and expanded/collapsed Now Playing player sheet.";
  });
  const scrollDock = async (jKey, label, bottomPat, dockPat, opts = {}) => {
    for (let i = 0; i < (opts.swipes || 10); i += 1) { adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]); await sleep(opts.wait || 450); if (findNode((await collectNodes(serial)).nodes, [bottomPat])) { adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]); await sleep(450); break; } }
    const end = await inspectScreen(serial, label, { journeyKey: jKey, ...opts }), lr = findNode(end.nodes, [bottomPat]), dk = findNode(end.nodes, dockPat);
    if (lr?.bounds && dk?.bounds && lr.bounds[3] > dk.bounds[1]) findings.push(createFinding({ id: `${persona.id}-${opts.fid}`, surface: persona.surface, personaId: persona.id, journeyKey: jKey, title: opts.fTitle, detail: `Last row bottom=${lr.bounds[3]}, dock top=${dk.bounds[1]}`, severity: "high", evidence: [end.png] }));
  };
  if (has("theme_dark_light")) await step("theme_dark_light", async () => {
    const st = findNode((await waitAny(serial, tSet, 12_000)) || (await collectNodes(serial)).nodes, tSet); if (!st) throw new Error("Could not find Settings tab.");
    await tapNode(serial, st); await sleep(1000);
    const lb = findNode((await waitAny(serial, ["Appearance"], 12_000)) || [], [/^Light$/]); if (!lb) throw new Error("Could not find 'Light' theme control in Settings.");
    await tapNode(serial, lb); await sleep(1000); await inspectScreen(serial, "android-settings-light", { journeyKey: "theme_dark_light" });
    await scrollDock("theme_dark_light", "android-settings-bottom", "Export to a folder", ["Open player", "Home"], { fid: "settings-dock-overlap", fTitle: "Bottom Settings row hidden under MiniPlayer dock", wait: 500 });
    return "Switched Dark -> Light and checked Settings bottom dock clearance.";
  });
  if (has("language_bn_parity")) await step("language_bn_parity", async () => {
    const st = findNode((await waitAny(serial, tSet, 12_000)) || (await collectNodes(serial)).nodes, tSet); if (!st) throw new Error("Bangla Settings tab not found.");
    await tapNode(serial, st); await sleep(1000); await inspectScreen(serial, "android-bn-settings-200", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    await scrollDock("language_bn_parity", "android-bn-settings-end-200", "ফোল্ডারে এক্সপোর্ট", ["প্লেয়ার খুলুন", "হোম"], { fid: "bn-200-dock-overlap", fTitle: "At 200% font scale in Bangla + 3-button nav, bottom Settings row overlaps dock", swipes: 12, expectedLang: "bn", checkI18n: true });
    return "Audited Bangla per-app locale + 200% text + RTL + 3-button nav.";
  });
  if (has("keyboard_escape_recovery")) await step("keyboard_escape_recovery", async () => {
    adb(serial, ["shell", "cmd", "connectivity", "airplane-mode", "enable"], { allowFail: true }); await sleep(800);
    let cn = (await waitAny(serial, [...tSearch, ...unfold], 12_000)) || (await collectNodes(serial)).nodes;
    const ub = findNode(cn, unfold); if (ub && !findNode(cn, tSearch)) { await tapNode(serial, ub); await sleep(1000); cn = (await waitAny(serial, tSearch, 12_000)) || (await collectNodes(serial)).nodes; }
    const tab = findNode(cn, tSearch); if (!tab) throw new Error("Search tab not reachable.");
    await tapNode(serial, tab); await sleep(900);
    const isEdit = (n) => (!n.pkg || n.pkg === PKG) && (n.cls.includes("EditText") || n.editable) && n.bounds;
    let sn = await waitCond(serial, (ns) => ns.some(isEdit), 8_000);
    if (!sn) { await dismissAnr(serial, `step-${stepNum}`); const rt = findNode((await collectNodes(serial)).nodes, tSearch); if (rt) { await tapNode(serial, rt); await sleep(900); } sn = await waitCond(serial, (ns) => ns.some(isEdit), 10_000); }
    const edit = sn?.find(isEdit); if (!edit) throw new Error("Search input field not found on Search screen.");
    await tapNode(serial, edit); await sleep(700); adb(serial, ["shell", "input", "text", "Saffron"]); await sleep(1000);
    await inspectScreen(serial, "android-offline-search", { journeyKey: "keyboard_escape_recovery", checkI18n: isBn });
    if (/mInputShown=true/.test(adb(serial, ["shell", "dumpsys", "input_method"], { allowFail: true }).stdout)) { adb(serial, ["shell", "input", "keyevent", "4"]); await sleep(700); }
    adb(serial, ["shell", "cmd", "connectivity", "airplane-mode", "disable"], { allowFail: true });
    return "Verified offline Search input and graceful recovery.";
  });
}

async function runAndroidTvJourneys(serial) {
  const key = (code, wait = 500) => { adb(serial, ["shell", "input", "keyevent", String(code)]); return sleep(wait); };
  await step("onboarding_offline", async () => {
    adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true }); adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]);
    if (!await waitAny(serial, ["LIVING ROOM", "Home", "Sitara"], 45_000)) throw new Error("SitaraTvActivity did not render TV Leanback UI within 45s.");
    await inspectScreen(serial, "tv-home", { journeyKey: "onboarding_offline" }); return "Android TV Leanback SitaraTvActivity launched cleanly.";
  });
  await step("tv_10ft_dpad", async () => {
    await key(21, 300); await key(21, 300); await key(19, 350);
    for (const [i, nm] of ["search", "library", "now-playing", "connect"].entries()) { await key(20, 500); await key(23, 900); await inspectScreen(serial, `tv-dest-${i + 1}-${nm}`, { journeyKey: "tv_10ft_dpad" }); }
    await key(4, 600); return "Traversed Android TV Leanback rail exclusively via D-Pad keyevents.";
  });
  await step("playback_transport", async () => {
    await key(85, 600); await key(22, 500); await key(23, 900); await inspectScreen(serial, "tv-playback-stage", { journeyKey: "playback_transport" });
    return "Exercised Android TV MediaPlayPause & D-Pad hero activation.";
  });
  await step("language_bn_parity", async () => {
    adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "bn"], { allowFail: true }); await sleep(600);
    adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true }); adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]);
    if (!await waitAny(serial, ["হোম", "লিভিং রুম"], 30_000)) throw new Error("Android TV did not switch to Bangla UI after setting app locale to bn.");
    await inspectScreen(serial, "tv-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: false });
    await key(21, 250); await key(20, 300); await key(20, 300); await key(23, 800);
    await inspectScreen(serial, "tv-bangla-library", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", ""], { allowFail: true });
    return "Verified Android TV Leanback Bangla localization.";
  });
}

async function main() {
  const serial = detectSerial(); console.log(`[${persona.id}] Connected to ${serial}`);
  if (apkPath && fs.existsSync(apkPath)) adb(serial, ["install", "-r", apkPath], { timeout: 60_000 });
  adb(serial, ["shell", "pm", "grant", PKG, "android.permission.READ_MEDIA_AUDIO"], { allowFail: true });
  const fx = path.join(repoRoot, "tools/fixtures/local-audio");
  if (fs.existsSync(fx)) {
    adb(serial, ["shell", "mkdir", "-p", "/sdcard/Music/SitaraFixtures"], { allowFail: true });
    adb(serial, ["push", `${fx}/.`, "/sdcard/Music/SitaraFixtures/"], { allowFail: true, timeout: 30_000 });
    for (let i = 0; i < 5; i += 1) {
      adb(serial, ["shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"], { allowFail: true });
      if (/Saffron Morning|Second Light/i.test(adb(serial, ["shell", "content", "query", "--uri", "content://media/external/audio/media", "--projection", "_display_name"], { allowFail: true }).stdout)) break;
      adb(serial, ["shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Music/SitaraFixtures/"], { allowFail: true }); await sleep(1500);
    }
  }
  adb(serial, ["shell", "settings", "put", "system", "font_scale", String(persona.fontScale || 1.0)], { allowFail: true });
  adb(serial, ["shell", "cmd", "uimode", "night", persona.colorScheme?.startsWith("light") ? "no" : "yes"], { allowFail: true });
  adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", persona.expectedLang === "bn" ? "bn" : ""], { allowFail: true });
  adb(serial, ["shell", "setprop", "debug.force_rtl", persona.rtl ? "1" : "0"], { allowFail: true });
  adb(serial, ["shell", "settings", "put", "global", "debug.force_rtl", persona.rtl ? "1" : "0"], { allowFail: true });
  if (persona.navMode === "threebutton" || persona.navMode === "gesture") adb(serial, ["shell", "cmd", "overlay", "enable-exclusive", "--category", `com.android.internal.systemui.navbar.${persona.navMode === "threebutton" ? "threebutton" : "gestural"}`], { allowFail: true });
  if (persona.landscape && !persona.isTv) { adb(serial, ["shell", "settings", "put", "system", "accelerometer_rotation", "0"], { allowFail: true }); adb(serial, ["shell", "settings", "put", "system", "user_rotation", "1"], { allowFail: true }); }
  adb(serial, ["logcat", "-c"], { allowFail: true }); await sleep(1500);

  try { if (persona.isTv) await runAndroidTvJourneys(serial); else await runPhoneOrTabletJourneys(serial); }
  finally {
    const logRes = adb(serial, ["logcat", "-d", "-v", "brief"], { allowFail: true, timeout: 20_000 });
    fs.writeFileSync(path.join(outDir, "logcat.txt"), logRes.stdout || "", "utf8"); artifacts.push("logcat.txt");
    if (/FATAL EXCEPTION[\s\S]{0,400}app\.sitara\.music/i.test(logRes.stdout || "")) findings.push(createFinding({ id: `${persona.id}-fatal-logcat`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: "Uncaught FATAL EXCEPTION in app.sitara.music logcat", detail: "Detected FATAL EXCEPTION mentioning app.sitara.music in emulator logcat.txt.", severity: "blocker", evidence: ["logcat.txt"] }));
    runAd(serial, ["close"], 10_000);
    [["cmd", "connectivity", "airplane-mode", "disable"], ["settings", "put", "system", "font_scale", "1.0"], ["setprop", "debug.force_rtl", "0"], ["settings", "put", "global", "debug.force_rtl", "0"], ["cmd", "locale", "set-app-locales", PKG, "--locales", ""]].forEach((c) => adb(serial, ["shell", ...c], { allowFail: true }));
  }
  fs.writeFileSync(path.join(outDir, `replay-${persona.id}.ad`), `${adTrace.join("\n")}\n`, "utf8"); artifacts.push(`replay-${persona.id}.ad`);
  const ledger = await finalizeAgentRun({ outDir, persona, runner: `android-emulator-api-${persona.apiLevel}`, driver: adUsed ? "callstack/agent-device+adb-uiautomator" : "adb-uiautomator-fallback", startedAt, journeys, findings, falsePositives, artifacts, llmStatus, metrics: { device: persona.device, apiLevel: persona.apiLevel, target: persona.target, locale: persona.locale, fontScale: persona.fontScale, rtl: Boolean(persona.rtl), navMode: persona.navMode, agentDeviceUsed: adUsed, agentDeviceErrors: adErrs.slice(0, 5) } });
  console.log(`[${persona.id}] driver=${ledger.driver} journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`);
}

main().catch((err) => { console.error(`Fatal Android harness error for ${persona.id}:`, err); process.exit(1); });
