import fs from "node:fs";

const RETIRED_NOTE =
  "No LLM API key configured in GitHub Actions secrets (and GitHub Models models.github.ai retired July 30, 2026); running zero-secret accessibility-graph persona exploration & deterministic experience judge. Add OPENAI_API_KEY, OPENROUTER_API_KEY, GEMINI_API_KEY, or ANTHROPIC_API_KEY to enable multimodal vision exploration + LLM judge.";

const SPECS = [
  ["OPENAI_API_KEY", "openai-compatible", "https://api.openai.com/v1", "gpt-4.1-mini"],
  ["OPENROUTER_API_KEY", "openai-compatible", "https://openrouter.ai/api/v1", "openai/gpt-4.1-mini"],
  ["GEMINI_API_KEY", "gemini", "https://generativelanguage.googleapis.com/v1beta", "gemini-2.5-flash"],
  ["ANTHROPIC_API_KEY", "anthropic", "https://api.anthropic.com/v1", "claude-sonnet-4-20250514"],
];

export function detectLlmConfig(env = process.env) {
  for (const [k, provider, defUrl, defModel] of SPECS) {
    if (env[k]) {
      return {
        enabled: true, provider, apiKey: env[k], model: env.UX_AGENT_MODEL || defModel,
        baseUrl: (provider === "openai-compatible" && env.OPENAI_BASE_URL ? env.OPENAI_BASE_URL : defUrl).replace(/\/+$/, ""),
        reason: `Using ${k} for multimodal UX agent exploration and independent judge.`,
      };
    }
  }
  return { enabled: false, provider: "accessibility-deterministic", model: "none", reason: RETIRED_NOTE };
}

function parseJsonBlock(text) {
  if (!text) return null;
  const fenced = /```(?:json)?\s*([\s\S]*?)```/i.exec(text);
  const raw = (fenced ? fenced[1] : text).trim();
  const s = raw.indexOf("{"), e = raw.lastIndexOf("}");
  if (s === -1 || e <= s) return null;
  try { return JSON.parse(raw.slice(s, e + 1)); } catch { return null; }
}

const encodePng = (p) => { try { return p && fs.existsSync(p) ? fs.readFileSync(p).toString("base64") : null; } catch { return null; } };

async function callModel(cfg, sys, user, imagePaths = []) {
  const imgs = imagePaths.slice(0, 4).map(encodePng).filter(Boolean);
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), 35_000);
  try {
    let url, headers = { "Content-Type": "application/json" }, body, extract;
    if (cfg.provider === "openai-compatible") {
      url = `${cfg.baseUrl}/chat/completions`; headers.Authorization = `Bearer ${cfg.apiKey}`;
      body = { model: cfg.model, temperature: 0.1, max_tokens: 900, messages: [{ role: "system", content: sys }, { role: "user", content: [{ type: "text", text: user }, ...imgs.map((b) => ({ type: "image_url", image_url: { url: `data:image/png;base64,${b}`, detail: "low" } }))] }] };
      extract = (d) => d?.choices?.[0]?.message?.content || "";
    } else if (cfg.provider === "gemini") {
      url = `${cfg.baseUrl}/models/${cfg.model}:generateContent?key=${cfg.apiKey}`;
      body = { contents: [{ parts: [{ text: `${sys}\n\n${user}` }, ...imgs.map((data) => ({ inline_data: { mime_type: "image/png", data } }))] }], generationConfig: { temperature: 0.1, maxOutputTokens: 900 } };
      extract = (d) => d?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("\n") || "";
    } else if (cfg.provider === "anthropic") {
      url = `${cfg.baseUrl}/messages`; Object.assign(headers, { "x-api-key": cfg.apiKey, "anthropic-version": "2023-06-01" });
      body = { model: cfg.model, max_tokens: 900, system: sys, messages: [{ role: "user", content: [...imgs.map((data) => ({ type: "image", source: { type: "base64", media_type: "image/png", data } })), { type: "text", text: user }] }] };
      extract = (d) => d?.content?.map((c) => c.text || "").join("\n") || "";
    } else return { error: `Unsupported provider ${cfg.provider}` };
    const res = await fetch(url, { method: "POST", signal: ctrl.signal, headers, body: JSON.stringify(body) });
    return res.ok ? { text: extract(await res.json()) } : { error: `HTTP ${res.status}` };
  } catch (err) {
    return { error: err?.name === "AbortError" ? "Timeout after 35s" : err?.message || "Unknown LLM error" };
  } finally { clearTimeout(timer); }
}

export async function judgeRunWithLlm({ surface, persona, journeys, findings, screenshotPaths = [] }) {
  const cfg = detectLlmConfig();
  const base = (executed, reason, p = {}) => ({ executed, provider: cfg.provider, model: cfg.model, reason, additionalFindings: Array.isArray(p.additionalFindings) ? p.additionalFindings : [], falsePositiveIds: Array.isArray(p.falsePositiveIds) ? p.falsePositiveIds : [] });
  if (!cfg.enabled) return base(false, cfg.reason);
  const sys = 'You are an independent QA Experience Judge inspecting real screenshots and structured UX telemetry from an end-user run of Sitara (an open-source music studio across web, mobile, TV, and desktop). Separate genuine reproducible UX defects from harmless environment noise. Return ONLY valid JSON matching: {"summary": string, "additionalFindings": [{"title": string, "severity": "high"|"medium"|"low", "category": "product_bug"|"agent_confusion", "confidence": "high"|"medium", "detail": string, "journeyKey": string}], "falsePositiveIds": [string]}';
  const usr = JSON.stringify({ surface, persona: { id: persona.id, name: persona.name, locale: persona.locale, inputMethod: persona.inputMethod }, journeys: journeys.map(({ key, status, summary }) => ({ key, status, summary })), findings: findings.map(({ id, title, severity, category, confidence, detail }) => ({ id, title, severity, category, confidence, detail })) });
  const res = await callModel(cfg, sys, usr, screenshotPaths);
  if (res.error) return base(false, `LLM Judge call failed (${res.error}); retaining deterministic judge findings.`);
  const parsed = parseJsonBlock(res.text);
  return parsed ? base(true, parsed.summary || "LLM Judge completed.", parsed) : base(true, "LLM Judge returned non-JSON output; retaining deterministic judge findings.");
}
