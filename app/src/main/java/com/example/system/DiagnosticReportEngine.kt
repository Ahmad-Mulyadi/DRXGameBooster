package com.example.system

import android.os.Build
import com.example.BuildConfig
import com.example.data.db.CrashReportEntity
import com.example.data.db.HealthCheckEntity
import com.example.data.db.LagReportEntity
import com.example.data.db.StabilityWarningEntity
import com.example.data.model.NetworkDiagnosticResult
import com.example.data.model.SmartStorageSnapshot
import com.example.data.model.SystemTelemetry
import com.example.data.model.ThermalTier
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class DiagnosticPillarSeverity {
  OPTIMAL,
  CAUTION,
  CRITICAL,
}

data class DiagnosticPillarCard(
  val id: String,
  val title: String,
  val statusLabel: String,
  val severity: DiagnosticPillarSeverity,
  val primaryMetric: String,
  val details: List<String>,
)

data class DrxDiagnosticReport(
  val generatedAtMs: Long,
  val deviceModel: String,
  val androidVersionLabel: String,
  val appVersionLabel: String,
  val overallSummaryLabel: String,
  val overallSeverity: DiagnosticPillarSeverity,
  val pillars: List<DiagnosticPillarCard>,
  val formattedShareText: String,
)

object DiagnosticReportEngine {

