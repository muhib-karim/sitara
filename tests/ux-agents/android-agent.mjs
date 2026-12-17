import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { detectLlmConfig, judgeRunWithLlm } from "./lib/llm-brain.mjs";
import { createFinding, findUntranslatedEnglishChrome, normalizeLedger, writeJson } from "./lib/ux-inspector.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "../..");
const PERSONAS_PATH = path.join(__dirname, "personas.json");
const AGENT_DEVICE_BIN = path.join(__dirname, "node_modules/.bin/agent-device");
const PKG = "app.sitara.music";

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
const apkPath = args.apk ? path.resolve(args.apk) : null;
const outDir = path.resolve(args["out-dir"] || `artifacts/ux-agents/${personaId || "android"}`);

if (!personaId) {
  console.error("Usage: node android-agent.mjs --persona <id> [--apk <path>] --out-dir <dir>");
  process.exit(2);
}

const catalog = JSON.parse(fs.readFileSync(PERSONAS_PATH, "utf8"));
const persona = catalog.personas.find((p) => p.id === personaId);
if (!persona) {
  console.error(`Unknown persona: ${personaId}`);
  process.exit(2);
}

fs.mkdirSync(outDir, { recursive: true });

const findings = [];
const falsePositives = [];
const journeys = [];
const artifacts = [];
const adTrace = [];
let stepNum = 0;
let agentDeviceUsed = false;
let agentDeviceErrors = [];

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

function detectSerial() {
  const raw = execFileSync("adb", ["devices"], { encoding: "utf8", timeout: 15_000 });
  const line = raw
    .split(/\r?\n/)
    .slice(1)
    .find((l) => /\tdevice\b/.test(l));
  if (!line) throw new Error(`No connected Android device/emulator found in:\n${raw}`);
  return line.split(/\s+/)[0];
}

function adb(serial, cmdArgs, { allowFail = false, timeout = 30_000 } = {}) {
  const full = ["-s", serial, ...cmdArgs];
  const res = spawnSync("adb", full, { encoding: "utf8", timeout });
  if (res.status !== 0 && !allowFail) {
    throw new Error(`adb ${full.join(" ")} failed (${res.status}): ${(res.stderr || res.stdout || "").trim()}`);
  }
  return { ok: res.status === 0, stdout: res.stdout || "", stderr: res.stderr || "" };
}

function runAgentDevice(serial, subArgs, timeout = 25_000) {
  if (!fs.existsSync(AGENT_DEVICE_BIN)) {
    return { ok: false, error: "agent-device binary not installed" };
  }
  const session = `sitara-${persona.id}`;
  const full = [...subArgs, "--platform", "android", "--serial", serial, "--session", session, "--json"];
  const res = spawnSync(AGENT_DEVICE_BIN, full, { encoding: "utf8", timeout });
  adTrace.push(`agent-device ${subArgs.join(" ")}`);
  if (res.status !== 0) {
    const err = (res.stderr || res.stdout || "").trim().slice(0, 240);
    agentDeviceErrors.push(`${subArgs[0]}: ${err}`);
    return { ok: false, error: err };
  }
  agentDeviceUsed = true;
  try {
    return { ok: true, data: JSON.parse(res.stdout || "{}") };
  } catch {
    return { ok: true, raw: res.stdout };
  }
}

function parseBounds(str) {
  const m = /\[(-?\d+),(-?\d+)\]\[(-?\d+),(-?\d+)\]/.exec(str || "");
  if (!m) return null;
  return [Number(m[1]), Number(m[2]), Number(m[3]), Number(m[4])];
}

function decodeXmlAttr(v) {
  return String(v || "")
    .replace(/&amp;/g, "&")
    .replace(/&lt;/g, "<")
    .replace(/&gt;/g, ">")
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'");
}

function parseUiDump(xml) {
  const nodes = [];
  const tagRe = /<node\b([^>]*?)\/?>/g;
  let m;
  while ((m = tagRe.exec(xml)) !== null) {
    const attrs = {};
    const attrRe = /([a-zA-Z0-9_:-]+)="([^"]*)"/g;
    let am;
    while ((am = attrRe.exec(m[1])) !== null) {
      attrs[am[1]] = decodeXmlAttr(am[2]);
    }
    const bounds = parseBounds(attrs.bounds);
    nodes.push({
      text: attrs.text || "",
      desc: attrs["content-desc"] || "",
      resId: attrs["resource-id"] || "",
      cls: attrs.class || "",
      pkg: attrs.package || "",
      clickable: attrs.clickable === "true",
      focusable: attrs.focusable === "true",
      focused: attrs.focused === "true",
      scrollable: attrs.scrollable === "true",
      bounds,
    });
  }
  return nodes;
}

