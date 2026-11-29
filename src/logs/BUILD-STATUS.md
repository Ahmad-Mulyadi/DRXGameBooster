# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v1.30.0)

- **Application ID:** `com.derrex.gameturbo`
- **Version:** `1.30.0` (`versionCode=9`)
- **Last Updated:** `2026-11-29 09:10:19 UTC`

## 1. Independent Stage Results

| Stage | Status | Updated (UTC) | Details |
|---|---|---|---|
| Debug APK (`assembleDebug`) | **PASSED** | `2026-11-29 09:08:34 UTC` | DRX-GAME-TURBO-PRO-DEBUG.apk verified (27022169 bytes, chmod 0644) |
| Validate APK (`aapt2` + `apksigner` + ZIP) | **PASSED** | `2026-11-29 09:09:11 UTC` | Debug APK valid (27022169 bytes, chmod 0644); WARNING: src/apk/DRX-GAME-TURBO-PRO.apk failed release signature/version validation |
| Release APK (`assembleRelease`) | **FAILED** | `2026-11-29 09:09:38 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:assembleRelease failed cleanly without modifying Debug APK |
| Release AAB (`bundleRelease`) | **FAILED** | `2026-11-29 09:10:10 UTC` | Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; :app:bundleRelease failed cleanly without affecting APK artifacts |
| Validate AAB (ZIP + Manifest) | **FAILED** | `2026-11-29 09:10:19 UTC` | Release AAB not found at /app/applet/src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab (requires signed :app:bundleRelease) |
| Android Lint (`lintDebug`) | `NOT RUN` | - | - |
| Unit & Robolectric Tests (`testDebugUnitTest`) | `NOT RUN` | - | - |

## 2. Exported Artifacts & Permissions

| Artifact | Path | Status | Size | SHA-256 |
|---|---|---|---|---|
| Debug APK | `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk` | Present (`0o644`) | `27022169` bytes | `f2a8ffb4856a6eaa...` |
| Platform Debug Mirror | `.build-outputs/app-debug.apk` | Present (`0o644`) | `27022169` bytes | `f2a8ffb4856a6eaa...` |
| Release APK | `src/apk/DRX-GAME-TURBO-PRO.apk` | Present (`0o644`) | `25408820` bytes | `a4271c4d37db3872...` |
| Release AAB | `src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab` | Missing | - | - |
| Checksums | `src/logs/SHA256SUMS.txt` | Present (`0o644`) | `279` bytes | `9dd7ad11d3eda6bc...` |
| Build Log | `src/logs/build-log.txt` | Present (`0o644`) | `57583` bytes | `4ab73fc4284c3f08...` |

## 3. AI Studio Download & Export Notes

- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.
- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.
- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.
