package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.db.GameEntity
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.DiagnosticPillarCard
import com.example.system.DiagnosticPillarSeverity
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxDiagnosticsViewModel

@Composable
fun DiagnosticReportScreen(
  diagnosticsViewModel: DrxDiagnosticsViewModel,
  games: List<GameEntity>,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val context = LocalContext.current
  val clipboard = LocalClipboardManager.current
  val prefs by diagnosticsViewModel.userPrefs.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN
  val report by diagnosticsViewModel.diagnosticReport.collectAsStateWithLifecycle()
  val isGenerating by diagnosticsViewModel.isGeneratingDiagnosticReport.collectAsStateWithLifecycle()
  var bannerMsg by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(Unit) {
    if (report == null) {
      diagnosticsViewModel.generateDiagnosticReport(games = games, includeNetworkProbe = true)
    }
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("diagnostic_report_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 110.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.diagnosticReportTitle,
        subtitle = strings.diagnosticReportSub,
        onBack = onBack,
      )
    }

    if (!bannerMsg.isNullOrBlank()) {
      item {
        DrxNotificationBanner(
          title = bannerMsg!!,
          body = if (isIndo) "Tersedia untuk dibagikan dari aplikasi atau papan klip." else "Ready to paste or share anywhere.",
          accentColor = drxColors.optimalGreen,
          onDismiss = { bannerMsg = null },
        )
      }
    }

    item {
      val current = report
      val summaryColor =
        when (current?.overallSeverity) {
          DiagnosticPillarSeverity.CRITICAL -> drxColors.alertCrimson
          DiagnosticPillarSeverity.CAUTION -> drxColors.warningAmber
          else -> drxColors.optimalGreen
        }
      DrxGlassCard(highlighted = true, accentColor = summaryColor) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = if (isIndo) "RINGKASAN DIAGNOSTIK" else "DIAGNOSTIC SNAPSHOT",
              style = MaterialTheme.typography.labelSmall,
              color = drxColors.neonCyan,
            )
            Spacer(Modifier.height(4.dp))
            Text(
              text = current?.overallSummaryLabel
                ?: if (isIndo) "Menyiapkan snapshot..." else "Collecting hardware snapshot...",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            if (current != null) {
              Spacer(Modifier.height(4.dp))
              Text(
                text = "${current.deviceModel} • ${current.androidVersionLabel}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = TimeAndSizeFormatters.formatDateTimeWithZone(current.generatedAtMs, isIndo),
                style = MaterialTheme.typography.labelSmall,
                color = drxColors.mutedText,
              )
            }
          }
          if (isGenerating) {
            CircularProgressIndicator(
              modifier = Modifier.size(28.dp),
              strokeWidth = 2.5.dp,
              color = drxColors.neonCyan,
            )
          } else if (current != null) {
            DrxStatusPill(
              text = current.overallSeverity.name,
              color = summaryColor,
            )
          }
        }

        Spacer(Modifier.height(14.dp))
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          DrxSecondaryButton(
            label = if (isIndo) "Pindai Ulang" else "Refresh",
            icon = Icons.Default.Refresh,
            enabled = !isGenerating,
            onClick = { diagnosticsViewModel.generateDiagnosticReport(games = games, includeNetworkProbe = true) },
            modifier = Modifier.weight(1f).testTag("diag_report_refresh_btn"),
          )
          DrxSecondaryButton(
            label = if (isIndo) "Salin" else "Copy",
            icon = Icons.Default.ContentCopy,
            enabled = current != null,
            onClick = {
              current?.let {
                clipboard.setText(AnnotatedString(it.formattedShareText))
                bannerMsg = strings.copiedToClipboardLabel
              }
            },
            modifier = Modifier.weight(1f).testTag("diag_report_copy_btn"),
          )
          DrxPrimaryButton(
            label = if (isIndo) "Bagikan" else "Share",
            icon = Icons.Default.Share,
            enabled = current != null,
            onClick = {
              current?.let { rep ->
                val sendIntent =
                  Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_SUBJECT, "DRX Diagnostic Report (${rep.deviceModel})")
                    putExtra(Intent.EXTRA_TEXT, rep.formattedShareText)
                  }
                runCatching {
                  context.startActivity(
                    Intent.createChooser(
                      sendIntent,
                      if (isIndo) "Bagikan Laporan Diagnostik DRX" else "Share DRX Diagnostic Report",
                    )
                  )
                }.onFailure {
                  bannerMsg = if (isIndo) "Tidak ada aplikasi berbagi yang tersedia." else "No share target app available."
                }
              }
            },
            modifier = Modifier.weight(1f).testTag("diag_report_share_btn"),
          )
        }
      }
    }

    report?.let { current ->
      items(current.pillars, key = { it.id }) { pillar ->
        DiagnosticPillarCardItem(pillar = pillar)
      }
    }
  }
}

@Composable
private fun DiagnosticPillarCardItem(pillar: DiagnosticPillarCard) {
  val drxColors = LocalDrxColors.current
  val accent: Color =
    when (pillar.severity) {
      DiagnosticPillarSeverity.OPTIMAL -> drxColors.optimalGreen
      DiagnosticPillarSeverity.CAUTION -> drxColors.warningAmber
      DiagnosticPillarSeverity.CRITICAL -> drxColors.alertCrimson
    }
  val icon: ImageVector =
    when (pillar.id) {
      "thermal" -> Icons.Default.Thermostat
      "memory" -> Icons.Default.Memory
      "storage" -> Icons.Default.Storage
      "network" -> Icons.Default.NetworkCheck
      "battery" -> Icons.Default.BatteryChargingFull
      else -> Icons.Default.Security
    }

  DrxGlassCard(
    accentColor = accent,
    highlighted = pillar.severity != DiagnosticPillarSeverity.OPTIMAL,
    modifier = Modifier.testTag("diag_pillar_${pillar.id}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Surface(
        shape = RoundedCornerShape(12.dp),
        color = accent.copy(alpha = 0.14f),
        contentColor = accent,
        modifier = Modifier.size(40.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Icon(
            imageVector = icon,
            contentDescription = pillar.title,
            tint = accent,
            modifier = Modifier.size(20.dp),
          )
        }
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = pillar.title,
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = pillar.primaryMetric,
          style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
          color = accent,
        )
      }
      DrxStatusPill(text = pillar.statusLabel, color = accent)
    }

    if (pillar.details.isNotEmpty()) {
      Spacer(Modifier.height(10.dp))
      pillar.details.forEach { line ->
        Text(
          text = "• $line",
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(vertical = 2.dp),
        )
      }
    }
  }
}
