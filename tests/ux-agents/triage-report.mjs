import fs from "node:fs";
import path from "node:path";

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
const inputDir = path.resolve(args["input-dir"] || "downloaded-evidence");
const outDir = path.resolve(args["out-dir"] || "triage-report");
const expectedSurfaces = (args["expected-surfaces"] || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);
const runUrl = args["run-url"] || "";
const mode = args.mode || "pr";

fs.mkdirSync(outDir, { recursive: true });

function walkLedgers(dir, found = []) {
  if (!fs.existsSync(dir)) return found;
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) walkLedgers(full, found);
    else if (entry.isFile() && entry.name === "ledger.json") found.push(full);
  }
  return found;
}

const ledgerPaths = walkLedgers(inputDir).sort();
const ledgers = ledgerPaths.map((p) => {
  const data = JSON.parse(fs.readFileSync(p, "utf8"));
  return { file: path.relative(inputDir, p), ...data };
});

const JOURNEY_KEYS = [
  "onboarding_offline",
  "playback_transport",
  "equalizer_pure_direct",
  "lyrics_karaoke_rtl",
  "theme_dark_light",
  "language_bn_parity",
  "tv_10ft_dpad",
  "keyboard_escape_recovery",
  "local_media_import",
  "backup_restore",
  "min_window_layout",
];

// Detect missing expected surfaces (crashed job or missing artifact)
const coveredSurfaces = new Set(ledgers.map((l) => l.surface));
const missingSurfaces = expectedSurfaces.filter((s) => !coveredSurfaces.has(s));

const allJourneys = [];
const allFindings = [];
const allFalsePositives = [];

for (const l of ledgers) {
  for (const j of l.journeys || []) {
    allJourneys.push({ surface: l.surface, personaId: l.personaId, driver: l.driver, ...j });
  }
  for (const f of l.findings || []) {
    allFindings.push(f);
  }
  for (const fp of l.falsePositives || []) {
    allFalsePositives.push({ surface: l.surface, personaId: l.personaId, ...fp });
  }
}

for (const ms of missingSurfaces) {
  allFindings.push({
    id: `missing-surface-${ms}`,
    surface: ms,
    personaId: ms,
    journeyKey: "onboarding_offline",
    title: `Expected surface "${ms}" produced no UX ledger in CI`,
    detail: `Surface "${ms}" failed to execute or crashed before uploading ledger.json.`,
    category: "agent_confusion",
    severity: "blocker",
    confidence: "high",
    evidence: [],
  });
}

// Cross-surface differential parity matrix
const surfaces = [...new Set(ledgers.map((l) => l.surface))].sort();
const parityMatrix = {};
for (const key of JOURNEY_KEYS) {
  const row = {};
  for (const s of surfaces) {
    const matches = allJourneys.filter((j) => j.surface === s && j.key === key);
    if (!matches.length) row[s] = "not_run";
    else if (matches.some((m) => m.status === "failed")) row[s] = "failed";
    else row[s] = "passed";
  }
  const statuses = Object.values(row).filter((v) => v !== "not_run");
  if (statuses.length > 0) {
    parityMatrix[key] = row;
    const anyPass = statuses.includes("passed");
    const anyFail = statuses.includes("failed");
    if (anyPass && anyFail) {
      const failingSurfaces = Object.entries(row)
        .filter(([, v]) => v === "failed")
        .map(([s]) => s);
      for (const fsName of failingSurfaces) {
        const already = allFindings.some(
          (f) => f.surface === fsName && f.journeyKey === key && f.category === "cross_surface_gap"
        );
        if (!already) {
          allFindings.push({
            id: `parity-${key}-${fsName}`,
            surface: fsName,
            personaId: fsName,
            journeyKey: key,
            title: `Cross-surface discrepancy on "${key}": fails on ${fsName} while passing on sibling surface(s)`,
            detail: `Parity state across surfaces: ${JSON.stringify(row)}`,
            category: "cross_surface_gap",
            severity: ["onboarding_offline", "playback_transport", "tv_10ft_dpad"].includes(key) ? "high" : "medium",
            confidence: "high",
            evidence: [],
          });
        }
      }
    }
  }
}

