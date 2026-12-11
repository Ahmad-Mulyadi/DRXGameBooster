package com.example.system

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import com.example.BuildConfig
import com.example.data.model.ApkVerificationResult
import com.example.data.model.UpdateManifest
import com.example.data.model.UpdateOfferPolicyState
import java.io.File
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class FetchedOtaManifest(
  val rawJson: String,
  val resolvedEndpoint: String,
  val manifests: List<UpdateManifest>,
  val releaseTag: String = "",
  val releaseName: String = "",
  val isDebugFallback: Boolean = false,
)

data class GitHubReleaseResolution(
  val manifestAssetUrl: String? = null,
  val fallbackManifest: UpdateManifest? = null,
  val noStableRelease: Boolean = false,
  val hasAnyRelease: Boolean = false,
  val isPrereleaseOrDraft: Boolean = false,
  val missingApkAsset: Boolean = false,
  val tagName: String = "",
  val releaseTitle: String = "",
)

enum class ManifestEvaluationStatus {
  UP_TO_DATE,
  UPDATE_AVAILABLE,
  SOURCE_NOT_CONFIGURED,
  OFFLINE,
  REJECTED_SAME_OR_LOWER_VERSION,
  REJECTED_APP_ID_MISMATCH,
  REJECTED_SIGNATURE_MISMATCH,
  REJECTED_DEVELOPER_WARNING,
  REJECTED_MIN_SDK,
}

data class ManifestEvaluationResult(
  val status: ManifestEvaluationStatus,
  val isInstallableUpdate: Boolean,
  val reason: String,
)

object UpdatePolicyEngine {

  fun selectBestManifest(manifests: List<UpdateManifest>): UpdateManifest? {
    if (manifests.isEmpty()) return null
    val stablePool = manifests.filter { !it.isDraft && !it.isPrerelease }
    val pool = if (stablePool.isNotEmpty()) stablePool else return null
    return pool.maxWithOrNull { a, b ->
      val cmpCode = a.versionCode.compareTo(b.versionCode)
      if (cmpCode != 0) {
        cmpCode
      } else {
        val aScore = apkTypePriority(a.apkType)
        val bScore = apkTypePriority(b.apkType)
        aScore.compareTo(bScore)
      }
    }
  }

  private fun apkTypePriority(apkType: String): Int =
    when {
      apkType.equals("release", ignoreCase = true) || apkType.equals("major", ignoreCase = true) -> 3
      apkType.equals("stable", ignoreCase = true) -> 2
      apkType.equals("debug", ignoreCase = true) -> 1
      else -> 0
    }

  fun parseReleaseNotesLines(raw: String): List<String> {
    if (raw.isBlank()) return emptyList()
    return raw
      .split('\n', '\r', ';', '•')
      .map { segment ->
        segment
          .trim()
          .removePrefix("•")
          .removePrefix("-")
          .removePrefix("*")
          .trim()
      }
      .filter { it.isNotBlank() }
  }

  fun compareSemVer(a: String, b: String): Int {
    val partsA = a.removePrefix("v").removePrefix("V").split('.', '-', '_').mapNotNull { it.toIntOrNull() }
    val partsB = b.removePrefix("v").removePrefix("V").split('.', '-', '_').mapNotNull { it.toIntOrNull() }
    val maxLen = maxOf(partsA.size, partsB.size)
    if (maxLen == 0) return 0
    for (i in 0 until maxLen) {
      val va = partsA.getOrElse(i) { 0 }
      val vb = partsB.getOrElse(i) { 0 }
      if (va != vb) return va.compareTo(vb)
    }
    return 0
  }

  fun evaluateSkipPolicy(
    currentVersionCode: Int,
    targetVersionCode: Int,
    lastOfferedVersionCode: Int,
    skipCount: Int,
    forceUpdate: Boolean = false,
    minSupportedAppVersionCode: Int = 1,
  ): UpdateOfferPolicyState {
    if (targetVersionCode <= currentVersionCode || targetVersionCode <= 0) {
      return UpdateOfferPolicyState.NONE
    }
    if (forceUpdate || currentVersionCode < minSupportedAppVersionCode) {
      return UpdateOfferPolicyState.MANDATORY_REQUIRED
    }
    if (lastOfferedVersionCode != targetVersionCode) {
      return UpdateOfferPolicyState.OPTIONAL_OFFER_1
    }
    return when {
      skipCount <= 0 -> UpdateOfferPolicyState.OPTIONAL_OFFER_1
      skipCount == 1 -> UpdateOfferPolicyState.OPTIONAL_OFFER_2
      else -> UpdateOfferPolicyState.MANDATORY_REQUIRED
    }
  }

