import assert from "node:assert/strict";
import fs from "node:fs/promises";
import os from "node:os";
import path from "node:path";
import test from "node:test";
import { createDrxControlApp } from "../src/server.js";
import { BackendApiClient } from "../../discord-bot/src/guard.js";

test("DRX Control Backend handles health, security, announcements, updates, maintenance & auto-info", async () => {
  const tmpDir = await fs.mkdtemp(path.join(os.tmpdir(), "drx-backend-test-"));
  const dbPath = path.join(tmpDir, "db.json");

  const { server, publishAutoInfoItem } = await createDrxControlApp({
    dataFile: dbPath,
    adminSecret: "test-admin-secret-12345",
    hmacSecret: "test-hmac-secret-12345",
    guildId: "999888777666",
    ownerIds: ["111222333444"],
    enableBackgroundScheduler: false,
  });

  await new Promise((resolve) => server.listen(0, "127.0.0.1", resolve));
  const addr = server.address();
  const baseUrl = `http://127.0.0.1:${addr.port}`;

  try {
    // 1. Health check
    const healthRes = await fetch(`${baseUrl}/api/v1/health`);
    assert.equal(healthRes.status, 200);
    const healthJson = await healthRes.json();
    assert.equal(healthJson.ok, true);
    assert.equal(healthJson.database.status, "connected");

    // 2. Unauthorized admin request rejected
    const unauthRes = await fetch(`${baseUrl}/api/v1/admin/announcements`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ title: "Hack", description: "Denied", category: "GENERAL" }),
    });
    assert.equal(unauthRes.status, 401);

    // 3. Wrong Discord guild / owner rejected even with bearer token
    const badGuildClient = new BackendApiClient({
      baseUrl,
      adminSecret: "test-admin-secret-12345",
      hmacSecret: "test-hmac-secret-12345",
      guildId: "000000000000",
    });
    await assert.rejects(
      () =>
        badGuildClient.request("POST", "/api/v1/admin/announcements", {
          body: { title: "X", description: "Y", category: "GENERAL" },
          discordUserId: "111222333444",
        }),
      /DISCORD_GUILD_ID/
    );

    const badOwnerClient = new BackendApiClient({
      baseUrl,
      adminSecret: "test-admin-secret-12345",
      hmacSecret: "test-hmac-secret-12345",
      guildId: "999888777666",
    });
    await assert.rejects(
      () =>
        badOwnerClient.request("POST", "/api/v1/admin/announcements", {
          body: { title: "X", description: "Y", category: "GENERAL" },
          discordUserId: "555555555555",
        }),
      /OWNER_ALLOWLIST/
    );

    // 4. SSRF / non-HTTPS imageUrl rejected
    const ownerClient = new BackendApiClient({
      baseUrl,
      adminSecret: "test-admin-secret-12345",
      hmacSecret: "test-hmac-secret-12345",
      guildId: "999888777666",
    });
    await assert.rejects(
      () =>
        ownerClient.request("POST", "/api/v1/admin/announcements", {
          body: {
            title: "Bad URL",
            description: "Should fail",
            category: "GENERAL",
            imageUrl: "http://127.0.0.1/secret.png",
          },
          discordUserId: "111222333444",
        }),
      /HTTPS/
    );

    // 5. Create -> Fetch -> Patch -> View -> Delete Announcement
    const created = await ownerClient.request("POST", "/api/v1/admin/announcements", {
      body: {
        title: "DRX Tournament Live",
        description: "Registrasi komunitas dimulai malam ini.",
        category: "EVENT",
        priority: "HIGH",
        imageUrl: "https://cdn.example.com/banner.png",
        buttonText: "Buka Event",
        buttonUrl: "drx://tool_game_events",
        isPopup: true,
        publishNow: true,
      },
      discordUserId: "111222333444",
    });
    assert.equal(created.ok, true);
    const annId = created.item.id;

    const latestRes = await fetch(`${baseUrl}/api/v1/announcements/latest`);
    const latestJson = await latestRes.json();
    assert.equal(latestJson.item.id, annId);

    await fetch(`${baseUrl}/api/v1/announcements/${annId}/view`, { method: "POST" });

    const patched = await ownerClient.request("PATCH", `/api/v1/admin/announcements/${annId}`, {
      body: { title: "DRX Tournament Updated" },
      discordUserId: "111222333444",
    });
    assert.equal(patched.item.title, "DRX Tournament Updated");

    // 6. Publish App Update + Maintenance + Device + Feedback
    const upd = await ownerClient.request("POST", "/api/v1/admin/updates", {
      body: {
        version: "1.36.0",
        version_code: 12,
        title: "DRX v1.36.0",
        download_url: "https://cdn.example.com/drx-v1.36.0.apk",
        checksumSha256: "a".repeat(64),
        fileSize: 28000000,
        release_notes: "Performance & Control improvements",
        force_update: true,
        minimum_supported_version: 10,
      },
      discordUserId: "111222333444",
    });
    assert.equal(upd.update.versionCode, 12);
    assert.equal(upd.update.forceUpdate, true);

    await ownerClient.request("POST", "/api/v1/admin/maintenance", {
      body: {
        enabled: true,
        title: "Pemeliharaan Server",
        description: "Sinkronisasi database sedang berlangsung.",
        estimated_completion: "30 menit",
      },
      discordUserId: "111222333444",
    });

    await fetch(`${baseUrl}/api/v1/devices/register`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        installationId: "inst-abc-123",
        appVersion: "1.35.0",
        appVersionCode: 11,
      }),
    });

    await fetch(`${baseUrl}/api/v1/feedback`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        category: "SUGGESTION",
        message: "Mantap UI barunya!",
        appVersion: "1.35.0",
      }),
    });

    const bootstrapRes = await fetch(`${baseUrl}/api/v1/control/bootstrap?versionCode=11`);
    const bootstrapJson = await bootstrapRes.json();
    assert.equal(bootstrapJson.config.maintenanceEnabled, true);
    assert.equal(bootstrapJson.latestUpdate.versionCode, 12);
    assert.equal(bootstrapJson.announcements.length, 1);

    // 7. Auto info bot publishes without immediate duplicate
    const auto1 = await publishAutoInfoItem();
    const auto2 = await publishAutoInfoItem();
    assert.notEqual(auto1.title, auto2.title);

    // 8. Statistics & Audit reflect real DB counts
    const statsRes = await ownerClient.request("GET", "/api/v1/admin/statistics", {
      discordUserId: "111222333444",
    });
    assert.equal(statsRes.statistics.totalRegisteredDevices, 1);
    assert.equal(statsRes.statistics.outdatedVersionUsers, 1);
    assert.equal(statsRes.statistics.totalAnnouncementViews, 1);
    assert.equal(statsRes.statistics.totalFeedback, 1);

    const auditRes = await ownerClient.request("GET", "/api/v1/admin/audit", {
      discordUserId: "111222333444",
    });
    assert.ok(auditRes.items.length >= 4);

    // 9. Delete announcement
    await ownerClient.request("DELETE", `/api/v1/admin/announcements/${annId}`, {
      discordUserId: "111222333444",
    });
    const getDeleted = await fetch(`${baseUrl}/api/v1/announcements/${annId}`);
    assert.equal(getDeleted.status, 404);

    // 10. AI endpoints return honest status/503 when server GEMINI_API_KEY is unset
    const aiStatusRes = await fetch(`${baseUrl}/api/v1/ai/status`);
    assert.equal(aiStatusRes.status, 200);
    const aiStatusJson = await aiStatusRes.json();
    assert.equal(aiStatusJson.ok, true);
    assert.equal(aiStatusJson.configured, false);

    const aiChatRes = await fetch(`${baseUrl}/api/v1/ai/chat`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ prompt: "Cek suhu HP" }),
    });
    assert.equal(aiChatRes.status, 503);

    const aiImageRes = await fetch(`${baseUrl}/api/v1/ai/image`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ prompt: "DRX cyber emblem" }),
    });
    assert.equal(aiImageRes.status, 503);

    // 11. Entitlement governance: SPECIAL_ACCOUNT never auto-grants Premium even if tier requested
    const specialGrant = await ownerClient.request("POST", "/api/v1/admin/entitlements", {
      body: {
        userId: "uid_special_account_01",
        role: "SPECIAL_ACCOUNT",
        tier: "PRO_LIFETIME",
        reason: "Restricted policy account",
      },
      discordUserId: "111222333444",
    });
    assert.equal(specialGrant.entitlement.role, "SPECIAL_ACCOUNT");
    assert.equal(specialGrant.entitlement.specialPolicyRestricted, true);
    assert.equal(specialGrant.entitlement.premiumUnlocked, false);
    assert.equal(specialGrant.entitlement.tier, "FREE");

    const resolvedSpecialRes = await fetch(`${baseUrl}/api/v1/entitlements/resolve`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userId: "uid_special_account_01" }),
    });
    const resolvedSpecial = await resolvedSpecialRes.json();
    assert.equal(resolvedSpecial.role, "SPECIAL_ACCOUNT");
    assert.equal(resolvedSpecial.specialPolicyRestricted, true);
    assert.equal(resolvedSpecial.premiumUnlocked, false);
    assert.equal(resolvedSpecial.tier, "FREE");

    // 12. Admin entitlement resolves server-side without hardcoded emails
    await ownerClient.request("POST", "/api/v1/admin/entitlements", {
      body: {
        userId: "uid_admin_01",
        role: "ADMIN",
        reason: "Verified admin",
      },
      discordUserId: "111222333444",
    });
    const resolvedAdminRes = await fetch(`${baseUrl}/api/v1/entitlements/resolve`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ userId: "uid_admin_01" }),
    });
    const resolvedAdmin = await resolvedAdminRes.json();
    assert.equal(resolvedAdmin.role, "ADMIN");
    assert.equal(resolvedAdmin.premiumUnlocked, true);
  } finally {
    await new Promise((resolve) => server.close(resolve));
    await fs.rm(tmpDir, { recursive: true, force: true });
  }
});