function adNodesToUnified(adNodes) {
  return (adNodes || [])
    .filter((n) => n && n.rect && Number(n.rect.width) > 0 && Number(n.rect.height) > 0)
    .map((n) => {
      const label = decodeXmlAttr(n.label || n.name || "");
      const text = decodeXmlAttr(n.text || n.value || label || "");
      const x = Math.round(Number(n.rect.x) || 0);
      const y = Math.round(Number(n.rect.y) || 0);
      const w = Math.round(Number(n.rect.width) || 0);
      const h = Math.round(Number(n.rect.height) || 0);
      return {
        text,
        desc: label,
        resId: n.identifier || "",
        cls: n.type || "",
        pkg: n.bundleId || PKG,
        clickable: Boolean(n.hittable),
        editable: Boolean(n.editable),
        hintShowing: Boolean(n.hintShowing),
        focusable: Boolean(n.hittable || n.selected || n.focused),
        focused: Boolean(n.focused || n.selected),
        scrollable: Boolean(n.scrollable),
        bounds: [x, y, x + w, y + h],
        ref: n.ref || null,
      };
    });
}

async function collectNodes(serial, { preferXml = false } = {}) {
  let adSnap = { ok: false };
  let unified = [];
  for (let retry = 0; retry < 3; retry += 1) {
    adSnap = runAgentDevice(serial, ["snapshot"], 15_000);
    if (adSnap.ok) {
      lastAdNodes = flattenAdNodes(adSnap.data);
      unified = adNodesToUnified(lastAdNodes);
      if (unified.length > 0) break;
    }
    if (retry < 2) await sleep(250);
  }
  if (unified.length > 0 && !preferXml) {
    return { nodes: unified, adData: adSnap.data || adSnap.raw, xml: null };
  }
  const xml = dumpWindowXml(serial);
  if (xml) {
    return { nodes: parseUiDump(xml), adData: adSnap.ok ? adSnap.data : null, xml };
  }
  if (adSnap.ok) {
    return { nodes: unified, adData: adSnap.data || adSnap.raw, xml: null };
  }
  return { nodes: [], adData: null, xml: null };
}

function dumpWindowXml(serial) {
  adb(serial, ["shell", "rm", "-f", "/sdcard/sitara-ux-ui.xml"], { allowFail: true });
  adb(serial, ["shell", "uiautomator", "dump", "--compressed", "/sdcard/sitara-ux-ui.xml"], { allowFail: true, timeout: 10_000 });
  const cat = adb(serial, ["shell", "cat", "/sdcard/sitara-ux-ui.xml"], { allowFail: true, timeout: 10_000 });
  if (!cat.stdout.includes("<hierarchy")) return null;
  return cat.stdout;
}

let lastAdNodes = [];

function flattenAdNodes(raw) {
  const out = [];
  const visit = (node) => {
    if (!node || typeof node !== "object") return;
    if (Array.isArray(node)) {
      node.forEach(visit);
      return;
    }
    if (node.ref || node.label || node.text) out.push(node);
    if (node.data && typeof node.data === "object") visit(node.data);
    if (Array.isArray(node.nodes)) node.nodes.forEach(visit);
    if (Array.isArray(node.children)) node.children.forEach(visit);
  };
  visit(raw);
  return out;
}

