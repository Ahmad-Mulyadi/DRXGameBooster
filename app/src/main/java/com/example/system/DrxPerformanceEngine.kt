package com.example.system

import android.app.Activity
import android.app.ActivityManager
import android.app.GameManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.BatteryManager
import android.os.Build
import android.os.PerformanceHintManager
import android.os.PowerManager
import android.os.Process
import android.view.Display
import androidx.annotation.RequiresApi
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.BackgroundAppAdvisoryItem
import com.example.data.model.FpsStabilityMode
import com.example.data.model.GameModeCompatibilityInfo
import com.example.data.model.HonestFpsSnapshot
import com.example.data.model.OptimizationBeforeAfterReport
import com.example.data.model.SmartAlertItem
import com.example.data.model.SmartPerformanceScanReport
import com.example.data.model.SystemTelemetry
import com.example.ui.screens.ToolRoutes
import java.io.File
import java.util.Locale
import kotlin.math.abs

data class AdaptiveRuntimeConfig(
  val effectiveMode: AdaptiveDeviceMode,
  val isLowEndOptimized: Boolean,
  val enableParticles: Boolean,
  val reduceMotion: Boolean,
  val telemetryIntervalMs: Long,
  val totalRamMb: Long,
  val cpuCores: Int,
  val hardwareLowRamDetected: Boolean,
)

object DrxPerformanceEngine {

  private var engineAdpfSession: Any? = null

  fun resolveAdaptiveRuntimeConfig(
    context: Context,
    mode: AdaptiveDeviceMode,
  ): AdaptiveRuntimeConfig {
    val am = runCatching { context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager }.getOrNull()
    val memInfo = ActivityManager.MemoryInfo()
    runCatching { am?.getMemoryInfo(memInfo) }
    val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(0L)
    val cores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
    val hardwareLowRam =
      runCatching { am?.isLowRamDevice == true }.getOrDefault(false) ||
        (totalRamMb in 1L..4200L) ||
        cores <= 4

    val resolvedMode =
      when (mode) {
        AdaptiveDeviceMode.AUTO -> if (hardwareLowRam) AdaptiveDeviceMode.LOW_END else AdaptiveDeviceMode.BALANCED
        else -> mode
      }
    val lowEnd = resolvedMode == AdaptiveDeviceMode.LOW_END
    val intervalMs =
      when (resolvedMode) {
        AdaptiveDeviceMode.LOW_END -> 2_500L
        AdaptiveDeviceMode.BALANCED -> 1_500L
        AdaptiveDeviceMode.HIGH_PERFORMANCE -> 750L
        AdaptiveDeviceMode.AUTO -> 1_500L
      }
    return AdaptiveRuntimeConfig(
      effectiveMode = resolvedMode,
      isLowEndOptimized = lowEnd,
      enableParticles = !lowEnd,
      reduceMotion = lowEnd,
      telemetryIntervalMs = intervalMs,
      totalRamMb = totalRamMb,
      cpuCores = cores,
      hardwareLowRamDetected = hardwareLowRam,
    )
  }

