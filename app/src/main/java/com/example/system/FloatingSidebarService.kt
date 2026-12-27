package com.example.system

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import com.example.MainActivity
import com.example.MainRoutes
import com.example.R
import com.example.data.db.DrxDatabase
import com.example.data.db.DrxRepository
import com.example.data.db.GameEntity
import com.example.data.db.GameSessionEntity
import com.example.data.db.SessionTimelineEventEntity
import com.example.data.model.AnimationIntensity
import com.example.data.model.FloatingAppShortcut
import com.example.data.model.FloatingTriggerStyle
import com.example.data.model.GamingProfile
import com.example.data.model.SessionTimelineEventType
import com.example.data.model.VoicePreset
import com.example.data.prefs.DrxPreferences
import com.example.data.prefs.DrxUserPrefs
import com.example.ui.screens.ToolRoutes
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object DrxOverlayFonts {
  @Volatile private var cachedInterReg: Typeface? = null
  @Volatile private var cachedInterMed: Typeface? = null
  @Volatile private var cachedInterSemi: Typeface? = null
  @Volatile private var cachedInterBold: Typeface? = null
  @Volatile private var cachedManropeSemi: Typeface? = null
  @Volatile private var cachedManropeBold: Typeface? = null

  private fun load(context: Context, resId: Int, fallback: Typeface): Typeface =
    runCatching { ResourcesCompat.getFont(context, resId) }.getOrNull() ?: fallback

  fun interRegular(context: Context): Typeface =
    cachedInterReg ?: load(context, R.font.inter_regular, Typeface.SANS_SERIF).also { cachedInterReg = it }

  fun interMedium(context: Context): Typeface =
    cachedInterMed ?: load(context, R.font.inter_medium, Typeface.SANS_SERIF).also { cachedInterMed = it }

  fun interSemiBold(context: Context): Typeface =
    cachedInterSemi ?: load(context, R.font.inter_semibold, Typeface.DEFAULT_BOLD).also { cachedInterSemi = it }

  fun interBold(context: Context): Typeface =
    cachedInterBold ?: load(context, R.font.inter_bold, Typeface.DEFAULT_BOLD).also { cachedInterBold = it }

  fun manropeSemiBold(context: Context): Typeface =
    cachedManropeSemi ?: load(context, R.font.manrope_semibold, Typeface.DEFAULT_BOLD).also { cachedManropeSemi = it }

  fun manropeBold(context: Context): Typeface =
    cachedManropeBold ?: load(context, R.font.manrope_bold, Typeface.DEFAULT_BOLD).also { cachedManropeBold = it }
}

@SuppressLint("SetTextI18n")
class FloatingSidebarService : Service() {

  companion object {
    const val CHANNEL_ID = "drx_floating_sidebar_channel"
    const val ALERT_CHANNEL_ID = "drx_floating_permission_alert_channel"
    const val NOTIF_ID = 7001
    const val PERM_ALERT_NOTIF_ID = 7002

    const val ACTION_START = "com.derrex.gameturbo.ACTION_START_SIDEBAR"
    const val ACTION_STOP = "com.derrex.gameturbo.ACTION_STOP_SIDEBAR"
    const val ACTION_END_SESSION = "com.derrex.gameturbo.ACTION_END_GAME_SESSION"
    const val ACTION_REFRESH_STYLE = "com.derrex.gameturbo.ACTION_REFRESH_SIDEBAR"
    const val ACTION_SHOW_HUD = "com.derrex.gameturbo.ACTION_SHOW_HUD"
    const val ACTION_NOTIFICATION_SHOW_HUD = "com.derrex.gameturbo.ACTION_NOTIFICATION_SHOW_HUD"
    const val ACTION_HIDE_HUD = "com.derrex.gameturbo.ACTION_HIDE_HUD"
    const val ACTION_HOST_BACKGROUND = "com.derrex.gameturbo.ACTION_HOST_BACKGROUND"
    const val ACTION_GAME_FOREGROUND = "com.derrex.gameturbo.ACTION_GAME_FOREGROUND"
    const val EXTRA_LAUNCHED_GAME_PKG = "extra_launched_game_pkg"
    const val EXTRA_LAUNCHED_GAME_NAME = "extra_launched_game_name"

    @Volatile
    var isRunning: Boolean = false
      private set
  }

  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
  private lateinit var windowManager: WindowManager
  private lateinit var telemetryMonitor: TelemetryMonitor
  private lateinit var tweaksManager: SystemTweaksManager
  private lateinit var prefs: DrxPreferences
  private lateinit var repository: DrxRepository
  private lateinit var voiceEngine: VoiceStudioEngine
  private lateinit var miniWindowManager: FloatingMiniWindowManager
  private lateinit var hudController: FloatingHudController
  private lateinit var foregroundDetector: ForegroundPackageDetector

  private var activeTab = Island2Tab.PERFORMANCE
  @Volatile private var explicitStopRequested = false
  @Volatile private var hostAppForeground = false
  @Volatile private var suppressAutoPauseUntilElapsedMs = 0L
  @Volatile private var currentPrefs = DrxUserPrefs()
  @Volatile private var cachedShortcuts: List<FloatingAppShortcut> = emptyList()
  @Volatile private var cachedGames: List<GameEntity> = emptyList()
  @Volatile private var isManualAlwaysOnMode: Boolean = false

  private var timerRunning = false
  private var elapsedSeconds = 0L
  private var timerRunStartElapsedMs = 0L
  private var timerAccumulatedMs = 0L
  private var activeVoicePreset = VoicePreset.NORMAL
  private var isVoicePreviewRunning = false
  private var preMuteMediaVolumePercent = 60
  private var pollCycleCount = 0
  private var lastNotifRenderedText: String? = null
  private var lastNotifRenderedTitle: String? = null
  private var restoreHandleRunnable: Runnable? = null
  private var screenshotRestoreJob: Job? = null
  private var foregroundPollInFlight: Job? = null

  private val handler = Handler(Looper.getMainLooper())
  private val autoHideRunnable =
    Runnable {
      if (!hudController.isExpanded &&
        hudController.overlayState == OverlayLifecycleState.SHOWING &&
        currentPrefs.floatingAutoHide
      ) {
        val targetAlpha = (currentPrefs.floatingHandleAlpha * 0.42f).coerceIn(0.18f, 0.55f)
        hudController.handleView?.animate()?.alpha(targetAlpha)?.setDuration(260L)?.start()
      }
    }

