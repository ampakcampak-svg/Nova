import crypto from "node:crypto";
import { z } from "zod";
import {
  decryptSecret,
  encryptSecret,
  getMasterKey,
  redactSecrets,
  validateHttpsBaseUrl
} from "./crypto-util.mjs";

const YOUTUBE_SCOPES = [
  "https://www.googleapis.com/auth/youtube.upload",
  "https://www.googleapis.com/auth/youtube.readonly"
];

function getYoutubeConfig() {
  const clientId = (process.env.YOUTUBE_CLIENT_ID || "").trim();
  const clientSecret = (process.env.YOUTUBE_CLIENT_SECRET || "").trim();
  const redirectUri = (process.env.YOUTUBE_REDIRECT_URI || "").trim();
  const redirectCheck = redirectUri ? validateHttpsBaseUrl(redirectUri) : { ok: false, reason: "YOUTUBE_REDIRECT_URI missing." };
  const masterKeyReady = Boolean(getMasterKey());
  const configured = Boolean(clientId && clientSecret && redirectCheck.ok && masterKeyReady);
  return {
    configured,
    clientId,
    clientSecret,
    redirectUri: redirectCheck.ok ? redirectUri : "",
    redirectError: redirectCheck.ok ? "" : redirectCheck.reason,
    masterKeyReady
  };
}

export function getYoutubeHealth() {
  const cfg = getYoutubeConfig();
  if (!cfg.configured) {
    const missing = [];
    if (!cfg.clientId) missing.push("YOUTUBE_CLIENT_ID");
    if (!cfg.clientSecret) missing.push("YOUTUBE_CLIENT_SECRET");
    if (!cfg.redirectUri) missing.push(cfg.redirectError || "YOUTUBE_REDIRECT_URI");
    if (!cfg.masterKeyReady) missing.push("ENCRYPTION_MASTER_KEY");
    return {
      status: "DISCONNECTED",
      configured: false,
      message: `YouTube OAuth 2.0 not configured (missing: ${missing.join(", ")}).`
    };
  }
  return {
    status: "CONFIGURED",
    configured: true,
    scopes: YOUTUBE_SCOPES,
    message: "YouTube OAuth 2.0 server credentials present. Connect an account via /api/youtube/auth-url."
  };
}

async function refreshAccessToken(uid, vault, cfg, store) {
  if (!vault?.encryptedRefreshToken) {
    throw new Error("No YouTube refresh token stored; reconnect account.");
  }
  const refreshToken = decryptSecret(vault.encryptedRefreshToken);
  const resp = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      client_id: cfg.clientId,
      client_secret: cfg.clientSecret,
      refresh_token: refreshToken,
      grant_type: "refresh_token"
    }),
    signal: AbortSignal.timeout(12_000)
  });
  const body = await resp.json().catch(() => ({}));
  if (!resp.ok || !body.access_token) {
    throw new Error(body?.error_description || `Token refresh failed (HTTP ${resp.status}).`);
  }
  const expiresAtMs = Date.now() + Number(body.expires_in || 3600) * 1000;
  await store.saveYoutubeVault(uid, {
    encryptedAccessToken: encryptSecret(body.access_token),
    accessTokenExpiresAtMs: expiresAtMs
  });
  return body.access_token;
}

async function getValidAccessToken(uid, cfg, store) {
  const vault = await store.getYoutubeVault(uid);
  if (!vault) return null;
  if (vault.encryptedAccessToken && Number(vault.accessTokenExpiresAtMs || 0) > Date.now() + 60_000) {
    return decryptSecret(vault.encryptedAccessToken);
  }
  return refreshAccessToken(uid, vault, cfg, store);
}

const draftSchema = z.object({
  title: z.string().min(1).max(100),
  description: z.string().max(5000).default(""),
  tags: z.array(z.string().max(40)).max(15).default([]),
  privacyStatus: z.enum(["private", "unlisted", "public"]).default("private"),
  assetId: z.string().regex(/^[a-zA-Z0-9_-]{4,64}$/).optional(),
  approvedForPublish: z.literal(false).default(false)
});

const publishApprovalSchema = z.object({
  approved: z.literal(true)
});

