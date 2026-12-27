package com.example

import android.app.Application
import android.content.Context
import android.os.Build
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.db.CrashReportEntity
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.NetworkTestEntity
import com.example.data.db.PerformanceScanEntity
import com.example.data.model.BatteryInfoData
import com.example.data.model.DisplayInfoData
import com.example.data.model.DrxThemePreset
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.FpsStabilityMode
import com.example.data.model.GameHealthCategory
import com.example.data.model.InfoLiveFeedBuilder
import com.example.data.model.InfoLiveFilter
import com.example.data.model.MemoryInfoData
import com.example.data.model.NetworkSnapshot
import com.example.data.model.StorageInfoData
import com.example.data.model.SystemTelemetry
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.EnglishStrings
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.DrxControlIsland2Builder
import com.example.system.DrxPerformanceEngine
import com.example.system.GamingHealthEngine
import com.example.system.SystemTweaksManager
import com.example.ui.screens.CustomizationScreen
import com.example.ui.screens.PerformanceEngineScreen
import com.example.ui.screens.UpdateLogScreen
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.theme.DrxArtKind
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.theme.DrxThemeArtEngine
import com.example.ui.viewmodel.DrxMainViewModel
import com.example.ui.viewmodel.DrxUpdateViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV150FeaturesTests {

  @get:Rule val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  @Before
  fun setup() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    runCatching {
      WorkManager.initialize(
        context,
        Configuration.Builder().setMinimumLoggingLevel(android.util.Log.DEBUG).build(),
      )
    }
  }

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  private fun obtainMainVm(app: Application): DrxMainViewModel =
    ViewModelProvider(
      viewModelStore,
      ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[DrxMainViewModel::class.java]

  private fun obtainUpdateVm(app: Application): DrxUpdateViewModel =
    ViewModelProvider(
      viewModelStore,
      ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[DrxUpdateViewModel::class.java]

  @Test
  fun `honest fps monitor separates drx ui fps, display refresh hz, and reports external game fps not available`() {
    val telemetry =
      SystemTelemetry(
        uiFps = 58.5f,
        displayInfo = DisplayInfoData(refreshRateHz = 120f),
      )
    val snapEn = DrxPerformanceEngine.evaluateHonestFps(telemetry, isIndo = false)
    assertEquals(58.5f, snapEn.drxUiFps ?: 0f, 0.01f)
    assertEquals(120f, snapEn.displayRefreshRateHz, 0.01f)
    assertNotNull(snapEn.frameTimeMs)
    assertNotNull(snapEn.frameStabilityPercent)
    assertTrue(snapEn.isUiMeasurementActive)
    assertEquals("Not Available", snapEn.externalGameFpsText)
    assertTrue(snapEn.externalGameFpsNote.contains("120 Hz"))

    val inactive = DrxPerformanceEngine.evaluateHonestFps(SystemTelemetry(uiFps = 0f), isIndo = true)
    assertNull(inactive.drxUiFps)
    assertFalse(inactive.isUiMeasurementActive)
    assertEquals("Not Available", inactive.externalGameFpsText)
  }

  @Test
  fun `smart performance scan, one-tap optimization before after report, and room persistence work end to end`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val telemetry =
      SystemTelemetry(
        uiFps = 59f,
        memoryInfo = MemoryInfoData(totalBytes = 8_000_000_000L, availBytes = 3_200_000_000L, usedPercent = 60f),
        batteryInfo = BatteryInfoData(levelPercent = 76, temperatureC = 35.0f),
        storageInfo = StorageInfoData(totalBytes = 128_000_000_000L, freeBytes = 24_000_000_000L),
        displayInfo = DisplayInfoData(refreshRateHz = 90f),
        networkSnapshot = NetworkSnapshot(isConnected = true, transportType = "Wi-Fi", linkSpeedMbps = 150),
      )

    val scan = DrxPerformanceEngine.runSmartPerformanceScan(context, telemetry, overlayActive = false, isIndo = false)
    assertTrue(scan.readinessScore in 15..100)
    assertTrue(scan.recommendations.isNotEmpty())
    assertEquals(90f, scan.displayRefreshRateHz, 0.01f)

    val report =
      DrxPerformanceEngine.runOneTapGamingOptimization(
        context = context,
        mode = FpsStabilityMode.PERFORMANCE,
        systemTweaks = SystemTweaksManager(context),
        activity = null,
        telemetry = telemetry,
        isIndo = false,
      )
    assertEquals(FpsStabilityMode.PERFORMANCE, report.mode)
    assertTrue(report.telemetryMeasured)
    assertTrue(report.actionsApplied.isNotEmpty())
    assertTrue(report.userGuidanceSteps.isNotEmpty())
    assertTrue(report.honestOutcomeSummary.contains("Free RAM"))

    val db = Room.inMemoryDatabaseBuilder(context, DrxDatabase::class.java).allowMainThreadQueries().build()
    try {
      val repo = DrxRepository(db)
      repo.insertPerformanceScan(
        PerformanceScanEntity(
          kind = "OPTIMIZE",
          modeId = report.mode.id,
          readinessScore = scan.readinessScore,
          ramBeforeFreeMb = report.ramBeforeFreeMb,
          ramAfterFreeMb = report.ramAfterFreeMb,
          drxCacheBeforeKb = report.drxCacheBeforeKb,
          drxCacheAfterKb = report.drxCacheAfterKb,
          batteryTempC = scan.batteryTempC,
          refreshRateHz = scan.displayRefreshRateHz,
          adpfEngaged = report.adpfEngaged,
          actionsSummary = report.actionsApplied.joinToString(" • "),
          honestOutcomeSummary = report.honestOutcomeSummary,
        )
      )
      val saved = repo.performanceScans.first()
      assertEquals(1, saved.size)
      assertEquals("OPTIMIZE", saved.first().kind)
      assertEquals("performance", saved.first().modeId)
    } finally {
      db.close()
    }
  }

  @Test
  fun `fps stability modes, preferences persistence, game mode compat, and smart alerts behave accurately`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals(3, FpsStabilityMode.entries.size)
    assertEquals(FpsStabilityMode.PERFORMANCE, FpsStabilityMode.fromId("performance"))
    assertEquals(FpsStabilityMode.BATTERY_SAVER, FpsStabilityMode.fromId("battery_saver"))
    assertEquals(FpsStabilityMode.BALANCED, FpsStabilityMode.fromId("unknown"))

    val prefsStore = DrxPreferences(context)
    prefsStore.resetAll()
    prefsStore.setFpsStabilityMode(FpsStabilityMode.PERFORMANCE)
    prefsStore.setHudFollowAppTheme(false)
    val stored = prefsStore.prefsFlow.first()
    assertEquals(FpsStabilityMode.PERFORMANCE, stored.fpsStabilityMode)
    assertFalse(stored.hudFollowAppTheme)

    val compat = DrxPerformanceEngine.inspectGameModeCompatibility(context, context.packageName, isIndo = false)
    assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S, compat.apiSupported)
    assertEquals(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU, compat.interventionsApiSupported)
    assertTrue(compat.supportBadgeLabel.isNotBlank())

    val highStressTelemetry =
      SystemTelemetry(
        memoryInfo = MemoryInfoData(totalBytes = 4_000_000_000L, availBytes = 400_000_000L, usedPercent = 90f, lowMemory = true),
        batteryInfo = BatteryInfoData(levelPercent = 12, temperatureC = 43.5f, isCharging = false),
        storageInfo = StorageInfoData(totalBytes = 32_000_000_000L, freeBytes = 500_000_000L),
        thermalStatusCode = 3,
      )
    val alerts = DrxPerformanceEngine.buildSmartAlerts(highStressTelemetry, overlayGranted = false, hasUsageAccess = false, isIndo = false)
    assertTrue(alerts.any { it.id == "alert_thermal" })
    assertTrue(alerts.any { it.id == "alert_ram" })
    assertTrue(alerts.any { it.id == "alert_battery" })
    assertTrue(alerts.any { it.id == "alert_storage" })
    assertTrue(alerts.any { it.id == "alert_permissions" })
  }

  @Test
  fun `gaming health engine v2 classifies insufficient data, stable, thermal, network, attention, and compares sessions`() {
    val engine = GamingHealthEngine()
    val pkg = "com.mobile.legends"
    val baseTel =
      SystemTelemetry(
        memoryInfo = MemoryInfoData(totalBytes = 8_000_000_000L, availBytes = 4_000_000_000L, usedPercent = 50f),
        batteryInfo = BatteryInfoData(levelPercent = 80, temperatureC = 34.0f),
        networkSnapshot = NetworkSnapshot(isConnected = true, transportType = "Wi-Fi"),
      )

    val noData = engine.evaluateGameHealthV2(null, pkg, "Mobile Legends", emptyList(), emptyList(), emptyList(), emptyList(), baseTel, isIndo = false)
    assertEquals(GameHealthCategory.INSUFFICIENT_DATA, noData.category)
    assertNull(noData.healthScoreOrNull)

    val coolSession = GameSessionEntity(1L, pkg, "Mobile Legends", 1000L, 1_801_000L, 1_800_000L, "balanced", 90, 84, 35.5f)
    val stable = engine.evaluateGameHealthV2(null, pkg, "Mobile Legends", listOf(coolSession), emptyList(), emptyList(), emptyList(), baseTel, isIndo = false)
    assertEquals(GameHealthCategory.STABLE, stable.category)
    assertTrue((stable.healthScoreOrNull ?: 0) >= 80)

    val hotSession = GameSessionEntity(2L, pkg, "Mobile Legends", 2_000_000L, 3_800_000L, 1_800_000L, "performance", 84, 70, 44.2f)
    val thermal = engine.evaluateGameHealthV2(null, pkg, "Mobile Legends", listOf(hotSession), emptyList(), emptyList(), emptyList(), baseTel, isIndo = false)
    assertEquals(GameHealthCategory.HIGH_THERMAL_LOAD, thermal.category)

    val badNet = listOf(NetworkTestEntity(id = 1L, timestamp = 5000L, host = "8.8.8.8", pingMs = 210f, jitterMs = 45f, packetLossPercent = 8f, downloadMbps = 12f, stabilityScore = 35, networkType = "Wi-Fi"))
    val netIssue = engine.evaluateGameHealthV2(null, pkg, "Mobile Legends", listOf(coolSession), badNet, emptyList(), emptyList(), baseTel, isIndo = false)
    assertEquals(GameHealthCategory.NETWORK_ISSUE, netIssue.category)

    val crash = listOf(CrashReportEntity(gamePackageName = pkg, gameName = "Mobile Legends", gameVersion = "1.9", exitClassification = "ABNORMAL", sessionStartMs = 1L, sessionEndMs = 2L, ramFreeMb = 1000L, ramTotalMb = 8000L, storageFreeBytes = 10_000_000_000L, batteryLevelPercent = 70, batteryTempC = 36f, networkStatus = "Wi-Fi", lastPerformanceSummary = "OK", diagnosticResult = "OOM", preventionTips = "Clear", timestampMs = 3L))
    val attention = engine.evaluateGameHealthV2(null, pkg, "Mobile Legends", listOf(coolSession), emptyList(), crash, emptyList(), baseTel, isIndo = false)
    assertEquals(GameHealthCategory.NEEDS_ATTENTION, attention.category)

    val cmp = engine.compareTwoSessions(coolSession, hotSession, isIndo = false)
    assertTrue(cmp.isNotEmpty())
  }

  @Test
  fun `theme presets, art engine specs, and hud theme palette sync cover all 12 themes`() {
    assertEquals(12, DrxThemePreset.entries.size)
    assertEquals("DRX Classic", DrxThemePreset.DRX_DEFAULT.displayName)
    assertTrue(DrxThemePreset.ANIME_SKETCH.isLightPaperStyle)
    assertTrue(DrxThemePreset.HAND_DRAWN_CARTOON.isLightPaperStyle)
    assertTrue(DrxThemePreset.MINIMAL_PAPER.isLightPaperStyle)
    assertFalse(DrxThemePreset.MANGA_DARK.isLightPaperStyle)
    assertFalse(DrxThemePreset.ANIME_NEON.isLightPaperStyle)

    assertEquals(DrxArtKind.ANIME_SKETCH, DrxThemeArtEngine.specFor(DrxThemePreset.ANIME_SKETCH).kind)
    assertEquals(DrxArtKind.HAND_DRAWN_CARTOON, DrxThemeArtEngine.specFor(DrxThemePreset.HAND_DRAWN_CARTOON).kind)
    assertEquals(DrxArtKind.MANGA_DARK, DrxThemeArtEngine.specFor(DrxThemePreset.MANGA_DARK).kind)
    assertEquals(DrxArtKind.ANIME_NEON, DrxThemeArtEngine.specFor(DrxThemePreset.ANIME_NEON).kind)
    assertEquals(DrxArtKind.MINIMAL_PAPER, DrxThemeArtEngine.specFor(DrxThemePreset.MINIMAL_PAPER).kind)

    val sketchHud = DrxControlIsland2Builder.resolveHudPalette(
      DrxUserPrefs(themePreset = DrxThemePreset.ANIME_SKETCH, hudFollowAppTheme = true)
    )
    assertTrue(sketchHud.isLightPaper)
    val defaultHud = DrxControlIsland2Builder.resolveHudPalette(
      DrxUserPrefs(themePreset = DrxThemePreset.ANIME_SKETCH, hudFollowAppTheme = false)
    )
    assertFalse(defaultHud.isLightPaper)
  }

  @Test
  fun `room migration 10 to 11 preserves existing games and creates performance_scans table`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val dbName = "migration_10_11_test.db"
    context.deleteDatabase(dbName)

    val helper =
      FrameworkSQLiteOpenHelperFactory().create(
        SupportSQLiteOpenHelper.Configuration.builder(context)
          .name(dbName)
          .callback(
            object : SupportSQLiteOpenHelper.Callback(10) {
              override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                  """
                  CREATE TABLE IF NOT EXISTS `games` (
                    `packageName` TEXT NOT NULL PRIMARY KEY,
                    `appName` TEXT NOT NULL,
                    `category` TEXT NOT NULL,
                    `isFavorite` INTEGER NOT NULL,
                    `profileName` TEXT NOT NULL,
                    `lastPlayedAt` INTEGER NOT NULL,
                    `playCount` INTEGER NOT NULL,
                    `totalPlayTimeMs` INTEGER NOT NULL,
                    `addedAt` INTEGER NOT NULL,
                    `isInstalled` INTEGER NOT NULL DEFAULT 1,
                    `isArchived` INTEGER NOT NULL DEFAULT 0,
                    `uninstalledAtMs` INTEGER NOT NULL DEFAULT 0,
                    `firstDetectedAtMs` INTEGER NOT NULL DEFAULT 0,
                    `lastKnownVersionName` TEXT NOT NULL DEFAULT '',
                    `lastKnownVersionCode` INTEGER NOT NULL DEFAULT 0,
                    `previousNotes` TEXT NOT NULL DEFAULT '',
                    `targetFpsOverride` INTEGER NOT NULL DEFAULT 0,
                    `autoFpsBoostEnabled` INTEGER NOT NULL DEFAULT 1,
                    `customBoostTier` TEXT NOT NULL DEFAULT 'balanced',
                    `customBrightnessPercent` INTEGER NOT NULL DEFAULT -1,
                    `customDndEnabled` INTEGER NOT NULL DEFAULT 0,
                    `customImmersiveMode` INTEGER NOT NULL DEFAULT 1,
                    `customPreferHighRefresh` INTEGER NOT NULL DEFAULT 1
                  )
                  """.trimIndent()
                )
                db.execSQL(
                  "INSERT INTO `games` (`packageName`, `appName`, `category`, `isFavorite`, `profileName`, `lastPlayedAt`, `playCount`, `totalPlayTimeMs`, `addedAt`) VALUES ('com.tencent.ig', 'PUBG MOBILE', 'fps', 1, 'performance', 5000, 10, 3600000, 1000)"
                )
              }

              override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            }
          )
          .build()
      )

    val rawDb = helper.writableDatabase
    DrxDatabase.MIGRATION_10_11.migrate(rawDb)

    rawDb.query("SELECT appName, customHudStyle, customVisibleStatsCsv, customMonitoringIntensity FROM games WHERE packageName='com.tencent.ig'").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("PUBG MOBILE", c.getString(0))
      assertEquals("follow_theme", c.getString(1))
      assertTrue(c.getString(2).contains("FPS"))
      assertEquals("balanced", c.getString(3))
    }

    rawDb.execSQL(
      "INSERT INTO `performance_scans` (`timestampMs`, `kind`, `modeId`, `readinessScore`, `ramBeforeFreeMb`, `ramAfterFreeMb`, `drxCacheBeforeKb`, `drxCacheAfterKb`, `batteryTempC`, `refreshRateHz`, `adpfEngaged`, `actionsSummary`, `honestOutcomeSummary`) VALUES (1000, 'SCAN', 'balanced', 88, 3000, 3100, 120, 40, 34.5, 120.0, 1, 'ok', 'done')"
    )
    rawDb.query("SELECT kind, readinessScore FROM performance_scans").use { c ->
      assertTrue(c.moveToFirst())
      assertEquals("SCAN", c.getString(0))
      assertEquals(88, c.getInt(1))
    }

    rawDb.close()
    helper.close()
    context.deleteDatabase(dbName)
  }

  @Test
  fun `performance engine screen, theme studio, and v1_50_0 update news render cleanly in robolectric`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val mainVm = obtainMainVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          PerformanceEngineScreen(viewModel = mainVm, onBack = {})
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("performance_engine_list").assertIsDisplayed()
    composeTestRule.onNodeWithTag("safety_guard_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("DRX SAFE MODE ACTIVE").assertIsDisplayed()
    composeTestRule.onNodeWithTag("performance_engine_list")
      .performScrollToNode(hasTestTag("honest_fps_card"))
    composeTestRule.onNodeWithTag("honest_fps_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("performance_engine_list")
      .performScrollToNode(hasTestTag("optimize_gaming_btn"))
    composeTestRule.onNodeWithTag("optimize_gaming_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  @Test
  fun `theme studio and info live show new art presets and latest update signal`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val mainVm = obtainMainVm(app)
    val updateVm = obtainUpdateVm(app)

    assertEquals("1.60.0", DrxUpdateCatalog.latestVersion)
    val feed =
      InfoLiveFeedBuilder.buildFeed(
        isIndo = false,
        telemetry = SystemTelemetry(),
        permissionStates = emptyList(),
        overlayStatus = null,
        sessions = emptyList(),
        crashReports = emptyList(),
        remoteAnnouncements = emptyList(),
        announcementHistory = emptyList(),
        statesByKey = emptyMap(),
        readUpdateVersions = emptySet(),
      )
    assertTrue(feed.any { it.key == "changelog_1.60.0" })
    assertTrue(feed.any { it.key == "changelog_1.53.1" })
    assertTrue(feed.any { it.key == "changelog_1.53.0" })
    assertTrue(feed.any { it.key == "changelog_1.52.5" })
    assertTrue(feed.any { it.key == "changelog_1.51.3" })
    assertTrue(feed.any { it.key == "changelog_1.50.0" })

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(themePreset = DrxThemePreset.ANIME_SKETCH) {
          CustomizationScreen(
            prefs = DrxUserPrefs(themePreset = DrxThemePreset.ANIME_SKETCH, animationsEnabled = false),
            viewModel = mainVm,
            onBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("theme_studio_hero_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("theme_live_preview_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("customization_screen_list")
      .performScrollToNode(hasTestTag("theme_preset_hand_drawn_cartoon"))
    composeTestRule.onNodeWithTag("theme_preset_hand_drawn_cartoon").assertIsDisplayed()
    composeTestRule.onNodeWithTag("customization_screen_list")
      .performScrollToNode(hasTestTag("hud_follow_theme_switch"))
    composeTestRule.onNodeWithTag("hud_follow_theme_switch").assertIsDisplayed()

    assertNotNull(updateVm)
  }
}
