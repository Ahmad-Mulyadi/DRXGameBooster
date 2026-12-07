# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v1.51.3)

- **Application ID:** `com.derrex.gameturbo`
- **Version:** `1.51.3` (`versionCode=15`)
- **Last Updated:** `2026-12-07 11:40:29 UTC`

## 1. Independent Stage Results

| Stage | Status | Updated (UTC) | Details |
|---|---|---|---|
| Debug APK (`assembleDebug`) | **PASSED** | `2026-12-07 11:40:29 UTC` | DRX-GAME-TURBO-PRO-DEBUG.apk verified (35393274 bytes, chmod 0644) |
| Validate APK (`aapt2` + `apksigner` + ZIP) | **PASSED** | `2026-12-04 01:27:02 UTC` | Debug APK valid (31319225 bytes, chmod 0644); WARNING: src/apk/DRX-GAME-TURBO-PRO.apk failed release signature/version validation |
| Release APK (`assembleRelease`) | **FAILED** | `2026-11-29 09:09:38 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:assembleRelease failed cleanly without modifying Debug APK |
| Release AAB (`bundleRelease`) | **FAILED** | `2026-11-29 09:10:10 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:bundleRelease failed cleanly without affecting APK artifacts |
| Validate AAB (ZIP + Manifest) | **FAILED** | `2026-11-29 09:10:19 UTC` | Release AAB not found at /app/applet/src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab (requires signed :app:bundleRelease) |
| Android Lint (`lintDebug`) | **PASSED** | `2026-11-30 09:57:19 UTC` | :app:lintDebug completed with 0 errors |
| Unit & Robolectric Tests (`testDebugUnitTest`) | **PASSED** | `2026-12-04 00:33:03 UTC` | :app:testDebugUnitTest passed |

## 2. Exported Artifacts & Permissions

| Artifact | Path | Status | Size | SHA-256 |
|---|---|---|---|---|
| Debug APK | `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `35393274` bytes | `9677ba4430f4262d...` |
| Platform Debug Mirror | `.build-outputs/app-debug.apk` | Present (`0o644`) | `35393274` bytes | `9677ba4430f4262d...` |
| Release APK | `src/apk/DRX-GAME-TURBO-PRO.apk` | Present (`0o644`) | `25408820` bytes | `a4271c4d37db3872...` |
| Release AAB | `src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab` | Missing | - | - |
| Checksums | `src/logs/SHA256SUMS.txt` | Present (`0o644`) | `279` bytes | `2857ba5802e4eb3b...` |
| Build Log | `src/logs/build-log.txt` | Present (`0o644`) | `239954` bytes | `3b5dfd7257ce013a...` |

## 3. AI Studio Download & Export Notes

- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.
- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.
- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.
