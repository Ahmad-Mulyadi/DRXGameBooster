package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import com.example.data.db.DrxRepository
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

enum class DrxControlSyncState {
  UNCONFIGURED,
  SYNCING,
  ONLINE,
  OFFLINE_CACHED,
  ERROR,
}

data class RemoteControlConfig(
  val maintenanceEnabled: Boolean = false,
  val maintenanceTitle: String = "",
  val maintenanceDescription: String = "",
  val estimatedCompletion: String = "",
  val latestVersionCode: Int = BuildConfig.VERSION_CODE,
  val latestVersionName: String = BuildConfig.VERSION_NAME,
  val minimumSupportedVersion: Int = 1,
  val announcementEnabled: Boolean = true,
  val popupEnabled: Boolean = true,
  val updatedAt: Long = 0L,
)

data class RemoteLatestUpdate(
  val versionName: String = "",
  val versionCode: Int = 0,
  val downloadUrl: String = "",
  val releaseNotes: String = "",
  val checksumSha256: String = "",
  val forceUpdate: Boolean = false,
  val minimumSupportedVersion: Int = 1,
  val publishedAt: Long = 0L,
)

data class DrxBootstrapResult(
  val syncState: DrxControlSyncState,
  val statusMessage: String,
  val config: RemoteControlConfig? = null,
  val latestUpdate: RemoteLatestUpdate? = null,
  val announcements: List<RemoteAnnouncementEntity> = emptyList(),
  val newlyAddedIds: List<String> = emptyList(),
)

object DrxControlRemoteRepository {

  private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

