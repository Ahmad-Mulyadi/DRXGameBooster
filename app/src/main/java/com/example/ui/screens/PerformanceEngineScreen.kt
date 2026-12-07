package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DisplaySettings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.FpsStabilityMode
import com.example.data.model.LanguageMode
import com.example.i18n.LocalStrings
import com.example.system.TimeAndSizeFormatters
import com.example.system.safeRoundToInt
import com.example.ui.theme.DrxCustomProgressBar
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxHairlineDivider
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxSectionHeader
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.viewmodel.DrxMainViewModel
import java.util.Locale

@Composable
fun PerformanceEngineScreen(
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val context = LocalContext.current
  val activity = LocalActivity.current

  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val honestFps by viewModel.honestFpsSnapshot.collectAsStateWithLifecycle()
  val scanReport by viewModel.latestScanReport.collectAsStateWithLifecycle()
  val optimizeReport by viewModel.latestOptimizationReport.collectAsStateWithLifecycle()
  val isOptimizing by viewModel.isOptimizingPerformance.collectAsStateWithLifecycle()
  val gameModeCompat by viewModel.gameModeCompatInfo.collectAsStateWithLifecycle()
  val scanHistory by viewModel.performanceScans.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()

  val isIndo = prefs.language == LanguageMode.INDONESIAN

  LaunchedEffect(Unit) {
    viewModel.runSmartPerformanceScan()
    viewModel.refreshGameModeCompatibility(null)
  }

  LazyColumn(
    modifier = Modifier.fillMaxSize().background(Color.Transparent).testTag("performance_engine_list"),
    contentPadding = PaddingValues(start = 16.dp, top = 14.dp, end = 16.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.perfEngineTitle,
        subtitle = strings.perfEngineSub,
        onBack = onBack,
      )
    }

    // 1. Hero Visual Banner + DRX Safe Mode Active Badge
    item {
      DrxGlassCard(
        accentColor = drxColors.optimalGreen,
        highlighted = true,
        cornerRadius = 24.dp,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.testTag("safety_guard_card"),
      ) {
        Box(
          modifier = Modifier.fillMaxWidth().height(136.dp),
        ) {
          Image(
            painter = painterResource(id = R.drawable.img_drx_perf_engine_art),
            contentDescription = strings.perfEngineTitle,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
          )
          Box(
            modifier =
              Modifier
                .fillMaxSize()
                .background(
                  Brush.verticalGradient(
                    listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.80f))
                  )
                )
          )
          Column(
            modifier = Modifier.align(Alignment.BottomStart).padding(14.dp),
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              DrxStatusPill(
                text = strings.gameSafetyGuardBadge,
                color = drxColors.optimalGreen,
              )
              DrxStatusPill(
                text = strings.autoFpsAntiCheatBadge,
                color = drxColors.neonCyan,
              )
            }
            Spacer(Modifier.height(6.dp))
            Text(
              text = strings.gameSafetyGuardTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = Color.White,
            )
          }
        }
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            text = strings.gameSafetyGuardBody,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          val guarantees =
            if (isIndo) {
              listOf(
                "Tidak mengedit file APK/OBB/database game",
                "Tidak membaca token, login, atau data akun",
                "Tidak menyuntik memori atau memodifikasi paket jaringan",
              )
            } else {
              listOf(
                "Zero game APK, OBB, or save database modifications",
                "Zero access to player tokens, credentials, or accounts",
                "Zero process/memory injection or network packet tampering",
              )
            }
          guarantees.forEach { item ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = drxColors.optimalGreen,
                modifier = Modifier.size(15.dp),
              )
              Spacer(Modifier.width(6.dp))
              Text(
                text = item,
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurface,
              )
            }
          }
        }
      }
    }

    // 2. Honest & Transparent FPS Monitor Card
    item {
      DrxGlassCard(
        accentColor = drxColors.neonCyan,
        cornerRadius = 22.dp,
        modifier = Modifier.testTag("honest_fps_card"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
              imageVector = Icons.Default.Speed,
              contentDescription = null,
              tint = drxColors.neonCyan,
              modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
              text = strings.honestFpsMonitorTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
          }
          DrxStatusPill(
            text = if (honestFps.isUiMeasurementActive) "LIVE" else "IDLE",
            color = if (honestFps.isUiMeasurementActive) drxColors.optimalGreen else drxColors.warningAmber,
          )
        }

        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          HonestMetricBox(
            label = strings.drxUiFpsLabel,
            value = honestFps.drxUiFps?.let { "${it.safeRoundToInt()} FPS" } ?: "Not Available",
            sub = honestFps.frameTimeMs?.let { String.format(Locale.US, "%.1f ms frame", it) } ?: "Choreographer",
            accent = drxColors.neonCyan,
            modifier = Modifier.weight(1f),
          )
          HonestMetricBox(
            label = strings.displayRefreshHzLabel,
            value = "${honestFps.displayRefreshRateHz.safeRoundToInt()} Hz",
            sub = honestFps.frameStabilityPercent?.let { "Stability $it%" } ?: "Display.Mode",
            accent = drxColors.electricBlue,
            modifier = Modifier.weight(1f),
          )
        }
        Spacer(Modifier.height(8.dp))
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = drxColors.elevatedSurface,
          border = BorderStroke(1.dp, drxColors.warningAmber.copy(alpha = 0.35f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(10.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = strings.externalGameFpsLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
              )
              DrxStatusPill(
                text = honestFps.externalGameFpsText,
                color = drxColors.warningAmber,
              )
            }
            Spacer(Modifier.height(4.dp))
            Text(
              text = honestFps.externalGameFpsNote,
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // 3. FPS Stability Mode Selector + One-Tap Scan & Optimize Actions
    item {
      DrxGlassCard(
        accentColor = drxColors.electricBlue,
        cornerRadius = 22.dp,
      ) {
        Text(
          text = if (isIndo) "Mode Stabilitas FPS" else "FPS Stability Mode",
          style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          items(FpsStabilityMode.entries) { mode ->
            val selected = prefs.fpsStabilityMode == mode
            DrxFilterPill(
              label = if (isIndo) mode.labelId else mode.labelEn,
              selected = selected,
              onClick = { viewModel.setFpsStabilityMode(mode) },
              modifier = Modifier.testTag("fps_mode_${mode.id}"),
            )
          }
        }
        Spacer(Modifier.height(6.dp))
        Text(
          text = if (isIndo) prefs.fpsStabilityMode.descriptionId else prefs.fpsStabilityMode.descriptionEn,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          DrxSecondaryButton(
            label = strings.scanPerformanceBtn,
            icon = Icons.Default.Radar,
            onClick = { viewModel.runSmartPerformanceScan() },
            modifier = Modifier.weight(1f).testTag("scan_performance_btn"),
          )
          DrxPrimaryButton(
            label = if (isOptimizing) strings.boostingLabel else strings.optimizeGamingBtn,
            icon = Icons.Default.Bolt,
            enabled = !isOptimizing,
            onClick = { viewModel.runOneTapGamingOptimization(activity) },
            modifier = Modifier.weight(1f).testTag("optimize_gaming_btn"),
          )
        }
      }
    }

    // 4. Before vs After Optimization Report
    optimizeReport?.let { rep ->
      item {
        DrxGlassCard(
          accentColor = drxColors.optimalGreen,
          highlighted = true,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("before_after_report_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = strings.beforeAfterReportTitle,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            DrxStatusPill(
              text = if (isIndo) rep.mode.labelId else rep.mode.labelEn,
              color = drxColors.optimalGreen,
            )
          }
          Spacer(Modifier.height(8.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HonestMetricBox(
              label = if (isIndo) "RAM Bebas" else "Free RAM",
              value = "${rep.ramBeforeFreeMb} → ${rep.ramAfterFreeMb} MB",
              sub = "${(rep.ramAfterFreeMb - rep.ramBeforeFreeMb).let { if (it >= 0) "+$it" else "$it" }} MB",
              accent = drxColors.optimalGreen,
              modifier = Modifier.weight(1f),
            )
            HonestMetricBox(
              label = if (isIndo) "Cache DRX" else "DRX Cache",
              value = "${rep.drxCacheBeforeKb} → ${rep.drxCacheAfterKb} KB",
              sub = if (rep.adpfEngaged) "ADPF Active" else "Safe Sync",
              accent = drxColors.neonCyan,
              modifier = Modifier.weight(1f),
            )
          }
          Spacer(Modifier.height(8.dp))
          Text(
            text = rep.honestOutcomeSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(Modifier.height(8.dp))
          rep.actionsApplied.forEach { act ->
            Text(
              text = "• $act",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (rep.userGuidanceSteps.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            DrxHairlineDivider()
            Spacer(Modifier.height(8.dp))
            Text(
              text = if (isIndo) "Panduan Setelan Android Terkait:" else "Recommended Android Settings Actions:",
              style = MaterialTheme.typography.labelMedium,
              color = drxColors.iceBlue,
            )
            Spacer(Modifier.height(4.dp))
            rep.userGuidanceSteps.forEach { step ->
              Text(
                text = "→ $step",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DrxSecondaryButton(
              label = if (isIndo) "Setelan Layar" else "Display",
              icon = Icons.Default.DisplaySettings,
              onClick = {
                runCatching {
                  context.startActivity(
                    Intent(Settings.ACTION_DISPLAY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }
              },
              modifier = Modifier.weight(1f),
            )
            DrxSecondaryButton(
              label = if (isIndo) "Baterai" else "Battery",
              icon = Icons.Default.BatteryChargingFull,
              onClick = {
                runCatching {
                  context.startActivity(
                    Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  )
                }.onFailure {
                  runCatching {
                    context.startActivity(
                      Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                  }
                }
              },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }

    // 5. Smart Performance Scan Breakdown
    scanReport?.let { scan ->
      item {
        DrxGlassCard(
          accentColor = drxColors.electricBlue,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("smart_scan_report_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = if (isIndo) "Hasil Smart Performance Scan" else "Smart Performance Scan Result",
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            )
            DrxStatusPill(
              text = "${scan.readinessScore}/100",
              color = if (scan.readinessScore >= 80) drxColors.optimalGreen else if (scan.readinessScore >= 60) drxColors.warningAmber else drxColors.alertCrimson,
            )
          }
          Spacer(Modifier.height(8.dp))
          val barAccent = if (scan.readinessScore >= 80) drxColors.optimalGreen else drxColors.warningAmber
          DrxCustomProgressBar(
            progress = scan.readinessScore / 100f,
            startColor = barAccent,
            endColor = barAccent,
          )
          Spacer(Modifier.height(10.dp))
          ScanMetricRow(
            if (isIndo) "RAM Tersedia" else "Available RAM",
            "${scan.ramFreeMb} / ${scan.ramTotalMb} MB (${scan.ramUsedPercent.safeRoundToInt()}%)",
          )
          ScanMetricRow(
            if (isIndo) "Heap & Cache DRX" else "DRX Heap & Cache",
            String.format(Locale.US, "%.1f/%.0f MB • %d KB", scan.drxHeapUsedMb, scan.drxHeapMaxMb, scan.drxCacheBytes / 1024L),
          )
          ScanMetricRow(
            if (isIndo) "Penyimpanan Bebas" else "Free Storage",
            TimeAndSizeFormatters.formatBytesAuto(scan.storageFreeBytes),
          )
          ScanMetricRow(
            if (isIndo) "Baterai & Thermal" else "Battery & Thermal",
            String.format(Locale.US, "%d%% (%s) • %.1f°C • %s", scan.batteryLevelPercent, scan.batteryHealthLabel, scan.batteryTempC, scan.thermalStatusLabel),
          )
          ScanMetricRow(
            if (isIndo) "Layar & Mode Daya OS" else "Display & OS Power Saver",
            "${scan.displayRefreshRateHz.safeRoundToInt()} Hz (${scan.supportedRefreshRates.joinToString("/") { "${it.safeRoundToInt()}" }}Hz) • Saver: ${if (scan.isPowerSaveMode) "ON" else "OFF"}",
          )
          ScanMetricRow(
            if (isIndo) "Jaringan & Layanan DRX" else "Network & DRX Services",
            "${scan.networkSummary} • ${scan.activeDrxServicesCount} Active",
          )
          ScanMetricRow(
            if (isIndo) "Aplikasi Latar (Usage Access)" else "Background Apps (Usage Access)",
            if (!scan.hasUsageAccess) "Not Available"
            else if (scan.backgroundAdvisories.isEmpty()) (if (isIndo) "Tidak ada yang berat" else "None heavy")
            else scan.backgroundAdvisories.joinToString(", ") { "${it.appName} (${it.foregroundMinutesRecent}m)" },
          )
          Spacer(Modifier.height(8.dp))
          scan.recommendations.forEach { r ->
            Text(
              text = "• $r",
              style = DrxTypographyTokens.caption,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    // 6. Android Game Mode Compatibility Card
    gameModeCompat?.let { gm ->
      item {
        DrxGlassCard(
          accentColor = drxColors.neonCyan,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("game_mode_compat_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(
                imageVector = Icons.Default.SportsEsports,
                contentDescription = null,
                tint = drxColors.neonCyan,
                modifier = Modifier.size(20.dp),
              )
              Spacer(Modifier.width(8.dp))
              Text(
                text = strings.gameModeCompatTitle,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
            DrxStatusPill(
              text = gm.supportBadgeLabel,
              color = if (gm.apiSupported) drxColors.optimalGreen else drxColors.warningAmber,
            )
          }
          Spacer(Modifier.height(8.dp))
          ScanMetricRow("OS", gm.androidReleaseLabel)
          ScanMetricRow("GameManager Mode", gm.osGameModeLabel)
          ScanMetricRow(
            "Interventions API (13+)",
            if (gm.interventionsApiSupported) "Supported" else "Not Available (< Android 13)",
          )
          gm.targetPackageName?.let { pkg ->
            ScanMetricRow(
              "Manifest CATEGORY_GAME",
              if (gm.targetIsCategoryGame) "$pkg (Yes)" else "$pkg (Unset / Other)",
            )
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = gm.explanation,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // 7. Saved Scan & Optimization History
    item {
      DrxSectionHeader(
        title = if (isIndo) "Riwayat Scan & Optimasi (${scanHistory.size})" else "Scan & Optimization History (${scanHistory.size})",
      )
    }
    if (scanHistory.isEmpty()) {
      item {
        DrxGlassCard {
          Text(
            text = if (isIndo) "Belum ada riwayat pemindaian atau optimasi tersimpan." else "No saved performance scans or optimizations yet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      items(scanHistory.take(12), key = { it.id }) { row ->
        DrxGlassCard(
          accentColor = if (row.kind == "OPTIMIZE") drxColors.optimalGreen else drxColors.neonCyan,
          contentPadding = PaddingValues(12.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${row.kind} • ${row.modeId.uppercase(Locale.US)}",
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            )
            DrxStatusPill(
              text = "Score ${row.readinessScore} • ${TimeAndSizeFormatters.formatDateTimeWithZone(row.timestampMs, isIndo)}",
              color = if (row.kind == "OPTIMIZE") drxColors.optimalGreen else drxColors.neonCyan,
            )
          }
          Spacer(Modifier.height(4.dp))
          Text(
            text = row.honestOutcomeSummary,
            style = DrxTypographyTokens.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Composable
private fun HonestMetricBox(
  label: String,
  value: String,
  sub: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  val drxColors = LocalDrxColors.current
  Surface(
    shape = RoundedCornerShape(14.dp),
    color = drxColors.elevatedSurface,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.28f)),
    modifier = modifier,
  ) {
    Column(modifier = Modifier.padding(10.dp)) {
      Text(
        text = label,
        style = DrxTypographyTokens.caption,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"),
        color = accent,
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
}

@Composable
private fun ScanMetricRow(label: String, value: String) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = DrxTypographyTokens.caption,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.weight(0.42f),
    )
    Text(
      text = value,
      style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(0.58f),
    )
  }
}
