package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.json.JSONObject
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory

data class SocialPlatformStatus(
  val platformKey: String,
  val displayMetric: String?, // Null means Data Unavailable / API Access Required (never fabricated)
  val isReachable: Boolean,
  val profileDisplayName: String? = null,
  val note: String? = null,
  val isCachedFallback: Boolean = false,
  val sourceBadge: String = if (displayMetric != null) "LIVE" else "UNAVAILABLE",
  val viewCountText: String? = null,
  val videoCountText: String? = null,
  val likesCountText: String? = null,
  val errorCode: Int? = null,
)

sealed class SocialStatsState {
  data class Loading(val lastUpdatedMs: Long? = null) : SocialStatsState()

  data class Loaded(
    val youtubeSubscribers: SocialPlatformStatus,
    val tiktokFollowers: SocialPlatformStatus,
    val supporterProfile: SocialPlatformStatus,
    val lastUpdatedMs: Long,
    val isUsingCache: Boolean = false,
  ) : SocialStatsState()

  data class Error(
    val message: String,
    val lastUpdatedMs: Long?,
  ) : SocialStatsState()
}

object SocialLinks {
  const val YOUTUBE_NAME = "DerreXSA"
  const val YOUTUBE_HANDLE = "@DerreXSA"
  const val YOUTUBE_URL = "https://www.youtube.com/@DerreXSA"

  const val TIKTOK_USERNAME = "@ahmdmlyadi_"
  const val TIKTOK_URL = "https://www.tiktok.com/@ahmdmlyadi_"

  const val WHATSAPP_NAME = "DRX Official Channel"
  const val WHATSAPP_URL = "https://whatsapp.com/channel/0029Vb9MpkcBFLgMrfQwpm0R"

  const val SUPPORTER_NAME = "NANAY"
  const val SUPPORTER_TIKTOK = "@naila27302"
  const val SUPPORTER_URL = "https://www.tiktok.com/@naila27302"
}

interface TikTokMetricsAdapter {
  suspend fun fetchCreatorFollowers(username: String, profileUrl: String): SocialPlatformStatus
}

class DefaultTikTokMetricsAdapter(
  private val reachabilityProbe: (String, String) -> Boolean,
) : TikTokMetricsAdapter {
  override suspend fun fetchCreatorFollowers(username: String, profileUrl: String): SocialPlatformStatus {
    // Official TikTok Research/Display API requires approved authorization; never scrape HTML.
    val reachable = reachabilityProbe("tiktok", profileUrl)
    return SocialPlatformStatus(
      platformKey = "tiktok",
      displayMetric = null,
      isReachable = reachable,
      profileDisplayName = username,
      note = "Official TikTok API access unavailable",
      isCachedFallback = false,
      sourceBadge = "UNAVAILABLE",
    )
  }
}

object YouTubeMetricsParser {
  fun parseChannelApiResponse(rawJson: String): SocialPlatformStatus {
    val root = JSONObject(rawJson)
    val items = root.optJSONArray("items")
    if (items == null || items.length() == 0) {
      return SocialPlatformStatus(
        platformKey = "youtube",
        displayMetric = null,
        isReachable = true,
        profileDisplayName = SocialLinks.YOUTUBE_NAME,
        note = "Channel not found in YouTube API response",
        sourceBadge = "UNAVAILABLE",
      )
    }
    val item = items.getJSONObject(0)
    val snippet = item.optJSONObject("snippet")
    val stats = item.optJSONObject("statistics")
    val title = snippet?.optString("title", "")?.takeIf { it.isNotBlank() } ?: SocialLinks.YOUTUBE_NAME
    val hidden = stats?.optBoolean("hiddenSubscriberCount", false) ?: false
    val rawSubs = stats?.optString("subscriberCount", "")?.trim().orEmpty()
    val formatted =
      if (hidden || rawSubs.isEmpty()) null
      else rawSubs.toLongOrNull()?.let { formatCompactCount(it) }
    val viewsFormatted = stats?.optString("viewCount", "")?.trim()?.toLongOrNull()?.let { formatCompactCount(it) }
    val videosFormatted = stats?.optString("videoCount", "")?.trim()?.toLongOrNull()?.let { formatCompactCount(it) }

    return SocialPlatformStatus(
      platformKey = "youtube",
      displayMetric = formatted,
      isReachable = true,
      profileDisplayName = title,
      note =
        when {
          hidden -> "Subscriber count hidden by creator"
          formatted != null -> "Live via YouTube Data API v3"
          else -> "Subscriber count unavailable"
        },
      isCachedFallback = false,
      sourceBadge = if (formatted != null) "LIVE" else "UNAVAILABLE",
      viewCountText = viewsFormatted,
      videoCountText = videosFormatted,
    )
  }

