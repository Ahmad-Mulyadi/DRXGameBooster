package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxUpdateViewModel

@Composable
fun UpdateNewsScreen(
  updateViewModel: DrxUpdateViewModel,
  onOpenUpdateCenter: () -> Unit = {},
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val prefs by updateViewModel.userPrefs.collectAsStateWithLifecycle()
  val uiState by updateViewModel.uiState.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    updateViewModel.refreshInstallPermissionState()
    updateViewModel.checkForUpdatesAuto(forceRefresh = false)
  }

  val target = uiState.selectedManifest
  val statusLabel =
    when (uiState.pipelineState) {
      DrxUpdatePipelineState.UP_TO_DATE -> if (isIndo) "VERSI TERBARU" else "UP TO DATE"
      DrxUpdatePipelineState.AVAILABLE -> if (isIndo) "UPDATE TERSEDIA" else "UPDATE AVAILABLE"
      DrxUpdatePipelineState.READY_TO_INSTALL -> if (isIndo) "SIAP PASANG" else "READY TO INSTALL"
      DrxUpdatePipelineState.DOWNLOADING -> if (isIndo) "MENGUNDUH" else "DOWNLOADING"
      DrxUpdatePipelineState.VERIFYING -> if (isIndo) "MEMVERIFIKASI" else "VERIFYING"
      DrxUpdatePipelineState.REJECTED_WARNING -> if (isIndo) "DIBLOKIR" else "BLOCKED"
      DrxUpdatePipelineState.OFFLINE -> "OFFLINE"
      DrxUpdatePipelineState.SOURCE_NOT_CONFIGURED -> if (isIndo) "SUMBER BELUM DIATUR" else "UNCONFIGURED"
      DrxUpdatePipelineState.FAILED -> if (isIndo) "GAGAL" else "FAILED"
      else -> uiState.pipelineState.name
    }

  val statusColor =
    when (uiState.pipelineState) {
      DrxUpdatePipelineState.UP_TO_DATE,
      DrxUpdatePipelineState.READY_TO_INSTALL -> drxColors.optimalGreen
      DrxUpdatePipelineState.AVAILABLE -> drxColors.neonCyan
      DrxUpdatePipelineState.REJECTED_WARNING,
      DrxUpdatePipelineState.FAILED -> drxColors.alertCrimson
      else -> drxColors.warningAmber
    }

  val latestCatalogEntry = DrxUpdateCatalog.entries.firstOrNull()
  val displayVersionName = target?.versionName ?: latestCatalogEntry?.versionNumber ?: BuildConfig.VERSION_NAME
  val displayVersionCode = target?.versionCode ?: BuildConfig.VERSION_CODE
  val displayReleaseDate = target?.releaseDate?.ifBlank { BuildConfig.BUILD_DATE } ?: BuildConfig.BUILD_DATE
  val displayChannel = target?.releaseChannel?.ifBlank { target.apkType } ?: "stable"
  val displaySize =
    target?.fileSizeBytes?.takeIf { it > 0L }?.let { TimeAndSizeFormatters.formatBytesAuto(it) } ?: "N/A"
  val whatsNewText =
    target?.releaseNotes?.takeIf { it.isNotBlank() }
      ?: latestCatalogEntry?.newFeatures?.joinToString("\n• ", prefix = "• ")?.takeIf { latestCatalogEntry.newFeatures.isNotEmpty() }
      ?: latestCatalogEntry?.additionalNotes
      ?: ""
  val bugFixes =
    target?.bugFixes?.takeIf { it.isNotEmpty() }
      ?: latestCatalogEntry?.bugFixes.orEmpty()
  val improvements =
    target?.improvements?.takeIf { it.isNotEmpty() }
      ?: latestCatalogEntry?.improvements.orEmpty()

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("update_news_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 32.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.updateNewsTitle,
        subtitle = strings.updateNewsSub,
        onBack = onBack,
      )
    }

    // Latest Release Metadata Card
    item {
      DrxGlassCard(
        accentColor = statusColor,
        highlighted = uiState.isUpdateAvailable,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("update_news_latest_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Default.NewReleases,
              contentDescription = null,
              tint = statusColor,
              modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Rilis Terbaru" else "Latest Release",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = MaterialTheme.colorScheme.onSurface,
            )
          }
          DrxStatusPill(text = statusLabel, color = statusColor)
        }

        Spacer(Modifier.height(12.dp))
        UpdateNewsMetaRow(
          label = if (isIndo) "Nama Versi" else "Version Name",
          value = "v$displayVersionName (#$displayVersionCode)",
        )
        UpdateNewsMetaRow(
          label = if (isIndo) "Versi Terpasang" else "Installed",
          value = "v${BuildConfig.VERSION_NAME} (#${BuildConfig.VERSION_CODE})",
        )
        UpdateNewsMetaRow(
          label = if (isIndo) "Tanggal Rilis" else "Release Date",
          value = displayReleaseDate,
        )
        UpdateNewsMetaRow(
          label = if (isIndo) "Kanal Rilis" else "Channel",
          value = displayChannel.uppercase(),
        )
        UpdateNewsMetaRow(
          label = if (isIndo) "Ukuran Unduhan" else "Download Size",
          value = displaySize,
        )
        UpdateNewsMetaRow(
          label = if (isIndo) "Status Pembaruan" else "Update Status",
          value = uiState.statusMessage.ifBlank { statusLabel },
        )

        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          DrxSecondaryButton(
            label = if (isIndo) "Periksa Update" else "Check Updates",
            icon = Icons.Default.Refresh,
            onClick = { updateViewModel.checkForUpdatesAuto(forceRefresh = true) },
            modifier = Modifier.weight(1f).testTag("update_news_check_btn"),
          )
          if (uiState.isUpdateAvailable &&
            target != null &&
            target.versionCode > BuildConfig.VERSION_CODE &&
            uiState.pipelineState != DrxUpdatePipelineState.REJECTED_WARNING
          ) {
            val actionLabel =
              if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                if (isIndo) "Pasang Update" else "Install Update"
              } else {
                if (isIndo) "Unduh Update" else "Download Update"
              }
            DrxPrimaryButton(
              label = actionLabel,
              icon =
                if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                  Icons.Default.SystemUpdate
                } else {
                  Icons.Default.Download
                },
              accentColor = drxColors.optimalGreen,
              onClick = {
                if (uiState.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) {
                  updateViewModel.installVerifiedApk()
                } else {
                  updateViewModel.startDownloadAndVerify()
                }
                onOpenUpdateCenter()
              },
              modifier = Modifier.weight(1f).testTag("update_news_download_btn"),
            )
          } else {
            DrxPrimaryButton(
              label = strings.updateCenterTitle,
              icon = Icons.Default.SystemUpdate,
              onClick = onOpenUpdateCenter,
              modifier = Modifier.weight(1f).testTag("update_news_open_center_btn"),
            )
          }
        }
      }
    }

    // What's New Card
    if (whatsNewText.isNotBlank()) {
      item {
        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          modifier = Modifier.testTag("update_news_whats_new_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.NewReleases,
              contentDescription = null,
              tint = drxColors.neonCyan,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Apa yang Baru" else "What's New",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(Modifier.height(8.dp))
          Text(
            text = whatsNewText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Bug Fixes Card
    if (bugFixes.isNotEmpty()) {
      item {
        DrxGlassCard(
          accentColor = drxColors.optimalGreen,
          modifier = Modifier.testTag("update_news_bug_fixes_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.Default.Build,
              contentDescription = null,
              tint = drxColors.optimalGreen,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Perbaikan Bug" else "Bug Fixes",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(Modifier.height(8.dp))
          bugFixes.forEach { fix ->
            UpdateNewsBulletRow(text = fix, accent = drxColors.optimalGreen)
          }
        }
      }
    }

    // Improvements Card
    if (improvements.isNotEmpty()) {
      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          modifier = Modifier.testTag("update_news_improvements_card"),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
              imageVector = Icons.AutoMirrored.Filled.TrendingUp,
              contentDescription = null,
              tint = drxColors.electricBlue,
              modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = if (isIndo) "Peningkatan" else "Improvements",
              style = MaterialTheme.typography.titleMedium,
            )
          }
          Spacer(Modifier.height(8.dp))
          improvements.forEach { imp ->
            UpdateNewsBulletRow(text = imp, accent = drxColors.electricBlue)
          }
        }
      }
    }

    // Release Archive
    item {
      DrxSectionHeader(title = if (isIndo) "Riwayat Rilis DRX" else "DRX Release History")
    }

    items(DrxUpdateCatalog.entries, key = { it.versionNumber }) { entry ->
      DrxGlassCard(accentColor = drxColors.electricBlue) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "v${entry.versionNumber} — ${entry.title}",
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
          )
          DrxStatusPill(text = entry.releaseDate, color = drxColors.neonCyan)
        }
        val entrySummary =
          entry.newFeatures.firstOrNull() ?: entry.additionalNotes
        if (entrySummary.isNotBlank()) {
          Spacer(Modifier.height(6.dp))
          Text(
            text = entrySummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        if (entry.bugFixes.isNotEmpty()) {
          Spacer(Modifier.height(8.dp))
          DrxHairlineDivider()
          Spacer(Modifier.height(6.dp))
          entry.bugFixes.take(3).forEach { fix ->
            UpdateNewsBulletRow(text = fix, accent = drxColors.optimalGreen)
          }
        }
      }
    }
  }
}

@Composable
private fun UpdateNewsMetaRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.width(12.dp))
    Text(
      text = value,
      style = DrxTypographyTokens.numericReadout.copy(fontWeight = FontWeight.SemiBold),
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}

@Composable
private fun UpdateNewsBulletRow(text: String, accent: Color) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Icon(
      imageVector = Icons.Default.CheckCircle,
      contentDescription = null,
      tint = accent,
      modifier = Modifier.padding(top = 2.dp).size(14.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = text,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}