  private val httpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(8, TimeUnit.SECONDS)
      .readTimeout(10, TimeUnit.SECONDS)
      .writeTimeout(8, TimeUnit.SECONDS)
      .build()
  }

  fun resolveBaseUrl(prefs: DrxUserPrefs): String {
    val overrideUrl = prefs.controlApiBaseUrl.trim().trimEnd('/')
    val candidate =
      if (overrideUrl.isNotBlank()) overrideUrl
      else BuildConfig.DRX_CONTROL_API_BASE_URL.trim().trimEnd('/')
    return if (isValidControlBaseUrl(candidate)) candidate else ""
  }

  fun isValidControlBaseUrl(url: String): Boolean {
    val trimmed = url.trim().trimEnd('/')
    if (trimmed.isBlank()) return false
    val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
    val scheme = uri.scheme?.lowercase(java.util.Locale.US).orEmpty()
    val host = uri.host?.lowercase(java.util.Locale.US).orEmpty()
    if (host.isBlank()) return false
    return when (scheme) {
      "https" -> true
      "http" -> host == "10.0.2.2" || host == "localhost" || host == "127.0.0.1"
      else -> false
    }
  }

  fun isSafeHttpsImageUrl(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > 10
  }

  fun isSafeActionUrl(url: String): Boolean {
    val trimmed = url.trim()
    return trimmed.startsWith("https://", ignoreCase = true) ||
      trimmed.startsWith("drx://", ignoreCase = true)
  }

  fun isNetworkAvailable(context: Context): Boolean {
    return try {
      val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        ?: return false
      val network = cm.activeNetwork ?: return false
      val caps = cm.getNetworkCapabilities(network) ?: return false
      caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    } catch (_: Throwable) {
      false
    }
  }

  suspend fun syncBootstrap(
    context: Context,
    prefs: DrxUserPrefs,
    prefsStore: DrxPreferences,
    repository: DrxRepository,
  ): DrxBootstrapResult = withContext(Dispatchers.IO) {
    val cachedBefore = runCatching { repository.getRemoteAnnouncementsSnapshot() }.getOrDefault(emptyList())
    val baseUrl = resolveBaseUrl(prefs)
    if (baseUrl.isBlank()) {
      return@withContext DrxBootstrapResult(
        syncState = DrxControlSyncState.UNCONFIGURED,
        statusMessage = "Backend DRX Control belum dikonfigurasi. Menampilkan cache lokal.",
        announcements = cachedBefore,
      )
    }

    if (!isNetworkAvailable(context)) {
      return@withContext DrxBootstrapResult(
        syncState = DrxControlSyncState.OFFLINE_CACHED,
        statusMessage = "Offline — menampilkan pengumuman tersimpan (${cachedBefore.size}).",
        announcements = cachedBefore,
      )
    }

    return@withContext try {
      val bootstrapReq =
        Request.Builder()
          .url("$baseUrl/api/v1/control/bootstrap?versionCode=${BuildConfig.VERSION_CODE}")
          .get()
          .header("Accept", "application/json")
          .build()

      val bodyText =
        httpClient.newCall(bootstrapReq).execute().use { resp ->
          if (!resp.isSuccessful) {
            throw IllegalStateException("HTTP ${resp.code}")
          }
          resp.body?.string().orEmpty()
        }

      val root = JSONObject(bodyText)
      if (!root.optBoolean("ok", true)) {
        throw IllegalStateException(root.optString("error", "Backend error"))
      }

      val now = System.currentTimeMillis()
      val configObj = root.optJSONObject("config")
      val config =
        configObj?.let {
          RemoteControlConfig(
            maintenanceEnabled = it.optBoolean("maintenanceEnabled", false),
            maintenanceTitle = it.optString("maintenanceTitle", ""),
            maintenanceDescription = it.optString("maintenanceDescription", ""),
            estimatedCompletion = it.optString("estimatedCompletion", ""),
            latestVersionCode = it.optInt("latestVersionCode", BuildConfig.VERSION_CODE),
            latestVersionName = it.optString("latestVersionName", BuildConfig.VERSION_NAME),
            minimumSupportedVersion = it.optInt("minimumSupportedVersion", 1).coerceAtLeast(1),
            announcementEnabled = it.optBoolean("announcementEnabled", true),
            popupEnabled = it.optBoolean("popupEnabled", true),
            updatedAt = it.optLong("updatedAt", now),
          )
        }

      val latestUpdateObj = root.optJSONObject("latestUpdate")
      val latestUpdate =
        latestUpdateObj?.let {
          RemoteLatestUpdate(
            versionName = it.optString("versionName", ""),
            versionCode = it.optInt("versionCode", 0),
            downloadUrl = it.optString("downloadUrl", ""),
            releaseNotes = it.optString("releaseNotes", ""),
            checksumSha256 = it.optString("checksumSha256", ""),
            forceUpdate = it.optBoolean("forceUpdate", false),
            minimumSupportedVersion =
              it.optInt("minimumSupportedVersion", config?.minimumSupportedVersion ?: 1).coerceAtLeast(1),
            publishedAt = it.optLong("publishedAt", 0L),
          )
        }

      val announcementsJson = root.optJSONArray("announcements") ?: JSONArray()
      val parsedAnnouncements = parseAnnouncementsArray(announcementsJson, now)
      val existingIds = cachedBefore.mapTo(HashSet()) { it.id }
      val newlyAddedIds = parsedAnnouncements.map { it.id }.filter { it !in existingIds }

      repository.syncRemoteAnnouncementsPreservingFlags(parsedAnnouncements)

      if (config != null) {
        prefsStore.saveRemoteControlConfig(
          maintenanceEnabled = config.maintenanceEnabled,
          maintenanceTitle = config.maintenanceTitle,
          maintenanceDesc = config.maintenanceDescription,
          maintenanceEta = config.estimatedCompletion,
          announcementEnabled = config.announcementEnabled,
          popupEnabled = config.popupEnabled,
          minimumSupportedVersion =
            maxOf(config.minimumSupportedVersion, latestUpdate?.minimumSupportedVersion ?: 1),
          syncedAtMs = now,
        )
      }

      if (latestUpdate != null &&
        latestUpdate.versionCode > BuildConfig.VERSION_CODE &&
        latestUpdate.downloadUrl.isNotBlank()
      ) {
        val manifestAdapter =
          JSONObject().apply {
            put("appId", BuildConfig.APPLICATION_ID)
            put("versionName", latestUpdate.versionName)
            put("versionCode", latestUpdate.versionCode)
            put("downloadUrl", latestUpdate.downloadUrl)
            put("changelog", latestUpdate.releaseNotes)
            put("sha256", latestUpdate.checksumSha256)
            put("forceUpdate", latestUpdate.forceUpdate)
            put("minimumSupportedVersion", latestUpdate.minimumSupportedVersion)
            put("apkType", "release")
            put("minSdkVersion", 24)
          }
        prefsStore.saveCachedUpdateManifest(manifestAdapter.toString(), now)
      } else if (latestUpdate != null && latestUpdate.versionCode in 1..BuildConfig.VERSION_CODE) {
        prefsStore.clearStaleUpdateStateIfMatched(
          currentVersionCode = BuildConfig.VERSION_CODE,
          clearCachedManifest = true,
        )
      }

      // Best-effort anonymous installation registration
      runCatching {
        val installId = prefsStore.ensureInstallationId()
        registerDeviceInternal(
          baseUrl = baseUrl,
          installationId = installId,
          prefs = prefs,
        )
      }

      val refreshed = repository.getRemoteAnnouncementsSnapshot()
      DrxBootstrapResult(
        syncState = DrxControlSyncState.ONLINE,
        statusMessage = "Terhubung (${refreshed.size} pengumuman aktif).",
        config = config,
        latestUpdate = latestUpdate,
        announcements = refreshed,
        newlyAddedIds = newlyAddedIds,
      )
    } catch (t: Throwable) {
      val msg = t.message?.take(90) ?: "Sync failed"
      DrxBootstrapResult(
        syncState = if (cachedBefore.isNotEmpty()) DrxControlSyncState.OFFLINE_CACHED else DrxControlSyncState.ERROR,
        statusMessage = "Gagal sinkronisasi ($msg). Menggunakan cache lokal.",
        announcements = cachedBefore,
      )
    }
  }

  suspend fun recordAnnouncementView(prefs: DrxUserPrefs, announcementId: String) =
    withContext(Dispatchers.IO) {
      val baseUrl = resolveBaseUrl(prefs)
      if (baseUrl.isBlank() || announcementId.isBlank()) return@withContext
      runCatching {
        val req =
          Request.Builder()
            .url("$baseUrl/api/v1/announcements/${announcementId}/view")
            .post("{}".toRequestBody(jsonMediaType))
            .build()
        httpClient.newCall(req).execute().close()
      }
    }

  suspend fun submitFeedback(
    prefs: DrxUserPrefs,
    category: String,
    message: String,
  ): Result<String> = withContext(Dispatchers.IO) {
    val baseUrl = resolveBaseUrl(prefs)
    if (baseUrl.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Backend DRX Control belum dikonfigurasi."))
    }
    val cleanMsg = message.trim()
    if (cleanMsg.length < 3) {
      return@withContext Result.failure(IllegalArgumentException("Pesan feedback terlalu pendek."))
    }
    return@withContext try {
      val payload =
        JSONObject().apply {
          put("category", category.trim().ifBlank { "GENERAL" })
          put("message", cleanMsg)
          put("appVersion", BuildConfig.VERSION_NAME)
          put("source", "android")
        }
      val req =
        Request.Builder()
          .url("$baseUrl/api/v1/feedback")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .build()
      httpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          val err = runCatching { JSONObject(raw).optString("error") }.getOrNull().orEmpty()
          throw IllegalStateException(err.ifBlank { "HTTP ${resp.code}" })
        }
        Result.success("Feedback terkirim ke DRX Control Center.")
      }
    } catch (t: Throwable) {
      Result.failure(t)
    }
  }

  private fun registerDeviceInternal(
    baseUrl: String,
    installationId: String,
    prefs: DrxUserPrefs,
  ) {
    val payload =
      JSONObject().apply {
        put("installationId", installationId)
        put("appVersion", BuildConfig.VERSION_NAME)
        put("appVersionCode", BuildConfig.VERSION_CODE)
        put(
          "notificationPreferences",
          JSONObject().apply {
            put("announcementsEnabled", prefs.announcementsEnabled)
            put("soundEnabled", prefs.announcementSoundEnabled)
          },
        )
      }
    val req =
      Request.Builder()
        .url("$baseUrl/api/v1/devices/register")
        .post(payload.toString().toRequestBody(jsonMediaType))
        .build()
    httpClient.newCall(req).execute().close()
  }

  fun parseAnnouncementsArray(array: JSONArray, nowMs: Long = System.currentTimeMillis()): List<RemoteAnnouncementEntity> {
    val out = mutableListOf<RemoteAnnouncementEntity>()
    for (i in 0 until array.length()) {
      val obj = array.optJSONObject(i) ?: continue
      val id = obj.optString("id", "").trim()
      val title = obj.optString("title", "").trim()
      val description = obj.optString("description", "").trim()
      if (id.isBlank() || title.isBlank()) continue

      val rawImg = obj.optString("imageUrl", "").trim()
      val safeImg = if (isSafeHttpsImageUrl(rawImg)) rawImg else ""
      val rawBtnUrl = obj.optString("buttonUrl", "").trim()
      val safeBtnUrl = if (isSafeActionUrl(rawBtnUrl)) rawBtnUrl else ""

      out +=
        RemoteAnnouncementEntity(
          id = id,
          title = title,
          description = description,
          category = obj.optString("category", "GENERAL").trim().uppercase(),
          imageUrl = safeImg,
          buttonText = obj.optString("buttonText", "").trim(),
          buttonUrl = safeBtnUrl,
          priority = obj.optString("priority", "NORMAL").trim().uppercase(),
          targetVersion = obj.optString("targetVersion", "").trim(),
          targetAudience = obj.optString("targetAudience", "ALL").trim().uppercase(),
          showOnce = obj.optBoolean("showOnce", true),
          soundEnabled = obj.optBoolean("soundEnabled", false),
          enabled = obj.optBoolean("enabled", true),
          isPopup = obj.optBoolean("isPopup", false),
          publishDate = obj.optLong("publishDate", 0L),
          expirationDate = obj.optLong("expirationDate", 0L),
          publishedAt = obj.optLong("publishedAt", obj.optLong("createdAt", nowMs)),
          isRead = false,
          isDismissed = false,
          cachedAtMs = nowMs,
        )
    }
    return out
  }

  fun pickPopupCandidate(
    announcements: List<RemoteAnnouncementEntity>,
    prefs: DrxUserPrefs,
    nowMs: Long = System.currentTimeMillis(),
  ): RemoteAnnouncementEntity? {
    if (!prefs.remoteAnnouncementEnabled || !prefs.remotePopupEnabled) return null
    val active =
      announcements.filter { item ->
        item.enabled &&
          (item.publishDate == 0L || item.publishDate <= nowMs) &&
          (item.expirationDate == 0L || item.expirationDate > nowMs) &&
          !item.isDismissed &&
          !(item.showOnce && item.isRead)
      }
    if (active.isEmpty()) return null

    // Prioritize urgent/popup items first, then important/high, then latest unread
    val prioritized =
      active.sortedWith(
        compareByDescending<RemoteAnnouncementEntity> { it.isPopup }
          .thenByDescending { priorityRank(it.priority) }
          .thenByDescending { it.publishedAt }
      )
    val candidate = prioritized.firstOrNull() ?: return null

    // Avoid re-popping the exact same announcement within 4 hours unless URGENT
    val cooldownMs = if (candidate.priority == "URGENT") 30L * 60_000L else 4L * 3600_000L
    if (
      prefs.lastPopupAnnouncementId == candidate.id &&
      prefs.lastPopupShownAtMs > 0L &&
      (nowMs - prefs.lastPopupShownAtMs) < cooldownMs
    ) {
      return null
    }
    return candidate
  }

  private fun priorityRank(priority: String): Int =
    when (priority.uppercase()) {
      "URGENT" -> 4
      "HIGH" -> 3
      "NORMAL" -> 2
      "LOW" -> 1
      else -> 2
    }

  private val aiHttpClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(60, TimeUnit.SECONDS)
      .writeTimeout(15, TimeUnit.SECONDS)
      .build()
  }

  data class BackendAiStatusResult(
    val available: Boolean = false,
    val configured: Boolean = false,
    val chatModel: String = "",
    val imageModel: String = "",
    val message: String = "",
  )

  data class BackendAiChatResult(
    val text: String,
    val modelUsed: String,
  )

  data class BackendAiImageResult(
    val bytes: ByteArray,
    val mimeType: String,
    val modelUsed: String,
  )

  suspend fun fetchAiStatus(prefs: DrxUserPrefs): BackendAiStatusResult = withContext(Dispatchers.IO) {
    val baseUrl = resolveBaseUrl(prefs)
    if (baseUrl.isBlank()) {
      return@withContext BackendAiStatusResult(
        available = false,
        configured = false,
        message = "Control backend not configured; using Firebase AI Logic.",
      )
    }
    return@withContext runCatching {
      val req =
        Request.Builder()
          .url("$baseUrl/api/v1/ai/status")
          .get()
          .header("Accept", "application/json")
          .build()
      aiHttpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        if (!resp.isSuccessful) {
          throw IllegalStateException("HTTP ${resp.code}")
        }
        val obj = JSONObject(raw)
        BackendAiStatusResult(
          available = true,
          configured = obj.optBoolean("configured", false),
          chatModel = obj.optString("chatModel", ""),
          imageModel = obj.optString("imageModel", ""),
          message = obj.optString("message", ""),
        )
      }
    }.getOrElse { err ->
      BackendAiStatusResult(
        available = false,
        configured = false,
        message = err.message ?: "Backend AI status unavailable",
      )
    }
  }

  suspend fun sendBackendAiChat(
    prefs: DrxUserPrefs,
    history: List<Pair<String, String>>,
    prompt: String,
    telemetryContext: String? = null,
  ): Result<BackendAiChatResult> = withContext(Dispatchers.IO) {
    val baseUrl = resolveBaseUrl(prefs)
    if (baseUrl.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
    }
    return@withContext runCatching {
      val historyArray = JSONArray()
      history.takeLast(12).forEach { (role, text) ->
        if (text.isNotBlank()) {
          historyArray.put(
            JSONObject().apply {
              put("role", if (role == "model") "model" else "user")
              put("text", text)
            }
          )
        }
      }
      val payload =
        JSONObject().apply {
          put("prompt", prompt)
          put("history", historyArray)
          if (!telemetryContext.isNullOrBlank()) {
            put("telemetryContext", telemetryContext)
          }
        }
      val req =
        Request.Builder()
          .url("$baseUrl/api/v1/ai/chat")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .header("Accept", "application/json")
          .build()
      aiHttpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        val obj = runCatching { JSONObject(raw) }.getOrNull()
        if (!resp.isSuccessful || obj?.optBoolean("ok", true) == false) {
          val errMsg = obj?.optString("error").orEmpty().ifBlank { "Backend AI HTTP ${resp.code}" }
          throw IllegalStateException(errMsg)
        }
        val reply = obj?.optString("text", "").orEmpty().trim()
        if (reply.isBlank()) {
          throw IllegalStateException("Backend AI returned an empty response.")
        }
        BackendAiChatResult(
          text = reply,
          modelUsed = obj?.optString("modelUsed", "").orEmpty().ifBlank { "backend-gemini" },
        )
      }
    }
  }

  suspend fun generateBackendAiImage(
    prefs: DrxUserPrefs,
    prompt: String,
    aspectRatio: com.example.data.model.AiStudioAspectRatio,
    resolution: com.example.data.model.AiStudioResolution,
    referenceBitmap: android.graphics.Bitmap? = null,
  ): Result<BackendAiImageResult> = withContext(Dispatchers.IO) {
    val baseUrl = resolveBaseUrl(prefs)
    if (baseUrl.isBlank()) {
      return@withContext Result.failure(IllegalStateException("Backend URL not configured."))
    }
    return@withContext runCatching {
      val payload =
        JSONObject().apply {
          put("prompt", prompt)
          put("aspectRatio", aspectRatio.apiValue)
          put("resolution", resolution.apiValue)
          if (referenceBitmap != null) {
            val scaled = scaleBitmapForAiUpload(referenceBitmap, 1024)
            val baos = java.io.ByteArrayOutputStream()
            scaled.compress(android.graphics.Bitmap.CompressFormat.JPEG, 86, baos)
            val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
            put("referenceImageBase64", b64)
            put("referenceMimeType", "image/jpeg")
          }
        }
      val req =
        Request.Builder()
          .url("$baseUrl/api/v1/ai/image")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .header("Accept", "application/json")
          .build()
      aiHttpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        val obj = runCatching { JSONObject(raw) }.getOrNull()
        if (!resp.isSuccessful || obj?.optBoolean("ok", true) == false) {
          val errMsg = obj?.optString("error").orEmpty().ifBlank { "Backend Image HTTP ${resp.code}" }
          throw IllegalStateException(errMsg)
        }
        val b64 = obj?.optString("imageBase64", "").orEmpty()
        if (b64.isBlank()) {
          throw IllegalStateException("Backend AI did not return image bytes.")
        }
        val bytes = android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        BackendAiImageResult(
          bytes = bytes,
          mimeType = obj?.optString("mimeType", "image/png").orEmpty(),
          modelUsed = obj?.optString("modelUsed", "").orEmpty().ifBlank { "gemini-nano-banana-2.1" },
        )
      }
    }
  }

  data class BackendEntitlementResolution(
    val userId: String,
    val role: String,
    val specialPolicyRestricted: Boolean,
    val tier: String,
    val premiumUnlocked: Boolean,
    val permanent: Boolean,
    val unlockSource: String,
    val reason: String,
  )

  suspend fun resolveBackendEntitlement(
    prefs: DrxUserPrefs,
    userId: String,
  ): BackendEntitlementResolution? = withContext(Dispatchers.IO) {
    val cleanUid = userId.trim()
    val baseUrl = resolveBaseUrl(prefs)
    if (cleanUid.isBlank() || baseUrl.isBlank()) return@withContext null
    runCatching<BackendEntitlementResolution?> {
      val payload = JSONObject().put("userId", cleanUid)
      val req =
        Request.Builder()
          .url("$baseUrl/api/v1/entitlements/resolve")
          .post(payload.toString().toRequestBody(jsonMediaType))
          .header("Accept", "application/json")
          .build()
      httpClient.newCall(req).execute().use { resp ->
        val raw = resp.body?.string().orEmpty()
        val obj = runCatching { JSONObject(raw) }.getOrNull() ?: return@use null
        if (!resp.isSuccessful || !obj.optBoolean("ok", false)) return@use null
        BackendEntitlementResolution(
          userId = obj.optString("userId", cleanUid),
          role = obj.optString("role", "FREE"),
          specialPolicyRestricted = obj.optBoolean("specialPolicyRestricted", false),
          tier = obj.optString("tier", "FREE"),
          premiumUnlocked = obj.optBoolean("premiumUnlocked", false),
          permanent = obj.optBoolean("permanent", false),
          unlockSource = obj.optString("unlockSource", "NONE"),
          reason = obj.optString("reason", ""),
        )
      }
    }.getOrNull()
  }

  private fun scaleBitmapForAiUpload(source: android.graphics.Bitmap, maxSide: Int): android.graphics.Bitmap {
    val w = source.width
    val h = source.height
    if (w <= maxSide && h <= maxSide) return source
    val scale = maxSide.toFloat() / maxOf(w, h).toFloat()
    val targetW = (w * scale).toInt().coerceAtLeast(64)
    val targetH = (h * scale).toInt().coerceAtLeast(64)
    return android.graphics.Bitmap.createScaledBitmap(source, targetW, targetH, true)
  }
}