  fun fromRetrofitResponse(response: YouTubeChannelsResponse?): SocialPlatformStatus {
    val item = response?.items?.firstOrNull()
    if (item == null) {
      return SocialPlatformStatus(
        platformKey = "youtube",
        displayMetric = null,
        isReachable = true,
        profileDisplayName = SocialLinks.YOUTUBE_NAME,
        note = "Channel not found in YouTube API response",
        sourceBadge = "UNAVAILABLE",
      )
    }
    val title = item.snippet?.title?.takeIf { it.isNotBlank() } ?: SocialLinks.YOUTUBE_NAME
    val hidden = item.statistics?.hiddenSubscriberCount == true
    val rawSubs = item.statistics?.subscriberCount?.trim().orEmpty()
    val formatted =
      if (hidden || rawSubs.isEmpty()) null
      else rawSubs.toLongOrNull()?.let { formatCompactCount(it) }
    val viewsFormatted = item.statistics?.viewCount?.trim()?.toLongOrNull()?.let { formatCompactCount(it) }
    val videosFormatted = item.statistics?.videoCount?.trim()?.toLongOrNull()?.let { formatCompactCount(it) }

    return SocialPlatformStatus(
      platformKey = "youtube",
      displayMetric = formatted,
      isReachable = true,
      profileDisplayName = title,
      note =
        when {
          hidden -> "Subscriber count hidden by creator"
          formatted != null -> "Live via YouTube Data API v3"
          else -> "Subscriber count unavailable"
        },
      isCachedFallback = false,
      sourceBadge = if (formatted != null) "LIVE" else "UNAVAILABLE",
      viewCountText = viewsFormatted,
      videoCountText = videosFormatted,
    )
  }

  fun formatCompactCount(count: Long): String {
    return when {
      count >= 1_000_000L -> String.format(Locale.US, "%.2fM", count / 1_000_000.0).replace(".00M", "M")
      count >= 1_000L -> String.format(Locale.US, "%.1fK", count / 1_000.0).replace(".0K", "K")
      else -> count.toString()
    }
  }
}

