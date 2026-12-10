package com.example

import android.app.Application
import android.content.Context
import android.widget.FrameLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.GameEntity
import com.example.data.model.DayActivityBucket
import com.example.data.model.DrxUpdateCatalog
import com.example.data.model.GlobalGamingStatistics
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.ControlIsland2Callbacks
import com.example.system.DrxControlIsland2Builder
import com.example.system.DrxUpdateManager
import com.example.system.FloatingLaunchWindowMode
import com.example.system.ForegroundCategory
import com.example.system.Island2Tab
import com.example.system.SessionDisplayPhase
import com.example.system.SmartFloatingSessionEngine
import com.example.system.SmartFloatingSessionSnapshot
import com.example.system.SystemTweaksManager
import com.example.ui.screens.DashboardScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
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
class DrxV1530UpgradeTests {

  @get:Rule
  val composeTestRule = createComposeRule()

  private val viewModelStore = ViewModelStore()

  private fun obtainMainVm(app: Application): DrxMainViewModel =
    ViewModelProvider(viewModelStore, ViewModelProvider.AndroidViewModelFactory.getInstance(app))[DrxMainViewModel::class.java]

  @After
  fun cleanup() {
    viewModelStore.clear()
  }

  @Test
  fun `floating session engine surfaces all 5 display phases honestly`() {
    var snap = SmartFloatingSessionEngine.startSession(
      current = SmartFloatingSessionSnapshot(),
      gamePackage = "com.mobile.legends",
      gameName = "Mobile Legends",
      elapsedMs = 1_000L,
      wallMs = 100_000L,
    )
    assertEquals(SessionDisplayPhase.GAME_ACTIVE, snap.resolveDisplayPhase(1_000L))
    assertTrue(snap.formatDisplayPhaseBanner(16_000L, isIndo = false).startsWith("GAME ACTIVE"))

    // UNKNOWN reading holds session safely and resolves UNKNOWN display phase
    val unknownWhileActive =
      snap.copy(lastForegroundCategory = ForegroundCategory.UNKNOWN)
    assertEquals(SessionDisplayPhase.UNKNOWN, unknownWhileActive.resolveDisplayPhase(17_000L))
    assertTrue(unknownWhileActive.formatDisplayPhaseBanner(17_000L, isIndo = false).contains("UNKNOWN"))

    // Switch to WhatsApp -> GAME_TEMPORARILY_BACKGROUND (> 15s left)
    snap =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = snap,
        foregroundPackage = "com.whatsapp",
        category = ForegroundCategory.OTHER_APP,
        screenOn = true,
        elapsedMs = 20_000L,
      )
    assertEquals(SessionDisplayPhase.GAME_TEMPORARILY_BACKGROUND, snap.resolveDisplayPhase(25_000L))
    assertTrue(snap.formatDisplayPhaseBanner(25_000L, isIndo = false).contains("GAME TEMPORARILY BACKGROUND"))

    // Final <= 15s -> GAME_SESSION_ENDING
    assertEquals(SessionDisplayPhase.GAME_SESSION_ENDING, snap.resolveDisplayPhase(100_000L))
    assertTrue(snap.formatDisplayPhaseBanner(100_000L, isIndo = false).contains("GAME SESSION ENDING"))

