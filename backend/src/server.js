import crypto from "node:crypto";
import http from "node:http";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { pickNextAutoInfoItem } from "./autoInfoBot.js";
import { FirebaseBridge } from "./firebaseBridge.js";
import {
  ReplayGuard,
  SlidingWindowRateLimiter,
  VALID_AUDIENCES,
  VALID_CATEGORIES,
  VALID_PRIORITIES,
  sanitizeText,
  timingSafeEqualStr,
  validateHttpsOrRouteUrl,
  verifyOwnerScope,
} from "./security.js";
import { DrxPersistentStore } from "./storage.js";

const MAX_JSON_BYTES = 256 * 1024;

function readJsonBody(req) {
  return new Promise((resolve, reject) => {
    const chunks = [];
    let total = 0;
    req.on("data", (chunk) => {
      total += chunk.length;
      if (total > MAX_JSON_BYTES) {
        reject(Object.assign(new Error("Payload too large"), { statusCode: 413 }));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on("end", () => {
      const raw = Buffer.concat(chunks).toString("utf8");
      if (!raw.trim()) {
        resolve({ raw: "", json: {} });
        return;
      }
      try {
        resolve({ raw, json: JSON.parse(raw) });
      } catch {
        reject(Object.assign(new Error("Invalid JSON body"), { statusCode: 400 }));
      }
    });
    req.on("error", reject);
  });
}

function sendJson(res, statusCode, body, extraHeaders = {}) {
  const payload = JSON.stringify(body);
  res.writeHead(statusCode, {
    "Content-Type": "application/json; charset=utf-8",
    "Cache-Control": "no-store",
    "X-Content-Type-Options": "nosniff",
    ...extraHeaders,
  });
  res.end(payload);
}

function getClientIp(req) {
  const forwarded = req.headers["x-forwarded-for"];
  if (typeof forwarded === "string" && forwarded.trim()) {
    return forwarded.split(",")[0].trim();
  }
  return req.socket?.remoteAddress || "unknown";
}

function isAnnouncementVisibleNow(item, { now = Date.now(), versionCode = null, includeInactive = false } = {}) {
  if (!includeInactive) {
    if (!item.enabled) return false;
    if (item.publishDate && item.publishDate > now) return false;
    if (item.expirationDate && item.expirationDate <= now) return false;
  }
  if (versionCode != null && item.targetVersion) {
    const target = sanitizeText(item.targetVersion, 32);
    if (target.startsWith("<")) {
      const maxVer = Number.parseInt(target.slice(1), 10);
      if (Number.isFinite(maxVer) && versionCode >= maxVer) return false;
    } else if (target.startsWith(">=")) {
      const minVer = Number.parseInt(target.slice(2), 10);
      if (Number.isFinite(minVer) && versionCode < minVer) return false;
    }
  }
  return true;
}

export async function createDrxControlApp(customConfig = {}) {
  const config = {
    dataFile: customConfig.dataFile || process.env.DRX_BACKEND_DATA_FILE || "./data/drx-control-db.json",
    adminSecret: customConfig.adminSecret ?? process.env.DRX_ADMIN_API_SECRET ?? "",
    hmacSecret: customConfig.hmacSecret ?? process.env.DRX_ADMIN_HMAC_SECRET ?? "",
    guildId: sanitizeText(customConfig.guildId ?? process.env.DISCORD_GUILD_ID ?? "", 64),
    ownerIds: (customConfig.ownerIds ?? (process.env.DISCORD_OWNER_IDS || "").split(","))
      .map((s) => sanitizeText(s, 64))
      .filter(Boolean),
    allowedOrigins: (customConfig.allowedOrigins ?? (process.env.DRX_ALLOWED_ORIGINS || "").split(","))
      .map((s) => s.trim())
      .filter(Boolean),
    firebaseProjectId: customConfig.firebaseProjectId ?? process.env.FIREBASE_PROJECT_ID ?? "",
    firestoreDatabaseId: customConfig.firestoreDatabaseId ?? process.env.FIRESTORE_DATABASE_ID ?? "",
    credentialsPath: customConfig.credentialsPath ?? process.env.GOOGLE_APPLICATION_CREDENTIALS ?? "",
    serviceAccountRaw: customConfig.serviceAccountRaw ?? process.env.FCM_SERVICE_ACCOUNT ?? "",
    geminiApiKey: sanitizeText(customConfig.geminiApiKey ?? process.env.GEMINI_API_KEY ?? "", 256),
    geminiChatModel: sanitizeText(
      customConfig.geminiChatModel ?? process.env.DRX_GEMINI_CHAT_MODEL ?? "gemini-2.5-flash",
      64
    ),
    geminiImageModel: sanitizeText(
      customConfig.geminiImageModel ?? process.env.DRX_GEMINI_IMAGE_MODEL ?? "gemini-2.5-flash-image",
      64
    ),
    enableBackgroundScheduler: customConfig.enableBackgroundScheduler ?? true,
  };

  if (!config.hmacSecret && config.adminSecret) {
    config.hmacSecret = config.adminSecret;
  }

  const store = new DrxPersistentStore(config.dataFile);
  await store.init();

  const firebaseBridge = new FirebaseBridge();
  await firebaseBridge.init({
    serviceAccountRaw: config.serviceAccountRaw,
    credentialsPath: config.credentialsPath,
    projectId: config.firebaseProjectId,
    databaseId: config.firestoreDatabaseId,
  });

  const publicLimiter = new SlidingWindowRateLimiter({ windowMs: 60_000, maxRequests: 120 });
  const adminLimiter = new SlidingWindowRateLimiter({ windowMs: 60_000, maxRequests: 60 });
  const replayGuard = new ReplayGuard();

  async function recordAudit({ command, ownerId, guildId, action, target, result }) {
    const entry = {
      actionId: crypto.randomUUID(),
      command: sanitizeText(command, 64),
      ownerId: sanitizeText(ownerId, 64),
      guildId: sanitizeText(guildId, 64),
      action: sanitizeText(action, 80),
      target: sanitizeText(target, 160),
      timestamp: Date.now(),
      result: sanitizeText(result, 24),
    };
    await store.mutate((db) => {
      db.auditLogs.unshift(entry);
      if (db.auditLogs.length > 500) db.auditLogs.length = 500;
    });
    await firebaseBridge.syncCollectionDoc("audit_logs", entry.actionId, entry);
    return entry;
  }

  async function publishAutoInfoItem({ ownerId = "drx-auto-info-bot", categoryFilter = null } = {}) {
    const picked = pickNextAutoInfoItem({
      enabledCategories: store.data.autoInfo.enabledCategories,
      recentKeys: store.data.autoInfo.recentKeys,
      categoryFilter,
    });
    const now = Date.now();
    const announcement = {
      id: `auto_${now}_${crypto.randomBytes(3).toString("hex")}`,
      title: picked.title,
      description: picked.description,
      category: VALID_CATEGORIES.has(picked.category) ? picked.category : "GAMING_TIPS",
      imageUrl: "",
      buttonText: "Buka di DRX",
      buttonUrl: picked.deepLink,
      priority: "NORMAL",
      targetVersion: "",
      targetAudience: "ALL",
      showOnce: true,
      soundEnabled: false,
      enabled: true,
      isPopup: false,
      publishDate: now,
      expirationDate: now + 7 * 24 * 60 * 60 * 1000,
      publishedAt: now,
      createdAt: now,
      updatedAt: now,
      createdBy: ownerId,
      updatedBy: ownerId,
      viewCount: 0,
      source: "AUTO_INFO_BOT",
    };

    await store.mutate((db) => {
      db.announcements.unshift(announcement);
      if (db.announcements.length > 300) db.announcements.length = 300;
      db.autoInfo.recentKeys = [...db.autoInfo.recentKeys.slice(-15), picked.key];
      db.autoInfo.lastPublishedAt = now;
      db.autoInfo.totalPublished += 1;
    });
    await firebaseBridge.syncCollectionDoc("announcements", announcement.id, announcement);
    await recordAudit({
      command: "/autoinfo",
      ownerId,
      guildId: config.guildId || "scheduler",
      action: "AUTO_INFO_PUBLISH",
      target: `${announcement.id} (${picked.key})`,
      result: "SUCCESS",
    });
    return announcement;
  }

  async function runSchedulerTick() {
    const now = Date.now();
    let changed = [];
    await store.mutate((db) => {
      for (const item of db.announcements) {
        if (item.scheduled && !item.enabled && item.publishDate <= now) {
          item.enabled = true;
          item.scheduled = false;
          item.publishedAt = now;
          item.updatedAt = now;
          changed.push(item);
        }
      }
    });
    for (const item of changed) {
      await firebaseBridge.syncCollectionDoc("announcements", item.id, item);
      if (item.sendPush) {
        await firebaseBridge.sendPushNotification({
          type: "NEW_ANNOUNCEMENT",
          title: item.title,
          body: item.description,
          data: { announcementId: item.id, category: item.category, deepLink: item.buttonUrl || "" },
        });
      }
    }

    const ai = store.data.autoInfo;
    if (ai.enabled) {
      const intervalMs = Math.max(60, ai.intervalMinutes || 720) * 60_000;
      if (!ai.lastPublishedAt || now - ai.lastPublishedAt >= intervalMs) {
        await publishAutoInfoItem();
      }
    }
  }

  let schedulerTimer = null;
  if (config.enableBackgroundScheduler) {
    schedulerTimer = setInterval(() => {
      runSchedulerTick().catch(() => {});
    }, 30_000);
    schedulerTimer.unref?.();
  }

  function authenticateAdmin(req, urlPath, rawBody) {
    if (!config.adminSecret) {
      return {
        ok: false,
        status: 503,
        error: "Server DRX_ADMIN_API_SECRET is not configured.",
      };
    }
    const authHeader = req.headers.authorization || "";
    const bearer = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : "";
    if (!timingSafeEqualStr(bearer, config.adminSecret)) {
      return { ok: false, status: 401, error: "Unauthorized: Invalid admin token." };
    }
    const replay = replayGuard.verify({
      method: req.method,
      path: urlPath,
      rawBody,
      timestampHeader: req.headers["x-drx-timestamp"],
      nonceHeader: req.headers["x-drx-nonce"],
      signatureHeader: req.headers["x-drx-signature"],
      hmacSecret: config.hmacSecret,
    });
    if (!replay.ok) {
      return { ok: false, status: 401, error: replay.error };
    }
    const ownerCheck = verifyOwnerScope(req.headers, config);
    if (!ownerCheck.ok) {
      return { ok: false, status: 403, error: ownerCheck.error };
    }
    return { ok: true, actor: ownerCheck };
  }

  function buildStatisticsSnapshot() {
    const db = store.data;
    const now = Date.now();
    const activeAnnouncements = db.announcements.filter((a) => isAnnouncementVisibleNow(a, { now }));
    const scheduledAnnouncements = db.announcements.filter((a) => a.scheduled && a.publishDate > now);
    const totalViews = db.announcements.reduce((sum, a) => sum + (a.viewCount || 0), 0);

    const devices = Object.values(db.devices || {});
    const sevenDaysAgo = now - 7 * 24 * 60 * 60 * 1000;
    const activeDevices = devices.filter((d) => (d.lastActiveAt || 0) >= sevenDaysAgo);
    const latestCode = db.appConfig.latestVersionCode || 11;
    const latestVersionDevices = devices.filter((d) => Number(d.appVersionCode || 0) >= latestCode);
    const outdatedDevices = devices.filter((d) => Number(d.appVersionCode || 0) < latestCode);

    return {
      totalAnnouncements: db.announcements.length,
      activeAnnouncements: activeAnnouncements.length,
      scheduledAnnouncements: scheduledAnnouncements.length,
      totalAnnouncementViews: totalViews,
      totalFeedback: db.feedback.length,
      totalRegisteredDevices: devices.length,
      activeDevices7d: activeDevices.length,
      latestVersionUsers: latestVersionDevices.length,
      outdatedVersionUsers: outdatedDevices.length,
      latestVersionName: db.appConfig.latestVersionName,
      latestVersionCode: db.appConfig.latestVersionCode,
      maintenanceEnabled: db.appConfig.maintenanceEnabled,
      autoInfoEnabled: db.autoInfo.enabled,
      autoInfoPublished: db.autoInfo.totalPublished,
      botStatus: db.botStatus,
      firebaseConnected: firebaseBridge.enabled,
    };
  }

  const server = http.createServer(async (req, res) => {
    const origin = req.headers.origin;
    const corsHeaders = {};
    if (origin && config.allowedOrigins.includes(origin)) {
      corsHeaders["Access-Control-Allow-Origin"] = origin;
      corsHeaders["Vary"] = "Origin";
    }

    if (req.method === "OPTIONS") {
      res.writeHead(204, {
        ...corsHeaders,
        "Access-Control-Allow-Methods": "GET,POST,PATCH,DELETE,OPTIONS",
        "Access-Control-Allow-Headers":
          "Content-Type,Authorization,X-Drx-Timestamp,X-Drx-Nonce,X-Drx-Signature,X-Discord-User-Id,X-Discord-Guild-Id",
      });
      res.end();
      return;
    }

    const urlObj = new URL(req.url || "/", `http://${req.headers.host || "localhost"}`);
    const pathname = urlObj.pathname;
    const clientIp = getClientIp(req);
    const isAdminRoute = pathname.startsWith("/api/v1/admin/");
    const limiter = isAdminRoute ? adminLimiter : publicLimiter;
    const rate = limiter.check(`${clientIp}:${isAdminRoute ? "admin" : "pub"}`);
    if (!rate.allowed) {
      sendJson(
        res,
        429,
        { ok: false, error: "Too many requests. Please slow down." },
        { ...corsHeaders, "Retry-After": String(Math.ceil(rate.retryAfterMs / 1000)) }
      );
      return;
    }

    try {
      const { raw, json } =
        req.method === "POST" || req.method === "PATCH" || req.method === "PUT"
          ? await readJsonBody(req)
          : { raw: "", json: {} };

      // 1. Health
      if (req.method === "GET" && pathname === "/api/v1/health") {
        sendJson(
          res,
          200,
          {
            ok: true,
            status: "healthy",
            service: "drx-control-backend",
            version: "1.60.0",
            timestamp: Date.now(),
            database: { status: "connected", announcements: store.data.announcements.length },
            firebase: { configured: firebaseBridge.enabled, detail: firebaseBridge.reason },
            bot: store.data.botStatus,
          },
          corsHeaders
        );
        return;
      }

      // 2. Unified Android Bootstrap Endpoint (config + latest update + active announcements)
      if (req.method === "GET" && pathname === "/api/v1/control/bootstrap") {
        const now = Date.now();
        const verParam = urlObj.searchParams.get("versionCode");
        const versionCode = verParam ? Number.parseInt(verParam, 10) : null;
        const activeList = store.data.announcements
          .filter((a) => isAnnouncementVisibleNow(a, { now, versionCode }))
          .slice(0, 50);
        const latestUpdate = store.data.appUpdates[0] || null;
        sendJson(
          res,
          200,
          {
            ok: true,
            serverTime: now,
            config: store.data.appConfig,
            latestUpdate,
            announcements: activeList,
          },
          corsHeaders
        );
        return;
      }

      // 3. Public Announcements
      if (req.method === "GET" && pathname === "/api/v1/announcements") {
        const now = Date.now();
        const cat = sanitizeText(urlObj.searchParams.get("category"), 40).toUpperCase();
        const includeInactive = urlObj.searchParams.get("includeInactive") === "true";
        const verParam = urlObj.searchParams.get("versionCode");
        const versionCode = verParam ? Number.parseInt(verParam, 10) : null;

        let list = store.data.announcements.filter((a) =>
          isAnnouncementVisibleNow(a, { now, versionCode, includeInactive })
        );
        if (cat && VALID_CATEGORIES.has(cat)) {
          list = list.filter((a) => a.category === cat);
        }
        sendJson(res, 200, { ok: true, count: list.length, items: list }, corsHeaders);
        return;
      }

      if (req.method === "GET" && pathname === "/api/v1/announcements/latest") {
        const now = Date.now();
        const latest =
          store.data.announcements.find((a) => isAnnouncementVisibleNow(a, { now })) || null;
        sendJson(res, 200, { ok: true, item: latest }, corsHeaders);
        return;
      }

      const announceMatch = pathname.match(/^\/api\/v1\/announcements\/([^/]+)$/);
      if (req.method === "GET" && announceMatch) {
        const id = decodeURIComponent(announceMatch[1]);
        const found = store.data.announcements.find((a) => a.id === id);
        if (!found) {
          sendJson(res, 404, { ok: false, error: "Announcement not found." }, corsHeaders);
          return;
        }
        sendJson(res, 200, { ok: true, item: found }, corsHeaders);
        return;
      }

      const viewMatch = pathname.match(/^\/api\/v1\/announcements\/([^/]+)\/view$/);
      if (req.method === "POST" && viewMatch) {
        const id = decodeURIComponent(viewMatch[1]);
        let found = false;
        await store.mutate((db) => {
          const item = db.announcements.find((a) => a.id === id);
          if (item) {
            item.viewCount = (item.viewCount || 0) + 1;
            found = true;
          }
        });
        if (!found) {
          sendJson(res, 404, { ok: false, error: "Announcement not found." }, corsHeaders);
          return;
        }
        sendJson(res, 200, { ok: true }, corsHeaders);
        return;
      }

      // 4. Latest App Update
      if (req.method === "GET" && pathname === "/api/v1/updates/latest") {
        sendJson(
          res,
          200,
          {
            ok: true,
            config: store.data.appConfig,
            latestUpdate: store.data.appUpdates[0] || null,
            updates: store.data.appUpdates.slice(0, 10),
          },
          corsHeaders
        );
        return;
      }

      // 5. Device Telemetry & Optional FCM Token Registration
      if (req.method === "POST" && pathname === "/api/v1/devices/register") {
        const installationId = sanitizeText(json.installationId, 128);
        const appVersion = sanitizeText(json.appVersion, 32);
        const appVersionCode = Number.parseInt(String(json.appVersionCode || "0"), 10);
        const fcmToken = sanitizeText(json.fcmToken, 512);
        if (!installationId || !appVersion || !Number.isFinite(appVersionCode) || appVersionCode <= 0) {
          sendJson(res, 400, { ok: false, error: "Invalid device registration payload." }, corsHeaders);
          return;
        }
        const deviceDoc = {
          installationId,
          fcmToken,
          appVersion,
          appVersionCode,
          lastActiveAt: Date.now(),
          notificationPreferences:
            json.notificationPreferences && typeof json.notificationPreferences === "object"
              ? json.notificationPreferences
              : {},
        };
        await store.mutate((db) => {
          db.devices[installationId] = deviceDoc;
        });
        await firebaseBridge.syncCollectionDoc("devices", installationId, deviceDoc);
        sendJson(res, 200, { ok: true }, corsHeaders);
        return;
      }

      // 6. Public Feedback
      if (req.method === "POST" && pathname === "/api/v1/feedback") {
        const category = sanitizeText(json.category || "GENERAL", 40);
        const message = sanitizeText(json.message, 1500);
        const appVersion = sanitizeText(json.appVersion || "", 32);
        const source = sanitizeText(json.source || "android", 32);
        if (message.length < 3) {
          sendJson(res, 400, { ok: false, error: "Feedback message must be at least 3 characters." }, corsHeaders);
          return;
        }
        const entry = {
          id: `fb_${Date.now()}_${crypto.randomBytes(3).toString("hex")}`,
          category,
          message,
          appVersion,
          source,
          createdAt: Date.now(),
        };
        await store.mutate((db) => {
          db.feedback.unshift(entry);
          if (db.feedback.length > 300) db.feedback.length = 300;
        });
        await firebaseBridge.syncCollectionDoc("feedback", entry.id, entry);
        sendJson(res, 201, { ok: true, id: entry.id }, corsHeaders);
        return;
      }

      // 7. Server-Side Gemini AI Status & Proxy (key stays strictly on server)
      if (req.method === "GET" && pathname === "/api/v1/ai/status") {
        const configured = Boolean(config.geminiApiKey);
        sendJson(
          res,
          200,
          {
            ok: true,
            configured,
            chatModel: config.geminiChatModel,
            imageModel: config.geminiImageModel,
            message: configured
              ? "Server Gemini proxy aktif."
              : "GEMINI_API_KEY belum diatur di server; gunakan Firebase AI Logic di perangkat.",
          },
          corsHeaders
        );
        return;
      }

      if (req.method === "POST" && pathname === "/api/v1/ai/chat") {
        const prompt = sanitizeText(json.prompt, 8000);
        if (!prompt) {
          sendJson(res, 400, { ok: false, error: "Prompt is required." }, corsHeaders);
          return;
        }
        if (!config.geminiApiKey) {
          sendJson(
            res,
            503,
            {
              ok: false,
              error: "Server GEMINI_API_KEY belum dikonfigurasi. Gunakan Firebase AI Logic atau atur secret di server.",
            },
            corsHeaders
          );
          return;
        }
        const history = Array.isArray(json.history) ? json.history.slice(-12) : [];
        const telemetryContext = sanitizeText(json.telemetryContext || "", 600);
        const contents = [];
        for (const item of history) {
          const text = sanitizeText(item?.text, 4000);
          if (!text) continue;
          const role = item?.role === "model" ? "model" : "user";
          contents.push({ role, parts: [{ text }] });
        }
        const finalPrompt = telemetryContext
          ? `[Live Telemetry]\n${telemetryContext}\n\n[User]\n${prompt}`
          : prompt;
        contents.push({ role: "user", parts: [{ text: finalPrompt }] });

        const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
          config.geminiChatModel
        )}:generateContent`;
        const aiRes = await fetch(endpoint, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": config.geminiApiKey,
          },
          body: JSON.stringify({
            systemInstruction: {
              parts: [
                {
                  text: "You are DRXBOT, technical Android gaming assistant for DRX GAME TURBO PRO. Be concise, honest, and accurate.",
                },
              ],
            },
            contents,
          }),
        });
        const aiData = await aiRes.json().catch(() => ({}));
        if (!aiRes.ok) {
          sendJson(
            res,
            aiRes.status,
            { ok: false, error: aiData?.error?.message || `Gemini HTTP ${aiRes.status}` },
            corsHeaders
          );
          return;
        }
        const replyText =
          aiData?.candidates?.[0]?.content?.parts
            ?.map((p) => p?.text || "")
            .join("")
            .trim() || "";
        if (!replyText) {
          sendJson(res, 502, { ok: false, error: "Gemini returned an empty response." }, corsHeaders);
          return;
        }
        sendJson(
          res,
          200,
          { ok: true, text: replyText, modelUsed: config.geminiChatModel, usage: aiData?.usageMetadata || null },
          corsHeaders
        );
        return;
      }

      if (req.method === "POST" && pathname === "/api/v1/ai/image") {
        const prompt = sanitizeText(json.prompt, 4000);
        if (!prompt) {
          sendJson(res, 400, { ok: false, error: "Prompt is required." }, corsHeaders);
          return;
        }
        if (!config.geminiApiKey) {
          sendJson(
            res,
            503,
            {
              ok: false,
              error: "Server GEMINI_API_KEY belum dikonfigurasi untuk AI Image proxy.",
            },
            corsHeaders
          );
          return;
        }
        const aspectRatio = sanitizeText(json.aspectRatio || "1:1", 16);
        const resolution = sanitizeText(json.resolution || "1K", 8);
        const refB64 = typeof json.referenceImageBase64 === "string" ? json.referenceImageBase64.trim() : "";
        const refMime = sanitizeText(json.referenceMimeType || "image/png", 32);
        const parts = [];
        if (refB64 && refB64.length <= 8 * 1024 * 1024) {
          parts.push({ inlineData: { mimeType: refMime, data: refB64 } });
        }
        parts.push({ text: `${prompt}\nAspect ratio: ${aspectRatio}, quality target: ${resolution}.` });

        const endpoint = `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(
          config.geminiImageModel
        )}:generateContent`;
        const aiRes = await fetch(endpoint, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            "x-goog-api-key": config.geminiApiKey,
          },
          body: JSON.stringify({
            contents: [{ role: "user", parts }],
            generationConfig: { responseModalities: ["IMAGE"] },
          }),
        });
        const aiData = await aiRes.json().catch(() => ({}));
        if (!aiRes.ok) {
          sendJson(
            res,
            aiRes.status,
            { ok: false, error: aiData?.error?.message || `Gemini Image HTTP ${aiRes.status}` },
            corsHeaders
          );
          return;
        }
        const imgPart = (aiData?.candidates?.[0]?.content?.parts || []).find((p) => p?.inlineData?.data);
        if (!imgPart?.inlineData?.data) {
          sendJson(res, 502, { ok: false, error: "Gemini did not return image bytes." }, corsHeaders);
          return;
        }
        sendJson(
          res,
          200,
          {
            ok: true,
            imageBase64: imgPart.inlineData.data,
            mimeType: imgPart.inlineData.mimeType || "image/png",
            modelUsed: config.geminiImageModel,
          },
          corsHeaders
        );
        return;
      }

      // 8. Entitlement Resolution (Strict SPECIAL_ACCOUNT non-auto-premium rule)
      if (req.method === "POST" && pathname === "/api/v1/entitlements/resolve") {
        const userId = sanitizeText(json.userId, 128);
        if (!userId) {
          sendJson(res, 400, { ok: false, error: "userId is required." }, corsHeaders);
          return;
        }
        const policy = store.data.entitlements?.[userId] || null;
        if (policy && (policy.role === "SPECIAL_ACCOUNT" || policy.specialPolicyRestricted === true)) {
          sendJson(
            res,
            200,
            {
              ok: true,
              userId,
              role: "SPECIAL_ACCOUNT",
              specialPolicyRestricted: true,
              tier: "FREE",
              premiumUnlocked: false,
              permanent: false,
              unlockSource: "NONE",
              reason: policy.reason || "Akun Special Policy tunduk pada pembatasan khusus dan tidak memperoleh Premium otomatis.",
            },
            corsHeaders
          );
          return;
        }
        if (policy && policy.role === "ADMIN") {
          sendJson(
            res,
            200,
            {
              ok: true,
              userId,
              role: "ADMIN",
              specialPolicyRestricted: false,
              tier: policy.tier || "PERMANENT_VIP",
              premiumUnlocked: true,
              permanent: true,
              unlockSource: policy.unlockSource || "VIP_EMAIL",
              reason: policy.reason || "Server-verified admin entitlement.",
            },
            corsHeaders
          );
          return;
        }
        if (policy && policy.role === "PREMIUM") {
          sendJson(
            res,
            200,
            {
              ok: true,
              userId,
              role: "PREMIUM",
              specialPolicyRestricted: false,
              tier: policy.tier || "PRO_LIFETIME",
              premiumUnlocked: Boolean(policy.premiumUnlocked),
              permanent: Boolean(policy.permanent),
              unlockSource: policy.unlockSource || "GOOGLE_PLAY_PASS",
              reason: policy.reason || "Server-verified premium entitlement.",
            },
            corsHeaders
          );
          return;
        }
        sendJson(
          res,
          200,
          {
            ok: true,
            userId,
            role: "FREE",
            specialPolicyRestricted: false,
            tier: "FREE",
            premiumUnlocked: false,
            permanent: false,
            unlockSource: "NONE",
            reason: "Standard free entitlement.",
          },
          corsHeaders
        );
        return;
      }

      // ==================== PROTECTED ADMIN ROUTES ====================
      if (isAdminRoute) {
        const auth = authenticateAdmin(req, pathname, raw);
        if (!auth.ok) {
          if (auth.status === 403) {
            await recordAudit({
              command: json?.command || pathname,
              ownerId: req.headers["x-discord-user-id"] || "unknown",
              guildId: req.headers["x-discord-guild-id"] || "unknown",
              action: "UNAUTHORIZED_ACCESS",
              target: pathname,
              result: "DENIED",
            });
          }
          sendJson(res, auth.status, { ok: false, error: auth.error }, corsHeaders);
          return;
        }

        const actor = auth.actor;

        // Create / Broadcast / Schedule Announcement
        if (req.method === "POST" && pathname === "/api/v1/admin/announcements") {
          const title = sanitizeText(json.title, 140);
          const description = sanitizeText(json.description, 2500);
          const category = sanitizeText(json.category || "GENERAL", 40).toUpperCase();
          const priority = sanitizeText(json.priority || "NORMAL", 20).toUpperCase();
          const targetAudience = sanitizeText(json.targetAudience || "ALL", 20).toUpperCase();
          const imageCheck = validateHttpsOrRouteUrl(json.imageUrl, { allowDeepLink: false });
          const buttonCheck = validateHttpsOrRouteUrl(json.buttonUrl, { allowDeepLink: true });

          if (title.length < 2 || description.length < 2) {
            sendJson(res, 400, { ok: false, error: "Title and description are required." }, corsHeaders);
            return;
          }
          if (!VALID_CATEGORIES.has(category)) {
            sendJson(res, 400, { ok: false, error: `Invalid category: ${category}` }, corsHeaders);
            return;
          }
          if (!VALID_PRIORITIES.has(priority)) {
            sendJson(res, 400, { ok: false, error: `Invalid priority: ${priority}` }, corsHeaders);
            return;
          }
          if (!VALID_AUDIENCES.has(targetAudience)) {
            sendJson(res, 400, { ok: false, error: `Invalid targetAudience: ${targetAudience}` }, corsHeaders);
            return;
          }
          if (!imageCheck.ok) {
            sendJson(res, 400, { ok: false, error: `imageUrl: ${imageCheck.error}` }, corsHeaders);
            return;
          }
          if (!buttonCheck.ok) {
            sendJson(res, 400, { ok: false, error: `buttonUrl: ${buttonCheck.error}` }, corsHeaders);
            return;
          }

          const now = Date.now();
          const publishDate = Number(json.publishDate || now);
          const expirationDate = json.expirationDate ? Number(json.expirationDate) : null;
          const publishNow = json.publishNow !== false && publishDate <= now;
          const item = {
            id: `ann_${now}_${crypto.randomBytes(3).toString("hex")}`,
            title,
            description,
            category,
            imageUrl: imageCheck.value,
            buttonText: sanitizeText(json.buttonText || "", 48),
            buttonUrl: buttonCheck.value,
            priority,
            targetVersion: sanitizeText(json.targetVersion || "", 32),
            targetAudience,
            showOnce: json.showOnce !== false,
            soundEnabled: Boolean(json.soundEnabled),
            enabled: publishNow,
            scheduled: !publishNow && publishDate > now,
            isPopup: Boolean(json.isPopup),
            sendPush: Boolean(json.sendPush),
            publishDate,
            expirationDate,
            publishedAt: publishNow ? now : publishDate,
            createdAt: now,
            updatedAt: now,
            createdBy: actor.ownerId,
            updatedBy: actor.ownerId,
            viewCount: 0,
          };

          await store.mutate((db) => {
            db.announcements.unshift(item);
            if (item.isPopup) db.appConfig.popupEnabled = true;
          });
          await firebaseBridge.syncCollectionDoc("announcements", item.id, item);

          let pushResult = { dispatched: false, sentCount: 0 };
          if (publishNow && item.sendPush) {
            const tokens = Object.values(store.data.devices).map((d) => d.fcmToken).filter(Boolean);
            pushResult = await firebaseBridge.sendPushNotification({
              type: item.priority === "CRITICAL" || item.priority === "HIGH" ? "IMPORTANT_ALERT" : "NEW_ANNOUNCEMENT",
              title: item.title,
              body: item.description,
              data: { announcementId: item.id, category: item.category, deepLink: item.buttonUrl || "" },
              tokens,
            });
          }

          await recordAudit({
            command: json.command || "/announce",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: publishNow ? "PUBLISH_ANNOUNCEMENT" : "SCHEDULE_ANNOUNCEMENT",
            target: item.id,
            result: "SUCCESS",
          });
          sendJson(res, 201, { ok: true, item, push: pushResult }, corsHeaders);
          return;
        }

        // Update / Publish / Unpublish Announcement
        const adminAnnounceMatch = pathname.match(/^\/api\/v1\/admin\/announcements\/([^/]+)$/);
        if (req.method === "PATCH" && adminAnnounceMatch) {
          const id = decodeURIComponent(adminAnnounceMatch[1]);
          let updated = null;
          let validationError = null;

          await store.mutate((db) => {
            const idx = db.announcements.findIndex((a) => a.id === id);
            if (idx === -1) return;
            const target = db.announcements[idx];
            if (json.title != null) target.title = sanitizeText(json.title, 140);
            if (json.description != null) target.description = sanitizeText(json.description, 2500);
            if (json.category != null) {
              const cat = sanitizeText(json.category, 40).toUpperCase();
              if (!VALID_CATEGORIES.has(cat)) {
                validationError = `Invalid category: ${cat}`;
                return;
              }
              target.category = cat;
            }
            if (json.priority != null) {
              const pri = sanitizeText(json.priority, 20).toUpperCase();
              if (!VALID_PRIORITIES.has(pri)) {
                validationError = `Invalid priority: ${pri}`;
                return;
              }
              target.priority = pri;
            }
            if (json.imageUrl != null) {
              const check = validateHttpsOrRouteUrl(json.imageUrl);
              if (!check.ok) {
                validationError = `imageUrl: ${check.error}`;
                return;
              }
              target.imageUrl = check.value;
            }
            if (json.buttonUrl != null) {
              const check = validateHttpsOrRouteUrl(json.buttonUrl, { allowDeepLink: true });
              if (!check.ok) {
                validationError = `buttonUrl: ${check.error}`;
                return;
              }
              target.buttonUrl = check.value;
            }
            if (json.buttonText != null) target.buttonText = sanitizeText(json.buttonText, 48);
            if (typeof json.enabled === "boolean") {
              target.enabled = json.enabled;
              if (json.enabled) {
                target.scheduled = false;
                target.publishedAt = Date.now();
              }
            }
            if (typeof json.isPopup === "boolean") target.isPopup = json.isPopup;
            target.updatedAt = Date.now();
            target.updatedBy = actor.ownerId;
            updated = { ...target };
          });

          if (validationError) {
            sendJson(res, 400, { ok: false, error: validationError }, corsHeaders);
            return;
          }
          if (!updated) {
            sendJson(res, 404, { ok: false, error: "Announcement not found." }, corsHeaders);
            return;
          }
          await firebaseBridge.syncCollectionDoc("announcements", updated.id, updated);
          await recordAudit({
            command: json.command || "/edit",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: "UPDATE_ANNOUNCEMENT",
            target: updated.id,
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, item: updated }, corsHeaders);
          return;
        }

        // Delete Announcement
        if (req.method === "DELETE" && adminAnnounceMatch) {
          const id = decodeURIComponent(adminAnnounceMatch[1]);
          let removed = false;
          await store.mutate((db) => {
            const before = db.announcements.length;
            db.announcements = db.announcements.filter((a) => a.id !== id);
            removed = db.announcements.length < before;
          });
          if (!removed) {
            sendJson(res, 404, { ok: false, error: "Announcement not found." }, corsHeaders);
            return;
          }
          await firebaseBridge.deleteCollectionDoc("announcements", id);
          await recordAudit({
            command: "/delete",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: "DELETE_ANNOUNCEMENT",
            target: id,
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, deletedId: id }, corsHeaders);
          return;
        }

        // Publish / Set Latest APK Version Metadata
        if (
          req.method === "POST" &&
          (pathname === "/api/v1/admin/updates" || pathname === "/api/v1/admin/version")
        ) {
          const versionName = sanitizeText(json.versionName || json.version, 32);
          const versionCode = Number.parseInt(String(json.versionCode || json.version_code || "0"), 10);
          const packageName = sanitizeText(json.packageName || "com.derrex.gameturbo", 120);
          const dlCheck = validateHttpsOrRouteUrl(json.downloadUrl || json.download_url);
          const checksumSha256 = sanitizeText(json.checksumSha256 || json.sha256 || "", 128).toLowerCase();
          const fileSize = Number(json.fileSize || json.fileSizeBytes || 0);
          const releaseNotes = sanitizeText(json.releaseNotes || json.release_notes || json.description || "", 3000);
          const forceUpdate = Boolean(json.forceUpdate ?? json.force_update);
          const minimumSupportedVersion = Number.parseInt(
            String(json.minimumSupportedVersion ?? json.minimum_supported_version ?? 1),
            10
          );

          if (!versionName || !Number.isFinite(versionCode) || versionCode <= 0) {
            sendJson(res, 400, { ok: false, error: "Valid versionName and versionCode > 0 required." }, corsHeaders);
            return;
          }
          if (!dlCheck.ok || !dlCheck.value) {
            sendJson(res, 400, { ok: false, error: `downloadUrl: ${dlCheck.error || "HTTPS downloadUrl required."}` }, corsHeaders);
            return;
          }

          const updateDoc = {
            versionName,
            versionCode,
            packageName,
            downloadUrl: dlCheck.value,
            checksumSha256,
            fileSize: Number.isFinite(fileSize) ? fileSize : 0,
            releaseNotes,
            forceUpdate,
            minimumSupportedVersion: Number.isFinite(minimumSupportedVersion) ? minimumSupportedVersion : 1,
            title: sanitizeText(json.title || `DRX GAME TURBO PRO v${versionName}`, 140),
            createdAt: Date.now(),
            createdBy: actor.ownerId,
          };

          await store.mutate((db) => {
            db.appUpdates = [
              updateDoc,
              ...db.appUpdates.filter((u) => u.versionCode !== updateDoc.versionCode),
            ];
            db.appConfig.latestVersionCode = updateDoc.versionCode;
            db.appConfig.latestVersionName = updateDoc.versionName;
            db.appConfig.minimumSupportedVersion = updateDoc.minimumSupportedVersion;
            db.appConfig.updatedAt = Date.now();
          });
          await firebaseBridge.syncCollectionDoc("app_updates", `v${updateDoc.versionCode}`, updateDoc);
          await firebaseBridge.syncCollectionDoc("app_config", "global", store.data.appConfig);

          const push = await firebaseBridge.sendPushNotification({
            type: "NEW_UPDATE",
            title: `DRX Update v${updateDoc.versionName}`,
            body: updateDoc.releaseNotes || "Versi terbaru DRX GAME TURBO PRO siap dipasang.",
            data: {
              versionName: updateDoc.versionName,
              versionCode: String(updateDoc.versionCode),
              deepLink: "drx://tool_update_center",
            },
            tokens: Object.values(store.data.devices).map((d) => d.fcmToken).filter(Boolean),
          });

          await recordAudit({
            command: json.command || "/update",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: "PUBLISH_APP_UPDATE",
            target: `v${updateDoc.versionName} (#${updateDoc.versionCode})`,
            result: "SUCCESS",
          });
          sendJson(res, 201, { ok: true, update: updateDoc, push }, corsHeaders);
          return;
        }

        // Maintenance Toggle
        if (req.method === "POST" && pathname === "/api/v1/admin/maintenance") {
          const enabled = Boolean(json.enabled);
          const title = sanitizeText(json.title || "DRX Control Maintenance", 140);
          const description = sanitizeText(json.description || "", 1500);
          const estimatedCompletion = sanitizeText(json.estimatedCompletion || json.estimated_completion || "", 120);

          await store.mutate((db) => {
            db.appConfig.maintenanceEnabled = enabled;
            db.appConfig.maintenanceTitle = title;
            db.appConfig.maintenanceDescription = description;
            db.appConfig.estimatedCompletion = estimatedCompletion;
            db.appConfig.updatedAt = Date.now();
          });
          await firebaseBridge.syncCollectionDoc("app_config", "global", store.data.appConfig);
          const push = await firebaseBridge.sendPushNotification({
            type: enabled ? "MAINTENANCE_STARTED" : "MAINTENANCE_COMPLETED",
            title: enabled ? title : "DRX Maintenance Selesai",
            body: enabled
              ? description || "Layanan remote DRX sedang dalam pemeliharaan."
              : "Layanan remote DRX kembali normal.",
            data: { maintenanceEnabled: String(enabled) },
            tokens: Object.values(store.data.devices).map((d) => d.fcmToken).filter(Boolean),
          });
          await recordAudit({
            command: "/maintenance",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: enabled ? "ENABLE_MAINTENANCE" : "DISABLE_MAINTENANCE",
            target: title,
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, config: store.data.appConfig, push }, corsHeaders);
          return;
        }

        // Popup Config
        if (req.method === "POST" && pathname === "/api/v1/admin/popup") {
          const enabled = Boolean(json.enabled);
          const title = sanitizeText(json.title || "", 140);
          const description = sanitizeText(json.description || "", 2000);
          const imgCheck = validateHttpsOrRouteUrl(json.imageUrl || json.image_url);
          const btnCheck = validateHttpsOrRouteUrl(json.buttonUrl || json.button_url, { allowDeepLink: true });
          if (!imgCheck.ok || !btnCheck.ok) {
            sendJson(res, 400, { ok: false, error: imgCheck.error || btnCheck.error }, corsHeaders);
            return;
          }
          const durationHours = Math.max(1, Number(json.durationHours || json.duration || 24));
          const now = Date.now();
          let popupItem = null;

          await store.mutate((db) => {
            db.appConfig.popupEnabled = enabled;
            db.appConfig.updatedAt = now;
            if (enabled && title && description) {
              popupItem = {
                id: `popup_${now}_${crypto.randomBytes(3).toString("hex")}`,
                title,
                description,
                category: "IMPORTANT",
                imageUrl: imgCheck.value,
                buttonText: sanitizeText(json.buttonText || json.button_text || "", 48),
                buttonUrl: btnCheck.value,
                priority: "HIGH",
                targetVersion: "",
                targetAudience: "ALL",
                showOnce: true,
                soundEnabled: true,
                enabled: true,
                isPopup: true,
                publishDate: now,
                expirationDate: now + durationHours * 3600_000,
                publishedAt: now,
                createdAt: now,
                updatedAt: now,
                createdBy: actor.ownerId,
                updatedBy: actor.ownerId,
                viewCount: 0,
              };
              db.announcements.unshift(popupItem);
            }
          });
          await firebaseBridge.syncCollectionDoc("app_config", "global", store.data.appConfig);
          if (popupItem) await firebaseBridge.syncCollectionDoc("announcements", popupItem.id, popupItem);
          await recordAudit({
            command: "/popup",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: enabled ? "ENABLE_POPUP" : "DISABLE_POPUP",
            target: popupItem ? popupItem.id : "global",
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, config: store.data.appConfig, item: popupItem }, corsHeaders);
          return;
        }

        // Bot Heartbeat
        if (req.method === "POST" && pathname === "/api/v1/admin/bot/heartbeat") {
          await store.mutate((db) => {
            db.botStatus = {
              online: json.online !== false,
              lastHeartbeatAt: Date.now(),
              guildId: sanitizeText(json.guildId || actor.guildId, 64),
              commandsCount: Number(json.commandsCount || 0),
              latencyMs: typeof json.latencyMs === "number" ? json.latencyMs : null,
            };
          });
          sendJson(res, 200, { ok: true, botStatus: store.data.botStatus }, corsHeaders);
          return;
        }

        // Auto Info Bot Config & Trigger
        if (req.method === "POST" && pathname === "/api/v1/admin/autoinfo/config") {
          await store.mutate((db) => {
            if (typeof json.enabled === "boolean") db.autoInfo.enabled = json.enabled;
            if (json.intervalMinutes != null) {
              db.autoInfo.intervalMinutes = Math.max(60, Number(json.intervalMinutes) || 720);
            }
            if (Array.isArray(json.enabledCategories) && json.enabledCategories.length > 0) {
              db.autoInfo.enabledCategories = json.enabledCategories.map((c) => sanitizeText(c, 32));
            }
          });
          await recordAudit({
            command: "/autoinfo",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: "CONFIGURE_AUTO_INFO",
            target: JSON.stringify(store.data.autoInfo.enabledCategories),
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, autoInfo: store.data.autoInfo }, corsHeaders);
          return;
        }

        if (req.method === "POST" && pathname === "/api/v1/admin/autoinfo/trigger") {
          const item = await publishAutoInfoItem({
            ownerId: actor.ownerId,
            categoryFilter: json.category ? sanitizeText(json.category, 32).toUpperCase() : null,
          });
          sendJson(res, 201, { ok: true, item }, corsHeaders);
          return;
        }

        // Admin Read Dashboards
        if (req.method === "GET" && pathname === "/api/v1/admin/statistics") {
          sendJson(res, 200, { ok: true, statistics: buildStatisticsSnapshot() }, corsHeaders);
          return;
        }

        if (req.method === "GET" && pathname === "/api/v1/admin/history") {
          sendJson(
            res,
            200,
            {
              ok: true,
              announcements: store.data.announcements.slice(0, 30),
              updates: store.data.appUpdates.slice(0, 15),
            },
            corsHeaders
          );
          return;
        }

        if (req.method === "GET" && pathname === "/api/v1/admin/audit") {
          sendJson(res, 200, { ok: true, items: store.data.auditLogs.slice(0, 50) }, corsHeaders);
          return;
        }

        if (req.method === "GET" && pathname === "/api/v1/admin/feedback") {
          sendJson(res, 200, { ok: true, items: store.data.feedback.slice(0, 50) }, corsHeaders);
          return;
        }

        // Admin Entitlement Governance (FREE, PREMIUM, ADMIN, SPECIAL_ACCOUNT)
        if (req.method === "POST" && pathname === "/api/v1/admin/entitlements") {
          const userId = sanitizeText(json.userId, 128);
          const role = sanitizeText(json.role || "FREE", 32).toUpperCase();
          const validRoles = new Set(["FREE", "PREMIUM", "ADMIN", "SPECIAL_ACCOUNT"]);
          if (!userId || !validRoles.has(role)) {
            sendJson(res, 400, { ok: false, error: "Valid userId and role (FREE/PREMIUM/ADMIN/SPECIAL_ACCOUNT) required." }, corsHeaders);
            return;
          }
          const isSpecial = role === "SPECIAL_ACCOUNT" || Boolean(json.specialPolicyRestricted);
          const effectiveRole = isSpecial ? "SPECIAL_ACCOUNT" : role;
          const requestedTier = sanitizeText(json.tier || "FREE", 32).toUpperCase();
          const effectiveTier = isSpecial
            ? "FREE"
            : effectiveRole === "ADMIN"
            ? "PERMANENT_VIP"
            : effectiveRole === "PREMIUM"
            ? requestedTier !== "FREE" ? requestedTier : "PRO_LIFETIME"
            : "FREE";
          const entry = {
            userId,
            role: effectiveRole,
            specialPolicyRestricted: isSpecial,
            tier: effectiveTier,
            premiumUnlocked: !isSpecial && (effectiveRole === "ADMIN" || effectiveRole === "PREMIUM"),
            permanent: !isSpecial && (effectiveRole === "ADMIN" || effectiveTier === "PRO_LIFETIME" || effectiveTier === "PERMANENT_VIP"),
            unlockSource: isSpecial
              ? "NONE"
              : effectiveRole === "ADMIN"
              ? "VIP_EMAIL"
              : effectiveRole === "PREMIUM"
              ? sanitizeText(json.unlockSource || "GOOGLE_PLAY_PASS", 32)
              : "NONE",
            reason: sanitizeText(json.reason || "", 240),
            updatedAt: Date.now(),
            updatedBy: actor.ownerId,
          };
          await store.mutate((db) => {
            if (!db.entitlements || typeof db.entitlements !== "object") db.entitlements = {};
            db.entitlements[userId] = entry;
          });
          await firebaseBridge.syncCollectionDoc("account_policies", userId, entry);
          await recordAudit({
            command: "/entitlement",
            ownerId: actor.ownerId,
            guildId: actor.guildId,
            action: `SET_ENTITLEMENT_${effectiveRole}`,
            target: userId,
            result: "SUCCESS",
          });
          sendJson(res, 200, { ok: true, entitlement: entry }, corsHeaders);
          return;
        }
      }

      sendJson(res, 404, { ok: false, error: "Endpoint not found." }, corsHeaders);
    } catch (err) {
      const code = err?.statusCode || 500;
      sendJson(res, code, { ok: false, error: err?.message || "Internal server error." }, corsHeaders);
    }
  });

  server.on("close", () => {
    if (schedulerTimer) clearInterval(schedulerTimer);
  });

  return { server, store, firebaseBridge, publishAutoInfoItem, runSchedulerTick };
}

const isDirectEntry =
  process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));

if (isDirectEntry) {
  const port = Number.parseInt(process.env.PORT || "8787", 10);
  const host = process.env.HOST || "0.0.0.0";
  const { server, firebaseBridge } = await createDrxControlApp();
  server.listen(port, host, () => {
    console.log(`[DRX-CONTROL-BACKEND] Listening on http://${host}:${port} (${firebaseBridge.reason})`);
  });
}
