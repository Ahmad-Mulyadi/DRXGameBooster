package com.example

import android.app.Application
import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DrxDatabase
import com.example.data.db.GameEntity
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxPreferences
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxSmartStartupEngine
import com.example.system.DrxStartupEngineState
import com.example.system.OtaFetchErrorKind
import com.example.system.StartupDeviceProfile
import com.example.system.StartupExecutionHooks
import com.example.system.StartupPerformanceTier
import com.example.system.StartupStageId
import com.example.system.StartupStageProgress
import com.example.system.StartupStepStatus
import com.example.system.StartupSubTaskState
import com.example.system.StartupUpdateCheckSnapshot
import com.example.system.StartupUpdateComparisonResult
import com.example.system.StartupUpdateOutcome
import com.example.ui.screens.DrxCinematicIntroOverlay
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateViewModel
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV1525SmartStartupTests {

  @get:Rule val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  private fun <T : ViewModel> obtainVm(app: Application, clazz: Class<T>): T =
    ViewModelProvider(viewModelStore, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[clazz]

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  private fun baseHooks(
    deviceProfile: StartupDeviceProfile =
      StartupDeviceProfile(
        cpuCoreCount = 8,
        totalRamMb = 8192L,
        availRamMb = 4096L,
        isLowRamDevice = false,
        availStorageMb = 10240L,
        isLowStorage = false,
        tier = StartupPerformanceTier.HIGH_PERFORMANCE,
      ),
    installedVersion: Pair<String, Int> = "1.52.5" to 16,
    isOnline: Boolean = true,
    updateSnapshot: StartupUpdateCheckSnapshot =
      StartupUpdateCheckSnapshot(
        installedVersionName = installedVersion.first,
        installedVersionCode = installedVersion.second,
        latestVersionName = installedVersion.first,
        latestVersionCode = installedVersion.second,
        isOnline = isOnline,
        pipelineState =
          if (isOnline) DrxUpdatePipelineState.UP_TO_DATE else DrxUpdatePipelineState.OFFLINE,
        policyState = UpdateOfferPolicyState.NONE,
        hasValidUpdatePayload = false,
        errorKind = if (isOnline) OtaFetchErrorKind.NONE else OtaFetchErrorKind.OFFLINE,
      ),
    onReconcile: suspend (Int) -> Unit = {},
    loadDbHook: suspend (StartupDeviceProfile) -> String = { "3 games • 1 profiles" },
    loadNotifHook: suspend () -> String = { "0 alerts • 0 reminders" },
    initTelemetryHook: suspend (StartupDeviceProfile) -> String = { "60 UI FPS • 4096MB free" },
    stage2ConcurrencyTracker: (() -> Unit)? = null,
  ): StartupExecutionHooks =
    StartupExecutionHooks(
      inspectDeviceProfile = { deviceProfile },
      readInstalledPackageVersion = { installedVersion },
      isInternetAvailable = { isOnline },
      checkUpdateManifestAndCompare = { updateSnapshot },
      reconcileStaleUpdateState = onReconcile,
      loadApplicationConfig = { profile ->
        stage2ConcurrencyTracker?.invoke()
        "Room v11 (open) • ${profile.tier.labelEn}"
      },
      loadUserPreferencesAndTheme = {
        stage2ConcurrencyTracker?.invoke()
        "DRX_CLASSIC • INDONESIAN"
      },
      loadGameDatabaseAndProfiles = { profile ->
        stage2ConcurrencyTracker?.invoke()
        loadDbHook(profile)
      },
      loadNotificationData = {
        stage2ConcurrencyTracker?.invoke()
        loadNotifHook()
      },
      loadUpdateConfiguration = {
        stage2ConcurrencyTracker?.invoke()
        "OTA=Ahmad-Mulyadi/DRXGameBooster"
      },
      loadLocalStorageAndSessions = { _ ->
        stage2ConcurrencyTracker?.invoke()
        "0 sessions • 32KB cache"
      },
      prepareMainDashboardAndNavigation = { "DRXGameBooster • 5 tabs" },
      prepareGameLibraryInterface = { "3 games • 3 icons cached" },
      prepareToolsSettingsProfileInterfaces = { "4 perms • 5 EQ bands" },
      prepareFloatingHudAndSidebar = { StartupStepStatus.DEFERRED_ON_DEMAND to "On-demand lightweight ready" },
      prepareUpdateCenterInterface = { "Catalog v1.52.5 ready" },
      initCpuRamBatteryFpsMonitoring = initTelemetryHook,
      initGameDetectionAndSessionTracker = { "Manual/Intent detection ready" },
      initDiagnosticEngine = { "Assistant, Security & GameMode ready" },
      initFocusModeAndNotifications = { "Focus standby" },
      initLazyMediaAndControlIsland = { StartupStepStatus.DEFERRED_ON_DEMAND to "Screen Recorder & HUD deferred" },
      initUpdateManagerFeature = { "Installer standby" },
    )

  @Test
  fun `scenario 1 and 2 first-time startup and up-to-date normal startup complete all 4 stages`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = DrxPreferences(context)
    val reconciledCode = AtomicInteger(-1)
    val engine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)

    val result =
      engine.startIfNeeded(
        baseHooks(
          onReconcile = { vc -> reconciledCode.set(vc) },
        )
      )

    assertEquals(1L, result.runId)
    assertTrue(result.isMandatoryReady)
    assertTrue(result.isSystemReady)
    assertFalse(result.isRunning)
    assertEquals(1f, result.progress, 0.0001f)
    assertEquals(StartupStageId.READY, result.currentStage)
    assertEquals(16, reconciledCode.get())
    assertEquals(StartupUpdateComparisonResult.UP_TO_DATE, result.updateOutcome.comparison)
    assertFalse(result.updateOutcome.hasUpdateAvailable)
    assertFalse(result.updateOutcome.isMandatoryUpdate)
    assertEquals(4, result.stages.size)
    assertTrue(result.stages.all { it.status == StartupStepStatus.SUCCESS })
    // Verify DrxPreferences readable for first-time session
    assertEquals("DRX_DEFAULT", prefs.prefsFlow.first().themePreset.name)
  }

  @Test
  fun `scenario 3 detects newer update available and never triggers downgrade when installed is newer`() = runBlocking {
    // 3A: Newer update available (17 > 16)
    val engineUpgrade = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    val upgradeState =
      engineUpgrade.startIfNeeded(
        baseHooks(
          installedVersion = "1.52.5" to 16,
          updateSnapshot =
            StartupUpdateCheckSnapshot(
              installedVersionName = "1.52.5",
              installedVersionCode = 16,
              latestVersionName = "1.53.0",
              latestVersionCode = 17,
              isOnline = true,
              pipelineState = DrxUpdatePipelineState.AVAILABLE,
              policyState = UpdateOfferPolicyState.OPTIONAL_OFFER_1,
              hasValidUpdatePayload = true,
              errorKind = OtaFetchErrorKind.NONE,
            ),
        )
      )
    assertEquals(StartupUpdateComparisonResult.UPDATE_AVAILABLE, upgradeState.updateOutcome.comparison)
    assertTrue(upgradeState.updateOutcome.hasUpdateAvailable)
    assertFalse(upgradeState.updateOutcome.isMandatoryUpdate)
    assertEquals(17, upgradeState.updateOutcome.latestVersionCode)

    // 3B: Installed build is newer than server (19 > 16) -> never ask for downgrade
    val engineNewer = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    val newerState =
      engineNewer.startIfNeeded(
        baseHooks(
          installedVersion = "1.54.0-dev" to 19,
          updateSnapshot =
            StartupUpdateCheckSnapshot(
              installedVersionName = "1.54.0-dev",
              installedVersionCode = 19,
              latestVersionName = "1.52.5",
              latestVersionCode = 16,
              isOnline = true,
              pipelineState = DrxUpdatePipelineState.UP_TO_DATE,
              policyState = UpdateOfferPolicyState.NONE,
              hasValidUpdatePayload = true,
              errorKind = OtaFetchErrorKind.NONE,
            ),
        )
      )
    assertEquals(
      StartupUpdateComparisonResult.INSTALLED_NEWER_NO_DOWNGRADE,
      newerState.updateOutcome.comparison,
    )
    assertFalse(newerState.updateOutcome.hasUpdateAvailable)
    assertFalse(newerState.updateOutcome.isMandatoryUpdate)
  }

  @Test
  fun `scenario 4 offline and HTTP 404 errors use local fallback and never block startup`() = runBlocking {
    // 4A: Offline
    val offlineEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    val offlineResult = offlineEngine.startIfNeeded(baseHooks(isOnline = false))
    assertEquals(StartupUpdateComparisonResult.OFFLINE_LOCAL_FALLBACK, offlineResult.updateOutcome.comparison)
    assertFalse(offlineResult.updateOutcome.hasUpdateAvailable)
    assertTrue(offlineResult.isMandatoryReady)
    assertEquals(StartupStageId.READY, offlineResult.currentStage)
    assertTrue(offlineResult.diagnosticLogs.isNotEmpty())

    // 4B: HTTP 404
    val errEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    val errResult =
      errEngine.startIfNeeded(
        baseHooks(
          isOnline = true,
          updateSnapshot =
            StartupUpdateCheckSnapshot(
              installedVersionName = "1.52.5",
              installedVersionCode = 16,
              latestVersionName = null,
              latestVersionCode = null,
              isOnline = true,
              pipelineState = DrxUpdatePipelineState.FAILED,
              policyState = UpdateOfferPolicyState.NONE,
              hasValidUpdatePayload = false,
              errorKind = OtaFetchErrorKind.HTTP_404,
              errorDetail = "HTTP 404 Not Found",
            ),
        )
      )
    assertEquals(StartupUpdateComparisonResult.REMOTE_ERROR_CONTINUING, errResult.updateOutcome.comparison)
    assertFalse(errResult.updateOutcome.hasUpdateAvailable)
    assertTrue(errResult.isMandatoryReady)
    assertEquals(1f, errResult.progress, 0.0001f)
    assertEquals(
      StartupStepStatus.WARNING_FALLBACK,
      errResult.stages.first { it.stageId == StartupStageId.UPDATE_CHECK }.status,
    )
  }

  @Test
  fun `scenario 5 empty and populated Room databases are loaded accurately during Stage 2`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      // Empty Room DB check
      val emptyEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
      val emptyResult =
        emptyEngine.startIfNeeded(
          baseHooks(
            loadDbHook = {
              val games = db.gameDao().getAllSnapshot()
              "${games.size} games • empty"
            }
          )
        )
      val emptyDbTask =
        emptyResult.stages
          .first { it.stageId == StartupStageId.LOAD_DATA }
          .subTasks
          .first { it.key == "game_db" }
      assertEquals(StartupStepStatus.SUCCESS, emptyDbTask.status)
      assertEquals("0 games • empty", emptyDbTask.detail)

      // Populated Room DB check
      db.gameDao().upsertGame(
        GameEntity(
          packageName = "com.mobile.legends",
          appName = "Mobile Legends",
          category = "moba",
          isInstalled = true,
          isArchived = false,
        )
      )
      val populatedEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
      val popResult =
        populatedEngine.startIfNeeded(
          baseHooks(
            loadDbHook = {
              val games = db.gameDao().getAllSnapshot()
              "${games.size} games • populated"
            }
          )
        )
      val popDbTask =
        popResult.stages
          .first { it.stageId == StartupStageId.LOAD_DATA }
          .subTasks
          .first { it.key == "game_db" }
      assertEquals(StartupStepStatus.SUCCESS, popDbTask.status)
      assertEquals("1 games • populated", popDbTask.detail)
    } finally {
      db.close()
    }
  }

  @Test
  fun `scenario 6 and 7 low-ram device runs strictly sequential while high-performance runs in parallel`() = runBlocking {
    // 6: Low-RAM constrained -> maxParallelTasks == 1, iconPreloadLimit == 0, enableHeavyWarmups == false
    val lowRamProfile =
      StartupDeviceProfile(
        cpuCoreCount = 4,
        totalRamMb = 2048L,
        availRamMb = 384L,
        isLowRamDevice = true,
        availStorageMb = 1024L,
        isLowStorage = false,
        tier = StartupPerformanceTier.LOW_RAM_CONSTRAINED,
      )
    assertEquals(1, lowRamProfile.tier.maxParallelTasks)
    assertEquals(0, lowRamProfile.tier.iconPreloadLimit)
    assertFalse(lowRamProfile.tier.enableHeavyWarmups)

    val lowActive = AtomicInteger(0)
    val lowPeak = AtomicInteger(0)
    val lowEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    lowEngine.startIfNeeded(
      baseHooks(
        deviceProfile = lowRamProfile,
        stage2ConcurrencyTracker = {
          val cur = lowActive.incrementAndGet()
          lowPeak.updateAndGet { prev -> maxOf(prev, cur) }
          Thread.sleep(10)
          lowActive.decrementAndGet()
        },
      )
    )
    assertEquals(1, lowPeak.get())

    // 7: High-Performance -> maxParallelTasks == 4, iconPreloadLimit == 8, concurrent execution >= 2
    val highProfile =
      StartupDeviceProfile(
        cpuCoreCount = 8,
        totalRamMb = 8192L,
        availRamMb = 4096L,
        isLowRamDevice = false,
        availStorageMb = 8192L,
        isLowStorage = false,
        tier = StartupPerformanceTier.HIGH_PERFORMANCE,
      )
    assertEquals(4, highProfile.tier.maxParallelTasks)
    assertEquals(8, highProfile.tier.iconPreloadLimit)
    assertTrue(highProfile.tier.enableHeavyWarmups)

    val highActive = AtomicInteger(0)
    val highPeak = AtomicInteger(0)
    val highEngine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
    highEngine.startIfNeeded(
      baseHooks(
        deviceProfile = highProfile,
        stage2ConcurrencyTracker = {
          val cur = highActive.incrementAndGet()
          highPeak.updateAndGet { prev -> maxOf(prev, cur) }
          Thread.sleep(40)
          highActive.decrementAndGet()
        },
      )
    )
    assertTrue("Expected parallel execution on HIGH_PERFORMANCE, peak was ${highPeak.get()}", highPeak.get() >= 2)
  }

  @Test
  fun `scenario 8 optional feature failures are isolated, never report SUCCESS, and persist diagnostic log`() =
    runBlocking {
      val tempDir = kotlin.io.path.createTempDirectory("drx_startup_diag_test").toFile()
      try {
        val engine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO, logDirProvider = { tempDir })
        val result =
          engine.startIfNeeded(
            baseHooks(
              loadNotifHook = { throw IllegalStateException("Notification listener reset") },
              initTelemetryHook = { throw RuntimeException("FPS Choreographer unavailable") },
            )
          )

        assertTrue(result.isMandatoryReady)
        assertTrue(result.isSystemReady)
        assertEquals(1f, result.progress, 0.0001f)
        assertTrue(result.diagnosticLogs.size >= 2)

        val notifSub =
          result.stages.first { it.stageId == StartupStageId.LOAD_DATA }.subTasks.first { it.key == "notif_data" }
        assertEquals(StartupStepStatus.FAILED_OPTIONAL, notifSub.status)
        assertTrue(notifSub.detail.contains("Notification listener reset"))

        val fpsSub =
          result.stages
            .first { it.stageId == StartupStageId.LOAD_FEATURES }
            .subTasks
            .first { it.key == "telemetry_monitors" }
        assertEquals(StartupStepStatus.FAILED_OPTIONAL, fpsSub.status)
        assertTrue(fpsSub.detail.contains("FPS Choreographer unavailable"))

        val logFile = File(tempDir, "drx-startup-diagnostics.log")
        assertTrue(logFile.exists())
        val content = logFile.readText()
        assertTrue(content.contains("FAILED_OPTIONAL"))
        assertTrue(content.contains("Notification listener reset"))
        assertTrue(content.contains("FPS Choreographer unavailable"))
      } finally {
        tempDir.deleteRecursively()
      }
    }

  @Test
  fun `scenario 9 lifecycle re-entry runs startup engine strictly once in engine and DrxMainViewModel`() = runBlocking {
    val executionCount = AtomicInteger(0)
    val gate = CompletableDeferred<Unit>()
    val engine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)

    val hooks =
      baseHooks(
        loadDbHook = {
          executionCount.incrementAndGet()
          gate.await()
          "1 game"
        }
      )

    val firstJob = async { engine.startIfNeeded(hooks) }
    delay(40)
    // Concurrent duplicate call while running
    val duplicateDuringRun = async { engine.startIfNeeded(hooks) }
    gate.complete(Unit)
    val states = awaitAll(firstJob, duplicateDuringRun)

    // Subsequent call after completion & after transition dismiss
    val afterDone = engine.startIfNeeded(hooks)
    engine.markTransitionComplete()
    val afterDismiss = engine.startIfNeeded(hooks)

    assertEquals(1, executionCount.get())
    assertEquals(1L, states[0].runId)
    assertEquals(1L, afterDone.runId)
    assertEquals(1L, afterDismiss.runId)
    assertTrue(afterDismiss.hasDismissedToDashboard)

    // Verify ViewModel integration runs once too
    val app = ApplicationProvider.getApplicationContext<Application>()
    val mainVm = obtainVm(app, DrxMainViewModel::class.java)
    val updateVm = obtainVm(app, DrxUpdateViewModel::class.java)

    mainVm.startStartupEngineIfNeeded(updateViewModel = updateVm)
    mainVm.startStartupEngineIfNeeded(updateViewModel = updateVm)

    val deadline = System.currentTimeMillis() + 8_000L
    while (!mainVm.startupEngineState.value.isMandatoryReady && System.currentTimeMillis() < deadline) {
      delay(40)
    }
    assertTrue("Expected ViewModel startup engine to complete", mainVm.startupEngineState.value.isMandatoryReady)
    assertEquals(1L, mainVm.startupEngineState.value.runId)
    mainVm.markStartupTransitionComplete()
    assertTrue(mainVm.startupEngineState.value.hasDismissedToDashboard)
    mainVm.startStartupEngineIfNeeded(updateViewModel = updateVm)
    assertEquals(1L, mainVm.startupEngineState.value.runId)
  }

  @Test
  fun `scenario 10 progress accuracy caps below 100 before mandatory ready and UI renders all 4 stages`() =
    runBlocking {
      val engine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.IO)
      val observedSnapshots = mutableListOf<DrxStartupEngineState>()
      val collectorJob =
        launch(Dispatchers.Unconfined) {
          engine.state.collect { observedSnapshots.add(it) }
        }

      engine.startIfNeeded(baseHooks())
      collectorJob.cancel()

      val nonReady = observedSnapshots.filter { !it.isMandatoryReady }
      assertTrue(nonReady.isNotEmpty())
      assertTrue(nonReady.all { it.progress <= 0.985f })
      assertEquals(1f, engine.state.value.progress, 0.0001f)
      assertTrue(engine.state.value.isMandatoryReady)

      // Compose UI verification with live 4-stage engine state
      var finished = false
      val uiState =
        DrxStartupEngineState(
          runId = 1L,
          isStarted = true,
          isRunning = false,
          isMandatoryReady = true,
          isSystemReady = true,
          progress = 1f,
          currentStage = StartupStageId.READY,
          currentStageTitleId = StartupStageId.READY.titleId,
          currentStageTitleEn = StartupStageId.READY.titleEn,
          currentItemLabelId = "DRX SYSTEM READY",
          currentItemLabelEn = "DRX SYSTEM READY",
          deviceProfile =
            StartupDeviceProfile(
              cpuCoreCount = 8,
              totalRamMb = 8192L,
              availRamMb = 4096L,
              isLowRamDevice = false,
              tier = StartupPerformanceTier.HIGH_PERFORMANCE,
            ),
          updateOutcome =
            StartupUpdateOutcome(
              installedVersionName = "1.52.5",
              installedVersionCode = 16,
              latestVersionName = "1.52.5",
              latestVersionCode = 16,
              comparison = StartupUpdateComparisonResult.UP_TO_DATE,
              isOnline = true,
              statusMessageId = "Versi terbaru terpasang (v1.52.5 • #16)",
              statusMessageEn = "Up to date (v1.52.5 • #16)",
            ),
          stages =
            listOf(
              StartupStageProgress(
                stageId = StartupStageId.UPDATE_CHECK,
                status = StartupStepStatus.SUCCESS,
                subTasks =
                  listOf(
                    StartupSubTaskState("pkg_info", "Memeriksa Version DRX", "Checking DRX Version", StartupStepStatus.SUCCESS)
                  ),
              ),
              StartupStageProgress(
                stageId = StartupStageId.LOAD_DATA,
                status = StartupStepStatus.SUCCESS,
                subTasks =
                  listOf(
                    StartupSubTaskState("game_db", "Game Database & Game Profiles", "Game Database & Game Profiles", StartupStepStatus.SUCCESS)
                  ),
              ),
              StartupStageProgress(
                stageId = StartupStageId.LOAD_UI,
                status = StartupStepStatus.SUCCESS,
              ),
              StartupStageProgress(
                stageId = StartupStageId.LOAD_FEATURES,
                status = StartupStepStatus.WARNING_FALLBACK,
                subTasks =
                  listOf(
                    StartupSubTaskState("telemetry_monitors", "CPU, RAM, Battery & FPS Monitoring", "CPU, RAM, Battery & FPS Monitoring", StartupStepStatus.FAILED_OPTIONAL)
                  ),
              ),
            ),
          diagnosticLogs =
            listOf(
              com.example.system.StartupDiagnosticEntry(
                timestampMs = System.currentTimeMillis(),
                stageId = StartupStageId.LOAD_FEATURES,
                component = "FPS Monitoring",
                status = StartupStepStatus.FAILED_OPTIONAL,
                message = "Optional sensor fallback",
              )
            ),
        )

      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            DrxCinematicIntroOverlay(
              animationsEnabled = false,
              isLowRamDevice = false,
              loadingProgress = uiState.progress,
              loadingStageLabel = "DRX SYSTEM READY",
              isReadyToEnter = true,
              startupState = uiState,
              onFinished = { finished = true },
            )
          }
        }
      }

      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("drx_cinematic_intro_overlay").assertIsDisplayed()
      composeTestRule.onNodeWithTag("intro_version_pill").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_device_profile_pill").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_update_status_badge").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_stages_panel").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_stage_row_UPDATE_CHECK").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_stage_row_LOAD_DATA").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_stage_row_LOAD_UI").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_stage_row_LOAD_FEATURES").assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_diagnostic_summary").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithTag("startup_system_ready_banner").performScrollTo().assertIsDisplayed()
      composeTestRule.onNodeWithText("100%").assertIsDisplayed()
      composeTestRule.onNodeWithTag("skip_intro_animation_button").assertDoesNotExist()
      composeTestRule.waitUntil(timeoutMillis = 2_000L) { finished }
      assertTrue(finished)
    }
}
