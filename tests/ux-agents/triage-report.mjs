import fs from "node:fs";
import path from "node:path";
import { parseArgs, writeJson } from "./lib/ux-inspector.mjs";

const a = parseArgs(process.argv.slice(2));
const inputDir = path.resolve(a["input-dir"] || "downloaded-evidence"), outDir = path.resolve(a["out-dir"] || "triage-report");
const expectedSurfaces = (a["expected-surfaces"] || "").split(",").map((s) => s.trim()).filter(Boolean);
const runUrl = a["run-url"] || "", mode = a.mode || "pr";
fs.mkdirSync(outDir, { recursive: true });

const walkLedgers = (dir, out = []) => {
  if (!fs.existsSync(dir)) return out;
  for (const e of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, e.name);
    if (e.isDirectory()) walkLedgers(full, out);
    else if (e.isFile() && e.name === "ledger.json") out.push(full);
  }
  return out;
};

const ledgers = walkLedgers(inputDir).sort().map((p) => ({ file: path.relative(inputDir, p), ...JSON.parse(fs.readFileSync(p, "utf8")) }));
const JOURNEY_KEYS = ["onboarding_offline", "playback_transport", "equalizer_pure_direct", "lyrics_karaoke_rtl", "theme_dark_light", "language_bn_parity", "tv_10ft_dpad", "keyboard_escape_recovery", "local_media_import", "backup_restore", "min_window_layout"];
const coveredSurfaces = new Set(ledgers.map((l) => l.surface)), missingSurfaces = expectedSurfaces.filter((s) => !coveredSurfaces.has(s));
const allJourneys = [], allFindings = [], allFalsePositives = [];

for (const l of ledgers) {
  (l.journeys || []).forEach((j) => allJourneys.push({ surface: l.surface, personaId: l.personaId, driver: l.driver, ...j }));
  (l.findings || []).forEach((f) => allFindings.push(f));
  (l.falsePositives || []).forEach((fp) => allFalsePositives.push({ surface: l.surface, personaId: l.personaId, ...fp }));
}
for (const ms of missingSurfaces) {
  allFindings.push({ id: `missing-surface-${ms}`, surface: ms, personaId: ms, journeyKey: "onboarding_offline", title: `Expected surface "${ms}" produced no UX ledger in CI`, detail: `Surface "${ms}" failed to execute or crashed before uploading ledger.json.`, category: "agent_confusion", severity: "blocker", confidence: "high", evidence: [] });
}

const surfaces = [...coveredSurfaces].sort(), parityMatrix = {};
for (const key of JOURNEY_KEYS) {
  const row = Object.fromEntries(surfaces.map((s) => {
    const ms = allJourneys.filter((j) => j.surface === s && j.key === key);
    return [s, !ms.length ? "not_run" : ms.some((m) => m.status === "failed") ? "failed" : "passed"];
  }));
  const st = Object.values(row).filter((v) => v !== "not_run");
  if (!st.length) continue;
  parityMatrix[key] = row;
  if (st.includes("passed") && st.includes("failed")) {
    for (const fsName of surfaces.filter((s) => row[s] === "failed")) {
      if (!allFindings.some((f) => f.surface === fsName && f.journeyKey === key && f.category === "cross_surface_gap")) {
        allFindings.push({ id: `parity-${key}-${fsName}`, surface: fsName, personaId: fsName, journeyKey: key, title: `Cross-surface discrepancy on "${key}": fails on ${fsName} while passing on sibling surface(s)`, detail: `Parity state across surfaces: ${JSON.stringify(row)}`, category: "cross_surface_gap", severity: ["onboarding_offline", "playback_transport", "tv_10ft_dpad"].includes(key) ? "high" : "medium", confidence: "high", evidence: [] });
      }
    }
  }
}

const blockingBugs = allFindings.filter((f) => f.category === "product_bug" && f.confidence === "high" && ["blocker", "high"].includes(f.severity));
const agentConfusion = allFindings.filter((f) => f.category === "agent_confusion");
const crossSurfaceGaps = allFindings.filter((f) => f.category === "cross_surface_gap");
const advisoryFindings = allFindings.filter((f) => !blockingBugs.includes(f) && !agentConfusion.includes(f) && !crossSurfaceGaps.includes(f));
const failedJourneys = allJourneys.filter((j) => j.status !== "passed"), passedJourneys = allJourneys.filter((j) => j.status === "passed");
const cloudBlockers = [{ surface: "android-auto", status: "blocked_by_cloud_runtime", detail: "GitHub-hosted runners do not ship an interactive Android Auto Desktop Head Unit (DHU) car display runtime. Android Auto media browser templates remain unit/Robolectric-tested in ci.yml." }];
if (!ledgers.some((l) => l.llmStatus?.enabled)) cloudBlockers.push({ surface: "llm-vision-explorer", status: "optional_secret_unconfigured", detail: "No BYOK LLM secret (OPENAI_API_KEY, OPENROUTER_API_KEY, GEMINI_API_KEY, or ANTHROPIC_API_KEY) is set on muhib-karim/sitara, and GitHub Models (models.github.ai) was retired July 30, 2026. Agents ran in zero-secret Accessibility-Graph + Deterministic Judge mode." });

