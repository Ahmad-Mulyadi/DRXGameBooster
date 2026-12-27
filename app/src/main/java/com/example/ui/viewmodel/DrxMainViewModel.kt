package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.ui.graphics.ImageBitmap
import com.example.data.remote.SocialLinks
import com.example.data.remote.SocialMetricsRepository
import com.example.data.remote.SocialPlatformStatus
import com.example.data.remote.SocialStatsState
import com.example.system.FloatingOverlayStatus
import com.example.system.FloatingOverlayStatusSnapshot
import com.example.system.FloatingOverlayStatusTracker
import java.io.File
import androidx.core.app.NotificationCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.db.AnnouncementHistoryEntity
import com.example.data.db.CrashReportEntity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.GameProfileAutomationEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.InfoLiveItemStateEntity
import com.example.data.db.PermissionAuditEntity
import com.example.data.db.PerformanceScanEntity
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.db.SessionReportEntity
import com.example.data.db.SessionTimelineEventEntity
import com.example.data.db.UninstallHistoryEntity
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.AnimationIntensity
import com.example.data.model.AppUsageSummary
import com.example.data.model.BackgroundActivityCandidate
import com.example.data.model.BoostReport
import com.example.data.model.CombinedGameStatistics
import com.example.data.model.DevicePerformanceState
import com.example.data.model.DrxThemePreset
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.FloatingAppShortcut
import com.example.data.model.FloatingPanelStyle
import com.example.data.model.FpsStabilityMode
import com.example.data.model.GameCategory
import com.example.data.model.GameHealthBadge
import com.example.data.model.GameHealthReportV2
import com.example.data.model.GameHealthScoreSummary
import com.example.data.model.GameModeCompatibilityInfo
import com.example.data.model.GameResourceReport
import com.example.data.model.GamingAssistantDigest
import com.example.data.model.GamingProfile
import com.example.data.model.HonestFpsSnapshot
import com.example.data.model.HudDisplayMode
import com.example.data.model.HudIconStyle
import com.example.data.model.GlobalGamingStatistics
import com.example.data.model.InstalledAppItem
import com.example.data.model.LanguageMode
import com.example.data.model.LaunchAnimationQuality
import com.example.data.model.MediaItemType
import com.example.data.model.OptimizationBeforeAfterReport
import com.example.data.model.PermissionStateItem
import com.example.data.model.PreGameCheckReport
import com.example.data.model.ProfileConfig
import com.example.data.model.QuickOverlayProfile
import com.example.data.model.SecurityAuditSnapshot
import com.example.data.model.SessionComparisonMetric
import com.example.data.model.SessionGuardAlert
import com.example.data.model.SessionGuardAlertType
import com.example.data.model.SessionGuardStatus
import com.example.data.model.SessionIntelligenceSummary
import com.example.data.model.SessionRecapSummary
import com.example.data.model.SessionTimelineEventType
import com.example.data.model.SmartAlertItem
import com.example.data.model.SmartPerformanceScanReport
import com.example.data.model.StatDisplayDensity
import com.example.data.model.SystemGameUsageSummary
import com.example.data.model.SystemTelemetry
import com.example.data.model.TextScalePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.DrxControlRemoteRepository
import com.example.data.remote.DrxControlSyncState
import com.example.data.remote.RemoteLatestUpdate
import com.example.system.AnnouncementNotifier
import com.example.system.AdaptiveRuntimeConfig
import com.example.system.AnnouncementSchedulePlanner
import com.example.system.AnnouncementScheduler
import com.example.system.AutoFpsBoostState
import com.example.system.AutoFpsBoosterCoordinator
import com.example.system.DrxImageUtils
import com.example.system.DrxMediaStorageManager
import com.example.system.DrxOtaConfig
import com.example.system.DrxPerformanceEngine
import com.example.system.DrxRemoteSyncWorker
import com.example.system.DrxSmartStartupEngine
import com.example.system.DrxStartupEngineState
import com.example.system.DrxUpdateManager
import com.example.system.FloatingSidebarService
import com.example.system.GameLaunchAutomationReceiver
import com.example.system.GameResourceReportEngine
import com.example.system.GameStatsCollector
import com.example.system.GamingAssistantEngine
import com.example.system.GamingFocusModeController
import com.example.system.GamingFocusUiState
import com.example.system.GamingHealthEngine
import com.example.system.OtaFetchErrorKind
import com.example.system.PreGameCheckEngine
import com.example.system.ScreenRecorderStateHolder
import com.example.system.SecurityAuditEngine
import com.example.system.SessionGuardEvaluator
import com.example.system.SessionIntelligenceEngine
import com.example.system.SmartFloatingSessionManager
import com.example.system.SmartFloatingSessionSnapshot
import com.example.system.SmartStorageInspectorEngine
import com.example.system.StartupDeviceProfile
import com.example.system.StartupExecutionHooks
import com.example.system.StartupStageId
import com.example.system.StartupStepStatus
import com.example.system.StartupUpdateCheckSnapshot
import com.example.system.FloatingStreakPetService
import com.example.system.StreakPetEngine
import com.example.system.StreakPetLifecycleCoordinator
import com.example.system.StreakPetPlaySessionTracker
import com.example.system.SystemTweaksManager
import com.example.system.TelemetryMonitor
import com.example.system.TimeAndSizeFormatters
import com.example.system.UpdateCheckWorker
import com.example.system.sanitizeFinite
import com.example.i18n.stringsFor
import com.example.ui.screens.GameLaunchState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PendingLaunchContext(
  val game: GameEntity,
  val gameProfile: GamingProfile,
  val automation: GameProfileAutomationEntity?,
  val config: ProfileConfig,
  val activityRef: WeakReference<Activity?>,
)

data class ActiveGameSession(
  val packageName: String,
  val gameName: String,
  val startedAtMs: Long,
  val profileUsed: GamingProfile,
  val batteryStartPercent: Int,
  val peakTempC: Float,
  val sessionId: String = "${packageName}_${startedAtMs}",
)

data class TelemetryHistory(
  val ramSamples: List<Float> = emptyList(),
  val cpuSamples: List<Float> = emptyList(),
  val batterySamples: List<Float> = emptyList(),
  val tempSamples: List<Float> = emptyList(),
  val networkQualitySamples: List<Float> = emptyList(),
  val fpsSamples: List<Float> = emptyList(),
)

data class DrxStartupStageState(
  val progress: Float = 0.10f,
  val stageTitleId: String = "Memuat konfigurasi & tema...",
  val stageTitleEn: String = "Loading configuration & theme...",
  val isLocalReady: Boolean = false,
)

enum class UninstallFeedbackStatus {
  SUCCESS_ARCHIVED,
  CANCELLED_STILL_INSTALLED,
  FAILED_LAUNCH,
}

data class UninstallFeedbackBanner(
  val packageName: String,
  val appName: String,
  val status: UninstallFeedbackStatus,
  val detail: String,
  val timestampMs: Long = System.currentTimeMillis(),
)

class DrxMainViewModel(application: Application) : AndroidViewModel(application) {

  private val appContext = application.applicationContext
  private val database = DrxDatabase.getInstance(appContext)
  val repository = DrxRepository(database)
  val prefs = DrxPreferences(appContext)
  val telemetryMonitor = TelemetryMonitor(appContext)
  val tweaksManager = SystemTweaksManager(appContext)
  val gameStatsCollector = GameStatsCollector(appContext, tweaksManager)
  val socialRepository = SocialMetricsRepository(appContext)
  val announcementScheduler = AnnouncementScheduler(appContext)
  @Volatile private var isHostInForeground: Boolean = false

