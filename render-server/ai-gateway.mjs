import crypto from "node:crypto";
import { z } from "zod";
import {
  decryptSecret,
  encryptSecret,
  getMasterKey,
  redactSecrets
} from "./crypto-util.mjs";

const FREE_ALLOWLIST = {
  gemini: [
    "gemini-2.5-flash",
    "gemini-2.5-flash-lite",
    "gemini-2.0-flash"
  ],
  groq: [
    "llama-3.3-70b-versatile",
    "llama-3.1-8b-instant",
    "mixtral-8x7b-32768",
    "gemma2-9b-it"
  ],
  openrouter: [
    "meta-llama/llama-3.3-70b-instruct:free",
    "google/gemma-2-9b-it:free",
    "mistralai/mistral-7b-instruct:free",
    "qwen/qwen-2.5-7b-instruct:free",
    "deepseek/deepseek-r1-distill-llama-70b:free"
  ]
};

const BLOCKED_PAID_TERMS = ["veo", "imagen", "ultra", "o1-pro", "o3-pro", "gpt-4o", "claude-3-opus", "claude-3.5-sonnet"];

function verifyFreeEligibility(provider, modelId) {
  if (!FREE_ALLOWLIST[provider]) return { ok: false, reason: "Unsupported provider." };
  const clean = String(modelId || "").trim();
  const lower = clean.toLowerCase();
  if (BLOCKED_PAID_TERMS.some((term) => lower.includes(term))) {
    return { ok: false, reason: `Blocked paid-tier model pattern: ${clean}` };
  }
  if (provider === "openrouter" && !lower.endsWith(":free")) {
    return { ok: false, reason: "OpenRouter models must explicitly end with ':free'." };
  }
  if (!FREE_ALLOWLIST[provider].includes(clean)) {
    return { ok: false, reason: `Model '${clean}' is not in the verified free allowlist for ${provider}.` };
  }
  return { ok: true, modelId: clean };
}

async function verifyOpenRouterZeroPrice(modelId) {
  try {
    const resp = await fetch("https://openrouter.ai/api/v1/models", { signal: AbortSignal.timeout(8000) });
    if (!resp.ok) return { ok: false, reason: "Could not verify OpenRouter pricing metadata." };
    const data = await resp.json();
    const match = (data?.data || []).find((m) => m.id === modelId);
    if (!match) return { ok: false, reason: `OpenRouter model '${modelId}' not found in live catalog.` };
    const pPrompt = Number(match?.pricing?.prompt ?? 1);
    const pCompletion = Number(match?.pricing?.completion ?? 1);
    if (pPrompt !== 0 || pCompletion !== 0) {
      return { ok: false, reason: `OpenRouter rejected: non-zero pricing ($${pPrompt}/$${pCompletion}).` };
    }
    return { ok: true };
  } catch {
    return { ok: false, reason: "OpenRouter pricing verification timed out." };
  }
}

function emptyVault() {
  const providers = {};
  for (const p of Object.keys(FREE_ALLOWLIST)) {
    providers[p] = {
      provider: p,
      encryptedKey: null,
      status: "DISCONNECTED",
      selectedModelId: FREE_ALLOWLIST[p][0],
      requestsCount: 0,
      lastError: "",
      lastCheckedLabel: "Never tested",
      quotaInfo: ""
    };
  }
  return {
    providers,
    usage: {
      totalRequests: 0,
      successfulRequests: 0,
      quotaExhaustedHits: 0,
      failedRequests: 0,
      fallbacksTriggered: 0
    },
    errors: []
  };
}

const rateBuckets = new Map();
function checkRateLimit(uid) {
  const now = Date.now();
  const windowMs = 60_000;
  const maxReqs = 20;
  const list = (rateBuckets.get(uid) || []).filter((ts) => now - ts < windowMs);
  if (list.length >= maxReqs) return false;
  list.push(now);
  rateBuckets.set(uid, list);
  return true;
}

function pushError(vault, provider, modelId, reason, quotaExhausted) {
  vault.errors.unshift({
    id: `err_${crypto.randomBytes(4).toString("hex")}`,
    provider,
    modelId,
    reason: redactSecrets(reason || "Unknown error").slice(0, 200),
    timestampLabel: new Date().toISOString().slice(11, 19) + " UTC",
    quotaExhausted: Boolean(quotaExhausted)
  });
  vault.errors = vault.errors.slice(0, 20);
}

