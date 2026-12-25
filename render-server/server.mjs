import express from "express";
import fs from "node:fs/promises";
import path from "node:path";
import crypto from "node:crypto";
import admin from "firebase-admin";
import { z } from "zod";
import { redactSecrets } from "./crypto-util.mjs";
import { createFirestoreStore } from "./firestore-store.mjs";
import { getN8nHealth, mountN8nRoutes } from "./n8n-adapter.mjs";
import { getStorageHealth, mountStorageRoutes, uploadFileToStorage } from "./storage-adapter.mjs";
import { getYoutubeHealth, mountYoutubeRoutes } from "./youtube-adapter.mjs";
import { getAiHealth, mountZeroCostAiRoutes } from "./ai-gateway.mjs";

// Load @hyperframes/producer dynamically so the server reports honestly when not installed yet.
let producer = null;
try {
  producer = await import("@hyperframes/producer");
} catch {
  producer = null;
}

const PORT = Number(process.env.PORT || 8080);
const OUTPUT_DIR = path.resolve(process.env.HYPERFRAMES_OUTPUT_DIR || "/tmp/nova-renders");
const ALLOWED_ORIGINS = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

if (!admin.apps.length && process.env.GOOGLE_APPLICATION_CREDENTIALS) {
  const projectId = (process.env.FIREBASE_PROJECT_ID || "").trim();
  admin.initializeApp(projectId ? { projectId } : undefined);
}

const store = createFirestoreStore();

const app = express();
app.disable("x-powered-by");
app.use(express.json({ limit: "512kb" }));

// Security headers + strict CORS allowlist (never wildcard on authenticated routes)
app.use((req, res, next) => {
  res.setHeader("X-Content-Type-Options", "nosniff");
  res.setHeader("X-Frame-Options", "DENY");
  res.setHeader("Referrer-Policy", "no-referrer");
  res.setHeader("Permissions-Policy", "camera=(), microphone=(), geolocation=()");

  const origin = req.headers.origin;
  if (origin && ALLOWED_ORIGINS.includes(origin)) {
    res.setHeader("Access-Control-Allow-Origin", origin);
    res.setHeader("Vary", "Origin");
    res.setHeader("Access-Control-Allow-Headers", "Authorization, Content-Type, Idempotency-Key");
    res.setHeader("Access-Control-Allow-Methods", "GET, POST, DELETE, OPTIONS");
  }
  if (req.method === "OPTIONS") return res.status(204).end();
  next();
});

// Simple per-IP global rate limit to prevent basic abuse
const ipBuckets = new Map();
app.use((req, res, next) => {
  if (req.path.startsWith("/health") || req.path.startsWith("/api/health")) return next();
  const ip = String(req.headers["x-forwarded-for"] || req.socket.remoteAddress || "unknown").split(",")[0].trim();
  const now = Date.now();
  const hits = (ipBuckets.get(ip) || []).filter((t) => now - t < 60_000);
  if (hits.length >= 120) {
    return res.status(429).json({ error: "Rate limit exceeded." });
  }
  hits.push(now);
  ipBuckets.set(ip, hits);
  next();
});

const renderSchema = z.object({
  compositionId: z.string().regex(/^[a-zA-Z0-9_-]{1,48}$/),
  title: z.string().min(1).max(120),
  width: z.number().int().min(360).max(1920),
  height: z.number().int().min(360).max(1920),
  fps: z.number().int().min(24).max(60),
  durationSec: z.number().min(1).max(120),
  format: z.literal("mp4"),
  includeThreeJs: z.boolean().optional(),
  hasSubtitles: z.boolean().optional(),
  hasNarration: z.boolean().optional(),
  html: z.string().min(20).max(250_000)
});

const planSchema = z.object({
  command: z.string().min(3).max(1200),
  summary: z.string().min(3).max(400),
  estimatedResources: z.string().max(240).default("Unknown"),
  freeTierEligible: z.boolean().default(true),
  steps: z.array(z.object({
    id: z.string().regex(/^[a-zA-Z0-9_-]{1,40}$/),
    title: z.string().min(1).max(120),
    tool: z.string().min(1).max(48),
    dependsOn: z.array(z.string().max(40)).max(12).default([]),
    requiresApproval: z.boolean().default(true),
    status: z.enum(["PENDING", "READY", "BLOCKED_DISCONNECTED", "RUNNING", "COMPLETED", "FAILED", "CANCELLED"]).default("PENDING"),
    detail: z.string().max(300).default("")
  })).min(1).max(20)
});

