package com.example.system

import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.GameStorageHistoryEntity
import com.example.data.model.GameAppStorageEntry
import com.example.data.model.GameLibraryDetailEntry
import com.example.data.model.MediaItemType
import com.example.data.model.SmartStorageSnapshot
import com.example.data.model.SystemGameUsageSummary
import java.io.File
import java.util.UUID

object SmartStorageInspectorEngine {

  fun computeDirectorySizeBytes(dir: File?): Long {
    if (dir == null || !dir.exists()) return 0L
    if (dir.isFile) return dir.length().coerceAtLeast(0L)
    var sum = 0L
    dir.listFiles()?.forEach { child ->
      sum += computeDirectorySizeBytes(child)
    }
    return sum.coerceAtLeast(0L)
  }

  fun computeDrxCacheBytes(context: Context): Long {
    val internal = computeDirectorySizeBytes(context.cacheDir)
    val external = computeDirectorySizeBytes(context.externalCacheDir)
    return (internal + external).coerceAtLeast(0L)
  }

  fun clearDrxCache(context: Context): Long {
    val before = computeDrxCacheBytes(context)
    listOfNotNull(context.cacheDir, context.externalCacheDir).forEach { dir ->
      dir.listFiles()?.forEach { child ->
        runCatching { child.deleteRecursively() }
      }
    }
    val after = computeDrxCacheBytes(context)
    return (before - after).coerceAtLeast(0L)
  }

  fun inspectStorage(
    context: Context,
    games: List<GameEntity>,
    hasUsageAccess: Boolean,
  ): SmartStorageSnapshot {
    val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
    val totalBytes = stat?.totalBytes?.coerceAtLeast(0L) ?: 0L
    val freeBytes = stat?.availableBytes?.coerceAtLeast(0L) ?: 0L
    val usedBytes = (totalBytes - freeBytes).coerceAtLeast(0L)

    val drxCache = computeDrxCacheBytes(context)
    val media = DrxMediaStorageManager.loadGalleryItems(context)
    val screenshots = media.filter { it.type == MediaItemType.SCREENSHOT }
    val recordings = media.filter { it.type == MediaItemType.VIDEO }

    val gameEntries = mutableListOf<GameAppStorageEntry>()
    var gamesSumOrNull: Long? = null
    if (hasUsageAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && games.isNotEmpty()) {
      val ssm = runCatching { context.getSystemService(StorageStatsManager::class.java) }.getOrNull()
      if (ssm != null) {
        var acc = 0L
        var anyMeasured = false
        val uuid: UUID = StorageManager.UUID_DEFAULT
        val user = Process.myUserHandle()
        games.forEach { game ->
          runCatching {
            val stats = ssm.queryStatsForPackage(uuid, game.packageName, user)
            val tot = (stats.appBytes + stats.dataBytes + stats.cacheBytes).coerceAtLeast(0L)
            acc += tot
            anyMeasured = true
            gameEntries += GameAppStorageEntry(game.packageName, game.appName, tot)
          }
        }
        if (anyMeasured) gamesSumOrNull = acc
      }
    }

    return SmartStorageSnapshot(
      deviceTotalBytes = totalBytes,
      deviceUsedBytes = usedBytes,
      deviceFreeBytes = freeBytes,
      drxCacheBytes = drxCache,
      screenshotsCount = screenshots.size,
      screenshotsBytes = screenshots.sumOf { it.sizeBytes },
      recordingsCount = recordings.size,
      recordingsBytes = recordings.sumOf { it.sizeBytes },
      gameAppsTotalBytes = gamesSumOrNull,
      gameAppsCount = games.size,
      topGamesStorage = gameEntries.sortedByDescending { it.totalBytes }.take(8),
      hasUsageAccessForApps = hasUsageAccess,
    )
  }

