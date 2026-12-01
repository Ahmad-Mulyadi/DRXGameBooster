package com.example.system

import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.PowerManager
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.NetworkTestEntity
import com.example.data.model.BackgroundActivityCandidate
import com.example.data.model.DayActivityBucket
import com.example.data.model.GameHealthBadge
import com.example.data.model.GameHealthScoreSummary
import com.example.data.model.SessionComparisonMetric
import com.example.data.model.SessionIntelligenceSummary
import com.example.data.model.SystemGameUsageSummary
import com.example.data.model.SystemTelemetry
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt
import org.json.JSONArray
import org.json.JSONObject

object SessionIntelligenceEngine {

  fun computeSummary(
    games: List<GameEntity>,
    sessions: List<GameSessionEntity>,
    systemUsageByPkg: Map<String, SystemGameUsageSummary>,
    nowMs: Long = System.currentTimeMillis(),
    isIndo: Boolean = false,
    timeZone: TimeZone = TimeZone.getDefault(),
  ): SessionIntelligenceSummary {
    val todayStart = GameStatsCollector.startOfDayMs(nowMs, timeZone)
    val sevenDaysStart = GameStatsCollector.startOfDaysAgoMs(nowMs, 6, timeZone)
    val prevWeekStart = GameStatsCollector.startOfDaysAgoMs(nowMs, 13, timeZone)
    val twentyEightStart = GameStatsCollector.startOfDaysAgoMs(nowMs, 27, timeZone)

    val sessionsByPkg = sessions.groupBy { it.gamePackageName }
    val allPkgs = (games.map { it.packageName } + sessionsByPkg.keys + systemUsageByPkg.keys).distinct()
    val gamesMap = games.associateBy { it.packageName }

    val mergedDailyTotals = HashMap<Long, Long>()
    val totalByPkg = HashMap<String, Long>()
    var usedSystemEstimate = false

    for (pkg in allPkgs) {
      val drxDayMap = HashMap<Long, Long>()
      val pkgSessions = sessionsByPkg[pkg].orEmpty()
      pkgSessions.forEach { s ->
        val dKey = GameStatsCollector.startOfDayMs(s.startedAt, timeZone)
        drxDayMap[dKey] = (drxDayMap[dKey] ?: 0L) + s.durationMs.coerceAtLeast(0L)
      }
      val sysMap = systemUsageByPkg[pkg]?.dailyBucketsByEpochStart.orEmpty()
      val allDays = (drxDayMap.keys + sysMap.keys).distinct()
      var mergedPkgSum = 0L
      for (dayKey in allDays) {
        val drxVal = drxDayMap[dayKey] ?: 0L
        val sysVal = sysMap[dayKey] ?: 0L
        if (sysVal > drxVal) usedSystemEstimate = true
        val chosen = maxOf(drxVal, sysVal)
        mergedPkgSum += chosen
        mergedDailyTotals[dayKey] = (mergedDailyTotals[dayKey] ?: 0L) + chosen
      }
      val recordedTotal = maxOf(pkgSessions.sumOf { it.durationMs }, gamesMap[pkg]?.totalPlayTimeMs ?: 0L)
      totalByPkg[pkg] = maxOf(recordedTotal, mergedPkgSum)
    }

    val totalGamingTimeMs = totalByPkg.values.sum()
    val totalSessionsCount = sessions.size
    val avgSessionDurationMs =
      if (totalSessionsCount > 0) sessions.sumOf { it.durationMs.coerceAtLeast(0L) } / totalSessionsCount
      else 0L
    val longestSession = sessions.maxByOrNull { it.durationMs }

    val mostPlayedEntry = totalByPkg.maxByOrNull { it.value }
    val mostPlayedPkg = mostPlayedEntry?.key
    val mostPlayedName =
      mostPlayedPkg?.let { pkg ->
        gamesMap[pkg]?.appName ?: sessionsByPkg[pkg]?.firstOrNull()?.gameName ?: pkg
      }

    val latestSession = sessions.maxByOrNull { it.endedAt }
    val latestGame = games.filter { it.lastPlayedAt > 0L }.maxByOrNull { it.lastPlayedAt }
    val latestSysPkg = systemUsageByPkg.values.filter { it.lastTimeUsedMs > 0L }.maxByOrNull { it.lastTimeUsedMs }
    val candidatesLast =
      listOfNotNull(
        latestSession?.let { Triple(it.gameName, it.gamePackageName, it.endedAt) },
        latestGame?.let { Triple(it.appName, it.packageName, it.lastPlayedAt) },
        latestSysPkg?.let {
          val n = gamesMap[it.packageName]?.appName ?: it.packageName
          Triple(n, it.packageName, it.lastTimeUsedMs)
        },
      ).maxByOrNull { it.third }

    val thisWeekTimeMs = mergedDailyTotals.filterKeys { it >= sevenDaysStart }.values.sum()
    val prevWeekTimeMs =
      mergedDailyTotals.filterKeys { it in prevWeekStart until sevenDaysStart }.values.sum()
    val weekDeltaPercent =
      if (prevWeekTimeMs > 0L) {
        (((thisWeekTimeMs - prevWeekTimeMs).toFloat() / prevWeekTimeMs.toFloat()) * 100f).roundToInt()
      } else null

    val activeDaysCount =
      mergedDailyTotals.filterKeys { it >= twentyEightStart && (mergedDailyTotals[it] ?: 0L) > 0L }.size
    val avgDailyMs =
      if (activeDaysCount > 0) {
        mergedDailyTotals.filterKeys { it >= twentyEightStart }.values.sum() / activeDaysCount
      } else 0L

    // Peak 3-hour window from real recorded sessions
    val peakWindow =
      if (sessions.isNotEmpty()) {
        val buckets = IntArray(8)
        val cal = Calendar.getInstance(timeZone)
        sessions.forEach { s ->
          cal.timeInMillis = s.startedAt
          buckets[(cal.get(Calendar.HOUR_OF_DAY) / 3).coerceIn(0, 7)]++
        }
        val best = buckets.indices.maxByOrNull { buckets[it] } ?: 0
        String.format(Locale.US, "%02d:00–%02d:59", best * 3, best * 3 + 2)
      } else null

    val favProfile =
      sessions
        .groupBy { it.profileUsed.ifBlank { "balanced" } }
        .maxByOrNull { it.value.size }
        ?.key

    val idLocale = Locale.forLanguageTag("id-ID")
    val locale = if (isIndo) idLocale else Locale.ENGLISH
    val dayFmt = SimpleDateFormat("EEE", locale).apply { this.timeZone = timeZone }

    val daily7d =
      (6 downTo 0).map { ago ->
        val d = GameStatsCollector.startOfDaysAgoMs(nowMs, ago, timeZone)
        DayActivityBucket(dayFmt.format(Date(d)), d, mergedDailyTotals[d] ?: 0L)
      }

    val weekly4w =
      (3 downTo 0).map { weekAgo ->
        val endMs = todayStart + 86_400_000L - (weekAgo * 7L * 86_400_000L)
        val startMs = endMs - 7L * 86_400_000L
        val sum = mergedDailyTotals.filterKeys { it in startMs until endMs }.values.sum()
        DayActivityBucket("W-${weekAgo + 1}", startMs, sum)
      }

    return SessionIntelligenceSummary(
      totalGamingTimeMs = totalGamingTimeMs,
      averageSessionDurationMs = avgSessionDurationMs,
      longestSessionDurationMs = longestSession?.durationMs ?: 0L,
      longestSessionGameName = longestSession?.gameName,
      mostPlayedGameName = mostPlayedName,
      mostPlayedGamePkg = mostPlayedPkg,
      mostPlayedTimeMs = mostPlayedEntry?.value ?: 0L,
      lastPlayedGameName = candidatesLast?.first,
      lastPlayedGamePkg = candidatesLast?.second,
      lastPlayedAtMs = candidatesLast?.third,
      totalSessionsCount = totalSessionsCount,
      thisWeekTimeMs = thisWeekTimeMs,
      previousWeekTimeMs = prevWeekTimeMs,
      weekDeltaPercent = weekDeltaPercent,
      averageDailyPlaytimeMs = avgDailyMs,
      peakHourWindow = peakWindow,
      favoriteProfileUsed = favProfile,
      dailyChart7d = daily7d,
      weeklyChart4w = weekly4w,
      usesSystemUsageEstimate = usedSystemEstimate,
    )
  }

