#!/usr/bin/env bash
set -euo pipefail

# DRX GAME TURBO PRO — Automated OTA APK Selector, Validator & GitHub Releases Packager
# Official Repository: https://github.com/Ahmad-Mulyadi/DRXGameBooster

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APK_PATH=""
FROM_SRC_APK="false"
ALLOW_DEBUG_FALLBACK="false"
CUSTOM_TAG=""
RELEASE_TITLE=""
CHANGELOG=""
MANDATORY="false"
MIN_SUPPORTED_VC="1"
PUBLISH_GH="false"
SYNC_SRC_MANIFEST="false"
OUT_DIR="$ROOT_DIR/src/ota-release"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --apk) APK_PATH="$2"; shift 2 ;;
    --from-src-apk) FROM_SRC_APK="true"; shift ;;
    --allow-debug-fallback) ALLOW_DEBUG_FALLBACK="true"; shift ;;
    --tag) CUSTOM_TAG="$2"; shift 2 ;;
    --title) RELEASE_TITLE="$2"; shift 2 ;;
    --changelog) CHANGELOG="$2"; shift 2 ;;
    --mandatory) MANDATORY="true"; shift ;;
    --min-supported) MIN_SUPPORTED_VC="$2"; shift 2 ;;
    --out-dir) OUT_DIR="$2"; shift 2 ;;
    --publish) PUBLISH_GH="true"; shift ;;
    --sync-src-manifest) SYNC_SRC_MANIFEST="true"; shift ;;
    -h|--help)
      cat <<EOF
Usage: bash $0 [options]
Options:
  --apk <path>               Explicit APK path
  --from-src-apk             Scan src/apk/ preferring release APK over debug fallback
  --allow-debug-fallback     Allow debug APK if no release APK exists in src/apk/
  --tag <vX.Y.Z>             Override GitHub Release tag (default: v<versionName>)
  --title <text>             Release title (default: "DRX GAME TURBO PRO v<versionName>")
  --changelog <text>         Semicolon/newline separated changelog lines
  --mandatory                Mark update as mandatory=true
  --min-supported <int>      Minimum supported versionCode (default: 1)
  --out-dir <path>           Output staging dir (default: src/ota-release)
  --sync-src-manifest        Also sync src/update-manifest.json with release asset URL
  --publish                  Create/upload GitHub Release via 'gh release create'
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

AAPT2_BIN="$(find_sdk_tool aapt2)"
APKSIGNER_BIN="$(find_sdk_tool apksigner)"

if [ -z "$AAPT2_BIN" ] || [ ! -x "$AAPT2_BIN" ]; then
  echo "[DRX OTA ERROR] aapt2 binary not found." >&2
  exit 1
fi

RELEASE_TYPE="stable"

if [ -z "$APK_PATH" ] && [ "$FROM_SRC_APK" = "true" ]; then
  # Scan src/apk/ choosing highest versionCode and strictly preferring non-debug APK over debug
  SELECTED_LINE="$(python3 - "$ROOT_DIR/src/apk" "$AAPT2_BIN" "$ALLOW_DEBUG_FALLBACK" <<'PY'
import glob, os, re, subprocess, sys

apk_dir, aapt2, allow_debug = sys.argv[1], sys.argv[2], sys.argv[3].lower() == "true"
candidates = sorted(glob.glob(os.path.join(apk_dir, "*.apk")))
best_release = None
best_debug = None

for path in candidates:
    fname = os.path.basename(path)
    if fname.startswith(".") or fname.endswith(".tmp.apk"):
        continue
    res = subprocess.run([aapt2, "dump", "badging", path], capture_output=True, text=True, check=False)
    m = re.search(r"package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']*)'", res.stdout or "")
    if not m:
        continue
    pkg, vc, vn = m.group(1), int(m.group(2)), m.group(3)
    if pkg != "com.derrex.gameturbo" or vc <= 0:
        continue
    is_debug = "debug" in fname.lower()
    entry = (vc, os.path.getsize(path), path, is_debug)
    if is_debug:
        if best_debug is None or entry > best_debug:
            best_debug = entry
    else:
        if best_release is None or entry > best_release:
            best_release = entry

if allow_debug:
    pool = []
    if best_release is not None:
        pool.append((best_release[0], 1, best_release[1], best_release[2], best_release[3]))
    if best_debug is not None:
        pool.append((best_debug[0], 0, best_debug[1], best_debug[2], best_debug[3]))
    if not pool:
        sys.exit(2)
    best = max(pool)
    chosen = (best[0], best[2], best[3], best[4])
else:
    if best_release is None:
        sys.exit(2)
    chosen = best_release
print(f"{chosen[2]}|{'debug' if chosen[3] else 'stable'}")
PY
)" || true
  if [ -n "$SELECTED_LINE" ]; then
    APK_PATH="${SELECTED_LINE%%|*}"
    RELEASE_TYPE="${SELECTED_LINE##*|}"
  fi
fi

if [ -z "$APK_PATH" ]; then
  echo "[DRX OTA] Building Release APK (:app:assembleRelease)..."
  gradle :app:assembleRelease --console=plain
  APK_PATH="$ROOT_DIR/app/build/outputs/apk/release/app-release.apk"
  RELEASE_TYPE="stable"
fi

if [ ! -f "$APK_PATH" ]; then
  echo "[DRX OTA ERROR] APK file not found: $APK_PATH" >&2
  exit 1
fi

