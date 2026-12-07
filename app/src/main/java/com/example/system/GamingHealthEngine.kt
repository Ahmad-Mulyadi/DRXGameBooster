package com.example.system

import android.os.BatteryManager
import com.example.data.db.CrashReportEntity
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.NetworkTestEntity
import com.example.data.db.StabilityWarningEntity
import com.example.data.model.GameHealthCategory
import com.example.data.model.GameHealthReportV2
import com.example.data.model.GamingHealthReport
import com.example.data.model.HealthCategoryScore
import com.example.data.model.NetworkDiagnosticResult
import com.example.data.model.SessionComparisonMetric
import com.example.data.model.SystemTelemetry
import java.util.Locale

class GamingHealthEngine {

  fun evaluateHealth(
    telemetry: SystemTelemetry,
    networkDiag: NetworkDiagnosticResult?,
    isFullDiagnostic: Boolean,
    isIndo: Boolean,
  ): GamingHealthReport {
    val categories = mutableListOf<HealthCategoryScore>()
    val recs = mutableListOf<String>()

    // 1. Memory Health
    val memPct = telemetry.memoryInfo.usedPercent.sanitizeFinite(0f)
    val availMb = (telemetry.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val memScore =
      if (telemetry.memoryInfo.totalBytes <= 0L) null
      else (100f - memPct * 0.9f - if (telemetry.memoryInfo.lowMemory) 25f else 0f).safeRoundToInt(70).coerceIn(10, 100)
    categories +=
      HealthCategoryScore(
        categoryId = "memory",
        title = if (isIndo) "Kesehatan Memori (RAM)" else "Memory Health",
        scoreOrNull = memScore,
        statusLabel = scoreStatusLabel(memScore, isIndo),
        detailText = "$availMb MB free (${memPct.safeRoundToInt()}% used)",
      )
    if (memScore != null && memScore < 65) {
      recs +=
        if (isIndo) "Tutup aplikasi latar belakang dan jalankan Boost Now sebelum bermain."
        else "Close background apps and run Boost Now before gaming."
    }

    // 2. Thermal Health
    val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    val thermalPenalty =
      when {
        telemetry.thermalStatusCode >= 3 -> 45
        telemetry.thermalStatusCode == 2 -> 25
        telemetry.thermalStatusCode == 1 -> 10
        else -> 0
      }
    val thermalScore =
      if (tempC <= 0f) null
      else (100 - ((tempC - 30f).coerceAtLeast(0f) * 4.2f).safeRoundToInt() - thermalPenalty).coerceIn(10, 100)
    categories +=
      HealthCategoryScore(
        categoryId = "thermal",
        title = if (isIndo) "Kondisi Thermal" else "Thermal Health",
        scoreOrNull = thermalScore,
        statusLabel = scoreStatusLabel(thermalScore, isIndo),
        detailText = String.format(Locale.US, "Battery %.1f°C • OS Thermal %d", tempC, telemetry.thermalStatusCode),
      )
    if (thermalScore != null && thermalScore < 65) {
      recs +=
        if (isIndo) "Biarkan perangkat dingin sejenak dan hindari bermain sambil fast-charging."
        else "Allow the device to cool and avoid gaming while fast charging."
    }

    // 3. Battery Condition
    val batPct = telemetry.batteryInfo.levelPercent
    val batHealthPenalty =
      if (telemetry.batteryInfo.healthCode == BatteryManager.BATTERY_HEALTH_GOOD) 0 else 25
    val batScore =
      ((batPct * 0.85f) + 15f - batHealthPenalty).safeRoundToInt(75).coerceIn(10, 100)
    categories +=
      HealthCategoryScore(
        categoryId = "battery",
        title = if (isIndo) "Kondisi Baterai" else "Battery Condition",
        scoreOrNull = batScore,
        statusLabel = scoreStatusLabel(batScore, isIndo),
        detailText = "$batPct% • ${telemetry.batteryInfo.chargeSource}",
      )
    if (batPct < 25 && !telemetry.batteryInfo.isCharging) {
      recs +=
        if (isIndo) "Isi daya baterai sebelum sesi kompetitif agar tidak terjadi low-battery throttling."
        else "Charge battery before ranked sessions to prevent low-battery throttling."
    }

    // 4. Storage Health
    val freeGb = telemetry.storageInfo.freeBytes / (1024.0 * 1024.0 * 1024.0)
    val stoScore =
      if (telemetry.storageInfo.totalBytes <= 0L) null
      else when {
        freeGb >= 10.0 -> 96
        freeGb >= 4.0 -> 82
        freeGb >= 1.5 -> 62
        freeGb >= 0.5 -> 38
        else -> 18
      }
    categories +=
      HealthCategoryScore(
        categoryId = "storage",
        title = if (isIndo) "Kesehatan Penyimpanan" else "Storage Health",
        scoreOrNull = stoScore,
        statusLabel = scoreStatusLabel(stoScore, isIndo),
        detailText = "Free ${TimeAndSizeFormatters.formatBytesAuto(telemetry.storageInfo.freeBytes)}",
      )
    if (stoScore != null && stoScore < 60) {
      recs +=
        if (isIndo) "Bersihkan rekaman video lama atau cache berlebih agar penyimpanan minimal 2 GB bebas."
        else "Delete old recordings or caches to maintain at least 2 GB free space."
    }

    // 5. Network Stability
    val netSnap = telemetry.networkSnapshot
    val netScore: Int? =
      when {
        !netSnap.isConnected -> 15
        networkDiag != null -> networkDiag.stabilityScore.coerceIn(10, 100)
        isFullDiagnostic -> null // No ping measurement available
        else ->
          when (netSnap.qualityLevel) {
            4 -> 92
            3 -> 80
            2 -> 60
            else -> 40
          }
      }
    categories +=
      HealthCategoryScore(
        categoryId = "network",
        title = if (isIndo) "Stabilitas Jaringan" else "Network Stability",
        scoreOrNull = netScore,
        statusLabel = scoreStatusLabel(netScore, isIndo),
        detailText =
          when {
            !netSnap.isConnected -> "Offline"
            networkDiag != null ->
              String.format(Locale.US, "%s • Ping %.0fms • Jitter %.1fms", netSnap.transportType, networkDiag.pingMs, networkDiag.jitterMs)
            else -> "${netSnap.transportType} • ${netSnap.networkSubType}"
          },
      )
    if (netScore != null && netScore < 65) {
      recs +=
        if (isIndo) "Gunakan Wi-Fi 5GHz stabil atau jalankan tes ping sebelum masuk game online."
        else "Switch to stable 5GHz Wi-Fi or run a ping check before ranked play."
    }

    // 6. Performance Stability (UI frame rate / pacing)
    val refresh = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f).coerceAtLeast(30f)
    val uiFps = telemetry.uiFps.sanitizeFinite(60f)
    val perfScore: Int? =
      if (uiFps <= 0f) null
      else ((uiFps / refresh).coerceIn(0.3f, 1.0f) * 100f).safeRoundToInt(80).coerceIn(15, 100)
    categories +=
      HealthCategoryScore(
        categoryId = "performance",
        title = if (isIndo) "Stabilitas Frame UI" else "UI Performance Stability",
        scoreOrNull = perfScore,
        statusLabel = scoreStatusLabel(perfScore, isIndo),
        detailText = "${uiFps.safeRoundToInt(60)} UI FPS / ${refresh.safeRoundToInt(60)} Hz",
      )

    val validScores = categories.mapNotNull { it.scoreOrNull }
    val overall = if (validScores.isEmpty()) null else (validScores.sum().toFloat() / validScores.size.toFloat()).safeRoundToInt()

    val (readinessTitle, readinessDetail) =
      when {
        overall == null ->
          (if (isIndo) "DATA BELUM LENGKAP" else "INCOMPLETE DATA") to
            (if (isIndo) "Sebagian sensor perangkat tidak tersedia." else "Some hardware telemetry sensors are unavailable.")
        overall >= 80 ->
          (if (isIndo) "SIAP BERMAIN OPTIMAL" else "GAMING READY") to
            (if (isIndo) "RAM, suhu, baterai, penyimpanan & jaringan dalam kondisi prima." else "Memory, thermal, battery, storage & network are healthy.")
        overall >= 60 ->
          (if (isIndo) "CUKUP SIAP" else "FAIR READINESS") to
            (if (isIndo) "Masih layak bermain, namun optimasi ringan disarankan." else "Ready for play, though light optimization is recommended.")
        else ->
          (if (isIndo) "PERLU OPTIMASI" else "NEEDS ATTENTION") to
            (if (isIndo) "Terdapat kendala RAM/suhu/penyimpanan/jaringan yang perlu diperbaiki dulu." else "Address memory, thermal, storage, or network warnings before playing.")
      }

    if (recs.isEmpty()) {
      recs +=
        if (isIndo) "Semua parameter utama sehat. Aktifkan mode Performance saat mulai bermain."
        else "All primary indicators are healthy. Engage Performance profile when ready."
    }

    return GamingHealthReport(
      timestampMs = System.currentTimeMillis(),
      isFullDiagnostic = isFullDiagnostic,
      overallScoreOrNull = overall,
      readinessTitle = readinessTitle,
      readinessDetail = readinessDetail,
      categories = categories,
      recommendations = recs,
    )
  }

