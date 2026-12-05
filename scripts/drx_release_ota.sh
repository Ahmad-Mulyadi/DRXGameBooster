#!/usr/bin/env bash
set -euo pipefail

# DRX GAME TURBO PRO — Developer OTA Release Packaging & GitHub Releases Helper
# Target Repository: https://github.com/Ahmad-Mulyadi/DRXGameBooster

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APK_PATH=""
RELEASE_TITLE=""
CHANGELOG=""
MANDATORY="false"
MIN_SUPPORTED_VC=""
PUBLISH_GH="false"
OUT_DIR="$ROOT_DIR/src/ota-release"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --apk) APK_PATH="$2"; shift 2 ;;
    --title) RELEASE_TITLE="$2"; shift 2 ;;
    --changelog) CHANGELOG="$2"; shift 2 ;;
    --mandatory) MANDATORY="true"; shift ;;
    --min-supported) MIN_SUPPORTED_VC="$2"; shift 2 ;;
    --publish) PUBLISH_GH="true"; shift ;;
    --out-dir) OUT_DIR="$2"; shift 2 ;;
    -h|--help)
      cat <<EOF
Usage: bash $0 [options]
Options:
  --apk <path>             Use an existing signed Release APK (default: builds :app:assembleRelease)
  --title <text>           Release title (default: "DRX GAME TURBO PRO v<versionName>")
  --changelog <text>       Changelog summary text
  --mandatory              Mark update as mandatory=true
  --min-supported <int>    Minimum supported versionCode (default: 1)
  --out-dir <path>         Output directory for APK + update-manifest.json (default: src/ota-release)
  --publish                Create/upload GitHub Release via 'gh release create'
EOF
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 1
      ;;
  esac
done

find_sdk_tool() {
  local tool="$1"
  if command -v "$tool" >/dev/null 2>&1; then
    command -v "$tool"
    return 0
  fi
  local sdk_root="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/opt/android/sdk}}"
  find "$sdk_root/build-tools" -maxdepth 2 -type f -name "$tool" 2>/dev/null | sort -V | tail -n1 || true
}

if [ -z "$APK_PATH" ]; then
  echo "[DRX OTA] Building Release APK (:app:assembleRelease)..."
  gradle :app:assembleRelease --console=plain
  APK_PATH="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
fi

if [ ! -f "$APK_PATH" ]; then
  echo "[DRX OTA ERROR] APK file not found: $APK_PATH" >&2
  exit 1
fi

AAPT2_BIN="$(find_sdk_tool aapt2)"
APKSIGNER_BIN="$(find_sdk_tool apksigner)"

if [ -z "$AAPT2_BIN" ] || [ ! -x "$AAPT2_BIN" ]; then
  echo "[DRX OTA ERROR] aapt2 binary not found." >&2
  exit 1
fi

BADGING="$("$AAPT2_BIN" dump badging "$APK_PATH")"
PKG_LINE="$(printf '%s\n' "$BADGING" | grep -m1 "^package:" || true)"
PKG_NAME="$(printf '%s' "$PKG_LINE" | sed -nE "s/.*name='([^']+)'.*/\1/p")"
VERSION_CODE="$(printf '%s' "$PKG_LINE" | sed -nE "s/.*versionCode='([0-9]+)'.*/\1/p")"
VERSION_NAME="$(printf '%s' "$PKG_LINE" | sed -nE "s/.*versionName='([^']+)'.*/\1/p")"
MIN_ANDROID_API="$(printf '%s\n' "$BADGING" | sed -nE "s/.*sdkVersion:'([0-9]+)'.*/\1/p" | head -n1)"
MIN_ANDROID_API="${MIN_ANDROID_API:-24}"

if [ "$PKG_NAME" != "com.derrex.gameturbo" ]; then
  echo "[DRX OTA ERROR] Package name mismatch: $PKG_NAME (expected com.derrex.gameturbo)" >&2
  exit 1
fi
if [ -z "$VERSION_CODE" ] || [ "$VERSION_CODE" -le 0 ]; then
  echo "[DRX OTA ERROR] Invalid versionCode in APK: $VERSION_CODE" >&2
  exit 1
fi

CERT_SHA256=""
if [ -n "$APKSIGNER_BIN" ] && [ -x "$APKSIGNER_BIN" ]; then
  SIG_OUT="$("$APKSIGNER_BIN" verify --print-certs "$APK_PATH")"
  CERT_SHA256="$(printf '%s\n' "$SIG_OUT" | sed -nE 's/.*SHA-256 digest:\s*([0-9a-fA-F:]+).*/\1/p' | head -n1 | tr -d ':' | tr '[:upper:]' '[:lower:]')"
