package com.example

import android.app.Application
import android.content.Context
import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.data.remote.DefaultTikTokMetricsAdapter
import com.example.data.remote.SocialLinks
import com.example.data.remote.YouTubeMetricsParser
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.AnnouncementSchedulePlanner
import com.example.system.ControlIsland2Callbacks
import com.example.system.DrxCircularFpsGaugeView
import com.example.system.DrxControlIsland2Builder
import com.example.system.FloatingOverlayStatus
import com.example.system.FloatingOverlayStatusTracker
import com.example.system.Island2Tab
import com.example.system.SystemTweaksManager
import com.example.system.UpdatePolicyEngine
import com.example.ui.screens.UpdateNewsScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxUpdateViewModel
import java.util.Calendar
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
class DrxRebuildIntegrationTests {

  @get:Rule val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  @Before
  fun setup() {
    FloatingOverlayStatusTracker.resetForTests()
    val app = ApplicationProvider.getApplicationContext<Application>()
    runCatching {
      WorkManager.initialize(
        app,
        Configuration.Builder().build(),
      )
    }
  }

  @After
  fun tearDown() {
    FloatingOverlayStatusTracker.resetForTests()
    viewModelStore.clear()
  }

  private fun obtainUpdateVm(app: Application): DrxUpdateViewModel {
    val factory = ViewModelProvider.AndroidViewModelFactory.getInstance(app)
    return ViewModelProvider(viewModelStore, factory)[DrxUpdateViewModel::class.java]
  }

  @Test
  fun `floating overlay status tracker manages states recovery counter and ring buffer cap`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    FloatingOverlayStatusTracker.updateStatus(FloatingOverlayStatus.INITIALIZING, "Starting service")
    FloatingOverlayStatusTracker.updateStatus(FloatingOverlayStatus.RUNNING, "Overlay attached")
    FloatingOverlayStatusTracker.updateStatus(
      FloatingOverlayStatus.RECOVERING,
      "Re-attached after config change",
      isRecovery = true,
    )
    for (i in 1..40) {
      FloatingOverlayStatusTracker.logEvent("Event #$i")
    }
    FloatingOverlayStatusTracker.refreshBatteryOptimization(context)

