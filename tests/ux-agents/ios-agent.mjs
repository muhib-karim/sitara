import { execFileSync, spawnSync } from "node:child_process";
import fs from "node:fs";
import os from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { detectLlmConfig, judgeRunWithLlm } from "./lib/llm-brain.mjs";
import { createFinding, findUntranslatedEnglishChrome, normalizeLedger, writeJson } from "./lib/ux-inspector.mjs";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const REPO_ROOT = path.resolve(__dirname, "../..");
const PERSONAS_PATH = path.join(__dirname, "personas.json");
const IOS_DIR = path.join(REPO_ROOT, "ios");
const XCFRAMEWORK_PATH = path.join(IOS_DIR, "Frameworks/SitaraCore.xcframework");
const XCODEPROJ_PATH = path.join(IOS_DIR, "Sitara.xcodeproj");
const PROJECT_YML_PATH = path.join(IOS_DIR, "project.yml");
const BUILD_XCFRAMEWORK_SCRIPT = path.join(IOS_DIR, "scripts/build-rust-xcframework.sh");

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
const outDir = path.resolve(args["out-dir"] || `artifacts/ux-agents/${personaId || "ios"}`);

if (!personaId) {
  console.error("Usage: node ios-agent.mjs --persona <id> --out-dir <dir>");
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
const artifacts = [];

function activeSimulatorSdkMajor() {
  try {
    const ver = execFileSync("xcrun", ["--sdk", "iphonesimulator", "--show-sdk-version"], {
      encoding: "utf8",
      timeout: 60_000,
    }).trim();
    return ver.split(".")[0] || "";
  } catch {
    return "";
  }
}

function discoverSimulator(deviceFamily) {
  const sdkMajor = activeSimulatorSdkMajor();
  const raw = execFileSync("xcrun", ["simctl", "list", "devices", "available", "-j"], {
    encoding: "utf8",
    timeout: 120_000,
  });
  const parsed = JSON.parse(raw);
  const needle = String(deviceFamily || "iPhone").toLowerCase();
  const candidates = [];

  for (const [runtime, devices] of Object.entries(parsed.devices || {})) {
    if (!runtime.includes("iOS")) continue;
    const matchesSdk = Boolean(sdkMajor && runtime.includes(`iOS-${sdkMajor}-`));
    for (const dev of devices) {
      if (!dev.isAvailable) continue;
      const name = String(dev.name || "");
      if (!name.toLowerCase().includes(needle)) continue;
      candidates.push({
        runtime,
        matchesSdk,
        isBooted: dev.state === "Booted",
        name,
        udid: dev.udid,
        state: dev.state,
        isPro: /\bPro\b/i.test(name),
      });
    }
  }

  if (candidates.length === 0) {
    throw new Error(`No available iOS simulator matching "${deviceFamily}" found.`);
  }

  candidates.sort((a, b) => {
    if (a.matchesSdk !== b.matchesSdk) return Number(b.matchesSdk) - Number(a.matchesSdk);
    if (a.isBooted !== b.isBooted) return Number(b.isBooted) - Number(a.isBooted);
    if (a.runtime !== b.runtime) return b.runtime.localeCompare(a.runtime);
    if (a.isPro !== b.isPro) return Number(b.isPro) - Number(a.isPro);
    return b.name.localeCompare(a.name);
  });

  return candidates[0];
}

function ensureSimulatorBooted(sim) {
  if (sim.state !== "Booted") {
    spawnSync("xcrun", ["simctl", "boot", sim.udid], { encoding: "utf8", timeout: 180_000 });
  }
  spawnSync("xcrun", ["simctl", "bootstatus", sim.udid, "-b"], { encoding: "utf8", timeout: 300_000 });
}

function ensureXcodeProjectReady() {
  if (!fs.existsSync(XCFRAMEWORK_PATH) && fs.existsSync(BUILD_XCFRAMEWORK_SCRIPT)) {
    const res = spawnSync("bash", [BUILD_XCFRAMEWORK_SCRIPT], {
      cwd: REPO_ROOT,
      encoding: "utf8",
      timeout: 600_000,
    });
    if (res.status !== 0) {
      throw new Error(`Failed building SitaraCore.xcframework: ${(res.stderr || res.stdout || "").slice(-800)}`);
    }
  }
  if (!fs.existsSync(XCODEPROJ_PATH)) {
    if (!fs.existsSync(PROJECT_YML_PATH)) {
      throw new Error(`Missing ${PROJECT_YML_PATH}`);
    }
    const gen = spawnSync("xcodegen", ["generate", "--spec", PROJECT_YML_PATH], {
      cwd: REPO_ROOT,
      encoding: "utf8",
      timeout: 60_000,
    });
    if (gen.status !== 0) {
      throw new Error(`xcodegen generate failed: ${(gen.stderr || gen.stdout || "").slice(-800)}`);
    }
  }
}

function collectPayloadNodes(node, out = []) {
  if (!node || typeof node !== "object") return out;
  if (Array.isArray(node)) {
    for (const item of node) collectPayloadNodes(item, out);
    return out;
  }
  const name = node.name?._value || node.name;
  const payloadId = node.payloadRef?.id?._value || node.payloadRef?.id;
  if (typeof name === "string" && typeof payloadId === "string") {
    out.push({ name, payloadId });
  }
  for (const v of Object.values(node)) {
    if (v && typeof v === "object") collectPayloadNodes(v, out);
  }
  return out;
}

function extractAttachmentsFromXcresult(xcresultPath, targetDir) {
  const extractedNames = [];
  if (!fs.existsSync(xcresultPath)) return extractedNames;

  // 1. Xcode 16+ modern `xcresulttool export attachments`
  const modernDir = path.join(targetDir, "_xcattachments");
  fs.rmSync(modernDir, { recursive: true, force: true });
  fs.mkdirSync(modernDir, { recursive: true });
  const modern = spawnSync(
    "xcrun",
    ["xcresulttool", "export", "attachments", "--path", xcresultPath, "--output-path", modernDir],
    { encoding: "utf8", timeout: 120_000 }
  );

  const manifestPath = path.join(modernDir, "manifest.json");
  if (modern.status === 0 && fs.existsSync(manifestPath)) {
    try {
      const manifest = JSON.parse(fs.readFileSync(manifestPath, "utf8"));
      const groups = Array.isArray(manifest) ? manifest : [manifest];
      for (const grp of groups) {
        for (const att of grp.attachments || []) {
          const srcName = att.exportedFileName;
          const destName = att.suggestedHumanReadableName || srcName;
          if (!srcName || !destName) continue;
          const srcPath = path.join(modernDir, srcName);
          if (!fs.existsSync(srcPath)) continue;
          let safeName = path.basename(destName)
            .replace(/(?:_[0-9A-F-]{8,})?(?:_\d+)?(?=\.[a-z0-9]+$)/i, "")
            .replace(/_\d+(?=\.[a-z0-9]+$)/i, "");
          if (/^ios-ux-evidence/i.test(safeName) && safeName.endsWith(".json")) {
            safeName = "ios-ux-evidence.json";
          }
          if (!/^(step-.*\.png|ios-ux-evidence\.json)$/i.test(safeName)) continue;
          const dstPath = path.join(targetDir, safeName);
          fs.copyFileSync(srcPath, dstPath);
          extractedNames.push(safeName);
        }
      }
    } catch {
      // Fall through to legacy graph walker if manifest parsing fails.
    }
    fs.rmSync(modernDir, { recursive: true, force: true });
    if (extractedNames.length > 0) return [...new Set(extractedNames)];
  }
  fs.rmSync(modernDir, { recursive: true, force: true });

  // 2. Legacy graph traversal (`--legacy` for Xcode 16, or standard for Xcode 15)
  for (const extraArgs of [["--legacy"], []]) {
    const rootRes = spawnSync(
      "xcrun",
      ["xcresulttool", "get", ...extraArgs, "--format", "json", "--path", xcresultPath],
      { encoding: "utf8", timeout: 60_000, maxBuffer: 25 * 1024 * 1024 }
    );
    if (rootRes.status !== 0 || !rootRes.stdout) continue;

    let rootJson;
    try {
      rootJson = JSON.parse(rootRes.stdout);
    } catch {
      continue;
    }

    const testIds = [];
    const collectTestIds = (obj) => {
      if (!obj || typeof obj !== "object") return;
      if (Array.isArray(obj)) {
        obj.forEach(collectTestIds);
        return;
      }
      if (obj.testsRef?.id?._value) testIds.push(obj.testsRef.id._value);
      Object.values(obj).forEach(collectTestIds);
    };
    collectTestIds(rootJson);

    const payloads = [];
    for (const tid of testIds) {
      const subRes = spawnSync(
        "xcrun",
        ["xcresulttool", "get", ...extraArgs, "--format", "json", "--path", xcresultPath, "--id", tid],
        { encoding: "utf8", timeout: 60_000, maxBuffer: 25 * 1024 * 1024 }
      );
      if (subRes.status === 0 && subRes.stdout) {
        try {
          collectPayloadNodes(JSON.parse(subRes.stdout), payloads);
        } catch {
          // Ignore malformed node
        }
      }
    }

    for (const p of payloads) {
      if (!/^(step-|ios-ux-evidence\.json)/i.test(p.name)) continue;
      const safeName = path.basename(p.name);
      const dstPath = path.join(targetDir, safeName);
      const exp = spawnSync(
        "xcrun",
        ["xcresulttool", "export", ...extraArgs, "--type", "file", "--id", p.payloadId, "--path", xcresultPath, "--output-path", dstPath],
        { encoding: "utf8", timeout: 45_000 }
      );
      if (exp.status === 0 && fs.existsSync(dstPath)) {
        extractedNames.push(safeName);
      }
    }
    if (extractedNames.length > 0) return [...new Set(extractedNames)];
  }

  // 3. Fallback: direct tmpdir probe when executed on same non-sandboxed host
  const tmpEvidence = path.join(os.tmpdir(), "ios-ux-evidence.json");
  if (fs.existsSync(tmpEvidence)) {
    fs.copyFileSync(tmpEvidence, path.join(targetDir, "ios-ux-evidence.json"));
    extractedNames.push("ios-ux-evidence.json");
    for (const f of fs.readdirSync(os.tmpdir())) {
      if (/^step-.*\.png$/i.test(f)) {
        fs.copyFileSync(path.join(os.tmpdir(), f), path.join(targetDir, f));
        extractedNames.push(f);
      }
    }
  }
  return [...new Set(extractedNames)];
}

const TRACK_CONTENT_ALLOW = [
  "After", "Rain", "Canal", "Quartet", "Late", "September", "Srabon", "Ensemble",
  "Padma", "Tapes", "Noor", "Old", "City", "Courtyard", "Haru", "Takahashi",
  "Chuo", "Line", "Studies", "Minho", "Park", "Taebaek", "Ridge", "Elena",
  "Voronova", "Baltic", "Horizon", "Analog", "Tape", "Study", "Klaus", "Richter",
  "Frankfurt", "Works", "Glass", "Pavilion", "Claire", "Delacroix", "Pavillon",
  "Verre", "Saltwater", "Radio", "Tide", "Copper", "North", "Atlantic", "Cedar",
  "Brass", "Kamal", "Strings", "Acoustic", "Sessions", "English", "v7.0.0", "GPL",
  "GPL-3.0", "GNU", "Rust", "Core", "Barshar", "Chithi",
];

async function main() {
  const startedAt = new Date().toISOString();
  const llmStatus = detectLlmConfig();
  let sim = null;
  let driverMode = "xcodebuild-xcuitest";
  let journeys = [];

  try {
    sim = discoverSimulator(persona.device || "iPhone");
    console.log(`[${persona.id}] Selected simulator ${sim.name} (${sim.udid}) [${sim.runtime}]`);
    ensureSimulatorBooted(sim);
    ensureXcodeProjectReady();

    const xcresultPath = path.join(os.tmpdir(), `sitara-${persona.id}-${Date.now()}.xcresult`);
    fs.rmSync(xcresultPath, { recursive: true, force: true });

    try {
      const testArgs = [
        "test",
        "-project", XCODEPROJ_PATH,
        "-scheme", "Sitara",
        "-only-testing:SitaraUITests",
        "-destination", `id=${sim.udid}`,
        "-resultBundlePath", xcresultPath,
      ];

      const testEnv = {
        ...process.env,
        TEST_RUNNER_SITARA_UX_PERSONA: persona.id,
        TEST_RUNNER_SITARA_UX_DEVICE: persona.device || "iPhone",
        TEST_RUNNER_SITARA_UX_JOURNEYS: (persona.journeys || []).join(","),
      };

      const runRes = spawnSync("xcodebuild", testArgs, {
        cwd: REPO_ROOT,
        env: testEnv,
        encoding: "utf8",
        timeout: 1_200_000,
        maxBuffer: 40 * 1024 * 1024,
      });

      const logText = `${runRes.stdout || ""}\n${runRes.stderr || ""}`.trim();
      fs.writeFileSync(path.join(outDir, "xcodebuild.log"), `${logText}\n`, "utf8");
      artifacts.push("xcodebuild.log");

      const extracted = extractAttachmentsFromXcresult(xcresultPath, outDir);
      for (const file of extracted) {
        if (!artifacts.includes(file)) artifacts.push(file);
      }

      var exitStatus = runRes.status;
      var tailLog = logText;
    } finally {
      fs.rmSync(xcresultPath, { recursive: true, force: true });
    }

    const evidencePath = path.join(outDir, "ios-ux-evidence.json");
    let evidence = null;
    if (fs.existsSync(evidencePath)) {
      try {
        evidence = JSON.parse(fs.readFileSync(evidencePath, "utf8"));
      } catch (err) {
        findings.push(
          createFinding({
            id: `${persona.id}-evidence-parse`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "onboarding_offline",
            title: "Malformed ios-ux-evidence.json from SitaraUITests",
            detail: err?.message || "JSON parse error",
            category: "agent_confusion",
            severity: "blocker",
            confidence: "high",
            evidence: ["ios-ux-evidence.json"],
          })
        );
      }
    }

    if (evidence && Array.isArray(evidence.journeys)) {
      journeys = evidence.journeys;
    }

    // Ensure every requested journey in personas.json is accounted for
    for (const reqKey of persona.journeys || []) {
      if (!journeys.some((j) => j.key === reqKey)) {
        journeys.push({
          key: reqKey,
          status: "failed",
          summary: `Journey "${reqKey}" did not emit completion telemetry in SitaraUxAgentUITests.`,
          evidence: artifacts.filter((a) => a.endsWith(".png")).slice(-1),
        });
      }
    }

    for (const j of journeys) {
      if (j.status === "failed") {
        findings.push(
          createFinding({
            id: `${persona.id}-${j.key}-failed`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: j.key,
            title: `iOS UX journey "${j.key}" failed`,
            detail: j.summary || "Journey failed in SitaraUxAgentUITests.",
            category: "product_bug",
            severity: "blocker",
            confidence: "high",
            evidence: j.evidence || [],
          })
        );
      }
    }

    if (exitStatus !== 0 && !findings.some((f) => f.severity === "blocker")) {
      const tail = tailLog.split(/\r?\n/).slice(-25).join(" | ");
      findings.push(
        createFinding({
          id: `${persona.id}-xcodebuild-failed`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "onboarding_offline",
          title: `xcodebuild test exited with status ${exitStatus}`,
          detail: tail || "xcodebuild test failed without detailed output.",
          category: "product_bug",
          severity: "blocker",
          confidence: "high",
          evidence: ["xcodebuild.log", ...artifacts.filter((a) => a.endsWith(".png")).slice(-2)],
        })
      );
    }

    // Audit Bangla UI chrome parity if captured
    if (Array.isArray(evidence?.bnLabels) && evidence.bnLabels.length > 0) {
      const leaks = findUntranslatedEnglishChrome(evidence.bnLabels, TRACK_CONTENT_ALLOW);
      if (leaks.length > 0) {
        findings.push(
          createFinding({
            id: `${persona.id}-bn-chrome-leaks`,
            surface: persona.surface,
            personaId: persona.id,
            journeyKey: "language_bn_parity",
            title: `${leaks.length} untranslated English UI label(s) detected on ${persona.surface} in Bangla`,
            detail: leaks.slice(0, 8).map((l) => `"${l.text}"`).join(", "),
            category: "product_bug",
            severity: "high",
            confidence: "high",
            evidence: artifacts.filter((a) => a.includes("-bn")).slice(0, 3),
          })
        );
      }
    }

    // Audit touch targets (< 44pt)
    if (Array.isArray(evidence?.touchViolations) && evidence.touchViolations.length > 0) {
      findings.push(
        createFinding({
          id: `${persona.id}-touch-targets`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "onboarding_offline",
          title: `${evidence.touchViolations.length} interactive control(s) smaller than 44x44pt`,
          detail: evidence.touchViolations
            .slice(0, 6)
            .map((v) => `${v.identifier} (${Math.round(v.width)}x${Math.round(v.height)})`)
            .join(", "),
          category: "product_bug",
          severity: "medium",
          confidence: "high",
          evidence: artifacts.filter((a) => a.endsWith(".png")).slice(0, 2),
        })
      );
    }

    // Audit layout issues (e.g., iPad split pane overlap)
    if (Array.isArray(evidence?.layoutIssues) && evidence.layoutIssues.length > 0) {
      findings.push(
        createFinding({
          id: `${persona.id}-layout-issues`,
          surface: persona.surface,
          personaId: persona.id,
          journeyKey: "min_window_layout",
          title: "Layout overlap/clipping detected on iOS/iPadOS",
          detail: evidence.layoutIssues.slice(0, 4).join(" | "),
          category: "product_bug",
          severity: "high",
          confidence: "high",
          evidence: artifacts.filter((a) => a.endsWith(".png")).slice(0, 2),
        })
      );
    }
  } catch (err) {
    driverMode = "xcodebuild-xcuitest-error";
    const msg = err?.message || String(err);
    journeys = (persona.journeys || []).map((key) => ({
      key,
      status: "failed",
      summary: msg,
      evidence: [],
    }));
    findings.push(
      createFinding({
        id: `${persona.id}-harness-error`,
        surface: persona.surface,
        personaId: persona.id,
        journeyKey: "onboarding_offline",
        title: `iOS UX runner error on ${persona.device || "Simulator"}`,
        detail: msg,
        category: "agent_confusion",
        severity: "blocker",
        confidence: "high",
        evidence: artifacts.filter((a) => a.endsWith(".log") || a.endsWith(".png")),
      })
    );
  }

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
    runner: sim ? `ios-simulator-${sim.name.replace(/\s+/g, "-")}` : `${process.platform}-${process.arch}`,
    driver: driverMode,
    llmStatus: { ...llmStatus, judgeExecuted: judge.executed, judgeNote: judge.reason },
    startedAt,
    finishedAt: new Date().toISOString(),
    journeys,
    findings,
    falsePositives,
    artifacts,
    metrics: {
      device: sim?.name || persona.device,
      runtime: sim?.runtime || "unknown",
      locale: persona.locale,
      screenshotsCaptured: screenshots.length,
    },
  });

  writeJson(path.join(outDir, "ledger.json"), ledger);
  console.log(
    `[${persona.id}] driver=${ledger.driver} journeys=${journeys.filter((j) => j.status === "passed").length}/${journeys.length} findings=${findings.length}`
  );
}

main().catch((err) => {
  console.error(`Fatal iOS harness error for ${personaId}:`, err);
  process.exit(1);
});
