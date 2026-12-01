import crypto from "node:crypto";

export function authorizeOwnerInteraction(
  { userId, guildId, memberRoleIds = [] },
  { allowedGuildId, ownerIds = [], requiredRoleId = "" }
) {
  if (!allowedGuildId) {
    return {
      ok: false,
      reason: "Server lock not configured: DISCORD_GUILD_ID must be set.",
    };
  }
  if (!guildId || guildId !== allowedGuildId) {
    return {
      ok: false,
      reason: "Akses ditolak: Bot DRX hanya diizinkan berjalan di server Discord resmi yang dikonfigurasi.",
    };
  }
  if (!Array.isArray(ownerIds) || ownerIds.length === 0) {
    return {
      ok: false,
      reason: "Owner allowlist kosong: DISCORD_OWNER_IDS belum dikonfigurasi.",
    };
  }
  if (!userId || !ownerIds.includes(String(userId))) {
    return {
      ok: false,
      reason: "Akses ditolak: Hanya Discord User ID di OWNER_ALLOWLIST yang berhak menjalankan perintah ini.",
    };
  }
  if (requiredRoleId) {
    const hasRole = Array.isArray(memberRoleIds)
      ? memberRoleIds.includes(requiredRoleId)
      : Boolean(memberRoleIds?.has?.(requiredRoleId));
    if (!hasRole) {
      return {
        ok: false,
        reason: "Akses ditolak: Role tambahan DISCORD_OWNER_ROLE_ID tidak terpenuhi.",
      };
    }
  }
  return { ok: true };
}

export class BackendApiClient {
  constructor({ baseUrl, adminSecret, hmacSecret = "", guildId = "" }) {
    this.baseUrl = String(baseUrl || "").replace(/\/+$/, "");
    this.adminSecret = adminSecret || "";
    this.hmacSecret = hmacSecret || adminSecret || "";
    this.guildId = guildId || "";
  }

  async request(method, path, { body = null, discordUserId = "" } = {}) {
    if (!this.baseUrl) {
      throw new Error("DRX_CONTROL_BACKEND_URL is not configured.");
    }
    const rawBody = body == null ? "" : JSON.stringify(body);
    const ts = String(Date.now());
    const nonce = crypto.randomBytes(12).toString("hex");
    const headers = {
      Accept: "application/json",
      Authorization: `Bearer ${this.adminSecret}`,
      "X-Drx-Timestamp": ts,
      "X-Drx-Nonce": nonce,
    };
    if (discordUserId) headers["X-Discord-User-Id"] = String(discordUserId);
    if (this.guildId) headers["X-Discord-Guild-Id"] = String(this.guildId);
    if (this.hmacSecret) {
      const payload = `${ts}.${nonce}.${method.toUpperCase()}.${path}.${rawBody}`;
      headers["X-Drx-Signature"] = crypto
        .createHmac("sha256", this.hmacSecret)
        .update(payload)
        .digest("hex");
    }
    if (body != null) {
      headers["Content-Type"] = "application/json";
    }

    const res = await fetch(`${this.baseUrl}${path}`, {
      method,
      headers,
      body: body != null ? rawBody : undefined,
      signal: AbortSignal.timeout(12_000),
    });
    const text = await res.text();
    let parsed;
    try {
      parsed = text ? JSON.parse(text) : {};
    } catch {
      parsed = { raw: text };
    }
    if (!res.ok) {
      throw new Error(parsed?.error || `Backend HTTP ${res.status}`);
    }
    return parsed;
  }
}
