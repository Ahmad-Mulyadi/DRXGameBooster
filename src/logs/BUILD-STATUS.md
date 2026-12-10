# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v1.53.0)

- **Application ID:** `com.derrex.gameturbo`
- **Version:** `1.53.0` (`versionCode=17`)
- **Last Updated:** `2026-12-10 22:13:45 UTC`

## 1. Independent Stage Results

| Stage | Status | Updated (UTC) | Details |
|---|---|---|---|
| Debug APK (`assembleDebug`) | **PASSED** | `2026-12-10 22:13:42 UTC` | DRX-GAME-TURBO-PRO-DEBUG.apk verified (44841655 bytes, chmod 0644) |
| Validate APK (`aapt2` + `apksigner` + ZIP) | **PASSED** | `2026-12-10 22:13:45 UTC` | Debug APK valid (44841655 bytes, chmod 0644); Release APK not present (signing not configured) |
| Release APK (`assembleRelease`) | **FAILED** | `2026-12-10 22:12:44 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:assembleRelease failed cleanly without modifying Debug APK |
| Release AAB (`bundleRelease`) | **FAILED** | `2026-11-29 09:10:10 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:bundleRelease failed cleanly without affecting APK artifacts |
| Validate AAB (ZIP + Manifest) | **FAILED** | `2026-11-29 09:10:19 UTC` | Release AAB not found at /app/applet/src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab (requires signed :app:bundleRelease) |
| Android Lint (`lintDebug`) | **PASSED** | `2026-12-07 13:02:56 UTC` | :app:lintDebug completed with 0 errors |
| Unit & Robolectric Tests (`testDebugUnitTest`) | **PASSED** | `2026-12-07 14:47:31 UTC` | :app:testDebugUnitTest passed |

## 2. Exported Artifacts & Permissions

| Artifact | Path | Status | Size | SHA-256 |
|---|---|---|---|---|
| Debug APK | `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `44841655` bytes | `0ee8441af36723b4...` |
| Platform Debug Mirror | `.build-outputs/app-debug.apk` | Present (`0o644`) | `44841655` bytes | `0ee8441af36723b4...` |
| Release APK | `src/apk/DRX-GAME-TURBO-PRO.apk` | Missing | - | - |
| Release AAB | `src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab` | Missing | - | - |
| Checksums | `src/logs/SHA256SUMS.txt` | Present (`0o644`) | `186` bytes | `601774d5ce9a97d4...` |
| Build Log | `src/logs/build-log.txt` | Present (`0o644`) | `363792` bytes | `1b29106a6e001632...` |

## 3. AI Studio Download & Export Notes

- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.
- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.
- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.
