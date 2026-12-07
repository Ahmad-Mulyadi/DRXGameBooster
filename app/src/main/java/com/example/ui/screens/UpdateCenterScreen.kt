package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Update
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.DrxUpdateHeroRegistry
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.LanguageMode
import com.example.data.model.UpdateOfferPolicyState
import com.example.i18n.LocalStrings
import com.example.system.OtaFetchErrorKind
import com.example.system.OtaServerConnectionStatus
import com.example.system.TimeAndSizeFormatters
import com.example.system.UpdatePolicyEngine
import com.example.ui.theme.DrxAnimatedModalContainer
import com.example.ui.theme.DrxCustomProgressBar
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxUpdateUiState
import com.example.ui.viewmodel.DrxUpdateViewModel
import kotlin.math.roundToInt

@Composable
fun UpdateCenterScreen(
  updateViewModel: DrxUpdateViewModel,
  onOpenUpdateLog: () -> Unit,
  onOpenUpdateNews: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val prefs by updateViewModel.userPrefs.collectAsStateWithLifecycle()
  val uiState by updateViewModel.uiState.collectAsStateWithLifecycle()
  val installEvent by updateViewModel.installEvents.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN
  var showTechnicalDetails by rememberSaveable { mutableStateOf(false) }
  val installedVc = remember { updateViewModel.updateManager.getInstalledVersionCode() }
  val installedVn = remember { updateViewModel.updateManager.getInstalledVersionName() }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    updateViewModel.refreshInstallPermissionState()
    updateViewModel.checkForUpdatesAuto(forceRefresh = false)
  }

  val statusColor =
    when (uiState.serverStatus) {
      OtaServerConnectionStatus.UP_TO_DATE,
      OtaServerConnectionStatus.CONNECTED -> drxColors.optimalGreen
      OtaServerConnectionStatus.UPDATE_AVAILABLE -> drxColors.neonCyan
      OtaServerConnectionStatus.CHECKING -> drxColors.electricBlue
      OtaServerConnectionStatus.NO_RELEASE_YET,
      OtaServerConnectionStatus.OFFLINE,
      OtaServerConnectionStatus.TIMEOUT,
      OtaServerConnectionStatus.HTTP_429 -> drxColors.warningAmber
      OtaServerConnectionStatus.HTTP_400,
      OtaServerConnectionStatus.HTTP_401,
      OtaServerConnectionStatus.HTTP_403,
      OtaServerConnectionStatus.HTTP_404,
      OtaServerConnectionStatus.INVALID_MANIFEST,
      OtaServerConnectionStatus.APK_MISSING,
      OtaServerConnectionStatus.SERVER_ERROR,
      OtaServerConnectionStatus.CONNECTION_ERROR -> drxColors.alertCrimson
    }

  val statusBadgeLabel =
    when {
      uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL ->
        if (isIndo) "SIAP PASANG" else "READY TO INSTALL"
      uiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING ->
        if (isIndo) "MENGUNDUH" else "DOWNLOADING"
      uiState.pipelineState == DrxUpdatePipelineState.VERIFYING ->
        if (isIndo) "MEMVERIFIKASI" else "VERIFYING"
      uiState.pipelineState == DrxUpdatePipelineState.INSTALLING ->
        if (isIndo) "MEMASANG" else "INSTALLING"
      uiState.pipelineState == DrxUpdatePipelineState.REJECTED_WARNING ->
        if (isIndo) "DITOLAK" else "BLOCKED"
      uiState.serverStatus == OtaServerConnectionStatus.UP_TO_DATE ->
        if (isIndo) "TERBARU" else "UP TO DATE"
      uiState.serverStatus == OtaServerConnectionStatus.UPDATE_AVAILABLE ->
        if (isIndo) "UPDATE TERSEDIA" else "UPDATE AVAILABLE"
      uiState.serverStatus == OtaServerConnectionStatus.CHECKING ->
        if (isIndo) "MEMERIKSA" else "CHECKING"
      uiState.serverStatus == OtaServerConnectionStatus.NO_RELEASE_YET ->
        if (isIndo) "BELUM ADA RILIS" else "NO RELEASES"
      uiState.serverStatus == OtaServerConnectionStatus.APK_MISSING ->
        if (isIndo) "APK BELUM ADA" else "APK MISSING"
      uiState.serverStatus == OtaServerConnectionStatus.INVALID_MANIFEST ->
        if (isIndo) "MANIFEST TIDAK VALID" else "INVALID MANIFEST"
      uiState.serverStatus == OtaServerConnectionStatus.HTTP_400 -> "HTTP 400"
      uiState.serverStatus == OtaServerConnectionStatus.HTTP_401 -> "HTTP 401"
      uiState.serverStatus == OtaServerConnectionStatus.HTTP_403 -> "HTTP 403"
      uiState.serverStatus == OtaServerConnectionStatus.HTTP_404 -> "HTTP 404"
      uiState.serverStatus == OtaServerConnectionStatus.HTTP_429 -> "HTTP 429"
      uiState.serverStatus == OtaServerConnectionStatus.SERVER_ERROR -> "SERVER 5XX"
      uiState.serverStatus == OtaServerConnectionStatus.TIMEOUT -> "TIMEOUT"
      uiState.serverStatus == OtaServerConnectionStatus.OFFLINE -> "OFFLINE"
      uiState.serverStatus == OtaServerConnectionStatus.CONNECTION_ERROR ->
        if (isIndo) "KONEKSI GAGAL" else "NETWORK ERROR"
      else -> if (isIndo) "TERHUBUNG" else "CONNECTED"
    }

  val serverStatusLabel =
    when (uiState.serverStatus) {
      OtaServerConnectionStatus.CONNECTED -> "Connected"
      OtaServerConnectionStatus.CHECKING -> if (isIndo) "Memeriksa pembaruan..." else "Checking for updates"
      OtaServerConnectionStatus.UPDATE_AVAILABLE -> if (isIndo) "Pembaruan tersedia." else "Update available"
      OtaServerConnectionStatus.UP_TO_DATE -> if (isIndo) "Aplikasi sudah terbaru." else "Up to date"
      OtaServerConnectionStatus.NO_RELEASE_YET -> if (isIndo) "Belum ada rilis" else "No releases yet"
      OtaServerConnectionStatus.APK_MISSING -> if (isIndo) "Aset APK belum ada" else "APK asset missing"
      OtaServerConnectionStatus.INVALID_MANIFEST -> if (isIndo) "Manifest tidak valid." else "Invalid manifest"
      OtaServerConnectionStatus.HTTP_400 -> "HTTP 400"
      OtaServerConnectionStatus.HTTP_401 -> "HTTP 401"
      OtaServerConnectionStatus.HTTP_403 -> "HTTP 403"
      OtaServerConnectionStatus.HTTP_404 -> if (isIndo) "Repository tidak ditemukan." else "HTTP 404"
      OtaServerConnectionStatus.HTTP_429 -> "HTTP 429"
      OtaServerConnectionStatus.SERVER_ERROR -> if (isIndo) "Server belum tersedia." else "Server error (5xx)"
      OtaServerConnectionStatus.TIMEOUT -> "Timeout"
      OtaServerConnectionStatus.OFFLINE -> if (isIndo) "Koneksi internet gagal." else "Offline"
      OtaServerConnectionStatus.CONNECTION_ERROR -> if (isIndo) "Koneksi internet gagal." else "Network error"
    }

  val serverStatusColor = statusColor

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("update_center_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.updateCenterTitle,
        subtitle = strings.updateCenterSub,
        onBack = onBack,
      )
    }

    installEvent?.let { evt ->
      item {
        DrxNotificationBanner(
          title =
            if (evt.succeeded) (if (isIndo) "Instalasi Selesai" else "Install Succeeded")
            else (if (isIndo) "Status Installer" else "Installer Status"),
          body = evt.message,
          accentColor = if (evt.succeeded) drxColors.optimalGreen else drxColors.neonCyan,
          onDismiss = { updateViewModel.clearInstallEvent() },
        )
      }
    }

    val nonWarningError = uiState.errorMessage?.takeIf { uiState.developerWarningMessage == null }
    nonWarningError?.let { errText ->
      item {
        DrxNotificationBanner(
          title = serverStatusLabel,
          body = errText,
          accentColor = drxColors.alertCrimson,
          icon = Icons.Default.Warning,
          onDismiss = { updateViewModel.clearErrorMessage() },
          modifier = Modifier.testTag("update_error_banner"),
        )
      }
    }

    // Installed Version & DRX Official Update Server Card
    item {
      DrxGlassCard(
        accentColor = drxColors.electricBlue,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("update_official_server_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isIndo) "Versi Terpasang Saat Ini" else "Installed Version",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
            Text(
              text = "v$installedVn (Build #$installedVc)",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "${BuildConfig.APPLICATION_ID} • ${BuildConfig.BUILD_DATE}",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          DrxStatusPill(text = statusBadgeLabel, color = statusColor)
        }

        Spacer(Modifier.height(12.dp))
        DrxHairlineDivider()
        Spacer(Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (uiState.pipelineState == DrxUpdatePipelineState.CHECKING) {
              CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.2.dp,
                color = drxColors.neonCyan,
              )
            } else {
              val isErrorStatus =
                uiState.serverStatus in
                  setOf(
                    OtaServerConnectionStatus.OFFLINE,
                    OtaServerConnectionStatus.HTTP_400,
                    OtaServerConnectionStatus.HTTP_401,
                    OtaServerConnectionStatus.HTTP_403,
                    OtaServerConnectionStatus.HTTP_404,
                    OtaServerConnectionStatus.HTTP_429,
                    OtaServerConnectionStatus.INVALID_MANIFEST,
                    OtaServerConnectionStatus.SERVER_ERROR,
                    OtaServerConnectionStatus.TIMEOUT,
                    OtaServerConnectionStatus.APK_MISSING,
                    OtaServerConnectionStatus.CONNECTION_ERROR,
                  )
              Icon(
                imageVector = if (isErrorStatus) Icons.Default.CloudOff else Icons.Default.CloudDone,
                contentDescription = "DRX Official Update Server",
                tint = serverStatusColor,
              )
            }
            Spacer(Modifier.width(8.dp))
            Column {
              Text(
                text = "DRX Official Update Server",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = uiState.officialRepoLabel,
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          DrxStatusPill(
            text = serverStatusLabel,
            color = serverStatusColor,
            modifier = Modifier.testTag("update_server_status_pill"),
          )
        }

        if (uiState.statusMessage.isNotBlank()) {
          Spacer(Modifier.height(8.dp))
          Text(
            text = uiState.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color =
              when (uiState.pipelineState) {
                DrxUpdatePipelineState.FAILED,
                DrxUpdatePipelineState.REJECTED_WARNING -> drxColors.alertCrimson
                DrxUpdatePipelineState.OFFLINE -> drxColors.warningAmber
                else -> MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }

        if (uiState.lastCheckedAtMs > 0L) {
          Spacer(Modifier.height(4.dp))
          Text(
            text =
              "${if (isIndo) "Pemeriksaan terakhir" else "Last checked"}: ${TimeAndSizeFormatters.formatDateTimeWithZone(uiState.lastCheckedAtMs, isIndo)}${if (uiState.usingCachedManifest) " (Cached)" else ""}",
            style = DrxTypographyTokens.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }

        val techDetails = uiState.technicalErrorDetails
        if (!techDetails.isNullOrBlank()) {
          Spacer(Modifier.height(8.dp))
          Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier =
              Modifier
                .clip(RoundedCornerShape(10.dp))
                .clickable { showTechnicalDetails = !showTechnicalDetails }
                .padding(vertical = 4.dp, horizontal = 2.dp)
                .testTag("update_technical_details_btn"),
          ) {
            Icon(
              imageVector = if (showTechnicalDetails) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
              contentDescription = null,
              tint = drxColors.neonCyan,
              modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
              text =
                if (showTechnicalDetails) (if (isIndo) "Sembunyikan Detail Teknis" else "Hide Technical Details")
                else (if (isIndo) "Lihat Detail Teknis" else "Technical Details"),
              style = DrxTypographyTokens.caption.copy(fontWeight = FontWeight.SemiBold),
              color = drxColors.neonCyan,
            )
          }
          AnimatedVisibility(
            visible = showTechnicalDetails,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
          ) {
            Text(
              text = techDetails,
              style = DrxTypographyTokens.caption.copy(fontFamily = FontFamily.Monospace),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(top = 6.dp)
                  .clip(RoundedCornerShape(12.dp))
                  .background(drxColors.secondaryBg)
                  .border(1.dp, drxColors.glassBorder, RoundedCornerShape(12.dp))
                  .padding(10.dp)
                  .testTag("update_technical_details_box"),
            )
          }
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          val isRetryState =
            uiState.isOffline ||
              uiState.pipelineState == DrxUpdatePipelineState.OFFLINE ||
              uiState.pipelineState == DrxUpdatePipelineState.FAILED ||
              uiState.serverStatus in
              setOf(
                OtaServerConnectionStatus.HTTP_400,
                OtaServerConnectionStatus.HTTP_401,
                OtaServerConnectionStatus.HTTP_403,
                OtaServerConnectionStatus.HTTP_404,
                OtaServerConnectionStatus.HTTP_429,
                OtaServerConnectionStatus.INVALID_MANIFEST,
                OtaServerConnectionStatus.SERVER_ERROR,
                OtaServerConnectionStatus.TIMEOUT,
                OtaServerConnectionStatus.OFFLINE,
                OtaServerConnectionStatus.CONNECTION_ERROR,
                OtaServerConnectionStatus.APK_MISSING,
              )
          val checkBtnText =
            if (isRetryState) {
              if (isIndo) "Coba Lagi" else "Retry"
            } else {
              if (isIndo) "Periksa Pembaruan" else "Check Updates"
            }
          DrxPrimaryButton(
            label = checkBtnText,
            icon = Icons.Default.Refresh,
            enabled =
              uiState.pipelineState != DrxUpdatePipelineState.CHECKING &&
                uiState.pipelineState != DrxUpdatePipelineState.DOWNLOADING &&
                uiState.pipelineState != DrxUpdatePipelineState.VERIFYING,
            onClick = { updateViewModel.checkForUpdatesAuto(forceRefresh = true) },
            modifier = Modifier.weight(1f).testTag("update_check_btn"),
          )
          DrxSecondaryButton(
            label = strings.whatsNewBtn,
            icon = Icons.Default.Update,
            onClick = onOpenUpdateLog,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(Modifier.height(8.dp))
        DrxSecondaryButton(
          label = strings.updateNewsTitle,
          icon = Icons.Default.Description,
          onClick = onOpenUpdateNews,
          modifier = Modifier.fillMaxWidth().testTag("update_open_news_btn"),
        )
      }
    }

    // Offline Banner
    if (uiState.pipelineState == DrxUpdatePipelineState.OFFLINE) {
      item {
        DrxGlassCard(
          accentColor = drxColors.warningAmber,
          highlighted = true,
          modifier = Modifier.testTag("update_offline_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.CloudOff,
              contentDescription = "Offline",
              tint = drxColors.warningAmber,
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = if (isIndo) "Offline — Menampilkan Status Terakhir" else "Offline — Last Cached Status",
              style = MaterialTheme.typography.titleMedium,
              color = drxColors.warningAmber,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text =
              if (isIndo) {
                "Koneksi internet tidak tersedia. Hubungkan jaringan lalu tekan Coba Lagi untuk memeriksa rilis terbaru dari GitHub Releases."
              } else {
                "No internet connection detected. Connect to a network and tap Retry to check the latest release on GitHub Releases."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Install Unknown Apps Permission Card
    if (!uiState.canInstallPackages) {
      item {
        DrxGlassCard(
          accentColor = drxColors.warningAmber,
          modifier = Modifier.testTag("update_permission_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isIndo) "Izin Instalasi Aplikasi Android" else "Android Install Permission",
              style = MaterialTheme.typography.titleMedium,
            )
            DrxStatusPill(
              text = if (isIndo) "Butuh Izin" else "Needs Access",
              color = drxColors.warningAmber,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text =
              if (isIndo) {
                "Izinkan DRXGameBooster memasang paket pembaruan melalui setelan 'Install unknown apps' Android sebelum memasang APK terverifikasi."
              } else {
                "Allow DRXGameBooster in Android 'Install unknown apps' settings before installing a verified OTA update APK."
              },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(10.dp))
          DrxPrimaryButton(
            label = strings.grantPermission,
            icon = Icons.Default.Security,
            onClick = { updateViewModel.updateManager.openUnknownSourcesSettings() },
            modifier = Modifier.fillMaxWidth().testTag("update_unknown_sources_btn"),
          )
        }
      }
    }

    // Developer Rejection / Policy Warning Card
    uiState.developerWarningMessage?.let { warn ->
      item {
        DrxGlassCard(
          accentColor = drxColors.alertCrimson,
          highlighted = true,
          modifier = Modifier.testTag("update_developer_warning_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Warning,
              contentDescription = "Update Rejected",
              tint = drxColors.alertCrimson,
            )
            Spacer(Modifier.width(10.dp))
            Text(
              text = if (isIndo) "Pembaruan Ditolak / Peringatan Keamanan" else "Update Rejected / Security Warning",
              style = MaterialTheme.typography.titleMedium,
              color = drxColors.alertCrimson,
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = warn,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Latest Release & Download Progress Card
    uiState.selectedManifest?.let { target ->
      item {
        val isDebugBuild = target.apkType.equals("debug", ignoreCase = true)
        val isOfficialRelease =
          !isDebugBuild &&
            (target.apkType.equals("release", ignoreCase = true) ||
              target.apkType.equals("stable", ignoreCase = true) ||
              target.apkType.equals("major", ignoreCase = true))
        val targetHeroRes = remember(target.versionName) { DrxUpdateHeroRegistry.drawableForVersion(target.versionName) }
        val targetNotesLines = remember(target.releaseNotes) { UpdatePolicyEngine.parseReleaseNotesLines(target.releaseNotes) }
        val hasUsableApkPayload = target.downloadUrl.isNotBlank() || uiState.stagedApkFile != null
        DrxGlassCard(
          accentColor = if (isOfficialRelease) drxColors.optimalGreen else drxColors.warningAmber,
          highlighted = uiState.isUpdateAvailable,
          modifier = Modifier.testTag("update_target_manifest_card"),
        ) {
          Image(
            painter = painterResource(id = targetHeroRes),
            contentDescription = "DRX v${target.versionName} artwork",
            contentScale = ContentScale.Crop,
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp)),
          )
          Spacer(Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = if (isIndo) "Rilis Terbaru" else "Latest Release",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (target.title.isNotBlank()) {
                Text(
                  text = target.title,
                  style = MaterialTheme.typography.labelLarge,
                  color = drxColors.neonCyan,
                )
              }
              Text(
                text = "v${target.versionName} (#${target.versionCode})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
              )
              Text(
                text = "${target.appId} • ${target.releaseDate}",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              if (target.fileSizeBytes > 0L) {
                Text(
                  text = "APK Size: ${TimeAndSizeFormatters.formatBytesAuto(target.fileSizeBytes)} • Min Android API ${target.minSdkVersion}",
                  style = DrxTypographyTokens.caption,
                  color = drxColors.neonCyan,
                )
              }
            }
            DrxStatusPill(
              text =
                if (isDebugBuild) "DEBUG BUILD • TESTING ONLY"
                else "OFFICIAL RELEASE • ${target.releaseChannel.uppercase()}",
              color = if (isOfficialRelease) drxColors.optimalGreen else drxColors.warningAmber,
            )
          }

          if (isDebugBuild) {
            Spacer(Modifier.height(6.dp))
            Text(
              text =
                if (isIndo) "Build Debug hanya untuk pengujian internal. Gunakan Release APK resmi untuk pembaruan harian."
                else "Debug build is for internal testing only. Prefer the official Release APK for daily use.",
              style = DrxTypographyTokens.caption,
              color = drxColors.warningAmber,
              softWrap = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          if (targetNotesLines.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(
              text = if (isIndo) "Apa yang Baru:" else "What's New:",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
            Spacer(Modifier.height(4.dp))
            Column(
              modifier = Modifier.fillMaxWidth(),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              targetNotesLines.forEach { line ->
                Text(
                  text = "• $line",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  softWrap = true,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
          if (target.bugFixes.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = if (isIndo) "Perbaikan Bug:" else "Bug Fixes:",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.optimalGreen,
            )
            target.bugFixes.forEach { fix ->
              Text(
                text = "• $fix",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
          if (target.improvements.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(
              text = if (isIndo) "Peningkatan:" else "Improvements:",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
            target.improvements.forEach { imp ->
              Text(
                text = "• $imp",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }

          if (target.sha256.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.VerifiedUser,
                contentDescription = null,
                tint = drxColors.optimalGreen,
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = "SHA-256: ${target.sha256.take(24)}...",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }

          val minRequiredCode = maxOf(target.minSupportedAppVersionCode, prefs.remoteMinimumSupportedVersion)
          val belowMinSupported = installedVc < minRequiredCode
          if ((target.mandatory || belowMinSupported) &&
            target.versionCode > installedVc &&
            hasUsableApkPayload
          ) {
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                if (isIndo) {
                  "Wajib Diperbarui: rilis ini menandai pembaruan wajib atau versi aplikasi di bawah batas minimum (#$minRequiredCode)."
                } else {
                  "Mandatory Update: this release enforces mandatory update or minimum supported build #$minRequiredCode."
                },
              style = MaterialTheme.typography.bodySmall,
              color = drxColors.alertCrimson,
            )
          }

          if (!hasUsableApkPayload && target.versionCode > installedVc) {
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                if (isIndo) {
                  "Aset file APK belum tersedia di server rilis. Tombol unduh disembunyikan hingga file APK dipublikasikan."
                } else {
                  "APK asset is not published on the release server yet. Download action stays hidden until an APK file is attached."
                },
              style = MaterialTheme.typography.bodySmall,
              color = drxColors.warningAmber,
              softWrap = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          if (uiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING) {
            Spacer(Modifier.height(10.dp))
            Text(
              text = if (isIndo) "Progres Unduhan" else "Download Progress",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.neonCyan,
            )
            Spacer(Modifier.height(4.dp))
            val clampedProgress = uiState.downloadProgress.coerceIn(0f, 1f)
            val percent = if (uiState.downloadProgress >= 0f) (clampedProgress * 100f).roundToInt() else 0
            DrxCustomProgressBar(progress = clampedProgress)
            Spacer(Modifier.height(4.dp))
            val speedText =
              if (uiState.downloadSpeedBytesPerSec > 0L) {
                " • ${TimeAndSizeFormatters.formatBytesAuto(uiState.downloadSpeedBytesPerSec)}/s"
              } else {
                ""
              }
            val sizeText =
              if (uiState.totalBytes > 0L) {
                "${TimeAndSizeFormatters.formatBytesAuto(uiState.downloadedBytes)} / ${TimeAndSizeFormatters.formatBytesAuto(uiState.totalBytes)}"
              } else {
                TimeAndSizeFormatters.formatBytesAuto(uiState.downloadedBytes)
              }
            Text(
              text = "$percent% • $sizeText$speedText",
              style = DrxTypographyTokens.caption,
              color = drxColors.neonCyan,
              modifier = Modifier.testTag("update_download_progress_text"),
            )
            Spacer(Modifier.height(10.dp))
            DrxSecondaryButton(
              label = if (isIndo) "Batalkan" else "Cancel",
              icon = Icons.Default.Cancel,
              onClick = { updateViewModel.cancelDownload() },
              modifier = Modifier.fillMaxWidth().testTag("update_cancel_download_btn"),
            )
          }

          uiState.verificationResult?.let { verif ->
            Spacer(Modifier.height(10.dp))
            DrxHairlineDivider()
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                if (verif.isValid) "APK Verified • ${verif.packageName} v${verif.versionName} (#${verif.versionCode})"
                else "Verification Blocked: ${verif.errorReason}",
              style = MaterialTheme.typography.labelMedium,
              color = if (verif.isValid) drxColors.optimalGreen else drxColors.alertCrimson,
            )
            if (verif.sha256Full.isNotBlank()) {
              Text(
                text = "SHA-256: ${verif.sha256Full.take(24)}...",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            verif.signatureMatchesInstalled?.let { matches ->
              Text(
                text =
                  if (matches) (if (isIndo) "Sertifikat penandatanganan cocok dengan aplikasi terpasang." else "Signing certificate matches installed app.")
                  else (if (isIndo) "DITOLAK: Sertifikat penandatanganan berbeda dari aplikasi terpasang." else "BLOCKED: Signing certificate differs from installed app."),
                style = DrxTypographyTokens.caption,
                color = if (matches) drxColors.optimalGreen else drxColors.alertCrimson,
              )
            }
          }

          if (uiState.isUpdateAvailable &&
            target.versionCode > installedVc &&
            (target.downloadUrl.isNotBlank() || uiState.stagedApkFile != null) &&
            uiState.pipelineState != DrxUpdatePipelineState.REJECTED_WARNING
          ) {
            Spacer(Modifier.height(12.dp))
            when (uiState.pipelineState) {
              DrxUpdatePipelineState.AVAILABLE -> {
                DrxPrimaryButton(
                  label = "Download Update",
                  icon = Icons.Default.Download,
                  onClick = { updateViewModel.startDownloadAndVerify() },
                  modifier = Modifier.fillMaxWidth().testTag("update_download_btn"),
                )
              }
              DrxUpdatePipelineState.FAILED -> {
                DrxPrimaryButton(
                  label = if (isIndo) "Coba Lagi" else "Retry",
                  icon = Icons.Default.Refresh,
                  onClick = { updateViewModel.startDownloadAndVerify() },
                  modifier = Modifier.fillMaxWidth().testTag("update_download_btn"),
                )
              }
              DrxUpdatePipelineState.READY_TO_INSTALL,
              DrxUpdatePipelineState.INSTALLING -> {
                DrxPrimaryButton(
                  label = "Install Update",
                  icon = Icons.Default.SystemUpdate,
                  accentColor = drxColors.optimalGreen,
                  onClick = { updateViewModel.installVerifiedApk() },
                  modifier = Modifier.fillMaxWidth().testTag("update_install_btn"),
                )
              }
              else -> {}
            }
          }
        }
      }
    }

    // Smart Update Skip Policy Status
    item {
      DrxGlassCard {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Smart Update Skip Policy",
            style = MaterialTheme.typography.titleMedium,
          )
          DrxStatusPill(
            text = "${prefs.updateSkipCount}/2 skips",
            color = if (uiState.policyState == UpdateOfferPolicyState.MANDATORY_REQUIRED) drxColors.alertCrimson else drxColors.neonCyan,
          )
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text =
            if (isIndo) "Penawaran ke-1 & ke-2 bersifat opsional (Update Sekarang / Nanti). Pada penawaran ke-3 untuk versi target yang sama, pembaruan menjadi wajib. Gagal unduh atau pembatalan unduhan tidak pernah dihitung sebagai skip."
            else "1st & 2nd update offers are optional (Update Now / Later). On the 3rd offer for the same target versionCode, update becomes required. Download failures or cancellations never increment skip count.",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (prefs.updateSkipCount > 0) {
          Spacer(Modifier.height(10.dp))
          DrxSecondaryButton(
            label = if (isIndo) "Reset Penghitung Skip" else "Reset Skip Counter",
            icon = Icons.Default.Refresh,
            onClick = { updateViewModel.resetUpdateSkipCounter() },
            modifier = Modifier.fillMaxWidth().testTag("update_reset_skip_btn"),
          )
        }
      }
    }
  }
}

@Composable
fun SmartUpdateOfferModal(
  uiState: DrxUpdateUiState,
  isIndo: Boolean,
  onUpdateNow: () -> Unit,
  onLater: () -> Unit,
  onExitApp: () -> Unit,
  onViewChangelog: () -> Unit = {},
  onCancelDownload: () -> Unit = {},
) {
  val target = uiState.selectedManifest ?: return
  val drxColors = LocalDrxColors.current
  val hasErrorOrOffline =
    uiState.errorKind != OtaFetchErrorKind.NONE ||
      uiState.isOffline ||
      uiState.pipelineState == DrxUpdatePipelineState.FAILED ||
      uiState.pipelineState == DrxUpdatePipelineState.OFFLINE ||
      uiState.pipelineState == DrxUpdatePipelineState.UP_TO_DATE ||
      uiState.pipelineState == DrxUpdatePipelineState.IDLE
  val hasUsableApkPayload = target.downloadUrl.isNotBlank() || uiState.stagedApkFile != null
  val isMandatory =
    uiState.policyState == UpdateOfferPolicyState.MANDATORY_REQUIRED &&
      !hasErrorOrOffline
  val strings = LocalStrings.current
  val notesBullets =
    remember(target.releaseNotes) {
      UpdatePolicyEngine.parseReleaseNotesLines(target.releaseNotes).take(4)
    }

  Dialog(
    onDismissRequest = { if (!isMandatory) onLater() },
    properties =
      DialogProperties(
        dismissOnBackPress = !isMandatory,
        dismissOnClickOutside = !isMandatory,
      ),
  ) {
    DrxAnimatedModalContainer {
      DrxGlassCard(
        accentColor = if (isMandatory) drxColors.alertCrimson else drxColors.electricBlue,
        highlighted = true,
        cornerRadius = 24.dp,
        modifier = Modifier.fillMaxWidth().testTag("smart_update_offer_modal"),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = if (isMandatory) Icons.Default.Warning else Icons.Default.SystemUpdate,
            contentDescription = null,
            tint = if (isMandatory) drxColors.alertCrimson else drxColors.neonCyan,
          )
          Spacer(Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                if (isMandatory) (if (isIndo) "Pembaruan Wajib" else "Required Update")
                else "DRX UPDATE AVAILABLE",
              style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            )
            Text(
              text = "Version ${target.versionName} (Build #${target.versionCode}) • ${target.apkType.uppercase()}",
              style = DrxTypographyTokens.caption,
              color = drxColors.neonCyan,
            )
          }
        }

        Spacer(Modifier.height(6.dp))
        Text(
          text =
            target.title.ifBlank {
              if (isIndo) "Pengalaman baru DRX telah siap." else "A new DRX experience is ready."
            },
          style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
          color = drxColors.silver,
        )

        Spacer(Modifier.height(10.dp))
        val belowMinSupported =
          BuildConfig.VERSION_CODE < target.minSupportedAppVersionCode
        if (isMandatory) {
          Text(
            text =
              when {
                target.mandatory || belowMinSupported ->
                  if (isIndo) {
                    "Pembaruan ini diwajibkan oleh sistem kontrol DRX agar fitur tetap kompatibel."
                  } else {
                    "This update is required by DRX remote version policy to stay compatible."
                  }
                else -> strings.updateMandatoryNotice
              },
            style = MaterialTheme.typography.bodySmall,
            color = drxColors.alertCrimson,
          )
          Spacer(Modifier.height(6.dp))
        }
        if (notesBullets.isNotEmpty()) {
          Text(
            text = if (isIndo) "Apa yang Baru:" else "What's New:",
            style = MaterialTheme.typography.labelLarge,
            color = drxColors.neonCyan,
          )
          Spacer(Modifier.height(4.dp))
          Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            notesBullets.forEach { bullet ->
              Text(
                text = "• $bullet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                softWrap = true,
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }

        if (uiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING ||
          uiState.pipelineState == DrxUpdatePipelineState.VERIFYING
        ) {
          Spacer(Modifier.height(10.dp))
          val clampedProgress = uiState.downloadProgress.coerceIn(0f, 1f)
          val percent = (clampedProgress * 100f).roundToInt()
          DrxCustomProgressBar(progress = clampedProgress)
          Spacer(Modifier.height(4.dp))
          val speedSuffix =
            if (uiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING &&
              uiState.downloadSpeedBytesPerSec > 0L
            ) {
              " • $percent% (${TimeAndSizeFormatters.formatBytesAuto(uiState.downloadSpeedBytesPerSec)}/s)"
            } else {
              ""
            }
          Text(
            text = uiState.statusMessage + speedSuffix,
            style = DrxTypographyTokens.caption,
            color = drxColors.neonCyan,
          )
        }

        uiState.errorMessage?.let { err ->
          Spacer(Modifier.height(8.dp))
          Text(
            text = err,
            style = MaterialTheme.typography.bodySmall,
            color = drxColors.alertCrimson,
          )
        }

        Spacer(Modifier.height(14.dp))
        val isDownloading = uiState.pipelineState == DrxUpdatePipelineState.DOWNLOADING
        val isVerifying = uiState.pipelineState == DrxUpdatePipelineState.VERIFYING
        val isBusy = isDownloading || isVerifying
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          if (isDownloading) {
            DrxSecondaryButton(
              label = if (isIndo) "Batalkan" else "Cancel",
              onClick = onCancelDownload,
              modifier = Modifier.weight(1f).testTag("smart_update_cancel_btn"),
            )
          } else if (isMandatory) {
            DrxSecondaryButton(
              label = strings.updateExitAppBtn,
              onClick = onExitApp,
              modifier = Modifier.weight(1f).testTag("smart_update_exit_btn"),
            )
          } else {
            DrxSecondaryButton(
              label =
                if (hasErrorOrOffline) {
                  if (isIndo) "Tutup Sementara" else "Close"
                } else {
                  strings.updateLaterBtn
                },
              onClick = onLater,
              modifier = Modifier.weight(1f).testTag("smart_update_later_btn"),
            )
          }
          DrxPrimaryButton(
            label =
              when {
                isBusy -> if (isIndo) "Memproses..." else "Processing..."
                uiState.stagedApkFile != null -> "Install Update"
                uiState.errorMessage != null -> if (isIndo) "Coba Lagi" else "Retry"
                else -> "Download Update"
              },
            enabled = !isBusy && (hasUsableApkPayload || uiState.errorMessage != null || isMandatory),
            accentColor = if (isMandatory) drxColors.alertCrimson else drxColors.electricBlue,
            onClick = onUpdateNow,
            modifier = Modifier.weight(1f).testTag("smart_update_now_btn"),
          )
        }

        if (!isMandatory) {
          Spacer(Modifier.height(8.dp))
          DrxSecondaryButton(
            label = strings.viewChangelogBtn,
            icon = Icons.Default.Update,
            onClick = onViewChangelog,
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("smart_update_changelog_btn"),
          )
        }
      }
    }
  }
}