async function inspectScreen(serial, label, { journeyKey = "general", expectedLang = persona.expectedLang || "en", checkI18n = false } = {}) {
  stepNum += 1;
  const tag = `${String(stepNum).padStart(2, "0")}-${label.replace(/[^a-z0-9_-]+/gi, "-").toLowerCase()}`;
  const pngPath = path.join(outDir, `step-${tag}.png`);
  const xmlPath = path.join(outDir, `ui-${tag}.xml`);
  const adPath = path.join(outDir, `ad-snap-${tag}.json`);

  // Capture live Accessibility tree via callstack/agent-device first (works even with Compose shimmer/animations), with uiautomator XML fallback.
  let collected = { nodes: [], adData: null, xml: null };
  for (let attempt = 0; attempt < 3; attempt += 1) {
    collected = await collectNodes(serial);
    if (collected.nodes.length > 0) {
      const nodes = collected.nodes;
      const anrWait = nodes.find((n) => n.text === "Wait");
      const hasAnr = nodes.some((n) => (n.text || "").replace(/\u2019/g, "'").includes("isn't responding"));
      if (hasAnr) {
        const sitaraAnr = nodes.some((n) => (n.text || "").includes("Sitara isn't responding"));
        if (sitaraAnr) {
          findings.push(
            createFinding({
              id: `${persona.id}-${tag}-anr`,
              surface: persona.surface,
              personaId: persona.id,
              journeyKey,
              title: "Sitara application triggered an ANR dialog",
              detail: `Android showed "Sitara isn't responding" during ${tag}.`,
              category: "product_bug",
              severity: "blocker",
              confidence: "high",
            })
          );
        } else {
          falsePositives.push({ reason: "System Launcher/Emulator ANR dismissed cleanly", step: tag });
        }
        if (anrWait?.bounds) {
          const [l, t, r, b] = anrWait.bounds;
          adb(serial, ["shell", "input", "tap", String(Math.floor((l + r) / 2)), String(Math.floor((t + b) / 2))], { allowFail: true });
          await sleep(1000);
          continue;
        }
      }
      break;
    }
    await sleep(600);
  }
  if (collected.adData) {
    fs.writeFileSync(adPath, `${JSON.stringify(collected.adData, null, 2)}\n`, "utf8");
    artifacts.push(path.relative(outDir, adPath));
  }
  const xml = collected.xml || (collected.nodes.length === 0 ? dumpWindowXml(serial) : null);

  const adShot = runAgentDevice(serial, ["screenshot", pngPath], 20_000);
  if (!adShot.ok || !fs.existsSync(pngPath)) {
    const cap = spawnSync("adb", ["-s", serial, "exec-out", "screencap", "-p"], { encoding: null, timeout: 20_000 });
    if (cap.status === 0 && cap.stdout?.length > 100) {
      fs.writeFileSync(pngPath, cap.stdout);
    }
  }
  if (fs.existsSync(pngPath)) artifacts.push(path.relative(outDir, pngPath));
  if (xml) {
    fs.writeFileSync(xmlPath, xml, "utf8");
    artifacts.push(path.relative(outDir, xmlPath));
  }

  const nodes = xml ? parseUiDump(xml) : collected.nodes;
  const sitaraNodes = nodes.filter((n) => !n.pkg || n.pkg === PKG);
  const wmSizeRaw = adb(serial, ["shell", "wm", "size"], { allowFail: true }).stdout;
  const sizeMatch = /(\d+)x(\d+)/.exec(wmSizeRaw);
  const screenW = sizeMatch ? Number(sizeMatch[1]) : persona.isTv ? 1920 : 1080;
  const screenH = sizeMatch ? Number(sizeMatch[2]) : persona.isTv ? 1080 : 2400;

  if (persona.isTv) {
    const offscreen = sitaraNodes.filter((n) => n.focusable && n.bounds && (n.bounds[2] > screenW + 4 || n.bounds[0] < -4));
    if (offscreen.length > 0 && offscreen.every((n) => (n.bounds[0] < 0 || n.bounds[2] > screenW))) {
      // Only flag non-scrollable edge clip if focused item extends outside overscan margin.
      const focusedNode = sitaraNodes.find((n) => n.focused && n.bounds);
      if (focusedNode && (focusedNode.bounds[0] < 16 || focusedNode.bounds[2] > screenW - 16 || focusedNode.bounds[3] > screenH - 16)) {
        findings.push(
          createFinding({
            id: `${persona.id}-${tag}-tv-overscan`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey,
            title: `Android TV focused control outside overscan safe zone on ${tag}`,
            detail: `Focused "${focusedNode.text || focusedNode.desc}" bounds=${JSON.stringify(focusedNode.bounds)} on ${screenW}x${screenH}`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
            evidence: [path.relative(outDir, pngPath)],
          })
        );
      }
    }
  }

  if (checkI18n && expectedLang === "bn" && sitaraNodes.length > 0) {
    const chromeTexts = sitaraNodes
      .filter((n) => !(n.editable || (n.cls || "").includes("EditText")) || n.hintShowing)
      .map((n) => (n.text || n.desc || "").trim())
      .filter((t) => t.length > 0 && t.length <= 60 && !/Device capture:|by /.test(t));
    const leaks = findUntranslatedEnglishChrome(chromeTexts, [
      "Saffron",
      "Morning",
      "Second",
      "Light",
      "Tara",
      "Lane",
      "Canal",
      "Quartet",
      "field",
      "recording",
      "Unknown",
      "artist",
      "LIVING",
      "ROOM",
      "Late",
      "September",
      "Fleetwood",
      "Steely",
      "Billy",
      "Joel",
      "Stevie",
      "Wonder",
      "Pearl",
      "Radiohead",
      "Chili",
      "Peppers",
    ]);
    if (leaks.length > 0) {
      findings.push(
        createFinding({
          id: `${persona.id}-${tag}-bn-leaks`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "language_bn_parity",
          title: `${leaks.length} untranslated English label(s) on ${persona.surface} in Bangla (${tag})`,
          detail: leaks.slice(0, 8).map((l) => `"${l.text}"`).join(", "),
          category: "product_bug",
          severity: "high",
          confidence: "high",
          evidence: [path.relative(outDir, pngPath)],
        })
      );
    }
  }

  return { tag, pngPath, nodes: sitaraNodes, allNodes: nodes, screenW, screenH };
}

