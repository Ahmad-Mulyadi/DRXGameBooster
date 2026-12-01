# DRX DISCORD OWNER BOT — SETUP & SECURITY GUIDE

## 1. Keamanan Akses (Owner Allowlist & Guild Lock)
Bot Discord di `/discord-bot` menerapkan 3 lapis verifikasi keras pada **setiap** slash command & tombol konfirmasi:
1. **Guild / Server Lock (`DISCORD_GUILD_ID`)**: Perintah dari DM atau server Discord selain `DISCORD_GUILD_ID` langsung ditolak. Slash command juga didaftarkan secara *guild-scoped* (`applicationGuildCommands`), bukan global.
2. **Discord User ID Allowlist (`DISCORD_OWNER_IDS`)**: Mengecek `interaction.user.id` (User ID numerik permanen, **bukan** username/display name).
3. **Optional Role Layer (`DISCORD_OWNER_ROLE_ID`)**: Pemeriksaan role tambahan pada server jika diisi.

> **PERINGATAN KEAMANAN:** Jangan pernah menaruh `DISCORD_BOT_TOKEN`, `DRX_ADMIN_API_SECRET`, atau `FCM_SERVICE_ACCOUNT` di source code Android, `AndroidManifest.xml`, APK, atau commit `.env`.

## 2. Langkah Menjalankan Bot
1. Masuk ke folder `discord-bot/` dan salin `.env.example` menjadi `.env`.
2. Isi variabel wajib:
   - `DISCORD_BOT_TOKEN`
   - `DISCORD_CLIENT_ID`
   - `DISCORD_GUILD_ID` (hanya server ini yang boleh memakai bot)
   - `DISCORD_OWNER_IDS` (User ID owner, pisahkan dengan koma jika lebih dari satu)
   - `DRX_CONTROL_BACKEND_URL` (URL backend API, misal `https://api.domain.com`)
   - `DRX_ADMIN_API_SECRET` dan `DRX_ADMIN_HMAC_SECRET` (harus sama dengan backend)
3. Instal dependensi & daftarkan slash commands ke guild:
   ```bash
   cd discord-bot
   npm install
   npm run register
   npm start
   ```

## 3. Daftar Slash Commands
- **Pengumuman & Siaran:** `/announce`, `/broadcast` *(dengan tombol konfirmasi)*, `/preview`, `/edit`, `/delete` *(konfirmasi)*, `/deleteannounce` *(konfirmasi)*, `/schedule`, `/cancel`, `/publish`, `/unpublish`, `/popup`, `/alert`, `/event`, `/tips`, `/updateinfo`
- **Update & Maintenance:** `/update`, `/setversion`, `/maintenance` *(konfirmasi)*
- **Automatic Info Bot:** `/autoinfo` (`trigger_now`, `pause`, `resume`, `interval_minutes`)
- **Dashboard & Monitoring:** `/statistics`, `/history`, `/audit`, `/botstatus`, `/systemhealth`, `/feedback`, `/faq`
