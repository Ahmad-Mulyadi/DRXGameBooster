package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.SubcomposeAsyncImage
import com.example.data.db.AnnouncementHistoryEntity
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.model.LanguageMode
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.DrxControlRemoteRepository
import com.example.data.remote.DrxControlSyncState
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxCustomSwitch
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class AnnouncementCenterTab(val labelEn: String, val labelId: String) {
  LATEST("Latest", "Terbaru"),
  IMPORTANT("Important", "Penting"),
  EVENTS("Events", "Event"),
  TIPS("Gaming Tips", "Tips Game"),
  HISTORY("Local & Schedule", "Lokal & Jadwal"),
  PREFS("Sync & Feedback", "Sinkron & Masukan"),
}

@Composable
fun AnnouncementCenterScreen(
  prefs: DrxUserPrefs,
  history: List<AnnouncementHistoryEntity>,
  viewModel: DrxMainViewModel,
  onOpenActionUrl: (String) -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val context = LocalContext.current
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  val remoteAnnouncements by viewModel.remoteAnnouncements.collectAsStateWithLifecycle()
  val syncState by viewModel.controlSyncState.collectAsStateWithLifecycle()
  val syncMessage by viewModel.controlSyncMessage.collectAsStateWithLifecycle()

  var selectedTab by remember { mutableStateOf(AnnouncementCenterTab.LATEST) }
  var notifPermissionGranted by remember {
    mutableStateOf(
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    )
  }
  var previewStatusBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var confirmClearHistory by remember { mutableStateOf(false) }

  // Remote backend URL & Feedback state
  var backendUrlInput by remember(prefs.controlApiBaseUrl) {
    mutableStateOf(prefs.controlApiBaseUrl)
  }
  var feedbackCategory by remember { mutableStateOf("GENERAL") }
  var feedbackMessage by remember { mutableStateOf("") }
  var feedbackResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
  var sendingFeedback by remember { mutableStateOf(false) }

  val nowMs = System.currentTimeMillis()
  val activeRemote =
    remember(remoteAnnouncements, nowMs) {
      remoteAnnouncements.filter { ann ->
        ann.enabled &&
          (ann.publishDate <= 0L || nowMs >= ann.publishDate) &&
          (ann.expirationDate <= 0L || nowMs <= ann.expirationDate)
      }
    }
  val unreadCount = remember(activeRemote) { activeRemote.count { !it.isRead } }

  val filteredRemote =
    remember(activeRemote, selectedTab) {
      when (selectedTab) {
        AnnouncementCenterTab.LATEST -> activeRemote
        AnnouncementCenterTab.IMPORTANT ->
          activeRemote.filter {
            it.category.uppercase() in setOf("IMPORTANT", "MAINTENANCE", "SECURITY", "SYSTEM_NOTICE", "UPDATE") ||
              it.priority.uppercase() in setOf("HIGH", "CRITICAL", "URGENT")
          }
        AnnouncementCenterTab.EVENTS ->
          activeRemote.filter { it.category.uppercase() == "EVENT" }
        AnnouncementCenterTab.TIPS ->
          activeRemote.filter { it.category.uppercase() in setOf("GAMING_TIPS", "FEATURE_NEWS") }
        else -> emptyList()
      }
    }

  LaunchedEffect(Unit) {
    if (syncState == DrxControlSyncState.UNCONFIGURED || syncState == DrxControlSyncState.OFFLINE_CACHED) {
      viewModel.syncRemoteControl(forcePopupCheck = false)
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    notifPermissionGranted =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
          PackageManager.PERMISSION_GRANTED
      } else {
        true
      }
    viewModel.syncAnnouncementSchedule(false)
  }

  val notifPermissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      notifPermissionGranted = granted
      if (granted) {
        viewModel.setAnnouncementsEnabled(true)
      }
    }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("announcement_center_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.liveAnnouncementsTitle,
        subtitle = strings.liveAnnouncementsSub,
        onBack = onBack,
        trailing = {
          val badgeLabel =
            when {
              unreadCount > 0 -> "$unreadCount NEW"
              syncState == DrxControlSyncState.ONLINE -> "LIVE"
              syncState == DrxControlSyncState.OFFLINE_CACHED -> "CACHED"
              else -> if (prefs.announcementsEnabled && notifPermissionGranted) "ON" else "OFF"
            }
          val badgeColor =
            when {
              unreadCount > 0 -> Color(0xFFC77DFF)
              syncState == DrxControlSyncState.ONLINE -> drxColors.optimalGreen
              syncState == DrxControlSyncState.ERROR -> drxColors.alertCrimson
              else -> drxColors.warningAmber
            }
          DrxStatusPill(text = badgeLabel, color = badgeColor)
        },
      )
    }

    // Horizontal Category Tabs
    item {
      Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AnnouncementCenterTab.entries.forEach { tab ->
          val label =
            if (tab == AnnouncementCenterTab.LATEST && unreadCount > 0) {
              "${if (isIndo) tab.labelId else tab.labelEn} ($unreadCount)"
            } else {
              if (isIndo) tab.labelId else tab.labelEn
            }
          FilterChip(
            selected = selectedTab == tab,
            onClick = { selectedTab = tab },
            label = { Text(label) },
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = Color(0xFF5A189A).copy(alpha = 0.55f),
                selectedLabelColor = Color(0xFFF3E8FF),
              ),
            modifier = Modifier.testTag("announcement_tab_${tab.name.lowercase()}"),
          )
        }
      }
    }

    // Live Sync Control Bar (shown on remote tabs)
    if (selectedTab != AnnouncementCenterTab.HISTORY) {
      item {
        DrxGlassCard(
          accentColor = Color(0xFF9D4EDD),
          cornerRadius = 20.dp,
          modifier = Modifier.testTag("live_announcement_sync_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
              Text(
                text =
                  when (syncState) {
                    DrxControlSyncState.ONLINE ->
                      if (isIndo) "DRX Live Channel Terhubung" else "DRX Live Channel Connected"
                    DrxControlSyncState.SYNCING ->
                      if (isIndo) "Menyinkronkan..." else "Syncing live channel..."
                    DrxControlSyncState.OFFLINE_CACHED ->
                      if (isIndo) "Mode Offline (Cache Room)" else "Offline Mode (Cached)"
                    DrxControlSyncState.ERROR ->
                      if (isIndo) "Gagal Sinkronisasi" else "Sync Error"
                    DrxControlSyncState.UNCONFIGURED ->
                      if (isIndo) "Endpoint Kontrol Belum Diatur" else "Control Endpoint Not Configured"
                  },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = Color(0xFFC77DFF),
              )
              if (syncMessage.isNotBlank()) {
                Text(
                  text = syncMessage,
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            DrxSecondaryButton(
              label = if (isIndo) "Sinkron" else "Sync",
              icon = Icons.Default.Refresh,
              onClick = { viewModel.syncRemoteControl(forcePopupCheck = true) },
              modifier = Modifier.testTag("live_announcement_sync_btn"),
            )
          }

          if (unreadCount > 0) {
            Spacer(Modifier.height(10.dp))
            DrxSecondaryButton(
              label = if (isIndo) "Tandai Semua Terbaca ($unreadCount)" else "Mark All Read ($unreadCount)",
              icon = Icons.Default.DoneAll,
              onClick = { viewModel.markAllRemoteAnnouncementsRead() },
              modifier = Modifier.fillMaxWidth().testTag("mark_all_announcements_read_btn"),
            )
          }
        }
      }
    }

    // Tabs 1-4: Remote Live Announcements
    if (selectedTab in listOf(
        AnnouncementCenterTab.LATEST,
        AnnouncementCenterTab.IMPORTANT,
        AnnouncementCenterTab.EVENTS,
        AnnouncementCenterTab.TIPS,
      )
    ) {
      if (filteredRemote.isEmpty()) {
        item {
          DrxGlassCard(
            accentColor = if (syncState == DrxControlSyncState.UNCONFIGURED) drxColors.warningAmber else drxColors.glassBorder,
            modifier = Modifier.testTag("live_announcement_empty_card"),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = if (syncState == DrxControlSyncState.OFFLINE_CACHED) Icons.Default.CloudOff else Icons.Default.Campaign,
                contentDescription = null,
                tint = Color(0xFFC77DFF),
              )
              Spacer(Modifier.width(10.dp))
              Text(
                text =
                  when {
                    syncState == DrxControlSyncState.UNCONFIGURED ->
                      if (isIndo) {
                        "Belum ada URL server DRX Control. Atur URL backend di tab Sinkron & Masukan atau lewat BuildConfig.DRX_CONTROL_API_BASE_URL."
                      } else {
                        "No DRX Control server URL configured yet. Set your backend URL under Sync & Feedback or via DRX_CONTROL_API_BASE_URL."
                      }
                    activeRemote.isNotEmpty() ->
                      if (isIndo) "Tidak ada pengumuman di kategori ini." else "No announcements match this category."
                    else ->
                      if (isIndo) "Belum ada pengumuman aktif dari Owner Bot saat ini." else "No active Owner Bot announcements right now."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      } else {
        items(filteredRemote, key = { it.id }) { item ->
          RemoteAnnouncementFeedCard(
            item = item,
            isIndo = isIndo,
            onOpenDetail = { viewModel.previewPopupAnnouncement(item) },
            onMarkRead = { viewModel.markRemoteAnnouncementRead(item.id) },
            onActionClick = {
              viewModel.markRemoteAnnouncementRead(item.id)
              if (item.buttonUrl.isNotBlank()) onOpenActionUrl(item.buttonUrl)
            },
          )
        }
      }
    }

    // Tab 5: Local Schedule & Notification History (Preserved existing feature)
    if (selectedTab == AnnouncementCenterTab.HISTORY) {
      previewStatusBanner?.let { (bannerBody, isError) ->
        item {
          DrxNotificationBanner(
            title =
              if (isError) (if (isIndo) "Pratinjau Gagal" else "Preview Blocked")
              else (if (isIndo) "Pratinjau Terkirim" else "Preview Sent"),
            body = bannerBody,
            accentColor = if (isError) drxColors.alertCrimson else drxColors.optimalGreen,
            icon = if (isError) Icons.Default.Warning else Icons.Default.NotificationsActive,
            onDismiss = { previewStatusBanner = null },
          )
        }
      }

      if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        item {
          DrxGlassCard(accentColor = drxColors.warningAmber, highlighted = true) {
            Text(
              text =
                if (isIndo) "Izin Notifikasi Android 13+" else "Android 13+ Notification Permission",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text =
                if (isIndo) {
                  "DRX Smart Announcement membutuhkan izin POST_NOTIFICATIONS agar tips & pengumuman dapat tampil resmi di panel notifikasi Android."
                } else {
                  "DRX Smart Announcement requires POST_NOTIFICATIONS permission to display automated tips in the Android notification shade."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            DrxPrimaryButton(
              label = strings.grantPermission,
              icon = Icons.Default.NotificationsActive,
              onClick = { notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
              modifier = Modifier.fillMaxWidth().testTag("grant_announcement_notif_btn"),
            )
          }
        }
      }

      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          highlighted = prefs.announcementsEnabled,
          cornerRadius = 22.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(strings.enableAnnouncementsLabel, style = MaterialTheme.typography.titleMedium)
              Spacer(Modifier.height(3.dp))
              Text(
                text =
                  if (isIndo) {
                    "Berjalan otomatis dengan jadwal & variasi pesan acak tanpa pengaturan manual."
                  } else {
                    "Runs automatically with randomized delivery times and non-repeating messages."
                  },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            DrxCustomSwitch(
              checked = prefs.announcementsEnabled,
              onCheckedChange = { enabled ->
                if (enabled && !notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                  notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                  viewModel.setAnnouncementsEnabled(enabled)
                }
              },
              modifier = Modifier.testTag("toggle_announcements_switch"),
            )
          }

          Spacer(Modifier.height(14.dp))
          DrxPrimaryButton(
            label = strings.previewNotificationBtn,
            icon = Icons.Default.NotificationsActive,
            onClick = {
              if (!notifPermissionGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
              } else {
                viewModel.sendPreviewAnnouncement { sent ->
                  previewStatusBanner =
                    if (sent) {
                      (if (isIndo) "Notifikasi contoh telah dikirim ke bilah status Android." else "Sample notification delivered to Android status bar.") to false
                    } else {
                      (if (isIndo) "Notifikasi tidak dapat dikirim. Periksa izin notifikasi atau saluran DRX Daily Messages di Setelan OS." else "Unable to post notification. Check OS notification permission or DRX Daily Messages channel.") to true
                    }
                }
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("preview_announcement_button"),
          )
        }
      }

      item {
        DrxGlassCard(cornerRadius = 20.dp) {
          SettingToggleRow(
            label = strings.soundLabel,
            checked = prefs.announcementSoundEnabled,
            onCheckedChange = { viewModel.setAnnouncementSound(it) },
          )
          DrxHairlineDivider(modifier = Modifier.padding(vertical = 6.dp))
          SettingToggleRow(
            label = strings.vibrationLabel,
            checked = prefs.announcementVibrationEnabled,
            onCheckedChange = { viewModel.setAnnouncementVibration(it) },
          )
        }
      }

      item {
        DrxGlassCard(cornerRadius = 20.dp) {
          DrxNotificationBanner(
            title = "WorkManager & Background Policy",
            body = strings.workManagerScheduleNotice,
            accentColor = drxColors.neonCyan,
            icon = Icons.Default.Info,
          )
          Spacer(Modifier.height(12.dp))
          DrxSecondaryButton(
            label = "App Battery & Notification Settings",
            icon = Icons.Default.BatteryChargingFull,
            onClick = {
              viewModel.tweaksManager.openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }

      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxSectionHeader(
            title = strings.announcementHistoryLabel,
            modifier = Modifier.weight(1f),
          )
          if (history.isNotEmpty()) {
            DrxSecondaryButton(
              label = strings.clearAnnouncementHistoryBtn,
              icon = Icons.Default.DeleteSweep,
              onClick = { confirmClearHistory = true },
              modifier = Modifier.height(48.dp).testTag("clear_announcement_history_btn"),
            )
          }
        }
      }

      if (history.isEmpty()) {
        item {
          DrxGlassCard {
            Text(
              text = strings.noAnnouncementHistoryText,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      } else {
        items(history, key = { it.id }) { item ->
          val timeText =
            SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(item.deliveredAt))
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = drxColors.cardSurface,
            contentColor = MaterialTheme.colorScheme.onSurface,
            border = BorderStroke(1.dp, drxColors.glassBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp)) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  item.title,
                  style = MaterialTheme.typography.titleMedium,
                  color = drxColors.neonCyan,
                )
                Text(
                  timeText,
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Spacer(Modifier.height(4.dp))
              Text(
                item.body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    // Tab 6: Sync Endpoint Config & User Feedback
    if (selectedTab == AnnouncementCenterTab.PREFS) {
      item {
        DrxGlassCard(
          accentColor = Color(0xFF9D4EDD),
          cornerRadius = 20.dp,
          modifier = Modifier.testTag("control_backend_config_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Settings, contentDescription = null, tint = Color(0xFFC77DFF))
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Konfigurasi Endpoint DRX Control" else "DRX Control Endpoint",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text =
              if (isIndo) {
                "Masukkan URL HTTPS backend DRX Control (atau 10.0.2.2 untuk emulator lokal) untuk menerima pengumuman Owner Discord Bot, banner, maintenance, dan release APK."
              } else {
                "Enter your HTTPS DRX Control backend URL (or local 10.0.2.2 dev server) to receive Owner Bot announcements, banners, maintenance notices, and APK releases."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          OutlinedTextField(
            value = backendUrlInput,
            onValueChange = { backendUrlInput = it },
            label = { Text("https://drx-control.example.com") },
            singleLine = true,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Color(0xFFC77DFF),
                unfocusedBorderColor = drxColors.glassBorder,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              ),
            modifier = Modifier.fillMaxWidth().testTag("control_backend_url_input"),
          )
          Spacer(Modifier.height(10.dp))
          DrxPrimaryButton(
            label = if (isIndo) "Simpan & Sinkronkan" else "Save & Sync Now",
            icon = Icons.Default.Refresh,
            onClick = { viewModel.setControlApiBaseUrl(backendUrlInput) },
            modifier = Modifier.fillMaxWidth().testTag("save_control_backend_btn"),
          )
        }
      }

      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          cornerRadius = 20.dp,
          modifier = Modifier.testTag("control_feedback_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Feedback, contentDescription = null, tint = drxColors.neonCyan)
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Kirim Masukan ke Owner DRX" else "Send Feedback to DRX Owner",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf("GENERAL", "BUG_REPORT", "FEATURE_REQUEST", "PERFORMANCE").forEach { cat ->
              FilterChip(
                selected = feedbackCategory == cat,
                onClick = { feedbackCategory = cat },
                label = { Text(cat) },
              )
            }
          }
          Spacer(Modifier.height(8.dp))
          OutlinedTextField(
            value = feedbackMessage,
            onValueChange = { feedbackMessage = it },
            label = {
              Text(if (isIndo) "Tulis laporan bug atau saran fitur..." else "Write bug report or feature request...")
            },
            minLines = 3,
            maxLines = 5,
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = drxColors.neonCyan,
                unfocusedBorderColor = drxColors.glassBorder,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
              ),
            modifier = Modifier.fillMaxWidth().testTag("control_feedback_input"),
          )
          feedbackResult?.let { (ok, msg) ->
            Spacer(Modifier.height(6.dp))
            Text(
              text = msg,
              style = MaterialTheme.typography.bodySmall,
              color = if (ok) drxColors.optimalGreen else drxColors.alertCrimson,
            )
          }
          Spacer(Modifier.height(10.dp))
          DrxPrimaryButton(
            label = if (sendingFeedback) (if (isIndo) "Mengirim..." else "Sending...") else (if (isIndo) "Kirim Masukan" else "Submit Feedback"),
            icon = Icons.AutoMirrored.Filled.Send,
            enabled = !sendingFeedback && feedbackMessage.trim().length >= 3,
            onClick = {
              sendingFeedback = true
              viewModel.sendControlFeedback(feedbackCategory, feedbackMessage) { ok, msg ->
                sendingFeedback = false
                feedbackResult = ok to msg
                if (ok) feedbackMessage = ""
              }
            },
            modifier = Modifier.fillMaxWidth().testTag("submit_control_feedback_btn"),
          )
        }
      }
    }
  }

  if (confirmClearHistory) {
    DrxCustomModal(
      title = strings.clearAnnouncementHistoryBtn,
      onDismiss = { confirmClearHistory = false },
    ) {
      Text(
        text =
          if (isIndo) "Hapus seluruh riwayat pengumuman DRX yang tersimpan di Room? Jadwal pengumuman aktif tidak akan berubah."
          else "Clear all locally recorded DRX announcement history? Your active schedule will remain intact.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { confirmClearHistory = false },
          modifier = Modifier.weight(1f),
        )
        DrxPrimaryButton(
          label = strings.clearAnnouncementHistoryBtn,
          accentColor = drxColors.alertCrimson,
          onClick = {
            viewModel.clearAnnouncementHistory()
            confirmClearHistory = false
          },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun RemoteAnnouncementFeedCard(
  item: RemoteAnnouncementEntity,
  isIndo: Boolean,
  onOpenDetail: () -> Unit,
  onMarkRead: () -> Unit,
  onActionClick: () -> Unit,
) {
  val drxColors = LocalDrxColors.current
  val hasSafeBanner = DrxControlRemoteRepository.isSafeHttpsImageUrl(item.imageUrl)
  val hasSafeAction = DrxControlRemoteRepository.isSafeActionUrl(item.buttonUrl)
  val cardAccent =
    if (!item.isRead) Color(0xFFC77DFF)
    else when (item.category.uppercase()) {
      "MAINTENANCE", "SECURITY" -> drxColors.alertCrimson
      "IMPORTANT", "UPDATE" -> Color(0xFF9D4EDD)
      "EVENT" -> Color(0xFFE040FB)
      else -> drxColors.neonCyan
    }

  Surface(
    shape = RoundedCornerShape(20.dp),
    color = if (!item.isRead) Color(0xFF140C26) else drxColors.cardSurface,
    contentColor = MaterialTheme.colorScheme.onSurface,
    border = BorderStroke(1.dp, cardAccent.copy(alpha = if (!item.isRead) 0.7f else 0.35f)),
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(20.dp))
        .clickable(onClick = onOpenDetail)
        .testTag("remote_announcement_card_${item.id}"),
  ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
          DrxStatusPill(text = item.category.uppercase(), color = cardAccent)
          if (!item.isRead) {
            DrxStatusPill(text = if (isIndo) "BARU" else "UNREAD", color = Color(0xFFC77DFF))
          }
        }
        Text(
          text = formatRemoteAnnouncementDate(item.publishedAt),
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Text(
        text = item.title,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )

      if (hasSafeBanner) {
        SubcomposeAsyncImage(
          model = item.imageUrl,
          contentDescription = item.title,
          contentScale = ContentScale.Fit,
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(max = 180.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(Color(0xFF0A0614)),
        )
      }

      Text(
        text = item.description,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (hasSafeAction && item.buttonText.isNotBlank()) {
          DrxPrimaryButton(
            label = item.buttonText,
            accentColor = Color(0xFF9D4EDD),
            onClick = onActionClick,
            modifier = Modifier.weight(1f),
          )
        } else {
          DrxSecondaryButton(
            label = if (isIndo) "Buka Pratinjau" else "Open Popup View",
            onClick = onOpenDetail,
            modifier = Modifier.weight(1f),
          )
        }
        if (!item.isRead) {
          DrxSecondaryButton(
            label = if (isIndo) "Tandai Dibaca" else "Mark Read",
            onClick = onMarkRead,
          )
        }
      }
    }
  }
}
