# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v1.60.0)

- **Application ID:** `com.derrex.gameturbo`
- **Version:** `1.60.0` (`versionCode=19`)
- **Last Updated:** `2026-12-27 05:16:35 UTC`

## 1. Independent Stage Results

| Stage | Status | Updated (UTC) | Details |
|---|---|---|---|
| Debug APK (`assembleDebug`) | **PASSED** | `2026-12-25 13:28:42 UTC` | DRX-GAME-TURBO-PRO-DEBUG.apk & v1.60.0-DEBUG verified in src/apk/ & releases/ (46478715 bytes, chmod 0644) |
| Validate APK (`aapt2` + `apksigner` + ZIP) | **PASSED** | `2026-12-27 05:16:35 UTC` | DRX-GAME-TURBO-PRO-DEBUG.apk & v1.60.0-DEBUG valid in src/apk/ & releases/ (47293128 bytes, chmod 0644); Release APK not present (signing not configured) |
| Release APK (`assembleRelease`) | **FAILED** | `2026-12-11 03:36:20 UTC` | Release APK membutuhkan signing key produksi yang valid (my-upload-key.jks atau KEYSTORE_PATH, STORE_PASSWORD, dan KEY_PASSWORD belum dikonfigurasi); proses release dihentikan tanpa memengaruhi Debug APK |
| Release AAB (`bundleRelease`) | **FAILED** | `2026-11-29 09:10:10 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:bundleRelease failed cleanly without affecting APK artifacts |
| Validate AAB (ZIP + Manifest) | **FAILED** | `2026-11-29 09:10:19 UTC` | Release AAB not found at /app/applet/src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab (requires signed :app:bundleRelease) |
| Android Lint (`lintDebug`) | **PASSED** | `2026-12-10 23:29:27 UTC` | :app:lintDebug completed with 0 errors |
| Unit & Robolectric Tests (`testDebugUnitTest`) | **PASSED** | `2026-12-13 14:20:53 UTC` | :app:testDebugUnitTest passed |

## 2. Exported Artifacts & Permissions

| Artifact | Path | Status | Size | SHA-256 |
|---|---|---|---|---|
| Debug APK (src/apk) | `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `47293128` bytes | `d3c668b501dbc8de...` |
| Versioned Debug APK (src/apk v1.60.0) | `src/apk/DRX-GAME-TURBO-PRO-v1.60.0-DEBUG.apk` | Present (`0o644`) | `47293128` bytes | `d3c668b501dbc8de...` |
| Debug APK (releases) | `releases/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `47293128` bytes | `d3c668b501dbc8de...` |
| Versioned Debug APK (releases v1.60.0) | `releases/DRX-GAME-TURBO-PRO-v1.60.0-DEBUG.apk` | Present (`0o644`) | `47293128` bytes | `d3c668b501dbc8de...` |
| Release APK (v1.60.0) | `src/apk/DRX-GAME-TURBO-PRO-v1.60.0.apk` | Missing | - | - |
| Release APK (releases) | `releases/DRX-GAME-TURBO-PRO-v1.60.0.apk` | Missing | - | - |
| Platform Debug Mirror | `.build-outputs/app-debug.apk` | Present (`0o644`) | `47293128` bytes | `d3c668b501dbc8de...` |
| Release APK (canonical) | `src/apk/DRX-GAME-TURBO-PRO.apk` | Missing | - | - |
| Release AAB | `src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab` | Missing | - | - |
| Checksums | `src/logs/SHA256SUMS.txt` | Present (`0o644`) | `515` bytes | `9ea06739b94589a0...` |
| APK Checksums | `src/logs/APK-SHA256SUMS.txt` | Present (`0o644`) | `525` bytes | `59c29708287bc328...` |
| APK Build Report | `src/logs/APK-BUILD-REPORT.txt` | Present (`0o644`) | `2515` bytes | `724be9ce3da7e5d0...` |
| Build Log | `src/logs/build-log.txt` | Present (`0o644`) | `499947` bytes | `293e76d148045e2c...` |

## 3. AI Studio Download & Export Notes

- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.
- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.
- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.
