package com.example.system

import android.app.ActivityManager
import android.content.Context
import android.os.StatFs
import android.util.Log
import com.example.BuildConfig
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.UpdateOfferPolicyState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

enum class StartupPerformanceTier(
  val labelId: String,
  val labelEn: String,
  val maxParallelTasks: Int,
  val iconPreloadLimit: Int,
  val enableHeavyWarmups: Boolean,
) {
  HIGH_PERFORMANCE(
    labelId = "Performa Tinggi",
    labelEn = "High Performance",
    maxParallelTasks = 4,
    iconPreloadLimit = 8,
    enableHeavyWarmups = true,
  ),
  BALANCED(
    labelId = "Seimbang",
    labelEn = "Balanced",
    maxParallelTasks = 2,
    iconPreloadLimit = 4,
    enableHeavyWarmups = true,
  ),
  LOW_RAM_CONSTRAINED(
    labelId = "Hemat RAM",
    labelEn = "Low-RAM Safe",
    maxParallelTasks = 1,
    iconPreloadLimit = 0,
    enableHeavyWarmups = false,
  ),
}

data class StartupDeviceProfile(
  val cpuCoreCount: Int = 4,
  val totalRamMb: Long = 4096L,
  val availRamMb: Long = 2048L,
  val isLowRamDevice: Boolean = false,
  val availStorageMb: Long = 2048L,
  val isLowStorage: Boolean = false,
  val tier: StartupPerformanceTier = StartupPerformanceTier.BALANCED,
) {
  companion object {
    fun inspect(context: Context): StartupDeviceProfile {
      val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
      var totalRamMb = 4096L
      var availRamMb = 2048L
      var isLowRam = false
      runCatching {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        if (am != null) {
          isLowRam = am.isLowRamDevice
          val memInfo = ActivityManager.MemoryInfo()
          am.getMemoryInfo(memInfo)
          totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(512L)
          availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(64L)
          if (memInfo.lowMemory) isLowRam = true
        }
      }

      var availStorageMb = 2048L
      runCatching {
        val stat = StatFs(context.filesDir.absolutePath)
        availStorageMb = (stat.availableBytes / (1024L * 1024L)).coerceAtLeast(0L)
      }
      val isLowStorage = availStorageMb in 1L..256L

      val tier =
        when {
          isLowRam || totalRamMb <= 3072L || availRamMb <= 512L || cpuCores <= 4 ->
            StartupPerformanceTier.LOW_RAM_CONSTRAINED
          cpuCores >= 8 && totalRamMb >= 5632L && availRamMb >= 1024L ->
            StartupPerformanceTier.HIGH_PERFORMANCE
          else -> StartupPerformanceTier.BALANCED
        }

      return StartupDeviceProfile(
        cpuCoreCount = cpuCores,
        totalRamMb = totalRamMb,
        availRamMb = availRamMb,
        isLowRamDevice = isLowRam,
        availStorageMb = availStorageMb,
        isLowStorage = isLowStorage,
        tier = tier,
      )
    }
  }
}

enum class StartupStageId(
  val orderIndex: Int,
  val titleId: String,
  val titleEn: String,
) {
  UPDATE_CHECK(1, "Memeriksa Pembaruan...", "Checking Updates..."),
  LOAD_DATA(2, "Memuat Data...", "Loading Data..."),
  LOAD_UI(3, "Memuat Tampilan...", "Loading Interface..."),
  LOAD_FEATURES(4, "Memuat Fitur...", "Loading Features..."),
  READY(5, "DRX SYSTEM READY", "DRX SYSTEM READY"),
}

enum class StartupStepStatus {
  PENDING,
  RUNNING,
  SUCCESS,
  WARNING_FALLBACK,
  FAILED_OPTIONAL,
  DEFERRED_ON_DEMAND,
}

enum class StartupUpdateComparisonResult {
  CHECKING,
  UP_TO_DATE,
  INSTALLED_NEWER_NO_DOWNGRADE,
  UPDATE_AVAILABLE,
  OFFLINE_LOCAL_FALLBACK,
  REMOTE_ERROR_CONTINUING,
}

data class StartupUpdateOutcome(
  val installedVersionName: String = BuildConfig.VERSION_NAME,
  val installedVersionCode: Int = BuildConfig.VERSION_CODE,
  val latestVersionName: String = BuildConfig.VERSION_NAME,
  val latestVersionCode: Int = BuildConfig.VERSION_CODE,
  val comparison: StartupUpdateComparisonResult = StartupUpdateComparisonResult.CHECKING,
  val isOnline: Boolean = true,
  val hasUpdateAvailable: Boolean = false,
  val isMandatoryUpdate: Boolean = false,
  val statusMessageId: String = "Memeriksa versi DRX...",
  val statusMessageEn: String = "Checking DRX version...",
)

