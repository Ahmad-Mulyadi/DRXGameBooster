package com.example

import android.app.Application
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.DrxDatabase
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.LagReportEntity
import com.example.data.db.RemoteAnnouncementEntity
import com.example.data.model.BatteryInfoData
import com.example.data.model.DisplayInfoData
import com.example.data.model.GameHealthBadge
import com.example.data.model.GamingProfile
import com.example.data.model.LagStatus
import com.example.data.model.MemoryInfoData
import com.example.data.model.NetworkSnapshot
import com.example.data.model.StorageInfoData
import com.example.data.model.SystemTelemetry
import com.example.data.model.UpdateOfferPolicyState
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.DrxControlRemoteRepository
import com.example.i18n.IndonesianStrings
import com.example.i18n.LocalStrings
import com.example.system.GamingAssistantEngine
import com.example.system.LagDetectiveEngine
import com.example.system.SecurityAuditEngine
import com.example.system.SessionIntelligenceEngine
import com.example.system.SystemTweaksManager
import com.example.system.UpdatePolicyEngine
import com.example.ui.screens.AnnouncementCenterScreen
import com.example.ui.screens.DrxLiveAnnouncementModal
import com.example.ui.screens.GamingAssistantScreen
import com.example.ui.screens.SecurityPrivacyScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import org.json.JSONArray
import org.json.JSONObject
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxV135FeaturesTests {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  private fun obtainMainVm(app: Application): DrxMainViewModel =
    ViewModelProvider(
      viewModelStore,
      ViewModelProvider.AndroidViewModelFactory.getInstance(app),
    )[DrxMainViewModel::class.java]

  @After
  fun tearDown() {
    viewModelStore.clear()
  }

  @Test
  fun `room migrations 6_to_7 and 7_to_8 create v1_35_0 tables and columns`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val helperConfig =
      SupportSQLiteOpenHelper.Configuration.builder(context)
        .name(null)
        .callback(
          object : SupportSQLiteOpenHelper.Callback(6) {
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
                  `updatedAtMs` INTEGER NOT NULL
                )
                """.trimIndent()
              )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
          }
        )
        .build()

    val helper = FrameworkSQLiteOpenHelperFactory().create(helperConfig)
    val db = helper.writableDatabase
    try {
      DrxDatabase.MIGRATION_6_7.migrate(db)
      DrxDatabase.MIGRATION_7_8.migrate(db)

      val tableNames = mutableSetOf<String>()
      db.query("SELECT name FROM sqlite_master WHERE type='table'").use { c ->
        while (c.moveToNext()) tableNames += c.getString(0)
      }
      assertTrue(tableNames.contains("game_storage_history"))
      assertTrue(tableNames.contains("permission_audit_logs"))
      assertTrue(tableNames.contains("remote_announcements"))

      val autoCols = mutableSetOf<String>()
      db.query("PRAGMA table_info(`game_profile_automations`)").use { c ->
        val nameIdx = c.getColumnIndex("name")
        while (c.moveToNext()) autoCols += c.getString(nameIdx)
      }
      assertTrue(autoCols.contains("muteNotificationsDuringGame"))
      assertTrue(autoCols.contains("shortcutToolsCsv"))
      assertTrue(autoCols.contains("autoRestoreOnExit"))
    } finally {
      db.close()
      helper.close()
    }
  }

  @Test
  fun `gaming assistant recommends balanced under high thermal and competitive performance otherwise`() {
    val fpsGame =
      GameEntity(
        packageName = "com.dts.freefireth",
        appName = "Free Fire",
        category = "fps",
      )
    val coolTelemetry =
      SystemTelemetry(
        memoryInfo = MemoryInfoData(totalBytes = 8_000_000_000L, availBytes = 4_000_000_000L, usedPercent = 50f),
        batteryInfo = BatteryInfoData(levelPercent = 82, temperatureC = 33.0f),
        storageInfo = StorageInfoData(totalBytes = 128_000_000_000L, freeBytes = 32_000_000_000L),
        displayInfo = DisplayInfoData(refreshRateHz = 120f),
      )
    val hotTelemetry =
      coolTelemetry.copy(batteryInfo = BatteryInfoData(levelPercent = 70, temperatureC = 43.2f))

    val coolDigest =
      GamingAssistantEngine.buildDigest(
        selectedGame = fpsGame,
        telemetry = coolTelemetry,
        sessions = emptyList(),
        latestNetworkTest = null,
        isIndo = false,
      )
    assertEquals(GamingProfile.PERFORMANCE, coolDigest.recommendedProfile)
    assertTrue(coolDigest.contextTips.isNotEmpty())

    val hotDigest =
      GamingAssistantEngine.buildDigest(
        selectedGame = fpsGame,
        telemetry = hotTelemetry,
        sessions = emptyList(),
        latestNetworkTest = null,
        isIndo = true,
      )
    assertEquals(GamingProfile.BALANCED, hotDigest.recommendedProfile)
  }

  @Test
  fun `security audit engine verifies non-root posture and produces permission audit entries`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val snap =
      SecurityAuditEngine.inspectSecurityAndPrivacy(
        context = context,
        tweaksManager = SystemTweaksManager(context),
        mediaFootprintBytes = 4096L,
        isRecorderActive = false,
        isMicPreviewActive = false,
        isIndo = true,
      )
    assertEquals(context.packageName, snap.packageName)
    assertTrue(snap.noRootVerified)
    assertTrue(snap.noAccessibilityServiceVerified)
    assertEquals(4096L, snap.mediaFootprintBytes)
    assertTrue(snap.permissions.any { it.key == "overlay" })
    assertTrue(snap.permissions.any { it.key == "usage_stats" })
  }

  @Test
  fun `session intelligence computes health score and exports structured json`() {
    val now = System.currentTimeMillis()
    val sessions =
      listOf(
        GameSessionEntity(
          gamePackageName = "com.mobile.legends",
          gameName = "Mobile Legends",
          startedAt = now - 1_800_000L,
          endedAt = now,
          durationMs = 1_800_000L,
          profileUsed = "PERFORMANCE",
          batteryStartPercent = 85,
          batteryEndPercent = 78,
          peakTempC = 37.5f,
        )
      )
    val telemetry =
      SystemTelemetry(
        memoryInfo = MemoryInfoData(totalBytes = 8_000_000_000L, availBytes = 4_500_000_000L, usedPercent = 43.7f),
        batteryInfo = BatteryInfoData(levelPercent = 80, temperatureC = 34.0f),
        storageInfo = StorageInfoData(totalBytes = 128_000_000_000L, freeBytes = 32_000_000_000L),
        networkSnapshot = NetworkSnapshot(isConnected = true, transportType = "Wi-Fi"),
      )

    val health =
      SessionIntelligenceEngine.computeHealthScore(
        telemetry = telemetry,
        recentWarningsCount = 0,
        latestNetworkTest = null,
        isIndo = false,
      )
    assertTrue(health.score in 80..100)
    assertEquals(GameHealthBadge.EXCELLENT, health.badge)

    val summary =
      SessionIntelligenceEngine.computeSummary(
        games = emptyList(),
        sessions = sessions,
        systemUsageByPkg = emptyMap(),
      )
    val jsonStr = SessionIntelligenceEngine.formatExportJson(summary, sessions, health)
    val parsed = JSONObject(jsonStr)
    assertEquals("DRXGameBooster", parsed.getString("app"))
    assertEquals(1, parsed.getInt("totalSessionsCount"))
    assertEquals(health.score, parsed.getJSONObject("gameHealthScore").getInt("score"))
    assertEquals(1, parsed.getJSONArray("sessions").length())
  }

  @Test
  fun `lag detective produces 6-part findings and compares snapshot delta`() {
    val engine = LagDetectiveEngine()
    val telemetry =
      SystemTelemetry(
        uiFps = 58f,
        frameTimeMs = 17.2f,
        memoryInfo = MemoryInfoData(totalBytes = 8_000_000_000L, availBytes = 3_200_000_000L, usedPercent = 60f),
        batteryInfo = BatteryInfoData(levelPercent = 75, temperatureC = 36.0f),
        storageInfo = StorageInfoData(totalBytes = 64_000_000_000L, freeBytes = 16_000_000_000L),
        displayInfo = DisplayInfoData(refreshRateHz = 60f),
        networkSnapshot = NetworkSnapshot(isConnected = true, transportType = "Wi-Fi"),
      )
    val cfg = engine.calibrateThresholdConfig(telemetry)
    val report = engine.analyze(telemetry, null, 0L, cfg, isIndo = false)

    assertTrue(report.findings.isNotEmpty())
    assertTrue(report.findings.all { it.impactLevel.isNotBlank() && it.possibleCauses.isNotEmpty() && it.postCheckStatus.isNotBlank() })

    val prev =
      LagReportEntity(
        timestampMs = System.currentTimeMillis() - 600_000L,
        overallStatus = LagStatus.WARNING.name,
        suspectedIssue = "RAM",
        severityLabel = "WARNING",
        confidencePercent = 80,
        evidenceSummary = "RAM available dropped",
        recommendation = "Close background apps",
        ramFreeMb = 2200L,
        batteryTempC = 38.5f,
        storageFreeBytes = 14_000_000_000L,
        networkLatencyMs = 80f,
      )
    val delta = engine.compareWithPreviousReport(report, prev, isIndo = false)
    assertTrue(delta.ramDeltaMb > 0L)
    assertTrue(delta.tempDeltaC < 0f)
    assertTrue(delta.summary.contains("RAM"))
  }

  @Test
  fun `update policy honors forceUpdate and minSupportedAppVersionCode`() {
    assertEquals(
      UpdateOfferPolicyState.MANDATORY_REQUIRED,
      UpdatePolicyEngine.evaluateSkipPolicy(
        currentVersionCode = 11,
        targetVersionCode = 12,
        lastOfferedVersionCode = 12,
        skipCount = 0,
        forceUpdate = true,
        minSupportedAppVersionCode = 1,
      ),
    )
    assertEquals(
      UpdateOfferPolicyState.MANDATORY_REQUIRED,
      UpdatePolicyEngine.evaluateSkipPolicy(
        currentVersionCode = 10,
        targetVersionCode = 12,
        lastOfferedVersionCode = 11,
        skipCount = 0,
        forceUpdate = false,
        minSupportedAppVersionCode = 11,
      ),
    )
  }

  @Test
  fun `control repository validates safe urls and prioritizes unread popup announcements`() {
    assertTrue(DrxControlRemoteRepository.isSafeHttpsImageUrl("https://cdn.example.com/banner.png"))
    assertFalse(DrxControlRemoteRepository.isSafeHttpsImageUrl("http://insecure.example.com/banner.png"))
    assertTrue(DrxControlRemoteRepository.isSafeActionUrl("drx://updates"))
    assertFalse(DrxControlRemoteRepository.isSafeActionUrl("javascript:alert(1)"))

    val now = System.currentTimeMillis()
    val raw =
      JSONArray().apply {
        put(
          JSONObject().apply {
            put("id", "ann-expired")
            put("title", "Expired")
            put("description", "Old notice")
            put("isPopup", true)
            put("expirationDate", now - 10_000L)
          }
        )
        put(
          JSONObject().apply {
            put("id", "ann-urgent")
            put("title", "Hotfix 1.35")
            put("description", "Update ready")
            put("category", "UPDATE")
            put("priority", "URGENT")
            put("imageUrl", "http://bad.example.com/img.png")
            put("buttonText", "Buka Update")
            put("buttonUrl", "drx://updates")
            put("isPopup", true)
            put("showOnce", true)
          }
        )
      }

    val parsed = DrxControlRemoteRepository.parseAnnouncementsArray(raw, now)
    assertEquals(2, parsed.size)
    // Unsafe http image URL is stripped
    assertEquals("", parsed[1].imageUrl)
    assertEquals("drx://updates", parsed[1].buttonUrl)

    val picked = DrxControlRemoteRepository.pickPopupCandidate(parsed, DrxUserPrefs(), now)
    assertNotNull(picked)
    assertEquals("ann-urgent", picked?.id)

    // Once marked read with showOnce=true, should no longer auto-popup
    val afterRead = parsed.map { if (it.id == "ann-urgent") it.copy(isRead = true) else it }
    assertNull(DrxControlRemoteRepository.pickPopupCandidate(afterRead, DrxUserPrefs(), now))
  }

  @Test
  fun `gaming assistant screen renders in robolectric`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = obtainMainVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          GamingAssistantScreen(
            viewModel = vm,
            onNavigateRoute = {},
            onBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("gaming_assistant_screen").assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) { vm.gamingAssistantDigest.value != null }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("assistant_apply_profile_btn").assertIsDisplayed()
  }

  @Test
  fun `security privacy screen renders in robolectric`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = obtainMainVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          SecurityPrivacyScreen(
            viewModel = vm,
            onBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("security_privacy_screen").assertIsDisplayed()
    composeTestRule.waitUntil(timeoutMillis = 5_000L) { vm.securityAudit.value != null }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("security_integrity_card").assertIsDisplayed()
  }

  @Test
  fun `live announcement popup modal renders and handles dismiss`() {
    var dismissed = false
    val sample =
      RemoteAnnouncementEntity(
        id = "ann-live-1",
        title = "Event Turnamen DRX",
        description = "Optimasi ping baru tersedia di versi 1.35.0.",
        category = "EVENT",
        buttonText = "Cek Update",
        buttonUrl = "drx://updates",
        priority = "HIGH",
        isPopup = true,
        publishedAt = System.currentTimeMillis(),
      )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          DrxLiveAnnouncementModal(
            announcement = sample,
            animationsEnabled = false,
            onDismiss = { dismissed = true },
            onActionClick = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("drx_live_announcement_modal").assertIsDisplayed()
    composeTestRule.onNodeWithText("Event Turnamen DRX").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_announcement_dismiss_btn").performClick()
    composeTestRule.waitForIdle()
    assertTrue(dismissed)
  }

  @Test
  fun `unified announcement center renders in robolectric`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = obtainMainVm(app)

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides IndonesianStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          AnnouncementCenterScreen(
            prefs = DrxUserPrefs(),
            history = emptyList(),
            viewModel = vm,
            onOpenActionUrl = {},
            onBack = {},
          )
        }
      }
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("announcement_center_list").assertIsDisplayed()
    composeTestRule.onNodeWithTag("live_announcement_sync_card").assertIsDisplayed()
  }
}