const blockingBugs = allFindings.filter(
  (f) => f.category === "product_bug" && f.confidence === "high" && ["blocker", "high"].includes(f.severity)
);
const agentConfusion = allFindings.filter((f) => f.category === "agent_confusion");
const crossSurfaceGaps = allFindings.filter((f) => f.category === "cross_surface_gap");
const advisoryFindings = allFindings.filter(
  (f) =>
    !blockingBugs.includes(f) &&
    !agentConfusion.includes(f) &&
    !crossSurfaceGaps.includes(f)
);

const failedJourneys = allJourneys.filter((j) => j.status !== "passed");
const passedJourneys = allJourneys.filter((j) => j.status === "passed");
const anyLlmEnabled = ledgers.some((l) => l.llmStatus?.enabled);

const cloudBlockers = [
  {
    surface: "android-auto",
    status: "blocked_by_cloud_runtime",
    detail:
      "GitHub-hosted runners do not ship an interactive Android Auto Desktop Head Unit (DHU) car display runtime. Android Auto media browser templates remain unit/Robolectric-tested in ci.yml.",
  },
];

if (!anyLlmEnabled) {
  cloudBlockers.push({
    surface: "llm-vision-explorer",
    status: "optional_secret_unconfigured",
    detail:
      "No BYOK LLM secret (OPENAI_API_KEY, OPENROUTER_API_KEY, GEMINI_API_KEY, or ANTHROPIC_API_KEY) is set on muhib-karim/sitara, and GitHub Models (models.github.ai) was retired July 30, 2026. Agents ran in zero-secret Accessibility-Graph + Deterministic Judge mode.",
  });
}

const gateReasons = [];
if (ledgers.length === 0) gateReasons.push("No UX agent ledgers were collected.");
if (missingSurfaces.length > 0) gateReasons.push(`Missing surfaces: ${missingSurfaces.join(", ")}`);
if (failedJourneys.length > 0) gateReasons.push(`${failedJourneys.length} attempted journey(s) did not complete.`);
if (blockingBugs.length > 0) gateReasons.push(`${blockingBugs.length} high-confidence blocking product bug(s) found.`);
if (agentConfusion.length > 0) gateReasons.push(`${agentConfusion.length} agent confusion / UX dead-end finding(s) found.`);
if (crossSurfaceGaps.some((g) => ["blocker", "high"].includes(g.severity))) {
  gateReasons.push("High-severity cross-surface discrepancy detected.");
}

const gatePassed = gateReasons.length === 0;

const report = {
  generatedAt: new Date().toISOString(),
  mode,
  runUrl,
  gatePassed,
  gateReasons,
  totals: {
    surfacesCovered: surfaces.length,
    personasExecuted: ledgers.length,
    journeysAttempted: allJourneys.length,
    journeysPassed: passedJourneys.length,
    journeysFailed: failedJourneys.length,
    blockingBugs: blockingBugs.length,
    agentConfusion: agentConfusion.length,
    crossSurfaceGaps: crossSurfaceGaps.length,
    advisoryFindings: advisoryFindings.length,
    filteredFalsePositives: allFalsePositives.length,
  },
  surfaces,
  missingSurfaces,
  cloudBlockers,
  parityMatrix,
  ledgers: ledgers.map((l) => ({
    surface: l.surface,
    personaId: l.personaId,
    personaName: l.personaName,
    driver: l.driver,
    runner: l.runner,
    journeys: l.journeys,
    metrics: l.metrics,
    llmStatus: l.llmStatus,
  })),
  blockingBugs,
  agentConfusion,
  crossSurfaceGaps,
  advisoryFindings,
  filteredFalsePositives: allFalsePositives,
};

