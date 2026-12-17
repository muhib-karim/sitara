import fs from "node:fs";

const GITHUB_MODELS_RETIREMENT_NOTE =
  "No LLM API key configured in GitHub Actions secrets (and GitHub Models models.github.ai retired July 30, 2026); running zero-secret accessibility-graph persona exploration & deterministic experience judge. Add OPENAI_API_KEY, OPENROUTER_API_KEY, GEMINI_API_KEY, or ANTHROPIC_API_KEY to enable multimodal vision exploration + LLM judge.";

export function detectLlmConfig(env = process.env) {
  if (env.OPENAI_API_KEY) {
    return {
      enabled: true,
      provider: "openai-compatible",
      baseUrl: (env.OPENAI_BASE_URL || "https://api.openai.com/v1").replace(/\/+$/, ""),
      model: env.UX_AGENT_MODEL || "gpt-4.1-mini",
      apiKey: env.OPENAI_API_KEY,
      reason: "Using OPENAI_API_KEY for multimodal UX agent exploration and independent judge.",
    };
  }
  if (env.OPENROUTER_API_KEY) {
    return {
      enabled: true,
      provider: "openai-compatible",
      baseUrl: (env.OPENAI_BASE_URL || "https://openrouter.ai/api/v1").replace(/\/+$/, ""),
      model: env.UX_AGENT_MODEL || "openai/gpt-4.1-mini",
      apiKey: env.OPENROUTER_API_KEY,
      reason: "Using OPENROUTER_API_KEY for multimodal UX agent exploration and independent judge.",
    };
  }
  if (env.GEMINI_API_KEY) {
    return {
      enabled: true,
      provider: "gemini",
      baseUrl: "https://generativelanguage.googleapis.com/v1beta",
      model: env.UX_AGENT_MODEL || "gemini-2.5-flash",
      apiKey: env.GEMINI_API_KEY,
      reason: "Using GEMINI_API_KEY for multimodal UX agent exploration and independent judge.",
    };
  }
  if (env.ANTHROPIC_API_KEY) {
    return {
      enabled: true,
      provider: "anthropic",
      baseUrl: "https://api.anthropic.com/v1",
      model: env.UX_AGENT_MODEL || "claude-sonnet-4-20250514",
      apiKey: env.ANTHROPIC_API_KEY,
      reason: "Using ANTHROPIC_API_KEY for multimodal UX agent exploration and independent judge.",
    };
  }
  return {
    enabled: false,
    provider: "accessibility-deterministic",
    model: "none",
    reason: GITHUB_MODELS_RETIREMENT_NOTE,
  };
}

function parseJsonBlock(text) {
  if (!text) return null;
  const fenced = /```(?:json)?\s*([\s\S]*?)```/i.exec(text);
  const raw = fenced ? fenced[1].trim() : text.trim();
  const start = raw.indexOf("{");
  const end = raw.lastIndexOf("}");
  if (start === -1 || end <= start) return null;
  try {
    return JSON.parse(raw.slice(start, end + 1));
  } catch {
    return null;
  }
}

function encodePng(filePath) {
  try {
    if (!filePath || !fs.existsSync(filePath)) return null;
    return fs.readFileSync(filePath).toString("base64");
  } catch {
    return null;
  }
}

