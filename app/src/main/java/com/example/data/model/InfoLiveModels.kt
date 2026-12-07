package com.example.data.model

import com.example.BuildConfig
import com.example.R
import com.example.data.db.AnnouncementHistoryEntity
import com.example.data.db.CrashReportEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.InfoLiveItemStateEntity
import com.example.data.db.RemoteAnnouncementEntity
import com.example.system.FloatingOverlayStatus
import com.example.system.FloatingOverlayStatusSnapshot
import com.example.system.TimeAndSizeFormatters
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class InfoLiveFilter(
  val id: String,
  val labelId: String,
  val labelEn: String,
) {
  ALL("all", "Semua", "All"),
  LATEST_UPDATES("latest_updates", "Update Terbaru", "Latest Updates"),
  DRX_NEWS("drx_news", "Berita DRX", "DRX News"),
  GAMING_TIPS("gaming_tips", "Tips Gaming", "Gaming Tips"),
  SYSTEM_STATUS("system_status", "Status Sistem", "System Status"),
  DRX_ACTIVITY("drx_activity", "Aktivitas DRX", "DRX Activity"),
  UPDATE_LOG("update_log", "Update Log", "Update Log"),
  ANNOUNCEMENTS("announcements", "Pengumuman", "Announcements"),
}

data class InfoLiveItem(
  val key: String,
  val filterCategory: InfoLiveFilter,
  val secondaryCategories: Set<InfoLiveFilter> = emptySet(),
  val badgeText: String,
  val title: String,
  val summary: String,
  val fullBody: String,
  val bullets: List<String> = emptyList(),
  val timestampLabel: String,
  val sortTimeMs: Long,
  val bannerDrawableRes: Int? = null,
  val imageUrl: String = "",
  val actionLabel: String = "",
  val actionRouteOrUrl: String = "",
  val isRead: Boolean = false,
  val isPinnedImportant: Boolean = false,
) {
  fun matchesFilter(filter: InfoLiveFilter): Boolean {
    return filter == InfoLiveFilter.ALL ||
      filterCategory == filter ||
      secondaryCategories.contains(filter)
  }

  fun matchesQuery(query: String): Boolean {
    if (query.isBlank()) return true
    val q = query.trim().lowercase(Locale.getDefault())
    return title.lowercase(Locale.getDefault()).contains(q) ||
      summary.lowercase(Locale.getDefault()).contains(q) ||
      fullBody.lowercase(Locale.getDefault()).contains(q) ||
      badgeText.lowercase(Locale.getDefault()).contains(q) ||
      bullets.any { it.lowercase(Locale.getDefault()).contains(q) }
  }
}

object InfoLiveFeedBuilder {

  fun buildFeed(
    isIndo: Boolean,
    telemetry: SystemTelemetry?,
    permissionStates: List<PermissionStateItem>,
    overlayStatus: FloatingOverlayStatusSnapshot?,
    sessions: List<GameSessionEntity>,
    crashReports: List<CrashReportEntity>,
    remoteAnnouncements: List<RemoteAnnouncementEntity>,
    announcementHistory: List<AnnouncementHistoryEntity>,
    statesByKey: Map<String, InfoLiveItemStateEntity>,
    readUpdateVersions: Set<String>,
    nowMs: Long = System.currentTimeMillis(),
  ): List<InfoLiveItem> {
    val items = ArrayList<InfoLiveItem>()
    val dateFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault())