async function loadVault(store, uid) {
  if (!store.isConfigured()) {
    return emptyVault();
  }
  const existing = await store.getAiVault(uid);
  const base = emptyVault();
  if (!existing) return base;
  return {
    providers: { ...base.providers, ...(existing.providers || {}) },
    usage: { ...base.usage, ...(existing.usage || {}) },
    errors: Array.isArray(existing.errors) ? existing.errors.slice(0, 20) : []
  };
}

async function persistVault(store, uid, vault) {
  if (!store.isConfigured()) return;
  await store.saveAiVault(uid, vault);
}

export function getAiHealth(store) {
  const encryptionReady = Boolean(getMasterKey());
  const persistent = store.isConfigured();
  const status = encryptionReady && persistent ? "READY" : "DISCONNECTED";
  const missing = [];
  if (!encryptionReady) missing.push("ENCRYPTION_MASTER_KEY");
  if (!persistent) missing.push("Firestore Admin");
  return {
    status,
    encryptionReady,
    persistenceReady: persistent,
    freeOnlyEnforced: true,
    paidFallbackAllowed: false,
    supportedProviders: Object.keys(FREE_ALLOWLIST),
    message: status === "READY"
      ? "Zero-cost AI gateway vault ready (AES-256-GCM + Firestore)."
      : `AI key vault requires ${missing.join(" and ")} for durable encrypted storage.`
  };
}