async function callModel(cfg, systemPrompt, userText, imagePaths = []) {
  const images = imagePaths.slice(0, 4).map((p) => ({ path: p, b64: encodePng(p) })).filter((x) => x.b64);
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 35_000);
  try {
    if (cfg.provider === "openai-compatible") {
      const content = [{ type: "text", text: userText }];
      for (const img of images) {
        content.push({ type: "image_url", image_url: { url: `data:image/png;base64,${img.b64}`, detail: "low" } });
      }
      const res = await fetch(`${cfg.baseUrl}/chat/completions`, {
        method: "POST",
        signal: controller.signal,
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${cfg.apiKey}` },
        body: JSON.stringify({
          model: cfg.model,
          temperature: 0.1,
          max_tokens: 900,
          messages: [
            { role: "system", content: systemPrompt },
            { role: "user", content },
          ],
        }),
      });
      if (!res.ok) return { error: `HTTP ${res.status}` };
      const data = await res.json();
      return { text: data?.choices?.[0]?.message?.content || "" };
    }
    if (cfg.provider === "gemini") {
      const parts = [{ text: `${systemPrompt}\n\n${userText}` }];
      for (const img of images) {
        parts.push({ inline_data: { mime_type: "image/png", data: img.b64 } });
      }
      const res = await fetch(`${cfg.baseUrl}/models/${cfg.model}:generateContent?key=${cfg.apiKey}`, {
        method: "POST",
        signal: controller.signal,
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ contents: [{ parts }], generationConfig: { temperature: 0.1, maxOutputTokens: 900 } }),
      });
      if (!res.ok) return { error: `HTTP ${res.status}` };
      const data = await res.json();
      return { text: data?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("\n") || "" };
    }
    if (cfg.provider === "anthropic") {
      const content = [];
      for (const img of images) {
        content.push({ type: "image", source: { type: "base64", media_type: "image/png", data: img.b64 } });
      }
      content.push({ type: "text", text: userText });
      const res = await fetch(`${cfg.baseUrl}/messages`, {
        method: "POST",
        signal: controller.signal,
        headers: {
          "Content-Type": "application/json",
          "x-api-key": cfg.apiKey,
          "anthropic-version": "2023-06-01",
        },
        body: JSON.stringify({
          model: cfg.model,
          max_tokens: 900,
          system: systemPrompt,
          messages: [{ role: "user", content }],
        }),
      });
      if (!res.ok) return { error: `HTTP ${res.status}` };
      const data = await res.json();
      return { text: data?.content?.map((c) => c.text || "").join("\n") || "" };
    }
    return { error: `Unsupported provider ${cfg.provider}` };
  } catch (err) {
    return { error: err?.name === "AbortError" ? "Timeout after 35s" : err?.message || "Unknown LLM error" };
  } finally {
    clearTimeout(timer);
  }
}

export async function judgeRunWithLlm({ surface, persona, journeys, findings, screenshotPaths = [] }) {
  const cfg = detectLlmConfig();
  if (!cfg.enabled) {
    return {
      executed: false,
      provider: cfg.provider,
      model: cfg.model,
      reason: cfg.reason,
      additionalFindings: [],
      falsePositiveIds: [],
    };
  }
  const systemPrompt =
    "You are an independent QA Experience Judge inspecting real screenshots and structured UX telemetry from an end-user run of Sitara (an open-source music studio across web, mobile, TV, and desktop). Separate genuine reproducible UX defects from harmless environment noise. Return ONLY valid JSON matching: {\"summary\": string, \"additionalFindings\": [{\"title\": string, \"severity\": \"high\"|\"medium\"|\"low\", \"category\": \"product_bug\"|\"agent_confusion\", \"confidence\": \"high\"|\"medium\", \"detail\": string, \"journeyKey\": string}], \"falsePositiveIds\": [string]}";
  const userPrompt = JSON.stringify({
    surface,
    persona: { id: persona.id, name: persona.name, locale: persona.locale, inputMethod: persona.inputMethod },
    journeys: journeys.map((j) => ({ key: j.key, status: j.status, summary: j.summary })),
    findings: findings.map((f) => ({ id: f.id, title: f.title, severity: f.severity, category: f.category, confidence: f.confidence, detail: f.detail })),
  });
  const res = await callModel(cfg, systemPrompt, userPrompt, screenshotPaths);
  if (res.error) {
    return {
      executed: false,
      provider: cfg.provider,
      model: cfg.model,
      reason: `LLM Judge call failed (${res.error}); retaining deterministic judge findings.`,
      additionalFindings: [],
      falsePositiveIds: [],
    };
  }
  const parsed = parseJsonBlock(res.text);
  if (!parsed) {
    return {
      executed: true,
      provider: cfg.provider,
      model: cfg.model,
      reason: "LLM Judge returned non-JSON output; retaining deterministic judge findings.",
      additionalFindings: [],
      falsePositiveIds: [],
    };
  }
  return {
    executed: true,
    provider: cfg.provider,
    model: cfg.model,
    reason: parsed.summary || "LLM Judge completed.",
    additionalFindings: Array.isArray(parsed.additionalFindings) ? parsed.additionalFindings : [],
    falsePositiveIds: Array.isArray(parsed.falsePositiveIds) ? parsed.falsePositiveIds : [],
  };
}
