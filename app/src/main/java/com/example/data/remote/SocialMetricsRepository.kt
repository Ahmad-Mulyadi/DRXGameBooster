package com.example.data.remote

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.example.BuildConfig
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class SocialPlatformStatus(
  val platformKey: String,
  val displayMetric: String?, // Null means Data Unavailable / N/A (never fabricated)
  val isReachable: Boolean,
  val profileDisplayName: String? = null,
  val note: String? = null,
  val isCachedFallback: Boolean = false,
  val sourceBadge: String = if (displayMetric != null) "LIVE" else "UNAVAILABLE",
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
    // Official TikTok Display API requires user OAuth / partner credentials; never scrape HTML.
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
  private val tiktokAdapter: TikTokMetricsAdapter? = null,
) {

  fun isNetworkAvailable(): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
  }

  suspend fun fetchSocialMetrics(): SocialStatsState =
    withContext(Dispatchers.IO) {
      val now = System.currentTimeMillis()
      if (!isNetworkAvailable()) {
        return@withContext SocialStatsState.Error(
          message = "No active internet connection",
          lastUpdatedMs = now,
        )
      }

      try {
        val ttClient = tiktokAdapter ?: DefaultTikTokMetricsAdapter { _, url -> probeReachable(url) }
        val ytDeferred = async { fetchYouTubeMetrics() }
        val ttDeferred = async { ttClient.fetchCreatorFollowers(SocialLinks.TIKTOK_USERNAME, SocialLinks.TIKTOK_URL) }
        val supDeferred = async { querySupporterProfile() }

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

  private fun fetchYouTubeMetrics(): SocialPlatformStatus {
    val key = youtubeApiKey.trim()
    if (key.isEmpty()) {
      val reachable = probeReachable(SocialLinks.YOUTUBE_URL)
      return SocialPlatformStatus(
        platformKey = "youtube",
        displayMetric = null,
        isReachable = reachable,
        profileDisplayName = SocialLinks.YOUTUBE_NAME,
        note = "YouTube Data API v3 key not configured",
        isCachedFallback = false,
        sourceBadge = "UNAVAILABLE",
      )
    }

    val queryParam =
      if (youtubeChannelId.trim().isNotEmpty()) {
        "id=${URLEncoder.encode(youtubeChannelId.trim(), "UTF-8")}"
      } else {
        val handle = SocialLinks.YOUTUBE_HANDLE.removePrefix("@")
        "forHandle=${URLEncoder.encode(handle, "UTF-8")}"
      }
    val apiUrl =
      "https://www.googleapis.com/youtube/v3/channels?part=snippet,statistics&$queryParam&key=${URLEncoder.encode(key, "UTF-8")}"

    var conn: HttpURLConnection? = null
    return try {
      conn =
        (URL(apiUrl).openConnection() as HttpURLConnection).apply {
          requestMethod = "GET"
          connectTimeout = 6000
          readTimeout = 6000
          setRequestProperty("Accept", "application/json")
        }
      val code = conn.responseCode
      if (code in 200..299) {
        val body = conn.inputStream.bufferedReader().use { it.readText() }
        YouTubeMetricsParser.parseChannelApiResponse(body)
      } else {
        SocialPlatformStatus(
          platformKey = "youtube",
          displayMetric = null,
          isReachable = false,
          profileDisplayName = SocialLinks.YOUTUBE_NAME,
          note = "YouTube API HTTP $code",
          sourceBadge = "UNAVAILABLE",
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
    } finally {
      runCatching { conn?.disconnect() }
    }
  }

  private fun querySupporterProfile(): SocialPlatformStatus {
    val reachable = probeReachable(SocialLinks.SUPPORTER_URL)
    return SocialPlatformStatus(
      platformKey = "supporter",
      displayMetric = null,
      isReachable = reachable,
      profileDisplayName = SocialLinks.SUPPORTER_NAME,
      note = "Official DRX Supporter",
      isCachedFallback = false,
      sourceBadge = "VERIFIED",
    )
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
          setRequestProperty("User-Agent", "DRX-GameTurboPro/1.30 Android")
        }
      conn.responseCode in 200..399
    } catch (_: Throwable) {
      false
    } finally {
      runCatching { conn?.disconnect() }
    }
  }
}