data class StartupSubTaskState(
  val key: String,
  val labelId: String,
  val labelEn: String,
  val status: StartupStepStatus = StartupStepStatus.PENDING,
  val detail: String = "",
  val isOptional: Boolean = true,
  val weight: Float = 1f,
  val durationMs: Long = 0L,
)

data class StartupStageProgress(
  val stageId: StartupStageId,
  val titleId: String = stageId.titleId,
  val titleEn: String = stageId.titleEn,
  val status: StartupStepStatus = StartupStepStatus.PENDING,
  val subTasks: List<StartupSubTaskState> = emptyList(),
  val activeItemLabelId: String = "",
  val activeItemLabelEn: String = "",
)

data class StartupDiagnosticEntry(
  val timestampMs: Long,
  val stageId: StartupStageId,
  val component: String,
  val status: StartupStepStatus,
  val message: String,
  val throwableClass: String? = null,
)

data class DrxStartupEngineState(
  val runId: Long = 0L,
  val isStarted: Boolean = false,
  val isRunning: Boolean = false,
  val isMandatoryReady: Boolean = false,
  val isSystemReady: Boolean = false,
  val hasDismissedToDashboard: Boolean = false,
  val progress: Float = 0.02f,
  val currentStage: StartupStageId = StartupStageId.UPDATE_CHECK,
  val currentStageTitleId: String = StartupStageId.UPDATE_CHECK.titleId,
  val currentStageTitleEn: String = StartupStageId.UPDATE_CHECK.titleEn,
  val currentItemLabelId: String = "Menyiapkan DRX Smart Startup Engine...",
  val currentItemLabelEn: String = "Preparing DRX Smart Startup Engine...",
  val deviceProfile: StartupDeviceProfile = StartupDeviceProfile(),
  val updateOutcome: StartupUpdateOutcome = StartupUpdateOutcome(),
  val stages: List<StartupStageProgress> = DrxSmartStartupEngine.initialStages(),
  val diagnosticLogs: List<StartupDiagnosticEntry> = emptyList(),
  val totalElapsedMs: Long = 0L,
  val hasTimedOut: Boolean = false,
  val startupErrorMessage: String? = null,
)

data class StartupUpdateCheckSnapshot(
  val installedVersionName: String,
  val installedVersionCode: Int,
  val latestVersionName: String?,
  val latestVersionCode: Int?,
  val isOnline: Boolean,
  val pipelineState: DrxUpdatePipelineState,
  val policyState: UpdateOfferPolicyState,
  val hasValidUpdatePayload: Boolean,
  val errorKind: OtaFetchErrorKind,
  val errorDetail: String? = null,
)

data class StartupExecutionHooks(
  val inspectDeviceProfile: () -> StartupDeviceProfile,
  val readInstalledPackageVersion: suspend () -> Pair<String, Int>,
  val isInternetAvailable: suspend () -> Boolean,
  val checkUpdateManifestAndCompare: suspend () -> StartupUpdateCheckSnapshot,
  val reconcileStaleUpdateState: suspend (installedVersionCode: Int) -> Unit,
  val loadApplicationConfig: suspend (StartupDeviceProfile) -> String,
  val loadUserPreferencesAndTheme: suspend () -> String,
  val loadGameDatabaseAndProfiles: suspend (StartupDeviceProfile) -> String,
  val loadNotificationData: suspend () -> String,
  val loadUpdateConfiguration: suspend () -> String,
  val loadLocalStorageAndSessions: suspend (StartupDeviceProfile) -> String,
  val prepareMainDashboardAndNavigation: suspend (StartupDeviceProfile) -> String,
  val prepareGameLibraryInterface: suspend (StartupDeviceProfile) -> String,
  val prepareToolsSettingsProfileInterfaces: suspend (StartupDeviceProfile) -> String,
  val prepareFloatingHudAndSidebar: suspend (StartupDeviceProfile) -> Pair<StartupStepStatus, String>,
  val prepareUpdateCenterInterface: suspend () -> String,
  val initCpuRamBatteryFpsMonitoring: suspend (StartupDeviceProfile) -> String,
  val initGameDetectionAndSessionTracker: suspend () -> String,
  val initDiagnosticEngine: suspend (StartupDeviceProfile) -> String,
  val initFocusModeAndNotifications: suspend () -> String,
  val initLazyMediaAndControlIsland: suspend () -> Pair<StartupStepStatus, String>,
  val initUpdateManagerFeature: suspend () -> String,
)

