package com.example.ui.screens

import android.content.Intent
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FiberManualRecord
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.MainRoutes
import com.example.data.db.GameEntity
import com.example.data.model.BoostReport
import com.example.data.model.DevicePerformanceState
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.GameHealthBadge
import com.example.data.model.GamingProfile
import com.example.data.model.GlobalGamingStatistics
import com.example.data.model.LanguageMode
import com.example.data.model.MediaGalleryItem
import com.example.data.model.MediaItemType
import com.example.data.model.SystemTelemetry
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.LocalStrings
import com.example.system.DrxMediaStorageManager
import com.example.system.FloatingOverlayStatusTracker
import com.example.system.FloatingSidebarService
import com.example.system.OtaFetchErrorKind
import com.example.system.ScreenRecorderService
import com.example.system.ScreenRecorderStateHolder
import com.example.data.model.PetAnimationState
import com.example.data.model.StreakPetStateSnapshot
import com.example.system.TimeAndSizeFormatters
import com.example.system.UpdatePolicyEngine
import com.example.system.safeRoundToInt
import com.example.system.sanitizeFinite
import com.example.ui.components.StreakPetCharacterArtwork
import com.example.ui.theme.DrxAetherPerformanceRing
import com.example.ui.theme.DrxBoostNowButton
import com.example.ui.theme.DrxCustomProgressBar
import com.example.ui.theme.DrxDangerButton
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxInfoTooltipIcon
import com.example.ui.theme.DrxLogoBadge
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStaggeredEntrance
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.theme.rememberDrxAnimatedInt
import com.example.ui.theme.rememberDrxConditionalPulseAlpha
import com.example.ui.viewmodel.ActiveGameSession
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateUiState
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Suppress("UNUSED_PARAMETER")
@Composable
fun DashboardScreen(
  telemetry: SystemTelemetry,
  prefs: DrxUserPrefs,
  games: List<GameEntity>,
  isBoosting: Boolean,
  boostReport: BoostReport?,
  activeSession: ActiveGameSession?,
  viewModel: DrxMainViewModel,
  onNavigateGames: () -> Unit,
  onNavigateProfile: () -> Unit,
  onNavigateSettings: () -> Unit,
  onNavigateTool: (String) -> Unit,
  onNavigateUpdateLog: () -> Unit = {},
  onNavigateTools: () -> Unit = {},
  globalStats: GlobalGamingStatistics? = null,
  onOpenGameStats: (String) -> Unit = {},
  onOpenCustomization: () -> Unit = {},
  updateUiState: DrxUpdateUiState? = null,
  unreadGameNotifsCount: Int = 0,
  onDownloadUpdate: () -> Unit = {},
  onLaterUpdate: () -> Unit = {},
  isPremiumActive: Boolean = false,
  isPermanentVip: Boolean = false,
  onOpenPremium: () -> Unit = {},
  streakPetSnapshot: StreakPetStateSnapshot? = null,
  onOpenStreakPet: () -> Unit = {},
) {
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val activity = LocalActivity.current
  val context = LocalContext.current
  val recState by ScreenRecorderStateHolder.state.collectAsStateWithLifecycle()
  val perfState by viewModel.devicePerformanceState.collectAsStateWithLifecycle()
  val isMonitoringActive by viewModel.isDeviceMonitoringActive.collectAsStateWithLifecycle()
  val autoProfileBanner by viewModel.lastAutoAppliedProfileBanner.collectAsStateWithLifecycle()
  val remoteAnnouncements by viewModel.remoteAnnouncements.collectAsStateWithLifecycle()
  val gameHealthScore by viewModel.gameHealthScore.collectAsStateWithLifecycle()
  val autoFpsState by viewModel.autoFpsBoostState.collectAsStateWithLifecycle()
  val honestFps by viewModel.honestFpsSnapshot.collectAsStateWithLifecycle()
  val smartAlerts by viewModel.smartAlerts.collectAsStateWithLifecycle()
  val recentSessions by viewModel.recentSessions.collectAsStateWithLifecycle()
  val crashReports by viewModel.crashReports.collectAsStateWithLifecycle()
  val overlaySnapshot by FloatingOverlayStatusTracker.state.collectAsStateWithLifecycle()

  var latestMediaItem by remember { mutableStateOf<MediaGalleryItem?>(null) }
  LaunchedEffect(recState.lastSavedVideo?.uriString, recState.lastCapturedScreenshot?.uriString) {
    val videoAsGallery =
      recState.lastSavedVideo?.let { video ->
        MediaGalleryItem(
          uriString = video.uriString,
          displayName = video.displayName,
          type = MediaItemType.VIDEO,
          sizeBytes = video.sizeBytes,
          timestampMs = video.timestampMs,
          durationSec = video.durationSec,
        )
      }
    val screenshot = recState.lastCapturedScreenshot
    val latestFromState =
      listOfNotNull(videoAsGallery, screenshot).maxByOrNull { it.timestampMs }
    latestMediaItem =
      latestFromState
        ?: withContext(Dispatchers.IO) {
          runCatching { DrxMediaStorageManager.loadGalleryItems(context).firstOrNull() }.getOrNull()
        }
  }

  val unreadRemoteCount =
    remember(remoteAnnouncements) {
      remoteAnnouncements.count { it.enabled && !it.isRead && !it.isDismissed }
    }
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
  val ramPct = telemetry.memoryInfo.usedPercent.sanitizeFinite(0f)
  val uiFpsInt = telemetry.uiFps.safeRoundToInt(60)
  val refreshHzInt = telemetry.displayInfo.refreshRateHz.safeRoundToInt(60).coerceAtLeast(1)
  val readinessPct =
    remember(uiFpsInt, refreshHzInt, ramPct, tempC, telemetry.memoryInfo.lowMemory) {
      val fpsFactor = ((uiFpsInt.toFloat() / refreshHzInt.toFloat()) * 40f).coerceIn(10f, 40f)
      val ramFactor = (((100f - ramPct) / 100f) * 35f).coerceIn(5f, 35f)
      val tempFactor =
        when {
          tempC >= 43f -> 8f
          tempC >= 39f -> 16f
          else -> 25f
        }
      (fpsFactor + ramFactor + tempFactor).safeRoundToInt(82).coerceIn(18, 100)
    }
  val animReadiness = rememberDrxAnimatedInt(readinessPct, animationsEnabled = prefs.animationsEnabled)

  val timeGreeting =
    remember(isIndo) {
      val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
      when {
        hour < 11 -> if (isIndo) "Selamat Pagi" else "Good Morning"
        hour < 15 -> if (isIndo) "Selamat Siang" else "Good Afternoon"
        hour < 19 -> if (isIndo) "Selamat Sore" else "Good Evening"
        else -> if (isIndo) "Selamat Malam" else "Good Evening"
      }
    }
  val deviceModelLabel =
    remember {
      Build.MODEL?.trim()?.takeIf { it.isNotBlank() }?.take(18) ?: "Android"
    }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("home_dashboard_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    // SECTION A: HEADER (DRX Logo, Version & VIP/Device Badges, Greeting, Notifications / Profile / Settings)
    item {
      Column(modifier = Modifier.fillMaxWidth().testTag("home_header_section")) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxLogoBadge(size = 44.dp)
          Spacer(Modifier.width(12.dp))
          Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
              Text(
                text = strings.appName,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(Modifier.width(6.dp))
              Surface(
                shape = RoundedCornerShape(50),
                color = drxColors.electricBlue.copy(alpha = 0.16f),
                contentColor = drxColors.iceBlue,
                border = BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.36f)),
                modifier = Modifier.testTag("home_version_pill"),
              ) {
                Text(
                  text = "v${BuildConfig.VERSION_NAME}",
                  style = MaterialTheme.typography.labelSmall,
                  color = drxColors.iceBlue,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
              Spacer(Modifier.width(5.dp))
              val badgeAccent =
                when {
                  isPermanentVip -> drxColors.neonCyan
                  isPremiumActive -> drxColors.optimalGreen
                  else -> drxColors.warningAmber
                }
              Surface(
                shape = RoundedCornerShape(50),
                color = badgeAccent.copy(alpha = 0.16f),
                contentColor = badgeAccent,
                border = BorderStroke(1.dp, badgeAccent.copy(alpha = 0.42f)),
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable(onClick = onOpenPremium)
                    .testTag("home_premium_pill"),
              ) {
                Text(
                  text =
                    when {
                      isPermanentVip -> "VIP"
                      isPremiumActive -> "PRO"
                      else -> "GO PRO"
                    },
                  style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                  color = badgeAccent,
                  modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                )
              }
            }
            Spacer(Modifier.height(2.dp))
            Text(
              text = "$timeGreeting • $deviceModelLabel",
              style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
              color = drxColors.iceBlue,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = strings.greetingSubtitle,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(6.dp))
          HeaderActionButton(
            icon = Icons.Default.Notifications,
            contentDescription = strings.gameNotificationsTitle,
            badgeDot = unreadGameNotifsCount > 0,
            onClick = { onNavigateTool(ToolRoutes.GAME_NOTIFICATIONS) },
            modifier = Modifier.testTag("home_notifs_button"),
          )
          Spacer(Modifier.width(6.dp))
          HeaderActionButton(
            icon = Icons.Default.Person,
            contentDescription = strings.navProfile,
            onClick = onNavigateProfile,
            modifier = Modifier.testTag("home_header_profile_btn"),
          )
          Spacer(Modifier.width(6.dp))
          HeaderActionButton(
            icon = Icons.Default.Settings,
            contentDescription = strings.settingsTitle,
            onClick = onNavigateSettings,
            modifier = Modifier.testTag("home_settings_button"),
          )
        }
      }
    }

    // Contextual Maintenance / Smart Alerts / Update Offer (shown only when active)
    if (prefs.remoteMaintenanceEnabled) {
      item {
        DrxMaintenanceBanner(
          title = prefs.remoteMaintenanceTitle,
          description = prefs.remoteMaintenanceDesc,
          eta = prefs.remoteMaintenanceEta,
          onOpenDetail = { onNavigateTool(MainRoutes.ANNOUNCEMENT_CENTER) },
        )
      }
    }

    if (smartAlerts.isNotEmpty()) {
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          smartAlerts.take(2).forEach { alert ->
            val alertColor =
              when (alert.severity) {
                "CRITICAL" -> drxColors.alertCrimson
                "WARNING" -> drxColors.warningAmber
                else -> drxColors.neonCyan
              }
            DrxGlassCard(
              accentColor = alertColor,
              highlighted = alert.severity != "INFO",
              cornerRadius = 18.dp,
              contentPadding = PaddingValues(12.dp),
              onClick = { onNavigateTool(alert.actionRoute) },
              modifier = Modifier.testTag("home_smart_alert_${alert.id}"),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Icon(
                  imageVector = if (alert.severity == "INFO") Icons.Default.AutoAwesome else Icons.Default.Warning,
                  contentDescription = alert.title,
                  tint = alertColor,
                  modifier = Modifier.size(18.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                  Text(
                    text = alert.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                  Text(
                    text = alert.message,
                    style = DrxTypographyTokens.caption,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
                DrxStatusPill(text = alert.actionLabel, color = alertColor)
              }
            }
          }
        }
      }
    }

    val availableTarget = updateUiState?.selectedManifest
    val hasUpdateFetchError =
      updateUiState?.errorKind != null && updateUiState.errorKind != OtaFetchErrorKind.NONE
    val hasValidUpdatePayload =
      (availableTarget?.downloadUrl?.isNotBlank() == true) ||
        (updateUiState?.stagedApkFile?.exists() == true)
    if (updateUiState?.isUpdateAvailable == true &&
      !hasUpdateFetchError &&
      !updateUiState.isOffline &&
      hasValidUpdatePayload &&
      availableTarget != null &&
      availableTarget.versionCode > BuildConfig.VERSION_CODE
    ) {
      item {
        DrxGlassCard(
          accentColor = drxColors.optimalGreen,
          highlighted = true,
          cornerRadius = 24.dp,
          modifier = Modifier.testTag("home_update_available_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = "DRX Update Available",
                tint = drxColors.optimalGreen,
                modifier = Modifier.size(22.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = "DRX UPDATE AVAILABLE",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground,
              )
            }
            DrxStatusPill(text = "NEW VERSION", color = drxColors.optimalGreen)
          }

          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Current: v${BuildConfig.VERSION_NAME} • Latest: v${availableTarget.versionName}",
              style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
              color = drxColors.neonCyan,
              modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            DrxStatusPill(
              text = "NEW UPDATE",
              color = drxColors.electricBlue,
              modifier = Modifier.testTag("home_quick_updates_tile"),
            )
          }
          if (availableTarget.fileSizeBytes > 0L) {
            Spacer(Modifier.height(2.dp))
            Text(
              text = "APK Size: ${TimeAndSizeFormatters.formatBytesAuto(availableTarget.fileSizeBytes)}",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val summaryBullet =
            remember(availableTarget.releaseNotes) {
              UpdatePolicyEngine.parseReleaseNotesLines(availableTarget.releaseNotes).firstOrNull().orEmpty()
            }
          if (summaryBullet.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
              text = "What's New: $summaryBullet",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
              softWrap = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
          Spacer(Modifier.height(12.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxSecondaryButton(
              label = if (isIndo) "Lihat Update" else "View Update",
              icon = Icons.Default.Update,
              onClick = { onNavigateTool(ToolRoutes.UPDATE_CENTER) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("home_update_view_btn"),
            )
            val dlLabel =
              if (updateUiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                if (isIndo) "Pasang Update" else "Install Update"
              } else {
                if (isIndo) "Unduh Update" else "Download Update"
              }
            DrxPrimaryButton(
              label = dlLabel,
              icon = Icons.Default.Download,
              accentColor = drxColors.optimalGreen,
              onClick = onDownloadUpdate,
              modifier = Modifier.weight(1f).height(48.dp).testTag("home_update_download_btn"),
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxSecondaryButton(
              label = strings.releaseNotesBtn,
              icon = Icons.Default.Description,
              onClick = { onNavigateTool(ToolRoutes.UPDATE_NEWS) },
              modifier = Modifier.weight(1f).height(48.dp).testTag("home_update_release_notes_btn"),
            )
            if (updateUiState.policyState != UpdateOfferPolicyState.MANDATORY_REQUIRED) {
              DrxSecondaryButton(
                label = strings.updateLaterBtn,
                onClick = onLaterUpdate,
                modifier = Modifier.weight(1f).height(48.dp).testTag("home_update_later_btn"),
              )
            }
          }
        }
      }
    }

    // SECTION B: GAMING OVERVIEW (Readiness Cockpit + Boost/Profile + Registered Games/Playtime/HUD Status)
    if (activeSession != null) {
      item {
        DrxGlassCard(
          accentColor = drxColors.optimalGreen,
          highlighted = true,
          cornerRadius = 24.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              DrxStatusPill(text = strings.activeSessionBanner, color = drxColors.optimalGreen)
              Spacer(Modifier.height(6.dp))
              Text(
                text = activeSession.gameName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              var nowSessionMs by remember(activeSession.sessionId) {
                mutableLongStateOf(System.currentTimeMillis())
              }
              LaunchedEffect(activeSession.sessionId) {
                while (true) {
                  nowSessionMs = System.currentTimeMillis()
                  delay(1000L)
                }
              }
              val elapsedMs = (nowSessionMs - activeSession.startedAtMs).coerceAtLeast(0L)
              Text(
                text = "${TimeAndSizeFormatters.formatDurationCompact(elapsedMs, isIndo)} • ${strings.profileName(activeSession.profileUsed)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Spacer(Modifier.width(12.dp))
            DrxPrimaryButton(
              label = strings.stopSaveSession,
              icon = Icons.Default.Stop,
              accentColor = drxColors.optimalGreen,
              onClick = { viewModel.stopAndSaveActiveSession() },
              modifier = Modifier.testTag("stop_session_button"),
            )
          }
        }
      }
    }

    if (autoFpsState.isActive) {
      item {
        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          highlighted = true,
          cornerRadius = 22.dp,
          onClick = { onNavigateTool(ToolRoutes.BOOSTER) },
          modifier = Modifier.testTag("home_auto_fps_active_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DrxStatusPill(
                  text = "${strings.autoFpsActiveLabel} • ${autoFpsState.effectiveTargetFps} FPS",
                  color = drxColors.optimalGreen,
                )
                DrxStatusPill(text = strings.autoFpsAntiCheatBadge, color = drxColors.neonCyan)
              }
              Spacer(Modifier.height(6.dp))
              Text(
                text = autoFpsState.activeGameName.ifBlank { strings.autoFpsBoosterTitle },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              if (autoFpsState.activeActions.isNotEmpty()) {
                Text(
                  text = autoFpsState.activeActions.first(),
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
          }
        }
      }
    }

    item {
      val heroPulse =
        rememberDrxConditionalPulseAlpha(
          isPulsing = prefs.gamingModeActive,
          animationsEnabled = prefs.animationsEnabled,
        )
      DrxStaggeredEntrance(index = 0, animationsEnabled = prefs.animationsEnabled) {
        val heroShape = RoundedCornerShape(28.dp)
        val ringAccent =
          when {
            tempC >= 42f -> drxColors.alertCrimson
            tempC >= 37f -> drxColors.warningAmber
            else -> drxColors.neonCyan
          }
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(heroShape)
              .background(
                Brush.verticalGradient(
                  listOf(drxColors.elevatedSurface.copy(alpha = 0.94f), drxColors.cardSurface.copy(alpha = 0.96f))
                )
              )
              .drawBehind {
                drawCircle(
                  brush =
                    Brush.radialGradient(
                      colors = listOf(drxColors.electricBlue.copy(alpha = 0.22f), Color.Transparent),
                      center = Offset(size.width * 0.22f, size.height * 0.36f),
                      radius = size.width * 0.56f,
                    ),
                  radius = size.width * 0.56f,
                  center = Offset(size.width * 0.22f, size.height * 0.36f),
                )
              }
              .border(
                1.dp,
                Brush.verticalGradient(listOf(drxColors.iceBlue.copy(alpha = 0.28f), drxColors.glassBorder)),
                heroShape,
              )
              .padding(18.dp)
              .testTag("home_gaming_overview_hero")
        ) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.heroEyebrow,
                style = MaterialTheme.typography.labelMedium,
                color = drxColors.iceBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
              Spacer(Modifier.width(8.dp))
              Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                val (perfText, perfColor) =
                  when (perfState) {
                    DevicePerformanceState.READY -> strings.perfStateReady to drxColors.optimalGreen
                    DevicePerformanceState.MONITORING -> strings.perfStateMonitoring to drxColors.neonCyan
                    DevicePerformanceState.THERMAL_WARNING -> strings.perfStateThermalWarning to drxColors.alertCrimson
                    DevicePerformanceState.LIMITED_MONITORING -> strings.perfStateLimitedMonitoring to drxColors.warningAmber
                    DevicePerformanceState.DEVICE_IDLE -> strings.perfStateDeviceIdle to MaterialTheme.colorScheme.onSurfaceVariant
                  }
                DrxStatusPill(
                  text = perfText,
                  color = perfColor,
                  modifier = Modifier.testTag("home_perf_status_pill"),
                )
                DrxStatusPill(
                  text = if (prefs.gamingModeActive) strings.gamingModeActive else strings.gamingModeStandby,
                  color = if (prefs.gamingModeActive) drxColors.optimalGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier =
                    Modifier
                      .alpha(heroPulse)
                      .clip(RoundedCornerShape(50))
                      .clickable { viewModel.setGamingModeActive(!prefs.gamingModeActive) }
                      .testTag("gaming_mode_pill"),
                )
              }
            }

            Spacer(Modifier.height(14.dp))

            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier =
                  Modifier
                    .clip(CircleShape)
                    .clickable { onNavigateTool(ToolRoutes.MONITOR) }
                    .testTag("home_perf_ring"),
              ) {
                DrxAetherPerformanceRing(
                  scorePercent = readinessPct,
                  accentColor = ringAccent,
                  animationsEnabled = prefs.animationsEnabled,
                  ringSize = 112.dp,
                ) {
                  Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                      text = "$animReadiness%",
                      style = DrxTypographyTokens.statNumberCompact.copy(fontSize = 24.sp),
                      color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                      text = if (isMonitoringActive) "${uiFpsInt} FPS" else "PAUSED",
                      style = MaterialTheme.typography.labelSmall,
                      color = if (isMonitoringActive) drxColors.iceBlue else drxColors.warningAmber,
                    )
                  }
                }
              }

              Spacer(Modifier.width(14.dp))

              Column(modifier = Modifier.weight(1f)) {
                Text(
                  text = strings.heroHeadline,
                  style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                  text = strings.heroDescription,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  MiniHeroChip(label = "${refreshHzInt} Hz", accent = drxColors.neonCyan)
                  MiniHeroChip(label = "${String.format(Locale.US, "%.0f", tempC)}°C", accent = ringAccent)
                  MiniHeroChip(label = "${ramPct.safeRoundToInt()}% RAM", accent = drxColors.electricBlue)
                }
              }
            }

            Spacer(Modifier.height(14.dp))

            val coreProfiles =
              listOf(
                GamingProfile.PERFORMANCE,
                GamingProfile.BALANCED,
                GamingProfile.BATTERY_SAVER,
              )
            Surface(
              shape = RoundedCornerShape(50),
              color = drxColors.secondaryBg.copy(alpha = 0.85f),
              contentColor = MaterialTheme.colorScheme.onSurface,
              border = BorderStroke(1.dp, drxColors.glassBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth().padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                coreProfiles.forEach { profile ->
                  val selected = prefs.activeProfile == profile
                  Surface(
                    modifier =
                      Modifier
                        .weight(1f)
                        .height(38.dp)
                        .clip(RoundedCornerShape(50))
                        .clickable { viewModel.selectProfile(profile, activity, applyNow = false) }
                        .testTag("profile_pill_${profile.id}"),
                    shape = RoundedCornerShape(50),
                    color =
                      if (selected) drxColors.electricBlue.copy(alpha = 0.24f)
                      else Color.Transparent,
                    contentColor = if (selected) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                    border =
                      if (selected) BorderStroke(1.dp, drxColors.neonCyan.copy(alpha = 0.45f))
                      else null,
                  ) {
                    Box(
                      contentAlignment = Alignment.Center,
                      modifier = Modifier.padding(horizontal = 6.dp),
                    ) {
                      Text(
                        text = strings.profileName(profile),
                        style =
                          MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                          ),
                        color =
                          if (selected) drxColors.iceBlue
                          else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }

            Spacer(Modifier.height(12.dp))

            DrxBoostNowButton(
              label = if (isBoosting) strings.boostingLabel else strings.boostNowBtn,
              isBoosting = isBoosting,
              animationsEnabled = prefs.animationsEnabled,
              onClick = { viewModel.performSmartBoost(activity) },
              modifier = Modifier.testTag("game_boost_button"),
            )

            Spacer(Modifier.height(8.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              DrxStatusPill(
                text = strings.gameSafetyGuardBadge,
                color = drxColors.optimalGreen,
                modifier = Modifier.testTag("home_safe_mode_badge"),
              )
              Text(
                text =
                  if (honestFps.isUiMeasurementActive) {
                    "UI: ${honestFps.drxUiFps?.safeRoundToInt() ?: uiFpsInt} FPS • ${refreshHzInt}Hz • Game: ${honestFps.externalGameFpsText}"
                  } else {
                    "Display ${refreshHzInt}Hz • Game: ${honestFps.externalGameFpsText}"
                  },
                style = DrxTypographyTokens.caption,
                color = drxColors.iceBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp),
              )
            }
            Spacer(Modifier.height(6.dp))
            Text(
              text = strings.boostHonestSummary,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // Gaming Overview Summary & Quick Floating HUD Switch
    item {
      val totalPlayMs = globalStats?.totalPlaytimeMs ?: games.sumOf { it.totalPlayTimeMs }
      val lastPlayedName = globalStats?.lastPlayedGameName ?: recentSessions.firstOrNull()?.gameName
      val hudRunning = FloatingSidebarService.isRunning
      DrxGlassCard(
        accentColor = if (hudRunning) drxColors.optimalGreen else drxColors.electricBlue,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("home_gaming_summary_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OverviewStatChip(
            label = if (isIndo) "Game Terdaftar" else "Registered Games",
            value = "${games.size}",
            accent = drxColors.neonCyan,
            modifier = Modifier.weight(1f),
          )
          OverviewStatChip(
            label = if (isIndo) "Total Playtime" else "Total Playtime",
            value = TimeAndSizeFormatters.formatDurationReadable(totalPlayMs, isIndo),
            accent = drxColors.electricBlue,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(Modifier.height(8.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isIndo) "Terakhir Dimainkan" else "Last Played",
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text = lastPlayedName ?: (if (isIndo) "Belum ada sesi" else "No session yet"),
              style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Spacer(Modifier.width(10.dp))
          val hudAccent = if (hudRunning) drxColors.optimalGreen else drxColors.warningAmber
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = hudAccent.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, hudAccent.copy(alpha = 0.36f)),
            modifier =
              Modifier
                .clip(RoundedCornerShape(14.dp))
                .clickable {
                  if (hudRunning) {
                    viewModel.setFloatingSidebar(false)
                  } else if (viewModel.tweaksManager.canDrawOverlays()) {
                    viewModel.setFloatingSidebar(true)
                  } else {
                    onNavigateTool(ToolRoutes.SIDEBAR)
                  }
                }
                .testTag("home_floating_hud_toggle_btn"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Default.PictureInPictureAlt,
                contentDescription = "Floating HUD",
                tint = hudAccent,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text =
                  when {
                    hudRunning -> "HUD ON"
                    overlaySnapshot.isOverlayPermissionGranted || viewModel.tweaksManager.canDrawOverlays() ->
                      if (isIndo) "Aktifkan HUD" else "Start HUD"
                    else -> if (isIndo) "Atur HUD" else "Setup HUD"
                  },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = hudAccent,
              )
            }
          }
        }
      }
    }

    if (streakPetSnapshot != null) {
      item {
        val petChar = streakPetSnapshot.activeCharacter
        val petAccent = Color(petChar.primaryHex)
        DrxGlassCard(
          accentColor = petAccent,
          cornerRadius = 22.dp,
          onClick = onOpenStreakPet,
          modifier = Modifier.testTag("home_streak_pet_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            StreakPetCharacterArtwork(
              character = petChar,
              loadout = streakPetSnapshot.activeLoadout,
              mood = streakPetSnapshot.mood,
              animationState = streakPetSnapshot.behaviorState.toAnimationState(),
              behaviorState = streakPetSnapshot.behaviorState,
              animationsEnabled = prefs.animationsEnabled && prefs.streakPetAnimationsEnabled,
              customPortraitPath = streakPetSnapshot.customPortraitPaths[petChar],
              size = 56.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  text = streakPetSnapshot.resolvedCharacterName(),
                  style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                  color = MaterialTheme.colorScheme.onBackground,
                )
                DrxStatusPill(text = "Lv.${streakPetSnapshot.level}", color = petAccent)
                DrxStatusPill(
                  text = if (isIndo) streakPetSnapshot.statusIndicator.labelId else streakPetSnapshot.statusIndicator.labelEn,
                  color = streakPetSnapshot.statusIndicator.color,
                )
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text =
                  if (isIndo) "Streak ${streakPetSnapshot.currentDailyStreak}h • ${streakPetSnapshot.dailyPlayedMinutesToday}/20m hari ini • ${streakPetSnapshot.rank.labelId}"
                  else "${streakPetSnapshot.currentDailyStreak}d streak • ${streakPetSnapshot.dailyPlayedMinutesToday}/20m today • ${streakPetSnapshot.rank.labelEn}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = "Open Streak Pet",
              tint = petAccent,
            )
          }
        }
      }
    }

    if (boostReport != null || !autoProfileBanner.isNullOrBlank()) {
      item {
        AnimatedVisibility(
          visible = boostReport != null,
          enter = fadeIn(),
          exit = fadeOut(),
        ) {
          boostReport?.let { report ->
            DrxNotificationBanner(
              title = strings.boostCompletedTitle,
              body =
                "RAM Free: ${report.ramAfterAvailMb}/${report.totalRamMb} MB • ${String.format(Locale.US, "%.1f°C", report.batteryTempC)}\n" +
                  report.actionsApplied.joinToString(" • "),
              accentColor = drxColors.neonCyan,
              icon = Icons.Outlined.Bolt,
              onDismiss = { viewModel.dismissBoostReport() },
            )
          }
        }
        if (!autoProfileBanner.isNullOrBlank()) {
          Spacer(Modifier.height(8.dp))
          DrxNotificationBanner(
            title = strings.profileAutomationTitle,
            body = autoProfileBanner.orEmpty(),
            accentColor = drxColors.optimalGreen,
            icon = Icons.Outlined.Bolt,
            onDismiss = { viewModel.dismissAutoAppliedBanner() },
            modifier = Modifier.testTag("home_auto_profile_banner"),
          )
        }
      }
    }

    // SECTION C: PERFORMANCE OVERVIEW (Live Hardware Telemetry Matrix)
    item {
      val cpuValueText =
        telemetry.cpuInfo.usagePercent?.let { "${it.safeRoundToInt()}%" }
          ?: telemetry.cpuInfo.currentFreqMhz?.let { "$it MHz" }
          ?: "${telemetry.cpuInfo.cores} Cores"
      val cpuSub =
        telemetry.cpuInfo.currentFreqMhz?.let { "${telemetry.cpuInfo.cores}C • ${telemetry.cpuInfo.abi}" }
          ?: strings.cpuRestrictedNote

      val ramUsedGb = (telemetry.memoryInfo.usedBytes / (1024f * 1024f * 1024f)).sanitizeFinite(0f)
      val ramTotGb = (telemetry.memoryInfo.totalBytes / (1024f * 1024f * 1024f)).sanitizeFinite(0f)

      val stoPct = telemetry.storageInfo.usedPercent.sanitizeFinite(0f)
      val stoUsedGb = (telemetry.storageInfo.usedBytes / (1024f * 1024f * 1024f)).sanitizeFinite(0f)
      val stoTotGb = (telemetry.storageInfo.totalBytes / (1024f * 1024f * 1024f)).sanitizeFinite(0f)

      val tempColor =
        when {
          tempC >= 42f -> drxColors.alertCrimson
          tempC >= 37f -> drxColors.warningAmber
          else -> drxColors.neonCyan
        }
      val netSub =
        telemetry.networkSnapshot.linkSpeedMbps?.let { "$it Mbps" }
          ?: telemetry.networkSnapshot.networkSubType

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          DrxSectionHeader(
            title = strings.devicePerformanceTitle,
            actionLabel = "${refreshHzInt} Hz",
            onAction = { onNavigateTool(ToolRoutes.MONITOR) },
            modifier = Modifier.weight(1f),
          )
          DrxInfoTooltipIcon(
            title = strings.devicePerformanceTitle,
            description =
              if (isIndo) {
                "Android 8+ membatasi pembacaan beban CPU mentah di /proc/stat tanpa root. DRX membaca RAM, suhu baterai, voltase, kapasitas storage, jaringan & UI FPS asli."
              } else {
                "Android 8+ restricts raw /proc/stat CPU load without root. DRX reads live RAM, battery temperature, storage, network link & real Choreographer UI FPS."
              },
          )
        }

        DrxGlassCard(
          onClick = { onNavigateTool(ToolRoutes.MONITOR) },
          cornerRadius = 24.dp,
          modifier = Modifier.testTag("home_telemetry_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TelemetryKpiTile(
              icon = Icons.Default.Speed,
              label = "UI FPS",
              value = if (isMonitoringActive) "$uiFpsInt FPS" else "PAUSED",
              sub = if (isMonitoringActive) "$refreshHzInt Hz" else (if (isIndo) "Dijeda" else "Paused"),
              accent = if (isMonitoringActive) drxColors.neonCyan else drxColors.warningAmber,
              modifier = Modifier.weight(1f),
            )
            TelemetryKpiTile(
              icon = Icons.Default.Memory,
              label = strings.cpuLabel,
              value = cpuValueText,
              sub = cpuSub,
              accent = drxColors.electricBlue,
              modifier = Modifier.weight(1f),
            )
            TelemetryKpiTile(
              icon = Icons.Default.BarChart,
              label = strings.ramLabel,
              value = "${ramPct.safeRoundToInt()}%",
              sub = String.format(Locale.US, "%.1f/%.1fG", ramUsedGb, ramTotGb),
              accent = drxColors.iceBlue,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(Modifier.height(8.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            TelemetryKpiTile(
              icon = Icons.Default.BatteryChargingFull,
              label = strings.batteryLevelLabel,
              value = "${telemetry.batteryInfo.levelPercent}%",
              sub = telemetry.batteryInfo.chargeSource,
              accent = drxColors.optimalGreen,
              modifier = Modifier.weight(1f),
            )
            TelemetryKpiTile(
              icon = Icons.Default.Thermostat,
              label = strings.batteryTempLabel,
              value = String.format(Locale.US, "%.0f°C", tempC),
              sub = "${telemetry.batteryInfo.voltageMv} mV",
              accent = tempColor,
              modifier = Modifier.weight(1f),
            )
            TelemetryKpiTile(
              icon = Icons.Default.Wifi,
              label = strings.networkLabel,
              value = telemetry.networkSnapshot.transportType,
              sub = netSub,
              accent = if (telemetry.networkSnapshot.isConnected) drxColors.electricBlue else drxColors.alertCrimson,
              modifier = Modifier.weight(1f),
            )
          }

          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = strings.storageLabel,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
              text =
                String.format(
                  Locale.US,
                  "%.0f / %.0f GB (%d%%)",
                  stoUsedGb,
                  stoTotGb,
                  stoPct.safeRoundToInt(),
                ),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          Spacer(Modifier.height(6.dp))
          DrxCustomProgressBar(progress = stoPct / 100f)
        }
      }
    }

    // SECTION D: MY GAMES (App Icon, Name, Playtime, Last Played, Installed Badge, Play + Detail)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(
          title = strings.myGamesSection,
          actionLabel = strings.viewAllBtn,
          onAction = onNavigateGames,
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          item {
            DrxFilterPill(
              label = strings.preGameCheckTitle,
              selected = false,
              onClick = { onNavigateTool(ToolRoutes.PRE_GAME_CHECK) },
              modifier = Modifier.testTag("home_pre_game_check_chip"),
            )
          }
          item {
            DrxFilterPill(
              label = strings.profileAutomationTitle,
              selected = false,
              onClick = { onNavigateTool(ToolRoutes.PROFILE_AUTOMATION) },
              modifier = Modifier.testTag("home_automation_chip"),
            )
          }
          item {
            DrxFilterPill(
              label = strings.diagnosticReportTitle,
              selected = false,
              onClick = { onNavigateTool(ToolRoutes.DIAGNOSTIC_REPORT) },
              modifier = Modifier.testTag("home_diagnostic_report_chip"),
            )
          }
        }

        if (games.isEmpty()) {
          DrxGlassCard(onClick = onNavigateGames, cornerRadius = 24.dp) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(Icons.Default.Add, contentDescription = null, tint = drxColors.electricBlue)
              Spacer(Modifier.width(12.dp))
              Text(
                text = strings.noGamesYet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        } else {
          LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(games.take(10), key = { it.packageName }) { game ->
              val iconBmp = remember(game.packageName) { viewModel.loadAppIcon(game.packageName) }
              val isInstalledNow =
                remember(game.packageName) {
                  viewModel.tweaksManager.isPackageInstalled(game.packageName)
                }
              val playtimeLabel =
                if (game.totalPlayTimeMs > 0L) {
                  TimeAndSizeFormatters.formatDurationReadable(game.totalPlayTimeMs, isIndo)
                } else {
                  if (isIndo) "Belum dimainkan" else "No playtime yet"
                }
              val lastPlayedLabel =
                if (game.lastPlayedAt > 0L) {
                  TimeAndSizeFormatters.formatDateTimeWithZone(game.lastPlayedAt, isIndo)
                } else {
                  strings.lastPlayedNever
                }
              DrxGlassCard(
                modifier = Modifier.width(218.dp),
                highlighted = game.isFavorite,
                cornerRadius = 24.dp,
                contentPadding = PaddingValues(14.dp),
                onClick = { onOpenGameStats(game.packageName) },
              ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  if (iconBmp != null) {
                    Image(
                      bitmap = iconBmp,
                      contentDescription = game.appName,
                      modifier = Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)),
                    )
                  } else {
                    Icon(
                      imageVector = Icons.Default.SportsEsports,
                      contentDescription = game.appName,
                      tint = drxColors.electricBlue,
                      modifier = Modifier.size(44.dp),
                    )
                  }
                  Spacer(Modifier.width(10.dp))
                  Column(modifier = Modifier.weight(1f)) {
                    Text(
                      text = game.appName,
                      style = MaterialTheme.typography.titleMedium,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    DrxStatusPill(
                      text =
                        if (isInstalledNow) (if (isIndo) "Terpasang" else "Installed")
                        else (if (isIndo) "Terdaftar" else "Tracked"),
                      color = if (isInstalledNow) drxColors.optimalGreen else drxColors.warningAmber,
                    )
                  }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                  text = playtimeLabel,
                  style = DrxTypographyTokens.caption,
                  color = drxColors.neonCyan,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Text(
                  text = lastPlayedLabel,
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  DrxPrimaryButton(
                    label = strings.playBtn,
                    icon = Icons.Default.PlayArrow,
                    onClick = { viewModel.requestLaunchWithPreGameCheck(game, activity) },
                    modifier =
                      Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("home_play_${game.packageName}"),
                  )
                  DrxSecondaryButton(
                    label = if (isIndo) "Detail" else "Detail",
                    onClick = { onOpenGameStats(game.packageName) },
                    modifier =
                      Modifier
                        .weight(0.85f)
                        .height(44.dp)
                        .testTag("home_detail_${game.packageName}"),
                  )
                }
              }
            }
          }
        }
      }
    }

    // SECTION E: DRX SMART TOOLS (Clean 3-Column Grid without Theme Studio Button)
    item {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(
          title = if (isIndo) "DRX Smart Tools" else "DRX Smart Tools",
          actionLabel = strings.viewAllBtn,
          onAction = onNavigateTools,
        )

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickToolTile(
            label = "Floating HUD",
            icon = Icons.Default.PictureInPictureAlt,
            active = prefs.floatingSidebarEnabled || FloatingSidebarService.isRunning,
            onClick = { onNavigateTool(ToolRoutes.SIDEBAR) },
            modifier = Modifier.weight(1f).testTag("home_quick_sidebar_tile"),
          )
          QuickToolTile(
            label = "Recorder",
            icon = Icons.Default.FiberManualRecord,
            active = recState.isRecording,
            onClick = { onNavigateTool(ToolRoutes.SCREEN_RECORDER) },
            modifier = Modifier.weight(1f).testTag("home_quick_recorder_tile"),
          )
          QuickToolTile(
            label = "Screenshot",
            icon = Icons.Default.CameraAlt,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.SCREENSHOT) },
            modifier = Modifier.weight(1f).testTag("home_quick_screenshot_button"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickToolTile(
            label = if (isIndo) "Notifikasi" else "Game Notifs",
            icon = Icons.Default.Notifications,
            active = prefs.gameNotificationViewerEnabled || unreadGameNotifsCount > 0,
            onClick = { onNavigateTool(ToolRoutes.GAME_NOTIFICATIONS) },
            modifier = Modifier.weight(1f).testTag("home_quick_notifs_tile"),
          )
          QuickToolTile(
            label = "Voice Studio",
            icon = Icons.Default.GraphicEq,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.VOICE) },
            modifier = Modifier.weight(1f).testTag("home_quick_voice_tile"),
          )
          QuickToolTile(
            label = "Lag Detective",
            icon = Icons.Default.Radar,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.LAG_DETECTIVE) },
            modifier = Modifier.weight(1f).testTag("home_quick_lag_tile"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickToolTile(
            label = if (isIndo) "Game Analyzer" else "Game Analyzer",
            icon = Icons.Default.Assessment,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.SESSION_INTELLIGENCE) },
            modifier = Modifier.weight(1f).testTag("home_quick_analyzer_tile"),
          )
          QuickToolTile(
            label = if (isIndo) "Network Mon" else "Network Mon",
            icon = Icons.Default.Wifi,
            active = telemetry.networkSnapshot.isConnected,
            onClick = { onNavigateTool(ToolRoutes.NETWORK) },
            modifier = Modifier.weight(1f).testTag("home_quick_network_tile"),
          )
          QuickToolTile(
            label = if (isIndo) "Storage" else "Storage",
            icon = Icons.Default.Storage,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.STORAGE_INSPECTOR) },
            modifier = Modifier.weight(1f).testTag("home_quick_storage_tile"),
          )
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          QuickToolTile(
            label = if (isIndo) "Asisten" else "Assistant",
            icon = Icons.Default.AutoAwesome,
            active = false,
            onClick = { onNavigateTool(ToolRoutes.GAMING_ASSISTANT) },
            modifier = Modifier.weight(1f).testTag("home_quick_assistant_tile"),
          )
          QuickToolTile(
            label = if (isIndo) "Info Live" else "Live Info",
            icon = Icons.Default.Campaign,
            active = unreadRemoteCount > 0,
            onClick = { onNavigateTool(MainRoutes.ANNOUNCEMENT_CENTER) },
            modifier = Modifier.weight(1f).testTag("home_quick_announcements_tile"),
          )
          QuickToolTile(
            label = "DRXBOT",
            icon = Icons.Default.SmartToy,
            active = true,
            onClick = { onNavigateTool(ToolRoutes.DRXBOT) },
            modifier = Modifier.weight(1f).testTag("home_quick_drxbot_tile"),
          )
        }
      }
    }

    // Live Recording Banner (only shown while countdown/recording is actively running)
    val isCountingDown = recState.countdownRemainingSec > 0 && !recState.isRecording
    if (isCountingDown || recState.isRecording) {
      item {
        val recColor = if (isCountingDown || recState.isPaused) drxColors.warningAmber else drxColors.alertCrimson
        DrxGlassCard(
          accentColor = recColor,
          highlighted = true,
          cornerRadius = 22.dp,
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text =
                  if (isCountingDown) {
                    if (isIndo) "Rekam Layar dimulai dalam ${recState.countdownRemainingSec} dtk"
                    else "Screen Recording in ${recState.countdownRemainingSec}s"
                  } else {
                    "REC ${ScreenRecorderService.formatDuration(recState.elapsedSeconds)} • ${TimeAndSizeFormatters.formatBytesAuto(recState.liveFileSizeBytes)}"
                  },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
            }
            DrxStatusPill(
              text = if (isCountingDown) "IN ${recState.countdownRemainingSec}s" else if (recState.isPaused) "PAUSED" else "LIVE",
              color = recColor,
            )
          }
          Spacer(Modifier.height(10.dp))
          if (isCountingDown) {
            DrxDangerButton(
              label = if (isIndo) "Batalkan Hitung Mundur" else "Cancel Countdown",
              icon = Icons.Default.Stop,
              onClick = { ScreenRecorderService.stopRecording(context) },
              modifier = Modifier.fillMaxWidth().height(48.dp),
            )
          } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              DrxSecondaryButton(
                label = if (recState.isPaused) "Resume" else "Pause",
                icon = if (recState.isPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                onClick = {
                  if (recState.isPaused) ScreenRecorderService.resumeRecording(context)
                  else ScreenRecorderService.pauseRecording(context)
                },
                modifier = Modifier.weight(1f).height(48.dp),
              )
              DrxDangerButton(
                label = "Stop",
                icon = Icons.Default.Stop,
                onClick = { ScreenRecorderService.stopRecording(context) },
                modifier = Modifier.weight(1f).height(48.dp),
              )
            }
          }
        }
      }
    }

    // SECTION F: RECENT ACTIVITY (Last Game, Health Score, Crash Count, Latest Capture + 7-Day Chart)
    item {
      val latestSession = recentSessions.firstOrNull()
      val lastGameName =
        latestSession?.gameName
          ?: globalStats?.lastPlayedGameName
          ?: if (isIndo) "Belum ada sesi tercatat" else "No recorded session yet"
      val lastSessionSub =
        when {
          latestSession != null ->
            "${TimeAndSizeFormatters.formatDurationReadable(latestSession.durationMs, isIndo)} • ${TimeAndSizeFormatters.formatDateTimeWithZone(latestSession.endedAt, isIndo)}"
          globalStats?.lastPlayedAtMs != null ->
            "${TimeAndSizeFormatters.formatDurationReadable(globalStats.totalPlaytimeMs, isIndo)} • ${TimeAndSizeFormatters.formatDateTimeWithZone(globalStats.lastPlayedAtMs, isIndo)}"
          else ->
            if (isIndo) "Mainkan game dari DRX untuk mencatat statistik sesi" else "Launch a game from DRX to record session stats"
        }
      val healthColor =
        when (gameHealthScore.badge) {
          GameHealthBadge.EXCELLENT -> drxColors.optimalGreen
          GameHealthBadge.GOOD -> drxColors.neonCyan
          GameHealthBadge.NORMAL -> drxColors.warningAmber
          GameHealthBadge.NEEDS_ATTENTION -> drxColors.alertCrimson
        }
      val crashCount = crashReports.size
      val mediaStatusText =
        latestMediaItem?.let { item ->
          "${item.displayName} • ${TimeAndSizeFormatters.formatBytesAuto(item.sizeBytes)}"
        } ?: if (isIndo) "Belum ada screenshot / rekaman terbaru" else "No recent screenshot / recording yet"

      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        DrxSectionHeader(
          title = if (isIndo) "Aktivitas Terbaru" else "Recent Activity",
          actionLabel = strings.activityCenterTitle,
          onAction = { onNavigateTool(ToolRoutes.ACTIVITY_CENTER) },
        )

        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          cornerRadius = 24.dp,
          onClick = {
            val pkg = latestSession?.gamePackageName ?: globalStats?.lastPlayedPkg
            if (pkg != null) onOpenGameStats(pkg) else onNavigateTool(ToolRoutes.ACTIVITY_CENTER)
          },
          modifier = Modifier.testTag("home_last_played_stats_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(drxColors.neonCyan.copy(alpha = 0.14f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = drxColors.neonCyan,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = strings.lastPlayedGameLabel,
                style = MaterialTheme.typography.labelMedium,
                color = drxColors.neonCyan,
              )
              Text(
                text = lastGameName,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = lastSessionSub,
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            Icon(
              imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
              contentDescription = strings.viewGameStatsBtn,
              tint = drxColors.electricBlue,
            )
          }

          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = drxColors.secondaryBg.copy(alpha = 0.8f),
              border = BorderStroke(1.dp, healthColor.copy(alpha = 0.35f)),
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(16.dp))
                  .clickable { onNavigateTool(ToolRoutes.SESSION_INTELLIGENCE) }
                  .testTag("home_recent_health_pill"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.VerifiedUser,
                  contentDescription = null,
                  tint = healthColor,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Column {
                  Text(
                    text = "Game Health: ${gameHealthScore.score}",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = healthColor,
                    maxLines = 1,
                  )
                  Text(
                    text = if (isIndo) gameHealthScore.badge.labelId else gameHealthScore.badge.labelEn,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }

            val crashAccent = if (crashCount > 0) drxColors.alertCrimson else drxColors.optimalGreen
            Surface(
              shape = RoundedCornerShape(16.dp),
              color = drxColors.secondaryBg.copy(alpha = 0.8f),
              border = BorderStroke(1.dp, crashAccent.copy(alpha = 0.35f)),
              modifier =
                Modifier
                  .weight(1f)
                  .clip(RoundedCornerShape(16.dp))
                  .clickable { onNavigateTool(ToolRoutes.DIAGNOSTIC_REPORT) }
                  .testTag("home_recent_crash_pill"),
            ) {
              Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Icon(
                  imageVector = Icons.Default.BugReport,
                  contentDescription = null,
                  tint = crashAccent,
                  modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Column {
                  Text(
                    text = if (isIndo) "Riwayat Crash: $crashCount" else "Crash Logs: $crashCount",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = crashAccent,
                    maxLines = 1,
                  )
                  Text(
                    text = if (crashCount == 0) (if (isIndo) "Stabil" else "Clean") else (if (isIndo) "Lihat detail" else "Inspect"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                  )
                }
              }
            }
          }

          Spacer(Modifier.height(8.dp))
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = drxColors.secondaryBg.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, drxColors.glassBorder),
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .clickable { onNavigateTool(ToolRoutes.MEDIA_GALLERY) }
                .testTag("home_recent_media_row"),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.Default.PhotoLibrary,
                contentDescription = null,
                tint = drxColors.electricBlue,
                modifier = Modifier.size(16.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = mediaStatusText,
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
              )
              Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
              )
            }
          }
        }

        if (globalStats != null && globalStats.weeklyChart.isNotEmpty()) {
          val buckets = globalStats.weeklyChart.takeLast(7)
          val maxDurationMs = buckets.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
          DrxGlassCard(
            accentColor = drxColors.electricBlue,
            cornerRadius = 22.dp,
            onClick = { onNavigateTool(ToolRoutes.STATS) },
            modifier = Modifier.testTag("home_weekly_chart_card"),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = if (isIndo) "Aktivitas Bermain 7 Hari" else "7-Day Gaming Activity",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
              )
              DrxStatusPill(
                text = TimeAndSizeFormatters.formatDurationCompact(buckets.sumOf { it.durationMs }, isIndo),
                color = drxColors.electricBlue,
              )
            }
            Spacer(Modifier.height(10.dp))
            Canvas(modifier = Modifier.fillMaxWidth().height(54.dp)) {
              val count = buckets.size.coerceAtLeast(1)
              val gap = 10.dp.toPx()
              val barW = ((size.width - gap * (count - 1)) / count).coerceAtLeast(6f)
              buckets.forEachIndexed { idx, bucket ->
                val ratio = (bucket.durationMs.toFloat() / maxDurationMs.toFloat()).coerceIn(0.08f, 1f)
                val barH = (size.height * ratio).coerceAtLeast(4.dp.toPx())
                val x = idx * (barW + gap)
                val y = size.height - barH
                drawRoundRect(
                  color = if (bucket.durationMs > 0L) drxColors.neonCyan else drxColors.glassBorder,
                  topLeft = Offset(x, y),
                  size = Size(barW, barH),
                  cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                )
              }
            }
            Spacer(Modifier.height(6.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              buckets.forEach { bucket ->
                Text(
                  text = bucket.dayLabel.take(3),
                  style = MaterialTheme.typography.labelSmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                )
              }
            }
          }
        }
      }
    }

    val hasUnreadUpdates =
      DrxUpdateCatalog.entries.any { !prefs.readUpdateVersions.contains(it.versionNumber) }
    if (hasUnreadUpdates) {
      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          highlighted = true,
          cornerRadius = 24.dp,
          onClick = onNavigateUpdateLog,
          modifier = Modifier.testTag("home_update_log_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Box(
              modifier =
                Modifier
                  .size(40.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(drxColors.electricBlue.copy(alpha = 0.16f)),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.Default.Update,
                contentDescription = strings.updateLogTitle,
                tint = drxColors.neonCyan,
                modifier = Modifier.size(20.dp),
              )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
              Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                  text = "${strings.updateLogTitle} v${DrxUpdateCatalog.latestVersion}",
                  style = MaterialTheme.typography.titleMedium,
                  color = MaterialTheme.colorScheme.onBackground,
                )
                Spacer(Modifier.width(8.dp))
                DrxStatusPill(text = strings.unreadBadgeLabel, color = drxColors.neonCyan)
              }
              Spacer(Modifier.height(2.dp))
              Text(
                text = strings.newUpdateAvailableBanner,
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
      }
    }
  }
}

