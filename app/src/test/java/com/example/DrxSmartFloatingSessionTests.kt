package com.example

import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.GamingProfile
import com.example.data.model.SystemTelemetry
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.i18n.EnglishStrings
import com.example.i18n.LocalStrings
import com.example.system.ControlIsland2Callbacks
import com.example.system.DrxControlIsland2Builder
import com.example.system.FloatingDiagnosticCategory
import com.example.system.FloatingHudController
import com.example.system.FloatingOverlayStatus
import com.example.system.FloatingOverlayStatusTracker
import com.example.system.FloatingSidebarService
import com.example.system.ForegroundCategory
import com.example.system.ForegroundPackageDetector
import com.example.system.Island2Tab
import com.example.system.OverlayLifecycleState
import com.example.system.SmartFloatingSessionEngine
import com.example.system.SmartFloatingSessionManager
import com.example.system.SmartFloatingSessionSnapshot
import com.example.system.SmartFloatingSessionState
import com.example.system.SystemTweaksManager
import com.example.ui.screens.FloatingSidebarScreen
import com.example.ui.theme.DrxGameTurboTheme
import com.example.ui.viewmodel.DrxMainViewModel
import java.util.concurrent.atomic.AtomicInteger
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
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSettings

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.LEGACY)
class DrxSmartFloatingSessionTests {

  @get:Rule val composeTestRule = createComposeRule()

  @Before
  fun setUp() {
    SmartFloatingSessionManager.resetForTests()
    FloatingOverlayStatusTracker.resetForTests()
    ShadowSettings.setCanDrawOverlays(true)
  }

  @After
  fun tearDown() {
    SmartFloatingSessionManager.resetForTests()
    FloatingOverlayStatusTracker.resetForTests()
  }

  // TEST A: Active gameplay stays alive continuously (> 60s), timer advances cleanly
  @Test
  fun testA_activeGameplayRemainsAliveAcrossExtendedSessionTicks() {
    val gamePkg = "com.mobile.legends"
    var s =
      SmartFloatingSessionEngine.startSession(
        current = SmartFloatingSessionSnapshot(),
        gamePackage = gamePkg,
        gameName = "Mobile Legends",
        elapsedMs = 1_000L,
        wallMs = 1_700_000_000_000L,
      )

    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.shouldShowOverlay)
    assertTrue(s.hasLiveSession)