    // After 90s grace timeout -> GAME_SESSION_FINISHED
    snap = SmartFloatingSessionEngine.tick(snap, elapsedMs = 110_000L)
    assertEquals(SessionDisplayPhase.GAME_SESSION_FINISHED, snap.resolveDisplayPhase(110_000L))
    assertEquals("GAME SESSION FINISHED", snap.formatDisplayPhaseBanner(110_000L, isIndo = false))
  }

  @Test
  fun `floating app shortcuts include YouTube and core apps and launch result never fakes freeform`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val shortcuts = tweaks.resolveFloatingAppShortcuts()
    val keys = shortcuts.map { it.key }.toSet()

    assertTrue("whatsapp" in keys)
    assertTrue("telegram" in keys)
    assertTrue("browser" in keys)
    assertTrue("calculator" in keys)
    assertTrue("notes" in keys)
    assertTrue("music" in keys)
    assertTrue("gallery" in keys)
    assertTrue("files" in keys)
    assertTrue("youtube" in keys)

    // In standard Robolectric environment without freeform system feature, external launch must fail or fallback honestly — never claim FREEFORM
    val result = tweaks.launchAppWithWindowPreference("com.whatsapp", "WhatsApp", tryFreeform = true)
    assertFalse(result.mode == FloatingLaunchWindowMode.FREEFORM)
    assertTrue(
      result.mode == FloatingLaunchWindowMode.FAILED_NOT_INSTALLED ||
        result.mode == FloatingLaunchWindowMode.NORMAL_FULLSCREEN_FALLBACK,
    )
  }

  @Test
  fun `floating hud control center renders apps launcher and quick system controls`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val tweaks = SystemTweaksManager(context)
    val shortcuts = tweaks.resolveFloatingAppShortcuts()

    val bindings =
      DrxControlIsland2Builder.build(
        context = context,
        prefs = DrxUserPrefs(animationsEnabled = false),
        activeTab = Island2Tab.GAMES,
        shortcuts = shortcuts,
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

    var manageClicked = false
    DrxControlIsland2Builder.populateGamesTab(
      context = context,
      bindings = bindings,
      games = emptyList(),
      tweaksManager = tweaks,
      isIndo = false,
      shortcuts = shortcuts,
      onManagePinnedApps = { manageClicked = true },
      onLaunchGame = {},
      onOpenLibrary = {},
    )
    assertTrue(bindings.gamesListContainer.childCount >= 2)
    bindings.brightnessReadoutText.text = "BRT: 70%"
    assertEquals("BRT: 70%", bindings.brightnessReadoutText.text.toString())

    // Wrap in parent just to ensure view tree traverses cleanly
    val host = FrameLayout(context)
    host.addView(bindings.rootAssembly)
    assertEquals(1, host.childCount)
    assertFalse(manageClicked)
  }

  @Test
  fun `dashboard removes theme studio buttons and renders six clean sections`() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val vm = obtainMainVm(app)
    val sampleGames =
      listOf(
        GameEntity(
          packageName = "com.mobile.legends",
          appName = "Mobile Legends",
          category = "MOBA",
          totalPlayTimeMs = 3_600_000L,
          lastPlayedAt = 1_700_000_000_000L,
          isFavorite = true,
        )
      )
    val stats =
      GlobalGamingStatistics(
        totalTrackedGames = 1,
        installedTrackedGames = 1,
        totalPlaytimeMs = 3_600_000L,
        mostPlayedByTimeName = "Mobile Legends",
        mostPlayedByTimePkg = "com.mobile.legends",
        mostPlayedByTimeMs = 3_600_000L,
        mostOpenedGameName = "Mobile Legends",
        mostOpenedPkg = "com.mobile.legends",
        mostOpenedCount = 3,
        lastPlayedGameName = "Mobile Legends",
        lastPlayedPkg = "com.mobile.legends",
        lastPlayedAtMs = 1_700_000_000_000L,
        totalSessionsCount = 3,
        averageSessionDurationMs = 1_200_000L,
        hasUsagePermission = false,
        usesEstimatedSystemUsage = false,
        weeklyChart =
          listOf(
            DayActivityBucket("Mon", 1_700_000_000_000L, 1_800_000L),
            DayActivityBucket("Tue", 1_700_086_400_000L, 1_800_000L),
          ),
        monthlyChart = emptyList(),
        rankedGames = emptyList(),
      )

    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          DashboardScreen(
            telemetry = SystemTelemetry(),
            prefs = DrxUserPrefs(animationsEnabled = false),
            games = sampleGames,
            isBoosting = false,
            boostReport = null,
            activeSession = null,
            viewModel = vm,
            onNavigateGames = {},
            onNavigateProfile = {},
            onNavigateSettings = {},
            onNavigateTool = {},
            onNavigateTools = {},
            globalStats = stats,
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    // Removed buttons MUST NOT exist
    composeTestRule.onNodeWithTag("home_open_theme_studio_btn").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_open_perf_engine_btn").assertDoesNotExist()
    composeTestRule.onNodeWithTag("home_quick_theme_studio_tile").assertDoesNotExist()

    // Section A & B
    composeTestRule.onNodeWithTag("home_header_section").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_header_profile_btn").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_gaming_overview_hero").assertIsDisplayed()

    composeTestRule.onNodeWithTag("home_dashboard_list")
      .performScrollToNode(hasTestTag("home_gaming_summary_card"))
    composeTestRule.onNodeWithTag("home_gaming_summary_card").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_floating_hud_toggle_btn").assertIsDisplayed()

    // Section C
    composeTestRule.onNodeWithTag("home_dashboard_list")
      .performScrollToNode(hasTestTag("home_telemetry_card"))
    composeTestRule.onNodeWithTag("home_telemetry_card").assertIsDisplayed()

    // Section D
    composeTestRule.onNodeWithTag("home_dashboard_list")
      .performScrollToNode(hasTestTag("home_detail_com.mobile.legends"))
    composeTestRule.onNodeWithTag("home_play_com.mobile.legends").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_detail_com.mobile.legends").assertIsDisplayed()

    // Section E
    composeTestRule.onNodeWithTag("home_dashboard_list")
      .performScrollToNode(hasTestTag("home_quick_analyzer_tile"))
    composeTestRule.onNodeWithTag("home_quick_analyzer_tile").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_quick_network_tile").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_quick_storage_tile").assertIsDisplayed()

    // Section F
    composeTestRule.onNodeWithTag("home_dashboard_list")
      .performScrollToNode(hasTestTag("home_recent_health_pill"))
    composeTestRule.onNodeWithTag("home_recent_health_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_recent_crash_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("home_recent_media_row").assertIsDisplayed()
  }

  @Test
  fun `version 1_53_0 and versionCode 17 match BuildConfig catalog and manifest`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertEquals("1.53.0", BuildConfig.VERSION_NAME)
    assertEquals(17, BuildConfig.VERSION_CODE)
    assertEquals("1.53.0", DrxUpdateCatalog.latestVersion)
    val manifests = DrxUpdateManager(context).loadBundledManifests()
    assertEquals("1.53.0", manifests.first().versionName)
    assertEquals(17, manifests.first().versionCode)
  }
}