  fun evaluateManifestAgainstInstalled(
    manifest: UpdateManifest?,
    installedPackageName: String,
    installedVersionCode: Int,
    installedSigningCertSha256s: Set<String> = emptySet(),
    deviceApiLevel: Int = Build.VERSION.SDK_INT,
    hasLocalStagedFile: Boolean = false,
    hasRemoteSourceConfigured: Boolean = false,
    isOnline: Boolean = true,
  ): ManifestEvaluationResult {
    if (manifest == null) {
      return when {
        !isOnline && hasRemoteSourceConfigured ->
          ManifestEvaluationResult(
            status = ManifestEvaluationStatus.OFFLINE,
            isInstallableUpdate = false,
            reason = "Offline and no cached update manifest is available.",
          )
        !hasRemoteSourceConfigured ->
          ManifestEvaluationResult(
            status = ManifestEvaluationStatus.SOURCE_NOT_CONFIGURED,
            isInstallableUpdate = false,
            reason = "Update Source Not Configured.",
          )
        else ->
          ManifestEvaluationResult(
            status = ManifestEvaluationStatus.UP_TO_DATE,
            isInstallableUpdate = false,
            reason = "No stable update release entries found.",
          )
      }
    }

    if (manifest.isDraft || manifest.isPrerelease) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.UP_TO_DATE,
        isInstallableUpdate = false,
        reason = "Ignoring prerelease or draft GitHub release for stable channel.",
      )
    }

    if (manifest.appId.isNotBlank() && manifest.appId != installedPackageName) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_APP_ID_MISMATCH,
        isInstallableUpdate = false,
        reason = "Package name mismatch (${manifest.appId} vs $installedPackageName). Pembaruan dibatalkan.",
      )
    }

    if (manifest.developerWarning.isNotBlank() && manifest.versionCode <= installedVersionCode) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_SAME_OR_LOWER_VERSION,
        isInstallableUpdate = false,
        reason = manifest.developerWarning,
      )
    }

    if (manifest.developerWarning.isNotBlank()) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_DEVELOPER_WARNING,
        isInstallableUpdate = false,
        reason = manifest.developerWarning,
      )
    }

    if (manifest.versionCode < installedVersionCode) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_SAME_OR_LOWER_VERSION,
        isInstallableUpdate = false,
        reason =
          "Developer Warning: Target APK versionCode (${manifest.versionCode}) is lower than installed ($installedVersionCode). Downgrade blocked.",
      )
    }

    if (manifest.versionCode == installedVersionCode) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.UP_TO_DATE,
        isInstallableUpdate = false,
        reason = "Aplikasi sudah versi terbaru (v${BuildConfig.VERSION_NAME} • #$installedVersionCode).",
      )
    }

    // manifest.versionCode > installedVersionCode
    if (deviceApiLevel < manifest.minSdkVersion) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_MIN_SDK,
        isInstallableUpdate = false,
        reason = "Update requires Android API ${manifest.minSdkVersion}+ (device API $deviceApiLevel).",
      )
    }

    if (
      manifest.signingCertSha256.isNotBlank() &&
        installedSigningCertSha256s.isNotEmpty() &&
        installedSigningCertSha256s.none { it.equals(manifest.signingCertSha256.trim(), ignoreCase = true) }
    ) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.REJECTED_SIGNATURE_MISMATCH,
        isInstallableUpdate = false,
        reason =
          "Signing certificate mismatch: update APK is signed by a different key and cannot be installed cleanly.",
      )
    }

    val hasArtifactLocation = manifest.downloadUrl.isNotBlank() || hasLocalStagedFile
    if (!hasArtifactLocation) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.SOURCE_NOT_CONFIGURED,
        isInstallableUpdate = false,
        reason = "Update Source Not Configured (no HTTPS download URL or local APK staged).",
      )
    }

    if (!isOnline && !hasLocalStagedFile) {
      return ManifestEvaluationResult(
        status = ManifestEvaluationStatus.OFFLINE,
        isInstallableUpdate = false,
        reason = "Offline: Update v${manifest.versionName} (#${manifest.versionCode}) cached. Connect to download.",
      )
    }

    return ManifestEvaluationResult(
      status = ManifestEvaluationStatus.UPDATE_AVAILABLE,
      isInstallableUpdate = true,
      reason = "Update v${manifest.versionName} (#${manifest.versionCode}) tersedia (${manifest.apkType}).",
    )
  }

  fun parseManifestJson(rawJson: String): List<UpdateManifest> {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return emptyList()
    val items = mutableListOf<UpdateManifest>()
    if (trimmed.startsWith("[")) {
      val arr = JSONArray(trimmed)
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        // Do not accidentally treat GitHub Releases list payload as manifest array
        if (obj.has("tag_name") && obj.has("assets") && !obj.has("versionCode") && !obj.has("version_code")) continue
        parseSingleObjectOrNull(obj)?.let { items += it }
      }
    } else {
      val root = JSONObject(trimmed)
      if (root.has("tag_name") && root.has("assets") && !root.has("versionCode") && !root.has("version_code")) {
        return emptyList()
      }
      val arr = root.optJSONArray("artifacts") ?: root.optJSONArray("manifests")
      if (arr != null && arr.length() > 0) {
        for (i in 0 until arr.length()) {
          arr.optJSONObject(i)?.let { obj ->
            parseSingleObjectOrNull(obj)?.let { items += it }
          }
        }
      }
      if (root.has("versionCode") || root.has("version_code") || root.has("versionName") || root.has("version")) {
        parseSingleObjectOrNull(root)?.let { items += it }
      }
    }
    return items.distinctBy { "${it.versionCode}_${it.apkType}_${it.localFileName}" }
  }

  fun resolveDownloadUrlsAgainstManifest(
    manifests: List<UpdateManifest>,
    manifestUrl: String,
  ): List<UpdateManifest> {
    val trimmedManifest = manifestUrl.trim()
    if (trimmedManifest.isBlank()) return manifests
    val baseUri = runCatching { URI(trimmedManifest) }.getOrNull() ?: return manifests
    return manifests.map { m ->
      val currentDl = m.downloadUrl.trim()
      val resolved =
        when {
          currentDl.startsWith("https://", ignoreCase = true) -> currentDl
          currentDl.startsWith("http://", ignoreCase = true) -> {
            val host = runCatching { URI(currentDl).host.orEmpty() }.getOrDefault("")
            if (DrxOtaConfig.isLoopbackTestHost(host)) currentDl else ""
          }
          currentDl.isNotBlank() -> runCatching { baseUri.resolve(currentDl).toString() }.getOrDefault(currentDl)
          m.localFileName.isNotBlank() -> runCatching { baseUri.resolve(m.localFileName).toString() }.getOrDefault("")
          else -> ""
        }
      if (resolved == m.downloadUrl) m else m.copy(downloadUrl = resolved)
    }
  }

  fun parseGitHubReleaseApiJson(
    rawJson: String,
    fallbackAppId: String = BuildConfig.APPLICATION_ID,
  ): GitHubReleaseResolution? {
    val trimmed = rawJson.trim()
    if (trimmed.isEmpty()) return null

    if (trimmed.startsWith("[")) {
      val arr = runCatching { JSONArray(trimmed) }.getOrNull() ?: return null
      if (arr.length() == 0) {
        return GitHubReleaseResolution(noStableRelease = true, hasAnyRelease = false)
      }
      for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        if (!obj.optBoolean("draft", false) && !obj.optBoolean("prerelease", false)) {
          return parseSingleGitHubReleaseObject(obj, fallbackAppId)
        }
      }
      return GitHubReleaseResolution(
        noStableRelease = true,
        hasAnyRelease = true,
        isPrereleaseOrDraft = true,
      )
    }

    val root = runCatching { JSONObject(trimmed) }.getOrNull() ?: return null
    if (!root.has("tag_name") && !root.has("assets")) return null
    if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
      return GitHubReleaseResolution(
        noStableRelease = true,
        hasAnyRelease = true,
        isPrereleaseOrDraft = true,
        tagName = root.optString("tag_name", "").trim(),
        releaseTitle = root.optString("name", "").trim(),
      )
    }
    return parseSingleGitHubReleaseObject(root, fallbackAppId)
  }

  private fun parseSingleGitHubReleaseObject(
    root: JSONObject,
    fallbackAppId: String,
  ): GitHubReleaseResolution {
    val rawTag = root.optString("tag_name", "").trim()
    val releaseTitle = root.optString("name", "").trim()
    val body = root.optString("body", "").trim()
    val publishedDate = root.optString("published_at", "").take(10).ifBlank { BuildConfig.BUILD_DATE }
    val assets = root.optJSONArray("assets") ?: JSONArray()

    var jsonAssetUrl: String? = null
    var releaseApkAsset: JSONObject? = null
    var debugApkAsset: JSONObject? = null
    val allApkAssets = mutableListOf<JSONObject>()

    for (i in 0 until assets.length()) {
      val asset = assets.optJSONObject(i) ?: continue
      val name = asset.optString("name", "").trim()
      val dlUrl = asset.optString("browser_download_url", "").trim()
      if (!DrxOtaConfig.isTrustedOtaUrl(dlUrl)) {
        continue
      }
      if (name.equals("update-manifest.json", ignoreCase = true) ||
        (name.endsWith(".json", ignoreCase = true) && name.contains("manifest", ignoreCase = true))
      ) {
        if (jsonAssetUrl == null) jsonAssetUrl = dlUrl
        continue
      }
      if (name.endsWith(".apk", ignoreCase = true)) {
        allApkAssets += asset
        if (name.contains("debug", ignoreCase = true)) {
          if (debugApkAsset == null) debugApkAsset = asset
        } else {
          if (releaseApkAsset == null) releaseApkAsset = asset
        }
      }
    }

    val chosenApk = releaseApkAsset ?: debugApkAsset
    if (jsonAssetUrl.isNullOrBlank() && chosenApk == null) {
      return GitHubReleaseResolution(
        hasAnyRelease = true,
        missingApkAsset = true,
        tagName = rawTag,
        releaseTitle = releaseTitle,
      )
    }

    val fallbackManifest =
      chosenApk?.let { apkObj ->
        val versionName = rawTag.removePrefix("v").removePrefix("V").trim().ifBlank {
          releaseTitle.removePrefix("v").removePrefix("V").trim()
        }
        val apkName = apkObj.optString("name", "").trim()
        val apkUrl = apkObj.optString("browser_download_url", "").trim()
        val fileSize = apkObj.optLong("size", 0L).coerceAtLeast(0L)
        val digestRaw = apkObj.optString("digest", "").trim()
        val assetSha =
          if (digestRaw.startsWith("sha256:", ignoreCase = true)) digestRaw.substringAfter(":").trim()
          else ""

        val bodyVersionCode =
          Regex("""(?:versionCode|"versionCode"|version_code|Build\s*#?)\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: 0
        val resolvedVersionCode =
          when {
            bodyVersionCode > 0 -> bodyVersionCode
            versionName.equals(BuildConfig.VERSION_NAME, ignoreCase = true) -> BuildConfig.VERSION_CODE
            compareSemVer(versionName, BuildConfig.VERSION_NAME) > 0 -> BuildConfig.VERSION_CODE + 1
            compareSemVer(versionName, BuildConfig.VERSION_NAME) < 0 -> (BuildConfig.VERSION_CODE - 1).coerceAtLeast(1)
            else -> BuildConfig.VERSION_CODE
          }

        val bodySha256 =
          Regex("""(?:sha256|"sha256")\s*[:=]\s*([a-fA-F0-9]{64})""", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1).orEmpty()
        val bodyCertSha256 =
          Regex("""(?:signingCertSha256|signingCertificateFingerprint)\s*[:=]\s*([a-fA-F0-9]{64})""", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1).orEmpty()
        val bodyMandatory =
          Regex("""(?:mandatory|forceUpdate)\s*[:=]\s*(true|yes|1)""", RegexOption.IGNORE_CASE)
            .containsMatchIn(body)
        val bodyMinSupported =
          Regex("""(?:minSupportedVersionCode|minSupportedAppVersionCode)\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
        val bodyMinApi =
          Regex("""(?:minAndroidApi|minSdkVersion)\s*[:=]\s*(\d+)""", RegexOption.IGNORE_CASE)
            .find(body)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24

        val apkType = if (apkName.contains("debug", ignoreCase = true)) "debug" else "stable"
        UpdateManifest(
          versionName = versionName.ifBlank { BuildConfig.VERSION_NAME },
          versionCode = resolvedVersionCode,
          releaseDate = publishedDate,
          releaseNotes = body.ifBlank { releaseTitle.ifBlank { "DRXGameBooster $rawTag" } },
          apkType = apkType,
          downloadUrl = apkUrl,
          localFileName = apkName,
          fileSizeBytes = fileSize,
          sha256 = bodySha256.ifBlank { assetSha },
          isMandatorySuggested = bodyMandatory,
          minSdkVersion = bodyMinApi,
          appId = fallbackAppId,
          signingCertSha256 = bodyCertSha256,
          releaseChannel = if (apkType == "debug") "debug-fallback" else "stable",
          forceUpdate = bodyMandatory,
          minSupportedAppVersionCode = bodyMinSupported,
          title = releaseTitle,
          appName = "DRXGameBooster",
          isPrerelease = false,
          isDraft = false,
        )
      }

    return GitHubReleaseResolution(
      manifestAssetUrl = jsonAssetUrl,
      fallbackManifest = fallbackManifest,
      hasAnyRelease = true,
      missingApkAsset = jsonAssetUrl != null && chosenApk == null,
      tagName = rawTag,
      releaseTitle = releaseTitle,
    )
  }

  fun toNormalizedManifestJson(manifests: List<UpdateManifest>): String {
    val arr = JSONArray()
    manifests.forEach { m ->
      arr.put(
        JSONObject().apply {
          put("appName", m.appName.ifBlank { "DRXGameBooster" })
          put("packageName", m.appId)
          put("applicationId", m.appId)
          put("appId", m.appId)
          put("versionName", m.versionName)
          put("versionCode", m.versionCode)
          put("releaseType", m.apkType)
          put("apkType", m.apkType)
          put("mandatory", m.mandatory)
          put("forceUpdate", m.forceUpdate)
          put("isMandatorySuggested", m.isMandatorySuggested)
          put("minSupportedVersionCode", m.minSupportedAppVersionCode)
          put("minSupportedAppVersionCode", m.minSupportedAppVersionCode)
          put("apkUrl", m.downloadUrl)
          put("downloadUrl", m.downloadUrl)
          put("apkAsset", m.localFileName)
          put("apkFileName", m.localFileName)
          put("localFileName", m.localFileName)
          put("sha256", m.sha256)
          put("signingCertSha256", m.signingCertSha256)
          put("fileSize", m.fileSizeBytes)
          put("fileSizeBytes", m.fileSizeBytes)
          put("releaseDate", m.releaseDate)
          put("title", m.title)
          put("changelog", m.releaseNotes)
          put("releaseNotes", m.releaseNotes)
          put("minAndroidApi", m.minSdkVersion)
          put("minSdkVersion", m.minSdkVersion)
        }
      )
    }
    return JSONObject().apply {
      put("artifacts", arr)
      manifests.firstOrNull()?.let { first ->
        put("appName", first.appName.ifBlank { "DRXGameBooster" })
        put("packageName", first.appId)
        put("versionName", first.versionName)
        put("versionCode", first.versionCode)
        put("releaseType", first.apkType)
        put("apkAsset", first.localFileName)
        put("apkUrl", first.downloadUrl)
        put("sha256", first.sha256)
        put("fileSize", first.fileSizeBytes)
        put("releaseDate", first.releaseDate)
        put("title", first.title)
        put("changelog", first.releaseNotes)
        put("mandatory", first.mandatory)
        put("minSupportedVersionCode", first.minSupportedAppVersionCode)
        put("minAndroidApi", first.minSdkVersion)
      }
    }.toString()
  }

  private fun parseSingleObjectOrNull(obj: JSONObject): UpdateManifest? {
    val parsedVersionCode =
      obj.optInt("versionCode", 0).let { if (it > 0) it else obj.optInt("version_code", 0) }
    if (parsedVersionCode <= 0) return null

    val parsedVersionName =
      obj.optString("versionName", "")
        .trim()
        .ifBlank { obj.optString("version", "").trim() }
        .ifBlank { BuildConfig.VERSION_NAME }

    val fileName =
      obj.optString("apkAsset", "")
        .ifBlank { obj.optString("apkFileName", "") }
        .ifBlank { obj.optString("localFileName", "") }
    val sizeVal =
      when {
        obj.has("fileSize") && obj.optLong("fileSize", 0L) > 0L -> obj.optLong("fileSize", 0L)
        obj.has("fileSizeBytes") && obj.optLong("fileSizeBytes", 0L) > 0L -> obj.optLong("fileSizeBytes", 0L)
        else -> obj.optLong("apkSize", 0L).coerceAtLeast(0L)
      }
    val hasExplicitMinApi =
      (obj.has("minAndroidApi") && obj.optInt("minAndroidApi", 0) > 0) ||
        (obj.has("minSdkVersion") && obj.optInt("minSdkVersion", 0) > 0)
    val rawMinSupported = obj.optInt("minimumSupportedVersion", 0)
    val minSdk =
      when {
        obj.has("minAndroidApi") && obj.optInt("minAndroidApi", 0) > 0 -> obj.optInt("minAndroidApi", 24)
        obj.has("minSdkVersion") && obj.optInt("minSdkVersion", 0) > 0 -> obj.optInt("minSdkVersion", 24)
        obj.has("minimumSupportedVersion") && rawMinSupported >= 21 -> rawMinSupported
        else -> 24
      }
    val minSupportedAppVersion =
      when {
        obj.has("minSupportedVersionCode") -> obj.optInt("minSupportedVersionCode", 1).coerceAtLeast(1)
        obj.has("minSupportedAppVersionCode") -> obj.optInt("minSupportedAppVersionCode", 1).coerceAtLeast(1)
        obj.has("minimumSupportedVersion") && (hasExplicitMinApi || rawMinSupported in 1..20) ->
          rawMinSupported.coerceAtLeast(1)
        else -> 1
      }
    val releaseType =
      obj.optString("releaseType", "").ifBlank { obj.optString("apkType", "stable") }
    val appId =
      obj.optString("packageName", "")
        .ifBlank { obj.optString("applicationId", "") }
        .ifBlank { obj.optString("appId", BuildConfig.APPLICATION_ID) }
    val signingCert =
      obj.optString("signingCertificateFingerprint", "").ifBlank { obj.optString("signingCertSha256", "") }
    val dlUrl =
      obj.optString("apkUrl", "").ifBlank { obj.optString("downloadUrl", "") }.trim()
    val notesList = parseStringOrArray(obj, "releaseNotes")
    val changelogList = parseStringOrArray(obj, "changelog")
    val releaseNotesJoined =
      when {
        notesList.isNotEmpty() -> notesList.joinToString("\n")
        changelogList.isNotEmpty() -> changelogList.joinToString("\n")
        else -> obj.optString("releaseNotes", "").ifBlank { obj.optString("changelog", "") }
      }
    val bugFixes = parseStringOrArray(obj, "bugFixes")
    val improvements = parseStringOrArray(obj, "improvements")
    val releaseChannel =
      obj.optString("releaseChannel", "").ifBlank { obj.optString("channel", "stable") }
    val forceUpdate = obj.optBoolean("forceUpdate", false) || obj.optBoolean("mandatory", false)
    val mandatory =
      forceUpdate ||
        if (obj.has("isMandatorySuggested")) obj.optBoolean("isMandatorySuggested", false)
        else obj.optBoolean("mandatory", false)
    val title =
      obj.optString("title", "")
        .trim()
        .ifBlank { obj.optString("releaseName", "").trim() }
    val appName =
      obj.optString("appName", "")
        .trim()
        .ifBlank { title.ifBlank { "DRXGameBooster" } }
    val isPrerelease = obj.optBoolean("isPrerelease", false) || obj.optBoolean("prerelease", false)
    val isDraft = obj.optBoolean("isDraft", false) || obj.optBoolean("draft", false)

    return UpdateManifest(
      versionName = parsedVersionName,
      versionCode = parsedVersionCode,
      releaseDate = obj.optString("releaseDate", BuildConfig.BUILD_DATE),
      releaseNotes = releaseNotesJoined,
      apkType = releaseType,
      downloadUrl = dlUrl,
      localFileName = fileName,
      fileSizeBytes = sizeVal,
      sha256 = obj.optString("sha256", "").trim(),
      isMandatorySuggested = mandatory,
      minSdkVersion = minSdk,
      appId = appId,
      signingCertSha256 = signingCert,
      developerWarning = obj.optString("developerWarning", ""),
      bugFixes = bugFixes,
      improvements = improvements,
      releaseChannel = releaseChannel,
      forceUpdate = forceUpdate,
      minSupportedAppVersionCode = minSupportedAppVersion,
      title = title,
      appName = appName,
      isPrerelease = isPrerelease,
      isDraft = isDraft,
    )
  }

  private fun parseStringOrArray(obj: JSONObject, key: String): List<String> {
    val arr = obj.optJSONArray(key)
    if (arr != null) {
      return buildList {
        for (i in 0 until arr.length()) {
          val item = arr.optString(i, "").trim()
          if (item.isNotEmpty()) add(item)
        }
      }
    }
    val str = obj.optString(key, "").trim()
    if (str.isEmpty()) return emptyList()
    return str.split('\n').map { it.trim().removePrefix("•").removePrefix("-").trim() }.filter { it.isNotEmpty() }
  }
}