    // Initial launch grace even if launcher reports briefly in first 2s
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.google.android.apps.nexuslauncher",
        category = ForegroundCategory.LAUNCHER,
        screenOn = true,
        elapsedMs = 2_500L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.shouldShowOverlay)

    // Active ticks inside game for > 75 seconds
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = gamePkg,
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 76_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.shouldShowOverlay)
    assertEquals(75L, s.computeActiveElapsedSeconds(76_000L))
    assertEquals("GAME ACTIVE — 01:15", s.formatStatusBanner(76_000L, isIndo = false))
  }

  // TEST B: Notification shade / Quick Settings / IME never trigger 90s teardown
  @Test
  fun testB_transientSystemUiHoldsSessionWithoutStarting90sTeardown() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val detector = ForegroundPackageDetector(context)
    assertEquals(
      ForegroundCategory.TRANSIENT_SYSTEM_UI,
      detector.classifyPackage("com.android.systemui", emptySet(), "com.mobile.legends"),
    )
    assertEquals(
      ForegroundCategory.TRANSIENT_SYSTEM_UI,
      detector.classifyPackage("com.google.android.inputmethod.latin", emptySet(), "com.mobile.legends"),
    )

    var s =
      SmartFloatingSessionEngine.startSession(
        current = SmartFloatingSessionSnapshot(),
        gamePackage = "com.mobile.legends",
        gameName = "Mobile Legends",
        elapsedMs = 10_000L,
        wallMs = 1_700_000_000_000L,
      )

    // Pull down notification shade -> remains GAME_ACTIVE, no countdown started, overlay hidden cleanly
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.android.systemui",
        category = ForegroundCategory.TRANSIENT_SYSTEM_UI,
        screenOn = true,
        elapsedMs = 20_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.isTransientSystemUi)
    assertFalse(s.shouldShowOverlay)
    assertEquals(0L, s.pauseStartedElapsedMs)

    // Even if shade stays open 120s, session does NOT expire
    s = SmartFloatingSessionEngine.tick(s, elapsedMs = 140_000L)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)

    // Close shade -> overlay returns immediately
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.mobile.legends",
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 142_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertFalse(s.isTransientSystemUi)
    assertTrue(s.shouldShowOverlay)
  }

  // TEST C: External app hides HUD immediately and resumes seamlessly when returning < 90s
  @Test
  fun testC_externalAppHidesImmediatelyAndAutoRestoresWhenReturningWithin90s() {
    val gamePkg = "com.tencent.ig"
    var s =
      SmartFloatingSessionEngine.startSession(
        current = SmartFloatingSessionSnapshot(),
        gamePackage = gamePkg,
        gameName = "PUBG Mobile",
        elapsedMs = 10_000L,
        wallMs = 1_700_000_000_000L,
      )

    // Advance 30s active gameplay
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = gamePkg,
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 40_000L,
      )
    assertEquals(30L, s.computeActiveElapsedSeconds(40_000L))

    // Switch to WhatsApp -> immediate TEMPORARILY_BACKGROUND + overlay OFF + 90s remaining
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.whatsapp",
        category = ForegroundCategory.OTHER_APP,
        screenOn = true,
        elapsedMs = 40_000L,
      )
    assertEquals(SmartFloatingSessionState.TEMPORARILY_BACKGROUND, s.state)
    assertFalse(s.shouldShowOverlay)
    assertEquals(90_000L, s.computeGraceRemainingMs(40_000L))
    assertEquals("SESSION PAUSED — 01:30 LEFT", s.formatStatusBanner(40_000L, isIndo = false))

    // After 45s in WhatsApp -> still paused, 45s left, HUD still hidden
    s = SmartFloatingSessionEngine.tick(s, elapsedMs = 85_000L)
    assertEquals(SmartFloatingSessionState.TEMPORARILY_BACKGROUND, s.state)
    assertFalse(s.shouldShowOverlay)
    assertEquals("SESSION PAUSED — 00:45 LEFT", s.formatStatusBanner(85_000L, isIndo = false))

    // Return to PUBG Mobile at +46s -> auto-restored GAME_ACTIVE with original 30s active timer preserved!
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = gamePkg,
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 86_000L,
      )
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.shouldShowOverlay)
    assertEquals(30L, s.computeActiveElapsedSeconds(86_000L))
  }

  // TEST D: Home Screen exit hides HUD immediately and ends session cleanly at 90s
  @Test
  fun testD_homeLauncherHidesHudImmediatelyAndEndsSessionAfter90Seconds() {
    val gamePkg = "com.miHoYo.GenshinImpact"
    var s =
      SmartFloatingSessionEngine.startSession(
        current = SmartFloatingSessionSnapshot(),
        gamePackage = gamePkg,
        gameName = "Genshin Impact",
        elapsedMs = 5_000L,
        wallMs = 1_700_000_000_000L,
      )

    // Exit to Home after 20s
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.google.android.apps.nexuslauncher",
        category = ForegroundCategory.LAUNCHER,
        screenOn = true,
        elapsedMs = 25_000L,
      )
    assertEquals(SmartFloatingSessionState.TEMPORARILY_BACKGROUND, s.state)
    assertFalse(s.shouldShowOverlay)
    assertEquals("home_launcher", s.pauseReason)

    // 89s elapsed -> still hidden, 1s left
    s = SmartFloatingSessionEngine.tick(s, elapsedMs = 114_000L)
    assertEquals(SmartFloatingSessionState.TEMPORARILY_BACKGROUND, s.state)
    assertFalse(s.shouldShowOverlay)

    // At 90,000ms -> SESSION_ENDED
    s = SmartFloatingSessionEngine.tick(s, elapsedMs = 115_000L)
    assertEquals(SmartFloatingSessionState.SESSION_ENDED, s.state)
    assertFalse(s.hasLiveSession)
    assertFalse(s.shouldShowOverlay)
    assertTrue(s.endReason.contains("90s"))
  }

  // TEST E: Manual End Session & View Cleanup leaves no leaked overlay views
  @Test
  fun testE_manualEndSessionDestroysControllerViewsAndResetsState() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val controller = FloatingHudController(context, wm) { true }
    val prefs = DrxUserPrefs(animationsEnabled = false)

    assertTrue(
      controller.showOverlay("test_active", prefs) {
        View(context)
      }
    )
    assertEquals(OverlayLifecycleState.SHOWING, controller.overlayState)
    assertNotNull(controller.handleView)

    controller.expandPanel(
      prefs = prefs,
      createBackdropAndBindings = {
        val backdrop = FrameLayout(context)
        val bindings =
          DrxControlIsland2Builder.build(
            context = context,
            prefs = prefs,
            activeTab = Island2Tab.PERFORMANCE,
            shortcuts = emptyList(),
            tweaksManager = SystemTweaksManager(context),
            voicePreset = VoicePreset.NORMAL,
            isVoicePreviewRunning = false,
            isRecording = false,
            timerRunning = false,
            callbacks = ControlIsland2Callbacks({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
          )
        backdrop.addView(bindings.rootAssembly)
        backdrop to bindings
      },
      onAttachSuccess = {},
    )
    assertTrue(controller.isExpanded)
    assertNotNull(controller.panelBackdrop)

    controller.destroyOverlay("user_end_session")
    assertEquals(OverlayLifecycleState.DESTROYED, controller.overlayState)
    assertNull(controller.handleView)
    assertNull(controller.panelBackdrop)
    assertFalse(controller.isExpanded)
  }

  // TEST F: Screen Off hides overlay cleanly without terminating session; unlock into game restores HUD
  @Test
  fun testF_screenOffHidesOverlayWithoutKillingSessionAndUnlockRestoresWhenInGame() {
    var s =
      SmartFloatingSessionEngine.startSession(
        current = SmartFloatingSessionSnapshot(),
        gamePackage = "com.mobile.legends",
        gameName = "Mobile Legends",
        elapsedMs = 10_000L,
        wallMs = 1_700_000_000_000L,
      )

    // Screen turns OFF at +20s -> HUD hides immediately, state remains GAME_ACTIVE
    s = SmartFloatingSessionEngine.onScreenStateChanged(s, screenOn = false, elapsedMs = 30_000L)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.isScreenOff)
    assertFalse(s.shouldShowOverlay)

    // Ticks while screen is off for 3 minutes do NOT kill the active session or consume active game timer
    s = SmartFloatingSessionEngine.tick(s, elapsedMs = 210_000L)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertEquals(20L, s.computeActiveElapsedSeconds(210_000L))

    // Screen turns ON directly back in game -> overlay returns immediately!
    s = SmartFloatingSessionEngine.onScreenStateChanged(s, screenOn = true, elapsedMs = 211_000L)
    s =
      SmartFloatingSessionEngine.onForegroundObserved(
        current = s,
        foregroundPackage = "com.mobile.legends",
        category = ForegroundCategory.GAME,
        screenOn = true,
        elapsedMs = 211_000L,
      )
    assertFalse(s.isScreenOff)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, s.state)
    assertTrue(s.shouldShowOverlay)
  }

  // TEST G: Idempotent show/hide/restore, orientation bounds clamping & bounded recovery
  @Test
  fun testG_controllerPreventsDuplicateHandlesAndBoundsRecoveryOnDetach() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    val controller = FloatingHudController(context, wm) { true }
    val prefs = DrxUserPrefs(floatingPosY = 99999)
    val buildCalls = AtomicInteger(0)

    assertTrue(controller.createOverlay(prefs) { buildCalls.incrementAndGet(); View(context) })
    assertEquals(OverlayLifecycleState.CREATED_HIDDEN, controller.overlayState)
    assertEquals(1, buildCalls.get())

    // Repeated showOverlay does NOT build duplicate handle views
    assertTrue(controller.showOverlay("first", prefs) { buildCalls.incrementAndGet(); View(context) })
    assertTrue(controller.showOverlay("second", prefs) { buildCalls.incrementAndGet(); View(context) })
    assertEquals(OverlayLifecycleState.SHOWING, controller.overlayState)
    assertEquals(1, buildCalls.get())

    // Position clamped cleanly to screen bounds
    val clampedY = controller.handleLayoutParams!!.y
    assertTrue("Expected clampedY < 99999, got $clampedY", clampedY < 99999 && clampedY > 0)

    // Hide keeps CREATED_HIDDEN without destroying handle
    controller.hideOverlay("whatsapp")
    assertEquals(OverlayLifecycleState.CREATED_HIDDEN, controller.overlayState)
    assertEquals(View.GONE, controller.handleView?.visibility)

    // Restore on existing attached handle reuses it without counting recovery
    assertTrue(controller.restoreOverlay("back_to_game", prefs, nowElapsedMs = 1_000L) { buildCalls.incrementAndGet(); View(context) })
    assertEquals(1, buildCalls.get())
    assertEquals(OverlayLifecycleState.SHOWING, controller.overlayState)
    assertEquals(View.VISIBLE, controller.handleView?.visibility)
    assertEquals(0, controller.recoveryAttempts)

    controller.destroyOverlay("test_cleanup")
  }

  // TEST H: Persistent HUD settings + Control Island visible stats + Settings/Diagnostics Compose UI
  @Test
  fun testH_persistentHudConfigAndDiagnosticsUiWorkEndToEnd() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val prefsStore = DrxPreferences(app)

    runBlocking {
      prefsStore.setFloatingLastTab(Island2Tab.GAMING_TOOLS.name)
      prefsStore.setFloatingVisibleStats(setOf("FPS", "RAM", "TEMP"))
      prefsStore.setFloatingGestureAndAnimConfig(
        dragEnabled = false,
        swipeExpandEnabled = false,
        animationSpeed = 1.3f,
      )
      val saved = prefsStore.prefsFlow.first()
      assertEquals(Island2Tab.GAMING_TOOLS.name, saved.floatingLastTab)
      assertEquals(setOf("FPS", "RAM", "TEMP"), saved.floatingVisibleStats)
      assertFalse(saved.floatingGestureDragEnabled)
      assertFalse(saved.floatingGestureSwipeExpandEnabled)
      assertEquals(1.3f, saved.floatingAnimationSpeed, 0.01f)

      // Control Island builder obeys floatingVisibleStats filter
      val tweaks = SystemTweaksManager(app)
      val bindings =
        DrxControlIsland2Builder.build(
          context = app,
          prefs = saved,
          activeTab = Island2Tab.PERFORMANCE,
          shortcuts = emptyList(),
          tweaksManager = tweaks,
          voicePreset = VoicePreset.NORMAL,
          isVoicePreviewRunning = false,
          isRecording = false,
          timerRunning = false,
          callbacks = ControlIsland2Callbacks({}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}),
        )
      assertEquals(View.VISIBLE, bindings.fpsGauge.visibility)
      assertEquals(View.GONE, bindings.cpuBar.row.visibility)
      assertEquals(View.VISIBLE, bindings.ramBar.row.visibility)
      assertEquals(View.GONE, bindings.batBar.row.visibility)
      assertEquals(View.VISIBLE, bindings.tempBar.row.visibility)
      assertEquals(View.GONE, bindings.netBar.row.visibility)
    }

    // Verify FloatingSidebarScreen renders Smart Session pill, Usage Access button, Stat filter chips, and Diagnostics modal
    FloatingOverlayStatusTracker.logDiagnostic(
      category = FloatingDiagnosticCategory.SESSION,
      summary = "Test session started",
      sessionState = "GAME_ACTIVE",
    )
    SmartFloatingSessionManager.startSession(
      gamePackage = "com.mobile.legends",
      gameName = "Mobile Legends",
      elapsedMs = 5_000L,
      wallMs = 1_700_000_000_000L,
    )

    val vm = ViewModelProvider(ViewModelStore(), ViewModelProvider.AndroidViewModelFactory.getInstance(app))[DrxMainViewModel::class.java]
    composeTestRule.setContent {
      CompositionLocalProvider(LocalStrings provides EnglishStrings) {
        DrxGameTurboTheme(darkTheme = true) {
          FloatingSidebarScreen(
            prefs = DrxUserPrefs(activeProfile = GamingProfile.PERFORMANCE),
            viewModel = vm,
            onBack = {},
          )
        }
      }
    }

    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithTag("smart_session_status_pill").assertIsDisplayed()
    composeTestRule.onNodeWithTag("end_floating_session_button").assertIsDisplayed()
    composeTestRule.onNodeWithTag("open_usage_access_button").assertIsDisplayed()

    composeTestRule.onNodeWithTag("floating_sidebar_list")
      .performScrollToNode(hasTestTag("floating_gesture_drag_switch"))
    composeTestRule.onNodeWithTag("floating_gesture_drag_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_gesture_swipe_switch").assertIsDisplayed()
    composeTestRule.onNodeWithTag("floating_reduce_motion_switch").assertIsDisplayed()

    composeTestRule.onNodeWithTag("floating_sidebar_list")
      .performScrollToNode(hasTestTag("stat_chip_FPS"))
    composeTestRule.onNodeWithTag("stat_chip_FPS").assertIsDisplayed()
    composeTestRule.onNodeWithTag("stat_chip_NETWORK").assertIsDisplayed()

    composeTestRule.onNodeWithTag("floating_sidebar_list")
      .performScrollToNode(hasTestTag("open_floating_diagnostics_btn"))
    composeTestRule.onNodeWithTag("open_floating_diagnostics_btn").assertIsDisplayed().performClick()
    composeTestRule.waitForIdle()
  }

  // TEST I: Notification actions (End Session, safe Show HUD) & overlay permission revocation
  @Test
  fun testI_serviceNotificationActionsAndOverlayPermissionRevocation() {
    val app = ApplicationProvider.getApplicationContext<Application>()
    val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    val controller = Robolectric.buildService(FloatingSidebarService::class.java).create()
    val service = controller.get()

    // 1. Start game session via ACTION_GAME_FOREGROUND
    val startGameIntent =
      Intent(app, FloatingSidebarService::class.java).apply {
        action = FloatingSidebarService.ACTION_GAME_FOREGROUND
        putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_PKG, "com.mobile.legends")
        putExtra(FloatingSidebarService.EXTRA_LAUNCHED_GAME_NAME, "Mobile Legends")
      }
    controller.startCommand(0, 1)
    service.onStartCommand(startGameIntent, 0, 2)
    shadowOf(Looper.getMainLooper()).idle()

    assertTrue(FloatingSidebarService.isRunning)
    assertEquals(SmartFloatingSessionState.GAME_ACTIVE, SmartFloatingSessionManager.current().state)
    assertEquals("Mobile Legends", SmartFloatingSessionManager.current().gameName)

    // Verify persistent notification has both Show HUD & End Session actions
    val activeNotif = shadowOf(nm).getNotification(FloatingSidebarService.NOTIF_ID)
    assertNotNull(activeNotif)
    val actionTitles = activeNotif.actions?.map { it.title.toString() }.orEmpty()
    assertTrue("Expected Show HUD/Tampilkan HUD action, got $actionTitles", actionTitles.any { it.contains("HUD") })
    assertTrue("Expected End Session/Akhiri Sesi action, got $actionTitles", actionTitles.any { it.contains("End") || it.contains("Akhiri") })

    // 2. When temporarily backgrounded in WhatsApp, tapping Show HUD refuses to plaster overlay
    SmartFloatingSessionManager.onForegroundObserved(
      foregroundPackage = "com.whatsapp",
      category = ForegroundCategory.OTHER_APP,
      screenOn = true,
      elapsedMs = SmartFloatingSessionManager.current().sessionStartElapsedMs + 15_000L,
    )
    assertEquals(SmartFloatingSessionState.TEMPORARILY_BACKGROUND, SmartFloatingSessionManager.current().state)
    service.onStartCommand(Intent(app, FloatingSidebarService::class.java).setAction(FloatingSidebarService.ACTION_NOTIFICATION_SHOW_HUD), 0, 3)
    shadowOf(Looper.getMainLooper()).idle()
    assertFalse(SmartFloatingSessionManager.current().shouldShowOverlay)

    // 3. End Session notification action cleanly stops service and resets session
    service.onStartCommand(Intent(app, FloatingSidebarService::class.java).setAction(FloatingSidebarService.ACTION_END_SESSION), 0, 4)
    shadowOf(Looper.getMainLooper()).idle()
    assertFalse(FloatingSidebarService.isRunning)
    assertEquals(SmartFloatingSessionState.INACTIVE, SmartFloatingSessionManager.current().state)

    controller.destroy()

    // 4. Overlay permission revocation during start posts PERM_ALERT_NOTIF_ID & PERMISSION_REQUIRED
    ShadowSettings.setCanDrawOverlays(false)
    val revokedController = Robolectric.buildService(FloatingSidebarService::class.java).create()
    revokedController.get().onStartCommand(
      Intent(app, FloatingSidebarService::class.java).setAction(FloatingSidebarService.ACTION_START),
      0,
      5,
    )
    shadowOf(Looper.getMainLooper()).idle()

    assertFalse(FloatingSidebarService.isRunning)
    assertEquals(FloatingOverlayStatus.PERMISSION_REQUIRED, FloatingOverlayStatusTracker.state.value.status)
    assertNotNull(shadowOf(nm).getNotification(FloatingSidebarService.PERM_ALERT_NOTIF_ID))
    revokedController.destroy()
  }
}
