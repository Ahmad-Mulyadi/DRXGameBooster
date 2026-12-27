package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.example.BuildConfig
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.LanguageMode
import com.example.data.model.LaunchAnimationQuality
import com.example.data.model.PermissionStateItem
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.LocalStrings
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxDangerButton
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxGroupedCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxLogoBadge
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel

@Composable
fun SettingsScreen(
  prefs: DrxUserPrefs,
  permissionStates: List<PermissionStateItem>,
  viewModel: DrxMainViewModel,
  onOpenSidebarSettings: () -> Unit,
  onOpenAbout: () -> Unit,
  onOpenAnnouncementCenter: () -> Unit = {},
  onOpenCustomization: () -> Unit = {},
  onOpenGameNotifications: () -> Unit = {},
  onOpenUpdateCenter: () -> Unit = {},
  isMonitoringActive: Boolean = true,
  onToggleMonitoring: ((Boolean) -> Unit)? = null,
  onOpenDeviceMonitor: () -> Unit = {},
  onOpenCaptureStudio: () -> Unit = {},
  onOpenProRecorder: () -> Unit = {},
  onOpenStorageInspector: () -> Unit = {},
  onOpenMediaGallery: () -> Unit = {},
  onOpenSecurityPrivacy: () -> Unit = {},
  onOpenProfileHub: () -> Unit = {},
  isPremiumActive: Boolean = false,
  isPermanentVip: Boolean = false,
  signedInEmail: String? = null,
  onOpenPremium: () -> Unit = {},
  onOpenStreakPet: () -> Unit = {},
  onBack: (() -> Unit)? = null,
) {
  if (onBack != null) {
    BackHandler(onBack = onBack)
  }
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val isIndo = prefs.language == LanguageMode.INDONESIAN
  val adaptiveConfig by viewModel.adaptiveRuntimeConfig.collectAsStateWithLifecycle()

  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner) {
    val observer =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
          viewModel.refreshSystemStates()
        }
      }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  var settingsBanner by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
  var showClearHistoryConfirm by remember { mutableStateOf(false) }
  var showResetSettingsConfirm by remember { mutableStateOf(false) }

  val runtimePermLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      viewModel.refreshSystemStates()
      if (!granted) {
        settingsBanner =
          (if (isIndo) {
            "Izin ditolak oleh sistem. Anda dapat mengaktifkannya manual melalui Setelan Aplikasi Android."
          } else {
            "Permission denied. You can enable it manually in Android App Settings."
          }) to true
      }
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("settings_screen_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 108.dp),
    verticalArrangement = Arrangement.spacedBy(18.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.settingsTitle,
        subtitle = "${strings.appName} • v${BuildConfig.VERSION_NAME}",
        onBack = onBack,
      )
    }

    settingsBanner?.let { (message, isError) ->
      item {
        DrxNotificationBanner(
          title = if (isError) (if (isIndo) "Pemberitahuan" else "Notice") else strings.settingsTitle,
          body = message,
          accentColor = if (isError) drxColors.warningAmber else drxColors.optimalGreen,
          icon = if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
          onDismiss = { settingsBanner = null },
        )
      }
    }

    // 1. APPEARANCE
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "1. Tampilan & Tema" else "1. Appearance")
        DrxGlassCard(cornerRadius = 22.dp) {
          SettingToggleRow(
            label = strings.darkModeLabel,
            checked = prefs.darkMode,
            onCheckedChange = { viewModel.setDarkMode(it) },
            modifier = Modifier.testTag("dark_mode_switch"),
          )

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              text = prefs.language.displayName,
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LanguageMode.entries.forEach { mode ->
              DrxFilterPill(
                label = mode.displayName,
                selected = prefs.language == mode,
                onClick = { viewModel.setLanguage(mode) },
                modifier = Modifier.weight(1f).testTag("lang_${mode.code}"),
              )
            }
          }

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          SettingToggleRow(
            label = strings.animationsLabel,
            checked = prefs.animationsEnabled,
            onCheckedChange = { viewModel.setAnimationsEnabled(it) },
          )
          SettingToggleRow(
            label = strings.uiSoundsLabel,
            checked = prefs.uiSoundsEnabled,
            onCheckedChange = { viewModel.setUiSoundsEnabled(it) },
          )
          SettingToggleRow(
            label = strings.hapticFeedbackLabel,
            checked = prefs.hapticFeedbackEnabled,
            onCheckedChange = { viewModel.setHapticFeedbackEnabled(it) },
          )

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isIndo) "Mode Perangkat Adaptif (Low-End Optimizer)" else "Adaptive Device Mode (Low-End Optimizer)",
              style = MaterialTheme.typography.titleSmall,
              modifier = Modifier.weight(1f),
            )
            DrxStatusPill(
              text = if (adaptiveConfig.isLowEndOptimized) "LOW-END ON" else adaptiveConfig.effectiveMode.name,
              color = if (adaptiveConfig.isLowEndOptimized) drxColors.warningAmber else drxColors.neonCyan,
              modifier = Modifier.testTag("adaptive_mode_status_pill"),
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text =
              if (isIndo) {
                "${adaptiveConfig.totalRamMb} MB RAM • ${adaptiveConfig.cpuCores} Core • " +
                  if (adaptiveConfig.isLowEndOptimized) "Partikel OFF, Animasi Ringan, Cache Bitmap 4 MB"
                  else "Efek Penuh, Cache Bitmap 16 MB, Telemetry ${adaptiveConfig.telemetryIntervalMs}ms"
              } else {
                "${adaptiveConfig.totalRamMb} MB RAM • ${adaptiveConfig.cpuCores} Cores • " +
                  if (adaptiveConfig.isLowEndOptimized) "Particles OFF, Reduced Motion, 4 MB Bitmap Cache"
                  else "Full Visuals, 16 MB Bitmap Cache, ${adaptiveConfig.telemetryIntervalMs}ms Telemetry"
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(8.dp))
          LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(AdaptiveDeviceMode.entries) { mode ->
              DrxFilterPill(
                label = if (isIndo) mode.labelId else mode.labelEn,
                selected = prefs.adaptiveDeviceMode == mode,
                onClick = { viewModel.setAdaptiveDeviceMode(mode) },
                modifier = Modifier.testTag("adaptive_mode_${mode.id}"),
              )
            }
          }

          Spacer(Modifier.height(12.dp))
          DrxPrimaryButton(
            label = strings.customizationCenterTitle,
            icon = Icons.Default.Palette,
            onClick = onOpenCustomization,
            modifier = Modifier.fillMaxWidth().testTag("settings_customization_btn"),
          )
        }
      }
    }

    // 2. FLOATING CONTROLS
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "2. Kontrol Mengambang" else "2. Floating Controls")
        DrxGlassCard(accentColor = drxColors.electricBlue, cornerRadius = 22.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "DRX Control Island",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text =
                  if (isIndo) "Profil: ${prefs.quickOverlayProfile.name} • Sisi ${if (prefs.floatingEdgeSide == 1) "Kanan" else "Kiri"}"
                  else "Profile: ${prefs.quickOverlayProfile.name} • ${if (prefs.floatingEdgeSide == 1) "Right" else "Left"} edge",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            DrxStatusPill(
              text = if (prefs.floatingSidebarEnabled) "ON" else "OFF",
              color = if (prefs.floatingSidebarEnabled) drxColors.optimalGreen else drxColors.mutedText,
            )
          }
          Spacer(Modifier.height(12.dp))
          DrxSecondaryButton(
            label = strings.toolSidebarTitle,
            icon = Icons.Default.PictureInPictureAlt,
            onClick = onOpenSidebarSettings,
            modifier = Modifier.fillMaxWidth().testTag("settings_floating_controls_btn"),
          )
          Spacer(Modifier.height(8.dp))
          DrxSecondaryButton(
            label =
              if (isIndo) "DRX Streak Pet (${if (prefs.streakPetEnabled) "Aktif" else "Nonaktif"})"
              else "DRX Streak Pet (${if (prefs.streakPetEnabled) "Active" else "Off"})",
            icon = Icons.Default.Pets,
            onClick = onOpenStreakPet,
            modifier = Modifier.fillMaxWidth().testTag("settings_streak_pet_btn"),
          )
        }
      }
    }

    // 3. GAMING TOOLS
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "3. Pengalaman & Alat Gaming" else "3. Gaming Tools")
        DrxGlassCard(accentColor = drxColors.electricBlue, cornerRadius = 22.dp) {
          SettingToggleRow(
            label = strings.launchAnimEnabledLabel,
            checked = prefs.launchAnimationEnabled,
            onCheckedChange = { viewModel.setLaunchAnimationEnabled(it) },
            modifier = Modifier.testTag("launch_anim_switch"),
          )

          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(strings.launchAnimQualityLabel, style = MaterialTheme.typography.titleSmall)
            Text(
              text = strings.qualityLabel(prefs.launchAnimationQuality),
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LaunchAnimationQuality.entries.forEach { q ->
              DrxFilterPill(
                label = strings.qualityLabel(q),
                selected = prefs.launchAnimationQuality == q,
                onClick = { viewModel.setLaunchAnimationQuality(q) },
                modifier = Modifier.weight(1f).testTag("quality_${q.id}"),
              )
            }
          }

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          SettingToggleRow(
            label = strings.launchSoundEnabledLabel,
            checked = prefs.launchSoundEnabled,
            onCheckedChange = { viewModel.setLaunchSoundEnabled(it) },
            modifier = Modifier.testTag("launch_sound_switch"),
          )
          SettingToggleRow(
            label = if (isIndo) "Pre-Game Check Sebelum Main" else "Pre-Game Check Before Launch",
            checked = prefs.preGameCheckBeforeLaunch,
            onCheckedChange = { viewModel.setPreGameCheckBeforeLaunch(it) },
          )

          DrxHairlineDivider(modifier = Modifier.padding(vertical = 10.dp))
          Text(
            text = strings.smartAutomationTitle,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = drxColors.neonCyan,
          )
          Spacer(Modifier.height(4.dp))
          SettingToggleRow(
            label = strings.autoFpsBoosterTitle,
            checked = prefs.autoFpsBoosterEnabled,
            onCheckedChange = { viewModel.setAutoFpsBoosterEnabled(it) },
            modifier = Modifier.testTag("settings_auto_fps_switch"),
          )
          SettingToggleRow(
            label = if (isIndo) "Pulihkan Profil Saat Keluar Game" else "Auto-Restore Profile on Session Exit",
            checked = prefs.autoRestoreProfileOnExit,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoRestoreProfileOnExit = it) },
            modifier = Modifier.testTag("smart_auto_restore_switch"),
          )
          SettingToggleRow(
            label = if (isIndo) "Hentikan HUD Otomatis Saat Sesi Usai" else "Auto-Stop HUD on Session End",
            checked = prefs.autoStopHudOnSessionEnd,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoStopHudOnSessionEnd = it) },
            modifier = Modifier.testTag("smart_auto_stop_hud_switch"),
          )
          SettingToggleRow(
            label = if (isIndo) "Anjuran Hemat Baterai Otomatis" else "Low Battery Saver Prompt",
            checked = prefs.autoLowBatterySaverPrompt,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoLowBatterySaverPrompt = it) },
          )
          SettingToggleRow(
            label = if (isIndo) "Peringatan Termal Otomatis" else "Auto Thermal Warning",
            checked = prefs.autoThermalWarningEnabled,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoThermalWarningEnabled = it) },
          )
          SettingToggleRow(
            label = if (isIndo) "Ringkasan Otomatis Pasca-Sesi" else "Auto Post-Session Report",
            checked = prefs.autoPostSessionReportEnabled,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoPostSessionReportEnabled = it) },
          )
          SettingToggleRow(
            label = if (isIndo) "Peringatan Penyimpanan Menipis" else "Auto Low Storage Alert",
            checked = prefs.autoLowStorageAlertEnabled,
            onCheckedChange = { viewModel.setSmartAutomationConfig(autoLowStorageAlertEnabled = it) },
          )
        }
      }
    }

    // 4. NOTIFICATIONS
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "4. Notifikasi & Pengumuman" else "4. Notifications")
        DrxGlassCard(cornerRadius = 22.dp) {
          SettingToggleRow(
            label = strings.boostNotifLabel,
            checked = prefs.boostNotificationsEnabled,
            onCheckedChange = { viewModel.setBoostNotifications(it) },
          )
          SettingToggleRow(
            label = strings.timerNotifLabel,
            checked = prefs.timerNotificationsEnabled,
            onCheckedChange = { viewModel.setTimerNotifications(it) },
          )
        }

        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          highlighted = prefs.announcementsEnabled,
          cornerRadius = 20.dp,
          onClick = onOpenAnnouncementCenter,
          modifier = Modifier.testTag("settings_announcement_center_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.NotificationsActive,
              contentDescription = strings.announcementCenterTitle,
              tint = drxColors.neonCyan,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(strings.announcementCenterTitle, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                DrxStatusPill(
                  text = if (prefs.announcementsEnabled) "ON" else "OFF",
                  color =
                    if (prefs.announcementsEnabled) drxColors.optimalGreen
                    else drxColors.warningAmber,
                )
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text =
                  if (isIndo) "Otomatis Acak • WorkManager"
                  else "Automatic Random • WorkManager",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.announcementCenterTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          highlighted = prefs.gameNotificationViewerEnabled,
          cornerRadius = 20.dp,
          onClick = onOpenGameNotifications,
          modifier = Modifier.testTag("settings_game_notifications_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Notifications,
              contentDescription = strings.gameNotificationsTitle,
              tint = drxColors.neonCyan,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(strings.gameNotificationsTitle, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.width(8.dp))
                DrxStatusPill(
                  text = if (prefs.gameNotificationViewerEnabled) "ON" else "OFF",
                  color =
                    if (prefs.gameNotificationViewerEnabled) drxColors.optimalGreen
                    else drxColors.warningAmber,
                )
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.gameNotificationsSub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.gameNotificationsTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        DrxGlassCard(
          accentColor = drxColors.optimalGreen,
          cornerRadius = 20.dp,
          onClick = onOpenSecurityPrivacy,
          modifier = Modifier.testTag("settings_security_privacy_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.Shield,
              contentDescription = strings.securityPrivacyTitle,
              tint = drxColors.optimalGreen,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.securityPrivacyTitle, style = MaterialTheme.typography.titleMedium)
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.securityPrivacySub,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.securityPrivacyTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // 5. CAPTURE SETTINGS
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "5. Pengaturan Tangkapan" else "5. Capture Settings")
        DrxGlassCard(cornerRadius = 22.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isIndo) "Hitung Mundur Rekam" else "Recorder Countdown Delay",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text = if (prefs.recorderCountdownSec == 0) (if (isIndo) "Mati (0s)" else "Off (0s)") else "${prefs.recorderCountdownSec}s",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0, 3, 5).forEach { sec ->
              DrxFilterPill(
                label = if (sec == 0) (if (isIndo) "Mati" else "Off") else "${sec}s",
                selected = prefs.recorderCountdownSec == sec,
                onClick = { viewModel.setRecorderCountdownSec(sec) },
                modifier = Modifier.weight(1f).testTag("settings_recorder_countdown_${sec}s"),
              )
            }
          }
          DrxHairlineDivider(modifier = Modifier.padding(vertical = 12.dp))
          Text(
            text =
              if (isIndo) "Folder MediaStore: Pictures/DRXGameBooster/Screenshot & Movies/DRXGameBooster/ScreenRecorder"
              else "MediaStore Paths: Pictures/DRXGameBooster/Screenshot & Movies/DRXGameBooster/ScreenRecorder",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxSecondaryButton(
              label = "Screenshot",
              icon = Icons.Default.CameraAlt,
              onClick = onOpenCaptureStudio,
              modifier = Modifier.weight(1f),
            )
            DrxSecondaryButton(
              label = "Pro Recorder",
              icon = Icons.Default.FiberManualRecord,
              onClick = onOpenProRecorder,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // 6. PERFORMANCE MONITORING
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "6. Pemantauan Performa" else "6. Performance Monitoring")
        DrxGlassCard(accentColor = drxColors.neonCyan, cornerRadius = 22.dp) {
          SettingToggleRow(
            label = if (isIndo) "Telemetri Perangkat Langsung" else "Live Hardware Telemetry Loop",
            checked = isMonitoringActive,
            onCheckedChange = { next ->
              if (onToggleMonitoring != null) onToggleMonitoring(next)
              else viewModel.setDeviceMonitoringActive(next)
            },
            switchModifier = Modifier.testTag("settings_perf_monitoring_switch"),
          )
          Spacer(Modifier.height(6.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                if (isIndo) "Interval HUD: ${prefs.quickOverlayProfile.pollingIntervalMs}ms"
                else "Polling Interval: ${prefs.quickOverlayProfile.pollingIntervalMs}ms",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            DrxStatusPill(
              text = if (isMonitoringActive) "LIVE" else "PAUSED",
              color = if (isMonitoringActive) drxColors.optimalGreen else drxColors.warningAmber,
            )
          }
          Spacer(Modifier.height(10.dp))
          DrxSecondaryButton(
            label = strings.toolMonitorTitle,
            icon = Icons.Default.MonitorHeart,
            onClick = onOpenDeviceMonitor,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }

    // 7. PERMISSIONS
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = "7. ${strings.permissionManagerTitle}")
        DrxGlassCard(cornerRadius = 22.dp) {
          permissionStates.forEachIndexed { idx, perm ->
            if (idx > 0) {
              DrxHairlineDivider(modifier = Modifier.padding(vertical = 8.dp))
            }
            val title =
              when (perm.key) {
                "overlay" ->
                  if (isIndo) "Tampilkan Di Atas Aplikasi Lain (Floating Sidebar)"
                  else "Display Over Other Apps (Floating Sidebar)"
                "write_settings" ->
                  if (isIndo) "Ubah Pengaturan Sistem (Kecerahan / Rotasi)"
                  else "Modify System Settings (Brightness / Rotation)"
                "dnd" ->
                  if (isIndo) "Akses Kebijakan Jangan Ganggu (DND)"
                  else "Do Not Disturb Policy Access"
                "usage_stats" ->
                  if (isIndo) "Akses Penggunaan (Waktu Main & Analitik App)"
                  else "Usage Stats (Playtime & App Analytics)"
                "record_audio" ->
                  if (isIndo) "Mikrofon (Voice Studio & Pratinjau)"
                  else "Microphone (Voice Studio & Preview)"
                else ->
                  if (isIndo) "Notifikasi (Alert Boost & Timer)"
                  else "Notifications (Boost & Timer Alerts)"
              }
            Row(
              modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                DrxStatusPill(
                  text = if (perm.granted) strings.permissionGranted else strings.grantPermission,
                  color = if (perm.granted) drxColors.optimalGreen else drxColors.warningAmber,
                )
              }
              if (!perm.granted) {
                Spacer(Modifier.width(8.dp))
                DrxSecondaryButton(
                  label = strings.grantPermission,
                  onClick = {
                    when (perm.key) {
                      "overlay" -> viewModel.tweaksManager.openOverlayPermissionSettings()
                      "write_settings" -> viewModel.tweaksManager.openWriteSettingsPermission()
                      "dnd" -> viewModel.tweaksManager.openDndPolicySettings()
                      "usage_stats" -> viewModel.tweaksManager.openUsageAccessSettings()
                      "record_audio" ->
                        runCatching {
                          runtimePermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }.onFailure {
                          settingsBanner =
                            (if (isIndo) "Gagal membuka dialog izin mikrofon." else "Unable to launch microphone permission dialog.") to true
                        }
                      "notifications" ->
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                          runCatching {
                            runtimePermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                          }.onFailure {
                            settingsBanner =
                              (if (isIndo) "Gagal membuka dialog izin notifikasi." else "Unable to launch notification permission dialog.") to true
                          }
                        }
                    }
                  },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }
        }
      }
    }

    // 8. STORAGE & PRIVACY
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "8. Penyimpanan & Privasi" else "8. Storage & Privacy")
        DrxGroupedCard(cornerRadius = 22.dp) {
          SettingsLinkRow(
            icon = Icons.Default.Storage,
            title = strings.storageInspectorTitle,
            subtitle = strings.storageInspectorSub,
            accent = drxColors.electricBlue,
            onClick = onOpenStorageInspector,
          )
          DrxHairlineDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp))
          SettingsLinkRow(
            icon = Icons.Default.PhotoLibrary,
            title = "DRX Media Gallery",
            subtitle = if (isIndo) "Screenshot, MP4 & pembersihan SAF" else "Screenshots, MP4 & SAF cleanup",
            accent = drxColors.neonCyan,
            onClick = onOpenMediaGallery,
          )
        }

        DrxNotificationBanner(
          title = strings.privacySectionTitle,
          body = strings.privacyZeroDataNote,
          accentColor = drxColors.optimalGreen,
          icon = Icons.Default.Shield,
        )

        DrxGlassCard(cornerRadius = 20.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            DrxSecondaryButton(
              label = strings.clearHistoryBtn,
              onClick = { showClearHistoryConfirm = true },
              modifier = Modifier.weight(1f).testTag("settings_clear_history_btn"),
            )
            DrxPrimaryButton(
              label = strings.resetSettingsBtn,
              accentColor = drxColors.alertCrimson,
              onClick = { showResetSettingsConfirm = true },
              modifier = Modifier.weight(1f).testTag("settings_reset_all_btn"),
            )
          }
        }
      }
    }

    // 9. ABOUT & PROFILE
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(title = if (isIndo) "9. Profil & Tentang Aplikasi" else "9. Profile & About")
        DrxGroupedCard(cornerRadius = 20.dp) {
          SettingsLinkRow(
            icon = Icons.Default.VerifiedUser,
            title = strings.premiumTitle,
            subtitle =
              when {
                isPermanentVip -> strings.premiumVipBadge
                isPremiumActive -> strings.premiumActiveBadge
                !signedInEmail.isNullOrBlank() -> if (isIndo) "Akun Google Terhubung" else "Google Account Linked"
                else -> strings.premiumGoogleRequiredTitle
              },
            accent = if (isPermanentVip || isPremiumActive) drxColors.optimalGreen else drxColors.neonCyan,
            onClick = onOpenPremium,
          )
          DrxHairlineDivider(modifier = Modifier.padding(start = 52.dp, end = 16.dp))
          SettingsLinkRow(
            icon = Icons.Default.Person,
            title = strings.navProfile,
            subtitle = "${strings.profileName(prefs.activeProfile)} • Boosts: ${prefs.totalBoostCount}",
            accent = drxColors.electricBlue,
            onClick = onOpenProfileHub,
          )
        }
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          cornerRadius = 20.dp,
          onClick = onOpenAbout,
          modifier = Modifier.testTag("settings_about_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            DrxLogoBadge(size = 48.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.aboutTitle, style = MaterialTheme.typography.labelMedium, color = drxColors.neonCyan)
              Text(
                "DRXGameBooster v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                "DerreX • Supported by Nanay",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.aboutTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }

        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          cornerRadius = 20.dp,
          onClick = onOpenUpdateCenter,
          modifier = Modifier.testTag("settings_update_center_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              imageVector = Icons.Default.SystemUpdate,
              contentDescription = strings.updateCenterTitle,
              tint = drxColors.neonCyan,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(strings.updateCenterTitle, style = MaterialTheme.typography.titleMedium)
              Text(
                text = "v${BuildConfig.VERSION_NAME} (Build #${BuildConfig.VERSION_CODE}) • ${strings.updateCenterSub}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.updateCenterTitle,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
  }

  if (showClearHistoryConfirm) {
    DrxCustomModal(
      title = strings.clearHistoryBtn,
      onDismiss = { showClearHistoryConfirm = false },
    ) {
      Text(
        text =
          if (isIndo) "Hapus seluruh riwayat sesi bermain, statistik, dan catatan boost lokal?"
          else "Clear all saved gaming session history, statistics, and local boost logs?",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { showClearHistoryConfirm = false },
          modifier = Modifier.weight(1f),
        )
        DrxDangerButton(
          label = strings.clearHistoryBtn,
          onClick = {
            viewModel.clearHistory()
            showClearHistoryConfirm = false
            settingsBanner =
              (if (isIndo) "Riwayat sesi & statistik lokal telah dihapus." else "Local session history & statistics cleared.") to false
          },
          modifier = Modifier.weight(1f).testTag("confirm_clear_history_btn"),
        )
      }
    }
  }

  if (showResetSettingsConfirm) {
    DrxCustomModal(
      title = strings.resetSettingsBtn,
      onDismiss = { showResetSettingsConfirm = false },
    ) {
      Text(
        text =
          if (isIndo) "Kembalikan semua setelan tema, wallpaper, overlay, dan notifikasi ke default?"
          else "Restore all theme, wallpaper, overlay, and notification preferences to defaults?",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Spacer(Modifier.height(14.dp))
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        DrxSecondaryButton(
          label = if (isIndo) "Batal" else "Cancel",
          onClick = { showResetSettingsConfirm = false },
          modifier = Modifier.weight(1f),
        )
        DrxDangerButton(
          label = strings.resetSettingsBtn,
          onClick = {
            viewModel.resetAllSettings()
            showResetSettingsConfirm = false
            settingsBanner =
              (if (isIndo) "Semua preferensi berhasil diatur ulang ke default." else "All preferences restored to defaults.") to false
          },
          modifier = Modifier.weight(1f).testTag("confirm_reset_settings_btn"),
        )
      }
    }
  }
}

@Composable
private fun SettingsLinkRow(
  icon: ImageVector,
  title: String,
  subtitle: String,
  accent: Color,
  onClick: () -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .minimumInteractiveComponentSize()
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(21.dp))
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(
        subtitle,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Icon(
      imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