async function requireAuth(req, res, next) {
  if (!admin.apps.length) {
    return res.status(503).json({
      error: "Server authentication not configured (set GOOGLE_APPLICATION_CREDENTIALS and FIREBASE_PROJECT_ID)."
    });
  }
  const authHeader = req.headers.authorization || "";
  if (!authHeader.startsWith("Bearer ")) {
    return res.status(401).json({ error: "Missing Bearer ID token." });
  }
  try {
    const decoded = await admin.auth().verifyIdToken(authHeader.slice(7));
    req.user = decoded;
    next();
  } catch {
    return res.status(401).json({ error: "Invalid Firebase ID token." });
  }
}

function getRendererHealth() {
  const installed = Boolean(producer && producer.createRenderJob && producer.executeRenderJob);
  return {
    status: installed ? "AVAILABLE" : "DISCONNECTED",
    producerInstalled: installed,
    message: installed
      ? "@hyperframes/producer loaded. Requires headless Chromium and FFmpeg on the host."
      : "@hyperframes/producer is not installed in this environment."
  };
}

function safeJobPath(jobId, fileName) {
  const target = path.resolve(OUTPUT_DIR, jobId, fileName);
  const base = OUTPUT_DIR + path.sep;
  if (!target.startsWith(base)) {
    throw new Error("Path traversal blocked.");
  }
  return target;
}

async function runJob(jobRecord, html) {
  const lockKey = `render:${jobRecord.jobId}`;
  let locked = false;
  try {
    locked = store.isConfigured() ? await store.acquireLock(lockKey, jobRecord.jobId, 300_000) : true;
    if (!locked) return;

    if (!producer || !producer.createRenderJob || !producer.executeRenderJob) {
      jobRecord.status = "FAILED";
      jobRecord.error =
        "HyperFrames producer runtime is not installed. Run inside the production Dockerfile with FFmpeg and Chromium.";
      await store.saveJob(jobRecord).catch(() => {});
      return;
    }

    jobRecord.status = "RENDERING";
    jobRecord.progress = 5;
    jobRecord.message = "Writing composition workspace";
    await store.saveJob(jobRecord);

    const workDir = safeJobPath(jobRecord.jobId, "project");
    const outFile = safeJobPath(jobRecord.jobId, "output.mp4");
    await fs.mkdir(workDir, { recursive: true });
    await fs.writeFile(path.join(workDir, "index.html"), html, "utf8");

    const hfJob = producer.createRenderJob({
      fps: jobRecord.fps,
      quality: "standard",
      format: "mp4"
    });

    // No arbitrary shell execution: uses @hyperframes/producer programmatic API exclusively.
    await producer.executeRenderJob(hfJob, workDir, outFile, (current, msg) => {
      jobRecord.progress = Math.max(5, Math.min(95, Math.round(current?.progress || 0)));
      jobRecord.message = redactSecrets(msg || "Rendering frames").slice(0, 200);
      void store.saveJob({ jobId: jobRecord.jobId, progress: jobRecord.progress, message: jobRecord.message }).catch(() => {});
    });

    const stat = await fs.stat(outFile).catch(() => null);
    if (!stat || stat.size === 0) {
      throw new Error("Render completed without producing a non-empty MP4 file.");
    }

    const uploadResult = await uploadFileToStorage({
      uid: jobRecord.ownerUid,
      jobId: jobRecord.jobId,
      localFilePath: outFile,
      fileName: `${jobRecord.compositionId}.mp4`,
      contentType: "video/mp4",
      sizeBytes: stat.size,
      store
    });

    jobRecord.status = "COMPLETED";
    jobRecord.progress = 100;
    jobRecord.fileSizeBytes = stat.size;
    jobRecord.storageStatus = uploadResult.status;
    jobRecord.assetId = uploadResult.assetId || "";
    jobRecord.outputUrl = uploadResult.uploaded ? uploadResult.signedUrl : "";
    jobRecord.message = uploadResult.message;
    jobRecord.updatedAt = new Date().toISOString();
    await store.saveJob(jobRecord);
    await store.writeAuditLog({
      uid: jobRecord.ownerUid,
      action: "render.completed",
      resourceType: "render_job",
      resourceId: jobRecord.jobId,
      status: uploadResult.uploaded ? "UPLOADED" : "LOCAL_ONLY"
    });
  } catch (err) {
    jobRecord.status = "FAILED";
    jobRecord.progress = 0;
    jobRecord.error = redactSecrets(err?.message || "Render failed").slice(0, 240);
    jobRecord.updatedAt = new Date().toISOString();
    await store.saveJob(jobRecord).catch(() => {});
    await store.writeAuditLog({
      uid: jobRecord.ownerUid,
      action: "render.failed",
      resourceType: "render_job",
      resourceId: jobRecord.jobId,
      status: "ERROR",
      detail: jobRecord.error
    });
  } finally {
    if (locked && store.isConfigured()) {
      await store.releaseLock(lockKey, jobRecord.jobId);
    }
  }
}

