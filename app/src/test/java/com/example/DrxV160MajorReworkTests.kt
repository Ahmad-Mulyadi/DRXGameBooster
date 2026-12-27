package com.example

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.AiChatMessageEntity
import com.example.data.db.AiGeneratedImageEntity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.UninstallHistoryEntity
import com.example.data.model.AccountEntitlementRole
import com.example.data.model.AdaptiveDeviceMode
import com.example.data.model.AiStudioAspectRatio
import com.example.data.model.AiStudioResolution
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.DrxUpdatePipelineState
import com.example.data.model.FloatingTriggerStyle
import com.example.data.model.PremiumAccountProfile
import com.example.data.model.PremiumTier
import com.example.data.model.PremiumUiState
import com.example.data.model.PremiumUnlockSource
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.DrxGeminiChatResult
import com.example.data.remote.DrxGeminiClient
import com.example.data.remote.DrxStudioImageResult
import com.example.data.remote.PremiumRepository
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxImageUtils
import com.example.system.DrxPerformanceEngine
import com.example.system.DrxSmartStartupEngine
import com.example.system.DrxStartupEngineState
import com.example.system.DrxUpdateManager
import com.example.system.FloatingLaunchWindowMode
import com.example.system.ForegroundCategory
import com.example.system.OtaFetchErrorKind
import com.example.system.SmartFloatingSessionManager
import com.example.system.SmartFloatingSessionState
import com.example.system.StartupDeviceProfile
import com.example.system.StartupExecutionHooks
import com.example.system.StartupPerformanceTier
import com.example.system.StartupStageId
import com.example.system.StartupStepStatus
import com.example.system.StartupUpdateCheckSnapshot
import com.example.system.SystemTweaksManager
import com.example.ui.screens.DrxCinematicIntroOverlay
import com.example.ui.screens.GamesArchiveSection
import com.example.ui.screens.PremiumScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxAiViewModel
import com.example.ui.viewmodel.DrxBotGenerationState
import com.example.ui.viewmodel.AiStudioGenerationState
import com.example.ui.viewmodel.DrxPremiumViewModel
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV160MajorReworkTests {

  @get:Rule val composeTestRule = createComposeRule()

  @After
  fun cleanup() {
    SmartFloatingSessionManager.resetForTests()
    DrxImageUtils.configureMemoryBudget(false)
  }

  private fun createInMemoryDb(context: Context): DrxDatabase =
    Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java)
      .allowMainThreadQueries()
      .build()

  private fun buildV160TestHooks(
    hangStage1: Boolean = false,
  ): StartupExecutionHooks =
    StartupExecutionHooks(
      inspectDeviceProfile = {
        StartupDeviceProfile(
          cpuCoreCount = 8,
          totalRamMb = 8192L,
          availRamMb = 4096L,
          isLowRamDevice = false,
          availStorageMb = 12000L,
          isLowStorage = false,
          tier = StartupPerformanceTier.HIGH_PERFORMANCE,
        )
      },
      readInstalledPackageVersion = {
        if (hangStage1) {
          delay(5_000L)
        }
        "1.60.0" to 19
      },
      isInternetAvailable = { true },
      checkUpdateManifestAndCompare = {
        StartupUpdateCheckSnapshot(
          installedVersionName = "1.60.0",
          installedVersionCode = 19,
          latestVersionName = "1.60.0",
          latestVersionCode = 19,
          isOnline = true,
          pipelineState = DrxUpdatePipelineState.UP_TO_DATE,
          policyState = UpdateOfferPolicyState.NONE,
          hasValidUpdatePayload = false,
          errorKind = OtaFetchErrorKind.NONE,
        )
      },
      reconcileStaleUpdateState = {},
      loadApplicationConfig = { "Room v13 (open)" },
      loadUserPreferencesAndTheme = { "DRX_CLASSIC • INDONESIAN" },
      loadGameDatabaseAndProfiles = { "4 games • 2 profiles" },
      loadNotificationData = { "0 alerts • 0 reminders" },
      loadUpdateConfiguration = { "OTA ready" },
      loadLocalStorageAndSessions = { "0 sessions" },
      prepareMainDashboardAndNavigation = { "5 tabs ready" },
      prepareGameLibraryInterface = { "4 games cached" },
      prepareToolsSettingsProfileInterfaces = { "Permissions ready" },
      prepareFloatingHudAndSidebar = { StartupStepStatus.DEFERRED_ON_DEMAND to "Gaming Orb ready" },
      prepareUpdateCenterInterface = { "Catalog v1.60.0 ready" },
      initCpuRamBatteryFpsMonitoring = { "Telemetry ready" },
      initGameDetectionAndSessionTracker = { "Detector ready" },
      initDiagnosticEngine = { "Diagnostics ready" },
      initFocusModeAndNotifications = { "Focus Mode ready" },
      initLazyMediaAndControlIsland = { StartupStepStatus.DEFERRED_ON_DEMAND to "Lazy ready" },
      initUpdateManagerFeature = { "Updater ready" },
    )

  @Test
  fun `version 1_60_0 and versionCode 19 are synced across build, catalog, and bundled manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("1.60.0", BuildConfig.VERSION_NAME)
    assertEquals(19, BuildConfig.VERSION_CODE)
    assertEquals("1.60.0", DrxUpdateCatalog.latestVersion)
    assertEquals("1.60.0", DrxUpdateCatalog.entries.first().versionNumber)
    val manifests = DrxUpdateManager(context).loadBundledManifests()
    assertTrue(manifests.isNotEmpty())
    assertEquals("1.60.0", manifests.first().versionName)
    assertEquals(19, manifests.first().versionCode)
  }

  @Test
  fun `room migration 12 to 13 creates uninstall_history, ai_chat_messages, and ai_generated_images`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbFile = File(context.cacheDir, "migration_12_13_test.db")
    if (dbFile.exists()) dbFile.delete()

    val config =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(dbFile.absolutePath)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(12) {
            override fun onCreate(db: SupportSQLiteDatabase) {
              db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `game_profile_automations` (
                  `packageName` TEXT NOT NULL PRIMARY KEY,
                  `appName` TEXT NOT NULL,
                  `enabled` INTEGER NOT NULL,
                  `gamingProfileId` TEXT NOT NULL,
                  `hudLayoutId` TEXT NOT NULL,
                  `fpsMonitorEnabled` INTEGER NOT NULL,
                  `floatingSidebarEnabled` INTEGER NOT NULL,
                  `networkMonitorEnabled` INTEGER NOT NULL,
                  `quickToolsEnabled` INTEGER NOT NULL,
                  `recorderShortcutEnabled` INTEGER NOT NULL,
                  `screenshotShortcutEnabled` INTEGER NOT NULL,
                  `sessionTimerEnabled` INTEGER NOT NULL,
                  `performanceDisplayModeId` INTEGER NOT NULL,
                  `autoApplyOnForeground` INTEGER NOT NULL,
                  `updatedAtMs` INTEGER NOT NULL,
                  `muteNotificationsDuringGame` INTEGER NOT NULL,
                  `shortcutToolsCsv` TEXT NOT NULL,
                  `autoRestoreOnExit` INTEGER NOT NULL,
                  `brightnessPercent` INTEGER NOT NULL DEFAULT -1,
                  `mediaVolumePercent` INTEGER NOT NULL DEFAULT -1,
                  `ringVolumePercent` INTEGER NOT NULL DEFAULT -1,
                  `enableDnd` INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent()
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
          }
        )
        .build()

    val helper = FrameworkSQLiteOpenHelperFactory().create(config)
    val sqliteDb = helper.writableDatabase
    DrxDatabase.MIGRATION_12_13.migrate(sqliteDb)

    val tables = mutableSetOf<String>()
    sqliteDb.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
      while (cursor.moveToNext()) {
        tables.add(cursor.getString(0))
      }
    }
    assertTrue(tables.contains("uninstall_history"))
    assertTrue(tables.contains("ai_chat_messages"))
    assertTrue(tables.contains("ai_generated_images"))
    helper.close()
    dbFile.delete()
  }

  @Test
  fun `repository persists and deletes uninstall history, chat messages, and generated studio images`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val db = createInMemoryDb(context)
      try {
        val repo = DrxRepository(db)
        val historyId =
          repo.insertUninstallHistory(
            UninstallHistoryEntity(
              packageName = "com.mobile.legends",
              appName = "Mobile Legends",
              versionName = "1.9.2",
              versionCode = 192L,
              totalPlayTimeMs = 180_000L,
              sessionCount = 4,
              notesSnapshot = "High graphics preset",
              uninstalledAtMs = 1_700_000_000_000L,
            )
          )
        assertTrue(historyId > 0L)
        val histories = repo.uninstallHistory.first()
        assertEquals(1, histories.size)
        assertEquals("Mobile Legends", histories.first().appName)
        repo.deleteUninstallHistory(historyId)
        assertTrue(repo.uninstallHistory.first().isEmpty())

        repo.upsertAiChatMessage(
          AiChatMessageEntity(
            id = "m1",
            conversationId = "conv_1",
            conversationTitle = "Thermal Help",
            role = "USER",
            text = "How to keep temps down?",
            createdAtMs = 100L,
          )
        )
        assertEquals(1, repo.getAiChatConversation("conv_1").size)
        repo.deleteAiChatConversation("conv_1")
        assertTrue(repo.getAiChatConversation("conv_1").isEmpty())

        val imgId =
          repo.insertAiGeneratedImage(
            AiGeneratedImageEntity(
              prompt = "Cyberpunk Gaming Emblem",
              aspectRatio = "16:9",
              resolution = "2K",
              localPath = "/tmp/test.png",
              modelUsed = "gemini-nano-banana-2.1",
            )
          )
        assertTrue(imgId > 0L)
        repo.updateAiImageGalleryUri(imgId, "content://media/external/images/media/42")
        val savedImg = repo.aiGeneratedImages.first().first()
        assertEquals("content://media/external/images/media/42", savedImg.galleryUri)
        repo.deleteAiGeneratedImage(imgId)
        assertTrue(repo.aiGeneratedImages.first().isEmpty())
      } finally {
        db.close()
      }
    }

  @Test
  fun `floating hud keeps game session alive while user interacts with launched floating app`() {
    SmartFloatingSessionManager.resetForTests()
    val started =
      SmartFloatingSessionManager.startSession(
        gamePackage = "com.mobile.legends",
        gameName = "Mobile Legends",
        elapsedMs = 10_000L,
        wallMs = 1_000_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, started.state)
    assertTrue(started.shouldShowOverlay)

    val launched =
      SmartFloatingSessionManager.markFloatingAppLaunched(
        floatingPackage = "com.whatsapp",
        elapsedMs = 12_000L,
      )
    assertEquals("com.whatsapp", launched.activeFloatingAppPackage)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, launched.state)

    // Observing WhatsApp in foreground MUST NOT move session into background pause or drop HUD
    val whileInWhatsApp =
      SmartFloatingSessionManager.onForegroundObserved(
        foregroundPackage = "com.whatsapp",
        category = ForegroundCategory.OTHER_APP,
        screenOn = true,
        elapsedMs = 25_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, whileInWhatsApp.state)
    assertTrue(whileInWhatsApp.shouldShowOverlay)
    assertEquals("com.whatsapp", whileInWhatsApp.activeFloatingAppPackage)

    // Returning to the game clears floating app exemption cleanly and preserves live session
    val backToGame =
      SmartFloatingSessionManager.onForegroundObserved(
        foregroundPackage = "com.mobile.legends",
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 40_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, backToGame.state)
    assertNull(backToGame.activeFloatingAppPackage)
    assertTrue(backToGame.shouldShowOverlay)
  }

  @Test
  fun `floating app launcher reports capabilities honestly without fake WhatsApp claims`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val report = tweaks.inspectFloatingAppCapabilities()
    assertTrue(report.honestLimitationNoteEn.isNotBlank())
    assertTrue(report.honestLimitationNoteId.isNotBlank())

    val launchResult = tweaks.launchAppWithWindowPreference("com.whatsapp.nonexistent.test", "WhatsApp")
    assertFalse(launchResult.launched)
    assertEquals(FloatingLaunchWindowMode.FAILED_NOT_INSTALLED, launchResult.mode)
  }

  @Test
  fun `special account entitlement restriction denies premium and hides purchase options`() {
    val restrictedProfile =
      PremiumAccountProfile(
        id = "uid_special",
        userId = "uid_special",
        email = "member@example.com",
        displayName = "Special Member",
        tier = PremiumTier.PERMANENT_VIP.name,
        premiumUnlocked = true,
        permanent = true,
        unlockSource = PremiumUnlockSource.VIP_EMAIL.name,
        role = AccountEntitlementRole.SPECIAL_ACCOUNT.name,
        specialPolicyRestricted = true,
        policyReason = "Policy restriction active",
      )
    assertTrue(restrictedProfile.isSpecialPolicyRestricted())
    assertFalse(restrictedProfile.hasActivePremiumAccess())
    assertFalse(restrictedProfile.hasPermanentVipStatus())

    val normalVip =
      PremiumAccountProfile(
        id = "uid_vip",
        userId = "uid_vip",
        tier = PremiumTier.PERMANENT_VIP.name,
        premiumUnlocked = true,
        permanent = true,
        unlockSource = PremiumUnlockSource.VIP_EMAIL.name,
        role = AccountEntitlementRole.PREMIUM.name,
      )
    assertFalse(normalVip.isSpecialPolicyRestricted())
    assertTrue(normalVip.hasActivePremiumAccess())
    assertTrue(normalVip.hasPermanentVipStatus())

    val context = ApplicationProvider.getApplicationContext<Context>()
    val firestore =
      runCatching { FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id)) }
        .getOrNull()
    if (firestore != null) {
      val fakeRepo =
        object : PremiumRepository(firestore) {
          override fun observeAccountProfile(uid: String): Flow<PremiumAccountProfile?> =
            flowOf(restrictedProfile)

          override fun observeOrderHistory(uid: String) =
            flowOf(emptyList<com.example.data.model.PremiumOrderRecord>())
        }
      val premiumVm = DrxPremiumViewModel(currentUid = "uid_special", repository = fakeRepo)
      composeTestRule.setContent {
        CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
          DrxGameTurboTheme(darkTheme = true) {
            PremiumScreen(
              prefs = DrxUserPrefs(),
              premiumViewModel = premiumVm,
              onBack = {},
            )
          }
        }
      }
      composeTestRule.waitForIdle()
      composeTestRule.onNodeWithTag("premium_screen_list")
        .performScrollToNode(hasTestTag("premium_special_policy_card"))
      composeTestRule.onNodeWithTag("premium_special_policy_card").assertIsDisplayed()
      composeTestRule.onNodeWithTag("premium_plan_PRO_MONTHLY_button").assertDoesNotExist()
      composeTestRule.onNodeWithTag("premium_promo_input").assertDoesNotExist()
    }
  }

  @Test
  fun `aaa smart startup engine triggers timeout recovery and supports safe fallback`() =
    runBlocking {
      val engine = DrxSmartStartupEngine(ioDispatcher = Dispatchers.Default)
      val timedOutState =
        engine.startIfNeeded(
          hooks = buildV160TestHooks(hangStage1 = true),
          forceReplayForTest = true,
          timeoutMs = 300L,
        )
      assertTrue(timedOutState.hasTimedOut)
      assertFalse(timedOutState.isMandatoryReady)
      assertNotNull(timedOutState.startupErrorMessage)

      engine.continueWithSafeFallback()
      val recovered = engine.state.value
      assertTrue(recovered.isMandatoryReady)
      assertEquals(1f, recovered.progress, 0.001f)
      assertEquals(StartupStageId.READY, recovered.currentStage)

      val completed =
        engine.retryStartup(
          hooks = buildV160TestHooks(hangStage1 = false),
          timeoutMs = 10_000L,
        )
      assertFalse(completed.hasTimedOut)
      assertTrue(completed.isMandatoryReady)
      assertEquals(1f, completed.progress, 0.001f)
    }

  @Test
  fun `aaa loading overlay renders tip card and timeout recovery actions`() {
    val retried = AtomicBoolean(false)
    val continued = AtomicBoolean(false)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          DrxCinematicIntroOverlay(
            animationsEnabled = true,
            isLowRamDevice = false,
            isReadyToEnter = false,
            startupState =
              DrxStartupEngineState(
                isStarted = true,
                isRunning = false,
                progress = 0.25f,
                hasTimedOut = true,
                startupErrorMessage = "Inisialisasi melebihi batas waktu",
              ),
            onRetry = { retried.set(true) },
            onContinueFallback = { continued.set(true) },
            onFinished = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("startup_aaa_tip_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("startup_retry_button").assertIsDisplayed().performClick()
    composeTestRule.onNodeWithTag("startup_continue_fallback_button").assertIsDisplayed().performClick()
    assertTrue(retried.get())
    assertTrue(continued.get())
  }

  @Test
  fun `drx ai viewmodel handles multi-conversation chat, streaming cancel, and 2K pro studio gate`() =
    runBlocking {
      val app = ApplicationProvider.getApplicationContext<Application>()
      val db = createInMemoryDb(app)
      val prefs = DrxPreferences(app)
      prefs.resetAll()
      val streamGate = CompletableDeferred<Unit>()

      val fakeClient =
        object : DrxGeminiClient {
          override suspend fun streamChatTurn(
            history: List<Pair<String, String>>,
            userMessage: String,
            telemetryContext: String?,
            onPartialText: (String) -> Unit,
          ): DrxGeminiChatResult {
            onPartialText("Partial DRXBOT reply...")
            streamGate.await()
            return DrxGeminiChatResult(
              text = "Complete advice for: $userMessage",
              modelUsed = "gemini-4-hydrogen",
            )
          }

          override suspend fun generateFeatureImageToFile(prompt: String, outputFile: File): File = outputFile

          override suspend fun generateStudioImageToFile(
            prompt: String,
            aspectRatio: AiStudioAspectRatio,
            resolution: AiStudioResolution,
            outputFile: File,
            referenceBitmap: Bitmap?,
          ): DrxStudioImageResult {
            outputFile.parentFile?.mkdirs()
            val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            FileOutputStream(outputFile).use { out ->
              bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            return DrxStudioImageResult(file = outputFile, modelUsed = "gemini-nano-banana-2.1")
          }
        }

      suspend fun awaitMainCondition(timeoutMs: Long = 3_000L, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition() && System.currentTimeMillis() < deadline) {
          Shadows.shadowOf(Looper.getMainLooper()).idle()
          delay(20L)
        }
        Shadows.shadowOf(Looper.getMainLooper()).idle()
      }

      try {
        val vm = DrxAiViewModel(app, fakeClient, DrxRepository(db), prefs)
        Shadows.shadowOf(Looper.getMainLooper()).idle()

        // 1. Streaming + manual cancellation saves partial message cleanly
        vm.sendMessage("Check thermal throttling")
        awaitMainCondition { vm.drxBotState.value.generationState is DrxBotGenerationState.Streaming }
        assertTrue(vm.drxBotState.value.generationState is DrxBotGenerationState.Streaming)
        vm.cancelStreaming()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertTrue(vm.drxBotState.value.generationState is DrxBotGenerationState.Idle)
        assertEquals(2, vm.drxBotState.value.messages.size)
        assertEquals("Partial DRXBOT reply...", vm.drxBotState.value.messages.last().text)

        // 2. New conversation + completed turn
        val firstConvId = vm.drxBotState.value.activeConversationId
        vm.createNewConversation()
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        val secondConvId = vm.drxBotState.value.activeConversationId
        assertFalse(firstConvId == secondConvId)
        assertTrue(vm.drxBotState.value.messages.isEmpty())

        streamGate.complete(Unit)
        vm.sendMessage("Optimize 60Hz display")
        awaitMainCondition { vm.drxBotState.value.generationState is DrxBotGenerationState.Success }
        assertTrue(vm.drxBotState.value.generationState is DrxBotGenerationState.Success)

        // Switch back to first conversation and confirm messages restore from Room
        awaitMainCondition {
          vm.drxBotState.value.conversations.any { it.id == firstConvId && it.messageCount >= 2 }
        }
        vm.selectConversation(firstConvId)
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, vm.drxBotState.value.messages.size)

        // 3. AI Image Studio: 2K blocked for Free, allowed for Pro, persists to Room
        vm.selectStudioResolution(AiStudioResolution.RES_2K, isPremiumActive = false)
        assertEquals(AiStudioResolution.RES_1K, vm.aiStudioState.value.resolution)
        assertNotNull(vm.aiStudioState.value.statusMessage)

        vm.selectStudioResolution(AiStudioResolution.RES_2K, isPremiumActive = true)
        assertEquals(AiStudioResolution.RES_2K, vm.aiStudioState.value.resolution)
        vm.selectStudioAspectRatio(AiStudioAspectRatio.LANDSCAPE_16_9)
        vm.updateStudioPrompt("Futuristic neon gaming badge")
        vm.generateStudioImage(isPremiumActive = true)
        awaitMainCondition {
          vm.aiStudioState.value.generationState is AiStudioGenerationState.Success &&
            vm.aiStudioState.value.gallery.isNotEmpty()
        }
        val studioState = vm.aiStudioState.value.generationState
        assertTrue(studioState is AiStudioGenerationState.Success)
        assertEquals(1, vm.aiStudioState.value.gallery.size)
        assertEquals("16:9", vm.aiStudioState.value.gallery.first().aspectRatio)
        assertEquals("2K", vm.aiStudioState.value.gallery.first().resolution)
      } finally {
        db.close()
      }
    }

  @Test
  fun `low end adaptive mode configures 4MB cache, disables particles, slows polling, and persists prefs`() =
    runBlocking {
      val context = ApplicationProvider.getApplicationContext<Context>()
      val lowConfig = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(context, AdaptiveDeviceMode.LOW_END)
      assertTrue(lowConfig.isLowEndOptimized)
      assertFalse(lowConfig.enableParticles)
      assertTrue(lowConfig.reduceMotion)
      assertEquals(2_500L, lowConfig.telemetryIntervalMs)

      val highConfig = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(context, AdaptiveDeviceMode.HIGH_PERFORMANCE)
      assertFalse(highConfig.isLowEndOptimized)
      assertTrue(highConfig.enableParticles)
      assertFalse(highConfig.reduceMotion)
      assertEquals(750L, highConfig.telemetryIntervalMs)

      DrxImageUtils.configureMemoryBudget(lowEndMode = true)
      assertEquals(4 * 1024, DrxImageUtils.currentCacheBudgetKb())
      DrxImageUtils.configureMemoryBudget(lowEndMode = false)
      assertEquals(16 * 1024, DrxImageUtils.currentCacheBudgetKb())

      val prefs = DrxPreferences(context)
      prefs.resetAll()
      prefs.setAdaptiveDeviceMode(AdaptiveDeviceMode.LOW_END)
      prefs.setFloatingTriggerStyle(FloatingTriggerStyle.GAMING_ORB)
      val saved = prefs.prefsFlow.first()
      assertEquals(AdaptiveDeviceMode.LOW_END, saved.adaptiveDeviceMode)
      assertEquals(FloatingTriggerStyle.GAMING_ORB, saved.floatingTriggerStyle)
    }

  @Test
  fun `games archive section displays uninstall history cards cleanly`() {
    val archived =
      listOf(
        GameEntity(
          packageName = "com.example.archivedgame",
          appName = "Archived Arena",
          category = "moba",
          isInstalled = false,
          isArchived = true,
          uninstalledAtMs = 1_700_000_000_000L,
        )
      )
    val history =
      listOf(
        UninstallHistoryEntity(
          id = 77L,
          packageName = "com.example.historygame",
          appName = "History Quest",
          versionName = "2.1.0",
          versionCode = 21L,
          totalPlayTimeMs = 120_000L,
          sessionCount = 3,
          notesSnapshot = "Old note",
          uninstalledAtMs = 1_700_000_500_000L,
        )
      )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          GamesArchiveSection(
            archivedGames = archived,
            isIndo = true,
            onOpenGameStats = {},
            onEditNotes = {},
            onDeleteArchive = {},
            uninstallHistory = history,
            onDeleteUninstallHistory = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("archived_game_card_com.example.archivedgame").assertIsDisplayed()
    composeTestRule.onNodeWithTag("uninstall_history_card_77").assertIsDisplayed()
    composeTestRule.onNodeWithTag("delete_uninstall_history_77").assertIsDisplayed()
  }
}
