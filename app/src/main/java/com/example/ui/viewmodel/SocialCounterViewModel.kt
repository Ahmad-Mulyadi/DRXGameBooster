package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.SocialLinks
import com.example.data.remote.SocialMetricsRepository
import com.example.data.remote.SocialPlatformStatus
import com.example.data.remote.SocialStatsState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SocialCounterViewModel @JvmOverloads constructor(
  application: Application,
  private val repository: SocialMetricsRepository = SocialMetricsRepository(application.applicationContext),
  private val prefs: DrxPreferences = DrxPreferences(application.applicationContext),
) : AndroidViewModel(application) {

  private val _socialStats = MutableStateFlow<SocialStatsState>(SocialStatsState.Loading())
  val socialStats: StateFlow<SocialStatsState> = _socialStats.asStateFlow()

  @Volatile private var lastRefreshFinishedAtMs: Long = 0L

  init {
    viewModelScope.launch {
      val cached = runCatching { prefs.prefsFlow.first() }.getOrNull()
      if (cached != null) {
        buildCachedLoadedState(cached)?.let { _socialStats.value = it }
      }
      refreshSocialStats(forceRefresh = true)
    }
  }

  fun refreshSocialStats(forceRefresh: Boolean = true) {
    val now = System.currentTimeMillis()
    if (!forceRefresh && lastRefreshFinishedAtMs > 0L && (now - lastRefreshFinishedAtMs) < 60_000L && _socialStats.value is SocialStatsState.Loaded) {
      return
    }

    val prevUpdated =
      when (val cur = _socialStats.value) {
        is SocialStatsState.Loaded -> cur.lastUpdatedMs
        is SocialStatsState.Error -> cur.lastUpdatedMs
        is SocialStatsState.Loading -> cur.lastUpdatedMs
      }
    _socialStats.value = SocialStatsState.Loading(lastUpdatedMs = prevUpdated)

    viewModelScope.launch {
      val currentPrefs = runCatching { prefs.prefsFlow.first() }.getOrNull()
      val fetched = repository.fetchSocialMetrics()
      _socialStats.value = resolveAndCacheState(fetched, currentPrefs)
      lastRefreshFinishedAtMs = System.currentTimeMillis()
    }
  }

  private suspend fun resolveAndCacheState(
    fetched: SocialStatsState,
    currentPrefs: DrxUserPrefs?,
  ): SocialStatsState {
    return when (fetched) {
      is SocialStatsState.Loaded -> {
        val liveYt = fetched.youtubeSubscribers.displayMetric?.takeIf { it.isNotBlank() }
        val liveTt = fetched.tiktokFollowers.displayMetric?.takeIf { it.isNotBlank() }
        val liveSupTt = fetched.supporterProfile.displayMetric?.takeIf { it.isNotBlank() }

        val cachedYt = currentPrefs?.cachedYtMetric?.takeIf { it.isNotBlank() }
        val cachedTt = currentPrefs?.cachedTtMetric?.takeIf { it.isNotBlank() }
        val cachedSupTt = currentPrefs?.cachedSupporterTtMetric?.takeIf { it.isNotBlank() }

        if (liveYt != null || liveTt != null || liveSupTt != null) {
          prefs.saveSocialMetricsCache(
            ytMetric = liveYt ?: cachedYt.orEmpty(),
            ttMetric = liveTt ?: cachedTt.orEmpty(),
            timestampMs = fetched.lastUpdatedMs,
            supporterTtMetric = liveSupTt ?: cachedSupTt.orEmpty(),
            ytViewCount = fetched.youtubeSubscribers.viewCountText.orEmpty(),
            ytVideoCount = fetched.youtubeSubscribers.videoCountText.orEmpty(),
          )
        }

        val finalYt =
          if (liveYt == null && cachedYt != null) {
            fetched.youtubeSubscribers.copy(
              displayMetric = cachedYt,
              isCachedFallback = true,
              sourceBadge = "CACHED",
              note = "Showing last cached YouTube metric",
              viewCountText = currentPrefs.cachedYtViewCount.takeIf { it.isNotBlank() },
              videoCountText = currentPrefs.cachedYtVideoCount.takeIf { it.isNotBlank() },
            )
          } else {
            fetched.youtubeSubscribers
          }

        val finalTt =
          if (liveTt == null && cachedTt != null) {
            fetched.tiktokFollowers.copy(
              displayMetric = cachedTt,
              isCachedFallback = true,
              sourceBadge = "CACHED",
              note = "Showing last cached TikTok metric",
            )
          } else {
            fetched.tiktokFollowers
          }

        val finalSup =
          if (liveSupTt == null && cachedSupTt != null) {
            fetched.supporterProfile.copy(
              displayMetric = cachedSupTt,
              isCachedFallback = true,
              sourceBadge = "CACHED",
              note = "Showing last cached TikTok follower count",
            )
          } else {
            fetched.supporterProfile
          }

        fetched.copy(
          youtubeSubscribers = finalYt,
          tiktokFollowers = finalTt,
          supporterProfile = finalSup,
          isUsingCache = finalYt.isCachedFallback || finalTt.isCachedFallback || finalSup.isCachedFallback,
        )
      }

      is SocialStatsState.Error -> {
        currentPrefs?.let { buildCachedLoadedState(it, fallbackMsg = fetched.message, fallbackNow = fetched.lastUpdatedMs) }
          ?: fetched
      }

      is SocialStatsState.Loading -> fetched
    }
  }

  private fun buildCachedLoadedState(
    currentPrefs: DrxUserPrefs,
    fallbackMsg: String? = null,
    fallbackNow: Long? = null,
  ): SocialStatsState.Loaded? {
    val cachedYt = currentPrefs.cachedYtMetric.takeIf { it.isNotBlank() }
    val cachedTt = currentPrefs.cachedTtMetric.takeIf { it.isNotBlank() }
    val cachedSupTt = currentPrefs.cachedSupporterTtMetric.takeIf { it.isNotBlank() }
    if (cachedYt == null && cachedTt == null && cachedSupTt == null) return null

    val cachedTs =
      currentPrefs.cachedSocialTimestampMs.takeIf { it > 0L }
        ?: fallbackNow
        ?: System.currentTimeMillis()
    val suffix = fallbackMsg?.let { " ($it)" }.orEmpty()

    return SocialStatsState.Loaded(
      youtubeSubscribers =
        SocialPlatformStatus(
          platformKey = "youtube",
          displayMetric = cachedYt,
          isReachable = false,
          profileDisplayName = SocialLinks.YOUTUBE_NAME,
          note = if (cachedYt != null) "Cached fallback$suffix" else "API Key Not Configured",
          isCachedFallback = cachedYt != null,
          sourceBadge = if (cachedYt != null) "CACHED" else "UNAVAILABLE",
          viewCountText = currentPrefs.cachedYtViewCount.takeIf { it.isNotBlank() },
          videoCountText = currentPrefs.cachedYtVideoCount.takeIf { it.isNotBlank() },
        ),
      tiktokFollowers =
        SocialPlatformStatus(
          platformKey = "tiktok",
          displayMetric = cachedTt,
          isReachable = false,
          profileDisplayName = SocialLinks.TIKTOK_USERNAME,
          note = if (cachedTt != null) "Cached fallback$suffix" else "API Access Required",
          isCachedFallback = cachedTt != null,
          sourceBadge = if (cachedTt != null) "CACHED" else "API ACCESS",
        ),
      supporterProfile =
        SocialPlatformStatus(
          platformKey = "supporter",
          displayMetric = cachedSupTt,
          isReachable = false,
          profileDisplayName = SocialLinks.SUPPORTER_NAME,
          note = if (cachedSupTt != null) "Cached fallback$suffix" else "API Access Required",
          isCachedFallback = cachedSupTt != null,
          sourceBadge = if (cachedSupTt != null) "CACHED" else "API ACCESS",
        ),
      lastUpdatedMs = cachedTs,
      isUsingCache = true,
    )
  }
}