  fun generate(
    telemetry: SystemTelemetry,
    storageSnapshot: SmartStorageSnapshot?,
    networkDiag: NetworkDiagnosticResult?,
    crashReports: List<CrashReportEntity>,
    lagReports: List<LagReportEntity>,
    stabilityWarnings: List<StabilityWarningEntity>,
    healthChecks: List<HealthCheckEntity>,
    nowMs: Long = System.currentTimeMillis(),
    isIndo: Boolean = false,
  ): DrxDiagnosticReport {
    val thermalSnap = ThermalGuardEngine.evaluate(telemetry, telemetry.batteryInfo.temperatureC, isIndo)
    val thermalSev =
      when (thermalSnap.tier) {
        ThermalTier.NORMAL -> DiagnosticPillarSeverity.OPTIMAL
        ThermalTier.WARM -> DiagnosticPillarSeverity.CAUTION
        ThermalTier.ELEVATED, ThermalTier.CRITICAL -> DiagnosticPillarSeverity.CRITICAL
      }
    val thermalPillar =
      DiagnosticPillarCard(
        id = "thermal",
        title = if (isIndo) "Thermal" else "Thermal",
        statusLabel = thermalSnap.tier.name,
        severity = thermalSev,
        primaryMetric = "${String.format(Locale.US, "%.1f", thermalSnap.batteryTempC)}°C",
        details =
          listOf(
            (if (isIndo) "Status Thermal OS: " else "OS Thermal Status: ") + thermalSnap.thermalStatusLabel,
            (if (isIndo) "Status Pengisian: " else "Charging State: ") +
              if (thermalSnap.isCharging) (if (isIndo) "Sedang Mengisi" else "Charging")
              else (if (isIndo) "Baterai / Tidak Mengisi" else "Discharging"),
            thermalSnap.adviceList.firstOrNull().orEmpty(),
          ).filter { it.isNotBlank() },
      )

    val ramTotalMb = (telemetry.memoryInfo.totalBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val ramFreeMb = (telemetry.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val ramUsedPct = telemetry.memoryInfo.usedPercent.safeRoundToInt()
    val memSev =
      when {
        telemetry.memoryInfo.lowMemory || ramUsedPct >= 88 -> DiagnosticPillarSeverity.CRITICAL
        ramUsedPct >= 75 -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val memPillar =
      DiagnosticPillarCard(
        id = "memory",
        title = if (isIndo) "Memory (RAM)" else "Memory (RAM)",
        statusLabel =
          when (memSev) {
            DiagnosticPillarSeverity.OPTIMAL -> if (isIndo) "Lega" else "Healthy"
            DiagnosticPillarSeverity.CAUTION -> if (isIndo) "Padat" else "Moderate Load"
            DiagnosticPillarSeverity.CRITICAL -> if (isIndo) "Tekanan Tinggi" else "High Pressure"
          },
        severity = memSev,
        primaryMetric = "${ramFreeMb} MB free / ${ramTotalMb} MB",
        details =
          listOf(
            (if (isIndo) "Penggunaan RAM: " else "RAM Usage: ") + "$ramUsedPct%",
            (if (isIndo) "Flag LowMemory OS: " else "OS LowMemory Flag: ") +
              if (telemetry.memoryInfo.lowMemory) (if (isIndo) "Aktif" else "Triggered")
              else (if (isIndo) "Tidak Aktif" else "Clear"),
          ),
      )

    val totalStorageBytes = storageSnapshot?.deviceTotalBytes ?: telemetry.storageInfo.totalBytes
    val freeStorageBytes = storageSnapshot?.deviceFreeBytes ?: telemetry.storageInfo.freeBytes
    val freePct =
      if (totalStorageBytes > 0L) ((freeStorageBytes.toFloat() / totalStorageBytes.toFloat()) * 100f).safeRoundToInt()
      else 0
    val storageSev =
      when {
        freeStorageBytes in 1L until (800L * 1024L * 1024L) || freePct < 8 -> DiagnosticPillarSeverity.CRITICAL
        freeStorageBytes in 1L until (2L * 1024L * 1024L * 1024L) || freePct < 15 -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val storagePillar =
      DiagnosticPillarCard(
        id = "storage",
        title = if (isIndo) "Storage" else "Storage",
        statusLabel =
          when (storageSev) {
            DiagnosticPillarSeverity.OPTIMAL -> if (isIndo) "Aman" else "Healthy"
            DiagnosticPillarSeverity.CAUTION -> if (isIndo) "Menipis" else "Getting Low"
            DiagnosticPillarSeverity.CRITICAL -> if (isIndo) "Kritis" else "Critically Low"
          },
        severity = storageSev,
        primaryMetric = "${TimeAndSizeFormatters.formatBytesAuto(freeStorageBytes)} free",
        details =
          listOfNotNull(
            (if (isIndo) "Total Internal: " else "Total Internal: ") +
              TimeAndSizeFormatters.formatBytesAuto(totalStorageBytes) + " ($freePct% free)",
            storageSnapshot?.let {
              (if (isIndo) "Cache Internal DRX: " else "DRX Internal Cache: ") +
                TimeAndSizeFormatters.formatBytesAuto(it.drxCacheBytes)
            },
            storageSnapshot?.let {
              (if (isIndo) "Media DRX: " else "DRX Media: ") +
                "${it.screenshotsCount} screenshots • ${it.recordingsCount} videos"
            },
          ),
      )

    val netSnap = telemetry.networkSnapshot
    val netSev =
      when {
        !netSnap.isConnected -> DiagnosticPillarSeverity.CRITICAL
        networkDiag != null && (networkDiag.packetLossPercent > 5f || networkDiag.pingMs > 120f) ->
          DiagnosticPillarSeverity.CAUTION
        netSnap.qualityLevel in 1..1 -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val pingText =
      if (networkDiag != null && networkDiag.pingMs > 0f) {
        "${String.format(Locale.US, "%.0f", networkDiag.pingMs)} ms"
      } else {
        if (netSnap.isConnected) netSnap.transportType else (if (isIndo) "Offline" else "Disconnected")
      }
    val signalQualityText =
      when (netSnap.qualityLevel) {
        4 -> if (isIndo) "Sangat Baik" else "Excellent"
        3 -> if (isIndo) "Baik" else "Good"
        2 -> if (isIndo) "Cukup" else "Fair"
        1 -> if (isIndo) "Lemah" else "Poor"
        else -> if (isIndo) "Offline" else "Offline"
      } + (netSnap.rssiDbm?.let { " ($it dBm)" } ?: "")
    val netPillar =
      DiagnosticPillarCard(
        id = "network",
        title = if (isIndo) "Network" else "Network",
        statusLabel =
          if (!netSnap.isConnected) (if (isIndo) "Terputus" else "Offline")
          else if (netSev == DiagnosticPillarSeverity.CAUTION) (if (isIndo) "Kurang Stabil" else "Fair")
          else (if (isIndo) "Terhubung" else "Connected"),
        severity = netSev,
        primaryMetric = pingText,
        details =
          buildList {
            add((if (isIndo) "Tipe Jaringan: " else "Transport: ") + netSnap.transportType)
            add((if (isIndo) "Kualitas Sinyal: " else "Signal Quality: ") + signalQualityText)
            if (networkDiag != null) {
              add("Ping Avg: ${String.format(Locale.US, "%.1f", networkDiag.pingMs)} ms • Jitter: ${String.format(Locale.US, "%.1f", networkDiag.jitterMs)} ms")
              add("Packet Loss: ${String.format(Locale.US, "%.1f", networkDiag.packetLossPercent)}% • Stability: ${networkDiag.stabilityScore}/100")
            } else {
              add(if (isIndo) "Latensi TCP: Jalankan snapshot dengan jaringan aktif untuk probe ping." else "TCP Latency: Measured automatically during active network diagnostics.")
            }
          },
      )

    val batteryPct = telemetry.batteryInfo.levelPercent
    val batterySev =
      when {
        batteryPct in 0..15 && !telemetry.batteryInfo.isCharging -> DiagnosticPillarSeverity.CRITICAL
        batteryPct in 0..25 && !telemetry.batteryInfo.isCharging -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val batteryHealthText =
      when (telemetry.batteryInfo.healthCode) {
        android.os.BatteryManager.BATTERY_HEALTH_GOOD -> if (isIndo) "Baik" else "Good"
        android.os.BatteryManager.BATTERY_HEALTH_OVERHEAT -> if (isIndo) "Overheat" else "Overheat"
        android.os.BatteryManager.BATTERY_HEALTH_DEAD -> if (isIndo) "Rusak" else "Dead"
        android.os.BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> if (isIndo) "Tegangan Tinggi" else "Over Voltage"
        else -> if (isIndo) "Normal" else "Normal"
      }
    val batteryPillar =
      DiagnosticPillarCard(
        id = "battery",
        title = if (isIndo) "Battery" else "Battery",
        statusLabel =
          when (batterySev) {
            DiagnosticPillarSeverity.OPTIMAL -> if (isIndo) "Optimal" else "Optimal"
            DiagnosticPillarSeverity.CAUTION -> if (isIndo) "Rendah" else "Low"
            DiagnosticPillarSeverity.CRITICAL -> if (isIndo) "Kritis" else "Critical"
          },
        severity = batterySev,
        primaryMetric = "$batteryPct%",
        details =
          listOf(
            (if (isIndo) "Kesehatan Baterai: " else "Health: ") + batteryHealthText,
            (if (isIndo) "Suhu & Tegangan: " else "Temp & Voltage: ") +
              "${String.format(Locale.US, "%.1f", telemetry.batteryInfo.temperatureC)}°C • ${telemetry.batteryInfo.voltageMv} mV",
            (if (isIndo) "Sumber Daya: " else "Power Source: ") + telemetry.batteryInfo.chargeSource,
          ),
      )

    val recentCrashCount = crashReports.size
    val recentWarnCount = stabilityWarnings.size
    val latestHealth = healthChecks.firstOrNull()?.overallScoreOrNull
    val stabilitySev =
      when {
        recentCrashCount >= 3 || stabilityWarnings.any { it.severity == "CRITICAL" } -> DiagnosticPillarSeverity.CRITICAL
        recentCrashCount > 0 || recentWarnCount > 0 || lagReports.isNotEmpty() -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val stabilityPillar =
      DiagnosticPillarCard(
        id = "stability",
        title = if (isIndo) "App Stability" else "App Stability",
        statusLabel =
          when (stabilitySev) {
            DiagnosticPillarSeverity.OPTIMAL -> if (isIndo) "Stabil" else "Stable"
            DiagnosticPillarSeverity.CAUTION -> if (isIndo) "Perlu Perhatian" else "Attention"
            DiagnosticPillarSeverity.CRITICAL -> if (isIndo) "Peringatan" else "Alert"
          },
        severity = stabilitySev,
        primaryMetric =
          latestHealth?.let { "$it / 100" }
            ?: (if (recentCrashCount == 0 && recentWarnCount == 0) (if (isIndo) "Bersih" else "Clean") else "$recentWarnCount warns"),
        details =
          listOf(
            (if (isIndo) "Catatan Crash Analyzer: " else "Crash Analyzer Entries: ") + "$recentCrashCount",
            (if (isIndo) "Peringatan Stability Watch: " else "Stability Warnings: ") + "$recentWarnCount",
            (if (isIndo) "Riwayat Lag Scan: " else "Lag Scans Logged: ") + "${lagReports.size}",
            (if (isIndo) "Display Refresh Rate: " else "Display Refresh Rate: ") +
              "${String.format(Locale.US, "%.0f", telemetry.displayInfo.refreshRateHz)} Hz • UI FPS ${telemetry.uiFps.safeRoundToInt(60)}",
          ),
      )

    val pillars = listOf(thermalPillar, memPillar, storagePillar, netPillar, batteryPillar, stabilityPillar)
    val worstSev =
      when {
        pillars.any { it.severity == DiagnosticPillarSeverity.CRITICAL } -> DiagnosticPillarSeverity.CRITICAL
        pillars.any { it.severity == DiagnosticPillarSeverity.CAUTION } -> DiagnosticPillarSeverity.CAUTION
        else -> DiagnosticPillarSeverity.OPTIMAL
      }
    val summaryLabel =
      when (worstSev) {
        DiagnosticPillarSeverity.OPTIMAL -> if (isIndo) "Semua Sistem Siap Bermain" else "All Systems Ready for Gaming"
        DiagnosticPillarSeverity.CAUTION -> if (isIndo) "Siap dengan Catatan Ringan" else "Ready with Minor Notes"
        DiagnosticPillarSeverity.CRITICAL -> if (isIndo) "Perhatian Diperlukan Sebelum Bermain" else "Attention Recommended Before Gaming"
      }

    val deviceModel = "${Build.MANUFACTURER.orEmpty()} ${Build.MODEL.orEmpty()}".trim().ifBlank { "Android Device" }
    val androidVer = "Android ${Build.VERSION.RELEASE ?: "Unknown"} (API ${Build.VERSION.SDK_INT})"
    val appVer = "DRX GAME TURBO PRO v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"

    val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("====================================")
    sb.appendLine("DRX DIAGNOSTIC REPORT")
    sb.appendLine("Generated: ${sdf.format(Date(nowMs))}")
    sb.appendLine("App: $appVer")
    sb.appendLine("Device: $deviceModel • $androidVer")
    sb.appendLine("Overall: $summaryLabel")
    sb.appendLine("====================================")
    pillars.forEach { p ->
      sb.appendLine()
      sb.appendLine("[${p.title}] — ${p.statusLabel} (${p.primaryMetric})")
      p.details.forEach { detail ->
        sb.appendLine("  • $detail")
      }
    }
    sb.appendLine()
    sb.appendLine("Note: All metrics reflect real Android OS sensors & local diagnostics.")

    return DrxDiagnosticReport(
      generatedAtMs = nowMs,
      deviceModel = deviceModel,
      androidVersionLabel = androidVer,
      appVersionLabel = appVer,
      overallSummaryLabel = summaryLabel,
      overallSeverity = worstSev,
      pillars = pillars,
      formattedShareText = sb.toString().trim(),
    )
  }
}
