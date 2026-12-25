import crypto from "node:crypto";
import admin from "firebase-admin";
import { redactSecrets } from "./crypto-util.mjs";

const COLLECTIONS = {
  JOBS: "nova_jobs",
  PLANS: "nova_plans",
  IDEMPOTENCY: "nova_idempotency",
  LOCKS: "nova_locks",
  AI_VAULT: "nova_ai_vault",
  OUTPUTS: "nova_outputs",
  AUDIT_LOGS: "nova_audit_logs",
  YT_VAULT: "nova_youtube_vault",
  YT_DRAFTS: "nova_youtube_drafts",
  YT_STATES: "nova_youtube_states"
};

export function createFirestoreStore() {
  let cachedDb = null;

  function getDb() {
    if (!admin.apps.length) return null;
    if (!cachedDb) {
      const databaseId = (process.env.FIREBASE_DATABASE_ID || "").trim();
      cachedDb = databaseId ? admin.firestore(admin.app(), databaseId) : admin.firestore();
    }
    return cachedDb;
  }

  function isConfigured() {
    return Boolean(getDb());
  }

  async function healthCheck() {
    const db = getDb();
    if (!db) {
      return {
        status: "DISCONNECTED",
        configured: false,
        message: "Firestore Admin is not configured (set GOOGLE_APPLICATION_CREDENTIALS and FIREBASE_PROJECT_ID)."
      };
    }
    try {
      await db.collection(COLLECTIONS.JOBS).limit(1).get();
      return {
        status: "CONNECTED",
        configured: true,
        databaseId: (process.env.FIREBASE_DATABASE_ID || "(default)").trim(),
        message: "Firestore Admin read check succeeded."
      };
    } catch (err) {
      return {
        status: "ERROR",
        configured: true,
        message: redactSecrets(err?.message || "Firestore health check failed.").slice(0, 200)
      };
    }
  }

  function requireDb() {
    const db = getDb();
    if (!db) {
      const err = new Error(
        "Persistent Firestore storage is not configured on the server. Refusing to pretend in-memory data is durable."
      );
      err.statusCode = 503;
      throw err;
    }
    return db;
  }

  // ---- Audit Logs ----
  async function writeAuditLog({ uid, action, resourceType, resourceId, status, detail = "" }) {
    const db = getDb();
    const safeEntry = {
      uid: String(uid || "system"),
      action: String(action || "unknown").slice(0, 64),
      resourceType: String(resourceType || "system").slice(0, 40),
      resourceId: String(resourceId || "").slice(0, 80),
      status: String(status || "INFO").slice(0, 32),
      detail: redactSecrets(detail).slice(0, 300),
      createdAt: new Date().toISOString()
    };
    console.log(JSON.stringify({ level: "audit", ...safeEntry }));
    if (!db) return;
    try {
      const id = `aud_${crypto.randomBytes(8).toString("hex")}`;
      await db.collection(COLLECTIONS.AUDIT_LOGS).doc(id).set(safeEntry);
    } catch {
      // Never crash primary request flow on secondary audit write failure
    }
  }

  // ---- Idempotency Keys (atomic create) ----
  async function claimIdempotencyKey(uid, rawKey, resourceId) {
    const db = requireDb();
    const docId = crypto.createHash("sha256").update(`${uid}:${rawKey}`).digest("hex").slice(0, 40);
    const ref = db.collection(COLLECTIONS.IDEMPOTENCY).doc(docId);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) {
        const data = snap.data();
        return { claimed: false, existingResourceId: data?.resourceId || "" };
      }
      tx.set(ref, {
        uid,
        resourceId,
        createdAt: new Date().toISOString()
      });
      return { claimed: true, existingResourceId: resourceId };
    });
  }

  // ---- Execution Locks (TTL lease) ----
  async function acquireLock(lockKey, ownerId, ttlMs = 120_000) {
    const db = requireDb();
    const docId = crypto.createHash("sha256").update(lockKey).digest("hex").slice(0, 40);
    const ref = db.collection(COLLECTIONS.LOCKS).doc(docId);
    const now = Date.now();
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (snap.exists) {
        const data = snap.data();
        if (Number(data?.expiresAtMs || 0) > now && data?.ownerId !== ownerId) {
          return false;
        }
      }
      tx.set(ref, { ownerId, expiresAtMs: now + ttlMs, updatedAt: new Date().toISOString() });
      return true;
    });
  }

  async function releaseLock(lockKey, ownerId) {
    const db = getDb();
    if (!db) return;
    const docId = crypto.createHash("sha256").update(lockKey).digest("hex").slice(0, 40);
    const ref = db.collection(COLLECTIONS.LOCKS).doc(docId);
    try {
      await db.runTransaction(async (tx) => {
        const snap = await tx.get(ref);
        if (snap.exists && snap.data()?.ownerId === ownerId) {
          tx.delete(ref);
        }
      });
    } catch {
      // Lock naturally expires after TTL
    }
  }

  // ---- Render Jobs ----
  async function saveJob(job) {
    const db = requireDb();
    await db.collection(COLLECTIONS.JOBS).doc(job.jobId).set(job, { merge: true });
    return job;
  }

  async function getJob(jobId) {
    const db = requireDb();
    const snap = await db.collection(COLLECTIONS.JOBS).doc(jobId).get();
    return snap.exists ? snap.data() : null;
  }

  async function listJobs(uid, limit = 25) {
    const db = requireDb();
    const snap = await db
      .collection(COLLECTIONS.JOBS)
      .where("ownerUid", "==", uid)
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data()).sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
  }

  // ---- Automation Plans ----
  async function savePlan(plan) {
    const db = requireDb();
    await db.collection(COLLECTIONS.PLANS).doc(plan.planId).set(plan, { merge: true });
    return plan;
  }

  async function getPlan(planId) {
    const db = requireDb();
    const snap = await db.collection(COLLECTIONS.PLANS).doc(planId).get();
    return snap.exists ? snap.data() : null;
  }

  async function listPlans(uid, limit = 25) {
    const db = requireDb();
    const snap = await db
      .collection(COLLECTIONS.PLANS)
      .where("ownerUid", "==", uid)
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data()).sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
  }

  // ---- Zero-Cost AI Vault ----
  async function getAiVault(uid) {
    const db = requireDb();
    const snap = await db.collection(COLLECTIONS.AI_VAULT).doc(uid).get();
    return snap.exists ? snap.data() : null;
  }

  async function saveAiVault(uid, data) {
    const db = requireDb();
    await db.collection(COLLECTIONS.AI_VAULT).doc(uid).set(
      { ...data, updatedAt: new Date().toISOString() },
      { merge: true }
    );
  }

  // ---- Output Assets Metadata ----
  async function saveOutputAsset(asset) {
    const db = requireDb();
    await db.collection(COLLECTIONS.OUTPUTS).doc(asset.assetId).set(asset, { merge: true });
    return asset;
  }

  async function listOutputAssets(uid, limit = 40) {
    const db = requireDb();
    const snap = await db
      .collection(COLLECTIONS.OUTPUTS)
      .where("ownerUid", "==", uid)
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data()).sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
  }

  // ---- YouTube OAuth Vault & Drafts ----
  async function saveYoutubeVault(uid, data) {
    const db = requireDb();
    await db.collection(COLLECTIONS.YT_VAULT).doc(uid).set(
      { ...data, updatedAt: new Date().toISOString() },
      { merge: true }
    );
  }

  async function getYoutubeVault(uid) {
    const db = requireDb();
    const snap = await db.collection(COLLECTIONS.YT_VAULT).doc(uid).get();
    return snap.exists ? snap.data() : null;
  }

  async function deleteYoutubeVault(uid) {
    const db = requireDb();
    await db.collection(COLLECTIONS.YT_VAULT).doc(uid).delete();
  }

  async function saveOAuthState(state, uid, ttlMs = 600_000) {
    const db = requireDb();
    await db.collection(COLLECTIONS.YT_STATES).doc(state).set({
      uid,
      expiresAtMs: Date.now() + ttlMs,
      createdAt: new Date().toISOString()
    });
  }

  async function consumeOAuthState(state) {
    const db = requireDb();
    const ref = db.collection(COLLECTIONS.YT_STATES).doc(state);
    return db.runTransaction(async (tx) => {
      const snap = await tx.get(ref);
      if (!snap.exists) return null;
      const data = snap.data();
      tx.delete(ref);
      if (Number(data?.expiresAtMs || 0) < Date.now()) return null;
      return data?.uid || null;
    });
  }

  async function saveYoutubeDraft(draft) {
    const db = requireDb();
    await db.collection(COLLECTIONS.YT_DRAFTS).doc(draft.draftId).set(draft, { merge: true });
    return draft;
  }

  async function getYoutubeDraft(draftId) {
    const db = requireDb();
    const snap = await db.collection(COLLECTIONS.YT_DRAFTS).doc(draftId).get();
    return snap.exists ? snap.data() : null;
  }

  async function listYoutubeDrafts(uid, limit = 25) {
    const db = requireDb();
    const snap = await db
      .collection(COLLECTIONS.YT_DRAFTS)
      .where("ownerUid", "==", uid)
      .limit(limit)
      .get();
    return snap.docs.map((d) => d.data()).sort((a, b) => String(b.createdAt || "").localeCompare(String(a.createdAt || "")));
  }

  return {
    isConfigured,
    healthCheck,
    writeAuditLog,
    claimIdempotencyKey,
    acquireLock,
    releaseLock,
    saveJob,
    getJob,
    listJobs,
    savePlan,
    getPlan,
    listPlans,
    getAiVault,
    saveAiVault,
    saveOutputAsset,
    listOutputAssets,
    saveYoutubeVault,
    getYoutubeVault,
    deleteYoutubeVault,
    saveOAuthState,
    consumeOAuthState,
    saveYoutubeDraft,
    getYoutubeDraft,
    listYoutubeDrafts
  };
}
