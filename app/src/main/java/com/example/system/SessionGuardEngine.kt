package com.example.system

import com.example.data.model.SessionGuardAlert
import com.example.data.model.SessionGuardAlertType
import com.example.data.model.SessionGuardStatus
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxUserPrefs
import com.example.ui.viewmodel.ActiveGameSession
import java.util.Locale

object SessionGuardEvaluator {

  fun evaluate(
    activeSession: ActiveGameSession?,
    telemetry: SystemTelemetry,
    prefs: DrxUserPrefs,
    nowMs: Long,
    dismissedTypes: Set<SessionGuardAlertType> = emptySet(),
    breakSnoozedUntilMs: Long = 0L,
    isIndo: Boolean,
  ): SessionGuardStatus {
    val safeTemp = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    val batteryPct = telemetry.batteryInfo.levelPercent.coerceIn(0, 100)
    val sessionDurationMs =
      if (activeSession != null) (nowMs - activeSession.startedAtMs).coerceAtLeast(0L) else 0L

    val alert =
      if (!prefs.sessionGuardEnabled || activeSession == null) {
        null
      } else {
        evaluateActiveAlert(
          activeSession = activeSession,
          telemetry = telemetry,
          prefs = prefs,
          nowMs = nowMs,
          sessionDurationMs = sessionDurationMs,
          safeTemp = safeTemp,
          batteryPct = batteryPct,
          dismissedTypes = dismissedTypes,
          breakSnoozedUntilMs = breakSnoozedUntilMs,
          isIndo = isIndo,
        )
      }

    val statusLabel =
      when {
        !prefs.sessionGuardEnabled ->
          if (isIndo) "Nonaktif" else "Disabled"
        alert != null && alert.isCritical ->
          if (isIndo) "Perlu Perhatian" else "Attention Needed"
        alert != null ->
          if (isIndo) "Pengingat Aktif" else "Reminder Active"
        activeSession != null ->
          if (isIndo) "Melindungi Sesi" else "Guarding Session"
        else ->
          if (isIndo) "Siaga" else "Standby"
      }

    return SessionGuardStatus(
      enabled = prefs.sessionGuardEnabled,
      sessionActive = activeSession != null,
      sessionDurationMs = sessionDurationMs,
      breakReminderMinutes = prefs.sessionGuardBreakMinutes,
      batteryLowThresholdPct = prefs.sessionGuardBatteryLowPct,
      thermalThresholdC = prefs.sessionGuardThermalC,
      currentBatteryPct = batteryPct,
      currentTempC = safeTemp,
      breakSnoozedUntilMs = breakSnoozedUntilMs.takeIf { it > nowMs },
      activeAlert = alert,
      statusLabel = statusLabel,
    )
  }

  private fun evaluateActiveAlert(
    activeSession: ActiveGameSession,
    telemetry: SystemTelemetry,
    prefs: DrxUserPrefs,
    nowMs: Long,
    sessionDurationMs: Long,
    safeTemp: Float,
    batteryPct: Int,
    dismissedTypes: Set<SessionGuardAlertType>,
    breakSnoozedUntilMs: Long,
    isIndo: Boolean,
  ): SessionGuardAlert? {
    // Priority 1: Thermal High
    if (
      prefs.sessionGuardThermalEnabled &&
      SessionGuardAlertType.THERMAL_HIGH !in dismissedTypes &&
      (safeTemp >= prefs.sessionGuardThermalC || telemetry.thermalStatusCode >= 3)
    ) {
      val tempFormatted = String.format(Locale.US, "%.1f°C", safeTemp)
      return SessionGuardAlert(
        type = SessionGuardAlertType.THERMAL_HIGH,
        title =
          if (isIndo) "Peringatan Suhu Sesi"
          else "Session Thermal Alert",
        message =
          if (isIndo) {
            "Suhu baterai mencapai $tempFormatted saat bermain ${activeSession.gameName}. Disarankan istirahat sejenak atau turunkan kecerahan layar."
          } else {
            "Battery temperature reached $tempFormatted while playing ${activeSession.gameName}. Consider pausing briefly or lowering brightness."
          },
        metricText = tempFormatted,
        triggeredAtMs = nowMs,
        isCritical = safeTemp >= prefs.sessionGuardThermalC + 2.0f || telemetry.thermalStatusCode >= 3,
      )
    }

    // Priority 2: Battery Low (only when discharging)
    if (
      prefs.sessionGuardBatteryEnabled &&
      SessionGuardAlertType.BATTERY_LOW !in dismissedTypes &&
      !telemetry.batteryInfo.isCharging &&
      batteryPct in 1..prefs.sessionGuardBatteryLowPct
    ) {
      return SessionGuardAlert(
        type = SessionGuardAlertType.BATTERY_LOW,
        title =
          if (isIndo) "Baterai Mulai Menipis"
          else "Low Battery Reminder",
        message =
          if (isIndo) {
            "Baterai tersisa $batteryPct% (ambang ${prefs.sessionGuardBatteryLowPct}%). Simpan progres game atau sambungkan pengisi daya."
          } else {
            "Battery is at $batteryPct% (threshold ${prefs.sessionGuardBatteryLowPct}%). Save your match progress or plug in a charger."
          },
        metricText = "$batteryPct%",
        triggeredAtMs = nowMs,
        isCritical = batteryPct <= 12,
      )
    }

    // Priority 3: Break Reminder
    val breakThresholdMs = prefs.sessionGuardBreakMinutes.coerceAtLeast(15) * 60_000L
    if (
      prefs.sessionGuardBreakEnabled &&
      SessionGuardAlertType.BREAK_REMINDER !in dismissedTypes &&
      sessionDurationMs >= breakThresholdMs &&
      nowMs >= breakSnoozedUntilMs
    ) {
      val playedMins = (sessionDurationMs / 60_000L).coerceAtLeast(1L)
      return SessionGuardAlert(
        type = SessionGuardAlertType.BREAK_REMINDER,
        title =
          if (isIndo) "Waktunya Istirahat Sejenak"
          else "Time for a Short Break",
        message =
          if (isIndo) {
            "Kamu sudah bermain ${activeSession.gameName} selama $playedMins menit. Istirahatkan mata dan perangkat sejenak."
          } else {
            "You have been playing ${activeSession.gameName} for $playedMins minutes. Rest your eyes and let the device cool briefly."
          },
        metricText = "${playedMins}m",
        triggeredAtMs = nowMs,
        isCritical = false,
      )
    }

    return null
  }
}