const gateReasons = [];
if (!ledgers.length) gateReasons.push("No UX agent ledgers were collected.");
if (missingSurfaces.length) gateReasons.push(`Missing surfaces: ${missingSurfaces.join(", ")}`);
if (failedJourneys.length) gateReasons.push(`${failedJourneys.length} attempted journey(s) did not complete.`);
if (blockingBugs.length) gateReasons.push(`${blockingBugs.length} high-confidence blocking product bug(s) found.`);
if (agentConfusion.length) gateReasons.push(`${agentConfusion.length} agent confusion / UX dead-end finding(s) found.`);
if (crossSurfaceGaps.some((g) => ["blocker", "high"].includes(g.severity))) gateReasons.push("High-severity cross-surface discrepancy detected.");
const gatePassed = gateReasons.length === 0;

const report = {
  generatedAt: new Date().toISOString(), mode, runUrl, gatePassed, gateReasons,
  totals: { surfacesCovered: surfaces.length, personasExecuted: ledgers.length, journeysAttempted: allJourneys.length, journeysPassed: passedJourneys.length, journeysFailed: failedJourneys.length, blockingBugs: blockingBugs.length, agentConfusion: agentConfusion.length, crossSurfaceGaps: crossSurfaceGaps.length, advisoryFindings: advisoryFindings.length, filteredFalsePositives: allFalsePositives.length },
  surfaces, missingSurfaces, cloudBlockers, parityMatrix,
  ledgers: ledgers.map(({ surface, personaId, personaName, driver, runner, journeys, metrics, llmStatus }) => ({ surface, personaId, personaName, driver, runner, journeys, metrics, llmStatus })),
  blockingBugs, agentConfusion, crossSurfaceGaps, advisoryFindings, filteredFalsePositives: allFalsePositives,
};
writeJson(path.join(outDir, "ux-agent-report.json"), report);

const escMd = (s) => String(s || "").replace(/\|/g, "\\|").replace(/\r?\n/g, " ").trim();
const renderFindingList = (title, items) => !items.length ? `### ${title}\n\n- None.\n` : [`### ${title} (${items.length})\n`, ...items.slice(0, 25).map((f) => `- **[${String(f.severity || "medium").toUpperCase()}] \`${f.surface}\` (\`${f.personaId}\` / \`${f.journeyKey}\`)**: ${escMd(f.title)}\n  - ${escMd(f.detail)}${f.evidence?.length ? ` · evidence: \`${f.evidence.join("`, `")}\`` : ""}`), ...(items.length > 25 ? [`- _...and ${items.length - 25} more in \`ux-agent-report.json\`._`] : [])].join("\n") + "\n";

