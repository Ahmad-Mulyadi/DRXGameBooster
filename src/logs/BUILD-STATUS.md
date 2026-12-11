# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v1.53.1)

- **Application ID:** `com.derrex.gameturbo`
- **Version:** `1.53.1` (`versionCode=18`)
- **Last Updated:** `2026-12-11 01:31:18 UTC`

## 1. Independent Stage Results

| Stage | Status | Updated (UTC) | Details |
|---|---|---|---|
| Debug APK (`assembleDebug`) | **PASSED** | `2026-12-11 01:31:14 UTC` | DRX-GAME-TURBO-PRO-v1.53.1.apk & DEBUG verified (44842404 bytes, chmod 0644) |
| Validate APK (`aapt2` + `apksigner` + ZIP) | **PASSED** | `2026-12-11 01:31:18 UTC` | DRX-GAME-TURBO-PRO-v1.53.1.apk & DEBUG valid (44842404 bytes, chmod 0644); Release APK not present (signing not configured) |
| Release APK (`assembleRelease`) | **FAILED** | `2026-12-10 23:17:57 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; skipping :app:assembleRelease cleanly instead of stalling R8/signing |
| Release AAB (`bundleRelease`) | **FAILED** | `2026-11-29 09:10:10 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:bundleRelease failed cleanly without affecting APK artifacts |
| Validate AAB (ZIP + Manifest) | **FAILED** | `2026-11-29 09:10:19 UTC` | Release AAB not found at /app/applet/src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab (requires signed :app:bundleRelease) |
| Android Lint (`lintDebug`) | **PASSED** | `2026-12-10 23:29:27 UTC` | :app:lintDebug completed with 0 errors |
| Unit & Robolectric Tests (`testDebugUnitTest`) | **PASSED** | `2026-12-10 23:32:20 UTC` | :app:testDebugUnitTest passed |

## 2. Exported Artifacts & Permissions

| Artifact | Path | Status | Size | SHA-256 |
|---|---|---|---|---|
| Debug APK | `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `44842404` bytes | `a97ceec1d9b1dae8...` |
| Versioned APK | `src/apk/DRX-GAME-TURBO-PRO-v1.53.1.apk` | Present (`0o644`) | `44842404` bytes | `a97ceec1d9b1dae8...` |
| Platform Debug Mirror | `.build-outputs/app-debug.apk` | Present (`0o644`) | `44842404` bytes | `a97ceec1d9b1dae8...` |
| Release APK | `src/apk/DRX-GAME-TURBO-PRO.apk` | Missing | - | - |
| Release AAB | `src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab` | Missing | - | - |
| Checksums | `src/logs/SHA256SUMS.txt` | Present (`0o644`) | `287` bytes | `e7c2f7e1767a1b7c...` |
| Build Log | `src/logs/build-log.txt` | Present (`0o644`) | `408014` bytes | `87e56dd9d80bc7fd...` |

## 3. AI Studio Download & Export Notes

- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.
- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.
- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.