  fun evaluateHonestFps(telemetry: SystemTelemetry, isIndo: Boolean): HonestFpsSnapshot {
    val refreshHz = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f).coerceAtLeast(30f)
    val rawUiFps = telemetry.uiFps.sanitizeFinite(0f)
    val measuredUi = if (rawUiFps > 0f) rawUiFps else null
    val frameTimeMs = measuredUi?.let { (1000f / it).coerceIn(1f, 200f) }
    val stabilityPct =
      measuredUi?.let { fps ->
        ((fps / refreshHz).coerceIn(0.15f, 1.0f) * 100f).safeRoundToInt(85).coerceIn(15, 100)
      }
    return HonestFpsSnapshot(
      drxUiFps = measuredUi,
      displayRefreshRateHz = refreshHz,
      frameTimeMs = frameTimeMs,
      frameStabilityPercent = stabilityPct,
      externalGameFpsText = "Not Available",
      externalGameFpsNote =
        if (isIndo) {
          "Android membatasi pembacaan buffer frame game pihak ketiga tanpa root/API OEM khusus. Refresh Rate layar (${refreshHz.safeRoundToInt()} Hz) BUKAN angka FPS game."
        } else {
          "Android isolates third-party game frame buffers without root or OEM debugging privileges. Display Refresh Rate (${refreshHz.safeRoundToInt()} Hz) is never reported as Game FPS."
        },
      telemetrySourceLabel =
        if (isIndo) "Choreographer UI Callback + Display.Mode API"
        else "Choreographer UI Callback + Display.Mode API",
      isUiMeasurementActive = measuredUi != null,
    )
  }

  fun runSmartPerformanceScan(
    context: Context,
    telemetry: SystemTelemetry,
    overlayActive: Boolean,
    isIndo: Boolean,
  ): SmartPerformanceScanReport {
    val ramFreeMb = (telemetry.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val ramTotalMb = (telemetry.memoryInfo.totalBytes / (1024L * 1024L)).coerceAtLeast(1L)
    val ramUsedPct = telemetry.memoryInfo.usedPercent.sanitizeFinite(0f).coerceIn(0f, 100f)

    val rt = Runtime.getRuntime()
    val drxHeapUsedMb = ((rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)) / (1024f * 1024f)
    val drxHeapMaxMb = (rt.maxMemory().coerceAtLeast(1L)) / (1024f * 1024f)
    val drxCacheBytes = measureOwnCacheBytes(context)

    val pm = runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
    val isPowerSave = runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)

    val tweaks = SystemTweaksManager(context)
    val hasUsage = tweaks.hasUsageStatsPermission()
    val bgAdvisories =
      if (hasUsage) queryRecentBackgroundAdvisories(context) else emptyList()

    val supportedRates =
      telemetry.displayInfo.supportedModes
        .map { it.refreshRateHz.sanitizeFinite(60f) }
        .filter { it >= 30f }
        .distinct()
        .sorted()
        .ifEmpty { listOf(telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f)) }

    var activeDrxServices = 1 // TelemetryMonitor
    if (overlayActive || FloatingSidebarService.isRunning) activeDrxServices++
    if (ScreenRecorderStateHolder.state.value.isRecording) activeDrxServices++

    val thermalLabel =
      when {
        telemetry.thermalStatusCode >= 4 -> if (isIndo) "Kritis (${telemetry.thermalStatusCode})" else "Critical (${telemetry.thermalStatusCode})"
        telemetry.thermalStatusCode == 3 -> if (isIndo) "Tinggi (${telemetry.thermalStatusCode})" else "Severe (${telemetry.thermalStatusCode})"
        telemetry.thermalStatusCode == 2 -> if (isIndo) "Sedang (${telemetry.thermalStatusCode})" else "Moderate (${telemetry.thermalStatusCode})"
        telemetry.thermalStatusCode == 1 -> if (isIndo) "Ringan (${telemetry.thermalStatusCode})" else "Light (${telemetry.thermalStatusCode})"
        else -> if (isIndo) "Normal" else "Normal"
      }

    val batteryHealthLabel =
      when (telemetry.batteryInfo.healthCode) {
        BatteryManager.BATTERY_HEALTH_GOOD -> if (isIndo) "Baik" else "Good"
        BatteryManager.BATTERY_HEALTH_OVERHEAT -> if (isIndo) "Panas Berlebih" else "Overheat"
        BatteryManager.BATTERY_HEALTH_DEAD -> if (isIndo) "Lemah" else "Dead"
        BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> if (isIndo) "Tegangan Tinggi" else "Over Voltage"
        else -> if (isIndo) "Tidak Diketahui" else "Unknown"
      }

    val netSummary =
      if (!telemetry.networkSnapshot.isConnected) {
        if (isIndo) "Offline / Tidak Terhubung" else "Offline / Disconnected"
      } else {
        val speedPart = telemetry.networkSnapshot.linkSpeedMbps?.let { " • ${it} Mbps" } ?: ""
        "${telemetry.networkSnapshot.transportType} (${telemetry.networkSnapshot.networkSubType})$speedPart"
      }

    val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    val freeStorageGb = telemetry.storageInfo.freeBytes / (1024f * 1024f * 1024f)
    var score = 100
    if (ramUsedPct >= 85f) score -= 22 else if (ramUsedPct >= 72f) score -= 10
    if (tempC >= 43f || telemetry.thermalStatusCode >= 3) score -= 28
    else if (tempC >= 39f || telemetry.thermalStatusCode >= 2) score -= 14
    if (telemetry.batteryInfo.levelPercent < 20 && !telemetry.batteryInfo.isCharging) score -= 16
    if (freeStorageGb < 1.5f) score -= 14
    if (isPowerSave) score -= 12
    if (!telemetry.networkSnapshot.isConnected) score -= 8
    score = score.coerceIn(15, 100)

    val recs = mutableListOf<String>()
    if (isPowerSave) {
      recs +=
        if (isIndo) "Battery Saver OS aktif — matikan di Setelan Baterai Android untuk performa puncak."
        else "OS Battery Saver is ON — turn it off in Android Battery Settings for sustained frame pacing."
    }
    if (tempC >= 39f || telemetry.thermalStatusCode >= 2) {
      recs +=
        if (isIndo) "Suhu baterai ${String.format(Locale.US, "%.1f°C", tempC)} — kurangi kecerahan, lepas casing tebal, dan hindari fast charging saat main."
        else "Battery temp is ${String.format(Locale.US, "%.1f°C", tempC)} — lower brightness slightly, remove thick cases, and avoid fast charging while playing."
    }
    if (ramUsedPct >= 78f) {
      recs +=
        if (isIndo) "RAM terpakai ${ramUsedPct.safeRoundToInt()}% — tutup aplikasi latar berat secara manual dari Recents sebelum membuka game."
        else "RAM usage is ${ramUsedPct.safeRoundToInt()}% — manually swipe away heavy background apps in Recents before launching games."
    }
    if (freeStorageGb < 2.0f) {
      recs +=
        if (isIndo) "Ruang penyimpanan bebas tinggal ${String.format(Locale.US, "%.1f GB", freeStorageGb)} — kosongkan media/rekaman lama agar cache shader game lancar."
        else "Only ${String.format(Locale.US, "%.1f GB", freeStorageGb)} free storage — free up old media so game shader caches stay smooth."
    }
    if (!hasUsage) {
      recs +=
        if (isIndo) "Usage Access belum diizinkan — aplikasi latar & playtime sistem berstatus Not Available."
        else "Usage Access not granted — background app advisories & OS playtime report Not Available."
    }
    if (recs.isEmpty()) {
      recs +=
        if (isIndo) "Perangkat dalam kondisi optimal. Pilih mode Performance atau Balanced lalu jalankan game."
        else "Device readiness looks solid. Choose Performance or Balanced mode and launch your game."
    }

    return SmartPerformanceScanReport(
      ramFreeMb = ramFreeMb,
      ramTotalMb = ramTotalMb,
      ramUsedPercent = ramUsedPct,
      drxHeapUsedMb = drxHeapUsedMb,
      drxHeapMaxMb = drxHeapMaxMb,
      drxCacheBytes = drxCacheBytes,
      storageFreeBytes = telemetry.storageInfo.freeBytes,
      storageTotalBytes = telemetry.storageInfo.totalBytes,
      batteryLevelPercent = telemetry.batteryInfo.levelPercent,
      isCharging = telemetry.batteryInfo.isCharging,
      batteryTempC = tempC,
      batteryHealthLabel = batteryHealthLabel,
      thermalStatusCode = telemetry.thermalStatusCode,
      thermalStatusLabel = thermalLabel,
      displayRefreshRateHz = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f),
      supportedRefreshRates = supportedRates,
      isPowerSaveMode = isPowerSave,
      networkSummary = netSummary,
      networkConnected = telemetry.networkSnapshot.isConnected,
      activeDrxServicesCount = activeDrxServices,
      hasUsageAccess = hasUsage,
      backgroundAdvisories = bgAdvisories,
      readinessScore = score,
      recommendations = recs,
    )
  }

  fun runOneTapGamingOptimization(
    context: Context,
    mode: FpsStabilityMode,
    systemTweaks: SystemTweaksManager,
    activity: Activity?,
    telemetry: SystemTelemetry,
    isIndo: Boolean,
  ): OptimizationBeforeAfterReport {
    val memBefore = TelemetryMonitor(context).readSnapshot().memoryInfo
    val ramBeforeMb = (memBefore.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val cacheBeforeKb = (measureOwnCacheBytes(context) / 1024L).coerceAtLeast(0L)
    val rt = Runtime.getRuntime()
    val heapBeforeMb = ((rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)) / (1024f * 1024f)

    val actions = mutableListOf<String>()

    // 1. Clean DRX internal caches only (never touches game files/OBB/other apps)
    val freedBytes = clearOwnAppCaches(context)
    System.gc()
    val freedKb = (freedBytes / 1024L).coerceAtLeast(0L)
    actions +=
      if (isIndo) "Membersihkan cache internal DRX ($freedKb KB) — file game & data aplikasi lain tidak disentuh."
      else "Trimmed DRX internal cache ($freedKb KB) — game files & other apps untouched."

    // 2. Apply ADPF hint session for DRX threads if enabled by mode
    val refreshHz = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f).coerceAtLeast(60f)
    val targetFpsForMode =
      when (mode) {
        FpsStabilityMode.PERFORMANCE -> refreshHz.safeRoundToInt().coerceIn(60, 144)
        FpsStabilityMode.BALANCED -> refreshHz.safeRoundToInt().coerceIn(60, 120)
        FpsStabilityMode.BATTERY_SAVER -> 60
      }
    val adpfOk =
      if (mode.engageAdpf) {
        engageEngineAdpf(context, targetFpsForMode)
      } else {
        closeEngineAdpf()
        false
      }
    if (adpfOk) {
      actions +=
        if (isIndo) "ADPF PerformanceHintSession aktif untuk thread DRX ($targetFpsForMode FPS budget)."
        else "ADPF PerformanceHintSession active for DRX threads ($targetFpsForMode FPS frame budget)."
    } else {
      actions +=
        if (isIndo) "Mode stabilitas ${mode.labelId} diterapkan (interval polling ${mode.samplingIntervalMs}md)."
        else "${mode.labelEn} stability mode applied (${mode.samplingIntervalMs}ms telemetry cadence)."
    }

    // 3. Display.Mode preference for DRX window when permitted
    if (activity != null && mode.preferHighRefresh) {
      val bestModeId = findBestDisplayModeId(activity, targetFpsForMode)
      if (bestModeId != null && systemTweaks.applyPreferredDisplayMode(activity, bestModeId)) {
        actions +=
          if (isIndo) "Preferensi Display.Mode disinkronkan ke refresh rate optimal perangkat."
          else "Display.Mode preference aligned to optimal device refresh rate."
      }
    }

    // After measurements
    val memAfter = TelemetryMonitor(context).readSnapshot().memoryInfo
    val ramAfterMb = (memAfter.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val cacheAfterKb = (measureOwnCacheBytes(context) / 1024L).coerceAtLeast(0L)
    val heapAfterMb = ((rt.totalMemory() - rt.freeMemory()).coerceAtLeast(0L)) / (1024f * 1024f)

    val guidance = mutableListOf<String>()
    val pm = runCatching { context.getSystemService(Context.POWER_SERVICE) as? PowerManager }.getOrNull()
    if (runCatching { pm?.isPowerSaveMode == true }.getOrDefault(false)) {
      guidance +=
        if (isIndo) "Matikan Mode Hemat Daya Android agar OS tidak membatasi frekuensi CPU game."
        else "Disable Android Battery Saver so the OS does not throttle game CPU scheduling."
    }
    guidance +=
      if (isIndo) "Periksa Setelan Layar perangkat untuk memastikan Refresh Rate tinggi (90Hz/120Hz) aktif bila didukung."
      else "Check Android Display Settings to ensure high refresh rate (90Hz/120Hz) is enabled if supported."
    guidance +=
      if (isIndo) "Gunakan tombol Recents Android untuk menutup aplikasi berat (kamera/editor/streaming) sebelum masuk match."
      else "Use Android Recents to close heavy background apps (camera, editors, streams) before starting a match."

    val ramDelta = ramAfterMb - ramBeforeMb
    val ramDeltaStr = if (ramDelta >= 0) "+$ramDelta MB" else "$ramDelta MB"
    val outcomeSummary =
      if (isIndo) {
        "Diukur nyata: RAM bebas $ramBeforeMb MB → $ramAfterMb MB ($ramDeltaStr), cache DRX $cacheBeforeKb KB → $cacheAfterKb KB. Android melarang aplikasi non-root mengunci FPS/CPU game lain."
      } else {
        "Measured result: Free RAM $ramBeforeMb MB → $ramAfterMb MB ($ramDeltaStr), DRX cache $cacheBeforeKb KB → $cacheAfterKb KB. Non-root Android apps cannot lock external game FPS or CPU clocks."
      }

    return OptimizationBeforeAfterReport(
      mode = mode,
      ramBeforeFreeMb = ramBeforeMb,
      ramAfterFreeMb = ramAfterMb,
      drxCacheBeforeKb = cacheBeforeKb,
      drxCacheAfterKb = cacheAfterKb,
      drxHeapBeforeMb = heapBeforeMb,
      drxHeapAfterMb = heapAfterMb,
      displayRefreshRateHz = telemetry.displayInfo.refreshRateHz.sanitizeFinite(60f),
      adpfEngaged = adpfOk,
      actionsApplied = actions,
      userGuidanceSteps = guidance,
      honestOutcomeSummary = outcomeSummary,
      telemetryMeasured = true,
    )
  }

  fun inspectGameModeCompatibility(
    context: Context,
    targetPackageName: String?,
    isIndo: Boolean,
  ): GameModeCompatibilityInfo {
    val apiSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val interventionsSupported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val releaseLabel = "Android ${Build.VERSION.RELEASE ?: "?"} (API ${Build.VERSION.SDK_INT})"

    var gameModeCode = -1
    var gameModeLabel =
      if (apiSupported) {
        if (isIndo) "Standar / Tidak Tersedia" else "Standard / Not Queried"
      } else {
        if (isIndo) "Membutuhkan Android 12+" else "Requires Android 12+"
      }

    if (apiSupported && !Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) {
      val code = queryGameManagerModeApi31(context)
      if (code != null) {
        gameModeCode = code
        gameModeLabel =
          when (code) {
            2 -> if (isIndo) "Performance (Mode Performa OS)" else "Performance (OS Game Mode)"
            3 -> if (isIndo) "Battery (Mode Hemat OS)" else "Battery (OS Game Mode)"
            1 -> if (isIndo) "Standard" else "Standard"
            else -> if (isIndo) "Tidak Didukung / Standar ($code)" else "Unsupported / Standard ($code)"
          }
      }
    }

    var isCategoryGame = false
    if (!targetPackageName.isNullOrBlank() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      isCategoryGame =
        runCatching {
          val info = context.packageManager.getApplicationInfo(targetPackageName, 0)
          info.category == ApplicationInfo.CATEGORY_GAME
        }.getOrDefault(false)
    }

    val badge =
      if (apiSupported) {
        if (isIndo) "Perangkat Didukung (Android 12/13+)" else "Supported Devices (Android 12/13+)"
      } else {
        if (isIndo) "OS Lawas (API < 31)" else "Legacy OS (API < 31)"
      }

    val explanation =
      when {
        interventionsSupported ->
          if (isIndo) {
            "Perangkat mendukung Android GameManager & Game Mode Interventions (API 33+). Game berlabel CATEGORY_GAME dapat diarahkan ke mode Performa/Hemat langsung oleh OS tanpa root."
          } else {
            "Device supports Android GameManager & Game Mode Interventions (API 33+). Games declaring CATEGORY_GAME can receive OS-managed Performance/Battery profiles without root."
          }
        apiSupported ->
          if (isIndo) {
            "Perangkat mendukung Android 12 GameManager API. Intervensi Game Mode penuh tersedia mulai Android 13 (API 33+) pada perangkat & game yang mendukung."
          } else {
            "Device supports Android 12 GameManager API. Full Game Mode interventions apply on Android 13 (API 33+) for supported games."
          }
        else ->
          if (isIndo) {
            "GameManager API resmi diperkenalkan di Android 12 (API 31). Pada perangkat ini DRX tetap menjalankan pemantauan aman & Display.Mode lokal."
          } else {
            "Official GameManager API requires Android 12 (API 31+). DRX continues running safe local monitoring & Display.Mode alignment here."
          }
      }

    return GameModeCompatibilityInfo(
      apiSupported = apiSupported,
      interventionsApiSupported = interventionsSupported,
      androidReleaseLabel = releaseLabel,
      osGameModeCode = gameModeCode,
      osGameModeLabel = gameModeLabel,
      targetPackageName = targetPackageName,
      targetIsCategoryGame = isCategoryGame,
      supportBadgeLabel = badge,
      explanation = explanation,
    )
  }

  fun buildSmartAlerts(
    telemetry: SystemTelemetry,
    overlayGranted: Boolean,
    hasUsageAccess: Boolean,
    isIndo: Boolean,
  ): List<SmartAlertItem> {
    val alerts = mutableListOf<SmartAlertItem>()
    val tempC = telemetry.batteryInfo.temperatureC.sanitizeFinite(30f)
    if (tempC >= 40.0f || telemetry.thermalStatusCode >= 2) {
      alerts +=
        SmartAlertItem(
          id = "alert_thermal",
          title = if (isIndo) "Peringatan Suhu Tinggi" else "High Thermal Load",
          message =
            if (isIndo) "Suhu ${String.format(Locale.US, "%.1f°C", tempC)} terdeteksi. Buka Thermal Guard untuk tips pendinginan aman."
            else "${String.format(Locale.US, "%.1f°C", tempC)} detected. Open Thermal Guard for safe cooling tips.",
          severity = if (tempC >= 43f || telemetry.thermalStatusCode >= 3) "CRITICAL" else "WARNING",
          actionRoute = ToolRoutes.THERMAL_GUARD,
          actionLabel = if (isIndo) "Thermal Guard" else "Thermal Guard",
        )
    }

    val ramPct = telemetry.memoryInfo.usedPercent.sanitizeFinite(0f)
    if (ramPct >= 84f || telemetry.memoryInfo.lowMemory) {
      alerts +=
        SmartAlertItem(
          id = "alert_ram",
          title = if (isIndo) "Tekanan Memori (RAM)" else "High Memory Pressure",
          message =
            if (isIndo) "RAM terpakai ${ramPct.safeRoundToInt()}%. Jalankan Performance Engine untuk optimasi aman."
            else "RAM usage is ${ramPct.safeRoundToInt()}%. Open Performance Engine to run safe optimization.",
          severity = if (telemetry.memoryInfo.lowMemory) "CRITICAL" else "WARNING",
          actionRoute = ToolRoutes.PERFORMANCE_ENGINE,
          actionLabel = if (isIndo) "Optimalkan" else "Optimize",
        )
    }

    if (telemetry.batteryInfo.levelPercent in 1..19 && !telemetry.batteryInfo.isCharging) {
      alerts +=
        SmartAlertItem(
          id = "alert_battery",
          title = if (isIndo) "Baterai Rendah" else "Low Battery Warning",
          message =
            if (isIndo) "Baterai ${telemetry.batteryInfo.levelPercent}% — isi daya atau aktifkan mode Battery Saver agar tidak throttling."
            else "Battery at ${telemetry.batteryInfo.levelPercent}% — charge or use Battery Saver mode to avoid sudden throttling.",
          severity = "WARNING",
          actionRoute = ToolRoutes.PROFILES,
          actionLabel = if (isIndo) "Profil" else "Profiles",
        )
    }

    val freeGb = telemetry.storageInfo.freeBytes / (1024f * 1024f * 1024f)
    if (telemetry.storageInfo.totalBytes > 0L && freeGb < 1.5f) {
      alerts +=
        SmartAlertItem(
          id = "alert_storage",
          title = if (isIndo) "Penyimpanan Hampir Penuh" else "Low Device Storage",
          message =
            if (isIndo) "Sisa ${String.format(Locale.US, "%.1f GB", freeGb)}. Bersihkan media/cache di Storage Inspector."
            else "Only ${String.format(Locale.US, "%.1f GB", freeGb)} left. Clean media or DRX cache in Storage Inspector.",
          severity = "WARNING",
          actionRoute = ToolRoutes.STORAGE_INSPECTOR,
          actionLabel = if (isIndo) "Storage" else "Storage",
        )
    }

    if (!overlayGranted || !hasUsageAccess) {
      alerts +=
        SmartAlertItem(
          id = "alert_permissions",
          title = if (isIndo) "Izin Fitur Belum Lengkap" else "Optional Permissions Needed",
          message =
            if (isIndo) "Aktifkan Overlay / Usage Access untuk Floating HUD penuh dan statistik game akurat."
            else "Enable Overlay or Usage Access for full Floating HUD and accurate OS usage insights.",
          severity = "INFO",
          actionRoute = ToolRoutes.SECURITY_PRIVACY,
          actionLabel = if (isIndo) "Audit Izin" else "Permissions",
        )
    }

    return alerts
  }

  private fun queryGameManagerModeApi31(context: Context): Int? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    return queryGameManagerInternal(context)
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun queryGameManagerInternal(context: Context): Int? =
    runCatching {
      val gm = context.getSystemService(GameManager::class.java)
      gm?.gameMode
    }.getOrNull()

  private fun engageEngineAdpf(context: Context, targetFps: Int): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
    if (Build.FINGERPRINT.contains("robolectric", ignoreCase = true)) return false
    val targetWorkNs = (1_000_000_000L / targetFps.coerceIn(30, 144)).coerceAtLeast(4_000_000L)
    return engageAdpfInternal(context, targetWorkNs)
  }

  @RequiresApi(Build.VERSION_CODES.S)
  private fun engageAdpfInternal(context: Context, targetWorkNs: Long): Boolean =
    runCatching {
      val existing = engineAdpfSession as? PerformanceHintManager.Session
      if (existing != null) {
        existing.updateTargetWorkDuration(targetWorkNs)
        true
      } else {
        val manager = context.getSystemService(PerformanceHintManager::class.java) ?: return false
        val session = manager.createHintSession(intArrayOf(Process.myTid()), targetWorkNs) ?: return false
        engineAdpfSession = session
        true
      }
    }.getOrDefault(false)

  private fun closeEngineAdpf() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
      runCatching { (engineAdpfSession as? PerformanceHintManager.Session)?.close() }
    }
    engineAdpfSession = null
  }

  private fun queryRecentBackgroundAdvisories(context: Context): List<BackgroundAppAdvisoryItem> {
    return runCatching {
      val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()
      val end = System.currentTimeMillis()
      val start = end - 30 * 60_000L
      val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, start, end).orEmpty()
      val pm = context.packageManager
      stats
        .filter { it.packageName != context.packageName && it.totalTimeInForeground >= 60_000L }
        .sortedByDescending { it.totalTimeInForeground }
        .take(5)
        .map { item ->
          val label =
            runCatching {
              val ai = pm.getApplicationInfo(item.packageName, 0)
              pm.getApplicationLabel(ai).toString()
            }.getOrDefault(item.packageName)
          BackgroundAppAdvisoryItem(
            packageName = item.packageName,
            appName = label,
            lastUsedLabel = TimeAndSizeFormatters.formatDateTimeWithZone(item.lastTimeUsed, false),
            foregroundMinutesRecent = (item.totalTimeInForeground / 60_000L).toInt().coerceAtLeast(1),
          )
        }
    }.getOrDefault(emptyList())
  }

  private fun findBestDisplayModeId(activity: Activity, targetFps: Int): Int? {
    return runCatching {
      val display =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
        else @Suppress("DEPRECATION") activity.windowManager.defaultDisplay
      val current: Display.Mode = display?.mode ?: return null
      val matchingRes =
        display.supportedModes.filter {
          it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }.ifEmpty { display.supportedModes.toList() }
      val candidate =
        matchingRes.filter { it.refreshRate >= targetFps - 2f }
          .minByOrNull { abs(it.refreshRate - targetFps.toFloat()) }
          ?: matchingRes.maxByOrNull { it.refreshRate }
      candidate?.modeId
    }.getOrNull()
  }

  private fun measureOwnCacheBytes(context: Context): Long {
    var total = 0L
    listOfNotNull(context.cacheDir, context.codeCacheDir).forEach { dir ->
      total += sumDirBytes(dir)
    }
    return total
  }

  private fun sumDirBytes(dir: File): Long {
    var sum = 0L
    val children = dir.listFiles() ?: return 0L
    for (c in children) {
      sum += if (c.isDirectory) sumDirBytes(c) else c.length()
    }
    return sum
  }

  private fun clearOwnAppCaches(context: Context): Long {
    var total = 0L
    listOfNotNull(context.cacheDir, context.codeCacheDir).forEach { dir ->
      total += deleteDirChildren(dir)
    }
    return total
  }

  private fun deleteDirChildren(dir: File): Long {
    var total = 0L
    val files = dir.listFiles() ?: return 0L
    for (file in files) {
      if (file.isDirectory) {
        total += deleteDirChildren(file)
        file.delete()
      } else {
        val len = file.length()
        if (file.delete()) total += len
      }
    }
    return total
  }
}