    val snapshot = FloatingOverlayStatusTracker.state.value
    assertEquals(FloatingOverlayStatus.RECOVERING, snapshot.status)
    assertEquals(1, snapshot.recoveryCount)
    assertTrue(snapshot.lastRecoveryAtMs > 0L)
    assertTrue(snapshot.recentLogs.size <= 30)
    assertTrue(snapshot.recentLogs.last().contains("Event #40"))
  }

  @Test
  fun `announcement daily counter resets across dates and enforces anti duplicate id`() = runBlocking {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val prefs = DrxPreferences(context)
    prefs.resetAll()

    val defaults = prefs.prefsFlow.first()
    assertEquals(1, defaults.announcementMinPerDay)
    assertEquals(4, defaults.announcementMaxPerDay)
    assertFalse(defaults.floatingAutoCloseOnExit)

    prefs.recordSentAnnouncement(
      messageId = "msg_a",
      categoryId = "cat_tips",
      timestampMs = 1_000_000L,
      localDateKey = "2026-11-28",
    )
    prefs.recordSentAnnouncement(
      messageId = "msg_b",
      categoryId = "cat_boost",
      timestampMs = 2_000_000L,
      localDateKey = "2026-11-28",
    )
    var cur = prefs.prefsFlow.first()
    assertEquals("2026-11-28", cur.lastNotificationDate)
    assertEquals(2, cur.dailyNotificationCount)
    assertEquals("msg_b", cur.lastNotificationId)

    prefs.recordSentAnnouncement(
      messageId = "msg_c",
      categoryId = "cat_hud",
      timestampMs = 3_000_000L,
      localDateKey = "2026-11-29",
    )
    cur = prefs.prefsFlow.first()
    assertEquals("2026-11-29", cur.lastNotificationDate)
    assertEquals(1, cur.dailyNotificationCount)
    assertEquals("msg_c", cur.lastNotificationId)

    val cal = Calendar.getInstance().apply {
      set(Calendar.HOUR_OF_DAY, 8)
      set(Calendar.MINUTE, 0)
    }
    val slots =
      AnnouncementSchedulePlanner.generateRandomTimestampsForWindow(
        nowMs = cal.timeInMillis,
        minPerDay = 1,
        maxPerDay = 4,
        quietStartHour = 22,
        quietEndHour = 7,
      )
    assertTrue(slots.size in 1..4)
  }

  @Test
  fun `social metrics parser and tiktok adapter enforce real data and locked supporter`() = runBlocking {
    val ytJson =
      """
      {
        "items": [
          {
            "snippet": { "title": "DerreXSA" },
            "statistics": {
              "subscriberCount": "12450",
              "hiddenSubscriberCount": false
            }
          }
        ]
      }
      """.trimIndent()
    val parsed = YouTubeMetricsParser.parseChannelApiResponse(ytJson)
    assertEquals("12.5K", parsed.displayMetric)
    assertEquals("LIVE", parsed.sourceBadge)
    assertEquals("DerreXSA", parsed.profileDisplayName)

    val hiddenJson =
      """
      {
        "items": [
          {
            "snippet": { "title": "DerreXSA" },
            "statistics": { "hiddenSubscriberCount": true }
          }
        ]
      }
      """.trimIndent()
    val hiddenParsed = YouTubeMetricsParser.parseChannelApiResponse(hiddenJson)
    assertNull(hiddenParsed.displayMetric)
    assertEquals("UNAVAILABLE", hiddenParsed.sourceBadge)

    assertEquals("2.50M", YouTubeMetricsParser.formatCompactCount(2_500_000L))
    assertEquals("NANAY", SocialLinks.SUPPORTER_NAME)
    assertEquals("@naila27302", SocialLinks.SUPPORTER_TIKTOK)

    val ttAdapter = DefaultTikTokMetricsAdapter { _, _ -> true }
    val ttStatus = ttAdapter.fetchCreatorFollowers(SocialLinks.TIKTOK_USERNAME, SocialLinks.TIKTOK_URL)
    assertNull(ttStatus.displayMetric)
    assertEquals("UNAVAILABLE", ttStatus.sourceBadge)
    assertTrue(ttStatus.isReachable)
  }

  @Test
  fun `update manifest parser supports bugFixes improvements releaseChannel and aliases`() {
    val json =
      """
      {
        "appId": "${BuildConfig.APPLICATION_ID}",
        "versionName": "1.35.0",
        "versionCode": ${BuildConfig.VERSION_CODE + 5},
        "releaseDate": "2026-12-01",
        "releaseChannel": "beta",
        "releaseNotes": ["Control Island 2.0", "Persistent Overlay Watchdog"],
        "bugFixes": ["Fixed overlay drop on Recent Apps", "Fixed orientation re-attach"],
        "improvements": ["Added live YouTube API counter", "Added random 1-4/day announcements"],
        "apkUrl": "https://updates.example.com/drx/DRX-v1.35.0.apk",
        "apkSize": 28450000,
        "mandatory": false
      }
      """.trimIndent()

    val manifests = UpdatePolicyEngine.parseManifestJson(json)
    assertEquals(1, manifests.size)
    val m = manifests.first()
    assertEquals("1.35.0", m.versionName)
    assertEquals(BuildConfig.VERSION_CODE + 5, m.versionCode)
    assertEquals("beta", m.releaseChannel)
    assertEquals("https://updates.example.com/drx/DRX-v1.35.0.apk", m.downloadUrl)
    assertEquals(28_450_000L, m.fileSizeBytes)
    assertTrue(m.releaseNotes.contains("Control Island 2.0"))
    assertEquals(2, m.bugFixes.size)
    assertEquals(2, m.improvements.size)
  }

  @Test
  fun `update news screen renders manifest release notes bug fixes and improvements`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val updateVm = obtainUpdateVm(app)
    updateVm.testManifestJson(
      """
      {
        "appId": "${BuildConfig.APPLICATION_ID}",
        "versionName": "1.35.0",
        "versionCode": ${BuildConfig.VERSION_CODE + 2},
        "releaseDate": "2026-12-02",
        "releaseChannel": "stable",
        "releaseNotes": ["New DRX Control Island 2.0 overlay"],
        "bugFixes": ["Persistent floating service recovery"],
        "improvements": ["Upgraded telemetry bars"],
        "downloadUrl": "https://updates.example.com/drx/DRX-v1.35.0.apk",
        "fileSizeBytes": 27000000
      }
      """.trimIndent(),
      sourceLabel = "Test Manifest",
    )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          UpdateNewsScreen(updateViewModel = updateVm, onOpenUpdateCenter = {}, onBack = {})
        }
      }
    }

    composeTestRule.waitUntil(timeoutMillis = 5_000L) {
      updateVm.uiState.value.selectedManifest?.versionName == "1.35.0"
    }
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("update_news_latest_card"))
    composeTestRule.onNodeWithTag("update_news_latest_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_news_download_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("update_news_whats_new_card"))
    composeTestRule.onNodeWithTag("update_news_whats_new_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("update_news_bug_fixes_card"))
    composeTestRule.onNodeWithTag("update_news_bug_fixes_card").assertIsDisplayed()
    composeTestRule.onNodeWithText("• Persistent floating service recovery").assertIsDisplayed()
    composeTestRule.onNodeWithTag("update_news_list")
      .performScrollToNode(hasTestTag("update_news_improvements_card"))
    composeTestRule.onNodeWithTag("update_news_improvements_card").assertIsDisplayed()
  }

  @Test
  fun `control island 2 builder inflates dock gauge tabs and binds honest GPU NA`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val gauge = DrxCircularFpsGaugeView(context)
    gauge.updateTelemetry(fpsValue = 60f, targetMaxFps = 120f, monitoringActive = true, animationsEnabled = false)
    gauge.measure(
      View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
      View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
    )
    gauge.layout(0, 0, 200, 200)

    val bindings =
      DrxControlIsland2Builder.build(
        context = context,
        prefs = DrxUserPrefs(animationsEnabled = false),
        activeTab = Island2Tab.GAMING_TOOLS,
        shortcuts = tweaks.resolveFloatingAppShortcuts(),
        tweaksManager = tweaks,
        voicePreset = VoicePreset.NORMAL,
        isVoicePreviewRunning = false,
        isRecording = false,
        timerRunning = false,
        callbacks =
          ControlIsland2Callbacks(
            onCollapseOnly = {},
            onOpenSettings = {},
            onOpenRoute = {},
            onSelectTab = {},
            onSelectProfile = {},
            onLaunchShortcut = {},
            onLaunchGame = {},
            onScreenshot = {},
            onScreenRecorder = {},
            onVoiceChanger = {},
            onBoostMemory = {},
            onQuickNotes = {},
            onToggleLiveHud = {},
            onToggleTimer = {},
            onResetTimer = {},
          ),
      )

    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = bindings,
      telemetry = SystemTelemetry(),
      prefs = DrxUserPrefs(animationsEnabled = false),
      elapsedSeconds = 75L,
      timerRunning = true,
      isRecording = false,
      recElapsedSeconds = 0,
      isIndo = false,
    )

    assertNotNull(bindings.rootAssembly)
    val dockScroll = bindings.dockContainer.getChildAt(0) as android.view.ViewGroup
    val dockItemsCol = dockScroll.getChildAt(0) as android.view.ViewGroup
    assertEquals(8, dockItemsCol.childCount)
    assertEquals("N/A", bindings.gpuBar.valueText.text.toString())
    assertEquals("01:15 •", bindings.timerReadoutView.text.toString())
    assertEquals(View.VISIBLE, bindings.toolsPage.visibility)
    assertEquals(View.GONE, bindings.gamesPage.visibility)
  }
}