  fun evaluateGameHealthV2(
    game: GameEntity?,
    packageName: String,
    gameName: String,
    sessions: List<GameSessionEntity>,
    networkTests: List<NetworkTestEntity>,
    crashReports: List<CrashReportEntity>,
    stabilityWarnings: List<StabilityWarningEntity>,
    telemetry: SystemTelemetry,
    isIndo: Boolean,
  ): GameHealthReportV2 {
    val gameSessions = sessions.filter { it.gamePackageName == packageName }
    val totalPlayMs = gameSessions.sumOf { it.durationMs }.coerceAtLeast(game?.totalPlayTimeMs ?: 0L)
    val peakTemp = gameSessions.maxOfOrNull { it.peakTempC } ?: telemetry.batteryInfo.temperatureC.sanitizeFinite(0f)
    val avgTemp =
      if (gameSessions.isNotEmpty()) gameSessions.map { it.peakTempC }.average().toFloat()
      else telemetry.batteryInfo.temperatureC.sanitizeFinite(0f)

    val drainPerHour: Float? =
      gameSessions
        .filter { it.durationMs >= 60_000L && it.batteryStartPercent >= it.batteryEndPercent }
        .takeIf { it.isNotEmpty() }
        ?.let { valid ->
          val totalDrain = valid.sumOf { (it.batteryStartPercent - it.batteryEndPercent).coerceAtLeast(0) }.toFloat()
          val totalHours = valid.sumOf { it.durationMs }.toFloat() / 3_600_000f
          if (totalHours > 0.01f) totalDrain / totalHours else null
        }

    val latestNet = networkTests.maxByOrNull { it.timestamp }
    val matchingCrashes = crashReports.filter { it.gamePackageName == packageName }
    val matchingThermalWarnings =
      stabilityWarnings.filter {
        it.categoryId.contains("thermal", ignoreCase = true) ||
          it.severity.equals("CRITICAL", ignoreCase = true)
      }

    val evidence = mutableListOf<String>()
    val recs = mutableListOf<String>()

    if (gameSessions.isNotEmpty()) {
      evidence +=
        if (isIndo) "${gameSessions.size} sesi tercatat • total ${TimeAndSizeFormatters.formatDurationCompact(totalPlayMs, isIndo)}"
        else "${gameSessions.size} recorded sessions • total ${TimeAndSizeFormatters.formatDurationCompact(totalPlayMs, isIndo)}"
      evidence +=
        String.format(Locale.US, if (isIndo) "Suhu puncak sesi: %.1f°C (rata-rata %.1f°C)" else "Session peak temp: %.1f°C (avg %.1f°C)", peakTemp, avgTemp)
      drainPerHour?.let { dph ->
        evidence +=
          String.format(Locale.US, if (isIndo) "Laju kuras baterai terukur: %.1f%%/jam" else "Measured battery drain: %.1f%%/hr", dph)
      }
    }
    if (latestNet != null) {
      evidence +=
        String.format(
          Locale.US,
          if (isIndo) "Tes jaringan terakhir: ping %.0fms, loss %.1f%%, skor %d" else "Latest network test: %.0fms ping, %.1f%% loss, score %d",
          latestNet.pingMs,
          latestNet.packetLossPercent,
          latestNet.stabilityScore,
        )
    }
    if (matchingCrashes.isNotEmpty()) {
      evidence +=
        if (isIndo) "Tercatat ${matchingCrashes.size} laporan keluar abnormal di Crash Analyzer."
        else "${matchingCrashes.size} abnormal exit report(s) logged in Crash Analyzer."
    }

    val hasThermalEvidence = peakTemp >= 42.0f || matchingThermalWarnings.isNotEmpty() || telemetry.thermalStatusCode >= 3
    val hasNetworkEvidence =
      !telemetry.networkSnapshot.isConnected ||
        (latestNet != null && (latestNet.stabilityScore < 55 || latestNet.pingMs >= 160f || latestNet.packetLossPercent >= 5f))
    val hasAttentionEvidence =
      matchingCrashes.isNotEmpty() ||
        telemetry.memoryInfo.usedPercent >= 85f ||
        (drainPerHour != null && drainPerHour >= 30f) ||
        peakTemp >= 39.5f

    val category =
      when {
        gameSessions.isEmpty() && latestNet == null && matchingCrashes.isEmpty() -> GameHealthCategory.INSUFFICIENT_DATA
        hasThermalEvidence -> GameHealthCategory.HIGH_THERMAL_LOAD
        hasNetworkEvidence -> GameHealthCategory.NETWORK_ISSUE
        hasAttentionEvidence -> GameHealthCategory.NEEDS_ATTENTION
        else -> GameHealthCategory.STABLE
      }

    val scoreOrNull =
      when (category) {
        GameHealthCategory.INSUFFICIENT_DATA -> null
        GameHealthCategory.HIGH_THERMAL_LOAD -> (68 - ((peakTemp - 41f).coerceAtLeast(0f) * 5f).safeRoundToInt()).coerceIn(25, 74)
        GameHealthCategory.NETWORK_ISSUE -> (latestNet?.stabilityScore ?: 48).coerceIn(20, 72)
        GameHealthCategory.NEEDS_ATTENTION -> (78 - matchingCrashes.size * 8).coerceIn(45, 79)
        GameHealthCategory.STABLE -> (96 - ((peakTemp - 34f).coerceAtLeast(0f) * 2f).safeRoundToInt()).coerceIn(80, 99)
      }

    val explanation =
      when (category) {
        GameHealthCategory.INSUFFICIENT_DATA ->
          if (isIndo) "Belum ada data sesi bermain untuk $gameName. Mainkan via DRX agar telemetri suhu, baterai & sesi tercatat."
          else "No recorded play sessions yet for $gameName. Launch via DRX to build real thermal, battery & session evidence."
        GameHealthCategory.HIGH_THERMAL_LOAD ->
          if (isIndo) "Terdeteksi suhu puncak ${String.format(Locale.US, "%.1f°C", peakTemp)}. Beban termal tinggi berisiko memicu OS throttling."
          else "Observed peak temp of ${String.format(Locale.US, "%.1f°C", peakTemp)}. High thermal load can trigger OS frequency throttling."
        GameHealthCategory.NETWORK_ISSUE ->
          if (isIndo) "Kualitas jaringan atau tes ping terakhir menunjukkan latensi/paket hilang yang tinggi."
          else "Current link or latest diagnostic test indicates elevated latency or packet loss."
        GameHealthCategory.NEEDS_ATTENTION ->
          if (isIndo) "Ada indikator yang perlu diperhatikan (tekanan RAM, kuras baterai tinggi, atau riwayat crash terlog)."
          else "Some telemetry indicators need attention (memory pressure, high battery drain, or logged exit reports)."
        GameHealthCategory.STABLE ->
          if (isIndo) "Riwayat sesi $gameName stabil dengan suhu & daya terkendali berdasarkan data terukur."
          else "Recorded sessions for $gameName show stable thermal and power behavior based on measured telemetry."
      }

    if (category == GameHealthCategory.HIGH_THERMAL_LOAD) {
      recs += if (isIndo) "Turunkan grafis/target frame in-game & hindari mengisi daya saat bermain." else "Lower in-game render load or avoid charging while playing."
    }
    if (category == GameHealthCategory.NETWORK_ISSUE) {
      recs += if (isIndo) "Uji ulang koneksi di Network Monitor & gunakan Wi-Fi 5GHz stabil." else "Re-test connectivity in Network Monitor and prefer stable 5GHz Wi-Fi."
    }
    if (category == GameHealthCategory.INSUFFICIENT_DATA) {
      recs += if (isIndo) "Mainkan minimal 1 sesi via DRX Play untuk melihat skor kesehatan nyata." else "Play at least 1 session via DRX to unlock evidence-based health scoring."
    }
    if (recs.isEmpty()) {
      recs += if (isIndo) "Pertahankan profil saat ini dan pantau suhu lewat Floating HUD." else "Keep your current profile and continue monitoring via Floating HUD."
    }

    return GameHealthReportV2(
      packageName = packageName,
      gameName = gameName,
      category = category,
      healthScoreOrNull = scoreOrNull,
      sessionCount = gameSessions.size,
      totalPlaytimeMs = totalPlayMs,
      peakTempC = peakTemp,
      avgTempC = avgTemp,
      batteryDrainPerHourPct = drainPerHour,
      lastNetworkScore = latestNet?.stabilityScore,
      evidenceItems = evidence,
      honestExplanation = explanation,
      recommendations = recs,
    )
  }

  fun compareTwoSessions(
    left: GameSessionEntity,
    right: GameSessionEntity,
    isIndo: Boolean,
  ): List<SessionComparisonMetric> =
    SessionIntelligenceEngine.compareSessions(left = left, right = right, isIndo = isIndo)

  private fun scoreStatusLabel(score: Int?, isIndo: Boolean): String =
    when {
      score == null -> "Not Available"
      score >= 80 -> if (isIndo) "Optimal" else "Optimal"
      score >= 60 -> if (isIndo) "Cukup" else "Fair"
      else -> if (isIndo) "Perlu Perhatian" else "Attention"
    }
}