  fun compareSessions(
    left: GameSessionEntity,
    right: GameSessionEntity,
    isIndo: Boolean,
  ): List<SessionComparisonMetric> {
    val durDiffMin = ((left.durationMs - right.durationMs) / 60_000L)
    val drainLeft = (left.batteryStartPercent - left.batteryEndPercent).coerceAtLeast(0)
    val drainRight = (right.batteryStartPercent - right.batteryEndPercent).coerceAtLeast(0)
    val drainDiff = drainLeft - drainRight
    val tempDiff = left.peakTempC - right.peakTempC
    return listOf(
      SessionComparisonMetric(
        label = if (isIndo) "Durasi" else "Duration",
        leftValue = TimeAndSizeFormatters.formatDurationCompact(left.durationMs, isIndo),
        rightValue = TimeAndSizeFormatters.formatDurationCompact(right.durationMs, isIndo),
        deltaText = "${if (durDiffMin >= 0) "+" else ""}${durDiffMin}m",
      ),
      SessionComparisonMetric(
        label = if (isIndo) "Kuras Baterai" else "Battery Drain",
        leftValue = "${drainLeft}%",
        rightValue = "${drainRight}%",
        deltaText = "${if (drainDiff >= 0) "+" else ""}${drainDiff}%",
      ),
      SessionComparisonMetric(
        label = if (isIndo) "Suhu Puncak" else "Peak Temp",
        leftValue = String.format(Locale.US, "%.1f°C", left.peakTempC),
        rightValue = String.format(Locale.US, "%.1f°C", right.peakTempC),
        deltaText = String.format(Locale.US, "%+.1f°C", tempDiff),
      ),
      SessionComparisonMetric(
        label = if (isIndo) "Profil" else "Profile",
        leftValue = left.profileUsed,
        rightValue = right.profileUsed,
        deltaText = if (left.profileUsed == right.profileUsed) "=" else "≠",
      ),
    )
  }

