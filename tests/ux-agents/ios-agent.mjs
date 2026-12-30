import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { createFinding, finalizeAgentRun, findUntranslatedEnglishChrome, loadPersonaContext } from "./lib/ux-inspector.mjs";

const { repoRoot, persona, outDir, startedAt, llmStatus } = loadPersonaContext(import.meta.url, "Usage: node ios-agent.mjs --persona <id> --out-dir <dir>");
const IOS_DIR = path.join(repoRoot, "ios"), XCODEPROJ = path.join(IOS_DIR, "Sitara.xcodeproj"), findings = [], artifacts = [];
const TRACK_CONTENT_ALLOW = [
  "After", "Rain", "Canal", "Quartet", "Late", "September", "Srabon", "Ensemble", "Padma", "Tapes", "Noor", "Old", "City", "Courtyard",
  "Haru", "Takahashi", "Chuo", "Line", "Studies", "Minho", "Park", "Taebaek", "Ridge", "Elena", "Voronova", "Baltic", "Horizon", "Analog",
  "Tape", "Study", "Klaus", "Richter", "Frankfurt", "Works", "Glass", "Pavilion", "Claire", "Delacroix", "Pavillon", "Verre", "Saltwater",
  "Radio", "Tide", "Copper", "North", "Atlantic", "Cedar", "Brass", "Kamal", "Strings", "Acoustic", "Sessions", "English", "v7.0.0", "v8.0.0", "v8.1.0", "v8.1.1",
  "GPL", "GPL-3.0", "GNU", "Rust", "Core", "Barshar", "Chithi",
];

function discoverSimulator(family) {
  let sdkMajor = "";
  try { sdkMajor = execFileSync("xcrun", ["--sdk", "iphonesimulator", "--show-sdk-version"], { encoding: "utf8", timeout: 60_000 }).trim().split(".")[0] || ""; } catch {}
  const parsed = JSON.parse(execFileSync("xcrun", ["simctl", "list", "devices", "available", "-j"], { encoding: "utf8", timeout: 120_000 }));
  const needle = String(family || "iPhone").toLowerCase(), candidates = [];
  for (const [runtime, devs] of Object.entries(parsed.devices || {})) {
    if (!runtime.includes("iOS")) continue;
    for (const d of devs) {
      if (d.isAvailable && String(d.name || "").toLowerCase().includes(needle)) {
        candidates.push({ runtime, matchesSdk: Boolean(sdkMajor && runtime.includes(`iOS-${sdkMajor}-`)), isBooted: d.state === "Booted", name: String(d.name), udid: d.udid, state: d.state, isPro: /\bPro\b/i.test(d.name) });
      }
    }
  }
  if (!candidates.length) throw new Error(`No available iOS simulator matching "${family}" found.`);
  candidates.sort((a, b) => Number(b.matchesSdk) - Number(a.matchesSdk) || Number(b.isBooted) - Number(a.isBooted) || b.runtime.localeCompare(a.runtime) || Number(b.isPro) - Number(a.isPro) || b.name.localeCompare(a.name));
  return candidates[0];
}

function ensureReady(sim) {
  if (sim.state !== "Booted") spawnSync("xcrun", ["simctl", "boot", sim.udid], { encoding: "utf8", timeout: 180_000 });
  spawnSync("xcrun", ["simctl", "bootstatus", sim.udid, "-b"], { encoding: "utf8", timeout: 300_000 });
  if (!fs.existsSync(path.join(IOS_DIR, "Frameworks/SitaraCore.xcframework")) && fs.existsSync(path.join(IOS_DIR, "scripts/build-rust-xcframework.sh"))) {
    const r = spawnSync("bash", [path.join(IOS_DIR, "scripts/build-rust-xcframework.sh")], { cwd: repoRoot, encoding: "utf8", timeout: 600_000 });
    if (r.status !== 0) throw new Error(`Failed building SitaraCore.xcframework: ${(r.stderr || r.stdout || "").slice(-800)}`);
  }
  if (!fs.existsSync(XCODEPROJ)) {
    const yml = path.join(IOS_DIR, "project.yml");
    if (!fs.existsSync(yml)) throw new Error(`Missing ${yml}`);
    const g = spawnSync("xcodegen", ["generate", "--spec", yml], { cwd: repoRoot, encoding: "utf8", timeout: 60_000 });
    if (g.status !== 0) throw new Error(`xcodegen generate failed: ${(g.stderr || g.stdout || "").slice(-800)}`);
  }
}

const walkTree = (node, pred, out = []) => {
  if (!node || typeof node !== "object") return out;
  if (Array.isArray(node)) { node.forEach((x) => walkTree(x, pred, out)); return out; }
  pred(node, out);
  Object.values(node).forEach((v) => { if (v && typeof v === "object") walkTree(v, pred, out); });
  return out;
};