  fun inspectDetailedGameLibrary(
    context: Context,
    games: List<GameEntity>,
    sessions: List<GameSessionEntity>,
    systemUsageByPkg: Map<String, SystemGameUsageSummary>,
    history: List<GameStorageHistoryEntity>,
    hasUsageAccess: Boolean,
  ): List<GameLibraryDetailEntry> {
    val pm = context.packageManager
    val ssm =
      if (hasUsageAccess && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        runCatching { context.getSystemService(StorageStatsManager::class.java) }.getOrNull()
      } else null
    val user = Process.myUserHandle()
    val sessionsByPkg = sessions.groupBy { it.gamePackageName }
    val prevByPkg = history.groupBy { it.packageName }.mapValues { (_, list) -> list.maxByOrNull { it.recordedAtMs } }

    return games.map { game ->
      val pkgInfo =
        runCatching {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(game.packageName, PackageManager.PackageInfoFlags.of(0L))
          } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(game.packageName, 0)
          }
        }.getOrNull()
      val appInfo = pkgInfo?.applicationInfo
      val versionName = pkgInfo?.versionName?.takeIf { it.isNotBlank() } ?: "-"
      val versionCode =
        if (pkgInfo != null) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) pkgInfo.longVersionCode
          else @Suppress("DEPRECATION") pkgInfo.versionCode.toLong()
        } else 0L
      val firstInstallMs = pkgInfo?.firstInstallTime?.takeIf { it > 0L }

      var appBytes: Long? =
        appInfo?.sourceDir?.let { path ->
          runCatching { File(path).takeIf { it.exists() && it.canRead() }?.length() }.getOrNull()
        }
      var dataBytes: Long? = null
      var cacheBytes: Long? = null
      var totalBytes: Long? = null
      var restricted = true

      if (ssm != null && appInfo != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        runCatching {
          val stats = ssm.queryStatsForPackage(appInfo.storageUuid ?: StorageManager.UUID_DEFAULT, game.packageName, user)
          appBytes = stats.appBytes.coerceAtLeast(0L)
          dataBytes = stats.dataBytes.coerceAtLeast(0L)
          cacheBytes = stats.cacheBytes.coerceAtLeast(0L)
          totalBytes = (stats.appBytes + stats.dataBytes + stats.cacheBytes).coerceAtLeast(0L)
          restricted = false
        }
      }

      val sysUsage = systemUsageByPkg[game.packageName]
      val pkgSessions = sessionsByPkg[game.packageName].orEmpty()
      val lastOpened =
        listOfNotNull(
          game.lastPlayedAt.takeIf { it > 0L },
          sysUsage?.lastTimeUsedMs?.takeIf { it > 0L },
          pkgSessions.maxOfOrNull { it.endedAt }?.takeIf { it > 0L },
        ).maxOrNull()
      val playtime =
        maxOf(
          game.totalPlayTimeMs,
          pkgSessions.sumOf { it.durationMs.coerceAtLeast(0L) },
          sysUsage?.last30DaysMs ?: 0L,
        )
      val delta =
        if (totalBytes != null) {
          prevByPkg[game.packageName]?.let { totalBytes - it.totalBytes }
        } else null

      GameLibraryDetailEntry(
        packageName = game.packageName,
        appName = game.appName,
        versionName = versionName,
        versionCode = versionCode,
        firstInstallTimeMs = firstInstallMs,
        lastOpenedAtMs = lastOpened,
        totalPlaytimeMs = playtime,
        appBytes = appBytes,
        dataBytes = dataBytes,
        cacheBytes = cacheBytes,
        totalBytes = totalBytes,
        deltaBytes = delta,
        storageAccessRestricted = restricted,
      )
    }.sortedByDescending { it.totalBytes ?: it.appBytes ?: 0L }
  }

  fun buildHistorySnapshots(entries: List<GameLibraryDetailEntry>): List<GameStorageHistoryEntity> {
    val now = System.currentTimeMillis()
    return entries.mapNotNull { entry ->
      val tot = entry.totalBytes ?: return@mapNotNull null
      GameStorageHistoryEntity(
        packageName = entry.packageName,
        appName = entry.appName,
        totalBytes = tot,
        appBytes = entry.appBytes ?: 0L,
        dataBytes = entry.dataBytes ?: 0L,
        cacheBytes = entry.cacheBytes ?: 0L,
        recordedAtMs = now,
      )
    }
  }
}