@Composable
private fun OverviewStatChip(
  label: String,
  value: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(drxColors.secondaryBg.copy(alpha = 0.8f))
        .border(1.dp, drxColors.glassBorder, RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(2.dp))
    Text(
      text = value,
      style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
      color = accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun MiniHeroChip(
  label: String,
  accent: Color,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = accent.copy(alpha = 0.12f),
    contentColor = accent,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = accent,
      maxLines = 1,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@Composable
private fun TelemetryKpiTile(
  icon: ImageVector,
  label: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(18.dp))
        .background(drxColors.secondaryBg.copy(alpha = 0.78f))
        .border(1.dp, drxColors.glassBorder, RoundedCornerShape(18.dp))
        .padding(horizontal = 10.dp, vertical = 10.dp),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Icon(
        imageVector = icon,
        contentDescription = null,
        tint = accent,
        modifier = Modifier.size(14.dp),
      )
      Spacer(Modifier.width(5.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(Modifier.height(6.dp))
    Text(
      text = value,
      style = DrxTypographyTokens.numericReadout.copy(fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onBackground,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Text(
      text = sub,
      style = DrxTypographyTokens.caption,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun HeaderActionButton(
  icon: ImageVector,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  badgeDot: Boolean = false,
) {
  val drxColors = LocalDrxColors.current
  Surface(
    onClick = onClick,
    shape = CircleShape,
    color = drxColors.elevatedSurface.copy(alpha = 0.85f),
    contentColor = MaterialTheme.colorScheme.onBackground,
    border = BorderStroke(1.dp, drxColors.glassBorderBright.copy(alpha = 0.25f)),
    modifier = modifier.minimumInteractiveComponentSize().size(44.dp),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.size(20.dp),
      )
      if (badgeDot) {
        Box(
          modifier =
            Modifier
              .align(Alignment.TopEnd)
              .padding(top = 8.dp, end = 8.dp)
              .size(8.dp)
              .clip(CircleShape)
              .background(drxColors.neonCyan)
        )
      }
    }
  }
}

@Composable
private fun QuickToolTile(
  label: String,
  icon: ImageVector,
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  DrxGlassCard(
    modifier = modifier.height(94.dp),
    accentColor = drxColors.electricBlue,
    highlighted = active,
    cornerRadius = 20.dp,
    contentPadding = PaddingValues(10.dp),
    onClick = onClick,
  ) {
    Column(
      modifier = Modifier.fillMaxSize(),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.Center,
    ) {
      Box(
        modifier =
          Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              if (active) drxColors.electricBlue.copy(alpha = 0.22f)
              else drxColors.elevatedSurface
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (active) drxColors.iceBlue else MaterialTheme.colorScheme.onBackground,
          modifier = Modifier.size(19.dp),
        )
      }
      Spacer(Modifier.height(7.dp))
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = if (active) drxColors.iceBlue else MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}