fs.writeFileSync(path.join(outDir, "ux-agent-report.json"), `${JSON.stringify(report, null, 2)}\n`, "utf8");

function escMd(s) {
  return String(s || "")
    .replace(/\|/g, "\\|")
    .replace(/\r?\n/g, " ")
    .trim();
}

function renderFindingList(title, items) {
  if (!items.length) return `### ${title}\n\n- None.\n`;
  const lines = [`### ${title} (${items.length})\n`];
  for (const f of items.slice(0, 25)) {
    const ev = f.evidence?.length ? ` · evidence: \`${f.evidence.join("`, `")}\`` : "";
    lines.push(
      `- **[${String(f.severity || "medium").toUpperCase()}] \`${f.surface}\` (\`${f.personaId}\` / \`${f.journeyKey}\`)**: ${escMd(f.title)}\n  - ${escMd(f.detail)}${ev}`
    );
  }
  if (items.length > 25) lines.push(`- _...and ${items.length - 25} more in \`ux-agent-report.json\`._`);
  return `${lines.join("\n")}\n`;
}

const mdLines = [
  "<!-- sitara-ux-agents-report -->",
  `## Sitara Autonomous End-User UX Agent Report (${gatePassed ? "PASSED" : "BLOCKED"})`,
  "",
  runUrl ? `**Cloud Run:** ${runUrl}  ` : "",
  `**Mode:** \`${mode}\` · **Surfaces:** ${surfaces.length} · **Personas:** ${ledgers.length} · **Journeys:** ${passedJourneys.length}/${allJourneys.length} passed · **Blocking Bugs:** ${blockingBugs.length} · **Agent Confusion:** ${agentConfusion.length} · **Cross-Surface Gaps:** ${crossSurfaceGaps.length}`,
  "",
  gatePassed
    ? "> **Gate Verdict: PASS** — All attempted end-user journeys completed with zero high-confidence blocking product bugs."
    : `> **Gate Verdict: FAIL (Blocking)** — ${gateReasons.join(" ")}`,
  "",
  "### Persona & Surface Execution Matrix",
  "",
  "| Surface | Persona | Driver | Runner | Journeys | Findings |",
  "|---|---|---|---|---:|---:|",
  ...ledgers.map((l) => {
    const passed = (l.journeys || []).filter((j) => j.status === "passed").length;
    const total = (l.journeys || []).length;
    const fCount = (l.findings || []).length;
    return `| \`${escMd(l.surface)}\` | \`${escMd(l.personaId)}\` | \`${escMd(l.driver)}\` | \`${escMd(l.runner)}\` | ${passed}/${total} | ${fCount} |`;
  }),
  "",
  "### Cross-Surface Differential Parity Matrix",
  "",
  `| Journey | ${surfaces.map((s) => `\`${s}\``).join(" | ")} |`,
  `|---|${surfaces.map(() => ":---:").join("|")}|`,
  ...Object.entries(parityMatrix).map(([key, row]) => {
    const cells = surfaces.map((s) => {
      const v = row[s];
      if (v === "passed") return "PASS";
      if (v === "failed") return "**FAIL**";
      return "—";
    });
    return `| \`${key}\` | ${cells.join(" | ")} |`;
  }),
  "",
  renderFindingList("Blocking High-Confidence Product Bugs", blockingBugs),
  renderFindingList("Agent Confusion & Incomplete User Journeys", agentConfusion),
  renderFindingList("Cross-Surface Discrepancies", crossSurfaceGaps),
  renderFindingList("Advisory UX Findings (Medium/Low)", advisoryFindings),
  "### Cloud Runtime & Credential Blockers",
  "",
  ...cloudBlockers.map((b) => `- **\`${b.surface}\` (\`${b.status}\`)**: ${escMd(b.detail)}`),
  "",
  `### Filtered False Positives / Environmental Noise (${allFalsePositives.length})`,
  "",
  ...(allFalsePositives.length
    ? allFalsePositives.slice(0, 10).map((fp) => `- \`${fp.personaId}\`: ${escMd(fp.reason)}`)
    : ["- None filtered in this run."]),
  "",
  "_Full evidence (PNG screenshots, WebM recordings, ARIA snapshots, Android XML/ad-snaps, Desktop Skia renders, replayable Playwright `.spec.mjs` / `.ad` traces, and `ux-agent-dashboard.html`) is uploaded in workflow artifacts._",
];

