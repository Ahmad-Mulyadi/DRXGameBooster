# DRX GAME TURBO PRO — Official OTA Release Guide

Aplikasi membaca pembaruan secara otomatis dari **DRX Official Update Server** pada repositori resmi:
`https://github.com/Ahmad-Mulyadi/DRXGameBooster`

## Endpoint Resmi yang Tertanam di Aplikasi
1. **Primary Manifest (GitHub Releases Latest Asset):**
   `https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json`
2. **GitHub Releases API Fallback:**
   `https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest`
3. **Raw Repository Fallback:**
   `https://raw.githubusercontent.com/Ahmad-Mulyadi/DRXGameBooster/main/update-manifest.json`

## Alur Rilis Update oleh Developer

1. **Naikkan versi di `app/build.gradle.kts`**
   - Naikkan `versionCode` (harus lebih tinggi dari versi terpasang di perangkat pengguna).
   - Perbarui `versionName` (misalnya `"1.41.0"`).
   - Tambahkan catatan rilis di `app/src/main/java/com/example/data/model/UpdateLogData.kt`.

2. **Build APK Release yang Ditandatangani Keystore Konsisten**
   - Pastikan APK Release menggunakan **signing keystore yang sama** (`my-upload-key.jks` / upload key resmi) agar Android `PackageInstaller` dapat memperbarui aplikasi tanpa menghapus data pengguna.

3. **Generate `update-manifest.json` & Verifikasi SHA-256**
   Jalankan skrip developer:
   ```bash
   bash scripts/drx_release_ota.sh \
     --title "DRX GAME TURBO PRO v1.41.0" \
     --changelog "Perbaikan performa HUD dan peningkatan stabilitas."
   ```
   Atau gunakan APK Release yang sudah jadi:
   ```bash
   bash scripts/drx_release_ota.sh --apk path/to/app-release.apk
   ```
   Skrip akan otomatis memverifikasi `packageName` (`com.derrex.gameturbo`), menghitung ukuran file (`fileSize`), menghitung `sha256`, mengekstrak `signingCertSha256`, dan membuat paket siap unggah di `src/ota-release/`:
   - `DRX-GAME-TURBO-PRO-v<versionName>.apk`
   - `update-manifest.json`

4. **Upload ke GitHub Releases (`Ahmad-Mulyadi/DRXGameBooster`)**
   - Buat Release baru dengan tag `v<versionName>` (contoh: `v1.41.0`), atau jalankan dengan flag `--publish` bila `gh` CLI sudah login:
     ```bash
     bash scripts/drx_release_ota.sh --publish
     ```
   - Unggah **kedua asset wajib**:
     1. `DRX-GAME-TURBO-PRO-v<versionName>.apk`
     2. `update-manifest.json`
   - Setelah dipublikasikan sebagai **Latest Release**, seluruh aplikasi pengguna akan otomatis mendeteksi update, mengunduh APK langsung, memverifikasi `packageName`, `versionCode`, `sha256`, dan tanda tangan digital, lalu memasangnya via `PackageInstaller`.

## Struktur Resmi `update-manifest.json`

```json
{
  "packageName": "com.derrex.gameturbo",
  "versionName": "1.41.0",
  "versionCode": 13,
  "releaseType": "release",
  "mandatory": false,
  "minSupportedVersionCode": 1,
  "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/DRX-GAME-TURBO-PRO-v1.41.0.apk",
  "sha256": "<64-char-hex-sha256>",
  "signingCertSha256": "<64-char-hex-cert-sha256>",
  "fileSize": 25408820,
  "releaseDate": "2026-12-05",
  "title": "DRX GAME TURBO PRO v1.41.0",
  "changelog": "Ringkasan pembaruan resmi.",
  "minAndroidApi": 24
}
```
