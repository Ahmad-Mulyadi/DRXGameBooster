# DRX CONTROL & ANNOUNCEMENT BACKEND API SPECIFICATION (v1.35.0)

## Public Endpoints (Android App & Monitoring)
| Method | Endpoint | Deskripsi |
|---|---|---|
| `GET` | `/api/v1/health` | Status kesehatan backend, database, Firebase/FCM, dan heartbeat Discord Bot. |
| `GET` | `/api/v1/control/bootstrap?versionCode=11` | Payload terpadu untuk Android: `config` (maintenance/popup/versi), `latestUpdate`, dan daftar `announcements` aktif. |
| `GET` | `/api/v1/announcements` | Daftar announcement aktif (mendukung `?category=`, `?versionCode=`, `?includeInactive=true`). |
| `GET` | `/api/v1/announcements/latest` | Mengambil 1 announcement aktif terbaru. |
| `GET` | `/api/v1/announcements/{id}` | Mengambil detail announcement berdasarkan ID. |
| `POST` | `/api/v1/announcements/{id}/view` | Mencatat 1 impresi/tampilan nyata ke database. |
| `GET` | `/api/v1/updates/latest` | Mengambil metadata update APK terbaru dan daftar rilis. |
| `POST` | `/api/v1/devices/register` | Mendaftarkan `installationId` anonim, versi aplikasi terpasang, dan token FCM opsional. |
| `POST` | `/api/v1/feedback` | Mengirim feedback pengguna (`category`, `message`, `appVersion`). |

## Protected Admin Endpoints (Discord Bot & CI Release Pipeline)
Semua endpoint `/api/v1/admin/*` wajib menyertakan:
- `Authorization: Bearer <DRX_ADMIN_API_SECRET>`
- Anti-replay HMAC headers: `X-Drx-Timestamp`, `X-Drx-Nonce`, `X-Drx-Signature`
- Header identitas Discord untuk audit & verifikasi scope: `X-Discord-User-Id`, `X-Discord-Guild-Id`

| Method | Endpoint | Deskripsi |
|---|---|---|
| `POST` | `/api/v1/admin/announcements` | Membuat / menyiarkan / menjadwalkan announcement (`GENERAL`, `IMPORTANT`, `UPDATE`, `EVENT`, `MAINTENANCE`, `SECURITY`, `GAMING_TIPS`, `FEATURE_NEWS`, `SYSTEM_NOTICE`). |
| `PATCH` | `/api/v1/admin/announcements/{id}` | Edit, publish, atau unpublish announcement. |
| `DELETE` | `/api/v1/admin/announcements/{id}` | Menghapus announcement dari DB & Firestore. |
| `POST` | `/api/v1/admin/updates` | Mempublikasikan metadata APK terbaru (`versionName`, `versionCode`, `downloadUrl`, `checksumSha256`, `forceUpdate`, `minimumSupportedVersion`). |
| `POST` | `/api/v1/admin/version` | Alias `/api/v1/admin/updates`. |
| `POST` | `/api/v1/admin/maintenance` | Mengaktifkan / menonaktifkan mode maintenance remote. |
| `POST` | `/api/v1/admin/popup` | Mengatur popup pengumuman global. |
| `POST` | `/api/v1/admin/autoinfo/config` & `/trigger` | Mengatur pause/resume/interval atau memicu Automatic DRX Information Bot. |
| `GET` | `/api/v1/admin/statistics` | Statistik nyata dari DB (announcements, views, feedback, perangkat aktif, versi lama vs baru). |
| `GET` | `/api/v1/admin/history` | Riwayat announcement & rilis APK. |
| `GET` | `/api/v1/admin/audit` | Log audit tindakan Owner. |
| `GET` | `/api/v1/admin/feedback` | Daftar feedback pengguna. |
