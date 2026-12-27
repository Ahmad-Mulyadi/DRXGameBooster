package com.example.ui.screens

import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FloatingTriggerStyle
import com.example.data.model.HudDisplayMode
import com.example.data.model.LanguageMode
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.LocalStrings
import com.example.system.FloatingOverlayStatus
import com.example.system.SmartFloatingSessionState
import com.example.system.TimeAndSizeFormatters
import com.example.system.safeRoundToInt
import com.example.ui.theme.DrxBoostNowButton
import com.example.ui.theme.DrxCustomModal
import com.example.ui.theme.DrxCustomProgressBar
import com.example.ui.theme.DrxCustomSlider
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
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun BoosterScreen(
  telemetry: SystemTelemetry,
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val activity = LocalActivity.current

  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val permissionStates by viewModel.permissionStates.collectAsStateWithLifecycle()
  val canWriteSettings =
    permissionStates.find { it.key == "write_settings" }?.granted
      ?: viewModel.tweaksManager.canWriteSystemSettings()
  val dndGranted =
    permissionStates.find { it.key == "dnd" }?.granted
      ?: viewModel.tweaksManager.isDndPolicyGranted()
  val immersiveEnabled by viewModel.immersiveEnabled.collectAsStateWithLifecycle()
  val dndEnabled by viewModel.dndEnabled.collectAsStateWithLifecycle()
  val autoRotateEnabled by viewModel.autoRotateEnabled.collectAsStateWithLifecycle()
  val isBoosting by viewModel.isBoosting.collectAsStateWithLifecycle()
  val autoFpsState by viewModel.autoFpsBoostState.collectAsStateWithLifecycle()

  var brightnessPct by remember(telemetry.displayInfo.brightnessPercent) {
    mutableIntStateOf(telemetry.displayInfo.brightnessPercent)
  }
  var autoBrightness by remember { mutableStateOf(false) }
  var mediaVol by remember {
    mutableIntStateOf(viewModel.tweaksManager.getStreamVolumePercent(AudioManager.STREAM_MUSIC))
  }
  var ringVol by remember {
    mutableIntStateOf(viewModel.tweaksManager.getStreamVolumePercent(AudioManager.STREAM_RING))
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent),
    contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.smartBoosterTitle,
        subtitle = strings.profileName(prefs.activeProfile),
        onBack = onBack,
      )
    }

    item {
      DrxNotificationBanner(
        title = "Android System Policy",
        body = strings.androidHonestyNote,
        accentColor = drxColors.warningAmber,
        icon = Icons.Default.Info,
      )
    }

    item {
      DrxGlassCard(accentColor = drxColors.neonCyan, highlighted = true) {
        val availMb = telemetry.memoryInfo.availBytes / (1024L * 1024L)
        val totalMb = telemetry.memoryInfo.totalBytes / (1024L * 1024L)
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "RAM: $availMb / $totalMb MB Free",
            style = MaterialTheme.typography.titleMedium,
          )
          DrxStatusPill(
            text = "Heap ${telemetry.memoryInfo.appHeapUsedMb.safeRoundToInt()} MB",
            color = drxColors.neonCyan,
          )
        }
        Spacer(Modifier.height(10.dp))
        DrxCustomProgressBar(progress = telemetry.memoryInfo.usedPercent / 100f)
        Spacer(Modifier.height(14.dp))
        DrxBoostNowButton(
          label = if (isBoosting) strings.boostingLabel else strings.boostNowBtn,
          isBoosting = isBoosting,
          animationsEnabled = prefs.animationsEnabled,
          onClick = { viewModel.performSmartBoost(activity) },
          modifier = Modifier.testTag("booster_optimize_button"),
        )
      }
    }

    // Auto FPS Booster (Anti-Cheat Safe)
    item {
      DrxGlassCard(
        accentColor = if (autoFpsState.isActive) drxColors.optimalGreen else drxColors.electricBlue,
        highlighted = autoFpsState.isActive,
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(strings.autoFpsBoosterTitle, style = MaterialTheme.typography.titleMedium)
              DrxStatusPill(
                text = strings.autoFpsAntiCheatBadge,
                color = drxColors.optimalGreen,
              )
            }
            Spacer(Modifier.height(4.dp))
            Text(
              text = strings.autoFpsBoosterSubtitle,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.width(8.dp))
          DrxCustomSwitch(
            checked = prefs.autoFpsBoosterEnabled,
            onCheckedChange = { viewModel.setAutoFpsBoosterEnabled(it) },
            modifier = Modifier.testTag("auto_fps_booster_switch"),
          )
        }
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxStatusPill(
            text =
              if (autoFpsState.isActive) "${strings.autoFpsActiveLabel} • ${autoFpsState.effectiveTargetFps} FPS"
              else strings.autoFpsStandbyLabel,
            color = if (autoFpsState.isActive) drxColors.optimalGreen else drxColors.neonCyan,
          )
          if (autoFpsState.isActive && autoFpsState.activeGameName.isNotBlank()) {
            Text(
              text = autoFpsState.activeGameName,
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.iceBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (autoFpsState.activeActions.isNotEmpty()) {
          Spacer(Modifier.height(8.dp))
          autoFpsState.activeActions.forEach { actionLine ->
            Text(
              text = "• $actionLine",
              style = DrxTypographyTokens.caption,
              color = drxColors.iceBlue,
            )
          }
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text = strings.autoFpsAntiCheatNote,
          style = DrxTypographyTokens.caption,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    // Display & Immersion
    item {
      DrxGlassCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(strings.brightnessControl, style = MaterialTheme.typography.titleSmall)
            Text("$brightnessPct%", style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
          }
          if (!canWriteSettings) {
            DrxSecondaryButton(
              label = strings.grantPermission,
              onClick = { viewModel.tweaksManager.openWriteSettingsPermission() },
              modifier = Modifier.height(48.dp),
            )
          }
        }
        DrxCustomSlider(
          value = brightnessPct.toFloat(),
          onValueChange = { v ->
            brightnessPct = v.safeRoundToInt(50)
            viewModel.setBrightness(brightnessPct, autoBrightness, activity)
          },
          valueRange = 5f..100f,
        )

        Spacer(Modifier.height(6.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(6.dp))
        SettingToggleRow(
          label = strings.autoBrightness,
          checked = autoBrightness,
          onCheckedChange = {
            autoBrightness = it
            viewModel.setBrightness(brightnessPct, it, activity)
          },
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = strings.rotationControl,
          checked = autoRotateEnabled,
          onCheckedChange = { viewModel.setAutoRotation(it) },
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = strings.immersiveMode,
          checked = immersiveEnabled,
          onCheckedChange = { viewModel.setImmersiveMode(activity, it) },
        )
      }
    }

    // Do Not Disturb & Volume
    item {
      DrxGlassCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(strings.dndMode, style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            DrxStatusPill(
              text =
                if (dndGranted) strings.permissionGranted
                else strings.grantPermission,
              color =
                if (dndGranted) drxColors.optimalGreen
                else drxColors.warningAmber,
            )
          }
          if (dndGranted) {
            DrxCustomSwitch(
              checked = dndEnabled,
              onCheckedChange = { viewModel.toggleDoNotDisturb(it) },
            )
          } else {
            DrxPrimaryButton(
              label = strings.grantPermission,
              onClick = { viewModel.tweaksManager.openDndPolicySettings() },
              modifier = Modifier.height(48.dp),
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.mediaVolume, style = MaterialTheme.typography.titleSmall)
          Text("$mediaVol%", style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
        }
        DrxCustomSlider(
          value = mediaVol.toFloat(),
          onValueChange = { v ->
            mediaVol = v.safeRoundToInt(50)
            viewModel.tweaksManager.setStreamVolumePercent(AudioManager.STREAM_MUSIC, mediaVol)
          },
          valueRange = 0f..100f,
        )

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.ringVolume, style = MaterialTheme.typography.titleSmall)
          Text("$ringVol%", style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
        }
        DrxCustomSlider(
          value = ringVol.toFloat(),
          onValueChange = { v ->
            ringVol = v.safeRoundToInt(50)
            viewModel.tweaksManager.setStreamVolumePercent(AudioManager.STREAM_RING, ringVol)
          },
          valueRange = 0f..100f,
        )
      }
    }

    // System Settings Shortcuts
    item {
      DrxGlassCard {
        DrxSectionHeader(title = strings.systemShortcuts)
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxSecondaryButton(
            label = "Wi-Fi",
            onClick = { viewModel.tweaksManager.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) },
            modifier = Modifier.weight(1f),
          )
          DrxSecondaryButton(
            label = "Display",
            onClick = { viewModel.tweaksManager.openSystemSettings(Settings.ACTION_DISPLAY_SETTINGS) },
            modifier = Modifier.weight(1f),
          )
          DrxSecondaryButton(
            label = "App Info",
            onClick = { viewModel.tweaksManager.openSystemSettings(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) },
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
fun FloatingSidebarScreen(
  prefs: DrxUserPrefs,
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val permissionStates by viewModel.permissionStates.collectAsStateWithLifecycle()
  val hasOverlay =
    permissionStates.find { it.key == "overlay" }?.granted
      ?: viewModel.tweaksManager.canDrawOverlays()
  val hasUsageAccess =
    permissionStates.find { it.key == "usage_stats" }?.granted
      ?: viewModel.tweaksManager.hasUsageStatsPermission()
  val installedApps by viewModel.installedApps.collectAsStateWithLifecycle()
  val floatingShortcuts by viewModel.floatingShortcuts.collectAsStateWithLifecycle()
  val overlayStatus by viewModel.floatingOverlayStatus.collectAsStateWithLifecycle()
  val smartSession by viewModel.smartFloatingSession.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  var nowElapsedMs by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
  LaunchedEffect(smartSession.hasLiveSession, smartSession.state) {
    nowElapsedMs = SystemClock.elapsedRealtime()
    while (smartSession.hasLiveSession) {
      delay(1000L)
      nowElapsedMs = SystemClock.elapsedRealtime()
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.refreshBatteryOptimizationState()
    viewModel.refreshSystemStates()
    nowElapsedMs = SystemClock.elapsedRealtime()
  }

  var showPinModal by remember { mutableStateOf(false) }
  var showDiagnosticsModal by remember { mutableStateOf(false) }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("floating_sidebar_list"),
    contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.sidebarControlTitle,
        subtitle = "DRX Control Island 2.0 • Persistent Gaming HUD",
        onBack = onBack,
      )
    }

    // Overlay Permission
    item {
      DrxGlassCard(accentColor = drxColors.electricBlue) {
        Text(strings.overlayExplanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxStatusPill(
            text = if (hasOverlay) strings.permissionGranted else strings.grantPermission,
            color = if (hasOverlay) drxColors.optimalGreen else drxColors.warningAmber,
          )
          if (!hasOverlay) {
            DrxPrimaryButton(
              label = strings.grantPermission,
              onClick = { viewModel.tweaksManager.openOverlayPermissionSettings() },
              modifier = Modifier.height(48.dp).testTag("grant_overlay_button"),
            )
          }
        }
      }
    }

    // Smart Floating Session & Usage Access Lifecycle Status
    item {
      val hudStatusColor =
        when (overlayStatus.status) {
          FloatingOverlayStatus.RUNNING -> drxColors.optimalGreen
          FloatingOverlayStatus.INITIALIZING,
          FloatingOverlayStatus.RECOVERING -> drxColors.neonCyan
          FloatingOverlayStatus.PERMISSION_REQUIRED -> drxColors.warningAmber
          FloatingOverlayStatus.UNSUPPORTED,
          FloatingOverlayStatus.STOPPED -> drxColors.alertCrimson
        }
      val sessionBadgeColor =
        when (smartSession.state) {
          SmartFloatingSessionState.GAME_ACTIVE -> drxColors.optimalGreen
          SmartFloatingSessionState.TEMPORARILY_BACKGROUND -> drxColors.warningAmber
          SmartFloatingSessionState.SESSION_ENDED -> drxColors.silver
          SmartFloatingSessionState.INACTIVE -> drxColors.silver
        }
      DrxGlassCard(
        accentColor = hudStatusColor,
        highlighted = overlayStatus.status == FloatingOverlayStatus.RUNNING || smartSession.hasLiveSession,
        modifier = Modifier.testTag("live_floating_hud_status_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = strings.liveHudStatusTitle,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
          )
          DrxStatusPill(
            text = overlayStatus.status.name,
            color = hudStatusColor,
            modifier = Modifier.testTag("floating_hud_status_pill"),
          )
        }

        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (isIndo) "Status Smart Floating Session"
                else "Smart Floating Session",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text =
                if (!smartSession.gameName.isNullOrBlank()) {
                  "${smartSession.gameName} (${smartSession.gamePackage.orEmpty()})"
                } else {
                  if (isIndo) "Belum ada sesi game aktif"
                  else "No active game session"
                },
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(8.dp))
          DrxStatusPill(
            text = smartSession.formatStatusBanner(nowElapsedMs, isIndo = isIndo),
            color = sessionBadgeColor,
            modifier = Modifier.testTag("smart_session_status_pill"),
          )
        }

        if (smartSession.hasLiveSession) {
          Spacer(Modifier.height(10.dp))
          DrxSecondaryButton(
            label = if (isIndo) "Akhiri Sesi Floating Game" else "End Game Session",
            icon = Icons.Default.Stop,
            onClick = { viewModel.endFloatingGameSession() },
            modifier = Modifier.fillMaxWidth().testTag("end_floating_session_button"),
          )
        }

        if (overlayStatus.recoveryCount > 0 || overlayStatus.windowErrorCount > 0) {
          Spacer(Modifier.height(8.dp))
          val recTime =
            if (overlayStatus.lastRecoveryAtMs > 0L) {
              TimeAndSizeFormatters.formatDateTimeWithZone(overlayStatus.lastRecoveryAtMs, isIndo)
            } else {
              "-"
            }
          Text(
            text =
              if (isIndo) {
                "Pemulihan: ${overlayStatus.recoveryCount}x ($recTime) • Error WindowManager: ${overlayStatus.windowErrorCount}x"
              } else {
                "Recoveries: ${overlayStatus.recoveryCount}x ($recTime) • WindowManager errors: ${overlayStatus.windowErrorCount}x"
              },
            style = DrxTypographyTokens.caption,
            color = drxColors.neonCyan,
          )
        }

        Spacer(Modifier.height(10.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(10.dp))

        // Usage Access status & explanation
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isIndo) "Izin Usage Access (Deteksi Game)" else "Usage Access (Game Detection)",
              style = MaterialTheme.typography.titleSmall,
            )
            Text(
              text =
                if (hasUsageAccess) {
                  if (isIndo) "Aktif: HUD otomatis muncul di game & bersembunyi di Home/WhatsApp/Browser."
                  else "Active: HUD auto-shows in games and hides on Home, WhatsApp, or Browser."
                } else {
                  if (isIndo) "Aktifkan Usage Access agar DRX akurat mendeteksi perpindahan game & launcher tanpa AccessibilityService."
                  else "Enable Usage Access so DRX detects foreground games vs Home/apps without AccessibilityService."
                },
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.width(8.dp))
          DrxStatusPill(
            text = if (hasUsageAccess) strings.permissionGranted else strings.grantPermission,
            color = if (hasUsageAccess) drxColors.optimalGreen else drxColors.warningAmber,
            modifier = Modifier.testTag("usage_access_status_pill"),
          )
        }
        Spacer(Modifier.height(8.dp))
        DrxSecondaryButton(
          label = if (isIndo) "Buka Pengaturan Usage Access" else "Open Usage Access Settings",
          icon = Icons.Default.Security,
          onClick = { viewModel.openUsageAccessSettings() },
          modifier = Modifier.fillMaxWidth().testTag("open_usage_access_button"),
        )

        Spacer(Modifier.height(10.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(strings.batteryOptimizationTitle, style = MaterialTheme.typography.titleSmall)
            Text(
              text =
                if (overlayStatus.isBatteryOptimizationIgnored) {
                  if (isIndo) "Layanan foreground HUD diizinkan berjalan di latar belakang."
                  else "Foreground HUD service is exempt from Android battery limits."
                } else {
                  if (isIndo) "Disarankan setel ke Unrestricted agar HUD tidak dihentikan OS."
                  else "Recommend setting Unrestricted so Android does not kill the HUD."
                },
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          Spacer(Modifier.width(8.dp))
          DrxStatusPill(
            text =
              if (overlayStatus.isBatteryOptimizationIgnored) strings.batteryUnrestrictedLabel
              else strings.batteryRestrictedLabel,
            color =
              if (overlayStatus.isBatteryOptimizationIgnored) drxColors.optimalGreen
              else drxColors.warningAmber,
          )
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxSecondaryButton(
            label = strings.openBatterySettingsBtn,
            icon = Icons.Default.BatteryAlert,
            onClick = { viewModel.openBatteryOptimizationSettings() },
            modifier = Modifier.weight(1f).testTag("open_battery_settings_btn"),
          )
          DrxPrimaryButton(
            label = strings.restartFloatingHudBtn,
            icon = Icons.Default.Refresh,
            accentColor = drxColors.neonCyan,
            enabled = hasOverlay,
            onClick = { viewModel.restartFloatingHud() },
            modifier = Modifier.weight(1f).testTag("restart_floating_hud_btn"),
          )
        }
      }
    }

    // 90s Auto-Stop Rule & Smart Session Notice
    item {
      DrxNotificationBanner(
        title =
          if (isIndo) "Aturan Smart Session 90 Detik & Anti-Mengganggu"
          else "90-Second Smart Session & Auto-Hide Rule",
        body =
          if (isIndo) {
            "Membuka aplikasi (mis. WhatsApp/Browser) langsung dari Peluncur Floating HUD mempertahankan HUD tetap aktif. Namun berpindah langsung ke Home atau aplikasi lain di luar HUD menyembunyikan HUD dan memulai hitung mundur 90 detik."
          } else {
            "Opening apps (e.g., WhatsApp/Browser) directly from the Floating HUD launcher keeps the HUD active. Switching directly to Home or unrelated apps hides the HUD and starts the 90s exit countdown."
          },
        accentColor = drxColors.neonCyan,
        icon = Icons.Default.Info,
      )
    }

    // Back Gesture Guidance Banner
    item {
      DrxNotificationBanner(
        title = "Edge Swipe & Android Back Gesture",
        body = strings.edgeGestureConflictNote,
        accentColor = drxColors.electricBlue,
        icon = Icons.Default.Info,
      )
    }

    // Edge Handle & Activation
    item {
      DrxGlassCard(accentColor = drxColors.neonCyan, highlighted = prefs.floatingSidebarEnabled) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(strings.enableSidebar, style = MaterialTheme.typography.titleMedium)
            Text(
              if (isIndo) "Geser atau ketuk handle tipis di tepi layar untuk Control Island"
              else "Swipe handle or tap to open translucent Control Island",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          DrxCustomSwitch(
            checked = prefs.floatingSidebarEnabled,
            enabled = hasOverlay,
            onCheckedChange = { viewModel.setFloatingSidebar(it) },
            modifier = Modifier.testTag("floating_sidebar_switch"),
          )
        }

        Spacer(Modifier.height(14.dp))
        Text(
          text = if (isIndo) "Gaya Pemicu Floating HUD" else "Floating HUD Trigger Style",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          FloatingTriggerStyle.entries.forEach { triggerStyle ->
            DrxFilterPill(
              label = if (isIndo) triggerStyle.labelId else triggerStyle.labelEn,
              selected = prefs.floatingTriggerStyle == triggerStyle,
              onClick = { viewModel.setFloatingTriggerStyle(triggerStyle) },
              modifier = Modifier.weight(1f).testTag("trigger_style_${triggerStyle.id}"),
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        Text(strings.edgeSideLabel, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxFilterPill(
            label = strings.edgeLeftLabel,
            selected = prefs.floatingEdgeSide == 0,
            onClick = {
              viewModel.setFloatingEdgeConfig(
                edgeSide = 0,
                handleThicknessDp = prefs.floatingHandleThicknessDp,
                handleAlpha = prefs.floatingHandleAlpha,
                autoHide = prefs.floatingAutoHide,
                haptics = prefs.floatingHapticsEnabled,
                swipeSensitivity = prefs.floatingSwipeSensitivity,
              )
            },
            modifier = Modifier.weight(1f),
          )
          DrxFilterPill(
            label = strings.edgeRightLabel,
            selected = prefs.floatingEdgeSide == 1,
            onClick = {
              viewModel.setFloatingEdgeConfig(
                edgeSide = 1,
                handleThicknessDp = prefs.floatingHandleThicknessDp,
                handleAlpha = prefs.floatingHandleAlpha,
                autoHide = prefs.floatingAutoHide,
                haptics = prefs.floatingHapticsEnabled,
                swipeSensitivity = prefs.floatingSwipeSensitivity,
              )
            },
            modifier = Modifier.weight(1f),
          )
        }

        Spacer(Modifier.height(12.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.handleThicknessLabel, style = MaterialTheme.typography.titleSmall)
          Text("${prefs.floatingHandleThicknessDp} dp", style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
        }
        DrxCustomSlider(
          value = prefs.floatingHandleThicknessDp.toFloat(),
          onValueChange = { th ->
            viewModel.setFloatingEdgeConfig(
              edgeSide = prefs.floatingEdgeSide,
              handleThicknessDp = th.safeRoundToInt(14),
              handleAlpha = prefs.floatingHandleAlpha,
              autoHide = prefs.floatingAutoHide,
              haptics = prefs.floatingHapticsEnabled,
              swipeSensitivity = prefs.floatingSwipeSensitivity,
            )
          },
          valueRange = 8f..24f,
        )

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.handleOpacityLabel, style = MaterialTheme.typography.titleSmall)
          Text("${(prefs.floatingHandleAlpha * 100).safeRoundToInt(85)}%", style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
        }
        DrxCustomSlider(
          value = prefs.floatingHandleAlpha,
          onValueChange = { ha ->
            viewModel.setFloatingEdgeConfig(
              edgeSide = prefs.floatingEdgeSide,
              handleThicknessDp = prefs.floatingHandleThicknessDp,
              handleAlpha = ha,
              autoHide = prefs.floatingAutoHide,
              haptics = prefs.floatingHapticsEnabled,
              swipeSensitivity = prefs.floatingSwipeSensitivity,
            )
          },
          valueRange = 0.25f..1.0f,
        )

        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.swipeSensitivityLabel, style = MaterialTheme.typography.titleSmall)
          Text(String.format(Locale.US, "%.1fx", prefs.floatingSwipeSensitivity), style = DrxTypographyTokens.numericReadout, color = drxColors.neonCyan)
        }
        DrxCustomSlider(
          value = prefs.floatingSwipeSensitivity,
          onValueChange = { sens ->
            viewModel.setFloatingEdgeConfig(
              edgeSide = prefs.floatingEdgeSide,
              handleThicknessDp = prefs.floatingHandleThicknessDp,
              handleAlpha = prefs.floatingHandleAlpha,
              autoHide = prefs.floatingAutoHide,
              haptics = prefs.floatingHapticsEnabled,
              swipeSensitivity = sens,
            )
          },
          valueRange = 0.6f..1.5f,
        )
      }
    }

    // Gestures, Animation Speed & Overlay Behavior
    item {
      DrxGlassCard {
        SettingToggleRow(
          label = strings.autoHideHandleLabel,
          checked = prefs.floatingAutoHide,
          onCheckedChange = { ah ->
            viewModel.setFloatingEdgeConfig(
              edgeSide = prefs.floatingEdgeSide,
              handleThicknessDp = prefs.floatingHandleThicknessDp,
              handleAlpha = prefs.floatingHandleAlpha,
              autoHide = ah,
              haptics = prefs.floatingHapticsEnabled,
              swipeSensitivity = prefs.floatingSwipeSensitivity,
            )
          },
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = strings.hapticsLabel,
          checked = prefs.floatingHapticsEnabled,
          onCheckedChange = { hap ->
            viewModel.setFloatingEdgeConfig(
              edgeSide = prefs.floatingEdgeSide,
              handleThicknessDp = prefs.floatingHandleThicknessDp,
              handleAlpha = prefs.floatingHandleAlpha,
              autoHide = prefs.floatingAutoHide,
              haptics = hap,
              swipeSensitivity = prefs.floatingSwipeSensitivity,
            )
          },
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = if (isIndo) "Geser Posisi Handle (Long-Press Drag)" else "Draggable Floating Handle",
          description =
            if (isIndo) "Tahan handle untuk memindahkan posisi vertikal dan tepi layar"
            else "Long-press handle to reposition along the left or right screen edge",
          checked = prefs.floatingGestureDragEnabled,
          onCheckedChange = { viewModel.setFloatingGestureAndAnimConfig(dragEnabled = it) },
          switchModifier = Modifier.testTag("floating_gesture_drag_switch"),
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = if (isIndo) "Geser ke Dalam untuk Membuka Panel" else "Swipe Handle Inward to Expand",
          description =
            if (isIndo) "Nonaktifkan jika ingin hanya membuka panel melalui ketukan"
            else "Disable to open Control Island exclusively via single tap",
          checked = prefs.floatingGestureSwipeExpandEnabled,
          onCheckedChange = { viewModel.setFloatingGestureAndAnimConfig(swipeExpandEnabled = it) },
          switchModifier = Modifier.testTag("floating_gesture_swipe_switch"),
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label =
            if (isIndo) "Auto Game Control (Tampil di Game Saja)"
            else "Auto Game Control (Show in Games Only)",
          description =
            if (isIndo) "Tampilkan Floating HUD otomatis saat game berjalan & sembunyikan di launcher/aplikasi lain"
            else "Automatically show Floating HUD during gameplay and hide in launcher or non-game apps",
          checked = prefs.floatingAutoGameControlEnabled,
          onCheckedChange = { viewModel.setFloatingAutoGameControl(it) },
          switchModifier = Modifier.testTag("floating_auto_game_control_switch"),
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = strings.autoCloseFloatingOnExitLabel,
          description = strings.autoCloseFloatingOnExitDesc,
          checked = prefs.floatingAutoCloseOnExit,
          onCheckedChange = { viewModel.setFloatingAutoCloseOnExit(it) },
          switchModifier = Modifier.testTag("floating_auto_close_switch"),
        )
        DrxHairlineDivider()
        SettingToggleRow(
          label = if (isIndo) "Kurangi Gerakan Animasi HUD" else "Reduce HUD Motion",
          description =
            if (isIndo) "Menampilkan dan menutup Control Island secara instan"
            else "Show and collapse Control Island immediately without spring motion",
          checked = !prefs.animationsEnabled,
          onCheckedChange = { reduce -> viewModel.setAnimationsEnabled(!reduce) },
          switchModifier = Modifier.testTag("floating_reduce_motion_switch"),
        )

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(
            text = if (isIndo) "Kecepatan Animasi HUD" else "HUD Animation Speed",
            style = MaterialTheme.typography.titleSmall,
          )
          Text(
            text = String.format(Locale.US, "%.1fx", prefs.floatingAnimationSpeed),
            style = DrxTypographyTokens.numericReadout,
            color = drxColors.neonCyan,
          )
        }
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0.7f to "0.7x", 1.0f to "1.0x", 1.3f to "1.3x").forEach { (speed, label) ->
            DrxFilterPill(
              label = label,
              selected = kotlin.math.abs(prefs.floatingAnimationSpeed - speed) < 0.08f,
              onClick = { viewModel.setFloatingGestureAndAnimConfig(animationSpeed = speed) },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // Visible Telemetry Stats Selection & Appearance
    item {
      val statChoices = listOf(
        "FPS" to "FPS",
        "CPU" to "CPU",
        "RAM" to "RAM",
        "BATTERY" to if (isIndo) "Baterai" else "Battery",
        "TEMP" to if (isIndo) "Suhu" else "Temp",
        "NETWORK" to if (isIndo) "Jaringan" else "Network",
      )
      DrxGlassCard {
        Text(
          text = if (isIndo) "Statistik Terlihat di Floating HUD" else "Visible Floating HUD Stats",
          style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text =
            if (isIndo) "Pilih metrik real-time yang ditampilkan di Control Island (minimal 1 aktif)"
            else "Select which real-time telemetry metrics appear in Control Island (keep at least 1)",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(10.dp))
        statChoices.chunked(3).forEachIndexed { rowIdx, chunk ->
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            chunk.forEach { (statKey, statLabel) ->
              val selected = prefs.floatingVisibleStats.contains(statKey)
              DrxFilterPill(
                label = statLabel,
                selected = selected,
                onClick = {
                  val next = prefs.floatingVisibleStats.toMutableSet()
                  if (selected) {
                    if (next.size > 1) {
                      next.remove(statKey)
                    }
                  } else {
                    next.add(statKey)
                  }
                  viewModel.setFloatingVisibleStats(next)
                },
                modifier = Modifier.weight(1f).testTag("stat_chip_$statKey"),
              )
            }
          }
          if (rowIdx == 0) Spacer(Modifier.height(8.dp))
        }

        Spacer(Modifier.height(14.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text(strings.panelTransparency, style = MaterialTheme.typography.titleSmall)
          Text(
            "${(prefs.floatingAlpha * 100).safeRoundToInt(90)}%",
            style = DrxTypographyTokens.numericReadout,
            color = drxColors.neonCyan,
          )
        }
        DrxCustomSlider(
          value = prefs.floatingAlpha,
          onValueChange = { alpha -> viewModel.updateFloatingAppearance(alpha, prefs.floatingScale) },
          valueRange = 0.35f..1.0f,
        )

        Spacer(Modifier.height(8.dp))
        Text(strings.panelSize, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf(0.85f to "Compact", 1.0f to "Normal", 1.18f to "Large").forEach { (scale, label) ->
            DrxFilterPill(
              label = label,
              selected = kotlin.math.abs(prefs.floatingScale - scale) < 0.05f,
              onClick = { viewModel.updateFloatingAppearance(prefs.floatingAlpha, scale) },
              modifier = Modifier.weight(1f),
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        DrxSecondaryButton(
          label = "${strings.resetPosition} (Y=${prefs.floatingPosY})",
          onClick = { viewModel.resetFloatingPosition() },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }

    // Live Performance HUD Overlay Controls
    item {
      DrxGlassCard(accentColor = drxColors.electricBlue, highlighted = prefs.hudOverlayEnabled) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text("DRX Live Performance HUD", style = MaterialTheme.typography.titleMedium)
            Text(
              text =
                if (prefs.deviceMonitoringActive) {
                  "Translucent draggable capsule showing real UI FPS, RAM, thermal & network"
                } else {
                  "Live monitoring is currently paused (HUD shows PAUSED until resumed)"
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          DrxCustomSwitch(
            checked = prefs.hudOverlayEnabled,
            enabled = hasOverlay,
            onCheckedChange = { viewModel.setHudOverlayConfig(enabled = it) },
            modifier = Modifier.testTag("hud_overlay_switch"),
          )
        }

        Spacer(Modifier.height(12.dp))
        Text("HUD Capsule Mode", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          HudDisplayMode.entries.forEach { mode ->
            DrxFilterPill(
              label = mode.label,
              selected = prefs.hudMode == mode,
              onClick = { viewModel.setHudOverlayConfig(mode = mode) },
              modifier = Modifier.weight(1f),
            )
          }
        }

        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
          Text("HUD Opacity", style = MaterialTheme.typography.titleSmall)
          Text(
            "${(prefs.hudOpacity * 100).safeRoundToInt(90)}%",
            style = DrxTypographyTokens.numericReadout,
            color = drxColors.neonCyan,
          )
        }
        DrxCustomSlider(
          value = prefs.hudOpacity,
          onValueChange = { viewModel.setHudOverlayConfig(opacity = it) },
          valueRange = 0.35f..1.0f,
        )

        DrxHairlineDivider()
        SettingToggleRow(
          label = "Auto-Hide HUD When Idle",
          description = "Fades capsule to subtle chip after inactivity",
          checked = prefs.hudAutoHide,
          onCheckedChange = { viewModel.setHudOverlayConfig(autoHide = it) },
        )
      }
    }

    // DRX Floating Diagnostics Card
    item {
      DrxGlassCard(accentColor = drxColors.neonCyan) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isIndo) "DRX Floating Diagnostics" else "DRX Floating Diagnostics",
              style = MaterialTheme.typography.titleMedium,
            )
            Text(
              text =
                if (isIndo) {
                  "Overlay: ${if (hasOverlay) "OK" else "Belum"} • Usage: ${if (hasUsageAccess) "OK" else "Belum"} • Error WM: ${overlayStatus.windowErrorCount} • Recovery: ${overlayStatus.recoveryCount}"
                } else {
                  "Overlay: ${if (hasOverlay) "OK" else "Missing"} • Usage: ${if (hasUsageAccess) "OK" else "Missing"} • WM Errors: ${overlayStatus.windowErrorCount} • Recoveries: ${overlayStatus.recoveryCount}"
                },
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          DrxStatusPill(
            text = "${overlayStatus.diagnosticEntries.size} logs",
            color = drxColors.neonCyan,
          )
        }
        Spacer(Modifier.height(10.dp))
        if (overlayStatus.diagnosticEntries.isEmpty()) {
          Text(
            text =
              if (isIndo) "Belum ada log siklus sesi atau WindowManager."
              else "No session lifecycle or WindowManager diagnostic events yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        } else {
          overlayStatus.diagnosticEntries.takeLast(5).reversed().forEach { entry ->
            Text(
              text = entry.formatLine(),
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
          }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxPrimaryButton(
            label = if (isIndo) "Lihat Semua Log" else "Open Diagnostics",
            icon = Icons.Default.BugReport,
            accentColor = drxColors.neonCyan,
            onClick = { showDiagnosticsModal = true },
            modifier = Modifier.weight(1f).testTag("open_floating_diagnostics_btn"),
          )
          DrxSecondaryButton(
            label = if (isIndo) "Bersihkan" else "Clear Logs",
            icon = Icons.Default.DeleteOutline,
            onClick = { viewModel.clearFloatingDiagnostics() },
            modifier = Modifier.weight(1f).testTag("clear_floating_diagnostics_btn"),
          )
        }
      }
    }

    // Pinned Floating Apps
    item {
      DrxGlassCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(strings.pinnedFloatingAppsTitle, style = MaterialTheme.typography.titleMedium)
          DrxPrimaryButton(
            label = strings.addFloatingAppBtn,
            icon = Icons.Default.Add,
            onClick = {
              viewModel.scanInstalledGames(autoSeed = false)
              showPinModal = true
            },
            modifier = Modifier.height(48.dp).testTag("add_floating_app_button"),
          )
        }
        Spacer(Modifier.height(8.dp))
        Text(
          text = floatingShortcuts.joinToString(" • ") { it.defaultLabel },
          style = MaterialTheme.typography.bodySmall,
          color = drxColors.silver,
        )
      }
    }
  }

  if (showDiagnosticsModal) {
    DrxCustomModal(
      title = "DRX Floating Diagnostics",
      onDismiss = { showDiagnosticsModal = false },
    ) {
      Column(modifier = Modifier.fillMaxWidth()) {
        Text(
          text =
            if (isIndo) {
              "Ringkasan: ${overlayStatus.status.name} | Sesi: ${smartSession.state.name} | Error WM: ${overlayStatus.windowErrorCount}"
            } else {
              "Summary: ${overlayStatus.status.name} | Session: ${smartSession.state.name} | WM Errors: ${overlayStatus.windowErrorCount}"
            },
          style = DrxTypographyTokens.caption,
          color = drxColors.neonCyan,
        )
        Spacer(Modifier.height(8.dp))
        LazyColumn(
          modifier = Modifier.height(340.dp).fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          val entries = overlayStatus.diagnosticEntries.reversed()
          if (entries.isEmpty()) {
            item {
              Text(
                text = if (isIndo) "Tidak ada log tersimpan." else "No diagnostic entries recorded.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          } else {
            items(entries) { entry ->
              DrxGlassCard(contentPadding = PaddingValues(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  DrxStatusPill(
                    text = entry.category.name,
                    color = drxColors.electricBlue,
                  )
                  val statusMeta = listOfNotNull(entry.sessionState, entry.overlayState).joinToString(" / ")
                  if (statusMeta.isNotEmpty()) {
                    Text(
                      text = statusMeta,
                      style = DrxTypographyTokens.caption,
                      color = drxColors.neonCyan,
                    )
                  }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                  text = entry.formatLine(),
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          }
        }
        Spacer(Modifier.height(10.dp))
        DrxSecondaryButton(
          label = if (isIndo) "Hapus Log Diagnostik" else "Clear Diagnostic Logs",
          icon = Icons.Default.DeleteOutline,
          onClick = { viewModel.clearFloatingDiagnostics() },
          modifier = Modifier.fillMaxWidth(),
        )
      }
    }
  }

  if (showPinModal) {
    DrxCustomModal(
      title = strings.pinnedFloatingAppsTitle,
      onDismiss = { showPinModal = false },
    ) {
      LazyColumn(
        modifier = Modifier.height(340.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        items(installedApps.take(40), key = { it.packageName }) { app ->
          val pinned = prefs.floatingPinnedApps.contains(app.packageName)
          val iconBmp = remember(app.packageName) { viewModel.loadAppIcon(app.packageName) }
          DrxGlassCard(
            highlighted = pinned,
            onClick = { viewModel.togglePinnedFloatingApp(app.packageName) },
            contentPadding = PaddingValues(12.dp),
          ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (iconBmp != null) {
                Image(
                  bitmap = iconBmp,
                  contentDescription = app.appName,
                  modifier = Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)),
                )
              } else {
                Icon(Icons.Default.SportsEsports, contentDescription = app.appName, tint = drxColors.electricBlue, modifier = Modifier.size(34.dp))
              }
              Spacer(Modifier.width(10.dp))
              Column(modifier = Modifier.weight(1f)) {
                Text(app.appName, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(app.packageName, style = DrxTypographyTokens.caption, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              if (pinned) {
                Icon(Icons.Default.Check, contentDescription = "Pinned", tint = drxColors.neonCyan)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
fun SettingToggleRow(
  label: String,
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  description: String? = null,
  switchModifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(label, style = MaterialTheme.typography.titleSmall)
      if (!description.isNullOrBlank()) {
        Spacer(Modifier.height(2.dp))
        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
    Spacer(Modifier.width(12.dp))
    DrxCustomSwitch(checked = checked, onCheckedChange = onCheckedChange, modifier = switchModifier)
  }
}
