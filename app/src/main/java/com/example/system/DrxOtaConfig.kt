package com.example.system

import com.example.BuildConfig

enum class OtaServerConnectionStatus {
  CONNECTED,
  CHECKING,
  UPDATE_AVAILABLE,
  UP_TO_DATE,
  CONNECTION_ERROR,
}

object DrxOtaConfig {
  const val GITHUB_OWNER = "Ahmad-Mulyadi"
  const val GITHUB_REPO = "DRXGameBooster"
  const val REPOSITORY_DISPLAY = "github.com/Ahmad-Mulyadi/DRXGameBooster"
  const val REPOSITORY_URL = "https://github.com/Ahmad-Mulyadi/DRXGameBooster"

  const val OFFICIAL_MANIFEST_URL =
    "https://github.com/Ahmad-Mulyadi/DRXGameBooster/releases/latest/download/update-manifest.json"
  const val GITHUB_RELEASES_API_URL =
    "https://api.github.com/repos/Ahmad-Mulyadi/DRXGameBooster/releases/latest"
  const val RAW_MANIFEST_FALLBACK_URL =
    "https://raw.githubusercontent.com/Ahmad-Mulyadi/DRXGameBooster/main/update-manifest.json"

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
      add(OFFICIAL_MANIFEST_URL)
      add(GITHUB_RELEASES_API_URL)
      add(RAW_MANIFEST_FALLBACK_URL)
    }.distinct()
}
