import crypto from "node:crypto";
import path from "node:path";
import admin from "firebase-admin";
import { z } from "zod";
import { redactSecrets } from "./crypto-util.mjs";

const ALLOWED_CONTENT_TYPES = new Set([
  "video/mp4",
  "image/png",
  "image/jpeg",
  "image/webp",
  "audio/mpeg",
  "audio/wav",
  "text/vtt",
  "application/json"
]);

const MAX_UPLOAD_BYTES = Math.max(
  1_048_576,
  Math.min(524_288_000, Number(process.env.STORAGE_MAX_BYTES || 262_144_000))
);

const ALLOWED_PROVIDERS = new Set(["gcs", "s3", "r2"]);

export function getStorageConfig() {
  const provider = (process.env.STORAGE_PROVIDER || "").trim().toLowerCase();
  const bucket = (process.env.STORAGE_BUCKET || process.env.RENDER_STORAGE_BUCKET || "").trim();
  const accessKey = (process.env.STORAGE_ACCESS_KEY || "").trim();
  const secretKey = (process.env.STORAGE_SECRET_KEY || "").trim();

  if (!provider && !bucket) {
    return {
      configured: false,
      provider: "none",
      bucket: "",
      uploadReady: false,
      message: "Cloud storage not configured (set STORAGE_PROVIDER and STORAGE_BUCKET)."
    };
  }
  if (!ALLOWED_PROVIDERS.has(provider)) {
    return {
      configured: false,
      provider: provider || "unknown",
      bucket,
      uploadReady: false,
      message: "Unsupported STORAGE_PROVIDER. Use 'gcs', 's3', or 'r2'."
    };
  }
  if (provider === "gcs") {
    const ready = Boolean(bucket && admin.apps.length > 0);
    return {
      configured: ready,
      provider,
      bucket,
      uploadReady: ready,
      message: ready
        ? `GCS bucket '${bucket}' ready via Firebase Admin Storage.`
        : "GCS requires GOOGLE_APPLICATION_CREDENTIALS and STORAGE_BUCKET."
    };
  }
  // S3 / R2 credentials require @aws-sdk/client-s3 & s3-request-presigner installed explicitly
  const hasCreds = Boolean(bucket && accessKey && secretKey);
  return {
    configured: false,
    provider,
    bucket,
    uploadReady: false,
    message: hasCreds
      ? `Provider '${provider}' credentials detected; install @aws-sdk/client-s3 and @aws-sdk/s3-request-presigner to enable live ${provider.toUpperCase()} uploads.`
      : `${provider.toUpperCase()} requires STORAGE_BUCKET, STORAGE_ACCESS_KEY, and STORAGE_SECRET_KEY.`
  };
}

export function getStorageHealth() {
  const cfg = getStorageConfig();
  return {
    status: cfg.configured ? "CONNECTED" : "DISCONNECTED",
    configured: cfg.configured,
    provider: cfg.provider,
    bucketConfigured: Boolean(cfg.bucket),
    uploadReady: cfg.uploadReady,
    maxUploadBytes: MAX_UPLOAD_BYTES,
    message: cfg.message
  };
}

export function validateAssetMetadata({ fileName, contentType, sizeBytes }) {
  const safeName = path.basename(String(fileName || "")).replace(/[^a-zA-Z0-9._-]/g, "_").slice(0, 96);
  if (!safeName || safeName.startsWith(".")) {
    return { ok: false, error: "Invalid file name." };
  }
  const normalizedType = String(contentType || "").toLowerCase().trim();
  if (!ALLOWED_CONTENT_TYPES.has(normalizedType)) {
    return { ok: false, error: `Unsupported content type '${normalizedType}'.` };
  }
  const size = Number(sizeBytes);
  if (!Number.isFinite(size) || size <= 0 || size > MAX_UPLOAD_BYTES) {
    return { ok: false, error: `File size must be between 1 byte and ${MAX_UPLOAD_BYTES} bytes.` };
  }
  return { ok: true, safeName, contentType: normalizedType, sizeBytes: Math.round(size) };
}

