import crypto from "node:crypto";
import {
  ActionRowBuilder,
  ButtonBuilder,
  ButtonStyle,
  Client,
  EmbedBuilder,
  Events,
  GatewayIntentBits,
} from "discord.js";
import { DRX_SLASH_COMMANDS } from "./commands.js";
import { BackendApiClient, authorizeOwnerInteraction } from "./guard.js";

const COLOR_VIOLET = 0x9d4edd;
const COLOR_GREEN = 0x22c55e;
const COLOR_RED = 0xef4444;
const COLOR_AMBER = 0xf59e0b;

const config = {
  botToken: process.env.DISCORD_BOT_TOKEN || "",
  clientId: process.env.DISCORD_CLIENT_ID || "",
  allowedGuildId: (process.env.DISCORD_GUILD_ID || "").trim(),
  ownerIds: (process.env.DISCORD_OWNER_IDS || "")
    .split(",")
    .map((s) => s.trim())
    .filter(Boolean),
  requiredRoleId: (process.env.DISCORD_OWNER_ROLE_ID || "").trim(),
  backendUrl: process.env.DRX_CONTROL_BACKEND_URL || "http://127.0.0.1:8787",
  adminSecret: process.env.DRX_ADMIN_API_SECRET || "",
  hmacSecret: process.env.DRX_ADMIN_HMAC_SECRET || "",
};

const api = new BackendApiClient({
  baseUrl: config.backendUrl,
  adminSecret: config.adminSecret,
  hmacSecret: config.hmacSecret,
  guildId: config.allowedGuildId,
});

const pendingConfirmations = new Map();

function buildEmbed(title, description, color = COLOR_VIOLET, fields = []) {
  const embed = new EmbedBuilder()
    .setTitle(title.slice(0, 256))
    .setDescription((description || "-").slice(0, 4096))
    .setColor(color)
    .setTimestamp()
    .setFooter({ text: "DRX GAME TURBO PRO • Control System" });
  if (fields.length > 0) embed.addFields(fields.slice(0, 20));
  return embed;
}

function createConfirmationRow(token) {
  return new ActionRowBuilder().addComponents(
    new ButtonBuilder()
      .setCustomId(`drx_confirm:${token}`)
      .setLabel("Konfirmasi & Jalankan")
      .setStyle(ButtonStyle.Danger),
    new ButtonBuilder()
      .setCustomId(`drx_cancel:${token}`)
      .setLabel("Batalkan")
      .setStyle(ButtonStyle.Secondary)
  );
}

function cleanupExpiredConfirmations() {
  const now = Date.now();
  for (const [k, v] of pendingConfirmations.entries()) {
    if (now > v.expiresAt) pendingConfirmations.delete(k);
  }
}

async function handleConfirmedAction(actionRecord, userId) {
  if (actionRecord.type === "broadcast") {
    const res = await api.request("POST", "/api/v1/admin/announcements", {
      body: { ...actionRecord.payload, command: "/broadcast" },
      discordUserId: userId,
    });
    return buildEmbed(
      "Broadcast Diterbitkan",
      `Announcement **${res.item.title}** berhasil dipublikasikan.\nID: \`${res.item.id}\``,
      COLOR_GREEN
    );
  }
  if (actionRecord.type === "delete") {
    await api.request(
      "DELETE",
      `/api/v1/admin/announcements/${encodeURIComponent(actionRecord.id)}`,
      { discordUserId: userId }
    );
    return buildEmbed("Announcement Dihapus", `ID \`${actionRecord.id}\` berhasil dihapus.`, COLOR_GREEN);
  }
  if (actionRecord.type === "maintenance") {
    const res = await api.request("POST", "/api/v1/admin/maintenance", {
      body: actionRecord.payload,
      discordUserId: userId,
    });
    return buildEmbed(
      res.config.maintenanceEnabled ? "Maintenance Diaktifkan" : "Maintenance Dinonaktifkan",
      res.config.maintenanceDescription || res.config.maintenanceTitle,
      res.config.maintenanceEnabled ? COLOR_AMBER : COLOR_GREEN
    );
  }
  throw new Error("Unknown pending action");
}