function extractAttachments(xcresultPath, targetDir) {
  const names = [];
  if (!fs.existsSync(xcresultPath)) return names;
  const modDir = path.join(targetDir, "_xcattachments");
  fs.rmSync(modDir, { recursive: true, force: true }); fs.mkdirSync(modDir, { recursive: true });
  const mod = spawnSync("xcrun", ["xcresulttool", "export", "attachments", "--path", xcresultPath, "--output-path", modDir], { encoding: "utf8", timeout: 120_000 });
  if (mod.status === 0 && fs.existsSync(path.join(modDir, "manifest.json"))) {
    try {
      const m = JSON.parse(fs.readFileSync(path.join(modDir, "manifest.json"), "utf8"));
      for (const grp of Array.isArray(m) ? m : [m]) {
        for (const att of grp.attachments || []) {
          const sp = att.exportedFileName && path.join(modDir, att.exportedFileName);
          if (!sp || !fs.existsSync(sp)) continue;
          let sn = path.basename(att.suggestedHumanReadableName || att.exportedFileName).replace(/(?:_[0-9A-F-]{8,})?(?:_\d+)?(?=\.[a-z0-9]+$)/i, "").replace(/_\d+(?=\.[a-z0-9]+$)/i, "");
          if (/^ios-ux-evidence/i.test(sn) && sn.endsWith(".json")) sn = "ios-ux-evidence.json";
          if (/^(step-.*\.png|ios-ux-evidence\.json)$/i.test(sn)) { fs.copyFileSync(sp, path.join(targetDir, sn)); names.push(sn); }
        }
      }
    } catch {}
    fs.rmSync(modDir, { recursive: true, force: true });
    if (names.length) return [...new Set(names)];
  }
  fs.rmSync(modDir, { recursive: true, force: true });
  for (const extra of [["--legacy"], []]) {
    const r = spawnSync("xcrun", ["xcresulttool", "get", ...extra, "--format", "json", "--path", xcresultPath], { encoding: "utf8", timeout: 60_000, maxBuffer: 25 * 1024 * 1024 });
    if (r.status !== 0 || !r.stdout) continue;
    let rj; try { rj = JSON.parse(r.stdout); } catch { continue; }
    const payloads = [];
    for (const tid of walkTree(rj, (n, o) => { if (n.testsRef?.id?._value) o.push(n.testsRef.id._value); })) {
      const sr = spawnSync("xcrun", ["xcresulttool", "get", ...extra, "--format", "json", "--path", xcresultPath, "--id", tid], { encoding: "utf8", timeout: 60_000, maxBuffer: 25 * 1024 * 1024 });
      if (sr.status === 0 && sr.stdout) try { walkTree(JSON.parse(sr.stdout), (n, o) => { const nm = n.name?._value || n.name, id = n.payloadRef?.id?._value || n.payloadRef?.id; if (typeof nm === "string" && typeof id === "string") o.push({ name: nm, payloadId: id }); }, payloads); } catch {}
    }
    for (const p of payloads) {
      if (!/^(step-|ios-ux-evidence\.json)/i.test(p.name)) continue;
      const sn = path.basename(p.name), dp = path.join(targetDir, sn);
      if (spawnSync("xcrun", ["xcresulttool", "export", ...extra, "--type", "file", "--id", p.payloadId, "--path", xcresultPath, "--output-path", dp], { encoding: "utf8", timeout: 45_000 }).status === 0 && fs.existsSync(dp)) names.push(sn);
    }
    if (names.length) return [...new Set(names)];
  }
  if (fs.existsSync(path.join(os.tmpdir(), "ios-ux-evidence.json"))) {
    fs.copyFileSync(path.join(os.tmpdir(), "ios-ux-evidence.json"), path.join(targetDir, "ios-ux-evidence.json"));
    names.push("ios-ux-evidence.json");
    for (const f of fs.readdirSync(os.tmpdir())) if (/^step-.*\.png$/i.test(f)) { fs.copyFileSync(path.join(os.tmpdir(), f), path.join(targetDir, f)); names.push(f); }
  }
  return [...new Set(names)];
}

