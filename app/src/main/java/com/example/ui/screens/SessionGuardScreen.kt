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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Thermostat
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.LanguageMode
import com.example.data.model.SessionGuardAlertType
import com.example.i18n.LocalStrings
import com.example.system.SessionGuardEvaluator
import com.example.system.TimeAndSizeFormatters
import com.example.ui.theme.DrxCustomSlider
import com.example.ui.theme.DrxCustomSwitch
import com.example.ui.theme.DrxGlassCard
import com.example.ui.theme.DrxNotificationBanner
import com.example.ui.theme.DrxPrimaryButton
import com.example.ui.theme.DrxScreenHeader
import com.example.ui.theme.DrxSecondaryButton
import com.example.ui.theme.DrxStatusPill
import com.example.ui.theme.DrxTypographyTokens
import com.example.ui.theme.LocalDrxColors
import com.example.ui.theme.DrxStaggeredEntrance
import com.example.ui.theme.rememberDrxAnimationsActive
import com.example.ui.viewmodel.DrxMainViewModel
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@Composable
fun SessionGuardScreen(
  viewModel: DrxMainViewModel,
  onBack: () -> Unit,
) {
  BackHandler(onBack = onBack)
  val strings = LocalStrings.current
  val drxColors = LocalDrxColors.current
  val prefs by viewModel.userPrefs.collectAsStateWithLifecycle()
  val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
  val activeSession by viewModel.activeSession.collectAsStateWithLifecycle()
  val activeAlert by viewModel.sessionGuardAlert.collectAsStateWithLifecycle()
  val isIndo = prefs.language == LanguageMode.INDONESIAN
  val animationsActive = rememberDrxAnimationsActive(prefs.animationsEnabled)

  var tickNowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
  LaunchedEffect(activeSession?.sessionId) {
    tickNowMs = System.currentTimeMillis()
    if (activeSession != null) {
      while (true) {
        delay(1000L)
        tickNowMs = System.currentTimeMillis()
      }
    }
  }

  val status =
    remember(prefs, telemetry, activeSession, activeAlert, tickNowMs, isIndo) {
      viewModel.computeSessionGuardStatus(nowMs = tickNowMs)
    }

  val statusColor =
    when {
      !prefs.sessionGuardEnabled -> drxColors.mutedText
      activeAlert?.isCritical == true -> drxColors.alertCrimson
      activeAlert != null -> drxColors.warningAmber
      activeSession != null -> drxColors.optimalGreen
      else -> drxColors.neonCyan
    }

  LazyColumn(
    modifier =
      Modifier
        .fillMaxSize()
        .background(Color.Transparent)
        .testTag("session_guard_list"),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      DrxScreenHeader(
        title = strings.sessionGuardTitle,
        subtitle = strings.sessionGuardSub,
        onBack = onBack,
      )
    }

    // Active Alert Card if triggered
    activeAlert?.let { alert ->
      item {
        val alertColor = if (alert.isCritical) drxColors.alertCrimson else drxColors.warningAmber
        DrxGlassCard(
          accentColor = alertColor,
          highlighted = true,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("session_guard_active_alert"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = alert.title,
              style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              color = alertColor,
              modifier = Modifier.weight(1f),
            )
            DrxStatusPill(text = alert.metricText, color = alertColor)
          }
          Spacer(Modifier.height(6.dp))
          Text(
            text = alert.message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Spacer(Modifier.height(10.dp))
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (alert.type == SessionGuardAlertType.BREAK_REMINDER) {
              DrxSecondaryButton(
                label = if (isIndo) "Tunda 15m" else "Snooze 15m",
                onClick = { viewModel.snoozeSessionGuardBreak(15) },
                modifier = Modifier.weight(1f).testTag("session_guard_snooze_button"),
              )
            }
            DrxPrimaryButton(
              label = if (isIndo) "Tutup Pengingat" else "Dismiss",
              accentColor = alertColor,
              onClick = { viewModel.dismissSessionGuardAlert() },
              modifier = Modifier.weight(1f).testTag("session_guard_dismiss_button"),
            )
          }
        }
      }
    }

    // Overview & Master Switch Card
    item {
      DrxStaggeredEntrance(index = 0, animationsEnabled = animationsActive) {
        DrxGlassCard(
          accentColor = statusColor,
          highlighted = activeSession != null,
          cornerRadius = 22.dp,
          modifier = Modifier.testTag("session_guard_status_card"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Shield, contentDescription = null, tint = statusColor, modifier = Modifier.size(26.dp))
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = if (isIndo) "Perlindungan Sesi Aktif" else "Session Guard Protection",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text =
                    activeSession?.let { "${it.gameName} • ${TimeAndSizeFormatters.formatDurationCompact(status.sessionDurationMs, isIndo)}" }
                      ?: if (isIndo) "Menunggu game diluncurkan dari DRX" else "Standby until a game session starts",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            DrxCustomSwitch(
              checked = prefs.sessionGuardEnabled,
              onCheckedChange = { viewModel.updateSessionGuardConfig(enabled = it) },
              modifier = Modifier.testTag("session_guard_master_switch"),
            )
          }

          Spacer(Modifier.height(12.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(
                text = if (isIndo) "Durasi Sesi" else "Session Duration",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text =
                  if (status.sessionActive) TimeAndSizeFormatters.formatDurationCompact(status.sessionDurationMs, isIndo)
                  else "00:00",
                style = DrxTypographyTokens.statNumberCompact,
                color = drxColors.neonCyan,
              )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Text(
                text = if (isIndo) "Baterai" else "Battery",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${status.currentBatteryPct}%",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
              )
            }
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = if (isIndo) "Suhu" else "Temp",
                style = DrxTypographyTokens.caption,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = String.format(Locale.US, "%.1f°C", status.currentTempC),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = statusColor,
              )
            }
          }
          Spacer(Modifier.height(10.dp))
          DrxStatusPill(text = status.statusLabel, color = statusColor)
        }
      }
    }

    // Break Reminder Config Card
    item {
      DrxStaggeredEntrance(index = 1, animationsEnabled = animationsActive) {
        DrxGlassCard(accentColor = drxColors.electricBlue, cornerRadius = 22.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.AccessTime, contentDescription = null, tint = drxColors.neonCyan, modifier = Modifier.size(22.dp))
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = if (isIndo) "Pengingat Istirahat (Break)" else "Break Reminder",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text =
                    if (isIndo) "Setiap ${prefs.sessionGuardBreakMinutes} menit bermain"
                    else "Every ${prefs.sessionGuardBreakMinutes} minutes of play",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            DrxCustomSwitch(
              checked = prefs.sessionGuardBreakEnabled,
              enabled = prefs.sessionGuardEnabled,
              onCheckedChange = { viewModel.updateSessionGuardConfig(breakEnabled = it) },
              modifier = Modifier.testTag("session_guard_break_switch"),
            )
          }
          Spacer(Modifier.height(8.dp))
          DrxCustomSlider(
            value = prefs.sessionGuardBreakMinutes.toFloat(),
            onValueChange = { raw ->
              val snapped = ((raw / 15f).roundToInt() * 15).coerceIn(15, 180)
              if (snapped != prefs.sessionGuardBreakMinutes) {
                viewModel.updateSessionGuardConfig(breakMinutes = snapped)
              }
            },
            valueRange = 15f..180f,
            enabled = prefs.sessionGuardEnabled && prefs.sessionGuardBreakEnabled,
          )
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(30, 60, 90, 120).forEach { mins ->
              DrxFilterPill(
                label = "${mins}m",
                selected = prefs.sessionGuardBreakMinutes == mins,
                onClick = { viewModel.updateSessionGuardConfig(breakMinutes = mins) },
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    }

    // Battery Reminder Config Card
    item {
      DrxStaggeredEntrance(index = 2, animationsEnabled = animationsActive) {
        DrxGlassCard(accentColor = drxColors.warningAmber, cornerRadius = 22.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.BatteryAlert, contentDescription = null, tint = drxColors.warningAmber, modifier = Modifier.size(22.dp))
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = if (isIndo) "Pengingat Baterai Rendah" else "Low Battery Reminder",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text =
                    if (isIndo) "Peringatkan di bawah ${prefs.sessionGuardBatteryLowPct}% (saat tidak mengisi)"
                    else "Alert below ${prefs.sessionGuardBatteryLowPct}% while discharging",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            DrxCustomSwitch(
              checked = prefs.sessionGuardBatteryEnabled,
              enabled = prefs.sessionGuardEnabled,
              onCheckedChange = { viewModel.updateSessionGuardConfig(batteryEnabled = it) },
              modifier = Modifier.testTag("session_guard_battery_switch"),
            )
          }
          Spacer(Modifier.height(8.dp))
          DrxCustomSlider(
            value = prefs.sessionGuardBatteryLowPct.toFloat(),
            onValueChange = { raw ->
              val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(10, 45)
              if (snapped != prefs.sessionGuardBatteryLowPct) {
                viewModel.updateSessionGuardConfig(batteryLowPct = snapped)
              }
            },
            valueRange = 10f..45f,
            enabled = prefs.sessionGuardEnabled && prefs.sessionGuardBatteryEnabled,
          )
        }
      }
    }

    // Thermal Reminder Config Card
    item {
      DrxStaggeredEntrance(index = 3, animationsEnabled = animationsActive) {
        DrxGlassCard(accentColor = drxColors.alertCrimson, cornerRadius = 22.dp) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
              Icon(Icons.Default.Thermostat, contentDescription = null, tint = drxColors.alertCrimson, modifier = Modifier.size(22.dp))
              Spacer(Modifier.width(10.dp))
              Column {
                Text(
                  text = if (isIndo) "Pengingat Suhu Tinggi" else "Thermal Reminder",
                  style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                )
                Text(
                  text =
                    if (isIndo) "Ambang batas ${String.format(Locale.US, "%.1f°C", prefs.sessionGuardThermalC)}"
                    else "Trigger at ${String.format(Locale.US, "%.1f°C", prefs.sessionGuardThermalC)}",
                  style = DrxTypographyTokens.caption,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
            DrxCustomSwitch(
              checked = prefs.sessionGuardThermalEnabled,
              enabled = prefs.sessionGuardEnabled,
              onCheckedChange = { viewModel.updateSessionGuardConfig(thermalEnabled = it) },
              modifier = Modifier.testTag("session_guard_thermal_switch"),
            )
          }
          Spacer(Modifier.height(8.dp))
          DrxCustomSlider(
            value = prefs.sessionGuardThermalC,
            onValueChange = { raw ->
              val snapped = ((raw * 2f).roundToInt() / 2f).coerceIn(36.0f, 47.0f)
              if (kotlin.math.abs(snapped - prefs.sessionGuardThermalC) >= 0.05f) {
                viewModel.updateSessionGuardConfig(thermalC = snapped)
              }
            },
            valueRange = 36f..47f,
            enabled = prefs.sessionGuardEnabled && prefs.sessionGuardThermalEnabled,
          )
        }
      }
    }

    item {
      DrxNotificationBanner(
        title = if (isIndo) "Pemantauan Ringan & Non-Intrusif" else "Lightweight & Non-Intrusive",
        body =
          if (isIndo) {
            "DRX Session Guard memantau durasi sesi aktif, level baterai, dan sensor suhu resmi Android secara lokal tanpa menutup game atau mengganggu alarm."
          } else {
            "DRX Session Guard monitors active session duration, battery level, and Android temperature telemetry locally without killing games or silencing alarms."
          },
        accentColor = drxColors.neonCyan,
      )
    }
  }
}