  private val screenStateReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(context: Context?, intent: Intent?) {
        when (intent?.action) {
          Intent.ACTION_SCREEN_OFF -> {
            handler.removeCallbacks(autoHideRunnable)
            StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = false)
            StreakPetLifecycleCoordinator.onScreenStateChanged(this@FloatingSidebarService, screenOn = false)
            val updated = SmartFloatingSessionManager.onScreenStateChanged(screenOn = false)
            if (updated.hasLiveSession) {
              hudController.hideOverlay("screen_off")
              miniWindowManager.setAllWindowsVisible(false)
              updateSessionNotification(updated)
            }
          }
          Intent.ACTION_SCREEN_ON,
          Intent.ACTION_USER_PRESENT -> {
            StreakPetPlaySessionTracker.onScreenStateChanged(screenOn = true)
            StreakPetLifecycleCoordinator.onScreenStateChanged(this@FloatingSidebarService, screenOn = true)
            SmartFloatingSessionManager.onScreenStateChanged(screenOn = true)
            triggerImmediateSessionReconcile("screen_${intent.action?.substringAfterLast('.')?.lowercase()}")
          }
        }
      }
    }

  private val ticker =
    object : Runnable {
      override fun run() {
        try {
          pollCycleCount++
          if (timerRunning && timerRunStartElapsedMs > 0L) {
            elapsedSeconds =
              ((timerAccumulatedMs + (SystemClock.elapsedRealtime() - timerRunStartElapsedMs)) / 1000L)
                .coerceAtLeast(0L)
          } else {
            elapsedSeconds = (timerAccumulatedMs / 1000L).coerceAtLeast(0L)
          }

          reconcileSessionCycle()

          val session = SmartFloatingSessionManager.current()
          if (isRunning && session.shouldShowOverlay && !hudController.isExpanded && !hudController.suppressHandleForScreenshot) {
            if (!hudController.isHandleHealthy()) {
              if (Settings.canDrawOverlays(this@FloatingSidebarService)) {
                hudController.restoreOverlay(
                  reason = "handle_detached_during_game",
                  prefs = currentPrefs,
                  buildHandleView = { params -> buildEdgeHandleView(params) },
                )
              }
            }
          }

          val recState = ScreenRecorderStateHolder.state.value
          val monActive = currentPrefs.deviceMonitoringActive
          val hudVisibleNow = hudController.overlayState == OverlayLifecycleState.SHOWING
          val screenInteractiveNow = !session.isScreenOff && isScreenInteractive()
          val adaptive = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(this@FloatingSidebarService, currentPrefs.adaptiveDeviceMode)
          val needsFastRefresh =
            (hudVisibleNow && hudController.isExpanded) ||
              (hudVisibleNow && miniWindowManager.isLiveHudShowing && monActive) ||
              recState.isRecording ||
              recState.countdownRemainingSec > 0 ||
              timerRunning
          val shouldRefreshMetrics =
            screenInteractiveNow &&
              (needsFastRefresh || (hudVisibleNow && monActive && !adaptive.isLowEndOptimized && pollCycleCount % 2 == 0))
          if (shouldRefreshMetrics) {
            updateLiveMetrics()
            miniWindowManager.updateLiveMetrics()
          }
        } catch (_: Throwable) {
        }
        if (isRunning && !explicitStopRequested) {
          val adaptive = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(this@FloatingSidebarService, currentPrefs.adaptiveDeviceMode)
          val baseProfileMs = currentPrefs.quickOverlayProfile.pollingIntervalMs.coerceIn(750L, 1500L)
          val profileMs =
            if (adaptive.isLowEndOptimized) maxOf(baseProfileMs, adaptive.telemetryIntervalMs)
            else baseProfileMs
          val session = SmartFloatingSessionManager.current()
          val hudVisibleNow = hudController.overlayState == OverlayLifecycleState.SHOWING
          val delayMs =
            when {
              !hudVisibleNow && !session.hasLiveSession -> maxOf(profileMs, 2500L)
              session.state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND -> 1000L
              ScreenRecorderStateHolder.state.value.isRecording || timerRunning -> minOf(1000L, profileMs)
              else -> profileMs
            }
          handler.postDelayed(this, delayMs)
        }
      }
    }

  override fun onCreate() {
    super.onCreate()
    windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
    telemetryMonitor = TelemetryMonitor(this)
    tweaksManager = SystemTweaksManager(this)
    prefs = DrxPreferences(this)
    repository = DrxRepository(DrxDatabase.getInstance(this))
    voiceEngine = VoiceStudioEngine()
    hudController = FloatingHudController(this, windowManager)
    foregroundDetector = ForegroundPackageDetector(this, tweaksManager)

    registerScreenReceiver()
    FloatingOverlayStatusTracker.refreshPermissionsSnapshot(this)
    FloatingOverlayStatusTracker.updateStatus(
      status = FloatingOverlayStatus.INITIALIZING,
      message = "Smart Floating Session service initialized",
      category = FloatingDiagnosticCategory.SERVICE,
    )

    miniWindowManager =
      FloatingMiniWindowManager(
        context = this,
        windowManager = windowManager,
        telemetryMonitor = telemetryMonitor,
        scope = serviceScope,
        onSaveBounds = { x, y, w, h, alpha ->
          serviceScope.launch { prefs.setMiniWindowBounds(x, y, w, h, alpha) }
        },
        onSaveHudConfig = { mode, alpha, x, y, enabled ->
          currentPrefs =
            currentPrefs.copy(
              hudOverlayEnabled = enabled ?: currentPrefs.hudOverlayEnabled,
              hudMode = mode ?: currentPrefs.hudMode,
              hudOpacity = alpha ?: currentPrefs.hudOpacity,
              hudPosX = x ?: currentPrefs.hudPosX,
              hudPosY = y ?: currentPrefs.hudPosY,
            )
          serviceScope.launch {
            prefs.setHudOverlayConfig(enabled = enabled, mode = mode, opacity = alpha, posX = x, posY = y)
          }
        },
        onToggleTimer = {
          toggleSessionTimer()
          updateLiveMetrics()
        },
        onResetTimer = {
          resetSessionTimer()
          updateLiveMetrics()
        },
        timerStateProvider = {
          val secs =
            if (timerRunning && timerRunStartElapsedMs > 0L) {
              ((timerAccumulatedMs + (SystemClock.elapsedRealtime() - timerRunStartElapsedMs)) / 1000L)
                .coerceAtLeast(0L)
            } else {
              (timerAccumulatedMs / 1000L).coerceAtLeast(0L)
            }
          timerRunning to secs
        },
      )

    try {
      createNotificationChannel()
      startForegroundWithNotification(SmartFloatingSessionManager.current())
    } catch (t: Throwable) {
      FloatingOverlayStatusTracker.updateStatus(
        status = FloatingOverlayStatus.UNSUPPORTED,
        message = "Foreground service start blocked: ${t.message}",
        category = FloatingDiagnosticCategory.SERVICE,
      )
      stopSelf()
    }
  }

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    when (intent?.action) {
      ACTION_END_SESSION, ACTION_STOP -> {
        endSessionAndShutdown("Ended by user", saveSessionRecord = true)
        return START_NOT_STICKY
      }
      ACTION_NOTIFICATION_SHOW_HUD -> {
        handleNotificationShowHud()
        return if (SmartFloatingSessionManager.current().hasLiveSession) START_STICKY else START_NOT_STICKY
      }
      ACTION_REFRESH_STYLE -> {
        serviceScope.launch {
          applyStoredPreferences()
          reconcileOverlayWithSessionState()
        }
        return START_STICKY
      }
      ACTION_SHOW_HUD -> {
        hostAppForeground = false
        explicitStopRequested = false
        val session = SmartFloatingSessionManager.current()
        if (Settings.canDrawOverlays(this) && (session.shouldShowOverlay || isManualAlwaysOnMode)) {
          hudController.showOverlay("explicit_show", currentPrefs, ::buildEdgeHandleView)
          miniWindowManager.setAllWindowsVisible(true)
          scheduleAutoHide()
        }
        return START_STICKY
      }
      ACTION_HIDE_HUD -> {
        hostAppForeground = true
        val session = SmartFloatingSessionManager.current()
        if (session.hasLiveSession && currentPrefs.floatingAutoGameControlEnabled) {
          SmartFloatingSessionManager.onForegroundObserved(
            foregroundPackage = packageName,
            category = ForegroundCategory.OWN_APP,
            screenOn = isScreenInteractive(),
          )
        }
        if (currentPrefs.floatingAutoGameControlEnabled || session.hasLiveSession) {
          hudController.hideOverlay("drx_app_foreground")
          miniWindowManager.setAllWindowsVisible(false)
        }
        updateSessionNotification(SmartFloatingSessionManager.current())
        return START_STICKY
      }
      ACTION_HOST_BACKGROUND -> {
        hostAppForeground = false
        if (isRunning && !explicitStopRequested) {
          triggerImmediateSessionReconcile("host_background")
        }
        return START_STICKY
      }
      ACTION_GAME_FOREGROUND -> {
        hostAppForeground = false
        explicitStopRequested = false
        isManualAlwaysOnMode = false
        val fgGame = intent.getStringExtra(EXTRA_LAUNCHED_GAME_PKG)?.takeIf { it.isNotBlank() }
        val explicitName = intent.getStringExtra(EXTRA_LAUNCHED_GAME_NAME)?.takeIf { it.isNotBlank() }
        if (fgGame != null) {
          val gameTitle = explicitName ?: resolveGameDisplayName(fgGame)
          val updated = SmartFloatingSessionManager.startSession(fgGame, gameTitle)
          startSessionExecution(updated)
        }
        return START_STICKY
      }
    }

    if (!Settings.canDrawOverlays(this)) {
      handleOverlayPermissionRevoked("Overlay permission missing at start")
      return START_NOT_STICKY
    }

    // If OS restarted a null-intent sticky service when no active game session exists, stop immediately!
    if (intent == null && !SmartFloatingSessionManager.current().hasLiveSession && !currentPrefs.floatingSidebarEnabled) {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.SERVICE,
        summary = "Sticky null-intent restart skipped (no active session)",
      )
      endSessionAndShutdown("No active session on sticky restart", saveSessionRecord = false)
      return START_NOT_STICKY
    }

    explicitStopRequested = false
    FloatingOverlayStatusTracker.refreshPermissionsSnapshot(this)

    val extraGame = intent?.getStringExtra(EXTRA_LAUNCHED_GAME_PKG)?.takeIf { it.isNotBlank() }
    val extraName = intent?.getStringExtra(EXTRA_LAUNCHED_GAME_NAME)?.takeIf { it.isNotBlank() }

    if (extraGame != null) {
      isManualAlwaysOnMode = false
      val resolvedName = extraName ?: resolveGameDisplayName(extraGame)
      val snap = SmartFloatingSessionManager.startSession(extraGame, resolvedName)
      startSessionExecution(snap)
      return START_STICKY
    }

    // Started without an explicit game package (e.g. user toggled Floating HUD ON in DRX settings)
    isRunning = true
    telemetryMonitor.startFpsMonitoring()
    serviceScope.launch {
      applyStoredPreferences()
      val cached = cachedGames.map { it.packageName }.toSet()
      val fgReading =
        withContext(Dispatchers.IO) {
          foregroundDetector.detectForeground(cached, SmartFloatingSessionManager.current().gamePackage)
        }
      if (fgReading.category == ForegroundCategory.GAME && !fgReading.packageName.isNullOrBlank()) {
        val gamePkg = fgReading.packageName
        isManualAlwaysOnMode = false
        val snap = SmartFloatingSessionManager.startSession(gamePkg, resolveGameDisplayName(gamePkg))
        startSessionExecution(snap)
      } else if (!currentPrefs.floatingAutoGameControlEnabled) {
        // Manual Always-On mode explicitly selected by user in settings
        isManualAlwaysOnMode = true
        hudController.showOverlay("manual_always_on_mode", currentPrefs, ::buildEdgeHandleView)
        miniWindowManager.setAllWindowsVisible(true)
        scheduleAutoHide()
        updateSessionNotification(SmartFloatingSessionManager.current())
      } else {
        // Auto Game Control ON, no game open yet -> keep HUD cleanly hidden until game enters foreground
        isManualAlwaysOnMode = false
        FloatingOverlayStatusTracker.updateStatus(
          status = FloatingOverlayStatus.RUNNING,
          message = "Smart Auto-Game standby (hidden until a game opens)",
          category = FloatingDiagnosticCategory.SESSION,
        )
        hudController.hideOverlay("standby_no_game_foreground")
        miniWindowManager.setAllWindowsVisible(false)
        updateSessionNotification(SmartFloatingSessionManager.current())
      }
      handler.removeCallbacks(ticker)
      handler.post(ticker)
    }
    return START_STICKY
  }

  private fun startSessionExecution(session: SmartFloatingSessionSnapshot) {
    isRunning = true
    telemetryMonitor.startFpsMonitoring()
    serviceScope.launch {
      applyStoredPreferences()
      syncAutoFpsBoosterForSession(session, isForegroundInGame = true)
      hudController.showOverlay("session_active:${session.gamePackage}", currentPrefs, ::buildEdgeHandleView)
      miniWindowManager.setAllWindowsVisible(true)
      scheduleAutoHide()
      updateSessionNotification(session)
      if (hudController.isExpanded) refreshGamesTabList()
    }
    handler.removeCallbacks(ticker)
    handler.post(ticker)
  }

  private fun handleNotificationShowHud() {
    if (!Settings.canDrawOverlays(this)) {
      handleOverlayPermissionRevoked("Permission missing when tapping Show HUD")
      return
    }
    val session = SmartFloatingSessionManager.current()
    val isIndo = currentPrefs.language.code == "id"
    if (session.state == SmartFloatingSessionState.GAME_ACTIVE && !session.isScreenOff) {
      hudController.showOverlay("notification_show_hud", currentPrefs, ::buildEdgeHandleView)
      miniWindowManager.setAllWindowsVisible(true)
      if (!hudController.isExpanded) {
        expandControlCenter()
      }
      return
    }
    if (!session.hasLiveSession && isManualAlwaysOnMode) {
      hudController.showOverlay("notification_manual_show_hud", currentPrefs, ::buildEdgeHandleView)
      if (!hudController.isExpanded) expandControlCenter()
      return
    }

    // Re-check actual foreground on IO: if game actually came back to foreground, restore immediately;
    // otherwise do NOT plaster HUD over WhatsApp/Home Screen!
    serviceScope.launch {
      val reading =
        withContext(Dispatchers.IO) {
          foregroundDetector.detectForeground(
            knownGamePackages = cachedGames.map { it.packageName }.toSet(),
            activeGamePackage = session.gamePackage,
          )
        }
      if (reading.category == ForegroundCategory.GAME ||
        (session.gamePackage != null && reading.packageName == session.gamePackage)
      ) {
        val updated =
          SmartFloatingSessionManager.onForegroundObserved(
            foregroundPackage = reading.packageName,
            category = ForegroundCategory.GAME,
            screenOn = isScreenInteractive(),
          )
        hudController.showOverlay("notification_restored_in_game", currentPrefs, ::buildEdgeHandleView)
        miniWindowManager.setAllWindowsVisible(true)
        expandControlCenter()
        updateSessionNotification(updated)
      } else {
        FloatingOverlayStatusTracker.logDiagnostic(
          category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
          summary = "Show HUD ignored — user is not currently inside game",
          detail = "fg=${reading.packageName ?: "unknown"} state=${session.state.name}",
          gamePackage = session.gamePackage,
          sessionState = session.state.name,
        )
        Toast.makeText(
          this@FloatingSidebarService,
          if (isIndo) "Kembali ke game untuk menampilkan Floating HUD"
          else "Return to your game to show Floating HUD",
          Toast.LENGTH_SHORT,
        ).show()
      }
    }
  }

  private fun reconcileSessionCycle() {
    if (explicitStopRequested || !isRunning) return

    if (!Settings.canDrawOverlays(this)) {
      handleOverlayPermissionRevoked("SYSTEM_ALERT_WINDOW revoked mid-session")
      return
    }

    if (foregroundPollInFlight?.isActive == true) return
    foregroundPollInFlight =
      serviceScope.launch {
        val sessionBefore = SmartFloatingSessionManager.current()
        if (!sessionBefore.hasLiveSession && isManualAlwaysOnMode) {
          // Manual mode stays active unless user stops or permission drops
          return@launch
        }

        val knownPkgs =
          buildSet {
            cachedGames.forEach { add(it.packageName) }
            sessionBefore.gamePackage?.let { add(it) }
          }

        val nowElapsed = SystemClock.elapsedRealtime()
        val screenOn = isScreenInteractive()

        // If no active game session yet and Auto Game Control is enabled, only watch for game entering foreground
        val reading =
          withContext(Dispatchers.IO) {
            foregroundDetector.detectForeground(
              knownGamePackages = knownPkgs,
              activeGamePackage = sessionBefore.gamePackage,
            )
          }

        val effectivePkg =
          if (hostAppForeground && (reading.packageName == null || reading.packageName == packageName)) {
            packageName
          } else {
            reading.packageName
          }
        val effectiveCategory =
          if (effectivePkg == packageName) {
            ForegroundCategory.OWN_APP
          } else if (effectivePkg != null && effectivePkg != packageName) {
            hostAppForeground = false
            foregroundDetector.classifyPackage(effectivePkg, knownPkgs, sessionBefore.gamePackage)
          } else {
            reading.category
          }

        if (!sessionBefore.hasLiveSession) {
          if (effectiveCategory == ForegroundCategory.GAME && !effectivePkg.isNullOrBlank() && screenOn) {
            val resolvedName = resolveGameDisplayName(effectivePkg)
            val started = SmartFloatingSessionManager.startSession(effectivePkg, resolvedName, nowElapsed)
            syncAutoFpsBoosterForSession(started, isForegroundInGame = true)
            GameLaunchAutomationReceiver.dispatchGameLaunchedBroadcast(
              this@FloatingSidebarService,
              effectivePkg,
              resolvedName,
            )
            hudController.showOverlay("auto_detected_game:$effectivePkg", currentPrefs, ::buildEdgeHandleView)
            miniWindowManager.setAllWindowsVisible(true)
            updateSessionNotification(started)
          } else {
            hudController.hideOverlay("standby_not_in_game")
            miniWindowManager.setAllWindowsVisible(false)
          }
          return@launch
        }

        // Active capture / consent dialog grace window
        val inCaptureSuppress = nowElapsed < suppressAutoPauseUntilElapsedMs &&
          effectiveCategory == ForegroundCategory.OWN_APP

        val updated =
          if (inCaptureSuppress) {
            SmartFloatingSessionManager.tick(nowElapsed)
          } else {
            SmartFloatingSessionManager.onForegroundObserved(
              foregroundPackage = effectivePkg,
              category = effectiveCategory,
              screenOn = screenOn,
              elapsedMs = nowElapsed,
              isTargetGamePackage = { pkg -> pkg == sessionBefore.gamePackage || pkg in knownPkgs },
            )
          }

        if (updated.state == SmartFloatingSessionState.SESSION_ENDED) {
          FloatingOverlayStatusTracker.logDiagnostic(
            category = FloatingDiagnosticCategory.SESSION,
            summary = "Smart Floating Session auto-ended",
            detail = updated.endReason,
            gamePackage = updated.gamePackage,
            sessionState = updated.state.name,
          )
          endSessionAndShutdown(updated.endReason.ifBlank { "90s grace timeout" }, saveSessionRecord = true)
          return@launch
        }

        if (updated.state == SmartFloatingSessionState.GAME_ACTIVE && screenOn) {
          syncAutoFpsBoosterForSession(updated, isForegroundInGame = true)
        } else if (updated.state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND || !screenOn) {
          if (AutoFpsBoosterCoordinator.state.value.isActive) {
            AutoFpsBoosterCoordinator.deactivateAndRestore(
              context = this@FloatingSidebarService,
              systemTweaks = tweaksManager,
              activity = null,
              globalEnabled = currentPrefs.autoFpsBoosterEnabled,
            )
          }
        }

        reconcileOverlayWithSessionState(updated)
        updateSessionNotification(updated)
      }
  }

  private fun syncAutoFpsBoosterForSession(
    session: SmartFloatingSessionSnapshot,
    isForegroundInGame: Boolean,
  ) {
    val pkg = session.gamePackage ?: return
    if (!isForegroundInGame || !currentPrefs.autoFpsBoosterEnabled) return
    val matchedGame = cachedGames.firstOrNull { it.packageName == pkg }
    val snap = telemetryMonitor.readSnapshot()
    AutoFpsBoosterCoordinator.activateForGame(
      context = this,
      game = matchedGame,
      fallbackPackage = pkg,
      fallbackName = session.gameName ?: resolveGameDisplayName(pkg),
      activationSource = "FLOATING_SESSION",
      systemTweaks = tweaksManager,
      activity = null,
      displayHz = snap.displayInfo.refreshRateHz,
      uiFps = snap.uiFps,
      thermalStatusCode = snap.thermalStatusCode,
      batteryTempC = snap.batteryInfo.temperatureC.sanitizeFinite(30f),
      globalEnabled = currentPrefs.autoFpsBoosterEnabled,
      isIndonesian = currentPrefs.language.code == "id",
    )
  }

  private fun triggerImmediateSessionReconcile(reason: String) {
    FloatingOverlayStatusTracker.logDiagnostic(
      category = FloatingDiagnosticCategory.SCREEN_LIFECYCLE,
      summary = "Triggering immediate session reconcile ($reason)",
    )
    reconcileSessionCycle()
  }

  private fun reconcileOverlayWithSessionState(
    session: SmartFloatingSessionSnapshot = SmartFloatingSessionManager.current(),
  ) {
    if (explicitStopRequested) return
    val shouldShow =
      when {
        !Settings.canDrawOverlays(this) -> false
        session.hasLiveSession -> session.shouldShowOverlay
        isManualAlwaysOnMode && !currentPrefs.floatingAutoGameControlEnabled -> true
        else -> false
      }

    if (shouldShow) {
      val reason = session.gamePackage ?: "active_session"
      val shown = hudController.showOverlay(reason, currentPrefs, ::buildEdgeHandleView)
      if (shown && !hudController.isExpanded && !hudController.suppressHandleForScreenshot) {
        scheduleAutoHide()
      }
      miniWindowManager.setAllWindowsVisible(true)
    } else {
      val reason =
        when {
          session.isScreenOff -> "screen_off"
          session.isTransientSystemUi -> "transient_system_ui"
          session.state == SmartFloatingSessionState.TEMPORARILY_BACKGROUND ->
            "paused_${session.pauseReason.ifBlank { "background" }}"
          else -> session.lastForegroundPackage ?: "non_game"
        }
      handler.removeCallbacks(autoHideRunnable)
      hudController.hideOverlay(reason)
      miniWindowManager.setAllWindowsVisible(false)
    }
  }

  private fun endSessionAndShutdown(
    reason: String,
    saveSessionRecord: Boolean,
  ) {
    if (explicitStopRequested) return
    explicitStopRequested = true
    isRunning = false
    isManualAlwaysOnMode = false
    hostAppForeground = false

    val endingSnap = SmartFloatingSessionManager.endSession(reason)
    handler.removeCallbacks(ticker)
    handler.removeCallbacks(autoHideRunnable)
    restoreHandleRunnable?.let { handler.removeCallbacks(it) }
    screenshotRestoreJob?.cancel()
    foregroundPollInFlight?.cancel()

    hudController.destroyOverlay(reason)
    miniWindowManager.dismissAll()
    AutoFpsBoosterCoordinator.deactivateAndRestore(
      context = this,
      systemTweaks = tweaksManager,
      activity = null,
      globalEnabled = currentPrefs.autoFpsBoosterEnabled,
    )
    endingSnap.gamePackage?.takeIf { it.isNotBlank() }?.let { pkg ->
      GameLaunchAutomationReceiver.dispatchGameExitedBroadcast(this, pkg)
    }

    val nm = getSystemService(NotificationManager::class.java)
    runCatching { nm?.cancel(NOTIF_ID) }

    FloatingOverlayStatusTracker.updateStatus(
      status = FloatingOverlayStatus.STOPPED,
      message = "Session ended ($reason)",
      category = FloatingDiagnosticCategory.SESSION,
      gamePackage = endingSnap.gamePackage,
      sessionState = SmartFloatingSessionState.INACTIVE.name,
      overlayState = hudController.overlayState.name,
    )

    SmartFloatingSessionManager.resetToInactive()
    ServiceCompat.stopForeground(this@FloatingSidebarService, ServiceCompat.STOP_FOREGROUND_REMOVE)

    if (saveSessionRecord && !endingSnap.gamePackage.isNullOrBlank() && endingSnap.sessionStartWallMs > 0L) {
      serviceScope.launch {
        withContext(NonCancellable + Dispatchers.IO) {
          persistEndedSessionRecord(endingSnap)
        }
        stopSelf()
      }
    } else {
      stopSelf()
    }
  }

  private suspend fun persistEndedSessionRecord(snap: SmartFloatingSessionSnapshot) {
    val pkg = snap.gamePackage ?: return
    val name = snap.gameName ?: resolveGameDisplayName(pkg)
    val endedAt = System.currentTimeMillis()
    val activeMs =
      (snap.computeActiveElapsedSeconds() * 1000L)
        .coerceAtLeast((endedAt - snap.sessionStartWallMs).coerceAtLeast(1_000L))
    val tel = telemetryMonitor.readSnapshot()
    val isIndo = currentPrefs.language.code == "id"
    val tempC = tel.batteryInfo.temperatureC.sanitizeFinite(30f)
    val ramFreeMb = (tel.memoryInfo.availBytes / (1024L * 1024L)).coerceAtLeast(0L)
    runCatching {
      repository.recordSession(
        GameSessionEntity(
          gamePackageName = pkg,
          gameName = name,
          startedAt = snap.sessionStartWallMs,
          endedAt = endedAt,
          durationMs = activeMs,
          profileUsed = currentPrefs.activeProfile.id,
          batteryStartPercent = tel.batteryInfo.levelPercent,
          batteryEndPercent = tel.batteryInfo.levelPercent,
          peakTempC = tempC,
        )
      )
      repository.insertSessionTimelineEvent(
        SessionTimelineEventEntity(
          sessionId = snap.sessionId ?: "${pkg}_${snap.sessionStartWallMs}",
          gamePackageName = pkg,
          gameName = name,
          eventType = SessionTimelineEventType.SESSION_ENDED.code,
          title = if (isIndo) "Sesi Floating HUD Selesai" else "Floating HUD Session Ended",
          detail = "${TimeAndSizeFormatters.formatDurationCompact(activeMs, isIndo)} • ${snap.endReason}",
          timestampMs = endedAt,
          batteryPercent = tel.batteryInfo.levelPercent,
          batteryTempC = tempC,
          ramFreeMb = ramFreeMb,
          ramUsedPercent = tel.memoryInfo.usedPercent.sanitizeFinite(0f),
          networkStatus = if (tel.networkSnapshot.isConnected) tel.networkSnapshot.transportType else "Offline",
          thermalStatusCode = tel.thermalStatusCode,
        )
      )
      val trackedPet =
        StreakPetPlaySessionTracker.currentSession()?.takeIf {
          it.launchedViaDrx && it.gamePackageName == pkg
        }
      if (trackedPet != null) {
        val (_, trackedPetActiveMs) = StreakPetPlaySessionTracker.stopAndSnapshot(trackedPet.sessionId)
        val petReward =
          StreakPetEngine.processLauncherSessionResult(
            context = applicationContext,
            repository = repository,
            prefs = prefs,
            sessionId = trackedPet.sessionId,
            gamePackageName = pkg,
            gameName = name,
            launchedViaDrx = true,
            startedAtMs = trackedPet.startedAtWallMs,
            endedAtMs = endedAt,
            activePlayMs = trackedPetActiveMs.coerceAtLeast(1_000L),
            nowMs = endedAt,
          )
        if (petReward.applied) {
          StreakPetPlaySessionTracker.publishRewardEvent(petReward)
        }
      }
    }
  }

  private fun handleOverlayPermissionRevoked(reason: String) {
    val endingSnap = SmartFloatingSessionManager.endSession(reason)
    explicitStopRequested = true
    isRunning = false
    handler.removeCallbacks(ticker)
    handler.removeCallbacks(autoHideRunnable)
    hudController.destroyOverlay(reason)
    miniWindowManager.dismissAll()

    FloatingOverlayStatusTracker.refreshPermissionsSnapshot(this)
    FloatingOverlayStatusTracker.updateStatus(
      status = FloatingOverlayStatus.PERMISSION_REQUIRED,
      message = reason,
      category = FloatingDiagnosticCategory.PERMISSION,
      gamePackage = endingSnap.gamePackage,
      sessionState = SmartFloatingSessionState.SESSION_ENDED.name,
      overlayState = hudController.overlayState.name,
    )

    postOverlayPermissionAlertNotification()
    SmartFloatingSessionManager.resetToInactive()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  private fun postOverlayPermissionAlertNotification() {
    val nm = getSystemService(NotificationManager::class.java) ?: return
    val isIndo = currentPrefs.language.code == "id"
    val settingsIntent =
      PendingIntent.getActivity(
        this,
        70,
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri())
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val notif =
      NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(
          if (isIndo) "Izin Overlay DRX Dicabut" else "DRX Overlay Permission Revoked",
        )
        .setContentText(
          if (isIndo) "Ketuk untuk mengaktifkan lagi izin Tampil di Atas Aplikasi Lain."
          else "Tap to re-enable Display over other apps so Floating HUD can run.",
        )
        .setAutoCancel(true)
        .setContentIntent(settingsIntent)
        .build()
    runCatching { nm.notify(PERM_ALERT_NOTIF_ID, notif) }
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    FloatingOverlayStatusTracker.logDiagnostic(
      category = FloatingDiagnosticCategory.OVERLAY_VISIBILITY,
      summary = "Configuration / rotation changed (orientation=${newConfig.orientation})",
      overlayState = hudController.overlayState.name,
    )
    hudController.updateOverlay(
      prefs = currentPrefs,
      clampPosition = true,
    ) { view, lp ->
      view.minimumWidth = dp(currentPrefs.floatingHandleThicknessDp.coerceIn(10, 26))
      lp.y = hudController.clampY(lp.y)
    }
    miniWindowManager.reclampBoundsOnOrientationChange()
    if (hudController.isExpanded && hudController.overlayState == OverlayLifecycleState.SHOWING) {
      val preservedTab = activeTab
      hudController.collapsePanel(immediate = true, keepHandleHidden = true, prefs = currentPrefs)
      handler.postDelayed(
        {
          if (isRunning && hudController.overlayState == OverlayLifecycleState.SHOWING) {
            activeTab = preservedTab
            expandControlCenter()
          }
        },
        60L,
      )
    }
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    super.onTaskRemoved(rootIntent)
    val session = SmartFloatingSessionManager.current()
    FloatingOverlayStatusTracker.logDiagnostic(
      category = FloatingDiagnosticCategory.SERVICE,
      summary = "DRX app task removed from Recents",
      detail = "hasLiveSession=${session.hasLiveSession} game=${session.gamePackage ?: "-"}",
      gamePackage = session.gamePackage,
      sessionState = session.state.name,
    )
    // If an active game session is in flight, keep session guarded (never crash or orphan HUD).
    if (session.hasLiveSession) {
      triggerImmediateSessionReconcile("on_task_removed")
    } else if (!isManualAlwaysOnMode) {
      endSessionAndShutdown("Task removed while inactive", saveSessionRecord = false)
    }
  }

  private suspend fun applyStoredPreferences() {
    val p = runCatching { prefs.prefsFlow.first() }.getOrDefault(currentPrefs)
    val sideChanged = currentPrefs.floatingEdgeSide != p.floatingEdgeSide
    val triggerStyleChanged = currentPrefs.floatingTriggerStyle != p.floatingTriggerStyle
    currentPrefs = p
    activeTab =
      Island2Tab.entries.find { it.name == p.floatingLastTab } ?: activeTab
    val adaptive = DrxPerformanceEngine.resolveAdaptiveRuntimeConfig(this, p.adaptiveDeviceMode)
    DrxImageUtils.configureMemoryBudget(adaptive.isLowEndOptimized)
    miniWindowManager.animationsEnabled =
      p.animationsEnabled && p.animationIntensity != AnimationIntensity.OFF && !adaptive.reduceMotion
    if (p.deviceMonitoringActive) telemetryMonitor.startFpsMonitoring() else telemetryMonitor.stopFpsMonitoring()

    serviceScope.launch(Dispatchers.IO) {
      runCatching {
        cachedShortcuts = tweaksManager.resolveFloatingAppShortcuts(p.floatingPinnedApps)
        cachedGames = repository.allGames.first()
      }
    }

    if ((sideChanged || triggerStyleChanged) &&
      hudController.handleView != null &&
      hudController.overlayState != OverlayLifecycleState.DESTROYED
    ) {
      hudController.destroyOverlay("trigger_style_or_side_changed")
      if (SmartFloatingSessionManager.current().shouldShowOverlay || isManualAlwaysOnMode) {
        hudController.showOverlay("trigger_style_or_side_restored", currentPrefs, ::buildEdgeHandleView)
      }
    } else {
      hudController.updateOverlay(currentPrefs, clampPosition = false) { view, _ ->
        if (p.floatingTriggerStyle == FloatingTriggerStyle.EDGE_BAR) {
          view.minimumWidth = dp(p.floatingHandleThicknessDp.coerceIn(10, 26))
        }
        view.alpha = p.floatingHandleAlpha.sanitizeFinite(0.85f).coerceIn(0.20f, 1f)
      }
    }

    if (hudController.isExpanded) {
      hudController.panelBindings?.mainCard?.alpha = p.floatingAlpha
      hudController.panelBindings?.dockContainer?.alpha = p.floatingAlpha
      updateLiveMetrics()
    }

    val isIndo = p.language.code == "id"
    val hudAllowedNow =
      p.hudOverlayEnabled &&
        Settings.canDrawOverlays(this) &&
        (SmartFloatingSessionManager.current().shouldShowOverlay || isManualAlwaysOnMode)

    if (p.hudOverlayEnabled && Settings.canDrawOverlays(this)) {
      if (!miniWindowManager.isLiveHudShowing) {
        miniWindowManager.showLiveHud(
          mode = p.hudMode,
          isIndo = isIndo,
          x = hudController.clampPanelPositionX(p.hudPosX),
          y = hudController.clampY(p.hudPosY),
          alpha = p.hudOpacity,
          autoHide = p.hudAutoHide,
          monitoringActive = p.deviceMonitoringActive,
        )
      } else {
        miniWindowManager.updateHudStyle(
          mode = p.hudMode,
          alpha = p.hudOpacity,
          autoHide = p.hudAutoHide,
          isIndo = isIndo,
          monitoringActive = p.deviceMonitoringActive,
        )
      }
      miniWindowManager.setHudOverlayVisible(hudAllowedNow)
    } else if (!p.hudOverlayEnabled && miniWindowManager.isLiveHudShowing) {
      miniWindowManager.dismissLiveHud(notifyCallback = false)
    }
  }

  // DRX Gaming Orb (modern draggable sphere with edge snap) or classic slim Edge Handle
  private fun buildEdgeHandleView(params: WindowManager.LayoutParams): View {
    return if (currentPrefs.floatingTriggerStyle == FloatingTriggerStyle.GAMING_ORB) {
      buildGamingOrbView(params)
    } else {
      buildClassicEdgeBarView(params)
    }
  }

  private fun buildGamingOrbView(params: WindowManager.LayoutParams): View {
    val palette = DrxControlIsland2Builder.resolveHudPalette(currentPrefs)
    val scale = currentPrefs.floatingScale.sanitizeFinite(1f).coerceIn(0.82f, 1.25f)
    val orbSize = dp((48f * scale).safeRoundToInt(48).coerceIn(40, 62))
    val isRight = currentPrefs.floatingEdgeSide == 1

    val orbBg =
      GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        intArrayOf(palette.panelStartHex.toColorInt(), palette.secondaryBgHex.toColorInt()),
      ).apply {
        shape = GradientDrawable.OVAL
        setStroke(dp(2), palette.accentHex.toColorInt())
      }

    val logoView =
      ImageView(this).apply {
        setImageResource(R.drawable.drx_logo)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = "DRX Gaming Orb"
        val logoSz = (orbSize * 0.54f).safeRoundToInt(dp(26))
        layoutParams = FrameLayout.LayoutParams(logoSz, logoSz, Gravity.CENTER)
      }

    val statusDot =
      View(this).apply {
        background =
          GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor("#10B981".toColorInt())
            setStroke(dp(1), palette.panelStartHex.toColorInt())
          }
        layoutParams =
          FrameLayout.LayoutParams(dp(9), dp(9), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(4)
            marginEnd = dp(4)
          }
      }

    val orbContainer =
      FrameLayout(this).apply {
        background = orbBg
        alpha = currentPrefs.floatingHandleAlpha.sanitizeFinite(0.92f).coerceIn(0.30f, 1f)
        elevation = dp(6).toFloat()
        layoutParams = FrameLayout.LayoutParams(orbSize, orbSize)
        addView(logoView)
        addView(statusDot)
      }

    // Wrap inside fixed padding container so edge inset looks balanced
    val wrapper =
      FrameLayout(this).apply {
        setPadding(dp(4), dp(4), dp(4), dp(4))
        addView(orbContainer)
      }

    var downRawX = 0f
    var downRawY = 0f
    var startParamX = 0
    var startParamY = 0
    var moved = false

    @Suppress("ClickableViewAccessibility")
    wrapper.setOnTouchListener { _, ev ->
      when (ev.action) {
        MotionEvent.ACTION_DOWN -> {
          handler.removeCallbacks(autoHideRunnable)
          orbContainer.animate().alpha(1f).scaleX(1.06f).scaleY(1.06f).setDuration(90L).start()
          downRawX = ev.rawX
          downRawY = ev.rawY
          startParamX = params.x
          startParamY = params.y
          moved = false
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = ev.rawX - downRawX
          val dy = ev.rawY - downRawY
          if (!moved && (abs(dx) > dp(8) || abs(dy) > dp(8))) {
            moved = true
            if (currentPrefs.floatingGestureDragEnabled) {
              triggerHaptic(12L)
            }
          }
          if (moved && currentPrefs.floatingGestureDragEnabled) {
            val signedDx = if (isRight) -dx else dx
            val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(orbSize * 2)
            params.x = (startParamX + signedDx.safeRoundToInt()).coerceIn(0, (screenW - orbSize).coerceAtLeast(0))
            params.y = hudController.clampY(startParamY + dy.safeRoundToInt())
            hudController.updateViewLayoutSafely(wrapper, params, "drag_gaming_orb")
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          orbContainer.animate().scaleX(1f).scaleY(1f).setDuration(110L).start()
          if (moved && currentPrefs.floatingGestureDragEnabled) {
            val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(320)
            val snapRight = ev.rawX >= (screenW / 2f)
            val newEdgeSide = if (snapRight) 1 else 0
            params.x = 0
            params.gravity = Gravity.TOP or (if (snapRight) Gravity.END else Gravity.START)
            hudController.updateViewLayoutSafely(wrapper, params, "snap_gaming_orb")
            serviceScope.launch {
              prefs.setFloatingPosition(0, params.y)
              if (newEdgeSide != currentPrefs.floatingEdgeSide) {
                currentPrefs = currentPrefs.copy(floatingEdgeSide = newEdgeSide, floatingPosY = params.y)
                prefs.setFloatingEdgeConfig(
                  edgeSide = newEdgeSide,
                  handleThicknessDp = currentPrefs.floatingHandleThicknessDp,
                  handleAlpha = currentPrefs.floatingHandleAlpha,
                  autoHide = currentPrefs.floatingAutoHide,
                  haptics = currentPrefs.floatingHapticsEnabled,
                  swipeSensitivity = currentPrefs.floatingSwipeSensitivity,
                )
              } else {
                currentPrefs = currentPrefs.copy(floatingPosY = params.y)
              }
            }
            scheduleAutoHide()
          } else {
            triggerHaptic(18L)
            expandControlCenter()
          }
          true
        }
        else -> false
      }
    }

    return wrapper
  }

  private fun buildClassicEdgeBarView(params: WindowManager.LayoutParams): LinearLayout {
    val isRight = currentPrefs.floatingEdgeSide == 1
    val palette = DrxControlIsland2Builder.resolveHudPalette(currentPrefs)
    val handleBg =
      GradientDrawable(
        GradientDrawable.Orientation.TOP_BOTTOM,
        intArrayOf(palette.panelStartHex.toColorInt(), palette.panelEndHex.toColorInt()),
      ).apply {
        setStroke(palette.panelStrokeDp.coerceIn(1, 2), palette.borderHex.toColorInt())
        val r = dp(18).toFloat()
        cornerRadii =
          if (isRight) floatArrayOf(r, r, 0f, 0f, 0f, 0f, r, r)
          else floatArrayOf(0f, 0f, r, r, r, r, 0f, 0f)
      }

    val miniBadge =
      ImageView(this).apply {
        setImageResource(R.drawable.drx_logo)
        scaleType = ImageView.ScaleType.FIT_CENTER
        contentDescription = "DRX Floating HUD Handle"
        layoutParams =
          LinearLayout.LayoutParams(dp(12), dp(12)).apply {
            bottomMargin = dp(4)
          }
      }

    val glowStrip =
      View(this).apply {
        background =
          GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
              palette.textPrimaryHex.toColorInt(),
              palette.accentHex.toColorInt(),
              palette.primaryHex.toColorInt(),
            ),
          ).apply { cornerRadius = dp(4).toFloat() }
        layoutParams = LinearLayout.LayoutParams(dp(3), dp(34))
      }

    val edgeContainer =
      LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = handleBg
        alpha = currentPrefs.floatingHandleAlpha.sanitizeFinite(0.85f).coerceIn(0.20f, 1f)
        minimumWidth = dp(currentPrefs.floatingHandleThicknessDp.coerceIn(10, 26))
        setPadding(dp(4), dp(8), dp(4), dp(8))
        addView(miniBadge)
        addView(glowStrip)
      }

    var downX = 0f
    var downY = 0f
    var startParamY = 0
    var isVerticalDrag = false
    var longPressTriggered = false
    val longPressRunnable =
      Runnable {
        if (currentPrefs.floatingGestureDragEnabled) {
          longPressTriggered = true
          isVerticalDrag = true
          triggerHaptic(28L)
          edgeContainer.animate().scaleY(1.12f).alpha(1f).setDuration(110L).start()
        }
      }

    @Suppress("ClickableViewAccessibility")
    edgeContainer.setOnTouchListener { _, ev ->
      when (ev.action) {
        MotionEvent.ACTION_DOWN -> {
          handler.removeCallbacks(autoHideRunnable)
          edgeContainer.animate().alpha(1f).setDuration(90L).start()
          downX = ev.rawX
          downY = ev.rawY
          startParamY = params.y
          isVerticalDrag = false
          longPressTriggered = false
          if (currentPrefs.floatingGestureDragEnabled) {
            handler.postDelayed(longPressRunnable, 260L)
          }
          true
        }
        MotionEvent.ACTION_MOVE -> {
          val dx = ev.rawX - downX
          val dy = ev.rawY - downY
          if (!longPressTriggered && (abs(dx) > dp(10) || abs(dy) > dp(10))) {
            handler.removeCallbacks(longPressRunnable)
          }
          if (isVerticalDrag && currentPrefs.floatingGestureDragEnabled) {
            params.y = hudController.clampY(startParamY + dy.safeRoundToInt())
            hudController.updateViewLayoutSafely(edgeContainer, params, "drag_handle")
          }
          true
        }
        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
          handler.removeCallbacks(longPressRunnable)
          edgeContainer.animate().scaleY(1f).setDuration(110L).start()
          val dx = ev.rawX - downX
          val dy = ev.rawY - downY
          val sens = currentPrefs.floatingSwipeSensitivity.sanitizeFinite(1f).coerceIn(0.4f, 2.5f)
          val swipeThresh = dp((32f / sens).safeRoundToInt(32).coerceIn(18, 60))

          if (isVerticalDrag) {
            serviceScope.launch { prefs.setFloatingPosition(0, params.y) }
            scheduleAutoHide()
          } else {
            val inwardSwipe =
              currentPrefs.floatingGestureSwipeExpandEnabled &&
                (if (isRight) dx < -swipeThresh else dx > swipeThresh)
            val isTap = abs(dx) < dp(12) && abs(dy) < dp(12)
            if (inwardSwipe || isTap) {
              triggerHaptic(18L)
              expandControlCenter()
            } else {
              scheduleAutoHide()
            }
          }
          true
        }
        else -> false
      }
    }

    return edgeContainer
  }

  private fun scheduleAutoHide() {
    handler.removeCallbacks(autoHideRunnable)
    if (currentPrefs.floatingAutoHide &&
      hudController.overlayState == OverlayLifecycleState.SHOWING &&
      !hudController.isExpanded &&
      !hudController.suppressHandleForScreenshot
    ) {
      handler.postDelayed(autoHideRunnable, 3400L)
    }
  }

  private fun expandControlCenter() {
    if (hudController.isExpanded || hudController.overlayState != OverlayLifecycleState.SHOWING || !Settings.canDrawOverlays(this)) {
      return
    }
    handler.removeCallbacks(autoHideRunnable)

    val isRight = currentPrefs.floatingEdgeSide == 1
    val shortcuts =
      cachedShortcuts.ifEmpty { tweaksManager.resolveFloatingAppShortcuts(currentPrefs.floatingPinnedApps) }

    hudController.expandPanel(
      prefs = currentPrefs,
      createBackdropAndBindings = {
        val backdrop =
          FrameLayout(this).apply {
            setBackgroundColor("#7805060A".toColorInt())
            alpha = 0f
            setOnClickListener { collapseControlCenter() }
          }
        val bindings =
          DrxControlIsland2Builder.build(
            context = this,
            prefs = currentPrefs,
            activeTab = activeTab,
            shortcuts = shortcuts,
            tweaksManager = tweaksManager,
            voicePreset = activeVoicePreset,
            isVoicePreviewRunning = isVoicePreviewRunning,
            isRecording = ScreenRecorderStateHolder.state.value.isRecording,
            timerRunning = timerRunning,
            callbacks = buildControlIslandCallbacks(),
          )
        val lp =
          FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
          ).apply {
            gravity = Gravity.CENTER_VERTICAL or (if (isRight) Gravity.END else Gravity.START)
            marginStart = dp(8)
            marginEnd = dp(8)
          }
        backdrop.addView(bindings.rootAssembly, lp)
        backdrop to bindings
      },
      onAttachSuccess = { _ ->
        refreshGamesTabList()
        updateLiveMetrics()
      },
    )
  }

  private fun rebuildControlCenterInPlace() {
    if (!hudController.isExpanded || hudController.overlayState != OverlayLifecycleState.SHOWING) return
    val preservedTab = activeTab
    hudController.collapsePanel(immediate = true, keepHandleHidden = true, prefs = currentPrefs)
    activeTab = preservedTab
    expandControlCenter()
  }

  private fun buildControlIslandCallbacks(): ControlIsland2Callbacks {
    val isIndo = currentPrefs.language.code == "id"
    return ControlIsland2Callbacks(
      onCollapseOnly = { collapseControlCenter() },
      onOpenSettings = { openAppRoute(ToolRoutes.SIDEBAR) },
      onOpenRoute = { route -> openAppRoute(route) },
      onSelectTab = { tab ->
        triggerHaptic(10L)
        activeTab = tab
        serviceScope.launch { prefs.setFloatingLastTab(tab.name) }
        hudController.panelBindings?.let { b ->
          DrxControlIsland2Builder.applySelectedTab(
            context = this,
            bindings = b,
            activeTab = tab,
            animationsEnabled = currentPrefs.animationsEnabled && currentPrefs.animationIntensity != AnimationIntensity.OFF,
          )
          if (tab == Island2Tab.GAMES) refreshGamesTabList()
          if (tab == Island2Tab.PERFORMANCE || tab == Island2Tab.SYSTEM_MONITOR) updateLiveMetrics()
        }
      },
      onSelectProfile = { profile ->
        triggerHaptic(16L)
        serviceScope.launch {
          prefs.setActiveProfile(profile)
          currentPrefs = currentPrefs.copy(activeProfile = profile)
          styleProfileSelection(profile)
          val report =
            withContext(Dispatchers.IO) {
              tweaksManager.performSmartBoost(
                telemetryMonitor = telemetryMonitor,
                profileConfig = currentPrefs.resolveProfileConfig(profile),
                activity = null,
                isIndonesian = isIndo,
              )
            }
          hudController.panelBindings?.feedbackLine?.text =
            if (isIndo) "${profile.name} diterapkan (${report.actionsApplied.size} aksi)"
            else "${profile.name} active (${report.actionsApplied.size} tweaks)"
          updateLiveMetrics()
        }
      },
      onLaunchShortcut = { app ->
        launchFloatingShortcut(app)
      },
      onLaunchGame = { game ->
        triggerHaptic(18L)
        SmartFloatingSessionManager.startSession(game.packageName, game.appName)
        collapseControlCenter()
        tweaksManager.launchApp(game.packageName)
        updateSessionNotification(SmartFloatingSessionManager.current())
      },
      onScreenshot = {
        launchCaptureConsentFromOverlay(ScreenRecordConsentActivity.MODE_SCREENSHOT, countdownSec = 0)
      },
      onScreenRecorder = {
        if (ScreenRecorderStateHolder.state.value.isRecording || ScreenRecorderStateHolder.state.value.countdownRemainingSec > 0) {
          ScreenRecorderService.stopRecording(this)
          hudController.panelBindings?.recTileBtn?.text = "Screen Rec"
          hudController.panelBindings?.feedbackLine?.text =
            if (isIndo) "Rekaman disimpan ke Movies/DRXGameBooster" else "Recording saved"
        } else {
          collapseControlCenter()
          launchCaptureConsentFromOverlay(
            ScreenRecordConsentActivity.MODE_RECORD,
            countdownSec = currentPrefs.recorderCountdownSec,
          )
        }
      },
      onVoiceChanger = {
        val micGranted =
          ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!micGranted) {
          openAppRoute(ToolRoutes.VOICE)
        } else {
          val presets = VoicePreset.entries
          activeVoicePreset = presets[(presets.indexOf(activeVoicePreset) + 1) % presets.size]
          voiceEngine.params = VoiceEffectParams.forPreset(activeVoicePreset)
          if (!isVoicePreviewRunning) {
            isVoicePreviewRunning = true
            voiceEngine.startCapture(
              liveMonitor = true,
              onAmplitudeFrame = { _, _ -> },
              onError = { isVoicePreviewRunning = false },
              onClipReady = {},
            )
          }
          hudController.panelBindings?.voiceTileBtn?.text = "Voice: ${activeVoicePreset.name.take(5)}"
          hudController.panelBindings?.feedbackLine?.text = "Voice FX: ${activeVoicePreset.name}"
        }
      },
      onBoostMemory = {
        triggerHaptic(22L)
        hudController.panelBindings?.feedbackLine?.text = if (isIndo) "Mengoptimalkan DRX..." else "Optimizing DRX..."
        serviceScope.launch {
          val freedBytes = withContext(Dispatchers.IO) { SmartStorageInspectorEngine.clearDrxCache(this@FloatingSidebarService) }
          val report =
            withContext(Dispatchers.IO) {
              tweaksManager.performSmartBoost(
                telemetryMonitor = telemetryMonitor,
                profileConfig = currentPrefs.resolveProfileConfig(),
                activity = null,
                isIndonesian = isIndo,
              )
            }
          prefs.recordBoost(report.timestampMs)
          hudController.panelBindings?.feedbackLine?.text =
            if (isIndo) "Boost selesai | ${freedBytes / 1024L}KB | ${report.ramAfterAvailMb}MB Free"
            else "Boost done | ${freedBytes / 1024L}KB | ${report.ramAfterAvailMb}MB Free"
          updateLiveMetrics()
        }
      },
      onQuickNotes = {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.NOTES, isIndo)
      },
      onToggleLiveHud = {
        val next = !(miniWindowManager.isLiveHudShowing || currentPrefs.hudOverlayEnabled)
        serviceScope.launch {
          prefs.setHudOverlayConfig(enabled = next)
          currentPrefs = currentPrefs.copy(hudOverlayEnabled = next)
          if (next) {
            miniWindowManager.showLiveHud(
              mode = currentPrefs.hudMode,
              isIndo = isIndo,
              x = hudController.clampPanelPositionX(currentPrefs.hudPosX),
              y = hudController.clampY(currentPrefs.hudPosY),
              alpha = currentPrefs.hudOpacity,
              autoHide = currentPrefs.hudAutoHide,
              monitoringActive = currentPrefs.deviceMonitoringActive,
            )
            miniWindowManager.setHudOverlayVisible(hudController.overlayState == OverlayLifecycleState.SHOWING)
          } else {
            miniWindowManager.dismissLiveHud(notifyCallback = false)
          }
          hudController.panelBindings?.hudToggleBtn?.text = if (next) "HUD ON" else "HUD"
        }
      },
      onToggleTimer = {
        toggleSessionTimer()
        updateLiveMetrics()
      },
      onResetTimer = {
        resetSessionTimer()
        updateLiveMetrics()
      },
      onOpenTimerMiniWindow = {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.TIMER, isIndo)
      },
      onQuickPingProbe = {
        triggerHaptic(14L)
        hudController.panelBindings?.feedbackLine?.text =
          if (isIndo) "Mengukur ping TCP 1.1.1.1..." else "Probing TCP ping 1.1.1.1..."
        serviceScope.launch {
          val rttMs = NetworkDiagnosticsManager().measureSinglePing("1.1.1.1")
          withContext(Dispatchers.Main) {
            hudController.panelBindings?.feedbackLine?.text =
              if (rttMs != null) {
                "Ping 1.1.1.1: ${rttMs.toInt()} ms"
              } else {
                if (isIndo) "Ping 1.1.1.1: Offline / Tidak terjangkau" else "Ping 1.1.1.1: Offline / Unreachable"
              }
          }
        }
      },
      onOpenCalculatorMiniWindow = {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.CALCULATOR, isIndo)
      },
      onAdjustOpacity = { nextAlpha ->
        val clamped = nextAlpha.coerceIn(0.55f, 1.0f)
        currentPrefs = currentPrefs.copy(floatingAlpha = clamped)
        hudController.panelBindings?.mainCard?.alpha = clamped
        hudController.panelBindings?.dockContainer?.alpha = clamped
        hudController.panelBindings?.opacityReadoutText?.text =
          if (isIndo) "Transparansi: ${(clamped * 100f).safeRoundToInt()}%"
          else "Opacity: ${(clamped * 100f).safeRoundToInt()}%"
        serviceScope.launch { prefs.setFloatingAppearance(clamped, currentPrefs.floatingScale) }
      },
      onAdjustScale = { nextScale ->
        val clamped = nextScale.coerceIn(0.8f, 1.25f)
        currentPrefs = currentPrefs.copy(floatingScale = clamped)
        serviceScope.launch {
          prefs.setFloatingAppearance(currentPrefs.floatingAlpha, clamped)
          rebuildControlCenterInPlace()
        }
      },
      onToggleEdgeSide = { side ->
        val clampedSide = side.coerceIn(0, 1)
        currentPrefs = currentPrefs.copy(floatingEdgeSide = clampedSide)
        serviceScope.launch {
          prefs.setFloatingEdgeConfig(
            edgeSide = clampedSide,
            handleThicknessDp = currentPrefs.floatingHandleThicknessDp,
            handleAlpha = currentPrefs.floatingHandleAlpha,
            autoHide = currentPrefs.floatingAutoHide,
            haptics = currentPrefs.floatingHapticsEnabled,
            swipeSensitivity = currentPrefs.floatingSwipeSensitivity,
          )
          hudController.destroyOverlay("edge_side_switched")
          hudController.showOverlay("edge_side_switched", currentPrefs, ::buildEdgeHandleView)
          rebuildControlCenterInPlace()
        }
      },
      onToggleAutoHide = { enabled ->
        currentPrefs = currentPrefs.copy(floatingAutoHide = enabled)
        hudController.panelBindings?.autoHideToggleBtn?.text =
          if (enabled) "Auto-Hide Handle: ON" else "Auto-Hide Handle: OFF"
        serviceScope.launch {
          prefs.setFloatingEdgeConfig(
            edgeSide = currentPrefs.floatingEdgeSide,
            handleThicknessDp = currentPrefs.floatingHandleThicknessDp,
            handleAlpha = currentPrefs.floatingHandleAlpha,
            autoHide = enabled,
            haptics = currentPrefs.floatingHapticsEnabled,
            swipeSensitivity = currentPrefs.floatingSwipeSensitivity,
          )
        }
      },
      onStopHudService = {
        endSessionAndShutdown("Closed from Floating HUD", saveSessionRecord = true)
      },
      onEndGameSession = {
        endSessionAndShutdown("Session ended by player", saveSessionRecord = true)
      },
      onOpenOverlayPermissionSettings = {
        collapseControlCenter()
        safeStartActivity(
          Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, "package:$packageName".toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
      },
      onOpenBatteryOptimizationSettings = {
        collapseControlCenter()
        FloatingOverlayStatusTracker.openBatteryOptimizationSettings(this)
      },
      onOpenUsageAccessSettings = {
        collapseControlCenter()
        tweaksManager.openUsageAccessSettings()
      },
      onAdjustMediaVolumeDelta = { delta ->
        triggerHaptic(14L)
        val cur = tweaksManager.getStreamVolumePercent(AudioManager.STREAM_MUSIC)
        val next = (cur + delta).coerceIn(0, 100)
        if (cur > 0) preMuteMediaVolumePercent = cur
        tweaksManager.setStreamVolumePercent(AudioManager.STREAM_MUSIC, next)
        hudController.panelBindings?.feedbackLine?.text =
          if (isIndo) "Volume Media: $next%" else "Media Volume: $next%"
        updateLiveMetrics()
      },
      onToggleMuteMediaVolume = {
        triggerHaptic(16L)
        val cur = tweaksManager.getStreamVolumePercent(AudioManager.STREAM_MUSIC)
        val next =
          if (cur > 0) {
            preMuteMediaVolumePercent = cur
            0
          } else {
            preMuteMediaVolumePercent.coerceIn(15, 100)
          }
        tweaksManager.setStreamVolumePercent(AudioManager.STREAM_MUSIC, next)
        hudController.panelBindings?.feedbackLine?.text =
          if (next == 0) (if (isIndo) "Volume Media dibisukan" else "Media Volume muted")
          else (if (isIndo) "Volume Media dipulihkan: $next%" else "Media Volume restored: $next%")
        updateLiveMetrics()
      },
      onAdjustBrightnessDelta = { delta ->
        triggerHaptic(12L)
        val next = tweaksManager.adjustSystemBrightnessDelta(delta)
        if (next != null) {
          hudController.panelBindings?.feedbackLine?.text =
            if (isIndo) "Kecerahan Layar: $next%" else "Screen Brightness: $next%"
          updateLiveMetrics()
        } else {
          Toast.makeText(
            this,
            if (isIndo) "Aktifkan izin Ubah Setelan Sistem untuk mengatur kecerahan dari HUD"
            else "Grant Modify System Settings permission to adjust brightness from HUD",
            Toast.LENGTH_SHORT,
          ).show()
          tweaksManager.openWriteSettingsPermission()
        }
      },
      onToggleAutoRotation = {
        triggerHaptic(14L)
        val target = !tweaksManager.isSystemAutoRotationEnabled()
        if (tweaksManager.setSystemAutoRotation(target)) {
          hudController.panelBindings?.feedbackLine?.text =
            if (target) (if (isIndo) "Rotasi Otomatis: Aktif" else "Auto-Rotation: ON")
            else (if (isIndo) "Rotasi Otomatis: Dikunci" else "Auto-Rotation: Locked")
          updateLiveMetrics()
        } else {
          Toast.makeText(
            this,
            if (isIndo) "Izin Ubah Setelan Sistem diperlukan untuk rotasi layar"
            else "Modify System Settings permission required for auto-rotation",
            Toast.LENGTH_SHORT,
          ).show()
          tweaksManager.openWriteSettingsPermission()
        }
      },
      onToggleDnd = {
        triggerHaptic(14L)
        if (!tweaksManager.isDndPolicyGranted()) {
          Toast.makeText(
            this,
            if (isIndo) "Aktifkan akses Do Not Disturb terlebih dahulu"
            else "Grant Do Not Disturb access first",
            Toast.LENGTH_SHORT,
          ).show()
          tweaksManager.openDndPolicySettings()
        } else {
          val next = !tweaksManager.isDndEnabled()
          tweaksManager.setDoNotDisturb(next)
          hudController.panelBindings?.feedbackLine?.text =
            if (next) (if (isIndo) "Mode Fokus (DND): Aktif" else "Do Not Disturb: ON")
            else (if (isIndo) "Mode Fokus (DND): Nonaktif" else "Do Not Disturb: OFF")
          updateLiveMetrics()
        }
      },
      onOpenNotificationAccessSettings = {
        collapseControlCenter()
        tweaksManager.openNotificationListenerSettings()
      },
    )
  }

  private fun launchFloatingShortcut(app: FloatingAppShortcut) {
    val isIndo = currentPrefs.language.code == "id"
    triggerHaptic(14L)
    when (app.key) {
      "calculator" -> {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.CALCULATOR, isIndo)
      }
      "notes" -> {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.NOTES, isIndo)
      }
      "clock" -> {
        collapseControlCenter()
        openMiniWindow(MiniWindowType.TIMER, isIndo)
      }
      "drx_tools" -> openAppRoute(MainRoutes.TOOLS)
      else -> {
        val pkg = app.packageName
        if (pkg == null) {
          val msg = if (isIndo) "${app.defaultLabel} belum terpasang" else "${app.defaultLabel} not installed"
          hudController.panelBindings?.feedbackLine?.text = msg
          Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
          return
        }
        collapseControlCenter()
        suppressAutoPauseUntilElapsedMs = SystemClock.elapsedRealtime() + 8_000L
        SmartFloatingSessionManager.markFloatingAppLaunched(pkg)
        val result =
          tweaksManager.launchAppWithWindowPreference(
            packageName = pkg,
            appLabel = app.defaultLabel,
            tryFreeform = true,
            trySplitAdjacent = true,
          )
        when (result.mode) {
          FloatingLaunchWindowMode.FREEFORM -> {
            Toast.makeText(
              this,
              if (isIndo) "${app.defaultLabel} dibuka dalam mode Freeform — Floating HUD tetap aktif"
              else "${app.defaultLabel} opened in Freeform window — Floating HUD stays active",
              Toast.LENGTH_SHORT,
            ).show()
          }
          FloatingLaunchWindowMode.SPLIT_SCREEN_ADJACENT,
          FloatingLaunchWindowMode.BUBBLE_UNSUPPORTED_NOTICE,
          FloatingLaunchWindowMode.NORMAL_FULLSCREEN_FALLBACK -> {
            Toast.makeText(
              this,
              if (isIndo) {
                "${app.defaultLabel} dibuka (Freeform/Bubble dibatasi sistem). Floating HUD tetap aktif."
              } else {
                "${app.defaultLabel} opened (Freeform/Bubbles restricted by OS). Floating HUD stays active."
              },
              Toast.LENGTH_LONG,
            ).show()
          }
          FloatingLaunchWindowMode.FAILED_NOT_INSTALLED -> {
            SmartFloatingSessionManager.clearFloatingAppContext()
            Toast.makeText(
              this,
              if (isIndo) "Gagal membuka ${app.defaultLabel}" else "Unable to launch ${app.defaultLabel}",
              Toast.LENGTH_SHORT,
            ).show()
          }
          FloatingLaunchWindowMode.BUILTIN_MINI_WINDOW -> Unit
        }
      }
    }
  }

  private fun styleProfileSelection(active: GamingProfile) {
    val b = hudController.panelBindings ?: return
    val palette = b.palette
    val isSaver = active == GamingProfile.BATTERY_SAVER
    val isBal = active == GamingProfile.BALANCED || active == GamingProfile.CUSTOM
    val isPerf = active == GamingProfile.PERFORMANCE
    fun applyPillStyle(btn: android.widget.TextView, selected: Boolean) {
      btn.setTextColor(if (selected) Color.WHITE else palette.textSilverHex.toColorInt())
      btn.background =
        GradientDrawable().apply {
          setColor((if (selected) palette.primaryHex else palette.secondaryBgHex).toColorInt())
          setStroke(1, (if (selected) palette.accentHex else palette.borderHex).toColorInt())
          cornerRadius = dp(12).toFloat()
        }
    }
    applyPillStyle(b.saverBtn, isSaver)
    applyPillStyle(b.balancedBtn, isBal)
    applyPillStyle(b.performanceBtn, isPerf)
  }

  private fun refreshGamesTabList() {
    val b = hudController.panelBindings ?: return
    val isIndo = currentPrefs.language.code == "id"
    serviceScope.launch {
      val games = withContext(Dispatchers.IO) { runCatching { repository.allGames.first() }.getOrDefault(cachedGames) }
      cachedGames = games
      if (hudController.isExpanded && hudController.panelBindings === b) {
        val activePkg = SmartFloatingSessionManager.current().gamePackage
        val shortcuts =
          cachedShortcuts.ifEmpty { tweaksManager.resolveFloatingAppShortcuts(currentPrefs.floatingPinnedApps) }
        DrxControlIsland2Builder.populateGamesTab(
          context = this@FloatingSidebarService,
          bindings = b,
          games = games,
          tweaksManager = tweaksManager,
          isIndo = isIndo,
          activeGamePkg = activePkg,
          shortcuts = shortcuts,
          onLaunchShortcut = ::launchFloatingShortcut,
          onManagePinnedApps = { openAppRoute(ToolRoutes.SIDEBAR) },
          onLaunchGame = { game ->
            SmartFloatingSessionManager.startSession(game.packageName, game.appName)
            collapseControlCenter()
            tweaksManager.launchApp(game.packageName)
            updateSessionNotification(SmartFloatingSessionManager.current())
          },
          onOpenLibrary = { openAppRoute(MainRoutes.TOOLS) },
        )
      }
    }
  }

  private fun collapseControlCenter(immediate: Boolean = false) {
    hudController.collapsePanel(
      immediate = immediate,
      keepHandleHidden = false,
      prefs = currentPrefs,
    )
    if (hudController.overlayState == OverlayLifecycleState.SHOWING) {
      scheduleAutoHide()
    }
  }

  private fun openAppRoute(route: String) {
    collapseControlCenter(immediate = true)
    safeStartActivity(
      Intent(this, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .putExtra("open_route", route)
    )
  }

  private fun openMiniWindow(type: MiniWindowType, isIndo: Boolean) {
    miniWindowManager.show(
      type = type,
      isIndo = isIndo,
      x = hudController.clampPanelPositionX(currentPrefs.miniWindowX),
      y = hudController.clampY(currentPrefs.miniWindowY),
      wDp = currentPrefs.miniWindowW,
      hDp = currentPrefs.miniWindowH,
      alpha = currentPrefs.miniWindowAlpha,
    )
  }

  private fun updateLiveMetrics() {
    val b = hudController.panelBindings ?: return
    val snap = telemetryMonitor.readSnapshot()
    val rec = ScreenRecorderStateHolder.state.value
    val mediaVol = tweaksManager.getStreamVolumePercent(AudioManager.STREAM_MUSIC)
    val brightnessPct = tweaksManager.getSystemBrightnessPercent()
    val autoRotate = tweaksManager.isSystemAutoRotationEnabled()
    val dndEnabled = tweaksManager.isDndEnabled()
    DrxControlIsland2Builder.bindLiveTelemetry(
      bindings = b,
      telemetry = snap,
      prefs = currentPrefs,
      elapsedSeconds = elapsedSeconds,
      timerRunning = timerRunning,
      isRecording = rec.isRecording,
      recElapsedSeconds = rec.elapsedSeconds,
      isIndo = currentPrefs.language.code == "id",
      sessionSnapshot = SmartFloatingSessionManager.current(),
      mediaVolumePercent = mediaVol,
      brightnessPercent = brightnessPct,
      autoRotateEnabled = autoRotate,
      dndEnabled = dndEnabled,
    )
  }

  private fun toggleSessionTimer() {
    if (timerRunning) {
      if (timerRunStartElapsedMs > 0L) {
        timerAccumulatedMs += (SystemClock.elapsedRealtime() - timerRunStartElapsedMs).coerceAtLeast(0L)
      }
      timerRunStartElapsedMs = 0L
      timerRunning = false
    } else {
      timerRunStartElapsedMs = SystemClock.elapsedRealtime()
      timerRunning = true
    }
    elapsedSeconds = (timerAccumulatedMs / 1000L).coerceAtLeast(0L)
  }

  private fun resetSessionTimer() {
    timerRunning = false
    timerRunStartElapsedMs = 0L
    timerAccumulatedMs = 0L
    elapsedSeconds = 0L
  }

  private fun launchCaptureConsentFromOverlay(mode: String, countdownSec: Int): Boolean {
    suppressAutoPauseUntilElapsedMs = SystemClock.elapsedRealtime() + 15_000L
    val intent =
      Intent(this, ScreenRecordConsentActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        .putExtra(ScreenRecordConsentActivity.EXTRA_CAPTURE_MODE, mode)
        .putExtra(ScreenRecordConsentActivity.EXTRA_COUNTDOWN_SEC, countdownSec)

    if (mode == ScreenRecordConsentActivity.MODE_SCREENSHOT) {
      hudController.suppressHandleForScreenshot = true
      handler.removeCallbacks(autoHideRunnable)
      restoreHandleRunnable?.let { handler.removeCallbacks(it) }
      screenshotRestoreJob?.cancel()
      hudController.handleView?.animate()?.cancel()
      hudController.handleView?.visibility = View.INVISIBLE
      hudController.collapsePanel(immediate = true, keepHandleHidden = true, prefs = currentPrefs)
      ScreenRecorderStateHolder.clearMessages()

      val baselineUri = ScreenRecorderStateHolder.state.value.lastCapturedScreenshot?.uriString
      val baselineStatus = ScreenRecorderStateHolder.state.value.statusMessage
      val baselineErr = ScreenRecorderStateHolder.state.value.errorMessage

      fun restoreHandleNow() {
        restoreHandleRunnable?.let { handler.removeCallbacks(it) }
        screenshotRestoreJob?.cancel()
        hudController.suppressHandleForScreenshot = false
        if (isRunning && hudController.overlayState == OverlayLifecycleState.SHOWING && !hudController.isExpanded) {
          hudController.handleView?.visibility = View.VISIBLE
          scheduleAutoHide()
        }
      }

      screenshotRestoreJob =
        serviceScope.launch(Dispatchers.Main.immediate) {
          ScreenRecorderStateHolder.state.collect { rec ->
            val shotChanged = rec.lastCapturedScreenshot?.uriString != baselineUri && rec.lastCapturedScreenshot != null
            val statusChanged =
              rec.statusMessage != null &&
                rec.statusMessage != baselineStatus &&
                rec.statusMessage.contains("Screenshot", ignoreCase = true)
            val errChanged = rec.errorMessage != null && rec.errorMessage != baselineErr
            if (shotChanged || statusChanged || errChanged) {
              delay(180L)
              restoreHandleNow()
            }
          }
        }

      handler.postDelayed({ safeStartActivity(intent) }, 140L)
      val restore = Runnable { restoreHandleNow() }
      restoreHandleRunnable = restore
      handler.postDelayed(restore, 8000L)
      return true
    }

    return safeStartActivity(intent)
  }

  private fun triggerHaptic(ms: Long) {
    if (!currentPrefs.floatingHapticsEnabled) return
    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
        vm.defaultVibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
      } else {
        @Suppress("DEPRECATION")
        val vib = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          vib.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
          @Suppress("DEPRECATION") vib.vibrate(ms)
        }
      }
    } catch (_: Throwable) {
    }
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(NotificationManager::class.java) ?: return
      val sessionChannel =
        NotificationChannel(
          CHANNEL_ID,
          getString(R.string.floating_service_channel_name),
          NotificationManager.IMPORTANCE_LOW,
        ).apply {
          description = getString(R.string.floating_service_channel_desc)
          setShowBadge(false)
        }
      val alertChannel =
        NotificationChannel(
          ALERT_CHANNEL_ID,
          "DRX Overlay Alerts",
          NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
          description = "Notifies when Floating HUD overlay permission is revoked."
        }
      nm.createNotificationChannel(sessionChannel)
      nm.createNotificationChannel(alertChannel)
    }
  }

  private fun buildSessionNotification(session: SmartFloatingSessionSnapshot): Notification {
    val isIndo = currentPrefs.language.code == "id"
    val openIntent =
      PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val showHudIntent =
      PendingIntent.getService(
        this,
        2,
        Intent(this, FloatingSidebarService::class.java).setAction(ACTION_NOTIFICATION_SHOW_HUD),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )
    val endSessionIntent =
      PendingIntent.getService(
        this,
        1,
        Intent(this, FloatingSidebarService::class.java).setAction(ACTION_END_SESSION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
      )

    val title =
      if (!session.gameName.isNullOrBlank()) {
        "DRXGameBooster • ${session.gameName}"
      } else {
        "DRXGameBooster"
      }
    val text =
      when {
        session.hasLiveSession -> session.formatDisplayPhaseBanner(isIndo = isIndo)
        isManualAlwaysOnMode ->
          if (isIndo) "Mode Manual HUD Aktif" else "Manual Floating HUD Active"
        !tweaksManager.hasUsageStatsPermission() ->
          if (isIndo) "Siaga • Aktifkan Usage Access untuk deteksi game otomatis"
          else "Standby • Enable Usage Access for automatic game detection"
        else ->
          if (isIndo) "Siaga Game Otomatis • HUD tampil saat game berjalan"
          else "Smart Auto-Game Ready • HUD shows during gameplay"
      }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(text)
      .setOnlyAlertOnce(true)
      .setOngoing(true)
      .setContentIntent(openIntent)
      .addAction(0, if (isIndo) "Tampilkan HUD" else "Show HUD", showHudIntent)
      .addAction(0, if (isIndo) "Akhiri Sesi" else "End Session", endSessionIntent)
      .build()
  }

  private fun startForegroundWithNotification(session: SmartFloatingSessionSnapshot) {
    val notification = buildSessionNotification(session)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      ServiceCompat.startForeground(this, NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
    } else {
      startForeground(NOTIF_ID, notification)
    }
  }

  private fun updateSessionNotification(session: SmartFloatingSessionSnapshot) {
    if (explicitStopRequested || !isRunning) return
    val isIndo = currentPrefs.language.code == "id"
    val nextTitle = session.gameName ?: "DRXGameBooster"
    val nextText =
      if (session.hasLiveSession) session.formatDisplayPhaseBanner(isIndo = isIndo)
      else "standby:${isManualAlwaysOnMode}"
    if (nextTitle == lastNotifRenderedTitle && nextText == lastNotifRenderedText) return
    lastNotifRenderedTitle = nextTitle
    lastNotifRenderedText = nextText
    val nm = getSystemService(NotificationManager::class.java) ?: return
    runCatching { nm.notify(NOTIF_ID, buildSessionNotification(session)) }
  }

  private fun registerScreenReceiver() {
    val filter =
      IntentFilter().apply {
        addAction(Intent.ACTION_SCREEN_OFF)
        addAction(Intent.ACTION_SCREEN_ON)
        addAction(Intent.ACTION_USER_PRESENT)
      }
    runCatching {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        registerReceiver(screenStateReceiver, filter, RECEIVER_NOT_EXPORTED)
      } else {
        @Suppress("UnspecifiedRegisterReceiverFlag")
        registerReceiver(screenStateReceiver, filter)
      }
    }
  }

  private fun isScreenInteractive(): Boolean =
    runCatching {
      val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
      pm?.isInteractive != false
    }.getOrDefault(true)

  private fun resolveGameDisplayName(pkg: String): String {
    cachedGames.firstOrNull { it.packageName == pkg }?.appName?.takeIf { it.isNotBlank() }?.let { return it }
    return runCatching {
      val ai = packageManager.getApplicationInfo(pkg, 0)
      packageManager.getApplicationLabel(ai).toString()
    }.getOrElse { pkg.substringAfterLast('.') }
  }

  private fun safeStartActivity(intent: Intent): Boolean =
    try {
      startActivity(intent)
      true
    } catch (_: Throwable) {
      false
    }

  private fun dp(v: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).safeRoundToInt(v)

  override fun onDestroy() {
    isRunning = false
    runCatching { unregisterReceiver(screenStateReceiver) }
    handler.removeCallbacks(ticker)
    handler.removeCallbacks(autoHideRunnable)
    restoreHandleRunnable?.let { handler.removeCallbacks(it) }
    screenshotRestoreJob?.cancel()
    foregroundPollInFlight?.cancel()
    voiceEngine.stopAll()
    telemetryMonitor.stopFpsMonitoring()
    miniWindowManager.dismissAll()
    hudController.destroyOverlay("service_on_destroy")
    if (explicitStopRequested) {
      FloatingOverlayStatusTracker.updateStatus(
        FloatingOverlayStatus.STOPPED,
        "Service destroyed cleanly",
        category = FloatingDiagnosticCategory.SERVICE,
        sessionState = SmartFloatingSessionManager.current().state.name,
        overlayState = hudController.overlayState.name,
      )
    } else {
      FloatingOverlayStatusTracker.logDiagnostic(
        category = FloatingDiagnosticCategory.SERVICE,
        summary = "Service destroyed by Android OS",
        sessionState = SmartFloatingSessionManager.current().state.name,
      )
    }
    serviceScope.cancel()
    super.onDestroy()
  }

  override fun onBind(intent: Intent?): IBinder? = null
}