if (!config.botToken || !config.allowedGuildId || config.ownerIds.length === 0) {
  console.error(
    "[DRX-DISCORD-BOT] Missing required env vars: DISCORD_BOT_TOKEN, DISCORD_GUILD_ID, DISCORD_OWNER_IDS."
  );
  process.exit(1);
}

const client = new Client({ intents: [GatewayIntentBits.Guilds] });

client.once(Events.ClientReady, async (c) => {
  console.log(`[DRX-DISCORD-BOT] Logged in as ${c.user.tag}; locked to guild ${config.allowedGuildId}`);
  const ping = async () => {
    await api
      .request("POST", "/api/v1/admin/bot/heartbeat", {
        body: {
          online: true,
          guildId: config.allowedGuildId,
          commandsCount: DRX_SLASH_COMMANDS.length,
          latencyMs: Math.round(client.ws.ping),
        },
        discordUserId: config.ownerIds[0],
      })
      .catch(() => {});
  };
  await ping();
  setInterval(ping, 60_000).unref?.();
});

client.on(Events.InteractionCreate, async (interaction) => {
  const memberRoleIds = interaction.member?.roles?.cache
    ? [...interaction.member.roles.cache.keys()]
    : [];

  const auth = authorizeOwnerInteraction(
    {
      userId: interaction.user?.id,
      guildId: interaction.guildId,
      memberRoleIds,
    },
    config
  );

  if (!auth.ok) {
    if (interaction.isRepliable()) {
      await interaction.reply({ content: auth.reason, ephemeral: true }).catch(() => {});
    }
    return;
  }

  cleanupExpiredConfirmations();

  if (interaction.isButton()) {
    const [prefix, token] = interaction.customId.split(":");
    const pending = pendingConfirmations.get(token);
    if (!pending || pending.ownerId !== interaction.user.id) {
      await interaction.reply({ content: "Konfirmasi kedaluwarsa atau bukan milik Anda.", ephemeral: true });
      return;
    }
    pendingConfirmations.delete(token);
    if (prefix === "drx_cancel") {
      await interaction.update({
        embeds: [buildEmbed("Tindakan Dibatalkan", "Tidak ada perubahan yang dikirim ke aplikasi.", COLOR_AMBER)],
        components: [],
      });
      return;
    }
    if (prefix === "drx_confirm") {
      await interaction.deferUpdate();
      try {
        const embed = await handleConfirmedAction(pending, interaction.user.id);
        await interaction.editReply({ embeds: [embed], components: [] });
      } catch (err) {
        await interaction.editReply({
          embeds: [buildEmbed("Gagal Menjalankan Aksi", err.message, COLOR_RED)],
          components: [],
        });
      }
      return;
    }
  }

  if (!interaction.isChatInputCommand()) return;

  const cmd = interaction.commandName;
  const uid = interaction.user.id;

  try {
    if (cmd === "preview") {
      const title = interaction.options.getString("title", true);
      const description = interaction.options.getString("description", true);
      const category = interaction.options.getString("category") || "GENERAL";
      const imageUrl = interaction.options.getString("image_url") || "";
      const buttonText = interaction.options.getString("button_text") || "";
      const embed = buildEmbed(`[PREVIEW • ${category}] ${title}`, description, COLOR_VIOLET, [
        ...(buttonText ? [{ name: "Action Button", value: buttonText, inline: true }] : []),
        { name: "Target App", value: "DRX GAME TURBO PRO (Dark Purple-Black / Neon Violet)", inline: true },
      ]);
      if (imageUrl.startsWith("https://")) embed.setImage(imageUrl);
      await interaction.reply({ embeds: [embed], ephemeral: true });
      return;
    }

    if (cmd === "broadcast" || cmd === "delete" || cmd === "deleteannounce" || cmd === "maintenance") {
      const token = crypto.randomBytes(8).toString("hex");
      let summary = "";
      let record;

      if (cmd === "broadcast") {
        record = {
          type: "broadcast",
          ownerId: uid,
          expiresAt: Date.now() + 120_000,
          payload: {
            title: interaction.options.getString("title", true),
            description: interaction.options.getString("description", true),
            category: interaction.options.getString("category") || "IMPORTANT",
            priority: interaction.options.getString("priority") || "HIGH",
            imageUrl: interaction.options.getString("image_url") || "",
            buttonText: interaction.options.getString("button_text") || "",
            buttonUrl: interaction.options.getString("button_url") || "",
            publishNow: true,
            isPopup: true,
            sendPush: true,
          },
        };
        summary = `Siarkan ke seluruh pengguna:\n**${record.payload.title}**\nKategori: ${record.payload.category} • Prioritas: ${record.payload.priority}`;
      } else if (cmd === "delete" || cmd === "deleteannounce") {
        const id = interaction.options.getString("announcement_id", true);
        record = { type: "delete", ownerId: uid, expiresAt: Date.now() + 120_000, id };
        summary = `Hapus announcement dengan ID \`${id}\` dari server & aplikasi Android?`;
      } else {
        const enabled = interaction.options.getBoolean("enabled", true);
        const title = interaction.options.getString("title") || "DRX Control Maintenance";
        const description = interaction.options.getString("description") || "";
        const estimatedCompletion = interaction.options.getString("estimated_completion") || "";
        record = {
          type: "maintenance",
          ownerId: uid,
          expiresAt: Date.now() + 120_000,
          payload: { enabled, title, description, estimatedCompletion },
        };
        summary = `${enabled ? "Aktifkan" : "Matikan"} mode Maintenance remote?\nJudul: **${title}**`;
      }

      pendingConfirmations.set(token, record);
      await interaction.reply({
        embeds: [buildEmbed("Konfirmasi Tindakan Owner", summary, COLOR_AMBER)],
        components: [createConfirmationRow(token)],
        ephemeral: true,
      });
      return;
    }

    await interaction.deferReply({ ephemeral: true });

    if (cmd === "announce" || cmd === "event" || cmd === "alert" || cmd === "updateinfo") {
      const payload =
        cmd === "announce"
          ? {
              command: "/announce",
              title: interaction.options.getString("title", true),
              description: interaction.options.getString("description", true),
              category: interaction.options.getString("category", true),
              priority: interaction.options.getString("priority") || "NORMAL",
              imageUrl: interaction.options.getString("image_url") || "",
              buttonText: interaction.options.getString("button_text") || "",
              buttonUrl: interaction.options.getString("button_url") || "",
              publishNow: interaction.options.getBoolean("publish_now") ?? true,
              isPopup: interaction.options.getBoolean("popup") ?? false,
              sendPush: interaction.options.getBoolean("send_push") ?? false,
              targetVersion: interaction.options.getString("target_version") || "",
            }
          : cmd === "event"
          ? {
              command: "/event",
              title: interaction.options.getString("title", true),
              description: interaction.options.getString("description", true),
              category: "EVENT",
              priority: "HIGH",
              imageUrl: interaction.options.getString("image_url") || "",
              buttonUrl: interaction.options.getString("button_url") || "",
              buttonText: "Lihat Event",
              publishNow: true,
              sendPush: true,
            }
          : cmd === "alert"
          ? {
              command: "/alert",
              title: interaction.options.getString("title", true),
              description: interaction.options.getString("description", true),
              category: "IMPORTANT",
              priority: interaction.options.getString("priority") || "CRITICAL",
              targetAudience: interaction.options.getString("target") || "ALL",
              publishNow: true,
              isPopup: true,
              sendPush: true,
            }
          : {
              command: "/updateinfo",
              title: `Update Info v${interaction.options.getString("version", true)}`,
              description: interaction.options.getString("changelog", true),
              category: "UPDATE",
              priority: "HIGH",
              buttonText: "Buka Update Center",
              buttonUrl: "drx://tool_update_center",
              publishNow: true,
              sendPush: true,
            };

      const res = await api.request("POST", "/api/v1/admin/announcements", {
        body: payload,
        discordUserId: uid,
      });
      await interaction.editReply({
        embeds: [
          buildEmbed(
            `Announcement Dibuat (${res.item.category})`,
            `**${res.item.title}**\nID: \`${res.item.id}\``,
            COLOR_GREEN
          ),
        ],
      });
      return;
    }

    if (cmd === "schedule") {
      const delayMinutes = Math.max(1, interaction.options.getInteger("delay_minutes", true));
      const publishDate = Date.now() + delayMinutes * 60_000;
      const res = await api.request("POST", "/api/v1/admin/announcements", {
        body: {
          command: "/schedule",
          title: interaction.options.getString("title", true),
          description: interaction.options.getString("description", true),
          category: interaction.options.getString("category") || "GENERAL",
          priority: interaction.options.getString("priority") || "NORMAL",
          publishNow: false,
          publishDate,
          sendPush: true,
        },
        discordUserId: uid,
      });
      await interaction.editReply({
        embeds: [
          buildEmbed(
            "Announcement Dijadwalkan",
            `**${res.item.title}** akan terbit dalam ${delayMinutes} menit.\nID: \`${res.item.id}\``,
            COLOR_VIOLET
          ),
        ],
      });
      return;
    }

    if (cmd === "cancel" || cmd === "unpublish" || cmd === "publish" || cmd === "edit") {
      const id = interaction.options.getString("announcement_id", true);
      const body =
        cmd === "cancel" || cmd === "unpublish"
          ? { command: `/${cmd}`, enabled: false }
          : cmd === "publish"
          ? { command: "/publish", enabled: true }
          : {
              command: "/edit",
              title: interaction.options.getString("title"),
              description: interaction.options.getString("description"),
              category: interaction.options.getString("category"),
              priority: interaction.options.getString("priority"),
              imageUrl: interaction.options.getString("image_url"),
            };
      const res = await api.request(
        "PATCH",
        `/api/v1/admin/announcements/${encodeURIComponent(id)}`,
        { body, discordUserId: uid }
      );
      await interaction.editReply({
        embeds: [
          buildEmbed(
            `Announcement Diperbarui (${cmd})`,
            `ID \`${res.item.id}\` • Aktif: **${res.item.enabled}**`,
            COLOR_GREEN
          ),
        ],
      });
      return;
    }

    if (cmd === "tips") {
      const title = interaction.options.getString("title");
      const description = interaction.options.getString("description");
      if (title && description) {
        const res = await api.request("POST", "/api/v1/admin/announcements", {
          body: { command: "/tips", title, description, category: "GAMING_TIPS", publishNow: true },
          discordUserId: uid,
        });
        await interaction.editReply({
          embeds: [buildEmbed("Gaming Tip Diterbitkan", `**${res.item.title}**`, COLOR_GREEN)],
        });
      } else {
        const res = await api.request("POST", "/api/v1/admin/autoinfo/trigger", {
          body: { category: "GAMING_TIPS" },
          discordUserId: uid,
        });
        await interaction.editReply({
          embeds: [buildEmbed("Auto Gaming Tip Diterbitkan", `**${res.item.title}**\n${res.item.description}`, COLOR_GREEN)],
        });
      }
      return;
    }

    if (cmd === "autoinfo") {
      const action = interaction.options.getString("action", true);
      if (action === "trigger_now") {
        const res = await api.request("POST", "/api/v1/admin/autoinfo/trigger", {
          body: {},
          discordUserId: uid,
        });
        await interaction.editReply({
          embeds: [buildEmbed("Auto Info Bot Diterbitkan", `**${res.item.title}**`, COLOR_GREEN)],
        });
      } else {
        const interval = interaction.options.getInteger("interval_minutes");
        const res = await api.request("POST", "/api/v1/admin/autoinfo/config", {
          body: {
            enabled: action === "resume",
            ...(interval ? { intervalMinutes: interval } : {}),
          },
          discordUserId: uid,
        });
        await interaction.editReply({
          embeds: [
            buildEmbed(
              "Konfigurasi Auto Info Bot",
              `Status: **${res.autoInfo.enabled ? "AKTIF" : "JEDA"}** • Interval: **${res.autoInfo.intervalMinutes} menit**`,
              COLOR_VIOLET
            ),
          ],
        });
      }
      return;
    }

    if (cmd === "update" || cmd === "setversion") {
      const body =
        cmd === "update"
          ? {
              command: "/update",
              version: interaction.options.getString("version", true),
              version_code: interaction.options.getInteger("version_code", true),
              title: interaction.options.getString("title", true),
              description: interaction.options.getString("description", true),
              download_url: interaction.options.getString("download_url", true),
              release_notes: interaction.options.getString("release_notes", true),
              force_update: interaction.options.getBoolean("force_update") ?? false,
              minimum_supported_version: interaction.options.getInteger("minimum_supported_version") ?? 1,
              checksumSha256: interaction.options.getString("checksum_sha256") || "",
            }
          : {
              command: "/setversion",
              version: interaction.options.getString("version", true),
              version_code: interaction.options.getInteger("version_code", true),
              download_url: interaction.options.getString("download_url", true),
            };
      const res = await api.request("POST", "/api/v1/admin/updates", { body, discordUserId: uid });
      await interaction.editReply({
        embeds: [
          buildEmbed(
            "Versi APK Diperbarui",
            `v${res.update.versionName} (#${res.update.versionCode})\nForce Update: **${res.update.forceUpdate}**`,
            COLOR_GREEN
          ),
        ],
      });
      return;
    }

    if (cmd === "popup") {
      const res = await api.request("POST", "/api/v1/admin/popup", {
        body: {
          enabled: interaction.options.getBoolean("enabled", true),
          title: interaction.options.getString("title") || "",
          description: interaction.options.getString("description") || "",
          imageUrl: interaction.options.getString("image_url") || "",
          buttonText: interaction.options.getString("button_text") || "",
          buttonUrl: interaction.options.getString("button_url") || "",
          duration: interaction.options.getInteger("duration") || 24,
        },
        discordUserId: uid,
      });
      await interaction.editReply({
        embeds: [
          buildEmbed(
            "Pengaturan Popup Diperbarui",
            `Popup Aktif: **${res.config.popupEnabled}**`,
            COLOR_VIOLET
          ),
        ],
      });
      return;
    }

    if (cmd === "statistics") {
      const { statistics: s } = await api.request("GET", "/api/v1/admin/statistics", { discordUserId: uid });
      await interaction.editReply({
        embeds: [
          buildEmbed("DRX Owner Dashboard (Data Nyata DB)", "Ringkasan live dari backend:", COLOR_VIOLET, [
            { name: "Announcements", value: `Total: ${s.totalAnnouncements} • Aktif: ${s.activeAnnouncements} • Terjadwal: ${s.scheduledAnnouncements}`, inline: false },
            { name: "Impresi / View", value: String(s.totalAnnouncementViews), inline: true },
            { name: "Feedback Masuk", value: String(s.totalFeedback), inline: true },
            { name: "Perangkat Terdaftar", value: `${s.totalRegisteredDevices} (Aktif 7h: ${s.activeDevices7d})`, inline: false },
            { name: "Versi Terpasang", value: `Terbaru (${s.latestVersionName}): ${s.latestVersionUsers} • Versi Lama: ${s.outdatedVersionUsers}`, inline: false },
            { name: "Maintenance / AutoInfo", value: `Maint: ${s.maintenanceEnabled ? "ON" : "OFF"} • AutoInfo: ${s.autoInfoEnabled ? "ON" : "OFF"}`, inline: true },
          ]),
        ],
      });
      return;
    }

    if (cmd === "history") {
      const res = await api.request("GET", "/api/v1/admin/history", { discordUserId: uid });
      const lines = (res.announcements || [])
        .slice(0, 8)
        .map((a) => `• \`${a.id}\` [${a.category}] **${a.title}** (${a.enabled ? "Aktif" : "Nonaktif"})`);
      await interaction.editReply({
        embeds: [buildEmbed("Riwayat Announcement Terbaru", lines.join("\n") || "Belum ada announcement.")],
      });
      return;
    }

    if (cmd === "audit") {
      const res = await api.request("GET", "/api/v1/admin/audit", { discordUserId: uid });
      const lines = (res.items || [])
        .slice(0, 10)
        .map((l) => `• \`${l.command}\` ${l.action} → ${l.target} (**${l.result}**)`);
      await interaction.editReply({
        embeds: [buildEmbed("Audit Log Tindakan Owner", lines.join("\n") || "Belum ada catatan audit.")],
      });
      return;
    }

    if (cmd === "botstatus") {
      await interaction.editReply({
        embeds: [
          buildEmbed("Status Discord Bot", "Bot online dan terkunci ke server resmi.", COLOR_GREEN, [
            { name: "Guild ID Aktif", value: config.allowedGuildId, inline: true },
            { name: "Ping WebSocket", value: `${Math.round(client.ws.ping)} ms`, inline: true },
            { name: "Owner Allowlist Count", value: String(config.ownerIds.length), inline: true },
          ]),
        ],
      });
      return;
    }

    if (cmd === "systemhealth") {
      const h = await api.request("GET", "/api/v1/health", { discordUserId: uid });
      await interaction.editReply({
        embeds: [
          buildEmbed("DRX System Health", `Status: **${h.status}** (v${h.version})`, COLOR_GREEN, [
            { name: "Database", value: `${h.database?.status} (${h.database?.announcements} items)`, inline: true },
            { name: "Firebase/FCM", value: h.firebase?.configured ? "Terhubung" : "Fallback API Polling", inline: true },
            { name: "Discord Bot", value: h.bot?.online ? `Online (${h.bot.latencyMs ?? "-"} ms)` : "Idle", inline: true },
          ]),
        ],
      });
      return;
    }

    if (cmd === "feedback") {
      const note = interaction.options.getString("note");
      if (note) {
        await api.request("POST", "/api/v1/feedback", {
          body: { category: "OWNER_NOTE", message: note, source: "discord" },
          discordUserId: uid,
        });
      }
      const res = await api.request("GET", "/api/v1/admin/feedback", { discordUserId: uid });
      const lines = (res.items || [])
        .slice(0, 8)
        .map((f) => `• [${f.category}] ${f.message.slice(0, 100)}`);
      await interaction.editReply({
        embeds: [buildEmbed("Feedback Pengguna", lines.join("\n") || "Belum ada feedback tersimpan.")],
      });
      return;
    }

    if (cmd === "faq") {
      await interaction.editReply({
        embeds: [
          buildEmbed(
            "Panduan DRX Owner Control Bot",
            "• Hanya Discord User ID di `DISCORD_OWNER_IDS` pada server `DISCORD_GUILD_ID` yang dapat memicu perintah.\n" +
              "• Gunakan `/preview` sebelum `/broadcast`.\n" +
              "• Gunakan `/update` untuk merilis metadata APK terbaru beserta checksum SHA-256.\n" +
              "• Gunakan `/maintenance` untuk mengaktifkan/menonaktifkan mode maintenance remote secara aman."
          ),
        ],
      });
    }
  } catch (err) {
    await interaction.editReply({
      embeds: [buildEmbed("Terjadi Kesalahan", err.message, COLOR_RED)],
    });
  }
});

client.login(config.botToken);
