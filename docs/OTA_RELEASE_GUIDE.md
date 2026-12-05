# DRX GAME TURBO PRO — Official OTA Release Guide

Aplikasi membaca pembaruan secara otomatis dari **DRX Official Update Server** pada repositori resmi:
`https://github.com/Ahmad-Mulyadi/DRXGameBooster`

## Endpoint Resmi yang Tertanam di Aplikasi
1. **GitHub Releases API (Utama):**
   `https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest`
   (dengan inspeksi `/releases?per_page=10` dan `/repos/Ahmad-Mulyadi/DRXGameBooster` untuk membedakan repo belum punya rilis vs error 404).
2. **GitHub Releases Manifest Asset (Sekunder):**
   `https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json`
3. **Raw Repository Manifest Fallback (`src/update-manifest.json`):**
   `https://raw.githubusercontent.com/Ahmad-Mulyadi/DRXGameBooster/main/src/update-manifest.json`

## Alur Rilis Update Otomatis via GitHub Actions

Workflow `.github/workflows/drx-release-control.yml` akan otomatis berjalan saat tag `v*` di-push atau dipicu manual lewat **Actions -> Run workflow**:
1. Menjalankan test Backend, Discord Bot, dan Android Unit + Robolectric Tests.
2. Membangun **Debug APK** (`src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`) serta **Release APK/AAB** (bila secrets keystore dikonfigurasi).
3. Memilih APK versi tertinggi dengan prioritas **APK Release (`stable`)** di atas fallback Debug, memvalidasi `com.derrex.gameturbo`, `versionCode`, `sha256`, dan `signingCertSha256`.
4. Menghasilkan `DRXGameTurbo-v<versionName>.apk` (atau `DRXGameTurbo-v<versionName>-debug.apk` saat fallback debug) dan `update-manifest.json` di `src/ota-release/`.
5. Mengunggah kedua aset tersebut langsung ke **GitHub Releases** pada `Ahmad-Mulyadi/DRXGameBooster`.

## Alur Rilis Manual Developer (Lokal)

1. **Naikkan versi di `app/build.gradle.kts`**
   - Naikkan `versionCode` (harus lebih tinggi dari versi terpasang di perangkat pengguna).
   - Perbarui `versionName` (misalnya `"1.41.0"`).
   - Tambahkan catatan rilis di `app/src/main/java/com/example/data/model/UpdateLogData.kt`.

2. **Generate & Publikasikan Paket OTA**
   ```bash
   bash scripts/drx_release_ota.sh \
     --from-src-apk \
     --allow-debug-fallback \
     --sync-src-manifest \
     --publish \
     --title "DRX GAME TURBO PRO v1.41.0" \
     --changelog "Peningkatan stabilitas Floating HUD dan OTA Updater"
   ```
   Untuk menggunakan APK Release bertanda tangan resmi secara eksplisit:
   ```bash
   bash scripts/drx_release_ota.sh --apk app/build/outputs/apk/release/app-release.apk --publish
   ```

## Struktur Resmi `update-manifest.json`

```json
{
  "appName": "DRX GAME TURBO PRO",
  "packageName": "com.derrex.gameturbo",
  "versionName": "1.41.0",
  "versionCode": 13,
  "releaseType": "stable",
  "mandatory": false,
  "minSupportedVersionCode": 1,
  "apkAsset": "DRXGameTurbo-v1.41.0.apk",
  "apkUrl": "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/v1.41.0/DRXGameTurbo-v1.41.0.apk",
  "sha256": "<64-char-hex-sha256>",
  "signingCertSha256": "<64-char-hex-cert-sha256>",
  "fileSize": 25408820,
  "releaseDate": "2026-12-06",
  "title": "DRX GAME TURBO PRO v1.41.0",
  "changelog": [
    "Pembaruan sistem OTA resmi melalui GitHub Releases"
  ],
  "minAndroidApi": 24
}
```