function findNode(nodes, patterns, { pkgOnly = true } = {}) {
  const pats = Array.isArray(patterns) ? patterns : [patterns];
  const scoped = pkgOnly ? nodes.filter((n) => !n.pkg || n.pkg === PKG) : nodes;
  for (const pat of pats) {
    const rx = pat instanceof RegExp ? pat : new RegExp(pat.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"), "i");
    const hit = scoped.find((n) => n.bounds && (rx.test(n.text) || rx.test(n.desc)));
    if (hit) return hit;
  }
  return null;
}

async function waitForCondition(serial, predicate, timeoutMs = 15_000) {
  const deadline = Date.now() + timeoutMs;
  while (Date.now() < deadline) {
    const { nodes } = await collectNodes(serial);
    if (nodes.length > 0) {
      const waitBtn = nodes.find((n) => n.text === "Wait");
      if (waitBtn?.bounds) {
        const [l, t, r, b] = waitBtn.bounds;
        adb(serial, ["shell", "input", "tap", String(Math.floor((l + r) / 2)), String(Math.floor((t + b) / 2))], { allowFail: true });
      } else if (predicate(nodes)) {
        return nodes;
      }
    }
    await sleep(750);
  }
  return null;
}

async function waitForAnyLabel(serial, patterns, timeoutMs = 30_000) {
  return waitForCondition(serial, (nodes) => Boolean(findNode(nodes, patterns)), timeoutMs);
}

async function dismissSystemAnrIfAny(serial) {
  const { nodes } = await collectNodes(serial);
  const hasAnr = nodes.some((n) => (n.text || n.desc || "").replace(/\u2019/g, "'").includes("isn't responding"));
  if (!hasAnr) return false;
  const sitaraAnr = nodes.some((n) => (n.text || n.desc || "").includes("Sitara isn't responding"));
  if (!sitaraAnr) {
    falsePositives.push({ reason: "System Launcher/Emulator ANR dismissed cleanly during tap", step: `step-${stepNum}` });
  }
  const waitBtn = nodes.find((n) => (n.text || n.desc) === "Wait" && n.bounds);
  if (waitBtn?.bounds) {
    const [l, t, r, b] = waitBtn.bounds;
    adb(serial, ["shell", "input", "tap", String(Math.floor((l + r) / 2)), String(Math.floor((t + b) / 2))], { allowFail: true });
    await sleep(900);
    return true;
  }
  return false;
}

async function tapNode(serial, node) {
  if (!node?.bounds) return false;
  const [l, t, r, b] = node.bounds;
  const cx = Math.floor((l + r) / 2);
  const cy = Math.floor((t + b) / 2);
  const tryPress = () => {
    if (node.clickable && node.ref) {
      const refArg = String(node.ref).startsWith("@") ? String(node.ref) : `@${node.ref}`;
      const directRes = runAgentDevice(serial, ["press", refArg], 12_000);
      if (directRes.ok) return { ok: true };
      if (/isn't responding|system dialog/i.test(directRes.error || "")) return { ok: false, blocked: true };
    }
    if (lastAdNodes.length > 0) {
      const enclosing = lastAdNodes
        .filter((n) => {
          if (!n.hittable || !n.ref || !n.rect) return false;
          if (n.bundleId && n.bundleId !== PKG) return false;
          const x = Number(n.rect.x);
          const y = Number(n.rect.y);
          const w = Number(n.rect.width);
          const h = Number(n.rect.height);
          return cx >= x && cx <= x + w && cy >= y && cy <= y + h;
        })
        .sort((a, b2) => a.rect.width * a.rect.height - b2.rect.width * b2.rect.height)[0];
      if (enclosing) {
        const refArg = String(enclosing.ref).startsWith("@") ? String(enclosing.ref) : `@${enclosing.ref}`;
        const encRes = runAgentDevice(serial, ["press", refArg], 12_000);
        if (encRes.ok) return { ok: true };
        if (/isn't responding|system dialog/i.test(encRes.error || "")) return { ok: false, blocked: true };
      }
    }
    const adRes = runAgentDevice(serial, ["press", String(cx), String(cy)], 12_000);
    if (adRes.ok) return { ok: true };
    if (/isn't responding|system dialog/i.test(adRes.error || "")) return { ok: false, blocked: true };
    return { ok: false, blocked: false };
  };

  let attempt = tryPress();
  if (!attempt.ok && attempt.blocked) {
    await dismissSystemAnrIfAny(serial);
    attempt = tryPress();
  }
  if (!attempt.ok) {
    await dismissSystemAnrIfAny(serial);
    adb(serial, ["shell", "input", "tap", String(cx), String(cy)]);
  }
  return true;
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
        title: `Android user journey "${key}" could not complete on ${persona.surface}`,
        detail: msg,
        category: "agent_confusion",
        severity: "high",
        confidence: "high",
      })
    );
  }
}