  val userPrefs: StateFlow<DrxUserPrefs> =
    prefs.prefsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, DrxUserPrefs())

  val games: StateFlow<List<GameEntity>> =
    repository.installedGames.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val archivedGames: StateFlow<List<GameEntity>> =
    repository.archivedGames.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val allTrackedGames: StateFlow<List<GameEntity>> =
    repository.allGames.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val allSessions: StateFlow<List<GameSessionEntity>> =
    repository.allSessions.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val recentSessions: StateFlow<List<GameSessionEntity>> =
    repository.recentSessions.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val announcementHistory: StateFlow<List<AnnouncementHistoryEntity>> =
    repository.announcementHistory.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val crashReports: StateFlow<List<CrashReportEntity>> =
    repository.crashReports.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val uninstallHistory: StateFlow<List<UninstallHistoryEntity>> =
    repository.uninstallHistory.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val adaptiveRuntimeConfig: StateFlow<AdaptiveRuntimeConfig> =
    userPrefs
      .map { pref -> DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(appContext, pref.adaptiveDeviceMode) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(appContext, AdaptiveDeviceMode.AUTO),
      )

  private val _uninstallFeedbackBanner = MutableStateFlow<UninstallFeedbackBanner?>(null)
  val uninstallFeedbackBanner: StateFlow<UninstallFeedbackBanner?> = _uninstallFeedbackBanner.asStateFlow()

  private val _pendingUninstallPackage = MutableStateFlow<String?>(null)

  private val _telemetry = MutableStateFlow(telemetryMonitor.readSnapshot())
  val telemetry: StateFlow<SystemTelemetry> = _telemetry.asStateFlow()

  private val _telemetryHistory = MutableStateFlow(TelemetryHistory())
  val telemetryHistory: StateFlow<TelemetryHistory> = _telemetryHistory.asStateFlow()

  private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
  val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

  private val _floatingShortcuts = MutableStateFlow<List<FloatingAppShortcut>>(emptyList())
  val floatingShortcuts: StateFlow<List<FloatingAppShortcut>> = _floatingShortcuts.asStateFlow()

  private val _isScanningGames = MutableStateFlow(false)
  val isScanningGames: StateFlow<Boolean> = _isScanningGames.asStateFlow()

  private val _isBoosting = MutableStateFlow(false)
  val isBoosting: StateFlow<Boolean> = _isBoosting.asStateFlow()

  private val _lastBoostReport = MutableStateFlow<BoostReport?>(null)
  val lastBoostReport: StateFlow<BoostReport?> = _lastBoostReport.asStateFlow()

  private val _activeSession = MutableStateFlow<ActiveGameSession?>(null)
  val activeSession: StateFlow<ActiveGameSession?> = _activeSession.asStateFlow()

  private val _launchState = MutableStateFlow<GameLaunchState?>(null)
  val launchState: StateFlow<GameLaunchState?> = _launchState.asStateFlow()

  private val _appUsageStats = MutableStateFlow<List<AppUsageSummary>>(emptyList())
  val appUsageStats: StateFlow<List<AppUsageSummary>> = _appUsageStats.asStateFlow()

  private val _permissionStates = MutableStateFlow(tweaksManager.getAllPermissionStates())
  val permissionStates: StateFlow<List<PermissionStateItem>> = _permissionStates.asStateFlow()

  private val _immersiveEnabled = MutableStateFlow(false)
  val immersiveEnabled: StateFlow<Boolean> = _immersiveEnabled.asStateFlow()

  private val _dndEnabled = MutableStateFlow(tweaksManager.isDndEnabled())
  val dndEnabled: StateFlow<Boolean> = _dndEnabled.asStateFlow()

  private val _autoRotateEnabled = MutableStateFlow(tweaksManager.isSystemAutoRotationEnabled())
  val autoRotateEnabled: StateFlow<Boolean> = _autoRotateEnabled.asStateFlow()

  private val _socialStats = MutableStateFlow<SocialStatsState>(SocialStatsState.Loading())
  val socialStats: StateFlow<SocialStatsState> = _socialStats.asStateFlow()

  val floatingOverlayStatus: StateFlow<FloatingOverlayStatusSnapshot> =
    FloatingOverlayStatusTracker.state

  val smartFloatingSession: StateFlow<SmartFloatingSessionSnapshot> =
    SmartFloatingSessionManager.state

  val autoFpsBoostState: StateFlow<AutoFpsBoostState> =
    AutoFpsBoosterCoordinator.state

  private val _isDeviceMonitoringActive = MutableStateFlow(true)
  val isDeviceMonitoringActive: StateFlow<Boolean> = _isDeviceMonitoringActive.asStateFlow()

  private val _systemGameUsageMap = MutableStateFlow<Map<String, SystemGameUsageSummary>>(emptyMap())
  val systemGameUsageMap: StateFlow<Map<String, SystemGameUsageSummary>> = _systemGameUsageMap.asStateFlow()

  val sessionTimelineEvents: StateFlow<List<SessionTimelineEventEntity>> =
    repository.sessionTimelineEvents.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val gameProfileAutomations: StateFlow<List<GameProfileAutomationEntity>> =
    repository.gameProfileAutomations.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  val sessionReports: StateFlow<List<SessionReportEntity>> =
    repository.sessionReports.stateIn(
      viewModelScope,
      SharingStarted.WhileSubscribed(5000),
      emptyList(),
    )

  private val _selectedGameStats = MutableStateFlow<CombinedGameStatistics?>(null)
  val selectedGameStats: StateFlow<CombinedGameStatistics?> = _selectedGameStats.asStateFlow()

  private val _preGameCheckReport = MutableStateFlow<PreGameCheckReport?>(null)
  val preGameCheckReport: StateFlow<PreGameCheckReport?> = _preGameCheckReport.asStateFlow()

  private val _pendingPreGameLaunch = MutableStateFlow<GameEntity?>(null)
  val pendingPreGameLaunch: StateFlow<GameEntity?> = _pendingPreGameLaunch.asStateFlow()

  private val _focusModeState = MutableStateFlow(GamingFocusUiState())
  val focusModeState: StateFlow<GamingFocusUiState> = _focusModeState.asStateFlow()

  private val _lastAutoAppliedProfileBanner = MutableStateFlow<String?>(null)
  val lastAutoAppliedProfileBanner: StateFlow<String?> = _lastAutoAppliedProfileBanner.asStateFlow()

  private val _boostAnimationVisible = MutableStateFlow(false)
  val boostAnimationVisible: StateFlow<Boolean> = _boostAnimationVisible.asStateFlow()

  private val _boostStageIndex = MutableStateFlow(0)
  val boostStageIndex: StateFlow<Int> = _boostStageIndex.asStateFlow()

  private val _boostReadyToPlay = MutableStateFlow(false)
  val boostReadyToPlay: StateFlow<Boolean> = _boostReadyToPlay.asStateFlow()

  private val _latestSessionRecap = MutableStateFlow<SessionRecapSummary?>(null)
  val latestSessionRecap: StateFlow<SessionRecapSummary?> = _latestSessionRecap.asStateFlow()

  private val _sessionGuardAlert = MutableStateFlow<SessionGuardAlert?>(null)
  val sessionGuardAlert: StateFlow<SessionGuardAlert?> = _sessionGuardAlert.asStateFlow()

  // v1.35.0 Gaming Assistant, Security & Privacy Center, and DRX Live Announcement Control
  private val _gamingAssistantDigest = MutableStateFlow<GamingAssistantDigest?>(null)
  val gamingAssistantDigest: StateFlow<GamingAssistantDigest?> = _gamingAssistantDigest.asStateFlow()

  private val _securityAudit = MutableStateFlow<SecurityAuditSnapshot?>(null)
  val securityAudit: StateFlow<SecurityAuditSnapshot?> = _securityAudit.asStateFlow()

  val permissionAuditLogs: StateFlow<List<PermissionAuditEntity>> =
    repository.permissionAuditLogs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val remoteAnnouncements: StateFlow<List<RemoteAnnouncementEntity>> =
    repository.remoteAnnouncements.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val infoLiveStates: StateFlow<List<InfoLiveItemStateEntity>> =
    repository.infoLiveStates.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _controlSyncState = MutableStateFlow(DrxControlSyncState.UNCONFIGURED)
  val controlSyncState: StateFlow<DrxControlSyncState> = _controlSyncState.asStateFlow()

  private val _controlSyncMessage = MutableStateFlow("")
  val controlSyncMessage: StateFlow<String> = _controlSyncMessage.asStateFlow()

  private val _activePopupAnnouncement = MutableStateFlow<RemoteAnnouncementEntity?>(null)
  val activePopupAnnouncement: StateFlow<RemoteAnnouncementEntity?> = _activePopupAnnouncement.asStateFlow()

  private val _latestRemoteUpdate = MutableStateFlow<RemoteLatestUpdate?>(null)
  val latestRemoteUpdate: StateFlow<RemoteLatestUpdate?> = _latestRemoteUpdate.asStateFlow()

  private val _maintenanceDismissedThisSession = MutableStateFlow(false)
  val maintenanceDismissedThisSession: StateFlow<Boolean> = _maintenanceDismissedThisSession.asStateFlow()

  private val _startupStageState = MutableStateFlow(DrxStartupStageState())
  val startupStageState: StateFlow<DrxStartupStageState> = _startupStageState.asStateFlow()

  private val smartStartupEngine =
    DrxSmartStartupEngine(
      ioDispatcher = Dispatchers.IO,
      logDirProvider = { File(appContext.filesDir, "logs") },
    )
  val startupEngineState: StateFlow<DrxStartupEngineState> = smartStartupEngine.state
  private var startupEngineJob: Job? = null

  private var focusTimerJob: Job? = null
  private var launchPrepJob: Job? = null
  private var launchCommitJob: Job? = null
  @Volatile private var pendingLaunchContext: PendingLaunchContext? = null
  @Volatile private var lastTimelineTempC: Float = 0f
  @Volatile private var lastTimelineBatteryPct: Int = -1
  @Volatile private var lastTimelineNetStatus: String = ""
  @Volatile private var lastTimelineThermalWarnAtMs: Long = 0L
  @Volatile private var lastTimelineMemoryWarnAtMs: Long = 0L
  @Volatile private var lastTimelineFpsDropAtMs: Long = 0L
  @Volatile private var wasRecordingActive: Boolean = false
  @Volatile private var lastAutoAppliedForegroundPkg: String? = null
  @Volatile private var lastDetectedForegroundPkg: String? = null
  @Volatile private var lastDirectGameHudTriggerPkg: String? = null
  private val dismissedSessionGuardTypes = mutableSetOf<SessionGuardAlertType>()
  @Volatile private var sessionGuardBreakSnoozeUntilMs: Long = 0L
  @Volatile private var lastEvaluatedGuardSessionId: String? = null

  val devicePerformanceState: StateFlow<DevicePerformanceState> =
    combine(_isDeviceMonitoringActive, _telemetry, _activeSession) { monActive, snap, session ->
      when {
        !monActive -> DevicePerformanceState.DEVICE_IDLE
        snap.thermalStatusCode >= 2 || snap.batteryInfo.temperatureC >= 41.5f ->
          DevicePerformanceState.THERMAL_WARNING
        session != null -> DevicePerformanceState.MONITORING
        snap.cpuInfo.isUsageRestricted -> DevicePerformanceState.LIMITED_MONITORING
        else -> DevicePerformanceState.READY
      }
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = DevicePerformanceState.READY,
    )

  val globalStats: StateFlow<GlobalGamingStatistics> =
    combine(
      games,
      allSessions,
      _systemGameUsageMap,
      _installedApps,
      userPrefs,
    ) { gameList, sessionList, usageMap, apps, pref ->
      val installedPkgs = apps.map { it.packageName }.toSet()
      GameStatsCollector.computeGlobalStats(
        games = gameList,
        allSessions = sessionList,
        systemUsageByPkg = usageMap,
        hasUsagePermission = tweaksManager.hasUsageStatsPermission(),
        installedPackages = installedPkgs,
        nowMs = System.currentTimeMillis(),
        isIndo = pref.language == LanguageMode.INDONESIAN,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue =
        GlobalGamingStatistics(
          totalTrackedGames = 0,
          installedTrackedGames = 0,
          totalPlaytimeMs = 0L,
          mostPlayedByTimeName = null,
          mostPlayedByTimePkg = null,
          mostPlayedByTimeMs = 0L,
          mostOpenedGameName = null,
          mostOpenedPkg = null,
          mostOpenedCount = 0,
          lastPlayedGameName = null,
          lastPlayedPkg = null,
          lastPlayedAtMs = null,
          totalSessionsCount = 0,
          averageSessionDurationMs = 0L,
          hasUsagePermission = false,
          usesEstimatedSystemUsage = false,
          weeklyChart = emptyList(),
          monthlyChart = emptyList(),
          rankedGames = emptyList(),
        ),
    )

  val notificationCountsByPackage: StateFlow<Map<String, Int>> =
    repository.gameNotifications
      .map { list -> list.groupingBy { it.packageName }.eachCount() }
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyMap())

  val sessionIntelligence: StateFlow<SessionIntelligenceSummary> =
    combine(games, allSessions, _systemGameUsageMap, userPrefs) { gameList, sessionList, usageMap, pref ->
      SessionIntelligenceEngine.computeSummary(
        games = gameList,
        sessions = sessionList,
        systemUsageByPkg = usageMap,
        isIndo = pref.language == LanguageMode.INDONESIAN,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = SessionIntelligenceSummary(),
    )

  private val _backgroundActivityCandidates = MutableStateFlow<List<BackgroundActivityCandidate>>(emptyList())
  val backgroundActivityCandidates: StateFlow<List<BackgroundActivityCandidate>> =
    _backgroundActivityCandidates.asStateFlow()

  val gameHealthScore: StateFlow<GameHealthScoreSummary> =
    combine(_telemetry, repository.recentNetworkTests, userPrefs) { tel, netTests, pref ->
      val recentWarnings = 0
      SessionIntelligenceEngine.computeHealthScore(
        telemetry = tel,
        recentWarningsCount = recentWarnings,
        latestNetworkTest = netTests.firstOrNull(),
        isIndo = pref.language == LanguageMode.INDONESIAN,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = GameHealthScoreSummary(
        score = 80,
        badge = GameHealthBadge.GOOD,
        breakdownSummary = "",
      ),
    )

  val performanceScans: StateFlow<List<PerformanceScanEntity>> =
    repository.performanceScans.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _latestScanReport = MutableStateFlow<SmartPerformanceScanReport?>(null)
  val latestScanReport: StateFlow<SmartPerformanceScanReport?> = _latestScanReport.asStateFlow()

  private val _latestOptimizationReport = MutableStateFlow<OptimizationBeforeAfterReport?>(null)
  val latestOptimizationReport: StateFlow<OptimizationBeforeAfterReport?> = _latestOptimizationReport.asStateFlow()

  private val _isOptimizingPerformance = MutableStateFlow(false)
  val isOptimizingPerformance: StateFlow<Boolean> = _isOptimizingPerformance.asStateFlow()

  private val _gameModeCompatInfo = MutableStateFlow<GameModeCompatibilityInfo?>(null)
  val gameModeCompatInfo: StateFlow<GameModeCompatibilityInfo?> = _gameModeCompatInfo.asStateFlow()

  val honestFpsSnapshot: StateFlow<HonestFpsSnapshot> =
    combine(_telemetry, userPrefs) { tel, pref ->
      DrxPerformanceEngine.evaluateHonestFps(tel, pref.language == LanguageMode.INDONESIAN)
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = DrxPerformanceEngine.evaluateHonestFps(_telemetry.value, false),
    )

  val smartAlerts: StateFlow<List<SmartAlertItem>> =
    combine(_telemetry, userPrefs) { tel, pref ->
      DrxPerformanceEngine.buildSmartAlerts(
        telemetry = tel,
        overlayGranted = tweaksManager.canDrawOverlays(),
        hasUsageAccess = tweaksManager.hasUsageStatsPermission(),
        isIndo = pref.language == LanguageMode.INDONESIAN,
      )
    }.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  private val streakPetScreenReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> {
            StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = false)
            StreakPetLifecycleCoordinator.onScreenStateChanged(appContext, screenOn = false)
          }
          Intent.ACTION_SCREEN_ON,
          Intent.ACTION_USER_PRESENT -> {
            StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = true)
            StreakPetLifecycleCoordinator.onScreenStateChanged(appContext, screenOn = true)
          }
        }
      }
    }

  init {
    observeStartupProgressBridge()
    telemetryMonitor.startFpsMonitoring()
    observePersistedMonitoringState()
    startTelemetryLoop()
    observeRecorderTimelineEvents()
    runCatching {
      val screenFilter =
        IntentFilter().apply {
          addAction(Intent.ACTION_SCREEN_OFF)
          addAction(Intent.ACTION_SCREEN_ON)
          addAction(Intent.ACTION_USER_PRESENT)
        }
      ContextCompat.registerReceiver(appContext, streakPetScreenReceiver, screenFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }
  }

  private fun observeStartupProgressBridge() {
    viewModelScope.launch {
      smartStartupEngine.state.collect { engine ->
        _startupStageState.value =
          DrxStartupStageState(
            progress = engine.progress,
            stageTitleId = "${engine.currentStageTitleId} • ${engine.currentItemLabelId}",
            stageTitleEn = "${engine.currentStageTitleEn} • ${engine.currentItemLabelEn}",
            isLocalReady = engine.isMandatoryReady,
          )
      }
    }
  }

  fun startStartupEngineIfNeeded(
    updateViewModel: DrxUpdateViewModel? = null,
    toolsViewModel: DrxToolsViewModel? = null,
    notificationsViewModel: DrxNotificationsViewModel? = null,
  ) {
    val cur = smartStartupEngine.state.value
    if (cur.hasDismissedToDashboard || cur.isMandatoryReady || startupEngineJob?.isActive == true) {
      return
    }
    startupEngineJob =
      viewModelScope.launch(Dispatchers.IO) {
        val hooks = buildStartupHooks(updateViewModel, toolsViewModel, notificationsViewModel)
        smartStartupEngine.startIfNeeded(hooks)
      }
  }

  fun retryStartupEngine(
    updateViewModel: DrxUpdateViewModel? = null,
    toolsViewModel: DrxToolsViewModel? = null,
    notificationsViewModel: DrxNotificationsViewModel? = null,
  ) {
    startupEngineJob?.cancel()
    startupEngineJob =
      viewModelScope.launch(Dispatchers.IO) {
        val hooks = buildStartupHooks(updateViewModel, toolsViewModel, notificationsViewModel)
        smartStartupEngine.retryStartup(hooks)
      }
  }

  fun continueStartupDespiteTimeout() {
    smartStartupEngine.continueWithSafeFallback()
  }

  private fun buildStartupHooks(
    updateViewModel: DrxUpdateViewModel?,
    toolsViewModel: DrxToolsViewModel?,
    notificationsViewModel: DrxNotificationsViewModel?,
  ): StartupExecutionHooks {
    val localUpdateManager = updateViewModel?.updateManager ?: DrxUpdateManager(appContext)
    return StartupExecutionHooks(
            inspectDeviceProfile = { StartupDeviceProfile.inspect(appContext) },
            readInstalledPackageVersion = {
              localUpdateManager.getInstalledVersionName() to localUpdateManager.getInstalledVersionCode()
            },
            isInternetAvailable = {
              DrxControlRemoteRepository.isNetworkAvailable(appContext)
            },
            checkUpdateManifestAndCompare = {
              val installedName = localUpdateManager.getInstalledVersionName()
              val installedCode = localUpdateManager.getInstalledVersionCode()
              if (updateViewModel != null) {
                val ui = updateViewModel.awaitStartupUpdateCheck(timeoutMs = 3500L)
                StartupUpdateCheckSnapshot(
                  installedVersionName = installedName,
                  installedVersionCode = installedCode,
                  latestVersionName = ui.selectedManifest?.versionName,
                  latestVersionCode = ui.selectedManifest?.versionCode,
                  isOnline = !ui.isOffline,
                  pipelineState = ui.pipelineState,
                  policyState = ui.policyState,
                  hasValidUpdatePayload =
                    (ui.selectedManifest?.downloadUrl?.isNotBlank() == true) ||
                      (ui.stagedApkFile?.exists() == true),
                  errorKind = ui.errorKind,
                  errorDetail = ui.errorMessage,
                )
              } else {
                val online = DrxControlRemoteRepository.isNetworkAvailable(appContext)
                StartupUpdateCheckSnapshot(
                  installedVersionName = installedName,
                  installedVersionCode = installedCode,
                  latestVersionName = installedName,
                  latestVersionCode = installedCode,
                  isOnline = online,
                  pipelineState =
                    if (online) com.example.data.model.DrxUpdatePipelineState.UP_TO_DATE
                    else com.example.data.model.DrxUpdatePipelineState.OFFLINE,
                  policyState = com.example.data.model.UpdateOfferPolicyState.NONE,
                  hasValidUpdatePayload = false,
                  errorKind = if (online) OtaFetchErrorKind.NONE else OtaFetchErrorKind.OFFLINE,
                )
              }
            },
            reconcileStaleUpdateState = { installedVc ->
              updateViewModel?.reconcileInstalledVersionOnStartup()
                ?: run {
                  prefs.clearStaleUpdateStateIfMatched(installedVc, clearCachedManifest = false)
                  localUpdateManager.cleanupObsoleteLocalUpdates(installedVc)
                }
            },
            loadApplicationConfig = { profile ->
              val dbWritable = runCatching { database.openHelper.readableDatabase.isOpen }.getOrDefault(false)
              "Room v14 (${if (dbWritable) "open" else "init"}) • ${profile.tier.labelEn}"
            },
            loadUserPreferencesAndTheme = {
              val loaded = prefs.prefsFlow.first()
              "${loaded.themePreset.name} • ${loaded.language.name}"
            },
            loadGameDatabaseAndProfiles = { _ ->
              scanInstalledGamesInternal(autoSeed = true)
              val gameCount = repository.getAllGamesSnapshot().count { it.isInstalled && !it.isArchived }
              val profileCount = repository.getAllGameProfileAutomationsSnapshot().size
              "$gameCount games • $profileCount profiles"
            },
            loadNotificationData = {
              notificationsViewModel?.refreshNotificationAccess()
              val notifCount = repository.gameNotifications.first().size
              val remindersCount = repository.gameEventReminders.first().size
              "$notifCount alerts • $remindersCount reminders"
            },
            loadUpdateConfiguration = {
              UpdateCheckWorker.enqueuePeriodicCheck(appContext)
              DrxRemoteSyncWorker.enqueuePeriodic(appContext)
              runCatching { announcementScheduler.syncSchedule(forceReschedule = false) }
              runCatching { syncRemoteControlInternal(forcePopupCheck = true) }
              "OTA=${DrxOtaConfig.REPOSITORY_DISPLAY}"
            },
            loadLocalStorageAndSessions = { _ ->
              val sessionsCount = repository.allSessions.first().size
              refreshUsageStatsInternal()
              val cacheKb = ((appContext.cacheDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }) / 1024L).coerceAtLeast(0L)
              "$sessionsCount sessions • ${cacheKb}KB cache"
            },
            prepareMainDashboardAndNavigation = { profile ->
              val curPrefs = prefs.prefsFlow.first()
              val s = stringsFor(curPrefs.language)
              if (curPrefs.customWallpaperPath.isNotBlank() && profile.tier.enableHeavyWarmups) {
                runCatching {
                  DrxImageUtils.decodeSampledImageBitmap(
                    curPrefs.customWallpaperPath,
                    maxWidthPx = 720,
                    maxHeightPx = 1280,
                  )
                }
              }
              "${s.appName} • 5 tabs"
            },
            prepareGameLibraryInterface = { profile ->
              val limit = profile.tier.iconPreloadLimit
              val installedGamesList = repository.getAllGamesSnapshot().filter { it.isInstalled && !it.isArchived }
              var cachedIcons = 0
              if (limit > 0) {
                installedGamesList.take(limit).forEach { game ->
                  if (tweaksManager.loadAppIcon(game.packageName) != null) cachedIcons++
                }
              }
              "${installedGamesList.size} games • $cachedIcons icons cached"
            },
            prepareToolsSettingsProfileInterfaces = { _ ->
              refreshSystemStatesInternal(refreshUsage = false)
              refreshFloatingShortcutsInternal()
              val eqSize = toolsViewModel?.eqBands?.value?.size ?: 0
              "${_permissionStates.value.size} perms • ${eqSize} EQ bands"
            },
            prepareFloatingHudAndSidebar = { _ ->
              FloatingOverlayStatusTracker.refreshBatteryOptimization(appContext)
              val curPrefs = prefs.prefsFlow.first()
              if (
                curPrefs.floatingSidebarEnabled &&
                !curPrefs.floatingAutoGameControlEnabled &&
                tweaksManager.canDrawOverlays() &&
                !FloatingSidebarService.isRunning
              ) {
                withContext(Dispatchers.Main) { setFloatingSidebar(true) }
                StartupStepStatus.SUCCESS to "Persistent Always-On active"
              } else {
                StartupStepStatus.DEFERRED_ON_DEMAND to "On-demand lightweight ready"
              }
            },
            prepareUpdateCenterInterface = {
              val latest = com.example.data.model.DrxUpdateCatalog.latestVersion
              "Catalog v$latest ready"
            },
            initCpuRamBatteryFpsMonitoring = { _ ->
              val curPrefs = prefs.prefsFlow.first()
              if (curPrefs.deviceMonitoringActive) {
                telemetryMonitor.startFpsMonitoring()
              }
              val snap = telemetryMonitor.readSnapshot()
              _telemetry.value = snap
              val freeMb = snap.memoryInfo.availBytes / (1024L * 1024L)
              "${snap.uiFps.toInt()} UI FPS • ${freeMb}MB free"
            },
            initGameDetectionAndSessionTracker = {
              val hasUsage = tweaksManager.hasUsageStatsPermission()
              if (hasUsage) "UsageStats active" else "Manual/Intent detection ready"
            },
            initDiagnosticEngine = { profile ->
              refreshGamingAssistantInternal(null)
              refreshSecurityAuditInternal()
              refreshGameModeCompatibilityInternal(null)
              if (profile.tier.enableHeavyWarmups) {
                refreshBackgroundActivityDetectorInternal()
              }
              "Assistant, Security & GameMode ready"
            },
            initFocusModeAndNotifications = {
              val dnd = tweaksManager.isDndEnabled()
              if (dnd) "DND active • Focus ready" else "Focus standby"
            },
            initLazyMediaAndControlIsland = {
              val isRec = ScreenRecorderStateHolder.state.value.isRecording
              val msg = if (isRec) "Recording active" else "Screen Recorder & HUD deferred on-demand"
              StartupStepStatus.DEFERRED_ON_DEMAND to msg
            },
            initUpdateManagerFeature = {
              updateViewModel?.refreshInstallPermissionState()
              val canInstall = localUpdateManager.canRequestPackageInstalls()
              if (canInstall) "Installer permission granted" else "Installer standby"
            },
          )
  }

  fun markStartupTransitionComplete() {
    smartStartupEngine.markTransitionComplete()
  }

  private fun observePersistedMonitoringState() {
    viewModelScope.launch {
      try {
        prefs.prefsFlow
          .map { it.deviceMonitoringActive }
          .distinctUntilChanged()
          .collect { active ->
            _isDeviceMonitoringActive.value = active
            if (active) {
              telemetryMonitor.startFpsMonitoring()
            } else {
              telemetryMonitor.stopFpsMonitoring()
            }
          }
      } catch (_: Throwable) {
      }
    }
  }

  private fun syncPersistentFloatingOverlayOnStartup() {
    viewModelScope.launch {
      try {
        val p = prefs.prefsFlow.first()
        // Only auto-start on cold boot when user explicitly selected Manual Always-On mode
        if (
          p.floatingSidebarEnabled &&
          !p.floatingAutoGameControlEnabled &&
          tweaksManager.canDrawOverlays() &&
          !FloatingSidebarService.isRunning
        ) {
          setFloatingSidebar(true)
        }
      } catch (_: Throwable) {
      }
    }
  }

  private fun observeRecorderTimelineEvents() {
    viewModelScope.launch(Dispatchers.IO) {
      ScreenRecorderStateHolder.state.collect { rec ->
        val isRec = rec.isRecording
        if (isRec && !wasRecordingActive) {
          val active = _activeSession.value
          if (active != null) {
            val snap = _telemetry.value
            val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
            val safeTemp = snap.batteryInfo.temperatureC.sanitizeFinite(30f)
            val ramFreeMb = (snap.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
            val netSummary =
              if (snap.networkSnapshot.isConnected) "${snap.networkSnapshot.transportType} (${snap.networkSnapshot.networkSubType})"
              else "Offline"
            runCatching {
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = active.sessionId,
                  gamePackageName = active.packageName,
                  gameName = active.gameName,
                  eventType = SessionTimelineEventType.RECORDING_STARTED.code,
                  title = if (isIndo) "Rekaman Layar Dimulai" else "Screen Recording Started",
                  detail = "${rec.resolutionPreset}p • ${rec.targetFps} FPS",
                  timestampMs = System.currentTimeMillis(),
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
          }
        }
        wasRecordingActive = isRec
      }
    }
  }

  private fun startTelemetryLoop() {
    viewModelScope.launch(Dispatchers.IO) {
      while (isActive) {
        if (!_isDeviceMonitoringActive.value) {
          delay(500L)
          continue
        }
        try {
          val snap = telemetryMonitor.readSnapshot()
          _telemetry.value = snap

          val prevHist = _telemetryHistory.value
          val cpuVal =
            (snap.cpuInfo.usagePercent
              ?: snap.cpuInfo.currentFreqMhz?.let { cur ->
                val max = (snap.cpuInfo.maxFreqMhz ?: 2400).coerceAtLeast(1000)
                (cur.toFloat() / max.toFloat()) * 100f
              }
              ?: 0f).sanitizeFinite(0f)
          _telemetryHistory.value =
            TelemetryHistory(
              ramSamples = (prevHist.ramSamples + snap.memoryInfo.usedPercent.sanitizeFinite(0f)).takeLast(20),
              cpuSamples = (prevHist.cpuSamples + cpuVal).takeLast(20),
              batterySamples =
                (prevHist.batterySamples + snap.batteryInfo.levelPercent.toFloat()).takeLast(20),
              tempSamples = (prevHist.tempSamples + snap.batteryInfo.temperatureC.sanitizeFinite(30f)).takeLast(20),
              networkQualitySamples =
                (prevHist.networkQualitySamples + (snap.networkSnapshot.qualityLevel * 25f))
                  .takeLast(20),
              fpsSamples = (prevHist.fpsSamples + snap.uiFps.sanitizeFinite(60f)).takeLast(20),
            )

          val currentSession = _activeSession.value
          val safeTemp = snap.batteryInfo.temperatureC.sanitizeFinite(30f)
          val ramFreeMb = (snap.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
          val netSummary =
            if (snap.networkSnapshot.isConnected) "${snap.networkSnapshot.transportType} (${snap.networkSnapshot.networkSubType})"
            else "Offline"
          val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
          val nowMs = System.currentTimeMillis()

          if (currentSession != null) {
            if (safeTemp > currentSession.peakTempC) {
              _activeSession.value = currentSession.copy(peakTempC = safeTemp)
            }
            if (lastTimelineTempC > 0f && safeTemp - lastTimelineTempC >= 1.5f) {
              lastTimelineTempC = safeTemp
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.TEMP_INCREASED.code,
                  title = if (isIndo) "Suhu Meningkat" else "Temperature Increased",
                  detail = String.format(Locale.US, "%.1f°C", safeTemp),
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
            if ((safeTemp >= 41.0f || snap.thermalStatusCode >= 2) && (nowMs - lastTimelineThermalWarnAtMs >= 30_000L)) {
              lastTimelineThermalWarnAtMs = nowMs
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.THERMAL_WARNING.code,
                  title = if (isIndo) "Peringatan Thermal" else "Thermal Warning",
                  detail = String.format(Locale.US, "%.1f°C (Code %d)", safeTemp, snap.thermalStatusCode),
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
            if (lastTimelineBatteryPct > 0 && lastTimelineBatteryPct - snap.batteryInfo.levelPercent >= 1) {
              val dropped = lastTimelineBatteryPct - snap.batteryInfo.levelPercent
              lastTimelineBatteryPct = snap.batteryInfo.levelPercent
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.BATTERY_DROP.code,
                  title = if (isIndo) "Penurunan Baterai (-$dropped%)" else "Battery Drop (-$dropped%)",
                  detail = "${snap.batteryInfo.levelPercent}%",
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
            if (lastTimelineNetStatus.isNotEmpty() && lastTimelineNetStatus != netSummary) {
              lastTimelineNetStatus = netSummary
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.NETWORK_CHANGED.code,
                  title = if (isIndo) "Status Jaringan Berubah" else "Network Changed",
                  detail = netSummary,
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
            if ((snap.memoryInfo.lowMemory || snap.memoryInfo.usedPercent >= 88f) && (nowMs - lastTimelineMemoryWarnAtMs >= 30_000L)) {
              lastTimelineMemoryWarnAtMs = nowMs
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.MEMORY_PRESSURE.code,
                  title = if (isIndo) "Tekanan Memori RAM" else "RAM Memory Pressure",
                  detail = "${snap.memoryInfo.usedPercent.toInt()}% • ${ramFreeMb} MB free",
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
            if (snap.uiFps in 1f..45f && (nowMs - lastTimelineFpsDropAtMs >= 20_000L)) {
              lastTimelineFpsDropAtMs = nowMs
              repository.insertSessionTimelineEvent(
                SessionTimelineEventEntity(
                  sessionId = currentSession.sessionId,
                  gamePackageName = currentSession.packageName,
                  gameName = currentSession.gameName,
                  eventType = SessionTimelineEventType.FPS_DROP.code,
                  title = if (isIndo) "Penurunan UI FPS Terdeteksi" else "UI FPS Dip Detected",
                  detail = "${snap.uiFps.toInt()} FPS / ${snap.displayInfo.refreshRateHz.toInt()} Hz",
                  timestampMs = nowMs,
                  batteryPercent = snap.batteryInfo.levelPercent,
                  batteryTempC = safeTemp,
                  ramFreeMb = ramFreeMb,
                  ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
                  networkStatus = netSummary,
                  thermalStatusCode = snap.thermalStatusCode,
                )
              )
            }
          }

          refreshSessionGuardEvaluation(
            snap = snap,
            currentSession = _activeSession.value,
            currentPrefs = userPrefs.value,
            nowMs = nowMs,
          )

          if (AutoFpsBoosterCoordinator.state.value.isActive) {
            AutoFpsBoosterCoordinator.updateLiveMetrics(
              context = appContext,
              uiFps = snap.uiFps,
              displayHz = snap.displayInfo.refreshRateHz,
              batteryTempC = safeTemp,
              thermalStatusCode = snap.thermalStatusCode,
              isIndonesian = isIndo,
            )
          }

          // Foreground game detection for profile automation + Auto Game HUD + Auto FPS Booster
          if (tweaksManager.hasUsageStatsPermission()) {
            val fgPkg =
              tweaksManager.detectCurrentForegroundPackage(
                lookbackMs = 3_600_000L,
                previousForegroundPkg = lastDetectedForegroundPkg,
              )
            if (!fgPkg.isNullOrBlank()) {
              lastDetectedForegroundPkg = fgPkg
              if (fgPkg != appContext.packageName) {
                if (fgPkg != lastAutoAppliedForegroundPkg) {
                  val previousAppliedPkg = lastAutoAppliedForegroundPkg
                  if (!previousAppliedPkg.isNullOrBlank()) {
                    GameLaunchAutomationReceiver.dispatchGameExitedBroadcast(appContext, previousAppliedPkg)
                  }
                  val autoProfile = repository.getGameProfileAutomation(fgPkg)
                  if (autoProfile != null && autoProfile.enabled && autoProfile.autoApplyOnForeground) {
                    lastAutoAppliedForegroundPkg = fgPkg
                    applyGameProfileAutomation(autoProfile, activity = null)
                    GameLaunchAutomationReceiver.dispatchGameLaunchedBroadcast(
                      appContext,
                      fgPkg,
                      autoProfile.appName,
                    )
                  } else {
                    lastAutoAppliedForegroundPkg = null
                  }
                }
                val currentPrefsSnapshot = userPrefs.value
                val trackedPkgs = games.value.map { it.packageName }.toSet()
                val isGameInFg = tweaksManager.isGamePackage(fgPkg, trackedPkgs)
                val trackedPetSession = StreakPetPlaySessionTracker.currentSession()
                StreakPetPlaySessionTracker.onGameForegroundChanged(
                  inGameForeground = isGameInFg && trackedPetSession?.gamePackageName == fgPkg
                )
                StreakPetLifecycleCoordinator.onForegroundAppChanged(
                  context = appContext,
                  foregroundPackage = fgPkg,
                  isGame = isGameInFg,
                )
                if (isGameInFg) {
                  val matchedGame = games.value.firstOrNull { it.packageName == fgPkg }
                  if (matchedGame != null && fgPkg != lastAutoAppliedForegroundPkg) {
                    GameLaunchAutomationReceiver.dispatchGameLaunchedBroadcast(
                      appContext,
                      fgPkg,
                      matchedGame.appName,
                    )
                  }
                  if (currentPrefsSnapshot.autoFpsBoosterEnabled) {
                    AutoFpsBoosterCoordinator.activateForGame(
                      context = appContext,
                      game = matchedGame,
                      fallbackPackage = fgPkg,
                      fallbackName = matchedGame?.appName ?: fgPkg.substringAfterLast('.'),
                      activationSource = "FOREGROUND_DETECT",
                      systemTweaks = tweaksManager,
                      activity = null,
                      displayHz = snap.displayInfo.refreshRateHz,
                      uiFps = snap.uiFps,
                      thermalStatusCode = snap.thermalStatusCode,
                      batteryTempC = safeTemp,
                      globalEnabled = true,
                      isIndonesian = isIndo,
                    )
                  }
                  if (
                    currentPrefsSnapshot.floatingSidebarEnabled &&
                    currentPrefsSnapshot.floatingAutoGameControlEnabled &&
                    tweaksManager.canDrawOverlays()
                  ) {
                    val session = SmartFloatingSessionManager.current()
                    if (!FloatingSidebarService.isRunning || session.gamePackage != fgPkg || lastDirectGameHudTriggerPkg != fgPkg) {
                      lastDirectGameHudTriggerPkg = fgPkg
                      notifyGameForeground(fgPkg, matchedGame?.appName)
                    }
                  }
                } else {
                  lastDirectGameHudTriggerPkg = null
                  if (AutoFpsBoosterCoordinator.state.value.isActive) {
                    AutoFpsBoosterCoordinator.deactivateAndRestore(
                      context = appContext,
                      systemTweaks = tweaksManager,
                      activity = null,
                      globalEnabled = currentPrefsSnapshot.autoFpsBoosterEnabled,
                    )
                  }
                }
              } else {
                StreakPetPlaySessionTracker.onGameForegroundChanged(inGameForeground = false)
                if (isHostInForeground) {
                  StreakPetLifecycleCoordinator.onForegroundAppChanged(
                    context = appContext,
                    foregroundPackage = fgPkg,
                    isGame = false,
                  )
                }
                if (!lastAutoAppliedForegroundPkg.isNullOrBlank()) {
                  val exitingPkg = lastAutoAppliedForegroundPkg
                  lastAutoAppliedForegroundPkg = null
                  GameLaunchAutomationReceiver.dispatchGameExitedBroadcast(appContext, exitingPkg)
                }
              }
            }
          }
        } catch (_: Throwable) {
        }
        val adaptiveCfg = adaptiveRuntimeConfig.value
        val profileIntervalMs = userPrefs.value.quickOverlayProfile.pollingIntervalMs
        val pollMs =
          when (adaptiveCfg.effectiveMode) {
            AdaptiveDeviceMode.LOW_END -> maxOf(profileIntervalMs, adaptiveCfg.telemetryIntervalMs).coerceIn(1000L, 3000L)
            AdaptiveDeviceMode.HIGH_PERFORMANCE -> minOf(profileIntervalMs, 1000L).coerceAtLeast(750L)
            else -> profileIntervalMs.coerceIn(750L, 2500L)
          }
        delay(pollMs)
      }
    }
  }

  fun refreshSystemStates() {
    refreshSystemStatesInternal(refreshUsage = true)
  }

  private fun refreshSystemStatesInternal(refreshUsage: Boolean) {
    try {
      _permissionStates.value = tweaksManager.getAllPermissionStates()
      _dndEnabled.value = tweaksManager.isDndEnabled()
      _autoRotateEnabled.value = tweaksManager.isSystemAutoRotationEnabled()
      _telemetry.value = telemetryMonitor.readSnapshot()
      FloatingOverlayStatusTracker.refreshBatteryOptimization(appContext)
    } catch (_: Throwable) {
    }
    if (refreshUsage) {
      refreshUsageStats()
    }
  }

  fun refreshUsageStats() {
    viewModelScope.launch(Dispatchers.IO) {
      refreshUsageStatsInternal()
    }
  }

  private suspend fun refreshUsageStatsInternal() {
    try {
      _appUsageStats.value = tweaksManager.queryRecentAppUsage()
      val trackedPkgs =
        (games.value.map { it.packageName } + allSessions.value.map { it.gamePackageName }).toSet()
      if (trackedPkgs.isNotEmpty()) {
        _systemGameUsageMap.value = gameStatsCollector.queryBatchSystemUsage(trackedPkgs)
      }
    } catch (_: Throwable) {
    }
  }

  fun loadGameDetailStatistics(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val drxGame = repository.getAllGamesSnapshot().find { it.packageName == packageName }
          ?: games.value.find { it.packageName == packageName }
        val fallback = drxGame?.appName ?: packageName.substringAfterLast('.')
        val detail = gameStatsCollector.collectGameDetailInfo(packageName, fallback)
        val sysUsage = gameStatsCollector.querySystemGameUsage(packageName)
        val sessions = allSessions.value.filter { it.gamePackageName == packageName }
        val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
        val combined =
          GameStatsCollector.computeCombinedGameStats(
            gameInfo = detail,
            drxGame = drxGame,
            gameSessions = sessions,
            systemUsage = sysUsage,
            nowMs = System.currentTimeMillis(),
            isIndo = isIndo,
          )
        _selectedGameStats.value = combined
        _systemGameUsageMap.update { it + (packageName to sysUsage) }
      } catch (_: Throwable) {
      }
    }
  }

  fun setDeviceMonitoringActive(active: Boolean) {
    _isDeviceMonitoringActive.value = active
    if (active) {
      telemetryMonitor.startFpsMonitoring()
      _telemetry.value = telemetryMonitor.readSnapshot()
    } else {
      telemetryMonitor.stopFpsMonitoring()
    }
    viewModelScope.launch {
      prefs.setDeviceMonitoringActive(active)
      notifyFloatingStyleChanged()
    }
  }

  fun scanInstalledGames(autoSeed: Boolean = false) {
    viewModelScope.launch(Dispatchers.IO) {
      scanInstalledGamesInternal(autoSeed = autoSeed)
    }
  }

  private suspend fun scanInstalledGamesInternal(autoSeed: Boolean = false) {
    _isScanningGames.value = true
    try {
      val apps = tweaksManager.scanInstalledLauncherApps()
      _installedApps.value = apps
      val existingAll = repository.getAllGamesSnapshot()
      val existingByPkg = existingAll.associateBy { it.packageName }
      val installedPkgSet = apps.mapTo(HashSet()) { it.packageName }
      val nowMs = System.currentTimeMillis()

      for (app in apps) {
        val existing = existingByPkg[app.packageName]
        if (existing != null) {
          val (verName, verCode) = tweaksManager.getPackageVersionMeta(app.packageName)
          if (existing.isArchived || !existing.isInstalled) {
            repository.restoreReinstalledGame(
              packageName = app.packageName,
              appName = app.appName,
              versionName = verName,
              versionCode = verCode,
            )
          } else if (existing.lastKnownVersionCode != verCode || existing.firstDetectedAtMs == 0L) {
            repository.updateGameVersionMeta(
              packageName = app.packageName,
              versionName = verName,
              versionCode = verCode,
              firstDetectedAtMs = existing.addedAt.takeIf { it > 0L } ?: nowMs,
            )
          }
        }
      }

      if (apps.isNotEmpty()) {
        existingAll
          .filter {
            !it.isArchived &&
              it.isInstalled &&
              !installedPkgSet.contains(it.packageName) &&
              !tweaksManager.isPackageInstalled(it.packageName)
          }
          .forEach { missing ->
            repository.markGameUninstalled(missing.packageName, nowMs)
            repository.insertUninstallHistory(
              UninstallHistoryEntity(
                packageName = missing.packageName,
                appName = missing.appName.ifBlank { missing.packageName.substringAfterLast('.') },
                versionName = missing.lastKnownVersionName,
                versionCode = missing.lastKnownVersionCode,
                totalPlayTimeMs = missing.totalPlayTimeMs,
                sessionCount = missing.playCount,
                notesSnapshot = missing.previousNotes,
                uninstalledAtMs = nowMs,
              )
            )
          }
      }

      if (autoSeed || games.value.isEmpty()) {
        val detectedGames =
          apps
            .filter { it.isLikelyGame && !existingByPkg.containsKey(it.packageName) }
            .map {
              val (verName, verCode) = tweaksManager.getPackageVersionMeta(it.packageName)
              GameEntity(
                packageName = it.packageName,
                appName = it.appName,
                category = it.suggestedCategory.id,
                isInstalled = true,
                isArchived = false,
                firstDetectedAtMs = nowMs,
                lastKnownVersionName = verName,
                lastKnownVersionCode = verCode,
              )
            }
        if (detectedGames.isNotEmpty()) {
          repository.seedGamesIfAbsent(detectedGames)
        }
      }
      val pkgs = (games.value.map { it.packageName } + apps.filter { it.isLikelyGame }.map { it.packageName }).toSet()
      if (pkgs.isNotEmpty()) {
        _systemGameUsageMap.value = gameStatsCollector.queryBatchSystemUsage(pkgs)
      }
    } catch (_: Throwable) {
    } finally {
      _isScanningGames.value = false
    }
  }

  fun markPendingUninstallLaunch(packageName: String) {
    if (packageName.isNotBlank()) {
      _pendingUninstallPackage.value = packageName
    }
  }

  fun reportUninstallLaunchFailed(packageName: String, appName: String? = null) {
    if (_pendingUninstallPackage.value == packageName) {
      _pendingUninstallPackage.value = null
    }
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val resolvedName = appName?.takeIf { it.isNotBlank() } ?: games.value.find { it.packageName == packageName }?.appName ?: packageName
    _uninstallFeedbackBanner.value =
      UninstallFeedbackBanner(
        packageName = packageName,
        appName = resolvedName,
        status = UninstallFeedbackStatus.FAILED_LAUNCH,
        detail =
          if (isIndo) "Gagal membuka dialog uninstall sistem Android untuk $resolvedName."
          else "Unable to open Android system uninstall dialog for $resolvedName.",
      )
  }

  fun dismissUninstallFeedbackBanner() {
    _uninstallFeedbackBanner.value = null
  }

  fun deleteUninstallHistoryEntry(id: Long) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.deleteUninstallHistory(id)
    }
  }

  fun reconcileInstalledPackages() {
    val pending = _pendingUninstallPackage.value
    if (!pending.isNullOrBlank()) {
      onGameUninstallReturned(pending)
    } else {
      scanInstalledGames(autoSeed = false)
    }
  }

  fun onGameUninstallReturned(packageName: String) {
    if (packageName.isBlank()) return
    if (_pendingUninstallPackage.value == packageName) {
      _pendingUninstallPackage.value = null
    }
    viewModelScope.launch(Dispatchers.IO) {
      val stillInstalled = tweaksManager.isPackageInstalled(packageName)
      val existingSnapshot = repository.getAllGamesSnapshot().find { it.packageName == packageName }
      val resolvedName = existingSnapshot?.appName?.takeIf { it.isNotBlank() } ?: packageName.substringAfterLast('.')
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN

      if (stillInstalled) {
        _uninstallFeedbackBanner.value =
          UninstallFeedbackBanner(
            packageName = packageName,
            appName = resolvedName,
            status = UninstallFeedbackStatus.CANCELLED_STILL_INSTALLED,
            detail =
              if (isIndo) "Uninstall $resolvedName dibatalkan atau aplikasi masih terpasang."
              else "Uninstall for $resolvedName was cancelled or the app is still installed.",
          )
      } else {
        val nowMs = System.currentTimeMillis()
        if (existingSnapshot != null && !existingSnapshot.isArchived) {
          repository.markGameUninstalled(packageName, nowMs)
          repository.insertUninstallHistory(
            UninstallHistoryEntity(
              packageName = packageName,
              appName = resolvedName,
              versionName = existingSnapshot.lastKnownVersionName,
              versionCode = existingSnapshot.lastKnownVersionCode,
              totalPlayTimeMs = existingSnapshot.totalPlayTimeMs,
              sessionCount = existingSnapshot.playCount,
              notesSnapshot = existingSnapshot.previousNotes,
              uninstalledAtMs = nowMs,
            )
          )
        } else if (existingSnapshot == null) {
          repository.insertUninstallHistory(
            UninstallHistoryEntity(
              packageName = packageName,
              appName = resolvedName,
              versionName = "",
              versionCode = 0L,
              totalPlayTimeMs = 0L,
              sessionCount = 0,
              notesSnapshot = "",
              uninstalledAtMs = nowMs,
            )
          )
        }
        if (_activeSession.value?.packageName == packageName) {
          stopAndSaveActiveSession()
        }
        _uninstallFeedbackBanner.value =
          UninstallFeedbackBanner(
            packageName = packageName,
            appName = resolvedName,
            status = UninstallFeedbackStatus.SUCCESS_ARCHIVED,
            detail =
              if (isIndo) "$resolvedName telah di-uninstall dan riwayat permainannya diarsipkan permanen."
              else "$resolvedName was uninstalled and its game history is preserved in archive.",
          )
      }
      scanInstalledGamesInternal(autoSeed = false)
      loadGameDetailStatistics(packageName)
    }
  }

  fun deleteArchivedGame(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteGame(packageName) }
  }

  fun updateGameNotes(packageName: String, notes: String) {
    viewModelScope.launch(Dispatchers.IO) { repository.updateGameNotes(packageName, notes) }
  }

  fun loadAppIcon(packageName: String): ImageBitmap? = tweaksManager.loadAppIcon(packageName)

  fun addGameManually(item: InstalledAppItem, category: GameCategory) {
    viewModelScope.launch(Dispatchers.IO) {
      val existing = repository.getAllGamesSnapshot().find { it.packageName == item.packageName }
      val (verName, verCode) = tweaksManager.getPackageVersionMeta(item.packageName)
      val nowMs = System.currentTimeMillis()
      if (existing != null) {
        repository.upsertGame(
          existing.copy(
            appName = item.appName,
            category = category.id,
            isInstalled = true,
            isArchived = false,
            uninstalledAtMs = 0L,
            firstDetectedAtMs = existing.firstDetectedAtMs.takeIf { it > 0L } ?: existing.addedAt.takeIf { it > 0L } ?: nowMs,
            lastKnownVersionName = verName.ifBlank { existing.lastKnownVersionName },
            lastKnownVersionCode = verCode.takeIf { it > 0L } ?: existing.lastKnownVersionCode,
          )
        )
      } else {
        repository.upsertGame(
          GameEntity(
            packageName = item.packageName,
            appName = item.appName,
            category = category.id,
            isInstalled = true,
            isArchived = false,
            firstDetectedAtMs = nowMs,
            lastKnownVersionName = verName,
            lastKnownVersionCode = verCode,
          )
        )
      }
    }
  }

  fun removeGame(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) { repository.deleteGame(packageName) }
  }

  fun toggleFavorite(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) { repository.toggleFavorite(packageName) }
  }

  fun updateGameProfile(packageName: String, profile: GamingProfile) {
    viewModelScope.launch(Dispatchers.IO) { repository.updateGameProfile(packageName, profile) }
  }

  fun updateGameCustomPerformanceProfile(
    packageName: String,
    profile: GamingProfile,
    targetFpsOverride: Int,
    autoFpsBoostEnabled: Boolean,
    customBoostTier: String,
    customBrightnessPercent: Int,
    customDndEnabled: Boolean,
    customImmersiveMode: Boolean,
    customPreferHighRefresh: Boolean,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateGameCustomPerformanceProfile(
        packageName = packageName,
        profileName = profile.id,
        targetFpsOverride = targetFpsOverride,
        autoFpsBoostEnabled = autoFpsBoostEnabled,
        customBoostTier = customBoostTier,
        customBrightnessPercent = customBrightnessPercent,
        customDndEnabled = customDndEnabled,
        customImmersiveMode = customImmersiveMode,
        customPreferHighRefresh = customPreferHighRefresh,
      )
      val currentBoost = AutoFpsBoosterCoordinator.state.value
      if (currentBoost.isActive && currentBoost.activePackageName == packageName) {
        val updatedGame = repository.getAllGamesSnapshot().find { it.packageName == packageName }
        val snap = _telemetry.value
        val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
        AutoFpsBoosterCoordinator.activateForGame(
          context = appContext,
          game = updatedGame,
          fallbackPackage = packageName,
          fallbackName = updatedGame?.appName ?: packageName,
          activationSource = currentBoost.activationSource.ifBlank { "DRX_LAUNCH" },
          systemTweaks = tweaksManager,
          activity = null,
          displayHz = snap.displayInfo.refreshRateHz,
          uiFps = snap.uiFps,
          thermalStatusCode = snap.thermalStatusCode,
          batteryTempC = snap.batteryInfo.temperatureC.sanitizeFinite(30f),
          globalEnabled = userPrefs.value.autoFpsBoosterEnabled,
          isIndonesian = isIndo,
        )
      }
    }
  }

  fun updateFullGameProfile(
    packageName: String,
    profile: GamingProfile,
    targetFpsOverride: Int,
    autoFpsBoostEnabled: Boolean,
    customBoostTier: String,
    customBrightnessPercent: Int,
    customDndEnabled: Boolean,
    customImmersiveMode: Boolean,
    customPreferHighRefresh: Boolean,
    customHudStyle: String,
    customVisibleStatsCsv: String,
    customHudAlpha: Float,
    customMonitoringIntensity: String,
    customNotificationsEnabled: Boolean,
    customShortcutPackagesCsv: String,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateGameFullCustomProfile(
        packageName = packageName,
        profileName = profile.id,
        targetFpsOverride = targetFpsOverride,
        autoFpsBoostEnabled = autoFpsBoostEnabled,
        customBoostTier = customBoostTier,
        customBrightnessPercent = customBrightnessPercent,
        customDndEnabled = customDndEnabled,
        customImmersiveMode = customImmersiveMode,
        customPreferHighRefresh = customPreferHighRefresh,
        customHudStyle = customHudStyle,
        customVisibleStatsCsv = customVisibleStatsCsv,
        customHudAlpha = customHudAlpha,
        customMonitoringIntensity = customMonitoringIntensity,
        customNotificationsEnabled = customNotificationsEnabled,
        customShortcutPackagesCsv = customShortcutPackagesCsv,
      )
      val currentBoost = AutoFpsBoosterCoordinator.state.value
      if (currentBoost.isActive && currentBoost.activePackageName == packageName) {
        val updatedGame = repository.getAllGamesSnapshot().find { it.packageName == packageName }
        val snap = _telemetry.value
        val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
        AutoFpsBoosterCoordinator.activateForGame(
          context = appContext,
          game = updatedGame,
          fallbackPackage = packageName,
          fallbackName = updatedGame?.appName ?: packageName,
          activationSource = currentBoost.activationSource.ifBlank { "DRX_LAUNCH" },
          systemTweaks = tweaksManager,
          activity = null,
          displayHz = snap.displayInfo.refreshRateHz,
          uiFps = snap.uiFps,
          thermalStatusCode = snap.thermalStatusCode,
          batteryTempC = snap.batteryInfo.temperatureC.sanitizeFinite(30f),
          globalEnabled = userPrefs.value.autoFpsBoosterEnabled,
          isIndonesian = isIndo,
        )
      }
    }
  }

  fun setAutoFpsBoosterEnabled(enabled: Boolean) {
    AutoFpsBoosterCoordinator.setGlobalEnabled(enabled)
    viewModelScope.launch {
      prefs.setAutoFpsBoosterEnabled(enabled)
      if (!enabled && AutoFpsBoosterCoordinator.state.value.isActive) {
        AutoFpsBoosterCoordinator.deactivateAndRestore(appContext, tweaksManager, null, false)
      }
    }
  }

  fun updateGameCategory(packageName: String, category: GameCategory) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.updateGameCategory(packageName, category.id)
    }
  }

  /**
   * Starts the Game Launch sequence:
   * User taps PLAY -> Cinematic DRX animation + real Android session prep -> Launches target game.
   */
  fun startGameLaunch(game: GameEntity, activity: Activity?) {
    launchPrepJob?.cancel()
    launchCommitJob?.cancel()
    pendingLaunchContext = null

    if (_activeSession.value != null) {
      stopAndSaveActiveSession()
    }

    val currentPrefs = userPrefs.value
    if (!currentPrefs.launchAnimationEnabled) {
      val prep = viewModelScope.launch { prepareGameSession(game, activity) }
      launchPrepJob = prep
      launchCommitJob =
        viewModelScope.launch {
          prep.join()
          executeActualGameLaunch(game)
        }
      return
    }

    val landscapePreferred = tweaksManager.isGameLandscapePreferred(game.packageName)
    _launchState.value =
      GameLaunchState.Launching(
        game = game,
        prepProgress = 0.1f,
        prepStageIndex = 0,
        isLandscapePreferred = landscapePreferred,
      )
    launchPrepJob =
      viewModelScope.launch {
        val startState = _launchState.value
        if (startState is GameLaunchState.Launching && startState.game.packageName == game.packageName) {
          _launchState.value = startState.copy(prepProgress = 0.35f, prepStageIndex = 1)
        }
        prepareGameSession(game, activity)
        val mid = _launchState.value
        if (mid is GameLaunchState.Launching && mid.game.packageName == game.packageName) {
          _launchState.value = mid.copy(prepProgress = 0.85f, prepStageIndex = 2)
        }
        delay(150L)
        val cur = _launchState.value
        if (cur is GameLaunchState.Launching && cur.game.packageName == game.packageName) {
          _launchState.value = cur.copy(prepProgress = 1.0f, prepStageIndex = 3)
        }
      }
  }

  private suspend fun prepareGameSession(game: GameEntity, activity: Activity?) {
    val currentPrefs = userPrefs.value
    val automation =
      withContext(Dispatchers.IO) { repository.getGameProfileAutomation(game.packageName) }
    val autoProfile =
      if (automation != null && automation.enabled) {
        GamingProfile.entries.find { it.id == automation.gamingProfileId }
      } else null
    val gameProfile =
      autoProfile ?: GamingProfile.entries.find { it.id == game.profileName } ?: currentPrefs.activeProfile
    val config = currentPrefs.resolveProfileConfig(gameProfile)
    val isIndo = currentPrefs.language == LanguageMode.INDONESIAN

    withContext(Dispatchers.IO) { SmartStorageInspectorEngine.clearDrxCache(appContext) }
    tweaksManager.performSmartBoost(telemetryMonitor, config, activity, isIndo)
    val snap = _telemetry.value
    if (currentPrefs.autoFpsBoosterEnabled) {
      AutoFpsBoosterCoordinator.activateForGame(
        context = appContext,
        game = game,
        fallbackPackage = game.packageName,
        fallbackName = game.appName,
        activationSource = "DRX_LAUNCH",
        systemTweaks = tweaksManager,
        activity = activity,
        displayHz = snap.displayInfo.refreshRateHz,
        uiFps = snap.uiFps,
        thermalStatusCode = snap.thermalStatusCode,
        batteryTempC = snap.batteryInfo.temperatureC.sanitizeFinite(30f),
        globalEnabled = true,
        isIndonesian = isIndo,
      )
    }
    prefs.recordBoost(System.currentTimeMillis())

    pendingLaunchContext =
      PendingLaunchContext(
        game = game,
        gameProfile = gameProfile,
        automation = automation,
        config = config,
        activityRef = WeakReference(activity),
      )
  }

  private suspend fun commitLaunchedSession(game: GameEntity) {
    val prepared = pendingLaunchContext?.takeIf { it.game.packageName == game.packageName }
    pendingLaunchContext = null

    val currentPrefs = userPrefs.value
    val gameProfile =
      prepared?.gameProfile
        ?: GamingProfile.entries.find { it.id == game.profileName }
        ?: currentPrefs.activeProfile
    val config = prepared?.config ?: currentPrefs.resolveProfileConfig(gameProfile)
    val automation = prepared?.automation
    val activity = prepared?.activityRef?.get()
    val isIndo = currentPrefs.language == LanguageMode.INDONESIAN

    if (automation != null && automation.enabled) {
      if (automation.autoRestoreOnExit && currentPrefs.autoRestoreProfileOnExit && currentPrefs.savedPreGameProfileId.isBlank()) {
        prefs.setSavedPreGameProfileId(currentPrefs.activeProfile.id)
      }
      applyGameProfileAutomation(automation, activity)
    } else if (config.autoFloatingSidebar && tweaksManager.canDrawOverlays()) {
      setFloatingSidebar(true, targetGamePackage = game.packageName, targetGameName = game.appName)
    }
    GameLaunchAutomationReceiver.dispatchGameLaunchedBroadcast(appContext, game.packageName, game.appName)

    val snap = _telemetry.value
    val nowMs = System.currentTimeMillis()
    val sessionId = "${game.packageName}_${nowMs}"
    val safeTemp = snap.batteryInfo.temperatureC.sanitizeFinite(30f)
    val ramFreeMb = (snap.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    val netSummary =
      if (snap.networkSnapshot.isConnected) "${snap.networkSnapshot.transportType} (${snap.networkSnapshot.networkSubType})"
      else "Offline"

    lastTimelineTempC = safeTemp
    lastTimelineBatteryPct = snap.batteryInfo.levelPercent
    lastTimelineNetStatus = netSummary
    lastTimelineThermalWarnAtMs = 0L
    lastTimelineMemoryWarnAtMs = 0L
    lastTimelineFpsDropAtMs = 0L

    dismissedSessionGuardTypes.clear()
    sessionGuardBreakSnoozeUntilMs = 0L
    lastEvaluatedGuardSessionId = sessionId

    _activeSession.value =
      ActiveGameSession(
        packageName = game.packageName,
        gameName = game.appName,
        startedAtMs = nowMs,
        profileUsed = gameProfile,
        batteryStartPercent = snap.batteryInfo.levelPercent,
        peakTempC = safeTemp,
        sessionId = sessionId,
      )
    _sessionGuardAlert.value = null

    StreakPetPlaySessionTracker.startDrxLaunchedSession(
      sessionId = sessionId,
      gamePackageName = game.packageName,
      gameName = game.appName,
      startedAtWallMs = nowMs,
    )
    StreakPetLifecycleCoordinator.onDrxGameLaunched(appContext, game.packageName)

    withContext(Dispatchers.IO) {
      runCatching {
        repository.insertSessionTimelineEvent(
          SessionTimelineEventEntity(
            sessionId = sessionId,
            gamePackageName = game.packageName,
            gameName = game.appName,
            eventType = SessionTimelineEventType.LAUNCHED.code,
            title = if (isIndo) "Game Diluncurkan" else "Game Launched",
            detail = "${game.appName} • ${gameProfile.name}",
            timestampMs = nowMs,
            batteryPercent = snap.batteryInfo.levelPercent,
            batteryTempC = safeTemp,
            ramFreeMb = ramFreeMb,
            ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
            networkStatus = netSummary,
            thermalStatusCode = snap.thermalStatusCode,
          )
        )
        if (_isDeviceMonitoringActive.value) {
          repository.insertSessionTimelineEvent(
            SessionTimelineEventEntity(
              sessionId = sessionId,
              gamePackageName = game.packageName,
              gameName = game.appName,
              eventType = SessionTimelineEventType.MONITORING_STARTED.code,
              title = if (isIndo) "Monitoring Sesi Aktif" else "Session Monitoring Started",
              detail = "${ramFreeMb} MB RAM free • ${String.format(Locale.US, "%.1f°C", safeTemp)}",
              timestampMs = nowMs + 10L,
              batteryPercent = snap.batteryInfo.levelPercent,
              batteryTempC = safeTemp,
              ramFreeMb = ramFreeMb,
              ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
              networkStatus = netSummary,
              thermalStatusCode = snap.thermalStatusCode,
            )
          )
        }
      }
    }
  }

  fun completePendingLaunch() {
    if (launchCommitJob?.isActive == true) return
    val state = _launchState.value as? GameLaunchState.Launching ?: return
    launchCommitJob =
      viewModelScope.launch {
        launchPrepJob?.join()
        val latest = _launchState.value as? GameLaunchState.Launching ?: return@launch
        if (latest.game.packageName == state.game.packageName) {
          executeActualGameLaunch(latest.game)
        }
      }
  }

  private suspend fun executeActualGameLaunch(game: GameEntity) {
    val launched = tweaksManager.launchApp(game.packageName)
    if (launched) {
      commitLaunchedSession(game)
      _launchState.value = null
    } else {
      pendingLaunchContext = null
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      val msg =
        if (isIndo) {
          "Paket '${game.packageName}' tidak dapat dibuka atau sudah dihapus."
        } else {
          "Package '${game.packageName}' could not be launched or was uninstalled."
        }
      _launchState.value = GameLaunchState.Failed(game = game, message = msg)
    }
  }

  fun dismissLaunchError() {
    launchPrepJob?.cancel()
    launchCommitJob?.cancel()
    pendingLaunchContext = null
    _launchState.value = null
  }

  fun stopAndSaveActiveSession() {
    val active = _activeSession.value ?: return
    _activeSession.value = null
    _sessionGuardAlert.value = null
    dismissedSessionGuardTypes.clear()
    sessionGuardBreakSnoozeUntilMs = 0L
    lastEvaluatedGuardSessionId = null
    AutoFpsBoosterCoordinator.deactivateAndRestore(
      context = appContext,
      systemTweaks = tweaksManager,
      activity = null,
      globalEnabled = userPrefs.value.autoFpsBoosterEnabled,
    )
    GameLaunchAutomationReceiver.dispatchGameExitedBroadcast(appContext, active.packageName)
    val endedAt = System.currentTimeMillis()
    val durationMs = (endedAt - active.startedAtMs).coerceAtLeast(1000L)
    val (trackedPetSession, trackedPetActiveMs) =
      StreakPetPlaySessionTracker.stopAndSnapshot(active.sessionId)
    val resolvedPetActiveMs =
      if (trackedPetSession != null) trackedPetActiveMs else durationMs
    StreakPetLifecycleCoordinator.onDrxGameEnded(appContext, isHostInForeground = isHostInForeground)
    val snap = _telemetry.value
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    viewModelScope.launch(Dispatchers.IO) {
      try {
        val petReward =
          StreakPetEngine.processLauncherSessionResult(
            context = appContext,
            repository = repository,
            prefs = prefs,
            sessionId = active.sessionId,
            gamePackageName = active.packageName,
            gameName = active.gameName,
            launchedViaDrx = true,
            startedAtMs = active.startedAtMs,
            endedAtMs = endedAt,
            activePlayMs = resolvedPetActiveMs,
            nowMs = endedAt,
          )
        if (petReward.applied) {
          StreakPetPlaySessionTracker.publishRewardEvent(petReward)
          FloatingStreakPetService.notifyRewardReaction(appContext, petReward.speechBubbleText)
        }
        val peakTemp = maxOf(active.peakTempC, snap.batteryInfo.temperatureC.sanitizeFinite(30f))
        val ramFreeMb = (snap.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
        val avgUiFps = snap.uiFps.takeIf { it > 0f }
        val netSummary =
          if (snap.networkSnapshot.isConnected) "${snap.networkSnapshot.transportType} (${snap.networkSnapshot.networkSubType})"
          else "Offline"
        repository.recordSession(
          GameSessionEntity(
            gamePackageName = active.packageName,
            gameName = active.gameName,
            startedAt = active.startedAtMs,
            endedAt = endedAt,
            durationMs = durationMs,
            profileUsed = active.profileUsed.id,
            batteryStartPercent = active.batteryStartPercent,
            batteryEndPercent = snap.batteryInfo.levelPercent,
            peakTempC = peakTemp,
          )
        )
        repository.insertSessionTimelineEvent(
          SessionTimelineEventEntity(
            sessionId = active.sessionId,
            gamePackageName = active.packageName,
            gameName = active.gameName,
            eventType = SessionTimelineEventType.SESSION_ENDED.code,
            title = if (isIndo) "Sesi Selesai" else "Session Ended",
            detail = "${TimeAndSizeFormatters.formatDurationCompact(durationMs, isIndo)} • Peak ${String.format(Locale.US, "%.1f°C", peakTemp)}",
            timestampMs = endedAt,
            batteryPercent = snap.batteryInfo.levelPercent,
            batteryTempC = snap.batteryInfo.temperatureC.sanitizeFinite(30f),
            ramFreeMb = ramFreeMb,
            ramUsedPercent = snap.memoryInfo.usedPercent.sanitizeFinite(0f),
            networkStatus = netSummary,
            thermalStatusCode = snap.thermalStatusCode,
          )
        )
        val conditions = buildList {
          if (peakTemp >= 41f || snap.thermalStatusCode >= 2) {
            add(if (isIndo) "Suhu puncak meningkat (${String.format(Locale.US, "%.1f°C", peakTemp)})" else "Elevated peak temp (${String.format(Locale.US, "%.1f°C", peakTemp)})")
          }
          if (ramFreeMb < 700L || snap.memoryInfo.lowMemory) {
            add(if (isIndo) "Tekanan RAM ($ramFreeMb MB bebas)" else "Low RAM headroom ($ramFreeMb MB free)")
          }
          if (!snap.networkSnapshot.isConnected) {
            add(if (isIndo) "Jaringan terputus saat selesai" else "Network disconnected")
          }
          if (isEmpty()) {
            add(if (isIndo) "Kondisi perangkat normal selama sesi" else "Device operating within normal range")
          }
        }.joinToString(" • ")

        val recSummary = buildList {
          if (peakTemp >= 40f) add(if (isIndo) "Istirahatkan perangkat sebelum sesi berikutnya" else "Let device cool before next match")
          if (ramFreeMb < 900L) add(if (isIndo) "Bersihkan aplikasi latar belakang" else "Clear unused background apps")
          if (isEmpty()) add(if (isIndo) "Lanjutkan profil ${active.profileUsed.name}" else "Profile ${active.profileUsed.name} performing well")
        }.joinToString(" • ")

        repository.insertSessionReport(
          SessionReportEntity(
            gamePackageName = active.packageName,
            gameName = active.gameName,
            startedAtMs = active.startedAtMs,
            endedAtMs = endedAt,
            durationMs = durationMs,
            avgUiFpsOrNull = avgUiFps,
            batteryStartPercent = active.batteryStartPercent,
            batteryEndPercent = snap.batteryInfo.levelPercent,
            peakTempC = peakTemp,
            ramAvailEndMb = ramFreeMb,
            networkSummary = netSummary,
            detectedConditions = conditions,
            recommendations = recSummary,
          )
        )

        val sessionEvents =
          sessionTimelineEvents.value.filter {
            it.gamePackageName == active.packageName && it.timestampMs in active.startedAtMs..endedAt
          }
        val perfWarnCount =
          sessionEvents.count {
            it.eventType == SessionTimelineEventType.THERMAL_WARNING.code ||
              it.eventType == SessionTimelineEventType.MEMORY_PRESSURE.code ||
              it.eventType == SessionTimelineEventType.FPS_DROP.code
          }
        val netEvtCount =
          sessionEvents.count { it.eventType == SessionTimelineEventType.NETWORK_CHANGED.code }
        val capturedMedia =
          runCatching { DrxMediaStorageManager.loadGalleryItems(appContext) }
            .getOrDefault(emptyList())
            .filter { it.timestampMs >= active.startedAtMs }

        _latestSessionRecap.value =
          SessionRecapSummary(
            sessionId = active.sessionId,
            gameName = active.gameName,
            packageName = active.packageName,
            startedAtMs = active.startedAtMs,
            endedAtMs = endedAt,
            durationMs = durationMs,
            profileUsed = active.profileUsed,
            avgUiFps = avgUiFps,
            performanceWarningsCount = perfWarnCount,
            networkEventsCount = netEvtCount,
            batteryStartPercent = active.batteryStartPercent,
            batteryEndPercent = snap.batteryInfo.levelPercent,
            peakTempC = peakTemp,
            recordingCount = capturedMedia.count { it.type == MediaItemType.VIDEO },
            screenshotCount = capturedMedia.count { it.type == MediaItemType.SCREENSHOT },
          )

        val latestPrefs = prefs.prefsFlow.first()
        if (latestPrefs.autoRestoreProfileOnExit && latestPrefs.savedPreGameProfileId.isNotBlank()) {
          val prevProfile = GamingProfile.entries.find { it.id == latestPrefs.savedPreGameProfileId }
          if (prevProfile != null) {
            prefs.setActiveProfile(prevProfile)
          }
          prefs.setSavedPreGameProfileId("")
        }
        if (latestPrefs.autoStopHudOnSessionEnd && FloatingSidebarService.isRunning) {
          setFloatingSidebar(false)
        }
      } catch (_: Throwable) {
      }
    }
  }

  fun dismissSessionRecap() {
    _latestSessionRecap.value = null
  }

  fun buildLatestSessionRecapFallback(
    sessions: List<GameSessionEntity>,
    timelineEvents: List<com.example.data.db.SessionTimelineEventEntity>,
    reports: List<SessionReportEntity>,
  ): SessionRecapSummary? {
    _latestSessionRecap.value?.let { return it }
    val latest = sessions.maxByOrNull { it.endedAt } ?: return null
    val matchingReport =
      reports.firstOrNull {
        it.gamePackageName == latest.gamePackageName && it.endedAtMs == latest.endedAt
      }
    val eventsInSession =
      timelineEvents.filter {
        it.gamePackageName == latest.gamePackageName && it.timestampMs in latest.startedAt..latest.endedAt
      }
    val perfWarnCount =
      eventsInSession.count {
        it.eventType == SessionTimelineEventType.THERMAL_WARNING.code ||
          it.eventType == SessionTimelineEventType.MEMORY_PRESSURE.code ||
          it.eventType == SessionTimelineEventType.FPS_DROP.code
      }
    val netEvtCount =
      eventsInSession.count { it.eventType == SessionTimelineEventType.NETWORK_CHANGED.code }
    val profile =
      GamingProfile.entries.find { it.id == latest.profileUsed } ?: GamingProfile.BALANCED
    return SessionRecapSummary(
      sessionId = "${latest.gamePackageName}_${latest.startedAt}",
      gameName = latest.gameName,
      packageName = latest.gamePackageName,
      startedAtMs = latest.startedAt,
      endedAtMs = latest.endedAt,
      durationMs = latest.durationMs,
      profileUsed = profile,
      avgUiFps = matchingReport?.avgUiFpsOrNull,
      performanceWarningsCount = perfWarnCount,
      networkEventsCount = netEvtCount,
      batteryStartPercent = latest.batteryStartPercent,
      batteryEndPercent = latest.batteryEndPercent,
      peakTempC = latest.peakTempC,
      recordingCount = 0,
      screenshotCount = 0,
    )
  }

  fun performSmartBoost(activity: Activity?) {
    if (_isBoosting.value) return
    viewModelScope.launch {
      _isBoosting.value = true
      try {
        val currentPrefs = prefs.prefsFlow.first()
        val config = currentPrefs.resolveProfileConfig()
        val isIndo = currentPrefs.language == LanguageMode.INDONESIAN
        val animateBoost = currentPrefs.animationsEnabled

        if (animateBoost) {
          _boostStageIndex.value = 0
          _boostReadyToPlay.value = false
          _boostAnimationVisible.value = true
          withContext(Dispatchers.IO) { SmartStorageInspectorEngine.clearDrxCache(appContext) }
          delay(360L)
          _boostStageIndex.value = 1
        } else {
          withContext(Dispatchers.IO) { SmartStorageInspectorEngine.clearDrxCache(appContext) }
        }

        val report = tweaksManager.performSmartBoost(telemetryMonitor, config, activity, isIndo)
        if (animateBoost) {
          delay(340L)
          _boostStageIndex.value = 2
        }

        _lastBoostReport.value = report
        prefs.recordBoost(report.timestampMs)
        _dndEnabled.value = tweaksManager.isDndEnabled()
        _immersiveEnabled.value = config.immersiveMode
        _telemetry.value = telemetryMonitor.readSnapshot()
        if (currentPrefs.boostNotificationsEnabled) {
          postBoostNotification(report, isIndo)
        }

        if (animateBoost) {
          delay(280L)
          _boostReadyToPlay.value = true
          delay(620L)
          _boostAnimationVisible.value = false
        }
      } catch (_: Throwable) {
        _boostAnimationVisible.value = false
      } finally {
        _isBoosting.value = false
      }
    }
  }

  fun dismissBoostAnimation() {
    _boostAnimationVisible.value = false
  }

  fun setGamingModeActive(active: Boolean) {
    viewModelScope.launch { prefs.setGamingModeActive(active) }
  }

  fun dismissBoostReport() {
    _lastBoostReport.value = null
  }

  fun setBrightness(percent: Int, auto: Boolean, activity: Activity?) {
    tweaksManager.setSystemBrightness(percent, auto, activity)
    _telemetry.value = telemetryMonitor.readSnapshot()
  }

  fun setAutoRotation(enabled: Boolean) {
    if (tweaksManager.setSystemAutoRotation(enabled)) {
      _autoRotateEnabled.value = enabled
    }
  }

  fun setImmersiveMode(activity: Activity?, enabled: Boolean) {
    if (activity != null) {
      tweaksManager.setImmersiveMode(activity, enabled)
      _immersiveEnabled.value = enabled
    }
  }

  fun toggleDoNotDisturb(enable: Boolean) {
    if (tweaksManager.setDoNotDisturb(enable)) {
      _dndEnabled.value = enable
    }
  }

  fun refreshFloatingShortcuts() {
    viewModelScope.launch(Dispatchers.IO) {
      refreshFloatingShortcutsInternal()
    }
  }

  private suspend fun refreshFloatingShortcutsInternal() {
    val currentPrefs = prefs.prefsFlow.first()
    _floatingShortcuts.value = tweaksManager.resolveFloatingAppShortcuts(currentPrefs.floatingPinnedApps)
  }

  fun setFloatingSidebar(
    enable: Boolean,
    targetGamePackage: String? = null,
    targetGameName: String? = null,
  ) {
    viewModelScope.launch {
      if (enable && !tweaksManager.canDrawOverlays()) {
        prefs.setFloatingEnabled(false)
        return@launch
      }
      prefs.setFloatingEnabled(enable)
      val p = prefs.prefsFlow.first()
      // When Auto Game Control is ON and enabling from DRX Settings without an active game,
      // stay armed in standby instead of spawning an empty notification/overlay over DRX UI.
      if (enable && targetGamePackage.isNullOrBlank() && p.floatingAutoGameControlEnabled && !FloatingSidebarService.isRunning) {
        val fgPkg =
          withContext(Dispatchers.IO) {
            if (tweaksManager.hasUsageStatsPermission()) {
              tweaksManager.detectCurrentForegroundPackage(previousForegroundPkg = lastDetectedForegroundPkg)
            } else {
              null
            }
          }
        val tracked = games.value.map { it.packageName }.toSet()
        if (fgPkg.isNullOrBlank() || !tweaksManager.isGamePackage(fgPkg, tracked)) {
          FloatingOverlayStatusTracker.logDiagnostic(
            category = com.example.system.FloatingDiagnosticCategory.SESSION,
            summary = "Smart Auto-Game HUD armed (waiting for game launch)",
          )
          return@launch
        }
      }

      val intent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action =
            if (enable) FloatingSidebarService.ACTION_START
            else FloatingSidebarService.ACTION_STOP
          if (enable && !targetGamePackage.isNullOrBlank()) {
            putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_PKG, targetGamePackage)
            if (!targetGameName.isNullOrBlank()) {
              putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_NAME, targetGameName)
            }
          }
        }
      try {
        if (enable) {
          if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            appContext.startForegroundService(intent)
          } else {
            appContext.startService(intent)
          }
        } else {
          if (FloatingSidebarService.isRunning) {
            runCatching { appContext.startService(intent) }
          }
          appContext.stopService(intent)
        }
      } catch (_: Throwable) {
        if (enable) {
          prefs.setFloatingEnabled(false)
        }
      }
    }
  }

  fun restartFloatingHud() {
    viewModelScope.launch {
      if (!tweaksManager.canDrawOverlays()) {
        FloatingOverlayStatusTracker.updateStatus(
          FloatingOverlayStatus.PERMISSION_REQUIRED,
          "SYSTEM_ALERT_WINDOW permission missing",
        )
        prefs.setFloatingEnabled(false)
        return@launch
      }
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.RECOVERING,
        "Manual Floating HUD restart requested",
        isRecovery = true,
      )
      FloatingOverlayStatusTracker.refreshBatteryOptimization(appContext)
      val activeSessionPkg = SmartFloatingSessionManager.current().gamePackage
      val activeSessionName = SmartFloatingSessionManager.current().gameName
      val stopIntent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_STOP
        }
      runCatching { appContext.stopService(stopIntent) }
      delay(180L)
      prefs.setFloatingEnabled(true)
      val startIntent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_START
          if (!activeSessionPkg.isNullOrBlank()) {
            putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_PKG, activeSessionPkg)
            if (!activeSessionName.isNullOrBlank()) {
              putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_NAME, activeSessionName)
            }
          }
        }
      runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          appContext.startForegroundService(startIntent)
        } else {
          appContext.startService(startIntent)
        }
      }
    }
  }

  fun endFloatingGameSession() {
    if (FloatingSidebarService.isRunning) {
      val intent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_END_SESSION
        }
      runCatching { appContext.startService(intent) }
    } else {
      SmartFloatingSessionManager.endSession("Ended from DRX UI")
      SmartFloatingSessionManager.resetToInactive()
    }
    stopAndSaveActiveSession()
  }

  fun clearFloatingDiagnostics() {
    FloatingOverlayStatusTracker.clearDiagnostics()
  }

  fun setFloatingVisibleStats(stats: Set<String>) {
    viewModelScope.launch {
      prefs.setFloatingVisibleStats(stats)
      notifyFloatingStyleChanged()
    }
  }

  fun setFloatingGestureAndAnimConfig(
    dragEnabled: Boolean? = null,
    swipeExpandEnabled: Boolean? = null,
    animationSpeed: Float? = null,
  ) {
    viewModelScope.launch {
      prefs.setFloatingGestureAndAnimConfig(
        dragEnabled = dragEnabled,
        swipeExpandEnabled = swipeExpandEnabled,
        animationSpeed = animationSpeed,
      )
      notifyFloatingStyleChanged()
    }
  }

  fun openUsageAccessSettings() {
    tweaksManager.openUsageAccessSettings()
  }

  fun refreshBatteryOptimizationState() {
    FloatingOverlayStatusTracker.refreshBatteryOptimization(appContext)
  }

  fun openBatteryOptimizationSettings(): Boolean {
    return FloatingOverlayStatusTracker.openBatteryOptimizationSettings(appContext)
  }

  fun setFloatingAutoCloseOnExit(enabled: Boolean) {
    viewModelScope.launch {
      prefs.setFloatingAutoCloseOnExit(enabled)
      notifyFloatingStyleChanged()
    }
  }

  fun setFloatingAutoGameControl(enabled: Boolean) {
    viewModelScope.launch {
      prefs.setFloatingAutoGameControl(enabled)
      notifyFloatingStyleChanged()
    }
  }

  fun onHostAppResumed() {
    isHostInForeground = true
    StreakPetPlaySessionTracker.onGameForegroundChanged(inGameForeground = false)
    val cur = userPrefs.value
    StreakPetLifecycleCoordinator.onHostAppResumed(
      context = appContext,
      petEnabled = cur.streakPetEnabled,
      hasOverlayPermission = tweaksManager.canDrawOverlays(),
      endGameSessionIfAny = true,
    )
    if ((cur.floatingAutoGameControlEnabled || SmartFloatingSessionManager.current().hasLiveSession) &&
      FloatingSidebarService.isRunning
    ) {
      val intent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_HIDE_HUD
        }
      runCatching { appContext.startService(intent) }
    }
  }

  fun onHostAppBackgrounded() {
    isHostInForeground = false
    val cur = userPrefs.value
    StreakPetLifecycleCoordinator.onHostAppBackgrounded(
      context = appContext,
      detectedForegroundPkg = lastDetectedForegroundPkg,
      isGamePkg = _activeSession.value != null,
    )
    if ((cur.floatingSidebarEnabled || SmartFloatingSessionManager.current().hasLiveSession) &&
      FloatingSidebarService.isRunning
    ) {
      val intent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_HOST_BACKGROUND
        }
      runCatching { appContext.startService(intent) }
    }
  }

  fun onHostAppDestroyed() {
    isHostInForeground = false
    StreakPetLifecycleCoordinator.onHostAppDestroyed(appContext)
  }

  private fun notifyGameForeground(packageName: String, gameName: String? = null) {
    val intent =
      Intent(appContext, FloatingSidebarService::class.java).apply {
        action = FloatingSidebarService.ACTION_GAME_FOREGROUND
        putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_PKG, packageName)
        if (!gameName.isNullOrBlank()) {
          putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_NAME, gameName)
        }
      }
    runCatching {
      if (FloatingSidebarService.isRunning) {
        appContext.startService(intent)
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        appContext.startForegroundService(intent)
      } else {
        appContext.startService(intent)
      }
    }
  }

  fun updateFloatingAppearance(alpha: Float, scale: Float) {
    viewModelScope.launch {
      prefs.setFloatingAppearance(alpha, scale)
      notifyFloatingStyleChanged()
    }
  }

  fun setFloatingEdgeConfig(
    edgeSide: Int,
    handleThicknessDp: Int,
    handleAlpha: Float,
    autoHide: Boolean,
    haptics: Boolean,
    swipeSensitivity: Float,
  ) {
    viewModelScope.launch {
      prefs.setFloatingEdgeConfig(
        edgeSide = edgeSide,
        handleThicknessDp = handleThicknessDp,
        handleAlpha = handleAlpha,
        autoHide = autoHide,
        haptics = haptics,
        swipeSensitivity = swipeSensitivity,
      )
      notifyFloatingStyleChanged()
    }
  }

  fun togglePinnedFloatingApp(packageName: String) {
    viewModelScope.launch {
      prefs.togglePinnedFloatingApp(packageName)
      refreshFloatingShortcuts()
      notifyFloatingStyleChanged()
    }
  }

  fun resetFloatingPosition() {
    viewModelScope.launch {
      prefs.setFloatingPosition(0, 260)
      notifyFloatingStyleChanged()
    }
  }

  fun setFloatingTriggerStyle(style: com.example.data.model.FloatingTriggerStyle) {
    viewModelScope.launch {
      prefs.setFloatingTriggerStyle(style)
      notifyFloatingStyleChanged()
    }
  }

  fun setAdaptiveDeviceMode(mode: com.example.data.model.AdaptiveDeviceMode) {
    viewModelScope.launch {
      prefs.setAdaptiveDeviceMode(mode)
      val adaptive = com.example.system.DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(appContext, mode)
      com.example.system.DrxImageUtils.configureMemoryBudget(adaptive.isLowEndOptimized)
      notifyFloatingStyleChanged()
    }
  }

  fun setHudOverlayConfig(
    enabled: Boolean? = null,
    mode: HudDisplayMode? = null,
    opacity: Float? = null,
    autoHide: Boolean? = null,
  ) {
    viewModelScope.launch {
      prefs.setHudOverlayConfig(
        enabled = enabled,
        mode = mode,
        opacity = opacity,
        autoHide = autoHide,
      )
      if (enabled == true && !FloatingSidebarService.isRunning && tweaksManager.canDrawOverlays()) {
        setFloatingSidebar(true)
      } else {
        notifyFloatingStyleChanged()
      }
    }
  }

  fun saveCustomVoicePreset(
    pitch: Float,
    bass: Float,
    treble: Float,
    echo: Float,
    reverb: Float,
    robot: Float,
  ) {
    viewModelScope.launch {
      prefs.saveCustomVoicePreset(pitch, bass, treble, echo, reverb, robot)
    }
  }

  private fun notifyFloatingStyleChanged() {
    if (FloatingSidebarService.isRunning) {
      val intent =
        Intent(appContext, FloatingSidebarService::class.java).apply {
          action = FloatingSidebarService.ACTION_REFRESH_STYLE
        }
      try {
        appContext.startService(intent)
      } catch (_: Throwable) {
      }
    }
  }

  fun selectProfile(profile: GamingProfile, activity: Activity?, applyNow: Boolean = true) {
    viewModelScope.launch {
      try {
        prefs.setActiveProfile(profile)
        if (applyNow) {
          val currentPrefs = prefs.prefsFlow.first()
          val config = currentPrefs.resolveProfileConfig(profile)
          tweaksManager.performSmartBoost(
            telemetryMonitor,
            config,
            activity,
            currentPrefs.language == LanguageMode.INDONESIAN,
          )
          _dndEnabled.value = tweaksManager.isDndEnabled()
          _immersiveEnabled.value = config.immersiveMode
        }
      } catch (_: Throwable) {
      }
    }
  }

  fun updateCustomProfileConfig(config: ProfileConfig) {
    viewModelScope.launch { prefs.updateCustomConfig(config) }
  }

  fun setDarkMode(enabled: Boolean) {
    viewModelScope.launch { prefs.setDarkMode(enabled) }
  }

  fun setLanguage(mode: LanguageMode) {
    viewModelScope.launch { prefs.setLanguage(mode) }
  }

  fun setAnimationsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setAnimationsEnabled(enabled) }
  }

  fun applyQuickOverlayProfile(profile: QuickOverlayProfile) {
    viewModelScope.launch {
      prefs.setQuickOverlayProfile(profile)
      notifyFloatingStyleChanged()
    }
  }

  fun setRecorderCountdownSec(sec: Int) {
    viewModelScope.launch {
      prefs.setRecorderCountdownSec(sec)
      notifyFloatingStyleChanged()
    }
  }

  fun buildSessionExportReportText(): String {
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    return SessionIntelligenceEngine.formatExportReport(sessionIntelligence.value, allSessions.value, isIndo)
  }

  // --- v1.25.5 Session Timeline, Resource Report, Profile Automation, Pre-Game Check, Display & Focus Mode ---

  fun deleteTimelineSession(sessionId: String) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.deleteSessionTimelineSession(sessionId)
    }
  }

  fun clearTimelineEvents() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.clearSessionTimelineEvents()
    }
  }

  fun buildTimelineExportText(events: List<SessionTimelineEventEntity>): String {
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    val sb = StringBuilder()
    sb.appendLine("DRXGameBooster v${com.example.BuildConfig.VERSION_NAME} — Session Timeline")
    sb.appendLine(if (isIndo) "Total Event: ${events.size}" else "Total Events: ${events.size}")
    sb.appendLine("--------------------------------------------------")
    events.sortedBy { it.timestampMs }.forEach { ev ->
      sb.appendLine(
        "[${fmt.format(Date(ev.timestampMs))}] ${ev.gameName} | ${ev.eventType} | ${ev.title} — ${ev.detail} " +
          "(Bat ${ev.batteryPercent}%, ${String.format(Locale.US, "%.1f°C", ev.batteryTempC)}, " +
          "RAM ${ev.ramFreeMb} MB free, Net: ${ev.networkStatus})"
      )
    }
    return sb.toString()
  }

  fun buildGameResourceReports(): List<GameResourceReport> {
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val snap = _telemetry.value
    val avgCpu =
      _telemetryHistory.value.cpuSamples.takeIf { it.isNotEmpty() && !snap.cpuInfo.isUsageRestricted }
        ?.average()
        ?.toFloat()
    return GameResourceReportEngine.buildPerGameReports(
      games = games.value,
      sessions = allSessions.value,
      sessionReports = sessionReports.value,
      timelineEvents = sessionTimelineEvents.value,
      cpuUsageRestricted = snap.cpuInfo.isUsageRestricted,
      avgCpuPercentSample = avgCpu,
      isIndo = isIndo,
    )
  }

  fun compareGameSessions(
    left: GameSessionEntity,
    right: GameSessionEntity,
  ): List<SessionComparisonMetric> {
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val allEvents = sessionTimelineEvents.value
    val leftEvents = allEvents.filter { it.gamePackageName == left.gamePackageName && it.timestampMs in left.startedAt..left.endedAt }
    val rightEvents = allEvents.filter { it.gamePackageName == right.gamePackageName && it.timestampMs in right.startedAt..right.endedAt }
    return GameResourceReportEngine.compareTwoSessionsForGame(left, right, leftEvents, rightEvents, isIndo)
  }

  fun upsertGameProfileAutomation(item: GameProfileAutomationEntity) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.upsertGameProfileAutomation(item.copy(updatedAtMs = System.currentTimeMillis()))
    }
  }

  fun duplicateGameProfileAutomation(
    source: GameProfileAutomationEntity,
    targetPackageName: String,
    targetAppName: String,
  ) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.upsertGameProfileAutomation(
        source.copy(
          packageName = targetPackageName,
          appName = targetAppName,
          updatedAtMs = System.currentTimeMillis(),
        )
      )
    }
  }

  fun deleteGameProfileAutomation(packageName: String) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.deleteGameProfileAutomation(packageName)
    }
  }

  fun applyGameProfileAutomation(automation: GameProfileAutomationEntity, activity: Activity?) {
    viewModelScope.launch {
      val profile =
        GamingProfile.entries.find { it.id == automation.gamingProfileId } ?: GamingProfile.BALANCED
      prefs.setActiveProfile(profile)
      val hudMode =
        when (automation.hudLayoutId.lowercase()) {
          "mini", "compact", "minimal" -> HudDisplayMode.MINI
          "full" -> HudDisplayMode.FULL
          else -> HudDisplayMode.STANDARD
        }
      prefs.setHudOverlayConfig(enabled = automation.fpsMonitorEnabled, mode = hudMode)
      if (automation.performanceDisplayModeId >= 0) {
        prefs.setPreferredDisplayModeId(automation.performanceDisplayModeId)
        if (activity != null) {
          tweaksManager.applyPreferredDisplayMode(activity, automation.performanceDisplayModeId)
        }
      }
      if (automation.floatingSidebarEnabled && tweaksManager.canDrawOverlays()) {
        setFloatingSidebar(true, targetGamePackage = automation.packageName, targetGameName = automation.appName)
      } else {
        notifyFloatingStyleChanged()
      }
      withContext(Dispatchers.IO) {
        GameLaunchAutomationReceiver.handleGameLaunched(
          context = appContext,
          packageName = automation.packageName,
          fallbackAppName = automation.appName,
          database = DrxDatabase.getInstance(appContext),
          tweaksManager = tweaksManager,
        )
      }
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      _lastAutoAppliedProfileBanner.value =
        if (isIndo) "Profil ${automation.appName} diterapkan (${profile.name})"
        else "${automation.appName} profile applied (${profile.name})"
    }
  }

  fun dismissAutoAppliedBanner() {
    _lastAutoAppliedProfileBanner.value = null
  }

  fun runPreGameCheck(targetGame: GameEntity? = null): PreGameCheckReport {
    val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
    val snap = telemetryMonitor.readSnapshot()
    _telemetry.value = snap
    val report =
      PreGameCheckEngine.runCheck(
        telemetry = snap,
        tweaksManager = tweaksManager,
        isMonitoringActive = _isDeviceMonitoringActive.value,
        targetGameName = targetGame?.appName,
        targetPackageName = targetGame?.packageName,
        isIndo = isIndo,
      )
    _preGameCheckReport.value = report
    return report
  }

  fun requestLaunchWithPreGameCheck(game: GameEntity, activity: Activity?) {
    if (userPrefs.value.preGameCheckBeforeLaunch) {
      runPreGameCheck(game)
      _pendingPreGameLaunch.value = game
    } else {
      startGameLaunch(game, activity)
    }
  }

  fun confirmPreGameLaunch(activity: Activity?) {
    val game = _pendingPreGameLaunch.value ?: return
    _pendingPreGameLaunch.value = null
    startGameLaunch(game, activity)
  }

  fun dismissPreGameModal() {
    _pendingPreGameLaunch.value = null
  }

  fun setPreGameCheckBeforeLaunch(enabled: Boolean) {
    viewModelScope.launch { prefs.setPreGameCheckBeforeLaunch(enabled) }
  }

  fun setPreferredDisplayModeId(modeId: Int, activity: Activity? = null) {
    viewModelScope.launch {
      prefs.setPreferredDisplayModeId(modeId)
      if (activity != null) {
        tweaksManager.applyPreferredDisplayMode(activity, modeId)
      }
      _telemetry.value = telemetryMonitor.readSnapshot()
    }
  }

  fun setFocusTargetMinutes(minutes: Int) {
    val clamped = minutes.coerceIn(5, 240)
    _focusModeState.update { it.copy(targetMinutes = clamped) }
    viewModelScope.launch { prefs.setFocusSessionTargetMinutes(clamped) }
  }

  fun startFocusMode(enableDnd: Boolean, extendTimeoutMs: Int?) {
    focusTimerJob?.cancel()
    val targetMin = _focusModeState.value.targetMinutes.coerceIn(5, 240)
    val nextState =
      GamingFocusModeController.activateFocusSession(
        tweaksManager = tweaksManager,
        telemetryMonitor = telemetryMonitor,
        targetMinutes = targetMin,
        enableDnd = enableDnd,
        extendTimeoutMs = extendTimeoutMs,
      )
    _focusModeState.value = nextState
    _dndEnabled.value = tweaksManager.isDndEnabled()
    focusTimerJob =
      viewModelScope.launch {
        while (isActive && _focusModeState.value.isActive) {
          delay(1000L)
          _focusModeState.update { cur ->
            if (!cur.isActive) cur else cur.copy(elapsedSeconds = cur.elapsedSeconds + 1L)
          }
        }
      }
  }

  fun stopFocusMode(restoreDnd: Boolean = true, restoreTimeout: Boolean = true) {
    focusTimerJob?.cancel()
    focusTimerJob = null
    val cur = _focusModeState.value
    if (!cur.isActive) return
    val stopped =
      GamingFocusModeController.stopFocusSession(
        current = cur,
        tweaksManager = tweaksManager,
        restoreDnd = restoreDnd,
        restoreTimeout = restoreTimeout,
      )
    _focusModeState.value = stopped
    _dndEnabled.value = tweaksManager.isDndEnabled()
    val summary = stopped.lastSummary
    if (summary != null) {
      val isIndo = userPrefs.value.language == LanguageMode.INDONESIAN
      val text = GamingFocusModeController.formatSummaryText(summary, isIndo)
      viewModelScope.launch { prefs.setLastFocusSummaryText(text) }
    }
  }

  private fun refreshSessionGuardEvaluation(
    snap: SystemTelemetry,
    currentSession: ActiveGameSession?,
    currentPrefs: DrxUserPrefs,
    nowMs: Long,
  ) {
    if (currentSession == null) {
      if (lastEvaluatedGuardSessionId != null) {
        dismissedSessionGuardTypes.clear()
        sessionGuardBreakSnoozeUntilMs = 0L
        lastEvaluatedGuardSessionId = null
      }
      _sessionGuardAlert.value = null
      return
    }
    if (lastEvaluatedGuardSessionId != currentSession.sessionId) {
      dismissedSessionGuardTypes.clear()
      sessionGuardBreakSnoozeUntilMs = 0L
      lastEvaluatedGuardSessionId = currentSession.sessionId
    }
    val status =
      SessionGuardEvaluator.evaluate(
        activeSession = currentSession,
        telemetry = snap,
        prefs = currentPrefs,
        nowMs = nowMs,
        dismissedTypes = dismissedSessionGuardTypes.toSet(),
        breakSnoozedUntilMs = sessionGuardBreakSnoozeUntilMs,
        isIndo = currentPrefs.language == LanguageMode.INDONESIAN,
      )
    _sessionGuardAlert.value = status.activeAlert
  }

  fun computeSessionGuardStatus(
    nowMs: Long = System.currentTimeMillis(),
  ): SessionGuardStatus {
    val currentPrefs = userPrefs.value
    return SessionGuardEvaluator.evaluate(
      activeSession = _activeSession.value,
      telemetry = _telemetry.value,
      prefs = currentPrefs,
      nowMs = nowMs,
      dismissedTypes = dismissedSessionGuardTypes.toSet(),
      breakSnoozedUntilMs = sessionGuardBreakSnoozeUntilMs,
      isIndo = currentPrefs.language == LanguageMode.INDONESIAN,
    )
  }

  fun dismissSessionGuardAlert() {
    val current = _sessionGuardAlert.value ?: return
    dismissedSessionGuardTypes.add(current.type)
    refreshSessionGuardEvaluation(
      snap = _telemetry.value,
      currentSession = _activeSession.value,
      currentPrefs = userPrefs.value,
      nowMs = System.currentTimeMillis(),
    )
  }

  fun snoozeSessionGuardBreak(minutes: Int = 15) {
    val snoozeMs = minutes.coerceIn(5, 60) * 60_000L
    sessionGuardBreakSnoozeUntilMs = System.currentTimeMillis() + snoozeMs
    refreshSessionGuardEvaluation(
      snap = _telemetry.value,
      currentSession = _activeSession.value,
      currentPrefs = userPrefs.value,
      nowMs = System.currentTimeMillis(),
    )
  }

  fun updateSessionGuardConfig(
    enabled: Boolean? = null,
    breakEnabled: Boolean? = null,
    breakMinutes: Int? = null,
    batteryEnabled: Boolean? = null,
    batteryLowPct: Int? = null,
    thermalEnabled: Boolean? = null,
    thermalC: Float? = null,
  ) {
    viewModelScope.launch {
      prefs.setSessionGuardConfig(
        enabled = enabled,
        breakEnabled = breakEnabled,
        breakMinutes = breakMinutes,
        batteryEnabled = batteryEnabled,
        batteryLowPct = batteryLowPct,
        thermalEnabled = thermalEnabled,
        thermalC = thermalC,
      )
      val updated = prefs.prefsFlow.first()
      refreshSessionGuardEvaluation(
        snap = _telemetry.value,
        currentSession = _activeSession.value,
        currentPrefs = updated,
        nowMs = System.currentTimeMillis(),
      )
    }
  }

  fun setLaunchAnimationEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setLaunchAnimationEnabled(enabled) }
  }

  fun setLaunchAnimationQuality(quality: LaunchAnimationQuality) {
    viewModelScope.launch { prefs.setLaunchAnimationQuality(quality) }
  }

  fun setLaunchSoundEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setLaunchSoundEnabled(enabled) }
  }

  fun setGamesGridView(grid: Boolean) {
    viewModelScope.launch { prefs.setGamesGridView(grid) }
  }

  fun setBoostNotifications(enabled: Boolean) {
    viewModelScope.launch { prefs.setBoostNotifications(enabled) }
  }

  fun setTimerNotifications(enabled: Boolean) {
    viewModelScope.launch { prefs.setTimerNotifications(enabled) }
  }

  fun clearHistory() {
    viewModelScope.launch(Dispatchers.IO) { repository.clearHistoryAndStats() }
  }

  fun refreshSocialStats() {
    val prevUpdated =
      when (val cur = _socialStats.value) {
        is SocialStatsState.Loaded -> cur.lastUpdatedMs
        is SocialStatsState.Error -> cur.lastUpdatedMs
        is SocialStatsState.Loading -> cur.lastUpdatedMs
      }
    _socialStats.value = SocialStatsState.Loading(lastUpdatedMs = prevUpdated)
    viewModelScope.launch {
      val currentPrefs = runCatching { prefs.prefsFlow.first() }.getOrNull()
      val fetched = socialRepository.fetchSocialMetrics()
      when (fetched) {
        is SocialStatsState.Loaded -> {
          val liveYt = fetched.youtubeSubscribers.displayMetric?.takeIf { it.isNotBlank() }
          val liveTt = fetched.tiktokFollowers.displayMetric?.takeIf { it.isNotBlank() }
          val liveSupTt = fetched.supporterProfile.displayMetric?.takeIf { it.isNotBlank() }
          val cachedYt = currentPrefs?.cachedYtMetric?.takeIf { it.isNotBlank() }
          val cachedTt = currentPrefs?.cachedTtMetric?.takeIf { it.isNotBlank() }
          val cachedSupTt = currentPrefs?.cachedSupporterTtMetric?.takeIf { it.isNotBlank() }

          if (liveYt != null || liveTt != null || liveSupTt != null) {
            prefs.saveSocialMetricsCache(
              ytMetric = liveYt ?: cachedYt.orEmpty(),
              ttMetric = liveTt ?: cachedTt.orEmpty(),
              timestampMs = fetched.lastUpdatedMs,
              supporterTtMetric = liveSupTt ?: cachedSupTt.orEmpty(),
              ytViewCount = fetched.youtubeSubscribers.viewCountText.orEmpty(),
              ytVideoCount = fetched.youtubeSubscribers.videoCountText.orEmpty(),
            )
          }

          val finalYt =
            if (liveYt == null && cachedYt != null) {
              fetched.youtubeSubscribers.copy(
                displayMetric = cachedYt,
                isCachedFallback = true,
                sourceBadge = "CACHED",
                note = "Showing last cached YouTube metric",
                viewCountText = currentPrefs.cachedYtViewCount.takeIf { it.isNotBlank() },
                videoCountText = currentPrefs.cachedYtVideoCount.takeIf { it.isNotBlank() },
              )
            } else {
              fetched.youtubeSubscribers
            }
          val finalTt =
            if (liveTt == null && cachedTt != null) {
              fetched.tiktokFollowers.copy(
                displayMetric = cachedTt,
                isCachedFallback = true,
                sourceBadge = "CACHED",
                note = "Showing last cached TikTok metric",
              )
            } else {
              fetched.tiktokFollowers
            }
          val finalSup =
            if (liveSupTt == null && cachedSupTt != null) {
              fetched.supporterProfile.copy(
                displayMetric = cachedSupTt,
                isCachedFallback = true,
                sourceBadge = "CACHED",
                note = "Showing last cached TikTok follower count",
              )
            } else {
              fetched.supporterProfile
            }
          _socialStats.value =
            fetched.copy(
              youtubeSubscribers = finalYt,
              tiktokFollowers = finalTt,
              supporterProfile = finalSup,
              isUsingCache = finalYt.isCachedFallback || finalTt.isCachedFallback || finalSup.isCachedFallback,
            )
        }
        is SocialStatsState.Error -> {
          val cachedYt = currentPrefs?.cachedYtMetric?.takeIf { it.isNotBlank() }
          val cachedTt = currentPrefs?.cachedTtMetric?.takeIf { it.isNotBlank() }
          val cachedSupTt = currentPrefs?.cachedSupporterTtMetric?.takeIf { it.isNotBlank() }
          if (cachedYt != null || cachedTt != null || cachedSupTt != null) {
            val cachedTs = currentPrefs.cachedSocialTimestampMs.takeIf { it > 0L }
              ?: (fetched.lastUpdatedMs ?: System.currentTimeMillis())
            _socialStats.value =
              SocialStatsState.Loaded(
                youtubeSubscribers =
                  SocialPlatformStatus(
                    platformKey = "youtube",
                    displayMetric = cachedYt,
                    isReachable = false,
                    profileDisplayName = SocialLinks.YOUTUBE_NAME,
                    note = if (cachedYt != null) "Cached (offline fallback)" else "Data unavailable offline",
                    isCachedFallback = cachedYt != null,
                    sourceBadge = if (cachedYt != null) "CACHED" else "UNAVAILABLE",
                    viewCountText = currentPrefs.cachedYtViewCount.takeIf { it.isNotBlank() },
                    videoCountText = currentPrefs.cachedYtVideoCount.takeIf { it.isNotBlank() },
                  ),
                tiktokFollowers =
                  SocialPlatformStatus(
                    platformKey = "tiktok",
                    displayMetric = cachedTt,
                    isReachable = false,
                    profileDisplayName = SocialLinks.TIKTOK_USERNAME,
                    note = if (cachedTt != null) "Cached (offline fallback)" else "API Access Required",
                    isCachedFallback = cachedTt != null,
                    sourceBadge = if (cachedTt != null) "CACHED" else "API ACCESS",
                  ),
                supporterProfile =
                  SocialPlatformStatus(
                    platformKey = "supporter",
                    displayMetric = cachedSupTt,
                    isReachable = false,
                    profileDisplayName = SocialLinks.SUPPORTER_NAME,
                    note = if (cachedSupTt != null) "Cached (offline fallback)" else "API Access Required",
                    isCachedFallback = cachedSupTt != null,
                    sourceBadge = if (cachedSupTt != null) "CACHED" else "API ACCESS",
                  ),
                lastUpdatedMs = cachedTs,
                isUsingCache = true,
              )
          } else {
            _socialStats.value = fetched
          }
        }
        is SocialStatsState.Loading -> _socialStats.value = fetched
      }
    }
  }

  fun updateSupporterAvatarFromUri(uri: Uri) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        appContext.filesDir.listFiles { f -> f.name.startsWith("supporter_avatar_") }?.forEach { it.delete() }
        val target = File(appContext.filesDir, "supporter_avatar_${System.currentTimeMillis()}.bin")
        appContext.contentResolver.openInputStream(uri)?.use { input ->
          target.outputStream().use { output -> input.copyTo(output) }
        }
        if (target.exists() && target.length() > 0L) {
          prefs.setSupporterAvatarPath(target.absolutePath)
        }
      } catch (_: Throwable) {
      }
    }
  }

  fun clearSupporterAvatar() {
    viewModelScope.launch(Dispatchers.IO) {
      appContext.filesDir.listFiles { f -> f.name.startsWith("supporter_avatar_") }?.forEach { it.delete() }
      prefs.setSupporterAvatarPath("")
    }
  }

  fun markUpdateRead(version: String) {
    viewModelScope.launch { prefs.markUpdateVersionRead(version) }
  }

  fun markAllUpdatesRead() {
    viewModelScope.launch {
      prefs.markAllUpdatesRead(DrxUpdateCatalog.entries.map { it.versionNumber })
    }
  }

  fun syncAnnouncementSchedule(forceReschedule: Boolean = false) {
    viewModelScope.launch(Dispatchers.IO) {
      try {
        announcementScheduler.syncSchedule(forceReschedule = forceReschedule)
      } catch (_: Throwable) {
      }
    }
  }

  fun setAnnouncementsEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefs.setAnnouncementsEnabled(enabled)
      if (enabled) {
        syncAnnouncementSchedule(forceReschedule = true)
      } else {
        announcementScheduler.cancelAll()
        prefs.saveScheduleMetadata("", "")
      }
    }
  }

  fun setAnnouncementFrequency(minPerDay: Int, maxPerDay: Int) {
    viewModelScope.launch {
      prefs.setAnnouncementFrequency(minPerDay, maxPerDay)
      syncAnnouncementSchedule(forceReschedule = true)
    }
  }

  fun setQuietHours(startHour: Int, endHour: Int) {
    viewModelScope.launch {
      prefs.setQuietHours(startHour, endHour)
      syncAnnouncementSchedule(forceReschedule = true)
    }
  }

  fun setAnnouncementSound(enabled: Boolean) {
    viewModelScope.launch { prefs.setAnnouncementSound(enabled) }
  }

  fun setAnnouncementVibration(enabled: Boolean) {
    viewModelScope.launch { prefs.setAnnouncementVibration(enabled) }
  }

  fun toggleAnnouncementCategory(categoryId: String) {
    viewModelScope.launch { prefs.toggleAnnouncementCategory(categoryId) }
  }

  fun sendPreviewAnnouncement(onResult: (Boolean) -> Unit = {}) {
    viewModelScope.launch(Dispatchers.IO) {
      val posted =
        try {
          val current = prefs.prefsFlow.first()
          val picked =
            AnnouncementSchedulePlanner.pickNonDuplicateMessage(
              enabledCategoryIds = current.enabledAnnouncementCategories,
              recentIds = current.recentAnnouncementIds,
              lastCategoryId = current.lastAnnouncementCategoryId,
            )
          val ok = AnnouncementNotifier.postNotification(appContext, picked, current)
          if (ok) {
            prefs.recordSentAnnouncement(picked.id, picked.category.id)
            repository.insertAnnouncement(
              AnnouncementHistoryEntity(
                messageId = picked.id,
                categoryId = picked.category.id,
                title = picked.category.notificationTitle,
                body = picked.body,
                targetRoute = picked.targetRoute,
                deliveredAt = System.currentTimeMillis(),
              )
            )
          }
          ok
        } catch (_: Throwable) {
          false
        }
      withContext(Dispatchers.Main) {
        onResult(posted)
      }
    }
  }

  fun resetAnnouncementRotation() {
    viewModelScope.launch {
      prefs.resetAnnouncementRotation()
    }
  }

  fun clearAnnouncementHistory() {
    viewModelScope.launch(Dispatchers.IO) { repository.clearAnnouncements() }
  }

  fun setThemePreset(preset: DrxThemePreset) {
    viewModelScope.launch {
      prefs.setThemePreset(preset)
      notifyFloatingStyleChanged()
    }
  }

  fun setHudFollowAppTheme(follow: Boolean) {
    viewModelScope.launch {
      prefs.setHudFollowAppTheme(follow)
      notifyFloatingStyleChanged()
    }
  }

  fun setFpsStabilityMode(mode: FpsStabilityMode) {
    viewModelScope.launch {
      prefs.setFpsStabilityMode(mode)
    }
  }

  fun runSmartPerformanceScan() {
    viewModelScope.launch(Dispatchers.IO) {
      val pref = prefs.prefsFlow.first()
      val isIndo = pref.language == LanguageMode.INDONESIAN
      val snap = telemetryMonitor.readSnapshot()
      val report =
        DrxPerformanceEngine.runSmartPerformanceScan(
          context = appContext,
          telemetry = snap,
          overlayActive = FloatingSidebarService.isRunning,
          isIndo = isIndo,
        )
      _latestScanReport.value = report
      runCatching {
        repository.insertPerformanceScan(
          PerformanceScanEntity(
            timestampMs = report.timestampMs,
            kind = "SCAN",
            modeId = pref.fpsStabilityMode.id,
            readinessScore = report.readinessScore,
            ramBeforeFreeMb = report.ramFreeMb,
            ramAfterFreeMb = report.ramFreeMb,
            drxCacheBeforeKb = (report.drxCacheBytes / 1024L).coerceAtLeast(0L),
            drxCacheAfterKb = (report.drxCacheBytes / 1024L).coerceAtLeast(0L),
            batteryTempC = report.batteryTempC,
            refreshRateHz = report.displayRefreshRateHz,
            adpfEngaged = false,
            actionsSummary = report.recommendations.joinToString(" | "),
            honestOutcomeSummary =
              if (isIndo) "Pemindaian menyeluruh selesai • Skor ${report.readinessScore}/100"
              else "Full device scan complete • Score ${report.readinessScore}/100",
          )
        )
      }
    }
  }

  fun runOneTapGamingOptimization(
    activity: Activity?,
    targetMode: FpsStabilityMode? = null,
  ) {
    if (_isOptimizingPerformance.value) return
    viewModelScope.launch {
      _isOptimizingPerformance.value = true
      try {
        val pref = prefs.prefsFlow.first()
        val chosenMode = targetMode ?: pref.fpsStabilityMode
        if (targetMode != null) {
          prefs.setFpsStabilityMode(targetMode)
        }
        val isIndo = pref.language == LanguageMode.INDONESIAN
        val snap = withContext(Dispatchers.IO) { telemetryMonitor.readSnapshot() }
        val report =
          withContext(Dispatchers.IO) {
            DrxPerformanceEngine.runOneTapGamingOptimization(
              context = appContext,
              mode = chosenMode,
              systemTweaks = tweaksManager,
              activity = activity,
              telemetry = snap,
              isIndo = isIndo,
            )
          }
        _latestOptimizationReport.value = report
        withContext(Dispatchers.IO) {
          val refreshedSnap = telemetryMonitor.readSnapshot()
          _telemetry.value = refreshedSnap
          _latestScanReport.value =
            DrxPerformanceEngine.runSmartPerformanceScan(
              context = appContext,
              telemetry = refreshedSnap,
              overlayActive = FloatingSidebarService.isRunning,
              isIndo = isIndo,
            )
          runCatching {
            repository.insertPerformanceScan(
              PerformanceScanEntity(
                timestampMs = report.timestampMs,
                kind = "OPTIMIZE",
                modeId = chosenMode.id,
                readinessScore = _latestScanReport.value?.readinessScore ?: 80,
                ramBeforeFreeMb = report.ramBeforeFreeMb,
                ramAfterFreeMb = report.ramAfterFreeMb,
                drxCacheBeforeKb = report.drxCacheBeforeKb,
                drxCacheAfterKb = report.drxCacheAfterKb,
                batteryTempC = refreshedSnap.batteryInfo.temperatureC.sanitizeFinite(30f),
                refreshRateHz = report.displayRefreshRateHz,
                adpfEngaged = report.adpfEngaged,
                actionsSummary = report.actionsApplied.joinToString(" | "),
                honestOutcomeSummary = report.honestOutcomeSummary,
              )
            )
          }
        }
      } finally {
        _isOptimizingPerformance.value = false
      }
    }
  }

  fun refreshGameModeCompatibility(targetPackageName: String? = null) {
    viewModelScope.launch(Dispatchers.IO) {
      refreshGameModeCompatibilityInternal(targetPackageName)
    }
  }

  private suspend fun refreshGameModeCompatibilityInternal(targetPackageName: String? = null) {
    val pref = prefs.prefsFlow.first()
    val isIndo = pref.language == LanguageMode.INDONESIAN
    val pkg = targetPackageName ?: games.value.firstOrNull()?.packageName
    _gameModeCompatInfo.value =
      DrxPerformanceEngine.inspectGameModeCompatibility(
        context = appContext,
        targetPackageName = pkg,
        isIndo = isIndo,
      )
  }

  suspend fun evaluateGameHealthV2For(
    packageName: String,
    gameName: String,
  ): GameHealthReportV2 = withContext(Dispatchers.IO) {
    val pref = prefs.prefsFlow.first()
    val isIndo = pref.language == LanguageMode.INDONESIAN
    val game = repository.getAllGamesSnapshot().find { it.packageName == packageName }
    val netTests = repository.recentNetworkTests.first()
    val crashes = repository.crashReports.first()
    val warnings = repository.stabilityWarnings.first()
    GamingHealthEngine().evaluateGameHealthV2(
      game = game,
      packageName = packageName,
      gameName = gameName,
      sessions = allSessions.value,
      networkTests = netTests,
      crashReports = crashes,
      stabilityWarnings = warnings,
      telemetry = _telemetry.value,
      isIndo = isIndo,
    )
  }

  fun setCustomAccentArgb(argb: Long) {
    viewModelScope.launch { prefs.setCustomAccentArgb(argb) }
  }

  fun updateCustomWallpaperFromUri(uri: Uri, onResult: (Boolean) -> Unit = {}) {
    viewModelScope.launch(Dispatchers.IO) {
      val saved =
        try {
          appContext.filesDir.listFiles { f -> f.name.startsWith("drx_wallpaper_") }?.forEach { it.delete() }
          val target = File(appContext.filesDir, "drx_wallpaper_${System.currentTimeMillis()}.bin")
          appContext.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
          }
          if (target.exists() && target.length() > 0L) {
            prefs.setCustomWallpaperPath(target.absolutePath)
            true
          } else {
            target.delete()
            false
          }
        } catch (_: Throwable) {
          false
        }
      withContext(Dispatchers.Main) {
        onResult(saved)
      }
    }
  }

  fun clearCustomWallpaper() {
    viewModelScope.launch(Dispatchers.IO) {
      appContext.filesDir.listFiles { f -> f.name.startsWith("drx_wallpaper_") }?.forEach { it.delete() }
      prefs.setCustomWallpaperPath("")
    }
  }

  fun setUiSoundsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setUiSoundsEnabled(enabled) }
  }

  fun setHapticFeedbackEnabled(enabled: Boolean) {
    viewModelScope.launch { prefs.setHapticFeedbackEnabled(enabled) }
  }

  fun setManualSocialCounters(ytSubs: String, ttFollowers: String) {
    viewModelScope.launch { prefs.setManualSocialCounters(ytSubs, ttFollowers) }
  }

  fun resetAllSettings() {
    viewModelScope.launch {
      setFloatingSidebar(false)
      announcementScheduler.cancelAll()
      appContext.filesDir.listFiles { f -> f.name.startsWith("supporter_avatar_") || f.name.startsWith("drx_wallpaper_") }?.forEach { it.delete() }
      prefs.resetAll()
    }
  }

  // --- v1.35.0 Gaming Assistant, Security Audit, Studio, Smart Automation, Profile Backup & DRX Remote Control ---

  fun refreshGamingAssistant(selectedGame: GameEntity? = null) {
    viewModelScope.launch(Dispatchers.IO) {
      refreshGamingAssistantInternal(selectedGame)
    }
  }

  private suspend fun refreshGamingAssistantInternal(selectedGame: GameEntity? = null) {
    val currentPrefs = prefs.prefsFlow.first()
    val isIndo = currentPrefs.language == LanguageMode.INDONESIAN
    val snap = telemetryMonitor.readSnapshot()
    val recentNet = repository.recentNetworkTests.first().firstOrNull()
    val sessionsList = allSessions.value
    val targetGame = selectedGame ?: games.value.maxByOrNull { it.lastPlayedAt }
    _gamingAssistantDigest.value =
      GamingAssistantEngine.buildDigest(
        selectedGame = targetGame,
        telemetry = snap,
        sessions = sessionsList,
        latestNetworkTest = recentNet,
        isIndo = isIndo,
      )
  }

  fun refreshSecurityAudit() {
    viewModelScope.launch(Dispatchers.IO) {
      refreshSecurityAuditInternal()
    }
  }

  private suspend fun refreshSecurityAuditInternal() {
    val currentPrefs = prefs.prefsFlow.first()
    val isIndo = currentPrefs.language == LanguageMode.INDONESIAN
    val mediaBytes = runCatching { DrxMediaStorageManager.loadGalleryItems(appContext).sumOf { it.sizeBytes } }.getOrDefault(0L)
    val isRec = ScreenRecorderStateHolder.state.value.isRecording
    _securityAudit.value =
      SecurityAuditEngine.inspectSecurityAndPrivacy(
        context = appContext,
        tweaksManager = tweaksManager,
        mediaFootprintBytes = mediaBytes,
        isRecorderActive = isRec,
        isMicPreviewActive = false,
        isIndo = isIndo,
      )
  }

  fun logPermissionAction(permissionKey: String, actionLabel: String, granted: Boolean) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.logPermissionAudit(permissionKey, actionLabel, granted)
      refreshSecurityAudit()
    }
  }

  fun clearPermissionAuditLogs() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.clearPermissionAuditLogs()
    }
  }

  fun setCustomizationStudioConfig(
    floatingPanelStyle: FloatingPanelStyle? = null,
    animationIntensity: AnimationIntensity? = null,
    statDisplayDensity: StatDisplayDensity? = null,
    textScalePreset: TextScalePreset? = null,
    hudIconStyle: HudIconStyle? = null,
  ) {
    viewModelScope.launch {
      prefs.setCustomizationStudioConfig(
        floatingPanelStyle = floatingPanelStyle,
        animationIntensity = animationIntensity,
        statDisplayDensity = statDisplayDensity,
        textScalePreset = textScalePreset,
        hudIconStyle = hudIconStyle,
      )
      notifyFloatingStyleChanged()
    }
  }

  fun setSmartAutomationConfig(
    autoRestoreProfileOnExit: Boolean? = null,
    autoStopHudOnSessionEnd: Boolean? = null,
    autoLowBatterySaverPrompt: Boolean? = null,
    autoThermalWarningEnabled: Boolean? = null,
    autoPostSessionReportEnabled: Boolean? = null,
    autoLowStorageAlertEnabled: Boolean? = null,
  ) {
    viewModelScope.launch {
      prefs.setSmartAutomationConfig(
        autoRestoreProfileOnExit = autoRestoreProfileOnExit,
        autoStopHudOnSessionEnd = autoStopHudOnSessionEnd,
        autoLowBatterySaverPrompt = autoLowBatterySaverPrompt,
        autoThermalWarningEnabled = autoThermalWarningEnabled,
        autoPostSessionReportEnabled = autoPostSessionReportEnabled,
        autoLowStorageAlertEnabled = autoLowStorageAlertEnabled,
      )
    }
  }

  fun refreshBackgroundActivityDetector() {
    viewModelScope.launch(Dispatchers.IO) {
      refreshBackgroundActivityDetectorInternal()
    }
  }

  private suspend fun refreshBackgroundActivityDetectorInternal() {
    val gamePkgs = games.value.map { it.packageName }.toSet()
    val hasAccess = tweaksManager.hasUsageStatsPermission()
    val candidates =
      SessionIntelligenceEngine.detectBackgroundActivity(
        context = appContext,
        gamePackages = gamePkgs,
        hasUsageAccess = hasAccess,
      )
    _backgroundActivityCandidates.value = candidates
  }

  fun buildSessionExportReportJson(): String =
    SessionIntelligenceEngine.formatExportJson(
      summary = sessionIntelligence.value,
      sessions = allSessions.value,
      healthScore = gameHealthScore.value,
    )

  suspend fun exportProfileAutomationsJson(): String = withContext(Dispatchers.IO) {
    val list = repository.getAllGameProfileAutomationsSnapshot()
    val arr = org.json.JSONArray()
    list.forEach { a ->
      arr.put(
        org.json.JSONObject().apply {
          put("packageName", a.packageName)
          put("appName", a.appName)
          put("enabled", a.enabled)
          put("gamingProfileId", a.gamingProfileId)
          put("hudLayoutId", a.hudLayoutId)
          put("fpsMonitorEnabled", a.fpsMonitorEnabled)
          put("floatingSidebarEnabled", a.floatingSidebarEnabled)
          put("networkMonitorEnabled", a.networkMonitorEnabled)
          put("quickToolsEnabled", a.quickToolsEnabled)
          put("recorderShortcutEnabled", a.recorderShortcutEnabled)
          put("screenshotShortcutEnabled", a.screenshotShortcutEnabled)
          put("sessionTimerEnabled", a.sessionTimerEnabled)
          put("performanceDisplayModeId", a.performanceDisplayModeId)
          put("autoApplyOnForeground", a.autoApplyOnForeground)
          put("muteNotificationsDuringGame", a.muteNotificationsDuringGame)
          put("shortcutToolsCsv", a.shortcutToolsCsv)
          put("autoRestoreOnExit", a.autoRestoreOnExit)
          put("brightnessPercent", a.brightnessPercent)
          put("mediaVolumePercent", a.mediaVolumePercent)
          put("ringVolumePercent", a.ringVolumePercent)
          put("enableDnd", a.enableDnd)
        }
      )
    }
    org.json.JSONObject().apply {
      put("schema", "drx-profile-automations-v2")
      put("exportedAtMs", System.currentTimeMillis())
      put("items", arr)
    }.toString(2)
  }

  fun importProfileAutomationsJson(rawJson: String, onResult: (Int, String?) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val outcome =
        runCatching {
          val trimmed = rawJson.trim()
          val arr =
            if (trimmed.startsWith("[")) org.json.JSONArray(trimmed)
            else org.json.JSONObject(trimmed).getJSONArray("items")
          val parsed = mutableListOf<GameProfileAutomationEntity>()
          for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val pkg = obj.optString("packageName", "").trim()
            val name = obj.optString("appName", "").trim()
            if (pkg.isBlank() || name.isBlank()) continue
            parsed +=
              GameProfileAutomationEntity(
                packageName = pkg,
                appName = name,
                enabled = obj.optBoolean("enabled", true),
                gamingProfileId = obj.optString("gamingProfileId", "balanced"),
                hudLayoutId = obj.optString("hudLayoutId", "standard"),
                fpsMonitorEnabled = obj.optBoolean("fpsMonitorEnabled", true),
                floatingSidebarEnabled = obj.optBoolean("floatingSidebarEnabled", true),
                networkMonitorEnabled = obj.optBoolean("networkMonitorEnabled", true),
                quickToolsEnabled = obj.optBoolean("quickToolsEnabled", true),
                recorderShortcutEnabled = obj.optBoolean("recorderShortcutEnabled", true),
                screenshotShortcutEnabled = obj.optBoolean("screenshotShortcutEnabled", true),
                sessionTimerEnabled = obj.optBoolean("sessionTimerEnabled", true),
                performanceDisplayModeId = obj.optInt("performanceDisplayModeId", 0),
                autoApplyOnForeground = obj.optBoolean("autoApplyOnForeground", true),
                muteNotificationsDuringGame = obj.optBoolean("muteNotificationsDuringGame", false),
                shortcutToolsCsv = obj.optString("shortcutToolsCsv", "screenshot,recorder,notes,calculator"),
                autoRestoreOnExit = obj.optBoolean("autoRestoreOnExit", true),
                brightnessPercent = obj.optInt("brightnessPercent", -1),
                mediaVolumePercent = obj.optInt("mediaVolumePercent", -1),
                ringVolumePercent = obj.optInt("ringVolumePercent", -1),
                enableDnd = obj.optBoolean("enableDnd", false),
              )
          }
          if (parsed.isNotEmpty()) {
            repository.importGameProfileAutomations(parsed)
          }
          parsed.size
        }
      withContext(Dispatchers.Main) {
        outcome.fold(
          onSuccess = { count -> onResult(count, null) },
          onFailure = { err -> onResult(0, err.message ?: "Invalid JSON") },
        )
      }
    }
  }

  fun resetAllProfileAutomations() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.clearGameProfileAutomations()
    }
  }

  fun syncRemoteControl(forcePopupCheck: Boolean = false) {
    viewModelScope.launch(Dispatchers.IO) {
      syncRemoteControlInternal(forcePopupCheck = forcePopupCheck)
    }
  }

  private suspend fun syncRemoteControlInternal(forcePopupCheck: Boolean = false) {
    _controlSyncState.value = DrxControlSyncState.SYNCING
    val currentPrefs = prefs.prefsFlow.first()
    val result =
      DrxControlRemoteRepository.syncBootstrap(
        context = appContext,
        prefs = currentPrefs,
        prefsStore = prefs,
        repository = repository,
      )
    _controlSyncState.value = result.syncState
    _controlSyncMessage.value = result.statusMessage
    result.latestUpdate?.let { _latestRemoteUpdate.value = it }
    if (result.config?.maintenanceEnabled == false) {
      _maintenanceDismissedThisSession.value = false
    }
    if (forcePopupCheck) {
      val refreshedPrefs = prefs.prefsFlow.first()
      val candidate =
        DrxControlRemoteRepository.pickPopupCandidate(
          announcements = result.announcements,
          prefs = refreshedPrefs,
        )
      if (candidate != null) {
        prefs.recordPopupShown(candidate.id)
        _activePopupAnnouncement.value = candidate
        DrxControlRemoteRepository.recordAnnouncementView(refreshedPrefs, candidate.id)
      }
    }
  }

  fun previewPopupAnnouncement(item: RemoteAnnouncementEntity) {
    _activePopupAnnouncement.value = item
    viewModelScope.launch(Dispatchers.IO) {
      repository.markRemoteAnnouncementRead(item.id)
      val cur = prefs.prefsFlow.first()
      DrxControlRemoteRepository.recordAnnouncementView(cur, item.id)
    }
  }

  fun dismissPopupAnnouncement(item: RemoteAnnouncementEntity) {
    if (_activePopupAnnouncement.value?.id == item.id) {
      _activePopupAnnouncement.value = null
    }
    viewModelScope.launch(Dispatchers.IO) {
      if (item.showOnce) {
        repository.markRemoteAnnouncementDismissed(item.id)
      } else {
        repository.markRemoteAnnouncementRead(item.id)
      }
    }
  }

  fun markRemoteAnnouncementRead(id: String) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.markRemoteAnnouncementRead(id)
    }
  }

  fun markAllRemoteAnnouncementsRead() {
    viewModelScope.launch(Dispatchers.IO) {
      repository.markAllRemoteAnnouncementsRead()
    }
  }

  fun sendControlFeedback(category: String, message: String, onResult: (Boolean, String) -> Unit) {
    viewModelScope.launch(Dispatchers.IO) {
      val currentPrefs = prefs.prefsFlow.first()
      val res = DrxControlRemoteRepository.submitFeedback(currentPrefs, category, message)
      withContext(Dispatchers.Main) {
        res.fold(
          onSuccess = { msg -> onResult(true, msg) },
          onFailure = { err -> onResult(false, err.message ?: "Gagal mengirim feedback") },
        )
      }
    }
  }

  fun setControlApiBaseUrl(url: String) {
    viewModelScope.launch {
      prefs.setControlApiBaseUrl(url)
      syncRemoteControl(forcePopupCheck = true)
    }
  }

  fun dismissMaintenanceOverlayForSession() {
    _maintenanceDismissedThisSession.value = true
  }

  fun markInfoLiveItemsRead(keys: List<String>) {
    if (keys.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      repository.markInfoLiveItemsRead(keys, read = true)
    }
  }

  fun markAllInfoLiveRead(keys: List<String>) {
    viewModelScope.launch(Dispatchers.IO) {
      repository.markInfoLiveItemsRead(keys, read = true)
      repository.markAllRemoteAnnouncementsRead()
      repository.markAllAnnouncementsRead()
    }
  }

  fun deleteInfoLiveItems(keys: List<String>) {
    if (keys.isEmpty()) return
    viewModelScope.launch(Dispatchers.IO) {
      repository.markInfoLiveItemsDeleted(keys)
    }
  }

  private fun postBoostNotification(report: BoostReport, isIndo: Boolean) {
    try {
      val nm = appContext.getSystemService(NotificationManager::class.java)
      val channelId = "drx_boost_alerts"
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        nm.createNotificationChannel(
          NotificationChannel(
            channelId,
            "DRX Boost Alerts",
            NotificationManager.IMPORTANCE_LOW,
          )
        )
      }
      val text =
        if (isIndo) {
          "RAM Tersedia: ${report.ramAfterAvailMb} MB • Suhu ${String.format(java.util.Locale.US, "%.1f", report.batteryTempC)}°C"
        } else {
          "Available RAM: ${report.ramAfterAvailMb} MB • Temp ${String.format(java.util.Locale.US, "%.1f", report.batteryTempC)}°C"
        }
      val notif =
        NotificationCompat.Builder(appContext, channelId)
          .setSmallIcon(R.mipmap.ic_launcher)
          .setContentTitle("DRXGameBooster")
          .setContentText(text)
          .setAutoCancel(true)
          .build()
      nm.notify(7002, notif)
    } catch (_: Throwable) {
    }
  }

  override fun onCleared() {
    focusTimerJob?.cancel()
    telemetryMonitor.stopFpsMonitoring()
    runCatching { appContext.unregisterReceiver(streakPetScreenReceiver) }
    super.onCleared()
  }
}