  fun formatExportReport(
    summary: SessionIntelligenceSummary,
    sessions: List<GameSessionEntity>,
    isIndo: Boolean,
  ): String {
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
    return buildString {
      appendLine("=== DRX GAMING SESSION INTELLIGENCE REPORT ===")
      appendLine("Generated          : ${fmt.format(Date())}")
      appendLine("Total Gaming Time  : ${TimeAndSizeFormatters.formatDurationCompact(summary.totalGamingTimeMs, isIndo)}")
      appendLine("Recorded Sessions  : ${summary.totalSessionsCount}")
      appendLine("Average Session    : ${TimeAndSizeFormatters.formatDurationCompact(summary.averageSessionDurationMs, isIndo)}")
      appendLine("Longest Session    : ${TimeAndSizeFormatters.formatDurationCompact(summary.longestSessionDurationMs, isIndo)} (${summary.longestSessionGameName ?: "-"})")
      appendLine("Most Played Game   : ${summary.mostPlayedGameName ?: "-"} (${TimeAndSizeFormatters.formatDurationCompact(summary.mostPlayedTimeMs, isIndo)})")
      appendLine("Last Played Game   : ${summary.lastPlayedGameName ?: "-"}")
      appendLine("This Week (7d)     : ${TimeAndSizeFormatters.formatDurationCompact(summary.thisWeekTimeMs, isIndo)}")
      appendLine("Previous Week (7d) : ${TimeAndSizeFormatters.formatDurationCompact(summary.previousWeekTimeMs, isIndo)}")
      appendLine("Daily Average (28d): ${TimeAndSizeFormatters.formatDurationCompact(summary.averageDailyPlaytimeMs, isIndo)}")
      appendLine("Peak Gaming Window : ${summary.peakHourWindow ?: "-"}")
      appendLine("Favorite Profile   : ${summary.favoriteProfileUsed ?: "-"}")
      appendLine()
      appendLine("--- Recent Sessions ---")
      sessions.take(20).forEach { s ->
        appendLine("- ${fmt.format(Date(s.startedAt))} | ${s.gameName} | ${TimeAndSizeFormatters.formatDurationCompact(s.durationMs, isIndo)} | ${s.profileUsed} | ${s.batteryStartPercent}%->${s.batteryEndPercent}% | ${String.format(Locale.US, "%.1f°C", s.peakTempC)}")
      }
    }
  }

  fun formatExportJson(
    summary: SessionIntelligenceSummary,
    sessions: List<GameSessionEntity>,
    healthScore: GameHealthScoreSummary?,
  ): String {
    val root = JSONObject()
    root.put("app", "DRX GAME TURBO PRO")
    root.put("generatedAtMs", System.currentTimeMillis())
    root.put("totalGamingTimeMs", summary.totalGamingTimeMs)
    root.put("totalSessionsCount", summary.totalSessionsCount)
    root.put("averageSessionDurationMs", summary.averageSessionDurationMs)
    root.put("mostPlayedGameName", summary.mostPlayedGameName ?: JSONObject.NULL)
    if (healthScore != null) {
      val hs = JSONObject()
      hs.put("score", healthScore.score)
      hs.put("badge", healthScore.badge.id)
      hs.put("summary", healthScore.breakdownSummary)
      root.put("gameHealthScore", hs)
    }
    val arr = JSONArray()
    sessions.take(40).forEach { s ->
      arr.put(
        JSONObject().apply {
          put("gameName", s.gameName)
          put("packageName", s.gamePackageName)
          put("startedAt", s.startedAt)
          put("endedAt", s.endedAt)
          put("durationMs", s.durationMs)
          put("profileUsed", s.profileUsed)
          put("batteryStartPercent", s.batteryStartPercent)
          put("batteryEndPercent", s.batteryEndPercent)
          put("peakTempC", s.peakTempC.toDouble())
        }
      )
    }
    root.put("sessions", arr)
    return root.toString(2)
  }

