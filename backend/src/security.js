import crypto from "node:crypto";
import net from "node:net";

export const VALID_CATEGORIES = new Set([
  "GENERAL",
  "IMPORTANT",
  "UPDATE",
  "EVENT",
  "MAINTENANCE",
  "SECURITY",
  "GAMING_TIPS",
  "FEATURE_NEWS",
  "SYSTEM_NOTICE",
]);

export const VALID_PRIORITIES = new Set(["LOW", "NORMAL", "HIGH", "CRITICAL"]);
export const VALID_AUDIENCES = new Set(["ALL", "OUTDATED", "LATEST"]);

const PRIVATE_HOSTNAME_PATTERNS = [
  /^localhost$/i,
  /\.local$/i,
  /\.internal$/i,
  /^metadata\.google\.internal$/i,
];

function isPrivateIpv4(ip) {
  const parts = ip.split(".").map((n) => Number.parseInt(n, 10));
  if (parts.length !== 4 || parts.some((n) => Number.isNaN(n) || n < 0 || n > 255)) return true;
  const [a, b] = parts;
  if (a === 10 || a === 127 || a === 0) return true;
  if (a === 169 && b === 254) return true;
  if (a === 172 && b >= 16 && b <= 31) return true;
  if (a === 192 && b === 168) return true;
  if (a === 100 && b >= 64 && b <= 127) return true;
  return false;
}

function isPrivateIp(host) {
  const ipVer = net.isIP(host);
  if (ipVer === 4) return isPrivateIpv4(host);
  if (ipVer === 6) {
    const lower = host.toLowerCase();
    return (
      lower === "::1" ||
      lower === "::" ||
      lower.startsWith("fc") ||
      lower.startsWith("fd") ||
      lower.startsWith("fe80")
    );
  }
  return false;
}

export function validateHttpsOrRouteUrl(rawUrl, { allowDeepLink = false } = {}) {
  if (rawUrl == null || String(rawUrl).trim() === "") return { ok: true, value: "" };
  const trimmed = String(rawUrl).trim();
  if (trimmed.length > 1000) return { ok: false, error: "URL exceeds maximum length (1000)." };

  if (allowDeepLink && /^drx:\/\/[a-z0-9_/-]{1,80}$/i.test(trimmed)) {
    return { ok: true, value: trimmed };
  }

  let parsed;
  try {
    parsed = new URL(trimmed);
  } catch {
    return { ok: false, error: "Invalid URL format." };
  }

  if (parsed.protocol !== "https:") {
    return { ok: false, error: "Only HTTPS URLs are permitted." };
  }
  const host = parsed.hostname.toLowerCase();
  if (!host || PRIVATE_HOSTNAME_PATTERNS.some((rx) => rx.test(host)) || isPrivateIp(host)) {
    return { ok: false, error: "Loopback, link-local, or private network hosts are blocked." };
  }
  return { ok: true, value: parsed.toString() };
}

export function sanitizeText(value, maxLen = 2000) {
  if (value == null) return "";
  return String(value)
    .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]/g, "")
    .trim()
    .slice(0, maxLen);
}

export function timingSafeEqualStr(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length === 0 || b.length === 0) {
    return false;
  }
  const bufA = Buffer.from(a, "utf8");
  const bufB = Buffer.from(b, "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

export class SlidingWindowRateLimiter {
  constructor({ windowMs = 60_000, maxRequests = 90 } = {}) {
    this.windowMs = windowMs;
    this.maxRequests = maxRequests;
    this.buckets = new Map();
  }

  check(key) {
    const now = Date.now();
    const bucket = (this.buckets.get(key) || []).filter((ts) => now - ts < this.windowMs);
    if (bucket.length >= this.maxRequests) {
      this.buckets.set(key, bucket);
      return { allowed: false, remaining: 0, retryAfterMs: this.windowMs - (now - bucket[0]) };
    }
    bucket.push(now);
    this.buckets.set(key, bucket);
    if (this.buckets.size > 5000) {
      for (const [k, arr] of this.buckets.entries()) {
        if (arr.every((ts) => now - ts >= this.windowMs)) this.buckets.delete(k);
      }
    }
    return { allowed: true, remaining: this.maxRequests - bucket.length, retryAfterMs: 0 };
  }
}

export class ReplayGuard {
  constructor({ maxSkewMs = 5 * 60_000 } = {}) {
    this.maxSkewMs = maxSkewMs;
    this.seenNonces = new Map();
  }

  verify({ method, path, rawBody, timestampHeader, nonceHeader, signatureHeader, hmacSecret }) {
    if (!hmacSecret) return { ok: true, mode: "bearer-only" };
    if (!timestampHeader && !nonceHeader && !signatureHeader) {
      return { ok: true, mode: "bearer-only" };
    }
    const ts = Number.parseInt(String(timestampHeader || ""), 10);
    if (!Number.isFinite(ts) || Math.abs(Date.now() - ts) > this.maxSkewMs) {
      return { ok: false, error: "Request timestamp is missing or outside replay window." };
    }
    const nonce = sanitizeText(nonceHeader, 128);
    if (!nonce || nonce.length < 8) {
      return { ok: false, error: "Invalid anti-replay nonce." };
    }
    const now = Date.now();
    for (const [k, exp] of this.seenNonces.entries()) {
      if (exp < now) this.seenNonces.delete(k);
    }
    if (this.seenNonces.has(nonce)) {
      return { ok: false, error: "Replay detected: nonce already used." };
    }
    const payload = `${ts}.${nonce}.${method.toUpperCase()}.${path}.${rawBody || ""}`;
    const expected = crypto.createHmac("sha256", hmacSecret).update(payload).digest("hex");
    if (!timingSafeEqualStr(String(signatureHeader || "").toLowerCase(), expected.toLowerCase())) {
      return { ok: false, error: "Invalid HMAC request signature." };
    }
    this.seenNonces.set(nonce, now + this.maxSkewMs);
    return { ok: true, mode: "hmac-anti-replay" };
  }
}

export function verifyOwnerScope(headers, config) {
  const configuredOwners = config.ownerIds || [];
  const configuredGuild = config.guildId || "";
  const callerOwnerId = sanitizeText(headers["x-discord-user-id"], 64);
  const callerGuildId = sanitizeText(headers["x-discord-guild-id"], 64);

  // If request comes from Discord Bot (carries x-discord-user-id or x-discord-guild-id), enforce both strictly!
  if (callerOwnerId || callerGuildId) {
    if (configuredGuild && callerGuildId !== configuredGuild) {
      return { ok: false, error: "Forbidden: Discord server ID does not match configured DISCORD_GUILD_ID." };
    }
    if (configuredOwners.length > 0 && !configuredOwners.includes(callerOwnerId)) {
      return { ok: false, error: "Forbidden: Discord user ID is not in OWNER_ALLOWLIST." };
    }
  }
  return { ok: true, ownerId: callerOwnerId || "admin-api", guildId: callerGuildId || configuredGuild || "api" };
}