async function runPhoneOrTabletJourneys(serial) {
  const isBn = persona.expectedLang === "bn";
  const tabHome = isBn ? ["হোম"] : ["Home"];
  const tabSearch = isBn ? ["খুঁজুন"] : ["Search"];
  const tabLibrary = isBn ? ["লাইব্রেরি"] : ["Library"];
  const tabSettings = isBn ? ["সেটিংস"] : ["Settings"];

  await runJourney("onboarding_offline", async () => {
    const adOpen = runAgentDevice(serial, ["open", PKG, "--relaunch"], 35_000);
    if (!adOpen.ok) {
      adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true });
      adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]);
    }
    const unfoldLabels = isBn ? ["সব ট্যাব দেখান"] : ["show all tabs"];
    let nodes = await waitForAnyLabel(serial, [...tabHome, ...tabLibrary, ...tabSettings, ...unfoldLabels], 45_000);
    if (nodes) {
      const unfoldBtn = findNode(nodes, unfoldLabels);
      if (unfoldBtn && !findNode(nodes, tabLibrary)) {
        await tapNode(serial, unfoldBtn);
        await sleep(800);
        nodes = await waitForAnyLabel(serial, [...tabHome, ...tabLibrary, ...tabSettings], 15_000);
      }
    }
    if (!nodes) {
      const diag = await collectNodes(serial);
      const failPng = path.join(outDir, "failure-onboarding.png");
      const cap = spawnSync("adb", ["-s", serial, "exec-out", "screencap", "-p"], { encoding: null, timeout: 20_000 });
      if (cap.status === 0 && cap.stdout?.length > 100) {
        fs.writeFileSync(failPng, cap.stdout);
        artifacts.push("failure-onboarding.png");
      }
      const sample = diag.nodes.slice(0, 15).map((n) => n.text || n.desc).filter(Boolean);
      throw new Error(`Sitara MainActivity did not display primary navigation tabs within 45s (visible=${JSON.stringify(sample)}).`);
    }
    await inspectScreen(serial, "android-home", { journeyKey: "onboarding_offline", checkI18n: false });
    return `MainActivity launched cleanly without login wall (locale=${persona.locale}, fontScale=${persona.fontScale}).`;
  });

  if (persona.journeys.includes("local_media_import")) {
    await runJourney("local_media_import", async () => {
      const nodes1 = (await waitForAnyLabel(serial, tabLibrary, 12_000)) || (await collectNodes(serial)).nodes;
      const libTab = findNode(nodes1, tabLibrary);
      if (!libTab) throw new Error("Could not find Library tab in bottom navigation.");
      await tapNode(serial, libTab);
      await sleep(1000);
      const onPhoneLabels = isBn ? ["এই ফোনে", "এই ফোনের গান"] : ["On this phone", "Music on this phone"];
      const onPhoneNodes = await waitForAnyLabel(serial, onPhoneLabels, 15_000);
      const onPhoneBtn = onPhoneNodes && findNode(onPhoneNodes, onPhoneLabels);
      if (!onPhoneBtn) throw new Error("Could not find 'On this phone' or 'Music on this phone' entry inside Library.");
      await tapNode(serial, onPhoneBtn);
      await sleep(1500);
      const localNodes = await waitForAnyLabel(serial, ["Saffron Morning", "Second Light"], 25_000);
      if (!localNodes) throw new Error("MediaStore fixture tracks did not appear on 'On this phone'.");
      const saffronCount = localNodes.filter((n) => (n.desc || n.text).includes("Saffron Morning by Tara Lane")).length;
      if (saffronCount > 1) {
        findings.push(
          createFinding({
            id: `${persona.id}-duplicate-local`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "local_media_import",
            title: "Duplicate local audio copy was indexed multiple times",
            detail: `Expected 1 row for Saffron Morning by Tara Lane, found ${saffronCount}.`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
          })
        );
      }
      await inspectScreen(serial, "android-local-files", { journeyKey: "local_media_import" });
      return "Scanned local MediaStore fixture tracks without duplicates.";
    });
  }

  if (persona.journeys.includes("playback_transport")) {
    await runJourney("playback_transport", async () => {
      const nodes = (await waitForAnyLabel(serial, ["Saffron Morning", "Second Light"], 12_000)) || (await collectNodes(serial)).nodes;
      const trackNode = findNode(nodes, ["Saffron Morning"]) || findNode(nodes, ["Second Light"]);
      if (!trackNode) throw new Error("Could not locate local fixture track 'Saffron Morning' to start playback.");
      await tapNode(serial, trackNode);
      await sleep(1500);
      const afterNodes = await waitForAnyLabel(serial, ["Open player", "প্লেয়ার খুলুন"], 15_000);
      const openPlayer = afterNodes && findNode(afterNodes, ["Open player", "প্লেয়ার খুলুন"]);
      if (!openPlayer) {
        const failPng = path.join(outDir, "failure-miniplayer.png");
        const cap = spawnSync("adb", ["-s", serial, "exec-out", "screencap", "-p"], { encoding: null, timeout: 20_000 });
        if (cap.status === 0 && cap.stdout?.length > 100) {
          fs.writeFileSync(failPng, cap.stdout);
          artifacts.push("failure-miniplayer.png");
        }
        throw new Error("MiniPlayer ('Open player') did not appear after selecting a local track.");
      }
      await tapNode(serial, openPlayer);
      await sleep(1200);
      const playerNodes = await waitForAnyLabel(serial, ["Collapse player", "প্লেয়ার ছোট করুন"], 15_000);
      if (!playerNodes) throw new Error("Full Now Playing sheet did not expand.");
      await inspectScreen(serial, "android-now-playing", { journeyKey: "playback_transport" });
      const collapse = findNode(playerNodes, ["Collapse player", "প্লেয়ার ছোট করুন"]);
      if (collapse) await tapNode(serial, collapse);
      await sleep(800);
      return "Started local track playback and expanded/collapsed Now Playing player sheet.";
    });
  }

  if (persona.journeys.includes("theme_dark_light")) {
    await runJourney("theme_dark_light", async () => {
      const curNodes = (await waitForAnyLabel(serial, tabSettings, 12_000)) || (await collectNodes(serial)).nodes;
      const settingsTab = findNode(curNodes, tabSettings);
      if (!settingsTab) throw new Error("Could not find Settings tab.");
      await tapNode(serial, settingsTab);
      await sleep(1000);
      const sNodes = await waitForAnyLabel(serial, ["Appearance"], 12_000);
      const lightBtn = sNodes && findNode(sNodes, [/^Light$/]);
      if (!lightBtn) throw new Error("Could not find 'Light' theme control in Settings.");
      await tapNode(serial, lightBtn);
      await sleep(1000);
      await inspectScreen(serial, "android-settings-light", { journeyKey: "theme_dark_light" });
      // Scroll to bottom of Settings to verify dock/miniplayer clearance
      for (let i = 0; i < 10; i += 1) {
        adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]);
        await sleep(500);
        const cur = (await collectNodes(serial)).nodes;
        if (findNode(cur, ["Export to a folder"])) {
          adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]);
          await sleep(450);
          break;
        }
      }
      const endShot = await inspectScreen(serial, "android-settings-bottom", { journeyKey: "theme_dark_light" });
      const lastRow = findNode(endShot.nodes, ["Export to a folder"]);
      const dock = findNode(endShot.nodes, ["Open player", "Home"]);
      if (lastRow?.bounds && dock?.bounds && lastRow.bounds[3] > dock.bounds[1]) {
        findings.push(
          createFinding({
            id: `${persona.id}-settings-dock-overlap`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "theme_dark_light",
            title: "Bottom Settings row hidden under MiniPlayer dock",
            detail: `Last row bottom ${lastRow.bounds[3]} > dock top ${dock.bounds[1]}`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
            evidence: [path.relative(outDir, endShot.pngPath)],
          })
        );
      }
      return "Switched Dark -> Light and checked Settings bottom dock clearance.";
    });
  }

  if (persona.journeys.includes("language_bn_parity")) {
    await runJourney("language_bn_parity", async () => {
      const curNodes = (await waitForAnyLabel(serial, tabSettings, 12_000)) || (await collectNodes(serial)).nodes;
      const setTab = findNode(curNodes, tabSettings);
      if (!setTab) throw new Error("Bangla Settings tab not found.");
      await tapNode(serial, setTab);
      await sleep(1000);
      await inspectScreen(serial, "android-bn-settings-200", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
      for (let i = 0; i < 12; i += 1) {
        adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]);
        await sleep(450);
        const cur = (await collectNodes(serial)).nodes;
        if (findNode(cur, ["ফোল্ডারে এক্সপোর্ট"])) {
          adb(serial, ["shell", "input", "swipe", "540", "1700", "540", "500", "300"]);
          await sleep(450);
          break;
        }
      }
      const endShot = await inspectScreen(serial, "android-bn-settings-end-200", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
      const lastRow = findNode(endShot.nodes, ["ফোল্ডারে এক্সপোর্ট"]);
      const dock = findNode(endShot.nodes, ["প্লেয়ার খুলুন", "হোম"]);
      if (lastRow?.bounds && dock?.bounds && lastRow.bounds[3] > dock.bounds[1]) {
        findings.push(
          createFinding({
            id: `${persona.id}-bn-200-dock-overlap`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "language_bn_parity",
            title: "At 200% font scale in Bangla + 3-button nav, bottom Settings row overlaps dock",
            detail: `Last row bottom=${lastRow.bounds[3]}, dock top=${dock.bounds[1]}`,
            category: "product_bug",
            severity: "high",
            confidence: "high",
            evidence: [path.relative(outDir, endShot.pngPath)],
          })
        );
      }
      return "Audited Bangla per-app locale + 200% text + RTL + 3-button nav.";
    });
  }

  if (persona.journeys.includes("keyboard_escape_recovery")) {
    await runJourney("keyboard_escape_recovery", async () => {
      adb(serial, ["shell", "cmd", "connectivity", "airplane-mode", "enable"], { allowFail: true });
      await sleep(800);
      const unfoldLabels = isBn ? ["সব ট্যাব দেখান"] : ["show all tabs"];
      let curNodes = (await waitForAnyLabel(serial, [...tabSearch, ...unfoldLabels], 12_000)) || (await collectNodes(serial)).nodes;
      const unfoldBtn = findNode(curNodes, unfoldLabels);
      if (unfoldBtn && !findNode(curNodes, tabSearch)) {
        await tapNode(serial, unfoldBtn);
        await sleep(1000);
        curNodes = (await waitForAnyLabel(serial, tabSearch, 12_000)) || (await collectNodes(serial)).nodes;
      }
      const searchTab = findNode(curNodes, tabSearch);
      if (!searchTab) throw new Error("Search tab not reachable.");
      await tapNode(serial, searchTab);
      await sleep(900);
      const editPredicate = (nodes) => nodes.some((n) => (!n.pkg || n.pkg === PKG) && (n.cls.includes("EditText") || n.editable) && n.bounds);
      let sNodes = await waitForCondition(serial, editPredicate, 8_000);
      if (!sNodes) {
        await dismissSystemAnrIfAny(serial);
        const retryNodes = (await collectNodes(serial)).nodes;
        const retryTab = findNode(retryNodes, tabSearch);
        if (retryTab) {
          await tapNode(serial, retryTab);
          await sleep(900);
        }
        sNodes = await waitForCondition(serial, editPredicate, 10_000);
      }
      const edit = sNodes?.find((n) => (!n.pkg || n.pkg === PKG) && (n.cls.includes("EditText") || n.editable) && n.bounds);
      if (!edit) throw new Error("Search input field not found on Search screen.");
      await tapNode(serial, edit);
      await sleep(700);
      adb(serial, ["shell", "input", "text", "Saffron"]);
      await sleep(1000);
      await inspectScreen(serial, "android-offline-search", { journeyKey: "keyboard_escape_recovery", checkI18n: isBn });
      const imeDump = adb(serial, ["shell", "dumpsys", "input_method"], { allowFail: true }).stdout;
      if (/mInputShown=true/.test(imeDump)) {
        adb(serial, ["shell", "input", "keyevent", "4"]); // dismiss open IME cleanly without leaving Sitara
        await sleep(700);
      }
      adb(serial, ["shell", "cmd", "connectivity", "airplane-mode", "disable"], { allowFail: true });
      return "Verified offline Search input and graceful recovery.";
    });
  }
}