    // 1. Live System Status Card (Real Android Permissions, Telemetry, Floating HUD)
    if (telemetry != null) {
      val grantedCount = permissionStates.count { it.granted }
      val totalPerms = permissionStates.size.coerceAtLeast(1)
      val ramFreeMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
      val tempStr = String.format(Locale.US, "%.1f°C", telemetry.batteryInfo.temperatureC)
      val hudText =
        when (overlayStatus?.status) {
          FloatingOverlayStatus.RUNNING -> if (isIndo) "HUD Aktif" else "HUD Active"
          FloatingOverlayStatus.INITIALIZING,
          FloatingOverlayStatus.RECOVERING -> if (isIndo) "HUD Memulihkan" else "HUD Recovering"
          FloatingOverlayStatus.PERMISSION_REQUIRED -> if (isIndo) "Butuh Izin Overlay" else "Overlay Permission Needed"
          FloatingOverlayStatus.STOPPED -> if (isIndo) "HUD Siaga" else "HUD Standby"
          else -> if (isIndo) "HUD Siap" else "HUD Ready"
        }
      val battOptText =
        if (overlayStatus?.isBatteryOptimizationIgnored == true) {
          if (isIndo) "Baterai Tidak Dibatasi" else "Battery Unrestricted"
        } else {
          if (isIndo) "Optimasi Baterai Standar" else "Standard Battery Optimization"
        }
      val netText =
        if (telemetry.networkSnapshot.isConnected) telemetry.networkSnapshot.transportType
        else "Offline"

      val key = "sys_status_live"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.SYSTEM_STATUS,
            badgeText = hudText.uppercase(Locale.US),
            title = if (isIndo) "Status Perangkat & Floating HUD Real-Time" else "Real-Time Device & Floating HUD Status",
            summary =
              if (isIndo) {
                "RAM Bebas ${ramFreeMb} MB • Suhu $tempStr • Baterai ${telemetry.batteryInfo.levelPercent}% • Izin $grantedCount/$totalPerms"
              } else {
                "Free RAM ${ramFreeMb} MB • Temp $tempStr • Battery ${telemetry.batteryInfo.levelPercent}% • Permissions $grantedCount/$totalPerms"
              },
            fullBody =
              if (isIndo) {
                "Semua metrik di bawah dibaca langsung dari API resmi Android tanpa estimasi palsu. Floating HUD dikelola oleh Smart Floating Session agar muncul saat game aktif dan tersembunyi rapi saat keluar."
              } else {
                "All metrics below are read directly from official Android APIs without synthetic estimates. Floating HUD runs via Smart Floating Session so it stays visible during gameplay and hides outside games."
              },
            bullets =
              listOf(
                "HUD: $hudText ($battOptText)",
                "RAM: ${ramFreeMb} MB free (${telemetry.memoryInfo.usedPercent.toInt()}% used)",
                "Thermal & Battery: $tempStr • ${telemetry.batteryInfo.levelPercent}%",
                "Network: $netText • UI FPS: ${telemetry.uiFps.toInt()} FPS",
                "Permissions: $grantedCount/$totalPerms granted",
              ),
            timestampLabel = dateFmt.format(Date(nowMs)),
            sortTimeMs = nowMs - 1_000L,
            bannerDrawableRes = R.drawable.img_drx_system_telemetry,
            actionLabel = if (isIndo) "Kelola Floating HUD" else "Manage Floating HUD",
            actionRouteOrUrl = "tool_sidebar",
            isRead = st?.isRead ?: true,
          )
        )
      }
    }

    // 2. Remote Announcements (Synced from DRX Control / Discord Owner Bot)
    remoteAnnouncements.forEach { ann ->
      val key = "remote_${ann.id}"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        val ts = ann.publishedAt.takeIf { it > 0L } ?: ann.cachedAtMs
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.ANNOUNCEMENTS,
            secondaryCategories = setOf(InfoLiveFilter.DRX_NEWS),
            badgeText = ann.category.uppercase(Locale.US),
            title = ann.title,
            summary = ann.description,
            fullBody = ann.description,
            bullets =
              listOfNotNull(
                ann.priority.takeIf { it.isNotBlank() }?.let { "Priority: $it" },
                ann.targetVersion.takeIf { it.isNotBlank() }?.let { "Target Version: $it" },
              ),
            timestampLabel = dateFmt.format(Date(ts)),
            sortTimeMs = ts,
            bannerDrawableRes = R.drawable.img_drx_hud_banner,
            imageUrl = ann.imageUrl,
            actionLabel = ann.buttonText,
            actionRouteOrUrl = ann.buttonUrl,
            isRead = (st?.isRead == true) || ann.isRead,
            isPinnedImportant = ann.priority.equals("HIGH", ignoreCase = true) || ann.priority.equals("URGENT", ignoreCase = true),
          )
        )
      }
    }

    // 3. Local Smart Announcement History
    announcementHistory.filter { !it.isDeleted }.forEach { hist ->
      val key = "local_ann_${hist.id}"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.ANNOUNCEMENTS,
            badgeText = hist.categoryId.uppercase(Locale.US),
            title = hist.title,
            summary = hist.body,
            fullBody = hist.body,
            timestampLabel = dateFmt.format(Date(hist.deliveredAt)),
            sortTimeMs = hist.deliveredAt,
            bannerDrawableRes = R.drawable.img_drx_hud_banner,
            actionLabel = if (hist.targetRoute.isNotBlank()) (if (isIndo) "Buka Halaman" else "Open Screen") else "",
            actionRouteOrUrl = hist.targetRoute,
            isRead = (st?.isRead == true) || hist.isRead,
          )
        )
      }
    }

    // 4. DRX Update Log Entries (Latest Release + Full Version History)
    DrxUpdateCatalog.entries.forEachIndexed { index, entry ->
      val key = "changelog_${entry.versionNumber}"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        val isLatest = index == 0
        val secondaries = if (isLatest) setOf(InfoLiveFilter.LATEST_UPDATES, InfoLiveFilter.DRX_NEWS) else emptySet()
        val bullets =
          (entry.newFeatures + entry.improvements + entry.bugFixes + entry.performanceImprovements).take(8)
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.UPDATE_LOG,
            secondaryCategories = secondaries,
            badgeText = if (isLatest) "LATEST v${entry.versionNumber}" else "v${entry.versionNumber}",
            title = "v${entry.versionNumber} — ${entry.title}",
            summary = entry.newFeatures.firstOrNull() ?: entry.additionalNotes,
            fullBody = entry.additionalNotes,
            bullets = bullets,
            timestampLabel = entry.releaseDate,
            sortTimeMs = nowMs - ((index + 1) * 86_400_000L),
            bannerDrawableRes =
              if (entry.versionNumber == "1.50.0") R.drawable.img_drx_v150_update_hero
              else R.drawable.img_drx_update_hero,
            actionLabel = if (isLatest) (if (isIndo) "Buka Update Center" else "Open Update Center") else "",
            actionRouteOrUrl = if (isLatest) "tool_update_center" else "",
            isRead = (st?.isRead == true) || readUpdateVersions.contains(entry.versionNumber),
            isPinnedImportant = isLatest,
          )
        )
      }
    }

    // 5. Recent DRX Gaming Activity & Diagnostics (Real Room Sessions + Reports)
    sessions.take(6).forEach { s ->
      val key = "activity_session_${s.id}"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        val dur = TimeAndSizeFormatters.formatDurationCompact(s.durationMs, isIndo)
        val deltaBat = (s.batteryStartPercent - s.batteryEndPercent).coerceAtLeast(0)
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.DRX_ACTIVITY,
            badgeText = s.profileUsed.uppercase(Locale.US),
            title = if (isIndo) "Sesi Selesai: ${s.gameName}" else "Session Finished: ${s.gameName}",
            summary =
              if (isIndo) {
                "Durasi $dur • Suhu puncak ${String.format(Locale.US, "%.1f°C", s.peakTempC)} • Baterai -${deltaBat}%"
              } else {
                "Duration $dur • Peak temp ${String.format(Locale.US, "%.1f°C", s.peakTempC)} • Battery -${deltaBat}%"
              },
            fullBody =
              if (isIndo) {
                "Catatan sesi nyata tersimpan di DRX Room Database. Anda dapat meninjau perbandingan sesi di Gaming Session Intelligence."
              } else {
                "Real session log saved in DRX Room Database. Review session trends and comparisons in Gaming Session Intelligence."
              },
            bullets =
              listOf(
                "Game: ${s.gameName} (${s.gamePackageName})",
                "Duration: $dur",
                "Battery: ${s.batteryStartPercent}% -> ${s.batteryEndPercent}%",
                "Peak Temp: ${String.format(Locale.US, "%.1f°C", s.peakTempC)}",
              ),
            timestampLabel = dateFmt.format(Date(s.endedAt)),
            sortTimeMs = s.endedAt,
            bannerDrawableRes = R.drawable.img_drx_capture_studio,
            actionLabel = if (isIndo) "Buka Statistik Game" else "Open Game Stats",
            actionRouteOrUrl = "tool_session_intelligence",
            isRead = st?.isRead ?: true,
          )
        )
      }
    }

    if (crashReports.isNotEmpty()) {
      val latestCrash = crashReports.first()
      val key = "activity_diag_${latestCrash.id}"
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        items.add(
          InfoLiveItem(
            key = key,
            filterCategory = InfoLiveFilter.DRX_ACTIVITY,
            badgeText = latestCrash.exitClassification.uppercase(Locale.US),
            title = if (isIndo) "Laporan Diagnostik: ${latestCrash.gameName}" else "Diagnostic Report: ${latestCrash.gameName}",
            summary = latestCrash.diagnosticResult,
            fullBody = "${latestCrash.diagnosticResult}\n\n${latestCrash.preventionTips}",
            timestampLabel = dateFmt.format(Date(latestCrash.timestampMs)),
            sortTimeMs = latestCrash.timestampMs,
            bannerDrawableRes = R.drawable.img_drx_system_telemetry,
            actionLabel = if (isIndo) "Riwayat Diagnostik" else "Diagnostic History",
            actionRouteOrUrl = "tool_diagnostic_history",
            isRead = st?.isRead ?: false,
          )
        )
      }
    }

    // 6. Curated Editorial DRX News & Gaming Tips
    buildCuratedTipsAndNews(isIndo, nowMs, statesByKey, items)

    return items.sortedWith(
      compareByDescending<InfoLiveItem> { it.isPinnedImportant }
        .thenByDescending { it.sortTimeMs }
    )
  }

  private fun buildCuratedTipsAndNews(
    isIndo: Boolean,
    nowMs: Long,
    statesByKey: Map<String, InfoLiveItemStateEntity>,
    out: MutableList<InfoLiveItem>,
  ) {
    val staticDefs =
      listOf(
        Triple(
          "tip_smart_hud_battery",
          InfoLiveFilter.GAMING_TIPS,
          if (isIndo) {
            listOf(
              "Optimalkan Smart Floating HUD Tanpa Putus",
              "Atur optimasi baterai Android ke Tidak Dibatasi dan berikan izin Usage Access agar Smart Floating Session otomatis menyalakan HUD saat game aktif dan menyembunyikannya saat Anda kembali ke Home.",
              "HUD TIPS",
              "tool_sidebar",
              "Buka Setelan HUD",
            )
          } else {
            listOf(
              "Keep Smart Floating HUD Responsive",
              "Set Android battery optimization to Unrestricted and enable Usage Access so Smart Floating Session wakes automatically inside games and hides cleanly when returning home.",
              "HUD TIPS",
              "tool_sidebar",
              "Open HUD Settings",
            )
          },
        ),
        Triple(
          "tip_thermal_throttling",
          InfoLiveFilter.GAMING_TIPS,
          if (isIndo) {
            listOf(
              "Cegah Thermal Throttling & Drop FPS",
              "Hindari bermain sambil fast-charging ketika suhu baterai melewati 41°C. Gunakan Pre-Game Check & Thermal Guard sebelum memulai sesi ranked panjang.",
              "THERMAL",
              "tool_thermal_guard",
              "Buka Thermal Guard",
            )
          } else {
            listOf(
              "Prevent Thermal Throttling & FPS Drops",
              "Avoid heavy gaming during fast charging once battery temperature exceeds 41°C. Run Pre-Game Check and Thermal Guard before long ranked matches.",
              "THERMAL",
              "tool_thermal_guard",
              "Open Thermal Guard",
            )
          },
        ),
        Triple(
          "news_drx_v150_engine_themes",
          InfoLiveFilter.DRX_NEWS,
          if (isIndo) {
            listOf(
              "DRX v1.50.0: FPS Performance Engine & Anime Theme Studio",
              "Nikmati DRX FPS Performance Engine dengan pemindaian nyata, optimasi Before/After transparan, serta tema baru Anime Sketch, Hand-Drawn Cartoon, dan Manga Dark.",
              "MAJOR v1.50.0",
              "tool_performance_engine",
              "Buka Performance Engine",
            )
          } else {
            listOf(
              "DRX v1.50.0: FPS Performance Engine & Anime Theme Studio",
              "Explore the honest DRX FPS Performance Engine with real Before/After diagnostics plus Anime Sketch, Hand-Drawn Cartoon, and Manga Dark art themes.",
              "MAJOR v1.50.0",
              "tool_performance_engine",
              "Open Performance Engine",
            )
          },
        ),
        Triple(
          "news_drx_v140_hub",
          InfoLiveFilter.DRX_NEWS,
          if (isIndo) {
            listOf(
              "DRX v${BuildConfig.VERSION_NAME}: Era Baru Info Live & Game Archive",
              "Kini Update Log, Pengumuman, Tips Gaming, Status Perangkat, dan Aktivitas Bermain menyatu di DRX Info Live. Menghapus game juga tidak lagi menghilangkan histori bermain Anda.",
              "DRX NEWS",
              "",
              "",
            )
          } else {
            listOf(
              "DRX v${BuildConfig.VERSION_NAME}: Unified Info Live & Game Archive",
              "Update Logs, Announcements, Gaming Tips, System Status, and DRX Activity are now unified in Info Live. Uninstalling games safely archives your playtime and notes.",
              "DRX NEWS",
              "",
              "",
            )
          },
        ),
      )

    staticDefs.forEachIndexed { idx, (key, filter, fields) ->
      val st = statesByKey[key]
      if (st?.isDeleted != true) {
        val drawableRes =
          when (key) {
            "tip_smart_hud_battery" -> R.drawable.img_drx_hud_banner
            "tip_thermal_throttling" -> R.drawable.img_drx_perf_engine_art
            "news_drx_v150_engine_themes" -> R.drawable.img_drx_anime_mascot
            else -> R.drawable.img_drx_v150_update_hero
          }
        out.add(
          InfoLiveItem(
            key = key,
            filterCategory = filter,
            badgeText = fields[2],
            title = fields[0],
            summary = fields[1],
            fullBody = fields[1],
            timestampLabel = "DRX • ${BuildConfig.BUILD_DATE}",
            sortTimeMs = nowMs - ((idx + 2) * 3_600_000L),
            bannerDrawableRes = drawableRes,
            actionLabel = fields[4],
            actionRouteOrUrl = fields[3],
            isRead = st?.isRead ?: false,
          )
        )
      }
    }
  }
}