fi

SHA256_HEX="$(sha256sum "$APK_PATH" | awk '{print $1}')"
FILE_SIZE="$(wc -c < "$APK_PATH")"
TAG_NAME="v${VERSION_NAME}"
RELEASE_APK_NAME="DRX-GAME-TURBO-PRO-v${VERSION_NAME}.apk"
APK_URL="https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/${TAG_NAME}/${RELEASE_APK_NAME}"
RELEASE_DATE="$(date -u '+%Y-%m-%d')"
RELEASE_TITLE="${RELEASE_TITLE:-DRX GAME TURBO PRO v${VERSION_NAME}}"
CHANGELOG="${CHANGELOG:-Peningkatan performa gaming, stabilitas Floating HUD, dan pembaruan resmi DRX GAME TURBO PRO v${VERSION_NAME}.}"
MIN_SUPPORTED_VC="${MIN_SUPPORTED_VC:-1}"

mkdir -p "$OUT_DIR"
OUT_APK="$OUT_DIR/$RELEASE_APK_NAME"
OUT_MANIFEST="$OUT_DIR/update-manifest.json"
cp "$APK_PATH" "$OUT_APK"
chmod 0644 "$OUT_APK"

python3 - "$OUT_MANIFEST" "$PKG_NAME" "$VERSION_NAME" "$VERSION_CODE" "$MANDATORY" "$MIN_SUPPORTED_VC" "$APK_URL" "$RELEASE_APK_NAME" "$SHA256_HEX" "$CERT_SHA256" "$FILE_SIZE" "$RELEASE_DATE" "$RELEASE_TITLE" "$CHANGELOG" "$MIN_ANDROID_API" <<'PY'
import json, os, sys

(
    out_path,
    pkg_name,
    version_name,
    version_code,
    mandatory_raw,
    min_supported,
    apk_url,
    apk_file_name,
    sha256_hex,
    cert_sha256,
    file_size,
    release_date,
    title,
    changelog,
    min_android_api,
) = sys.argv[1:16]

mandatory = mandatory_raw.lower() == "true"
vc_int = int(version_code)
min_sup_int = int(min_supported)
size_int = int(file_size)
min_api_int = int(min_android_api)

doc = {
    "packageName": pkg_name,
    "appId": pkg_name,
    "applicationId": pkg_name,
    "versionName": version_name,
    "versionCode": vc_int,
    "releaseType": "release",
    "apkType": "release",
    "mandatory": mandatory,
    "forceUpdate": mandatory,
    "minSupportedVersionCode": min_sup_int,
    "minSupportedAppVersionCode": min_sup_int,
    "apkUrl": apk_url,
    "downloadUrl": apk_url,
    "apkFileName": apk_file_name,
    "localFileName": apk_file_name,
    "sha256": sha256_hex,
    "signingCertSha256": cert_sha256,
    "fileSize": size_int,
    "fileSizeBytes": size_int,
    "releaseDate": release_date,
    "title": title,
    "changelog": changelog,
    "releaseNotes": changelog,
    "minAndroidApi": min_api_int,
    "minSdkVersion": min_api_int,
}

with open(out_path, "w", encoding="utf-8") as fh:
    json.dump(doc, fh, indent=2, ensure_ascii=False)
    fh.write("\n")
os.chmod(out_path, 0o644)
PY

echo "[DRX OTA] Generated OTA Release Artifacts:"
echo "  APK:      $OUT_APK ($FILE_SIZE bytes)"
echo "  SHA-256:  $SHA256_HEX"
echo "  Manifest: $OUT_MANIFEST"
echo "  APK URL:  $APK_URL"

if [ "$PUBLISH_GH" = "true" ]; then
  if ! command -v gh >/dev/null 2>&1; then
    echo "[DRX OTA ERROR] GitHub CLI ('gh') is not installed. Upload $OUT_APK and $OUT_MANIFEST manually to GitHub Releases tag $TAG_NAME." >&2
    exit 1
  fi
  echo "[DRX OTA] Publishing release $TAG_NAME to Ahmad-Mulyadi/DRXGameBooster..."
  gh release create "$TAG_NAME" "$OUT_APK" "$OUT_MANIFEST" \
    --repo "Ahmad-Mulyadi/DRXGameBooster" \
    --title "$RELEASE_TITLE" \
    --notes "$CHANGELOG" \
    || gh release upload "$TAG_NAME" "$OUT_APK" "$OUT_MANIFEST" --repo "Ahmad-Mulyadi/DRXGameBooster" --clobber
fi