// ---- Health Endpoints ----
app.get("/health", async (_req, res) => {
  const firestore = await store.healthCheck();
  const n8n = getN8nHealth();
  const renderer = getRendererHealth();
  const storage = getStorageHealth();
  const youtube = getYoutubeHealth();
  const ai = getAiHealth(store);
  res.json({
    ok: true,
    service: "nova-creator-os-backend",
    timestamp: new Date().toISOString(),
    backend: { status: "ONLINE", nodeVersion: process.version },
    firestore,
    n8n,
    renderer,
    storage,
    youtube,
    ai,
    // Legacy compatibility booleans preserved for existing Android client health checks
    producerInstalled: renderer.producerInstalled,
    authConfigured: admin.apps.length > 0,
    storageConfigured: storage.configured,
    storageUploadImplemented: storage.uploadReady,
    n8nConfigured: n8n.configured,
    youtubeOAuthConfigured: youtube.configured
  });
});

app.get("/api/health/backend", (_req, res) => {
  res.json({ status: "ONLINE", nodeVersion: process.version, timestamp: new Date().toISOString() });
});
app.get("/api/health/firestore", async (_req, res) => {
  const h = await store.healthCheck();
  res.status(h.status === "CONNECTED" ? 200 : 503).json(h);
});
app.get("/api/health/n8n", (_req, res) => {
  const h = getN8nHealth();
  res.status(h.configured ? 200 : 503).json(h);
});
app.get("/api/health/renderer", (_req, res) => {
  const h = getRendererHealth();
  res.status(h.producerInstalled ? 200 : 503).json(h);
});
app.get("/api/health/storage", (_req, res) => {
  const h = getStorageHealth();
  res.status(h.configured ? 200 : 503).json(h);
});
app.get("/api/health/youtube", (_req, res) => {
  const h = getYoutubeHealth();
  res.status(h.configured ? 200 : 503).json(h);
});
app.get("/api/health/ai", (_req, res) => {
  const h = getAiHealth(store);
  res.status(h.status === "READY" ? 200 : 503).json(h);
});

// ---- Persistent Render Jobs ----
app.post("/api/render-jobs", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({
      error: "Persistent Firestore storage is not configured on the server. Refusing ephemeral render queue."
    });
  }
  const parsed = renderSchema.safeParse(req.body);
  if (!parsed.success) {
    return res.status(400).json({ error: "Invalid composition payload." });
  }
  const data = parsed.data;
  const candidateJobId = `hf_${crypto.randomBytes(6).toString("hex")}`;
  const rawIdem = String(req.headers["idempotency-key"] || "").trim();
  if (rawIdem && /^[a-zA-Z0-9_-]{4,64}$/.test(rawIdem)) {
    const claim = await store.claimIdempotencyKey(req.user.uid, `render:${rawIdem}`, candidateJobId);
    if (!claim.claimed && claim.existingResourceId) {
      const existing = await store.getJob(claim.existingResourceId);
      if (existing) {
        const { _html, ownerUid, ...publicView } = existing;
        return res.status(200).json({ ...publicView, deduplicated: true });
      }
    }
  }

  const record = {
    jobId: candidateJobId,
    ownerUid: req.user.uid,
    compositionId: data.compositionId,
    title: data.title,
    fps: data.fps,
    durationSec: data.durationSec,
    width: data.width,
    height: data.height,
    status: "QUEUED",
    progress: 0,
    storageStatus: "PENDING",
    assetId: "",
    message: "Queued on persistent render backend",
    outputUrl: "",
    error: "",
    createdAt: new Date().toISOString(),
    updatedAt: new Date().toISOString(),
    _html: data.html
  };
  await store.saveJob(record);
  await store.writeAuditLog({
    uid: req.user.uid,
    action: "render.queued",
    resourceType: "render_job",
    resourceId: candidateJobId,
    status: "QUEUED"
  });

  void runJob(record, data.html);

  const { _html, ownerUid, ...publicView } = record;
  return res.status(202).json(publicView);
});

app.get("/api/render-jobs", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
  }
  const list = await store.listJobs(req.user.uid, 25);
  return res.json({
    jobs: list.map(({ _html, ownerUid, ...pub }) => pub)
  });
});