  fun computeHealthScore(
    telemetry: SystemTelemetry,
    recentWarningsCount: Int,
    latestNetworkTest: NetworkTestEntity?,
    isIndo: Boolean,
  ): GameHealthScoreSummary {
    var score = 100
    val notes = mutableListOf<String>()

    val usedRam = telemetry.memoryInfo.usedPercent
    when {
      telemetry.memoryInfo.lowMemory || usedRam >= 90f -> {
        score -= 26
        notes += if (isIndo) "RAM sangat padat" else "RAM critically tight"
      }
      usedRam >= 78f -> {
        score -= 14
        notes += if (isIndo) "RAM mulai penuh" else "Elevated RAM pressure"
      }
      else -> notes += if (isIndo) "RAM sehat" else "RAM healthy"
    }

    val temp = telemetry.batteryInfo.temperatureC
    when {
      telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_SEVERE || temp >= 43f -> {
        score -= 26
        notes += if (isIndo) "Suhu tinggi" else "High thermal load"
      }
      telemetry.thermalStatusCode >= PowerManager.THERMAL_STATUS_MODERATE || temp >= 39.5f -> {
        score -= 12
        notes += if (isIndo) "Mulai hangat" else "Warm thermal state"
      }
      else -> notes += if (isIndo) "Thermal aman" else "Thermal normal"
    }

    val freeMb = telemetry.storageInfo.freeBytes / (1024L * 1024L)
    if (freeMb in 1L..512L) {
      score -= 15
      notes += if (isIndo) "Storage rendah" else "Low storage"
    } else if (freeMb in 513L..1500L) {
      score -= 6
    }

    if (telemetry.batteryInfo.levelPercent in 1..15 && !telemetry.batteryInfo.isCharging) {
      score -= 10
      notes += if (isIndo) "Baterai lemah" else "Low battery"
    }

    if (latestNetworkTest != null) {
      when {
        latestNetworkTest.stabilityScore < 55 -> {
          score -= 15
          notes += if (isIndo) "Jaringan labil" else "Unstable network"
        }
        latestNetworkTest.stabilityScore < 75 -> score -= 7
      }
    } else if (!telemetry.networkSnapshot.isConnected) {
      score -= 10
    }

    if (recentWarningsCount > 0) {
      score -= (recentWarningsCount * 3).coerceAtMost(12)
    }

    val bounded = score.coerceIn(20, 100)
    val badge =
      when {
        bounded >= 86 -> GameHealthBadge.EXCELLENT
        bounded >= 72 -> GameHealthBadge.GOOD
        bounded >= 55 -> GameHealthBadge.NORMAL
        else -> GameHealthBadge.NEEDS_ATTENTION
      }
    return GameHealthScoreSummary(
      score = bounded,
      badge = badge,
      breakdownSummary = notes.take(3).joinToString(" • "),
    )
  }

  fun detectBackgroundActivity(
    context: Context,
    gamePackages: Set<String>,
    hasUsageAccess: Boolean,
    windowMs: Long = 15L * 60_000L,
  ): List<BackgroundActivityCandidate> {
    if (!hasUsageAccess) return emptyList()
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
    val now = System.currentTimeMillis()
    val stats = runCatching { usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - windowMs, now) }.getOrNull().orEmpty()
    val pm = context.packageManager
    val selfPkg = context.packageName

    return stats
      .asSequence()
      .filter { item ->
        val pkg = item.packageName ?: return@filter false
        pkg != selfPkg &&
          pkg !in gamePackages &&
          !pkg.startsWith("com.android.systemui") &&
          !pkg.startsWith("com.android.launcher") &&
          !pkg.startsWith("com.google.android.apps.nexuslauncher") &&
          item.lastTimeUsed >= now - windowMs &&
          item.totalTimeInForeground >= 15_000L
      }
      .sortedByDescending { it.lastTimeUsed }
      .distinctBy { it.packageName }
      .take(6)
      .map { item ->
        val label =
          runCatching {
            val info = pm.getApplicationInfo(item.packageName, 0)
            pm.getApplicationLabel(info).toString()
          }.getOrNull()?.takeIf { it.isNotBlank() } ?: item.packageName.substringAfterLast('.')
        BackgroundActivityCandidate(
          packageName = item.packageName,
          appName = label,
          totalForegroundMs = item.totalTimeInForeground,
          lastTimeUsedMs = item.lastTimeUsed,
        )
      }
      .toList()
  }
}