let mdText = `${mdLines.join("\n")}\n`;
if (mdText.length > 60_000) {
  mdText = `${mdText.slice(0, 59_500)}\n\n...(truncated for GitHub PR comment size limit; see \`ux-agent-report.json\` artifact)\n`;
}
fs.writeFileSync(path.join(outDir, "ux-agent-report.md"), mdText, "utf8");

const html = `<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>Sitara End-User UX Agent Dashboard</title>
<style>
  body { font-family: system-ui, -apple-system, sans-serif; background: #08080a; color: #f5f5f7; margin: 0; padding: 32px; line-height: 1.5; }
  .wrap { max-width: 1180px; margin: 0 auto; }
  .badge { display: inline-block; padding: 4px 10px; border-radius: 999px; font-weight: 700; font-size: 12px; }
  .pass { background: #143524; color: #34d399; }
  .fail { background: #3b1219; color: #fb7185; }
  table { width: 100%; border-collapse: collapse; margin: 16px 0 28px; background: #111114; border: 1px solid #27272c; }
  th, td { padding: 10px 12px; border-bottom: 1px solid #27272c; text-align: left; font-size: 13px; }
  th { color: #a1a1aa; font-weight: 600; }
  .card { background: #111114; border: 1px solid #27272c; border-radius: 12px; padding: 16px; margin-bottom: 14px; }
  code { background: #18181c; padding: 2px 6px; border-radius: 4px; font-size: 12px; }
</style>
</head>
<body>
<div class="wrap">
  <h1>Sitara End-User UX Agent Dashboard <span class="badge ${gatePassed ? "pass" : "fail"}">${gatePassed ? "PASS" : "BLOCKED"}</span></h1>
  <p>Generated ${report.generatedAt} · Surfaces: ${surfaces.length} · Personas: ${ledgers.length} · Journeys: ${passedJourneys.length}/${allJourneys.length}</p>
  <h2>Blocking Findings (${blockingBugs.length + agentConfusion.length})</h2>
  ${[...blockingBugs, ...agentConfusion]
    .map(
      (f) => `<div class="card"><strong>[${f.severity.toUpperCase()}] ${f.surface} · ${f.personaId}</strong><div>${f.title}</div><p>${f.detail}</p></div>`
    )
    .join("") || '<div class="card">No blocking findings detected.</div>'}
  <h2>Cross-Surface Discrepancies (${crossSurfaceGaps.length})</h2>
  ${crossSurfaceGaps
    .map((f) => `<div class="card"><strong>${f.surface} (${f.journeyKey})</strong><div>${f.title}</div><p>${f.detail}</p></div>`)
    .join("") || '<div class="card">No cross-surface discrepancies detected.</div>'}
</div>
</body>
</html>`;
fs.writeFileSync(path.join(outDir, "ux-agent-dashboard.html"), `${html}\n`, "utf8");

console.log(
  `Triage complete: gatePassed=${gatePassed} surfaces=${surfaces.length} journeys=${passedJourneys.length}/${allJourneys.length} blockingBugs=${blockingBugs.length} confusion=${agentConfusion.length} crossSurface=${crossSurfaceGaps.length}`
);
if (!gatePassed) {
  console.error("Gate failed:", gateReasons.join(" | "));
  process.exitCode = 1;
}