export function mountYoutubeRoutes(app, requireAuth, store) {
  app.get("/api/youtube/status", requireAuth, async (req, res) => {
    const health = getYoutubeHealth();
    if (!health.configured || !store.isConfigured()) {
      return res.json({
        ...health,
        connected: false,
        channel: null
      });
    }
    try {
      const vault = await store.getYoutubeVault(req.user.uid);
      if (!vault?.encryptedRefreshToken) {
        return res.json({
          ...health,
          status: "DISCONNECTED",
          connected: false,
          channel: null,
          message: "No YouTube channel connected for this account."
        });
      }
      return res.json({
        status: "CONNECTED",
        configured: true,
        connected: true,
        channel: vault.channel || null,
        connectedAt: vault.connectedAt || null,
        message: "YouTube channel connected via server-side OAuth 2.0."
      });
    } catch (err) {
      return res.status(500).json({
        ...health,
        status: "ERROR",
        connected: false,
        message: redactSecrets(err?.message || "Failed to read YouTube status.").slice(0, 200)
      });
    }
  });

  app.post("/api/youtube/auth-url", requireAuth, async (req, res) => {
    const cfg = getYoutubeConfig();
    if (!cfg.configured) {
      return res.status(503).json({ status: "DISCONNECTED", error: getYoutubeHealth().message });
    }
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Firestore required to store OAuth CSRF state." });
    }
    const state = crypto.randomBytes(24).toString("base64url");
    await store.saveOAuthState(state, req.user.uid);
    const params = new URLSearchParams({
      client_id: cfg.clientId,
      redirect_uri: cfg.redirectUri,
      response_type: "code",
      scope: YOUTUBE_SCOPES.join(" "),
      access_type: "offline",
      prompt: "consent",
      state
    });
    return res.json({
      authUrl: `https://accounts.google.com/o/oauth2/v2/auth?${params.toString()}`,
      scopes: YOUTUBE_SCOPES,
      expiresInSec: 600
    });
  });

  // OAuth redirect callback handled server-side (never exposes client secret or tokens to browser)
  app.get("/api/youtube/callback", async (req, res) => {
    const cfg = getYoutubeConfig();
    if (!cfg.configured || !store.isConfigured()) {
      return res.status(503).send("YouTube OAuth backend not configured.");
    }
    const code = String(req.query.code || "").trim();
    const state = String(req.query.state || "").trim();
    if (!code || !state) {
      return res.status(400).send("Missing OAuth code or state.");
    }
    const uid = await store.consumeOAuthState(state);
    if (!uid) {
      return res.status(400).send("Invalid or expired OAuth state.");
    }
    try {
      const tokenResp = await fetch("https://oauth2.googleapis.com/token", {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: new URLSearchParams({
          code,
          client_id: cfg.clientId,
          client_secret: cfg.clientSecret,
          redirect_uri: cfg.redirectUri,
          grant_type: "authorization_code"
        }),
        signal: AbortSignal.timeout(15_000)
      });
      const tokens = await tokenResp.json().catch(() => ({}));
      if (!tokenResp.ok || !tokens.access_token) {
        return res.status(502).send("OAuth token exchange failed.");
      }

      // Fetch basic channel metadata
      let channel = null;
      const chResp = await fetch("https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&mine=true", {
        headers: { Authorization: `Bearer ${tokens.access_token}` },
        signal: AbortSignal.timeout(10_000)
      });
      if (chResp.ok) {
        const chData = await chResp.json();
        const item = chData?.items?.[0];
        if (item) {
          channel = {
            id: item.id,
            title: item.snippet?.title || "",
            customUrl: item.snippet?.customUrl || "",
            subscribers: item.statistics?.subscriberCount || "0"
          };
        }
      }

      const payload = {
        encryptedAccessToken: encryptSecret(tokens.access_token),
        accessTokenExpiresAtMs: Date.now() + Number(tokens.expires_in || 3600) * 1000,
        channel,
        connectedAt: new Date().toISOString()
      };
      if (tokens.refresh_token) {
        payload.encryptedRefreshToken = encryptSecret(tokens.refresh_token);
      }
      await store.saveYoutubeVault(uid, payload);
      await store.writeAuditLog({
        uid,
        action: "youtube.oauth.connected",
        resourceType: "youtube_channel",
        resourceId: channel?.id || "unknown",
        status: "OK"
      });
      return res.status(200).send("YouTube account connected to NOVA Creator OS. You may return to the app.");
    } catch (err) {
      return res.status(502).send(`OAuth callback failed: ${redactSecrets(err?.message || "unknown error").slice(0, 120)}`);
    }
  });

  app.delete("/api/youtube/disconnect", requireAuth, async (req, res) => {
    if (!store.isConfigured()) {
      return res.status(503).json({ error: "Firestore persistence is not configured." });
    }
    await store.deleteYoutubeVault(req.user.uid);
    await store.writeAuditLog({
      uid: req.user.uid,
      action: "youtube.oauth.disconnected",
      resourceType: "youtube_channel",
      resourceId: req.user.uid,
      status: "OK"
    });
    return res.json({ status: "DISCONNECTED", connected: false });
  });

  app.get("/api/youtube/drafts", requireAuth, async (req, res) => {
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", drafts: [], error: "Firestore not configured." });
    }
    const drafts = await store.listYoutubeDrafts(req.user.uid, 25);
    return res.json({ drafts });
  });

  app.post("/api/youtube/drafts", requireAuth, async (req, res) => {
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Firestore not configured." });
    }
    const parsed = draftSchema.safeParse(req.body);
    if (!parsed.success) {
      return res.status(400).json({ error: "Invalid YouTube draft payload." });
    }
    const draftId = `ytd_${crypto.randomBytes(6).toString("hex")}`;
    const draft = {
      draftId,
      ownerUid: req.user.uid,
      ...parsed.data,
      status: "DRAFT",
      videoId: "",
      error: "",
      createdAt: new Date().toISOString()
    };
    await store.saveYoutubeDraft(draft);
    await store.writeAuditLog({
      uid: req.user.uid,
      action: "youtube.draft.created",
      resourceType: "youtube_draft",
      resourceId: draftId,
      status: "OK"
    });
    return res.status(201).json(draft);
  });

  // Never publishes without explicit human approval flag AND connected OAuth AND persisted asset
  app.post("/api/youtube/drafts/:draftId/publish", requireAuth, async (req, res) => {
    const cfg = getYoutubeConfig();
    if (!cfg.configured) {
      return res.status(503).json({ status: "DISCONNECTED", error: getYoutubeHealth().message });
    }
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Firestore not configured." });
    }
    const approval = publishApprovalSchema.safeParse(req.body);
    if (!approval.success) {
      return res.status(400).json({ error: "Explicit human approval ({ approved: true }) is required before publishing." });
    }
    const draftId = String(req.params.draftId || "");
    const draft = await store.getYoutubeDraft(draftId);
    if (!draft || draft.ownerUid !== req.user.uid) {
      return res.status(404).json({ error: "YouTube draft not found." });
    }
    if (draft.status === "PUBLISHED") {
      return res.status(409).json({ error: "Draft is already published." });
    }
    const accessToken = await getValidAccessToken(req.user.uid, cfg, store);
    if (!accessToken) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Connect a YouTube channel via OAuth before publishing." });
    }
    if (!draft.assetId) {
      return res.status(400).json({ error: "Draft has no rendered MP4 asset attached yet." });
    }
    // Live resumable upload requires a real storage-backed MP4 stream; fail honestly until asset streaming is wired.
    draft.status = "UPLOAD_PENDING_STORAGE_STREAM";
    draft.error = "Approval recorded. Attach a verified cloud storage MP4 file stream to execute YouTube resumable upload.";
    await store.saveYoutubeDraft(draft);
    await store.writeAuditLog({
      uid: req.user.uid,
      action: "youtube.publish.approved",
      resourceType: "youtube_draft",
      resourceId: draftId,
      status: "BLOCKED_NO_MEDIA_STREAM",
      detail: draft.error
    });
    return res.status(501).json({ status: draft.status, draft, error: draft.error });
  });
}
