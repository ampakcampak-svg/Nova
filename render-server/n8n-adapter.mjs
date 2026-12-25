import { z } from "zod";
import { computeHmacSha256, redactSecrets, validateHttpsBaseUrl } from "./crypto-util.mjs";

const triggerSchema = z.object({
  webhookKey: z.string().regex(/^[a-zA-Z0-9_-]{1,64}$/),
  payload: z.record(z.unknown()).default({}),
  planId: z.string().regex(/^[a-zA-Z0-9_-]{1,64}$/).optional(),
  stepId: z.string().regex(/^[a-zA-Z0-9_-]{1,64}$/).optional()
});

function parseAllowedWebhooks() {
  return (process.env.N8N_ALLOWED_WEBHOOKS || "")
    .split(",")
    .map((s) => s.trim())
    .filter((s) => /^[a-zA-Z0-9_-]{1,64}$/.test(s));
}

function getN8nConfig() {
  const baseUrlRaw = (process.env.N8N_BASE_URL || "").trim().replace(/\/+$/, "");
  const webhookSecret = (process.env.N8N_WEBHOOK_SECRET || "").trim();
  const apiKey = (process.env.N8N_API_KEY || "").trim();
  const allowedWebhooks = parseAllowedWebhooks();
  const urlCheck = baseUrlRaw ? validateHttpsBaseUrl(baseUrlRaw) : { ok: false, reason: "N8N_BASE_URL is not set." };
  const configured = Boolean(urlCheck.ok && webhookSecret && allowedWebhooks.length > 0);
  return {
    configured,
    baseUrl: urlCheck.ok ? baseUrlRaw : "",
    urlError: urlCheck.ok ? "" : urlCheck.reason,
    hasSecret: Boolean(webhookSecret),
    webhookSecret,
    hasApiKey: Boolean(apiKey),
    apiKey,
    allowedWebhooks
  };
}

export function getN8nHealth() {
  const cfg = getN8nConfig();
  if (!cfg.configured) {
    const missing = [];
    if (!cfg.baseUrl) missing.push(cfg.urlError || "N8N_BASE_URL");
    if (!cfg.hasSecret) missing.push("N8N_WEBHOOK_SECRET");
    if (cfg.allowedWebhooks.length === 0) missing.push("N8N_ALLOWED_WEBHOOKS");
    return {
      status: "DISCONNECTED",
      configured: false,
      allowedWebhooksCount: cfg.allowedWebhooks.length,
      executionStatusSupported: cfg.hasApiKey,
      message: `n8n webhook adapter not configured (missing: ${missing.join(", ")}).`
    };
  }
  return {
    status: "CONFIGURED",
    configured: true,
    allowedWebhooksCount: cfg.allowedWebhooks.length,
    executionStatusSupported: cfg.hasApiKey,
    message: "n8n HTTPS allowlist and HMAC signing ready. Call /api/n8n/status?probe=true to verify reachability."
  };
}

async function fetchWithRetry(url, init, retries = 2) {
  let lastErr = null;
  for (let attempt = 0; attempt <= retries; attempt++) {
    try {
      const resp = await fetch(url, { ...init, signal: AbortSignal.timeout(10_000) });
      if (resp.status >= 500 && attempt < retries) {
        await new Promise((r) => setTimeout(r, 400 * (attempt + 1)));
        continue;
      }
      return resp;
    } catch (err) {
      lastErr = err;
      if (attempt < retries) {
        await new Promise((r) => setTimeout(r, 400 * (attempt + 1)));
      }
    }
  }
  throw lastErr || new Error("n8n request failed.");
}

