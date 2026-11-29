#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

MODE="${1:-help}"

SRC_DIR="$ROOT_DIR/src"
APK_DIR="$SRC_DIR/apk"
AAB_DIR="$SRC_DIR/aab"
LOGS_DIR="$SRC_DIR/logs"
LOG_FILE="$LOGS_DIR/build-log.txt"
STAGING_DIR="$ROOT_DIR/.drx_build_staging"

VERSION_NAME="$(sed -nE 's/.*versionName *= *"([^"]+)".*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
VERSION_NAME="${VERSION_NAME:-1.30.0}"
VERSION_CODE="$(sed -nE 's/.*versionCode *= *([0-9]+).*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
VERSION_CODE="${VERSION_CODE:-9}"
EXPECTED_APP_ID="$(sed -nE 's/.*applicationId *= *"([^"]+)".*/\1/p' "$ROOT_DIR/app/build.gradle.kts" | head -n1)"
EXPECTED_APP_ID="${EXPECTED_APP_ID:-com.derrex.gameturbo}"

APK_VERSIONED_NAME="DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
APK_VERSIONED_OUT="$APK_DIR/$APK_VERSIONED_NAME"
APK_OUT="$APK_DIR/DRX-GAME-TURBO-PRO.apk"
APK_DEBUG_OUT="$APK_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
AAB_OUT="$AAB_DIR/DRX-GAME-TURBO-PRO.aab"
README_OUT="$SRC_DIR/README-BUILD.txt"

mkdir -p "$APK_DIR" "$AAB_DIR" "$LOGS_DIR"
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
    LOG_FLUSHED=1
  fi
}

cleanup_on_exit() {
  flush_log || true
  rm -rf "$STAGING_DIR"
}
trap cleanup_on_exit EXIT

find_aapt2() {
  if command -v aapt2 >/dev/null 2>&1; then
    command -v aapt2
    return 0
  fi
  local sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
  local candidate=""
  candidate="$(find "$sdk_root/build-tools" -maxdepth 2 -type f -name aapt2 2>/dev/null | sort -V | tail -n1 || true)"
  if [ -n "$candidate" ] && [ -x "$candidate" ]; then
    echo "$candidate"
    return 0
  fi
  return 1
}

run_gradle_stage() {
  local label="$1"
  shift
  local tasks=("$@")
  local rc=0
  log_line "=== STAGE [$label] STARTED: gradle ${tasks[*]} --no-daemon --stacktrace --console=plain ==="
  set +e
  gradle "${tasks[@]}" --no-daemon --stacktrace --console=plain 2>&1 | tee -a "$TMP_LOG"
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

verify_zip_artifact() {
  local file="$1"
  local label="$2"
  local expect_apk_badging="${3:-0}"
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
  if [ "$expect_apk_badging" -eq 1 ]; then
    local aapt2_bin
    aapt2_bin="$(find_aapt2 || true)"
    if [ -n "$aapt2_bin" ]; then
      local badging
      badging="$("$aapt2_bin" dump badging "$file" 2>/dev/null || true)"
      local pkg_line
      pkg_line="$(printf '%s\n' "$badging" | grep -m1 "^package:" || true)"
      if [ -z "$pkg_line" ]; then
        log_line "ERROR: Unable to read package manifest via aapt2 for $label"
        return 1
      fi
      if [[ "$pkg_line" != *"name='${EXPECTED_APP_ID}'"* ]]; then
        log_line "ERROR: Application ID mismatch in $label ($pkg_line != $EXPECTED_APP_ID)"
        return 1
      fi
      log_line "MANIFEST: $pkg_line"
    fi
  fi
  log_line "VERIFIED: $label ($size bytes, SHA-256 $(sha256sum "$file" | awk '{print substr($1,1,16)}'))"
  return 0
}

detect_release_signing() {
  KEYSTORE_TARGET="${KEYSTORE_PATH:-$ROOT_DIR/my-upload-key.jks}"
  if [ -f "$KEYSTORE_TARGET" ] && [ -n "${STORE_PASSWORD:-}" ] && [ -n "${KEY_PASSWORD:-}" ]; then
    echo 1
  else
    echo 0
  fi
}

stage_check() {
  run_gradle_stage "check" ":app:compileDebugKotlin"
}

stage_debug() {
  run_gradle_stage "debug" ":app:assembleDebug"
  local debug_apk_src="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
  verify_zip_artifact "$debug_apk_src" "app-debug.apk" 1
  local staged_debug="$STAGING_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
  cp "$debug_apk_src" "$staged_debug"
  verify_zip_artifact "$staged_debug" "DRX-GAME-TURBO-PRO-DEBUG.apk" 1
  mv -f "$staged_debug" "$APK_DEBUG_OUT"
  log_line "EXPORTED: $APK_DEBUG_OUT"
}

stage_lint() {
  run_gradle_stage "lint" ":app:lintDebug"
}

stage_test() {
  run_gradle_stage "test" ":app:testDebugUnitTest"
}

stage_release_compile() {
  run_gradle_stage "release-compile" ":app:compileReleaseKotlin"
}

stage_release_lint() {
  run_gradle_stage "release-lint" ":app:lintVitalRelease"
}

stage_release() {
  local has_key
  has_key="$(detect_release_signing)"
  if [ "$has_key" -eq 1 ]; then
    log_line "Release keystore detected at $KEYSTORE_TARGET — building signed Release APK."
    run_gradle_stage "release-apk" ":app:assembleRelease"
    local rel_apk="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
    verify_zip_artifact "$rel_apk" "app-release.apk" 1
  else
    log_line "Release upload keystore + passwords not configured — skipping signed Release APK (preserving existing APKs)."
    return 0
  fi
}

stage_aab() {
  local has_key
  has_key="$(detect_release_signing)"
  local aab_src=""
  if [ "$has_key" -eq 1 ]; then
    log_line "Release keystore detected at $KEYSTORE_TARGET — building signed Release AAB."
    run_gradle_stage "aab" ":app:bundleRelease"
    aab_src="$ROOT_DIR/app/build/outputs/bundle/release/app-release.aab"
  else
    log_line "No release upload keystore + passwords found — building R8 intermediary release AAB."
    run_gradle_stage "aab-intermediary" ":app:packageReleaseBundle"
    aab_src="$ROOT_DIR/app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab"
  fi
  verify_zip_artifact "$aab_src" "DRX-GAME-TURBO-PRO.aab" 0
  local staged_aab="$STAGING_DIR/DRX-GAME-TURBO-PRO.aab"
  cp "$aab_src" "$staged_aab"
  verify_zip_artifact "$staged_aab" "staged DRX-GAME-TURBO-PRO.aab" 0
  mv -f "$staged_aab" "$AAB_OUT"
  log_line "EXPORTED: $AAB_OUT"
}

stage_package() {
  local has_key
  has_key="$(detect_release_signing)"
  local debug_apk_src="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
  if [ ! -f "$debug_apk_src" ]; then
    log_line "ERROR: Debug APK not found at $debug_apk_src. Run 'bash scripts/drx_auto_build.sh debug' first."
    return 1
  fi

  local primary_apk_src primary_aab_src signing_apk_note signing_aab_note
  if [ "$has_key" -eq 1 ] && [ -f "$ROOT_DIR/app/build/outputs/apk/release/app-release.apk" ]; then
    primary_apk_src="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
    primary_aab_src="$ROOT_DIR/app/build/outputs/bundle/release/app-release.aab"
    signing_apk_note="Release-signed with developer upload keystore"
    signing_aab_note="Release-signed Play Console AAB with R8 minification & resource shrinking"
  else
    primary_apk_src="$debug_apk_src"
    if [ -f "$AAB_OUT" ]; then
      primary_aab_src="$AAB_OUT"
    else
      primary_aab_src="$ROOT_DIR/app/build/intermediates/intermediary_bundle/release/packageReleaseBundle/intermediary-bundle.aab"
    fi
    signing_apk_note="Debug-signed APK (valid for direct installation/testing; upload keystore not present)"
    signing_aab_note="Unsigned R8-minified & resource-shrunk release intermediary AAB (sign with my-upload-key.jks before Play Console upload)"
  fi

  if [ ! -f "$primary_aab_src" ]; then
    log_line "ERROR: Release AAB not found at $primary_aab_src. Run 'bash scripts/drx_auto_build.sh aab' first."
    return 1
  fi

  local staged_versioned="$STAGING_DIR/$APK_VERSIONED_NAME"
  local staged_apk="$STAGING_DIR/DRX-GAME-TURBO-PRO.apk"
  local staged_debug="$STAGING_DIR/DRX-GAME-TURBO-PRO-DEBUG.apk"
  local staged_aab="$STAGING_DIR/DRX-GAME-TURBO-PRO.aab"

  cp "$primary_apk_src" "$staged_versioned"
  cp "$primary_apk_src" "$staged_apk"
  cp "$debug_apk_src" "$staged_debug"
  cp "$primary_aab_src" "$staged_aab"

  verify_zip_artifact "$staged_versioned" "$APK_VERSIONED_NAME" 1
  verify_zip_artifact "$staged_apk" "DRX-GAME-TURBO-PRO.apk" 1
  verify_zip_artifact "$staged_debug" "DRX-GAME-TURBO-PRO-DEBUG.apk" 1
  verify_zip_artifact "$staged_aab" "DRX-GAME-TURBO-PRO.aab" 0

  # Atomic replacement only after archive verification passes
  mv -f "$staged_versioned" "$APK_VERSIONED_OUT"
  mv -f "$staged_apk" "$APK_OUT"
  mv -f "$staged_debug" "$APK_DEBUG_OUT"
  mv -f "$staged_aab" "$AAB_OUT"

  rm -f "$APK_DIR/DRX-APP-RELEASE.apk" "$AAB_DIR/DRX-APP-RELEASE.aab" "$AAB_DIR/DRX-APP-DEBUG.aab"
  find "$APK_DIR" -maxdepth 1 -type f -name 'DRX-GAME-TURBO-PRO-v*.apk' ! -name "$APK_VERSIONED_NAME" -delete || true

  local detector_script="$ROOT_DIR/scripts/drx_apk_detector.py"
  if [ -f "$detector_script" ] && command -v python3 >/dev/null 2>&1; then
    log_line "Running Automatic APK Change Detector: $detector_script"
    python3 "$detector_script" >> "$TMP_LOG" 2>&1 || log_line "WARNING: APK detector reported warnings."
  fi

  (
    cd "$SRC_DIR"
    SUM_TARGETS=("apk/$APK_VERSIONED_NAME" "apk/DRX-GAME-TURBO-PRO.apk" "apk/DRX-GAME-TURBO-PRO-DEBUG.apk" "aab/DRX-GAME-TURBO-PRO.aab")
    [ -f "$SRC_DIR/update-manifest.json" ] && SUM_TARGETS+=("update-manifest.json")
    sha256sum "${SUM_TARGETS[@]}" > "$SRC_DIR/SHA256SUMS.txt"
  )

  local apk_v_size apk_size apk_d_size aab_size apk_v_sha apk_sha apk_d_sha aab_sha build_stamp
  apk_v_size="$(wc -c < "$APK_VERSIONED_OUT")"
  apk_size="$(wc -c < "$APK_OUT")"
  apk_d_size="$(wc -c < "$APK_DEBUG_OUT")"
  aab_size="$(wc -c < "$AAB_OUT")"
  apk_v_sha="$(sha256sum "$APK_VERSIONED_OUT" | awk '{print $1}')"
  apk_sha="$(sha256sum "$APK_OUT" | awk '{print $1}')"
  apk_d_sha="$(sha256sum "$APK_DEBUG_OUT" | awk '{print $1}')"
  aab_sha="$(sha256sum "$AAB_OUT" | awk '{print $1}')"
  build_stamp="$(date -u '+%Y-%m-%d %H:%M:%S UTC')"

  cat > "$README_OUT" <<EOF
===============================================================================
DRX GAME TURBO PRO — STANDARDIZED BUILD & RELEASE REPORT
===============================================================================
Generated: $build_stamp
Version  : $VERSION_NAME (versionCode=$VERSION_CODE)

1. STANDARDIZED ARTIFACT OUTPUTS (v$VERSION_NAME)
-------------------------------------------------------------------------------
- src/apk/$APK_VERSIONED_NAME
    Size   : $apk_v_size bytes
    SHA256 : $apk_v_sha
    Status : VERIFIED ZIP + AndroidManifest.xml
    Signing: $signing_apk_note

- src/apk/DRX-GAME-TURBO-PRO.apk
    Size   : $apk_size bytes
    SHA256 : $apk_sha
    Status : VERIFIED ZIP + AndroidManifest.xml
    Signing: $signing_apk_note

- src/apk/DRX-GAME-TURBO-PRO-DEBUG.apk
    Size   : $apk_d_size bytes
    SHA256 : $apk_d_sha
    Status : VERIFIED ZIP + AndroidManifest.xml
    Signing: Debug-signed with debug.keystore

- src/aab/DRX-GAME-TURBO-PRO.aab
    Size   : $aab_size bytes
    SHA256 : $aab_sha
    Status : VERIFIED ZIP + AndroidManifest.xml
    Signing: $signing_aab_note

- src/SHA256SUMS.txt
    Verify : cd src && sha256sum -c SHA256SUMS.txt
===============================================================================
EOF
  log_line "=== STAGE [package] COMPLETED ==="
}

stage_validate() {
  log_line "=== STAGE [validate] STARTED ==="
  verify_zip_artifact "$APK_VERSIONED_OUT" "$APK_VERSIONED_NAME" 1
  verify_zip_artifact "$APK_OUT" "DRX-GAME-TURBO-PRO.apk" 1
  verify_zip_artifact "$APK_DEBUG_OUT" "DRX-GAME-TURBO-PRO-DEBUG.apk" 1
  verify_zip_artifact "$AAB_OUT" "DRX-GAME-TURBO-PRO.aab" 0
  if [ -f "$SRC_DIR/SHA256SUMS.txt" ]; then
    (cd "$SRC_DIR" && sha256sum -c SHA256SUMS.txt >> "$TMP_LOG" 2>&1)
  else
    log_line "ERROR: Missing $SRC_DIR/SHA256SUMS.txt"
    return 1
  fi
  log_line "=== STAGE [validate] PASSED ==="
}

print_usage() {
  cat <<EOF
Usage: bash $0 <mode>
Single-task DRX build stages (each mode runs at most ONE Gradle invocation):
  check           - Run :app:compileDebugKotlin
  debug           - Run :app:assembleDebug, verify Debug APK + manifest, export DRX-GAME-TURBO-PRO-DEBUG.apk
  lint            - Run :app:lintDebug
  test            - Run :app:testDebugUnitTest
  release-compile - Run :app:compileReleaseKotlin
  release-lint    - Run :app:lintVitalRelease
  release         - Run :app:assembleRelease when upload keystore is configured
  aab             - Run :app:bundleRelease (signed) or :app:packageReleaseBundle (R8 intermediary AAB)
  package         - Atomically copy verified artifacts into src/apk & src/aab, run detector, write SHA256SUMS
  validate        - Verify packaged artifacts, manifests, and SHA256SUMS.txt
EOF
}

case "$MODE" in
  check)
    stage_check
    ;;
  debug)
    stage_debug
    ;;
  lint)
    stage_lint
    ;;
  test)
    stage_test
    ;;
  release-compile)
    stage_release_compile
    ;;
  release-lint)
    stage_release_lint
    ;;
  release)
    stage_release
    ;;
  aab)
    stage_aab
    ;;
  package)
    stage_package
    ;;
  validate)
    stage_validate
    ;;
  *)
    print_usage
    exit 0
    ;;
esac