export async function uploadFileToStorage({ uid, jobId, localFilePath, fileName, contentType, sizeBytes, store }) {
  const cfg = getStorageConfig();
  if (!cfg.configured || cfg.provider !== "gcs") {
    return { uploaded: false, status: "DISCONNECTED", message: cfg.message, signedUrl: "", expiresAt: "" };
  }
  const meta = validateAssetMetadata({ fileName, contentType, sizeBytes });
  if (!meta.ok) {
    return { uploaded: false, status: "VALIDATION_ERROR", message: meta.error, signedUrl: "", expiresAt: "" };
  }
  try {
    const bucket = admin.storage().bucket(cfg.bucket);
    const assetId = `ast_${crypto.randomBytes(6).toString("hex")}`;
    const objectKey = `nova/${uid}/${jobId}/${assetId}_${meta.safeName}`;
    await bucket.upload(localFilePath, {
      destination: objectKey,
      metadata: {
        contentType: meta.contentType,
        metadata: { ownerUid: uid, jobId, assetId }
      }
    });
    const expiresAtMs = Date.now() + 60 * 60 * 1000;
    const [signedUrl] = await bucket.file(objectKey).getSignedUrl({
      action: "read",
      expires: expiresAtMs
    });
    const record = {
      assetId,
      ownerUid: uid,
      jobId,
      fileName: meta.safeName,
      objectKey,
      contentType: meta.contentType,
      sizeBytes: meta.sizeBytes,
      storageProvider: cfg.provider,
      signedUrlExpiry: new Date(expiresAtMs).toISOString(),
      createdAt: new Date().toISOString()
    };
    if (store.isConfigured()) {
      await store.saveOutputAsset(record);
    }
    return {
      uploaded: true,
      status: "UPLOADED",
      assetId,
      objectKey,
      signedUrl,
      expiresAt: record.signedUrlExpiry,
      message: "File uploaded and signed URL generated."
    };
  } catch (err) {
    return {
      uploaded: false,
      status: "ERROR",
      signedUrl: "",
      expiresAt: "",
      message: redactSecrets(err?.message || "Storage upload failed.").slice(0, 200)
    };
  }
}

const registerUploadSchema = z.object({
  jobId: z.string().regex(/^[a-zA-Z0-9_-]{1,64}$/),
  fileName: z.string().min(1).max(96),
  contentType: z.string().min(3).max(64),
  sizeBytes: z.number().int().positive()
});

export function mountStorageRoutes(app, requireAuth, store) {
  app.get("/api/storage/status", requireAuth, (_req, res) => {
    res.json(getStorageHealth());
  });

  app.get("/api/storage/outputs", requireAuth, async (req, res) => {
    if (!store.isConfigured()) {
      return res.status(503).json({
        status: "DISCONNECTED",
        outputs: [],
        error: "Firestore persistence is not configured; cannot list durable output metadata."
      });
    }
    try {
      const outputs = await store.listOutputAssets(req.user.uid, 40);
      return res.json({ status: "OK", storageStatus: getStorageHealth().status, outputs });
    } catch (err) {
      return res.status(500).json({ error: redactSecrets(err?.message || "Failed to list outputs.").slice(0, 200) });
    }
  });

  app.post("/api/storage/signed-upload", requireAuth, async (req, res) => {
    const cfg = getStorageConfig();
    if (!cfg.configured || cfg.provider !== "gcs") {
      return res.status(503).json({ status: "DISCONNECTED", error: cfg.message });
    }
    const parsed = registerUploadSchema.safeParse(req.body);
    if (!parsed.success) {
      return res.status(400).json({ error: "Invalid asset metadata." });
    }
    const meta = validateAssetMetadata(parsed.data);
    if (!meta.ok) {
      return res.status(400).json({ error: meta.error });
    }
    try {
      const bucket = admin.storage().bucket(cfg.bucket);
      const assetId = `ast_${crypto.randomBytes(6).toString("hex")}`;
      const objectKey = `nova/${req.user.uid}/${parsed.data.jobId}/${assetId}_${meta.safeName}`;
      const expiresAtMs = Date.now() + 15 * 60 * 1000;
      const [uploadUrl] = await bucket.file(objectKey).getSignedUrl({
        version: "v4",
        action: "write",
        expires: expiresAtMs,
        contentType: meta.contentType
      });
      return res.status(200).json({
        assetId,
        objectKey,
        uploadUrl,
        contentType: meta.contentType,
        expiresAt: new Date(expiresAtMs).toISOString()
      });
    } catch (err) {
      return res.status(500).json({ error: redactSecrets(err?.message || "Could not create signed upload URL.").slice(0, 200) });
    }
  });

  app.get("/api/storage/outputs/:assetId/download", requireAuth, async (req, res) => {
    const cfg = getStorageConfig();
    if (!cfg.configured || cfg.provider !== "gcs") {
      return res.status(503).json({ status: "DISCONNECTED", error: cfg.message });
    }
    if (!store.isConfigured()) {
      return res.status(503).json({ status: "DISCONNECTED", error: "Firestore not configured." });
    }
    const assetId = String(req.params.assetId || "");
    if (!/^[a-zA-Z0-9_-]{4,64}$/.test(assetId)) {
      return res.status(400).json({ error: "Invalid assetId." });
    }
    const outputs = await store.listOutputAssets(req.user.uid, 100);
    const match = outputs.find((o) => o.assetId === assetId && o.ownerUid === req.user.uid);
    if (!match) return res.status(404).json({ error: "Asset not found." });
    try {
      const expiresAtMs = Date.now() + 60 * 60 * 1000;
      const [signedUrl] = await admin.storage().bucket(cfg.bucket).file(match.objectKey).getSignedUrl({
        action: "read",
        expires: expiresAtMs
      });
      return res.json({ assetId, signedUrl, expiresAt: new Date(expiresAtMs).toISOString() });
    } catch (err) {
      return res.status(500).json({ error: redactSecrets(err?.message || "Signed download URL failed.").slice(0, 200) });
    }
  });
}