export function mountN8nRoutes(app, requireAuth, store) {
  app.get("/api/n8n/status", requireAuth, async (req, res) => {
    const health = getN8nHealth();
    const shouldProbe = req.query.probe === "true";
    if (!health.configured || !shouldProbe) {
      return res.json({ ...health, allowedWebhooks: getN8nConfig().allowedWebhooks });
    }
    const cfg = getN8nConfig();
    try {
      const probeUrl = `${cfg.baseUrl}/healthz`;
      const resp = await fetchWithRetry(probeUrl, { method: "GET" }, 1);
      return res.json({
        ...health,
        status: resp.ok ? "CONNECTED" : "ERROR",
        httpStatus: resp.status,
        allowedWebhooks: cfg.allowedWebhooks,
        message: resp.ok ? "n8n host responded OK." : `n8n host returned HTTP ${resp.status}.`
      });
    } catch (err) {
      return res.status(502).json({
        ...health,
        status: "ERROR",
        allowedWebhooks: cfg.allowedWebhooks,
        message: redactSecrets(err?.message || "n8n probe failed.").slice(0, 180)
      });
    }
  });

  app.post("/api/n8n/trigger", requireAuth, async (req, res) => {
    const cfg = getN8nConfig();
    if (!cfg.configured) {
      return res.status(503).json({
        status: "DISCONNECTED",
        error: getN8nHealth().message
      });
    }
    const parsed = triggerSchema.safeParse(req.body);
    if (!parsed.success) {
      return res.status(400).json({ error: "Invalid n8n trigger payload." });
    }
    const { webhookKey, payload, planId, stepId } = parsed.data;
    if (!cfg.allowedWebhooks.includes(webhookKey)) {
      await store.writeAuditLog({
        uid: req.user.uid,
        action: "n8n.trigger.blocked",
        resourceType: "n8n_webhook",
        resourceId: webhookKey,
        status: "BLOCKED",
        detail: "Webhook key not present in N8N_ALLOWED_WEBHOOKS."
      });
      return res.status(403).json({ error: `Webhook '${webhookKey}' is not in the server allowlist.` });
    }

    const rawIdem = String(req.headers["idempotency-key"] || "").trim();
    if (rawIdem && /^[a-zA-Z0-9_-]{4,64}$/.test(rawIdem) && store.isConfigured()) {
      const claim = await store.claimIdempotencyKey(req.user.uid, `n8n:${rawIdem}`, webhookKey);
      if (!claim.claimed) {
        return res.status(200).json({ status: "DEDUPLICATED", deduplicated: true, webhookKey });
      }
    }

    const timestamp = String(Date.now());
    const envelope = JSON.stringify({
      source: "nova-creator-os",
      uid: req.user.uid,
      planId: planId || null,
      stepId: stepId || null,
      webhookKey,
      timestamp,
      payload
    });
    const signature = computeHmacSha256(cfg.webhookSecret, `${timestamp}.${envelope}`);
    const targetUrl = `${cfg.baseUrl}/webhook/${encodeURIComponent(webhookKey)}`;

    try {
      const resp = await fetchWithRetry(targetUrl, {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "X-NOVA-Timestamp": timestamp,
          "X-NOVA-Signature": signature
        },
        body: envelope
      });
      const text = await resp.text().catch(() => "");
      let json = null;
      try {
        json = JSON.parse(text);
      } catch {
        json = null;
      }
      await store.writeAuditLog({
        uid: req.user.uid,
        action: "n8n.trigger",
        resourceType: "n8n_webhook",
        resourceId: webhookKey,
        status: resp.ok ? "OK" : "ERROR",
        detail: `HTTP ${resp.status}`
      });
      if (!resp.ok) {
        return res.status(502).json({
          status: "ERROR",
          httpStatus: resp.status,
          error: `n8n webhook returned HTTP ${resp.status}.`
        });
      }
      return res.status(202).json({
        status: "TRIGGERED",
        webhookKey,
        executionId: json?.executionId || null,
        httpStatus: resp.status
      });
    } catch (err) {
      await store.writeAuditLog({
        uid: req.user.uid,
        action: "n8n.trigger",
        resourceType: "n8n_webhook",
        resourceId: webhookKey,
        status: "ERROR",
        detail: err?.message || "Webhook dispatch failed"
      });
      return res.status(502).json({
        status: "ERROR",
        error: redactSecrets(err?.message || "n8n webhook call failed.").slice(0, 200)
      });
    }
  });

  app.get("/api/n8n/executions/:executionId", requireAuth, async (req, res) => {
    const cfg = getN8nConfig();
    if (!cfg.configured || !cfg.hasApiKey) {
      return res.status(503).json({
        status: "DISCONNECTED",
        error: "n8n execution polling requires N8N_BASE_URL and N8N_API_KEY."
      });
    }
    const executionId = String(req.params.executionId || "");
    if (!/^[a-zA-Z0-9_-]{1,64}$/.test(executionId)) {
      return res.status(400).json({ error: "Invalid executionId." });
    }
    try {
      const resp = await fetchWithRetry(`${cfg.baseUrl}/api/v1/executions/${encodeURIComponent(executionId)}`, {
        method: "GET",
        headers: { "X-N8N-API-KEY": cfg.apiKey }
      }, 1);
      if (!resp.ok) {
        return res.status(resp.status === 404 ? 404 : 502).json({
          error: `n8n execution status returned HTTP ${resp.status}.`
        });
      }
      const data = await resp.json();
      return res.json({
        executionId,
        status: data?.status || (data?.finished ? "COMPLETED" : "RUNNING"),
        startedAt: data?.startedAt || null,
        stoppedAt: data?.stoppedAt || null
      });
    } catch (err) {
      return res.status(502).json({ error: redactSecrets(err?.message || "Failed to fetch n8n execution.").slice(0, 200) });
    }
  });
}
