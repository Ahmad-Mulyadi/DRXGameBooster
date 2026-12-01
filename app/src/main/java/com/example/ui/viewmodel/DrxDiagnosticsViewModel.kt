package com.example.ui.viewmodel

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.db.CrashReportEntity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.HealthCheckEntity
import com.example.data.db.LagReportEntity
import com.example.data.db.SessionReportEntity
import com.example.data.db.StabilityWarningEntity
import java.text.SimpleDateFormat
import java.util.Date
import com.example.data.model.BuildArtifactStatus
import com.example.data.model.BuildPipelineState
import com.example.data.model.CrashDiagnosticAnalysis
import com.example.data.model.GameCompatibilityReport
import com.example.data.model.GameLibraryDetailEntry
import com.example.data.model.GamingHealthReport
import com.example.data.model.LagDiagnosticReport
import com.example.data.model.LagSnapshotDelta
import com.example.data.model.LanguageMode
import com.example.data.model.MediaGalleryItem
import com.example.data.model.NetworkDiagnosticResult
import com.example.data.model.PermissionStateItem
import com.example.data.model.SmartStorageSnapshot
import com.example.data.model.StabilityWatchAssessment
import com.example.data.model.StorageGallerySummary
import com.example.data.model.SystemGameUsageSummary
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.system.BuildDownloadManager
import com.example.system.CrashAnalyzerEngine
import com.example.system.DiagnosticReportEngine
import com.example.system.DrxDiagnosticReport
import com.example.system.DrxMediaStorageManager
import com.example.system.GameCompatibilityEngine
import com.example.system.GameStatsCollector
import com.example.system.GamingHealthEngine
import com.example.system.LagDetectiveEngine
import com.example.system.NetworkDiagnosticsManager
import com.example.system.ScreenRecorderService
import com.example.system.ScreenRecorderStateHolder
import com.example.system.SmartStorageInspectorEngine
import com.example.system.StabilityWatchEngine
import com.example.system.SystemTweaksManager
import com.example.system.TelemetryMonitor
import com.example.system.TimeAndSizeFormatters
import com.example.system.safeRoundToInt
import com.example.system.sanitizeFinite
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DrxDiagnosticsViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val database = DrxDatabase.getInstance(appContext)
  val repository = DrxRepository(database)
  val prefs = DrxPreferences(appContext)
  val telemetryMonitor = TelemetryMonitor(appContext)
  val tweaksManager = SystemTweaksManager(appContext)

  private val lagEngine = LagDetectiveEngine()
  private val crashEngine = CrashAnalyzerEngine(appContext, tweaksManager)
  private val healthEngine = GamingHealthEngine()
  private val networkManager = NetworkDiagnosticsManager()
  val buildDownloadManager = BuildDownloadManager(appContext)

  val userPrefs: StateFlow<DrxUserPrefs> =
    prefs.prefsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, DrxUserPrefs())

  val lagReports: StateFlow<List<LagReportEntity>> =
    repository.lagReports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val crashReports: StateFlow<List<CrashReportEntity>> =
    repository.crashReports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val healthChecks: StateFlow<List<HealthCheckEntity>> =
    repository.healthChecks.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val sessionReports: StateFlow<List<SessionReportEntity>> =
    repository.sessionReports.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val stabilityWarnings: StateFlow<List<StabilityWarningEntity>> =
    repository.stabilityWarnings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _stabilityAssessment = MutableStateFlow<StabilityWatchAssessment?>(null)
  val stabilityAssessment: StateFlow<StabilityWatchAssessment?> = _stabilityAssessment.asStateFlow()

  private val _isRunningStabilityWatch = MutableStateFlow(false)
  val isRunningStabilityWatch: StateFlow<Boolean> = _isRunningStabilityWatch.asStateFlow()

  // Lag Detective
  private val _currentLagReport = MutableStateFlow<LagDiagnosticReport?>(null)
  val currentLagReport: StateFlow<LagDiagnosticReport?> = _currentLagReport.asStateFlow()

  private val _lagDeltaVsPrevious = MutableStateFlow<LagSnapshotDelta?>(null)
  val lagDeltaVsPrevious: StateFlow<LagSnapshotDelta?> = _lagDeltaVsPrevious.asStateFlow()

  private val _isScanningLag = MutableStateFlow(false)
  val isScanningLag: StateFlow<Boolean> = _isScanningLag.asStateFlow()

  // Crash Analyzer
  private val _currentCrashAnalysis = MutableStateFlow<CrashDiagnosticAnalysis?>(null)
  val currentCrashAnalysis: StateFlow<CrashDiagnosticAnalysis?> = _currentCrashAnalysis.asStateFlow()

  private val _importedLogSummary = MutableStateFlow<String?>(null)
  val importedLogSummary: StateFlow<String?> = _importedLogSummary.asStateFlow()

  // Gaming Health Score
  private val _currentHealthReport = MutableStateFlow<GamingHealthReport?>(null)
  val currentHealthReport: StateFlow<GamingHealthReport?> = _currentHealthReport.asStateFlow()

  private val _isRunningHealthCheck = MutableStateFlow(false)
  val isRunningHealthCheck: StateFlow<Boolean> = _isRunningHealthCheck.asStateFlow()

  // Media Gallery & Storage
  private val _galleryItems = MutableStateFlow<List<MediaGalleryItem>>(emptyList())
  val galleryItems: StateFlow<List<MediaGalleryItem>> = _galleryItems.asStateFlow()

  private val _storageSummary = MutableStateFlow(StorageGallerySummary())
  val storageSummary: StateFlow<StorageGallerySummary> = _storageSummary.asStateFlow()

  // Build & Download Center
  private val _buildPipelineState = MutableStateFlow(BuildPipelineState.IDLE)
  val buildPipelineState: StateFlow<BuildPipelineState> = _buildPipelineState.asStateFlow()

  private val _buildStatusMessage = MutableStateFlow("")
  val buildStatusMessage: StateFlow<String> = _buildStatusMessage.asStateFlow()

  private val _apkArtifactStatus = MutableStateFlow<BuildArtifactStatus?>(null)
  val apkArtifactStatus: StateFlow<BuildArtifactStatus?> = _apkArtifactStatus.asStateFlow()

  private val _aabArtifactInfo =
    MutableStateFlow(buildDownloadManager.buildAabInfoPlaceholder(isIndo = true))
  val aabArtifactInfo: StateFlow<BuildArtifactStatus> = _aabArtifactInfo.asStateFlow()

  private val _actionBanner = MutableStateFlow<String?>(null)
  val actionBanner: StateFlow<String?> = _actionBanner.asStateFlow()

  private val _smartStorage = MutableStateFlow<SmartStorageSnapshot?>(null)
  val smartStorage: StateFlow<SmartStorageSnapshot?> = _smartStorage.asStateFlow()

  private val _detailedGameStorage = MutableStateFlow<List<GameLibraryDetailEntry>>(emptyList())
  val detailedGameStorage: StateFlow<List<GameLibraryDetailEntry>> = _detailedGameStorage.asStateFlow()

  private val _isRefreshingStorage = MutableStateFlow(false)
  val isRefreshingStorage: StateFlow<Boolean> = _isRefreshingStorage.asStateFlow()

  private val _isClearingCache = MutableStateFlow(false)
  val isClearingCache: StateFlow<Boolean> = _isClearingCache.asStateFlow()

  private val _compatibilityReport = MutableStateFlow<GameCompatibilityReport?>(null)
  val compatibilityReport: StateFlow<GameCompatibilityReport?> = _compatibilityReport.asStateFlow()

  private val _isCheckingCompatibility = MutableStateFlow(false)
  val isCheckingCompatibility: StateFlow<Boolean> = _isCheckingCompatibility.asStateFlow()

  private val _diagnosticReport = MutableStateFlow<DrxDiagnosticReport?>(null)
  val diagnosticReport: StateFlow<DrxDiagnosticReport?> = _diagnosticReport.asStateFlow()

  private val _isGeneratingDiagnosticReport = MutableStateFlow(false)
  val isGeneratingDiagnosticReport: StateFlow<Boolean> = _isGeneratingDiagnosticReport.asStateFlow()

  fun clearActionBanner() {
    _actionBanner.value = null
  }

  fun postActionBanner(message: String) {
    _actionBanner.value = message
  }

  fun generateDiagnosticReport(games: List<GameEntity>, includeNetworkProbe: Boolean = true) {
    if (_isGeneratingDiagnosticReport.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isGeneratingDiagnosticReport.value = true
      try {
        val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
        val snap = telemetryMonitor.readSnapshot()
        val hasUsage = tweaksManager.hasUsageStatsPermission()
        val storageSnap =
          SmartStorageInspectorEngine.inspectStorage(
            context = appContext,
            games = games,
            hasUsageAccess = hasUsage,
          )
        val netDiag =
          if (includeNetworkProbe && snap.networkSnapshot.isConnected) {
            runCatching {
              networkManager.runFullDiagnostics(
                host = "1.1.1.1",
                probeCount = 4,
                includeSpeedTest = false,
                networkType = snap.networkSnapshot.transportType,
              )
            }.getOrNull()
          } else {
            null
          }
        val crashes = repository.crashReports.first()
        val lags = repository.lagReports.first()
        val warnings = repository.stabilityWarnings.first()
        val checks = repository.healthChecks.first()
        _diagnosticReport.value =
          DiagnosticReportEngine.generate(
            telemetry = snap,
            storageSnapshot = storageSnap,
            networkDiag = netDiag,
            crashReports = crashes,
            lagReports = lags,
            stabilityWarnings = warnings,
            healthChecks = checks,
            isIndo = isIndo,
          )
      } finally {
        _isGeneratingDiagnosticReport.value = false
      }
    }
  }

  fun refreshSmartStorage(games: List<GameEntity>) {
    if (_isRefreshingStorage.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isRefreshingStorage.value = true
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      try {
        val hasUsage = tweaksManager.hasUsageStatsPermission()
        _smartStorage.value =
          SmartStorageInspectorEngine.inspectStorage(
            context = appContext,
            games = games,
            hasUsageAccess = hasUsage,
          )
        val sessions = repository.allSessions.first()
        val history = repository.gameStorageHistory.first()
        val usageByPkg: Map<String, SystemGameUsageSummary> =
          if (hasUsage && games.isNotEmpty()) {
            runCatching {
              GameStatsCollector(appContext, tweaksManager)
                .queryBatchSystemUsage(games.map { it.packageName }.toSet())
            }.getOrDefault(emptyMap())
          } else emptyMap()
        val detailed =
          SmartStorageInspectorEngine.inspectDetailedGameLibrary(
            context = appContext,
            games = games,
            sessions = sessions,
            systemUsageByPkg = usageByPkg,
            history = history,
            hasUsageAccess = hasUsage,
          )
        _detailedGameStorage.value = detailed
        val snapshots = SmartStorageInspectorEngine.buildHistorySnapshots(detailed)
        if (snapshots.isNotEmpty()) {
          repository.recordGameStorageSnapshots(snapshots)
        }
      } catch (t: Throwable) {
        _actionBanner.value =
          if (isIndo) "Gagal memindai penyimpanan: ${t.message ?: "Error"}"
          else "Failed to inspect storage: ${t.message ?: "Error"}"
      } finally {
        _isRefreshingStorage.value = false
      }
    }
  }

  fun clearDrxCache(games: List<GameEntity>) {
    if (_isClearingCache.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isClearingCache.value = true
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      try {
        val cleared = SmartStorageInspectorEngine.clearDrxCache(appContext)
        val hasUsage = tweaksManager.hasUsageStatsPermission()
        _smartStorage.value =
          SmartStorageInspectorEngine.inspectStorage(
            context = appContext,
            games = games,
            hasUsageAccess = hasUsage,
          )
        _actionBanner.value =
          if (isIndo) "Cache internal DRX dibersihkan (${TimeAndSizeFormatters.formatBytesAuto(cleared)})."
          else "DRX internal cache cleared (${TimeAndSizeFormatters.formatBytesAuto(cleared)})."
      } catch (t: Throwable) {
        _actionBanner.value =
          if (isIndo) "Gagal membersihkan cache DRX: ${t.message ?: "Error"}"
          else "Failed to clear DRX cache: ${t.message ?: "Error"}"
      } finally {
        _isClearingCache.value = false
      }
    }
  }

  fun refreshCompatibilityReport(
    telemetry: SystemTelemetry,
    permissionStates: List<PermissionStateItem>,
    games: List<GameEntity>,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      _isCheckingCompatibility.value = true
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      try {
        val effectivePermissions = permissionStates.ifEmpty { tweaksManager.getAllPermissionStates() }
        _compatibilityReport.value =
          GameCompatibilityEngine.evaluate(
            context = appContext,
            telemetry = telemetry,
            permissionStates = effectivePermissions,
            games = games,
            tweaksManager = tweaksManager,
            isIndo = isIndo,
          )
      } catch (t: Throwable) {
        _actionBanner.value =
          if (isIndo) "Gagal memeriksa kompatibilitas: ${t.message ?: "Error"}"
          else "Failed to evaluate compatibility: ${t.message ?: "Error"}"
      } finally {
        _isCheckingCompatibility.value = false
      }
    }
  }

  fun formatCompatibilityShareText(): String {
    val report = _compatibilityReport.value ?: return ""
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    return buildString {
      appendLine(if (isIndo) "=== PEMERIKSAAN KOMPATIBILITAS DRX ===" else "=== DRX GAME COMPATIBILITY REPORT ===")
      appendLine("${report.androidVersionLabel} | DRX ${report.drxVersionLabel}")
      appendLine("Status: ${report.overallStatus.name}")
      appendLine()
      appendLine(if (isIndo) "Pemeriksaan Sistem:" else "System & Feature Checks:")
      report.systemChecks.forEach { c ->
        appendLine("• ${c.title}: ${c.valueText} [${c.status.name}] — ${c.detailNote}")
      }
      if (report.gameChecks.isNotEmpty()) {
        appendLine()
        appendLine(if (isIndo) "Kesiapan Game:" else "Game Launcher Readiness:")
        report.gameChecks.forEach { g ->
          appendLine("• ${g.appName} (v${g.versionName}): ${g.statusNote}")
        }
      }
    }.trim()
  }

  fun runLagScan(includeNetworkProbe: Boolean = true) {
    if (_isScanningLag.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isScanningLag.value = true
      try {
        val currentPrefs = prefs.prefsFlow.first()
        val isIndo = currentPrefs.language == LanguageMode.INDONESIAN
        val snap = telemetryMonitor.readSnapshot()
        val netDiag: NetworkDiagnosticResult? =
          if (includeNetworkProbe && snap.networkSnapshot.isConnected) {
            runCatching {
              networkManager.runFullDiagnostics(
                host = "1.1.1.1",
                probeCount = 4,
                includeSpeedTest = false,
                networkType = snap.networkSnapshot.transportType,
              )
            }.getOrNull()
          } else {
            null
          }
        val mediaItems = DrxMediaStorageManager.loadGalleryItems(appContext)
        val recFootprint = mediaItems.sumOf { it.sizeBytes }
        val thresholdConfig =
          lagEngine.calibrateThresholdConfig(
            telemetry = snap,
            customRamWarningMb = currentPrefs.lagRamWarningMb,
            customThermalC = currentPrefs.lagThermalWarningC,
            customPingMs = currentPrefs.lagPingWarningMs,
            customStorageMb = currentPrefs.lagStorageWarningMb,
          )
        val report =
          lagEngine.analyze(
            telemetry = snap,
            networkDiag = netDiag,
            recordingsFootprintBytes = recFootprint,
            thresholdConfig = thresholdConfig,
            isIndo = isIndo,
          )
        _currentLagReport.value = report
        val prev = repository.lagReports.first().firstOrNull()
        _lagDeltaVsPrevious.value =
          prev?.let { lagEngine.compareWithPreviousReport(report, it, isIndo) }
      } catch (t: Throwable) {
        _actionBanner.value = t.message
      } finally {
        _isScanningLag.value = false
      }
    }
  }

  fun updateLagThresholds(
    ramWarningMb: Int,
    thermalWarningC: Float,
    pingWarningMs: Int,
    storageWarningMb: Int,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      runCatching {
        prefs.setLagThresholds(ramWarningMb, thermalWarningC, pingWarningMs, storageWarningMb)
      }.onSuccess {
        _actionBanner.value =
          if (ramWarningMb == 0) {
            if (isIndo) "Kalibrasi otomatis diaktifkan & dipindai ulang." else "Auto-calibration restored & rescanned."
          } else {
            if (isIndo) "Ambang batas kustom diterapkan & dipindai ulang." else "Custom lag thresholds applied & rescanned."
          }
        runLagScan(includeNetworkProbe = false)
      }.onFailure { err ->
        _actionBanner.value = err.message
      }
    }
  }

  fun saveCurrentLagReport(gamePackageName: String = "") {
    val report = _currentLagReport.value ?: return
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        repository.insertLagReport(
          LagReportEntity(
            timestampMs = report.timestampMs,
            overallStatus = report.overallStatus.label,
            suspectedIssue = report.mainSuspectedIssue,
            severityLabel = report.severityLabel,
            confidencePercent = report.confidencePercent,
            evidenceSummary =
              report.findings.joinToString("\n") { "[${it.status.label}] ${it.title}: ${it.evidence}" },
            recommendation = report.recommendationSummary,
            gamePackageName = gamePackageName,
            ramFreeMb = report.ramFreeMb,
            batteryTempC = report.batteryTempC,
            thermalStatus = report.thermalStatusCode,
            storageFreeBytes = report.storageFreeBytes,
            networkLatencyMs = report.networkPingMs,
            networkType = report.networkType,
          )
        )
      }.onSuccess {
        _actionBanner.value =
          if (isIndo) "Laporan Lag Detective disimpan ke Riwayat Diagnostik."
          else "Lag Detective report saved to Diagnostic History."
      }.onFailure { err ->
        _actionBanner.value =
          if (isIndo) "Gagal menyimpan laporan lag: ${err.message ?: "Error"}"
          else "Failed to save lag report: ${err.message ?: "Error"}"
      }
    }
  }

  fun formatLagReportShareText(): String {
    val report = _currentLagReport.value ?: return ""
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    return lagEngine.formatShareReport(report, isIndo)
  }

  fun deleteLagReport(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteLagReport(id) }
  }

  // Crash Analyzer
  fun analyzeGameExit(
    packageName: String,
    appName: String,
    recentSession: GameSessionEntity?,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      runCatching {
        val snap = telemetryMonitor.readSnapshot()
        crashEngine.analyzeGameExit(
          packageName = packageName,
          appName = appName,
          telemetry = snap,
          recentSession = recentSession,
          isIndo = isIndo,
        )
      }.onSuccess { base ->
        _currentCrashAnalysis.value = base.copy(importedLogSummary = _importedLogSummary.value)
      }.onFailure { err ->
        _actionBanner.value =
          if (isIndo) "Gagal menganalisis sesi: ${err.message ?: "Error"}"
          else "Failed to analyze exit: ${err.message ?: "Error"}"
      }
    }
  }

  fun importDiagnosticLog(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      val summary = crashEngine.parseImportedDiagnosticLog(uri, isIndo)
      _importedLogSummary.value = summary
      _currentCrashAnalysis.value = _currentCrashAnalysis.value?.copy(importedLogSummary = summary)
      _actionBanner.value =
        if (isIndo) "File log diagnostik dipindai & disensor secara lokal."
        else "Diagnostic log scanned & redacted locally."
    }
  }

  fun clearImportedLog() {
    _importedLogSummary.value = null
    _currentCrashAnalysis.value = _currentCrashAnalysis.value?.copy(importedLogSummary = null)
  }

  fun formatCrashReportShareText(): String {
    val analysis = _currentCrashAnalysis.value ?: return ""
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    return buildString {
      appendLine(if (isIndo) "=== LAPORAN DRX CRASH ANALYZER ===" else "=== DRX CRASH ANALYZER REPORT ===")
      appendLine("Game: ${analysis.gameName} (${analysis.gamePackageName} v${analysis.gameVersion})")
      appendLine("Classification: ${if (isIndo) analysis.exitType.labelId else analysis.exitType.labelEn}")
      appendLine("Window: ${fmt.format(Date(analysis.sessionStartMs))} -> ${fmt.format(Date(analysis.sessionEndMs))}")
      appendLine("Telemetry: ${analysis.lastPerformanceSummary}")
      appendLine("Storage Free: ${TimeAndSizeFormatters.formatBytesAuto(analysis.availableStorageBytes)}")
      appendLine()
      appendLine(if (isIndo) "Hasil Diagnosis:" else "Diagnosis:")
      appendLine(analysis.diagnosticResult)
      if (!analysis.importedLogSummary.isNullOrBlank()) {
        appendLine()
        appendLine(if (isIndo) "Ringkasan Log (Tersensor):" else "Imported Log Summary (Redacted):")
        appendLine(analysis.importedLogSummary)
      }
      if (analysis.preventionTips.isNotEmpty()) {
        appendLine()
        appendLine(if (isIndo) "Saran Pencegahan:" else "Prevention Tips:")
        analysis.preventionTips.forEach { appendLine("• $it") }
      }
    }.trim()
  }

  fun saveCurrentCrashReport() {
    val analysis = _currentCrashAnalysis.value ?: return
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        repository.insertCrashReport(
          CrashReportEntity(
            gamePackageName = analysis.gamePackageName,
            gameName = analysis.gameName,
            gameVersion = analysis.gameVersion,
            exitClassification = analysis.exitType.labelEn,
            sessionStartMs = analysis.sessionStartMs,
            sessionEndMs = analysis.sessionEndMs,
            ramFreeMb = analysis.deviceRamFreeMb,
            ramTotalMb = analysis.deviceRamTotalMb,
            storageFreeBytes = analysis.availableStorageBytes,
            batteryLevelPercent = analysis.batteryLevelPercent,
            batteryTempC = analysis.batteryTempC,
            networkStatus = analysis.networkStatus,
            lastPerformanceSummary = analysis.lastPerformanceSummary,
            diagnosticResult = analysis.diagnosticResult,
            preventionTips = analysis.preventionTips.joinToString("\n"),
            importedLogSummary = analysis.importedLogSummary.orEmpty(),
          )
        )
      }.onSuccess {
        _actionBanner.value =
          if (isIndo) "Laporan Crash Analyzer disimpan ke Riwayat."
          else "Crash Analyzer report saved to History."
      }.onFailure { err ->
        _actionBanner.value =
          if (isIndo) "Gagal menyimpan laporan crash: ${err.message ?: "Error"}"
          else "Failed to save crash report: ${err.message ?: "Error"}"
      }
    }
  }

  fun deleteCrashReport(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteCrashReport(id) }
  }

  // Gaming Health Score
  fun runHealthCheck(isFullDiagnostic: Boolean) {
    if (_isRunningHealthCheck.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isRunningHealthCheck.value = true
      try {
        val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
        val snap = telemetryMonitor.readSnapshot()
        val netDiag =
          if (isFullDiagnostic && snap.networkSnapshot.isConnected) {
            runCatching {
              networkManager.runFullDiagnostics(
                host = "1.1.1.1",
                probeCount = 4,
                includeSpeedTest = false,
                networkType = snap.networkSnapshot.transportType,
              )
            }.getOrNull()
          } else {
            null
          }
        val report =
          healthEngine.evaluateHealth(
            telemetry = snap,
            networkDiag = netDiag,
            isFullDiagnostic = isFullDiagnostic,
            isIndo = isIndo,
          )
        withContext(Dispatchers.Main) {
          _currentHealthReport.value = report
        }
      } finally {
        withContext(Dispatchers.Main) {
          _isRunningHealthCheck.value = false
        }
      }
    }
  }

  fun formatHealthReportShareText(): String {
    val report = _currentHealthReport.value ?: return ""
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val overall = report.overallScoreOrNull?.let { "$it / 100" } ?: "N/A"
    return buildString {
      appendLine(if (isIndo) "=== SKOR KESEHATAN GAMING DRX ===" else "=== DRX GAMING HEALTH REPORT ===")
      appendLine("Time: ${fmt.format(Date(report.timestampMs))}")
      appendLine("Mode: ${if (report.isFullDiagnostic) "Full Diagnostic" else "Quick Check"}")
      appendLine("Overall: ${report.readinessTitle} ($overall)")
      appendLine(report.readinessDetail)
      appendLine()
      appendLine(if (isIndo) "Kategori:" else "Categories:")
      report.categories.forEach { c ->
        val scoreStr = c.scoreOrNull?.let { "$it/100" } ?: "Not Available"
        appendLine("• ${c.title}: $scoreStr [${c.statusLabel}] — ${c.detailText}")
      }
      if (report.recommendations.isNotEmpty()) {
        appendLine()
        appendLine(if (isIndo) "Rekomendasi:" else "Recommendations:")
        report.recommendations.forEach { appendLine("• $it") }
      }
    }.trim()
  }

  fun saveCurrentHealthCheck() {
    val report = _currentHealthReport.value ?: return
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        repository.insertHealthCheck(
          HealthCheckEntity(
            timestampMs = report.timestampMs,
            isFullDiagnostic = report.isFullDiagnostic,
            overallScoreOrNull = report.overallScoreOrNull,
            readinessTitle = report.readinessTitle,
            categorySummary =
              report.categories.joinToString("\n") {
                "${it.title}: ${it.scoreOrNull?.toString() ?: "N/A"} (${it.statusLabel}) — ${it.detailText}"
              },
            recommendations = report.recommendations.joinToString("\n"),
          )
        )
      }.onSuccess {
        _actionBanner.value =
          if (isIndo) "Skor Kesehatan Gaming disimpan ke Riwayat."
          else "Gaming Health Score saved to History."
      }.onFailure { err ->
        _actionBanner.value =
          if (isIndo) "Gagal menyimpan skor kesehatan: ${err.message ?: "Error"}"
          else "Failed to save health check: ${err.message ?: "Error"}"
      }
    }
  }

  fun deleteHealthCheck(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteHealthCheck(id) }
  }

  fun deleteSessionReport(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteSessionReport(id) }
  }

  // Stability Watch
  fun runStabilityCheck(saveWarnings: Boolean = false) {
    if (_isRunningStabilityWatch.value) return
    viewModelScope.launch(Dispatchers.IO) {
      _isRunningStabilityWatch.value = true
      try {
        val currentPrefs = prefs.prefsFlow.first()
        val isIndo = currentPrefs.language == LanguageMode.INDONESIAN
        val snap = telemetryMonitor.readSnapshot()
        val crashes = repository.crashReports.first()
        val calibrated =
          lagEngine.calibrateThresholdConfig(
            telemetry = snap,
            customRamWarningMb = currentPrefs.lagRamWarningMb,
            customThermalC = currentPrefs.lagThermalWarningC,
            customPingMs = currentPrefs.lagPingWarningMs,
            customStorageMb = currentPrefs.lagStorageWarningMb,
          )
        val assessment =
          StabilityWatchEngine.evaluate(
            telemetry = snap,
            recentCrashes = crashes,
            ramWarningFreeMb = calibrated.ramWarningFreeMb,
            thermalWarningC = calibrated.thermalWarningC,
            storageWarningFreeMb = calibrated.storageWarningFreeMb,
            isIndo = isIndo,
          )
        _stabilityAssessment.value = assessment
        if (saveWarnings && assessment.warnings.isNotEmpty()) {
          StabilityWatchEngine.toEntities(assessment).forEach { entity ->
            repository.insertStabilityWarning(entity)
          }
          _actionBanner.value =
            if (isIndo) "${assessment.warnings.size} peringatan stabilitas disimpan ke riwayat."
            else "${assessment.warnings.size} stability warning(s) saved to history."
        }
      } catch (t: Throwable) {
        _actionBanner.value = t.message
      } finally {
        _isRunningStabilityWatch.value = false
      }
    }
  }

  fun saveCurrentStabilityReport() {
    val assessment = _stabilityAssessment.value ?: return
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val entities = StabilityWatchEngine.toEntities(assessment)
        if (entities.isNotEmpty()) {
          entities.forEach { repository.insertStabilityWarning(it) }
        } else {
          repository.insertStabilityWarning(
            StabilityWarningEntity(
              timestampMs = assessment.timestampMs,
              categoryId = "STATUS_OK",
              severity = assessment.overallSeverity.name,
              title = if (isIndo) "Stabilitas Perangkat Normal" else "Device Stability Normal",
              subtitle = assessment.headline,
              explanation = assessment.summaryText,
              recommendation =
                if (isIndo) "Semua parameter perangkat keras berada dalam rentang aman."
                else "All hardware telemetry checks passed within normal gaming operating range.",
              metricEvidence =
                if (isIndo)
                  "RAM bebas ${assessment.ramAvailMb} MB • Suhu ${String.format(Locale.US, "%.1f", assessment.batteryTempC)}°C • Penyimpanan bebas ${com.example.system.TimeAndSizeFormatters.formatBytesAuto(assessment.storageFreeBytes)}"
                else
                  "RAM free ${assessment.ramAvailMb} MB • Temp ${String.format(Locale.US, "%.1f", assessment.batteryTempC)}°C • Storage free ${com.example.system.TimeAndSizeFormatters.formatBytesAuto(assessment.storageFreeBytes)}",
              ramAvailMb = assessment.ramAvailMb,
              batteryTempC = assessment.batteryTempC,
              thermalStatusCode = assessment.thermalStatusCode,
              networkSummary = assessment.networkSummary,
            )
          )
        }
      }.onSuccess {
        _actionBanner.value =
          if (isIndo) "Laporan Stability Watch disimpan ke riwayat."
          else "Stability Watch report saved to history."
      }.onFailure { err ->
        _actionBanner.value =
          if (isIndo) "Gagal menyimpan laporan stabilitas: ${err.message ?: "Error"}"
          else "Failed to save stability report: ${err.message ?: "Error"}"
      }
    }
  }

  fun deleteStabilityWarning(id: Long) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteStabilityWarning(id) }
  }

  fun clearStabilityWarnings() {
    viewModelScope.launch(Dispatchers.IO) { repository.clearStabilityWarnings() }
  }

  fun formatStabilityReportText(): String {
    val assessment = _stabilityAssessment.value ?: return ""
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    return StabilityWatchEngine.formatExportReport(assessment, stabilityWarnings.value, isIndo)
  }

  fun toggleFavoriteMedia(uriString: String) {
    viewModelScope.launch { prefs.toggleFavoriteMediaUri(uriString) }
  }

  fun setRecorderCountdownSec(sec: Int) {
    viewModelScope.launch { prefs.setRecorderCountdownSec(sec) }
  }

  // Media Gallery & SAF
  fun refreshGallery() {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        val items = DrxMediaStorageManager.loadGalleryItems(appContext)
        val summary = DrxMediaStorageManager.computeStorageSummary(appContext, items)
        _galleryItems.value = items
        _storageSummary.value = summary
        ScreenRecorderStateHolder.setRecentVideos(ScreenRecorderService.loadExistingRecordings(appContext))
      }
    }
  }

  fun deleteMediaItems(items: List<MediaGalleryItem>) {
    if (items.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      var deletedCount = 0
      var failedCount = 0
      items.forEach { item ->
        if (DrxMediaStorageManager.deleteMediaItem(appContext, item.uriString)) deletedCount++
        else failedCount++
      }
      val next = DrxMediaStorageManager.loadGalleryItems(appContext)
      _galleryItems.value = next
      _storageSummary.value = DrxMediaStorageManager.computeStorageSummary(appContext, next)
      ScreenRecorderStateHolder.setRecentVideos(ScreenRecorderService.loadExistingRecordings(appContext))
      _actionBanner.value =
        when {
          failedCount > 0 && deletedCount > 0 ->
            if (isIndo) "$deletedCount file dihapus; $failedCount file gagal (dibatasi izin MediaStore)."
            else "$deletedCount file(s) deleted; $failedCount blocked by MediaStore ownership."
          failedCount > 0 ->
            if (isIndo) "Gagal menghapus $failedCount file (dibatasi izin kepemilikan MediaStore)."
            else "Unable to delete $failedCount file(s) due to MediaStore ownership."
          else ->
            if (isIndo) "$deletedCount item media dihapus."
            else "$deletedCount media item(s) deleted."
        }
    }
  }

  fun renameMediaItem(item: MediaGalleryItem, newBaseName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      val ok = DrxMediaStorageManager.renameMediaItem(appContext, item, newBaseName)
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      _actionBanner.value =
        if (ok) {
          if (isIndo) "Nama media berhasil diperbarui."
          else "Media filename updated."
        } else {
          if (isIndo) "Gagal mengganti nama (dibatasi izin MediaStore untuk file eksternal)."
          else "Unable to rename item (MediaStore ownership restriction)."
        }
      refreshGallery()
    }
  }

  fun saveSafTreeUri(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      runCatching {
        appContext.contentResolver.takePersistableUriPermission(
          uri,
          Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
        )
      }
      prefs.setSafRootTreeUri(uri.toString())
      DrxMediaStorageManager.ensureSafSubfolders(appContext, uri.toString())
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      _actionBanner.value =
        if (isIndo) "Folder DRXGameBooster (Screenshot & ScreenRecorder) tersambung."
        else "DRXGameBooster folder (Screenshot & ScreenRecorder) linked."
    }
  }

  // Download Center
  fun refreshExistingApkExport() {
    viewModelScope.launch {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      _aabArtifactInfo.value = buildDownloadManager.buildAabInfoPlaceholder(isIndo)
      val existing = buildDownloadManager.inspectCachedVerifiedExport()
      if (existing != null) {
        _apkArtifactStatus.value = existing
        _buildPipelineState.value = BuildPipelineState.READY_TO_DOWNLOAD
        _buildStatusMessage.value =
          if (isIndo) "APK terverifikasi siap disimpan atau dibagikan."
          else "Verified APK export ready to save or share."
      }
    }
  }

  fun prepareDownloadPackage() {
    if (_buildPipelineState.value == BuildPipelineState.CHECKING_SOURCE ||
      _buildPipelineState.value == BuildPipelineState.BUILDING_APK ||
      _buildPipelineState.value == BuildPipelineState.VALIDATING ||
      _buildPipelineState.value == BuildPipelineState.REPLACING_OLD_BUILD
    ) {
      return
    }
    viewModelScope.launch {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      _aabArtifactInfo.value = buildDownloadManager.buildAabInfoPlaceholder(isIndo)
      val res =
        buildDownloadManager.prepareVerifiedApkExport { state, msg ->
          _buildPipelineState.value = state
          _buildStatusMessage.value = msg
        }
      res.onSuccess { artifact ->
        _apkArtifactStatus.value = artifact
      }.onFailure { err ->
        _buildPipelineState.value = BuildPipelineState.BUILD_FAILED
        _buildStatusMessage.value = err.message ?: "APK preparation failed"
      }
    }
  }

  fun exportApkToSafUri(destUri: Uri): Boolean {
    val path = _apkArtifactStatus.value?.exportFilePath ?: return false
    val ok = buildDownloadManager.copyExportedApkToUri(destUri, File(path))
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    _actionBanner.value =
      if (ok) {
        if (isIndo) "APK terverifikasi berhasil disimpan ke perangkat." else "Verified APK exported successfully."
      } else {
        if (isIndo) "Gagal menulis file APK ke lokasi tujuan." else "Failed to write APK file to destination."
      }
    return ok
  }

  fun buildShareApkIntent(): Intent? {
    val path = _apkArtifactStatus.value?.exportFilePath ?: return null
    return buildDownloadManager.buildShareApkIntent(File(path))
  }
}