class DrxSmartStartupEngine(
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
  private val logDirProvider: () -> File? = { null },
) {

  private data class ExecutableTask(
    val stageId: StartupStageId,
    val spec: StartupSubTaskState,
    val run: suspend (StartupDeviceProfile) -> Pair<StartupStepStatus, String>,
  )

  private val runMutex = Mutex()
  private val stateMutationMutex = Mutex()
  private val _state = MutableStateFlow(DrxStartupEngineState())
  val state: StateFlow<DrxStartupEngineState> = _state.asStateFlow()

  @Volatile private var hasCompletedOrRunning = false

  fun markTransitionComplete() {
    val cur = _state.value
    if (!cur.hasDismissedToDashboard) {
      _state.value = cur.copy(hasDismissedToDashboard = true, isRunning = false)
    }
  }

  fun continueWithSafeFallback() {
    val cur = _state.value
    _state.value =
      cur.copy(
        isRunning = false,
        isMandatoryReady = true,
        isSystemReady = false,
        progress = 1f,
        currentStage = StartupStageId.READY,
        currentStageTitleId = StartupStageId.READY.titleId,
        currentStageTitleEn = StartupStageId.READY.titleEn,
        currentItemLabelId = "Masuk dalam mode aman",
        currentItemLabelEn = "Continuing in safe fallback mode",
      )
  }

  suspend fun retryStartup(
    hooks: StartupExecutionHooks,
    timeoutMs: Long = 15_000L,
  ): DrxStartupEngineState {
    runMutex.withLock {
      hasCompletedOrRunning = false
    }
    return startIfNeeded(hooks = hooks, forceReplayForTest = true, timeoutMs = timeoutMs)
  }

  suspend fun startIfNeeded(
    hooks: StartupExecutionHooks,
    forceReplayForTest: Boolean = false,
    timeoutMs: Long = 15_000L,
  ): DrxStartupEngineState {
    runMutex.withLock {
      val current = _state.value
      if (!forceReplayForTest && (hasCompletedOrRunning || current.hasDismissedToDashboard || current.isMandatoryReady)) {
        return current
      }
      hasCompletedOrRunning = true
    }

    val startedAtMs = System.currentTimeMillis()
    val nextRunId = _state.value.runId + 1L
    val deviceProfile = withContext(ioDispatcher) { runCatching { hooks.inspectDeviceProfile() }.getOrDefault(StartupDeviceProfile()) }

    val stage1Tasks = stage1Specs(hooks)
    val stage2Tasks = stage2Specs(hooks)
    val stage3Tasks = stage3Specs(hooks)
    val stage4Tasks = stage4Specs(hooks)
    val allTasks = stage1Tasks + stage2Tasks + stage3Tasks + stage4Tasks

    val initialStages =
      listOf(
        StartupStageProgress(
          stageId = StartupStageId.UPDATE_CHECK,
          status = StartupStepStatus.RUNNING,
          subTasks = stage1Tasks.map { it.spec },
          activeItemLabelId = "Memeriksa Version DRX...",
          activeItemLabelEn = "Checking DRX Version...",
        ),
        StartupStageProgress(
          stageId = StartupStageId.LOAD_DATA,
          status = StartupStepStatus.PENDING,
          subTasks = stage2Tasks.map { it.spec },
        ),
        StartupStageProgress(
          stageId = StartupStageId.LOAD_UI,
          status = StartupStepStatus.PENDING,
          subTasks = stage3Tasks.map { it.spec },
        ),
        StartupStageProgress(
          stageId = StartupStageId.LOAD_FEATURES,
          status = StartupStepStatus.PENDING,
          subTasks = stage4Tasks.map { it.spec },
        ),
      )

    _state.value =
      DrxStartupEngineState(
        runId = nextRunId,
        isStarted = true,
        isRunning = true,
        isMandatoryReady = false,
        isSystemReady = false,
        hasDismissedToDashboard = false,
        progress = 0.03f,
        currentStage = StartupStageId.UPDATE_CHECK,
        currentStageTitleId = StartupStageId.UPDATE_CHECK.titleId,
        currentStageTitleEn = StartupStageId.UPDATE_CHECK.titleEn,
        currentItemLabelId = "Memeriksa Version DRX...",
        currentItemLabelEn = "Checking DRX Version...",
        deviceProfile = deviceProfile,
        updateOutcome = StartupUpdateOutcome(),
        stages = initialStages,
        diagnosticLogs = emptyList(),
        totalElapsedMs = 0L,
        hasTimedOut = false,
        startupErrorMessage = null,
      )

    val totalWeight = allTasks.sumOf { it.spec.weight.toDouble() }.toFloat().coerceAtLeast(1f)
    val maxConcurrency = deviceProfile.tier.maxParallelTasks.coerceIn(1, 4)

    return withContext(ioDispatcher) {
      val effectiveTimeoutMs = timeoutMs.coerceAtLeast(250L)
      try {
        val completedWithinTimeout =
          withTimeoutOrNull(effectiveTimeoutMs) {
            // STAGE 1: PEMERIKSAAN PEMBARUAN (sequential due to strict causal order)
            executeStageTasks(
              stageId = StartupStageId.UPDATE_CHECK,
              tasks = stage1Tasks,
              deviceProfile = deviceProfile,
              parallelLimit = 1,
              totalWeight = totalWeight,
            )

            // STAGE 2: MEMUAT DATA (parallel adaptive to CPU/RAM tier)
            executeStageTasks(
              stageId = StartupStageId.LOAD_DATA,
              tasks = stage2Tasks,
              deviceProfile = deviceProfile,
              parallelLimit = maxConcurrency,
              totalWeight = totalWeight,
            )

            // STAGE 3: MEMUAT TAMPILAN (parallel adaptive to CPU/RAM tier)
            executeStageTasks(
              stageId = StartupStageId.LOAD_UI,
              tasks = stage3Tasks,
              deviceProfile = deviceProfile,
              parallelLimit = maxConcurrency,
              totalWeight = totalWeight,
            )

            // STAGE 4: MEMUAT FITUR (parallel adaptive, optional failures isolated)
            executeStageTasks(
              stageId = StartupStageId.LOAD_FEATURES,
              tasks = stage4Tasks,
              deviceProfile = deviceProfile,
              parallelLimit = maxConcurrency,
              totalWeight = totalWeight,
            )
            true
          } == true

        val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
        if (!completedWithinTimeout) {
          val timeoutState =
            stateMutationMutex.withLock {
              val s = _state.value
              val entry =
                StartupDiagnosticEntry(
                  timestampMs = System.currentTimeMillis(),
                  stageId = s.currentStage,
                  component = "StartupWatchdog",
                  status = StartupStepStatus.WARNING_FALLBACK,
                  message = "Startup timeout exceeded (${effectiveTimeoutMs}ms)",
                )
              val next =
                s.copy(
                  isRunning = false,
                  hasTimedOut = true,
                  startupErrorMessage = "Initialization timed out after ${effectiveTimeoutMs / 1000L}s",
                  diagnosticLogs = (s.diagnosticLogs + entry).takeLast(40),
                  totalElapsedMs = elapsed,
                )
              _state.value = next
              next
            }
          runMutex.withLock { hasCompletedOrRunning = false }
          writeDiagnosticSummaryToDisk(timeoutState)
          return@withContext timeoutState
        }

        val finalState =
          stateMutationMutex.withLock {
            val s = _state.value
            val readyState =
              s.copy(
                isRunning = false,
                isMandatoryReady = true,
                isSystemReady = true,
                progress = 1f,
                currentStage = StartupStageId.READY,
                currentStageTitleId = StartupStageId.READY.titleId,
                currentStageTitleEn = StartupStageId.READY.titleEn,
                currentItemLabelId = "DRX SYSTEM READY",
                currentItemLabelEn = "DRX SYSTEM READY",
                totalElapsedMs = elapsed,
                hasTimedOut = false,
                startupErrorMessage = null,
              )
            _state.value = readyState
            readyState
          }

        writeDiagnosticSummaryToDisk(finalState)
        finalState
      } catch (ce: CancellationException) {
        runMutex.withLock { hasCompletedOrRunning = false }
        throw ce
      } catch (t: Throwable) {
        val elapsed = (System.currentTimeMillis() - startedAtMs).coerceAtLeast(1L)
        val errMsg = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
        val errState =
          stateMutationMutex.withLock {
            val s = _state.value
            val entry =
              StartupDiagnosticEntry(
                timestampMs = System.currentTimeMillis(),
                stageId = s.currentStage,
                component = "StartupEngine",
                status = StartupStepStatus.WARNING_FALLBACK,
                message = errMsg,
                throwableClass = t::class.java.simpleName,
              )
            val next =
              s.copy(
                isRunning = false,
                hasTimedOut = false,
                startupErrorMessage = errMsg,
                diagnosticLogs = (s.diagnosticLogs + entry).takeLast(40),
                totalElapsedMs = elapsed,
              )
            _state.value = next
            next
          }
        runMutex.withLock { hasCompletedOrRunning = false }
        writeDiagnosticSummaryToDisk(errState)
        errState
      }
    }
  }

  private suspend fun executeStageTasks(
    stageId: StartupStageId,
    tasks: List<ExecutableTask>,
    deviceProfile: StartupDeviceProfile,
    parallelLimit: Int,
    totalWeight: Float,
  ) {
    stateMutationMutex.withLock {
      val s = _state.value
      val firstTask = tasks.firstOrNull()?.spec
      val updatedStages =
        s.stages.map { st ->
          if (st.stageId == stageId) {
            st.copy(
              status = StartupStepStatus.RUNNING,
              activeItemLabelId = firstTask?.labelId ?: stageId.titleId,
              activeItemLabelEn = firstTask?.labelEn ?: stageId.titleEn,
            )
          } else {
            st
          }
        }
      _state.value =
        s.copy(
          currentStage = stageId,
          currentStageTitleId = stageId.titleId,
          currentStageTitleEn = stageId.titleEn,
          currentItemLabelId = firstTask?.labelId ?: stageId.titleId,
          currentItemLabelEn = firstTask?.labelEn ?: stageId.titleEn,
          stages = updatedStages,
        )
    }

    if (parallelLimit <= 1 || tasks.size <= 1) {
      for (task in tasks) {
        runSingleTask(task, deviceProfile, totalWeight)
      }
    } else {
      val semaphore = Semaphore(parallelLimit)
      coroutineScope {
        tasks.map { task ->
          async {
            semaphore.withPermit {
              runSingleTask(task, deviceProfile, totalWeight)
            }
          }
        }.awaitAll()
      }
    }

    stateMutationMutex.withLock {
      val s = _state.value
      val stageObj = s.stages.firstOrNull { it.stageId == stageId }
      val stageFinalStatus =
        when {
          stageObj == null -> StartupStepStatus.SUCCESS
          stageObj.subTasks.any { it.status == StartupStepStatus.FAILED_OPTIONAL } ->
            StartupStepStatus.WARNING_FALLBACK
          stageObj.subTasks.any { it.status == StartupStepStatus.WARNING_FALLBACK } ->
            StartupStepStatus.WARNING_FALLBACK
          else -> StartupStepStatus.SUCCESS
        }
      val updatedStages =
        s.stages.map { st ->
          if (st.stageId == stageId) st.copy(status = stageFinalStatus) else st
        }
      _state.value = s.copy(stages = updatedStages)
    }
  }

  private suspend fun runSingleTask(
    task: ExecutableTask,
    deviceProfile: StartupDeviceProfile,
    totalWeight: Float,
  ) {
    stateMutationMutex.withLock {
      val s = _state.value
      val updatedStages =
        s.stages.map { st ->
          if (st.stageId == task.stageId) {
            st.copy(
              activeItemLabelId = task.spec.labelId,
              activeItemLabelEn = task.spec.labelEn,
              subTasks =
                st.subTasks.map { sub ->
                  if (sub.key == task.spec.key) sub.copy(status = StartupStepStatus.RUNNING) else sub
                },
            )
          } else {
            st
          }
        }
      _state.value =
        s.copy(
          currentItemLabelId = task.spec.labelId,
          currentItemLabelEn = task.spec.labelEn,
          stages = updatedStages,
        )
    }

    val t0 = System.currentTimeMillis()
    var resultStatus: StartupStepStatus
    var detail = ""
    var thrown: Throwable? = null

    try {
      val (status, msg) = task.run(deviceProfile)
      resultStatus = status
      detail = msg
    } catch (ce: CancellationException) {
      throw ce
    } catch (t: Throwable) {
      thrown = t
      resultStatus =
        if (task.spec.isOptional) StartupStepStatus.FAILED_OPTIONAL
        else StartupStepStatus.WARNING_FALLBACK
      detail = t.message?.takeIf { it.isNotBlank() } ?: t::class.java.simpleName
      Log.w("DrxSmartStartup", "Task ${task.spec.key} failed safely: $detail", t)
    }

    val duration = (System.currentTimeMillis() - t0).coerceAtLeast(0L)

    stateMutationMutex.withLock {
      val s = _state.value
      val updatedStages =
        s.stages.map { st ->
          if (st.stageId == task.stageId) {
            st.copy(
              subTasks =
                st.subTasks.map { sub ->
                  if (sub.key == task.spec.key) {
                    sub.copy(status = resultStatus, detail = detail, durationMs = duration)
                  } else {
                    sub
                  }
                }
            )
          } else {
            st
          }
        }

      val completedWeight =
        updatedStages
          .flatMap { it.subTasks }
          .filter { it.status != StartupStepStatus.PENDING && it.status != StartupStepStatus.RUNNING }
          .sumOf { it.weight.toDouble() }
          .toFloat()
      // Never hit 1.0f before ALL stages finish and isMandatoryReady flips true.
      val computedProgress = (completedWeight / totalWeight).coerceIn(0.03f, 0.98f)

      val nextLogs =
        if (thrown != null || resultStatus == StartupStepStatus.FAILED_OPTIONAL || resultStatus == StartupStepStatus.WARNING_FALLBACK) {
          val entry =
            StartupDiagnosticEntry(
              timestampMs = System.currentTimeMillis(),
              stageId = task.stageId,
              component = task.spec.labelEn,
              status = resultStatus,
              message = detail.ifBlank { "Fallback/optional issue on ${task.spec.key}" },
              throwableClass = thrown?.let { it::class.java.simpleName },
            )
          (s.diagnosticLogs + entry).takeLast(40)
        } else {
          s.diagnosticLogs
        }

      _state.value =
        s.copy(
          progress = computedProgress,
          stages = updatedStages,
          diagnosticLogs = nextLogs,
        )
    }
  }

  private fun stage1Specs(hooks: StartupExecutionHooks): List<ExecutableTask> =
    listOf(
      ExecutableTask(
        stageId = StartupStageId.UPDATE_CHECK,
        spec =
          StartupSubTaskState(
            key = "pkg_info",
            labelId = "Memeriksa Version DRX",
            labelEn = "Checking DRX Version",
            isOptional = false,
            weight = 1.2f,
          ),
      ) {
        val (verName, verCode) = hooks.readInstalledPackageVersion()
        stateMutationMutex.withLock {
          val cur = _state.value
          _state.value =
            cur.copy(
              updateOutcome =
                cur.updateOutcome.copy(
                  installedVersionName = verName,
                  installedVersionCode = verCode,
                )
            )
        }
        StartupStepStatus.SUCCESS to "v$verName (#$verCode)"
      },
      ExecutableTask(
        stageId = StartupStageId.UPDATE_CHECK,
        spec =
          StartupSubTaskState(
            key = "internet_check",
            labelId = "Memeriksa koneksi internet",
            labelEn = "Checking internet connection",
            isOptional = false,
            weight = 1.0f,
          ),
      ) {
        val online = hooks.isInternetAvailable()
        stateMutationMutex.withLock {
          val cur = _state.value
          _state.value =
            cur.copy(
              updateOutcome = cur.updateOutcome.copy(isOnline = online)
            )
        }
        if (online) {
          StartupStepStatus.SUCCESS to "Online"
        } else {
          StartupStepStatus.WARNING_FALLBACK to "Offline (menggunakan konfigurasi lokal)"
        }
      },
      ExecutableTask(
        stageId = StartupStageId.UPDATE_CHECK,
        spec =
          StartupSubTaskState(
            key = "manifest_compare",
            labelId = "Memeriksa update manifest & membandingkan versi",
            labelEn = "Checking update manifest & comparing version",
            isOptional = true,
            weight = 2.0f,
          ),
      ) {
        val snap = hooks.checkUpdateManifestAndCompare()
        val outcome = evaluateUpdateOutcome(snap)
        stateMutationMutex.withLock {
          val cur = _state.value
          _state.value = cur.copy(updateOutcome = outcome)
        }
        when (outcome.comparison) {
          StartupUpdateComparisonResult.UP_TO_DATE,
          StartupUpdateComparisonResult.INSTALLED_NEWER_NO_DOWNGRADE,
          StartupUpdateComparisonResult.UPDATE_AVAILABLE ->
            StartupStepStatus.SUCCESS to outcome.statusMessageId
          StartupUpdateComparisonResult.OFFLINE_LOCAL_FALLBACK,
          StartupUpdateComparisonResult.REMOTE_ERROR_CONTINUING ->
            StartupStepStatus.WARNING_FALLBACK to outcome.statusMessageId
          StartupUpdateComparisonResult.CHECKING ->
            StartupStepStatus.WARNING_FALLBACK to "Pemeriksaan dibatasi waktu; melanjutkan dengan konfigurasi lokal"
        }
      },
      ExecutableTask(
        stageId = StartupStageId.UPDATE_CHECK,
        spec =
          StartupSubTaskState(
            key = "update_reconcile",
            labelId = "Sinkronisasi status pembaruan & cache",
            labelEn = "Syncing update state & cache",
            isOptional = true,
            weight = 1.0f,
          ),
      ) {
        val installedVc = _state.value.updateOutcome.installedVersionCode
        hooks.reconcileStaleUpdateState(installedVc)
        StartupStepStatus.SUCCESS to "Synced for #$installedVc"
      },
    )

  private fun stage2Specs(hooks: StartupExecutionHooks): List<ExecutableTask> =
    listOf(
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "app_config",
            labelId = "Application Configuration",
            labelEn = "Application Configuration",
            isOptional = false,
            weight = 1.0f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.loadApplicationConfig(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "user_prefs",
            labelId = "User Preferences & Theme Configuration",
            labelEn = "User Preferences & Theme Configuration",
            isOptional = false,
            weight = 1.2f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.loadUserPreferencesAndTheme() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "game_db",
            labelId = "Game Database & Game Profiles",
            labelEn = "Game Database & Game Profiles",
            isOptional = false,
            weight = 1.8f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.loadGameDatabaseAndProfiles(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "notif_data",
            labelId = "Notification Data",
            labelEn = "Notification Data",
            isOptional = true,
            weight = 1.0f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.loadNotificationData() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "update_config",
            labelId = "Update Configuration",
            labelEn = "Update Configuration",
            isOptional = true,
            weight = 1.0f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.loadUpdateConfiguration() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_DATA,
        spec =
          StartupSubTaskState(
            key = "local_storage",
            labelId = "Local Storage & Session Data",
            labelEn = "Local Storage & Session Data",
            isOptional = true,
            weight = 1.2f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.loadLocalStorageAndSessions(profile) },
    )

  private fun stage3Specs(hooks: StartupExecutionHooks): List<ExecutableTask> =
    listOf(
      ExecutableTask(
        stageId = StartupStageId.LOAD_UI,
        spec =
          StartupSubTaskState(
            key = "main_dashboard_nav",
            labelId = "Main Dashboard & Navigation System",
            labelEn = "Main Dashboard & Navigation System",
            isOptional = false,
            weight = 1.3f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.prepareMainDashboardAndNavigation(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_UI,
        spec =
          StartupSubTaskState(
            key = "game_library_ui",
            labelId = "Game Library Interface",
            labelEn = "Game Library Interface",
            isOptional = true,
            weight = 1.2f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.prepareGameLibraryInterface(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_UI,
        spec =
          StartupSubTaskState(
            key = "tools_settings_profile",
            labelId = "Tools, Settings & Profile Interface",
            labelEn = "Tools, Settings & Profile Interface",
            isOptional = true,
            weight = 1.1f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.prepareToolsSettingsProfileInterfaces(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_UI,
        spec =
          StartupSubTaskState(
            key = "floating_hud_sidebar",
            labelId = "Floating HUD Interface & Floating Sidebar",
            labelEn = "Floating HUD Interface & Floating Sidebar",
            isOptional = true,
            weight = 0.9f,
          ),
      ) { profile -> hooks.prepareFloatingHudAndSidebar(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_UI,
        spec =
          StartupSubTaskState(
            key = "update_center_ui",
            labelId = "Update Center Interface",
            labelEn = "Update Center Interface",
            isOptional = true,
            weight = 0.8f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.prepareUpdateCenterInterface() },
    )

  private fun stage4Specs(hooks: StartupExecutionHooks): List<ExecutableTask> =
    listOf(
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "telemetry_monitors",
            labelId = "CPU, RAM, Battery & FPS Monitoring",
            labelEn = "CPU, RAM, Battery & FPS Monitoring",
            isOptional = true,
            weight = 1.2f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.initCpuRamBatteryFpsMonitoring(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "game_detection_session",
            labelId = "DRX Game Detection & Game Session Tracker",
            labelEn = "DRX Game Detection & Game Session Tracker",
            isOptional = true,
            weight = 1.1f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.initGameDetectionAndSessionTracker() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "diagnostic_engine",
            labelId = "Diagnostic Engine",
            labelEn = "Diagnostic Engine",
            isOptional = true,
            weight = 1.3f,
          ),
      ) { profile -> StartupStepStatus.SUCCESS to hooks.initDiagnosticEngine(profile) },
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "focus_notif_activity",
            labelId = "Gaming Focus Mode, Notification Center & Activity Tracker",
            labelEn = "Gaming Focus Mode, Notification Center & Activity Tracker",
            isOptional = true,
            weight = 1.0f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.initFocusModeAndNotifications() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "lazy_media_hud",
            labelId = "Screenshot, Screen Recorder & DRX Control Island",
            labelEn = "Screenshot, Screen Recorder & DRX Control Island",
            isOptional = true,
            weight = 0.8f,
          ),
      ) { hooks.initLazyMediaAndControlIsland() },
      ExecutableTask(
        stageId = StartupStageId.LOAD_FEATURES,
        spec =
          StartupSubTaskState(
            key = "update_manager_feature",
            labelId = "Update Manager",
            labelEn = "Update Manager",
            isOptional = true,
            weight = 0.8f,
          ),
      ) { StartupStepStatus.SUCCESS to hooks.initUpdateManagerFeature() },
    )

  private fun evaluateUpdateOutcome(snap: StartupUpdateCheckSnapshot): StartupUpdateOutcome {
    val installedVc = snap.installedVersionCode
    val latestVc = snap.latestVersionCode ?: installedVc
    val latestName = snap.latestVersionName?.takeIf { it.isNotBlank() } ?: snap.installedVersionName

    val hasError =
      snap.errorKind != OtaFetchErrorKind.NONE ||
        snap.pipelineState == DrxUpdatePipelineState.FAILED ||
        snap.pipelineState == DrxUpdatePipelineState.OFFLINE

    return when {
      !snap.isOnline || snap.pipelineState == DrxUpdatePipelineState.OFFLINE ->
        StartupUpdateOutcome(
          installedVersionName = snap.installedVersionName,
          installedVersionCode = installedVc,
          latestVersionName = latestName,
          latestVersionCode = latestVc,
          comparison = StartupUpdateComparisonResult.OFFLINE_LOCAL_FALLBACK,
          isOnline = false,
          hasUpdateAvailable = false,
          isMandatoryUpdate = false,
          statusMessageId = "Offline: konfigurasi lokal digunakan (v${snap.installedVersionName})",
          statusMessageEn = "Offline: using local config (v${snap.installedVersionName})",
        )
      hasError && snap.errorKind != OtaFetchErrorKind.NO_RELEASE_YET && snap.errorKind != OtaFetchErrorKind.NO_STABLE_RELEASE ->
        StartupUpdateOutcome(
          installedVersionName = snap.installedVersionName,
          installedVersionCode = installedVc,
          latestVersionName = latestName,
          latestVersionCode = latestVc,
          comparison = StartupUpdateComparisonResult.REMOTE_ERROR_CONTINUING,
          isOnline = snap.isOnline,
          hasUpdateAvailable = false,
          isMandatoryUpdate = false,
          statusMessageId = "Server update bermasalah (${snap.errorKind.name}); melanjutkan dengan konfigurasi lokal",
          statusMessageEn = "Update server unavailable (${snap.errorKind.name}); continuing locally",
        )
      snap.latestVersionCode != null && snap.latestVersionCode < installedVc ->
        StartupUpdateOutcome(
          installedVersionName = snap.installedVersionName,
          installedVersionCode = installedVc,
          latestVersionName = latestName,
          latestVersionCode = snap.latestVersionCode,
          comparison = StartupUpdateComparisonResult.INSTALLED_NEWER_NO_DOWNGRADE,
          isOnline = snap.isOnline,
          hasUpdateAvailable = false,
          isMandatoryUpdate = false,
          statusMessageId = "Versi terpasang (v${snap.installedVersionName}) lebih baru; downgrade dilewati",
          statusMessageEn = "Installed build (v${snap.installedVersionName}) is newer; no downgrade",
        )
      snap.latestVersionCode != null &&
        snap.latestVersionCode > installedVc &&
        snap.hasValidUpdatePayload &&
        (snap.pipelineState == DrxUpdatePipelineState.AVAILABLE ||
          snap.pipelineState == DrxUpdatePipelineState.READY_TO_INSTALL) ->
        StartupUpdateOutcome(
          installedVersionName = snap.installedVersionName,
          installedVersionCode = installedVc,
          latestVersionName = latestName,
          latestVersionCode = snap.latestVersionCode,
          comparison = StartupUpdateComparisonResult.UPDATE_AVAILABLE,
          isOnline = snap.isOnline,
          hasUpdateAvailable = true,
          isMandatoryUpdate = snap.policyState == UpdateOfferPolicyState.MANDATORY_REQUIRED,
          statusMessageId = "Pembaruan tersedia: v$latestName (#$latestVc)",
          statusMessageEn = "Update available: v$latestName (#$latestVc)",
        )
      else ->
        StartupUpdateOutcome(
          installedVersionName = snap.installedVersionName,
          installedVersionCode = installedVc,
          latestVersionName = latestName,
          latestVersionCode = latestVc,
          comparison = StartupUpdateComparisonResult.UP_TO_DATE,
          isOnline = snap.isOnline,
          hasUpdateAvailable = false,
          isMandatoryUpdate = false,
          statusMessageId = "Versi terbaru terpasang (v${snap.installedVersionName} • #$installedVc)",
          statusMessageEn = "Up to date (v${snap.installedVersionName} • #$installedVc)",
        )
    }
  }

  private fun writeDiagnosticSummaryToDisk(state: DrxStartupEngineState) {
    runCatching {
      val dir = logDirProvider() ?: return
      if (!dir.exists()) dir.mkdirs()
      val file = File(dir, "drx-startup-diagnostics.log")
      val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
      val sb = StringBuilder()
      sb.appendLine(
        "=== DRX SMART STARTUP RUN #${state.runId} @ ${fmt.format(Date())} " +
          "(v${state.updateOutcome.installedVersionName} #${state.updateOutcome.installedVersionCode}, " +
          "${state.deviceProfile.tier.name}, ${state.deviceProfile.cpuCoreCount} cores, " +
          "${state.deviceProfile.availRamMb}/${state.deviceProfile.totalRamMb} MB RAM, " +
          "elapsed=${state.totalElapsedMs}ms) ==="
      )
      sb.appendLine("Update: ${state.updateOutcome.comparison} - ${state.updateOutcome.statusMessageEn}")
      state.stages.forEach { st ->
        sb.appendLine("[Stage ${st.stageId.orderIndex}: ${st.stageId.titleEn}] -> ${st.status}")
        st.subTasks.forEach { sub ->
          sb.appendLine("  - ${sub.labelEn}: ${sub.status} (${sub.durationMs}ms) ${sub.detail}")
        }
      }
      if (state.diagnosticLogs.isNotEmpty()) {
        sb.appendLine("Diagnostics / Fallbacks:")
        state.diagnosticLogs.forEach { d ->
          sb.appendLine("  * [${d.stageId}] ${d.component} (${d.status}): ${d.message}")
        }
      }
      sb.appendLine()
      // Keep bounded (~32 KB max) so log file never grows unbounded
      if (file.exists() && file.length() > 32_768L) {
        file.writeText(sb.toString())
      } else {
        file.appendText(sb.toString())
      }
    }
  }

  companion object {
    fun initialStages(): List<StartupStageProgress> =
      listOf(
        StartupStageProgress(stageId = StartupStageId.UPDATE_CHECK),
        StartupStageProgress(stageId = StartupStageId.LOAD_DATA),
        StartupStageProgress(stageId = StartupStageId.LOAD_UI),
        StartupStageProgress(stageId = StartupStageId.LOAD_FEATURES),
      )
  }
}
