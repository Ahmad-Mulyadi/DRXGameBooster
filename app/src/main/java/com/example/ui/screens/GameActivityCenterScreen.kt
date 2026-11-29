package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GameSessionEntity
import com.example.data.model.GlobalGamingStatistics
import com.example.data.model.LanguageMode
import com.example.data.model.MediaItemType
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxGroupedCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxNotificationsViewModel

private enum class ActivityFeedFilter(val tagSuffix: String) {
  ALL("all"),
  GAMING("gaming"),
  CAPTURES("captures"),
  NOTIFICATIONS("notifications"),
}

private data class ActivityFeedEntry(
  val id: String,
  val filter: ActivityFeedFilter,
  val title: String,
  val subtitle: String,
  val timestampMs: Long,
  val badge: String,
  val accent: Color,
  val icon: ImageVector,
  val onClick: () -> Unit,
)

@Composable
fun GameActivityCenterScreen(
  notificationsViewModel: DrxNotificationsViewModel,
  globalStats: GlobalGamingStatistics,
  onNavigateRoute: (String) -> Unit,
  onOpenGameStats: (String) -> Unit,
  recentSessions: List<GameSessionEntity> = emptyList(),
  onBack: (() -> Unit)? = null,
) {
  if (onBack != null) {
    BackHandler(onBack = onBack)
  }
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val prefs by notificationsViewModel.userPrefs.collectAsStateWithLifecycle()
  val notifications by notificationsViewModel.allNotifications.collectAsStateWithLifecycle()
  val reminders by notificationsViewModel.allReminders.collectAsStateWithLifecycle()
  val recentMedia by notificationsViewModel.recentMedia.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var selectedFilter by remember { mutableStateOf(ActivityFeedFilter.ALL) }
  var mediaOpenError by remember { mutableStateOf<String?>(null) }

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          notificationsViewModel.refreshRecentMedia()
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(Unit) {
    notificationsViewModel.refreshRecentMedia()
  }

  val openMediaSafely: (com.example.data.model.MediaGalleryItem) -> Unit = { media ->
    if (!notificationsViewModel.openMediaFile(media)) {
      mediaOpenError =
        if (isIndo) "Tidak ada pemutar media atau file sudah dihapus. Buka lewat Media Gallery."
        else "No external viewer found or media file is unavailable. Open via Media Gallery."
    }
  }

  val latestVideo = remember(recentMedia) { recentMedia.firstOrNull { it.type == MediaItemType.VIDEO } }
  val latestShot = remember(recentMedia) { recentMedia.firstOrNull { it.type == MediaItemType.SCREENSHOT } }
  val unreadCount = remember(notifications) { notifications.count { !it.isRead } }
  val eventCount = remember(notifications) { notifications.count { it.eventCategory != "GENERAL" } }

  val timelineEntries =
    remember(recentSessions, recentMedia, notifications, isIndo, drxColors) {
      val list = mutableListOf<ActivityFeedEntry>()
      recentSessions.take(8).forEach { s ->
        val dur = TimeAndSizeFormatters.formatDurationReadable(s.durationMs, isIndo)
        list +=
          ActivityFeedEntry(
            id = "sess_${s.id}",
            filter = ActivityFeedFilter.GAMING,
            title = s.gameName,
            subtitle =
              if (isIndo) "Sesi $dur • Profil ${s.profileUsed}"
              else "Session $dur • ${s.profileUsed} profile",
            timestampMs = s.endedAt,
            badge = "SESSION",
            accent = drxColors.electricBlue,
            icon = Icons.Default.SportsEsports,
            onClick = { onOpenGameStats(s.gamePackageName) },
          )
      }
      recentMedia.take(8).forEach { media ->
        val isVideo = media.type == MediaItemType.VIDEO
        list +=
          ActivityFeedEntry(
            id = "media_${media.uriString}",
            filter = ActivityFeedFilter.CAPTURES,
            title = media.displayName,
            subtitle = TimeAndSizeFormatters.formatBytesAuto(media.sizeBytes),
            timestampMs = media.timestampMs,
            badge = if (isVideo) "MP4" else "SHOT",
            accent = if (isVideo) drxColors.alertCrimson else drxColors.neonCyan,
            icon = if (isVideo) Icons.Default.FiberManualRecord else Icons.Default.CameraAlt,
            onClick = { openMediaSafely(media) },
          )
      }
      notifications.take(8).forEach { notif ->
        val notifPreview = notif.bigText.ifBlank { notif.text }.ifBlank { notif.eventCategory }
        list +=
          ActivityFeedEntry(
            id = "notif_${notif.id}",
            filter = ActivityFeedFilter.NOTIFICATIONS,
            title = "${notif.gameName}: ${notif.title}",
            subtitle = notifPreview,
            timestampMs = notif.timestampMs,
            badge = if (notif.eventCategory == "GENERAL") "NOTIF" else notif.eventCategory,
            accent = if (notif.isRead) drxColors.iceBlue else drxColors.optimalGreen,
            icon = Icons.Default.Notifications,
            onClick = { onNavigateRoute(ToolRoutes.GAME_NOTIFICATIONS) },
          )
      }
      list.sortedByDescending { it.timestampMs }
    }

  val filteredFeed =
    remember(timelineEntries, selectedFilter) {
      if (selectedFilter == ActivityFeedFilter.ALL) timelineEntries
      else timelineEntries.filter { it.filter == selectedFilter }
    }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("game_activity_center_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.activityCenterTitle,
        subtitle = strings.activityCenterSub,
        onBack = onBack,
      )
    }

    mediaOpenError?.let { err ->
      item {
        DrxNotificationBanner(
          title = if (isIndo) "Media Tidak Dapat Dibuka" else "Unable to Open Media",
          body = err,
          accentColor = drxColors.warningAmber,
          icon = Icons.Default.PhotoLibrary,
          onDismiss = { mediaOpenError = null },
        )
      }
    }

    // iOS-Style Segmented Control Filter
    item {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(drxColors.cardSurface.copy(alpha = 0.85f))
            .border(1.dp, drxColors.glassBorder, RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        ActivityFeedFilter.entries.forEach { tab ->
          val selected = selectedFilter == tab
          val label =
            when (tab) {
              ActivityFeedFilter.ALL -> if (isIndo) "Semua" else "All"
              ActivityFeedFilter.GAMING -> if (isIndo) "Gaming" else "Gaming"
              ActivityFeedFilter.CAPTURES -> if (isIndo) "Tangkap" else "Captures"
              ActivityFeedFilter.NOTIFICATIONS -> if (isIndo) "Notif" else "Alerts"
            }
          Surface(
            onClick = { selectedFilter = tab },
            shape = RoundedCornerShape(12.dp),
            color = if (selected) drxColors.electricBlue.copy(alpha = 0.22f) else Color.Transparent,
            contentColor = if (selected) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
            border = if (selected) BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.45f)) else null,
            modifier =
              Modifier
                .weight(1f)
                .minimumInteractiveComponentSize()
                .testTag("activity_filter_${tab.tagSuffix}"),
          ) {
            Box(
              modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (selected) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
      }
    }

    // Playtime & Recently Played Summary
    if (selectedFilter == ActivityFeedFilter.ALL || selectedFilter == ActivityFeedFilter.GAMING) {
      item {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          DrxGlassCard(
            modifier = Modifier.weight(1f).testTag("activity_total_playtime_card"),
            accentColor = drxColors.electricBlue,
            onClick = { onNavigateRoute(ToolRoutes.STATS) },
          ) {
            Icon(Icons.Default.BarChart, contentDescription = null, tint = drxColors.electricBlue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(strings.totalPlaytime, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
              text = TimeAndSizeFormatters.formatDurationReadable(globalStats.totalPlaytimeMs, isIndo),
              style = DrxTypographyTokens.statNumberCompact,
              color = drxColors.neonCyan,
              maxLines = 1,
            )
            Text(
              text = "${globalStats.totalSessionsCount} ${strings.totalSessions.lowercase()}",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          DrxGlassCard(
            modifier = Modifier.weight(1f).testTag("activity_last_played_card"),
            accentColor = drxColors.optimalGreen,
            onClick = {
              val pkg = globalStats.lastPlayedPkg
              if (pkg != null) onOpenGameStats(pkg) else onNavigateRoute(ToolRoutes.STATS)
            },
          ) {
            Icon(Icons.Default.SportsEsports, contentDescription = null, tint = drxColors.optimalGreen, modifier = Modifier.size(20.dp))
            Spacer(Modifier.height(6.dp))
            Text(strings.lastPlayedGameLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
              text = globalStats.lastPlayedGameName ?: strings.notAvailableLabel,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text =
                globalStats.lastPlayedAtMs?.let { TimeAndSizeFormatters.formatDateTimeWithZone(it, isIndo) }
                  ?: strings.lastPlayedNever,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
      }
    }

    // Game Notifications & Events Summary
    if (selectedFilter == ActivityFeedFilter.ALL || selectedFilter == ActivityFeedFilter.NOTIFICATIONS) {
      item {
        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          highlighted = unreadCount > 0,
          onClick = { onNavigateRoute(ToolRoutes.GAME_NOTIFICATIONS) },
          modifier = Modifier.testTag("activity_notifications_card"),
        ) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Notifications, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(strings.gameNotificationsTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                if (unreadCount > 0) {
                  Spacer(Modifier.width(8.dp))
                  DrxStatusPill(text = "$unreadCount", color = drxColors.neonCyan)
                }
              }
              Text(
                text =
                  if (notifications.isEmpty()) strings.notifEmptyTitle
                  else "${notifications.first().gameName}: ${notifications.first().title}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }

      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          onClick = { onNavigateRoute(ToolRoutes.GAME_EVENTS) },
          modifier = Modifier.testTag("activity_events_card"),
        ) {
          Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Event, contentDescription = null, tint = drxColors.electricBlue, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.gameEventsTitle, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
              Text(
                text =
                  if (isIndo) "$eventCount event terklasifikasi • ${reminders.count { !it.isCompleted }} pengingat aktif"
                  else "$eventCount classified events • ${reminders.count { !it.isCompleted }} active reminders",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }

    // Recent Screen Recording & Screenshot
    if (selectedFilter == ActivityFeedFilter.ALL || selectedFilter == ActivityFeedFilter.CAPTURES) {
      item {
        DrxSectionHeader(
          title = if (isIndo) "Rekaman & Tangkapan Layar Terbaru" else "Recent Recording & Screenshot",
          actionLabel = if (isIndo) "Galeri" else "Gallery",
          onAction = { onNavigateRoute(ToolRoutes.MEDIA_GALLERY) },
        )
        Spacer(Modifier.height(8.dp))
        DrxGlassCard {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  if (latestVideo != null) openMediaSafely(latestVideo)
                  else onNavigateRoute(ToolRoutes.SCREEN_RECORDER)
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.FiberManualRecord, contentDescription = null, tint = drxColors.alertCrimson, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(if (isIndo) "Screen Recording Terbaru" else "Latest Screen Recording", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = latestVideo?.displayName ?: (if (isIndo) "Belum ada rekaman MP4" else "No MP4 recordings yet"),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (latestVideo != null) {
                Text(
                  text = "${TimeAndSizeFormatters.formatBytesAuto(latestVideo.sizeBytes)} • ${TimeAndSizeFormatters.formatDateTimeWithZone(latestVideo.timestampMs, isIndo)}",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            if (latestVideo != null) {
              DrxStatusPill(
                text = if (isIndo) "Buka" else "Open",
                color = drxColors.neonCyan,
                modifier = Modifier,
              )
            }
          }

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))

          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                  if (latestShot != null) openMediaSafely(latestShot)
                  else onNavigateRoute(ToolRoutes.MEDIA_GALLERY)
                }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(if (isIndo) "Screenshot Terbaru" else "Latest Screenshot", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
              Text(
                text = latestShot?.displayName ?: (if (isIndo) "Belum ada tangkapan layar" else "No screenshots captured yet"),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (latestShot != null) {
                Text(
                  text = "${TimeAndSizeFormatters.formatBytesAuto(latestShot.sizeBytes)} • ${TimeAndSizeFormatters.formatDateTimeWithZone(latestShot.timestampMs, isIndo)}",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            Icon(Icons.Default.PhotoLibrary, contentDescription = "Open Gallery", tint = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    }

    // Unified Chronological Timeline Feed
    item {
      DrxSectionHeader(
        title = if (isIndo) "Linimasa Aktivitas Terpadu" else "Unified Activity Feed",
      )
    }

    if (filteredFeed.isEmpty()) {
      item {
        DrxGlassCard {
          Text(
            text =
              if (isIndo) "Belum ada aktivitas pada kategori ini. Mulai sesi game, screenshot, atau rekam layar untuk melihat riwayat real-time."
              else "No activity in this filter yet. Launch a game session, capture a screenshot, or record gameplay to populate your timeline.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          if (selectedFilter != ActivityFeedFilter.ALL) {
            Spacer(Modifier.height(10.dp))
            DrxSecondaryButton(
              label = if (isIndo) "Tampilkan Semua Aktivitas" else "Show All Activity",
              onClick = { selectedFilter = ActivityFeedFilter.ALL },
              modifier = Modifier.fillMaxWidth().testTag("activity_filter_reset_btn"),
            )
          }
        }
      }
    } else {
      item {
        DrxGroupedCard(cornerRadius = 22.dp) {
          filteredFeed.take(16).forEachIndexed { idx, entry ->
            if (idx > 0) {
              DrxHairlineDivider(modifier = Modifier.padding(start = 58.dp, end = 14.dp))
            }
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .minimumInteractiveComponentSize()
                  .clickable(onClick = entry.onClick)
                  .padding(horizontal = 14.dp, vertical = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(entry.accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(entry.icon, contentDescription = null, tint = entry.accent, modifier = Modifier.size(18.dp))
              }
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = entry.title,
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = "${entry.subtitle} • ${TimeAndSizeFormatters.formatDateTimeWithZone(entry.timestampMs, isIndo)}",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              Spacer(Modifier.width(8.dp))
              DrxStatusPill(text = entry.badge, color = entry.accent)
            }
          }
        }
      }
    }

    // Quick Insights, Diagnostic Report & Update Center shortcuts
    item {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxGlassCard(
          modifier = Modifier.weight(1f),
          onClick = { onNavigateRoute(ToolRoutes.SESSION_RECAP) },
        ) {
          Text(strings.sessionRecapTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Spacer(Modifier.height(2.dp))
          Text(if (isIndo) "Ringkasan sesi terakhir" else "Latest session summary", style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DrxGlassCard(
          modifier = Modifier.weight(1f),
          onClick = { onNavigateRoute(ToolRoutes.DIAGNOSTIC_REPORT) },
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Description, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(5.dp))
            Text(strings.diagnosticReportTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Spacer(Modifier.height(2.dp))
          Text(if (isIndo) "Snapshot kesehatan & bagikan" else "Shareable device snapshot", style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
      Spacer(Modifier.height(10.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxGlassCard(
          modifier = Modifier.weight(1f),
          onClick = { onNavigateRoute(ToolRoutes.NOTIFICATION_INSIGHTS) },
        ) {
          Text(strings.notificationInsightsTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
          Spacer(Modifier.height(2.dp))
          Text(if (isIndo) "Grafik & jam puncak" else "Charts & peak hours", style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DrxGlassCard(
          modifier = Modifier.weight(1f),
          onClick = { onNavigateRoute(ToolRoutes.UPDATE_CENTER) },
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = drxColors.electricBlue, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(strings.updateCenterTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
          }
          Spacer(Modifier.height(2.dp))
          Text(if (isIndo) "Cek & verifikasi APK" else "Check & verify APK", style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
      }
    }
  }
}
