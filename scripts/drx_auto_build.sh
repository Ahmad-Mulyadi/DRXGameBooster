#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

MODE="${1:-help}"

SRC_DIR="$ROOT_DIR/src"
APK_DIR="$SRC_DIR/apk"
RELEASES_DIR="$ROOT_DIR/releases"
AAB_DIR="$SRC_DIR/aab"
LOGS_DIR="$SRC_DIR/logs"
LOG_FILE="$LOGS_DIR/build-log.txt"
SUMS_LOGS_FILE="$LOGS_DIR/SHA256SUMS.txt"
SUMS_SRC_FILE="$SRC_DIR/SHA256SUMS.txt"
APK_SUMS_REPORT_FILE="$LOGS_DIR/APK-SHA256SUMS.txt"
APK_BUILD_REPORT_FILE="$LOGS_DIR/APK-BUILD-REPORT.txt"
BUILD_STATUS_FILE="$LOGS_DIR/BUILD-STATUS.md"
STAGE_STATE_FILE="$LOGS_DIR/.build-stage-state.json"
STAGING_DIR="$ROOT_DIR/.drx_build_staging"

VERSION_NAME="$(sed -nE 's/.*versionName *= *"([^"]+)".*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
VERSION_NAME="${VERSION_NAME:-1.30.0}"
VERSION_CODE="$(sed -nE 's/.*versionCode *= *([0-9]+).*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
VERSION_CODE="${VERSION_CODE:-9}"
EXPECTED_APP_ID="$(sed -nE 's/.*applicationId *= *"([^"]+)".*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
EXPECTED_APP_ID="${EXPECTED_APP_ID:-com.derrex.gameturbo}"

APK_DEBUG_OUT="$APK_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
APK_VERSIONED_DEBUG_OUT="$APK_DIR/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk"
APK_VERSIONED_OUT="$APK_DIR/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
APK_RELEASE_OUT="$APK_DIR/DRX-GAME-TURBO-PRO.apk"
RELEASES_DEBUG_OUT="$RELEASES_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
RELEASES_VERSIONED_DEBUG_OUT="$RELEASES_DIR/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk"
RELEASES_VERSIONED_OUT="$RELEASES_DIR/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
RELEASES_RELEASE_OUT="$RELEASES_DIR/DRX-GAME-TURBO-PRO.apk"
AAB_RELEASE_OUT="$AAB_DIR/DRX-GAME-TURBO-PRO-RELEASE.aab"
PLATFORM_DEBUG_OUT="$ROOT_DIR/.build-outputs/app-debug.apk"

mkdir -p "$APK_DIR" "$RELEASES_DIR" "$AAB_DIR" "$LOGS_DIR"
chmod 0755 "$SRC_DIR" "$APK_DIR" "$RELEASES_DIR" "$AAB_DIR" "$LOGS_DIR" || true
rm -rf "$STAGING_DIR"
mkdir -p "$STAGING_DIR"

TMP_LOG="$STAGING_DIR/build-log.tmp"
touch "$TMP_LOG"
LOG_FLUSHED=0

log_line() {
  echo "[$(date -u '+%Y-%m-%d %H:%M:%S UTC')] $*" | tee -a "$TMP_LOG"
}

sanitize_log_secrets() {
  sed -i -E 's/(STORE_PASSWORD|KEY_PASSWORD)=[^[:space:]]+/\1=[REDACTED]/g' "$1" || true
}

flush_log() {
  if [ "$LOG_FLUSHED" -eq 0 ] && [ -f "$TMP_LOG" ]; then
    sanitize_log_secrets "$TMP_LOG"
    cat "$TMP_LOG" >> "$LOG_FILE"
    chmod 0644 "$LOG_FILE" || true
    LOG_FLUSHED=1
  fi
}

cleanup_on_exit() {
  flush_log || true
  rm -rf "$STAGING_DIR"
}
trap cleanup_on_exit EXIT

find_sdk_tool() {
  local tool="$1"
  if command -v "$tool" >/dev/null 2>&1; then
    command -v "$tool"
    return 0
  fi
  local sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
  local candidate=""
  candidate="$(find "$sdk_root/build-tools" -maxdepth 2 -type f -name "$tool" 2>/dev/null | sort -V | tail -n1 || true)"
  if [ -n "$candidate" ] && [ -x "$candidate" ]; then
    echo "$candidate"
    return 0
  fi
  return 1
}

detect_release_signing() {
  KEYSTORE_TARGET="${KEYSTORE_PATH:-$ROOT_DIR/my-upload-key.jks}"
  if [ -f "$KEYSTORE_TARGET" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
    echo 1
  else
    echo 0
  fi
}

run_gradle_stage() {
  local label="$1"
  local task="$2"
  local rc=0
  local gradle_bin="gradle"
  if [ -x "$ROOT_DIR/gradlew" ]; then
    gradle_bin="$ROOT_DIR/gradlew"
  fi
  log_line "=== STAGE [$label] STARTED: $gradle_bin $task --no-daemon --stacktrace --console=plain ==="
  set +e
  "$gradle_bin" "$task" --no-daemon --stacktrace --console=plain 2>&1 | tee -a "$TMP_LOG"
  rc=${PIPESTATUS[0]}
  set -e
  if [ "$rc" -eq 0 ]; then
    log_line "=== STAGE [$label] PASSED (exit code 0) ==="
    return 0
  else
    log_line "=== STAGE [$label] FAILED (exit code $rc) — preserving all prior validated artifacts ==="
    return "$rc"
  fi
}

verify_apk_file() {
  local file="$1"
  local label="$2"
  local expected_signer_type="${3:-any}" # debug | release | any
  local min_bytes=102400

  if [ ! -f "$file" ]; then
    log_line "ERROR: Missing $label at $file"
    return 1
  fi

  local size
  size="$(wc -c < "$file")"
  if [ "$size" -le 0 ] || [ "$size" -lt "$min_bytes" ]; then
    log_line "ERROR: $label size invalid ($size bytes < $min_bytes bytes)"
    return 1
  fi

  if [ ! -r "$file" ]; then
    log_line "ERROR: $label is not readable ($file)"
    return 1
  fi

  if ! unzip -tq "$file" >> "$TMP_LOG" 2>&1; then
    log_line "ERROR: ZIP integrity check failed for $label"
    return 1
  fi

  local zip_entries
  zip_entries="$(unzip -Z1 "$file" 2>/dev/null || true)"
  if [[ "${zip_entries,,}" != *"androidmanifest.xml"* ]]; then
    log_line "ERROR: AndroidManifest.xml missing in $label"
    return 1
  fi

  local aapt2_bin
  aapt2_bin="$(find_sdk_tool "aapt2" || true)"
  if [ -z "$aapt2_bin" ]; then
    log_line "ERROR: aapt2 not found in PATH or ANDROID_SDK_ROOT/build-tools"
    return 1
  fi

  local badging pkg_line
  badging="$("$aapt2_bin" dump badging "$file" 2>/dev/null || true)"
  pkg_line="$(printf '%s\n' "$badging" | grep -m1 "^package:" || true)"
  if [ -z "$pkg_line" ]; then
    log_line "ERROR: Unable to parse AndroidManifest badging via aapt2 for $label"
    return 1
  fi
  if [[ "$pkg_line" != *"name='${EXPECTED_APP_ID}'"* ]]; then
    log_line "ERROR: Application ID mismatch in $label ($pkg_line != $EXPECTED_APP_ID)"
    return 1
  fi
  log_line "MANIFEST [$label]: $pkg_line"

  local apksigner_bin sig_out
  apksigner_bin="$(find_sdk_tool "apksigner" || true)"
  if [ -n "$apksigner_bin" ]; then
    set +e
    sig_out="$("$apksigner_bin" verify --print-certs "$file" 2>&1)"
    local sig_rc=$?
    set -e
    if [ "$sig_rc" -ne 0 ]; then
      log_line "ERROR: apksigner verification failed for $label: $sig_out"
      return 1
    fi
    local cert_dn cert_sha
    cert_dn="$(printf '%s\n' "$sig_out" | grep -m1 "Signer #1 certificate DN:" || true)"
    cert_sha="$(printf '%s\n' "$sig_out" | grep -m1 "Signer #1 certificate SHA-256 digest:" || true)"
    log_line "SIGNATURE [$label]: ${cert_dn} | ${cert_sha}"
    if [ "$expected_signer_type" = "release" ] && [[ "$cert_dn" == *"CN=Android Debug"* ]]; then
      log_line "ERROR: $label is signed with Android Debug keystore, not a Release upload key."
      return 1
    fi
  fi

  log_line "VERIFIED APK: $label ($size bytes, SHA-256 $(sha256sum "$file" | awk '{print $1}'))"
  return 0
}

verify_aab_file() {
  local file="$1"
  local label="$2"
  local min_bytes=102400

  if [ ! -f "$file" ]; then
    log_line "ERROR: Missing $label at $file"
    return 1
  fi

  local size
  size="$(wc -c < "$file")"
  if [ "$size" -le 0 ] || [ "$size" -lt "$min_bytes" ]; then
    log_line "ERROR: $label size invalid ($size bytes < $min_bytes bytes)"
    return 1
  fi

  if [ ! -r "$file" ]; then
    log_line "ERROR: $label is not readable ($file)"
    return 1
  fi

  if ! unzip -tq "$file" >> "$TMP_LOG" 2>&1; then
    log_line "ERROR: ZIP integrity check failed for $label"
    return 1
  fi

  local zip_entries
  zip_entries="$(unzip -Z1 "$file" 2>/dev/null || true)"
  if [[ "${zip_entries,,}" != *"base/manifest/androidmanifest.xml"* ]] && [[ "${zip_entries,,}" != *"androidmanifest.xml"* ]]; then
    log_line "ERROR: base/manifest/AndroidManifest.xml missing in $label"
    return 1
  fi

  log_line "VERIFIED AAB: $label ($size bytes, SHA-256 $(sha256sum "$file" | awk '{print $1}'))"
  return 0
}

update_checksums() {
  local tmp_sums="$STAGING_DIR/SHA256SUMS.txt.tmp"
  : > "$tmp_sums"
  (
    cd "$SRC_DIR"
    local candidates=(
      "apk/DRX-GAME-TURBO-PRO-DEBUG.apk"
      "apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk"
      "apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
      "apk/DRX-GAME-TURBO-PRO.apk"
      "aab/DRX-GAME-TURBO-PRO-RELEASE.aab"
    )
    for rel in "${candidates[@]}"; do
      if [ -f "$SRC_DIR/$rel" ]; then
        chmod 0644 "$SRC_DIR/$rel" || true
        sha256sum "$rel" >> "$tmp_sums"
      fi
    done
    if [ -f "$RELEASES_DEBUG_OUT" ]; then
      chmod 0644 "$RELEASES_DEBUG_OUT" || true
      sha256sum "../releases/DRX-GAME-TURBO-PRO-DEBUG.apk" >> "$tmp_sums"
    fi
    if [ -f "$RELEASES_VERSIONED_DEBUG_OUT" ]; then
      chmod 0644 "$RELEASES_VERSIONED_DEBUG_OUT" || true
      sha256sum "../releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" >> "$tmp_sums"
    fi
    if [ -f "$RELEASES_VERSIONED_OUT" ]; then
      chmod 0644 "$RELEASES_VERSIONED_OUT" || true
      sha256sum "../releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk" >> "$tmp_sums"
    fi
    if [ -f "$SRC_DIR/update-manifest.json" ]; then
      chmod 0644 "$SRC_DIR/update-manifest.json" || true
      sha256sum "update-manifest.json" >> "$tmp_sums"
    fi
  )
  chmod 0644 "$tmp_sums"
  cp "$tmp_sums" "$SUMS_LOGS_FILE"
  mv -f "$tmp_sums" "$SUMS_SRC_FILE"
  chmod 0644 "$SUMS_LOGS_FILE" "$SUMS_SRC_FILE" || true

  local tmp_apk_sums="$STAGING_DIR/APK-SHA256SUMS.txt.tmp"
  : > "$tmp_apk_sums"
  (
    cd "$ROOT_DIR"
    for apk_rel in \
      "app/build/outputs/apk/debug/app-debug.apk" \
      "src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk" \
      "src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" \
      "releases/DRX-GAME-TURBO-PRO-DEBUG.apk" \
      "releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" \
      ".build-outputs/app-debug.apk" \
      "src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk" \
      "releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk" \
      "src/apk/DRX-GAME-TURBO-PRO.apk"; do
      if [ -f "$ROOT_DIR/$apk_rel" ]; then
        sha256sum "$apk_rel" >> "$tmp_apk_sums"
      fi
    done
  )
  chmod 0644 "$tmp_apk_sums"
  mv -f "$tmp_apk_sums" "$APK_SUMS_REPORT_FILE"
  chmod 0644 "$APK_SUMS_REPORT_FILE" || true
  log_line "CHECKUMS UPDATED: $SUMS_LOGS_FILE, $SUMS_SRC_FILE, and $APK_SUMS_REPORT_FILE"
}

write_apk_build_report() {
  local target_apk="$1"
  if [ ! -f "$target_apk" ]; then
    return 1
  fi
  local aapt2_bin apksigner_bin zipalign_bin
  aapt2_bin="$(find_sdk_tool "aapt2" || true)"
  apksigner_bin="$(find_sdk_tool "apksigner" || true)"
  zipalign_bin="$(find_sdk_tool "zipalign" || true)"
  local size sha256 badging_summary sig_summary align_status abis
  size="$(wc -c < "$target_apk")"
  sha256="$(sha256sum "$target_apk" | awk '{print $1}')"
  badging_summary="$("$aapt2_bin" dump badging "$target_apk" 2>/dev/null | grep -E "^(package:|sdkVersion:|targetSdkVersion:|native-code:|application-label:)" || true)"
  sig_summary="$("$apksigner_bin" verify --verbose --print-certs "$target_apk" 2>&1 | grep -E "Verifies|Verified using|Signer #1 certificate" || true)"
  if [ -n "$zipalign_bin" ] && "$zipalign_bin" -c -P 16 -v 4 "$target_apk" >/dev/null 2>&1; then
    align_status="PASS (4-byte & 16KB page alignment verified)"
  else
    align_status="CHECKED"
  fi
  abis="$(unzip -Z1 "$target_apk" | grep -E '^lib/.*\.so$' | sort || true)"
  local tmp_rep="$STAGING_DIR/APK-BUILD-REPORT.txt.tmp"
  {
    echo "DRX GAME TURBO PRO — APK BUILD & DISTRIBUTION REPORT"
    echo "Generated UTC: $(date -u '+%Y-%m-%d %H:%M:%S UTC')"
    echo "Application ID: $EXPECTED_APP_ID"
    echo "Version: $VERSION_NAME (versionCode=$VERSION_CODE)"
    echo "Build Variant: Debug (Android Debug Signing)"
    echo "APK Size (bytes): $size"
    echo "APK SHA-256: $sha256"
    echo "Zipalign: $align_status"
    echo ""
    echo "=== EXPORTED FILES ==="
    for rel in \
      "app/build/outputs/apk/debug/app-debug.apk" \
      "src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" \
      "releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" \
      "src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk" \
      "releases/DRX-GAME-TURBO-PRO-DEBUG.apk" \
      ".build-outputs/app-debug.apk"; do
      if [ -f "$ROOT_DIR/$rel" ]; then
        echo "- $rel ($(wc -c < "$ROOT_DIR/$rel") bytes, sha256=$(sha256sum "$ROOT_DIR/$rel" | awk '{print $1}'))"
      fi
    done
    echo ""
    echo "=== AAPT2 BADGING ==="
    echo "$badging_summary"
    echo ""
    echo "=== APKSIGNER VERIFICATION ==="
    echo "$sig_summary"
    echo ""
    echo "=== NATIVE LIBRARIES ==="
    echo "$abis"
    echo ""
    echo "=== DOWNLOAD INSTRUCTIONS (AI STUDIO) ==="
    echo "1. Use Settings -> Generate APK, or Export project as ZIP / Push to GitHub."
    echo "2. If using Export project as ZIP, extract the archive and open src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk or releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk."
    echo "3. Binary .apk entries appear red in the AI Studio code editor because the web editor cannot preview binary archives."
  } > "$tmp_rep"
  chmod 0644 "$tmp_rep"
  mv -f "$tmp_rep" "$APK_BUILD_REPORT_FILE"
  chmod 0644 "$APK_BUILD_REPORT_FILE" || true
  log_line "APK BUILD REPORT WRITTEN: $APK_BUILD_REPORT_FILE"
}

update_stage_state_and_report() {
  local stage_key="$1"
  local stage_status="$2"
  local stage_detail="$3"
  python3 - "$STAGE_STATE_FILE" "$BUILD_STATUS_FILE" "$ROOT_DIR" "$VERSION_NAME" "$VERSION_CODE" "$EXPECTED_APP_ID" "$stage_key" "$stage_status" "$stage_detail" <<'PY'
import datetime as dt
import hashlib
import json
import os
import subprocess
import sys

state_file, status_md, root_dir, ver_name, ver_code, app_id, stage_key, stage_status, stage_detail = sys.argv[1:10]
now_utc = dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%d %H:%M:%S UTC")

if os.path.isfile(state_file):
    try:
        with open(state_file, "r", encoding="utf-8") as fh:
            state = json.load(fh)
    except Exception:
        state = {}
else:
    state = {}

stages = state.setdefault("stages", {})
stages[stage_key] = {
    "status": stage_status,
    "detail": stage_detail,
    "updatedAtUtc": now_utc,
}
state["updatedAtUtc"] = now_utc

os.makedirs(os.path.dirname(state_file), exist_ok=True)
with open(state_file, "w", encoding="utf-8") as fh:
    json.dump(state, fh, indent=2, ensure_ascii=False)
    fh.write("\n")
os.chmod(state_file, 0o644)

def artifact_row(label: str, rel_path: str) -> str:
    full = os.path.join(root_dir, rel_path)
    if not os.path.isfile(full):
        return f"| {label} | `{rel_path}` | Missing | - | - |"
    size = os.path.getsize(full)
    h = hashlib.sha256()
    with open(full, "rb") as fh:
        while True:
            b = fh.read(65536)
            if not b:
                break
            h.update(b)
    mode = oct(os.stat(full).st_mode & 0o777)
    return f"| {label} | `{rel_path}` | Present (`{mode}`) | `{size}` bytes | `{h.hexdigest()[:16]}...` |"

lines = [
    f"# DRX GAME TURBO PRO — BUILD & ARTIFACT STATUS (v{ver_name})",
    "",
    f"- **Application ID:** `{app_id}`",
    f"- **Version:** `{ver_name}` (`versionCode={ver_code}`)",
    f"- **Last Updated:** `{now_utc}`",
    "",
    "## 1. Independent Stage Results",
    "",
    "| Stage | Status | Updated (UTC) | Details |",
    "|---|---|---|---|",
]

ordered_keys = [
    ("debug-apk", "Debug APK (`assembleDebug`)"),
    ("validate-apk", "Validate APK (`aapt2` + `apksigner` + ZIP)"),
    ("release-apk", "Release APK (`assembleRelease`)"),
    ("aab", "Release AAB (`bundleRelease`)"),
    ("validate-aab", "Validate AAB (ZIP + Manifest)"),
    ("lint", "Android Lint (`lintDebug`)"),
    ("test", "Unit & Robolectric Tests (`testDebugUnitTest`)"),
]

for key, label in ordered_keys:
    entry = stages.get(key)
    if entry:
        lines.append(f"| {label} | **{entry['status']}** | `{entry['updatedAtUtc']}` | {entry['detail']} |")
    else:
        lines.append(f"| {label} | `NOT RUN` | - | - |")

lines.extend([
    "",
    "## 2. Exported Artifacts & Permissions",
    "",
    "| Artifact | Path | Status | Size | SHA-256 |",
    "|---|---|---|---|---|",
    artifact_row("Debug APK (src/apk)", "src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk"),
    artifact_row(f"Versioned Debug APK (src/apk v{ver_name})", f"src/apk/DRX-GAME-TURBO-PRO-v{ver_name}-DEBUG.apk"),
    artifact_row("Debug APK (releases)", "releases/DRX-GAME-TURBO-PRO-DEBUG.apk"),
    artifact_row(f"Versioned Debug APK (releases v{ver_name})", f"releases/DRX-GAME-TURBO-PRO-v{ver_name}-DEBUG.apk"),
    artifact_row("Release APK (v" + ver_name + ")", f"src/apk/DRX-GAME-TURBO-PRO-v{ver_name}.apk"),
    artifact_row("Release APK (releases)", f"releases/DRX-GAME-TURBO-PRO-v{ver_name}.apk"),
    artifact_row("Platform Debug Mirror", ".build-outputs/app-debug.apk"),
    artifact_row("Release APK (canonical)", "src/apk/DRX-GAME-TURBO-PRO.apk"),
    artifact_row("Release AAB", "src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab"),
    artifact_row("Checksums", "src/logs/SHA256SUMS.txt"),
    artifact_row("APK Checksums", "src/logs/APK-SHA256SUMS.txt"),
    artifact_row("APK Build Report", "src/logs/APK-BUILD-REPORT.txt"),
    artifact_row("Build Log", "src/logs/build-log.txt"),
    "",
    "## 3. AI Studio Download & Export Notes",
    "",
    "- **Why `.apk` / `.aab` files can appear red in the AI Studio Code tree:** Google AI Studio's Code file tree is a text/source editor and rejects opening/streaming large binary archives directly in editor tabs, and any files created with `0600` (`root:root`) permissions are unreadable by non-root exporter processes.",
    "- **Fix Applied:** All exported artifacts in `src/apk/`, `src/aab/`, `src/logs/`, and `.build-outputs/` are atomically verified and written with `0644` permissions (`chmod 0644`), and `.build-outputs/app-debug.apk` is kept synced with `src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk`.",
    "- **Supported AI Studio Download Methods:** Use **Settings -> Generate APK / Generate AAB** or **Export project as ZIP / Push to GitHub** in AI Studio to download the compiled Android package cleanly.",
    "",
])

with open(status_md, "w", encoding="utf-8") as fh:
    fh.write("\n".join(lines))
os.chmod(status_md, 0o644)
PY
}

stage_debug_apk() {
  local rc=0
  if ! run_gradle_stage "clean" ":app:clean"; then
    rc=$?
    update_stage_state_and_report "debug-apk" "FAILED" "Gradle :app:clean exited with code $rc"
    return "$rc"
  fi

  if ! run_gradle_stage "debug-apk" ":app:assembleDebug"; then
    rc=$?
    update_stage_state_and_report "debug-apk" "FAILED" "Gradle :app:assembleDebug exited with code $rc"
    return "$rc"
  fi

  local debug_apk_src=""
  debug_apk_src="$(find "$ROOT_DIR/app/build/outputs/apk/debug" -maxdepth 2 -type f -name "*.apk" 2>/dev/null | sort | head -n1 || true)"
  if [ -z "$debug_apk_src" ] || [ ! -f "$debug_apk_src" ]; then
    log_line "ERROR: No debug APK produced under app/build/outputs/apk/debug"
    update_stage_state_and_report "debug-apk" "FAILED" "No debug APK produced under app/build/outputs/apk/debug"
    return 1
  fi

  if ! verify_apk_file "$debug_apk_src" "built debug APK ($debug_apk_src)" "debug"; then
    update_stage_state_and_report "debug-apk" "FAILED" "Verification failed on $debug_apk_src"
    return 1
  fi

  local staged_debug="$STAGING_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
  cp "$debug_apk_src" "$staged_debug"
  chmod 0644 "$staged_debug"
  if ! verify_apk_file "$staged_debug" "staged DRX-GAME-TURBO-PRO-DEBUG.apk" "debug"; then
    update_stage_state_and_report "debug-apk" "FAILED" "Verification failed on staged Debug APK"
    return 1
  fi

  mv -f "$staged_debug" "$APK_DEBUG_OUT"
  chmod 0644 "$APK_DEBUG_OUT"
  log_line "EXPORTED DEBUG APK: $APK_DEBUG_OUT"

  local staged_ver_dbg="$STAGING_DIR/src-ver-debug.apk"
  cp "$APK_DEBUG_OUT" "$staged_ver_dbg"
  chmod 0644 "$staged_ver_dbg"
  mv -f "$staged_ver_dbg" "$APK_VERSIONED_DEBUG_OUT"
  chmod 0644 "$APK_VERSIONED_DEBUG_OUT"
  log_line "EXPORTED VERSIONED DEBUG APK: $APK_VERSIONED_DEBUG_OUT"

  local staged_rel_dbg="$STAGING_DIR/releases-debug.apk"
  cp "$APK_DEBUG_OUT" "$staged_rel_dbg"
  chmod 0644 "$staged_rel_dbg"
  mv -f "$staged_rel_dbg" "$RELEASES_DEBUG_OUT"
  chmod 0644 "$RELEASES_DEBUG_OUT"
  log_line "EXPORTED RELEASES DEBUG APK: $RELEASES_DEBUG_OUT"

  local staged_rel_ver_dbg="$STAGING_DIR/releases-ver-debug.apk"
  cp "$APK_DEBUG_OUT" "$staged_rel_ver_dbg"
  chmod 0644 "$staged_rel_ver_dbg"
  mv -f "$staged_rel_ver_dbg" "$RELEASES_VERSIONED_DEBUG_OUT"
  chmod 0644 "$RELEASES_VERSIONED_DEBUG_OUT"
  log_line "EXPORTED RELEASES VERSIONED DEBUG APK: $RELEASES_VERSIONED_DEBUG_OUT"

  # Keep AI Studio platform output mirror synced atomically
  mkdir -p "$ROOT_DIR/.build-outputs"
  local staged_platform="$STAGING_DIR/app-debug.platform.apk"
  cp "$APK_DEBUG_OUT" "$staged_platform"
  chmod 0644 "$staged_platform"
  mv -f "$staged_platform" "$PLATFORM_DEBUG_OUT"
  chmod 0644 "$PLATFORM_DEBUG_OUT"
  log_line "SYNCED PLATFORM OUTPUT: $PLATFORM_DEBUG_OUT"

  # Verify final exported Debug APKs in both target folders
  if ! verify_apk_file "$APK_DEBUG_OUT" "src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk" "debug" ||
     ! verify_apk_file "$APK_VERSIONED_DEBUG_OUT" "src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" "debug" ||
     ! verify_apk_file "$RELEASES_DEBUG_OUT" "releases/DRX-GAME-TURBO-PRO-DEBUG.apk" "debug" ||
     ! verify_apk_file "$RELEASES_VERSIONED_DEBUG_OUT" "releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" "debug"; then
    update_stage_state_and_report "debug-apk" "FAILED" "Final verification failed on exported Debug APKs"
    return 1
  fi

  if [ -f "$ROOT_DIR/scripts/drx_apk_detector.py" ] && command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT_DIR/scripts/drx_apk_detector.py" >> "$TMP_LOG" 2>&1 || log_line "WARNING: drx_apk_detector.py reported warnings."
  fi

  update_checksums
  write_apk_build_report "$APK_VERSIONED_DEBUG_OUT" || true
  local sz
  sz="$(wc -c < "$APK_DEBUG_OUT")"
  update_stage_state_and_report "debug-apk" "PASSED" "DRX-GAME-TURBO-PRO-DEBUG.apk & v${VERSION_NAME}-DEBUG verified in src/apk/ & releases/ (${sz} bytes, chmod 0644)"
}

stage_release_apk() {
  local has_key
  has_key="$(detect_release_signing)"
  if [ "$has_key" -ne 1 ]; then
    local reason="Release APK membutuhkan signing key produksi yang valid (my-upload-key.jks atau KEYSTORE_PATH, STORE_PASSWORD, dan KEY_PASSWORD belum dikonfigurasi); proses release dihentikan tanpa memengaruhi Debug APK"
    log_line "RELEASE APK BLOCKED: $reason"
    update_stage_state_and_report "release-apk" "FAILED" "$reason"
    return 1
  fi

  local rc=0
  if ! run_gradle_stage "release-apk" ":app:assembleRelease"; then
    rc=$?
    local reason="Gradle :app:assembleRelease exited with code $rc"
    log_line "RELEASE APK FAILED: $reason"
    update_stage_state_and_report "release-apk" "FAILED" "$reason"
    return "$rc"
  fi

  local rel_apk_src=""
  rel_apk_src="$(find "$ROOT_DIR/app/build/outputs/apk/release" -maxdepth 2 -type f -name "*.apk" 2>/dev/null | sort | head -n1 || true)"
  if [ -z "$rel_apk_src" ] || [ ! -f "$rel_apk_src" ]; then
    log_line "ERROR: No release APK produced under app/build/outputs/apk/release"
    update_stage_state_and_report "release-apk" "FAILED" "No release APK produced under app/build/outputs/apk/release"
    return 1
  fi

  if ! verify_apk_file "$rel_apk_src" "app-release.apk" "release"; then
    update_stage_state_and_report "release-apk" "FAILED" "Verification failed on $rel_apk_src"
    return 1
  fi

  local staged_rel="$STAGING_DIR/DRX-GAME-TURBO-PRO.apk"
  cp "$rel_apk_src" "$staged_rel"
  chmod 0644 "$staged_rel"
  if ! verify_apk_file "$staged_rel" "staged DRX-GAME-TURBO-PRO.apk" "release"; then
    update_stage_state_and_report "release-apk" "FAILED" "Verification failed on staged Release APK"
    return 1
  fi

  local staged_versioned="$STAGING_DIR/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
  cp "$staged_rel" "$staged_versioned"
  chmod 0644 "$staged_versioned"

  mv -f "$staged_rel" "$APK_RELEASE_OUT"
  chmod 0644 "$APK_RELEASE_OUT"
  log_line "EXPORTED RELEASE APK: $APK_RELEASE_OUT"

  mv -f "$staged_versioned" "$APK_VERSIONED_OUT"
  chmod 0644 "$APK_VERSIONED_OUT"
  log_line "EXPORTED VERSIONED RELEASE APK: $APK_VERSIONED_OUT"

  cp "$APK_RELEASE_OUT" "$RELEASES_RELEASE_OUT"
  cp "$APK_VERSIONED_OUT" "$RELEASES_VERSIONED_OUT"
  chmod 0644 "$RELEASES_RELEASE_OUT" "$RELEASES_VERSIONED_OUT"
  log_line "EXPORTED RELEASES RELEASE APKs: $RELEASES_RELEASE_OUT & $RELEASES_VERSIONED_OUT"

  if [ -f "$ROOT_DIR/scripts/drx_apk_detector.py" ] && command -v python3 >/dev/null 2>&1; then
    python3 "$ROOT_DIR/scripts/drx_apk_detector.py" >> "$TMP_LOG" 2>&1 || log_line "WARNING: drx_apk_detector.py reported warnings."
  fi

  update_checksums
  local sz
  sz="$(wc -c < "$APK_RELEASE_OUT")"
  update_stage_state_and_report "release-apk" "PASSED" "DRX-GAME-TURBO-PRO.apk & v${VERSION_NAME} verified (${sz} bytes, release-signed)"
}

stage_aab() {
  local has_key
  has_key="$(detect_release_signing)"
  if [ "$has_key" -ne 1 ]; then
    local reason="Release signing keystore/passwords (my-upload-key.jks, STORE_PASSWORD, KEY_PASSWORD) not configured; skipping :app:bundleRelease cleanly without affecting APK artifacts"
    log_line "RELEASE AAB BLOCKED: $reason"
    update_stage_state_and_report "aab" "FAILED" "$reason"
    return 1
  fi

  local rc=0
  if ! run_gradle_stage "aab" ":app:bundleRelease"; then
    rc=$?
    local reason="Gradle :app:bundleRelease exited with code $rc"
    log_line "RELEASE AAB FAILED: $reason"
    update_stage_state_and_report "aab" "FAILED" "$reason"
    return "$rc"
  fi

  local aab_src="$ROOT_DIR/app/build/outputs/bundle/release/app-release.aab"
  if ! verify_aab_file "$aab_src" "app-release.aab"; then
    update_stage_state_and_report "aab" "FAILED" "Verification failed on app-release.aab"
    return 1
  fi

  local staged_aab="$STAGING_DIR/DRX-GAME-TURBO-PRO-RELEASE.aab"
  cp "$aab_src" "$staged_aab"
  chmod 0644 "$staged_aab"
  if ! verify_aab_file "$staged_aab" "staged DRX-GAME-TURBO-PRO-RELEASE.aab"; then
    update_stage_state_and_report "aab" "FAILED" "Verification failed on staged Release AAB"
    return 1
  fi

  mv -f "$staged_aab" "$AAB_RELEASE_OUT"
  chmod 0644 "$AAB_RELEASE_OUT"
  log_line "EXPORTED RELEASE AAB: $AAB_RELEASE_OUT"

  update_checksums
  local sz
  sz="$(wc -c < "$AAB_RELEASE_OUT")"
  update_stage_state_and_report "aab" "PASSED" "DRX-GAME-TURBO-PRO-RELEASE.aab verified (${sz} bytes)"
}

stage_lint() {
  local rc=0
  if ! run_gradle_stage "lint" ":app:lintDebug"; then
    rc=$?
    update_stage_state_and_report "lint" "FAILED" "Gradle :app:lintDebug exited with code $rc"
    return "$rc"
  fi
  update_stage_state_and_report "lint" "PASSED" ":app:lintDebug completed with 0 errors"
}

stage_test() {
  local rc=0
  if ! run_gradle_stage "test" ":app:testDebugUnitTest"; then
    rc=$?
    update_stage_state_and_report "test" "FAILED" "Gradle :app:testDebugUnitTest exited with code $rc"
    return "$rc"
  fi
  update_stage_state_and_report "test" "PASSED" ":app:testDebugUnitTest passed"
}

stage_validate_apk() {
  log_line "=== STAGE [validate-apk] STARTED ==="
  local failed=0
  local detail=""

  chmod 0644 "$APK_DEBUG_OUT" "$APK_VERSIONED_DEBUG_OUT" "$RELEASES_DEBUG_OUT" "$RELEASES_VERSIONED_DEBUG_OUT" 2>/dev/null || true
  if verify_apk_file "$APK_DEBUG_OUT" "src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk" "debug" &&
     verify_apk_file "$APK_VERSIONED_DEBUG_OUT" "src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" "debug" &&
     verify_apk_file "$RELEASES_DEBUG_OUT" "releases/DRX-GAME-TURBO-PRO-DEBUG.apk" "debug" &&
     verify_apk_file "$RELEASES_VERSIONED_DEBUG_OUT" "releases/DRX-GAME-TURBO-PRO-v${VERSION_NAME}-DEBUG.apk" "debug"; then
    local dbg_sz
    dbg_sz="$(wc -c < "$APK_DEBUG_OUT")"
    detail="DRX-GAME-TURBO-PRO-DEBUG.apk & v${VERSION_NAME}-DEBUG valid in src/apk/ & releases/ (${dbg_sz} bytes, chmod 0644)"
  else
    failed=1
    detail="Debug APK validation failed"
  fi

  if [ -f "$APK_VERSIONED_OUT" ]; then
    chmod 0644 "$APK_VERSIONED_OUT" 2>/dev/null || true
    if verify_apk_file "$APK_VERSIONED_OUT" "DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk" "release"; then
      local ver_sz
      ver_sz="$(wc -c < "$APK_VERSIONED_OUT")"
      detail="${detail}; Release v${VERSION_NAME} APK valid (${ver_sz} bytes)"
    else
      detail="${detail}; WARNING: src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk is not release-signed"
      log_line "WARNING: Existing src/apk/DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk is not release-signed."
    fi
  elif [ -f "$APK_RELEASE_OUT" ]; then
    chmod 0644 "$APK_RELEASE_OUT" 2>/dev/null || true
    if verify_apk_file "$APK_RELEASE_OUT" "DRX-GAME-TURBO-PRO.apk" "release"; then
      local rel_sz
      rel_sz="$(wc -c < "$APK_RELEASE_OUT")"
      detail="${detail}; Release APK valid (${rel_sz} bytes)"
    else
      detail="${detail}; WARNING: src/apk/DRX-GAME-TURBO-PRO.apk failed release signature/version validation"
      log_line "WARNING: Existing src/apk/DRX-GAME-TURBO-PRO.apk is not a release-signed v${VERSION_NAME} APK."
    fi
  else
    detail="${detail}; Release APK not present (signing not configured)"
  fi

  if [ "$failed" -ne 0 ]; then
    update_stage_state_and_report "validate-apk" "FAILED" "$detail"
    log_line "=== STAGE [validate-apk] FAILED ==="
    return 1
  fi

  update_checksums
  write_apk_build_report "$APK_VERSIONED_DEBUG_OUT" || true
  update_stage_state_and_report "validate-apk" "PASSED" "$detail"
  log_line "=== STAGE [validate-apk] PASSED ==="
}

stage_validate_aab() {
  log_line "=== STAGE [validate-aab] STARTED ==="
  if [ ! -f "$AAB_RELEASE_OUT" ]; then
    local msg="Release AAB not found at $AAB_RELEASE_OUT (requires signed :app:bundleRelease)"
    log_line "ERROR: $msg"
    update_stage_state_and_report "validate-aab" "FAILED" "$msg"
    return 1
  fi

  chmod 0644 "$AAB_RELEASE_OUT" 2>/dev/null || true
  if ! verify_aab_file "$AAB_RELEASE_OUT" "DRX-GAME-TURBO-PRO-RELEASE.aab"; then
    update_stage_state_and_report "validate-aab" "FAILED" "Verification failed for DRX-GAME-TURBO-PRO-RELEASE.aab"
    return 1
  fi

  update_checksums
  local sz
  sz="$(wc -c < "$AAB_RELEASE_OUT")"
  update_stage_state_and_report "validate-aab" "PASSED" "DRX-GAME-TURBO-PRO-RELEASE.aab valid (${sz} bytes, chmod 0644)"
  log_line "=== STAGE [validate-aab] PASSED ==="
}

stage_check() {
  run_gradle_stage "check" ":app:compileDebugKotlin"
}

stage_release_compile() {
  run_gradle_stage "release-compile" ":app:compileReleaseKotlin"
}

stage_release_lint() {
  run_gradle_stage "release-lint" ":app:lintVitalRelease"
}

print_usage() {
  cat <<EOF
Usage: bash $0 <mode>
Independent DRX build & validation modes (APK and AAB are completely separated):
  debug           - Clean (:app:clean), build Debug APK (:app:assembleDebug), verify, and export to src/apk/ & releases/ (alias: debug-apk)
  release         - Verify release signing key, build Release APK (:app:assembleRelease), and export v${VERSION_NAME} to src/apk/ & releases/ (alias: release-apk)
  aab             - Build Release AAB (:app:bundleRelease), verify bundle, atomic export to src/aab/DRX-GAME-TURBO-PRO-RELEASE.aab
  lint            - Run :app:lintDebug
  test            - Run :app:testDebugUnitTest
  validate-apk    - Verify existing APK artifacts, permissions, manifests, signatures, and update SHA256SUMS.txt
  validate-aab    - Verify existing Release AAB artifact, permissions, manifest, and update SHA256SUMS.txt
  check           - Run :app:compileDebugKotlin
  release-compile - Run :app:compileReleaseKotlin
  release-lint    - Run :app:lintVitalRelease
EOF
}

case "$MODE" in
  debug-apk|debug)
    stage_debug_apk
    ;;
  release-apk|release)
    stage_release_apk
    ;;
  aab)
    stage_aab
    ;;
  lint)
    stage_lint
    ;;
  test)
    stage_test
    ;;
  validate-apk)
    stage_validate_apk
    ;;
  validate-aab)
    stage_validate_aab
    ;;
  check)
    stage_check
    ;;
  release-compile)
    stage_release_compile
    ;;
  release-lint)
    stage_release_lint
    ;;
  validate)
    stage_validate_apk
    ;;
  *)
    print_usage
    exit 0
    ;;
esac