class SocialMetricsRepository(
  private val context: Context,
  private val youtubeApiKey: String = BuildConfig.YOUTUBE_API_KEY,
  private val youtubeChannelId: String = BuildConfig.YOUTUBE_CHANNEL_ID,
  private val tiktokAccessToken: String = BuildConfig.TIKTOK_RESEARCH_ACCESS_TOKEN,
  private val proxyBaseUrl: String = BuildConfig.SOCIAL_PROXY_BASE_URL,
  private val youtubeBaseUrl: String = "https://www.googleapis.com/",
  private val tiktokBaseUrl: String = "https://open.tiktokapis.com/",
  private val tiktokAdapter: TikTokMetricsAdapter? = null,
  private val tiktokClientKey: String = BuildConfig.TIKTOK_CLIENT_KEY,
  private val tiktokClientSecret: String = BuildConfig.TIKTOK_CLIENT_SECRET,
) {

  @Volatile private var cachedTikTokBearer: String? = null
  @Volatile private var cachedTikTokBearerExpiresAtMs: Long = 0L

  private val moshi: Moshi by lazy {
    Moshi.Builder()
      .addLast(KotlinJsonAdapterFactory())
      .build()
  }

  private val okHttpClient: OkHttpClient by lazy {
    val logging =
      HttpLoggingInterceptor().apply {
        // Never log full URLs or query strings that could contain API keys
        level = HttpLoggingInterceptor.Level.NONE
        redactHeader("Authorization")
      }
    OkHttpClient.Builder()
      .connectTimeout(7, TimeUnit.SECONDS)
      .readTimeout(7, TimeUnit.SECONDS)
      .writeTimeout(7, TimeUnit.SECONDS)
      .addInterceptor(logging)
      .build()
  }

  private val youtubeService: YouTubeDataApiService by lazy {
    Retrofit.Builder()
      .baseUrl(ensureTrailingSlash(youtubeBaseUrl))
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(YouTubeDataApiService::class.java)
  }

  private val tiktokService: TikTokResearchApiService by lazy {
    Retrofit.Builder()
      .baseUrl(ensureTrailingSlash(tiktokBaseUrl))
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(TikTokResearchApiService::class.java)
  }

  private fun createProxyService(baseUrl: String): SocialProxyApiService {
    return Retrofit.Builder()
      .baseUrl(ensureTrailingSlash(baseUrl))
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(SocialProxyApiService::class.java)
  }

  private fun ensureTrailingSlash(url: String): String {
    val trimmed = url.trim()
    return if (trimmed.endsWith("/")) trimmed else "$trimmed/"
  }

  fun isNetworkAvailable(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  suspend fun fetchSocialMetrics(skipConnectivityCheck: Boolean = false): SocialStatsState =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      if (!skipConnectivityCheck && !isNetworkAvailable()) {
        return@withContext SocialStatsState.Error(
          message = "No active internet connection",
          lastUpdatedMs = now,
        )
      }

      val cleanProxy = proxyBaseUrl.trim()
      if (isAllowedProxyUrl(cleanProxy)) {
        val proxyState = fetchFromSecureProxy(cleanProxy, now)
        if (proxyState != null) {
          return@withContext proxyState
        }
      }

      try {
        val ytDeferred = async { fetchYouTubeMetrics() }
        val ttDeferred = async { fetchCreatorTikTokMetrics() }
        val supDeferred = async { fetchSupporterProfileMetrics() }

        val yt = ytDeferred.await()
        val tt = ttDeferred.await()
        val sup = supDeferred.await()

        if (!yt.isReachable && !tt.isReachable && !sup.isReachable) {
          SocialStatsState.Error(
            message = "Unable to reach social endpoints",
            lastUpdatedMs = now,
          )
        } else {
          SocialStatsState.Loaded(
            youtubeSubscribers = yt,
            tiktokFollowers = tt,
            supporterProfile = sup,
            lastUpdatedMs = now,
            isUsingCache = false,
          )
        }
      } catch (t: Throwable) {
        SocialStatsState.Error(
          message = t.message ?: "Network error",
          lastUpdatedMs = now,
        )
      }
    }

  private suspend fun fetchFromSecureProxy(baseUrl: String, now: Long): SocialStatsState.Loaded? {
    return try {
      val resp = createProxyService(baseUrl).getSocialCounters()
      val body = resp.body()
      if (!resp.isSuccessful || body == null) return null

      val ytSubs =
        if (body.youtubeHidden == true) null
        else body.youtubeSubscriberCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val ytViews = body.youtubeViewCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val ytVideos = body.youtubeVideoCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val ytStatus =
        SocialPlatformStatus(
          platformKey = "youtube",
          displayMetric = ytSubs,
          isReachable = true,
          profileDisplayName = body.youtubeTitle?.takeIf { it.isNotBlank() } ?: SocialLinks.YOUTUBE_NAME,
          note =
            when {
              body.youtubeHidden == true -> "Subscriber count hidden by creator"
              ytSubs != null -> "Live via DRX Social Proxy"
              else -> "YouTube Data API v3 unavailable"
            },
          sourceBadge = if (ytSubs != null) "LIVE" else "UNAVAILABLE",
          viewCountText = ytViews,
          videoCountText = ytVideos,
        )

      val ttMetric = body.tiktokCreatorFollowerCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val ttLikes = body.tiktokCreatorLikesCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val ttStatus =
        SocialPlatformStatus(
          platformKey = "tiktok",
          displayMetric = ttMetric,
          isReachable = true,
          profileDisplayName = body.tiktokCreatorDisplayName?.takeIf { it.isNotBlank() } ?: SocialLinks.TIKTOK_USERNAME,
          note =
            body.tiktokCreatorNote?.takeIf { it.isNotBlank() }
              ?: if (ttMetric != null) "Live via DRX Social Proxy" else "API Access Required",
          sourceBadge = if (ttMetric != null) "LIVE" else "API ACCESS",
          likesCountText = ttLikes,
        )

      val supMetric = body.tiktokSupporterFollowerCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val supLikes = body.tiktokSupporterLikesCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
      val supStatus =
        SocialPlatformStatus(
          platformKey = "supporter",
          displayMetric = supMetric,
          isReachable = true,
          profileDisplayName = SocialLinks.SUPPORTER_NAME, // Locked read-only name NANAY
          note =
            body.tiktokSupporterNote?.takeIf { it.isNotBlank() }
              ?: if (supMetric != null) "Live TikTok follower count" else "API Access Required",
          sourceBadge = if (supMetric != null) "LIVE" else "API ACCESS",
          likesCountText = supLikes,
        )

      SocialStatsState.Loaded(
        youtubeSubscribers = ytStatus,
        tiktokFollowers = ttStatus,
        supporterProfile = supStatus,
        lastUpdatedMs = body.updatedAtMs ?: now,
        isUsingCache = false,
      )
    } catch (_: Throwable) {
      null
    }
  }

  private suspend fun fetchYouTubeMetrics(): SocialPlatformStatus {
    val key = youtubeApiKey.trim()
    if (key.isEmpty()) {
      val reachable = probeReachable(SocialLinks.YOUTUBE_URL)
      return SocialPlatformStatus(
        platformKey = "youtube",
        displayMetric = null,
        isReachable = reachable,
        profileDisplayName = SocialLinks.YOUTUBE_NAME,
        note = "API Key Not Configured",
        isCachedFallback = false,
        sourceBadge = "KEY MISSING",
      )
    }

    return try {
      val (channelId, handle) = resolveYouTubeQueryTarget(youtubeChannelId)
      var response =
        youtubeService.getChannelStats(
          part = "snippet,statistics",
          channelId = channelId,
          forHandle = handle,
          apiKey = key,
        )
      if (response.isSuccessful && response.body()?.items.isNullOrEmpty()) {
        val fallbackHandle = SocialLinks.YOUTUBE_HANDLE.removePrefix("@")
        if (handle != fallbackHandle) {
          response =
            youtubeService.getChannelStats(
              part = "snippet,statistics",
              channelId = null,
              forHandle = fallbackHandle,
              apiKey = key,
            )
        }
        if (response.isSuccessful && response.body()?.items.isNullOrEmpty() && channelId != DEFAULT_YOUTUBE_CHANNEL_ID) {
          response =
            youtubeService.getChannelStats(
              part = "snippet,statistics",
              channelId = DEFAULT_YOUTUBE_CHANNEL_ID,
              forHandle = null,
              apiKey = key,
            )
        }
      }
      if (response.isSuccessful) {
        YouTubeMetricsParser.fromRetrofitResponse(response.body())
      } else {
        val code = response.code()
        val msg =
          when (code) {
            400 -> "Invalid YouTube API parameters"
            403 -> "YouTube API quota or key restriction (HTTP 403)"
            else -> "YouTube API HTTP $code"
          }
        SocialPlatformStatus(
          platformKey = "youtube",
          displayMetric = null,
          isReachable = true,
          profileDisplayName = SocialLinks.YOUTUBE_NAME,
          note = msg,
          sourceBadge = "UNAVAILABLE",
          errorCode = code,
        )
      }
    } catch (_: Throwable) {
      SocialPlatformStatus(
        platformKey = "youtube",
        displayMetric = null,
        isReachable = false,
        profileDisplayName = SocialLinks.YOUTUBE_NAME,
        note = "YouTube API request failed",
        sourceBadge = "UNAVAILABLE",
      )
    }
  }

  companion object {
    const val DEFAULT_YOUTUBE_CHANNEL_ID = "UC_SpQ8wUthJ-pGAx0mbjItw"

    fun isAllowedProxyUrl(rawUrl: String): Boolean {
      val trimmed = rawUrl.trim()
      if (trimmed.isBlank()) return false
      val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return false
      val scheme = uri.scheme?.lowercase(Locale.US).orEmpty()
      val host = uri.host?.lowercase(Locale.US).orEmpty()
      if (host.isBlank()) return false
      return when (scheme) {
        "https" -> true
        "http" -> host == "127.0.0.1" || host == "localhost" || host == "10.0.2.2"
        else -> false
      }
    }

    fun resolveYouTubeQueryTarget(rawChannelInput: String): Pair<String?, String?> {
      val trimmed = rawChannelInput.trim()
      if (trimmed.isEmpty()) {
        return null to SocialLinks.YOUTUBE_HANDLE.removePrefix("@")
      }
      val afterChannelPath =
        if (trimmed.contains("/channel/", ignoreCase = true)) {
          trimmed.substringAfter("/channel/").substringBefore("/").substringBefore("?").trim()
        } else {
          trimmed
        }
      if (afterChannelPath.startsWith("UC") && afterChannelPath.length >= 20 && !afterChannelPath.contains(" ")) {
        return afterChannelPath to null
      }
      val handle =
        when {
          trimmed.contains("/@") -> trimmed.substringAfter("/@").substringBefore("/").substringBefore("?").trim()
          trimmed.startsWith("@") -> trimmed.removePrefix("@").substringBefore("/").substringBefore("?").trim()
          else -> trimmed.removePrefix("@")
        }.ifEmpty { SocialLinks.YOUTUBE_HANDLE.removePrefix("@") }
      return null to handle
    }
  }

  private suspend fun fetchCreatorTikTokMetrics(): SocialPlatformStatus {
    tiktokAdapter?.let {
      return it.fetchCreatorFollowers(SocialLinks.TIKTOK_USERNAME, SocialLinks.TIKTOK_URL)
    }
    return queryTikTokResearchUser(
      platformKey = "tiktok",
      handle = SocialLinks.TIKTOK_USERNAME,
      displayNameFallback = SocialLinks.TIKTOK_USERNAME,
      profileUrl = SocialLinks.TIKTOK_URL,
    )
  }

  private suspend fun fetchSupporterProfileMetrics(): SocialPlatformStatus {
    return queryTikTokResearchUser(
      platformKey = "supporter",
      handle = SocialLinks.SUPPORTER_TIKTOK,
      displayNameFallback = SocialLinks.SUPPORTER_NAME,
      profileUrl = SocialLinks.SUPPORTER_URL,
      lockDisplayName = true,
    )
  }

  private suspend fun resolveTikTokBearerToken(): String? {
    val staticToken = tiktokAccessToken.trim()
    if (staticToken.isNotEmpty()) {
      return if (staticToken.startsWith("Bearer ", ignoreCase = true)) staticToken else "Bearer $staticToken"
    }
    val now = System.currentTimeMillis()
    val cached = cachedTikTokBearer
    if (!cached.isNullOrBlank() && now < cachedTikTokBearerExpiresAtMs - 30_000L) {
      return cached
    }
    val cKey = tiktokClientKey.trim()
    val cSec = tiktokClientSecret.trim()
    if (cKey.isEmpty() || cSec.isEmpty()) return null
    return try {
      val tokenResp = tiktokService.fetchClientCredentialsToken(clientKey = cKey, clientSecret = cSec)
      val body = tokenResp.body()
      val rawTok = body?.accessToken?.trim()
      if (tokenResp.isSuccessful && !rawTok.isNullOrEmpty()) {
        val bearer = "Bearer $rawTok"
        val ttlMs = ((body.expiresIn ?: 7200L).coerceAtLeast(60L)) * 1000L
        cachedTikTokBearer = bearer
        cachedTikTokBearerExpiresAtMs = now + ttlMs
        bearer
      } else {
        null
      }
    } catch (_: Throwable) {
      null
    }
  }

  private suspend fun queryTikTokResearchUser(
    platformKey: String,
    handle: String,
    displayNameFallback: String,
    profileUrl: String,
    lockDisplayName: Boolean = false,
  ): SocialPlatformStatus {
    val bearer = resolveTikTokBearerToken()
    if (bearer.isNullOrEmpty()) {
      val reachable = probeReachable(profileUrl)
      return SocialPlatformStatus(
        platformKey = platformKey,
        displayMetric = null,
        isReachable = reachable,
        profileDisplayName = displayNameFallback,
        note = "API Access Required",
        isCachedFallback = false,
        sourceBadge = "API ACCESS",
      )
    }

    val cleanUsername = handle.removePrefix("@").trim()
    return try {
      val response =
        tiktokService.queryUserInfo(
          authorization = bearer,
          request = TikTokResearchUserInfoRequest(username = cleanUsername),
        )
      val code = response.code()
      if (response.isSuccessful) {
        val body = response.body()
        val data = body?.data
        val errCode = body?.error?.code
        if (data?.followerCount != null) {
          val followerText = YouTubeMetricsParser.formatCompactCount(data.followerCount)
          val likesText = data.likesCount?.let { YouTubeMetricsParser.formatCompactCount(it) }
          val resolvedName =
            if (lockDisplayName) displayNameFallback
            else data.displayName?.takeIf { it.isNotBlank() } ?: displayNameFallback
          SocialPlatformStatus(
            platformKey = platformKey,
            displayMetric = followerText,
            isReachable = true,
            profileDisplayName = resolvedName,
            note = "Live via TikTok Research API",
            isCachedFallback = false,
            sourceBadge = "LIVE",
            likesCountText = likesText,
            videoCountText = data.videoCount?.let { YouTubeMetricsParser.formatCompactCount(it) },
          )
        } else {
          SocialPlatformStatus(
            platformKey = platformKey,
            displayMetric = null,
            isReachable = true,
            profileDisplayName = displayNameFallback,
            note =
              body?.error?.message?.takeIf { it.isNotBlank() && errCode != "ok" }
                ?: "API Access Required",
            isCachedFallback = false,
            sourceBadge = "API ACCESS",
          )
        }
      } else {
        val noteMsg =
          when (code) {
            401, 403 -> "API Access Required (HTTP $code)"
            429 -> "TikTok API Rate Limited (HTTP 429)"
            else -> "TikTok Research API HTTP $code"
          }
        SocialPlatformStatus(
          platformKey = platformKey,
          displayMetric = null,
          isReachable = true,
          profileDisplayName = displayNameFallback,
          note = noteMsg,
          isCachedFallback = false,
          sourceBadge = "API ACCESS",
          errorCode = code,
        )
      }
    } catch (_: Throwable) {
      SocialPlatformStatus(
        platformKey = platformKey,
        displayMetric = null,
        isReachable = false,
        profileDisplayName = displayNameFallback,
        note = "TikTok API request failed",
        isCachedFallback = false,
        sourceBadge = "UNAVAILABLE",
      )
    }
  }

  private fun probeReachable(urlStr: String): Boolean {
    var conn: HttpURLConnection? = null
    return try {
      conn =
        (URL(urlStr).openConnection() as HttpURLConnection).apply {
          requestMethod = "HEAD"
          connectTimeout = 4500
          readTimeout = 4500
          instanceFollowRedirects = true
          setRequestProperty("User-Agent", "DRX-GameTurboPro/${BuildConfig.VERSION_NAME} Android")
        }
      conn.responseCode in 200..399
    } catch (_: Throwable) {
      false
    } finally {
      runCatching { conn?.disconnect() }
    }
  }
}