let mdText = [
  "<!-- sitara-ux-agents-report -->",
  `## Sitara Autonomous End-User UX Agent Report (${gatePassed ? "PASSED" : "BLOCKED"})`, "",
  runUrl ? `**Cloud Run:** ${runUrl}  ` : "",
  `**Mode:** \`${mode}\` · **Surfaces:** ${surfaces.length} · **Personas:** ${ledgers.length} · **Journeys:** ${passedJourneys.length}/${allJourneys.length} passed · **Blocking Bugs:** ${blockingBugs.length} · **Agent Confusion:** ${agentConfusion.length} · **Cross-Surface Gaps:** ${crossSurfaceGaps.length}`, "",
  gatePassed ? "> **Gate Verdict: PASS** — All attempted end-user journeys completed with zero high-confidence blocking product bugs." : `> **Gate Verdict: FAIL (Blocking)** — ${gateReasons.join(" ")}`, "",
  "### Persona & Surface Execution Matrix", "", "| Surface | Persona | Driver | Runner | Journeys | Findings |", "|---|---|---|---|---:|---:|",
  ...ledgers.map((l) => `| \`${escMd(l.surface)}\` | \`${escMd(l.personaId)}\` | \`${escMd(l.driver)}\` | \`${escMd(l.runner)}\` | ${(l.journeys || []).filter((j) => j.status === "passed").length}/${(l.journeys || []).length} | ${(l.findings || []).length} |`),
  "", "### Cross-Surface Differential Parity Matrix", "",
  `| Journey | ${surfaces.map((s) => `\`${s}\``).join(" | ")} |`, `|---|${surfaces.map(() => ":---:").join("|")}|`,
  ...Object.entries(parityMatrix).map(([k, row]) => `| \`${k}\` | ${surfaces.map((s) => row[s] === "passed" ? "PASS" : row[s] === "failed" ? "**FAIL**" : "—").join(" | ")} |`),
  "", renderFindingList("Blocking High-Confidence Product Bugs", blockingBugs), renderFindingList("Agent Confusion & Incomplete User Journeys", agentConfusion),
  renderFindingList("Cross-Surface Discrepancies", crossSurfaceGaps), renderFindingList("Advisory UX Findings (Medium/Low)", advisoryFindings),
  "### Cloud Runtime & Credential Blockers", "", ...cloudBlockers.map((b) => `- **\`${b.surface}\` (\`${b.status}\`)**: ${escMd(b.detail)}`), "",
  `### Filtered False Positives / Environmental Noise (${allFalsePositives.length})`, "",
  ...(allFalsePositives.length ? allFalsePositives.slice(0, 10).map((fp) => `- \`${fp.personaId}\`: ${escMd(fp.reason)}`) : ["- None filtered in this run."]), "",
  "_Full evidence (PNG screenshots, WebM recordings, ARIA snapshots, Android XML/ad-snaps, Desktop Skia renders, replayable Playwright `.spec.mjs` / `.ad` traces, and `ux-agent-dashboard.html`) is uploaded in workflow artifacts._",
].join("\n") + "\n";
if (mdText.length > 60_000) mdText = `${mdText.slice(0, 59_500)}\n\n...(truncated for GitHub PR comment size limit; see \`ux-agent-report.json\` artifact)\n`;
fs.writeFileSync(path.join(outDir, "ux-agent-report.md"), mdText, "utf8");

const cards = (items, empty, fmt) => items.map(fmt).join("") || `<div class="card">${empty}</div>`;
const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>Sitara End-User UX Agent Dashboard</title><style>body{font-family:system-ui,-apple-system,sans-serif;background:#08080a;color:#f5f5f7;margin:0;padding:32px;line-height:1.5}.wrap{max-width:1180px;margin:0 auto}.badge{display:inline-block;padding:4px 10px;border-radius:999px;font-weight:700;font-size:12px}.pass{background:#143524;color:#34d399}.fail{background:#3b1219;color:#fb7185}.card{background:#111114;border:1px solid #27272c;border-radius:12px;padding:16px;margin-bottom:14px}</style></head><body><div class="wrap"><h1>Sitara End-User UX Agent Dashboard <span class="badge ${gatePassed ? "pass" : "fail"}">${gatePassed ? "PASS" : "BLOCKED"}</span></h1><p>Generated ${report.generatedAt} · Surfaces: ${surfaces.length} · Personas: ${ledgers.length} · Journeys: ${passedJourneys.length}/${allJourneys.length}</p><h2>Blocking Findings (${blockingBugs.length + agentConfusion.length})</h2>${cards([...blockingBugs, ...agentConfusion], "No blocking findings detected.", (f) => `<div class="card"><strong>[${f.severity.toUpperCase()}] ${f.surface} · ${f.personaId}</strong><div>${f.title}</div><p>${f.detail}</p></div>`)}<h2>Cross-Surface Discrepancies (${crossSurfaceGaps.length})</h2>${cards(crossSurfaceGaps, "No cross-surface discrepancies detected.", (f) => `<div class="card"><strong>${f.surface} (${f.journeyKey})</strong><div>${f.title}</div><p>${f.detail}</p></div>`)}</div></body></html>`;
fs.writeFileSync(path.join(outDir, "ux-agent-dashboard.html"), `${html}\n`, "utf8");

console.log(`Triage complete: gatePassed=${gatePassed} surfaces=${surfaces.length} journeys=${passedJourneys.length}/${allJourneys.length} blockingBugs=${blockingBugs.length} confusion=${agentConfusion.length} crossSurface=${crossSurfaceGaps.length}`);
if (!gatePassed) { console.error("Gate failed:", gateReasons.join(" | ")); process.exitCode = 1; }
