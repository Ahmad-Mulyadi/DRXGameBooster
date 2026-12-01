# DRX LIVE ANNOUNCEMENT & CONTROL SYSTEM — SETUP GUIDE

## 1. Arsitektur Sistem
```text
OWNER (Discord User ID + Server ID Lock)
  └─> DISCORD BOT (/discord-bot)
        └─> BACKEND API (/backend, Node.js 22 + HMAC Anti-Replay + Rate Limit)
              ├─> Persistent Store (JSON DB) + Optional Firestore & FCM (firebase-admin)
              └─> DRX GAME TURBO PRO Android App
                    ├─> Live Polling (/api/v1/control/bootstrap & /api/v1/announcements)
                    ├─> Room Database Offline Cache (announcements tetap terbaca saat offline)
                    ├─> WorkManager Background Sync (setiap 6 jam, hemat baterai)
                    └─> Optional FCM Push (jika google-services.json & FCM_SERVICE_ACCOUNT dikonfigurasi)
```

## 2. Daftar Kebutuhan Eksternal (Yang Harus Disiapkan Owner)
1. **Discord Application & Bot**:
   - Buat aplikasi di Discord Developer Portal, aktifkan bot, catat `DISCORD_BOT_TOKEN` & `DISCORD_CLIENT_ID`.
   - Salin `DISCORD_GUILD_ID` (ID server Discord tunggal tempat bot boleh berjalan) dan `DISCORD_OWNER_IDS` (Discord User ID Owner).
2. **Backend Hosting**:
   - Deploy direktori `backend/` ke VPS, Railway, Render, Fly.io, atau Cloud Run (`npm start`).
   - Wajib gunakan **HTTPS** di belakang reverse proxy / TLS platform untuk produksi.
   - Atur environment variables dari `backend/.env.example` (jangan pernah simpan secret di repositori atau APK).
3. **Firebase Project (Opsional namun Direkomendasikan untuk Push & Sync Cloud)**:
   - Aktifkan Firestore & Firebase Cloud Messaging (FCM) di Firebase Console.
   - Deploy `/firestore.rules` dan `/firestore.indexes.json` ke project Firebase Anda.
   - Unduh Service Account JSON untuk Backend (`FCM_SERVICE_ACCOUNT` / `GOOGLE_APPLICATION_CREDENTIALS`).
   - Untuk push realtime saat aplikasi Android tertutup: letakkan `google-services.json` resmi di `app/` dan aktifkan plugin `google-services` serta `firebase-messaging` (jika belum dikonfigurasi, Android otomatis memakai sinkronisasi API polling + WorkManager tanpa error).
4. **Konfigurasi URL di Android**:
   - Set secret / env build `DRX_CONTROL_API_BASE_URL=https://domain-backend-anda.com` (atau atur langsung di halaman DRX Announcement Center -> Remote Control Source).
