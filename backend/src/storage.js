import crypto from "node:crypto";
import fs from "node:fs/promises";
import path from "node:path";

function createDefaultDb() {
  const now = Date.now();
  return {
    announcements: [],
    appUpdates: [],
    appConfig: {
      maintenanceEnabled: false,
      maintenanceTitle: "DRX Control Maintenance",
      maintenanceDescription: "",
      estimatedCompletion: "",
      latestVersionCode: 19,
      latestVersionName: "1.60.0",
      minimumSupportedVersion: 1,
      announcementEnabled: true,
      popupEnabled: true,
      updatedAt: now,
    },
    devices: {},
    entitlements: {},
    feedback: [],
    auditLogs: [],
    autoInfo: {
      enabled: true,
      intervalMinutes: 720,
      enabledCategories: [
        "GAMING_TIPS",
        "FEATURE_NEWS",
        "DEVICE_CARE",
        "SECURITY",
        "DRX_NEWS",
      ],
      recentKeys: [],
      lastPublishedAt: 0,
      totalPublished: 0,
    },
    botStatus: {
      online: false,
      lastHeartbeatAt: 0,
      guildId: "",
      commandsCount: 0,
      latencyMs: null,
    },
  };
}

export class DrxPersistentStore {
  constructor(filePath) {
    this.filePath = path.resolve(filePath);
    this.data = createDefaultDb();
    this.writeChain = Promise.resolve();
  }

  async init() {
    await fs.mkdir(path.dirname(this.filePath), { recursive: true });
    try {
      const raw = await fs.readFile(this.filePath, "utf8");
      const parsed = JSON.parse(raw);
      const defaults = createDefaultDb();
      this.data = {
        ...defaults,
        ...parsed,
        appConfig: { ...defaults.appConfig, ...(parsed.appConfig || {}) },
        autoInfo: { ...defaults.autoInfo, ...(parsed.autoInfo || {}) },
        botStatus: { ...defaults.botStatus, ...(parsed.botStatus || {}) },
        devices: parsed.devices && typeof parsed.devices === "object" ? parsed.devices : {},
        entitlements: parsed.entitlements && typeof parsed.entitlements === "object" ? parsed.entitlements : {},
        announcements: Array.isArray(parsed.announcements) ? parsed.announcements : [],
        appUpdates: Array.isArray(parsed.appUpdates) ? parsed.appUpdates : [],
        feedback: Array.isArray(parsed.feedback) ? parsed.feedback : [],
        auditLogs: Array.isArray(parsed.auditLogs) ? parsed.auditLogs : [],
      };
    } catch (err) {
      if (err && err.code === "ENOENT") {
        await this.flush();
      } else {
        throw err;
      }
    }
    return this.data;
  }

  async mutate(fn) {
    const run = this.writeChain.then(async () => {
      const result = await fn(this.data);
      await this.flush();
      return result;
    });
    this.writeChain = run.catch(() => {});
    return run;
  }

  async flush() {
    const tmpPath = `${this.filePath}.${crypto.randomBytes(6).toString("hex")}.tmp`;
    await fs.writeFile(tmpPath, JSON.stringify(this.data, null, 2), "utf8");
    await fs.rename(tmpPath, this.filePath);
  }
}
