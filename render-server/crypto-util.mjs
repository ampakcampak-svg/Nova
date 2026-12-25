import crypto from "node:crypto";

export const SECRET_PATTERNS = [
  /AIza[0-9A-Za-z_\-]{20,}/g,
  /gsk_[0-9A-Za-z]{20,}/g,
  /sk-or-[0-9A-Za-z\-_]{20,}/g,
  /sk-[0-9A-Za-z]{20,}/g,
  /ya29\.[0-9A-Za-z\-_]{20,}/g,
  /1\/\/[0-9A-Za-z\-_]{20,}/g,
  /bearer\s+[0-9A-Za-z._\-]{20,}/gi
];

export function redactSecrets(text) {
  let out = String(text || "");
  for (const pat of SECRET_PATTERNS) {
    out = out.replace(pat, "[REDACTED_SECRET]");
  }
  return out;
}

export function getMasterKey() {
  const raw = (process.env.ENCRYPTION_MASTER_KEY || "").trim();
  if (!raw) return null;
  if (/^[0-9a-fA-F]{64}$/.test(raw)) return Buffer.from(raw, "hex");
  try {
    const decoded = Buffer.from(raw, "base64");
    return decoded.length === 32 ? decoded : null;
  } catch {
    return null;
  }
}

export function encryptSecret(plaintext) {
  const key = getMasterKey();
  if (!key) {
    throw new Error("ENCRYPTION_MASTER_KEY (32 bytes hex/base64) is not configured.");
  }
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(String(plaintext), "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();
  return {
    iv: iv.toString("base64"),
    tag: tag.toString("base64"),
    ct: encrypted.toString("base64")
  };
}

export function decryptSecret(record) {
  const key = getMasterKey();
  if (!key) {
    throw new Error("ENCRYPTION_MASTER_KEY is not configured.");
  }
  if (!record || !record.iv || !record.tag || !record.ct) {
    throw new Error("Invalid encrypted record.");
  }
  const decipher = crypto.createDecipheriv("aes-256-gcm", key, Buffer.from(record.iv, "base64"));
  decipher.setAuthTag(Buffer.from(record.tag, "base64"));
  const decrypted = Buffer.concat([
    decipher.update(Buffer.from(record.ct, "base64")),
    decipher.final()
  ]);
  return decrypted.toString("utf8");
}

export function computeHmacSha256(secret, payload) {
  return crypto.createHmac("sha256", secret).update(payload).digest("hex");
}

export function timingSafeEqualHex(a, b) {
  try {
    const ba = Buffer.from(String(a || ""), "hex");
    const bb = Buffer.from(String(b || ""), "hex");
    if (ba.length === 0 || ba.length !== bb.length) return false;
    return crypto.timingSafeEqual(ba, bb);
  } catch {
    return false;
  }
}

export function isBlockedHost(hostname) {
  const h = String(hostname || "").toLowerCase().trim();
  if (!h) return true;
  if (h === "localhost" || h.endsWith(".localhost") || h.endsWith(".local")) return true;
  if (h === "metadata.google.internal") return true;
  // Block bare IPv4 private/loopback/link-local ranges
  const ipv4 = h.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (ipv4) {
    const a = Number(ipv4[1]);
    const b = Number(ipv4[2]);
    if (a === 10 || a === 127 || a === 0) return true;
    if (a === 169 && b === 254) return true;
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a >= 224) return true;
  }
  // Block IPv6 loopback/private literals
  if (h.startsWith("[") || h.includes(":")) return true;
  return false;
}

export function validateHttpsBaseUrl(rawUrl) {
  try {
    const u = new URL(String(rawUrl || "").trim());
    if (u.protocol !== "https:") return { ok: false, reason: "Only HTTPS URLs are permitted." };
    if (isBlockedHost(u.hostname)) return { ok: false, reason: "Private, loopback, or metadata hosts are blocked." };
    return { ok: true, url: u };
  } catch {
    return { ok: false, reason: "Invalid URL format." };
  }
}