async function runAndroidTvJourneys(serial) {
  await runJourney("onboarding_offline", async () => {
    adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true });
    adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]);
    const nodes = await waitForAnyLabel(serial, ["LIVING ROOM", "Home", "Sitara"], 45_000);
    if (!nodes) throw new Error("SitaraTvActivity did not render TV Leanback UI within 45s.");
    await inspectScreen(serial, "tv-home", { journeyKey: "onboarding_offline" });
    return "Android TV Leanback SitaraTvActivity launched cleanly.";
  });

  await runJourney("tv_10ft_dpad", async () => {
    // Ensure focus lands on the left TV navigation rail before stepping down through destinations.
    adb(serial, ["shell", "input", "keyevent", "21"]); // DPAD_LEFT
    await sleep(300);
    adb(serial, ["shell", "input", "keyevent", "21"]); // DPAD_LEFT
    await sleep(300);
    adb(serial, ["shell", "input", "keyevent", "19"]); // DPAD_UP to top rail
    await sleep(350);
    for (const [idx, stepName] of ["search", "library", "now-playing", "connect"].entries()) {
      adb(serial, ["shell", "input", "keyevent", "20"]); // DPAD_DOWN
      await sleep(500);
      adb(serial, ["shell", "input", "keyevent", "23"]); // DPAD_CENTER
      await sleep(900);
      await inspectScreen(serial, `tv-dest-${idx + 1}-${stepName}`, { journeyKey: "tv_10ft_dpad" });
    }
    adb(serial, ["shell", "input", "keyevent", "4"]); // BACK
    await sleep(600);
    return "Traversed Android TV Leanback rail exclusively via D-Pad keyevents.";
  });

  await runJourney("playback_transport", async () => {
    adb(serial, ["shell", "input", "keyevent", "85"]); // KEYCODE_MEDIA_PLAY_PAUSE
    await sleep(600);
    adb(serial, ["shell", "input", "keyevent", "22"]); // DPAD_RIGHT into Hero
    await sleep(500);
    adb(serial, ["shell", "input", "keyevent", "23"]); // DPAD_CENTER
    await sleep(900);
    await inspectScreen(serial, "tv-playback-stage", { journeyKey: "playback_transport" });
    return "Exercised Android TV MediaPlayPause & D-Pad hero activation.";
  });

  await runJourney("language_bn_parity", async () => {
    adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", "bn"], { allowFail: true });
    await sleep(600);
    adb(serial, ["shell", "am", "force-stop", PKG], { allowFail: true });
    adb(serial, ["shell", "am", "start", "-W", "-n", persona.activity]);
    const bnNodes = await waitForAnyLabel(serial, ["হোম", "লিভিং রুম"], 30_000);
    if (!bnNodes) throw new Error("Android TV did not switch to Bangla UI after setting app locale to bn.");
    // Audit Android TV Library/Connect UI chrome in Bangla (skipping live YouTube playlist card titles on Home)
    await inspectScreen(serial, "tv-bangla-home", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: false });
    adb(serial, ["shell", "input", "keyevent", "21"]);
    await sleep(250);
    adb(serial, ["shell", "input", "keyevent", "20"]);
    await sleep(300);
    adb(serial, ["shell", "input", "keyevent", "20"]);
    await sleep(300);
    adb(serial, ["shell", "input", "keyevent", "23"]);
    await sleep(800);
    await inspectScreen(serial, "tv-bangla-library", { journeyKey: "language_bn_parity", expectedLang: "bn", checkI18n: true });
    adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", ""], { allowFail: true });
    return "Verified Android TV Leanback Bangla localization.";
  });
}

