package com.example.system

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.inputmethod.InputMethodManager

data class ForegroundDetectionReading(
  val packageName: String?,
  val category: ForegroundCategory,
  val hasUsageAccess: Boolean,
  val latestEventTimestampMs: Long,
)

class ForegroundPackageDetector(
  private val context: Context,
  private val tweaksManager: SystemTweaksManager = SystemTweaksManager(context),
) {
  companion object {
    private val TRANSIENT_SYSTEM_PACKAGES =
      setOf(
        "com.android.systemui",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.google.android.packageinstaller",
        "com.android.intentresolver",
        "com.miui.securitycenter",
        "com.samsung.android.permissioncontroller",
        "com.google.android.inputmethod.latin",
      )

    private val NON_GAME_SYSTEM_LAUNCHERS =
      setOf(
        "com.google.android.apps.nexuslauncher",
        "com.android.launcher",
        "com.android.launcher3",
        "com.sec.android.app.launcher",
        "com.miui.home",
        "com.mi.android.globallauncher",
        "com.oppo.launcher",
        "com.vivo.launcher",
        "com.realme.launcher",
        "net.oneplus.launcher",
        "com.huawei.android.launcher",
        "com.teslacoilsw.launcher",
        "com.microsoft.launcher",
      )
  }

  private var lastProcessedEventTsMs: Long = 0L
  private var lastResolvedPkg: String? = null
  @Volatile private var cachedLauncherPackages: Set<String>? = null
  @Volatile private var cachedImePackages: Set<String>? = null

  fun resetCursor() {
    lastProcessedEventTsMs = 0L
    lastResolvedPkg = null
  }

  fun detectForeground(
    knownGamePackages: Set<String>,
    activeGamePackage: String?,
    nowWallMs: Long = System.currentTimeMillis(),
    minTimestampMs: Long = 0L,
  ): ForegroundDetectionReading {
    val usageGranted = tweaksManager.hasUsageStatsPermission()
    if (!usageGranted) {
      return ForegroundDetectionReading(
        packageName = null,
        category = ForegroundCategory.UNKNOWN,
        hasUsageAccess = false,
        latestEventTimestampMs = lastProcessedEventTsMs,
      )
    }

    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
      ?: return ForegroundDetectionReading(
        packageName = lastResolvedPkg,
        category = classifyPackage(lastResolvedPkg, knownGamePackages, activeGamePackage),
        hasUsageAccess = true,
        latestEventTimestampMs = lastProcessedEventTsMs,
      )

    // Use incremental delta cursor (overlapping 4s for out-of-order delivery) so we don't scan 1 hour every tick.
    val lookbackStart =
      when {
        lastProcessedEventTsMs > 0L -> maxOf(lastProcessedEventTsMs - 4_000L, minTimestampMs)
        minTimestampMs > 0L -> minTimestampMs
        else -> (nowWallMs - 120_000L).coerceAtLeast(0L)
      }
    val events = runCatching { usm.queryEvents(lookbackStart, nowWallMs) }.getOrNull()
    var resolvedPkg: String? = null
    if (events != null) {
      val parsed = parseEvents(events, previousPkg = lastResolvedPkg)
      resolvedPkg = parsed.first
      if (parsed.second > lastProcessedEventTsMs) {
        lastProcessedEventTsMs = parsed.second
      }
    }

    if (resolvedPkg == null) {
      // Lightweight fallback to queryUsageStats(INTERVAL_BEST) within recent 30s
      resolvedPkg = queryMostRecentlyUsedFallback(usm, nowWallMs) ?: lastResolvedPkg
    }

    if (!resolvedPkg.isNullOrBlank()) {
      lastResolvedPkg = resolvedPkg
    }

    val category = classifyPackage(resolvedPkg, knownGamePackages, activeGamePackage)
    return ForegroundDetectionReading(
      packageName = resolvedPkg,
      category = category,
      hasUsageAccess = true,
      latestEventTimestampMs = lastProcessedEventTsMs,
    )
  }

  internal fun parseEvents(
    events: UsageEvents,
    previousPkg: String?,
  ): Pair<String?, Long> {
    val ev = UsageEvents.Event()
    val active = LinkedHashMap<String, Long>()
    val resumedType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        UsageEvents.Event.ACTIVITY_RESUMED
      } else {
        @Suppress("DEPRECATION")
        UsageEvents.Event.MOVE_TO_FOREGROUND
      }
    val pausedType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        UsageEvents.Event.ACTIVITY_PAUSED
      } else {
        @Suppress("DEPRECATION")
        UsageEvents.Event.MOVE_TO_BACKGROUND
      }
    var latestResumedPkg: String? = null
    var latestResumedTs = -1L
    var maxEventTs = 0L

    while (events.hasNextEvent()) {
      events.getNextEvent(ev)
      val pkg = ev.packageName ?: continue
      if (ev.timeStamp > maxEventTs) {
        maxEventTs = ev.timeStamp
      }
      when (ev.eventType) {
        resumedType -> {
          active[pkg] = ev.timeStamp
          if (ev.timeStamp >= latestResumedTs) {
            latestResumedTs = ev.timeStamp
            latestResumedPkg = pkg
          }
        }
        pausedType,
        UsageEvents.Event.ACTIVITY_STOPPED -> {
          val prevTs = active[pkg]
          if (prevTs != null && ev.timeStamp >= prevTs) {
            active.remove(pkg)
          }
        }
      }
    }
    val winner = active.entries.maxByOrNull { it.value }?.key ?: latestResumedPkg ?: previousPkg
    return winner to maxEventTs
  }

  private fun queryMostRecentlyUsedFallback(
    usm: UsageStatsManager,
    nowWallMs: Long,
  ): String? {
    return runCatching {
      val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_BEST, (nowWallMs - 30_000L).coerceAtLeast(0L), nowWallMs)
      stats
        ?.filter { !it.packageName.isNullOrBlank() && it.lastTimeUsed > nowWallMs - 30_000L }
        ?.maxByOrNull { it.lastTimeUsed }
        ?.packageName
    }.getOrNull()
  }

  fun classifyPackage(
    packageName: String?,
    knownGamePackages: Set<String>,
    activeGamePackage: String?,
  ): ForegroundCategory {
    val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return ForegroundCategory.UNKNOWN
    if (pkg == context.packageName) return ForegroundCategory.OWN_APP
    if (isTransientSystemPackage(pkg)) return ForegroundCategory.TRANSIENT_SYSTEM_UI
    if (activeGamePackage != null && pkg == activeGamePackage) return ForegroundCategory.GAME
    if (knownGamePackages.contains(pkg) || tweaksManager.isGamePackage(pkg, knownGamePackages)) {
      return ForegroundCategory.GAME
    }
    if (isLauncherPackage(pkg)) return ForegroundCategory.LAUNCHER
    return ForegroundCategory.OTHER_APP
  }

  fun isTransientSystemPackage(pkg: String): Boolean {
    if (pkg in TRANSIENT_SYSTEM_PACKAGES) return true
    if (pkg.contains("inputmethod", ignoreCase = true) || pkg.endsWith(".ime", ignoreCase = true)) return true
    val imePkgs =
      cachedImePackages ?: runCatching {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.enabledInputMethodList?.mapNotNull { it.packageName }?.toSet().orEmpty()
      }.getOrDefault(emptySet()).also { cachedImePackages = it }
    return pkg in imePkgs
  }

  fun isLauncherPackage(pkg: String): Boolean {
    if (pkg in NON_GAME_SYSTEM_LAUNCHERS) return true
    val homePkgs =
      cachedLauncherPackages ?: runCatching {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved =
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
              homeIntent,
              PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
          } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
          }
        resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
      }.getOrDefault(emptySet()).also { cachedLauncherPackages = it }
    return pkg in homePkgs
  }
}