async function callProvider({ provider, apiKey, modelId, systemHint, prompt, history }) {
  const safePrompt = redactSecrets(prompt);
  const safeHistory = (history || []).slice(-8).map((h) => ({
    role: h.role === "USER" ? "user" : "assistant",
    content: redactSecrets(h.content).slice(0, 1200)
  }));

  if (provider === "gemini") {
    const url = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(modelId)}:generateContent`;
    const contents = [
      ...safeHistory.map((m) => ({ role: m.role === "user" ? "user" : "model", parts: [{ text: m.content }] })),
      { role: "user", parts: [{ text: safePrompt }] }
    ];
    const resp = await fetch(url, {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": apiKey },
      body: JSON.stringify({
        systemInstruction: { parts: [{ text: String(systemHint || "Be helpful and concise.") }] },
        contents,
        generationConfig: { maxOutputTokens: 1024 }
      }),
      signal: AbortSignal.timeout(22_000)
    });
    const body = await resp.json().catch(() => ({}));
    if (resp.status === 429) return { ok: false, quota: true, error: "Gemini free-tier quota exhausted (HTTP 429)." };
    if (!resp.ok) return { ok: false, quota: false, error: body?.error?.message || `Gemini HTTP ${resp.status}` };
    const text = body?.candidates?.[0]?.content?.parts?.map((p) => p.text || "").join("").trim() || "";
    if (!text) return { ok: false, quota: false, error: "Gemini returned empty text." };
    return { ok: true, text, quotaInfo: "Google AI Studio free tier" };
  }

  if (provider === "groq") {
    const resp = await fetch("https://api.groq.com/openai/v1/chat/completions", {
      method: "POST",
      headers: { "Content-Type": "application/json", Authorization: `Bearer ${apiKey}` },
      body: JSON.stringify({
        model: modelId,
        max_tokens: 1024,
        messages: [
          { role: "system", content: String(systemHint || "Be helpful and concise.") },
          ...safeHistory,
          { role: "user", content: safePrompt }
        ]
      }),
      signal: AbortSignal.timeout(22_000)
    });
    const remaining = resp.headers.get("x-ratelimit-remaining-requests");
    const body = await resp.json().catch(() => ({}));
    if (resp.status === 429) return { ok: false, quota: true, error: "Groq free-tier rate limit exhausted (HTTP 429)." };
    if (!resp.ok) return { ok: false, quota: false, error: body?.error?.message || `Groq HTTP ${resp.status}` };
    const text = body?.choices?.[0]?.message?.content?.trim() || "";
    if (!text) return { ok: false, quota: false, error: "Groq returned empty text." };
    return {
      ok: true,
      text,
      quotaInfo: remaining !== null ? `Remaining requests (window): ${remaining}` : "Groq free developer tier"
    };
  }

  if (provider === "openrouter") {
    const priceCheck = await verifyOpenRouterZeroPrice(modelId);
    if (!priceCheck.ok) return { ok: false, quota: false, error: priceCheck.reason };

    const resp = await fetch("https://openrouter.ai/api/v1/chat/completions", {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        Authorization: `Bearer ${apiKey}`,
        "X-Title": "NOVA Creator OS"
      },
      body: JSON.stringify({
        model: modelId,
        max_tokens: 1024,
        route: "fallback",
        models: [modelId], // Strictly locked to verified :free model (no paid fallback)
        messages: [
          { role: "system", content: String(systemHint || "Be helpful and concise.") },
          ...safeHistory,
          { role: "user", content: safePrompt }
        ]
      }),
      signal: AbortSignal.timeout(25_000)
    });
    const body = await resp.json().catch(() => ({}));
    if (resp.status === 429) return { ok: false, quota: true, error: "OpenRouter :free quota exhausted (HTTP 429)." };
    if (!resp.ok) return { ok: false, quota: false, error: body?.error?.message || `OpenRouter HTTP ${resp.status}` };
    const text = body?.choices?.[0]?.message?.content?.trim() || "";
    if (!text) return { ok: false, quota: false, error: "OpenRouter returned empty text." };
    return { ok: true, text, quotaInfo: "Verified $0/:free OpenRouter model" };
  }

  return { ok: false, quota: false, error: "Unsupported provider." };
}

const keySchema = z.object({ apiKey: z.string().min(10).max(256) });
const testSchema = z.object({ modelId: z.string().min(2).max(120) });
const generateSchema = z.object({
  prompt: z.string().min(1).max(4000),
  taskType: z.string().max(40).optional(),
  systemHint: z.string().max(400).optional(),
  routingMode: z.enum(["AUTO_FREE_ONLY", "MANUAL"]).default("AUTO_FREE_ONLY"),
  provider: z.enum(["gemini", "groq", "openrouter"]).default("gemini"),
  modelId: z.string().min(2).max(120),
  allowPaidFallback: z.literal(false).default(false),
  history: z.array(z.object({ role: z.string(), content: z.string().max(1200) })).max(8).optional()
});

export function mountZeroCostAiRoutes(app, requireAuth, store) {
  app.get("/api/ai/providers", requireAuth, async (req, res) => {
    try {
      const vault = await loadVault(store, req.user.uid);
      const providers = Object.values(vault.providers).map((p) => ({
        provider: p.provider,
        status: p.status,
        hasKey: Boolean(p.encryptedKey),
        selectedModelId: p.selectedModelId,
        requestsCount: p.requestsCount,
        lastError: p.lastError,
        lastCheckedLabel: p.lastCheckedLabel,
        quotaInfo: p.quotaInfo
      }));
      res.json({
        encryptionReady: Boolean(getMasterKey()),
        persistence: store.isConfigured() ? "firestore" : "unconfigured",
        providers,
        usage: vault.usage,
        errors: vault.errors
      });
    } catch (err) {
      res.status(500).json({ error: redactSecrets(err?.message || "Failed to load AI provider vault.").slice(0, 200) });
    }
  });

  app.post("/api/ai/providers/:provider/key", requireAuth, async (req, res) => {
    const provider = String(req.params.provider || "");
    if (!FREE_ALLOWLIST[provider]) return res.status(400).json({ error: "Unknown provider." });
    if (!getMasterKey()) {
      return res.status(503).json({
        error: "Server encryption key missing (set ENCRYPTION_MASTER_KEY). Keys are never stored unencrypted."
      });
    }
    if (!store.isConfigured()) {
      return res.status(503).json({
        error: "Persistent Firestore storage is not configured. Refusing to store API keys in ephemeral memory."
      });
    }
    const parsed = keySchema.safeParse(req.body);
    if (!parsed.success) return res.status(400).json({ error: "Invalid API key format." });

    const vault = await loadVault(store, req.user.uid);
    vault.providers[provider].encryptedKey = encryptSecret(parsed.data.apiKey.trim());
    vault.providers[provider].status = "DISCONNECTED";
    vault.providers[provider].lastError = "";
    vault.providers[provider].lastCheckedLabel = "Key saved (untested)";
    await persistVault(store, req.user.uid, vault);
    await store.writeAuditLog({
      uid: req.user.uid,
      action: "ai.key.saved",
      resourceType: "ai_provider",
      resourceId: provider,
      status: "OK"
    });
    res.status(200).json({ ok: true, hasKey: true, persistence: "firestore" });
  });

  app.delete("/api/ai/providers/:provider/key", requireAuth, async (req, res) => {
    const provider = String(req.params.provider || "");
    if (!FREE_ALLOWLIST[provider]) return res.status(400).json({ error: "Unknown provider." });
    if (!store.isConfigured()) {
      return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
    }
    const vault = await loadVault(store, req.user.uid);
    vault.providers[provider].encryptedKey = null;
    vault.providers[provider].status = "DISCONNECTED";
    vault.providers[provider].lastError = "";
    vault.providers[provider].lastCheckedLabel = "Removed";
    await persistVault(store, req.user.uid, vault);
    await store.writeAuditLog({
      uid: req.user.uid,
      action: "ai.key.removed",
      resourceType: "ai_provider",
      resourceId: provider,
      status: "OK"
    });
    res.status(200).json({ ok: true, hasKey: false });
  });

  app.post("/api/ai/providers/:provider/test", requireAuth, async (req, res) => {
    const provider = String(req.params.provider || "");
    if (!FREE_ALLOWLIST[provider]) return res.status(400).json({ error: "Unknown provider." });
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Persistent Firestore vault is not configured." });
    }
    if (!checkRateLimit(req.user.uid)) {
      return res.status(429).json({ error: "Rate limit exceeded (max 20 requests/min)." });
    }
    const parsed = testSchema.safeParse(req.body);
    if (!parsed.success) return res.status(400).json({ error: "Invalid modelId." });

    const check = verifyFreeEligibility(provider, parsed.data.modelId);
    if (!check.ok) return res.status(400).json({ error: check.reason });

    const vault = await loadVault(store, req.user.uid);
    const entry = vault.providers[provider];
    if (!entry.encryptedKey) {
      entry.status = "DISCONNECTED";
      return res.status(400).json({ status: "DISCONNECTED", error: "No server key saved for this provider." });
    }

    let apiKey;
    try {
      apiKey = decryptSecret(entry.encryptedKey);
    } catch {
      return res.status(500).json({ status: "ERROR", error: "Failed to decrypt server key." });
    }

    const result = await callProvider({
      provider,
      apiKey,
      modelId: check.modelId,
      systemHint: "Reply with the single word OK.",
      prompt: "Ping",
      history: []
    });
    entry.selectedModelId = check.modelId;
    entry.lastCheckedLabel = new Date().toISOString().slice(11, 19) + " UTC";

    if (result.ok) {
      entry.status = "CONNECTED";
      entry.lastError = "";
      entry.quotaInfo = result.quotaInfo || "";
      await persistVault(store, req.user.uid, vault);
      return res.json({ status: "CONNECTED", message: `Connected to ${check.modelId} (free tier).` });
    }
    entry.status = result.quota ? "QUOTA_EXHAUSTED" : "ERROR";
    entry.lastError = result.error;
    pushError(vault, provider, check.modelId, result.error, result.quota);
    if (result.quota) vault.usage.quotaExhaustedHits += 1;
    else vault.usage.failedRequests += 1;
    await persistVault(store, req.user.uid, vault);
    return res.status(result.quota ? 429 : 502).json({ status: entry.status, error: result.error });
  });

  app.post("/api/ai/generate", requireAuth, async (req, res) => {
    if (!store.isConfigured()) {
      return res.status(503).json({ error: "Persistent Firestore vault is not configured." });
    }
    if (!checkRateLimit(req.user.uid)) {
      return res.status(429).json({ error: "Rate limit exceeded (max 20 requests/min)." });
    }
    const parsed = generateSchema.safeParse(req.body);
    if (!parsed.success) {
      return res.status(400).json({ error: "Invalid request payload or paid fallback attempted." });
    }
    const data = parsed.data;
    const vault = await loadVault(store, req.user.uid);
    vault.usage.totalRequests += 1;

    const candidates = data.routingMode === "MANUAL"
      ? [{ provider: data.provider, modelId: data.modelId }]
      : [
          { provider: data.provider, modelId: data.modelId },
          ...Object.values(vault.providers)
            .filter((p) => p.provider !== data.provider)
            .map((p) => ({ provider: p.provider, modelId: p.selectedModelId }))
        ];

    let attempted = 0;
    let sawQuota = false;

    for (let i = 0; i < candidates.length; i++) {
      const c = candidates[i];
      const entry = vault.providers[c.provider];
      if (!entry || !entry.encryptedKey) continue;
      if (entry.status === "QUOTA_EXHAUSTED") { sawQuota = true; continue; }

      const check = verifyFreeEligibility(c.provider, c.modelId);
      if (!check.ok) {
        pushError(vault, c.provider, c.modelId, check.reason, false);
        continue;
      }

      attempted += 1;
      let apiKey;
      try { apiKey = decryptSecret(entry.encryptedKey); } catch { continue; }

      const result = await callProvider({
        provider: c.provider,
        apiKey,
        modelId: check.modelId,
        systemHint: data.systemHint,
        prompt: data.prompt,
        history: data.history
      });
      entry.requestsCount += 1;

      if (result.ok) {
        entry.status = "CONNECTED";
        entry.lastError = "";
        entry.quotaInfo = result.quotaInfo || entry.quotaInfo;
        vault.usage.successfulRequests += 1;
        if (i > 0) vault.usage.fallbacksTriggered += 1;
        await persistVault(store, req.user.uid, vault);
        return res.json({
          text: result.text,
          provider: c.provider,
          modelId: check.modelId,
          fallbackUsed: i > 0,
          quotaInfo: result.quotaInfo || ""
        });
      }

      entry.status = result.quota ? "QUOTA_EXHAUSTED" : "ERROR";
      entry.lastError = result.error;
      pushError(vault, c.provider, check.modelId, result.error, result.quota);
      if (result.quota) { sawQuota = true; vault.usage.quotaExhaustedHits += 1; }
      else { vault.usage.failedRequests += 1; }
    }

    await persistVault(store, req.user.uid, vault);
    if (attempted === 0 && !sawQuota) {
      return res.status(503).json({
        error: "No free AI providers have an API key saved on the server yet. Paid fallback is permanently disabled."
      });
    }
    return res.status(sawQuota ? 429 : 503).json({
      error: sawQuota
        ? "All configured free-tier AI quotas are exhausted. Request stopped to prevent any charges."
        : "All configured free AI providers failed. Please retry later."
    });
  });

  app.post("/api/ai/plan", requireAuth, async (req, res) => {
    const command = redactSecrets(String(req.body?.command || "")).trim().slice(0, 1200);
    if (!command) return res.status(400).json({ error: "Command is required." });
    if (!store.isConfigured()) {
      return res.status(503).json({ error: "Persistent Firestore vault is not configured." });
    }
    if (!checkRateLimit(req.user.uid)) {
      return res.status(429).json({ error: "Rate limit exceeded (max 20 requests/min)." });
    }
    const vault = await loadVault(store, req.user.uid);
    const active = Object.values(vault.providers).find((p) => p.encryptedKey && p.status !== "QUOTA_EXHAUSTED");
    if (!active) {
      return res.status(503).json({
        error: "No free AI provider key saved on server. Use client-side deterministic plan preview or save a free key."
      });
    }
    const check = verifyFreeEligibility(active.provider, active.selectedModelId);
    if (!check.ok) return res.status(400).json({ error: check.reason });

    let apiKey;
    try { apiKey = decryptSecret(active.encryptedKey); } catch {
      return res.status(500).json({ error: "Failed to decrypt provider key." });
    }

    const systemHint = [
      "Return ONLY valid JSON with no markdown fences.",
      'Schema: {"summary":string,"estimatedResources":string,"freeTierEligible":boolean,"steps":[{"id":string,"title":string,"tool":string,"dependsOn":string[],"requiresApproval":boolean,"detail":string}]}.',
      "Allowed tools: FIRESTORE_TASKS, AI_SCRIPT, HYPERFRAMES_RENDER, N8N_WEBHOOK, CLOUD_STORAGE, YOUTUBE_DRAFT, YOUTUBE_PUBLISH.",
      "Never claim disconnected services are connected. Always set requiresApproval=true for YOUTUBE_PUBLISH and N8N_WEBHOOK."
    ].join(" ");

    const result = await callProvider({
      provider: active.provider,
      apiKey,
      modelId: check.modelId,
      systemHint,
      prompt: `Plan this workflow safely: ${command}`,
      history: []
    });
    if (!result.ok) {
      return res.status(result.quota ? 429 : 502).json({ error: result.error });
    }
    return res.json({ rawPlanJson: result.text, provider: active.provider, modelId: check.modelId });
  });
}