class DrxUpdateManager(private val context: Context) {

  private fun extraTrustedHosts(): Set<String> {
    val override = BuildConfig.DEFAULT_UPDATE_MANIFEST_URL.trim()
    val host = runCatching { URI(override).host.orEmpty().lowercase(Locale.US) }.getOrNull().orEmpty()
    return if (host.isNotBlank()) setOf(host) else emptySet()
  }

  fun updatesDir(): File {
    val dir = File(context.filesDir, "updates")
    if (!dir.exists()) dir.mkdirs()
    return dir
  }

  fun getInstalledVersionCode(): Int {
    val pkgVc =
      runCatching {
        val pm = context.packageManager
        val info =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
          } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
          }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toInt()
        else {
          @Suppress("DEPRECATION")
          info.versionCode
        }
      }.getOrDefault(0)
    return if (pkgVc > 0) pkgVc else BuildConfig.VERSION_CODE
  }

  fun getInstalledVersionName(): String {
    val pkgVn =
      runCatching {
        val pm = context.packageManager
        val info =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0L))
          } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
          }
        info.versionName.orEmpty().trim()
      }.getOrDefault("")
    return pkgVn.ifBlank { BuildConfig.VERSION_NAME }
  }

  suspend fun cleanupObsoleteLocalUpdates(currentVersionCode: Int = getInstalledVersionCode()) =
    withContext(Dispatchers.IO) {
      val dirs = listOf(updatesDir(), File(context.cacheDir, "exports"))
      val pm = context.packageManager
      dirs.filter { it.exists() && it.isDirectory }.forEach { dir ->
        dir.listFiles()?.forEach { file ->
          if (!file.isFile) return@forEach
          val nameLower = file.name.lowercase(Locale.US)
          if (nameLower.endsWith(".download")) {
            runCatching { file.delete() }
            return@forEach
          }
          if (!nameLower.endsWith(".apk")) return@forEach
          val archiveInfo =
            runCatching {
              if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0L))
              } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(file.absolutePath, 0)
              }
            }.getOrNull()
          if (archiveInfo == null) {
            runCatching { file.delete() }
            return@forEach
          }
          val apkVc =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
            else {
              @Suppress("DEPRECATION")
              archiveInfo.versionCode.toLong()
            }
          if (apkVc <= currentVersionCode.toLong()) {
            runCatching { file.delete() }
          }
        }
      }
    }

  fun isNetworkAvailable(): Boolean {
    return runCatching {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }.getOrDefault(false)
  }

  fun loadBundledManifestRaw(): String {
    return try {
      context.assets.open("update-manifest.json").bufferedReader().use { it.readText() }
    } catch (_: Throwable) {
      ""
    }
  }

  fun loadBundledManifests(): List<UpdateManifest> {
    val raw = loadBundledManifestRaw()
    return if (raw.isBlank()) emptyList() else runCatching { UpdatePolicyEngine.parseManifestJson(raw) }.getOrDefault(emptyList())
  }

  private suspend fun resolveReleaseFromGitHubPayload(
    body: String,
    sourceEndpoint: String,
    allowManifestUrlRelativeResolve: Boolean,
  ): Result<FetchedOtaManifest>? {
    val ghRelease = UpdatePolicyEngine.parseGitHubReleaseApiJson(body, context.packageName) ?: return null
    if (ghRelease.noStableRelease) {
      val msg =
        if (ghRelease.isPrereleaseOrDraft) {
          "Hanya ditemukan prerelease/draft di GitHub. Belum ada release stabil."
        } else {
          "Belum ada release stabil yang dipublikasikan di GitHub Releases."
        }
      return Result.failure(
        OtaFetchException(
          kind = if (ghRelease.isPrereleaseOrDraft) OtaFetchErrorKind.NO_STABLE_RELEASE else OtaFetchErrorKind.NO_RELEASE_YET,
          httpStatusCode = 200,
          endpoint = sourceEndpoint,
          technicalDetail = "Endpoint $sourceEndpoint returned no non-draft/non-prerelease release.",
          message = msg,
        )
      )
    }

    if (ghRelease.missingApkAsset && ghRelease.manifestAssetUrl.isNullOrBlank()) {
      return Result.failure(
        OtaFetchException(
          kind = OtaFetchErrorKind.APK_ASSET_MISSING,
          httpStatusCode = 200,
          endpoint = sourceEndpoint,
          technicalDetail = "Release ${ghRelease.tagName} has no .apk asset attached.",
          message = "Rilis ${ghRelease.tagName} ditemukan, tetapi aset APK belum dipublikasikan.",
        )
      )
    }

    if (!ghRelease.manifestAssetUrl.isNullOrBlank()) {
      val assetRes = fetchRemoteManifestRaw(ghRelease.manifestAssetUrl)
      if (assetRes.isSuccess) {
        val assetRaw = assetRes.getOrThrow()
        val parsed = UpdatePolicyEngine.parseManifestJson(assetRaw)
        val merged =
          parsed.map { m ->
            val fb = ghRelease.fallbackManifest
            if (m.downloadUrl.isBlank() && fb != null) {
              m.copy(
                downloadUrl = fb.downloadUrl,
                fileSizeBytes = if (m.fileSizeBytes > 0L) m.fileSizeBytes else fb.fileSizeBytes,
                sha256 = m.sha256.ifBlank { fb.sha256 },
                localFileName = m.localFileName.ifBlank { fb.localFileName },
              )
            } else {
              m
            }
          }
        val resolved =
          if (allowManifestUrlRelativeResolve) {
            UpdatePolicyEngine.resolveDownloadUrlsAgainstManifest(merged, ghRelease.manifestAssetUrl)
          } else {
            merged
          }
        if (resolved.isNotEmpty() && resolved.any { it.downloadUrl.isNotBlank() }) {
          val best = UpdatePolicyEngine.selectBestManifest(resolved)
          return Result.success(
            FetchedOtaManifest(
              rawJson = assetRaw,
              resolvedEndpoint = ghRelease.manifestAssetUrl,
              manifests = resolved,
              releaseTag = ghRelease.tagName,
              releaseName = ghRelease.releaseTitle,
              isDebugFallback = best?.apkType.equals("debug", ignoreCase = true),
            )
          )
        }
        return Result.failure(
          OtaFetchException(
            kind = OtaFetchErrorKind.APK_ASSET_MISSING,
            httpStatusCode = 200,
            endpoint = ghRelease.manifestAssetUrl,
            technicalDetail = "Manifest asset had no valid APK downloadUrl and release lacked APK asset.",
            message = "Aset APK untuk rilis ${ghRelease.tagName} belum ditemukan di GitHub Releases.",
          )
        )
      }
      if (ghRelease.fallbackManifest == null) {
        return Result.failure(assetRes.exceptionOrNull() ?: IllegalStateException("Gagal mengunduh update-manifest.json."))
      }
    }

    val fb = ghRelease.fallbackManifest
    if (fb != null && fb.versionCode > 0 && fb.downloadUrl.isNotBlank()) {
      val list = listOf(fb)
      return Result.success(
        FetchedOtaManifest(
          rawJson = UpdatePolicyEngine.toNormalizedManifestJson(list),
          resolvedEndpoint = sourceEndpoint,
          manifests = list,
          releaseTag = ghRelease.tagName,
          releaseName = ghRelease.releaseTitle,
          isDebugFallback = fb.apkType.equals("debug", ignoreCase = true),
        )
      )
    }

    return Result.failure(
      OtaFetchException(
        kind = OtaFetchErrorKind.APK_ASSET_MISSING,
        httpStatusCode = 200,
        endpoint = sourceEndpoint,
        technicalDetail = "Release ${ghRelease.tagName} did not provide a valid APK asset.",
        message = "Rilis ditemukan (${ghRelease.tagName}), tetapi aset APK belum dipublikasikan.",
      )
    )
  }

  suspend fun fetchOfficialManifest(
    endpoints: List<String> = DrxOtaConfig.manifestEndpointCandidates(),
  ): Result<FetchedOtaManifest> =
    withContext(Dispatchers.IO) {
      val extraHosts = extraTrustedHosts()
      var lastError: Throwable =
        OtaFetchException(
          kind = OtaFetchErrorKind.UNKNOWN,
          message = "Server update DRX tidak dapat dijangkau.",
        )

      fun updateLastError(candidate: Throwable?) {
        if (candidate == null) return
        val existingKind = (lastError as? OtaFetchException)?.kind
        val otaCandidate = candidate as? OtaFetchException
        val newKind = otaCandidate?.kind
        val existingIsNoRelease =
          existingKind == OtaFetchErrorKind.NO_RELEASE_YET || existingKind == OtaFetchErrorKind.NO_STABLE_RELEASE
        if (existingIsNoRelease &&
          newKind != OtaFetchErrorKind.HTTP_400 &&
          newKind != OtaFetchErrorKind.HTTP_401 &&
          newKind != OtaFetchErrorKind.HTTP_403 &&
          newKind != OtaFetchErrorKind.HTTP_429 &&
          newKind != OtaFetchErrorKind.HTTP_5XX &&
          newKind != OtaFetchErrorKind.TIMEOUT &&
          newKind != OtaFetchErrorKind.APK_ASSET_MISSING
        ) {
          return
        }
        if (existingIsNoRelease && newKind == OtaFetchErrorKind.APK_ASSET_MISSING &&
          otaCandidate.endpoint.contains("raw.githubusercontent.com", ignoreCase = true)
        ) {
          return
        }
        lastError = candidate
      }

      for (endpoint in endpoints) {
        val rawRes = fetchJsonDocumentRaw(endpoint, extraTrustedHosts = extraHosts)
        if (rawRes.isFailure) {
          val err = rawRes.exceptionOrNull()
          val otaErr = err as? OtaFetchException
          if (otaErr != null && otaErr.kind in setOf(
              OtaFetchErrorKind.HTTP_400,
              OtaFetchErrorKind.HTTP_401,
              OtaFetchErrorKind.HTTP_403,
              OtaFetchErrorKind.HTTP_429,
            )
          ) {
            return@withContext Result.failure(otaErr)
          }

          // Special intelligent handling when /releases/latest returns HTTP 404:
          // Distinguish "repo public with 0 releases yet" vs "repo private/missing 404" vs "stable release in /releases list"
          if (otaErr?.kind == OtaFetchErrorKind.HTTP_404 &&
            endpoint.contains("/releases/latest", ignoreCase = true) &&
            !endpoint.contains("/releases/latest/download/", ignoreCase = true)
          ) {
            val baseRepoPrefix = endpoint.substringBefore("/releases/latest")
            val listUrl = "$baseRepoPrefix/releases?per_page=10"
            val listRes = fetchJsonDocumentRaw(listUrl, extraTrustedHosts = extraHosts)
            if (listRes.isSuccess) {
              val resolvedList =
                resolveReleaseFromGitHubPayload(
                  body = listRes.getOrThrow(),
                  sourceEndpoint = listUrl,
                  allowManifestUrlRelativeResolve = true,
                )
              if (resolvedList != null) {
                if (resolvedList.isSuccess) return@withContext resolvedList
                updateLastError(resolvedList.exceptionOrNull())
                continue
              }
            } else {
              val listErr = listRes.exceptionOrNull() as? OtaFetchException
              if (listErr?.kind == OtaFetchErrorKind.HTTP_403 || listErr?.kind == OtaFetchErrorKind.HTTP_429) {
                return@withContext Result.failure(listErr)
              }
              val repoCheckRes = fetchJsonDocumentRaw(baseRepoPrefix, extraTrustedHosts = extraHosts)
              if (repoCheckRes.isSuccess) {
                updateLastError(
                  OtaFetchException(
                    kind = OtaFetchErrorKind.NO_RELEASE_YET,
                    httpStatusCode = 404,
                    endpoint = endpoint,
                    technicalDetail = "Repository $baseRepoPrefix is reachable, but /releases/latest returned HTTP 404.",
                    message = "Belum ada release yang dipublikasikan pada repository DRX di GitHub Releases.",
                  )
                )
                continue
              } else {
                val repoErr = repoCheckRes.exceptionOrNull() as? OtaFetchException
                updateLastError(
                  OtaFetchException(
                    kind = repoErr?.kind ?: OtaFetchErrorKind.HTTP_404,
                    httpStatusCode = repoErr?.httpStatusCode ?: 404,
                    endpoint = endpoint,
                    technicalDetail = "GET $baseRepoPrefix failed (${repoErr?.httpStatusCode ?: 404}). Repository may be private or renamed.",
                    message =
                      if (repoErr?.httpStatusCode == 404 || repoErr == null) {
                        "HTTP 404: Repository atau endpoint update tidak ditemukan (atau repository bersifat private)."
                      } else {
                        repoErr.message
                      },
                  )
                )
                continue
              }
            }
          }

          updateLastError(err)
          continue
        }

        val body = rawRes.getOrNull().orEmpty()
        val isRawRepoSrcManifest = endpoint.contains("raw.githubusercontent.com/", ignoreCase = true)

        val parsedDirect = runCatching { UpdatePolicyEngine.parseManifestJson(body) }.getOrNull().orEmpty()
        if (parsedDirect.isNotEmpty()) {
          val resolved =
            if (isRawRepoSrcManifest) {
              // Never fabricate raw.githubusercontent.com/main/src/<apk> URL when downloadUrl is blank in src/update-manifest.json
              parsedDirect
            } else {
              UpdatePolicyEngine.resolveDownloadUrlsAgainstManifest(parsedDirect, endpoint)
            }
          val anyDownloadableOrEqual =
            resolved.any {
              val hasValidUrl = it.downloadUrl.isNotBlank() && DrxOtaConfig.isTrustedOtaUrl(it.downloadUrl, extraHosts)
              if (isRawRepoSrcManifest) hasValidUrl else (hasValidUrl || it.versionCode <= getInstalledVersionCode())
            }
          if (!anyDownloadableOrEqual) {
            updateLastError(
              OtaFetchException(
                kind = OtaFetchErrorKind.APK_ASSET_MISSING,
                httpStatusCode = 200,
                endpoint = endpoint,
                technicalDetail = "Manifest at $endpoint has empty apkUrl/downloadUrl; APK asset must be published to GitHub Releases.",
                message = "Manifest ditemukan, tetapi aset APK belum memiliki URL unduhan publik.",
              )
            )
            continue
          }
          val best = UpdatePolicyEngine.selectBestManifest(resolved)
          return@withContext Result.success(
            FetchedOtaManifest(
              rawJson = body,
              resolvedEndpoint = endpoint,
              manifests = resolved,
              releaseTag = best?.let { "v${it.versionName}" }.orEmpty(),
              releaseName = best?.title.orEmpty(),
              isDebugFallback = best?.apkType.equals("debug", ignoreCase = true),
            )
          )
        }

        val resolvedGh =
          resolveReleaseFromGitHubPayload(
            body = body,
            sourceEndpoint = endpoint,
            allowManifestUrlRelativeResolve = true,
          )
        if (resolvedGh != null) {
          if (resolvedGh.isSuccess) return@withContext resolvedGh
          val err = resolvedGh.exceptionOrNull()
          val otaErr = err as? OtaFetchException
          if (otaErr?.kind == OtaFetchErrorKind.APK_ASSET_MISSING) {
            return@withContext Result.failure(otaErr)
          }
          updateLastError(err)
          continue
        }

        updateLastError(
          OtaFetchException(
            kind = OtaFetchErrorKind.INVALID_MANIFEST,
            httpStatusCode = 200,
            endpoint = endpoint,
            technicalDetail = "Response from $endpoint was neither a GitHub Release nor a valid DRX update manifest.",
            message = "Format metadata rilis dari server tidak dikenali atau kosong.",
          )
        )
      }
      Result.failure(lastError)
    }

  private fun openFollowRedirects(
    urlString: String,
    acceptHeader: String,
    extraTrustedHosts: Set<String>,
    connectTimeoutMs: Int = 10_000,
    readTimeoutMs: Int = 15_000,
    maxRedirects: Int = 5,
    rangeStartBytes: Long = 0L,
  ): HttpURLConnection {
    var currentUrl = urlString.trim()
    for (hop in 0..maxRedirects) {
      if (!DrxOtaConfig.isTrustedOtaUrl(currentUrl, extraTrustedHosts)) {
        throw OtaFetchException(
          kind = OtaFetchErrorKind.UNTRUSTED_DOMAIN,
          endpoint = currentUrl,
          technicalDetail = "Blocked untrusted or non-HTTPS URL: $currentUrl",
          message = "Keamanan OTA: domain unduhan tidak dipercaya atau bukan HTTPS.",
        )
      }
      val conn =
        (URL(currentUrl).openConnection() as HttpURLConnection).apply {
          connectTimeout = connectTimeoutMs
          readTimeout = readTimeoutMs
          requestMethod = "GET"
          instanceFollowRedirects = false
          setRequestProperty("Accept", acceptHeader)
          setRequestProperty("User-Agent", "DRXGameBooster/${BuildConfig.VERSION_NAME}")
          if (rangeStartBytes > 0L) {
            setRequestProperty("Range", "bytes=$rangeStartBytes-")
          }
        }
      val code = conn.responseCode
      if (code in setOf(301, 302, 303, 307, 308)) {
        val location = conn.getHeaderField("Location").orEmpty().trim()
        conn.disconnect()
        if (location.isBlank()) {
          throw OtaFetchException(
            kind = OtaFetchErrorKind.INVALID_MANIFEST,
            httpStatusCode = code,
            endpoint = currentUrl,
            technicalDetail = "HTTP $code redirect without Location header.",
            message = "Server mengirim pengalihan (HTTP $code) tanpa alamat tujuan.",
          )
        }
        currentUrl = URI(currentUrl).resolve(location).toString()
        continue
      }
      return conn
    }
    throw OtaFetchException(
      kind = OtaFetchErrorKind.UNKNOWN,
      endpoint = currentUrl,
      technicalDetail = "Exceeded maximum redirect hops ($maxRedirects).",
      message = "Terlalu banyak pengalihan URL dari server.",
    )
  }

  private fun mapHttpError(
    code: Int,
    endpoint: String,
    rateLimitRemaining: String?,
  ): OtaFetchException {
    return when (code) {
      400 ->
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_400,
          httpStatusCode = 400,
          endpoint = endpoint,
          technicalDetail = "HTTP 400 Bad Request at $endpoint",
          message = "HTTP 400: Permintaan ke server update tidak valid.",
        )
      401 ->
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_401,
          httpStatusCode = 401,
          endpoint = endpoint,
          technicalDetail = "HTTP 401 Unauthorized at $endpoint",
          message = "HTTP 401: Akses server update memerlukan otorisasi (repository mungkin private).",
        )
      404 ->
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_404,
          httpStatusCode = 404,
          endpoint = endpoint,
          technicalDetail = "HTTP 404 Not Found at $endpoint",
          message = "Repository atau endpoint update tidak ditemukan (HTTP 404).",
        )
      403 -> {
        val isRate = rateLimitRemaining == "0" || endpoint.contains("api.github.com", ignoreCase = true)
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_403,
          httpStatusCode = 403,
          endpoint = endpoint,
          technicalDetail = "HTTP 403 Forbidden (X-RateLimit-Remaining=${rateLimitRemaining ?: "unknown"}) at $endpoint",
          message =
            if (isRate) {
              "HTTP 403: Batas permintaan GitHub API tercapai atau akses ditolak."
            } else {
              "HTTP 403: Akses ke server update ditolak."
            },
        )
      }
      429 ->
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_429,
          httpStatusCode = 429,
          endpoint = endpoint,
          technicalDetail = "HTTP 429 Too Many Requests at $endpoint",
          message = "HTTP 429: Terlalu banyak permintaan ke server. Tunggu sebentar lalu coba lagi.",
        )
      in 500..599 ->
        OtaFetchException(
          kind = OtaFetchErrorKind.HTTP_5XX,
          httpStatusCode = code,
          endpoint = endpoint,
          technicalDetail = "HTTP $code Server Error at $endpoint",
          message = "Server belum tersedia atau sedang gangguan sementara (HTTP $code).",
        )
      else ->
        OtaFetchException(
          kind = OtaFetchErrorKind.UNKNOWN,
          httpStatusCode = code,
          endpoint = endpoint,
          technicalDetail = "HTTP $code at $endpoint",
          message = "Server mengembalikan HTTP $code.",
        )
    }
  }

  private suspend fun fetchJsonDocumentRaw(
    urlString: String,
    extraTrustedHosts: Set<String> = extraTrustedHosts(),
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val trimmed = urlString.trim()
      if (trimmed.isBlank()) {
        return@withContext Result.failure(
          OtaFetchException(kind = OtaFetchErrorKind.INVALID_MANIFEST, message = "Alamat endpoint update kosong.")
        )
      }
      if (!DrxOtaConfig.isTrustedOtaUrl(trimmed, extraTrustedHosts)) {
        return@withContext Result.failure(
          OtaFetchException(
            kind = OtaFetchErrorKind.UNTRUSTED_DOMAIN,
            endpoint = trimmed,
            technicalDetail = "Rejected untrusted/non-HTTPS URL: $trimmed",
            message = "Keamanan OTA: hanya domain resmi HTTPS yang diizinkan.",
          )
        )
      }

      val host = runCatching { URI(trimmed).host?.lowercase(Locale.US).orEmpty() }.getOrDefault("")
      val accept = if (host.contains("api.github.com")) "application/vnd.github+json" else "application/json"

      var lastFailure: Throwable =
        OtaFetchException(
          kind = OtaFetchErrorKind.UNKNOWN,
          endpoint = trimmed,
          message = "Gagal terhubung ke server update DRX.",
        )
      for (attempt in 1..3) {
        currentCoroutineContext().ensureActive()
        var conn: HttpURLConnection? = null
        try {
          conn = openFollowRedirects(trimmed, acceptHeader = accept, extraTrustedHosts = extraTrustedHosts)
          val code = conn.responseCode
          if (code in 200..299) {
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            if (body.isBlank() || (!body.trimStart().startsWith("{") && !body.trimStart().startsWith("["))) {
              return@withContext Result.failure(
                OtaFetchException(
                  kind = OtaFetchErrorKind.INVALID_MANIFEST,
                  httpStatusCode = code,
                  endpoint = trimmed,
                  technicalDetail = "Response from $host was not valid JSON.",
                  message = "Manifest tidak valid: respons server bukan format JSON.",
                )
              )
            }
            return@withContext Result.success(body)
          }
          val rateRemaining = conn.getHeaderField("X-RateLimit-Remaining")
          val httpErr = mapHttpError(code, trimmed, rateRemaining)
          lastFailure = httpErr
          if (code !in 500..599) {
            return@withContext Result.failure(httpErr)
          }
        } catch (ce: CancellationException) {
          throw ce
        } catch (ota: OtaFetchException) {
          return@withContext Result.failure(ota)
        } catch (to: SocketTimeoutException) {
          lastFailure =
            OtaFetchException(
              kind = OtaFetchErrorKind.TIMEOUT,
              endpoint = trimmed,
              technicalDetail = "SocketTimeoutException on $trimmed (attempt $attempt/3): ${to.message}",
              message = "Koneksi timeout: server terlalu lama merespons.",
            )
        } catch (ioTimeout: InterruptedIOException) {
          lastFailure =
            OtaFetchException(
              kind = OtaFetchErrorKind.TIMEOUT,
              endpoint = trimmed,
              technicalDetail = "InterruptedIOException on $trimmed (attempt $attempt/3): ${ioTimeout.message}",
              message = "Koneksi timeout saat menghubungi server update.",
            )
        } catch (dnsErr: UnknownHostException) {
          lastFailure =
            OtaFetchException(
              kind = OtaFetchErrorKind.OFFLINE,
              endpoint = trimmed,
              technicalDetail = "UnknownHostException on $trimmed (attempt $attempt/3): ${dnsErr.message}",
              message = "Koneksi internet gagal: tidak dapat menyelesaikan alamat server update.",
            )
        } catch (connErr: ConnectException) {
          lastFailure =
            OtaFetchException(
              kind = OtaFetchErrorKind.OFFLINE,
              endpoint = trimmed,
              technicalDetail = "ConnectException on $trimmed (attempt $attempt/3): ${connErr.message}",
              message = "Koneksi internet gagal saat menghubungi server update.",
            )
        } catch (t: Throwable) {
          lastFailure =
            OtaFetchException(
              kind = OtaFetchErrorKind.UNKNOWN,
              endpoint = trimmed,
              technicalDetail = "${t::class.java.simpleName} on $trimmed (attempt $attempt/3): ${t.message}",
              message = t.message ?: "Gagal menghubungi server update DRX.",
            )
        } finally {
          conn?.disconnect()
        }
        if (attempt < 3) {
          delay(if (attempt == 1) 450L else 1000L)
        }
      }
      Result.failure(lastFailure)
    }

  suspend fun fetchRemoteManifestRaw(urlString: String): Result<String> =
    withContext(Dispatchers.IO) {
      val trimmed = urlString.trim()
      val res = fetchJsonDocumentRaw(trimmed, extraTrustedHosts())
      if (res.isFailure) return@withContext res
      val body = res.getOrThrow()
      val parsed = runCatching { UpdatePolicyEngine.parseManifestJson(body) }.getOrNull().orEmpty()
      if (parsed.isEmpty()) {
        Result.failure(
          OtaFetchException(
            kind = OtaFetchErrorKind.INVALID_MANIFEST,
            httpStatusCode = 200,
            endpoint = trimmed,
            technicalDetail = "Manifest JSON parsed cleanly but contained 0 entries.",
            message = "Berkas manifest tidak berisi data rilis yang valid.",
          )
        )
      } else {
        Result.success(body)
      }
    }

  suspend fun fetchRemoteManifests(urlString: String): Result<List<UpdateManifest>> {
    return fetchRemoteManifestRaw(urlString).mapCatching { body ->
      UpdatePolicyEngine.parseManifestJson(body)
    }
  }

  suspend fun findExistingLocalUpdateApk(manifest: UpdateManifest): File? =
    withContext(Dispatchers.IO) {
      val wantsDebug = manifest.apkType.equals("debug", ignoreCase = true)
      val candidates = buildList {
        if (manifest.localFileName.isNotBlank()) {
          add(File(updatesDir(), manifest.localFileName))
          add(File(File(context.cacheDir, "exports"), manifest.localFileName))
        }
        add(File(updatesDir(), "DRXGameTurbo-v${manifest.versionName}.apk"))
        add(File(updatesDir(), "DRX-GAME-TURBO-PRO-v${manifest.versionName}.apk"))
        if (wantsDebug) {
          add(File(updatesDir(), BuildDownloadManager.APK_FILE_NAME))
          add(File(File(context.cacheDir, "exports"), BuildDownloadManager.APK_FILE_NAME))
        }
      }
      candidates.firstOrNull { it.exists() && it.length() > 1024L && validateZipArchive(it) }
    }

  suspend fun downloadOrStageApk(
    manifest: UpdateManifest,
    onProgress: (Float, Long, Long) -> Unit,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      val outName =
        manifest.localFileName.ifBlank { "DRXGameTurbo-v${manifest.versionName}.apk" }
      val targetFile = File(updatesDir(), outName)
      val tempFile = File(updatesDir(), "$outName.download")

      val remoteUrl = manifest.downloadUrl.trim()
      if (remoteUrl.isNotBlank()) {
        val extraHosts = extraTrustedHosts()
        if (!DrxOtaConfig.isTrustedOtaUrl(remoteUrl, extraHosts)) {
          return@withContext Result.failure(
            OtaFetchException(
              kind = OtaFetchErrorKind.UNTRUSTED_DOMAIN,
              endpoint = remoteUrl,
              technicalDetail = "Blocked untrusted APK download host: $remoteUrl",
              message = "Keamanan OTA: domain unduhan APK tidak dipercaya atau bukan HTTPS.",
            )
          )
        }

        var lastDlFailure: Throwable =
          OtaFetchException(
            kind = OtaFetchErrorKind.UNKNOWN,
            endpoint = remoteUrl,
            message = "Download gagal.",
          )
        for (attempt in 1..3) {
          currentCoroutineContext().ensureActive()
          var conn: HttpURLConnection? = null
          try {
            val existingPartialBytes =
              if (attempt > 1 && tempFile.exists() && tempFile.length() > 0L) tempFile.length() else 0L
            if (attempt == 1 && tempFile.exists()) tempFile.delete()
            conn =
              openFollowRedirects(
                urlString = remoteUrl,
                acceptHeader = "application/vnd.android.package-archive, application/octet-stream, */*",
                extraTrustedHosts = extraHosts,
                connectTimeoutMs = 12_000,
                readTimeoutMs = 25_000,
                rangeStartBytes = existingPartialBytes,
              )
            val code = conn.responseCode
            if (code !in 200..299) {
              val httpErr = mapHttpError(code, remoteUrl, conn.getHeaderField("X-RateLimit-Remaining"))
              lastDlFailure = httpErr
              if (code !in 500..599) {
                if (tempFile.exists()) tempFile.delete()
                return@withContext Result.failure(httpErr)
              }
              if (attempt < 3) {
                delay(if (attempt == 1) 600L else 1400L)
                continue
              }
              if (tempFile.exists()) tempFile.delete()
              return@withContext Result.failure(httpErr)
            }

            val isPartialResume = code == HttpURLConnection.HTTP_PARTIAL && existingPartialBytes > 0L
            if (!isPartialResume && tempFile.exists()) {
              tempFile.delete()
            }
            val baseOffset = if (isPartialResume) existingPartialBytes else 0L
            val serverRemaining = conn.contentLengthLong
            val totalBytes =
              when {
                isPartialResume && serverRemaining > 0L -> baseOffset + serverRemaining
                serverRemaining > 0L -> serverRemaining
                else -> manifest.fileSizeBytes
              }
            var downloaded = baseOffset
            conn.inputStream.buffered().use { input ->
              java.io.FileOutputStream(tempFile, isPartialResume).buffered().use { output ->
                val buf = ByteArray(16 * 1024)
                while (true) {
                  currentCoroutineContext().ensureActive()
                  val read = input.read(buf)
                  if (read <= 0) break
                  output.write(buf, 0, read)
                  downloaded += read
                  val progress = if (totalBytes > 0L) (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else -1f
                  onProgress(progress, downloaded, totalBytes)
                }
                output.flush()
              }
            }
            if (downloaded <= 1024L || (totalBytes > 0L && downloaded < totalBytes)) {
              lastDlFailure =
                IllegalStateException("Download gagal: unduhan APK terputus ($downloaded / $totalBytes bytes).")
              if (attempt < 3) {
                delay(if (attempt == 1) 600L else 1400L)
                continue
              }
              if (tempFile.exists()) tempFile.delete()
              return@withContext Result.failure(lastDlFailure)
            }
            if (!validateZipArchive(tempFile)) {
              if (tempFile.exists()) tempFile.delete()
              return@withContext Result.failure(
                IllegalStateException("Verifikasi APK gagal: berkas APK rusak atau tidak lengkap.")
              )
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
              tempFile.copyTo(targetFile, overwrite = true)
              tempFile.delete()
            }
            return@withContext Result.success(targetFile)
          } catch (ce: CancellationException) {
            if (tempFile.exists()) tempFile.delete()
            throw ce
          } catch (ota: OtaFetchException) {
            if (tempFile.exists()) tempFile.delete()
            return@withContext Result.failure(ota)
          } catch (to: SocketTimeoutException) {
            lastDlFailure =
              OtaFetchException(
                kind = OtaFetchErrorKind.TIMEOUT,
                endpoint = remoteUrl,
                technicalDetail = "SocketTimeoutException while downloading APK (attempt $attempt/3): ${to.message}",
                message = "Download gagal: koneksi timeout saat mengunduh APK.",
              )
          } catch (t: Throwable) {
            lastDlFailure =
              OtaFetchException(
                kind = OtaFetchErrorKind.UNKNOWN,
                endpoint = remoteUrl,
                technicalDetail = "${t::class.java.simpleName} while downloading APK (attempt $attempt/3): ${t.message}",
                message = "Download gagal: ${t.message ?: "koneksi terputus."}",
              )
          } finally {
            conn?.disconnect()
          }
          if (attempt < 3) {
            delay(if (attempt == 1) 600L else 1400L)
          }
        }
        if (tempFile.exists()) tempFile.delete()
        return@withContext Result.failure(lastDlFailure)
      }

      val existingLocal = findExistingLocalUpdateApk(manifest)
      if (existingLocal != null) {
        onProgress(1f, existingLocal.length(), existingLocal.length())
        return@withContext Result.success(existingLocal)
      }

      Result.failure(
        OtaFetchException(
          kind = OtaFetchErrorKind.APK_ASSET_MISSING,
          message = "Aset berkas APK pembaruan belum dipublikasikan di GitHub Releases.",
        )
      )
    }

  suspend fun importApkFromUri(uri: Uri): Result<File> =
    withContext(Dispatchers.IO) {
      val dest = File(updatesDir(), "imported_update_${System.currentTimeMillis()}.apk")
      try {
        context.contentResolver.openInputStream(uri)?.buffered()?.use { input ->
          dest.outputStream().buffered().use { output ->
            input.copyTo(output)
            output.flush()
          }
        } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected APK file."))

        if (!validateZipArchive(dest)) {
          dest.delete()
          return@withContext Result.failure(IllegalStateException("Selected file is not a valid APK archive."))
        }
        Result.success(dest)
      } catch (t: Throwable) {
        if (dest.exists()) dest.delete()
        Result.failure(t)
      }
    }

  fun validateZipArchive(file: File): Boolean {
    if (!file.exists() || file.length() <= 1024L) return false
    return try {
      val header = ByteArray(4)
      file.inputStream().use { input ->
        if (input.read(header) < 4) return false
      }
      if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) return false
      var entryCount = 0
      var hasManifest = false
      ZipInputStream(file.inputStream().buffered()).use { zis ->
        var entry = zis.nextEntry
        while (entry != null) {
          entryCount++
          if (entry.name.equals("AndroidManifest.xml", ignoreCase = true) ||
            entry.name.endsWith("AndroidManifest.xml", ignoreCase = true)
          ) {
            hasManifest = true
          }
          zis.closeEntry()
          entry = zis.nextEntry
        }
      }
      entryCount > 2 && hasManifest
    } catch (_: Throwable) {
      false
    }
  }

  fun computeSha256Full(file: File): String {
    return try {
      val digest = MessageDigest.getInstance("SHA-256")
      file.inputStream().buffered().use { input ->
        val buf = ByteArray(16 * 1024)
        while (true) {
          val n = input.read(buf)
          if (n <= 0) break
          digest.update(buf, 0, n)
        }
      }
      digest.digest().joinToString("") { "%02x".format(it) }
    } catch (_: Throwable) {
      ""
    }
  }

  fun verifyApkFile(
    apkFile: File,
    expectedPackageName: String = context.packageName,
    expectedSha256: String = "",
    expectedSigningCertSha256: String = "",
    requireMinimumVersionCode: Long = 0L,
    requireStrictlyHigherThanVersionCode: Long = 0L,
    requireSignatureMatch: Boolean = true,
  ): ApkVerificationResult {
    if (!apkFile.exists() || apkFile.length() <= 1024L) {
      return ApkVerificationResult(isValid = false, errorReason = "APK file is missing or too small.")
    }
    if (!validateZipArchive(apkFile)) {
      return ApkVerificationResult(isValid = false, errorReason = "Invalid APK ZIP structure or missing AndroidManifest.xml.")
    }

    val sha256Full = computeSha256Full(apkFile)
    if (sha256Full.isBlank()) {
      return ApkVerificationResult(isValid = false, errorReason = "Failed to compute SHA-256 checksum.")
    }
    if (expectedSha256.isNotBlank() && !sha256Full.equals(expectedSha256.trim(), ignoreCase = true)) {
      return ApkVerificationResult(
        isValid = false,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        errorReason = "SHA-256 checksum mismatch with update manifest; instalasi dibatalkan.",
      )
    }

    val pm = context.packageManager
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES.toLong()
      else {
        @Suppress("DEPRECATION")
        PackageManager.GET_SIGNATURES.toLong()
      }

    val archiveInfo: PackageInfo? =
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags))
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageArchiveInfo(apkFile.absolutePath, flags.toInt())
        }
      } catch (_: Throwable) {
        null
      }

    if (archiveInfo == null) {
      return ApkVerificationResult(
        isValid = false,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        errorReason = "PackageManager could not parse APK archive metadata.",
      )
    }

    val pkgName = archiveInfo.packageName.orEmpty()
    if (expectedPackageName.isNotBlank() && pkgName != expectedPackageName) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        appIdMatches = false,
        errorReason = "Package ID mismatch ($pkgName vs $expectedPackageName); pembaruan dibatalkan.",
      )
    }

    val apkVersionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) archiveInfo.longVersionCode
      else {
        @Suppress("DEPRECATION")
        archiveInfo.versionCode.toLong()
      }

    if (requireStrictlyHigherThanVersionCode > 0L && apkVersionCode <= requireStrictlyHigherThanVersionCode) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        versionName = archiveInfo.versionName.orEmpty(),
        versionCode = apkVersionCode,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        sameOrLowerVersionCode = true,
        errorReason =
          "APK versionCode ($apkVersionCode) must be higher than installed ($requireStrictlyHigherThanVersionCode).",
      )
    }

    if (requireMinimumVersionCode > 0L && apkVersionCode < requireMinimumVersionCode) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        versionName = archiveInfo.versionName.orEmpty(),
        versionCode = apkVersionCode,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        sameOrLowerVersionCode = true,
        errorReason = "APK versionCode ($apkVersionCode) is older than expected ($requireMinimumVersionCode).",
      )
    }

    val minSdk = archiveInfo.applicationInfo?.minSdkVersion ?: 24
    if (Build.VERSION.SDK_INT < minSdk) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        versionName = archiveInfo.versionName.orEmpty(),
        versionCode = apkVersionCode,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        errorReason = "APK requires Android API $minSdk+ (current ${Build.VERSION.SDK_INT}).",
      )
    }

    val archiveDigests = extractSignatureDigests(archiveInfo)
    val archivePrimaryDigest = archiveDigests.firstOrNull().orEmpty()
    if (expectedSigningCertSha256.isNotBlank() &&
      archiveDigests.isNotEmpty() &&
      archiveDigests.none { it.equals(expectedSigningCertSha256.trim(), ignoreCase = true) }
    ) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        versionName = archiveInfo.versionName.orEmpty(),
        versionCode = apkVersionCode,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        signatureMatchesInstalled = false,
        signingCertSha256 = archivePrimaryDigest,
        errorReason = "Signing certificate does not match manifest signingCertSha256.",
      )
    }

    val sigMatch = checkSigningMatchesInstalled(archiveInfo)
    if (sigMatch == false && requireSignatureMatch) {
      return ApkVerificationResult(
        isValid = false,
        packageName = pkgName,
        versionName = archiveInfo.versionName.orEmpty(),
        versionCode = apkVersionCode,
        fileSizeBytes = apkFile.length(),
        sha256Full = sha256Full,
        signatureMatchesInstalled = false,
        signingCertSha256 = archivePrimaryDigest,
        errorReason =
          "Signing certificate differs from installed app; installation blocked to protect existing data.",
      )
    }

    return ApkVerificationResult(
      isValid = true,
      packageName = pkgName,
      versionName = archiveInfo.versionName.orEmpty(),
      versionCode = apkVersionCode,
      fileSizeBytes = apkFile.length(),
      sha256Full = sha256Full,
      signatureMatchesInstalled = sigMatch,
      signingCertSha256 = archivePrimaryDigest,
      errorReason = if (sigMatch == false) "Warning: Archive signing certificate differs from installed app." else "",
    )
  }

  fun getInstalledSigningCertDigests(): Set<String> {
    return try {
      val pm = context.packageManager
      val installedInfo =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          pm.getPackageInfo(
            context.packageName,
            PackageManager.PackageInfoFlags.of(PackageManager.GET_SIGNING_CERTIFICATES.toLong()),
          )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
          @Suppress("DEPRECATION")
          pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
        }
      extractSignatureDigests(installedInfo)
    } catch (_: Throwable) {
      emptySet()
    }
  }

  private fun checkSigningMatchesInstalled(archiveInfo: PackageInfo): Boolean? {
    return try {
      val installedSigs = getInstalledSigningCertDigests()
      val archiveSigs = extractSignatureDigests(archiveInfo)
      if (installedSigs.isEmpty() || archiveSigs.isEmpty()) null
      else installedSigs.any { archiveSigs.contains(it) }
    } catch (_: Throwable) {
      null
    }
  }

  private fun extractSignatureDigests(info: PackageInfo): Set<String> {
    val sigBytesList =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        val signingInfo = info.signingInfo
        val arr = signingInfo?.apkContentsSigners ?: signingInfo?.signingCertificateHistory
        arr?.map { it.toByteArray() } ?: emptyList()
      } else {
        @Suppress("DEPRECATION")
        info.signatures?.map { it.toByteArray() } ?: emptyList()
      }
    return sigBytesList.map { bytes ->
      MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }.toSet()
  }

  fun canRequestPackageInstalls(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      runCatching { context.packageManager.canRequestPackageInstalls() }.getOrDefault(false)
    } else {
      true
    }
  }

  fun openUnknownSourcesSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val intent =
        Intent(
          Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
          "package:${context.packageName}".toUri(),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      runCatching { context.startActivity(intent) }
    }
  }

  fun installApkViaSession(apkFile: File): Result<Unit> {
    if (!apkFile.exists() || apkFile.length() <= 1024L) {
      return Result.failure(IllegalStateException("APK file not found."))
    }
    var createdSessionId: Int? = null
    return try {
      val installer = context.packageManager.packageInstaller
      val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
      params.setSize(apkFile.length())
      val sessionId = installer.createSession(params)
      createdSessionId = sessionId
      val session = installer.openSession(sessionId)
      session.use { s ->
        s.openWrite("drx_update_apk", 0, apkFile.length()).use { out ->
          apkFile.inputStream().buffered().use { input ->
            input.copyTo(out)
          }
          s.fsync(out)
        }
        val callbackIntent = Intent(context, DrxPackageInstallReceiver::class.java)
        val pendingFlags =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
          } else {
            PendingIntent.FLAG_UPDATE_CURRENT
          }
        val statusPending = PendingIntent.getBroadcast(context, sessionId, callbackIntent, pendingFlags)
        s.commit(statusPending.intentSender)
      }
      Result.success(Unit)
    } catch (t: Throwable) {
      createdSessionId?.let { id ->
        runCatching { context.packageManager.packageInstaller.abandonSession(id) }
      }
      Result.failure(t)
    }
  }

  fun buildFileProviderInstallIntent(apkFile: File): Intent? {
    if (!apkFile.exists()) return null
    val uri =
      runCatching {
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
      }.getOrNull() ?: return null
    return Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
  }
}