BADGING="$("$AAPT2_BIN" dump badging "$APK_PATH")"
read -r PKG_NAME VERSION_CODE VERSION_NAME MIN_ANDROID_API < <(
  python3 - "$BADGING" <<'PY'
import re, sys
out = sys.argv[1]
m_pkg = re.search(r"package:\s+name='([^']+)'\s+versionCode='(\d+)'\s+versionName='([^']*)'", out)
pkg = m_pkg.group(1) if m_pkg else ""
vc = m_pkg.group(2) if m_pkg else "0"
vn = m_pkg.group(3) if m_pkg else ""
m_sdk = re.search(r"sdkVersion:'(\d+)'|minSdkVersion:'(\d+)'", out)
sdk = (m_sdk.group(1) or m_sdk.group(2)) if m_sdk else "24"
print(f"{pkg} {vc} {vn} {sdk}")
PY
)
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
TAG_NAME="${CUSTOM_TAG:-v${VERSION_NAME}}"
if [ "$RELEASE_TYPE" = "debug" ]; then
  RELEASE_APK_NAME="DRXGameTurbo-v${VERSION_NAME}-debug.apk"
  RELEASE_TITLE="${RELEASE_TITLE:-DRX GAME TURBO PRO v${VERSION_NAME} (Debug Fallback)}"
else
  RELEASE_APK_NAME="DRXGameTurbo-v${VERSION_NAME}.apk"
  RELEASE_TITLE="${RELEASE_TITLE:-DRX GAME TURBO PRO v${VERSION_NAME}}"
fi
APK_URL="https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/download/${TAG_NAME}/${RELEASE_APK_NAME}"
RELEASE_DATE="$(date -u '+%Y-%m-%d')"
CHANGELOG="${CHANGELOG:-Perbaikan sistem Update Center otomatis melalui GitHub Releases;Peningkatan stabilitas Floating HUD dan Game Manager;Pembaruan DRX GAME TURBO PRO v${VERSION_NAME}}"

mkdir -p "$OUT_DIR"
OUT_APK="$OUT_DIR/$RELEASE_APK_NAME"
OUT_MANIFEST="$OUT_DIR/update-manifest.json"
cp "$APK_PATH" "$OUT_APK"
chmod 0644 "$OUT_APK"

python3 - "$OUT_MANIFEST" "$PKG_NAME" "$VERSION_NAME" "$VERSION_CODE" "$RELEASE_TYPE" "$MANDATORY" "$MIN_SUPPORTED_VC" "$APK_URL" "$RELEASE_APK_NAME" "$SHA256_HEX" "$CERT_SHA256" "$FILE_SIZE" "$RELEASE_DATE" "$RELEASE_TITLE" "$CHANGELOG" "$MIN_ANDROID_API" <<'PY'
import json, os, sys

(
    out_path,
    pkg_name,
    version_name,
    version_code,
    release_type,
    mandatory_raw,
    min_supported,
    apk_url,
    apk_asset,
    sha256_hex,
    cert_sha256,
    file_size,
    release_date,
    title,
    changelog_raw,
    min_android_api,
) = sys.argv[1:17]

mandatory = mandatory_raw.lower() == "true"
vc_int = int(version_code)
min_sup_int = int(min_supported)
size_int = int(file_size)
min_api_int = int(min_android_api)
changelog_list = [x.strip() for x in changelog_raw.replace("\n", ";").split(";") if x.strip()]

doc = {
    "appName": "DRX GAME TURBO PRO",
    "packageName": pkg_name,
    "appId": pkg_name,
    "applicationId": pkg_name,
    "versionName": version_name,
    "versionCode": vc_int,
    "releaseType": release_type,
    "apkType": release_type,
    "mandatory": mandatory,
    "forceUpdate": mandatory,
    "minSupportedVersionCode": min_sup_int,
    "minSupportedAppVersionCode": min_sup_int,
    "apkAsset": apk_asset,
    "apkFileName": apk_asset,
    "localFileName": apk_asset,
    "apkUrl": apk_url,
    "downloadUrl": apk_url,
    "sha256": sha256_hex,
    "signingCertSha256": cert_sha256,
    "fileSize": size_int,
    "fileSizeBytes": size_int,
    "releaseDate": release_date,
    "title": title,
    "changelog": changelog_list,
    "releaseNotes": "\n".join(changelog_list),
    "minAndroidApi": min_api_int,
    "minSdkVersion": min_api_int,
}

with open(out_path, "w", encoding="utf-8") as fh:
    json.dump(doc, fh, indent=2, ensure_ascii=False)
    fh.write("\n")
os.chmod(out_path, 0o644)
PY

if [ "$SYNC_SRC_MANIFEST" = "true" ]; then
  cp "$OUT_MANIFEST" "$ROOT_DIR/src/update-manifest.json"
  chmod 0644 "$ROOT_DIR/src/update-manifest.json"
fi

echo "[DRX OTA] Generated OTA Release Artifacts:"
echo "  Type:     $RELEASE_TYPE"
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
  if gh release view "$TAG_NAME" --repo "Ahmad-Mulyadi/DRXGameBooster" >/dev/null 2>&1; then
    gh release upload "$TAG_NAME" "$OUT_APK" "$OUT_MANIFEST" --repo "Ahmad-Mulyadi/DRXGameBooster" --clobber
  else
    gh release create "$TAG_NAME" "$OUT_APK" "$OUT_MANIFEST" \
      --repo "Ahmad-Mulyadi/DRXGameBooster" \
      --title "$RELEASE_TITLE" \
      --notes "${CHANGELOG//;/$'\n- '}"
  fi
fi