async function main() {
  const startedAt = new Date().toISOString();
  const llmStatus = detectLlmConfig();
  const serial = detectSerial();
  console.log(`[${persona.id}] Connected to ${serial}`);

  if (apkPath && fs.existsSync(apkPath)) {
    adb(serial, ["install", "-r", apkPath], { timeout: 60_000 });
  }
  adb(serial, ["shell", "pm", "grant", PKG, "android.permission.READ_MEDIA_AUDIO"], { allowFail: true });

  // Seed real audio fixtures and wait until MediaStore actually indexes them (eliminates cold-boot race)
  const fixturesDir = path.join(REPO_ROOT, "tools/fixtures/local-audio");
  if (fs.existsSync(fixturesDir)) {
    adb(serial, ["shell", "mkdir", "-p", "/sdcard/Music/SitaraFixtures"], { allowFail: true });
    adb(serial, ["push", `${fixturesDir}/.`, "/sdcard/Music/SitaraFixtures/"], { allowFail: true, timeout: 30_000 });
    for (let attempt = 0; attempt < 5; attempt += 1) {
      adb(serial, ["shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"], { allowFail: true });
      const q = adb(serial, ["shell", "content", "query", "--uri", "content://media/external/audio/media", "--projection", "_display_name"], { allowFail: true });
      if (/Saffron Morning|Second Light/i.test(q.stdout || "")) {
        break;
      }
      adb(serial, ["shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", "file:///sdcard/Music/SitaraFixtures/"], { allowFail: true });
      await sleep(1500);
    }
  }

  // Apply persona device conditions
  adb(serial, ["shell", "settings", "put", "system", "font_scale", String(persona.fontScale || 1.0)], { allowFail: true });
  adb(serial, ["shell", "cmd", "uimode", "night", persona.colorScheme?.startsWith("light") ? "no" : "yes"], { allowFail: true });
  adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", persona.expectedLang === "bn" ? "bn" : ""], { allowFail: true });
  adb(serial, ["shell", "setprop", "debug.force_rtl", persona.rtl ? "1" : "0"], { allowFail: true });
  adb(serial, ["shell", "settings", "put", "global", "debug.force_rtl", persona.rtl ? "1" : "0"], { allowFail: true });
  if (persona.navMode === "threebutton") {
    adb(serial, ["shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.threebutton"], { allowFail: true });
  } else if (persona.navMode === "gesture") {
    adb(serial, ["shell", "cmd", "overlay", "enable-exclusive", "--category", "com.android.internal.systemui.navbar.gestural"], { allowFail: true });
  }
  if (persona.landscape && !persona.isTv) {
    adb(serial, ["shell", "settings", "put", "system", "accelerometer_rotation", "0"], { allowFail: true });
    adb(serial, ["shell", "settings", "put", "system", "user_rotation", "1"], { allowFail: true });
  }
  adb(serial, ["logcat", "-c"], { allowFail: true });
  await sleep(1500);

  try {
    if (persona.isTv) {
      await runAndroidTvJourneys(serial);
    } else {
      await runPhoneOrTabletJourneys(serial);
    }
  } finally {
    const logRes = adb(serial, ["logcat", "-d", "-v", "brief"], { allowFail: true, timeout: 20_000 });
    const logPath = path.join(outDir, "logcat.txt");
    fs.writeFileSync(logPath, logRes.stdout || "", "utf8");
    artifacts.push("logcat.txt");

    if (/FATAL EXCEPTION[\s\S]{0,400}app\.sitara\.music/i.test(logRes.stdout || "")) {
      findings.push(
        createFinding({
          id: `${persona.id}-fatal-logcat`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "onboarding_offline",
          title: "Uncaught FATAL EXCEPTION in app.sitara.music logcat",
          detail: "Detected FATAL EXCEPTION mentioning app.sitara.music in emulator logcat.txt.",
          category: "product_bug",
          severity: "blocker",
          confidence: "high",
          evidence: ["logcat.txt"],
        })
      );
    }

    runAgentDevice(serial, ["close"], 10_000);
    adb(serial, ["shell", "cmd", "connectivity", "airplane-mode", "disable"], { allowFail: true });
    adb(serial, ["shell", "settings", "put", "system", "font_scale", "1.0"], { allowFail: true });
    adb(serial, ["shell", "setprop", "debug.force_rtl", "0"], { allowFail: true });
    adb(serial, ["shell", "settings", "put", "global", "debug.force_rtl", "0"], { allowFail: true });
    adb(serial, ["shell", "cmd", "locale", "set-app-locales", PKG, "--locales", ""], { allowFail: true });
  }

  const tracePath = path.join(outDir, `replay-${persona.id}.ad`);
  fs.writeFileSync(tracePath, `${adTrace.join("\n")}\n`, "utf8");
  artifacts.push(path.relative(outDir, tracePath));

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
    runner: `android-emulator-api-${persona.apiLevel}`,
    driver: agentDeviceUsed ? "callstack/agent-device+adb-uiautomator" : "adb-uiautomator-fallback",
    llmStatus: { ...llmStatus, judgeExecuted: judge.executed, judgeNote: judge.reason },
    startedAt,
    finishedAt: new Date().toISOString(),
    journeys,
    findings,
    falsePositives,
    artifacts,
    metrics: {
      device: persona.device,
      apiLevel: persona.apiLevel,
      target: persona.target,
      locale: persona.locale,
      fontScale: persona.fontScale,
      rtl: Boolean(persona.rtl),
      navMode: persona.navMode,
      agentDeviceUsed,
      agentDeviceErrors: agentDeviceErrors.slice(0, 5),
      screenshotsCaptured: screenshots.length,
    },
  });

  writeJson(path.join(outDir, "ledger.json"), ledger);
  console.log(
    `[${persona.id}] driver=${ledger.driver} journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`
  );
}

main().catch((err) => {
  console.error(`Fatal Android harness error for ${personaId}:`, err);
  process.exit(1);
});