app.get("/api/render-jobs/:jobId", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
  }
  const jobId = String(req.params.jobId || "");
  if (!/^[a-zA-Z0-9_-]{4,64}$/.test(jobId)) {
    return res.status(400).json({ error: "Invalid job ID." });
  }
  const record = await store.getJob(jobId);
  if (!record || record.ownerUid !== req.user.uid) {
    return res.status(404).json({ error: "Render job not found." });
  }
  const { _html, ownerUid, ...publicView } = record;
  return res.json(publicView);
});

app.post("/api/render-jobs/:jobId/retry", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
  }
  const jobId = String(req.params.jobId || "");
  if (!/^[a-zA-Z0-9_-]{4,64}$/.test(jobId)) {
    return res.status(400).json({ error: "Invalid job ID." });
  }
  const record = await store.getJob(jobId);
  if (!record || record.ownerUid !== req.user.uid) {
    return res.status(404).json({ error: "Render job not found." });
  }
  if (record.status !== "FAILED") {
    return res.status(409).json({ error: "Only failed jobs can be retried." });
  }
  if (!record._html) {
    return res.status(409).json({ error: "Composition HTML missing; resubmit render job." });
  }
  record.status = "QUEUED";
  record.progress = 0;
  record.error = "";
  record.message = "Retry queued";
  record.updatedAt = new Date().toISOString();
  await store.saveJob(record);

  void runJob(record, record._html);

  const { _html, ownerUid, ...publicView } = record;
  return res.status(202).json(publicView);
});

// ---- Persistent Automation Plans ----
app.get("/api/plans", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
  }
  const plans = await store.listPlans(req.user.uid, 25);
  return res.json({ plans });
});

app.post("/api/plans", requireAuth, async (req, res) => {
  if (!store.isConfigured()) {
    return res.status(503).json({ error: "Persistent Firestore storage is not configured." });
  }
  const parsed = planSchema.safeParse(req.body);
  if (!parsed.success) {
    return res.status(400).json({ error: "Invalid automation plan schema." });
  }
  const planId = `pln_${crypto.randomBytes(6).toString("hex")}`;
  const plan = {
    planId,
    ownerUid: req.user.uid,
    ...parsed.data,
    status: "DRAFT",
    createdAt: new Date().toISOString(),
    updatedAt: new Date().toISOString()
  };
  await store.savePlan(plan);
  await store.writeAuditLog({
    uid: req.user.uid,
    action: "plan.created",
    resourceType: "automation_plan",
    resourceId: planId,
    status: "DRAFT"
  });
  return res.status(201).json(plan);
});

app.post("/api/plans/:planId/approve", requireAuth, async (req, res) => {
  if (!store.isConfigured()) return res.status(503).json({ error: "Firestore not configured." });
  const plan = await store.getPlan(String(req.params.planId || ""));
  if (!plan || plan.ownerUid !== req.user.uid) return res.status(404).json({ error: "Plan not found." });
  if (plan.status !== "DRAFT" && plan.status !== "FAILED") {
    return res.status(409).json({ error: `Plan cannot be approved from status '${plan.status}'.` });
  }
  plan.status = "APPROVED";
  plan.updatedAt = new Date().toISOString();
  await store.savePlan(plan);
  return res.json(plan);
});

app.post("/api/plans/:planId/cancel", requireAuth, async (req, res) => {
  if (!store.isConfigured()) return res.status(503).json({ error: "Firestore not configured." });
  const plan = await store.getPlan(String(req.params.planId || ""));
  if (!plan || plan.ownerUid !== req.user.uid) return res.status(404).json({ error: "Plan not found." });
  plan.status = "CANCELLED";
  plan.updatedAt = new Date().toISOString();
  await store.savePlan(plan);
  return res.json(plan);
});

mountN8nRoutes(app, requireAuth, store);
mountStorageRoutes(app, requireAuth, store);
mountYoutubeRoutes(app, requireAuth, store);
mountZeroCostAiRoutes(app, requireAuth, store);

// Central error handler (never leaks stack traces)
app.use((err, _req, res, _next) => {
  const code = Number(err?.statusCode || 500);
  const msg = redactSecrets(err?.message || "Internal server error.").slice(0, 200);
  console.error(JSON.stringify({ level: "error", code, msg }));
  res.status(code >= 400 && code < 600 ? code : 500).json({ error: msg });
});

app.listen(PORT, () => {
  console.log(JSON.stringify({ level: "info", msg: `NOVA Creator OS backend listening on :${PORT}` }));
});
