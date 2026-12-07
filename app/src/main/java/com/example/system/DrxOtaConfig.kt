package com.example.system

import com.example.BuildConfig
import java.net.URI
import java.util.Locale

enum class OtaServerConnectionStatus {
  CONNECTED,
  CHECKING,
  UPDATE_AVAILABLE,
  UP_TO_DATE,
  NO_RELEASE_YET,
  APK_MISSING,
  INVALID_MANIFEST,
  HTTP_400,
  HTTP_401,
  HTTP_403,
  HTTP_404,
  HTTP_429,
  SERVER_ERROR,
  TIMEOUT,
  OFFLINE,
  CONNECTION_ERROR,
}

enum class OtaFetchErrorKind {
  NONE,
  OFFLINE,
  HTTP_400,
  HTTP_401,
  HTTP_403,
  HTTP_404,
  HTTP_429,
  HTTP_5XX,
  TIMEOUT,
  NO_RELEASE_YET,
  NO_STABLE_RELEASE,
  APK_ASSET_MISSING,
  INVALID_MANIFEST,
  UNTRUSTED_DOMAIN,
  UNKNOWN,
}

class OtaFetchException(
  val kind: OtaFetchErrorKind,
  val httpStatusCode: Int = 0,
  val endpoint: String = "",
  val technicalDetail: String = "",
  override val message: String,
) : IllegalStateException(message)

object DrxOtaConfig {
  const val GITHUB_OWNER = "Ahmad-Mulyadi"
  const val GITHUB_REPO = "DRXGameBooster"
  const val REPOSITORY_DISPLAY = "github.com/Ahmad-Mulyadi/DRXGameBooster"
  const val REPOSITORY_URL = "https://github.com/Ahmad-Mulyadi/DRXGameBooster"

  const val GITHUB_RELEASES_API_URL =
    "https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"
  const val GITHUB_RELEASES_LIST_API_URL =
    "https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases?per_page=10"
  const val GITHUB_REPO_API_URL =
    "https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster"
  const val OFFICIAL_MANIFEST_URL =
    "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json"
  const val RAW_SRC_MANIFEST_URL =
    "https://raw.githubusercontent.com/Ahmad-Mulyadi/DRXGameBooster/main/src/update-manifest.json"
  const val RAW_MANIFEST_FALLBACK_URL = RAW_SRC_MANIFEST_URL

  fun buildReleaseAssetUrl(tagName: String, assetFileName: String): String {
    val cleanTag = tagName.trim().removePrefix("/")
    val cleanFile = assetFileName.trim().removePrefix("/")
    return "https://github.com/$GITHUB_OWNER/$GITHUB_REPO/releases/download/$cleanTag/$cleanFile"
  }

  fun manifestEndpointCandidates(
    buildConfigOverride: String = BuildConfig.DEFAULT_UPDATE_MANIFEST_URL,
  ): List<String> =
    buildList {
      val overrideTrimmed = buildConfigOverride.trim()
      if (overrideTrimmed.startsWith("https://", ignoreCase = true) ||
        overrideTrimmed.startsWith("http://127.0.0.1", ignoreCase = true) ||
        overrideTrimmed.startsWith("http://localhost", ignoreCase = true)
      ) {
        add(overrideTrimmed)
      }
      add(GITHUB_RELEASES_API_URL)
      add(OFFICIAL_MANIFEST_URL)
      add(RAW_SRC_MANIFEST_URL)
    }.distinct()

  fun isLoopbackTestHost(host: String): Boolean {
    val h = host.trim().lowercase(Locale.US)
    return h == "127.0.0.1" || h == "localhost" || h == "10.0.2.2"
  }

  fun isTrustedOtaUrl(
    urlString: String,
    extraTrustedHosts: Set<String> = emptySet(),
  ): Boolean {
    val trimmed = urlString.trim()
    if (trimmed.isBlank()) return false
    val uri = runCatching { URI(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
    val host = uri.host?.lowercase(Locale.US).orEmpty()
    if (host.isBlank()) return false
    if (isLoopbackTestHost(host)) {
      return scheme == "http" || scheme == "https"
    }
    if (scheme != "https") return false
    return host == "github.com" ||
      host.endsWith(".github.com") ||
      host.endsWith(".githubusercontent.com") ||
      host.endsWith(".githubassets.com") ||
      extraTrustedHosts.any { allowed ->
        val clean = allowed.trim().lowercase(Locale.US)
        clean.isNotBlank() && (host == clean || host.endsWith(".$clean"))
      }
  }
}