async function main() {
  let sim = null, driver = "xcodebuild-xcuitest", journeys = [];
  try {
    sim = discoverSimulator(persona.device || "iPhone");
    console.log(`[${persona.id}] Selected simulator ${sim.name} (${sim.udid}) [${sim.runtime}]`);
    ensureReady(sim);
    const xc = path.join(os.tmpdir(), `sitara-${persona.id}-${Date.now()}.xcresult`);
    fs.rmSync(xc, { recursive: true, force: true });
    let exitStatus, tailLog;
    try {
      const res = spawnSync("xcodebuild", ["test", "-project", XCODEPROJ, "-scheme", "Sitara", "-only-testing:SitaraUITests", "-destination", `id=${sim.udid}`, "-resultBundlePath", xc], {
        cwd: repoRoot, env: { ...process.env, TEST_RUNNER_SITARA_UX_PERSONA: persona.id, TEST_RUNNER_SITARA_UX_DEVICE: persona.device || "iPhone", TEST_RUNNER_SITARA_UX_JOURNEYS: (persona.journeys || []).join(",") },
        encoding: "utf8", timeout: 1_200_000, maxBuffer: 40 * 1024 * 1024,
      });
      tailLog = `${res.stdout || ""}\n${res.stderr || ""}`.trim(); exitStatus = res.status;
      fs.writeFileSync(path.join(outDir, "xcodebuild.log"), `${tailLog}\n`, "utf8"); artifacts.push("xcodebuild.log");
      extractAttachments(xc, outDir).forEach((f) => { if (!artifacts.includes(f)) artifacts.push(f); });
    } finally { fs.rmSync(xc, { recursive: true, force: true }); }

    let ev = null;
    if (fs.existsSync(path.join(outDir, "ios-ux-evidence.json"))) {
      try { ev = JSON.parse(fs.readFileSync(path.join(outDir, "ios-ux-evidence.json"), "utf8")); }
      catch (err) { findings.push(createFinding({ id: `${persona.id}-evidence-parse`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: "Malformed ios-ux-evidence.json from SitaraUITests", detail: err?.message || "JSON parse error", category: "agent_confusion", severity: "blocker", evidence: ["ios-ux-evidence.json"] })); }
    }
    if (Array.isArray(ev?.journeys)) journeys = ev.journeys;
    for (const rk of persona.journeys || []) if (!journeys.some((j) => j.key === rk)) journeys.push({ key: rk, status: "failed", summary: `Journey "${rk}" did not emit completion telemetry in SitaraUxAgentUITests.`, evidence: artifacts.filter((a) => a.endsWith(".png")).slice(-1) });
    for (const j of journeys) if (j.status === "failed") findings.push(createFinding({ id: `${persona.id}-${j.key}-failed`, surface: persona.surface, personaId: persona.id, journeyKey: j.key, title: `iOS UX journey "${j.key}" failed`, detail: j.summary || "Journey failed in SitaraUxAgentUITests.", severity: "blocker", evidence: j.evidence || [] }));
    if (exitStatus !== 0 && !findings.some((f) => f.severity === "blocker")) findings.push(createFinding({ id: `${persona.id}-xcodebuild-failed`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `xcodebuild test exited with status ${exitStatus}`, detail: tailLog.split(/\r?\n/).slice(-25).join(" | ") || "xcodebuild test failed without detailed output.", severity: "blocker", evidence: ["xcodebuild.log", ...artifacts.filter((a) => a.endsWith(".png")).slice(-2)] }));
    if (ev?.bnLabels?.length) {
      const leaks = findUntranslatedEnglishChrome(ev.bnLabels, TRACK_CONTENT_ALLOW);
      if (leaks.length) findings.push(createFinding({ id: `${persona.id}-bn-chrome-leaks`, surface: persona.surface, personaId: persona.id, journeyKey: "language_bn_parity", title: `${leaks.length} untranslated English UI label(s) detected on ${persona.surface} in Bangla`, detail: leaks.slice(0, 8).map((l) => `"${l.text}"`).join(", "), severity: "high", evidence: artifacts.filter((a) => a.includes("-bn")).slice(0, 3) }));
    }
    if (ev?.touchViolations?.length) findings.push(createFinding({ id: `${persona.id}-touch-targets`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `${ev.touchViolations.length} interactive control(s) smaller than 44x44pt`, detail: ev.touchViolations.slice(0, 6).map((v) => `${v.identifier} (${Math.round(v.width)}x${Math.round(v.height)})`).join(", "), severity: "medium", evidence: artifacts.filter((a) => a.endsWith(".png")).slice(0, 2) }));
    if (ev?.layoutIssues?.length) findings.push(createFinding({ id: `${persona.id}-layout-issues`, surface: persona.surface, personaId: persona.id, journeyKey: "min_window_layout", title: "Layout overlap/clipping detected on iOS/iPadOS", detail: ev.layoutIssues.slice(0, 4).join(" | "), severity: "high", evidence: artifacts.filter((a) => a.endsWith(".png")).slice(0, 2) }));
  } catch (err) {
    driver = "xcodebuild-xcuitest-error";
    const msg = err?.message || String(err);
    journeys = (persona.journeys || []).map((key) => ({ key, status: "failed", summary: msg, evidence: [] }));
    findings.push(createFinding({ id: `${persona.id}-harness-error`, surface: persona.surface, personaId: persona.id, journeyKey: "onboarding_offline", title: `iOS UX runner error on ${persona.device || "Simulator"}`, detail: msg, category: "agent_confusion", severity: "blocker", evidence: artifacts.filter((a) => a.endsWith(".log") || a.endsWith(".png")) }));
  }
  const ledger = await finalizeAgentRun({ outDir, persona, runner: sim ? `ios-simulator-${sim.name.replace(/\s+/g, "-")}` : `${process.platform}-${process.arch}`, driver, startedAt, journeys, findings, falsePositives: [], artifacts, llmStatus, metrics: { device: sim?.name || persona.device, runtime: sim?.runtime || "unknown", locale: persona.locale } });
  console.log(`[${persona.id}] driver=${ledger.driver} journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`);
}

main().catch((err) => { console.error(`Fatal iOS harness error for ${persona.id}:`, err); process.exit(1); });
